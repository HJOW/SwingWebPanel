package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads page annotations and their link hit areas without executing actions. / 동작을 실행하지 않고 쪽 주석과 링크 클릭 영역을 읽는다. */
final class PdfAnnotations {
    /** Standard names to which the special Invisible rule for unknown types does not apply. / 알 수 없는 유형의 Invisible 규칙을 적용하지 않는 표준 이름. */
    private static final Set<String> STANDARD = new HashSet<String>(Arrays.asList("Text", "Link", "FreeText", "Line", "Square",
            "Circle", "Polygon", "PolyLine", "Highlight", "Underline", "Squiggly", "StrikeOut", "Stamp", "Caret", "Ink", "Popup",
            "FileAttachment", "Sound", "Movie", "Widget", "Screen", "PrinterMark", "TrapNet", "Watermark", "3D", "Redact"));
    /** Annotation flag for an unknown subtype without a handler. / 처리기가 없는 미지 유형의 주석 플래그. */
    private static final int INVISIBLE = 1;
    /** Annotation flag suppressing all display, printing and interaction. / 표시·인쇄·상호작용을 모두 숨기는 주석 플래그. */
    private static final int HIDDEN = 2;
    /** Annotation flag enabling print appearance. / 인쇄 외형을 켜는 주석 플래그. */
    private static final int PRINT = 4;
    /** Annotation flag cancelling viewing magnification. / 보기 확대율을 상쇄하는 주석 플래그. */
    private static final int NO_ZOOM = 8;
    /** Annotation flag cancelling page rotation. / 쪽 회전을 상쇄하는 주석 플래그. */
    private static final int NO_ROTATE = 16;
    /** Annotation flag suppressing screen appearance and interaction. / 화면 외형과 상호작용을 숨기는 주석 플래그. */
    private static final int NO_VIEW = 32;
    /** Annotation flag preventing activation. / 동작 실행을 막는 주석 플래그. */
    private static final int READ_ONLY = 64;
    /** Maximum page annotations considered for metadata and drawing. / 메타데이터와 그리기에 고려하는 쪽별 주석 상한. */
    private static final int MAX_ANNOTATIONS = 2048;
    /** Maximum quadrilaterals retained for one link. / 링크 하나에서 보관할 사변형 수의 상한. */
    private static final int MAX_QUADS = 512;
    /** Maximum absolute page-space coordinate for annotation geometry. / 주석 영역의 쪽 공간 좌표 절댓값 상한. */
    private static final double MAX_COORDINATE = 1.0E9;
    /** Number of pages retained across hover, painting and zoom operations. / 마우스 이동·그리기·확대에 걸쳐 보관하는 쪽 수. */
    private static final int CACHE_PAGES = 8;

    /** One page annotation with a fixed navigation description and hit geometry. / 고정 이동 설명과 클릭 영역이 있는 쪽 주석 하나. */
    static final class Annotation {
        /** Case-sensitive PDF annotation subtype. / 대소문자를 구분하는 PDF 주석 유형. */
        final String subtype;
        /** Normalized bounds in the initial page space. / 초기 쪽 공간에서 정규화한 경계. */
        final Rectangle2D rectangle;
        /** Optional set of link regions replacing the rectangle. / 사각형을 대체하는 선택 링크 영역 집합. */
        private final Shape quadrilaterals;
        /** Stored bit flags controlling display and interaction. / 표시와 상호작용을 제어하는 비트 플래그. */
        private final long flags;
        /** Optional local destination or external link. / 선택 로컬 목적지 또는 외부 링크. */
        final PdfNavigation.Target target;
        /** Source annotation properties, including optional-content and appearance references. / 선택 콘텐츠와 외형 참조를 포함한 원본 주석 속성. */
        final Map<String, PdfObject> entries;
        /** Read-only field data for an AcroForm widget. / AcroForm 위젯에 적용하는 읽기 전용 필드 자료. */
        final PdfFormField field;
        /** Estimated bytes retained outside the source annotation dictionary. / 원본 주석 사전 외부에 보관하는 추정 바이트 수. */
        private final long extraBytes;

