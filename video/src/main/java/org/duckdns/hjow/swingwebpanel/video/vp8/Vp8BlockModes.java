package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8ModeTables;

/** Selects the prediction and reference of a VP8 interframe macroblock (RFC 6386 §16). / VP8 인터 프레임의 매크로블록 예측과 참조를 고른다(RFC 6386 §16). */
final class Vp8BlockModes {
    /** Inter-mode tree probabilities from the weighted neighbor contexts. / 이웃의 가중 문맥에 따른 인터 모드 트리 확률. */
    private static final int[][] PREDICTION_PROBABILITIES = {
        { 7, 1, 1, 143 }, { 14, 18, 14, 107 }, { 135, 64, 57, 68 },
        { 60, 56, 128, 65 }, { 159, 134, 128, 34 }, { 234, 188, 128, 28 }
    };
    /** A macroblock and its reference bounds span sixteen pixels in eighths. / 매크로블록과 참조 경계의 화소 16개를 1/8화소로 나타낸 값. */
    private static final int BLOCK = 16 * 8;

    /** Prediction of an interframe macroblock. / 인터 프레임 매크로블록의 예측 모드. */
    enum Prediction {
        /** Prediction within the current frame. / 현재 프레임 내부 예측. */
        INTRA,
        /** The aligned block of the selected reference. / 선택 참조의 같은 위치에 있는 블록. */
        ZERO,
        /** Motion from the closest predictor group. / 가장 가까운 후보 묶음의 움직임. */
        NEAREST,
        /** Motion from the second predictor group. / 두 번째 후보 묶음의 움직임. */
        NEAR,
        /** A coded displacement from the best neighbor. / 가장 가능성이 높은 이웃에서 새로 부호화한 변위. */
        NEW,
        /** Independently predicted portions of a macroblock. / 독립적으로 예측하는 매크로블록 부분. */
        SPLIT
    }

    /** Reference picture named by a macroblock. / 매크로블록에서 지정하는 참조 화면. */
    enum Reference {
        /** No other picture is referenced. / 다른 화면을 참조하지 않음. */
        INTRA,
        /** Most recent refreshed last picture. / 최근 갱신된 직전 화면. */
        LAST,
        /** Most recent refreshed or copied golden picture. / 최근 갱신 또는 복사한 골든 화면. */
        GOLDEN,
        /** Most recent refreshed or copied alternate picture. / 최근 갱신 또는 복사한 대체 화면. */
        ALTERNATE
    }

    /** Parsed macroblock prediction before inverse transforms. / 역변환 전에 해석한 매크로블록 예측. */
    static final class Block {
        /** Selected prediction mode. / 선택한 예측 모드. */
        final Prediction prediction;
        /** Selected reference picture. / 선택한 참조 화면. */
        final Reference reference;
        /** Inter vector, or the lower-right subblock vector for a split mode. / 인터 벡터. 분할 모드이면 오른쪽 아래 서브블록의 벡터. */
        final Vp8MotionVector motion;
        /** Subblock vectors for split prediction, otherwise null. / 분할 예측의 서브블록 벡터. 그 밖에는 null. */
        final Vp8MotionVector[] splitMotion;
        /** Segment used for quantization and filtering. / 양자화와 필터에 사용하는 세그먼트. */
        final int segment;
        /** True if no residual coefficients were coded. / 잔차 계수가 부호화되지 않았으면 true. */
        final boolean skip;
        /** Intra luma mode, or zero for inter prediction. / 인트라 휘도 모드. 인터 예측이면 0. */
        final int luma;
        /** Intra chroma mode, or zero for inter prediction. / 인트라 색차 모드. 인터 예측이면 0. */
        final int chroma;
        /** Sixteen intra subblock modes if used, otherwise null. / 사용 시 인트라 서브블록 모드 16개. 그 밖에는 null. */
        final int[] intraSubblocks;

        /** Stores the fields required to reconstruct the macroblock. / 매크로블록 복원에 필요한 필드를 저장한다.
         * @param prediction prediction mode / 예측 모드
         * @param reference selected picture / 선택 화면
         * @param motion representative motion vector / 대표 움직임 벡터
         * @param splitMotion motion by subblock for split prediction / 분할 예측의 서브블록별 움직임
         * @param segment segment index / 세그먼트 색인
         * @param skip residual skip flag / 잔차 생략 플래그
         * @param luma intra luma mode / 인트라 휘도 모드
         * @param chroma intra chroma mode / 인트라 색차 모드
         * @param intraSubblocks intra subblock modes / 인트라 서브블록 모드 */
        Block(Prediction prediction, Reference reference, Vp8MotionVector motion, Vp8MotionVector[] splitMotion, int segment, boolean skip,
                int luma, int chroma, int[] intraSubblocks) {
            this.prediction = prediction;
            this.reference = reference;
            this.motion = motion;
            this.splitMotion = splitMotion;
            this.segment = segment;
            this.skip = skip;
            this.luma = luma;
            this.chroma = chroma;
            this.intraSubblocks = intraSubblocks;
        }

