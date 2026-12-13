package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Decodes numeric operands and operators in a CFF1 font dictionary. / CFF1 글꼴 사전의 숫자 피연산자와 연산자를 디코딩한다. */
final class PdfCffDict {
    /** Escape marker in the high byte of a two-byte operator key. / 두 바이트 연산자 키 상위 바이트의 확장 표시. */
    static final int ESCAPE = 12 << 8;
    /** Maximum number of operands in one CFF DICT instruction. / CFF DICT 명령 하나의 최대 피연산자 수. */
    private static final int MAX_OPERANDS = 48;
    /** Dictionary fields keyed by their one- or two-byte operator. / 한두 바이트 연산자로 정렬한 사전 필드. */
    private final Map<Integer, double[]> entries = new HashMap<Integer, double[]>();
    /** Dictionary bytes and origin for validating values. / 값 검증에 사용하는 사전 바이트와 원본 위치. */
    private final PdfSfnt.Table region;
    /** Number of dictionary bytes read. / 읽은 사전 바이트 개수. */
    private int position;

    /** Decodes the bounded dictionary without executing embedded PostScript. / 경계를 제한한 사전을 디코딩하며 내장 PostScript를 실행하지 않는다.
     * @param region bytes of one dictionary / 사전 하나의 바이트
     * @throws IOException on invalid numbers, operands or outstanding trailing values / 숫자·피연산자 오류 또는 끝에 남은 값이 있을 때
     */
    PdfCffDict(PdfSfnt.Table region) throws IOException {
        this.region = region;
        double[] operands = new double[MAX_OPERANDS];
        int count = 0;
        // 피연산자를 모으고 사전 연산자를 만나면 해당 항목의 값으로 보관한다.
        while (position < region.length) {
            PdfInput.checkInterrupted();
            int b = next();
            if (b < 22) {
                int operator = b == 12 ? ESCAPE | next() : b;
                entries.put(Integer.valueOf(operator), Arrays.copyOf(operands, count));
                count = 0;
            } else {
                if (count == operands.length) {
                    throw PdfLexer.limit("Too many PDF CFF DICT operands", region.offset + position);
                }
                operands[count++] = operand(b);
            }
        }
        if (count != 0) {
            throw PdfLexer.error("Missing PDF CFF DICT operator", region.offset + position);
        }
    }

    /** Gets typed operands when an operator is present. / 연산자가 있는 경우 유형의 개수가 맞는 피연산자를 얻는다.
     * @param operator CFF operator key / CFF 연산자 키
     * @param count required operand count / 필요한 피연산자 개수
     * @return decoded operands, or null when the key is absent / 디코딩 피연산자, 키가 없으면 null
     * @throws PdfException if the key's operand count is incorrect / 키의 피연산자 수가 올바르지 않을 때
     */
    double[] args(int operator, int count) throws PdfException {
        double[] values = entries.get(Integer.valueOf(operator));
        if (values != null && values.length != count) {
            throw PdfLexer.error("Invalid operand count for PDF CFF DICT operator " + operator, region.offset);
        }
        return values;
    }

    /** Reads a one-value dictionary field with a default. / 단일 값 사전 필드를 기본값과 함께 읽는다.
     * @param operator CFF operator key / CFF 연산자 키
     * @param fallback absent value / 누락 값의 기본값
     * @return specified operand or default / 지정한 피연산자 또는 기본값
     * @throws PdfException when the operand count is invalid / 피연산자 수가 잘못되었을 때
     */
    double number(int operator, double fallback) throws PdfException {
        double[] values = args(operator, 1);
        return values == null ? fallback : values[0];
    }

    /** Reads a one-value integer dictionary field with a default. / 단일 정수 값 사전 필드를 기본값과 함께 읽는다.
     * @param operator CFF operator key / CFF 연산자 키
     * @param fallback absent integer value / 누락 정수 값의 기본값
     * @return integer operand or default / 정수 피연산자 또는 기본값
     * @throws PdfException when the operand count or value is invalid / 피연산자 수 또는 값이 잘못되었을 때
     */
    int integer(int operator, int fallback) throws PdfException {
        return integer(number(operator, fallback), region.offset);
    }

    /** Narrows a dictionary number required to be an exact 32-bit integer. / 정확한 32비트 정수여야 하는 사전 숫자를 정수로 바꾼다.
     * @param value decoded operand / 디코딩 피연산자
     * @param offset original file position / 원본 파일 위치
     * @return exact integer value / 정확한 정수 값
     * @throws PdfException when the value is fractional or out of range / 값에 소수 부분이 있거나 범위를 넘을 때
     */
    static int integer(double value, long offset) throws PdfException {
        int integer = (int) value;
        if (integer != value) {
            throw PdfLexer.error("Expected integer operand in PDF CFF DICT", offset);
        }
        return integer;
    }

    /** Decodes a numeric operand selected by its first byte. / 첫 바이트가 지정한 숫자 피연산자를 디코딩한다.
     * @param first leading byte / 선행 바이트
     * @return decoded integer or real number / 디코딩 정수 또는 실수
     * @throws PdfException on reserved encodings or truncated input / 예약 부호화 또는 잘린 입력 시
     */
    private double operand(int first) throws PdfException {
        if (first >= 32 && first <= 246) {
            return first - 139;
        }
        if (first >= 247 && first <= 250) {
            return (first - 247) * 256 + next() + 108;
        }
        if (first >= 251 && first <= 254) {
            return -(first - 251) * 256 - next() - 108;
        }
        if (first == 28) {
            return (short) ((next() << 8) | next());
        }
        if (first == 29) {
            int integer = (int) region.u32(position);
            position += 4;
            return integer;
        }
        if (first == 30) {
            return real();
        }
        throw PdfLexer.error("Reserved PDF CFF DICT byte", region.offset + position - 1);
    }

    /** Reads a real number encoded as pairs of decimal syntax nibbles. / 십진 표기 니블 쌍으로 부호화한 실수를 읽는다.
     * @return decoded finite real / 디코딩한 유한 실수
     * @throws PdfException when the spelling is invalid / 숫자 표기가 잘못되었을 때
     */
    private double real() throws PdfException {
        StringBuilder value = new StringBuilder();
        int pair = 0;
        // 위 니블과 아래 니블을 번갈아 읽고 첫 0xF에서 수를 끝낸다.
        for (int i = 0; i < 64; i++) {
            if ((i & 1) == 0) {
                pair = next();
            }
            int token = (i & 1) == 0 ? pair >>> 4 : pair & 15;
            if (token == 15) {
                try {
                    double parsed = Double.parseDouble(value.toString());
                    if (!Double.isNaN(parsed) && !Double.isInfinite(parsed)) {
                        return parsed;
                    }
                } catch (NumberFormatException ignored) {
                    // 실수 구문 오류는 공통 CFF 오류에 위치를 포함해 보고한다.
                }
                break;
            }
            if (token <= 9) {
                value.append((char) ('0' + token));
            } else if (token == 10) {
                value.append('.');
            } else if (token == 11) {
                value.append('E');
            } else if (token == 12) {
                value.append("E-");
            } else if (token == 14) {
                value.append('-');
            } else {
                break;
            }
        }
        throw PdfLexer.error("Invalid PDF CFF DICT real number", region.offset + position);
    }

    /** Reads the next byte with the dictionary's bound check. / 사전 경계를 검사하면서 다음 바이트를 읽는다.
     * @return unsigned next byte / 부호 없는 다음 바이트
     * @throws PdfException when the dictionary is truncated / 사전이 잘렸을 때
     */
    private int next() throws PdfException {
        return region.u8(position++);
    }
}
