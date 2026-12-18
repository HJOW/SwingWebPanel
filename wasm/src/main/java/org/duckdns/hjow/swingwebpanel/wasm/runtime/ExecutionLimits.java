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

    /** Periodic host check or null. / 주기적인 호스트 검사 또는 null. */
    private final Monitor monitor;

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
        this(maxCallDepth, maxSteps, null);
    }

    /**
     * Creates limits with a host monitor that can abort long executions.
     * 오래 걸리는 실행을 중단할 수 있는 호스트 감시자를 가진 한도를 만든다.
     *
     * @param maxCallDepth maximum call depth / 최대 호출 깊이
     * @param maxSteps maximum instructions / 최대 명령 수
     * @param monitor periodic check, or null / 주기 검사. 없으면 null
     */
    public ExecutionLimits(int maxCallDepth, long maxSteps, Monitor monitor) {
        if (maxCallDepth < 1 || maxSteps < 1) {
            throw new IllegalArgumentException("Limits must be positive");
        }
        this.maxCallDepth = maxCallDepth;
        this.maxSteps = maxSteps;
        this.monitor = monitor;
    }

    /**
     * Host check run every few thousand instructions; it throws to abort the execution.
     * 수천 명령마다 실행하는 호스트 검사다. 실행을 중단하려면 예외를 던진다.
     */
    public interface Monitor {
        /** Throws when the execution must stop. / 실행을 멈춰야 하면 예외를 던진다. */
        void check();
    }

    /** Returns the host monitor. / 호스트 감시자를 반환한다.
     * @return monitor or null / 감시자 또는 null */
    public Monitor getMonitor() {
        return monitor;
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
