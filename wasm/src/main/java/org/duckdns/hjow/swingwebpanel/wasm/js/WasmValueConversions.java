package org.duckdns.hjow.swingwebpanel.wasm.js;

import java.math.BigInteger;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsBigInt;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsNumber;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/**
 * ToWebAssemblyValue and ToJSValue (WebAssembly JS Interface §5.6).
 * {@code i32} uses ToInt32, {@code i64} ToBigInt64, {@code f32} rounds once to
 * binary32 and {@code f64} keeps every bit; NaN inputs become the canonical
 * NaN; {@code externref} keeps the JavaScript value and {@code funcref} accepts
 * only Exported Functions and null. {@code v128} has no conversion.
 * <p>
 * ToWebAssemblyValue 와 ToJSValue(WebAssembly JS Interface §5.6)다. {@code i32} 는
 * ToInt32, {@code i64} 는 ToBigInt64, {@code f32} 는 binary32 로 한 번 반올림,
 * {@code f64} 는 모든 비트를 보존하며 NaN 입력은 정규 NaN 이 된다. {@code externref}
 * 는 JavaScript 값을 그대로 두고 {@code funcref} 는 Exported Function 과 null 만
 * 받는다. {@code v128} 은 변환이 없다.
 */
public final class WasmValueConversions {

    /** Canonical binary32 NaN bits. / binary32 정규 NaN 비트. */
    private static final int CANONICAL_F32 = 0x7fc00000;

    /** Canonical binary64 NaN bits. / binary64 정규 NaN 비트. */
    private static final long CANONICAL_F64 = 0x7ff8000000000000L;

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmValueConversions() {
    }

    /**
     * Converts a JS value to a WebAssembly value of the given type.
     * JS 값을 주어진 타입의 WebAssembly 값으로 바꾼다.
     *
     * @param value JS value / JS 값
     * @param type  target type / 대상 타입
     * @param agent agent of the realm / realm 의 에이전트
     * @return WebAssembly value / WebAssembly 값
     */
    public static WasmValue toWasm(JsValue value, ValueType type, WasmAgent agent) {
        if (type == ValueType.I32) {
            return WasmValue.i32(Ops.toInt32(value));
        }
        if (type == ValueType.I64) {
            return WasmValue.i64(Ops.toBigInt(value).longValue());
        }
        if (type == ValueType.F32) {
            double number = Ops.toNumber(value);
            return WasmValue.f32(Double.isNaN(number) ? CANONICAL_F32 : Float.floatToRawIntBits((float) number));
        }
        if (type == ValueType.F64) {
            double number = Ops.toNumber(value);
            return WasmValue.f64(Double.isNaN(number) ? CANONICAL_F64 : Double.doubleToRawLongBits(number));
        }
        if (type == ValueType.EXTERNREF) {
            return value.isNull() ? WasmValue.externref(null) : WasmValue.externref(value);
        }
        if (type == ValueType.FUNCREF) {
            if (value.isNull()) {
                return WasmValue.funcref(null);
            }
            if (value instanceof WasmExportedFunction) {
                return WasmValue.funcref(((WasmExportedFunction) value).getFunction());
            }
            throw JsException.typeError("A function reference must be null or a WebAssembly function");
        }
        throw JsException.typeError(type + " values cannot be converted from JavaScript");
    }

    /**
     * Converts a WebAssembly value back to a JS value.
     * WebAssembly 값을 JS 값으로 되돌린다.
     *
     * @param value WebAssembly value / WebAssembly 값
     * @param agent agent of the realm / realm 의 에이전트
     * @return JS value / JS 값
     */
    public static JsValue toJs(WasmValue value, WasmAgent agent) {
        ValueType type = value.getType();
        if (type == ValueType.I32) {
            return JsNumber.of(value.asI32());
        }
        if (type == ValueType.I64) {
            return JsBigInt.of(BigInteger.valueOf(value.asI64()));
        }
        if (type == ValueType.F32) {
            return JsNumber.of(value.asF32());
        }
        if (type == ValueType.F64) {
            return JsNumber.of(value.asF64());
        }
        if (type == ValueType.EXTERNREF) {
            Object reference = value.getReference();
            return reference == null ? Js.NULL : (JsValue) reference;
        }
        if (type == ValueType.FUNCREF) {
            Object reference = value.getReference();
            return reference == null ? Js.NULL : agent.wrapFunction((FunctionInstance) reference);
        }
        throw JsException.typeError(type + " values cannot be converted to JavaScript");
    }

    /** Returns DefaultValue of a type for constructors with a missing value. / 값이 없는 생성자에 쓰는 타입의 DefaultValue 를 반환한다.
     * @param type value type / 값 타입
     * @param agent agent / 에이전트
     * @return default value / 기본값 */
    static WasmValue defaultValue(ValueType type, WasmAgent agent) {
        if (type == ValueType.EXTERNREF) {
            return toWasm(Js.UNDEFINED, type, agent);
        }
        if (type == ValueType.FUNCREF) {
            return WasmValue.funcref(null);
        }
        if (type == ValueType.I32) {
            return WasmValue.i32(0);
        }
        if (type == ValueType.I64) {
            return WasmValue.i64(0);
        }
        if (type == ValueType.F32) {
            return WasmValue.f32(0);
        }
        return WasmValue.f64(0);
    }
}
