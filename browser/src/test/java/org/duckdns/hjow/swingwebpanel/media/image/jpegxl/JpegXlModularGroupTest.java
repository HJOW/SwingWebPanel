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
        int[][] planes = decode("ff0a08407200458b0800010020014b188b15427a705e0000827ac746000000ee0700a00e00c0"
                + "c3170000b000200f000000f40100e02c0000f001e007090000e80f48000000ec030020520000e0009037070000340876");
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
        int[][] planes = JpegXlModularGroup.read(bits, file.image, frame, groups, DecodeLimits.DEFAULT).samples;
        for (int[] plane : planes) { // 비트 없는 지역 잎과 잔차 부호는 모든 표본에 1을 준다.
            for (int value : plane) {
                Check.equal(1, value, "local constant residual");
            }
        }
    }

    /** Checks logical DC/AC entries and a last-pass partial tile with a different residual model. / 논리 DC·AC 항목과 다른 잔차 모델을 쓰는 마지막 패스의 부분 타일을 검증한다. */
    public void testMultipleAcTilesAndPasses() throws MediaException {
        JpegXlBits header = bits("ff0a0840100908000100");
        JpegXlCodestreamHeader file = JpegXlCodestreamHeader.read(header, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        JpegXlFrameHeader frame = JpegXlFrameHeader.read(header, file.image, false, DecodeLimits.DEFAULT);
        frame.width = 257;
        frame.groupShift = 1;
        frame.passShifts = new int[] {0, 0};
        JpegXlBits bits = bits("00040000000000000002200009227f6c7200f84308227f6c7200f88520");
        JpegXlFrameGroups groups = JpegXlFrameGroups.read(bits, frame);
        Check.equal(7, groups.sizes.length, "global DC and AC entries, one DC group and four AC groups");
        int[][] planes = JpegXlModularGroup.read(bits, file.image, frame, groups, DecodeLimits.DEFAULT).samples;
        // 평면마다 원래 너비의 두 행인지 확인한다.
        for (int[] plane : planes) {
            Check.equal(514, plane.length, "two rows of the original width");
            for (int index = 0; index < plane.length; index++) {
                // 첫 256화소는 타일 하나에서 읽고 마지막 열만 두 번째 타일에서 채운다.
                Check.equal(index % 257 == 256 ? 2 : 1, plane[index], "tile placement");
            }
        }
    }

    /** Checks explicit palette colors from all six pixels of an independent 8-bit RGB stream. / 독립 8비트 RGB 스트림의 여섯 화소에서 명시 팔레트 색을 검증한다. */
    public void testIndependentPaletteColors() throws MediaException {
        int[][] planes = decode("ff0a0840100908000100a4004b12c582852496d09d2425002954eedb05c200684899de34"
                + "c2cc77713d406e88269ee5ebbf32f51003");
        int[][] expected = {{255, 14, 25, 24, 48, 200}, {16, 220, 25, 10, 74, 110}, {33, 59, 255, 60, 8, 70}};
        // 채널과 화소를 모두 기대값과 비교한다.
        for (int channel = 0; channel < expected.length; channel++) {
            for (int pixel = 0; pixel < expected[channel].length; pixel++) {
                Check.equal(expected[channel][pixel], planes[channel][pixel], "palette pixel");
            }
        }
    }

    /** Checks reversible color conversion and alpha against the conformance image's display samples. / 적합성 이미지의 표시 표본과 가역 색 변환 및 알파를 대조한다. */
    public void testIndependentReversibleColorAndAlpha() throws MediaException {
        int[][] planes = decode("ff0afa1fc1c860044808181000b8000b80836d3bc618595e78a72426c51bf520ffc88390fe"
                + "e5937d35f4ef6fd3d856fba10c0cf51fb20620da4b120e00");
        int[] indices = {0, 512, 524800, 1048575};
        int[][] expected = {{256, 0, 0}, {0, 256, 511}, {256, 256, 0}, {255, 511, 0}};
        // 색인마다 팔레트 화소를 확인한다.
        for (int index = 0; index < indices.length; index++) {
            int pixel = indices[index];
            Check.equal(expected[index][0], clamp9(planes[0][pixel]), "red sample");
            Check.equal(expected[index][1], clamp9(planes[1][pixel]), "green sample");
            Check.equal(expected[index][2], planes[3][pixel], "alpha sample");
        }
        Check.equal(511, clamp9(planes[2][0]), "blue exceeds the display range");
        Check.equal(0, clamp9(planes[2][1048575]), "negative blue is clipped for display");
    }

    /** Clamps a reconstructed component to the 9-bit display range. / 복원한 성분을 표시용 9비트 범위에 제한한다. */
    private static int clamp9(int value) {
        return Math.max(0, Math.min(511, value));
    }

    /** Decodes the first combined Modular group of a fixture. / 검증 자료의 첫 결합 Modular 그룹을 복호한다. */
    private static int[][] decode(String hex) throws MediaException {
        JpegXlBits bits = bits(hex);
        JpegXlCodestreamHeader file = JpegXlCodestreamHeader.read(bits, JpegXlLevel.LEVEL_10, DecodeLimits.DEFAULT);
        file.readProfile(bits, DecodeLimits.DEFAULT);
        JpegXlFrameHeader frame = JpegXlFrameHeader.read(bits, file.image, false, DecodeLimits.DEFAULT);
        JpegXlFrameGroups groups = JpegXlFrameGroups.read(bits, frame);
        return JpegXlModularGroup.read(bits, file.image, frame, groups, DecodeLimits.DEFAULT).samples;
    }

    /** Converts hex test data into a JPEG XL bit reader. / 16진 시험 데이터를 JPEG XL 비트 판독기로 바꾼다. */
    private static JpegXlBits bits(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        // 16진수 두 자리를 한 바이트로 바꾼다.
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        return new JpegXlBits(bytes);
    }
}
