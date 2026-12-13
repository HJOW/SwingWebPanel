package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Decodes variable-width Type 0 character codes into CIDs. / 가변 너비 Type 0 문자 코드를 CID로 디코딩한다. */
final class PdfCMap {
    /** Maximum decoded bytes for a single CMap program. / CMap 프로그램 하나의 최대 디코딩 바이트. */
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    /** Maximum length of a CMap inheritance chain. / CMap 상속 체인의 최대 길이. */
    private static final int MAX_DEPTH = 16;
    /** Maximum number of disjoint code boxes in one effective codespace. / 유효 코드 공간 하나에서 겹치지 않는 코드 직사각형의 최대 개수. */
    private static final int MAX_SPACES = 256;
    /** Maximum number of decoded predefined CMaps retained by the JVM. / JVM이 보관하는 디코딩 사전 정의 CMap 최대 개수. */
    private static final int MAX_CACHED_MAPS = 12;
    /** Resource namespace for licensed Adobe character code mappings. / 사용 허가가 있는 Adobe 문자 코드 매핑의 리소스 이름 범위. */
    private static final String CMAP_PATH = "cmap/adobe/";
    /** Unicode decoder for predefined UTF-8 code spaces. / 사전 정의 UTF-8 코드 공간의 유니코드 디코더. */
    private static final Charset UTF8 = Charset.forName("UTF-8");
    /** Access-ordered cache guarded by the named map loader's lock. / 이름 매핑 해석기 잠금으로 보호하는 접근 순서 캐시. */
    private static final Map<String, PdfCMap> CACHED = new LinkedHashMap<String, PdfCMap>(16, .75f, true);
    /** Name declared by this CMap, if known. / 알 수 있으면 이 CMap에서 선언한 이름. */
    private final String name;
    /** Declared and inherited codespace boxes. / 선언하거나 상속한 코드 공간 직사각형. */
    private final PdfCMapRanges.Box[] spaces;
    /** Shortest code length, used for invalid input sequences. / 잘못된 입력 수열에 사용하는 최단 코드 길이. */
    private final int shortest;
    /** Primary CID mappings defined in this CMap. / 이 CMap에서 정의한 기본 CID 매핑. */
    private final PdfCMapRanges normal;
    /** Substitution CID mappings defined in this CMap. / 이 CMap에서 정의한 대체 CID 매핑. */
    private final PdfCMapRanges undefined;
    /** Optional base providing mappings not defined locally. / 지역에 정의하지 않은 매핑을 제공하는 선택 기반. */
    private final PdfCMap base;
    /** Whether glyphs advance vertically. / 글리프가 세로로 전진하는지 여부. */
    final boolean vertical;

    /** Binds a parsed program to its base CMap and resolved writing mode. / 해석한 프로그램을 기반 CMap과 결정한 쓰기 모드에 연결한다.
     * @param data parsed local definitions / 해석한 지역 정의
     * @param base inherited map if present / 있으면 상속 매핑
     * @param mode declared writing mode or -1 if absent / 선언한 쓰기 모드, 없으면 -1
     * @param offset source position for verification / 검증에 사용할 원본 위치
     * @throws PdfException if the effective codespace is invalid / 유효 코드 공간이 잘못되었을 때
     */
    private PdfCMap(Definition data, PdfCMap base, int mode, long offset) throws PdfException {
        name = data.name;
        normal = data.normal;
        undefined = data.undefined;
        this.base = base;
        vertical = mode < 0 ? base != null && base.vertical : mode == 1;
        List<PdfCMapRanges.Box> combined = new ArrayList<PdfCMapRanges.Box>();
        if (base != null) {
            // 기반 CMap의 코드 공간을 자식의 새 코드 구간과 합친다.
            for (PdfCMapRanges.Box box : base.spaces) {
                combined.add(box);
            }
        }
        // 정확히 같은 상속 범위는 공유하되 서로 다른 겹침은 허용하지 않는다.
        for (PdfCMapRanges.Box box : data.spaces) {
            boolean duplicate = false;
            // 동일 길이 겹침과 다른 길이의 공통 접두부를 모두 검사한다.
            for (PdfCMapRanges.Box prior : combined) {
                if (box.length == prior.length && box.low == prior.low && box.high == prior.high) {
                    duplicate = true;
                } else if (box.overlaps(prior)) {
                    throw PdfLexer.error("Overlapping PDF CMap codespace ranges", offset);
                }
            }
            if (!duplicate) {
                combined.add(box);
            }
        }
        if (combined.isEmpty() || combined.size() > MAX_SPACES) {
            throw PdfLexer.error("Invalid PDF CMap codespace size", offset);
        }
        spaces = combined.toArray(new PdfCMapRanges.Box[combined.size()]);
        int min = 4;
        // 유효한 선행 바이트가 없을 때 사용할 최단 너비를 구한다.
        for (PdfCMapRanges.Box box : spaces) {
            min = Math.min(min, box.length);
        }
        shortest = min;
    }

