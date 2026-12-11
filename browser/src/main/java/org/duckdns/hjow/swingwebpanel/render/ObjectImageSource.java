package org.duckdns.hjow.swingwebpanel.render;

/** Supplies nonblocking bitmap lookups for HTML object elements with their own destination and type rules.
 * <p>HTML object 요소에 대해 별도의 요청 목적과 타입 규칙으로 비동기 비트맵 조회를 제공한다. */
public interface ObjectImageSource {

    /** Returns the current state of a bitmap request from an object element.
     * <p>object 요소의 비트맵 요청 현재 상태를 반환한다.
     * @param absoluteUrl address from the data attribute / data 속성의 주소
     * @param declaredType raw type attribute, or null / 원래 type 속성 또는 null
     * @param typeMustMatch whether the response must have the declared type / 선언한 타입과 응답이 일치해야 하는지 여부
     * @return pending or terminal image state / 대기 또는 최종 이미지 상태 */
    ImageResource getObjectImage(String absoluteUrl, String declaredType, boolean typeMustMatch);
}
