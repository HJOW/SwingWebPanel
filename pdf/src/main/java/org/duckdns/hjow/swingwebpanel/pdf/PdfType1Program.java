package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Extracts the data portions of an embedded Type 1 font without executing PostScript. / PostScript를 실행하지 않고 내장 Type 1 글꼴에서 데이터 부분을 읽는다. */
final class PdfType1Program {
    /** Maximum decoded size of one embedded Type 1 font. / 내장 Type 1 글꼴 하나의 디코딩 최대 크기. */
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    /** Maximum declared entries in either charstring dictionary. / 각 charstring 목록에 선언할 수 있는 항목의 최대 수. */
    private static final int MAX_PROGRAMS = 16384;
    /** Decodes PostScript token bytes without altering their length. / 길이를 바꾸지 않고 PostScript 토큰 바이트를 해석한다. */
    private static final Charset LATIN1 = Charset.forName("ISO-8859-1");

    /** Map from glyph name to decoded charstring. / 글리프 이름에서 디코딩한 charstring으로의 대응. */
    final Map<String, byte[]> glyphs;
    /** Decoded optional subroutines in original index order. / 원래 색인 순서로 디코딩한 선택 서브루틴. */
    final byte[][] subroutines;
    /** Character space to normalized PDF text space transform. / 문자 공간에서 정규화 PDF 텍스트 공간으로의 변환. */
    final AffineTransform matrix;
    /** Embedded code assignments, when declared. / 선언한 경우 내장 코드 할당. */
    final String[] encoding;
    /** Optional outline-only stroke width in character units, or zero for ordinary filled outlines. / 문자 단위 선택 외곽 획 폭 또는 일반 채우기 외곽선이면 0. */
    final float strokeWidth;

    /** Records parsed font data. / 해석한 글꼴 자료를 보관한다.
     * @param glyphs decoded glyph map / 디코딩한 글리프 표
     * @param subroutines decoded local routines / 디코딩한 지역 서브루틴
     * @param header cleartext font header values / 평문 글꼴 헤더 값
     */
    private PdfType1Program(Map<String, byte[]> glyphs, byte[][] subroutines, Header header) {
        this.glyphs = glyphs;
        this.subroutines = subroutines;
        this.matrix = header.matrix;
        this.encoding = header.encoding;
        this.strokeWidth = header.paintType == 2 ? header.strokeWidth : 0;
    }

    /** Reads a bounded Type 1 FontFile stream using its PDF segment sizes. / PDF 구간 크기를 적용해 제한한 Type 1 FontFile 스트림을 읽는다.
     * @param file owning PDF / 글꼴을 소유한 PDF
     * @param reference indirect font stream reference / 간접 글꼴 스트림 참조
     * @param content optional per-page font budget / 선택 쪽별 글꼴 한도
     * @param offset content operator position / 콘텐츠 연산자 위치
     * @return prepared Type 1 program / 준비한 Type 1 프로그램
     * @throws IOException on malformed or oversized font data / 글꼴 자료 오류 또는 크기 초과 시
     */
    static PdfType1Program read(PdfFile file, PdfObject reference, PdfContent content, long offset) throws IOException {
        PdfFile.Indirect stream = reference != null && reference.type == PdfObject.Type.REFERENCE ? file.object(reference.reference()) : null;
        if (stream == null || stream.streamOffset < 0) {
            throw PdfLexer.error("Expected PDF Type 1 FontFile stream", offset);
        }
        Map<String, PdfObject> entries = PdfCatalog.dictionary(stream.value, "Type 1 FontFile");
        byte[] data = file.decodedStream(stream, MAX_BYTES);
        if (content != null) {
            content.chargeFontBytes(data.length, offset);
        }
        int clear = length(file, entries, "Length1", stream.streamOffset);
        int encrypted = length(file, entries, "Length2", stream.streamOffset);
        int trailer = length(file, entries, "Length3", stream.streamOffset);
        if (clear == 0 || (long) clear + encrypted + trailer > data.length) {
            throw PdfLexer.error("Truncated PDF Type 1 FontFile segments", stream.streamOffset);
        }
        return parse(data, clear, encrypted, stream.streamOffset);
    }

