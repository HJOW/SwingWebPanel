package org.duckdns.hjow.swingwebpanel.media.codec.vp8;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks that VP8 arithmetic decoders respect each partition's bounds. / VP8 산술 복호기가 각 파티션의 경계를 지키는지 확인한다. */
public final class Vp8BoolDecoderTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp8BoolDecoderTest() {
    }

    /** Reads each supported partition layout and checks its independent bit input. / 지원하는 파티션 배치의 독립 입력을 검사한다.
     * @throws MediaException if a valid partition table is rejected / 유효한 파티션 표를 거부하면 발생 */
    public void testIndependentCoefficientPartitions() throws MediaException {
        // 표 앞과 프레임 뒤에 다른 데이터가 있어도 파티션에서 읽지 않아야 한다.
        for (int count = 1; count <= 8; count *= 2) {
            int start = 2;
            int tableSize = (count - 1) * 3;
            int first = start + tableSize;
            int end = first + count;
            byte[] bytes = new byte[end + 5];
            // 길이 1인 파티션마다 시작 비트를 교대로 설정한다.
            for (int i = 0; i < count; i++) {
                if (i < count - 1) {
                    bytes[start + i * 3] = 1;
                }
                bytes[first + i] = i % 2 == 0 ? 0 : (byte) 255;
            }
            Vp8BoolDecoder[] partitions = Vp8BoolDecoder.openTokenPartitions(bytes, start, end, count);
            Check.equal(count, partitions.length, "partition count");
            for (int i = 0; i < count; i++) {
                Check.equal(i % 2, partitions[i].getFlag(), "first bit from its own byte");
                // 버퍼 뒤를 계속 읽으면 다른 파티션 대신 0을 공급하며 초과 상태를 기록한다.
                for (int bit = 0; bit < 48; bit++) {
                    partitions[i].getFlag();
                }
                Check.isTrue(partitions[i].isOverrun(), "reading beyond a one-byte partition is detected");
            }
        }
    }

    /** Rejects a truncated table and lengths crossing the encoded frame boundary. / 잘린 표와 프레임 끝을 넘는 길이를 거부한다. */
    public void testRejectsPartitionsOutsideTheFrame() {
        byte[] bytes = new byte[] { 0, 1, 0, 0, (byte) 255, (byte) 255 };
        rejected(bytes, 1, 3);
        rejected(bytes, 1, 4);
        bytes[1] = 0;
        bytes[2] = 1;
        rejected(bytes, 1, 6);
    }

    /** Checks that coefficient contexts use independent defaults. / 계수 확률 문맥의 기본값이 서로 독립적인지 확인한다. */
    public void testDefaultCoefficientContextsAreIndependent() {
        int[] first = Vp8CoeffTables.newProbabilities();
        int[] second = Vp8CoeffTables.newProbabilities();
        first[0] = 1;
        Check.equal(1056, second.length, "all coefficient probability entries");
        Check.equal(128, second[0], "another context retains the original default");
        Check.equal(128, Vp8CoeffTables.newProbabilities()[0], "constant table is still unchanged");
        Vp8CoeffTables.readUpdates(new Vp8BoolDecoder(new byte[32], 0, 32), second);
        Check.equal(128, second[0], "an empty update leaves the prior probability intact");
    }

    /** Confirms that the specified frame range cannot contain two partitions. / 주어진 프레임 범위에서 파티션 두 개를 만들 수 없음을 확인한다.
     * @param bytes containing array / 데이터를 담은 배열
     * @param start byte after first partition / 첫 파티션 뒤 바이트
     * @param end exclusive frame endpoint / 프레임 끝 다음 위치 */
    private static void rejected(byte[] bytes, int start, int end) {
        try {
            Vp8BoolDecoder.openTokenPartitions(bytes, start, end, 2);
            throw new AssertionError("invalid VP8 partition bounds were accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "truncated or overflowing partition");
        }
    }
}
