package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoders;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Checks JPEG XR output in the image registry and the real Swing browser.
 * 이미지 등록부와 실제 Swing 브라우저에서 JPEG XR 출력을 검증한다. */
public final class JpegXrDecoderTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrDecoderTest() {
    }

    /** Compares every output sample with the quadrant values decoded by WIC. / WIC가 복호한 사분면 값과 모든 출력 화소를 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testDcOnlyPixelsMatchWindows() throws Exception {
        DecodedImage image = new JpegXrDecoder().decode(fixture(), DecodeLimits.DEFAULT);
        Check.equal(32, image.getWidth(), "width matches WIC");
        Check.equal(32, image.getHeight(), "height matches WIC");
        int[] pixels = image.getFrames().get(0).getArgb();
        int[] expected = { 56, 102, 128, 209 };
        // 각 영상 화소를 그 위치의 독립 복호 기대 값과 비교한다.
        for (int y = 0; y < 32; y++) {
            // 사분면의 열에 따라 해당 회색값을 고른다.
            for (int x = 0; x < 32; x++) {
                int gray = expected[(y >>> 4) * 2 + (x >>> 4)];
                Check.equal(0xFF000000 | gray * 0x010101, pixels[y * 32 + x], "pixel " + x + "," + y);
            }
        }
    }

    /** Compares the filtered DC-only image with WIC output at every position.
     * 필터를 적용한 DC 전용 영상의 모든 위치를 WIC 출력과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testFilteredDcImageMatchesWindows() throws Exception {
        compareFilteredImage("wic-gray-dc", 189, 32, 32);
    }

    /** Compares a filtered image with right and bottom padding cropped. / 오른쪽과 아래쪽 여백을 자른 필터 영상의 화소를 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testFilteredDcImageWithPaddingMatchesWindows() throws Exception {
        compareFilteredImage("wic-gray-padded-dc", 192, 47, 29);
    }

    /** Compares a grayscale image with DC and LP stored in distinct packets. / DC와 LP를 별도 패킷에 담은 회색 영상을 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testFrequencyLowpassMatchesWindows() throws Exception {
        compareLowpass("wic-gray-lp-freq", 310, true);
    }

    /** Compares the same grayscale image with interleaved spatial macroblocks. / 공간 매크로블록으로 교차 저장한 같은 회색 영상을 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSpatialLowpassMatchesWindows() throws Exception {
        compareLowpass("wic-gray-lp-spatial", 300, false);
    }

    /** Compares full-band grayscale frequency packets against the independent raster. / 전체 대역 회색 주파수 패킷을 독립 화소와 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testFrequencyAllBandsMatchWindows() throws Exception {
        compareAllBands("wic-gray-full-freq", 976, true);
    }

    /** Compares full-band grayscale spatial packets against the independent raster. / 전체 대역 회색 공간 패킷을 독립 화소와 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSpatialAllBandsMatchWindows() throws Exception {
        compareAllBands("wic-gray-full-spatial", 953, false);
    }

    /** Compares a lossy full-band WIC image with an active refinement packet and two filters.
     * 활성 보정 패킷과 두 단계 겹침 필터를 쓰는 손실 전체 대역 WIC 영상을 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testLossyAllBandsWithFlexbitsMatchWindows() throws Exception {
        String name = "wic-gray-noise-full";
        byte[] contents = JpegXrContainerTest.fixture(name + ".wdp", 2257);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(2, stream.image.overlapMode, "two overlap levels");
        Check.isTrue(stream.primary.scaled, "uses lossy sample scaling");
        Check.isTrue(stream.packet(JpegXrTileHeader.FLEXBITS).remainingBytes() > 4, "flexbits packet has coded data");
        compareFilteredImage(name, 2257, 48, 37);
    }

    /** Compares a grayscale stream with an omitted refinement band against WIC. / 보정 밴드를 생략한 회색 영상을 WIC와 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testNoFlexbitsMatchesWindows() throws Exception {
        String name = "wic-gray-noise-noflex";
        byte[] contents = JpegXrContainerTest.fixture(name + ".wdp", 1627);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(3, stream.primary.bands, "high-pass without a refinement band");
        compareFilteredImage(name, 1627, 48, 37);
    }

    /** Compares DC-only RGB and the separately encoded alpha values against WIC.
     * DC 전용 RGB와 별도로 부호화한 알파 값을 WIC와 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSeparateAlphaAndColorDcMatchWindows() throws Exception {
        byte[] contents = JpegXrContainerTest.fixture("wic-bgra-dc.wdp", 290);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        JpegXrCodestream alpha = new JpegXrCodestream(contents, container.alpha, DecodeLimits.DEFAULT);
        Check.equal(3, stream.primary.color, "full-resolution luma and chroma");
        Check.equal(1, stream.primary.bands, "DC only color image");
        Check.equal(1, alpha.primary.bands, "separate DC only alpha");
        compareColorPixels(contents, "wic-bgra-dc.raw", 34, 31);
    }

    /** Compares YUV444 low-pass color and separate alpha with the WIC frequency packet results.
     * YUV444 저역 색과 별도 알파를 WIC의 주파수 패킷 복호 결과와 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testFrequencyColorLowpassMatchesWindows() throws Exception {
        compareColorBands("wic-bgra-lp-freq.wdp", 825, "wic-bgra-lp.raw", 2, true);
    }

    /** Compares YUV444 low-pass color and separate alpha with the WIC spatial packet results.
     * YUV444 저역 색과 별도 알파를 WIC의 공간 패킷 복호 결과와 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSpatialColorLowpassMatchesWindows() throws Exception {
        compareColorBands("wic-bgra-lp-spatial.wdp", 805, "wic-bgra-lp.raw", 2, false);
    }

    /** Compares all YUV444 and separate alpha bands with WIC frequency-ordered output.
     * YUV444와 별도 알파의 모든 대역을 WIC의 주파수 순서 복호 출력과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testFrequencyColorAllBandsMatchWindows() throws Exception {
        compareColorBands("wic-bgra-full-freq.wdp", 3980, "wic-bgra-full.raw", 4, true);
    }

    /** Compares all YUV444 and separate alpha bands with WIC spatially ordered output.
     * YUV444와 별도 알파의 모든 대역을 WIC의 공간 순서 복호 출력과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSpatialColorAllBandsMatchWindows() throws Exception {
        compareColorBands("wic-bgra-full-spatial.wdp", 3939, "wic-bgra-full.raw", 4, false);
    }

    /** Compares lossy YUV444 with full-color high-pass data and two overlap filters.
     * 전체 색 고역과 두 단계 겹침 필터를 쓰는 손실 YUV444 영상을 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testLossyColorAllBandsMatchWindows() throws Exception {
        byte[] contents = JpegXrContainerTest.fixture("wic-bgr-lossy-full.wdp", 5351);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(3, stream.primary.color, "full-resolution luma and chroma");
        Check.equal(4, stream.primary.bands, "all four color bands");
        Check.equal(2, stream.image.overlapMode, "two overlap levels in the color planes");
        Check.isTrue(stream.primary.scaled, "scaled color samples");
        compareColorPixels(contents, "wic-bgr-lossy-full.raw", 49, 37);
    }

    /** Compares the DC-only subsampled reconstruction with WIC on uniform and varying color input.
     * 균일한 색과 변하는 색의 입력에서 서브샘플링 DC 전용 복원을 WIC와 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSubsampledColorDcComparedWithWindows() throws Exception {
        compareSubsampled("wic-yuv420-dc", 226, 1, 1, 5);
        compareSubsampled("wic-yuv422-dc", 226, 2, 1, 3);
        checkUniformSubsampling("wic-yuv420-uniform-dc.wdp", 1);
        checkUniformSubsampling("wic-yuv422-uniform-dc.wdp", 2);
    }

    /** Compares the packed 4:2:0 and 4:2:2 low-pass color coefficients after upsampling.
     * 4:2:0·4:2:2에서 묶어서 부호화한 저역 색차 계수의 확대 결과를 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSubsampledColorLowpassComparedWithWindows() throws Exception {
        compareSubsampled("wic-yuv420-lp", 414, 1, 2, 14);
        compareSubsampled("wic-yuv422-lp", 483, 2, 2, 8);
    }

    /** Compares the complete co-sited chroma reconstruction with the JPEG XR reference decoder.
     * 전체 대역의 동일 위치 색차 복원 값을 JPEG XR 참조 복호기와 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSubsampledAllBandsMatchReference() throws Exception {
        compareCosited("420", 1238, 1);
        compareCosited("422", 1482, 2);
    }

    /** Compares two-level chroma overlap across soft tiles and within hard tiles.
     * 소프트 타일 경계를 가로지르는 경우와 하드 타일 내부에서 두 단계 색차 겹침을 각각 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSubsampledTiledModeTwoMatchesReference() throws Exception {
        compareSubsampledModeTwo("yuv420-mode2-hard", 4086, true);
        compareSubsampledModeTwo("yuv422-mode2-soft", 5539, false);
    }

    /** Rejects both an encoded and a derived one-macroblock hard tile width.
     * 부호화하거나 계산한 폭이 한 매크로블록인 하드 타일을 거부하는지 확인한다.
     * @throws Exception on reading or unexpected decoding failure / 읽기 또는 예상하지 않은 복호 실패 시 발생 */
    public void testNarrowHardChromaModeTwoIsCorrupt() throws Exception {
        checkNarrowHardTile(JpegXrContainerTest.fixture("wic-yuv420-mode2-narrow.wdp", 1426));
        byte[] contents = JpegXrContainerTest.fixture("wic-yuv422-mode2-soft.wdp", 5539);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        int start = container.image.offset;
        contents[start + 8] |= 8; // 이미지 헤더를 하드 타일로 전환한다.
        int tileWidth = start + ((contents[start + 10] & 128) != 0 ? 19 : 23);
        contents[tileWidth] = (byte) (((contents[start + 10] & 128) != 0) ? 3 : 0);
        if ((contents[start + 10] & 128) == 0) {
            contents[tileWidth + 1] = 3;
        }
        // 영상 폭 네 매크로블록에서 첫 타일의 폭 셋을 빼면 마지막 폭이 하나다.
        checkNarrowHardTile(contents);
    }

    /** Verifies the T.832 minimum width failure from the public decoder. / 공개 디코더에서 T.832 최소 폭 오류를 검증한다. */
    private static void checkNarrowHardTile(byte[] contents) throws Exception {
        try {
            new JpegXrDecoder().decode(contents, DecodeLimits.DEFAULT);
            Check.fail("a subsampled hard tile must be at least two macroblocks wide in overlap mode 2");
        } catch (MediaException unavailable) {
            Check.equal(MediaException.Kind.CORRUPT, unavailable.getKind(), "nonconforming hard tile status");
            Check.isTrue(unavailable.getMessage().contains("hard tile width"), "the width rule detected the invalid tile");
        }
    }

    /** Checks tile policy before comparing each pixel with the JPEG XR reference output. / 타일 정책을 검증한 뒤 각 화소를 JPEG XR 기준 출력과 비교한다.
     * @param name fixture name without origin and extension / 출처와 확장자를 제외한 시험 자료 이름
     * @param length encoded file length / 부호화 파일 길이
     * @param hard whether overlap is confined to each tile / 겹침을 개별 타일로 제한하는지 여부
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareSubsampledModeTwo(String name, int length, boolean hard) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture("wic-" + name + ".wdp", length);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(hard ? 1 : 2, stream.primary.color, "subsampled color ratio of the fixture");
        Check.equal(2, stream.image.overlapMode, "first and second overlap filters");
        Check.equal(3, stream.image.tileColumns.length, "two tile columns");
        Check.equal(3, stream.image.tileRows.length, "two tile rows");
        Check.isTrue(hard == stream.image.hardTiles, "expected tile filtering rule");
        compareColorPixels(contents, "jxrlib-" + name + ".raw", 63, 61);
    }

    /** Verifies the chroma format and compares every pixel with the co-sited reference output.
     * 색차 형식을 확인하고 모든 화소를 동일 위치 기준 출력과 비교한다.
     * @param sampling chroma ratio suffix of the fixtures / 시험 자료 이름의 색차 비율 접미사
     * @param length encoded file length / 부호화 파일 길이
     * @param color expected internal color layout / 기대 내부 색 배치
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareCosited(String sampling, int length, int color) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture("wic-yuv" + sampling + "-full-cosited.wdp", length);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(color, stream.primary.color, "expected chroma subsampling");
        Check.equal(4, stream.primary.bands, "full-band subsampled color");
        Check.equal(0, stream.primary.chromaX, "co-sited horizontal chroma");
        Check.equal(0, stream.primary.chromaY, "co-sited vertical chroma");
        compareColorPixels(contents, "jxrlib-yuv" + sampling + "-full-cosited.raw", 49, 37);
    }

    /** Checks the expected chroma geometry before comparing independent color pixels. / 독립 색 화소를 비교하기 전에 색차 배치를 확인한다.
     * @param name test fixture name without extension / 확장자가 없는 시험 자료 이름
     * @param length encoded file length / 부호화 파일 길이
     * @param color coded chroma geometry identifier / 부호화 색차 배치 번호
     * @param bands expected frequency band count / 기대 주파수 대역 개수
     * @param maxDifference observed channel bound with the specified two-tap filter / 규격의 두 탭 필터로 관측한 채널 차이의 상한
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareSubsampled(String name, int length, int color, int bands, int maxDifference) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture(name + ".wdp", length);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(color, stream.primary.color, "expected subsampling ratio");
        Check.equal(bands, stream.primary.bands, "subsampled color band count");
        Check.equal(1, stream.image.overlapMode, "one overlap level");
        DecodedImage image = new JpegXrDecoder().decode(contents, DecodeLimits.DEFAULT);
        Check.equal(49, image.getWidth(), "subsampled image width");
        Check.equal(37, image.getHeight(), "subsampled image height");
        byte[] reference = JpegXrContainerTest.fixture(name + ".raw", 49 * 37 * 4);
        int[] pixels = image.getFrames().get(0).getArgb();
        // T.832의 두 탭 색차 보간과 WIC 사이에서 각 채널의 차이가 관측 범위에 있는지 확인한다.
        for (int i = 0; i < pixels.length; i++) {
            for (int channel = 0; channel < 4; channel++) {
                int actual = (pixels[i] >>> (channel * 8)) & 255;
                int expected = reference[i * 4 + channel] & 255;
                int bound = channel == 3 ? 0 : maxDifference;
                Check.isTrue(Math.abs(actual - expected) <= bound, "subsampled pixel " + i + " channel " + channel);
            }
        }
    }

    /** Verifies exact color and padding where no chroma interpolation difference is expected.
     * 색차 보간의 차이가 예상되지 않는 균일 색의 화소와 여백을 검증한다.
     * @param name fixture file name / 시험 자료 파일 이름
     * @param color expected chroma geometry / 기대 색차 배치
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void checkUniformSubsampling(String name, int color) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture(name, 198);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(color, stream.primary.color, "uniform chroma layout");
        DecodedImage image = new JpegXrDecoder().decode(contents, DecodeLimits.DEFAULT);
        Check.equal(18, image.getWidth(), "uniform image width");
        Check.equal(17, image.getHeight(), "uniform image height");
        // WIC의 18×17 출력에서 표시 영역 전체가 하나의 색으로 복원된다.
        for (int pixel : image.getFrames().get(0).getArgb()) {
            Check.equal(0xFFB37762, pixel, "exact RGB reconstruction of uniform chroma");
        }
    }

    /** Compares straight interleaved alpha in both packet layouts. / 두 패킷 배치의 교차 알파 화소를 각각 확인한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testInterleavedAlphaMatchesWindows() throws Exception {
        compareInterleaved("wic-inline-bgra-freq.wdp", 2461, "wic-inline-bgra.raw", true, false);
        compareInterleaved("wic-inline-bgra-spatial.wdp", 2438, "wic-inline-bgra.raw", false, false);
    }

    /** Checks that premultiplied JPEG XR alpha is converted to the browser's straight ARGB.
     * 알파를 미리 곱한 JPEG XR이 브라우저의 미리 곱하지 않은 ARGB로 변환되는지 확인한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testInterleavedPremultipliedAlphaMatchesWindows() throws Exception {
        compareInterleaved("wic-inline-pbgra-freq.wdp", 1855, "wic-inline-pbgra.raw", true, true);
        compareInterleaved("wic-inline-pbgra-spatial.wdp", 1832, "wic-inline-pbgra.raw", false, true);
    }

    /** Checks monochrome and unsigned sixteen-bit grayscale, color and alpha samples.
     * 1비트 흑백과 부호 없는 16비트 회색·색·알파 표본을 검증한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testMonochromeAndUnsignedSixteenBitFormats() throws Exception {
        compareDepth("blackwhite", 308, 0);
        compareDepth("gray16", 778, 2);
        compareDepth("rgb48", 2283, 2);
        compareDepth("rgba64", 2856, 2);
        compareDepth("prgba64", 1607, 2);
    }

    /** Checks the display mapping of packed RGB555, RGB565 and RGB101010.
     * 포장 RGB555·RGB565·RGB101010의 표시 변환을 검증한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testPackedUnsignedColorFormats() throws Exception {
        compareDepth("bgr555", 1397, 8);
        compareDepth("bgr565", 1580, 10);
        compareDepth("bgr101010", 2222, 9);
    }

    /** Checks signed fixed-point and half-precision files against the reference decoder's TIFF samples.
     * 부호 있는 고정 및 절반 정밀도 부동소수점 파일을 참조 복호기의 TIFF 표본과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testSignedFixedPointAndHalfDisplayFormats() throws Exception {
        compareLinear("jpegxr-depth-fixed16", 778, 19, 17, 3);
        compareLinear("jpegxr-depth-fixed32", 778, 19, 17, 6);
        compareLinear("jpegxr-depth-half", 777, 19, 17, 4);
    }

    /** Checks gray, RGB and both forms of alpha with WIC floating-point samples.
     * 회색, RGB 및 두 알파 형식을 WIC 부동소수점 표본과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testFloatingPointDisplayFormats() throws Exception {
        compareLinear("wic-linear-gray32float", 1094, 21, 19, 7);
        compareLinear("wic-linear-rgb128float", 3863, 21, 19, 7);
        compareLinear("wic-linear-rgba128float", 4777, 21, 19, 7);
        compareLinear("wic-linear-prgba128float", 5030, 21, 19, 7);
    }

    /** Compares RGBE shared-exponent output with a Radiance image from the reference decoder.
     * RGBE 공유 지수 출력을 참조 복호기의 Radiance 영상과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testRgbeSharedExponentDisplay() throws Exception {
        compareLinear("jpegxr-rgbe", 4869, 23, 21, 1);
    }

    /** Checks both CMYK mappings by comparing all four ink channels before display conversion.
     * 표시 변환 전에 네 잉크 채널을 비교하여 두 CMYK 배치를 검증한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testCmykInkSamples() throws Exception {
        compareCmyk("wic-cmyk32", false, 1);
        compareCmyk("jpegxr-cmyk-direct32", true, 1);
        compareCmyk("jpegxr-cmyk64", false, 2);
        compareCmyk("jpegxr-cmyk-direct64", true, 2);
    }

    /** Compares the standard print transform with Little CMS's independent CMYK display conversion.
     * 표준 인쇄 변환을 Little CMS의 독립 CMYK 표시 변환과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testCmykDefaultProfileDisplay() throws Exception {
        compareLinear("wic-cmyk32", 2509, 23, 21, 1, "wic-cmyk32-display.raw", 5);
        compareLinear("jpegxr-cmyk-direct32", 2509, 23, 21, 1, "jpegxr-cmyk-direct32-display.raw", 5);
    }

    /** Checks an embedded CMYK transform and the separately coded opacity of the ink image.
     * 내장 CMYK 변환과 별도로 부호화한 잉크 영상의 알파를 확인한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testCmykEmbeddedProfileWithAlpha() throws Exception {
        byte[] contents = JpegXrContainerTest.fixture("jpegxr-cmyk-profile-alpha.wdp", 3450);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        Check.equal(320, container.icc.length, "embedded CMYK perceptual profile size");
        Check.isTrue(container.alpha != null, "opacity is coded in its own stream");
        compareColorPixels(contents, "jpegxr-cmyk-profile-alpha.raw", 23, 21);
        // 프로파일을 손상시키면 알파는 유지되고 잉크에는 기본 SWOP 변환이 쓰인다.
        contents[container.icc.offset + 36] = 0;
        DecodedImage image = new JpegXrDecoder().decode(contents, DecodeLimits.DEFAULT);
        int[] pixels = image.getFrames().get(0).getArgb();
        Check.equal(0x00FFFFFF, pixels[0], "unprinted SWOP paper with zero alpha");
    }

    /** Checks the legacy eight-bit and ICC v4 multi-stage lookups with independent expected display values.
     * 이전 8비트 조회 표와 ICC v4 다단계 조회 표를 독립 표시 기준값과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testCmykEmbeddedLut8AndMultiStageProfiles() throws Exception {
        compareLinear("jpegxr-cmyk-profile-mft1", 5162, 23, 21, 1);
        compareLinear("jpegxr-cmyk-profile-mab", 3646, 23, 21, 1);
    }

    /** Compares three-channel RGB and four-or-more ink channels with independently decoded samples.
     * 3채널 RGB와 네 잉크 채널 이상을 독립 복호 표본과 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testMulticomponentDisplayAndSpotSamples() throws Exception {
        compareLinear("wic-ncomponent-20", 1818, 23, 21, 1, "wic-ncomponent-20-display.raw", 0);
        compareLinear("wic-ncomponent-30", 3792, 23, 21, 1, "wic-ncomponent-30-display.raw", 1);
        compareLinear("wic-ncomponent-2b", 8544, 23, 21, 2, "wic-ncomponent-2b-display.raw", 1);
        compareNativeComponents("wic-ncomponent-20", 1818, 3, 1);
        compareNativeComponents("wic-ncomponent-30", 3792, 6, 1);
        compareNativeComponents("wic-ncomponent-2b", 8544, 8, 2);
    }

    /** Checks raw YCC formats, full and limited ranges, matrix selection and a separate opacity image.
     * 원래 YCC 형식, 전체·제한 신호 범위, 행렬 선택 및 별도 알파 영상을 확인한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testRawYccColorMetadataAndOpacity() throws Exception {
        compareLinear("jpegxr-ycc420-ycgco", 162, 18, 17, 1, "jpegxr-ycc420-ycgco.raw", 1);
        compareLinear("jpegxr-ycc422-bt709", 162, 18, 17, 1, "jpegxr-ycc422-bt709.raw", 2);
        compareLinear("jpegxr-ycc444-bt601-alpha", 3956, 35, 33, 1, "jpegxr-ycc444-bt601-alpha.raw", 0);
        compareLinear("jpegxr-ycc444-bt601-10", 2198, 19, 17, 9, "jpegxr-ycc444-bt601-10.raw", 0);
        compareLinear("jpegxr-ycc444-bt601-16", 2259, 19, 17, 2, "jpegxr-ycc444-bt601-16.raw", 0);
        compareLinear("jpegxr-ycc444-bt709-fixed16", 2259, 19, 17, 3, "jpegxr-ycc444-bt709-fixed16.raw", 0);
    }

    /** Compares the independent BT.2020 constant-luminance and ICtCp display calculations.
     * 독립적으로 구한 BT.2020 상수 휘도 및 ICtCp 표시값을 비교한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testLinearLightYccMatrices() throws Exception {
        compareLinear("jpegxr-ycc444-bt2020cl", 2259, 19, 17, 2);
        compareLinear("jpegxr-ycc444-ictcp-pq", 2259, 19, 17, 2);
        compareLinear("jpegxr-ycc444-ictcp-hlg", 2259, 19, 17, 2);
    }

    /** Checks gray and RGB matrix/TRC profiles in files with original and YCC-coded colors.
     * 원래 색과 YCC 색 파일의 회색·RGB 행렬/TRC 프로파일을 대조한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testEmbeddedRgbAndGrayProfiles() throws Exception {
        compareLinear("jpegxr-icc-gray16", 910, 19, 17, 2);
        compareLinear("jpegxr-icc-rgba64", 3132, 19, 17, 2);
        compareLinear("jpegxr-icc-ycc444-alpha", 4268, 35, 33, 1);
    }

    /** Confirms that lookup profiles use all original device channels and preserve opacity.
     * 조회 프로파일이 장치의 모든 원래 채널을 사용하고 알파를 보존하는지 확인한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testEmbeddedRgbAndSpotInkLookups() throws Exception {
        compareLinear("jpegxr-icc-rgb-lookup", 3100, 19, 17, 2);
        compareLinear("jpegxr-icc-5-spot", 4252, 23, 21, 1);
        compareLinear("jpegxr-icc-8-spot", 10384, 23, 21, 2);
        byte[] contents = JpegXrContainerTest.fixture("jpegxr-icc-8-spot.wdp", 10384);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        // 색 프로파일의 채널 수가 원래 영상과 다르면 SWOP 기본 해석을 사용한다.
        contents[container.icc.offset + 16] = '5';
        byte[] plain = JpegXrContainerTest.fixture("wic-ncomponent-2b.wdp", 8544);
        JpegXrDecoder decoder = new JpegXrDecoder();
        int[] fallback = decoder.decode(contents, DecodeLimits.DEFAULT).getFrames().get(0).getArgb();
        int[] expected = decoder.decode(plain, DecodeLimits.DEFAULT).getFrames().get(0).getArgb();
        Check.isTrue(java.util.Arrays.equals(expected, fallback), "the fallback uses the first four SWOP inks");
    }

    /** Compares the original component values including unreproduced spot inks and opacity.
     * 화면에서 생략한 별색과 알파를 포함한 원래 성분 값을 대조한다.
     * @param name fixture basename / 시험 자료 이름
     * @param size file size / 부호화 파일 크기
     * @param channels decoded color channel count including opacity / 알파를 포함한 복호 채널 개수
     * @param bytes bytes per sample / 표본 하나의 바이트 수
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareNativeComponents(String name, int size, int channels, int bytes) throws Exception {
        byte[] encoded = JpegXrContainerTest.fixture(name + ".wdp", size);
        JpegXrContainer container = JpegXrContainer.parse(encoded, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(encoded, container.image, DecodeLimits.DEFAULT);
        int[][] planes = JpegXrDecoder.reconstruct(stream);
        JpegXrSampleFormat color = new JpegXrSampleFormat(bytes, stream.primary);
        JpegXrSampleFormat alpha = stream.alpha == null ? null : new JpegXrSampleFormat(bytes, stream.alpha);
        byte[] contents = JpegXrContainerTest.fixture(name + ".raw", 23 * 21 * channels * bytes);
        Check.equal(channels, planes.length, "all spot and alpha channels were reconstructed");
        // 화면에 사용하지 않는 별색 채널도 WIC의 원래 표본과 일치해야 한다.
        for (int y = 0; y < 21; y++) {
            // 행 안의 좌표를 부호화할 때 생긴 여백을 건너뛴다.
            for (int x = 0; x < 23; x++) {
                int offset = (y * 23 + x) * channels * bytes;
                // ICC 기본 해석에 사용하지 않은 성분을 포함해 전체 채널을 대조한다.
                for (int c = 0; c < channels; c++) {
                    JpegXrSampleFormat reader = c < stream.primary.components ? color : alpha;
                    int rawSample = planes[c][y * 32 + x];
                    int address = offset + c * bytes;
                    int expected = contents[address] & 255;
                    int actual = reader.display(rawSample, false);
                    if (bytes == 2) {
                        expected |= (contents[address + 1] & 255) << 8;
                        actual = reader.unsigned16(rawSample);
                    }
                    Check.equal(expected, actual, "channel " + c + " at " + x + "," + y);
                }
            }
        }
    }

    /** Compares the ink values of one CMYK test image. / CMYK 시험 영상 하나의 잉크 값을 비교한다.
     * @param name encoded and reference fixture basename / 부호화 및 기준 자료 이름
     * @param direct whether the stream uses CMYKDIRECT / 스트림이 CMYKDIRECT를 사용하는지 여부
     * @param bytes bytes per native sample / 원래 표본당 바이트 개수
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareCmyk(String name, boolean direct, int bytes) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture(name + ".wdp", 2508 + bytes);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(4, stream.primary.color, "CMYK internal YUVK representation");
        Check.equal(4, stream.primary.bands, "full CMYK transform bands");
        Check.equal(direct ? 5 : 4, stream.image.outputColor, "CMYK color conversion");
        int[][] planes = JpegXrDecoder.reconstruct(stream);
        JpegXrImageHeader image = stream.image;
        int stride = image.width + image.leftMargin + image.rightMargin;
        JpegXrSampleFormat format = new JpegXrSampleFormat(image.outputDepth, stream.primary);
        byte[] reference = JpegXrContainerTest.fixture(name + ".raw", image.width * image.height * 4 * bytes);
        // 여백을 건너뛰고 기준 파일의 색판 순서로 얻은 네 표본을 각각 비교한다.
        for (int y = 0; y < image.height; y++) {
            int start = stride * (image.topMargin + y) + image.leftMargin;
            // 손실 없는 원래 위치의 CMYK 표본은 기준값과 일치해야 한다.
            for (int x = 0; x < image.width; x++) {
                int p = start + x;
                long ink = format.cmyk(planes[0][p], planes[1][p], planes[2][p], planes[3][p], direct);
                int expected = (y * image.width + x) * 4 * bytes;
                // 포장된 각 16비트 채널을 같은 범위로 환산한 기준값과 대조한다.
                for (int c = 0; c < 4; c++) {
                    int offset = expected + c * bytes;
                    int correct = reference[offset] & 255;
                    correct = bytes == 2 ? correct | ((reference[offset + 1] & 255) << 8) : correct * 257;
                    Check.equal(correct, (int) (ink >>> (48 - c * 16)) & 65535,
                            name + " ink at " + x + "," + y + "," + c);
                }
            }
        }
    }

    /** Compares the clipped linear display with independently calculated sRGB output.
     * 선형 표본을 범위 제한한 표시 결과를 독립적으로 계산한 sRGB 출력과 비교한다.
     * @param fixture encoded and raw fixture basename / 부호화 및 기준 시험 자료 이름
     * @param length encoded length / 부호화 파일 길이
     * @param width expected image width / 기대 영상 폭
     * @param height expected image height / 기대 영상 높이
     * @param depth expected codestream depth identifier / 기대 스트림 비트 깊이 번호
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareLinear(String fixture, int length, int width, int height, int depth) throws Exception {
        compareLinear(fixture, length, width, height, depth, fixture + ".raw", 1);
    }

    /** Checks a display against an independent BGRA reference and its rounding tolerance.
     * 독립 BGRA 기준 및 반올림 허용 범위와 표시 결과를 비교한다.
     * @param fixture codestream fixture basename / 부호화 자료 이름
     * @param length encoded length / 부호화 파일 길이
     * @param width expected image width / 기대 영상 폭
     * @param height expected image height / 기대 영상 높이
     * @param depth expected output depth number / 기대 출력 깊이 번호
     * @param raw name of the BGRA reference / 기준 BGRA 자료 이름
     * @param tolerance maximum allowed color channel difference / 색 채널의 최대 허용 차이
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareLinear(String fixture, int length, int width, int height, int depth, String raw, int tolerance) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture(fixture + ".wdp", length);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(depth, stream.image.outputDepth, "expected sample depth for " + fixture);
        DecodedImage image = new JpegXrDecoder().decode(contents, DecodeLimits.DEFAULT);
        Check.equal(width, image.getWidth(), fixture + " width");
        Check.equal(height, image.getHeight(), fixture + " height");
        int[] pixels = image.getFrames().get(0).getArgb();
        byte[] expected = JpegXrContainerTest.fixture(raw, width * height * 4);
        // 8비트 알파는 정확히 같아야 하고 색 채널은 기준 계산의 허용 편차를 적용한다.
        for (int i = 0; i < pixels.length; i++) {
            Check.equal(expected[i * 4 + 3] & 255, pixels[i] >>> 24, fixture + " opacity at " + i);
            // BGRA 기준 자료의 세 색 채널을 순서대로 비교한다.
            for (int c = 0; c < 3; c++) {
                int actual = (pixels[i] >>> (c * 8)) & 255;
                int reference = expected[i * 4 + c] & 255;
                Check.isTrue(Math.abs(reference - actual) <= tolerance,
                        fixture + " pixel " + i + " channel " + c + ": expected " + reference + ", got " + actual);
            }
        }
    }

    /** Checks a fixture's depth and compares the display pixels derived from native WIC samples.
     * 시험 자료의 깊이를 확인하고 WIC의 원래 깊이 표본에서 변환한 표시 화소와 비교한다.
     * @param name fixture format name / 시험 자료 형식 이름
     * @param length encoded file size / 부호화 파일 크기
     * @param depth output depth identifier / 출력 비트 깊이 번호
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareDepth(String name, int length, int depth) throws Exception {
        String fixture = "wic-depth-" + name;
        byte[] contents = JpegXrContainerTest.fixture(fixture + ".wdp", length);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(depth, stream.image.outputDepth, "expected sample depth for " + name);
        compareColorPixels(contents, fixture + ".raw", 19, 17);
    }

    /** Verifies the coded alpha mode and compares both color and alpha with WIC. / 부호화 알파 모드를 검증하고 색과 알파를 WIC와 비교한다.
     * @param name fixture file name / 시험 자료 파일 이름
     * @param length encoded file length / 부호화 파일 길이
     * @param raw BGRA oracle / BGRA 기준 자료
     * @param frequency expected packet ordering mode / 기대 패킷 정렬 모드
     * @param premultiplied expected alpha multiplication flag / 기대 사전 곱셈 알파 플래그
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareInterleaved(String name, int length, String raw, boolean frequency, boolean premultiplied) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture(name, length);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.isNull(container.alpha, "alpha is inside the main codestream");
        Check.equal(4, stream.alpha.bands, "interleaved alpha band count");
        Check.isTrue(stream.image.frequencyMode == frequency, "expected packet ordering with interleaved alpha");
        Check.isTrue(stream.image.premultipliedAlpha == premultiplied, "expected alpha multiplication flag");
        compareColorPixels(contents, raw, 25, 32);
    }

    /** Checks the ordering and bands of a color fixture and compares the independent pixels. / 색 시험 자료의 순서와 대역을 확인하고 독립 화소를 비교한다.
     * @param file fixture file name / 시험 자료 파일 이름
     * @param length encoded file length / 부호화 파일 길이
     * @param raw WIC BGRA output fixture / WIC BGRA 출력 시험 자료
     * @param bands expected number of frequency bands / 기대 주파수 대역 개수
     * @param frequency expected packet ordering mode / 기대 패킷 정렬 모드
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareColorBands(String file, int length, String raw, int bands, boolean frequency) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture(file, length);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        JpegXrCodestream alpha = new JpegXrCodestream(contents, container.alpha, DecodeLimits.DEFAULT);
        Check.equal(3, stream.primary.color, "full-resolution luma and chroma");
        Check.equal(bands, stream.primary.bands, "color band count");
        Check.equal(bands, alpha.primary.bands, "separate alpha band count");
        Check.isTrue(frequency == stream.image.frequencyMode && frequency == alpha.image.frequencyMode, "expected packet ordering");
        compareColorPixels(contents, raw, 35, 33);
    }

    /** Compares independent BGRA samples with the decoder's ARGB pixels. / 독립 BGRA 표본과 복호기의 ARGB 화소를 비교한다.
     * @param contents encoded file / 부호화 파일
     * @param raw BGRA reference fixture file name / BGRA 기준 시험 자료 파일 이름
     * @param width expected visible width / 기대 표시 폭
     * @param height expected visible height / 기대 표시 높이
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareColorPixels(byte[] contents, String raw, int width, int height) throws Exception {
        DecodedImage image = new JpegXrDecoder().decode(contents, DecodeLimits.DEFAULT);
        Check.equal(width, image.getWidth(), "color width matches the reference");
        Check.equal(height, image.getHeight(), "color height matches the reference");
        byte[] expected = JpegXrContainerTest.fixture(raw, width * height * 4);
        int[] pixels = image.getFrames().get(0).getArgb();
        // 참조 BGRA 순서와 Java의 ARGB 정수 표현을 맞춰 비교한다.
        for (int i = 0; i < pixels.length; i++) {
            int p = i * 4;
            int reference = (expected[p + 3] & 255) << 24 | (expected[p + 2] & 255) << 16
                    | (expected[p + 1] & 255) << 8 | (expected[p] & 255);
            Check.equal(reference, pixels[i], "color and alpha pixel " + i);
        }
    }

    /** Verifies all-band input and compares its decoded pixels with WIC. / 전체 대역 입력을 확인하고 복호한 화소를 WIC와 비교한다.
     * @param name fixture name without extension / 확장자 없는 검증 자료 이름
     * @param length encoded file length / 부호화 파일 길이
     * @param frequency expected packet ordering mode / 기대 패킷 배열 모드
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareAllBands(String name, int length, boolean frequency) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture(name + ".wdp", length);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(4, stream.primary.bands, "all frequency bands");
        Check.isTrue(frequency == stream.image.frequencyMode, "expected ordering for all bands");
        DecodedImage image = new JpegXrDecoder().decode(contents, DecodeLimits.DEFAULT);
        comparePixels(image, JpegXrContainerTest.fixture("wic-gray-full.raw", 1190), 35, 34);
    }

    /** Checks the coded band and packet mode before comparing independent pixels. / 독립 화소를 비교하기 전에 밴드와 패킷 모드를 확인한다.
     * @param name fixture name without extension / 확장자 없는 검증 자료 이름
     * @param length encoded file length / 부호화 파일 길이
     * @param frequency whether separate frequency packets are expected / 주파수별 별도 패킷을 기대하는지 여부
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareLowpass(String name, int length, boolean frequency) throws Exception {
        byte[] contents = JpegXrContainerTest.fixture(name + ".wdp", length);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        Check.equal(2, stream.primary.bands, "DC and low-pass bands");
        Check.isTrue(frequency == stream.image.frequencyMode, "packet ordering matches fixture");
        DecodedImage image = new JpegXrDecoder().decode(contents, DecodeLimits.DEFAULT);
        comparePixels(image, JpegXrContainerTest.fixture("wic-gray-lp.raw", 1260), 36, 35);
    }

    /** Checks the overlap at two tile boundaries and where they meet. / 타일 경계 두 개와 경계가 교차하는 위치의 겹침을 검증한다.
     * @throws Exception on reading or filtering failure / 읽기 또는 필터 실패 시 발생 */
    public void testHardTilesPreventCrossBoundaryFiltering() throws Exception {
        byte[] content = fixture();
        JpegXrContainer container = JpegXrContainer.parse(content, DecodeLimits.DEFAULT);
        JpegXrImageHeader geometry = new JpegXrCodestream(content, container.image, DecodeLimits.DEFAULT).image;
        geometry.tileColumns = new int[] { 0, 1, 2 };
        geometry.tileRows = new int[] { 0, 1, 2 };
        int[] soft = new int[32 * 32];
        // 오른쪽 아래 타일만 채우고 다른 세 타일의 경계로 값이 전파되는지 확인한다.
        for (int y = 16; y < 32; y++) {
            Arrays.fill(soft, y * 32 + 16, y * 32 + 32, 64);
        }
        int[] hard = soft.clone();
        geometry.hardTiles = false;
        JpegXrOverlap.apply(soft, geometry, 16, 16);
        geometry.hardTiles = true;
        JpegXrOverlap.apply(hard, geometry, 16, 16);
        int[] across = {15 * 32 + 15, 15 * 32 + 20, 20 * 32 + 15};
        // 두 경계와 교차 지점에서 하드 타일의 독립성이 유지되어야 한다.
        for (int index : across) {
            Check.equal(0, hard[index], "hard tile samples remain zero");
            Check.isTrue(soft[index] != 0, "soft filter reaches a neighbouring tile");
        }
    }

    /** Compares an independently filtered image with its expected visible pixels. / 독립 필터 영상과 기대 표시 화소를 비교한다.
     * @param name fixture name without extension / 확장자 없는 검증 자료 이름
     * @param length encoded file length / 부호화 파일 길이
     * @param width expected visible width / 기대 표시 폭
     * @param height expected visible height / 기대 표시 높이
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    private static void compareFilteredImage(String name, int length, int width, int height) throws Exception {
        DecodedImage image = new JpegXrDecoder().decode(JpegXrContainerTest.fixture(name + ".wdp", length), DecodeLimits.DEFAULT);
        byte[] expected = JpegXrContainerTest.fixture(name + ".raw", width * height);
        comparePixels(image, expected, width, height);
    }

    /** Compares the dimensions and every visible pixel against a WIC result. / 치수와 모든 표시 화소를 WIC 결과와 비교한다.
     * @param image decoded image / 복호한 영상
     * @param expected WIC Gray8 pixels / WIC의 Gray8 화소
     * @param width expected image width / 기대 영상 너비
     * @param height expected image height / 기대 영상 높이 */
    private static void comparePixels(DecodedImage image, byte[] expected, int width, int height) {
        Check.equal(width, image.getWidth(), "width matches WIC");
        Check.equal(height, image.getHeight(), "height matches WIC");
        int[] pixels = image.getFrames().get(0).getArgb();
        // 가장자리와 내부 매크로블록 경계를 포함한 모든 표시 화소를 비교한다.
        for (int i = 0; i < pixels.length; i++) {
            Check.equal(0xFF000000 | (expected[i] & 255) * 0x010101, pixels[i], "pixel " + i);
        }
    }

    /** Verifies the extra filter between the two transforms against the Windows output.
     * 두 역변환 사이에 추가한 필터를 Windows 출력과 대조한다.
     * @throws Exception on reading or decoding failure / 읽기 또는 복호 실패 시 발생 */
    public void testTwoLevelDcFilteringMatchesWindows() throws Exception {
        byte[] content = JpegXrContainerTest.fixture("wic-gray-padded-dc-mode2.wdp", 192);
        JpegXrContainer container = JpegXrContainer.parse(content, DecodeLimits.DEFAULT);
        JpegXrImageHeader header = new JpegXrCodestream(content, container.image, DecodeLimits.DEFAULT).image;
        Check.equal(2, header.overlapMode, "both transform levels use overlap filtering");
        compareFilteredImage("wic-gray-padded-dc-mode2", 192, 47, 29);
    }

    /** Loads one JPEG XR image through HTML, CSS, Canvas 2D and createImageBitmap. / HTML, CSS, Canvas 2D 및 createImageBitmap에서 JPEG XR 영상 하나를 읽는다.
     * @throws Exception on loading or verification failure / 로드 또는 검증 실패 시 발생 */
    public void testFullBandImageInSwing() throws Exception {
        byte[] contents = JpegXrContainerTest.fixture("wic-gray-full-freq.wdp", 976);
        SwingWebPanel panel = FrameTestSupport.newPanel(160, 160);
        TestHttpServer server = new TestHttpServer();
        try {
            server.routeFixed("/test.jxr", new TestHttpServer.Response(200).bytes("image/jxr", contents));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style>body{margin:0}"
                    + "#back{position:absolute;top:40px;left:0;width:32px;height:32px;background-image:url(/test.jxr)}"
                    + "canvas{display:none}</style><img id=i src=/test.jxr><div id=back></div><canvas width=32 height=32 id=c></canvas>"
                    + "<script>window.onload=async function(){var ctx=document.getElementById('c').getContext('2d');"
                    + "ctx.drawImage(document.getElementById('i'),0,0);var a=ctx.getImageData(3,3,1,1).data[0];"
                    + "var bitmap=await createImageBitmap(await (await fetch('/test.jxr')).blob());ctx.drawImage(bitmap,0,0);"
                    + "sessionStorage.setItem('jpegXr',a+':'+ctx.getImageData(25,25,1,1).data[0]);};</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitPixel(panel, 8, 8, 0x444444, "HTML image uses the JPEG XR decoder");
            FrameTestSupport.awaitPixel(panel, 8, 48, 0x444444, "CSS background uses the same decoded image");
            FrameTestSupport.awaitStored(panel, "jpegXr", "46:112");
            Check.isTrue(ImageDecoders.find(contents) instanceof JpegXrDecoder, "the signature selects the decoder");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Returns the DC-only image with overlap filtering disabled. / 겹침 필터를 끈 DC 전용 검증 영상을 반환한다.
     * @return complete JPEG XR file / 전체 JPEG XR 파일
     * @throws Exception on fixture reading failure / 검증 자료 읽기 실패 시 발생 */
    private static byte[] fixture() throws Exception {
        return JpegXrContainerTest.fixture("wic-gray-dc-unfiltered.wdp", 189);
    }
}
