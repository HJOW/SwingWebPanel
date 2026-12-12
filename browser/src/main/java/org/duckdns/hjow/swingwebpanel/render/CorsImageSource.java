package org.duckdns.hjow.swingwebpanel.render;

/**
 * An {@link ImageSource} that can also give the state of an image that is fetched in CORS mode, for an <code>img</code> element with a
 * <code>crossorigin</code> attribute. The same address may be an image of a plain element and of a <code>crossorigin</code> element at once,
 * and the two are different resources (the CORS one carries <code>Origin</code> and fails when the server gives no permission), so the renderer
 * asks for the one that belongs to the element ({@link ImageLookup}). A source that does not implement this interface knows only plain images.
 * <p>
 * CORS 모드로 가져오는 이미지의 상태도 줄 수 있는 {@link ImageSource}. <code>crossorigin</code> 속성이 있는 <code>img</code> 요소를 위한 것이다. 같은 주소가 일반 요소와
 * <code>crossorigin</code> 요소의 이미지일 수 있고 둘은 다른 리소스이므로(CORS 쪽은 <code>Origin</code> 을 싣고 서버가 허락하지 않으면 실패한다) 렌더러는 요소에
 * 속하는 쪽을 묻는다({@link ImageLookup}). 이 인터페이스를 구현하지 않는 소스는 일반 이미지만 안다.
 */
public interface CorsImageSource extends ImageSource {

    /** Identifies images by the element that chose the request. / 요청을 선택한 요소로 이미지를 식별한다. */
    interface ElementAware extends CorsImageSource {
        /** Resolves the chosen request for a specific element. / 특정 요소가 선택한 요청을 찾는다.
         * @param element owning image element / 이미지 소유 요소
         * @param absoluteUrl selected image address / 선택한 이미지 주소
         * @param cors selected CORS mode or null / 선택한 CORS 모드 또는 null
         * @return image state / 이미지 상태 */
        ImageResource getImage(org.duckdns.hjow.swingwebpanel.dom.Element element, String absoluteUrl, String cors);
    }

    /** Supplies an active responsive image choice to the renderer. / 사용 중인 반응형 이미지 선택을 렌더러에 제공한다. */
    interface Responsive extends ElementAware {
        /** Returns the current choice whose replacement has yet to be accepted. / 대체 후보를 적용하기 전의 현재 선택을 반환한다.
         * @param element image owner / 이미지 소유자
         * @return the current choice, or null to select from the DOM / 현재 선택. null이면 DOM에서 선택 */
        ImageSelection.Choice getImageChoice(org.duckdns.hjow.swingwebpanel.dom.Element element);
    }

    /**
     * Returns the state of an image in a CORS mode, starting the fetch on the first lookup.
     * <p>
     * CORS 모드 이미지의 상태를 반환한다. 첫 조회에 가져오기를 시작한다.
     *
     * @param absoluteUrl the absolute URL of the image / 이미지의 절대 URL
     * @param cors        <code>anonymous</code> or <code>use-credentials</code> / <code>anonymous</code> 또는 <code>use-credentials</code>
     * @return the state; null means "not requested yet" / 상태. null 은 "아직 요청하지 않음"
     */
    ImageResource getImage(String absoluteUrl, String cors);
}