    /** Validates a segment length from the PDF font dictionary. / PDF 글꼴 사전의 구간 길이를 검증한다.
     * @param file open PDF / 열린 PDF
     * @param entries font stream dictionary / 글꼴 스트림 사전
     * @param name length key / 길이 키
     * @param offset source stream position / 원본 스트림 위치
     * @return nonnegative segment size within the font budget / 글꼴 예산 안의 음이 아닌 구간 크기
     * @throws IOException on invalid metadata / 메타데이터 오류 시
     */
    private static int length(PdfFile file, Map<String, PdfObject> entries, String name, long offset) throws IOException {
        PdfObject value = file.resolve(entries.get(name));
        if (value == null || value.type != PdfObject.Type.INTEGER || value.integerValue() < 0 || value.integerValue() > MAX_BYTES) {
            throw PdfLexer.error("Invalid PDF Type 1 FontFile " + name, offset);
        }
        return (int) value.integerValue();
    }

    /** Opens the declared cleartext and eexec sections of a raw Type 1 program. / 원시 Type 1 프로그램의 선언 평문 및 eexec 구간을 연다.
     * @param data decoded PDF font stream / 디코딩한 PDF 글꼴 스트림
     * @param clear cleartext section length / 평문 구간 길이
     * @param encrypted encrypted section length / 암호 구간 길이
     * @param offset source stream position / 원본 스트림 위치
     * @return parsed Type 1 data / 해석한 Type 1 데이터
     * @throws IOException on invalid segment data / 구간 자료 오류 시
     */
    static PdfType1Program parse(byte[] data, int clear, int encrypted, long offset) throws IOException {
        if (clear < 1 || encrypted < 0 || data.length > MAX_BYTES || (long) clear + encrypted > data.length) {
            throw PdfLexer.error("Invalid PDF Type 1 segments", offset);
        }
        Scanner headerScanner = new Scanner(data, 0, clear, offset);
        Header header = new Header(headerScanner);
        Scanner privateScanner;
        if (encrypted > 0) {
            if (!header.eexec) {
                throw PdfLexer.error("Missing eexec in PDF Type 1 cleartext section", offset);
            }
            byte[] cipher = cipherBytes(data, clear, encrypted, offset);
            byte[] privateData = decrypt(cipher, 55665, 4, offset);
            privateScanner = new Scanner(privateData, 0, privateData.length, offset + clear);
        } else {
            if (header.eexec || header.privateStart < 0) {
                throw PdfLexer.error("Missing private PDF Type 1 section", offset);
            }
            privateScanner = new Scanner(data, header.privateStart, clear, offset);
        }
        return readPrivate(privateScanner, header);
    }

    /** Reads hexadecimal eexec bytes when the encrypted segment uses the ASCII form. / 암호 구간이 ASCII 형식이면 eexec 16진수 바이트를 읽는다.
     * @param data decoded font stream / 디코딩한 글꼴 스트림
     * @param start initial encrypted byte / 처음 암호 바이트
     * @param length encrypted section length / 암호 구간의 길이
     * @param offset source stream position / 원본 스트림 위치
     * @return cipher bytes / 암호 바이트
     * @throws PdfException on invalid hexadecimal data / 잘못된 16진수 자료 시
     */
    private static byte[] cipherBytes(byte[] data, int start, int length, long offset) throws PdfException {
        int end = start + length;
        int digits = 0;
        // eexec의 ASCII 형식은 첫 네 개의 공백 아닌 바이트가 16진수다.
        for (int i = start; i < end && digits < 4; i++) {
            int value = data[i] & 255;
            if (!Scanner.space(value)) {
                if (hex(value) < 0) {
                    return Arrays.copyOfRange(data, start, end);
                }
                digits++;
            }
        }
        if (digits < 4) {
            throw PdfLexer.error("Truncated PDF Type 1 eexec data", offset);
        }
        byte[] bytes = new byte[length / 2];
        int previous = -1;
        int used = 0;
        // 공백을 건너뛰면서 16진수 한 쌍을 암호 바이트로 묶는다.
        for (int i = start; i < end; i++) {
            int value = data[i] & 255;
            if (Scanner.space(value)) {
                continue;
            }
            int digit = hex(value);
            if (digit < 0) {
                throw PdfLexer.error("Invalid PDF Type 1 eexec hexadecimal byte", offset + i);
            }
            if (previous < 0) {
                previous = digit;
            } else {
                bytes[used++] = (byte) (previous * 16 + digit);
                previous = -1;
            }
        }
        if (previous >= 0) {
            throw PdfLexer.error("Odd PDF Type 1 eexec hexadecimal length", offset + end);
        }
        return Arrays.copyOf(bytes, used);
    }

