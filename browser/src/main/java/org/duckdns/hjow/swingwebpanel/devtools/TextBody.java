package org.duckdns.hjow.swingwebpanel.devtools;

import org.duckdns.hjow.swingwebpanel.content.xhtml.XmlDecoder;
import org.duckdns.hjow.swingwebpanel.css.cssom.StyleSheetDecoder;
import org.duckdns.hjow.swingwebpanel.html.EncodingSniffer;

/** A bounded immutable prefix of a received text body. / 수신한 텍스트 본문의 제한된 불변 앞부분. */
public final class TextBody {
    /** Copied bytes of the body. / 복사한 본문 바이트. */
    private final byte[] bytes;
    /** Media type of the original response. / 원래 응답의 미디어 유형. */
    private final String mime;
    /** HTTP charset when available. / 응답에 있는 HTTP 문자셋. */
    private final String charset;
    /** Whether available data after the prefix was omitted. / 앞부분 뒤의 데이터를 생략했는지 여부. */
    public final boolean truncated;

    /** Takes ownership of the copied bytes. / 복사한 바이트의 소유권을 받는다.
     * @param bytes private prefix bytes / 전용 앞부분 바이트
     * @param mime response media type / 응답 미디어 유형
     * @param charset declared charset or null / 선언한 문자셋 또는 null
     * @param truncated whether the prefix is incomplete / 앞부분만 복사됐는지 여부 */
    TextBody(byte[] bytes, String mime, String charset, boolean truncated) {
        this.bytes = bytes;
        this.mime = mime;
        this.charset = charset;
        this.truncated = truncated;
    }

    /** Identifies decodable textual response types. / 디코딩 가능한 텍스트 응답 유형을 식별한다.
     * @param mime normalized media type / 정규화한 미디어 유형
     * @return true for supported text types / 지원 텍스트 유형이면 true */
    static boolean isText(String mime) {
        return mime.startsWith("text/") || mime.endsWith("+json") || "application/json".equals(mime)
                || isXml(mime) || "application/javascript".equals(mime) || "application/ecmascript".equals(mime);
    }

    /** Reports how many bytes are retained. / 몇 바이트를 보관했는지 반환한다.
     * @return copied byte count / 복사한 바이트 수 */
    public int size() {
        return bytes.length;
    }

    /** Decodes a preview using the selected format's encoding rules. / 선택한 형식의 인코딩 규칙으로 미리보기를 디코딩한다.
     * @return received text prefix / 수신한 텍스트 앞부분 */
    public String getText() {
        if (isXml(mime)) {
            return XmlDecoder.decode(bytes, charset).getText();
        }
        if ("text/html".equals(mime)) {
            return EncodingSniffer.decode(bytes, charset).getText();
        }
        if ("text/css".equals(mime)) {
            return StyleSheetDecoder.decode(bytes, charset, "UTF-8");
        }
        String selected = charset;
        // JSON과 별도 스크립트 미리보기는 응답 문자셋이 생략되면 UTF-8을 사용한다.
        if (selected == null && ("application/json".equals(mime) || mime.endsWith("+json")
                || mime.endsWith("/javascript") || mime.endsWith("/ecmascript"))) {
            selected = "UTF-8";
        }
        return EncodingSniffer.decodePlain(bytes, selected).getText();
    }

    /** Checks whether the MIME type describes XML. / MIME 유형이 XML인지 확인한다.
     * @param mime normalized media type / 정규화한 미디어 유형
     * @return true for XML including registered XML types / XML과 등록된 XML 유형이면 true */
    private static boolean isXml(String mime) {
        return "application/xml".equals(mime) || "text/xml".equals(mime) || mime.endsWith("+xml");
    }
}
