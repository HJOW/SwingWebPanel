package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8CoeffTables;

/** The compressed part of a VP8 frame header (RFC 6386 §9). / VP8 프레임 헤더의 압축 부분(RFC 6386 §9). */
final class Vp8CompressedHeader {
    /** Frame-to-frame state of header parameters, excluding picture buffers. / 화면 버퍼를 제외하고 프레임 사이에 전달하는 헤더 상태. */
    static final class Context {
        /** Absolute segment parameters when true, otherwise deltas. / true이면 세그먼트 값이 절대값이고 아니면 변화량. */
        boolean absoluteSegments;
        /** Segment quantizer values. / 세그먼트의 양자화 값. */
        final int[] segmentQuantizers;
        /** Segment filter strengths. / 세그먼트의 필터 강도. */
        final int[] segmentFilters;
        /** Segmentation tree probabilities. / 세그먼트 트리 확률. */
        final int[] segmentTree;
        /** Filter offsets by reference picture. / 참조 화면별 필터 변화량. */
        final int[] referenceDeltas;
        /** Filter offsets by prediction mode. / 예측 모드별 필터 변화량. */
        final int[] modeDeltas;
        /** Probabilities used by the current frame, or inherited by the next one. / 현재 프레임에서 쓰거나 다음 프레임으로 전달할 확률. */
        final Vp8Probabilities probabilities;

        /** Initializes state at the start of an independently decodable sequence. / 독립 복호 구간의 시작 상태를 설정한다. */
        Context() {
            segmentQuantizers = new int[4];
            segmentFilters = new int[4];
            segmentTree = new int[] { 255, 255, 255 };
            referenceDeltas = new int[4];
            modeDeltas = new int[4];
            probabilities = new Vp8Probabilities();
        }

        /** Copies state with given entropy tables so frame parsing never mutates the previous context. / 프레임 해석에서 이전 문맥을 바꾸지 않도록 지정 확률과 상태를 복사한다.
         * @param source prior context / 이전 문맥
         * @param probabilities entropy probabilities for the new context / 새 문맥의 엔트로피 확률 */
        Context(Context source, Vp8Probabilities probabilities) {
            absoluteSegments = source.absoluteSegments;
            segmentQuantizers = source.segmentQuantizers.clone();
            segmentFilters = source.segmentFilters.clone();
            segmentTree = source.segmentTree.clone();
            referenceDeltas = source.referenceDeltas.clone();
            modeDeltas = source.modeDeltas.clone();
            this.probabilities = probabilities;
        }

        /** Reads the optional segmentation data following the enable flag. / 활성 플래그 뒤의 선택적 세그먼트 데이터를 읽는다.
         * @param reader first partition reader / 첫 파티션 리더
         * @return whether each macroblock transmits its segment index / 각 매크로블록이 세그먼트 색인을 전송하면 true */
        boolean readSegments(Vp8BoolDecoder reader) {
            boolean map = reader.getFlag() != 0;
            // 데이터 갱신이 없는 프레임은 이전 세그먼트 값을 사용한다.
            if (reader.getFlag() != 0) {
                absoluteSegments = reader.getFlag() != 0;
                for (int i = 0; i < segmentQuantizers.length; i++) { // 지정하지 않은 기능 값은 0이다.
                    segmentQuantizers[i] = reader.getOptionalSigned(7);
                }
                for (int i = 0; i < segmentFilters.length; i++) { // 필터 변화량의 크기는 6비트다.
                    segmentFilters[i] = reader.getOptionalSigned(6);
                }
            }
            if (map) {
                for (int i = 0; i < segmentTree.length; i++) { // 생략한 트리 확률은 255다.
                    segmentTree[i] = reader.getFlag() == 0 ? 255 : reader.getLiteral(8);
                }
            }
            return map;
        }
    }

