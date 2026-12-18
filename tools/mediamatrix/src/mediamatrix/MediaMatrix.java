package mediamatrix;

import java.awt.Graphics;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import javax.swing.SwingUtilities;
import javax.xml.bind.DatatypeConverter;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoders;

/** Checks a single released-JAR combination under Swing. / 실제 배포 JAR 조합 하나를 Swing에서 검사한다. */
public final class MediaMatrix {
    /** Three-by-two lossless fixture also used in ImageLoadIntegrationTest. / ImageLoadIntegrationTest와 같은 3×2 무손실 예제. */
    private static final String JXL = "/woIQBAJCAABAKQASxLFgoUkltCdJCUAKVTu2wXCAGhImd40wsx3cT1AbogmnuXrvzL1EAM=";

    /** Utility class. / 유틸리티 클래스다. */
    private MediaMatrix() {
    }

    /** Runs the checks for the passed installed-module flags. / 지정된 설치 모듈 플래그에 해당하는 검사를 실행한다.
     * @param args image, audio, video and optional WebAssembly presence flags / 이미지·오디오·비디오 및 선택적 WebAssembly 유무 플래그
     * @throws Exception on a failed check / 검사 실패 시 */
    public static void main(String[] args) throws Exception {
        if (args.length != 3 && args.length != 4) {
            throw new IllegalArgumentException("Usage: MediaMatrix <image 0|1> <audio 0|1> <video 0|1> [wasm 0|1]");
        }
        String wasm = args.length == 4 ? args[3] : "0";
        images("1".equals(args[0]));
        AudioChecks.run("1".equals(args[1]));
        VideoChecks.run("1".equals(args[2]), "1".equals(args[1]));
        webAssembly("1".equals(wasm));
        System.out.println("OK image=" + args[0] + " audio=" + args[1] + " video=" + args[2] + " wasm=" + wasm + " "
                + System.getProperty("java.version"));
    }

