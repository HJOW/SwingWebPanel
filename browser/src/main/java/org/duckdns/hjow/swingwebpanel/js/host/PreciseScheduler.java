package org.duckdns.hjow.swingwebpanel.js.host;

/**
 * A scheduler that also measures and waits in nanoseconds (plan item P67-05). {@link #now()} follows the system time, which moves in steps of
 * about 15.6 ms on some runtimes; animation frames need a finer clock to keep an even distance.
 * <p>
 * 나노초로도 재고 기다리는 스케줄러(계획 항목 P67-05). {@link #now()} 는 시스템 시각을 따르는데, 일부 런타임에서는 약 15.6 ms 단위로 움직인다.
 * 애니메이션 프레임의 간격을 고르게 하려면 더 세밀한 시계가 필요하다.
 */
public interface PreciseScheduler extends Scheduler {

    /**
     * Returns a monotonic time. Only differences are meaningful.
     * <p>
     * 줄어들지 않는 시각을 반환한다. 차이만 의미가 있다.
     *
     * @return nanoseconds / 나노초
     */
    long nanoTime();

    /**
     * Runs a task on the document thread after a delay.
     * <p>
     * 지연 뒤에 문서 스레드에서 작업을 실행한다.
     *
     * @param task       the task / 작업
     * @param delayNanos the delay in nanoseconds / 지연(나노초)
     * @return the handle / 핸들
     */
    Handle postNanos(Runnable task, long delayNanos);
}
