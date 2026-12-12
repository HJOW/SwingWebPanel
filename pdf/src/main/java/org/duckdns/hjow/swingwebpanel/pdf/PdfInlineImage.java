package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Isolates PDF inline image dictionary entries and binary sample bytes. / PDF 인라인 이미지의 사전 항목과 바이너리 샘플 바이트를 분리해 읽는다. */
final class PdfInlineImage {
    /** Maximum dictionary entries including unknown keys. / 알 수 없는 키를 포함한 사전 항목 상한. */
    private static final int MAX_FIELDS = 64;
    /** Maximum retained dictionary value bytes. / 보관하는 사전 값 바이트 상한. */
    private static final int MAX_DICTIONARY = 1024 * 1024;
    /** Supported specification keys and their optional abbreviations. / 지원하는 사양의 키와 선택 약어. */
    private static final String[][] KEYS = { { "BitsPerComponent", "BPC" }, { "ColorSpace", "CS" }, { "Decode", "D" },
            { "DecodeParms", "DP" }, { "Filter", "F" }, { "Height", "H" }, { "ImageMask", "IM" }, { "Intent", "Intent" },
            { "Interpolate", "I" }, { "Width", "W" } };

    /** Dictionary shared with the XObject sample decoder. / XObject 샘플 디코더와 공유하는 사전. */
    final Map<String, PdfObject> entries;
    /** Complete decoded page or form stream. / 디코딩한 쪽 또는 폼 전체 스트림. */
    private final byte[] bytes;
    /** Content lexer left just after ID until the image data is consumed. / 이미지 데이터를 소비할 때까지 ID 바로 뒤에 있는 콘텐츠 어휘 해석기. */
    private final PdfLexer lexer;

    /** Reads the key-value pairs after BI and stops just after ID. / BI 뒤의 키·값 쌍을 읽고 ID 바로 뒤에서 멈춘다.
     * @param bytes decoded content bytes owned by the caller during processing / 처리하는 동안 호출자가 보유하는 디코딩 콘텐츠 바이트
     * @param lexer content lexer after BI / BI 바로 뒤의 콘텐츠 어휘 해석기
     * @param values direct PDF value reader over the same lexer / 같은 어휘 해석기를 쓰는 직접 PDF 값 해석기
     * @throws IOException on a malformed or oversized inline dictionary / 인라인 사전 형식 오류 또는 한도 초과 시
     */
    PdfInlineImage(byte[] bytes, PdfLexer lexer, PdfObjectReader values) throws IOException {
        this.bytes = bytes;
        this.lexer = lexer;
        Map<String, PdfObject> dictionary = new LinkedHashMap<String, PdfObject>();
        long retained = 0;
        int count = 0;
        // 사양에 정의한 키만 보관하지만 알 수 없는 항목의 값도 문법에 따라 읽는다.
        while (true) {
            PdfLexer.Token key = lexer.next();
            if (key.type == PdfLexer.Type.WORD && "ID".equals(key.text)) {
                entries = Collections.unmodifiableMap(dictionary);
                return;
            }
            if (count++ == MAX_FIELDS) {
                throw PdfLexer.limit("Too many PDF inline image dictionary fields", key.offset);
            }
            if (key.type != PdfLexer.Type.NAME) {
                throw PdfLexer.error("Expected PDF inline image name or ID", key.offset);
            }
            PdfObject value = values.read(lexer.next());
            String name = canonical(key.text);
            retained += key.text.length() + value.retainedBytes() + 8;
            if (retained > MAX_DICTIONARY) {
                throw PdfLexer.limit("PDF inline image dictionary exceeds its byte limit", key.offset);
            }
            if (name != null) {
                dictionary.put(name, value);
            }
        }
    }

    /** Consumes image samples through the initial filter's data end and then EI. / 첫 필터의 데이터 끝까지 이미지 샘플을 읽은 뒤 EI를 소비한다.
     * @param image validated image layout / 검증한 이미지 배치
     * @param content shared page budget / 공용 쪽 예산
     * @param offset start of BI for reporting errors / 오류 보고에 사용할 BI 시작 위치
     * @return complete binary sample bytes / 전체 바이너리 샘플 바이트
     * @throws IOException on invalid framing, unsupported filters or limits / 프레이밍 오류·미지원 필터 또는 한도 초과 시
     */
    byte[] samples(PdfImage image, PdfContent content, long offset) throws IOException {
        PdfObject filter = entries.get("Filter");
        boolean filtered = !PdfCatalog.missing(filter) && !(filter.type == PdfObject.Type.ARRAY && filter.items().isEmpty());
        boolean ascii = filtered && isAscii(filter);
        image.charge(content, filtered ? 0 : image.dataLength, offset);
        int separator = lexer.peek();
        if (PdfLexer.isSpace(separator)) {
            lexer.read();
        } else if (!ascii) {
            throw PdfLexer.error("Missing white space after PDF inline image ID", lexer.position());
        }
        int start = (int) lexer.position();
        try {
            return decode(filter, filtered, ascii, start, image.dataLength, content, offset);
        } catch (PdfException failure) {
            // 단일 공백 해석이 실패할 때만 CRLF를 줄끝 구분 하나로 보고 다시 확인한다.
            if (failure.getKind() != PdfException.Kind.INVALID_FORMAT || separator != '\r' || start == bytes.length || bytes[start] != '\n') {
                throw failure;
            }
            return decode(filter, filtered, ascii, start + 1, image.dataLength, content, offset);
        }
    }

