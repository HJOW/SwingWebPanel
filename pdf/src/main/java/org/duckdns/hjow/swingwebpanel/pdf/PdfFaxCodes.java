package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Arrays;

/** Contains the normative ITU-T T.4 Tables 2 and 3 run-length code words. / ITU-T T.4 표 2와 표 3의 런 길이 부호를 담는다. */
final class PdfFaxCodes {
    /** Number of lookahead bits covering the longest black or white code. / 가장 긴 흑백 부호를 담을 앞보기 비트 수. */
    private static final int WIDTH = 13;
    /** White terminating codes ordered by length from zero through 63 pixels. / 0~63화소 길이 순서의 흰색 종단 부호. */
    private static final String WHITE_TERMINATING = "00110101 000111 0111 1000 1011 1100 1110 1111 "
            + "10011 10100 00111 01000 001000 000011 110100 110101 "
            + "101010 101011 0100111 0001100 0001000 0010111 0000011 0000100 "
            + "0101000 0101011 0010011 0100100 0011000 00000010 00000011 00011010 "
            + "00011011 00010010 00010011 00010100 00010101 00010110 00010111 00101000 "
            + "00101001 00101010 00101011 00101100 00101101 00000100 00000101 00001010 "
            + "00001011 01010010 01010011 01010100 01010101 00100100 00100101 01011000 "
            + "01011001 01011010 01011011 01001010 01001011 00110010 00110011 00110100";
    /** Black terminating codes ordered by length from zero through 63 pixels. / 0~63화소 길이 순서의 검정 종단 부호. */
    private static final String BLACK_TERMINATING = "0000110111 010 11 10 011 0011 0010 00011 "
            + "000101 000100 0000100 0000101 0000111 00000100 00000111 000011000 "
            + "0000010111 0000011000 0000001000 00001100111 00001101000 00001101100 00000110111 00000101000 "
            + "00000010111 00000011000 000011001010 000011001011 000011001100 000011001101 000001101000 000001101001 "
            + "000001101010 000001101011 000011010010 000011010011 000011010100 000011010101 000011010110 000011010111 "
            + "000001101100 000001101101 000011011010 000011011011 000001010100 000001010101 000001010110 000001010111 "
            + "000001100100 000001100101 000001010010 000001010011 000000100100 000000110111 000000111000 000000100111 "
            + "000000101000 000001011000 000001011001 000000101011 000000101100 000001011010 000001100110 000001100111";
    /** White make-up codes ordered in 64-pixel steps from 64 through 1728 pixels. / 64~1,728화소를 64화소 간격으로 담은 흰색 보충 부호. */
    private static final String WHITE_MAKEUP = "11011 10010 010111 0110111 00110110 00110111 01100100 01100101 "
            + "01101000 01100111 011001100 011001101 011010010 011010011 011010100 011010101 "
            + "011010110 011010111 011011000 011011001 011011010 011011011 010011000 010011001 "
            + "010011010 011000 010011011";
    /** Black make-up codes ordered in 64-pixel steps from 64 through 1728 pixels. / 64~1,728화소를 64화소 간격으로 담은 검정 보충 부호. */
    private static final String BLACK_MAKEUP = "0000001111 000011001000 000011001001 000001011011 000000110011 000000110100 "
            + "000000110101 0000001101100 0000001101101 0000001001010 0000001001011 0000001001100 0000001001101 "
            + "0000001110010 0000001110011 0000001110100 0000001110101 0000001110110 0000001110111 0000001010010 "
            + "0000001010011 0000001010100 0000001010101 0000001011010 0000001011011 0000001100100 0000001100101";
    /** Additional shared make-up codes in 64-pixel steps from 1792 through 2560 pixels. / 1,792~2,560화소를 64화소 간격으로 담은 공용 보충 부호. */
    private static final String COMMON_MAKEUP = "00000001000 00000001100 00000001101 000000010010 000000010011 000000010100 "
            + "000000010101 000000010110 000000010111 000000011100 000000011101 000000011110 000000011111";
    /** White prefix lookup. / 흰색 접두어 조회 표. */
    private static final int[] WHITE = table(WHITE_TERMINATING, WHITE_MAKEUP);
    /** Black prefix lookup. / 검정 접두어 조회 표. */
    private static final int[] BLACK = table(BLACK_TERMINATING, BLACK_MAKEUP);

    /** Disallows construction of the code table utility. / 부호 표 도우미의 인스턴스 생성을 막는다. */
    private PdfFaxCodes() {
    }

    /** Builds one lookup table with both short and extended code words. / 종단·보충·확장 부호를 담은 조회 표 하나를 만든다.
     * @param terminating code words for short runs / 짧은 런의 부호
     * @param makeup code words for medium runs / 중간 길이 런의 부호
     * @return prefix lookup table / 접두어 조회 표
     */
    private static int[] table(String terminating, String makeup) {
        int[] result = new int[1 << WIDTH];
        install(result, terminating, 0, 1);
        install(result, makeup, 64, 64);
        install(result, COMMON_MAKEUP, 1792, 64);
        return result;
    }

    /** Installs each prefix in all matching lookup positions. / 접두어마다 해당하는 모든 조회 위치에 부호를 넣는다.
     * @param table prefix lookup table / 접두어 조회 표
     * @param codes space-separated binary code words / 공백으로 구분한 이진 부호
     * @param first number of pixels represented by the first code / 첫 부호가 나타내는 화소 수
     * @param stride pixel length increase per entry / 항목마다 증가하는 화소 길이
     */
    private static void install(int[] table, String codes, int first, int stride) {
        int run = first;
        // 부호보다 많은 접두 비트를 확인할 때 뒤의 모든 조합에서 같은 런을 돌려주게 한다.
        for (String code : codes.split(" ")) {
            int pad = WIDTH - code.length();
            int prefix = Integer.parseInt(code, 2) << pad;
            Arrays.fill(table, prefix, prefix + (1 << pad), code.length() << 12 | run);
            run += stride;
        }
    }

    /** Decodes a run consisting of any make-up codes followed by a terminating code. / 보충 부호가 선택적으로 이어지고 종단 부호로 끝나는 런을 해석한다.
     * @param bits current fax bit cursor / 현재 팩스 비트 커서
     * @param black whether the run is black / 검정 런인지 여부
     * @param maximum pixels remaining in this row / 현재 행에 남은 화소 수
     * @return decoded run length / 디코딩한 런 길이
     * @throws PdfException if the run is malformed or crosses a row boundary / 런이 잘못되었거나 행 경계를 넘을 때
     */
    static int run(PdfFaxBits bits, boolean black, int maximum) throws PdfException {
        int[] table = black ? BLACK : WHITE;
        int run = 0;
        int value;
        // 보충 부호는 누적하고 64 미만의 종단 부호에서 런 하나를 끝낸다.
        do {
            int code = table[bits.peek(WIDTH)];
            if (code == 0) {
                throw PdfLexer.error("Invalid or truncated PDF CCITT run code", bits.position() >>> 3);
            }
            bits.skip(code >>> 12);
            value = code & 4095;
            run += value;
            if (run > maximum) {
                throw PdfLexer.error("PDF CCITT run exceeds its row", bits.position() >>> 3);
            }
        } while (value >= 64);
        return run;
    }
}
