package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxGeometry.Bounds;

/** Holds decoded JPEG 2000 image components at their native grids and precision. / 디코딩한 JPEG 2000 이미지 성분을 원래 격자와 정밀도로 보관한다. */
final class PdfJpxImage {
    /** Image and tile reference geometry. / 이미지 및 타일의 기준 영역. */
    final PdfJpxGeometry geometry;
    /** Reconstructed plane for each codestream component. / 코드스트림 성분별 복원 평면. */
    final Component[] components;

    /** Checks the combined sample budget and allocates the native component planes. / 총 샘플 한도를 확인하고 원래 성분 평면을 할당한다.
     * @param geometry SIZ dimensions and coded component declarations / SIZ 치수와 부호화 성분 선언
     * @param sampling effective reconstructed component descriptions / 복원 성분의 적용 정의
     * @param decoded component descriptions before non-linearity transforms / 비선형 변환 전의 성분 정의
     * @param registration optional CRG fractions by component / 성분별 선택 CRG 분수
     * @throws PdfException if full image storage would exceed the decoder limit / 전체 이미지 저장량이 디코더 한도를 초과할 때
     */
    private PdfJpxImage(PdfJpxGeometry geometry, PdfJpxGeometry.Component[] sampling,
            PdfJpxGeometry.Component[] decoded, int[] registration) throws PdfException {
        this.geometry = geometry;
        Bounds[] bounds = new Bounds[sampling.length];
        long count = 0;
        // 전 성분의 실제 샘플 양을 할당 전에 합산한다.
        for (int c = 0; c < bounds.length; c++) {
            bounds[c] = sampling[c].bounds(geometry.image);
            count += (long) bounds[c].width() * bounds[c].height();
        }
        if (count > Runtime.getRuntime().maxMemory() / 32) {
            throw PdfLexer.limit("PDF JPEG 2000 image component buffers exceed their sample limit", 0);
        }
        components = new Component[bounds.length];
        // 성분별 샘플 수와 정밀도를 그대로 보존하는 평면을 만든다.
        for (int c = 0; c < components.length; c++) {
            int phase = registration == null || c >= registration.length ? 0 : registration[c];
            components[c] = new Component(sampling[c], decoded[c], bounds[c], phase);
        }
    }

    /** Decodes one framed image through packet, wavelet and component reconstruction. / 구간이 정해진 이미지의 패킷·웨이블릿·성분 재구성을 적용한다.
     * @param container JPEG 2000 container with one available codestream / 코드스트림 한 개를 제공하는 JPEG 2000 컨테이너
     * @return decoded image planes before color-space interpretation / 색 공간 해석 전의 복원한 이미지 평면
     * @throws IOException if decoding is interrupted or input is malformed / 디코딩이 중단되거나 입력이 잘못되었을 때
     */
    static PdfJpxImage decode(PdfJpxContainer container) throws IOException {
        return decode(container, 0, 0, null, 0);
    }

