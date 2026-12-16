package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Dispatches operators from decoded page and form content with shared work limits. / 해제한 쪽·폼 콘텐츠의 연산자를 공용 작업 한도 안에서 전달한다. */
final class PdfContent {

    /** Receives the next content operator and its direct operands. / 다음 콘텐츠 연산자와 직접 피연산자를 받는다. */
    interface Operator {
        /** Processes one operator synchronously. The operand list is valid until this call returns. / 연산자 하나를 동기 처리한다. 피연산자 목록은 반환 시점까지만 사용한다.
         * @param name operator token text / 연산자 토큰 텍스트
         * @param operands values in source order / 소스 순서의 피연산자
         * @param offset decoded stream offset of the operator / 해제한 스트림 안에서 연산자의 위치
         * @throws IOException on unsupported or malformed content / 미지원 또는 잘못된 콘텐츠 시
         */
        void apply(String name, List<PdfObject> operands, long offset) throws IOException;
    }

    /** Processes inline image data with the current content stream's resources. / 현재 콘텐츠 스트림의 리소스로 인라인 이미지 데이터를 처리한다. */
    interface ImageOperator extends Operator {
        /** Reads and optionally paints an inline image before interpretation resumes. / 해석을 계속하기 전에 인라인 이미지를 읽고 필요하면 그린다.
         * @param inline image dictionary and source data / 이미지 사전과 원본 데이터
         * @param offset decoded stream offset of BI / 해제한 스트림에서 BI의 위치
         * @throws IOException on invalid or unsupported image data / 이미지 데이터 오류 또는 미지원 시
         */
        void inlineImage(PdfInlineImage inline, long offset) throws IOException;
    }

    /** Maximum number of operators dispatched for a page and its forms. / 쪽과 폼에서 처리할 수 있는 최대 연산자 수. */
    private static final int MAX_OPERATORS = 250000;
    /** Maximum number of operands preceding a single operator. / 연산자 앞에 놓을 수 있는 최대 피연산자 수. */
    private static final int MAX_OPERANDS = 256;
    /** Maximum number of streams and array nodes per page operation. / 쪽 작업에서 읽을 스트림과 배열 노드의 최대 수. */
    private static final int MAX_STREAMS = 4096;
    /** Maximum recursion for resolving content arrays and reference chains. / 콘텐츠 배열과 참조 연쇄 해석의 최대 재귀 깊이. */
    private static final int MAX_DEPTH = 32;
    /** Maximum weighted shading work in one page render. / 쪽 그리기 한 번의 가중 음영 작업량 상한. */
    private static final long MAX_SHADING_WORK = 64L * 1024 * 1024;
    /** Maximum weighted image work in one page render. / 쪽 그리기 한 번의 가중 이미지 작업량 상한. */
    private static final long MAX_IMAGE_WORK = 96L * 1024 * 1024;
    /** Maximum glyph visits shared across a page and its nested operations. / 쪽 및 중첩 연산에서 공유하는 최대 글리프 방문 수. */
    private static final int MAX_GLYPHS = 65536;
    /** Maximum decoded font program bytes charged to one page. / 한 쪽에 차감할 디코딩 글꼴 프로그램 바이트 상한. */
    private static final int MAX_FONT_BYTES = 8 * 1024 * 1024;
    /** Maximum number of expanded outline operations in one page. / 쪽 하나의 최대 확장 외곽선 연산 수. */
    private static final int MAX_FONT_INSTRUCTIONS = 512 * 1024;

