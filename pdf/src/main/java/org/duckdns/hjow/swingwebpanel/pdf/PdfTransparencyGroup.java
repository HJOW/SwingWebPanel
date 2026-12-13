package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;

/** Resolves PDF group options and owns bounded transparent drawing layers. / PDF 그룹 옵션을 해석하고 크기를 제한한 투명 그리기 계층을 소유한다. */
final class PdfTransparencyGroup {
    /** Default appearance group with the page backdrop and cumulative elements. / 쪽 배경과 누적 표시를 사용하는 기본 외형 그룹. */
    static final PdfTransparencyGroup ANNOTATION_DEFAULT = new PdfTransparencyGroup(false, false, null);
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

    /** Resolves an explicitly named bidirectional group space. / 명시한 양방향 그룹 공간을 해석한다.
     * @param resolver current colour resources / 현재 색 리소스
     * @param independent whether this is a page or a detached soft-mask group / 쪽 또는 별도 소프트 마스크 그룹인지 여부
     * @param offset drawing source position / 그리기 원본 위치
     * @return explicit space or null for inheritance / 명시한 공간, 상속할 경우 null
     * @throws IOException on invalid or unavailable process conversion / 잘못되었거나 사용할 수 없는 프로세스 변환 시
     */
    PdfColorSpace space(PdfColorSpace.Resolver resolver, boolean independent, long offset) throws IOException {
        if (PdfCatalog.missing(colorSpace)) {
            return null;
        }
        // 배경을 상속하는 일반 폼은 부모의 혼합 공간을 사용한다.
        if (!independent && !isolated) {
            throw PdfLexer.error("A non-isolated PDF form declares a blending colour space", offset);
        }
        PdfColorSpace space = resolver.read(colorSpace).blendingSpace();
        if (space == null) {
            throw PdfLexer.error("Invalid or non-invertible PDF group blending colour space", offset);
        }
        // 혼합 공간은 모든 프로세스 채널에 독립된 단위 구간을 사용한다.
        for (int i = 0; i < space.ranges.length; i += 2) {
            if (space.ranges[i] != 0 || space.ranges[i + 1] != 1) {
                throw PdfLexer.error("PDF blending colour space requires unit component intervals", offset);
            }
        }
        return space;
    }

    /** Opens a layer clipped to its geometry and parent canvas. / 영역과 상위 캔버스에 맞춰 자른 계층을 연다.
     * @param parent original page-space canvas / 원래 쪽 공간 그리기 대상
     * @param clip effective form clip in page space / 쪽 공간의 적용 폼 클립
     * @param surface current parent raster, or null for an independent elementary mark / 상위의 현재 래스터, 독립 기본 표시이면 null
     * @param parentLayer parent's transparency layer when present / 상위 투명도 계층이 있을 경우 해당 계층
     * @param isolated whether to start with a transparent backdrop / 투명 배경에서 시작할지 여부
     * @param knockout whether each element replaces earlier group paint inside its shape / 각 요소가 모양 내부의 이전 그룹 표시를 교체할지 여부
     * @param requestedSpace explicit blending space, or null to inherit / 명시 혼합 공간, 상속하려면 null
     * @param content shared page budget / 공유 쪽 한도
     * @param offset drawing source position / 그리기 원본 위치
     * @return layer, or null when fully clipped / 계층, 전부 잘리면 null
     * @throws IOException on excessive layer work, memory or cancellation / 계층 작업·메모리 한도 초과 또는 작업 중단 시
     */
    static Layer open(Graphics2D parent, Shape clip, BufferedImage surface, Layer parentLayer, boolean isolated, boolean knockout,
            PdfColorSpace requestedSpace, PdfContent content, long offset) throws IOException {
        return open(parent, clip, surface, parentLayer, isolated, knockout, requestedSpace, false, null, content, offset);
    }

