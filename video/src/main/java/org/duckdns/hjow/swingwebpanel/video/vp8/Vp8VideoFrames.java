package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8Decoder;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8Frame;

/** Decodes VP8 packets in order and owns the reference pictures of one stream. / VP8 패킷을 순서대로 복호하고 스트림 하나의 참조 화면을 소유한다. */
public final class Vp8VideoFrames {
    /** Verifies packet header bounds, seek markers and decoder context before playback. / 재생 전에 패킷 헤더 경계, 탐색 표시와 해석 문맥을 검증한다. */
    public static final class Inspector {
        /** Budget for packet and display sizes. / 패킷·표시 크기 한도. */
        private final DecodeLimits limits;
        /** Header context inherited from the previous packet. / 이전 패킷에서 이어받은 압축 헤더 문맥. */
        private Vp8CompressedHeader.Context context;

        /** Prepares an inspector for a new VP8 track. / 새 VP8 트랙의 검사기를 준비한다.
         * @param limits size limits / 크기 한도 */
        public Inspector(DecodeLimits limits) {
            this.limits = limits;
        }

        /** Inspects one packet and verifies the container's random access marker. / 패킷 하나와 컨테이너의 임의 접근 표시를 검사한다.
         * @param packet one complete compressed frame / 완전한 압축 프레임 하나
         * @param keyMarker key indication from the container / 컨테이너의 키 표시
         * @throws MediaException on invalid or unsupported headers / 잘못되었거나 미지원인 헤더이면 발생 */
        public void inspect(byte[] packet, boolean keyMarker) throws MediaException {
            int end = packet == null ? 0 : packet.length;
            Vp8FrameHeader frame = Vp8FrameHeader.parse(packet, 0, end, limits);
            if (frame.key != keyMarker) {
                throw new MediaException(MediaException.Kind.CORRUPT, "WebM key marker does not match the VP8 packet");
            }
            if (frame.key) {
                limits.checkImageSize(scaled(frame.width, frame.horizontalScale), scaled(frame.height, frame.verticalScale));
            }
            context = new Vp8CompressedHeader(packet, end, frame, context).nextContext();
        }
    }

    /** A stored reference with complete coded macroblock planes. / 완전한 코딩 매크로블록 평면을 가진 저장 참조. */
    private static final class ReferencePicture {
        /** Luma reference. / 휘도 참조. */
        private final Vp8InterPredictor.Plane luma;
        /** Blue-difference reference. / 청색 색차 참조. */
        private final Vp8InterPredictor.Plane u;
        /** Red-difference reference. / 적색 색차 참조. */
        private final Vp8InterPredictor.Plane v;

        /** Copies the filtered samples so every reference slot is independent of future frames. / 다음 화면과 독립적인 참조 슬롯을 위해 필터링한 표본을 복사한다.
         * @param frame decoded VP8 frame / 복호한 VP8 프레임 */
        ReferencePicture(Vp8Frame frame) {
            int width = (frame.getWidth() + 15) & ~15;
            int height = (frame.getHeight() + 15) & ~15;
            int chromaWidth = width >> 1;
            int chromaHeight = height >> 1;
            int lumaSize = width * height;
            byte[] samples = frame.copyReferenceYuv420();
            luma = new Vp8InterPredictor.Plane(samples, 0, width, height, width);
            u = new Vp8InterPredictor.Plane(samples, lumaSize, chromaWidth, chromaHeight, chromaWidth);
            v = new Vp8InterPredictor.Plane(samples, lumaSize + chromaWidth * chromaHeight, chromaWidth, chromaHeight, chromaWidth);
        }
    }

    /** Encoded size and allocation limits for the stream. / 스트림의 부호화 크기와 할당 한도. */
    private final DecodeLimits limits;
    /** Reusable interpolation workspace. / 재사용하는 보간 작업 공간. */
    private final Vp8InterPredictor predictor = new Vp8InterPredictor();
    /** Most recently reconstructed picture, including its segmentation map. / 세그먼트 맵을 포함한 마지막 복원 화면. */
    private Vp8Frame previous;
    /** Header context of the most recently decoded frame. / 마지막 복호 프레임의 헤더 문맥. */
    private Vp8CompressedHeader.Context context;
    /** Last-picture reference slot. / 직전 화면 참조 슬롯. */
    private ReferencePicture last;
    /** Golden reference slot. / 골든 참조 슬롯. */
    private ReferencePicture golden;
    /** Alternate reference slot. / 대체 참조 슬롯. */
    private ReferencePicture alternate;
    /** Width after applying the current key frame's horizontal display scale. / 현재 키 프레임의 가로 표시 배율을 적용한 너비. */
    private int displayWidth;
    /** Height after applying the current key frame's vertical display scale. / 현재 키 프레임의 세로 표시 배율을 적용한 높이. */
    private int displayHeight;

