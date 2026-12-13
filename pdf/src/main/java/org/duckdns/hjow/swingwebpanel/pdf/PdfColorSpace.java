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
        return rgb(initialComponents());
    }

    /** Supplies the component values present when selecting this space. / 이 공간을 선택할 때의 성분 값을 준비한다.
     * @return new array of starting components / 처음 성분을 담은 새 배열
     */
    double[] initialComponents() {
        return new double[components];
    }

    /** Converts components in source order to an sRGB colour. / 원본 순서의 성분을 sRGB 색으로 변환한다.
     * @param values supplied components / 제공한 성분
     * @return colour for display, or null if the operation paints no colour / 표시할 색 또는 색을 칠하지 않으면 null
     * @throws PdfException if the components cannot be converted / 성분을 변환할 수 없을 때
     */
    abstract Color rgb(double[] values) throws PdfException;

    /** Reports the equivalent bidirectional process space when permitted for blending. / 혼합에 허용하는 경우 대응하는 양방향 프로세스 공간을 반환한다.
     * @return allowed space or null / 허용하는 공간 또는 null
     */
    PdfColorSpace blendingSpace() {
        return null;
    }

    /** Determines whether two spaces use the same process values. / 두 공간이 같은 프로세스 값을 사용하는지 판단한다.
     * @param other second resolved space / 두 번째 해석 공간
     * @return whether source values can be copied without conversion / 원본 값을 변환 없이 복사할 수 있는지 여부
     */
    boolean sameSpace(PdfColorSpace other) {
        return this == other;
    }

    /** Maps encoded sRGB samples to normalized process components. / 부호화한 sRGB 샘플을 정규화한 프로세스 성분으로 변환한다.
     * @param source encoded RGB triplet / 부호화한 RGB 세 성분
     * @param target separate process component array / 별도의 프로세스 성분 배열
     * @throws PdfException when the reverse conversion is unavailable / 역변환을 사용할 수 없을 때
     */
    void fromRgb(double[] source, double[] target) throws PdfException {
        throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF colour space has no inverse");
    }

    /** Maps process components into encoded sRGB samples. / 프로세스 성분을 부호화한 sRGB 샘플로 변환한다.
     * @param source normalized process components / 정규화한 프로세스 성분
     * @param target separate RGB triplet / 별도의 RGB 세 성분
     * @throws PdfException when the source cannot be converted / 원본을 변환할 수 없을 때
     */
    void toRgb(double[] source, double[] target) throws PdfException {
        PdfBlendComposite.unpack(rgb(source).getRGB(), target);
    }

    /** Obtains the colour space's luminosity for transparency masks. / 투명도 마스크에 쓰는 색 공간의 명도를 구한다.
     * @param values normalized process samples / 정규화한 프로세스 샘플
     * @return luminosity from zero through one / 0에서 1까지의 명도
     * @throws PdfException if the space has no appropriate luminosity conversion / 적합한 명도 변환이 없을 때
     */
    double luminosity(double[] values) throws PdfException {
        throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF colour space has no luminosity transform");
    }

    /** Indicates whether the space is eligible for device default substitution. / 장치 기본 색 공간을 대체하는 데 쓸 수 있는지 알려 준다.
     * @return true for eligible spaces / 대체에 쓸 수 있으면 true
     */
    boolean canReplaceDevice() {
        return true;
    }

    /** Estimates the work of converting one colour for a raster sampler. / 래스터 샘플러에서 색 하나를 변환할 작업량을 추정한다.
     * @return estimated positive work units / 추정한 양의 작업 단위
     */
    int work() {
        return components + 1;
    }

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

    /** Applies component bounds without changing the caller's values. / 호출자의 값을 바꾸지 않고 성분 범위를 적용한다.
     * @param values source colour components / 원본 색 성분
     * @return original values if already bounded, otherwise a bounded copy / 범위 안이면 원본 값, 아니면 범위 제한 사본
     */
    final double[] bounded(double[] values) {
        double[] bounded = values;
        // 첫 범위 초과에서만 복사하고 성분의 순서는 그대로 유지한다.
        for (int i = 0; i < components; i++) {
            double value = component(values, i);
            if (value != values[i]) {
                if (bounded == values) {
                    bounded = values.clone();
                }
                bounded[i] = value;
            }
        }
        return bounded;
    }

    /** Resolves colour spaces against a content stream's resources. / 콘텐츠 스트림 리소스에서 색 공간을 해석한다. */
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
        /** Applied default substitutions for the device families. / 장치 계열에 적용한 기본 색 공간 대체. */
        private final Map<PdfDeviceColor, PdfColorSpace> defaults = new HashMap<PdfDeviceColor, PdfColorSpace>();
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
            return named(name, true, 0);
        }

        /** Resolves a colour space array, name or reference used directly by a PDF object. / PDF 객체가 직접 지정한 색 공간 배열·이름·참조를 해석한다.
         * @param definition colour space value / 색 공간 값
         * @return colour conversion for the resource scope / 리소스 범위에 맞는 색 변환
         * @throws IOException if the colour definition cannot be read / 색 정의를 읽을 수 없을 때
         */
        PdfColorSpace read(PdfObject definition) throws IOException {
            return read(definition, true, 0);
        }

        /** Selects the default replacement defined for a device colour space. / 장치 색 공간에 정의한 기본 대체 공간을 선택한다.
         * @param device original device space / 원래 장치 색 공간
         * @return replacement or unchanged device space / 대체 색 공간 또는 원래 장치 색 공간
         * @throws IOException if the replacement is invalid / 대체 공간이 잘못되었을 때
         */
        PdfColorSpace device(PdfDeviceColor device) throws IOException {
            PdfColorSpace result = defaults.get(device);
            if (result != null) {
                return result;
            }
            String key = device == PdfDeviceColor.GRAY ? "DefaultGray" : device == PdfDeviceColor.RGB ? "DefaultRGB" : "DefaultCMYK";
            PdfObject definition = file.resolve(resources.get(key));
            result = device;
            if (!PdfCatalog.missing(definition)) {
                PdfColorSpace alternate = named(key, false, 0);
                if (!alternate.canReplaceDevice() || alternate.components != device.components) {
                    throw PdfLexer.error("Incompatible PDF colour space /" + key, 0);
                }
                if (device != alternate) {
                    result = new DefaultColor(device, alternate);
                }
            }
            defaults.put(device, result);
            return result;
        }

        /** Resolves a name or resource alias within the current path budget. / 현재 경로 예산 안에서 이름이나 리소스 별칭을 해석한다.
         * @param name name to select / 선택할 이름
         * @param remap whether device defaults may be selected / 장치 기본 대체를 적용할지 여부
         * @param depth current reference depth / 현재 참조 깊이
         * @return resolved colour space / 해석한 색 공간
         * @throws IOException on cyclic or invalid resources / 순환하거나 잘못된 리소스 시
         */
        private PdfColorSpace named(String name, boolean remap, int depth) throws IOException {
            if ("Pattern".equals(name)) {
                return PdfPattern.Space.COLOURED;
            }
            PdfDeviceColor device = PdfDeviceColor.named(name);
            if ("CalCMYK".equals(name)) {
                device = PdfDeviceColor.CMYK;
            }
            if (device != null) {
                return remap ? device(device) : device;
            }
            String key = (remap ? "+" : "-") + name;
            PdfColorSpace cached = cache.get(key);
            if (cached != null) {
                return cached;
            }
            PdfObject definition = resources.get(name);
            if (PdfCatalog.missing(definition)) {
                throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF colour space /" + name);
            }
            if (!active.add(key)) {
                throw PdfLexer.error("Cyclic PDF colour space resource", 0);
            }
            try {
                PdfColorSpace space = read(definition, remap, depth + 1);
                if (cache.size() < MAX_CACHED) {
                    cache.put(key, space);
                }
                return space;
            } finally {
                active.remove(key);
            }
        }

        /** Reads a referenced colour space name or array. / 참조하는 색 공간 이름 또는 배열을 읽는다.
         * @param definition source value / 원본 값
         * @param remap whether device defaults may be selected / 장치 기본 대체를 적용할지 여부
         * @param depth current reference depth / 현재 참조 깊이
         * @return colour conversion / 색 변환
         * @throws IOException if the source is invalid or unsupported / 원본이 잘못되었거나 미지원일 때
         */
        private PdfColorSpace read(PdfObject definition, boolean remap, int depth) throws IOException {
            if (depth == MAX_DEPTH) {
                throw PdfLexer.limit("PDF colour space nesting exceeds its budget", 0);
            }
            PdfObject value = file.resolve(definition);
            if (value != null && value.type == PdfObject.Type.NAME) {
                return named(value.name(), remap, depth);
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
                return remap ? device(PdfDeviceColor.CMYK) : PdfDeviceColor.CMYK;
            }
            if ("CalGray".equals(family) || "CalRGB".equals(family) || "Lab".equals(family)) {
                if (items.size() != 2) {
                    throw PdfLexer.error("Invalid PDF calibrated colour space array", 0);
                }
                return PdfCalibratedColor.read(file, family, file.resolve(items.get(1)));
            }
            if ("ICCBased".equals(family)) {
                if (items.size() != 2) {
                    throw PdfLexer.error("Invalid PDF ICCBased colour space array", 0);
                }
                return icc(items.get(1), depth);
            }
            if ("Pattern".equals(family)) {
                if (items.size() == 1) {
                    return PdfPattern.Space.COLOURED;
                }
                if (items.size() != 2) {
                    throw PdfLexer.error("Invalid PDF Pattern colour space array", 0);
                }
                PdfColorSpace base = read(items.get(1), remap, depth + 1);
                if (base instanceof PdfPattern.Space) {
                    throw PdfLexer.error("PDF Pattern base colour cannot itself be a Pattern", 0);
                }
                return new PdfPattern.Space(base);
            }
            if ("Indexed".equals(family) || "I".equals(family)) {
                if (items.size() != 4) {
                    throw PdfLexer.error("Invalid PDF Indexed colour space array", 0);
                }
                PdfColorSpace base = read(items.get(1), remap, depth + 1);
                return PdfIndexedColor.read(file, base, items.get(2), items.get(3));
            }
            if ("Separation".equals(family) || "DeviceN".equals(family)) {
                return tint(items, "DeviceN".equals(family), remap, depth);
            }
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF colour space /" + family);
        }

        /** Loads a Separation or DeviceN tint and colourant definition. / Separation 또는 DeviceN의 농도와 색소 정의를 읽는다.
         * @param items defining array / 정의 배열
         * @param deviceN whether the space uses an array of named colourants / 색소 이름 배열을 쓰는지 여부
         * @param remap whether the alternate can use device defaults / 대체 공간에 기본 장치를 적용할지 여부
         * @param depth current colour-space nesting / 현재 색 공간 중첩
         * @return tint conversion / 농도 변환
         * @throws IOException on invalid colourants, alternate space or function / 색소·대체 공간·함수 오류 시
         */
        private PdfColorSpace tint(List<PdfObject> items, boolean deviceN, boolean remap, int depth) throws IOException {
            if (items.size() != 4 && (!deviceN || items.size() != 5)) {
                throw PdfLexer.error("Invalid PDF tint colour space array", 0);
            }
            int colourants = 1;
            if (deviceN) {
                colourants = deviceNCount(file.resolve(items.get(1)), items.size() == 5 ? items.get(4) : null);
                if (colourants < 0) {
                    return PdfTintColor.none(-colourants);
                }
            } else {
                String name = colorant(file.resolve(items.get(1)));
                // 특별 색소에 지정한 대체 공간과 농도 함수는 읽지 않는다.
                if ("None".equals(name)) {
                    return PdfTintColor.none(1);
                }
                if ("All".equals(name)) {
                    return PdfTintColor.all();
                }
            }
            PdfColorSpace alternate = read(items.get(2), remap, depth + 1);
            if (alternate instanceof PdfIndexedColor || alternate instanceof PdfTintColor || alternate instanceof PdfPattern.Space) {
                throw PdfLexer.error("PDF tint alternate must be a device or CIE-based colour space", 0);
            }
            return PdfTintColor.converted(colourants, alternate, PdfFunction.read(file, items.get(3)));
        }

        /** Validates unique DeviceN names and detects an all-None space. / DeviceN 이름의 중복을 확인하고 모두 None인지 판단한다.
         * @param names resolved array of colourant names / 해석한 색소 이름 배열
         * @param attributes optional DeviceN attributes dictionary / 선택 DeviceN 속성 사전
         * @return number of components, negative if every colourant is None / 성분 수 또는 색소가 모두 None이면 음수
         * @throws IOException if names or attributes are invalid / 이름 또는 속성이 잘못되었을 때
         */
        private int deviceNCount(PdfObject names, PdfObject attributes) throws IOException {
            if (names == null || names.type != PdfObject.Type.ARRAY || names.items().isEmpty()) {
                throw PdfLexer.error("Missing PDF DeviceN colourant array", 0);
            }
            int count = names.items().size();
            if (count > PdfFunction.MAX_DIMENSIONS) {
                throw PdfLexer.limit("PDF DeviceN colourant count exceeds its budget", 0);
            }
            Set<String> activeColorants = new HashSet<String>();
            boolean hasNone = false;
            // None은 일반 DeviceN에서 반복할 수 있고 나머지 색소 이름은 서로 달라야 한다.
            for (PdfObject item : names.items()) {
                String name = colorant(file.resolve(item));
                if ("None".equals(name)) {
                    hasNone = true;
                } else if ("All".equals(name) || !activeColorants.add(name)) {
                    throw PdfLexer.error("Invalid or duplicated PDF DeviceN colourant", 0);
                }
            }
            PdfObject properties = file.resolve(attributes);
            if (!PdfCatalog.missing(properties)) {
                PdfObject subtype = file.resolve(PdfCatalog.dictionary(properties, "DeviceN attributes").get("Subtype"));
                if (!PdfCatalog.missing(subtype)) {
                    String name = colorant(subtype);
                    if ((!"DeviceN".equals(name) && !"NChannel".equals(name)) || (hasNone && "NChannel".equals(name))) {
                        throw PdfLexer.error("Invalid PDF DeviceN subtype or colourants", 0);
                    }
                }
            }
            return activeColorants.isEmpty() ? -count : count;
        }

        /** Returns the case-sensitive name of a PDF colourant. / 대소문자를 구분하는 PDF 색소의 이름을 읽는다.
         * @param value resolved name / 해석한 이름
         * @return colourant name / 색소 이름
         * @throws PdfException when the supplied object is not a name / 제공한 객체가 이름이 아닐 때
         */
        private static String colorant(PdfObject value) throws PdfException {
            if (value == null || value.type != PdfObject.Type.NAME) {
                throw PdfLexer.error("Expected PDF colourant name", 0);
            }
            return value.name();
        }

        /** Resolves an ICC stream, passing components directly to its alternate when required. / ICC 스트림을 읽고 필요하면 대체 공간에 성분을 그대로 넘긴다.
         * @param reference ICC profile stream reference / ICC 프로파일 스트림 참조
         * @param depth current reference depth / 현재 참조 깊이
         * @return ICC colour conversion / ICC 색 변환
         * @throws IOException if the profile dictionary or the alternate cannot be resolved / 프로파일 사전 또는 대체 공간을 해석할 수 없을 때
         */
        private PdfColorSpace icc(PdfObject reference, int depth) throws IOException {
            if (reference.type != PdfObject.Type.REFERENCE) {
                throw PdfLexer.error("Expected an indirect ICC profile stream", 0);
            }
            PdfFile.Indirect stream = file.object(reference.reference());
            if (stream == null || stream.streamOffset < 0) {
                throw PdfLexer.error("Missing ICC profile stream", 0);
            }
            Map<String, PdfObject> entries = PdfCatalog.dictionary(stream.value, "ICC profile");
            PdfIccColor profile = PdfIccColor.read(file, stream, entries);
            if (profile.usesProfile()) {
                return profile;
            }
            PdfObject alternate = file.resolve(entries.get("Alternate"));
            if (PdfCatalog.missing(alternate)) {
                return profile.withAlternate(profile.deviceAlternate());
            }
            // ICC 대체 공간에서 장치 기본 대체를 다시 적용하면 DefaultRGB가 자신을 가리킬 수 있다.
            return profile.withAlternate(read(alternate, false, depth + 1));
        }
    }

    /** Applies a default space while preserving the device components and initial colour. / 장치 성분과 초기 색을 유지하면서 기본 대체 공간을 적용한다. */
    private static final class DefaultColor extends PdfColorSpace {
        /** Source device space whose conventions the caller uses. / 호출자가 사용하는 원래 장치 색 공간. */
        private final PdfDeviceColor device;
        /** Colour space used by the conversion. / 색 변환에서 사용할 대체 공간. */
        private final PdfColorSpace alternate;

        /** Wraps a compatible default colour space. / 호환되는 기본 대체 색 공간을 감싼다.
         * @param device original device space / 원래 장치 색 공간
         * @param alternate selected default / 선택한 기본 대체 공간
         */
        DefaultColor(PdfDeviceColor device, PdfColorSpace alternate) {
            super(device.ranges);
            this.device = device;
            this.alternate = alternate;
        }

        /** Uses the device space's initial component values in the replacement. / 장치 색 공간의 초기 성분 값을 대체 공간에 적용한다.
         * @return starting colour / 처음 색
         * @throws PdfException if the replacement cannot handle the input / 대체 공간이 입력을 처리하지 못할 때
         */
        Color initial() throws PdfException {
            return alternate.rgb(initialComponents());
        }

        /** Uses the starting values of the original device family. / 원래 장치 계열의 처음 값을 사용한다.
         * @return initial device components / 처음 장치 성분
         */
        double[] initialComponents() {
            return device.initialComponents();
        }

        /** Returns the underlying default replacement when eligible for blending. / 혼합에 적합할 경우 실제 기본 대체 공간을 반환한다.
         * @return process space or null / 프로세스 공간 또는 null
         */
        PdfColorSpace blendingSpace() {
            return alternate.blendingSpace();
        }

        /** Passes the original device values into the replacement conversion. / 기존 장치 성분을 대체 변환에 넘긴다.
         * @param values source device components / 원본 장치 성분
         * @return converted output colour / 변환한 출력 색
         * @throws PdfException if the replacement cannot handle the input / 대체 공간이 입력을 처리하지 못할 때
         */
        Color rgb(double[] values) throws PdfException {
            return alternate.rgb(bounded(values));
        }

        /** Includes the cost of converting through the default colour space. / 기본 대체 공간을 거치는 변환 작업량을 더한다.
         * @return estimated work units / 추정한 작업 단위
         */
        int work() {
            return 1 + alternate.work();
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
