package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Verifies the connection between prefix symbols, context maps, hybrid integers and matches.
 * <p>
 * 접두 기호와 문맥 지도, 혼합 정수, 일치 복사의 연결을 검증한다.
 */
public final class JpegXlEntropyTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlEntropyTest() {
    }

    /** Tests mixed high and low token bits and the full unsigned range. / 토큰 상위·하위 비트와 부호 없는 정수의 전체 범위를 검증한다. */
    public void testHybridValues() throws MediaException {
        verify("924a1b5b", new int[] {0}, new long[] {45}, 1, 0, 31);
        verify("c20201feffffff01", new int[] {0}, new long[] {0xffffffffL}, 1, 0, 57);
    }

    /** Tests entropy-coded context maps and the reverse move-to-front transform. / 엔트로피 문맥 지도와 앞으로 이동 역변환을 시험한다. */
    public void testContextMap() throws MediaException {
        verify("f443e9ff63390e03", new int[] {0, 1, 2}, new long[] {3, 6, 3}, 3, 0, 58);
        try {
            JpegXlEntropy.read(bits("8a"), 2, 0);
            throw new AssertionError("accepted a gap between cluster numbers");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "cluster map gap");
        }
    }

    /** Tests overlapping copies and row distances in the sample history. / 겹치는 복사와 표본 기록의 행 거리를 검증한다. */
    public void testLz77() throws MediaException {
        verify("01e7ff075607e002", new int[] {0, 0, 0, 0}, new long[] {7, 7, 7, 7}, 1, 0, 58);
        JpegXlLz77 history = new JpegXlLz77(4);
        for (int sample = 1; sample <= 17; sample++) { // 처음 용량을 넘어 자란 기록에서 이전 행을 찾는다.
            history.save(sample);
        }
        history.start(3, 0);
        Check.equal(Long.valueOf(14), Long.valueOf(history.copy()), "first byte of earlier row");
        Check.equal(Long.valueOf(15), Long.valueOf(history.copy()), "second preceding byte");
        Check.equal(Long.valueOf(16), Long.valueOf(history.copy()), "third preceding byte");
        Check.isTrue(!history.hasCopy(), "the exact copy length was consumed");
    }

    /** Reads a specified sequence and checks its boundary. / 지정한 기호열을 읽고 경계를 확인한다. */
    private static void verify(String hex, int[] requested, long[] expected, int contexts, int width, long next)
            throws MediaException {
        JpegXlBits bits = bits(hex);
        JpegXlEntropy entropy = JpegXlEntropy.read(bits, contexts, width);
        for (int index = 0; index < requested.length; index++) { // 호출 문맥대로 기호를 꺼낸다.
            Check.equal(Long.valueOf(expected[index]), Long.valueOf(entropy.value(requested[index])), "hybrid integer");
        }
        entropy.finish();
        Check.equal(Long.valueOf(next), Long.valueOf(bits.position()), "following section boundary");
    }

    /** Converts fixture hex pairs into codestream bytes. / 검증 자료의 16진 두 자리씩을 코드스트림 바이트로 바꾼다. */
    private static JpegXlBits bits(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        // 16진수 두 자리를 한 바이트로 바꾼다.
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(2 * index, 2 * index + 2), 16);
        }
        return new JpegXlBits(bytes);
    }
}
