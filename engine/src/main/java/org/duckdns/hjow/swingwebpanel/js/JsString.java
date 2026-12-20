package org.duckdns.hjow.swingwebpanel.js;

import java.util.ArrayList;

/**
 * The ECMAScript String value: an immutable sequence of UTF-16 code units, exactly like {@link java.lang.String}.
 * <code>length</code> and indices count code units, not code points; use {@link #codePointAt(int)} for code point access.
 * <p>
 * ECMAScript 의 String 값: {@link java.lang.String} 과 같은 불변 UTF-16 코드 단위 나열.
 * <code>length</code> 와 인덱스는 코드 포인트가 아니라 코드 단위 기준이며, 코드 포인트 접근에는 {@link #codePointAt(int)} 를 쓴다.
 */
public final class JsString extends JsValue {

    /**
     * The empty string value.
     * <p>
     * 빈 문자열 값.
     */
    public static final JsString EMPTY = new JsString("");

    /**
     * Concatenations up to this length are built at once; longer ones are kept as a tree until they are read (plan item
     * P66-07), so that appending in a loop does not copy the whole string every time.
     * <p>
     * 이 길이까지의 연결은 바로 만들고, 더 긴 연결은 읽을 때까지 트리로 둔다(계획 항목 P66-07). 반복해서 덧붙일 때마다 문자열 전체를
     * 복사하지 않게 한다.
     */
    private static final int ROPE_THRESHOLD = 256;

    /**
     * Short pieces appended to a tree are merged into its last leaf up to this length, which bounds the number of nodes.
     * <p>
     * 트리에 덧붙이는 짧은 조각은 이 길이까지 마지막 잎에 합쳐 노드 수를 줄인다.
     */
    private static final int LEAF_LIMIT = 64;

    /**
     * The code units, or null while the string is still a tree of {@link #left} and {@link #right}.
     * <p>
     * 코드 단위들. 아직 {@link #left} 와 {@link #right} 의 트리이면 null.
     */
    private volatile String value;

    /**
     * The first part of an unbuilt concatenation.
     * <p>
     * 아직 만들지 않은 연결의 앞부분.
     */
    private JsString left;

    /**
     * The second part of an unbuilt concatenation.
     * <p>
     * 아직 만들지 않은 연결의 뒷부분.
     */
    private JsString right;

    /**
     * The number of code units.
     * <p>
     * 코드 단위 수.
     */
    private final int length;

    /**
     * Private constructor: use {@link #of(String)}.
     * <p>
     * 비공개 생성자: {@link #of(String)} 를 사용한다.
     *
     * @param value the Java string / Java 문자열
     */
    private JsString(String value) {
        this.value = value;
        this.length = value.length();
    }

    /**
     * Creates an unbuilt concatenation.
     * <p>
     * 아직 만들지 않은 연결을 만든다.
     *
     * @param left  the first part / 앞부분
     * @param right the second part / 뒷부분
     */
    private JsString(JsString left, JsString right) {
        this.left = left;
        this.right = right;
        this.length = left.length + right.length;
    }

    /**
     * Returns the concatenation of two String values. Long results are built when they are first read.
     * <p>
     * 두 String 값의 연결을 반환한다. 긴 결과는 처음 읽을 때 만든다.
     *
     * @param a the first string / 앞 문자열
     * @param b the second string / 뒤 문자열
     * @return the concatenation / 연결
     * @throws JsException a RangeError if the length exceeds the Java array limit / 길이가 Java 배열 한도를 넘으면 RangeError
     */
    public static JsString concat(JsString a, JsString b) {
        if (a.length == 0) {
            return b;
        }
        if (b.length == 0) {
            return a;
        }
        if ((long) a.length + b.length > Integer.MAX_VALUE - 8) {
            throw JsException.rangeError("Invalid string length");
        }
        if (a.length + b.length <= ROPE_THRESHOLD) {
            return new JsString(a.getValue().concat(b.getValue()));
        }
        JsString tail = a.value == null ? a.rightIfUnbuilt() : null;
        if (tail != null && tail.value != null && b.value != null && tail.length + b.length <= LEAF_LIMIT) {
            // 마지막 잎이 짧으면 합쳐서 잎 하나가 글자 여러 개를 갖게 한다.
            JsString head = a.leftIfUnbuilt();
            if (head != null) {
                return new JsString(head, new JsString(tail.value.concat(b.value)));
            }
        }
        return new JsString(a, b);
    }

