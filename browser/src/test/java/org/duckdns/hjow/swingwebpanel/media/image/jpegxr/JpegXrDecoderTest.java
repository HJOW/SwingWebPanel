package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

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

    /** Checks that images requiring the remaining filter or entropy paths get the normal unsupported format status.
     * 아직 구현하지 않은 필터나 엔트로피 경로가 필요한 영상에 미지원 형식 상태를 반환하는지 확인한다.
     * @throws Exception on reading failure / 읽기 실패 시 발생 */
    public void testFilteredDcImageRemainsUnsupported() throws Exception {
        try {
            new JpegXrDecoder().decode(JpegXrContainerTest.fixture("wic-gray-dc.wdp", 189), DecodeLimits.DEFAULT);
            Check.fail("a filtered stream must wait for overlap filtering");
        } catch (MediaException unsupported) {
            Check.equal(MediaException.Kind.UNSUPPORTED_FORMAT, unsupported.getKind(), "filtered JPEG XR status");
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
