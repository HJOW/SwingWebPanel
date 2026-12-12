package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.BitSet;
import java.util.Map;

/** Indexes compressed indirect objects inside an ObjStm stream. / ObjStm 안에 압축된 간접 객체의 위치를 기록한다. */
final class PdfObjectStream {

    /** Largest supported index table in one compressed object stream. / 한 객체 스트림에서 지원하는 최대 인덱스 수. */
    static final int MAX_OBJECTS = 16384;
    /** Object number of the containing stream. / 객체를 담고 있는 스트림의 객체 번호. */
    final int number;
    /** Immutable decoded bytes for repeated lookups. / 여러 조회에서 공유할 디코딩된 불변 바이트. */
    private final PdfInput input;
    /** Object numbers, in stream order. / 스트림 순서의 객체 번호. */
    private final int[] identifiers;
    /** Start offsets in the decoded stream and a final boundary. / 디코딩 스트림의 시작 오프셋과 마지막 끝 위치. */
    private final int[] offsets;

    /** Creates an indexed stream. / 위치를 해석한 객체 스트림을 만든다.
     * @param number stream object number / 스트림 객체 번호
     * @param input decoded byte input / 디코딩한 바이트 입력
     * @param identifiers compressed object numbers / 압축된 객체들의 번호
     * @param offsets offsets and final boundary / 오프셋과 마지막 끝 위치
     */
    private PdfObjectStream(int number, PdfInput input, int[] identifiers, int[] offsets) {
        this.number = number;
        this.input = input;
        this.identifiers = identifiers;
        this.offsets = offsets;
    }

    /** Interprets ObjStm metadata and the header of the decoded stream. / ObjStm 메타데이터와 디코딩 스트림의 앞부분을 해석한다.
     * @param number containing PDF object number / 스트림 객체 번호
     * @param dictionary stream dictionary / 스트림 사전
     * @param bytes decoded stream bytes, transferred to this object / 객체에 소유권을 넘기는 디코딩한 바이트
     * @return indexed object stream / 위치를 해석한 객체 스트림
     * @throws IOException on malformed offsets, count or header / 잘못된 오프셋·개수·헤더 시
     */
    static PdfObjectStream read(int number, PdfObject dictionary, byte[] bytes) throws IOException {
        Map<String, PdfObject> entries = dictionary.entries();
        PdfObject type = entries.get("Type");
        if (type == null || type.type != PdfObject.Type.NAME || !"ObjStm".equals(type.name())) {
            throw PdfLexer.error("Expected PDF ObjStm dictionary", 0);
        }
        int count = unsigned(entries.get("N"), MAX_OBJECTS, "N");
        int first = unsigned(entries.get("First"), bytes.length, "First");
        PdfInput input = new PdfInput(bytes);
        PdfLexer header = new PdfLexer(input, 0, first);
        int[] identifiers = new int[count];
        int[] offsets = new int[count + 1];
        BitSet seen = new BitSet();
        // N쌍의 객체 번호와 상대 오프셋을 읽고 중복과 겹치는 구간을 거부한다.
        for (int i = 0; i < count; i++) {
            PdfLexer.Token identifier = header.next();
            int id = PdfObjectReader.unsigned(identifier, PdfObjectReader.MAX_OBJECT_NUMBER, "compressed object number");
            int relative = PdfObjectReader.unsigned(header.next(), bytes.length - first, "compressed object offset");
            int offset = first + relative;
            if (id == 0 || seen.get(id) || offset == bytes.length || (i > 0 && offset <= offsets[i - 1])) {
                throw PdfLexer.error("Invalid PDF object stream index", identifier.offset);
            }
            seen.set(id);
            identifiers[i] = id;
            offsets[i] = offset;
        }
        PdfLexer.Token end = header.next();
        if (end.type != PdfLexer.Type.END) {
            throw PdfLexer.error("Unexpected PDF object stream header data", end.offset);
        }
        offsets[count] = bytes.length;
        return new PdfObjectStream(number, input, identifiers, offsets);
    }

    /** Reads the direct value named by a compressed xref entry. / 압축 교차 참조 항목이 지정한 직접 값을 읽는다.
     * @param index zero-based index from the xref stream / 교차 참조 스트림의 0부터 시작하는 인덱스
     * @param expected expected PDF object number / 기대한 PDF 객체 번호
     * @return compressed object's value / 압축 객체의 값
     * @throws IOException if the entry, object or its range is malformed / 항목·객체·구간 오류 시
     */
    PdfObject object(int index, int expected) throws IOException {
        if (index < 0 || index >= identifiers.length || identifiers[index] != expected) {
            throw PdfLexer.error("Cross-reference does not match PDF object stream index", 0);
        }
        PdfLexer lexer = new PdfLexer(input, offsets[index], offsets[index + 1]);
        PdfObject result = new PdfObjectReader(lexer).read();
        PdfLexer.Token end = lexer.next();
        if (end.type != PdfLexer.Type.END) {
            throw PdfLexer.error("Unexpected data after compressed PDF object", end.offset);
        }
        return result;
    }

    /** Gets the count of validated stream entries. / 검증한 스트림 항목 수를 얻는다.
     * @return compressed object count / 압축 객체 수
     */
    int size() {
        return identifiers.length;
    }

    /** Gets the object number at one validated container index. / 검증한 컨테이너 인덱스로 객체 번호를 얻는다.
     * @param index position inside the stream / 스트림 안의 위치
     * @return PDF object number / PDF 객체 번호
     */
    int identifier(int index) {
        return identifiers[index];
    }

    /** Checks a required direct integer in the object stream dictionary. / 객체 스트림 사전에서 필요한 직접 정수를 확인한다.
     * @param value dictionary field value / 사전 필드 값
     * @param maximum largest supported value / 지원하는 최댓값
     * @param name field name / 필드 이름
     * @return validated integer / 확인한 정수
     * @throws PdfException on invalid type or range / 잘못된 종류 또는 범위 시
     */
    private static int unsigned(PdfObject value, int maximum, String name) throws PdfException {
        if (value == null || value.type != PdfObject.Type.INTEGER || value.integerValue() < 0) {
            throw PdfLexer.error("Invalid PDF object stream /" + name, 0);
        }
        if (value.integerValue() > maximum) {
            throw PdfLexer.limit("PDF object stream /" + name + " exceeds its limit", 0);
        }
        return (int) value.integerValue();
    }
}
