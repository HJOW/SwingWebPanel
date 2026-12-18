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
        if (!frame.modular || (frame.flags & JpegXlFrameHeader.USE_DC) != 0) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XL frame needs additional color or image processing");
        }
        int color = !image.xyb && !frame.ycbcr && image.color.space == 1 ? 1 : 3;
        int depth = image.samples.main.bits;
        limits.checkImageSize(frame.width, frame.height);
        Planes planes = planes(frame, color);
        planes.checkSize(limits.getMaxTotalPixels());
        Layout layout = new Layout(frame);
        JpegXlBits bits = region(stream, groups, 0);
        frame.readEffects(bits, layout);
        JpegXlNoise noise = (frame.flags & JpegXlFrameHeader.NOISE) == 0 ? null : new JpegXlNoise(bits);
        float[] quantization = readDcQuantization(bits);
        Model global = bits.read(1) == 0 ? null : Model.read(bits, (int) Math.min(1 << 22, 1024 + samples(planes) / 16));
        Section header = section(bits, planes, depth, 0, layout.side, limits, global);
        Tiles tiles = new Tiles(frame, layout, planes, depth, header, limits, global);
        tiles.globalEnd(bits);
        if (groups.sizes.length != 1) {
            readTiles(stream, groups, tiles);
        }
        return new Result(tiles.finish(), quantization, color, noise);
    }

    /** Creates the untransformed Modular color and extra planes for this frame. / 프레임의 변환 전 Modular 색 및 보조 평면을 만든다. */
    private static Planes planes(JpegXlFrameHeader frame, int color) {
        Planes planes = new Planes();
        for (int channel = 0; channel < color + frame.extraUpsampling.length; channel++) {
            // 타일 좌표의 기준은 주 프레임의 확대 전 해상도다.
            int scale = channel < color ? frame.upsampling : frame.extraUpsampling[channel - color];
            int h = channel < color ? frame.chromaShift(channel, true) : Integer.numberOfTrailingZeros(scale / frame.upsampling);
            int v = channel < color ? frame.chromaShift(channel, false) : h;
            int width = JpegXlUpsampling.divideUp(frame.outputWidth(), channel < color ? scale << h : scale);
            int height = JpegXlUpsampling.divideUp(frame.outputHeight(), channel < color ? scale << v : scale);
            planes.items.add(new Plane(width, height, h, v));
        }
        return planes;
    }

    /** Opens the optional extra-only Modular global section following a VarDCT header. / VarDCT 헤더의 선택 보조 채널 전용 Modular 전역 절을 연다. */
    static Tiles auxiliary(JpegXlBits bits, JpegXlFrameHeader frame, Layout layout, int depth, DecodeLimits limits, Model global)
            throws MediaException {
        if (frame.extraUpsampling.length == 0) {
            return null;
        }
        Planes planes = planes(frame, 0);
        planes.checkSize(limits.getMaxTotalPixels());
        Section header = section(bits, planes, depth, 0, layout.side, limits, global);
        return new Tiles(frame, layout, planes, depth, header, limits, global);
    }

    /** Reads a shared or local tree plus the header and samples for one coded section. / 공유 또는 지역 트리와 한 부호화 절의 헤더 및 표본을 읽는다. */
    static Section section(JpegXlBits bits, Planes planes, int depth, int id, int tileSide, DecodeLimits limits,
            Model global) throws MediaException {
        boolean useGlobal = bits.read(1) != 0;
        int[] parameters = JpegXlWeightedPrediction.readParameters(bits);
        int transformCount = (int) bits.readU32(TRANSFORM_COUNTS, TRANSFORM_BITS);
        JpegXlModularTransform[] transforms = new JpegXlModularTransform[transformCount];
        // 변환 정보를 순서대로 읽으며 부호화에 쓰인 평면 구성과 크기를 미리 계산한다.
        for (int index = 0; index < transforms.length; index++) {
            transforms[index] = JpegXlModularTransform.read(bits, depth);
            transforms[index].prepare(planes);
            planes.checkSize(limits.getMaxTotalPixels());
        }
        int firstTile = planes.metadata;
        long capacity = 1024;
        int distanceWidth = 0;
        // 메타 평면 뒤에서 그룹 크기 이내인 평면까지 전역 절의 범위로 잡는다.
        while (firstTile < planes.items.size()) {
            Plane plane = planes.items.get(firstTile);
            if (plane.width > tileSide || plane.height > tileSide) {
                break; // 전역 절에는 그룹보다 작거나 같은 접두 평면만 들어간다.
            }
            firstTile++;
        }
        // 모든 평면의 저장 공간을 만들고 전역 절의 표본 수와 최대 거리 폭을 구한다.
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
            // 전역 절에 속한 평면을 공유 엔트로피 상태로 복호한다.
            for (int channel = 0; channel < firstTile; channel++) {
                readPlane(planes, channel, id, model.tree, entropy, parameters);
            }
            entropy.finish();
        }
        return new Section(parameters, transforms, firstTile);
    }

    /** Decodes DC and progressive AC tiles in logical group order. / 논리 그룹 순서로 DC와 점진 AC 타일을 복호한다. */
    private static void readTiles(JpegXlBits stream, JpegXlFrameGroups groups, Tiles tiles) throws MediaException {
        int dcCount = (int) tiles.layout.dcGroups;
        int acCount = (int) tiles.layout.acGroups;
        // DC 그룹마다 해당 구간의 데이터를 복호하고 끝 위치를 확인한다.
        for (int index = 0; index < dcCount; index++) {
            JpegXlBits bits = region(stream, groups, 1 + index);
            tiles.dc(bits, index);
            checkEnd(bits);
        }
        checkEnd(region(stream, groups, 1 + dcCount)); // Modular은 전역 VarDCT 계수 표를 사용하지 않는다.
        for (int pass = 0; pass < tiles.minShift.length; pass++) {
            for (int group = 0; group < acCount; group++) {
                int index = pass * acCount + group;
                JpegXlBits bits = region(stream, groups, 2 + dcCount + index);
                tiles.ac(bits, group, pass);
                checkEnd(bits);
            }
        }
    }

    /** Decodes the tiled Modular planes of a frame or its VarDCT auxiliary channels. / 프레임 또는 VarDCT 보조 채널의 타일형 Modular 평면을 복호한다. */
    static final class Tiles {
        /** Main frame tile geometry. / 주 프레임의 타일 배치. */
        private final Layout layout;
        /** Transformed planes into which the tiles are assembled. / 타일을 합쳐 넣는 변환 평면. */
        private final Planes planes;
        /** Main sample depth used by Modular transform syntax. / Modular 변환 구문에 사용하는 주 표본 깊이. */
        private final int depth;
        /** Global transform sequence and the first tiled plane. / 전역 변환 순서와 첫 타일 평면. */
        private final Section header;
        /** Frame decode limits. / 프레임 복호 한도. */
        private final DecodeLimits limits;
        /** Shared Modular predictor and entropy model. / 공유 Modular 예측 및 엔트로피 모델. */
        private final Model global;
        /** Included side shift interval for each progressive pass. / 점진 패스별로 포함하는 변 길이 시프트 구간. */
        private final int[] minShift, maxShift;

        /** Records the progressive pass bounds and global transform. / 점진 패스 범위와 전역 변환을 기록한다. */
        private Tiles(JpegXlFrameHeader frame, Layout layout, Planes planes, int depth, Section header, DecodeLimits limits, Model global) {
            this.layout = layout;
            this.planes = planes;
            this.depth = depth;
            this.header = header;
            this.limits = limits;
            this.global = global;
            minShift = new int[frame.passShifts.length];
            maxShift = new int[minShift.length];
            int minimum = 3, level = 0;
            // 해상도 단계 경계를 따라 패스마다 읽을 평면의 이동량 범위를 정한다.
            for (int pass = 0; pass < minShift.length; pass++) {
                maxShift[pass] = minimum - 1;
                if (level < frame.passEnds.length && frame.passEnds[level] == pass) {
                    minimum = Integer.numberOfTrailingZeros(frame.passUpsampling[level++]);
                }
                minShift[pass] = pass + 1 == minShift.length ? 0 : minimum;
            }
        }

        /** Reads the Modular portion of a DC group. / DC 그룹의 Modular 부분을 읽는다. */
        void dc(JpegXlBits bits, int group) throws MediaException {
            int side = layout.side * 8;
            int x = group % layout.dcWidth * side, y = group / layout.dcWidth * side;
            readTile(bits, planes, depth, header.firstTilePlane, x, y, side, 3, 31,
                    1 + (int) layout.dcGroups + group, limits, global);
        }

        /** Checks the global group end, allowing an empty ANS stream before padding. / 빈 ANS 스트림과 패딩을 고려해 전역 그룹의 끝을 검사한다. */
        void globalEnd(JpegXlBits bits) throws MediaException {
            if (header.firstTilePlane == 0 && bits.remaining() >= 32 && bits.remaining() < 40) {
                // 일부 인코더는 표본을 모두 타일에 넣어도 전역 ANS 종료 상태를 기록한다.
                if (bits.read(32) != JpegXlAns.SIGNATURE) {
                    throw JpegXlFrameHeader.invalid("invalid empty JPEG XL Modular state");
                }
            }
            checkEnd(bits);
        }

        /** Reads the Modular portion of one AC group pass. / AC 그룹 한 패스의 Modular 부분을 읽는다. */
        void ac(JpegXlBits bits, int group, int pass) throws MediaException {
            int side = layout.side;
            int x = group % layout.width * side, y = group / layout.width * side;
            int id = (int) (1 + 3 * layout.dcGroups + QUANTIZATION_STREAMS + pass * layout.acGroups + group);
            readTile(bits, planes, depth, header.firstTilePlane, x, y, side, minShift[pass], maxShift[pass], id, limits, global);
        }

        /** Reverses the frame transform after all tiles and returns the samples. / 모든 타일을 읽고 프레임 변환을 역으로 적용한 표본을 반환한다. */
        int[][] finish() throws MediaException {
            header.reverse(planes);
            int[][] result = new int[planes.items.size()][];
            // 복원을 마친 평면들의 표본 배열을 채널 순서로 모은다.
            for (int i = 0; i < result.length; i++) {
                result[i] = planes.items.get(i).samples;
            }
            return result;
        }
    }

    /** Reads one tile and copies its restored planes into frame coordinates. / 타일 하나를 읽고 복원한 평면을 프레임 좌표에 복사한다. */
    private static void readTile(JpegXlBits bits, Planes planes, int depth, int first, int x, int y, int side,
            int minShift, int maxShift, int id, DecodeLimits limits, Model global) throws MediaException {
        Planes tile = new Planes();
        List<Plane> targets = new ArrayList<Plane>();
        // 이 패스의 해상도에 해당하는 평면에서 현재 그룹이 덮는 영역을 고른다.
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
            // 그룹에서 복호한 영역을 채널별 전체 평면의 제자리에 복사한다.
            for (int channel = 0; channel < tile.items.size(); channel++) {
                Plane source = tile.items.get(channel);
                Plane target = targets.get(channel);
                int start = (y >> target.vertical) * target.width + (x >> target.horizontal);
                for (int row = 0; row < source.height; row++) { // 부호화 그룹의 행을 전체 평면 위치에 옮긴다.
                    System.arraycopy(source.samples, row * source.width, target.samples, start + row * target.width, source.width);
                }
            }
        }
    }

    /** Opens only the bytes of one logical frame group. / 논리 프레임 그룹 하나의 바이트만 연다. */
    static JpegXlBits region(JpegXlBits bits, JpegXlFrameGroups groups, int index) throws MediaException {
        return bits.slice(groups.offsets[index], groups.sizes[index]);
    }

    /** Checks byte alignment and that the entire group was consumed. / 바이트 정렬과 그룹을 모두 읽었는지 검사한다. */
    static void checkEnd(JpegXlBits bits) throws MediaException {
        bits.alignZero();
        if (bits.remaining() != 0) {
            throw JpegXlFrameHeader.invalid("unconsumed Modular group data");
        }
    }

    /** Counts samples before allocation. / 할당 전에 표본을 센다. */
    private static long samples(Planes planes) {
        long total = 0;
        // 평면별 면적을 더해 전체 표본 수를 구한다.
        for (Plane plane : planes.items) {
            total += (long) plane.width * plane.height;
        }
        return total;
    }

    /** A predictor tree and shared residual tables. / 예측 트리와 공유 잔차 표. */
    static final class Model {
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
    static final class Section {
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
            // 부호화 때와 반대 순서로 변환을 되돌린다.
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
        // X, Y, B 성분의 DC 양자화 계수를 읽고 너무 작은 값은 거부한다.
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
        /** Optional synthetic grain parameters. / 선택 합성 입자 매개변수. */
        final JpegXlNoise noise;

        /** Stores the frame planes together with their numeric layout. / 프레임 평면과 그 수치 배치를 함께 보관한다. */
        Result(int[][] samples, float[] dc, int colors, JpegXlNoise noise) {
            this.samples = samples;
            this.dc = dc;
            this.colors = colors;
            this.noise = noise;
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
        // 채널의 표본을 래스터 순서로 예측과 잔차에서 복원한다.
        for (int y = 0; y < height; y++) {
            properties[2] = y;
            properties[9] = 0;
            // 행 안의 표본마다 주변값과 앞 채널로 속성을 만들고 트리에서 예측 방식을 고른다.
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
