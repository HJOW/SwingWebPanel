package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies bounded fallback after a damaged or missing cross-reference pointer. / 교차 참조 포인터가 손상되거나 없을 때의 제한 복구를 검증한다. */
public final class PdfRecoveryTest {

    /** Creates the recovery test suite. / 복구 시험 모음을 만든다. */
    public PdfRecoveryTest() {
    }

    /** Repairs a bad footer by preserving a valid table and its deletion markers. / 정상 표와 삭제 표시를 보존하며 잘못된 파일 끝을 복구한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRepairsWrongPointerWithoutResurrectingDeletedObject() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog >>");
        fixture.object(2, 0, "(no longer in use)");
        fixture.append("xref\n0 3\n");
        fixture.row(2, 65535, 'f');
        fixture.row(root, 0, 'n');
        fixture.row(0, 1, 'f');
        fixture.append("trailer\n<< /Size 3 /Root 1 0 R >>\n");
        fixture.footer(root + 2);
        PdfFile file = PdfFile.open(fixture.data());
        try {
            Check.equal("Catalog", file.resolve(file.trailer("Root")).entries().get("Type").name(), "locates the intact table");
            Check.isNull(file.object(new PdfObject.Reference(2, 0)), "old object stays free");
        } finally {
            file.close();
        }
    }

    /** Rebuilds object locations, without reading stream bytes as file object headers. / 스트림 바이트를 파일 객체 헤더로 해석하지 않고 객체 위치를 재구성한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRebuildsMissingTableAndSkipsEmbeddedObjectSyntax() throws Exception {
        PdfFixture fixture = new PdfFixture();
        fixture.object(1, 0, "<< /Type /Catalog /Metadata 2 0 R >>");
        byte[] payload = "outside\n29 0 obj\n<< /Type /Catalog >>\nendobj\ninside".getBytes("US-ASCII");
        fixture.streamObject(2, "", payload);
        PdfFile file = PdfFile.open(fixture.data());
        try {
            PdfObject root = file.trailer("Root");
            Check.equal(1, root.reference().number, "finds the physical catalog");
            Check.isNull(file.object(new PdfObject.Reference(29, 0)), "object syntax inside stream ignored");
            PdfObject metadata = file.resolve(root).entries().get("Metadata");
            Check.equal(payload.length, file.encodedStream(file.object(metadata.reference())).length, "recover stream location and body");
        } finally {
            file.close();
        }
    }

    /** Reconstructs an object stream index after an unusable conventional table. / 사용할 수 없는 기존 표에서 객체 스트림 인덱스를 재구성한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRebuildsReadableCompressedObjects() throws Exception {
        PdfFixture fixture = new PdfFixture();
        byte[] raw = "1 0\n<< /Type /Catalog /Recovered true >>".getBytes("US-ASCII");
        int container = fixture.streamObject(2, "/Type /ObjStm /N 1 /First 4 /Filter /FlateDecode", PdfFiltersTest.deflate(raw));
        int xref = fixture.position();
        fixture.append("xref\n0 3\n");
        fixture.row(0, 65535, 'f');
        fixture.row(0, 0, 'f');
        fixture.row(container, 0, 'z');
        fixture.append("trailer\n<< /Size 3 /Root 1 0 R >>\n");
        fixture.footer(xref);
        PdfFile file = PdfFile.open(fixture.data());
        try {
            PdfObject root = file.resolve(file.trailer("Root"));
            Check.isTrue(root.entries().get("Recovered").booleanValue(), "compressed catalog recovered");
        } finally {
            file.close();
        }
    }

    /** Recovers an indirect-length stream using its physical boundaries. / 물리 경계로 간접 길이를 쓰는 스트림의 위치를 복구한다.
     * @throws Exception on failure / 실패 시
     */
    public void testSkipsStreamWithIndirectLength() throws Exception {
        PdfFixture fixture = new PdfFixture();
        fixture.object(1, 0, "<< /Type /Catalog /Metadata 3 0 R >>");
        fixture.object(3, 0, "<< /Length 2 0 R >>\nstream\nabc\nendstream");
        fixture.object(2, 0, "3");
        PdfFile file = PdfFile.open(fixture.data());
        try {
            byte[] data = file.encodedStream(file.object(new PdfObject.Reference(3, 0)));
            Check.equal("abc", new String(data, "US-ASCII"), "forward Length still resolves after recovery");
        } finally {
            file.close();
        }
    }
}
