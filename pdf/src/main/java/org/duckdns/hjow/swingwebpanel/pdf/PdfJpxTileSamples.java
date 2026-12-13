package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxGeometry.Bounds;

/** Reconstructs an individual JPEG 2000 tile component from its coefficient bands. / 계수 서브밴드에서 JPEG 2000 타일 성분 한 개를 복원한다. */
final class PdfJpxTileSamples {
    /** Upper bound on coefficient and synthesis work over one image. / 이미지 하나의 계수·합성 작업량 상한. */
    private static final long MAX_WORK = 256L * 1024 * 1024;

    /** Prevents construction of this reconstruction utility. / 복원 도우미를 직접 만들지 못하게 한다. */
    private PdfJpxTileSamples() {
    }

    /** Decodes one component in tile coordinates before component and DC transforms. / 성분 변환과 DC 이동 전의 한 성분을 타일 좌표에서 디코딩한다.
     * @param packets parsed tile code blocks / 해석한 타일의 코드 블록
     * @param options tile coding options / 타일 부호화 설정
     * @param componentIndex index of the component to reconstruct / 복원할 성분의 색인
     * @param work shared reconstruction work budget across all tiles / 모든 타일이 공유하는 복원 작업량 한도
     * @return full-resolution row-major component samples in the tile / 타일의 전체 해상도 행 우선 성분 샘플
     * @throws IOException if decoding is interrupted, malformed or exceeds its limits / 디코딩 중단·코드 블록 오류 또는 한도 초과 시
     */
    static double[] reconstruct(PdfJpxPackets packets, PdfJpxOptions.Effective options, int componentIndex, Work work)
            throws IOException {
        PdfJpxPacketGrid.Component component = packets.grid.components[componentIndex];
        int width = component.bounds.width();
        int height = component.bounds.height();
        if ((long) width * height > Runtime.getRuntime().maxMemory() / 24) {
            throw PdfLexer.limit("PDF JPEG 2000 wavelet component exceeds its sample limit", 0);
        }
        if (width == 0 || height == 0) {
            return new double[0];
        }
        double[] scratch = component.resolutions.length == 1 ? null : new double[Math.max(width, height)];
        double[] previous = null;
        Bounds previousBounds = null;
        // LL부터 가장 높은 해상도로 올라가며 직전 결과와 새 서브밴드만 보존한다.
        for (int r = 0; r < component.resolutions.length; r++) {
            PdfJpxPacketGrid.Resolution resolution = component.resolutions[r];
            Bounds target = resolution.bounds;
            double[] samples = new double[target.width() * target.height()];
            boolean interleaved = r != 0;
            if (interleaved && previous.length != 0) {
                placeLow(previous, previousBounds, samples, target);
            }
            bands(packets, options, componentIndex, resolution, samples, interleaved, work);
            if (interleaved && samples.length != 0) {
                work.take((long) samples.length * (options.styles[componentIndex].reversible ? 5 : 12));
                synthesize(samples, target, scratch, options.styles[componentIndex].reversible);
            }
            previous = samples;
            previousBounds = target;
        }
        return previous;
    }

    /** Places the immediately coarser result at even coordinates in the finer grid. / 바로 전의 낮은 해상도 결과를 높은 해상도 격자의 짝수 좌표에 배치한다.
     * @param low lower-resolution coefficients / 낮은 해상도의 계수
     * @param lowBounds lower-resolution coordinates / 낮은 해상도의 좌표
     * @param output interleaved result buffer / 교차 배치 결과 버퍼
     * @param target finer-resolution coordinates / 높은 해상도의 좌표
     */
    private static void placeLow(double[] low, Bounds lowBounds, double[] output, Bounds target) {
        int width = target.width();
        int lowWidth = lowBounds.width();
        int left = 2 * lowBounds.left - target.left;
        int top = 2 * lowBounds.top - target.top;
        // 낮은 해상도의 행을 높은 해상도의 짝수 행으로 대응한다.
        for (int y = 0; y < lowBounds.height(); y++) {
            int dst = (top + 2 * y) * width + left;
            int src = y * lowWidth;
            // 각 낮은 해상도 열을 높은 해상도에서 한 칸씩 건너뛰며 복사한다.
            for (int x = 0; x < lowWidth; x++) {
                output[dst + 2 * x] = low[src + x];
            }
        }
    }

