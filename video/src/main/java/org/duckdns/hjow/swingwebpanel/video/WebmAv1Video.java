package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSourceException;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.media.image.avif.Av1VideoFrames;

/**
 * Decodes a complete WebM AV1 video on demand with a bounded reference window.
 * Call from a single worker thread. The input is borrowed until the caller finishes using this object.
 * <p>
 * 완전한 WebM AV1 영상을 요청한 시각에 제한된 참조 창으로 복호한다.
 * 단일 작업 스레드에서 호출한다. 호출자가 이 객체를 다 쓸 때까지 입력을 빌린다.
 */
public final class WebmAv1Video {

    /** Maximum decoded picture size and encoded resource size. / 화면 최대 픽셀 수와 인코딩 리소스 크기 제한. */
    private static final DecodeLimits LIMITS = new DecodeLimits(1920L * 1080, 64L * 1024 * 1024, 200000, Long.MAX_VALUE);
    /** Maximum packet bytes copied for a single decode. / 단일 복호에서 복사할 최대 패킷 바이트 수. */
    private static final int MAX_PACKET_BYTES = 4 * 1024 * 1024;
    /** Maximum packets between seek points. / 탐색 지점 사이 최대 패킷 수. */
    private static final int MAX_SEEK_PACKETS = 600;
    /** Maximum duration, which also bounds conversion between clock units. / 최대 길이. 시계 단위 변환 범위도 제한한다. */
    private static final long MAX_DURATION = 4L * 60 * 60 * 1000000000L;