        /** Returns the motion at a particular luma subblock. / 지정한 휘도 서브블록의 움직임을 반환한다.
         * @param index subblock index in raster order / 래스터 순서의 서브블록 색인
         * @return vector for that subblock / 해당 서브블록의 벡터 */
        Vp8MotionVector motionAt(int index) {
            return splitMotion == null ? motion : splitMotion[index];
        }
    }

    /** The frame's compressed header and current mode reader. / 프레임의 압축 헤더와 현재 모드 리더. */
    private final Vp8CompressedHeader header;
    /** Number of macroblocks horizontally. / 가로 매크로블록 수. */
    private final int columns;
    /** Number of macroblocks vertically. / 세로 매크로블록 수. */
    private final int rows;
    /** Reused neighbor search for each macroblock. / 매크로블록마다 재사용하는 이웃 탐색. */
    private final Vp8MotionCandidates candidates = new Vp8MotionCandidates();

    /** Creates a mode reader at the first macroblock. / 첫 매크로블록 위치의 모드 리더를 만든다.
     * @param header compressed frame header / 압축 프레임 헤더
     * @param columns coded macroblock columns / 코딩된 매크로블록 열 수
     * @param rows coded macroblock rows / 코딩된 매크로블록 행 수 */
    Vp8BlockModes(Vp8CompressedHeader header, int columns, int rows) {
        this.header = header;
        this.columns = columns;
        this.rows = rows;
    }

    /** Reads one complete prediction in raster order, including any split vectors. / 분할 벡터를 포함한 예측 하나를 래스터 순서로 읽는다.
     * @param x macroblock column / 매크로블록 열
     * @param y macroblock row / 매크로블록 행
     * @param segment previous segment index / 이전 세그먼트 색인
     * @param above previously decoded upper neighbor / 앞서 복호한 위 이웃
     * @param left previously decoded left neighbor / 앞서 복호한 왼쪽 이웃
     * @param diagonal previously decoded upper-left neighbor / 앞서 복호한 왼쪽 위 이웃
     * @return macroblock prediction with its segment and residual settings / 세그먼트·잔차 설정을 담은 매크로블록 예측
     * @throws MediaException on an out-of-range encoded motion vector / 부호화한 움직임 벡터가 범위를 벗어나면 발생 */
    Block read(int x, int y, int segment, Block above, Block left, Block diagonal) throws MediaException {
        Vp8BoolDecoder reader = header.modes;
        int[] tree = header.context.segmentTree;
        if (header.segmentMapUpdated) {
            segment = reader.getBit(tree[0]) == 0 ? reader.getBit(tree[1]) : 2 + reader.getBit(tree[2]);
        }
        boolean skip = header.skipEnabled && reader.getBit(header.skipProbability) != 0;
        if (reader.getBit(header.intraProbability) == 0) {
            return intra(reader, segment, skip);
        }
        Reference reference = Reference.LAST;
        if (reader.getBit(header.lastProbability) != 0) {
            reference = reader.getBit(header.goldenProbability) == 0 ? Reference.GOLDEN : Reference.ALTERNATE;
        }
        candidates.reset();
        boolean targetBias = signBias(reference);
        add(above, targetBias, 2);
        add(left, targetBias, 2);
        add(diagonal, targetBias, 1);
        candidates.rank();
        Prediction prediction = prediction(reader, candidates);
        Vp8MotionVector motion = Vp8MotionVector.ZERO;
        Vp8MotionVector[] split = null;
        switch (prediction) {
            case NEAREST:
                motion = clamp(candidates.nearest(), x, y);
                break;
            case NEAR:
                motion = clamp(candidates.near(), x, y);
                break;
            case NEW:
                motion = addDisplacement(clamp(candidates.best(), x, y), Vp8MotionVector.read(reader, header.context.probabilities.motion));
                break;
            case SPLIT:
                split = Vp8SplitMotion.read(reader, header.context.probabilities.motion, clamp(candidates.best(), x, y), above, left);
                motion = split[15];
                break;
            default:
                break;
        }
        return new Block(prediction, reference, motion, split, segment, skip, 0, 0, null);
    }