    /** Decodes the image after checking its reference dimensions against the PDF dictionary. / PDF 사전과 기준 치수를 확인한 뒤 이미지를 디코딩한다.
     * @param container parsed JPEG 2000 source / 해석한 JPEG 2000 원본
     * @param width expected PDF image width or zero if unspecified / 예상 PDF 이미지 너비 또는 미지정이면 0
     * @param height expected PDF image height or zero if unspecified / 예상 PDF 이미지 높이 또는 미지정이면 0
     * @param content optional page work budget / 선택 쪽 작업 한도
     * @param offset PDF operator position / PDF 연산자 위치
     * @return reconstructed native sample planes / 복원한 원래 샘플 평면
     * @throws IOException when dimensions or encoded image bytes are invalid / 치수 또는 인코딩 이미지 바이트가 올바르지 않을 때
     */
    static PdfJpxImage decode(PdfJpxContainer container, int width, int height, PdfContent content, long offset) throws IOException {
        PdfJpxCodestream stream = PdfJpxCodestream.read(container);
        if (width != 0 && (width != stream.geometry.image.width() || height != stream.geometry.image.height())) {
            throw PdfLexer.error("PDF JPEG 2000 dimensions disagree with the image dictionary", 0);
        }
        PdfJpxPacketHeaders.Packed[] mainHeaders = PdfJpxPacketHeaders.main(stream);
        PdfJpxTileSamples.Work work = new PdfJpxTileSamples.Work(content, offset);
        PdfJpxGeometry.Component[] decoded = outputSampling(stream);
        PdfJpxNlt[][] nonlinearity = PdfJpxNlt.resolve(stream, decoded);
        PdfJpxGeometry.Component[] sampling = finalSampling(decoded, nonlinearity);
        checkDeclaredDepths(container, sampling);
        PdfJpxImage image = new PdfJpxImage(stream.geometry, sampling, decoded, stream.registration);
        // 타일의 임시 데이터를 사용하는 동안 복원하고 최종 성분 평면에 복사한다.
        for (int i = 0; i < stream.tiles.length; i++) {
            PdfInput.checkInterrupted();
            image.readTile(stream, i, mainHeaders, work, nonlinearity == null ? null : nonlinearity[i]);
        }
        return image;
    }

    /** Determines the output grids and depths after the optional array transform. / 선택 배열 변환 뒤의 출력 격자와 정밀도를 결정한다.
     * @param stream parsed codestream with tile transforms / 타일 변환 정보를 해석한 코드스트림
     * @return sampling descriptions in output component order / 출력 성분 순서의 샘플링 정의
     * @throws PdfException if incompatible grids or mixed output counts prevent reconstruction / 호환되지 않는 격자나 출력 수 불일치로 복원할 수 없을 때
     */
    private static PdfJpxGeometry.Component[] outputSampling(PdfJpxCodestream stream) throws PdfException {
        PdfJpxGeometry.Component[] nativeSampling = stream.geometry.components;
        int[] depths = stream.outputDepths();
        if (depths == null) {
            return nativeSampling;
        }
        boolean transformed = false;
        boolean ordinary = false;
        // 타일마다 변환 적용 여부를 확인해 최종 평면의 격자를 정한다.
        for (PdfJpxCodestream.Tile tile : stream.tiles) {
            transformed |= tile.transform != null;
            ordinary |= tile.transform == null;
        }
        if (ordinary && depths.length != nativeSampling.length) {
            throw PdfLexer.error("Inconsistent PDF JPEG 2000 reconstructed component count", 0);
        }
        if (transformed) {
            PdfJpxGeometry.Component first = nativeSampling[0];
            // 비가역 행렬은 같은 공간 위치에 놓인 입력 샘플들을 결합한다.
            for (PdfJpxGeometry.Component component : nativeSampling) {
                if (component.horizontal != first.horizontal || component.vertical != first.vertical) {
                    throw PdfLexer.error("Incompatible PDF JPEG 2000 array-transform grids", 0);
                }
            }
        }
        PdfJpxGeometry.Component[] sampling = new PdfJpxGeometry.Component[depths.length];
        // 변환을 적용하는 경우 모든 출력은 입력과 공유한 격자를 사용한다.
        for (int c = 0; c < sampling.length; c++) {
            PdfJpxGeometry.Component source = nativeSampling[transformed ? 0 : c];
            sampling[c] = new PdfJpxGeometry.Component((depths[c] & 127) + 1, (depths[c] & 128) != 0,
                    source.horizontal, source.vertical);
        }
        return sampling;
    }

