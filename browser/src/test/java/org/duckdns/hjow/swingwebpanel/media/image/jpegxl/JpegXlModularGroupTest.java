package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks complete Modular group sample restoration with independent and synthetic streams.
 * <p>
 * 독립 및 합성 스트림으로 Modular 그룹의 표본 복원을 검증한다.
 */
public final class JpegXlModularGroupTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlModularGroupTest() {
    }

    /** Checks all 18 binary32 sample words encoded independently with libjxl. / libjxl로 독립 부호화한 binary32 표본 워드 18개를 확인한다. */
    public void testIndependentFloatGroup() throws MediaException {
        JpegXlBits bits = bits("ff0a08407200458b0800010020014b188b15427a705e0000827ac746000000ee0700a00e00c0"
                + "c3170000b000200f000000f40100e02c0000f001e007090000e80f48000000ec030020520000e0009037070000340876");
        JpegXlCodestreamHeader file = JpegXlCodestreamHeader.read(bits, JpegXlLevel.LEVEL_10, DecodeLimits.DEFAULT);
        file.readProfile(bits, DecodeLimits.DEFAULT);
        JpegXlFrameHeader frame = JpegXlFrameHeader.read(bits, file.image, false, DecodeLimits.DEFAULT);
        JpegXlFrameGroups groups = JpegXlFrameGroups.read(bits, frame);
        int[][] planes = JpegXlModularGroup.readSingle(bits, file.image, frame, groups, DecodeLimits.DEFAULT);
        Check.equal(3, planes.length, "three independently encoded channels");
        for (int channel = 0; channel < planes.length; channel++) {
            for (int pixel = 0; pixel < 6; pixel++) { // 원본은 표본마다 1/32만큼 증가하는 교차 RGB다.
                Check.equal(Float.floatToRawIntBits((3 * pixel + channel) / 32f), planes[channel][pixel], "float sample bits");
            }
        }
    }

    /** Checks the independent state for a group with a local tree and no global tree present. / 전역 트리 없이 지역 트리를 쓰는 그룹의 독립 상태를 검증한다. */
    public void testLocalTreeGroup() throws MediaException {
        JpegXlBits header = bits("ff0a0840100908000100");
        JpegXlCodestreamHeader file = JpegXlCodestreamHeader.read(header, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        JpegXlFrameHeader frame = JpegXlFrameHeader.read(header, file.image, false, DecodeLimits.DEFAULT);
        JpegXlBits bits = bits("00200089fcb1c901e00f21");
        JpegXlFrameGroups groups = JpegXlFrameGroups.read(bits, 1);
        int[][] planes = JpegXlModularGroup.readSingle(bits, file.image, frame, groups, DecodeLimits.DEFAULT);
        for (int[] plane : planes) { // 비트 없는 지역 잎과 잔차 부호는 모든 표본에 1을 준다.
            for (int value : plane) {
                Check.equal(1, value, "local constant residual");
            }
        }
    }

    /** Converts hex test data into a JPEG XL bit reader. / 16진 시험 데이터를 JPEG XL 비트 판독기로 바꾼다. */
    private static JpegXlBits bits(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        return new JpegXlBits(bytes);
    }
}
