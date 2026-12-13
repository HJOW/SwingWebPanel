package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads AcroForm values and display attributes without editing fields. / 필드를 편집하지 않고 AcroForm 값과 표시 속성을 읽는다. */
final class PdfFormField {
    /** Inheritable field properties used by reader-generated appearances. / 판독기가 만드는 외형에 사용하는 상속 필드 속성. */
    private static final String[] INHERITED = { "FT", "V", "Ff", "Q", "DA", "Opt" };
    /** Maximum number of field ancestors. / 필드 상위 항목의 최대 수. */
    private static final int MAX_PARENTS = 32;
    /** Maximum encoded size of a value or display string. / 값이나 표시 문자열의 최대 부호화 크기. */
    private static final int MAX_STRING = 16384;
    /** Maximum choices inspected when mapping display names. / 표시 이름을 대응시킬 때 검사하는 최대 선택지 수. */
    private static final int MAX_CHOICES = 4096;
    /** Maximum selected values retained for one field. / 필드 하나에 보관할 최대 선택 값 수. */
    private static final int MAX_SELECTED = 256;
    /** Maximum raw default appearance program bytes. / 기본 외형 프로그램 원시 바이트 상한. */
    private static final int MAX_APPEARANCE = 4096;
    /** Multiline text box flag. / 여러 줄 텍스트 상자 플래그. */
    static final int MULTILINE = 1 << 12;
    /** Text box whose display masks the entered value. / 입력값의 표시를 가리는 텍스트 상자 플래그. */
    static final int PASSWORD = 1 << 13;
    /** Radio button flag. / 라디오 버튼 플래그. */
    static final int RADIO = 1 << 15;
    /** Pushbutton flag. / 누름 단추 플래그. */
    static final int PUSH_BUTTON = 1 << 16;
    /** Choice control opened as a combo box. / 콤보 상자로 여는 선택 컨트롤 플래그. */
    static final int COMBO = 1 << 17;

    /** Name of the resolved field type. / 해석한 필드 유형 이름. */
    final String type;
    /** Decoded display strings in value order. / 값 순서대로 디코딩한 표시 문자열. */
    final List<String> values;
    /** Resolved button state from AS or the field's current name value. / AS 또는 필드의 현재 이름 값으로 해석한 단추 상태. */
    final String state;
    /** Field flags describing static display properties. / 정적 표시 속성을 정하는 필드 플래그. */
    final long flags;
    /** Text alignment, with zero left, one centered and two right. / 0은 왼쪽·1은 가운데·2는 오른쪽인 텍스트 정렬. */
    final int alignment;
    /** Optional default appearance operators used by fallback rendering. / 대체 렌더링에서 사용하는 선택 기본 외형 연산. */
    final byte[] appearance;

    /** Stores the properties derived from the widget and its field parents. / 위젯과 상위 필드에서 얻은 속성을 보관한다.
     * @param type field type / 필드 유형
     * @param values decoded display values / 디코딩한 표시 값
     * @param state applicable button state / 적용 가능한 단추 상태
     * @param flags field flags / 필드 플래그
     * @param alignment horizontal text alignment / 텍스트 가로 정렬
     * @param appearance optional raw default appearance / 선택 원시 기본 외형
     */
    private PdfFormField(String type, List<String> values, String state, long flags, int alignment, byte[] appearance) {
        this.type = type;
        this.values = values;
        this.state = state;
        this.flags = flags;
        this.alignment = alignment;
        this.appearance = appearance;
    }

    /** Resolves a widget's nearest inheritable properties and display values. / 위젯의 가장 가까운 상속 속성과 표시 값을 해석한다.
     * @param file open document / 열린 문서
     * @param catalog document catalog entries / 문서 카탈로그 항목
     * @param widget widget dictionary / 위젯 사전
     * @return field metadata or null for a widget without a field type / 필드 메타데이터 또는 필드 유형이 없는 위젯이면 null
     * @throws IOException on invalid or excessive form metadata / 양식 메타데이터가 잘못되거나 한도를 넘을 때
     */
    static PdfFormField read(PdfFile file, PdfCatalog catalog, Map<String, PdfObject> widget) throws IOException {
        Map<String, PdfObject> values = inherited(file, widget);
        PdfObject type = values.get("FT");
        if (type == null) {
            return null;
        }
        if (type.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Invalid PDF form field type", 0);
        }
        PdfObject value = values.get("V");
        PdfObject state = file.resolve(widget.get("AS"));
        if (PdfCatalog.missing(state) && "Btn".equals(type.name())) {
            state = value;
        }
        String stateName = state != null && state.type == PdfObject.Type.NAME ? state.name() : null;
        PdfObject alignment = values.get("Q");
        PdfObject appearance = values.get("DA");
        if (alignment == null || appearance == null) {
            PdfObject form = file.resolve(catalog.entries().get("AcroForm"));
            if (!PdfCatalog.missing(form)) {
                Map<String, PdfObject> defaults = PdfCatalog.dictionary(form, "AcroForm");
                alignment = alignment == null ? file.resolve(defaults.get("Q")) : alignment;
                appearance = appearance == null ? file.resolve(defaults.get("DA")) : appearance;
            }
        }
        long justify = integer(alignment, "Q");
        int horizontal = justify == 1 || justify == 2 ? (int) justify : 0;
        List<String> display = displayValues(file, type.name(), value, values.get("Opt"));
        return new PdfFormField(type.name(), display, stateName, integer(values.get("Ff"), "Ff"), horizontal, appearance(appearance));
    }