    /**
     * Returns the first part while the string is unbuilt.
     * <p>
     * 문자열을 아직 만들지 않았으면 앞부분을 반환한다.
     *
     * @return the part or null / 부분 또는 null
     */
    private synchronized JsString leftIfUnbuilt() {
        return left;
    }

    /**
     * Returns the second part while the string is unbuilt.
     * <p>
     * 문자열을 아직 만들지 않았으면 뒷부분을 반환한다.
     *
     * @return the part or null / 부분 또는 null
     */
    private synchronized JsString rightIfUnbuilt() {
        return right;
    }

    /**
     * Builds the string of a tree once. Values may be read from several threads, so this is synchronized.
     * <p>
     * 트리의 문자열을 한 번 만든다. 값은 여러 스레드에서 읽을 수 있으므로 동기화한다.
     *
     * @return the string / 문자열
     */
    private synchronized String flatten() {
        if (value != null) {
            return value;
        }
        char[] out = new char[length];
        int end = length;
        ArrayList<JsString> pending = new ArrayList<JsString>();
        pending.add(this);
        // 뒤에서부터 채운다. 왼쪽으로 깊은 트리에서는 대기 목록이 짧게 유지된다.
        while (!pending.isEmpty()) {
            JsString part = pending.remove(pending.size() - 1);
            String text = part.value;
            if (text == null) {
                JsString l;
                JsString r;
                synchronized (part) {
                    l = part.left;
                    r = part.right;
                    text = part.value;
                }
                if (text == null) {
                    pending.add(l);
                    pending.add(r);
                    continue;
                }
            }
            end -= text.length();
            text.getChars(0, text.length(), out, end);
        }
        String built = new String(out);
        value = built;
        left = null;
        right = null;
        return built;
    }

    /**
     * Returns a String value for a Java string.
     * <p>
     * Java 문자열에 해당하는 String 값을 반환한다.
     *
     * @param s the Java string (not null) / Java 문자열(null 불가)
     * @return the String value / String 값
     */
    public static JsString of(String s) {
        if (s.length() == 0) {
            return EMPTY;
        }
        return new JsString(s);
    }

    /**
     * Returns the Java string.
     * <p>
     * Java 문자열을 반환한다.
     *
     * @return the string / 문자열
     */
    public String getValue() {
        String v = value;
        return v != null ? v : flatten();
    }

    /**
     * Returns the number of UTF-16 code units.
     * <p>
     * UTF-16 코드 단위 수를 반환한다.
     *
     * @return length in code units / 코드 단위 길이
     */
    public int length() {
        return length;
    }

    /**
     * Returns the code unit at an index.
     * <p>
     * 인덱스의 코드 단위를 반환한다.
     *
     * @param i index in code units / 코드 단위 인덱스
     * @return the code unit / 코드 단위
     */
    public char charAt(int i) {
        return getValue().charAt(i);
    }

    /**
     * Returns the code point starting at an index (combining a valid surrogate pair).
     * <p>
     * 인덱스에서 시작하는 코드 포인트를 반환한다(올바른 서로게이트 쌍이면 합친다).
     *
     * @param i index in code units / 코드 단위 인덱스
     * @return the code point / 코드 포인트
     */
    public int codePointAt(int i) {
        return getValue().codePointAt(i);
    }

    /**
     * Returns {@link JsType#STRING}.
     * <p>
     * {@link JsType#STRING} 을 반환한다.
     *
     * @return the type / 형식
     */
    public JsType type() {
        return JsType.STRING;
    }

    /**
     * Returns the Java string.
     * <p>
     * Java 문자열을 반환한다.
     *
     * @return the string / 문자열
     */
    public String toString() {
        return getValue();
    }

    /**
     * Compares by code unit sequence.
     * <p>
     * 코드 단위 나열로 비교한다.
     *
     * @param o other object / 다른 객체
     * @return true if equal strings / 같은 문자열이면 true
     */
    public boolean equals(Object o) {
        return o instanceof JsString && ((JsString) o).length == length && ((JsString) o).getValue().equals(getValue());
    }

    /**
     * Hash code of the code units.
     * <p>
     * 코드 단위의 해시 코드.
     *
     * @return hash code / 해시 코드
     */
    public int hashCode() {
        return getValue().hashCode();
    }
}
