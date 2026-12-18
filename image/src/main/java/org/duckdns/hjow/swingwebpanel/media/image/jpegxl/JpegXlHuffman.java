package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Wire tables from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads JPEG XL prefix code descriptions and decodes canonical codewords.
 * <p>
 * JPEG XL 접두 부호 설명을 읽고 정준 코드워드로 기호를 복호한다.
 */
final class JpegXlHuffman {

    /** Order of symbols in a code-length alphabet. / 코드 길이 알파벳의 기호 순서. */
    private static final int[] LENGTH_ORDER = {1, 2, 3, 4, 0, 5, 17, 6, 16, 7, 8, 9, 10, 11, 12, 13, 14, 15};
    /** Maximum number of bits in a symbol. / 기호 하나의 최대 비트 수. */
    private static final int MAX_LENGTH = 15;

    /** Singleton symbol, or -1 for a tree with bit-consuming branches. / 단일 기호 또는 분기를 읽는 트리일 때 -1. */
    private final int singleton;
    /** Number of codewords at each length. / 각 길이에 속한 코드워드 수. */
    private final int[] counts;
    /** Starting canonical codeword for each length. / 각 길이의 첫 정준 코드워드. */
    private final int[] first;
    /** Starting index in the sorted alphabet for each length. / 길이별 정렬 알파벳의 첫 인덱스. */
    private final int[] start;
    /** Symbols sorted by length and then by value. / 길이, 기호 값 순으로 정렬한 기호. */
    private final int[] symbols;

    /** Creates a prefix code that reads no bits per symbol. / 기호 복호 시 비트를 읽지 않는 접두 부호를 만든다. */
    private JpegXlHuffman(int symbol) {
        singleton = symbol;
        counts = null;
        first = null;
        start = null;
        symbols = null;
    }

    /** Builds and checks the canonical code for an alphabet. / 알파벳의 정준 코드 표를 만들고 검증한다. */
    private JpegXlHuffman(int[] lengths) throws MediaException {
        singleton = -1;
        counts = new int[MAX_LENGTH + 1];
        first = new int[MAX_LENGTH + 1];
        start = new int[MAX_LENGTH + 1];
        int used = 0;
        // 길이가 0인 기호는 접두 트리에 속하지 않는다.
        for (int length : lengths) {
            if (length > 0) {
                counts[length]++;
                used++;
            }
        }
        int index = 0;
        for (int length = 1; length <= MAX_LENGTH; length++) {
            // 짧은 코드 뒤의 미사용 접두사부터 다음 깊이를 배정한다.
            first[length] = (first[length - 1] + counts[length - 1]) << 1;
            if (first[length] + counts[length] > 1 << length) {
                throw invalid("oversubscribed code tree");
            }
            start[length] = index;
            index += counts[length];
        }
        if (first[MAX_LENGTH] + counts[MAX_LENGTH] != 1 << MAX_LENGTH) {
            throw invalid("incomplete code tree");
        }
        symbols = new int[used];
        int[] next = start.clone();
        // 기호 번호 순으로 훑어 부호 길이별 구간에 채워 정준 순서를 만든다.
        for (int symbol = 0; symbol < lengths.length; symbol++) {
            int length = lengths[symbol];
            if (length != 0) {
                symbols[next[length]++] = symbol;
            }
        }
    }

    /** Reads one tree description for a known alphabet size. / 알파벳 크기가 주어졌을 때 트리 설명 하나를 읽는다. */
    static JpegXlHuffman read(JpegXlBits bits, int alphabetSize) throws MediaException {
        if (alphabetSize < 1 || alphabetSize > 1 << MAX_LENGTH) {
            throw invalid("invalid alphabet size");
        }
        // 암시적 알파벳에는 트리 설명도 없다.
        if (alphabetSize == 1) {
            return new JpegXlHuffman(0);
        }
        int selector = (int) bits.read(2);
        if (selector == 1) {
            return readSimple(bits, alphabetSize);
        }
        return new JpegXlHuffman(readLengths(bits, selector, alphabetSize));
    }

    /** Reads one of the fixed shapes with up to four leaves. / 잎이 네 개 이하인 고정 트리 모양을 읽는다. */
    private static JpegXlHuffman readSimple(JpegXlBits bits, int alphabetSize) throws MediaException {
        int count = (int) bits.read(2) + 1;
        int width = 32 - Integer.numberOfLeadingZeros(alphabetSize - 1);
        int[] values = new int[count];
        int[] lengths = new int[alphabetSize];
        for (int index = 0; index < count; index++) {
            // 부호가 표시하는 기호는 알파벳에 존재하고 한 번씩만 나타나야 한다.
            int symbol = (int) bits.read(width);
            if (symbol >= alphabetSize || lengths[symbol] != 0) {
                throw invalid("invalid simple tree symbol");
            }
            values[index] = symbol;
            lengths[symbol] = 2;
        }
        if (count == 1) {
            return new JpegXlHuffman(values[0]);
        }
        // 같은 길이의 기호는 전송 순서와 무관하게 표준 기호 순서를 사용한다.
        if (count == 2) {
            lengths[values[0]] = 1;
            lengths[values[1]] = 1;
        } else if (count == 3) {
            lengths[values[0]] = 1;
        } else if (bits.read(1) != 0) {
            lengths[values[0]] = 1;
            lengths[values[2]] = 3;
            lengths[values[3]] = 3;
        }
        return new JpegXlHuffman(lengths);
    }

