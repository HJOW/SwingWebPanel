package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reconstructs a damaged PDF index using structurally validated object boundaries. / 구조가 확인된 객체 경계에서 손상된 PDF 인덱스를 복구한다. */
final class PdfRecovery {

    /** Recovery searches bounded files so a badly damaged large file cannot trigger an unlimited scan. / 심하게 손상된 대용량 파일의 무제한 검색을 막기 위한 검색 크기. */
    private static final long MAX_SCAN_BYTES = 64L * 1024 * 1024;
    /** Largest stream whose unknown length can be searched for a closing marker. / 길이를 알 수 없어도 종료 표식을 검색할 최대 스트림 크기. */
    private static final long MAX_STREAM_SCAN = 32L * 1024 * 1024;
    /** Maximum number of candidate object headers tested during recovery. / 복구 중 검사할 최대 객체 헤더 후보 수. */
    private static final int MAX_CANDIDATES = 500000;

    /** Random-access file or array. / 임의 접근 파일 또는 배열. */
    private final PdfInput input;
    /** Latest physically discovered object locations. / 파일에서 마지막으로 찾은 객체 위치. */
    private final Map<Integer, PdfXref.Entry> located = new HashMap<Integer, PdfXref.Entry>();
    /** Newest values of the standard trailer entries found during scanning. / 검색 중 찾은 표준 트레일러 항목의 최신 값. */
    private final Map<String, PdfObject> trailer = new LinkedHashMap<String, PdfObject>();
    /** A discovered catalog reference to use when the trailer was lost. / 트레일러가 사라졌을 때 사용할 카탈로그 참조. */
    private PdfObject catalog;
    /** Offset of the last discovered conventional table or XRef stream. / 마지막으로 찾은 기존 표 또는 XRef 스트림 오프셋. */
    private long lastIndex = -1;
    /** Offset of the last complete indirect object. / 마지막으로 완결된 간접 객체 오프셋. */
    private long lastObject = -1;
    /** Number of probable object headers examined. / 검사한 객체 헤더 후보 수. */
    private int candidates;
    /** Maximum object number in the recovered index. / 복구한 인덱스의 최댓값 객체 번호. */
    private int lastNumber;

    /** Starts recovery on a source whose size was checked. / 크기 한도를 확인한 원본의 복구를 시작한다.
     * @param input source bytes / 원본 바이트
     */
    private PdfRecovery(PdfInput input) {
        this.input = input;
    }

    /** Attempts to restore a valid index after startxref or table damage. / startxref 또는 교차 참조 표가 손상된 경우 정상 인덱스 복구를 시도한다.
     * @param input source bytes / 원본 바이트
     * @return recovered index, or null if nothing trustworthy was found / 복구 인덱스 또는 확인한 항목이 없으면 null
     * @throws IOException if scanning cannot finish within its budget or read the file / 검색 한도 또는 파일 읽기 오류 시
     */
    static PdfXref scan(PdfInput input) throws IOException {
        if (input.length() > MAX_SCAN_BYTES) {
            throw PdfLexer.limit("PDF cross-reference recovery search exceeds 64 MiB", 0);
        }
        return new PdfRecovery(input).scan();
    }

    /** Scans recognized object and trailer markers, then prefers a still-valid original index. / 객체와 트레일러 표식을 찾고 읽을 수 있는 원래 인덱스를 우선 사용한다.
     * @return recovered index or null / 복구 인덱스 또는 null
     * @throws IOException if recovery cannot read or finish scanning / 복구 읽기 또는 검색 실패 시
     */
    private PdfXref scan() throws IOException {
        PdfLexer lexer = new PdfLexer(input, 0, input.length());
        // 후보를 한 줄씩 찾되 완전한 객체는 끝 표식 다음으로 바로 이동한다.
        while (true) {
            lexer.skipSpace();
            long start = lexer.position();
            int c = lexer.peek();
            if (c < 0) {
                break;
            }
            if (c >= '0' && c <= '9') {
                if (++candidates > MAX_CANDIDATES) {
                    throw PdfLexer.limit("PDF recovery has too many candidate object headers", start);
                }
                if (object(lexer, start)) {
                    continue;
                }
            } else if (c == 'x' || c == 't') {
                if (marker(lexer, start)) {
                    continue;
                }
            }
            lexer.seek(start);
            skipLine(lexer);
        }
        if (lastIndex > 0 && lastIndex >= lastObject) {
            try {
                PdfXref original = PdfXref.load(input, lastIndex);
                if (original.hasReadableRoot(input)) {
                    return original;
                }
            } catch (PdfException e) {
                if (!e.allowsIndexRecovery()) {
                    throw e;
                }
            }
        }
        if (PdfCatalog.missing(trailer.get("Root")) && catalog != null) {
            trailer.put("Root", catalog);
        }
        if (located.isEmpty() || PdfCatalog.missing(trailer.get("Root"))) {
            return null;
        }
        trailer.put("Size", new PdfObject(PdfObject.Type.INTEGER, Long.valueOf(lastNumber + 1L)));
        return PdfXref.rebuilt(located, trailer);
    }

