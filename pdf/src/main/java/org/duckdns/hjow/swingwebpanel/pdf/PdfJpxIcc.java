package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.color.CMMException;
import java.awt.color.ICC_ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.color.ProfileDataException;
import java.util.HashSet;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Converts a supported JPX restricted or general ICC profile to sRGB. / 지원하는 JPX 제한 또는 일반 ICC 프로파일을 sRGB로 변환한다. */
final class PdfJpxIcc extends PdfColorSpace {
    /** Byte count of the fixed ICC header before the tag table. / 태그 표 앞의 고정 ICC 머리부 바이트 수. */
    private static final int HEADER_BYTES = 128;
    /** Maximum number of entries in a locally supported profile's tag table. / 로컬에서 지원하는 프로파일 태그 표의 최대 항목 수. */
    private static final int MAX_TAGS = 4096;
    /** ICC header identifier. / ICC 머리부 식별자. */
    private static final int PROFILE_MAGIC = PdfJpxContainer.code("acsp");
    /** CIE XYZ profile connection space. / CIE XYZ 프로파일 연결 공간. */
    private static final int XYZ = PdfJpxContainer.code("XYZ ");
    /** CIE Lab color data or profile connection space. / CIE Lab 색 데이터 또는 프로파일 연결 공간. */
    private static final int LAB = PdfJpxContainer.code("Lab ");
    /** RGB input color space. / RGB 입력 색 공간. */
    private static final int RGB = PdfJpxContainer.code("RGB ");
    /** Gray input color space. / 회색 입력 색 공간. */
    private static final int GRAY = PdfJpxContainer.code("GRAY");
    /** CMYK input color space. / CMYK 입력 색 공간. */
    private static final int CMYK = PdfJpxContainer.code("CMYK");
    /** Converts relative XYZ from the ICC D50 connection space to display sRGB. / ICC D50 연결 공간의 상대 XYZ에서 표시 sRGB로의 변환. */
    private static final ColorProfile.XyzTransform DISPLAY = ColorProfile.fromXyz(new double[] { 0.9642, 1, 0.8249 });

    /** Standard Java ICC PCS conversion, if available. / 사용 가능한 표준 Java ICC PCS 변환. */
    private final ICC_ColorSpace conversion;
    /** Pure Java matrix and tone-curve fallback for restricted profiles. / 제한 프로파일의 순수 Java 행렬과 계조 곡선 대체. */
    private final ColorProfile matrix;

    /** Stores a validated native profile conversion. / 검증한 원래 프로파일 변환을 보관한다.
     * @param components number of mapped source channels / 매핑한 원본 채널 수
     * @param conversion standard Java conversion or null / 표준 Java 변환 또는 null
     * @param matrix supported matrix conversion or null / 지원하는 행렬 변환 또는 null
     */
    private PdfJpxIcc(int components, ICC_ColorSpace conversion, ColorProfile matrix) {
        super(components);
        this.conversion = conversion;
        this.matrix = matrix;
    }

    /** Loads a supported profile without consuming the color metadata cursor. / 색 메타데이터 커서를 소비하지 않고 지원하는 프로파일을 읽는다.
     * @param fields complete ICC profile payload / 전체 ICC 프로파일 본문
     * @param restricted whether the profile must fit the JP2 restricted subset / 프로파일이 JP2 제한 집합에 속해야 하는지 여부
     * @param components number of mapped source channels / 매핑한 원본 채널 수
     * @return usable embedded conversion or null for an unsupported candidate / 사용할 수 있는 내장 변환 또는 미지원 후보이면 null
     * @throws PdfException if profile bytes cannot be read / 프로파일 바이트를 읽을 수 없을 때
     */
    static PdfJpxIcc read(PdfJpxCursor fields, boolean restricted, int components) throws PdfException {
        int length = fields.remaining();
        if (length < HEADER_BYTES + 4 || length > PdfFilters.outputLimit()) {
            return null;
        }
        PdfJpxCursor profile = fields.copy();
        PdfJpxCursor header = profile.take(HEADER_BYTES);
        long declared = header.u32();
        header.take(8);
        int profileClass = (int) header.u32();
        int color = (int) header.u32();
        int pcs = (int) header.u32();
        header.take(12);
        if (declared != length || (int) header.u32() != PROFILE_MAGIC || !allowedClass(profileClass)
                || pcs != XYZ && pcs != LAB || componentCount(color) != components) {
            return null;
        }
        Set<Integer> tags = tags(profile, length);
        if (tags == null || restricted && (pcs != XYZ || !restrictedTags(tags, color))) {
            return null;
        }
        byte[] content = new byte[length];
        fields.copy().transferTo(content, 0, length);
        ICC_ColorSpace standard = standardConversion(content, components);
        if (standard != null) {
            return new PdfJpxIcc(components, standard, null);
        }
        ColorProfile fallback = color == GRAY || color == RGB ? ColorProfile.fromIcc(content) : null;
        return fallback != null && fallback.isGray() == (color == GRAY) ? new PdfJpxIcc(components, null, fallback) : null;
    }

