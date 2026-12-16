package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Sample depths and auxiliary channels of a JPEG XL image (ISO/IEC 18181-1 D.3). / JPEG XL 이미지의 표본 깊이 및 보조 채널(ISO/IEC 18181-1 D.3). */
final class JpegXlSampleFormat {
    /** Distribution for integer sample depths. / 정수 표본 깊이 분포. */
    private static final int[] INTEGER_DEPTHS = {8, 10, 12, 1};
    /** Distribution for floating-point sample depths. / 부동 소수점 표본 깊이 분포. */
    private static final int[] FLOAT_DEPTHS = {32, 16, 24, 1};
    /** Additional bits per sample depth selector. / 표본 깊이 선택값별 추가 비트 수. */
    private static final int[] DEPTH_WIDTHS = {0, 0, 0, 6};
    /** Distribution bases for auxiliary channel counts. / 보조 채널 수의 분포 시작값. */
    private static final int[] COUNTS = {0, 1, 2, 1};
    /** Additional bits per auxiliary channel count selector. / 보조 채널 수 선택값별 추가 비트 수. */
    private static final int[] COUNT_WIDTHS = {0, 0, 4, 12};
    /** Distribution bases for channel downsampling. / 채널 다운샘플링 분포 시작값. */
    private static final int[] SHIFT_BASES = {0, 3, 4, 1};
    /** Additional bits per channel downsampling selector. / 채널 다운샘플링 선택값별 추가 비트 수. */
    private static final int[] SHIFT_WIDTHS = {0, 0, 0, 3};
    /** Distribution bases for the optional name length. / 선택 이름 길이의 분포 시작값. */
    private static final int[] NAME_BASES = {0, 0, 16, 48};
    /** Additional bits per name length selector. / 이름 길이 선택값별 추가 비트 수. */
    private static final int[] NAME_WIDTHS = {0, 4, 5, 10};
    /** Distribution bases for color filter array channel numbers. / 컬러 필터 배열의 채널 번호 분포 시작값. */
    private static final int[] CFA_BASES = {1, 0, 3, 19};
    /** Additional bits per color filter array channel selector. / 컬러 필터 배열 채널 선택값별 추가 비트 수. */
    private static final int[] CFA_WIDTHS = {0, 2, 4, 8};
    /** Shared encoding of format enumerations. / 형식 열거 값 공통 인코딩. */
    private static final int[] ENUM_BASES = {0, 1, 2, 18};
    /** Additional bits per enumeration selector. / 열거 선택값별 추가 비트 수. */
    private static final int[] ENUM_WIDTHS = {0, 0, 4, 6};
    /** Alpha channel type. / 알파 채널 종류. */
    static final int ALPHA = 0;
    /** Spot color channel type. / 별색 채널 종류. */
    static final int SPOT_COLOR = 2;
    /** Black ink plane in a CMYK image. / CMYK 이미지의 검정 잉크 평면. */
    static final int BLACK = 4;
    /** Color filter array channel type. / 컬러 필터 배열 채널 종류. */
    static final int CFA = 5;
    /** Optional extra channel type. / 선택 보조 채널 종류. */
    static final int OPTIONAL = 16;
    /** Default integer sample depth used by the image and default alpha channels. / 이미지와 기본 알파 채널의 정수 표본 기본 깊이. */
    private static final Depth DEFAULT_DEPTH = new Depth(8, 0);

    /** Sample format of the main image planes. / 주 이미지 평면의 표본 형식. */
    final Depth main;
    /** Whether a 16-bit signed modular representation is sufficient. / 16비트 부호 있는 모듈러 표현이 충분한지 여부. */
    final boolean modularShorts;
    /** Extra channels in codestream order. / 코드스트림 순서에 따른 보조 채널. */
    final List<ExtraChannel> channels;

    /** Records the validated sample layout. / 검증한 표본 배치를 기록한다. */
    private JpegXlSampleFormat(Depth main, boolean modularShorts, List<ExtraChannel> channels) {
        this.main = main;
        this.modularShorts = modularShorts;
        this.channels = Collections.unmodifiableList(channels);
    }

    /** Reads sample depths and extras after the image header prefix. / 이미지 헤더 앞부분 뒤에서 표본 깊이와 보조 채널을 읽는다. */
    static JpegXlSampleFormat read(JpegXlBits bits, JpegXlImageHeader header) throws MediaException {
        if (header.allDefault) {
            return new JpegXlSampleFormat(DEFAULT_DEPTH, true, Collections.<ExtraChannel>emptyList());
        }
        Depth main = readDepth(bits);
        boolean modularShorts = bits.read(1) != 0;
        int count = (int) bits.readU32(COUNTS, COUNT_WIDTHS);
        List<ExtraChannel> channels = new ArrayList<ExtraChannel>(count);
        for (int i = 0; i < count; i++) { // 코드스트림 순서의 각 보조 채널을 읽는다.
            channels.add(readChannel(bits));
        }
        return new JpegXlSampleFormat(main, modularShorts, channels);
    }

