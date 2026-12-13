package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Decodes canonical Huffman prefixes and signed JBIG2 integer ranges. / 정준 허프만 접두어와 부호 있는 JBIG2 정수 범위를 해석한다. */
final class PdfJbig2Huffman {
    /** Limit for user-supplied or generated table entries. / 사용자 제공 및 생성 표 항목의 한도. */
    static final int MAX_LINES = 8192;
    /** Limit for nodes in a single compiled prefix tree. / 컴파일한 접두어 트리 하나의 노드 수 한도. */
    private static final int MAX_NODES = 32768;
    /** Maximum prefix length expressible by an eight-bit prefix-size value. / 8비트 접두어 크기 값이 표현할 수 있는 최대 접두어 길이. */
    private static final int MAX_PREFIX = 255;
    /** First branch of the compiled table. / 컴파일한 표의 첫 분기. */
    private final Node root = new Node();
    /** Number of branches and leaves in this compiled prefix tree. / 컴파일한 접두어 트리의 분기와 말단 노드 수. */
    private final int nodeCount;
    /** Whether an assigned code represents an out-of-band value. / 할당 부호에 OOB를 나타내는 값이 있는지 여부. */
    final boolean hasOutOfBand;

    /** Assigns unique binary prefixes in field order within each length. / 각 길이에서 필드 순서대로 고유한 이진 접두어를 지정한다.
     * @param source line descriptions in the source order / 원본 순서의 행 정의
     * @param offset input address for diagnostics / 진단에 사용할 입력 주소
     * @throws PdfException on an invalid or excessive table / 잘못되었거나 한도를 초과한 표일 때
     */
    PdfJbig2Huffman(Line[] source, int offset) throws PdfException {
        if (source.length > MAX_LINES) {
            throw PdfLexer.limit("Too many PDF JBIG2 Huffman table lines", offset);
        }
        Line[] lines = source.clone();
        Arrays.sort(lines, new Comparator<Line>() {
            /** Orders by prefix length and leaves ties in their source order. / 접두어 길이 순으로 정렬하고 같은 길이는 원본 순서로 둔다.
             * @param left first table line / 첫 번째 표 행
             * @param right second table line / 두 번째 표 행
             * @return comparative prefix length order / 접두어 길이의 비교 순서
             */
            public int compare(Line left, Line right) {
                return left.prefix - right.prefix;
            }
        });
        BigInteger code = BigInteger.ZERO;
        int prior = 0;
        int nodes = 1;
        boolean outOfBand = false;
        // 같은 길이에서 순서대로 번호를 늘리고, 더 긴 접두어로 이동할 때 필요한 비트를 붙인다.
        for (Line line : lines) {
            if (line.prefix < 0 || line.prefix > MAX_PREFIX || line.suffix < 0 || line.suffix > 32) {
                throw PdfLexer.error("Invalid PDF JBIG2 Huffman code length", offset);
            }
            if (line.prefix == 0) {
                continue;
            }
            code = code.shiftLeft(line.prefix - prior);
            if (code.bitLength() > line.prefix) {
                throw PdfLexer.error("Oversubscribed PDF JBIG2 Huffman table", offset);
            }
            Node branch = root;
            // 큰 비트부터 검사해 이 접두어의 끝에 실제 범위 행을 둔다.
            for (int i = line.prefix - 1; i >= 0; i--) {
                boolean right = code.testBit(i);
                Node next = right ? branch.one : branch.zero;
                if (next == null) {
                    if (++nodes > MAX_NODES) {
                        throw PdfLexer.limit("PDF JBIG2 Huffman prefix tree exceeds its limit", offset);
                    }
                    next = new Node();
                    if (right) {
                        branch.one = next;
                    } else {
                        branch.zero = next;
                    }
                }
                branch = next;
            }
            branch.line = line;
            outOfBand |= line.base == PdfJbig2.OOB;
            code = code.add(BigInteger.ONE);
            prior = line.prefix;
        }
        if (prior == 0) {
            throw PdfLexer.error("Empty PDF JBIG2 Huffman table", offset);
        }
        nodeCount = nodes;
        hasOutOfBand = outOfBand;
    }

    /** Estimates retained heap space for a referenced user table. / 참조 사용자 표가 계속 사용하는 힙 공간을 추정한다.
     * @return allowance for the nodes and their range lines / 노드와 범위 행의 할당량
     */
    long retainedBytes() {
        return 48L * nodeCount;
    }

