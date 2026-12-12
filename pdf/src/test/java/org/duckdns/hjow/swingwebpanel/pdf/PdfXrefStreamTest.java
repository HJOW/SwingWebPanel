package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies xref streams, compressed objects and mixed table revisions. / 교차 참조 스트림, 압축 객체, 혼합 형식 개정을 검증한다. */
public final class PdfXrefStreamTest {

    /** Creates the cross-reference stream test suite. / 교차 참조 스트림 시험 모음을 만든다. */
    public PdfXrefStreamTest() {
    }

    /** Reads compressed catalog and page objects from a Flate xref file. / Flate 교차 참조 파일에서 압축 카탈로그와 쪽 객체를 읽는다.
     * @throws Exception on failure / 실패 시
     */
    public void testCompressedCrossReferenceAndObjects() throws Exception {
        PdfFile file = PdfFile.open(compressed(0, false));
        try {
            PdfObject catalog = file.resolve(file.trailer("Root"));
            Check.equal("Catalog", catalog.entries().get("Type").name(), "compressed Root");
            PdfObject pages = file.resolve(catalog.entries().get("Pages"));
            Check.equal("Pages", pages.entries().get("Type").name(), "second object in shared stream");
            Check.equal(0, pages.entries().get("Count").integerValue(), "page count");
            Check.isNull(file.object(new PdfObject.Reference(2, 1)), "compressed objects have generation zero");
        } finally {
            file.close();
        }
    }

