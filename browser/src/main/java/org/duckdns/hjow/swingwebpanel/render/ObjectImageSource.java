package org.duckdns.hjow.swingwebpanel.render;

/** Supplies nonblocking bitmap lookups for HTML object elements with their own destination and type rules.
 * <p>HTML object 요소에 대해 별도의 요청 목적과 타입 규칙으로 비동기 비트맵 조회를 제공한다. */
public interface ObjectImageSource {

    /** Uses the resource request selected by a specific object. / 특정 object가 선택한 리소스 요청을 사용한다. */
    interface ElementAware extends ObjectImageSource {
        /** Returns the image representation using the object's selected request. / object가 선택한 요청에서 이미지 표현을 반환한다.
         * @param element owning object / object 소유 요소
         * @param absoluteUrl object data address / object data 주소
         * @param declaredType declared content type or null / 선언한 콘텐츠 타입 또는 null
         * @param typeMustMatch true if the response type must match / 응답 타입이 일치해야 하면 true
         * @return object image state / object 이미지 상태 */
        ImageResource getObjectImage(org.duckdns.hjow.swingwebpanel.dom.Element element, String absoluteUrl, String declaredType, boolean typeMustMatch);
    }

    /** Returns the current state of a bitmap request from an object element.
     * <p>object 요소의 비트맵 요청 현재 상태를 반환한다.
     * @param absoluteUrl address from the data attribute / data 속성의 주소
     * @param declaredType raw type attribute, or null / 원래 type 속성 또는 null
     * @param typeMustMatch whether the response must have the declared type / 선언한 타입과 응답이 일치해야 하는지 여부
     * @return pending or terminal image state / 대기 또는 최종 이미지 상태 */
    ImageResource getObjectImage(String absoluteUrl, String declaredType, boolean typeMustMatch);
}
