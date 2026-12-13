package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Converts supported ICC profiles and supplies the specified alternate for others. / 지원하는 ICC 프로파일을 변환하고 그 외에는 지정한 대체를 적용한다. */
final class PdfIccColor extends PdfColorSpace {

    /** Maximum profile bytes read by the browser matrix/TRC decoder. / 브라우저 행렬·TRC 디코더가 읽는 프로파일 바이트의 최대값. */
    private static final int MAX_PROFILE_BYTES = 1024 * 1024;

    /** Browser colour profile, or null when the conversion needs an alternate. / 브라우저 색 프로파일 또는 대체 변환이 필요하면 null. */
    private final ColorProfile profile;
    /** Bidirectional JRE process conversion, or null for a source-only profile. / JRE 양방향 프로세스 변환 또는 원본 전용 프로파일이면 null. */
    private final ICC_ColorSpace process;
    /** ICC stream position for comparing equivalent resolutions of one definition. / 한 정의를 해석한 결과를 비교할 ICC 스트림 위치. */
    private final long position;
    /** Alternate conversion when no supported ICC transform is available. / 지원하는 ICC 변환이 없을 때 쓸 대체 변환. */
    private final PdfColorSpace alternate;

    /** Holds validated component limits and a selected colour conversion. / 검증한 성분 범위와 선택한 색 변환을 보관한다.
     * @param ranges component bounds from the profile dictionary / 프로파일 사전의 성분 범위
     * @param profile decoded ICC conversion or null / 디코딩한 ICC 변환 또는 null
     * @param process bidirectional process transformation or null / 양방향 프로세스 변환 또는 null
     * @param alternate alternate space or null / 대체 색 공간 또는 null
     * @param position source stream offset / 원본 스트림 오프셋
     */
    private PdfIccColor(double[] ranges, ColorProfile profile, ICC_ColorSpace process, PdfColorSpace alternate, long position) {
        super(ranges);
        this.profile = profile;
        this.process = process;
        this.alternate = alternate;
        this.position = position;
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
        ICC_ColorSpace process = null;
        try {
            byte[] bytes = file.decodedStream(stream, MAX_PROFILE_BYTES);
            if (components != 4) {
                profile = ColorProfile.fromIcc(bytes);
                if (profile != null && profile.isGray() != (components == 1)) {
                    profile = null;
                }
            }
            process = processProfile(bytes, components);
        } catch (PdfException e) {
            // 손상·미지원·한도 초과 프로파일에서는 대체 공간을 사용한다.
            profile = null;
        }
        return new PdfIccColor(ranges, profile, process, null, stream.streamOffset);
    }

