package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;

/** Decodes the bilevel sample rows of the PDF CCITTFax filter. / PDF CCITTFax 필터의 이진 색 샘플 행을 해석한다. */
final class PdfFax {
    /** Pass mode over both reference transitions. / 기준 행의 색 전환 두 개를 통과하는 모드. */
    private static final int PASS = 4;
    /** Horizontal mode followed by two one-dimensional codes. / 1차원 부호 두 개가 이어지는 수평 모드. */
    private static final int HORIZONTAL = 5;
    /** Mode shift to uncompressed samples. / 비압축 샘플로 전환하는 모드. */
    private static final int UNCOMPRESSED = 6;
    /** One-dimensional entry code for uncompressed samples. / 비압축 샘플에 들어가는 1차원 부호. */
    private static final int UNCOMPRESSED_1D = 15;
    /** Current bit cursor within the encoded stream. / 인코딩 스트림 안의 현재 비트 커서. */
    private final PdfFaxBits bits;
    /** Number of pixels in each horizontal row. / 각 수평 행의 화소 수. */
    private final int columns;
    /** Number of bytes occupied by an output row. / 출력 행 하나의 바이트 수. */
    private final int stride;
    /** Whether black samples use one bits. / 검정 샘플에 1비트를 쓰는지 여부. */
    private final boolean blackIsOne;
    /** White background bit value repeated across an output byte. / 출력 바이트 전체에 반복한 흰 배경 비트 값. */
    private final byte white;
    /** Whether line delimiters are mandatory. / 행 구분자가 필수인지 여부. */
    private final boolean requireEol;
    /** Whether rows are byte-aligned. / 행을 바이트에 맞추는지 여부. */
    private final boolean byteAlign;
    /** Whether the stream ends with a block marker. / 스트림이 블록 표식으로 끝나는지 여부. */
    private final boolean requireEob;
    /** Sign of the PDF K value defining the line coding family. / 행의 부호 계열을 정하는 PDF K 값의 부호. */
    private final int coding;
    /** Maximum damaged lines allowed when the stream supports EOL recovery. / EOL 복구가 가능한 스트림에 허용하는 최대 손상 행 수. */
    private final int damagedBudget;
    /** Whether JBIG2's MMR restrictions apply to this T.6 member. / 이 T.6 멤버에 JBIG2 MMR 제한을 적용하는지 여부. */
    private final boolean jbig2;
    /** Whether decoding is inside the uncompressed extension. / 비압축 확장을 해석 중인지 여부. */
    private boolean literalActive;
    /** White samples pending from the current uncompressed code. / 현재 비압축 부호에서 아직 출력할 흰 샘플 수. */
    private int literalWhite;
    /** Whether a black sample follows the remaining white samples. / 남은 흰 샘플 뒤에 검정 샘플 하나가 있는지 여부. */
    private boolean literalBlack;
    /** Exit tag or -1 before an exit code is read. / 종료 태그 또는 아직 종료 부호를 읽지 않았으면 -1. */
    private int literalExit = -1;

    /** Records validated row dimensions and PDF fax framing options. / 검증한 행 치수와 PDF 팩스 프레이밍 옵션을 보관한다.
     * @param source byte range containing the coded stream / 부호화 스트림의 바이트 구간
     * @param parameters filter parameters or null / 필터 매개변수 또는 null
     * @param columns validated output width / 검증한 출력 너비
     * @param height validated output height / 검증한 출력 높이
     * @param jbig2 whether the member uses JBIG2 MMR framing / 멤버에 JBIG2 MMR 프레이밍을 쓰는지 여부
     * @throws PdfException on invalid dimensions or unsupported coding / 치수 오류 또는 부호 방식 미지원 시
     */
    private PdfFax(PdfFilters.Source source, PdfObject parameters, int columns, int height, boolean jbig2) throws PdfException {
        this.jbig2 = jbig2;
        long width = jbig2 ? columns : PdfPredictor.parameter(parameters, "Columns", 1728);
        long rows = PdfPredictor.parameter(parameters, "Rows", 0);
        requireEob = !jbig2 && flag(parameters, "EndOfBlock", true);
        if (width != columns || rows < 0 || (!requireEob && rows != 0 && rows != height)) {
            throw PdfLexer.error("PDF CCITT rows or columns do not match image dimensions", source.start);
        }
        long k = jbig2 ? -1 : PdfPredictor.parameter(parameters, "K", 0);
        coding = k < 0 ? -1 : k > 0 ? 1 : 0;
        bits = new PdfFaxBits(source);
        this.columns = columns;
        stride = (columns + 7) / 8;
        blackIsOne = jbig2 || flag(parameters, "BlackIs1", false);
        white = blackIsOne ? 0 : (byte) 255;
        requireEol = flag(parameters, "EndOfLine", false);
        byteAlign = flag(parameters, "EncodedByteAlign", false);
        long damaged = PdfPredictor.parameter(parameters, "DamagedRowsBeforeError", 0);
        if (damaged < 0) {
            throw PdfLexer.error("Negative PDF CCITT damaged row tolerance", source.start);
        }
        damagedBudget = requireEol && coding >= 0 ? (int) Math.min(damaged, height) : 0;
    }

