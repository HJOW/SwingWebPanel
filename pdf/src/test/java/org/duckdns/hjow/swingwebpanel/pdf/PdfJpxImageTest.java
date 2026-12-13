package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks assembled JPEG 2000 image planes at their original precision. / 원래 정밀도의 조립한 JPEG 2000 이미지 평면을 검사한다. */
public final class PdfJpxImageTest {
    /** Reversible three-component marker sequence. / 가역 세 성분 마커 모음. */
    private static final String RCT = "ff52000c00000001010004040001ff5c00044040";
    /** Irreversible three-component marker sequence. / 비가역 세 성분 마커 모음. */
    private static final String ICT = "ff52000c00000001010004040000ff5c0005424000";
    /** Ordinary reversible grayscale marker sequence. / 일반 가역 회색 마커 모음. */
    private static final String GRAY = "ff52000c00000001000004040001ff5c00044040";

    /** Creates image reconstruction tests. / 이미지 복원 시험을 만든다. */
    public PdfJpxImageTest() {
    }

    /** Reconstructs reversible and irreversible RGB using OpenJPEG component-coded data. / OpenJPEG 성분 부호화 자료에서 가역·비가역 RGB를 복원한다.
     * @throws IOException if creating or reading the test image fails / 시험 이미지를 만들거나 읽지 못했을 때
     */
    public void testComponentTransformsAndDcShift() throws IOException {
        int[][] components = { { 7, 1, 1 }, { 7, 1, 1 }, { 7, 1, 1 } };
        PdfJpxImage lossless = image(3, 2, components, RCT, "cfb41c1285662db9a04dcfb41c01b03d40a7a1f4df80400776a71fe321b6c1");
        PdfJpxImage lossy = image(3, 2, components, ICT, "cfb41c126fca98b86717cfb4200216cc463687147fcfb42006b9760e58ff357f");
        int[] original = { 0, 128, 255, 101, 70, 170, 7, 8, 9, 45, 120, 247, 250, 134, 10, 253, 1, 23 };
        int[] reference = { 0, 128, 255, 101, 70, 169, 8, 8, 8, 46, 120, 248, 251, 134, 10, 253, 0, 23 };
        // 각 화소의 세 성분을 같은 위치의 참조 RGB와 비교한다.
        for (int i = 0; i < original.length; i++) {
            int component = i % 3;
            int pixel = i / 3;
            Check.equal(original[i], lossless.components[component].samples[pixel], "RCT sample " + i);
            Check.near(reference[i], lossy.components[component].samples[pixel], 1, "ICT sample " + i);
        }
    }

    /** Preserves signed values, high precision, and subsampled component dimensions. / 부호 있는 값, 높은 정밀도와 낮은 해상도 성분의 치수를 유지한다.
     * @throws IOException if creating or reading the test image fails / 시험 이미지를 만들거나 읽지 못했을 때
     */
    public void testNativeSampleBoundsAndPrecision() throws IOException {
        PdfJpxImage signed = image(1, 1, new int[][] { { 0x87, 1, 1 } }, GRAY, "df800807");
        Check.isTrue(signed.components[0].sampling.signed, "component exposes signed precision");
        Check.equal(-128, signed.components[0].samples[0], "signed component receives no unsigned DC offset");
        PdfJpxImage image = image(5, 3, new int[][] { { 37, 1, 1 }, { 7, 2, 3 } }, GRAY, "0000");
        Check.equal(15, image.components[0].samples.length, "full-resolution component grid");
        Check.equal(1L << 37, image.components[0].samples[14], "38-bit sample is retained above Integer.MAX_VALUE");
        Check.equal(3, image.components[1].bounds.width(), "subsampled component width is rounded up");
        Check.equal(1, image.components[1].bounds.height(), "subsampled component height");
        Check.equal(128, image.components[1].samples[2], "second component uses its own declared depth");
    }

