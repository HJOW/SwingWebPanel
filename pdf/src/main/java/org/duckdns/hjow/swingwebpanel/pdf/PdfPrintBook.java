package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.print.Pageable;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.io.IOException;
import java.util.Locale;

/** Prints visible PDF page areas at their physical positions on the original paper. / 보이는 PDF 쪽 영역을 원래 용지의 물리적 위치에 인쇄한다. */
final class PdfPrintBook implements Pageable, Printable {
    /** Retained document renderer usable for the lifetime of the print job. / 인쇄 작업 수명 동안 보유한 문서 렌더러. */
    private final PdfPageRenderer renderer;

    /** Prepares the print adapter for a caller-owned renderer. / 호출자가 소유한 렌더러의 인쇄 어댑터를 준비한다.
     * @param renderer prepared PDF renderer / 준비한 PDF 렌더러
     */
    PdfPrintBook(PdfPageRenderer renderer) {
        this.renderer = renderer;
    }

    /** Returns the number of PDF pages. / PDF 쪽 수를 반환한다.
     * @return print page count / 인쇄 쪽 수
     */
    public int getNumberOfPages() {
        return renderer.pageCount();
    }

    /** Returns the individual original paper size after user units and rotation. / 사용자 단위와 회전을 적용한 개별 원본 용지 크기를 반환한다.
     * @param pageIndex zero-based physical page index / 0부터 시작하는 물리 쪽 번호
     * @return independent page format / 독립 쪽 형식
     */
    public PageFormat getPageFormat(int pageIndex) {
        PdfCatalog.Page page = renderer.catalog().pages().get(pageIndex);
        PdfCatalog.Box media = page.mediaBox;
        double width = (media.right - media.left) * page.userUnit;
        double height = (media.top - media.bottom) * page.userUnit;
        boolean turned = page.rotation == 90 || page.rotation == 270;
        Paper paper = new Paper();
        paper.setSize(turned ? height : width, turned ? width : height);
        paper.setImageableArea(0, 0, paper.getWidth(), paper.getHeight());
        PageFormat format = new PageFormat();
        format.setPaper(paper);
        return format;
    }

    /** Returns a painter for the specified page. / 지정한 쪽의 그리기 객체를 반환한다.
     * @param pageIndex zero-based physical page index / 0부터 시작하는 물리 쪽 번호
     * @return print painter / 인쇄 그리기 객체
     */
    public Printable getPrintable(int pageIndex) {
        renderer.catalog().pages().get(pageIndex);
        return this;
    }

    /** Draws the cropped print raster at its original location on the paper. / 자른 인쇄 래스터를 용지의 원래 위치에 그린다.
     * @param graphics output graphics in points / 포인트 단위 출력 그래픽
     * @param format driver page format / 드라이버 쪽 형식
     * @param pageIndex requested zero-based page / 요청한 0부터 시작하는 쪽 번호
     * @return status from the Printable contract / Printable 계약 상태
     * @throws PrinterException when PDF rendering fails / PDF 그리기 실패 시
     */
    public int print(Graphics graphics, PageFormat format, int pageIndex) throws PrinterException {
        if (pageIndex < 0 || pageIndex >= getNumberOfPages()) {
            return NO_SUCH_PAGE;
        }
        PdfCatalog.Page page = renderer.catalog().pages().get(pageIndex);
        PdfCatalog.Box crop = page.cropBox;
        Rectangle2D area = new Rectangle2D.Double(crop.left, crop.bottom, crop.right - crop.left, crop.top - crop.bottom);
        Rectangle2D placement = PdfPageRenderer.transform(page.mediaBox, page.rotation, page.userUnit)
                .createTransformedShape(area).getBounds2D();
        try {
            double zoom = PdfPageRenderer.fitRaster(page, 2, 4L * 1024 * 1024);
            BufferedImage image = renderer.render(pageIndex, zoom, Locale.getDefault(), PdfOptionalContent.Event.PRINT);
            try {
                AffineTransform mapping = AffineTransform.getTranslateInstance(placement.getX(), placement.getY());
                mapping.scale(placement.getWidth() / image.getWidth(), placement.getHeight() / image.getHeight());
                ((Graphics2D) graphics).drawImage(image, mapping, null);
            } finally {
                image.flush();
            }
            return PAGE_EXISTS;
        } catch (IOException e) {
            PrinterException failure = new PrinterException(e.getMessage());
            failure.initCause(e);
            throw failure;
        }
    }
}
