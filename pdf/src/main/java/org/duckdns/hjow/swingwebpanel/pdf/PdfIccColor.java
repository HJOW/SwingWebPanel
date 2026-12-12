package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.io.IOException;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Converts supported ICC profiles and supplies the specified alternate for others. / 지원하는 ICC 프로파일을 변환하고 그 외에는 지정한 대체를 적용한다. */
final class PdfIccColor extends PdfColorSpace {

    /** Maximum profile bytes read by the browser matrix/TRC decoder. / 브라우저 행렬·TRC 디코더가 읽는 프로파일 바이트의 최대값. */
    private static final int MAX_PROFILE_BYTES = 1024 * 1024;

    /** Browser colour profile, or null when the conversion needs an alternate. / 브라우저 색 프로파일 또는 대체 변환이 필요하면 null. */
    private final ColorProfile profile;
    /** Alternate conversion when no supported ICC transform is available. / 지원하는 ICC 변환이 없을 때 쓸 대체 변환. */
    private final PdfColorSpace alternate;

    /** Holds validated component limits and a selected colour conversion. / 검증한 성분 범위와 선택한 색 변환을 보관한다.
     * @param ranges component bounds from the profile dictionary / 프로파일 사전의 성분 범위
     * @param profile decoded ICC conversion or null / 디코딩한 ICC 변환 또는 null
     * @param alternate alternate space or null / 대체 색 공간 또는 null
     */
    private PdfIccColor(double[] ranges, ColorProfile profile, PdfColorSpace alternate) {
        super(ranges);
        this.profile = profile;
        this.alternate = alternate;
    }

    /** Reads component bounds and attempts the supported embedded profile conversion. / 성분 범위를 읽고 지원하는 내장 프로파일 변환을 시도한다.
     * @param file open source PDF / 열린 원본 PDF
     * @param stream indirect ICC profile stream / 간접 ICC 프로파일 스트림
     * @param entries profile dictionary entries / 프로파일 사전 항목
     * @return ICC space awaiting an alternate when necessary / 필요할 때 대체 공간을 연결할 ICC 색 공간
     * @throws IOException if required metadata is malformed or the read was cancelled / 필수 메타데이터 오류 또는 읽기 중단 시
     */
    static PdfIccColor read(PdfFile file, PdfFile.Indirect stream, Map<String, PdfObject> entries) throws IOException {
        PdfObject n = file.resolve(entries.get("N"));
        if (n == null || n.type != PdfObject.Type.INTEGER || (n.integerValue() != 1 && n.integerValue() != 3 && n.integerValue() != 4)) {
            throw PdfLexer.error("Invalid PDF ICC profile component count", stream.streamOffset);
        }
        int components = (int) n.integerValue();
        double[] ranges = numbers(file, entries.get("Range"), "ICC Range", components * 2, unitRanges(components));
        // 선언한 내부 성분 범위의 순서를 검증한다.
        for (int i = 0; i < ranges.length; i += 2) {
            if (ranges[i] > ranges[i + 1]) {
                throw PdfLexer.error("Reversed PDF ICC component range", stream.streamOffset);
            }
        }
        ColorProfile profile = null;
        if (components != 4) {
            try {
                byte[] bytes = file.decodedStream(stream, MAX_PROFILE_BYTES);
                profile = ColorProfile.fromIcc(bytes);
                if (profile != null && profile.isGray() != (components == 1)) {
                    profile = null;
                }
            } catch (PdfException e) {
                // 손상·미지원·한도 초과 프로파일에서는 대체 공간을 사용한다.
                profile = null;
            }
        }
        return new PdfIccColor(ranges, profile, null);
    }

    /** Checks if an embedded ICC conversion was available. / 내장 ICC 변환을 사용할 수 있는지 확인한다.
     * @return true if the profile will be used / 프로파일을 사용하면 true
     */
    boolean usesProfile() {
        return profile != null;
    }

    /** Supplies an alternate of the same component count. / 같은 성분 수의 대체 색 공간을 연결한다.
     * @param alternate chosen alternate conversion / 선택한 대체 변환
     * @return complete ICC fallback colour space / 완성한 ICC 대체 색 공간
     * @throws PdfException if the alternate dimensions differ / 대체 공간의 차원이 다를 때
     */
    PdfIccColor withAlternate(PdfColorSpace alternate) throws PdfException {
        if (alternate.components != components || alternate instanceof PdfPattern.Space) {
            throw PdfLexer.error("PDF ICC alternate component count does not match", 0);
        }
        return new PdfIccColor(ranges, null, alternate);
    }

    /** Chooses the device fallback implied by the component count. / 성분 수에 따른 기본 장치 대체 공간을 고른다.
     * @return default device alternate / 기본 장치 대체 공간
     */
    PdfDeviceColor deviceAlternate() {
        if (components == 1) {
            return PdfDeviceColor.GRAY;
        }
        return components == 3 ? PdfDeviceColor.RGB : PdfDeviceColor.CMYK;
    }

    /** Applies the embedded ICC conversion or forwards bounded values to the alternate. / 내장 ICC 변환을 적용하거나 범위 안의 값을 대체 공간으로 넘긴다.
     * @param values input component values / 입력 성분 값
     * @return converted sRGB colour / 변환한 sRGB 색
     * @throws PdfException if the alternate cannot convert the inputs / 대체 공간이 입력을 변환하지 못할 때
     */
    Color rgb(double[] values) throws PdfException {
        if (profile != null) {
            int red = toByte(component(values, 0));
            int green = components == 1 ? red : toByte(component(values, 1));
            int blue = components == 1 ? red : toByte(component(values, 2));
            return new Color(profile.convertPixel(0xFF000000 | red << 16 | green << 8 | blue));
        }
        return alternate.rgb(bounded(values));
    }

    /** Accounts for the selected ICC or alternate conversion. / 선택한 ICC 또는 대체 변환의 작업량을 계산한다.
     * @return estimated work units / 추정한 작업 단위
     */
    int work() {
        return alternate == null ? super.work() : 1 + alternate.work();
    }

    /** Quantizes an ICC Gray or RGB input component for the browser converter. / 브라우저 변환을 위해 ICC 회색 또는 RGB 입력 성분을 양자화한다.
     * @param value input component / 입력 성분
     * @return unsigned byte sample / 부호 없는 바이트 샘플
     */
    private static int toByte(double value) {
        return (int) Math.round(PdfFunction.clamp(value, 0, 1) * 255);
    }
}
