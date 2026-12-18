package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Default kernel tables from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Applies phase-dependent JPEG XL reconstruction kernels.
 * <p>
 * 표본 위치에 따라 좌표가 달라지는 JPEG XL 복원 커널을 적용한다.
 */
final class JpegXlUpsampling {
    /** Upper triangular default weights for 2×, 4× and 8× enlargement. / 2·4·8배 확대의 기본 상삼각 가중치. */
    private static final float[][] DEFAULT = {
        {
            -0.0171620008f, -0.0345230289f, -0.0402217396f, -0.0292101409f, -0.00624644989f,
            0.141110912f, 0.28896755f, 0.00278718001f, -0.0161026698f, 0.566615522f,
            0.0377760716f, -0.0198669396f, -0.03144731f, -0.0118506802f, -0.00213538995f
        },
        {
            -0.0241906699f, -0.0349198692f, -0.0369335115f, -0.0309428498f, -0.00529784989f,
            -0.0166343208f, -0.0355686285f, -0.0388890505f, -0.0351684988f, -0.00989468955f,
            0.236519575f, 0.333929449f, -0.0107354298f, -0.0131318104f, -0.0355669409f,
            0.13048175f, 0.401030242f, 0.0395115018f, -0.0207758397f, 0.46914199f,
            -0.00209269999f, -0.01484589f, -0.0406480618f, 0.189425305f, 0.562798917f,
            0.0667439997f, -0.0233549401f, -0.0355168208f, -0.00754830008f, -0.0226791892f,
            -0.0236357804f, 0.00315804011f, -0.0339909792f, -0.0135951899f, -0.000916530029f,
            -0.00335467001f, -0.0116329398f, -0.0161029398f, -0.00974087976f, -0.00191621995f,
            -0.0109544601f, -0.0319846384f, -0.0445512086f, -0.0279978998f, -0.0064591202f,
            0.0639059916f, 0.229638875f, 0.00630981009f, -0.0189734902f, 0.67537266f,
            0.084833689f, -0.0253499392f, -0.0220519695f, -0.0166799892f, -0.00384442997f
        },
        {
            -0.0292861294f, -0.0370635316f, -0.03783812f, -0.0332455784f, -0.00447632f,
            -0.0251940601f, -0.0375260115f, -0.0390150808f, -0.0366328508f, -0.00646649022f,
            -0.0206640698f, -0.03838633f, -0.0400210097f, -0.039000351f, -0.00901972968f,
            -0.0162639301f, -0.0395414792f, -0.0404662006f, -0.0397962108f, -0.0122448504f,
            0.298953295f, 0.357577085f, -0.0244755205f, -0.0108174803f, -0.0431459397f,
            0.239032194f, 0.411193013f, -0.00573045993f, -0.0145023903f, -0.042468451f,
            0.175676182f, 0.452206433f, 0.0228775702f, -0.0193678308f, -0.0358325504f,
            0.11572472f, 0.474167317f, 0.0628444031f, -0.0268506594f, 0.427200496f,
            -0.0224893894f, -0.0115527296f, -0.0456275493f, 0.286894947f, 0.490938693f,
            -7.89100013e-05f, -0.01545926f, -0.0456265882f, 0.212389201f, 0.539809346f,
            0.0336947404f, -0.0207021106f, -0.0386698805f, 0.142295495f, 0.565934002f,
            0.0804518089f, -0.0288829803f, -0.0368091799f, -0.00542228995f, -0.0292047709f,
            -0.0278857406f, -0.0211817995f, -0.0394240208f, -0.00775547f, -0.0243361406f,
            -0.0319394283f, -0.0203082804f, -0.0404401384f, -0.01074016f, -0.0193082206f,
            -0.0362039916f, -0.0197412502f, -0.0391954482f, -0.0145609304f, -0.000450719992f,
            -0.00360110006f, -0.0102020698f, -0.0123190703f, -0.00638988009f, -0.000715920003f,
            -0.00279122009f, -0.00957114995f, -0.0128832702f, -0.00730937021f, -0.00107782998f,
            -0.00210155989f, -0.00890704989f, -0.0131766796f, -0.00813894998f, -0.00153491006f,
            -0.0212848093f, -0.0417304412f, -0.0483148694f, -0.0329319015f, -0.00525260018f,
            -0.0172032192f, -0.0405273587f, -0.0504570603f, -0.0360731706f, -0.0073803002f,
            -0.0134176398f, -0.0396562889f, -0.0515161604f, -0.0381488614f, -0.0100581897f,
            0.189682737f, 0.330636829f, -0.0130010499f, -0.0137294997f, -0.0401746482f,
            0.137278318f, 0.364022344f, 0.0102789002f, -0.0183210708f, -0.0336507186f,
            0.0873450637f, 0.381942958f, 0.0433822796f, -0.0252599306f, 0.564081252f,
            0.00458351988f, -0.0164822694f, -0.0488786809f, 0.245855197f, 0.620261371f,
            0.0431480706f, -0.02213737f, -0.0415801406f, 0.166372895f, 0.650270224f,
            0.0962163582f, -0.0310138799f, -0.0408274196f, -0.00904519018f, -0.0279092193f,
            -0.0211781804f, 0.00798662007f, -0.0399571098f, -0.0124342702f, -0.02231705f,
            -0.0294626597f, 0.00992054958f, -0.0360028297f, -0.0168491993f, -0.00111684005f,
            -0.00411204016f, -0.0129712997f, -0.0172372498f, -0.0102254497f, -0.00165305997f,
            -0.00313109998f, -0.0121801598f, -0.0176326595f, -0.0112562003f, -0.00231662998f,
            -0.0137414904f, -0.0379762016f, -0.0514293686f, -0.0311730709f, -0.00581914f,
            -0.0106400298f, -0.0360808894f, -0.0527216792f, -0.0337566994f, -0.00795586035f,
            0.0962810367f, 0.271299899f, -0.00353778992f, -0.0173415095f, -0.031539809f,
            0.0568622984f, 0.28500998f, 0.0223059393f, -0.0237495508f, 0.682143271f,
            0.0501804799f, -0.0232085194f, -0.0438361615f, 0.184594736f, 0.715179741f,
            0.108056128f, -0.0326367691f, -0.0363763906f, -0.0139437299f, -0.0251120292f,
            -0.0172863603f, 0.0540733114f, -0.0286756791f, -0.0189313106f, -0.00240854011f,
            -0.00446511013f, -0.0163618699f, -0.0237705298f, -0.0152284801f, -0.00333333993f,
            -0.00819975045f, -0.0296416897f, -0.0449928716f, -0.0274535008f, -0.00612408016f,
            0.0272741597f, 0.194465995f, 0.00159831997f, -0.0223247297f, 0.74982506f,
            0.114526197f, -0.0334804803f, -0.0160568096f, -0.0207033902f, -0.00458223f
        },
    };

