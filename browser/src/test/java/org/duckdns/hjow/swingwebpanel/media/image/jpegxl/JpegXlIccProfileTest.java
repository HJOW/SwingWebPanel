package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Verifies ICC reconstruction using separately described tag and content commands.
 * <p>
 * 독립적으로 구성한 태그 및 본문 명령으로 ICC 복원을 검증한다.
 */
public final class JpegXlIccProfileTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlIccProfileTest() {
    }

    /** Checks the predicted ICC header, three shared TRC tags and an inserted curve. / 예측 ICC 머리와 데이터를 공유하는 TRC 태그 세 개와 삽입 곡선을 검증한다. */
    public void testHeaderAndTrcAbbreviation() throws MediaException {
        byte[] prediction = fixture(180, new int[] {4, 194, 168, 1, 12, 0, 21, 1, 4}, new int[] {1, 2, 3, 4});
        byte[] profile = JpegXlIccProfile.decode(prediction, 1024);
        Check.equal(180, profile.length, "profile length");
        Check.equal(180, word(profile, 0), "predicted size");
        Check.equal(0x61637370, word(profile, 36), "ICC signature");
        Check.equal(0xf6d6, word(profile, 68), "D50 X value");
        Check.equal(3, word(profile, 128), "three tags");
        Check.equal(0x72545243, word(profile, 132), "red curve tag");
        Check.equal(0x67545243, word(profile, 144), "green curve tag");
        Check.equal(0x62545243, word(profile, 156), "blue curve tag");
        for (int index = 132; index < 168; index += 12) { // 세 태그는 독립 위치 대신 곡선을 공유한다.
            Check.equal(168, word(profile, index + 4), "shared offset");
            Check.equal(12, word(profile, index + 8), "shared size");
        }
        Check.equal(0x63757276, word(profile, 168), "curve type");
        Check.equal(0x01020304, word(profile, 176), "inserted body");
    }

    /** Checks shuffle and linear predictor commands in one payload. / 한 본문의 재배열 및 선형 예측 명령을 검증한다. */
    public void testInterleaveAndPredict() throws MediaException {
        int[] commands = {0, 2, 4, 4, 0, 5};
        byte[] prediction = fixture(137, commands, new int[] {1, 3, 2, 4, 1, 1, 1, 1, 1});
        byte[] profile = JpegXlIccProfile.decode(prediction, 1024);
        for (int index = 0; index < 9; index++) { // 재배열 및 예측 결과가 연결된 값이다.
            Check.equal(index + 1, profile[128 + index] & 255, "interleaved and predicted sequence");
        }
    }

    /** Checks section bounds, illegal predictors and the profile allocation limit. / 절 경계와 잘못된 예측 조건, 프로파일 할당 한도를 검증한다. */
    public void testCorruptionAndLimits() throws MediaException {
        reject(fixture(130, new int[] {0, 1, 3}, new int[] {1, 2}), 1024, MediaException.Kind.CORRUPT);
        reject(fixture(129, new int[] {0, 4, 2, 1}, new int[] {1}), 1024, MediaException.Kind.CORRUPT);
        reject(fixture(129, new int[] {0, 1, 1}, new int[] {1}), 128, MediaException.Kind.TOO_LARGE);
        reject(new byte[] {(byte) 128}, 1024, MediaException.Kind.CORRUPT);
    }

    /** Creates an encoded profile with a zero-residual 128-byte header. / 잔차가 0인 128바이트 머리를 갖는 부호화 프로파일을 만든다. */
    private static byte[] fixture(int size, int[] commands, int[] data) {
        byte[] result = new byte[3 + commands.length + 128 + data.length];
        result[0] = (byte) (size | 128);
        result[1] = (byte) (size >>> 7);
        result[2] = (byte) commands.length;
        for (int index = 0; index < commands.length; index++) { // 명령 스트림은 잔차와 별도다.
            result[index + 3] = (byte) commands[index];
        }
        for (int index = 0; index < data.length; index++) { // 머리 잔차 뒤에 본문 잔차를 넣는다.
            result[3 + commands.length + 128 + index] = (byte) data[index];
        }
        return result;
    }

    /** Reads a 32-bit output field in ICC byte order. / ICC 바이트 순서로 출력 필드 하나를 읽는다. */
    private static int word(byte[] data, int index) {
        return ((data[index] & 255) << 24) | ((data[index + 1] & 255) << 16)
                | ((data[index + 2] & 255) << 8) | (data[index + 3] & 255);
    }

    /** Checks the failure kind for one bounded decode. / 제한된 복호의 실패 종류를 확인한다. */
    private static void reject(byte[] data, int limit, MediaException.Kind kind) throws MediaException {
        try {
            JpegXlIccProfile.decode(data, limit);
            throw new AssertionError("accepted invalid ICC prediction");
        } catch (MediaException expected) {
            Check.equal(kind, expected.getKind(), "ICC failure kind");
        }
    }
}
