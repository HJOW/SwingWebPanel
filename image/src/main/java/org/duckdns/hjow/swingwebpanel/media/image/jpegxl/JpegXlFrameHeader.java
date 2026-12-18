package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads the JPEG XL frame bundle before its group table.
 * <p>
 * 그룹 목록 바로 앞까지 JPEG XL 프레임 묶음을 읽는다.
 */
final class JpegXlFrameHeader {

    /** Frame type for displayed or composited frames. / 화면 표시 또는 합성 프레임 유형. */
    static final int REGULAR = 0;
    /** A lower-resolution DC reference frame. / 저해상도 DC 참조 프레임. */
    static final int DC = 1;
    /** A frame only used as a source by another frame. / 다른 프레임의 원본으로만 사용하는 프레임. */
    static final int REFERENCE = 2;
    /** A displayed frame without progressive rendering. / 점진 렌더링을 적용하지 않는 표시 프레임. */
    static final int SKIP_PROGRESSIVE = 3;
    /** Frame carries a synthetic noise model. / 프레임에 합성 입자 모델이 들어 있다. */
    static final long NOISE = 1;
    /** Frame carries a patch dictionary. / 프레임에 패치 사전이 들어 있다. */
    static final long PATCHES = 2;
    /** Frame carries spline curves. / 프레임에 스플라인 곡선이 들어 있다. */
    static final long SPLINES = 16;
    /** Indicates that the frame uses a previous DC frame. / 이전 DC 프레임을 이용한다는 플래그. */
    static final long USE_DC = 32;
    /** Frame flag disabling the adaptive DC filter. / 적응 DC 필터를 끄는 프레임 플래그. */
    static final long SKIP_DC_SMOOTHING = 128;
    /** Frame replacement blend mode. / 프레임 교체 합성 모드. */
    private static final Blend REPLACE = new Blend(0, 0, false, 0);
    /** Bases for the crop dimensions and signed origin. / 자르기 크기 및 부호 있는 원점 필드의 시작값. */
    private static final int[] CROP_BASES = {0, 256, 2304, 18688};
    /** Widths for the crop dimensions and signed origin. / 자르기 크기 및 부호 있는 원점 필드의 비트 폭. */
    private static final int[] CROP_WIDTHS = {8, 11, 14, 30};
    /** Name-length distribution bases. / 이름 길이 분포의 시작값. */
    private static final int[] NAME_BASES = {0, 0, 16, 48};
    /** Name-length distribution widths. / 이름 길이 분포의 폭. */
    private static final int[] NAME_WIDTHS = {0, 4, 5, 10};
    /** Blend mode distribution bases. / 합성 방식 분포의 시작값. */
    private static final int[] BLEND_BASES = {0, 1, 2, 3};
    /** Blend mode distribution widths. / 합성 방식 분포의 폭. */
    private static final int[] BLEND_WIDTHS = {0, 0, 0, 2};
    /** Alpha channel selection widths. / 알파 채널 선택 비트 폭. */
    private static final int[] ALPHA_WIDTHS = {0, 0, 0, 3};
    /** Duration distribution bases. / 지속 시간 분포의 시작값. */
    private static final int[] DURATION_BASES = {0, 1, 0, 0};
    /** Duration distribution widths. / 지속 시간 분포의 비트 폭. */
    private static final int[] DURATION_WIDTHS = {0, 0, 8, 32};

