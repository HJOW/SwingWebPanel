package org.duckdns.hjow.swingwebpanel.pdf;

import java.nio.charset.Charset;

/** Decodes PDF metadata and replacement text strings independent of font encodings. / 글꼴 인코딩과 무관하게 PDF 메타데이터 및 대체 텍스트 문자열을 디코딩한다. */
final class PdfTextStrings {
    /** PDF Unicode strings with a big-endian UTF-16 BOM. / 빅 엔디언 UTF-16 BOM이 있는 PDF 유니코드 문자열. */
    private static final Charset UTF16 = Charset.forName("UTF-16BE");
    /** PDF 2.0 UTF-8 text string encoding. / PDF 2.0 UTF-8 텍스트 문자열 인코딩. */
    private static final Charset UTF8 = Charset.forName("UTF-8");
    /** PDFDocEncoding accent substitutions for codes 0x18 through 0x1F. / 0x18부터 0x1F까지 PDFDocEncoding 악센트 대체. */
    private static final String LOW = "\u02D8\u02C7\u02C6\u02D9\u02DD\u02DB\u02DA\u02DC";
    /** PDFDocEncoding substitutions for codes 0x80 through 0x9F. / 0x80부터 0x9F까지 PDFDocEncoding 대체. */
    private static final String HIGH = "\u2022\u2020\u2021\u2026\u2014\u2013\u0192\u2044\u2039\u203A\u2212\u2030\u201E\u201C\u201D\u2018"
            + "\u2019\u201A\u2122\uFB01\uFB02\u0141\u0152\u0160\u0178\u017D\u0131\u0142\u0153\u0161\u017E\uFFFD";

    /** Prevents construction of the static text decoder. / 정적 텍스트 디코더의 인스턴스화를 막는다. */
    private PdfTextStrings() {
    }

    /** Decodes one PDF text string, removing the encoding identifier BOM when present. / PDF 텍스트 문자열 하나를 디코딩하고 부호 식별 BOM이 있으면 제거한다.
     * @param bytes resolved PDF string data / 해석한 PDF 문자열 자료
     * @return Unicode text / 유니코드 텍스트
     */
    static String decode(byte[] bytes) {
        if (bytes.length >= 2 && (bytes[0] & 255) == 0xFE && (bytes[1] & 255) == 0xFF) {
            return new String(bytes, 2, bytes.length - 2, UTF16);
        }
        if (bytes.length >= 3 && (bytes[0] & 255) == 0xEF && (bytes[1] & 255) == 0xBB && (bytes[2] & 255) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, UTF8);
        }
        char[] text = new char[bytes.length];
        // BOM 없는 PDF 텍스트 문자열은 PDFDocEncoding의 별도 문자 범위로 바꾼다.
        for (int i = 0; i < bytes.length; i++) {
            int code = bytes[i] & 255;
            if (code >= 0x18 && code <= 0x1F) {
                text[i] = LOW.charAt(code - 0x18);
            } else if (code >= 0x80 && code <= 0x9F) {
                text[i] = HIGH.charAt(code - 0x80);
            } else if (code == 0xA0) {
                text[i] = '\u20AC';
            } else if (code == 0x7F || code == 0xAD) {
                text[i] = '\uFFFD';
            } else {
                text[i] = (char) code;
            }
        }
        return new String(text);
    }
}
