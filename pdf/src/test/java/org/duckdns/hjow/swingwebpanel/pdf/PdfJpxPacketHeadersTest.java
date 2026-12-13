package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 packed packet header assembly. / JPEG 2000 패킷 머리부 모음의 조립을 검사한다. */
public final class PdfJpxPacketHeadersTest {
    /** Empty marker sequence or packet body. / 비어 있는 마커 모음 또는 패킷 본문. */
    private static final byte[] EMPTY = new byte[0];

    /** Creates packed packet header tests. / 패킷 머리부 모음 시험을 만든다. */
    public PdfJpxPacketHeadersTest() {
    }

    /** Checks PPM fragments read in index order and attached to tile parts in codestream order. / PPM 조각을 색인 순으로 읽고 타일 부분의 코드스트림 순서대로 배정하는지 확인한다.
     * @throws IOException when reading or creating fixtures fails / 시험 문서를 읽거나 만들지 못했을 때
     */
    public void testPpmOrderingAndTilePartGroups() throws IOException {
        byte[] earlier = marker(0xFF60, 0, 0, 0, 0, 5, 0x41, 0x42);
        byte[] later = marker(0xFF60, 4, 0x43, 0x44, 0x45, 0, 0, 0, 1, 0x61, 0, 0, 0, 0);
        PdfJpxCodestream stream = read(2, join(later, earlier), part(1, 0, 1, EMPTY), part(0, 0, 2, EMPTY), part(0, 1, 2, EMPTY));
        PdfJpxPacketHeaders.Packed[] groups = PdfJpxPacketHeaders.main(stream);
        Check.equal(3, groups.length, "one header group per tile part");
        PdfJpxPacketHeaders.Packed first = groups[stream.tiles[1].parts.get(0).sequence];
        Check.equal(5, first.input.remaining(), "tile one is first in the codestream and receives five bytes");
        int start = first.input.position();
        Check.equal(0x4142, first.input.u16(), "first two bytes from lower index fragment");
        first.checkBoundary(start, first.input.position());
        Check.equal(0x4344, first.input.u16(), "continuation of that group in higher index fragment");
        Check.equal(0x45, first.input.u8(), "last byte of tile one's group");
        crosses(first, start, first.input.position());
        Check.equal(0x61, groups[stream.tiles[0].parts.get(0).sequence].input.u8(), "next group is tile zero's first part");
        Check.equal(0, groups[stream.tiles[0].parts.get(1).sequence].input.remaining(), "zero length is allowed for an empty group");
    }

    /** Checks PPT parts preserve where their packet headers were made available. / PPT 데이터의 패킷 머리부를 사용할 수 있게 된 타일 부분을 보존하는지 확인한다.
     * @throws IOException when reading or creating fixtures fails / 시험 문서를 읽거나 만들지 못했을 때
     */
    public void testPptOrderingAndEarlierAnnouncements() throws IOException {
        byte[] low = marker(0xFF61, 0, 0x22, 0x23);
        byte[] high = marker(0xFF61, 255, 0x41);
        PdfJpxCodestream stream = read(1, EMPTY, part(0, 0, 3, join(high, low)), part(0, 1, 3, EMPTY),
                part(0, 2, 3, marker(0xFF61, 0, 0x55, 0x56)));
        Check.equal(null, PdfJpxPacketHeaders.main(stream), "PPT does not supply PPM");
        PdfJpxPacketHeaders.TilePacked tile = PdfJpxPacketHeaders.tile(stream.tiles[0]);
        Check.equal(3, tile.through[0], "first part declares three bytes");
        Check.equal(3, tile.through[1], "next part can use bytes declared in the first part");
        Check.equal(5, tile.through[2], "last part adds two more bytes");
        Check.equal(0x2223, tile.bytes.input.u16(), "lowest PPT index is first");
        Check.equal(0x41, tile.bytes.input.u8(), "higher PPT index follows");
        Check.equal(0x5556, tile.bytes.input.u16(), "PPT index can restart in later parts");
    }

    /** Rejects duplicate indexes, short fragments and invalid PPM group boundaries. / 중복 색인과 짧은 조각 및 잘못된 PPM 모음 경계를 거부한다.
     * @throws IOException when creating fixtures fails / 시험 문서를 만들지 못했을 때
     */
    public void testMalformedPackedHeaders() throws IOException {
        byte[] ppm = marker(0xFF60, 0, 0, 0, 0, 0);
        byte[] plain = part(0, 0, 1, EMPTY);
        reject("Duplicate PDF JPEG 2000 packed header index", join(ppm, ppm), plain);
        reject("Short PDF JPEG 2000 packed header fragment", EMPTY, part(0, 0, 1, marker(0xFF61, 0)));
        reject("Extra PDF JPEG 2000 PPM tile part groups", marker(0xFF60, 0, 0, 0, 0, 0, 0, 0, 0, 0), plain);
        reject("Truncated PDF JPEG 2000 PPM packet headers", marker(0xFF60, 0, 0, 0, 0, 2, 0x41), plain);
        reject("Truncated PDF JPEG 2000", ppm, part(0, 0, 2, EMPTY), part(0, 1, 2, EMPTY));
        byte[] splitLength = join(marker(0xFF60, 0, 0, 0, 0, 1, 0x41, 0, 0), marker(0xFF60, 1, 0, 0, 0x42, 0x43));
        reject("Split PDF JPEG 2000 packed packet header field", splitLength, part(0, 0, 2, EMPTY), part(0, 1, 2, EMPTY));
    }

