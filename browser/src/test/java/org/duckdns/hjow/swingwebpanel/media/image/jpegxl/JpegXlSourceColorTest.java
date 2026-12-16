package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Verifies source color conversion from XYB and centered JFIF YCbCr.
 * <p>
 * XYB 및 중심화한 JFIF YCbCr의 원본 색 변환을 검증한다.
 */
public final class JpegXlSourceColorTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlSourceColorTest() {
    }

    /** Uses a custom identity matrix and zero biases to check the XYB cube and DC scale. / 사용자 항등 행렬과 0 바이어스로 XYB의 세제곱 및 DC 배율을 확인한다. */
    public void testCustomMatrixAndModularDequantization() throws MediaException {
        String hex = "00f000000000000000f000000000000000f0000000000000000000000000000000";
        byte[] bytes = new byte[hex.length() / 2];
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        JpegXlTransformData transform = JpegXlTransformData.read(new JpegXlBits(bytes), true);
        JpegXlSourceColor source = new JpegXlSourceColor(transform, 255);
        float[][] output = new float[3][1];
        JpegXlSourceColor.modularPlanes(new int[][] {{256}, {0}, {-128}}, output, new float[] {1f / 4096, 1f / 512, 1f / 256});
        source.xyb(output);
        for (float[] channel : output) {
            Check.isTrue(Math.abs(channel[0] - 0.38857f) < 0.00001f, "each source channel has linear value 1/8");
        }
    }

    /** Checks zero-luma and saturated red against separate JFIF values. / 영 휘도와 포화 빨강을 별도로 계산한 JFIF 값과 비교한다. */
    public void testCenteredYcbcr() {
        float[][] planes = {{0f, -0.168736f}, {-128f / 255f, 0.299f - 128f / 255f}, {0f, 0.5f}};
        JpegXlSourceColor.ycbcr(planes);
        for (float[] channel : planes) {
            Check.equal(Float.valueOf(0), Float.valueOf(channel[0]), "black sample");
        }
        Check.isTrue(Math.abs(planes[0][1] - 1) < 0.00001f, "red channel");
        Check.isTrue(Math.abs(planes[1][1]) < 0.00001f, "green channel");
        Check.isTrue(Math.abs(planes[2][1]) < 0.00001f, "blue channel");
    }
}
