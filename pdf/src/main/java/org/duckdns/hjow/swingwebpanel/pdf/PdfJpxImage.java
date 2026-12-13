package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxGeometry.Bounds;

/** Holds decoded JPEG 2000 image components at their native grids and precision. / 디코딩한 JPEG 2000 이미지 성분을 원래 격자와 정밀도로 보관한다. */
final class PdfJpxImage {
    /** Image and tile reference geometry. / 이미지 및 타일의 기준 영역. */
    final PdfJpxGeometry geometry;
    /** Reconstructed plane for each codestream component. / 코드스트림 성분별 복원 평면. */
    final Component[] components;

    /** Checks the combined sample budget and allocates the native component planes. / 총 샘플 한도를 확인하고 원래 성분 평면을 할당한다.
     * @param geometry SIZ dimensions and component declarations / SIZ 치수와 성분 선언
     * @param registration optional CRG fractions by component / 성분별 선택 CRG 분수
     * @throws PdfException if full image storage would exceed the decoder limit / 전체 이미지 저장량이 디코더 한도를 초과할 때
     */
    private PdfJpxImage(PdfJpxGeometry geometry, int[] registration) throws PdfException {
        this.geometry = geometry;
        Bounds[] bounds = new Bounds[geometry.components.length];
        long count = 0;
        // 전 성분의 실제 샘플 양을 할당 전에 합산한다.
        for (int c = 0; c < bounds.length; c++) {
            bounds[c] = geometry.components[c].bounds(geometry.image);
            count += (long) bounds[c].width() * bounds[c].height();
        }
        if (count > Runtime.getRuntime().maxMemory() / 32) {
            throw PdfLexer.limit("PDF JPEG 2000 image component buffers exceed their sample limit", 0);
        }
        components = new Component[bounds.length];
        // 성분별 샘플 수와 정밀도를 그대로 보존하는 평면을 만든다.
        for (int c = 0; c < components.length; c++) {
            components[c] = new Component(geometry.components[c], bounds[c], registration == null ? 0 : registration[c]);
        }
    }

    /** Decodes one framed image through packet, wavelet and component reconstruction. / 구간이 정해진 이미지의 패킷·웨이블릿·성분 재구성을 적용한다.
     * @param container JPEG 2000 container with one available codestream / 코드스트림 한 개를 제공하는 JPEG 2000 컨테이너
     * @return decoded image planes before color-space interpretation / 색 공간 해석 전의 복원한 이미지 평면
     * @throws IOException if decoding is interrupted or input is malformed / 디코딩이 중단되거나 입력이 잘못되었을 때
     */
    static PdfJpxImage decode(PdfJpxContainer container) throws IOException {
        PdfJpxCodestream stream = PdfJpxCodestream.read(container);
        PdfJpxPacketHeaders.Packed[] mainHeaders = PdfJpxPacketHeaders.main(stream);
        PdfJpxTileSamples.Work work = new PdfJpxTileSamples.Work();
        PdfJpxImage image = new PdfJpxImage(stream.geometry, stream.registration);
        // 타일의 임시 데이터를 사용하는 동안 복원하고 최종 성분 평면에 복사한다.
        for (int i = 0; i < stream.tiles.length; i++) {
            PdfInput.checkInterrupted();
            image.readTile(stream, i, mainHeaders, work);
        }
        return image;
    }

    /** Reconstructs one tile and transfers it to the full image planes. / 타일 하나를 복원한 뒤 전체 이미지 평면에 복사한다.
     * @param stream parsed codestream / 해석한 코드스트림
     * @param index tile index / 타일 색인
     * @param mainHeaders optional main PPM groups / 주 머리부의 선택 PPM 그룹
     * @param work shared reconstruction work budget / 공유 복원 작업량 한도
     * @throws IOException on interruption or invalid component or packet data / 중단 또는 성분·패킷 데이터 오류 시
     */
    private void readTile(PdfJpxCodestream stream, int index, PdfJpxPacketHeaders.Packed[] mainHeaders,
            PdfJpxTileSamples.Work work) throws IOException {
        PdfJpxPackets packets = PdfJpxPackets.readTile(stream, index, mainHeaders);
        PdfJpxOptions.Effective options = stream.tiles[index].options;
        if (options.coding.arrayTransform) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF JPEG 2000 array component reconstruction");
        }
        if (options.coding.colorTransform) {
            validateTransform(options);
            double[] first = PdfJpxTileSamples.reconstruct(packets, options, 0, work);
            double[] second = PdfJpxTileSamples.reconstruct(packets, options, 1, work);
            double[] third = PdfJpxTileSamples.reconstruct(packets, options, 2, work);
            work.take((long) first.length * 3);
            inverseTransform(first, second, third, options.styles[0].reversible);
            components[0].write(packets.grid.components[0].bounds, first);
            components[1].write(packets.grid.components[1].bounds, second);
            components[2].write(packets.grid.components[2].bounds, third);
        }
        // 변환에 참여하지 않는 성분은 하나씩 복원해 바로 저장한다.
        for (int c = options.coding.colorTransform ? 3 : 0; c < components.length; c++) {
            double[] samples = PdfJpxTileSamples.reconstruct(packets, options, c, work);
            components[c].write(packets.grid.components[c].bounds, samples);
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
        PdfJpxGeometry.Component first = components[0].sampling;
        // 세 성분 사이에 같은 위치의 샘플과 정밀도가 있어야 한다.
        for (int c = 1; c < 3; c++) {
            PdfJpxGeometry.Component current = components[c].sampling;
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
         * @param bounds full component bounds on its sample grid / 샘플 격자의 전체 성분 경계
         * @param registration paired horizontal and vertical registration fractions / 가로와 세로 등록 분수 쌍
         */
        private Component(PdfJpxGeometry.Component sampling, Bounds bounds, int registration) {
            this.sampling = sampling;
            this.bounds = bounds;
            horizontalOffset = registration >>> 16;
            verticalOffset = registration & 65535;
            samples = new long[bounds.width() * bounds.height()];
        }

        /** Shifts unsigned levels, rounds samples and writes the tile on the native grid. / 부호 없는 레벨을 복구하고 반올림하여 타일을 원래 격자에 쓴다.
         * @param tile tile bounds in this component / 이 성분에서 타일 경계
         * @param values reconstructed tile samples before DC shift / DC 이동 전의 복원 타일 샘플
         */
        private void write(Bounds tile, double[] values) {
            long pivot = 1L << (sampling.precision - 1);
            long min = sampling.signed ? -pivot : 0;
            long max = sampling.signed ? pivot - 1 : 2 * pivot - 1;
            long dc = sampling.signed ? 0 : pivot;
            int width = tile.width();
            int destinationWidth = bounds.width();
            // 각 타일 행을 전체 성분의 절대 위치에 맞춘다.
            for (int y = 0; y < tile.height(); y++) {
                int target = (tile.top + y - bounds.top) * destinationWidth + tile.left - bounds.left;
                int source = y * width;
                // 원래 정밀도 범위로 제한하며 타일 계수를 샘플에 기록한다.
                for (int x = 0; x < width; x++) {
                    long value = (long) Math.rint(values[source + x] + dc);
                    samples[target + x] = Math.max(min, Math.min(max, value));
                }
            }
        }
    }
}
