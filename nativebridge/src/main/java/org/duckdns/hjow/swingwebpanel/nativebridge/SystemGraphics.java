package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.lang.ref.WeakReference;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import org.duckdns.hjow.swingwebpanel.NativeBridgeProvider;

/** Serializes each isolated hardware context on its owning thread.
 * 독립 하드웨어 컨텍스트의 호출을 각각 소유 스레드에서 직렬화한다. */
final class SystemGraphics implements NativeBridgeProvider.Reclaimable {
    /** Maximum simultaneous workers. / 동시 소유 스레드 한도다. */
    private static final int MAX_CONTEXTS = 16;
    /** Combined drawing buffer budget. / 그리기 버퍼의 합계 한도다. */
    private static final int MAX_PIXELS = 33554432;
    /** Contexts including those draining before shutdown. / 종료 대기 중인 컨텍스트를 포함한다. */
    private static int contexts;
    /** Reserved pixels. / 예약한 화소 수다. */
    private static int pixels;
    /** Owner of the thread-local native context. / 스레드 전용 컨텍스트의 소유자다. */
    private final Owner owner = new Owner(this);

    /** Keeps an idle context alive only while its surface is reachable.
     * 표면을 참조할 수 있는 동안만 유휴 컨텍스트를 유지한다. */
    private static final class Owner extends Thread {
        /** Weak handle for detached canvases. / 분리된 캔버스를 위한 약한 참조다. */
        private final WeakReference<SystemGraphics> surface;
        /** Pending operation, at most one per context. / 컨텍스트마다 하나까지 허용하는 대기 작업이다. */
        private FutureTask<Boolean> pending;
        /** Shutdown request. / 종료 요청이다. */
        private boolean closed;
        /** Reserved area including the target being resized. / 크기를 바꾸는 대상을 포함한 예약 면적이다. */
        private int area;

        /** Prepares the owner. / 소유자를 준비한다.
         * @param graphics surface / 표면 */
        Owner(SystemGraphics graphics) {
            super("swingwebpanel-gpu");
            surface = new WeakReference<SystemGraphics>(graphics);
            setDaemon(true);
        }

        /** Wakes an idle owner without interrupting a driver call.
         * 드라이버 호출을 중단하지 않고 유휴 소유자를 깨운다. */
        synchronized void finish() {
            closed = true;
            notifyAll();
        }

        /** Waits for work, disposal or collection. / 작업이나 폐기, 수거를 기다린다.
         * @return next task or null / 다음 작업 또는 null
         * @throws InterruptedException on external cancellation / 외부 중단 시 */
        private synchronized FutureTask<Boolean> take() throws InterruptedException {
            // 명시적으로 폐기하지 않은 분리 표면도 주기적으로 확인한다.
            while (pending == null && !closed && surface.get() != null) wait(1000L);
            FutureTask<Boolean> task = pending;
            pending = null;
            return task;
        }

        /** Runs commands and always destroys the native context on this thread.
         * 명령을 처리하며 항상 같은 스레드에서 네이티브 컨텍스트를 해제한다. */
        public void run() {
            try {
                // 호출자에게 결과를 전달한 다음 작업 참조를 놓는다.
                for (;;) {
                    FutureTask<Boolean> command = take();
                    if (command == null) break;
                    command.run();
                    command = null;
                }
            } catch (InterruptedException interrupted) {
                interrupt();
            } finally {
                synchronized (this) {
                    closed = true;
                    if (pending != null) pending.cancel(false);
                    pending = null;
                }
                try {
                    NativeBridgeLoader.gpuClose();
                } finally {
                    release(this);
                }
            }
        }
    }

    /** Creates an unstarted surface. / 시작 전 표면을 만든다. */
    private SystemGraphics() { }

    /** Reserves a bounded target, counting an owner only once.
     * 소유자는 한 번만 집계하고 제한된 크기의 대상을 예약한다.
     * @param owner owning thread / 소유 스레드
     * @param w width / 너비
     * @param h height / 높이
     * @return true if reserved / 예약 성공 시 참 */
    private static synchronized boolean reserve(Owner owner, int w, int h) {
        long area = (long) w * h;
        if (w < 1 || h < 1 || area > 16777216 || pixels - owner.area + area > MAX_PIXELS) return false;
        if (owner.area == 0) {
            if (contexts >= MAX_CONTEXTS) return false;
            contexts++;
        }
        pixels += (int) area - owner.area;
        owner.area = (int) area;
        return true;
    }

    /** Returns the reservation after destruction. / 파기한 뒤 예약을 반환한다.
     * @param owner previous owner / 이전 소유자 */
    private static synchronized void release(Owner owner) {
        contexts--;
        pixels -= owner.area;
        owner.area = 0;
    }

