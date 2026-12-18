package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks Modular image presentation, reference canvases and frame duration conversion.
 * <p>
 * Modular 이미지 표시와 참조 캔버스, 프레임 지속 시간 변환을 검증한다.
 */
public final class JpegXlModularImageTest {

    /** Independently encoded 3-by-2 Modular group used in each fixture. / 검증 자료가 공유하는 독립 인코딩 3×2 Modular 그룹. */
    private static final String GROUP = "a4004b12c582852496d09d2425002954eedb05c200684899de34c2cc77713d406e88269ee5ebbf32f51003";

    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlModularImageTest() {
    }

    /** Checks cropped replacement against a saved reference and two exact millisecond durations. / 저장한 참조를 이용한 잘린 교체 영역과 정확한 밀리초 지속 시간 둘을 검증한다. */
    public void testCroppedAnimation() throws MediaException {
        byte[] data = bytes("ff0a0840410062020800090000" + GROUP + "08200200308000291000" + GROUP);
        DecodedImage image = JpegXlModularImage.decode(data, DecodeLimits.DEFAULT);
        Check.equal(2, image.getFrames().size(), "display frame count");
        Check.equal(10, image.getFrames().get(0).getDelayMillis(), "first frame duration");
        Check.equal(20, image.getFrames().get(1).getDelayMillis(), "second frame duration");
        Check.equal(0, image.getLoopCount(), "repeat count");
        int[] first = image.getFrames().get(0).getArgb();
        int[] second = image.getFrames().get(1).getArgb();
        // 두 행의 표본을 각각 확인한다.
        for (int row = 0; row < 2; row++) {
            int begin = row * 3;
            Check.equal(first[begin], second[begin], "left column remains from the reference");
            Check.equal(first[begin], second[begin + 1], "the next column is replaced");
            Check.equal(first[begin + 1], second[begin + 2], "the right edge clips the new frame");
        }
        try {
            JpegXlModularImage.decode(data, new DecodeLimits(16, 256, 1, 32));
            throw new AssertionError("accepted extra animation frames");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.TOO_LARGE, expected.getKind(), "animation frame limit");
        }
    }

    /** Checks orientation and that the native image can still be recovered. / 방향 적용 및 원래 배치 복원을 확인한다. */
    public void testOrientation() throws MediaException {
        DecodedImage image = JpegXlModularImage.decode(bytes("ff0a084009c40408000100" + GROUP), DecodeLimits.DEFAULT);
        Check.equal(2, image.getWidth(), "transposed width");
        Check.equal(3, image.getHeight(), "transposed height");
        Check.equal(5, image.getAppliedOrientation(), "stored orientation applied");
        int[] pixels = image.getFrames().get(0).getArgb();
        Check.equal(0xffff1021, pixels[0], "transposed first sample");
        Check.equal(0xff180a3c, pixels[1], "first sample of the original second row");
        Check.equal(3, image.unoriented().getWidth(), "unoriented width");
    }

    /** Verifies an independently encoded 4× custom nearest-neighbor kernel. / 독립 부호화한 4배 최근접 이웃 커널을 검증한다. */
    public void testCustomUpsamplingInPresentation() throws MediaException {
        byte[] data = bytes("ff0a01418400000000000000000000000000000000000000000000000000000000000000000000000000000078000000"
                + "000000000000780000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "000000000000000078000000000000000000000008050100a4004b188b15525cf69b9644fa3d7292d41e592e10068003"
                + "f69ddc60cde5ad0ffe895cda19ef9b42c80204");
        DecodedImage image = JpegXlModularImage.decode(data, DecodeLimits.DEFAULT);
        Check.equal(12, image.getWidth(), "custom upsampled width");
        Check.equal(8, image.getHeight(), "custom upsampled height");
        int[] expected = {0xffff1021, 0xff0edc3b, 0xff1919ff, 0xff180a3c, 0xff304a08, 0xffc86e46};
        int[] pixels = image.getFrames().get(0).getArgb();
        // 모든 화소가 가장 가까운 원본 위상을 따르는지 확인한다.
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 12; x++) {
                Check.equal(expected[(y / 4) * 3 + x / 4], pixels[y * 12 + x], "nearest-neighbor phase");
            }
        }
    }

    /** Checks lossless alpha inside an independently encoded VarDCT frame. / 독립 인코딩한 VarDCT 프레임의 무손실 알파를 확인한다. */
    public void testVarDctWithIndependentAlpha() throws MediaException {
        byte[] data = bytes("ff0a1050b013004c8000005c02f77ea9010050a132cab8c1cbb99e2f3f74584cdbb8ced056db16963036db73a16090"
                + "90708ab83bd50e9ae0388e17c7711c2f8ee338de3c32742833b91e0e17155260814bc78ad1658c8c75644b95919154"
                + "14bf9bfefe6dd3dec3cbfed051875beadc4fa2b9ab9d07b46a89f960e67f4f58f0189e32606ac911363765757190e0"
                + "d0fc48b9f85930aaf88e700778edb5a51a4919e011d012");
        DecodedImage image = JpegXlModularImage.decode(data, DecodeLimits.DEFAULT);
        Check.equal(5, image.getWidth(), "VarDCT alpha width");
        Check.equal(3, image.getHeight(), "VarDCT alpha height");
        int[] pixels = image.getFrames().get(0).getArgb();
        // 모든 화소의 알파가 무손실인지 확인한다.
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 5; x++) {
                Check.equal(30 * (x + 2 * y), pixels[y * 5 + x] >>> 24, "lossless Modular alpha");
            }
        }
    }

    /** Checks integer headroom and a tiny binary16 subnormal. / 정수 여유 범위 및 작은 binary16 비정규 값을 검증한다. */
    public void testNominalSampleFormats() {
        Check.equal(Float.valueOf(2f), Float.valueOf(JpegXlSampleValue.value(510, new JpegXlSampleFormat.Depth(8, 0))),
                "integer headroom");
        Check.equal(Float.valueOf(-1f), Float.valueOf(JpegXlSampleValue.value(0xbc00, new JpegXlSampleFormat.Depth(16, 5))),
                "negative half float");
        Check.equal(Float.valueOf(0x1.0p-24f), Float.valueOf(JpegXlSampleValue.value(1, new JpegXlSampleFormat.Depth(16, 5))),
                "half-float subnormal");
    }

    /** Converts hex fixture bytes. / 검증 자료의 16진 바이트를 변환한다. */
    private static byte[] bytes(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        // 16진수 두 자리를 한 바이트로 바꾼다.
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        return bytes;
    }
}
