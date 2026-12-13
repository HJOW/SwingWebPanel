package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.image.BufferedImage;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.print.DocFlavor;
import javax.print.StreamPrintService;
import javax.print.StreamPrintServiceFactory;

/** Renders, compares and measures bounded PDF pages on the Java 6 engine. / Java 6 엔진에서 한도를 적용한 PDF 쪽을 렌더링·비교·측정한다. */
public final class PdfCheck {
    /** Maximum input PNG pixels, matching the page renderer's absolute bound. / 쪽 렌더러의 절대 한도에 맞춘 입력 PNG 화소 상한. */
    private static final long MAX_PIXELS = 4L * 1024 * 1024;
    /** Maximum pages measured in one invocation. / 한 번에 측정하는 최대 쪽 수. */
    private static final int MAX_PAGES = 512;

    /** Prevents instantiation of the command line tool. / 명령줄 도구의 인스턴스화를 막는다. */
    private PdfCheck() {
    }

    /** Executes one subcommand and exits with its comparison or input status. / 하위 명령 하나를 실행하고 비교 또는 입력 상태로 종료한다.
     * @param args command name and arguments / 명령 이름과 인수
     */
    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (IllegalArgumentException e) {
            System.err.println("pdfcheck: " + e.getMessage());
            System.err.println("render PDF PAGE DPI PNG | compare ACTUAL EXPECTED DELTA OVER | measure PDF DPI FIRST COUNT | print-ps PDF PS");
            System.exit(2);
        } catch (IOException e) {
            System.err.println("pdfcheck: " + e.getMessage());
            System.exit(2);
        }
    }

    /** Routes a validated number of arguments to the selected command. / 인수 수를 검사하고 선택 명령으로 전달한다.
     * @param args raw invocation arguments / 원시 실행 인수
     * @return exit code / 종료 코드
     * @throws IOException on input or output failure / 입력 또는 출력 실패 시
     */
    private static int run(String[] args) throws IOException {
        if (args.length == 5 && "render".equals(args[0])) {
            render(new File(args[1]), integer(args[2], 1, Integer.MAX_VALUE), integer(args[3], 1, 2400), new File(args[4]));
            return 0;
        }
        if (args.length == 5 && "compare".equals(args[0])) {
            return compare(new File(args[1]), new File(args[2]), integer(args[3], 0, 255), integer(args[4], 0, (int) MAX_PIXELS));
        }
        if (args.length == 5 && "measure".equals(args[0])) {
            measure(new File(args[1]), integer(args[2], 1, 2400), integer(args[3], 1, Integer.MAX_VALUE), integer(args[4], 1, MAX_PAGES));
            return 0;
        }
        if (args.length == 3 && "print-ps".equals(args[0])) {
            printPostScript(new File(args[1]), new File(args[2]));
            return 0;
        }
        throw new IllegalArgumentException("unknown command or argument count");
    }

    /** Prints the standalone viewer through the JRE's Pageable stream service. / 독립 뷰어를 JRE Pageable 스트림 서비스로 인쇄한다.
     * @param source opened PDF path / 열 PDF 경로
     * @param output new PostScript path / 새 PostScript 경로
     * @throws IOException if either the open or print fails / 열기 또는 인쇄에 실패하면 */
    private static void printPostScript(File source, File output) throws IOException {
        StreamPrintServiceFactory[] services = StreamPrintServiceFactory.lookupStreamPrintServiceFactories(
                DocFlavor.SERVICE_FORMATTED.PAGEABLE, "application/postscript");
        if (services.length == 0) {
            throw new IOException("No PostScript Pageable print service");
        }
        if (!output.createNewFile()) {
            throw new IOException("PostScript destination already exists");
        }
        PdfViewer viewer = new PdfViewer();
        FileOutputStream stream = new FileOutputStream(output);
        StreamPrintService service = services[0].getPrintService(stream);
        try {
            PrinterJob job = PrinterJob.getPrinterJob();
            job.setPrintService(service);
            viewer.setSource(source);
            long deadline = System.nanoTime() + 30000000000L;
            // 독립 뷰어가 PDF를 열고 인쇄할 수 있을 때까지 기다린다.
            while (viewer.getStatus() != PdfViewer.Status.READY && System.nanoTime() < deadline) {
                Thread.sleep(50);
            }
            if (viewer.getStatus() != PdfViewer.Status.READY) {
                throw new IOException("PDF viewer could not open the source: " + viewer.getStatusText());
            }
            viewer.print(job, false);
            deadline = System.nanoTime() + 60000000000L;
            // 전용 출력 작업이 인쇄 성공 상태를 게시할 때까지 스트림을 유지한다.
            while (!"PDF print job sent.".equals(viewer.getStatusText()) && System.nanoTime() < deadline) {
                Thread.sleep(100);
            }
            if (!"PDF print job sent.".equals(viewer.getStatusText()) || output.length() == 0) {
                throw new IOException("PDF viewer print did not complete: " + viewer.getStatusText());
            }
            System.out.println("PostScript " + output + " bytes=" + output.length());
        } catch (PrinterException unavailable) {
            throw new IOException(unavailable);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException(interrupted);
        } finally {
            viewer.dispose();
            service.dispose();
            stream.close();
        }
    }

    /** Validates a numeric option within its inclusive range. / 포함 범위 안에서 숫자 옵션을 검증한다.
     * @param text input token / 입력 토큰
     * @param minimum minimum allowed value / 허용 최솟값
     * @param maximum maximum allowed value / 허용 최댓값
     * @return parsed integer / 해석한 정수
     */
    private static int integer(String text, int minimum, int maximum) {
        int value = Integer.parseInt(text);
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException("expected " + minimum + ".." + maximum + ", received " + text);
        }
        return value;
    }

    /** Exports one selected page at a fixed DPI. / 선택한 쪽 하나를 고정 DPI에서 내보낸다.
     * @param source PDF input / PDF 입력
     * @param page one-based page number / 1부터 시작하는 쪽 번호
     * @param dpi output pixels per inch / 인치당 출력 화소 수
     * @param output destination PNG / 대상 PNG
     * @throws IOException on PDF or PNG failure / PDF 또는 PNG 오류 시
     */
    private static void render(File source, int page, int dpi, File output) throws IOException {
        if (source.getCanonicalFile().equals(output.getCanonicalFile())) {
            throw new IllegalArgumentException("the input PDF and output PNG must be different files");
        }
        PdfFile file = PdfFile.open(source);
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            checkPages(renderer, page, 1);
            BufferedImage raster = renderer.render(page - 1, dpi / 72.0);
            try {
                if (!ImageIO.write(raster, "png", output)) {
                    throw new IOException("PNG writer is unavailable");
                }
                System.out.println("page=" + page + " dpi=" + dpi + " width=" + raster.getWidth() + " height=" + raster.getHeight());
            } finally {
                raster.flush();
            }
        } finally {
            file.close();
        }
    }

    /** Compares equally sized PNGs by maximum channel error per pixel. / 같은 크기의 PNG를 화소별 최대 성분 오차로 비교한다.
     * @param actual engine raster path / 엔진 래스터 경로
     * @param expected independent reference raster path / 독립 참조 래스터 경로
     * @param delta allowed per-channel error / 성분별 허용 오차
     * @param over maximum number of pixels allowed above delta / 허용 오차 초과를 허용하는 최대 화소 수
     * @return zero for a passing comparison, one for a mismatch / 통과하면 0, 일치하지 않으면 1
     * @throws IOException when either image cannot be read / 두 이미지 중 하나를 읽을 수 없을 때
     */
    private static int compare(File actual, File expected, int delta, int over) throws IOException {
        BufferedImage left = png(actual);
        try {
            BufferedImage right = png(expected);
            try {
                int width = right.getWidth();
                int height = right.getHeight();
                if (width != left.getWidth() || height != left.getHeight()) {
                    System.out.println("dimension mismatch: actual=" + left.getWidth() + "x" + left.getHeight() + " expected=" + width + "x" + height);
                    return 1;
                }
                int worse = 0;
                int maximum = 0;
                int firstX = -1;
                int firstY = -1;
                long sum = 0;
                // 같은 해상도의 각 줄을 왼쪽에서 오른쪽으로 비교한다.
                for (int y = 0; y < height; y++) {
                    // RGB와 알파 중 차이가 가장 큰 성분을 이 화소의 오차로 사용한다.
                    for (int x = 0; x < width; x++) {
                        int error = maximumDelta(left.getRGB(x, y), right.getRGB(x, y));
                        sum += error;
                        maximum = Math.max(maximum, error);
                        if (error > delta) {
                            if (worse == 0) {
                                firstX = x;
                                firstY = y;
                            }
                            worse++;
                        }
                    }
                }
                System.out.printf(Locale.ROOT, "pixels=%d max=%d mean=%.5f tolerance=%d above=%d allowed=%d first=%d,%d%n",
                        width * height, maximum, sum / (double) (width * height), delta, worse, over, firstX, firstY);
                return worse <= over ? 0 : 1;
            } finally {
                right.flush();
            }
        } finally {
            left.flush();
        }
    }

    /** Returns the greatest difference among the packed ARGB channels. / 묶은 ARGB 성분에서 가장 큰 차이를 계산한다.
     * @param actual actual packed pixel / 실제 묶은 화소
     * @param expected expected packed pixel / 기대 묶은 화소
     * @return maximum channel delta / 최대 성분 차이
     */
    private static int maximumDelta(int actual, int expected) {
        int max = 0;
        // 알파와 세 색 성분을 차례로 확인한다.
        for (int shift = 0; shift < 32; shift += 8) {
            max = Math.max(max, Math.abs((actual >>> shift & 255) - (expected >>> shift & 255)));
        }
        return max;
    }

    /** Loads only a bounded PNG without allocating an unchecked raster. / 래스터를 할당하기 전에 크기를 제한하여 PNG만 읽는다.
     * @param path PNG source / PNG 원본
     * @return decoded raster / 해석한 래스터
     * @throws IOException when the file is unavailable or exceeds the pixel limit / 파일을 읽을 수 없거나 화소 한도를 넘을 때
     */
    private static BufferedImage png(File path) throws IOException {
        ImageInputStream input = ImageIO.createImageInputStream(path);
        if (input == null) {
            throw new IOException("cannot open PNG " + path);
        }
        try {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("expected PNG input: " + path);
            }
            ImageReader reader = readers.next();
            try {
                if (!"png".equalsIgnoreCase(reader.getFormatName())) {
                    throw new IOException("expected PNG input: " + path);
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) {
                    throw new IOException("PNG exceeds pixel limit: " + path);
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } finally {
            input.close();
        }
    }

    /** Measures opening and rendering a contiguous page sequence. / 문서를 열고 연속한 쪽을 렌더링하는 시간을 측정한다.
     * @param source PDF input / PDF 입력
     * @param dpi output DPI / 출력 DPI
     * @param first first one-based page number / 1부터 시작하는 첫 쪽 번호
     * @param count number of consecutive pages / 연속한 쪽 수
     * @throws IOException on PDF input or render failure / PDF 입력 또는 렌더링 실패 시
     */
    private static void measure(File source, int dpi, int first, int count) throws IOException {
        long began = System.nanoTime();
        PdfFile file = PdfFile.open(source);
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            checkPages(renderer, first, count);
            long opened = System.nanoTime() - began;
            long firstRender = 0;
            long nextMax = 0;
            long largest = 0;
            // 연속한 페이지를 한 장씩 그려 앞 이미지가 메모리에 남지 않게 한다.
            for (int i = 0; i < count; i++) {
                long start = System.nanoTime();
                BufferedImage image = renderer.render(first - 1 + i, dpi / 72.0);
                long elapsed = System.nanoTime() - start;
                if (i == 0) {
                    firstRender = elapsed;
                } else {
                    nextMax = Math.max(nextMax, elapsed);
                }
                largest = Math.max(largest, (long) image.getWidth() * image.getHeight());
                image.flush();
            }
            System.out.printf(Locale.ROOT,
                    "java=%s pages=%d dpi=%d open_ms=%.2f first_total_ms=%.2f subsequent_max_ms=%.2f raster_max=%d heap_limit=%d pool_peaks=%d%n",
                    System.getProperty("java.version"), count, dpi, opened / 1E6, (opened + firstRender) / 1E6,
                    nextMax / 1E6, largest, Runtime.getRuntime().maxMemory(), poolPeaks());
        } finally {
            file.close();
        }
    }

    /** Checks the requested sequence against the document's known page count. / 요청한 쪽 구간을 문서의 쪽 수와 대조한다.
     * @param renderer open page renderer / 열린 쪽 렌더러
     * @param first one-based first page / 1부터 시작하는 첫 쪽
     * @param count number of requested pages / 요청한 쪽 수
     */
    private static void checkPages(PdfPageRenderer renderer, int first, int count) {
        if ((long) first + count - 1 > renderer.pageCount()) {
            throw new IllegalArgumentException("requested page range exceeds the PDF page count " + renderer.pageCount());
        }
    }

    /** Returns the sum of independent heap memory-pool high-water marks. / 독립적인 힙 메모리 풀의 최대 사용량 합계를 구한다.
     * @return sum of heap pool peaks in bytes / 힙 풀 최대값 합계 바이트 수
     */
    private static long poolPeaks() {
        long bytes = 0;
        // 비힙 영역을 제외하고 풀별 기록값을 더한다.
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP && pool.getPeakUsage() != null) {
                bytes += pool.getPeakUsage().getUsed();
            }
        }
        return bytes;
    }
}
