package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.wasm.binary.WasmModuleHeader;

/** Exercises the binary preamble using the independent JAR. / 독립 JAR에서 바이너리 헤더 판별을 검사한다. */
public final class WasmHeaderTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmHeaderTest() {
    }

    /** Tests complete, truncated and altered headers. / 정상·잘림·변경 헤더를 검사한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        byte[] header = { 0, 'a', 's', 'm', 1, 0, 0, 0 };
        if (!WasmModuleHeader.hasVersionOne(header) || WasmModuleHeader.hasVersionOne(null)) {
            throw new AssertionError("Valid or null header");
        }
        // 헤더가 1~8바이트 부족한 경우를 모두 확인한다.
        for (int length = 0; length < header.length; length++) {
            byte[] prefix = new byte[length];
            System.arraycopy(header, 0, prefix, 0, length);
            if (WasmModuleHeader.hasVersionOne(prefix)) {
                throw new AssertionError("Accepted truncated header of length " + length);
            }
        }
        // 식별 바이트 및 버전 필드의 네 바이트를 각각 바꿔 확인한다.
        for (int offset = 0; offset < header.length; offset++) {
            byte[] altered = header.clone();
            altered[offset] ^= 1;
            if (WasmModuleHeader.hasVersionOne(altered)) {
                throw new AssertionError("Accepted altered header byte " + offset);
            }
        }
        byte[] withTrailingByte = { 0, 'a', 's', 'm', 1, 0, 0, 0, -1 };
        if (!WasmModuleHeader.hasVersionOne(withTrailingByte)) {
            throw new AssertionError("A section byte changed the preamble result");
        }
        System.out.println("Wasm preamble OK");
    }
}
