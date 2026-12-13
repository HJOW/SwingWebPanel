package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Compares embedded JPEG 2000 color conversions with standard sample values. / 내장 JPEG 2000 색 변환을 규격 샘플 값과 비교한다. */
public final class PdfJpxColorTest {
    /** Reversible coding and quantization for the small test images. / 작은 시험 영상의 가역 부호화와 양자화 마커. */
    private static final String CODING = "ff52000c00000001000004040001ff5c00044040";

    /** Creates the embedded color tests. / 내장 색 시험을 만든다. */
    public PdfJpxColorTest() {
    }

    /** Checks ordinary sRGB, grey and both luma-chroma representations. / 일반 sRGB, 회색과 두 루마·색차 표현을 확인한다.
     * @throws IOException if the sample planes or color box cannot be built / 샘플 평면 또는 색 상자를 만들 수 없을 때
     */
    public void testSrgbGreyAndSrgbBasedLumaChroma() throws IOException {
        PdfJpxChannels.Channel[] gray = channels(1, new int[][] { { 7, 1, 1 } }, "00");
        checkRgb(color(17, gray).rgb(fractions(gray, 127)), 127, 127, 127, "sRGB gray");
        PdfJpxChannels.Channel[] rgb = channels(1, new int[][] { { 7, 1, 1 }, { 7, 1, 1 }, { 7, 1, 1 } }, "000000");
        checkRgb(color(16, rgb).rgb(fractions(rgb, 30, 100, 220)), 30, 100, 220, "sRGB primaries are already in display form");
        checkRgb(color(18, rgb).rgb(fractions(rgb, 100, 90, 150)), 131, 97, 33, "IEC sYCC Annex F inverse");
        checkRgb(color(24, rgb).rgb(fractions(rgb, 100, 90, 150)), 162, 95, 0, "PIMA e-sYCC inverse with stronger chroma");
        checkRgb(color(24, rgb).rgb(fractions(rgb, 178, 128, 128)), 178, 178, 178, "chroma-neutral e-sYCC");
        Check.isTrue(color(16, gray) == null, "sRGB candidate must match three channels");
    }

    /** Converts signed chroma and reads subsampled channels at each reference pixel. / 부호 있는 색차를 변환하고 기준 화소마다 축소 표본 채널을 읽는다.
     * @throws IOException if the sample planes or color box cannot be built / 샘플 평면 또는 색 상자를 만들 수 없을 때
     */
    public void testSignedAndSubsampledChroma() throws IOException {
        PdfJpxChannels.Channel[] signed = channels(1, new int[][] { { 7, 1, 1 }, { 0x87, 1, 1 }, { 0x87, 1, 1 } }, "000000");
        checkRgb(color(18, signed).rgb(fractions(signed, 140, 55, -30)), 98, 142, 237, "signed chroma has a zero center");
        PdfJpxChannels.Channel[] subsampled = channels(4, new int[][] { { 7, 1, 1 }, { 7, 2, 1 }, { 7, 1, 1 } },
                "00cfb40c09745700");
        PdfColorSpace ycc = color(18, subsampled);
        // 가로 두 화소마다 축소 표본 색차 한 개를 사용한다.
        for (int x = 0; x < 4; x++) {
            Color pixel = ycc.rgb(fractions(subsampled, subsampled[0].sample(x, 0), subsampled[1].sample(x, 0),
                    subsampled[2].sample(x, 0)));
            if (x < 2) {
                checkRgb(pixel, 128, 162, 0, "first native chroma sample");
            } else {
                checkRgb(pixel, 128, 96, 255, "second native chroma sample");
            }
        }
    }

    /** Checks PIMA 7667's black, white and gray neutral samples across three bit depths. / 세 비트 깊이에서 PIMA 7667 검정·흰색·회색 중립 샘플을 확인한다.
     * @throws IOException if the sample planes or color box cannot be built / 샘플 평면 또는 색 상자를 만들 수 없을 때
     */
    public void testExtendedSrgbQuantization() throws IOException {
        PdfJpxChannels.Channel[] rgb = channels(1, new int[][] { { 9, 1, 1 }, { 11, 1, 1 }, { 15, 1, 1 } }, "000000");
        PdfColorSpace extended = color(20, rgb);
        checkRgb(extended.rgb(fractions(rgb, 384, 1536, 24576)), 0, 0, 0, "extended black at three precisions");
        checkRgb(extended.rgb(fractions(rgb, 894, 3576, 57216)), 255, 255, 255, "extended white at three precisions");
        checkRgb(extended.rgb(fractions(rgb, 594, 2376, 38023)), 105, 105, 105, "extended gray at three precisions");
        checkRgb(extended.rgb(fractions(rgb, 0, 4095, 38023)), 0, 255, 105, "out-of-gamut extended values clip for display");
    }

