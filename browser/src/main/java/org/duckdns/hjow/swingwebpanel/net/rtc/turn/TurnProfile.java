package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import org.duckdns.hjow.swingwebpanel.js.text.TextTransform;
import org.duckdns.hjow.swingwebpanel.js.text.UnicodeProperties;

/** Enforces the PRECIS OpaqueString rules used by STUN long-term authentication. / STUN 장기 인증에 쓰는 PRECIS OpaqueString 규칙을 적용한다. */
final class TurnProfile {
    /** Unicode blocks containing valid characters after exception and context checks. / 예외 및 문맥 검사 뒤 사용할 수 있는 유니코드 범주. */
    private static final int[][] FREEFORM = {
        UnicodeProperties.ranges("L"), UnicodeProperties.ranges("M"), UnicodeProperties.ranges("N"),
        UnicodeProperties.ranges("P"), UnicodeProperties.ranges("S"), UnicodeProperties.ranges("Zs")
    };
    /** All Unicode space separators mapped to ASCII space. / ASCII 공백으로 바꾸는 모든 유니코드 공백 구분자. */
    private static final int[] SPACES = FREEFORM[5];
    /** Code points that the PRECIS framework excludes. / PRECIS 프레임워크에서 제외하는 코드 포인트. */
    private static final int[][] EXCLUDED = {
        UnicodeProperties.ranges("Default_Ignorable_Code_Point"), UnicodeProperties.ranges("Noncharacter_Code_Point"),
        UnicodeProperties.ranges("Cn"), UnicodeProperties.ranges("Cc"), UnicodeProperties.ranges("Cs"), TurnUnicodeData.JAMO
    };
    /** Greek script category for the contextual numeral mark. / 문맥 숫자 부호에 사용하는 그리스 문자 범주. */
    private static final int[] GREEK = UnicodeProperties.ranges("sc=Grek");
    /** Hebrew script category for contextual punctuation. / 문맥 문장 부호에 사용하는 히브리 문자 범주. */
    private static final int[] HEBREW = UnicodeProperties.ranges("sc=Hebr");
    /** Scripts accepted in a value containing Katakana middle dot. / 가타카나 가운뎃점이 있는 값에서 허용하는 문자 범주. */
    private static final int[][] JAPANESE = {
        UnicodeProperties.ranges("sc=Hira"), UnicodeProperties.ranges("sc=Kana"), UnicodeProperties.ranges("sc=Hani")
    };
    /** Unicode canonical combining class Virama. / 유니코드 정준 결합 클래스 Virama. */
    private static final int VIRAMA = 9;
    /** Strict packet and key encoding for TURN strings. / TURN 문자열의 엄격한 패킷과 키 인코딩. */
    static final Charset UTF8 = Charset.forName("UTF-8");

    /** Utility class. / 유틸리티 클래스. */
    private TurnProfile() {
    }

    /** Validates the FreeformClass, maps spaces and applies NFC without altering case or width. / FreeformClass를 검증하고, 대소문자·글자 폭은 유지하며 공백 매핑과 NFC를 적용한다.
     * @param text configured credential or server realm / 설정 인증 정보 또는 서버 인증 영역
     * @param maxBytes bound on the encoded field / 인코딩한 필드의 크기 한도
     * @return prepared credential / 준비한 인증 정보 */
    static String prepare(String text, int maxBytes) {
        if (text == null || text.length() == 0 || text.length() > maxBytes * 4) {
            throw new IllegalArgumentException("Invalid TURN credential length");
        }
        validate(text);
        StringBuilder mapped = new StringBuilder(text.length());
        for (int i = 0; i < text.length();) { // 공백 구분자만 바꾸고 글자 폭과 대소문자를 유지한다.
            int cp = text.codePointAt(i);
            mapped.appendCodePoint(contains(SPACES, cp) ? ' ' : cp);
            i += Character.charCount(cp);
        }
        String normalized = TextTransform.normalize(mapped.toString(), "NFC");
        validate(normalized);
        if (normalized.getBytes(UTF8).length > maxBytes) {
            throw new IllegalArgumentException("TURN credential exceeds its UTF-8 size limit");
        }
        return normalized;
    }