        /** Stores validated annotation bounds and flags. / 검증한 주석 경계와 플래그를 보관한다.
         * @param subtype annotation type name / 주석 유형 이름
         * @param rectangle normalized PDF user-space rectangle / 정규화한 PDF 사용자 공간 사각형
         * @param quadrilaterals optional alternate link areas / 선택 대체 링크 영역
         * @param flags standard annotation flags / 표준 주석 플래그
         * @param target optional inert navigation description / 실행하지 않는 선택 이동 설명
         * @param entries original annotation dictionary / 원래 주석 사전
         * @param field optional widget field data / 선택 위젯 필드 자료
         * @param extraBytes retained geometry and target bytes / 보관한 영역과 이동 대상 바이트
         */
        Annotation(String subtype, Rectangle2D rectangle, Shape quadrilaterals, long flags, PdfNavigation.Target target,
                Map<String, PdfObject> entries, PdfFormField field, long extraBytes) {
            this.subtype = subtype;
            this.rectangle = rectangle;
            this.quadrilaterals = quadrilaterals;
            this.flags = flags;
            this.target = target;
            this.entries = entries;
            this.field = field;
            this.extraBytes = extraBytes;
        }

        /** Checks annotation and optional-content visibility for the current event. / 현재 이벤트에서 주석과 선택 콘텐츠의 가시성을 확인한다.
         * @param event PDF viewing or output event / PDF 보기 또는 출력 이벤트
         * @param optional optional-content settings / 선택 콘텐츠 설정
         * @return whether the annotation can be painted / 주석을 그릴 수 있는지 여부
         * @throws IOException if optional-content evaluation fails / 선택 콘텐츠 평가 실패 시
         */
        boolean visible(PdfOptionalContent.Event event, PdfOptionalContent optional) throws IOException {
            if ((flags & HIDDEN) != 0 || (flags & INVISIBLE) != 0 && !STANDARD.contains(subtype)) {
                return false;
            }
            boolean enabled = event == PdfOptionalContent.Event.PRINT ? (flags & PRINT) != 0 : (flags & NO_VIEW) == 0;
            return enabled && optional.visible(entries.get("OC"));
        }

        /** Adjusts for NoZoom and NoRotate around the original page-space top left. / 원래 쪽 공간의 왼쪽 위에서 NoZoom과 NoRotate를 보정한다.
         * @param rotation clockwise page rotation / 시계 방향 쪽 회전
         * @param zoom current viewing scale / 현재 보기 배율
         * @param event whether the annotation is displayed or printed / 주석을 화면에 표시하거나 인쇄하는 이벤트
         * @return mapping from original annotation geometry to adjusted page space / 원래 주석 영역에서 보정한 쪽 공간으로의 변환
         */
        AffineTransform placement(int rotation, double zoom, PdfOptionalContent.Event event) {
            double angle = (flags & NO_ROTATE) == 0 ? 0 : Math.toRadians(rotation);
            double scale = (flags & NO_ZOOM) == 0 || event == PdfOptionalContent.Event.PRINT ? 1 : 1 / zoom;
            AffineTransform transform = new AffineTransform();
            if (angle != 0 || scale != 1) {
                transform.translate(rectangle.getMinX(), rectangle.getMaxY());
                transform.rotate(angle);
                transform.scale(scale, scale);
                transform.translate(-rectangle.getMinX(), -rectangle.getMaxY());
            }
            return transform;
        }

        /** Reports whether the view point is in an enabled link area. / 보기 좌표가 활성 링크 영역에 있는지 판단한다.
         * @param x current PDF page x coordinate / 현재 PDF 쪽 x 좌표
         * @param y current PDF page y coordinate / 현재 PDF 쪽 y 좌표
         * @param rotation clockwise page rotation / 시계 방향 쪽 회전
         * @param zoom current viewing scale / 현재 보기 배율
         * @param optional optional-content settings / 선택 콘텐츠 설정
         * @return whether this link is the point's active target / 이 링크가 좌표의 활성 대상인지 여부
         * @throws IOException if optional-content evaluation fails / 선택 콘텐츠 평가 실패 시
         */
        boolean hit(double x, double y, int rotation, double zoom, PdfOptionalContent optional) throws IOException {
            if (target == null || (flags & READ_ONLY) != 0) {
                return false;
            }
            AffineTransform transform = placement(rotation, zoom, PdfOptionalContent.Event.VIEW);
            Shape area = quadrilaterals == null ? rectangle : quadrilaterals;
            if (transform.isIdentity()) {
                return area.contains(x, y) && visible(PdfOptionalContent.Event.VIEW, optional);
            }
            try {
                Point2D point = transform.inverseTransform(new Point2D.Double(x, y), null);
                return area.contains(point) && visible(PdfOptionalContent.Event.VIEW, optional);
            } catch (NoninvertibleTransformException e) {
                return false;
            }
        }

