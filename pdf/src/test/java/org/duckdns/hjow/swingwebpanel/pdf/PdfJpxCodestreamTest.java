package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 header and tile-part framing. / JPEG 2000 머리부와 타일 부분의 경계를 검사한다. */
public final class PdfJpxCodestreamTest {
    /** Main and tile quantization and coding setup, with progressing order supplied separately. / 순서 옵션을 따로 주는 주·타일 머리부의 양자화와 부호화 설정. */
    private static final byte[] DEFAULTS = { (byte) 255, 0x52, 0, 12, 0, 0, 0, 1, 0, 0, 2, 2, 0, 1,
        (byte) 255, 0x5C, 0, 4, 0x40, 0x40 };
    /** Empty payload. / 빈 본문. */
    private static final byte[] EMPTY = new byte[0];
    /** Marker-only EOC. / 길이 필드가 없는 EOC. */
    private static final byte[] EOC = { (byte) 255, (byte) 217 };

    /** Creates the codestream tests. / 코드스트림 시험을 만든다. */
    public PdfJpxCodestreamTest() {
    }

    /** Keeps tile parts ordered per tile, and preserves packet bytes and auxiliary fields. / 머리부의 추가 필드와 패킷 바이트를 보존하고 타일별로 부분을 정렬한다.
     * @throws IOException when fixture construction or reading fails / 시험 문서를 만들거나 읽지 못했을 때
     */
    public void testInterleavedPartsAndPacketBounds() throws IOException {
        byte[] tileOptions = DEFAULTS.clone();
        tileOptions[5] = 4;
        byte[] commentAndPpt = { (byte) 255, 0x64, 0, 6, 0, 0, (byte) 255, (byte) 147,
            (byte) 255, 0x61, 0, 4, 0, 0x22 };
        byte[] tlm = { (byte) 255, 0x30, (byte) 255, (byte) 255, 0x55, 0, 4, 0, 0x33 };
        PdfJpxCodestream result = read(2, tlm,
                part(0, 0, 2, -1, tileOptions, true, new byte[] { 0x23 }),
                part(1, 0, 1, -1, EMPTY, true, new byte[] { 0x44, 0x55 }),
                part(0, 1, 0, 0, commentAndPpt, true, new byte[] { (byte) 255, (byte) 145, 0, 4, (byte) 255, (byte) 217, 0x66 }),
                EOC);
        Check.equal(2, result.tiles.length, "two tiles from SIZ");
        Check.equal(2, result.tiles[0].parts.size(), "first tile interleaves its two parts with the second tile");
        Check.equal(1, result.tiles[1].parts.get(0).sequence, "second tile has the second part in overall order");
        Check.equal(2, result.tiles[0].parts.get(1).sequence, "last part has overall index two");
        Check.equal(4, result.tiles[0].options.coding.progression, "tile-specific COD effective for first tile");
        Check.equal(0, result.tiles[1].options.coding.progression, "main COD applies to second tile");
        Check.equal(0xFF55, result.mainSegments.get(0).code, "TLM kept and parameterless marker skipped");
        Check.equal(0x33, result.mainSegments.get(0).fields.copy().u16(), "main header fragment remains bounded");
        Check.equal(0x23, result.tiles[0].parts.get(0).packets.copy().u8(), "first part packet begins after SOD");
        PdfJpxCodestream.Part last = result.tiles[0].parts.get(1);
        Check.equal(0xFF61, last.segments.get(0).code, "PPT kept in the last part");
        Check.equal(0x22, last.segments.get(0).fields.copy().u16(), "PPT contents exclude their marker and length");
        Check.equal(7, last.packets.remaining(), "EOC is outside the unspecified final part length");
        Check.equal(0xFF91, last.packets.copy().u16(), "SOP stays in packet data");
    }

