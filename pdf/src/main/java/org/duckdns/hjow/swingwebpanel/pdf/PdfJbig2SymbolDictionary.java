package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Arithmetic.IntegerContext;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Decodes T.88 dictionaries of imported, newly coded and exported symbols. / 가져온 심벌과 새로 부호화한 심벌 및 내보낸 심벌의 T.88 사전을 해석한다. */
final class PdfJbig2SymbolDictionary {
    /** Maximum combined symbols available to a single symbol consumer. / 심벌 소비 작업 하나에 제공할 최대 전체 심벌 수. */
    private static final int MAX_SYMBOLS = 65536;
    /** Exported symbols in their original concatenated order. / 원래 연결 순서로 내보낸 심벌. */
    final PdfJbig2Bitmap[] symbols;
    /** Saved bitmap arithmetic statistics and their configuration, if retained. / 보관한 비트맵 산술 확률 상태와 설정. */
    private final SavedContext saved;

    /** Records the reusable results of a dictionary. / 다시 쓸 수 있는 사전 결과를 기록한다.
     * @param symbols exported symbols / 내보낸 심벌
     * @param saved saved bitmap statistics or null / 저장한 비트맵 확률 상태 또는 null
     */
    private PdfJbig2SymbolDictionary(PdfJbig2Bitmap[] symbols, SavedContext saved) {
        this.symbols = symbols;
        this.saved = saved;
    }

    /** Reads a dictionary segment with the indicated imports and Huffman table references. / 지정한 가져오기 및 허프만 표 참조로 사전 세그먼트를 읽는다.
     * @param input complete symbol dictionary data / 완전한 심벌 사전 데이터
     * @param imports referred symbol dictionaries in header order / 머리부 순서의 참조 심벌 사전
     * @param tables referred user tables in header order / 머리부 순서의 참조 사용자 표
     * @param work shared bitmap work budget / 공유 비트맵 작업 한도
     * @return exported symbols and optional saved context / 내보낸 심벌과 선택 저장 문맥
     * @throws IOException on malformed or excessive input or cancellation / 입력 오류·한도 초과 또는 작업 중단 시
     */
    static PdfJbig2SymbolDictionary read(Cursor input, List<PdfJbig2SymbolDictionary> imports,
            List<PdfJbig2Huffman> tables, PdfJbig2Work work) throws IOException {
        int offset = input.position;
        int flags = (int) input.read(2);
        boolean huffman = (flags & 1) != 0;
        boolean aggregate = (flags & 2) != 0;
        int template = flags >>> 10 & 3;
        if ((flags & 0xe000) != 0 || !huffman && (flags & 0xfc) != 0
                || !aggregate && (flags & 0x1080) != 0 || huffman && (template != 0 || !aggregate && (flags & 0x300) != 0)) {
            throw PdfLexer.error("Invalid PDF JBIG2 symbol dictionary flags", offset);
        }
        int adaptiveOffset = input.position;
        PdfJbig2Generic generic = huffman ? null : PdfJbig2Generic.read(input, template, false);
        PdfJbig2Refinement refinement = aggregate ? PdfJbig2Refinement.read(input, flags >>> 12 & 1, false) : null;
        byte[] locations = (flags & 0x300) == 0 ? null : Arrays.copyOfRange(input.bytes, adaptiveOffset, input.position);
        int exported = symbolCount(input.read(4), offset);
        int added = symbolCount(input.read(4), offset);
        PdfJbig2Bitmap[] all = concatenate(imports, added, work, offset);
        int firstNew = all.length - added;
        if (exported > all.length) {
            throw PdfLexer.error("PDF JBIG2 symbol export count exceeds its dictionary", offset);
        }
        // 허프만 방식은 선택 순서대로 사용자 표를 소비한다. 산술 방식은 별도 표를 참조할 수 없다.
        PdfJbig2TableSelection selection = new PdfJbig2TableSelection(tables, offset);
        int[] heightChoices = {4, 5, -1, 0};
        int[] widthChoices = {2, 3, -1, 0};
        PdfJbig2Huffman deltaHeight = huffman ? selection.choose(heightChoices[flags >>> 2 & 3], false) : null;
        PdfJbig2Huffman deltaWidth = huffman ? selection.choose(widthChoices[flags >>> 4 & 3], true) : null;
        PdfJbig2Huffman bitmapSize = huffman ? selection.choose((flags & 64) == 0 ? 1 : 0, false) : null;
        PdfJbig2Huffman aggregateCount = huffman && aggregate ? selection.choose((flags & 128) == 0 ? 1 : 0, false) : null;
        selection.finish();
        byte[] states = generic == null ? null : generic.newContexts();
        byte[] refinementStates = refinement == null ? null : refinement.newContexts();
        int modes = flags & 0x1c03;
        // 상속은 마지막 참조 사전에서 부호 방식, 템플릿과 적응 점이 같은 경우에만 허용한다.
        if ((flags & 256) != 0) {
            SavedContext prior = imports.isEmpty() ? null : imports.get(imports.size() - 1).saved;
            if (prior == null || prior.modes != modes || !Arrays.equals(prior.locations, locations)) {
                throw PdfLexer.error("Missing or incompatible PDF JBIG2 symbol dictionary bitmap context", offset);
            }
            prior.restore(states, refinementStates);
        }
        PdfJbig2Coding coding = new PdfJbig2Coding(input, huffman);
        PdfJbig2Text text = aggregate ? PdfJbig2Text.forAggregate(coding, refinement, refinementStates, all.length) : null;
        decodeClasses(coding, all, firstNew, generic, states, deltaHeight, deltaWidth, bitmapSize, text, aggregateCount, work);
        PdfJbig2Bitmap[] results = exports(coding, all, exported, work);
        coding.finish();
        if ((flags & 512) != 0) {
            long size = 64L + locations.length + (states == null ? 0 : states.length)
                    + (refinementStates == null ? 0 : refinementStates.length);
            work.reserveSymbols(size, offset);
            return new PdfJbig2SymbolDictionary(results, new SavedContext(modes, locations, states, refinementStates));
        }
        return new PdfJbig2SymbolDictionary(results, null);
    }

