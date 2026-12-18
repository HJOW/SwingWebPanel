package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedFrame;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ExifOrientation;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlFrameHeader.Blend;

/**
 * Reconstructs displayed Modular and VarDCT frames and their timing from a JPEG XL codestream.
 * <p>
 * JPEG XL 코드스트림에서 Modular·VarDCT 표시 프레임과 시간을 복원한다.
 */
final class JpegXlModularImage {

    /** Metadata governing all frames of the current codestream. / 현재 코드스트림의 모든 프레임에 적용하는 메타데이터. */
    private final JpegXlImageMetadata image;
    /** Frame color and optional custom upsampling transforms. / 프레임 색 및 선택 사용자 지정 확대 변환. */
    private final JpegXlTransformData transform;
    /** Color-plane count before auxiliary channels. / 보조 채널 앞의 색 평면 개수. */
    private final int color;
    /** Index of the first alpha plane, or -1 for opaque images. / 첫 알파 평면 인덱스. 불투명 이미지이면 -1. */
    private final int alpha;
    /** Color profile used for pixels delivered to the browser. / 브라우저로 보내는 화소의 색 프로파일. */
    private final JpegXlDisplayColor displayColor;
    /** Source transform for XYB samples, or null when color is already encoded. / XYB 표본의 원본 색 변환. 이미 부호화한 색이면 null. */
    private final JpegXlSourceColor sourceColor;
    /** Reference canvases saved by previous frames. / 이전 프레임이 저장한 참조 캔버스. */
    private final float[][][] references = new float[4][][];
    /** Saved frames in source color for patch placement. / 패치 배치에 쓰는 원본 색 저장 프레임. */
    private final JpegXlPatches.Reference[] patchReferences = new JpegXlPatches.Reference[4];
    /** DC reference planes before color conversion, one for each reduced level. / 색 변환 이전의 DC 참조 평면이며 축소 레벨마다 하나를 보관한다. */
    private final float[][][] dcReferences = new float[4][][];
    /** Count of frames displayed so far, used as part of the noise seed. / 지금까지 표시한 프레임 수이며 입자 시드 일부로 사용한다. */
    private int visibleFrames;
    /** Hidden frame count since the last display, used as part of the noise seed. / 마지막 표시 이후 비표시 프레임 수이며 입자 시드 일부로 사용한다. */
    private int hiddenFrames;

    /** Initializes the color plane count, alpha channel and output profile. / 색 평면 수, 알파 채널과 출력 프로파일을 준비한다. */
    private JpegXlModularImage(JpegXlImageMetadata image, JpegXlTransformData transform, byte[] embedded) throws MediaException {
        this.image = image;
        this.transform = transform;
        color = !image.xyb && image.color.space == 1 ? 1 : 3;
        int firstAlpha = -1;
        // 색 채널 뒤의 보조 채널에서 첫 알파 평면의 위치를 찾는다.
        for (int index = 0; index < image.samples.channels.size(); index++) {
            if (image.samples.channels.get(index).type == JpegXlSampleFormat.ALPHA) {
                firstAlpha = color + index;
                break;
            }
        }
        alpha = firstAlpha;
        displayColor = new JpegXlDisplayColor(image, color, embedded);
        sourceColor = image.xyb ? new JpegXlSourceColor(transform, image) : null;
    }

    /** Reads an image or animation, including displayed frame delays and orientation. / 표시 프레임 지연과 방향을 포함한 이미지 또는 애니메이션을 읽는다. */
    static DecodedImage decode(byte[] data, DecodeLimits limits) throws MediaException {
        JpegXlContainer container = JpegXlContainer.read(data, limits);
        JpegXlBits bits = new JpegXlBits(container.codestream);
        JpegXlCodestreamHeader header = JpegXlCodestreamHeader.read(bits, container.level, limits);
        byte[] embedded = header.readProfile(bits, limits);
        header.skipPreview(bits, limits);
        return new JpegXlModularImage(header.image, header.transform, embedded).frames(bits, limits);
    }