    /** Borrowed encoded input. / 빌린 압축 입력. */
    private final ByteSource input;
    /** Index of the selected video track. / 선택한 영상 트랙의 색인. */
    private final WebmFile.Track track;
    /** Codec initialization OBUs. / 코덱 초기화 OBU. */
    private final byte[] configObus;
    /** Most recent key packet for every packet. / 패킷별 가장 가까운 이전 키 패킷. */
    private final int[] seekPoints;
    /** End of the video in nanoseconds. / 나노초 단위 영상 끝. */
    private final long duration;
    /** First audio block time on the container timeline. / 컨테이너 시간축의 첫 오디오 블록 시각. */
    private final long audioStart;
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
        if (input.length() > LIMITS.getMaxBytes()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "WebM video exceeds the encoded size limit");
        }
        this.input = input;
        WebmFile file = WebmFile.parseVideoSource(input, LIMITS.getMaxFrames());
        track = av1Track(file);
        audioStart = audioStart(file);
        configObus = configObus(track.getCodecPrivate());
        seekPoints = new int[track.getFrameCount()];
        int key = -1;
        long previous = -MAX_DURATION;
        // 표시 시각이 순서대로 있는지 확인하면서 임의 접근 지점을 색인한다.
        for (int packet = 0; packet < seekPoints.length; packet++) {
            long time = track.getTime(packet);
            if (time < previous || time > MAX_DURATION) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "unordered or out-of-range WebM video timestamp");
            }
            if (track.isKeyFrame(packet)) {
                key = packet;
            }
            if (key < 0) {
                throw new MediaException(MediaException.Kind.CORRUPT, "WebM video has no initial key frame");
            }
            if (packet - key >= MAX_SEEK_PACKETS || track.getSize(packet) > MAX_PACKET_BYTES) {
                throw new MediaException(MediaException.Kind.TOO_LARGE, "WebM video exceeds the packet or seek interval limit");
            }
            seekPoints[packet] = key;
            previous = time;
        }
        int last = seekPoints.length - 1;
        long length = track.getFrameDuration(last);
        if (length <= 0) {
            length = last == 0 ? 0 : previous - track.getTime(last - 1);
        }
        if (length > MAX_DURATION - previous || previous + length < 0) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "WebM video duration is out of range");
        }
        duration = previous + length;
    }

    /** Finds the first AV1 track that has packets. / 패킷이 있는 첫 AV1 트랙을 찾는다.
     * @param file indexed WebM document / 색인한 WebM 문서
     * @return the AV1 track / AV1 트랙
     * @throws MediaException when no supported track was found / 지원하는 트랙을 찾지 못했으면
     */
    private static WebmFile.Track av1Track(WebmFile file) throws MediaException {
        for (WebmFile.Track candidate : file.getTracks()) { // 압축·암호화되지 않은 첫 AV1 영상 트랙을 찾는다.
            if (candidate.getType() == 1 && candidate.getFrameCount() > 0 && "V_AV1".equals(candidate.getCodecId())
                    && !candidate.hasContentEncodings()) {
                return candidate;
            }
        }
        throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "WebM has no supported AV1 video track");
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
        if ((record[1] & 0xe0) != 0 || (record[2] & 0x60) != 0) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "AV1 WebM video requires Main 8-bit");
        }
        return Arrays.copyOfRange(record, 4, record.length);
    }

    /** Returns the end timestamp in nanoseconds. / 나노초 단위의 종료 시각을 반환한다.
     * @return duration on the WebM timeline / WebM 시간축 기준 길이
     */
    public long durationNanos() {
        return duration;
    }

    /** Finds the first occupied audio track and validates its initial timestamp. / 데이터가 있는 첫 오디오 트랙의 시작 시각을 확인한다.
     * @param file complete video index / 완전한 영상 색인
     * @return audio start or Long.MIN_VALUE for absence / 오디오 시작 시각 또는 없으면 Long.MIN_VALUE
     * @throws MediaException for an unsupported first audio track / 첫 오디오 트랙이 미지원이면
     */
    private static long audioStart(WebmFile file) throws MediaException {
        for (WebmFile.Track candidate : file.getTracks()) { // 기존 WebM 오디오 판독기처럼 첫 오디오 트랙을 선택한다.
            long start = candidate.getAudioStart();
            if (start != Long.MIN_VALUE) {
                String codec = candidate.getCodecId();
                if (candidate.hasContentEncodings() || (!"A_OPUS".equals(codec) && !"A_VORBIS".equals(codec))
                        || start < -MAX_DURATION || start > MAX_DURATION) {
                    throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "unsupported WebM video audio track");
                }
                return start;
            }
        }
        return Long.MIN_VALUE;
    }

    /** Returns the start time of the first audio block. / 첫 오디오 블록의 시작 시각을 반환한다.
     * @return nanoseconds or Long.MIN_VALUE when there is no audio / 나노초 또는 오디오가 없으면 Long.MIN_VALUE
     */
    long audioStartNanos() {
        return audioStart;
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
        int target = packetAt(nanos);
        if (target < 0) {
            return null;
        }
        try {
            int key = seekPoints[target];
            // 역방향 이동이나 키 프레임을 건너뛰는 이동은 그 키에서 참조 상태를 다시 만든다.
            if (decoder == null || target < next - 1 || next < key) {
                decoder = new Av1VideoFrames(LIMITS, configObus);
                next = key;
                picture = null;
            }
            while (next <= target) { // 표시하지 않는 패킷도 참조 갱신을 위해 순서대로 복호한다.
                byte[] packet = new byte[track.getSize(next)];
                if (input.read(track.getOffset(next), packet, 0, packet.length) != packet.length) {
                    throw new MediaException(MediaException.Kind.CORRUPT, "truncated WebM packet");
                }
                BufferedImage frame = decoder.decode(packet);
                if (frame != null) {
                    picture = frame;
                } else if (track.isKeyFrame(next)) {
                    throw new MediaException(MediaException.Kind.CORRUPT, "WebM key packet shows no frame");
                }
                next++;
            }
            return picture;
        } catch (ByteSourceException ex) {
            decoder = null;
            picture = null;
            throw ex.toMediaException();
        } catch (MediaException ex) {
            decoder = null;
            picture = null;
            throw ex;
        }
    }

    /** Locates the last packet at or before the position. / 주어진 시각 이전이나 같은 시각의 마지막 패킷을 찾는다.
     * @param nanos playback position / 재생 시각
     * @return the packet index or -1 / 패킷 번호 또는 -1
     */
    private int packetAt(long nanos) {
        int low = 0;
        int high = seekPoints.length;
        while (low < high) { // 재생 시각을 넘는 첫 패킷을 이진 탐색한다.
            int mid = low + (high - low) / 2;
            if (track.getTime(mid) <= nanos) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low - 1;
    }
}
