package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Arrays;

/** Reads JPEG 2000 coding and quantization parameters at one header level. / JPEG 2000의 한 머리부에서 부호화·양자화 매개변수를 읽는다. */
final class PdfJpxOptions {
    /** Coding default marker. / 기본 부호화 마커. */
    private static final int COD = 0xFF52;
    /** Component coding override marker. / 성분별 부호화 재정의 마커. */
    private static final int COC = 0xFF53;
    /** Quantization default marker. / 기본 양자화 마커. */
    private static final int QCD = 0xFF5C;
    /** Component quantization override marker. / 성분별 양자화 재정의 마커. */
    private static final int QCC = 0xFF5D;
    /** Region-of-interest maximum shift marker. / 관심 영역 최대 이동 마커. */
    private static final int RGN = 0xFF5E;
    /** Maximum number of quality layers admitted for a tile. / 한 타일에서 허용하는 최대 품질 계층 수. */
    private static final int MAX_LAYERS = 256;
    /** Maximum number of wavelet decompositions in a Part 1 codestream. / Part 1 코드스트림에서 허용하는 최대 웨이블릿 분해 수. */
    private static final int MAX_LEVELS = 32;

    /** Optional coding rules common to all components in this header. / 이 머리부의 모든 성분에 공통인 선택 부호화 규칙. */
    private Coding coding;
    /** Optional default step sizes for all image components. / 모든 이미지 성분의 선택 기본 단계 크기. */
    private Quantization quantization;
    /** Sparse component coding overrides. / 성분별 선택 부호화 재정의. */
    private final Style[] styles;
    /** Sparse component quantization overrides. / 성분별 선택 양자화 재정의. */
    private final Quantization[] quantizations;
    /** Component ROI declarations, with minus one for absent declarations. / 성분별 ROI 선언, 선언하지 않으면 -1. */
    private final int[] shifts;

    /** Starts a set of header-level parameters for a bounded image component count. / 크기가 제한된 이미지 성분 수에 맞춰 머리부 매개변수 집합을 시작한다.
     * @param components frame component count / 프레임 성분 수
     */
    PdfJpxOptions(int components) {
        styles = new Style[components];
        quantizations = new Quantization[components];
        shifts = new int[components];
        Arrays.fill(shifts, -1);
    }

    /** Reads a recognized coding, quantization or ROI marker in the current header. / 현재 머리부에서 알려진 부호화·양자화·ROI 마커를 읽는다.
     * @param marker two-byte marker number / 두 바이트 마커 번호
     * @param fields exact marker segment contents / 마커 세그먼트의 정확한 내용
     * @return true for a recognized parameter marker / 처리한 매개변수 마커이면 true
     * @throws PdfException on invalid, repeated or truncated configuration / 구성 오류·중복 또는 잘림 시
     */
    boolean read(int marker, PdfJpxCursor fields) throws PdfException {
        int start = fields.position();
        switch (marker) {
            case COD:
                requireEmpty(coding, start);
                coding = Coding.read(fields);
                break;
            case COC: {
                int component = component(fields);
                requireEmpty(styles[component], start);
                int flags = fields.u8();
                if ((flags & ~1) != 0) {
                    throw PdfLexer.error("Invalid PDF JPEG 2000 component coding flags", fields.position() - 1);
                }
                styles[component] = Style.read(fields, flags == 1);
                break;
            }
            case QCD:
                requireEmpty(quantization, start);
                quantization = Quantization.read(fields);
                break;
            case QCC: {
                int component = component(fields);
                requireEmpty(quantizations[component], start);
                quantizations[component] = Quantization.read(fields);
                break;
            }
            case RGN: {
                int component = component(fields);
                if (shifts[component] >= 0 || fields.u8() != 0) {
                    throw PdfLexer.error("Invalid or duplicate PDF JPEG 2000 RGN declaration", start);
                }
                shifts[component] = fields.u8();
                break;
            }
            default:
                return false;
        }
        if (fields.remaining() != 0) {
            throw PdfLexer.error("Incorrect PDF JPEG 2000 parameter segment length", start);
        }
        return true;
    }