    /** Validates profile bounds and accepts paired ICC LUTs or reversible matrix/TRC tags. / 프로파일 경계를 검증해 ICC 양방향 LUT 또는 가역 행렬·TRC 태그를 받아들인다.
     * @param bytes decoded profile bytes / 디코딩한 프로파일 바이트
     * @param components required number of process components / 필수 프로세스 성분 수
     * @return tested transformation, or null if unavailable / 시험한 변환, 사용할 수 없으면 null
     */
    private static ICC_ColorSpace processProfile(byte[] bytes, int components) {
        if (bytes.length < 132 || word(bytes, 36) != 0x61637370) {
            return null;
        }
        int size = word(bytes, 0);
        int tags = word(bytes, 128);
        if (size < 132 || size > bytes.length || tags < 0 || tags > (size - 132) / 12 || tags > 1024) {
            return null;
        }
        int channelType = word(bytes, 16);
        switch (components) {
            case 1:
                if (channelType != 0x47524159) { // GRAY 프로파일의 장치 성분은 하나다.
                    return null;
                }
                break;
            case 3:
                if (channelType != 0x52474220) { // Lab, HSV 등은 가산 RGB의 대체 혼합 공간이 될 수 없다.
                    return null;
                }
                break;
            default:
                if (channelType != 0x434D594B) { // CMYK의 네 성분만 허용한다.
                    return null;
                }
        }
        int dataStart = 132 + 12 * tags;
        boolean forward = false;
        boolean reverse = false;
        int matrix = 0;
        // 각 태그의 범위를 검증하고 초기 ICC 렌더 의도의 양방향 변환을 찾는다.
        for (int i = 132; i < dataStart; i += 12) {
            int type = word(bytes, i);
            int start = word(bytes, i + 4);
            int length = word(bytes, i + 8);
            if (start < dataStart || length < 8 || start > size || length > size - start) {
                return null;
            }
            forward |= type == ICC_Profile.icSigAToB0Tag;
            reverse |= type == ICC_Profile.icSigBToA0Tag;
            if (type == ICC_Profile.icSigRedColorantTag) {
                matrix |= 1;
            } else if (type == ICC_Profile.icSigGreenColorantTag) {
                matrix |= 2;
            } else if (type == ICC_Profile.icSigBlueColorantTag) {
                matrix |= 4;
            } else if (type == ICC_Profile.icSigRedTRCTag) {
                matrix |= 8;
            } else if (type == ICC_Profile.icSigGreenTRCTag) {
                matrix |= 16;
            } else if (type == ICC_Profile.icSigBlueTRCTag) {
                matrix |= 32;
            } else if (type == ICC_Profile.icSigGrayTRCTag) {
                matrix |= 64;
            } else if (type == ICC_Profile.icSigMediaWhitePointTag) {
                matrix |= 128;
            }
        }
        boolean invertibleTags = forward || reverse ? forward && reverse
                : components == 1 ? (matrix & 192) == 192 : components == 3 && (matrix & 191) == 191;
        if (!invertibleTags) {
            return null;
        }
        try {
            ICC_ColorSpace space = new ICC_ColorSpace(ICC_Profile.getInstance(bytes));
            int expected = components == 1 ? ColorSpace.TYPE_GRAY : components == 3 ? ColorSpace.TYPE_RGB : ColorSpace.TYPE_CMYK;
            if (space.getType() != expected || space.getNumComponents() != components) {
                return null;
            }
            float[] device = space.fromRGB(new float[] { .23f, .51f, .77f });
            float[] sRGB = space.toRGB(device);
            return sRGB.length == 3 && device.length == components ? space : null;
        } catch (RuntimeException e) {
            // JRE 변환기가 이 프로파일을 양방향으로 열 수 없으면 선택하지 않는다.
            return null;
        }
    }

    /** Reads an ICC big-endian word from a validated header or entry. / 검증한 ICC 헤더 또는 항목에서 빅 엔디언 워드를 읽는다.
     * @param bytes decoded profile / 디코딩한 프로파일
     * @param offset word position / 워드 위치
     * @return signed bits of the word / 워드의 부호 포함 비트
     */
    private static int word(byte[] bytes, int offset) {
        return (bytes[offset] & 255) << 24 | (bytes[offset + 1] & 255) << 16
                | (bytes[offset + 2] & 255) << 8 | bytes[offset + 3] & 255;
    }

    /** Checks if an embedded ICC conversion was available. / 내장 ICC 변환을 사용할 수 있는지 확인한다.
     * @return true if the profile will be used / 프로파일을 사용하면 true
     */
    boolean usesProfile() {
        return profile != null || process != null;
    }

    /** Permits only an ICC profile with a working reverse process transform. / 역프로세스 변환이 동작하는 ICC 프로파일만 허용한다.
     * @return bidirectional profile space or null / 양방향 프로파일 공간 또는 null
     */
    PdfColorSpace blendingSpace() {
        return process != null ? this : null;
    }

