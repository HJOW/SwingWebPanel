package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Decodes patches from saved source-color frame regions and applies them in codestream order.
 * <p>
 * 저장한 원본 색 프레임 영역에서 패치를 읽고 코드스트림 순서대로 적용한다.
 */
final class JpegXlPatches {
    /** Entropy contexts for counts, locations, blend modes and flags. / 개수·위치·합성 방식·플래그의 엔트로피 문맥. */
    private static final int CONTEXTS = 10;
    /** Contexts of the source rectangle and its reference slot. / 원본 사각형과 참조 슬롯의 문맥. */
    private static final int SOURCES = 0, SLOT = 1, SIZE = 2, ORIGIN = 3;
    /** Contexts of the destination positions and blend settings. / 대상 위치 및 합성 설정의 문맥. */
    private static final int POSITION = 4, MODE = 5, DELTA = 6, PLACEMENTS = 7, ALPHA = 8, CLAMP = 9;
    /** Patch count and memory cap, combined with the frame-size bounds. / 프레임 크기 한도에 함께 적용하는 패치 개수와 메모리 한도. */
    private static final int MAX_ENTRIES = 1 << 20;
    /** Ordered patch placements. / 패치를 배치하는 순서. */
    private final List<Placement> placements = new ArrayList<Placement>();
    /** Whether any operation reads or writes an auxiliary plane. / 보조 평면을 읽거나 쓰는 연산이 있는지 여부. */
    private boolean usesExtras;

    /** Reads source rectangles, destination deltas and independent blend parameters. / 원본 사각형, 대상 위치 차분 및 독립 합성 설정을 읽는다. */
    JpegXlPatches(JpegXlBits bits, int width, int height, int extras) throws MediaException {
        JpegXlEntropy entropy = JpegXlEntropy.read(bits, CONTEXTS, 0);
        int maxSources = (int) Math.min(MAX_ENTRIES / 4, 1024 + (long) width * height / 4);
        int maxPlacements = Math.min(maxSources * 4, MAX_ENTRIES / (extras + 1));
        int sources = number(entropy, SOURCES, maxSources);
        // 참조 사각형마다 원본 위치, 크기와 그것을 붙일 배치 목록을 읽는다.
        for (int i = 0; i < sources; i++) {
            int slot = number(entropy, SLOT, 3);
            int x = number(entropy, ORIGIN, Integer.MAX_VALUE), y = number(entropy, ORIGIN, Integer.MAX_VALUE);
            int w = 1 + number(entropy, SIZE, width - 1), h = 1 + number(entropy, SIZE, height - 1);
            Source source = new Source(slot, x, y, w, h);
            int count = 1 + number(entropy, PLACEMENTS, maxPlacements - placements.size() - 1);
            long targetX = 0, targetY = 0;
            for (int index = 0; index < count; index++) {
                // 첫 위치는 절대 좌표이며 뒤의 위치는 앞선 위치로부터 부호 있는 차분이다.
                targetX = index == 0 ? entropy.value(POSITION) : targetX + signed(entropy.value(DELTA));
                targetY = index == 0 ? entropy.value(POSITION) : targetY + signed(entropy.value(DELTA));
                if (targetX < 0 || targetY < 0 || targetX + w > width || targetY + h > height) {
                    throw JpegXlFrameHeader.invalid("JPEG XL patch outside the frame");
                }
                Operation[] operations = new Operation[extras + 1];
                // 색 묶음과 각 보조 채널에 적용할 합성 방식을 읽는다.
                for (int channel = 0; channel < operations.length; channel++) {
                    int mode = number(entropy, MODE, 7);
                    int alpha = mode >= 4 && extras > 1 ? number(entropy, ALPHA, extras - 1) : 0;
                    boolean clamp = mode >= 3 && entropy.value(CLAMP) != 0;
                    usesExtras |= channel != 0 && mode != 0 || mode >= 4 && extras != 0;
                    operations[channel] = new Operation(mode, alpha, clamp);
                }
                placements.add(new Placement(source, (int) targetX, (int) targetY, operations));
            }
        }
        entropy.finish();
    }

    /** Indicates whether patch blending needs extra planes at the color resolution. / 패치 합성에 색 평면 해상도의 보조 평면이 필요한지 알려준다. */
    boolean usesExtras() {
        return usesExtras;
    }

