package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Reads a PDF's cross-reference sections in newest-first order. / PDF의 교차 참조 구역을 새 개정부터 읽는다. */
final class PdfXref {

    /** One location or deletion marker in the cross-reference table. / 교차 참조 표의 객체 위치 또는 삭제 표시. */
    static final class Entry {
        /** Location of an indirect object, or the next free object number. / 간접 객체의 위치 또는 다음 빈 객체 번호. */
        final long offset;
        /** Object generation reported by the cross-reference section. / 교차 참조 구역에 기록된 객체 세대 번호. */
        final int generation;
        /** Whether this revision marks the object as free. / 이 개정에서 빈 객체로 표시했는지 여부. */
        final boolean free;

        /** Creates a cross-reference record. / 교차 참조 항목을 만든다.
         * @param offset byte offset or next free object number / 바이트 오프셋 또는 다음 빈 객체 번호
         * @param generation object generation / 객체 세대 번호
         * @param free whether the record is free / 빈 항목인지 여부
         */
        Entry(long offset, int generation, boolean free) {
            this.offset = offset;
            this.generation = generation;
            this.free = free;
        }
    }

    /** Maximum number of cross-reference sections in the revision chain. / 교차 참조 개정 연쇄의 최대 구역 수. */
    private static final int MAX_REVISIONS = 128;
    /** Maximum number of distinct slots retained in memory. / 메모리에 보존할 서로 다른 객체 슬롯의 최대 수. */
    private static final int MAX_ENTRIES = 131072;
    /** Maximum total rows visited across revisions. / 개정 연쇄에서 읽을 전체 행의 최대 수. */
    private static final int MAX_ROWS = 500000;

    /** Latest known location or deletion per object number. / 객체 번호마다 마지막으로 기록된 위치 또는 삭제 표시. */
    private final Map<Integer, Entry> entries = new HashMap<Integer, Entry>();
    /** Trailer entries inherited from the latest section defining each key. / 키마다 마지막으로 값을 넣은 트레일러의 항목. */
    private final Map<String, PdfObject> trailer = new LinkedHashMap<String, PdfObject>();
    /** Number of physical rows already processed. / 이미 처리한 물리 표 행 수. */
    private int rows;

    /** Creates a private index used while traversing revisions. / 개정 연쇄를 읽을 때 사용하는 전용 인덱스를 만든다. */
    private PdfXref() {
    }

    /** Reads the index starting at the final startxref offset. / 마지막 startxref 오프셋부터 인덱스를 읽는다.
     * @param input PDF bytes / PDF 바이트 입력
     * @param latest byte offset of the newest section / 최신 구역의 바이트 오프셋
     * @return index and merged trailer / 인덱스와 병합한 트레일러
     * @throws IOException on malformed indexing, limits or read failure / 인덱스 형식·한도·읽기 오류 시
     */
    static PdfXref load(PdfInput input, long latest) throws IOException {
        PdfXref result = new PdfXref();
        Set<Long> visited = new HashSet<Long>();
        long offset = latest;
        // 새 개정이 쓴 항목과 삭제 표시는 이전 개정으로 덮어쓰지 않는다.
        while (true) {
            if (visited.size() == MAX_REVISIONS) {
                throw PdfLexer.limit("PDF cross-reference revision limit exceeded", offset);
            }
            if (offset <= 0 || offset >= input.length() || !visited.add(Long.valueOf(offset))) {
                throw PdfLexer.error("Invalid or cyclic PDF cross-reference offset", offset);
            }
            Map<String, PdfObject> section = result.readTable(input, offset);
            result.mergeTrailer(section);
            PdfObject prev = section.get("Prev");
            if (prev == null) {
                return result;
            }
            offset = trailerInteger(prev, "Prev", offset);
        }
    }

    /** Gets the newest location matching an indirect reference. / 간접 참조와 일치하는 최신 객체 위치를 반환한다.
     * @param reference object and generation / 객체 번호와 세대 번호
     * @return object location, or null for an undefined reference / 객체 위치 또는 정의되지 않은 참조이면 null
     */
    Entry get(PdfObject.Reference reference) {
        Entry entry = entries.get(Integer.valueOf(reference.number));
        return entry != null && !entry.free && entry.generation == reference.generation ? entry : null;
    }

    /** Gets the trailer value for a document-level key. / 문서 수준 키의 트레일러 값을 반환한다.
     * @param key trailer key / 트레일러 키
     * @return latest explicit value or null / 마지막에 지정한 값 또는 null
     */
    PdfObject trailer(String key) {
        return trailer.get(key);
    }

