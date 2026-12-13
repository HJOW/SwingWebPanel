package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Bitmap.Operation;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Page.Region;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests packed JBIG2 combinations and page control without a codec dependency. / 코덱 의존성 없이 압축 JBIG2 합성과 쪽 제어를 시험한다. */
public final class PdfJbig2PageTest {
    /** Creates the bitmap and page tests. / 비트맵과 쪽 시험을 만든다. */
    public PdfJbig2PageTest() {
    }

    /** Compares all operators and both clip directions to per-pixel Boolean logic. / 모든 연산과 양쪽 자르기를 화소별 불리언 연산과 대조한다.
     * @throws IOException if a bitmap cannot be created or composed / 비트맵을 만들거나 합성할 수 없을 때
     */
    public void testPackedCombinationAndClip() throws IOException {
        PdfJbig2Bitmap source = new PdfJbig2Bitmap(11, 3, false);
        // 두 바이트와 여러 행에 걸쳐 서로 다른 표본을 채운다.
        for (int y = 0; y < source.height; y++) {
            // 각 위치에 일정하지만 반복 간격이 다른 검정 표본을 기록한다.
            for (int x = 0; x < source.width; x++) {
                source.set(x, y, incoming(x, y));
            }
        }
        // 상위 비트 정렬과 대상 경계를 바꾸어 모든 연산을 반복한다.
        for (Operation operation : Operation.values()) {
            // 음수 배치부터 우측으로 완전히 벗어난 배치까지 확인한다.
            for (int dx = -12; dx <= 14; dx++) {
                int dy = dx % 5;
                PdfJbig2Bitmap target = new PdfJbig2Bitmap(13, 4, false);
                // 대상 비트에도 섞인 흑백을 넣어 원본 연산과 구분한다.
                for (int y = 0; y < target.height; y++) {
                    // 모든 열을 독립적인 식으로 계산한다.
                    for (int x = 0; x < target.width; x++) {
                        target.set(x, y, existing(x, y));
                    }
                }
                target.combine(source, dx, dy, operation);
                checkPixels(source, target, dx, dy, operation);
            }
        }
    }

    /** Verifies black and white page defaults and the final PDF sample polarity. / 흑백 쪽 기본값과 최종 PDF 샘플의 극성을 확인한다.
     * @throws IOException if the page cannot be composed / 쪽을 합성할 수 없을 때
     */
    public void testPageDefaultsAndImagePolarity() throws IOException {
        PdfJbig2Page black = page(10, 3, 10, 3, 4 | 8, 0);
        PdfJbig2Bitmap mask = new PdfJbig2Bitmap(4, 1, false);
        mask.set(0, 0, 1);
        mask.set(2, 0, 1);
        black.paint(region(4, 1, 7, 1, 1), mask, false);
        byte[] samples = black.finish();
        Check.equal(6, samples.length, "ten pixels include an independent padded byte per row");
        Check.equal(0, samples[0] & 255, "black default maps to zero PDF samples");
        Check.equal(0x3f, samples[1] & 255, "padding remains white");
        Check.equal(0, samples[2] & 255, "AND preserves the in-bounds black first pixel");
        Check.equal(0xbf, samples[3] & 255, "AND clears only the bit selected by a white source pixel");

        PdfJbig2Page white = page(8, 2, 8, 2, 64, 0);
        white.paint(region(4, 1, 2, 0, 4), mask, true);
        white.paint(region(4, 1, 0xffffffffL, 0, 0), mask, false);
        samples = white.finish();
        Check.equal(0xd7, samples[0] & 255, "page refinement replaces only the selected area");
        Check.equal(0xff, samples[1] & 255, "remaining row stays white");
        Check.equal(0, white.bitmap.sample(-1, 0), "out-of-range samples are white");
        Check.equal(0, white.bitmap.sample(8, 0), "right padding is outside the bitmap");
    }