    /** Decodes each included block and places its band coefficients. / 포함된 각 블록을 복원하고 서브밴드 계수를 배치한다.
     * @param packets parsed tile precincts and code blocks / 해석한 타일의 프리싱트와 코드 블록
     * @param options effective tile component parameters / 적용할 타일 성분 매개변수
     * @param component index of the component / 성분 색인
     * @param resolution current resolution / 현재 해상도
     * @param samples output array for this resolution / 이 해상도의 출력 배열
     * @param interleaved whether to interleave high-pass bands with the previous result / 고주파 서브밴드를 직전 결과와 교차 배치할지 여부
     * @param work shared work budget / 공유 작업량 한도
     * @throws IOException when decoding is interrupted or coded coefficients are malformed or too costly / 디코딩 중단·계수 오류 또는 작업 한도 초과 시
     */
    private static void bands(PdfJpxPackets packets, PdfJpxOptions.Effective options, int component,
            PdfJpxPacketGrid.Resolution resolution, double[] samples, boolean interleaved, Work work) throws IOException {
        if (samples.length == 0) {
            return;
        }
        int precision = packets.grid.components[component].sampling.precision;
        // 서브밴드마다 역양자화 값과 서브밴드의 짝홀 위상을 계산한다.
        for (int b = 0; b < resolution.bands.length; b++) {
            PdfJpxPacketGrid.Band band = resolution.bands[b];
            PdfJpxDequantization quant = new PdfJpxDequantization(options.quantizations[component], precision, band);
            // 이 서브밴드에 속하고 실제 포함된 프리싱트의 블록만 읽는다.
            for (int p = 0; p < resolution.precincts(); p++) {
                PdfJpxPackets.BandState[] states = packets.precincts[resolution.firstPrecinct + p];
                if (states == null || states[b] == null) {
                    continue;
                }
                // 패킷 계층이 선언하지 않은 블록은 계수 0을 유지한다.
                for (PdfJpxPackets.Block block : states[b].blocks) {
                    if (block != null) {
                        work.take((long) block.bounds.width() * block.bounds.height() * block.passes);
                        long[] values = PdfJpxBlockDecoder.decode(block, quant.planes, band.orientation,
                                options.styles[component].blockFlags, options.shifts[component]);
                        placeBlock(values, block.bounds, quant, samples, resolution.bounds, band.orientation, interleaved);
                    }
                }
            }
        }
    }

    /** Applies inverse quantization while mapping one block onto the destination grid. / 한 블록을 출력 격자에 대응하면서 역양자화를 적용한다.
     * @param values signed midpoint values decoded from the code block / 코드 블록에서 복원한 부호 있는 중점
     * @param source coefficient region on the sub-band's grid / 서브밴드 격자의 계수 구역
     * @param quant inverse quantization to apply / 적용할 역양자화
     * @param output output grid buffer / 출력 격자 버퍼
     * @param target output grid bounds / 출력 격자의 경계
     * @param orientation orientation number from zero to three / 0~3의 서브밴드 방향 번호
     * @param interleaved whether the band is placed at twice its coordinate spacing / 서브밴드를 좌표 간격의 두 배로 배치할지 여부
     */
    private static void placeBlock(long[] values, Bounds source, PdfJpxDequantization quant, double[] output,
            Bounds target, int orientation, boolean interleaved) {
        int stride = interleaved ? 2 : 1;
        int left = stride * source.left + (orientation & 1) - target.left;
        int top = stride * source.top + (orientation >>> 1) - target.top;
        int width = target.width();
        int sourceWidth = source.width();
        // 계수의 절대 위치를 유지하며 해당 짝홀 행과 열에 기록한다.
        for (int y = 0; y < source.height(); y++) {
            int dst = (top + stride * y) * width + left;
            int src = y * sourceWidth;
            // 블록의 각 계수를 목적 위상 칸에 하나씩 넣는다.
            for (int x = 0; x < sourceWidth; x++) {
                output[dst + stride * x] = quant.coefficient(values[src + x]);
            }
        }
    }

