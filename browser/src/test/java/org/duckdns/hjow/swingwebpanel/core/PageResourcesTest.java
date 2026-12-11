package org.duckdns.hjow.swingwebpanel.core;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import org.duckdns.hjow.swingwebpanel.js.host.MediaRequestSource;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSourceException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.audio.testkit.AudioKit;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.render.ImageResource;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/**
 * Resource lifecycle tests: failed/damaged/blocked images are terminal, and cancelled pages publish no late callback.
 * <p>리소스 수명 시험: 실패·손상·차단 이미지는 최종 상태가 되며 취소한 페이지는 늦은 콜백을 게시하지 않는다.
 */
public class PageResourcesTest {
    /** Creates the suite. / 시험 스위트를 만든다. */
    public PageResourcesTest() {
    }

    /**
     * Verifies that an audio reader sees a prefix before the final byte and resumes through successful completion.
     * <p>오디오 판독기가 마지막 바이트보다 먼저 앞부분을 받고 성공한 본문을 이어서 읽는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testStreamingAudioFinishes() throws Exception {
        checkStreamingAudio(false, false);
    }

    /**
     * Verifies that an incomplete HTTP response unblocks a reader with an input error.
     * <p>잘린 HTTP 응답에서 판독기 대기가 입력 오류로 끝나는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testStreamingAudioReportsTruncation() throws Exception {
        checkStreamingAudio(true, false);
    }

    /**
     * Verifies that closing the page unblocks an outstanding live read without waiting for the server.
     * <p>페이지를 닫으면 서버를 기다리지 않고 수신 중인 판독기의 대기가 끝나는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testStreamingAudioCancelsBlockedRead() throws Exception {
        checkStreamingAudio(false, true);
    }

    /**
     * Sends a prefix large enough to spill to disk, holds back the last byte, and then ends or cancels the transfer.
     * <p>디스크에 기록할 만큼 앞부분을 보내고 마지막 바이트를 지연한 뒤 전송을 끝내거나 취소한다.
     * @param truncate whether to end the response without the last byte / 마지막 바이트 전에 응답을 끝낼지 여부
     * @param cancel whether to cancel while the server is still waiting / 서버가 기다리는 중 취소할지 여부
     * @throws Exception on failure / 실패 시
     */
    private static void checkStreamingAudio(final boolean truncate, final boolean cancel) throws Exception {
        final byte[] prefix = new byte[MediaSpool.MEMORY_LIMIT + 1];
        byte[] wav = AudioKit.wav(1, 1, 8000, 16, new byte[] { 7, 18, 29, 30 }, -1);
        System.arraycopy(wav, 0, prefix, 0, wav.length);
        prefix[prefix.length - 1] = 81;
        final CountDownLatch sendTail = new CountDownLatch(1);
        final AudioReceiver result = new AudioReceiver();
        TestHttpServer server = new TestHttpServer();
        ExecutorService workers = Executors.newFixedThreadPool(2);
        PageResources resources = null;
        try {
            server.routeFixed("/audio", new TestHttpServer.Response(200).header("Content-Type", "audio/wav")
                    .streamedBy(new TestHttpServer.Streamer() {
                        /** Sends the prefix and, on success, the last byte. / 앞부분과 성공한 경우 마지막 바이트를 보낸다. */
                        public void produce(TestHttpServer.Sink sink) throws Exception {
                            sink.write(prefix, 0, prefix.length);
                            if (sendTail.await(20, TimeUnit.SECONDS) && !truncate) {
                                sink.write(new byte[] { 42 }, 0, 1);
                            }
                        }
                    }, cancel ? -1 : prefix.length + 1));
            server.start();
            resources = newResources(server, workers);
            resources.requestMedia(server.url("/audio"), result);
            Check.isTrue(result.started.await(8, TimeUnit.SECONDS), "headers announce a live reader");
            Check.equal("audio/wav", result.mime, "header MIME type");
            Check.equal(cancel ? -1L : prefix.length + 1L, result.length, "declared length or unknown");
            final CountDownLatch readPrefix = new CountDownLatch(1);
            Future<Integer> last = workers.submit(new Callable<Integer>() {
                /** Reads past the first fragment and reports errors separately from EOF. / 첫 조각 뒤까지 읽고 오류를 EOF와 구분한다. */
                public Integer call() throws Exception {
                    DataInputStream stream = new DataInputStream(result.input);
                    PcmSource pcm = null;
                    // 길이가 있는 응답은 서버가 마지막 바이트를 보내기 전에도 첫 PCM을 읽을 수 있다.
                    if (!cancel) {
                        pcm = AudioDecoders.openProgressive(result.input, result.length, result.mime, null);
                        byte[] first = new byte[4];
                        Check.equal(4, pcm.read(first, 0, first.length), "PCM can be decoded while the response is still open");
                        Check.equal(7, first[0] & 0xff, "the decoder sees the original samples");
                    }
                    byte[] received = new byte[prefix.length];
                    stream.readFully(received);
                    Check.equal(81, received[received.length - 1] & 0xff, "disk-backed prefix read during transfer");
                    readPrefix.countDown();
                    // 길이를 아는 응답은 같은 위치의 무작위 접근이 도착을 기다리거나 입력 오류로 끝난다.
                    if (!cancel) {
                        ByteSource bytes = result.input.asByteSource(result.length);
                        try {
                            return Integer.valueOf(bytes.get(prefix.length));
                        } catch (ByteSourceException e) {
                            return Integer.valueOf(-2);
                        } finally {
                            pcm.close();
                        }
                    }
                    try {
                        return Integer.valueOf(stream.read());
                    } catch (IOException e) {
                        return Integer.valueOf(-2);
                    }
                }
            });
            Check.isTrue(readPrefix.await(8, TimeUnit.SECONDS), "prefix can be read while the server holds back the tail");
            Check.isTrue(result.finished.getCount() == 1 && !last.isDone(), "neither the fetch nor the final read has ended");
            if (cancel) {
                final PageResources page = resources;
                workers.execute(new Runnable() {
                    /** Cancels the page while the reader is waiting. / 판독기가 기다리는 동안 페이지를 취소한다. */
                    public void run() {
                        page.close();
                    }
                });
                Check.equal(-2, last.get(8, TimeUnit.SECONDS).intValue(), "cancel wakes the reader before server finishes");
                Check.equal(1L, result.finished.getCount(), "cancel suppresses the terminal result");
            } else {
                sendTail.countDown();
                Check.equal(truncate ? -2 : 42, last.get(8, TimeUnit.SECONDS).intValue(), "read receives an error or the final byte");
                Check.isTrue(result.finished.await(8, TimeUnit.SECONDS), "completion callback arrives");
                Check.equal(truncate, result.error != null, "the fetch also distinguishes truncation from success");
                if (!truncate) {
                    Check.equal((long) prefix.length + 1, result.data.length(), "final body owns the same complete spool");
                }
            }
        } finally {
            sendTail.countDown();
            if (result.input != null) {
                result.input.close();
            }
            if (resources != null) {
                resources.close();
            }
            if (result.data != null) {
                result.data.release();
            }
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
            server.stop();
        }
    }

