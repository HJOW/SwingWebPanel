package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.util.Map;

/** A nonrepeating shading pattern anchored to its defining content stream. / 정의한 콘텐츠 스트림에 원점을 둔 비반복 음영 패턴. */
final class PdfShadingPattern implements PdfPatternSource {

    /** Shading to be painted as this pattern. / 이 패턴으로 그릴 음영. */
    private final PdfShading shading;
    /** Pattern-to-initial-user-space transform. / 패턴에서 초기 사용자 공간으로의 변환. */
    private final AffineTransform matrix;
    /** Internal nonstroking alpha of the shading operation. / 음영 연산 내부의 채우기 알파. */
    private final float shadeOpacity;

    /** Stores the pattern transform, shading and opacity. / 패턴 변환, 음영과 불투명도를 보관한다.
     * @param shading prepared shading / 준비한 음영
     * @param matrix pattern transform / 패턴 변환
     * @param shadeOpacity internal shading opacity / 내부 음영 불투명도
     */
    private PdfShadingPattern(PdfShading shading, AffineTransform matrix, float shadeOpacity) {
        this.shading = shading;
        this.matrix = matrix;
        this.shadeOpacity = shadeOpacity;
    }

    /** Resolves a shading pattern from its dictionary and scoped resources. / 사전과 범위의 리소스로 음영 패턴을 해석한다.
     * @param file open PDF / 열린 PDF
     * @param content common page work budget / 공용 쪽 작업 예산
     * @param colors current colour resolver / 현재 색 해석기
     * @param entries pattern dictionary / 패턴 사전
     * @param offset source offset / 원본 오프셋
     * @return usable shading pattern / 사용할 수 있는 음영 패턴
     * @throws IOException on invalid shading, transformation or ExtGState / 음영·변환·ExtGState 오류 시
     */
    static PdfShadingPattern read(PdfFile file, PdfContent content, PdfColorSpace.Resolver colors, Map<String, PdfObject> entries, long offset)
            throws IOException {
        PdfShading shading = PdfShading.read(file, content, colors, entries.get("Shading"), offset);
        AffineTransform matrix = PdfPattern.matrix(file, entries);
        PdfObject externalState = file.resolve(entries.get("ExtGState"));
        float alpha = 1;
        if (!PdfCatalog.missing(externalState)) {
            PdfObject ca = file.resolve(PdfCatalog.dictionary(externalState, "shading pattern ExtGState").get("ca"));
            if (!PdfCatalog.missing(ca)) {
                alpha = PdfDeviceColor.unit(PdfColorSpace.numeric(ca, "shading pattern ca"));
            }
        }
        return new PdfShadingPattern(shading, matrix, alpha);
    }

    /** Indicates that shading defines its own colours. / 음영 자체에서 색을 정의하는지 알려 준다.
     * @return false because the pattern supplies its colours / 패턴에서 색을 공급하므로 false
     */
    public boolean uncoloured() {
        return false;
    }

    /** Paints the gradient and its optional background in the initial pattern coordinates. / 초기 패턴 좌표로 그라데이션과 선택 배경을 그린다.
     * @param graphics invoking graphics interpreter / 호출한 그래픽 해석기
     * @param content shared page rendering budget / 쪽 공용 그리기 예산
     * @param target page-space canvas with the paint clip / 그리기 도형의 자르기를 적용한 쪽 공간 대상
     * @param selection selected pattern and its anchor / 선택한 패턴과 고정 원점
     * @param opacity opacity of the outer fill or stroke / 바깥 채우기나 획의 불투명도
     * @param offset source offset / 원본 오프셋
     * @throws IOException on a failed shading evaluation / 음영 평가에 실패했을 때
     */
    public void paint(PdfGraphics graphics, PdfContent content, Graphics2D target, PdfPattern.Selection selection, float opacity,
            long offset) throws IOException {
        if (opacity == 0) {
            return;
        }
        AffineTransform toPage = new AffineTransform(selection.initial.transform);
        toPage.concatenate(matrix);
        shading.paint(target, content, toPage, PdfBlendComposite.create(PdfBlendMode.NORMAL, opacity, content, offset),
                true, shadeOpacity, PdfProcessPaint.DISPLAY, offset);
    }
}
