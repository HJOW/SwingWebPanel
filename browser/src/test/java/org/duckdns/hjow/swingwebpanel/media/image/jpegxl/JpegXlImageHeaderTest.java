package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks the JPEG XL size and orientation fields against reference codestreams and boundary cases.
 * <p>
 * JPEG XL 크기와 방향 필드를 기준 코드스트림과 경계 사례에 대조한다.
 */
public final class JpegXlImageHeaderTest {

    /** Creates the test suite. / 시험 모음을 만든다. */
    public JpegXlImageHeaderTest() {
    }

    /**
     * Checks independently encoded JPEG XL image sizes, including an oriented conformance image.
     * <p>
     * 방향이 지정된 적합성 이미지를 포함하여 독립적으로 인코딩한 JPEG XL 이미지 크기를 검증한다.
     *
     * @throws MediaException if the header cannot be read / 헤더를 읽을 수 없으면 발생
     */
    public void testReferenceDimensionsAndOrientation() throws MediaException {
        assertHeader("ff0a084010090800", 3, 2, 1, 3, 2);
        assertHeader("ff0aea1260be0442", 500, 606, 5, 606, 500);
        assertHeader("ff0afa31e89f8010", 1280, 1600, 1, 1280, 1600);
        assertHeader("ff0afa1fc1c86004", 1024, 1024, 1, 1024, 1024);
    }

