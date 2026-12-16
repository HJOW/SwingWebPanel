package org.duckdns.hjow.swingwebpanel.dom;

/** An SVG animation timing event with its presentation view and repeat index. / 표현 뷰와 반복 번호가 있는 SVG 애니메이션 시간 이벤트. */
public final class SvgTimeEvent extends Event {
    /** The presentation window, or null. / 표현 창 또는 null. */
    private Object view;
    /** Repeat index for repeatEvent, otherwise zero. / repeatEvent에서 반복 번호이며 그 밖에는 0. */
    private int detail;

    /** Creates an uninitialized legacy event or one published by an SVG clock. / 초기화 전 레거시 이벤트 또는 SVG 시계에서 공개하는 이벤트를 만든다. */
    public SvgTimeEvent(String type, Object view, int detail) {
        super(type, false, false);
        this.view = view;
        this.detail = detail;
    }

    /** Returns the event's presentation window. / 이벤트의 표현 창을 반환한다. */
    public Object getView() {
        return view;
    }

    /** Returns the event's repeat index. / 이벤트의 반복 번호를 반환한다. */
    public int getDetail() {
        return detail;
    }

    /** Initializes a legacy SVG TimeEvent with no bubbling or cancellation. / 버블링과 취소가 없는 레거시 SVG TimeEvent를 초기화한다. */
    public void initTimeEvent(String type, Object view, int detail) {
        if (getEventPhase() != NONE) {
            return;
        }
        initEvent(type, false, false);
        this.view = view;
        this.detail = detail;
    }
}
