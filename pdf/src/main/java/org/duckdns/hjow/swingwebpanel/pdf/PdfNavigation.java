package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;

/** Reads PDF navigation targets without running document actions. / 문서 동작을 실행하지 않고 PDF 이동 대상을 읽는다. */
final class PdfNavigation {
    /** Explicit destination view variants defined in PDF 1.7 table 151. / PDF 1.7 표 151의 명시 목적지 보기 종류. */
    enum View {
        /** Position and magnify at the specified corner. / 지정한 모서리에 배치하고 확대한다. */
        POSITION("XYZ", 3),
        /** Fit the page within the viewport. / 뷰포트에 쪽을 맞춘다. */
        PAGE("Fit", 0),
        /** Fit the page width and an optional top coordinate. / 쪽 너비와 선택 위쪽 좌표를 맞춘다. */
        WIDTH("FitH", 1),
        /** Fit the page height and an optional left coordinate. / 쪽 높이와 선택 왼쪽 좌표를 맞춘다. */
        HEIGHT("FitV", 1),
        /** Fit a specified rectangle. / 지정한 사각형을 맞춘다. */
        RECTANGLE("FitR", 4),
        /** Fit the bounding box of the page content. / 쪽 콘텐츠의 경계 상자를 맞춘다. */
        CONTENT("FitB", 0),
        /** Fit the content width and an optional top coordinate. / 콘텐츠 너비와 선택 위쪽 좌표를 맞춘다. */
        CONTENT_WIDTH("FitBH", 1),
        /** Fit the content height and an optional left coordinate. / 콘텐츠 높이와 선택 왼쪽 좌표를 맞춘다. */
        CONTENT_HEIGHT("FitBV", 1);

        /** Exact PDF name of the view. / 보기의 정확한 PDF 이름. */
        final String name;
        /** Number of position operands following the view name. / 보기 이름 뒤에 오는 위치 피연산자 수. */
        final int parameters;

        /** Sets the PDF name and parameter count of a view. / 보기의 PDF 이름과 매개변수 수를 지정한다.
         * @param name PDF view name / PDF 보기 이름
         * @param parameters number of additional parameters / 추가 매개변수 수
         */
        View(String name, int parameters) {
            this.name = name;
            this.parameters = parameters;
        }
    }

    /** Local page position and magnification requested by a destination. / 목적지가 요청하는 로컬 쪽 위치와 확대율. */
    static final class Destination {
        /** Zero-based page index. / 0부터 시작하는 쪽 번호. */
        final int page;
        /** Page display mode. / 쪽 표시 모드. */
        final View view;
        /** Optional left coordinate in default user space. / 기본 사용자 공간의 선택 왼쪽 좌표. */
        final Double left;
        /** Optional bottom coordinate in default user space. / 기본 사용자 공간의 선택 아래쪽 좌표. */
        final Double bottom;
        /** Optional right coordinate in default user space. / 기본 사용자 공간의 선택 오른쪽 좌표. */
        final Double right;
        /** Optional top coordinate in default user space. / 기본 사용자 공간의 선택 위쪽 좌표. */
        final Double top;
        /** Optional positive magnification in multiples of the default scale. / 기본 배율의 배수로 나타낸 선택 양의 확대율. */
        final Double zoom;

        /** Stores parameters for the selected view, keeping unspecified values null. / 선택한 보기의 매개변수를 보관하고 생략한 값은 null로 둔다.
         * @param page zero-based page index / 0부터 시작하는 쪽 번호
         * @param view destination view / 목적지 보기
         * @param left optional left coordinate / 선택 왼쪽 좌표
         * @param bottom optional bottom coordinate / 선택 아래쪽 좌표
         * @param right optional right coordinate / 선택 오른쪽 좌표
         * @param top optional top coordinate / 선택 위쪽 좌표
         * @param zoom optional magnification factor / 선택 확대율
         */
        Destination(int page, View view, Double left, Double bottom, Double right, Double top, Double zoom) {
            this.page = page;
            this.view = view;
            this.left = left;
            this.bottom = bottom;
            this.right = right;
            this.top = top;
            this.zoom = zoom;
        }
    }

    /** Resolved local destination or external URI description. / 해석한 로컬 목적지 또는 외부 URI 설명. */
    static final class Target {
        /** Local destination, if present. / 있는 경우 로컬 목적지. */
        final Destination destination;
        /** External URI reference with an optional document base already applied. / 선택 문서 기준 주소를 적용한 외부 URI 참조. */
        final URI uri;
        /** Whether a link requests the click coordinates in its URI. / 링크가 URI에 클릭 좌표를 요청하는지 여부. */
        final boolean map;