    /** Loads an embedded or named encoding map. / 내장 또는 이름이 있는 인코딩 매핑을 읽는다.
     * @param file open PDF / 열린 PDF
     * @param value CMap stream reference or predefined name / CMap 스트림 참조 또는 사전 정의 이름
     * @param content optional shared page font budget / 선택 공유 쪽 글꼴 한도
     * @param offset source position of the font / 글꼴의 원본 위치
     * @return ready encoding map / 준비한 인코딩 매핑
     * @throws IOException on invalid or unavailable CMap data / CMap 자료가 잘못되었거나 없을 때
     */
    static PdfCMap read(PdfFile file, PdfObject value, PdfContent content, long offset) throws IOException {
        return read(file, value, content, offset, new HashSet<Integer>());
    }

    /** Resolves and checks one node in a chain of inherited CMaps. / 상속 CMap 체인의 노드 하나를 해석하고 확인한다.
     * @param file open PDF / 열린 PDF
     * @param value CMap stream reference or predefined name / CMap 스트림 참조 또는 사전 정의 이름
     * @param content optional shared page font budget / 선택 공유 쪽 글꼴 한도
     * @param offset source position of the caller / 호출자의 원본 위치
     * @param active stream numbers on the current chain / 현재 체인의 스트림 번호
     * @return ready encoding map / 준비한 인코딩 매핑
     * @throws IOException on invalid, cyclic or unavailable CMap data / CMap 자료가 잘못되거나 순환하거나 없을 때
     */
    private static PdfCMap read(PdfFile file, PdfObject value, PdfContent content, long offset, Set<Integer> active) throws IOException {
        if (value != null && value.type == PdfObject.Type.NAME) {
            return named(value.name(), offset);
        }
        if (value == null || value.type != PdfObject.Type.REFERENCE) {
            throw PdfLexer.error("Expected PDF encoding CMap name or stream", offset);
        }
        Integer number = Integer.valueOf(value.reference().number);
        if (active.size() >= MAX_DEPTH) {
            throw PdfLexer.limit("PDF UseCMap exceeds its depth limit", offset);
        }
        if (!active.add(number)) {
            throw PdfLexer.error("Cyclic PDF UseCMap reference", offset);
        }
        try {
            PdfFile.Indirect object = file.object(value.reference());
            if (object != null && object.streamOffset < 0 && (object.value.type == PdfObject.Type.NAME
                    || object.value.type == PdfObject.Type.REFERENCE)) {
                return read(file, object.value, content, offset, active);
            }
            if (object == null || object.streamOffset < 0) {
                throw PdfLexer.error("Expected an embedded PDF CMap stream", offset);
            }
            Map<String, PdfObject> dictionary = PdfCatalog.dictionary(object.value, "CMap");
            byte[] bytes = file.decodedStream(object, MAX_BYTES);
            if (content != null) {
                content.chargeFontBytes(bytes.length, object.streamOffset);
            }
            Definition data = parse(bytes, content);
            PdfObject declaredName = file.resolve(dictionary.get("CMapName"));
            if (!PdfCatalog.missing(declaredName)) {
                data.name = matchingName(data.name, declaredName, object.streamOffset);
            }
            PdfObject parent = dictionary.get("UseCMap");
            PdfCMap base = null;
            // 스트림 사전의 기반 CMap을 우선하며 프로그램 이름과 모순되는 참조는 거부한다.
            if (!PdfCatalog.missing(parent)) {
                base = read(file, parent, content, object.streamOffset, active);
                if (data.parent != null && !data.parent.equals(base.name)) {
                    throw PdfLexer.error("PDF stream and program disagree on UseCMap", object.streamOffset);
                }
            } else if (data.parent != null) {
                base = named(data.parent, object.streamOffset);
            }
            PdfObject declaredMode = file.resolve(dictionary.get("WMode"));
            int mode = data.mode;
            if (!PdfCatalog.missing(declaredMode)) {
                if (declaredMode.type != PdfObject.Type.INTEGER || declaredMode.integerValue() < 0 || declaredMode.integerValue() > 1
                        || mode >= 0 && mode != declaredMode.integerValue()) {
                    throw PdfLexer.error("Invalid or conflicting PDF CMap WMode", object.streamOffset);
                }
                mode = (int) declaredMode.integerValue();
            }
            return new PdfCMap(data, base, mode, object.streamOffset);
        } finally {
            active.remove(number);
        }
    }