    /** Runs a module in a document and a Worker, or verifies that neither sees WebAssembly. / 문서와 Worker에서 모듈을 실행하거나 둘 다 WebAssembly가 없는지 확인한다.
     * @param installed WebAssembly JAR is present / WebAssembly JAR가 있으면 true
     * @throws Exception on a failed check / 검사 실패 시 */
    private static void webAssembly(boolean installed) throws Exception {
        // 값 42 를 돌려주는 answer 함수 하나를 내보내는 모듈이다.
        String run = "function run(){if(typeof WebAssembly!=='object'){return Promise.resolve(typeof WebAssembly);}"
                + "return WebAssembly.instantiate(new Uint8Array([0,97,115,109,1,0,0,0,1,5,1,96,0,1,127,3,2,1,0,"
                + "7,10,1,6,97,110,115,119,101,114,0,0,10,6,1,4,0,65,42,11])).then(function(r){"
                + "return r.instance.exports.answer();});}";
        String worker = run + "run().then(function(v){postMessage(v);},function(e){postMessage(String(e));});";
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent("<!doctype html><script>" + run
                    + "var u=URL.createObjectURL(new Blob(['" + worker.replace("\\", "\\\\").replace("'", "\\'")
                    + "'],{type:'text/javascript'}));var w=new Worker(u);w.onmessage=function(e){run().then(function(v){"
                    + "document.title='wasm:'+v+':'+e.data;w.terminate();URL.revokeObjectURL(u);});};</script>", "text/html");
            title(panel, installed ? "wasm:42:42" : "wasm:undefined:undefined");
        } finally {
            panel.dispose();
        }
    }

    /** Verifies baseline and optional images through public browser paths. / 공개 브라우저 경로에서 기본·선택 이미지 기능을 확인한다.
     * @param installed image JAR is present / 이미지 JAR가 있으면 true
     * @throws Exception on a failed check / 검사 실패 시 */
    private static void images(boolean installed) throws Exception {
        String[] optional = { "image/apng", "image/avif", "image/svg+xml", "image/webp", "image/jxr", "image/jxl", "image/x-icon" };
        for (String mime : optional) { // 등록부와 요청 헤더가 모듈의 유무를 같이 반영해야 한다.
            check(ImageDecoders.isSupportedMime(mime) == installed, "image MIME " + mime);
            String canonical = "image/jxr".equals(mime) ? "image/vnd.ms-photo" : mime;
            check(ImageDecoders.getAcceptHeader().contains(canonical) == installed, "image Accept " + canonical);
        }
        byte[] apng = apng();
        byte[] jxl = DatatypeConverter.parseBase64Binary(JXL);
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg' width='1' height='1'><rect width='1' height='1' fill='red'/></svg>".getBytes("UTF-8");
        DecodedImage png = ImageDecoders.decode(apng, "image/png", DecodeLimits.DEFAULT);
        check(png.getFrames().get(0).getArgb()[0] == 0xff00ff00, "PNG default pixel");
        check(png.isAnimated() == installed, "APNG animation");
        DecodedImage decodedJxl = optionalImage(jxl, "image/jxl", installed);
        DecodedImage decodedSvg = optionalImage(svg, "image/svg+xml", installed);
        byte[] avif = fixture("browser/src/test/resources/media/avif/avif/pil_420.avif");
        byte[] webp = fixture("browser/src/test/resources/org/duckdns/hjow/swingwebpanel/testdata/webp/libwebp/lossy_photo_1x1.webp");
        DecodedImage decodedAvif = optionalImage(avif, "image/avif", installed);
        DecodedImage decodedWebp = optionalImage(webp, "image/webp", installed);
        if (installed) {
            check(decodedJxl.getFrames().get(0).getArgb()[0] == 0xffff1021, "JPEG XL pixel");
            check(decodedSvg.getFrames().get(0).getArgb()[0] == 0xffff0000, "external SVG pixel");
            check(decodedAvif.getWidth() == 64 && decodedAvif.getHeight() == 48, "AVIF dimensions");
            check(decodedWebp.getWidth() == 1 && decodedWebp.getHeight() == 1, "WebP dimensions");
        }
        try {
            ImageDecoders.decode(new byte[] { (byte) 255, 10 }, "image/jxl", DecodeLimits.DEFAULT);
            throw new AssertionError("short JPEG XL accepted");
        } catch (MediaException e) {
            check(installed || e.getKind() == MediaException.Kind.UNSUPPORTED_FORMAT, "short image failure without module");
        }
        final SwingWebPanel panel = new SwingWebPanel();
        try {
            String pngUrl = dataUrl("image/png", apng);
            String jxlUrl = dataUrl("image/jxl", jxl);
            panel.setContent("<!doctype html><style>body{margin:0}#p{position:absolute;left:10px;top:10px}"
                    + "#b{position:absolute;left:10px;top:30px;width:3px;height:2px;background-image:url(" + jxlUrl + ")}"
                    + "canvas{display:none}</style><picture><source type='image/jxl' srcset='" + jxlUrl
                    + "'><img id=p src='" + pngUrl + "'></picture><div id=b></div>"
                    + "<svg width=20 height=10 style='position:absolute;left:30px;top:10px'><rect id=r width=20 height=10 fill=blue></rect></svg>"
                    + "<img id=missing src='data:image/jxl;base64,/wo=' alt='Missing source'><canvas id=c width=3 height=2></canvas>"
                    + "<script>function load(i){return new Promise(function(done){if(i.complete){done();return;}"
                    + "i.onload=i.onerror=done;});}"
                    + "window.onload=async function(){var i=document.getElementById('p'),m=document.getElementById('missing');"
                    + "await load(i);await load(m);var c=document.getElementById('c'),ctx=c.getContext('2d');ctx.drawImage(i,0,0);"
                    + "var pixel=ctx.getImageData(0,0,1,1).data,bitmap=0;"
                    + "try{bitmap=(await createImageBitmap(await (await fetch('" + jxlUrl + "')).blob())).width;}catch(e){}"
                    + "document.title=[i.naturalWidth,pixel[0],pixel[1],bitmap,c.toDataURL('image/webp').split(';')[0],"
                    + "document.getElementById('r').getBBox().width,m.naturalWidth,m.alt].join(':');};</script>", "text/html");
            String expected = installed ? "3:255:16:3:data:image/webp:20:0:Missing source" : "1:0:255:0:data:image/png:20:0:Missing source";
            title(panel, expected);
            final BufferedImage screen = new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB);
            SwingUtilities.invokeAndWait(new Runnable() {
                public void run() {
                    panel.setSize(screen.getWidth(), screen.getHeight());
                    Graphics graphics = screen.getGraphics();
                    try {
                        panel.paint(graphics);
                    } finally {
                        graphics.dispose();
                    }
                }
            });
            check(screen.getRGB(30, 10) == 0xff0000ff, "inline SVG paint");
            check((screen.getRGB(11, 30) == 0xff0edc3b) == installed, "CSS optional background paint");
            panel.setPage(jxlUrl);
            page(panel, jxlUrl);
            check(jxlUrl.equals(panel.getPage()) && panel.getContent().contains("<img"), "direct image document");
        } finally {
            panel.dispose();
        }
    }

    /** Returns a decoded image or verifies a typed unsupported result. / 복호 이미지를 반환하거나 유형이 지정된 미지원 결과를 확인한다.
     * @param data encoded image / 인코딩 이미지
     * @param mime expected MIME type / 예상 MIME 형식
     * @param installed expected decoder availability / 예상 복호기 가용 여부
     * @return decoded image or null if the module is absent / 복호 이미지 또는 모듈이 없으면 null
     * @throws MediaException when an enabled decoder fails / 활성 복호기가 실패하면 */
    private static DecodedImage optionalImage(byte[] data, String mime, boolean installed) throws MediaException {
        try {
            DecodedImage image = ImageDecoders.decode(data, mime, DecodeLimits.DEFAULT);
            check(installed, "optional image available without module " + mime);
            return image;
        } catch (MediaException e) {
            if (installed || e.getKind() != MediaException.Kind.UNSUPPORTED_FORMAT) {
                throw e;
            }
            return null;
        }
    }

    /** Creates a self-contained data URL. / 자체 포함 데이터 URL을 만든다.
     * @param mime media type / 미디어 형식
     * @param bytes encoded data / 인코딩 데이터
     * @return base64 data URL / base64 데이터 URL */
    static String dataUrl(String mime, byte[] bytes) {
        return "data:" + mime + ";base64," + DatatypeConverter.printBase64Binary(bytes);
    }

    /** Reads an existing repository fixture. / 저장소의 기존 시험 자료를 읽는다.
     * @param path path relative to repository root / 저장소 루트 기준 상대 경로
     * @return fixture bytes / 시험 자료 바이트
     * @throws IOException if the fixture cannot be read / 시험 자료를 읽지 못하면 */
    static byte[] fixture(String path) throws IOException {
        FileInputStream in = new FileInputStream(new File(path));
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) { // 기존 시험 자료를 끝까지 읽는다.
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    /** Waits for a script-produced document title. / 스크립트가 지정한 문서 제목을 기다린다.
     * @param panel live Swing panel / 실행 중인 Swing 패널
     * @param expected expected title / 예상 제목
     * @throws InterruptedException when the test is interrupted / 검사가 인터럽트되면 */
    static void title(SwingWebPanel panel, String expected) throws InterruptedException {
        long end = System.currentTimeMillis() + 15000;
        while (!expected.equals(panel.getTitle()) && System.currentTimeMillis() < end) { // 문서 작업과 JS 콜백 처리를 기다린다.
            Thread.sleep(20);
        }
        check(expected.equals(panel.getTitle()), "browser script expected " + expected + ", saw " + panel.getTitle());
    }

    /** Waits for a standalone resource document to commit. / 독립 리소스 문서가 확정되기를 기다린다.
     * @param panel live Swing panel / 실행 중인 Swing 패널
     * @param url expected address / 예상 주소
     * @throws InterruptedException when the test is interrupted / 검사가 인터럽트되면 */
    static void page(SwingWebPanel panel, String url) throws InterruptedException {
        long end = System.currentTimeMillis() + 15000;
        while (!url.equals(panel.getPage()) && System.currentTimeMillis() < end) { // 주 리소스 탐색이 확정되기를 기다린다.
            Thread.sleep(20);
        }
        check(url.equals(panel.getPage()), "resource navigation: " + panel.getPage());
    }

    /** Builds a one-pixel two-frame animation with a green PNG default. / 녹색 기본 PNG 화소가 있는 두 프레임 APNG를 만든다.
     * @return fixture bytes / 시험 자료 바이트
     * @throws Exception on a chunk-writing error / 청크 기록 오류 시 */
    private static byte[] apng() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeLong(0x89504e470d0a1a0aL);
        chunk(out, "IHDR", new byte[] { 0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0 });
        chunk(out, "acTL", new byte[] { 0, 0, 0, 2, 0, 0, 0, 0 });
        byte[] control = { 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 10, 0, 100, 0, 0 };
        chunk(out, "fcTL", control);
        chunk(out, "IDAT", scanline(false));
        control[3] = 1;
        chunk(out, "fcTL", control);
        chunk(out, "fdAT", scanline(true));
        chunk(out, "IEND", new byte[0]);
        return bytes.toByteArray();
    }

    /** Writes the green default or the red second scanline. / 녹색 기본 행 또는 붉은 두 번째 행을 기록한다.
     * @param second prepend the second frame sequence number / 두 번째 프레임 순서 번호 포함 여부
     * @return compressed payload / 압축 페이로드
     * @throws Exception on a write error / 쓰기 오류 시 */
    private static byte[] scanline(boolean second) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (second) {
            bytes.write(new byte[] { 0, 0, 0, 2 });
        }
        DeflaterOutputStream compressed = new DeflaterOutputStream(bytes);
        compressed.write(second ? new byte[] { 0, -1, 0, 0, -1 } : new byte[] { 0, 0, -1, 0, -1 });
        compressed.close();
        return bytes.toByteArray();
    }

    /** Writes a complete PNG chunk. / 완전한 PNG 청크를 기록한다.
     * @param out destination / 출력 대상
     * @param type chunk name / 청크 이름
     * @param payload chunk bytes / 청크 바이트
     * @throws Exception on a write error / 쓰기 오류 시 */
    private static void chunk(DataOutputStream out, String type, byte[] payload) throws Exception {
        byte[] name = type.getBytes("US-ASCII");
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(payload);
        out.writeInt(payload.length);
        out.write(name);
        out.write(payload);
        out.writeInt((int) crc.getValue());
    }

    /** Fails the current product check if needed. / 제품 검사 결과가 예상과 다르면 실패 처리한다.
     * @param condition expected result / 예상 결과
     * @param label check description / 검사 설명 */
    static void check(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
    }
}
