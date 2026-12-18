package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads JPEG XL entropy contexts and their hybrid unsigned integers.
 * <p>
 * JPEG XL 엔트로피 문맥과 혼합 부호 없는 정수를 읽는다.
 */
final class JpegXlEntropy {

    /** Maximum entropy cluster count. / 최대 엔트로피 군집 수. */
    private static final int CLUSTERS = 256;
    /** Prefix coding uses a 15-bit alphabet. / 접두 부호의 알파벳은 15비트이다. */
    private static final int PREFIX_BITS = 15;
    /** U32 choices for the first LZ77 length symbol. / 첫 LZ77 길이 기호의 U32 선택값. */
    private static final int[] LENGTH_TOKEN_BASES = {224, 512, 4096, 8};
    /** Widths for the first LZ77 length symbol. / 첫 LZ77 길이 기호의 U32 폭. */
    private static final int[] LENGTH_TOKEN_WIDTHS = {0, 0, 0, 15};
    /** U32 choices for the minimum LZ77 match length. / 최소 LZ77 일치 길이의 U32 선택값. */
    private static final int[] MIN_LENGTH_BASES = {3, 4, 5, 9};
    /** Widths for the minimum LZ77 match length. / 최소 LZ77 일치 길이의 U32 폭. */
    private static final int[] MIN_LENGTH_WIDTHS = {0, 0, 2, 8};

    /** Source reader positioned at the entropy section. / 엔트로피 영역에 위치한 원본 비트 리더. */
    private final JpegXlBits bits;
    /** Immutable metadata for this group or shared by several groups. / 그룹의 불변 메타데이터. 여러 그룹이 공유할 수도 있다. */
    private final Tables tables;
    /** One ANS state shared across all clusters. / 모든 군집에서 공유하는 ANS 상태. */
    private final JpegXlAns.State state;
    /** Match copying state when LZ77 is enabled. / LZ77을 사용할 때의 일치 복사 상태. */
    private final JpegXlLz77 lz;
    /** Attaches shared tables to a freshly initialized group state. / 공유 표를 새 그룹 상태에 연결한다. */
    private JpegXlEntropy(JpegXlBits bits, Tables tables, int rowWidth) throws MediaException {
        this.bits = bits;
        this.tables = tables;
        this.state = tables.ans == null ? null : new JpegXlAns.State(bits);
        this.lz = tables.lengths == null ? null : new JpegXlLz77(rowWidth);
    }

    /** Opens an entropy stream with the known number of contexts and optional row-distance width. / 문맥 수와 선택적인 행 거리 폭을 지정해 엔트로피 스트림을 연다. */
    static JpegXlEntropy read(JpegXlBits bits, int contexts, int rowWidth) throws MediaException {
        return readTables(bits, contexts).open(bits, rowWidth);
    }

    /** Reads reusable tables without consuming any group's initial entropy state. / 그룹의 처음 엔트로피 상태를 읽지 않고 재사용할 표를 읽는다. */
    static Tables readTables(JpegXlBits bits, int contexts) throws MediaException {
        if (contexts < 1) {
            throw new IllegalArgumentException("invalid entropy context dimensions");
        }
        return new Tables(bits, contexts, false);
    }

    /** Reads a fixed-width or entropy-coded context map. / 고정 폭 또는 엔트로피 부호화한 문맥 지도를 읽는다. */
    static int readMap(JpegXlBits bits, int[] map) throws MediaException {
        if (bits.read(1) != 0) {
            int width = (int) bits.read(2);
            for (int index = 0; index < map.length; index++) { // 고정 폭 군집 번호는 0비트일 수도 있다.
                map[index] = (int) bits.read(width);
            }
        } else {
            boolean moveToFront = bits.read(1) != 0;
            JpegXlEntropy stream = new Tables(bits, 1, map.length <= 2).open(bits, 0);
            for (int index = 0; index < map.length; index++) { // 문맥 지도의 기호는 최대 255다.
                long value = stream.value(0);
                if (value >= CLUSTERS) {
                    throw invalid("cluster out of range");
                }
                map[index] = (int) value;
            }
            stream.finish();
            if (moveToFront) {
                undoMoveToFront(map);
            }
        }
        boolean[] found = new boolean[CLUSTERS];
        int maximum = 0;
        for (int cluster : map) { // 실제로 사용하는 최대 군집과 사용 여부를 확인한다.
            found[cluster] = true;
            maximum = Math.max(maximum, cluster);
        }
        for (int cluster = 0; cluster < maximum; cluster++) { // 군집 번호는 0부터 빈자리 없이 이어져야 한다.
            if (!found[cluster]) {
                throw invalid("missing cluster in context map");
            }
        }
        return maximum + 1;
    }

