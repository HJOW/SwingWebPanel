package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 tile-component synthesis from encoded OpenJPEG fixtures. / OpenJPEG 부호화 표본에서 JPEG 2000 타일 성분 합성을 검사한다. */
public final class PdfJpxTileSamplesTest {
    /** Grayscale fixture for integer 5/3, with COD and QCD in front of its packets. / COD·QCD와 패킷을 담은 정수 5/3 회색 표본. */
    private static final String REVERSIBLE = "ff52000c00000001000104040001ff5c00074040484850";
    /** Packet bytes for the 5/3 fixture. / 5/3 표본의 패킷 바이트. */
    private static final String REVERSIBLE_PACKETS = "cfb40c07197fc3ea049f802c3ed070056b793f0f2034b61706e3b7b27e6153";
    /** Grayscale fixture's COD and QCD for 9/7. / 9/7 회색 표본의 COD·QCD. */
    private static final String IRREVERSIBLE = "ff52000c00000001000104040000ff5c000b42482457d357d35762";
    /** Packet bytes for the 9/7 fixture. / 9/7 표본의 패킷 바이트. */
    private static final String IRREVERSIBLE_PACKETS = "cfc00c071c6fc1f50247e00b0fb41c0571daf70f2037d05f06e29803d758d4";
    /** Original unsigned sample values for the 5 by 3 tile. / 5×3 타일의 원래 부호 없는 샘플. */
    private static final int[] ORIGINAL = { 0, 128, 128, 144, 255, 3, 30, 46, 54, 60, 79, 86, 122, 197, 221 };

    /** Creates tile synthesis tests. / 타일 합성 시험을 만든다. */
    public PdfJpxTileSamplesTest() {
    }

    /** Reconstructs both transforms with odd horizontal and vertical origins. / 홀수 가로·세로 원점에서 두 변환으로 복원한다.
     * @throws IOException if fixture construction or decoding fails / 시험 자료 생성 또는 해석 실패 시
     */
    public void testReversibleAndIrreversibleOffsetTile() throws IOException {
        double[] reversible = reconstruct(REVERSIBLE, REVERSIBLE_PACKETS);
        double[] irreversible = reconstruct(IRREVERSIBLE, IRREVERSIBLE_PACKETS);
        int[] expected = ORIGINAL.clone();
        expected[10] = 78;
        // 원래 정수 샘플과 OpenJPEG의 9/7 결과를 차례대로 대조한다.
        for (int i = 0; i < ORIGINAL.length; i++) {
            Check.near(ORIGINAL[i] - 128, reversible[i], 0, "5/3 tile coefficient " + i);
            Check.near(expected[i] - 128, irreversible[i], 1.0, "9/7 tile coefficient " + i);
        }
    }

    /** Checks that cumulative reconstruction work cannot exceed its budget. / 누적 복원 작업량이 한도를 초과할 수 없는지 확인한다.
     * @throws PdfException on an unexpected failure of a small charge / 작은 작업량 차감에서 예상 밖 오류 시
     */
    public void testReconstructionWorkLimit() throws PdfException {
        PdfJpxTileSamples.Work work = new PdfJpxTileSamples.Work();
        work.take(17);
        try {
            work.take(Long.MAX_VALUE);
            Check.fail("Accepted work beyond the JPEG 2000 reconstruction limit");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, error.getKind(), "shared wavelet budget");
        }
    }

    /** Recreates the one-tile file using a minimal header for the captured packets. / 보관한 패킷에 최소 머리부를 붙여 한 타일 파일을 다시 만든다.
     * @param headers encoded coding and quantization markers / 인코딩한 부호화 및 양자화 마커
     * @param packets captured tile packets / 보관한 타일 패킷
     * @return reconstructed component before DC offset / DC 오프셋 적용 전의 복원 성분
     * @throws IOException if the fixture cannot be made or read / 시험 자료를 만들거나 읽지 못했을 때
     */
    private static double[] reconstruct(String headers, String packets) throws IOException {
        byte[] siz = PdfJpxGeometryTest.sizStream(new int[] { 8, 4, 3, 1, 16, 16, 1, 0 }, new int[][] { { 7, 1, 1 } });
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(bytes);
        output.write(siz, 0, siz.length - 2);
        output.write(hex(headers));
        output.write(PdfJpxCodestreamTest.part(0, 0, 1, -1, new byte[0], true, hex(packets)));
        output.writeShort(0xFFD9);
        PdfJpxCodestream stream = PdfJpxCodestream.read(PdfJpxContainer.read(bytes.toByteArray()));
        PdfJpxPackets decoded = PdfJpxPackets.readTile(stream, 0, PdfJpxPacketHeaders.main(stream));
        return PdfJpxTileSamples.reconstruct(decoded, stream.tiles[0].options, 0, new PdfJpxTileSamples.Work());
    }

    /** Converts hexadecimal test fixture text into bytes. / 16진수 시험 자료 텍스트를 바이트로 바꾼다.
     * @param value hexadecimal encoded packet or header bytes / 16진수로 인코딩한 패킷 또는 머리부 바이트
     * @return decoded bytes / 해석한 바이트
     */
    private static byte[] hex(String value) {
        byte[] bytes = new byte[value.length() / 2];
        // 두 개의 16진수 문자마다 한 바이트를 읽는다.
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(value.substring(2 * i, 2 * i + 2), 16);
        }
        return bytes;
    }
}
