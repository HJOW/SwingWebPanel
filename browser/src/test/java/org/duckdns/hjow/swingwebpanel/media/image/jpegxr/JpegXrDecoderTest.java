package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoders;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Checks DC-only grayscale output in the image registry and the real Swing browser.
 * 이미지 등록부와 실제 Swing 브라우저에서 회색 DC 전용 출력을 검증한다. */
public final class JpegXrDecoderTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrDecoderTest() {
    }

    /** Compares every output sample with the quadrant values decoded by WIC. / WIC가 복호한 사분면 값과 모든 출력 화소를 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testDcOnlyPixelsMatchWindows() throws Exception {
        DecodedImage image = new JpegXrDecoder().decode(fixture(), DecodeLimits.DEFAULT);
        Check.equal(32, image.getWidth(), "width matches WIC");
        Check.equal(32, image.getHeight(), "height matches WIC");
        int[] pixels = image.getFrames().get(0).getArgb();
        int[] expected = { 56, 102, 128, 209 };
        // 각 영상 화소를 그 위치의 독립 복호 기대 값과 비교한다.
        for (int y = 0; y < 32; y++) {
            // 사분면의 열에 따라 해당 회색값을 고른다.
            for (int x = 0; x < 32; x++) {
                int gray = expected[(y >>> 4) * 2 + (x >>> 4)];
                Check.equal(0xFF000000 | gray * 0x010101, pixels[y * 32 + x], "pixel " + x + "," + y);
            }
        }
    }

    /** Compares the filtered DC-only image with WIC output at every position.
     * 필터를 적용한 DC 전용 영상의 모든 위치를 WIC 출력과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testFilteredDcImageMatchesWindows() throws Exception {
        compareFilteredImage("wic-gray-dc", 189, 32, 32);
    }

    /** Compares a filtered image with right and bottom padding cropped. / 오른쪽과 아래쪽 여백을 자른 필터 영상의 화소를 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testFilteredDcImageWithPaddingMatchesWindows() throws Exception {
        compareFilteredImage("wic-gray-padded-dc", 192, 47, 29);
    }

    /** Checks the overlap at two tile boundaries and where they meet. / 타일 경계 두 개와 경계가 교차하는 위치의 겹침을 검증한다.
     * @throws Exception on reading or filtering failure / 읽기 또는 필터 실패 시 발생 */
    public void testHardTilesPreventCrossBoundaryFiltering() throws Exception {
        byte[] content = fixture();
        JpegXrContainer container = JpegXrContainer.parse(content, DecodeLimits.DEFAULT);
        JpegXrImageHeader geometry = new JpegXrCodestream(content, container.image, DecodeLimits.DEFAULT).image;
        geometry.tileColumns = new int[] { 0, 1, 2 };
        geometry.tileRows = new int[] { 0, 1, 2 };
        int[] soft = new int[32 * 32];
        // 오른쪽 아래 타일만 채우고 다른 세 타일의 경계로 값이 전파되는지 확인한다.
        for (int y = 16; y < 32; y++) {
            Arrays.fill(soft, y * 32 + 16, y * 32 + 32, 64);
        }
        int[] hard = soft.clone();
        geometry.hardTiles = false;
        JpegXrOverlap.apply(soft, geometry, 16);
        geometry.hardTiles = true;
        JpegXrOverlap.apply(hard, geometry, 16);
        int[] across = {15 * 32 + 15, 15 * 32 + 20, 20 * 32 + 15};
        // 두 경계와 교차 지점에서 하드 타일의 독립성이 유지되어야 한다.
        for (int index : across) {
            Check.equal(0, hard[index], "hard tile samples remain zero");
            Check.isTrue(soft[index] != 0, "soft filter reaches a neighbouring tile");
        }
    }

    /** Compares an independently filtered image with its expected visible pixels. / 독립 필터 영상과 기대 표시 화소를 비교한다.
     * @param name fixture name without extension / 확장자 없는 검증 자료 이름
     * @param length encoded file length / 부호화 파일 길이
     * @param width expected visible width / 기대 표시 폭
     * @param height expected visible height / 기대 표시 높이
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareFilteredImage(String name, int length, int width, int height) throws Exception {
        DecodedImage image = new JpegXrDecoder().decode(JpegXrContainerTest.fixture(name + ".wdp", length), DecodeLimits.DEFAULT);
        Check.equal(width, image.getWidth(), "filtered width matches WIC");
        Check.equal(height, image.getHeight(), "filtered height matches WIC");
        int[] pixels = image.getFrames().get(0).getArgb();
        byte[] expected = JpegXrContainerTest.fixture(name + ".raw", width * height);
        // 가장자리와 내부 매크로블록 경계를 포함해 모든 오버랩 결과를 비교한다.
        for (int i = 0; i < pixels.length; i++) {
            Check.equal(0xFF000000 | (expected[i] & 255) * 0x010101, pixels[i], "filtered pixel " + i);
        }
    }

    /** Checks unsupported status for the remaining two-level filtering mode.
     * 아직 구현하지 않은 두 단계 겹침 필터 모드에 미지원 상태를 반환하는지 확인한다.
     * @throws Exception on reading failure / 읽기 실패 시 발생 */
    public void testTwoLevelDcFilteringRemainsUnsupported() throws Exception {
        byte[] source = fixture();
        source[0x9F] = 0x46;
        try {
            new JpegXrDecoder().decode(source, DecodeLimits.DEFAULT);
            Check.fail("two-level filtering must wait for first-level reconstruction");
        } catch (MediaException unsupported) {
            Check.equal(MediaException.Kind.UNSUPPORTED_FORMAT, unsupported.getKind(), "two-level filtered JPEG XR status");
        }
    }

    /** Loads one JPEG XR image through HTML, CSS, Canvas 2D and createImageBitmap. / HTML, CSS, Canvas 2D 및 createImageBitmap에서 JPEG XR 영상 하나를 읽는다.
     * @throws Exception on loading or verification failure / 로드 또는 검증 실패 시 발생 */
    public void testDcOnlyImageInSwing() throws Exception {
        SwingWebPanel panel = FrameTestSupport.newPanel(160, 160);
        TestHttpServer server = new TestHttpServer();
        try {
            server.routeFixed("/test.jxr", new TestHttpServer.Response(200).bytes("image/jxr", fixture()));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style>body{margin:0}"
                    + "#back{position:absolute;top:40px;left:0;width:32px;height:32px;background-image:url(/test.jxr)}"
                    + "canvas{display:none}</style><img id=i src=/test.jxr><div id=back></div><canvas width=32 height=32 id=c></canvas>"
                    + "<script>window.onload=async function(){var ctx=document.getElementById('c').getContext('2d');"
                    + "ctx.drawImage(document.getElementById('i'),0,0);var a=ctx.getImageData(3,3,1,1).data[0];"
                    + "var bitmap=await createImageBitmap(await (await fetch('/test.jxr')).blob());ctx.drawImage(bitmap,0,0);"
                    + "sessionStorage.setItem('jpegXr',a+':'+ctx.getImageData(25,25,1,1).data[0]);};</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitPixel(panel, 8, 8, 0x383838, "HTML image uses the JPEG XR decoder");
            FrameTestSupport.awaitPixel(panel, 8, 48, 0x383838, "CSS background uses the same decoded image");
            FrameTestSupport.awaitStored(panel, "jpegXr", "56:209");
            Check.isTrue(ImageDecoders.find(fixture()) instanceof JpegXrDecoder, "the signature selects the decoder");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Returns the DC-only image with overlap filtering disabled. / 겹침 필터를 끈 DC 전용 검증 영상을 반환한다.
     * @return complete JPEG XR file / 전체 JPEG XR 파일
     * @throws Exception on fixture reading failure / 검증 자료 읽기 실패 시 발생 */
    private static byte[] fixture() throws Exception {
        return JpegXrContainerTest.fixture("wic-gray-dc-unfiltered.wdp", 189);
    }
}