    /** Rejects a multi-component transform applied to incompatible sample grids. / 맞지 않는 샘플 격자에 적용한 다중 성분 변환을 거부한다.
     * @throws IOException on unexpected fixture failures / 예상 밖 시험 자료 실패 시
     */
    public void testTransformRequiresThreeCompatiblePlanes() throws IOException {
        reject(new int[][] { { 7, 1, 1 } }, "00", "Missing PDF JPEG 2000 transformed components");
        reject(new int[][] { { 7, 1, 1 }, { 7, 2, 1 }, { 7, 1, 1 } }, "000000", "transformed component grids or filters");
    }

    /** Verifies the diagnostic for malformed multi-component metadata. / 잘못된 다중 성분 메타데이터의 진단을 검사한다.
     * @param components supplied SIZ components / 제공한 SIZ 성분
     * @param packets encoded empty packets / 인코딩한 빈 패킷
     * @param message expected error fragment / 기대 오류 일부
     * @throws IOException on unexpected fixture construction errors / 예상 밖 시험 자료 생성 오류 시
     */
    private static void reject(int[][] components, String packets, String message) throws IOException {
        try {
            image(2, 2, components, RCT, packets);
            Check.fail("Accepted incompatible components for JPEG 2000 MCT");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), message, "component transform diagnostic");
        }
    }

    /** Decodes a small raw image using the captured COD, QCD and packet data. / 보관한 COD·QCD·패킷 데이터로 원시 작은 이미지를 디코딩한다.
     * @param width image width / 이미지 너비
     * @param height image height / 이미지 높이
     * @param components component sample declarations / 성분 샘플 선언
     * @param main main coding markers / 주 머리부 부호화 마커
     * @param packets encoded tile packets / 인코딩한 타일 패킷
     * @return assembled image planes / 조립한 이미지 평면
     * @throws IOException if the fixture cannot be made or read / 시험 자료를 만들거나 읽지 못했을 때
     */
    static PdfJpxImage image(int width, int height, int[][] components, String main, String packets) throws IOException {
        return PdfJpxImage.decode(PdfJpxContainer.read(codestream(width, height, components, main, packets)));
    }

    /** Supplies the capture of a reversible color transform as a complete codestream. / 가역 색 변환의 시험 자료를 전체 코드스트림으로 제공한다.
     * @return three-by-two RGB fixture from OpenJPEG / OpenJPEG의 3×2 RGB 시험 자료
     * @throws IOException if fixture encoding fails / 시험 자료 인코딩에 실패할 때
     */
    static byte[] rgbStream() throws IOException {
        return codestream(3, 2, new int[][] { { 7, 1, 1 }, { 7, 1, 1 }, { 7, 1, 1 } }, RCT,
                "cfb41c1285662db9a04dcfb41c01b03d40a7a1f4df80400776a71fe321b6c1");
    }

    /** Builds a tiny codestream from captured coding markers and tile data. / 보관한 부호화 마커와 타일 데이터에서 작은 코드스트림을 만든다.
     * @param width image width / 이미지 너비
     * @param height image height / 이미지 높이
     * @param components SIZ component fields / SIZ 성분 필드
     * @param main additional main header markers / 추가 주 머리부 마커
     * @param packets hexadecimal tile packet data / 16진수 타일 패킷 데이터
     * @return complete raw codestream / 완전한 원시 코드스트림
     * @throws IOException if constructing the fixture fails / 시험 자료 구성에 실패할 때
     */
    static byte[] codestream(int width, int height, int[][] components, String main, String packets) throws IOException {
        byte[] siz = PdfJpxGeometryTest.sizStream(new int[] { width, height, 0, 0, width, height, 0, 0 }, components);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        output.write(siz, 0, siz.length - 2);
        output.write(PdfJpxTileSamplesTest.hex(main));
        output.write(PdfJpxCodestreamTest.part(0, 0, 1, -1, new byte[0], true, PdfJpxTileSamplesTest.hex(packets)));
        output.writeShort(0xFFD9);
        return buffer.toByteArray();
    }
}
