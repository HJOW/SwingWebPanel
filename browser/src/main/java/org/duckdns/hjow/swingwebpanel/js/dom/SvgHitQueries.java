package org.duckdns.hjow.swingwebpanel.js.dom;

import java.awt.geom.Rectangle2D;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.DomRect;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.StaticNodeList;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** Binds SVG rectangle hit detection to static node lists and boolean queries. / SVG 사각형 히트 감지를 정적 노드 목록과 논리값 질의에 연결한다. */
final class SvgHitQueries {
    /** Interface bridge for native node lists and DOM exceptions. / 네이티브 노드 목록과 DOM 예외를 위한 인터페이스 브리지. */
    private final DomBridge bridge;

    /** Uses the current realm's bridge. / 현재 렐름의 브리지를 사용한다. */
    SvgHitQueries(DomBridge bridge) {
        this.bridge = bridge;
    }

    /** Installs the four rectangle queries on SVGSVGElement. / SVGSVGElement에 사각형 질의 네 가지를 설치한다. */
    void install(JsObject prototype) {
        JsRealm realm = bridge.getRealm();
        realm.method(prototype, "getIntersectionList", 2, new Query(false, true));
        realm.method(prototype, "getEnclosureList", 2, new Query(true, true));
        realm.method(prototype, "checkIntersection", 2, new Query(false, false));
        realm.method(prototype, "checkEnclosure", 2, new Query(true, false));
    }

    /** A single rectangle query with fixed geometric predicate and result type. / 기하 판정과 결과 형식이 고정된 사각형 질의 하나. */
    private final class Query implements NativeFunction.Call {
        /** Whether the rectangle must enclose the shape. / 사각형이 도형 전체를 포함해야 하는지 여부. */
        private final boolean enclosure;
        /** Whether to return a list instead of testing a supplied element. / 지정 요소 검사 대신 목록을 반환하는지 여부. */
        private final boolean list;

        /** Selects one operation variant. / 연산 변형 하나를 선택한다. */
        Query(boolean enclosure, boolean list) {
            this.enclosure = enclosure;
            this.list = list;
        }

        /** Resolves geometry using the receiver's user coordinate system. / 수신자의 사용자 좌표계에서 기하를 구한다. */
        public JsValue call(JsRealm realm, JsValue self, JsValue[] arguments) {
            Element root = SvgDomBindings.requireElement(self, true);
            DomRect rect = (DomRect) DomBridge.targetOf(Js.arg(arguments, list ? 0 : 1), DomRect.class);
            if (rect == null) {
                throw JsException.typeError("An SVG rectangle is required");
            }
            JsValue candidate = Js.arg(arguments, list ? 1 : 0);
            Element reference = list && (candidate.isNull() || candidate.isUndefined()) ? null : SvgDomBindings.requireElement(candidate, false);
            if (!list && reference != root && !isDescendant(reference, root)) {
                return Js.FALSE;
            }
            Rectangle2D rectangle = new Rectangle2D.Double(rect.getLeft(), rect.getTop(), Math.abs(rect.getWidth()), Math.abs(rect.getHeight()));
            try {
                List<Element> matches = SvgImage.hitRegions(root, rectangle, enclosure);
                if (!list) {
                    int[] counts = new int[2];
                    count(reference, new HashSet<Element>(matches), counts);
                    return Js.bool(counts[0] > 0 && counts[0] == counts[1]);
                }
                if (reference != null) {
                    for (Iterator<Element> iterator = matches.iterator(); iterator.hasNext();) { // 기준 요소의 자손만 반환한다.
                        if (!isDescendant(iterator.next(), reference)) {
                            iterator.remove();
                        }
                    }
                }
                return bridge.toJs(new StaticNodeList(matches));
            } catch (MediaException failure) {
                throw bridge.domError(DomException.invalidState(failure.getMessage()));
            }
        }
    }

    /** Counts graphical leaves and the ones found by the query without recursing into definitions. / 정의 요소를 순회하지 않고 그래픽 잎과 질의에 맞는 잎을 센다. */
    private static void count(Element element, Set<Element> matches, int[] counts) {
        if (!Namespaces.SVG.equals(element.getNamespaceURI())) {
            return;
        }
        String name = element.getLocalName();
        if ("g".equals(name) || "svg".equals(name) || "a".equals(name)) {
            for (Element child = element.getFirstElementChild(); child != null; child = child.getNextElementSibling()) { // 포함 여부를 각 그래픽 잎에서 확인한다.
                count(child, matches, counts);
            }
        } else if (SvgDomBindings.isGraphics(name)) {
            counts[0]++;
            if (matches.contains(element)) {
                counts[1]++;
            }
        }
    }

    /** Checks strict ancestry in the real SVG document tree. / 실제 SVG 문서 트리에서 자기 자신을 제외한 조상을 확인한다. */
    private static boolean isDescendant(Element element, Element reference) {
        for (Element parent = element.getParentElement(); parent != null; parent = parent.getParentElement()) { // 요소에서 루트 방향으로 기준을 찾는다.
            if (parent == reference) {
                return true;
            }
        }
        return false;
    }
}
