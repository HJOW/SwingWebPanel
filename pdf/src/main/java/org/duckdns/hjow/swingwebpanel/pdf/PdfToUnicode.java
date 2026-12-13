package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Maps raw font codes or character collection CIDs to Unicode text. / 원시 글꼴 코드 또는 문자 모음 CID를 유니코드 텍스트에 연결한다. */
final class PdfToUnicode {
    /** Maximum bytes in one decoded ToUnicode CMap. / 디코딩한 ToUnicode CMap 하나의 최대 바이트. */
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    /** Maximum decoded entries including overwritten mappings. / 덮어쓴 매핑을 포함한 최대 디코딩 항목 수. */
    private static final int MAX_MAPPINGS = 65536;
    /** Maximum number of declared code boxes in one effective codespace. / 유효 코드 공간 하나에 선언할 코드 직사각형의 최대 개수. */
    private static final int MAX_SPACES = 128;
    /** Maximum byte length of one UTF-16BE output string. / UTF-16BE 출력 문자열 하나의 최대 바이트 길이. */
    private static final int MAX_TARGET_BYTES = 1024;
    /** Maximum inherited embedded ToUnicode maps. / 상속한 내장 ToUnicode 매핑의 최대 깊이. */
    private static final int MAX_DEPTH = 16;
    /** Package path of Adobe's bundled CID-to-Unicode collection data. / 동봉한 Adobe CID→Unicode 문자 모음 자료의 패키지 경로. */
    private static final String RESOURCE_PATH = "cmap/unicode/";
    /** Loaded collection maps guarded by the named lookup method. / 이름 조회 메서드의 잠금으로 보호하는 해석한 문자 모음 매핑. */
    private static final Map<String, PdfToUnicode> COLLECTIONS = new HashMap<String, PdfToUnicode>();
    /** Optional program name supplied by CMapName. / CMapName으로 제공한 선택 프로그램 이름. */
    private final String name;
    /** Local mapping from length-tagged raw codes to Unicode sequences. / 길이 표시 원시 코드에서 유니코드 수열로의 지역 매핑. */
    private final Map<Long, String> mappings;
    /** Effective code boxes used to validate local mappings. / 지역 매핑 검증에 쓰는 유효 코드 직사각형. */
    private final List<PdfCMapRanges.Box> spaces;
    /** Optional inherited mapping. / 선택 상속 매핑. */
    private final PdfToUnicode base;
    /** Whether an Identity base maps two-byte values directly to Unicode. / Identity 기반이 두 바이트 값을 유니코드에 바로 매핑하는지 여부. */
    private final boolean identity;

    /** Builds a decoded map and checks its local codes against the inherited codespace. / 디코딩한 매핑을 만들고 지역 코드를 상속 코드 공간과 대조한다.
     * @param data parsed program definitions / 해석한 프로그램 정의
     * @param base inherited map if present / 있으면 상속 매핑
     * @param identity whether this is a compatibility Identity mapping / 호환 Identity 매핑인지 여부
     * @param offset program position for diagnostics / 진단에 사용할 프로그램 위치
     * @throws IOException when no effective codespace covers the inputs / 입력을 덮는 유효 코드 공간이 없을 때
     */
    private PdfToUnicode(Definition data, PdfToUnicode base, boolean identity, long offset) throws IOException {
        name = data.name;
        mappings = data.mappings;
        this.base = base;
        this.identity = identity;
        spaces = new ArrayList<PdfCMapRanges.Box>(data.spaces);
        if (base != null) {
            // 상위와 같은 범위는 다시 보관하지 않아 상속 길이만큼 반복하지 않는다.
            for (PdfCMapRanges.Box inherited : base.spaces) {
                boolean duplicate = false;
                // 코드 공간의 양쪽 경계와 바이트 수가 모두 같은지 확인한다.
                for (PdfCMapRanges.Box local : spaces) {
                    if (local.length == inherited.length && local.low == inherited.low && local.high == inherited.high) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    spaces.add(inherited);
                }
            }
        }
        if (spaces.isEmpty() || spaces.size() > MAX_SPACES) {
            throw PdfLexer.error("Invalid PDF ToUnicode codespace size", offset);
        }
        // 각 입력 코드가 같은 바이트 길이를 가진 유효 코드 공간에 속해야 한다.
        for (Long code : mappings.keySet()) {
            PdfInput.checkInterrupted();
            long raw = code.longValue() & 0xFFFFFFFFL;
            int length = (int) (code.longValue() >>> 32);
            boolean valid = false;
            // 다른 길이의 접두부 일치는 실제 문자 코드로 인정하지 않는다.
            for (PdfCMapRanges.Box box : spaces) {
                if (box.length == length && box.matches(raw, length)) {
                    valid = true;
                    break;
                }
            }
            if (!valid) {
                throw PdfLexer.error("PDF ToUnicode code outside its codespace", offset);
            }
        }
    }

