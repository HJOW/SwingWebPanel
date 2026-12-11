package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reconstructs and loop-filters Profile 0 intra and inter frame samples.
 * <p>
 * Profile 0 인트라·인터 프레임 표본을 복원하고 경계 필터를 적용한다.
 */
final class Vp9Picture implements Vp9VideoTile.TransformReceiver {

    /** Raster samples of the three planes, padded to the superblock grid. / 슈퍼블록 격자까지 확장한 세 평면의 래스터 표본. */
    final short[][] samples = new short[3][];
    /** Raster strides in samples. / 표본 단위의 래스터 행 간격. */
    final int[] strides;
    /** Prediction heights measured in mode-info units. / 모드 정보 단위의 평면별 예측 높이. */
    private final int[] heights;
    /** Prediction widths measured in mode-info units. / 모드 정보 단위의 평면별 예측 너비. */
    private final int[] widths;
    /** Reversible transform selection for the frame. / 프레임의 가역 변환 선택 정보. */
    private final boolean lossless;
    /** Inverse DCT and ADST workspace. / 역 DCT 및 ADST 작업 공간. */
    private final Vp9InverseTransform inverse = new Vp9InverseTransform();
    /** DC multipliers indexed by segment and plane. / 세그먼트와 평면별 DC 승수. */
    private final int[][] dc = new int[Vp9Segments.COUNT][3];
    /** AC multipliers indexed by segment and plane. / 세그먼트와 평면별 AC 승수. */
    private final int[][] ac = new int[Vp9Segments.COUNT][3];
    /** Current frame geometry. / 현재 프레임 배치. */
    final Vp9FrameHeader.Size size;
    /** Color matrix from the frame's active stream configuration. / 프레임에 적용되는 스트림 설정의 색상 행렬. */
    final int colorSpace;
    /** Whether the sample values use the full video range. / 표본 값이 전체 범위를 쓰는지 여부. */
    final boolean fullRange;
    /** Reconstructed block modes for motion prediction in the next frame. / 다음 프레임의 움직임을 예측할 복호 블록 모드. */
    Vp9BlockMode[] modes;
    /** Pictures referenced by this frame, ordered Last, Golden, AltRef. / LAST, GOLDEN, ALTREF 순서로 참조하는 화면. */
    private Vp9Picture[] reference;
    /** Cached horizontal reference scaling ratios. / 캐시한 가로 참조 배율. */
    private int[] scaleX;
    /** Cached vertical reference scaling ratios. / 캐시한 세로 참조 배율. */
    private int[] scaleY;
    /** Fractional interpolation workspace for one reconstructed frame. / 복원 화면 하나의 부분 화소 보간 작업 공간. */
    private Vp9InterPredictor interPredictor;

    /** Allocates planar storage for a validated frame.
     * 검증한 프레임의 평면 저장소를 할당한다.
     * @param header validated frame header / 검증된 프레임 헤더
     */
    private Vp9Picture(Vp9FrameHeader header) {
        size = header.size;
        colorSpace = header.size.color.space;
        fullRange = header.size.color.fullRange;
        int stride = (header.size.width + 63) & ~63;
        int rows = (header.size.height + 63) & ~63;
        int width = (header.size.width + 7) & ~7;
        int height = (header.size.height + 7) & ~7;
        strides = new int[] { stride, stride / 2, stride / 2 };
        widths = new int[] { width, width / 2, width / 2 };
        heights = new int[] { height, height / 2, height / 2 };
        lossless = header.lossless;
        int depth = header.size.color.depth;
        for (int i = 0; i < dc.length; i++) { // 각 세그먼트의 휘도·색차 양자화 변화량을 적용한다.
            int base = header.segments.adjust(i, Vp9Segments.QUANTIZER, header.baseQuantizer, 255);
            dc[i][0] = Vp9Quantizers.get(depth, 0, base + header.lumaDc);
            dc[i][1] = dc[i][2] = Vp9Quantizers.get(depth, 0, base + header.chromaDc);
            ac[i][0] = Vp9Quantizers.get(depth, 1, base);
            ac[i][1] = ac[i][2] = Vp9Quantizers.get(depth, 1, base + header.chromaAc);
        }
        for (int plane = 0; plane < 3; plane++) { // 부분 슈퍼블록에서 변환이 차지할 공간까지 할당한다.
            samples[plane] = new short[strides[plane] * (plane == 0 ? rows : rows / 2)];
        }
    }

    /** Reconstructs and filters one intra frame.
     * 인트라 프레임 하나를 복원하고 필터를 적용한다.
     * @param data the frame packet / 프레임 패킷
     * @param header the validated uncompressed header / 검증된 비압축 헤더
     * @param compressed the decoded probabilities / 압축 헤더의 복호 확률
     * @return reconstructed frame / 복원한 프레임
     * @throws MediaException for invalid or unsupported data / 잘못되었거나 미지원 데이터이면
     */
    static Vp9Picture decode(byte[] data, Vp9FrameHeader header, Vp9CompressedHeader compressed) throws MediaException {
        return decode(data, header, compressed, null, null, null, null);
    }

