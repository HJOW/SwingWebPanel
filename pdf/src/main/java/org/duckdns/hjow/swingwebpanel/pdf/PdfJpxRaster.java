package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxChannels.Channel;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxChannels.OpacityAssociation;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxGeometry.Bounds;

/** Maps independent native JPEG 2000 channels to the PDF image rectangle. / 독립적인 원래 JPEG 2000 채널을 PDF 이미지 사각형에 대응한다. */
final class PdfJpxRaster {
    /** Channel definitions and sample accessors before PDF color interpretation. / PDF 색 해석 전의 채널 정의와 샘플 접근 정보. */
    final PdfJpxChannels channels;
    /** Enabled JPEG 2000 opacity channel, or null when none is supplied or requested. / 적용할 JPEG 2000 불투명도 채널, 없거나 요청하지 않으면 null. */
    final Channel alpha;
    /** Whether the stored color samples need to be divided by opacity. / 보관한 색 샘플을 불투명도로 나눠야 하는지 여부. */
    private final boolean premultiplied;
    /** Physical image bounds on the JPEG 2000 reference grid. / JPEG 2000 기준 격자의 실제 이미지 경계. */
    private final Bounds bounds;

    /** Connects decoded sample planes to the container's channel mappings. / 디코딩한 샘플 평면에 컨테이너 채널 매핑을 연결한다.
     * @param image decoded sample planes / 디코딩한 샘플 평면
     * @param metadata validated palette and channel metadata / 검증한 팔레트와 채널 메타데이터
     * @param maskMode PDF SMaskInData selector / PDF SMaskInData 선택값
     * @param offset PDF operator position / PDF 연산자 위치
     * @throws PdfException if the channel layout is invalid / 채널 배치가 올바르지 않을 때
     */
    PdfJpxRaster(PdfJpxImage image, PdfJpxMetadata metadata, int maskMode, long offset) throws PdfException {
        bounds = image.geometry.image;
        channels = new PdfJpxChannels(image, metadata);
        OpacityAssociation opacity = maskMode == 0 ? null : channels.wholeOpacity();
        if (maskMode != 0 && opacity == null) {
            throw PdfLexer.error("Missing PDF JPEG 2000 opacity channel for SMaskInData", offset);
        }
        alpha = opacity == null ? null : opacity.channel;
        premultiplied = opacity != null && (maskMode == 2 || opacity.premultiplied);
    }