    /** Selects tile overrides before main-header defaults and checks effective sub-band counts. / 주 머리부 기본값보다 타일 재정의를 우선해 적용하고 서브밴드 개수를 검증한다.
     * @param main main header settings when resolving a tile header, or null for the main header / 타일 머리부 해석 시 주 머리부 설정, 주 머리부이면 null
     * @return complete coding and quantization configuration / 완성한 부호화·양자화 구성
     * @throws PdfException if defaults or enough step sizes are missing / 기본값 또는 필요한 단계 크기가 누락되었을 때
     */
    Effective resolve(PdfJpxOptions main) throws PdfException {
        Coding selected = coding != null || main == null ? coding : main.coding;
        Quantization defaultSteps = quantization != null || main == null ? quantization : main.quantization;
        if (selected == null || defaultSteps == null) {
            throw PdfLexer.error("Missing PDF JPEG 2000 COD or QCD defaults", 0);
        }
        Style[] selectedStyles = new Style[styles.length];
        Quantization[] selectedSteps = new Quantization[quantizations.length];
        int[] selectedShifts = new int[shifts.length];
        // 타일의 성분별 설정, 타일 공통, 주 성분별, 주 공통 순서로 고른다.
        for (int i = 0; i < styles.length; i++) {
            Style inheritedStyle = main == null || coding != null ? null : main.styles[i];
            Quantization inheritedSteps = main == null || quantization != null ? null : main.quantizations[i];
            Style style = styles[i] != null ? styles[i] : inheritedStyle != null ? inheritedStyle : selected.style;
            Quantization steps = quantizations[i] != null ? quantizations[i] : inheritedSteps != null ? inheritedSteps : defaultSteps;
            if (style.reversible != (steps.mode == 0)) {
                throw PdfLexer.error("Incompatible PDF JPEG 2000 transform and quantization styles", 0);
            }
            if (steps.mode != 1 && steps.steps.length < 1 + 3 * style.levels) {
                throw PdfLexer.error("Missing PDF JPEG 2000 quantization steps for coding style", 0);
            }
            selectedStyles[i] = style;
            selectedSteps[i] = steps;
            int shift = shifts[i] >= 0 || main == null ? shifts[i] : main.shifts[i];
            selectedShifts[i] = Math.max(0, shift);
        }
        return new Effective(selected, selectedStyles, selectedSteps, selectedShifts);
    }