    /** Recognizes a complete indirect object at a candidate location. / 후보 위치에서 완결된 간접 객체를 찾는다.
     * @param lexer positioned at the first digit / 첫 숫자 위치에 맞춘 렉서
     * @param start candidate byte offset / 후보 바이트 오프셋
     * @return true after reaching the end of the recovered object / 복구 객체의 끝을 찾았으면 true
     * @throws IOException if parsing fails after a valid header or reads beyond the budget / 확인한 헤더 뒤의 해석 실패 또는 한도 초과 시
     */
    private boolean object(PdfLexer lexer, long start) throws IOException {
        PdfObject.Reference reference;
        try {
            reference = PdfFile.readHeader(lexer);
        } catch (PdfException e) {
            // 일반 표의 행이나 숫자로 시작하는 줄은 객체 헤더가 아니다.
            return false;
        }
        PdfObject value;
        PdfLexer.Token end;
        try {
            value = new PdfObjectReader(lexer).read();
            end = lexer.next();
        } catch (PdfException e) {
            if (!e.allowsIndexRecovery()) {
                throw e;
            }
            return false;
        }
        PdfFile.Indirect exact = null;
        if (!PdfXref.isWord(end, "endobj")) {
            if (value.type != PdfObject.Type.DICTIONARY || !PdfXref.isWord(end, "stream")) {
                return false;
            }
            long data = lexer.position();
            try {
                exact = PdfFile.readStream(value, value.entries().get("Length"), lexer, input.length(), reference);
            } catch (PdfException e) {
                if (!e.allowsIndexRecovery()) {
                    throw e;
                }
                lexer.seek(data);
                skipStream(lexer);
            }
        }
        put(reference.number, new PdfXref.Entry(start, reference.generation, false, -1, 0), start);
        lastObject = start;
        String type = typeName(value);
        if ("Catalog".equals(type)) {
            catalog = new PdfObject(PdfObject.Type.REFERENCE, reference);
        } else if ("XRef".equals(type) && exact != null) {
            lastIndex = start;
            mergeTrailer(value.entries());
        } else if ("ObjStm".equals(type) && exact != null && PdfCatalog.missing(trailer.get("Encrypt"))) {
            recoverCompressed(reference.number, exact);
        }
        return true;
    }

    /** Recognizes a conventional table start or trailer dictionary. / 기존 교차 참조 표의 시작 또는 트레일러 사전을 찾는다.
     * @param lexer positioned at a possible marker / 표식 후보 위치의 렉서
     * @param offset marker offset / 표식 오프셋
     * @return true if a complete marker was read / 완전한 표식을 읽었으면 true
     * @throws IOException on an input or limit failure / 입력 또는 한도 오류 시
     */
    private boolean marker(PdfLexer lexer, long offset) throws IOException {
        try {
            PdfLexer.Token token = lexer.next();
            if (PdfXref.isWord(token, "xref")) {
                lastIndex = offset;
                return true;
            }
            if (PdfXref.isWord(token, "trailer")) {
                PdfObject value = new PdfObjectReader(lexer).read();
                if (value.type == PdfObject.Type.DICTIONARY) {
                    mergeTrailer(value.entries());
                    return true;
                }
            }
        } catch (PdfException e) {
            if (!e.allowsIndexRecovery()) {
                throw e;
            }
        }
        return false;
    }

    /** Skips a stream whose indirect or damaged Length is unavailable during scanning. / 검색 시 간접 또는 손상된 Length를 쓸 수 없는 스트림을 건너뛴다.
     * @param lexer positioned after the stream keyword / stream 키워드 다음에 놓인 렉서
     * @throws IOException if no verified closing markers occur within the budget / 한도 안에서 확인 가능한 종료 표식이 없을 때
     */
    private void skipStream(PdfLexer lexer) throws IOException {
        long limit = Math.min(input.length(), lexer.position() + MAX_STREAM_SCAN);
        // 바이트를 직접 비교하여 바이너리 페이로드를 PDF 객체 문법으로 읽지 않는다.
        while (lexer.position() < limit) {
            int c = lexer.read();
            if ((c == '\r' || c == '\n') && lexer.peek() == 'e') {
                long at = lexer.position();
                if (isEndStream(at, limit)) {
                    lexer.seek(at + 9);
                    if (PdfXref.isWord(lexer.next(), "endobj")) {
                        return;
                    }
                    lexer.seek(at);
                }
            }
        }
        if (limit < input.length()) {
            throw PdfLexer.limit("PDF stream recovery search exceeds 32 MiB", limit);
        }
        throw PdfLexer.error("Missing PDF stream end during index recovery", limit);
    }

