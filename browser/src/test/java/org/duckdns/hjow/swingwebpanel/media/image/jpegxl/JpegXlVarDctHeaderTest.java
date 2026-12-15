package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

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

    /** Converts fixture hex to a bit reader. / 검증 자료의 16진수를 비트 리더로 바꾼다. */
    private static JpegXlBits bits(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        return new JpegXlBits(bytes);
    }
}