    /** Opens a font's optional explicit Unicode mapping. / 글꼴의 선택 명시 유니코드 매핑을 연다.
     * @param file opened PDF / 열린 PDF
     * @param value optional stream reference or named map / 선택 스트림 참조 또는 이름 매핑
     * @param content shared page font allowance / 공유 쪽 글꼴 한도
     * @param offset caller source position / 호출자 원본 위치
     * @return decoded map or null when no map is present / 디코딩한 매핑, 없으면 null
     * @throws IOException if an explicit map is malformed or unavailable / 명시 매핑이 잘못되거나 사용 불가능할 때
     */
    static PdfToUnicode read(PdfFile file, PdfObject value, PdfContent content, long offset) throws IOException {
        if (PdfCatalog.missing(value)) {
            return null;
        }
        return read(file, value, content, offset, new HashSet<Integer>());
    }

    /** Resolves an embedded or named Unicode map and its base. / 내장 또는 이름 유니코드 매핑과 그 기반을 해석한다.
     * @param file opened PDF / 열린 PDF
     * @param value stream reference or name / 스트림 참조 또는 이름
     * @param content optional shared page font allowance / 선택 공유 쪽 글꼴 한도
     * @param offset caller source position / 호출자 원본 위치
     * @param active references on the current inheritance chain / 현재 상속 체인의 참조
     * @return decoded Unicode map / 디코딩한 유니코드 매핑
     * @throws IOException on invalid or cyclic inheritance / 잘못된 상속 또는 순환 시
     */
    private static PdfToUnicode read(PdfFile file, PdfObject value, PdfContent content, long offset, Set<Integer> active)
            throws IOException {
        if (value.type == PdfObject.Type.NAME) {
            return named(value.name());
        }
        if (value.type != PdfObject.Type.REFERENCE) {
            throw PdfLexer.error("Expected PDF ToUnicode stream or name", offset);
        }
        Integer number = Integer.valueOf(value.reference().number);
        if (active.size() >= MAX_DEPTH) {
            throw PdfLexer.limit("PDF ToUnicode UseCMap exceeds its depth limit", offset);
        }
        if (!active.add(number)) {
            throw PdfLexer.error("Cyclic PDF ToUnicode UseCMap", offset);
        }
        try {
            PdfFile.Indirect object = file.object(value.reference());
            if (object != null && object.streamOffset < 0 && object.value.type == PdfObject.Type.NAME) {
                return named(object.value.name());
            }
            if (object == null || object.streamOffset < 0) {
                throw PdfLexer.error("Expected an embedded PDF ToUnicode CMap stream", offset);
            }
            Map<String, PdfObject> dictionary = PdfCatalog.dictionary(object.value, "ToUnicode");
            byte[] bytes = file.decodedStream(object, MAX_BYTES);
            if (content != null) {
                content.chargeFontBytes(bytes.length, object.streamOffset);
            }
            Definition data = parse(bytes, content);
            PdfObject parent = dictionary.get("UseCMap");
            PdfToUnicode base = null;
            if (!PdfCatalog.missing(parent)) {
                base = read(file, parent, content, object.streamOffset, active);
                if (data.parent != null && !data.parent.equals(base.name)) {
                    throw PdfLexer.error("PDF ToUnicode stream and body disagree on UseCMap", object.streamOffset);
                }
            } else if (data.parent != null) {
                base = named(data.parent);
            }
            return new PdfToUnicode(data, base, false, object.streamOffset);
        } finally {
            active.remove(number);
        }
    }

