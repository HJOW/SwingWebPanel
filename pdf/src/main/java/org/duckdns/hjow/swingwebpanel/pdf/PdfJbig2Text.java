package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Arithmetic.IdentifierContext;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Arithmetic.IntegerContext;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Bitmap.Operation;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Page.Region;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Decodes and places JBIG2 symbols in the strips of a text region. / JBIG2 심벌을 해석하여 문자 영역의 띠 안에 배치한다. */
final class PdfJbig2Text {
    /** First S position Huffman table selections. / 첫 S 위치 허프만 표의 선택 값. */
    private static final int[] FIRST_S = {6, 7, -1, 0};
    /** S increment Huffman table selections. / S 증분 허프만 표의 선택 값. */
    private static final int[] DELTA_S = {8, 9, 10, 0};
    /** Strip delta Huffman table selections. / 띠 증분 허프만 표의 선택 값. */
    private static final int[] DELTA_T = {11, 12, 13, 0};

    /** Input with independent arithmetic statistics for each integer field. / 정수 필드마다 독립 산술 확률 상태를 쓰는 입력. */
    private final PdfJbig2Coding coding;
    /** First S Huffman table when selected. / 허프만 방식에서 첫 S의 표. */
    private final PdfJbig2Huffman firstSTable;
    /** S increment Huffman table when selected. / 허프만 방식에서 S 증분의 표. */
    private final PdfJbig2Huffman deltaSTable;
    /** Strip delta Huffman table when selected. / 허프만 방식에서 띠 증분의 표. */
    private final PdfJbig2Huffman deltaTTable;
    /** Canonical Huffman identifiers when selected. / 허프만 방식에서 정준 식별자 부호. */
    private final PdfJbig2Huffman identifierTable;
    /** Arithmetic statistics of the first S field. / 첫 S 필드의 산술 확률 상태. */
    private final IntegerContext firstS = new IntegerContext();
    /** Arithmetic statistics of the S increment field. / S 증분 필드의 산술 확률 상태. */
    private final IntegerContext deltaS = new IntegerContext();
    /** Arithmetic statistics of the strip delta field. / 띠 증분 필드의 산술 확률 상태. */
    private final IntegerContext deltaT = new IntegerContext();
    /** Arithmetic statistics of the in-strip T field. / 띠 안 T 필드의 산술 확률 상태. */
    private final IntegerContext insideT = new IntegerContext();
    /** Arithmetic probability tree for fixed-length identifiers. / 고정 길이 식별자의 산술 확률 트리. */
    private final IdentifierContext identifiers;

    /** Sets up the code inputs that remain active as strips are decoded. / 띠를 디코딩하는 동안 유지할 부호 입력을 설정한다.
     * @param coding active field input / 활성 필드 입력
     * @param firstSTable Huffman table for first S / 첫 S의 허프만 표
     * @param deltaSTable Huffman table for subsequent S increments / 후속 S 증분의 허프만 표
     * @param deltaTTable Huffman table for strip increments / 띠 증분의 허프만 표
     * @param identifierTable canonical symbol table for Huffman text / 허프만 문자의 정준 심벌 표
     * @param bits identifier width in arithmetic mode / 산술 방식의 식별자 너비
     * @throws PdfException on an invalid identifier width / 식별자 너비 오류 시
     */
    private PdfJbig2Text(PdfJbig2Coding coding, PdfJbig2Huffman firstSTable, PdfJbig2Huffman deltaSTable,
            PdfJbig2Huffman deltaTTable, PdfJbig2Huffman identifierTable, int bits) throws PdfException {
        this.coding = coding;
        this.firstSTable = firstSTable;
        this.deltaSTable = deltaSTable;
        this.deltaTTable = deltaTTable;
        this.identifierTable = identifierTable;
        identifiers = coding.bits == null ? new IdentifierContext(bits, coding.position()) : null;
    }