    /** Records notifications from the fetch thread. / 가져오기 스레드에서 받은 통지를 보관한다. */
    private static final class AudioReceiver implements MediaRequestSource.StreamingAudioCallback {
        /** Signals receipt of the headers and reader. / 헤더와 판독기가 도착했음을 알린다. */
        final CountDownLatch started = new CountDownLatch(1);
        /** Signals receipt of the terminal result. / 최종 결과가 도착했음을 알린다. */
        final CountDownLatch finished = new CountDownLatch(1);
        /** Early body reader. / 수신 중 본문 판독기. */
        volatile MediaSpool.Reader input;
        /** Declared size or -1. / 선언한 크기 또는 -1. */
        long length;
        /** MIME type received with the reader. / 판독기와 함께 받은 MIME 타입. */
        String mime;
        /** Final owned resource. / 최종 소유 리소스. */
        volatile MediaData data;
        /** Fetch error, if any. / 가져오기 오류가 있으면 오류 메시지. */
        String error;

        /** Creates the receiver. / 받는 쪽을 만든다. */
        AudioReceiver() {
        }

        /** Stores the early reader and response information. / 수신 중 판독기와 응답 정보를 보관한다. */
        public void startedAudio(MediaSpool.Reader input, long expectedLength, String mimeType) {
            this.input = input;
            length = expectedLength;
            mime = mimeType;
            started.countDown();
        }

