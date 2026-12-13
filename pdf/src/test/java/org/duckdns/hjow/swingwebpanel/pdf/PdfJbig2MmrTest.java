package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.security.MessageDigest;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises the Annex H and synthetic JBIG2 T.6 bitmap streams. / 부속서 H와 합성 JBIG2 T.6 비트맵 스트림을 시험한다. */
public final class PdfJbig2MmrTest {
    /** T.6 end-of-facsimile-block code consisting of two 12-bit markers. / 12비트 표식 두 개로 이루어진 T.6 블록 종료 부호. */
    private static final String EOFB = "000000000001000000000001";
    /** A 12-sample horizontal row with six white, four black and two white pixels. / 흰색 6·검정 4·흰색 2인 12샘플 수평 행. */
    private static final String ROW = "001" + "1110" + "011" + "1";

    /** Creates tests for the shared T.6 decoder's JBIG2 mode. / 공용 T.6 디코더의 JBIG2 모드 시험을 만든다. */
    public PdfJbig2MmrTest() {
    }

    /** Checks T.88's optional marker rule for a bounded bitmap. / 크기가 정해진 비트맵에서 T.88 선택 종료 규칙을 확인한다.
     * @throws IOException if the MMR samples cannot be read / MMR 샘플을 읽을 수 없을 때
     */
    public void testBoundedMemberAcceptsOptionalEofb() throws IOException {
        Cursor without = PdfJbig2PageTest.payload(39, PdfFaxTest.packed(ROW));
        Cursor with = PdfJbig2PageTest.payload(39, PdfFaxTest.packed(ROW + EOFB));
        PdfJbig2Bitmap absent = PdfJbig2Bitmap.mmr(without, 12, 1, true);
        PdfJbig2Bitmap present = PdfJbig2Bitmap.mmr(with, 12, 1, true);
        Check.equal(0, without.remaining(), "fixed member consumes the complete known range without a marker");
        Check.equal(0, with.remaining(), "fixed member also consumes the optional marker's bytes");
        Check.equal(1, absent.sample(6, 0), "native MMR black maps to one");
        Check.equal(0, absent.sample(10, 0), "native MMR white maps to zero");
        Check.equal(1, present.sample(9, 0), "bounded member with EOFB reconstructs the same black run");
        byte[] bytes = present.pdfSamples();
        Check.equal(0xfc, bytes[0] & 255, "PDF gray samples invert the first two black bits in byte one");
        Check.equal(0x3f, bytes[1] & 255, "remaining black samples stay separate from padding");
    }

    /** Consumes a required marker and resumes exactly at the next byte-aligned bitmap. / 필수 표식을 소비하고 다음 바이트 정렬 비트맵에서 정확히 재개한다.
     * @throws IOException if the MMR samples cannot be read / MMR 샘플을 읽을 수 없을 때
     */
    public void testTwoConsecutiveMembers() throws IOException {
        byte[] first = PdfFaxTest.packed(ROW + EOFB);
        byte[] second = PdfFaxTest.packed("1" + EOFB);
        Cursor input = PdfJbig2PageTest.payload(39, PdfJpxPacketRoutingTest.join(first, second, new byte[] { 0x54 }));
        PdfJbig2Bitmap one = PdfJbig2Bitmap.mmr(input, 12, 1, false);
        Check.equal(0, one.sample(5, 0), "the first bitmap preserves the leading white run");
        Check.equal(second.length + 1, input.remaining(), "after EOFB the next complete member is unread");
        PdfJbig2Bitmap two = PdfJbig2Bitmap.mmr(input, 12, 1, false);
        Check.equal(0, two.sample(6, 0), "new bitmap starts with a white reference line");
        Check.equal(0x54, input.read(1), "following byte is outside both MMR members");
    }

    /** Rejects invalid JBIG2 T.6 extensions, partial rows and unfinished framing. / 잘못된 JBIG2 T.6 확장, 불완전한 행과 끝나지 않은 프레이밍을 거부한다.
     * @throws IOException on unexpected fixture failures / 예상 밖 시험 실패 시
     */
    public void testMmrFramingErrors() throws IOException {
        reject(ROW, false, "Missing PDF JBIG2 MMR EOFB");
        reject(ROW + "000000000001001000000001", false, "Missing PDF JBIG2 MMR EOFB");
        reject("0000001111", true, "T.6 extension is invalid");
        reject("001", true, "CCITT");
    }

    /** Reconstructs every sample of the 54 by 44 Annex H MMR region. / 부속서 H의 54×44 MMR 영역의 모든 샘플을 복원한다.
     * @throws Exception if the example or reference digest cannot be read / 예제 또는 참조 다이제스트를 읽지 못할 때
     */
    public void testAnnexHGenericRegion() throws Exception {
        byte[] data = PdfJpxTileSamplesTest.hex("26a071cea7fffffffffffffffffffffffffffffffffffffff8f0");
        Cursor input = PdfJbig2PageTest.payload(39, data);
        checkAnnexHRegion(PdfJbig2Bitmap.mmr(input, 54, 44, true));
    }

    /** Checks the bitmap shared by Annex H's first two generic region examples. / 부속서 H의 첫 두 일반 영역 예제가 공유하는 비트맵을 확인한다.
     * @param bitmap independently decoded native samples / 독립적으로 디코딩한 원래 샘플
     * @throws Exception if the bitmap or reference digest cannot be read / 비트맵 또는 참조 다이제스트를 읽지 못할 때
     */
    static void checkAnnexHRegion(PdfJbig2Bitmap bitmap) throws Exception {
        byte[] samples = bitmap.pdfSamples();
        Check.equal(308, samples.length, "each 54-pixel bitmap row is packed in seven bytes");
        byte[] expected = PdfJpxTileSamplesTest.hex("f32bf0b0112d24de23fa5a3ab83884ac7e8f8258785fa64bddd557fed47f44d0");
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(samples);
        // Poppler가 부속서의 독립 PDF 일반 영역에서 출력한 전체 샘플 다이제스트와 대조한다.
        for (int i = 0; i < expected.length; i++) {
            Check.equal(expected[i], digest[i], "Annex H generic bitmap digest byte " + i);
        }
    }

    /** Verifies an MMR error diagnostic for explicit code words. / 명시한 부호어에서 MMR 오류 진단을 검증한다.
     * @param words concatenated code bits / 연이어 있는 부호 비트
     * @param fixed whether the member has a known length / 멤버 길이를 아는지 여부
     * @param diagnostic expected message fragment / 기대 메시지 조각
     * @throws IOException on unexpected fixture failures / 예상 밖 시험 실패 시
     */
    private static void reject(String words, boolean fixed, String diagnostic) throws IOException {
        try {
            Cursor input = PdfJbig2PageTest.payload(39, PdfFaxTest.packed(words));
            PdfJbig2Bitmap.mmr(input, 12, 1, fixed);
            Check.fail("Accepted invalid JBIG2 MMR data");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "MMR failure diagnostic");
        }
    }
}