        /** Returns the URI adjusted for a link requesting annotation-local click coordinates. / 주석 로컬 클릭 좌표를 요청하는 링크에 맞춘 URI를 반환한다.
         * @param point hit point in initial page space / 초기 쪽 공간에서 선택한 점
         * @param rotation clockwise page rotation / 시계 방향 쪽 회전
         * @param zoom current viewing scale / 현재 보기 배율
         * @return external link URI or null for a local destination / 외부 링크 URI 또는 로컬 목적지이면 null
         */
        URI activatedUri(Point2D point, int rotation, double zoom) {
            URI uri = target.uri;
            if (uri == null || !target.map) {
                return uri;
            }
            try {
                Point2D local = placement(rotation, zoom, PdfOptionalContent.Event.VIEW).inverseTransform(point, null);
                long x = Math.round(local.getX() - rectangle.getMinX());
                long y = Math.round(rectangle.getMaxY() - local.getY());
                String text = uri.toASCIIString();
                int fragment = text.indexOf('#');
                String suffix = fragment < 0 ? "" : text.substring(fragment);
                String path = fragment < 0 ? text : text.substring(0, fragment);
                return URI.create(path + (path.indexOf('?') < 0 ? "?" : "&") + x + "," + y + suffix);
            } catch (NoninvertibleTransformException e) {
                return uri;
            }
        }
    }

    /** Open document for annotation attributes and object references. / 주석 속성과 객체 참조를 읽을 열린 문서. */
    private final PdfFile file;
    /** Page and navigation metadata for this document. / 이 문서의 쪽과 이동 메타데이터. */
    private final PdfCatalog catalog;
    /** Access-ordered cache of immutable parsed page annotation lists. / 접근 순서로 보관하는 불변 쪽 주석 목록 캐시. */
    private final Map<Integer, List<Annotation>> cache = new LinkedHashMap<Integer, List<Annotation>>(16, .75f, true);

    /** Creates a reusable annotation reader for the given document. / 지정한 문서에서 다시 쓸 주석 판독기를 만든다.
     * @param file open PDF file / 열린 PDF 파일
     * @param catalog owning page catalog / 원래 쪽 카탈로그
     */
    PdfAnnotations(PdfFile file, PdfCatalog catalog) {
        this.file = file;
        this.catalog = catalog;
    }

    /** Returns a page's annotations in stacking order. / 쪽 주석을 쌓는 순서대로 반환한다.
     * @param pageIndex zero-based page index / 0부터 시작하는 쪽 번호
     * @return read-only parsed annotation list / 읽기 전용 해석한 주석 목록
     * @throws IOException on a malformed array or exceeded bounds / 배열 오류 또는 한도 초과 시
     */
    synchronized List<Annotation> page(int pageIndex) throws IOException {
        Integer key = Integer.valueOf(pageIndex);
        List<Annotation> annotations = cache.get(key);
        if (annotations == null) {
            annotations = read(catalog.pages().get(pageIndex).dictionary.get("Annots"));
            if (cache.size() == CACHE_PAGES) {
                cache.remove(cache.keySet().iterator().next());
            }
            cache.put(key, annotations);
        }
        return annotations;
    }

    /** Finds the topmost active link at a point in the initial PDF page space. / 초기 PDF 쪽 공간의 점에서 가장 위 활성 링크를 찾는다.
     * @param pageIndex zero-based page index / 0부터 시작하는 쪽 번호
     * @param x initial page x coordinate / 초기 쪽 x 좌표
     * @param y initial page y coordinate / 초기 쪽 y 좌표
     * @param zoom current viewing scale / 현재 보기 배율
     * @param optional optional-content settings / 선택 콘텐츠 설정
     * @return matching annotation or null / 일치하는 주석 또는 null
     * @throws IOException if annotation or optional content cannot be read / 주석 또는 선택 콘텐츠를 읽을 수 없을 때
     */
    Annotation linkAt(int pageIndex, double x, double y, double zoom, PdfOptionalContent optional) throws IOException {
        PdfCatalog.Page page = catalog.pages().get(pageIndex);
        PdfCatalog.Box crop = page.cropBox;
        if (x < crop.left || x > crop.right || y < crop.bottom || y > crop.top) {
            return null;
        }
        List<Annotation> annotations = page(pageIndex);
        // 마지막에 그려지는 주석부터 확인해서 겹친 링크의 표시 순서를 유지한다.
        for (int i = annotations.size() - 1; i >= 0; i--) {
            Annotation annotation = annotations.get(i);
            if (annotation.hit(x, y, page.rotation, zoom, optional)) {
                return annotation;
            }
        }
        return null;
    }

