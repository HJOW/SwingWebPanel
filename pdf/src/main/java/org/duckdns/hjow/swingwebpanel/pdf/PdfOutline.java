package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Reads the ordered outline hierarchy from a PDF document. / PDF 문서의 순서 있는 개요 계층을 읽는다. */
final class PdfOutline {
    /** Maximum number of sibling or descendant items read for one document. / 문서 하나에서 읽는 형제·하위 항목 수의 상한. */
    private static final int MAX_ITEMS = 16384;
    /** Maximum depth of nested item lists. / 항목 목록의 최대 중첩 깊이. */
    private static final int MAX_DEPTH = 64;
    /** Maximum encoded bytes for one outline title. / 개요 제목 하나의 부호화 바이트 상한. */
    private static final int MAX_TITLE_BYTES = 16384;

    /** One immutable bookmark with its position in the hierarchy and optional target. / 계층 위치와 선택 이동 대상이 있는 불변 책갈피 하나. */
    static final class Item {
        /** Unicode text to show for the bookmark. / 책갈피에서 표시할 유니코드 텍스트. */
        final String title;
        /** First-to-last children of this item. / 이 항목의 처음부터 마지막까지 나열한 자식. */
        final List<Item> children;
        /** Initial expansion flag from the sign of Count. / Count 부호에서 정한 초기 펼침 여부. */
        final boolean open;
        /** Optional supported navigation target. / 선택으로 지원하는 이동 대상. */
        final PdfNavigation.Target target;
        /** Initial text colour of this item. / 이 항목의 초기 텍스트 색. */
        final Color color;
        /** Whether the title requests bold styling. / 제목이 굵은 글꼴을 요청하는지 여부. */
        final boolean bold;
        /** Whether the title requests italic styling. / 제목이 기울임 글꼴을 요청하는지 여부. */
        final boolean italic;

        /** Creates a bookmark from resolved display and navigation properties. / 해석한 표시 및 이동 속성으로 책갈피를 만든다.
         * @param title Unicode display title / 유니코드 표시 제목
         * @param children immutable ordered children / 순서를 유지한 불변 자식 목록
         * @param open initial expand flag / 초기 펼침 플래그
         * @param target local or external target if present / 존재하면 로컬 또는 외부 이동 대상
         * @param color display text colour / 표시 텍스트 색
         * @param flags bold and italic bits / 굵은 글꼴과 기울임 글꼴 비트
         */
        Item(String title, List<Item> children, boolean open, PdfNavigation.Target target, Color color, int flags) {
            this.title = title;
            this.children = children;
            this.open = open;
            this.target = target;
            this.color = color;
            this.bold = (flags & 2) != 0;
            this.italic = (flags & 1) != 0;
        }
    }

    /** Open file resolving outline and title objects. / 개요와 제목 객체를 해석할 열린 파일. */
    private final PdfFile file;
    /** Shared destination and URI lookup. / 공용 목적지 및 URI 검색기. */
    private final PdfNavigation navigation;
    /** Object numbers seen at all levels of the outline. / 개요의 모든 단계에서 이미 확인한 객체 번호. */
    private final BitSet visited = new BitSet();
    /** Number of items visited so far. / 지금까지 방문한 항목 수. */
    private int items;
    /** Estimated retained metadata bytes. / 보관하는 메타데이터의 추정 바이트 수. */
    private long retained;

    /** Creates a traversal with shared cycle and memory limits. / 순환과 메모리 한도를 공유하는 순회를 만든다.
     * @param file open PDF / 열린 PDF
     * @param navigation document navigation resolver / 문서 이동 해석기
     */
    private PdfOutline(PdfFile file, PdfNavigation navigation) {
        this.file = file;
        this.navigation = navigation;
    }

