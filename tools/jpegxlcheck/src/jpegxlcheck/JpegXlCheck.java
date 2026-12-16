package jpegxlcheck;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compares integer decoder samples with a JPEG XL floating-point reference. / 정수 디코더 표본을 JPEG XL 부동 소수점 기준값과 비교한다. */
public final class JpegXlCheck {
    /** NPY array shape in frame, row, column and channel order. / 프레임·행·열·채널 순서의 NPY 배열 형상. */
    private static final Pattern SHAPE = Pattern.compile("'shape':\\s*\\((\\d+),\\s*(\\d+),\\s*(\\d+),\\s*(\\d+)\\s*\\)");

    /** Prevents instantiation of the command-line tool. / 명령행 도구의 인스턴스 생성을 방지한다. */
    private JpegXlCheck() {
    }

    /** Reads the file paths, common bit depth and two error thresholds. / 파일 경로·공통 비트 깊이·두 오차 한도를 읽는다. */
    public static void main(String[] args) {
        if (args.length != 5) {
            System.err.println("Usage: jpegxlcheck decoded-i32le.raw reference_image.npy depth rms peak");
            System.exit(2);
        }
        try {
            int depth = Integer.parseInt(args[2]);
            double rms = Double.parseDouble(args[3]);
            double peak = Double.parseDouble(args[4]);
            if (depth < 1 || depth > 16 || !(rms >= 0 && rms <= 1 && peak >= 0 && peak <= 1)) {
                throw new IOException("Depth or thresholds are out of range");
            }
            System.exit(compare(new File(args[0]), new File(args[1]), (1 << depth) - 1, rms, peak) ? 0 : 1);
        } catch (IOException e) {
            System.err.println(e.getMessage());
            System.exit(2);
        } catch (NumberFormatException e) {
            System.err.println("Invalid depth, threshold or reference shape");
            System.exit(2);
        }
    }

    /** Reads both arrays and checks the supplied per-frame, per-channel error thresholds. / 두 배열을 읽고 프레임·채널별 오차 한도를 검사한다. */
    private static boolean compare(File actual, File expected, int max, double rms, double peak) throws IOException {
        DataInputStream reference = open(expected);
        try {
            DataInputStream decoded = open(actual);
            try {
                int[] shape = readShape(reference);
                int channels = shape[3];
                long pixels = (long) shape[1] * shape[2];
                if (pixels > Integer.MAX_VALUE || pixels * channels > Integer.MAX_VALUE
                        || (pixels * channels) * shape[0] != actual.length() / 4 || (actual.length() & 3) != 0) {
                    throw new IOException("Decoded file size does not match reference dimensions");
                }
                boolean passed = true;
                for (int f = 0; f < shape[0]; f++) { // 각 프레임에서 채널별 오차를 따로 모은다.
                    double[] squares = new double[channels];
                    double[] peaks = new double[channels];
                    for (long pixel = 0; pixel < pixels; pixel++) { // C 순서의 한 화소에 속하는 모든 채널을 읽는다.
                        for (int c = 0; c < channels; c++) {
                            int code = Integer.reverseBytes(decoded.readInt());
                            float target = Float.intBitsToFloat(Integer.reverseBytes(reference.readInt()));
                            if (Float.isNaN(target) || Float.isInfinite(target)) {
                                throw new IOException("Invalid sample at frame " + f + ", pixel " + pixel + ", channel " + c
                                        + ": decoded=" + code + ", reference=" + target);
                            }
                            double error = Math.abs(code / (double) max - target);
                            squares[c] += error * error;
                            peaks[c] = Math.max(peaks[c], error);
                        }
                    }
                    for (int c = 0; c < channels; c++) { // 한도 위반을 모두 출력하되 전체 결과는 한 번이라도 위반하면 실패다.
                        double frameRms = Math.sqrt(squares[c] / pixels);
                        boolean within = frameRms <= rms && peaks[c] <= peak;
                        System.out.printf(Locale.US, "frame=%d channel=%d samples=%d rms=%.10g peak=%.10g %s%n",
                                f, c, pixels, frameRms, peaks[c], within ? "PASS" : "FAIL");
                        passed &= within;
                    }
                }
                if (reference.read() != -1) {
                    throw new IOException("Unexpected bytes after the last reference sample");
                }
                return passed;
            } finally {
                decoded.close();
            }
        } finally {
            reference.close();
        }
    }

    /** Opens a buffered binary stream for the reference or decoded data. / 기준 또는 복호 자료에 버퍼를 사용하는 이진 스트림을 연다. */
    private static DataInputStream open(File file) throws IOException {
        return new DataInputStream(new BufferedInputStream(new FileInputStream(file)));
    }

    /** Validates the NPY header and returns the four dimensions. / NPY 헤더를 검증하고 네 개의 치수를 반환한다. */
    private static int[] readShape(DataInputStream reference) throws IOException {
        if (reference.readUnsignedByte() != 0x93 || reference.readInt() != 0x4E554D50 || reference.readUnsignedByte() != 'Y') {
            throw new IOException("Invalid NPY identifier");
        }
        int version = reference.readUnsignedByte();
        int minor = reference.readUnsignedByte();
        if (minor != 0 || version < 1 || version > 3) {
            throw new IOException("Unsupported NPY version");
        }
        int length = version == 1 ? Short.reverseBytes(reference.readShort()) & 65535 : Integer.reverseBytes(reference.readInt());
        if (length <= 0 || length > 65536) {
            throw new IOException("Invalid NPY header size");
        }
        byte[] bytes = new byte[length];
        reference.readFully(bytes);
        String header = new String(bytes, version == 3 ? "UTF-8" : "ISO-8859-1");
        Matcher found = SHAPE.matcher(header);
        if (!header.matches("(?s).*'descr':\\s*'<f4'.*") || !header.matches("(?s).*'fortran_order':\\s*False.*") || !found.find()) {
            throw new IOException("Expected a little-endian float32, four-dimensional reference in C order");
        }
        int[] shape = new int[4];
        for (int i = 0; i < shape.length; i++) { // 참조 형상의 각 차원은 양의 정수여야 한다.
            shape[i] = Integer.parseInt(found.group(i + 1));
            if (shape[i] <= 0) {
                throw new IOException("Invalid NPY dimension");
            }
        }
        return shape;
    }
}
