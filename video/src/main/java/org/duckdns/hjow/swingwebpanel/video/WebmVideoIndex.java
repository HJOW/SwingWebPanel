package org.duckdns.hjow.swingwebpanel.video;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSourceException;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;

/** Shared packet and clock index for optional WebM decoders. / 선택 WebM 복호기들이 공유하는 패킷과 시각 색인. */
final class WebmVideoIndex {

    /** Limits of the optional video decoders. / 선택 영상 복호기의 한도. */
    static final DecodeLimits LIMITS = new DecodeLimits(1920L * 1080, 64L * 1024 * 1024, 200000, Long.MAX_VALUE);
    /** Maximum packet bytes copied for a single decode. / 단일 복호에서 복사할 최대 패킷 바이트 수. */
    private static final int MAX_PACKET_BYTES = 4 * 1024 * 1024;
    /** Maximum packets between seek points. / 탐색 지점 사이 최대 패킷 수. */
    private static final int MAX_SEEK_PACKETS = 600;
    /** Maximum duration used for media time arithmetic. / 미디어 시간 계산에 사용하는 길이 한도. */
    private static final long MAX_DURATION = 4L * 60 * 60 * 1000000000L;

    /** Borrowed encoded input. / 빌린 압축 입력. */
    private final ByteSource input;
    /** Selected track, bounded at index construction. / 색인 생성 시 한도를 확인한 선택 트랙. */
    final WebmFile.Track track;
    /** Nearest previous seek point by packet position. / 패킷별 가장 가까운 이전 탐색 지점. */
    final int[] seekPoints;
    /** End of the video timeline in nanoseconds. / 나노초 단위 영상 시간축 끝. */
    final long duration;
    /** First audio block timestamp, or Long.MIN_VALUE. / 첫 오디오 블록 시각 또는 Long.MIN_VALUE. */
    final long audioStart;

    /** Opens a complete video resource without copying packets. / 완전한 영상 리소스를 패킷 복사 없이 연다.
     * @param input caller-owned input / 호출자 소유 입력
     * @param codec restricted codec ID, or null for any supported codec / 제한할 코덱 ID 또는 모든 지원 코덱이면 null
     * @throws MediaException for invalid or unsupported input / 잘못되었거나 미지원 입력이면
     */
    WebmVideoIndex(ByteSource input, String codec) throws MediaException {
        this(input, parse(input, false), codec);
    }