        /** Stores the target of an item without performing the action. / 동작을 수행하지 않고 항목의 대상을 보관한다.
         * @param destination local view or null / 로컬 보기 또는 null
         * @param uri external URI or null / 외부 URI 또는 null
         * @param map whether the URI needs annotation click coordinates / URI가 주석 클릭 좌표를 필요로 하는지 여부
         */
        Target(Destination destination, URI uri, boolean map) {
            this.destination = destination;
            this.uri = uri;
            this.map = map;
        }
    }

    /** Owning PDF used to resolve action and destination objects. / 동작과 목적지 객체를 해석할 원본 PDF. */
    private final PdfFile file;
    /** Catalog providing exact page references and named trees. / 정확한 쪽 참조와 이름 트리를 제공하는 카탈로그. */
    private final PdfCatalog catalog;
    /** Lazily read dictionary for PDF 1.1 name destinations. / 필요할 때 읽는 PDF 1.1 이름 목적지 사전. */
    private Map<String, PdfObject> legacy;
    /** Lazily read PDF 1.2 byte-string destinations. / 필요할 때 읽는 PDF 1.2 바이트 문자열 목적지. */
    private PdfTree names;

    /** Creates one reusable navigation resolver for the document. / 문서에서 재사용할 이동 해석기를 만든다.
     * @param file open PDF / 열린 PDF
     * @param catalog resolved catalog / 해석한 카탈로그
     */
    PdfNavigation(PdfFile file, PdfCatalog catalog) {
        this.file = file;
        this.catalog = catalog;
    }

    /** Resolves an item's destination or supported action without executing it. / 항목의 목적지 또는 지원하는 동작을 실행하지 않고 해석한다.
     * @param item outline or annotation dictionary / 개요 또는 주석 사전
     * @param annotation whether the action may use annotation click coordinates / 동작이 주석 클릭 좌표를 사용할 수 있는지 여부
     * @return target or null when absent or outside the supported action types / 대상 또는 누락되었거나 지원하는 동작 종류가 아니면 null
     * @throws IOException on a malformed destination or supported action / 목적지 또는 지원 유형의 동작이 잘못되었을 때
     */
    Target target(Map<String, PdfObject> item, boolean annotation) throws IOException {
        PdfObject value = file.resolve(item.get("Dest"));
        if (!PdfCatalog.missing(value)) {
            return local(destination(value));
        }
        PdfObject raw = file.resolve(item.get("A"));
        if (PdfCatalog.missing(raw)) {
            return null;
        }
        Map<String, PdfObject> action = PdfCatalog.dictionary(raw, "action");
        PdfObject type = file.resolve(action.get("S"));
        if (type == null || type.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Invalid PDF action subtype", 0);
        }
        // 현재 문서 GoTo와 URI만 대상으로 제공하고 후속 동작 체인은 해석하지 않는다.
        if ("GoTo".equals(type.name())) {
            return local(destination(file.resolve(action.get("D"))));
        }
        if ("URI".equals(type.name())) {
            return uri(action, annotation);
        }
        return null;
    }

    /** Wraps an existing destination as a local navigation action. / 기존 목적지를 로컬 이동 동작으로 감싼다.
     * @param destination resolved destination or null / 해석한 목적지 또는 null
     * @return local target or null / 로컬 대상 또는 null
     */
    private static Target local(Destination destination) {
        return destination == null ? null : new Target(destination, null, false);
    }

    /** Resolves a direct or named destination into its page and view. / 직접 목적지 또는 이름 목적지를 쪽과 보기로 해석한다.
     * @param resolved direct destination object / 직접 목적지 객체
     * @return validated destination or null for an unresolved name or page / 검증한 목적지 또는 이름이나 쪽을 찾을 수 없으면 null
     * @throws IOException on a malformed destination object / 목적지 객체가 잘못되었을 때
     */
    Destination destination(PdfObject resolved) throws IOException {
        PdfObject value = resolved;
        if (PdfCatalog.missing(value)) {
            return null;
        }
        // 이름과 바이트 문자열은 각각 PDF 1.1 사전과 PDF 1.2 이름 트리에서 찾는다.
        if (value.type == PdfObject.Type.NAME || value.type == PdfObject.Type.STRING) {
            value = file.resolve(named(value));
            if (PdfCatalog.missing(value)) {
                return null;
            }
            if (value.type == PdfObject.Type.DICTIONARY) {
                value = file.resolve(value.entries().get("D"));
            }
        }
        if (value == null || value.type != PdfObject.Type.ARRAY || value.items().size() < 2
                || value.items().get(0).type != PdfObject.Type.REFERENCE) {
            throw PdfLexer.error("Invalid PDF local destination array", 0);
        }
        List<PdfObject> fields = value.items();
        View view = view(file.resolve(fields.get(1)));
        if (fields.size() != view.parameters + 2) {
            throw PdfLexer.error("Invalid PDF destination parameter count", 0);
        }
        int page = catalog.pageIndex(fields.get(0).reference());
        if (page < 0) {
            return null;
        }
        return view(page, view, fields);
    }

