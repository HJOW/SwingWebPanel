package org.duckdns.hjow.swingwebpanel.core;

/** Advances one marquee in CSS pixels using explicit frame times and content edges.
 * 명시한 프레임 시각과 콘텐츠 경계로 marquee 하나를 CSS 픽셀 단위로 진행한다. */
final class MarqueeMotion {
    /** Completion of a moving pass, used to schedule DOM events. / DOM 이벤트 예약에 쓰는 한 차례 이동의 완료 결과. */
    enum Boundary {
        /** No event at this frame. / 이 프레임에서 이벤트 없음. */
        NONE,
        /** A scrolling or sliding pass ended and can restart. / 스크롤 또는 슬라이드가 끝나 다시 시작할 수 있음. */
        RESTART,
        /** An alternating pass reached its turning point. / 번갈아 움직이는 콘텐츠가 반전점에 도달함. */
        BOUNCE,
        /** The configured finite loop count was reached. / 설정한 유한 반복 횟수에 도달함. */
        FINISH
    }

    /** The three legacy motion modes. / 이전 규격의 세 이동 모드. */
    private enum Mode {
        /** Starts outside and stops flush to the far edge. / 범위 밖에서 시작해 반대편 안쪽 경계에 끝난다. */
        SCROLL,
        /** Starts and ends outside the viewport on opposite sides. / 서로 반대쪽 표시 영역 밖에서 시작하고 끝난다. */
        SLIDE,
        /** Moves between flush edges, then reverses direction. / 양쪽 안쪽 경계를 오가며 방향을 반전한다. */
        ALTERNATE
    }

    /** Direction from the HTML attribute, with physical axes. / HTML 속성이 정한 물리 축의 이동 방향. */
    private enum Direction {
        /** Moves toward the left. / 왼쪽으로 움직인다. */
        LEFT(false, true),
        /** Moves toward the right. / 오른쪽으로 움직인다. */
        RIGHT(false, false),
        /** Moves toward the top. / 위쪽으로 움직인다. */
        UP(true, true),
        /** Moves toward the bottom. / 아래쪽으로 움직인다. */
        DOWN(true, false);

        /** Whether the physical axis is vertical. / 물리 축이 세로인지 여부. */
        final boolean vertical;
        /** Whether the base pass heads toward the physical start edge. / 기본 이동이 물리 시작 변을 향하는지 여부. */
        final boolean negative;

        /** Records the axis and base direction. / 축과 기본 방향을 기록한다.
         * @param vertical whether it uses the y axis / y축을 쓰는지 여부
         * @param negative whether it moves toward smaller coordinates / 작은 좌표 쪽으로 움직이는지 여부 */
        Direction(boolean vertical, boolean negative) {
            this.vertical = vertical;
            this.negative = negative;
        }
    }

    /** Sentinel deadline for an inactive marquee. / 비활성 marquee의 다음 시각을 뜻하는 값. */
    static final long NO_FRAME = Long.MAX_VALUE;
    /** Current motion mode. / 현재 이동 모드. */
    private Mode mode;
    /** Current physical direction. / 현재 물리 방향. */
    private Direction direction;
    /** Start translation of the base pass. / 기본 이동의 시작 이동량. */
    private double start;
    /** End translation of the base pass. / 기본 이동의 끝 이동량. */
    private double end;
    /** Current translation along the direction's axis. / 지정 축의 현재 이동량. */
    private double offset;
    /** Number of recorded passes for a finite loop count. / 유한 반복 횟수에서 기록한 이동 차례 수. */
    private long completed;
    /** Reverses the physical direction on alternating passes. / 번갈아 움직이는 차례의 물리 방향을 반전한다. */
    private boolean reverse;
    /** Whether a non-alternating pass should return to its start next frame. / 교대가 아닌 이동이 다음 프레임에 시작점으로 돌아갈지 여부. */
    private boolean restart;
    /** Whether any frame already sampled the configured geometry. / 설정한 치수의 프레임을 한 번 이상 계산했는지 여부. */
    private boolean started;
    /** Whether this track was running on the previous sample. / 이전 계산에서 트랙이 움직이고 있었는지 여부. */
    private boolean running;
    /** Time at which the last frame was applied. / 직전 프레임을 적용한 시각. */
    private long lastFrame;
    /** Deadline for the next frame or {@link #NO_FRAME}. / 다음 프레임 시각 또는 {@link #NO_FRAME}. */
    private long nextFrame = NO_FRAME;