    /** Loads a bundled Unicode resource by collection name. / 문자 모음 이름으로 동봉한 유니코드 리소스를 읽는다.
     * @param name named ToUnicode CMap / 이름이 있는 ToUnicode CMap
     * @return Unicode map for that name / 해당 이름의 유니코드 매핑
     * @throws IOException when the requested name is unknown or malformed / 요청 이름이 없거나 자료가 잘못되었을 때
     */
    static synchronized PdfToUnicode named(String name) throws IOException {
        PdfToUnicode map = COLLECTIONS.get(name);
        if (map != null) {
            return map;
        }
        if ("Identity-H".equals(name) || "Identity-V".equals(name)) {
            Definition data = new Definition(null);
            data.name = name;
            data.spaces.add(new PdfCMapRanges.Box(2, 0, 65535, 0));
            map = new PdfToUnicode(data, null, true, 0);
        } else if (name.matches("Adobe-(CNS1|GB1|Japan1|Korea1|KR)-UCS2")) {
            Definition data = parse(resource(name), null);
            if (!name.equals(data.name) || data.parent != null) {
                throw PdfLexer.error("Unexpected bundled PDF Unicode map name or base", 0);
            }
            map = new PdfToUnicode(data, null, false, 0);
        } else {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF Unicode map /" + name);
        }
        COLLECTIONS.put(name, map);
        return map;
    }

    /** Gets the Unicode sequence for a raw code of known byte length. / 바이트 길이를 아는 원시 코드의 유니코드 수열을 얻는다.
     * @param code unsigned raw code / 부호 없는 원시 코드
     * @param length original byte length / 원래 바이트 길이
     * @return mapped Unicode sequence or null when not present / 매핑한 유니코드 수열, 없으면 null
     */
    String lookup(long code, int length) {
        String text = mappings.get(Long.valueOf(((long) length << 32) | code));
        if (text != null) {
            return text;
        }
        if (identity && length == 2 && (code < 0xD800 || code > 0xDFFF)) {
            return String.valueOf((char) code);
        }
        return base == null ? null : base.lookup(code, length);
    }