    /** Working state used while decoding this picture. / 이 화면을 복호할 때 쓰는 작업 상태. */
    final Context context;
    /** Prior entropy restored if the frame is not allowed to update it. / 프레임이 갱신할 수 없을 때 복원할 이전 확률. */
    private final Vp8Probabilities inheritedProbabilities;
    /** True if this frame transmits segment information. / 이 프레임이 세그먼트 정보를 쓰면 true. */
    final boolean segmented;
    /** True if macroblocks contain new segment IDs. / 매크로블록에 새 세그먼트 ID가 있으면 true. */
    final boolean segmentMapUpdated;
    /** Selects the simple loop filter. / 단순 루프 필터 선택 여부. */
    final boolean simpleFilter;
    /** Baseline loop filter level. / 루프 필터의 기본 강도. */
    final int filterLevel;
    /** Loop filter sharpness. / 루프 필터의 선명도 값. */
    final int sharpness;
    /** Applies the per-reference and per-mode filter offsets. / 참조·모드별 필터 변화량 적용 여부. */
    final boolean filterDeltasEnabled;
    /** Base quantizer and five quantizer offsets in bitstream order. / 비트스트림 순서의 기본 양자화 값과 변화량 다섯 개. */
    final int[] quantizers;
    /** True when the current picture replaces the golden reference. / 현재 화면이 골든 참조를 대체하면 true. */
    final boolean refreshGolden;
    /** True when the current picture replaces the alternate reference. / 현재 화면이 대체 참조를 갱신하면 true. */
    final boolean refreshAlternate;
    /** True when the current picture replaces the last reference. / 현재 화면이 직전 참조를 대체하면 true. */
    final boolean refreshLast;
    /** Source of a copy to golden (0 none, 1 last, 2 alternate). / 골든 참조로 복사할 화면(0 없음, 1 직전, 2 대체). */
    final int copyToGolden;
    /** Source of a copy to alternate (0 none, 1 last, 2 golden). / 대체 참조로 복사할 화면(0 없음, 1 직전, 2 골든). */
    final int copyToAlternate;
    /** Motion vectors predicted from golden use inverted sign bias when set. / 골든 참조의 움직임 벡터에 반대 부호를 적용할지 나타낸다. */
    final boolean goldenSignBias;
    /** Motion vectors predicted from alternate use inverted sign bias when set. / 대체 참조의 움직임 벡터에 반대 부호를 적용할지 나타낸다. */
    final boolean alternateSignBias;
    /** Keeps frame probability updates for decoding the next frame. / 이 프레임의 확률 갱신을 다음 프레임에 적용할지 나타낸다. */
    final boolean refreshEntropy;
    /** True when each macroblock may transmit a residual skip flag. / 매크로블록이 잔차 생략 플래그를 전송할 수 있으면 true. */
    final boolean skipEnabled;
    /** Probability of a coded macroblock residual when skip flags are present. / 생략 플래그가 있을 때 잔차를 부호화한 매크로블록의 확률. */
    final int skipProbability;
    /** Probability of choosing intra prediction in an interframe. / 인터 프레임에서 인트라 예측을 고를 확률. */
    final int intraProbability;
    /** Probability of choosing the last reference in an interframe. / 인터 프레임에서 직전 참조를 선택할 확률. */
    final int lastProbability;
    /** Probability of choosing the golden reference over alternate. / 대체 참조 대신 골든 참조를 선택할 확률. */
    final int goldenProbability;
    /** First partition positioned at the first macroblock header. / 첫 매크로블록 헤더를 읽을 위치의 첫 파티션. */
    final Vp8BoolDecoder modes;
    /** Token stream for each coefficient partition. / 계수 파티션별 토큰 스트림. */
    final Vp8BoolDecoder[] tokens;