    /** Decodes rows and reports the first byte after the fax member. / 행을 해석하고 팩스 멤버 뒤 첫 바이트를 기록한다.
     * @param source encoded stream range / 인코딩 스트림 구간
     * @param parameters filter parameters or null / 필터 매개변수 또는 null
     * @param image expected image sample layout / 기대 이미지 샘플 배치
     * @return packed top-to-bottom image bytes / 위에서 아래 순서의 압축 이미지 바이트
     * @throws IOException on invalid data, cancellation or limits / 데이터 오류·중단 또는 한도 초과 시
     */
    static byte[] decode(PdfFilters.Source source, PdfObject parameters, PdfImage image) throws IOException {
        if (image.precision() != 1 || image.components() != 1) {
            throw PdfLexer.error("PDF CCITT requires one one-bit component", source.start);
        }
        PdfFax decoder = new PdfFax(source, parameters, image.width, image.height, false);
        byte[] rows = new byte[image.dataLength];
        decoder.rows(rows, image.height);
        source.consumed = decoder.bits.consumed();
        return rows;
    }

    /** Decodes a JBIG2 MMR bitmap with black bits set and exact byte-boundary consumption. / 검정 비트를 세우고 바이트 경계까지 정확하게 소비하는 JBIG2 MMR 비트맵을 해석한다.
     * @param source range starting at the MMR data / MMR 데이터로 시작하는 구간
     * @param width width of each row / 각 행의 너비
     * @param height number of rows / 행 수
     * @param fixedLength whether the source range belongs entirely to this bitmap / 원본 구간 전체가 이 비트맵에 속하는지 여부
     * @param output validated zero-initialized packed bitmap storage / 검증한 0으로 초기화된 압축 비트맵 저장소
     * @throws IOException on invalid T.6 data, missing required EOFB or cancellation / T.6 데이터 오류·필수 EOFB 누락 또는 작업 중단 시
     */
    static void decodeMmr(PdfFilters.Source source, int width, int height, boolean fixedLength, byte[] output) throws IOException {
        PdfFax decoder = new PdfFax(source, null, width, height, true);
        decoder.rows(output, height);
        if (fixedLength) {
            source.consumed = source.end;
        } else {
            // 길이를 모르는 MMR은 표식 두 개를 정확히 읽은 다음 바이트 경계까지 소비한다.
            PdfFaxBits bits = decoder.bits;
            for (int i = 0; i < 2; i++) {
                if (bits.peek(12) != 1) {
                    throw PdfLexer.error("Missing PDF JBIG2 MMR EOFB", bits.position() >>> 3);
                }
                bits.skip(12);
            }
            source.consumed = bits.consumed();
        }
    }

