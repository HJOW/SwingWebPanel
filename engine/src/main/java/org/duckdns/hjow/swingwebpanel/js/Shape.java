package org.duckdns.hjow.swingwebpanel.js;

import java.util.HashMap;

/**
 * The shared key layout of objects that received the same properties in the same order (plan item P66-04-a). A shape holds
 * the keys in creation order; an object with that shape keeps its values in an array at the same positions. Adding a key
 * follows or creates a transition to the child shape. Shapes are grown from a root kept by a prototype object, so they belong
 * to the realm of the prototype and are not shared between threads.
 * <p>
 * The number of keys, of transitions and of shapes in one tree is limited: beyond the limits an object keeps its own property
 * table instead, so that objects used as maps with arbitrary keys do not build unbounded transition trees.
 * <p>
 * 같은 프로퍼티를 같은 순서로 받은 객체들이 공유하는 키 배치(계획 항목 P66-04-a). shape 는 생성 순서의 키를 가지며, 그 shape 의 객체는 같은
 * 위치의 배열에 값을 둔다. 키를 더하면 자식 shape 로 가는 전이를 따르거나 만든다. shape 는 프로토타입 객체가 가진 뿌리에서 자라므로 그
 * 프로토타입의 realm 에 속하며 스레드 사이에서 공유하지 않는다.
 * <p>
 * 키의 수, 전이의 수, 한 트리의 shape 수는 제한한다. 제한을 넘는 객체는 자기 프로퍼티 표를 쓰므로, 임의의 키를 가진 맵으로 쓰는 객체가
 * 끝없는 전이 트리를 만들지 않는다.
 */
final class Shape {

    /**
     * Shapes with at most this many keys search the key array instead of using a map.
     * <p>
     * 키가 이 수 이하인 shape 는 맵 대신 키 배열을 검색한다.
     */
    private static final int LINEAR_LIMIT = 8;

    /**
     * Largest number of keys of a shape.
     * <p>
     * shape 의 최대 키 수.
     */
    static final int MAX_KEYS = 64;

    /**
     * Largest number of different keys that may follow one shape other than the root.
     * <p>
     * 뿌리가 아닌 shape 하나 뒤에 올 수 있는 서로 다른 키의 최대 수.
     */
    private static final int MAX_TRANSITIONS = 32;

    /**
     * Largest number of different first keys. Objects with many different literal forms share the root of their prototype,
     * so the root allows more transitions than other shapes.
     * <p>
     * 서로 다른 첫 키의 최대 수. 리터럴 형태가 여러 가지인 객체들이 프로토타입의 뿌리를 함께 쓰므로 뿌리는 다른 shape 보다 많은 전이를 허용한다.
     */
    private static final int MAX_ROOT_TRANSITIONS = 256;

    /**
     * Largest number of shapes below one root.
     * <p>
     * 뿌리 하나 아래의 최대 shape 수.
     */
    private static final int MAX_SHAPES = 4096;

    /**
     * The keys in creation order (String or JsSymbol).
     * <p>
     * 생성 순서의 키(String 또는 JsSymbol).
     */
    final Object[] keys;

    /**
     * The number of shapes below the root, shared by all shapes of one tree (one element).
     * <p>
     * 뿌리 아래의 shape 수. 한 트리의 모든 shape 가 함께 쓴다(원소 하나).
     */
    private final int[] created;

    /**
     * Child shapes by the added key, or null.
     * <p>
     * 더한 키별 자식 shape. 없으면 null.
     */
    private HashMap<Object, Shape> transitions;

    /**
     * Position of each key, built on first use for large shapes.
     * <p>
     * 키의 위치. 큰 shape 에서 처음 쓸 때 만든다.
     */
    private HashMap<Object, Integer> index;

    /**
     * Creates the empty root shape.
     * <p>
     * 빈 뿌리 shape 를 만든다.
     */
    Shape() {
        this(new Object[0], new int[1]);
    }

    /**
     * Creates a shape.
     * <p>
     * shape 를 만든다.
     *
     * @param keys    the keys / 키
     * @param created the shape count of the tree / 트리의 shape 수
     */
    private Shape(Object[] keys, int[] created) {
        this.keys = keys;
        this.created = created;
    }

    /**
     * Returns the position of a key.
     * <p>
     * 키의 위치를 반환한다.
     *
     * @param key the key / 키
     * @return the position or -1 / 위치 또는 -1
     */
    int indexOf(Object key) {
        Object[] k = keys;
        if (k.length <= LINEAR_LIMIT) {
            // 파서가 만든 이름은 같은 객체인 경우가 많으므로 참조 비교를 먼저 한다.
            for (int i = 0; i < k.length; i++) {
                if (k[i] == key) {
                    return i;
                }
            }
            // 참조가 다른 같은 문자열을 찾는다.
            for (int i = 0; i < k.length; i++) {
                if (k[i].equals(key)) {
                    return i;
                }
            }
            return -1;
        }
        if (index == null) {
            index = new HashMap<Object, Integer>(k.length * 2);
            // 큰 shape 는 처음 검색할 때 위치 표를 만든다.
            for (int i = 0; i < k.length; i++) {
                index.put(k[i], Integer.valueOf(i));
            }
        }
        Integer i = index.get(key);
        return i == null ? -1 : i.intValue();
    }

    /**
     * Returns the shape that follows this one with a key added at the end.
     * <p>
     * 끝에 키를 더한 다음 shape 를 반환한다.
     *
     * @param key a key that the shape does not have / shape 에 없는 키
     * @return the child shape, or null when a limit is exceeded / 자식 shape. 제한을 넘으면 null
     */
    Shape add(Object key) {
        if (keys.length >= MAX_KEYS) {
            return null;
        }
        Shape child = transitions == null ? null : transitions.get(key);
        if (child == null) {
            if (created[0] >= MAX_SHAPES) {
                return null;
            }
            if (transitions == null) {
                transitions = new HashMap<Object, Shape>(4);
            } else if (transitions.size() >= (keys.length == 0 ? MAX_ROOT_TRANSITIONS : MAX_TRANSITIONS)) {
                return null;
            }
            Object[] next = new Object[keys.length + 1];
            System.arraycopy(keys, 0, next, 0, keys.length);
            next[keys.length] = key;
            child = new Shape(next, created);
            created[0]++;
            transitions.put(key, child);
        }
        return child;
    }
}