    /** Restores original context numbers after the move-to-front transform. / 앞으로 이동 변환을 적용한 원래 문맥 번호를 복원한다. */
    private static void undoMoveToFront(int[] map) {
        int[] order = new int[CLUSTERS];
        for (int index = 0; index < CLUSTERS; index++) { // 최초에는 군집 번호 순서이다.
            order[index] = index;
        }
        // 각 값을 현재 순위의 군집 번호로 바꾸고 그 번호를 맨 앞으로 옮겨 MTF 변환을 되돌린다.
        for (int index = 0; index < map.length; index++) {
            int at = map[index];
            int selected = order[at];
            System.arraycopy(order, 0, order, 1, at);
            order[0] = selected;
            map[index] = selected;
        }
    }

    /** Reads an unsigned 32-bit integer in the requested context. / 요청한 문맥에서 부호 없는 32비트 정수를 읽는다. */
    long value(int context) throws MediaException {
        if (lz != null && lz.hasCopy()) {
            return lz.copy();
        }
        int cluster = tables.map[context];
        int token = token(cluster);
        if (token >= tables.lengthToken) {
            int distance = tables.map[tables.map.length - 1];
            long length = tables.lengths.decode(bits, token - tables.lengthToken) + tables.minimumLength;
            lz.start(length, tables.integers[distance].decode(bits, token(distance)));
            return lz.copy();
        }
        long value = tables.integers[cluster].decode(bits, token);
        if (lz != null) {
            lz.save(value);
        }
        return value;
    }

    /** Reads a token from the selected cluster. / 선택한 군집에서 토큰을 읽는다. */
    private int token(int cluster) throws MediaException {
        return tables.prefix == null ? tables.ans[cluster].symbol(state, bits) : tables.prefix[cluster].symbol(bits);
    }

    /** Checks the end state after reading the number of symbols requested by the caller. / 호출자가 요청한 기호를 읽은 뒤 종료 상태를 확인한다. */
    void finish() throws MediaException {
        if (state != null) {
            state.finish();
        }
    }