    /** Estimates the bytes retained by this field in the annotation cache. / 주석 캐시에서 이 필드가 보관하는 바이트 수를 추정한다.
     * @return estimated retained bytes / 추정 보관 바이트 수
     */
    long retainedBytes() {
        long bytes = 128 + (appearance == null ? 0 : appearance.length) + (state == null ? 0 : 2L * state.length());
        // 캐시에 따로 보관하는 각 표시 문자열의 크기를 더한다.
        for (String value : values) {
            bytes += 40 + 2L * value.length();
        }
        return bytes;
    }

    /** Resolves fields from the widget through the nearest ancestor defining each property. / 위젯에서 각 속성을 정의한 가장 가까운 상위 필드까지 값을 해석한다.
     * @param file source document / 원본 문서
     * @param widget widget dictionary / 위젯 사전
     * @return resolved fields to use for rendering / 렌더링에 사용하는 해석한 필드
     * @throws IOException on invalid references, cycles or limits / 참조 오류·순환 또는 한도 초과 시
     */
    private static Map<String, PdfObject> inherited(PdfFile file, Map<String, PdfObject> widget) throws IOException {
        Map<String, PdfObject> result = new HashMap<String, PdfObject>();
        Map<String, PdfObject> current = widget;
        BitSet seen = new BitSet();
        // 직접 지정한 속성만 저장하고 누락된 값은 상위 필드에서 찾는다.
        for (int depth = 0; depth < MAX_PARENTS; depth++) {
            PdfInput.checkInterrupted();
            // 앞 단계에 값이 있으면 더 먼 상위 필드의 같은 속성은 무시한다.
            for (String name : INHERITED) {
                if (!result.containsKey(name)) {
                    PdfObject value = file.resolve(current.get(name));
                    if (!PdfCatalog.missing(value)) {
                        result.put(name, value);
                    }
                }
            }
            PdfObject parent = current.get("Parent");
            if (PdfCatalog.missing(parent)) {
                return result;
            }
            if (parent.type != PdfObject.Type.REFERENCE) {
                throw PdfLexer.error("Invalid PDF form field Parent link", 0);
            }
            int number = parent.reference().number;
            if (seen.get(number)) {
                throw PdfLexer.error("Cyclic PDF form field Parent link", 0);
            }
            seen.set(number);
            current = PdfCatalog.dictionary(file.resolve(parent), "form field");
        }
        throw PdfLexer.limit("PDF form field exceeds its ancestry budget", 0);
    }

    /** Decodes text and choice values, substituting choice display strings for export strings. / 텍스트와 선택 값을 디코딩하고 선택 전송 문자열을 표시 문자열로 바꾼다.
     * @param file source document / 원본 문서
     * @param type field type / 필드 유형
     * @param value resolved V entry / 해석한 V 항목
     * @param options optional resolved choice options / 선택으로 해석한 선택지 목록
     * @return ordered immutable display strings / 순서 있는 불변 표시 문자열
     * @throws IOException on invalid or excessive field values / 필드 값이 잘못되거나 한도를 넘을 때
     */
    private static List<String> displayValues(PdfFile file, String type, PdfObject value, PdfObject options) throws IOException {
        if (value == null || !"Tx".equals(type) && !"Ch".equals(type)) {
            return Collections.emptyList();
        }
        List<String> selected = new ArrayList<String>();
        if ("Ch".equals(type) && value.type == PdfObject.Type.ARRAY) {
            if (value.items().size() > MAX_SELECTED) {
                throw PdfLexer.limit("PDF form field has too many selected values", 0);
            }
            long retained = 0;
            // 값 배열의 순서에 따라 보관하고 문자열 전체에도 메모리 한도를 적용한다.
            for (PdfObject entry : value.items()) {
                String text = string(file.resolve(entry));
                retained += 40 + 2L * text.length();
                if (retained > 65536) {
                    throw PdfLexer.limit("PDF form field values exceed their display budget", 0);
                }
                selected.add(text);
            }
        } else {
            selected.add(string(value));
        }
        if ("Ch".equals(type) && options != null && options.type == PdfObject.Type.ARRAY) {
            applyDisplayChoices(file, options.items(), selected);
        }
        return Collections.unmodifiableList(selected);
    }

