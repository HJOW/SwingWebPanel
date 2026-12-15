package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import java.util.Random;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies the lossless JPEG XR encoder and its guarded DC-only input range.
 * 무손실 JPEG XR 인코더와 DC 전용 입력 범위를 검증한다. */
public final class JpegXrEncoderTest {
    /** Creates the regression suite. / 회귀 시험 모음을 만든다. */
    public JpegXrEncoderTest() {
    }

    /** Checks opaque, separate-alpha and partial macroblocks across prediction intervals.
     * 불투명 영상과 별도 알파 영상의 예측 구간 및 일부만 차는 매크로블록을 확인한다.
     * @throws Exception for encoding or decoding failure / 인코딩 또는 복호화에 실패하면 발생 */
    public void testLosslessDcOnlyRoundTrip() throws Exception {
        int width = 273;
        int height = 35;
        for (int i = 0; i < 2; i++) {
            boolean alpha = i != 0;
            int[] pixels = new int[width * height];
            // 매크로블록 경계마다 색과 알파를 바꾸되 블록 안은 일정하게 둔다.
            for (int y = 0; y < height; y++) {
                int tileRow = y / 16;
                // 두 색차 채널이 모두 바뀌도록 여러 배율을 사용한다.
                for (int x = 0; x < width; x++) {
                    int tileColumn = x / 16;
                    int value = tileRow * 97 + tileColumn * 173;
                    int opacity = alpha ? value * 3 & 255 : 255;
                    pixels[y * width + x] = opacity << 24 | (value * 5 & 255) << 16 | (value * 7 & 255) << 8 | (value * 11 & 255);
                }
            }
            byte[] encoded = JpegXrEncoder.encode(width, height, pixels);
            JpegXrContainer container = JpegXrContainer.parse(encoded, DecodeLimits.DEFAULT);
            Check.isTrue(alpha == (container.alpha != null), "separate alpha presence matches the pixels");
            JpegXrCodestream stream = new JpegXrCodestream(encoded, container.image, DecodeLimits.DEFAULT);
            Check.equal(1, stream.primary.bands, "only the DC band is present");
            DecodedImage image = new JpegXrDecoder().decode(encoded, DecodeLimits.DEFAULT);
            Check.equal(width, image.getWidth(), "partially filled columns remain cropped");
            Check.equal(height, image.getHeight(), "partially filled rows remain cropped");
            Check.isTrue(Arrays.equals(pixels, image.getFrames().get(0).getArgb()), "output preserves original color and alpha");
        }
    }

    /** Checks the forward and inverse lifts on signed and rounded samples at both coding levels.
     * 두 부호화 단계의 부호·반올림 표본에서 순방향과 역방향 리프팅을 검증한다. */
    public void testReversibleIntegerTransform() {
        Random random = new Random(630503);
        long[] samples = new long[16];
        long[] scratch = new long[16];
        long[] transformed = new long[16];
        long[] dc = new long[16];
        long[] originalDc = new long[16];
        // 64개 매크로블록에서 첫 단계의 다양한 부호와 둘째 단계의 DC 묶음을 검증한다.
        for (int block = 0; block < 64; block++) {
            // 매크로블록마다 4×4 화소 블록 16개를 순방향과 역방향으로 변환한다.
            for (int i = 0; i < 16; i++) {
                // 채널 역색변환의 부호 있는 표본과 다르게 정렬된 정수를 포함한다.
                for (int j = 0; j < samples.length; j++) {
                    samples[j] = random.nextInt(1025) - 512;
                }
                System.arraycopy(samples, 0, transformed, 0, samples.length);
                JpegXrTransform.forward4x4(transformed, scratch);
                dc[i] = transformed[0];
                JpegXrTransform.inverse4x4(transformed, scratch);
                Check.isTrue(Arrays.equals(samples, transformed), "exact first-stage inverse for block " + block + "," + i);
            }
            System.arraycopy(dc, 0, originalDc, 0, dc.length);
            JpegXrTransform.forward4x4(dc, scratch);
            JpegXrTransform.inverse4x4(dc, scratch);
            Check.isTrue(Arrays.equals(originalDc, dc), "exact second-stage inverse for block " + block);
        }
    }