    /** Creates a track with no geometry or pending timer. / 치수와 예약 타이머가 없는 트랙을 만든다. */
    MarqueeMotion() {
    }

    /** Tells which viewport axis the width and content measurement should use.
     * 표시 범위와 콘텐츠 치수를 잴 뷰포트 축을 알려 준다.
     * @param value raw marquee direction or null / 원래 marquee 방향 또는 null
     * @return true to measure vertically / 세로로 측정하면 true */
    static boolean isVertical(String value) {
        return parseDirection(value).vertical;
    }

    /** Installs the visible area and its contents' natural outer edges, relative to the content start.
     * 내용 시작점을 기준으로 표시 영역과 실제 콘텐츠 바깥 경계를 설치한다.
     * @param behavior behavior attribute or null / behavior 속성 또는 null
     * @param directionValue direction attribute or null / direction 속성 또는 null
     * @param viewport size of the visible area along the motion axis / 이동 축의 표시 영역 크기
     * @param leading lower coordinate of the unshifted contents / 이동 전 콘텐츠의 작은 경계 좌표
     * @param trailing higher coordinate of the unshifted contents / 이동 전 콘텐츠의 큰 경계 좌표 */
    void configure(String behavior, String directionValue, double viewport, double leading, double trailing) {
        Mode nextMode = "slide".equalsIgnoreCase(behavior) ? Mode.SLIDE : "alternate".equalsIgnoreCase(behavior) ? Mode.ALTERNATE : Mode.SCROLL;
        Direction nextDirection = parseDirection(directionValue);
        double oldFrom = from();
        double oldTo = to();
        // 동작이나 방향이 바뀌면 새 경계에서 시작한다. 크기만 바뀌면 현재 차례의 진행 비율을 보존한다.
        if (nextMode != mode || nextDirection != direction) {
            mode = nextMode;
            direction = nextDirection;
            reverse = false;
            restart = false;
            started = false;
            running = false;
            offset = 0;
            nextFrame = NO_FRAME;
        }
        double startEdge = direction.negative ? viewport : 0;
        double endEdge = direction.negative ? 0 : viewport;
        double front = direction.negative ? leading : trailing;
        double back = direction.negative ? trailing : leading;
        start = startEdge - (mode == Mode.ALTERNATE ? back : front);
        end = endEdge - (mode == Mode.SLIDE ? back : front);
        if (started && (oldFrom != from() || oldTo != to())) {
            double fraction = oldFrom == oldTo ? 0 : (offset - oldFrom) / (oldTo - oldFrom);
            offset = from() + Math.min(1, Math.max(0, fraction)) * (to() - from());
        }
    }

