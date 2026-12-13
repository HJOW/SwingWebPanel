package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Resolves the document catalog and enumerates the page tree in display order. / 문서 카탈로그를 해석하고 쪽 트리를 표시 순서로 나열한다. */
final class PdfCatalog {

    /** Normalized rectangle in the PDF default user space. / PDF 기본 사용자 공간에서 정규화한 사각형. */
    static final class Box {
        /** Left coordinate in PDF units. / PDF 단위의 왼쪽 좌표. */
        final double left;
        /** Bottom coordinate in PDF units. / PDF 단위의 아래쪽 좌표. */
        final double bottom;
        /** Right coordinate in PDF units. / PDF 단위의 오른쪽 좌표. */
        final double right;
        /** Top coordinate in PDF units. / PDF 단위의 위쪽 좌표. */
        final double top;

        /** Creates a rectangle from ordered corners. / 정렬한 모서리 좌표로 사각형을 만든다.
         * @param left lower x coordinate / 왼쪽 좌표
         * @param bottom lower y coordinate / 아래쪽 좌표
         * @param right upper x coordinate / 오른쪽 좌표
         * @param top upper y coordinate / 위쪽 좌표
         */
        Box(double left, double bottom, double right, double top) {
            this.left = left;
            this.bottom = bottom;
            this.right = right;
            this.top = top;
        }
    }

    /** One page dictionary with resolved inherited geometry. / 상속한 영역을 해석한 쪽 사전. */
    static final class Page {
        /** Original page reference, if the node is indirect. / 간접 노드인 쪽의 원래 참조. */
        final PdfObject.Reference reference;
        /** Direct source page dictionary after resolving the reference. / 참조를 따라가서 얻은 원래 직접 쪽 사전. */
        final Map<String, PdfObject> dictionary;
        /** Effective resolved Resources object. / 참조를 해석한 최종 Resources 객체. */
        final PdfObject resources;
        /** Physical media extent in default user space. / 기본 사용자 공간의 매체 영역. */
        final Box mediaBox;
        /** Visible rectangle clipped to the media extent. / 매체 영역에 맞춰 자른 표시 영역. */
        final Box cropBox;
        /** Clockwise page rotation in degrees, normalized to one turn. / 한 바퀴 범위로 정규화한 시계 방향 회전 각도. */
        final int rotation;
        /** Size of a default user unit in multiples of 1/72 inch. / 1/72인치 단위로 표시한 기본 사용자 단위의 크기. */
        final double userUnit;

        /** Creates page metadata for subsequent content and rendering steps. / 콘텐츠를 읽고 그릴 때 사용할 쪽 정보를 만든다.
         * @param reference page reference or null / 쪽 참조 또는 null
         * @param dictionary direct page dictionary / 직접 쪽 사전
         * @param resources inherited resources value / 상속을 적용한 리소스 값
         * @param mediaBox media extent / 매체 영역
         * @param cropBox visible extent / 표시 영역
         * @param rotation clockwise angle / 시계 방향 각도
         * @param userUnit scale of default user space / 기본 사용자 공간의 단위 배율
         */
        Page(PdfObject.Reference reference, Map<String, PdfObject> dictionary, PdfObject resources,
                Box mediaBox, Box cropBox, int rotation, double userUnit) {
            this.reference = reference;
            this.dictionary = dictionary;
            this.resources = resources;
            this.mediaBox = mediaBox;
            this.cropBox = cropBox;
            this.rotation = rotation;
            this.userUnit = userUnit;
        }
    }

    /** Maximum path length in the page tree. / 쪽 트리의 최대 경로 길이. */
    private static final int MAX_DEPTH = 100;
    /** Maximum distinct page and branch dictionaries visited. / 읽을 수 있는 쪽과 가지 사전의 최대 수. */
    private static final int MAX_NODES = 32768;

