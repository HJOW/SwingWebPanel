package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG XR coded image headers and tile geometry.
 * JPEG XR 부호화 영상 헤더와 타일 치수를 검증한다. */
public final class JpegXrImageHeaderTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrImageHeaderTest() {
    }

    /** Checks the independent RGB and separate gray codestream headers. / 독립 RGB 및 별도 회색 스트림 헤더를 검증한다.
     * @throws Exception on reading or parsing failure / 읽기 또는 해석 실패 시 발생 */
    public void testWindowsFixtureStreams() throws Exception {
        byte[] data = JpegXrContainerTest.fixture();
        JpegXrContainer container = JpegXrContainer.parse(data, DecodeLimits.DEFAULT);
        JpegXrBits main = new JpegXrBits(data, container.image);
        JpegXrImageHeader image = JpegXrImageHeader.read(main, DecodeLimits.DEFAULT);
        JpegXrImageHeader alpha = JpegXrImageHeader.read(new JpegXrBits(data, container.alpha), DecodeLimits.DEFAULT);
        Check.equal(2, image.width, "image width");
        Check.equal(2, image.height, "image height");
        Check.equal(7, image.outputColor, "RGB colour format");
        Check.equal(1, image.outputDepth, "8-bit colour components");
        Check.equal(0, alpha.outputColor, "the separate stream has only one component");
        Check.equal(1, alpha.outputDepth, "8-bit gray components");
        Check.isTrue(image.frequencyMode && image.hasIndex && image.longWords, "WIC frequency stream flags");
        Check.isFalse(image.hasAlphaPlane, "the primary image uses the separate alpha stream");
        Check.equal(14, image.bottomMargin, "implicit bottom margin");
        Check.equal(14, image.rightMargin, "implicit right margin");
        Check.equal(178L * 8, main.bitPosition(), "end of the WIC image header");
    }

    /** Checks long dimensions, implicit tile size and explicit margins. / 긴 치수, 묵시적 타일 크기와 명시한 여백을 검증한다.
     * @throws Exception on parsing failure / 해석이 실패하면 발생 */
    public void testTiledWindowedImage() throws Exception {
        byte[] data = windowedHeader();
        JpegXrBits bits = new JpegXrBits(data, new JpegXrContainer.Stream(0, data.length));
        JpegXrImageHeader image = JpegXrImageHeader.read(bits, DecodeLimits.DEFAULT);
        Check.equal(19, image.width, "long output width");
        Check.equal(17, image.height, "long output height");
        Check.isTrue(Arrays.equals(new int[] { 0, 1, 2 }, image.tileColumns), "the last tile column ends at the padded edge");
        Check.isTrue(Arrays.equals(new int[] { 0, 2 }, image.tileRows), "single row covers the coded height");
        Check.equal(3, image.topMargin, "top margin");
        Check.equal(2, image.leftMargin, "left margin");
        Check.equal(12, image.bottomMargin, "bottom margin");
        Check.equal(11, image.rightMargin, "right margin");
        Check.equal(data.length * 8L, bits.bitPosition(), "all header bits consumed");
    }

    /** Rejects missing indices, empty tiles, invalid edges, large dimensions and truncation. / 인덱스 누락, 빈 타일, 잘못된 경계, 크기 초과와 잘림을 거부한다. */
    public void testDamagedImageHeader() {
        byte[] valid = windowedHeader();
        reject(Arrays.copyOf(valid, valid.length - 1), MediaException.Kind.CORRUPT);
        byte[] noIndex = valid.clone();
        noIndex[9] = (byte) 0x80;
        reject(noIndex, MediaException.Kind.CORRUPT);
        byte[] tile = valid.clone();
        tile[24] = 0;
        reject(tile, MediaException.Kind.CORRUPT);
        byte[] margin = valid.clone();
        margin[27] = 0;
        reject(margin, MediaException.Kind.CORRUPT);
        byte[] huge = valid.clone();
        Arrays.fill(huge, 12, 16, (byte) 255);
        reject(huge, MediaException.Kind.TOO_LARGE);
    }

    /** Builds a standalone header describing two tiles and explicit margins. / 타일 두 개와 명시한 여백이 있는 독립 헤더를 만든다.
     * @return encoded header / 부호화한 헤더 */
    private static byte[] windowedHeader() {
        int margins = (3 << 18) | (2 << 12) | (12 << 6) | 11;
        return new byte[] { 'W', 'M', 'P', 'H', 'O', 'T', 'O', 0, 0x19, (byte) 0x84, 0x20, 1,
                0, 0, 0, 18, 0, 0, 0, 16, 0, 0x10, 0, 0, 1,
                (byte) (margins >>> 16), (byte) (margins >>> 8), (byte) margins };
    }

    /** Checks the reported failure for an invalid codestream. / 잘못된 코드 스트림에서 보고한 실패 종류를 확인한다.
     * @param payload image header bytes / 이미지 헤더 바이트
     * @param expected expected failure classification / 기대 실패 분류 */
    private static void reject(byte[] payload, MediaException.Kind expected) {
        try {
            JpegXrImageHeader.read(new JpegXrBits(payload, new JpegXrContainer.Stream(0, payload.length)), DecodeLimits.DEFAULT);
            Check.fail("invalid JPEG XR header was accepted");
        } catch (MediaException actual) {
            Check.equal(expected, actual.getKind(), "failure for invalid header: " + actual.getMessage());
        }
    }
}
