package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

import org.duckdns.hjow.swingwebpanel.dom.Node;

/** Local geometry of one addressable SVG text character. / 주소 가능한 SVG 텍스트 문자 하나의 로컬 기하 정보. */
public final class SvgTextMetric {
    /** Baseline start in user units. / 사용자 단위의 기준선 시작점. */
    public final Point2D start;
    /** Baseline end in user units. / 사용자 단위의 기준선 끝점. */
    public final Point2D end;
    /** Glyph cell bounds in user units. / 사용자 단위의 글리프 셀 경계. */
    public final Rectangle2D bounds;
    /** Shaped inline advance, including applicable spacing. / 해당 간격을 포함한 조판 인라인 진행 너비. */
    public final double advance;
    /** Additional gap after this addressable unit and before the next. / 이 주소 가능 단위와 다음 단위 사이의 추가 간격. */
    public final double gapAfter;
    /** Glyph orientation in degrees. / 도 단위의 글리프 방향. */
    public final double rotation;
    /** Whether this is the first addressable unit of its glyph. / 이 글리프의 첫 주소 가능 단위인지 여부. */
    public final boolean leading;
    /** Source DOM text node if this character was measured in a DOM snapshot. / DOM 스냅샷에서 측정한 문자의 원본 DOM 텍스트 노드. */
    public final Node source;
    /** UTF-16 offset of this character unit in its source node. / 원본 노드 내 이 문자 단위의 UTF-16 위치. */
    public final int sourceOffset;

    /** Records the character placement computed from the rendering layout. / 렌더링 배치에서 계산한 문자 위치를 보관한다. */
    SvgTextMetric(Point2D start, Point2D end, Rectangle2D bounds, double advance, double rotation, boolean leading, double gapAfter,
            Node source, int sourceOffset) {
        this.start = start;
        this.end = end;
        this.bounds = bounds;
        this.advance = advance;
        this.gapAfter = gapAfter;
        this.rotation = rotation;
        this.leading = leading;
        this.source = source;
        this.sourceOffset = sourceOffset;
    }
}