    /** Parses a bounded compressed header using only private working state. / 독립 작업 상태로 범위가 정해진 압축 헤더를 해석한다.
     * @param bytes array containing the packet / 패킷을 담은 배열
     * @param end exclusive packet endpoint / 패킷의 끝 다음 위치
     * @param frame uncompressed header / 비압축 헤더
     * @param previous context of the last decoded frame, or null at the start / 직전 복호 프레임의 문맥. 시작할 때는 null
     * @throws MediaException on invalid or unsupported header fields / 잘못되었거나 지원하지 않는 헤더 필드가 있으면 발생 */
    Vp8CompressedHeader(byte[] bytes, int end, Vp8FrameHeader frame, Context previous) throws MediaException {
        if (!frame.key && previous == null) {
            throw new MediaException(MediaException.Kind.CORRUPT, "VP8 interframe has no key-frame context");
        }
        Context base = frame.key ? new Context() : previous;
        inheritedProbabilities = base.probabilities;
        context = new Context(base, new Vp8Probabilities(inheritedProbabilities));
        modes = new Vp8BoolDecoder(bytes, frame.partitionStart, frame.partitionEnd - frame.partitionStart);
        // 키 프레임에만 있는 색 공간과 클램프 비트를 읽는다. 복원 표본은 항상 범위 안으로 제한한다.
        if (frame.key) {
            int colorSpace = modes.getFlag();
            modes.getFlag();
            if (colorSpace != 0) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "reserved VP8 color space");
            }
        }
        segmented = modes.getFlag() != 0;
        segmentMapUpdated = segmented && context.readSegments(modes);
        simpleFilter = modes.getFlag() != 0;
        filterLevel = modes.getLiteral(6);
        sharpness = modes.getLiteral(3);
        filterDeltasEnabled = modes.getFlag() != 0;
        if (filterDeltasEnabled && modes.getFlag() != 0) {
            readDeltas(modes, context.referenceDeltas);
            readDeltas(modes, context.modeDeltas);
        }
        int partitionCount = 1 << modes.getLiteral(2);
        quantizers = new int[6];
        quantizers[0] = modes.getLiteral(7);
        for (int i = 1; i < quantizers.length; i++) { // 기본 양자화 색인 뒤의 다섯 변화량을 읽는다.
            quantizers[i] = modes.getOptionalSigned(4);
        }
        // 키 화면은 모든 참조를 대체하므로 참조 갱신 비트를 읽지 않는다.
        refreshGolden = frame.key || modes.getFlag() != 0;
        refreshAlternate = frame.key || modes.getFlag() != 0;
        copyToGolden = refreshGolden ? 0 : modes.getLiteral(2);
        copyToAlternate = refreshAlternate ? 0 : modes.getLiteral(2);
        if (copyToGolden == 3 || copyToAlternate == 3) {
            throw new MediaException(MediaException.Kind.CORRUPT, "reserved VP8 reference copy value");
        }
        goldenSignBias = !frame.key && modes.getFlag() != 0;
        alternateSignBias = !frame.key && modes.getFlag() != 0;
        refreshEntropy = modes.getFlag() != 0;
        refreshLast = frame.key || modes.getFlag() != 0;
        Vp8CoeffTables.readUpdates(modes, context.probabilities.coefficients);
        skipEnabled = modes.getFlag() != 0;
        skipProbability = skipEnabled ? modes.getLiteral(8) : 0;
        intraProbability = frame.key ? 0 : modes.getLiteral(8);
        lastProbability = frame.key ? 0 : modes.getLiteral(8);
        goldenProbability = frame.key ? 0 : modes.getLiteral(8);
        if (!frame.key) {
            context.probabilities.readInterUpdates(modes);
        }
        if (modes.isOverrun()) {
            throw new MediaException(MediaException.Kind.CORRUPT, "truncated VP8 compressed header");
        }
        tokens = Vp8BoolDecoder.openTokenPartitions(bytes, frame.partitionEnd, end, partitionCount);
    }

    /** Returns state to carry forward after successful reconstruction. / 복원에 성공한 뒤 다음 프레임으로 전달할 상태를 반환한다.
     * @return successful frame's persistent context / 성공한 프레임의 지속 문맥 */
    Context nextContext() {
        return refreshEntropy ? context : new Context(context, inheritedProbabilities);
    }

    /** Changes only the filter offsets explicitly updated in the header. / 헤더가 명시적으로 갱신한 필터 변화량만 바꾼다.
     * @param reader first partition reader / 첫 파티션 리더
     * @param values previous offsets to update / 갱신할 이전 변화량 */
    private static void readDeltas(Vp8BoolDecoder reader, int[] values) {
        for (int i = 0; i < values.length; i++) { // 갱신 플래그를 끈 항목에 이전 값을 남긴다.
            if (reader.getFlag() != 0) {
                values[i] = reader.getSigned(6);
            }
        }
    }
}
