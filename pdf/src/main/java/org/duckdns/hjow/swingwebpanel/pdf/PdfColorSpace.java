package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Converts PDF colour components into the page's sRGB output. / PDF 색 성분을 쪽의 sRGB 출력으로 바꾼다. */
abstract class PdfColorSpace {

    /** Number of source components in this space. / 이 색 공간의 원본 성분 개수. */
    final int components;
    /** Minimum and maximum for each source component. / 원본 성분마다의 최소·최대 값. */
    final double[] ranges;

    /** Creates a normalized space whose components use 0 through 1. / 모든 성분이 0~1인 정규화 색 공간을 만든다.
     * @param components number of components / 성분 개수
     */
    PdfColorSpace(int components) {
        this(unitRanges(components));
    }

    /** Creates a colour space with explicit component bounds. / 명시한 성분 범위로 색 공간을 만든다.
     * @param ranges ordered minimum and maximum pairs / 순서대로 둔 최소·최대 값 쌍
     */
    PdfColorSpace(double[] ranges) {
        this.ranges = ranges;
        components = ranges.length / 2;
    }

    /** Converts zero-valued components when the space is first selected. / 색 공간을 처음 선택했을 때 성분이 0인 색을 변환한다.
     * @return starting colour / 처음 색
     * @throws PdfException if the conversion is not defined / 변환을 정의할 수 없을 때
     */
    Color initial() throws PdfException {
        return rgb(new double[components]);
    }

    /** Converts components in source order to an sRGB colour. / 원본 순서의 성분을 sRGB 색으로 변환한다.
     * @param values supplied components / 제공한 성분
     * @return colour for display / 표시할 색
     * @throws PdfException if the components cannot be converted / 성분을 변환할 수 없을 때
     */
    abstract Color rgb(double[] values) throws PdfException;

    /** Creates default zero-to-one component ranges. / 기본 0~1 성분 범위를 만든다.
     * @param count number of components / 성분 개수
     * @return ordered minimum and maximum pairs / 순서대로 둔 최소·최대 값 쌍
     */
    static double[] unitRanges(int count) {
        double[] ranges = new double[count * 2];
        // 각 성분의 상한을 1로 지정하고 하한은 0을 유지한다.
        for (int i = 1; i < ranges.length; i += 2) {
            ranges[i] = 1;
        }
        return ranges;
    }

    /** Clamps a supplied component into the declared range. / 전달한 성분을 선언한 범위에 맞춘다.
     * @param values source components / 원본 성분
     * @param index index of the component / 성분 번호
     * @return bounded component / 범위를 적용한 성분
     */
    final double component(double[] values, int index) {
        return PdfFunction.clamp(values[index], ranges[index * 2], ranges[index * 2 + 1]);
    }

    /** Resolves device and calibrated spaces against a content stream's resources. / 콘텐츠 스트림 리소스에서 장치·보정 색 공간을 해석한다. */
    static final class Resolver {
        /** Limit on nested named definitions. / 이름 있는 정의의 최대 중첩. */
        private static final int MAX_DEPTH = 32;
        /** Limit on cached resource colours within one stream. / 스트림 하나에서 보관할 리소스 색 공간 수. */
        private static final int MAX_CACHED = 512;
        /** File owning the resource objects. / 리소스 객체를 가진 파일. */
        private final PdfFile file;
        /** Resolved ColorSpace resource entries. / 해석한 ColorSpace 리소스 항목. */
        private final Map<String, PdfObject> resources;
        /** Named resource definitions resolved for this scope. / 현재 범위에서 해석한 이름 있는 리소스 정의. */
        private final Map<String, PdfColorSpace> cache = new HashMap<String, PdfColorSpace>();
        /** Names being resolved in the current chain. / 현재 연쇄에서 해석 중인 이름. */
        private final Set<String> active = new HashSet<String>();

        /** Prepares a resolver for the containing content resources. / 현재 콘텐츠의 리소스 해석기를 준비한다.
         * @param file open document / 열린 문서
         * @param resources resolved page or form resources / 해석한 쪽 또는 폼의 리소스
         * @throws IOException if the resource dictionaries are malformed / 리소스 사전이 잘못되었을 때
         */
        Resolver(PdfFile file, PdfObject resources) throws IOException {
            this.file = file;
            PdfObject spaces = PdfCatalog.missing(resources) ? null
                    : file.resolve(PdfCatalog.dictionary(resources, "Resources").get("ColorSpace"));
            this.resources = PdfCatalog.missing(spaces) ? Collections.<String, PdfObject>emptyMap()
                    : PdfCatalog.dictionary(spaces, "ColorSpace resources");
        }

        /** Selects a named device or resource-defined colour space. / 이름으로 장치 또는 리소스에 정의한 색 공간을 선택한다.
         * @param name colour space name / 색 공간 이름
         * @return colour space ready for conversion / 변환할 수 있는 색 공간
         * @throws IOException on invalid resource data / 리소스 데이터 오류 시
         */
        PdfColorSpace named(String name) throws IOException {
            return named(name, 0);
        }

