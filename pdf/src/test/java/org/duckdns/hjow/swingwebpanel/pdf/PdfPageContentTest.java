package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks decoded command sequencing and the PDF page-to-raster coordinate mapping. / 해제한 명령 순서와 PDF 쪽에서 이미지까지의 좌표 변환을 검증한다. */
public final class PdfPageContentTest {

    /** Creates the content and geometry test suite. / 콘텐츠와 영역 시험 모음을 만든다. */
    public PdfPageContentTest() {
    }

    /** Verifies operands and graphics operators across Contents array entries and compression. / Contents 배열 항목 및 압축 전후의 피연산자와 그래픽 연산자를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testOperatorsFromOrderedStreams() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 100 100] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R >>");
        int array = fixture.object(4, 0, "[5 0 R 6 0 R]");
        int first = fixture.streamObject(5, "", ascii("% first\nq 1 0 0"));
        int second = fixture.streamObject(6, "/Filter /FlateDecode", PdfFiltersTest.deflate(
                ascii("1 5 10 cm /Artifact << /Marked true >> BDC (test\\053) Tj EMC Q")));
        PdfFile file = document(fixture, root, pages, page, array, first, second);
        try {
            PdfCatalog catalog = new PdfCatalog(file);
            Recorder commands = new Recorder();
            new PdfContent(file).page(catalog.pages().get(0).dictionary.get("Contents"), commands);
            Check.equal(Arrays.asList("q", "cm", "BDC", "Tj", "EMC", "Q"), commands.names, "source operator order");
            Check.equal(10, commands.transformY, "six operands joined across streams");
            Check.equal("test+", commands.text, "PDF literal string operand");
        } finally {
            file.close();
        }
    }

    /** Verifies quarter-turn rotation, crop and UserUnit by checking interior pixels. / 내부 화소로 직각 회전, 잘라낸 영역과 UserUnit을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testCropRotationAndUserUnitPixels() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 4 /Kids [3 0 R 4 0 R 5 0 R 6 0 R]"
                + " /MediaBox [0 0 100 100] /CropBox [10 20 30 35] >>");
        int[] offsets = new int[6];
        offsets[0] = root;
        offsets[1] = pages;
        // 회전만 다르고 동일한 잘라낼 영역과 사용자 크기를 가진 쪽 네 개를 만든다.
        for (int i = 0; i < 4; i++) {
            offsets[i + 2] = fixture.object(i + 3, 0, "<< /Type /Page /Parent 2 0 R /UserUnit 2 /Rotate " + i * 90 + " >>");
        }
        PdfFile file = document(fixture, offsets);
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            GeometryPainter painter = new GeometryPainter();
            int[][] marks = { { 8, 22 }, { 8, 8 }, { 32, 8 }, { 22, 32 } };
            // 각 회전에서 절대 폭·높이와 같은 PDF 좌표의 색을 대조한다.
            for (int i = 0; i < 4; i++) {
                BufferedImage image = renderer.render(i, 1, painter);
                Check.equal((i & 1) == 0 ? 40 : 30, image.getWidth(), "crop width");
                Check.equal((i & 1) == 0 ? 30 : 40, image.getHeight(), "crop height");
                Check.equal(Color.RED.getRGB(), image.getRGB(marks[i][0], marks[i][1]), "rotated red mark");
                Check.equal(Color.WHITE.getRGB(), image.getRGB(image.getWidth() / 2, image.getHeight() / 2), "opaque page background");
            }
            try {
                renderer.render(0, 100, painter);
                Check.fail("excessive raster accepted");
            } catch (PdfException e) {
                Check.equal(PdfException.Kind.LIMIT_EXCEEDED, e.getKind(), "raster budget failure category");
            }
        } finally {
            file.close();
        }
    }

    /** Rejects cyclic page content lists and final operands without an operator. / 순환하는 쪽 콘텐츠 목록과 연산자 없이 끝나는 피연산자를 거부한다.
     * @throws Exception on failure / 실패 시
     */
    public void testIncompleteAndCyclicContent() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 100 100] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R >>");
        int cycle = fixture.object(4, 0, "[4 0 R]");
        int incomplete = fixture.streamObject(5, "", ascii("0 1 2 3"));
        PdfFile file = document(fixture, root, pages, page, cycle, incomplete);
        try {
            rejectContent(file, 4, "Cyclic");
            rejectContent(file, 5, "Missing PDF content operator");
        } finally {
            file.close();
        }
    }

    /** Adds a standard cross-reference table to a page fixture. / 쪽 시험 문서에 일반 교차 참조 표를 추가한다.
     * @param fixture existing PDF bytes / 앞서 만든 PDF 바이트
     * @param offsets consecutive object offsets from object 1 / 1번 객체부터 연속한 위치
     * @return open PDF file / 열린 PDF 파일
     * @throws IOException if the fixture cannot be opened / 시험 문서를 열지 못했을 때
     */
    static PdfFile document(PdfFixture fixture, int... offsets) throws IOException {
        return PdfFile.open(complete(fixture, offsets));
    }

    /** Finalizes the PDF bytes of a page fixture. / 쪽 시험 문서의 PDF 바이트를 완성한다.
     * @param fixture existing PDF bytes / 앞서 만든 PDF 바이트
     * @param offsets consecutive object offsets from object 1 / 1번 객체부터 연속한 위치
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException if fixture encoding fails / 시험 문서 인코딩에 실패했을 때
     */
    static byte[] complete(PdfFixture fixture, int... offsets) throws IOException {
        int xref = fixture.position();
        int size = offsets.length + 1;
        fixture.append("xref\n0 " + size + "\n");
        fixture.row(0, 65535, 'f');
        // 기록한 객체 오프셋을 표에 옮긴다.
        for (int offset : offsets) {
            fixture.row(offset, 0, 'n');
        }
        fixture.append("trailer\n<< /Size " + size + " /Root 1 0 R >>\n");
        fixture.footer(xref);
        return fixture.data();
    }

    /** Checks the error raised for a malformed Contents reference. / 잘못된 Contents 참조에서 발생한 오류를 확인한다.
     * @param file open fixture / 열린 시험 문서
     * @param number content object number / 콘텐츠 객체 번호
     * @param diagnostic expected diagnostic fragment / 기대하는 진단 일부
     * @throws IOException on an unexpected I/O error / 예상 밖의 읽기 오류 시
     */
    private static void rejectContent(PdfFile file, int number, String diagnostic) throws IOException {
        try {
            new PdfContent(file).page(new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(number, 0)), new Recorder());
            Check.fail("Malformed PDF contents accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "content failure category");
            Check.contains(e.getMessage(), diagnostic, "content diagnostic");
        }
    }

    /** Encodes ASCII content used by the fixtures. / 시험 문서의 ASCII 콘텐츠를 인코딩한다.
     * @param text ASCII content / ASCII 콘텐츠
     * @return source bytes / 원본 바이트
     * @throws IOException if the encoding is unavailable / 인코딩을 사용할 수 없을 때
     */
    static byte[] ascii(String text) throws IOException {
        return text.getBytes("US-ASCII");
    }

    /** Records operator names and representative operand values. / 연산자 이름과 대표 피연산자 값을 기록한다. */
    private static final class Recorder implements PdfContent.Operator {
        /** Operators in source order. / 소스 순서의 연산자. */
        private final List<String> names = new ArrayList<String>();
        /** Vertical translation of the test's cm operation. / 시험 cm 연산의 세로 이동량. */
        private long transformY;
        /** Text operand of the test's Tj operation. / 시험 Tj 연산의 텍스트 피연산자. */
        private String text;

        /** Creates an empty recorder. / 빈 기록기를 만든다. */
        Recorder() {
        }

        /** Records selected test operands. / 선택한 시험 피연산자를 기록한다.
         * @param name operator name / 연산자 이름
         * @param operands direct operands / 직접 피연산자
         * @param offset source stream offset / 소스 스트림 오프셋
         * @throws IOException if the string cannot be read / 문자열을 읽지 못했을 때
         */
        public void apply(String name, List<PdfObject> operands, long offset) throws IOException {
            names.add(name);
            if ("cm".equals(name)) {
                Check.equal(6, operands.size(), "matrix operand count");
                transformY = operands.get(5).integerValue();
            } else if ("BDC".equals(name)) {
                Check.equal("Artifact", operands.get(0).name(), "name operand");
                Check.isTrue(operands.get(1).entries().get("Marked").booleanValue(), "direct property dictionary");
            } else if ("Tj".equals(name)) {
                text = new String(operands.get(0).stringBytes(), "US-ASCII");
            }
        }
    }

    /** Draws a fixed red rectangle in PDF user space for a geometry assertion. / 좌표계를 검증하기 위해 PDF 사용자 공간에서 고정 빨간 사각형을 그린다. */
    private static final class GeometryPainter implements PdfPageRenderer.Painter {
        /** Creates a small test painter. / 간단한 시험용 그리기 객체를 만든다. */
        GeometryPainter() {
        }

        /** Draws the rectangle through the renderer's initial transform. / 렌더러의 초기 변환으로 사각형을 그린다.
         * @param canvas graphics output / 그래픽 출력
         * @param surface backing raster / 실제 그리기 래스터
         * @param content available content reader / 사용할 수 있는 콘텐츠 해석기
         * @param page geometry and source data / 쪽 영역과 입력 데이터
         */
        public void paint(Graphics2D canvas, BufferedImage surface, PdfContent content, PdfCatalog.Page page) {
            canvas.setColor(Color.RED);
            canvas.fill(new Rectangle2D.Double(12, 22, 4, 4));
        }
    }
}
