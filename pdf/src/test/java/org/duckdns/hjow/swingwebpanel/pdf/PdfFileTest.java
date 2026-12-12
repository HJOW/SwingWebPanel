package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises conventional xref tables, incremental updates and lazy indirect streams. / 기존 교차 참조 표, 증분 갱신, 지연 읽기 스트림을 검증한다. */
public final class PdfFileTest {

    /** Creates the file structure regression suite. / 파일 구조 회귀 시험 모음을 만든다. */
    public PdfFileTest() {
    }

    /** Checks xref offsets and binary stream data on both input paths. / 두 입력 경로에서 교차 참조 오프셋과 바이너리 스트림 데이터를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testConventionalTableAndIndirectLength() throws Exception {
        byte[] stream = { 0, (byte) 0xFF, '\n', 'e', 'n', 'd', 's', 't', 'r', 'e', 'a', 'm', '\r', 'Z' };
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Metadata 2 0 R >>");
        int content = fixture.position();
        fixture.append("2 0 obj\r\n<< /Length 3 0 R >>\r\nstream\r\n");
        fixture.append(stream);
        fixture.append("\r\nendstream\r\nendobj\r\n");
        int length = fixture.object(3, 0, String.valueOf(stream.length));
        int zero = fixture.object(4, 0, "<< /Length 0 >>\nstream\nendstream");
        table(fixture, new int[] { root, content, length, zero }, "");
        byte[] data = fixture.data();
        PdfFile inMemory = PdfFile.open(data);
        try {
            verifyStreams(inMemory, stream);
        } finally {
            inMemory.close();
        }

        File path = File.createTempFile("swingwebpanel-pdf-xref-", ".pdf");
        try {
            FileOutputStream out = new FileOutputStream(path);
            try {
                out.write(data);
            } finally {
                out.close();
            }
            PdfFile onDisk = PdfFile.open(path);
            try {
                verifyStreams(onDisk, stream);
            } finally {
                onDisk.close();
            }
        } finally {
            Check.isTrue(path.delete(), "PDF file handle was released");
        }
    }

    /** Checks catalog and stream data on one open PDF. / 열린 PDF에서 카탈로그와 스트림 데이터를 확인한다.
     * @param file loaded file / 불러온 파일
     * @param stream expected binary contents / 기대한 바이너리 내용
     * @throws IOException on parse failure / 해석 실패 시
     */
    private static void verifyStreams(PdfFile file, byte[] stream) throws IOException {
        Check.equal("1.7", file.version(), "header version");
        PdfObject root = file.resolve(file.trailer("Root"));
        Check.equal("Catalog", root.entries().get("Type").name(), "root located by xref");
        PdfFile.Indirect metadata = file.object(root.entries().get("Metadata").reference());
        Check.equal(stream.length, metadata.streamLength, "indirect Length");
        Check.isTrue(Arrays.equals(stream, file.encodedStream(metadata)), "stream markers in data preserved");
        Check.equal(0, file.encodedStream(file.object(new PdfObject.Reference(4, 0))).length, "empty stream");
    }