    /** Document used to resolve indirect page objects. / 간접 쪽 객체를 해석할 문서. */
    private final PdfFile file;
    /** The resolved catalog dictionary. / 참조를 해석한 카탈로그 사전. */
    private final Map<String, PdfObject> catalog;
    /** Pages in the order of their parent Kids arrays. / 부모 Kids 배열 순서의 쪽 목록. */
    private final List<Page> pages = new ArrayList<Page>();
    /** Display indices keyed by original page object number. / 원래 쪽 객체 번호를 키로 쓰는 표시 인덱스. */
    private final Map<Integer, Integer> indices = new HashMap<Integer, Integer>();
    /** Lazily prepared document label ranges. / 필요한 시점에 준비하는 문서 레이블 범위. */
    private PdfPageLabels labels;
    /** Shared lookup of destinations used by outline and annotation items. / 개요와 주석 항목이 함께 쓰는 목적지 검색기. */
    private final PdfNavigation navigation;
    /** Lazily read document outline. / 필요한 시점에 읽는 문서 개요. */
    private List<PdfOutline.Item> outline;

    /** Opens a catalog from the latest trailer's Root reference. / 최신 트레일러의 Root 참조에서 카탈로그를 연다.
     * @param file open PDF file / 열린 PDF 파일
     * @throws IOException if the catalog, page tree or input is invalid / 카탈로그·쪽 트리·입력 오류 시
     */
    PdfCatalog(PdfFile file) throws IOException {
        this.file = file;
        catalog = dictionary(file.resolve(file.trailer("Root")), "catalog");
        requireType(catalog, "Catalog");
        PdfObject root = catalog.get("Pages");
        new PageTree().visit(root, new Inherited(null, null, null, null), 0);
        navigation = new PdfNavigation(file, this);
    }

    /** Returns the immutable catalog entries used by higher-level document features. / 문서 기능에서 사용할 카탈로그의 불변 항목을 반환한다.
     * @return catalog entries / 카탈로그 항목
     */
    Map<String, PdfObject> entries() {
        return catalog;
    }

    /** Returns the pages in document order. / 문서 순서로 정리한 쪽 목록을 반환한다.
     * @return read-only page sequence / 읽기 전용 쪽 순서
     */
    List<Page> pages() {
        return Collections.unmodifiableList(pages);
    }

    /** Returns the document page label index. / 문서 쪽 레이블 인덱스를 반환한다.
     * @return reusable label table / 재사용 가능한 레이블 표
     * @throws IOException on malformed label metadata / 레이블 메타데이터가 잘못되었을 때
     */
    synchronized PdfPageLabels pageLabels() throws IOException {
        if (labels == null) {
            labels = new PdfPageLabels(file, this);
        }
        return labels;
    }

    /** Finds the exact local page reference without resolving it a second time. / 두 번째 참조 해석 없이 같은 로컬 쪽 참조를 찾는다.
     * @param page indirect page reference / 간접 쪽 참조
     * @return zero-based index or -1 if the reference is absent / 0부터 시작하는 인덱스 또는 참조가 없으면 -1
     */
    int pageIndex(PdfObject.Reference page) {
        Integer index = indices.get(Integer.valueOf(page.number));
        return index != null && pages.get(index.intValue()).reference.generation == page.generation ? index.intValue() : -1;
    }

    /** Returns the shared document navigation resolver. / 문서 이동 해석기를 반환한다.
     * @return local destination and URI resolver / 로컬 목적지 및 URI 해석기
     */
    PdfNavigation navigation() {
        return navigation;
    }

    /** Returns the top-level outline items in document order. / 문서 순서의 최상위 개요 항목을 반환한다.
     * @return immutable outline items / 불변 개요 항목
     * @throws IOException on malformed outline structure / 개요 구조가 잘못되었을 때
     */
    synchronized List<PdfOutline.Item> outline() throws IOException {
        if (outline == null) {
            outline = PdfOutline.read(file, catalog.get("Outlines"), navigation);
        }
        return outline;
    }

    /** Reads a named tree under the catalog Names dictionary. / 카탈로그의 Names 사전에서 지정한 이름 트리를 읽는다.
     * @param name tree key such as Dests / Dests 같은 트리 키
     * @return name tree, empty when the key is absent / 이름 트리, 키가 없으면 빈 트리
     * @throws IOException if the dictionary or tree is invalid / 사전 또는 트리 오류 시
     */
    PdfTree names(String name) throws IOException {
        PdfObject names = file.resolve(catalog.get("Names"));
        if (missing(names)) {
            return PdfTree.read(file, null, false);
        }
        return PdfTree.read(file, dictionary(names, "Names dictionary").get(name), false);
    }

