package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Verifies source color conversion from XYB and centered JFIF YCbCr.
 * <p>
 * XYB 및 중심화한 JFIF YCbCr의 원본 색 변환을 검증한다.
 */
public final class JpegXlSourceColorTest {
    /** Checks that the SDR mapping anchors black and peak light while preserving a neutral ramp. / SDR 매핑에서 검정과 최고 밝기를 고정하고 중성 밝기 단계가 유지되는지 확인한다. */
    public void testHdrToneRange() {
        JpegXlImageMetadata.Tone tone = new JpegXlImageMetadata.Tone(1000, 0, false, 0);
        // 두 전달 함수를 차례로 시험한다.
        for (int transfer : new int[] {16, 18}) {
            JpegXlToneMap mapper = new JpegXlToneMap(tone, transfer, false, JpegXlToneMap.SRGB_LUMA);
            double previous = -1;
            // 0부터 1까지의 입력 구간을 훑는다.
            for (int i = 0; i <= 10; i++) {
                double value = i / 10.0;
                double[] gray = {value, value, value};
                mapper.map(gray);
                Check.isTrue(gray[0] > previous, "light ramp increases");
                Check.isTrue(Math.abs(gray[0] - gray[1]) < 1e-8 && Math.abs(gray[1] - gray[2]) < 1e-8, "gray stays neutral");
                previous = gray[0];
            }
            Check.isTrue(Math.abs(1 - previous) < 1e-6, "HDR peak maps to SDR white");
        }
    }

    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlSourceColorTest() {
    }

    /** Uses a custom identity matrix and zero biases to check the XYB cube and DC scale. / 사용자 항등 행렬과 0 바이어스로 XYB의 세제곱 및 DC 배율을 확인한다. */
    public void testCustomMatrixAndModularDequantization() throws MediaException {
        String hex = "00f000000000000000f000000000000000f0000000000000000000000000000000";
        byte[] bytes = new byte[hex.length() / 2];
        // 16진수 두 자리를 한 바이트로 바꾼다.
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        JpegXlTransformData transform = JpegXlTransformData.read(new JpegXlBits(bytes), true);
        JpegXlSourceColor source = new JpegXlSourceColor(transform, 255);
        float[][] output = new float[3][1];
        JpegXlSourceColor.modularPlanes(new int[][] {{256}, {0}, {-128}}, output, new float[] {1f / 4096, 1f / 512, 1f / 256});
        source.xyb(output);
        // 원본 채널마다 선형 값을 확인한다.
        for (float[] channel : output) {
            Check.isTrue(Math.abs(channel[0] - 0.38857f) < 0.00001f, "each source channel has linear value 1/8");
        }
    }

    /** Checks zero-luma and saturated red against separate JFIF values. / 영 휘도와 포화 빨강을 별도로 계산한 JFIF 값과 비교한다. */
    public void testCenteredYcbcr() {
        float[][] planes = {{0f, -0.168736f}, {-128f / 255f, 0.299f - 128f / 255f}, {0f, 0.5f}};
        JpegXlSourceColor.ycbcr(planes);
        // 채널마다 검정 표본을 확인한다.
        for (float[] channel : planes) {
            Check.equal(Float.valueOf(0), Float.valueOf(channel[0]), "black sample");
        }
        Check.isTrue(Math.abs(planes[0][1] - 1) < 0.00001f, "red channel");
        Check.isTrue(Math.abs(planes[1][1]) < 0.00001f, "green channel");
        Check.isTrue(Math.abs(planes[2][1]) < 0.00001f, "blue channel");
    }
}
