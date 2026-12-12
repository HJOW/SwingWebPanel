package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the shared JPEG 2000 and JBIG2 arithmetic decoder. / JPEG 2000 및 JBIG2 공통 산술 디코더를 검사한다. */
public final class PdfMqDecoderTest {
    /** ITU-T T.88 Annex H.2 arithmetic coder vector including its termination marker. / 종료 마커가 포함된 ITU-T T.88 부속서 H.2 산술 부호기 시험 벡터. */
    private static final String ENCODED = "84C73BFCE1A1430402200000410DBB86F4317FFF88FF37471ADB6ADFFFAC";
    /** Packed expected decisions from Annex H.2. / 부속서 H.2의 바이트 단위 기대 결정값. */
    private static final String DECISIONS = "00020051000000C00352872AAAAAAAAA82C02000FCD79EF6BF7FED904F46A3BF";

    /** Creates the MQ arithmetic decoder tests. / MQ 산술 디코더 시험을 만든다. */
    public PdfMqDecoderTest() {
    }

    /** Compares all 256 decisions and verifies the decoder stops consuming bytes at the marker. / 결정 256개를 모두 비교하고 종료 마커에서 바이트 소비를 멈추는지 확인한다.
     * @throws PdfException if a valid segment cannot be opened / 유효한 세그먼트를 열 수 없을 때
     */
    public void testItuArithmeticVector() throws PdfException {
        byte[] vector = hex(ENCODED);
        byte[] data = new byte[vector.length + 13];
        System.arraycopy(vector, 0, data, 5, vector.length);
        PdfMqDecoder decoder = new PdfMqDecoder(data, 5, vector.length + 4);
        byte[] states = { 9, 0, 92 };
        verifyDecisions(decoder, states);
        Check.equal(9, states[0], "preceding context stays independent");
        Check.equal(92, states[2], "following uniform context stays independent");
        Check.equal(5 + vector.length - 2, decoder.markerOffset(), "FF AC terminates the arithmetic segment");
        Check.equal(decoder.markerOffset(), decoder.position(), "terminating bytes and following data are not consumed");
        Check.isTrue(decoder.paddingBytes() > 0, "implicit one bits are used at the marker");
    }

    /** Checks the same decisions from a codeword region that excludes its marker. / 종료 마커를 포함하지 않는 부호어 구간에서도 같은 결정값이 나오는지 확인한다.
     * @throws PdfException if opening a valid segment fails / 유효한 세그먼트를 열지 못했을 때
     */
    public void testLengthBoundedSegmentAndInvalidLengths() throws PdfException {
        byte[] data = hex(ENCODED);
        PdfMqDecoder decoder = new PdfMqDecoder(data, 0, data.length - 2);
        verifyDecisions(decoder, new byte[2]);
        Check.equal(-1, decoder.markerOffset(), "no marker is read beyond the declared boundary");
        Check.equal(data.length - 2, decoder.position(), "input ends before the marker");
        Check.isTrue(decoder.paddingBytes() > 0, "ones are supplied when a bounded segment runs out");
        reject(data, -1, 0);
        reject(data, 0, -1);
        reject(data, data.length, 1);
        reject(data, 1, Integer.MAX_VALUE);
    }

    /** Compares each decoded bit against the standard's packed sample. / 각 디코딩 비트를 표준의 바이트 단위 표본과 비교한다.
     * @param decoder initialized decoder using the H.2 segment / H.2 세그먼트로 초기화된 디코더
     * @param states context storage with context one initialized to zero / 첫 번째 색인이 0으로 초기화된 문맥 저장소
     */
    private static void verifyDecisions(PdfMqDecoder decoder, byte[] states) {
        byte[] expected = hex(DECISIONS);
        // 표본의 각 바이트에서 상위 비트부터 산술 결정과 비교한다.
        for (int i = 0; i < expected.length * 8; i++) {
            int bit = expected[i >>> 3] >>> (7 - (i & 7)) & 1;
            Check.equal(bit, decoder.decode(states, 1), "T.88 arithmetic decision " + (i + 1));
        }
    }

    /** Converts the standard's hexadecimal representation to bytes. / 표준의 16진수 표현을 바이트로 변환한다.
     * @param text even-length hexadecimal representation / 길이가 짝수인 16진수 문자열
     * @return decoded bytes / 변환한 바이트
     */
    private static byte[] hex(String text) {
        byte[] bytes = new byte[text.length() / 2];
        // 두 16진수 숫자씩 읽어서 한 바이트를 만든다.
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(text.substring(2 * i, 2 * i + 2), 16);
        }
        return bytes;
    }

    /** Checks rejection of an invalid byte range. / 잘못된 바이트 구간을 거부하는지 확인한다.
     * @param data backing array / 배경 배열
     * @param offset candidate starting offset / 시험할 시작 위치
     * @param length candidate length / 시험할 길이
     */
    private static void reject(byte[] data, int offset, int length) {
        try {
            new PdfMqDecoder(data, offset, length);
            Check.fail("Accepted out-of-bounds MQ input");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "MQ arithmetic segment bounds", "MQ rejection diagnostic");
        }
    }
}
