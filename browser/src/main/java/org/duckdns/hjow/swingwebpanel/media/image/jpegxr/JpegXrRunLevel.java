package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Decodes the run and level pairs shared by one JPEG XR LP or HP band (T.832 §8.7.18.5).
 * T.832 8.7.18.5절에 따라 JPEG XR의 한 저역 또는 고역 밴드에서 공통 런과 수준 쌍을 해석한다. */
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