    /** Opens a bounded layer with an optional alpha-only group calculation. / 알파만 쓰는 그룹 계산을 선택할 수 있는 제한 계층을 연다.
     * @param parent original page-space canvas / 원래 쪽 공간 그리기 대상
     * @param clip effective layer clip / 계층에 적용할 클립
     * @param surface current parent raster, if applicable / 해당하는 경우 상위의 현재 래스터
     * @param parentLayer optional parent transparency layer / 선택 상위 투명도 계층
     * @param isolated whether to start with a transparent backdrop / 투명 배경에서 시작할지 여부
     * @param knockout whether objects replace earlier paint inside their shape / 객체의 모양 안에서 앞선 표시를 교체할지 여부
     * @param requestedSpace explicit blending space or null to inherit / 명시 혼합 공간 또는 상속 시 null
     * @param alphaMask whether the resulting colour is unused by an alpha mask / 알파 마스크가 결과 색을 쓰지 않는지 여부
     * @param backdrop optional opaque mask backdrop in the layer's process space / 계층 프로세스 공간의 선택 불투명 마스크 배경
     * @param content shared page budget / 공유 쪽 한도
     * @param offset drawing source position / 그리기 원본 위치
     * @return allocated layer, or null when fully clipped / 할당한 계층, 전부 잘리면 null
     * @throws IOException on excessive layer work, memory or cancellation / 계층 작업·메모리 한도 초과 또는 중단 시
     */
    static Layer open(Graphics2D parent, Shape clip, BufferedImage surface, Layer parentLayer, boolean isolated, boolean knockout,
            PdfColorSpace requestedSpace, boolean alphaMask, double[] backdrop, PdfContent content, long offset) throws IOException {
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
        boolean alphaOnly = alphaMask || parentLayer != null && parentLayer.alphaOnly;
        boolean copyBackdrop = !alphaOnly && !isolated && (backdrop != null || !fromInitial || parentLayer.initial != null);
        boolean trackShape = knockout || parentLayer != null && parentLayer.tracksShape();
        PdfColorSpace space = alphaOnly ? PdfDeviceColor.RGB : requestedSpace != null ? requestedSpace
                : parentLayer == null ? PdfDeviceColor.RGB : parentLayer.colorSpace;
        boolean process = space != PdfDeviceColor.RGB;
        boolean trackAlpha = alphaOnly || copyBackdrop || trackShape || process;
        long bytes = (4L + (copyBackdrop ? 4 : 0) + (trackAlpha ? 4 : 0) + (trackShape ? 4 : 0)
                + (process ? 4 : 0) + (process && copyBackdrop ? 4 : 0)) * pixels;
        content.chargeImage(3 * pixels, offset);
        content.beginLayer(bytes, offset);
        // 현재 쪽 좌표의 장치 변환에서 잘린 계층의 픽셀 시작점만 뺀다.
        BufferedImage image = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB);
        int[] initial = null;
        int[] initialComponents = null;
        if (copyBackdrop) {
            if (backdrop != null) {
                initial = new int[(int) pixels];
                Arrays.fill(initial, process ? 0xFF000000 : PdfBlendComposite.pack(1, backdrop));
                if (process) {
                    initialComponents = new int[(int) pixels];
                    Arrays.fill(initialComponents, packProcess(backdrop));
                }
            } else {
                // 녹아웃 상위 그룹에서는 직전 결과 대신 그 그룹이 시작한 배경을 사용한다.
                initial = fromInitial ? parentLayer.snapshot(parentLayer.initial, bounds)
                        : surface.getRGB(bounds.x, bounds.y, bounds.width, bounds.height, null, 0, bounds.width);
                if (process) {
                    initialComponents = parentLayer.snapshot(fromInitial ? parentLayer.initialComponents : parentLayer.components, bounds);
                }
            }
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
        return new Layer(content, image, destination, bounds, bytes, initial, knockout, trackShape, trackAlpha, alphaOnly, space,
                initialComponents);
    }

