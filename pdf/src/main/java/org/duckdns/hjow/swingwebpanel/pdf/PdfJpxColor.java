package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.io.IOException;

/** Converts the enumerated color spaces carried by JPEG 2000 containers. / JPEG 2000 컨테이너가 제공하는 열거 색 공간을 변환한다. */
final class PdfJpxColor extends PdfColorSpace {
    /** Enumerated process cyan, magenta, yellow and black inks. / 열거형 프로세스 청록·자홍·노랑·검정 잉크. */
    private static final int CMYK = 12;
    /** Enumerated CIE 1976 lightness and opponent coordinates. / 열거형 CIE 1976 밝기와 반대색 좌표. */
    private static final int LAB = 14;
    /** Enumerated sRGB. / 열거형 sRGB. */
    private static final int SRGB = 16;
    /** Enumerated grey with the sRGB tone response. / sRGB 계조 응답을 쓰는 열거형 회색. */
    private static final int GREY = 17;
    /** Enumerated standard sRGB luma and chroma. / 열거형 표준 sRGB 루마 및 색차. */
    private static final int SYCC = 18;
    /** Enumerated CIECAM97s lightness and opponent coordinates. / 열거형 CIECAM97s 명도와 반대색 좌표. */
    private static final int JAB = 19;
    /** Enumerated extended sRGB from PIMA 7667. / PIMA 7667의 열거형 확장 sRGB. */
    private static final int EXTENDED_RGB = 20;
    /** Enumerated ROMM RGB from PIMA 7666. / PIMA 7666의 열거형 ROMM RGB. */
    private static final int ROMM_RGB = 21;
    /** Enumerated extended luma and chroma from PIMA 7667. / PIMA 7667의 열거형 확장 루마 및 색차. */
    private static final int EXTENDED_YCC = 24;
    /** Standard sYCC inverse coefficients in Cb, Cr order for each RGB output. / RGB 출력마다 Cb와 Cr 순서의 표준 sYCC 역계수. */
    private static final double[] STANDARD = { 0, 1.4020, -0.3441, -0.7141, 1.7720, 0 };
    /** Higher precision sYCC coefficients from IEC 61966-2-1 Annex F. / IEC 61966-2-1 부속서 F의 고정밀 sYCC 계수. */
    private static final double[] HIGH_PRECISION = { 0.000037, 1.401988, -0.344113, -0.714104, 1.771978, 0.000135 };
    /** e-sYCC inverse coefficients, including the doubled chroma magnitude. / 두 배의 색차 크기를 포함한 e-sYCC 역계수. */
    private static final double[] EXTENDED = { 0, 2.8040, -0.6882, -1.4282, 3.5440, 0.0003 };
    /** Expanded sRGB black offset after division by the nonlinear signal denominator. / 비선형 신호 분모로 나눈 확장 sRGB의 검정 오프셋. */
    private static final double EXTENDED_BLACK = 192.0 / 255;

    /** Inverse color matrix for YCC, or null for extended RGB. / YCC 역행렬 또는 확장 RGB이면 null. */
    private final double[] matrix;
    /** Source component factors for extended RGB, or neutral chroma points for YCC. / 확장 RGB의 원본 성분 배율 또는 YCC의 중립 색차값. */
    private final double[] parameters;

    /** Configures a three-component color conversion. / 세 성분 색 변환을 구성한다.
     * @param matrix YCC inverse coefficients or null for extended RGB / YCC 역계수 또는 확장 RGB이면 null
     * @param parameters extended RGB factors or YCC neutral points / 확장 RGB 배율 또는 YCC 중립값
     */
    private PdfJpxColor(double[] matrix, double[] parameters) {
        super(3);
        this.matrix = matrix;
        this.parameters = parameters;
    }

    /** Chooses an embedded color description or the PDF device fallback. / 내장 색 선언을 고르거나 PDF 장치 색으로 대체한다.
     * @param metadata validated container color declarations in priority order / 우선순위로 정리한 검증된 컨테이너 색 선언
     * @param channels ordered mapped color channels / 순서대로 매핑한 색 채널
     * @return applicable color conversion / 적용할 색 변환
     * @throws IOException if interrupted or a fallback for this channel count is undefined / 작업이 중단되거나 이 채널 수의 대체가 정의되지 않았을 때
     */
    static PdfColorSpace choose(PdfJpxMetadata metadata, PdfJpxChannels.Channel[] channels) throws IOException {
        // 우선순위와 근사 등급 순으로 지원하는 첫 선언을 선택한다.
        for (PdfJpxMetadata.ColorSpec declaration : metadata.colors) {
            PdfInput.checkInterrupted();
            PdfColorSpace choice;
            if (declaration.method == 2 || declaration.method == 3) {
                choice = PdfJpxIcc.read(declaration.payload, declaration.method == 2, channels.length);
            } else {
                choice = enumerated(declaration, channels);
            }
            if (choice != null) {
                return choice;
            }
        }
        switch (channels.length) {
            case 1: return PdfDeviceColor.GRAY;
            case 3: return PdfDeviceColor.RGB;
            case 4: return PdfDeviceColor.CMYK;
            default:
                throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF JPEG 2000 colour space");
        }
    }

