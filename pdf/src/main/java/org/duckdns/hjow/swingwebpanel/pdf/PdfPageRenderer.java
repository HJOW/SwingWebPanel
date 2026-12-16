package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Locale;

/** Sets up a bounded Java2D page raster in PDF user space. / PDF 사용자 공간을 사용하는 제한된 Java2D 쪽 이미지를 구성한다. */
final class PdfPageRenderer {

    /** Draws a single PDF page on a configured graphics target. / 설정된 그래픽 그리기 대상에 PDF 한 쪽을 그린다. */
    interface Painter {
        /** Paints the page and may read its operator stream synchronously. / 쪽을 그리고 필요하면 연산자 스트림을 동기로 읽는다.
         * @param canvas graphics in PDF user space, owned by the renderer / 렌더러가 소유하는 PDF 사용자 공간 그래픽
         * @param surface backing page raster / 쪽의 실제 그리기 래스터
         * @param content content reader for this page / 쪽의 콘텐츠 해석기
         * @param page page geometry and dictionary / 쪽 영역과 사전
         * @throws IOException on decoding or render failure / 해석 또는 그리기 실패 시
         */
        void paint(Graphics2D canvas, BufferedImage surface, PdfContent content, PdfCatalog.Page page) throws IOException;
    }

    /** Activation information for a clickable link in a displayed page. / 표시 쪽의 클릭 가능한 링크 활성화 정보. */
    static final class Link {
        /** Optional internal destination. / 선택 내부 목적지. */
        final PdfNavigation.Destination destination;
        /** Optional external URI with click coordinates applied. / 클릭 좌표를 적용한 선택 외부 URI. */
        final URI uri;

        /** Creates a fixed navigation description for a hit. / 선택한 영역의 고정 이동 설명을 만든다.
         * @param destination optional local navigation destination / 선택 로컬 이동 목적지
         * @param uri optional external URI / 선택 외부 URI
         */
        Link(PdfNavigation.Destination destination, URI uri) {
            this.destination = destination;
            this.uri = uri;
        }
    }

    /** Longest supported dimension of a single page raster. / 하나의 쪽 이미지에 지원하는 최대 변 길이. */
    private static final int MAX_SIDE = 16384;
    /** Absolute pixel budget of a single target raster. / 단일 출력 이미지의 절대 화소 예산. */
    private static final long MAX_PIXELS = 4L * 1024 * 1024;

    /** Open document supporting page data and stream reads. / 쪽 정보와 스트림을 읽을 열린 문서. */
    private final PdfFile file;
    /** Local outline configuration for every render of this document. / 이 문서의 모든 렌더링에 적용하는 외곽선 구성. */
    private final PdfFallbackFonts fallbackFonts;
    /** Metadata already resolved from the page tree. / 쪽 트리에서 이미 해석한 메타데이터. */
    private final PdfCatalog catalog;
    /** Cached page annotations and navigation geometry. / 캐시에 보관하는 쪽 주석과 이동 영역. */
    private final PdfAnnotations annotations;

    /** Creates a renderer after loading the PDF page tree. / PDF 쪽 트리를 읽고 렌더러를 만든다.
     * @param file open PDF document / 열린 PDF 문서
     * @throws IOException if catalog or page tree loading fails / 카탈로그나 쪽 트리 읽기 실패 시
     */
    PdfPageRenderer(PdfFile file) throws IOException {
        this(file, PdfFallbackFonts.EMPTY);
    }

    /** Loads the page tree and keeps the host's fallback configuration. / 쪽 트리를 읽고 호스트의 대체 글꼴 구성을 보관한다.
     * @param file open PDF document / 열린 PDF 문서
     * @param fallbackFonts fallback fonts selected for this document / 이 문서에 선택한 대체 글꼴
     * @throws IOException if catalog or page tree loading fails / 카탈로그나 쪽 트리 읽기 실패 시
     */
    PdfPageRenderer(PdfFile file, PdfFallbackFonts fallbackFonts) throws IOException {
        this.file = file;
        this.fallbackFonts = fallbackFonts;
        this.catalog = new PdfCatalog(file);
        this.annotations = new PdfAnnotations(file, catalog);
    }

