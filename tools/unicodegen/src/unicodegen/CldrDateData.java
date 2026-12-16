package unicodegen;

import java.util.ArrayList;
import java.util.List;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;

/** Selects date patterns and calendar symbols from CLDR locale XML. / CLDR 로케일 XML에서 날짜 패턴과 달력 기호를 선별한다. */
final class CldrDateData {
    /** Current LDML ancestors in document order. / 문서 순서대로 저장한 현재 LDML 조상. */
    private final List<Tag> path = new ArrayList<Tag>();
    /** CLDR row receiver. / CLDR 행을 받는 수집기. */
    private final CldrGen output;
    /** Buffer for the current selected resource. / 선별한 현재 자료를 받는 버퍼. */
    private StringBuilder value;
    /** Table for the current resource. / 현재 자료의 표. */
    private String table;
    /** Locale-prefixed lookup key. / 로케일 접두어가 있는 조회 키. */
    private String key;

    /** Uses the shared CLDR row validation and sorting. / 공통 CLDR 행 검증과 정렬을 사용한다. */
    CldrDateData(CldrGen output) {
        this.output = output;
    }

    /** Tracks ancestors and selects relevant text leaves. / 조상을 추적하고 관련 텍스트 말단 요소를 선별한다. */
    void start(String locale, String name, Attributes attrs) throws SAXException {
        Tag parent = path.isEmpty() ? null : path.get(path.size() - 1);
        path.add(new Tag(name, attrs.getValue("type"), attrs.getValue("id")));
        if (locale == null && "era".equals(name) && "japanese".equals(ancestorType("calendar")) && attrs.getValue("start") != null) {
            output.add("dateEraStart", "japanese:" + attrs.getValue("type"), attrs.getValue("start"));
            return;
        }
        if (locale == null || parent == null || attrs.getValue("alt") != null) {
            return;
        }
        String calendar = ancestorType("calendar");
        if (calendar == null) {
            if (name.matches("hourFormat|gmtFormat|gmtZeroFormat|regionFormat") && "timeZoneNames".equals(parent.name)
                    && attrs.getValue("type") == null) {
                collect("dateZonePattern", locale + ":" + name);
            } else if ("durationUnitPattern".equals(name) && "durationUnit".equals(parent.name)) {
                collect("dateDurationPattern", locale + ":" + parent.type);
            }
            return;
        }
        String prefix = locale + ":" + calendar + ":";
        String type = attrs.getValue("type");
        if ("greatestDifference".equals(name) && "intervalFormatItem".equals(parent.name)) {
            collect("dateInterval", prefix + parent.id + ":" + attrs.getValue("id"));
        } else if ("intervalFormatFallback".equals(name) && "intervalFormats".equals(parent.name)) {
            collect("dateStylePattern", prefix + "range:default");
        } else if ("dateFormatItem".equals(name) && "availableFormats".equals(parent.name) && attrs.getValue("count") == null) {
            collect("dateSkeleton", prefix + attrs.getValue("id"));
        } else if ("pattern".equals(name) && (type == null || "standard".equals(type))) {
            if ("dateFormat".equals(parent.name)) {
                collect("dateStylePattern", prefix + "date:" + ancestorType("dateFormatLength"));
            } else if ("timeFormat".equals(parent.name)) {
                collect("dateStylePattern", prefix + "time:" + ancestorType("timeFormatLength"));
            } else if ("dateTimeFormat".equals(parent.name) && (parent.type == null || "atTime".equals(parent.type))) {
                collect("dateStylePattern", prefix + ("atTime".equals(parent.type) ? "join-at:" : "join:")
                        + ancestorType("dateTimeFormatLength"));
            }
        } else if (type != null && name.matches("month|day|dayPeriod") && parent.name.equals(name + "Width")
                && attrs.getValue("yeartype") == null) {
            collect("dateSymbol", prefix + name + ":" + ancestorType(name + "Context") + ":" + parent.type + ":" + type);
        } else if ("era".equals(name) && type != null && parent.name.matches("eraNames|eraAbbr|eraNarrow")) {
            collect("dateSymbol", prefix + "era:" + parent.name + ":" + type);
        }
    }

    /** Searches parent elements for an LDML type value. / 조상 요소에서 LDML type 값을 찾는다. */
    private String ancestorType(String name) {
        for (int i = path.size() - 2; i >= 0; i--) { // 현재 요소를 제외한 조상을 가까운 곳부터 조회한다.
            Tag tag = path.get(i);
            if (name.equals(tag.name)) {
                return tag.type;
            }
        }
        return null;
    }

    /** Begins capturing the text of a selected data leaf. / 선별한 자료 말단 요소의 텍스트 수집을 시작한다. */
    private void collect(String table, String key) {
        this.table = table;
        this.key = key;
        value = new StringBuilder();
    }

    /** Appends a split SAX text fragment. / 분할된 SAX 텍스트 조각을 추가한다. */
    void characters(char[] text, int start, int length) {
        if (value != null) {
            value.append(text, start, length);
        }
    }

    /** Stores a selected text leaf and leaves the current element. / 선별한 텍스트 자료를 저장하고 현재 요소에서 나간다. */
    void end() throws SAXException {
        path.remove(path.size() - 1);
        if (value != null) {
            String text = value.toString();
            if (text.length() != 0 && !"↑↑↑".equals(text) && !"∅∅∅".equals(text)) {
                output.add(table, key, text);
            }
            value = null;
        }
    }

    /** Active LDML tag name and optional type. / 활성 LDML 태그 이름과 선택 type 값. */
    private static final class Tag {
        /** XML element name. / XML 요소 이름. */
        final String name;
        /** Optional type attribute. / 선택적인 type 속성. */
        final String type;
        /** Optional skeleton identifier. / 선택적인 스켈레톤 식별자. */
        final String id;

        /** Captures the fields needed for child selection. / 자식 자료 선별에 필요한 필드를 보관한다. */
        Tag(String name, String type, String id) {
            this.name = name;
            this.type = type;
            this.id = id;
        }
    }
}
