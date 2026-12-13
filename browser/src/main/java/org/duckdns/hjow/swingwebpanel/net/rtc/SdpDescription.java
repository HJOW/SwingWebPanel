package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** An SDP document parsed without opening a connection (RFC 8866 §5). / 연결을 열지 않고 해석한 SDP 문서(RFC 8866 §5). */
public final class SdpDescription {
    /** A syntax failure at a specific input line. / 입력의 지정 줄에서 발생한 구문 오류. */
    public static final class SyntaxException extends IllegalArgumentException {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;
        /** One-based source line number. / 1부터 세는 원본 줄 번호. */
        private final int lineNumber;

        /** Records the reason and its line. / 원인과 해당 줄을 보관한다.
         * @param lineNumber source line / 원본 줄
         * @param reason description of the error / 오류 설명 */
        private SyntaxException(int lineNumber, String reason) {
            super("SDP line " + lineNumber + ": " + reason);
            this.lineNumber = lineNumber;
        }

        /** Returns the one-based input line. / 1부터 세는 입력 줄을 반환한다.
         * @return source line / 원본 줄 */
        public int getLineNumber() {
            return lineNumber;
        }
    }

    /** One source field retained in input order. / 입력 순서를 유지한 원본 필드 하나. */
    private static final class Field {
        /** One-letter field type. / 한 글자 필드 종류. */
        private final char type;
        /** Content after the equals sign. / 등호 뒤 내용. */
        private final String value;

        /** Creates a field. / 필드를 만든다.
         * @param type field type / 필드 종류
         * @param value line value / 줄의 값 */
        Field(char type, String value) {
            this.type = type;
            this.value = value;
        }
    }

    /** The fields of the session, or one media section. / 세션 또는 미디어 섹션 하나의 필드. */
    public static class Section {
        /** Immutable fields in source order. / 원본 순서의 불변 필드 목록. */
        private final List<Field> fields;

        /** Captures a parsed section. / 해석한 섹션을 확보한다.
         * @param fields fields owned by the parser / 파서가 소유한 필드 목록 */
        private Section(List<Field> fields) {
            this.fields = Collections.unmodifiableList(fields);
        }

        /** Returns matching field values in source order. / 원본 순서로 일치하는 필드 값을 반환한다.
         * @param type field letter / 필드 문자
         * @return read-only list / 읽기 전용 목록 */
        public List<String> getFields(char type) {
            List<String> result = new ArrayList<String>();
            for (Field field : fields) { // 여러 번 나온 필드도 원래 순서로 모은다.
                if (field.type == type) {
                    result.add(field.value);
                }
            }
            return Collections.unmodifiableList(result);
        }

        /** Returns all occurrences of a case-sensitive attribute, using null for a property attribute. / 대소문자를 구분해 속성 값을 돌려준다. 값 없는 속성은 null이다.
         * @param name attribute name / 속성 이름
         * @return read-only list in source order / 원본 순서의 읽기 전용 목록 */
        public List<String> getAttributes(String name) {
            List<String> result = new ArrayList<String>();
            for (Field field : fields) { // 이름 다음의 첫 콜론만 구분자로 사용한다.
                if (field.type == 'a' && field.value.equals(name)) {
                    result.add(null);
                } else if (field.type == 'a' && field.value.startsWith(name + ":")) {
                    result.add(field.value.substring(name.length() + 1));
                }
            }
            return Collections.unmodifiableList(result);
        }
    }

    /** An SDP media section, including rejected sections with port zero. / 포트가 0인 거부 섹션을 포함하는 SDP 미디어 섹션. */
    public static final class Media extends Section {
        /** Source line of the media header. / 미디어 헤더의 원본 줄. */
        private final int sourceLine;
        /** Character offset of the media header. / 미디어 헤더의 문자 오프셋. */
        private final int sourceOffset;
        /** Media token, such as application or video. / application이나 video 같은 미디어 토큰. */
        private final String kind;
        /** Base port, or zero for a rejected section. / 기본 포트. 거부 섹션이면 0. */
        private final int port;
        /** Number of transport ports declared after a slash, defaulting to one. / 슬래시 뒤에 선언한 전송 포트 수. 기본값은 1. */
        private final int portCount;
        /** Transport protocol token. / 전송 프로토콜 토큰. */
        private final String protocol;
        /** Format tokens in source order. / 원본 순서의 형식 토큰. */
        private final List<String> formats;