    /** Joins imports in reference order and reserves trailing slots for local symbols. / 참조 순서로 사전을 연결하고 뒤에 현지 심벌 공간을 마련한다.
     * @param imports referred dictionaries / 참조 사전
     * @param added slots needed for new symbols / 새 심벌에 필요한 칸 수
     * @param work shared resource allowance / 공유 자원 한도
     * @param offset input address for diagnostics / 진단에 사용할 원본 위치
     * @return ordered imports followed by unfilled slots / 순서대로 가져온 심벌과 뒤이어 비어 있는 칸
     * @throws PdfException if the total number of symbols or allocation exceeds its limit / 총 심벌 수나 할당량이 제한을 초과할 때
     */
    static PdfJbig2Bitmap[] concatenate(List<PdfJbig2SymbolDictionary> imports, int added, PdfJbig2Work work,
            int offset) throws PdfException {
        int count = added;
        // 할당하기 전에 가져온 심벌 수와 새 심벌 수의 합을 제한한다.
        for (PdfJbig2SymbolDictionary dictionary : imports) {
            count = symbolCount((long) count + dictionary.symbols.length, offset);
        }
        work.reserveSymbols(8L * count, offset);
        PdfJbig2Bitmap[] all = new PdfJbig2Bitmap[count];
        int index = 0;
        // 각 사전의 내보내기 배열을 머리부에 기록한 순서로 붙인다.
        for (PdfJbig2SymbolDictionary dictionary : imports) {
            System.arraycopy(dictionary.symbols, 0, all, index, dictionary.symbols.length);
            index += dictionary.symbols.length;
        }
        return all;
    }

    /** Checks a symbol count before it becomes an array size. / 심벌 수를 배열 크기로 쓰기 전에 확인한다.
     * @param count unsigned declared symbol count / 선언한 부호 없는 심벌 수
     * @param offset source offset for diagnostics / 진단 원본 위치
     * @return bounded count / 범위를 제한한 수
     * @throws PdfException when the count exceeds the symbol limit / 개수가 심벌 한도를 초과할 때
     */
    private static int symbolCount(long count, int offset) throws PdfException {
        if (count > MAX_SYMBOLS) {
            throw PdfLexer.limit("Too many PDF JBIG2 symbols", offset);
        }
        return (int) count;
    }

