package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;

/** Reverses TIFF and PNG prediction after Flate or LZW decoding. / Flate 또는 LZW 해제 후 TIFF·PNG 예측을 되돌린다. */
final class PdfPredictor {

    /** True for byte-based PNG prediction, false for sample-based TIFF prediction. / 바이트 단위 PNG 예측이면 true, 샘플 단위 TIFF 예측이면 false. */
    private final boolean png;
    /** Number of color components per pixel. / 픽셀당 색 성분의 수. */
    private final int colors;
    /** Number of bits per color component. / 색 성분 하나의 비트 수. */
    private final int bits;
    /** Total components per row, including all colors. / 모든 색 성분을 포함한 행당 성분 수. */
    private final int samples;
    /** Number of bytes in one reconstructed row. / 복원된 한 행의 바이트 수. */
    private final int rowBytes;
    /** Distance in bytes to the matching neighboring byte for PNG prediction. / PNG 예측에서 왼쪽 대응 바이트까지의 거리. */
    private final int bytesPerPixel;

    /** Creates a predictor from validated dimensions. / 검증한 크기로 예측 복원기를 만든다.
     * @param png true for PNG prediction / PNG 예측이면 true
     * @param colors components per pixel / 픽셀당 성분 수
     * @param bits bits per component / 성분당 비트 수
     * @param samples components per row / 행당 성분 수
     * @param rowBytes packed bytes per row / 압축 배열 상태의 행당 바이트 수
     */
    private PdfPredictor(boolean png, int colors, int bits, int samples, int rowBytes) {
        this.png = png;
        this.colors = colors;
        this.bits = bits;
        this.samples = samples;
        this.rowBytes = rowBytes;
        this.bytesPerPixel = (colors * bits + 7) / 8;
    }

    /** Parses the optional predictor and its row dimensions from DecodeParms. / DecodeParms에서 선택 예측 종류와 행 크기를 읽는다.
     * @param parameters DecodeParms dictionary or null / DecodeParms 사전 또는 null
     * @return predictor, or null when prediction is disabled / 복원기 또는 예측을 사용하지 않으면 null
     * @throws PdfException on unsupported values or excessive row size / 잘못된 값 또는 행 크기 한도 초과 시
     */
    static PdfPredictor read(PdfObject parameters) throws PdfException {
        long prediction = parameter(parameters, "Predictor", 1);
        if (prediction == 1) {
            return null;
        }
        if (prediction != 2 && (prediction < 10 || prediction > 15)) {
            throw invalid("Invalid PDF Predictor value");
        }
        long colors = parameter(parameters, "Colors", 1);
        long bits = parameter(parameters, "BitsPerComponent", 8);
        long columns = parameter(parameters, "Columns", 1);
        if (colors <= 0 || columns <= 0 || (bits != 1 && bits != 2 && bits != 4 && bits != 8 && bits != 16)) {
            throw invalid("Invalid PDF predictor row dimensions");
        }
        // 곱셈을 하기 전에 각 입력이 행 비트 예산을 넘는지 검사한다.
        long rowBudget = 8L * PdfFilters.outputLimit();
        if (colors > rowBudget / bits / columns) {
            throw new PdfException(PdfException.Kind.LIMIT_EXCEEDED, "PDF predictor row exceeds its byte budget");
        }
        int samples = (int) (colors * columns);
        int rowBytes = (int) ((samples * bits + 7) / 8);
        return new PdfPredictor(prediction >= 10, (int) colors, (int) bits, samples, rowBytes);
    }

    /** Gets the decoder budget when an encoded predictor byte precedes each row. / 각 행 앞에 예측 바이트가 있을 때의 해제 크기 한도를 구한다.
     * @param limit maximum reconstructed output bytes / 복원 출력의 최대 바이트 수
     * @return maximum bytes before prediction is removed / 예측을 제거하기 전 허용 바이트 수
     */
    int inputLimit(int limit) {
        if (!png) {
            return limit;
        }
        return Math.min(PdfFilters.outputLimit(), limit + limit / rowBytes);
    }

