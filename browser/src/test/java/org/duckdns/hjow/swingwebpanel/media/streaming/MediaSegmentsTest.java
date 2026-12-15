package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.audio.testkit.AudioKit;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments.Segment;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests incremental media framing against actual fragmented MP4 and WebM.
 * 실제 조각화 MP4와 WebM으로 증분 미디어 구분기를 시험한다. */
public class MediaSegmentsTest {
    /** Checks portable fragmented FLAC and preserves independently encoded samples. / 조각화 FLAC을 검증하고 독립 인코딩의 표본을 보존한다.
     * @throws Exception on decode or fixture failure / 복호 또는 시험 자료 실패 시 */
    public void testIsoBmffPartialBoxesAndDecodeTimes() throws Exception {
        byte[] input = fixture("/media/audio/flac/stream-fragments.mp4");
        MediaSegments parser = MediaSegments.create(false);
        List<Segment> pieces = appendSmallChunks(parser, input);
        Check.isTrue(pieces.size() >= 4 && pieces.get(0).initialization, "ftyp and moov form one initialization segment");
        Check.equal(Double.valueOf(0), Double.valueOf(pieces.get(1).timestamp), "first tfdt");
        for (int i = 2; i < pieces.size(); i++) { // 조각마다 독립 트랙 시간값이 증가하는지 확인한다.
            Check.isTrue(pieces.get(i).timestamp > pieces.get(i - 1).timestamp, "decode time increases");
        }
        byte[] joined = join(pieces);
        PcmSource original = AudioDecoders.open(input, "audio/mp4", DecodeLimits.DEFAULT);
        PcmSource reconstructed = AudioDecoders.open(joined, "audio/mp4", DecodeLimits.DEFAULT);
        try {
            Check.equal(8400L, reconstructed.getFrameCount(), "one intact 8 kHz timeline after framing");
            Check.isTrue(Arrays.equals(AudioKit.readAll(original), AudioKit.readAll(reconstructed)), "every encoded FLAC sample survives");
        } finally {
            original.close();
            reconstructed.close();
        }
    }

    /** Checks both finite WebM Segment headers and unknown-size Clusters. / 길이가 있는 WebM Segment와 길이 미정 클러스터를 확인한다.
     * @throws Exception on malformed fixture / 시험 파일이 손상됐으면 */
    public void testWebmPartialVariableFieldsAndUnknownCluster() throws Exception {
        byte[] input = fixture("/media/audio/webm/dual-tracks.webm");
        List<Segment> finite = appendSmallChunks(MediaSegments.create(true), input);
        Check.isTrue(finite.size() >= 2 && finite.get(0).initialization, "EBML, Segment, Info and Tracks comprise initialization");
        byte[] encodedCluster = join(finite.subList(1, 2));
        Check.equal(0x1F, encodedCluster[0] & 255, "media unit starts with Cluster");
        int width = Integer.numberOfLeadingZeros(encodedCluster[4] & 255) - 23;
        encodedCluster[4] = (byte) ((1 << (9 - width)) - 1);
        Arrays.fill(encodedCluster, 5, 4 + width, (byte) 255);
        MediaSegments parser = MediaSegments.create(true);
        Check.equal(1, parser.append(join(finite.subList(0, 1))).size(), "initialization available without a cluster");
        Check.equal(0, parser.append(encodedCluster).size(), "unknown cluster waits for its delimiter");
        List<Segment> closed = parser.end();
        Check.equal(1, closed.size(), "end of stream delimitates the last cluster");
        Check.equal(Double.valueOf(finite.get(1).timestamp), Double.valueOf(closed.get(0).timestamp), "time scale and first block");
        Check.isTrue(Arrays.equals(encodedCluster, join(closed)), "raw unknown-size cluster retained");
    }

    /** Verifies that abort discards a partial fragment, preserving a valid initialization. / 취소가 부분 조각만 지우고 완료 초기화를 보존하는지 확인한다.
     * @throws Exception when parsing or fixture loading fails / 구분 또는 시험 자료 로드가 실패하면 */
    public void testIncompleteAppendResetAndCorruptBoxes() throws Exception {
        List<Segment> pieces = appendSmallChunks(MediaSegments.create(false), fixture("/media/audio/flac/stream-fragments.mp4"));
        MediaSegments parser = MediaSegments.create(false);
        parser.append(join(pieces.subList(0, 1)));
        byte[] fragment = join(pieces.subList(1, 2));
        Check.equal(0, parser.append(Arrays.copyOf(fragment, fragment.length - 1)).size(), "partial mdat is not emitted");
        try {
            parser.end();
            throw new AssertionError("partial mdat accepted as a complete stream");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "end catches incomplete bytes");
        }
        parser.reset();
        Check.equal(1, parser.append(fragment).size(), "fragment can be appended again after abort");
        try {
            parser.append(new byte[] { 0, 0, 0, 4, 'm', 'o', 'o', 'v' });
            throw new AssertionError("box smaller than its header was accepted");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "bad length is rejected");
        }
    }

    /** Appends irregularly sized chunks, starting with individual header bytes. / 개별 헤더 바이트부터 불규칙한 크기로 추가한다.
     * @param parser byte stream parser / 바이트 스트림 구분기
     * @param file complete encoded file / 완성 인코딩 파일
     * @return recognized units in order / 순서대로 인식한 단위
     * @throws Exception on parsing failure / 구분이 실패하면 */
    private static List<Segment> appendSmallChunks(MediaSegments parser, byte[] file) throws Exception {
        List<Segment> units = new ArrayList<Segment>();
        for (int at = 0; at < file.length;) { // 여러 헤더와 미디어 본문을 서로 다른 위치에서 잘라 입력한다.
            int step = Math.min(1 + at % 41, file.length - at);
            units.addAll(parser.append(Arrays.copyOfRange(file, at, at + step)));
            at += step;
        }
        units.addAll(parser.end());
        return units;
    }

    /** Joins segments as encoded media bytes. / 세그먼트를 인코딩 바이트로 연결한다.
     * @param units ordered segments / 순서대로 정렬한 세그먼트
     * @return concatenated bytes / 연결한 바이트
     * @throws Exception if writing fails / 쓰기가 실패하면 */
    private static byte[] join(List<Segment> units) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Segment segment : units) { // 세그먼트의 인코딩 바이트를 순서대로 넣는다.
            segment.writeTo(out);
        }
        return out.toByteArray();
    }

    /** Reads the generated file from the test resources. / 시험 리소스에서 생성한 파일을 읽는다.
     * @param path classpath resource name / 클래스패스 리소스 이름
     * @return fixture bytes / 시험 바이트
     * @throws Exception if the fixture is missing / 시험 파일이 없으면 */
    private static byte[] fixture(String path) throws Exception {
        InputStream in = MediaSegmentsTest.class.getResourceAsStream(path);
        if (in == null) {
            throw new AssertionError("missing fixture: " + path);
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[2048];
            int count;
            while ((count = in.read(buffer)) >= 0) { // 리소스를 끝까지 읽는다.
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
