package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Complete ImageMetadata bundle through its extension area, before custom transform data. / 사용자 변환 데이터 앞까지 확장 영역을 포함한 ImageMetadata 묶음. */
final class JpegXlImageMetadata {
    /** Default maximum display luminance in nits. / 니트 단위 기본 최대 표시 밝기. */
    private static final float DEFAULT_NITS = 255;
    /** Dimensions, orientation, preview and animation metadata. / 치수, 방향, 미리보기, 애니메이션 메타데이터. */
    final JpegXlImageHeader header;
    /** Main sample representation and extra channels. / 주 표본 표현과 보조 채널. */
    final JpegXlSampleFormat samples;
    /** Whether the coded image uses the absolute XYB color transform. / 부호화한 이미지가 절대 XYB 색 변환을 사용하는지 여부. */
    final boolean xyb;
    /** Intended color encoding signaled by the image. / 이미지가 지정한 사용 목적의 색 인코딩. */
    final Color color;
    /** Luminance range and linearity of the intended output. / 의도한 출력의 밝기 범위와 선형 구간. */
    final Tone tone;

    /** Associates the parsed image fields before the codestream's transform data. / 코드스트림 변환 데이터 앞의 해석 이미지 필드를 연결한다. */
    private JpegXlImageMetadata(JpegXlImageHeader header, JpegXlSampleFormat samples, boolean xyb, Color color, Tone tone) {
        this.header = header;
        this.samples = samples;
        this.xyb = xyb;
        this.color = color;
        this.tone = tone;
    }

    /** Reads image metadata from the signature and stops before the custom transform bundle. / 서명부터 이미지 메타데이터를 읽고 사용자 변환 묶음 앞에서 멈춘다. */
    static JpegXlImageMetadata read(JpegXlBits bits, JpegXlLevel level, DecodeLimits limits) throws MediaException {
        JpegXlImageHeader header = JpegXlImageHeader.read(bits, level, limits);
        JpegXlSampleFormat samples = JpegXlSampleFormat.read(bits, header);
        boolean xyb = header.allDefault || bits.read(1) != 0;
        Color color = header.allDefault ? Color.DEFAULT : Color.read(bits);
        Tone tone = header.extraFields ? Tone.read(bits) : Tone.DEFAULT;
        if (!header.allDefault) {
            skipExtensions(bits);
        }
        return new JpegXlImageMetadata(header, samples, xyb, color, tone);
    }

    /** Reads and skips each announced future extension's bit range. / 알린 향후 확장별 비트 범위를 읽고 건너뛴다. */
    private static void skipExtensions(JpegXlBits bits) throws MediaException {
        long total = 0;
        for (long mask = bits.readU64(); mask != 0; mask &= mask - 1) { // 설정한 비트마다 뒤따르는 확장 길이를 순서대로 합한다.
            long size = bits.readU64();
            if (size < 0 || size > Long.MAX_VALUE - total) {
                throw corrupt("invalid JPEG XL metadata extension length");
            }
            total += size;
        }
        bits.skip(total);
    }

    /** Returns an error for unsupported or invalid metadata syntax. / 지원되지 않거나 잘못된 메타데이터 구문에 대한 오류를 반환한다. */
    private static MediaException corrupt(String message) {
        return new MediaException(MediaException.Kind.CORRUPT, message);
    }

    /** Enumerated or ICC-based output color information. / 열거 값 또는 ICC 기반 출력 색상 정보. */
    static final class Color {
        /** Default RGB encoding with D65 white point, sRGB primaries and transfer function. / D65 백색점, sRGB 원색과 전달 함수를 사용하는 기본 RGB 인코딩. */
        static final Color DEFAULT = new Color(false, 0, 1, null, 1, null, 13, 0, 1);
        /** Distribution bases for packed signed chromaticity coordinates. / 부호 있는 색도 좌표를 포장한 분포 시작값. */
        private static final int[] XY_BASES = {0, 524288, 1048576, 2097152};
        /** Bits per chromaticity distribution selector. / 색도 분포 선택값별 비트 수. */
        private static final int[] XY_WIDTHS = {19, 19, 20, 21};
        /** Whether an embedded ICC profile follows the metadata and transform data. / ICC 프로파일이 메타데이터와 변환 데이터 뒤에 내장됐는지 여부. */
        final boolean icc;
        /** Channel encoding color space. / 채널 부호화 색 공간. */
        final int space;
        /** Enumerated white point, or zero when only the ICC defines it. / 열거 백색점이며 ICC만 정의하면 0. */
        final int white;
        /** Custom white point in millionths, or null. / 백만분율의 사용자 백색점 또는 null. */
        final int[] whiteXY;
        /** Enumerated primaries, or zero for a space without primaries. / 열거 원색이며 원색 없는 공간이면 0. */
        final int primaries;
        /** Custom red, green and blue coordinates in millionths, or null. / 백만분율 기준 사용자 빨강·녹색·파랑 좌표 또는 null. */
        final int[][] primaryXY;
        /** Transfer function enum or zero if defined by gamma or ICC. / 전달 함수 열거 값이며 감마 또는 ICC 지정이면 0. */
        final int transfer;
        /** Optional gamma exponent. / 선택 감마 지수. */
        final double gamma;
        /** Rendering intent code. / 렌더링 방식 코드. */
        final int intent;

