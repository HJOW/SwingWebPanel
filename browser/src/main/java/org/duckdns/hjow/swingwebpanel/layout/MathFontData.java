package org.duckdns.hjow.swingwebpanel.layout;

import java.nio.ByteBuffer;

/**
 * Reads design-unit metrics from the OpenType MATH table of an sfnt font.
 * sfnt 글꼴의 OpenType MATH 표에서 디자인 단위의 치수를 읽는다.
 */
final class MathFontData {

    /** MathValueRecord indices in the order of the OpenType MathConstants table. OpenType MathConstants 표 순서의 MathValueRecord 번호. */
    enum Metric {
        /** Formula line leading. 수식 줄 여백. */
        MATH_LEADING,
        /** Position of the math axis above a text baseline. 텍스트 기준선 위의 수학 축. */
        AXIS_HEIGHT,
        /** Accent base height. 장식 기반 높이. */
        ACCENT_BASE_HEIGHT,
        /** Base height at which accents flatten. 장식을 평평하게 할 기반 높이. */
        FLATTENED_ACCENT_BASE_HEIGHT,
        /** Minimum subscript shift. 아래첨자 최소 이동량. */
        SUBSCRIPT_SHIFT_DOWN,
        /** Maximum height of the top of a subscript. 아래첨자 상단 최대 높이. */
        SUBSCRIPT_TOP_MAX,
        /** Minimum drop below the base's bottom. 기반 하단 아래의 최소 이동량. */
        SUBSCRIPT_BASELINE_DROP_MIN,
        /** Minimum superscript shift. 위첨자 최소 이동량. */
        SUPERSCRIPT_SHIFT_UP,
        /** Minimum superscript shift in compact positioning. 압축 모드 위첨자 최소 이동량. */
        SUPERSCRIPT_SHIFT_UP_CRAMPED,
        /** Minimum superscript bottom clearance. 위첨자 하단 최소 간격. */
        SUPERSCRIPT_BOTTOM_MIN,
        /** Maximum superscript displacement below the top of the base. 기반 상단 아래의 위첨자 최대 이동량. */
        SUPERSCRIPT_BASELINE_DROP_MAX,
        /** Minimum gap between the two scripts of a pair. 위아래 첨자 사이 최소 간격. */
        SUB_SUPERSCRIPT_GAP_MIN,
        /** Maximum bottom height of the upper script when both are present. 쌍 첨자의 위첨자 하단 최대 높이. */
        SUPERSCRIPT_BOTTOM_MAX_WITH_SUBSCRIPT,
        /** Extra width after a script. 첨자 뒤 간격. */
        SPACE_AFTER_SCRIPT,
        /** Minimum gap above the base of a large operator. 큰 연산자 위 한계의 최소 간격. */
        UPPER_LIMIT_GAP_MIN,
        /** Minimum rise of the upper limit baseline. 위 한계 기준선 최소 상승량. */
        UPPER_LIMIT_BASELINE_RISE_MIN,
        /** Minimum gap below the base of a large operator. 큰 연산자 아래 한계의 최소 간격. */
        LOWER_LIMIT_GAP_MIN,
        /** Minimum drop of the lower limit baseline. 아래 한계 기준선 최소 하강량. */
        LOWER_LIMIT_BASELINE_DROP_MIN,
        /** Top shift in a stack. 묶음 윗항 이동량. */
        STACK_TOP_SHIFT_UP,
        /** Top shift in a display stack. 표시형 묶음 윗항 이동량. */
        STACK_TOP_DISPLAY_STYLE_SHIFT_UP,
        /** Bottom shift in a stack. 묶음 아랫항 이동량. */
        STACK_BOTTOM_SHIFT_DOWN,
        /** Bottom shift in a display stack. 표시형 묶음 아랫항 이동량. */
        STACK_BOTTOM_DISPLAY_STYLE_SHIFT_DOWN,
        /** Minimum gap in a stack. 묶음의 최소 간격. */
        STACK_GAP_MIN,
        /** Minimum gap in a display stack. 표시형 묶음의 최소 간격. */
        STACK_DISPLAY_STYLE_GAP_MIN,
        /** Top shift in a stretch stack. 늘이는 묶음의 윗항 이동량. */
        STRETCH_STACK_TOP_SHIFT_UP,
        /** Bottom shift in a stretch stack. 늘이는 묶음의 아랫항 이동량. */
        STRETCH_STACK_BOTTOM_SHIFT_DOWN,
        /** Minimum upper clearance in a stretch stack. 늘이는 묶음의 위쪽 최소 간격. */
        STRETCH_STACK_GAP_ABOVE_MIN,
        /** Minimum lower clearance in a stretch stack. 늘이는 묶음의 아래쪽 최소 간격. */
        STRETCH_STACK_GAP_BELOW_MIN,
        /** Numerator shift in an inline fraction. 인라인 분수의 분자 이동량. */
        FRACTION_NUMERATOR_SHIFT_UP,
        /** Numerator shift in a display fraction. 표시형 분수의 분자 이동량. */
        FRACTION_NUMERATOR_DISPLAY_STYLE_SHIFT_UP,
        /** Denominator shift in an inline fraction. 인라인 분수의 분모 이동량. */
        FRACTION_DENOMINATOR_SHIFT_DOWN,
        /** Denominator shift in a display fraction. 표시형 분수의 분모 이동량. */
        FRACTION_DENOMINATOR_DISPLAY_STYLE_SHIFT_DOWN,
        /** Minimum gap between the numerator and rule. 분자와 분수선의 최소 간격. */
        FRACTION_NUMERATOR_GAP_MIN,
        /** Minimum gap above a display fraction rule. 표시형 분수선 위 최소 간격. */
        FRACTION_NUM_DISPLAY_STYLE_GAP_MIN,
        /** Default fraction rule thickness. 기본 분수선 굵기. */
        FRACTION_RULE_THICKNESS,
        /** Minimum gap between the rule and denominator. 분수선과 분모의 최소 간격. */
        FRACTION_DENOMINATOR_GAP_MIN,
        /** Minimum gap below a display fraction rule. 표시형 분수선 아래 최소 간격. */
        FRACTION_DENOM_DISPLAY_STYLE_GAP_MIN,
        /** Horizontal gap in a skewed fraction. 비스듬한 분수의 가로 간격. */
        SKEWED_FRACTION_HORIZONTAL_GAP,
        /** Vertical gap in a skewed fraction. 비스듬한 분수의 세로 간격. */
        SKEWED_FRACTION_VERTICAL_GAP,
        /** Gap before an overbar. 윗줄의 간격. */
        OVERBAR_VERTICAL_GAP,
        /** Thickness of an overbar. 윗줄 굵기. */
        OVERBAR_RULE_THICKNESS,
        /** Extra ascent above an overbar. 윗줄 위의 추가 높이. */
        OVERBAR_EXTRA_ASCENDER,
        /** Gap before an underbar. 아랫줄 간격. */
        UNDERBAR_VERTICAL_GAP,
        /** Thickness of an underbar. 아랫줄 굵기. */
        UNDERBAR_RULE_THICKNESS,
        /** Extra descent below an underbar. 아랫줄 아래의 추가 높이. */
        UNDERBAR_EXTRA_DESCENDER,
        /** Gap of an inline radical. 인라인 근호의 덮개선 간격. */
        RADICAL_VERTICAL_GAP,
        /** Gap of a display radical. 표시형 근호의 덮개선 간격. */
        RADICAL_DISPLAY_STYLE_VERTICAL_GAP,
        /** Thickness of a radical overbar. 근호 덮개선 굵기. */
        RADICAL_RULE_THICKNESS,
        /** Extra ascent above a radical. 근호 위의 추가 높이. */
        RADICAL_EXTRA_ASCENDER,
        /** Space before a root degree. 근호 지수 전의 간격. */
        RADICAL_KERN_BEFORE_DEGREE,
        /** Signed space after a root degree. 부호가 있는 근호 지수 뒤 간격. */
        RADICAL_KERN_AFTER_DEGREE
    }

