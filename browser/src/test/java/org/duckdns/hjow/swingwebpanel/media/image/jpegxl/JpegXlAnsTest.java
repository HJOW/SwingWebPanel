package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Exercises the JPEG XL ANS wire format and inverse state transitions.
 * <p>
 * JPEG XL ANS 전송 형식과 역방향 상태 전이를 검증한다.
 */
public final class JpegXlAnsTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlAnsTest() {
    }

    /** Checks single-symbol invariance and a two-symbol alias distribution with a known final state. / 단일 기호의 상태 보존과 두 기호 별칭 분포의 종료 상태를 확인한다. */
    public void testSimpleDistributions() throws MediaException {
        JpegXlBits bits = bits("4d00800900");
        JpegXlAns table = JpegXlAns.read(bits, 5);
        JpegXlAns.State state = new JpegXlAns.State(bits);
        Check.equal(3, table.symbol(state, bits), "sole symbol");
        Check.equal(3, table.symbol(state, bits), "same symbol");
        state.finish();
        Check.equal(Long.valueOf(39), Long.valueOf(bits.position()), "no refill for sole symbol");
        bits = bits("0b000408600200");
        table = JpegXlAns.read(bits, 5);
        state = new JpegXlAns.State(bits);
        // 슬롯 256은 기호 0의 오프셋 128을, 다음 슬롯 128은 기호 1의 오프셋 0을 뜻한다.
        Check.equal(0, table.symbol(state, bits), "alias slot");
        Check.equal(Long.valueOf(0x260080), Long.valueOf(state.value), "inverse state");
        Check.equal(1, table.symbol(state, bits), "retained slot");
        state.finish();
    }

    /** Checks flat distributions, variable counts, implied populations and runs. / 균일 분포, 가변 빈도, 암시된 개수와 반복을 검증한다. */
    public void testFlatAndGeneralDistributions() throws MediaException {
        verify("0e40000808", 1, 89806080L, 39);
        verify("10d805000100280000", 0, (8188L << 16) | 5, 67);
        verify("98810d02000100480000", 0, (8182L << 16) | 9, 75);
    }

    /** Checks renormalization and rejects exhaustion, a duplicate symbol, and an invalid run. / 정규화와 입력 소진, 중복 기호, 잘못된 반복을 검증한다. */
    public void testRefillAndCorruption() throws MediaException {
        JpegXlBits bits = bits("0b0004001000c0b302");
        JpegXlAns table = JpegXlAns.read(bits, 5);
        JpegXlAns.State state = new JpegXlAns.State(bits);
        Check.equal(0, table.symbol(state, bits), "the first symbol reaches exactly 65536");
        Check.equal(Long.valueOf(65536), Long.valueOf(state.value), "state before refill");
        Check.equal(0, table.symbol(state, bits), "the next symbol refills");
        Check.equal(Long.valueOf(0x80005678L), Long.valueOf(state.value), "refilled state");
        try {
            state.finish();
            throw new AssertionError("accepted wrong ANS signature");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "invalid terminal state");
        }
        reject("0b000400100000");
        reject("1004");
        reject("03");
    }

    /** Checks an exact state transition and bit boundary. / 정확한 상태 변이와 비트 경계를 확인한다. */
    private static void verify(String hex, int symbol, long updated, long position) throws MediaException {
        JpegXlBits bits = bits(hex);
        JpegXlAns table = JpegXlAns.read(bits, 5);
        JpegXlAns.State state = new JpegXlAns.State(bits);
        Check.equal(symbol, table.symbol(state, bits), "decoded symbol");
        Check.equal(Long.valueOf(updated), Long.valueOf(state.value), "decoded state");
        Check.equal(Long.valueOf(position), Long.valueOf(bits.position()), "exactly consumed bits");
    }

    /** Checks corrupt histogram fields and truncated state refills. / 손상된 히스토그램과 잘린 상태 보충을 확인한다. */
    private static void reject(String hex) throws MediaException {
        JpegXlBits bits = bits(hex);
        try {
            JpegXlAns table = JpegXlAns.read(bits, 5);
            JpegXlAns.State state = new JpegXlAns.State(bits);
            table.symbol(state, bits);
            table.symbol(state, bits);
            throw new AssertionError("accepted invalid ANS stream " + hex);
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "ANS corruption kind");
        }
    }

    /** Turns an independently written hex fixture into a test stream. / 독립적으로 적은 16진 검증 자료를 시험 스트림으로 만든다. */
    private static JpegXlBits bits(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int index = 0; index < bytes.length; index++) { // 두 글자씩 바이트로 읽는다.
            bytes[index] = (byte) Integer.parseInt(hex.substring(2 * index, 2 * index + 2), 16);
        }
        return new JpegXlBits(bytes);
    }
}
