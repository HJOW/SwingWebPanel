package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Arrays;

/** Handles the single-byte PDFDocEncoding used by older PDF text and passwords. / 구형 PDF 텍스트와 암호에 쓰는 단일 바이트 PDFDocEncoding을 처리한다. */
final class PdfDocEncoding {

    /** Accent characters at codes 0x18 through 0x1F. / 0x18부터 0x1F까지의 악센트 문자. */
    private static final int[] ACCENTS = { 0x02D8, 0x02C7, 0x02C6, 0x02D9, 0x02DD, 0x02DB, 0x02DA, 0x02DC };
    /** Additional characters at codes 0x80 through 0x9E. / 0x80부터 0x9E까지의 추가 문자. */
    private static final int[] SYMBOLS = { 0x2022, 0x2020, 0x2021, 0x2026, 0x2014, 0x2013, 0x0192, 0x2044,
        0x2039, 0x203A, 0x2212, 0x2030, 0x201E, 0x201C, 0x201D, 0x2018, 0x2019, 0x201A, 0x2122, 0xFB01, 0xFB02,
        0x0141, 0x0152, 0x0160, 0x0178, 0x017D, 0x0131, 0x0142, 0x0153, 0x0161, 0x017E };

    /** Prevents construction of the static encoding helper. / 정적 인코딩 도우미의 인스턴스 생성을 막는다. */
    private PdfDocEncoding() {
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