    /** Reads one supported auxiliary channel and its type-specific data. / 지원하는 보조 채널 하나와 종류별 데이터를 읽는다. */
    private static ExtraChannel readChannel(JpegXlBits bits) throws MediaException {
        if (bits.read(1) != 0) {
            return new ExtraChannel(ALPHA, DEFAULT_DEPTH, 0, "", false, null, 0);
        }
        int type = readEnum(bits);
        if (type > 6 && type != OPTIONAL) {
            throw corrupt("invalid JPEG XL extra channel type");
        }
        Depth depth = readDepth(bits);
        int shift = (int) bits.readU32(SHIFT_BASES, SHIFT_WIDTHS);
        if (shift > 3) {
            throw corrupt("unsupported JPEG XL extra channel downsampling");
        }
        int count = (int) bits.readU32(NAME_BASES, NAME_WIDTHS);
        byte[] bytes = new byte[count];
        for (int i = 0; i < count; i++) { // 이름의 각 바이트는 정렬과 무관하게 8비트씩 읽는다.
            bytes[i] = (byte) bits.read(8);
        }
        String name = new String(bytes, Charset.forName("UTF-8"));
        boolean associated = type == ALPHA && bits.read(1) != 0;
        float[] color = null;
        if (type == SPOT_COLOR) {
            color = new float[4];
            for (int i = 0; i < color.length; i++) { // 별색의 RGB와 불투명도를 차례대로 읽는다.
                color[i] = readFiniteHalf(bits);
            }
        }
        int cfa = type == CFA ? (int) bits.readU32(CFA_BASES, CFA_WIDTHS) : 0;
        return new ExtraChannel(type, depth, shift, name, associated, color, cfa);
    }

    /** Reads and validates integer and floating-point depth representations. / 정수와 부동 소수점 깊이 표현을 읽고 검증한다. */
    private static Depth readDepth(JpegXlBits bits) throws MediaException {
        boolean floating = bits.read(1) != 0;
        int total = (int) bits.readU32(floating ? FLOAT_DEPTHS : INTEGER_DEPTHS, DEPTH_WIDTHS);
        if (!floating) {
            if (total > 31) {
                throw corrupt("invalid JPEG XL integer sample depth");
            }
            return new Depth(total, 0);
        }
        int exponent = (int) bits.read(4) + 1;
        int mantissa = total - exponent - 1;
        if (exponent < 2 || exponent > 8 || mantissa < 2 || mantissa > 23) {
            throw corrupt("invalid JPEG XL floating-point sample depth");
        }
        return new Depth(total, exponent);
    }

    /** Reads a format enumeration from the shared distribution. / 공통 분포에서 형식 열거 값을 읽는다. */
    static int readEnum(JpegXlBits bits) throws MediaException {
        return (int) bits.readU32(ENUM_BASES, ENUM_WIDTHS);
    }

    /** Decodes a finite IEEE 754 binary16 value. / 유한 IEEE 754 binary16 값을 복호한다. */
    static float readFiniteHalf(JpegXlBits bits) throws MediaException {
        int field = (int) bits.read(16);
        int exponent = (field >>> 10) & 31;
        int fraction = field & 1023;
        if (exponent == 31) {
            throw corrupt("nonfinite JPEG XL metadata value");
        }
        float absolute = exponent == 0 ? Math.scalb((float) fraction, -24) : Math.scalb((float) (1024 + fraction), exponent - 25);
        return (field & 0x8000) == 0 ? absolute : -absolute;
    }

    /** Creates a corrupt codestream error. / 코드스트림 손상 오류를 만든다. */
    private static MediaException corrupt(String details) {
        return new MediaException(MediaException.Kind.CORRUPT, details);
    }

    /** Numeric representation of a sample plane. / 표본 평면의 수 표현. */
    static final class Depth {
        /** Bits per sample including sign and exponent for floating point. / 부동 소수점이면 부호와 지수를 포함한 표본 비트 수. */
        final int bits;
        /** Exponent width or zero for integers. / 지수 너비이며 정수이면 0. */
        final int exponent;

        /** Stores the checked sample representation. / 검증한 표본 표현을 보관한다. */
        Depth(int bits, int exponent) {
            this.bits = bits;
            this.exponent = exponent;
        }
    }

    /** Stored properties of one extra-channel plane. / 보조 채널 평면 하나의 저장 속성. */
    static final class ExtraChannel {
        /** Channel type from the codestream. / 코드스트림의 채널 종류. */
        final int type;
        /** Sample representation of this channel. / 이 채널의 표본 표현. */
        final Depth depth;
        /** Downsampling shift relative to the image dimensions. / 이미지 치수에 대한 다운샘플링 이동량. */
        final int shift;
        /** Optional decoded channel name. / 해석한 선택 채널 이름. */
        final String name;
        /** Whether an alpha channel is premultiplied. / 알파 채널이 사전 곱셈됐는지 여부. */
        final boolean associated;
        /** Spot color RGBA values, or null for other channel types. / 별색 RGBA 값. 다른 채널 종류면 null. */
        final float[] spotColor;
        /** Index of a color filter array channel. / 컬러 필터 배열 채널의 인덱스. */
        final int cfa;

        /** Records the parsed channel and its optional attributes. / 해석한 채널과 선택 속성을 보관한다. */
        ExtraChannel(int type, Depth depth, int shift, String name, boolean associated, float[] spotColor, int cfa) {
            this.type = type;
            this.depth = depth;
            this.shift = shift;
            this.name = name;
            this.associated = associated;
            this.spotColor = spotColor;
            this.cfa = cfa;
        }
    }
}
