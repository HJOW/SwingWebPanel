package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 sample channels after palette and association processing. / 팔레트와 연관 적용 뒤 JPEG 2000 샘플 채널을 검사한다. */
public final class PdfJpxChannelsTest {
    /** Reversible coding markers for test components without MCT. / 성분 변환이 없는 시험 성분의 가역 부호화 마커. */
    private static final String GRAY = "ff52000c00000001000004040001ff5c00044040";

    /** Creates mapped channel tests. / 매핑한 채널 시험을 만든다. */
    public PdfJpxChannelsTest() {
    }

    /** Gets color associations and premultiplied alpha from a single palette index. / 팔레트 색인 하나에서 색 연관과 사전 곱셈 알파를 구한다.
     * @throws IOException if fixture bytes cannot be built or read / 시험 바이트를 만들거나 읽지 못했을 때
     */
    public void testPaletteAndStraightChannelOrder() throws IOException {
        PdfJpxImage source = PdfJpxImageTest.image(1, 1, new int[][] { { 7, 1, 1 } }, GRAY, "cfb40409");
        PdfJpxMetadata m = PdfJpxMetadataTest.metadata(1,
                PdfJpxMetadataTest.box("pclr", "00020407070707ff0000ff00ff8040"),
                PdfJpxMetadataTest.box("cmap", "00000100000001010000010200000103"),
                PdfJpxMetadataTest.box("cdef", "0004000200000001000100000002000000000003000300020000"));
        PdfJpxChannels channels = new PdfJpxChannels(source, m);
        PdfJpxChannels.OpacityAssociation alpha = channels.wholeOpacity();
        Check.equal(3, channels.colors.length, "three color channels are separated from alpha");
        Check.equal(128, channels.colors[0].sample(0, 0), "association one uses palette column two");
        Check.equal(255, channels.colors[1].sample(0, 0), "association two uses palette column one");
        Check.equal(0, channels.colors[2].sample(0, 0), "association three uses palette column zero");
        Check.equal(64, alpha.channel.sample(0, 0), "alpha comes from the fourth palette column");
        Check.isTrue(alpha.premultiplied, "premultiplied role is available to the PDF renderer");
    }

    /** Retrieves native samples and maps signed and subsampled planes onto reference positions. / 원래 샘플을 조회하고 부호 있는 평면과 축소 표본 평면을 기준 위치에 대응한다.
     * @throws IOException if fixture bytes cannot be built or read / 시험 바이트를 만들거나 읽지 못했을 때
     */
    public void testSignedAndSubsampledChannels() throws IOException {
        PdfJpxImage signed = PdfJpxImageTest.image(1, 1, new int[][] { { 0x87, 1, 1 } }, GRAY, "df800807");
        PdfJpxChannels.Channel value = new PdfJpxChannels(signed, new PdfJpxMetadata()).colors[0];
        Check.equal(-128, value.minimum, "signed lower bound");
        Check.equal(127, value.maximum, "signed upper bound");
        Check.near(0, value.fraction(value.sample(0, 0)), 0, "most negative signed sample normalizes to zero");
        Check.near(1, value.fraction(127), 0, "highest signed sample normalizes to one");
        PdfJpxImage subsampled = PdfJpxImageTest.image(4, 1, new int[][] { { 7, 1, 1 }, { 7, 2, 1 } }, GRAY, "00cfb40c097457");
        PdfJpxChannels.Channel half = new PdfJpxChannels(subsampled, new PdfJpxMetadata()).colors[1];
        Check.equal(30, half.sample(0, 0), "first native chroma sample");
        Check.equal(30, half.sample(1, 0), "second reference column repeats first sample");
        Check.equal(220, half.sample(2, 0), "next native chroma sample");
        Check.equal(220, half.sample(3, 0), "last reference column repeats second sample");
    }

    /** Combines per-color declarations for one alpha and rejects different or incomplete opacity. / 색마다 선언한 알파 하나를 합치고 서로 다르거나 불완전한 불투명도를 거부한다.
     * @throws IOException if source or metadata fixtures fail / 원본 또는 메타데이터 시험 자료 실패 시
     */
    public void testOpacityMustCoverEveryColor() throws IOException {
        int[][] components = { { 7, 1, 1 }, { 7, 1, 1 }, { 7, 1, 1 }, { 7, 1, 1 } };
        PdfJpxImage source = PdfJpxImageTest.image(1, 1, components, GRAY, "00000000");
        String rgb = "000000000001000100000002000200000003";
        PdfJpxChannels all = new PdfJpxChannels(source, PdfJpxMetadataTest.metadata(4,
                PdfJpxMetadataTest.box("cdef", "0006" + rgb + "000300010001000300010002000300010003")));
        Check.equal(128, all.wholeOpacity().channel.sample(0, 0), "same alpha covers all three colors");
        reject(source, "0004" + rgb + "000300010002", "does not cover all colours");
        reject(source, "0005" + rgb + "000300010001000300020002", "requires one opacity channel");
    }