    /** Looks up the representation-specific named destination table. / 표현 방식에 맞는 이름 목적지 표를 검색한다.
     * @param key direct name or byte string / 직접 이름 또는 바이트 문자열
     * @return unresolved destination definition, if present / 존재하면 참조를 아직 해석하지 않은 목적지 정의
     * @throws IOException if the named destination table is malformed / 이름 목적지 표가 잘못되었을 때
     */
    private synchronized PdfObject named(PdfObject key) throws IOException {
        if (key.type == PdfObject.Type.STRING) {
            if (names == null) {
                names = catalog.names("Dests");
            }
            return names.name(key.stringBytes());
        }
        if (legacy == null) {
            PdfObject raw = file.resolve(catalog.entries().get("Dests"));
            if (PdfCatalog.missing(raw)) {
                return null;
            }
            legacy = PdfCatalog.dictionary(raw, "Dests");
        }
        return legacy.get(key.name());
    }

    /** Finds the syntax class of a destination view. / 목적지 보기의 구문 종류를 찾는다.
     * @param name resolved PDF name / 해석한 PDF 이름
     * @return supported view definition / 지원하는 보기 정의
     * @throws PdfException if the view cannot be identified / 보기 종류를 알아낼 수 없을 때
     */
    private static View view(PdfObject name) throws PdfException {
        if (name != null && name.type == PdfObject.Type.NAME) {
            // 정해진 여덟 가지 이름을 대소문자까지 정확히 비교한다.
            for (View candidate : View.values()) {
                if (candidate.name.equals(name.name())) {
                    return candidate;
                }
            }
        }
        throw PdfLexer.error("Invalid PDF destination view", 0);
    }

    /** Maps the operands of the selected view to named position parameters. / 선택한 보기의 피연산자를 이름이 있는 위치 매개변수에 대응시킨다.
     * @param page indexed local page / 인덱스를 찾은 로컬 쪽
     * @param view destination view / 목적지 보기
     * @param fields view array including the page reference / 쪽 참조를 포함한 보기 배열
     * @return positioned local destination / 위치를 지정한 로컬 목적지
     * @throws IOException on malformed coordinates or magnification / 좌표나 확대율이 잘못되었을 때
     */
    private Destination view(int page, View view, List<PdfObject> fields) throws IOException {
        switch (view) {
            case POSITION:
                Double zoom = number(fields.get(4), true);
                if (zoom != null && zoom.doubleValue() < 0) {
                    throw PdfLexer.error("Negative PDF destination zoom", 0);
                }
                return new Destination(page, view, number(fields.get(2), true), null, null, number(fields.get(3), true),
                        zoom != null && zoom.doubleValue() == 0 ? null : zoom);
            case WIDTH: case CONTENT_WIDTH:
                return new Destination(page, view, null, null, null, number(fields.get(2), true), null);
            case HEIGHT: case CONTENT_HEIGHT:
                return new Destination(page, view, number(fields.get(2), true), null, null, null, null);
            case RECTANGLE:
                Double left = number(fields.get(2), false);
                Double bottom = number(fields.get(3), false);
                Double right = number(fields.get(4), false);
                Double top = number(fields.get(5), false);
                if (right.doubleValue() <= left.doubleValue() || top.doubleValue() <= bottom.doubleValue()) {
                    throw PdfLexer.error("Empty or reversed PDF destination rectangle", 0);
                }
                return new Destination(page, view, left, bottom, right, top, null);
            default:
                return new Destination(page, view, null, null, null, null, null);
        }
    }