    /** Packs independent normalized process values into successive bytes. / 독립 정규화 프로세스 값을 연속 바이트로 묶는다.
     * @param values process components / 프로세스 성분
     * @return ordered packed channels / 순서대로 묶은 채널
     */
    private static int packProcess(double[] values) {
        int packed = 0;
        // 낮은 바이트부터 프로세스 성분을 넣는다.
        for (int i = 0; i < values.length; i++) {
            packed |= Math.round(PdfDeviceColor.unit(values[i]) * 255) << (i * 8);
        }
        return packed;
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
        /** Whether only independent alpha and shape have to be evaluated. / 독립 알파와 모양만 계산하면 되는지 여부. */
        final boolean alphaOnly;
        /** Working device colour space inherited by nested groups. / 중첩 그룹이 상속하는 작업 장치 색 공간. */
        private final PdfColorSpace colorSpace;
        /** Packed process channels for spaces other than DeviceRGB. / DeviceRGB 외 공간의 묶은 프로세스 채널. */
        private final int[] components;
        /** Packed process channels of the original backdrop. / 원래 배경의 묶은 프로세스 채널. */
        private final int[] initialComponents;
        /** Source space of a solid mark, when available. / 사용할 수 있는 경우 단색 표시의 원본 공간. */
        PdfColorSpace solidSpace;
        /** Unconverted solid mark components, if available. / 사용할 수 있는 경우 변환하기 전 단색 표시 성분. */
        double[] solidComponents;
        /** Native source space encoded in an elementary mark's paint planes, when applicable. / 기본 표시의 그리기 평면에 부호화한 원본 공간 또는 사용하지 않으면 null. */
        PdfColorSpace rasterSpace;
        /** Secondary plane carrying the K channel of a CMYK mark. / CMYK 표시의 K 채널을 담는 보조 평면. */
        private BufferedImage blackPlane;
        /** Independent shape plane where encoded image alpha represents opacity. / 부호화 이미지 알파가 불투명도를 나타날 때의 독립 모양 평면. */
        private BufferedImage shapePlane;

        /** Records the allocated surface and its coordinate mapping. / 할당한 그리기 대상과 그 좌표 대응을 기록한다.
         * @param content page memory owner / 쪽 메모리 소유자
         * @param image allocated raster / 할당한 래스터
         * @param canvas initialized page-space canvas / 초기화한 쪽 공간 그리기 대상
         * @param bounds layer position in the parent device space / 상위 장치 공간의 계층 위치
         * @param bytes reserve for this raster / 이 래스터에 확보한 바이트
         * @param initial original backdrop or null for a transparent layer / 원래 배경, 투명 계층이면 null
         * @param knockout whether to calculate knockout of earlier marks / 앞선 표시의 녹아웃을 계산할지 여부
         * @param trackShape whether to store group shape as well as alpha / 알파와 함께 그룹 모양도 유지할지 여부
         * @param trackAlpha whether to store each pixel's group alpha separately / 화소별 그룹 알파를 따로 보관할지 여부
         * @param alphaOnly whether colour compositing may be skipped / 색 합성을 생략할 수 있는지 여부
         * @param colorSpace blending process space / 혼합 프로세스 공간
         * @param initialComponents original process components, when used / 사용하는 경우 원래 프로세스 성분
         */
        Layer(PdfContent content, BufferedImage image, Graphics2D canvas, Rectangle bounds, long bytes, int[] initial,
                boolean knockout, boolean trackShape, boolean trackAlpha, boolean alphaOnly, PdfColorSpace colorSpace, int[] initialComponents) {
            this.content = content;
            this.image = image;
            this.canvas = canvas;
            this.bounds = bounds;
            this.bytes = bytes;
            this.initial = initial;
            this.knockout = knockout;
            this.alphaOnly = alphaOnly;
            int pixels = bounds.width * bounds.height;
            this.colorSpace = colorSpace;
            this.initialComponents = initialComponents;
            components = colorSpace == PdfDeviceColor.RGB ? null
                    : initialComponents == null ? new int[pixels] : initialComponents.clone();
            groupAlpha = trackAlpha ? new float[pixels] : null;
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

        /** Reports whether new elements replace previous elements of the layer. / 새 요소가 계층의 앞 요소를 대체하는지 알린다.
         * @return whether this is a knockout group / 녹아웃 그룹인지 여부
         */
        boolean knocksOut() {
            return knockout;
        }

        /** Opens the independent canvas for a fourth process channel. / 네 번째 프로세스 채널을 그릴 독립 캔버스를 연다.
         * @param offset operator position / 연산자 위치
         * @return canvas aligned with the first three process channels / 처음 세 프로세스 채널과 정렬한 캔버스
         * @throws IOException on work or memory limit / 작업 또는 메모리 한도 초과 시
         */
        Graphics2D openBlackPlane(long offset) throws IOException {
            blackPlane = allocatePlane(offset);
            return planeCanvas(blackPlane);
        }

        /** Opens a shape plane without the soft opacity encoded in the colour planes. / 색 평면에 부호화한 소프트 불투명도를 제외한 모양 평면을 연다.
         * @param offset operator position / 연산자 위치
         * @return canvas aligned with the colour channels / 색 채널과 정렬한 캔버스
         * @throws IOException on work or memory limit / 작업 또는 메모리 한도 초과 시
         */
        Graphics2D openShapePlane(long offset) throws IOException {
            shapePlane = allocatePlane(offset);
            return planeCanvas(shapePlane);
        }

        /** Allocates a supplemental image under the shared layer budget. / 공유 계층 한도 안에서 보조 이미지를 할당한다.
         * @param offset operator position / 연산자 위치
         * @return allocated ARGB plane / 할당한 ARGB 평면
         * @throws IOException on work or memory limit / 작업 또는 메모리 한도 초과 시
         */
        private BufferedImage allocatePlane(long offset) throws IOException {
            long pixels = (long) bounds.width * bounds.height;
            content.chargeImage(pixels, offset);
            content.beginLayer(4 * pixels, offset);
            return new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB);
        }

        /** Creates a paint context aligned to the primary image plane. / 기본 이미지 평면과 정렬한 그리기 문맥을 만든다.
         * @param plane secondary raster / 보조 래스터
         * @return prepared context / 준비한 문맥
         */
        private Graphics2D planeCanvas(BufferedImage plane) {
            Graphics2D target = plane.createGraphics();
            target.setRenderingHints(canvas.getRenderingHints());
            target.setTransform(canvas.getTransform());
            target.setClip(canvas.getClip());
            return target;
        }

        /** Copies part of the group's original backdrop for a nested non-isolated group. / 중첩 비고립 그룹에 제공할 그룹의 원래 배경 일부를 복사한다.
         * @param source backdrop pixels or their packed process channels / 배경 화소 또는 묶은 프로세스 채널
         * @param subset rectangle in this layer's device space / 이 계층 장치 공간의 하위 사각형
         * @return exact straight-ARGB backdrop subset / 정확한 비사전 곱 ARGB 배경 하위 영역
         * @throws IOException on cancellation / 작업 중단 시
         */
        private int[] snapshot(int[] source, Rectangle subset) throws IOException {
            int[] copy = new int[subset.width * subset.height];
            // 중첩 계층이 요구하는 장치 사각형의 행만 가져온다.
            for (int y = 0; y < subset.height; y++) {
                PdfInput.checkInterrupted();
                System.arraycopy(source, (subset.y + y) * bounds.width + subset.x, copy, y * subset.width, subset.width);
            }
            return copy;
        }

        /** Composites an elementary mark or child group into this tracked layer. / 기본 표시 또는 하위 그룹을 이 추적 계층 안으로 합성한다.
         * @param mark source layer in the local device coordinate system / 지역 장치 좌표계의 원본 계층
         * @param mode blend mode of the source object / 원본 객체의 혼합 모드
         * @param opacity opacity constant of the source object / 원본 객체의 상수 불투명도
         * @param alphaIsShape whether the opacity constant also affects the effective shape / 불투명도 상수가 적용 모양에도 영향을 주는지 여부
         * @param mask optional soft-mask samples in the mark's device space / 표시 장치 공간의 선택 소프트 마스크 샘플
         * @param offset drawing source position / 그리기 원본 위치
         * @throws IOException on excessive work or cancellation / 과도한 작업 또는 작업 중단 시
         */
        private void composite(Layer mark, PdfBlendMode mode, float opacity, boolean alphaIsShape, PdfSoftMask.Samples mask,
                long offset) throws IOException {
            Rectangle area = mark.bounds.intersection(new Rectangle(bounds.width, bounds.height));
            if (area.isEmpty()) {
                return;
            }
            content.chargeImage((long) (alphaOnly ? 1 : colorSpace.components) * area.width * area.height, offset);
            BlendPixel pixel = alphaOnly ? null : new BlendPixel(mode, mark);
            int[] destination = pixels();
            int[] incoming = mark.pixels();
            int[] intrinsicShape = mark.shapePlane == null ? null : pixels(mark.shapePlane);
            // 원본이 덮는 행과 열에서 실제 합성 알파와 독립 그룹 알파를 각각 갱신한다.
            for (int y = area.y; y < area.y + area.height; y++) {
                PdfInput.checkInterrupted();
                int sourceY = y - mark.bounds.y;
                int firstColumn = area.x - mark.bounds.x;
                int input = sourceY * mark.bounds.width + firstColumn;
                int output = y * bounds.width + area.x;
                // 현재 배경에는 초기 배경과 이미 적용한 그룹 객체들이 포함된다.
                for (int x = 0; x < area.width; x++, input++, output++) {
                    int front = incoming[input];
                    double frontAlpha = mark.groupAlpha == null ? (front >>> 24) / 255.0 : mark.groupAlpha[input];
                    double frontShape = mark.groupShape != null ? mark.groupShape[input]
                            : intrinsicShape != null ? (intrinsicShape[input] >>> 24) / 255.0 : frontAlpha;
                    double factor = mask == null ? opacity : opacity * mask.at(firstColumn + x, sourceY);
                    double shape = alphaIsShape ? frontShape * factor : frontShape;
                    if (shape == 0) {
                        continue;
                    }
                    double weight = Math.min(shape, frontAlpha * factor);
                    if (groupShape != null) {
                        groupShape[output] += (float) ((1 - groupShape[output]) * shape);
                    }
                    // 알파 마스크를 만드는 그룹에는 색상 혼합이나 초기 색 변환이 필요하지 않다.
                    if (pixel == null) {
                        double retained = 1 - (knockout ? shape : weight);
                        groupAlpha[output] = (float) (groupAlpha[output] * retained + weight);
                    } else {
                        destination[output] = pixel.compose(front, input, destination[output], output, shape, weight);
                    }
                }
            }
        }

        /** Blends straight samples while keeping initial backdrop, current result, opacity and shape distinct. / 초기 배경, 현재 결과, 불투명도 및 모양을 따로 유지하며 비사전 곱 샘플을 혼합한다. */
        private final class BlendPixel {
            /** Blend mode of the incoming object. / 들어오는 객체의 혼합 모드. */
            private final PdfBlendMode mode;
            /** Raster and optional native colour samples belonging to the supplied mark. / 제공한 표시의 래스터와 선택 원본 색 성분. */
            private final Layer mark;
            /** Actual source colour space for the raster samples. / 래스터 샘플의 실제 원본 색 공간. */
            private final PdfColorSpace frontSpace;
            /** Raster of the fourth component when present. / 네 번째 색 성분이 있는 경우 그 래스터. */
            private final int[] black;
            /** Scratch components of the source object. / 원본 객체의 작업 성분. */
            private final double[] source = new double[colorSpace.components];
            /** Source colour before conversion and bounds adjustment. / 변환과 범위 보정 전 원본 색. */
            private final double[] supplied = new double[4];
            /** Intermediate sRGB when two different process spaces need a conversion. / 다른 프로세스 공간끼리 변환할 때의 중간 sRGB. */
            private final double[] rgb = new double[3];
            /** Scratch components of the current or initial backdrop. / 현재 또는 초기 배경의 작업 성분. */
            private final double[] backdrop = new double[colorSpace.components];
            /** Scratch components of the colour blend. / 색 혼합 결과의 작업 성분. */
            private final double[] result = new double[colorSpace.components];
            /** Indicates whether the last variable source colour has been cached. / 마지막 가변 원본 색을 캐시했는지 여부. */
            private boolean sourceKnown;
            /** Last packed source colour, with alpha omitted. / 알파를 제외한 마지막 묶은 원본 색. */
            private int lastSource;

            /** Fixes the compositing mode for the incoming object. / 들어오는 객체의 합성 모드를 지정한다.
             * @param mode incoming blend mode / 들어오는 혼합 모드
             * @param mark incoming object / 들어오는 객체
             * @throws PdfException on an unavailable process transform / 프로세스 변환을 사용할 수 없을 때
             */
            BlendPixel(PdfBlendMode mode, Layer mark) throws PdfException {
                this.mode = mode;
                this.mark = mark;
                frontSpace = mark.rasterSpace == null ? mark.colorSpace : mark.rasterSpace;
                black = mark.blackPlane == null ? null : pixels(mark.blackPlane);
                if (mark.solidSpace != null) {
                    convert(mark.solidSpace, mark.solidComponents, colorSpace, source, rgb);
                }
            }

            /** Updates group shape and alpha and computes the new straight-ARGB pixel. / 그룹 모양과 알파를 갱신하고 새 비사전 곱 ARGB 화소를 계산한다.
             * @param front source pixel / 원본 화소
             * @param sourceIndex position in the source raster / 원본 래스터의 위치
             * @param back immediate backdrop pixel / 직전 배경 화소
             * @param index position in the group raster / 그룹 래스터의 위치
             * @param shape effective source shape / 적용 원본 모양
             * @param weight effective source alpha / 적용 원본 알파
             * @return new accumulated pixel value / 새 누적 화소 값
             * @throws PdfException on an unavailable process transform / 프로세스 변환을 사용할 수 없을 때
             */
            int compose(int front, int sourceIndex, int back, int index, double shape, double weight) throws PdfException {
                int original = initial == null ? 0 : initial[index];
                double base = (original >>> 24) / 255.0;
                double own = groupAlpha[index];
                double current = own + (1 - own) * base;
                // 단색 외의 표시만 장치 화소마다 색을 읽는다.
                if (mark.solidSpace == null) {
                    int key = mark.components == null ? front & 0xFFFFFF : mark.components[sourceIndex];
                    if (black != null) {
                        key |= (black[sourceIndex] & 0xFF0000) << 8;
                    }
                    if (!sourceKnown || key != lastSource) {
                        if (mark.rasterSpace == null) {
                            readComponents(front, mark.components, sourceIndex, frontSpace.components, supplied);
                        } else {
                            PdfBlendComposite.unpack(front, supplied);
                            supplied[3] = (key >>> 24) / 255.0;
                        }
                        convert(frontSpace, supplied, colorSpace, source, rgb);
                        sourceKnown = true;
                        lastSource = key;
                    }
                }
                if (!knockout) {
                    readComponents(back, components, index, colorSpace.components, backdrop);
                    double alpha = mode.composite(backdrop, source, current, weight, colorSpace.components == 4, result);
                    groupAlpha[index] = (float) (weight + (1 - weight) * own);
                    return writePixel(alpha, result, index);
                }
                // 녹아웃은 먼저 원래 배경에 모양 1로 합성하고 실제 모양 비율로 직전 결과를 덮는다.
                readComponents(original, initialComponents, index, colorSpace.components, backdrop);
                double alpha = mode.composite(backdrop, source, base, weight / shape, colorSpace.components == 4, result);
                double oldWeight = (1 - shape) * current;
                double newWeight = shape * alpha;
                double full = oldWeight + newWeight;
                groupAlpha[index] = (float) ((1 - shape) * own + weight);
                if (full == 0) {
                    return 0;
                }
                readComponents(back, components, index, colorSpace.components, backdrop);
                // 기존 결과와 모양 1의 결과를 실제 모양으로 사전 곱 평균한다.
                for (int i = 0; i < result.length; i++) {
                    result[i] = (oldWeight * backdrop[i] + newWeight * result[i]) / full;
                }
                return writePixel(full, result, index);
            }
        }

        /** Converts directly within a process family or through the bounded display space. / 프로세스 계열 내에서 직접 변환하거나 경계를 적용한 표시 공간을 거친다.
         * @param from source process space / 원본 프로세스 공간
         * @param source source components / 원본 성분
         * @param to destination process space / 대상 프로세스 공간
         * @param result result components / 결과 성분
         * @param rgb scratch triplet / 작업용 세 성분
         * @throws PdfException if a transform is unavailable / 변환을 사용할 수 없을 때
         */
        private static void convert(PdfColorSpace from, double[] source, PdfColorSpace to, double[] result, double[] rgb)
                throws PdfException {
            // 같은 보정과 장치 공간의 성분을 RGB를 거치지 않고 보존한다.
            if (from.sameSpace(to)) {
                System.arraycopy(source, 0, result, 0, to.components);
            } else if (from instanceof PdfDeviceColor && to instanceof PdfDeviceColor) {
                ((PdfDeviceColor) from).convert(source, (PdfDeviceColor) to, result);
            } else {
                from.toRgb(source, rgb);
                to.fromRgb(rgb, result);
            }
        }

        /** Reads normalized colour samples from RGB or packed process storage. / RGB 또는 묶은 프로세스 저장소에서 정규화한 색 샘플을 읽는다.
         * @param pixel straight ARGB sample / 비사전 곱 ARGB 샘플
         * @param packed process data, or null when absent / 프로세스 데이터, 없으면 null
         * @param index sample position / 샘플 위치
         * @param count process component count / 프로세스 성분 개수
         * @param result destination components / 대상 성분
         */
        private static void readComponents(int pixel, int[] packed, int index, int count, double[] result) {
            if (count == 3 && packed == null) {
                PdfBlendComposite.unpack(pixel, result);
                return;
            }
            int value = packed == null ? 0 : packed[index];
            // 최하위 바이트부터 프로세스 성분 순서로 저장한다.
            for (int i = 0; i < count; i++, value >>>= 8) {
                result[i] = (value & 255) / 255.0;
            }
        }

        /** Stores blended process values and returns the associated raster pixel. / 혼합한 프로세스 값을 저장하고 대응하는 래스터 화소를 반환한다.
         * @param alpha straight pixel alpha / 비사전 곱 화소 알파
         * @param values blended colour components / 혼합한 색 성분
         * @param index raster position / 래스터 위치
         * @return encoded ARGB or alpha-only sample / 부호화한 ARGB 또는 알파 샘플
         */
        private int writePixel(double alpha, double[] values, int index) {
            if (components == null) {
                return PdfBlendComposite.pack(alpha, values);
            }
            // 색은 별도 공간에 보존하고 Java2D 표면에는 알파를 유지한다.
            components[index] = packProcess(values);
            return Math.round(PdfDeviceColor.unit(alpha) * 255) << 24;
        }

        /** Removes the initial backdrop's premultiplied contribution from the group result. / 그룹 결과에서 초기 배경의 사전 곱 기여를 제거한다.
         * @throws IOException on cancellation / 작업 중단 시
         */
        private void removeBackdrop() throws IOException {
            int[] output = pixels();
            double[] backdrop = new double[colorSpace.components];
            double[] result = new double[colorSpace.components];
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
                    readComponents(initial[index], initialComponents, index, colorSpace.components, backdrop);
                    readComponents(output[index], components, index, colorSpace.components, result);
                    double accumulated = own + retained;
                    // 사전 곱 결과에서 남은 배경 성분을 뺀 뒤 그룹 알파로 나눈다.
                    for (int i = 0; i < result.length; i++) {
                        result[i] = (accumulated * result[i] - retained * backdrop[i]) / own;
                    }
                    output[index] = writePixel(own, result, index);
                }
            }
        }

        /** Accesses this layer's straight-ARGB integer storage. / 이 계층의 비사전 곱 ARGB 정수 저장소를 반환한다.
         * @return contiguous pixel array in the local device space / 지역 장치 공간의 연속 화소 배열
         */
        private int[] pixels() {
            return pixels(image);
        }

        /** Accesses straight-ARGB storage shared by the paint planes. / 그리기 평면이 사용하는 비사전 곱 ARGB 저장소를 반환한다.
         * @param plane image for one set of channels / 채널 묶음 하나의 이미지
         * @return contiguous pixel array / 연속 화소 배열
         */
        private static int[] pixels(BufferedImage plane) {
            return ((DataBufferInt) plane.getRaster().getDataBuffer()).getData();
        }

        /** Paints the group result exactly once with the caller's outer transparency. / 호출자가 지정한 외부 투명도로 그룹 결과를 한 번만 그린다.
         * @param parent destination canvas / 대상 캔버스
         * @param parentLayer tracked or isolated parent layer, if any / 추적 또는 고립 상위 계층이 있으면 해당 계층
         * @param mode outer blend mode / 외부 혼합 모드
         * @param alpha outer opacity / 외부 불투명도
         * @param alphaIsShape whether the alpha constant also modifies shape / 알파 상수가 모양도 바꾸는지 여부
         * @param mask optional outer soft mask / 선택 외부 소프트 마스크
         * @param offset drawing source position / 그리기 원본 위치
         * @throws IOException on excessive work or cancellation / 과도한 작업 또는 작업 중단 시
         */
        void paint(Graphics2D parent, Layer parentLayer, PdfBlendMode mode, float alpha, boolean alphaIsShape, PdfSoftMask.Samples mask,
                long offset) throws IOException {
            if (initial != null) {
                removeBackdrop();
            }
            if (parentLayer != null && parentLayer.tracksAlpha()) {
                parentLayer.composite(this, mode, alpha, alphaIsShape, mask, offset);
                return;
            }
            if (components != null) {
                convertOutput(offset);
            }
            if (mask != null) {
                applyMask(mask, offset);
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

        /** Converts this group's independent alpha or colour into a stored byte mask. / 이 그룹의 독립 알파 또는 색을 저장 바이트 마스크로 바꾼다.
         * @param mask source mask transfer parameters / 원본 마스크 전달 함수 매개변수
         * @param backdrop optional opaque luminosity backdrop / 선택 불투명 명도 배경
         * @param outside default sample for unpainted pixels / 그리지 않은 화소의 기본 샘플
         * @param offset drawing source position / 그리기 원본 위치
         * @throws IOException on transfer error, cancellation or work limit / 전달 함수 오류·중단 또는 작업 한도 초과 시
         */
        void mapMask(PdfSoftMask mask, double[] backdrop, int outside, long offset) throws IOException {
            int[] values = pixels();
            int work = mask.transfer == null ? 1 : mask.transfer.work();
            content.chargeImage((long) values.length * (work + (mask.luminosity ? colorSpace.work() : 0)), offset);
            double[] scratch = new double[1];
            double[] color = mask.luminosity ? new double[colorSpace.components] : null;
            long previous = Long.MIN_VALUE;
            int previousValue = outside;
            // 변환에 사용한 ARGB 표면을 그대로 재사용해 마스크 값만 기록한다.
            for (int y = 0; y < bounds.height; y++) {
                PdfInput.checkInterrupted();
                int index = y * bounds.width;
                // 그룹의 알파나 최종 색의 명도를 전달 함수의 입력으로 사용한다.
                for (int x = 0; x < bounds.width; x++, index++) {
                    double alpha = groupAlpha == null ? (values[index] >>> 24) / 255.0 : groupAlpha[index];
                    if (alpha == 0) {
                        values[index] = outside;
                    } else {
                        long key = (long) Float.floatToIntBits((float) alpha) << 32;
                        if (mask.luminosity) {
                            key |= (components == null ? values[index] & 0xFFFFFF : components[index]) & 0xFFFFFFFFL;
                        }
                        // 일정한 색 구간에서는 색 관리와 전달 함수를 한 번만 계산한다.
                        if (key == previous) {
                            values[index] = previousValue;
                            continue;
                        }
                        double scalar = alpha;
                        if (mask.luminosity) {
                            readComponents(values[index], components, index, color.length, color);
                            if (initial == null && alpha < 1) {
                                // 고립 그룹의 색에만 마지막 불투명 BC 합성이 남아 있다.
                                for (int i = 0; i < color.length; i++) {
                                    color[i] = alpha * color[i] + (1 - alpha) * backdrop[i];
                                }
                            }
                            scalar = colorSpace.luminosity(color);
                        }
                        previous = key;
                        previousValue = mask.sample(scalar, scratch);
                        values[index] = previousValue;
                    }
                }
            }
        }

        /** Returns a converted mask sample in this layer's parent device coordinates. / 이 계층의 상위 장치 좌표에서 변환한 마스크 샘플을 반환한다.
         * @param x parent raster column / 상위 래스터 열
         * @param y parent raster row / 상위 래스터 행
         * @param outside default scalar for pixels outside this layer / 계층 밖 화소의 기본 스칼라
         * @return unsigned selected mask byte / 선택한 부호 없는 마스크 바이트
         */
        int maskSample(int x, int y, int outside) {
            return bounds.contains(x, y) ? pixels()[(y - bounds.y) * bounds.width + x - bounds.x] : outside;
        }

        /** Applies a scalar mask to straight-ARGB pixels when no tracked destination is used. / 추적 대상이 없을 때 비사전 곱 ARGB 화소에 스칼라 마스크를 적용한다.
         * @param mask mask aligned with this layer / 이 계층에 맞춰 정렬한 마스크
         * @param offset operator source position / 연산자 원본 위치
         * @throws IOException on work limit or cancellation / 작업 한도 초과 또는 중단 시
         */
        private void applyMask(PdfSoftMask.Samples mask, long offset) throws IOException {
            int[] argb = pixels();
            content.chargeImage(argb.length, offset);
            // 색 성분을 그대로 유지하고 최종 합성에 사용할 알파만 비례 조정한다.
            for (int y = 0; y < bounds.height; y++) {
                PdfInput.checkInterrupted();
                int index = y * bounds.width;
                // 마스크 샘플은 이 계층의 지역 좌표와 대응한다.
                for (int x = 0; x < bounds.width; x++, index++) {
                    int sample = argb[index];
                    int alpha = (int) Math.round((sample >>> 24) * mask.at(x, y));
                    argb[index] = alpha << 24 | sample & 0xFFFFFF;
                }
            }
        }

        /** Converts a finished process group into straight sRGB for display. / 완성한 프로세스 그룹을 표시할 비사전 곱 sRGB로 변환한다.
         * @param offset drawing source position / 그리기 원본 위치
         * @throws IOException on excessive work or cancellation / 과도한 작업 또는 작업 중단 시
         */
        private void convertOutput(long offset) throws IOException {
            int[] output = pixels();
            double[] values = new double[colorSpace.components];
            double[] rgb = new double[3];
            content.chargeImage((long) output.length * colorSpace.components, offset);
            boolean converted = false;
            int previous = 0;
            // 최상위 색 변환만 실제 RGB 표면에 기록한다.
            for (int y = 0; y < bounds.height; y++) {
                PdfInput.checkInterrupted();
                int index = y * bounds.width;
                // 각 화소의 원래 알파는 그대로 두고 색만 표시 공간으로 바꾼다.
                for (int x = 0; x < bounds.width; x++, index++) {
                    int sample = components[index];
                    if (!converted || sample != previous) {
                        readComponents(output[index], components, index, values.length, values);
                        colorSpace.toRgb(values, rgb);
                        converted = true;
                        previous = sample;
                    }
                    output[index] = PdfBlendComposite.pack(groupAlpha[index], rgb);
                }
            }
        }

        /** Releases the canvas and the layer allowance. / 캔버스와 계층 한도를 해제한다. */
        void dispose() {
            canvas.dispose();
            image.flush();
            if (blackPlane != null) {
                blackPlane.flush();
                content.endLayer(4L * bounds.width * bounds.height);
            }
            if (shapePlane != null) {
                shapePlane.flush();
                content.endLayer(4L * bounds.width * bounds.height);
            }
            content.endLayer(bytes);
        }
    }
}