    /** Verifies an explicitly declared name and the decoded program name. / 명시 선언 이름과 디코딩 프로그램 이름을 검증한다.
     * @param name program name if present / 프로그램 이름, 있는 경우
     * @param declared stream dictionary value / 스트림 사전 값
     * @param offset source position / 원본 위치
     * @return agreed name / 일치한 이름
     * @throws PdfException if the two names conflict or are invalid / 두 이름이 다르거나 잘못되었을 때
     */
    private static String matchingName(String name, PdfObject declared, long offset) throws PdfException {
        if (declared.type != PdfObject.Type.NAME || name != null && !name.equals(declared.name())) {
            throw PdfLexer.error("Invalid or conflicting PDF CMapName", offset);
        }
        return declared.name();
    }

    /** Returns a named predefined CMap. / 이름이 있는 사전 정의 CMap을 반환한다.
     * @param name name of the encoding resource / 인코딩 리소스의 이름
     * @param offset source position / 원본 위치
     * @return predefined encoding / 사전 정의 인코딩
     * @throws IOException when the named map is unavailable or invalid / 이름으로 지정한 매핑을 사용할 수 없거나 잘못되었을 때
     */
    private static synchronized PdfCMap named(String name, long offset) throws IOException {
        return named(name, offset, new HashSet<String>());
    }