    /** Loads the outline if present in the catalog. / 카탈로그에 있으면 개요를 읽는다.
     * @param file source PDF / 원본 PDF
     * @param root outline dictionary reference, if present / 존재하면 개요 사전 참조
     * @param navigation shared document navigation resolver / 문서 공용 이동 해석기
     * @return immutable top-level outline items / 불변 최상위 개요 항목
     * @throws IOException on malformed structure or traversal limits / 구조 오류 또는 순회 한도 초과 시
     */
    static List<Item> read(PdfFile file, PdfObject root, PdfNavigation navigation) throws IOException {
        if (PdfCatalog.missing(root)) {
            return Collections.emptyList();
        }
        Map<String, PdfObject> entries = PdfCatalog.dictionary(file.resolve(root), "Outlines");
        PdfObject type = file.resolve(entries.get("Type"));
        if (!PdfCatalog.missing(type) && (type.type != PdfObject.Type.NAME || !"Outlines".equals(type.name()))) {
            throw PdfLexer.error("Invalid PDF outline Type", 0);
        }
        PdfOutline parser = new PdfOutline(file, navigation);
        PdfObject.Reference parent = reference(root, "root");
        parser.visited.set(parent.number);
        return parser.children(entries, parent, 0);
    }

    /** Follows the linked items of one level and checks their parent and neighbour links. / 한 단계의 연결 항목을 따라가며 부모와 이웃 연결을 확인한다.
     * @param parentEntries dictionary of the outline root or enclosing item / 개요 루트 또는 둘러싼 항목의 사전
     * @param parent exact enclosing reference / 둘러싼 정확한 참조
     * @param depth number of enclosing item lists / 둘러싼 항목 목록 수
     * @return immutable list in linked order / 연결 순서의 불변 목록
     * @throws IOException on invalid structure or exhaustion of work limits / 구조 오류 또는 작업 한도 소진 시
     */
    private List<Item> children(Map<String, PdfObject> parentEntries, PdfObject.Reference parent, int depth) throws IOException {
        PdfObject next = parentEntries.get("First");
        PdfObject last = parentEntries.get("Last");
        if (PdfCatalog.missing(next) && PdfCatalog.missing(last)) {
            return Collections.emptyList();
        }
        if (depth >= MAX_DEPTH) {
            throw PdfLexer.limit("PDF outline exceeds its depth budget", 0);
        }
        reference(next, "First");
        PdfObject.Reference expectedLast = reference(last, "Last");
        PdfObject.Reference previous = null;
        List<Item> result = new ArrayList<Item>();
        // 다음 형제를 찾아가고 각 항목의 자식은 별도 단계에서 읽는다.
        while (!PdfCatalog.missing(next)) {
            PdfInput.checkInterrupted();
            if (++items > MAX_ITEMS) {
                throw PdfLexer.limit("PDF outline exceeds its item budget", 0);
            }
            PdfObject.Reference item = reference(next, "item");
            if (visited.get(item.number)) {
                throw PdfLexer.error("Repeated or cyclic PDF outline item", 0);
            }
            visited.set(item.number);
            Map<String, PdfObject> entries = PdfCatalog.dictionary(file.resolve(next), "outline item");
            if (!same(parent, entries.get("Parent")) || !same(previous, entries.get("Prev"))) {
                throw PdfLexer.error("Invalid PDF outline Parent or Prev link", 0);
            }
            String title = title(entries.get("Title"));
            List<Item> children = children(entries, item, depth + 1);
            long count = integer(entries.get("Count"), "Count");
            int flags = (int) integer(entries.get("F"), "F");
            result.add(new Item(title, children, count > 0 && !children.isEmpty(), target(entries), color(entries.get("C")), flags));
            next = entries.get("Next");
            previous = item;
        }
        if (previous.number != expectedLast.number || previous.generation != expectedLast.generation) {
            throw PdfLexer.error("PDF outline Last does not match the sibling list", 0);
        }
        return Collections.unmodifiableList(result);
    }

    /** Reads a bounded PDF bookmark title. / 길이 한도가 있는 PDF 책갈피 제목을 읽는다.
     * @param value original title field / 원래 제목 필드
     * @return decoded text / 디코딩한 텍스트
     * @throws IOException on invalid, unavailable or excessive title data / 제목 자료 오류·누락 또는 한도 초과 시
     */
    private String title(PdfObject value) throws IOException {
        PdfObject raw = file.resolve(value);
        if (raw == null || raw.type != PdfObject.Type.STRING) {
            throw PdfLexer.error("Expected PDF outline Title string", 0);
        }
        byte[] bytes = raw.stringBytes();
        retained += 192 + 2L * bytes.length;
        if (bytes.length > MAX_TITLE_BYTES || retained > PdfFilters.outputLimit() / 4L) {
            throw PdfLexer.limit("PDF outline titles exceed their memory budget", 0);
        }
        return PdfTextStrings.decode(bytes);
    }

