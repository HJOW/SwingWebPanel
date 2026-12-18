package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Wire tables from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads a JPEG XL ANS distribution and uses it to advance a shared entropy state.
 * <p>
 * JPEG XL ANS 분포를 읽고 그 분포로 공유 엔트로피 상태를 전진시킨다.
 */
final class JpegXlAns {

    /** Each distribution contains this many slots. / 각 분포에 들어가는 슬롯 수. */
    private static final int PRECISION = 12;
    /** Number of slots in one distribution. / 분포의 슬롯 개수. */
    private static final int TOTAL = 1 << PRECISION;
    /** Fixed code mapping by length and low bits, in wire order. / 전송 순서의 길이와 하위 비트별 고정 부호 대응. */
    private static final int[][] LOG_COUNTS = {
        {}, {}, {}, {10, -1, 7, -1, 6, 8, 9, -1},
        {-1, -1, -1, 3, -1, -1, -1, 5, -1, 4, -1, 1, -1, -1, -1, 2}
    };
    /** Required final ANS state. / 필수 ANS 종료 상태. */
    static final long SIGNATURE = 0x130000L;

    /** Size of each alias bucket, measured in bits. / 각 별칭 버킷 크기의 비트 수. */
    private final int bucketBits;
    /** Original normalized frequencies. / 정규화한 원래 빈도. */
    private final int[] frequencies;
    /** Number of retained slots for each bucket's own symbol. / 버킷 자체의 기호를 위해 남은 슬롯 수. */
    private final int[] kept;
    /** Donor symbol used by each partially filled bucket. / 덜 찬 각 버킷에 슬롯을 제공한 기호. */
    private final int[] donor;
    /** First offset in the borrowed range of each bucket. / 각 버킷이 빌린 범위의 첫 기호 오프셋. */
    private final int[] donorOffset;
    /** Single nonzero-frequency symbol, if any. / 빈도가 0이 아닌 기호 하나만 있으면 그 번호. */
    private final int singleton;

    /** Partitions normalized slots into wire-order alias buckets. / 정규화한 슬롯을 전송 순서에 맞춰 별칭 버킷으로 나눈다. */
    private JpegXlAns(int[] counts, int alphabetBits) throws MediaException {
        int size = 1 << alphabetBits;
        int width = TOTAL / size;
        bucketBits = PRECISION - alphabetBits;
        frequencies = Arrays.copyOf(counts, size);
        kept = frequencies.clone();
        donor = new int[size];
        donorOffset = new int[size];
        int[] need = new int[size];
        int[] spare = new int[size];
        int needLength = 0;
        int spareLength = 0;
        int single = -1;
        for (int bucket = 0; bucket < size; bucket++) {
            // 버킷 번호 순으로 쌓고 뒤에서부터 빌려주는 순서를 고정한다.
            int count = frequencies[bucket];
            if (count == TOTAL) {
                single = bucket;
            }
            if (count < width) {
                need[needLength++] = bucket;
            } else if (count > width) {
                spare[spareLength++] = bucket;
            }
        }
        singleton = single;
        if (singleton >= 0) {
            return;
        }
        // 남는 칸을 가진 버킷이 모자란 버킷을 채우도록 짝지어 별칭 표를 만든다.
        while (spareLength > 0) {
            if (needLength == 0) {
                throw invalid("unbalanced histogram");
            }
            int to = need[--needLength];
            int from = spare[--spareLength];
            // 제공하는 기호의 끝 범위에서 가져온다. 남은 범위는 다시 분류한다.
            kept[from] -= width - kept[to];
            donor[to] = from;
            donorOffset[to] = kept[from];
            if (kept[from] < width) {
                need[needLength++] = from;
            } else if (kept[from] > width) {
                spare[spareLength++] = from;
            }
        }
        if (needLength != 0) {
            throw invalid("incomplete histogram");
        }
    }

    /** Reads simple, uniformly distributed, or variable-count histograms. / 단순, 균일 또는 가변 빈도 히스토그램을 읽는다. */
    static JpegXlAns read(JpegXlBits bits, int alphabetBits) throws MediaException {
        int limit = 1 << alphabetBits;
        int[] frequencies;
        if (bits.read(1) != 0) {
            frequencies = readSimple(bits, limit);
        } else if (bits.read(1) != 0) {
            int length = readVariable(bits, 3) + 1;
            if (length > limit) {
                throw invalid("flat histogram exceeds alphabet");
            }
            frequencies = new int[length];
            // 나머지 슬롯을 첫 기호들부터 한 자리씩 배정한다.
            for (int index = 0; index < length; index++) {
                frequencies[index] = TOTAL / length + (index < TOTAL % length ? 1 : 0);
            }
        } else {
            frequencies = readGeneral(bits, limit);
        }
        return new JpegXlAns(frequencies, alphabetBits);
    }

    /** Reads the histogram specialization with one or two symbols. / 기호가 한두 개일 때 사용하는 히스토그램을 읽는다. */
    private static int[] readSimple(JpegXlBits bits, int limit) throws MediaException {
        boolean two = bits.read(1) != 0;
        int first = readVariable(bits, 3);
        int second = two ? readVariable(bits, 3) : first;
        int length = Math.max(first, second) + 1;
        if (length > limit || (two && first == second)) {
            throw invalid("invalid simple histogram symbols");
        }
        int[] counts = new int[length];
        counts[first] = two ? (int) bits.read(PRECISION) : TOTAL;
        if (two) {
            counts[second] = TOTAL - counts[first];
        }
        return counts;
    }

