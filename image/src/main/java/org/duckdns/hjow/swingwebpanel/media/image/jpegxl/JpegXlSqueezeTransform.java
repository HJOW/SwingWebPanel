package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Inverts JPEG XL Modular horizontal and vertical squeezes.
 * <p>
 * JPEG XL Modular 수평 및 수직 스퀴즈를 역변환한다.
 */
final class JpegXlSqueezeTransform extends JpegXlModularTransform {
    /** Implicit target preview size in unsqueezed channel coordinates. / 스퀴즈 이전 채널 좌표 기준 암시 미리보기 목표 크기. */
    private static final int TARGET = 8;
    /** U32 starts for the number of explicit operations. / 명시 연산 개수의 U32 시작값. */
    private static final int[] COUNTS = {0, 1, 9, 41};
    /** U32 widths of the number of operations. / 연산 개수의 U32 비트 폭. */
    private static final int[] COUNT_BITS = {0, 4, 6, 8};
    /** U32 starting values of the number of channels in one operation. / 연산 하나의 채널 개수에 대한 U32 시작값. */
    private static final int[] CHANNELS = {1, 2, 3, 4};
    /** U32 bit widths of the number of channels. / 채널 개수 필드의 U32 비트 폭. */
    private static final int[] CHANNEL_BITS = {0, 0, 0, 4};

    /** Operations in forward application order. / 정방향 적용 순서의 연산. */
    private final List<Step> steps;

    /** Stores the parsed steps, or an empty list for implicit steps. / 해석한 연산을 보관한다. 빈 목록은 암시 연산을 뜻한다. */
    private JpegXlSqueezeTransform(List<Step> steps) {
        this.steps = steps;
    }

    /** Reads the step directions, placements and channel ranges. / 연산 방향과 배치 및 채널 범위를 읽는다. */
    static JpegXlSqueezeTransform read(JpegXlBits bits) throws MediaException {
        int count = (int) bits.readU32(COUNTS, COUNT_BITS);
        List<Step> steps = new ArrayList<Step>(count);
        // 명시된 squeeze 단계의 방향, 잔차 배치와 채널 범위를 읽는다.
        for (int index = 0; index < count; index++) {
            boolean horizontal = bits.read(1) != 0;
            boolean inPlace = bits.read(1) != 0;
            int begin = (int) bits.readU32(START, START_BITS);
            int channels = (int) bits.readU32(CHANNELS, CHANNEL_BITS);
            steps.add(new Step(horizontal, inPlace, begin, channels));
        }
        return new JpegXlSqueezeTransform(steps);
    }

    /** Applies the forward shape changes before decoding data. / 자료 복호 전에 정방향 평면 크기 변화를 적용한다. */
    void prepare(Planes planes) throws MediaException {
        if (steps.isEmpty()) {
            makeDefaults(planes);
        }
        for (Step step : steps) { // 복호 순서에서 평균 평면과 잔차 평면의 위치를 계산한다.
            step.prepare(planes);
        }
    }

    /** Reconstructs each squeezed pair of planes in reverse order. / 스퀴즈 평면 쌍을 역순으로 복원한다. */
    void reverse(Planes planes, int[] parameters) {
        // 적용의 역순으로 각 단계를 되돌린다.
        for (int index = steps.size() - 1; index >= 0; index--) {
            steps.get(index).reverse(planes);
        }
    }

    /** Computes directions and affected channels for an implicit squeeze. / 암시 스퀴즈의 방향과 대상 채널을 계산한다. */
    private void makeDefaults(Planes planes) throws MediaException {
        int start = planes.metadata;
        int count = planes.items.size() - start;
        if (count < 1) {
            throw JpegXlFrameHeader.invalid("no channels for default squeeze");
        }
        Plane first = planes.items.get(start);
        int width = first.width;
        int height = first.height;
        if (count > 2 && planes.items.get(start + 1).width == width && planes.items.get(start + 1).height == height) {
            steps.add(new Step(true, false, start + 1, 2));
            steps.add(new Step(false, false, start + 1, 2));
        }
        if (width <= height && height > TARGET) {
            steps.add(new Step(false, true, start, count));
            height = averageSize(height);
        }
        // 가로와 세로가 목표 크기 이하가 될 때까지 번갈아 절반으로 줄이는 단계를 추가한다.
        while (width > TARGET || height > TARGET) {
            if (width > TARGET) {
                steps.add(new Step(true, true, start, count));
                width = averageSize(width);
            }
            if (height > TARGET) {
                steps.add(new Step(false, true, start, count));
                height = averageSize(height);
            }
        }
    }

    /** Rounds half a channel size upward without integer overflow. / 정수 오버플로 없이 채널 크기의 절반을 올림한다. */
    private static int averageSize(int size) {
        return (size >>> 1) + (size & 1);
    }

    /** Predicts a residual according to the monotone trend of neighboring averages. / 이웃 평균의 단조 경향에 따라 잔차를 예측한다. */
    static long tendency(long previous, long average, long next) {
        if (previous >= average && average >= next) {
            long difference = (4 * previous - 3 * next - average + 6) / 12;
            if (difference - (difference & 1) > 2 * (previous - average)) {
                difference = 2 * (previous - average) + 1;
            }
            if (difference + (difference & 1) > 2 * (average - next)) {
                difference = 2 * (average - next);
            }
            return difference;
        }
        if (previous <= average && average <= next) {
            long difference = (4 * previous - 3 * next - average - 6) / 12;
            if (difference + (difference & 1) < 2 * (previous - average)) {
                difference = 2 * (previous - average) - 1;
            }
            if (difference - (difference & 1) < 2 * (average - next)) {
                difference = 2 * (average - next);
            }
            return difference;
        }
        return 0;
    }

