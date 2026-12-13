package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Map;

/** A tiling pattern definition and its bounded placement in page coordinates. / 타일 패턴 정의와 제한한 쪽 좌표 배치. */
final class PdfPattern implements PdfPatternSource {

    /** Colour space whose values select a named pattern. / 이름 있는 패턴을 색 값으로 선택하는 색 공간. */
    static final class Space extends PdfColorSpace {
        /** Pattern space with colour supplied by the pattern cell. / 패턴 셀에서 색을 정하는 패턴 공간. */
        static final Space COLOURED = new Space(null);
        /** Base space supplying an uncoloured pattern's stencil colour, or null. / 무색 패턴의 스텐실 색을 공급하는 기본 공간 또는 null. */
        final PdfColorSpace base;

        /** Creates a Pattern colour space with an optional underlying space. / 선택 기본 공간을 사용하는 Pattern 색 공간을 만든다.
         * @param base underlying space for uncoloured patterns or null / 무색 패턴에 쓰는 기본 공간 또는 null
         */
        Space(PdfColorSpace base) {
            super(base == null ? 0 : base.components);
            this.base = base;
        }

        /** A newly selected Pattern space does not specify a mark. / 처음 선택한 Pattern 공간은 표시할 색을 지정하지 않는다.
         * @return null until a pattern name is selected / 패턴 이름을 선택할 때까지 null
         */
        Color initial() {
            return null;
        }

        /** Rejects a numeric selection without an associated pattern resource. / 연결한 패턴 리소스 없이 숫자로 고르는 동작을 거부한다.
         * @param values numeric operands / 숫자 피연산자
         * @return colour from the selection / 선택한 색
         * @throws PdfException because a pattern requires a named selection / 패턴을 이름으로 선택해야 하므로 발생
         */
        Color rgb(double[] values) throws PdfException {
            throw PdfLexer.error("PDF Pattern colour requires a pattern resource name", 0);
        }

        /** Indicates that a Pattern space cannot replace a device space. / Pattern을 장치 기본 공간으로 쓸 수 없음을 나타낸다.
         * @return false for Pattern / Pattern이면 false
         */
        boolean canReplaceDevice() {
            return false;
        }
    }

    /** Pattern bound to the initial state of its parent content stream. / 패턴을 상위 콘텐츠 스트림의 초기 상태에 연결한 값. */
    static final class Selection {
        /** Selected pattern resource. / 선택한 패턴 리소스. */
        final PdfPatternSource pattern;
        /** Initial graphics state in which the pattern is anchored. / 패턴 원점을 정하는 초기 그래픽 상태. */
        final PdfGraphicsState initial;
        /** Colour applied through an uncoloured cell, possibly null for no mark. / 무색 셀을 통해 칠할 색 또는 표시하지 않으면 null. */
        final Color ink;
        /** Native underlying stencil space, when a paint colour is supplied. / 그리기 색이 제공되면 원래 스텐실 기본 공간. */
        final PdfColorSpace inkSpace;
        /** Original stencil components accompanying the converted colour. / 변환한 색과 함께 보관하는 원래 스텐실 성분. */
        final double[] inkComponents;

        /** Records a pattern in the resource context in which it was selected. / 패턴을 선택한 리소스 문맥과 함께 보관한다.
         * @param pattern selected tiling definition / 선택한 타일 정의
         * @param initial initial graphics state snapshot / 초기 그래픽 상태 사본
         * @param ink stencil colour, when present / 스텐실 색
         * @param inkSpace underlying space of the stencil colour / 스텐실 색의 기본 공간
         * @param inkComponents original stencil colour components / 원래 스텐실 색 성분
         */
        Selection(PdfPatternSource pattern, PdfGraphicsState initial, Color ink, PdfColorSpace inkSpace, double[] inkComponents) {
            this.pattern = pattern;
            this.initial = initial;
            this.ink = ink;
            this.inkSpace = inkSpace;
            this.inkComponents = inkComponents;
        }
    }

