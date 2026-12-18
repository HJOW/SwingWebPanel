package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Describes the reversible channel transforms in a Modular group header.
 * <p>
 * Modular 그룹 머리의 가역 채널 변환을 정의한다.
 */
abstract class JpegXlModularTransform {
    /** U32 starting channel bases. / U32 시작 채널의 시작값. */
    static final int[] START = {0, 8, 72, 1096};
    /** U32 starting channel bit widths. / U32 시작 채널의 비트 폭. */
    static final int[] START_BITS = {3, 6, 10, 13};
    /** RCT type bases. / 가역 색 변환 유형의 시작값. */
    private static final int[] RCT = {6, 0, 2, 10};
    /** RCT type bit widths. / 가역 색 변환 유형의 비트 폭. */
    private static final int[] RCT_BITS = {0, 2, 4, 6};
    /** Number of channels in a palette operation. / 팔레트 연산이 사용하는 채널 수. */
    private static final int[] PALETTE_CHANNELS = {1, 3, 4, 1};
    /** Bit widths of the palette channels field. / 팔레트 채널 필드의 비트 폭. */
    private static final int[] PALETTE_CHANNEL_BITS = {0, 0, 0, 13};
    /** Palette color count bases. / 팔레트 색상 개수의 시작값. */
    private static final int[] PALETTE_COLORS = {0, 256, 1280, 5376};
    /** Palette color count bit widths. / 팔레트 색상 개수의 비트 폭. */
    private static final int[] PALETTE_COLOR_BITS = {8, 10, 12, 16};
    /** Palette delta count bases. / 팔레트 차분 개수의 시작값. */
    private static final int[] PALETTE_DELTAS = {0, 1, 257, 1281};
    /** Palette delta count bit widths. / 팔레트 차분 개수의 비트 폭. */
    private static final int[] PALETTE_DELTA_BITS = {0, 8, 10, 16};

    /** Creates a reversible channel transform. / 가역 채널 변환을 만든다. */
    JpegXlModularTransform() {
    }

    /** Reads the next transform and its parameters. / 다음 변환 및 매개변수를 읽는다. */
    static JpegXlModularTransform read(JpegXlBits bits, int depth) throws MediaException {
        int type = (int) bits.read(2);
        if (type == 2) {
            return JpegXlSqueezeTransform.read(bits);
        }
        if (type == 3) {
            throw JpegXlFrameHeader.invalid("invalid Modular transform");
        }
        int begin = (int) bits.readU32(START, START_BITS);
        if (type == 0) {
            int mode = (int) bits.readU32(RCT, RCT_BITS);
            if (mode >= 42) {
                throw JpegXlFrameHeader.invalid("invalid reversible color transform");
            }
            return new ColorTransform(begin, mode);
        }
        int channels = (int) bits.readU32(PALETTE_CHANNELS, PALETTE_CHANNEL_BITS);
        int colors = (int) bits.readU32(PALETTE_COLORS, PALETTE_COLOR_BITS);
        int deltas = (int) bits.readU32(PALETTE_DELTAS, PALETTE_DELTA_BITS);
        int predictor = (int) bits.read(4);
        if (predictor >= 14) {
            throw JpegXlFrameHeader.invalid("invalid palette predictor");
        }
        return new JpegXlPaletteTransform(begin, channels, colors + deltas, deltas, predictor, depth);
    }

    /** Sets up the planes that will be read in the coded group. / 부호화한 그룹에서 읽을 평면을 준비한다. */
    abstract void prepare(Planes planes) throws MediaException;

    /** Restores samples and the previous set of planes. / 표본과 이전 평면 모음을 복원한다. */
    abstract void reverse(Planes planes, int[] parameters) throws MediaException;

    /** Mutable list of planes in coded or restored order. / 부호화 또는 복원 순서로 변하는 평면 목록. */
    static final class Planes {
        /** Plane definitions or samples in their current order. / 현재 순서의 평면 정의 또는 표본. */
        final List<Plane> items = new ArrayList<Plane>();
        /** Number of palette and other metadata planes at the beginning. / 앞에 놓인 팔레트 및 다른 메타데이터 평면 수. */
        int metadata;

        /** Checks that a range exists and has one common geometry and metadata class. / 범위의 존재, 공통 치수와 메타데이터 분류를 확인한다. */
        void checkRange(int begin, int count) throws MediaException {
            int end = begin + count;
            if (count < 1 || end > items.size() || (begin < metadata && end > metadata)) {
                throw JpegXlFrameHeader.invalid("invalid transform channel range");
            }
            Plane first = items.get(begin);
            // 변환 범위의 모든 평면이 첫 평면과 크기 및 이동량이 같은지 확인한다.
            for (int index = begin + 1; index < end; index++) {
                if (!first.sameShape(items.get(index))) {
                    throw JpegXlFrameHeader.invalid("transform channel dimensions differ");
                }
            }
        }

