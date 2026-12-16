package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads the JPEG XL stream of embedded profile prediction commands and residual bytes.
 * <p>
 * JPEG XL 내장 프로파일의 예측 명령 및 잔차 바이트 스트림을 읽는다.
 */
final class JpegXlIcc {

    /** Number of entropy contexts for ICC streams. / ICC 스트림의 엔트로피 문맥 수. */
    private static final int CONTEXTS = 41;
    /** Last byte index that always uses context zero. / 문맥 0을 사용하는 마지막 바이트 인덱스. */
    private static final int FIXED_CONTEXT_END = 128;
    /** Maximum predictive expansion before rejecting a malformed stream. / 손상 스트림을 거부하기 전 허용하는 예측 확장 한도. */
    private static final int MAX_EXPANSION = 256;

    /** Prevents construction of this field reader. / 필드 리더의 인스턴스 생성을 막는다. */
    private JpegXlIcc() {
    }

    /** Decodes the exact predictive byte count specified in the codestream header. / 코드스트림 머리에 지정된 수만큼 예측 바이트를 복호한다. */
    static byte[] readPrediction(JpegXlBits bits, int size) throws MediaException {
        long start = bits.position();
        JpegXlEntropy entropy = JpegXlEntropy.read(bits, CONTEXTS, 0);
        byte[] result = new byte[Math.min(size, 1024)];
        int last = 0;
        int previous = 0;
        for (int index = 0; index < size; index++) {
            if (index == result.length) {
                // 파일에 실제로 들어 있는 자료에 맞추어 공간을 늘린다.
                if (index >= 65536 && index > ((bits.position() - start) * MAX_EXPANSION) / 8) {
                    throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XL ICC expansion exceeds limit");
                }
                result = Arrays.copyOf(result, Math.min(size, 2 * result.length));
            }
            // 처음에는 문맥 0을 사용하고, 이후에는 앞선 두 바이트에서 문맥을 고른다.
            int context = index <= FIXED_CONTEXT_END ? 0 : 1 + primary(last) + 8 * secondary(previous);
            long value = entropy.value(context);
            if (value > 255) {
                throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XL ICC symbol is not a byte");
            }
            result[index] = (byte) value;
            previous = last;
            last = (int) value;
        }
        entropy.finish();
        return result;
    }

    /** Classifies the immediately preceding byte. / 바로 앞 바이트를 분류한다. */
    private static int primary(int value) {
        if (letter(value)) {
            return 0;
        }
        if (numeric(value)) {
            return 1;
        }
        if (value < 2) {
            return 2 + value;
        }
        if (value < 16) {
            return 4;
        }
        if (value >= 241) {
            return value == 255 ? 6 : 5;
        }
        return 7;
    }

    /** Classifies the byte two positions before the current one. / 현재 위치 두 자리 앞의 바이트를 분류한다. */
    private static int secondary(int value) {
        if (letter(value)) {
            return 0;
        }
        if (numeric(value)) {
            return 1;
        }
        if (value < 16) {
            return 2;
        }
        return value > 240 ? 3 : 4;
    }

    /** Tests the two ASCII letter intervals used by the format. / 형식에서 쓰는 두 ASCII 문자 구간을 확인한다. */
    private static boolean letter(int value) {
        return (value >= 'a' && value <= 'z') || (value >= 'A' && value <= 'Z');
    }

    /** Tests ASCII digits and their separators used by the context classifier. / 문맥 분류에 사용하는 ASCII 숫자와 구분자를 확인한다. */
    private static boolean numeric(int value) {
        return (value >= '0' && value <= '9') || value == '.' || value == ',';
    }
}
