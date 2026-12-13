package org.duckdns.hjow.swingwebpanel.core;

/** Creates the private generated document used by a PDF navigation. / PDF 탐색에 사용하는 전용 생성 문서를 만든다. */
final class PdfGeneratedDocument {
    /** Identifier of the regular HTML editor for a physical page or label. / 물리 쪽 또는 레이블용 일반 HTML 편집기 식별자. */
    static final String PAGE = "swp-pdf-number";
    /** Identifier of the page count indicator. / 쪽 수 표시 식별자. */
    static final String COUNT = "swp-pdf-count";
    /** Identifier of the PDF page replacement canvas. / PDF 쪽 대체 캔버스 식별자. */
    static final String VIEW = "swp-pdf-view";
    /** Identifier of the document status line. / 문서 상태 표시줄 식별자. */
    static final String STATUS = "swp-pdf-status";
    /** Identifier of the password panel. / 암호 패널 식별자. */
    static final String PASSWORD_PANEL = "swp-pdf-password-panel";
    /** Identifier of the regular HTML password editor. / 일반 HTML 암호 편집기 식별자. */
    static final String PASSWORD = "swp-pdf-password";
    /** Data attribute used by the user-agent buttons. / 사용자 에이전트 단추에 쓰는 데이터 속성. */
    static final String ACTION = "data-swp-pdf-action";

    /** Prevents construction of the generated document utility. / 생성 문서 도구의 인스턴스화를 막는다. */
    private PdfGeneratedDocument() {
    }

    /** Builds the PDF viewer scaffold and its native HTML editing controls. / PDF 뷰어의 틀과 기본 HTML 편집 컨트롤을 만든다.
     * @param url effective PDF URL / 실제 PDF URL
     * @param status HTTP status code / HTTP 상태 코드
     * @return generated page source retaining the navigation URL / 이동 URL을 보존한 생성 쪽 원문
     */
    static PageSnapshot create(String url, int status) {
        int slash = url.lastIndexOf('/');
        String title = slash >= 0 && slash < url.length() - 1 ? url.substring(slash + 1) : url;
        String html = "<!DOCTYPE html><html><head><meta charset='utf-8'><title>" + HtmlText.escape(title) + "</title>"
                + "<style>body{margin:0;background:#36393e;color:#fff;font-family:sans-serif}"
                + "header{position:sticky;top:0;z-index:1;background:#25272b;padding:6px}"
                + "button,input{margin:2px;padding:4px 6px}#" + PAGE + "{width:5em}"
                + "canvas{display:block;margin:16px auto;background:white}"
                + "[hidden]{display:none!important}"
                + "#" + STATUS + ",#" + PASSWORD_PANEL + "{padding:8px;text-align:center}</style></head><body>"
                + "<header>" + button("previous", "Previous page", "&#8249;") + button("next", "Next page", "&#8250;")
                + "<input id='" + PAGE + "' aria-label='Page number or label' value='1'>"
                + "<span id='" + COUNT + "'></span>"
                + button("smaller", "Zoom out", "&#8722;") + button("larger", "Zoom in", "+")
                + button("save", "Download PDF", "Download") + button("print", "Print PDF", "Print") + "</header>"
                + "<div id='" + STATUS + "' role='status'>Opening PDF...</div>"
                + "<div id='" + PASSWORD_PANEL + "' hidden><label>Password <input id='" + PASSWORD + "' type='password'></label>"
                + button("unlock", "Open password-protected PDF", "Open") + "</div>"
                + "<canvas id='" + VIEW + "' aria-label='PDF page' hidden></canvas></body></html>";
        return PageSnapshot.media(url, html, title, status);
    }

    /** Makes a viewer button identified by a generated document action. / 생성 문서 동작으로 식별하는 뷰어 단추를 만든다.
     * @param action command identifier / 명령 식별자
     * @param label accessible text / 접근성 텍스트
     * @param content visible HTML label / 보이는 HTML 이름
     * @return HTML button source / HTML 단추 원문
     */
    private static String button(String action, String label, String content) {
        return "<button type='button' " + ACTION + "='" + action + "' aria-label='" + label + "'>" + content + "</button>";
    }
}