    /** Finds a shared output depth for each component across the tile NLT declarations. / 타일 NLT 선언 전체에 맞는 성분별 공통 출력 정밀도를 찾는다.
     * @param decoded component descriptions before NLT / NLT 전의 성분 정의
     * @param nonlinearity optional transforms by tile and component / 타일 및 성분별 선택 변환
     * @return final sampling domains on the same grids / 같은 격자의 최종 샘플링 정의역
     * @throws PdfException if a combined output domain exceeds supported precision / 합친 출력 정의역이 지원 정밀도를 초과할 때
     */
    private static PdfJpxGeometry.Component[] finalSampling(PdfJpxGeometry.Component[] decoded, PdfJpxNlt[][] nonlinearity)
            throws PdfException {
        if (nonlinearity == null) {
            return decoded;
        }
        PdfJpxGeometry.Component[] sampling = new PdfJpxGeometry.Component[decoded.length];
        // 원래 격자는 유지하고 타일들이 선언하는 부호 및 정밀도 범위를 합친다.
        for (int c = 0; c < sampling.length; c++) {
            PdfJpxGeometry.Component previous = decoded[c];
            long minimum = Long.MAX_VALUE;
            long maximum = Long.MIN_VALUE;
            // NLT가 취소되거나 없으면 이전 단계의 원래 정의역을 사용한다.
            for (PdfJpxNlt[] tile : nonlinearity) {
                PdfJpxNlt point = tile[c];
                minimum = Math.min(minimum, point == null ? previous.minimum() : point.minimum);
                maximum = Math.max(maximum, point == null ? previous.maximum() : point.maximum);
            }
            boolean signed = minimum < 0;
            long magnitude = signed ? Math.max(-minimum - 1, maximum) : maximum;
            int precision = (signed ? 65 : 64) - Long.numberOfLeadingZeros(magnitude);
            if (precision > 38) {
                throw PdfLexer.limit("PDF JPEG 2000 non-linearity output precision exceeds its limit", 0);
            }
            sampling[c] = new PdfJpxGeometry.Component(precision, signed, previous.horizontal, previous.vertical);
        }
        return sampling;
    }

    /** Confirms that the container describes the output components. / 컨테이너가 출력 성분을 설명하는지 확인한다.
     * @param container optional component declarations for a boxed image / 상자형 이미지의 선택 성분 선언
     * @param sampling reconstructed component sampling in output order / 출력 순서의 복원 성분 샘플링
     * @throws PdfException if the output component depths disagree with the header / 출력 성분 정밀도가 머리부와 불일치할 때
     */
    private static void checkDeclaredDepths(PdfJpxContainer container, PdfJpxGeometry.Component[] sampling) throws PdfException {
        int[] declared = container.componentBits;
        if (declared == null) {
            return;
        }
        if (declared.length != sampling.length) {
            throw PdfLexer.error("PDF JPEG 2000 output component count disagrees with its image header", 0);
        }
        // 부호 비트와 정밀도를 합쳐 컨테이너가 선언한 출력 성분과 비교한다.
        for (int c = 0; c < declared.length; c++) {
            PdfJpxGeometry.Component component = sampling[c];
            int depth = component.precision - 1 | (component.signed ? 128 : 0);
            if (depth != declared[c]) {
                throw PdfLexer.error("PDF JPEG 2000 output depth disagrees with its image header", 0);
            }
        }
    }

