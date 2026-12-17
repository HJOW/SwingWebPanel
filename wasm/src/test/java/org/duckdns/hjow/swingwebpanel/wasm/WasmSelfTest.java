package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.wasm.binary.WasmModuleHeader;

/**
 * Runs the WebAssembly module's self-contained unit tests under JRE 6.
 * Each check throws {@link AssertionError}; the JVM exit code is the result.
 * <p>
 * JRE 6 에서 WebAssembly 모듈의 자체 단위 시험을 실행한다.
 * 각 검사는 {@link AssertionError} 를 던지며 JVM 종료 코드가 결과가 된다.
 */
public final class WasmSelfTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmSelfTest() {
    }

    /**
     * Runs every registered check.
     * Every registered check runs. Any failure aborts with AssertionError.
     * <p>
     * 등록된 모든 검사를 실행한다.
     * 검사가 실패하면 AssertionError 로 중단한다.
     *
     * @param args unused command arguments / 사용하지 않는 명령행 인수
     */
    public static void main(String[] args) {
        checkSampleModules();
        System.out.println("Wasm self tests OK");
    }

    /** Checks the shared sample bytes against their expected stages. / 공용 표본 바이트를 기대 단계와 대조한다. */
    static void checkSampleModules() {
        expectHeader("empty", WasmSampleModules.EMPTY_MODULE);
        expectHeader("const42", WasmSampleModules.CONST42_EXPORT_MODULE);
        expectHeader("truncated-header", WasmSampleModules.TRUNCATED_HEADER);

        // 빈 모듈은 헤더 뒤에 섹션이 없어야 한다.
        int emptyEnd = sectionsEnd(WasmSampleModules.EMPTY_MODULE);
        if (emptyEnd != WasmSampleModules.EMPTY_MODULE.length) {
            throw new AssertionError("Empty module has trailing bytes");
        }
        // 상수 42 모듈은 타입·함수·내보내기·코드 섹션이 정확히 이어져야 한다.
        int end = sectionsEnd(WasmSampleModules.CONST42_EXPORT_MODULE);
        if (end != WasmSampleModules.CONST42_EXPORT_MODULE.length) {
            throw new AssertionError("const42 module sections end at " + end
                    + ", length " + WasmSampleModules.CONST42_EXPORT_MODULE.length);
        }
        int[] ids = sectionIds(WasmSampleModules.CONST42_EXPORT_MODULE);
        if (ids.length != 4 || ids[0] != 1 || ids[1] != 3 || ids[2] != 7 || ids[3] != 10) {
            throw new AssertionError("const42 section order");
        }
    }

    /** Asserts that header recognition agrees with the expected stage. / 헤더 판별이 기대 단계와 같은지 확인한다. */
    private static void expectHeader(String name, byte[] bytes) {
        boolean recognized = WasmModuleHeader.hasVersionOne(bytes);
        boolean expected = WasmSampleModules.expectedStage(name) == WasmSampleModules.Stage.DECODE_OK;
        if (recognized != expected) {
            throw new AssertionError("Header result for " + name + " was " + recognized);
        }
    }

    /** Independent test-only section walker returning the end offset. / 섹션 끝 위치를 돌려주는 시험 전용 독립 순회기. */
    private static int sectionsEnd(byte[] module) {
        int[] cursor = { WasmModuleHeader.LENGTH };
        while (cursor[0] < module.length) {
            readU32(module, cursor);
            int size = readU32(module, cursor);
            if (size < 0 || cursor[0] + size > module.length) {
                throw new AssertionError("Section exceeds module");
            }
            cursor[0] += size;
        }
        return cursor[0];
    }

    /** Independent test-only section id list. / 시험 전용 독립 섹션 번호 목록. */
    private static int[] sectionIds(byte[] module) {
        int[] cursor = { WasmModuleHeader.LENGTH };
        int[] ids = new int[16];
        int count = 0;
        while (cursor[0] < module.length) {
            int id = readU32(module, cursor);
            int size = readU32(module, cursor);
            if (count < ids.length) {
                ids[count] = id;
            }
            count++;
            cursor[0] += size;
        }
        int[] result = new int[count];
        System.arraycopy(ids, 0, result, 0, count < ids.length ? count : ids.length);
        return result;
    }

    /** Independent test-only unsigned LEB128 reader. / 시험 전용 독립 unsigned LEB128 판독기. */
    private static int readU32(byte[] bytes, int[] cursor) {
        int result = 0;
        int shift = 0;
        while (true) {
            if (cursor[0] >= bytes.length) {
                throw new AssertionError("Truncated LEB128");
            }
            int b = bytes[cursor[0]++] & 0xff;
            result |= (b & 0x7f) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
            shift += 7;
        }
    }
}
