package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises JPEG 2000 Part 2 transform declarations in codestream headers. / 코드스트림 머리부의 JPEG 2000 2부 변환 선언을 검증한다. */
public final class PdfJpxMctTest {
    /** Irreversible two-component coding parameters with array MCT selected. / 배열 다성분 변환을 선택한 비가역 두 성분 부호화 매개변수. */
    private static final String CODING = "ff52000c00000001020004040000ff5c0005424000";
    /** Three unsigned eight-bit output components for two coded planes. / 부호화 평면 둘을 위한 부호 없는 8비트 출력 성분 셋. */
    private static final String DEPTHS = "800307";
    /** MCC with reordered inputs, outputs, offset array 2 and matrix array 1. / 재정렬한 입출력과 오프셋 배열 2, 행렬 배열 1을 지정한 MCC. */
    private static final String COLLECTION = "00000700000001018002000100000003020001000201";

    /** Creates the array transform declaration tests. / 배열 변환 선언 시험 객체를 만든다. */
    public PdfJpxMctTest() {
    }

    /** Reads signed integers and floats across marker boundaries with reordered columns and rows. / 마커 경계를 넘어 부호 있는 정수와 실수를 읽고 열과 행의 순서를 바꾼다.
     * @throws IOException if the fixture cannot be constructed or decoded / 시험 자료를 만들거나 디코딩하지 못할 때
     */
    public void testContinuedArrayAndCollection() throws IOException {
        byte[] firstArray = marker(PdfJpxMct.MCT, "000005010001ffffff");
        byte[] lastArray = marker(PdfJpxMct.MCT, "00010501fe0000000300000004000000050000000600000007");
        byte[] firstCollection = marker(PdfJpxMct.MCC, "000007000100010180020001");
        byte[] lastCollection = marker(PdfJpxMct.MCC, "00010700000003020001000201");
        byte[] offsets = marker(PdfJpxMct.MCT, "00000a0200004128000041a00000c0800000");
        byte[] order = marker(PdfJpxMct.MCO, "0107");
        PdfJpxCodestream stream = read(new byte[0], marker(PdfJpxMct.CBD, DEPTHS), firstArray, lastArray,
                firstCollection, lastCollection, offsets, order);
        PdfJpxMct transform = stream.tiles[0].transform;
        Check.equal(3, stream.outputDepths().length, "CBD count is independent of SIZ count");
        Check.equal(7, stream.outputDepths()[2], "uniform depth expands to each output");
        Check.equal(1, transform.inputs[0], "first column is input one");
        Check.equal(0, transform.inputs[1], "second column is input zero");
        Check.equal(2, transform.outputs[0], "first row is output two");
        Check.equal(0, transform.outputs[1], "second row is output zero");
        Check.near(-2, transform.matrix[0], 0, "negative int32 coefficient straddles segments");
        Check.near(7, transform.matrix[5], 0, "matrix retains row-major order");
        Check.near(10.5, transform.offsets[0], 0, "offset contains a fractional float");
        Check.near(-4, transform.offsets[2], 0, "negative float offset");
    }