    /** Reads the expected scan lines and any mandatory return-to-control marker. / 기대한 스캔 행과 필수인 경우 제어 복귀 표식을 읽는다.
     * @param output allocated row storage / 할당한 행 저장소
     * @param height number of output rows / 출력 행 수
     * @throws IOException on truncation, malformed rows or cancellation / 잘림·행 데이터 오류 또는 중단 시
     */
    private void rows(byte[] output, int height) throws IOException {
        if (white != 0) {
            Arrays.fill(output, white);
        }
        boolean framed = requireEol;
        int[] changes = coding == 0 ? null : new int[columns];
        int count = 0;
        int damaged = 0;
        boolean previousDamaged = false;
        // 첫 줄부터 차례로 행 경계를 해석하고 흰색과 검정 런을 쓴다.
        for (int row = 0; row < height; row++) {
            PdfInput.checkInterrupted();
            int start = row * stride;
            int recoverFrom = bits.position();
            try {
                // T.6의 비압축 부호는 이어지는 행과 결합되므로 중간에 EOL이나 바이트 정렬을 읽지 않는다.
                if (!jbig2 && !literalActive) {
                    framed |= lineMarker(framed);
                }
                recoverFrom = bits.position();
                // 양의 K에서는 태그가 1차원 행을 알리고 첫 행은 기준이 될 수 있도록 1차원이어야 한다.
                boolean oneDimensional = coding == 0 || (coding > 0 && bits.bit() == 1);
                if (oneDimensional) {
                    oneDimensional(output, start);
                } else {
                    if (row == 0 && coding > 0) {
                        throw PdfLexer.error("PDF mixed CCITT must start with a one-dimensional row", bits.position() >>> 3);
                    }
                    twoDimensional(output, start, changes, count, coding < 0 && row + 1 < height);
                }
                previousDamaged = false;
            } catch (PdfException failure) {
                if (failure.getKind() != PdfException.Kind.INVALID_FORMAT || damaged >= damagedBudget) {
                    throw failure;
                }
                bits.restore(recoverFrom);
                if (!bits.seekEndOfLine()) {
                    throw failure;
                }
                // 직전 정상 행을 복사한다. 첫 행 또는 연속 손상에서는 빈 흰 행을 기록한다.
                if (row > 0 && !previousDamaged) {
                    System.arraycopy(output, start - stride, output, start, stride);
                } else {
                    Arrays.fill(output, start, start + stride, white);
                }
                previousDamaged = true;
                literalActive = false;
                damaged++;
            }
            if (changes != null && row + 1 < height) {
                count = reference(output, start, changes);
            }
        }
        if (requireEob) {
            endBlock();
        }
    }

    /** Reads the current row's optional or mandatory line delimiter. / 현재 행의 선택 또는 필수 행 구분자를 읽는다.
     * @param framed whether the stream has used EOL framing so far / 지금까지 스트림에서 EOL 프레이밍을 사용했는지 여부
     * @return true when an EOL was consumed / EOL을 소비했으면 true
     * @throws IOException when required framing is missing or the operation was cancelled / 필수 프레이밍 누락 또는 작업 중단 시
     */
    private boolean lineMarker(boolean framed) throws IOException {
        if (byteAlign && !framed) {
            bits.align();
        }
        boolean marker = bits.endOfLine();
        if (!marker && byteAlign && framed) {
            bits.align();
            marker = bits.endOfLine();
        }
        if (requireEol && !marker) {
            throw PdfLexer.error("Missing PDF CCITT EOL", bits.position() >>> 3);
        }
        return marker;
    }

    /** Reads the Group 3 RTC or Group 4 EOFB according to K. / K에 따라 Group 3의 RTC 또는 Group 4의 EOFB를 읽는다.
     * @throws IOException when an expected end marker is missing or decoding was cancelled / 기대 종료 표식 누락 또는 해석 중단 시
     */
    private void endBlock() throws IOException {
        int markers = coding < 0 ? 2 : 6;
        // Group 4는 EOL 두 개, Group 3은 EOL 여섯 개와 혼합 방식일 경우 태그를 쓴다.
        for (int i = 0; i < markers; i++) {
            if (!bits.endOfLine() || (coding > 0 && bits.bit() != 1)) {
                String name = coding < 0 ? "end-of-facsimile-block" : "return-to-control";
                throw PdfLexer.error("Missing PDF CCITT " + name + " marker", bits.position() >>> 3);
            }
        }
    }

