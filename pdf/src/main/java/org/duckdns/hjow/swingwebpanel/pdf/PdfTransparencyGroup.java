package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Map;

/** Resolves PDF group options and owns bounded transparent drawing layers. / PDF 그룹 옵션을 해석하고 크기를 제한한 투명 그리기 계층을 소유한다. */
final class PdfTransparencyGroup {
    /** Whether the group begins on a transparent backdrop. / 그룹이 투명 배경에서 시작하는지 여부. */
    final boolean isolated;
    /** Whether each mark removes preceding marks from its shape. / 각 표시가 해당 모양의 앞선 표시를 제거하는지 여부. */
    final boolean knockout;
    /** An optional process colour space declaration. / 선택 프로세스 색 공간 선언. */
    final PdfObject colorSpace;

    /** Records the resolved group flags and colour space entry. / 해석한 그룹 플래그와 색 공간 항목을 기록한다.
     * @param isolated isolation flag / 고립 플래그
     * @param knockout knockout flag / 녹아웃 플래그
     * @param colorSpace optional blending colour space / 선택 혼합 색 공간
     */
    private PdfTransparencyGroup(boolean isolated, boolean knockout, PdfObject colorSpace) {
        this.isolated = isolated;
        this.knockout = knockout;
        this.colorSpace = colorSpace;
    }