    /** Applies a half-step component registration without changing its decoded samples. / 원래 디코딩 샘플을 바꾸지 않고 성분 등록의 반 간격을 적용한다.
     * @throws IOException if the source cannot be decoded / 원본을 디코딩하지 못할 때
     */
    public void testRegisteredSubsampledComponent() throws IOException {
        String marker = "ff63000a0000000080000000";
        int[][] components = { { 7, 1, 1 }, { 7, 2, 1 } };
        String packets = "00cfb40c097457";
        PdfJpxImage image = PdfJpxImageTest.image(4, 1, components, GRAY + marker, packets);
        PdfJpxChannels.Channel half = new PdfJpxChannels(image, new PdfJpxMetadata()).colors[1];
        Check.equal(30, half.source.samples[0], "CRG leaves the first stored sample unchanged");
        Check.equal(220, half.source.samples[1], "CRG leaves the second stored sample unchanged");
        Check.equal(30, half.sample(2, 0), "half of the sample interval shifts the transition to the right");
        Check.equal(220, half.sample(3, 0), "shifted transition reaches the second sample");
        try {
            PdfJpxImageTest.image(4, 1, components, GRAY + marker + marker, packets);
            Check.fail("Accepted duplicate component registration");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "registration marker", "duplicate component registration diagnostic");
        }
    }

    /** Separates final straight and premultiplied channels and compares native chroma keys. / 마지막 직선·사전 곱셈 채널을 분리하고 원래 색 키를 비교한다.
     * @throws IOException if the test source or layer fields are invalid / 시험 원본이나 계층 필드가 올바르지 않을 때
     */
    public void testLayerOpacityModesAndSignedChromaKey() throws IOException {
        PdfJpxImage source = PdfJpxImageTest.image(1, 1, new int[][] { { 0x87, 1, 1 }, { 7, 1, 1 } },
                GRAY, "df80080700");
        PdfJpxChannels straight = layerChannels(source, "00");
        PdfJpxChannels premultiplied = layerChannels(source, "01");
        Check.equal(1, straight.colors.length, "opacity is separated from all colors");
        Check.isTrue(!straight.wholeOpacity().premultiplied, "type zero is straight alpha");
        Check.isTrue(premultiplied.wholeOpacity().premultiplied, "type one is premultiplied alpha");
        Check.equal(128, premultiplied.wholeOpacity().channel.sample(0, 0), "last channel supplies alpha");
        PdfJpxChannels keyed = layerChannels(source, "02028080");
        Check.isTrue(keyed.matchesChromaKey(0, 0), "both signed and unsigned samples match the color key");
        PdfJpxChannels missed = layerChannels(source, "02028081");
        Check.isTrue(!missed.matchesChromaKey(0, 0), "one different sample makes the pixel opaque");
        PdfJpxImage tenBits = PdfJpxImageTest.image(1, 1, new int[][] { { 0x89, 1, 1 } }, GRAY, "00");
        try {
            layerChannels(tenBits, "020103ff");
            Check.fail("Accepted a negative chroma key without padding ones");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "chroma-key sign padding", "malformed color key diagnostic");
        }
    }

    /** Applies an encoded JPX layer opacity declaration to sample planes. / 인코딩한 JPX 계층 불투명도 선언을 샘플 평면에 적용한다.
     * @param source reconstructed JPEG 2000 image / 복원한 JPEG 2000 이미지
     * @param opacity hexadecimal opacity payload / 16진수 불투명도 본문
     * @return mapped colors with their layer opacity / 계층 불투명도가 있는 매핑된 색
     * @throws PdfException if the layer declaration is invalid / 계층 선언이 올바르지 않을 때
     */
    private static PdfJpxChannels layerChannels(PdfJpxImage source, String opacity) throws PdfException {
        PdfJpxMetadata metadata = new PdfJpxMetadata();
        metadata.read(PdfJpxMetadata.OPCT, new PdfJpxCursor(PdfJpxTileSamplesTest.hex(opacity)));
        return new PdfJpxChannels(source, metadata);
    }

    /** Checks rejection of an opacity arrangement that PDF cannot apply uniformly. / PDF가 전체에 공통으로 적용할 수 없는 불투명도 배치를 거부하는지 확인한다.
     * @param source decoded image planes / 디코딩한 이미지 평면
     * @param cdef encoded channel definition fields / 인코딩한 채널 정의 필드
     * @param message expected diagnostic fragment / 기대 진단 일부
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    private static void reject(PdfJpxImage source, String cdef, String message) throws IOException {
        PdfJpxChannels channels = new PdfJpxChannels(source, PdfJpxMetadataTest.metadata(4, PdfJpxMetadataTest.box("cdef", cdef)));
        try {
            channels.wholeOpacity();
            Check.fail("Accepted incompatible JPEG 2000 alpha");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), message, "JPEG 2000 opacity diagnostic");
        }
    }
}
