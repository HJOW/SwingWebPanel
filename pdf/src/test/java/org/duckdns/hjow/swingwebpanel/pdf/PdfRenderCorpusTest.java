package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks a mixed PDF corpus and the large-raster and cancellation boundaries. / 혼합 PDF 자료와 최대 래스터·취소 경계를 검증한다. */
public final class PdfRenderCorpusTest {
    /** Creates the mixed corpus test suite. / 혼합 자료 시험 모음을 만든다. */
    public PdfRenderCorpusTest() {
    }

    /** Renders twenty pages in succession with images, fonts, forms and annotations. / 이미지·글꼴·폼·주석을 포함한 쪽 20개를 연속 렌더링한다.
     * @throws IOException on fixture or drawing failure / 시험 자료 또는 그리기 실패 시
     */
    public void testMixedTwentyPageCorpus() throws IOException {
        PdfFile file = PdfFile.open(corpus());
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            Check.equal(20, renderer.pageCount(), "mixed corpus page count");
            // 각 쪽을 하나씩 그린 뒤 이미지를 해제해 연속 스크롤의 작업 단위를 재현한다.
            for (int page = 0; page < 20; page++) {
                BufferedImage image = renderer.render(page, 1);
                try {
                    int orientation = page % 4;
                    int expectedWidth = orientation == 1 || orientation == 3 ? 745 : 612;
                    int expectedHeight = orientation == 1 || orientation == 3 ? 588 : 792;
                    Check.equal(expectedWidth, image.getWidth(), "view width of page " + page);
                    Check.equal(expectedHeight, image.getHeight(), "view height of page " + page);
                    if (orientation == 0) {
                        PdfTextRenderingTest.near(image, 94, 698, Color.BLUE, "saved stamp above base content");
                        PdfTextRenderingTest.near(image, 76, 678, Color.RED, "embedded image top-left sample");
                    }
                } finally {
                    image.flush();
                }
            }
            Check.equal("AAAA", renderer.extractText(19), "last page text survives repeated rendering");
        } finally {
            file.close();
        }
    }

    /** Verifies a four-megapixel page and rejection above the raster budget. / 400만 화소 쪽과 래스터 한도 초과 거부를 검증한다.
     * @throws IOException on fixture or drawing failure / 시험 자료 또는 그리기 실패 시
     */
    public void testFourMegapixelsAndRasterLimit() throws IOException {
        PdfFile file = PdfFile.open(largePage());
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            BufferedImage image = renderer.render(0, 1);
            try {
                Check.equal(4000000, (long) image.getWidth() * image.getHeight(), "four megapixel raster");
                Check.equal(Color.RED.getRGB(), image.getRGB(10, 1990), "visible mark on large page");
            } finally {
                image.flush();
            }
            try {
                renderer.render(0, 1.025);
                Check.fail("accepted over-budget page raster");
            } catch (PdfException e) {
                Check.equal(PdfException.Kind.LIMIT_EXCEEDED, e.getKind(), "page raster refusal category");
            }
        } finally {
            file.close();
        }
    }

    /** Interrupts an active page stream after it has sent a real drawing operator. / 쪽 스트림이 실제 그리기 연산 하나를 보낸 뒤 작업을 중단한다.
     * @throws Exception on unexpected drawing, scheduling or file failure / 예상하지 못한 그리기·스케줄 또는 파일 실패 시
     */
    public void testCancelActivePageStream() throws Exception {
        final PdfFile file = PdfFile.open(corpus());
        final PdfPageRenderer renderer = new PdfPageRenderer(file);
        final CountDownLatch painting = new CountDownLatch(1);
        final CountDownLatch pause = new CountDownLatch(1);
        final AtomicReference<Throwable> outcome = new AtomicReference<Throwable>();
        Thread worker = new Thread(new Runnable() {
            /** Traces the real interpreter until cancellation. / 취소 시점까지 실제 해석기를 추적한다. */
            public void run() {
                try {
                    renderer.render(0, 1, new PdfPageRenderer.Painter() {
                        /** Uses the normal graphics interpreter with a bounded first-operation pause. / 첫 연산에서 한도를 정해 멈추는 일반 그래픽 해석기를 사용한다.
                         * @param canvas page graphics / 쪽 그래픽
                         * @param surface backing raster / 실제 래스터
                         * @param content PDF content dispatcher / PDF 콘텐츠 해석기
                         * @param page source page / 원본 쪽
                         * @throws IOException on drawing or cancellation failure / 그리기 또는 중단 실패 시
                         */
                        public void paint(Graphics2D canvas, BufferedImage surface, PdfContent content, PdfCatalog.Page page) throws IOException {
                            PdfOptionalContent optional = new PdfOptionalContent(file, null, 1, Locale.ENGLISH, PdfOptionalContent.Event.VIEW);
                            PdfColorSpace.Resolver colors = new PdfColorSpace.Resolver(file, page.resources);
                            final PdfGraphics graphics = new PdfGraphics(file, canvas, surface, null, content, page.resources, optional, colors);
                            content.page(page.dictionary.get("Contents"), new PdfContent.Operator() {
                                /** Passes operators to the real renderer and signals its first successful operation. / 연산자를 실제 렌더러에 전달하고 첫 성공 연산을 알린다.
                                 * @param name PDF operator / PDF 연산자
                                 * @param operands source operands / 원본 피연산자
                                 * @param offset source position / 원본 위치
                                 * @throws IOException if the operation fails / 연산 실패 시
                                 */
                                public void apply(String name, List<PdfObject> operands, long offset) throws IOException {
                                    graphics.apply(name, operands, offset);
                                    if (painting.getCount() != 0) {
                                        painting.countDown();
                                        try {
                                            pause.await(5, TimeUnit.SECONDS);
                                        } catch (InterruptedException e) {
                                            Thread.currentThread().interrupt();
                                        }
                                    }
                                }
                            });
                        }
                    }).flush();
                } catch (Throwable failure) {
                    outcome.set(failure);
                }
            }
        }, "pdf-corpus-cancellation");
        worker.setDaemon(true);
        try {
            worker.start();
            Check.isTrue(painting.await(5, TimeUnit.SECONDS), "page reached an actual drawing operator");
            worker.interrupt();
            worker.join(5000);
            Check.isTrue(!worker.isAlive(), "cancelled renderer exits");
            Check.isTrue(outcome.get() instanceof InterruptedIOException, "content reader observes cancellation");
            BufferedImage again = renderer.render(0, 1);
            again.flush();
        } finally {
            pause.countDown();
            worker.interrupt();
            worker.join(5000);
            file.close();
        }
    }

    /** Generates a deterministic PDF with a shared font, RGB image, form and stamp. / 공용 글꼴·RGB 이미지·폼·스탬프가 있는 결정적 PDF를 만든다.
     * @return serialized twenty-page corpus / 직렬화한 20쪽 시험 자료
     * @throws IOException on fixture writing failure / 시험 자료 쓰기 실패 시
     */
    static byte[] corpus() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int[] offsets = new int[68];
        offsets[0] = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        StringBuilder kids = new StringBuilder();
        // 쪽 사전과 콘텐츠 스트림에 번갈아 번호를 부여한다.
        for (int page = 0; page < 20; page++) {
            kids.append(3 + 2 * page).append(" 0 R ");
        }
        offsets[1] = pdf.object(2, 0, "<< /Type /Pages /Count 20 /Kids [" + kids + "] /MediaBox [0 0 612 792]"
                + " /Resources << /Font << /T 43 0 R >> /XObject << /Img 46 0 R /Box 47 0 R >> >> >>");
        // 같은 리소스를 사용하는 쪽에 네 가지 회전과 두 가지 크롭을 적용한다.
        for (int page = 0; page < 20; page++) {
            int number = 3 + 2 * page;
            int angle = page % 4 * 90;
            offsets[number - 1] = pdf.object(number, 0, "<< /Type /Page /Parent 2 0 R /Contents " + (number + 1)
                    + " 0 R /Rotate " + angle + (angle % 180 == 90 ? " /CropBox [12 15 600 760]" : "")
                    + " /Annots [" + (49 + page) + " 0 R] >>");
            String operations = "0.8 0.9 1 rg 70 635 190 95 re f "
                    + "q 40 0 0 40 70 650 cm /Img Do Q q 1 0 0 1 110 650 cm /Box Do Q "
                    + "0 g BT /T 25 Tf 78 " + (701 + page % 5) + " Td (AAAA) Tj ET";
            offsets[number] = pdf.streamObject(number + 1, "", PdfPageContentTest.ascii(operations));
        }
        byte[] font = PdfTrueTypeFontTest.sfnt(new byte[][] { new byte[0], PdfTrueTypeOutlineTest.square(9), new byte[0] }, false);
        offsets[42] = pdf.object(43, 0, "<< /Type /Font /Subtype /TrueType /BaseFont /TestTrueType /FirstChar 65 /LastChar 65 "
                + "/Widths [400] /FontDescriptor 44 0 R /Encoding /WinAnsiEncoding >>");
        offsets[43] = pdf.object(44, 0, "<< /Type /FontDescriptor /FontName /TestTrueType /Flags 32 /FontBBox [0 0 400 400] "
                + "/ItalicAngle 0 /Ascent 400 /Descent 0 /CapHeight 400 /StemV 400 /FontFile2 45 0 R >>");
        offsets[44] = pdf.streamObject(45, " /Length1 " + font.length, font);
        offsets[45] = pdf.streamObject(46, " /Subtype /Image /Width 2 /Height 2 /BitsPerComponent 8 /ColorSpace /DeviceRGB",
                new byte[] { -1, 0, 0, 0, -1, 0, 0, 0, -1, -1, -1, -1 });
        offsets[46] = pdf.streamObject(47, " /Subtype /Form /BBox [0 0 40 40] /Group << /S /Transparency /I true >>"
                + " /Resources << /ExtGState << /Half << /ca .5 >> >> >>", PdfPageContentTest.ascii("/Half gs 1 0 0 rg 0 0 20 40 re f"));
        offsets[47] = pdf.streamObject(48, " /Subtype /Form /BBox [0 0 10 10]", PdfPageContentTest.ascii("0 0 1 rg 0 0 10 10 re f"));
        // 외형만 공유하고 모든 주석에 현재 쪽을 가리키는 참조를 지정한다.
        for (int page = 0; page < 20; page++) {
            offsets[48 + page] = pdf.object(49 + page, 0, "<< /Subtype /Stamp /Rect [90 695 99 702] /F 4 /P "
                    + (3 + 2 * page) + " 0 R /AP << /N 48 0 R >> >>");
        }
        return PdfPageContentTest.complete(pdf, offsets);
    }

    /** Builds a square four-megapixel page at 72 DPI. / 72 DPI에서 400만 화소인 정사각형 쪽을 만든다.
     * @return serialized PDF for the raster size boundary / 래스터 크기 경계 시험용 직렬화 PDF
     * @throws IOException on fixture writing failure / 시험 자료 쓰기 실패 시
     */
    static byte[] largePage() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 2000 2000] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R >>");
        int content = pdf.streamObject(4, "", PdfPageContentTest.ascii("1 0 0 rg 0 0 2000 2000 re f"));
        return PdfPageContentTest.complete(pdf, root, pages, page, content);
    }
}