    /** Reconstructs one tile and transfers it to the full image planes. / 타일 하나를 복원한 뒤 전체 이미지 평면에 복사한다.
     * @param stream parsed codestream / 해석한 코드스트림
     * @param index tile index / 타일 색인
     * @param mainHeaders optional main PPM groups / 주 머리부의 선택 PPM 그룹
     * @param work shared reconstruction work budget / 공유 복원 작업량 한도
     * @param nonlinearity optional reverse point transform for each output / 출력마다 적용하는 선택 점 역변환
     * @throws IOException on interruption or invalid component or packet data / 중단 또는 성분·패킷 데이터 오류 시
     */
    private void readTile(PdfJpxCodestream stream, int index, PdfJpxPacketHeaders.Packed[] mainHeaders,
            PdfJpxTileSamples.Work work, PdfJpxNlt[] nonlinearity) throws IOException {
        PdfJpxPackets packets = PdfJpxPackets.readTile(stream, index, mainHeaders);
        PdfJpxCodestream.Tile tile = stream.tiles[index];
        if (tile.transform != null) {
            readTransformedTile(packets, tile, work, nonlinearity);
            return;
        }
        PdfJpxOptions.Effective options = tile.options;
        if (options.coding.colorTransform) {
            validateTransform(options);
            double[] first = PdfJpxTileSamples.reconstruct(packets, options, 0, work);
            double[] second = PdfJpxTileSamples.reconstruct(packets, options, 1, work);
            double[] third = PdfJpxTileSamples.reconstruct(packets, options, 2, work);
            work.take((long) first.length * 3);
            inverseTransform(first, second, third, options.styles[0].reversible);
            writeOrdinary(packets, 0, first, nonlinearity);
            writeOrdinary(packets, 1, second, nonlinearity);
            writeOrdinary(packets, 2, third, nonlinearity);
        }
        // 변환에 참여하지 않는 성분은 하나씩 복원해 바로 저장한다.
        for (int c = options.coding.colorTransform ? 3 : 0; c < components.length; c++) {
            double[] samples = PdfJpxTileSamples.reconstruct(packets, options, c, work);
            writeOrdinary(packets, c, samples, nonlinearity);
        }
    }

    /** Stores a conventional component after applying its coded unsigned level shift. / 부호화한 부호 없는 레벨 이동을 적용해 일반 성분을 저장한다.
     * @param packets decoded tile packet grid / 디코딩한 타일 패킷 격자
     * @param index component index, the same before and after this transform / 이 변환 전후에 같은 성분 색인
     * @param values reconstructed component samples / 복원 성분 샘플
     * @param nonlinearity optional set of transforms for this tile / 이 타일의 선택 변환 모음
     */
    private void writeOrdinary(PdfJpxPackets packets, int index, double[] values, PdfJpxNlt[] nonlinearity) {
        PdfJpxPacketGrid.Component input = packets.grid.components[index];
        long dc = input.sampling.signed ? 0 : 1L << (input.sampling.precision - 1);
        components[index].write(input.bounds, values, dc, nonlinearity == null ? null : nonlinearity[index]);
    }

    /** Reconstructs a tile through its single matrix and offset stage. / 행렬과 오프셋 한 단계로 타일을 복원한다.
     * @param packets decoded tile packet grid / 디코딩한 타일 패킷 격자
     * @param tile active tile coding and transform parameters / 적용 타일 부호화 및 변환 매개변수
     * @param work shared coefficient and matrix work budget / 공유 계수·행렬 작업량 한도
     * @param nonlinearity optional set of transforms for this tile / 이 타일의 선택 변환 모음
     * @throws IOException on damaged coefficients, interruption or resource limits / 계수가 손상되거나 중단 또는 자원 한도 초과 시
     */
    private void readTransformedTile(PdfJpxPackets packets, PdfJpxCodestream.Tile tile, PdfJpxTileSamples.Work work,
            PdfJpxNlt[] nonlinearity) throws IOException {
        PdfJpxMct transform = tile.transform;
        Bounds bounds = packets.grid.components[0].bounds;
        int pixels = bounds.width() * bounds.height();
        int inputCount = packets.grid.components.length;
        int columns = transform.inputs.length;
        int operations = transform.matrix == null ? 1 : columns;
        if ((long) pixels * inputCount > Runtime.getRuntime().maxMemory() / 32) {
            throw PdfLexer.limit("PDF JPEG 2000 transform input buffers exceed their sample limit", 0);
        }
        work.take((long) pixels * transform.outputs.length * operations);
        double[][] inputs = new double[inputCount][];
        // 열 목록이 같은 원본을 다시 참조하더라도 웨이블릿 합성은 한 번만 한다.
        for (int c = 0; c < inputs.length; c++) {
            inputs[c] = PdfJpxTileSamples.reconstruct(packets, tile.options, c, work);
        }
        double[] row = new double[pixels];
        boolean[] written = nonlinearity == null ? null : new boolean[components.length];
        // 하나의 버퍼를 모든 행에 재사용한다. 선언하지 않은 출력 평면은 NLT 입력 0이다.
        for (int c = 0; c < transform.outputs.length; c++) {
            PdfInput.checkInterrupted();
            double offset = transform.offsets == null ? 0 : transform.offsets[c];
            if (transform.matrix == null) {
                // 암묵 항등 행렬에서 대응하는 열이 없는 추가 출력의 계수는 모두 0이다.
                for (int p = 0; p < row.length; p++) {
                    row[p] = (c < columns ? inputs[transform.inputs[c]][p] : 0) + offset;
                }
            } else {
                int begin = c * columns;
                // 출력을 원래 샘플 위치의 선형 조합과 별도 DC 오프셋으로 계산한다.
                for (int p = 0; p < row.length; p++) {
                    double value = 0;
                    // 각 열이 지정한 공간 복원 성분을 행렬 계수와 곱한다.
                    for (int k = 0; k < columns; k++) {
                        value += inputs[transform.inputs[k]][p] * transform.matrix[begin + k];
                    }
                    if (Double.isNaN(value)) {
                        throw PdfLexer.error("Invalid PDF JPEG 2000 transformed sample", 0);
                    }
                    row[p] = value + offset;
                }
            }
            int output = transform.outputs[c];
            components[output].write(bounds, row, 0, nonlinearity == null ? null : nonlinearity[output]);
            if (written != null) {
                written[output] = true;
            }
        }
        if (written != null && transform.outputs.length < components.length) {
            Arrays.fill(row, 0);
            // 행렬이 만들지 않은 성분도 비선형 변환에서 0을 다른 값으로 바꿀 수 있다.
            for (int c = 0; c < written.length; c++) {
                if (!written[c] && nonlinearity[c] != null) {
                    components[c].write(bounds, row, 0, nonlinearity[c]);
                }
            }
        }
    }