    /** Removes the selected predictor. The TIFF variant modifies its owned input in place. / 예측을 제거한다. TIFF 방식에서는 소유한 입력에 복원 결과를 덮어쓴다.
     * @param data decompressed predictor data / 압축을 푼 예측 데이터
     * @param limit output byte budget / 출력 바이트 예산
     * @return reconstructed rows / 복원한 행
     * @throws IOException on cancellation, malformed rows or excessive output / 중단·행 오류·출력 크기 한도 초과 시
     */
    byte[] undo(byte[] data, int limit) throws IOException {
        int encodedRow = png ? rowBytes + 1 : rowBytes;
        if (data.length % encodedRow != 0) {
            throw invalid("Truncated PDF predictor row");
        }
        int rows = data.length / encodedRow;
        int size = rows * rowBytes;
        PdfFilters.checkSize(size, limit);
        if (png) {
            return undoPng(data, rows, size);
        }
        undoTiff(data, rows);
        return data;
    }

    /** Reconstructs rows tagged with the five PNG algorithm selectors. / PNG 알고리즘 선택자 다섯 가지로 표시한 행을 복원한다.
     * @param encoded tagged predictor rows / 예측 종류를 표시한 행
     * @param rows row count / 행 수
     * @param size exact output byte length / 정확한 출력 바이트 길이
     * @return reconstructed rows without tags / 선택자 바이트를 뺀 복원 행
     * @throws IOException on cancellation or an invalid row tag / 중단되거나 행의 선택자가 잘못되었을 때
     */
    private byte[] undoPng(byte[] encoded, int rows, int size) throws IOException {
        byte[] decoded = new byte[size];
        int source = 0;
        // 각 행의 첫 바이트가 해당 행의 예측기 종류를 정한다.
        for (int row = 0; row < rows; row++) {
            int type = encoded[source++] & 255;
            if (type > 4) {
                throw invalid("Invalid PDF PNG predictor row tag");
            }
            int base = row * rowBytes;
            // 이미 복원한 왼쪽·위쪽·대각선 바이트를 사용해 현재 바이트를 되돌린다.
            for (int x = 0; x < rowBytes; x++) {
                if ((x & 4095) == 0) {
                    PdfInput.checkInterrupted();
                }
                int p = base + x;
                int left = x >= bytesPerPixel ? decoded[p - bytesPerPixel] & 255 : 0;
                int above = row > 0 ? decoded[p - rowBytes] & 255 : 0;
                int corner = row > 0 && x >= bytesPerPixel ? decoded[p - rowBytes - bytesPerPixel] & 255 : 0;
                int adjustment;
                switch (type) {
                    case 1: adjustment = left; break;
                    case 2: adjustment = above; break;
                    case 3: adjustment = (left + above) / 2; break;
                    case 4: adjustment = paeth(left, above, corner); break;
                    default: adjustment = 0; break;
                }
                decoded[p] = (byte) ((encoded[source++] & 255) + adjustment);
            }
        }
        return decoded;
    }

    /** Reconstructs horizontal TIFF differences independently for each color component. / 색 성분마다 TIFF의 수평 차분을 복원한다.
     * @param data owned packed row bytes / 소유한 행 바이트
     * @param rows row count / 행 수
     * @throws IOException on cancellation / 중단되었을 때
     */
    private void undoTiff(byte[] data, int rows) throws IOException {
        int mask = (1 << bits) - 1;
        // 행의 시작이 바이트 경계에 맞춰지므로 다음 행으로 넘어갈 때 예측을 시작한다.
        for (int row = 0; row < rows; row++) {
            PdfInput.checkInterrupted();
            int start = row * rowBytes;
            // 첫 픽셀은 유지하고 왼쪽 픽셀의 같은 색 성분을 더한다.
            for (int sample = colors; sample < samples; sample++) {
                if ((sample & 4095) == 0) {
                    PdfInput.checkInterrupted();
                }
                int here = sample * bits;
                int prior = (sample - colors) * bits;
                int restored = (component(data, start, here, mask) + component(data, start, prior, mask)) & mask;
                setComponent(data, start, here, mask, restored);
            }
        }
    }

