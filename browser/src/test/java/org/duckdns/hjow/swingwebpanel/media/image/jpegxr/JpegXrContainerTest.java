package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.io.DataInputStream;
import java.io.InputStream;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the JPEG XR directory with a lossless Windows Imaging Component fixture.
 * Windows Imaging Component로 만든 무손실 자료로 JPEG XR 디렉터리를 검증한다. */
public final class JpegXrContainerTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrContainerTest() {
    }

    /** Checks the display parameters, 32-bit BGRA UUID and separate alpha stream. / 표시 값, 32비트 BGRA UUID와 별도 알파 스트림을 검증한다.
     * @throws Exception if reading or parsing fails / 읽기나 해석 실패 시 발생 */
    public void testWindowsFixture() throws Exception {
        JpegXrContainer image = JpegXrContainer.parse(fixture(), DecodeLimits.DEFAULT);
        Check.equal(2, image.width, "display width");
        Check.equal(2, image.height, "display height");
        Check.equal(0, image.orientation, "orientation");
        byte[] bgra = { 0x24, (byte) 0xC3, (byte) 0xDD, 0x6F, 0x03, 0x4E, (byte) 0xFE, 0x4B,
                (byte) 0xB1, (byte) 0x85, 0x3D, 0x77, 0x76, (byte) 0x8D, (byte) 0xC9, 0x0F };
        Check.isTrue(Arrays.equals(bgra, image.pixelFormat), "32bppBGRA pixel format");
        Check.equal(162, image.image.offset, "primary stream start");
        Check.equal(349, image.image.length, "primary stream length");
        Check.equal(511, image.alpha.offset, "alpha stream start");
        Check.equal(150, image.alpha.length, "alpha stream length");
    }

    /** Checks a zero image count and the default for an unknown orientation value. / 영상 길이 0과 미지의 방향 값 기본 동작을 검증한다.
     * @throws Exception if reading or parsing fails / 읽기나 해석 실패 시 발생 */
    public void testImplicitStreamLength() throws Exception {
        byte[] file = Arrays.copyOf(fixture(), 511);
        file[30] = 9;
        Arrays.fill(file, 0x72, 0x76, (byte) 0);
        file[0x76] = (byte) 0xD0;
        file[0x82] = (byte) 0xD1;
        JpegXrContainer image = JpegXrContainer.parse(file, DecodeLimits.DEFAULT);
        Check.equal(349, image.image.length, "zero image count reaches the end of the file");
        Check.isNull(image.alpha, "the two unknown directory tags were ignored");
        Check.equal(0, image.orientation, "reserved orientation falls back to zero");
    }

    /** Checks unsigned offsets, ordering, stream damage and decode limits. / 부호 없는 오프셋, 정렬, 스트림 손상 및 크기 한도를 검증한다.
     * @throws Exception if reading fails or failure kinds differ / 읽기 실패 또는 실패 종류가 다르면 발생 */
    public void testMalformedDirectoryAndLimits() throws Exception {
        byte[] valid = fixture();
        reject(Arrays.copyOf(valid, 100), DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        reject(Arrays.copyOf(valid, 600), DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        byte[] unordered = valid.clone();
        unordered[22] = 1;
        reject(unordered, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        byte[] offset = valid.clone();
        Arrays.fill(offset, 0x66, 0x6A, (byte) 255);
        reject(offset, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        byte[] outOfLimit = valid.clone();
        Arrays.fill(outOfLimit, 0x36, 0x3A, (byte) 255);
        reject(outOfLimit, DecodeLimits.DEFAULT, MediaException.Kind.TOO_LARGE);
        reject(valid, new DecodeLimits(3, 1024, 1, 3), MediaException.Kind.TOO_LARGE);
        reject(valid, new DecodeLimits(10, 90, 1, 10), MediaException.Kind.TOO_LARGE);
    }

    /** Reads the fixed-size independent test fixture. / 고정 크기의 독립 시험 자료를 읽는다.
     * @return original encoded bytes / 원본 부호화 바이트
     * @throws Exception if the data is missing or truncated / 자료가 없거나 잘리면 발생 */
    static byte[] fixture() throws Exception {
        return fixture("wic-bgra-lossless.wdp", 661);
    }

    /** Reads a named independent JPEG XR fixture. / 이름을 지정한 독립 JPEG XR 검증 자료를 읽는다.
     * @param name file name in the JPEG XR resource directory / JPEG XR 리소스 디렉터리의 파일 이름
     * @param length expected file length / 기대 파일 길이
     * @return the original file data / 원본 파일 자료
     * @throws Exception if the resource cannot be read / 리소스를 읽을 수 없으면 발생 */
    static byte[] fixture(String name, int length) throws Exception {
        InputStream resource = JpegXrContainerTest.class.getResourceAsStream("/media/image/jpegxr/" + name);
        Check.isTrue(resource != null, "JPEG XR fixture is available");
        DataInputStream input = new DataInputStream(resource);
        try {
            byte[] data = new byte[length];
            input.readFully(data);
            Check.equal(-1, input.read(), "fixture length");
            return data;
        } finally {
            input.close();
        }
    }

    /** Checks a classified failure without treating a runtime exception as valid rejection. / 실행 예외와 구분하여 실패 종류를 검증한다.
     * @param source test file / 시험 파일
     * @param limits active decode limits / 적용할 복호 한도
     * @param expected expected failure kind / 기대 실패 종류 */
    private static void reject(byte[] source, DecodeLimits limits, MediaException.Kind expected) {
        try {
            JpegXrContainer.parse(source, limits);
            Check.fail("expected JPEG XR container to be rejected");
        } catch (MediaException actual) {
            Check.equal(expected, actual.getKind(), "container failure " + actual.getMessage());
        }
    }
}