    /** Decodes a received realm or opaque nonce without UTF-8 substitution. / UTF-8 대체를 사용하지 않고 수신 인증 영역 또는 불투명 nonce를 해석한다.
     * @param bytes wire attribute bytes / 전송 속성 바이트
     * @return unchanged decoded value / 변경하지 않은 해석 값 */
    static String decode(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > 763) {
            throw new IllegalArgumentException("Invalid TURN challenge length");
        }
        try {
            String text = UTF8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            if (text.codePointCount(0, text.length()) > 127) {
                throw new IllegalArgumentException("Invalid TURN challenge length");
            }
            for (int i = 0; i < text.length();) { // 원문을 유지하면서 제어 문자와 고립 서로게이트를 거부한다.
                int cp = text.codePointAt(i);
                if (Character.isISOControl(cp) || (cp >= 0xd800 && cp <= 0xdfff)) {
                    throw new IllegalArgumentException("Invalid TURN challenge character");
                }
                i += Character.charCount(cp);
            }
            return text;
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("Invalid UTF-8 in TURN challenge", e);
        }
    }

    /** Applies FreeformClass membership and the RFC 5892 contextual checks. / FreeformClass 포함 여부와 RFC 5892 문맥 검사를 적용한다.
     * @param text full credential string / 전체 자격 증명 문자열 */
    private static void validate(String text) {
        boolean arabic = false;
        boolean extendedArabic = false;
        for (int i = 0; i < text.length();) { // 문자 하나에 적용하는 예외와 문자열 전체에 적용하는 숫자 문맥을 검사한다.
            int cp = text.codePointAt(i);
            int next = i + Character.charCount(cp);
            arabic |= cp >= 0x0660 && cp <= 0x0669;
            extendedArabic |= cp >= 0x06f0 && cp <= 0x06f9;
            if ((arabic && extendedArabic) || !allowed(text, i, next, cp)) {
                throw new IllegalArgumentException("Disallowed character or context in TURN credential");
            }
            i = next;
        }
    }

    /** Classifies one code point, including mandatory neighboring-character rules. / 필수 인접 문자 규칙을 적용해 코드 포인트 하나를 분류한다.
     * @param text full input string / 전체 입력 문자열
     * @param index UTF-16 offset of this code point / 현재 코드 포인트의 UTF-16 위치
     * @param next UTF-16 offset after this code point / 현재 코드 포인트 다음의 UTF-16 위치
     * @param cp Unicode code point / 유니코드 코드 포인트
     * @return true for a code point accepted in its context / 문맥에서 허용되는 코드 포인트이면 true */
    private static boolean allowed(String text, int index, int next, int cp) {
        switch (cp) {
        case 0x00b7:
            return index > 0 && next < text.length() && text.codePointBefore(index) == 'l' && text.codePointAt(next) == 'l';
        case 0x0375:
            return next < text.length() && contains(GREEK, text.codePointAt(next));
        case 0x05f3:
        case 0x05f4:
            return index > 0 && contains(HEBREW, text.codePointBefore(index));
        case 0x30fb:
            for (int i = 0; i < text.length();) { // 같은 문자열에 가나 또는 한자가 하나라도 있어야 한다.
                int other = text.codePointAt(i);
                if (contains(JAPANESE, other)) {
                    return true;
                }
                i += Character.charCount(other);
            }
            return false;
        case 0x200c:
            return followsVirama(text, index) || neighborJoins(text, index, true) && neighborJoins(text, next, false);
        case 0x200d:
            return followsVirama(text, index);
        case 0x0640:
        case 0x07fa:
        case 0x302e:
        case 0x302f:
        case 0x3031:
        case 0x3032:
        case 0x3033:
        case 0x3034:
        case 0x3035:
        case 0x303b:
            return false;
        default:
            if (cp >= 0x20 && cp <= 0x7e) {
                return true;
            }
            if (contains(EXCLUDED, cp)) {
                return false;
            }
            if (contains(FREEFORM, cp)) {
                return true;
            }
            String character = new String(Character.toChars(cp));
            return !character.equals(TextTransform.normalize(character, "NFKC"));
        }
    }

    /** Tests the Virama condition for a context-sensitive join control. / 문맥 의존 결합 제어의 Virama 조건을 검사한다.
     * @param text credential string / 자격 증명 문자열
     * @param index position of the join control / 결합 제어의 위치
     * @return true if the preceding character is Virama / 앞 문자가 Virama이면 true */
    private static boolean followsVirama(String text, int index) {
        return index > 0 && TextTransform.canonicalCombiningClass(text.codePointBefore(index)) == VIRAMA;
    }

    /** Finds the first nontransparent character on one side of the join control. / 결합 제어 한쪽에서 투명하지 않은 첫 문자를 찾는다.
     * @param text credential string / 자격 증명 문자열
     * @param pos UTF-16 boundary beside the join control / 결합 제어에 인접한 UTF-16 경계
     * @param before whether to scan toward the start / 문자열 시작 방향으로 탐색할지 여부
     * @return true if the adjacent joining type matches / 인접 문자의 결합 종류가 맞으면 true */
    private static boolean neighborJoins(String text, int pos, boolean before) {
        while (before ? pos > 0 : pos < text.length()) { // 투명 결합 문자를 넘긴 뒤 인접 문자의 방향을 검사한다.
            int cp = before ? text.codePointBefore(pos) : text.codePointAt(pos);
            if (!contains(TurnUnicodeData.TRANSPARENT, cp)) {
                return contains(before ? TurnUnicodeData.LEFT : TurnUnicodeData.RIGHT, cp);
            }
            pos += Character.charCount(cp) * (before ? -1 : 1);
        }
        return false;
    }

    /** Checks membership across a group of Unicode tables. / 유니코드 표 여러 개에서 포함 여부를 검사한다.
     * @param sets property tables / 속성 표
     * @param cp checked code point / 검사할 코드 포인트
     * @return true if any table contains the code point / 어느 한 표에 코드 포인트가 있으면 true */
    private static boolean contains(int[][] sets, int cp) {
        for (int[] ranges : sets) { // 각 속성의 범위 표를 개별적으로 조회한다.
            if (contains(ranges, cp)) {
                return true;
            }
        }
        return false;
    }

    /** Looks up one point in sorted inclusive Unicode ranges. / 정렬된 유니코드 닫힌 범위에서 코드 포인트를 찾는다.
     * @param ranges inclusive start and end pairs / 닫힌 시작·끝 쌍
     * @param cp checked code point / 검사할 코드 포인트
     * @return true if a range contains the code point / 코드 포인트가 범위 안에 있으면 true */
    private static boolean contains(int[] ranges, int cp) {
        int low = 0;
        int high = ranges.length / 2;
        while (low < high) { // 닫힌 범위 쌍의 중간을 기준으로 탐색 구간을 좁힌다.
            int middle = low + (high - low) / 2;
            if (cp < ranges[middle * 2]) {
                high = middle;
            } else if (cp > ranges[middle * 2 + 1]) {
                low = middle + 1;
            } else {
                return true;
            }
        }
        return false;
    }
}