    /** Creates a diagnostic for malformed context and integer fields. / 손상된 문맥 및 정수 필드의 진단을 만든다. */
    private static MediaException invalid(String detail) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XL entropy: " + detail);
    }

    /** Immutable entropy tables that can initialize several independent streams. / 서로 독립인 스트림 여러 개를 초기화할 수 있는 불변 엔트로피 표. */
    static final class Tables {
        /** Cluster for each caller context, plus an optional distance context. / 각 호출 문맥의 군집 및 선택적인 거리 문맥. */
        private final int[] map;
        /** One hybrid integer configuration per cluster. / 군집별 혼합 정수 설정. */
        private final Hybrid[] integers;
        /** Prefix tables when prefix coding is selected. / 접두 부호를 선택했을 때의 표. */
        private final JpegXlHuffman[] prefix;
        /** ANS tables when ANS is selected. / ANS를 선택했을 때의 표. */
        private final JpegXlAns[] ans;
        /** Hybrid integer configuration for match length. / 일치 길이의 혼합 정수 설정. */
        private final Hybrid lengths;
        /** First symbol that starts a match. / 일치를 시작하는 첫 기호 값. */
        private final int lengthToken;
        /** Minimum match length. / 최소 일치 길이. */
        private final int minimumLength;

        /** Reads the description shared by one or more entropy streams. / 하나 이상의 엔트로피 스트림에서 공유하는 설명을 읽는다. */
        private Tables(JpegXlBits bits, int contexts, boolean rejectMatches) throws MediaException {
            boolean matches = bits.read(1) != 0;
            if (matches && rejectMatches) {
                throw invalid("recursive context map");
            }
            if (matches) {
                lengthToken = (int) bits.readU32(LENGTH_TOKEN_BASES, LENGTH_TOKEN_WIDTHS);
                minimumLength = (int) bits.readU32(MIN_LENGTH_BASES, MIN_LENGTH_WIDTHS);
                lengths = Hybrid.read(bits, 8);
            } else {
                lengthToken = Integer.MAX_VALUE;
                minimumLength = 0;
                lengths = null;
            }
            map = new int[contexts + (matches ? 1 : 0)];
            int clusters = map.length == 1 ? 1 : readMap(bits, map);
            boolean usePrefix = bits.read(1) != 0;
            int alphabetBits = usePrefix ? PREFIX_BITS : (int) bits.read(2) + 5;
            integers = new Hybrid[clusters];
            for (int cluster = 0; cluster < clusters; cluster++) { // 기호 표 앞에 군집별 정수 형식이 모여 있다.
                integers[cluster] = Hybrid.read(bits, alphabetBits);
            }
            if (usePrefix) {
                prefix = new JpegXlHuffman[clusters];
                int[] sizes = new int[clusters];
                for (int cluster = 0; cluster < clusters; cluster++) { // 모든 알파벳 크기를 트리보다 먼저 읽는다.
                    sizes[cluster] = 1 + JpegXlAns.readVariable(bits, 4);
                }
                // 읽어 둔 알파벳 크기에 맞춰 군집별 접두 부호표를 읽는다.
                for (int cluster = 0; cluster < clusters; cluster++) {
                    prefix[cluster] = JpegXlHuffman.read(bits, sizes[cluster]);
                }
                ans = null;
            } else {
                prefix = null;
                ans = new JpegXlAns[clusters];
                for (int cluster = 0; cluster < clusters; cluster++) { // ANS 상태 앞에 모든 히스토그램이 나온다.
                    ans[cluster] = JpegXlAns.read(bits, alphabetBits);
                }
            }
        }

        /** Creates independent coding state for a group using these tables. / 이 표를 사용하여 그룹의 독립적인 부호화 상태를 만든다. */
        JpegXlEntropy open(JpegXlBits bits, int rowWidth) throws MediaException {
            if (rowWidth < 0) {
                throw new IllegalArgumentException("invalid entropy row width");
            }
            return new JpegXlEntropy(bits, this, rowWidth);
        }
    }

    /** Token configuration for hybrid unsigned integers. / 혼합 부호 없는 정수의 토큰 설정. */
    private static final class Hybrid {
        /** Number of bits directly represented below the split. / 분할 기준 아래에서 직접 나타내는 비트 수. */
        private final int split;
        /** Number of high bits carried by an expanded token. / 확장 토큰이 보관하는 상위 비트 수. */
        private final int high;
        /** Number of low bits carried by an expanded token. / 확장 토큰이 보관하는 하위 비트 수. */
        private final int low;

        /** Stores the field widths of an integer configuration. / 정수 설정의 필드 폭을 보관한다. */
        private Hybrid(int split, int high, int low) {
            this.split = split;
            this.high = high;
            this.low = low;
        }

        /** Reads and validates a hybrid configuration. / 혼합 정수 설정을 읽고 검증한다. */
        static Hybrid read(JpegXlBits bits, int alphabetBits) throws MediaException {
            int split = (int) bits.read(width(alphabetBits));
            if (split > alphabetBits) {
                throw invalid("split exceeds alphabet");
            }
            if (split == alphabetBits) {
                return new Hybrid(split, 0, 0);
            }
            int high = (int) bits.read(width(split));
            if (high > split) {
                throw invalid("invalid high token width");
            }
            int low = (int) bits.read(width(split - high));
            if (high + low > split) {
                throw invalid("invalid low token width");
            }
            return new Hybrid(split, high, low);
        }

        /** Returns the bit width of an inclusive unsigned range. / 최대값을 포함하는 부호 없는 범위의 비트 폭을 돌려준다. */
        private static int width(int max) {
            return 32 - Integer.numberOfLeadingZeros(max);
        }

        /** Combines token bits with the additional mantissa bits in the stream. / 토큰 비트와 스트림의 추가 가수 비트를 합친다. */
        long decode(JpegXlBits bits, int token) throws MediaException {
            int limit = 1 << split;
            if (token < limit) {
                return token;
            }
            int exponent = split + ((token - limit) >> (high + low));
            if (exponent >= 32) {
                throw invalid("hybrid integer exceeds 32 bits");
            }
            int middle = exponent - high - low;
            int lowPart = token & ((1 << low) - 1);
            int highPart = (1 << high) | ((token >> low) & ((1 << high) - 1));
            return ((((long) highPart << middle) | bits.read(middle)) << low) | lowPart;
        }
    }
}