    /** Checks CIELab range and offset conversions with implicit and explicit illuminants. / 암묵 및 명시 조명체에서 CIELab 범위와 오프셋 변환을 확인한다.
     * @throws IOException if the sample planes or color box cannot be built / 샘플 평면 또는 색 상자를 만들 수 없을 때
     */
    public void testLabDefaultAndExplicitEncoding() throws IOException {
        PdfJpxChannels.Channel[] lab = channels(1, new int[][] { { 7, 1, 1 }, { 7, 1, 1 }, { 7, 1, 1 } }, "000000");
        PdfColorSpace d50 = color(14, lab);
        checkRgb(d50.rgb(fractions(lab, 0, 128, 96)), 0, 0, 0, "neutral black has unequal a-star and b-star offsets");
        checkRgb(d50.rgb(fractions(lab, 128, 128, 96)), 119, 119, 119, "D50 neutral at half lightness");
        checkRgb(d50.rgb(fractions(lab, 130, 167, 120)), 169, 103, 91, "D50 CIELab chromatic sample");
        String ranges = "000000640000000000000100000000800000010000000080";
        double[] raw = fractions(lab, 120, 160, 135);
        PdfColorSpace d65 = color(14, lab, ranges + "00443635");
        checkRgb(d65.rgb(raw), 164, 89, 101, "D65 explicit offsets and ranges");
        Color planck = color(14, lab, ranges + "43541d4c").rgb(raw);
        Check.near(166, planck.getRed(), 1, "7500 K reference red from CIE tabulated observer");
        Check.near(88, planck.getGreen(), 1, "7500 K reference green from CIE tabulated observer");
        Check.near(101, planck.getBlue(), 1, "7500 K reference blue from CIE tabulated observer");
        Check.isTrue(color(14, lab, ranges + "00000000") == null, "unrecognized illuminant leaves other candidates available");
    }

    /** Checks a ROMM RGB tone curve and the process CMYK samples. / ROMM RGB 계조 곡선과 프로세스 CMYK 샘플을 확인한다.
     * @throws IOException if the sample planes or color box cannot be built / 샘플 평면 또는 색 상자를 만들 수 없을 때
     */
    public void testRommAndCmyk() throws IOException {
        PdfJpxChannels.Channel[] rgb = channels(1, new int[][] { { 7, 1, 1 }, { 7, 1, 1 }, { 7, 1, 1 } }, "000000");
        PdfColorSpace romm = color(21, rgb);
        checkRgb(romm.rgb(fractions(rgb, 124, 90, 85)), 170, 99, 103, "ROMM sample with D50 white conversion");
        checkRgb(romm.rgb(fractions(rgb, 5, 5, 5)), 4, 4, 4, "linear ROMM toe sample");
        checkRgb(romm.rgb(fractions(rgb, 255, 255, 255)), 255, 255, 255, "ROMM white adapts to sRGB white");
        PdfJpxChannels.Channel[] cmyk = channels(1,
                new int[][] { { 7, 1, 1 }, { 7, 1, 1 }, { 7, 1, 1 }, { 7, 1, 1 } }, "00000000");
        checkRgb(color(12, cmyk).rgb(fractions(cmyk, 64, 128, 192, 32)), 159, 95, 31, "process inks use CMYK display conversion");
    }

    /** Compares the CIECAM97s inverse against the CIE worked example. / CIE의 계산 예와 CIECAM97s 역변환을 비교한다. */
    public void testCiecam97sPublishedExample() {
        PdfJpxJab.Viewing caseOne = new PdfJpxJab.Viewing(new double[] { 0.9505, 1, 1.0888 }, 318.31, 0.20);
        double hue = Math.toRadians(219.4);
        double[] neutral = caseOne.inverse(42.44, 0.47 * Math.cos(hue), 0.47 * Math.sin(hue));
        Check.near(0.1901, neutral[0], 0.0002, "case one X");
        Check.near(0.2000, neutral[1], 0.0002, "case one Y");
        Check.near(0.2178, neutral[2], 0.0002, "case one Z");
        PdfJpxJab.Viewing caseTwo = new PdfJpxJab.Viewing(new double[] { 0.9505, 1, 1.0888 }, 31.83, 0.20);
        hue = Math.toRadians(19.35);
        double[] color = caseTwo.inverse(65.27, 61.97 * Math.cos(hue), 61.97 * Math.sin(hue));
        Check.near(0.5706, color[0], 0.0002, "case two X");
        Check.near(0.4306, color[1], 0.0002, "case two Y");
        Check.near(0.3196, color[2], 0.0002, "case two Z");
    }

