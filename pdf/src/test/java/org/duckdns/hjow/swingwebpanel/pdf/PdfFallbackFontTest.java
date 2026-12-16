package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests file-backed PDF substitutes without depending on installed language fonts. / 설치 언어 글꼴에 의존하지 않고 PDF 파일 대체 글꼴을 검증한다. */
public final class PdfFallbackFontTest {
    /** Samaritan letter mapped to the first synthetic glyph. / 첫 합성 글리프에 대응하는 사마리아 문자. */
    static final int FIRST = 0x0800;
    /** Mandaic letter mapped to the second synthetic glyph. / 두 번째 합성 글리프에 대응하는 만다야 문자. */
    private static final int SECOND = 0x0840;
    /** Maps one source byte to Samaritan and another to normal Latin. / 원본 바이트 하나는 사마리아 문자에 다른 하나는 일반 라틴 문자에 연결한다. */
    private static final String SIMPLE_MAP = "begincmap 1 begincodespacerange <00> <FF> endcodespacerange"
            + " 2 beginbfchar <41> <0800> <42> <0042> endbfchar endcmap";
    /** Nonstandard glyph names that force the simple font to consult ToUnicode. / 단순 글꼴이 ToUnicode를 확인하게 하는 비표준 글리프 이름. */
    private static final String UNKNOWN_NAMES = "<< /Differences [65 /unknownA /unknownB] >>";

    /** Creates the fallback font regression suite. / 대체 글꼴 회귀 시험 모음을 만든다. */
    public PdfFallbackFontTest() {
    }

    /** Checks PDF positioning, multi-file coverage, ordered selection and existing system glyphs. / PDF 위치·여러 파일의 문자 범위·선택 순서와 기존 시스템 글리프를 검증한다.
     * @throws Exception if setup, file loading or rendering fails / 시험 준비·파일 로드·렌더링 실패 시
     */
    public void testFallbackOrderAndPdfMetrics() throws Exception {
        assumeNoSystemGlyph(FIRST);
        assumeNoSystemGlyph(SECOND);
        File first = face(new int[] { 'B', FIRST, 0xAC00 }, 400);
        File next = face(new int[] { FIRST, SECOND }, 650);
        try {
            PdfFallbackFonts files = PdfFallbackFonts.load(new File[] { first, next });
            byte[] simple = PdfMissingFontTest.simple("BT /T 30 Tf 5 18 Td [(A) 100 (B)] TJ ET", UNKNOWN_NAMES, SIMPLE_MAP);
            BufferedImage base = render(simple, PdfFallbackFonts.EMPTY);
            BufferedImage with = render(simple, files);
            Check.equal(0xff000000, with.getRGB(13, 45), "first registered face supplies the first square");
            Check.equal(0xffffffff, with.getRGB(22, 45), "the larger second face is not used for the first code");
            BufferedImage reversed = render(simple, PdfFallbackFonts.load(new File[] { next, first }));
            Check.equal(0xff000000, reversed.getRGB(22, 45), "reordering changes the first missing outline");
            Check.isTrue(PdfMissingFontTest.equal(base.getSubimage(27, 30, 33, 24), with.getSubimage(27, 30, 33, 24)),
                    "the system B is retained and PDF widths and TJ keep it in place");
            String map = "begincmap 1 begincodespacerange <0000> <FFFF> endcodespacerange"
                    + " 2 beginbfchar <0001> <0800> <0002> <0840> endbfchar endcmap";
            byte[] cid = PdfMissingFontTest.composite("Identity-V", "Identity", "<00010002>", 47, map);
            BufferedImage vertical = render(cid, files);
            Check.equal(0xff000000, vertical.getRGB(18, 19), "first file covers the first vertical CID");
            Check.equal(0xff000000, vertical.getRGB(23, 33), "second file covers the other CID at the PDF vertical advance");
            byte[] unknown = PdfMissingFontTest.composite("Identity-H", "Identity", "<0003>", 18, "");
            Check.isTrue(PdfMissingFontTest.equal(render(unknown, PdfFallbackFonts.EMPTY), render(unknown, files)),
                    "identity CID without a Unicode mapping is not guessed");
            byte[] unmapped = PdfMissingFontTest.simple("BT /T 30 Tf 5 18 Td (A) Tj ET", UNKNOWN_NAMES,
                    SIMPLE_MAP.replace("0800", "0860"));
            Check.isTrue(PdfMissingFontTest.equal(render(unmapped, PdfFallbackFonts.EMPTY), render(unmapped, files)),
                    "the previous missing glyph survives when no file covers it");
        } finally {
            first.delete();
            next.delete();
        }
    }