    /** Converts one ASCII hexadecimal digit. / ASCII 16진수 숫자 하나를 변환한다.
     * @param value input byte value / 입력 바이트 값
     * @return hexadecimal digit or -1 / 16진수 숫자 또는 -1
     */
    private static int hex(int value) {
        if (value >= '0' && value <= '9') {
            return value - '0';
        }
        int lower = value | 32;
        return lower >= 'a' && lower <= 'f' ? lower - 'a' + 10 : -1;
    }

    /** Decrypts an Adobe eexec or charstring byte sequence and removes its random prefix. / Adobe eexec 또는 charstring 바이트열을 해독하고 임의 접두 바이트를 제거한다.
     * @param cipher encrypted bytes / 암호 바이트
     * @param seed initial encryption state / 초기 암호 상태
     * @param prefix discarded plaintext prefix size / 버리는 평문 접두 크기
     * @param offset source position for diagnostics / 진단에 사용할 원본 위치
     * @return plaintext with the prefix omitted / 접두 바이트를 뺀 평문
     * @throws PdfException when the declared prefix is truncated / 선언한 접두 바이트가 잘렸을 때
     */
    private static byte[] decrypt(byte[] cipher, int seed, int prefix, long offset) throws PdfException {
        if (cipher.length < prefix) {
            throw PdfLexer.error("Truncated PDF Type 1 encryption prefix", offset);
        }
        byte[] plain = new byte[cipher.length - prefix];
        int key = seed;
        // 접두 바이트는 결과에서 빼지만 다음 키를 계산할 때는 사용한다.
        for (int i = 0; i < cipher.length; i++) {
            int value = cipher[i] & 255;
            if (i >= prefix) {
                plain[i - prefix] = (byte) (value ^ (key >>> 8));
            }
            key = ((value + key) * 52845 + 22719) & 0xFFFF;
        }
        return plain;
    }

    /** Reads the private dictionary's lenIV, subroutines and named charstrings. / 비공개 사전의 lenIV·서브루틴·이름 있는 charstring을 읽는다.
     * @param input scanner over decrypted private data / 복호화한 비공개 자료를 읽는 스캐너
     * @param header decoded clear values / 디코딩한 평문 값
     * @return Type 1 program data / Type 1 프로그램 데이터
     * @throws IOException on invalid definitions or excessive data / 정의 오류 또는 자료 한도 초과 시
     */
    private static PdfType1Program readPrivate(Scanner input, Header header) throws IOException {
        int lenIV = 4;
        byte[][] subrs = new byte[0][];
        String value;
        boolean inSubrs = false;
        // 독립된 비공개 필드와 Subrs 항목만 읽고 CharStrings 위치에 도달하면 그 목록으로 넘어간다.
        while ((value = input.next()) != null) {
            PdfInput.checkInterrupted();
            if ("/lenIV".equals(value)) {
                lenIV = input.integer(-1, 255, "lenIV");
            } else if ("/Subrs".equals(value)) {
                subrs = new byte[input.integer(0, MAX_PROGRAMS, "Subrs count")][];
                inSubrs = true;
            } else if ("/CharStrings".equals(value)) {
                return new PdfType1Program(readGlyphs(input, lenIV), subrs, header);
            } else if (inSubrs && "dup".equals(value)) {
                int position = input.position;
                Integer index = Scanner.integer(input.next());
                Integer length = Scanner.integer(input.next());
                if (index == null || length == null) {
                    input.position = position;
                    continue;
                }
                int slot = index.intValue();
                if (slot < 0 || slot >= subrs.length || length.intValue() < 0 || subrs[slot] != null) {
                    throw input.error("Invalid PDF Type 1 subroutine entry");
                }
                subrs[slot] = charBytes(input, length.intValue(), lenIV);
            } else if ("{".equals(value)) {
                input.skipProcedure();
            }
        }
        throw input.error("Missing PDF Type 1 CharStrings dictionary");
    }

