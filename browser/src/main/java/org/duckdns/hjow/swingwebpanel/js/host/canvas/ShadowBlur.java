package org.duckdns.hjow.swingwebpanel.js.host.canvas;

/**
 * The Gaussian blur of canvas shadows: <code>shadowBlur</code> is twice the standard deviation of the Gaussian that is applied to the alpha
 * of the shadow. The blur is separable (one horizontal and one vertical pass over a float array) so its cost grows with the radius and not
 * with its square.
 * <p>
 * 캔버스 그림자의 가우시안 번짐: <code>shadowBlur</code> 는 그림자의 알파에 적용하는 가우시안 표준편차의 두 배이다. 번짐은 분리 가능하여(float 배열에
 * 가로와 세로 한 번씩) 비용이 반지름의 제곱이 아니라 반지름에 비례한다.
 */
final class ShadowBlur {

    /**
     * Private constructor: static helper class.
     * <p>
     * 비공개 생성자: 정적 도우미 클래스이다.
     */
    private ShadowBlur() {
    }

    /**
     * Returns the number of pixels around a shape that a blur of a given <code>shadowBlur</code> can reach (three standard deviations).
     * <p>
     * 주어진 <code>shadowBlur</code> 의 번짐이 도형 둘레로 닿는 화소 수(표준편차의 세 배)를 반환한다.
     *
     * @param blur the value of <code>shadowBlur</code> / <code>shadowBlur</code> 값
     * @return the extent in pixels / 번짐 범위(화소)
     */
    static int extent(double blur) {
        return blur <= 0 ? 0 : (int) Math.ceil(blur / 2 * 3);
    }

    /**
     * Blurs the values of an array that holds a rectangle of <code>w * h</code> alpha values in place; values outside the rectangle count as 0.
     * <p>
     * <code>w * h</code> 개의 알파 값이 든 사각형 배열을 제자리에서 번지게 한다. 사각형 밖의 값은 0 으로 본다.
     *
     * @param alpha the alpha values 0..255 / 알파 값 0..255
     * @param w     the width / 너비
     * @param h     the height / 높이
     * @param blur  the value of <code>shadowBlur</code> / <code>shadowBlur</code> 값
     */
    static void blur(float[] alpha, int w, int h, double blur) {
        double sigma = blur / 2;
        if (sigma <= 0 || w <= 0 || h <= 0) {
            return;
        }
        int radius = (int) Math.ceil(sigma * 3);
        float[] kernel = new float[radius * 2 + 1];
        double sum = 0;
        // 가우시안 가중치를 계산한다.
        for (int i = -radius; i <= radius; i++) {
            double v = Math.exp(-(i * i) / (2 * sigma * sigma));
            kernel[i + radius] = (float) v;
            sum += v;
        }
        // 가중치의 합이 1 이 되도록 정규화한다.
        for (int i = 0; i < kernel.length; i++) {
            kernel[i] = (float) (kernel[i] / sum);
        }
        float[] temp = new float[alpha.length];
        int top = h;
        int bottom = -1;
        // 가로 방향으로 한 번 번지게 한다. 0 은 더해도 값이 바뀌지 않으므로 0 이 아닌 구간만 더한다.
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int first = 0;
            // 행에서 0 이 아닌 첫 값을 찾는다.
            while (first < w && alpha[row + first] == 0) {
                first++;
            }
            if (first == w) {
                continue;
            }
            int last = w - 1;
            // 행에서 0 이 아닌 마지막 값을 찾는다.
            while (alpha[row + last] == 0) {
                last--;
            }
            top = Math.min(top, y);
            bottom = y;
            int end = Math.min(w - 1, last + radius);
            // 값이 닿는 화소마다 커널이 닿는 이웃의 가중합을 구한다.
            for (int x = Math.max(0, first - radius); x <= end; x++) {
                float acc = 0;
                int from = Math.max(first, x - radius);
                int to = Math.min(last, x + radius);
                int shift = radius - x;
                // 왼쪽부터 차례로 더한다.
                for (int k = from; k <= to; k++) {
                    acc += alpha[row + k] * kernel[k + shift];
                }
                temp[row + x] = acc;
            }
        }
        float[] line = new float[w];
        // 세로 방향으로 한 번 번지게 한다. 화소마다 위에서부터 더하는 순서를 지키면서 행 단위로 계산한다.
        for (int y = 0; y < h; y++) {
            java.util.Arrays.fill(line, 0);
            int from = Math.max(top, y - radius);
            int to = Math.min(bottom, y + radius);
            // 커널이 닿는 행을 위에서부터 더한다.
            for (int k = from; k <= to; k++) {
                float weight = kernel[k - y + radius];
                int row = k * w;
                // 행의 화소마다 가중치를 곱해 더한다.
                for (int x = 0; x < w; x++) {
                    line[x] += temp[row + x] * weight;
                }
            }
            System.arraycopy(line, 0, alpha, y * w, w);
        }
    }
}
