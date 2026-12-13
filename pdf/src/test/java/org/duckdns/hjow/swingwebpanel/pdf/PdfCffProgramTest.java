package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises CFF1 byte regions, dictionary values and CID subfonts. / CFF1 바이트 구간·사전 값·CID 하위 글꼴을 시험한다. */
public final class PdfCffProgramTest {
    /** Creates CFF program tests. / CFF 프로그램 시험을 만든다. */
    public PdfCffProgramTest() {
    }

    /** Reads empty INDEX members and signed, real and escaped DICT operands. / 빈 INDEX 멤버와 부호 있는 정수·실수·확장 DICT 피연산자를 읽는다.
     * @throws IOException if the fixture is malformed / 시험 자료가 잘못되었을 때
     */
    public void testIndexOffsetsAndDictionaryNumbers() throws IOException {
        PdfCffIndex index = new PdfCffIndex(PdfSfnt.Table.wrap(
                new byte[] { 0, 2, 2, 0, 1, 0, 3, 0, 3, 65, 66 }, 0), 0);
        Check.equal(2, index.count(), "CFF INDEX count");
        Check.equal("AB", index.item(0).name(), "offsets are based at the byte before data");
        Check.equal(0, index.item(1).length, "empty object is distinct from missing object");
        Check.equal(11, index.end, "final sentinel leads to the next INDEX");
        PdfCffDict dict = new PdfCffDict(PdfSfnt.Table.wrap(new byte[] { 30, (byte) 0xA0, 1, (byte) 0xFF, 20,
            (byte) 251, 0, 21, 29, (byte) 0xFF, (byte) 0xFF, 0x20, 0, 12, 19 }, 0));
        closeTo(.001, dict.number(20, 0), "real dictionary operand");
        Check.equal(-108, dict.integer(21, 0), "two-byte negative operand");
        Check.equal(-57344, dict.integer(PdfCffDict.ESCAPE | 19, 0), "escaped operation and signed long operand");
    }

