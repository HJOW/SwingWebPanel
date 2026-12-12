package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads a PDF's cross-reference sections in newest-first order. / PDF의 교차 참조 구역을 새 개정부터 읽는다. */
final class PdfXref {

    /** One location or deletion marker in the cross-reference table. / 교차 참조 표의 객체 위치 또는 삭제 표시. */
    static final class Entry {
        /** Location, containing object stream number or free-list pointer. / 위치, 객체를 담은 스트림 번호 또는 빈 항목 포인터. */
        final long offset;
        /** Object generation reported by the cross-reference section. / 교차 참조 구역에 기록된 객체 세대 번호. */
        final int generation;
        /** Whether this revision marks the object as free. / 이 개정에서 빈 객체로 표시했는지 여부. */
        final boolean free;
        /** Index in the containing object stream, or -1 when standalone. / 객체를 담은 스트림의 인덱스 또는 독립 객체이면 -1. */
        final int streamIndex;
        /** Revision this record came from. / 항목을 읽은 개정 번호. */
        final int revision;

        /** Creates a cross-reference record. / 교차 참조 항목을 만든다.
         * @param offset byte offset or next free object number / 바이트 오프셋 또는 다음 빈 객체 번호
         * @param generation object generation / 객체 세대 번호
         * @param free whether the record is free / 빈 항목인지 여부
         * @param streamIndex index within its object stream or -1 / 객체 스트림 인덱스 또는 -1
         * @param revision originating revision / 항목을 읽은 개정 번호
         */
        Entry(long offset, int generation, boolean free, int streamIndex, int revision) {
            this.offset = offset;
            this.generation = generation;
            this.free = free;
            this.streamIndex = streamIndex;
            this.revision = revision;
        }
    }

    /** Maximum number of cross-reference sections in the revision chain. / 교차 참조 개정 연쇄의 최대 구역 수. */
    private static final int MAX_REVISIONS = 128;
    /** Maximum number of distinct slots retained in memory. / 메모리에 보존할 서로 다른 객체 슬롯의 최대 수. */
    static final int MAX_ENTRIES = 131072;
    /** Maximum total rows visited across revisions. / 개정 연쇄에서 읽을 전체 행의 최대 수. */
    private static final int MAX_ROWS = 500000;

    /** Latest known location or deletion per object number. / 객체 번호마다 마지막으로 기록된 위치 또는 삭제 표시. */
    private final Map<Integer, Entry> entries;
    /** Trailer entries inherited from the latest section defining each key. / 키마다 마지막으로 값을 넣은 트레일러의 항목. */
    private final Map<String, PdfObject> trailer = new LinkedHashMap<String, PdfObject>();
    /** Number of physical rows already processed. / 이미 처리한 물리 표 행 수. */
    private int rows;
    /** Current revision, shared by a table and its hybrid companion. / 표와 혼합 형식의 동반 스트림이 공유하는 현재 개정. */
    private int revision;

    /** Creates a private index used while traversing revisions. / 개정 연쇄를 읽을 때 사용하는 전용 인덱스를 만든다. */
    private PdfXref() {
        this(new HashMap<Integer, Entry>());
    }