    /** Creates a decoder that starts at an independent key frame. / 독립 키 프레임부터 복호할 복호기를 만든다.
     * @param limits limits for encoded and decoded data / 부호화·복호 데이터의 한도 */
    public Vp8VideoFrames(DecodeLimits limits) {
        this.limits = limits;
    }

    /** Decodes one packet and returns a picture if its display flag is set. / 패킷 하나를 복호하고 표시 플래그가 있으면 화면을 반환한다.
     * @param packet one complete compressed VP8 frame / 완전한 VP8 압축 프레임 하나
     * @return decoded picture or null for a hidden frame / 복호 화면. 숨은 화면이면 null
     * @throws MediaException if the packet or reference state is invalid / 패킷이나 참조 상태가 잘못되면 발생 */
    public Vp8Frame decode(byte[] packet) throws MediaException {
        int end = packet == null ? 0 : packet.length;
        Vp8FrameHeader frame = Vp8FrameHeader.parse(packet, 0, end, limits);
        int width = frame.key ? scaled(frame.width, frame.horizontalScale) : displayWidth;
        int height = frame.key ? scaled(frame.height, frame.verticalScale) : displayHeight;
        if (frame.key) {
            limits.checkImageSize(width, height);
        }
        Vp8CompressedHeader header = new Vp8CompressedHeader(packet, end, frame, context);
        Vp8Frame result = frame.key ? Vp8Decoder.decodeVideoKey(packet, limits) : decodeInter(header, frame.version);
        Vp8CompressedHeader.Context next = header.nextContext();
        // 모든 복원이 끝난 뒤 참조와 문맥을 확정한다. 중간 실패는 이전 화면을 바꾸지 않는다.
        updateReferences(header, result);
        context = next;
        previous = result;
        displayWidth = width;
        displayHeight = height;
        return frame.show ? result : null;
    }

    /** Returns the displayed width of the most recent decoded picture. / 마지막 복호 화면의 표시 너비를 반환한다.
     * @return display width, or zero before a key frame / 표시 너비. 키 프레임 전에는 0 */
    public int getDisplayWidth() {
        return displayWidth;
    }

    /** Returns the displayed height of the most recent decoded picture. / 마지막 복호 화면의 표시 높이를 반환한다.
     * @return display height, or zero before a key frame / 표시 높이. 키 프레임 전에는 0 */
    public int getDisplayHeight() {
        return displayHeight;
    }

    /** Applies the key frame's scale code to a coded dimension. / 코딩 크기에 키 프레임의 배율 코드를 적용한다.
     * @param size coded dimension / 코딩 크기
     * @param scale scale code / 배율 코드
     * @return display dimension in whole pixels / 정수 픽셀 단위 표시 크기 */
    private static int scaled(int size, int scale) {
        switch (scale) {
            case 1:
                return (size * 5 + 3) / 4;
            case 2:
                return (size * 5 + 2) / 3;
            case 3:
                return size * 2;
            default:
                return size;
        }
    }