    /** Reconstructs one resolution with horizontal and then vertical lifting. / 가로와 세로 순서로 리프팅해 해상도 한 단계를 합성한다.
     * @param samples interleaved low and high samples, overwritten by the reconstruction / 교차 배치 저주파와 고주파 샘플, 복원 값으로 덮어쓴다
     * @param grid resolution's absolute bounds / 해상도의 절대 경계
     * @param scratch reusable row and column buffer / 재사용하는 행·열 버퍼
     * @param reversible whether to use the integer filter / 정수 필터를 쓸지 여부
     */
    private static void synthesize(double[] samples, Bounds grid, double[] scratch, boolean reversible) {
        int width = grid.width();
        int height = grid.height();
        // 모든 행에서 가로 방향의 고주파와 저주파 계수를 합성한다.
        for (int y = 0; y < height; y++) {
            int offset = y * width;
            System.arraycopy(samples, offset, scratch, 0, width);
            PdfJpxInverseWavelet.synthesize(scratch, width, grid.left, reversible);
            System.arraycopy(scratch, 0, samples, offset, width);
        }
        // 가로 합성한 행의 같은 열을 모아 세로 방향을 복원한다.
        for (int x = 0; x < width; x++) {
            // 행 우선 배열에서 현재 열만 추출한다.
            for (int y = 0; y < height; y++) {
                scratch[y] = samples[y * width + x];
            }
            PdfJpxInverseWavelet.synthesize(scratch, height, grid.top, reversible);
            // 합성한 열을 다시 행 우선 배열의 원래 자리에 넣는다.
            for (int y = 0; y < height; y++) {
                samples[y * width + x] = scratch[y];
            }
        }
    }

    /** Tracks coefficient passes and wavelet work across an image. / 이미지 전반의 계수 패스와 웨이블릿 작업량을 추적한다. */
    static final class Work {
        /** Remaining operations for the image. / 이미지에 허용되는 남은 연산량. */
        private long remaining = MAX_WORK;
        /** Optional budget shared across all images on the page. / 쪽의 모든 이미지에서 공유하는 선택 작업 한도. */
        private final PdfContent content;
        /** PDF source location for reporting page limits. / 쪽 한도 오류를 보고할 PDF 원본 위치. */
        private final long offset;

        /** Starts a work budget for all components and tiles in an image. / 이미지 내 전체 성분과 타일의 작업량 한도를 시작한다. */
        Work() {
            this(null, 0);
        }

        /** Shares reconstruction work with the caller's page budget. / 호출자 쪽 작업 한도와 복원 연산을 공유한다.
         * @param content optional PDF page work budget / 선택 PDF 쪽 작업 한도
         * @param offset PDF source location / PDF 원본 위치
         */
        Work(PdfContent content, long offset) {
            this.content = content;
            this.offset = offset;
        }

        /** Charges a decoded block or synthesized resolution before doing its work. / 블록 또는 해상도를 처리하기 전에 연산량을 차감한다.
         * @param count approximate number of sample operations / 샘플 연산의 근사 개수
         * @throws IOException if decoding is interrupted or the work is excessive / 디코딩이 중단되었거나 전체 작업량이 많을 때
         */
        void take(long count) throws IOException {
            PdfInput.checkInterrupted();
            if (count > remaining) {
                throw PdfLexer.limit("PDF JPEG 2000 reconstruction exceeds its work limit", 0);
            }
            if (content != null) {
                content.chargeImage(count, offset);
            }
            remaining -= count;
        }
    }
}
