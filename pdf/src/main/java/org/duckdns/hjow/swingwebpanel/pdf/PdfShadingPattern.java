package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.util.Collections;
import java.util.Map;

/** A nonrepeating shading pattern anchored to its defining content stream. / 정의한 콘텐츠 스트림에 원점을 둔 비반복 음영 패턴. */
final class PdfShadingPattern implements PdfPatternSource {

    /** Shading to be painted as this pattern. / 이 패턴으로 그릴 음영. */
    private final PdfShading shading;
    /** Pattern-to-initial-user-space transform. / 패턴에서 초기 사용자 공간으로의 변환. */
    private final AffineTransform matrix;
    /** Internal graphics state entries of the shading operation. / 음영 연산 내부의 그래픽 상태 항목. */
    private final Map<String, PdfObject> externalState;

    /** Stores the pattern transform, shading and opacity. / 패턴 변환, 음영과 불투명도를 보관한다.
     * @param shading prepared shading / 준비한 음영
     * @param matrix pattern transform / 패턴 변환
     * @param externalState internal shading parameters / 내부 음영 매개변수
     */
    private PdfShadingPattern(PdfShading shading, AffineTransform matrix, Map<String, PdfObject> externalState) {
        this.shading = shading;
        this.matrix = matrix;
        this.externalState = externalState;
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
        PdfObject state = file.resolve(entries.get("ExtGState"));
        Map<String, PdfObject> external = PdfCatalog.missing(state) ? Collections.<String, PdfObject>emptyMap()
                : PdfCatalog.dictionary(state, "shading pattern ExtGState");
        return new PdfShadingPattern(shading, matrix, external);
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
     * @param offset source offset / 원본 오프셋
     * @throws IOException on a failed shading evaluation / 음영 평가에 실패했을 때
     */
    public void paint(PdfGraphics graphics, PdfContent content, Graphics2D target, PdfPattern.Selection selection,
            long offset) throws IOException {
        AffineTransform toPage = new AffineTransform(selection.initial.transform);
        toPage.concatenate(matrix);
        graphics.paintShadingPattern(shading, toPage, externalState, offset);
    }
}