    /** Selects an annotation's normal appearance stream or its requested state. / 주석의 보통 외형 스트림 또는 요청한 상태를 고른다.
     * @param annotation annotation whose appearance is requested / 외형을 요청할 주석
     * @return appearance form stream or null if absent / 외형 폼 스트림 또는 누락되었으면 null
     * @throws IOException on invalid appearance metadata / 외형 메타데이터가 잘못되었을 때
     */
    PdfFile.Indirect normalAppearance(Annotation annotation) throws IOException {
        PdfObject appearances = file.resolve(annotation.entries.get("AP"));
        if (PdfCatalog.missing(appearances)) {
            return null;
        }
        PdfObject normal = PdfCatalog.dictionary(appearances, "annotation AP").get("N");
        PdfFile.Indirect stream = appearanceStream(normal);
        if (stream != null) {
            return stream;
        }
        PdfObject states = file.resolve(normal);
        if (PdfCatalog.missing(states)) {
            return null;
        }
        Map<String, PdfObject> map = PdfCatalog.dictionary(states, "annotation N");
        PdfObject name = file.resolve(annotation.entries.get("AS"));
        if (PdfCatalog.missing(name)) {
            // 저장한 AS가 없으면 해당 필드의 현재 이름과 Off 외형을 차례로 확인한다.
            if (annotation.field != null && "Btn".equals(annotation.field.type)) {
                PdfFile.Indirect current = appearanceStream(map.get(annotation.field.state));
                return current == null ? appearanceStream(map.get("Off")) : current;
            }
            return null;
        }
        if (name.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Invalid PDF annotation appearance state", 0);
        }
        return appearanceStream(map.get(name.name()));
    }

    /** Resolves a reference if it points directly to a form appearance stream. / 참조가 폼 외형 스트림을 직접 가리키면 해석한다.
     * @param raw unknown annotation appearance object / 아직 해석하지 않은 주석 외형 객체
     * @return appearance stream, or null for another object type / 외형 스트림 또는 다른 종류의 객체이면 null
     * @throws IOException when a referenced object cannot be read / 참조한 객체를 읽을 수 없을 때
     */
    private PdfFile.Indirect appearanceStream(PdfObject raw) throws IOException {
        if (raw == null || raw.type != PdfObject.Type.REFERENCE) {
            return null;
        }
        PdfFile.Indirect stream = file.object(raw.reference());
        return stream != null && stream.streamOffset >= 0 ? stream : null;
    }

    /** Validates and reads the page's optional annotation array. / 쪽의 선택 주석 배열을 검증하고 읽는다.
     * @param input array or reference in the page dictionary / 쪽 사전의 배열 또는 참조
     * @return immutable annotation entries / 불변 주석 항목
     * @throws IOException on a malformed array, cancellation or a limit failure / 배열 오류·취소 또는 한도 초과 시
     */
    private List<Annotation> read(PdfObject input) throws IOException {
        PdfObject array = file.resolve(input);
        if (PdfCatalog.missing(array)) {
            return Collections.emptyList();
        }
        if (array.type != PdfObject.Type.ARRAY) {
            throw PdfLexer.error("Expected a PDF Annots array", 0);
        }
        if (array.items().size() > MAX_ANNOTATIONS) {
            throw PdfLexer.limit("PDF page exceeds its annotation count budget", 0);
        }
        long retained = 0;
        List<Annotation> annotations = new ArrayList<Annotation>();
        // 개별 주석의 형식 오류에는 다음 주석을 확인하고 작업 한도와 중단은 호출자에게 전달한다.
        for (PdfObject value : array.items()) {
            PdfInput.checkInterrupted();
            try {
                PdfObject raw = file.resolve(value);
                Map<String, PdfObject> entries = PdfCatalog.dictionary(raw, "annotation");
                Annotation annotation = annotation(entries);
                retained += 256 + raw.retainedBytes() + annotation.extraBytes;
                if (retained > 1024 * 1024) {
                    throw PdfLexer.limit("PDF annotation metadata exceeds its memory budget", 0);
                }
                annotations.add(annotation);
            } catch (PdfException e) {
                if (e.getKind() != PdfException.Kind.INVALID_FORMAT) {
                    throw e;
                }
            }
        }
        return Collections.unmodifiableList(annotations);
    }