    /** Checks the Adobe Korean collection without an explicit ToUnicode stream. / 명시 ToUnicode 스트림 없이 Adobe 한국어 문자 모음을 확인한다.
     * @throws IOException on fixture or rendering errors / 시험 자료 또는 그리기 오류 시
     */
    public void testKoreanCollectionKeepsSystemGlyphOrUsesFile() throws IOException {
        File font = face(new int[] { 0xAC00 }, 650);
        try {
            byte[] named = PdfMissingFontTest.composite("UniKS-UTF16-H", "Korea1", "<AC00>", 18, "");
            String map = "begincmap 1 begincodespacerange <0000> <FFFF> endcodespacerange"
                    + " 1 beginbfchar <0001> <AC00> endbfchar endcmap";
            byte[] explicit = PdfMissingFontTest.composite("Identity-H", "Identity", "<0001>", 18, map);
            PdfFallbackFonts fonts = PdfFallbackFonts.load(new File[] { font });
            BufferedImage baseline = render(named, PdfFallbackFonts.EMPTY);
            BufferedImage registered = render(named, fonts);
            Check.isTrue(PdfMissingFontTest.equal(registered, render(explicit, fonts)),
                    "Korean CID collection and ToUnicode use the same fallback");
            // 시스템 한글이 있으면 그 화면을 유지하고, 없으면 등록한 외곽선의 내부 화소를 검사한다.
            if (new Font(Font.DIALOG, Font.PLAIN, 1000).canDisplay(0xAC00)
                    || new Font(Font.SANS_SERIF, Font.PLAIN, 1000).canDisplay(0xAC00)) {
                Check.isTrue(PdfMissingFontTest.equal(baseline, registered), "the existing system Hangul glyph takes precedence");
            } else if (!hasSystemGlyph(0xAC00)) {
                Check.equal(0xff000000, registered.getRGB(21, 43), "the registered file supplies the missing Hangul glyph");
                Check.isTrue(!PdfMissingFontTest.equal(baseline, registered), "registration changes the missing Hangul outline");
            }
        } finally {
            font.delete();
        }
    }

