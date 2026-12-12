package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Graphics2D;
import java.io.IOException;

/** A resource used as a PDF fill or stroke pattern. / PDF 채우기나 획 패턴으로 사용하는 리소스. */
interface PdfPatternSource {

    /** Reports whether the paint operation must supply a stencil colour. / 그리기 작업에서 스텐실 색을 주어야 하는지 알려 준다.
     * @return true for an uncoloured tiling pattern / 무색 타일 패턴이면 true
     */
    boolean uncoloured();

    /** Paints within a caller-supplied clipping shape and opacity. / 호출자가 제한한 도형과 불투명도로 그린다.
     * @param graphics graphics interpreter that selected the pattern / 패턴을 선택한 그래픽 해석기
     * @param content shared page content and work limits / 공용 쪽 콘텐츠와 작업 한도
     * @param target page-space canvas clipped to the paint shape / 그리기 도형에 맞춰 자른 쪽 공간 대상
     * @param selection anchored pattern state / 원점을 정한 패턴 상태
     * @param opacity enclosing opacity of this paint operation / 그리기 작업의 상위 불투명도
     * @param offset caller source offset / 호출자 원본 오프셋
     * @throws IOException on invalid pattern contents or rendering failure / 패턴 내용 오류 또는 그리기 실패 시
     */
    void paint(PdfGraphics graphics, PdfContent content, Graphics2D target, PdfPattern.Selection selection, float opacity, long offset)
            throws IOException;
}