        /** Checks the intermediate sample budget without allocating plane arrays. / 평면 배열을 할당하지 않고 중간 표본 수 한도를 확인한다. */
        void checkSize(long limit) throws MediaException {
            long total = 0;
            // 평면 면적을 누적하며 화소 한도를 넘기 전에 중단한다.
            for (Plane plane : items) {
                long count = (long) plane.width * plane.height;
                if (count > Integer.MAX_VALUE || count > limit - total) {
                    throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL Modular transform sample limit exceeded");
                }
                total += count;
            }
        }
    }

    /** One channel plane and its geometry. / 채널 평면 하나와 그 크기. */
    static final class Plane {
        /** Number of samples per row. / 행당 표본 수. */
        final int width;
        /** Number of rows. / 행 수. */
        final int height;
        /** Horizontal sample shift, or -1 for palette metadata. / 가로 표본 시프트. 팔레트 메타데이터면 -1. */
        final int horizontal;
        /** Vertical sample shift, or -1 for palette metadata. / 세로 표본 시프트. 팔레트 메타데이터면 -1. */
        final int vertical;
        /** Row-major sample data, allocated only after all transforms are prepared. / 변환 준비 뒤에만 할당하는 행 우선 표본 자료. */
        int[] samples;

        /** Sets shape without allocating the sample array. / 표본 배열을 할당하지 않고 크기를 설정한다. */
        Plane(int width, int height, int horizontal, int vertical) {
            this.width = width;
            this.height = height;
            this.horizontal = horizontal;
            this.vertical = vertical;
        }

        /** Tests the size and sampling grid for a valid prediction relationship. / 유효한 예측 관계에 필요한 치수와 표본 격자를 확인한다. */
        boolean sameShape(Plane other) {
            return width == other.width && height == other.height && horizontal == other.horizontal && vertical == other.vertical;
        }

        /** Allocates the previously checked sample count. / 앞에서 확인한 개수만큼 표본을 할당한다. */
        void allocate() {
            samples = new int[width * height];
        }
    }

    /** Reversible color lifting and permutation of three adjacent planes. / 이웃 채널 세 개의 가역 색 리프팅 및 치환. */
    private static final class ColorTransform extends JpegXlModularTransform {
        /** Index of the first encoded plane. / 첫 부호화 평면의 인덱스. */
        private final int begin;
        /** The combined permutation and lifting mode. / 치환과 리프팅 방식을 결합한 값. */
        private final int mode;

        /** Stores the first plane and conversion mode. / 첫 평면과 변환 방식을 보관한다. */
        ColorTransform(int begin, int mode) {
            this.begin = begin;
            this.mode = mode;
        }

        /** Checks the three equal planes before decoding. / 복호 전에 크기가 같은 평면 세 개를 확인한다. */
        void prepare(Planes planes) throws MediaException {
            planes.checkRange(begin, 3);
        }

        /** Reverses color lifting using the codec's 32-bit signed sample arithmetic. / 코덱의 부호 있는 32비트 표본 산술로 색 리프팅을 역변환한다. */
        void reverse(Planes planes, int[] parameters) {
            int permutation = mode / 7;
            int lifting = mode % 7;
            int[] a = planes.items.get(begin).samples;
            int[] b = planes.items.get(begin + 1).samples;
            int[] c = planes.items.get(begin + 2).samples;
            int[] first = planes.items.get(begin + permutation % 3).samples;
            int[] second = planes.items.get(begin + (permutation + 1 + permutation / 3) % 3).samples;
            int[] third = planes.items.get(begin + (permutation + 2 - permutation / 3) % 3).samples;
            // 화소마다 가역 색 변환을 되돌려 순열에 맞는 채널에 기록한다.
            for (int index = 0; index < a.length; index++) {
                int x = a[index];
                int y = b[index];
                int z = c[index];
                if (lifting == 6) {
                    // YCoCg의 색차를 더하기 전에 두 번의 정수 리프팅을 되돌린다.
                    int t = x - (z >> 1);
                    int blue = t - (y >> 1);
                    x = blue + y;
                    y = t + z;
                    z = blue;
                } else {
                    if ((lifting & 1) != 0) {
                        z += x;
                    }
                    if (lifting >> 1 == 1) {
                        y += x;
                    } else if (lifting >> 1 == 2) {
                        y += (x + z) >> 1;
                    }
                }
                first[index] = x;
                second[index] = y;
                third[index] = z;
            }
        }
    }
}