    /** Parses the common properties and optional navigation data from one annotation. / 주석 하나의 공통 속성과 선택 이동 자료를 해석한다.
     * @param entries annotation dictionary / 주석 사전
     * @return validated annotation descriptors / 검증한 주석 설명
     * @throws IOException on invalid or excessive metadata / 메타데이터 오류 또는 한도 초과 시
     */
    private Annotation annotation(Map<String, PdfObject> entries) throws IOException {
        PdfObject subtype = file.resolve(entries.get("Subtype"));
        if (subtype == null || subtype.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Expected PDF annotation Subtype", 0);
        }
        Rectangle2D bounds = rectangle(file, file.resolve(entries.get("Rect")), "annotation Rect");
        PdfObject flags = file.resolve(entries.get("F"));
        if (!PdfCatalog.missing(flags) && (flags.type != PdfObject.Type.INTEGER || flags.integerValue() < 0)) {
            throw PdfLexer.error("Invalid PDF annotation flags", 0);
        }
        PdfNavigation.Target target = null;
        Shape quads = null;
        long extraBytes = 0;
        PdfFormField field = null;
        if ("Link".equals(subtype.name())) {
            try {
                target = catalog.navigation().target(entries, true);
            } catch (PdfException e) {
                if (e.getKind() != PdfException.Kind.INVALID_FORMAT) {
                    throw e;
                }
            }
            try {
                PdfObject points = file.resolve(entries.get("QuadPoints"));
                quads = quadrilaterals(points, bounds);
                if (quads != null) {
                    extraBytes += 25L * points.items().size();
                }
            } catch (PdfException e) {
                if (e.getKind() != PdfException.Kind.INVALID_FORMAT) {
                    throw e;
                }
            }
            if (target != null && target.uri != null) {
                extraBytes += 2L * target.uri.toString().length();
            }
        } else if ("Widget".equals(subtype.name())) {
            try {
                field = PdfFormField.read(file, catalog, entries);
                if (field != null) {
                    extraBytes += field.retainedBytes();
                }
            } catch (PdfException e) {
                // 필드 연결 오류가 있어도 주석의 명시 외형은 그대로 사용할 수 있다.
                if (e.getKind() != PdfException.Kind.INVALID_FORMAT) {
                    throw e;
                }
            }
        }
        return new Annotation(subtype.name(), bounds, quads, PdfCatalog.missing(flags) ? 0 : flags.integerValue(), target, entries, field, extraBytes);
    }

    /** Normalizes a PDF rectangle after checking its finite coordinate range. / 유한한 좌표 범위를 점검한 뒤 PDF 사각형을 정규화한다.
     * @param file document resolving vector entries / 벡터 항목을 해석할 문서
     * @param input resolved rectangle array / 해석한 사각형 배열
     * @param name diagnostic field name / 진단용 필드 이름
     * @return normalized page-space rectangle / 정규화한 쪽 공간 사각형
     * @throws IOException on invalid coordinates or array format / 좌표 또는 배열 형식이 잘못되었을 때
     */
    static Rectangle2D rectangle(PdfFile file, PdfObject input, String name) throws IOException {
        double[] points = PdfColorSpace.numbers(file, input, name, 4, null);
        // 비유한 값이나 과도한 좌표를 영역 처리에 전달하지 않는다.
        for (double point : points) {
            if (!(Math.abs(point) <= MAX_COORDINATE)) {
                throw PdfLexer.error("Invalid PDF coordinate in " + name, 0);
            }
        }
        return new Rectangle2D.Double(Math.min(points[0], points[2]), Math.min(points[1], points[3]),
                Math.abs(points[2] - points[0]), Math.abs(points[3] - points[1]));
    }

