package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks baseline JPEG 2000 non-linear output samples and marker precedence. / 기본 JPEG 2000 비선형 출력 샘플과 마커 우선순위를 확인한다. */
public final class PdfJpxNltTest {
    /** Reversible coding for a zero-decomposition tile. / 분해가 없는 타일의 가역 부호화 설정. */
    private static final byte[] CODING = PdfJpxTileSamplesTest.hex("ff52000c00000001000004040001ff5c00044040");

    /** Creates the non-linearity tests. / 비선형 변환 시험을 만든다. */
    public PdfJpxNltTest() {
    }

    /** Checks output precision and separate linear and gamma power branches. / 출력 정밀도와 선형 및 감마 거듭제곱 구간을 확인한다.
     * @throws IOException when the test stream cannot be built or read / 시험 스트림을 만들거나 읽지 못할 때
     */
    public void testGammaBranchesAndBoxedOutputDepth() throws IOException {
        byte[] main = marker("ffff0901020000020000004000010000000000");
        byte[] raw = stream(new int[] { 7 }, main, new byte[0]);
        byte[] header = PdfJpxContainerTest.header(1, 1, 1, 9, null);
        byte[] box = PdfJpxContainerTest.box("jp2c", raw, 0);
        byte[] jpx = PdfJpxContainerTest.container("jpx ", "jpxb", header, box, new byte[0]);
        PdfJpxImage image = PdfJpxImage.decode(PdfJpxContainer.read(jpx));
        Check.equal(10, image.components[0].sampling.precision, "JPX declares the final NLT depth");
        long expected = Math.round(StrictMath.sqrt(128.0 / 255) * 1023);
        Check.equal(expected, image.components[0].samples[0], "gamma normalizes the source and rescales the output");
        PdfJpxNlt transform = firstTransform(raw);
        Check.equal(64, transform.sample(32, 0, 255), "linear toe uses the inverse slope");
        Check.equal(1023, transform.sample(255, 0, 255), "upper endpoint fits the output domain");
    }

    /** Interpolates unsigned table entries for a signed input and output. / 부호 있는 입출력에 부호 없는 표 항목을 보간한다.
     * @throws IOException when the test stream cannot be built or read / 시험 스트림을 만들거나 읽지 못할 때
     */
    public void testSignedLookupTableSamplesAndClippedEndpoints() throws IOException {
        byte[] main = marker("00008f02000220000000dfffffff1000008000ffff");
        byte[] raw = stream(new int[] { 0x87 }, main, new byte[0]);
        PdfJpxNlt transform = firstTransform(raw);
        Check.equal(-32768, transform.sample(-128, -128, 127), "signed minimum clips to first table point");
        Check.equal(32767, transform.sample(127, -128, 127), "signed maximum clips to last table point");
        PdfJpxImage image = PdfJpxImage.decode(PdfJpxContainer.read(raw));
        Check.isTrue(image.components[0].sampling.signed, "NLT output keeps its signed representation");
        Check.equal(16, image.components[0].sampling.precision, "LUT expands the native sample precision");
        Check.equal(171, image.components[0].samples[0], "zero uses the interpolated central signed output");
    }

    /** Checks tile default precedence and explicit disabling of one component. / 타일 기본값의 우선순위와 한 성분의 명시적 해제를 확인한다.
     * @throws IOException when the test stream cannot be built or read / 시험 스트림을 만들거나 읽지 못할 때
     */
    public void testTileAndComponentPrecedence() throws IOException {
        byte[] main = PdfJpxPacketRoutingTest.join(marker("ffff0701010000020000010000010000000000"),
                marker("00000701010000040000010000010000000000"));
        byte[] first = PdfJpxPacketRoutingTest.join(marker("ffff0701010000080000010000010000000000"), marker("00010700"));
        byte[] raw = stream(new int[] { 7, 7 }, main, first, new byte[0]);
        PdfJpxImage image = PdfJpxImage.decode(PdfJpxContainer.read(raw));
        Check.equal(16, image.components[0].samples[0], "tile default takes precedence over main component");
        Check.equal(128, image.components[1].samples[0], "tile component disables its tile default");
        Check.equal(32, image.components[0].samples[1], "main component takes precedence over main default");
        Check.equal(64, image.components[1].samples[1], "the second tile inherits the main default");
    }

