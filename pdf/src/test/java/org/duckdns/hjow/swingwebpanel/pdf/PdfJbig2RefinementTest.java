package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises refinement contexts, signed placement and implicit predicted pixels. / 개선 문맥, 부호 있는 배치와 암시 예측 화소를 시험한다. */
public final class PdfJbig2RefinementTest {
    /** Independent MQ payloads for the two templates with signed reference offsets. / 부호 있는 참조 변위를 쓴 두 템플릿의 독립 MQ 본문. */
    private static final String[] CODES = { "c4639b551ce7a9889e7fffac", "f4c55b12cde283b1b8f8ffac" };
    /** Expected PDF samples from separately generated predicted and explicit pixels. / 별도로 생성한 예측 및 명시 화소의 기대 PDF 샘플. */
    private static final String[] EXPECTED = { "ffffccff2d2781ff00ff82ff2667c7ff07ff", "982fc81f2d27a01fd4af969f2667ffffffff" };

    /** Creates refinement template test cases. / 개선 템플릿 시험 사례를 만든다. */
    public PdfJbig2RefinementTest() {
    }

    /** Checks both reference layouts and their prediction cases against independent arithmetic data. / 두 참조 배치와 예측 사례를 독립 산술 데이터와 대조한다.
     * @throws IOException when the test bitmap cannot be encoded or decoded / 시험 비트맵을 인코딩하거나 디코딩하지 못할 때
     */
    public void testRefinementTemplatesWithPredictionAndOffsets() throws IOException {
        PdfJbig2Bitmap reference = new PdfJbig2Bitmap(10, 8, false);
        // 경계에 닿는 비트와 내부가 균일한 블록을 모두 참조에 추가한다.
        for (int y = 0; y < reference.height; y++) {
            // 이 참조 비트는 산술 부호와 별도로 만든다.
            for (int x = 0; x < reference.width; x++) {
                int black = (x >= 2 && x <= 8 && y >= 1 && y <= 6) || (x == 0 && y % 2 == 0) ? 1 : 0;
                reference.set(x, y, black);
            }
        }
        // 첫 템플릿은 적응 위치를 이동하고 두 템플릿은 서로 다른 참조 위치를 사용한다.
        for (int template = 0; template < CODES.length; template++) {
            String offsets = template == 0 ? "fd000201" : "";
            Cursor input = PdfJbig2PageTest.payload(39, PdfJpxTileSamplesTest.hex(offsets + CODES[template]));
            PdfJbig2Refinement refinement = PdfJbig2Refinement.read(input, template, true);
            PdfMqDecoder mq = PdfJbig2Arithmetic.open(input);
            int dx = template == 0 ? -2 : 2;
            int dy = template == 0 ? 1 : -2;
            PdfJbig2Bitmap rendered = refinement.decode(mq, refinement.newContexts(), reference, 13, 9, dx, dy);
            PdfJbig2Arithmetic.finish(input, mq);
            byte[] first = rendered.pdfSamples();
            byte[] expected = PdfJpxTileSamplesTest.hex(EXPECTED[template]);
            Check.equal(expected.length, first.length, "nine two-byte refined rows");
            // 암시 예측 비트와 명시 산술 비트를 어느 쪽도 빠뜨리지 않고 대조한다.
            for (int i = 0; i < first.length; i++) {
                Check.equal(expected[i], first[i], "refinement template " + template + " sample byte " + i);
            }
        }
    }

    /** Rejects adaptive locations in the future output and incorrect probabilities. / 아직 디코딩하지 않은 출력의 적응 위치와 잘못된 확률 문맥을 거부한다.
     * @throws IOException on unexpected source read failure / 예상 밖 원본 읽기 실패 시
     */
    public void testRefinementTemplateAndContextErrors() throws IOException {
        try {
            new PdfJbig2Refinement(0, new int[] { 1, 0, 0, 1 }, true, 0);
            Check.fail("Accepted a future adaptive output position");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "adaptive output pixel", "invalid refinement adaptation diagnostic");
        }
        try {
            Cursor input = PdfJbig2PageTest.payload(39, PdfJpxTileSamplesTest.hex("ffac"));
            PdfMqDecoder mq = PdfJbig2Arithmetic.open(input);
            PdfJbig2Bitmap reference = new PdfJbig2Bitmap(1, 1, true);
            new PdfJbig2Refinement(1, new int[0], false, 0).decode(mq, new byte[8192], reference, 1, 1, 0, 0);
            Check.fail("Accepted another template's refinement contexts");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "refinement context size", "probability context diagnostic");
        }
    }
}