        /** Records a complete color descriptor. / 완전한 색 정보 기술자를 기록한다. */
        Color(boolean icc, int space, int white, int[] whiteXY, int primaries, int[][] primaryXY, int transfer, double gamma, int intent) {
            this.icc = icc;
            this.space = space;
            this.white = white;
            this.whiteXY = whiteXY;
            this.primaries = primaries;
            this.primaryXY = primaryXY;
            this.transfer = transfer;
            this.gamma = gamma;
            this.intent = intent;
        }

        /** Reads the code of an ICC profile or a complete enumerated color encoding. / ICC 프로파일 표식 또는 완전한 열거 색 인코딩을 읽는다. */
        private static Color read(JpegXlBits bits) throws MediaException {
            if (bits.read(1) != 0) {
                return DEFAULT;
            }
            boolean icc = bits.read(1) != 0;
            int space = JpegXlSampleFormat.readEnum(bits);
            if (space > 3 || !icc && space == 3) {
                throw corrupt("invalid JPEG XL color space");
            }
            if (icc) {
                return new Color(true, space, 0, null, 0, null, 0, 0, 0);
            }
            int white = space == 2 ? 1 : JpegXlSampleFormat.readEnum(bits);
            if (white != 1 && white != 2 && white != 10 && white != 11) {
                throw corrupt("invalid JPEG XL white point");
            }
            int[] whiteXY = white == 2 ? readXY(bits) : null;
            int primaries = space == 0 ? JpegXlSampleFormat.readEnum(bits) : 0;
            int[][] primaryXY = null;
            if (primaries == 2) {
                primaryXY = new int[][] {readXY(bits), readXY(bits), readXY(bits)};
            } else if (space == 0 && primaries != 1 && primaries != 9 && primaries != 11) {
                throw corrupt("invalid JPEG XL color primaries");
            }
            int transfer = 0;
            double gamma = 0;
            if (space == 2) {
                gamma = 1.0 / 3;
            } else if (bits.read(1) != 0) {
                long coded = bits.read(24);
                if (coded * 8192 < 10000000 || coded > 10000000) {
                    throw corrupt("invalid JPEG XL gamma");
                }
                gamma = coded / 1e7;
            } else {
                transfer = JpegXlSampleFormat.readEnum(bits);
                if (transfer != 1 && transfer != 8 && transfer != 13 && transfer != 16 && transfer != 17 && transfer != 18) {
                    throw corrupt("invalid JPEG XL transfer function");
                }
            }
            int intent = JpegXlSampleFormat.readEnum(bits);
            if (intent > 3) {
                throw corrupt("invalid JPEG XL rendering intent");
            }
            return new Color(false, space, white, whiteXY, primaries, primaryXY, transfer, gamma, intent);
        }

        /** Decodes a pair of signed chromaticity coordinate units. / 부호 있는 색도 좌표 단위 두 개를 복호한다. */
        private static int[] readXY(JpegXlBits bits) throws MediaException {
            int x = (int) bits.readU32(XY_BASES, XY_WIDTHS);
            int y = (int) bits.readU32(XY_BASES, XY_WIDTHS);
            return new int[] {(x >>> 1) ^ -(x & 1), (y >>> 1) ^ -(y & 1)};
        }
    }

    /** Display luminance and tone mapping range values. / 표시 밝기와 톤 매핑 범위 값. */
    static final class Tone {
        /** Tone mapping values omitted by the codestream. / 코드스트림이 생략할 때 쓰는 톤 매핑 값. */
        static final Tone DEFAULT = new Tone(DEFAULT_NITS, 0, false, 0);
        /** Target maximum luminance. / 대상 최대 밝기. */
        final float maxNits;
        /** Target minimum luminance. / 대상 최소 밝기. */
        final float minNits;
        /** Whether the linear threshold is relative to the maximum luminance. / 선형 구간 경계가 최대 밝기에 상대적인지 여부. */
        final boolean relative;
        /** Linear threshold as a relative ratio or absolute luminance. / 상대 비율 또는 절대 밝기 단위의 선형 구간 경계. */
        final float linearBelow;

        /** Stores validated tone mapping values. / 검증한 톤 매핑 값을 보관한다. */
        Tone(float maxNits, float minNits, boolean relative, float linearBelow) {
            this.maxNits = maxNits;
            this.minNits = minNits;
            this.relative = relative;
            this.linearBelow = linearBelow;
        }

        /** Reads finite binary16 values and validates their luminance relationships. / 유한 binary16 값을 읽고 밝기 관계를 검사한다. */
        private static Tone read(JpegXlBits bits) throws MediaException {
            if (bits.read(1) != 0) {
                return DEFAULT;
            }
            float max = JpegXlSampleFormat.readFiniteHalf(bits);
            float min = JpegXlSampleFormat.readFiniteHalf(bits);
            boolean relative = bits.read(1) != 0;
            float linear = JpegXlSampleFormat.readFiniteHalf(bits);
            if (max <= 0 || min < 0 || min > max || linear < 0 || relative && linear > 1) {
                throw corrupt("invalid JPEG XL tone mapping");
            }
            return new Tone(max, min, relative, linear);
        }
    }
}