    /** Rejects duplicate declarations and lookup tables larger than the input domain. / 중복 선언과 입력 정의역보다 큰 조회표를 거부한다.
     * @throws IOException when the test stream cannot be built / 시험 스트림을 만들지 못할 때
     */
    public void testInvalidNltDeclarations() throws IOException {
        byte[] disabled = marker("ffff0700");
        reject(stream(new int[] { 7 }, PdfJpxPacketRoutingTest.join(disabled, disabled), new byte[0]), "duplicate");
        byte[] table = marker("00000702000200000000ffffffff080080ff");
        reject(stream(new int[] { 0 }, table, new byte[0]), "input sample count");
        byte[] badGamma = marker("00000701000000010000000000010000000000");
        reject(stream(new int[] { 7 }, badGamma, new byte[0]), "gamma parameters");
    }

    /** Retrieves an effective point transform for the first component of a test stream. / 시험 스트림 첫 성분의 적용 점 변환을 조회한다.
     * @param raw coded stream with NLT / NLT를 담은 부호화 스트림
     * @return first tile and component's transform / 첫 타일과 성분의 변환
     * @throws IOException on invalid stream or transform metadata / 스트림 또는 변환 메타데이터가 올바르지 않을 때
     */
    private static PdfJpxNlt firstTransform(byte[] raw) throws IOException {
        PdfJpxCodestream codes = PdfJpxCodestream.read(PdfJpxContainer.read(raw));
        return PdfJpxNlt.resolve(codes, codes.geometry.components)[0][0];
    }

    /** Forms a stream with empty packets and selected non-linearity declarations. / 빈 패킷과 선택 비선형 선언으로 스트림을 만든다.
     * @param depths input SIZ depth fields / 입력 SIZ 정밀도 필드
     * @param main non-linearity markers in the main header / 주 머리부의 비선형 마커
     * @param parts additional marker bytes for successive tiles / 타일마다 들어가는 추가 마커 바이트
     * @return complete codestream / 전체 코드스트림
     * @throws IOException if the test data cannot be constructed / 시험 데이터를 만들지 못할 때
     */
    private static byte[] stream(int[] depths, byte[] main, byte[]... parts) throws IOException {
        int[][] components = new int[depths.length][3];
        // 각 시험 성분은 같은 단위 샘플 격자를 사용한다.
        for (int c = 0; c < depths.length; c++) {
            components[c] = new int[] { depths[c], 1, 1 };
        }
        byte[] siz = PdfJpxGeometryTest.sizStream(new int[] { parts.length, 1, 0, 0, 1, 1, 0, 0 }, components);
        siz[6] = (byte) 0x82;
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        encoded.write(siz, 0, siz.length - 2);
        encoded.write(CODING);
        encoded.write(main);
        // 가로 방향의 1화소 타일을 파일 순서대로 저장한다.
        for (int i = 0; i < parts.length; i++) {
            encoded.write(PdfJpxCodestreamTest.part(i, 0, 1, -1, parts[i], true, new byte[depths.length]));
        }
        encoded.write(PdfJpxTileSamplesTest.hex("ffd9"));
        return encoded.toByteArray();
    }

    /** Encodes an NLT segment with a hexadecimal payload. / 16진수 본문으로 NLT 세그먼트를 인코딩한다.
     * @param fields hexadecimal payload / 16진수 본문
     * @return complete NLT marker / 전체 NLT 마커
     * @throws IOException if the marker cannot be built / 마커를 만들지 못할 때
     */
    private static byte[] marker(String fields) throws IOException {
        return PdfJpxMctTest.marker(PdfJpxNlt.MARKER, fields);
    }

    /** Checks that an invalid image reports the expected NLT diagnostic. / 잘못된 이미지에 예상 NLT 진단이 나오는지 확인한다.
     * @param raw complete encoded stream / 전체 인코딩 스트림
     * @param diagnostic expected diagnostic substring / 예상 진단 일부
     * @throws IOException on an unexpected test failure / 예상과 다른 시험 실패 시
     */
    private static void reject(byte[] raw, String diagnostic) throws IOException {
        try {
            PdfJpxImage.decode(PdfJpxContainer.read(raw));
            Check.fail("Accepted an invalid JPEG 2000 non-linearity");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "JPEG 2000 non-linearity diagnostic");
        }
    }
}