    /** Frame type controlling the subsequent optional fields. / 다음 선택 필드를 결정하는 프레임 유형. */
    int type = REGULAR;
    /** True for Modular, false for VarDCT. / 모듈러면 참이고 VarDCT이면 거짓. */
    boolean modular;
    /** Frame processing flags. / 프레임 처리 플래그. */
    long flags;
    /** True when color is encoded as YCbCr. / 색이 YCbCr로 부호화되면 참. */
    boolean ycbcr;
    /** Horizontal and vertical source subsampling codes. / 원본 가로·세로 서브샘플링 부호. */
    final int[] chroma = new int[3];
    /** Frame upsampling factor. / 프레임 확대 배율. */
    int upsampling = 1;
    /** Upsampling factors of the auxiliary channels. / 보조 채널 확대 배율. */
    final int[] extraUpsampling;
    /** Group size exponent above 128, up to three. / 128을 기준으로 0~3인 그룹 크기 지수. */
    int groupShift = 1;
    /** XYB quantization matrix scales for X and B. / XYB의 X 및 B 양자화 행렬 배율. */
    int xQuant = 3, bQuant = 2;
    /** Right shifts for progressive passes. / 점진 패스의 오른쪽 시프트 수. */
    int[] passShifts = {0};
    /** Progressive display upsampling factors. / 점진 표시 확대 배율. */
    int[] passUpsampling = new int[0];
    /** Pass index at which each progressive resizing is available. / 각 점진 크기 조정이 가능해지는 패스 인덱스. */
    int[] passEnds = new int[0];
    /** DC pyramid level, zero for other frames. / DC 피라미드 깊이. 다른 프레임이면 0. */
    int dcLevel;
    /** Signed frame origin in the canvas. / 캔버스에서 프레임의 부호 있는 원점. */
    int x, y;
    /** Frame dimensions before decoding scale and padding. / 복호 배율과 패딩 이전 프레임 치수. */
    int width, height;
    /** Main color blend description. / 주 색 채널 합성 설명. */
    Blend blend = REPLACE;
    /** Auxiliary channel blend descriptions. / 보조 채널 합성 설명. */
    final Blend[] extraBlends;
    /** Duration in the image animation ticks. / 이미지 애니메이션 틱 단위의 지속 시간. */
    long duration;
    /** Optional frame timecode carried as unsigned bits. / 부호 없는 비트로 기록한 선택 프레임 타임코드. */
    long timecode;
    /** True for the last visible frame. / 마지막 표시 프레임이면 참. */
    boolean last = true;
    /** Slot to save for use by a later frame. / 이후 프레임에서 사용하기 위한 저장 슬롯. */
    int reference;
    /** True when the reference is stored in the source color space. / 원본 색 공간에 참조를 저장할 때 참. */
    boolean saveBeforeColor;
    /** UTF-8 layer name bytes. / UTF-8 레이어 이름 바이트. */
    byte[] name = new byte[0];
    /** Postfilter coefficients and iterations. / 후처리 필터의 계수와 반복 수. */
    JpegXlLoopFilter filter = JpegXlLoopFilter.DEFAULT;
    /** Optional patch dictionary read before the global DC fields. / 전역 DC 필드 앞에서 읽는 선택 패치 사전. */
    JpegXlPatches patches;
    /** Optional curve instructions read before the global DC fields. / 전역 DC 필드 앞에서 읽는 선택 곡선 명령. */
    JpegXlSplines splines;

    /** Reads the patch dictionary and curves in their global DC order. / 전역 DC 순서에 따라 패치 사전과 곡선을 읽는다. */
    void readEffects(JpegXlBits bits, JpegXlFrameGroups.Layout layout) throws MediaException {
        if ((flags & PATCHES) != 0) {
            patches = new JpegXlPatches(bits, layout.blocksX * 8, layout.blocksY * 8, extraUpsampling.length);
        }
        if ((flags & SPLINES) != 0) {
            splines = new JpegXlSplines(bits, JpegXlUpsampling.divideUp(outputWidth(), upsampling),
                    JpegXlUpsampling.divideUp(outputHeight(), upsampling));
        }
    }

    /** Sets canvas dimensions and default channel values. / 캔버스 치수 및 기본 채널 값을 설정한다. */
    private JpegXlFrameHeader(JpegXlImageMetadata image, boolean preview) {
        width = preview ? image.header.preview.width : image.header.width;
        height = preview ? image.header.preview.height : image.header.height;
        int channels = image.samples.channels.size();
        extraUpsampling = new int[channels];
        Arrays.fill(extraUpsampling, 1);
        extraBlends = new Blend[channels];
        Arrays.fill(extraBlends, REPLACE);
    }

    /** Consumes one frame bundle and leaves the reader at its group table. / 프레임 묶음 하나를 읽고 판독기를 그룹 목록 위치에 둔다. */
    static JpegXlFrameHeader read(JpegXlBits bits, JpegXlImageMetadata image, boolean preview, DecodeLimits limits)
            throws MediaException {
        JpegXlFrameHeader frame = new JpegXlFrameHeader(image, preview);
        if (bits.read(1) != 0) {
            return frame;
        }
        frame.type = (int) bits.read(2);
        if (preview && frame.type != REGULAR) {
            throw invalid("preview is not a regular frame");
        }
        frame.readEncoding(bits, image);
        if (frame.type != REFERENCE) {
            frame.readPasses(bits);
        }
        if (frame.type == DC) {
            frame.dcLevel = (int) bits.read(2) + 1;
        }
        frame.readComposition(bits, image, preview, limits);
        int length = (int) bits.readU32(NAME_BASES, NAME_WIDTHS);
        frame.name = new byte[length];
        for (int index = 0; index < length; index++) { // 문자열의 UTF-8 바이트를 그대로 보존한다.
            frame.name[index] = (byte) bits.read(8);
        }
        frame.filter = JpegXlLoopFilter.read(bits, frame.modular);
        JpegXlImageMetadata.skipExtensions(bits);
        return frame;
    }

