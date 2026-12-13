package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 inline and packed packet routing. / JPEG 2000 인라인 및 외부 패킷 연결을 검사한다. */
public final class PdfJpxPacketRoutingTest {
    /** Empty marker or body byte sequence. / 비어 있는 마커 또는 본문 바이트 모음. */
    private static final byte[] EMPTY = new byte[0];
    /** First packet header with one coding pass and EPH. / 부호화 패스 하나와 EPH가 있는 첫 패킷 머리부. */
    private static final byte[] FIRST = { (byte) 0xE1, (byte) 0xFF, (byte) 0x92 };
    /** Next packet header with two coding passes and EPH. / 부호화 패스 두 개와 EPH가 있는 다음 패킷 머리부. */
    private static final byte[] SECOND = { (byte) 0xE8, 0x60, (byte) 0xFF, (byte) 0x92 };
    /** Body of the first contribution. / 첫 기여분의 본문. */
    private static final byte[] FIRST_BODY = { (byte) 0xA3 };
    /** Body of the second contribution. / 두 번째 기여분의 본문. */
    private static final byte[] SECOND_BODY = { (byte) 0x91, 0x55, 0x00 };

    /** Creates packet routing tests. / 패킷 연결 시험을 만든다. */
    public PdfJpxPacketRoutingTest() {
    }

    /** Reads the same codeword from inline, PPM and early PPT packet headers. / 인라인·PPM·미리 선언한 PPT의 패킷 머리부에서 같은 부호어를 읽는다.
     * @throws IOException if valid fixtures cannot be constructed or read / 유효한 시험 자료를 만들거나 읽지 못했을 때
     */
    public void testThreePacketHeaderLocations() throws IOException {
        byte[] mainPpm = marker(0xFF60, join(new byte[] { 0, 0, 0, 0, 3 }, FIRST, new byte[] { 0, 0, 0, 4 }, SECOND));
        byte[] earlyPpt = marker(0xFF61, join(new byte[] { 0 }, FIRST, SECOND));
        PdfJpxPackets inline = packets(6, EMPTY, part(0, 2, EMPTY, join(sop(0), FIRST, FIRST_BODY)),
                part(1, 2, EMPTY, join(SECOND, SECOND_BODY)));
        PdfJpxPackets ppm = packets(6, mainPpm, part(0, 2, EMPTY, join(sop(0), FIRST_BODY)),
                part(1, 2, EMPTY, join(sop(1), SECOND_BODY)));
        PdfJpxPackets ppt = packets(6, EMPTY, part(0, 2, earlyPpt, join(sop(0), FIRST_BODY)),
                part(1, 2, EMPTY, join(sop(1), SECOND_BODY)));
        // 머리부 위치와 상관없이 산술 부호어는 같은 순서로 연결되어야 한다.
        for (PdfJpxPackets tile : new PdfJpxPackets[] { inline, ppm, ppt }) {
            PdfJpxPackets.Block block = tile.precincts[0][0].blocks[0];
            Check.equal(3, block.passes, "both packets reach the same codeword");
            byte[] codeword = block.codewords.get(0).bytes();
            Check.equal(4, codeword.length, "joined length across two parts");
            Check.equal(0xA3, codeword[0] & 255, "first tile part contributes its body");
            Check.equal(0x91, codeword[1] & 255, "second tile part contributes its body");
        }
    }

    /** Lets a following SOP locate a packed packet with an empty body in the next part. / 본문이 빈 포장 패킷을 뒤 타일 부분의 SOP 번호로 연결한다.
     * @throws IOException when valid fixtures cannot be constructed or read / 유효한 시험 자료를 만들거나 읽지 못했을 때
     */
    public void testPptEmptyBodyAndFutureSop() throws IOException {
        byte[] p = marker(0xFF61, new byte[] { 0, 0, (byte) 255, (byte) 146, (byte) 0xB0, (byte) 128, (byte) 255, (byte) 146 });
        PdfJpxPackets tile = packets(6, EMPTY, part(0, 2, p, EMPTY), part(1, 2, EMPTY, join(sop(0), sop(1), FIRST_BODY)));
        PdfJpxPackets.Block block = tile.precincts[0][0].blocks[0];
        Check.equal(1, block.passes, "only the second-layer packet contains codeword bytes");
        Check.equal(0xA3, block.codewords.get(0).bytes()[0] & 255, "first included block body follows the two SOP markers");
    }