    /** Compares JPEG XL sample and extra-channel metadata with independent conformance manifests. / JPEG XL 표본 및 보조 채널 메타데이터를 독립 적합성 manifest와 비교한다. */
    public void testReferenceSampleFormats() throws MediaException {
        JpegXlBits alphaBits = new JpegXlBits(bytes("ff0afa1fc1c860044808181000b8000b"));
        JpegXlImageHeader alphaHeader = JpegXlImageHeader.read(alphaBits, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        JpegXlSampleFormat alpha = JpegXlSampleFormat.read(alphaBits, alphaHeader);
        Check.equal(9, alpha.main.bits, "alpha_triangles main channel depth");
        Check.equal(0, alpha.main.exponent, "alpha_triangles uses integer samples");
        Check.equal(1, alpha.channels.size(), "alpha_triangles extra channel count");
        Check.equal(9, alpha.channels.get(0).depth.bits, "alpha_triangles alpha channel depth");
        Check.equal(JpegXlSampleFormat.ALPHA, alpha.channels.get(0).type, "alpha channel type");
        JpegXlBits cmykBits = new JpegXlBits(bytes("ff0af81f50a00012ae02110d50a113ef1cc4cc1e4858206a"));
        JpegXlImageHeader cmykHeader = JpegXlImageHeader.read(cmykBits, JpegXlLevel.LEVEL_10, DecodeLimits.DEFAULT);
        JpegXlSampleFormat cmyk = JpegXlSampleFormat.read(cmykBits, cmykHeader);
        Check.equal(8, cmyk.main.bits, "cmyk_layers main channel depth");
        Check.equal(2, cmyk.channels.size(), "cmyk_layers auxiliary channel count");
        Check.equal(JpegXlSampleFormat.BLACK, cmyk.channels.get(0).type, "black ink plane");
        Check.equal(JpegXlSampleFormat.ALPHA, cmyk.channels.get(1).type, "alpha plane");
        Check.equal(8, cmyk.channels.get(1).depth.bits, "cmyk_layers alpha channel depth");
    }

    /** Compares independent 16-bit, floating-point and spot color streams. / 독립 인코딩한 16비트, 부동 소수점, 별색 스트림을 대조한다. */
    public void testIndependentWideSamplesAndSpotInks() throws MediaException {
        JpegXlBits rgb = new JpegXlBits(bytes("ff0a48001ee0071208"));
        JpegXlCodestreamHeader header = JpegXlCodestreamHeader.read(rgb, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        Check.equal(16, header.image.samples.main.bits, "16-bit integer color");
        Check.equal(0, header.image.samples.main.exponent, "integer exponent width");
        Check.equal(Long.valueOf(64), Long.valueOf(rgb.position()), "RGB frame boundary");
        JpegXlBits alpha = new JpegXlBits(bytes("ff0a48001ee047f0032408"));
        header = JpegXlCodestreamHeader.read(alpha, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        Check.equal(16, header.image.samples.channels.get(0).depth.bits, "wide alpha plane");
        Check.equal(Long.valueOf(80), Long.valueOf(alpha.position()), "RGBA frame boundary");
        JpegXlBits floating = new JpegXlBits(bytes("ff0a48001e9003285a0408"));
        header = JpegXlCodestreamHeader.read(floating, JpegXlLevel.LEVEL_10, DecodeLimits.DEFAULT);
        Check.equal(32, header.image.samples.main.bits, "32-bit floating point color");
        Check.equal(8, header.image.samples.main.exponent, "floating point exponent width");
        Check.equal(Long.valueOf(80), Long.valueOf(floating.position()), "float frame boundary");
        JpegXlBits spot = new JpegXlBits(bytes("ff0a784cfc30e00710fc80918c910d2d0e000fc10fdcec00001cee00f0109e3006a0d090"));
        JpegXlImageHeader image = JpegXlImageHeader.read(spot, JpegXlLevel.LEVEL_10, DecodeLimits.DEFAULT);
        JpegXlSampleFormat channels = JpegXlSampleFormat.read(spot, image);
        Check.equal(3, channels.channels.size(), "alpha and two spot planes");
        Check.equal(JpegXlSampleFormat.ALPHA, channels.channels.get(0).type, "independent alpha type");
        for (int index = 1; index < channels.channels.size(); index++) { // 적합성 사례의 두 별색 채널을 순서대로 확인한다.
            Check.equal(JpegXlSampleFormat.SPOT_COLOR, channels.channels.get(index).type, "spot channel");
            Check.equal(16, channels.channels.get(index).depth.bits, "spot precision");
        }
    }

    /** Checks floating-point, named spot color and default alpha metadata and the next bit field. / 부동 소수점, 이름 있는 별색, 기본 알파 메타데이터와 다음 비트 필드를 검증한다. */
    public void testFloatAndSpotColorSampleFormats() throws MediaException {
        Fields fields = new Fields();
        fields.put(1, 1);
        fields.put(0, 5);
        fields.put(1, 3);
        fields.put(0, 1);
        fields.put(0, 1);
        fields.put(1, 1);
        fields.put(1, 2);
        fields.put(4, 4);
        fields.put(0, 1);
        fields.put(2, 2);
        fields.put(0, 4);
        fields.put(0, 1);
        fields.put(2, 2);
        fields.put(0, 4);
        fields.put(0, 1);
        fields.put(0, 2);
        fields.put(0, 2);
        fields.put(1, 2);
        fields.put(1, 4);
        fields.put('S', 8);
        fields.put(0, 16);
        fields.put(0x3c00, 16);
        fields.put(0x3400, 16);
        fields.put(0x3800, 16);
        fields.put(1, 1);
        fields.put(5, 3);
        byte[] encoded = fields.bytes();
        JpegXlBits bits = new JpegXlBits(encoded);
        JpegXlImageHeader header = JpegXlImageHeader.read(bits, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        JpegXlSampleFormat samples = JpegXlSampleFormat.read(bits, header);
        Check.equal(16, samples.main.bits, "floating sample bit count");
        Check.equal(5, samples.main.exponent, "floating sample exponent count");
        Check.isTrue(!samples.modularShorts, "wide modular planes were requested");
        JpegXlSampleFormat.ExtraChannel spot = samples.channels.get(0);
        Check.equal(JpegXlSampleFormat.SPOT_COLOR, spot.type, "spot channel type");
        Check.equal("S", spot.name, "channel name");
        Check.isTrue(spot.spotColor[1] == 1 && spot.spotColor[2] == 0.25 && spot.spotColor[3] == 0.5, "spot color sample and opacity decoding");
        Check.equal(8, samples.channels.get(1).depth.bits, "default alpha depth");
        Check.equal(5, (int) bits.read(3), "the next field begins at the correct bit");
        try {
            JpegXlBits truncated = new JpegXlBits(Arrays.copyOf(encoded, encoded.length - 3));
            JpegXlSampleFormat.read(truncated, JpegXlImageHeader.read(truncated, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT));
            throw new AssertionError("Truncated JPEG XL spot color was accepted");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "truncated extra-channel data");
        }
    }

    /** Reads encoded color and tone mapping fields and skips a bounded extension before the transform data. / 부호화한 색상과 톤 매핑 필드를 읽고 변환 데이터 전의 제한된 확장을 건너뛴다. */
    public void testColorToneAndExtensionBoundary() throws MediaException {
        Fields fields = new Fields();
        fields.put(1, 1);
        fields.put(0, 5);
        fields.put(1, 3);
        fields.put(0, 1);
        fields.put(1, 1);
        fields.put(0, 6);
        fields.put(0, 1);
        fields.put(0, 2);
        fields.put(1, 1);
        fields.put(0, 2);
        fields.put(0, 1);
        fields.put(0, 1);
        fields.put(0, 1);
        fields.put(1, 2);
        fields.put(2, 2);
        fields.put(8, 4);
        fields.put(1, 1);
        fields.put(4000000, 24);
        fields.put(1, 2);
        fields.put(0, 1);
        fields.put(0x5bf8, 16);
        fields.put(0x3800, 16);
        fields.put(1, 1);
        fields.put(0x3400, 16);
        fields.put(1, 2);
        fields.put(0, 4);
        fields.put(1, 2);
        fields.put(4, 4);
        fields.put(13, 5);
        fields.put(6, 3);
        byte[] packed = fields.bytes();
        JpegXlBits bits = new JpegXlBits(packed);
        JpegXlImageMetadata metadata = JpegXlImageMetadata.read(bits, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        Check.isTrue(!metadata.xyb && !metadata.color.icc, "enumerated non-XYB encoding");
        Check.equal(1, metadata.color.space, "grayscale color encoding");
        Check.equal(10, metadata.color.white, "equal-energy white point");
        Check.isTrue(metadata.color.gamma == 0.4 && metadata.color.intent == 1, "encoded gamma and rendering intent");
        Check.isTrue(metadata.tone.maxNits == 255 && metadata.tone.minNits == 0.5 && metadata.tone.relative
                && metadata.tone.linearBelow == 0.25, "finite luminance values with a relative linear threshold");
        Check.equal(6, (int) bits.read(3), "transform data follows the declared extension bit count");
        try {
            JpegXlImageMetadata.read(new JpegXlBits(Arrays.copyOf(packed, packed.length - 2)), JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
            throw new AssertionError("Truncated JPEG XL extension was accepted");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "extension data is bounded by the codestream");
        }
    }

    /** Reads the tone and ICC indicator in independent alpha and CMYK streams. / 독립 알파 및 CMYK 스트림의 톤과 ICC 표식을 읽는다. */
    public void testReferenceImageMetadata() throws MediaException {
        JpegXlBits alpha = new JpegXlBits(bytes("ff0afa1fc1c860044808181000b8000b80836d3bc618595e78a72426c51bf520"));
        JpegXlImageMetadata alphaImage = JpegXlImageMetadata.read(alpha, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        Check.isTrue(alphaImage.tone.maxNits == 255 && alphaImage.tone.minNits == 0, "alpha_triangles tone mapping");
        JpegXlBits cmyk = new JpegXlBits(bytes("ff0af81f50a00012ae02110d50a113ef1cc4cc1e4858206a82932476103d6514"));
        JpegXlImageMetadata cmykImage = JpegXlImageMetadata.read(cmyk, JpegXlLevel.LEVEL_10, DecodeLimits.DEFAULT);
        Check.isTrue(cmykImage.color.icc && cmykImage.tone.maxNits == 255, "cmyk_layers retains a color profile indicator and intensity");
    }

    /** Reads a custom opsin matrix and upsampling kernels without crossing the first frame boundary. / 사용자 지정 옵신 행렬과 커널을 첫 프레임 경계를 넘지 않고 읽는다. */
    public void testCustomTransformsAndFrameBoundary() throws MediaException {
        Fields fields = defaultImage();
        fields.put(0, 1);
        fields.put(0, 1);
        for (int i = 0; i < 16; i++) { // 옵신 행렬 9계수와 바이어스 7계수 중 첫 값만 1이다.
            fields.put(i == 0 ? 0x3c00 : 0, 16);
        }
        fields.put(5, 3);
        for (int i = 0; i < 225; i++) { // 2배와 8배 커널 두 개에 서로 다른 값을 쓴다.
            fields.put(i < 15 ? 0x3800 : 0xbc00, 16);
        }
        fields.put(0, 1);
        fields.put(0x69, 8);
        byte[] encoded = fields.bytes();
        JpegXlBits bits = new JpegXlBits(encoded);
        JpegXlCodestreamHeader header = JpegXlCodestreamHeader.read(bits, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        Check.equal(3888L, header.nextBit, "the first frame starts after the binary16 fields and zero padding");
        Check.equal(0x69, (int) bits.read(8), "the first frame byte is available to the caller");
        Check.isTrue(header.transform.opsin[0] == 1 && header.transform.opsin[15] == 0, "matrix and bias fields remain in wire order");
        Check.equal(15, header.transform.weights[0].length, "2x kernel coefficient count");
        Check.isNull(header.transform.weights[1], "4x kernel uses defaults");
        Check.equal(210, header.transform.weights[2].length, "8x kernel coefficient count");
        Check.isTrue(header.transform.weights[0][14] == 0.5f && header.transform.weights[2][209] == -1,
                "both kernel families retain finite coefficients");
        verifyCorruptTransform(Arrays.copyOf(encoded, encoded.length - 4));
    }

    /** Checks independent default transform and ICC-bearing samples. / 독립 기본 변환 및 ICC 포함 표본을 확인한다. */
    public void testReferenceTransformAndIccHeaders() throws MediaException {
        JpegXlBits pattern = new JpegXlBits(bytes("ff0a0840100908000100a4004b12c582852496d09d2425002954eedb"));
        JpegXlCodestreamHeader plain = JpegXlCodestreamHeader.read(pattern, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        Check.equal(0L, plain.iccSymbols, "the independent 3x2 image uses its enumerated color encoding");
        Check.isNull(plain.transform.opsin, "the independent sample uses default opsin values");
        Check.equal(0L, plain.nextBit % 8, "the independent sample reaches a byte-aligned frame header");
        JpegXlBits cmyk = new JpegXlBits(bytes("ff0af81f50a00012ae02110d50a113ef1cc4cc1e4858206a82932476103d65140f6c933ec9fba629b88a000880000830318"));
        JpegXlCodestreamHeader profile = JpegXlCodestreamHeader.read(cmyk, JpegXlLevel.LEVEL_10, DecodeLimits.DEFAULT);
        Check.isTrue(profile.image.color.icc && profile.iccSymbols > 128 && profile.nextBit == cmyk.position(),
                "the CMYK stream exposes an ICC symbol count followed by entropy data");
    }

    /** Rejects invalid padding and nonfinite custom coefficients. / 잘못된 패딩과 유한하지 않은 사용자 지정 계수를 거부한다. */
    public void testBadTransformAndAlignment() throws MediaException {
        Fields badPadding = defaultImage();
        badPadding.put(1, 1);
        badPadding.put(1, 5);
        verifyCorruptTransform(badPadding.bytes());
        Fields nonfinite = defaultImage();
        nonfinite.put(0, 2);
        nonfinite.put(0x7c00, 16);
        verifyCorruptTransform(nonfinite.bytes());
    }

    /** Starts a square image with default image metadata and no transform bit yet. / 이미지 메타데이터가 기본값인 정사각형 스트림을 변환 비트 앞까지 만든다. */
    private static Fields defaultImage() {
        Fields fields = new Fields();
        fields.put(1, 1);
        fields.put(0, 5);
        fields.put(1, 3);
        fields.put(1, 1);
        return fields;
    }

    /** Checks that malformed transform fields fail in the bit reader. / 잘못된 변환 필드가 비트 판독기에서 거부되는지 확인한다. */
    private static void verifyCorruptTransform(byte[] data) throws MediaException {
        try {
            JpegXlCodestreamHeader.read(new JpegXlBits(data), JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
            throw new AssertionError("Invalid JPEG XL transform was accepted");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "invalid transform code stream");
        }
    }

    /**
     * Checks the seven ratios, both explicit size representations, and all eight orientations.
     * <p>
     * 일곱 종횡비와 두 명시적 크기 형식 및 여덟 방향을 검사한다.
     *
     * @throws MediaException if the header cannot be read / 헤더를 읽을 수 없으면 발생
     */
    public void testAspectRatiosAndUnsignedWidths() throws MediaException {
        int[] widths = { 48, 40, 48, 53, 60, 71, 50, 80 };
        // 높이가 40인 축약 헤더에서 명시 너비와 모든 종횡비를 확인한다.
        for (int ratio = 0; ratio < widths.length; ratio++) {
            Fields fields = new Fields();
            fields.put(1, 1);
            fields.put(4, 5);
            fields.put(ratio, 3);
            if (ratio == 0) {
                fields.put(5, 5);
            }
            fields.put(0, 1);
            fields.put(1, 1);
            fields.put(ratio, 3);
            fields.put(0, 3);
            JpegXlImageHeader header = read(fields.bytes());
            Check.equal(widths[ratio], header.width, "ratio " + ratio);
            Check.equal(40, header.height, "compact height");
            Check.equal(1 + ratio, header.orientation, "orientation " + ratio);
            Check.equal(ratio < 4 ? widths[ratio] : 40, header.displayWidth(), "display width");
        }
        int[] bits = { 9, 13, 18, 30 };
        // 네 구간의 최댓값이 부호 있는 값으로 잘리지 않는지 확인한다.
        for (int choice = 0; choice < bits.length; choice++) {
            Fields fields = new Fields();
            fields.put(0, 1);
            fields.put(0, 2);
            fields.put(0, 9);
            fields.put(0, 3);
            fields.put(choice, 2);
            fields.put((1 << bits[choice]) - 1, bits[choice]);
            fields.put(1, 1);
            byte[] encoded = fields.bytes();
            DecodeLimits limits = new DecodeLimits(1L << 30, encoded.length, 1, 1L << 30);
            JpegXlImageHeader header = JpegXlImageHeader.read(new JpegXlBits(encoded), JpegXlLevel.LEVEL_10, limits);
            Check.equal(1 << bits[choice], header.width, "full width case " + choice);
            Check.equal(1, header.height, "full height");
        }
    }

    /**
     * Confirms bit order, padding-free reads and controlled failures on incomplete or oversized headers.
     * <p>
     * 비트 순서와 패딩 없는 읽기를 확인하고 잘렸거나 과대한 헤더를 거부하는지 검증한다.
     *
     * @throws MediaException if the valid fields cannot be read / 유효한 필드를 읽을 수 없으면 발생
     */
    public void testBitOrderAndFailedHeaders() throws MediaException {
        JpegXlBits bits = new JpegXlBits(bytes("81ffffffff5a"));
        Check.isTrue(bits.read(0) == 0, "zero bit field");
        Check.isTrue(bits.read(7) == 1, "least significant bits first");
        Check.isTrue(bits.read(32) == 0xffffffffL, "unsigned 32-bit field across bytes");
        Check.isTrue(bits.read(9) == 0xb5, "remaining nine bits");
        try {
            bits.read(1);
            Check.isTrue(false, "end of stream");
        } catch (MediaException ex) {
            Check.isTrue(ex.getKind() == MediaException.Kind.CORRUPT, "no synthetic padding");
        }
        byte[] sample = bytes("ff0aea1260be0442");
        // 방향을 읽을 수 있기 전의 모든 바이트 경계에서 잘림을 검사한다.
        for (int length = 0; length < 7; length++) {
            assertFailure(Arrays.copyOf(sample, length), DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        }
        assertFailure(bytes("89504e470d0a1a0a"), DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        assertFailure(sample, new DecodeLimits(1000, sample.length, 1, 1000), MediaException.Kind.TOO_LARGE);
    }

    /**
     * Checks level boundaries separately from the browser image budget.
     * <p>
     * 레벨의 경계를 브라우저 이미지 한도와 함께 검증한다.
     *
     * @throws MediaException if dimensions inside the declared level are rejected / 레벨 안쪽의 치수가 거부되면 발생
     */
    public void testLevelPixelLimits() throws MediaException {
        JpegXlLevel.LEVEL_5.validateSize(1 << 18, 1024);
        JpegXlLevel.LEVEL_10.validateSize(1 << 30, 1024);
        assertLevelFailure(JpegXlLevel.LEVEL_5, (1L << 18) + 1, 1);
        assertLevelFailure(JpegXlLevel.LEVEL_5, 1 << 18, 1025);
        assertLevelFailure(JpegXlLevel.LEVEL_10, (1L << 30) + 1, 1);
        assertLevelFailure(JpegXlLevel.LEVEL_10, 1 << 30, 1025);
        Fields fields = new Fields();
        fields.put(0, 1);
        fields.put(0, 2);
        fields.put(0, 9);
        fields.put(0, 3);
        fields.put(3, 2);
        fields.put(1 << 18, 30);
        fields.put(1, 1);
        byte[] encoded = fields.bytes();
        assertFailure(encoded, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        Check.equal(262145, JpegXlImageHeader.read(new JpegXlBits(encoded), JpegXlLevel.LEVEL_10, DecodeLimits.DEFAULT).width,
                "level 10 accepts this dimension");
    }

    /**
     * Reads all optional fields and verifies that the next header field remains at the expected bit position.
     * <p>
     * 모든 선택 필드를 읽고 다음 헤더 필드의 비트 위치가 맞는지 확인한다.
     *
     * @throws MediaException if the valid header cannot be read / 유효한 헤더를 읽을 수 없으면 발생
     */
    public void testIntrinsicSizePreviewAndTiming() throws MediaException {
        Fields fields = imageWithExtraFields();
        fields.put(1, 1);
        fields.put(1, 1);
        fields.put(7, 5);
        fields.put(0, 3);
        fields.put(15, 5);
        fields.put(1, 1);
        fields.put(0, 1);
        fields.put(1, 2);
        fields.put(7, 8);
        fields.put(5, 3);
        fields.put(1, 1);
        fields.put(3, 2);
        fields.put(23999, 30);
        fields.put(1, 2);
        fields.put(3, 2);
        fields.put(0xfedcba98, 32);
        fields.put(1, 1);
        fields.put(13, 4);
        JpegXlBits bits = new JpegXlBits(fields.bytes());
        JpegXlImageHeader header = JpegXlImageHeader.read(bits, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        Check.isTrue(!header.allDefault && header.extraFields, "extra metadata flags");
        Check.equal(128, header.intrinsic.width, "recommended width");
        Check.equal(64, header.intrinsic.height, "recommended height");
        Check.equal(128, header.preview.width, "preview width for 16:9");
        Check.equal(72, header.preview.height, "preview height");
        Check.equal(24000, header.animation.numerator, "tick numerator");
        Check.equal(1001, header.animation.denominator, "tick denominator");
        Check.isTrue(header.animation.loops == 0xfedcba98L && header.animation.timecodes, "unsigned loops and timecodes");
        Check.equal(13, (int) bits.read(4), "next field position");
    }

    /**
     * Compares the clock from a libjxl conformance file and rejects an oversized preview.
     * <p>
     * libjxl 적합성 파일의 시계를 비교하고 과대한 미리보기 크기를 거부한다.
     *
     * @throws MediaException if the reference header cannot be read / 기준 헤더를 읽을 수 없으면 발생
     */
    public void testReferenceAnimationAndPreviewLimit() throws MediaException {
        JpegXlImageHeader header = read(bytes("ff0a383b4100d6040810608100008205"));
        Check.equal(480, header.displayWidth(), "reference animation width");
        Check.equal(360, header.displayHeight(), "reference animation height");
        Check.equal(100, header.animation.numerator, "reference animation ticks per second");
        Check.equal(1, header.animation.denominator, "reference animation denominator");
        Check.isTrue(header.animation.loops == 0 && !header.animation.timecodes, "repeat without explicit timecodes");
        Fields fields = imageWithExtraFields();
        fields.put(0, 1);
        fields.put(1, 1);
        fields.put(1, 1);
        fields.put(3, 2);
        fields.put(480, 9);
        fields.put(1, 3);
        fields.put(0, 1);
        assertFailure(fields.bytes(), DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
    }

    /**
     * Starts a compact 8-by-8 test image with extra metadata and orientation 5.
     * <p>
     * 추가 메타데이터와 방향 5를 가지는 8×8 축약 시험 이미지의 머리를 만든다.
     *
     * @return fields up to the intrinsic size flag / 내재 크기 플래그 앞까지의 필드
     */
    private static Fields imageWithExtraFields() {
        Fields fields = new Fields();
        fields.put(1, 1);
        fields.put(0, 5);
        fields.put(1, 3);
        fields.put(0, 1);
        fields.put(1, 1);
        fields.put(4, 3);
        return fields;
    }

    /**
     * Checks rejection when one of the Main profile level limits is exceeded.
     * <p>
     * Main 프로필의 레벨 한도 중 하나를 넘으면 거부하는지 확인한다.
     *
     * @param level declared level / 선언한 레벨
     * @param width image width / 이미지 너비
     * @param height image height / 이미지 높이
     */
    private static void assertLevelFailure(JpegXlLevel level, long width, long height) {
        try {
            level.validateSize(width, height);
            Check.isTrue(false, "expected level size rejection");
        } catch (MediaException ex) {
            Check.isTrue(ex.getKind() == MediaException.Kind.CORRUPT, "invalid for this level");
        }
    }

    /**
     * Checks stored and displayed dimensions parsed from an independent fixture prefix.
     * <p>
     * 독립 시험 자료에서 읽은 저장 치수와 표시 치수를 검사한다.
     *
     * @param prefix hexadecimal prefix / 16진수 앞부분
     * @param width stored width / 저장 너비
     * @param height stored height / 저장 높이
     * @param orientation stored orientation / 기록된 방향
     * @param displayWidth oriented width / 방향 적용 너비
     * @param displayHeight oriented height / 방향 적용 높이
     * @throws MediaException if the header cannot be read / 헤더를 읽을 수 없으면 발생
     */
    private static void assertHeader(String prefix, int width, int height, int orientation, int displayWidth, int displayHeight)
            throws MediaException {
        JpegXlImageHeader header = read(bytes(prefix));
        Check.equal(width, header.width, "stored width");
        Check.equal(height, header.height, "stored height");
        Check.equal(orientation, header.orientation, "stored orientation");
        Check.equal(displayWidth, header.displayWidth(), "displayed width");
        Check.equal(displayHeight, header.displayHeight(), "displayed height");
    }

    /**
     * Parses a header with the default limits.
     * <p>
     * 기본 한도로 헤더를 해석한다.
     *
     * @param data header bytes / 헤더 바이트
     * @return parsed header / 해석한 헤더
     * @throws MediaException if the header cannot be read / 헤더를 읽을 수 없으면 발생
     */
    private static JpegXlImageHeader read(byte[] data) throws MediaException {
        return JpegXlImageHeader.read(new JpegXlBits(data), JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
    }

    /**
     * Checks that the header parser returns the required failure.
     * <p>
     * 헤더 파서가 요구한 실패를 반환하는지 검사한다.
     *
     * @param data header bytes / 헤더 바이트
     * @param limits decoder limits / 디코더 한도
     * @param kind expected failure / 기대하는 실패
     */
    private static void assertFailure(byte[] data, DecodeLimits limits, MediaException.Kind kind) {
        try {
            JpegXlImageHeader.read(new JpegXlBits(data), JpegXlLevel.LEVEL_5, limits);
            Check.isTrue(false, "expected " + kind);
        } catch (MediaException ex) {
            Check.isTrue(ex.getKind() == kind, "expected " + kind + ", got " + ex.getKind());
        }
    }

    /**
     * Converts hexadecimal fixture data to bytes.
     * <p>
     * 16진수 시험 자료를 바이트로 바꾼다.
     *
     * @param hex encoded values / 인코딩한 값
     * @return bytes / 바이트 배열
     */
    private static byte[] bytes(String hex) {
        byte[] data = new byte[hex.length() / 2];
        // 두 문자씩 바이트 하나로 바꾼다.
        for (int index = 0; index < data.length; index++) {
            int offset = index * 2;
            data[index] = (byte) Integer.parseInt(hex.substring(offset, offset + 2), 16);
        }
        return data;
    }

    /** Packs fixture fields from least to most significant bit. / 시험용 필드를 하위 비트부터 채운다. */
    private static final class Fields {
        /** Completed bytes including the signature. / 서명을 포함한 완성 바이트. */
        private final ByteArrayOutputStream stream = new ByteArrayOutputStream();
        /** Partially filled byte. / 일부만 채운 바이트. */
        private int value;
        /** Count of bits in the current byte. / 현재 바이트에 기록한 비트 수. */
        private int filled;

        /** Writes the codestream signature. / 코드스트림 서명을 쓴다. */
        Fields() {
            stream.write(255);
            stream.write(10);
        }

        /**
         * Appends a field in JPEG XL bit order.
         * <p>
         * JPEG XL의 비트 순서로 필드를 추가한다.
         *
         * @param field bits to write / 쓸 비트
         * @param size number of bits / 비트 수
         */
        void put(int field, int size) {
            // 입력의 낮은 비트부터 채우고 완성한 바이트를 내보낸다.
            for (int bit = 0; bit < size; bit++) {
                value |= ((field >>> bit) & 1) << filled;
                if (++filled == 8) {
                    stream.write(value);
                    value = filled = 0;
                }
            }
        }

        /**
         * Flushes the padded final byte and returns the fixture.
         * <p>
         * 패딩한 마지막 바이트를 쓰고 시험 자료를 반환한다.
         *
         * @return encoded test header / 인코딩한 시험 헤더
         */
        byte[] bytes() {
            if (filled != 0) {
                stream.write(value);
            }
            return stream.toByteArray();
        }
    }
}