    /** Reads charstrings in dictionary order, excluding unrelated PostScript. / 관계없는 PostScript를 제외하여 사전 순서로 charstring을 읽는다.
     * @param input scanner at the CharStrings count / CharStrings 개수 위치의 스캐너
     * @param lenIV plaintext prefix size or -1 for unencrypted glyphs / 평문 접두 크기 또는 암호화하지 않은 글리프면 -1
     * @return decoded glyph map / 디코딩한 글리프 표
     * @throws IOException on bad glyph entries or cancellation / 글리프 항목 오류 또는 중단 시
     */
    private static Map<String, byte[]> readGlyphs(Scanner input, int lenIV) throws IOException {
        int count = input.integer(1, MAX_PROGRAMS, "CharStrings count");
        Map<String, byte[]> glyphs = new HashMap<String, byte[]>();
        String token;
        // 선언한 사전이 시작된 뒤 이름, 길이, 이진 본문을 반복해 해석한다.
        while ((token = input.next()) != null && !"end".equals(token)) {
            PdfInput.checkInterrupted();
            if (token.startsWith("/") && token.length() > 1) {
                if (glyphs.size() == count || glyphs.containsKey(token.substring(1))) {
                    throw input.error("Invalid PDF Type 1 glyph dictionary size or name");
                }
                int length = input.integer(0, MAX_BYTES, "charstring length");
                glyphs.put(token.substring(1), charBytes(input, length, lenIV));
            } else if ("{".equals(token)) {
                input.skipProcedure();
            }
        }
        if (token == null || glyphs.isEmpty()) {
            throw input.error("Unterminated or empty PDF Type 1 CharStrings dictionary");
        }
        return glyphs;
    }

    /** Reads one binary charstring body after the Type 1 data-introducing token. / Type 1 자료 시작 토큰 뒤의 이진 charstring 본문 하나를 읽는다.
     * @param input source private scanner / 원본 비공개 스캐너
     * @param length stored charstring length / 저장한 charstring 길이
     * @param lenIV number of discarded random bytes or -1 / 버릴 임의 바이트 수 또는 -1
     * @return decoded charstring / 디코딩한 charstring
     * @throws PdfException when a charstring is truncated or its introducer is invalid / charstring 잘림 또는 시작 토큰 오류 시
     */
    private static byte[] charBytes(Scanner input, int length, int lenIV) throws PdfException {
        String marker = input.next();
        if (!"RD".equals(marker) && !"-|".equals(marker)) {
            throw input.error("Missing PDF Type 1 charstring data token");
        }
        byte[] bytes = input.binary(length);
        return lenIV < 0 ? bytes : decrypt(bytes, 4330, lenIV, input.offset + input.position - length);
    }

    /** Contains recognized definitions in a clear font header. / 평문 글꼴 헤더에서 알려진 정의를 보관한다. */
    private static final class Header {
        /** Matrix from character coordinates to PDF text units. / 문자 좌표에서 PDF 텍스트 단위로의 행렬. */
        AffineTransform matrix = AffineTransform.getScaleInstance(.001, .001);
        /** Built-in encoding array, when present. / 제공한 경우 내장 인코딩 배열. */
        String[] encoding;
        /** Type 1 PaintType value. / Type 1의 채우기·획 모드 값. */
        int paintType;
        /** Width for an outline-only font. / 외곽선 전용 글꼴의 폭. */
        float strokeWidth = 1;
        /** Whether the clear portion contains an eexec invocation. / 평문 부분에 eexec 호출이 들어 있는지 여부. */
        boolean eexec;
        /** Position of an unencrypted private dictionary, when present. / 제공한 경우 암호화하지 않은 비공개 사전의 위치. */
        int privateStart = -1;