    /** Creates the combined link quadrilaterals, falling back to Rect for invalid points. / 링크 사변형을 합치고 점이 잘못되었으면 Rect를 사용한다.
     * @param input resolved optional point array / 해석한 선택 점 배열
     * @param bounds parent annotation rectangle / 상위 주석 사각형
     * @return combined link region or null to use Rect / 합친 링크 영역 또는 Rect를 쓰면 null
     * @throws IOException on reference resolution or geometry work limit failure / 참조 해석 실패 또는 영역 작업 한도 초과 시
     */
    private Shape quadrilaterals(PdfObject input, Rectangle2D bounds) throws IOException {
        if (PdfCatalog.missing(input) || input.type != PdfObject.Type.ARRAY || input.items().isEmpty() || (input.items().size() & 7) != 0) {
            return null;
        }
        if (input.items().size() / 8 > MAX_QUADS) {
            throw PdfLexer.limit("PDF link exceeds its quadrilateral budget", 0);
        }
        List<PdfObject> coordinates = input.items();
        Path2D.Double region = new Path2D.Double(Path2D.WIND_NON_ZERO, coordinates.size() / 8 * 5);
        double[] values = new double[8];
        // 모든 사변형이 Rect 안에 있어야 하며 하나라도 오류가 있으면 Rect로 되돌린다.
        for (int first = 0; first < coordinates.size(); first += 8) {
            // 각 꼭짓점의 x와 y를 순서대로 읽는다.
            for (int i = 0; i < values.length; i++) {
                PdfObject value = file.resolve(coordinates.get(first + i));
                if (value == null || value.type != PdfObject.Type.INTEGER && value.type != PdfObject.Type.REAL) {
                    return null;
                }
                values[i] = value.numberValue();
                boolean horizontal = (i & 1) == 0;
                if (!(values[i] >= (horizontal ? bounds.getMinX() : bounds.getMinY())
                        && values[i] <= (horizontal ? bounds.getMaxX() : bounds.getMaxY()))) {
                    return null;
                }
            }
            if (!appendQuad(region, values)) {
                return null;
            }
        }
        return region;
    }

    /** Adds a convex quadrilateral, accepting both counterclockwise and row-wise vertex ordering. / 반시계 방향 또는 행 순서로 지정한 볼록 사변형을 추가한다.
     * @param region accumulated link region / 누적 링크 영역
     * @param values four coordinate pairs / 좌표 쌍 네 개
     * @return whether the points define a nondegenerate convex quadrilateral / 점들이 퇴화하지 않은 볼록 사변형을 이루는지 여부
     */
    private static boolean appendQuad(Path2D.Double region, double[] values) {
        double centerX = (values[0] + values[2] + values[4] + values[6]) / 4;
        double centerY = (values[1] + values[3] + values[5] + values[7]) / 4;
        int[] order = new int[4];
        double[] angles = new double[4];
        // 중심에서 본 각도를 삽입 정렬하여 교차하는 꼭짓점 순서도 정상화한다.
        for (int i = 0; i < 4; i++) {
            double angle = Math.atan2(values[i * 2 + 1] - centerY, values[i * 2] - centerX);
            int place = i;
            // 현재 각도보다 큰 항목을 뒤로 한 칸씩 옮긴다.
            while (place > 0 && angles[place - 1] > angle) {
                angles[place] = angles[place - 1];
                order[place] = order[place - 1];
                place--;
            }
            angles[place] = angle;
            order[place] = i * 2;
        }
        // 연속하는 각 모서리가 같은 방향으로 꺾여야 볼록한 링크 영역이 된다.
        for (int i = 0; i < 4; i++) {
            int a = order[i];
            int b = order[(i + 1) & 3];
            int c = order[(i + 2) & 3];
            if ((values[b] - values[a]) * (values[c + 1] - values[b + 1])
                    - (values[b + 1] - values[a + 1]) * (values[c] - values[b]) <= 0) {
                return false;
            }
        }
        region.moveTo(values[order[0]], values[order[0] + 1]);
        // 동일한 방향으로 경로를 닫아 겹친 링크 영역도 함께 포함한다.
        for (int i = 1; i < 4; i++) {
            region.lineTo(values[order[i]], values[order[i] + 1]);
        }
        region.closePath();
        return true;
    }
}