    /** Confirms that new generations and explicit frees shadow older sections. / 새 세대와 해제 표시가 이전 교차 참조를 덮는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRevisionOrderAndDeletedEntries() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog >>");
        int replaced = fixture.object(2, 0, "(old)");
        int removed = fixture.object(3, 0, "(removed)");
        int firstXref = table(fixture, new int[] { root, replaced, removed }, " /ID [<0102> <0304>]");
        int updated = fixture.object(2, 1, "(new)");
        int lastXref = fixture.position();
        fixture.append("xref\r2 2\r");
        fixture.row(updated, 1, 'n');
        fixture.row(0, 1, 'f');
        fixture.append("trailer\r<< /Size 4 /Prev " + firstXref + " >>\r");
        fixture.footer(lastXref);
        fixture.append("\n");
        PdfFile file = PdfFile.open(fixture.data());
        try {
            Check.equal("Catalog", file.resolve(file.trailer("Root")).entries().get("Type").name(), "older Root inherited");
            Check.equal(4, file.trailer("Size").integerValue(), "latest Size");
            Check.equal(2, file.trailer("ID").items().size(), "older file identifier inherited");
            PdfFile.Indirect latest = file.object(new PdfObject.Reference(2, 1));
            Check.equal("new", new String(latest.value.stringBytes(), "US-ASCII"), "new generation located");
            Check.isNull(file.object(new PdfObject.Reference(2, 0)), "old generation unavailable");
            Check.isNull(file.object(new PdfObject.Reference(3, 0)), "deletion hides older in-use object");
        } finally {
            file.close();
        }
    }

    /** Checks malformed table chains and duplicate slot declarations. / 잘못된 표 연쇄와 객체 슬롯 중복을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRejectsCyclicAndMalformedXref() throws Exception {
        PdfFixture cyclic = new PdfFixture();
        int root = cyclic.object(1, 0, "<< /Type /Catalog >>");
        int section = cyclic.position();
        table(cyclic, new int[] { root }, " /Prev " + section);
        rejectFile(cyclic, "cyclic");

        PdfFixture duplicate = new PdfFixture();
        root = duplicate.object(1, 0, "<< /Type /Catalog >>");
        int offset = duplicate.position();
        duplicate.append("xref\n1 1\n");
        duplicate.row(root, 0, 'n');
        duplicate.append("1 1\n");
        duplicate.row(root, 0, 'n');
        duplicate.append("trailer\n<< /Root 1 0 R /Size 2 >>\n");
        duplicate.footer(offset);
        rejectFile(duplicate, "Duplicate");

        PdfFixture truncated = new PdfFixture();
        truncated.append("startxref\n9\n");
        rejectFile(truncated, "Missing PDF startxref");
    }

    /** Rejects bad object headers, bad stream boundaries and cyclic Length references. / 객체 헤더·스트림 구간 오류와 순환하는 Length 참조를 거부한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRejectsUnresolvableIndirectObjects() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int wrongHeader = fixture.object(7, 0, "<< >>");
        int wrongLength = fixture.object(2, 0, "<< /Length 1 >>\nstream\nABC\nendstream");
        int loop = fixture.object(3, 0, "<< /Length 4 0 R >>\nstream\nABC\nendstream");
        int length = fixture.object(4, 0, "3 0 R");
        table(fixture, new int[] { wrongHeader, wrongLength, loop, length }, "");
        PdfFile file = PdfFile.open(fixture.data());
        try {
            rejectObject(file, 1, "does not match");
            rejectObject(file, 2, "endstream");
            rejectObject(file, 3, "Cyclic");
        } finally {
            file.close();
        }
    }

    /** Adds a compact full xref table with the first object as Root. / 첫 객체를 Root로 지정하는 간결한 전체 교차 참조 표를 추가한다.
     * @param fixture destination document / 대상 시험 문서
     * @param offsets in-use object offsets, from object 1 / 1번부터 사용 중인 객체 오프셋
     * @param extra optional trailer entries / 선택 트레일러 항목
     * @return table offset / 표 오프셋
     */
    private static int table(PdfFixture fixture, int[] offsets, String extra) {
        int position = fixture.position();
        int size = offsets.length + 1;
        fixture.append("xref\n0 " + size + "\n");
        fixture.row(0, 65535, 'f');
        // 사용 중인 각 객체에 대해 표의 행을 한 개씩 쓴다.
        for (int offset : offsets) {
            fixture.row(offset, 0, 'n');
        }
        fixture.append("trailer\n<< /Size " + size + " /Root 1 0 R" + extra + " >>\n");
        fixture.footer(position);
        return position;
    }

    /** Asserts the file cannot be opened with its invalid index. / 인덱스가 잘못된 파일을 열 수 없는지 확인한다.
     * @param fixture malformed file / 잘못된 파일
     * @param diagnostic fragment of the error / 기대하는 오류 메시지 일부
     * @throws IOException on unexpected I/O failure / 예상 밖의 입출력 실패 시
     */
    private static void rejectFile(PdfFixture fixture, String diagnostic) throws IOException {
        try {
            PdfFile file = PdfFile.open(fixture.data());
            file.close();
            Check.fail("accepts index: " + diagnostic);
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "index failure category");
            Check.contains(e.getMessage(), diagnostic, "index failure diagnostic");
        }
    }

    /** Asserts a specific object cannot be loaded through the index. / 지정한 객체를 인덱스에서 읽을 수 없는지 확인한다.
     * @param file open PDF / 열린 PDF
     * @param number object number / 객체 번호
     * @param diagnostic fragment of the error / 기대하는 오류 메시지 일부
     * @throws IOException on unexpected I/O failure / 예상 밖의 입출력 실패 시
     */
    private static void rejectObject(PdfFile file, int number, String diagnostic) throws IOException {
        try {
            file.object(new PdfObject.Reference(number, 0));
            Check.fail("accepts indirect object: " + diagnostic);
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "object failure category");
            Check.contains(e.getMessage(), diagnostic, "object failure diagnostic");
        }
    }
}