    /** Resolves one predefined map and its named base resource. / 사전 정의 매핑 하나와 이름으로 지정한 기반 리소스를 해석한다.
     * @param name predefined CMap name / 사전 정의 CMap 이름
     * @param offset calling source position / 호출 원본 위치
     * @param active names on the current resolution chain / 현재 해석 체인에 있는 이름
     * @return decoded and validated mapping / 디코딩하고 검증한 매핑
     * @throws IOException on missing, unreadable or cyclic resources / 리소스 누락·읽기 실패·순환 시
     */
    private static PdfCMap named(String name, long offset, Set<String> active) throws IOException {
        PdfCMap cached = CACHED.get(name);
        if (cached != null) {
            return cached;
        }
        // CMap 이름에서 경로 구분자와 확장자를 배제하고 패키지 안의 자료만 연다.
        if (name.length() > 127 || !name.matches("[A-Za-z0-9_-]+")) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported predefined PDF CMap /" + name);
        }
        if (active.size() >= MAX_DEPTH) {
            throw PdfLexer.limit("PDF predefined UseCMap exceeds its depth limit", offset);
        }
        if (!active.add(name)) {
            throw PdfLexer.error("Cyclic PDF predefined UseCMap reference", offset);
        }
        try {
            PdfCMap decoded;
            if ("Identity-H".equals(name) || "Identity-V".equals(name)) {
                decoded = identity(name, offset);
            } else {
                Definition data = parse(resource(name, offset), null);
                if (!name.equals(data.name)) {
                    throw PdfLexer.error("Unexpected predefined PDF CMap name", offset);
                }
                PdfCMap parent = data.parent == null ? null : named(data.parent, offset, active);
                decoded = new PdfCMap(data, parent, data.mode, offset);
            }
            if (CACHED.size() == MAX_CACHED_MAPS) {
                CACHED.remove(CACHED.keySet().iterator().next());
            }
            CACHED.put(name, decoded);
            return decoded;
        } finally {
            active.remove(name);
        }
    }

    /** Creates the identity mapping without a separate data file. / 별도의 자료 파일 없이 항등 매핑을 만든다.
     * @param name Identity-H or Identity-V / Identity-H 또는 Identity-V
     * @param offset operator source position / 연산자 원본 위치
     * @return two-byte identity CMap / 두 바이트 항등 CMap
     * @throws PdfException if the built-in definition cannot be validated / 내장 정의 검증 실패 시
     */
    private static PdfCMap identity(String name, long offset) throws PdfException {
        Definition data = new Definition(null);
        data.name = name;
        PdfCMapRanges.Box space = new PdfCMapRanges.Box(2, 0, 65535, offset);
        data.spaces.add(space);
        data.normal.put(space, 0, 1, offset);
        return new PdfCMap(data, null, "Identity-V".equals(name) ? 1 : 0, offset);
    }

    /** Reads one bundled, bounded Adobe CMap resource. / 동봉한 Adobe CMap 리소스 하나를 한도까지 읽는다.
     * @param name validated resource name / 검증한 리소스 이름
     * @param offset calling operator position / 호출 연산자 위치
     * @return original encoded resource bytes / 원래 부호화한 리소스 바이트
     * @throws IOException when the map is absent, oversized or unreadable / 매핑이 없거나 너무 크거나 읽을 수 없을 때
     */
    private static byte[] resource(String name, long offset) throws IOException {
        InputStream input = PdfCMap.class.getResourceAsStream(CMAP_PATH + name);
        if (input == null) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported predefined PDF CMap /" + name);
        }
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            // JAR 리소스의 원본 바이트를 취소 검사와 크기 제한을 적용해 읽는다.
            while ((count = input.read(buffer)) != -1) {
                PdfInput.checkInterrupted();
                if (count > MAX_BYTES - output.size()) {
                    throw PdfLexer.limit("PDF predefined CMap exceeds its byte budget", offset);
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }

    /** Immutable result of inspecting the next code in a text string. / 텍스트 문자열의 다음 코드를 읽은 불변 결과. */
    static final class Code {
        /** Unsigned packed code bytes, most significant first. / 상위 바이트가 앞에 오는 부호 없는 코드 바이트. */
        final long value;
        /** Number of bytes consumed from the original string. / 원래 문자열에서 소비한 바이트 수. */
        final int length;
        /** Whether the code completely matches an effective codespace. / 코드가 유효 코드 공간과 완전히 일치하는지 여부. */
        final boolean valid;

        /** Describes a complete match or bounded invalid sequence. / 완전 일치 또는 길이를 제한한 잘못된 수열을 기술한다.
         * @param value packed code / 묶은 코드
         * @param length bytes consumed / 소비한 바이트 수
         * @param valid whether the bytes match the codespace / 바이트가 코드 공간과 일치하는지 여부
         */
        Code(long value, int length, boolean valid) {
            this.value = value;
            this.length = length;
            this.valid = valid;
        }
    }

    /** Extracts one valid code or consumes the best partial match for an invalid code. / 유효 코드 하나를 읽거나 잘못된 코드에 가장 가까운 부분 일치 길이를 소비한다.
     * @param text original encoded text / 원래 부호화한 텍스트
     * @param begin occupied byte position before the end of the string / 문자열 끝 전의 유효한 바이트 위치
     * @return unsigned input code and consumed byte count / 부호 없는 입력 코드와 소비 바이트 수
     */
    Code next(byte[] text, int begin) {
        int best = shortest;
        int max = Math.min(4, text.length - begin);
        long code = 0;
        // 짧은 길이부터 검사하며 마지막으로 찾은 접두부에서 가장 짧은 전체 길이를 기억한다.
        for (int length = 1; length <= max; length++) {
            code = (code << 8) | (text[begin + length - 1] & 255);
            int matched = 5;
            // 각 바이트가 같은 위치의 하한과 상한 사이인지 확인한다.
            for (PdfCMapRanges.Box range : spaces) {
                if (range.matches(code, length)) {
                    matched = Math.min(matched, range.length);
                }
            }
            if (matched == length) {
                return new Code(code, length, true);
            }
            if (matched == 5) {
                break;
            }
            best = matched;
        }
        int used = Math.min(best, max);
        long invalid = 0;
        // 일부만 일치한 경우에도 선택한 코드 공간 길이만큼 원본 바이트를 이동한다.
        for (int i = 0; i < used; i++) {
            invalid = (invalid << 8) | (text[begin + i] & 255);
        }
        return new Code(invalid, used, false);
    }

    /** Matches the code's primary CID, checking child definitions first. / 자식 정의를 먼저 검사해 코드의 기본 CID를 찾는다.
     * @param code extracted input code / 읽은 입력 코드
     * @return CID or -1 when the code lacks a primary mapping / CID, 기본 매핑이 없으면 -1
     */
    int cid(Code code) {
        if (!code.valid) {
            return -1;
        }
        int id = normal.lookup(code.value, code.length);
        return id < 0 && base != null ? base.cid(code) : id;
    }

    /** Resolves a substitution CID, using the default zero when no override exists. / 대체 CID를 찾고, 덮어쓰기가 없으면 기본값 0을 사용한다.
     * @param code extracted input code / 읽은 입력 코드
     * @return replacement CID / 대체 CID
     */
    int notdef(Code code) {
        if (!code.valid) {
            return 0;
        }
        int id = undefined.lookup(code.value, code.length);
        return id >= 0 ? id : base == null ? 0 : base.notdef(code);
    }

    /** Recovers the source text when the predefined CMap already encodes Unicode. / 사전 정의 CMap이 이미 유니코드를 부호화하면 원본 텍스트를 복원한다.
     * @param code original encoded code / 처음 부호화한 코드
     * @return Unicode scalar text or null for an unrelated encoding / 유니코드 스칼라 텍스트 또는 다른 인코딩이면 null
     */
    String sourceUnicode(Code code) {
        if (!code.valid) {
            return null;
        }
        if (name != null && name.startsWith("Uni")) {
            if (name.indexOf("-UTF16-") >= 0 || name.indexOf("-UCS2-") >= 0) {
                if (code.length == 2 && (code.value < 0xD800 || code.value > 0xDFFF)) {
                    return String.valueOf((char) code.value);
                }
                if (code.length == 4 && name.indexOf("-UTF16-") >= 0) {
                    char high = (char) (code.value >>> 16);
                    char low = (char) code.value;
                    if (Character.isSurrogatePair(high, low)) {
                        return new String(new char[] { high, low });
                    }
                }
                return null;
            }
            if (name.indexOf("-UTF32-") >= 0) {
                if (code.length == 4 && code.value <= 0x10FFFF && (code.value < 0xD800 || code.value > 0xDFFF)) {
                    return new String(Character.toChars((int) code.value));
                }
                return null;
            }
            if (name.indexOf("-UTF8-") >= 0) {
                byte[] bytes = new byte[code.length];
                // 원시 코드의 바이트를 처음 UTF-8 순서로 복원한다.
                for (int i = 0; i < bytes.length; i++) {
                    bytes[i] = (byte) (code.value >>> (8 * (bytes.length - 1 - i)));
                }
                String text = new String(bytes, UTF8);
                return text.indexOf('\uFFFD') < 0 || code.value == 0xEFBFBDL ? text : null;
            }
        }
        return base == null ? null : base.sourceUnicode(code);
    }

    /** Stores local CMap declarations separately from stream metadata and inherited resources. / 지역 CMap 선언을 스트림 메타데이터 및 상속 리소스와 분리해 저장한다. */
    private static final class Definition {
        /** Local codespace boxes in declaration order. / 선언 순서의 지역 코드 공간 직사각형. */
        final List<PdfCMapRanges.Box> spaces = new ArrayList<PdfCMapRanges.Box>();
        /** Primary glyph CID mapping index. / 기본 글리프 CID 매핑 색인. */
        final PdfCMapRanges normal;
        /** Substitution glyph CID mapping index. / 대체 글리프 CID 매핑 색인. */
        final PdfCMapRanges undefined;
        /** Program's own CMapName, if offered. / 제공한 경우 프로그램 자체 CMapName. */
        String name;
        /** Name of the program's optional usecmap operand. / 프로그램의 선택 usecmap 피연산자 이름. */
        String parent;
        /** Writing mode or -1 until declared. / 쓰기 모드 또는 선언 전에는 -1. */
        int mode = -1;

        /** Starts local mapping indexes with an optional page allowance. / 선택 쪽 한도로 지역 매핑 색인을 시작한다.
         * @param content shared page font budget if present / 있으면 공유 쪽 글꼴 한도
         */
        Definition(PdfContent content) {
            normal = new PdfCMapRanges(content);
            undefined = new PdfCMapRanges(content);
        }
    }

    /** Reads the CMap declarations without executing PostScript. / PostScript를 실행하지 않고 CMap 선언을 읽는다.
     * @param bytes decoded program / 디코딩한 프로그램
     * @param content optional shared page font budget / 선택 공유 쪽 글꼴 한도
     * @return parsed CMap definition / 해석한 CMap 정의
     * @throws IOException on malformed or excessive data / 자료가 잘못되었거나 지나치게 많을 때
     */
    private static Definition parse(byte[] bytes, PdfContent content) throws IOException {
        PdfInput input = new PdfInput(bytes);
        try {
            PdfLexer lexer = new PdfLexer(input, 0, bytes.length);
            Definition data = new Definition(content);
            PdfLexer.Token previous = null;
            PdfLexer.Token key = null;
            boolean active = false;
            boolean finished = false;
            // PostScript 감싸기 구문을 실행하지 않고 CMap 본문 선언만 읽는다.
            for (PdfLexer.Token token = lexer.next(); token.type != PdfLexer.Type.END; token = lexer.next()) {
                if (word(token, "begincmap")) {
                    if (active || finished) {
                        throw PdfLexer.error("Repeated PDF begincmap", token.offset);
                    }
                    active = true;
                } else if (word(token, "endcmap")) {
                    if (!active) {
                        throw PdfLexer.error("Unexpected PDF endcmap", token.offset);
                    }
                    active = false;
                    finished = true;
                } else if (active && token.type == PdfLexer.Type.WORD) {
                    operator(data, lexer, key, previous, token);
                }
                key = previous;
                previous = token;
            }
            if (!finished) {
                throw PdfLexer.error("Missing PDF CMap program boundaries", lexer.position());
            }
            return data;
        } finally {
            input.close();
        }
    }

    /** Reads one interesting CMap keyword and the associated operands or section. / 필요한 CMap 키워드와 관련 피연산자 또는 구간을 읽는다.
     * @param data local declarations / 지역 선언
     * @param lexer lexer positioned after the keyword / 키워드 뒤에 위치한 어휘 해석기
     * @param key second most recent token, used for definitions / 정의에 쓰는 두 번째로 최근 토큰
     * @param previous most recent token, used as an operand / 피연산자로 쓰는 가장 최근 토큰
     * @param token the current word token / 현재 단어 토큰
     * @throws IOException for malformed or forbidden CMap constructs / 잘못되거나 금지된 CMap 구문 시
     */
    private static void operator(Definition data, PdfLexer lexer, PdfLexer.Token key, PdfLexer.Token previous, PdfLexer.Token token)
            throws IOException {
        String word = token.text;
        if ("begincodespacerange".equals(word)) {
            int count = unsigned(previous, 100, token.offset);
            // 문자열 쌍마다 같은 길이의 코드 공간을 하나 선언한다.
            for (int i = 0; i < count; i++) {
                if (data.spaces.size() == MAX_SPACES) {
                    throw PdfLexer.limit("PDF CMap exceeds its codespace budget", token.offset);
                }
                data.spaces.add(box(lexer, true));
            }
            end(lexer, "endcodespacerange");
        } else if ("begincidchar".equals(word) || "begincidrange".equals(word)
                || "beginnotdefchar".equals(word) || "beginnotdefrange".equals(word)) {
            boolean undefined = word.startsWith("beginnotdef");
            PdfCMapRanges ranges = undefined ? data.undefined : data.normal;
            boolean range = word.endsWith("range");
            int count = unsigned(previous, 100, token.offset);
            // 단일 코드와 범위를 같은 방식으로 검증하고 CID 자료를 등록한다.
            for (int i = 0; i < count; i++) {
                PdfCMapRanges.Box box = box(lexer, range);
                int cid = unsigned(lexer.next(), 65535, token.offset);
                ranges.put(box, cid, undefined ? 0 : 1, token.offset);
            }
            end(lexer, "end" + word.substring(5));
        } else if ("usecmap".equals(word)) {
            if (previous == null || previous.type != PdfLexer.Type.NAME || data.parent != null) {
                throw PdfLexer.error("Invalid PDF usecmap operand", token.offset);
            }
            data.parent = previous.text;
        } else if ("usefont".equals(word)) {
            unsigned(previous, 0, token.offset);
        } else if ("def".equals(word) && key != null && key.type == PdfLexer.Type.NAME) {
            if ("WMode".equals(key.text)) {
                data.mode = unsigned(previous, 1, token.offset);
            } else if ("CMapName".equals(key.text) && previous != null && previous.type == PdfLexer.Type.NAME) {
                data.name = previous.text;
            }
        } else if ("beginbfchar".equals(word) || "beginbfrange".equals(word) || "beginusematrix".equals(word)
                || "beginrearrangedfont".equals(word)) {
            throw PdfLexer.error("Disallowed PDF encoding CMap operator " + word, token.offset);
        }
    }

    /** Reads the bounds for one fixed-width character box. / 고정 너비 문자 직사각형 하나의 경계를 읽는다.
     * @param lexer lexer positioned before the first string / 첫 문자열 앞에 위치한 어휘 해석기
     * @param pair whether a second bound follows / 둘째 경계가 이어지는지 여부
     * @return validated unsigned character range / 검증한 부호 없는 문자 범위
     * @throws IOException on malformed or reversed bounds / 경계가 잘못되었거나 반대일 때
     */
    static PdfCMapRanges.Box box(PdfLexer lexer, boolean pair) throws IOException {
        PdfLexer.Token first = lexer.next();
        PdfLexer.Token last = pair ? lexer.next() : first;
        long low = code(first);
        long high = code(last);
        if (first.data.length != last.data.length) {
            throw PdfLexer.error("Mismatched PDF CMap code lengths", first.offset);
        }
        return new PdfCMapRanges.Box(first.data.length, low, high, first.offset);
    }

    /** Reads an unsigned 1–4 byte string as a packed character code. / 부호 없는 1~4바이트 문자열을 묶은 문자 코드로 읽는다.
     * @param token source code token / 원본 코드 토큰
     * @return packed bytes / 묶은 바이트
     * @throws PdfException if the token is not a valid code / 토큰이 유효 코드가 아닐 때
     */
    static long code(PdfLexer.Token token) throws PdfException {
        if (token.type != PdfLexer.Type.STRING || token.data.length < 1 || token.data.length > 4) {
            throw PdfLexer.error("PDF CMap codes must contain 1 to 4 bytes", token.offset);
        }
        long value = 0;
        // 바이트를 부호 없이 최상위부터 이어 붙인다.
        for (byte b : token.data) {
            value = (value << 8) | (b & 255);
        }
        return value;
    }

    /** Converts a nonnegative CMap integer within a specified bound. / 음이 아닌 CMap 정수를 지정 경계 안에서 변환한다.
     * @param token source operand / 원본 피연산자
     * @param max greatest allowed value / 허용하는 가장 큰 값
     * @param offset position of the corresponding operator / 대응 연산자 위치
     * @return validated integer / 검증한 정수
     * @throws PdfException on an invalid or excessive integer / 정수가 잘못되거나 범위를 넘을 때
     */
    static int unsigned(PdfLexer.Token token, int max, long offset) throws PdfException {
        if (token != null && token.type == PdfLexer.Type.INTEGER) {
            try {
                int value = Integer.parseInt(token.text);
                if (value >= 0 && value <= max) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
                // 피연산자 값이 정수 저장 한도를 넘어도 같은 형식 오류를 사용한다.
            }
        }
        throw PdfLexer.error("Out-of-range PDF CMap integer operand", offset);
    }

    /** Expects the closing token of a counted CMap section. / 개수가 정해진 CMap 구간의 닫는 토큰을 확인한다.
     * @param lexer lexer after the final entry / 마지막 항목 뒤의 어휘 해석기
     * @param name expected closing operator / 기대하는 닫는 연산자
     * @throws IOException if the section has a different terminator / 구간 끝이 다른 경우
     */
    static void end(PdfLexer lexer, String name) throws IOException {
        PdfLexer.Token token = lexer.next();
        if (!word(token, name)) {
            throw PdfLexer.error("Expected PDF CMap " + name, token.offset);
        }
    }

    /** Tests a case-sensitive keyword token. / 대소문자를 구분하는 키워드 토큰을 검사한다.
     * @param token token under test / 검사할 토큰
     * @param name expected operator spelling / 기대 연산자 표기
     * @return whether the keyword matches / 키워드 일치 여부
     */
    static boolean word(PdfLexer.Token token, String name) {
        return token.type == PdfLexer.Type.WORD && name.equals(token.text);
    }
}
