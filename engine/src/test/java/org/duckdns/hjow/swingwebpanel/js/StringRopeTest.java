package org.duckdns.hjow.swingwebpanel.js;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks strings whose long concatenations are built when they are first read (plan item P66-07): contents, lengths,
 * comparisons and keys are those of the built strings, in any order of appending and reading.
 * <p>
 * 긴 연결을 처음 읽을 때 만드는 문자열(계획 항목 P66-07)을 확인한다: 덧붙이고 읽는 순서가 어떻든 내용, 길이, 비교, 키가 만든 문자열과 같다.
 */
public class StringRopeTest {

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public StringRopeTest() {
    }

    /**
     * Appending, prepending and doubling give the strings that eager concatenation gives.
     * <p>
     * 뒤에 붙이기, 앞에 붙이기, 두 배로 늘리기의 결과가 바로 연결한 결과와 같다.
     */
    public void testContents() {
        StringBuilder expected = new StringBuilder();
        JsString s = JsString.EMPTY;
        // 길이가 다른 조각을 번갈아 앞뒤에 붙이며 매번 길이를 확인하고 가끔 내용을 읽는다.
        for (int i = 0; i < 3000; i++) {
            String piece = i % 7 == 0 ? "0123456789012345678901234567890123456789012345678901234567890123456789" : "a" + i;
            if (i % 11 == 0) {
                s = JsString.concat(JsString.of(piece), s);
                expected.insert(0, piece);
            } else {
                s = JsString.concat(s, JsString.of(piece));
                expected.append(piece);
            }
            Check.equal(expected.length(), s.length(), "length");
            if (i % 499 == 0) {
                Check.equal(expected.toString(), s.getValue(), "value at " + i);
            }
        }
        Check.equal(expected.toString(), s.toString(), "final value");
        Check.equal(expected.charAt(1234), s.charAt(1234), "character");
        JsString doubled = JsString.concat(s, s);
        Check.equal(expected.toString() + expected, doubled.getValue(), "a shared part is read twice");
        Check.equal(JsString.of(expected.toString()), s, "equality with a flat string");
        Check.equal(expected.toString().hashCode(), JsString.concat(JsString.EMPTY, s).hashCode(), "hash");
    }

    /**
     * Very deep trees do not overflow the Java stack.
     * <p>
     * 매우 깊은 트리도 Java 스택을 넘치지 않는다.
     */
    public void testDeepTrees() {
        JsString left = JsString.of("x");
        JsString right = JsString.of("y");
        String block = "0123456789012345678901234567890123456789012345678901234567890123456789";
        // 잎을 합치지 못하는 긴 조각으로 왼쪽과 오른쪽으로 깊은 트리를 만든다.
        for (int i = 0; i < 20000; i++) {
            left = JsString.concat(left, JsString.of(block));
            right = JsString.concat(JsString.of(block), right);
        }
        Check.equal(1 + 20000 * block.length(), left.getValue().length(), "left deep tree");
        Check.equal(1 + 20000 * block.length(), right.getValue().length(), "right deep tree");
        Check.isTrue(left.getValue().startsWith("x0123") && right.getValue().endsWith("789y"), "ends");
    }

    /**
     * Scripts see ordinary strings, including the length limit.
     * <p>
     * 스크립트는 길이 제한을 포함해 보통 문자열을 본다.
     */
    public void testInScripts() {
        JsRealm realm = JsRealm.create();
        Check.equal("100000,a,a,100000,true,1", Ops.toString(realm.evaluateScript(
                "var s = ''; for (var i = 0; i < 100000; i++) { s += 'a'; } var o = {}; o[s] = 1;"
                        + "var t = ''; for (var j = 0; j < 100000; j++) { t = 'a' + t; }"
                        + "[s.length, s.charAt(5), s[99999], t.length, s === t, o[t]].join()", "rope.js")), "rope in a script");
        realm.getLimits().setMaxStringLength(1000);
        Check.equal("RangeError", Ops.toString(realm.evaluateScript(
                "var r; try { var u = 'abcdefgh'; for (var k = 0; k < 20; k++) { u += u; } } catch (e) { r = e.name; } r",
                "limit.js")), "the length limit still applies");
    }
}