    /** Reads an embedded type 53 table with signed bounds and optional out-of-band code. / 부호 경계와 선택 OOB 부호를 가진 내장 유형 53 표를 읽는다.
     * @param input type 53 segment payload / 유형 53 세그먼트 본문
     * @return compiled canonical table / 컴파일한 정준 표
     * @throws IOException on malformed or excessive input, or cancellation / 잘못되었거나 과도한 입력 또는 중단 시
     */
    static PdfJbig2Huffman read(Cursor input) throws IOException {
        int start = input.position;
        int flags = (int) input.read(1);
        int prefixWidth = (flags >>> 1 & 7) + 1;
        int rangeWidth = (flags >>> 4 & 7) + 1;
        long low = (int) input.read(4);
        long high = (int) input.read(4);
        if ((flags & 128) != 0 || low >= high) {
            throw PdfLexer.error("Invalid PDF JBIG2 Huffman table bounds or flags", start);
        }
        PdfJbig2Bits bits = new PdfJbig2Bits(input);
        List<Line> lines = new ArrayList<Line>();
        long range = low;
        // 일반 범위를 먼저 읽는다. 각 범위는 명시한 길이의 2의 거듭제곱만큼 진행한다.
        while (range < high) {
            PdfInput.checkInterrupted();
            if (lines.size() >= MAX_LINES - 3) {
                throw PdfLexer.limit("Too many PDF JBIG2 Huffman table ranges", input.position);
            }
            int prefix = (int) bits.read(prefixWidth);
            int suffix = (int) bits.read(rangeWidth);
            if (suffix > 32) {
                throw PdfLexer.error("Invalid PDF JBIG2 Huffman range length", input.position);
            }
            lines.add(new Line(prefix, suffix, range, false));
            range += 1L << suffix;
        }
        lines.add(new Line((int) bits.read(prefixWidth), 32, low - 1, true));
        lines.add(new Line((int) bits.read(prefixWidth), 32, high, false));
        if ((flags & 1) != 0) {
            lines.add(new Line((int) bits.read(prefixWidth), 0, PdfJbig2.OOB, false));
        }
        bits.align();
        if (input.remaining() != 0) {
            throw PdfLexer.error("Extra bytes after PDF JBIG2 Huffman table", input.position);
        }
        return new PdfJbig2Huffman(lines.toArray(new Line[lines.size()]), start);
    }

    /** Reads one value by matching a prefix and applying that line's suffix range. / 접두어를 대조하고 해당 행의 접미 범위를 적용해 값 하나를 읽는다.
     * @param input current bit position / 현재 비트 위치
     * @return signed integer result or OOB / 부호 있는 정수 결과 또는 OOB
     * @throws PdfException on invalid or truncated code / 부호 오류 또는 잘림 시
     */
    long decode(PdfJbig2Bits input) throws PdfException {
        Node branch = root;
        // 접두어가 하나 정해질 때까지 트리에서 다음 비트에 해당하는 길로 이동한다.
        while (branch.line == null) {
            branch = input.bit() == 0 ? branch.zero : branch.one;
            if (branch == null) {
                throw PdfLexer.error("Unassigned PDF JBIG2 Huffman prefix", input.position());
            }
        }
        Line line = branch.line;
        long suffix = input.read(line.suffix);
        return line.base + (line.subtract ? -suffix : suffix);
    }

    /** Describes one prefix and its integer result or suffix range. / 접두어 하나와 정수 결과 또는 접미 범위를 설명한다. */
    static final class Line {
        /** Prefix length in bits. A zero-length line is not used. / 접두어 길이, 비트 단위. 길이 0의 행은 사용하지 않는다. */
        final int prefix;
        /** Number of bits for the variable part of a numeric code. / 정수 부호의 가변 부분에 쓰는 비트 수. */
        final int suffix;
        /** Range endpoint or out-of-band marker. / 범위 끝 값 또는 OOB 표식. */
        final long base;
        /** Whether to subtract the suffix for the lower unbounded range. / 하한 바깥 범위에서 접미 값을 뺄지 여부. */
        final boolean subtract;

        /** Sets the table range as written in the standard or custom payload. / 규격이나 사용자 본문에 적힌 표 범위를 지정한다.
         * @param prefix length of the canonical code / 정준 부호의 길이
         * @param suffix range size as a bit count / 비트 수로 나타낸 범위 크기
         * @param base lower or upper base of the range, or out-of-band / 범위의 아래 또는 위 기준값, 또는 OOB
         * @param subtract whether the range extends downwards / 범위가 아래로 뻗는지 여부
         */
        Line(int prefix, int suffix, long base, boolean subtract) {
            this.prefix = prefix;
            this.suffix = suffix;
            this.base = base;
            this.subtract = subtract;
        }
    }

    /** A branch or leaf in a compiled Huffman prefix tree. / 컴파일한 허프만 접두어 트리의 분기 또는 잎. */
    private static final class Node {
        /** Branch to take for the zero bit. / 0비트에서 이동할 분기. */
        Node zero;
        /** Branch to take for the one bit. / 1비트에서 이동할 분기. */
        Node one;
        /** Value rule when a complete prefix was recognized. / 완전한 접두어를 인식했을 때의 값 규칙. */
        Line line;

        /** Creates a branch before it is linked. / 연결하기 전의 분기를 만든다. */
        Node() {
        }
    }
}
