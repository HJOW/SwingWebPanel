package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// AFV basis from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

/**
 * Reconstructs the JPEG XL transforms formed by multiple sub-blocks of an 8×8 block.
 * <p>
 * 여러 하위 블록으로 나뉜 JPEG XL 8×8 변환을 복원한다.
 */
final class JpegXlVarDctSpecial {
    /** Inverse AFV basis, indexed by coefficient then sample within the 4×4 corner. / 4×4 모서리의 계수와 표본 순서로 접근하는 AFV 역변환 기저. */
    private static final float[][] AFV = {
        {0.25f, 0.25f, 0.25f, 0.25f, 0.25f, 0.25f, 0.25f, 0.25f,
         0.25f, 0.25f, 0.25f, 0.25f, 0.25f, 0.25f, 0.25f, 0.25f},
        {0.876902938f, 0.220651805f, -0.101400502f, -0.101400502f, 0.220651805f, -0.101400502f, -0.101400502f, -0.101400502f,
         -0.101400502f, -0.101400502f, -0.101400502f, -0.101400502f, -0.101400502f, -0.101400502f, -0.101400502f, -0.101400502f},
        {0, 0, 0.40670076f, 0.444448173f, 0, 0, 0.195743993f, 0.29291001f,
         -0.40670076f, -0.195743993f, 0, 0.113790743f, -0.444448173f, -0.29291001f, -0.113790743f, 0},
        {0, 0, -0.21255748f, 0.308549702f, 0, 0.470670223f, -0.162120521f, 0,
         -0.21255748f, -0.162120521f, -0.470670223f, -0.146429181f, 0.308549702f, 0, -0.146429181f, 0.425114959f},
        {0, -0.707106769f, 0, 0, 0.707106769f, 0, 0, 0,
         0, 0, 0, 0, 0, 0, 0, 0},
        {-0.41053775f, 0.623548508f, -0.0643507168f, -0.0643507168f, 0.623548508f, -0.0643507168f, -0.0643507168f, -0.0643507168f,
         -0.0643507168f, -0.0643507168f, -0.0643507168f, -0.0643507168f, -0.0643507168f, -0.0643507168f, -0.0643507168f, -0.0643507168f},
        {0, 0, -0.451755673f, 0.158545032f, 0, -0.0403851531f, 0.00741822645f, 0.393510342f,
         -0.451755673f, 0.00741822645f, 0.11074166f, 0.0829816312f, 0.158545032f, 0.393510342f, 0.0829816312f, -0.451755673f},
        {0, 0, -0.304684758f, 0.511261642f, 0, 0, -0.290480137f, -0.0657870173f,
         0.304684758f, 0.290480137f, 0, -0.238897741f, -0.511261642f, 0.0657870173f, 0.238897741f, 0},
        {0, 0, 0.301792949f, 0.257923633f, 0, 0.162723407f, 0.0952002257f, 0,
         0.301792949f, 0.0952002257f, -0.162723407f, -0.353123844f, 0.257923633f, 0, -0.353123844f, -0.603585899f},
        {0, 0, 0.408248305f, 0, 0, 0, 0, -0.408248305f,
         -0.408248305f, 0, 0, -0.408248305f, 0, 0.408248305f, 0.408248305f, 0},
        {0, 0, 0.174786702f, 0.0812611207f, 0, 0, -0.367539793f, -0.30788222f,
         -0.174786702f, 0.367539793f, 0, 0.482668906f, -0.0812611207f, 0.30788222f, -0.482668906f, 0},
        {0, 0, -0.211056009f, 0.185671806f, 0, 0, 0.492158592f, -0.385250151f,
         0.211056009f, -0.492158592f, 0, 0.174194127f, -0.185671806f, 0.385250151f, -0.174194127f, 0},
        {0, 0, -0.142660841f, -0.341644675f, 0, 0.736749768f, 0.246271074f, -0.0857401937f,
         -0.142660841f, 0.246271074f, 0.14883399f, -0.0476868041f, -0.341644675f, -0.0857401937f, -0.0476868041f, -0.142660841f},
        {0, 0, -0.138135403f, 0.330228269f, 0, 0.0875511467f, -0.0794670656f, -0.461337477f,
         -0.138135403f, -0.0794670656f, 0.497246474f, 0.125380591f, 0.330228269f, -0.461337477f, 0.125380591f, -0.138135403f},
        {0, 0, -0.174376026f, 0.0702790692f, 0, -0.292102665f, 0.362381727f, 0,
         -0.174376026f, 0.362381727f, 0.292102665f, -0.432660788f, 0.0702790692f, 0, -0.432660788f, 0.348752052f},
        {0, 0, 0.113549873f, -0.0741750449f, 0, 0.194028929f, -0.435190499f, 0.219186842f,
         0.113549873f, -0.435190499f, 0.555044353f, -0.254682779f, -0.0741750449f, 0.219186842f, -0.254682779f, 0.113549873f},
    };