    /** Returns the renderer's document page count. / 렌더러가 읽은 문서의 쪽 수를 반환한다.
     * @return number of document pages / 문서 쪽 수
     */
    int pageCount() {
        return catalog.pages().size();
    }

    /** Returns the shared catalog for viewport geometry and document navigation. / 뷰포트 영역과 문서 이동에 사용하는 공용 카탈로그를 반환한다.
     * @return resolved catalog / 해석한 카탈로그
     */
    PdfCatalog catalog() {
        return catalog;
    }

    /** Finds an active PDF link at a point relative to the displayed raster. / 표시 래스터 기준 점에서 활성 PDF 링크를 찾는다.
     * @param pageIndex zero-based PDF page index / 0부터 시작하는 PDF 쪽 번호
     * @param x horizontal distance from the page's displayed left edge / 표시 쪽 왼쪽에서 떨어진 가로 거리
     * @param y vertical distance from the page's displayed top edge / 표시 쪽 위에서 떨어진 세로 거리
     * @param zoom visible page zoom in pixels per point / 가시 쪽의 포인트당 화소 확대율
     * @return link activation description, or null outside an active link / 링크 활성화 설명 또는 활성 링크 밖이면 null
     * @throws IOException on reference or optional-content errors / 참조 또는 선택 콘텐츠 오류 시
     */
    Link linkAt(int pageIndex, double x, double y, double zoom) throws IOException {
        PdfCatalog.Page page = catalog.pages().get(pageIndex);
        AffineTransform mapping = transform(page.cropBox, page.rotation, zoom * page.userUnit);
        try {
            Point2D point = mapping.inverseTransform(new Point2D.Double(x, y), null);
            PdfOptionalContent optional = new PdfOptionalContent(file, catalog.entries().get("OCProperties"), zoom,
                    Locale.getDefault(), PdfOptionalContent.Event.VIEW);
            PdfAnnotations.Annotation hit = annotations.linkAt(pageIndex, point.getX(), point.getY(), zoom, optional);
            return hit == null ? null : new Link(hit.target.destination, hit.activatedUri(point, page.rotation, zoom));
        } catch (NoninvertibleTransformException e) {
            return null;
        }
    }

    /** Extracts a page's text in content order without creating an output raster. / 출력 래스터를 만들지 않고 콘텐츠 순서로 쪽 텍스트를 추출한다.
     * @param pageIndex zero-based page index / 0부터 시작하는 쪽 번호
     * @return extracted page text / 추출한 쪽 텍스트
     * @throws IOException if page text cannot be read or processing is interrupted / 쪽 텍스트 읽기 실패 또는 처리 중단 시
     */
    String extractText(int pageIndex) throws IOException {
        PdfCatalog.Page page = catalog.pages().get(pageIndex);
        PdfContent content = new PdfContent(file);
        PdfOptionalContent optional = new PdfOptionalContent(file, catalog.entries().get("OCProperties"), 1,
                Locale.getDefault(), PdfOptionalContent.Event.VIEW);
        PdfColorSpace.Resolver colors = new PdfColorSpace.Resolver(file, page.resources);
        PdfTextExtraction extraction = new PdfTextExtraction();
        PdfGraphics graphics = new PdfGraphics(file, content, page.resources, optional, colors, extraction);
        content.page(page.dictionary.get("Contents"), graphics);
        graphics.finish();
        return extraction.text();
    }

    /** Renders a page's supported PDF drawing commands onto an RGB image. / 페이지에서 지원하는 PDF 그리기 명령을 RGB 이미지로 렌더링한다.
     * @param pageIndex zero-based page index / 0부터 시작하는 쪽 번호
     * @param zoom output pixels per point / 포인트당 출력 화소 수
     * @return page image / 쪽 이미지
     * @throws IOException if rendering fails or was cancelled / 그리기 실패 또는 중단 시
     */
    BufferedImage render(int pageIndex, double zoom) throws IOException {
        return render(pageIndex, zoom, Locale.getDefault(), PdfOptionalContent.Event.VIEW);
    }

