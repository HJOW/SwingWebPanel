package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.AffineTransform;

/** Page graphics parameters saved and restored by q and Q. / q와 Q로 저장하고 복원하는 쪽 그래픽 매개변수. */
final class PdfGraphicsState {

    /** Current transformation from PDF user space into initial page space. / 현재 PDF 사용자 공간에서 초기 쪽 공간으로의 변환. */
    final AffineTransform transform;
    /** Immutable accumulated clipping shape, or null for the initial page clip. / 누적한 불변 자르기 도형 또는 초기 쪽 자르기이면 null. */
    Shape clip;
    /** Current nonstroking colour space. / 현재 채우기 색 공간. */
    PdfColorSpace fillSpace = PdfDeviceColor.GRAY;
    /** Current stroking colour space. / 현재 획 색 공간. */
    PdfColorSpace strokeSpace = PdfDeviceColor.GRAY;
    /** Current nonstroking colour. / 현재 채우기 색. */
    Color fill = Color.BLACK;
    /** Current stroking colour. / 현재 획 색. */
    Color stroke = Color.BLACK;
    /** Selected PDF nonstroking components, if set by a colour operator. / 색 연산자가 지정한 채우기 PDF 성분. */
    double[] fillComponents = { 0 };
    /** Selected PDF stroking components, if set by a colour operator. / 색 연산자가 지정한 획 PDF 성분. */
    double[] strokeComponents = { 0 };
    /** Selected nonstroking pattern, if any. / 선택한 채우기 패턴 또는 없으면 null. */
    PdfPattern.Selection fillPattern;
    /** Selected stroking pattern, if any. / 선택한 획 패턴 또는 없으면 null. */
    PdfPattern.Selection strokePattern;
    /** Nonstroking opacity. / 채우기 불투명도. */
    float fillAlpha = 1;
    /** Stroking opacity. / 획 불투명도. */
    float strokeAlpha = 1;
    /** Blend function applied to source and backdrop colours. / 원본과 배경 색에 적용하는 혼합 함수. */
    PdfBlendMode blend = PdfBlendMode.NORMAL;
    /** Whether alpha constants and the active mask contribute to shape instead of opacity. / 상수 알파와 활성 마스크를 불투명도 대신 모양에 적용할지 여부. */
    boolean alphaIsShape;
    /** Soft mask captured at the last applicable gs operator. / 마지막으로 적용한 gs 연산에서 보관한 소프트 마스크. */
    PdfSoftMask softMask;
    /** Width of lines in current user-space units. / 현재 사용자 공간 단위의 선 굵기. */
    float width = 1;
    /** Line cap index from the PDF graphics state. / PDF 그래픽 상태의 선 끝 모양 번호. */
    int cap = BasicStroke.CAP_BUTT;
    /** Line join index from the PDF graphics state. / PDF 그래픽 상태의 선 연결 모양 번호. */
    int join = BasicStroke.JOIN_MITER;
    /** Maximum miter length relative to the stroke width. / 획 굵기에 대한 각진 연결의 최대 길이. */
    float miter = 10;
    /** Immutable dash pattern, or null for a solid line. / 불변 점선 패턴 또는 실선이면 null. */
    float[] dash;
    /** Phase in the repeated dash pattern. / 반복 점선 패턴의 시작 위치. */
    float dashPhase;
    /** Text parameters that follow graphics state save and restore. / 그래픽 상태 저장과 복원을 따르는 텍스트 매개변수. */
    final PdfText.Style text;

    /** Starts the graphics state with PDF defaults. / PDF 기본값으로 그래픽 상태를 시작한다. */
    PdfGraphicsState() {
        transform = new AffineTransform();
        text = new PdfText.Style();
    }

    /** Copies a saved state, giving the current transform independent storage. / 저장된 상태를 복사하고 현재 변환을 독립적으로 보관한다.
     * @param saved previous state / 이전 상태
     */
    PdfGraphicsState(PdfGraphicsState saved) {
        transform = new AffineTransform(saved.transform);
        clip = saved.clip;
        fillSpace = saved.fillSpace;
        strokeSpace = saved.strokeSpace;
        fill = saved.fill;
        stroke = saved.stroke;
        fillComponents = saved.fillComponents;
        strokeComponents = saved.strokeComponents;
        fillPattern = saved.fillPattern;
        strokePattern = saved.strokePattern;
        fillAlpha = saved.fillAlpha;
        strokeAlpha = saved.strokeAlpha;
        blend = saved.blend;
        alphaIsShape = saved.alphaIsShape;
        softMask = saved.softMask;
        width = saved.width;
        cap = saved.cap;
        join = saved.join;
        miter = saved.miter;
        dash = saved.dash;
        dashPhase = saved.dashPhase;
        text = new PdfText.Style(saved.text);
    }

    /** Creates a Java2D stroke from the current PDF settings. / 현재 PDF 설정에서 Java2D 획을 만든다.
     * @return stroke in current PDF user-space units / 현재 PDF 사용자 공간 단위의 획
     */
    BasicStroke line() {
        return new BasicStroke(width, cap, join, miter, dash, dashPhase);
    }
}
