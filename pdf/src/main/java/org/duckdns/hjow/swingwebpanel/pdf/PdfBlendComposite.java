package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.CompositeContext;
import java.awt.RenderingHints;
import java.awt.image.ColorModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.IOException;

/** Applies PDF blend modes to Java2D raster fragments with their original alpha. / Java2D 래스터 조각의 원래 알파와 함께 PDF 혼합 모드를 적용한다. */
final class PdfBlendComposite implements Composite {
    /** Current PDF blend function. / 현재 PDF 혼합 함수. */
    private final PdfBlendMode mode;
    /** Constant opacity for this drawing operation. / 이 그리기 연산의 상수 불투명도. */
    private final float opacity;
    /** Page work allowance shared with images and other raster operations. / 이미지 및 다른 래스터 연산과 공유하는 쪽 작업 한도. */
    private final PdfContent content;
    /** PDF source location for reporting exhausted work. / 작업 한도 초과를 보고할 PDF 원본 위치. */
    private final long offset;

    /** Creates a Java2D composite for the selected PDF blend function. / 선택한 PDF 혼합 함수의 Java2D 합성기를 만든다.
     * @param mode selected blend function / 선택한 혼합 함수
     * @param opacity constant opacity / 상수 불투명도
     * @param content shared page budget / 공유 쪽 한도
     * @param offset PDF source position / PDF 원본 위치
     */
    private PdfBlendComposite(PdfBlendMode mode, float opacity, PdfContent content, long offset) {
        this.mode = mode;
        this.opacity = opacity;
        this.content = content;
        this.offset = offset;
    }

    /** Selects PDF-aware raster compositing or the ordinary Java2D source-over fast path. / PDF 래스터 합성 또는 일반 Java2D 소스 우선 경로를 선택한다.
     * @param mode selected blend function / 선택한 혼합 함수
     * @param opacity constant opacity / 상수 불투명도
     * @param content shared page budget / 공유 쪽 한도
     * @param offset PDF source position / PDF 원본 위치
     * @return compatible Java2D composite / 호환 Java2D 합성기
     */
    static Composite create(PdfBlendMode mode, float opacity, PdfContent content, long offset) {
        return mode == PdfBlendMode.NORMAL ? AlphaComposite.getInstance(AlphaComposite.SRC_OVER, opacity)
                : new PdfBlendComposite(mode, opacity, content, offset);
    }

    /** Creates a context for the raster formats chosen by Java2D. / Java2D가 선택한 래스터 형식으로 문맥을 만든다.
     * @param source model of the source pixels / 원본 화소 모델
     * @param destination model of the destination pixels / 대상 화소 모델
     * @param hints Java2D rendering hints / Java2D 렌더링 힌트
     * @return composite context honoring both raster formats / 두 래스터 형식을 반영하는 합성 문맥
     */
    public CompositeContext createContext(ColorModel source, ColorModel destination, RenderingHints hints) {
        return new Context(source, destination);
    }

    /** Converts source and destination colours between their stored models and straight RGB. / 원본과 대상의 저장 색 모델을 비사전 곱 RGB와 상호 변환한다. */
    private final class Context implements CompositeContext {
        /** Color model reading the source raster. / 원본 래스터를 읽는 색 모델. */
        private final ColorModel source;
        /** Color model reading and writing destination pixels. / 대상 화소를 읽고 쓰는 색 모델. */
        private final ColorModel target;
        /** Source RGB scratch components. / 원본 RGB 작업 성분. */
        private final double[] front = new double[3];
        /** Backdrop RGB scratch components. / 배경 RGB 작업 성분. */
        private final double[] back = new double[3];
        /** Result RGB scratch components. / 결과 RGB 작업 성분. */
        private final double[] result = new double[3];

        /** Records the raster models supplied by Java2D. / Java2D가 제공하는 래스터 모델을 기록한다.
         * @param source source model / 원본 모델
         * @param target destination model / 대상 모델
         */
        Context(ColorModel source, ColorModel target) {
            this.source = source;
            this.target = target;
        }

        /** Works entirely in caller-owned raster data. / 호출자 소유의 래스터 데이터만 사용한다. */
        public void dispose() {
        }

        /** Blends the two equally positioned raster sections using their actual raster coordinates. / 실제 래스터 좌표를 사용해 대응하는 두 구간을 혼합한다.
         * @param foreground source pixels in the source colour model / 원본 색 모델의 원본 화소
         * @param background current destination pixels / 현재 대상 화소
         * @param output target raster for the composited samples / 합성 샘플을 기록할 대상 래스터
         */
        public void compose(Raster foreground, Raster background, WritableRaster output) {
            int width = output.getWidth();
            int height = output.getHeight();
            try {
                content.chargeImage(3L * width * height, offset);
                composeRows(foreground, background, output, width, height);
            } catch (IOException failure) {
                throw new Abort(failure);
            }
        }