    /** Adopts the object locations from a completed recovery scan. / 완료한 복구 검색의 객체 위치를 인계받는다.
     * @param entries complete map of scanned object locations / 검색한 객체 위치를 담은 완성된 맵
     */
    private PdfXref(Map<Integer, Entry> entries) {
        this.entries = entries;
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
            if (++result.revision > MAX_REVISIONS) {
                throw PdfLexer.limit("PDF cross-reference revision limit exceeded", offset);
            }
            checkOffset(input, offset, visited);
            PdfLexer lexer = new PdfLexer(input, offset, input.length());
            PdfLexer.Token start = lexer.next();
            Map<String, PdfObject> section;
            if (isWord(start, "xref")) {
                section = result.readTable(input, lexer);
                result.mergeTrailer(section);
                PdfObject hybrid = section.get("XRefStm");
                if (hybrid != null) {
                    long companion = trailerInteger(hybrid, "XRefStm", offset);
                    checkOffset(input, companion, visited);
                    result.mergeTrailer(result.readStream(input, companion, true));
                }
            } else {
                section = result.readStream(input, offset, false);
                result.mergeTrailer(section);
            }
            PdfObject prev = section.get("Prev");
            if (prev == null) {
                return result;
            }
            offset = trailerInteger(prev, "Prev", offset);
        }
    }

    /** Bounds and records a section offset before following it. / 교차 참조 구역을 따라가기 전에 오프셋 범위를 검사하고 기록한다.
     * @param input source input / 원본 입력
     * @param offset table or stream offset / 표 또는 스트림 오프셋
     * @param visited previously visited offsets / 앞서 방문한 오프셋
     * @throws PdfException on an invalid or repeated offset / 범위를 벗어나거나 중복된 오프셋 시
     */
    private static void checkOffset(PdfInput input, long offset, Set<Long> visited) throws PdfException {
        if (offset <= 0 || offset >= input.length()) {
            throw PdfLexer.error("Invalid PDF cross-reference offset", offset);
        }
        if (!visited.add(Long.valueOf(offset))) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "Invalid or cyclic PDF cross-reference offset at byte " + offset, false);
        }
    }

    /** Builds a replacement index using validated physically located objects and trailer entries. / 파일에서 검증한 객체 위치와 트레일러 항목으로 대체 인덱스를 만든다.
     * @param positions recovered object locations, transferred to the index / 인덱스에 소유권을 넘기는 복구한 객체 위치
     * @param metadata most recent recovered trailer entries / 가장 최근에 복구한 트레일러 항목
     * @return recovered index / 복구한 인덱스
     */
    static PdfXref rebuilt(Map<Integer, Entry> positions, Map<String, PdfObject> metadata) {
        PdfXref result = new PdfXref(positions);
        result.mergeTrailer(metadata);
        return result;
    }

    /** Gets the newest location matching an indirect reference. / 간접 참조와 일치하는 최신 객체 위치를 반환한다.
     * @param reference object and generation / 객체 번호와 세대 번호
     * @return object location, or null for an undefined reference / 객체 위치 또는 정의되지 않은 참조이면 null
     */
    Entry get(PdfObject.Reference reference) {
        Entry entry = entries.get(Integer.valueOf(reference.number));
        return entry != null && !entry.free && entry.generation == reference.generation ? entry : null;
    }

    /** Finds a standalone container object for a compressed entry. / 압축 항목을 담은 독립 객체를 찾는다.
     * @param number object stream number / 객체 스트림 번호
     * @return current stream reference, or null if missing or itself compressed / 현재 스트림 참조 또는 찾을 수 없거나 압축 항목이면 null
     */
    PdfObject.Reference container(int number) {
        Entry entry = entries.get(Integer.valueOf(number));
        if (entry == null || entry.free || entry.streamIndex >= 0) {
            return null;
        }
        return new PdfObject.Reference(number, entry.generation);
    }

    /** Checks the catalog header before recovery trusts a physically found original table. / 검색으로 찾은 원래 표를 채택하기 전에 카탈로그 헤더를 확인한다.
     * @param input source bytes / 원본 바이트
     * @return true if the catalog or its containing stream is reachable / 카탈로그 또는 해당 컨테이너 스트림을 찾으면 true
     * @throws IOException if probing the source fails / 원본의 후보 위치를 읽지 못했을 때
     */
    boolean hasReadableRoot(PdfInput input) throws IOException {
        PdfObject root = trailer.get("Root");
        if (root == null || root.type != PdfObject.Type.REFERENCE) {
            return false;
        }
        PdfObject.Reference reference = root.reference();
        Entry entry = get(reference);
        if (entry == null) {
            return false;
        }
        if (entry.streamIndex >= 0) {
            reference = container((int) entry.offset);
            if (reference == null) {
                return false;
            }
            entry = get(reference);
        }
        PdfLexer lexer = new PdfLexer(input, entry.offset, input.length());
        PdfObject.Reference actual = PdfFile.readHeader(lexer);
        return actual.number == reference.number && actual.generation == reference.generation;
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
     * @param lexer lexer positioned after xref / xref 뒤의 렉서
     * @return trailer for this section / 이 구역의 트레일러
     * @throws IOException on malformed entries, limits or read failure / 항목 형식·한도·읽기 오류 시
     */
    private Map<String, PdfObject> readTable(PdfInput input, PdfLexer lexer) throws IOException {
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
                int size = sectionSize(section, first.offset);
                if (seen.length() > size) {
                    throw PdfLexer.error("Invalid PDF trailer size", first.offset);
                }
                return section;
            }
            int number = PdfObjectReader.unsigned(first, PdfObjectReader.MAX_OBJECT_NUMBER, "xref object number");
            int count = PdfObjectReader.unsigned(lexer.next(), MAX_ROWS, "xref row count");
            if (count == 0) {
                throw PdfLexer.error("Empty PDF cross-reference subsection", first.offset);
            }
            if (count > PdfObjectReader.MAX_OBJECT_NUMBER - number + 1) {
                throw PdfLexer.limit("PDF cross-reference row limit exceeded", first.offset);
            }
            addRows(count, first.offset);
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
            record(seen, number, offset, generation, free, -1, false, offsetToken.offset);
        }
    }

    /** Reads xref stream metadata, filters and records. / 교차 참조 스트림의 메타데이터, 필터와 항목을 읽는다.
     * @param input source PDF bytes / 원본 PDF 바이트
     * @param offset xref stream object offset / 교차 참조 스트림 객체 오프셋
     * @param hybrid whether the stream supplements a table in this revision / 현재 개정의 표를 보충하는 스트림인지 여부
     * @return cross-reference stream dictionary / 교차 참조 스트림 사전
     * @throws IOException on malformed entries, limits or input failure / 항목 형식·한도·입력 오류 시
     */
    private Map<String, PdfObject> readStream(PdfInput input, long offset, boolean hybrid) throws IOException {
        PdfFile.Indirect stream = PdfFile.readXrefStream(input, offset);
        Map<String, PdfObject> section = stream.value.entries();
        PdfObject type = section.get("Type");
        if (type == null || type.type != PdfObject.Type.NAME || !"XRef".equals(type.name())) {
            throw PdfLexer.error("Expected PDF XRef stream dictionary", offset);
        }
        int size = sectionSize(section, offset);
        int[] widths = integers(section.get("W"), 3, 8, "W", offset);
        int rowSize = widths[0] + widths[1] + widths[2];
        if (rowSize == 0) {
            throw PdfLexer.error("Empty PDF cross-reference stream row", offset);
        }
        PdfObject index = section.get("Index");
        int[] ranges = index == null ? new int[] { 0, size } : integers(index, -1, size, "Index", offset);
        if (ranges.length == 0 || (ranges.length & 1) != 0) {
            throw PdfLexer.error("Invalid PDF cross-reference Index array", offset);
        }
        int total = 0;
        // 압축 데이터에 접근하기 전에 범위와 필요한 해제 바이트 수를 계산한다.
        for (int i = 0; i < ranges.length; i += 2) {
            int count = ranges[i + 1];
            if (count == 0 || count > size - ranges[i] || count > MAX_ROWS - total) {
                throw PdfLexer.error("Invalid PDF cross-reference Index range", offset);
            }
            total += count;
        }
        addRows(total, offset);
        byte[] encoded = input.bytes(stream.streamOffset, stream.streamLength);
        int expectedLength = total * rowSize;
        byte[] decoded = PdfFilters.decode(encoded, section.get("Filter"), section.get("DecodeParms"), expectedLength);
        if (decoded.length != expectedLength) {
            throw PdfLexer.error("Truncated PDF cross-reference stream data", offset);
        }
        readStreamRows(decoded, widths, ranges, input.length(), offset, hybrid);
        return section;
    }

    /** Reads big-endian xref records according to the stream's widths and index ranges. / 스트림의 열 너비와 인덱스 범위에 따라 빅 엔디언 항목을 읽는다.
     * @param data decoded xref bytes / 해제한 교차 참조 바이트
     * @param widths three column widths / 세 열의 너비
     * @param ranges pairs of object numbers and row counts / 객체 번호와 행 수의 쌍들
     * @param length source byte length / 원본 바이트 길이
     * @param offset stream offset for diagnostics / 진단용 스트림 오프셋
     * @param hybrid whether these entries override this revision's table / 이번 개정의 표를 덮어쓰는 항목인지 여부
     * @throws PdfException on malformed entries, limits or duplicates / 항목 형식·한도·중복 오류 시
     */
    private void readStreamRows(byte[] data, int[] widths, int[] ranges, long length, long offset, boolean hybrid) throws PdfException {
        BitSet seen = new BitSet();
        int position = 0;
        // 구역에서 정한 순서대로 각 객체 번호에 해당하는 행을 읽는다.
        for (int i = 0; i < ranges.length; i += 2) {
            int end = ranges[i] + ranges[i + 1];
            // 0바이트 열은 종류 1, 나머지 열은 0을 기본값으로 사용한다.
            for (int number = ranges[i]; number < end; number++) {
                long kind = widths[0] == 0 ? 1 : field(data, position, widths[0]);
                position += widths[0];
                long location = field(data, position, widths[1]);
                position += widths[1];
                long detail = field(data, position, widths[2]);
                position += widths[2];
                if (kind == 0) {
                    if (location < 0 || location > PdfObjectReader.MAX_OBJECT_NUMBER || !isGeneration(detail)) {
                        throw PdfLexer.error("Invalid free PDF cross-reference record", offset);
                    }
                    record(seen, number, location, (int) detail, true, -1, hybrid, offset);
                } else if (kind == 1) {
                    if (number == 0 || location <= 0 || location >= length || !isGeneration(detail)) {
                        throw PdfLexer.error("Invalid PDF cross-reference stream object offset", offset);
                    }
                    record(seen, number, location, (int) detail, false, -1, hybrid, offset);
                } else if (kind == 2) {
                    if (number == 0 || location <= 0 || location > PdfObjectReader.MAX_OBJECT_NUMBER
                            || detail < 0 || detail >= PdfObjectStream.MAX_OBJECTS) {
                        throw PdfLexer.error("Invalid compressed PDF cross-reference record", offset);
                    }
                    record(seen, number, location, 0, false, (int) detail, hybrid, offset);
                } else {
                    // 알려지지 않은 종류는 PDF 널처럼 이전 개정의 객체를 가린다.
                    record(seen, number, 0, 0, true, -1, hybrid, offset);
                }
            }
        }
    }

    /** Reads a big-endian integer field; a negative result represents a value above signed long range. / 빅 엔디언 정수 필드를 읽는다. 음수 결과는 long 범위의 상한을 초과한 값이다.
     * @param bytes decoded table / 해제한 표
     * @param offset start index in the table / 표 안의 시작 인덱스
     * @param width number of bytes / 바이트 수
     * @return raw field value / 필드 원시 값
     */
    private static long field(byte[] bytes, int offset, int width) {
        long value = 0;
        // 왼쪽부터 바이트를 붙이며 0바이트 필드에는 0을 반환한다.
        for (int i = 0; i < width; i++) {
            value = (value << 8) | (bytes[offset + i] & 0xFF);
        }
        return value;
    }

    /** Checks a generation field against the unsigned 16-bit range. / 세대 번호가 부호 없는 16비트 범위에 들어가는지 검사한다.
     * @param generation parsed field / 읽은 세대 번호
     * @return true for a valid generation / 올바른 세대 번호일 때 true
     */
    private static boolean isGeneration(long generation) {
        return generation >= 0 && generation <= PdfObjectReader.MAX_GENERATION;
    }

    /** Parses direct nonnegative integer array entries used by a cross-reference stream. / 교차 참조 스트림의 음수 아닌 직접 정수 배열을 해석한다.
     * @param array array object / 배열 객체
     * @param length required number of entries, or -1 / 배열에 필요한 항목 수 또는 -1
     * @param maximum largest field value / 필드 최댓값
     * @param key dictionary key / 사전 키
     * @param offset section offset / 구역 오프셋
     * @return validated array / 검증한 배열
     * @throws PdfException if the array or a field is invalid / 배열 또는 필드 오류 시
     */
    private static int[] integers(PdfObject array, int length, int maximum, String key, long offset) throws PdfException {
        if (array == null || array.type != PdfObject.Type.ARRAY) {
            throw PdfLexer.error("Expected PDF xref /" + key + " array", offset);
        }
        List<PdfObject> values = array.items();
        if (length >= 0 && values.size() != length) {
            throw PdfLexer.error("Invalid PDF xref /" + key + " length", offset);
        }
        int[] result = new int[values.size()];
        // 부호 없는 정수만 받아 배열에 저장한다.
        for (int i = 0; i < result.length; i++) {
            long value = trailerInteger(values.get(i), key, offset);
            if (value > maximum) {
                throw PdfLexer.error("Invalid PDF xref /" + key + " entry", offset);
            }
            result[i] = (int) value;
        }
        return result;
    }

    /** Validates the section's declared object number space. / 구역이 선언한 객체 번호 범위를 검사한다.
     * @param section table trailer or stream dictionary / 표 트레일러 또는 스트림 사전
     * @param offset section offset / 구역 오프셋
     * @return upper bound exclusive for object numbers / 객체 번호의 상한 다음 값
     * @throws PdfException if the declared size is invalid / 선언한 크기 오류 시
     */
    private static int sectionSize(Map<String, PdfObject> section, long offset) throws PdfException {
        long size = trailerInteger(section.get("Size"), "Size", offset);
        if (size <= 0 || size > (long) PdfObjectReader.MAX_OBJECT_NUMBER + 1) {
            throw PdfLexer.error("Invalid PDF trailer size", offset);
        }
        return (int) size;
    }

    /** Counts physical rows across tables and streams before reading them. / 표와 스트림을 읽기 전에 전체 물리 행 수를 계산한다.
     * @param count new rows / 새 행 수
     * @param offset section offset / 구역 오프셋
     * @throws PdfException if the total exceeds the row budget / 전체 행 한도를 넘을 때
     */
    private void addRows(int count, long offset) throws PdfException {
        if (count > MAX_ROWS - rows) {
            throw PdfLexer.limit("PDF cross-reference row limit exceeded", offset);
        }
        rows += count;
    }

    /** Records a new slot or a hybrid override, keeping any newer revision intact. / 새 슬롯이나 혼합 스트림 항목을 기록하고 더 새 개정의 항목을 유지한다.
     * @param seen object numbers already read in the same section / 같은 구역에서 이미 읽은 객체 번호
     * @param number object number / 객체 번호
     * @param location file offset, stream number or free pointer / 파일 오프셋·스트림 번호·빈 객체 포인터
     * @param generation object generation / 객체 세대 번호
     * @param free whether undefined in this revision / 현재 개정에서 미정의인지 여부
     * @param streamIndex index in object stream or -1 / 객체 스트림 인덱스 또는 -1
     * @param hybrid whether the stream overrides this revision's table / 현재 개정의 표를 덮어쓸지 여부
     * @param diagnostic source offset for diagnostics / 진단용 원본 오프셋
     * @throws PdfException if the section repeats an object or exhausts the memory budget / 객체가 중복되거나 메모리 한도를 넘을 때
     */
    private void record(BitSet seen, int number, long location, int generation, boolean free, int streamIndex,
            boolean hybrid, long diagnostic) throws PdfException {
        if (seen.get(number)) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "Duplicate PDF cross-reference entry at byte " + diagnostic, false);
        }
        seen.set(number);
        Integer key = Integer.valueOf(number);
        Entry previous = entries.get(key);
        if (previous == null && entries.size() == MAX_ENTRIES) {
            throw PdfLexer.limit("Too many PDF cross-reference entries", diagnostic);
        }
        if (previous == null || (hybrid && previous.revision == revision)) {
            entries.put(key, new Entry(location, generation, free, streamIndex, revision));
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
    static boolean isDocumentKey(String key) {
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