    /** Checks adaptive scans, run-level tails and the signed refinement of small magnitudes.
     * 적응 탐색, 런·수준의 끝 계수 및 작은 계수의 부호 있는 보정을 검증한다.
     * @throws Exception when the encoded bits cannot be read / 부호화 비트를 읽을 수 없으면 발생 */
    public void testRunLevelAndRefinementWriting() throws Exception {
        Random random = new Random(6305032);
        JpegXrRunLevel writer = new JpegXrRunLevel();
        JpegXrRunLevel reader = new JpegXrRunLevel();
        JpegXrAdaptiveScan encodeScan = new JpegXrAdaptiveScan(false);
        JpegXrAdaptiveScan decodeScan = new JpegXrAdaptiveScan(false);
        int[] coefficients = new int[16];
        int[] coded = new int[16];
        int[] received = new int[16];
        int[] decoded = new int[16];
        // 폭, 부호, 희소도를 바꿔 두 문맥에서 일반·이스케이프 수준과 끝 위치를 기록한다.
        for (int i = 0; i < 1500; i++) {
            int width = i % 12;
            int group = (i >>> 3) & 1;
            // 각 합성 블록의 보정만 쓰는 값과 접두 코드를 쓰는 값을 섞는다.
            for (int j = 1; j < coefficients.length; j++) {
                int magnitude = random.nextInt((1 << width) + 1);
                if (random.nextInt(1 + (i % 20)) == 0) {
                    magnitude += random.nextInt(50000);
                }
                coefficients[j] = random.nextBoolean() ? magnitude : -magnitude;
            }
            int count = encodeScan.collect(coefficients, 0, width, coded);
            JpegXrBitWriter out = new JpegXrBitWriter();
            if (count != 0) {
                writer.writeBlock(out, group, 1, coded);
            }
            JpegXrCoefficientModel.writeRefinement(out, coefficients, 0, width);
            byte[] encoded = out.toByteArray();
            JpegXrBits input = new JpegXrBits(encoded, new JpegXrContainer.Stream(0, encoded.length));
            Arrays.fill(decoded, 0);
            if (count != 0) {
                Check.equal(count, reader.readBlock(input, group, 1, received), "nonzero prefix count " + i);
                decodeScan.apply(received, decoded, 0);
            }
            JpegXrCoefficientModel.refine(input, decoded, 0, width, 0);
            Check.isTrue(Arrays.equals(coefficients, decoded), "signed block and adaptive scan round trip " + i);
            if (i % 16 == 0) {
                writer.adapt();
                reader.adapt();
                encodeScan.resetTotals();
                decodeScan.resetTotals();
            }
        }
    }

    /** Checks the fallback signal for nonuniform input. / 균일하지 않은 입력의 대체 인코딩 신호를 확인한다.
     * @throws Exception for encoding failure / 인코딩에 실패하면 발생 */
    public void testNonuniformMacroblockNeedsOtherBands() throws Exception {
        Check.isNull(JpegXrEncoder.encode(2, 1, new int[] { 0xFF020405, 0xFF030405 }), "nonuniform block requires other frequency bands");
    }

    /** Checks both MIME names and all three canvas encoding entry points in a Swing page.
     * Swing 페이지에서 두 MIME 이름과 세 캔버스 인코딩 진입점을 확인한다.
     * @throws Exception on loading or verification failure / 로드 또는 검증 실패 시 발생 */
    public void testCanvasJpegXrExports() throws Exception {
        SwingWebPanel panel = FrameTestSupport.newPanel(160, 160);
        TestHttpServer server = new TestHttpServer();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><canvas id=c width=16 height=16></canvas>"
                    + "<script>var c=document.getElementById('c'),ctx=c.getContext('2d');ctx.fillStyle='#194a78';ctx.fillRect(0,0,16,16);"
                    + "var url=c.toDataURL('image/vnd.ms-photo');"
                    + "c.toBlob(async function(blob){var ob=new OffscreenCanvas(16,16),oc=ob.getContext('2d');"
                    + "oc.drawImage(await createImageBitmap(blob),0,0);var saved=await ob.convertToBlob({type:'image/vnd.ms-photo'});"
                    + "var bitmap=await createImageBitmap(saved);oc.drawImage(bitmap,0,0);"
                    + "sessionStorage.setItem('jpegXrSaved',[url.split(';')[0],blob.type,saved.type,Array.from(oc.getImageData(0,0,1,1).data)]"
                    + ".join('|'));},'image/jxr');</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "jpegXrSaved", "data:image/vnd.ms-photo|image/jxr|image/vnd.ms-photo|25,74,120,255");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