    /** Converts one sampled JPX raster to sRGB using the PDF color choice. / PDF가 선택한 색 해석으로 JPX 샘플 래스터를 sRGB로 바꾼다.
     * @param space effective embedded or PDF image color space / 적용하는 내장 또는 PDF 이미지 색 공간
     * @param colorKey optional inclusive native sample ranges / 선택 원래 샘플 포함 범위
     * @param matte optional external soft-mask matte used to restore original colors / 원래 색을 복원하는 선택 외부 소프트 마스크 배경색
     * @param plane display, primary, black or intrinsic shape plane / 표시·기본·검정 또는 고유 모양 평면
     * @return opaque or transparent raster, depending on the color space / 색 공간에 따라 불투명 또는 투명한 래스터
     * @throws IOException when a sample conversion fails or rendering stops / 샘플 변환 실패 또는 렌더링 중단 시
     */
    BufferedImage render(PdfColorSpace space, long[] colorKey, PdfImage.Matte matte, int plane) throws IOException {
        int width = bounds.width();
        int height = bounds.height();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        double[] values = new double[space.components];
        PdfIndexedColor indexed = space instanceof PdfIndexedColor ? (PdfIndexedColor) space : null;
        PdfColorSpace base = indexed == null ? null : indexed.base();
        double[] paletteValues = premultiplied && base != null ? new double[base.components] : null;
        double[] palette = PdfProcessPaint.palette(space, plane);
        // 이미지 내 좌표에 JPEG 2000 기준 격자의 원점을 더한다.
        for (int y = 0; y < height; y++) {
            PdfInput.checkInterrupted();
            int row = width * y;
            // 원래 정밀도 샘플을 읽어 결과 래스터에 표시 색을 기록한다.
            for (int x = 0; x < width; x++) {
                int rx = bounds.left + x;
                int ry = bounds.top + y;
                double opacity = alpha == null || plane == PdfProcessPaint.SHAPE ? 1 : alpha.fraction(alpha.sample(rx, ry));
                if (opacity == 0 || channels.matchesChromaKey(rx, ry)) {
                    continue;
                }
                boolean keyed = colorKey != null;
                // 색 공간이 Indexed이면 샘플 숫자를 색인으로 사용하고 나머지는 성분 범위에 대응한다.
                for (int c = 0; c < values.length; c++) {
                    Channel channel = channels.colors[c];
                    long nativeValue = channel.sample(rx, ry);
                    if (keyed && (nativeValue < colorKey[2 * c] || nativeValue > colorKey[2 * c + 1])) {
                        keyed = false;
                    }
                    if (indexed != null) {
                        values[c] = nativeValue;
                    } else {
                        // 사전 곱셈은 부호 이동이나 PDF 색 범위로 바꾸기 전에 원래 샘플에서 복원한다.
                        double sample = premultiplied ? nativeValue / opacity : nativeValue;
                        double fraction = PdfFunction.clamp((sample - channel.minimum) / (channel.maximum - channel.minimum), 0, 1);
                        double low = space.ranges[c * 2];
                        values[c] = low + fraction * (space.ranges[c * 2 + 1] - low);
                    }
                }
                if (keyed) {
                    continue;
                }
                if (plane == PdfProcessPaint.SHAPE) {
                    pixels[row + x] = 0xFFFFFFFF;
                    continue;
                }
                if (matte != null) {
                    matte.restore(values, x, y);
                }
                Color color;
                if (paletteValues != null) {
                    indexed.unpack(values[0], paletteValues);
                    // 팔레트의 성분을 복원한다. 색인은 표를 선택하는 값이다.
                    for (int c = 0; c < paletteValues.length; c++) {
                        double low = base.ranges[c * 2];
                        paletteValues[c] = low + (paletteValues[c] - low) / opacity;
                    }
                    color = PdfProcessPaint.sample(base, paletteValues, null, plane);
                } else {
                    color = PdfProcessPaint.sample(space, values, palette, plane);
                }
                if (color != null) {
                    int coverage = (int) Math.round(opacity * color.getAlpha());
                    pixels[row + x] = coverage << 24 | color.getRGB() & 0x00ffffff;
                }
            }
        }
        return image;
    }

    /** Packs an already validated single-bit channel for the shared PDF stencil paths. / 공유 PDF 스텐실 경로에 맞춰 검증된 1비트 채널을 압축한다.
     * @param rowBytes scanline stride including pad bits / 채움 비트를 포함한 행 길이
     * @return high-bit-first samples with each row padded separately / 행을 따로 채운 상위 비트 우선 샘플
     * @throws IOException on cancellation / 작업 중단 시
     */
    byte[] stencil(int rowBytes) throws IOException {
        Channel channel = channels.colors[0];
        byte[] packed = new byte[rowBytes * bounds.height()];
        // 각 행에서 첫 화소를 상위 비트에 대응한다.
        for (int y = 0; y < bounds.height(); y++) {
            PdfInput.checkInterrupted();
            int row = y * rowBytes;
            // 원래 비트에 부호가 있더라도 PDF 스텐실 값은 0 또는 1이다.
            for (int x = 0; x < bounds.width(); x++) {
                if (channel.sample(bounds.left + x, bounds.top + y) != channel.minimum) {
                    packed[row + (x >>> 3)] |= 128 >>> (x & 7);
                }
            }
        }
        return packed;
    }

    /** Reads a one-channel image's unconverted soft-mask value. / 한 채널 이미지의 색 변환 전 소프트 마스크 값을 읽는다.
     * @param x column relative to the image rectangle / 이미지 사각형에 상대적인 열
     * @param y row relative to the image rectangle / 이미지 사각형에 상대적인 행
     * @return unit opacity / 단위 구간 불투명도
     */
    double opacity(int x, int y) {
        int rx = bounds.left + x;
        int ry = bounds.top + y;
        if (channels.matchesChromaKey(rx, ry)) {
            return 0;
        }
        Channel gray = channels.colors[0];
        return gray.fraction(gray.sample(rx, ry));
    }
}
