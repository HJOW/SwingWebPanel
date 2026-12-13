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
    /** Delta table selections for refinement dimensions and offsets. / 개선 치수와 변위 증분 표의 선택 값. */
    private static final int[] DELTA_REFINEMENT = {14, 15, -1, 0};
    /** One-row strips, top-left reference and OR composition in symbol aggregations. / 심벌 집계의 한 행 띠, 왼쪽 위 참조, OR 합성. */
    private static final int AGGREGATE_LAYOUT = 16;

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
    /** Width of fixed Huffman identifiers used when a dictionary aggregates symbols. / 사전이 심벌을 집계할 때 고정 허프만 식별자의 너비. */
    private final int fixedIdentifierBits;
    /** Optional per-instance refinement coding and statistics. / 인스턴스별 선택 개선 부호와 확률 상태. */
    private final Refinements refinements;

    /** Sets up the code inputs that remain active as strips are decoded. / 띠를 디코딩하는 동안 유지할 부호 입력을 설정한다.
     * @param coding active field input / 활성 필드 입력
     * @param firstSTable Huffman table for first S / 첫 S의 허프만 표
     * @param deltaSTable Huffman table for subsequent S increments / 후속 S 증분의 허프만 표
     * @param deltaTTable Huffman table for strip increments / 띠 증분의 허프만 표
     * @param identifierTable canonical symbol table for Huffman text / 허프만 문자의 정준 심벌 표
     * @param bits fixed identifier width before the Huffman minimum / 허프만 최솟값 적용 전의 고정 식별자 너비
     * @param refinements optional symbol refinement reader / 선택 심벌 개선 리더
     * @throws PdfException on an invalid identifier width / 식별자 너비 오류 시
     */
    private PdfJbig2Text(PdfJbig2Coding coding, PdfJbig2Huffman firstSTable, PdfJbig2Huffman deltaSTable,
            PdfJbig2Huffman deltaTTable, PdfJbig2Huffman identifierTable, int bits, Refinements refinements) throws PdfException {
        this.coding = coding;
        this.firstSTable = firstSTable;
        this.deltaSTable = deltaSTable;
        this.deltaTTable = deltaTTable;
        this.identifierTable = identifierTable;
        identifiers = coding.bits == null ? new IdentifierContext(bits, coding.position()) : null;
        fixedIdentifierBits = Math.max(1, bits);
        this.refinements = refinements;
    }

    /** Creates the shared strip and refinement contexts for all aggregates in one dictionary. / 사전 하나의 모든 집계에 공유할 띠 및 개선 문맥을 만든다.
     * @param coding active dictionary field input / 활성 사전 필드 입력
     * @param template dictionary refinement template / 사전 개선 템플릿
     * @param states dictionary refinement probabilities / 사전 개선 확률
     * @param count imported and new symbol count used for the fixed identifier width / 고정 식별자 너비에 사용하는 가져온 및 새 심벌 수
     * @return aggregate-mode text decoder / 집계 방식 문자 디코더
     * @throws PdfException on an invalid Huffman table or identifier width / 허프만 표 또는 식별자 너비 오류 시
     */
    static PdfJbig2Text forAggregate(PdfJbig2Coding coding, PdfJbig2Refinement template, byte[] states, int count) throws PdfException {
        boolean huffman = coding.bits != null;
        int bits = Integer.SIZE - Integer.numberOfLeadingZeros(Math.max(0, count - 1));
        PdfJbig2Huffman offsetTable = huffman ? PdfJbig2HuffmanTables.get(15) : null;
        PdfJbig2Huffman sizeTable = huffman ? PdfJbig2HuffmanTables.get(1) : null;
        PdfJbig2Huffman[] deltas = {offsetTable, offsetTable, offsetTable, offsetTable};
        Refinements refinements = new Refinements(template, states, deltas, sizeTable);
        return new PdfJbig2Text(coding, huffman ? PdfJbig2HuffmanTables.get(6) : null,
                huffman ? PdfJbig2HuffmanTables.get(8) : null, huffman ? PdfJbig2HuffmanTables.get(11) : null,
                null, bits, refinements);
    }

    /** Reconstructs a dictionary symbol from one refinement or a placement strip with multiple symbols. / 단일 개선 또는 여러 심벌의 배치 띠에서 사전 심벌을 복원한다.
     * @param width declared width of the result / 선언한 결과 너비
     * @param height declared height of the result / 선언한 결과 높이
     * @param count number of participating symbol instances / 참여하는 심벌 인스턴스 수
     * @param symbols ordered symbol inputs / 순서대로 나열한 심벌 입력
     * @param available number of earlier inputs available at this point / 이 위치에서 사용할 수 있는 이전 입력 수
     * @param work shared decoding allowance / 공유 디코딩 작업 한도
     * @return new symbol bitmap / 새 심벌 비트맵
     * @throws IOException on malformed fields, unavailable sources, resource limits or cancellation / 필드 오류·참조 불가·자원 한도 초과 또는 작업 중단 시
     */
    PdfJbig2Bitmap aggregate(int width, int height, long count, PdfJbig2Bitmap[] symbols, int available,
            PdfJbig2Work work) throws IOException {
        if (count <= 0 || available == 0) {
            throw PdfLexer.error("Invalid PDF JBIG2 symbol aggregate instance count or reference", coding.position());
        }
        // 인스턴스 하나일 때는 배치 및 개선 표시를 읽지 않고 사전에 지정된 결과 크기를 적용한다.
        if (count == 1) {
            return refinements.single(coding, symbol(symbols, available), width, height, work);
        }
        return render(width, height, AGGREGATE_LAYOUT, count, symbols, available, work);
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
        PdfJbig2Refinement refinement = refine ? PdfJbig2Refinement.read(input, flags >>> 15, false) : null;
        long count = input.read(4);
        PdfJbig2Bitmap[] symbols = PdfJbig2SymbolDictionary.concatenate(imports, 0, work, offset);
        if (count != 0 && symbols.length == 0) {
            throw PdfLexer.error("Missing PDF JBIG2 text region symbols", offset);
        }
        PdfJbig2TableSelection selection = new PdfJbig2TableSelection(tables, offset);
        PdfJbig2Huffman firstS = huffman ? selection.choose(FIRST_S[huffmanFlags & 3], false) : null;
        PdfJbig2Huffman deltaS = huffman ? selection.choose(DELTA_S[huffmanFlags >>> 2 & 3], true) : null;
        PdfJbig2Huffman deltaT = huffman ? selection.choose(DELTA_T[huffmanFlags >>> 4 & 3], false) : null;
        Refinements refinements = null;
        if (refinement != null) {
            PdfJbig2Huffman[] deltas = new PdfJbig2Huffman[4];
            // 사용자 표는 너비, 높이, 가로 변위, 세로 변위 순서로 선택한다.
            for (int i = 0; huffman && i < deltas.length; i++) {
                deltas[i] = selection.choose(DELTA_REFINEMENT[huffmanFlags >>> (6 + 2 * i) & 3], false);
            }
            PdfJbig2Huffman size = huffman ? selection.choose((huffmanFlags & 0x4000) == 0 ? 1 : 0, false) : null;
            refinements = new Refinements(refinement, refinement.newContexts(), deltas, size);
        }
        selection.finish();
        PdfJbig2Coding coding = new PdfJbig2Coding(input, huffman);
        PdfJbig2Huffman ids = huffman ? PdfJbig2SymbolCodes.read(coding.bits, symbols.length) : null;
        if (huffman && count != 0 && ids == null) {
            throw PdfLexer.error("Missing PDF JBIG2 text symbol ID codes", offset);
        }
        int bits = Integer.SIZE - Integer.numberOfLeadingZeros(Math.max(0, symbols.length - 1));
        PdfJbig2Text decoder = new PdfJbig2Text(coding, firstS, deltaS, deltaT, ids, bits, refinements);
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
                PdfJbig2Bitmap symbol = symbol(symbols, available);
                if (refinements != null) {
                    symbol = refinements.read(coding, symbol, work);
                }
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

    /** Reads and resolves a symbol ID in the original dictionary order. / 원래 사전 순서의 심벌 ID를 해석하고 연결한다.
     * @param symbols full symbol array / 전체 심벌 배열
     * @param available number of symbols already defined / 이미 정의한 심벌 수
     * @return referenced bitmap / 참조 비트맵
     * @throws PdfException on an unavailable ID or invalid symbol code / 사용할 수 없는 ID 또는 심벌 부호 오류 시
     */
    private PdfJbig2Bitmap symbol(PdfJbig2Bitmap[] symbols, int available) throws PdfException {
        long id;
        if (coding.bits == null) {
            id = identifiers.decode(coding.mq);
        } else if (identifierTable != null) {
            id = identifierTable.decode(coding.bits);
        } else {
            id = coding.bits.read(fixedIdentifierBits);
        }
        if (id < 0 || id >= available) {
            throw PdfLexer.error("Invalid PDF JBIG2 text symbol ID", coding.position());
        }
        return symbols[(int) id];
    }

    /** Decodes optional symbol instance refinements while carrying probability state across instances. / 인스턴스 사이의 확률 상태를 유지하며 선택 심벌 인스턴스 개선을 해석한다. */
    private static final class Refinements {
        /** Template used when an instance has a refinement. / 인스턴스에 개선이 있는 경우의 템플릿. */
        private final PdfJbig2Refinement template;
        /** Refinement bitmap probabilities shared across the coded instances. / 부호화 인스턴스들이 공유하는 개선 비트맵 확률. */
        private final byte[] states;
        /** Huffman tables for width, height and horizontal and vertical offsets. / 너비·높이·가로 및 세로 변위의 허프만 표. */
        private final PdfJbig2Huffman[] deltas;
        /** Huffman table for the bounded arithmetic member length. / 한정 산술 멤버 길이의 허프만 표. */
        private final PdfJbig2Huffman sizeTable;
        /** Arithmetic context of the one-bit refinement indicator. / 1비트 개선 표시의 산술 문맥. */
        private final IntegerContext indicator = new IntegerContext();
        /** Arithmetic contexts for width, height and horizontal and vertical offsets. / 너비·높이·가로 및 세로 변위의 산술 문맥. */
        private final IntegerContext[] dimensions = {new IntegerContext(), new IntegerContext(), new IntegerContext(), new IntegerContext()};

        /** Sets up the template, bitmap state and integer tables. / 템플릿, 비트맵 상태 및 정수 표를 설정한다.
         * @param template refinement template / 개선 템플릿
         * @param states reset or inherited bitmap probabilities / 초기화하거나 상속받은 비트맵 확률
         * @param deltas four Huffman tables for the signed fields / 부호 있는 필드의 허프만 표 네 개
         * @param sizeTable Huffman refinement member size table / 허프만 개선 멤버 크기 표
         */
        Refinements(PdfJbig2Refinement template, byte[] states, PdfJbig2Huffman[] deltas, PdfJbig2Huffman sizeTable) {
            this.template = template;
            this.states = states;
            this.deltas = deltas;
            this.sizeTable = sizeTable;
        }

        /** Reads an instance decision and returns the base symbol or a reconstructed bitmap. / 인스턴스 결정을 읽고 기본 심벌 또는 복원한 비트맵을 반환한다.
         * @param coding active text field input / 활성 문자 필드 입력
         * @param reference base symbol / 기본 심벌
         * @param work shared decoding allowance / 공유 디코딩 작업 한도
         * @return base or refined symbol / 기본 또는 개선한 심벌
         * @throws IOException on invalid fields, bitmap limits or cancellation / 필드 오류·비트맵 한도 초과 또는 작업 중단 시
         */
        PdfJbig2Bitmap read(PdfJbig2Coding coding, PdfJbig2Bitmap reference, PdfJbig2Work work) throws IOException {
            long refine = coding.bits == null ? coding.required(null, indicator) : coding.bits.bit();
            if (refine == 0) {
                return reference;
            }
            if (refine != 1) {
                throw PdfLexer.error("Invalid PDF JBIG2 symbol refinement decision", coding.position());
            }
            long dw = coding.required(deltas[0], dimensions[0]);
            long dh = coding.required(deltas[1], dimensions[1]);
            int width = PdfJbig2Bitmap.dimension(reference.width + dw, coding.position());
            int height = PdfJbig2Bitmap.dimension(reference.height + dh, coding.position());
            // 중심 이동은 음수 치수 차도 아래로 나눈 다음 원래 축의 변위를 더한다.
            long dx = (dw >> 1) + coding.required(deltas[2], dimensions[2]);
            long dy = (dh >> 1) + coding.required(deltas[3], dimensions[3]);
            return template.decodeSymbol(coding, states, reference, width, height, dx, dy, sizeTable, work);
        }

        /** Reads the explicit offsets of the single-instance dictionary form. / 단일 인스턴스 사전 형식의 명시 변위를 읽는다.
         * @param coding active dictionary coding input / 활성 사전 부호 입력
         * @param reference symbol to refine / 개선할 심벌
         * @param width declared result width / 선언한 결과 너비
         * @param height declared result height / 선언한 결과 높이
         * @param work shared decoding allowance / 공유 디코딩 작업 한도
         * @return new refined symbol / 새로 개선한 심벌
         * @throws IOException on invalid fields, bitmap limits or cancellation / 필드 오류·비트맵 한도 초과 또는 작업 중단 시
         */
        PdfJbig2Bitmap single(PdfJbig2Coding coding, PdfJbig2Bitmap reference, int width, int height,
                PdfJbig2Work work) throws IOException {
            long dx = coding.required(deltas[2], dimensions[2]);
            long dy = coding.required(deltas[3], dimensions[3]);
            return template.decodeSymbol(coding, states, reference, width, height, dx, dy, sizeTable, work);
        }
    }
}