    /** Bounds file size before parsing an optional video resource. / 선택 영상 리소스를 해석하기 전에 파일 크기를 검사한다.
     * @param input borrowed input / 빌린 입력
     * @param includeAudio whether to retain audio packet offsets / 오디오 패킷 위치를 보관할지 여부
     * @return WebM packet index / WebM 패킷 색인
     * @throws MediaException for invalid or excessive resources / 리소스가 올바르지 않거나 한도를 넘으면 */
    static WebmFile parse(ByteSource input, boolean includeAudio) throws MediaException {
        if (input.length() > LIMITS.getMaxBytes()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "WebM video exceeds the encoded size limit");
        }
        return WebmFile.parseVideoSource(input, LIMITS.getMaxFrames(), includeAudio);
    }

    /** Builds the legacy first-video-track timeline. / 기존 첫 영상 트랙의 시간축을 만든다.
     * @param input borrowed input / 빌린 입력
     * @param file WebM index / WebM 색인
     * @param codec optional codec restriction / 선택 코덱 제한
     * @throws MediaException for invalid data / 데이터가 올바르지 않으면 */
    private WebmVideoIndex(ByteSource input, WebmFile file, String codec) throws MediaException {
        this(input, selectTrack(file, codec), audioStart(file));
    }

    /** Builds a seek index for an already parsed video track. / 해석한 영상 트랙의 탐색 색인을 만든다.
     * @param input borrowed input / 빌린 입력
     * @param track chosen video track / 선택 영상 트랙
     * @param audioStart timestamp offset of the legacy audio track / 기존 오디오 트랙의 타임스탬프 오프셋
     * @throws MediaException for invalid video packets / 영상 패킷이 올바르지 않으면 */
    WebmVideoIndex(ByteSource input, WebmFile.Track track, long audioStart) throws MediaException {
        this.input = input;
        this.track = track;
        this.audioStart = audioStart;
        seekPoints = new int[track.getFrameCount()];
        int key = -1;
        long previous = -MAX_DURATION;
        for (int i = 0; i < seekPoints.length; i++) { // 표시 시각과 임의 접근 지점을 검사한다.
            long time = track.getTime(i);
            if (time < previous || time > MAX_DURATION) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "unordered or out-of-range WebM video timestamp");
            }
            if (track.isKeyFrame(i)) {
                key = i;
            }
            if (key < 0) {
                throw new MediaException(MediaException.Kind.CORRUPT, "WebM video has no initial key frame");
            }
            if (i - key >= MAX_SEEK_PACKETS || track.getSize(i) > MAX_PACKET_BYTES || track.getAlphaSize(i) > MAX_PACKET_BYTES) {
                throw new MediaException(MediaException.Kind.TOO_LARGE, "WebM video exceeds the packet or seek interval limit");
            }
            seekPoints[i] = key;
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

    /** Finds the first video track that one of the available decoders can open.
     * 사용할 수 있는 복호기에서 열 수 있는 첫 영상 트랙을 찾는다.
     * @param file indexed WebM document / 색인한 WebM 문서
     * @param codec optional codec restriction / 선택 코덱 제한
     * @return the video track / 영상 트랙
     * @throws MediaException when no supported track was found / 지원하는 트랙을 찾지 못했으면
     */
    private static WebmFile.Track selectTrack(WebmFile file, String codec) throws MediaException {
        for (WebmFile.Track candidate : file.getTracks()) { // 압축·암호화되지 않은 영상 트랙을 찾는다.
            if (supports(candidate) && (codec == null || codec.equals(candidate.getCodecId()))) {
                return candidate;
            }
        }
        throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "WebM has no supported video track");
    }

    /** Checks whether a track can use one of the available WebM video codecs. / 제공하는 WebM 영상 코덱을 사용할 수 있는지 확인한다.
     * @param track resource track / 리소스 트랙
     * @return true for a supported occupied track / 지원되는 데이터 있는 트랙이면 true */
    static boolean supports(WebmFile.Track track) {
        String id = track.getCodecId();
        return track.getType() == 1 && track.isEnabled() && track.getFrameCount() > 0 && !track.hasContentEncodings()
                && ("V_AV1".equals(id) || "V_VP9".equals(id) || "V_VP8".equals(id));
    }

    /** Finds the first occupied audio track and validates its initial timestamp.
     * 데이터가 있는 첫 오디오 트랙의 시작 시각을 확인한다.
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

    /** Reads one indexed video packet. / 색인한 영상 패킷 하나를 읽는다.
     * @param i packet index / 패킷 번호
     * @return encoded packet / 부호화 패킷
     * @throws MediaException on a truncated packet or input failure / 패킷이 잘렸거나 읽기 실패 시
     */
    byte[] read(int i) throws MediaException {
        return readBytes(track.getOffset(i), track.getSize(i));
    }

    /** Reads the VP8 alpha payload paired with a color packet.
     * 색상 패킷에 대응하는 VP8 알파 자료를 읽는다.
     * @param i color packet index / 색상 패킷 번호
     * @return alpha payload or null / 알파 자료 또는 null
     * @throws MediaException on a truncated packet / 잘린 패킷인 경우 */
    byte[] readAlpha(int i) throws MediaException {
        int size = track.getAlphaSize(i);
        return size == 0 ? null : readBytes(track.getAlphaOffset(i), size);
    }

    /** Copies one bounded packet from the shared input. / 공유 입력에서 크기를 검사한 패킷 하나를 복사한다.
     * @param offset packet start / 패킷 시작
     * @param size byte count / 바이트 수
     * @return packet payload / 패킷 자료
     * @throws MediaException on a read error / 읽기 오류인 경우 */
    private byte[] readBytes(int offset, int size) throws MediaException {
        byte[] packet = new byte[size];
        try {
            if (input.read(offset, packet, 0, packet.length) != packet.length) {
                throw new MediaException(MediaException.Kind.CORRUPT, "truncated WebM packet");
            }
            return packet;
        } catch (ByteSourceException ex) {
            throw ex.toMediaException();
        }
    }

    /** Locates the last packet at or before the position. / 주어진 시각 이전이나 같은 시각의 마지막 패킷을 찾는다.
     * @param nanos playback position / 재생 시각
     * @return the packet index or -1 / 패킷 번호 또는 -1
     */
    int packetAt(long nanos) {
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
