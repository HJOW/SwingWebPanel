package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks plane layouts and quantizer codes against independent and synthetic streams.
 * 독립 및 합성 스트림으로 평면 배치와 양자화 지수 구문을 검증한다. */
public final class JpegXrPlaneHeaderTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrPlaneHeaderTest() {
    }

    /** Reads the RGB and alpha planes of the WIC lossless image. / WIC 무손실 영상의 RGB와 알파 평면을 읽는다.
     * @throws Exception on reading or parsing failure / 읽기 또는 해석이 실패하면 발생 */
    public void testWindowsFixtureQuantizersAndAlignment() throws Exception {
        byte[] file = JpegXrContainerTest.fixture();
        JpegXrContainer container = JpegXrContainer.parse(file, DecodeLimits.DEFAULT);
        JpegXrBits rgbBits = new JpegXrBits(file, container.image);
        JpegXrImageHeader rgbImage = JpegXrImageHeader.read(rgbBits, DecodeLimits.DEFAULT);
        JpegXrPlaneHeader rgb = JpegXrPlaneHeader.read(rgbBits, rgbImage.outputDepth, false);
        Check.equal(3, rgb.color, "full resolution YUV plane");
        Check.equal(3, rgb.components, "three coded colour components");
        Check.equal(4, rgb.bands, "all bands are present");
        int[] lossless = { 0, 0, 0 };
        Check.isTrue(Arrays.equals(lossless, rgb.dc), "lossless DC quantizers");
        Check.isTrue(Arrays.equals(lossless, rgb.lowpass), "lossless low-pass quantizers");
        Check.isTrue(Arrays.equals(lossless, rgb.highpass), "lossless high-pass quantizers");
        Check.equal(1, rgbBits.read(16), "the index start code immediately follows the plane");

        JpegXrBits alphaBits = new JpegXrBits(file, container.alpha);
        JpegXrImageHeader alphaImage = JpegXrImageHeader.read(alphaBits, DecodeLimits.DEFAULT);
        JpegXrPlaneHeader alpha = JpegXrPlaneHeader.read(alphaBits, alphaImage.outputDepth, true);
        Check.equal(0, alpha.color, "luma-only alpha");
        Check.equal(1, alpha.components, "single alpha component");
        Check.equal(0, alpha.dc[0], "lossless alpha DC quantizer");
        Check.equal(1, alphaBits.read(16), "the alpha plane ends at the index start code");
    }

    /** Reads 4:2:0 chroma locations, integer output shift and luma/chroma quantizers. / 4:2:0 색차 위치, 정수 출력 시프트, 휘도·색차 양자화 지수를 읽는다.
     * @throws Exception on parsing failure / 해석에 실패하면 발생 */
    public void testSubsampledPlaneAndGroupedQuantizers() throws Exception {
        int fields = ((5 << 16) | (17 << 8) | 99) << 5;
        byte[] data = { 0x33, 0x25, 4, (byte) (fields >>> 16), (byte) (fields >>> 8), (byte) fields };
        JpegXrBits bits = bits(data);
        JpegXrPlaneHeader plane = JpegXrPlaneHeader.read(bits, 2, false);
        Check.equal(2, plane.chromaX, "chroma x location");
        Check.equal(7, plane.chromaY, "reserved chroma value maps to unspecified");
        Check.equal(4, plane.outputShift, "integer output shift");
        Check.equal(1, plane.bands, "only the DC band is present");
        Check.isTrue(Arrays.equals(new int[] { 17, 99, 99 }, plane.dc), "luma and chroma quantizers are expanded separately");
        Check.isNull(plane.lowpass, "no low-pass quantizers on a DC-only plane");
        Check.equal(data.length * 8L, bits.bitPosition(), "plane header ends on a byte boundary");
    }

    /** Checks independent quantizers, reserved modes and corrupt alignment. / 개별 양자화 지수와 예약 모드 및 정렬 손상을 검증한다.
     * @throws Exception on parsing failure / 해석에 실패하면 발생 */
    public void testIndependentQuantizersAndInvalidPlanes() throws Exception {
        int independent = ((2 << 24) | (13 << 16) | (27 << 8) | 91) << 6;
        byte[] q = { (byte) (independent >>> 24), (byte) (independent >>> 16), (byte) (independent >>> 8), (byte) independent };
        Check.isTrue(Arrays.equals(new int[] { 13, 27, 91 }, JpegXrPlaneHeader.quantizers(bits(q), 3)), "independent component values");
        reject(new byte[] { 3, 1 }, true);
        reject(new byte[] { 0x63, 0, (byte) 0xE0 }, false);
        reject(new byte[] { 0x63, 0 }, true);
    }

    /** Wraps a compact synthetic bitstream. / 짧은 합성 비트 스트림을 감싼다.
     * @param data stream bytes / 스트림 바이트
     * @return readable bits / 읽을 비트
     * @throws MediaException if the range is invalid / 범위가 잘못되면 발생 */
    private static JpegXrBits bits(byte[] data) throws MediaException {
        return new JpegXrBits(data, new JpegXrContainer.Stream(0, data.length));
    }

    /** Verifies that a corrupted plane is rejected. / 손상된 평면이 거부되는지 확인한다.
     * @param data encoded plane / 부호화한 평면
     * @param alpha whether it is read as an alpha plane / 알파 평면으로 읽을지 여부 */
    private static void reject(byte[] data, boolean alpha) {
        try {
            JpegXrPlaneHeader.read(bits(data), 1, alpha);
            Check.fail("invalid JPEG XR plane was accepted");
        } catch (MediaException failed) {
            Check.equal(MediaException.Kind.CORRUPT, failed.getKind(), "classification for bad plane syntax");
        }
    }
}
