package org.duckdns.hjow.swingwebpanel.wasm;

/**
 * Small binary module inputs shared by the WebAssembly tests.
 * The expected processing stage of each input is kept next to its bytes so a
 * later decoder test can assert where an input stops.
 * <p>
 * WebAssembly 시험이 공용으로 쓰는 작은 바이너리 모듈 입력이다.
 * 각 입력의 기대 처리 단계를 바이트와 함께 보관하여, 뒤의 해석기 시험이
 * 어느 단계에서 멈추는지 확인할 수 있게 한다.
 */
public final class WasmSampleModules {
    /** Header-only module with no sections. / 섹션이 없는 헤더뿐인 모듈. */
    public static final byte[] EMPTY_MODULE = {
        0, 'a', 's', 'm', 1, 0, 0, 0
    };

    /**
     * Module exporting {@code answer} that returns {@code i32.const 42}.
     * Type, function, export and code sections are encoded by hand.
     * <p>
     * {@code answer} 를 내보내고 {@code i32.const 42} 를 반환하는 모듈이다.
     * 타입·함수·내보내기·코드 섹션을 직접 인코딩했다.
     */
    public static final byte[] CONST42_EXPORT_MODULE = {
        0, 'a', 's', 'm', 1, 0, 0, 0,
        // 타입 섹션: (func (result i32))
        1, 5, 1, 0x60, 0, 1, 0x7f,
        // 함수 섹션: 위 타입 하나
        3, 2, 1, 0,
        // 내보내기 섹션: "answer" 이름의 함수 0 (본문 10바이트)
        7, 10, 1, 6, 'a', 'n', 's', 'w', 'e', 'r', 0, 0,
        // 코드 섹션: locals 없음, i32.const 42, end
        10, 6, 1, 4, 0, 0x41, 42, 0x0b
    };

    /** Version-one header with the last byte missing. / 마지막 바이트가 빠진 버전 1 헤더. */
    public static final byte[] TRUNCATED_HEADER = {
        0, 'a', 's', 'm', 1, 0, 0
    };

    /** Expected processing stage of an input. / 입력의 기대 처리 단계. */
    public enum Stage {
        /** Binary decoding succeeds. / 바이너리 해석이 성공한다. */
        DECODE_OK,
        /** Binary decoding fails. / 바이너리 해석이 실패한다. */
        DECODE_FAIL
    }

    /** Prevents construction of the input holder. / 입력 보관자의 인스턴스 생성을 막는다. */
    private WasmSampleModules() {
    }

    /**
     * Returns the expected decoding stage of a named sample.
     * namedSample is one of {@code "empty"}, {@code "const42"} or {@code "truncated-header"}.
     * <p>
     * 이름이 붙은 표본의 기대 해석 단계를 반환한다.
     * 이름은 {@code "empty"}, {@code "const42"}, {@code "truncated-header"} 중 하나다.
     *
     * @param namedSample sample name / 표본 이름
     * @return expected stage / 기대 단계
     */
    public static Stage expectedStage(String namedSample) {
        if ("empty".equals(namedSample) || "const42".equals(namedSample)) {
            return Stage.DECODE_OK;
        }
        if ("truncated-header".equals(namedSample)) {
            return Stage.DECODE_FAIL;
        }
        throw new IllegalArgumentException("Unknown sample: " + namedSample);
    }
}