    /** Reconstructs every interframe macroblock in raster order. / 인터 프레임의 모든 매크로블록을 래스터 순서로 복원한다.
     * @param header compressed interframe header / 압축 인터 프레임 헤더
     * @param version frame bitstream version / 프레임 비트스트림 버전
     * @return reconstructed and filtered picture / 복원하고 필터링한 화면
     * @throws MediaException on damaged data, missing references or cancellation / 손상 데이터·참조 누락·취소 시 발생 */
    private Vp8Frame decodeInter(Vp8CompressedHeader header, int version) throws MediaException {
        int width = previous.getWidth();
        int height = previous.getHeight();
        int columns = (width + 15) >> 4;
        int rows = (height + 15) >> 4;
        Vp8Decoder.Picture picture = new Vp8Decoder.Picture(width, height, limits, header.quantizers,
                header.segmented ? header.context.segmentQuantizers : null, header.context.absoluteSegments,
                header.context.probabilities.coefficients);
        Vp8BlockModes modes = new Vp8BlockModes(header, columns, rows);
        Vp8BlockModes.Block[] above = new Vp8BlockModes.Block[columns];
        byte[] prediction = new byte[384];
        for (int row = 0; row < rows; row++) { // 윗줄에서 쓰인 움직임을 현재 줄의 이웃으로 전달한다.
            Vp8BlockModes.Block left = null;
            Vp8BlockModes.Block diagonal = null;
            Vp8BoolDecoder tokens = header.tokens[row & (header.tokens.length - 1)];
            for (int column = 0; column < columns; column++) { // 매크로블록의 예측과 잔차를 순서대로 복원한다.
                Vp8BlockModes.Block top = above[column];
                Vp8BlockModes.Block block = modes.read(column, row, previous.getSegment(column, row), top, left, diagonal);
                int level = filterLevel(header, block);
                if (block.prediction == Vp8BlockModes.Prediction.INTRA) {
                    picture.putIntra(tokens, block.segment, block.skip, level, block.luma, block.chroma, block.intraSubblocks);
                } else {
                    predict(reference(block.reference), block, column * 16, row * 16, version, prediction);
                    picture.putInter(tokens, block.segment, block.skip, level, block.splitMotion != null, prediction);
                }
                above[column] = block;
                left = block;
                diagonal = top;
            }
            if (header.modes.isOverrun()) {
                throw new MediaException(MediaException.Kind.CORRUPT, "truncated VP8 mode partition");
            }
        }
        return picture.finish(header.filterLevel != 0, header.simpleFilter, header.sharpness);
    }

    /** Applies segment, reference, and mode deltas to the loop filter. / 세그먼트·참조·예측 모드별 변화량을 루프 필터에 적용한다.
     * @param header frame filter settings / 프레임의 필터 설정
     * @param block decoded macroblock prediction / 복호한 매크로블록 예측
     * @return filter level in 0 to 63 / 0~63의 필터 강도 */
    private static int filterLevel(Vp8CompressedHeader header, Vp8BlockModes.Block block) {
        int level = header.filterLevel;
        if (header.segmented) {
            int segmentLevel = header.context.segmentFilters[block.segment];
            level = Math.max(0, Math.min(63, header.context.absoluteSegments ? segmentLevel : level + segmentLevel));
        }
        if (header.filterDeltasEnabled) {
            level += header.context.referenceDeltas[block.reference.ordinal()];
            switch (block.prediction) {
                case INTRA:
                    if (block.intraSubblocks != null) {
                        level += header.context.modeDeltas[0];
                    }
                    break;
                case ZERO:
                    level += header.context.modeDeltas[1];
                    break;
                case SPLIT:
                    level += header.context.modeDeltas[3];
                    break;
                default:
                    level += header.context.modeDeltas[2];
                    break;
            }
        }
        return Math.max(0, Math.min(63, level));
    }

    /** Predicts one macroblock from a reference, including its chroma vectors. / 색차 벡터와 함께 참조 화면의 매크로블록 하나를 예측한다.
     * @param source selected reference picture / 선택 참조 화면
     * @param block decoded macroblock prediction / 복호한 매크로블록 예측
     * @param x luma origin column / 휘도 시작 열
     * @param y luma origin row / 휘도 시작 행
     * @param version original bitstream version / 원래 비트스트림 버전
     * @param samples output with Y, U, V blocks / Y, U, V 블록의 출력 */
    private void predict(ReferencePicture source, Vp8BlockModes.Block block, int x, int y, int version, byte[] samples) {
        if (block.splitMotion == null) {
            Vp8MotionVector motion = block.motion;
            predictor.predict(source.luma, x, y, motion.column, motion.row, 16, 16, version, samples, 0, 16);
            predictChroma(source, x >> 1, y >> 1, 8, 0, version, samples, motion, motion, motion, motion);
            return;
        }
        for (int i = 0; i < 16; i++) { // 휘도 서브블록마다 독립 움직임을 사용한다.
            Vp8MotionVector motion = block.motionAt(i);
            int bx = (i & 3) * 4;
            int by = (i >> 2) * 4;
            predictor.predict(source.luma, x + bx, y + by, motion.column, motion.row, 4, 4, version, samples, by * 16 + bx, 16);
        }
        for (int i = 0; i < 4; i++) { // 색차 블록마다 대응하는 휘도 벡터 네 개를 결합한다.
            int bx = (i & 1) * 4;
            int by = (i >> 1) * 4;
            int first = (i >> 1) * 8 + (i & 1) * 2;
            predictChroma(source, (x >> 1) + bx, (y >> 1) + by, 4, by * 8 + bx, version, samples,
                    block.motionAt(first), block.motionAt(first + 1), block.motionAt(first + 4), block.motionAt(first + 5));
        }
    }