    /** Resolves Group attributes on a page or form. / 쪽 또는 폼의 Group 속성을 해석한다.
     * @param file open document / 열린 문서
     * @param entry reference or direct Group dictionary / 참조 또는 직접 Group 사전
     * @param offset drawing source position / 그리기 원본 위치
     * @return attributes, or null for an ordinary form or implicit page group / 속성, 일반 폼 또는 암시적 쪽 그룹이면 null
     * @throws IOException on invalid group attributes or references / 그룹 속성 또는 참조 오류 시
     */
    static PdfTransparencyGroup read(PdfFile file, PdfObject entry, long offset) throws IOException {
        PdfObject definition = file.resolve(entry);
        if (PdfCatalog.missing(definition)) {
            return null;
        }
        Map<String, PdfObject> attributes = PdfCatalog.dictionary(definition, "Group");
        PdfObject subtype = file.resolve(attributes.get("S"));
        if (subtype == null || subtype.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Missing PDF group subtype", offset);
        }
        if (!"Transparency".equals(subtype.name())) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF group subtype /" + subtype.name());
        }
        boolean isolated = flag(file.resolve(attributes.get("I")), "I", offset);
        boolean knockout = flag(file.resolve(attributes.get("K")), "K", offset);
        return new PdfTransparencyGroup(isolated, knockout, file.resolve(attributes.get("CS")));
    }

    /** Reads an optional boolean attribute with the false default. / 생략하면 false인 논리 속성을 읽는다.
     * @param value resolved PDF value / 해석한 PDF 값
     * @param key attribute name / 속성 이름
     * @param offset drawing source position / 그리기 원본 위치
     * @return declared flag / 선언한 플래그
     * @throws PdfException on a non-boolean value / 논리 값이 아닐 때
     */
    private static boolean flag(PdfObject value, String key, long offset) throws PdfException {
        if (PdfCatalog.missing(value)) {
            return false;
        }
        if (value.type != PdfObject.Type.BOOLEAN) {
            throw PdfLexer.error("PDF transparency group " + key + " must be a boolean", offset);
        }
        return value.booleanValue();
    }

    /** Opens a transparent layer clipped to the form and its parent canvas. / 폼과 상위 캔버스에 맞춰 자른 투명 계층을 연다.
     * @param parent original page-space canvas / 원래 쪽 공간 그리기 대상
     * @param clip effective form clip in page space / 쪽 공간의 적용 폼 클립
     * @param content shared page budget / 공유 쪽 한도
     * @param offset drawing source position / 그리기 원본 위치
     * @return layer, or null when fully clipped / 계층, 전부 잘리면 null
     * @throws IOException on excessive layer work, memory or cancellation / 계층 작업·메모리 한도 초과 또는 작업 중단 시
     */
    static Layer open(Graphics2D parent, Shape clip, PdfContent content, long offset) throws IOException {
        AffineTransform transform = parent.getTransform();
        Rectangle bounds = transform.createTransformedShape(clip).getBounds();
        Shape parentClip = parent.getClip();
        if (parentClip != null) {
            bounds = bounds.intersection(transform.createTransformedShape(parentClip).getBounds());
        }
        if (bounds.isEmpty()) {
            return null;
        }
        long pixels = (long) bounds.width * bounds.height;
        content.chargeImage(3 * pixels, offset);
        content.beginLayer(4 * pixels, offset);
        // 현재 쪽 좌표의 장치 변환에서 잘린 계층의 픽셀 시작점만 뺀다.
        BufferedImage image = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D destination = image.createGraphics();
        destination.setRenderingHints(parent.getRenderingHints());
        destination.setClip(0, 0, bounds.width, bounds.height);
        destination.translate(-bounds.x, -bounds.y);
        destination.transform(transform);
        destination.clip(clip);
        if (parentClip != null) {
            destination.clip(parentClip);
        }
        return new Layer(content, image, destination, bounds, 4 * pixels);
    }

    /** Holds one transparent ARGB layer with its parent-device position. / 상위 장치 위치와 한 장의 투명 ARGB 계층을 보관한다. */
    static final class Layer {
        /** Shared memory accounting owner. / 공유 메모리 한도의 소유자. */
        private final PdfContent content;
        /** Transparent drawing result. / 투명 그리기 결과. */
        private final BufferedImage image;
        /** Canvas in the caller's page coordinates. / 호출자의 쪽 좌표를 쓰는 캔버스. */
        final Graphics2D canvas;
        /** Layer rectangle in the parent raster's device space. / 상위 래스터 장치 공간에서의 계층 사각형. */
        private final Rectangle bounds;
        /** Memory allowance held by the layer. / 계층이 유지하는 메모리 몫. */
        private final long bytes;

        /** Records the allocated surface and its coordinate mapping. / 할당한 그리기 대상과 그 좌표 대응을 기록한다.
         * @param content page memory owner / 쪽 메모리 소유자
         * @param image allocated raster / 할당한 래스터
         * @param canvas initialized page-space canvas / 초기화한 쪽 공간 그리기 대상
         * @param bounds layer position in the parent device space / 상위 장치 공간의 계층 위치
         * @param bytes reserve for this raster / 이 래스터에 확보한 바이트
         */
        Layer(PdfContent content, BufferedImage image, Graphics2D canvas, Rectangle bounds, long bytes) {
            this.content = content;
            this.image = image;
            this.canvas = canvas;
            this.bounds = bounds;
            this.bytes = bytes;
        }

        /** Paints the group result exactly once with the caller's outer transparency. / 호출자가 지정한 외부 투명도로 그룹 결과를 한 번만 그린다.
         * @param parent destination canvas / 대상 캔버스
         * @param mode outer blend mode / 외부 혼합 모드
         * @param alpha outer opacity / 외부 불투명도
         * @param offset drawing source position / 그리기 원본 위치
         */
        void paint(Graphics2D parent, PdfBlendMode mode, float alpha, long offset) {
            Graphics2D target = (Graphics2D) parent.create();
            try {
                target.setTransform(new AffineTransform());
                target.setComposite(PdfBlendComposite.create(mode, alpha, content, offset));
                target.drawImage(image, bounds.x, bounds.y, null);
            } finally {
                target.dispose();
            }
        }

        /** Releases the canvas and the layer allowance. / 캔버스와 계층 한도를 해제한다. */
        void dispose() {
            canvas.dispose();
            image.flush();
            content.endLayer(bytes);
        }
    }
}