    /** File owning the indirect streams and their filter settings. / 간접 스트림과 필터 설정을 가진 파일. */
    private final PdfFile file;
    /** Remaining decoded byte work budget across all sections. / 전체 구역의 남은 디코딩 작업 바이트 수. */
    private int bytesLeft = PdfFilters.outputLimit() * 4;
    /** Remaining page and form operator calls. / 남은 쪽·폼 연산자 호출 횟수. */
    private int operatorsLeft = MAX_OPERATORS;
    /** Remaining stream and array nodes. / 남은 스트림·배열 노드 수. */
    private int streamsLeft = MAX_STREAMS;
    /** Indirect objects currently being painted as forms or pattern cells. / 현재 폼 또는 패턴 셀로 그리고 있는 간접 객체. */
    private final Set<Integer> activeStreams = new HashSet<Integer>();
    /** Remaining pixel and function work shared by all shade paints. / 모든 음영 그리기가 공유하는 남은 화소·함수 작업량. */
    private long shadingWork = MAX_SHADING_WORK;
    /** Remaining sample and conversion work shared by all images. / 모든 이미지가 공유하는 남은 샘플·변환 작업량. */
    private long imageWork = MAX_IMAGE_WORK;
    /** Remaining glyph visits for this page. / 이 쪽에서 남은 글리프 방문 수. */
    private int glyphsLeft = MAX_GLYPHS;
    /** Remaining decoded font program data allowance. / 남은 디코딩 글꼴 프로그램 데이터 한도. */
    private int fontBytesLeft = MAX_FONT_BYTES;
    /** Remaining expanded outline operation allowance. / 남은 확장 외곽선 연산 한도. */
    private int fontInstructionsLeft = MAX_FONT_INSTRUCTIONS;
    /** Bytes held by simultaneously active transparency layer rasters. / 동시에 활성화된 투명도 계층 래스터가 차지하는 바이트. */
    private long layerBytes;

    /** Starts a new per-page content work budget. / 쪽 콘텐츠 하나의 작업 한도를 만든다.
     * @param file source document / 원본 문서
     */
    PdfContent(PdfFile file) {
        this(file, PdfFallbackFonts.EMPTY);
    }

    /** Host outline fonts for this page's PDF rendering. / 이 쪽의 PDF 렌더링에 사용하는 호스트 외곽선 글꼴. */
    private final PdfFallbackFonts fallbackFonts;

    /** Starts a new per-page budget with the document's outline configuration. / 문서 외곽선 구성으로 쪽 작업 한도를 만든다.
     * @param file source document / 원본 문서
     * @param fallbackFonts document fallback fonts / 문서 대체 글꼴
     */
    PdfContent(PdfFile file, PdfFallbackFonts fallbackFonts) {
        this.file = file;
        this.fallbackFonts = fallbackFonts;
    }

    /** Returns the outline configuration for font resources in this page. / 쪽의 글꼴 리소스에 적용할 외곽선 구성을 반환한다.
     * @return document fallback fonts / 문서 대체 글꼴
     */
    PdfFallbackFonts fallbackFonts() {
        return fallbackFonts;
    }

    /** Charges a batch of text glyphs against the shared page budget. / 여러 텍스트 글리프를 공유 쪽 예산에서 차감한다.
     * @param glyphs number of glyphs to visit / 방문할 글리프 수
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException on cancellation or exceeded glyph budget / 중단 또는 글리프 한도 초과 시
     */
    void chargeGlyphs(int glyphs, long offset) throws IOException {
        PdfInput.checkInterrupted();
        if (glyphs > glyphsLeft) {
            throw PdfLexer.limit("PDF text exceeds the page glyph budget", offset);
        }
        glyphsLeft -= glyphs;
    }

    /** Charges a decoded font program to the per-page data allowance. / 디코딩한 글꼴 프로그램을 쪽별 자료 한도에서 차감한다.
     * @param bytes decoded font program bytes / 디코딩한 글꼴 프로그램 바이트
     * @param offset caller source position / 호출자 원본 위치
     * @throws PdfException on exhausted data allowance / 자료 한도 초과 시
     */
    void chargeFontBytes(int bytes, long offset) throws PdfException {
        if (bytes > fontBytesLeft) {
            throw PdfLexer.limit("PDF embedded fonts exceed the page data budget", offset);
        }
        fontBytesLeft -= bytes;
    }

    /** Charges a glyph instruction to the shared outline allowance. / 글리프 명령을 공유 외곽선 한도에서 차감한다.
     * @param offset caller source position / 호출자 원본 위치
     * @throws PdfException on exhausted outline allowance / 외곽선 한도 초과 시
     */
    void chargeFontInstruction(long offset) throws PdfException {
        chargeFontInstructions(1, offset);
    }

    /** Charges a batch of expanded glyph points and path operations. / 확장 글리프 점과 경로 연산 여러 개를 차감한다.
     * @param count work units / 작업 단위
     * @param offset caller source position / 호출자 원본 위치
     * @throws PdfException on exhausted outline allowance / 외곽선 한도 초과 시
     */
    void chargeFontInstructions(int count, long offset) throws PdfException {
        if (count > fontInstructionsLeft) {
            throw PdfLexer.limit("PDF glyph outlines exceed the page instruction budget", offset);
        }
        fontInstructionsLeft -= count;
    }