    /** Converts unit-normalized channel values using the embedded ICC data. / 단위 구간 채널 값을 내장 ICC 데이터로 변환한다.
     * @param values normalized native source values / 정규화한 원래 원본 값
     * @return opaque sRGB output / 불투명 sRGB 출력
     * @throws PdfException if the selected ICC transform fails / 선택한 ICC 변환이 실패할 때
     */
    Color rgb(double[] values) throws PdfException {
        if (conversion == null) {
            int red = (int) Math.round(255 * component(values, 0));
            int green = components == 1 ? red : (int) Math.round(255 * component(values, 1));
            int blue = components == 1 ? red : (int) Math.round(255 * component(values, 2));
            return new Color(matrix.convertPixel(0xFF000000 | red << 16 | green << 8 | blue));
        }
        float[] source = new float[components];
        // ICC가 선언한 실제 입력 범위에 정규화 값을 대응한다.
        for (int i = 0; i < source.length; i++) {
            float low = conversion.getMinValue(i);
            source[i] = (float) (low + (conversion.getMaxValue(i) - low) * component(values, i));
        }
        try {
            // toCIEXYZ는 프로파일 연결 공간의 D50 상대 색도로 변환한다.
            float[] xyz = conversion.toCIEXYZ(source);
            return new Color(DISPLAY.convert(xyz[0], xyz[1], xyz[2]));
        } catch (CMMException error) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 ICC transform", 0);
        }
    }

    /** Gets the approximate conversion budget for the selected backend. / 선택한 변환 방식의 대략적인 작업량을 구한다.
     * @return estimated per-color work units / 색 하나의 추정 작업 단위
     */
    int work() {
        return conversion == null ? 16 : 32;
    }

    /** Checks the profile class allowed as a source by ISO 32000-1. / ISO 32000-1이 원본에 허용한 프로파일 종류를 확인한다.
     * @param type profile class signature / 프로파일 종류 시그니처
     * @return whether the profile class is admitted / 프로파일 종류가 허용되는지 여부
     */
    private static boolean allowedClass(int type) {
        return type == PdfJpxContainer.code("scnr") || type == PdfJpxContainer.code("mntr")
                || type == PdfJpxContainer.code("prtr") || type == PdfJpxContainer.code("spac");
    }

    /** Gets the component count of a PDF ICC input encoding. / PDF ICC 입력 부호화의 성분 수를 구한다.
     * @param signature source color encoding signature / 원본 색 부호화 시그니처
     * @return supported component count or minus one / 지원 성분 수 또는 -1
     */
    private static int componentCount(int signature) {
        if (signature == RGB || signature == LAB) {
            return 3;
        }
        return signature == GRAY ? 1 : signature == CMYK ? 4 : -1;
    }

    /** Validates the ICC tag directory before handing the bytes to a color manager. / 색상 관리기에 바이트를 넘기기 전에 ICC 태그 디렉터리를 검증한다.
     * @param table profile cursor positioned at its tag directory / 태그 디렉터리에 위치한 프로파일 커서
     * @param length total bounded profile length / 구간을 제한한 전체 프로파일 길이
     * @return distinct tag identifiers or null for malformed records / 고유 태그 식별자 또는 레코드가 올바르지 않으면 null
     * @throws PdfException if the tag directory cannot be read / 태그 디렉터리를 읽을 수 없을 때
     */
    private static Set<Integer> tags(PdfJpxCursor table, int length) throws PdfException {
        long count = table.u32();
        long first = HEADER_BYTES + 4 + count * 12;
        if (count == 0 || count > MAX_TAGS || first > length) {
            return null;
        }
        Set<Integer> names = new HashSet<Integer>();
        // 태그 본문은 머리부와 디렉터리를 제외한 프로파일 안에서 네 바이트에 정렬한다.
        for (int i = 0; i < count; i++) {
            Integer signature = Integer.valueOf((int) table.u32());
            long offset = table.u32();
            long size = table.u32();
            if (!names.add(signature) || offset < first || (offset & 3) != 0 || size < 8 || offset + size > length) {
                return null;
            }
        }
        return names;
    }

    /** Checks the transform tags required by the restricted JP2 ICC method. / JP2 제한 ICC 방식이 요구하는 변환 태그를 확인한다.
     * @param tags validated tag identifiers / 검증한 태그 식별자
     * @param color input color encoding signature / 입력 색 부호화 시그니처
     * @return whether the required matrix and tone curve tags are present / 필수 행렬과 계조 곡선 태그 존재 여부
     */
    private static boolean restrictedTags(Set<Integer> tags, int color) {
        if (color == GRAY) {
            return tags.contains(Integer.valueOf(PdfJpxContainer.code("kTRC")));
        }
        return color == RGB && tags.contains(Integer.valueOf(PdfJpxContainer.code("rTRC")))
                && tags.contains(Integer.valueOf(PdfJpxContainer.code("gTRC")))
                && tags.contains(Integer.valueOf(PdfJpxContainer.code("bTRC")))
                && tags.contains(Integer.valueOf(PdfJpxContainer.code("rXYZ")))
                && tags.contains(Integer.valueOf(PdfJpxContainer.code("gXYZ")))
                && tags.contains(Integer.valueOf(PdfJpxContainer.code("bXYZ")));
    }

    /** Tries the public JRE ICC APIs and checks that they can create the transform. / 공개 JRE ICC API로 변환을 준비할 수 있는지 확인한다.
     * @param content validated profile byte sequence / 검증한 프로파일 바이트열
     * @param components expected source color channels / 예상 원본 색 채널 수
     * @return available JRE ICC transform or null / 사용 가능한 JRE ICC 변환 또는 null
     */
    private static ICC_ColorSpace standardConversion(byte[] content, int components) {
        try {
            ICC_ColorSpace space = new ICC_ColorSpace(ICC_Profile.getInstance(content));
            if (space.getNumComponents() != components) {
                return null;
            }
            float[] probe = new float[components];
            // 시작값으로 각 좌표의 유효 구간 중앙을 이용해 변환을 실제로 만든다.
            for (int c = 0; c < probe.length; c++) {
                probe[c] = (space.getMinValue(c) + space.getMaxValue(c)) * 0.5f;
            }
            space.toCIEXYZ(probe);
            return space;
        } catch (IllegalArgumentException error) {
            return null;
        } catch (ProfileDataException error) {
            return null;
        } catch (CMMException error) {
            return null;
        }
    }
}