        /** Blends rows with reusable sample elements to avoid per-pixel allocation. / 화소마다 할당하지 않도록 샘플 요소를 재사용하면서 행을 혼합한다.
         * @param foreground source raster / 원본 래스터
         * @param background backdrop raster / 배경 래스터
         * @param output writable destination / 기록할 대상
         * @param width intersecting width / 교차 너비
         * @param height intersecting height / 교차 높이
         * @throws IOException on cancellation / 작업 중단 시
         */
        private void composeRows(Raster foreground, Raster background, WritableRaster output, int width, int height) throws IOException {
            Object sourcePixel = null;
            Object backdropPixel = null;
            Object resultPixel = null;
            int sx = foreground.getMinX();
            int sy = foreground.getMinY();
            int bx = background.getMinX();
            int by = background.getMinY();
            int ox = output.getMinX();
            int oy = output.getMinY();
            // 출력의 각 행을 처리하기 전에 취소 상태를 확인한다.
            for (int y = 0; y < height; y++) {
                PdfInput.checkInterrupted();
                // 래스터별로 원점이 달라도 같은 상대 위치의 화소를 합성한다.
                for (int x = 0; x < width; x++) {
                    sourcePixel = foreground.getDataElements(sx + x, sy + y, sourcePixel);
                    backdropPixel = background.getDataElements(bx + x, by + y, backdropPixel);
                    int argb = source.getRGB(sourcePixel);
                    double alpha = (argb >>> 24) * (opacity / 255.0);
                    if (alpha == 0) {
                        output.setDataElements(ox + x, oy + y, backdropPixel);
                        continue;
                    }
                    int base = target.getRGB(backdropPixel);
                    unpack(argb, front);
                    unpack(base, back);
                    double combinedAlpha = mode.composite(back, front, (base >>> 24) / 255.0, alpha, false, result);
                    int value = pack(combinedAlpha, result);
                    resultPixel = target.getDataElements(value, resultPixel);
                    output.setDataElements(ox + x, oy + y, resultPixel);
                }
            }
        }
    }

    /** Unpacks straight sRGB components from Java's default integer colour representation. / Java 기본 정수 색 표현의 비사전 곱 sRGB 성분을 푼다.
     * @param argb packed ARGB integer / 압축 ARGB 정수
     * @param rgb writable normalized colour components / 기록할 정규화 색 성분
     */
    static void unpack(int argb, double[] rgb) {
        rgb[0] = (argb >>> 16 & 255) / 255.0;
        rgb[1] = (argb >>> 8 & 255) / 255.0;
        rgb[2] = (argb & 255) / 255.0;
    }

    /** Packs straight sRGB components and alpha into Java's default integer colour representation. / 비사전 곱 sRGB와 알파를 Java 기본 정수 색 표현으로 압축한다.
     * @param alpha normalized opacity / 정규화한 불투명도
     * @param rgb normalized red, green and blue / 정규화한 빨강·초록·파랑
     * @return packed ARGB integer / 압축 ARGB 정수
     */
    static int pack(double alpha, double[] rgb) {
        return octet(alpha) << 24 | octet(rgb[0]) << 16 | octet(rgb[1]) << 8 | octet(rgb[2]);
    }

    /** Rounds a normalized component to its nearest byte. / 정규화 성분을 가장 가까운 바이트로 반올림한다.
     * @param value alpha or colour component / 알파 또는 색 성분
     * @return eight-bit summary of the component / 성분의 8비트 값
     */
    private static int octet(double value) {
        return (int) Math.round(255 * Math.max(0, Math.min(1, value)));
    }

    /** Carries a checked PDF exception through Java2D's synchronous composite callback. / Java2D의 동기 합성 콜백을 통해 PDF 검사 예외를 전달한다. */
    static final class Abort extends RuntimeException {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;
        /** Original cancellation or work-budget exception. / 원래 중단 또는 작업 한도 예외. */
        final IOException failure;

        /** Keeps the original checked error for the PDF page renderer. / PDF 쪽 렌더러가 받을 원래 검사 예외를 보관한다.
         * @param failure original checked exception / 원래 검사 예외
         */
        Abort(IOException failure) {
            super(failure);
            this.failure = failure;
        }
    }
}
