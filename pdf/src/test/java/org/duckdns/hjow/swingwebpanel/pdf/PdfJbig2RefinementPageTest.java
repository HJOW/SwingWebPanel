package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks placement of refinement output and the lifetime of intermediate references. / 개선 결과의 배치와 중간 참조의 수명을 확인한다. */
public final class PdfJbig2RefinementPageTest {
    /** Template zero adaptive offsets and MQ payload for an originally black rectangle. / 원래 검정 사각형을 개선하는 템플릿 0 적응 변위와 MQ 본문. */
    private static final String FIRST = "02fd000201fc350ff25f7227f67bdfffac";
    /** Template one MQ payload for the same originally black rectangle. / 같은 원래 검정 사각형을 개선하는 템플릿 1 MQ 본문. */
    private static final String PAGE = "03f40261691dae85452cbfffac";
    /** Template zero payload refining the result of the previous operation. / 직전 개선 결과를 참조하는 템플릿 0 MQ 본문. */
    private static final String SECOND = "02fd000201fb88fc69c9bb25cf99014565954ed3ffac";
    /** Packed expected samples for a refinement against a black rectangle. / 검정 사각형을 참조한 개선의 압축 기대 샘플. */
    private static final String FIRST_PIXELS = "1c67800f2d278007000f80072667800f07c7";
    /** Packed expected samples after two successive refinements. / 연속 개선 두 번 뒤의 압축 기대 샘플. */
    private static final String SECOND_PIXELS = "1c67cc9f2d27a557400f96972667c71f07c7";
    /** Explicit arithmetic samples without typical prediction for the page reference. / 쪽 참조에서 전형 예측을 사용하지 않는 명시 산술 샘플. */
    private static final String PAGE_EXPLICIT = "01e601e6056807144da0120ffc7ccdffac";
    /** First explicit refinement of the auxiliary bitmap. / 보조 비트맵의 첫 명시 개선. */
    private static final String FIRST_EXPLICIT = "00fd000201f46ba129d1e49d06d1809c7a95f391ffac";
    /** Second explicit refinement of the auxiliary bitmap. / 보조 비트맵의 두 번째 명시 개선. */
    private static final String SECOND_EXPLICIT = "01e2f2daf8391fc84609d572c2a328efffac";

    /** Creates tests for embedded refinement sections. / 내장 개선 구역 시험을 만든다. */
    public PdfJbig2RefinementPageTest() {
    }

    /** Uses a page subrectangle as the unchanging reference for immediate REPLACE. / 즉시 REPLACE에 쪽 일부 사각형을 고정 참조로 사용한다.
     * @throws IOException on fixture or rendering failure / 시험 자료 또는 렌더링 실패 시
     */
    public void testImmediateRefinementReplacesPageRectangle() throws IOException {
        byte[] samples = PdfJbig2.decode(pageReference(true), null, 19, 13);
        byte[] expected = PdfJpxTileSamplesTest.hex(FIRST_PIXELS);
        // 개선 사각형 안의 기대값과 그 밖의 기존 검정 쪽을 모두 대조한다.
        for (int y = 0; y < 13; y++) {
            // 원본 참조 사각형의 원점은 (3, 2)다.
            for (int x = 0; x < 19; x++) {
                long value = 0;
                if (x >= 3 && x < 16 && y >= 2 && y < 11) {
                    value = PdfBits.unsigned(expected, (long) (y - 2) * 16 + x - 3, 1);
                }
                Check.equal(value, PdfBits.unsigned(samples, (long) y * 24 + x, 1), "page reference pixel " + x + "," + y);
            }
        }
    }