    /** Converts a view coordinate without replacing explicit nulls. / 명시적으로 지정한 null을 바꾸지 않고 보기 좌표를 변환한다.
     * @param input number, reference or null object / 숫자·참조·null 객체
     * @param optional whether null is accepted / null을 허용하는지 여부
     * @return finite coordinate or null / 유한한 좌표 또는 null
     * @throws IOException on an invalid value or reference / 값 또는 참조가 잘못되었을 때
     */
    private Double number(PdfObject input, boolean optional) throws IOException {
        PdfObject value = file.resolve(input);
        if (optional && PdfCatalog.missing(value)) {
            return null;
        }
        if (value == null || value.type != PdfObject.Type.INTEGER && value.type != PdfObject.Type.REAL) {
            throw PdfLexer.error("Expected a number in PDF destination", 0);
        }
        double number = value.numberValue();
        if (Double.isInfinite(number) || Double.isNaN(number)) {
            throw PdfLexer.error("Invalid PDF destination number", 0);
        }
        return Double.valueOf(number);
    }

    /** Resolves an external URI against a declared base and retains an optional map flag. / 외부 URI를 선언한 기준 주소에 맞춰 해석하고 선택 맵 플래그를 보관한다.
     * @param action URI action dictionary / URI 동작 사전
     * @param annotation whether click coordinates can be used / 클릭 좌표를 사용할 수 있는지 여부
     * @return external target for the caller's navigation policy / 호출자 이동 정책에서 사용할 외부 대상
     * @throws IOException on invalid URI syntax or properties / URI 구문이나 속성이 잘못되었을 때
     */
    private Target uri(Map<String, PdfObject> action, boolean annotation) throws IOException {
        URI uri = parseUri(file.resolve(action.get("URI")));
        if (!uri.isAbsolute()) {
            PdfObject config = file.resolve(catalog.entries().get("URI"));
            if (!PdfCatalog.missing(config)) {
                PdfObject base = file.resolve(PdfCatalog.dictionary(config, "URI").get("Base"));
                if (!PdfCatalog.missing(base)) {
                    uri = resolveUri(parseUri(base), uri);
                }
            }
        }
        PdfObject map = annotation ? file.resolve(action.get("IsMap")) : null;
        if (!PdfCatalog.missing(map) && map.type != PdfObject.Type.BOOLEAN) {
            throw PdfLexer.error("Invalid PDF URI IsMap flag", 0);
        }
        return new Target(null, uri, !PdfCatalog.missing(map) && map.booleanValue());
    }

    /** Resolves a URI while retaining the path of a query-only reference. / 쿼리 전용 참조에서 경로를 유지하며 URI를 해석한다.
     * @param base document base / 문서 기준 주소
     * @param relative URI reference / URI 참조
     * @return combined URI / 결합 URI
     */
    private static URI resolveUri(URI base, URI relative) {
        if (base.isOpaque() || relative.getRawAuthority() != null || !"".equals(relative.getRawPath())
                || relative.getRawQuery() == null && relative.getRawFragment() != null) {
            return base.resolve(relative);
        }
        // 바뀌는 항목이 쿼리나 빈 참조뿐이면 기준 주소의 마지막 경로 부분도 유지한다.
        String text = base.toASCIIString();
        int fragment = text.indexOf('#');
        if (fragment >= 0) {
            text = text.substring(0, fragment);
        }
        int query = text.indexOf('?');
        if (relative.getRawQuery() != null && query >= 0) {
            text = text.substring(0, query);
        }
        return URI.create(text + relative.toASCIIString());
    }

    /** Parses the PDF ASCII byte representation of a URI. / URI의 PDF ASCII 바이트 표현을 해석한다.
     * @param raw direct PDF URI string / 직접 PDF URI 문자열
     * @return parsed URI or relative reference / 해석한 URI 또는 상대 참조
     * @throws IOException on missing, oversized or invalid URI text / URI 텍스트가 누락되거나 너무 크거나 잘못되었을 때
     */
    private static URI parseUri(PdfObject raw) throws IOException {
        if (raw == null || raw.type != PdfObject.Type.STRING) {
            throw PdfLexer.error("Expected a PDF URI string", 0);
        }
        byte[] bytes = raw.stringBytes();
        if (bytes.length > 8192) {
            throw PdfLexer.limit("PDF URI exceeds its length budget", 0);
        }
        // 허용한 7비트 문자를 그대로 읽어 URI의 퍼센트 이스케이프를 보존한다.
        for (byte code : bytes) {
            if (code < 0) {
                throw PdfLexer.error("Expected ASCII text in PDF URI", 0);
            }
        }
        try {
            return new URI(new String(bytes, "US-ASCII"));
        } catch (URISyntaxException e) {
            throw PdfLexer.error("Invalid PDF URI reference", 0);
        }
    }
}