    /** Decodes alternating white and black runs for a single T.4 row. / T.4 행 하나의 흰색·검정 교대 런을 해석한다.
     * @param output destination row bytes / 출력 행 바이트
     * @param row byte offset of this destination row / 현재 출력 행의 바이트 위치
     * @throws PdfException when a run is oversized, invalid or makes no progress / 런이 너무 크거나 잘못되거나 진행하지 않을 때
     */
    private void oneDimensional(byte[] output, int row) throws PdfException {
        boolean black = false;
        int position = 0;
        int runs = 0;
        // 행은 항상 흰색 런부터 시작하며 첫 화소가 검정이면 길이 0의 흰색 런을 읽는다.
        while (position < columns) {
            if (++runs > columns * 2 + 2) {
                throw PdfLexer.limit("Too many PDF CCITT row runs", bits.position() >>> 3);
            }
            if (bits.peek(12) == UNCOMPRESSED_1D) {
                bits.skip(12);
                startLiteral();
                position = literal(output, row, position, false);
                black = literalExit == 1;
                continue;
            }
            int next = position + PdfFaxCodes.run(bits, black, columns - position);
            if (black) {
                paintBlack(output, row, position, next);
            }
            position = next;
            black = !black;
        }
    }

    /** Decodes pass, horizontal and vertical operations relative to the immediately preceding row. / 직전 행을 기준으로 통과·수평·수직 연산을 해석한다.
     * @param output packed output bytes / 비트 압축한 출력 바이트
     * @param row destination row's byte offset / 출력 행의 바이트 위치
     * @param reference alternating reference transitions / 기준 행의 교대 색 전환 위치
     * @param count number of reference transitions stored / 저장한 기준 행 색 전환 수
     * @param carry whether the uncompressed extension may continue on the next row / 비압축 확장을 다음 행에 이어갈 수 있는지 여부
     * @throws PdfException on invalid operations or row overruns / 연산 오류 또는 행 범위 초과 시
     */
    private void twoDimensional(byte[] output, int row, int[] reference, int count, boolean carry) throws PdfException {
        boolean black = false;
        boolean first = true;
        int position = 0;
        int referenceIndex = 0;
        int operations = 0;
        // 이전 행의 전환 위치를 읽되 수평·통과 구간에서도 현재 색을 그대로 유지한다.
        while (position < columns) {
            if (++operations > columns * 2 + 2) {
                throw PdfLexer.limit("Too many PDF CCITT two-dimensional operations", bits.position() >>> 3);
            }
            if (literalActive) {
                position = literal(output, row, position, carry);
                first = position == 0;
                black = literalExit == 1;
                continue;
            }
            int mode = mode();
            if (mode == UNCOMPRESSED) {
                startLiteral();
                continue;
            }
            if (mode == HORIZONTAL) {
                int middle = position + PdfFaxCodes.run(bits, black, columns - position);
                int next = middle + PdfFaxCodes.run(bits, !black, columns - middle);
                if (next == position) {
                    throw PdfLexer.error("Empty PDF CCITT horizontal pair", bits.position() >>> 3);
                }
                paintBlack(output, row, black ? position : middle, black ? middle : next);
                position = next;
            } else {
                // 맨 앞의 가상 흰 화소에서는 위치 0의 참고 전환도 포함한다.
                int threshold = first ? 0 : position + 1;
                // 한 행에서 기준 행을 항상 앞으로 탐색한다.
                while (referenceIndex < count && reference[referenceIndex] < threshold) {
                    referenceIndex++;
                }
                int b1 = referenceIndex + ((referenceIndex & 1) == (black ? 1 : 0) ? 0 : 1);
                int match = mode == PASS ? b1 + 1 : b1;
                int boundary = match < count ? reference[match] : columns;
                int next = mode == PASS ? boundary : boundary + mode;
                if (next < position || next > columns || (next == position && !first)) {
                    throw PdfLexer.error("PDF CCITT reference transition is outside its valid row interval", bits.position() >>> 3);
                }
                if (black) {
                    paintBlack(output, row, position, next);
                }
                position = next;
                // 수직 부호에서는 현재 행의 색을 전환하고 통과 부호에서는 유지한다.
                if (mode != PASS) {
                    black = !black;
                }
            }
            first = false;
        }
    }

