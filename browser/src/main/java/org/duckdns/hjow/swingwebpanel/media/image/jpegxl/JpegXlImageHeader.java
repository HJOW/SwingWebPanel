package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Dimensions, orientation, preview and animation information at the start of a JPEG XL image header (ISO/IEC 18181-1 D.1 to D.3).
 * <p>
 * JPEG XL 이미지 헤더 앞부분에 기록된 크기·방향·미리보기·애니메이션 정보(ISO/IEC 18181-1 D.1~D.3).
 */
final class JpegXlImageHeader {

    /** Bit widths selected by a full-size dimension field. / 전체 크기 필드가 선택하는 비트 너비. */
    private static final int[] SIZE_BITS = { 9, 13, 18, 30 };

    /** Preview dimension bases in units of eight pixels. / 8화소 단위 미리보기 치수의 시작 값. */
    private static final int[] PREVIEW_COMPACT_BASES = { 16, 32, 1, 33 };

    /** Bit widths for preview dimensions in units of eight pixels. / 8화소 단위 미리보기 치수의 비트 너비. */
    private static final int[] PREVIEW_COMPACT_BITS = { 0, 0, 5, 9 };

    /** Preview dimension bases in pixels. / 화소 단위 미리보기 치수의 시작 값. */
    private static final int[] PREVIEW_BASES = { 1, 65, 321, 1345 };

    /** Bit widths for full preview dimensions. / 미리보기 전체 치수의 비트 너비. */
    private static final int[] PREVIEW_BITS = { 6, 8, 10, 12 };

    /** Numerators for aspect ratio codes one through seven. / 종횡비 코드 1~7의 분자. */
    private static final int[] ASPECT_WIDTH = { 1, 6, 4, 3, 16, 5, 2 };

    /** Denominators for aspect ratio codes one through seven. / 종횡비 코드 1~7의 분모. */
    private static final int[] ASPECT_HEIGHT = { 1, 5, 3, 2, 9, 4, 1 };

    /** Stored width before applying orientation. / 방향 적용 전 저장 너비. */
    final int width;

    /** Stored height before applying orientation. / 방향 적용 전 저장 높이. */
    final int height;

    /** Image orientation in the range 1 to 8. / 1~8 범위의 이미지 방향. */
    final int orientation;

    /** Whether the metadata uses all default values. / 메타데이터가 모든 값을 기본값으로 쓰는지 여부. */
    final boolean allDefault;

    /** Whether the header contains extra image and tone-mapping fields. / 추가 이미지와 톤 매핑 필드가 있는지 여부. */
    final boolean extraFields;

    /** Optional recommended display dimensions. / 선택적으로 기록한 권장 표시 치수. */
    final Size intrinsic;

    /** Optional preview dimensions. / 선택적으로 기록한 미리보기 치수. */
    final Size preview;

    /** Optional animation timing. / 선택적으로 기록한 애니메이션 시계. */
    final Animation animation;

    /**
     * Records checked dimensions and orientation.
     * <p>
     * 검증한 크기와 방향을 저장한다.
     *
     * @param size stored dimensions / 저장 치수
     * @param orientation image orientation / 이미지 방향
     * @param allDefault whether all metadata fields use defaults / 모든 메타데이터의 기본값 사용 여부
     * @param extraFields whether extra metadata is present / 추가 메타데이터의 존재 여부
     * @param intrinsic optional recommended size / 선택적 권장 크기
     * @param preview optional preview size / 선택적 미리보기 크기
     * @param animation optional animation timing / 선택적 애니메이션 시계
     */
    private JpegXlImageHeader(Size size, int orientation, boolean allDefault, boolean extraFields, Size intrinsic, Size preview,
            Animation animation) {
        this.width = size.width;
        this.height = size.height;
        this.orientation = orientation;
        this.allDefault = allDefault;
        this.extraFields = extraFields;
        this.intrinsic = intrinsic;
        this.preview = preview;
        this.animation = animation;
    }