    /** Consumes the second intermediate bitmap after the first refinement changed the reference. / 첫 개선이 참조를 변경한 뒤 새 중간 비트맵을 사용한다.
     * @throws IOException on fixture or rendering failure / 시험 자료 또는 렌더링 실패 시
     */
    public void testRefinementChainUsesItsNewIntermediateResult() throws IOException {
        byte[] samples = PdfJbig2.decode(intermediateChain(true), null, 13, 9);
        byte[] expected = PdfJpxTileSamplesTest.hex(SECOND_PIXELS);
        Check.equal(expected.length, samples.length, "the refinement occupies the complete page raster");
        // 첫 중간 원본의 검정 비트가 아닌 두 번째 개선 결과가 보여야 한다.
        for (int i = 0; i < samples.length; i++) {
            Check.equal(expected[i], samples[i], "twice-refined intermediate byte " + i);
        }
    }

    /** Compares explicitly coded refinement to independently rendered packed samples. / 명시 부호화한 개선을 독립 렌더링의 압축 샘플과 대조한다.
     * @throws IOException on fixture or rendering failure / 시험 자료 또는 렌더링 실패 시
     */
    public void testExplicitRefinementWithoutPrediction() throws IOException {
        byte[] actual = PdfJbig2.decode(intermediateChain(false), null, 13, 9);
        byte[] expected = PdfJpxTileSamplesTest.hex("31c799374b4faa972aa75a4f9337718fc0ff");
        // 전형 예측 없이 같은 종류의 중간 영역 연쇄를 사용한 결과를 확인한다.
        for (int i = 0; i < expected.length; i++) {
            Check.equal(expected[i], actual[i], "explicit intermediate refinement byte " + i);
        }
        actual = PdfJbig2.decode(pageReference(false), null, 19, 13);
        Check.equal(0, PdfBits.unsigned(actual, 0, 1), "outside the explicit refinement keeps the black page default");
        Check.equal(1, PdfBits.unsigned(actual, 2 * 24 + 6, 1), "explicit refinement replaces a black reference pixel");
    }

    /** Rejects inconsistent reference geometry and conflicting page blend operators. / 일치하지 않는 참조 영역과 충돌하는 쪽 합성 연산을 거부한다.
     * @throws IOException on unexpected fixture failure / 예상 밖 시험 자료 실패 시
     */
    public void testRefinementReferenceErrors() throws IOException {
        byte[] info = information(13, 9, 64 | 32 | 2);
        byte[] intermediate = blackReference();
        byte[] shifted = region(3, 42, 13, 9, 1, 0, 0, FIRST, 2);
        byte[] wrongOperator = region(3, 42, 13, 9, 0, 0, 4, FIRST, 2);
        reject(PdfJpxPacketRoutingTest.join(info, intermediate, shifted), "disagrees with its reference area");
        reject(PdfJpxPacketRoutingTest.join(info, intermediate, wrongOperator), "disagrees with its reference area");
        reject(PdfJpxPacketRoutingTest.join(info, region(2, 42, 13, 9, 0, 0, 0, PAGE)), "incompatible page combination operator");
        reject(PdfJpxPacketRoutingTest.join(info, region(2, 42, 13, 9, 0, 0, 4, "fcffac")), "refinement region flags");
    }

    /** Creates the independent page-reference fixture for rendering comparison. / 독립 렌더링 대조에 사용할 쪽 참조 시험 자료를 만든다.
     * @param predict whether to exercise typical prediction / 전형 예측을 사용할지 여부
     * @return embedded page information and immediate refinement / 내장 쪽 정보와 즉시 개선
     * @throws IOException on fixture writing failure / 시험 자료 기록 실패 시
     */
    static byte[] pageReference(boolean predict) throws IOException {
        return PdfJpxPacketRoutingTest.join(information(19, 13, 64 | 4 | 2), region(2, 42, 13, 9, 3, 2, 4, predict ? PAGE : PAGE_EXPLICIT));
    }