    /** Accounts for a batch of shaded pixels before rendering them. / 여러 화소를 음영으로 그리기 전에 작업량을 차감한다.
     * @param pixels candidate pixels in the batch / 처리 후보 화소 수
     * @param cost worst-case function work per pixel / 화소당 최대 함수 작업량
     * @param offset caller source offset / 호출자 원본 오프셋
     * @throws IOException when cancelled or over budget / 중단 또는 예산 초과 시
     */
    void chargeShading(long pixels, int cost, long offset) throws IOException {
        PdfInput.checkInterrupted();
        if (pixels > shadingWork / cost) {
            throw PdfLexer.limit("PDF shading raster exceeds its work budget", offset);
        }
        shadingWork -= pixels * cost;
    }

    /** Accounts for input bytes and colour conversions before creating a decoded image. / 디코딩 이미지를 만들기 전에 입력 바이트와 색 변환을 차감한다.
     * @param work weighted source bytes and pixel conversions / 가중 원본 바이트와 화소 변환량
     * @param offset caller source offset / 호출자 원본 위치
     * @throws IOException if cancelled or over the page budget / 중단 또는 쪽 예산 초과 시
     */
    void chargeImage(long work, long offset) throws IOException {
        PdfInput.checkInterrupted();
        if (work > imageWork) {
            throw PdfLexer.limit("PDF images exceed the page work budget", offset);
        }
        imageWork -= work;
    }

    /** Acquires a temporary memory allowance for a transparency raster. / 투명도 래스터의 임시 메모리 한도를 확보한다.
     * @param bytes required raster bytes / 필요한 래스터 바이트
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException on cancellation or excessive nested memory / 중단 또는 중첩 메모리 한도 초과 시
     */
    void beginLayer(long bytes, long offset) throws IOException {
        PdfInput.checkInterrupted();
        long limit = Math.min(32L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 4);
        if (bytes > limit - layerBytes) {
            throw PdfLexer.limit("PDF transparency layers exceed their memory budget", offset);
        }
        layerBytes += bytes;
    }

    /** Releases the memory allowance when a transparency raster is discarded. / 투명도 래스터를 폐기할 때 메모리 한도를 해제한다.
     * @param bytes originally reserved raster bytes / 앞서 확보한 래스터 바이트
     */
    void endLayer(long bytes) {
        layerBytes -= bytes;
    }

    /** Reads the page Contents value in stream order. / 쪽 Contents 값을 스트림 순서대로 읽는다.
     * @param contents stream reference or array of streams / 스트림 참조 또는 스트림 배열
     * @param target operator consumer / 연산자 수신자
     * @throws IOException on malformed content, cancellation or budget exhaustion / 콘텐츠 형식·중단·작업 한도 오류 시
     */
    void page(PdfObject contents, Operator target) throws IOException {
        Reader reader = new Reader(target);
        reader.visit(contents, 0);
        reader.finish();
    }

    /** Runs a form in a fresh operand context against the page work budget. / 쪽 작업 한도를 공유하고 피연산자는 새로 쌓아 폼을 실행한다.
     * @param form indirect form stream / 간접 폼 스트림
     * @param target operator consumer for the form / 폼의 연산자 수신자
     * @throws IOException on invalid content, a cycle or exceeded limits / 콘텐츠 오류, 순환 또는 한도 초과 시
     */
    void form(PdfFile.Indirect form, Operator target) throws IOException {
        paintStream(form, target, "Form XObject");
    }

    /** Runs a tiling cell in a fresh operand context against the page budget. / 쪽 예산을 공유하고 피연산자는 새로 쌓아 타일 셀을 실행한다.
     * @param pattern indirect tile stream / 간접 타일 스트림
     * @param target operation consumer for the cell / 셀의 연산자 수신자
     * @throws IOException on invalid content, a cycle or exceeded limits / 콘텐츠 오류, 순환 또는 한도 초과 시
     */
    void pattern(PdfFile.Indirect pattern, Operator target) throws IOException {
        paintStream(pattern, target, "tiling pattern");
    }