    /** Verifies sample axes, precisions, and filter families for the first three components. / 첫 세 성분의 샘플 축·정밀도·필터 계열을 검증한다.
     * @param options effective transform settings / 적용한 변환 설정
     * @throws PdfException when three compatible tile components are unavailable / 호환되는 타일 성분 세 개가 없을 때
     */
    private void validateTransform(PdfJpxOptions.Effective options) throws PdfException {
        if (components.length < 3) {
            throw PdfLexer.error("Missing PDF JPEG 2000 transformed components", 0);
        }
        PdfJpxGeometry.Component first = geometry.components[0];
        // 세 성분 사이에 같은 위치의 샘플과 정밀도가 있어야 한다.
        for (int c = 1; c < 3; c++) {
            PdfJpxGeometry.Component current = geometry.components[c];
            if (first.horizontal != current.horizontal || first.vertical != current.vertical || first.precision != current.precision
                    || options.styles[0].reversible != options.styles[c].reversible) {
                throw PdfLexer.error("Incompatible PDF JPEG 2000 transformed component grids or filters", 0);
            }
        }
    }

    /** Applies the Annex G inverse component transform at each sample position. / 각 샘플 위치에 부속서 G의 성분 역변환을 적용한다.
     * @param y first plane, overwritten with the first output component / 첫 평면, 첫 출력 성분으로 덮어쓴다
     * @param cb second plane, overwritten with the second output component / 두 번째 평면, 두 번째 출력 성분으로 덮어쓴다
     * @param cr third plane, overwritten with the third output component / 세 번째 평면, 세 번째 출력 성분으로 덮어쓴다
     * @param reversible whether to use the integer reversible transform / 정수 가역 변환을 쓸지 여부
     */
    private static void inverseTransform(double[] y, double[] cb, double[] cr, boolean reversible) {
        if (reversible) {
            // 정수 내림을 이용해 녹색을 얻고 두 차이 성분을 다시 더한다.
            for (int i = 0; i < y.length; i++) {
                double green = y[i] - Math.floor((cb[i] + cr[i]) * 0.25);
                y[i] = green + cr[i];
                cr[i] = green + cb[i];
                cb[i] = green;
            }
        } else {
            // 실수 색차의 선형 조합으로 세 성분을 복원한다.
            for (int i = 0; i < y.length; i++) {
                double luma = y[i];
                double blueDifference = cb[i];
                double redDifference = cr[i];
                y[i] = luma + 1.402 * redDifference;
                cb[i] = luma - 0.34413 * blueDifference - 0.71414 * redDifference;
                cr[i] = luma + 1.772 * blueDifference;
            }
        }
    }

