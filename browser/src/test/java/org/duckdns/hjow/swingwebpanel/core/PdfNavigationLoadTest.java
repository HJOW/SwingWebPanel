package org.duckdns.hjow.swingwebpanel.core;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.content.ContentClassifier;
import org.duckdns.hjow.swingwebpanel.content.ContentKind;
import org.duckdns.hjow.swingwebpanel.content.ContentType;
import org.duckdns.hjow.swingwebpanel.content.PdfProvider;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.HttpCache;
import org.duckdns.hjow.swingwebpanel.net.RequestHeaders;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies PDF admission, original response ownership and download precedence. / PDF 수용·원 응답 소유권·다운로드 우선순위를 검증한다. */
public final class PdfNavigationLoadTest {
    /** Creates the PDF navigation loader test suite. / PDF 탐색 로더 시험 모음을 만든다. */
    public PdfNavigationLoadTest() {
    }

    /** Keeps the browser and the empty registration API usable without a PDF module. / PDF 모듈 없이 브라우저와 빈 등록 API가 동작하는지 확인한다.
     * @throws IOException on an unexpected font file read / 예상하지 않은 글꼴 파일 읽기 시
     */
    public void testFallbackFontWithoutOptionalPdfModule() throws IOException {
        if (SwingWebPanel.isPdfModuleAvailable()) {
            Check.skip("this boundary test requires a classpath without the PDF provider");
        }
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setPdfFallbackFontFiles();
            try {
                panel.setPdfFallbackFontFiles(new File("unused.ttf"));
                Check.fail("an unavailable PDF module accepted a font registration");
            } catch (IllegalStateException expected) {
                Check.isFalse(panel.isPdfModuleEnabled(), "registering did not enable the absent module");
            }
            Check.equal("about:blank", panel.getPage(), "browser remains available");
        } finally {
            panel.dispose();
        }
    }

    /** Exercises PDF classification with and without a provider. / 공급자 유무에 따라 PDF 판정을 확인한다.
     * @throws IOException on fixture encoding failure / 시험 자료의 인코딩 실패 시
     */
    public void testPdfMediaClassification() throws IOException {
        byte[] head = "%PDF-1.7".getBytes("US-ASCII");
        Check.equal(ContentKind.DOWNLOAD, ContentClassifier.kindOfMime("application/pdf"), "ordinary callers keep download behavior");
        Check.equal(ContentKind.PDF, ContentClassifier.kindOfMime("APPLICATION/PDF", true), "enabled response kind");
        Check.equal(ContentKind.PDF, ContentClassifier.classifyResponse(ContentType.parse(null), false, head, true).getKind(),
                "sniffed PDF can be displayed when enabled");
        Check.equal(ContentKind.DOWNLOAD, ContentClassifier.classifyResponse(ContentType.parse("application/pdf"), true, head, true).getKind(),
                "attachment remains a download");
    }

    /** Checks generation, exact original bytes, caching and attachment routes over HTTP. / HTTP의 문서 생성·원본 바이트·캐시·첨부 경로를 확인한다.
     * @throws Exception on network or resource failure / 네트워크 또는 자원 실패 시
     */
    public void testPdfResponseAndAttachment() throws Exception {
        TestHttpServer server = new TestHttpServer();
        byte[] body = "%PDF-1.7\nfixture".getBytes("US-ASCII");
        byte[] large = new byte[MediaSpool.MEMORY_LIMIT + 1];
        System.arraycopy(body, 0, large, 0, body.length);
        server.routeFixed("/view.pdf", new TestHttpServer.Response(200).bytes("application/pdf", body).header("Cache-Control", "max-age=120"));
        server.routeFixed("/attached.pdf", new TestHttpServer.Response(200).bytes("application/pdf", body)
                .header("Content-Disposition", "attachment; filename=copy.pdf"));
        server.routeFixed("/large.pdf", new TestHttpServer.Response(200).bytes("application/pdf", large));
        server.start();
        CookieStore cookies = new CookieStore();
        ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
        fetcher.setCache(new HttpCache());
        NetworkPageLoader loader = new NetworkPageLoader(fetcher, cookies);
        PdfProvider provider = new PdfProvider() {
            /** Fails if the network loader tries to start a renderer. / 네트워크 로더가 렌더러를 시작하려 하면 실패한다.
             * @param source original bytes / 원본 바이트
             * @param password optional password / 선택 암호
             * @return no renderer for this transport fixture / 이 전송 시험에는 렌더러가 없다
             */
            public Document open(MediaData source, char[] password) {
                throw new AssertionError("body loader tried to render a PDF");
            }
        };
        try {
            String view = server.url("/view.pdf");
            // 같은 주소를 다시 열어 캐시에서 받은 응답도 새 PDF 문서를 만드는지 확인한다.
            for (int attempt = 0; attempt < 2; attempt++) {
                PageSnapshot generated = loader.load(request(view), null, null, provider);
                Check.equal(view, generated.getUrl(), "generated page preserves the original URL");
                Check.equal(PageKind.MEDIA, generated.getKind(), "PDF uses generated media presentation");
                Check.contains(generated.getContent(), PdfGeneratedDocument.VIEW, "replacement canvas");
                Check.contains(generated.getContent(), PdfGeneratedDocument.PAGE, "page input is part of the HTML");
                Check.isTrue(generated.standaloneMedia().pdf == provider, "snapshot captured the provider");
                verifyBody(generated, body, false);
            }
            Check.equal(1, server.count("/view.pdf"), "cached original creates a fresh PDF snapshot");
            verifyBody(loader.load(request(server.url("/large.pdf")), null, null, provider), large, true);
            reject(loader, view, null, DownloadRequiredException.Reason.NOT_DISPLAYABLE);
            reject(loader, server.url("/attached.pdf"), provider, DownloadRequiredException.Reason.ATTACHMENT);
        } finally {
            server.stop();
        }
    }

    /** Verifies that the generated document retained the exact original body. / 생성 문서가 정확한 원래 본문을 보관했는지 확인한다.
     * @param snapshot generated PDF page / 생성한 PDF 쪽
     * @param expected original encoded PDF / 원래 인코딩 PDF
     * @param spooled whether the body should be file-backed / 본문이 파일에 저장되어야 하는지 여부
     * @throws IOException on source read failure / 원본 읽기 실패 시
     */
    private static void verifyBody(PageSnapshot snapshot, byte[] expected, boolean spooled) throws IOException {
        MediaData data = snapshot.standaloneMedia().take(snapshot.getUrl());
        File file = data.getFile();
        try {
            Check.equal(Boolean.valueOf(spooled), Boolean.valueOf(file != null), "encoded body storage type");
            ByteSource source = data.open();
            try {
                byte[] found = new byte[expected.length];
                Check.equal(expected.length, source.read(0, found, 0, found.length), "complete PDF body supplied");
                Check.isTrue(Arrays.equals(expected, found), "original PDF bytes retained");
            } finally {
                source.close();
            }
        } finally {
            data.release();
            snapshot.dispose();
        }
        Check.isTrue(file == null || !file.exists(), "released body deletes the spool");
    }

    /** Checks the normal download decision for an excluded PDF. / 표시에서 제외한 PDF의 일반 다운로드 판정을 확인한다.
     * @param loader normal network loader / 일반 네트워크 로더
     * @param url response URL / 응답 URL
     * @param provider optional provider / 선택 공급자
     * @param reason expected download reason / 기대 다운로드 이유
     * @throws Exception on unexpected navigation failure / 예상하지 못한 탐색 실패 시
     */
    private static void reject(NetworkPageLoader loader, String url, PdfProvider provider, DownloadRequiredException.Reason reason) throws Exception {
        try {
            loader.load(request(url), null, null, provider).dispose();
            Check.fail("this PDF response should download");
        } catch (DownloadRequiredException e) {
            Check.equal(reason, e.getReason(), "PDF download reason");
        }
    }

    /** Creates one top-level navigation request. / 최상위 탐색 요청 하나를 만든다.
     * @param url target resource URL / 대상 리소스 URL
     * @return request for the network loader / 네트워크 로더를 위한 요청
     */
    private static NavigationRequest request(String url) {
        return new NavigationRequest(1, NavigationType.NAVIGATE, url, null, null, false, null, -1, "swingwebpanel-test",
                new RequestHeaders(), false, new CancelToken(), new ProgressSink() {
                    /** Ignores progress notifications from this request. / 이 요청의 진행 알림을 무시한다.
                     * @param id navigation id / 탐색 번호
                     * @param message status message / 상태 메시지
                     * @param percent percentage or -1 / 백분율 또는 -1
                     */
                    public void report(int id, String message, int percent) {
                    }
                });
    }
}
