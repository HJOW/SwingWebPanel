package org.duckdns.hjow.swingwebpanel.media.audio.webm;

import java.nio.charset.Charset;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.testing.Check;

import static org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmTestBuilder.el;
import static org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmTestBuilder.elWithSize;
import static org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmTestBuilder.uint;

/** Tests indexing video blocks alongside audio. / 오디오가 섞인 영상 블록의 색인을 검증한다. */
public final class WebmVideoIndexTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public WebmVideoIndexTest() {
    }

    /** Checks timestamp scaling, signed relative time, payload positions and both key flag encodings.
     * 블록 상대 시각의 부호, 시각 단위, 페이로드 위치와 두 키 플래그 표기를 검증한다.
     * @throws Exception on failure / 실패 시
     */
    public void testTracksAndKeyFrames() throws Exception {
        byte[] first = { (byte) 0x81, (byte) 0xff, (byte) 0xff, (byte) 0x80, 11, 12 };
        byte[] audio = { (byte) 0x82, 0, 0, (byte) 0x80, 20 };
        byte[] inter = { (byte) 0x81, 0, 1, 0, 21 };
        byte[] last = { (byte) 0x81, 0, 2, 0, 31 };
        byte[] data = file(4, el(0xa3, first), el(0xa3, audio),
                el(0xa0, el(0xa1, inter), el(0xfb, new byte[] { -2 }), uint(0x9b, 2)),
                el(0xa0, el(0xa1, last)));
        WebmFile index = WebmFile.parseVideoSource(new ArrayByteSource(data), 3);
        WebmFile.Track video = index.getTracks().get(0);
        Check.equal(1, video.getType(), "video track type");
        Check.equal("V_AV1", video.getCodecId(), "video codec");
        Check.equal(3, video.getFrameCount(), "packet count");
        Check.equal(1500000L, video.getTime(0), "signed relative time in 500 microsecond ticks");
        Check.equal(2500000L, video.getTime(1), "inter packet time");
        Check.equal(40000000L, video.getFrameDuration(0), "default frame duration");
        Check.equal(1000000L, video.getFrameDuration(1), "explicit duration");
        Check.isTrue(video.isKeyFrame(0), "SimpleBlock key flag");
        Check.isTrue(!video.isKeyFrame(1), "BlockGroup with reference");
        Check.isTrue(video.isKeyFrame(2), "BlockGroup without reference");
        Check.equal(2, video.getSize(0), "first payload size");
        Check.equal(11, data[video.getOffset(0)] & 255, "first payload offset");
        Check.equal(0, index.getTracks().get(1).getFrameCount(), "video read skips audio payloads");
        Check.equal(1, WebmFile.parse(data).firstAudioTrack().getFrameCount(), "audio read still works");
    }

    /** Checks malformed size and time, lacing rejection and the total video packet budget.
     * 손상 크기와 시각, 레이싱 거부와 전체 영상 패킷 한도를 검증한다.
     * @throws Exception on failure / 실패 시
     */
    public void testIndexRejectsInvalidInput() throws Exception {
        byte[] frame = el(0xa3, new byte[] { (byte) 0x81, 0, 0, (byte) 0x80, 7 });
        byte[] two = file(0, frame, frame);
        rejected(two, 1, MediaException.Kind.TOO_LARGE);
        rejected(Arrays.copyOf(two, two.length - 1), 2, MediaException.Kind.CORRUPT);
        rejected(file(Long.MAX_VALUE, frame), 1, MediaException.Kind.CORRUPT);
        byte[] laced = el(0xa3, new byte[] { (byte) 0x81, 0, 0, (byte) 0x84, 1, 7, 8 });
        rejected(file(0, laced), 1, MediaException.Kind.UNSUPPORTED_FORMAT);
    }

    /** Builds a dual-track WebM document with one cluster. / 두 트랙·한 클러스터의 WebM 문서를 만든다.
     * @param time cluster time in ticks / 틱 단위 클러스터 시각
     * @param blocks cluster blocks / 클러스터 블록
     * @return WebM bytes / WebM 바이트
     */
    private static byte[] file(long time, byte[]... blocks) {
        Charset ascii = Charset.forName("US-ASCII");
        byte[] header = el(0x1a45dfa3, el(0x4282, "webm".getBytes(ascii)));
        byte[] info = el(0x1549a966, uint(0x2ad7b1, 500000));
        byte[] video = el(0xae, uint(0xd7, 1), uint(0x83, 1), el(0x86, "V_AV1".getBytes(ascii)), uint(0x23e383, 40000000));
        byte[] audio = el(0xae, uint(0xd7, 2), uint(0x83, 2), el(0x86, "A_OPUS".getBytes(ascii)));
        byte[][] children = new byte[blocks.length + 1][];
        children[0] = uint(0xe7, time);
        System.arraycopy(blocks, 0, children, 1, blocks.length);
        byte[] segment = elWithSize(0x18538067, -1, info, el(0x1654ae6b, video, audio),
                elWithSize(0x1f43b675, -1, children));
        return WebmTestBuilder.cat(header, segment);
    }

    /** Checks the error raised by an invalid WebM index. / 잘못된 WebM 색인의 오류를 확인한다.
     * @param data input bytes / 입력 바이트
     * @param maxPackets packet limit / 패킷 한도
     * @param kind expected error / 예상 오류
     * @throws Exception on failure / 실패 시
     */
    private static void rejected(byte[] data, int maxPackets, MediaException.Kind kind) throws Exception {
        try {
            WebmFile.parseVideoSource(new ArrayByteSource(data), maxPackets);
            throw new AssertionError("invalid video index accepted");
        } catch (MediaException error) {
            Check.equal(kind, error.getKind(), "index error");
        }
    }
}