    /** Reads height classes and creates each locally defined symbol. / 높이 등급을 읽어 새로 정의한 심벌을 각각 만든다.
     * @param coding interleaved dictionary input / 여러 필드를 섞어 저장한 사전 입력
     * @param symbols imported symbols followed by new symbol slots / 가져온 심벌 뒤에 이어지는 새 심벌 칸
     * @param next index of the first new symbol / 첫 새 심벌의 색인
     * @param generic arithmetic bitmap template or null for a collective Huffman bitmap / 산술 비트맵 템플릿, 공동 허프만 비트맵이면 null
     * @param states generic arithmetic probability state / 일반 산술 확률 상태
     * @param deltaHeight Huffman table for class height changes / 등급 높이 변화의 허프만 표
     * @param deltaWidth Huffman table for symbol width changes / 심벌 너비 변화의 허프만 표
     * @param bitmapSize Huffman table for collective bitmap size / 공동 비트맵 크기의 허프만 표
     * @param aggregates text decoder for refinement or aggregate bitmaps, if enabled / 활성화했을 경우 개선·집계 비트맵의 문자 디코더
     * @param aggregateCount Huffman table for the instance count when aggregating / 집계 인스턴스 수의 허프만 표
     * @param work shared decoding work allowance / 공유 디코딩 작업 한도
     * @throws IOException on invalid bitmaps or exceeded limits or cancellation / 비트맵 오류·한도 초과 또는 작업 중단 시
     */
    private static void decodeClasses(PdfJbig2Coding coding, PdfJbig2Bitmap[] symbols, int next, PdfJbig2Generic generic,
            byte[] states, PdfJbig2Huffman deltaHeight, PdfJbig2Huffman deltaWidth, PdfJbig2Huffman bitmapSize,
            PdfJbig2Text aggregates, PdfJbig2Huffman aggregateCount, PdfJbig2Work work) throws IOException {
        IntegerContext heights = new IntegerContext();
        IntegerContext widths = new IntegerContext();
        IntegerContext instances = new IntegerContext();
        int height = 0;
        boolean collective = coding.bits != null && aggregates == null;
        int[] widthsInClass = collective ? new int[symbols.length - next] : null;
        int classes = 0;
        // 높이 등급 하나당 높이 증분을 읽은 뒤 OOB가 나올 때까지 너비 증분을 해석한다.
        while (next < symbols.length) {
            PdfInput.checkInterrupted();
            int offset = coding.position();
            if (++classes > MAX_SYMBOLS) {
                throw PdfLexer.limit("Too many PDF JBIG2 symbol height classes", offset);
            }
            height = PdfJbig2Bitmap.dimension(height + coding.required(deltaHeight, heights), offset);
            int width = 0;
            int total = 0;
            int first = next;
            // 산술 사전은 너비 다음 비트맵을 읽고 허프만 사전은 공동 비트맵을 위해 위치를 모은다.
            for (long delta = coding.integer(deltaWidth, widths); delta != PdfJbig2.OOB; delta = coding.integer(deltaWidth, widths)) {
                if (next == symbols.length) {
                    throw PdfLexer.error("Too many PDF JBIG2 symbols in a height class", coding.position());
                }
                width = PdfJbig2Bitmap.dimension(width + delta, coding.position());
                work.reserve((width + 1L) * height + 1, offset);
                work.reserveSymbols(64 + PdfJbig2Bitmap.packedSize(width, height), offset);
                if (collective) {
                    widthsInClass[next - first] = width;
                    total = PdfJbig2Bitmap.dimension((long) total + width, offset);
                } else if (aggregates != null) {
                    long count = coding.required(aggregateCount, instances);
                    symbols[next] = aggregates.aggregate(width, height, count, symbols, next, work);
                } else {
                    symbols[next] = generic.decode(coding.mq, states, width, height, null);
                }
                next++;
            }
            if (collective) {
                PdfJbig2Bitmap bitmap = collective(coding, bitmapSize, total, height, work);
                int col = 0;
                // 공동 비트맵을 높은 비트부터 왼쪽에서 오른쪽의 각 심벌로 나눈다.
                for (int index = first; index < next; index++) {
                    int columns = widthsInClass[index - first];
                    symbols[index] = bitmap.slice(col, 0, columns, height);
                    col += columns;
                }
            }
        }
    }

    /** Decodes the aligned collective bitmap of one Huffman height class. / 허프만 높이 등급 하나의 정렬한 공동 비트맵을 해석한다.
     * @param coding active Huffman input / 활성 허프만 입력
     * @param sizeTable table for compressed member size / 압축 멤버 크기의 표
     * @param width collective bitmap width / 공동 비트맵 너비
     * @param height collective bitmap height / 공동 비트맵 높이
     * @param work shared decoding work allowance / 공유 디코딩 작업 한도
     * @return decoded collective bitmap / 해석한 공동 비트맵
     * @throws IOException on malformed or excessive data or cancellation / 형식 오류·한도 초과 또는 작업 중단 시
     */
    private static PdfJbig2Bitmap collective(PdfJbig2Coding coding, PdfJbig2Huffman sizeTable, int width, int height,
            PdfJbig2Work work) throws IOException {
        int offset = coding.position();
        long size = coding.required(sizeTable, null);
        if (size < 0 || size > Integer.MAX_VALUE) {
            throw PdfLexer.error("Invalid PDF JBIG2 collective symbol bitmap size", offset);
        }
        long packed = PdfJbig2Bitmap.packedSize(width, height);
        work.reserve((width + 1L) * height, offset);
        if (packed > PdfFilters.outputLimit()) {
            throw PdfLexer.limit("PDF JBIG2 collective symbol bitmap exceeds its byte limit", offset);
        }
        coding.bits.align();
        if (size == 0) {
            return PdfJbig2Bitmap.raw(coding.bits.take((int) packed), width, height);
        }
        return PdfJbig2Bitmap.mmr(coding.bits.take((int) size), width, height, true);
    }