    /** Reads a number tree directly under the catalog. / 카탈로그 바로 아래의 숫자 트리를 읽는다.
     * @param name tree key such as PageLabels / PageLabels 같은 트리 키
     * @return number tree, empty when absent / 숫자 트리, 키가 없으면 빈 트리
     * @throws IOException if the tree is invalid / 트리 오류 시
     */
    PdfTree numbers(String name) throws IOException {
        return PdfTree.read(file, catalog.get(name), true);
    }

    /** Traverses page tree dictionaries with a shared document budget. / 문서 전체 한도를 공유하며 쪽 트리 사전을 순회한다. */
    private final class PageTree {
        /** Indirect node numbers visited so far. / 지금까지 방문한 간접 노드 번호. */
        private final BitSet visited = new BitSet();
        /** Number of direct or indirect nodes visited. / 방문한 직접·간접 노드 수. */
        private int nodes;
        /** Effective shared resource dictionaries already charged to the budget. / 메모리 예산에 이미 계산한 공용 리소스 사전. */
        private final Map<PdfObject, Boolean> chargedResources = new IdentityHashMap<PdfObject, Boolean>();
        /** Estimated retained bytes across page dictionaries and inherited resources. / 쪽 사전과 상속 리소스가 보관할 것으로 추정한 바이트 수. */
        private long retained;

        /** Creates one traversal for this document. / 이 문서를 읽을 순회 상태를 만든다. */
        PageTree() {
        }

        /** Visits a subtype and carries the four inheritable page attributes down the tree. / 노드 종류를 판별하고 네 가지 상속 속성을 자식에 전달한다.
         * @param node current indirect or direct node / 현재 간접 또는 직접 노드
         * @param inherited inherited page attributes / 물려받은 쪽 속성
         * @param depth current traversal depth / 현재 순회 깊이
         * @throws IOException on an invalid or oversized tree / 트리 형식 오류나 크기 한도 초과 시
         */
        void visit(PdfObject node, Inherited inherited, int depth) throws IOException {
            PdfInput.checkInterrupted();
            if (depth >= MAX_DEPTH || ++nodes > MAX_NODES) {
                throw PdfLexer.limit("PDF page tree limit exceeded", 0);
            }
            PdfObject.Reference reference = null;
            if (node != null && node.type == PdfObject.Type.REFERENCE) {
                reference = node.reference();
                if (visited.get(reference.number)) {
                    throw PdfLexer.error("Repeated or cyclic PDF page tree node", 0);
                }
                visited.set(reference.number);
            }
            PdfObject resolved = file.resolve(node);
            Map<String, PdfObject> entries = dictionary(resolved, "page tree node");
            PdfObject type = entries.get("Type");
            Inherited current = inherited.with(file, entries);
            if (type != null && type.type == PdfObject.Type.NAME && "Page".equals(type.name())) {
                if (depth == 0) {
                    throw PdfLexer.error("Expected PDF Pages root node", 0);
                }
                charge(resolved, current.resources);
                if (reference != null) {
                    indices.put(Integer.valueOf(reference.number), Integer.valueOf(pages.size()));
                }
                pages.add(makePage(reference, entries, current));
                return;
            }
            requireType(entries, "Pages");
            PdfObject kids = file.resolve(entries.get("Kids"));
            if (kids == null || kids.type != PdfObject.Type.ARRAY) {
                throw PdfLexer.error("Expected PDF Pages Kids array", 0);
            }
            // Kids 배열의 순서가 페이지 표시 순서다. Count는 이 순서를 결정하는 데 쓰지 않는다.
            for (PdfObject child : kids.items()) {
                visit(child, current, depth + 1);
            }
        }

