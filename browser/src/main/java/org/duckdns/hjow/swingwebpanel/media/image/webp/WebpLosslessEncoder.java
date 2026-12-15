package org.duckdns.hjow.swingwebpanel.media.image.webp;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Encodes an ARGB raster as lossless WebP with one prefix-code group and local backward references.
 * ARGB 래스터를 접두 부호 그룹 하나와 인접 화소의 역방향 참조를 사용하는 무손실 WebP로 인코딩한다.
 */
public final class WebpLosslessEncoder {

    /** Maximum VP8L image dimension. / VP8L 이미지의 최대 한 변 길이. */
    private static final int MAX_SIDE = 16384;
    /** Maximum length of one backward reference. / 역방향 참조 하나의 최대 길이. */
    private static final int MAX_RUN = 4096;
    /** Number of literal symbols before the run lengths. / 복사 길이 앞에 있는 리터럴 기호의 수. */
    private static final int LITERALS = 256;

    /** Source width in pixels. / 원본의 화소 너비. */
    private final int width;
    /** Source height in pixels. / 원본의 화소 높이. */
    private final int height;
    /** Non-premultiplied, row-major ARGB values. / 알파를 미리 곱하지 않은 행 우선 ARGB 값. */
    private final int[] pixels;
    /** Whether to also search the preceding row. / 앞 행의 참조도 찾을지 여부. */
    private final boolean useAbove;
    /** Used symbols for green and length, red, blue, alpha and distance. / 녹색과 길이, 빨강, 파랑, 알파, 거리별 사용 기호. */
    private final boolean[][] used = {new boolean[LITERALS + 24], new boolean[LITERALS], new boolean[LITERALS],
        new boolean[LITERALS], new boolean[40]};
    /** Whether the raster has transparent or translucent pixels. / 투명하거나 반투명한 화소가 있는지 여부. */
    private boolean alpha;

    /** Sets up the encoder for one image. / 이미지 하나의 인코더를 준비한다.
     * @param width pixel width / 화소 너비
     * @param height pixel height / 화소 높이
     * @param pixels ARGB pixels / ARGB 화소
     * @param quality compression effort from 0 to 1 / 0에서 1 사이의 압축 노력 */
    private WebpLosslessEncoder(int width, int height, int[] pixels, double quality) {
        this.width = width;
        this.height = height;
        this.pixels = pixels;
        this.useAbove = quality >= 0.5;
    }