    /** Reads alternating inclusion runs over the concatenated symbol list. / 연결한 심벌 목록에 제외·포함 반복 길이를 번갈아 적용해 읽는다.
     * @param coding dictionary bit or arithmetic input / 사전 비트 또는 산술 입력
     * @param symbols all available imported and new symbols / 사용 가능한 모든 가져온 심벌과 새 심벌
     * @param count declared number of exported symbols / 선언한 내보내기 심벌 수
     * @param work shared resource allowance / 공유 자원 한도
     * @return symbols selected in concatenated order / 연결 순서에서 선택한 심벌
     * @throws IOException on invalid run lengths or exceeded limits or cancellation / 반복 길이 오류·한도 초과 또는 작업 중단 시
     */
    private static PdfJbig2Bitmap[] exports(PdfJbig2Coding coding, PdfJbig2Bitmap[] symbols, int count,
            PdfJbig2Work work) throws IOException {
        work.reserveSymbols(8L * count, coding.position());
        PdfJbig2Bitmap[] result = new PdfJbig2Bitmap[count];
        PdfJbig2Huffman table = coding.bits != null ? PdfJbig2HuffmanTables.get(1) : null;
        IntegerContext context = new IntegerContext();
        boolean include = false;
        int source = 0;
        int target = 0;
        int empty = 0;
        // 첫 길이는 제외 구간이다. 길이 0도 포함·제외 상태를 전환한다.
        while (source < symbols.length) {
            PdfInput.checkInterrupted();
            long run = coding.required(table, context);
            if (run < 0 || run > symbols.length - source || include && run > count - target
                    || run == 0 && ++empty > MAX_SYMBOLS) {
                throw PdfLexer.error("Invalid PDF JBIG2 symbol export run", coding.position());
            }
            if (include) {
                System.arraycopy(symbols, source, result, target, (int) run);
                target += (int) run;
            }
            source += (int) run;
            include = !include;
        }
        if (target != count) {
            throw PdfLexer.error("PDF JBIG2 symbol exports disagree with their count", coding.position());
        }
        return result;
    }

    /** Holds immutable probability snapshots with the template selectors and adaptive locations. / 템플릿 선택 및 적응 위치와 함께 불변 확률 사본을 보관한다. */
    private static final class SavedContext {
        /** Coding, aggregation and both template selectors. / 부호 방식, 집계 여부 및 두 템플릿 선택. */
        final int modes;
        /** Signed adaptive coordinates as encoded in the dictionary header. / 사전 머리부에 부호화한 부호 있는 적응 좌표. */
        final byte[] locations;
        /** Generic bitmap probabilities, when using an arithmetic dictionary. / 산술 사전에서 사용할 일반 비트맵 확률. */
        private final byte[] generic;
        /** Refinement bitmap probabilities, when using an aggregate dictionary. / 집계 사전에서 사용할 개선 비트맵 확률. */
        private final byte[] refinement;

        /** Captures the final arithmetic state of the matched bitmap modes. / 일치하는 비트맵 방식의 마지막 산술 상태를 보관한다.
         * @param modes coding and template selector bits / 부호 방식 및 템플릿 선택 비트
         * @param locations encoded adaptive coordinates / 부호화한 적응 좌표
         * @param generic generic bitmap probabilities or null / 일반 비트맵 확률 또는 null
         * @param refinement refinement probabilities or null / 개선 확률 또는 null
         */
        SavedContext(int modes, byte[] locations, byte[] generic, byte[] refinement) {
            this.modes = modes;
            this.locations = locations;
            this.generic = generic;
            this.refinement = refinement;
        }

        /** Restores each active context without changing the retained state. / 보관 상태의 변경 없이 활성 문맥을 각각 복구한다.
         * @param generic destination generic probabilities or null / 일반 확률의 대상 또는 null
         * @param refinement destination refinement probabilities or null / 개선 확률의 대상 또는 null
         */
        void restore(byte[] generic, byte[] refinement) {
            if (generic != null) {
                System.arraycopy(this.generic, 0, generic, 0, generic.length);
            }
            if (refinement != null) {
                System.arraycopy(this.refinement, 0, refinement, 0, refinement.length);
            }
        }
    }
}
