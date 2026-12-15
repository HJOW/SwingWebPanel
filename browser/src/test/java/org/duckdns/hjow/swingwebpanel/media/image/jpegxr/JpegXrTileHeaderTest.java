package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the packet header rules for spatial and frequency coded tiles.
 * 공간·주파수 부호화 타일의 패킷 헤더 규칙을 검증한다. */
public final class JpegXrTileHeaderTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrTileHeaderTest() {
    }

    /** Checks plane-wide quantizers on WIC's individual frequency packets. / WIC의 개별 주파수 패킷에서 평면 공용 양자화 지수를 검증한다.
     * @throws Exception on reading or parsing failure / 읽기 또는 해석 실패 시 발생 */
    public void testWindowsTilePackets() throws Exception {
        JpegXrCodestream stream = fixture();
        JpegXrBits dcBits = stream.packet(0);
        JpegXrTileHeader dc = JpegXrTileHeader.read(dcBits, stream, JpegXrTileHeader.DC);
        Check.isTrue(Arrays.equals(new int[] { 0, 0, 0 }, dc.primary.dc), "DC uses the plane-wide lossless values");
        Check.equal(207L * 8, dcBits.bitPosition(), "macroblock data begins after the four-byte marker");
        JpegXrTileHeader lp = JpegXrTileHeader.read(stream.packet(1), stream, JpegXrTileHeader.LOWPASS);
        JpegXrTileHeader hp = JpegXrTileHeader.read(stream.packet(2), stream, JpegXrTileHeader.HIGHPASS);
        Check.equal(0, lp.primary.lowpass.sets[0][1], "low-pass plane-wide value");
        Check.equal(0, hp.primary.highpass.sets[0][2], "high-pass plane-wide value");
        Check.isNull(hp.alpha, "the primary stream has no interleaved alpha plane");
    }

    /** Checks spatial tile quantizers when the low and high bands inherit earlier values. / 저역과 고역 밴드가 앞 밴드의 값을 재사용하는 공간 타일을 검증한다.
     * @throws Exception on loading or parsing failure / 로드 또는 해석 실패 시 발생 */
    public void testSpatialTileQuantizerReuse() throws Exception {
        JpegXrCodestream stream = fixture();
        stream.image.frequencyMode = false;
        stream.primary.dc = null;
        stream.primary.lowpass = null;
        stream.primary.highpass = null;
        JpegXrBits packet = bits(new byte[] { 0, 0, 1, 91, 0x0F, 0x30 });
        JpegXrTileHeader spatial = JpegXrTileHeader.read(packet, stream, JpegXrTileHeader.SPATIAL);
        Check.isTrue(Arrays.equals(new int[] { 60, 60, 60 }, spatial.primary.dc), "tile-wide DC");
        Check.isNull(spatial.primary.lowpass.sets, "low-pass reuses DC");
        Check.isNull(spatial.primary.highpass.sets, "high-pass reuses low-pass");
        Check.equal(44L, packet.bitPosition(), "spatial packet advances exactly through its quantizer flags");
    }

    /** Checks an explicit quantizer list and a flexbits trim value. / 명시 양자화 목록과 플렉스비트 절삭 값을 검증한다.
     * @throws Exception on loading or parsing failure / 로드 또는 해석 실패 시 발생 */
    public void testFrequencyQuantizerListAndTrim() throws Exception {
        JpegXrCodestream stream = fixture();
        stream.primary.lowpass = null;
        long fields = ((1L << 36) | (5L << 26) | (2L << 24) | (7L << 16) | (8L << 8) | 9) << 7;
        byte[] payload = { 0, 0, 1, 37, (byte) (fields >>> 40), (byte) (fields >>> 32), (byte) (fields >>> 24),
                (byte) (fields >>> 16), (byte) (fields >>> 8), (byte) fields };
        JpegXrBits packet = bits(payload);
        JpegXrTileHeader lowpass = JpegXrTileHeader.read(packet, stream, JpegXrTileHeader.LOWPASS);
        Check.isTrue(Arrays.equals(new int[] { 5, 5, 5 }, lowpass.primary.lowpass.sets[0]), "first uniform quantizer set");
        Check.isTrue(Arrays.equals(new int[] { 7, 8, 9 }, lowpass.primary.lowpass.sets[1]), "second independent quantizer set");
        Check.equal(73L, packet.bitPosition(), "packet advances through both quantizer sets");
        stream.image.trimsFlexbits = true;
        JpegXrTileHeader flex = JpegXrTileHeader.read(bits(new byte[] { 0, 0, 1, 0, (byte) 0xB0 }), stream, JpegXrTileHeader.FLEXBITS);
        Check.equal(11, flex.trimFlexbits, "flexbits packets can carry a four-bit trim");
        Check.isNull(flex.primary.highpass, "a flexbits packet has no quantizer set");
    }

    /** Checks a macroblock's quantizer selection and reserved values. / 매크로블록의 양자화 집합 선택과 예약 값을 검증한다.
     * @throws Exception on unexpected parsing failure / 예상하지 않은 해석 실패 시 발생 */
    public void testMacroblockQuantizerIndex() throws Exception {
        JpegXrTileHeader.BandQuantizers inherited = new JpegXrTileHeader.BandQuantizers(null);
        JpegXrTileHeader.BandQuantizers two = new JpegXrTileHeader.BandQuantizers(new int[][] { { 0 }, { 1 } });
        JpegXrBits packet = bits(new byte[] { 0x50 });
        Check.equal(0, inherited.readIndex(packet), "inherited quantizer has no selection bits");
        Check.equal(0L, packet.bitPosition(), "next macroblock field remains unread");
        Check.equal(0, two.readIndex(packet), "first set only requires the zero flag");
        Check.equal(1, two.readIndex(packet), "second set uses a one-bit reference after the flag");
        Check.equal(3L, packet.bitPosition(), "exact bit count after both selections");
        try {
            two.readIndex(bits(new byte[] { (byte) 0xC0 }));
            Check.fail("reserved quantizer selection accepted");
        } catch (MediaException invalid) {
            Check.equal(MediaException.Kind.CORRUPT, invalid.getKind(), "reserved quantizer selection");
        }
    }

    /** Rejects a damaged marker and truncated tile quantizers. / 손상된 시작 코드와 잘린 타일 양자화 지수를 거부한다.
     * @throws Exception on fixture loading failure / 시험 자료 읽기 실패 시 발생 */
    public void testDamagedPackets() throws Exception {
        JpegXrCodestream stream = fixture();
        stream.primary.dc = null;
        reject(stream, new byte[] { 0, 0, 2, 0 });
        reject(stream, new byte[] { 0, 0, 1, 0, 0 });
    }

    /** Opens the primary WIC codestream. / WIC 기본 코드 스트림을 연다.
     * @return parsed coded image / 해석한 부호화 영상
     * @throws Exception if the fixture fails to load / 시험 자료 읽기 실패 시 발생 */
    private static JpegXrCodestream fixture() throws Exception {
        byte[] data = JpegXrContainerTest.fixture();
        JpegXrContainer file = JpegXrContainer.parse(data, DecodeLimits.DEFAULT);
        return new JpegXrCodestream(data, file.image, DecodeLimits.DEFAULT);
    }

    /** Wraps a complete synthetic test packet. / 완전한 합성 시험 패킷을 감싼다.
     * @param packet packet bytes / 패킷 바이트
     * @return readable bits / 읽을 비트
     * @throws MediaException if the range is invalid / 범위가 잘못되면 발생 */
    private static JpegXrBits bits(byte[] packet) throws MediaException {
        return new JpegXrBits(packet, new JpegXrContainer.Stream(0, packet.length));
    }

    /** Verifies a classified error from a bad DC tile packet. / 잘못된 DC 타일 패킷의 오류 종류를 확인한다.
     * @param stream plane settings / 평면 설정
     * @param packet damaged packet bytes / 잘못된 패킷 바이트 */
    private static void reject(JpegXrCodestream stream, byte[] packet) {
        try {
            JpegXrTileHeader.read(bits(packet), stream, JpegXrTileHeader.DC);
            Check.fail("invalid JPEG XR tile packet was accepted");
        } catch (MediaException failure) {
            Check.equal(MediaException.Kind.CORRUPT, failure.getKind(), "tile packet failure");
        }
    }
}
