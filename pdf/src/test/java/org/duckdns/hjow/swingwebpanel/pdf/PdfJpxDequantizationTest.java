package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 sub-band exponents and reconstruction. / JPEG 2000 서브밴드 지수와 복원을 검사한다. */
public final class PdfJpxDequantizationTest {
    /** Creates the inverse quantization tests. / 역양자화 시험을 만든다. */
    public PdfJpxDequantizationTest() {
    }

    /** Checks an integer step of one and signed reversible midpoint truncation. / 단계 크기 1과 부호 있는 가역 중점 자르기를 검사한다.
     * @throws IOException if creating or reading the test geometry fails / 시험 영역을 만들거나 읽지 못했을 때
     */
    public void testReversibleSampleRange() throws IOException {
        PdfJpxDequantization range = range(true, 0, 0, 0, 0x40, 0x40);
        Check.equal(9, range.planes, "two guard bits plus exponent minus one");
        Check.near(1, range.step, 0, "integer reconstruction step");
        Check.near(3, range.coefficient(7), 0, "positive midpoint truncates to three");
        Check.near(-3, range.coefficient(-7), 0, "negative midpoint truncates toward zero");
        Check.near(0, range.coefficient(0), 0, "zero coefficient remains zero");
    }

    /** Checks explicit exponent/mantissa values and sub-band gain. / 명시 지수·가수 값과 서브밴드 이득을 검사한다.
     * @throws IOException if creating or reading the test geometry fails / 시험 영역을 만들거나 읽지 못했을 때
     */
    public void testExpoundedStepsAndBandGain() throws IOException {
        int[] quant = { 0x42, 0x44, 0, 0x40, 0, 0x48, 0, 0x44, 0 };
        PdfJpxDequantization ll = range(false, 1, 0, 0, quant);
        PdfJpxDequantization hl = range(false, 1, 1, 0, quant);
        PdfJpxDequantization lh = range(false, 1, 1, 1, quant);
        PdfJpxDequantization hh = range(false, 1, 1, 2, quant);
        Check.near(1.5, ll.step, 0, "LL uses its own mantissa and no gain");
        Check.near(2, hl.step, 0, "horizontal high band has gain two");
        Check.near(1, lh.step, 0, "second band has its own adjusted exponent");
        Check.near(6, hh.step, 0, "diagonally high band has gain four");
        Check.equal(10, lh.planes, "the explicit exponent affects magnitude plane count");
        Check.near(-4.5, ll.coefficient(-6), 0, "irreversible signed midpoint times step");
    }

    /** Checks scalar-derived values and their relation to the sub-band decomposition level. / 스칼라 유도 값과 서브밴드 분해 단계의 관계를 검사한다.
     * @throws IOException if creating or reading the test geometry fails / 시험 영역을 만들거나 읽지 못했을 때
     */
    public void testDerivedExponentByResolution() throws IOException {
        int[] quant = { 0x41, 0x54, 0 };
        Check.near(0.375, range(false, 3, 0, 0, quant).step, 0, "derived LL keeps the signalled exponent");
        Check.near(0.75, range(false, 3, 1, 0, quant).step, 0, "first high-band group keeps the LL exponent");
        Check.near(1.5, range(false, 3, 2, 0, quant).step, 0, "second high-band group reduces exponent by one");
        PdfJpxDequantization finest = range(false, 3, 3, 0, quant);
        Check.near(3, finest.step, 0, "finest resolution group reduces exponent by two");
        Check.equal(9, finest.planes, "derived exponent enters the magnitude budget");
        Check.equal(0, range(false, 3, 3, 0, 0x21, 0, 0).planes, "a derived negative plane count carries no coefficients");
    }

    /** Rejects incompatible COD transform and quantization declarations before reconstruction. / 복원 전에 서로 맞지 않는 COD 변환과 양자화 선언을 거부한다.
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    public void testQuantizationMustMatchTransform() throws IOException {
        try {
            range(false, 0, 0, 0, 0x40, 0x40);
            Check.fail("Accepted a reversible quantizer with irreversible transform");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "transform and quantization styles", "mismatched transform diagnostic");
        }
    }

    /** Builds real band metadata and reads the requested band's inverse quantization. / 실제 서브밴드 메타데이터를 만들고 요청한 서브밴드의 역양자화를 구한다.
     * @param reversible whether to use the 5/3 transform / 5/3 변환 사용 여부
     * @param levels number of wavelet decompositions / 웨이블릿 분해 단계 수
     * @param resolution resolution index / 해상도 색인
     * @param band band index at this resolution / 이 해상도의 서브밴드 색인
     * @param quant encoded QCD fields / 인코딩한 QCD 필드
     * @return inverse quantization settings for the requested band / 요청한 서브밴드의 역양자화 설정
     * @throws IOException when the test bytes cannot be created or decoded / 시험 바이트를 만들거나 해석하지 못했을 때
     */
    private static PdfJpxDequantization range(boolean reversible, int levels, int resolution, int band, int... quant)
            throws IOException {
        PdfJpxContainer container = PdfJpxContainer.read(PdfJpxGeometryTest.sizStream(
                new int[] { 32, 32, 0, 0, 32, 32, 0, 0 }, new int[][] { { 7, 1, 1 } }));
        PdfJpxGeometry geometry = PdfJpxGeometry.read(container.codestream(), container);
        PdfJpxOptions options = new PdfJpxOptions(1);
        byte[] qcd = new byte[quant.length];
        // 시험에서 전달한 단계 비트를 QCD 본문 그대로 기록한다.
        for (int i = 0; i < qcd.length; i++) {
            qcd[i] = (byte) quant[i];
        }
        options.read(0xFF52, new PdfJpxCursor(new byte[] { 0, 0, 0, 1, 0, (byte) levels, 4, 4, 0, (byte) (reversible ? 1 : 0) }));
        options.read(0xFF5C, new PdfJpxCursor(qcd));
        PdfJpxOptions.Effective effective = options.resolve(null);
        PdfJpxPacketGrid grid = new PdfJpxPacketGrid(geometry, 0, effective);
        return new PdfJpxDequantization(effective.quantizations[0], 8, grid.components[0].resolutions[resolution].bands[band]);
    }
}
