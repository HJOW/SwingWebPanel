package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG XR packet offsets and profile records.
 * JPEG XR 패킷 위치와 프로파일 레코드를 검증한다. */
public final class JpegXrCodestreamTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrCodestreamTest() {
    }

    /** Checks independent packet boundaries, escaped flexbits and a profile record. / 독립 패킷 경계, 이스케이프한 플렉스비트와 프로파일 레코드를 검증한다.
     * @throws Exception on reading, parsing or verification failure / 읽기, 해석 또는 검증 실패 시 발생 */
    public void testWindowsFrequencyPackets() throws Exception {
        byte[] data = JpegXrContainerTest.fixture();
        JpegXrContainer file = JpegXrContainer.parse(data, DecodeLimits.DEFAULT);
        JpegXrCodestream image = new JpegXrCodestream(data, file.image, DecodeLimits.DEFAULT);
        Check.equal(66, image.profile, "primary stream profile id");
        Check.equal(128, image.level, "primary stream level id");
        checkPacket(image.packet(0), 203, 9);
        checkPacket(image.packet(1), 212, 57);
        checkPacket(image.packet(2), 269, 242);
        Check.isNull(image.packet(3), "WIC does not supply a separate nonempty flexbits packet");

        JpegXrCodestream alpha = new JpegXrCodestream(data, file.alpha, DecodeLimits.DEFAULT);
        checkPacket(alpha.packet(0), 547, 6);
        checkPacket(alpha.packet(1), 553, 20);
        checkPacket(alpha.packet(2), 573, 88);
        Check.isNull(alpha.packet(3), "alpha has no separate nonempty flexbits packet");
    }

    /** Rejects oversized offsets and invalid profile extensions before reading any coded packet. / 패킷을 읽기 전에 과대 오프셋과 잘못된 프로파일 확장을 거부한다.
     * @throws Exception on fixture loading failure / 시험 자료 읽기 실패 시 발생 */
    public void testDamagedIndexAndProfiles() throws Exception {
        byte[] data = JpegXrContainerTest.fixture();
        JpegXrContainer file = JpegXrContainer.parse(data, DecodeLimits.DEFAULT);
        byte[] offset = data.clone();
        offset[194] = (byte) 0xFC;
        reject(offset, file.image);
        byte[] profiles = data.clone();
        profiles[202] = 0;
        reject(profiles, file.image);
        byte[] size = data.clone();
        size[198] = 3;
        reject(size, file.image);
    }

    /** Verifies the physical packet start, size and tile start code. / 물리 패킷의 시작과 크기, 타일 시작 코드를 검증한다.
     * @param packet packet bits / 패킷 비트
     * @param offset file byte position / 파일 바이트 위치
     * @param length packet byte length / 패킷 바이트 길이
     * @throws MediaException for truncated input / 입력이 잘렸으면 발생 */
    private static void checkPacket(JpegXrBits packet, int offset, int length) throws MediaException {
        Check.equal(offset * 8L, packet.bitPosition(), "packet starts in the referenced byte");
        Check.equal((long) length, packet.remainingBytes(), "packet stops before the next physical packet or stream end");
        Check.equal(1, packet.read(24), "tile packet start code");
    }

    /** Verifies that malformed coded-stream metadata is rejected. / 잘못된 코드 스트림 메타데이터가 거부되는지 확인한다.
     * @param bytes file bytes / 파일 바이트
     * @param stream coded image range / 부호화 영상 범위 */
    private static void reject(byte[] bytes, JpegXrContainer.Stream stream) {
        try {
            new JpegXrCodestream(bytes, stream, DecodeLimits.DEFAULT);
            Check.fail("invalid JPEG XR tile index or profile block was accepted");
        } catch (MediaException failure) {
            Check.equal(MediaException.Kind.CORRUPT, failure.getKind(), "bad codestream metadata");
        }
    }
}
