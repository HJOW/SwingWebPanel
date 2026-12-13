package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;

/** Carries PDF process channels through Java2D interpolation in ordinary ARGB planes. / 일반 ARGB 평면을 써서 PDF 프로세스 채널을 Java2D 보간에 전달한다. */
final class PdfProcessPaint {
    /** Paints in the ordinary display colour space. / 일반 표시 색 공간에서 그린다. */
    static final int DISPLAY = 0;
    /** Paints the first one or three native channels in the RGB bytes. / 처음 한 개 또는 세 개의 원래 채널을 RGB 바이트에 그린다. */
    static final int PRIMARY = 1;
    /** Paints the fourth native channel in the red byte. / 네 번째 원래 채널을 빨강 바이트에 그린다. */
    static final int BLACK = 2;
    /** Paints only intrinsic image shape, disregarding a soft opacity mask. / 소프트 불투명도 마스크를 제외한 이미지 고유 모양만 그린다. */
    static final int SHAPE = 3;

    /** Prevents creation of a process channel helper. / 프로세스 채널 도우미의 인스턴스화를 막는다. */
    private PdfProcessPaint() {
    }

    /** Resolves an indexed source to its process palette space, when available. / 색인 원본을 사용할 수 있는 프로세스 팔레트 공간으로 해석한다.
     * @param space source sample space / 원본 샘플 공간
     * @return process colour space for native sampling or null / 원래 샘플링에 사용할 프로세스 색 공간 또는 null
     */
    static PdfColorSpace processSpace(PdfColorSpace space) {
        PdfColorSpace base = space instanceof PdfIndexedColor ? ((PdfIndexedColor) space).base() : space;
        return base.blendingSpace();
    }

    /** Packs source components into one of the independent paint planes. / 원본 성분을 독립 그리기 평면 하나에 묶는다.
     * @param space sampling colour space / 샘플링 색 공간
     * @param values sampled components or palette index / 샘플 성분 또는 팔레트 색인
     * @param palette scratch storage when sampling an indexed space / 색인 공간을 샘플링할 때의 작업 공간
     * @param plane display, primary or black plane / 표시·기본·검정 평면
     * @return opaque encoded sample or no colour / 불투명 부호화 샘플 또는 색 없음
     * @throws PdfException on failed sample conversion / 샘플 변환 실패 시
     */
    static Color sample(PdfColorSpace space, double[] values, double[] palette, int plane) throws PdfException {
        if (plane == SHAPE) {
            return Color.WHITE;
        }
        if (plane == DISPLAY) {
            return space.rgb(values);
        }
        // 팔레트는 색인 값 대신 원래 프로세스 성분으로 풀어 보간한다.
        if (space instanceof PdfIndexedColor) {
            PdfIndexedColor indexed = (PdfIndexedColor) space;
            indexed.unpack(values[0], palette);
            values = palette;
            space = indexed.base();
        }
        if (plane == BLACK) {
            return new Color(PdfDeviceColor.unit(space.component(values, 3)), 0, 0);
        }
        float first = PdfDeviceColor.unit(space.component(values, 0));
        if (space.components == 1) {
            return new Color(first, 0, 0);
        }
        return new Color(first, PdfDeviceColor.unit(space.component(values, 1)), PdfDeviceColor.unit(space.component(values, 2)));
    }

    /** Allocates scratch storage for one native indexed sample. / 원래 색인 샘플 하나를 위한 작업 공간을 할당한다.
     * @param space original colour space / 원래 색 공간
     * @param plane display, primary or black plane / 표시·기본·검정 평면
     * @return indexed palette component array or null / 색인 팔레트 성분 배열 또는 null
     */
    static double[] palette(PdfColorSpace space, int plane) {
        if (plane != DISPLAY && plane != SHAPE && space instanceof PdfIndexedColor) {
            return new double[((PdfIndexedColor) space).base().components];
        }
        return null;
    }
}
