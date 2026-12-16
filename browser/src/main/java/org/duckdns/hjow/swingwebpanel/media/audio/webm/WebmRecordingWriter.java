package org.duckdns.hjow.swingwebpanel.media.audio.webm;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.List;

/** Writes a streaming WebM segment from VP8 key frames and Vorbis audio packets. / VP8 키 프레임 및 Vorbis 오디오 패킷으로 스트리밍 WebM 세그먼트를 작성한다. */
public final class WebmRecordingWriter {
    /** Maximum number supported by a one-byte block track number. / 1바이트 블록 트랙 번호로 지원하는 최대 트랙 수. */
    public static final int MAX_TRACKS = 126;
    /** Text encoding of EBML strings. / EBML 문자열 인코딩. */
    private static final Charset UTF8 = Charset.forName("UTF-8");
    /** Sink retained across recording chunks. / 녹음 조각 사이에 유지하는 출력. */
    private final OutputStream out;
    /** Number of configured tracks. / 설정한 트랙 수. */
    private final int tracks;
    /** Last cluster timestamp in milliseconds. / 밀리초 단위 이전 클러스터 시각. */
    private long lastTimestamp;

    /** Serializes the configuration of one recording track. / 녹음 트랙 하나의 구성을 직렬화한다. */
    public static final class Track {
        /** Track kind. / 트랙 종류. */
        private final boolean video;
        /** Display width for video. / 영상 표시 너비. */
        private final int width;
        /** Display height for video. / 영상 표시 높이. */
        private final int height;
        /** Samples per second for audio. / 오디오의 초당 표본 수. */
        private final int sampleRate;
        /** Channel count for audio. / 오디오 채널 수. */
        private final int channels;
        /** Vorbis codec private data, if applicable. / 해당할 경우 Vorbis 코덱 비공개 데이터. */
        private final byte[] config;
        /** Nominal block duration in nanoseconds. / 나노초 단위 블록 기본 길이. */
        private final long duration;

        /** Stores validated track attributes. / 검증한 트랙 속성을 보관한다. */
        private Track(boolean video, int width, int height, int sampleRate, int channels, byte[] config, long duration) {
            this.video = video;
            this.width = width;
            this.height = height;
            this.sampleRate = sampleRate;
            this.channels = channels;
            this.config = config;
            this.duration = duration;
        }

        /** Configures an independently coded VP8 track. / 독립 부호 VP8 트랙을 설정한다.
         * @param width frame width / 프레임 너비
         * @param height frame height / 프레임 높이
         * @param duration frame duration in nanoseconds, or zero for a variable rate / 나노초 단위 프레임 길이. 가변률이면 0
         * @return track configuration / 트랙 구성 */
        public static Track vp8(int width, int height, long duration) {
            if (width < 1 || height < 1 || duration < 0) {
                throw new IllegalArgumentException("Invalid VP8 recording dimensions or duration");
            }
            return new Track(true, width, height, 0, 0, null, duration);
        }

        /** Configures an encoded Vorbis track. / 인코딩된 Vorbis 트랙을 설정한다.
         * @param rate audio sample rate / 오디오 표본화율
         * @param channels number of channels / 채널 수
         * @param headers identifier, comments and setup packets / 식별, 주석 및 설정 패킷
         * @return track configuration / 트랙 구성 */
        public static Track vorbis(int rate, int channels, byte[][] headers) {
            if (rate < 1 || channels < 1 || headers.length != 3) {
                throw new IllegalArgumentException("Invalid Vorbis recording description");
            }
            ByteArrayOutputStream privateData = new ByteArrayOutputStream();
            privateData.write(2);
            lace(privateData, headers[0].length);
            lace(privateData, headers[1].length);
            for (byte[] header : headers) { // 길이를 앞에 기록한 순서대로 세 헤더를 이어 붙인다.
                privateData.write(header, 0, header.length);
            }
            // 식별 패킷의 블록 크기가 고정된 스트림에만 기본 프레임 길이를 기록한다.
            int sizes = headers[0].length > 28 ? headers[0][28] & 255 : 0;
            int exponent = sizes & 15;
            long duration = exponent >= 6 && exponent <= 13 && exponent == sizes >>> 4 ? (1L << (exponent - 1)) * 1000000000L / rate : 0;
            return new Track(false, 0, 0, rate, channels, privateData.toByteArray(), duration);
        }

        /** Writes one Xiph-laced header length. / Xiph 레이싱으로 헤더 길이 하나를 기록한다. */
        private static void lace(ByteArrayOutputStream out, int length) {
            for (int rest = length; rest >= 255; rest -= 255) { // 길이가 255 이상이면 후속 바이트가 있음을 표시한다.
                out.write(255);
            }
            out.write(length % 255);
        }

        /** Creates the EBML TrackEntry for a one-based track number. / 1부터 세는 트랙 번호의 EBML TrackEntry를 만든다. */
        private byte[] entry(int number) {
            byte[] media = video ? element(0xe0, uint(0xb0, width), uint(0xba, height))
                    : element(0xe1, element(0xb5, bigEndian(Float.floatToIntBits(sampleRate), 4)), uint(0x9f, channels));
            byte[] timing = duration == 0 ? new byte[0] : uint(0x23e383, duration);
            byte[] headers = config == null ? new byte[0] : element(0x63a2, config);
            return element(0xae, uint(0xd7, number), uint(0x73c5, number), uint(0x83, video ? 1 : 2),
                    uint(0x9c, 0), text(0x86, video ? "V_VP8" : "A_VORBIS"), timing, headers, media);
        }
    }