    /** A decoded component on its native sample grid. / 원래 샘플 격자에 있는 디코딩한 성분. */
    static final class Component {
        /** Native sample precision, signedness and spacing. / 원래 샘플의 정밀도·부호 여부·간격. */
        final PdfJpxGeometry.Component sampling;
        /** Sample numeric domain before the optional non-linearity transform. / 선택 비선형 변환 전 샘플의 수치 정의역. */
        private final PdfJpxGeometry.Component decoded;
        /** Absolute sample rectangle of the whole image component. / 전체 이미지 성분의 절대 샘플 사각형. */
        final Bounds bounds;
        /** Row-major rounded and level-shifted samples. / 행 우선으로 반올림하고 레벨을 복구한 샘플. */
        final long[] samples;
        /** Horizontal offset in units of the sample step divided by 65536. / 가로 샘플 간격을 65536으로 나눈 단위의 이동량. */
        final int horizontalOffset;
        /** Vertical offset in units of the sample step divided by 65536. / 세로 샘플 간격을 65536으로 나눈 단위의 이동량. */
        final int verticalOffset;

        /** Allocates a component which can preserve the entire supported integer sample range. / 지원하는 정수 샘플 전체 범위를 보존할 성분을 할당한다.
         * @param sampling original component description / 원래 성분 설명
         * @param decoded sample domain before the optional point transform / 선택 점 변환 전 원래 샘플 정의역
         * @param bounds full component bounds on its sample grid / 샘플 격자의 전체 성분 경계
         * @param registration paired horizontal and vertical registration fractions / 가로와 세로 등록 분수 쌍
         */
        private Component(PdfJpxGeometry.Component sampling, PdfJpxGeometry.Component decoded, Bounds bounds, int registration) {
            this.sampling = sampling;
            this.decoded = decoded;
            this.bounds = bounds;
            horizontalOffset = registration >>> 16;
            verticalOffset = registration & 65535;
            samples = new long[bounds.width() * bounds.height()];
        }

        /** Shifts unsigned levels, rounds samples and writes the tile on the native grid. / 부호 없는 레벨을 복구하고 반올림하여 타일을 원래 격자에 쓴다.
         * @param tile tile bounds in this component / 이 성분에서 타일 경계
         * @param values reconstructed tile samples before DC shift / DC 이동 전의 복원 타일 샘플
         * @param dc unsigned level shift or zero for array-transform output / 부호 없는 레벨 이동량, 배열 변환 출력에는 0
         * @param nonlinearity optional transform applied to the reconstructed integer sample / 복원한 정수 샘플에 적용할 선택 변환
         */
        private void write(Bounds tile, double[] values, long dc, PdfJpxNlt nonlinearity) {
            long min = decoded.minimum();
            long max = decoded.maximum();
            int width = tile.width();
            int destinationWidth = bounds.width();
            // 각 타일 행을 전체 성분의 절대 위치에 맞춘다.
            for (int y = 0; y < tile.height(); y++) {
                int target = (tile.top + y - bounds.top) * destinationWidth + tile.left - bounds.left;
                int source = y * width;
                // 원래 정밀도 범위로 제한하며 타일 계수를 샘플에 기록한다.
                for (int x = 0; x < width; x++) {
                    long value = (long) Math.rint(values[source + x] + dc);
                    value = Math.max(min, Math.min(max, value));
                    samples[target + x] = nonlinearity == null ? value : nonlinearity.sample(value, min, max);
                }
            }
        }
    }
}
