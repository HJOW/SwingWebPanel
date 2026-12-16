package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** A JPEG XR variable-length code table and its tile-local adaptation state (T.832 §8.8).
 * T.832 8.8절의 JPEG XR 가변 길이 부호 표와 타일별 적응 상태. */
final class JpegXrVlc {
    /** Number of bits in the longest code. / 가장 긴 코드의 비트 수. */
    private final int depth;
    /** Binary prefix tree with symbol-plus-one at each leaf. / 잎에 기호 값에 1을 더해 저장하는 이진 접두 트리. */
    private final int[] leaves;
    /** Prefix encoded with a leading length marker, by symbol. / 기호마다 길이 표지를 앞에 넣은 접두 코드. */
    private final int[] prefixes;

    /** Builds a prefix table from bit strings ordered by the decoded symbol. / 해석할 기호 순서로 놓인 비트 문자열에서 접두 표를 만든다.
     * @param codes binary prefix for each symbol / 기호마다 배정한 이진 접두 코드 */
    JpegXrVlc(String... codes) {
        int max = 0;
        // 가장 긴 코드 길이에 맞춰 트리의 크기를 정한다.
        for (String code : codes) {
            max = Math.max(max, code.length());
        }
        depth = max;
        leaves = new int[1 << (depth + 1)];
        prefixes = new int[codes.length];
        // 첫 비트 앞에 1을 붙여 길이가 다른 접두 코드의 위치를 구분한다.
        for (int symbol = 0; symbol < codes.length; symbol++) {
            String code = codes[symbol];
            int prefix = (1 << code.length()) | Integer.parseInt(code, 2);
            leaves[prefix] = symbol + 1;
            prefixes[symbol] = prefix;
        }
    }

    /** Reads one coded symbol without consuming bits beyond the prefix. / 접두 코드 뒤쪽 비트는 남기고 기호 하나를 읽는다.
     * @param bits bounded packet input / 범위가 정해진 패킷 입력
     * @return symbol index from the table / 표 안 기호의 인덱스
     * @throws MediaException for an invalid or truncated prefix / 잘못되거나 잘린 접두 코드면 발생 */
    int read(JpegXrBits bits) throws MediaException {
        int node = 1;
        // 한 비트씩 내려가서 처음 만나는 잎의 기호를 반환한다.
        for (int i = 0; i < depth; i++) {
            node = (node << 1) | bits.read(1);
            if (leaves[node] != 0) {
                return leaves[node] - 1;
            }
        }
        throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: unknown variable-length prefix");
    }

    /** Writes a code using this table's prefix for the symbol. / 표에서 기호의 접두 부호를 찾아 쓴다.
     * @param bits output packet / 출력 패킷
     * @param symbol symbol to encode / 부호화할 기호 */
    void write(JpegXrBitWriter bits, int symbol) {
        int prefix = prefixes[symbol];
        bits.write(prefix, 31 - Integer.numberOfLeadingZeros(prefix));
    }

    /** A mutable symbol context with two or more candidate tables. / 후보 표 두 개 이상을 가진 가변 기호 문맥. */
    static final class Adaptive {
        /** Candidate tables in adaptation order. / 적응 순서대로 나열한 후보 표. */
        private final JpegXrVlc[] tables;
        /** Per-symbol changes for each pair of adjacent tables. / 인접 표 쌍마다 정한 기호별 변화량. */
        private final int[][] deltas;
        /** Current table number. / 현재 표의 번호. */
        private int table;
        /** Accumulated preference for switching to the lower table number. / 표 번호 감소를 결정하는 누적값. */
        private int lower;
        /** Accumulated preference for switching to the higher table number. / 표 번호 증가를 결정하는 누적값. */
        private int higher;

        /** Starts an adaptive table with the standard initial index. / 규격의 초기 번호로 적응 표를 시작한다.
         * @param tables candidate code tables / 후보 접두 부호 표들
         * @param deltas differences between adjacent tables / 인접 표 사이의 변화량 */
        Adaptive(JpegXrVlc[] tables, int[][] deltas) {
            this.tables = tables;
            this.deltas = deltas;
            table = tables.length == 2 ? 0 : 1;
        }

        /** Reads a symbol and accumulates the table selection statistics. / 기호 하나를 읽고 표 선택 통계를 누적한다.
         * @param bits packet input / 패킷 입력
         * @return decoded symbol / 읽은 기호
         * @throws MediaException for malformed packet input / 패킷 입력이 손상되면 발생 */
        int read(JpegXrBits bits) throws MediaException {
            int symbol = tables[table].read(bits);
            record(symbol);
            return symbol;
        }

        /** Writes a symbol and accumulates the table selection statistics. / 기호 하나를 쓰고 표 선택 통계를 누적한다.
         * @param bits packet output / 패킷 출력
         * @param symbol symbol to encode / 부호화할 기호 */
        void write(JpegXrBitWriter bits, int symbol) {
            tables[table].write(bits, symbol);
            record(symbol);
        }