    /** Maximum cells in one direct vector repetition. / 직접 벡터 반복 한 번에서 허용하는 셀의 최대 수. */
    private static final int MAX_TILES = 4096;
    /** Minimum direct repeat count at which a pixel-exact tile is preferred. / 화소 정렬 타일을 먼저 사용할 최소 직접 반복 수. */
    private static final int TEXTURE_THRESHOLD = 128;
    /** Largest dimension of an image tile, limiting active allocations in nested cells. / 중첩 셀의 동시 할당을 제한하는 이미지 타일의 최대 변 길이. */
    private static final int MAX_TEXTURE_SIDE = 128;
    /** Tolerance for floating-point pixel alignment checks. / 부동 소수점 화소 정렬을 비교할 허용 오차. */
    private static final double ALIGNMENT_TOLERANCE = 1.0E-7;
    /** Largest exactly incrementable cell index. / 정확하게 하나씩 증가시킬 수 있는 가장 큰 셀 색인. */
    private static final long MAX_INDEX = 1L << 52;
    /** Identity pattern matrix when no explicit matrix is supplied. / 명시 행렬을 생략한 패턴의 단위 행렬. */
    private static final double[] IDENTITY = { 1, 0, 0, 1, 0, 0 };

    /** Indirect stream holding the cell operators. / 셀 연산자를 가진 간접 스트림. */
    final PdfFile.Indirect stream;
    /** Resolved resources of the pattern content stream. / 해석한 패턴 콘텐츠 스트림의 리소스. */
    final PdfObject resources;
    /** Clipping rectangle for each cell in pattern space. / 패턴 공간의 셀별 자르기 사각형. */
    final Rectangle2D box;
    /** Whether colour comes from the caller instead of the cell. / 셀 대신 호출자가 색을 지정하는지 여부. */
    private final boolean uncoloured;
    /** Pattern transform relative to the parent stream's initial user space. / 상위 스트림의 초기 사용자 공간에 대한 패턴 변환. */
    private final AffineTransform matrix;
    /** Positive horizontal grid step. / 양의 가로 격자 간격. */
    private final double xStep;
    /** Positive vertical grid step. / 양의 세로 격자 간격. */
    private final double yStep;
    /** Mode controlling device pixel alignment. / 장치 화소 정렬 모드. */
    private final int tilingType;
    /** Whether the resource scope can paint independently of the backdrop. / 리소스 범위가 배경과 독립적으로 그릴 수 있는지 여부. */
    final boolean normalOnly;

    /** Creates a validated tiling cell and its geometry. / 검증한 타일 셀과 영역을 만든다.
     * @param stream cell content stream / 셀 콘텐츠 스트림
     * @param resources resolved cell resources / 해석한 셀 리소스
     * @param box cell clipping rectangle / 셀 자르기 사각형
     * @param matrix pattern matrix / 패턴 행렬
     * @param xStep horizontal repeat distance / 가로 반복 거리
     * @param yStep vertical repeat distance / 세로 반복 거리
     * @param tilingType pixel alignment mode / 화소 정렬 모드
     * @param uncoloured whether the cell describes a stencil / 셀이 스텐실을 정의하는지 여부
     * @param normalOnly whether all reachable paint uses Normal / 도달할 수 있는 모든 그리기가 Normal인지 여부
     */
    private PdfPattern(PdfFile.Indirect stream, PdfObject resources, Rectangle2D box, AffineTransform matrix,
            double xStep, double yStep, int tilingType, boolean uncoloured, boolean normalOnly) {
        this.stream = stream;
        this.resources = resources;
        this.box = box;
        this.matrix = matrix;
        this.xStep = xStep;
        this.yStep = yStep;
        this.tilingType = tilingType;
        this.uncoloured = uncoloured;
        this.normalOnly = normalOnly;
    }