    /** Reads one standalone text region with its referenced symbol dictionaries. / 참조 심벌 사전으로 독립 문자 영역 하나를 읽는다.
     * @param input cursor after the region information / 영역 정보 다음의 커서
     * @param region target region's size and placement / 대상 영역의 치수와 배치
     * @param imports referenced symbol dictionaries in header order / 머리부 순서의 참조 심벌 사전
     * @param tables referenced user tables in header order / 머리부 순서의 참조 사용자 표
     * @param work shared resource allowance / 공유 자원 한도
     * @return the reconstructed text region bitmap / 복원한 문자 영역 비트맵
     * @throws IOException on malformed or excessive data or cancellation / 형식 오류·한도 초과 또는 작업 중단 시
     */
    static PdfJbig2Bitmap read(Cursor input, Region region, List<PdfJbig2SymbolDictionary> imports,
            List<PdfJbig2Huffman> tables, PdfJbig2Work work) throws IOException {
        int offset = input.position;
        int flags = (int) input.read(2);
        boolean huffman = (flags & 1) != 0;
        boolean refine = (flags & 2) != 0;
        int huffmanFlags = huffman ? (int) input.read(2) : 0;
        if (!refine && ((flags & 0x8000) != 0 || (huffmanFlags & 0x7fc0) != 0) || (huffmanFlags & 0x8000) != 0) {
            throw PdfLexer.error("Invalid PDF JBIG2 text region flags", offset);
        }
        if (refine) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF JBIG2 text symbol refinement");
        }
        long count = input.read(4);
        PdfJbig2Bitmap[] symbols = PdfJbig2SymbolDictionary.concatenate(imports, 0, work, offset);
        if (count != 0 && symbols.length == 0) {
            throw PdfLexer.error("Missing PDF JBIG2 text region symbols", offset);
        }
        PdfJbig2TableSelection selection = new PdfJbig2TableSelection(tables, offset);
        PdfJbig2Huffman firstS = huffman ? selection.choose(FIRST_S[huffmanFlags & 3]) : null;
        PdfJbig2Huffman deltaS = huffman ? selection.choose(DELTA_S[huffmanFlags >>> 2 & 3]) : null;
        PdfJbig2Huffman deltaT = huffman ? selection.choose(DELTA_T[huffmanFlags >>> 4 & 3]) : null;
        selection.finish();
        PdfJbig2Coding coding = new PdfJbig2Coding(input, huffman);
        PdfJbig2Huffman ids = huffman ? PdfJbig2SymbolCodes.read(coding.bits, symbols.length) : null;
        if (huffman && count != 0 && ids == null) {
            throw PdfLexer.error("Missing PDF JBIG2 text symbol ID codes", offset);
        }
        int bits = Integer.SIZE - Integer.numberOfLeadingZeros(Math.max(0, symbols.length - 1));
        PdfJbig2Text decoder = new PdfJbig2Text(coding, firstS, deltaS, deltaT, ids, bits);
        PdfJbig2Bitmap bitmap = decoder.render(region.width, region.height, flags, count, symbols, symbols.length, work);
        coding.finish();
        return bitmap;
    }

    /** Reconstructs one strip-based bitmap from the current position and probability state. / 현재 부호 위치와 확률 상태에서 띠 기반 비트맵 하나를 복원한다.
     * @param width region width / 영역 너비
     * @param height region height / 영역 높이
     * @param flags text layout flags / 문자 배치 플래그
     * @param count expected number of symbol instances / 기대 심벌 인스턴스 수
     * @param symbols available symbol bitmaps / 사용 가능한 심벌 비트맵
     * @param available number of leading symbols usable at this position / 현재 위치에서 사용할 수 있는 앞쪽 심벌 수
     * @param work shared resource allowance / 공유 자원 한도
     * @return reconstructed region bitmap / 복원한 영역 비트맵
     * @throws IOException on malformed strips, resource limits or cancellation / 띠 형식 오류·자원 한도 초과 또는 작업 중단 시
     */
    private PdfJbig2Bitmap render(int width, int height, int flags, long count, PdfJbig2Bitmap[] symbols, int available,
            PdfJbig2Work work) throws IOException {
        int offset = coding.position();
        work.reserve((long) width * height + 16 * count, offset);
        PdfJbig2Bitmap bitmap = new PdfJbig2Bitmap(width, height, (flags & 512) != 0);
        Operation op = Operation.fromCode(flags >>> 7 & 3, offset);
        int logStrips = flags >>> 2 & 3;
        int strips = 1 << logStrips;
        int sOffset = (short) (flags << 1) >> 11;
        boolean transposed = (flags & 64) != 0;
        boolean right = (flags & 32) != 0;
        boolean bottom = (flags & 16) == 0;
        // 첫 T 값은 부호를 뒤집고 이후 띠 높이만큼 이동해 각 띠의 원점을 구한다.
        long t = -(coding.required(deltaTTable, deltaT) * strips);
        long start = 0;
        long instances = 0;
        // 선언한 심벌을 모두 배치할 때까지 새 띠의 시작점과 인스턴스를 읽는다.
        while (instances < count) {
            t += coding.required(deltaTTable, deltaT) * strips;
            start += coding.required(firstSTable, firstS);
            long s = start;
            // 각 띠는 최소 한 심벌을 포함하며, 다음 S 증분의 OOB에서 끝난다.
            for (;;) {
                PdfInput.checkInterrupted();
                long inside = 0;
                if (logStrips != 0) {
                    inside = coding.bits == null ? coding.required(null, insideT) : coding.bits.read(logStrips);
                    if (inside < 0 || inside >= strips) {
                        throw PdfLexer.error("Invalid PDF JBIG2 text in-strip coordinate", coding.position());
                    }
                }
                long id = coding.bits == null ? identifiers.decode(coding.mq) : identifierTable.decode(coding.bits);
                if (id < 0 || id >= available) {
                    throw PdfLexer.error("Invalid PDF JBIG2 text symbol ID", coding.position());
                }
                PdfJbig2Bitmap symbol = symbols[(int) id];
                long cross = t + inside;
                long x = transposed ? cross - (right ? symbol.width - 1 : 0) : s;
                long y = transposed ? s : cross - (bottom ? symbol.height - 1 : 0);
                long span = Math.min(width, x + symbol.width) - Math.max(0, x);
                long rows = Math.min(height, y + symbol.height) - Math.max(0, y);
                if (span > 0 && rows > 0) {
                    work.reserve(span * rows, offset);
                    bitmap.combine(symbol, x, y, op);
                }
                instances++;
                long delta = coding.integer(deltaSTable, deltaS);
                if (delta == PdfJbig2.OOB) {
                    break;
                }
                if (instances == count) {
                    throw PdfLexer.error("Too many PDF JBIG2 text symbol instances", coding.position());
                }
                // 진행 축에서는 앞 심벌의 끝을 기준으로 다음 심벌의 시작을 계산한다.
                s += (transposed ? symbol.height : symbol.width) - 1L + delta + sOffset;
            }
        }
        return bitmap;
    }
}