    /** This class only groups transform functions. / 이 클래스는 변환 함수만 모아 둔다. */
    private JpegXlVarDctSpecial() {
    }

    /** Restores an identity, DCT2, split DCT, or AFV block. / 항등·DCT2·분할 DCT·AFV 블록을 복원한다. */
    static void inverse(int strategy, float[] coefficients, float[] output, int offset, int stride) {
        switch (strategy) {
        case 1:
        case 3:
            fourQuarters(coefficients, output, offset, stride, strategy == 1);
            break;
        case 2:
            hierarchical(coefficients, output, offset, stride);
            break;
        case 12:
        case 13:
            twoHalves(coefficients, output, offset, stride, strategy == 13);
            break;
        default:
            afv(coefficients, output, offset, stride, strategy - 14);
        }
    }

    /** Reconstructs the four independent 4×4 quadrants. / 독립적인 4×4 사분면 네 개를 복원한다. */
    private static void fourQuarters(float[] input, float[] output, int offset, int stride, boolean identity) {
        float[] local = new float[16];
        // 8×8 블록의 네 4×4 사분면을 따로 역변환한다.
        for (int y = 0; y < 2; y++) {
            for (int x = 0; x < 2; x++) {
                int at = offset + 4 * (y * stride + x);
                float horizontal = x == 0 ? input[8] : -input[8];
                float vertical = y == 0 ? input[1] : -input[1];
                local[0] = input[0] + horizontal + vertical + (x == y ? input[9] : -input[9]);
                extract(input, local, 4, y, x, 2, 2);
                if (identity) {
                    identity(local, output, at, stride);
                } else {
                    JpegXlVarDctSpatial.idct(local, 4, 4, output, at, stride);
                }
            }
        }
    }