        /** Reads recognized cleartext definitions without running any procedures. / 프로시저를 실행하지 않고 알려진 평문 정의를 읽는다.
         * @param input clear font scanner / 평문 글꼴 스캐너
         * @throws IOException on invalid font data / 글꼴 자료 오류 시
         */
        Header(Scanner input) throws IOException {
            String value;
            // 글꼴 정의와 함께 나타난 임의 PostScript 프로시저는 본문을 읽지 않는다.
            while ((value = input.next()) != null) {
                if ("eexec".equals(value)) {
                    eexec = true;
                    return;
                }
                if ("/Private".equals(value)) {
                    privateStart = input.position;
                    return;
                }
                if ("/FontMatrix".equals(value)) {
                    matrix = input.matrix();
                } else if ("/Encoding".equals(value)) {
                    encoding = readEncoding(input);
                } else if ("/PaintType".equals(value)) {
                    paintType = input.integer(0, 2, "PaintType");
                    if (paintType == 1) {
                        throw input.error("Unsupported PDF Type 1 PaintType");
                    }
                } else if ("/StrokeWidth".equals(value)) {
                    double width = input.number("StrokeWidth");
                    if (width < 0 || width > 1000000) {
                        throw input.error("Invalid PDF Type 1 StrokeWidth");
                    }
                    strokeWidth = (float) width;
                } else if ("{".equals(value)) {
                    input.skipProcedure();
                }
            }
        }

        /** Reads StandardEncoding or a series of explicit dup/code/name/put assignments. / StandardEncoding 또는 명시 dup·코드·이름·put 할당을 읽는다.
         * @param input scanner at the encoding definition / 인코딩 정의 위치의 스캐너
         * @return built-in 256-code vector / 내장 256코드 벡터
         * @throws IOException on invalid code assignments / 코드 할당 오류 시
         */
        private static String[] readEncoding(Scanner input) throws IOException {
            String[] result = new String[256];
            String token;
            // 표준 부호를 복사하거나 생성 코드의 명시 이름이나 배열을 적용한다.
            while ((token = input.next()) != null) {
                if ("def".equals(token)) {
                    return result;
                }
                if ("StandardEncoding".equals(token)) {
                    result = PdfStandardFonts.face("Helvetica").encoding();
                } else if ("dup".equals(token)) {
                    int position = input.position;
                    Integer code = Scanner.integer(input.next());
                    String glyph = input.next();
                    if (code == null || glyph == null || !glyph.startsWith("/")) {
                        input.position = position;
                        continue;
                    }
                    if (code.intValue() < 0 || code.intValue() > 255 || !"put".equals(input.next())) {
                        throw input.error("Invalid PDF Type 1 Encoding assignment");
                    }
                    result[code.intValue()] = glyph.substring(1);
                } else if ("[".equals(token)) {
                    int code = 0;
                    // 리터럴 배열에는 코드 0부터 글리프 이름을 순서대로 둔다.
                    while ((token = input.next()) != null && !"]".equals(token)) {
                        if (code >= result.length || !token.startsWith("/")) {
                            throw input.error("Invalid PDF Type 1 Encoding array");
                        }
                        result[code++] = token.substring(1);
                    }
                } else if ("{".equals(token)) {
                    input.skipProcedure();
                }
            }
            throw input.error("Unterminated PDF Type 1 Encoding");
        }
    }

    /** Tokenizes just enough PostScript to read font data and skip unrelated declarations. / 글꼴 자료를 읽고 관계없는 선언을 건너뛸 정도의 PostScript 토큰을 해석한다. */
    private static final class Scanner {
        /** Font bytes in one clear or decrypted section. / 평문 또는 복호화한 한 구간의 글꼴 바이트. */
        private final byte[] data;
        /** End of the current readable section. / 현재 읽을 수 있는 구간의 끝. */
        private final int limit;
        /** Document offset for diagnostics. / 진단에 사용할 문서 오프셋. */
        private final long offset;
        /** Next unread position in the section. / 구간에서 다음으로 읽을 위치. */
        private int position;