    /** Chooses tile-specific arrays and supports explicitly disabling a main-header order. / 타일별 배열을 선택하고 주 머리부 순서의 명시적 해제를 지원한다.
     * @throws IOException if the fixture cannot be constructed or decoded / 시험 자료를 만들거나 디코딩하지 못할 때
     */
    public void testTileArrayOverridesAndDisabledOrder() throws IOException {
        byte[] mainMatrix = marker(PdfJpxMct.MCT, "000001010000000100020003000400050006");
        byte[] mainOffsets = marker(PdfJpxMct.MCT, "000002020000000000000000");
        byte[] collection = marker(PdfJpxMct.MCC, COLLECTION);
        byte[] order = marker(PdfJpxMct.MCO, "0107");
        byte[] tileMatrix = marker(PdfJpxMct.MCT, "00000d0100003ff8000000000000bfe0000000000000"
                + "00000000000000004000000000000000c0000000000000003ff0000000000000");
        byte[] tileOffsets = marker(PdfJpxMct.MCT, "000002020000ffff0000ff80");
        byte[] depths = marker(PdfJpxMct.CBD, "0003070b87");
        PdfJpxCodestream stream = read(PdfJpxPacketRoutingTest.join(tileMatrix, tileOffsets), depths,
                mainMatrix, mainOffsets, collection, order);
        PdfJpxMct transform = stream.tiles[0].transform;
        Check.equal(0x87, stream.outputDepths()[2], "CBD supplies signed depth individually");
        Check.near(1.5, transform.matrix[0], 0, "tile overrides the main integer array with doubles");
        Check.near(-0.5, transform.matrix[1], 0, "negative double coefficient");
        Check.near(-128, transform.offsets[2], 0, "tile overrides signed int16 offsets");
        PdfJpxCodestream disabled = read(marker(PdfJpxMct.MCO, "00"), depths, mainMatrix, mainOffsets, collection, order);
        Check.isTrue(disabled.tiles[0].transform == null, "tile order disables the main transform");
    }

    /** Rejects missing arrays, invalid collection indices and incomplete series. / 배열 누락, 모음 색인 오류와 빠진 마커 조각을 거부한다.
     * @throws IOException when the fixture cannot be created / 시험 자료를 만들지 못할 때
     */
    public void testMissingAndInvalidTransformDeclarations() throws IOException {
        byte[] collection = marker(PdfJpxMct.MCC, COLLECTION);
        byte[] depths = marker(PdfJpxMct.CBD, DEPTHS);
        byte[] order = marker(PdfJpxMct.MCO, "0107");
        reject("CBD marker", collection, order);
        reject("transform collection", depths, order);
        reject("transform array", depths, collection, order);
        reject("Incomplete", depths, collection, order, marker(PdfJpxMct.MCT, "0000010100010001"));
        reject("component index", depths, order, marker(PdfJpxMct.MCC, "0000070000000101000200020003020001000000"));
    }