    /** Reconstructs one residual quadrant around its average. / 한 사분면의 잔차를 평균값을 기준으로 복원한다. */
    private static void identity(float[] local, float[] output, int offset, int stride) {
        float sum = 0;
        // 첫 값 이외의 잔차 합을 구해 평균 보정에 쓴다.
        for (int i = 1; i < local.length; i++) {
            sum += local[i];
        }
        float anchor = local[0] - sum / 16;
        // 기준값에 잔차를 더해 4×4 영역을 채운다.
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                output[offset + y * stride + x] = anchor + local[y * 4 + x];
            }
        }
        output[offset] = anchor + local[5];
        output[offset + stride + 1] = anchor;
    }

    /** Expands each level of the hierarchical DCT2 transform. / 계층적 DCT2 변환의 각 단계를 펼친다. */
    private static void hierarchical(float[] input, float[] output, int offset, int stride) {
        float[] block = input.clone();
        float[] next = new float[64];
        // 계수 영역을 두 배씩 넓혀 2×2 역 DCT를 계층적으로 적용한다.
        for (int half = 1; half < 8; half *= 2) {
            for (int y = 0; y < half; y++) {
                // 현재 단계 영역의 네 계수를 묶어 2×2 표본 블록으로 바꾼다.
                for (int x = 0; x < half; x++) {
                    int source = y * 8 + x, target = 2 * y * 8 + 2 * x;
                    float dc = block[source], a = block[source + half];
                    float b = block[source + half * 8], c = block[source + half * 9];
                    next[target] = dc + a + b + c;
                    next[target + 1] = dc + a - b - c;
                    next[target + 8] = dc - a + b - c;
                    next[target + 9] = dc - a - b + c;
                }
            }
            // 이번 단계의 결과를 다음 단계의 입력으로 옮긴다.
            for (int row = 0; row < 2 * half; row++) {
                System.arraycopy(next, row * 8, block, row * 8, 2 * half);
            }
        }
        // 완성한 8×8 표본을 출력 위치에 복사한다.
        for (int row = 0; row < 8; row++) {
            System.arraycopy(block, row * 8, output, offset + row * stride, 8);
        }
    }

    /** Reconstructs the two 8×4 or 4×8 sub-transforms. / 두 개의 8×4 또는 4×8 하위 변환을 복원한다. */
    private static void twoHalves(float[] input, float[] output, int offset, int stride, boolean sideBySide) {
        float[] local = new float[32];
        // 블록을 두 절반으로 나눠 직사각형 역 DCT를 적용한다.
        for (int half = 0; half < 2; half++) {
            local[0] = input[0] + (half == 0 ? input[8] : -input[8]);
            extract(input, local, 8, half, 0, 2, 1);
            int start = offset + 4 * half * (sideBySide ? 1 : stride);
            JpegXlVarDctSpatial.idct(local, sideBySide ? 4 : 8, sideBySide ? 8 : 4, output, start, stride);
        }
    }

    /** Reconstructs the corner-oriented AFV basis and the two remaining sub-transforms. / 모서리 방향 AFV 기저와 나머지 하위 변환 두 개를 복원한다. */
    private static void afv(float[] input, float[] output, int offset, int stride, int corner) {
        int x = corner & 1, y = corner >>> 1;
        float[] local = new float[16];
        local[0] = 4 * (input[0] + input[8] + input[1]);
        extract(input, local, 4, 0, 0, 2, 2);
        int at = offset + 4 * (y * stride + x);
        for (int j = 0; j < 4; j++) {
            for (int i = 0; i < 4; i++) {
                // 네 AFV 방식은 같은 기저를 지정한 모서리로 대칭 이동한다.
                int sample = (y == 0 ? j : 3 - j) * 4 + (x == 0 ? i : 3 - i);
                float value = 0;
                // AFV 기저 벡터를 계수로 가중 합산해 표본 하나를 만든다.
                for (int k = 0; k < local.length; k++) {
                    value += local[k] * AFV[k][sample];
                }
                output[at + j * stride + i] = value;
            }
        }
        local[0] = input[0] + input[8] - input[1];
        extract(input, local, 4, 0, 1, 2, 2);
        JpegXlVarDctSpatial.idct(local, 4, 4, output, offset + 4 * (y * stride + 1 - x), stride);
        float[] other = new float[32];
        other[0] = input[0] - input[8];
        extract(input, other, 8, 1, 0, 2, 1);
        JpegXlVarDctSpatial.idct(other, 8, 4, output, offset + 4 * ((1 - y) * stride), stride);
    }

    /** Extracts interleaved coefficients while retaining the caller's computed DC. / 호출자가 계산한 DC는 유지하며 맞물린 계수를 추출한다. */
    private static void extract(float[] input, float[] local, int width, int y, int x, int rowStep, int columnStep) {
        // 교차 배치된 8×8 계수에서 지정한 부분 행렬의 AC 계수를 뽑는다.
        for (int k = 1; k < local.length; k++) {
            local[k] = input[(y + k / width * rowStep) * 8 + x + k % width * columnStep];
        }
    }
}
