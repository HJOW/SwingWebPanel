package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG XR run-level symbols and adaptation at the end of a macroblock group.
 * 매크로블록 묶음이 끝날 때까지 JPEG XR 런과 수준 기호의 해석 및 적응을 검증한다. */
public final class JpegXrRunLevelTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrRunLevelTest() {
    }

    /** Verifies ordinary, penultimate and last-position prefixes and independent magnitude signs.
     * 일반·끝에서 두 번째·마지막 위치의 접두 코드와 독립적인 계수 부호를 검증한다.
     * @throws Exception on unexpected read failure / 예상하지 않은 읽기 오류 시 발생 */
    public void testContinuationAndTailPositions() throws Exception {
        int[] values = new int[16];
        JpegXrRunLevel reader = new JpegXrRunLevel();
        JpegXrBits control = bits("0011 1 01 0001 0 10 01 1");
        Check.equal(3, reader.readBlock(control, 0, 1, values), "nonzero count");
        Check.equal(0, values[2], "run skips two positions");
        Check.equal(-1, values[3], "first signed unit coefficient");
        Check.equal(3, values[4], "subsequent explicit magnitude");
        Check.equal(-1, values[5], "last magnitude of one");
        Check.equal(17, (int) control.bitPosition(), "only the coded symbols are consumed");
        Check.equal(3, reader.readBlock(bits("010 0 10 0 0 1"), 0, 13, values), "late continuation");
        Check.equal(0, values[5], "old coefficients were cleared");
        Check.equal(1, values[13], "first coefficient at a late position");
        Check.equal(1, values[14], "penultimate prefix");
        Check.equal(-1, values[15], "one-bit terminal prefix");
        Check.equal(2, reader.readBlock(bits("010 0 1 1 11 1"), 1, 14, values), "large last coefficient");
        Check.equal(-5, values[15], "last magnitude uses its own sign and refinement");
    }

    /** Checks run lengths of four and fourteen as well as invalid continuations. / 런 길이 4·14와 잘못된 계속 표시를 검증한다.
     * @throws Exception on unexpected read failure / 예상하지 않은 읽기 오류 시 발생 */
    public void testRunLengthsAndBounds() throws Exception {
        int[] values = new int[16];
        JpegXrRunLevel reader = new JpegXrRunLevel();
        Check.equal(1, reader.readBlock(bits("0010 0 000"), 0, 11, values), "short unary run");
        Check.equal(1, values[15], "short run ends at the edge");
        Check.equal(1, reader.readBlock(bits("0010 0 0001 111"), 0, 1, values), "longer run with refinement");
        Check.equal(1, values[15], "long run ends at the edge");
        reject("0010 0 0001 1", 10);
        reject("010 0", 15);
        reject("00001000", 1);
    }

    /** Checks that first-symbol table changes are local to one component group and can reverse.
     * 첫 기호 표가 한 성분 그룹에서만 바뀌고 이전 표로도 돌아오는지 확인한다.
     * @throws Exception on unexpected read failure / 예상하지 않은 읽기 오류 시 발생 */
    public void testIndependentAdaptiveTableChanges() throws Exception {
        int[] values = new int[16];
        JpegXrRunLevel reader = new JpegXrRunLevel();
        // 초기 표에서 전환 통계가 기준을 넘을 때까지 첫 기호 1을 반복한다.
        for (int i = 0; i < 5; i++) {
            Check.equal(1, reader.readBlock(bits("00010 0"), 0, 1, values), "initial luma table");
        }
        reader.adapt();
        Check.equal(1, reader.readBlock(bits("001 1"), 0, 1, values), "luma table moved forward");
        Check.equal(-1, values[1], "new luma code");
        Check.equal(1, reader.readBlock(bits("00010 0"), 1, 1, values), "chroma still uses the initial table");
        // 바뀐 표에서 감소 쪽의 가중치를 모아 초기 표로 돌아오게 한다.
        for (int i = 0; i < 11; i++) {
            Check.equal(2, reader.readBlock(bits("00001 0 1 01 0"), 0, 1, values), "luma code driving the reverse transition");
        }
        reader.adapt();
        Check.equal(1, reader.readBlock(bits("00010 0"), 0, 1, values), "luma returned to the initial table");
    }

    /** Checks that a damaged block produces a classified media error. / 손상된 블록에 분류된 미디어 오류가 발생하는지 확인한다.
     * @param code damaged bit sequence / 손상된 비트열
     * @param start first eligible position / 첫 후보 위치
     * @throws Exception on unexpected setup failure / 예상하지 않은 초기화 실패 시 발생 */
    private static void reject(String code, int start) throws Exception {
        try {
            new JpegXrRunLevel().readBlock(bits(code), 0, start, new int[16]);
            Check.fail("invalid run-level stream was accepted");
        } catch (MediaException damaged) {
            Check.equal(MediaException.Kind.CORRUPT, damaged.getKind(), "rejection status");
        }
    }

    /** Packs the written code strings in most-significant-bit order. / 읽기 쉽게 적은 코드를 상위 비트부터 묶는다.
     * @param code binary code with optional spaces / 공백을 넣을 수 있는 이진 코드
     * @return bounded bit reader / 범위가 정해진 비트 읽기 객체
     * @throws MediaException on invalid range / 잘못된 범위이면 발생 */
    private static JpegXrBits bits(String code) throws MediaException {
        String compact = code.replace(" ", "");
        byte[] data = new byte[(compact.length() + 7) / 8];
        // 표시한 순서대로 각 1을 해당 바이트의 비트에 기록한다.
        for (int i = 0; i < compact.length(); i++) {
            if (compact.charAt(i) == '1') {
                data[i >>> 3] |= 1 << (7 - (i & 7));
            }
        }
        return new JpegXrBits(data, new JpegXrContainer.Stream(0, data.length));
    }
}