    /** Reads the color transform, upsampling and encoding-specific fields. / 색 변환, 확대 및 부호화 방식별 필드를 읽는다. */
    private void readEncoding(JpegXlBits bits, JpegXlImageMetadata image) throws MediaException {
        modular = bits.read(1) != 0;
        flags = bits.readU64();
        ycbcr = !image.xyb && bits.read(1) != 0;
        if ((flags & USE_DC) == 0) {
            if (ycbcr) {
                for (int index = 0; index < chroma.length; index++) { // 성분별 서브샘플링을 기록한다.
                    chroma[index] = (int) bits.read(2);
                }
            }
            upsampling = 1 << (int) bits.read(2);
            // 보조 채널마다 확대 배율을 읽고 색 채널 배율보다 작지 않은지 확인한다.
            for (int channel = 0; channel < extraUpsampling.length; channel++) {
                int exponent = (int) bits.read(2) + image.samples.channels.get(channel).shift;
                if (exponent > 3 || (1 << exponent) < upsampling) {
                    throw invalid("invalid extra channel upsampling");
                }
                extraUpsampling[channel] = 1 << exponent;
            }
        }
        if (modular) {
            groupShift = (int) bits.read(2);
        }
        if (!modular && image.xyb) {
            xQuant = (int) bits.read(3);
            bQuant = (int) bits.read(3);
        } else {
            xQuant = 2;
            bQuant = 2;
        }
    }

    /** Returns the chroma shift of a component relative to the most detailed component. / 가장 세밀한 성분을 기준으로 각 성분의 색차 시프트를 구한다. */
    int chromaShift(int channel, boolean horizontal) {
        int directional = horizontal ? 2 : 3;
        int maximum = 0;
        // 해당 축을 부표본화하는 모드가 하나라도 있는지 살펴 기준 이동량을 정한다.
        for (int mode : chroma) {
            if (mode == 1 || mode == directional) {
                maximum = 1;
            }
        }
        return maximum - (chroma[channel] == 1 || chroma[channel] == directional ? 1 : 0);
    }

    /** Returns display-domain width of the frame, including a DC-only frame's level. / DC 전용 프레임의 레벨을 반영한 출력 너비를 반환한다. */
    int outputWidth() {
        return JpegXlUpsampling.divideUp(width, 1 << (3 * dcLevel));
    }

    /** Returns display-domain height of the frame, including a DC-only frame's level. / DC 전용 프레임의 레벨을 반영한 출력 높이를 반환한다. */
    int outputHeight() {
        return JpegXlUpsampling.divideUp(height, 1 << (3 * dcLevel));
    }

    /** Reads progressive pass layout and checks increasing pass and decreasing scale sequences. / 점진 패스 배치와 오름차순 패스·내림차순 배율을 검증한다. */
    private void readPasses(JpegXlBits bits) throws MediaException {
        int choice = (int) bits.read(2);
        int passes = choice == 3 ? 4 + (int) bits.read(3) : choice + 1;
        if (passes == 1) {
            return;
        }
        int levels = (int) bits.read(2);
        if (levels == 3) {
            levels = 3 + (int) bits.read(1);
        }
        if (levels > passes) {
            throw invalid("too many progressive scales");
        }
        passShifts = new int[passes];
        passUpsampling = new int[levels];
        passEnds = new int[levels];
        for (int pass = 0; pass < passes - 1; pass++) { // 최종 패스의 시프트는 0으로 고정된다.
            passShifts[pass] = (int) bits.read(2);
        }
        int previousScale = 16;
        // 점진 해상도 단계의 축소 배율을 읽으며 점점 작아지는지 확인한다.
        for (int level = 0; level < levels; level++) {
            int scale = 1 << (int) bits.read(2);
            if (scale >= previousScale) {
                throw invalid("progressive scales are not decreasing");
            }
            passUpsampling[level] = scale;
            previousScale = scale;
        }
        int previousPass = -1;
        // 각 해상도 단계가 완성되는 패스 번호를 오름차순으로 읽는다.
        for (int level = 0; level < levels; level++) {
            int end = (int) bits.read(2);
            if (end == 3) {
                end = (int) bits.read(3);
            }
            if (end <= previousPass || end >= passes) {
                throw invalid("invalid progressive pass index");
            }
            passEnds[level] = end;
            previousPass = end;
        }
    }