    /** A horizontal or vertical split of a contiguous channel range. / 연속 채널 범위의 수평 또는 수직 분할. */
    private static final class Step {
        /** True for a split along the X axis. / 가로축 분할이면 참. */
        private final boolean horizontal;
        /** True to insert residuals directly after the affected planes. / 대상 평면 바로 뒤에 잔차를 넣으면 참. */
        private final boolean inPlace;
        /** Index of the first affected plane. / 대상 첫 평면의 인덱스. */
        private final int first;
        /** Number of planes affected by this step. / 이 연산에서 처리하는 평면 수. */
        private final int count;
        /** Original channel definitions captured before applying this step. / 이 연산을 적용하기 전에 저장한 원래 채널 정의. */
        private Plane[] originals;

        /** Stores the split parameters. / 분할 매개변수를 보관한다. */
        Step(boolean horizontal, boolean inPlace, int first, int count) {
            this.horizontal = horizontal;
            this.inPlace = inPlace;
            this.first = first;
            this.count = count;
        }

        /** Replaces each selected plane by an average and a residual. / 선택한 각 평면을 평균 및 잔차로 바꾼다. */
        void prepare(Planes planes) throws MediaException {
            int last = first + count;
            if (first < planes.metadata && (!inPlace || last > planes.metadata) || last > planes.items.size()) {
                throw JpegXlFrameHeader.invalid("invalid squeeze channel range");
            }
            int insert = inPlace ? last : planes.items.size();
            if (first < planes.metadata) {
                planes.metadata += count;
            }
            originals = new Plane[count];
            // 대상 평면마다 원래 모양을 보관하고 평균 및 잔차 평면의 크기를 계산한다.
            for (int index = 0; index < count; index++) {
                Plane plane = planes.items.get(first + index);
                if (plane.width == 0 || plane.height == 0 || plane.horizontal > 30 || plane.vertical > 30) {
                    throw JpegXlFrameHeader.invalid("invalid squeeze channel shape");
                }
                originals[index] = plane;
                int averagedWidth = horizontal ? averageSize(plane.width) : plane.width;
                int averagedHeight = horizontal ? plane.height : averageSize(plane.height);
                int horizontalShift = horizontal && plane.horizontal >= 0 ? plane.horizontal + 1 : plane.horizontal;
                int verticalShift = !horizontal && plane.vertical >= 0 ? plane.vertical + 1 : plane.vertical;
                planes.items.set(first + index, new Plane(averagedWidth, averagedHeight, horizontalShift, verticalShift));
                int residualWidth = horizontal ? plane.width - averagedWidth : plane.width;
                int residualHeight = horizontal ? plane.height : plane.height - averagedHeight;
                planes.items.add(insert + index, new Plane(residualWidth, residualHeight, horizontalShift, verticalShift));
            }
        }

        /** Recombines average and residual planes and removes the residual definitions. / 평균·잔차 평면을 합치고 잔차 정의를 지운다. */
        void reverse(Planes planes) {
            int residuals = inPlace ? first + count : planes.items.size() - count;
            // 채널마다 평균 평면과 잔차 평면을 합쳐 원래 해상도를 복원한다.
            for (int index = 0; index < count; index++) {
                Plane average = planes.items.get(first + index);
                Plane residual = planes.items.get(residuals + index);
                Plane output = originals[index];
                if (residual.samples.length == 0) {
                    output.samples = average.samples;
                } else {
                    output.allocate();
                    recombine(average, residual, output);
                }
                planes.items.set(first + index, output);
            }
            planes.items.subList(residuals, residuals + count).clear();
            if (first < planes.metadata) {
                planes.metadata -= count;
            }
        }

        /** Restores a line at a time with common stride logic for both directions. / 두 방향에 공유하는 간격 계산으로 한 줄씩 복원한다. */
        private void recombine(Plane average, Plane residual, Plane output) {
            int lines = horizontal ? output.height : output.width;
            int pairs = horizontal ? residual.width : residual.height;
            int lineLength = horizontal ? output.width : output.height;
            int sampleStride = horizontal ? 1 : output.width;
            int averageStride = horizontal ? 1 : average.width;
            int residualStride = horizontal ? 1 : residual.width;
            // squeeze 방향에 수직인 줄마다 표본 쌍을 복원한다.
            for (int line = 0; line < lines; line++) {
                int a = horizontal ? line * average.width : line;
                int r = horizontal ? line * residual.width : line;
                int out = horizontal ? line * output.width : line;
                long previous = average.samples[a];
                // 평균, 잔차와 주변 경향에서 인접한 두 표본을 되살린다.
                for (int pair = 0; pair < pairs; pair++) {
                    long middle = average.samples[a];
                    long next = 2 * pair + 2 < lineLength ? average.samples[a + averageStride] : middle;
                    long difference = residual.samples[r] + tendency(previous, middle, next);
                    long firstValue = middle + difference / 2;
                    previous = firstValue - difference;
                    output.samples[out] = (int) firstValue;
                    output.samples[out + sampleStride] = (int) previous;
                    out += 2 * sampleStride;
                    a += averageStride;
                    r += residualStride;
                }
                if ((lineLength & 1) != 0) { // 홀수 길이의 마지막 평균에는 짝이 없으므로 그대로 복사한다.
                    output.samples[out] = average.samples[a];
                }
            }
        }
    }
}
