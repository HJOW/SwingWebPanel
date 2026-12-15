package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlFrameGroups.Layout;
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
    /** Number of slots reserved for VarDCT quantization streams in the per-frame stream numbering. / 프레임 스트림 번호에서 VarDCT 양자화 스트림을 위해 예약한 슬롯 수. */
    private static final int QUANTIZATION_STREAMS = 17;
    /** Default DC quants for XYB dequantization in X, Y, and B order. / X, Y, B 순서의 기본 XYB DC 역양자화 배율. */
    private static final float[] DEFAULT_DC = {1f / 4096f, 1f / 512f, 1f / 256f};

    /** Prevents construction of the group decoder. / 그룹 디코더의 인스턴스 생성을 막는다. */
    private JpegXlModularGroup() {
    }

    /** Reconstructs Modular frame planes from combined or separate DC and AC groups. / 결합 또는 분리된 DC 및 AC 그룹에서 Modular 프레임 평면을 복원한다. */
    static Result read(JpegXlBits stream, JpegXlImageMetadata image, JpegXlFrameHeader frame,
            JpegXlFrameGroups groups, DecodeLimits limits) throws MediaException {
        if (!frame.modular || (frame.flags & (1 | 2 | 16 | 32)) != 0 || frame.upsampling != 1 || frame.dcLevel != 0) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XL frame needs additional color or image processing");
        }
        int color = !image.xyb && !frame.ycbcr && image.color.space == 1 ? 1 : 3;
        int channels = color + frame.extraUpsampling.length;
        int depth = image.samples.main.bits;
        Planes planes = new Planes();
        limits.checkImageSize(frame.width, frame.height);
        for (int channel = 0; channel < channels; channel++) {
            // 주 성분은 전체 크기이고 추가 성분에는 개별 확대 배율이 적용된다.
            int scale = channel < color ? 1 : frame.extraUpsampling[channel - color];
            int shift = Integer.numberOfTrailingZeros(scale);
            if (frame.ycbcr && channel < color && frame.chroma[channel] != frame.chroma[0]) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XL chroma upsampling");
            }
            int width = (int) ((frame.width + (long) scale - 1) / scale);
            int height = (int) ((frame.height + (long) scale - 1) / scale);
            planes.items.add(new Plane(width, height, shift, shift));
        }
        planes.checkSize(limits.getMaxTotalPixels());
        Layout layout = new Layout(frame);
        JpegXlBits bits = region(stream, groups, 0);
        float[] quantization = readDcQuantization(bits);
        Model global = bits.read(1) == 0 ? null : Model.read(bits, (int) Math.min(1 << 22, 1024 + samples(planes) / 16));
        Section header = section(bits, planes, depth, 0, layout.side, limits, global);
        checkEnd(bits);
        if (groups.sizes.length != 1) {
            readTiles(stream, groups, frame, layout, depth, planes, header.firstTilePlane, limits, global);
        }
        header.reverse(planes);
        int[][] result = new int[channels][];
        for (int index = 0; index < channels; index++) {
            result[index] = planes.items.get(index).samples;
        }
        return new Result(result, quantization, color);
    }

    /** Reads a shared or local tree plus the header and samples for one coded section. / 공유 또는 지역 트리와 한 부호화 절의 헤더 및 표본을 읽는다. */
    private static Section section(JpegXlBits bits, Planes planes, int depth, int id, int tileSide, DecodeLimits limits,
            Model global) throws MediaException {
        boolean useGlobal = bits.read(1) != 0;
        int[] parameters = JpegXlWeightedPrediction.readParameters(bits);
        int transformCount = (int) bits.readU32(TRANSFORM_COUNTS, TRANSFORM_BITS);
        JpegXlModularTransform[] transforms = new JpegXlModularTransform[transformCount];
        for (int index = 0; index < transforms.length; index++) {
            transforms[index] = JpegXlModularTransform.read(bits, depth);
            transforms[index].prepare(planes);
            planes.checkSize(limits.getMaxTotalPixels());
        }
        int firstTile = planes.metadata;
        long capacity = 1024;
        int distanceWidth = 0;
        while (firstTile < planes.items.size()) {
            Plane plane = planes.items.get(firstTile);
            if (plane.width > tileSide || plane.height > tileSide) {
                break; // 전역 절에는 그룹보다 작거나 같은 접두 평면만 들어간다.
            }
            firstTile++;
        }
        for (int channel = 0; channel < planes.items.size(); channel++) {
            Plane plane = planes.items.get(channel);
            plane.allocate();
            if (channel < firstTile && plane.samples.length != 0) {
                capacity += plane.samples.length;
                distanceWidth = Math.max(distanceWidth, plane.width);
            }
        }
        if (distanceWidth != 0) {
            Model model = useGlobal ? global : Model.read(bits, (int) Math.min(1 << 20, capacity));
            if (model == null) {
                throw JpegXlFrameHeader.invalid("missing global Modular tree");
            }
            JpegXlEntropy entropy = model.tables.open(bits, distanceWidth);
            for (int channel = 0; channel < firstTile; channel++) {
                readPlane(planes, channel, id, model.tree, entropy, parameters);
            }
            entropy.finish();
        }
        return new Section(parameters, transforms, firstTile);
    }

    /** Decodes DC and progressive AC tiles in logical group order. / 논리 그룹 순서로 DC와 점진 AC 타일을 복호한다. */
    private static void readTiles(JpegXlBits stream, JpegXlFrameGroups groups, JpegXlFrameHeader frame, Layout layout,
            int depth, Planes planes, int first, DecodeLimits limits, Model global) throws MediaException {
        int dcCount = (int) layout.dcGroups;
        int acCount = (int) layout.acGroups;
        int dcSide = layout.side * 8;
        for (int index = 0; index < dcCount; index++) {
            int x = index % layout.dcWidth * dcSide;
            int y = index / layout.dcWidth * dcSide;
            readTile(region(stream, groups, 1 + index), planes, depth, first, x, y, dcSide, 3, 31,
                    1 + dcCount + index, limits, global);
        }
        checkEnd(region(stream, groups, 1 + dcCount)); // Modular은 전역 VarDCT 계수 표를 사용하지 않는다.
        int minShift = 3;
        int level = 0;
        for (int pass = 0; pass < frame.passShifts.length; pass++) {
            int maxShift = minShift - 1;
            if (level < frame.passEnds.length && frame.passEnds[level] == pass) {
                minShift = Integer.numberOfTrailingZeros(frame.passUpsampling[level++]);
            }
            if (pass + 1 == frame.passShifts.length) {
                minShift = 0;
            }
            for (int group = 0; group < acCount; group++) {
                int index = pass * acCount + group;
                int x = group % layout.width * layout.side;
                int y = group / layout.width * layout.side;
                readTile(region(stream, groups, 2 + dcCount + index), planes, depth, first, x, y, layout.side,
                        minShift, maxShift, 1 + 3 * dcCount + QUANTIZATION_STREAMS + index, limits, global);
            }
        }
    }

    /** Reads one tile and copies its restored planes into frame coordinates. / 타일 하나를 읽고 복원한 평면을 프레임 좌표에 복사한다. */
    private static void readTile(JpegXlBits bits, Planes planes, int depth, int first, int x, int y, int side,
            int minShift, int maxShift, int id, DecodeLimits limits, Model global) throws MediaException {
        Planes tile = new Planes();
        List<Plane> targets = new ArrayList<Plane>();
        for (int index = first; index < planes.items.size(); index++) {
            Plane plane = planes.items.get(index);
            int shift = Math.min(plane.horizontal, plane.vertical);
            if (shift < minShift || shift > maxShift) {
                continue; // 이 패스에 속하지 않는 해상도의 평면은 읽지 않는다.
            }
            int width = Math.min(side >> plane.horizontal, plane.width - (x >> plane.horizontal));
            int height = Math.min(side >> plane.vertical, plane.height - (y >> plane.vertical));
            if (width > 0 && height > 0) {
                tile.items.add(new Plane(width, height, plane.horizontal, plane.vertical));
                targets.add(plane);
            }
        }
        if (!tile.items.isEmpty()) {
            Section section = section(bits, tile, depth, id, Integer.MAX_VALUE, limits, global);
            section.reverse(tile);
            for (int channel = 0; channel < tile.items.size(); channel++) {
                Plane source = tile.items.get(channel);
                Plane target = targets.get(channel);
                int start = (y >> target.vertical) * target.width + (x >> target.horizontal);
                for (int row = 0; row < source.height; row++) { // 부호화 그룹의 행을 전체 평면 위치에 옮긴다.
                    System.arraycopy(source.samples, row * source.width, target.samples, start + row * target.width, source.width);
                }
            }
        }
        checkEnd(bits);
    }

    /** Opens only the bytes of one logical frame group. / 논리 프레임 그룹 하나의 바이트만 연다. */
    private static JpegXlBits region(JpegXlBits bits, JpegXlFrameGroups groups, int index) throws MediaException {
        return bits.slice(groups.offsets[index], groups.sizes[index]);
    }

    /** Checks byte alignment and that the entire group was consumed. / 바이트 정렬과 그룹을 모두 읽었는지 검사한다. */
    private static void checkEnd(JpegXlBits bits) throws MediaException {
        bits.alignZero();
        if (bits.remaining() != 0) {
            throw JpegXlFrameHeader.invalid("unconsumed Modular group data");
        }
    }

    /** Counts samples before allocation. / 할당 전에 표본을 센다. */
    private static long samples(Planes planes) {
        long total = 0;
        for (Plane plane : planes.items) {
            total += (long) plane.width * plane.height;
        }
        return total;
    }

    /** A predictor tree and shared residual tables. / 예측 트리와 공유 잔차 표. */
    private static final class Model {
        /** Meta-adaptive predictor choices. / 메타 적응 예측 선택. */
        final JpegXlModularTree tree;
        /** Shared residual tables. / 공유 잔차 표. */
        final JpegXlEntropy.Tables tables;

        /** Associates a tree with its tables. / 트리와 그 표를 연결한다. */
        private Model(JpegXlModularTree tree, JpegXlEntropy.Tables tables) {
            this.tree = tree;
            this.tables = tables;
        }

        /** Reads a model from its containing group. / 포함하는 그룹에서 모델을 읽는다. */
        static Model read(JpegXlBits bits, int limit) throws MediaException {
            JpegXlModularTree tree = JpegXlModularTree.read(bits, limit);
            return new Model(tree, JpegXlEntropy.readTables(bits, tree.contexts));
        }
    }

    /** Transform steps and predictor settings for one decoded section. / 복호한 절 하나의 변환 단계와 예측 설정. */
    private static final class Section {
        /** Weighted predictor parameters used by palette reconstruction. / 팔레트 복원에 사용하는 가중 예측 설정. */
        final int[] parameters;
        /** Serialized channel transforms. / 직렬화한 채널 변환. */
        final JpegXlModularTransform[] transforms;
        /** First plane whose contents are supplied by tiles. / 타일이 내용을 제공하는 첫 평면. */
        final int firstTilePlane;

        /** Records a section's restoration state. / 절의 복원 상태를 기록한다. */
        Section(int[] parameters, JpegXlModularTransform[] transforms, int firstTilePlane) {
            this.parameters = parameters;
            this.transforms = transforms;
            this.firstTilePlane = firstTilePlane;
        }

        /** Reverses the transform sequence after all pixels are present. / 모든 화소를 얻은 뒤 변환 순서를 역으로 적용한다. */
        void reverse(Planes planes) throws MediaException {
            for (int index = transforms.length - 1; index >= 0; index--) {
                transforms[index].reverse(planes, parameters);
            }
        }
    }

    /** Reads the DC quantization prefix shared by Modular and VarDCT groups. / Modular와 VarDCT 그룹의 공통 DC 양자화 접두부를 읽는다. */
    static float[] readDcQuantization(JpegXlBits bits) throws MediaException {
        if (bits.read(1) != 0) {
            return DEFAULT_DC;
        }
        float[] coefficients = new float[3];
        for (int channel = 0; channel < 3; channel++) {
            coefficients[channel] = JpegXlSampleFormat.readFiniteHalf(bits) / 128f;
            if (coefficients[channel] < 1e-8f) {
                throw JpegXlFrameHeader.invalid("invalid DC quantization value");
            }
        }
        return coefficients;
    }

    /** Modular source samples with their color plane count and per-frame dequantization settings. / 색 평면 수와 프레임별 역양자화 설정이 붙은 Modular 원본 표본. */
    static final class Result {
        /** Decoded source planes in codestream channel order. / 코드스트림 채널 순서의 복호 원본 평면. */
        final int[][] samples;
        /** XYB dequantization coefficients in X, Y, B order. / X, Y, B 순서의 XYB 역양자화 계수. */
        final float[] dc;
        /** Number of color planes before the extra channels. / 보조 채널 앞의 색 평면 개수. */
        final int colors;

        /** Stores the frame planes together with their numeric layout. / 프레임 평면과 그 수치 배치를 함께 보관한다. */
        Result(int[][] samples, float[] dc, int colors) {
            this.samples = samples;
            this.dc = dc;
            this.colors = colors;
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
