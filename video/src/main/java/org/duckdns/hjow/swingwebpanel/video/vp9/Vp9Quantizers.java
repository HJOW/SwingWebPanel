package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** VP9 dequantization multipliers by bit depth from §8.6.1. / VP9 규격 §8.6.1의 깊이별 역양자화 계수. */
final class Vp9Quantizers {

    /** Number of quantizer indices per table. / 표 하나의 양자화 번호 수. */
    private static final int INDICES = 256;
    /** DC and AC tables for each of 8, 10 and 12 bits. / 8·10·12비트 각각의 DC와 AC 조회표. */
    private static final int[] VALUES = load();

    /** Prevents instantiation of the static lookup. / 정적 조회 객체의 인스턴스 생성을 막는다. */
    private Vp9Quantizers() {
    }

    /** Returns the multiplier at a clipped quantizer index. / 범위로 제한한 양자화 번호에서 승수를 찾는다.
     * @param depth sample bit depth, 8, 10 or 12 / 표본 비트 깊이 8·10·12
     * @param matrixIndex 0 for DC, 1 for AC / DC는 0, AC는 1
     * @param q index after applying the delta / 변화량을 적용한 번호
     * @return dequantization multiplier / 역양자화 승수
     */
    static int get(int depth, int matrixIndex, int q) {
        int table = depth - 8 + matrixIndex;
        return VALUES[table * INDICES + Math.min(INDICES - 1, Math.max(0, q))];
    }

    /** Reads the generated unsigned words from the module resource. / 모듈 자원에서 생성한 부호 없는 워드를 읽는다.
     * @return six DC and AC tables / 여섯 DC와 AC 변환표
     */
    private static int[] load() {
        InputStream stream = Vp9Quantizers.class.getResourceAsStream("quantizers.dat");
        if (stream == null) {
            throw new ExceptionInInitializerError("missing VP9 quantizer tables");
        }
        try {
            DataInputStream input = new DataInputStream(stream);
            int[] values = new int[6 * INDICES];
            for (int i = 0; i < values.length; i++) { // 각각의 16비트 항목을 파일 순서대로 읽는다.
                values[i] = input.readUnsignedShort();
            }
            if (input.read() != -1) {
                throw new IOException("extra VP9 quantizer table entries");
            }
            return values;
        } catch (IOException error) {
            throw new ExceptionInInitializerError(error);
        } finally {
            try {
                stream.close();
            } catch (IOException ignored) {
                // 패키지 자원 스트림 닫기 실패는 이미 읽은 표를 바꾸지 않는다.
            }
        }
    }
}