    /** Encodes non-premultiplied ARGB pixels. / 알파를 미리 곱하지 않은 ARGB 화소를 인코딩한다.
     * @param width pixel width / 화소 너비
     * @param height pixel height / 화소 높이
     * @param pixels row-major ARGB pixels / 행 우선 ARGB 화소
     * @param quality compression effort from 0 to 1 / 0에서 1 사이의 압축 노력
     * @return RIFF WebP file / RIFF WebP 파일
     * @throws IOException for unrepresentable dimensions / 크기를 표현할 수 없으면 발생 */
    public static byte[] encode(int width, int height, int[] pixels, double quality) throws IOException {
        if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE || pixels.length != width * height) {
            throw new IOException("Invalid lossless WebP raster size");
        }
        return new WebpLosslessEncoder(width, height, pixels, quality).encode();
    }

    /** Writes the VP8L payload and RIFF wrapper. / VP8L 본문과 RIFF 헤더를 쓴다.
     * @return WebP file / WebP 파일
     * @throws IOException if writing fails / 쓰기 실패 시 발생 */
    private byte[] encode() throws IOException {
        visitPixels(null, null);
        used[4][0] = true; // 역방향 참조가 없어도 거리 트리가 하나 필요하다.
        Bits bits = new Bits();
        bits.put(0x2F, 8);
        bits.put(width - 1, 14);
        bits.put(height - 1, 14);
        bits.put(alpha ? 1 : 0, 1);
        bits.put(0, 6); // 버전, 변환, 색 캐시, 메타 부호 그룹 사용 여부를 모두 0으로 쓴다.
        Prefix[] trees = new Prefix[used.length];
        // 녹색과 길이, 빨강, 파랑, 알파, 거리 순서로 표를 쓴다.
        for (int i = 0; i < trees.length; i++) {
            trees[i] = new Prefix(used[i]);
            trees[i].writeTree(bits);
        }
        visitPixels(bits, trees);
        bits.finish();

        int size = bits.bytes.size();
        int padded = size + (size & 1);
        ByteArrayOutputStream file = new ByteArrayOutputStream(20 + padded);
        file.write(new byte[] {'R', 'I', 'F', 'F'});
        writeLe32(file, 12 + padded);
        file.write(new byte[] {'W', 'E', 'B', 'P', 'V', 'P', '8', 'L'});
        writeLe32(file, size);
        bits.bytes.writeTo(file);
        if ((size & 1) != 0) {
            file.write(0);
        }
        return file.toByteArray();
    }

    /** Emits a little-endian RIFF size. / RIFF 리틀 엔디언 크기를 쓴다.
     * @param out output / 출력
     * @param value 32-bit size / 32비트 크기 */
    private static void writeLe32(ByteArrayOutputStream out, int value) {
        // 낮은 바이트부터 쓴다.
        for (int shift = 0; shift < 32; shift += 8) {
            out.write(value >>> shift);
        }
    }

    /** Gathers the used symbols or writes them with the fitted tables. / 쓰이는 기호를 수집하거나 만들어진 표로 기호를 쓴다.
     * @param bits output or null to gather / 출력. 수집 시 null
     * @param trees coding tables during output / 출력 시 쓰는 부호 표 */
    private void visitPixels(Bits bits, Prefix[] trees) {
        // 같은 화소가 이어지면 직전 화소 또는 앞 행을 복사하고 나머지는 ARGB 리터럴로 쓴다.
        for (int i = 0; i < pixels.length;) {
            int limit = Math.min(pixels.length - i, MAX_RUN);
            int left = run(i, 1, limit);
            int above = useAbove && width > 1 ? run(i, width, limit) : 0;
            int length = Math.max(left, above);
            if (length >= 3) {
                int distanceSymbol = above > left ? 0 : 1;
                int prefix = lengthPrefix(length);
                symbol(bits, trees, 0, LITERALS + prefix);
                // 접두 기호 4 이상이면 길이의 나머지 비트를 추가한다.
                if (bits != null && prefix >= 4) {
                    int extra = (prefix - 2) >> 1;
                    bits.put(length - 1 - ((2 + (prefix & 1)) << extra), extra);
                }
                symbol(bits, trees, 4, distanceSymbol);
                i += length;
            } else {
                int argb = pixels[i++];
                alpha |= (argb >>> 24) != 255;
                symbol(bits, trees, 0, (argb >>> 8) & 255);
                symbol(bits, trees, 1, (argb >>> 16) & 255);
                symbol(bits, trees, 2, argb & 255);
                symbol(bits, trees, 3, argb >>> 24);
            }
        }
    }

    /** Counts pixels equal to the indicated backward reference. / 지정한 역방향 참조와 같은 화소를 센다.
     * @param index first pixel / 처음 화소
     * @param distance reference distance in pixels / 참조까지의 화소 수
     * @param limit maximum number to compare / 비교할 최대 화소 수
     * @return match length / 일치 길이 */
    private int run(int index, int distance, int limit) {
        if (index < distance) {
            return 0;
        }
        int match = 0;
        // 역참조 원본과 대상이 겹칠 때도 앞쪽 출력과 화소가 같아야 한다.
        while (match < limit && pixels[index + match] == pixels[index + match - distance]) {
            match++;
        }
        return match;
    }

    /** Calculates the VP8L prefix of a run length. / 복사 길이의 VP8L 접두 기호를 계산한다.
     * @param length run length, 1 through 4096 / 복사 길이 1~4096
     * @return prefix from 0 to 23 / 접두 값 0~23 */
    private static int lengthPrefix(int length) {
        int value = length - 1;
        if (value < 4) {
            return value;
        }
        int high = 31 - Integer.numberOfLeadingZeros(value);
        return (high << 1) + ((value >>> (high - 1)) & 1);
    }

    /** Records or emits one symbol in its alphabet. / 해당 알파벳에서 기호 하나를 기록하거나 출력한다.
     * @param bits bit output or null while gathering / 비트 출력. 수집 중 null
     * @param trees coding tables during output / 출력 시 부호 표
     * @param alphabet alphabet index / 알파벳 인덱스
     * @param symbol symbol / 기호 */
    private void symbol(Bits bits, Prefix[] trees, int alphabet, int symbol) {
        if (bits == null) {
            used[alphabet][symbol] = true;
        } else {
            trees[alphabet].write(bits, symbol);
        }
    }

    /** Packs VP8L fields least significant bit first. / VP8L 필드를 최하위 비트부터 담는다. */
    private static final class Bits {
        /** Encoded bytes. / 인코딩한 바이트. */
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        /** Accumulated low bits. / 모은 하위 비트. */
        private int pending;
        /** Number of bits in pending. / 모은 비트 수. */
        private int count;

        /** Adds a field in least-significant-bit order. / 필드를 최하위 비트부터 더한다.
         * @param value field value / 필드 값
         * @param length number of bits / 비트 수 */
        void put(int value, int length) {
            pending |= value << count;
            count += length;
            // 온전한 바이트를 먼저 출력한다.
            while (count >= 8) {
                bytes.write(pending);
                pending >>>= 8;
                count -= 8;
            }
        }

        /** Pads the final byte with zeroes. / 마지막 바이트를 0으로 채운다. */
        void finish() {
            if (count > 0) {
                bytes.write(pending);
            }
        }
    }

    /** Balanced canonical prefix code for the symbols present in one alphabet. / 한 알파벳에 등장한 기호의 균형 정규 접두 부호. */
    private static final class Prefix {
        /** Length by symbol, zero for missing symbols. / 기호별 길이. 없으면 0. */
        private final int[] lengths;
        /** Reversed canonical code by symbol. / 기호별 역순 정규 부호. */
        private final int[] codes;
        /** Number of present symbols. / 등장한 기호의 수. */
        private final int count;

        /** Computes a complete prefix tree without unused leaves. / 사용하지 않는 잎이 없는 완전한 접두 트리를 계산한다.
         * @param present alphabet membership / 알파벳을 이루는 기호 */
        Prefix(boolean[] present) {
            lengths = new int[present.length];
            codes = new int[present.length];
            int symbols = 0;
            // 등장한 기호의 수에 맞춰 두 인접 길이로 완전한 트리를 만든다.
            for (boolean use : present) {
                if (use) {
                    symbols++;
                }
            }
            count = symbols;
            int shortLength = Math.max(1, 31 - Integer.numberOfLeadingZeros(count));
            int shortCount = (1 << (shortLength + 1)) - count;
            int rank = 0;
            // 기호 번호 순으로 짧은 부호를 먼저 배정한다.
            for (int i = 0; i < present.length; i++) {
                if (present[i]) {
                    int length = rank < shortCount ? shortLength : shortLength + 1;
                    int canonical = rank < shortCount ? rank : rank + shortCount;
                    lengths[i] = length;
                    codes[i] = Integer.reverse(canonical) >>> (32 - length);
                    rank++;
                }
            }
        }

        /** Writes a symbol, using no bits for a one-leaf tree. / 기호를 쓰고 잎 하나인 트리는 비트를 쓰지 않는다.
         * @param bits output / 출력
         * @param symbol symbol / 기호 */
        void write(Bits bits, int symbol) {
            if (count > 1) {
                bits.put(codes[symbol], lengths[symbol]);
            }
        }

        /** Serializes a simple or normal VP8L prefix tree. / 단순형 또는 일반형 VP8L 접두 트리를 직렬화한다.
         * @param bits output / 출력 */
        void writeTree(Bits bits) {
            int first = -1;
            int last = -1;
            boolean[] metaSymbols = new boolean[19];
            // 단순 트리 후보와 부호 길이 알파벳을 모은다.
            for (int i = 0; i < lengths.length; i++) {
                metaSymbols[lengths[i]] = true;
                if (lengths[i] > 0) {
                    if (first < 0) {
                        first = i;
                    }
                    last = i;
                }
            }
            if (count <= 2 && last < LITERALS) {
                bits.put(1, 1);
                bits.put(count - 1, 1);
                bits.put(first > 1 ? 1 : 0, 1);
                bits.put(first, first > 1 ? 8 : 1);
                if (count == 2) {
                    bits.put(last, 8);
                }
                return;
            }
            Prefix meta = new Prefix(metaSymbols);
            int[] order = Vp8lDecoder.CODE_LENGTH_ORDER;
            int lengthCount = order.length;
            // 규격 순서의 끝에서 사용하지 않는 길이를 생략한다.
            while (lengthCount > 4 && !metaSymbols[order[lengthCount - 1]]) {
                lengthCount--;
            }
            bits.put(0, 1);
            bits.put(lengthCount - 4, 4);
            // 부호 길이를 읽기 위한 메타 트리를 쓴다.
            for (int i = 0; i < lengthCount; i++) {
                bits.put(meta.lengths[order[i]], 3);
            }
            bits.put(0, 1);
            // 반복 기호 없이 전체 알파벳의 길이를 순서대로 쓴다.
            for (int length : lengths) {
                meta.write(bits, length);
            }
        }
    }
}
