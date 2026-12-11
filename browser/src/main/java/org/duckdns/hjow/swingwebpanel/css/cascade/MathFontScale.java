package org.duckdns.hjow.swingwebpanel.css.cascade;

/**
 * Supplies the script-size records of the inherited first available font.
 * 상속한 첫 번째 사용 가능 글꼴의 첨자 크기 레코드를 공급한다.
 */
public interface MathFontScale {

    /**
     * Reads the first and second script scales.
     * 첫째와 둘째 첨자 배율을 읽는다.
     * @param inherited the style inherited by the math element / 수식 요소가 상속한 스타일
     * @return the scale pair, with NaN for a missing value, or null when there is no MATH table / 두 배율. 값이 없으면 NaN, MATH 표가 없으면 null
     */
    double[] scriptScales(ComputedStyle inherited);

    /**
     * Refreshes previously requested fonts and returns the revision of the available scales.
     * 앞서 요청한 글꼴을 갱신하고 사용할 수 있는 배율의 리비전을 반환한다.
     * @return the scale revision / 배율 리비전
     */
    long refreshMathScales();
}
