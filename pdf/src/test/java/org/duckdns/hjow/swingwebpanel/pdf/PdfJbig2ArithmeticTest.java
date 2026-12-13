package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Arithmetic.IdentifierContext;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Arithmetic.IntegerContext;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests Annex A integer contexts against an independent Annex E MQ encoder. / 독립 부속서 E MQ 인코더 결과로 부속서 A 정수 문맥을 시험한다. */
public final class PdfJbig2ArithmeticTest {
    /** Compressed vector alternating two signed field contexts and one ten-bit IAID context. / 부호 있는 필드 문맥 두 개와 10비트 IAID 문맥 하나를 교차한 압축 벡터. */
    private static final String CODE = "407f02faf13d9e9d0d1a61361d63f58bdfaec858d0932089780e9269cd73e429d5c7d97b37510a1e549"
            + "f2f6c9c58267b612c6e582867c2d177c811602e9be050f2db1c3fffac";
    /** Signed integer decisions, including negative zero represented as OOB. / 음의 0인 OOB를 포함한 부호 있는 정수 결정. */
    private static final long[] VALUES = {
        12, -1, PdfJbig2.OOB, 0, 3, -3, 4, -4, 19, -19, 20, -20, 83, -83, 84, -84, 339, -339,
        340, -340, 4435, -4435, 4436, -4436, 4294971731L, -4294971731L, 4294967296L, -4294967296L,
        51301, -57052, 0, PdfJbig2.OOB, -1
    };
    /** Ten-bit identifiers independently encoded between successive signed fields. / 이어지는 부호 정수 필드 사이에 독립 부호화한 10비트 식별자. */
    private static final int[] IDS = { 2, 1023, 0, 513, 2, 2, 255, 511, 256, 1022, 512, 1, 1000, 3, 0, 777, 9 };

    /** Creates the JBIG2 arithmetic integer tests. / JBIG2 산술 정수 시험을 만든다. */
    public PdfJbig2ArithmeticTest() {
    }

    /** Checks every magnitude transition and verifies that interleaved fields retain independent contexts. / 모든 크기 전환을 검사하고 교차한 필드가 서로 독립 문맥을 유지하는지 확인한다.
     * @throws IOException on fixture or integer decode failure / 시험 자료나 정수 디코딩 실패 시
     */
    public void testInterleavedIntegerAndIdentifierContexts() throws IOException {
        Cursor input = PdfJbig2PageTest.payload(39, PdfJpxTileSamplesTest.hex(CODE));
        PdfMqDecoder mq = PdfJbig2Arithmetic.open(input);
        IntegerContext first = new IntegerContext();
        IntegerContext second = new IntegerContext();
        IdentifierContext identifiers = new IdentifierContext(10, 0);
        // 세 문맥 그룹의 확률을 교차해 읽고 독립 인코더에 넣은 값과 대조한다.
        for (int i = 0; i < VALUES.length; i++) {
            IntegerContext field = i % 3 == 0 ? second : first;
            Check.equal(VALUES[i], field.decode(mq), "signed arithmetic integer " + i);
            if (i % 2 == 0) {
                Check.equal(IDS[i / 2], identifiers.decode(mq), "ten-bit identifier " + (i / 2));
            }
        }
        PdfJbig2Arithmetic.finish(input, mq);
        Check.equal(0, input.remaining(), "the bounded arithmetic member is consumed");
    }

    /** Keeps zero-bit identifiers implicit and diagnoses unbounded identifier contexts. / 0비트 식별자를 암시 값으로 두고 과도한 식별자 문맥을 진단한다.
     * @throws IOException on fixture or integer decode failure / 시험 자료나 정수 디코딩 실패 시
     */
    public void testZeroWidthAndExcessiveIdentifierContexts() throws IOException {
        Cursor input = PdfJbig2PageTest.payload(39, PdfJpxTileSamplesTest.hex(CODE));
        PdfMqDecoder mq = PdfJbig2Arithmetic.open(input);
        Check.equal(0, new IdentifierContext(0, 0).decode(mq), "one possible symbol uses an implicit ID");
        Check.equal(12, new IntegerContext().decode(mq), "implicit ID consumes no arithmetic decisions");
        try {
            new IdentifierContext(21, 0);
            Check.fail("Accepted an excessive symbol ID width");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, error.getKind(), "identifier context budget");
        }
    }
}