    /** Checks variable-length PLT fields and resolves a PPT header with a zero-byte body. / 가변 길이 PLT 필드를 검사하고 본문이 0바이트인 PPT 머리부를 연결한다.
     * @throws IOException if fixtures cannot be created or read / 시험 자료를 만들거나 읽지 못했을 때
     */
    public void testPltOrderingAndPackedLength() throws IOException {
        byte[] ordered = marker(0xFF58, new byte[] { 0, (byte) 0x81, 5 });
        byte[] reversed = marker(0xFF58, new byte[] { 7, 1 });
        byte[] data = join(new byte[] { (byte) 0xEF, (byte) 0xA0, (byte) 0x80 }, new byte[130], new byte[] { 0 });
        PdfJpxPackets inline = packets(0, EMPTY, part(0, 1, join(reversed, ordered), data));
        Check.equal(130, inline.precincts[0][0].blocks[0].codewords.get(0).bytes().length,
                "two-byte PLT entry includes the three-byte inline header");

        byte[] ppt = marker(0xFF61, new byte[] { 0, 0, (byte) 255, (byte) 146, (byte) 0xB0, (byte) 128, (byte) 255, (byte) 146 });
        byte[] emptyBody = marker(0xFF58, new byte[] { 0, 0 });
        byte[] oneByteBody = marker(0xFF58, new byte[] { 0, 1 });
        PdfJpxPackets external = packets(4, EMPTY, part(0, 2, join(ppt, emptyBody), EMPTY),
                part(1, 2, oneByteBody, FIRST_BODY));
        Check.equal(0xA3, external.precincts[0][0].blocks[0].codewords.get(0).bytes()[0] & 255,
                "PPT length excludes packed header and EPH");
    }

    /** Checks that PLT entries agree with the actual packet boundaries and counts. / PLT 항목이 실제 패킷 경계와 패킷 수에 일치하는지 확인한다.
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    public void testMalformedPlt() throws IOException {
        byte[] data = { (byte) 0xE1, (byte) 0xA3, 0 };
        byte[] tooShort = marker(0xFF58, new byte[] { 0, 1, 1 });
        byte[] truncatedField = marker(0xFF58, new byte[] { 0, (byte) 0x80 });
        byte[] missingPacket = marker(0xFF58, new byte[] { 0, 2 });
        byte[] extraLength = marker(0xFF58, new byte[] { 0, 2, 1, 0 });
        reject("packet length disagrees with PLT", 0, EMPTY, part(0, 1, tooShort, data));
        reject("Truncated or oversized PDF JPEG 2000 PLT length", 0, EMPTY,
                part(0, 1, join(truncatedField, marker(0xFF58, new byte[] { 1, 2, 1 })), data));
        reject("Missing PDF JPEG 2000 PLT entry", 0, EMPTY, part(0, 1, missingPacket, data));
        reject("Extra PDF JPEG 2000 PLT packet lengths", 0, EMPTY, part(0, 1, extraLength, data));
        reject("Invalid or duplicate PDF JPEG 2000 PLT fragment", 0, EMPTY, part(0, 1, join(missingPacket, extraLength), data));
    }

    /** Rejects inconsistent packet markers, missing packet data and data outside a declared progression. / 불일치 패킷 마커, 패킷 데이터 누락 및 선언한 진행 범위를 벗어난 바이트를 거부한다.
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    public void testInvalidPacketMarkersAndBounds() throws IOException {
        reject("SOP flags, length or sequence", 6, EMPTY, part(0, 1, EMPTY, join(sop(1), FIRST, FIRST_BODY)));
        reject("SOP flags, length or sequence", 4, EMPTY, part(0, 1, EMPTY, join(sop(0), FIRST, FIRST_BODY)));
        reject("Missing PDF JPEG 2000 EPH", 4, EMPTY, part(0, 1, EMPTY, new byte[] { (byte) 0xE1, 0x20, 0x00 }));
        reject("Unexpected PDF JPEG 2000 EPH", 0, EMPTY, part(0, 1, EMPTY, join(FIRST, FIRST_BODY)));
        reject("Missing PDF JPEG 2000 tile packets", 4, EMPTY, part(0, 1, EMPTY, join(FIRST, FIRST_BODY)));
        byte[] later = marker(0xFF61, join(new byte[] { 0 }, FIRST, SECOND));
        reject("Missing PDF JPEG 2000 PPT packet headers", 4, EMPTY, part(0, 2, EMPTY, FIRST_BODY),
                part(1, 2, later, SECOND_BODY));
        byte[] poc = marker(0xFF5F, new byte[] { 0, 0, 0, 2, 1, 1, 0 });
        PdfJpxPackets tile = packets(4, poc, part(0, 1, EMPTY, join(FIRST, FIRST_BODY)));
        Check.equal(1, tile.precincts[0][0].blocks[0].passes, "a final explicit progression may be incomplete");
    }

    /** Checks the reported packet routing error. / 보고한 패킷 연결 오류를 확인한다.
     * @param expected expected diagnostic fragment / 기대 진단 일부
     * @param flags COD packet flags / COD 패킷 플래그
     * @param main supplemental main header markers / 주 머리부 추가 마커
     * @param parts encoded tile parts / 인코딩한 타일 부분
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    private static void reject(String expected, int flags, byte[] main, byte[]... parts) throws IOException {
        try {
            packets(flags, main, parts);
            Check.fail("Accepted invalid JPEG 2000 packet routing");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), expected, "invalid packet routing diagnostic");
        }
    }

    /** Reads encoded packet data in a one-pixel, two-layer JPEG 2000 fixture. / 한 화소·두 계층의 JPEG 2000 시험 자료에서 인코딩한 패킷 데이터를 읽는다.
     * @param flags COD packet flags / COD 패킷 플래그
     * @param main supplemental main header markers / 주 머리부 추가 마커
     * @param parts encoded tile parts / 인코딩한 타일 부분
     * @return populated tile packet state / 패킷을 읽어 채운 타일 상태
     * @throws IOException on building or reading the fixture / 시험 자료를 만들거나 읽지 못했을 때
     */
    private static PdfJpxPackets packets(int flags, byte[] main, byte[]... parts) throws IOException {
        byte[] siz = PdfJpxGeometryTest.sizStream(new int[] { 1, 1, 0, 0, 1, 1, 0, 0 }, new int[][] { { 7, 1, 1 } });
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.write(siz, 0, siz.length - 2);
        out.write(new byte[] { (byte) 255, 0x52, 0, 12, (byte) flags, 0, 0, 2, 0, 0, 0, 0, 0, 1,
            (byte) 255, 0x5C, 0, 4, 0x40, 0x40 });
        out.write(main);
        // 주 머리부가 끝나면 모든 타일 부분을 순서대로 덧붙인다.
        for (byte[] part : parts) {
            out.write(part);
        }
        out.writeShort(0xFFD9);
        PdfJpxCodestream stream = PdfJpxCodestream.read(PdfJpxContainer.read(bytes.toByteArray()));
        return PdfJpxPackets.readTile(stream, 0, PdfJpxPacketHeaders.main(stream));
    }