    /** Applies each patch and clips only the part outside the unpadded frame. / 각 패치를 적용하며 패딩 전 프레임에서 벗어난 부분만 잘라낸다. */
    void apply(float[][] pixels, float[][] extras, int width, int height, Reference[] refs,
            JpegXlImageMetadata image) throws MediaException {
        int channels = extras.length;
        float[] values = new float[3 + channels];
        boolean hasAlpha = false;
        // 색 합성에 알파를 써야 하는지 알기 위해 알파 채널 존재를 확인한다.
        for (JpegXlSampleFormat.ExtraChannel extra : image.samples.channels) {
            hasAlpha |= extra.type == JpegXlSampleFormat.ALPHA;
        }
        // 패치 배치를 순서대로 적용하며 원본 사각형이 참조 화면 안인지 확인한다.
        for (Placement patch : placements) {
            Source rectangle = patch.source;
            Reference reference = refs[rectangle.slot];
            if (reference == null || rectangle.x + (long) rectangle.width > reference.width
                    || rectangle.y + (long) rectangle.height > reference.height) {
                throw JpegXlFrameHeader.invalid("invalid JPEG XL patch reference rectangle");
            }
            int right = Math.min(patch.x + rectangle.width, width), bottom = Math.min(patch.y + rectangle.height, height);
            // 프레임 경계로 잘린 패치 영역의 화소를 합성한다.
            for (int y = patch.y; y < bottom; y++) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XL patches cancelled");
                }
                int srcRow = (rectangle.y + y - patch.y) * reference.width + rectangle.x;
                // 잘린 행의 화소마다 원본 참조 위치를 찾아 색과 보조 채널을 섞는다.
                for (int x = patch.x; x < right; x++) {
                    int from = srcRow + x - patch.x, to = y * width + x;
                    Operation color = patch.operations[0];
                    int alpha = color.alpha;
                    // 보조 채널이 갱신되기 전의 값으로 세 색 성분의 결과를 먼저 계산한다.
                    for (int channel = 0; channel < 3; channel++) {
                        float top = reference.colors[channel][from], under = pixels[channel][to];
                        if (color.mode >= 4 && hasAlpha) {
                            values[channel] = blend(color, under, top, extras[alpha][to], reference.extras[alpha][from],
                                    image.samples.channels.get(alpha).associated, false, false);
                        } else {
                            values[channel] = opaque(color, under, top);
                        }
                    }
                    if (usesExtras) {
                        extraValues(patch.operations, extras, reference.extras, image, from, to, hasAlpha, values);
                    }
                    // 계산해 둔 색 결과를 화면에 기록한다.
                    for (int channel = 0; channel < 3; channel++) {
                        pixels[channel][to] = values[channel];
                    }
                    if (usesExtras) {
                        // 보조 채널이 바뀌는 경우에만 계산한 값을 기록한다.
                        for (int channel = 0; channel < channels; channel++) {
                            extras[channel][to] = values[3 + channel];
                        }
                    }
                }
            }
        }
    }

    /** Uses the original extra values for the entire patch pixel before writing any new value. / 패치 화소를 갱신하기 전에 모든 합성에 원래 보조값을 사용한다. */
    private static void extraValues(Operation[] ops, float[][] old, float[][] source, JpegXlImageMetadata image, int from, int to,
            boolean hasAlpha, float[] values) {
        // 보조 채널마다 지정된 방식과 알파로 합성 결과를 구한다.
        for (int channel = 0; channel < old.length; channel++) {
            Operation op = ops[channel + 1];
            float bottom = old[channel][to], top = source[channel][from];
            int alpha = op.alpha;
            values[3 + channel] = op.mode < 4 ? opaque(op, bottom, top)
                    : blend(op, bottom, top, old[alpha][to], source[alpha][from], image.samples.channels.get(alpha).associated,
                            channel == alpha, true);
        }
        Operation color = ops[0];
        if (hasAlpha && (color.mode == 4 || color.mode == 5)) {
            int alpha = color.alpha;
            values[3 + alpha] = alphaResult(color, old[alpha][to], source[alpha][from], false);
        }
    }

    /** Evaluates a blend that uses alpha, swapping layers for the below modes. / 알파를 사용하는 합성을 계산하며 아래쪽 모드에서는 레이어를 맞바꾼다. */
    private static float blend(Operation op, float under, float top, float underAlpha, float topAlpha,
            boolean associated, boolean sameChannel, boolean extra) {
        if ((op.mode & 1) != 0) {
            float temp = top;
            top = under;
            under = temp;
            temp = topAlpha;
            topAlpha = underAlpha;
            underAlpha = temp;
        }
        if (op.mode >= 6) {
            return sameChannel ? under : under + top * (op.clamp ? clamp(topAlpha) : topAlpha);
        }
        float a = (extra ? !op.clamp : op.clamp) ? clamp(topAlpha) : topAlpha;
        float combined = 1 - (1 - a) * (1 - underAlpha);
        if (sameChannel) {
            return combined;
        }
        if (associated) {
            return top + (1 - a) * under;
        }
        return combined > 0 ? (top * a + (1 - a) * under * underAlpha) / combined : 0;
    }

    /** Computes only the selected opacity result of a color blend. / 색 합성에서 선택한 알파의 결과만 계산한다. */
    private static float alphaResult(Operation op, float under, float top, boolean extra) {
        return blend(op, under, top, under, top, false, true, extra);
    }

    /** Blends a non-alpha mode or applies the fallback for a fully opaque color. / 알파 없는 모드 또는 불투명 색의 기본 동작을 적용한다. */
    private static float opaque(Operation op, float under, float top) {
        switch (op.mode) {
        case 0:
            return under;
        case 2:
        case 6:
        case 7:
            return under + top;
        case 3:
            return under * (op.clamp ? clamp(top) : top);
        default:
            return top;
        }
    }

    /** Limits an alpha or multiplication value to its nominal interval. / 알파 또는 곱셈 값을 명목 구간으로 제한한다. */
    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }

    /** Reads an integer after checking its maximum and available capacity. / 최댓값과 남은 용량을 확인하고 정수를 읽는다. */
    private static int number(JpegXlEntropy entropy, int context, int max) throws MediaException {
        long value = entropy.value(context);
        if (value > max) {
            throw JpegXlFrameHeader.invalid("invalid JPEG XL patch field");
        }
        return (int) value;
    }

    /** Decodes a signed patch displacement. / 부호 있는 패치 이동량을 복호한다. */
    private static long signed(long value) {
        return (value >>> 1) ^ -(value & 1);
    }

    /** A full source-color frame saved for patch use. / 패치에 쓰도록 저장한 원본 색 프레임. */
    static final class Reference {
        /** Dimensions of the saved planes. / 저장 평면의 치수. */
        final int width, height;
        /** Saved primary and auxiliary samples. / 저장한 주 표본 및 보조 표본. */
        final float[][] colors, extras;

        /** Retains the saved source-color samples. / 저장한 원본 색 표본을 보관한다. */
        Reference(int width, int height, float[][] colors, float[][] extras) {
            this.width = width;
            this.height = height;
            this.colors = colors;
            this.extras = extras;
        }
    }

    /** A rectangle inside a saved source frame. / 저장한 원본 프레임 안의 사각형. */
    private static final class Source {
        /** Frame slot and rectangle dimensions. / 프레임 슬롯과 사각형 치수. */
        final int slot, x, y, width, height;

        /** Records the source region of all placements referring to it. / 여러 배치에서 참조하는 원본 영역을 기록한다. */
        Source(int slot, int x, int y, int width, int height) {
            this.slot = slot;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    /** One instance of a source rectangle in the current frame. / 현재 프레임에 놓이는 원본 사각형 하나. */
    private static final class Placement {
        /** Rectangle to copy. / 복사할 사각형. */
        final Source source;
        /** Destination coordinates. / 대상 좌표. */
        final int x, y;
        /** Color and auxiliary blending operations in stream order. / 스트림 순서의 색 및 보조 평면 합성 연산. */
        final Operation[] operations;

        /** Stores a patch instance and its independent modes. / 배치 한 건과 독립 합성 방식을 저장한다. */
        Placement(Source source, int x, int y, Operation[] operations) {
            this.source = source;
            this.x = x;
            this.y = y;
            this.operations = operations;
        }
    }

    /** A per-channel patch blending mode. / 채널별 패치 합성 방식. */
    private static final class Operation {
        /** Blending mode and selected auxiliary alpha channel. / 합성 방식 및 선택한 보조 알파 채널. */
        final int mode, alpha;
        /** Whether clamping is requested. / 범위 제한 요청 여부. */
        final boolean clamp;

        /** Stores the encoded blending parameters. / 부호화한 합성 매개변수를 저장한다. */
        Operation(int mode, int alpha, boolean clamp) {
            this.mode = mode;
            this.alpha = alpha;
            this.clamp = clamp;
        }
    }
}