    /** The four initial parts of MathConstants preceding the MathValueRecord sequence. MathValueRecord 배열에 앞서는 MathConstants의 처음 네 필드. */
    private static final int RECORD_START = 8;
    /** Number of design units per em from the font header. 글꼴 헤더의 em당 디자인 단위 개수. */
    private final int unitsPerEm;
    /** The bounded, read-only MathConstants subtable. 길이 제한이 적용된 읽기 전용 MathConstants 부표. */
    private final ByteBuffer constants;

    /**
     * Holds a validated MathConstants subtable. 유효성이 확인된 MathConstants 부표를 보관한다.
     * @param unitsPerEm design units per em / em당 디자인 단위
     * @param constants MathConstants subtable / MathConstants 부표
     */
    private MathFontData(int unitsPerEm, ByteBuffer constants) {
        this.unitsPerEm = unitsPerEm;
        this.constants = constants;
    }

    /**
     * Opens the MATH table of a usable sfnt font. 사용할 수 있는 sfnt 글꼴의 MATH 표를 연다.
     * @param sfnt TrueType or OpenType sfnt bytes / TrueType 또는 OpenType sfnt 바이트
     * @return data, or null when unavailable or malformed / 데이터. 없거나 잘못됐으면 null
     */
    static MathFontData read(byte[] sfnt) {
        if (sfnt == null || sfnt.length < 12) {
            return null;
        }
        int tables = ((sfnt[4] & 255) << 8) | (sfnt[5] & 255);
        if (tables > (sfnt.length - 12) / 16) {
            return null;
        }
        try {
            ByteBuffer math = table(sfnt, "MATH");
            ByteBuffer head = table(sfnt, "head");
            if (math == null || head == null || head.limit() < 20 || math.limit() < 10 || math.getShort(0) != 1) {
                return null;
            }
            int units = head.getShort(18) & 0xffff;
            int off = math.getShort(4) & 0xffff;
            int length = RECORD_START + 4 * Metric.values().length + 2;
            if (units < 16 || units > 16384 || off < 10 || off > math.limit() - length) {
                return null;
            }
            math.position(off);
            math.limit(off + length);
            return new MathFontData(units, math.slice().asReadOnlyBuffer());
        } catch (IndexOutOfBoundsException badDirectory) {
            return null;
        }
    }