    /** Reads frame sections in codestream order and retains only displayed frames. / 코드스트림 순서로 프레임 절을 읽고 표시 프레임만 보관한다. */
    private DecodedImage frames(JpegXlBits bits, DecodeLimits limits) throws MediaException {
        List<DecodedFrame> decoded = new ArrayList<DecodedFrame>();
        long pixelCount = (long) image.header.width * image.header.height;
        JpegXlFrameHeader frame;
        int stored = 0;
        // 마지막 프레임까지 복호하며 참조 저장, 합성, 표시 프레임 수집을 수행한다.
        do {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XL frame decode cancelled");
            }
            if (stored++ >= limits.getMaxFrames()) {
                throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL frame count exceeds limit");
            }
            frame = JpegXlFrameHeader.read(bits, image, false, limits);
            JpegXlFrameGroups groups = JpegXlFrameGroups.read(bits, frame);
            boolean display = (frame.type == JpegXlFrameHeader.REGULAR || frame.type == JpegXlFrameHeader.SKIP_PROGRESSIVE)
                    && (frame.last || frame.duration != 0);
            if (display && pixelCount > limits.getMaxTotalPixels() / (decoded.size() + 1)) {
                throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL displayed pixel count exceeds limit");
            }
            if (display) {
                visibleFrames++;
                hiddenFrames = 0;
            } else {
                hiddenFrames++;
            }
            float[][] source = frame.modular ? normalize(JpegXlModularGroup.read(bits, image, frame, groups, limits), frame)
                    : varDct(bits, frame, groups, limits);
            if (frame.type == JpegXlFrameHeader.DC) {
                dcReferences[frame.dcLevel - 1] = source;
                groups.skipPayload(bits);
                continue;
            }
            if (frame.type == JpegXlFrameHeader.REFERENCE && frame.saveBeforeColor) {
                groups.skipPayload(bits);
                continue;
            }
            float[][] composed = compose(source, frame);
            if (!frame.last && (frame.duration == 0 || frame.reference != 0)) {
                if (!frame.saveBeforeColor) {
                    references[frame.reference] = composed;
                    patchReferences[frame.reference] = null;
                }
            }
            if (display) {
                decoded.add(new DecodedFrame(pixels(composed, (int) pixelCount), delay(frame.duration)));
            }
            groups.skipPayload(bits);
        } while (!frame.last);
        int loop = image.header.animation == null ? 1
                : (int) Math.min(Integer.MAX_VALUE, image.header.animation.loops);
        return ExifOrientation.apply(new DecodedImage(image.header.width, image.header.height, decoded, loop),
                image.header.orientation);
    }

    /** Converts integer and floating samples to nominal values, preserving headroom for blending. / 정수와 부동 소수점 표본을 합성에 필요한 여유를 남겨 명목 값으로 바꾼다. */
    private float[][] normalize(JpegXlModularGroup.Result decoded, JpegXlFrameHeader frame) throws MediaException {
        int[][] samples = decoded.samples;
        if (decoded.colors < color || decoded.colors != color && !frame.ycbcr || image.xyb && frame.blend.mode == 4) {
            throw unsupported("JPEG XL frame uses another color model for blending");
        }
        int main = decoded.colors;
        float[][] planes = new float[main][];
        float[][] extras = new float[samples.length - main][];
        int baseWidth = JpegXlUpsampling.divideUp(frame.outputWidth(), frame.upsampling);
        int baseHeight = JpegXlUpsampling.divideUp(frame.outputHeight(), frame.upsampling);
        // 채널별 비트 깊이에 맞춰 실수 표본으로 바꾸고 색 평면은 프레임 크기로 맞춘다.
        for (int channel = 0; channel < samples.length; channel++) {
            JpegXlSampleFormat.Depth depth = channel < main ? image.samples.main : image.samples.channels.get(channel - main).depth;
            int[] input = samples[channel];
            float[] result = new float[input.length];
            if (!image.xyb || channel >= main) {
                // 정수 또는 부동 소수점 부호 값을 명목 범위의 실수로 변환한다.
                for (int index = 0; index < input.length; index++) {
                    result[index] = JpegXlSampleValue.value(input[index], depth);
                }
            }
            if (channel < main) {
                planes[channel] = JpegXlPostfilter.chroma(result, baseWidth, baseHeight, frame.chromaShift(channel, true),
                        frame.chromaShift(channel, false));
            } else {
                int extra = channel - main;
                extras[extra] = result;
            }
        }
        if (sourceColor != null) {
            JpegXlSourceColor.modularPlanes(samples, planes, decoded.dc);
        }
        if (main == 1 && (frame.dcLevel != 0 || frame.filter.gaborish || frame.filter.iterations != 0 || decoded.noise != null
                || frame.patches != null || frame.splines != null || frame.saveBeforeColor)) {
            float[] gray = planes[0];
            planes = new float[][] {gray, gray.clone(), gray.clone()};
        }
        return finishColor(planes, extras, frame, baseWidth, baseHeight, null, decoded.noise);
    }

    /** Reads VarDCT data and crops padded samples before the loop filters. / VarDCT를 읽고 루프 필터 전에 패딩한 표본을 자른다. */
    private float[][] varDct(JpegXlBits bits, JpegXlFrameHeader frame, JpegXlFrameGroups groups, DecodeLimits limits)
            throws MediaException {
        float[][] reference = frame.dcLevel < dcReferences.length ? dcReferences[frame.dcLevel] : null;
        JpegXlVarDctGroups blocks = JpegXlVarDctGroups.read(bits, image, frame, groups, limits, reference);
        JpegXlVarDctAc ac = new JpegXlVarDctAc(blocks, frame.passShifts.length, limits);
        JpegXlVarDctSpatial spatial = new JpegXlVarDctSpatial(blocks, ac, frame, transform, limits);
        ac.read(bits, groups, frame, spatial);
        int width = JpegXlUpsampling.divideUp(frame.outputWidth(), frame.upsampling);
        int height = JpegXlUpsampling.divideUp(frame.outputHeight(), frame.upsampling);
        float[][] input = new float[3][];
        // 색 성분마다 여분 폭을 잘라낸 뒤 부표본화를 풀어 같은 크기로 맞춘다.
        for (int channel = 0; channel < 3; channel++) {
            int channelWidth = JpegXlUpsampling.divideUp(width, 1 << blocks.horizontal[channel]);
            int channelHeight = JpegXlUpsampling.divideUp(height, 1 << blocks.vertical[channel]);
            float[] samples = spatial.planes[channel];
            if (channelWidth != spatial.strides[channel] || samples.length != channelWidth * channelHeight) {
                float[] crop = new float[channelWidth * channelHeight];
                // 저장 폭에서 유효한 열만 행 단위로 옮긴다.
                for (int y = 0; y < channelHeight; y++) {
                    System.arraycopy(samples, y * spatial.strides[channel], crop, y * channelWidth, channelWidth);
                }
                samples = crop;
            }
            input[channel] = JpegXlPostfilter.chroma(samples, width, height, blocks.horizontal[channel], blocks.vertical[channel]);
        }
        int[][] extras = blocks.auxiliary == null ? new int[0][] : blocks.auxiliary.finish();
        float[][] extraPlanes = new float[extras.length][];
        // VarDCT에 딸린 Modular 보조 채널을 각 비트 깊이의 실수 평면으로 바꾼다.
        for (int extra = 0; extra < extras.length; extra++) {
            JpegXlSampleFormat.Depth depth = image.samples.channels.get(extra).depth;
            int[] encoded = extras[extra];
            float[] decoded = new float[encoded.length];
            // 보조 채널의 부호 표본을 하나씩 깊이 형식에 맞는 실수로 바꾼다.
            for (int index = 0; index < encoded.length; index++) {
                decoded[index] = JpegXlSampleValue.value(encoded[index], depth);
            }
            extraPlanes[extra] = decoded;
        }
        return finishColor(input, extraPlanes, frame, width, height, blocks, blocks.noise);
    }

    /** Runs loop filtering and frame enlargement before color conversion. / 색 변환 전에 루프 필터와 프레임 확대를 실행한다. */
    private float[][] finishColor(float[][] planes, float[][] extras, JpegXlFrameHeader frame, int width, int height,
            JpegXlVarDctGroups blocks, JpegXlNoise noise) throws MediaException {
        float[][] result = JpegXlPostfilter.apply(planes, width, height, frame.filter, blocks);
        boolean usesExtras = frame.patches != null && frame.patches.usesExtras();
        if (usesExtras) {
            // 패치가 보조 채널을 쓰므로 색 평면의 부호화 해상도에 맞게 먼저 확대한다.
            for (int c = 0; c < extras.length; c++) {
                if (frame.upsampling != 1 && frame.extraUpsampling[c] != frame.upsampling) {
                    throw JpegXlFrameHeader.invalid("JPEG XL patch auxiliary scale differs from color");
                }
                extras[c] = JpegXlUpsampling.expand(extras[c], width, height, frame.extraUpsampling[c] / frame.upsampling, transform);
            }
        }
        if (frame.patches != null) {
            frame.patches.apply(result, extras, width, height, patchReferences, image);
        }
        float ratioX = blocks == null ? 0 : blocks.global.baseX;
        float ratioB = blocks == null ? image.xyb ? 1 : 0 : blocks.global.baseB;
        if (frame.splines != null) {
            frame.splines.apply(result, width, height, ratioX, ratioB);
        }
        // 부호화 해상도의 색 평면을 프레임 출력 크기로 확대한다.
        for (int channel = 0; channel < result.length; channel++) {
            result[channel] = JpegXlUpsampling.expand(result[channel], frame.outputWidth(), frame.outputHeight(), frame.upsampling, transform);
        }
        if (noise != null) {
            noise.apply(result, frame.outputWidth(), frame.outputHeight(), 128 << frame.groupShift,
                    visibleFrames, hiddenFrames, ratioX, ratioB);
        }
        if (frame.dcLevel != 0) {
            return result; // 후속 프레임의 DC는 색 변환 전의 표본을 사용한다.
        }
        for (int c = 0; c < extras.length; c++) {
            int scale = usesExtras ? frame.upsampling : frame.extraUpsampling[c];
            extras[c] = JpegXlUpsampling.expand(extras[c], frame.outputWidth(), frame.outputHeight(), scale, transform);
        }
        if (frame.saveBeforeColor) {
            float[][] saved = new float[result.length][];
            for (int c = 0; c < result.length; c++) {
                saved[c] = result[c].clone(); // 이후 제자리 색 변환이 저장한 원본 평면을 바꾸지 않게 한다.
            }
            patchReferences[frame.reference] = new JpegXlPatches.Reference(frame.outputWidth(), frame.outputHeight(), saved, extras);
            references[frame.reference] = null;
        }
        if (sourceColor != null) {
            sourceColor.xyb(result);
        } else if (frame.ycbcr && frame.blend.mode != 4) {
            JpegXlSourceColor.ycbcr(result);
        }
        if (extras.length == 0 && result.length == color) {
            return result;
        }
        float[][] combined = new float[color + extras.length][];
        System.arraycopy(result, 0, combined, 0, color);
        System.arraycopy(extras, 0, combined, color, extras.length);
        return combined;
    }

    /** Composites this frame with the referenced canvas planes at the frame's signed position. / 부호 있는 프레임 위치에 참조 캔버스 평면과 함께 합성한다. */
    private float[][] compose(float[][] foreground, JpegXlFrameHeader frame) throws MediaException {
        int width = image.header.width;
        int height = image.header.height;
        boolean simple = frame.x == 0 && frame.y == 0 && frame.width == width && frame.height == height && frame.blend.mode == 0;
        // 보조 채널까지 모두 교체 방식일 때만 합성을 생략할 수 있다.
        for (Blend blend : frame.extraBlends) {
            simple &= blend.mode == 0;
        }
        if (simple) {
            return foreground;
        }
        int firstX = Math.max(0, frame.x);
        int firstY = Math.max(0, frame.y);
        int endX = (int) Math.min(width, frame.x + (long) frame.width);
        int endY = (int) Math.min(height, frame.y + (long) frame.height);
        long count = (long) width * height;
        if (count > Integer.MAX_VALUE) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL canvas exceeds array size");
        }
        float[][] background = new float[foreground.length][];
        float[][] output = new float[foreground.length][(int) count];
        // 평면별 참조 슬롯의 이전 화면을 배경이자 출력의 초기값으로 둔다.
        for (int plane = 0; plane < output.length; plane++) {
            Blend blend = plane < color ? frame.blend : frame.extraBlends[plane - color];
            float[][] previous = references[blend.source];
            if (previous != null) {
                background[plane] = previous[plane];
                System.arraycopy(previous[plane], 0, output[plane], 0, (int) count);
            }
        }
        // 화면과 프레임이 겹치는 영역의 화소를 합성한다.
        for (int y = firstY; y < endY; y++) {
            for (int x = firstX; x < endX; x++) {
                int dst = y * width + x;
                int src = (y - frame.y) * frame.width + x - frame.x;
                for (int plane = color; plane < output.length; plane++) {
                    // 각 보조 채널의 합성은 현재 프레임의 원래 알파를 본다.
                    output[plane][dst] = blend(foreground, background, frame.extraBlends[plane - color], plane, src, dst);
                }
                // 색 평면은 프레임의 주 합성 방식으로 화소를 섞는다.
                for (int plane = 0; plane < color; plane++) {
                    output[plane][dst] = blend(foreground, background, frame.blend, plane, src, dst);
                }
                if (frame.blend.mode == 2 && alpha >= 0) {
                    int channel = color + frame.blend.alpha;
                    float a = foreground[channel][src];
                    output[channel][dst] = alphaOver(frame.blend.clamp ? clamp(a) : a, old(background[channel], dst));
                }
            }
        }
        return output;
    }

    /** Applies one blend operation to a color or auxiliary value. / 색 또는 보조 값 하나에 합성 연산을 적용한다. */
    private float blend(float[][] foreground, float[][] background, Blend blend, int plane, int src, int dst) {
        float top = foreground[plane][src];
        float bottom = old(background[plane], dst);
        switch (blend.mode) {
        case 0: return top;
        case 1: return bottom + top;
        case 2:
            if (alpha < 0) {
                return top;
            }
            int channel = color + blend.alpha;
            float a = foreground[channel][src];
            if (plane < color ? blend.clamp : !blend.clamp) {
                a = clamp(a);
            }
            float belowAlpha = old(background[channel], dst);
            float outAlpha = alphaOver(a, belowAlpha);
            if (plane == channel) {
                return outAlpha;
            }
            if (image.samples.channels.get(blend.alpha).associated) {
                return top + bottom * (1f - a);
            }
            return outAlpha > 0 ? (top * a + bottom * belowAlpha * (1f - a)) / outAlpha : 0;
        case 3:
            if (alpha < 0) {
                return bottom + top;
            }
            int weighted = color + blend.alpha;
            float weight = foreground[weighted][src];
            return plane == weighted ? bottom : bottom + top * (blend.clamp ? clamp(weight) : weight);
        default:
            return bottom * (blend.clamp ? clamp(top) : top);
        }
    }

    /** Computes composited opacity with floating-point arithmetic. / 부동 소수점 연산으로 합성 불투명도를 구한다. */
    private static float alphaOver(float top, float bottom) {
        return 1f - (1f - top) * (1f - bottom);
    }

    /** Returns a background sample, zero for an empty reference slot. / 이전 표본을 돌려준다. 참조 슬롯이 비면 0. */
    private static float old(float[] plane, int index) {
        return plane == null ? 0 : plane[index];
    }

    /** Converts a composited canvas to unassociated sRGB ARGB. / 합성한 캔버스를 사전 곱셈하지 않은 sRGB ARGB로 변환한다. */
    private int[] pixels(float[][] planes, int count) {
        int[] result = new int[count];
        boolean associated = alpha >= 0 && image.samples.channels.get(alpha - color).associated;
        // 화소마다 알파와 색 평면을 모아 화면용 정수 화소를 만든다.
        for (int index = 0; index < count; index++) {
            float opacity = alpha < 0 ? 1 : clamp(planes[alpha][index]);
            float divisor = associated ? Math.max(1e-6f, opacity) : 1;
            result[index] = displayColor.pixel(planes, index, divisor, (int) (opacity * 255 + 0.5f));
        }
        return result;
    }

    /** Limits a display or blend parameter to its nominal range. / 표시 또는 합성 매개변수를 명목 범위에 제한한다. */
    private static float clamp(float value) {
        return value > 0 ? Math.min(value, 1f) : 0;
    }

    /** Converts duration ticks to the public frame's millisecond unit. / 지속 시간 틱을 공개 프레임의 밀리초 단위로 바꾼다. */
    private int delay(long ticks) {
        JpegXlImageHeader.Animation animation = image.header.animation;
        return animation == null ? 0 : (int) Math.min(Integer.MAX_VALUE,
                (ticks * animation.denominator * 1000 + animation.numerator / 2) / animation.numerator);
    }

    /** Reports a frame format outside the implemented display stages. / 구현한 표시 단계 범위 밖의 프레임 형식을 알린다. */
    private static MediaException unsupported(String detail) {
        return new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, detail);
    }
}