    /** Creates the intermediate generic and two refinement segments for independent comparison. / 독립 대조를 위해 중간 일반 영역과 개선 세그먼트 두 개를 만든다.
     * @param predict whether to exercise typical prediction / 전형 예측을 사용할지 여부
     * @return embedded page information followed by the intermediate chain / 내장 쪽 정보와 그 뒤의 중간 영역 연쇄
     * @throws IOException on fixture writing failure / 시험 자료 기록 실패 시
     */
    static byte[] intermediateChain(boolean predict) throws IOException {
        return PdfJpxPacketRoutingTest.join(information(13, 9, 64 | 32 | 2), blackReference(),
                region(3, 40, 13, 9, 0, 0, 0, predict ? FIRST : FIRST_EXPLICIT, 2),
                region(4, 43, 13, 9, 0, 0, 0, predict ? SECOND : SECOND_EXPLICIT, 3));
    }

    /** Encodes a black rectangle as T.6 generic reference data. / 검정 사각형을 T.6 일반 영역 참조 데이터로 부호화한다.
     * @return complete intermediate generic segment / 완전한 중간 일반 영역 세그먼트
     * @throws IOException if the fixture cannot be written / 시험 자료를 기록하지 못할 때
     */
    private static byte[] blackReference() throws IOException {
        StringBuilder code = new StringBuilder("0010011010100000100");
        // 첫 행은 폭 13 전부를 검정으로 기록한다. 뒤의 행마다 전환 두 개를 재사용한다.
        for (int y = 1; y < 9; y++) {
            code.append("11");
        }
        byte[] payload = PdfJpxPacketRoutingTest.join(PdfJbig2PageTest.regionInformation(13, 9, 0, 0, 0),
                new byte[] { 1 }, PdfFaxTest.packed(code.toString()));
        return PdfJbig2SegmentTest.segment(2, 36, 1, payload, 1);
    }

    /** Writes the first page segment with a chosen page flag field. / 고른 플래그 필드로 첫 쪽 세그먼트를 기록한다.
     * @param width page width / 쪽 너비
     * @param height page height / 쪽 높이
     * @param flags page flags / 쪽 플래그
     * @return page information segment / 쪽 정보 세그먼트
     * @throws IOException if the fixture cannot be written / 시험 자료를 기록하지 못할 때
     */
    private static byte[] information(int width, int height, int flags) throws IOException {
        return PdfJbig2SegmentTest.segment(1, 48, 1, PdfJbig2PageTest.pageInformation(width, height, flags, 0), 1);
    }

    /** Encodes a refinement header and payload, preserving referred-to segment order. / 참조 세그먼트 순서를 지켜 개선 머리부와 본문을 기록한다.
     * @param number segment number / 세그먼트 번호
     * @param type segment type / 세그먼트 유형
     * @param width bitmap width / 비트맵 너비
     * @param height bitmap height / 비트맵 높이
     * @param x page column / 쪽 열
     * @param y page row / 쪽 행
     * @param operation external composition operator / 외부 합성 연산
     * @param encoded hexadecimal refinement data / 16진수 개선 데이터
     * @param refs referred-to segment numbers / 참조 세그먼트 번호
     * @return complete refinement segment / 완전한 개선 세그먼트
     * @throws IOException if the fixture cannot be written / 시험 자료를 기록하지 못할 때
     */
    private static byte[] region(int number, int type, int width, int height, int x, int y, int operation, String encoded,
            int... refs) throws IOException {
        byte[] header = PdfJbig2PageTest.regionInformation(width, height, x, y, operation);
        byte[] payload = PdfJpxPacketRoutingTest.join(header, PdfJpxTileSamplesTest.hex(encoded));
        return PdfJbig2SegmentTest.segment(number, type, 1, payload, 1, refs);
    }

    /** Checks a reported refinement error before any output is returned. / 출력이 반환되기 전에 발생한 개선 오류를 확인한다.
     * @param page embedded page bytes / 내장 쪽 바이트
     * @param diagnostic expected message fragment / 기대 메시지 조각
     * @throws IOException on unexpected fixture failure / 예상 밖 시험 자료 실패 시
     */
    private static void reject(byte[] page, String diagnostic) throws IOException {
        try {
            PdfJbig2.decode(page, null, 13, 9);
            Check.fail("Accepted an invalid JBIG2 page refinement");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "refinement reference diagnostic");
        }
    }
}
