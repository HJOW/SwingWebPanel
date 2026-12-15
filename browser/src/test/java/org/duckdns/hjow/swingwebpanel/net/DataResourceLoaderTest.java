package org.duckdns.hjow.swingwebpanel.net;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests data URL byte and MIME decoding via the request dispatcher. / 요청 분기에서 데이터 URL의 바이트 및 MIME 해석을 시험한다. */
public final class DataResourceLoaderTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public DataResourceLoaderTest() {
    }

    /** Checks literal percent escapes, parameters, fragments and defaults. / 퍼센트 이스케이프, 매개변수, 프래그먼트와 기본값을 확인한다.
     * @throws Exception if decoding fails / 디코딩 실패 시 발생 */
    public void testDataUrlBytes() throws Exception {
        ResourceFetcher fetcher = new ResourceFetcher(null, null, null);
        ResourceResponse r = fetcher.fetch(new ResourceRequest("DaTa:;charset=UTF-8,%ED%95%9C+./x/../y?z=%23#skip"));
        Check.equal(200, r.getStatus(), "the URL yields a local response");
        Check.equal("text/plain", r.getMimeType(), "a parameter group implies a text type");
        Check.equal("UTF-8", r.getCharset(), "charset is parsed");
        Check.equal("한+./x/../y?z=#", new String(r.getBody(), "UTF-8"), "preserve plus signs, query and opaque payload");
        ResourceResponse defaulted = fetcher.fetch(new ResourceRequest("data:invalid,hi"));
        Check.equal("US-ASCII", defaulted.getCharset(), "invalid media types use the default");
        Check.equal("data:,x/../y#f", UrlUtil.resolve("data:,x/../y", "#f"), "only the fragment changes");
    }

    /** Checks forgiving base64 and size limits. / 허용형 base64와 크기 한도를 확인한다.
     * @throws Exception if decoding fails / 디코딩 실패 시 발생 */
    public void testDataUrlBase64AndSize() throws Exception {
        ResourceFetcher fetcher = new ResourceFetcher(null, new FetchLimits(1000, 1000, 0, 5), null);
        ResourceResponse r = fetcher.fetch(new ResourceRequest("data:text/plain;%20BaSe64,aG%20VsbG8"));
        Check.equal("hello", new String(r.getBody(), "US-ASCII"), "whitespace and missing padding are allowed");
        // 잘못된 패딩과 허용하지 않는 문자는 가져오기 오류를 반환한다.
        for (String malformed : new String[] { "data:text/plain", "data:;base64,b", "data:;base64,aGk==", "data:;base64,ab=c", "data:;base64,aG!k" }) {
            Check.equal(FailureKind.INVALID_URL, fetcher.fetch(new ResourceRequest(malformed)).getFailureKind(), "malformed URL: " + malformed);
        }
        Check.equal(FailureKind.TOO_LARGE, fetcher.fetch(new ResourceRequest("data:;base64,MTIzNDU2")).getFailureKind(), "decoded byte limit");
        Check.equal(FailureKind.BLOCKED_SCHEME, fetcher.fetch(new ResourceRequest("data:,abc").setMethod("POST")).getFailureKind(), "GET only");
    }
}