    /** Validates independent viewer configuration, failed replacement, and an accepted print snapshot. / 독립 뷰어 설정·교체 실패·승인한 인쇄 구성을 검증한다.
     * @throws Exception if opening, printing or waiting fails / 열기·인쇄·대기 실패 시
     */
    public void testViewerRegistrationAndPrintLifetime() throws Exception {
        assumeNoSystemGlyph(FIRST);
        File font = face(new int[] { FIRST }, 650);
        File corrupt = temp(new byte[] { 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 });
        File unsupported = temp(new byte[] { 'O', 'T', 'T', 'O', 0, 0, 0, 0, 0, 0, 0, 0 });
        File missing = new File(corrupt.getPath() + ".missing");
        PdfViewer viewer = new PdfViewer();
        PdfViewer other = new PdfViewer();
        PdfViewerSourceTest.StatusLog log = new PdfViewerSourceTest.StatusLog(viewer);
        PdfViewerSourceTest.StatusLog otherLog = new PdfViewerSourceTest.StatusLog(other);
        PdfViewerOutputTest.FakePrintJob retained = new PdfViewerOutputTest.FakePrintJob();
        try {
            viewer.setFallbackFontFiles(font);
            // 목록 전체 로드 중 오류가 발생하면 앞에서 설정한 글꼴 목록을 유지한다.
            for (File invalid : new File[] { corrupt, unsupported, missing }) {
                try {
                    viewer.setFallbackFontFiles(font, invalid);
                    Check.fail("invalid font replaced the registration");
                } catch (IOException expected) {
                    Check.isTrue(expected.getMessage().length() > 0, "file error has a diagnostic");
                }
            }
            Check.isTrue(font.delete(), "registration closes its original file");
            byte[] source = coloredSquare();
            viewer.setSource(source);
            log.expect(PdfViewer.Status.READY);
            awaitViewerOutline(viewer);
            other.setSource(source);
            otherLog.expect(PdfViewer.Status.READY);
            int original = print(other);
            Check.isTrue(original != 0xffff00ff, "an independent viewer has no registered square");
            viewer.setFallbackFontFiles();
            viewer.print(retained, false);
            Check.isTrue(retained.started.await(5, TimeUnit.SECONDS), "print captures the first open document");
            viewer.setSource(source);
            log.expect(PdfViewer.Status.READY);
            retained.go.countDown();
            Check.isTrue(retained.done.await(5, TimeUnit.SECONDS), "retained print completed");
            Check.isNull(retained.failure, "retained print still has its prepared font");
            Check.equal(0xffff00ff, retained.printed.getRGB(30, 35), "retained print draws the registered outline");
            Check.equal(original, print(viewer), "reopening after clearing uses original substitution");
        } finally {
            retained.go.countDown();
            retained.printed.flush();
            viewer.dispose();
            other.dispose();
            font.delete();
            corrupt.delete();
            unsupported.delete();
        }
    }

