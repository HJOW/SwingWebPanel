package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.image.avif.Av1VideoFrames;

/**
 * Decodes a complete WebM AV1 video on demand with a bounded reference window.
 * Call from a single worker thread. The input is borrowed until the caller finishes using this object.
 * <p>
 * 완전한 WebM AV1 영상을 요청한 시각에 제한된 참조 창으로 복호한다.
 * 단일 작업 스레드에서 호출한다. 호출자가 이 객체를 다 쓸 때까지 입력을 빌린다.
 */
public final class WebmAv1Video implements WebmPictures {

    /** Shared WebM clock and packet index. / 공유 WebM 시각과 패킷 색인. */
    private final WebmVideoIndex index;
    /** Codec initialization OBUs. / 코덱 초기화 OBU. */
    private final byte[] configObus;
    /** The track's declared Main profile bit depth. / 트랙의 Main 프로파일 비트 깊이 선언. */
    private final int bitDepth;
    /** Decoder for the current reference chain. / 현재 참조 사슬의 복호기. */
    private Av1VideoFrames decoder;
    /** Index of the next packet to decode. / 다음으로 복호할 패킷 번호. */
    private int next;
    /** Latest picture in decode order. / 디코딩 순서의 최근 화면. */
    private BufferedImage picture;

    /**
     * Opens and indexes a complete WebM resource.
     * <p>
     * 완전한 WebM 리소스를 열고 색인을 만든다.
     * @param input encoded resource, retained by its caller / 호출자가 소유하는 압축 리소스
     * @throws MediaException for damaged or unsupported video / 손상되거나 미지원 영상이면
     */
    public WebmAv1Video(ByteSource input) throws MediaException {
        this(new WebmVideoIndex(input, "V_AV1"));
    }

    /** Opens an already indexed AV1 track. / 이미 색인한 AV1 트랙을 연다.
     * @param index the indexed AV1 track / 색인한 AV1 트랙
     * @throws MediaException if its configuration is invalid / 잘못된 초기화 설정이면
     */
    WebmAv1Video(WebmVideoIndex index) throws MediaException {
        this.index = index;
        byte[] record = index.track.getCodecPrivate();
        configObus = configObus(record);
        bitDepth = (record[2] & 0x40) != 0 ? 10 : 8;
    }

    /** Reads configuration OBUs after the four-byte AV1 configuration. / 네 바이트 AV1 초기화 레코드 뒤의 OBU를 읽는다.
     * @param record track codec configuration / 트랙 코덱 초기화 레코드
     * @return the configuration OBUs / 초기화 OBU
     * @throws MediaException for an invalid configuration / 초기화 레코드가 잘못되었으면
     */
    private static byte[] configObus(byte[] record) throws MediaException {
        if (record.length < 4 || (record[0] & 255) != 0x81 || (record[3] & 0xe0) != 0) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid AV1 WebM configuration record");
        }
        // Main은 high_bitdepth에 따라 8 또는 10비트이며 twelve_bit는 지정하지 않는다.
        if ((record[1] & 0xe0) != 0 || (record[2] & 0x20) != 0) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "AV1 WebM video requires Main 8-bit or 10-bit");
        }
        return Arrays.copyOfRange(record, 4, record.length);
    }

    /** Returns the end timestamp in nanoseconds. / 나노초 단위의 종료 시각을 반환한다.
     * @return duration on the WebM timeline / WebM 시간축 기준 길이
     */
    public long durationNanos() {
        return index.duration;
    }

    /** Returns the start time of the first audio block. / 첫 오디오 블록의 시작 시각을 반환한다.
     * @return nanoseconds or Long.MIN_VALUE when there is no audio / 나노초 또는 오디오가 없으면 Long.MIN_VALUE
     */
    public long audioStartNanos() {
        return index.audioStart;
    }

    /**
     * Returns the picture to display at a position, or null before the first picture.
     * The result may be shared by consecutive calls and must be treated as read-only.
     * <p>
     * 주어진 시각에 표시할 화면을 반환하며 첫 화면 전이면 null이다.
     * 연속 호출에서 같은 결과를 공유할 수 있으므로 수정하지 않는다.
     * @param nanos WebM playback position / WebM 재생 시각
     * @return the latest picture at the position / 해당 시각의 가장 최근 화면
     * @throws MediaException if the frame cannot be decoded / 프레임을 복호할 수 없으면
     */
    public BufferedImage frameAt(long nanos) throws MediaException {
        int target = index.packetAt(nanos);
        if (target < 0) {
            return null;
        }
        try {
            int key = index.seekPoints[target];
            // 역방향 이동이나 키 프레임을 건너뛰는 이동은 그 키에서 참조 상태를 다시 만든다.
            if (decoder == null || target < next - 1 || next < key) {
                decoder = new Av1VideoFrames(WebmVideoIndex.LIMITS, configObus, bitDepth);
                next = key;
                picture = null;
            }
            while (next <= target) { // 표시하지 않는 패킷도 참조 갱신을 위해 순서대로 복호한다.
                BufferedImage frame = decoder.decode(index.read(next));
                if (frame != null) {
                    picture = frame;
                } else if (index.track.isKeyFrame(next)) {
                    throw new MediaException(MediaException.Kind.CORRUPT, "WebM key packet shows no frame");
                }
                next++;
            }
            return picture;
        } catch (MediaException ex) {
            decoder = null;
            picture = null;
            throw ex;
        }
    }

}