        /** Creates a scanner confined to one font section. / 글꼴 구간 하나로 제한한 스캐너를 만든다.
         * @param data font data bytes / 글꼴 자료 바이트
         * @param start first readable byte / 처음 읽을 바이트
         * @param limit first unavailable byte / 처음 읽을 수 없는 바이트
         * @param offset diagnostic source position / 진단 원본 위치
         */
        Scanner(byte[] data, int start, int limit, long offset) {
            this.data = data;
            this.position = start;
            this.limit = limit;
            this.offset = offset;
        }

        /** Returns the next token, ignoring whitespace and PostScript comments. / 공백과 PostScript 주석을 건너뛰고 다음 토큰을 반환한다.
         * @return token or null at end of section / 토큰 또는 구간 끝이면 null
         * @throws PdfException on unterminated or oversized tokens / 끝나지 않거나 큰 토큰 시
         */
        String next() throws PdfException {
            // PostScript 공백과 줄 끝까지 이어지는 주석을 건너뛴다.
            while (position < limit) {
                int value = data[position] & 255;
                if (space(value)) {
                    position++;
                } else if (value == '%') {
                    // CR 또는 LF 전까지는 주석 내용이다.
                    while (position < limit && data[position] != '\n' && data[position] != '\r') {
                        position++;
                    }
                } else {
                    break;
                }
            }
            if (position == limit) {
                return null;
            }
            int start = position;
            int first = data[position++] & 255;
            if (first == '(') {
                skipString();
                return "()";
            }
            if (!delimiter(first) || first == '/') {
                // 리터럴 이름의 슬래시를 보존하며 다음 공백 또는 구분자에서 토큰을 끝낸다.
                while (position < limit && !space(data[position] & 255) && !delimiter(data[position] & 255)) {
                    if (position - start > 1024) {
                        throw error("Oversized PDF Type 1 token");
                    }
                    position++;
                }
            }
            return new String(data, start, position - start, LATIN1);
        }

        /** Skips one balanced PostScript string without executing it. / 균형 잡힌 PostScript 문자열 하나를 실행하지 않고 건너뛴다.
         * @throws PdfException on a truncated or overly nested string / 문자열 잘림 또는 중첩 한도 초과 시
         */
        private void skipString() throws PdfException {
            int depth = 1;
            // 역슬래시 이스케이프는 다음 괄호를 구분자로 해석하지 않게 한다.
            while (position < limit) {
                int value = data[position++] & 255;
                if (value == '\\' && position < limit) {
                    position++;
                } else if (value == '(' && ++depth > 64) {
                    throw error("PDF Type 1 string nesting limit");
                } else if (value == ')' && --depth == 0) {
                    return;
                }
            }
            throw error("Truncated PDF Type 1 string");
        }

        /** Skips the body of one unexecuted PostScript procedure. / 실행하지 않을 PostScript 프로시저 본문 하나를 건너뛴다.
         * @throws PdfException on invalid procedure nesting / 프로시저 중첩 오류 시
         */
        void skipProcedure() throws PdfException {
            int depth = 1;
            String token;
            // 중괄호 경계를 세어 프로시저의 외부로 이동한다.
            while ((token = next()) != null) {
                if ("{".equals(token) && ++depth > 64) {
                    throw error("PDF Type 1 procedure nesting limit");
                }
                if ("}".equals(token) && --depth == 0) {
                    return;
                }
            }
            throw error("Truncated PDF Type 1 procedure");
        }

        /** Reads a binary block without treating its content as tokens or whitespace. / 본문을 토큰이나 공백으로 해석하지 않고 이진 구간을 읽는다.
         * @param length number of binary bytes / 이진 바이트 수
         * @return copied binary bytes / 복사한 이진 바이트
         * @throws PdfException on missing delimiter or truncated data / 구분자 누락 또는 자료 잘림 시
         */
        byte[] binary(int length) throws PdfException {
            if (position >= limit || !space(data[position] & 255)) {
                throw error("Missing PDF Type 1 charstring delimiter");
            }
            // 데이터 토큰 직후 구분자 하나만 소비하고 CRLF는 줄바꿈 하나로 해석한다.
            if (data[position++] == '\r' && position < limit && data[position] == '\n') {
                position++;
            }
            if (length < 0 || length > 65536 || length > limit - position) {
                throw error("Truncated or oversized PDF Type 1 charstring");
            }
            int start = position;
            position += length;
            return Arrays.copyOfRange(data, start, position);
        }