    /** Waits for the component to paint the file glyph through its real canvas. / 컴포넌트가 실제 캔버스에 파일 글리프를 그릴 때까지 기다린다.
     * @param viewer laid out while taking each sample / 표본을 얻을 때 배치하는 뷰어
     * @throws Exception on a paint or scheduling failure / 그리기 또는 스케줄 실패 시
     */
    private static void awaitViewerOutline(final PdfViewer viewer) throws Exception {
        final BufferedImage image = new BufferedImage(580, 350, BufferedImage.TYPE_INT_RGB);
        final int[] pixel = new int[1];
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 독립 뷰어의 백그라운드 페이지 렌더가 그려질 때까지 화면을 표본으로 얻는다.
            while (pixel[0] != 0xffff00ff && System.nanoTime() < deadline) {
                SwingUtilities.invokeAndWait(new Runnable() {
                    /** Samples the document canvas within the full viewer paint. / 뷰어 전체 그리기에서 문서 캔버스의 화소를 표본으로 얻는다. */
                    public void run() {
                        viewer.setSize(image.getWidth(), image.getHeight());
                        PdfViewerCanvasTest.layout(viewer);
                        PdfViewerCanvas canvas = PdfViewerCanvasTest.find(viewer, PdfViewerCanvas.class);
                        Rectangle page = canvas.pageBounds(0);
                        Point sample = SwingUtilities.convertPoint(canvas, page.x + 30, page.y + 35, viewer);
                        Graphics2D graphics = image.createGraphics();
                        try {
                            viewer.paint(graphics);
                            pixel[0] = image.getRGB(sample.x, sample.y);
                        } finally {
                            graphics.dispose();
                        }
                    }
                });
                if (pixel[0] != 0xffff00ff) {
                    Thread.sleep(15);
                }
            }
            Check.equal(0xffff00ff, pixel[0], "standalone PDF viewer paints the registered outline");
        } finally {
            image.flush();
        }
    }

    /** Waits for a virtual print and samples the missing glyph location. / 가상 인쇄를 기다려 누락 글리프의 위치를 표본으로 읽는다.
     * @param viewer viewer with a ready document / 문서를 준비한 뷰어
     * @return sampled print color / 표본 인쇄 색
     * @throws InterruptedException if the wait is interrupted / 대기가 중단됐을 때
     */
    private static int print(PdfViewer viewer) throws InterruptedException {
        PdfViewerOutputTest.FakePrintJob job = new PdfViewerOutputTest.FakePrintJob();
        job.go.countDown();
        viewer.print(job, false);
        Check.isTrue(job.done.await(5, TimeUnit.SECONDS), "virtual print done");
        Check.isNull(job.failure, "virtual print rendered");
        return job.printed.getRGB(30, 35);
    }

    /** Makes a PDF with an easily sampled colored square when the mapped glyph is supplied. / 매핑한 글리프를 공급하면 쉽게 표본을 얻는 색 사각형을 그리는 PDF를 만든다.
     * @return complete PDF / 완성 PDF
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    static byte[] coloredSquare() throws IOException {
        return PdfMissingFontTest.simple("1 0 1 rg BT /T 35 Tf 24 18 Td (A) Tj ET", UNKNOWN_NAMES, SIMPLE_MAP);
    }

    /** Renders the page with the test configuration. / 시험 구성으로 쪽을 렌더링한다.
     * @param bytes source PDF / 원본 PDF
     * @param fonts registered fonts / 등록 글꼴
     * @return rendered page / 렌더링한 쪽
     * @throws IOException on fixture or rendering errors / 시험 자료 또는 그리기 오류 시
     */
    private static BufferedImage render(byte[] bytes, PdfFallbackFonts fonts) throws IOException {
        PdfFile file = PdfFile.open(bytes);
        try {
            return new PdfPageRenderer(file, fonts).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Requires that the test code point is absent from the local fonts. / 시험 코드 포인트가 로컬 글꼴에 없음을 전제로 한다.
     * @param code Unicode code point for the synthetic face / 합성 글꼴의 유니코드 코드 포인트
     */
    static void assumeNoSystemGlyph(int code) {
        if (hasSystemGlyph(code)) {
            Check.skip("local font already has synthetic fixture character " + code);
        }
    }

    /** Checks whether any installed face covers a Unicode scalar. / 설치 글꼴에 해당 유니코드 스칼라가 있는지 확인한다.
     * @param code Unicode scalar / 유니코드 스칼라
     * @return true if a system face covers it / 시스템 글꼴이 표시할 수 있으면 true
     */
    private static boolean hasSystemGlyph(int code) {
        // 설치 글꼴이 같은 문자를 지원하면 파일 글꼴 쪽 화소를 검증할 수 없다.
        for (Font face : GraphicsEnvironment.getLocalGraphicsEnvironment().getAllFonts()) {
            if (face.canDisplay(code)) {
                return true;
            }
        }
        return false;
    }

    /** Builds a stand-alone TrueType face mapping the requested codes to a square. / 요청한 코드에 사각형을 매핑하는 독립 TrueType 글꼴을 만든다.
     * @param codes sorted Unicode BMP codes / 정렬된 BMP 유니코드 코드
     * @param side square width and height in design units / 설계 단위 사각형 너비와 높이
     * @return temporary font file / 임시 글꼴 파일
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    static File face(int[] codes, int side) throws IOException {
        byte[] square = PdfTrueTypeOutlineTest.square(9);
        ByteBuffer outline = ByteBuffer.wrap(square);
        outline.putShort(6, (short) side).putShort(8, (short) side);
        outline.putShort(18, (short) side).putShort(22, (short) -side).putShort(28, (short) side);
        ByteBuffer head = ByteBuffer.allocate(54);
        head.putInt(0, 0x00010000).putInt(12, 0x5F0F3CF5).putShort(18, (short) 1000)
                .putShort(40, (short) side).putShort(42, (short) side);
        ByteBuffer hhea = ByteBuffer.allocate(36);
        hhea.putInt(0, 0x00010000).putShort(4, (short) 750).putShort(34, (short) 2);
        Map<String, byte[]> tables = new LinkedHashMap<String, byte[]>();
        tables.put("head", head.array());
        tables.put("hhea", hhea.array());
        tables.put("maxp", ByteBuffer.allocate(32).putInt(0x00010000).putShort((short) 2).putShort((short) 4).putShort((short) 1).array());
        tables.put("hmtx", ByteBuffer.allocate(8).putShort((short) 500).putShort((short) 0).putShort((short) 700).putShort((short) 0).array());
        tables.put("loca", ByteBuffer.allocate(6).putShort((short) 0).putShort((short) 0).putShort((short) (square.length / 2)).array());
        tables.put("glyf", square);
        tables.put("cmap", cmap(codes));
        tables.put("name", names());
        tables.put("post", ByteBuffer.allocate(32).putInt(0x00030000).array());
        return temp(PdfTrueTypeFontTest.directory(tables));
    }

    /** Makes a Windows Unicode format 4 mapping with one segment per input. / 입력마다 한 구간이 있는 Windows 유니코드 형식 4 매핑을 만든다.
     * @param codes sorted BMP codes / 정렬된 BMP 코드
     * @return cmap table / cmap 표
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] cmap(int[] codes) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(buffer);
        int segments = codes.length + 1;
        int power = Integer.highestOneBit(segments);
        int[] header = { 0, 1, 3, 1, 0, 12, 4, 16 + 8 * segments, 0, segments * 2,
                power * 2, Integer.numberOfTrailingZeros(power), 2 * (segments - power) };
        // cmap 헤더 뒤에 형식 4 헤더를 쓴다.
        for (int word : header) {
            data.writeShort(word);
        }
        // 시작과 끝 코드 배열에는 같은 한 문자 구간 및 끝 표지를 기록한다.
        for (int i = 0; i < 2; i++) {
            // 각 문자에 하나의 정렬된 구간을 배정한다.
            for (int code : codes) {
                data.writeShort(code);
            }
            data.writeShort(0xffff);
            if (i == 0) {
                data.writeShort(0);
            }
        }
        // 모든 입력 코드가 같은 사각형 글리프 ID 1이 되도록 차이를 쓴다.
        for (int code : codes) {
            data.writeShort(1 - code);
        }
        data.writeShort(1);
        data.write(new byte[2 * segments]);
        return buffer.toByteArray();
    }

    /** Writes the Windows family, style, full and PostScript names required by Java. / Java가 요구하는 Windows 계열·스타일·전체·PostScript 이름을 쓴다.
     * @return TrueType name table / TrueType 이름 표
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] names() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(buffer);
        String[] names = { "Swing PDF Fixture", "Regular", "Swing PDF Fixture Regular", "SwingPDFFixture" };
        int[] ids = { 1, 2, 4, 6 };
        data.writeShort(0);
        data.writeShort(names.length);
        data.writeShort(6 + 12 * names.length);
        int offset = 0;
        // 문자열의 위치는 이름 레코드 배열 다음의 저장 영역을 기준으로 쓴다.
        for (int i = 0; i < names.length; i++) {
            data.writeShort(3);
            data.writeShort(1);
            data.writeShort(0x0409);
            data.writeShort(ids[i]);
            data.writeShort(names[i].length() * 2);
            data.writeShort(offset);
            offset += names[i].length() * 2;
        }
        // Windows 이름은 UTF-16BE로 저장한다.
        for (String name : names) {
            data.writeChars(name);
        }
        return buffer.toByteArray();
    }

    /** Writes test bytes into a temporary file. / 시험 바이트를 임시 파일에 쓴다.
     * @param data source bytes / 원본 바이트
     * @return temporary file / 임시 파일
     * @throws IOException if writing fails / 쓰기 실패 시
     */
    private static File temp(byte[] data) throws IOException {
        File path = File.createTempFile("swp-pdf-fallback-", ".ttf");
        FileOutputStream output = new FileOutputStream(path);
        try {
            output.write(data);
        } finally {
            output.close();
        }
        return path;
    }
}