        /** Bounds the values kept after this traversal, accounting for shared inherited resources once. / 공유 상속 리소스를 한 번 계산해서 순회 후 보관할 값을 제한한다.
         * @param page direct page dictionary / 직접 쪽 사전
         * @param resources effective shared resources / 실제로 적용할 공용 리소스
         * @throws PdfException if retained values exceed their budget / 보관할 값이 메모리 예산을 넘을 때
         */
        private void charge(PdfObject page, PdfObject resources) throws PdfException {
            retained += 128 + page.retainedBytes();
            if (!missing(resources) && chargedResources.put(resources, Boolean.TRUE) == null) {
                retained += 32 + resources.retainedBytes();
            }
            if (retained > PdfFilters.outputLimit() * 2L) {
                throw PdfLexer.limit("PDF page metadata exceeds its memory budget", 0);
            }
        }
    }

    /** Resolves a page's inherited rectangles and rotation. / 쪽에 상속된 사각형과 회전 각도를 해석한다.
     * @param reference page object reference, if any / 쪽 객체 참조
     * @param entries direct page dictionary / 직접 쪽 사전
     * @param attrs effective inherited attributes / 상속을 적용한 속성
     * @return page details / 쪽 정보
     * @throws IOException if geometry or references are invalid / 영역 또는 참조 오류 시
     */
    private Page makePage(PdfObject.Reference reference, Map<String, PdfObject> entries, Inherited attrs) throws IOException {
        Box media = box(attrs.media, "MediaBox");
        PdfObject cropValue = attrs.crop;
        Box crop = missing(cropValue) ? media : box(cropValue, "CropBox");
        double left = Math.max(media.left, crop.left);
        double bottom = Math.max(media.bottom, crop.bottom);
        double right = Math.min(media.right, crop.right);
        double top = Math.min(media.top, crop.top);
        if (right <= left || top <= bottom) {
            throw PdfLexer.error("PDF CropBox does not overlap MediaBox", 0);
        }
        PdfObject rotation = attrs.rotate;
        int angle = 0;
        if (!missing(rotation)) {
            if (rotation.type != PdfObject.Type.INTEGER || rotation.integerValue() % 90 != 0) {
                throw PdfLexer.error("Invalid PDF page Rotate value", 0);
            }
            angle = (int) ((rotation.integerValue() % 360 + 360) % 360);
        }
        PdfObject unit = file.resolve(entries.get("UserUnit"));
        double scale = missing(unit) ? 1 : numeric(unit, "UserUnit");
        if (scale <= 0) {
            throw PdfLexer.error("Invalid PDF page UserUnit", 0);
        }
        return new Page(reference, entries, attrs.resources, media, new Box(left, bottom, right, top), angle, scale);
    }