        /** This fixture observes the actual read. / 이 시험에서는 데이터를 실제로 읽어 진행을 확인한다. */
        public void progress(long received, long total) {
        }

        /** The page uses the owned audio result overload. / 페이지에서는 오디오 소유권을 넘기는 오버로드를 사용한다. */
        public void done(byte[] data, String mimeType, String error) {
            doneAudio(null, mimeType, error);
        }

        /** Stores the terminal result. / 최종 결과를 보관한다. */
        public void doneAudio(MediaData data, String mimeType, String error) {
            this.data = data;
            this.error = error;
            finished.countDown();
        }
    }

    /**
     * Waits for an image's terminal state without interpreting the resource bytes in the test.
     * <p>시험에서 리소스 바이트를 해석하지 않고 이미지의 최종 상태를 기다린다.
     * @param resources page resources / 페이지 리소스
     * @param url image URL / 이미지 URL
     * @return terminal state / 최종 상태
     * @throws Exception when interrupted / 인터럽트 시
     */
    private static ImageResource awaitImage(PageResources resources, String url) throws Exception {
        long deadline = System.currentTimeMillis() + 10000;
        ImageResource state = resources.getImage(url);
        // 완료 또는 실패 상태가 게시될 때까지 짧게 기다린다.
        while (state.getState() == ImageResource.State.PENDING && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
            state = resources.getImage(url);
        }
        Check.isTrue(state.getState() != ImageResource.State.PENDING, "terminal image state");
        return state;
    }

    /** Waits for a bitmap request from an object element. / object 요소의 비트맵 요청이 끝나기를 기다린다.
     * @param resources page resources / 페이지 리소스
     * @param url object URL / object 주소
     * @param declared type attribute or null / type 속성 또는 null
     * @param mustMatch whether the resource type must match / 리소스 타입이 일치해야 하는지 여부
     * @return terminal state / 최종 상태
     * @throws Exception when interrupted / 인터럽트 시 */
    private static ImageResource awaitObjectImage(PageResources resources, String url, String declared, boolean mustMatch) throws Exception {
        long deadline = System.currentTimeMillis() + 10000;
        ImageResource state = resources.getObjectImage(url, declared, mustMatch);
        // 빈 응답이나 차단도 대기 상태에 머물지 않아야 한다.
        while (state.getState() == ImageResource.State.PENDING && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
            state = resources.getObjectImage(url, declared, mustMatch);
        }
        Check.isTrue(state.getState() != ImageResource.State.PENDING, "terminal object image state");
        return state;
    }