    /** Renders page content with usage rules for the specified display or output event. / 지정한 보기 또는 출력 이벤트의 용도 규칙으로 쪽 콘텐츠를 그린다.
     * @param pageIndex zero-based page index / 0부터 시작하는 쪽 번호
     * @param zoom output pixels per point / 포인트당 출력 화소 수
     * @param locale viewer locale / 뷰어 로케일
     * @param event view, print or export usage event / 보기·인쇄·내보내기 용도 이벤트
     * @return opaque page image / 불투명 쪽 이미지
     * @throws IOException if rendering fails or was cancelled / 그리기 실패 또는 중단 시
     */
    BufferedImage render(final int pageIndex, final double zoom, final Locale locale, final PdfOptionalContent.Event event) throws IOException {
        return render(pageIndex, zoom, new Painter() {
            /** Reads the page drawing operators. / 쪽 그리기 연산자를 읽는다.
             * @param canvas page-space drawing target / 쪽 공간 그리기 대상
             * @param surface backing page raster / 쪽의 실제 그리기 래스터
             * @param content content reader for this page / 쪽의 콘텐츠 해석기
             * @param page source page / 원본 쪽
             * @throws IOException if painting fails / 그리기 실패 시
             */
            public void paint(Graphics2D canvas, BufferedImage surface, PdfContent content, PdfCatalog.Page page) throws IOException {
                PdfOptionalContent optional = new PdfOptionalContent(file, catalog.entries().get("OCProperties"), zoom, locale, event);
                PdfTransparencyGroup group = PdfTransparencyGroup.read(file, page.dictionary.get("Group"), 0);
                PdfColorSpace.Resolver colors = new PdfColorSpace.Resolver(file, page.resources);
                PdfColorSpace space = group == null ? null : group.space(colors, true, 0);
                // 암시적 RGB 쪽 합성에는 Java2D의 기본 투명 래스터를 사용한다.
                if (group == null || !group.knockout && (space == null || space == PdfDeviceColor.RGB)) {
                    paintPage(canvas, surface, null, content, page, optional, colors);
                } else {
                    PdfTransparencyGroup.Layer layer = PdfTransparencyGroup.open(canvas, canvas.getClip(), surface, null, true,
                            group.knockout, space, content, 0);
                    if (layer != null) {
                        try {
                            paintPage(layer.canvas, layer.image, layer, content, page, optional, colors);
                            layer.paint(canvas, null, PdfBlendMode.NORMAL, 1, false, null, 0);
                        } finally {
                            layer.dispose();
                        }
                    }
                }
                paintAnnotations(canvas, surface, content, page, pageIndex, zoom, optional, colors, event);
            }
        });
    }

    /** Renders normal annotations after the complete page has been composited. / 완성한 쪽을 합성한 뒤 보통 주석을 그린다.
     * @param canvas page-space canvas / 쪽 공간 그리기 대상
     * @param surface backing raster / 실제 래스터
     * @param content page content and rendering budgets / 쪽 콘텐츠와 그리기 예산
     * @param page page geometry and resources / 쪽 영역과 리소스
     * @param pageIndex zero-based page index / 0부터 시작하는 쪽 번호
     * @param zoom viewing magnification / 보기 확대율
     * @param optional optional-content configuration / 선택 콘텐츠 설정
     * @param colors page colour resolver / 쪽 색 해석기
     * @param event view, print or export event / 보기·인쇄·내보내기 이벤트
     * @throws IOException on input failure, cancellation or work limit exhaustion / 입력 오류·중단 또는 작업 한도 소진 시
     */
    private void paintAnnotations(Graphics2D canvas, BufferedImage surface, PdfContent content, PdfCatalog.Page page, int pageIndex,
            double zoom, PdfOptionalContent optional, PdfColorSpace.Resolver colors, PdfOptionalContent.Event event) throws IOException {
        List<PdfAnnotations.Annotation> entries;
        try {
            entries = annotations.page(pageIndex);
        } catch (PdfException e) {
            if (e.getKind() == PdfException.Kind.INVALID_FORMAT) {
                return;
            }
            throw e;
        }
        if (entries.isEmpty()) {
            return;
        }
        PdfGraphics graphics = new PdfGraphics(file, canvas, surface, null, content, page.resources, optional, colors);
        // 쪽 콘텐츠와 앞서 합성한 주석을 배경으로 하여 주석 순서대로 그린다.
        for (PdfAnnotations.Annotation annotation : entries) {
            PdfInput.checkInterrupted();
            try {
                if (annotation.visible(event, optional)) {
                    PdfFile.Indirect appearance = annotations.normalAppearance(annotation);
                    AffineTransform placement = annotation.placement(page.rotation, zoom, event);
                    if (appearance != null) {
                        graphics.paintAnnotation(appearance, annotation.rectangle, placement);
                    } else if (PdfCatalog.missing(file.resolve(annotation.entries.get("AP")))) {
                        PdfAnnotationFallback.paint(canvas, file, annotation, placement);
                    }
                }
            } catch (PdfException e) {
                if (e.getKind() != PdfException.Kind.INVALID_FORMAT && e.getKind() != PdfException.Kind.UNSUPPORTED_FEATURE) {
                    throw e;
                }
            }
        }
    }

