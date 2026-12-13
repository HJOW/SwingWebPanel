package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Stores a black-is-one JBIG2 bitmap with aligned rows and packed-byte composition. / 행을 정렬한 검정 1의 JBIG2 비트맵을 저장하고 바이트 단위로 합성한다. */
final class PdfJbig2Bitmap {
    /** Maximum side, including collective symbol and pattern bitmaps. / 심벌·패턴 집합 비트맵을 포함한 최대 변 길이. */
    private static final int MAX_SIDE = 262144;
    /** Maximum sample area of a single decode or composition buffer. / 디코딩 또는 합성 버퍼 하나의 최대 샘플 면적. */
    private static final long MAX_PIXELS = 64L * 1024 * 1024;

    /** Width of the meaningful bits in each row. / 한 행의 유효 비트 너비. */
    final int width;
    /** Number of rows. / 행 수. */
    final int height;
    /** Byte stride including incomplete-byte padding. / 바이트가 채워지지 않은 영역을 포함한 행 간격. */
    final int stride;
    /** Row-major, high-bit-first data with one bit per pixel. / 행 우선 상위 비트 순서의 화소당 1비트 데이터. */
    private final byte[] data;

    /** Creates a bounded bitmap with every sample set to the declared default. / 각 샘플을 선언한 기본값으로 채운 한정 비트맵을 만든다.
     * @param width pixel width / 화소 너비
     * @param height pixel height / 화소 높이
     * @param black whether to initialize samples to one / 샘플을 1로 초기화할지 여부
     * @throws IOException on excessive dimensions or cancellation / 치수 초과 또는 작업 중단 시
     */
    PdfJbig2Bitmap(int width, int height, boolean black) throws IOException {
        this.width = dimension(width, 0);
        this.height = dimension(height, 0);
        stride = (width + 7) >>> 3;
        long length = (long) stride * height;
        if ((long) width * height > MAX_PIXELS || length > PdfFilters.outputLimit()) {
            throw PdfLexer.limit("PDF JBIG2 bitmap exceeds its sample or byte limit", 0);
        }
        PdfInput.checkInterrupted();
        data = new byte[(int) length];
        if (black) {
            Arrays.fill(data, (byte) 255);
            int remainder = width & 7;
            if (remainder != 0) {
                byte last = (byte) (255 << (8 - remainder));
                // 실제로 존재하는 비트만 검정으로 초기화하고 마지막 바이트의 채움 비트는 0으로 둔다.
                for (int row = stride - 1; row < data.length; row += stride) {
                    if ((row / stride & 4095) == 0) {
                        PdfInput.checkInterrupted();
                    }
                    data[row] = last;
                }
            }
        }
    }

    /** Checks one dimension before converting to a Java array index. / Java 배열 색인으로 바꾸기 전에 치수 하나를 확인한다.
     * @param value source dimension / 원본 치수
     * @param offset input address for diagnostics / 진단에 사용할 입력 주소
     * @return bounded dimension / 한정된 치수
     * @throws PdfException if the dimension does not fit the decoder limits / 치수가 디코더 한도에 맞지 않을 때
     */
    static int dimension(long value, int offset) throws PdfException {
        if (value < 0 || value > MAX_SIDE) {
            throw PdfLexer.limit("Invalid or excessive PDF JBIG2 bitmap dimension", offset);
        }
        return (int) value;
    }

    /** Decodes a bitmap using the shared T.6 code and advances the JBIG2 payload to the next byte. / 공용 T.6 부호로 비트맵을 해석하고 JBIG2 본문을 다음 바이트로 옮긴다.
     * @param input MMR payload followed by any independently framed data / MMR 본문과 뒤에 이어지는 별도 데이터
     * @param width width in pixels / 화소 너비
     * @param height height in rows / 행 높이
     * @param fixedLength whether input is already limited to this MMR bitmap / 입력 범위를 이 MMR 비트맵 크기로 미리 제한했는지 여부
     * @return decoded bitmap using JBIG2 polarity / JBIG2 극성으로 해석한 비트맵
     * @throws IOException on an invalid stream, cancellation or bitmap limits / 스트림 오류·중단 또는 비트맵 한도 초과 시
     */
    static PdfJbig2Bitmap mmr(Cursor input, int width, int height, boolean fixedLength) throws IOException {
        PdfJbig2Bitmap image = new PdfJbig2Bitmap(width, height, false);
        PdfFilters.Source source = new PdfFilters.Source(input.bytes, input.position, input.end);
        PdfFax.decodeMmr(source, width, height, fixedLength, image.data);
        input.skip(source.consumed - source.start);
        return image;
    }