    /** Encodes a test bitmap using Java ImageIO. / Java ImageIO로 시험 비트맵을 인코딩한다.
     * @return PNG body / PNG 본문
     * @throws IOException if the bitmap cannot be written / 비트맵을 쓸 수 없으면 */
    private static byte[] testPng() throws IOException {
        BufferedImage img = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, 0xabcdef);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Check.isTrue(ImageIO.write(img, "png", output), "PNG test writer available");
        return output.toByteArray();
    }

    /** Exercises response metadata, mandatory type matching, and missing or invalid resource cases.
     * <p>응답 메타데이터와 필수 타입 일치, 없거나 잘못된 리소스를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectImageResourceTypeAndCache() throws Exception {
        TestHttpServer server = new TestHttpServer();
        ExecutorService workers = Executors.newFixedThreadPool(2);
        PageResources resources = null;
        try {
            byte[] png = testPng();
            server.routeFixed("/png", new TestHttpServer.Response(200).bytes("image/png", png).header("Cache-Control", "no-store"));
            server.routeFixed("/binary", new TestHttpServer.Response(200).bytes("application/octet-stream", png));
            server.routeFixed("/plain", new TestHttpServer.Response(200).bytes("text/plain", png));
            TestHttpServer.Response missingType = new TestHttpServer.Response(200);
            missingType.body = png;
            server.routeFixed("/untagged", missingType);
            server.routeFixed("/html", new TestHttpServer.Response(200).bytes("text/html", png));
            server.routeFixed("/svg", new TestHttpServer.Response(200).text("image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg'/>"));
            server.routeFixed("/missing", new TestHttpServer.Response(404).bytes("image/png", png));
            server.start();
            resources = newResources(server, workers);
            String imageUrl = server.url("/png");
            ImageResource detected = awaitObjectImage(resources, imageUrl, null, false);
            Check.equal(ImageResource.State.LOADED, detected.getState(), "header selects PNG without a declaration");
            Check.equal(detected, resources.getObjectImage(imageUrl, null, false), "repeated layout reuses page result");
            Check.equal(1, server.count("/png"), "no-store response is not fetched again for the same live object configuration");
            Check.equal(ImageResource.State.LOADED, awaitObjectImage(resources, imageUrl, "IMAGE/PNG", true).getState(), "required match");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(resources, imageUrl, "image/gif", true).getState(), "required mismatch");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(resources, imageUrl, null, true).getState(), "missing required type");
            Check.equal(ImageResource.State.LOADED, awaitObjectImage(resources, imageUrl, "image/gif", false).getState(), "metadata takes priority");
            Check.equal(ImageResource.State.LOADED, awaitObjectImage(resources, server.url("/binary"), "image/png", false).getState(), "binary hint");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(resources, server.url("/binary"), null, false).getState(), "binary without type");
            Check.equal(ImageResource.State.LOADED, awaitObjectImage(resources, server.url("/plain"), "image/png", false).getState(), "plain bytes are binary");
            Check.equal(ImageResource.State.LOADED, awaitObjectImage(resources, server.url("/untagged"), null, false).getState(), "sniff for absent metadata");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(resources, server.url("/untagged"), "", false).getState(), "explicit invalid type");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(resources, server.url("/untagged"), "image/png", true).getState(), "required header absent");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(resources, server.url("/html"), "image/png", false).getState(), "HTML is not a bitmap");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(resources, server.url("/svg"), null, false).getState(), "SVG uses the XML document branch");
            Check.equal("image/svg+xml", resources.getObjectDocument(server.url("/svg"), null, false).source.getMimeType(), "SVG document MIME preserved");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(resources, server.url("/missing"), null, false).getState(), "HTTP error");
        } finally {
            if (resources != null) {
                resources.close();
            }
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
            server.stop();
        }
    }

    /** Verifies the document source selected by the same request as the object bitmap.
     * object 비트맵과 같은 요청으로 선택하는 문서 원문을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectDocumentSourceAndResponsePolicies() throws Exception {
        TestHttpServer server = new TestHttpServer();
        ExecutorService workers = Executors.newFixedThreadPool(2);
        PageResources resources = null;
        try {
            String html = "<!doctype html><title>café</title>";
            server.routeFixed("/entry", TestHttpServer.Response.redirect(302, "/path/child"));
            server.routeFixed("/path/child", new TestHttpServer.Response(200).bytes("text/html; charset=windows-1252", html.getBytes("windows-1252"))
                    .header("Cache-Control", "no-store").header("Content-Security-Policy", "img-src 'none'").header("Default-Style", "embedded"));
            server.routeFixed("/xhtml", new TestHttpServer.Response(200).text("application/xhtml+xml",
                    "<html xmlns='http://www.w3.org/1999/xhtml'/>"));
            server.routeFixed("/download", new TestHttpServer.Response(200).text("text/html", html)
                    .header("Content-Disposition", "attachment; filename=child.html"));
            server.routeFixed("/binary-html", new TestHttpServer.Response(200).text("application/octet-stream", html));
            server.routeFixed("/not-found", new TestHttpServer.Response(404).text("text/html", html));
            TestHttpServer.Response untyped = new TestHttpServer.Response(200);
            untyped.body = html.getBytes("UTF-8");
            server.routeFixed("/sniffed", untyped);
            server.start();
            resources = newResources(server, workers);
            String url = server.url("/entry");
            awaitObjectImage(resources, url, "image/png", false);
            PageResources.ObjectDocument loaded = resources.getObjectDocument(url, "image/png", false);
            Check.isTrue(loaded != null, "HTML metadata selects markup over the bitmap hint");
            Check.equal(html, loaded.source.getContent(), "response charset preserved");
            Check.equal(server.url("/path/child"), loaded.source.getUrl(), "final address");
            Check.equal(loaded.source.getUrl(), loaded.source.getBaseUrl(), "final document base");
            Check.equal("embedded", loaded.source.getHttpDefaultStyle(), "Default-Style applied");
            Check.isTrue(loaded.source.getContentSecurityPolicy() != null, "CSP preserved");
            Check.isTrue(resources.getObjectDocument(url, "image/png", false) == loaded, "same terminal source reused");
            Check.equal(1, server.count("/path/child"), "one no-store response serves both branches");
            awaitObjectImage(resources, server.url("/xhtml"), "application/xhtml+xml", true);
            Check.equal("application/xhtml+xml", resources.getObjectDocument(server.url("/xhtml"), "application/xhtml+xml", true)
                    .source.getMimeType(), "XHTML and required MIME match");
            awaitObjectImage(resources, server.url("/sniffed"), null, false);
            Check.equal("text/html", resources.getObjectDocument(server.url("/sniffed"), null, false).source.getMimeType(), "untyped markup");
            String[] failures = { "/download", "/binary-html", "/not-found", "/entry" };
            // 첨부, 바이너리, 오류 상태 및 필수 타입 불일치는 문서 원문을 게시하지 않는다.
            for (int i = 0; i < failures.length; i++) {
                String target = server.url(failures[i]);
                String type = i == 3 ? "image/png" : "text/html";
                awaitObjectImage(resources, target, type, i == 3);
                Check.equal(null, resources.getObjectDocument(target, type, i == 3), failures[i]);
            }
        } finally {
            if (resources != null) {
                resources.close();
            }
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
            server.stop();
        }
    }

    /** Exercises object-src independently of ordinary images, including a redirect to another origin.
     * <p>다른 오리진으로 보내는 리디렉션을 포함해 object-src와 일반 이미지의 정책이 독립적인지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectImageCspAndRedirect() throws Exception {
        TestHttpServer server = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        ExecutorService workers = Executors.newFixedThreadPool(2);
        PageResources objects = null;
        PageResources images = null;
        try {
            byte[] png = testPng();
            other.routeFixed("/png", new TestHttpServer.Response(200).bytes("image/png", png));
            other.start();
            server.routeFixed("/redirect", TestHttpServer.Response.redirect(302, other.url("/png")));
            server.routeFixed("/local", TestHttpServer.Response.redirect(302, "/png"));
            server.routeFixed("/png", new TestHttpServer.Response(200).bytes("image/png", png));
            server.start();
            String url = server.url("/png");
            objects = newResources(server, workers, "img-src 'none'; object-src 'self'");
            Check.equal(ImageResource.State.LOADED, awaitObjectImage(objects, server.url("/local"), null, false).getState(), "same-origin redirect");
            Check.equal(ImageResource.State.FAILED, awaitImage(objects, url).getState(), "object does not satisfy an ordinary image request");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(objects, server.url("/redirect"), null, false).getState(), "blocked redirect");
            Check.equal(1, server.count("/png"), "blocked image avoids network even after object loading");
            Check.equal(1, server.count("/redirect"), "allowed redirect source received the request");
            Check.equal(0, other.count("/png"), "blocked redirect target received no request");
            images = newResources(server, workers, "default-src 'none'; img-src 'self'");
            Check.equal(ImageResource.State.LOADED, awaitImage(images, url).getState(), "ordinary image allowed by img-src");
            Check.equal(ImageResource.State.FAILED, awaitObjectImage(images, url, null, false).getState(), "object falls back to default-src");
            Check.equal(2, server.count("/png"), "blocked object avoids network even after ordinary image loading");
        } finally {
            if (objects != null) {
                objects.close();
            }
            if (images != null) {
                images.close();
            }
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
            server.stop();
            other.stop();
        }
    }

    /**
     * Failed URLs, corrupt files and forbidden schemes finish once without retry loops or false success.
     * <p>실패 주소·손상 파일·금지 스키마가 재시도 반복이나 거짓 성공 없이 한 번에 끝난다.
     * @throws Exception on failure / 실패 시
     */
    public void testFailedDamagedAndBlockedImages() throws Exception {
        TestHttpServer server = new TestHttpServer();
        ExecutorService workers = Executors.newFixedThreadPool(2);
        PageResources resources = null;
        try {
            server.routeFixed("/missing", new TestHttpServer.Response(404).text("text/plain", "missing"));
            server.routeFixed("/broken", new TestHttpServer.Response(200).bytes("image/png", new byte[] {1, 2, 3}));
            server.start();
            resources = new PageResources(new ResourceFetcher(null, FetchLimits.DEFAULT, null), new CookieStore(),
                    PageSnapshot.loaded(server.url("/page"), "", "text/html", server.url("/page"), 200), new PageRequestContext(null),
                    workers, new PageResources.Listener() {
                        /** Accepts completion without touching a DOM. / DOM을 건드리지 않고 완료를 받는다.
                         * @param stylesheet stylesheet flag / 시트 표시 */
                        public void resourceChanged(boolean stylesheet) {
                        }
                    });
            Check.equal(ImageResource.State.FAILED, awaitImage(resources, server.url("/missing")).getState(), "HTTP failure");
            Check.equal(ImageResource.State.FAILED, awaitImage(resources, server.url("/broken")).getState(), "damaged image");
            Check.equal(ImageResource.State.FAILED, awaitImage(resources, "file:///blocked.png").getState(), "blocked scheme");
            Check.equal(ImageResource.State.FAILED, awaitImage(resources, "classpath://org/duckdns/hjow/swingwebpanel/testdata/hello.html").getState(),
                    "remote page cannot read classpath");
            resources.getImage(server.url("/missing"));
            Check.equal(1, server.count("/missing"), "failed state not fetched again");
            Check.equal(2, server.requests().size(), "blocked requests never reach network");
        } finally {
            if (resources != null) {
                resources.close();
            }
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
            server.stop();
        }
    }

    /**
     * Closing a page interrupts outstanding requests and suppresses completion even if the server responds afterwards.
     * <p>페이지를 닫으면 진행 요청을 중단하고 서버가 나중에 응답하더라도 완료 통지를 막는다.
     * @throws Exception on failure / 실패 시
     */
    public void testCancelledPageDoesNotPublish() throws Exception {
        TestHttpServer server = new TestHttpServer();
        ExecutorService workers = Executors.newSingleThreadExecutor();
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger callbacks = new AtomicInteger();
        PageResources resources = null;
        try {
            server.route("/slow", new TestHttpServer.Handler() {
                /** Delays a response until the page is closed. / 페이지를 닫을 때까지 응답을 지연한다.
                 * @param request incoming request / 받은 요청
                 * @return damaged image response / 손상 이미지 응답
                 * @throws Exception when interrupted / 인터럽트 시 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    entered.countDown();
                    release.await(10, TimeUnit.SECONDS);
                    return new TestHttpServer.Response(200).bytes("image/png", new byte[] {1, 2, 3});
                }
            });
            server.start();
            resources = new PageResources(new ResourceFetcher(null, FetchLimits.DEFAULT, null), new CookieStore(),
                    PageSnapshot.loaded(server.url("/page"), "", "text/html", server.url("/page"), 200), new PageRequestContext(null),
                    workers, new PageResources.Listener() {
                        /** Records any incorrectly delivered completion. / 잘못 전달된 완료를 기록한다.
                         * @param stylesheet stylesheet flag / 시트 표시 */
                        public void resourceChanged(boolean stylesheet) {
                            callbacks.incrementAndGet();
                        }
                    });
            resources.getImage(server.url("/slow"));
            Check.isTrue(entered.await(5, TimeUnit.SECONDS), "request started");
            resources.close();
            release.countDown();
            workers.shutdown();
            Check.isTrue(workers.awaitTermination(10, TimeUnit.SECONDS), "cancelled worker terminates");
            Check.equal(0, callbacks.get(), "no late completion");
            Check.equal(ImageResource.State.FAILED, resources.getImage(server.url("/slow")).getState(), "closed page cannot restart a request");
        } finally {
            release.countDown();
            if (resources != null) {
                resources.close();
            }
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
            server.stop();
        }
    }

    /**
     * Creates the resources of a page that is served by a test server, without a DOM and without a listener action.
     * <p>시험 서버가 제공하는 페이지의 리소스를 DOM 과 리스너 동작 없이 만든다.
     * @param server the server / 서버
     * @param workers the executor / 실행기
     * @return the resources / 리소스
     */
    private static PageResources newResources(TestHttpServer server, ExecutorService workers) {
        return newResources(server, workers, null);
    }

    /** Creates the resources with an optional response policy. / 선택한 응답 정책으로 리소스를 만든다.
     * @param server the server / 서버
     * @param workers the executor / 실행기
     * @param policy response CSP or null / 응답 CSP 또는 null
     * @return the resources / 리소스 */
    private static PageResources newResources(TestHttpServer server, ExecutorService workers, String policy) {
        String url = server.url("/page");
        PageSnapshot page = PageSnapshot.loaded(url, "", "text/html", url, 200);
        if (policy != null) {
            page = page.withHttpPragmas(null, null, null, ContentSecurityPolicy.parse(Collections.singletonList(policy), url));
        }
        return new PageResources(new ResourceFetcher(null, FetchLimits.DEFAULT, null), new CookieStore(),
                page, new PageRequestContext(null, page), workers,
                new PageResources.Listener() {
                    /** Accepts completion without touching a DOM. / DOM 을 건드리지 않고 완료를 받는다.
                     * @param stylesheet stylesheet flag / 시트 표시 */
                    public void resourceChanged(boolean stylesheet) {
                    }
                });
    }

    /**
     * The activity counters (P19-08): a resource counts as started once however often it is asked for, a failed or damaged one counts as
     * ended like a good one, and the page waits only for the ones that did not end.
     * <p>활동 카운터(P19-08): 리소스는 몇 번을 요청해도 한 번 시작한 것으로 세고, 실패하거나 손상된 것도 정상인 것처럼 끝난 것으로 세며, 페이지는 끝나지
     * 않은 것만 기다린다.
     * @throws Exception on failure / 실패 시
     */
    public void testActivityCountsFailuresAsEnded() throws Exception {
        TestHttpServer server = new TestHttpServer();
        ExecutorService workers = Executors.newFixedThreadPool(3);
        final CountDownLatch release = new CountDownLatch(1);
        PageResources resources = null;
        try {
            server.routeFixed("/missing", new TestHttpServer.Response(404).text("text/plain", "missing"));
            server.routeFixed("/broken", new TestHttpServer.Response(200).bytes("image/png", new byte[] {1, 2, 3}));
            server.route("/slow", new TestHttpServer.Handler() {
                /** Holds the response until the test opens the gate. / 시험이 문을 열 때까지 응답을 붙잡는다.
                 * @param request incoming request / 받은 요청
                 * @return damaged image response / 손상 이미지 응답
                 * @throws Exception when interrupted / 인터럽트 시 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    release.await(20, TimeUnit.SECONDS);
                    return new TestHttpServer.Response(200).bytes("image/png", new byte[] {1, 2, 3});
                }
            });
            server.start();
            resources = newResources(server, workers);
            Check.isFalse(resources.hasPending(), "nothing was asked for yet");
            Check.equal(0, resources.activity()[1], "nothing started");
            resources.getImage(server.url("/slow"));
            resources.getImage(server.url("/slow"));
            Check.equal(ImageResource.State.FAILED, awaitImage(resources, server.url("/missing")).getState(), "HTTP failure");
            Check.equal(ImageResource.State.FAILED, awaitImage(resources, server.url("/broken")).getState(), "damaged image");
            long end = System.currentTimeMillis() + 10000;
            // 두 리소스의 끝남이 카운터에 반영될 때까지 짧게 기다린다.
            while (resources.activity()[0] < 2 && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(2, resources.activity()[0], "the failed and the damaged image ended");
            Check.equal(3, resources.activity()[1], "three distinct resources were started (the second ask joins the first)");
            Check.isTrue(resources.hasPending(), "the held image is still loading");
            release.countDown();
            awaitImage(resources, server.url("/slow"));
            end = System.currentTimeMillis() + 10000;
            // 마지막 리소스의 끝남이 카운터에 반영될 때까지 짧게 기다린다.
            while (resources.hasPending() && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.isFalse(resources.hasPending(), "everything ended");
            Check.equal(3, resources.activity()[0], "all three ended");
        } finally {
            release.countDown();
            if (resources != null) {
                resources.close();
            }
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
            server.stop();
        }
    }

    /**
     * The page limit of distinct resources (P19-05): the ones over the limit fail at once, are not started and not counted, and closing a
     * page ends what was still loading.
     * <p>페이지의 서로 다른 리소스 수 제한(P19-05): 제한을 넘는 것은 곧바로 실패하고 시작하지도 세지도 않으며, 페이지를 닫으면 아직 로딩 중이던 것이 끝난
     * 것으로 센다.
     * @throws Exception on failure / 실패 시
     */
    public void testEntryLimitAndClose() throws Exception {
        TestHttpServer server = new TestHttpServer();
        ExecutorService workers = Executors.newFixedThreadPool(4);
        final CountDownLatch release = new CountDownLatch(1);
        PageResources resources = null;
        try {
            server.route("/m", new TestHttpServer.Handler() {
                /** Holds every response until the test opens the gate. / 시험이 문을 열 때까지 모든 응답을 붙잡는다.
                 * @param request incoming request / 받은 요청
                 * @return not found / 없음
                 * @throws Exception when interrupted / 인터럽트 시 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    release.await(20, TimeUnit.SECONDS);
                    return new TestHttpServer.Response(404).text("text/plain", "no");
                }
            });
            server.start();
            resources = newResources(server, workers);
            ImageResource last = null;
            // 한도(256)보다 많은 서로 다른 주소를 요청한다.
            for (int i = 0; i < 300; i++) {
                last = resources.getImage(server.url("/m?n=" + i));
            }
            Check.equal(ImageResource.State.FAILED, last.getState(), "the resource over the limit fails at once");
            Check.equal(256, resources.activity()[1], "only the resources within the limit were started");
            Check.isTrue(resources.hasPending(), "they are still loading");
            resources.close();
            Check.isFalse(resources.hasPending(), "closing the page ends what was loading");
            Check.equal(256, resources.activity()[0], "and counts it as ended");
        } finally {
            release.countDown();
            if (resources != null) {
                resources.close();
            }
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
            server.stop();
        }
    }
}