    /** Reconstructs an intra or inter frame using already decoded reference pictures.
     * 이미 복호한 참조 화면을 이용해 인트라 또는 인터 프레임을 복원한다.
     * @param data source packet / 원본 패킷
     * @param header frame header / 프레임 헤더
     * @param compressed decoded probability context / 복호한 확률 문맥
     * @param slots previously refreshed reference slots / 이전에 갱신한 참조 슬롯
     * @param previous previous mode grid when allowed / 허용할 경우 이전 모드 격자
     * @param priorSegments previous segment grid when allowed / 허용할 경우 이전 세그먼트 격자
     * @param counts probability observations or null / 확률 관측치 또는 null
     * @return the reconstructed frame / 복원한 화면
     * @throws MediaException if the frame or its references are invalid / 프레임 또는 참조가 잘못되었으면
     */
    static Vp9Picture decode(byte[] data, Vp9FrameHeader header, Vp9CompressedHeader compressed, Vp9Picture[] slots,
            Vp9BlockMode[] previous, Vp9BlockMode[] priorSegments, Vp9ProbabilityCounts counts) throws MediaException {
        Vp9Picture frame = new Vp9Picture(header);
        if (!header.intra) { // 세 참조의 배율은 블록 복호를 시작하기 전에 검증한다.
            frame.reference = new Vp9Picture[3];
            frame.scaleX = new int[3];
            frame.scaleY = new int[3];
            frame.interPredictor = new Vp9InterPredictor(frame.size.color.depth);
            for (int i = 0; i < 3; i++) { // LAST, GOLDEN, ALTREF 순서로 참조 화면을 찾는다.
                Vp9Picture picture = slots == null ? null : slots[header.referenceSlots[i]];
                if (picture == null) {
                    throw new MediaException(MediaException.Kind.CORRUPT, "missing reconstructed VP9 reference");
                }
                frame.reference[i] = picture;
                frame.scaleX[i] = Vp9InterPredictor.scale(frame.size.width, picture.size.width);
                frame.scaleY[i] = Vp9InterPredictor.scale(frame.size.height, picture.size.height);
            }
        }
        frame.modes = Vp9VideoTile.decode(data, header, compressed, frame, previous, priorSegments, counts);
        if (header.filterLevel != 0) { // 전체 화면 복원 뒤, 외부에 표본을 전달하기 전에 경계를 필터링한다.
            new Vp9LoopFilter(header, frame.modes).apply(frame.samples, frame.strides);
        }
        frame.reference = null;
        frame.scaleX = null;
        frame.scaleY = null;
        frame.interPredictor = null;
        return frame;
    }

    /** Predicts the plane blocks from one or two reconstructed references. / 하나 또는 두 복원 참조로 평면의 블록을 예측한다. */
    public void predictInter(int row, int column, int width, int height, Vp9BlockMode mode) throws MediaException {
        boolean small = width < 8 || height < 8;
        int refs = mode.second == 0 ? 1 : 2;
        for (int plane = 0; plane < 3; plane++) { // 휘도와 두 색차 평면을 각각 예측한다.
            int sub = plane == 0 ? 0 : 1;
            int w = plane == 0 ? width : mode.width / 2;
            int h = plane == 0 ? height : mode.height / 2;
            int top = row * 8 >> sub;
            int left = column * 8 >> sub;
            for (int y = 0; y < (mode.height >> sub); y += h) { // 8×8보다 작은 휘도 분할을 해당 벡터로 따로 처리한다.
                for (int x = 0; x < (mode.width >> sub); x += w) {
                    int part = (y / 4) * 2 + x / 4;
                    for (int ref = 0; ref < refs; ref++) { // 두 번째 참조가 있으면 첫 예측과 평균을 낸다.
                        int name = (ref == 0 ? mode.first : mode.second) - 1;
                        Vp9Picture picture = reference[name];
                        Vp9MotionVector[] vectors = mode.motion[ref];
                        Vp9MotionVector mv = small && plane != 0 ? average(vectors) : vectors[part];
                        int xScale = scaleX[name];
                        int yScale = scaleY[name];
                        int destX = left + x;
                        int destY = top + y;
                        int refX = Vp9InterPredictor.start(destX, column, mode.width / 8, widths[0] / 8, mv.column, sub, xScale);
                        int refY = Vp9InterPredictor.start(destY, row, mode.height / 8, heights[0] / 8, mv.row, sub, yScale);
                        int stride = strides[plane];
                        interPredictor.write(picture.samples[plane], picture.strides[plane], (picture.size.width + sub) >> sub,
                                (picture.size.height + sub) >> sub, refX, refY, Vp9InterPredictor.step(xScale),
                                Vp9InterPredictor.step(yScale), w, h, mode.filter, samples[plane], destY * stride + destX, stride, ref != 0);
                    }
                }
            }
        }
    }