    /** Checks missing, repeated and inconsistent tile parts and terminal markers. / 누락·중복·불일치 타일 부분 및 종료 마커를 검사한다.
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    public void testInvalidPartBoundsOrSequence() throws IOException {
        byte[] first = part(0, 0, 2, -1, EMPTY, true, EMPTY);
        reject("Missing PDF JPEG 2000 tile parts", 2, EMPTY, first, EOC);
        reject("tile part sequence", 1, EMPTY, first, first, EOC);
        reject("tile part sequence", 1, EMPTY, first, part(0, 1, 3, -1, EMPTY, true, EMPTY), EOC);
        reject("tile or tile part index", 1, EMPTY, part(1, 0, 1, -1, EMPTY, true, EMPTY), EOC);
        reject("tile part length", 1, EMPTY, part(0, 0, 1, 13, EMPTY, true, EMPTY), EOC);
        reject("tile part length", 1, EMPTY, part(0, 0, 1, 65536, EMPTY, true, EMPTY), EOC);
        reject("Truncated PDF JPEG 2000", 1, EMPTY, part(0, 0, 1, 14, EMPTY, false, new byte[] { (byte) 255, 0x64 }), EOC);
        reject("zero length tile part must be last", 1, EMPTY,
                part(0, 0, 0, 0, EMPTY, true, EMPTY), part(0, 1, 0, -1, EMPTY, true, EMPTY), EOC);
        reject("EOC after unbounded tile part", 1, EMPTY,
                part(0, 0, 1, 0, EMPTY, true, new byte[] { 0, 0 }));
        reject("data after PDF JPEG 2000 EOC", 1, EMPTY,
                part(0, 0, 1, -1, EMPTY, true, EMPTY), EOC, new byte[] { 0 });
        reject("parameter in later tile part", 1, EMPTY, first, part(0, 1, 2, -1, DEFAULTS, true, EMPTY), EOC);
        reject("Tile PDF JPEG 2000 marker in main header", 1, new byte[] { (byte) 255, 0x61, 0, 3, 0 },
                part(0, 0, 1, -1, EMPTY, true, EMPTY), EOC);
        reject("Mixed PDF JPEG 2000 PPM and PPT markers", 1, new byte[] { (byte) 255, 0x60, 0, 3, 0 },
                part(0, 0, 1, -1, new byte[] { (byte) 255, 0x61, 0, 3, 0 }, true, EMPTY), EOC);
    }

    /** Creates a complete framed codestream for the requested tile count and tail. / 지정한 타일 수와 뒷부분을 담은 경계 시험용 코드스트림을 만든다.
     * @param tiles tile count in the horizontal direction / 가로 방향 타일 수
     * @param main optional additional header content / 선택 주 머리부 추가 내용
     * @param tail parts and explicit end marker / 타일 부분과 명시적인 종료 마커
     * @return parsed codestream / 해석한 코드스트림
     * @throws IOException when reading or creating bytes fails / 바이트를 읽거나 만들지 못했을 때
     */
    private static PdfJpxCodestream read(int tiles, byte[] main, byte[]... tail) throws IOException {
        byte[] siz = PdfJpxGeometryTest.sizStream(new int[] { 8 * tiles, 8, 0, 0, 8, 8, 0, 0 }, new int[][] { { 7, 1, 1 } });
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(siz, 0, siz.length - 2);
        bytes.write(DEFAULTS);
        bytes.write(main);
        // 시험하려는 순서대로 타일 부분과 종료 마커를 덧붙인다.
        for (byte[] entry : tail) {
            bytes.write(entry);
        }
        return PdfJpxCodestream.read(PdfJpxContainer.read(bytes.toByteArray()));
    }

    /** Creates a tile part with exact length unless a test supplies its own length. / 시험에서 다른 길이를 주지 않으면 정확한 길이의 타일 부분을 만든다.
     * @param tile tile number / 타일 번호
     * @param index part number / 부분 번호
     * @param declared declared part count / 선언한 부분 수
     * @param length length override, negative for exact size / 재정의 길이, 음수면 정확한 길이
     * @param header extra header segments / 추가 머리부 세그먼트
     * @param sod whether to include SOD / SOD를 포함할지 여부
     * @param packets sample packet data / 표본 패킷 데이터
     * @return encoded tile part / 인코딩한 타일 부분
     * @throws IOException when writing bytes fails / 바이트를 쓰지 못했을 때
     */
    private static byte[] part(int tile, int index, int declared, int length, byte[] header, boolean sod, byte[] packets)
            throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeShort(0xFF90);
        out.writeShort(10);
        out.writeShort(tile);
        out.writeInt(length < 0 ? 12 + header.length + (sod ? 2 : 0) + packets.length : length);
        out.writeByte(index);
        out.writeByte(declared);
        out.write(header);
        if (sod) {
            out.writeShort(0xFF93);
        }
        out.write(packets);
        return bytes.toByteArray();
    }

    /** Asserts the parser rejects a malformed codestream. / 잘못된 코드스트림을 해석기가 거부하는지 확인한다.
     * @param message expected diagnostic fragment / 기대 진단 일부
     * @param tiles horizontal tile count / 가로 타일 수
     * @param main optional additional header content / 선택 주 머리부 추가 내용
     * @param tail parts and explicit end marker / 타일 부분과 명시적인 종료 마커
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    private static void reject(String message, int tiles, byte[] main, byte[]... tail) throws IOException {
        try {
            read(tiles, main, tail);
            Check.fail("Accepted invalid JPEG 2000 codestream");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, error.getKind(), "codestream failure kind");
            Check.contains(error.getMessage(), message, "codestream failure diagnostic");
        }
    }
}