    /** Writes a different number of reconstructed components in their declared domains. / 복원 성분을 다른 개수와 각각 선언한 정의역으로 쓴다.
     * @throws IOException when the boxed test image cannot be made or decoded / 상자형 시험 이미지를 만들거나 디코딩하지 못할 때
     */
    public void testDifferentOutputCountAndDepths() throws IOException {
        byte[] raw = stream(new byte[0], marker(PdfJpxMct.CBD, "0003078708"),
                marker(PdfJpxMct.MCT, "000001010000000100020003000400050006"),
                marker(PdfJpxMct.MCT, "00000a02000041fc000043960000c2700000"),
                marker(PdfJpxMct.MCC, COLLECTION), marker(PdfJpxMct.MCO, "0107"));
        byte[] depths = { 7, (byte) 0x87, 8 };
        byte[] boxedHeader = PdfJpxContainerTest.header(1, 1, 3, 255, depths);
        byte[] boxedStream = PdfJpxContainerTest.box("jp2c", raw, 0);
        byte[] boxed = PdfJpxContainerTest.container("jpx ", "jpxb", boxedHeader, boxedStream, new byte[0]);
        PdfJpxImage decoded = PdfJpxImage.decode(PdfJpxContainer.read(boxed));
        Check.equal(2, decoded.geometry.components.length, "two coded input components are kept for packet geometry");
        Check.equal(3, decoded.components.length, "three reconstructed outputs have storage");
        Check.equal(255, decoded.components[0].samples[0], "output zero rounds and clips its matrix result to 8 bits");
        Check.equal(-60, decoded.components[1].samples[0], "output one retains a signed additive offset");
        Check.equal(32, decoded.components[2].samples[0], "output two rounds the fractional offset without another DC shift");
        Check.equal(9, decoded.components[2].sampling.precision, "output depth comes from CBD");

        depths[2] = 7;
        boxedHeader = PdfJpxContainerTest.header(1, 1, 3, 255, depths);
        boxed = PdfJpxContainerTest.container("jpx ", "jpxb", boxedHeader, boxedStream, new byte[0]);
        try {
            PdfJpxImage.decode(PdfJpxContainer.read(boxed));
            Check.fail("Accepted a mismatched JPX output depth");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "output depth disagrees", "JPX header agrees with CBD output depths");
        }
    }

    /** Builds a minimal array-transform codestream for a header validation. / 머리부 검사에 필요한 최소 배열 변환 코드스트림을 만든다.
     * @param tile optional first tile-part marker bytes / 선택 첫 타일 부분의 마커 바이트
     * @param markers optional main header marker bytes / 선택 주 머리부 마커 바이트
     * @return parsed codestream headers and tile setup / 해석한 코드스트림 머리부와 타일 설정
     * @throws IOException if the test stream cannot be framed or read / 시험 스트림을 구성하거나 읽지 못할 때
     */
    private static PdfJpxCodestream read(byte[] tile, byte[]... markers) throws IOException {
        byte[] stream = stream(tile, markers);
        return PdfJpxCodestream.read(PdfJpxContainer.read(stream));
    }

    /** Encodes the header and tile for a two-component one-sample image. / 두 성분과 한 샘플 이미지의 머리부와 타일을 인코딩한다.
     * @param tile optional first tile-part marker bytes / 선택 첫 타일 부분의 마커 바이트
     * @param markers optional main header marker bytes / 선택 주 머리부 마커 바이트
     * @return complete raw JPEG 2000 codestream / 완전한 원시 JPEG 2000 코드스트림
     * @throws IOException if the test stream cannot be encoded / 시험 스트림을 인코딩하지 못할 때
     */
    private static byte[] stream(byte[] tile, byte[]... markers) throws IOException {
        byte[] siz = PdfJpxGeometryTest.sizStream(new int[] { 1, 1, 0, 0, 1, 1, 0, 0 },
                new int[][] { { 7, 1, 1 }, { 7, 1, 1 } });
        siz[6] = (byte) 0x81;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        buffer.write(siz, 0, siz.length - 2);
        buffer.write(PdfJpxTileSamplesTest.hex(CODING));
        // 머리부의 선택 마커를 정해진 순서로 기록한다.
        for (byte[] marker : markers) {
            buffer.write(marker);
        }
        buffer.write(PdfJpxCodestreamTest.part(0, 0, 1, -1, tile, true, new byte[2]));
        buffer.write(PdfJpxTileSamplesTest.hex("ffd9"));
        return buffer.toByteArray();
    }

    /** Writes a marker with a hexadecimal payload and computed length. / 16진수 본문과 계산한 길이로 마커를 쓴다.
     * @param code marker code / 마커 부호
     * @param payload hexadecimal marker payload / 16진수 마커 본문
     * @return encoded marker segment / 인코딩된 마커 세그먼트
     * @throws IOException if the test marker cannot be encoded / 시험 마커를 인코딩하지 못할 때
     */
    static byte[] marker(int code, String payload) throws IOException {
        byte[] body = PdfJpxTileSamplesTest.hex(payload);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        output.writeShort(code);
        output.writeShort(body.length + 2);
        output.write(body);
        return buffer.toByteArray();
    }

    /** Checks the transform-header failure diagnostic. / 변환 머리부 실패의 진단을 확인한다.
     * @param message expected diagnostic substring / 기대하는 진단 일부
     * @param markers marker sequence for the invalid stream / 잘못된 스트림의 마커 순서
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    private static void reject(String message, byte[]... markers) throws IOException {
        try {
            read(new byte[0], markers);
            Check.fail("Accepted an invalid JPEG 2000 array transform");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), message, "JPEG 2000 array transform diagnostic");
        }
    }
}
