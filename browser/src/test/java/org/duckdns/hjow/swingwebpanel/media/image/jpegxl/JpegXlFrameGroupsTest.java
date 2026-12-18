package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks JPEG XL group table ranges and preview boundaries.
 * <p>
 * JPEG XL 그룹 목록의 범위와 미리보기 경계를 검증한다.
 */
public final class JpegXlFrameGroupsTest {
    /** Independently encoded 3-by-2 Modular frame and its payload. / 독립 인코딩한 3×2 Modular 프레임과 자료. */
    private static final String FRAME =
            "08000100a4004b12c582852496d09d2425002954eedb05c200684899de34c2cc77713d406e88269ee5ebbf32f51003";

    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlFrameGroupsTest() {
    }

    /** Verifies four groups whose physical order differs from their logical order. / 물리 순서와 논리 순서가 다른 네 그룹을 검증한다. */
    public void testPermutationAndBounds() throws MediaException {
        JpegXlBits bits = bits("e58f4dee100480000c000100000000000000000000");
        JpegXlFrameGroups groups = JpegXlFrameGroups.read(bits, 4);
        int[] offsets = {14, 11, 17, 12};
        int[] lengths = {3, 1, 4, 2};
        for (int index = 0; index < 4; index++) { // 각 논리 그룹은 치환이 가리키는 물리 범위를 가진다.
            Check.equal(Long.valueOf(offsets[index]), Long.valueOf(groups.offsets[index]), "group offset");
            Check.equal(lengths[index], groups.sizes[index], "group byte size");
        }
        Check.equal(Long.valueOf(11 * 8), Long.valueOf(bits.position()), "first payload bit");
        groups.skipPayload(bits);
        Check.equal(Long.valueOf(21 * 8), Long.valueOf(bits.position()), "end of groups");
        reject("020000");
        reject("00fc0f");
        reject("0000");
    }

    /** Skips a preview carrying a frame encoded by libjxl, with and without embedded ICC. / libjxl로 부호화한 미리보기를 내장 ICC 유무에 따라 건너뛴다. */
    public void testPreviewFrameBoundary() throws MediaException {
        verifyPreview("ff0a08402102424c", 8, false);
        verifyPreview("ff0a0840210242482a27ff01122000f00000000000000000000000000000000000", 33, true);
    }

    /** Checks the preview position, then reads the full-size frame from the computed position. / 미리보기 위치를 확인하고 계산한 주소에서 전체 크기 프레임을 읽는다. */
    private static void verifyPreview(String prefix, int start, boolean profile) throws MediaException {
        JpegXlBits bits = bits(prefix + FRAME + FRAME);
        JpegXlCodestreamHeader file = JpegXlCodestreamHeader.read(bits, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        byte[] icc = file.readProfile(bits, DecodeLimits.DEFAULT);
        Check.isTrue(profile ? icc != null && icc.length == 128 : icc == null, "embedded ICC");
        Check.equal(Long.valueOf(start * 8), Long.valueOf(bits.position()), "preview starts here");
        file.skipPreview(bits, DecodeLimits.DEFAULT);
        Check.equal(Long.valueOf((start + 47) * 8), Long.valueOf(bits.position()), "preview length");
        JpegXlFrameHeader frame = JpegXlFrameHeader.read(bits, file.image, false, DecodeLimits.DEFAULT);
        JpegXlFrameGroups main = JpegXlFrameGroups.read(bits, frame);
        Check.isTrue(frame.last && frame.modular, "main frame is still readable");
        Check.equal(Long.valueOf(start + 94), Long.valueOf(main.end), "end of the codestream");
    }

    /** Rejects malformed table or payload boundaries. / 잘못된 목록 또는 자료 경계를 거부한다. */
    private static void reject(String hex) throws MediaException {
        try {
            JpegXlFrameGroups.read(bits(hex), 1);
            throw new AssertionError("accepted invalid group lengths");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "invalid group list");
        }
    }

    /** Converts a hex test input into a little-bit-order reader. / 16진 시험 입력을 하위 비트 우선 판독기로 바꾼다. */
    private static JpegXlBits bits(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        // 16진수 두 자리를 한 바이트로 바꾼다.
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        return new JpegXlBits(bytes);
    }
}