    /** Executes a scoped Type 3 CharProcs stream with the shared content limits. / 공유 콘텐츠 한도로 독립 범위 Type 3 CharProcs 스트림을 실행한다.
     * @param glyph indirect glyph stream / 간접 글리프 스트림
     * @param target operation consumer for the glyph / 글리프 연산 수신자
     * @throws IOException on invalid content, a cycle or exceeded limits / 콘텐츠 오류, 순환 또는 한도 초과 시
     */
    void glyph(PdfFile.Indirect glyph, Operator target) throws IOException {
        paintStream(glyph, target, "Type 3 CharProcs");
    }

    /** Runs one scoped stream with shared recursion, decoding and operator budgets. / 재귀·해제·연산 예산을 공유하고 독립 범위 스트림 하나를 실행한다.
     * @param stream indirect content stream / 간접 콘텐츠 스트림
     * @param target operation consumer / 연산자 수신자
     * @param kind description for errors / 오류에 표시할 종류
     * @throws IOException on invalid content, a cycle or exceeded limits / 콘텐츠 오류, 순환 또는 한도 초과 시
     */
    private void paintStream(PdfFile.Indirect stream, Operator target, String kind) throws IOException {
        PdfInput.checkInterrupted();
        Integer number = Integer.valueOf(stream.reference.number);
        if (activeStreams.contains(number)) {
            throw PdfLexer.error("Cyclic PDF " + kind + " reference", stream.streamOffset);
        }
        if (activeStreams.size() == MAX_DEPTH || --streamsLeft < 0) {
            throw PdfLexer.limit("PDF " + kind + " traversal exceeds its budget", stream.streamOffset);
        }
        activeStreams.add(number);
        try {
            Reader reader = new Reader(target);
            reader.consume(stream);
            reader.finish();
        } finally {
            activeStreams.remove(number);
        }
    }

    /** Reads one series of content streams as concatenated tokens. / 콘텐츠 스트림 여러 개의 토큰을 연결하여 읽는다. */
    private final class Reader {
        /** Callback receiving complete operators. / 완성된 연산자를 받을 콜백. */
        private final Operator target;
        /** Unconsumed operands, preserved across stream entries of a page. / 한 쪽의 스트림 항목 사이에서 보관하는 미사용 피연산자. */
        private final List<PdfObject> pending = new ArrayList<PdfObject>();
        /** Estimated bytes retained by operands for the current operation. / 현재 연산자의 피연산자가 보관한 것으로 추정한 바이트 수. */
        private long operandBytes;
        /** Transient read-only operand view passed to the callback. / 콜백에 잠시 넘기는 읽기 전용 피연산자 뷰. */
        private final List<PdfObject> operands = Collections.unmodifiableList(pending);
        /** Indirect references on the current content array path. / 현재 콘텐츠 배열 경로의 간접 참조. */
        private final BitSet active = new BitSet();

        /** Creates a reader for one sequence of streams. / 스트림 연속 구간 하나의 해석기를 만든다.
         * @param target operator consumer / 연산자 수신자
         */
        Reader(Operator target) {
            this.target = target;
        }

        /** Follows stream references and array entries in document order. / 문서 순서대로 스트림 참조와 배열 항목을 따른다.
         * @param value stream reference or array / 스트림 참조 또는 배열
         * @param depth current path length / 현재 경로 길이
         * @throws IOException on invalid references, cancellation or budget exhaustion / 잘못된 참조·중단·작업 한도 오류 시
         */
        void visit(PdfObject value, int depth) throws IOException {
            PdfInput.checkInterrupted();
            if (depth == MAX_DEPTH || --streamsLeft < 0) {
                throw PdfLexer.limit("PDF content stream traversal exceeds its budget", 0);
            }
            if (PdfCatalog.missing(value)) {
                return;
            }
            if (value.type == PdfObject.Type.REFERENCE) {
                PdfObject.Reference reference = value.reference();
                if (active.get(reference.number)) {
                    throw PdfLexer.error("Cyclic PDF page content reference", 0);
                }
                active.set(reference.number);
                try {
                    PdfFile.Indirect object = file.object(reference);
                    if (object == null) {
                        throw PdfLexer.error("Missing PDF page content stream", 0);
                    }
                    if (object.streamOffset >= 0) {
                        consume(object);
                    } else {
                        visit(object.value, depth + 1);
                    }
                } finally {
                    active.clear(reference.number);
                }
            } else if (value.type == PdfObject.Type.ARRAY) {
                // 배열 순서대로 이어받으므로 앞 스트림의 피연산자를 다음 스트림 연산자가 사용할 수 있다.
                for (PdfObject item : value.items()) {
                    visit(item, depth + 1);
                }
            } else {
                throw PdfLexer.error("Expected a stream or array for PDF page Contents", 0);
            }
        }