    /** Confirms an unknown striped height using both inclusive end rows. / 두 줄무늬의 마지막 행을 통해 미지정 쪽 높이를 확인한다.
     * @throws IOException if the striped page cannot be read or drawn / 줄무늬가 있는 쪽을 읽거나 그릴 수 없을 때
     */
    public void testStripedPageUsesAbsoluteRows() throws IOException {
        PdfJbig2Page striped = page(8, 5, 8, -1, 0, 0x8003);
        PdfJbig2Bitmap first = new PdfJbig2Bitmap(3, 2, true);
        striped.paint(region(3, 3, 0, 0, 0), first, false);
        striped.endStripe(stripe(1));
        PdfJbig2Bitmap second = new PdfJbig2Bitmap(4, 3, true);
        striped.paint(region(4, 3, 2, 2, 0), second, false);
        striped.endStripe(stripe(4));
        byte[] samples = striped.finish();
        Check.equal(0x1f, samples[0] & 255, "first stripe starts at absolute row zero");
        Check.equal(0x1f, samples[1] & 255, "first end is inclusive");
        Check.equal(0xc3, samples[2] & 255, "second stripe starts at the next absolute row");
        Check.equal(0xc3, samples[4] & 255, "second stripe confirms the final image height");
    }

    /** Rejects inconsistent page layout, invalid placements and conflicting stripes. / 맞지 않는 쪽 배치, 올바르지 않은 영역과 줄무늬 충돌을 거부한다.
     * @throws IOException on unexpected input or output failures / 예상 밖 입출력 오류 시
     */
    public void testPageAndStripeErrors() throws IOException {
        rejectPage(7, 5, 0, 0, "dimensions disagree");
        rejectPage(8, -1, 0, 0, "striping information");
        rejectPage(8, 5, 128, 0, "page information");
        PdfJbig2Page layout = page(8, 5, 8, 5, 0, 0);
        PdfJbig2Bitmap area = new PdfJbig2Bitmap(4, 2, true);
        rejectRegion(layout, region(4, 2, 0, 0, 3), area, "incompatible page combination operator");
        rejectRegion(layout, region(3, 2, 0, 0, 0), area, "region dimensions");
        rejectStripe(layout, 1, "end of stripe row");
        PdfJbig2Page striped = page(8, 5, 8, -1, 0, 0x8003);
        rejectRegion(striped, region(4, 2, 0, 2, 0), area, "crosses its page stripe");
        striped.paint(region(4, 2, 0, 0, 0), area, false);
        rejectStripe(striped, 0, "end of stripe row");
        striped.endStripe(stripe(1));
        rejectStripe(striped, 1, "end of stripe row");
        rejectRegion(striped, region(4, 2, 0, 1, 0), area, "crosses its page stripe");
        try {
            striped.finish();
            Check.fail("Accepted an unknown height without a matching final stripe");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "final stripe height", "incomplete stripe diagnostic");
        }
        try {
            new PdfJbig2Bitmap(262144, 1024, false);
            Check.fail("Accepted a bitmap past the sample limit");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, error.getKind(), "bitmap allocation limit");
        }
    }

    /** Checks the packed result against independent formulas for the source and destination. / 원본과 대상의 독립 수식으로 압축 합성 결과를 검사한다.
     * @param source input bitmap / 입력 비트맵
     * @param target result bitmap / 결과 비트맵
     * @param dx placement column / 배치 열
     * @param dy placement row / 배치 행
     * @param operation tested logic operation / 시험할 논리 연산
     */
    private static void checkPixels(PdfJbig2Bitmap source, PdfJbig2Bitmap target, int dx, int dy, Operation operation) {
        // 자르기 영역이 겹치는 곳에만 논리 연산을 적용한다.
        for (int y = 0; y < target.height; y++) {
            // 바이트 조합을 쓰지 않고 개별 표본을 비교한다.
            for (int x = 0; x < target.width; x++) {
                int expected = existing(x, y);
                if (x >= dx && x < dx + source.width && y >= dy && y < dy + source.height) {
                    int value = incoming(x - dx, y - dy);
                    switch (operation) {
                        case OR: expected = expected == 1 || value == 1 ? 1 : 0; break;
                        case AND: expected *= value; break;
                        case XOR: expected = expected == value ? 0 : 1; break;
                        case XNOR: expected = expected == value ? 1 : 0; break;
                        default: expected = value;
                    }
                }
                Check.equal(expected, target.sample(x, y), "packed " + operation + " at offset " + dx + "," + dy + " pixel " + x + "," + y);
            }
        }
    }

    /** Derives a reproducible destination bit from its coordinates. / 좌표에서 재현 가능한 대상 비트를 구한다.
     * @param x column / 열
     * @param y row / 행
     * @return a destination bit / 대상 비트
     */
    private static int existing(int x, int y) {
        return (x + y) % 3 == 0 ? 1 : 0;
    }

    /** Derives a reproducible source bit from its coordinates. / 좌표에서 재현 가능한 원본 비트를 구한다.
     * @param x column / 열
     * @param y row / 행
     * @return a source bit / 원본 비트
     */
    private static int incoming(int x, int y) {
        return (x * 3 + y * 2) % 7 > 3 ? 1 : 0;
    }

    /** Builds page information for a chosen reference and output size. / 선택한 기준과 출력 크기에 대한 쪽 정보를 만든다.
     * @param width expected PDF width / 기대 PDF 너비
     * @param height expected PDF height / 기대 PDF 높이
     * @param sourceWidth declared JBIG2 width / 선언한 JBIG2 너비
     * @param sourceHeight declared JBIG2 height or negative for unknown / 선언한 JBIG2 높이, 미지정이면 음수
     * @param flags page flags / 쪽 플래그
     * @param stripe stripe flags / 줄무늬 플래그
     * @return parsed page / 해석한 쪽
     * @throws IOException if writing or opening fails / 기록 또는 열기 실패 시
     */
    private static PdfJbig2Page page(int width, int height, int sourceWidth, int sourceHeight, int flags, int stripe) throws IOException {
        byte[] info = PdfJbig2SegmentTest.segment(1, 48, 1, pageInformation(sourceWidth, sourceHeight, flags, stripe), 1);
        return new PdfJbig2Page(PdfJbig2Segment.read(info, null)[0].data(), width, height);
    }

    /** Encodes the given JBIG2 page information fields. / 지정한 JBIG2 쪽 정보 필드를 인코딩한다.
     * @param width declared bitmap width / 선언한 비트맵 너비
     * @param height declared bitmap height or negative for unknown / 선언한 비트맵 높이 또는 미지정이면 음수
     * @param flags page flags / 쪽 플래그
     * @param stripe stripe flags / 줄무늬 플래그
     * @return encoded page information bytes / 인코딩한 쪽 정보 바이트
     * @throws IOException if writing fails / 기록 실패 시
     */
    static byte[] pageInformation(int width, int height, int flags, int stripe) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(width);
        out.writeInt(height);
        out.writeLong(0);
        out.writeByte(flags);
        out.writeShort(stripe);
        return bytes.toByteArray();
    }

    /** Builds the shared region information structure. / 공통 영역 정보 구조를 만든다.
     * @param width region width / 영역 너비
     * @param height region height / 영역 높이
     * @param x page column / 쪽 열 위치
     * @param y page row / 쪽 행 위치
     * @param op composition field / 합성 필드
     * @return parsed region placement / 해석한 영역 배치
     * @throws IOException if writing or reading fails / 기록 또는 읽기 실패 시
     */
    private static Region region(int width, int height, long x, long y, int op) throws IOException {
        return new Region(payload(39, regionInformation(width, height, x, y, op)));
    }

    /** Encodes common placement information for a synthetic JBIG2 region. / 합성 JBIG2 영역의 공통 배치 정보를 인코딩한다.
     * @param width region width / 영역 너비
     * @param height region height / 영역 높이
     * @param x page column / 쪽 열 위치
     * @param y page row / 쪽 행 위치
     * @param op composition field / 합성 필드
     * @return encoded region header bytes / 인코딩한 영역 머리부 바이트
     * @throws IOException if writing fails / 기록 실패 시
     */
    static byte[] regionInformation(int width, int height, long x, long y, int op) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(width);
        out.writeInt(height);
        out.writeInt((int) x);
        out.writeInt((int) y);
        out.writeByte(op);
        return bytes.toByteArray();
    }

    /** Builds a stripe segment's single encoded row number. / 줄무늬 세그먼트의 행 번호 하나를 부호화한다.
     * @param row inclusive last row / 포함하는 마지막 행
     * @return bounded end stripe data / 범위가 있는 줄무늬 종료 데이터
     * @throws IOException if writing or reading fails / 기록 또는 읽기 실패 시
     */
    private static Cursor stripe(int row) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(row);
        return payload(50, bytes.toByteArray());
    }

    /** Uses the embedded segment parser to obtain one synthetic data range. / 내장 세그먼트 해석기로 합성 데이터 구간 하나를 얻는다.
     * @param type segment type / 세그먼트 유형
     * @param data segment contents / 세그먼트 본문
     * @return bounded payload / 범위가 있는 본문
     * @throws IOException if framing cannot be generated or read / 프레이밍을 쓰거나 읽지 못할 때
     */
    static Cursor payload(int type, byte[] data) throws IOException {
        byte[] slice = PdfJbig2SegmentTest.segment(2, type, 1, data, 1);
        byte[] info = PdfJbig2SegmentTest.segment(1, 48, 1, new byte[0], 1);
        return PdfJbig2Segment.read(PdfJpxPacketRoutingTest.join(info, slice), null)[1].data();
    }

    /** Checks page information rejection. / 쪽 정보 거부를 확인한다.
     * @param sourceWidth declared width / 선언한 너비
     * @param sourceHeight declared height / 선언한 높이
     * @param flags page flags / 쪽 플래그
     * @param stripe stripe flags / 줄무늬 플래그
     * @param diagnostic expected message part / 기대 메시지 조각
     * @throws IOException on an unexpected fixture failure / 예상 밖 시험 자료 오류 시
     */
    private static void rejectPage(int sourceWidth, int sourceHeight, int flags, int stripe, String diagnostic) throws IOException {
        try {
            page(8, 5, sourceWidth, sourceHeight, flags, stripe);
            Check.fail("Accepted invalid JBIG2 page information");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "page information diagnostic");
        }
    }

    /** Checks rejection of a region placement. / 영역 배치 거부를 확인한다.
     * @param page target page / 대상 쪽
     * @param region source placement / 원본 배치
     * @param area source bitmap / 원본 비트맵
     * @param diagnostic expected message part / 기대 메시지 조각
     * @throws IOException on an unexpected fixture failure / 예상 밖 시험 자료 오류 시
     */
    private static void rejectRegion(PdfJbig2Page page, Region region, PdfJbig2Bitmap area, String diagnostic) throws IOException {
        try {
            page.paint(region, area, false);
            Check.fail("Accepted an invalid JBIG2 placement");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "placement diagnostic");
        }
    }

    /** Checks rejection of an encoded end stripe. / 부호화한 줄무늬 종료 거부를 확인한다.
     * @param page target page / 대상 쪽
     * @param row stripe end row / 줄무늬 끝 행
     * @param diagnostic expected message part / 기대 메시지 조각
     * @throws IOException on an unexpected fixture failure / 예상 밖 시험 자료 오류 시
     */
    private static void rejectStripe(PdfJbig2Page page, int row, String diagnostic) throws IOException {
        try {
            page.endStripe(stripe(row));
            Check.fail("Accepted an invalid end of stripe");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "stripe diagnostic");
        }
    }
}
