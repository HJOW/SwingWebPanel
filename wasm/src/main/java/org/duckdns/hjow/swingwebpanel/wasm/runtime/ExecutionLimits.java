package org.duckdns.hjow.swingwebpanel.wasm.runtime;

/**
 * Bounds for one interpreter invocation (Core §4.2.14, JS API §6.1·7):
 * maximum call depth and instruction budget. The values are implementation
 * limits, not part of the WebAssembly semantics.
 * <p>
 * 해석기 호출 한 번의 한도(Core §4.2.14, JS API §6.1·7)이다. 최대 호출 깊이와
 * 명령 예산을 담는다. 이 값들은 구현 한도이며 WebAssembly 의미의 일부가 아니다.
 */
public final class ExecutionLimits {
    /** Default limits: depth 1000 and ten million instructions. / 기본 한도: 깊이 1000, 명령 천만 개. */
    public static final ExecutionLimits DEFAULT = new ExecutionLimits(1000, 10000000L);

    /** Maximum nested calls. / 최대 중첩 호출 수. */
    private final int maxCallDepth;

    /** Maximum executed instructions. / 최대 실행 명령 수. */
    private final long maxSteps;

    /**
     * Creates limits.
     * 한도를 만든다.
     *
     * @param maxCallDepth maximum call depth / 최대 호출 깊이
     * @param maxSteps maximum instructions / 최대 명령 수
     */
    public ExecutionLimits(int maxCallDepth, long maxSteps) {
        if (maxCallDepth < 1 || maxSteps < 1) {
            throw new IllegalArgumentException("Limits must be positive");
        }
        this.maxCallDepth = maxCallDepth;
        this.maxSteps = maxSteps;
    }

    /**
     * Returns the maximum call depth.
     * 최대 호출 깊이를 반환한다.
     *
     * @return depth / 깊이
     */
    public int getMaxCallDepth() {
        return maxCallDepth;
    }

    /**
     * Returns the maximum instruction count.
     * 최대 명령 수를 반환한다.
     *
     * @return instruction budget / 명령 예산
     */
    public long getMaxSteps() {
        return maxSteps;
    }
}
