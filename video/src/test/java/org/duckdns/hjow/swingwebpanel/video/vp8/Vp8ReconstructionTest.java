package org.duckdns.hjow.swingwebpanel.video.vp8;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8CoeffTables;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8Decoder;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks shared reconstruction of predicted inter macroblocks. / 예측한 인터 매크로블록의 공용 복원을 검증한다. */
public final class Vp8ReconstructionTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp8ReconstructionTest() {
    }

    /** Keeps only the coded samples of partial right and bottom macroblocks. / 오른쪽·아래 부분 매크로블록에서 코딩된 표본만 남긴다.
     * @throws MediaException on an unexpected reconstruction failure / 예기치 않은 복원 실패 시 발생 */
    public void testSkipUsesPredictionAndCropsTheThreePlanes() throws MediaException {
        Vp8Decoder.Picture picture = picture(17, 17);
        Vp8BoolDecoder empty = new Vp8BoolDecoder(new byte[0], 0, 0);
        for (int block = 0; block < 4; block++) { // 매크로블록마다 세 평면의 예측값을 다르게 채운다.
            picture.putInter(empty, 0, true, 0, false, prediction(block + 1, block + 30, block + 60));
        }
        byte[] samples = picture.finish(false, false, 0).copyYuv420();
        int uStart = 17 * 17;
        int vStart = uStart + 9 * 9;
        Check.equal(vStart + 9 * 9, samples.length, "partial columns and rows are excluded from the packed result");
        Check.equal(1, samples[0] & 255, "upper-left luma");
        Check.equal(2, samples[16] & 255, "upper-right luma");
        Check.equal(3, samples[16 * 17] & 255, "bottom-left luma");
        Check.equal(4, samples[uStart - 1] & 255, "bottom-right luma");
        Check.equal(33, samples[vStart - 1] & 255, "bottom-right U");
        Check.equal(63, samples[samples.length - 1] & 255, "bottom-right V");
        Check.isTrue(!empty.isOverrun(), "skip flags do not advance coefficient partitions");
    }

    /** Checks filtering across the predicted macroblock boundary. / 예측한 두 매크로블록 사이의 필터링을 확인한다.
     * @throws MediaException on an unexpected reconstruction failure / 예기치 않은 복원 실패 시 발생 */
    public void testInterLoopFilterUsesTheReconstructedEdge() throws MediaException {
        Vp8Decoder.Picture picture = picture(32, 16);
        Vp8BoolDecoder empty = new Vp8BoolDecoder(new byte[0], 0, 0);
        picture.putInter(empty, 0, true, 28, false, prediction(100, 120, 120));
        picture.putInter(empty, 0, true, 28, false, prediction(105, 120, 120));
        byte[] samples = picture.finish(true, false, 0).copyYuv420();
        Check.isTrue((samples[15] & 255) > 100 && (samples[16] & 255) < 105, "the loop filter smooths the reconstructed boundary");
        Check.equal(100, samples[0] & 255, "pixels away from the boundary stay unchanged");
    }

    /** Starts reconstruction with default quantizers and coefficient probabilities. / 기본 양자화와 계수 확률로 복원을 시작한다.
     * @param width picture width / 화면 너비
     * @param height picture height / 화면 높이
     * @return reconstruction state / 복원 상태
     * @throws MediaException on invalid dimensions / 화면 크기가 잘못되면 발생 */
    private static Vp8Decoder.Picture picture(int width, int height) throws MediaException {
        return new Vp8Decoder.Picture(width, height, DecodeLimits.DEFAULT, new int[6], null, false, Vp8CoeffTables.newProbabilities());
    }

    /** Creates a solid packed YUV macroblock. / 평면별로 한 색으로 채운 YUV 매크로블록을 만든다.
     * @param y luma value / 휘도 값
     * @param u blue-difference value / 청색 색차 값
     * @param v red-difference value / 적색 색차 값
     * @return packed macroblock / YUV 순서로 담은 매크로블록 */
    private static byte[] prediction(int y, int u, int v) {
        byte[] bytes = new byte[384];
        Arrays.fill(bytes, 0, 256, (byte) y);
        Arrays.fill(bytes, 256, 320, (byte) u);
        Arrays.fill(bytes, 320, 384, (byte) v);
        return bytes;
    }
}
