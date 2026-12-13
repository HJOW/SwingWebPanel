package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Huffman.Line;

/** Provides the fifteen standard ITU-T T.88 Annex B Huffman tables. / ITU-T T.88 부속서 B의 표준 허프만 표 15개를 제공한다. */
final class PdfJbig2HuffmanTables {
    /** Canonical tables in their standard B.1–B.15 order. / 표준 B.1~B.15 순서의 정준 표. */
    private static final PdfJbig2Huffman[] TABLES = {
        // 표 B.1 (A)의 행을 원래 순서로 사용한다.
        table(value(1, 4, 0), value(2, 8, 16), value(3, 16, 272), value(3, 32, 65808)),
        // 표 B.2 (B)의 행을 원래 순서로 사용한다.
        table(value(1, 0, 0), value(2, 0, 1), value(3, 0, 2), value(4, 3, 3),
                value(5, 6, 11), value(6, 32, 75), oob(6)),
        // 표 B.3 (C)의 행을 원래 순서로 사용한다.
        table(value(8, 8, -256), value(1, 0, 0), value(2, 0, 1), value(3, 0, 2),
                value(4, 3, 3), value(5, 6, 11), below(8, -257), value(7, 32, 75),
                oob(6)),
        // 표 B.4 (D)의 행을 원래 순서로 사용한다.
        table(value(1, 0, 1), value(2, 0, 2), value(3, 0, 3), value(4, 3, 4),
                value(5, 6, 12), value(5, 32, 76)),
        // 표 B.5 (E)의 행을 원래 순서로 사용한다.
        table(value(7, 8, -255), value(1, 0, 1), value(2, 0, 2), value(3, 0, 3),
                value(4, 3, 4), value(5, 6, 12), below(7, -256), value(6, 32, 76)),
        // 표 B.6 (F)의 행을 원래 순서로 사용한다.
        table(value(5, 10, -2048), value(4, 9, -1024), value(4, 8, -512), value(4, 7, -256),
                value(5, 6, -128), value(5, 5, -64), value(4, 5, -32), value(2, 7, 0),
                value(3, 7, 128), value(3, 8, 256), value(4, 9, 512), value(4, 10, 1024),
                below(6, -2049), value(6, 32, 2048)),
        // 표 B.7 (G)의 행을 원래 순서로 사용한다.
        table(value(4, 9, -1024), value(3, 8, -512), value(4, 7, -256), value(5, 6, -128),
                value(5, 5, -64), value(4, 5, -32), value(4, 5, 0), value(5, 5, 32),
                value(5, 6, 64), value(4, 7, 128), value(3, 8, 256), value(3, 9, 512),
                value(3, 10, 1024), below(5, -1025), value(5, 32, 2048)),
        // 표 B.8 (H)의 행을 원래 순서로 사용한다.
        table(value(8, 3, -15), value(9, 1, -7), value(8, 1, -5), value(9, 0, -3),
                value(7, 0, -2), value(4, 0, -1), value(2, 1, 0), value(5, 0, 2),
                value(6, 0, 3), value(3, 4, 4), value(6, 1, 20), value(4, 4, 22),
                value(4, 5, 38), value(5, 6, 70), value(5, 7, 134), value(6, 7, 262),
                value(7, 8, 390), value(6, 10, 646), below(9, -16), value(9, 32, 1670),
                oob(2)),
        // 표 B.9 (I)의 행을 원래 순서로 사용한다.
        table(value(8, 4, -31), value(9, 2, -15), value(8, 2, -11), value(9, 1, -7),
                value(7, 1, -5), value(4, 1, -3), value(3, 1, -1), value(3, 1, 1),
                value(5, 1, 3), value(6, 1, 5), value(3, 5, 7), value(6, 2, 39),
                value(4, 5, 43), value(4, 6, 75), value(5, 7, 139), value(5, 8, 267),
                value(6, 8, 523), value(7, 9, 779), value(6, 11, 1291), below(9, -32),
                value(9, 32, 3339), oob(2)),
        // 표 B.10 (J)의 행을 원래 순서로 사용한다.
        table(value(7, 4, -21), value(8, 0, -5), value(7, 0, -4), value(5, 0, -3),
                value(2, 2, -2), value(5, 0, 2), value(6, 0, 3), value(7, 0, 4),
                value(8, 0, 5), value(2, 6, 6), value(5, 5, 70), value(6, 5, 102),
                value(6, 6, 134), value(6, 7, 198), value(6, 8, 326), value(6, 9, 582),
                value(6, 10, 1094), value(7, 11, 2118), below(8, -22), value(8, 32, 4166),
                oob(2)),
        // 표 B.11 (K)의 행을 원래 순서로 사용한다.
        table(value(1, 0, 1), value(2, 1, 2), value(4, 0, 4), value(4, 1, 5),
                value(5, 1, 7), value(5, 2, 9), value(6, 2, 13), value(7, 2, 17),
                value(7, 3, 21), value(7, 4, 29), value(7, 5, 45), value(7, 6, 77),
                value(7, 32, 141)),
        // 표 B.12 (L)의 행을 원래 순서로 사용한다.
        table(value(1, 0, 1), value(2, 0, 2), value(3, 1, 3), value(5, 0, 5),
                value(5, 1, 6), value(6, 1, 8), value(7, 0, 10), value(7, 1, 11),
                value(7, 2, 13), value(7, 3, 17), value(7, 4, 25), value(8, 5, 41),
                value(8, 32, 73)),
        // 표 B.13 (M)의 행을 원래 순서로 사용한다.
        table(value(1, 0, 1), value(3, 0, 2), value(4, 0, 3), value(5, 0, 4),
                value(4, 1, 5), value(3, 3, 7), value(6, 1, 15), value(6, 2, 17),
                value(6, 3, 21), value(6, 4, 29), value(6, 5, 45), value(7, 6, 77),
                value(7, 32, 141)),
        // 표 B.14 (N)의 행을 원래 순서로 사용한다.
        table(value(3, 0, -2), value(3, 0, -1), value(1, 0, 0), value(3, 0, 1),
                value(3, 0, 2)),
        // 표 B.15 (O)의 행을 원래 순서로 사용한다.
        table(value(7, 4, -24), value(6, 2, -8), value(5, 1, -4), value(4, 0, -2),
                value(3, 0, -1), value(1, 0, 0), value(3, 0, 1), value(4, 0, 2),
                value(5, 1, 3), value(6, 2, 5), value(7, 4, 9), below(7, -25),
                value(7, 32, 25)),
    };