    /**
     * Writes the shared initialization so future clusters can be exposed as independent byte slices.
     * 이후 클러스터를 독립 바이트 조각으로 전달할 수 있도록 공유 초기화를 기록한다.
     *
     * @param output caller-owned byte sink / 호출자가 소유한 바이트 출력
     * @param descriptions ordered tracks, numbered from one / 1부터 번호를 매기는 순서 있는 트랙
     * @throws IOException if the destination cannot be written / 출력에 기록할 수 없을 때
     */
    public WebmRecordingWriter(OutputStream output, List<Track> descriptions) throws IOException {
        if (output == null || descriptions.isEmpty() || descriptions.size() > MAX_TRACKS) {
            throw new IllegalArgumentException("Invalid WebM recording destination or track count");
        }
        out = output;
        tracks = descriptions.size();
        byte[] header = element(0x1a45dfa3, uint(0x4286, 1), uint(0x42f7, 1), uint(0x42f2, 4), uint(0x42f3, 8),
                text(0x4282, "webm"), uint(0x4287, 4), uint(0x4285, 2));
        out.write(header);
        out.write(new byte[] {0x18, 0x53, (byte) 0x80, 0x67, 0x01, (byte) 255, (byte) 255, (byte) 255,
            (byte) 255, (byte) 255, (byte) 255, (byte) 255});
        out.write(element(0x1549a966, uint(0x2ad7b1, 1000000), text(0x4d80, "SwingWebPanel"), text(0x5741, "SwingWebPanel")));
        byte[][] entries = new byte[tracks][];
        for (int i = 0; i < tracks; i++) { // 트랙 번호 순서대로 구성 상자를 생성한다.
            entries[i] = descriptions.get(i).entry(i + 1);
        }
        out.write(element(0x1654ae6b, entries));
    }

    /**
     * Emits one independent cluster with its audio packet or video key frame. / 오디오 패킷 또는 영상 키 프레임 하나를 독립 클러스터로 출력한다.
     *
     * @param track one-based track number / 1부터 시작하는 트랙 번호
     * @param timestamp playback timestamp in milliseconds / 밀리초 단위 재생 시각
     * @param packet encoded codec payload / 인코딩된 코덱 페이로드
     * @param padding final discard padding in nanoseconds, or zero / 마지막에 버릴 나노초 단위 패딩 또는 0
     * @throws IOException if the destination cannot be written / 출력에 기록할 수 없을 때
     */
    public void packet(int track, long timestamp, byte[] packet, long padding) throws IOException {
        if (track < 1 || track > tracks || timestamp < lastTimestamp || packet.length == 0 || padding < 0) {
            throw new IllegalArgumentException("Invalid or out-of-order WebM recording packet");
        }
        byte[] header = {(byte) (128 | track), 0, 0, (byte) (padding == 0 ? 128 : 0)};
        byte[] block = padding == 0 ? element(0xa3, header, packet)
                : element(0xa0, element(0xa1, header, packet), element(0x75a2, bigEndian(padding, 8)));
        out.write(element(0x1f43b675, uint(0xe7, timestamp), block));
        lastTimestamp = timestamp;
    }

    /** Writes a UTF-8 EBML element. / UTF-8 EBML 요소를 만든다. */
    private static byte[] text(int id, String text) {
        return element(id, text.getBytes(UTF8));
    }

    /** Writes an unsigned EBML integer with its shortest payload. / 가장 짧은 페이로드로 EBML 부호 없는 정수를 만든다. */
    private static byte[] uint(int id, long value) {
        return element(id, bigEndian(value, width(value, 8)));
    }

    /** Creates an EBML element with a minimal ID and size encoding. / 최소 ID·크기 인코딩으로 EBML 요소를 만든다. */
    private static byte[] element(int id, byte[]... parts) {
        int length = 0;
        for (byte[] part : parts) { // 모든 자식의 페이로드 길이를 합산한다.
            length += part.length;
        }
        int sizeWidth = width(length + 1L, 7);
        byte[] identifier = bigEndian(id, width(id, 8));
        byte[] size = bigEndian(length | 1L << (sizeWidth * 7), sizeWidth);
        byte[] result = new byte[identifier.length + size.length + length];
        System.arraycopy(identifier, 0, result, 0, identifier.length);
        System.arraycopy(size, 0, result, identifier.length, size.length);
        int at = identifier.length + size.length;
        for (byte[] part : parts) { // 계산한 헤더 뒤에 자식을 차례로 복사한다.
            System.arraycopy(part, 0, result, at, part.length);
            at += part.length;
        }
        return result;
    }

    /** Counts the groups of significant bits, with a minimum width of one. / 값의 유효 비트 그룹 수를 최소 1부터 센다. */
    private static int width(long value, int shift) {
        int n = 1;
        for (long left = value >>> shift; left != 0; left >>>= shift) { // 비트를 그룹 단위로 이동하며 사용한 길이를 센다.
            n++;
        }
        return n;
    }

    /** Encodes an integer in a fixed number of network-order bytes. / 정수를 지정한 바이트 수만큼 네트워크 순서로 인코딩한다. */
    private static byte[] bigEndian(long value, int length) {
        byte[] result = new byte[length];
        for (int i = result.length - 1; i >= 0; i--) { // 정수의 낮은 바이트부터 배열 뒤에 기록한다.
            result[i] = (byte) value;
            value >>>= 8;
        }
        return result;
    }
}