        /** Resolves a name or resource alias within the current path budget. / 현재 경로 예산 안에서 이름이나 리소스 별칭을 해석한다.
         * @param name name to select / 선택할 이름
         * @param depth current reference depth / 현재 참조 깊이
         * @return resolved colour space / 해석한 색 공간
         * @throws IOException on cyclic or invalid resources / 순환하거나 잘못된 리소스 시
         */
        private PdfColorSpace named(String name, int depth) throws IOException {
            PdfDeviceColor device = PdfDeviceColor.named(name);
            if (device != null) {
                return device;
            }
            if ("CalCMYK".equals(name)) {
                return PdfDeviceColor.CMYK;
            }
            PdfColorSpace cached = cache.get(name);
            if (cached != null) {
                return cached;
            }
            PdfObject definition = resources.get(name);
            if (PdfCatalog.missing(definition)) {
                throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF colour space /" + name);
            }
            if (!active.add(name)) {
                throw PdfLexer.error("Cyclic PDF colour space resource", 0);
            }
            try {
                PdfColorSpace space = read(definition, depth + 1);
                if (cache.size() < MAX_CACHED) {
                    cache.put(name, space);
                }
                return space;
            } finally {
                active.remove(name);
            }
        }

        /** Reads a referenced colour space name or a calibrated space array. / 참조하는 색 공간 이름 또는 보정 색 공간 배열을 읽는다.
         * @param definition source value / 원본 값
         * @param depth current reference depth / 현재 참조 깊이
         * @return colour conversion / 색 변환
         * @throws IOException if the source is invalid or unsupported / 원본이 잘못되었거나 미지원일 때
         */
        private PdfColorSpace read(PdfObject definition, int depth) throws IOException {
            if (depth == MAX_DEPTH) {
                throw PdfLexer.limit("PDF colour space nesting exceeds its budget", 0);
            }
            PdfObject value = file.resolve(definition);
            if (value != null && value.type == PdfObject.Type.NAME) {
                return named(value.name(), depth);
            }
            if (value == null || value.type != PdfObject.Type.ARRAY || value.items().isEmpty()) {
                throw PdfLexer.error("Invalid PDF colour space definition", 0);
            }
            List<PdfObject> items = value.items();
            PdfObject kind = file.resolve(items.get(0));
            if (kind == null || kind.type != PdfObject.Type.NAME) {
                throw PdfLexer.error("Missing PDF colour space family", 0);
            }
            String family = kind.name();
            if ("CalCMYK".equals(family)) {
                return PdfDeviceColor.CMYK;
            }
            if ("CalGray".equals(family) || "CalRGB".equals(family) || "Lab".equals(family)) {
                if (items.size() != 2) {
                    throw PdfLexer.error("Invalid PDF calibrated colour space array", 0);
                }
                return PdfCalibratedColor.read(file, family, file.resolve(items.get(1)));
            }
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF colour space /" + family);
        }
    }

    /** Reads a fixed-size colour parameter array with an optional fallback. / 선택한 기본값과 함께 고정 길이 색 매개변수 배열을 읽는다.
     * @param file open document / 열린 문서
     * @param field value or indirect reference / 값 또는 간접 참조
     * @param name parameter name for diagnostics / 진단에 사용할 매개변수 이름
     * @param length required array length / 필수 배열 길이
     * @param fallback default values or null if required / 기본값 또는 필수이면 null
     * @return numeric coefficients / 숫자 계수
     * @throws IOException on invalid parameter or reference / 매개변수 또는 참조 오류 시
     */
    static double[] numbers(PdfFile file, PdfObject field, String name, int length, double[] fallback) throws IOException {
        PdfObject value = file.resolve(field);
        if (PdfCatalog.missing(value) && fallback != null) {
            return fallback;
        }
        if (value == null || value.type != PdfObject.Type.ARRAY || value.items().size() != length) {
            throw PdfLexer.error("Invalid PDF colour space " + name, 0);
        }
        double[] values = new double[length];
        // 원소를 하나씩 해석하고 숫자 타입을 확인한다.
        for (int i = 0; i < length; i++) {
            values[i] = numeric(file.resolve(value.items().get(i)), name);
        }
        return values;
    }

    /** Reads a real or integer colour parameter. / 실수 또는 정수인 색 매개변수를 읽는다.
     * @param value resolved parameter / 해석한 매개변수
     * @param name parameter name for diagnostics / 진단에 사용할 매개변수 이름
     * @return numeric value / 수치 값
     * @throws PdfException if the parameter is not numeric / 매개변수가 숫자가 아닐 때
     */
    static double numeric(PdfObject value, String name) throws PdfException {
        if (value == null || (value.type != PdfObject.Type.INTEGER && value.type != PdfObject.Type.REAL)) {
            throw PdfLexer.error("Expected number in PDF colour space " + name, 0);
        }
        return value.numberValue();
    }
}
