package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Compares decoded frames and seeks with a libdav1d reference. / 복호와 탐색 결과를 libdav1d 기준과 대조한다. */
public final class WebmAv1VideoTest {

    /** Creates the test suite. / 시험 모음을 만든다. */
    public WebmAv1VideoTest() {
    }

    /** Checks key frames, inter frames, intervals and seeks across independently encoded groups.
     * 키 프레임, 인터 프레임, 표시 구간과 프레임 그룹 사이의 탐색을 확인한다.
     * @throws Exception if the video does not match / 영상이 다르면
     */
    public void testPlaybackTimestampsAndSeeks() throws Exception {
        byte[] reference = resource("av1-seek.rgb.gz", true);
        WebmAv1Video video = new WebmAv1Video(new ArrayByteSource(resource("av1-seek.webm", false)));
        Check.equal(1300000000L, video.durationNanos(), "duration");
        Check.isTrue(video.frameAt(-1) == null, "before first frame");
        for (int i = 0; i < 13; i++) { // 독립 디코더의 모든 프레임과 비교한다.
            long time = 100000000L * i;
            BufferedImage image = video.frameAt(time);
            compare(image, reference, i);
            Check.isTrue(image == video.frameAt(time + 99999999L), "holds image until the next timestamp");
        }
        int[] seeks = { 1, 11, 7, 9, 0, 6, 12 };
        for (int frame : seeks) { // 방향과 키 프레임 기준을 바꾸며 참조 상태를 다시 만든다.
            compare(video.frameAt(100000000L * frame), reference, frame);
        }
    }

    /** Checks packet-level rejection and recovery via an intact random access point.
     * 손상 패킷의 거부와 온전한 임의 접근 지점에서의 복구를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testCorruptInterFrame() throws Exception {
        byte[] file = resource("av1-seek.webm", false);
        ArrayByteSource source = new ArrayByteSource(file);
        WebmFile.Track track = WebmFile.parseVideoSource(source, 20).getTracks().get(0);
        file[track.getOffset(1)] |= (byte) 0x80;
        WebmAv1Video video = new WebmAv1Video(source);
        try {
            video.frameAt(100000000L);
            throw new AssertionError("corrupt inter packet accepted");
        } catch (MediaException ex) {
            Check.equal(MediaException.Kind.CORRUPT, ex.getKind(), "malformed OBU");
        }
        compare(video.frameAt(600000000L), resource("av1-seek.rgb.gz", true), 6);
    }

    /** Checks invisible reference frames and show-existing frames in a full-range stream.
     * 전체 범위 스트림의 숨은 참조 프레임과 참조 화면 재표시를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testHiddenReferences() throws Exception {
        byte[] reference = resource("av1-hidden.rgb.gz", true);
        WebmAv1Video video = new WebmAv1Video(new ArrayByteSource(resource("av1-hidden.webm", false)));
        for (int i = 0; i < 52; i++) { // WebM의 밀리초 단위로 반올림된 시각에서 프레임마다 읽는다.
            compare(video.frameAt(((125L * i + 1L) / 2L) * 1000000L), reference, i);
        }
        compare(video.frameAt(2375000000L), reference, 38);
    }

    /** Compares Main 10-bit SDR key and inter frames in both ranges and checks seeking across key frames.
     * 두 색 범위의 Main 10비트 SDR 키·인터 프레임을 비교하고 키 프레임 사이의 탐색을 확인한다.
     * @throws Exception if the stream or reference is invalid / 스트림 또는 기준 자료가 잘못되었으면 */
    public void testMainTenBitSdrFramesAndSeeks() throws Exception {
        compareTenBitSequence("av1-main10", 12);
        compareTenBitSequence("av1-main10-full", 5);
    }

    /** Rejects a mismatched bit depth in CodecPrivate and an HDR sequence on the SDR playback path.
     * CodecPrivate의 비트 깊이 불일치와 SDR 재생 경로의 HDR 시퀀스를 거부한다.
     * @throws Exception if fixture loading or video validation fails / 자료 읽기나 영상 검증 실패 시 */
    public void testMainTenBitConfigurationValidation() throws Exception {
        byte[] data = resource("av1-main10.webm", false);
        ArrayByteSource source = new ArrayByteSource(data);
        byte[] record = WebmFile.parseVideoSource(source, 20).getTracks().get(0).getCodecPrivate();
        Check.isTrue((record[2] & 0x40) != 0, "reference track declares high bit depth");
        int position = configurationOffset(data, record);
        byte flags = data[position + 2];
        data[position + 2] = (byte) (flags & ~0x40);
        assertRejected(data, MediaException.Kind.CORRUPT);
        data[position + 2] = (byte) (flags | 0x20);
        assertRejected(data, MediaException.Kind.UNSUPPORTED_FORMAT);
        data[position + 2] = flags;
        data[position + 1] |= (byte) 0x20;
        assertRejected(data, MediaException.Kind.UNSUPPORTED_FORMAT);
        assertRejected(resource("av1-main10-hdr.webm", false), MediaException.Kind.UNSUPPORTED_FORMAT);
    }