    /** Checks if two resolutions identify the same ICC stream in this PDF. / 두 해석 결과가 이 PDF의 같은 ICC 스트림을 가리키는지 확인한다.
     * @param other second colour space / 두 번째 색 공간
     * @return whether components may be copied directly / 성분을 직접 복사할 수 있는지 여부
     */
    boolean sameSpace(PdfColorSpace other) {
        if (!(other instanceof PdfIccColor)) {
            return false;
        }
        PdfIccColor icc = (PdfIccColor) other;
        return position == icc.position && Arrays.equals(ranges, icc.ranges);
    }

    /** Runs the reverse ICC conversion used for colours entering a group. / 그룹에 들어오는 색에 쓰는 역 ICC 변환을 실행한다.
     * @param source source RGB triplet / 원본 RGB 세 성분
     * @param target process group components / 프로세스 그룹 성분
     * @throws PdfException if the ICC transform fails / ICC 변환 실패 시
     */
    void fromRgb(double[] source, double[] target) throws PdfException {
        try {
            transformComponents(process.fromRGB(new float[] { (float) source[0], (float) source[1], (float) source[2] }), target);
        } catch (RuntimeException e) {
            throw PdfLexer.error("PDF ICC reverse transform failed", position);
        }
    }

    /** Runs the forward ICC conversion used for group output. / 그룹 출력에 쓰는 정방향 ICC 변환을 실행한다.
     * @param source source process components / 원본 프로세스 성분
     * @param target display RGB triplet / 표시 RGB 세 성분
     * @throws PdfException if the ICC transform fails / ICC 변환 실패 시
     */
    void toRgb(double[] source, double[] target) throws PdfException {
        try {
            transformComponents(process.toRGB(iccValues(source)), target);
        } catch (RuntimeException e) {
            throw PdfLexer.error("PDF ICC forward transform failed", position);
        }
    }

    /** Obtains CIE Y directly from the working ICC profile's connection space. / 작업 ICC 프로파일의 연결 공간에서 CIE Y를 직접 얻는다.
     * @param values normalized process components / 정규화한 프로세스 성분
     * @return calibrated luminosity / 보정 명도
     * @throws PdfException if the profile cannot compute XYZ / 프로파일이 XYZ를 계산하지 못할 때
     */
    double luminosity(double[] values) throws PdfException {
        try {
            float y = process.toCIEXYZ(iccValues(values))[1];
            if (Float.isNaN(y) || Float.isInfinite(y)) {
                throw new IllegalArgumentException("Nonfinite ICC luminosity");
            }
            return PdfDeviceColor.unit(y);
        } catch (RuntimeException e) {
            throw PdfLexer.error("PDF ICC luminosity transform failed", position);
        }
    }

    /** Adapts sample bounds and precision to the JRE ICC transform. / 샘플 범위와 정밀도를 JRE ICC 변환에 맞춘다.
     * @param source normalized process components / 정규화한 프로세스 성분
     * @return bounded ICC input values / 범위를 적용한 ICC 입력 값
     */
    private float[] iccValues(double[] source) {
        float[] values = new float[components];
        // ICC 변환기가 요구하는 부동 소수점 성분과 프로파일의 입력 범위를 적용한다.
        for (int i = 0; i < values.length; i++) {
            values[i] = (float) component(source, i);
        }
        return values;
    }

    /** Copies and bounds the colour-management result. / 색 관리 결과를 복사해 범위를 제한한다.
     * @param source returned components / 반환한 성분
     * @param target writable result / 기록할 결과
     */
    private static void transformComponents(float[] source, double[] target) {
        // 보간 중 생긴 단위 구간 바깥의 성분은 경계로 제한한다.
        for (int i = 0; i < target.length; i++) {
            if (Float.isNaN(source[i]) || Float.isInfinite(source[i])) {
                throw new IllegalArgumentException("Nonfinite ICC colour");
            }
            target[i] = PdfDeviceColor.unit(source[i]);
        }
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
        return new PdfIccColor(ranges, null, null, alternate, position);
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
        if (process != null) {
            double[] rgb = new double[3];
            toRgb(values, rgb);
            return new Color((float) rgb[0], (float) rgb[1], (float) rgb[2]);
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