    /** Checks default and explicit CIEJab encoding and several opponent hues. / CIEJab의 기본·명시 부호화와 여러 반대색 영역을 확인한다.
     * @throws IOException if the sample planes or color box cannot be built / 샘플 평면 또는 색 상자를 만들 수 없을 때
     */
    public void testJabEncodedColors() throws IOException {
        PdfJpxChannels.Channel[] unsigned = channels(1,
                new int[][] { { 15, 1, 1 }, { 15, 1, 1 }, { 15, 1, 1 } }, "000000");
        PdfColorSpace jab = color(19, unsigned);
        checkRgb(jab.rgb(fractions(unsigned, 24365, 31533, 32030)), 120, 120, 120, "neutral appearance through reference conditions");
        checkRgb(jab.rgb(fractions(unsigned, 21511, 52784, 34923)), 180, 55, 95, "red CIEJab sample");
        checkRgb(jab.rgb(fractions(unsigned, 29930, 22480, 19641)), 40, 155, 200, "cyan CIEJab sample");
        checkRgb(jab.rgb(fractions(unsigned, 57349, 29325, 47487)), 240, 235, 100, "yellow CIEJab sample");
        PdfJpxChannels.Channel[] signed = channels(1,
                new int[][] { { 15, 1, 1 }, { 143, 1, 1 }, { 143, 1, 1 } }, "000000");
        PdfColorSpace explicit = color(19, signed, "0000006400000000000000ff00000000000000ff00000000");
        checkRgb(explicit.rgb(fractions(signed, 21511, 20016, 2155)), 180, 55, 95, "signed explicit color axes");
    }

    /** Chooses a higher supported ICC candidate and bypasses malformed profiles. / 우선순위가 높은 지원 ICC 후보를 선택하고 손상 프로파일을 건너뛴다.
     * @throws IOException when profiles or sample fixtures cannot be read / 프로파일 또는 샘플 시험 자료를 읽을 수 없을 때
     */
    public void testIccSelectionAndFallback() throws IOException {
        byte[] linear = ICC_Profile.getInstance(ColorSpace.CS_LINEAR_RGB).getData();
        byte[] malformed = linear.clone();
        malformed[36] = 0;
        PdfJpxChannels.Channel[] rgb = channels(1, new int[][] { { 15, 1, 1 }, { 15, 1, 1 }, { 15, 1, 1 } }, "000000");
        PdfJpxMetadata candidates = new PdfJpxMetadata();
        candidates.read(PdfJpxContainer.code("colr"), new PdfJpxCursor(new byte[] { 1, 1, 1, 0, 0, 0, 16 }));
        addProfile(candidates, 3, 10, 1, malformed);
        addProfile(candidates, 2, 5, 1, linear);
        candidates.validate(3);
        PdfColorSpace chosen = PdfJpxColor.choose(candidates, rgb);
        Check.isTrue(chosen instanceof PdfJpxIcc, "usable restricted profile follows a damaged preferred ICC profile");
        Color mid = chosen.rgb(fractions(rgb, 32768, 32768, 32768));
        Check.near(188, mid.getRed(), 1, "linear profile conversion uses full input precision");
        Check.near(mid.getRed(), mid.getBlue(), 1, "linear profile preserves a neutral RGB input");
        PdfJpxMetadata rebuilt = new PdfJpxMetadata();
        byte[] gray = ICC_Profile.getInstance(ColorSpace.CS_GRAY).getData();
        addProfile(rebuilt, 3, 10, 1, gray);
        rebuilt.read(PdfJpxContainer.code("colr"), new PdfJpxCursor(new byte[] { 1, 0, 1, 0, 0, 0, 18 }));
        rebuilt.validate(3);
        PdfColorSpace ycc = PdfJpxColor.choose(rebuilt, rgb);
        checkRgb(ycc.rgb(fractions(rgb, 32768, 32768, 32768)), 128, 128, 128, "wrong profile color count selects the next space");
        PdfJpxChannels.Channel[] greyscale = channels(1, new int[][] { { 7, 1, 1 } }, "00");
        Check.isTrue(PdfJpxColor.choose(rebuilt, greyscale) instanceof PdfJpxIcc, "general ICC is chosen for a matching source");
        Check.isTrue(PdfJpxColor.choose(new PdfJpxMetadata(), rgb) == PdfDeviceColor.RGB, "device RGB fallback");
    }

