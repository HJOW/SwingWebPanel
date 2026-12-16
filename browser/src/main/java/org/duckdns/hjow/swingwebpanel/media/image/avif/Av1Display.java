package org.duckdns.hjow.swingwebpanel.media.image.avif;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Converts decoded AV1 picture samples for both WebM and AVIF. / WebM과 AVIF에서 복호한 AV1 화면 표본을 변환한다. */
final class Av1Display {
    /** Prevents construction of the color utility. / 색 변환 유틸리티의 인스턴스 생성을 막는다. */
    private Av1Display() {
    }

    /**
     * Converts an AV1 picture from the coded color space to straight sRGB pixels.
     * <p>
     * AV1 화면을 부호화 색 공간에서 알파를 미리 곱하지 않은 sRGB 화소로 변환한다.
     * @param picture luma and chroma planes / 휘도와 색차 평면
     * @param alpha optional alpha plane / 선택적 알파 평면
     * @param premultiplied whether color samples are premultiplied / 색에 알파가 미리 곱해졌는지 여부
     * @return the sRGB pixels / sRGB 화소
     * @throws MediaException if the color format is unsupported / 색상 형식이 미지원이면
     */
    static int[] toDisplayPixels(Av1Picture picture, Av1Picture alpha, boolean premultiplied) throws MediaException {
        int[] argb = AvifColor.toArgb(picture, alpha, premultiplied);
        colorProfile(picture).convert(argb);
        return argb;
    }

    /**
     * Chooses the conversion of the samples of a picture to sRGB: the embedded ICC profile if there is one that can be used (matrix/TRC and
     * gray profiles), else the colour primaries and transfer characteristics of the <code>nclx</code> property or of the AV1 sequence header
     * (unspecified values are sRGB). A gray profile only fits a monochrome picture.
     * <p>
     * 화면의 샘플을 sRGB 로 바꾸는 변환을 고른다: 쓸 수 있는 내장 ICC 프로파일(행렬/TRC 와 회색조 프로파일)이 있으면 그것, 아니면 <code>nclx</code>
     * 속성이나 AV1 시퀀스 헤더의 색 원색과 전달 특성(지정되지 않은 값은 sRGB). 회색조 프로파일은 단색 화면에만 맞는다.
     *
     * @param pic the picture / 화면
     * @return the conversion, never null / 변환. null 이 아님
     */
    static ColorProfile colorProfile(Av1Picture pic) {
        ColorProfile p = pic.iccProfile == null ? null : ColorProfile.fromIcc(pic.iccProfile);
        if (p == null) {
            p = ColorProfile.fromCicp(pic.colorPrimaries, pic.transferCharacteristics);
        }
        return p == null ? ColorProfile.SRGB : p.forImage(pic.numPlanes == 1);
    }

}