        /** Decodes a stream and delivers its operators in source order. / 스트림을 해제하고 원래 순서대로 연산자를 전달한다.
         * @param object indirect stream object / 간접 스트림 객체
         * @throws IOException on malformed or oversized content / 콘텐츠 형식 오류 또는 한도 초과 시
         */
        private void consume(PdfFile.Indirect object) throws IOException {
            byte[] bytes = file.decodedStream(object, bytesLeft);
            bytesLeft -= bytes.length;
            PdfInput input = new PdfInput(bytes);
            try {
                PdfLexer lexer = new PdfLexer(input, 0, bytes.length);
                PdfObjectReader values = new PdfObjectReader(lexer, false);
                // 키워드가 직접 값인지 콘텐츠 연산자인지 구분한다.
                while (true) {
                    PdfLexer.Token token = lexer.next();
                    if (token.type == PdfLexer.Type.END) {
                        return;
                    }
                    if (token.type == PdfLexer.Type.WORD && !isLiteral(token.text)) {
                        operator(token, values, lexer, bytes);
                    } else {
                        if (pending.size() == MAX_OPERANDS) {
                            throw PdfLexer.limit("Too many operands for PDF content operator", token.offset);
                        }
                        PdfObject value = values.read(token);
                        operandBytes += value.retainedBytes() + 8;
                        if (operandBytes > PdfFilters.outputLimit()) {
                            throw PdfLexer.limit("PDF content operands exceed their memory budget", token.offset);
                        }
                        pending.add(value);
                    }
                }
            } finally {
                input.close();
            }
        }

        /** Delivers an operator and empties its operands. / 연산자를 전달하고 해당 피연산자를 비운다.
         * @param token operator token / 연산자 토큰
         * @param values direct-value reader / 직접 값 해석기
         * @param lexer current decoded content lexer / 현재 디코딩 콘텐츠의 어휘 해석기
         * @param bytes complete decoded stream / 전체 디코딩 스트림
         * @throws IOException on invalid syntax or unavailable feature / 문법 오류 또는 미지원 기능 시
         */
        private void operator(PdfLexer.Token token, PdfObjectReader values, PdfLexer lexer, byte[] bytes) throws IOException {
            if (--operatorsLeft < 0) {
                throw PdfLexer.limit("PDF content operator limit exceeded", token.offset);
            }
            if ("BI".equals(token.text)) {
                if (!pending.isEmpty()) {
                    throw PdfLexer.error("Unexpected operands before PDF inline image BI", token.offset);
                }
                if (!(target instanceof ImageOperator)) {
                    throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF inline image at byte " + token.offset);
                }
                // 이미지를 처리하는 동안 해석기가 ID 바로 뒤부터 EI까지 진행한다.
                PdfInlineImage inline = new PdfInlineImage(bytes, lexer, values);
                ((ImageOperator) target).inlineImage(inline, token.offset);
                return;
            }
            if ("ID".equals(token.text) || "EI".equals(token.text)) {
                throw PdfLexer.error("Unexpected PDF inline image delimiter", token.offset);
            }
            if (token.text.length() == 1 && ")>{}".indexOf(token.text.charAt(0)) >= 0) {
                throw PdfLexer.error("Unexpected delimiter in PDF content", token.offset);
            }
            target.apply(token.text, operands, token.offset);
            pending.clear();
            operandBytes = 0;
        }

        /** Confirms the final stream ended with a complete content operation. / 마지막 스트림이 완결된 콘텐츠 연산에서 끝났는지 확인한다.
         * @throws PdfException when operands have no final operator / 피연산자의 마지막 연산자가 없을 때
         */
        void finish() throws PdfException {
            if (!pending.isEmpty()) {
                throw PdfLexer.error("Missing PDF content operator after operands", 0);
            }
        }
    }

    /** Distinguishes the three direct word values from content operator names. / 직접 단어 값 세 개와 콘텐츠 연산자 이름을 구분한다.
     * @param word regular token / 일반 토큰
     * @return true for a boolean or null direct value / 불리언 또는 널의 직접 값이면 true
     */
    private static boolean isLiteral(String word) {
        return "true".equals(word) || "false".equals(word) || "null".equals(word);
    }
}
