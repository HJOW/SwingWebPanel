package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Codes the run and level pairs shared by one JPEG XR LP or HP band (T.832 §8.7.18.5).
 * T.832 8.7.18.5절에 따라 JPEG XR의 한 저역 또는 고역 밴드에서 공통 런과 수준 쌍을 읽거나 쓴다. */
final class JpegXrRunLevel {
    /** Prefix tables for the first nonzero value in a block (Table 82). / 블록의 첫 번째 0이 아닌 값의 접두 표(표 82). */
    private static final JpegXrVlc[] FIRST = {
            new JpegXrVlc("00001", "000001", "0000000", "0000001", "00100", "010", "00101", "1", "00110", "0001", "00111", "011"),
            new JpegXrVlc("0010", "00010", "000000", "000001", "0011", "010", "00011", "11", "011", "100", "00001", "101"),
            new JpegXrVlc("11", "001", "0000000", "0000001", "00001", "010", "0000010", "011", "100", "101", "0000011", "0001"),
            new JpegXrVlc("001", "11", "0000000", "00001", "00010", "010", "0000001", "011", "00011", "100", "000001", "101"),
            new JpegXrVlc("010", "1", "0000001", "0001", "0000010", "011", "00000000", "0010", "0000011", "0011", "00000001", "00001")
    };
    /** Adaptation deltas for the first symbol (Table 87). / 첫 기호의 표 적응 변화량(표 87). */
    private static final int[][] FIRST_DELTAS = {
            { 1, 1, 1, 1, 1, 0, 0, -1, 2, 1, 0, 0 },
            { 2, 2, -1, -1, -1, 0, -2, -1, 0, 0, -2, -1 },
            { -1, 1, 0, 2, 0, 0, 0, 0, -2, 0, 1, 1 },
            { 0, 1, 0, 1, -2, 0, -1, -1, -2, -1, -2, -2 }
    };
    /** Prefix tables for a nonfinal position after the first value (Table 80). / 첫 값 이후 끝에서 두 위치 앞까지 사용하는 접두 표(표 80). */
    private static final JpegXrVlc[] INDEX = {
            new JpegXrVlc("1", "00000", "001", "00001", "01", "0001"),
            new JpegXrVlc("01", "0000", "10", "0001", "11", "001"),
            new JpegXrVlc("0000", "0001", "01", "10", "11", "001"),
            new JpegXrVlc("00000", "00001", "01", "1", "0001", "001")
    };
    /** Adaptation deltas for the subsequent symbols (Table 88). / 후속 기호의 표 적응 변화량(표 88). */
    private static final int[][] INDEX_DELTAS = { { -1, 1, 1, 1, 0, 1 }, { -2, 0, 0, 2, 0, 0 }, { -1, -1, 0, 1, -2, 0 } };
    /** Prefix table for the second-to-last coefficient position (Table 81). / 끝에서 두 번째 계수 위치에 쓰는 접두 표(표 81). */
    private static final JpegXrVlc PENULTIMATE = new JpegXrVlc("0", "110", "10", "111");
    /** Prefix table for long zero runs (Table 79). / 긴 0 연속 구간에 쓰는 접두 표(표 79). */
    private static final JpegXrVlc LONG_RUN = new JpegXrVlc("1", "01", "001", "0000", "0001");
    /** Run class selected by the maximum allowed run (Table 73). / 최대 런 길이에 따라 고르는 부호화 구분(표 73). */
    private static final int[] RUN_CLASS = { -1, -1, -1, -1, 2, 2, 2, 1, 1, 1, 1, 0, 0, 0, 0 };
    /** Base run length indexed by run class and symbol. / 런 구분과 기호로 조회하는 기본 런 길이. */
    private static final int[] RUN_BASE = { 1, 2, 3, 5, 7, 1, 2, 3, 5, 7, 1, 2, 3, 4, 5 };
    /** Extra run bits indexed by run class and symbol. / 런 구분과 기호로 조회하는 추가 런 비트 수. */
    private static final int[] RUN_EXTRAS = { 0, 0, 1, 1, 3, 0, 0, 1, 1, 2, 0, 0, 0, 0, 1 };