    /** Reads a bookmark target while preserving titles with ordinary malformed destinations. / 일반적인 목적지 오류가 있어도 제목을 유지하면서 책갈피 대상을 읽는다.
     * @param entries outline item dictionary / 개요 항목 사전
     * @return supported target or null / 지원하는 이동 대상 또는 null
     * @throws IOException on unrecoverable input or work limit failure / 복구할 수 없는 입력 오류 또는 작업 한도 초과 시
     */
    private PdfNavigation.Target target(Map<String, PdfObject> entries) throws IOException {
        try {
            PdfNavigation.Target target = navigation.target(entries, false);
            retained += target != null && target.uri != null ? 2L * target.uri.toString().length() : 0;
            if (retained > PdfFilters.outputLimit() / 4L) {
                throw PdfLexer.limit("PDF outline data exceeds its memory budget", 0);
            }
            return target;
        } catch (PdfException e) {
            if (e.getKind() == PdfException.Kind.INVALID_FORMAT) {
                return null;
            }
            throw e;
        }
    }

    /** Reads an optional outline integer, defaulting to zero. / 선택 개요 정수를 읽고 누락되면 0을 사용한다.
     * @param value source field or reference / 원본 필드 또는 참조
     * @param key PDF field name / PDF 필드 이름
     * @return resolved integer / 해석한 정수
     * @throws IOException on invalid data / 값이 잘못되었을 때
     */
    private long integer(PdfObject value, String key) throws IOException {
        PdfObject field = file.resolve(value);
        if (PdfCatalog.missing(field)) {
            return 0;
        }
        if (field.type != PdfObject.Type.INTEGER) {
            throw PdfLexer.error("Invalid PDF outline " + key, 0);
        }
        return field.integerValue();
    }

    /** Reads an optional RGB outline colour. / 선택 개요 RGB 색을 읽는다.
     * @param value source colour value or reference / 원본 색 값 또는 참조
     * @return RGB colour or black by default / RGB 색 또는 기본 검정
     * @throws IOException on invalid colour data / 색 자료가 잘못되었을 때
     */
    private Color color(PdfObject value) throws IOException {
        PdfObject raw = file.resolve(value);
        if (PdfCatalog.missing(raw)) {
            return Color.BLACK;
        }
        double[] rgb = PdfColorSpace.numbers(file, raw, "outline C", 3, null);
        return new Color(PdfDeviceColor.unit(rgb[0]), PdfDeviceColor.unit(rgb[1]), PdfDeviceColor.unit(rgb[2]));
    }

    /** Requires an indirect outline reference. / 간접 개요 참조를 요구한다.
     * @param object candidate link value / 링크 후보 값
     * @param key link name for diagnostics / 오류에 표시할 링크 이름
     * @return unresolved object reference / 해석하기 전 객체 참조
     * @throws PdfException on missing or non-indirect value / 값이 누락되었거나 간접 참조가 아닐 때
     */
    private static PdfObject.Reference reference(PdfObject object, String key) throws PdfException {
        if (object == null || object.type != PdfObject.Type.REFERENCE) {
            throw PdfLexer.error("Expected PDF outline " + key + " reference", 0);
        }
        return object.reference();
    }

    /** Checks whether a field matches an expected reference or is absent at the list start. / 필드의 참조가 기대값과 일치하거나 목록 시작에서 누락되었는지 확인한다.
     * @param expected expected object reference or null / 기대 객체 참조 또는 null
     * @param object unresolved dictionary field / 해석하기 전 사전 필드
     * @return whether the references match / 참조 일치 여부
     */
    private static boolean same(PdfObject.Reference expected, PdfObject object) {
        if (expected == null) {
            return PdfCatalog.missing(object);
        }
        return object != null && object.type == PdfObject.Type.REFERENCE && object.reference().number == expected.number
                && object.reference().generation == expected.generation;
    }
}
