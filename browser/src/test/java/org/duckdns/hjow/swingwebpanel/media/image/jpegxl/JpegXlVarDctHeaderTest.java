package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Verifies JPEG XL VarDCT global quantization and block context information.
 * <p>
 * JPEG XL VarDCT 전역 양자화 및 블록 문맥 정보를 검증한다.
 */
public final class JpegXlVarDctHeaderTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlVarDctHeaderTest() {
    }

    /** Uses a VarDCT global section from an independent greyscale conformance image. / 독립 회색 적합성 이미지의 VarDCT 전역 절을 사용한다. */
    public void testIndependentGlobalHeader() throws MediaException {
        JpegXlBits bits = bits("550f0000a8501965dce0e55ccf971f3a2ca66d5c6768ab6d0b4b12099079");
        JpegXlVarDctHeader header = JpegXlVarDctHeader.read(bits, true);
        Check.equal(4587, header.scale, "fixed-point scale numerator");
        Check.equal(16, header.quantDc, "frame DC quantizer");
        Check.equal(15, header.blockContexts, "default block contexts");
        Check.equal(7, header.blockContext(0, 0, 0, 1), "X context for 8x8 DCT");
        Check.equal(0, header.blockContext(0, 1, 0, 1), "Y context for 8x8 DCT");
        Check.equal(Float.valueOf(1f), Float.valueOf(header.dcB), "default XYB luma correlation");
        Check.equal(Long.valueOf(201), Long.valueOf(bits.position()), "start of the global Modular tree fields");
    }

    /** Checks custom DC bins, AC thresholds and chroma correlation coefficients. / 사용자 DC 구간, AC 임계값과 색차 상관 계수를 확인한다. */
    public void testCustomGlobalHeader() throws MediaException {
        JpegXlBits bits = bits("31000201881001d000e004fe01");
        JpegXlVarDctHeader header = JpegXlVarDctHeader.read(bits, false);
        Check.equal(7, header.scale, "custom scale");
        Check.equal(2, header.dcContexts, "one threshold gives two DC bins");
        Check.equal(1, header.thresholds[0][0], "signed DC threshold");
        Check.equal(5, header.quantThresholds[0], "AC quantizer threshold");
        Check.equal(1, header.blockContexts, "one cluster for all blocks");
        Check.equal(256, header.colorFactor, "correlation denominator");
        Check.equal(Float.valueOf(0.25f + 1f / 256), Float.valueOf(header.dcX), "X correlation");
        Check.equal(Float.valueOf(0.5f - 1f / 256), Float.valueOf(header.dcB), "B correlation");
        Check.equal(Long.valueOf(98), Long.valueOf(bits.position()), "custom header boundary");
    }

    /** Reads all non-raw custom table selectors, band signs and the following field. / 원시 표 외의 모든 사용자 표 선택값, 대역 부호와 다음 필드를 읽는다. */
    public void testCustomAcQuantization() throws MediaException {
        JpegXlBits bits = bits("2c003c00b80034004000b80034004200b8003401e001c001c0010002c001c0011002c001c011000f000e000e000e000e000e0010000e000e000e000e000e8010000e000e000e000e00ce"
                + "007800700080007000840070048007001780060008001780064008001780060040001e0020002101e001c005a0010002c005a0011002c005a029000f000e000e000e000e000e000e000e000e001"
                + "0000e000e000e000e000e000e000e000e8010000e000e000e000e000e000e000e008e00f000e002d0000001e002d0000801e002d008000f002e000d0010002e000d8010002e000d000035");
        JpegXlVarDctQuantization quant = new JpegXlVarDctQuantization(bits, null, 4, DecodeLimits.DEFAULT);
        int[] modes = {6, 1, 2, 3, 0, 0, 0, 0, 0, 4, 5, 0, 0, 0, 0, 0, 0};
        for (int i = 0; i < modes.length; i++) { // 각 표가 지정된 구문을 읽었는지 확인한다.
            Check.equal(modes[i], quant.tables[i].mode, "table mode");
        }
        Check.equal(Float.valueOf(192f), Float.valueOf(quant.tables[0].bands[2][0]), "third distance seed");
        Check.equal(Float.valueOf(-0.5f), Float.valueOf(quant.tables[3].bands[0][1]), "negative band change");
        Check.equal(Float.valueOf(2f), Float.valueOf(quant.tables[9].parameters[1][0]), "unscaled DCT4×8 multiplier");
        Check.equal(Float.valueOf(32f), Float.valueOf(quant.tables[10].parameters[0][5]), "scaled AFV seed");
        Check.equal(Float.valueOf(0.25f), Float.valueOf(quant.tables[10].cornerBands[2][2]), "AFV corner increase");
        Check.equal(Long.valueOf(1800), Long.valueOf(bits.position()), "end of the AC quantization fields");
        Check.equal(53, (int) bits.read(6), "following test marker");
        float[][] step = new JpegXlVarDctMatrices(quant).steps(0);
        Check.equal(Float.valueOf(1f / 64), Float.valueOf(step[0][0]), "first DCT coefficient step");
        Check.equal(Float.valueOf(1f / 192), Float.valueOf(step[2][0]), "third component DCT step");
    }

    /** Checks the amplitude and axis mapping of square and rectangular inverse DCT. / 정방형 및 직사각형 역 DCT의 진폭과 축 대응을 확인한다. */
    public void testInverseDctAxes() {
        // 모든 블록 크기 조합의 역변환을 확인한다.
        for (int width : new int[] {8, 16}) {
            for (int height : new int[] {8, 16}) {
                float[] input = new float[width * height];
                input[0] = 2.5f;
                input[height < width ? 1 : height] = -0.5f;
                input[height < width ? width : 1] = 0.75f;
                int stride = width + 2;
                float[] output = new float[stride * height];
                JpegXlVarDctSpatial.idct(input, width, height, output, 1, stride);
                // 모든 표본을 직접 계산한 값과 비교한다.
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        double expected = 2.5 + Math.sqrt(2)
                                * (-0.5 * Math.cos((x + 0.5) * Math.PI / width) + 0.75 * Math.cos((y + 0.5) * Math.PI / height));
                        Check.isTrue(Math.abs(output[y * stride + 1 + x] - expected) < 1e-6, "scaled inverse cosine basis");
                    }
                }
            }
        }
    }

    /** Verifies total DC preservation and mirror orientation of the four AFV corners. / 모든 DC 복원과 네 AFV 모서리의 대칭 방향을 확인한다. */
    public void testSpecialTransforms() {
        int[] strategies = {1, 2, 3, 12, 13, 14, 15, 16, 17};
        // 특수 변환 방식마다 상수 입력을 확인한다.
        for (int strategy : strategies) {
            float[] input = new float[64];
            input[0] = 4;
            float[] output = new float[64];
            JpegXlVarDctSpecial.inverse(strategy, input, output, 0, 8);
            // 출력 표본이 모두 같은 값인지 확인한다.
            for (float sample : output) {
                Check.equal(Float.valueOf(4), Float.valueOf(sample), "constant special transform");
            }
        }
        float[] detail = new float[64];
        detail[2] = 1;
        // 네 모서리 방향을 차례로 시험한다.
        for (int corner = 0; corner < 4; corner++) {
            float[] output = new float[64];
            JpegXlVarDctSpecial.inverse(14 + corner, detail, output, 0, 8);
            int index = ((corner & 2) == 0 ? 0 : 7) * 8 + ((corner & 1) == 0 ? 0 : 7);
            Check.isTrue(Math.abs(output[index] - 0.87690293f) < 1e-6, "AFV basis origin follows its corner");
        }
    }

    /** Checks the coefficient and strategy metadata boundaries of an independent one-block frame. / 독립 단일 블록 프레임의 계수와 변환 메타데이터 경계를 확인한다. */
    public void testIndependentDcAndBlockMetadata() throws MediaException {
        JpegXlBits bits = bits("ff0a4106002548001802736a1100800a9551c60d5ecef57cf9a1c362dac67586b6dab6b084b1d95e"
                + "1824241cc1c6953d6e4e7cb83048a4420ae400805b493ae9a21a19c52a5900008bed03b1764e2fc01998a69f80a559dd2a"
                + "00cccb842bb78e6fdb42a5e6814f7a10602ff0c5a344603e378001f1c04cc63d478ee5e5dc0676ac95c1dc9265aa7d94e31bd09298e086");
        JpegXlCodestreamHeader file = JpegXlCodestreamHeader.read(bits, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        JpegXlFrameHeader frame = JpegXlFrameHeader.read(bits, file.image, false, DecodeLimits.DEFAULT);
        JpegXlFrameGroups groups = JpegXlFrameGroups.read(bits, frame);
        JpegXlVarDctGroups data = JpegXlVarDctGroups.read(bits, file.image, frame, groups, DecodeLimits.DEFAULT);
        Check.equal(1, data.layout.blocksX, "width in transform blocks");
        Check.equal(1, data.layout.blocksY, "height in transform blocks");
        Check.equal(1, (int) data.strategy[0], "DCT8 starting block");
        Check.equal(4, (int) data.acQuant[0], "block quantizer");
        Check.equal(0, (int) data.dcBin[0], "default DC bin");
        Check.isTrue(Math.abs(0.503f - data.dc[1][0]) < 0.0001, "dequantized luma");
        Check.equal(Long.valueOf(437), Long.valueOf(data.acGlobal.position()), "beginning of AC table");
        JpegXlVarDctAc ac = new JpegXlVarDctAc(data, frame.passShifts.length, DecodeLimits.DEFAULT);
        Check.equal(Long.valueOf(540), Long.valueOf(data.acGlobal.position()), "beginning of the combined AC tile");
        final int[] count = {0, 0};
        ac.read(bits, groups, frame, new JpegXlVarDctAc.BlockSink() {
            /** Counts the nonzero coefficients of this fixture. / 검증 자료에서 0이 아닌 계수의 수를 센다. */
            public void block(int x, int y, int strategy, int[][] coefficients) {
                // 0이 아닌 계수가 있는지 채널 전체를 훑는다.
                for (int[] channel : coefficients) {
                    for (int value : channel) {
                        if (value != 0) {
                            count[0]++;
                            count[1] += Math.abs(value);
                        }
                    }
                }
            }
        });
        Check.equal(114, count[0], "total nonzero AC coefficients");
        Check.equal(308, count[1], "sum of absolute signed AC coefficients");
        Check.equal(Long.valueOf(groups.end * 8), Long.valueOf(data.acGlobal.position()), "aligned tile end");
    }

    /** Converts fixture hex to a bit reader. / 검증 자료의 16진수를 비트 리더로 바꾼다. */
    private static JpegXlBits bits(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        // 16진수 두 자리를 한 바이트로 바꾼다.
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        return new JpegXlBits(bytes);
    }
}