    /** Predicts the two chroma planes using one combined chroma vector. / 합친 색차 벡터 하나로 두 색차 평면을 예측한다.
     * @param source selected reference picture / 선택 참조 화면
     * @param x chroma origin column / 색차 시작 열
     * @param y chroma origin row / 색차 시작 행
     * @param size square block size / 정사각형 블록 크기
     * @param offset position within the destination plane / 대상 평면 안의 위치
     * @param version bitstream version / 비트스트림 버전
     * @param samples output with Y, U, V blocks / Y, U, V 블록의 출력
     * @param a first contributing luma motion / 첫 기여 휘도 움직임
     * @param b second contributing luma motion / 두 번째 기여 휘도 움직임
     * @param c third contributing luma motion / 세 번째 기여 휘도 움직임
     * @param d fourth contributing luma motion / 네 번째 기여 휘도 움직임 */
    private void predictChroma(ReferencePicture source, int x, int y, int size, int offset, int version, byte[] samples,
            Vp8MotionVector a, Vp8MotionVector b, Vp8MotionVector c, Vp8MotionVector d) {
        int dx = Vp8InterPredictor.chromaComponent(a.column, b.column, c.column, d.column, version);
        int dy = Vp8InterPredictor.chromaComponent(a.row, b.row, c.row, d.row, version);
        predictor.predict(source.u, x, y, dx, dy, size, size, version, samples, 256 + offset, 8);
        predictor.predict(source.v, x, y, dx, dy, size, size, version, samples, 320 + offset, 8);
    }

    /** Gets the reference selected by a decoded inter macroblock. / 복호한 인터 매크로블록의 선택 참조를 반환한다.
     * @param reference reference slot / 참조 슬롯
     * @return picture in the reference slot / 참조 슬롯의 화면
     * @throws MediaException when the reference is unavailable / 참조가 없으면 발생 */
    private ReferencePicture reference(Vp8BlockModes.Reference reference) throws MediaException {
        ReferencePicture result = reference == Vp8BlockModes.Reference.LAST ? last
                : reference == Vp8BlockModes.Reference.GOLDEN ? golden : alternate;
        if (result == null) {
            throw new MediaException(MediaException.Kind.CORRUPT, "VP8 macroblock refers to an unavailable picture");
        }
        return result;
    }

    /** Updates alternate, golden and last slots after a successful frame. / 화면 복호에 성공한 뒤 대체·골든·직전 슬롯을 갱신한다.
     * @param header reference-copy and refresh flags / 참조 복사·갱신 플래그
     * @param decoded complete reconstructed picture / 완성한 복원 화면 */
    private void updateReferences(Vp8CompressedHeader header, Vp8Frame decoded) {
        ReferencePicture copy = null;
        if (header.refreshAlternate || header.refreshGolden || header.refreshLast) {
            copy = new ReferencePicture(decoded);
        }
        // 대체 슬롯의 복사를 먼저 처리한다. 골든 슬롯은 이 단계의 대체 슬롯을 복사할 수 있다.
        if (header.copyToAlternate != 0) {
            alternate = header.copyToAlternate == 1 ? last : golden;
        }
        if (header.copyToGolden != 0) {
            golden = header.copyToGolden == 1 ? last : alternate;
        }
        if (header.refreshAlternate) {
            alternate = copy;
        }
        if (header.refreshGolden) {
            golden = copy;
        }
        if (header.refreshLast) {
            last = copy;
        }
    }
}