    /** Maps selected export strings to their corresponding user-facing strings. / 선택한 전송 문자열을 대응하는 사용자 표시 문자열로 바꾼다.
     * @param file source document / 원본 문서
     * @param options ordered options, possibly export/display pairs / 전송·표시 쌍일 수 있는 순서 있는 선택지
     * @param selected mutable selected values / 바꿀 수 있는 선택 값 목록
     * @throws IOException on invalid or excessive choices / 선택지가 잘못되거나 한도를 넘을 때
     */
    private static void applyDisplayChoices(PdfFile file, List<PdfObject> options, List<String> selected) throws IOException {
        if (options.size() > MAX_CHOICES) {
            throw PdfLexer.limit("PDF form field has too many choices", 0);
        }
        Set<String> remaining = new HashSet<String>(selected);
        Map<String, String> display = new HashMap<String, String>();
        long bytes = 0;
        // 실제로 선택된 전송 값의 첫 표시 이름만 보관한다.
        for (PdfObject option : options) {
            if (remaining.isEmpty()) {
                break;
            }
            PdfInput.checkInterrupted();
            PdfObject item = file.resolve(option);
            if (item != null && item.type == PdfObject.Type.ARRAY && item.items().size() == 2) {
                String export = string(file.resolve(item.items().get(0)));
                if (remaining.remove(export)) {
                    String label = string(file.resolve(item.items().get(1)));
                    bytes += 40 + 2L * label.length();
                    if (bytes > 65536) {
                        throw PdfLexer.limit("PDF form field choices exceed their display budget", 0);
                    }
                    display.put(export, label);
                }
            } else if (item != null && item.type == PdfObject.Type.STRING) {
                remaining.remove(string(item));
            }
        }
        long retained = 0;
        // 표시 이름으로 바꾼 뒤에도 처음 선택 순서와 메모리 한도를 유지한다.
        for (int i = 0; i < selected.size(); i++) {
            String label = display.get(selected.get(i));
            if (label != null) {
                selected.set(i, label);
            }
            retained += 40 + 2L * selected.get(i).length();
            if (retained > 65536) {
                throw PdfLexer.limit("PDF form field choices exceed their display budget", 0);
            }
        }
    }

    /** Resolves an optional PDF text string within the field string budget. / 필드 문자열 한도 안에서 선택 PDF 텍스트 문자열을 해석한다.
     * @param value already resolved PDF text object / 참조를 이미 해석한 PDF 텍스트 객체
     * @return decoded text or empty string when absent / 디코딩한 텍스트 또는 없으면 빈 문자열
     * @throws PdfException on invalid or excessive text / 텍스트 오류 또는 한도 초과 시
     */
    private static String string(PdfObject value) throws PdfException {
        if (PdfCatalog.missing(value)) {
            return "";
        }
        if (value.type != PdfObject.Type.STRING) {
            throw PdfLexer.error("Invalid PDF form field text string", 0);
        }
        byte[] bytes = value.stringBytes();
        if (bytes.length > MAX_STRING) {
            throw PdfLexer.limit("PDF form field text exceeds its length budget", 0);
        }
        return PdfTextStrings.decode(bytes);
    }

    /** Reads an optional integer form property. / 선택 양식 정수 속성을 읽는다.
     * @param value resolved form field / 해석한 양식 필드
     * @param name diagnostic field name / 진단용 필드 이름
     * @return integer or zero when absent / 정수 또는 없으면 0
     * @throws PdfException on an invalid value / 값이 잘못되었을 때
     */
    private static long integer(PdfObject value, String name) throws PdfException {
        if (PdfCatalog.missing(value)) {
            return 0;
        }
        if (value.type != PdfObject.Type.INTEGER) {
            throw PdfLexer.error("Invalid PDF form field " + name, 0);
        }
        return value.integerValue();
    }

    /** Retrieves the bounded default appearance string bytes. / 길이를 제한한 기본 외형 문자열 바이트를 가져온다.
     * @param value resolved DA value / 해석한 DA 값
     * @return raw operator bytes or null when absent / 원시 연산 바이트 또는 없으면 null
     * @throws PdfException on invalid or excessive appearance data / 외형 자료 오류 또는 한도 초과 시
     */
    private static byte[] appearance(PdfObject value) throws PdfException {
        if (PdfCatalog.missing(value)) {
            return null;
        }
        if (value.type != PdfObject.Type.STRING) {
            throw PdfLexer.error("Invalid PDF form field DA string", 0);
        }
        byte[] bytes = value.stringBytes();
        if (bytes.length > MAX_APPEARANCE) {
            throw PdfLexer.limit("PDF form field DA exceeds its length limit", 0);
        }
        return bytes;
    }
}