    /** Uses the selected data boundary method and validates the following EI token. / 선택한 데이터 경계 계산 방법을 쓰고 다음 EI 토큰을 검증한다.
     * @param filter image filter declaration or null / 이미지 필터 선언 또는 null
     * @param filtered true if there is a filter / 필터가 있으면 true
     * @param ascii true when the first filter has an ASCII end marker / 첫 필터에 ASCII 종료 표식이 있으면 true
     * @param start first data offset / 첫 데이터 위치
     * @param length exact decoded sample byte length / 디코딩한 샘플 바이트의 정확한 길이
     * @param content shared page budget / 공용 쪽 예산
     * @param offset BI source location / BI 원본 위치
     * @return decoded samples / 디코딩한 샘플
     * @throws IOException on invalid data, filter or EI / 데이터·필터·EI 오류 시
     */
    private byte[] decode(PdfObject filter, boolean filtered, boolean ascii, int start, int length, PdfContent content, long offset)
            throws IOException {
        if (filtered) {
            PdfFilters.Source source = new PdfFilters.Source(bytes, start, bytes.length);
            byte[] samples = PdfFilters.decodeInline(source, filter, entries.get("DecodeParms"), length, content, offset);
            if (samples.length != length) {
                throw PdfLexer.error("Incorrect PDF inline image sample length", start);
            }
            finish(source.consumed, ascii);
            return samples;
        }
        int end = start + length;
        finish(end, false);
        return Arrays.copyOfRange(bytes, start, end);
    }

    /** Identifies an ASCII outer filter whose end marker can delimit EI directly. / 종료 표식이 곧바로 EI를 구분할 수 있는 ASCII 바깥 필터를 식별한다.
     * @param filter nonempty filter declaration / 비어 있지 않은 필터 선언
     * @return true for ASCIIHex or ASCII85 / ASCIIHex 또는 ASCII85이면 true
     */
    private static boolean isAscii(PdfObject filter) {
        PdfObject first = filter.type == PdfObject.Type.ARRAY ? filter.items().get(0) : filter;
        if (first.type != PdfObject.Type.NAME) {
            return false;
        }
        String name = first.name();
        return "ASCIIHexDecode".equals(name) || "AHx".equals(name) || "ASCII85Decode".equals(name) || "A85".equals(name);
    }

    /** Requires the next token outside the exact data range to be EI. / 정확히 계산한 데이터 범위 밖의 다음 토큰이 EI인지 확인한다.
     * @param end first byte after encoded image data / 인코딩 이미지 데이터 다음 첫 바이트
     * @param ascii whether a text EOD marker already separated the tokens / 텍스트 EOD 표식으로 토큰을 이미 구분했는지 여부
     * @throws IOException when the data or terminator is incomplete / 데이터 또는 종료 표식이 불완전할 때
     */
    private void finish(int end, boolean ascii) throws IOException {
        if (end >= bytes.length || (!ascii && !PdfLexer.isSpace(bytes[end] & 255))) {
            throw PdfLexer.error("Missing EI after PDF inline image data", Math.min(end, bytes.length));
        }
        lexer.seek(end);
        PdfLexer.Token token = lexer.next();
        if (token.type != PdfLexer.Type.WORD || !"EI".equals(token.text)) {
            throw PdfLexer.error("Expected EI after PDF inline image data", token.offset);
        }
    }

    /** Normalizes an inline dictionary key to its full specification name. / 인라인 사전 키를 사양의 전체 이름으로 바꾼다.
     * @param key original key name / 원본 키 이름
     * @return canonical name or null if ignored / 정규 이름 또는 무시할 키이면 null
     */
    private static String canonical(String key) {
        // 전체 이름과 약어 둘 다 같은 사전 항목에 저장한다.
        for (String[] names : KEYS) {
            if (key.equals(names[0]) || key.equals(names[1])) {
                return names[0];
            }
        }
        return null;
    }
}