    /** Runs the page operator stream in its prepared isolated scope. / 준비한 고립 범위에서 쪽 연산자 스트림을 실행한다.
     * @param canvas page-space drawing target / 쪽 공간 그리기 대상
     * @param surface backing output raster / 실제 출력 래스터
     * @param layer optional tracked page group / 선택 추적 쪽 그룹
     * @param content page work and operator dispatcher / 쪽 작업 한도와 연산자 해석기
     * @param page page resources and dictionaries / 쪽 리소스와 사전
     * @param optional optional-content render configuration / 선택 콘텐츠 렌더 설정
     * @param colors shared page colour resolver / 공유 쪽 색 해석기
     * @throws IOException on content or drawing errors / 콘텐츠 또는 그리기 오류 시
     */
    private void paintPage(Graphics2D canvas, BufferedImage surface, PdfTransparencyGroup.Layer layer, PdfContent content,
            PdfCatalog.Page page, PdfOptionalContent optional, PdfColorSpace.Resolver colors) throws IOException {
        PdfGraphics graphics = new PdfGraphics(file, canvas, surface, layer, content, page.resources, optional, colors);
        content.page(page.dictionary.get("Contents"), graphics);
        graphics.finish();
    }

    /** Paints a page at the requested scale after accounting for crop, rotation and user units. / 표시 영역과 회전, 사용자 단위를 적용해 지정 배율로 쪽을 그린다.
     * @param pageIndex zero-based page index / 0부터 시작하는 쪽 번호
     * @param zoom positive finite output pixels per point / 양의 유한한 포인트당 출력 화소 수
     * @param painter page drawing callback / 쪽 그리기 콜백
     * @return opaque RGB page image / 불투명 RGB 쪽 이미지
     * @throws IOException on cancellation, decoding failure or excessive raster size / 중단·해석 실패·이미지 크기 한도 초과 시
     */
    BufferedImage render(int pageIndex, double zoom, Painter painter) throws IOException {
        PdfInput.checkInterrupted();
        if (!(zoom > 0) || Double.isInfinite(zoom)) {
            throw new IllegalArgumentException("PDF zoom must be positive and finite");
        }
        PdfCatalog.Page page = catalog.pages().get(pageIndex);
        PdfCatalog.Box crop = page.cropBox;
        double scale = zoom * page.userUnit;
        double width = (crop.right - crop.left) * scale;
        double height = (crop.top - crop.bottom) * scale;
        boolean swapped = page.rotation == 90 || page.rotation == 270;
        int rasterWidth = dimension(swapped ? height : width);
        int rasterHeight = dimension(swapped ? width : height);
        // 기본 출력은 화소당 4바이트다. 쪽 래스터 외에 글꼴·디코딩과 별도로 제한한 계층이 사용할 힙을 남긴다.
        if ((long) rasterWidth * rasterHeight > pixelLimit()) {
            throw PdfLexer.limit("PDF page raster exceeds its pixel budget", 0);
        }
        BufferedImage image = new BufferedImage(rasterWidth, rasterHeight, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D canvas = image.createGraphics();
        try {
            canvas.setClip(0, 0, rasterWidth, rasterHeight);
            canvas.transform(transform(crop, page.rotation, scale));
            canvas.clip(new Rectangle2D.Double(crop.left, crop.bottom, crop.right - crop.left, crop.top - crop.bottom));
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            canvas.setColor(Color.BLACK);
            painter.paint(canvas, image, new PdfContent(file, fallbackFonts), page);
            // 쪽 그룹 안의 혼합을 모두 끝낸 다음에 출력 매체의 흰색을 뒤에 넣는다.
            canvas.setTransform(new AffineTransform());
            canvas.setClip(null);
            canvas.setComposite(AlphaComposite.DstOver);
            canvas.setColor(Color.WHITE);
            canvas.fillRect(0, 0, rasterWidth, rasterHeight);
            return image;
        } catch (PdfBlendComposite.Abort abort) {
            image.flush();
            throw abort.failure;
        } finally {
            canvas.dispose();
        }
    }

    /** Returns the largest comfortable sampling zoom for a bounded raster cache. / 제한된 래스터 캐시에 맞는 최대 표본 배율을 반환한다.
     * @param page page geometry / 쪽 영역
     * @param requested requested pixels per point / 요청한 포인트당 화소 수
     * @param pixels caller's pixel allowance / 호출자 화소 한도
     * @return requested scale or a reduced sampling scale / 요청 배율 또는 축소한 표본 배율
     */
    static double fitRaster(PdfCatalog.Page page, double requested, long pixels) {
        double width = (page.cropBox.right - page.cropBox.left) * page.userUnit;
        double height = (page.cropBox.top - page.cropBox.bottom) * page.userUnit;
        double budget = Math.min(pixels, pixelLimit());
        // 정수 올림으로 추가되는 한두 줄이 예산을 넘지 않도록 여유를 두고 배율을 낮춘다.
        double scale = Math.min((MAX_SIDE - 1) / Math.max(width, height), Math.sqrt((budget * .95) / (width * height)));
        return scale > 0 && scale < requested ? scale : requested;
    }

    /** Returns the page raster pixel budget for the current JVM heap. / 현재 JVM 힙의 쪽 래스터 화소 한도를 반환한다.
     * @return allowed pixel count / 허용 화소 수
     */
    private static long pixelLimit() {
        return Math.min(MAX_PIXELS, Runtime.getRuntime().maxMemory() / 14);
    }

    /** Converts a positive page extent to an integer raster dimension before allocation. / 메모리를 할당하기 전에 양의 쪽 크기를 정수 이미지 크기로 바꾼다.
     * @param size extent in pixels / 화소 단위의 크기
     * @return bounded dimension rounded up / 올림한 제한 크기
     * @throws PdfException if the dimension is empty or excessive / 비어 있거나 크기 한도 초과 시
     */
    private static int dimension(double size) throws PdfException {
        if (!(size > 0) || size > MAX_SIDE) {
            throw PdfLexer.limit("PDF page raster dimension exceeds its limit", 0);
        }
        return (int) Math.ceil(size);
    }

    /** Maps PDF's lower-left coordinates into the rotated raster's upper-left coordinates. / PDF 왼쪽 아래 원점의 좌표를 회전한 이미지의 왼쪽 위 원점에 대응시킨다.
     * @param crop normalized visible PDF rectangle / 정규화한 PDF 표시 사각형
     * @param rotation clockwise page rotation / 시계 방향 쪽 회전
     * @param s device pixels per PDF user-space unit / PDF 사용자 공간 단위당 장치 화소 수
     * @return initial device transform / 초기 장치 좌표 변환
     */
    static AffineTransform transform(PdfCatalog.Box crop, int rotation, double s) {
        switch (rotation) {
            case 90: return new AffineTransform(0, s, s, 0, -s * crop.bottom, -s * crop.left);
            case 180: return new AffineTransform(-s, 0, 0, s, s * crop.right, -s * crop.bottom);
            case 270: return new AffineTransform(0, -s, -s, 0, s * crop.top, s * crop.right);
            default: return new AffineTransform(s, 0, 0, -s, -s * crop.left, s * crop.top);
        }
    }
}