    /** Reads a Part 1 component index with width determined by Csiz. / Csiz에 따라 읽기 너비가 정해지는 Part 1 성분 색인을 해석한다.
     * @param fields marker segment fields / 마커 세그먼트 필드
     * @return validated component index / 검증한 성분 색인
     * @throws PdfException if the component number or size is invalid / 성분 번호 또는 크기가 잘못되었을 때
     */
    private int component(PdfJpxCursor fields) throws PdfException {
        int index = styles.length < 257 ? fields.u8() : fields.u16();
        if (index >= styles.length) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 parameter component index", fields.position());
        }
        return index;
    }

    /** Rejects a repeated parameter definition in one header. / 한 머리부에서 같은 매개변수를 다시 정의하면 거부한다.
     * @param oldValue previously stored value, or null / 전에 저장한 값 또는 null
     * @param offset current marker segment position / 현재 마커 세그먼트 위치
     * @throws PdfException if a definition already exists / 이미 정의가 있을 때
     */
    private static void requireEmpty(Object oldValue, int offset) throws PdfException {
        if (oldValue != null) {
            throw PdfLexer.error("Duplicate PDF JPEG 2000 parameter marker", offset);
        }
    }

    /** Effective options available independently for every tile component. / 타일 성분마다 독립적으로 쓸 최종 매개변수. */
    static final class Effective {
        /** Header-wide progression and packet settings. / 머리부 전체의 패킷 순서와 설정. */
        final Coding coding;
        /** Effective style for each component. / 각 성분의 최종 부호화 설정. */
        final Style[] styles;
        /** Effective quantization for each component. / 각 성분의 최종 양자화 설정. */
        final Quantization[] quantizations;
        /** Maxshift value by component, with zero indicating no shift. / 성분별 Maxshift 값, 이동이 없으면 0. */
        final int[] shifts;

        /** Takes validated component parameter arrays. / 검증한 성분 매개변수 배열을 받는다.
         * @param coding header-wide coding flags / 머리부 전체의 부호화 플래그
         * @param styles component coding settings / 성분별 부호화 설정
         * @param quantizations component quantization settings / 성분별 양자화 설정
         * @param shifts component ROI shifts / 성분별 ROI 이동량
         */
        Effective(Coding coding, Style[] styles, Quantization[] quantizations, int[] shifts) {
            this.coding = coding;
            this.styles = styles;
            this.quantizations = quantizations;
            this.shifts = shifts;
        }
    }

    /** Parameters common to all components in the COD marker. / COD 마커에서 모든 성분의 공통 매개변수. */
    static final class Coding {
        /** Scod flags including SOP and EPH. / SOP와 EPH를 포함한 Scod 플래그. */
        final int flags;
        /** Packet progression order from zero through four. / 0~4의 패킷 진행 순서. */
        final int progression;
        /** Number of quality layers. / 품질 계층 수. */
        final int layers;
        /** Whether the three-component transform is active. / 세 성분 변환이 활성화되었는지 여부. */
        final boolean colorTransform;
        /** Whether the tile uses an explicit Part 2 component transform. / 타일이 명시적인 2부 성분 변환을 사용하는지 여부. */
        final boolean arrayTransform;
        /** Default component coding style for this header. / 이 머리부의 기본 성분 부호화 설정. */
        final Style style;

        /** Stores validated coding parameters and the default component style. / 검증한 부호화 매개변수와 기본 성분 설정을 보관한다.
         * @param flags Scod packet flags / Scod 패킷 플래그
         * @param progression packet progression order / 패킷 진행 순서
         * @param layers quality layer count / 품질 계층 수
         * @param colorTransform transform selector from SGcod / SGcod의 변환 선택값
         * @param style default component coding style / 기본 성분 부호화 설정
         */
        private Coding(int flags, int progression, int layers, int colorTransform, Style style) {
            this.flags = flags;
            this.progression = progression;
            this.layers = layers;
            this.colorTransform = colorTransform == 1;
            arrayTransform = colorTransform == 2;
            this.style = style;
        }

        /** Reads a COD segment after removing its marker and length. / 마커와 길이를 뺀 COD 세그먼트를 읽는다.
         * @param fields marker payload / 마커 본문
         * @return validated header-wide settings / 검증한 머리부 공통 설정
         * @throws PdfException if an option is invalid or excessive / 옵션 오류 또는 한도 초과 시
         */
        static Coding read(PdfJpxCursor fields) throws PdfException {
            int flags = fields.u8();
            int progression = fields.u8();
            int layers = fields.u16();
            int colorTransform = fields.u8();
            if ((flags & ~7) != 0 || progression > 4 || layers == 0 || colorTransform > 2) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 COD flags or progression", fields.position() - 5);
            }
            if (layers > MAX_LAYERS) {
                throw PdfLexer.limit("PDF JPEG 2000 quality layer count exceeds its limit", fields.position() - 3);
            }
            return new Coding(flags, progression, layers, colorTransform, Style.read(fields, (flags & 1) != 0));
        }
    }

    /** Code block and precinct grid settings for an individual component. / 성분 하나의 코드 블록·프리싱트 격자 설정. */
    static final class Style {
        /** Number of allowed spatial decomposition levels. / 허용한 공간 분해 단계 수. */
        final int levels;
        /** Base-two exponent of the code block width. / 코드 블록 너비의 2진 지수. */
        final int logWidth;
        /** Base-two exponent of the code block height. / 코드 블록 높이의 2진 지수. */
        final int logHeight;
        /** Packet coding block style flags. / 패킷 코드 블록 부호화 플래그. */
        final int blockFlags;
        /** Whether this component uses the integer 5/3 transform. / 이 성분이 정수 5/3 변환을 사용하는지 여부. */
        final boolean reversible;
        /** Packed precinct width and height indices by resolution. / 해상도별 프리싱트 너비와 높이 지수의 압축 값. */
        final int[] precincts;

        /** Stores validated parameters for this component. / 검증한 성분의 매개변수를 보관한다.
         * @param levels decomposition levels / 분해 단계 수
         * @param logWidth code block width exponent / 코드 블록 너비 지수
         * @param logHeight code block height exponent / 코드 블록 높이 지수
         * @param blockFlags code block coder flags / 코드 블록 부호화 플래그
         * @param reversible whether to use the reversible transform / 가역 변환 사용 여부
         * @param precincts packed precinct indices / 압축 프리싱트 지수
         */
        private Style(int levels, int logWidth, int logHeight, int blockFlags, boolean reversible, int[] precincts) {
            this.levels = levels;
            this.logWidth = logWidth;
            this.logHeight = logHeight;
            this.blockFlags = blockFlags;
            this.reversible = reversible;
            this.precincts = precincts;
        }

        /** Reads SPcod or SPcoc using the optional precinct field flag. / 선택 프리싱트 필드 플래그를 적용해 SPcod 또는 SPcoc를 읽는다.
         * @param fields marker bytes after flags and general settings / 플래그와 공통 설정 뒤의 마커 바이트
         * @param explicit whether precinct dimensions are recorded / 프리싱트 치수가 기록되어 있는지 여부
         * @return complete component style / 완성한 성분 설정
         * @throws PdfException on illegal block dimensions, flags, or transform values / 코드 블록 치수·플래그 또는 변환 값이 잘못되었을 때
         */
        static Style read(PdfJpxCursor fields, boolean explicit) throws PdfException {
            int levels = fields.u8();
            int width = (fields.u8() & 15) + 2;
            int height = (fields.u8() & 15) + 2;
            int flags = fields.u8();
            int transform = fields.u8();
            if (levels > MAX_LEVELS || width > 10 || height > 10 || width + height > 12 || (flags & ~63) != 0 || transform > 1) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 coding style", fields.position() - 5);
            }
            int[] precincts = new int[levels + 1];
            if (explicit) {
                // 가장 낮은 해상도를 제외하고 각 축의 프리싱트 지수는 양수여야 한다.
                for (int i = 0; i <= levels; i++) {
                    int precinct = fields.u8();
                    if (i != 0 && ((precinct & 15) == 0 || (precinct >>> 4) == 0)) {
                        throw PdfLexer.error("Invalid PDF JPEG 2000 precinct exponent", fields.position() - 1);
                    }
                    precincts[i] = precinct;
                }
            } else {
                Arrays.fill(precincts, 255);
            }
            return new Style(levels, width, height, flags, transform == 1, precincts);
        }
    }

    /** Quantization style, precision guard and raw exponent/mantissa fields. / 양자화 방식, 정밀도 보호 비트와 원래 지수·가수 필드. */
    static final class Quantization {
        /** Zero for reversible, one for scalar derived, two for scalar expounded. / 가역은 0, 스칼라 유도는 1, 스칼라 직접은 2. */
        final int mode;
        /** Number of guard bits. / 보호 비트 수. */
        final int guard;
        /** Raw values with the exponent in the high five bits and mantissa in the low eleven. / 상위 다섯 비트가 지수이고 하위 열한 비트가 가수인 원래 값. */
        final int[] steps;

        /** Stores the defined quantization rule and step list. / 선언한 양자화 규칙과 단계 목록을 보관한다.
         * @param mode quantization style / 양자화 방식
         * @param guard guard bit count / 보호 비트 수
         * @param steps raw exponent and mantissa words / 원래 지수와 가수 값
         */
        private Quantization(int mode, int guard, int[] steps) {
            this.mode = mode;
            this.guard = guard;
            this.steps = steps;
        }

        /** Reads quantization fields using the declared style's step width. / 선언한 방식의 단계 너비로 양자화 필드를 읽는다.
         * @param fields marker payload after any component index / 선택 성분 색인 뒤의 마커 본문
         * @return parsed quantization rule / 해석한 양자화 규칙
         * @throws PdfException if fields are truncated or invalid / 필드 잘림 또는 오류 시
         */
        static Quantization read(PdfJpxCursor fields) throws PdfException {
            int control = fields.u8();
            int mode = control & 31;
            int width = mode == 0 ? 1 : 2;
            int count = fields.remaining() / width;
            if (mode > 2 || count == 0 || count > MAX_LEVELS * 3 + 1 || fields.remaining() != count * width || (mode == 1 && count != 1)) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 quantization settings", fields.position() - 1);
            }
            int[] steps = new int[count];
            // 가역 방식에서 한 바이트 지수를 두 바이트 지수·가수 표현의 상위 비트에 맞춘다.
            for (int i = 0; i < count; i++) {
                steps[i] = mode == 0 ? (fields.u8() & 0xF8) << 8 : fields.u16();
            }
            return new Quantization(mode, control >>> 5, steps);
        }
    }
}