    /** Reads the selected trusted classpath resource with a decoded byte bound. / 선택한 신뢰 클래스패스 리소스를 디코딩 바이트 한도 안에서 읽는다.
     * @param name validated resource name / 검증한 리소스 이름
     * @return untouched encoded CMap program / 원본 부호화 CMap 프로그램
     * @throws IOException when the resource is missing or too large / 리소스 누락 또는 크기 초과 시
     */
    private static byte[] resource(String name) throws IOException {
        InputStream input = PdfToUnicode.class.getResourceAsStream(RESOURCE_PATH + name);
        if (input == null) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unavailable PDF Unicode resource /" + name);
        }
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            // 디코딩 예정 자료 전체를 바이트 한도 안에서 읽는다.
            while ((count = input.read(buffer)) != -1) {
                PdfInput.checkInterrupted();
                if (count > MAX_BYTES - output.size()) {
                    throw PdfLexer.limit("PDF Unicode resource exceeds its byte budget", 0);
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }

    /** Reads the declarative ToUnicode program without running PostScript. / PostScript를 실행하지 않고 선언형 ToUnicode 프로그램을 읽는다.
     * @param bytes decoded stream bytes / 디코딩한 스트림 바이트
     * @param content optional shared page font allowance / 선택 공유 쪽 글꼴 한도
     * @return local mapping definitions / 지역 매핑 정의
     * @throws IOException for a malformed CMap / 잘못된 CMap 시
     */
    private static Definition parse(byte[] bytes, PdfContent content) throws IOException {
        PdfInput input = new PdfInput(bytes);
        try {
            PdfLexer lexer = new PdfLexer(input, 0, bytes.length);
            Definition data = new Definition(content);
            PdfLexer.Token previous = null;
            PdfLexer.Token key = null;
            boolean started = false;
            // 머리말과 꼬리말 사이에서 CMap 선언에 해당하는 단어만 처리한다.
            for (PdfLexer.Token token = lexer.next(); token.type != PdfLexer.Type.END; token = lexer.next()) {
                if (PdfCMap.word(token, "begincmap")) {
                    if (started) {
                        throw PdfLexer.error("Repeated PDF ToUnicode begincmap", token.offset);
                    }
                    started = true;
                } else if (PdfCMap.word(token, "endcmap")) {
                    if (!started) {
                        throw PdfLexer.error("Unexpected PDF ToUnicode endcmap", token.offset);
                    }
                    return data;
                } else if (started && token.type == PdfLexer.Type.WORD) {
                    data.operator(lexer, key, previous, token);
                }
                key = previous;
                previous = token;
            }
            throw PdfLexer.error("Missing PDF ToUnicode program boundaries", lexer.position());
        } finally {
            input.close();
        }
    }

    /** Local definitions accumulated from a Unicode map body. / 유니코드 매핑 본문에서 누적한 지역 정의. */
    private static final class Definition {
        /** Codespace from this CMap program. / 이 CMap 프로그램의 코드 공간. */
        final List<PdfCMapRanges.Box> spaces = new ArrayList<PdfCMapRanges.Box>();
        /** Unicode sequences indexed by source byte count and value. / 원본 바이트 수와 값으로 색인한 유니코드 수열. */
        final Map<Long, String> mappings = new HashMap<Long, String>();
        /** Optional shared page font allowance. / 선택 공유 쪽 글꼴 한도. */
        private final PdfContent content;
        /** Program's declared name. / 프로그램이 선언한 이름. */
        String name;
        /** Named base from the optional usecmap operator. / 선택 usecmap 연산자의 이름 기반. */
        String parent;
        /** Number of decoded entries before duplicate replacement. / 중복 대체 이전 디코딩한 항목 수. */
        private int entries;

        /** Starts an empty definition set. / 빈 정의 모음을 시작한다.
         * @param content optional shared page allowance / 선택 공유 쪽 한도
         */
        Definition(PdfContent content) {
            this.content = content;
        }

        /** Interprets the counted Unicode mapping sections and simple declarations. / 개수가 있는 유니코드 매핑 구간과 단순 선언을 해석한다.
         * @param lexer lexer after the operator name / 연산자 이름 뒤의 어휘 해석기
         * @param key second most recent token / 두 번째로 최근 토큰
         * @param previous most recent token / 가장 최근 토큰
         * @param token operator token / 연산자 토큰
         * @throws IOException on invalid mappings or definitions / 잘못된 매핑 또는 정의 시
         */
        void operator(PdfLexer lexer, PdfLexer.Token key, PdfLexer.Token previous, PdfLexer.Token token) throws IOException {
            String operation = token.text;
            if ("begincodespacerange".equals(operation)) {
                int count = PdfCMap.unsigned(previous, 100, token.offset);
                if (count > MAX_SPACES - spaces.size()) {
                    throw PdfLexer.limit("PDF ToUnicode exceeds its codespace budget", token.offset);
                }
                // 문자열 두 개마다 같은 길이의 코드 공간을 기록한다.
                for (int i = 0; i < count; i++) {
                    spaces.add(PdfCMap.box(lexer, true));
                }
                PdfCMap.end(lexer, "endcodespacerange");
            } else if ("beginbfchar".equals(operation) || "beginbfrange".equals(operation)) {
                int count = PdfCMap.unsigned(previous, 100, token.offset);
                boolean range = "beginbfrange".equals(operation);
                // 각 시작 값과 길이 또는 단일 값을 해당 출력 문자열에 연결한다.
                for (int i = 0; i < count; i++) {
                    PdfLexer.Token first = lexer.next();
                    long code = PdfCMap.code(first);
                    if (range) {
                        range(lexer, first, code);
                    } else {
                        record(code, first.data.length, destination(lexer.next()), first.offset);
                    }
                }
                PdfCMap.end(lexer, range ? "endbfrange" : "endbfchar");
            } else if ("def".equals(operation) && key != null && key.type == PdfLexer.Type.NAME
                    && "CMapName".equals(key.text) && previous != null && previous.type == PdfLexer.Type.NAME) {
                name = previous.text;
            } else if ("usecmap".equals(operation)) {
                if (previous == null || previous.type != PdfLexer.Type.NAME || parent != null) {
                    throw PdfLexer.error("Invalid PDF ToUnicode usecmap operand", token.offset);
                }
                parent = previous.text;
            }
        }

        /** Reads a consecutive source range and a sequential or explicit Unicode target. / 연속 원본 범위와 순차 또는 명시 유니코드 대상을 읽는다.
         * @param lexer position after the first source token / 첫 원본 토큰 뒤의 위치
         * @param first first source token / 첫 원본 토큰
         * @param low unsigned first source code / 부호 없는 첫 원본 코드
         * @throws IOException for reversed, oversized or truncated mappings / 역순·크기 초과·잘린 매핑 시
         */
        private void range(PdfLexer lexer, PdfLexer.Token first, long low) throws IOException {
            PdfLexer.Token last = lexer.next();
            long high = PdfCMap.code(last);
            int width = first.data.length;
            if (width != last.data.length || high < low) {
                throw PdfLexer.error("Invalid PDF ToUnicode source code range", first.offset);
            }
            if (high - low >= MAX_MAPPINGS - entries) {
                throw PdfLexer.limit("PDF ToUnicode range exceeds its mapping budget", first.offset);
            }
            PdfLexer.Token target = lexer.next();
            if (target.type == PdfLexer.Type.ARRAY_OPEN) {
                // 명시 배열은 원본 범위의 코드 수와 정확히 같은 길이여야 한다.
                for (long code = low; code <= high; code++) {
                    record(code, width, destination(lexer.next()), first.offset);
                }
                if (lexer.next().type != PdfLexer.Type.ARRAY_CLOSE) {
                    throw PdfLexer.error("Invalid PDF ToUnicode destination array size", first.offset);
                }
            } else {
                byte[] value = destination(target);
                // 연속 문자열은 UTF-16BE 바이트를 부호 없는 큰 수처럼 증가시킨다.
                for (long code = low; code <= high; code++) {
                    PdfInput.checkInterrupted();
                    record(code, width, value, first.offset);
                    if (code < high) {
                        increment(value, first.offset);
                    }
                }
            }
        }

        /** Converts a complete UTF-16BE value and adds it to the local map. / 완전한 UTF-16BE 값을 변환해 지역 매핑에 추가한다.
         * @param code raw source code / 원시 원본 코드
         * @param width source byte count / 원본 바이트 수
         * @param value validated destination bytes / 검증한 대상 바이트
         * @param offset source diagnostic position / 원본 진단 위치
         * @throws PdfException on an invalid Unicode sequence or exceeded budget / 잘못된 유니코드 수열 또는 작업 한도 초과 시
         */
        private void record(long code, int width, byte[] value, long offset) throws PdfException {
            if (++entries > MAX_MAPPINGS) {
                throw PdfLexer.limit("PDF ToUnicode exceeds its mapping budget", offset);
            }
            if (content != null) {
                content.chargeFontBytes(48 + value.length, offset);
            }
            char[] chars = new char[value.length / 2];
            // UTF-16 코드 단위를 빅 엔디언 순서로 복원한다.
            for (int i = 0; i < chars.length; i++) {
                chars[i] = (char) (((value[2 * i] & 255) << 8) | (value[2 * i + 1] & 255));
            }
            // 보충 문자 쌍과 여러 코드 단위가 있는 매핑을 그대로 유지한다.
            for (int i = 0; i < chars.length; i++) {
                if (Character.isHighSurrogate(chars[i])) {
                    if (++i == chars.length || !Character.isLowSurrogate(chars[i])) {
                        throw PdfLexer.error("Invalid PDF ToUnicode surrogate pair", offset);
                    }
                } else if (Character.isLowSurrogate(chars[i])) {
                    throw PdfLexer.error("Invalid PDF ToUnicode surrogate pair", offset);
                }
            }
            mappings.put(Long.valueOf(((long) width << 32) | code), new String(chars));
        }
    }

    /** Gets a bounded, even-length UTF-16BE destination byte sequence. / 길이를 제한한 짝수 바이트 UTF-16BE 대상 수열을 얻는다.
     * @param token destination mapping token / 대상 매핑 토큰
     * @return destination bytes / 대상 바이트
     * @throws PdfException if the destination is not a valid byte string / 대상이 유효한 바이트 문자열이 아닐 때
     */
    private static byte[] destination(PdfLexer.Token token) throws PdfException {
        if (token.type != PdfLexer.Type.STRING || token.data.length > MAX_TARGET_BYTES
                || (token.data.length & 1) != 0) {
            throw PdfLexer.error("Invalid PDF ToUnicode UTF-16BE destination", token.offset);
        }
        return token.data;
    }

    /** Adds one to a fixed-size big-endian sequence with carry. / 고정 크기 빅 엔디언 수열을 자리 올림으로 하나 증가시킨다.
     * @param value current destination bytes / 현재 대상 바이트
     * @param offset diagnostic source position / 진단 원본 위치
     * @throws PdfException when the result would overflow the destination / 결과가 대상 범위를 넘을 때
     */
    private static void increment(byte[] value, long offset) throws PdfException {
        // 가장 낮은 바이트에서 시작해 0으로 돌아온 경우에만 상위 바이트로 올린다.
        for (int i = value.length - 1; i >= 0; i--) {
            if (++value[i] != 0) {
                return;
            }
        }
        throw PdfLexer.error("Overflowing PDF ToUnicode destination range", offset);
    }
}
