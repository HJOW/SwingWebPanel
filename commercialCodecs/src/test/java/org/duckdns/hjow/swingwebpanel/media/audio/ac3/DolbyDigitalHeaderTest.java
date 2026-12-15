package org.duckdns.hjow.swingwebpanel.media.audio.ac3;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies AC-3 and E-AC-3 headers against independently encoded frames and reserved input. / 독립 인코딩 프레임과 예약 입력으로 AC-3·E-AC-3 헤더를 검증한다. */
public final class DolbyDigitalHeaderTest {
    /** Creates the test suite. / 검증 스위트를 만든다. */
    public DolbyDigitalHeaderTest() {
    }

    /** Compares alternating AC-3 frame lengths at 44.1 kHz with ffprobe. / 44.1 kHz에서 AC-3 교차 프레임 길이를 ffprobe에 대조한다. */
    public void testAc3FortyFourKilohertz() throws Exception {
        DolbyDigitalHeader first = read("0b775068544043e106f5");
        DolbyDigitalHeader second = read("0b7777e1554043e106f5");
        Check.isTrue(!first.enhanced && !second.enhanced, "the headers select AC-3");
        Check.equal(834, first.frameBytes, "first ffprobe packet length");
        Check.equal(836, second.frameBytes, "second ffprobe packet length");
        Check.equal(44100, first.sampleRate, "ffprobe sample rate");
        Check.equal(2, first.channels, "ffprobe stereo channels");
        Check.equal(1536, first.samples(), "AC-3 samples per syncframe");
    }

    /** Compares E-AC-3 metadata and checks its half-rate and variable block syntax. / E-AC-3 메타데이터를 대조하고 절반 표본율과 가변 블록 구문을 확인한다. */
    public void testEnhancedAc3SizesAndBlocks() throws Exception {
        DolbyDigitalHeader frame = read("0b77017f3487c0002084");
        Check.isTrue(frame.enhanced, "ffmpeg produced E-AC-3");
        Check.equal(768, frame.frameBytes, "ffprobe packet length");
        Check.equal(48000, frame.sampleRate, "ffprobe sample rate");
        Check.equal(1536, frame.samples(), "ffprobe 32 ms packet has six blocks");
        Check.equal(2, frame.channels, "ffprobe stereo channels");
        DolbyDigitalHeader halfRate = read("0b77017fd487c0");
        Check.equal(22050, halfRate.sampleRate, "half-rate sampling uses fscod2");
        Check.equal(6, halfRate.blocks, "half-rate syncframes keep six blocks");
        DolbyDigitalHeader twoBlocks = read("0b77017f1587c0");
        Check.equal(2, twoBlocks.blocks, "enhanced format signals two blocks");
        Check.equal(3, twoBlocks.channels, "LFE adds one channel to stereo");
    }

    /** Rejects bad offsets, a short header and reserved frame fields. / 잘못된 오프셋, 짧은 헤더 및 예약 프레임 필드를 거부한다. */
    public void testBrokenHeaders() throws Exception {
        reject(bytes("0b7750685440"), 0, 6);
        reject(bytes("0c775068544043e106f5"), 0, 10);
        reject(bytes("0b775068ff4043e106f5"), 0, 10);
        reject(bytes("0b77017ff487c0"), 0, 7);
        reject(bytes("0b77c17f3487c0"), 0, 7);
        reject(bytes("0b77017f34f7c0"), 0, 7);
        reject(bytes("0b775068544043e106f5"), 1, 10);
    }

    /** Reads a header from an inline hexadecimal fixture. / 인라인 16진수 시험 자료에서 헤더를 읽는다. */
    private static DolbyDigitalHeader read(String hex) throws MediaException {
        byte[] bytes = bytes(hex);
        return DolbyDigitalHeader.read(bytes, 0, bytes.length);
    }

    /** Confirms that an invalid syncframe header is rejected. / 잘못된 동기 프레임 헤더를 거부하는지 확인한다. */
    private static void reject(byte[] bytes, int offset, int length) {
        try {
            DolbyDigitalHeader.read(bytes, offset, length);
            throw new AssertionError("Invalid AC-3 or E-AC-3 header accepted");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "invalid framing is classified as corrupt data");
        }
    }

    /** Decodes byte pairs written in human-readable hexadecimal. / 사람이 읽는 16진수 바이트 쌍을 복호한다. */
    private static byte[] bytes(String hex) {
        byte[] result = new byte[hex.length() / 2];
        for (int i = 0; i < result.length; i++) { // 두 16진수 자릿수를 바이트 하나로 조합한다.
            result[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }
}