    /** Averages four luma subblock vectors for 4:2:0 chroma. / 4:2:0 색차를 위해 네 휘도 서브블록의 벡터를 평균한다.
     * @param vectors four decoded luma vectors / 복호한 휘도 벡터 네 개
     * @return chroma predictor displacement / 색차 예측 이동량
     */
    private static Vp9MotionVector average(Vp9MotionVector[] vectors) {
        int row = 0;
        int column = 0;
        for (Vp9MotionVector vector : vectors) { // 서브블록마다 같은 가중치를 부여한다.
            row += vector.row;
            column += vector.column;
        }
        return new Vp9MotionVector((row + (row < 0 ? -2 : 2)) / 4, (column + (column < 0 ? -2 : 2)) / 4);
    }

    /** Predicts and reconstructs one transform in raster order. / 래스터 순서의 변환 하나를 예측하고 복원한다. */
    public void transform(int plane, int x, int y, int size, int prediction, boolean leftAvailable, boolean notOnRight,
            Vp9TransformCoefficients.Type type, int segment,
            Vp9TransformCoefficients residual) throws MediaException {
        int stride = strides[plane];
        int depth = this.size.color.depth;
        int maximum = (1 << depth) - 1;
        short[] image = samples[plane];
        if (prediction < 0 && (residual == null || residual.end == 0)) {
            return;
        }
        int[] pred;
        if (prediction < 0) { // 인터 예측은 세 평면의 잔차를 읽기 전에 이미 복원했다.
            pred = new int[size * size];
            for (int row = 0; row < size; row++) { // 해당 변환이 덮는 예측 표본을 읽는다.
                for (int col = 0; col < size; col++) { // 행의 표본을 부호 없는 값으로 해석한다.
                    pred[row * size + col] = image[(y + row) * stride + x + col];
                }
            }
        } else {
            pred = Vp9IntraPredictor.predict(image, stride, widths[plane], heights[plane], x, y, size, prediction, leftAvailable, notOnRight, depth);
        }
        if (residual != null && residual.end != 0) {
            int[] transformed = residual.samples;
            int dcValue = dc[segment][plane];
            int acValue = ac[segment][plane];
            if (lossless) { // 무손실은 가역 변환을, 손실은 예측 방향에 맞는 역변환을 적용한다.
                if (dcValue != 4 || acValue != 4) { // 세그먼트가 양자화를 바꾼 경우 역양자화 뒤 첫 패스의 이동을 적용한다.
                    for (int i = 0; i < transformed.length; i++) {
                        transformed[i] = (transformed[i] * (i == 0 ? dcValue : acValue)) >> 2;
                    }
                }
                for (int row = 0; row < 4; row++) { // 무손실 승수 4는 첫 패스의 2비트 이동과 상쇄된다.
                    inverseWalsh(transformed, row * 4, 1);
                }
                for (int col = 0; col < 4; col++) { // 가로 결과에 세로 변환을 적용한다.
                    inverseWalsh(transformed, col, 4);
                }
            } else {
                inverse.apply(transformed, size, type, dcValue, acValue, depth);
            }
            for (int i = 0; i < pred.length; i++) { // 예측 값에 잔차를 합치고 표본 범위로 제한한다.
                pred[i] = Math.max(0, Math.min(maximum, pred[i] + transformed[i]));
            }
        }
        for (int row = 0; row < size; row++) { // 복원한 표본을 평면에 쓴다.
            int at = (y + row) * stride + x;
            for (int col = 0; col < size; col++) { // 현재 변환 행을 순서대로 기록한다.
                image[at + col] = (short) pred[row * size + col];
            }
        }
    }

    /** Applies the reversible one-dimensional VP9 inverse WHT butterfly. / 가역 1차원 VP9 역 WHT 버터플라이를 적용한다.
     * @param values the transform coefficients / 변환 계수
     * @param start first coefficient position / 첫 계수 위치
     * @param step distance between coefficients / 계수 사이의 간격
     */
    private static void inverseWalsh(int[] values, int start, int step) {
        int a = values[start];
        int c = values[start + step];
        int d = values[start + 2 * step];
        int b = values[start + 3 * step];
        a += c;
        d -= b;
        int e = (a - d) >> 1;
        b = e - b;
        c = e - c;
        values[start] = a - b;
        values[start + step] = b;
        values[start + 2 * step] = c;
        values[start + 3 * step] = d + c;
    }
}