    /** Matches the endstream word at a likely stream boundary. / 스트림 경계 후보에서 endstream 단어와 일치하는지 확인한다.
     * @param start candidate offset / 후보 오프셋
     * @param limit maximum search position / 검색 위치의 상한
     * @return true for an exact marker / 표식 전체가 일치하면 true
     * @throws IOException if input cannot be read / 입력을 읽을 수 없을 때
     */
    private boolean isEndStream(long start, long limit) throws IOException {
        String marker = "endstream";
        if (start + marker.length() >= limit) {
            return false;
        }
        // 예상 길이만 비교한 다음 토큰 끝 공백을 확인한다.
        for (int i = 0; i < marker.length(); i++) {
            if (input.at(start + i) != marker.charAt(i)) {
                return false;
            }
        }
        return PdfLexer.isSpace(input.at(start + marker.length()));
    }

    /** Recovers index entries from a readable object stream. / 읽을 수 있는 객체 스트림에서 압축 객체 위치를 복구한다.
     * @param number container object number / 컨테이너 객체 번호
     * @param stream validated stream range / 검증한 스트림 구간
     * @throws IOException if reading exceeds a processing limit or source I/O fails / 처리 한도 초과 또는 원본 입출력 오류 시
     */
    private void recoverCompressed(int number, PdfFile.Indirect stream) throws IOException {
        Map<String, PdfObject> metadata = stream.value.entries();
        PdfObjectStream decoded;
        try {
            byte[] encoded = input.bytes(stream.streamOffset, stream.streamLength);
            byte[] data = PdfFilters.decode(encoded, metadata.get("Filter"), metadata.get("DecodeParms"), PdfFilters.outputLimit());
            decoded = PdfObjectStream.read(number, stream.value, data);
        } catch (PdfException e) {
            if (e.getKind() == PdfException.Kind.LIMIT_EXCEEDED) {
                throw e;
            }
            return;
        }
        // 압축 객체의 컨테이너 번호와 인덱스를 기록한다. 컨테이너 자신은 압축 항목이 될 수 없다.
        for (int i = 0; i < decoded.size(); i++) {
            int identifier = decoded.identifier(i);
            if (identifier != number) {
                put(identifier, new PdfXref.Entry(number, 0, false, i, 0), stream.streamOffset);
            }
        }
    }

    /** Stores a recovered object location, keeping the latest complete occurrence. / 복구한 객체 위치를 저장하고 가장 최근의 완결 항목을 남긴다.
     * @param number object number / 객체 번호
     * @param entry validated location / 검증한 위치
     * @param offset byte offset for a diagnostic / 진단에 표시할 바이트 오프셋
     * @throws PdfException if the index grows beyond its memory budget / 인덱스가 메모리 한도를 넘을 때
     */
    private void put(int number, PdfXref.Entry entry, long offset) throws PdfException {
        Integer key = Integer.valueOf(number);
        if (located.size() == PdfXref.MAX_ENTRIES && !located.containsKey(key)) {
            throw PdfLexer.limit("Too many PDF objects during cross-reference recovery", offset);
        }
        located.put(key, entry);
        lastNumber = Math.max(lastNumber, number);
    }

    /** Retains the newest recognized trailer keys. / 가장 최근에 읽은 표준 트레일러 키를 보관한다.
     * @param entries trailer or xref stream dictionary / 트레일러 또는 교차 참조 스트림 사전
     */
    private void mergeTrailer(Map<String, PdfObject> entries) {
        // 표준 트레일러 키에 해당하는 값만 다음 복구 단계에 남긴다.
        for (Map.Entry<String, PdfObject> item : entries.entrySet()) {
            if (PdfXref.isDocumentKey(item.getKey())) {
                trailer.put(item.getKey(), item.getValue());
            }
        }
    }

    /** Gets a dictionary's direct Type name, if present. / 사전에 있으면 직접 Type 이름을 반환한다.
     * @param value parsed direct object / 해석한 직접 객체
     * @return type name or null / 종류 이름 또는 null
     */
    private static String typeName(PdfObject value) {
        if (value.type != PdfObject.Type.DICTIONARY) {
            return null;
        }
        PdfObject type = value.entries().get("Type");
        return type != null && type.type == PdfObject.Type.NAME ? type.name() : null;
    }

    /** Advances past one physical line when no structure starts there. / 그 위치에서 구조가 시작되지 않으면 물리 줄 하나를 건너뛴다.
     * @param lexer scanning cursor / 검색 렉서
     * @throws IOException on input failure / 입력 실패 시
     */
    private static void skipLine(PdfLexer lexer) throws IOException {
        int c;
        // CR과 LF 중 먼저 만나는 줄 끝까지만 읽는다.
        do {
            c = lexer.read();
        } while (c >= 0 && c != '\r' && c != '\n');
    }
}