    /** Reads raw packed black-is-one rows from an aligned, bounded member. / 정렬한 한정 멤버의 원시 검정 1 행을 읽는다.
     * @param input start of the rows / 행 데이터 시작점
     * @param width meaningful pixels per row / 행당 유효 화소 수
     * @param height number of rows / 행 수
     * @return raw bitmap / 원시 비트맵
     * @throws IOException if the data is truncated, too large or cancelled / 데이터가 잘렸거나 과도하거나 중단된 경우
     */
    static PdfJbig2Bitmap raw(Cursor input, int width, int height) throws IOException {
        PdfJbig2Bitmap image = new PdfJbig2Bitmap(width, height, false);
        Cursor rows = input.take(image.data.length);
        System.arraycopy(rows.bytes, rows.position, image.data, 0, image.data.length);
        return image;
    }

    /** Reports bytes in the byte-aligned rows of a bounded bitmap. / 범위를 제한한 비트맵을 바이트 정렬한 행의 바이트 수를 반환한다.
     * @param width meaningful pixels per row / 행당 유효 화소 수
     * @param height number of rows / 행 수
     * @return packed row bytes / 압축한 행 바이트
     */
    static long packedSize(int width, int height) {
        return (long) ((width + 7) >>> 3) * height;
    }

    /** Reads a sample, using zero outside the bitmap for arithmetic templates. / 산술 템플릿에서 경계 밖을 0으로 두고 샘플을 읽는다.
     * @param x pixel column / 화소 열
     * @param y pixel row / 화소 행
     * @return one for black or zero for white and outside samples / 검정은 1, 흰색과 범위 밖은 0
     */
    int sample(long x, long y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return 0;
        }
        int column = (int) x;
        return data[(int) y * stride + (column >>> 3)] >>> (7 - (column & 7)) & 1;
    }

    /** Sets a validated sample in the bitmap. / 범위를 검증한 위치의 비트맵 샘플을 설정한다.
     * @param x pixel column within bounds / 범위 안의 화소 열
     * @param y pixel row within bounds / 범위 안의 화소 행
     * @param value zero or one / 0 또는 1
     */
    void set(int x, int y, int value) {
        int index = y * stride + (x >>> 3);
        int shift = 7 - (x & 7);
        int mask = 1 << shift;
        data[index] = (byte) ((data[index] & ~mask) | value << shift);
    }

    /** Copies the previous row into a typically predicted row. / 전형 예측을 쓰는 행에 직전 행을 복사한다.
     * @param row destination row, with zero indicating an all-white predecessor / 대상 행, 0이면 이전 행 전체가 흰색
     */
    void repeatPreviousRow(int row) {
        if (row > 0) {
            System.arraycopy(data, (row - 1) * stride, data, row * stride, stride);
        }
    }

    /** Copies a rectangle using white pixels outside the source bounds. / 원본 경계 밖에서 흰색을 사용해 사각형을 복사한다.
     * @param x source column of the new bitmap's origin / 새 비트맵 원점의 원본 열
     * @param y source row of the new bitmap's origin / 새 비트맵 원점의 원본 행
     * @param requestedWidth width of the copy / 복사 너비
     * @param requestedHeight height of the copy / 복사 높이
     * @return independent bitmap of the requested dimensions / 요청한 치수의 독립 비트맵
     * @throws IOException on excessive dimensions or cancellation / 치수 초과 또는 작업 중단 시
     */
    PdfJbig2Bitmap slice(long x, long y, int requestedWidth, int requestedHeight) throws IOException {
        PdfJbig2Bitmap result = new PdfJbig2Bitmap(requestedWidth, requestedHeight, false);
        if (x < width && y < height && x > -requestedWidth && y > -requestedHeight) {
            result.combine(this, -x, -y, Operation.REPLACE);
        }
        return result;
    }

    /** Combines a different bitmap at the given offset, clipping to the destination. / 개별 비트맵을 지정한 위치에서 대상 영역으로 잘라 합성한다.
     * @param source input bitmap / 입력 비트맵
     * @param x horizontal destination offset / 대상 가로 위치
     * @param y vertical destination offset / 대상 세로 위치
     * @param operation bitwise combination to apply / 적용할 비트 합성 연산
     * @throws IOException on cancellation / 작업 중단 시
     */
    void combine(PdfJbig2Bitmap source, long x, long y, Operation operation) throws IOException {
        combineColumns(source, 0, source.width, x, y, operation);
    }

    /** Combines a validated span of source columns without copying the source bitmap. / 원본 비트맵을 복사하지 않고 검증한 열 범위를 합성한다.
     * @param source input bitmap / 입력 비트맵
     * @param sourceLeft first column in the source span / 원본 범위의 첫 열
     * @param span number of valid columns from that position / 해당 위치에서 시작하는 유효 열 수
     * @param x horizontal destination offset / 대상 가로 위치
     * @param y vertical destination offset / 대상 세로 위치
     * @param operation bitwise combination to apply / 적용할 비트 합성 연산
     * @throws IOException on cancellation / 작업 중단 시
     */
    void combineColumns(PdfJbig2Bitmap source, int sourceLeft, int span, long x, long y, Operation operation) throws IOException {
        // 겹치는 범위가 있을 때만 좌표를 정수 색인으로 바꾼다.
        if (x >= width || y >= height || x <= -span || y <= -source.height
                || width == 0 || height == 0 || span == 0 || source.height == 0) {
            return;
        }
        int left = (int) Math.max(0L, x);
        int top = (int) Math.max(0L, y);
        int right = (int) Math.min(width, x + span);
        int bottom = (int) Math.min(height, y + source.height);
        int first = left >>> 3;
        int last = (right - 1) >>> 3;
        int firstMask = 255 >>> (left & 7);
        int lastMask = 255 << ((8 - (right & 7)) & 7) & 255;
        // 겹치는 행마다 원본에서 정렬한 바이트를 읽고 대상의 양쪽 경계 비트를 보호한다.
        for (int row = top; row < bottom; row++) {
            PdfInput.checkInterrupted();
            int destination = row * stride;
            int sourceRow = (row - (int) y) * source.stride;
            int sourceColumn = sourceLeft + (first << 3) - (int) x;
            // 대상 바이트에 대응하는 원본 비트들을 정렬해 결합한다.
            for (int column = first; column <= last; column++) {
                int mask = 255;
                if (column == first) {
                    mask &= firstMask;
                }
                if (column == last) {
                    mask &= lastMask;
                }
                int previous = data[destination + column] & 255;
                int next = source.octet(sourceRow, sourceColumn);
                data[destination + column] = (byte) ((previous & ~mask) | (operation.apply(previous, next) & mask));
                sourceColumn += 8;
            }
        }
    }

    /** Aligns eight bits from a row and fills missing neighbors with zero. / 한 행의 8비트를 정렬하고 없는 이웃은 0으로 채운다.
     * @param row index of the first byte of the source row / 원본 행 첫 바이트의 색인
     * @param x position of the leftmost requested bit / 요청한 맨 왼쪽 비트 위치
     * @return aligned byte from zero through 255 / 0부터 255까지의 정렬한 바이트
     */
    private int octet(int row, int x) {
        int column = x >> 3;
        int shift = x & 7;
        int first = column < 0 || column >= stride ? 0 : data[row + column] & 255;
        if (shift == 0) {
            return first;
        }
        int next = column + 1;
        int second = next < 0 || next >= stride ? 0 : data[row + next] & 255;
        return (first << shift | second >>> (8 - shift)) & 255;
    }

    /** Exports PDF image bytes where sample zero is black. / 샘플 0이 검정인 PDF 이미지 바이트를 내보낸다.
     * @return independent PDF samples with white padding in the last byte / 마지막 바이트의 채움이 흰색인 독립 PDF 샘플
     * @throws IOException on cancellation / 작업 중단 시
     */
    byte[] pdfSamples() throws IOException {
        byte[] samples = new byte[data.length];
        // JBIG2 내부의 검정 1을 일반 PDF 회색 샘플의 검정 0으로 바꾼다.
        for (int i = 0; i < data.length; i++) {
            if ((i & 4095) == 0) {
                PdfInput.checkInterrupted();
            }
            samples[i] = (byte) ~data[i];
        }
        return samples;
    }

    /** Lists the T.88 external and internal bitwise combination operators in encoded order. / T.88 외부 및 내부 비트 합성 연산을 인코딩 순서대로 나열한다. */
    enum Operation {
        /** Bitwise union. / 비트별 합집합. */
        OR,
        /** Bitwise intersection. / 비트별 교집합. */
        AND,
        /** Bitwise exclusive OR. / 비트별 배타적 OR. */
        XOR,
        /** Bitwise equality operation. / 비트별 동등 연산. */
        XNOR,
        /** Replacement with the source bits. / 원본 비트로 교체. */
        REPLACE;

        /** Reads an encoded operation and rejects reserved values. / 부호화한 연산 값을 읽고 예약 값을 거부한다.
         * @param code encoded combination operator / 부호화 합성 연산 값
         * @param offset source address for diagnostics / 진단에 사용할 원본 위치
         * @return corresponding operation / 대응하는 연산
         * @throws PdfException if the code is reserved / 부호가 예약 값일 때
         */
        static Operation fromCode(int code, int offset) throws PdfException {
            if (code < 0 || code > 4) {
                throw PdfLexer.error("Invalid PDF JBIG2 bitmap combination operator", offset);
            }
            return values()[code];
        }

        /** Applies this operator independently to every bit. / 모든 비트에 이 연산을 독립적으로 적용한다.
         * @param destination current destination bits / 기존 대상 비트
         * @param source incoming bits / 들어오는 비트
         * @return combined bits before the caller reapplies the clip mask / 호출자가 클립을 적용하기 전 합성 비트
         */
        int apply(int destination, int source) {
            switch (this) {
                case OR: return destination | source;
                case AND: return destination & source;
                case XOR: return destination ^ source;
                case XNOR: return ~(destination ^ source);
                default: return source;
            }
        }
    }
}