        /** Reads an explicit bracketed affine matrix. / 대괄호로 지정한 명시 아핀 행렬을 읽는다.
         * @return parsed matrix / 해석한 행렬
         * @throws PdfException on invalid matrix syntax or values / 행렬 구문 또는 값 오류 시
         */
        AffineTransform matrix() throws PdfException {
            if (!"[".equals(next())) {
                throw error("Invalid PDF Type 1 FontMatrix");
            }
            double[] values = new double[6];
            // 행렬의 여섯 값을 부호 있는 유한 실수로 읽는다.
            for (int i = 0; i < values.length; i++) {
                values[i] = number("FontMatrix");
            }
            if (!"]".equals(next())) {
                throw error("Unterminated PDF Type 1 FontMatrix");
            }
            return new AffineTransform(values);
        }

        /** Reads a finite decimal number from the clear header. / 평문 헤더에서 유한 십진수를 읽는다.
         * @param field name used in diagnostics / 진단에 사용할 필드 이름
         * @return parsed real number / 해석한 실수
         * @throws PdfException on invalid numeric syntax / 수치 구문 오류 시
         */
        double number(String field) throws PdfException {
            String token = next();
            if (token != null) {
                try {
                    double value = Double.parseDouble(token);
                    if (Math.abs(value) <= 1000000) {
                        return value;
                    }
                } catch (NumberFormatException e) {
                    // 아래 공통 진단으로 잘못된 수치를 보고한다.
                }
            }
            throw error("Invalid PDF Type 1 " + field);
        }

        /** Reads a bounded integer token. / 범위를 제한한 정수 토큰을 읽는다.
         * @param minimum smallest accepted integer / 허용하는 최소 정수
         * @param maximum largest accepted integer / 허용하는 최대 정수
         * @param field name used in diagnostics / 진단에 사용할 필드 이름
         * @return parsed integer / 해석한 정수
         * @throws PdfException on invalid token or range / 토큰 또는 범위 오류 시
         */
        int integer(int minimum, int maximum, String field) throws PdfException {
            Integer value = integer(next());
            if (value == null || value.intValue() < minimum || value.intValue() > maximum) {
                throw error("Invalid PDF Type 1 " + field);
            }
            return value.intValue();
        }

        /** Parses a signed decimal token if representable. / 표현할 수 있으면 부호 있는 십진 토큰을 해석한다.
         * @param token scanned token or null / 스캔한 토큰 또는 null
         * @return integer value or null / 정수 값 또는 null
         */
        static Integer integer(String token) {
            try {
                return token == null ? null : Integer.valueOf(token);
            } catch (NumberFormatException e) {
                return null;
            }
        }

        /** Tests the PostScript whitespace set. / PostScript 공백 집합을 검사한다.
         * @param value unsigned current byte / 현재 부호 없는 바이트
         * @return true for PostScript whitespace / PostScript 공백이면 true
         */
        static boolean space(int value) {
            return value == 0 || value == 9 || value == 10 || value == 12 || value == 13 || value == 32;
        }

        /** Tests token-ending PostScript punctuation. / PostScript 토큰을 끝내는 문장 부호를 검사한다.
         * @param value unsigned current byte / 현재 부호 없는 바이트
         * @return whether the byte delimits a token / 바이트가 토큰 구분자인지 여부
         */
        private static boolean delimiter(int value) {
            return "()<>[]{}/%".indexOf(value) >= 0;
        }

        /** Associates a data error with the current scanner location. / 데이터 오류를 현재 스캐너 위치와 연결한다.
         * @param message format diagnostic / 형식 진단
         * @return PDF format exception / PDF 형식 예외
         */
        PdfException error(String message) {
            return PdfLexer.error(message, offset + position);
        }
    }
}