    /** First-symbol contexts for the primary and remaining components. / 첫 성분과 나머지 성분의 첫 기호 문맥. */
    private final JpegXrVlc.Adaptive[] first = { new JpegXrVlc.Adaptive(FIRST, FIRST_DELTAS), new JpegXrVlc.Adaptive(FIRST, FIRST_DELTAS) };
    /** Subsequent-symbol contexts indexed by component group and continuation. / 성분 그룹과 계속 플래그로 고르는 후속 기호 문맥. */
    private final JpegXrVlc.Adaptive[][] index = {
            { new JpegXrVlc.Adaptive(INDEX, INDEX_DELTAS), new JpegXrVlc.Adaptive(INDEX, INDEX_DELTAS) },
            { new JpegXrVlc.Adaptive(INDEX, INDEX_DELTAS), new JpegXrVlc.Adaptive(INDEX, INDEX_DELTAS) }
    };
    /** Absolute-level contexts shared by the component groups. / 성분 그룹들이 공유하는 절대 수준 문맥. */
    private final JpegXrVlc.Levels[] levels = { new JpegXrVlc.Levels(), new JpegXrVlc.Levels() };

    /** Reads a nonempty block into a 16-entry coefficient array in the coded scan order.
     * 비어 있지 않은 블록을 부호화 탐색 순서의 16개 원소 계수 배열로 읽는다.
     * @param bits bounded band packet / 범위가 정해진 밴드 패킷
     * @param componentGroup zero for the first component, one otherwise / 첫 성분은 0, 나머지 성분은 1
     * @param start first eligible coefficient position / 처음으로 사용할 수 있는 계수 위치
     * @param coefficients output array cleared before use / 쓰기 전에 비우는 출력 배열
     * @return count of nonzero coefficients / 0이 아닌 계수의 개수
     * @throws MediaException if the block is damaged or truncated / 블록이 손상되거나 잘리면 발생 */
    int readBlock(JpegXrBits bits, int componentGroup, int start, int[] coefficients) throws MediaException {
        Arrays.fill(coefficients, 0);
        int symbol = first[componentGroup].read(bits);
        boolean negative = bits.flag();
        int next = symbol >>> 2;
        int context = symbol & next & 1;
        int magnitude = (symbol & 2) != 0 ? levels[context].read(bits) : 1;
        int position = advance(bits, start, symbol & 1);
        coefficients[position++] = negative ? -magnitude : magnitude;
        int count = 1;
        // 앞선 기호에 후속 계수가 표시되었을 때에만 다음 런과 수준을 읽는다.
        while (next != 0) {
            position = advance(bits, position, next & 1);
            int location = position + 1;
            if (location < 15) {
                symbol = index[componentGroup][context].read(bits);
            } else {
                symbol = location == 15 ? PENULTIMATE.read(bits) : bits.read(1);
            }
            next = symbol >>> 1;
            context &= next;
            negative = bits.flag();
            magnitude = (symbol & 1) != 0 ? levels[context].read(bits) : 1;
            coefficients[position++] = negative ? -magnitude : magnitude;
            count++;
        }
        return count;
    }

    /** Writes a nonempty block of coefficients in scan order. / 비어 있지 않은 계수 블록을 탐색 순서로 쓴다.
     * @param bits band packet output / 밴드 패킷 출력
     * @param group zero for first component, one otherwise / 첫 성분은 0, 나머지는 1
     * @param start first eligible coefficient position / 처음 사용할 수 있는 계수 위치
     * @param coefficients nonempty coefficients in scan order / 탐색 순서의 비어 있지 않은 계수 */
    void writeBlock(JpegXrBitWriter bits, int group, int start, int[] coefficients) {
        int position = nonzero(coefficients, start);
        int nextPosition = nonzero(coefficients, position + 1);
        int next = continuation(position, nextPosition);
        int value = coefficients[position];
        int adjacent = position == start ? 1 : 0;
        int symbol = next * 4 + (Math.abs(value) > 1 ? 2 : 0) + adjacent;
        int context = adjacent & next;
        first[group].write(bits, symbol);
        writeLevel(bits, context, value);
        writeRun(bits, start, position - start);
        // 앞 기호의 계속 플래그는 다음 0이 아닌 계수가 있는지와 이웃 여부를 함께 나타낸다.
        while (next != 0) {
            int old = position;
            position = nextPosition;
            nextPosition = nonzero(coefficients, position + 1);
            writeRun(bits, old + 1, position - old - 1);
            next = continuation(position, nextPosition);
            value = coefficients[position];
            symbol = next * 2 + (Math.abs(value) > 1 ? 1 : 0);
            // 마지막 두 위치에서는 계속할 수 있는 배치가 적으므로 별도 부호를 사용한다.
            if (position < 14) {
                index[group][context].write(bits, symbol);
            } else if (position == 14) {
                PENULTIMATE.write(bits, symbol);
            } else {
                bits.write(symbol, 1);
            }
            context &= next;
            writeLevel(bits, context, value);
        }
    }