    /** Reads an aligned or packed TIFF component from a row. / 행에서 바이트 경계 또는 압축 비트에 담긴 TIFF 성분을 읽는다.
     * @param data row data / 행 데이터
     * @param start row byte offset / 행 바이트 오프셋
     * @param bit component bit offset inside the row / 행 안 성분의 비트 오프셋
     * @param mask component bit mask / 성분 비트 마스크
     * @return unsigned component value / 부호 없는 성분 값
     */
    private int component(byte[] data, int start, int bit, int mask) {
        int index = start + (bit >>> 3);
        if (bits == 16) {
            return ((data[index] & 255) << 8) | (data[index + 1] & 255);
        }
        return (data[index] >>> (8 - bits - (bit & 7))) & mask;
    }

    /** Sets a TIFF component while preserving neighbor samples and unused padding bits. / 이웃 성분과 쓰지 않는 패딩 비트를 보존하면서 TIFF 성분을 설정한다.
     * @param data row data / 행 데이터
     * @param start row byte offset / 행 바이트 오프셋
     * @param bit component bit offset inside the row / 행 안 성분의 비트 오프셋
     * @param mask component bit mask / 성분 비트 마스크
     * @param value reconstructed component / 복원한 성분 값
     */
    private void setComponent(byte[] data, int start, int bit, int mask, int value) {
        int index = start + (bit >>> 3);
        if (bits == 16) {
            data[index] = (byte) (value >>> 8);
            data[index + 1] = (byte) value;
        } else {
            int shift = 8 - bits - (bit & 7);
            data[index] = (byte) ((data[index] & ~(mask << shift)) | (value << shift));
        }
    }

    /** Selects the closest PNG Paeth neighbor, with the order prescribed for ties. / PNG Paeth의 가장 가까운 이웃을 정하고 동률이면 지정 순서대로 선택한다.
     * @param left decoded byte to the left / 왼쪽 복원 바이트
     * @param above decoded byte above / 위쪽 복원 바이트
     * @param corner decoded upper-left byte / 왼쪽 위 복원 바이트
     * @return adjustment byte / 더할 바이트
     */
    private static int paeth(int left, int above, int corner) {
        int estimate = left + above - corner;
        int a = Math.abs(estimate - left);
        int b = Math.abs(estimate - above);
        int c = Math.abs(estimate - corner);
        if (a <= b && a <= c) {
            return left;
        }
        return b <= c ? above : corner;
    }

    /** Reads an optional direct integer parameter with its default. / 선택 직접 정수 매개변수를 기본값과 함께 읽는다.
     * @param parameters filter parameter dictionary / 필터 매개변수 사전
     * @param name parameter name / 매개변수 이름
     * @param defaultValue default when not specified / 생략 시 사용할 기본값
     * @return integer value / 정수 값
     * @throws PdfException if the object is not an integer / 객체가 정수가 아닐 때
     */
    static long parameter(PdfObject parameters, String name, long defaultValue) throws PdfException {
        PdfObject value = parameters == null || parameters.type != PdfObject.Type.DICTIONARY ? null : parameters.entries().get(name);
        if (PdfCatalog.missing(value)) {
            return defaultValue;
        }
        if (value.type != PdfObject.Type.INTEGER) {
            throw invalid("Expected PDF filter integer /" + name);
        }
        return value.integerValue();
    }

    /** Creates a prediction format error. / 예측 형식 오류를 만든다.
     * @param message diagnostic details / 진단 메시지
     * @return format failure / 형식 오류
     */
    private static PdfException invalid(String message) {
        return new PdfException(PdfException.Kind.INVALID_FORMAT, message);
    }
}
