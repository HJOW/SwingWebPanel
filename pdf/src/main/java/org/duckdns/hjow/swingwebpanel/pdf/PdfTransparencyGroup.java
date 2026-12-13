package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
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

    /** Opens a layer clipped to its geometry and parent canvas. / 영역과 상위 캔버스에 맞춰 자른 계층을 연다.
     * @param parent original page-space canvas / 원래 쪽 공간 그리기 대상
     * @param clip effective form clip in page space / 쪽 공간의 적용 폼 클립
     * @param surface current parent raster, or null for an independent elementary mark / 상위의 현재 래스터, 독립 기본 표시이면 null
     * @param parentLayer parent's transparency layer when present / 상위 투명도 계층이 있을 경우 해당 계층
     * @param isolated whether to start with a transparent backdrop / 투명 배경에서 시작할지 여부
     * @param knockout whether each element replaces earlier group paint inside its shape / 각 요소가 모양 내부의 이전 그룹 표시를 교체할지 여부
     * @param content shared page budget / 공유 쪽 한도
     * @param offset drawing source position / 그리기 원본 위치
     * @return layer, or null when fully clipped / 계층, 전부 잘리면 null
     * @throws IOException on excessive layer work, memory or cancellation / 계층 작업·메모리 한도 초과 또는 작업 중단 시
     */
    static Layer open(Graphics2D parent, Shape clip, BufferedImage surface, Layer parentLayer, boolean isolated, boolean knockout,
            PdfContent content, long offset) throws IOException {
        AffineTransform transform = parent.getTransform();
        Rectangle bounds = transform.createTransformedShape(clip).getBounds();
        Shape parentClip = parent.getClip();
        if (parentClip != null) {
            bounds = bounds.intersection(transform.createTransformedShape(parentClip).getBounds());
        }
        if (surface != null) {
            bounds = bounds.intersection(new Rectangle(surface.getWidth(), surface.getHeight()));
        }
        if (bounds.isEmpty()) {
            return null;
        }
        long pixels = (long) bounds.width * bounds.height;
        boolean fromInitial = parentLayer != null && parentLayer.knockout;
        boolean copyBackdrop = !isolated && (!fromInitial || parentLayer.initial != null);
        boolean trackShape = knockout || parentLayer != null && parentLayer.tracksShape();
        long bytes = (4L + (copyBackdrop ? 4 : 0) + (copyBackdrop || trackShape ? 4 : 0) + (trackShape ? 4 : 0)) * pixels;
        content.chargeImage(3 * pixels, offset);
        content.beginLayer(bytes, offset);
        // 현재 쪽 좌표의 장치 변환에서 잘린 계층의 픽셀 시작점만 뺀다.
        BufferedImage image = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB);
        int[] initial = null;
        if (copyBackdrop) {
            // 녹아웃 상위 그룹에서는 직전 결과 대신 그 그룹이 시작한 배경을 사용한다.
            initial = fromInitial ? parentLayer.snapshot(bounds) : surface.getRGB(bounds.x, bounds.y, bounds.width, bounds.height, null, 0, bounds.width);
            image.setRGB(0, 0, bounds.width, bounds.height, initial, 0, bounds.width);
        }
        Graphics2D destination = image.createGraphics();
        destination.setRenderingHints(parent.getRenderingHints());
        destination.setClip(0, 0, bounds.width, bounds.height);
        destination.translate(-bounds.x, -bounds.y);
        destination.transform(transform);
        destination.clip(clip);
        if (parentClip != null) {
            destination.clip(parentClip);
        }
        return new Layer(content, image, destination, bounds, bytes, initial, knockout, trackShape);
    }

    /** Holds one transparent ARGB layer with its parent-device position. / 상위 장치 위치와 한 장의 투명 ARGB 계층을 보관한다. */
    static final class Layer {
        /** Shared memory accounting owner. / 공유 메모리 한도의 소유자. */
        private final PdfContent content;
        /** Transparent drawing result. / 투명 그리기 결과. */
        final BufferedImage image;
        /** Canvas in the caller's page coordinates. / 호출자의 쪽 좌표를 쓰는 캔버스. */
        final Graphics2D canvas;
        /** Layer rectangle in the parent raster's device space. / 상위 래스터 장치 공간에서의 계층 사각형. */
        private final Rectangle bounds;
        /** Memory allowance held by the layer. / 계층이 유지하는 메모리 몫. */
        private final long bytes;
        /** Initial straight-ARGB backdrop, or null for a transparent layer. / 초기 비사전 곱 ARGB 배경, 투명 계층이면 null. */
        private final int[] initial;
        /** Independent alpha contributed by group marks before the initial backdrop is removed. / 초기 배경을 제거하기 전 그룹 표시의 독립 알파 기여도. */
        private final float[] groupAlpha;
        /** Group's accumulated shape, retained for knockout computations in this scope or a parent. / 현재 또는 상위 범위에서 녹아웃 계산에 유지하는 누적 그룹 모양. */
        private final float[] groupShape;
        /** Whether each new mark knocks out the previous group paint under its shape. / 새 표시가 자신의 모양 아래에 있는 이전 그룹 표시를 지울지 여부. */
        private final boolean knockout;

        /** Records the allocated surface and its coordinate mapping. / 할당한 그리기 대상과 그 좌표 대응을 기록한다.
         * @param content page memory owner / 쪽 메모리 소유자
         * @param image allocated raster / 할당한 래스터
         * @param canvas initialized page-space canvas / 초기화한 쪽 공간 그리기 대상
         * @param bounds layer position in the parent device space / 상위 장치 공간의 계층 위치
         * @param bytes reserve for this raster / 이 래스터에 확보한 바이트
         * @param initial original backdrop or null for a transparent layer / 원래 배경, 투명 계층이면 null
         * @param knockout whether to calculate knockout of earlier marks / 앞선 표시의 녹아웃을 계산할지 여부
         * @param trackShape whether to store group shape as well as alpha / 알파와 함께 그룹 모양도 유지할지 여부
         */
        Layer(PdfContent content, BufferedImage image, Graphics2D canvas, Rectangle bounds, long bytes, int[] initial,
                boolean knockout, boolean trackShape) {
            this.content = content;
            this.image = image;
            this.canvas = canvas;
            this.bounds = bounds;
            this.bytes = bytes;
            this.initial = initial;
            this.knockout = knockout;
            int pixels = bounds.width * bounds.height;
            groupAlpha = initial == null && !trackShape ? null : new float[pixels];
            groupShape = trackShape ? new float[pixels] : null;
        }

        /** Indicates whether this group tracks its own alpha independently from the backdrop. / 이 그룹이 배경과 독립된 알파를 추적하는지 반환한다.
         * @return whether elementary marks must update the group coverage / 기본 표시가 그룹 피복도를 갱신해야 하는지 여부
         */
        boolean tracksAlpha() {
            return groupAlpha != null;
        }

        /** Indicates whether zero-alpha shapes can still affect this group or its ancestors. / 알파가 0인 모양이 이 그룹이나 상위 그룹에 영향을 줄 수 있는지 확인한다.
         * @return whether group shape must be maintained independently / 그룹 모양을 독립적으로 유지해야 하는지 여부
         */
        boolean tracksShape() {
            return groupShape != null;
        }

        /** Copies part of the group's original backdrop for a nested non-isolated group. / 중첩 비고립 그룹에 제공할 그룹의 원래 배경 일부를 복사한다.
         * @param subset rectangle in this layer's device space / 이 계층 장치 공간의 하위 사각형
         * @return exact straight-ARGB backdrop subset / 정확한 비사전 곱 ARGB 배경 하위 영역
         * @throws IOException on cancellation / 작업 중단 시
         */
        private int[] snapshot(Rectangle subset) throws IOException {
            int[] copy = new int[subset.width * subset.height];
            // 중첩 계층이 요구하는 장치 사각형의 행만 가져온다.
            for (int y = 0; y < subset.height; y++) {
                PdfInput.checkInterrupted();
                System.arraycopy(initial, (subset.y + y) * bounds.width + subset.x, copy, y * subset.width, subset.width);
            }
            return copy;
        }

        /** Composites an elementary mark or child group into this tracked layer. / 기본 표시 또는 하위 그룹을 이 추적 계층 안으로 합성한다.
         * @param mark source layer in the local device coordinate system / 지역 장치 좌표계의 원본 계층
         * @param mode blend mode of the source object / 원본 객체의 혼합 모드
         * @param opacity opacity constant of the source object / 원본 객체의 상수 불투명도
         * @param alphaIsShape whether the opacity constant also affects the effective shape / 불투명도 상수가 적용 모양에도 영향을 주는지 여부
         * @param offset drawing source position / 그리기 원본 위치
         * @throws IOException on excessive work or cancellation / 과도한 작업 또는 작업 중단 시
         */
        void composite(Layer mark, PdfBlendMode mode, float opacity, boolean alphaIsShape, long offset) throws IOException {
            Rectangle area = mark.bounds.intersection(new Rectangle(bounds.width, bounds.height));
            if (area.isEmpty()) {
                return;
            }
            content.chargeImage(3L * area.width * area.height, offset);
            BlendPixel pixel = new BlendPixel(mode);
            int[] destination = pixels();
            int[] incoming = mark.pixels();
            // 원본이 덮는 행과 열에서 실제 합성 알파와 독립 그룹 알파를 각각 갱신한다.
            for (int y = area.y; y < area.y + area.height; y++) {
                PdfInput.checkInterrupted();
                int input = (y - mark.bounds.y) * mark.bounds.width + area.x - mark.bounds.x;
                int output = y * bounds.width + area.x;
                // 현재 배경에는 초기 배경과 이미 적용한 그룹 객체들이 포함된다.
                for (int x = 0; x < area.width; x++, input++, output++) {
                    int front = incoming[input];
                    double frontAlpha = (front >>> 24) / 255.0;
                    double frontShape = mark.groupShape == null ? frontAlpha : mark.groupShape[input];
                    double shape = alphaIsShape ? frontShape * opacity : frontShape;
                    if (shape == 0) {
                        continue;
                    }
                    double weight = Math.min(shape, frontAlpha * opacity);
                    destination[output] = pixel.compose(front, destination[output], output, shape, weight);
                }
            }
        }

        /** Blends straight samples while keeping initial backdrop, current result, opacity and shape distinct. / 초기 배경, 현재 결과, 불투명도 및 모양을 따로 유지하며 비사전 곱 샘플을 혼합한다. */
        private final class BlendPixel {
            /** Blend mode of the incoming object. / 들어오는 객체의 혼합 모드. */
            private final PdfBlendMode mode;
            /** Scratch components of the source object. / 원본 객체의 작업 성분. */
            private final double[] source = new double[3];
            /** Scratch components of the current or initial backdrop. / 현재 또는 초기 배경의 작업 성분. */
            private final double[] backdrop = new double[3];
            /** Scratch components of the colour blend. / 색 혼합 결과의 작업 성분. */
            private final double[] result = new double[3];

            /** Fixes the compositing mode for the incoming object. / 들어오는 객체의 합성 모드를 지정한다.
             * @param mode incoming blend mode / 들어오는 혼합 모드
             */
            BlendPixel(PdfBlendMode mode) {
                this.mode = mode;
            }

            /** Updates group shape and alpha and computes the new straight-ARGB pixel. / 그룹 모양과 알파를 갱신하고 새 비사전 곱 ARGB 화소를 계산한다.
             * @param front source pixel / 원본 화소
             * @param back immediate backdrop pixel / 직전 배경 화소
             * @param index position in the group raster / 그룹 래스터의 위치
             * @param shape effective source shape / 적용 원본 모양
             * @param weight effective source alpha / 적용 원본 알파
             * @return new accumulated pixel value / 새 누적 화소 값
             */
            int compose(int front, int back, int index, double shape, double weight) {
                if (groupShape != null) {
                    groupShape[index] += (float) ((1 - groupShape[index]) * shape);
                }
                int original = initial == null ? 0 : initial[index];
                double base = (original >>> 24) / 255.0;
                double own = groupAlpha[index];
                double current = own + (1 - own) * base;
                PdfBlendComposite.unpack(front, source);
                if (!knockout) {
                    PdfBlendComposite.unpack(back, backdrop);
                    double alpha = mode.composite(backdrop, source, current, weight, false, result);
                    groupAlpha[index] = (float) (weight + (1 - weight) * own);
                    return PdfBlendComposite.pack(alpha, result);
                }
                // 녹아웃은 먼저 원래 배경에 모양 1로 합성하고 실제 모양 비율로 직전 결과를 덮는다.
                PdfBlendComposite.unpack(original, backdrop);
                double alpha = mode.composite(backdrop, source, base, weight / shape, false, result);
                double oldWeight = (1 - shape) * current;
                double newWeight = shape * alpha;
                double full = oldWeight + newWeight;
                groupAlpha[index] = (float) ((1 - shape) * own + weight);
                if (full == 0) {
                    return 0;
                }
                PdfBlendComposite.unpack(back, backdrop);
                // 기존 결과와 모양 1의 결과를 실제 모양으로 사전 곱 평균한다.
                for (int i = 0; i < result.length; i++) {
                    result[i] = (oldWeight * backdrop[i] + newWeight * result[i]) / full;
                }
                return PdfBlendComposite.pack(full, result);
            }
        }

        /** Removes the initial backdrop's premultiplied contribution from the group result. / 그룹 결과에서 초기 배경의 사전 곱 기여를 제거한다.
         * @throws IOException on cancellation / 작업 중단 시
         */
        private void removeBackdrop() throws IOException {
            int[] output = pixels();
            double[] backdrop = new double[3];
            double[] result = new double[3];
            // 최종 그룹 이미지의 각 행을 원래 배경과 별개의 색 및 알파로 바꾼다.
            for (int y = 0; y < bounds.height; y++) {
                PdfInput.checkInterrupted();
                int index = y * bounds.width;
                // 원래 배경 알파는 그룹 알파로 가리지 않은 부분에만 남아 있다.
                for (int x = 0; x < bounds.width; x++, index++) {
                    double own = groupAlpha[index];
                    if (own == 0) {
                        output[index] = 0;
                        continue;
                    }
                    double retained = (initial[index] >>> 24) * ((1 - own) / 255.0);
                    PdfBlendComposite.unpack(initial[index], backdrop);
                    PdfBlendComposite.unpack(output[index], result);
                    double accumulated = own + retained;
                    // 사전 곱 결과에서 남은 배경 성분을 뺀 뒤 그룹 알파로 나눈다.
                    for (int i = 0; i < result.length; i++) {
                        result[i] = (accumulated * result[i] - retained * backdrop[i]) / own;
                    }
                    output[index] = PdfBlendComposite.pack(own, result);
                }
            }
        }

        /** Accesses this layer's straight-ARGB integer storage. / 이 계층의 비사전 곱 ARGB 정수 저장소를 반환한다.
         * @return contiguous pixel array in the local device space / 지역 장치 공간의 연속 화소 배열
         */
        private int[] pixels() {
            return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        }

        /** Paints the group result exactly once with the caller's outer transparency. / 호출자가 지정한 외부 투명도로 그룹 결과를 한 번만 그린다.
         * @param parent destination canvas / 대상 캔버스
         * @param parentLayer tracked or isolated parent layer, if any / 추적 또는 고립 상위 계층이 있으면 해당 계층
         * @param mode outer blend mode / 외부 혼합 모드
         * @param alpha outer opacity / 외부 불투명도
         * @param alphaIsShape whether the alpha constant also modifies shape / 알파 상수가 모양도 바꾸는지 여부
         * @param offset drawing source position / 그리기 원본 위치
         * @throws IOException on excessive work or cancellation / 과도한 작업 또는 작업 중단 시
         */
        void paint(Graphics2D parent, Layer parentLayer, PdfBlendMode mode, float alpha, boolean alphaIsShape, long offset) throws IOException {
            if (initial != null) {
                removeBackdrop();
            }
            if (parentLayer != null && parentLayer.tracksAlpha()) {
                parentLayer.composite(this, mode, alpha, alphaIsShape, offset);
                return;
            }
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