    /** Confirms that stream records override the matching table and later revisions supersede both. / 스트림 항목이 같은 개정의 표를 덮고 다음 개정이 둘을 덮는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testHybridEntryPrecedenceAndNewerTable() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int container = objectStream(fixture);
        ByteArrayOutputStream rows = new ByteArrayOutputStream();
        row(rows, 2, 3, 0);
        row(rows, 2, 3, 1);
        int stream = fixture.streamObject(4, "/Type /XRef /Size 5 /Index [1 2] /W [1 4 2] /Filter /FlateDecode",
                PdfFiltersTest.deflate(rows.toByteArray()));
        int table = fixture.position();
        fixture.append("xref\n0 5\n");
        fixture.row(0, 65535, 'f');
        fixture.row(0, 0, 'f');
        fixture.row(0, 0, 'f');
        fixture.row(container, 0, 'n');
        fixture.row(stream, 0, 'n');
        fixture.append("trailer\n<< /Size 5 /Root 1 0 R /XRefStm " + stream + " >>\n");
        fixture.footer(table);

        PdfFile before = PdfFile.open(fixture.data());
        try {
            PdfObject root = before.resolve(before.trailer("Root"));
            Check.equal("Catalog", root.entries().get("Type").name(), "companion entry overrides free slot");
            Check.equal("Pages", before.resolve(root.entries().get("Pages")).entries().get("Type").name(), "companion page tree");
        } finally {
            before.close();
        }

        int replacement = fixture.object(2, 0, "<< /Type /Pages /Count 9 >>");
        int revision = fixture.position();
        fixture.append("xref\n2 1\n");
        fixture.row(replacement, 0, 'n');
        fixture.append("trailer\n<< /Size 5 /Root 1 0 R /Prev " + table + " >>\n");
        fixture.footer(revision);
        PdfFile after = PdfFile.open(fixture.data());
        try {
            PdfObject root = after.resolve(after.trailer("Root"));
            Check.equal("Catalog", root.entries().get("Type").name(), "old hybrid Root retained");
            Check.equal(9, after.resolve(root.entries().get("Pages")).entries().get("Count").integerValue(), "new table outranks old stream");
        } finally {
            after.close();
        }
    }

    /** Reads omitted type and generation columns across disjoint index ranges. / 떨어진 인덱스 범위에 대해 생략한 종류·세대 열을 읽는다.
     * @throws Exception on failure / 실패 시
     */
    public void testSparseIndexAndZeroWidthDefaults() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog >>");
        int xref = fixture.position();
        ByteArrayOutputStream rows = new ByteArrayOutputStream();
        integer(rows, root, 4);
        integer(rows, xref, 4);
        fixture.streamObject(9, "/Type /XRef /Size 10 /Root 1 0 R /Index [1 1 9 1] /W [0 4 0]", rows.toByteArray());
        fixture.footer(xref);
        PdfFile file = PdfFile.open(fixture.data());
        try {
            Check.equal("Catalog", file.resolve(file.trailer("Root")).entries().get("Type").name(), "default type and generation");
            Check.isNull(file.object(new PdfObject.Reference(2, 0)), "gap in Index is undefined");
        } finally {
            file.close();
        }
    }

    /** Applies PNG Up prediction to cross-reference rows before indexing the document. / 교차 참조 표를 해석하기 전에 행에 적용된 PNG Up 예측을 되돌린다.
     * @throws Exception on failure / 실패 시
     */
    public void testPredictedCrossReferenceRows() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog >>");
        int xref = fixture.position();
        ByteArrayOutputStream table = new ByteArrayOutputStream();
        row(table, 0, 0, 65535);
        row(table, 1, root, 0);
        row(table, 1, xref, 0);
        byte[] raw = table.toByteArray();
        byte[] predicted = new byte[24];
        // 길이가 7바이트인 표의 각 행을 Up 태그와 이전 행에 대한 차이로 저장한다.
        for (int i = 0; i < 3; i++) {
            predicted[i * 8] = 2;
            // 첫 행의 앞 행에는 0을 사용한다.
            for (int j = 0; j < 7; j++) {
                int at = i * 7 + j;
                predicted[i * 8 + j + 1] = (byte) (raw[at] - (i == 0 ? 0 : raw[at - 7]));
            }
        }
        fixture.streamObject(2, "/Type /XRef /Size 3 /Root 1 0 R /W [1 4 2] /Filter /FlateDecode"
                + " /DecodeParms << /Predictor 12 /Columns 7 >>", PdfFiltersTest.deflate(predicted));
        fixture.footer(xref);
        PdfFile file = PdfFile.open(fixture.data());
        try {
            Check.equal("Catalog", file.resolve(file.trailer("Root")).entries().get("Type").name(), "predicted xref locates Root");
        } finally {
            file.close();
        }
    }

    /** Rejects bad compressed indexes and short cross-reference stream data. / 잘못된 압축 인덱스와 짧은 교차 참조 스트림 데이터를 거부한다.
     * @throws Exception on failure / 실패 시
     */
    public void testInvalidCompressedEntryAndShortRows() throws Exception {
        PdfFile file = PdfFile.open(compressed(1, false));
        try {
            file.resolve(file.trailer("Root"));
            Check.fail("accepted compressed object index for a different object number");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "object stream index", "invalid compressed index diagnostic");
        } finally {
            file.close();
        }
        byte[] damaged = compressed(0, true);
        PdfInput input = new PdfInput(damaged);
        try {
            PdfXref.load(input, PdfFile.startXref(input));
            Check.fail("accepted short xref stream without recovery");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "invalid xref stream category");
            Check.contains(e.getMessage(), "Truncated", "short stream diagnostic");
        } finally {
            input.close();
        }
        PdfFile recovered = PdfFile.open(damaged);
        try {
            PdfObject root = recovered.resolve(recovered.trailer("Root"));
            Check.equal("Catalog", root.entries().get("Type").name(), "recovers catalog from readable object stream");
        } finally {
            recovered.close();
        }
    }

    /** Writes compressed document fixtures with optional corruption. / 선택적으로 손상시킨 압축 문서 시험 입력을 만든다.
     * @param rootIndex zero-based compressed catalog index / 0부터 시작하는 압축 카탈로그 인덱스
     * @param shortRows whether to leave the last row out / 마지막 행을 빼는지 여부
     * @return complete fixture PDF / 완성한 시험 PDF
     * @throws IOException when compressing data fails / 데이터 압축 실패 시
     */
    private static byte[] compressed(int rootIndex, boolean shortRows) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int container = objectStream(fixture);
        int xref = fixture.position();
        ByteArrayOutputStream rows = new ByteArrayOutputStream();
        row(rows, 0, 0, 65535);
        row(rows, 2, 3, rootIndex);
        row(rows, 2, 3, 1);
        row(rows, 1, container, 0);
        if (!shortRows) {
            row(rows, 1, xref, 0);
        }
        fixture.streamObject(4, "/Type /XRef /Size 5 /Root 1 0 R /W [1 4 2] /Filter /FlateDecode",
                PdfFiltersTest.deflate(rows.toByteArray()));
        fixture.footer(xref);
        return fixture.data();
    }

    /** Writes the shared compressed catalog and page tree object stream. / 카탈로그와 쪽 트리를 담은 공용 압축 객체 스트림을 쓴다.
     * @param fixture destination PDF / 대상 PDF
     * @return stream object offset / 스트림 객체 오프셋
     * @throws IOException when compressing data fails / 데이터 압축 실패 시
     */
    private static int objectStream(PdfFixture fixture) throws IOException {
        String catalog = "<< /Type /Catalog /Pages 2 0 R >>\n";
        String header = "1 0 2 " + catalog.length() + "\n";
        byte[] contents = (header + catalog + "<< /Type /Pages /Count 0 >>\n").getBytes("US-ASCII");
        return fixture.streamObject(3, "/Type /ObjStm /N 2 /First " + header.length() + " /Filter /FlateDecode",
                PdfFiltersTest.deflate(contents));
    }

    /** Writes a row for widths [1 4 2]. / 열 너비 [1 4 2]에 맞는 항목을 쓴다.
     * @param output destination bytes / 출력 바이트
     * @param type xref entry type / 교차 참조 항목 종류
     * @param location offset or object stream number / 바이트 오프셋 또는 객체 스트림 번호
     * @param detail generation or compressed index / 세대 번호 또는 압축 인덱스
     */
    private static void row(ByteArrayOutputStream output, int type, int location, int detail) {
        integer(output, type, 1);
        integer(output, location, 4);
        integer(output, detail, 2);
    }

    /** Writes an unsigned value with a fixed width in big-endian order. / 부호 없는 값을 지정 너비의 빅 엔디언 순서로 쓴다.
     * @param output destination bytes / 출력 바이트
     * @param value unsigned integer / 부호 없는 정수
     * @param width number of bytes / 바이트 수
     */
    private static void integer(ByteArrayOutputStream output, int value, int width) {
        // 상위 바이트부터 출력하여 교차 참조 스트림의 열 순서를 만든다.
        for (int i = width - 1; i >= 0; i--) {
            output.write(value >>> (i * 8));
        }
    }
}