    /** Decodes the code-length alphabet and expands its run markers. / 코드 길이 알파벳을 읽고 반복 표시를 펼친다. */
    private static int[] readLengths(JpegXlBits bits, int skip, int alphabetSize) throws MediaException {
        int[] descriptor = new int[LENGTH_ORDER.length];
        int remaining = 32;
        int defined = 0;
        int only = -1;
        // 정해진 전송 순서로 길이 부호의 길이를 읽으며 남은 부호 공간을 줄인다.
        for (int index = skip; index < LENGTH_ORDER.length && remaining > 0; index++) {
            int length = readDescriptorLength(bits);
            int symbol = LENGTH_ORDER[index];
            descriptor[symbol] = length;
            if (length != 0) {
                remaining -= 32 >> length;
                defined++;
                only = symbol;
            }
        }
        if (defined != 1 && remaining != 0) {
            throw invalid("invalid code length alphabet");
        }
        JpegXlHuffman lengthCode = defined == 1 ? new JpegXlHuffman(only) : new JpegXlHuffman(descriptor);
        int[] lengths = new int[alphabetSize];
        int index = 0;
        int capacity = 1 << MAX_LENGTH;
        int previousNonzero = 8;
        int lastRunLength = -1;
        int previousRun = 0;
        // 부호 공간이 다 찰 때까지 반복 지시를 포함한 기호별 부호 길이를 해석한다.
        while (index < alphabetSize && capacity > 0) {
            int symbol = lengthCode.symbol(bits);
            int length = symbol;
            int copies = 1;
            // 16은 마지막 비영 길이, 17은 0을 반복한다. 이어진 반복은 이전 길이를 확장한다.
            if (symbol >= 16) {
                length = symbol == 16 ? previousNonzero : 0;
                int extra = symbol - 14;
                int oldRun = lastRunLength == length ? previousRun : 0;
                int prefix = oldRun == 0 ? 0 : (oldRun - 2) << extra;
                previousRun = prefix + (int) bits.read(extra) + 3;
                copies = previousRun - oldRun;
                lastRunLength = length;
            } else {
                previousRun = 0;
                if (length > 0) {
                    previousNonzero = length;
                }
            }
            if (copies > alphabetSize - index) {
                throw invalid("code length run beyond alphabet");
            }
            Arrays.fill(lengths, index, index + copies, length);
            index += copies;
            if (length != 0) {
                capacity -= copies * (1 << (MAX_LENGTH - length));
            }
        }
        if (capacity != 0) {
            throw invalid("invalid prefix code lengths");
        }
        return lengths;
    }

    /** Reads a descriptor length from the six fixed wire codewords. / 여섯 고정 전송 코드워드로 기술자 길이 하나를 읽는다. */
    private static int readDescriptorLength(JpegXlBits bits) throws MediaException {
        switch ((int) bits.read(2)) { // 00, 10, 01은 두 비트에서 끝나며 11만 확장한다.
        case 0: return 0;
        case 1: return 4;
        case 2: return 3;
        default:
            if (bits.read(1) == 0) {
                return 2;
            }
            return bits.read(1) == 0 ? 1 : 5;
        }
    }

    /** Reads the next symbol using exactly the number of bits in its codeword. / 코드워드 길이만큼 비트를 읽어 기호를 돌려준다. */
    int symbol(JpegXlBits bits) throws MediaException {
        if (singleton >= 0) {
            return singleton;
        }
        int code = 0;
        // 코드워드의 첫 비트부터 정준 범위에 대응할 때까지 한 비트씩 늘린다.
        for (int length = 1; length <= MAX_LENGTH; length++) {
            code = (code << 1) | (int) bits.read(1);
            int relative = code - first[length];
            if (relative >= 0 && relative < counts[length]) {
                return symbols[start[length] + relative];
            }
        }
        throw invalid("unassigned codeword");
    }

    /** Creates a corruption diagnostic for a prefix code. / 접두 부호 손상 진단을 만든다. */
    private static MediaException invalid(String detail) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XL prefix code: " + detail);
    }
}
