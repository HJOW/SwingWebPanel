package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reconstructs Profile 0 lossless intra frames using the reversible 4×4 Walsh-Hadamard transform.
 * Input must contain one unsegmented tile and have the loop filter disabled.
 * <p>
 * 가역 4×4 Walsh-Hadamard 변환으로 Profile 0 무손실 인트라 프레임을 복원한다.
 * 입력은 세그먼트가 없는 타일 한 개이며 루프 필터가 꺼져 있어야 한다.
 */
final class Vp9LosslessFrame implements Vp9IntraTile.TransformReceiver {

    /** Raster samples of the three planes, padded to the mode-info grid. / 모드 정보 격자까지 확장한 세 평면의 래스터 표본. */
    final byte[][] samples = new byte[3][];
    /** Raster strides in bytes. / 바이트 단위의 래스터 행 간격. */
    final int[] strides;
    /** Padded heights of each plane. / 각 평면을 확장한 높이. */
    private final int[] heights;

    /** Allocates planar storage for a validated frame.
     * 검증한 프레임의 평면 저장소를 할당한다.
     * @param width coded width / 부호화 너비
     * @param height coded height / 부호화 높이
     */
    private Vp9LosslessFrame(int width, int height) {
        int stride = (width + 7) & ~7;
        int rows = (height + 7) & ~7;
        strides = new int[] { stride, stride / 2, stride / 2 };
        heights = new int[] { rows, rows / 2, rows / 2 };
        for (int plane = 0; plane < 3; plane++) { // 4:2:0 평면별 모드 정보 격자를 할당한다.
            samples[plane] = new byte[strides[plane] * heights[plane]];
        }
    }

    /** Reconstructs one independent lossless intra frame.
     * 독립 무손실 인트라 프레임 하나를 복원한다.
     * @param data the frame packet / 프레임 패킷
     * @param header the validated uncompressed header / 검증된 비압축 헤더
     * @param compressed the decoded probabilities / 압축 헤더의 복호 확률
     * @return reconstructed frame / 복원한 프레임
     * @throws MediaException for invalid or unsupported data / 잘못되었거나 미지원 데이터이면
     */
    static Vp9LosslessFrame decode(byte[] data, Vp9FrameHeader header, Vp9CompressedHeader compressed) throws MediaException {
        if (!header.lossless || header.filterLevel != 0) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "VP9 lossless frame requires a disabled loop filter");
        }
        Vp9LosslessFrame frame = new Vp9LosslessFrame(header.size.width, header.size.height);
        Vp9IntraTile.decode(data, header, compressed, frame);
        return frame;
    }

    /** Predicts and reconstructs one transform in raster order. / 래스터 순서의 변환 하나를 예측하고 복원한다. */
    public void transform(int plane, int x, int y, int size, int prediction, boolean notOnRight, Vp9TransformCoefficients.Type type,
            Vp9TransformCoefficients residual) throws MediaException {
        if (size != 4) {
            throw new MediaException(MediaException.Kind.CORRUPT, "VP9 lossless transform must be 4x4");
        }
        int stride = strides[plane];
        byte[] image = samples[plane];
        int[] pred = Vp9IntraPredictor.predict(image, stride, stride, heights[plane], x, y, size, prediction, notOnRight);
        if (residual != null && residual.end != 0) {
            int[] transformed = residual.samples;
            // 무손실 양자화 값은 4이고 첫 가로 패스에서 바로 2비트를 되돌리므로 양자화 계수부터 변환한다.
            for (int row = 0; row < 4; row++) {
                inverseWalsh(transformed, row * 4, 1);
            }
            for (int col = 0; col < 4; col++) { // 가로 결과에 세로 변환을 적용한다.
                inverseWalsh(transformed, col, 4);
            }
            for (int i = 0; i < pred.length; i++) { // 예측 값에 잔차를 합치고 표본 범위로 제한한다.
                pred[i] = Math.max(0, Math.min(255, pred[i] + transformed[i]));
            }
        }
        for (int row = 0; row < 4; row++) { // 복원한 표본을 평면에 쓴다.
            int at = (y + row) * stride + x;
            for (int col = 0; col < 4; col++) {
                image[at + col] = (byte) pred[row * 4 + col];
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