    /** Keeps this utility separate from frame and color state. / 프레임 및 색 상태와 독립적으로 사용한다. */
    private JpegXlUpsampling() {
    }

    /** Expands one channel from ceil-divided dimensions, cropping the last phase to the frame edge. / 올림한 축소 치수의 채널 하나를 확대하고 끝 위치를 프레임 경계에 맞춘다. */
    static float[] expand(float[] input, int width, int height, int factor, JpegXlTransformData transform) throws MediaException {
        if (factor == 1) {
            return input;
        }
        int widthIn = divideUp(width, factor), heightIn = divideUp(height, factor);
        if (input.length != (long) widthIn * heightIn || (long) width * height > Integer.MAX_VALUE) {
            throw JpegXlFrameHeader.invalid("invalid JPEG XL upsampling dimensions");
        }
        int scale = Integer.numberOfTrailingZeros(factor) - 1;
        float[] weights = transform.weights[scale] == null ? DEFAULT[scale] : transform.weights[scale];
        float[][] coefficients = kernels(weights, factor);
        float[] result = new float[width * height];
        int[] indices = new int[25];
        // 원본 화소 하나를 배율 크기의 출력 블록으로 확대한다.
        for (int srcY = 0; srcY < heightIn; srcY++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XL upsampling cancelled");
            }
            for (int srcX = 0; srcX < widthIn; srcX++) {
                float min = input[srcY * widthIn + srcX], max = min;
                // 주변 5×5 표본의 위치와 값 범위를 모은다.
                for (int y = 0; y < 5; y++) {
                    int row = JpegXlPostfilter.mirror(srcY + y - 2, heightIn) * widthIn;
                    // 거울 경계를 적용한 가로 다섯 표본의 색인과 최소·최대를 기록한다.
                    for (int x = 0; x < 5; x++) {
                        int source = row + JpegXlPostfilter.mirror(srcX + x - 2, widthIn);
                        indices[y * 5 + x] = source;
                        min = Math.min(min, input[source]);
                        max = Math.max(max, input[source]);
                    }
                }
                int left = srcX * factor, top = srcY * factor;
                // 프레임 경계 안의 출력 위치마다 커널을 적용하고 주변 범위로 제한한다.
                for (int y = 0; y < factor && top + y < height; y++) {
                    for (int x = 0; x < factor && left + x < width; x++) {
                        float value = 0;
                        float[] kernel = coefficients[y * factor + x];
                        // 25개 이웃 표본을 커널 계수로 가중 합산한다.
                        for (int k = 0; k < kernel.length; k++) {
                            value += input[indices[k]] * kernel[k];
                        }
                        result[(top + y) * width + left + x] = Math.max(min, Math.min(max, value));
                    }
                }
            }
        }
        return result;
    }

    /** Unpacks symmetric triangular weights into the mirrored spatial phase kernels. / 대칭 삼각 가중치를 반사한 표본 위치별 공간 커널로 펼친다. */
    private static float[][] kernels(float[] weights, int factor) {
        int half = factor / 2, length = 5 * half;
        float[][] result = new float[factor * factor][25];
        // 출력 위상마다 대칭성을 이용해 전송된 가중치에서 5×5 커널을 펼친다.
        for (int y = 0; y < factor; y++) {
            for (int x = 0; x < factor; x++) {
                float[] coeff = result[y * factor + x];
                int phaseX = x < half ? x : factor - 1 - x;
                int phaseY = y < half ? y : factor - 1 - y;
                for (int ky = 0; ky < 5; ky++) {
                    for (int kx = 0; kx < 5; kx++) {
                        // 뒤쪽 절반의 위치는 앞쪽 커널을 해당 축으로 반사한다.
                        int iy = 5 * phaseY + (y < half ? ky : 4 - ky);
                        int ix = 5 * phaseX + (x < half ? kx : 4 - kx);
                        int low = Math.min(ix, iy), high = Math.max(ix, iy);
                        int triangular = length * low - low * (low - 1) / 2 + high - low;
                        coeff[ky * 5 + kx] = weights[triangular];
                    }
                }
            }
        }
        return result;
    }

    /** Divides positive dimensions with rounding up. / 양수 치수의 몫을 올림한다. */
    static int divideUp(int value, int scale) {
        return 1 + (value - 1) / scale;
    }
}
