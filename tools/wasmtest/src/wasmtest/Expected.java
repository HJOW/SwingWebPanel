package wasmtest;

import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/**
 * One expected value of an {@code assert_return}: an exact value, a NaN class or
 * a vector of lane expectations.
 * {@code assert_return} 의 기대 값 하나이다: 정확한 값, NaN 분류, 또는 lane별
 * 기대의 벡터.
 */
public final class Expected {
    /** No NaN pattern. / NaN 패턴 없음. */
    private static final int NO_PATTERN = 0;

    /** Canonical NaN. / 정규 NaN. */
    private static final int CANONICAL = 1;

    /** Arithmetic NaN. / 산술 NaN. */
    private static final int ARITHMETIC = 2;

    /** NaN pattern or {@link #NO_PATTERN}. / NaN 패턴 또는 {@link #NO_PATTERN}. */
    private final int nanPattern;

    /** Exact scalar value or null. / 정확한 스칼라 값 또는 null. */
    private final WasmValue value;

    /** Lane expectations for a vector or null. / 벡터의 lane 기대 또는 null. */
    private final List<Expected> lanes;

    /** Lane width in bytes for a vector. / 벡터의 바이트 단위 lane 폭. */
    private final int laneWidth;

    /** Whether the vector lanes are floating point. / 벡터 lane 이 부동소수인지. */
    private final boolean floatLanes;

    /**
     * Creates an expectation.
     * 기대를 만든다.
     *
     * @param nanPattern NaN pattern
     * @param value exact value
     * @param lanes lane expectations
     * @param laneWidth lane width
     */
    private Expected(int nanPattern, WasmValue value, List<Expected> lanes, int laneWidth, boolean floatLanes) {
        this.nanPattern = nanPattern;
        this.value = value;
        this.lanes = lanes;
        this.laneWidth = laneWidth;
        this.floatLanes = floatLanes;
    }

    /**
     * Expects an exact value.
     * 정확한 값을 기대한다.
     *
     * @param value value / 값
     * @return expectation / 기대
     */
    public static Expected value(WasmValue value) {
        return new Expected(NO_PATTERN, value, null, 0, false);
    }

    /**
     * Expects a NaN class.
     * NaN 분류를 기대한다.
     *
     * @param pattern 1 canonical or 2 arithmetic / 1 정규 또는 2 산술
     * @return expectation / 기대
     */
    public static Expected nan(int pattern) {
        return new Expected(pattern, null, null, 0, false);
    }

    /**
     * Expects a vector lane by lane.
     * 벡터를 lane별로 기대한다.
     *
     * @param lanes lane expectations / lane 기대
     * @param laneWidth lane width in bytes / 바이트 단위 lane 폭
     * @return expectation / 기대
     */
    public static Expected vector(List<Expected> lanes, int laneWidth, boolean floatLanes) {
        return new Expected(NO_PATTERN, null, lanes, laneWidth, floatLanes);
    }

    /**
     * Describes the expectation for diagnostics.
     * 진단을 위해 기대를 문자열로 나타낸다.
     *
     * @return text / 문자열
     */
    public String toString() {
        if (lanes != null) {
            return "v128" + lanes;
        }
        if (nanPattern != NO_PATTERN) {
            return nanPattern == CANONICAL ? "nan:canonical" : "nan:arithmetic";
        }
        return String.valueOf(value);
    }

    /**
     * Checks an actual value against this expectation.
     * 실제 값을 이 기대와 대조한다.
     *
     * @param actual actual value / 실제 값
     * @return true on a match / 일치하면 true
     */
    public boolean matches(WasmValue actual) {
        if (lanes != null) {
            if (actual.getType() != ValueType.V128 || lanes.size() != 128 / (laneWidth * 8)) {
                return false;
            }
            // 모든 lane 을 꺼내 대응하는 기대값과 비교한다.
            for (int index = 0; index < lanes.size(); index++) {
                WasmValue lane = laneValue(actual, index);
                if (!lanes.get(index).matches(lane)) {
                    return false;
                }
            }
            return true;
        }
        if (nanPattern != NO_PATTERN) {
            return matchesNan(actual);
        }
        if (actual.getType().isReference() || value.getType().isReference()) {
            // 참조는 호스트 값의 동등성으로 비교한다.
            Object actualReference = actual.getReference();
            Object expectedReference = value.getReference();
            return actualReference == null ? expectedReference == null
                    : actualReference.equals(expectedReference);
        }
        return actual.equals(value);
    }

    /**
     * Extracts one lane of a vector as a scalar value.
     * 벡터의 lane 하나를 스칼라 값으로 꺼낸다.
     *
     * @param vector vector value / 벡터 값
     * @param lane lane index / lane 위치
     * @return lane value / lane 값
     */
    private WasmValue laneValue(WasmValue vector, int lane) {
        long low = vector.getLow();
        long high = vector.getHigh();
        if (laneWidth == 1) {
            int shift = (lane & 7) * 8;
            long half = lane < 8 ? low : high;
            return WasmValue.i32((int) ((half >>> shift) & 0xff));
        }
        if (laneWidth == 2) {
            int shift = (lane & 3) * 16;
            long half = lane < 4 ? low : high;
            return WasmValue.i32((int) ((half >>> shift) & 0xffff));
        }
        if (laneWidth == 4) {
            int shift = (lane & 1) * 32;
            long half = lane < 2 ? low : high;
            int bits = (int) (half >>> shift);
            return floatLanes ? WasmValue.f32(bits) : WasmValue.i32(bits);
        }
        long bits = lane == 0 ? low : high;
        return floatLanes ? WasmValue.f64(bits) : WasmValue.i64(bits);
    }

    /**
     * Checks a NaN class.
     * NaN 분류를 확인한다.
     *
     * @param actual actual value / 실제 값
     * @return true on a match / 일치하면 true
     */
    private boolean matchesNan(WasmValue actual) {
        long bits;
        if (actual.getType() == ValueType.F32) {
            bits = actual.asF32Bits() & 0xffffffffL;
            if (nanPattern == CANONICAL) {
                return (bits & 0x7fffffffL) == 0x7fc00000L;
            }
            // 산술 NaN 분류는 정규 NaN 도 받는다.
            return (bits & 0x7f800000L) == 0x7f800000L && (bits & 0x400000L) != 0;
        }
        if (actual.getType() == ValueType.F64) {
            bits = actual.asF64Bits();
            if (nanPattern == CANONICAL) {
                return (bits & 0x7fffffffffffffffL) == 0x7ff8000000000000L;
            }
            return (bits & 0x7ff0000000000000L) == 0x7ff0000000000000L
                    && (bits & 0x8000000000000L) != 0;
        }
        return false;
    }
}
