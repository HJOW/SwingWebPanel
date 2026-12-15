package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularTransform.Plane;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularTransform.Planes;

/**
 * Restores Modular plane samples within bounded JPEG XL group data.
 * <p>
 * 범위가 정해진 JPEG XL 그룹 자료에서 Modular 평면 표본을 복원한다.
 */
final class JpegXlModularGroup {

    /** Base values for the group transform count. / 그룹 변환 개수의 시작값. */
    private static final int[] TRANSFORM_COUNTS = {0, 1, 2, 18};
    /** Bit widths for the group transform count. / 그룹 변환 개수의 비트 폭. */
    private static final int[] TRANSFORM_BITS = {0, 0, 4, 8};

    /** Prevents construction of the group decoder. / 그룹 디코더의 인스턴스 생성을 막는다. */
    private JpegXlModularGroup() {
    }

    /** Reconstructs the planes of a self-contained Modular frame with one combined group. / 결합 그룹 하나로 된 자체 완결 Modular 프레임의 평면을 복원한다. */
    static int[][] readSingle(JpegXlBits stream, JpegXlImageMetadata image, JpegXlFrameHeader frame,
            JpegXlFrameGroups groups, DecodeLimits limits) throws MediaException {
        if (!frame.modular || groups.sizes.length != 1 || (frame.flags & (1 | 2 | 16 | 32)) != 0
                || frame.upsampling != 1 || frame.ycbcr || frame.dcLevel != 0) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XL frame requires separate Modular groups");
        }
        int color = !image.xyb && image.color.space == 1 ? 1 : 3;
        int channels = color + image.samples.channels.size();
        int width = frame.width;
        int height = frame.height;
        long count = (long) width * height;
        limits.checkImageSize(width, height);
        if (count > Integer.MAX_VALUE || count * channels > limits.getMaxTotalPixels()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL Modular sample limit exceeded");
        }
        for (int factor : frame.extraUpsampling) {
            if (factor != 1) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XL auxiliary channel needs upsampling");
            }
        }
        JpegXlBits bits = stream.slice(groups.offsets[0], groups.sizes[0]);
        readDcQuantization(bits);
        JpegXlModularTree global = null;
        JpegXlEntropy.Tables globalTables = null;
        if (bits.read(1) != 0) {
            global = JpegXlModularTree.read(bits, (int) Math.min(1 << 22, 1024 + count * channels / 16));
            globalTables = JpegXlEntropy.readTables(bits, global.contexts);
        }
        boolean useGlobal = bits.read(1) != 0;
        int[] parameters = JpegXlWeightedPrediction.readParameters(bits);
        int transformCount = (int) bits.readU32(TRANSFORM_COUNTS, TRANSFORM_BITS);
        JpegXlModularTransform[] transforms = new JpegXlModularTransform[transformCount];
        Planes planes = new Planes();
        for (int channel = 0; channel < channels; channel++) {
            planes.items.add(new Plane(width, height, 0, 0));
        }
        for (int index = 0; index < transforms.length; index++) {
            transforms[index] = JpegXlModularTransform.read(bits, image.samples.main.bits);
            transforms[index].prepare(planes);
            planes.checkSize(limits.getMaxTotalPixels());
        }
        JpegXlModularTree tree = global;
        JpegXlEntropy.Tables tables = globalTables;
        if (!useGlobal) {
            long capacity = 1024;
            for (Plane plane : planes.items) {
                capacity += (long) plane.width * plane.height;
            }
            tree = JpegXlModularTree.read(bits, (int) Math.min(1 << 20, capacity));
            tables = JpegXlEntropy.readTables(bits, tree.contexts);
        } else if (global == null) {
            throw JpegXlFrameHeader.invalid("missing global Modular tree");
        }
        int distanceWidth = 0;
        for (Plane plane : planes.items) { // 가장 넓은 활성 평면을 LZ77의 행 거리 기준으로 사용한다.
            if (plane.height > 0) {
                distanceWidth = Math.max(distanceWidth, plane.width);
            }
        }
        JpegXlEntropy entropy = tables.open(bits, distanceWidth);
        for (int channel = 0; channel < planes.items.size(); channel++) {
            planes.items.get(channel).allocate();
            readPlane(planes, channel, 0, tree, entropy, parameters);
        }
        entropy.finish();
        bits.alignZero();
        if (bits.remaining() != 0) {
            throw JpegXlFrameHeader.invalid("unconsumed Modular group data");
        }
        for (int index = transforms.length - 1; index >= 0; index--) { // 마지막 변환부터 되돌려 원본 순서를 얻는다.
            transforms[index].reverse(planes, parameters);
        }
        int[][] result = new int[channels][];
        for (int index = 0; index < channels; index++) {
            result[index] = planes.items.get(index).samples;
        }
        return result;
    }

    /** Reads the DC quantization prefix shared by Modular and VarDCT groups. / Modular와 VarDCT 그룹의 공통 DC 양자화 접두부를 읽는다. */
    private static void readDcQuantization(JpegXlBits bits) throws MediaException {
        if (bits.read(1) != 0) {
            return;
        }
        for (int channel = 0; channel < 3; channel++) {
            if (JpegXlSampleFormat.readFiniteHalf(bits) / 128f < 1e-8f) {
                throw JpegXlFrameHeader.invalid("invalid DC quantization value");
            }
        }
    }

    /** Reconstructs a channel using its group-wide tree and entropy context state. / 그룹 전체의 트리와 엔트로피 문맥으로 채널을 복원한다. */
    private static void readPlane(Planes planes, int channel, int group, JpegXlModularTree tree,
            JpegXlEntropy entropy, int[] parameters) throws MediaException {
        Plane plane = planes.items.get(channel);
        int width = plane.width;
        int height = plane.height;
        int[] samples = plane.samples;
        if (samples.length == 0) {
            return;
        }
        int[] properties = new int[(tree.properties + 3) & ~3];
        properties[0] = channel;
        properties[1] = group;
        JpegXlModularPrediction local = new JpegXlModularPrediction();
        JpegXlWeightedPrediction weighted = tree.weighted ? new JpegXlWeightedPrediction(width, parameters) : null;
        int index = 0;
        for (int y = 0; y < height; y++) {
            properties[2] = y;
            properties[9] = 0;
            for (int x = 0; x < width; x++) {
                local.neighbors(samples, width, x, y);
                local.properties(properties, x);
                int property = JpegXlModularPrediction.BASE_PROPERTIES;
                // 동일 크기·이동량인 참조는 직전 채널부터 거슬러 참조한다.
                for (int reference = channel - 1; reference >= 0 && property < properties.length; reference--) {
                    Plane earlier = planes.items.get(reference);
                    if (plane.sameShape(earlier)) {
                        JpegXlModularPrediction.reference(properties, property, earlier.samples, width, x, y);
                        property += 4;
                    }
                }
                Arrays.fill(properties, property, properties.length, 0);
                long guess = weighted == null ? 0 : weighted.predict(properties, x, y, local.top, local.left,
                        local.topRight, local.topLeft, local.topTop);
                JpegXlModularTree.Node leaf = tree.select(properties);
                int value = leaf.sample(local.predict(leaf.predictor, guess), entropy.value(leaf.destination));
                samples[index++] = value;
                if (weighted != null) {
                    weighted.update(x, y, value);
                }
            }
        }
    }
}
