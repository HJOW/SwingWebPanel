package org.duckdns.hjow.swingwebpanel.wasm;

import java.math.BigInteger;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsBigInt;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsNumber;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmValueConversions;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/** Checks the JS to WebAssembly value conversions of the binding. / 바인딩의 JS↔WebAssembly 값 변환을 확인한다. */
public final class WasmValueConversionsTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmValueConversionsTest() {
    }

    /** Runs the conversion checks. / 변환 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        // i32 는 ToInt32 로 32비트에 감싼다.
        expectI32(4294967295.0d, -1);
        expectI32(4294967296.0d, 0);
        expectI32(1.9d, 1);
        expectI32(-1.5d, -1);
        expectI32(Double.NaN, 0);
        // i64 는 BigInt 만 받는다.
        if (WasmValueConversions.toWasm(JsBigInt.of(new BigInteger("18446744073709551615")), ValueType.I64).asI64() != -1L) {
            throw new AssertionError("Unsigned BigInt to i64");
        }
        expectTypeError(JsNumber.of(1));
        // f32 는 binary32 로 한 번 반올림한다.
        WasmValue f32 = WasmValueConversions.toWasm(JsNumber.of(1.1d), ValueType.F32);
        if (f32.asF32Bits() != Float.floatToRawIntBits(1.1f)) {
            throw new AssertionError("f32 rounding");
        }
        if (WasmValueConversions.toWasm(JsNumber.of(-0.0d), ValueType.F32).asF32Bits() != 0x80000000) {
            throw new AssertionError("f32 -0");
        }
        // f64 는 모든 비트를 보존한다.
        WasmValue f64 = WasmValueConversions.toWasm(JsNumber.of(-0.0d), ValueType.F64);
        if (f64.asF64Bits() != 0x8000000000000000L) {
            throw new AssertionError("f64 -0");
        }
        if (WasmValueConversions.toWasm(JsNumber.of(Double.NaN), ValueType.F64).getType() != ValueType.F64) {
            throw new AssertionError("f64 NaN");
        }
        // 참조는 같은 값을 그대로 전달한다.
        JsValue reference = JsString.of("host");
        WasmValue extern = WasmValueConversions.toWasm(reference, ValueType.EXTERNREF);
        if (WasmValueConversions.toJs(extern) != reference) {
            throw new AssertionError("externref identity");
        }
        if (WasmValueConversions.toJs(WasmValue.funcref(null)) != Js.NULL) {
            throw new AssertionError("null funcref");
        }
        // i64 결과는 BigInt 다.
        JsValue big = WasmValueConversions.toJs(WasmValue.i64(-1L));
        if (!(big instanceof JsBigInt) || ((JsBigInt) big).getValue().longValue() != -1L) {
            throw new AssertionError("i64 to BigInt");
        }
        System.out.println("WebAssembly value conversions OK");
    }

    /** Checks one i32 conversion from a JS number. / JS 숫자에서의 i32 변환 하나를 확인한다.
     * @param input JS number / JS 숫자
     * @param expected expected i32 / 기대 i32 */
    private static void expectI32(double input, int expected) {
        if (WasmValueConversions.toWasm(JsNumber.of(input), ValueType.I32).asI32() != expected) {
            throw new AssertionError("i32 conversion of " + input);
        }
    }

    /** Checks that a JS Number cannot become an i64. / JS Number 가 i64 가 될 수 없는지 확인한다.
     * @param input JS number / JS 숫자 */
    private static void expectTypeError(JsValue input) {
        try {
            WasmValueConversions.toWasm(input, ValueType.I64);
            throw new AssertionError("Number accepted for i64");
        } catch (JsException expected) {
            return;
        }
    }
}