    /** Resolves the inter prediction tree through the four weighted contexts. / 네 가지 가중 문맥으로 인터 예측 트리를 따라간다.
     * @param reader mode partition reader / 모드 파티션 리더
     * @param candidates ranked neighbor context / 정렬된 이웃 문맥
     * @return inter prediction / 인터 예측 */
    static Prediction prediction(Vp8BoolDecoder reader, Vp8MotionCandidates candidates) {
        if (reader.getBit(PREDICTION_PROBABILITIES[candidates.zeroWeight()][0]) == 0) {
            return Prediction.ZERO;
        }
        if (reader.getBit(PREDICTION_PROBABILITIES[candidates.nearestWeight()][1]) == 0) {
            return Prediction.NEAREST;
        }
        if (reader.getBit(PREDICTION_PROBABILITIES[candidates.nearWeight()][2]) == 0) {
            return Prediction.NEAR;
        }
        return reader.getBit(PREDICTION_PROBABILITIES[candidates.splitWeight()][3]) == 0 ? Prediction.NEW : Prediction.SPLIT;
    }

    /** Reads the luma, optional subblocks and chroma of an intra macroblock within an interframe. / 인터 프레임 안의 인트라 휘도·서브블록·색차 모드를 읽는다.
     * @param reader mode partition reader / 모드 파티션 리더
     * @param segment segment index / 세그먼트 색인
     * @param skip residual skip flag / 잔차 생략 플래그
     * @return intra prediction / 인트라 예측 */
    private Block intra(Vp8BoolDecoder reader, int segment, boolean skip) {
        Vp8Probabilities probabilities = header.context.probabilities;
        int luma = Vp8ModeTables.readInterLuma(reader, probabilities.luma);
        int[] subblocks = null;
        if (luma == Vp8ModeTables.B_PRED) {
            subblocks = new int[16];
            for (int i = 0; i < subblocks.length; i++) { // 4×4 휘도 블록마다 예측 모드가 있다.
                subblocks[i] = Vp8ModeTables.readInterSubblock(reader);
            }
        }
        return new Block(Prediction.INTRA, Reference.INTRA, Vp8MotionVector.ZERO, null, segment, skip, luma,
                Vp8ModeTables.readInterChroma(reader, probabilities.chroma), subblocks);
    }

    /** Adds a neighbor only if it refers to another picture. / 다른 화면을 참조하는 이웃만 후보에 더한다.
     * @param neighbor previously decoded block or null / 앞서 복호한 블록 또는 null
     * @param targetBias sign bias of the selected reference / 선택 참조의 부호 편향
     * @param weight weight of the neighbor position / 이웃 위치의 가중치 */
    private void add(Block neighbor, boolean targetBias, int weight) {
        if (neighbor != null && neighbor.reference != Reference.INTRA) {
            candidates.add(neighbor.motion, signBias(neighbor.reference) != targetBias, neighbor.prediction == Prediction.SPLIT, weight);
        }
    }

    /** Returns the frame's sign bias for a reference picture. / 참조 화면에 대한 현재 프레임의 부호 편향을 반환한다.
     * @param reference referenced picture slot / 참조 화면 슬롯
     * @return true if the reference uses opposite sign / 참조가 반대 부호를 쓰면 true */
    private boolean signBias(Reference reference) {
        return reference == Reference.GOLDEN ? header.goldenSignBias
                : reference == Reference.ALTERNATE && header.alternateSignBias;
    }

    /** Clamps a predicted vector to the macroblock boundary extended by one block. / 예측 벡터를 매크로블록 한 칸 만큼 확장한 경계에 맞춘다.
     * @param vector candidate displacement / 후보 변위
     * @param x macroblock column / 매크로블록 열
     * @param y macroblock row / 매크로블록 행
     * @return bounded candidate / 범위를 제한한 후보 */
    private Vp8MotionVector clamp(Vp8MotionVector vector, int x, int y) {
        int row = Math.max(-(y + 1) * BLOCK, Math.min((rows - y) * BLOCK, vector.row));
        int column = Math.max(-(x + 1) * BLOCK, Math.min((columns - x) * BLOCK, vector.column));
        return new Vp8MotionVector(row, column);
    }

    /** Adds a coded displacement while enforcing the codec's motion range. / 코덱의 움직임 범위를 검사하고 부호화한 변위를 더한다.
     * @param base predicted displacement / 예측 변위
     * @param difference coded change from the predictor / 예측값에 대해 부호화한 변화량
     * @return combined vector / 더한 벡터
     * @throws MediaException if either component exceeds the codec range / 성분 하나라도 코덱 범위를 넘으면 발생 */
    static Vp8MotionVector addDisplacement(Vp8MotionVector base, Vp8MotionVector difference) throws MediaException {
        int row = base.row + difference.row;
        int column = base.column + difference.column;
        if (row < -32768 || row > 32760 || column < -32768 || column > 32760) {
            throw new MediaException(MediaException.Kind.CORRUPT, "VP8 motion vector exceeds the codec range");
        }
        return new Vp8MotionVector(row, column);
    }
}