    /**
     * Reads through the optional animation header and leaves the next sample-format field in the bit reader.
     * <p>
     * 선택 애니메이션 헤더까지 읽고 이어지는 표본 형식 필드는 비트 판독기에 남겨 둔다.
     *
     * @param bits reader at the codestream start / 코드스트림 시작 위치의 판독기
     * @param level Main profile level / Main 프로필 레벨
     * @param limits decoder limits / 디코더 한도
     * @return checked header prefix / 검사한 헤더 앞부분
     * @throws MediaException if a field is invalid, truncated or exceeds the image size limits / 값이 잘못되었거나 잘렸거나 이미지 한도를 넘으면 발생
     */
    static JpegXlImageHeader read(JpegXlBits bits, JpegXlLevel level, DecodeLimits limits) throws MediaException {
        if (bits.read(16) != 0x0aff) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid JPEG XL codestream marker");
        }
        Size size = readSize(bits, false);
        level.validateSize(size.width, size.height);
        limits.checkImageSize(size.width, size.height);
        boolean allDefault = bits.read(1) != 0;
        // 기본 메타데이터는 추가 필드 플래그도 저장하지 않는다.
        boolean extraFields = !allDefault && bits.read(1) != 0;
        int orientation = extraFields ? 1 + (int) bits.read(3) : 1;
        // 세 선택 필드는 각 플래그 바로 뒤에 기록된다. 생략한 필드의 비트는 읽지 않는다.
        Size intrinsic = extraFields && bits.read(1) != 0 ? readSize(bits, false) : null;
        Size preview = extraFields && bits.read(1) != 0 ? readSize(bits, true) : null;
        Animation animation = extraFields && bits.read(1) != 0 ? Animation.read(bits) : null;
        return new JpegXlImageHeader(size, orientation, allDefault, extraFields, intrinsic, preview, animation);
    }

    /**
     * Returns the oriented image width.
     * <p>
     * 방향 적용 후의 이미지 너비를 돌려준다.
     *
     * @return displayed width / 표시 너비
     */
    int displayWidth() {
        return orientation >= 5 ? height : width;
    }

    /**
     * Returns the oriented image height.
     * <p>
     * 방향 적용 후의 이미지 높이를 돌려준다.
     *
     * @return displayed height / 표시 높이
     */
    int displayHeight() {
        return orientation >= 5 ? width : height;
    }

    /**
     * Reads dimensions in the SizeHeader or PreviewHeader representation.
     * <p>
     * SizeHeader 또는 PreviewHeader 형식에서 치수를 읽는다.
     *
     * @param bits image bits / 이미지 비트
     * @param preview whether the preview representation is used / 미리보기 형식 사용 여부
     * @return checked dimensions / 검사한 치수
     * @throws MediaException if the size is truncated or outside its format / 치수가 잘렸거나 형식 범위를 넘으면 발생
     */
    private static Size readSize(JpegXlBits bits, boolean preview) throws MediaException {
        boolean multiplesOfEight = bits.read(1) != 0;
        long height = dimension(bits, preview, multiplesOfEight);
        int ratio = (int) bits.read(3);
        // 종횡비 코드가 0일 때만 너비를 읽는다. 계산한 너비는 형변환하기 전에 범위를 검사한다.
        long width = ratio == 0 ? dimension(bits, preview, multiplesOfEight)
                : height * ASPECT_WIDTH[ratio - 1] / ASPECT_HEIGHT[ratio - 1];
        long maximum = preview ? 4096 : Integer.MAX_VALUE;
        if (width > maximum || height > maximum) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XL size outside header range");
        }
        return new Size((int) width, (int) height);
    }

    /**
     * Reads a stored dimension in the representation selected by the size header.
     * <p>
     * 크기 머리가 선택한 형식에 따라 저장 치수 하나를 읽는다.
     *
     * @param bits image bits / 이미지 비트
     * @param preview whether to read a preview size / 미리보기 치수 읽기 여부
     * @param multiplesOfEight whether to use the compact encoding / 8의 배수 축약 형식 사용 여부
     * @return dimension in pixels / 화소 단위 치수
     * @throws MediaException if the dimension is truncated / 치수가 잘렸을 때 발생
     */
    private static long dimension(JpegXlBits bits, boolean preview, boolean multiplesOfEight) throws MediaException {
        if (preview) {
            return multiplesOfEight ? bits.readU32(PREVIEW_COMPACT_BASES, PREVIEW_COMPACT_BITS) * 8
                    : bits.readU32(PREVIEW_BASES, PREVIEW_BITS);
        }
        if (multiplesOfEight) {
            return (bits.read(5) + 1) * 8;
        }
        return 1 + bits.read(SIZE_BITS[(int) bits.read(2)]);
    }

    /** Pixel dimensions in storage order. / 저장 방향의 화소 치수. */
    static final class Size {
        /** Width in pixels. / 너비의 화소 수. */
        final int width;

        /** Height in pixels. / 높이의 화소 수. */
        final int height;

        /**
         * Creates a size.
         * <p>
         * 치수를 만든다.
         *
         * @param width width in pixels / 너비의 화소 수
         * @param height height in pixels / 높이의 화소 수
         */
        Size(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }

    /** Tick rate, loop count and timecode flag for an animated image. / 애니메이션의 틱 속도·반복 횟수·시각 코드 플래그. */
    static final class Animation {
        /** Tick rate numerator bases. / 틱 속도 분자의 시작 값. */
        private static final int[] NUMERATOR_BASES = { 100, 1000, 1, 1 };

        /** Tick rate numerator bit widths. / 틱 속도 분자의 비트 너비. */
        private static final int[] NUMERATOR_BITS = { 0, 0, 10, 30 };

        /** Tick rate denominator bases. / 틱 속도 분모의 시작 값. */
        private static final int[] DENOMINATOR_BASES = { 1, 1001, 1, 1 };

        /** Tick rate denominator bit widths. / 틱 속도 분모의 비트 너비. */
        private static final int[] DENOMINATOR_BITS = { 0, 0, 8, 10 };

        /** Starting value for every loop-count distribution. / 반복 횟수에서 각 범위의 시작 값. */
        private static final int[] LOOP_BASES = { 0, 0, 0, 0 };

        /** Loop-count bit widths. / 반복 횟수의 비트 너비. */
        private static final int[] LOOP_BITS = { 0, 3, 16, 32 };

        /** Numerator of ticks per second. / 초당 틱 수의 분자. */
        final int numerator;

        /** Denominator of ticks per second. / 초당 틱 수의 분모. */
        final int denominator;

        /** Repeat count, with zero indicating no fixed end. / 반복 횟수. 0이면 종료 횟수가 정해져 있지 않다. */
        final long loops;

        /** Whether frame headers carry timecodes. / 프레임 헤더의 시각 코드 사용 여부. */
        final boolean timecodes;

        /**
         * Creates the animation timing information.
         * <p>
         * 애니메이션 시계 정보를 만든다.
         *
         * @param numerator tick rate numerator / 틱 속도 분자
         * @param denominator tick rate denominator / 틱 속도 분모
         * @param loops repeat count / 반복 횟수
         * @param timecodes whether frames include timecodes / 프레임의 시각 코드 사용 여부
         */
        private Animation(int numerator, int denominator, long loops, boolean timecodes) {
            this.numerator = numerator;
            this.denominator = denominator;
            this.loops = loops;
            this.timecodes = timecodes;
        }

        /**
         * Reads the four parts of the AnimationHeader bundle.
         * <p>
         * AnimationHeader 번들의 네 부분을 읽는다.
         *
         * @param bits image bits / 이미지 비트
         * @return animation timing / 애니메이션 시계
         * @throws MediaException if a field is truncated / 필드가 잘렸을 때 발생
         */
        static Animation read(JpegXlBits bits) throws MediaException {
            int numerator = (int) bits.readU32(NUMERATOR_BASES, NUMERATOR_BITS);
            int denominator = (int) bits.readU32(DENOMINATOR_BASES, DENOMINATOR_BITS);
            long loops = bits.readU32(LOOP_BASES, LOOP_BITS);
            return new Animation(numerator, denominator, loops, bits.read(1) != 0);
        }
    }
}