    /** Checks that a single header cannot cross a fragment boundary. / 머리부 하나가 조각 경계를 넘으면 거부하는지 검사한다.
     * @param packed header group / 머리부 모음
     * @param start first byte / 첫 바이트
     * @param end exclusive byte limit / 포함하지 않는 끝 바이트 위치
     */
    private static void crosses(PdfJpxPacketHeaders.Packed packed, int start, int end) {
        try {
            packed.checkBoundary(start, end);
            Check.fail("Accepted a packet header divided between two PPM markers");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "Split PDF JPEG 2000", "packed header boundary diagnostic");
        }
    }

    /** Checks the error from malformed PPM or PPT headers. / 잘못된 PPM 또는 PPT 머리부의 오류를 검사한다.
     * @param diagnostic expected error fragment / 기대 오류 일부
     * @param main main extra markers / 주 머리부의 추가 마커
     * @param parts encoded tile parts / 인코딩한 타일 부분
     * @throws IOException on unexpected test errors / 예상 밖 시험 오류 시
     */
    private static void reject(String diagnostic, byte[] main, byte[]... parts) throws IOException {
        PdfJpxCodestream stream = read(1, main, parts);
        try {
            PdfJpxPacketHeaders.main(stream);
            PdfJpxPacketHeaders.tile(stream.tiles[0]);
            Check.fail("Accepted malformed packed JPEG 2000 packet headers");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "malformed packed headers diagnostic");
        }
    }

    /** Reads a small JPEG 2000 codestream with specified supplemental markers. / 지정한 추가 마커가 있는 작은 JPEG 2000 코드스트림을 읽는다.
     * @param tiles number of horizontal tiles / 가로 방향 타일 수
     * @param main main supplemental markers / 주 머리부의 추가 마커
     * @param parts encoded tile parts / 인코딩한 타일 부분
     * @return framed codestream / 경계를 계산한 코드스트림
     * @throws IOException when constructing or reading bytes fails / 바이트 생성 또는 읽기 실패 시
     */
    private static PdfJpxCodestream read(int tiles, byte[] main, byte[]... parts) throws IOException {
        byte[] siz = PdfJpxGeometryTest.sizStream(new int[] { tiles, 1, 0, 0, 1, 1, 0, 0 }, new int[][] { { 7, 1, 1 } });
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.write(siz, 0, siz.length - 2);
        out.write(new byte[] { (byte) 255, 0x52, 0, 12, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1,
            (byte) 255, 0x5C, 0, 4, 0x40, 0x40 });
        out.write(main);
        // 주 머리부 뒤에 각 타일 부분을 코드스트림 순서로 이어 붙인다.
        for (byte[] part : parts) {
            out.write(part);
        }
        out.writeShort(0xFFD9);
        return PdfJpxCodestream.read(PdfJpxContainer.read(bytes.toByteArray()));
    }

    /** Creates an empty tile part with supplemental markers. / 추가 마커가 있는 빈 타일 부분을 만든다.
     * @param tile tile index / 타일 색인
     * @param index part index / 부분 색인
     * @param count part count / 부분 수
     * @param markers supplemental markers / 추가 마커
     * @return encoded tile part / 인코딩한 타일 부분
     * @throws IOException on fixture construction failure / 시험 자료 생성 실패 시
     */
    private static byte[] part(int tile, int index, int count, byte[] markers) throws IOException {
        return PdfJpxCodestreamTest.part(tile, index, count, -1, markers, true, EMPTY);
    }

    /** Prefixes the provided marker payload with a code and length. / 마커 본문 앞에 번호와 길이를 붙인다.
     * @param code marker number / 마커 번호
     * @param bytes unsigned payload bytes / 부호 없는 본문 바이트
     * @return complete marker segment / 완성한 마커 세그먼트
     * @throws IOException when construction fails / 만들기에 실패했을 때
     */
    private static byte[] marker(int code, int... bytes) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);
        out.writeShort(code);
        out.writeShort(bytes.length + 2);
        // 마커 필드를 표본의 한 바이트씩 쓴다.
        for (int value : bytes) {
            out.writeByte(value);
        }
        return buffer.toByteArray();
    }

    /** Concatenates two marker segments in their intended file order. / 두 마커 세그먼트를 지정한 파일 순서로 붙인다.
     * @param first first marker / 첫 마커
     * @param second second marker / 두 번째 마커
     * @return joint marker sequence / 연결한 마커 모음
     * @throws IOException when construction fails / 만들기에 실패했을 때
     */
    private static byte[] join(byte[] first, byte[] second) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(first);
        bytes.write(second);
        return bytes.toByteArray();
    }
}