    /** Disallows instantiation of the standard table directory. / 표준 표 목록의 인스턴스 생성을 막는다. */
    private PdfJbig2HuffmanTables() {
    }

    /** Retrieves an immutable standard table by its Annex B number. / 부속서 B 번호로 불변 표준 표를 가져온다.
     * @param number one-based table number from 1 to 15 / 1부터 시작하는 표 번호, 1~15
     * @return compiled canonical Huffman table / 컴파일한 정준 허프만 표
     * @throws PdfException for an unknown table number / 알 수 없는 표 번호일 때
     */
    static PdfJbig2Huffman get(int number) throws PdfException {
        if (number <= 0 || number > TABLES.length) {
            throw PdfLexer.error("Invalid PDF JBIG2 standard Huffman table number", 0);
        }
        return TABLES[number - 1];
    }

    /** Compiles the standardized rows once for sharing across image streams. / 이미지 스트림끼리 공유할 표준 행을 한 번 컴파일한다.
     * @param rows lines in the standard order / 표준 순서의 행
     * @return compiled read-only table / 컴파일한 읽기 전용 표
     */
    private static PdfJbig2Huffman table(Line... rows) {
        try {
            return new PdfJbig2Huffman(rows, 0);
        } catch (PdfException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    /** Creates a numerical result or range adding the suffix to its base. / 접미 값을 기준값에 더하는 정수 결과 또는 범위를 만든다.
     * @param prefix code length / 부호 길이
     * @param suffix following field width / 접미 필드의 비트 너비
     * @param base range start or constant value / 범위 시작값 또는 상수
     * @return standard table row / 표준 표 행
     */
    private static Line value(int prefix, int suffix, int base) {
        return new Line(prefix, suffix, base, false);
    }

    /** Creates a lower escape line that subtracts an unsigned 32-bit suffix. / 부호 없는 32비트 접미 값을 빼는 하한 바깥 행을 만든다.
     * @param prefix code length / 부호 길이
     * @param endpoint top of the lower escape range / 하한 바깥 범위에서 최댓값
     * @return standard table row / 표준 표 행
     */
    private static Line below(int prefix, int endpoint) {
        return new Line(prefix, 32, endpoint, true);
    }

    /** Creates a code whose result is out-of-band. / 결과가 OOB인 부호 행을 만든다.
     * @param prefix code length / 부호 길이
     * @return standard table row / 표준 표 행
     */
    private static Line oob(int prefix) {
        return new Line(prefix, 0, PdfJbig2Huffman.OOB, false);
    }
}
