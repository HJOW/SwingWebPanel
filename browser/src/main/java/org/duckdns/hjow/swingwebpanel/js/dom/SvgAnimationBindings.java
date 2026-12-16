package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.SvgTimeline;
import org.duckdns.hjow.swingwebpanel.dom.SvgTimeEvent;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgAnimationTime;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgAnimationInterval;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Exposes the SVG fragment clock and SMIL animation timing queries. / SVG 프래그먼트 시계와 SMIL 애니메이션 시간 조회를 공개한다. */
final class SvgAnimationBindings {
    /** Native bridge for timed element target wrappers and errors. / 시간 지정 요소의 대상 래퍼 및 오류용 네이티브 브리지. */
    private final DomBridge bridge;
    /** Host used to request a fresh presentation after a seek. / 탐색 뒤 새 표현을 요청하는 호스트. */
    private final HostEnvironment environment;

    /** Uses the realm's DOM interfaces and the page's painting hooks. / 렐름의 DOM 인터페이스와 페이지 그리기 훅을 사용한다. */
    SvgAnimationBindings(DomBridge bridge, HostEnvironment environment) {
        this.bridge = bridge;
        this.environment = environment;
    }

    /** Installs the viewport clock and animation-element's timing accessors. / 뷰포트 시계와 애니메이션 요소의 시간 접근자를 설치한다. */
    void install(JsObject root) {
        JsRealm realm = bridge.getRealm();
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Identifies the SVG event prototype before the generic Event interface. / 일반 Event보다 SVG 이벤트 프로토타입을 먼저 식별한다. */
            public String classify(Object target) {
                return target instanceof SvgTimeEvent ? "TimeEvent" : null;
            }
        });
        bridge.defineInterface("TimeEvent", "Event", SvgTimeEvent.class, new String[] {"a:view", "a:detail", "m:initTimeEvent(String,Object,int)"});
        realm.method(root, "pauseAnimations", 0, new ClockControl(true));
        realm.method(root, "unpauseAnimations", 0, new ClockControl(false));
        realm.method(root, "animationsPaused", 0, new NativeFunction.Call() {
            /** Returns the SVG fragment's pause state. / SVG 프래그먼트의 정지 상태를 반환한다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                return Js.bool(SvgAnimationTime.timeline(SvgDomBindings.requireElement(receiver, true)).isPaused());
            }
        });
        realm.method(root, "getCurrentTime", 0, new CurrentTime(true));
        realm.method(root, "setCurrentTime", 1, new NativeFunction.Call() {
            /** Seeks to a finite time and refreshes the viewport. / 유한한 시각으로 탐색하고 뷰포트를 갱신한다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                Element svg = SvgDomBindings.requireElement(receiver, true);
                float seconds = (float) Ops.toNumber(Js.arg(args, 0));
                if (Float.isInfinite(seconds) || Float.isNaN(seconds)) {
                    throw JsException.typeError("SVG timeline time must be finite");
                }
                SvgAnimationTime.timeline(svg).seek(seconds);
                repaint(svg);
                return Js.UNDEFINED;
            }
        });
        JsObject animation = bridge.getInterface("SVGAnimationElement").getPrototype();
        for (String name : new String[] {"begin", "repeat", "end"}) { // SVG의 짧은 핸들러 이름을 TimeEvent 유형과 연결한다.
            bridge.getEventHandlers().defineNamed(animation, Element.class, "on" + name, SvgAnimationTime.handlerType(name));
        }
        realm.method(animation, "getCurrentTime", 0, new CurrentTime(false));
        realm.method(animation, "getStartTime", 0, new NativeFunction.Call() {
            /** Returns the resolved static interval start, when present. / 정적 구간 시작을 구할 수 있으면 반환한다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                Element element = animation(receiver);
                double start = SvgAnimationInterval.currentStart(element);
                if (Double.isInfinite(start) || !element.isConnected() || target(element) == null) {
                    throw bridge.domError(DomException.invalidState("The SVG animation has no current interval"));
                }
                return Js.num((float) start);
            }
        });
        realm.method(animation, "getSimpleDuration", 0, new NativeFunction.Call() {
            /** Returns the defined simple duration or raises the SVG DOM error. / 지정한 단순 지속 시간을 반환하거나 SVG DOM 오류를 내보낸다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                double duration = SvgAnimationTime.duration(animation(receiver).getAttributeNS(null, "dur"));
                if (Double.isInfinite(duration)) {
                    throw bridge.domError(DomException.notSupported("The SVG animation duration is indefinite"));
                }
                return Js.num((float) duration);
            }
        });
        animation.defineAccessor("targetElement", realm.newFunction("get targetElement", 0, new NativeFunction.Call() {
            /** Returns the local SVG target or null. / 로컬 SVG 대상 또는 null을 반환한다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                return bridge.toJs(target(animation(receiver)));
            }
        }), null, true, true);
        realm.method(animation, "beginElement", 0, new InstanceControl(true, false));
        realm.method(animation, "beginElementAt", 1, new InstanceControl(true, true));
        realm.method(animation, "endElement", 0, new InstanceControl(false, false));
        realm.method(animation, "endElementAt", 1, new InstanceControl(false, true));
    }

    /** Adds a scripted begin or end instance time. / 스크립트 시작 또는 종료 인스턴스 시각을 추가한다. */
    private final class InstanceControl implements NativeFunction.Call {
        /** Whether to add a begin time. / 시작 시각을 추가하는지 여부. */
        private final boolean begin;
        /** Whether the method accepts an offset argument. / 메서드가 오프셋 인수를 받는지 여부. */
        private final boolean takesOffset;

        /** Chooses the begin/end and immediate/offset variant. / 시작·끝 및 즉시·오프셋 변형을 선택한다. */
        InstanceControl(boolean begin, boolean takesOffset) {
            this.begin = begin;
            this.takesOffset = takesOffset;
        }

        /** Adds the appropriate instance time and refreshes the SVG. / 해당 인스턴스 시간을 추가하고 SVG를 갱신한다. */
        public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
            Element element = animation(receiver);
            float offset = takesOffset ? (float) Ops.toNumber(Js.arg(args, 0)) : 0;
            if (Float.isNaN(offset) || Float.isInfinite(offset)) {
                throw JsException.typeError("SVG instance offset must be finite");
            }
            SvgTimeline clock = SvgAnimationTime.timeline(element);
            if (clock != null && element.isConnected()) {
                clock.addInstanceTime(element, offset, begin);
                repaint(element);
            }
            return Js.UNDEFINED;
        }
    }

    /** Responds to root-level pause and resume operations. / 루트의 정지 및 재개 연산을 처리한다. */
    private final class ClockControl implements NativeFunction.Call {
        /** Whether this operation pauses the clock. / 이 연산으로 시계를 정지하는지 여부. */
        private final boolean pause;

        /** Chooses pause or resume. / 정지 또는 재개를 선택한다. */
        ClockControl(boolean pause) {
            this.pause = pause;
        }

        /** Updates the selected root's presentation clock. / 선택한 루트의 표현 시계를 갱신한다. */
        public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
            Element svg = SvgDomBindings.requireElement(receiver, true);
            SvgTimeline clock = SvgAnimationTime.timeline(svg);
            if (pause) {
                clock.pause();
            } else {
                clock.resume();
            }
            repaint(svg);
            return Js.UNDEFINED;
        }
    }

    /** Reads a time from either viewport or animation element. / 뷰포트 또는 애니메이션 요소의 시간을 읽는다. */
    private static final class CurrentTime implements NativeFunction.Call {
        /** Whether the receiver must be an SVG viewport. / 수신자가 SVG 뷰포트여야 하는지 여부. */
        private final boolean viewport;

        /** Chooses the receiver type. / 수신자 유형을 선택한다. */
        CurrentTime(boolean viewport) {
            this.viewport = viewport;
        }

        /** Returns the receiver's time container position. / 수신자 시간 컨테이너의 위치를 반환한다. */
        public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
            Element svg = viewport ? SvgDomBindings.requireElement(receiver, true) : animation(receiver);
            SvgTimeline clock = SvgAnimationTime.timeline(svg);
            return Js.num(clock == null ? 0 : (float) clock.currentTime());
        }
    }

    /** Requests a rendering update when there is a live page host. / 실시간 페이지 호스트가 있을 때 그리기 갱신을 요청한다. */
    private void repaint(Element svg) {
        if (environment != null && svg.isConnected()) {
            environment.canvasChanged(svg);
        }
    }

    /** Checks that the native receiver is one of the SVG animation elements. / 네이티브 수신자가 SVG 애니메이션 요소인지 확인한다. */
    private static Element animation(JsValue value) {
        return SvgElementReflections.require(value, "animate", "set", "animateMotion", "animateColor", "animateTransform");
    }

    /** Resolves the local href or the parent of an animation element. / 애니메이션 요소의 로컬 href 또는 부모를 구한다. */
    private static Element target(Element animation) {
        String href = animation.getAttributeNS(null, "href");
        if (href == null) {
            href = animation.getAttributeNS("http://www.w3.org/1999/xlink", "href");
        }
        Element element = href == null ? animation.getParentElement() : null;
        if (href != null && href.startsWith("#") && animation.isConnected() && animation.getOwnerDocument() != null) {
            element = animation.getOwnerDocument().getElementById(UrlUtil.percentDecode(href.substring(1)));
        }
        return element != null && Namespaces.SVG.equals(element.getNamespaceURI()) ? element : null;
    }
}