    /** Adds an ICC color specification to a test candidate list. / 시험 후보 목록에 ICC 색 선언을 추가한다.
     * @param metadata destination metadata list / 대상 메타데이터 목록
     * @param method restricted or general ICC method / 제한 또는 일반 ICC 방식
     * @param priority declared precedence / 선언한 우선순위
     * @param approximation approximation rank / 근사 등급
     * @param profile complete ICC profile bytes / 전체 ICC 프로파일 바이트
     * @throws IOException when combining profile data fails / 프로파일 데이터를 합치지 못할 때
     */
    private static void addProfile(PdfJpxMetadata metadata, int method, int priority, int approximation, byte[] profile)
            throws IOException {
        byte[] data = PdfJpxPacketRoutingTest.join(new byte[] { (byte) method, (byte) priority, (byte) approximation }, profile);
        metadata.read(PdfJpxContainer.code("colr"), new PdfJpxCursor(data));
    }

    /** Resolves one declared enumerated JPEG 2000 space. / 열거한 JPEG 2000 색 공간 하나를 해석한다.
     * @param code color enumeration / 색 열거값
     * @param channels native channel metadata in color order / 색 순서로 놓인 원래 채널 메타데이터
     * @return embedded color conversion / 내장 색 변환
     * @throws IOException if test metadata cannot be built / 시험 메타데이터를 만들지 못할 때
     */
    private static PdfColorSpace color(int code, PdfJpxChannels.Channel[] channels) throws IOException {
        return color(code, channels, "");
    }

    /** Resolves a color declaration with optional enumeration parameters. / 선택 열거 매개변수를 가진 색 선언을 해석한다.
     * @param code color enumeration / 색 열거값
     * @param channels native channel metadata in color order / 색 순서로 놓인 원래 채널 메타데이터
     * @param parameters hexadecimal enumeration parameters / 16진수 열거 매개변수
     * @return embedded color conversion / 내장 색 변환
     * @throws IOException if test metadata cannot be built / 시험 메타데이터를 만들지 못할 때
     */
    static PdfColorSpace color(int code, PdfJpxChannels.Channel[] channels, String parameters) throws IOException {
        PdfJpxMetadata metadata = new PdfJpxMetadata();
        byte[] fields = { 1, 0, 0, 0, 0, 0, (byte) code };
        byte[] data = PdfJpxPacketRoutingTest.join(fields, PdfJpxTileSamplesTest.hex(parameters));
        metadata.read(PdfJpxContainer.code("colr"), new PdfJpxCursor(data));
        return PdfJpxColor.enumerated(metadata.colors.get(0), channels);
    }

    /** Obtains test channels from decoded native JPEG 2000 planes. / 디코딩한 JPEG 2000 원래 평면에서 시험 채널을 얻는다.
     * @param width view width / 표시 너비
     * @param components SIZ fields for each component / 성분별 SIZ 필드
     * @param packets hexadecimal tile packets / 16진수 타일 패킷
     * @return mapped channels on the native planes / 원래 평면에 매핑한 채널
     * @throws IOException if the source image cannot be decoded / 원본 이미지를 디코딩할 수 없을 때
     */
    static PdfJpxChannels.Channel[] channels(int width, int[][] components, String packets) throws IOException {
        PdfJpxImage image = PdfJpxImageTest.image(width, 1, components, CODING, packets);
        return new PdfJpxChannels(image, new PdfJpxMetadata()).colors;
    }

    /** Normalizes component values for the embedded color conversion. / 내장 색 변환에 제공하도록 성분 값을 정규화한다.
     * @param channels native channels / 원래 채널
     * @param raw corresponding signed or unsigned integer samples / 대응하는 부호 또는 비부호 정수 샘플
     * @return unit range encoded components / 단위 구간의 인코딩 성분
     */
    static double[] fractions(PdfJpxChannels.Channel[] channels, long... raw) {
        double[] result = new double[raw.length];
        // 성분마다 자신의 정밀도와 부호에 맞는 정규화를 사용한다.
        for (int c = 0; c < raw.length; c++) {
            result[c] = channels[c].fraction(raw[c]);
        }
        return result;
    }

    /** Compares each device RGB component of a converted color. / 변환한 색의 장치 RGB 성분을 각각 비교한다.
     * @param color converted sRGB value / 변환한 sRGB 값
     * @param red expected red / 기대 빨강
     * @param green expected green / 기대 초록
     * @param blue expected blue / 기대 파랑
     * @param message test detail / 시험 내용
     */
    static void checkRgb(Color color, int red, int green, int blue, String message) {
        Check.equal(red, color.getRed(), message + " red");
        Check.equal(green, color.getGreen(), message + " green");
        Check.equal(blue, color.getBlue(), message + " blue");
    }
}
