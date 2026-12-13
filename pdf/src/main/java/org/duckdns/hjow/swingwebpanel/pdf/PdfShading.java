package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.util.Map;

/** Rasterizes PDF shading in device space. / 장치 공간에서 PDF 음영을 그린다. */
final class PdfShading {

    /** Side length of the reusable shading raster buffer. / 재사용할 음영 래스터 버퍼의 한 변 길이. */
    private static final int TILE = 96;
    /** Coordinate magnitude supported in a shading geometry. / 음영 영역에서 지원하는 좌표 크기. */
    private static final double MAX_COORDINATE = 1.0E9;
    /** Default function-based coordinate domain. / 기본 함수 기반 좌표 정의역. */
    private static final double[] UNIT_BOX = { 0, 1, 0, 1 };
    /** Default scalar shading parameter domain. / 기본 단일 음영 매개변수 정의역. */
    private static final double[] UNIT_INTERVAL = { 0, 1 };
    /** Default transform from function coordinates into shading space. / 함수 좌표에서 음영 공간으로의 기본 변환. */
    private static final double[] IDENTITY = { 1, 0, 0, 1, 0, 0 };

    /** Maps coordinates to colour components or function inputs. / 좌표를 색 성분 또는 함수 입력에 대응시킨다. */
    interface Geometry {
        /** Maps a shading point to sample inputs. / 음영 점을 샘플 입력에 대응시킨다.
         * @param x horizontal sample coordinate / 가로 샘플 좌표
         * @param y vertical sample coordinate / 세로 샘플 좌표
         * @param inputs storage for function inputs / 함수 입력을 저장할 공간
         * @return true when the point is painted / 해당 점을 칠하면 true
         */
        boolean map(double x, double y, double[] inputs);
    }

    /** Geometry in its own coordinate space. / 자체 좌표 공간의 영역. */
    private final Geometry geometry;
    /** Optional curved mesh to subdivide at paint time. / 그릴 때 분할할 선택 곡면 메시. */
    private final PdfPatchMesh patches;
    /** Transform from geometry coordinates into shading coordinates. / 영역 좌표에서 음영 좌표로의 변환. */
    private final AffineTransform geometryMatrix;
    /** Optional BBox in shading target coordinates. / 음영 대상 좌표의 선택 BBox. */
    private final Rectangle2D box;
    /** Optional finite geometry extent before the geometry matrix. / 영역 행렬을 적용하기 전의 선택 유한 범위. */
    private final Rectangle2D extent;
    /** Colour function or per-component functions. / 색 함수 또는 성분별 함수. */
    private final PdfShadingFunctions functions;
    /** Space in which the functions produce components. / 함수에서 생성하는 성분의 색 공간. */
    private final PdfColorSpace colors;
    /** Background colour used in a pattern, if supplied. / 제공한 경우 패턴에서 쓰는 배경 색. */
    private final Color background;
    /** Number of coordinates supplied to the shade function. / 음영 함수에 제공할 좌표 수. */
    private final int inputCount;
    /** Whether to sample four points per output pixel. / 출력 화소마다 네 점을 평가할지 여부. */
    private final boolean antialias;
    /** Estimated per-sample lookup work beyond ordinary coordinate mapping. / 일반 좌표 변환 외에 들어가는 샘플당 추정 조회 작업량. */
    private final int lookupWork;

    /** Installs validated shading fields and geometry. / 검증한 음영 항목과 영역을 설치한다.
     * @param geometry mapping from position to function coordinates / 위치에서 함수 좌표로의 매핑
     * @param patches curved mesh to subdivide or null / 분할할 곡면 메시 또는 null
     * @param geometryMatrix map from geometry to shading target coordinates / 영역에서 음영 대상 좌표로의 변환
     * @param box shading bounding box or null / 음영 경계 상자 또는 null
     * @param extent finite geometry extent or null / 유한한 영역 범위 또는 null
     * @param functions optional colour functions / 선택 색 함수
     * @param colors output colour space / 출력 색 공간
     * @param background optional pattern background colour / 선택 패턴 배경 색
     * @param inputCount number of geometry coordinates / 영역 좌표의 수
     * @param antialias use four samples for each pixel if requested / 요청했으면 화소마다 샘플 네 개 사용
     * @param lookupWork additional cost of locating each sample / 각 샘플을 찾는 데 추가로 들어가는 비용
     */
    private PdfShading(Geometry geometry, PdfPatchMesh patches, AffineTransform geometryMatrix, Rectangle2D box, Rectangle2D extent,
            PdfShadingFunctions functions, PdfColorSpace colors, Color background, int inputCount, boolean antialias, int lookupWork) {
        this.geometry = geometry;
        this.patches = patches;
        this.geometryMatrix = geometryMatrix;
        this.box = box;
        this.extent = extent;
        this.functions = functions;
        this.colors = colors;
        this.background = background;
        this.inputCount = inputCount;
        this.antialias = antialias;
        this.lookupWork = lookupWork;
    }

