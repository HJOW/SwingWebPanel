package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.awt.print.Pageable;
import java.io.File;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.content.PdfProvider;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSourceException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;

/** Exposes the optional PDF engine through the browser's service boundary. / 브라우저 서비스 경계에 선택 PDF 엔진을 제공한다. */
public final class SwingPdfProvider implements PdfProvider.FontFiles {
    /** Fallback fonts supplied for this provider's documents. / 이 공급자의 문서에 제공한 대체 글꼴. */
    private final PdfFallbackFonts fallbackFonts;

    /** Creates the reflectively loaded optional provider. / 리플렉션으로 불러오는 선택 공급자를 만든다. */
    public SwingPdfProvider() {
        this(PdfFallbackFonts.EMPTY);
    }

    /** Creates a provider for a fixed fallback font registration. / 고정 대체 글꼴 등록으로 공급자를 만든다.
     * @param fallbackFonts host outline fonts / 호스트 외곽선 글꼴
     */
    private SwingPdfProvider(PdfFallbackFonts fallbackFonts) {
        this.fallbackFonts = fallbackFonts;
    }

    /** Loads all fallback font files without changing this provider. / 이 공급자를 변경하지 않고 대체 글꼴 파일을 모두 읽는다.
     * @param files ordered single-face TrueType outline files / 순서대로 지정한 단일 TrueType 외곽선 글꼴 파일
     * @return configured provider for new PDF responses / 새 PDF 응답에 사용할 구성된 공급자
     * @throws IOException if a font cannot be read or loaded / 글꼴을 읽거나 불러올 수 없을 때
     */
    public PdfProvider withFallbackFontFiles(File... files) throws IOException {
        return new SwingPdfProvider(PdfFallbackFonts.load(files));
    }

    /** Opens the browser-owned PDF response without changing its lifetime. / 브라우저가 소유한 PDF 응답의 수명을 바꾸지 않고 연다.
     * @param source original encoded response / 원래 인코딩 응답
     * @param password optional PDF password / 선택 PDF 암호
     * @return caller-owned opened document / 호출자가 소유하는 열린 문서
     * @throws IOException for an invalid response or unavailable password / 응답이 잘못되었거나 암호를 사용할 수 없을 때
     */
    public Document open(MediaData source, char[] password) throws IOException {
        if (source == null) {
            throw new IllegalArgumentException("PDF response is required.");
        }
        try {
            File path = source.getFile();
            PdfFile file = path == null ? PdfFile.open(read(source), password) : PdfFile.open(path, password);
            boolean accepted = false;
            try {
                Document opened = new ResponseDocument(file, fallbackFonts);
                accepted = true;
                return opened;
            } finally {
                if (!accepted) {
                    file.close();
                }
            }
        } catch (PdfException e) {
            if (e.getKind() == PdfException.Kind.PASSWORD_REQUIRED) {
                throw new PasswordRequired(e);
            }
            throw e;
        }
    }

    /** Copies a small in-memory response using its reader contract. / 판독기 계약을 사용해 작은 메모리 응답을 복사한다.
     * @param source original short response / 원래 짧은 응답
     * @return immutable PDF data for the open document / 열린 문서의 불변 PDF 자료
     * @throws IOException if it cannot be read or is too large to retain / 읽을 수 없거나 보관하기에 너무 클 때
     */
    private static byte[] read(MediaData source) throws IOException {
        if (source.length() > Math.min(32L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 8)) {
            throw PdfLexer.limit("PDF in-memory source exceeds its byte budget", 0);
        }
        ByteSource input = source.open();
        try {
            byte[] data = new byte[(int) source.length()];
            // 짧은 응답도 중단할 수 있도록 지정한 범위마다 원본 판독기를 부른다.
            for (int offset = 0; offset < data.length;) {
                PdfInput.checkInterrupted();
                int count = input.read(offset, data, offset, Math.min(32768, data.length - offset));
                if (count <= 0) {
                    throw PdfLexer.error("Truncated PDF response", offset);
                }
                offset += count;
            }
            return data;
        } catch (ByteSourceException e) {
            throw new IOException("Unable to read PDF response.", e);
        } finally {
            input.close();
        }
    }

