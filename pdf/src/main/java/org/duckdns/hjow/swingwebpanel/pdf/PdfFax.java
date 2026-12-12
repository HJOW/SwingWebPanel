package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;

/** Decodes the bilevel sample rows of the PDF CCITTFax filter. / PDF CCITTFax 필터의 이진 색 샘플 행을 해석한다. */
final class PdfFax {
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

    /** Records validated row dimensions and PDF fax framing options. / 검증한 행 치수와 PDF 팩스 프레이밍 옵션을 보관한다.
     * @param source byte range containing the coded stream / 부호화 스트림의 바이트 구간
     * @param parameters filter parameters or null / 필터 매개변수 또는 null
     * @param image validated output image grid / 검증한 출력 이미지 격자
     * @throws PdfException on invalid dimensions or unsupported coding / 치수 오류 또는 부호 방식 미지원 시
     */
    private PdfFax(PdfFilters.Source source, PdfObject parameters, PdfImage image) throws PdfException {
        if (image.precision() != 1 || image.components() != 1) {
            throw PdfLexer.error("PDF CCITT requires one one-bit component", source.start);
        }
        long width = PdfPredictor.parameter(parameters, "Columns", 1728);
        long height = PdfPredictor.parameter(parameters, "Rows", 0);
        requireEob = flag(parameters, "EndOfBlock", true);
        if (width != image.width || height < 0 || (!requireEob && height != 0 && height != image.height)) {
            throw PdfLexer.error("PDF CCITT rows or columns do not match image dimensions", source.start);
        }
        if (PdfPredictor.parameter(parameters, "K", 0) != 0 || PdfPredictor.parameter(parameters, "DamagedRowsBeforeError", 0) != 0) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF CCITT two-dimensional coding or row recovery");
        }
        bits = new PdfFaxBits(source);
        columns = image.width;
        stride = (columns + 7) / 8;
        blackIsOne = flag(parameters, "BlackIs1", false);
        white = blackIsOne ? 0 : (byte) 255;
        requireEol = flag(parameters, "EndOfLine", false);
        byteAlign = flag(parameters, "EncodedByteAlign", false);
    }

    /** Decodes rows and reports the first byte after the fax member. / 행을 해석하고 팩스 멤버 뒤 첫 바이트를 기록한다.
     * @param source encoded stream range / 인코딩 스트림 구간
     * @param parameters filter parameters or null / 필터 매개변수 또는 null
     * @param image expected image sample layout / 기대 이미지 샘플 배치
     * @return packed top-to-bottom image bytes / 위에서 아래 순서의 압축 이미지 바이트
     * @throws IOException on invalid data, cancellation or limits / 데이터 오류·중단 또는 한도 초과 시
     */
    static byte[] decode(PdfFilters.Source source, PdfObject parameters, PdfImage image) throws IOException {
        PdfFax decoder = new PdfFax(source, parameters, image);
        byte[] rows = decoder.rows(image.height);
        source.consumed = decoder.bits.consumed();
        return rows;
    }

    /** Reads the expected scan lines and any mandatory return-to-control marker. / 기대한 스캔 행과 필수인 경우 제어 복귀 표식을 읽는다.
     * @param height number of output rows / 출력 행 수
     * @return packed output rows / 바이트로 압축한 출력 행
     * @throws IOException on truncation, malformed rows or cancellation / 잘림·행 데이터 오류 또는 중단 시
     */
    private byte[] rows(int height) throws IOException {
        byte[] output = new byte[height * stride];
        Arrays.fill(output, white);
        boolean framed = requireEol;
        // 첫 줄부터 차례로 행 경계를 해석하고 흰색과 검정 런을 쓴다.
        for (int row = 0; row < height; row++) {
            PdfInput.checkInterrupted();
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
            framed |= marker;
            oneDimensional(output, row * stride);
        }
        if (requireEob) {
            // T.4의 제어 복귀 표식은 마지막 부호화 행 뒤의 연속 EOL 여섯 개다.
            for (int i = 0; i < 6; i++) {
                if (!bits.endOfLine()) {
                    throw PdfLexer.error("Missing PDF CCITT return-to-control marker", bits.position() >>> 3);
                }
            }
        }
        return output;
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
            int next = position + PdfFaxCodes.run(bits, black, columns - position);
            if (black) {
                paintBlack(output, row, position, next);
            }
            position = next;
            black = !black;
        }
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