        /** Parses the media line and takes ownership of the following fields. / 미디어 줄을 읽고 뒤따르는 필드 목록을 보관한다.
         * @param value media line content / 미디어 줄 내용
         * @param line line number / 줄 번호
         * @param offset original text offset / 원문 오프셋
         * @param fields this media section's remaining fields / 이 미디어 섹션의 나머지 필드 */
        private Media(String value, int line, int offset, List<Field> fields) {
            super(fields);
            sourceLine = line;
            sourceOffset = offset;
            String[] parts = words(value);
            if (parts.length < 4) {
                throw new SyntaxException(line, "media requires a type, port, protocol and format");
            }
            kind = parts[0];
            String endpoint = parts[1];
            int slash = endpoint.indexOf('/');
            port = portNumber(slash < 0 ? endpoint : endpoint.substring(0, slash), line);
            portCount = slash < 0 ? 1 : portNumber(endpoint.substring(slash + 1), line);
            if (portCount == 0) {
                throw new SyntaxException(line, "port count must be positive");
            }
            protocol = parts[2];
            List<String> values = new ArrayList<String>(parts.length - 3);
            for (int i = 3; i < parts.length; i++) { // 협상 형식의 선호 순서를 유지한다.
                values.add(parts[i]);
            }
            formats = Collections.unmodifiableList(values);
        }

        /** Returns the media kind. / 미디어 종류를 반환한다.
         * @return media token / 미디어 토큰 */
        public String getKind() {
            return kind;
        }

        /** Returns the base port. / 기본 포트를 반환한다.
         * @return port or zero / 포트 또는 0 */
        public int getPort() {
            return port;
        }

        /** Returns the declared port count. / 선언된 포트 수를 반환한다.
         * @return positive port count / 양의 포트 수 */
        public int getPortCount() {
            return portCount;
        }

        /** Returns the transport protocol. / 전송 프로토콜을 반환한다.
         * @return protocol token / 프로토콜 토큰 */
        public String getProtocol() {
            return protocol;
        }

        /** Returns the accepted format tokens in source order. / 원본 순서의 형식 토큰을 반환한다.
         * @return read-only list / 읽기 전용 목록 */
        public List<String> getFormats() {
            return formats;
        }
    }

    /** Original SDP text as supplied by the caller. / 호출자가 제공한 원래 SDP 텍스트. */
    private final String text;
    /** Session-level fields before the first media line. / 첫 미디어 줄 전의 세션 필드. */
    private final Section session;
    /** Media sections ordered as they appear in the SDP. / SDP에 나타난 순서의 미디어 섹션. */
    private final List<Media> media;

    /** Saves validated SDP fields and the original text. / 검증한 SDP 필드와 원래 텍스트를 보관한다.
     * @param text original SDP / 원래 SDP
     * @param session session fields / 세션 필드
     * @param media media sections / 미디어 섹션 */
    private SdpDescription(String text, List<Field> session, List<Media> media) {
        this.text = text;
        this.session = new Section(session);
        this.media = Collections.unmodifiableList(media);
    }

    /** Parses RFC 8866 fields with either CRLF or LF separators. / CRLF 또는 LF로 구분한 RFC 8866 필드를 분석한다.
     * @param text SDP description / SDP 설명
     * @return parsed description / 해석한 설명
     * @throws SyntaxException on malformed session or media structure / 잘못된 세션 또는 미디어 구조면 발생 */
    public static SdpDescription parse(String text) {
        if (text == null) {
            throw new SyntaxException(1, "missing description");
        }
        List<Field> session = new ArrayList<Field>();
        List<Media> media = new ArrayList<Media>();
        List<Field> fields = session;
        int line = 0;
        boolean timed = false;
        int start = 0;
        while (start < text.length()) { // 원본 줄 번호를 유지하면서 세션과 미디어 필드를 나눈다.
            line++;
            int newline = text.indexOf('\n', start);
            int end = newline < 0 ? text.length() : newline;
            if (newline >= 0 && end > start && text.charAt(end - 1) == '\r') {
                end--;
            }
            int offset = start;
            String current = text.substring(start, end);
            start = newline < 0 ? text.length() : newline + 1;
            if (current.length() < 2 || current.charAt(1) != '=' || current.indexOf('\r') >= 0 || current.indexOf('\0') >= 0) {
                throw new SyntaxException(line, "invalid field line");
            }
            char type = current.charAt(0);
            String value = current.substring(2);
            if (line <= 3) {
                parsePreamble(type, value, line);
            } else if (type == 'm') {
                if (!timed) {
                    throw new SyntaxException(line, "missing session time before the media section");
                }
                fields = new ArrayList<Field>();
                media.add(new Media(value, line, offset, fields));
                continue;
            } else if (fields == session && type == 't') {
                String[] time = words(value);
                if (time.length != 2 || !decimal(time[0]) || !decimal(time[1])) {
                    throw new SyntaxException(line, "invalid session time");
                }
                timed = true;
            } else if ((fields == session ? "iuepcbrzka" : "icbka").indexOf(type) < 0) {
                throw new SyntaxException(line, "field is not allowed in this section");
            } else if (type == 'a') {
                validateAttribute(value, line);
            } else if (type == 'r' && !timed) {
                throw new SyntaxException(line, "a repeat time requires a session time");
            } else if (type == 'c' && words(value).length != 3) {
                throw new SyntaxException(line, "invalid connection information");
            }
            fields.add(new Field(type, value));
        }
        if (!timed) {
            throw new SyntaxException(line + 1, "missing session time");
        }
        SdpDescription description = new SdpDescription(text, session, media);
        // 세션 공통 연결 정보가 없으면 미디어 섹션별 연결 정보가 필요하다.
        if (description.session.getFields('c').isEmpty()) {
            for (Media section : media) {
                if (section.getFields('c').isEmpty()) {
                    throw new SyntaxException(section.sourceLine, "missing connection in the session and media section");
                }
            }
        }
        return description;
    }

