package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import java.util.Random;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies the spatial lossless JPEG XR encoder and its canvas integration.
 * 공간 순서 무손실 JPEG XR 인코더와 캔버스 연결을 검증한다. */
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
        // 불투명 파일과 별도 알파가 필요한 파일을 같은 크기에서 확인한다.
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

    /** Checks lossless color and alpha with varying samples in every subblock.
     * 모든 하위 블록에서 값이 바뀌는 무손실 색과 알파를 확인한다.
     * @throws Exception for encoding failure / 인코딩에 실패하면 발생 */
    public void testLosslessFullBandRoundTrip() throws Exception {
        int width = 277;
        int height = 35;
        Random random = new Random(6151);
        int[] pixels = new int[width * height];
        // 각 축의 좁은 띠와 무작위 영역을 함께 넣어 고역 예측 방향을 다양하게 만든다.
        for (int y = 0; y < height; y++) {
            // 행마다 내부 매크로블록과 잘린 오른쪽 가장자리의 화소를 채운다.
            for (int x = 0; x < width; x++) {
                pixels[y * width + x] = x < 32 ? (x * 13) * 0x01010101 : y < 16 && x < 64 ? (y * 5) * 0x01010101 : random.nextInt();
            }
        }
        byte[] encoded = JpegXrEncoder.encode(width, height, pixels);
        JpegXrContainer container = JpegXrContainer.parse(encoded, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(encoded, container.image, DecodeLimits.DEFAULT);
        Check.equal(4, stream.primary.bands, "all color bands are present");
        Check.equal(4, new JpegXrCodestream(encoded, container.alpha, DecodeLimits.DEFAULT).primary.bands, "all alpha bands are present");
        DecodedImage image = new JpegXrDecoder().decode(encoded, DecodeLimits.DEFAULT);
        Check.equal(width, image.getWidth(), "partially filled columns remain cropped");
        Check.equal(height, image.getHeight(), "partially filled rows remain cropped");
        int[] decoded = image.getFrames().get(0).getArgb();
        // 색과 알파가 달라지면 실패한 좌표를 기준 색과 함께 표시한다.
        for (int i = 0; i < pixels.length; i++) {
            Check.equal(pixels[i], decoded[i], "lossless full-band pixel " + i);
        }
    }

    /** Checks requested quantization, default quality and unchanged original opacity.
     * 요청한 양자화, 기본 품질 및 원래대로 유지되는 알파를 확인한다.
     * @throws Exception if the file cannot be encoded or decoded / 파일을 인코딩 또는 복호할 수 없으면 발생 */
    public void testQualityAffectsColorWithLosslessAlpha() throws Exception {
        int[] pixels = new int[41 * 35];
        Random random = new Random(20261215);
        // 모든 색과 알파의 8비트 영역을 활용하는 비균일 시험 영상이다.
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = random.nextInt();
        }
        byte[] lossless = JpegXrEncoder.encode(41, 35, pixels, 1);
        byte[] low = JpegXrEncoder.encode(41, 35, pixels, 0.25);
        Check.isTrue(low.length < lossless.length, "color quantization makes the sample file smaller");
        Check.isTrue(Arrays.equals(lossless, JpegXrEncoder.encode(41, 35, pixels)), "the default preserves lossless quality");
        Check.isTrue(Arrays.equals(lossless, JpegXrEncoder.encode(41, 35, pixels, 1.25)), "out-of-range quality uses the default");
        JpegXrContainer container = JpegXrContainer.parse(low, DecodeLimits.DEFAULT);
        Check.equal(95, new JpegXrCodestream(low, container.image, DecodeLimits.DEFAULT).primary.dc[0], "the color header carries the requested QP");
        Check.equal(0, new JpegXrCodestream(low, container.alpha, DecodeLimits.DEFAULT).primary.dc[0], "opacity stays lossless");
        int[] decoded = new JpegXrDecoder().decode(low, DecodeLimits.DEFAULT).getFrames().get(0).getArgb();
        Check.isTrue(!Arrays.equals(pixels, decoded), "lossy output changes colors");
        // 색 양자화가 별도 평면의 알파에 영향을 주지 않는다.
        for (int i = 0; i < pixels.length; i++) {
            Check.equal(pixels[i] >>> 24, decoded[i] >>> 24, "opacity at pixel " + i);
        }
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
                    + "ctx.fillStyle='#987654';ctx.fillRect(5,5,4,4);"
                    + "var url=c.toDataURL('image/vnd.ms-photo');"
                    + "c.toBlob(async function(blob){var ob=new OffscreenCanvas(16,16),oc=ob.getContext('2d');"
                    + "oc.drawImage(await createImageBitmap(blob),0,0);var saved=await ob.convertToBlob({type:'image/vnd.ms-photo'});"
                    + "var bitmap=await createImageBitmap(saved);oc.drawImage(bitmap,0,0);"
                    + "sessionStorage.setItem('jpegXrSaved',[url.split(';')[0],blob.type,saved.type,Array.from(oc.getImageData(6,6,1,1).data)]"
                    + ".join('|'));},'image/jxr');</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "jpegXrSaved", "data:image/vnd.ms-photo|image/jxr|image/vnd.ms-photo|152,118,84,255");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