    /** Reads count widths and their mantissas and restores the implied largest count. / 빈도 크기와 가수를 읽고 암시된 최대 빈도를 복원한다. */
    private static int[] readGeneral(JpegXlBits bits, int limit) throws MediaException {
        int exponent = 0;
        while (exponent < 3 && bits.read(1) != 0) { // 가수 정밀도 선택기의 단항 접두사를 읽는다.
            exponent++;
        }
        int precision = (1 << exponent) - 1 + (int) bits.read(exponent);
        int length = readVariable(bits, 3) + 3;
        if (precision > PRECISION + 1 || length > limit) {
            throw invalid("general histogram exceeds bounds");
        }
        int[] logs = new int[length];
        int[] runs = new int[length];
        int maximum = -1;
        int implied = -1;
        for (int index = 0; index < length;) {
            int log = readLog(bits);
            // 반복 부호는 바로 앞의 빈도 전체를 복사한다.
            if (log == PRECISION + 1) {
                int run = readVariable(bits, 3) + 4;
                if (run > length - index) {
                    throw invalid("histogram run exceeds alphabet");
                }
                runs[index] = run;
                index += run;
            } else {
                logs[index] = log;
                if (log > maximum) {
                    maximum = log;
                    implied = index;
                }
                index++;
            }
        }
        if (implied < 0) {
            throw invalid("missing implied count");
        }
        int[] counts = new int[length];
        int total = 0;
        // 반복 구간은 앞 빈도를 복제하고 나머지는 로그 값과 추가 비트로 실제 빈도를 복원한다.
        for (int index = 0; index < length;) {
            int run = runs[index];
            if (run != 0) {
                int count = index == 0 ? 0 : counts[index - 1];
                Arrays.fill(counts, index, index + run, count);
                total += run * count;
                index += run;
            } else {
                int log = logs[index] - 1;
                if (index != implied && log >= 0) {
                    int width = Math.max(0, Math.min(log, precision - ((PRECISION - log) >> 1)));
                    counts[index] = (1 << log) + ((int) bits.read(width) << (log - width));
                    total += counts[index];
                }
                index++;
            }
        }
        if (total >= TOTAL) {
            throw invalid("invalid implied count");
        }
        counts[implied] = TOTAL - total;
        return counts;
    }

    /** Reads a log count or repetition marker from the fixed wire code. / 고정 전송 부호에서 로그 빈도 또는 반복 부호를 읽는다. */
    private static int readLog(JpegXlBits bits) throws MediaException {
        int code = (int) bits.read(3);
        int value = LOG_COUNTS[3][code];
        if (value >= 0) {
            return value;
        }
        code |= (int) bits.read(1) << 3;
        value = LOG_COUNTS[4][code];
        if (value >= 0) {
            return value;
        }
        if (bits.read(1) != 0) {
            return 0;
        }
        if (bits.read(1) != 0) {
            return PRECISION - 1;
        }
        return PRECISION + (int) bits.read(1);
    }

    /** Reads the small unsigned integer used by entropy alphabets. / 엔트로피 알파벳에서 쓰는 작은 부호 없는 정수를 읽는다. */
    static int readVariable(JpegXlBits bits, int lengthBits) throws MediaException {
        if (bits.read(1) == 0) {
            return 0;
        }
        int width = (int) bits.read(lengthBits);
        return (1 << width) + (int) bits.read(width);
    }

    /** A mutable 32-bit entropy state shared by all ANS distributions in one stream. / 스트림 하나의 ANS 분포들이 공유하는 32비트 상태. */
    static final class State {
        /** Current unsigned state stored as a Java long. / Java long으로 보관한 현재 부호 없는 상태. */
        long value;

        /** Reads the initial 32-bit ANS state. / 처음 32비트 ANS 상태를 읽는다. */
        State(JpegXlBits bits) throws MediaException {
            value = bits.read(32);
        }

        /** Validates the terminal signature. / 종료 서명을 검증한다. */
        void finish() throws MediaException {
            if (value != SIGNATURE) {
                throw invalid("invalid terminal state");
            }
        }
    }

    /** Reads the next symbol and refills the state only when it falls below 16 bits. / 기호를 읽고 상태가 16비트 미만이 될 때만 채운다. */
    int symbol(State state, JpegXlBits bits) throws MediaException {
        if (singleton >= 0) {
            // 단일 기호의 전체 슬롯은 원래 순서와 같다.
            if (state.value < 65536) {
                state.value = (state.value << 16) | bits.read(16);
            }
            return singleton;
        }
        int slot = (int) state.value & (TOTAL - 1);
        int bucket = slot >> bucketBits;
        int offset = slot - (bucket << bucketBits);
        int symbol = bucket;
        if (offset >= kept[bucket]) {
            symbol = donor[bucket];
            offset += donorOffset[bucket] - kept[bucket];
        }
        state.value = frequencies[symbol] * (state.value >>> PRECISION) + offset;
        if (state.value < 65536) {
            state.value = (state.value << 16) | bits.read(16);
        }
        return symbol;
    }

    /** Creates a diagnostic for malformed entropy data. / 잘못된 엔트로피 자료의 진단을 만든다. */
    private static MediaException invalid(String detail) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XL ANS: " + detail);
    }
}
