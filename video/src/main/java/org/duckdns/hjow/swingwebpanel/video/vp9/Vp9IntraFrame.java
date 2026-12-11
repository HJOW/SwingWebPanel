package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reconstructs and loop-filters Profile 0 intra frame samples.
 * Uses one unsegmented tile.
 * <p>
 * Profile 0 인트라 프레임 표본을 복원하고 경계 필터를 적용한다.
 * 세그먼트가 없는 타일 한 개를 사용한다.
 */
final class Vp9IntraFrame implements Vp9IntraTile.TransformReceiver {

    /** Raster samples of the three planes, padded to the superblock grid. / 슈퍼블록 격자까지 확장한 세 평면의 래스터 표본. */
    final byte[][] samples = new byte[3][];
    /** Raster strides in bytes. / 바이트 단위의 래스터 행 간격. */
    final int[] strides;
    /** Prediction heights measured in mode-info units. / 모드 정보 단위의 평면별 예측 높이. */
    private final int[] heights;
    /** Prediction widths measured in mode-info units. / 모드 정보 단위의 평면별 예측 너비. */
    private final int[] widths;
    /** Reversible transform selection for the frame. / 프레임의 가역 변환 선택 정보. */
    private final boolean lossless;
    /** Inverse DCT and ADST workspace. / 역 DCT 및 ADST 작업 공간. */
    private final Vp9InverseTransform inverse = new Vp9InverseTransform();
    /** DC multipliers for the three planes. / 세 평면의 DC 승수. */
    private final int[] dc;
    /** AC multipliers for the three planes. / 세 평면의 AC 승수. */
    private final int[] ac;

    /** Allocates planar storage for a validated frame.
     * 검증한 프레임의 평면 저장소를 할당한다.
     * @param header validated frame header / 검증된 프레임 헤더
     */
    private Vp9IntraFrame(Vp9FrameHeader header) {
        int stride = (header.size.width + 63) & ~63;
        int rows = (header.size.height + 63) & ~63;
        int width = (header.size.width + 7) & ~7;
        int height = (header.size.height + 7) & ~7;
        strides = new int[] { stride, stride / 2, stride / 2 };
        widths = new int[] { width, width / 2, width / 2 };
        heights = new int[] { height, height / 2, height / 2 };
        lossless = header.lossless;
        int base = header.baseQuantizer;
        int uvDc = Vp9Quantizers.get(0, base + header.chromaDc);
        int uvAc = Vp9Quantizers.get(1, base + header.chromaAc);
        dc = new int[] { Vp9Quantizers.get(0, base + header.lumaDc), uvDc, uvDc };
        ac = new int[] { Vp9Quantizers.get(1, base), uvAc, uvAc };
        for (int plane = 0; plane < 3; plane++) { // 부분 슈퍼블록에서 변환이 차지할 공간까지 할당한다.
            samples[plane] = new byte[strides[plane] * (plane == 0 ? rows : rows / 2)];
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
    static Vp9IntraFrame decode(byte[] data, Vp9FrameHeader header, Vp9CompressedHeader compressed) throws MediaException {
        Vp9IntraFrame frame = new Vp9IntraFrame(header);
        Vp9IntraBlockMode[] modes = Vp9IntraTile.decode(data, header, compressed, frame);
        if (header.filterLevel != 0) { // 전체 화면 복원 뒤, 외부에 표본을 전달하기 전에 경계를 필터링한다.
            new Vp9IntraLoopFilter(header, modes).apply(frame.samples, frame.strides);
        }
        return frame;
    }

    /** Predicts and reconstructs one transform in raster order. / 래스터 순서의 변환 하나를 예측하고 복원한다. */
    public void transform(int plane, int x, int y, int size, int prediction, boolean notOnRight, Vp9TransformCoefficients.Type type,
            Vp9TransformCoefficients residual) throws MediaException {
        int stride = strides[plane];
        byte[] image = samples[plane];
        int[] pred = Vp9IntraPredictor.predict(image, stride, widths[plane], heights[plane], x, y, size, prediction, notOnRight);
        if (residual != null && residual.end != 0) {
            int[] transformed = residual.samples;
            if (lossless) { // 무손실은 가역 변환을, 손실은 예측 방향에 맞는 역변환을 적용한다.
                for (int row = 0; row < 4; row++) { // 무손실 승수 4는 첫 패스의 2비트 이동과 상쇄된다.
                    inverseWalsh(transformed, row * 4, 1);
                }
                for (int col = 0; col < 4; col++) { // 가로 결과에 세로 변환을 적용한다.
                    inverseWalsh(transformed, col, 4);
                }
            } else {
                inverse.apply(transformed, size, type, dc[plane], ac[plane]);
            }
            for (int i = 0; i < pred.length; i++) { // 예측 값에 잔차를 합치고 표본 범위로 제한한다.
                pred[i] = Math.max(0, Math.min(255, pred[i] + transformed[i]));
            }
        }
        for (int row = 0; row < size; row++) { // 복원한 표본을 평면에 쓴다.
            int at = (y + row) * stride + x;
            for (int col = 0; col < size; col++) { // 현재 변환 행을 순서대로 기록한다.
                image[at + col] = (byte) pred[row * size + col];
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