    /** Parses one conventional cross-reference table and its trailer. / 일반 교차 참조 표 한 개와 해당 트레일러를 해석한다.
     * @param input PDF byte source / PDF 바이트 입력
     * @param offset section offset / 구역 오프셋
     * @return trailer for this section / 이 구역의 트레일러
     * @throws IOException on malformed entries, limits or read failure / 항목 형식·한도·읽기 오류 시
     */
    private Map<String, PdfObject> readTable(PdfInput input, long offset) throws IOException {
        PdfLexer lexer = new PdfLexer(input, offset, input.length());
        PdfLexer.Token start = lexer.next();
        if (!isWord(start, "xref")) {
            if (start.type == PdfLexer.Type.INTEGER) {
                throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF cross-reference stream at byte " + offset);
            }
            throw PdfLexer.error("Expected PDF cross-reference table", start.offset);
        }
        BitSet seen = new BitSet();
        // 각 하위 구역의 시작 번호와 행 수를 읽다가 trailer에서 표를 닫는다.
        while (true) {
            PdfLexer.Token first = lexer.next();
            if (isWord(first, "trailer")) {
                PdfObject value = new PdfObjectReader(lexer).read();
                if (value.type != PdfObject.Type.DICTIONARY) {
                    throw PdfLexer.error("Expected PDF trailer dictionary", first.offset);
                }
                Map<String, PdfObject> section = value.entries();
                long size = trailerInteger(section.get("Size"), "Size", first.offset);
                if (size <= 0 || size > (long) PdfObjectReader.MAX_OBJECT_NUMBER + 1 || seen.length() > size) {
                    throw PdfLexer.error("Invalid PDF trailer size", first.offset);
                }
                if (section.containsKey("XRefStm")) {
                    throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Hybrid PDF cross-reference at byte " + offset);
                }
                return section;
            }
            int number = PdfObjectReader.unsigned(first, PdfObjectReader.MAX_OBJECT_NUMBER, "xref object number");
            int count = PdfObjectReader.unsigned(lexer.next(), MAX_ROWS, "xref row count");
            if (count == 0) {
                throw PdfLexer.error("Empty PDF cross-reference subsection", first.offset);
            }
            if (count > MAX_ROWS - rows || count > PdfObjectReader.MAX_OBJECT_NUMBER - number + 1) {
                throw PdfLexer.limit("PDF cross-reference row limit exceeded", first.offset);
            }
            rows += count;
            readRows(lexer, input.length(), number, count, seen);
        }
    }

    /** Reads rows with unsigned offsets, generations and in-use flags. / 부호 없는 오프셋·세대 번호·사용 상태로 표의 행을 읽는다.
     * @param lexer lexer positioned at the first row / 첫 행부터 읽는 렉서
     * @param length source length / 입력 길이
     * @param first first object number / 첫 객체 번호
     * @param count number of rows / 행 수
     * @param seen object numbers already present in this section / 해당 구역에 이미 읽은 객체 번호
     * @throws IOException on malformed entries, limits or read failure / 항목 형식·한도·읽기 오류 시
     */
    private void readRows(PdfLexer lexer, long length, int first, int count, BitSet seen) throws IOException {
        // 행은 새 개정에서 이미 결정한 번호도 처리하여 형식과 중복을 검증한다.
        for (int i = 0; i < count; i++) {
            PdfLexer.Token offsetToken = lexer.next();
            int offset = PdfObjectReader.unsigned(offsetToken, Integer.MAX_VALUE, "xref entry offset");
            int generation = PdfObjectReader.unsigned(lexer.next(), PdfObjectReader.MAX_GENERATION, "xref generation");
            PdfLexer.Token use = lexer.next();
            boolean free = isWord(use, "f");
            int number = first + i;
            // 빈 항목의 포인터는 객체 번호이고, 사용 중인 항목의 포인터는 파일 오프셋이다.
            boolean valid = free ? offset <= PdfObjectReader.MAX_OBJECT_NUMBER
                    : isWord(use, "n") && offset > 0 && offset < length && number != 0;
            if (!valid) {
                throw PdfLexer.error("Invalid PDF cross-reference entry", offsetToken.offset);
            }
            if (seen.get(number)) {
                throw PdfLexer.error("Duplicate PDF cross-reference entry", offsetToken.offset);
            }
            seen.set(number);
            Integer key = Integer.valueOf(number);
            if (!entries.containsKey(key)) {
                if (entries.size() == MAX_ENTRIES) {
                    throw PdfLexer.limit("Too many PDF cross-reference entries", offsetToken.offset);
                }
                entries.put(key, new Entry(offset, generation, free));
            }
        }
    }

    /** Inherits document trailer metadata, keeping the newest entry for each key. / 문서 트레일러 메타데이터를 상속하면서 키마다 최신 값을 유지한다.
     * @param section trailer for one revision / 개정 하나의 트레일러
     */
    private void mergeTrailer(Map<String, PdfObject> section) {
        // 표준 문서 메타데이터만 보존하여 개정마다 다른 확장 객체를 무제한 보관하지 않는다.
        for (Map.Entry<String, PdfObject> item : section.entrySet()) {
            String key = item.getKey();
            if (isDocumentKey(key) && !trailer.containsKey(key)) {
                trailer.put(key, item.getValue());
            }
        }
    }

    /** Checks for a trailer key used as document metadata. / 문서 메타데이터로 쓰는 트레일러 키인지 확인한다.
     * @param key decoded key name / 해석한 키 이름
     * @return true for a document-level key / 문서 수준 키이면 true
     */
    private static boolean isDocumentKey(String key) {
        return "Root".equals(key) || "Size".equals(key) || "ID".equals(key) || "Encrypt".equals(key) || "Info".equals(key);
    }

    /** Gets a required nonnegative direct integer from a trailer. / 트레일러에서 빠질 수 없는 음수 아닌 직접 정수를 얻는다.
     * @param value field value / 필드 값
     * @param name trailer key / 트레일러 키
     * @param offset section offset for a diagnostic / 오류에 표시할 구역 오프셋
     * @return numeric field / 정수 필드 값
     * @throws PdfException if the field is invalid / 필드가 잘못되었을 때
     */
    private static long trailerInteger(PdfObject value, String name, long offset) throws PdfException {
        if (value == null || value.type != PdfObject.Type.INTEGER || value.integerValue() < 0) {
            throw PdfLexer.error("Expected a PDF trailer /" + name + " integer", offset);
        }
        return value.integerValue();
    }

    /** Matches a complete structural keyword. / 구조를 표시하는 키워드 전체와 일치하는지 확인한다.
     * @param token token to check / 검사할 토큰
     * @param word keyword spelling / 키워드 표기
     * @return true for an exact keyword / 키워드가 일치하면 true
     */
    static boolean isWord(PdfLexer.Token token, String word) {
        return token.type == PdfLexer.Type.WORD && word.equals(token.text);
    }
}