    /** Finds the next nonzero value or returns the end position. / 다음 0이 아닌 값이나 끝 위치를 반환한다.
     * @param values coded coefficients / 부호화 계수
     * @param position first candidate / 첫 후보 위치
     * @return index or sixteen at the block end / 인덱스. 블록 끝이면 16. */
    private static int nonzero(int[] values, int position) {
        // 연속한 0을 건너뛰고 실제 수준의 위치를 찾는다.
        while (position < 16 && values[position] == 0) {
            position++;
        }
        return position;
    }

    /** Selects the next-coefficient flag for a coded level. / 부호화 수준의 다음 계수 플래그를 고른다.
     * @param position current level position / 현재 수준 위치
     * @param next following level position or sixteen / 다음 수준 위치 또는 16
     * @return zero for end, one for adjacent, two for skipped zeros / 끝이면 0, 인접이면 1, 0을 생략하면 2 */
    private static int continuation(int position, int next) {
        return next == 16 ? 0 : next == position + 1 ? 1 : 2;
    }

    /** Writes the sign and any magnitude beyond one. / 부호와 1을 넘는 절대 수준을 쓴다.
     * @param bits output packet / 출력 패킷
     * @param context selected level table context / 선택한 수준 표의 문맥
     * @param value signed coefficient / 부호 있는 계수 */
    private void writeLevel(JpegXrBitWriter bits, int context, int value) {
        bits.write(value < 0 ? 1 : 0, 1);
        int magnitude = Math.abs(value);
        if (magnitude > 1) {
            levels[context].write(bits, magnitude);
        }
    }

    /** Writes a nonzero run using the space remaining in the block. / 블록의 남은 범위에 맞춰 0이 아닌 런 길이를 쓴다.
     * @param bits output packet / 출력 패킷
     * @param position first possible position / 첫 후보 위치
     * @param run number of skipped zeros / 생략하는 0의 개수 */
    private static void writeRun(JpegXrBitWriter bits, int position, int run) {
        if (run == 0) {
            return;
        }
        int maximum = 15 - position;
        if (maximum < 5) {
            bits.write(0, run - 1);
            if (run < maximum) {
                bits.write(1, 1);
            }
            return;
        }
        int base = RUN_CLASS[maximum] * 5;
        // 값이 들어가는 다섯 범위 중 하나를 고르고 추가 비트로 위치를 적는다.
        for (int code = 0; code < 5; code++) {
            int entry = base + code;
            int extra = run - RUN_BASE[entry];
            if (extra >= 0 && extra < (1 << RUN_EXTRAS[entry])) {
                LONG_RUN.write(bits, code);
                bits.write(extra, RUN_EXTRAS[entry]);
                return;
            }
        }
        throw new IllegalArgumentException("JPEG XR: run exceeds coefficient block");
    }

    /** Updates the band's run-level tables at the specified macroblock boundary. / 지정된 매크로블록 경계에서 밴드 런과 수준의 표를 갱신한다. */
    void adapt() {
        // 성분 그룹별 시작·후속 문맥과 공용 수준 문맥을 모두 갱신한다.
        for (int i = 0; i < 2; i++) {
            first[i].adapt();
            index[i][0].adapt();
            index[i][1].adapt();
            levels[i].adapt();
        }
    }

    /** Advances to the next nonzero coefficient within the block. / 블록 안에서 다음 0이 아닌 계수로 이동한다.
     * @param bits bounded band packet / 범위가 정해진 밴드 패킷
     * @param position first possible position / 첫 후보 위치
     * @param adjacent flag indicating zero skipped positions / 생략 위치가 없음을 나타내는 플래그
     * @return index of the next nonzero coefficient / 다음 0이 아닌 계수의 위치
     * @throws MediaException if a run exceeds the block or reads past the packet / 런이 블록을 넘거나 패킷 끝을 지나면 발생 */
    private static int advance(JpegXrBits bits, int position, int adjacent) throws MediaException {
        int maximum = 15 - position;
        // 마지막 위치를 넘거나 끝에서 0을 더 생략하는 기호는 구문 오류다.
        if (maximum < 0 || maximum == 0 && adjacent == 0) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: run exceeds coefficient block");
        }
        if (adjacent != 0) {
            return position;
        }
        if (maximum < 5) {
            int run = 1;
            // 짧은 런은 첫 1 또는 허용 길이에서 끝나는 단항 부호다.
            while (run < maximum && !bits.flag()) {
                run++;
            }
            return position + run;
        }
        int entry = RUN_CLASS[maximum] * 5 + LONG_RUN.read(bits);
        int extra = RUN_EXTRAS[entry];
        int run = RUN_BASE[entry] + (extra == 0 ? 0 : bits.read(extra));
        if (run > maximum) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: run exceeds coefficient block");
        }
        return position + run;
    }
}
