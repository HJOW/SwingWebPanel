package org.duckdns.hjow.swingwebpanel.wasm.js;

import java.math.BigInteger;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsBigInt;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsNumber;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/**
 * Conversions between JavaScript values and WebAssembly values
 * (WebAssembly JS Interface §5.6). {@code i32} uses the JavaScript ToInt32
 * wrapping, {@code i64} requires a BigInt, {@code f32} rounds once to binary32,
 * {@code f64} keeps every double bit, and references pass the host value
 * through unchanged.
 * <p>
 * JavaScript 값과 WebAssembly 값의 변환(WebAssembly JS Interface §5.6)이다.
 * {@code i32} 는 JavaScript ToInt32 순환을, {@code i64} 는 BigInt 를 요구하고,
 * {@code f32} 는 binary32 로 한 번 반올림하며, {@code f64} 는 모든 double 비트를
 * 보존하고, 참조는 호스트 값을 그대로 전달한다.
 */
public final class WasmValueConversions {

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmValueConversions() {
    }

    /**
     * Converts a JS value to a WebAssembly value of the given type.
     * JS 값을 주어진 타입의 WebAssembly 값으로 바꾼다.
     *
     * @param value JS value / JS 값
     * @param type  target type / 대상 타입
     * @param agent agent owning the reference wrappers, or null / 참조 래퍼를 소유한 에이전트 또는 null
     * @return WebAssembly value / WebAssembly 값
     */
    public static WasmValue toWasm(JsValue value, ValueType type, WasmAgent agent) {
        if (type == ValueType.I32) {
            return WasmValue.i32(org.duckdns.hjow.swingwebpanel.js.Ops.toInt32(value));
        }
        if (type == ValueType.I64) {
            if (!(value instanceof JsBigInt)) {
                throw JsException.typeError("Cannot convert a value to i64 without a BigInt");
            }
            return WasmValue.i64(((JsBigInt) value).getValue().longValue());
        }
        if (type == ValueType.V128) {
            if (!(value instanceof JsBigInt)) {
                throw JsException.typeError("Cannot convert a value to v128 without a BigInt");
            }
            java.math.BigInteger bits = ((JsBigInt) value).getValue();
            return WasmValue.v128(bits.longValue(), bits.shiftRight(64).longValue());
        }
        if (type == ValueType.F32) {
            return WasmValue.f32(Float.floatToRawIntBits(
                    (float) org.duckdns.hjow.swingwebpanel.js.Ops.toNumber(value)));
        }
        if (type == ValueType.F64) {
            return WasmValue.f64(Double.doubleToRawLongBits(
                    org.duckdns.hjow.swingwebpanel.js.Ops.toNumber(value)));
        }
        if (type == ValueType.EXTERNREF) {
            return WasmValue.externref(value);
        }
        if (type == ValueType.FUNCREF) {
            if (value.isNull()) {
                return WasmValue.funcref(null);
            }
            FunctionInstance function = value instanceof JsObject && agent != null
                    ? agent.functionOf((JsObject) value) : null;
            if (function == null) {
                throw JsException.typeError("A function reference can only be converted from a WebAssembly function");
            }
            return WasmValue.funcref(function);
        }
        throw JsException.typeError("Unsupported value type " + type);
    }

    /**
     * Converts a WebAssembly value back to a JS value.
     * WebAssembly 값을 JS 값으로 되돌린다.
     *
     * @param value WebAssembly value / WebAssembly 값
     * @param agent agent owning the reference wrappers, or null / 참조 래퍼를 소유한 에이전트 또는 null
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
        if (type == ValueType.V128) {
            java.math.BigInteger bits = unsigned(value.getHigh()).shiftLeft(64).or(unsigned(value.getLow()));
            return JsBigInt.of(bits);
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
            if (reference == null) {
                return Js.NULL;
            }
            if (agent == null) {
                throw JsException.typeError("No agent for function reference wrappers");
            }
            return agent.wrapFunction((FunctionInstance) reference);
        }
        throw JsException.typeError("Unsupported value type " + type);
    }

    /**
     * Converts a long to an unsigned BigInteger.
     * long 을 부호 없는 BigInteger 로 바꾼다.
     *
     * @param value bits / 비트
     * @return non-negative value / 음이 아닌 값
     */
    private static java.math.BigInteger unsigned(long value) {
        return java.math.BigInteger.valueOf(value >>> 32).shiftLeft(32)
                .or(java.math.BigInteger.valueOf(value & 0xffffffffL));
    }
}