    /** Reads one two-dimensional mode prefix and its signed vertical offset if present. / 2차원 모드 접두어와 필요한 수직 변위를 읽는다.
     * @return vertical offset from -3 through 3, PASS, HORIZONTAL or UNCOMPRESSED / -3~3의 수직 변위, PASS·HORIZONTAL 또는 UNCOMPRESSED
     * @throws PdfException when the prefix is truncated or unsupported / 접두어가 잘렸거나 미지원일 때
     */
    private int mode() throws PdfException {
        int prefix = bits.peek(7);
        if (prefix >= 64) {
            bits.skip(1);
            return 0;
        }
        if (prefix >= 32) {
            bits.skip(3);
            return (prefix & 16) == 0 ? -1 : 1;
        }
        if (prefix >= 16) {
            bits.skip(3);
            return HORIZONTAL;
        }
        if (prefix >= 8) {
            bits.skip(4);
            return PASS;
        }
        if (prefix >= 4) {
            bits.skip(6);
            return (prefix & 2) == 0 ? -2 : 2;
        }
        if (prefix >= 2) {
            bits.skip(7);
            return (prefix & 1) == 0 ? -3 : 3;
        }
        if (prefix == 1) {
            if (jbig2) {
                throw PdfLexer.error("T.6 extension is invalid in PDF JBIG2 MMR", bits.position() >>> 3);
            }
            bits.skip(7);
            int extension = bits.peek(3);
            bits.skip(3);
            if (extension != 7) {
                throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unknown PDF CCITT extension");
            }
            return UNCOMPRESSED;
        }
        throw PdfLexer.error("Invalid or truncated PDF CCITT two-dimensional code", bits.position() >>> 3);
    }

    /** Starts a fresh sequence of uncompressed fax codes. / 새 비압축 팩스 부호 시퀀스를 시작한다. */
    private void startLiteral() {
        literalActive = true;
        literalWhite = 0;
        literalBlack = false;
        literalExit = -1;
    }

    /** Emits uncompressed samples until the exit code or a permitted row boundary. / 종료 부호 또는 허용한 행 경계까지 비압축 샘플을 출력한다.
     * @param output decoded image bytes / 디코딩 이미지 바이트
     * @param row destination row's byte offset / 출력 행의 바이트 위치
     * @param position current horizontal sample position / 현재 가로 샘플 위치
     * @param carry whether the encoded pattern may continue on another row / 인코딩한 패턴을 다른 행으로 이어갈 수 있는지 여부
     * @return horizontal position after the emitted samples / 샘플을 출력한 뒤 가로 위치
     * @throws PdfException on truncation, invalid codes or unpermitted row overflow / 잘림·부호 오류 또는 허용하지 않는 행 경계 초과 시
     */
    private int literal(byte[] output, int row, int position, boolean carry) throws PdfException {
        // 부호의 샘플이 행 경계를 만나면 남은 흰색·검정 샘플을 다음 행까지 보존한다.
        while (literalActive) {
            if (literalWhite == 0 && !literalBlack) {
                if (literalExit >= 0) {
                    literalActive = false;
                    return position;
                }
                if (carry && position == columns) {
                    return position;
                }
                readLiteralCode();
            }
            if (!carry && literalWhite + (literalBlack ? 1 : 0) > columns - position) {
                throw PdfLexer.error("PDF CCITT uncompressed samples exceed the row", bits.position() >>> 3);
            }
            int whites = Math.min(literalWhite, columns - position);
            literalWhite -= whites;
            position += whites;
            if (literalWhite == 0 && literalBlack && position < columns) {
                paintBlack(output, row, position, position + 1);
                position++;
                literalBlack = false;
            }
            if (position == columns && carry && (literalWhite != 0 || literalBlack)) {
                return position;
            }
        }
        return position;
    }

