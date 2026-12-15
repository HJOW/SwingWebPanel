package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.awt.geom.Area;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;

/** Holds the interactive shapes of a canvas bitmap. / 캔버스 비트맵의 상호작용 영역을 보관한다. */
final class HitRegions {
    /** Nonoverlapping regions after cutting away newly covered or cleared pixels. / 새로 덮이거나 지운 화소를 빼고 남은 겹치지 않는 영역. */
    private final List<Region> regions = new ArrayList<Region>();

    /** Installs a clipped shape, replacing older matches by ID or control. / 클리핑된 영역을 등록하고 같은 ID 또는 컨트롤의 이전 영역을 교체한다. */
    void add(Area area, String id, Element control) {
        if ((id.isEmpty() && control == null) || area.isEmpty()) {
            throw DomException.notSupported("A hit region needs an ID or control and visible pixels");
        }
        Iterator<Region> iterator = regions.iterator();
        while (iterator.hasNext()) { // 같은 ID나 컨트롤을 교체하고 앞 영역의 겹친 부분은 되살아나지 않도록 지운다.
            Region previous = iterator.next();
            if ((!id.isEmpty() && id.equals(previous.id)) || (control != null && control == previous.control.get())) {
                iterator.remove();
            } else {
                previous.area.subtract(area);
                if (previous.area.isEmpty()) {
                    iterator.remove();
                }
            }
        }
        regions.add(new Region(area, id, control));
    }

    /** Removes one case-sensitive ID. / 대소문자를 구분하는 ID 하나를 제거한다. */
    void remove(String id) {
        if (id.isEmpty()) {
            return;
        }
        Iterator<Region> iterator = regions.iterator();
        while (iterator.hasNext()) { // ID는 고유하므로 첫 일치만 제거한다.
            if (id.equals(iterator.next().id)) {
                iterator.remove();
                return;
            }
        }
    }

    /** Subtracts the cleared rectangle from each affected region. / 영향을 받는 각 영역에서 지운 사각형을 뺀다. */
    void erase(Area area) {
        Iterator<Region> iterator = regions.iterator();
        while (iterator.hasNext()) { // 사각형을 빼고 비게 된 영역을 목록에서 지운다.
            Area shape = iterator.next().area;
            shape.subtract(area);
            if (shape.isEmpty()) {
                iterator.remove();
            }
        }
    }

    /** Finds the ID for a point in bitmap coordinates. / 비트맵 좌표의 점에 해당하는 ID를 찾는다. */
    String at(double x, double y) {
        for (Region region : regions) { // 서로 겹치지 않는 영역에서 점을 포함하는 것을 찾는다.
            if (region.area.contains(x, y)) {
                return region.id.isEmpty() ? null : region.id;
            }
        }
        return null;
    }

    /** Records one installed shape and its identity. / 등록한 형상과 식별자를 보관한다. */
    private static final class Region {
        /** Portion of the bitmap the region currently occupies. / 현재 영역이 차지하는 비트맵 부분. */
        final Area area;
        /** Case-sensitive identifier, empty for a control-only region. / 대소문자를 구분하는 식별자. 컨트롤만 있으면 비어 있다. */
        final String id;
        /** Optional control, weak so a surface cannot keep its canvas alive through a child. / 선택 컨트롤. 표면이 자식을 통해 캔버스를 살려두지 않게 약한 참조로 둔다. */
        final WeakReference<Element> control;

        /** Captures the region and its associated identities. / 영역과 관련 식별자를 보관한다. */
        Region(Area area, String id, Element control) {
            this.area = area;
            this.id = id;
            this.control = new WeakReference<Element>(control);
        }
    }
}