    /** Adapter for one opened PDF response. / 열어 둔 PDF 응답 하나의 어댑터. */
    private static final class ResponseDocument implements Document {
        /** Open engine file. / 열린 엔진 파일. */
        private final PdfFile file;
        /** Renderer initialized for this document. / 이 문서에서 초기화한 렌더러. */
        private final PdfPageRenderer renderer;
        /** Page label index when the metadata was valid. / 메타데이터가 유효할 때의 쪽 레이블 인덱스. */
        private final PdfPageLabels labels;

        /** Prepares the page tree and display labels. / 쪽 트리와 표시 레이블을 준비한다.
         * @param file open source file / 열린 원본 파일
         * @param fallbackFonts host outline fonts / 호스트 외곽선 글꼴
         * @throws IOException when the PDF cannot be prepared / PDF를 준비할 수 없을 때
         */
        ResponseDocument(PdfFile file, PdfFallbackFonts fallbackFonts) throws IOException {
            this.file = file;
            renderer = new PdfPageRenderer(file, fallbackFonts);
            PdfPageLabels loaded;
            try {
                loaded = renderer.catalog().pageLabels();
            } catch (PdfException malformedLabels) {
                loaded = null;
            }
            labels = loaded;
        }

        /** Returns the document page count. / 문서의 쪽 수를 반환한다.
         * @return physical page count / 물리 쪽 수
         */
        public int getPageCount() {
            return renderer.pageCount();
        }

        /** Returns rotated page dimensions at 1×. / 배율 1의 회전한 쪽 크기를 반환한다.
         * @param page zero-based page index / 0부터 시작하는 쪽 번호
         * @return display dimensions / 표시 치수
         */
        public Dimension getPageSize(int page) {
            return PdfViewerCanvas.displaySize(renderer.catalog().pages().get(page), 1);
        }

        /** Returns the page display label with a numeric fallback. / 수치 대체가 있는 쪽 표시 레이블을 반환한다.
         * @param page zero-based page index / 0부터 시작하는 쪽 번호
         * @return display label / 표시 레이블
         */
        public String getPageLabel(int page) {
            if (labels != null) {
                try {
                    return labels.label(page);
                } catch (PdfException ignored) {
                    // 보이는 번호를 만들 수 없으면 물리 쪽 번호를 전달한다.
                }
            }
            return Integer.toString(page + 1);
        }

        /** Draws one PDF page with a bounded image size. / 이미지 크기를 제한해 PDF 쪽 하나를 그린다.
         * @param page zero-based page index / 0부터 시작하는 쪽 번호
         * @param zoom requested display scale / 요청 표시 배율
         * @return independently rasterized image / 독립 래스터 이미지
         * @throws IOException on a render failure / 그리기 실패 시
         */
        public BufferedImage render(int page, double zoom) throws IOException {
            PdfCatalog.Page geometry = renderer.catalog().pages().get(page);
            return renderer.render(page, PdfPageRenderer.fitRaster(geometry, zoom, 4L * 1024 * 1024));
        }

        /** Finds the external address or physical page behind a PDF link. / PDF 링크의 외부 주소 또는 물리 쪽을 찾는다.
         * @param page zero-based page index / 0부터 시작하는 쪽 번호
         * @param x page-local display x coordinate / 쪽 로컬 표시 x 좌표
         * @param y page-local display y coordinate / 쪽 로컬 표시 y 좌표
         * @param zoom current display scale / 현재 표시 배율
         * @return decoded link target / 디코딩한 링크 대상
         * @throws IOException on invalid link data / 링크 자료가 잘못되었을 때
         */
        public Target linkAt(int page, double x, double y, double zoom) throws IOException {
            PdfPageRenderer.Link link = renderer.linkAt(page, x, y, zoom);
            if (link == null) {
                return null;
            }
            if (link.destination != null) {
                return new Target(link.destination.page, link.destination.zoom == null ? 0 : link.destination.zoom.doubleValue(), null);
            }
            return new Target(-1, 0, link.uri.toASCIIString());
        }

        /** Creates an original-size print adapter. / 원본 크기 인쇄 어댑터를 만든다.
         * @return pageable PDF / 쪽 방식 PDF
         */
        public Pageable printBook() {
            return new PdfPrintBook(renderer);
        }

        /** Closes the engine file without releasing the caller's response. / 호출자의 응답을 해제하지 않고 엔진 파일을 닫는다.
         * @throws IOException if the file cannot be closed / 파일을 닫을 수 없을 때
         */
        public void close() throws IOException {
            file.close();
        }
    }
}