    /** Reads an uncompressed literal or exit word from its leading zero count. / 선행 0 개수에서 비압축 리터럴 또는 종료 부호를 읽는다.
     * @throws PdfException on truncated data or an unused prefix / 데이터 잘림 또는 사용하지 않는 접두어 시
     */
    private void readLiteralCode() throws PdfException {
        int zeros = 0;
        // 1이 나오기 전의 0 개수로 흰 샘플, 검정 샘플과 종료 태그를 구분한다.
        while (bits.bit() == 0) {
            if (++zeros > 10) {
                throw PdfLexer.error("Invalid PDF CCITT uncompressed code", bits.position() >>> 3);
            }
        }
        if (zeros < 6) {
            literalWhite = zeros;
            literalBlack = zeros < 5;
        } else {
            literalWhite = zeros - 6;
            literalExit = bits.bit();
        }
    }

    /** Records real changes from a logically white pixel before the row. / 행 앞의 논리적으로 흰 화소부터 실제 색 전환을 기록한다.
     * @param output packed output bytes / 비트 압축한 출력 바이트
     * @param row row byte offset / 행의 바이트 위치
     * @param changes storage for transition positions / 전환 위치를 저장할 배열
     * @return number of stored transitions, excluding the imaginary end pixel / 가상 행 끝 화소를 제외한 보관 전환 수
     */
    private int reference(byte[] output, int row, int[] changes) {
        boolean previous = false;
        int count = 0;
        int blackBit = blackIsOne ? 1 : 0;
        // 밝기 값과 좌표의 배열 경계를 분리하여 마지막 바이트 패딩을 읽지 않는다.
        for (int x = 0; x < columns; x++) {
            boolean black = ((output[row + (x >>> 3)] >>> (7 - (x & 7))) & 1) == blackBit;
            if (black != previous) {
                changes[count++] = x;
                previous = black;
            }
        }
        return count;
    }

    /** Marks a black run in the requested output polarity. / 요청한 출력 극성으로 검정 런을 표시한다.
     * @param output packed output bytes / 비트 압축한 출력 바이트
     * @param row output row's byte offset / 출력 행의 바이트 위치
     * @param from first black pixel in the run / 런의 첫 검정 화소
     * @param to first pixel beyond the run / 런 뒤 첫 화소
     */
    private void paintBlack(byte[] output, int row, int from, int to) {
        if (from == to) {
            return;
        }
        int first = row + (from >>> 3);
        int last = row + ((to - 1) >>> 3);
        int leading = 255 >>> (from & 7);
        int trailing = (255 << (7 - ((to - 1) & 7))) & 255;
        if (first == last) {
            output[first] = mark(output[first], leading & trailing);
        } else {
            output[first] = mark(output[first], leading);
            Arrays.fill(output, first + 1, last, (byte) ~white);
            output[last] = mark(output[last], trailing);
        }
    }

    /** Updates only the selected bits of a run boundary byte. / 런 경계 바이트의 선택한 비트만 바꾼다.
     * @param value existing output byte / 기존 출력 바이트
     * @param mask bit mask of black samples / 검정 샘플의 비트 마스크
     * @return updated output byte / 갱신한 출력 바이트
     */
    private byte mark(byte value, int mask) {
        return (byte) (blackIsOne ? value | mask : value & ~mask);
    }

    /** Reads an optional boolean filter parameter with its PDF default. / 기본값을 적용해 선택 불리언 필터 매개변수를 읽는다.
     * @param parameters validated filter dictionary or null / 검증한 필터 사전 또는 null
     * @param name PDF filter parameter name / PDF 필터 매개변수 이름
     * @param fallback value when absent / 항목이 없을 때의 값
     * @return boolean parameter / 불리언 매개변수
     * @throws PdfException when the parameter is not boolean / 매개변수가 불리언이 아닐 때
     */
    private static boolean flag(PdfObject parameters, String name, boolean fallback) throws PdfException {
        PdfObject value = PdfCatalog.missing(parameters) ? null : parameters.entries().get(name);
        if (PdfCatalog.missing(value)) {
            return fallback;
        }
        if (value.type != PdfObject.Type.BOOLEAN) {
            throw PdfLexer.error("Expected PDF CCITT boolean " + name, 0);
        }
        return value.booleanValue();
    }
}