    /** Releases a candidate chosen by the owning document on capacity exhaustion.
     * 한도를 소진한 경우 소유 문서가 선택한 후보를 해제한다.
     * @param width requested width / 요청 너비
     * @param height requested height / 요청 높이
     * @return true if retirement started / 종료를 시작한 경우 참 */
    public boolean retireFor(int width, int height) {
        long area = (long) width * height;
        if (width < 1 || height < 1 || area > 16777216 || java.awt.EventQueue.isDispatchThread()) return false;
        synchronized (SystemGraphics.class) {
            // 잘못된 크기나 일반 장치 오류 때문에 정상 컨텍스트를 종료하지 않는다.
            if (owner.area == 0 || contexts < MAX_CONTEXTS && pixels + area <= MAX_PIXELS) return false;
        }
        owner.finish();
        try {
            // 장치 소멸이 느려도 스크립트 스레드를 무기한 점유하지 않는다.
            owner.join(1500);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        return true;
    }

    /** Counts live or closing owners. / 사용 또는 종료 중인 소유자 수를 센다.
     * @return owner count / 소유자 수 */
    static synchronized int count() { return contexts; }

    /** Opens a device and verifies its initial pixel. / 장치를 열고 초기 화소를 확인한다.
     * @param major ES version / ES 버전
     * @param w width / 너비
     * @param h height / 높이
     * @return initialized surface or null / 초기화한 표면 또는 null */
    static SystemGraphics open(final int major, final int w, final int h) {
        if (major != 2 && major != 3) return null;
        SystemGraphics result = new SystemGraphics();
        if (!reserve(result.owner, w, h)) return null;
        boolean started = false;
        boolean ready = false;
        try {
            result.owner.start();
            started = true;
            ready = result.invoke(new Callable<Boolean>() {
                public Boolean call() {
                    return NativeBridgeLoader.gpuOpen(major, w, h).startsWith("OK | ");
                }
            });
            return ready ? result : null;
        } finally {
            if (!started) release(result.owner);
            else if (!ready) result.close();
        }
    }

    /** Submits a single operation and retires the surface on device failure.
     * 작업 한 개를 보내고 장치 오류가 있으면 표면을 폐기한다.
     * @param command command on the owner / 소유자에서 처리할 명령
     * @return true on success / 성공 시 참 */
    private synchronized boolean invoke(Callable<Boolean> command) {
        FutureTask<Boolean> task = new FutureTask<Boolean>(command);
        synchronized (owner) {
            if (owner.closed || Thread.currentThread().isInterrupted()) return false;
            owner.pending = task;
            owner.notifyAll();
        }
        boolean interrupted = false;
        try {
            // 출력 배열을 소유자가 아직 쓰는 동안 호출자에게 돌려주지 않는다.
            for (;;) {
                try {
                    if (task.get().booleanValue() && !interrupted) return true;
                    break;
                } catch (InterruptedException ex) {
                    interrupted = true;
                }
            }
        } catch (ExecutionException ex) {
            // 잘못된 드라이버 연결은 이 컨텍스트만 종료한다.
        } catch (java.util.concurrent.CancellationException ex) {
            // 소유자의 종료와 경합했다.
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
        close();
        return false;
    }

    /** Clears the current region. / 현재 영역을 지운다.
     * @param r red / 빨강
     * @param g green / 초록
     * @param b blue / 파랑
     * @param a alpha / 알파
     * @return success / 성공 여부 */
    public boolean clear(final float r, final float g, final float b, final float a) {
        return invoke(new Callable<Boolean>() {
            public Boolean call() { return NativeBridgeLoader.gpuClear(r, g, b, a); }
        });
    }

    /** Sets the clipping rectangle. / 잘림 영역을 바꾼다.
     * @param enabled clipping flag / 잘림 여부
     * @param x left / 왼쪽
     * @param y bottom / 아래
     * @param w width / 너비
     * @param h height / 높이
     * @return success / 성공 여부 */
    public boolean scissor(final boolean enabled, final int x, final int y, final int w, final int h) {
        if (w < 0 || h < 0) return false;
        return invoke(new Callable<Boolean>() {
            public Boolean call() { return NativeBridgeLoader.gpuScissor(enabled, x, y, w, h); }
        });
    }

    /** Replaces and clears the drawing buffer. / 그리기 버퍼를 교체하고 초기화한다.
     * @param w width / 너비
     * @param h height / 높이
     * @return success / 성공 여부 */
    public boolean resize(final int w, final int h) {
        return invoke(new Callable<Boolean>() {
            public Boolean call() { return reserve(owner, w, h) && NativeBridgeLoader.gpuResize(w, h); }
        });
    }

    /** Copies a complete frame. / 화면 전체를 복사한다.
     * @param argb matching output / 같은 크기의 출력
     * @return success / 성공 여부 */
    public synchronized boolean read(final int[] argb) {
        if (argb == null || argb.length != owner.area) return false;
        return invoke(new Callable<Boolean>() {
            public Boolean call() { return NativeBridgeLoader.gpuRead(argb); }
        });
    }

    /** Executes one command while the hardware context is current. / 하드웨어 컨텍스트에서 한 명령을 실행한다.
     * @param operation command code / 명령 번호
     * @param values arguments and result / 인수와 결과
     * @param data optional binary input / 선택 바이너리 입력
     * @param text optional text / 선택 문자열
     * @return error or zero / 오류 또는 0 */
    public int command(final int operation, final int[] values, final byte[] data, final String text) {
        final int[] status = { -1 };
        boolean ok = invoke(new Callable<Boolean>() {
            /** Dispatches on the owner. / 소유자에서 실행한다. */
            public Boolean call() {
                status[0] = NativeBridgeLoader.gpuCommand(operation, values, data, text);
                return status[0] >= 0;
            }
        });
        return ok ? status[0] : -1;
    }

    /** Gets a driver diagnostic. / 드라이버 진단을 얻는다.
     * @param program true for programs / 프로그램이면 참
     * @param id object name / 객체 이름
     * @return diagnostic / 진단 */
    public String log(final boolean program, final int id) {
        final String[] result = { null };
        invoke(new Callable<Boolean>() {
            /** Reads on the owner. / 소유자에서 읽는다. */
            public Boolean call() {
                result[0] = NativeBridgeLoader.gpuLog(program, id);
                return result[0] != null;
            }
        });
        return result[0];
    }

    /** Requests asynchronous release. / 비동기 해제를 요청한다. */
    public void close() { owner.finish(); }
}