    /** Checks one reference sequence, then visits the last and first packets again.
     * 기준 시퀀스 하나와 마지막·첫 패킷의 재탐색을 확인한다.
     * @param name fixture base name / 자료 이름
     * @param frames number of frames at ten frames per second / 초당 10프레임인 자료의 프레임 수
     * @throws Exception if opening, decoding or seeking fails / 열기, 복호 또는 탐색 실패 시 */
    private static void compareTenBitSequence(String name, int frames) throws Exception {
        WebmAv1Video video = new WebmAv1Video(new ArrayByteSource(resource(name + ".webm", false)));
        byte[] reference = resource(name + ".rgb.gz", true);
        Check.equal(frames * 100000000L, video.durationNanos(), name + " duration");
        // 처음과 끝뿐 아니라 참조에 의존한 모든 중간 프레임도 비교한다.
        for (int frame = 0; frame < frames; frame++) {
            compare(video.frameAt(frame * 100000000L), reference, frame);
        }
        compare(video.frameAt(100000000L), reference, 1);
        compare(video.frameAt((frames - 1) * 100000000L), reference, frames - 1);
        compare(video.frameAt(0), reference, 0);
    }

    /** Locates the parsed CodecPrivate record so that the original container can be mutated for validation.
     * 읽은 CodecPrivate 레코드를 찾아 원래 컨테이너를 검증용으로 바꿀 수 있게 한다.
     * @param data original WebM bytes / 원래 WebM 바이트
     * @param record codec private bytes / 코덱 초기화 바이트
     * @return record's byte offset / 레코드의 바이트 위치 */
    private static int configurationOffset(byte[] data, byte[] record) {
        // 마커가 맞는 위치에서만 레코드의 전체 바이트를 비교한다.
        for (int i = 0; i <= data.length - record.length; i++) {
            if (data[i] == record[0] && Arrays.equals(record, Arrays.copyOfRange(data, i, i + record.length))) {
                return i;
            }
        }
        throw new AssertionError("reference configuration not found");
    }

    /** Opens and attempts to display the first frame of an invalid track.
     * 잘못된 트랙을 열고 첫 프레임의 표시를 시도한다.
     * @param data encoded fixture / 부호화 자료
     * @param kind expected error / 기대 오류 */
    private static void assertRejected(byte[] data, MediaException.Kind kind) {
        try {
            new WebmAv1Video(new ArrayByteSource(data)).frameAt(0);
            throw new AssertionError("invalid track accepted: " + kind);
        } catch (MediaException ex) {
            Check.equal(kind, ex.getKind(), ex.getMessage());
        }
    }

    /** Compares all three channels with RGB generated by libdav1d and FFmpeg's color conversion.
     * libdav1d와 FFmpeg 색 변환이 생성한 RGB의 세 채널을 비교한다.
     * @param image the decoded picture / 복호 화면
     * @param reference packed RGB frames / RGB 프레임열
     * @param frame index in the reference / 기준의 프레임 번호
     */
    private static void compare(BufferedImage image, byte[] reference, int frame) {
        Check.notNull(image, "image");
        Check.equal(64, image.getWidth(), "width");
        Check.equal(48, image.getHeight(), "height");
        int index = frame * 64 * 48 * 3;
        int max = 0;
        for (int y = 0; y < 48; y++) { // 각 줄의 화면 화소를 훑는다.
            for (int x = 0; x < 64; x++) {
                int rgb = image.getRGB(x, y);
                for (int shift = 16; shift >= 0; shift -= 8) { // 색 변환 정수 반올림과 보간 차이를 측정한다.
                    max = Math.max(max, Math.abs(((rgb >> shift) & 255) - (reference[index++] & 255)));
                }
            }
        }
        Check.isTrue(max <= 4, "frame " + frame + " has maximum channel error " + max);
    }

    /** Loads a checked-in fixture. / 저장소의 시험 자료를 읽는다.
     * @param name fixture file name / 시험 파일 이름
     * @param compressed whether the fixture uses gzip / gzip 형식인지 여부
     * @return fixture bytes / 시험 자료 바이트
     * @throws IOException if the fixture cannot be read / 자료를 읽을 수 없으면
     */
    private static byte[] resource(String name, boolean compressed) throws IOException {
        InputStream data = WebmAv1VideoTest.class.getResourceAsStream("/media/" + name);
        Check.notNull(data, name);
        try {
            InputStream input = compressed ? new GZIPInputStream(data) : data;
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] bytes = new byte[4096];
            int count;
            while ((count = input.read(bytes)) >= 0) { // 작은 고정 시험 자료를 메모리로 읽는다.
                output.write(bytes, 0, count);
            }
            return output.toByteArray();
        } finally {
            data.close();
        }
    }
}
