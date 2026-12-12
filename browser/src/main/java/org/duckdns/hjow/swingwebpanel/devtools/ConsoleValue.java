package org.duckdns.hjow.swingwebpanel.devtools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.JsArray;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsType;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.ProxyObject;

/** Immutable console preview containing no live script objects. / 살아 있는 스크립트 객체를 담지 않는 불변 콘솔 미리보기. */
public final class ConsoleValue {
    /** Maximum depth expanded below the result. / 결과 아래로 펼치는 최대 깊이. */
    private static final int MAX_DEPTH = 2;
    /** Maximum properties displayed for one object. / 객체 하나에서 표시할 프로퍼티 최대 개수. */
    private static final int MAX_PROPERTIES = 50;
    /** Maximum preview entries across the result tree. / 결과 트리 전체 미리보기 항목의 최대 개수. */
    private static final int MAX_NODES = 250;
    /** Longest label retained per entry. / 각 항목에 보관할 레이블의 최대 길이. */
    private static final int MAX_LABEL = 1024;

    /** Value or property label. / 값 또는 프로퍼티 레이블. */
    public final String label;
    /** Available child properties. / 표시할 수 있는 하위 프로퍼티. */
    public final List<ConsoleValue> children;

    /** Creates the immutable result used by Swing. / Swing에서 쓰는 불변 결과를 만든다.
     * @param label displayed text / 표시 문구
     * @param children children of this node / 이 노드의 하위 항목 */
    private ConsoleValue(String label, List<ConsoleValue> children) {
        this.label = bound(label);
        this.children = Collections.unmodifiableList(children);
    }

    /** Creates a status or error without child properties. / 하위 프로퍼티 없는 상태 또는 오류를 만든다.
     * @param text displayed status / 표시 상태
     * @return immutable status node / 불변 상태 노드 */
    public static ConsoleValue message(String text) {
        return new ConsoleValue(text, Collections.<ConsoleValue>emptyList());
    }

    /** Copies safe data properties on the script's own thread. / 스크립트 스레드에서 안전한 데이터 프로퍼티를 복사한다.
     * @param value evaluation result / 실행 결과
     * @return bounded immutable preview / 한도를 적용한 불변 미리보기 */
    public static ConsoleValue of(JsValue value) {
        return new Inspection().read("", value, 0);
    }

    /** Bounds the allocation made for any displayed value or name. / 표시하는 값과 이름의 할당 범위를 제한한다.
     * @param label original label / 원래 레이블
     * @return bounded label / 길이를 제한한 레이블 */
    private static String bound(String label) {
        if (label == null) {
            return "";
        }
        return label.length() <= MAX_LABEL ? label : label.substring(0, MAX_LABEL - 1) + "\u2026";
    }

    /** Tracks recursion and the remaining node allowance. / 재귀 상태와 남은 노드 한도를 추적한다. */
    private static final class Inspection {
        /** Objects already visited along the current path. / 현재 경로에서 이미 방문한 객체. */
        private final IdentityHashMap<JsObject, Boolean> path = new IdentityHashMap<JsObject, Boolean>();
        /** Number of result items still available. / 앞으로 만들 수 있는 결과 항목 수. */
        private int remaining = MAX_NODES;

        /** Captures a value without converting it through JavaScript. / JavaScript 변환을 실행하지 않고 값을 기록한다.
         * @param prefix optional property name / 선택적 프로퍼티 이름
         * @param value current value / 현재 값
         * @param depth current display depth / 현재 표시 깊이
         * @return value preview / 값 미리보기 */
        ConsoleValue read(String prefix, JsValue value, int depth) {
            remaining--;
            // 프록시와 호스트 객체는 프로퍼티 조회 자체가 사용자 동작을 일으킬 수 있다.
            if (value instanceof ProxyObject) {
                return message(prefix + "Proxy");
            }
            if (!(value instanceof JsObject)) {
                String text = value == null ? "undefined" : bound(value.toString());
                return message(prefix + (value != null && value.type() == JsType.STRING ? "\"" + text + "\"" : text));
            }
            JsObject object = (JsObject) value;
            String name = prefix + bound(object.className());
            if (path.containsKey(object)) {
                return message(name + " [Circular]");
            }
            if (depth >= MAX_DEPTH || remaining <= 0 || (object.getClass() != JsObject.class && object.getClass() != JsArray.class)) {
                return message(name);
            }

            List<ConsoleValue> properties = new ArrayList<ConsoleValue>();
            path.put(object, Boolean.TRUE);
            try {
                // 자체 데이터 슬롯을 순서대로 읽고 접근자나 프록시의 동작을 호출하지 않는다.
                for (Object key : object.ownKeys()) {
                    if (properties.size() >= MAX_PROPERTIES || remaining <= 0) {
                        properties.add(message("\u2026"));
                        break;
                    }
                    PropertyDescriptor descriptor = object.getOwnProperty(key);
                    if (descriptor != null) {
                        String property = bound(String.valueOf(key)) + ": ";
                        if (descriptor.isAccessor()) {
                            properties.add(message(property + "[Accessor]"));
                            remaining--;
                        } else {
                            properties.add(read(property, descriptor.value, depth + 1));
                        }
                    }
                }
            } finally {
                path.remove(object);
            }
            return new ConsoleValue(name, properties);
        }
    }
}
