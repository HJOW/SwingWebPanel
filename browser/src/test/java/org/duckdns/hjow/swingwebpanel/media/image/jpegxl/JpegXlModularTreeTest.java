package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks the Modular tree's breadth-first decisions and signed sample reconstruction.
 * <p>
 * Modular 트리의 너비 우선 결정과 부호 있는 표본 복원을 검증한다.
 */
public final class JpegXlModularTreeTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlModularTreeTest() {
    }

    /** Checks branch direction, leaf contexts, predictors and residual multipliers. / 분기 방향, 잎 문맥 및 예측 방식과 잔차 배율을 검증한다. */
    public void testBranchContexts() throws MediaException {
        JpegXlBits bits = bits("f2c72627b85200");
        JpegXlModularTree tree = JpegXlModularTree.read(bits, 3);
        Check.equal(2, tree.contexts, "leaf count");
        JpegXlModularTree.Node first = tree.select(new int[] {1});
        Check.equal(0, first.destination, "greater than the split");
        Check.equal(1, first.predictor, "left predictor");
        Check.equal(4, first.multiplier, "reconstructed multiplier");
        Check.equal(10, first.sample(20, 3), "negative residual scaled and added");
        JpegXlModularTree.Node second = tree.select(new int[] {0});
        Check.equal(1, second.destination, "at most the split");
        Check.equal(2, second.predictor, "top predictor");
        Check.equal(24, second.sample(20, 6), "positive residual and offset");
        Check.equal(Long.valueOf(52), Long.valueOf(bits.position()), "next bit");
    }

    /** Reads an independent tree and its associated residual table boundary. / 독립 인코딩한 트리와 함께 쓰는 잔차 표의 경계를 확인한다. */
    public void testIndependentGlobalTree() throws MediaException {
        JpegXlBits bits = bits("ff0a0840100908000100a4004b12c582852496d09d2425002954eedb05c200");
        bits.skip(98);
        JpegXlModularTree tree = JpegXlModularTree.read(bits, 1024);
        Check.equal(1, tree.contexts, "single-leaf global tree");
        Check.equal(Long.valueOf(134), Long.valueOf(bits.position()), "end of global tree");
        JpegXlEntropy.readTables(bits, tree.contexts);
        Check.equal(Long.valueOf(222), Long.valueOf(bits.position()), "end of shared residual tables");
    }

    /** Rejects unreachable paths and a tree exceeding its section budget. / 도달할 수 없는 경로와 절 한도를 넘는 트리를 거부한다. */
    public void testUnreachableSplitAndLimits() throws MediaException {
        reject("f2c726270200000000", 7);
        reject("f2c72627b85200", 2);
    }

    /** Verifies a corrupt tree error for the given stream and size limit. / 해당 스트림과 크기 한도의 손상 오류를 확인한다. */
    private static void reject(String hex, int maximum) throws MediaException {
        try {
            JpegXlModularTree.read(bits(hex), maximum);
            throw new AssertionError("accepted invalid Modular tree");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "invalid tree");
        }
    }

    /** Converts hex bytes to a JPEG XL bit reader. / 16진 바이트를 JPEG XL 비트 판독기로 바꾼다. */
    private static JpegXlBits bits(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        // 16진수 두 자리를 한 바이트로 바꾼다.
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(2 * index, 2 * index + 2), 16);
        }
        return new JpegXlBits(bytes);
    }
}