    /** Converts a four-number page box with corners in any order. / 순서에 관계없이 네 숫자로 지정한 쪽 영역을 변환한다.
     * @param value resolved rectangle array / 해석한 사각형 배열
     * @param key page dictionary key / 쪽 사전 키
     * @return normalized box / 정규화된 영역
     * @throws IOException on malformed geometry or referenced values / 영역 형식 또는 참조 값 오류 시
     */
    private Box box(PdfObject value, String key) throws IOException {
        if (value == null || value.type != PdfObject.Type.ARRAY || value.items().size() != 4) {
            throw PdfLexer.error("Invalid PDF page " + key, 0);
        }
        List<PdfObject> coordinates = value.items();
        double x1 = numeric(file.resolve(coordinates.get(0)), key);
        double y1 = numeric(file.resolve(coordinates.get(1)), key);
        double x2 = numeric(file.resolve(coordinates.get(2)), key);
        double y2 = numeric(file.resolve(coordinates.get(3)), key);
        if (x1 == x2 || y1 == y2) {
            throw PdfLexer.error("Empty PDF page " + key, 0);
        }
        return new Box(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2));
    }

    /** Ensures a page coordinate is an integer or real. / 쪽 좌표가 정수나 실수인지 확인한다.
     * @param value resolved coordinate / 해석한 좌표
     * @param key dictionary key / 사전 키
     * @return numeric value / 수치 값
     * @throws PdfException if the coordinate is invalid / 좌표가 잘못되었을 때
     */
    private static double numeric(PdfObject value, String key) throws PdfException {
        if (value == null || (value.type != PdfObject.Type.INTEGER && value.type != PdfObject.Type.REAL)) {
            throw PdfLexer.error("Expected PDF number in " + key, 0);
        }
        return value.numberValue();
    }

    /** Returns dictionary entries after validating the object type. / 객체 종류를 점검한 뒤 사전 항목을 반환한다.
     * @param value resolved value / 해석한 값
     * @param name role in a diagnostic / 오류에 표시할 역할
     * @return immutable dictionary / 불변 사전
     * @throws PdfException if the value is not a dictionary / 값이 사전이 아닐 때
     */
    static Map<String, PdfObject> dictionary(PdfObject value, String name) throws PdfException {
        if (value == null || value.type != PdfObject.Type.DICTIONARY) {
            throw PdfLexer.error("Expected PDF " + name + " dictionary", 0);
        }
        return value.entries();
    }

    /** Checks a required Type entry in a structural dictionary. / 구조를 나타내는 사전의 필수 Type 항목을 검사한다.
     * @param entries dictionary entries / 사전 항목
     * @param expected expected type name / 기대한 Type 이름
     * @throws PdfException if the Type entry is absent or different / Type 항목이 없거나 다를 때
     */
    private static void requireType(Map<String, PdfObject> entries, String expected) throws PdfException {
        PdfObject type = entries.get("Type");
        if (type == null || type.type != PdfObject.Type.NAME || !expected.equals(type.name())) {
            throw PdfLexer.error("Expected PDF /Type /" + expected, 0);
        }
    }

    /** Treats absent and explicit null fields as missing. / 빠진 필드와 명시적인 널 값을 같은 누락으로 처리한다.
     * @param value parsed object or null / 해석한 객체 또는 null
     * @return true if the field is missing / 필드가 누락되었으면 true
     */
    static boolean missing(PdfObject value) {
        return value == null || value.type == PdfObject.Type.NULL;
    }

    /** Carries the four inheritable page-tree entries. / 쪽 트리에서 상속할 수 있는 네 항목을 전달한다. */
    private static final class Inherited {
        /** Resource dictionary or reference. / 리소스 사전 또는 참조. */
        private final PdfObject resources;
        /** MediaBox array or reference. / MediaBox 배열 또는 참조. */
        private final PdfObject media;
        /** CropBox array or reference. / CropBox 배열 또는 참조. */
        private final PdfObject crop;
        /** Rotate value or reference. / Rotate 값 또는 참조. */
        private final PdfObject rotate;

        /** Creates an inherited attribute set. / 상속 속성 묶음을 만든다.
         * @param resources inherited resource dictionary / 상속한 리소스 사전
         * @param media inherited media box / 상속한 매체 영역
         * @param crop inherited crop box / 상속한 표시 영역
         * @param rotate inherited rotation / 상속한 회전 각도
         */
        Inherited(PdfObject resources, PdfObject media, PdfObject crop, PdfObject rotate) {
            this.resources = resources;
            this.media = media;
            this.crop = crop;
            this.rotate = rotate;
        }

        /** Overlays the inheritable attributes defined locally. / 현재 노드에 지정한 상속 가능 속성을 덮어쓴다.
         * @param file document resolving indirect attributes / 간접 속성을 해석할 문서
         * @param entries current node dictionary / 현재 노드의 사전
         * @return effective attributes for this node / 현재 노드에 실제로 적용할 속성
         * @throws IOException on invalid attribute references / 속성의 참조 오류 시
         */
        Inherited with(PdfFile file, Map<String, PdfObject> entries) throws IOException {
            return new Inherited(local(file.resolve(entries.get("Resources")), resources),
                    local(file.resolve(entries.get("MediaBox")), media), local(file.resolve(entries.get("CropBox")), crop),
                    local(file.resolve(entries.get("Rotate")), rotate));
        }

        /** Finds a local non-null attribute or the inherited value. / 현재 노드의 널이 아닌 속성이나 상속한 값을 찾는다.
         * @param current resolved current attribute / 참조를 해석한 현재 속성
         * @param inherited value from ancestor / 상위 노드에서 받은 값
         * @return effective attribute / 실제로 적용할 속성
         */
        private static PdfObject local(PdfObject current, PdfObject inherited) {
            return missing(current) ? inherited : current;
        }
    }
}