    /**
     * Returns a bounded view over an sfnt table directory entry. sfnt 디렉터리 항목의 범위 안으로 제한한 표 뷰를 반환한다.
     * @param data sfnt bytes / sfnt 바이트
     * @param tag sfnt table name / sfnt 표 이름
     * @return bounded view or null when absent or out of bounds / 범위를 제한한 뷰. 없거나 범위를 벗어나면 null
     */
    private static ByteBuffer table(byte[] data, String tag) {
        int[] range = GlyphSubstitution.table(data, tag);
        if (range == null || range[0] < 0 || range[1] < 0 || range[0] > data.length - range[1]) {
            return null;
        }
        return ByteBuffer.wrap(data, range[0], range[1]).slice();
    }

    /**
     * Reads a signed metric in CSS pixels from the design-unit record.
     * 디자인 단위 레코드의 부호 있는 치수를 CSS 픽셀로 읽는다.
     * @param metric the design-unit metric / 디자인 단위 치수
     * @param fontSize font size in CSS pixels / CSS 픽셀 단위 글꼴 크기
     * @return signed metric in CSS pixels / 부호 있는 CSS 픽셀 치수
     */
    double value(Metric metric, double fontSize) {
        return constants.getShort(RECORD_START + 4 * metric.ordinal()) * fontSize / unitsPerEm;
    }

    /**
     * Returns the aggregate scale supplied for a script depth. 첨자 깊이에 지정한 누적 배율을 반환한다.
     * @param second whether to use the second depth scale / 두 번째 깊이 배율이면 true
     * @return the scale factor or NaN if unusable / 배율. 사용할 수 없으면 NaN
     */
    double scriptScale(boolean second) {
        int percent = constants.getShort(second ? 2 : 0);
        return percent > 0 ? percent / 100.0 : Double.NaN;
    }

    /**
     * Reads the minimum display-operator size. 표시형 큰 연산자의 최소 높이를 읽는다.
     * @param fontSize font size in CSS pixels / CSS 픽셀 단위 글꼴 크기
     * @return minimum glyph advance in CSS pixels / CSS 픽셀 단위 글리프 최소 진행 크기
     */
    double displayOperatorMinHeight(double fontSize) {
        return (constants.getShort(6) & 0xffff) * fontSize / unitsPerEm;
    }

    /**
     * Returns the fraction of radical height by which the degree is raised. 근호 높이를 기준으로 지수에 적용하는 상승 비율을 반환한다.
     * @return degree raise factor / 지수 상승 비율
     */
    double radicalDegreeRaise() {
        return (constants.getShort(constants.limit() - 2) & 0xffff) / 100.0;
    }
}