    /** Reads the crop, blending, timing and stored-reference behavior. / 자르기, 합성, 시간 및 참조 저장 동작을 읽는다. */
    private void readComposition(JpegXlBits bits, JpegXlImageMetadata image, boolean preview, DecodeLimits limits)
            throws MediaException {
        boolean displayed = type == REGULAR || type == SKIP_PROGRESSIVE;
        boolean cropped = type != DC && bits.read(1) != 0;
        boolean partial = false;
        if (cropped) {
            if (displayed) {
                x = signed(bits.readU32(CROP_BASES, CROP_WIDTHS));
                y = signed(bits.readU32(CROP_BASES, CROP_WIDTHS));
            }
            long croppedWidth = bits.readU32(CROP_BASES, CROP_WIDTHS);
            long croppedHeight = bits.readU32(CROP_BASES, CROP_WIDTHS);
            if (croppedWidth == 0 || croppedHeight == 0) {
                throw invalid("empty frame crop");
            }
            limits.checkImageSize(croppedWidth, croppedHeight);
            if (croppedWidth > Integer.MAX_VALUE || croppedHeight > Integer.MAX_VALUE) {
                throw invalid("frame crop exceeds integer dimensions");
            }
            partial = displayed && (x > 0 || y > 0 || croppedWidth + x < width || croppedHeight + y < height);
            width = (int) croppedWidth;
            height = (int) croppedHeight;
        }
        if (displayed) {
            blend = Blend.read(bits, extraBlends.length, partial);
            boolean replaceAll = blend.mode == 0;
            // 보조 채널별 합성 방식을 읽고 모두 단순 교체인지 함께 확인한다.
            for (int channel = 0; channel < extraBlends.length; channel++) {
                extraBlends[channel] = Blend.read(bits, extraBlends.length, partial);
                replaceAll &= extraBlends[channel].mode == 0;
            }
            if (preview && (!replaceAll || cropped)) {
                throw invalid("cropped or blended preview");
            }
            if (image.header.animation != null) {
                duration = bits.readU32(DURATION_BASES, DURATION_WIDTHS);
                if (image.header.animation.timecodes) {
                    timecode = bits.read(32);
                }
            }
            last = bits.read(1) != 0;
        } else {
            last = false;
        }
        if (type != DC && !last) {
            reference = (int) bits.read(2);
        }
        if (type == DC) {
            saveBeforeColor = true;
        } else if (type == REFERENCE || (!last && (duration == 0 || reference != 0) && blend.mode == 0 && !partial)) {
            saveBeforeColor = bits.read(1) != 0;
            if (type == REFERENCE && !saveBeforeColor && (width < image.header.width || height < image.header.height)) {
                throw invalid("cropped reference saved after color transform");
            }
        }
    }

    /** Restores the signed origin from the low-bit sign code. / 하위 비트 부호로 원점의 부호 있는 값을 복원한다. */
    private static int signed(long value) {
        return (int) ((value >>> 1) ^ -(value & 1));
    }

    /** Creates a malformed frame diagnostic. / 손상된 프레임의 진단을 만든다. */
    static MediaException invalid(String detail) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XL frame: " + detail);
    }

    /** Blend mode and optional source and alpha information. / 합성 모드와 선택 원본 및 알파 정보. */
    static final class Blend {
        /** Blending operation number. / 합성 연산 번호. */
        final int mode;
        /** Extra channel used as alpha. / 알파로 사용하는 보조 채널. */
        final int alpha;
        /** True to clamp the alpha or multiply values. / 알파 또는 곱 연산 값을 제한하면 참. */
        final boolean clamp;
        /** Previous frame slot. / 이전 프레임 슬롯. */
        final int source;

        /** Stores the decoded fields of this blend. / 해석한 합성 필드를 보관한다. */
        Blend(int mode, int alpha, boolean clamp, int source) {
            this.mode = mode;
            this.alpha = alpha;
            this.clamp = clamp;
            this.source = source;
        }

        /** Reads the mode and the fields required for this frame's bounds. / 방식과 프레임 범위에 필요한 필드를 해석한다. */
        static Blend read(JpegXlBits bits, int channels, boolean partial) throws MediaException {
            int mode = (int) bits.readU32(BLEND_BASES, BLEND_WIDTHS);
            if (mode > 4) {
                throw invalid("invalid blend mode");
            }
            boolean usesAlpha = channels > 0 && (mode == 2 || mode == 3);
            int alpha = usesAlpha ? (int) bits.readU32(BLEND_BASES, ALPHA_WIDTHS) : 0;
            if (usesAlpha && alpha >= channels) {
                throw invalid("invalid blend alpha channel");
            }
            boolean clamp = (usesAlpha || mode == 4) && bits.read(1) != 0;
            int source = mode != 0 || partial ? (int) bits.read(2) : 0;
            return new Blend(mode, alpha, clamp, source);
        }
    }
}