    /** Loads name-keyed and CID-keyed CFF fonts with distinct subfont transforms. / 하위 글꼴 변환이 다른 이름 키 및 CID 키 CFF 글꼴을 읽는다.
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    public void testFontSetPrivateDictAndBothFdSelectFormats() throws IOException {
        PdfCffProgram name = new PdfCffProgram(PdfSfnt.Table.wrap(fixture(false, false, false), 0), "SubsetAlias");
        Check.equal("Fixture", name.name, "selected single Name INDEX entry");
        Check.isTrue(!name.cidKeyed, "ordinary Type 2 font uses name keys");
        Check.equal(3, name.glyphs.count(), "all glyph charstrings are indexed");
        Check.equal(14, name.glyphs.item(0).u8(0), "first charstring is available");
        Check.equal(11, name.global.item(0).u8(0), "global subroutine data");
        Check.equal(11, name.data(0).local.item(0).u8(0), "relative Private Subrs data");
        closeTo(600, name.data(1).defaultWidth, "private default width");
        closeTo(500, name.data(0).nominalWidth, "private nominal width");
        closeTo(.001, name.data(0).matrix.getScaleX(), "default glyph matrix");
        // 두 FDSelect 형식에서 같은 글리프가 같은 하위 글꼴 사전을 선택해야 한다.
        for (int format = 0; format < 2; format++) {
            PdfCffProgram cid = new PdfCffProgram(PdfSfnt.Table.wrap(fixture(true, format == 1, false), 0), "Fixture");
            Check.isTrue(cid.cidKeyed, "ROS identifies a CID-keyed font");
            closeTo(.001, cid.data(0).matrix.getScaleX(), "first Font DICT inherits top matrix");
            closeTo(.002, cid.data(1).matrix.getScaleX(), "second Font DICT x transform is concatenated");
            closeTo(.003, cid.data(2).matrix.getScaleY(), "second Font DICT y transform is concatenated");
        }
    }

    /** Rejects invalid INDEX boundaries and CID range sentinels. / 잘못된 INDEX 경계와 CID 범위 끝을 거부한다.
     * @throws IOException on unexpected fixture errors / 예상하지 않은 시험 자료 오류 시
     */
    public void testInvalidIndexAndSelect() throws IOException {
        try {
            new PdfCffIndex(PdfSfnt.Table.wrap(new byte[] { 0, 1, 1, 1, 9, 0 }, 0), 0);
            Check.fail("accepted a CFF INDEX offset outside its bytes");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "offset exceeds", "INDEX range diagnostic");
        }
        try {
            new PdfCffProgram(PdfSfnt.Table.wrap(fixture(true, true, true), 0), null);
            Check.fail("accepted a short CFF FDSelect sentinel");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "sentinel", "FDSelect sentinel diagnostic");
        }
    }

    /** Builds a complete three-glyph font program with a shared Private DICT. / 공유 Private DICT를 쓰는 글리프 세 개의 완전한 글꼴 프로그램을 만든다.
     * @param cid whether to add two CID subfonts / CID 하위 글꼴 두 개 추가 여부
     * @param ranges whether to use FDSelect format 3 / FDSelect 형식 3 사용 여부
     * @param shortSentinel whether to deliberately omit the last GID from FDSelect / FDSelect에서 마지막 GID를 의도적으로 제외할지 여부
     * @return encoded CFF FontSet / 부호화한 CFF FontSet
     * @throws IOException on fixture construction errors / 시험 자료 구성 오류 시
     */
    static byte[] fixture(boolean cid, boolean ranges, boolean shortSentinel) throws IOException {
        return fixture(cid, ranges, shortSentinel, new byte[][] { { 14 }, { 14 }, { 14 } });
    }

    /** Builds a CFF1 fixture with three supplied charstrings. / 공급한 charstring 세 개로 CFF1 시험 자료를 만든다.
     * @param cid whether to add two CID subfonts / CID 하위 글꼴 두 개 추가 여부
     * @param ranges whether to use FDSelect format 3 / FDSelect 형식 3 사용 여부
     * @param shortSentinel whether to deliberately omit the last GID from FDSelect / FDSelect에서 마지막 GID를 의도적으로 제외할지 여부
     * @param glyphs three complete charstrings / 완전한 charstring 세 개
     * @return encoded CFF FontSet / 부호화한 CFF FontSet
     * @throws IOException on fixture construction errors / 시험 자료 구성 오류 시
     */
    static byte[] fixture(boolean cid, boolean ranges, boolean shortSentinel, byte[][] glyphs) throws IOException {
        byte[] names = index(PdfPageContentTest.ascii("Fixture"));
        byte[] strings = index();
        byte[] global = index(new byte[] { 11 });
        byte[] chars = index(glyphs);
        byte[] privateDict = privateDict();
        byte[] local = index(new byte[] { 11 });
        byte[] charset = { 0, 1, (byte) 144, 2, 88 };
        byte[] selector = ranges ? new byte[] { 3, 0, 2, 0, 0, 0, 0, 1, 1, 0, (byte) (shortSentinel ? 2 : 3) }
                : new byte[] { 0, 0, 1, 1 };
        int charAt = 4 + names.length + index(top(cid, 0, privateDict.length, 0, 0, 0, 0)).length + strings.length + global.length;
        int privateAt = charAt + chars.length;
        int charsetAt = privateAt + privateDict.length + local.length;
        byte[] fd = index(subfont(privateDict.length, privateAt, false), subfont(privateDict.length, privateAt, true));
        int fdAt = charsetAt + charset.length;
        int selectorAt = fdAt + fd.length;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(new byte[] { 1, 0, 4, 1 });
        output.write(names);
        output.write(index(top(cid, charAt, privateDict.length, privateAt, charsetAt, fdAt, selectorAt)));
        output.write(strings);
        output.write(global);
        output.write(chars);
        output.write(privateDict);
        output.write(local);
        if (cid) {
            output.write(charset);
            output.write(fd);
            output.write(selector);
        }
        return output.toByteArray();
    }

    /** Encodes INDEX offsets in the smallest width required by the fixtures. / 시험 자료에 필요한 최소 너비로 INDEX 오프셋을 부호화한다.
     * @param data ordered object contents / 순서대로인 객체 내용
     * @return CFF1 INDEX fixture / CFF1 INDEX 시험 자료
     * @throws IOException on output failure / 출력 실패 시
     */
    static byte[] index(byte[]... data) throws IOException {
        ByteArrayOutputStream target = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(target);
        output.writeShort(data.length);
        if (data.length != 0) {
            int total = 1;
            // 시험 데이터 길이를 합쳐 필요한 위치 바이트 수를 정한다.
            for (byte[] member : data) {
                total += member.length;
            }
            boolean words = total > 255;
            output.writeByte(words ? 2 : 1);
            int cursor = 1;
            offset(output, words, cursor);
            // 각 테스트 항목 다음의 상대 바이트 위치를 기록한다.
            for (byte[] member : data) {
                cursor += member.length;
                offset(output, words, cursor);
            }
            // 완료한 위치 배열 뒤에 객체 본문을 순서대로 기록한다.
            for (byte[] member : data) {
                output.write(member);
            }
        }
        return target.toByteArray();
    }

    /** Writes one CFF INDEX fixture offset. / CFF INDEX 시험 자료 오프셋 하나를 기록한다.
     * @param output fixture byte stream / 시험 자료 바이트 스트림
     * @param words whether the offsets occupy two bytes / 오프셋이 두 바이트인지 여부
     * @param value relative byte position / 상대 바이트 위치
     * @throws IOException on output failure / 출력 실패 시
     */
    private static void offset(DataOutputStream output, boolean words, int value) throws IOException {
        if (words) {
            output.writeShort(value);
        } else {
            output.writeByte(value);
        }
    }

    /** Encodes top dictionary pointers in fixed-length integer forms. / 상위 사전 포인터를 고정 길이 정수 형식으로 부호화한다.
     * @param cid whether to include CID operators / CID 연산자 포함 여부
     * @param chars character INDEX location / 문자 INDEX 위치
     * @param privateSize Private DICT length / Private DICT 길이
     * @param privateAt Private DICT location / Private DICT 위치
     * @param charset CID charset location / CID charset 위치
     * @param fd Font DICT INDEX location / Font DICT INDEX 위치
     * @param select FDSelect location / FDSelect 위치
     * @return encoded Top DICT / 부호화한 Top DICT
     * @throws IOException on output failure / 출력 실패 시
     */
    private static byte[] top(boolean cid, int chars, int privateSize, int privateAt, int charset, int fd, int select) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        if (cid) {
            output.write(new byte[] { (byte) 140, (byte) 141, (byte) 139, 12, 30 });
            output.write(new byte[] { 30, (byte) 0xA0, 1, (byte) 0xFF, (byte) 139, (byte) 139, 30, (byte) 0xA0, 1,
                (byte) 0xFF, (byte) 139, (byte) 139, 12, 7 });
            integer(output, charset);
            output.writeByte(15);
            integer(output, fd);
            output.write(new byte[] { 12, 36 });
            integer(output, select);
            output.write(new byte[] { 12, 37 });
        } else {
            output.write(subfont(privateSize, privateAt, false));
        }
        integer(output, chars);
        output.writeByte(17);
        return buffer.toByteArray();
    }

    /** Encodes one local font dictionary with a shared private pointer. / 공유 비공개 포인터로 지역 글꼴 사전 하나를 부호화한다.
     * @param size Private DICT length / Private DICT 길이
     * @param position Private DICT position / Private DICT 위치
     * @param matrix whether to add a subfont matrix / 하위 글꼴 행렬 추가 여부
     * @return encoded Font DICT / 부호화한 Font DICT
     * @throws IOException on output failure / 출력 실패 시
     */
    private static byte[] subfont(int size, int position, boolean matrix) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        if (matrix) {
            output.write(new byte[] { (byte) 141, (byte) 139, (byte) 139, (byte) 142, (byte) 139, (byte) 139, 12, 7 });
        }
        integer(output, size);
        integer(output, position);
        output.writeByte(18);
        return buffer.toByteArray();
    }

    /** Encodes the private widths and its relative subroutine pointer. / 비공개 폭과 상대 서브루틴 포인터를 부호화한다.
     * @return encoded Private DICT / 부호화한 Private DICT
     * @throws IOException on output failure / 출력 실패 시
     */
    static byte[] privateDict() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        integer(output, 600);
        output.writeByte(20);
        integer(output, 500);
        output.writeByte(21);
        integer(output, buffer.size() + 6);
        output.writeByte(19);
        return buffer.toByteArray();
    }

    /** Writes a fixed five-byte signed integer DICT operand. / 고정 다섯 바이트 부호 있는 정수 DICT 피연산자를 쓴다.
     * @param output destination bytes / 대상 바이트
     * @param value integer operand / 정수 피연산자
     * @throws IOException on output failure / 출력 실패 시
     */
    static void integer(DataOutputStream output, int value) throws IOException {
        output.writeByte(29);
        output.writeInt(value);
    }

    /** Compares expected and measured real values. / 기대 실수와 측정 실수 값을 비교한다.
     * @param expected known value / 알려진 값
     * @param measured parsed value / 해석한 값
     * @param message check label / 검사 설명
     */
    private static void closeTo(double expected, double measured, String message) {
        Check.isTrue(Math.abs(expected - measured) < 1E-10, message + " expected " + expected + " got " + measured);
    }
}