    /** Parses a named tiling or shading pattern resource. / 이름으로 고른 타일 또는 음영 패턴 리소스를 읽는다.
     * @param file open PDF document / 열린 PDF 문서
     * @param content common page work budget / 공용 쪽 작업 예산
     * @param colors current colour resource resolver / 현재 색 리소스 해석기
     * @param reference value from the Pattern resource dictionary / Pattern 리소스 사전의 값
     * @param offset caller source offset / 호출자 원본 오프셋
     * @return validated tiling or shading pattern / 검증한 타일 또는 음영 패턴
     * @throws IOException if data is malformed or the pattern kind is unsupported / 데이터 오류 또는 패턴 종류 미지원 시
     */
    static PdfPatternSource read(PdfFile file, PdfContent content, PdfColorSpace.Resolver colors, PdfObject reference, long offset)
            throws IOException {
        if (PdfCatalog.missing(reference)) {
            throw PdfLexer.error("Missing PDF pattern resource", offset);
        }
        PdfFile.Indirect stream = reference.type == PdfObject.Type.REFERENCE ? file.object(reference.reference()) : null;
        Map<String, PdfObject> entries = PdfCatalog.dictionary(stream == null ? reference : stream.value, "Pattern");
        long type = integer(file.resolve(entries.get("PatternType")), "PatternType", offset);
        if (type == 2) {
            if (stream != null && stream.streamOffset >= 0) {
                throw PdfLexer.error("Expected a PDF shading pattern dictionary", offset);
            }
            return PdfShadingPattern.read(file, content, colors, entries, offset);
        }
        if (type != 1) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF pattern type " + type);
        }
        if (stream == null || stream.streamOffset < 0) {
            throw PdfLexer.error("Expected a PDF tiling pattern stream", offset);
        }
        long paint = integer(file.resolve(entries.get("PaintType")), "PaintType", offset);
        long tile = integer(file.resolve(entries.get("TilingType")), "TilingType", offset);
        if ((paint != 1 && paint != 2) || tile < 1 || tile > 3) {
            throw PdfLexer.error("Invalid PDF tiling pattern painting or tiling type", offset);
        }
        double[] b = PdfColorSpace.numbers(file, entries.get("BBox"), "pattern BBox", 4, null);
        double width = Math.abs(b[2] - b[0]);
        double height = Math.abs(b[3] - b[1]);
        if (width == 0 || height == 0 || Double.isInfinite(width) || Double.isInfinite(height)) {
            throw PdfLexer.error("Invalid PDF tiling pattern BBox", offset);
        }
        Rectangle2D bounds = new Rectangle2D.Double(Math.min(b[0], b[2]), Math.min(b[1], b[3]), width, height);
        AffineTransform matrix = matrix(file, entries);
        double xStep = Math.abs(PdfColorSpace.numeric(file.resolve(entries.get("XStep")), "pattern XStep"));
        double yStep = Math.abs(PdfColorSpace.numeric(file.resolve(entries.get("YStep")), "pattern YStep"));
        if (xStep == 0 || yStep == 0) {
            throw PdfLexer.error("Zero PDF tiling pattern step", offset);
        }
        PdfObject resources = file.resolve(entries.get("Resources"));
        Map<String, PdfObject> named = PdfCatalog.dictionary(resources, "tiling pattern Resources");
        boolean normalOnly;
        try {
            normalOnly = normalOnly(file, named, offset);
        } catch (PdfException e) {
            // 쓰이지 않는 그래픽 상태를 검사하다 실패하면 최적화만 건너뛴다.
            normalOnly = false;
        }
        return new PdfPattern(stream, resources, bounds, matrix, xStep, yStep, (int) tile, paint == 2, normalOnly);
    }

    /** Checks whether a cell can be evaluated without the parent backdrop. / 셀을 상위 배경과 무관하게 평가할 수 있는지 확인한다.
     * @param file open PDF / 열린 PDF
     * @param resources cell resource dictionary / 셀 리소스 사전
     * @param offset current content position / 현재 콘텐츠 위치
     * @return true if no accessible resource can introduce a dependent mark / 접근할 리소스가 배경 의존 표시를 도입할 수 없으면 true
     * @throws IOException if an inspected resource is invalid / 검사한 리소스가 잘못되었을 때
     */
    private static boolean normalOnly(PdfFile file, Map<String, PdfObject> resources, long offset) throws IOException {
        // 다른 콘텐츠 스트림으로 들어갈 수 있는 범위에서는 보수적으로 실제 배경을 사용한다.
        if (!PdfCatalog.missing(resources.get("XObject")) || !PdfCatalog.missing(resources.get("Pattern"))
                || !PdfCatalog.missing(resources.get("Font"))) {
            return false;
        }
        PdfObject group = file.resolve(resources.get("ExtGState"));
        if (PdfCatalog.missing(group)) {
            return true;
        }
        Map<String, PdfObject> states = PdfCatalog.dictionary(group, "tiling pattern ExtGState resources");
        // 등록한 그래픽 상태가 모두 Normal이고 별도 마스크 폼을 쓰지 않을 때만 격자를 재사용한다.
        for (PdfObject value : states.values()) {
            Map<String, PdfObject> state = PdfCatalog.dictionary(file.resolve(value), "tiling pattern ExtGState");
            PdfObject blend = file.resolve(state.get("BM"));
            if (!PdfCatalog.missing(state.get("SMask"))
                    || !PdfCatalog.missing(blend) && PdfBlendMode.read(file, blend, offset) != PdfBlendMode.NORMAL) {
                return false;
            }
        }
        return true;
    }

    /** Reads the matrix shared by tiling and shading pattern dictionaries. / 타일과 음영 패턴 사전의 공통 행렬을 읽는다.
     * @param file open PDF / 열린 PDF
     * @param entries pattern dictionary / 패턴 사전
     * @return pattern-to-parent affine transform / 패턴에서 상위 공간으로의 아핀 변환
     * @throws IOException on invalid matrix data / 행렬 데이터 오류 시
     */
    static AffineTransform matrix(PdfFile file, Map<String, PdfObject> entries) throws IOException {
        return new AffineTransform(PdfColorSpace.numbers(file, entries.get("Matrix"), "pattern Matrix", 6, IDENTITY));
    }

    /** Reports whether the tile uses an externally supplied stencil colour. / 타일이 외부에서 제공한 스텐실 색을 쓰는지 알려 준다.
     * @return true for a PaintType 2 tile / PaintType 2 타일이면 true
     */
    public boolean uncoloured() {
        return uncoloured;
    }

    /** Maps the selected pattern onto the clipped portion of a page. / 선택한 패턴을 쪽의 자른 부분에 배치한다.
     * @param graphics invoking graphics interpreter / 호출한 그래픽 해석기
     * @param content shared page work budget / 쪽 공용 작업 예산
     * @param target canvas clipped to the paint shape / 그리기 도형에 맞춰 자른 대상
     * @param selection selected pattern and anchor / 선택한 패턴과 원점
     * @param opacity current paint opacity / 현재 그리기 불투명도
     * @param offset caller source offset / 호출자 원본 오프셋
     * @throws IOException on invalid geometry, excessive repeats or content errors / 영역 오류·반복 초과·콘텐츠 오류 시
     */
    public void paint(PdfGraphics graphics, PdfContent content, Graphics2D target, Selection selection, float opacity, long offset)
            throws IOException {
        if (uncoloured && selection.ink == null) {
            return;
        }
        AffineTransform placement = new AffineTransform(selection.initial.transform);
        placement.concatenate(matrix);
        Shape clip = target.getClip();
        Rectangle2D region;
        try {
            region = placement.createInverse().createTransformedShape(clip).getBounds2D();
        } catch (NoninvertibleTransformException e) {
            return;
        }
        if (region.isEmpty()) {
            return;
        }
        double horizontal = xStep;
        double vertical = yStep;
        if (tilingType != 2) {
            AffineTransform pixel = target.getTransform();
            pixel.concatenate(placement);
            horizontal = alignPitch(xStep, Math.hypot(pixel.getScaleX(), pixel.getShearY()));
            vertical = alignPitch(yStep, Math.hypot(pixel.getShearX(), pixel.getScaleY()));
        }
        long left = index(Math.floor((region.getMinX() - box.getMaxX()) / horizontal) + 1, offset);
        long right = index(Math.ceil((region.getMaxX() - box.getMinX()) / horizontal) - 1, offset);
        long bottom = index(Math.floor((region.getMinY() - box.getMaxY()) / vertical) + 1, offset);
        long top = index(Math.ceil((region.getMaxY() - box.getMinY()) / vertical) - 1, offset);
        long columns = right - left + 1;
        long rows = top - bottom + 1;
        if (columns < 1 || rows < 1) {
            return;
        }
        if (normalOnly && graphics.canRepeatPatternTexture() && columns > TEXTURE_THRESHOLD / rows
                && paintTexture(graphics, target, selection, placement, horizontal, vertical, opacity, offset)) {
            return;
        }
        if (columns > MAX_TILES / rows) {
            throw PdfLexer.limit("PDF tiling pattern repeat exceeds its budget", offset);
        }
        // 자르기 영역과 교차하는 행과 열만 찾아 초기 사용자 공간에 셀을 배치한다.
        for (long row = bottom; row <= top; row++) {
            // 같은 행의 셀마다 XStep·YStep에 해당하는 변환을 독립 지정한다.
            for (long column = left; column <= right; column++) {
                AffineTransform cell = new AffineTransform(placement);
                cell.translate(column * horizontal, row * vertical);
                graphics.paintPatternCell(target, this, selection, cell, opacity, null, offset);
            }
        }
    }

    /** Paints an integral nonoverlapping grid by repeating one bounded ARGB image. / 겹치지 않는 정수 화소 격자를 제한한 ARGB 이미지 하나로 반복해 칠한다.
     * @param graphics invoking graphics interpreter / 호출한 그래픽 해석기
     * @param target page-space canvas clipped to the paint shape / 그리기 도형에 맞춰 자른 쪽 공간 대상
     * @param selection pattern's context and optional stencil colour / 패턴 문맥과 선택 스텐실 색
     * @param placement base pattern-to-page transform / 기본 패턴에서 쪽으로의 변환
     * @param horizontal horizontal step / 가로 반복 간격
     * @param vertical vertical step / 세로 반복 간격
     * @param opacity current paint opacity / 현재 그리기 불투명도
     * @param offset caller source offset / 호출자 원본 오프셋
     * @return true if the vector grid has been replaced / 벡터 격자를 대체했으면 true
     * @throws IOException if rendering the bounded cell fails / 제한한 셀 그리기에 실패했을 때
     */
    private boolean paintTexture(PdfGraphics graphics, Graphics2D target, Selection selection, AffineTransform placement,
            double horizontal, double vertical, float opacity, long offset) throws IOException {
        if (box.getWidth() > horizontal || box.getHeight() > vertical) {
            return false;
        }
        AffineTransform pixels = target.getTransform();
        pixels.concatenate(placement);
        boolean straight = pixels.getShearX() == 0 && pixels.getShearY() == 0;
        boolean quarterTurn = pixels.getScaleX() == 0 && pixels.getScaleY() == 0;
        if (!straight && !quarterTurn) {
            return false;
        }
        Point2D corner = pixels.transform(new Point2D.Double(box.getMinX(), box.getMinY()), null);
        double pitchX = horizontal * Math.hypot(pixels.getScaleX(), pixels.getShearY());
        double pitchY = vertical * Math.hypot(pixels.getShearX(), pixels.getScaleY());
        if (!integral(corner.getX()) || !integral(corner.getY()) || !integral(pitchX) || !integral(pitchY)) {
            return false;
        }
        int width = (int) Math.rint(straight ? pitchX : pitchY);
        int height = (int) Math.rint(straight ? pitchY : pitchX);
        if (width < 1 || height < 1 || width > MAX_TEXTURE_SIDE || height > MAX_TEXTURE_SIDE) {
            return false;
        }
        Rectangle2D period = new Rectangle2D.Double(box.getMinX(), box.getMinY(), horizontal, vertical);
        Rectangle2D pixelPeriod = pixels.createTransformedShape(period).getBounds2D();
        double left = Math.rint(pixelPeriod.getMinX());
        double top = Math.rint(pixelPeriod.getMinY());
        BufferedImage tile = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        try {
            Graphics2D canvas = tile.createGraphics();
            try {
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                canvas.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                canvas.translate(-left, -top);
                canvas.transform(pixels);
                // 쪽 자르기는 반복한 결과에서 적용하므로 원본 셀 이미지에는 경계 상자만 남긴다.
                graphics.paintPatternCell(canvas, this, selection, new AffineTransform(), 1, tile, offset);
            } finally {
                canvas.dispose();
            }
            // 반전·회전을 타일 자체에 적용했으므로 Java2D는 장치 좌표에서 그대로 반복한다.
            target.setTransform(new AffineTransform());
            target.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            target.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, opacity));
            target.setPaint(new TexturePaint(tile, new Rectangle2D.Double(left, top, width, height)));
            target.fill(target.getClipBounds());
        } finally {
            tile.flush();
        }
        return true;
    }

    /** Tests whether a device coordinate lies on the integral pixel grid. / 장치 좌표가 정수 화소 격자에 놓였는지 확인한다.
     * @param value device coordinate / 장치 좌표
     * @return true for integral coordinates within floating-point tolerance / 오차 허용 범위 안에서 정수이면 true
     */
    private static boolean integral(double value) {
        return Math.abs(value - Math.rint(value)) <= ALIGNMENT_TOLERANCE;
    }

    /** Aligns the step to a constant integral number of pixels without reshaping the cell. / 셀을 변형하지 않고 반복 간격을 일정한 정수 화소 수에 맞춘다.
     * @param step repetition in pattern units / 패턴 단위 반복 간격
     * @param scale number of pixels per pattern unit / 패턴 단위당 화소 수
     * @return aligned pattern step / 정렬한 패턴 간격
     */
    private static double alignPitch(double step, double scale) {
        double pixels = scale * step;
        if (!(scale > 0) || Double.isInfinite(pixels)) {
            return step;
        }
        return Math.max(1, Math.rint(pixels)) / scale;
    }

    /** Validates a pattern grid coordinate before converting to an index. / 격자 좌표를 색인으로 바꾸기 전에 확인한다.
     * @param value computed grid coordinate / 계산한 격자 좌표
     * @param offset source offset / 원본 오프셋
     * @return safe tile index / 안전한 타일 색인
     * @throws PdfException if an index cannot be incremented precisely / 색인을 정확하게 증가시킬 수 없을 때
     */
    private static long index(double value, long offset) throws PdfException {
        if (!(value >= -MAX_INDEX && value <= MAX_INDEX)) {
            throw PdfLexer.limit("PDF tiling pattern index exceeds its budget", offset);
        }
        return (long) value;
    }

    /** Reads one integer-valued pattern field. / 정수인 패턴 항목 하나를 읽는다.
     * @param value resolved PDF object / 해석한 PDF 객체
     * @param field field name / 항목 이름
     * @param offset caller source offset / 호출자 원본 오프셋
     * @return integer field value / 정수 항목 값
     * @throws PdfException if the input is not an integer / 입력이 정수가 아닐 때
     */
    private static long integer(PdfObject value, String field, long offset) throws PdfException {
        if (value == null || value.type != PdfObject.Type.INTEGER) {
            throw PdfLexer.error("Expected integer PDF " + field, offset);
        }
        return value.integerValue();
    }
}