        /** Updates the discrimination statistics shared by the reader and writer. / 읽기와 쓰기가 공유하는 판별 통계를 갱신한다.
         * @param symbol coded symbol / 부호화 기호 */
        private void record(int symbol) {
            lower += deltas[Math.max(0, table - 1)][symbol];
            higher += deltas[Math.min(deltas.length - 1, table)][symbol];
        }

        /** Selects the table for the next adaptation interval. / 다음 적응 구간에서 사용할 표를 선택한다. */
        void adapt() {
            int next = table;
            // 감소 조건을 먼저 확인하고 표의 양 끝에서는 가능한 방향만 선택한다.
            if (lower < -8 && table != 0) {
                next--;
            } else if (higher > 8 && table < tables.length - 1) {
                next++;
            }
            if (next != table) {
                table = next;
                lower = 0;
                higher = 0;
            } else {
                lower = Math.max(-64, Math.min(64, lower));
                higher = Math.max(-64, Math.min(64, higher));
            }
        }
    }

    /** Adaptive two-table absolute coefficient magnitudes (T.832 §§8.7.13 and 8.7.14.5). / T.832 8.7.13·8.7.14.5절의 두 표 적응 절대 계수 크기. */
    static final class Levels {
        /** Prefix tables of the absolute-level symbol. / 절대 수준 기호의 접두 표. */
        private static final JpegXrVlc[] TABLES = {
                new JpegXrVlc("01", "10", "11", "001", "0001", "00000", "00001"),
                new JpegXrVlc("1", "01", "001", "0001", "00001", "000000", "000001")
        };
        /** Difference between the two code tables by symbol. / 기호에 따른 두 접두 표의 변화량. */
        private static final int[][] DELTAS = { { 1, 0, -1, -1, -1, -1, -1 } };
        /** Base magnitude for each ordinary symbol. / 일반 기호별 계수 크기의 기본값. */
        private static final int[] BASE = { 2, 3, 4, 6, 10, 14 };
        /** Extra magnitude bits for each ordinary symbol. / 일반 기호별 계수 크기의 추가 비트 수. */
        private static final int[] EXTRAS = { 0, 0, 1, 2, 2, 2 };

        /** Absolute-level symbol context. / 절대 수준 기호의 문맥. */
        private final Adaptive symbols = new Adaptive(TABLES, DELTAS);

        /** Reads a coefficient magnitude and accumulates the symbol statistic. / 계수 크기를 읽고 기호 통계를 누적한다.
         * @param bits packet input / 패킷 입력
         * @return decoded magnitude including the syntax bias / 구문의 편향을 포함한 계수 크기
         * @throws MediaException for malformed packet input / 패킷 입력이 손상되면 발생 */
        int read(JpegXrBits bits) throws MediaException {
            int index = symbols.read(bits);
            if (index < BASE.length) {
                int extra = EXTRAS[index];
                return BASE[index] + (extra == 0 ? 0 : bits.read(extra));
            }
            int width = bits.read(4) + 4;
            // 이스케이프 길이가 각 최대값에 도달할 때에만 확장 비트를 읽는다.
            if (width == 19) {
                width += bits.read(2);
                if (width == 22) {
                    width += bits.read(3);
                }
            }
            return 2 + (1 << width) + bits.read(width);
        }

        /** Writes a coefficient magnitude including the syntax bias. / 구문의 편향을 포함한 계수 크기를 쓴다.
         * @param bits packet output / 패킷 출력
         * @param value magnitude including the syntax bias / 편향이 포함된 크기 */
        void write(JpegXrBitWriter bits, int value) {
            // 짧은 일반 수준의 구간으로 나타낼 수 있는 값에는 접두 부호와 나머지 비트만 쓴다.
            for (int i = 0; i < BASE.length; i++) {
                int residual = value - BASE[i];
                if (residual >= 0 && residual < (1 << EXTRAS[i])) {
                    symbols.write(bits, i);
                    bits.write(residual, EXTRAS[i]);
                    return;
                }
            }
            symbols.write(bits, BASE.length);
            int residual = value - 2;
            int width = 31 - Integer.numberOfLeadingZeros(residual);
            bits.write(Math.min(width, 19) - 4, 4);
            // 네 비트 길이 표지가 최대값이면 길이를 연장한다.
            if (width >= 19) {
                bits.write(Math.min(width, 22) - 19, 2);
                if (width >= 22) {
                    bits.write(width - 22, 3);
                }
            }
            bits.write(residual, width);
        }

        /** Updates the absolute-level table at an adaptation boundary. / 적응 경계에서 절대 수준 표를 갱신한다. */
        void adapt() {
            symbols.adapt();
        }
    }
}