    /** Resolves an enumerated color candidate with its native sample precision. / 원래 샘플 정밀도로 열거 색 후보를 해석한다.
     * @param declaration container color method and enumeration / 컨테이너의 색 방식과 열거값
     * @param channels ordered mapped color channels / 순서대로 매핑한 색 채널
     * @return corresponding conversion or null when this candidate is unsupported / 해당 변환 또는 미지원 후보이면 null
     * @throws PdfException when a supported candidate's parameters cannot be read / 지원하는 후보의 매개변수를 읽을 수 없을 때
     */
    static PdfColorSpace enumerated(PdfJpxMetadata.ColorSpec declaration, PdfJpxChannels.Channel[] channels) throws PdfException {
        int code = declaration.enumeration;
        if (declaration.method != 1 || code != LAB && code != JAB && declaration.payload.remaining() != 0) {
            return null;
        }
        if (code == GREY) {
            return channels.length == 1 ? PdfDeviceColor.GRAY : null;
        }
        if (code == CMYK) {
            return channels.length == 4 ? PdfDeviceColor.CMYK : null;
        }
        if (channels.length != 3) {
            return null;
        }
        switch (code) {
            case SRGB:
                return PdfDeviceColor.RGB;
            case SYCC:
            case EXTENDED_YCC:
                return ycc(code, channels);
            case EXTENDED_RGB:
                return extendedRgb(channels);
            case ROMM_RGB:
                return PdfJpxRommColor.INSTANCE;
            case LAB:
                return PdfJpxLab.read(declaration.payload.copy(), channels);
            case JAB:
                return PdfJpxJab.read(declaration.payload.copy(), channels);
            default:
                return null;
        }
    }

    /** Determines the YCC chroma centers at their original precision and sign. / 원래 정밀도와 부호로 YCC 색차 중심을 결정한다.
     * @param code enumerated sYCC or e-sYCC code / 열거 sYCC 또는 e-sYCC 부호
     * @param channels mapped luma and chroma channels / 매핑한 루마와 색차 채널
     * @return configured YCC color conversion / 구성한 YCC 색 변환
     */
    private static PdfJpxColor ycc(int code, PdfJpxChannels.Channel[] channels) {
        int precision = 0;
        double[] centers = new double[3];
        // 부호 채널의 중립은 0이고 비부호 색차는 정밀도의 중앙 부호값이다.
        for (int c = 0; c < channels.length; c++) {
            PdfJpxChannels.Channel channel = channels[c];
            precision = Math.max(precision, channel.precision);
            centers[c] = channel.fraction(channel.signed ? 0 : 1L << (channel.precision - 1));
        }
        double[] conversion = code == EXTENDED_YCC ? EXTENDED : precision > 8 ? HIGH_PRECISION : STANDARD;
        return new PdfJpxColor(conversion, centers);
    }

    /** Removes PIMA's unsigned offset and obtains nonlinear sRGB signals. / PIMA가 지정한 부호 없는 오프셋을 제거하고 비선형 sRGB 신호를 얻는다.
     * @param channels mapped red, green and blue data / 매핑한 빨강·초록·파랑 데이터
     * @return conversion or null for an unsupported sample representation / 변환 또는 지원하지 않는 샘플 표현이면 null
     */
    private static PdfJpxColor extendedRgb(PdfJpxChannels.Channel[] channels) {
        double[] factors = new double[3];
        // PIMA 7667의 10·12·16비트 정수마다 규격 신호 분모를 구한다.
        for (int c = 0; c < channels.length; c++) {
            PdfJpxChannels.Channel channel = channels[c];
            int bits = channel.precision;
            if (channel.signed || (bits != 10 && bits != 12 && bits != 16)) {
                return null;
            }
            factors[c] = channel.maximum / (255.0 * (1 << (bits - 9)));
        }
        return new PdfJpxColor(null, factors);
    }

    /** Converts unit-normalized container samples to Java2D display sRGB. / 단위 구간으로 정규화한 컨테이너 샘플을 Java2D 표시 sRGB로 변환한다.
     * @param values samples normalized from each channel's native interval / 성분마다 원래 구간에서 정규화한 샘플
     * @return RGB clipped to the display gamut / 표시 색역 범위로 제한한 RGB
     */
    Color rgb(double[] values) {
        double first = component(values, 0);
        double second = component(values, 1);
        double third = component(values, 2);
        if (matrix == null) {
            return display(first * parameters[0] - EXTENDED_BLACK, second * parameters[1] - EXTENDED_BLACK,
                    third * parameters[2] - EXTENDED_BLACK);
        }
        double cb = second - parameters[1];
        double cr = third - parameters[2];
        return display(first + matrix[0] * cb + matrix[1] * cr,
                first + matrix[2] * cb + matrix[3] * cr, first + matrix[4] * cb + matrix[5] * cr);
    }

    /** Produces an opaque sRGB color after display gamut clipping. / 표시 색역 제한을 적용해 불투명 sRGB 색을 만든다.
     * @param red red nonlinear signal / 빨강 비선형 신호
     * @param green green nonlinear signal / 초록 비선형 신호
     * @param blue blue nonlinear signal / 파랑 비선형 신호
     * @return opaque display color / 불투명 표시 색
     */
    private static Color display(double red, double green, double blue) {
        return new Color(PdfDeviceColor.unit(red), PdfDeviceColor.unit(green), PdfDeviceColor.unit(blue));
    }
}
