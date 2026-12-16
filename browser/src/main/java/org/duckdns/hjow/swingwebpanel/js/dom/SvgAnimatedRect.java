package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.dom.DomRect;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.DomRectReadOnly;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/**
 * Two live rectangle views of one SVG viewBox attribute.
 * SVG viewBox 특성 하나를 나타내는 두 개의 실시간 사각형이다.
 */
final class SvgAnimatedRect {

    /** Missing or invalid rectangles have zero components. 없거나 잘못된 사각형의 각 성분은 0이다. */
    private static final double[] EMPTY = new double[4];
    /** The owner of the reflected attribute. 반영하는 특성의 소유 요소. */
    private final Element owner;
    /** Whether the base rectangle is part of a read-only view. / 기본 사각형이 읽기 전용 뷰에 속하는지 여부. */
    private final boolean readOnly;
    /** The latest parsed attribute text. 최근 해석한 특성 텍스트. */
    private String attribute;
    /** The latest parsed coordinates and dimensions. 최근 해석한 좌표와 크기. */
    private double[] values = EMPTY;
    /** Writable view. 쓰기 가능한 뷰. */
    private final DomRect base = new BaseRect();
    /** Read-only view, using the base value without animation. 애니메이션이 없을 때 기본값을 사용하는 읽기 전용 뷰. */
    private final DomRectReadOnly animated = new AnimatedRect();

    /**
     * Binds the rectangle pair to the element. 사각형 두 개를 요소에 연결한다.
     * @param owner SVG element with a viewBox / viewBox를 갖는 SVG 요소
     */
    SvgAnimatedRect(Element owner) {
        this(owner, false);
    }

    /** Binds the rectangle pair with the chosen write policy. / 지정한 쓰기 정책으로 사각형 두 개를 연결한다. */
    SvgAnimatedRect(Element owner, boolean readOnly) {
        this.owner = owner;
        this.readOnly = readOnly;
    }

    /**
     * Returns the live mutable base rectangle. 변경할 수 있는 실시간 기본 사각형을 반환한다.
     * @return base rectangle / 기본 사각형
     */
    public DomRect getBaseVal() {
        return base;
    }

    /**
     * Returns the live read-only rectangle. 실시간 읽기 전용 사각형을 반환한다.
     * @return animated rectangle / 애니메이션 사각형
     */
    public DomRectReadOnly getAnimVal() {
        return animated;
    }

    /**
     * Reads the current content attribute, parsing again only when it changed.
     * 현재 콘텐츠 특성을 읽고 바뀌었을 때 다시 해석한다.
     * @return cached component values / 캐시한 성분
     */
    private double[] components() {
        String text = owner.getAttributeNS(null, "viewBox");
        if (text == null ? attribute != null : !text.equals(attribute)) {
            attribute = text;
            double[] parsed = SvgImage.parseViewBoxValues(text);
            values = parsed == null ? EMPTY : parsed;
        }
        return values;
    }

    /**
     * Updates one coordinate and writes the four numbers back to the content attribute.
     * 좌표나 크기 하나를 갱신하고 숫자 네 개를 콘텐츠 특성에 쓴다.
     * @param index the changed component / 변경한 성분
     * @param value the new component value / 새 성분 값
     */
    private void write(int index, double value) {
        if (readOnly) {
            throw new DomException("NoModificationAllowedError", DomException.NO_MODIFICATION_ALLOWED_ERR, "Read-only SVG viewBox");
        }
        double[] current = components();
        StringBuilder text = new StringBuilder();
        // 입력한 성분 하나를 교체하고 나머지 성분은 그대로 직렬화한다.
        for (int i = 0; i < current.length; i++) {
            if (i != 0) {
                text.append(' ');
            }
            text.append(Ops.toString(Js.num(i == index ? value : current[i])));
        }
        owner.setAttributeNS(null, "viewBox", text.toString());
    }

    /** A rectangle whose getters and setters reflect the attribute. 접근자가 특성을 반영하는 사각형. */
    private final class BaseRect extends DomRect {
        /** Starts with coordinates supplied by the reflected attribute. 좌표는 연결된 특성에서 읽어 시작한다. */
        BaseRect() {
            super(0, 0, 0, 0);
        }

        /** Returns the live x coordinate. 현재 x 좌표를 반환한다. */
        @Override public double getX() { return components()[0]; }
        /** Returns the live y coordinate. 현재 y 좌표를 반환한다. */
        @Override public double getY() { return components()[1]; }
        /** Returns the live width. 현재 너비를 반환한다. */
        @Override public double getWidth() { return components()[2]; }
        /** Returns the live height. 현재 높이를 반환한다. */
        @Override public double getHeight() { return components()[3]; }
        /** Sets x by writing the attribute. 특성에 써서 x를 설정한다. */
        @Override public void setX(double value) { write(0, value); }
        /** Sets y by writing the attribute. 특성에 써서 y를 설정한다. */
        @Override public void setY(double value) { write(1, value); }
        /** Sets width by writing the attribute. 특성에 써서 너비를 설정한다. */
        @Override public void setWidth(double value) { write(2, value); }
        /** Sets height by writing the attribute. 특성에 써서 높이를 설정한다. */
        @Override public void setHeight(double value) { write(3, value); }
    }

    /** A read-only rectangle that sees the same content attribute. 같은 콘텐츠 특성을 읽는 읽기 전용 사각형. */
    private final class AnimatedRect extends DomRectReadOnly {
        /** Starts with coordinates supplied by the reflected attribute. 좌표는 연결된 특성에서 읽어 시작한다. */
        AnimatedRect() {
            super(0, 0, 0, 0);
        }

        /** Returns the live x coordinate. 현재 x 좌표를 반환한다. */
        @Override public double getX() { return components()[0]; }
        /** Returns the live y coordinate. 현재 y 좌표를 반환한다. */
        @Override public double getY() { return components()[1]; }
        /** Returns the live width. 현재 너비를 반환한다. */
        @Override public double getWidth() { return components()[2]; }
        /** Returns the live height. 현재 높이를 반환한다. */
        @Override public double getHeight() { return components()[3]; }
    }
}