    /** Creates one encoded tile part. / 인코딩한 타일 부분을 하나 만든다.
     * @param index tile part index / 타일 부분 색인
     * @param count number of parts / 부분 수
     * @param markers supplemental markers / 추가 마커
     * @param data packet bytes / 패킷 바이트
     * @return encoded tile part / 인코딩한 타일 부분
     * @throws IOException if writing the fixture fails / 시험 자료를 쓰지 못했을 때
     */
    private static byte[] part(int index, int count, byte[] markers, byte[] data) throws IOException {
        return PdfJpxCodestreamTest.part(0, index, count, -1, markers, true, data);
    }

    /** Creates an SOP for a known tile-local sequence number. / 알려진 타일 패킷 순번의 SOP를 만든다.
     * @param sequence tile-local packet number / 타일 안의 패킷 번호
     * @return SOP with length and sequence / 길이와 순번이 포함된 SOP
     */
    private static byte[] sop(int sequence) {
        return new byte[] { (byte) 255, (byte) 145, 0, 4, (byte) (sequence >>> 8), (byte) sequence };
    }

    /** Adds a marker type and length to supplied field bytes. / 지정한 필드 바이트 앞에 마커 종류와 길이를 덧붙인다.
     * @param code two-byte marker code / 두 바이트 마커 코드
     * @param fields marker payload / 마커 본문
     * @return complete marker segment / 완성한 마커 세그먼트
     * @throws IOException if writing the fixture fails / 시험 자료를 쓰지 못했을 때
     */
    private static byte[] marker(int code, byte[] fields) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeShort(code);
        out.writeShort(fields.length + 2);
        out.write(fields);
        return bytes.toByteArray();
    }

    /** Joins packet fields in their stream order. / 패킷 필드를 스트림 순서대로 붙인다.
     * @param fragments encoded fields / 인코딩한 필드
     * @return joint byte sequence / 이어 붙인 바이트 모음
     * @throws IOException if writing the fixture fails / 시험 자료를 쓰지 못했을 때
     */
    private static byte[] join(byte[]... fragments) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // 마커와 머리부, 본문을 지정한 순서대로 결합한다.
        for (byte[] part : fragments) {
            out.write(part);
        }
        return out.toByteArray();
    }
}
