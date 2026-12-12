package org.duckdns.hjow.swingwebpanel.video.vp8;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks actual VP8 WebM packets and RFC 6386 header boundaries. / 실제 VP8 WebM 패킷과 RFC 6386 헤더 경계를 검증한다. */
public final class Vp8FrameHeaderTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp8FrameHeaderTest() {
    }

    /** Checks key and inter packets at their original WebM offsets. / 원래 WebM 위치에서 키·인터 패킷을 확인한다.
     * @throws Exception on failure / 실패 시 발생 */
    public void testReadsRealWebmFrameTags() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        Check.equal(12, track.getFrameCount(), "one packet for each displayed frame");
        // 컨테이너와 FFprobe가 확인한 키 위치, 키 크기와 파티션 경계를 대조한다.
        for (int i = 0; i < track.getFrameCount(); i++) {
            int start = track.getOffset(i);
            int end = start + track.getSize(i);
            Vp8FrameHeader header = Vp8FrameHeader.parse(bytes, start, end, DecodeLimits.DEFAULT);
            boolean key = i == 0 || i == 6;
            Check.equal(track.isKeyFrame(i), header.key, "key flag agrees with WebM");
            Check.equal(key, header.key, "independent frame type");
            Check.isTrue(header.show, "the reference clip has no hidden frames");
            Check.equal(0, header.version, "libvpx emits default version zero");
            Check.equal(key ? 96 : 0, header.width, "coded width present in key packets");
            Check.equal(key ? 70 : 0, header.height, "coded height present in key packets");
            Check.equal(0, header.horizontalScale + header.verticalScale, "unscaled reference clip");
            Check.equal(start + (key ? 10 : 3), header.partitionStart, "compressed partition start");
            Check.isTrue(header.partitionStart < header.partitionEnd && header.partitionEnd < end, "partition and tokens fit the packet");
            if (i < 2) {
                // FFprobe의 패킷 덤프에서 첫 두 태그의 19비트 길이를 대조했다(0x002e90, 0x000b11).
                Check.equal(i == 0 ? 372 : 88, header.partitionEnd - header.partitionStart, "first partition length");
            }
        }
    }

    /** Rejects dimensions and reads that escape the supplied packet. / 허용 크기를 넘거나 지정 패킷을 벗어나는 읽기를 거부한다.
     * @throws Exception on failure / 실패 시 발생 */
    public void testRejectsMalformedOrOversizedHeaders() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        int start = track.getOffset(0);
        int end = start + track.getSize(0);
        rejected(bytes, start, start + 2, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        rejected(bytes, start, start + 381, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        rejected(bytes, start, bytes.length + 1, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        rejected(bytes, start, end, new DecodeLimits(96 * 69, 4096, 12, 80000), MediaException.Kind.TOO_LARGE);
        rejected(bytes, start, end, new DecodeLimits(96 * 70, 2527, 12, 80000), MediaException.Kind.TOO_LARGE);
        byte[] key = Arrays.copyOfRange(bytes, start, end);
        key[0] |= 8;
        rejected(key, 0, key.length, DecodeLimits.DEFAULT, MediaException.Kind.UNSUPPORTED_FORMAT);
        key[0] &= ~8;
        key[3] = 0;
        rejected(key, 0, key.length, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        key[3] = (byte) 0x9d;
        key[6] = 0;
        rejected(key, 0, key.length, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
    }

    /** Preserves display flags, versions and scale codes for the reconstruction layer. / 복원 계층에서 사용할 표시 플래그·버전·배율을 보존한다.
     * @throws Exception on failure / 실패 시 발생 */
    public void testPreservesNonDisplayingAndScaledFrameInformation() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        int start = track.getOffset(0);
        int end = start + track.getSize(0);
        bytes[start] = (byte) ((bytes[start] & ~16) | 6);
        bytes[start + 7] |= (byte) 0x80;
        bytes[start + 9] |= (byte) 0xc0;
        Vp8FrameHeader header = Vp8FrameHeader.parse(bytes, start, end, DecodeLimits.DEFAULT);
        Check.isTrue(header.key && !header.show, "a hidden key still identifies itself as key");
        Check.equal(3, header.version, "version three remains available to reconstruction");
        Check.equal(96, header.width, "scale bits do not alter coded width");
        Check.equal(70, header.height, "scale bits do not alter coded height");
        Check.equal(2, header.horizontalScale, "horizontal scale code");
        Check.equal(3, header.verticalScale, "vertical scale code");
    }

    /** Requires the specified malformed-packet outcome. / 지정한 패킷 오류를 확인한다.
     * @param bytes containing array / 데이터를 담은 배열
     * @param start first packet byte / 패킷의 첫 바이트
     * @param end exclusive endpoint / 패킷의 끝 다음 위치
     * @param limits decode limits / 복호 한도
     * @param kind expected error / 기대 오류 */
    private static void rejected(byte[] bytes, int start, int end, DecodeLimits limits, MediaException.Kind kind) {
        try {
            Vp8FrameHeader.parse(bytes, start, end, limits);
            throw new AssertionError("invalid VP8 packet was accepted");
        } catch (MediaException error) {
            Check.equal(kind, error.getKind(), "header rejection");
        }
    }

    /** Reads the VP8 track from the clip. / 클립의 VP8 트랙을 읽는다.
     * @param bytes encoded WebM file / 압축된 WebM 파일
     * @return VP8 track / VP8 트랙
     * @throws MediaException if parsing fails / 분석에 실패하면 발생 */
    private static WebmFile.Track track(byte[] bytes) throws MediaException {
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(bytes), 100).getTracks().get(0);
        Check.equal("V_VP8", track.getCodecId(), "fixture video codec");
        return track;
    }

    /** Loads the independently verified WebM test fixture. / 독립 참조로 검증한 WebM 시험 자료를 읽는다.
     * @return encoded fixture / 압축된 시험 자료
     * @throws Exception if the resource cannot be read / 리소스를 읽을 수 없으면 발생 */
    private static byte[] fixture() throws Exception {
        InputStream input = Vp8FrameHeaderTest.class.getResourceAsStream("/media/vp8-motion-opus.webm");
        Check.isTrue(input != null, "VP8 reference clip is packaged with the tests");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            byte[] bytes = new byte[4096];
            int count;
            // 패킷 위치와 길이를 검증할 수 있게 합성 WebM 입력을 그대로 모은다.
            while ((count = input.read(bytes)) != -1) {
                out.write(bytes, 0, count);
            }
        } finally {
            input.close();
        }
        return out.toByteArray();
    }
}