    /** Returns the input SDP as supplied. / 제공받은 SDP 원문을 반환한다.
     * @return original text / 원문 */
    public String getText() {
        return text;
    }

    /** Appends one validated ICE attribute to the selected media sections. / 검증한 ICE 속성 하나를 선택 미디어 섹션에 추가한다.
     * @param selected one selection flag per media section / 미디어 섹션별 선택 플래그
     * @param attribute candidate or completion attribute / 후보 또는 완료 속성
     * @return description with the original text and inserted attributes / 원문을 유지하며 속성을 삽입한 설명 */
    SdpDescription withMediaAttribute(boolean[] selected, String attribute) {
        StringBuilder updated = new StringBuilder(text.length());
        String newline = text.indexOf("\r\n") >= 0 ? "\r\n" : "\n";
        int from = 0;
        for (int i = 0; i < media.size(); i++) { // 해당 섹션의 끝에만 속성을 삽입해 나머지 원문을 보존한다.
            if (selected[i]) {
                int end = i + 1 == media.size() ? text.length() : media.get(i + 1).sourceOffset;
                updated.append(text, from, end);
                if (text.charAt(end - 1) != '\n') {
                    updated.append(newline);
                }
                updated.append("a=").append(attribute).append(newline);
                from = end;
            }
        }
        return from == 0 ? this : parse(updated.append(text, from, text.length()).toString());
    }

    /** Returns the session-level section. / 세션 수준의 섹션을 반환한다.
     * @return session fields / 세션 필드 */
    public Section getSession() {
        return session;
    }

    /** Returns all media sections in the SDP. / SDP의 모든 미디어 섹션을 반환한다.
     * @return read-only media list / 읽기 전용 미디어 목록 */
    public List<Media> getMedia() {
        return media;
    }

    /** Validates the required version, origin and name lines. / 필수 버전·원점·이름 줄을 검증한다.
     * @param type field letter / 필드 문자
     * @param value field content / 필드 내용
     * @param line one-based line number / 1부터 세는 줄 번호 */
    private static void parsePreamble(char type, String value, int line) {
        if ("vos".charAt(line - 1) != type || (type == 'v' && !"0".equals(value)) || value.length() == 0) {
            throw new SyntaxException(line, "invalid version, origin or session name");
        }
        if (type == 'o') {
            String[] origin = words(value);
            if (origin.length != 6 || !decimal(origin[1]) || !decimal(origin[2])) {
                throw new SyntaxException(line, "invalid session origin");
            }
        }
    }

    /** Checks the name portion of an SDP attribute token. / SDP 속성 토큰에서 이름 부분을 확인한다.
     * @param value attribute field content / 속성 필드 내용
     * @param line one-based line number / 1부터 세는 줄 번호 */
    private static void validateAttribute(String value, int line) {
        int colon = value.indexOf(':');
        String name = colon < 0 ? value : value.substring(0, colon);
        if (!name.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+")) {
            throw new SyntaxException(line, "invalid attribute name");
        }
    }

    /** Splits a field into space-separated components. / 필드를 공백으로 구분한 요소로 나눈다.
     * @param value field content / 필드 내용
     * @return components / 요소 */
    private static String[] words(String value) {
        return value.trim().split("[ \t]+");
    }

    /** Checks for an unsigned decimal string with no fixed integer width. / 정수 너비를 제한하지 않고 부호 없는 십진 문자열인지 확인한다.
     * @param value number text / 숫자 문자열
     * @return true if every character is a decimal digit / 모든 문자가 십진 숫자이면 true */
    private static boolean decimal(String value) {
        return value.matches("[0-9]+");
    }

    /** Reads a decimal port or port count within the transport's range. / 전송 범위 안의 십진 포트 또는 포트 수를 읽는다.
     * @param value number text / 숫자 문자열
     * @param line one-based source line / 1부터 세는 원본 줄 번호
     * @return parsed number / 해석한 수 */
    private static int portNumber(String value, int line) {
        if (!decimal(value)) {
            throw new SyntaxException(line, "invalid media port");
        }
        int result = 0;
        for (int i = 0; i < value.length(); i++) { // 매 자리마다 범위를 확인해 큰 값의 오버플로를 피한다.
            result = result * 10 + value.charAt(i) - '0';
            if (result > 65535) {
                throw new SyntaxException(line, "media port exceeds 65535");
            }
        }
        return result;
    }
}
