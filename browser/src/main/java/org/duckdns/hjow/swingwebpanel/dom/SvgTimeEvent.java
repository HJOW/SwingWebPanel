package org.duckdns.hjow.swingwebpanel.dom;

/** An SVG animation timing event with its presentation view and repeat index. / 표현 뷰와 반복 번호가 있는 SVG 애니메이션 시간 이벤트. */
public final class SvgTimeEvent extends Event {
    /** The presentation window, or null. / 표현 창 또는 null. */
    private Object view;
    /** Repeat index for repeatEvent, otherwise zero. / repeatEvent에서 반복 번호이며 그 밖에는 0. */
    private int detail;
    /** Presentation time of a trusted boundary, or NaN for a scripted event. / 신뢰 시간 경계의 표현 시각. 스크립트 이벤트는 NaN. */
    private final double presentationTime;

    /** Creates an uninitialized legacy event or one published by an SVG clock. / 초기화 전 레거시 이벤트 또는 SVG 시계에서 공개하는 이벤트를 만든다. */
    public SvgTimeEvent(String type, Object view, int detail) {
        this(type, view, detail, Double.NaN);
    }

    /** Creates a time event with a presentation time for syncbase dependencies. / 동기 기준 의존 관계에 쓸 표현 시각이 있는 시간 이벤트를 만든다. */
    public SvgTimeEvent(String type, Object view, int detail, double presentationTime) {
        super(type, false, false);
        this.view = view;
        this.detail = detail;
        this.presentationTime = presentationTime;
    }

    /** Returns the presentation time for synchronization within the fragment. / 프래그먼트 안에서 동기화에 사용하는 표현 시각을 반환한다. */
    public double getPresentationTime() {
        return presentationTime;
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