    /** Reads a shading resource in the current content stream's colour namespace. / 현재 콘텐츠 스트림의 색 이름 범위에서 음영 리소스를 읽는다.
     * @param file open PDF / 열린 PDF
     * @param content common page work budget / 공용 쪽 작업 예산
     * @param colorResolver effective colour resource resolver / 적용할 색 리소스 해석기
     * @param value shading dictionary or reference / 음영 사전 또는 참조
     * @param offset source operator offset / 원본 연산자 오프셋
     * @return prepared shading / 준비한 음영
     * @throws IOException on malformed or unsupported shading / 잘못되거나 미지원 음영 시
     */
    static PdfShading read(PdfFile file, PdfContent content, PdfColorSpace.Resolver colorResolver, PdfObject value, long offset)
            throws IOException {
        Map<String, PdfObject> entries = PdfCatalog.dictionary(file.resolve(value), "Shading");
        PdfObject type = file.resolve(entries.get("ShadingType"));
        if (type == null || type.type != PdfObject.Type.INTEGER) {
            throw PdfLexer.error("Expected integer PDF ShadingType", offset);
        }
        long kind = type.integerValue();
        if (kind < 1 || kind > 7) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF shading type " + kind);
        }
        PdfColorSpace colors = colorResolver.read(entries.get("ColorSpace"));
        PdfObject function = entries.get("Function");
        boolean parametric = kind <= 3 || !PdfCatalog.missing(file.resolve(function));
        if (colors instanceof PdfPattern.Space || (parametric && colors instanceof PdfIndexedColor)) {
            throw PdfLexer.error("Invalid PDF shading colour space", offset);
        }
        boolean antialias = flag(file.resolve(entries.get("AntiAlias")), "AntiAlias", offset);
        Rectangle2D box = bounds(file, entries.get("BBox"));
        PdfObject backdrop = file.resolve(entries.get("Background"));
        Color background = PdfCatalog.missing(backdrop) ? null
                : colors.rgb(PdfColorSpace.numbers(file, backdrop, "shading Background", colors.components, null));
        if (kind >= 4) {
            PdfIndexedColor indexed = colors instanceof PdfIndexedColor ? (PdfIndexedColor) colors : null;
            PdfMeshStream stream = new PdfMeshStream(file, content, value, entries, kind != 5, parametric ? 1 : colors.components,
                    indexed, offset);
            PdfShadingFunctions functions = parametric ? PdfShadingFunctions.read(file, function, stream.domain(), colors.components) : null;
            PdfColorSpace output = indexed == null ? colors : indexed.base();
            int inputs = parametric ? 1 : output.components;
            // 곡면의 분할 간격은 실제 그리기의 장치 배율을 알 때 선택한다.
            if (kind >= 6) {
                PdfPatchMesh patches = PdfPatchMesh.read(stream, kind == 7, offset);
                return new PdfShading(null, patches, new AffineTransform(), box, patches.extent, functions, output, background, inputs,
                        antialias, 0);
            }
            int columns = kind == 5 ? PdfMeshStream.positiveInteger(file, entries, "VerticesPerRow", offset) : 0;
            PdfTriangleMesh mesh = PdfTriangleMesh.read(stream, columns, content, offset);
            return new PdfShading(mesh, null, new AffineTransform(), box, mesh.extent, functions, output, background, inputs, antialias,
                    mesh.work);
        }
        if (kind == 1) {
            double[] domain = PdfColorSpace.numbers(file, entries.get("Domain"), "shading Domain", 4, UNIT_BOX);
            if (domain[0] > domain[1] || domain[2] > domain[3]) {
                throw PdfLexer.error("Reversed PDF function shading Domain", offset);
            }
            Rectangle2D extent = rectangle(domain[0], domain[2], domain[1], domain[3], offset);
            AffineTransform matrix = new AffineTransform(geometryNumbers(file, entries.get("Matrix"), "shading Matrix", 6, IDENTITY, offset));
            PdfShadingFunctions functions = PdfShadingFunctions.read(file, function, domain, colors.components);
            return new PdfShading(new FunctionGeometry(domain), null, matrix, box, extent, functions, colors, background, 2, antialias, 0);
        }
        double[] domain = PdfColorSpace.numbers(file, entries.get("Domain"), "shading Domain", 2, UNIT_INTERVAL);
        double[] sorted = { Math.min(domain[0], domain[1]), Math.max(domain[0], domain[1]) };
        double[] coordinates = geometryNumbers(file, entries.get("Coords"), "shading Coords", kind == 2 ? 4 : 6, null, offset);
        boolean[] extend = extend(file, entries.get("Extend"), offset);
        Geometry geometry = kind == 2 ? new AxisGeometry(coordinates, domain, extend, offset)
                : new RadialGeometry(coordinates, domain, extend, offset);
        PdfShadingFunctions functions = PdfShadingFunctions.read(file, function, sorted, colors.components);
        return new PdfShading(geometry, null, new AffineTransform(), box, null, functions, colors, background, 1, antialias, 0);
    }

    /** Reports a native process space for sampled shading output. / 샘플링한 음영 출력의 원래 프로세스 공간을 반환한다.
     * @return space for native sampling or null / 원래 샘플링 공간 또는 null
     */
    PdfColorSpace processSpace() {
        return PdfProcessPaint.processSpace(colors);
    }

    /** Renders within the caller's clipping region and opacity. / 호출자의 자르기 범위와 불투명도 안에서 렌더링한다.
     * @param canvas initial page-space canvas with applied clip / 자르기를 적용한 초기 쪽 공간 그리기 대상
     * @param content shared page work budget / 쪽 공용 작업 예산
     * @param toPage map from shading target coordinates into the page / 음영 대상 좌표에서 쪽으로의 변환
     * @param composite composition of output shading samples / 출력 음영 샘플의 합성 방식
     * @param inPattern whether the shading background is available / 음영 배경을 적용할 패턴인지 여부
     * @param shadeOpacity internal alpha before adding the shading over a pattern background / 패턴 배경에 음영을 올리기 전 내부 알파
     * @param plane display, primary or black colour plane / 표시·기본·검정 색 평면
     * @param offset source operator offset / 원본 연산자 오프셋
     * @throws IOException when a pixel evaluation fails or exhausts its budget / 화소 평가 실패 또는 예산 초과 시
     */
    void paint(Graphics2D canvas, PdfContent content, AffineTransform toPage, Composite composite, boolean inPattern, float shadeOpacity,
            int plane, long offset) throws IOException {
        AffineTransform geometryToPage = new AffineTransform(toPage);
        geometryToPage.concatenate(geometryMatrix);
        Graphics2D target = (Graphics2D) canvas.create();
        try {
            AffineTransform pixelsToGeometry = inverse(target.getTransform(), geometryToPage);
            if (pixelsToGeometry == null) {
                return;
            }
            AffineTransform geometryToPixels = target.getTransform();
            geometryToPixels.concatenate(geometryToPage);
            Color backdrop = inPattern ? background : null;
            AffineTransform pixelsToShading = null;
            if (box != null) {
                if (backdrop == null) {
                    target.clip(toPage.createTransformedShape(box));
                } else {
                    pixelsToShading = inverse(target.getTransform(), toPage);
                }
            }
            Rectangle geometryBounds = null;
            if (extent != null && backdrop == null) {
                if (extent.isEmpty()) {
                    return;
                }
                // 경계 샘플은 영역 해석기가 판단하고 래스터 영역만 바깥쪽 장치 경계로 줄인다.
                geometryBounds = geometryToPixels.createTransformedShape(extent).getBounds();
            }
            target.setTransform(new AffineTransform());
            Rectangle bounds = target.getClipBounds();
            if (bounds == null) {
                return;
            }
            if (geometryBounds != null) {
                bounds = bounds.intersection(geometryBounds);
            }
            if (bounds.isEmpty()) {
                return;
            }
            Geometry prepared = geometry;
            int sampleWork = lookupWork;
            if (patches != null) {
                PdfTriangleMesh mesh = patches.tessellate(geometryToPixels, content, offset);
                prepared = mesh;
                sampleWork = mesh.work;
            }
            int functionWork = functions == null ? 0 : functions.work;
            int cost = (sampleWork + functionWork + colors.work()) * (antialias ? 4 : 1);
            content.chargeShading((long) bounds.width * bounds.height, cost, offset);
            target.setComposite(composite);
            raster(target, bounds, prepared, pixelsToGeometry, pixelsToShading, backdrop, shadeOpacity, plane);
        } finally {
            target.dispose();
        }
    }

    /** Renders shaded image tiles without allocating a full page-sized intermediate. / 쪽 크기의 중간 이미지를 만들지 않고 음영 이미지 타일을 그린다.
     * @param target canvas using device coordinates / 장치 좌표를 쓰는 그리기 대상
     * @param bounds output pixel rectangle / 출력 화소 사각형
     * @param prepared geometry ready to sample / 샘플링할 수 있는 영역
     * @param transform device to shading geometry transform / 장치에서 음영 영역으로의 변환
     * @param clipTransform device to shading clip coordinates when a background is present / 배경이 있을 때 장치에서 음영 자르기 좌표로의 변환
     * @param backdrop optional background used outside the evaluated geometry / 평가 영역 바깥에 쓰는 선택 배경
     * @param shadeOpacity internal shade opacity / 내부 음영 불투명도
     * @param plane display, primary or black colour plane / 표시·기본·검정 색 평면
     * @throws IOException on cancellation or failed pixel evaluation / 중단 또는 화소 평가 실패 시
     */
    private void raster(Graphics2D target, Rectangle bounds, Geometry prepared, AffineTransform transform, AffineTransform clipTransform,
            Color backdrop, float shadeOpacity, int plane) throws IOException {
        Sample sample = new Sample(prepared, transform, clipTransform, backdrop, shadeOpacity, plane);
        BufferedImage image = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        try {
            // 메모리에 타일 한 장만 보관하고 행 단위로 중단 상태를 검사한다.
            for (int y = bounds.y; y < bounds.y + bounds.height; y += TILE) {
                int height = Math.min(TILE, bounds.y + bounds.height - y);
                // 범위를 넘는 마지막 열에는 필요한 화소만 계산한다.
                for (int x = bounds.x; x < bounds.x + bounds.width; x += TILE) {
                    int width = Math.min(TILE, bounds.x + bounds.width - x);
                    sample.fill(pixels, x, y, width, height);
                    target.drawImage(image, x, y, x + width, y + height, 0, 0, width, height, null);
                }
            }
        } finally {
            image.flush();
        }
    }

    /** Reuses function input and result buffers across one raster operation. / 한 래스터 작업에서 함수 입력과 결과 버퍼를 재사용한다. */
    private final class Sample {
        /** Coordinates or components for one device point. / 한 장치 점의 좌표 또는 성분을 담을 영역. */
        private final Geometry prepared;
        /** Shared geometry inputs for each sample. / 각 샘플에서 공유하는 영역 입력. */
        private final double[] input = new double[inputCount];
        /** Shared colour component output. / 공유 색 성분 출력. */
        private final double[] components = new double[colors.components];
        /** Single component scratch space for separate colour functions. / 개별 색 함수에서 쓰는 한 성분 작업 공간. */
        private final double[] single = new double[1];
        /** Device to geometry affine coefficients. / 장치부터 영역까지의 아핀 계수. */
        private final double[] transform = new double[6];
        /** Device-to-BBox coefficients when the background remains outside the BBox. / BBox 바깥에도 배경을 칠할 때 장치 좌표에서 BBox로의 계수. */
        private final double[] clipTransform;
        /** Paint value for uncovered samples. / 영역 밖 샘플에 적용할 값. */
        private final int backdrop;
        /** Internal alpha of each painted sample. / 칠한 샘플의 내부 알파. */
        private final int shadeAlpha;
        /** Output plane used for the originating process colour space. / 원본 프로세스 공간에 사용하는 출력 평면. */
        private final int plane;

        /** Captures the raster transform and background for this paint operation. / 현재 그리기의 래스터 변환과 배경을 보관한다.
         * @param prepared geometry ready to sample / 샘플링할 수 있는 영역
         * @param fromPixels device to geometry transform / 장치부터 영역까지의 변환
         * @param clipPixels device to BBox transform when needed / 필요할 때 장치부터 BBox까지의 변환
         * @param background optional background colour / 선택 배경 색
         * @param shadeOpacity internal shade opacity / 내부 음영 불투명도
         * @param plane display, primary or black colour plane / 표시·기본·검정 색 평면
         */
        Sample(Geometry prepared, AffineTransform fromPixels, AffineTransform clipPixels, Color background, float shadeOpacity, int plane) {
            this.prepared = prepared;
            fromPixels.getMatrix(transform);
            clipTransform = clipPixels == null ? null : new double[6];
            if (clipPixels != null) {
                clipPixels.getMatrix(clipTransform);
            }
            backdrop = background == null ? 0 : background.getRGB();
            shadeAlpha = Math.round(shadeOpacity * 255);
            this.plane = plane;
        }

        /** Evaluates a rectangular subregion of the temporary image buffer. / 임시 이미지 버퍼의 사각형 하위 영역을 계산한다.
         * @param pixels image buffer / 이미지 버퍼
         * @param x first device column / 첫 장치 열
         * @param y first device row / 첫 장치 행
         * @param width number of columns / 열 수
         * @param height number of rows / 행 수
         * @throws IOException on cancellation or failed function evaluation / 중단 또는 함수 평가 실패 시
         */
        void fill(int[] pixels, int x, int y, int width, int height) throws IOException {
            // 기기 화소 중심 또는 네 부분의 중심을 표본으로 고른다.
            for (int row = 0; row < height; row++) {
                PdfInput.checkInterrupted();
                int offset = row * TILE;
                // 출력 버퍼의 대응하는 한 행을 채운다.
                for (int column = 0; column < width; column++) {
                    pixels[offset + column] = antialias ? filtered(x + column, y + row) : color(x + column + .5, y + row + .5);
                }
            }
        }

        /** Averages four subpixel samples, preserving the resulting coverage. / 부분 화소 네 곳을 평균해 결과의 포함 범위를 보존한다.
         * @param x device pixel left edge / 장치 화소 왼쪽 경계
         * @param y device pixel top edge / 장치 화소 위쪽 경계
         * @return nonpremultiplied ARGB sample / 미리 곱하지 않은 ARGB 샘플
         * @throws PdfException if sampling fails / 샘플 계산에 실패했을 때
         */
        private int filtered(double x, double y) throws PdfException {
            int a = color(x + .25, y + .25);
            int b = color(x + .75, y + .25);
            int c = color(x + .25, y + .75);
            int d = color(x + .75, y + .75);
            int coverage = (a >>> 24) + (b >>> 24) + (c >>> 24) + (d >>> 24);
            if (coverage == 0) {
                return 0;
            }
            int red = average(a, b, c, d, 16, coverage);
            int green = average(a, b, c, d, 8, coverage);
            int blue = average(a, b, c, d, 0, coverage);
            return ((coverage + 2) / 4) << 24 | red << 16 | green << 8 | blue;
        }

        /** Converts a single device point into an opaque colour or no mark. / 장치의 한 점을 불투명 색 또는 표시 없음으로 바꾼다.
         * @param x horizontal device coordinate / 가로 장치 좌표
         * @param y vertical device coordinate / 세로 장치 좌표
         * @return opaque colour or transparent sample / 불투명 색 또는 투명 샘플
         * @throws PdfException if colour evaluation fails / 색 평가에 실패했을 때
         */
        private int color(double x, double y) throws PdfException {
            if (shadeAlpha == 0 || (clipTransform != null
                    && !box.contains(mappedX(clipTransform, x, y), mappedY(clipTransform, x, y)))) {
                return backdrop;
            }
            double a = mappedX(transform, x, y);
            double b = mappedY(transform, x, y);
            if (!prepared.map(a, b, input)) {
                return backdrop;
            }
            // 성분을 바로 보간한 메시와 함수 입력을 보간한 음영을 같은 색 변환에 연결한다.
            double[] output = input;
            if (functions != null) {
                functions.evaluate(input, components, single);
                output = components;
            }
            Color color = PdfProcessPaint.sample(colors, output, null, plane);
            if (color == null) {
                return backdrop;
            }
            int source = color.getRGB();
            if (shadeAlpha == 255) {
                return source;
            }
            if (backdrop == 0) {
                return shadeAlpha << 24 | source & 0xFFFFFF;
            }
            int red = composite(source, backdrop, 16, shadeAlpha);
            int green = composite(source, backdrop, 8, shadeAlpha);
            int blue = composite(source, backdrop, 0, shadeAlpha);
            return 0xFF000000 | red << 16 | green << 8 | blue;
        }
    }

    /** Averages one component from four samples weighted by coverage. / 네 샘플의 성분 하나를 포함 범위로 가중 평균한다.
     * @param a first ARGB sample / 첫 ARGB 샘플
     * @param b second ARGB sample / 둘째 ARGB 샘플
     * @param c third ARGB sample / 셋째 ARGB 샘플
     * @param d fourth ARGB sample / 넷째 ARGB 샘플
     * @param shift component bit position / 성분 비트 위치
     * @param weight total sample alpha / 전체 샘플 알파
     * @return weighted component / 가중한 성분
     */
    private static int average(int a, int b, int c, int d, int shift, int weight) {
        return ((a >>> shift & 255) * (a >>> 24) + (b >>> shift & 255) * (b >>> 24)
                + (c >>> shift & 255) * (c >>> 24) + (d >>> shift & 255) * (d >>> 24) + weight / 2) / weight;
    }

    /** Applies one internal shading component over an opaque pattern background. / 불투명 패턴 배경 위에 내부 음영 성분 하나를 합성한다.
     * @param source shade RGB sample / 음영 RGB 샘플
     * @param backdrop background RGB sample / 배경 RGB 샘플
     * @param shift component bit position / 성분 비트 위치
     * @param alpha shade alpha from zero to 255 / 0~255의 음영 알파
     * @return composited component / 합성한 성분
     */
    private static int composite(int source, int backdrop, int shift, int alpha) {
        return ((source >>> shift & 255) * alpha + (backdrop >>> shift & 255) * (255 - alpha) + 127) / 255;
    }

    /** Maps the horizontal coordinate through affine coefficients. / 아핀 계수로 가로 좌표를 변환한다.
     * @param matrix affine coefficients / 아핀 계수
     * @param x horizontal device coordinate / 가로 장치 좌표
     * @param y vertical device coordinate / 세로 장치 좌표
     * @return transformed x coordinate / 변환한 x 좌표
     */
    private static double mappedX(double[] matrix, double x, double y) {
        return matrix[0] * x + matrix[2] * y + matrix[4];
    }

    /** Maps the vertical coordinate through affine coefficients. / 아핀 계수로 세로 좌표를 변환한다.
     * @param matrix affine coefficients / 아핀 계수
     * @param x horizontal device coordinate / 가로 장치 좌표
     * @param y vertical device coordinate / 세로 장치 좌표
     * @return transformed y coordinate / 변환한 y 좌표
     */
    private static double mappedY(double[] matrix, double x, double y) {
        return matrix[1] * x + matrix[3] * y + matrix[5];
    }

    /** Two-input geometry with a rectangular function domain. / 사각 함수 정의역을 가진 두 입력 영역. */
    private static final class FunctionGeometry implements Geometry {
        /** Ordered x and y domain pairs. / 순서대로 둔 x와 y 정의역 쌍. */
        private final double[] domain;

        /** Stores the validated function domain. / 검증한 함수 정의역을 보관한다.
         * @param domain ordered two-axis bounds / 순서대로 둔 두 축의 범위
         */
        FunctionGeometry(double[] domain) {
            this.domain = domain;
        }

        /** Passes both coordinates directly to the functions within the declared domain. / 선언한 정의역의 두 좌표를 함수에 직접 넘긴다.
         * @param x horizontal geometry coordinate / 가로 영역 좌표
         * @param y vertical geometry coordinate / 세로 영역 좌표
         * @param inputs output function coordinates / 결과 함수 좌표
         * @return true if both coordinates are in domain / 두 좌표가 모두 정의역에 있으면 true
         */
        public boolean map(double x, double y, double[] inputs) {
            if (x >= domain[0] && x <= domain[1] && y >= domain[2] && y <= domain[3]) {
                inputs[0] = x;
                inputs[1] = y;
                return true;
            }
            return false;
        }
    }

    /** Axial shading geometry. / 축 방향 음영 영역. */
    private static final class AxisGeometry implements Geometry {
        /** Gradient start coordinate. / 그라데이션 시작 좌표. */
        private final double x0;
        /** Gradient start coordinate. / 그라데이션 시작 좌표. */
        private final double y0;
        /** X projection coefficient onto the gradient axis. / 그라데이션 축의 x 투영 계수. */
        private final double dx;
        /** Y projection coefficient onto the gradient axis. / 그라데이션 축의 y 투영 계수. */
        private final double dy;
        /** Interpolation parameter bounds. / 보간 매개변수의 양끝 값. */
        private final double[] domain;
        /** Extension flags for the start and end. / 시작과 끝의 연장 여부. */
        private final boolean[] extend;

        /** Precomputes the projection onto a nondegenerate axis. / 길이가 있는 축으로의 투영을 미리 계산한다.
         * @param coordinates axis start and end points / 축의 시작과 끝 점
         * @param domain gradient function endpoints / 그라데이션 함수의 끝 값
         * @param extend extension at either endpoint / 양끝 연장 여부
         * @param offset source operator offset / 원본 연산자 오프셋
         * @throws PdfException if the axis is degenerate / 축 길이가 없을 때
         */
        AxisGeometry(double[] coordinates, double[] domain, boolean[] extend, long offset) throws PdfException {
            x0 = coordinates[0];
            y0 = coordinates[1];
            double vx = coordinates[2] - x0;
            double vy = coordinates[3] - y0;
            double length = Math.hypot(vx, vy);
            if (!(length > 0)) {
                throw PdfLexer.error("Degenerate PDF axial shading", offset);
            }
            dx = (vx / length) / length;
            dy = (vy / length) / length;
            this.domain = domain;
            this.extend = extend;
        }

        /** Projects the point onto the axis and applies the extension settings. / 점을 축에 투영하고 연장 설정을 적용한다.
         * @param x horizontal shading coordinate / 가로 음영 좌표
         * @param y vertical shading coordinate / 세로 음영 좌표
         * @param inputs output function coordinate / 결과 함수 좌표
         * @return true if the gradient reaches this point / 그라데이션이 이 점을 포함하면 true
         */
        public boolean map(double x, double y, double[] inputs) {
            double parameter = (x - x0) * dx + (y - y0) * dy;
            if (Double.isNaN(parameter) || (parameter < 0 && !extend[0]) || (parameter > 1 && !extend[1])) {
                return false;
            }
            inputs[0] = PdfFunction.interpolate(PdfFunction.clamp(parameter, 0, 1), 0, 1, domain[0], domain[1]);
            return true;
        }
    }

    /** Radial geometry formed by circles with linearly changing centre and radius. / 중심과 반경이 선형으로 변하는 원들의 원 음영 영역. */
    private static final class RadialGeometry implements Geometry {
        /** First circle centre x coordinate. / 첫 원 중심의 x 좌표. */
        private final double x0;
        /** First circle centre y coordinate. / 첫 원 중심의 y 좌표. */
        private final double y0;
        /** First circle radius. / 첫 원의 반경. */
        private final double r0;
        /** Horizontal displacement of the centre. / 중심의 가로 이동량. */
        private final double dx;
        /** Vertical displacement of the centre. / 중심의 세로 이동량. */
        private final double dy;
        /** Change in circle radius. / 원 반경의 변화량. */
        private final double dr;
        /** Constant quadratic coefficient for a sample's intersection equation. / 샘플 교차 방정식의 일정한 이차 계수. */
        private final double quadratic;
        /** Function parameter endpoints. / 함수 매개변수의 끝 값. */
        private final double[] domain;
        /** Whether to extend beyond each end circle. / 각 끝 원을 넘어 연장할지 여부. */
        private final boolean[] extend;
        /** True when both circles are points or their geometry is identical. / 두 원이 모두 점이거나 영역이 같으면 true. */
        private final boolean empty;

        /** Parses the two circles and factors the common quadratic coefficient. / 원 두 개를 읽고 공통 이차 계수를 인수분해한다.
         * @param coordinates start centre and radius followed by end centre and radius / 시작 중심과 반경 다음에 둔 끝 중심과 반경
         * @param domain gradient parameter interval / 그라데이션 매개변수 구간
         * @param extend extension flags / 연장 설정
         * @param offset source operator offset / 원본 연산자 오프셋
         * @throws PdfException if a circle has a negative radius / 원의 반경이 음수일 때
         */
        RadialGeometry(double[] coordinates, double[] domain, boolean[] extend, long offset) throws PdfException {
            x0 = coordinates[0];
            y0 = coordinates[1];
            r0 = coordinates[2];
            double r1 = coordinates[5];
            if (r0 < 0 || r1 < 0) {
                throw PdfLexer.error("Negative PDF radial shading radius", offset);
            }
            dx = coordinates[3] - x0;
            dy = coordinates[4] - y0;
            dr = r1 - r0;
            double distance = Math.hypot(dx, dy);
            double radiusChange = Math.abs(dr);
            quadratic = (distance - radiusChange) * (distance + radiusChange);
            empty = (r0 == 0 && r1 == 0) || (distance == 0 && dr == 0);
            this.domain = domain;
            this.extend = extend;
        }

        /** Chooses the last valid blend circle crossing a point. / 점을 지나는 유효한 보간 원 가운데 마지막 것을 고른다.
         * @param x horizontal shading coordinate / 가로 음영 좌표
         * @param y vertical shading coordinate / 세로 음영 좌표
         * @param inputs allocated function coordinate / 할당한 함수 좌표
         * @return true if any allowed circle covers the sample / 허용하는 원이 샘플을 포함하면 true
         */
        public boolean map(double x, double y, double[] inputs) {
            if (empty) {
                return false;
            }
            double ux = x - x0;
            double uy = y - y0;
            double linear = -2 * (ux * dx + uy * dy + r0 * dr);
            double constant = ux * ux + uy * uy - r0 * r0;
            double t = root(linear, constant);
            if (Double.isNaN(t)) {
                return false;
            }
            inputs[0] = PdfFunction.interpolate(PdfFunction.clamp(t, 0, 1), 0, 1, domain[0], domain[1]);
            return true;
        }

        /** Solves the intersection equation, avoiding cancellation between nearly equal roots. / 거의 같은 값의 뺄셈 손실을 피하면서 교차 방정식을 푼다.
         * @param linear point-specific first-order coefficient / 점에 따라 달라지는 일차 계수
         * @param constant point-specific constant term / 점에 따라 달라지는 상수항
         * @return greatest accepted root, or NaN for no paint / 허용한 최대 해 또는 그리지 않으면 NaN
         */
        private double root(double linear, double constant) {
            if (quadratic == 0) {
                double t;
                if (linear != 0) {
                    t = -constant / linear;
                } else {
                    // 한 점이 가능한 원 모두에 속하면 마지막 원의 색을 선택한다.
                    t = constant == 0 ? 1 : Double.NaN;
                }
                return allowed(t) ? t : Double.NaN;
            }
            double discriminant = linear * linear - 4 * quadratic * constant;
            if (!(discriminant >= 0) || Double.isInfinite(discriminant)) {
                return Double.NaN;
            }
            double q = -.5 * (linear + Math.copySign(Math.sqrt(discriminant), linear));
            double first = q / quadratic;
            double second = q == 0 ? first : constant / q;
            double greater = Math.max(first, second);
            if (allowed(greater)) {
                return greater;
            }
            double lesser = Math.min(first, second);
            return allowed(lesser) ? lesser : Double.NaN;
        }

        /** Tests whether a candidate circle has a usable radius and permitted parameter. / 후보 원의 반경과 매개변수가 허용 범위인지 확인한다.
         * @param t normalized interpolation parameter / 정규화한 보간 매개변수
         * @return true if the circle participates in painting / 그리기에 참가하는 원이면 true
         */
        private boolean allowed(double t) {
            return !Double.isNaN(t) && !Double.isInfinite(t) && r0 + dr * t >= 0
                    && (t >= 0 || extend[0]) && (t <= 1 || extend[1]);
        }
    }

    /** Inverts the combined geometry-to-device transform. / 영역에서 장치로의 결합 변환을 역변환한다.
     * @param pixels page-to-device transform / 쪽에서 장치로의 변환
     * @param geometry geometry-to-page transform / 영역에서 쪽으로의 변환
     * @return inverse or null for a singular transform / 역변환 또는 특이하면 null
     */
    private static AffineTransform inverse(AffineTransform pixels, AffineTransform geometry) {
        pixels.concatenate(geometry);
        try {
            return pixels.createInverse();
        } catch (NoninvertibleTransformException e) {
            return null;
        }
    }

    /** Reads the optional rectangle relating shading target coordinates to the clip. / 음영 대상 좌표를 자르기에 연결할 선택 사각형을 읽는다.
     * @param file source PDF / 원본 PDF
     * @param value optional box / 선택 경계 상자
     * @return rectangle or null if omitted / 사각형 또는 생략하면 null
     * @throws IOException on invalid bounding box / 경계 상자 오류 시
     */
    private static Rectangle2D bounds(PdfFile file, PdfObject value) throws IOException {
        PdfObject resolved = file.resolve(value);
        if (PdfCatalog.missing(resolved)) {
            return null;
        }
        double[] b = geometryNumbers(file, resolved, "shading BBox", 4, null, 0);
        return rectangle(b[0], b[1], b[2], b[3], 0);
    }

    /** Normalizes one bounded rectangle from its two opposite corners. / 마주 보는 두 모서리로 크기를 제한한 사각형을 정규화한다.
     * @param x0 first horizontal coordinate / 첫 가로 좌표
     * @param y0 first vertical coordinate / 첫 세로 좌표
     * @param x1 opposite horizontal coordinate / 반대편 가로 좌표
     * @param y1 opposite vertical coordinate / 반대편 세로 좌표
     * @param offset source offset / 원본 오프셋
     * @return normalized rectangle / 정규화한 사각형
     * @throws PdfException if any coordinate exceeds the allowed magnitude / 좌표가 허용 크기를 넘을 때
     */
    private static Rectangle2D rectangle(double x0, double y0, double x1, double y1, long offset) throws PdfException {
        coordinate(x0, offset);
        coordinate(x1, offset);
        coordinate(y0, offset);
        coordinate(y1, offset);
        return new Rectangle2D.Double(Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0));
    }

    /** Reads the two optional extension flags. / 선택 연장 여부 두 개를 읽는다.
     * @param file source PDF / 원본 PDF
     * @param value optional Extend array / 선택 Extend 배열
     * @param offset source operator offset / 원본 연산자 오프셋
     * @return flags for start and end / 시작 및 끝 연장 여부
     * @throws IOException on invalid extension values / 연장 값 오류 시
     */
    private static boolean[] extend(PdfFile file, PdfObject value, long offset) throws IOException {
        PdfObject resolved = file.resolve(value);
        if (PdfCatalog.missing(resolved)) {
            return new boolean[2];
        }
        if (resolved.type != PdfObject.Type.ARRAY || resolved.items().size() != 2) {
            throw PdfLexer.error("Invalid PDF shading Extend array", offset);
        }
        return new boolean[] { flag(file.resolve(resolved.items().get(0)), "Extend", offset),
            flag(file.resolve(resolved.items().get(1)), "Extend", offset) };
    }

    /** Reads an optional boolean shading value. / 선택 불리언 음영 값을 읽는다.
     * @param value resolved PDF value / 해석한 PDF 값
     * @param key field name / 항목 이름
     * @param offset source offset / 원본 오프셋
     * @return requested mode, or false if absent / 요청한 모드 또는 생략하면 false
     * @throws PdfException on an invalid value / 값이 잘못되었을 때
     */
    private static boolean flag(PdfObject value, String key, long offset) throws PdfException {
        if (PdfCatalog.missing(value)) {
            return false;
        }
        if (value.type != PdfObject.Type.BOOLEAN) {
            throw PdfLexer.error("Expected boolean PDF shading " + key, offset);
        }
        return value.booleanValue();
    }

    /** Reads and bounds a fixed-size geometry array. / 고정 길이 영역 배열을 읽고 범위를 확인한다.
     * @param file source PDF / 원본 PDF
     * @param field original array / 원래 배열
     * @param key entry name / 항목 이름
     * @param length expected length / 기대 길이
     * @param fallback optional default coefficients / 선택 기본 계수
     * @param offset source offset / 원본 오프셋
     * @return bounded coefficients / 범위를 확인한 계수
     * @throws IOException on invalid or excessive geometry / 영역 오류 또는 한도 초과 시
     */
    private static double[] geometryNumbers(PdfFile file, PdfObject field, String key, int length, double[] fallback, long offset)
            throws IOException {
        double[] values = PdfColorSpace.numbers(file, field, key, length, fallback);
        // 행렬과 점을 장치 좌표로 변환하기 전에 수의 크기를 확인한다.
        for (double value : values) {
            coordinate(value, offset);
        }
        return values;
    }

    /** Checks one finite geometry value. / 유한한 영역 값 하나를 확인한다.
     * @param value coordinate or transformation component / 좌표 또는 변환 성분
     * @param offset source offset / 원본 오프셋
     * @throws PdfException if the value exceeds the geometry limit / 값이 영역 한도를 넘을 때
     */
    private static void coordinate(double value, long offset) throws PdfException {
        if (!(Math.abs(value) <= MAX_COORDINATE)) {
            throw PdfLexer.limit("PDF shading geometry exceeds its limit", offset);
        }
    }
}
