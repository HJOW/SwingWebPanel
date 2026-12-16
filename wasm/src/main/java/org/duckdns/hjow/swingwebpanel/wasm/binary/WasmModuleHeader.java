package org.duckdns.hjow.swingwebpanel.wasm.binary;

/**
 * Recognizes the version-one binary preamble of a WebAssembly module.
 * WebAssembly Core §5.5.16 defines the preamble checked here.
 * <p>
 * WebAssembly 모듈의 버전 1 바이너리 헤더를 판별한다.
 * 이 클래스가 검사하는 헤더는 WebAssembly Core §5.5.16에서 정의한다.
 */
public final class WasmModuleHeader {
    /** Number of bytes before the first section. / 첫 섹션 앞의 바이트 수. */
    public static final int LENGTH = 8;

    /** Prevents construction of the header utility. / 헤더 유틸리티의 인스턴스 생성을 막는다. */
    private WasmModuleHeader() {
    }

    /**
     * Checks the magic bytes and little-endian format version at the start of the input. The caller must validate the sections separately.
     * 입력 앞부분의 식별 바이트와 리틀 엔디언 형식 버전을 확인한다. 호출하는 쪽에서 섹션을 별도로 검증해야 한다.
     *
     * @param input bytes beginning with the module preamble / 모듈 헤더에서 시작하는 바이트
     * @return true for a complete version-one preamble / 완전한 버전 1 헤더이면 true
     */
    public static boolean hasVersionOne(byte[] input) {
        return input != null && input.length >= LENGTH
                && input[0] == 0 && input[1] == 'a' && input[2] == 's' && input[3] == 'm'
                && input[4] == 1 && input[5] == 0 && input[6] == 0 && input[7] == 0;
    }
}
