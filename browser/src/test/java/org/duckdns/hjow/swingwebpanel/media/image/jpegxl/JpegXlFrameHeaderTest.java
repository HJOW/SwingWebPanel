package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks frame bundles from independent and explicitly assembled JPEG XL streams.
 * <p>
 * 독립 및 직접 구성한 JPEG XL 스트림의 프레임 묶음을 검증한다.
 */
public final class JpegXlFrameHeaderTest {
    /** Checks chroma interpolation and preservation of a constant by all loop passes. / 색차 보간과 모든 루프 패스의 상수 보존을 확인한다. */
    public void testChromaAndConstantLoopFilter() throws MediaException {
        float[] expanded = JpegXlPostfilter.chroma(new float[] {0, 4}, 4, 1, 1, 0);
        // 열마다 기대 표본을 확인한다.
        for (int x = 0; x < 4; x++) {
            float[] expected = {0, 1, 3, 4};
            Check.equal(Float.valueOf(expected[x]), Float.valueOf(expanded[x]), "chroma interpolation");
        }
        float[][] pixels = {{1, 1, 1}, {0.5f, 0.5f, 0.5f}, {-0.25f, -0.25f, -0.25f}};
        float[][] filtered = JpegXlPostfilter.apply(pixels, 3, 1, JpegXlLoopFilter.DEFAULT, null);
        // 모든 색 채널의 표본이 일정하게 유지되는지 확인한다.
        for (int c = 0; c < filtered.length; c++) {
            for (float sample : filtered[c]) {
                Check.isTrue(Math.abs(sample - pixels[c][0]) < 1e-6, "constant filter response");
            }
        }
    }

    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlFrameHeaderTest() {
    }

    /** Checks the first display frame of a still image and of an animated conformance file. / 정지 이미지와 애니메이션 적합성 파일의 첫 표시 프레임을 검증한다. */
    public void testIndependentFrameHeaders() throws MediaException {
        JpegXlBits bits = bits("ff0a0840100908000100");
        JpegXlCodestreamHeader file = JpegXlCodestreamHeader.read(bits, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        JpegXlFrameHeader frame = JpegXlFrameHeader.read(bits, file.image, false, DecodeLimits.DEFAULT);
        Check.isTrue(frame.modular && frame.last, "3x2 still frame");
        Check.equal(3, frame.width, "still frame width");
        Check.equal(2, frame.height, "still frame height");
        Check.equal(Long.valueOf(75), Long.valueOf(bits.position()), "first group table");
        bits = bits("ff0a383b4100d604081060810000");
        file = JpegXlCodestreamHeader.read(bits, JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        frame = JpegXlFrameHeader.read(bits, file.image, false, DecodeLimits.DEFAULT);
        Check.isTrue(frame.modular && !frame.last, "first animated frame");
        Check.equal(480, frame.width, "animation frame width");
        Check.equal(360, frame.height, "animation frame height");
        Check.equal(Long.valueOf(5), Long.valueOf(frame.duration), "first animation duration");
        Check.equal(Long.valueOf(108), Long.valueOf(bits.position()), "animation group table");
    }

    /** Checks progressive shifts and scales, reference source and a layer name. / 점진 시프트·배율과 참조 원본 및 레이어 이름을 검증한다. */
    public void testProgressiveFrameFields() throws MediaException {
        JpegXlCodestreamHeader image = JpegXlCodestreamHeader.read(bits("ff0a08401009"), JpegXlLevel.LEVEL_5, DecodeLimits.DEFAULT);
        JpegXlBits bits = bits("08d234949330b100");
        JpegXlFrameHeader frame = JpegXlFrameHeader.read(bits, image.image, false, DecodeLimits.DEFAULT);
        Check.equal(3, frame.passShifts.length, "pass count");
        Check.equal(2, frame.passShifts[1], "second pass shift");
        Check.equal(4, frame.passUpsampling[0], "first progressive scale");
        Check.equal(2, frame.passEnds[1], "second stage end");
        Check.equal(1, frame.blend.mode, "additive blending");
        Check.equal(2, frame.blend.source, "blend source");
        Check.equal(2, frame.name.length, "layer name length");
        Check.equal((int) 'b', (int) frame.name[1], "layer name suffix");
        Check.equal(Long.valueOf(58), Long.valueOf(bits.position()), "end of custom frame bundle");
    }

    /** Checks finite Gaborish and edge-preserving coefficients and a truncated coefficient list. / 유한 Gaborish·경계 보존 계수와 잘린 계수 목록을 검증한다. */
    public void testCustomFilterFields() throws MediaException {
        JpegXlBits bits = bits("06c001c001c001c001c001c031000e000e000e000e004e001c001c001c001e00");
        JpegXlLoopFilter filter = JpegXlLoopFilter.read(bits, true);
        Check.isTrue(filter.gaborish, "enabled convolution");
        Check.equal(Float.valueOf(0.5f), Float.valueOf(filter.kernels[5]), "last convolution parameter");
        Check.equal(2, filter.iterations, "filter iteration count");
        Check.equal(Float.valueOf(1f), Float.valueOf(filter.modularSigma), "modular sigma");
        Check.equal(Long.valueOf(249), Long.valueOf(bits.position()), "filter extension boundary");
        try {
            JpegXlLoopFilter.read(bits("06c001c001c001c001c001c031"), true);
            throw new AssertionError("accepted a truncated filter");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "truncated filter");
        }
    }

    /** Converts pairs of hex digits to a bit reader. / 16진수 두 자리씩을 바이트로 바꿔 비트 리더를 만든다. */
    private static JpegXlBits bits(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        // 16진수 두 자리를 한 바이트로 바꾼다.
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        return new JpegXlBits(bytes);
    }
}
