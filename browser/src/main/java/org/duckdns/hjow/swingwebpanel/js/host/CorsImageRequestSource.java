package org.duckdns.hjow.swingwebpanel.js.host;

import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.render.ImageSelection;

/**
 * An {@link ImageRequestSource} that also fetches images in CORS mode, for an <code>img</code> element with a <code>crossorigin</code>
 * attribute: a cross-origin request carries the <code>Origin</code> header, the cookies follow the mode, and a response that does not grant
 * access to the document ends the load with an error (so the <code>error</code> event fires and a canvas never gets the pixels), while a
 * granted image can be read back without tainting a canvas. A host that offers only the plain interface loads such images without CORS.
 * <p>
 * <code>crossorigin</code> 속성이 있는 <code>img</code> 요소를 위해 이미지를 CORS 모드로도 가져오는 {@link ImageRequestSource}: 교차 오리진 요청은
 * <code>Origin</code> 헤더를 싣고, 쿠키는 모드를 따르며, 문서에 접근을 허용하지 않는 응답은 로드를 오류로 끝내고(그래서 <code>error</code> 이벤트가 나고 캔버스는
 * 화소를 받지 못한다) 허용된 이미지는 캔버스를 오염시키지 않고 다시 읽을 수 있다. 일반 인터페이스만 주는 호스트는 그런 이미지를 CORS 없이 로드한다.
 */
public interface CorsImageRequestSource extends ImageRequestSource {

    /** Shares the selected image request with the renderer by element. / 렌더러와 선택된 이미지 요청을 요소별로 공유한다. */
    interface ElementAware extends CorsImageRequestSource {
        /** Starts or joins the request the element selected. / 요소가 선택한 요청을 시작하거나 그 요청에 연결한다.
         * @param element image owner / 이미지 소유 요소
         * @param absoluteUrl image address / 이미지 주소
         * @param crossOrigin CORS mode or null / CORS 모드 또는 null
         * @param callback result receiver / 결과를 받는 쪽 */
        void request(org.duckdns.hjow.swingwebpanel.dom.Element element, String absoluteUrl, String crossOrigin, Callback callback);

        /** Stays in step when the image element has no selected source. / 이미지 요소에 선정된 소스가 없으면 상태를 맞춘다.
         * @param element image owner / 이미지 소유자 */
        void clear(org.duckdns.hjow.swingwebpanel.dom.Element element);
    }

    /** Shares current and pending responsive image choices. / 반응형 이미지의 현재 선택과 대기 후보를 공유한다. */
    interface Responsive extends ElementAware {
        /** Receives a completed candidate and the action that attaches its resource. / 완료한 후보와 그 리소스를 연결하는 작업을 받는다. */
        interface CandidateCallback {
            /** Reports the candidate to the page thread. / 후보를 페이지 스레드에 전달한다.
             * @param width decoded pixel width / 디코딩한 픽셀 너비
             * @param height decoded pixel height / 디코딩한 픽셀 높이
             * @param error failure reason or null / 실패 원인 또는 null
             * @param publish action to attach the candidate on success, or null / 성공 시 후보 연결 작업. 없으면 null */
            void done(int width, int height, String error, Runnable publish);
        }

        /** Publishes the current choice used by layout and painting. / 배치와 그리기가 사용할 현재 선택을 게시한다.
         * @param element image owner / 이미지 소유자
         * @param choice current choice or null to use ordinary selection / 현재 선택. null이면 일반 선택 사용 */
        void selectChoice(Element element, ImageSelection.Choice choice);

        /** Fetches a candidate while keeping the current resource attached. / 현재 리소스를 유지하며 새 후보를 가져온다.
         * @param element image owner / 이미지 소유자
         * @param choice resolved candidate address and density / 후보의 해석한 주소와 밀도
         * @param cors CORS mode or null / CORS 모드 또는 null
         * @param callback candidate result receiver / 후보 결과 수신자 */
        void requestCandidate(Element element, ImageSelection.Choice choice, String cors, CandidateCallback callback);
    }

    /**
     * Starts loading an image in CORS mode, or joins a load of the same URL and mode that is running or has finished. The callback is called
     * exactly once unless the page is closed first.
     * <p>
     * 이미지 로드를 CORS 모드로 시작한다. 같은 URL 과 모드의 진행 중이거나 끝난 로드가 있으면 거기에 합류한다. 그 전에 페이지가 닫히지 않으면 콜백은 정확히
     * 한 번 호출된다.
     *
     * @param absoluteUrl the absolute URL of the image / 이미지의 절대 URL
     * @param crossOrigin <code>anonymous</code> (cookies only for the origin of the document) or <code>use-credentials</code> (cookies for every
     *                    origin, the response must allow credentials) / <code>anonymous</code>(쿠키는 문서의 오리진에만) 또는 <code>use-credentials</code>(모든
     *                    오리진에 쿠키, 응답이 자격 증명을 허용해야 함)
     * @param callback    the receiver / 받는 쪽
     */
    void request(String absoluteUrl, String crossOrigin, Callback callback);
}