    /** Advances at most one frame and reports the boundary event when a finite pass ends.
     * 프레임을 최대 하나 진행하고 유한 반복의 한 차례가 끝나면 경계 이벤트를 반환한다.
     * @param now monotonic time in milliseconds / 단조 시계의 밀리초 시각
     * @param enabled whether the element is turned on / 요소가 켜져 있는지 여부
     * @param distance maximum CSS pixels per frame / 프레임당 최대 CSS 픽셀
     * @param interval effective frame interval in milliseconds / 실효 프레임 간격(밀리초)
     * @param loopCount finite number of passes or minus one / 유한 반복 횟수 또는 -1
     * @return boundary reached at this sample / 이 계산에서 도달한 경계 */
    Boundary advance(long now, boolean enabled, int distance, int interval, int loopCount) {
        if (!enabled || direction == null) {
            running = false;
            nextFrame = NO_FRAME;
            return Boundary.NONE;
        }
        // 최초 프레임은 시작 경계에 배치한다. 일시정지에서 이어 갈 때는 정지 중 경과 시간을 반영하지 않는다.
        if (!running) {
            if (!started || restart) {
                offset = from();
                restart = false;
                started = true;
            }
            running = true;
            lastFrame = now;
        }
        // 거리가 0이거나 양쪽 경계가 같으면 반복 예약으로 CPU를 소모하지 않는다.
        if (distance <= 0 || from() == to()) {
            nextFrame = NO_FRAME;
            return Boundary.NONE;
        }
        long frameLength = Math.max(1, interval);
        nextFrame = lastFrame + frameLength;
        if (now < nextFrame) {
            return Boundary.NONE;
        }
        // 늦게 표시된 경우도 한 프레임 거리만 이동한다.
        lastFrame = now;
        nextFrame = now + frameLength;
        if (restart) {
            offset = from();
            restart = false;
            return Boundary.NONE;
        }
        double target = to();
        offset = offset < target ? Math.min(target, offset + distance) : Math.max(target, offset - distance);
        return offset == target ? complete(loopCount) : Boundary.NONE;
    }

    /** Changes the pass direction or schedules its restart after reaching its end.
     * 끝에 도착하면 이동 방향을 바꾸거나 다시 시작하도록 예약한다.
     * @param loopCount finite limit or minus one / 유한 한도 또는 -1
     * @return the boundary event, if any / 경계 이벤트가 있으면 그 이벤트 */
    private Boundary complete(int loopCount) {
        if (mode == Mode.ALTERNATE) {
            reverse = !reverse;
        } else {
            restart = true;
        }
        // 무한 반복은 논리적인 반복 인덱스를 늘리거나 이벤트를 보내지 않는다.
        if (loopCount < 1) {
            return Boundary.NONE;
        }
        if (++completed >= loopCount) {
            running = false;
            nextFrame = NO_FRAME;
            return Boundary.FINISH;
        }
        return mode == Mode.ALTERNATE ? Boundary.BOUNCE : Boundary.RESTART;
    }

    /** Returns the horizontal shift. / 가로 이동량을 반환한다.
     * @return horizontal CSS pixels / 가로 CSS 픽셀 */
    double x() {
        return direction == null || direction.vertical ? 0 : offset;
    }

    /** Returns the vertical shift. / 세로 이동량을 반환한다.
     * @return vertical CSS pixels / 세로 CSS 픽셀 */
    double y() {
        return direction != null && direction.vertical ? offset : 0;
    }

    /** Returns the monotonic deadline of the next frame. / 다음 프레임의 단조 시계 시각을 반환한다.
     * @return time in milliseconds or {@link #NO_FRAME} / 밀리초 시각 또는 {@link #NO_FRAME} */
    long nextFrame() {
        return nextFrame;
    }

    /** Returns the starting translation of the current pass. / 현재 이동 차례의 시작 이동량을 반환한다.
     * @return translation / 이동량 */
    private double from() {
        return reverse ? end : start;
    }

    /** Returns the ending translation of the current pass. / 현재 이동 차례의 끝 이동량을 반환한다.
     * @return translation / 이동량 */
    private double to() {
        return reverse ? start : end;
    }

    /** Parses a physical direction with the legacy left default.
     * 이전 규격의 왼쪽 기본값을 사용해 물리 방향을 해석한다.
     * @param value raw direction attribute / 원래 방향 속성
     * @return physical direction / 물리 방향 */
    private static Direction parseDirection(String value) {
        if ("up".equalsIgnoreCase(value)) {
            return Direction.UP;
        }
        if ("down".equalsIgnoreCase(value)) {
            return Direction.DOWN;
        }
        return "right".equalsIgnoreCase(value) ? Direction.RIGHT : Direction.LEFT;
    }
}
