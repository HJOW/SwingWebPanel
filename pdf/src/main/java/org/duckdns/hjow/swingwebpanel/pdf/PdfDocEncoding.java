package org.duckdns.hjow.swingwebpanel.pdf;

import java.nio.charset.Charset;
import java.util.Arrays;

/** Handles the single-byte PDFDocEncoding used by older PDF text and passwords. / 구형 PDF 텍스트와 암호에 쓰는 단일 바이트 PDFDocEncoding을 처리한다. */
final class PdfDocEncoding {

    /** UTF-16 encoding of PDF Unicode strings with a leading byte-order mark. / 바이트 순서 표시가 앞에 있는 PDF 유니코드 문자열의 UTF-16 인코딩. */
    private static final Charset UTF16_BE = Charset.forName("UTF-16BE");
    /** UTF-8 encoding of PDF 2.0 strings with a leading byte-order mark. / 바이트 순서 표시가 앞에 있는 PDF 2.0 문자열의 UTF-8 인코딩. */
    private static final Charset UTF8 = Charset.forName("UTF-8");
    /** Accent characters at codes 0x18 through 0x1F. / 0x18부터 0x1F까지의 악센트 문자. */
    private static final int[] ACCENTS = { 0x02D8, 0x02C7, 0x02C6, 0x02D9, 0x02DD, 0x02DB, 0x02DA, 0x02DC };
    /** Additional characters at codes 0x80 through 0x9E. / 0x80부터 0x9E까지의 추가 문자. */
    private static final int[] SYMBOLS = { 0x2022, 0x2020, 0x2021, 0x2026, 0x2014, 0x2013, 0x0192, 0x2044,
        0x2039, 0x203A, 0x2212, 0x2030, 0x201E, 0x201C, 0x201D, 0x2018, 0x2019, 0x201A, 0x2122, 0xFB01, 0xFB02,
        0x0141, 0x0152, 0x0160, 0x0178, 0x017D, 0x0131, 0x0142, 0x0153, 0x0161, 0x017E };

    /** Prevents construction of the static encoding helper. / 정적 인코딩 도우미의 인스턴스 생성을 막는다. */
    private PdfDocEncoding() {
    }

    /** Decodes a PDF text string with a Unicode mark or fallback PDFDocEncoding. / 유니코드 표시 또는 기본 PDFDocEncoding으로 PDF 텍스트 문자열을 해석한다.
     * @param bytes PDF string bytes / PDF 문자열 바이트
     * @return Unicode text / 유니코드 텍스트
     */
    static String text(byte[] bytes) {
        if (bytes.length >= 2 && bytes[0] == (byte) 0xFE && bytes[1] == (byte) 0xFF) {
            return new String(bytes, 2, bytes.length - 2, UTF16_BE);
        }
        if (bytes.length >= 3 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF) {
            return new String(bytes, 3, bytes.length - 3, UTF8);
        }
        char[] characters = new char[bytes.length];
        // 바이트 순서 표시가 없으면 부록 D.3의 단일 바이트 값을 적용한다.
        for (int i = 0; i < bytes.length; i++) {
            int code = bytes[i] & 0xFF;
            if (code >= 0x18 && code <= 0x1F) {
                code = ACCENTS[code - 0x18];
            } else if (code >= 0x80 && code <= 0x9E) {
                code = SYMBOLS[code - 0x80];
            } else if (code == 0xA0) {
                code = 0x20AC;
            } else if (code == 0x7F || code == 0x9F || code == 0xAD) {
                code = 0xFFFD;
            }
            characters[i] = (char) code;
        }
        return new String(characters);
    }

    /** Encodes up to the byte limit without replacing any unmappable character. / 매핑할 수 없는 문자를 대체하지 않고 한도까지 인코딩한다.
     * @param input Unicode characters or null for an empty string / 유니코드 문자 또는 빈 문자열이면 null
     * @param maximum maximum bytes to encode / 최대 인코딩 바이트 수
     * @return encoded bytes, or null if one of the relevant characters is unmappable / 인코딩 바이트 또는 관련 문자를 매핑할 수 없으면 null
     */
    static byte[] encodePrefix(char[] input, int maximum) {
        int size = input == null ? 0 : Math.min(input.length, maximum);
        byte[] bytes = new byte[size];
        // 정의된 단일 바이트 문자만 인코딩한다.
        for (int i = 0; i < size; i++) {
            int code = encode(input[i]);
            if (code < 0) {
                Arrays.fill(bytes, (byte) 0);
                return null;
            }
            bytes[i] = (byte) code;
        }
        return bytes;
    }

    /** Maps a Unicode character through the PDFDocEncoding table. / 유니코드 문자 하나를 PDFDocEncoding 표에서 찾는다.
     * @param value Unicode character / 유니코드 문자
     * @return byte value, or -1 when undefined / 바이트 값 또는 정의되지 않았으면 -1
     */
    private static int encode(char value) {
        if ((value >= 0x20 && value <= 0x7E) || (value >= 0xA1 && value <= 0xFF && value != 0xAD)
                || value == '\t' || value == '\n' || value == '\r') {
            return value;
        }
        if (value == 0x20AC) {
            return 0xA0;
        }
        // 연속 번호를 쓰는 악센트 문자와 기호 구간을 각각 대조한다.
        for (int i = 0; i < ACCENTS.length; i++) {
            if (value == ACCENTS[i]) {
                return 0x18 + i;
            }
        }
        // ISO-8859-1과 다른 기호의 인코딩 위치를 찾는다.
        for (int i = 0; i < SYMBOLS.length; i++) {
            if (value == SYMBOLS[i]) {
                return 0x80 + i;
            }
        }
        return -1;
    }
}
