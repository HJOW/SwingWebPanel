package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks MathML Core operator categories, fallback form selection and stretch axes.
 * MathML Core 연산자 범주, 형태 대체와 늘이기 축을 확인한다.
 */
public final class MathOperatorDictionaryTest {

    /** Checks form-sensitive spacing and forced infix defaults. 형태마다 달라지는 간격과 강제 중위 기본값을 확인한다. */
    public void testFormsAndFallbacks() {
        Check.same(MathOperators.Category.B, MathOperators.lookup("+", MathOperators.Form.INFIX, false), "binary plus");
        Check.same(MathOperators.Category.D, MathOperators.lookup("+", MathOperators.Form.PREFIX, true), "unary plus");
        Check.same(MathOperators.Category.B, MathOperators.lookup("+", MathOperators.Form.POSTFIX, false), "infix is the first fallback");
        Check.same(MathOperators.Category.DEFAULT, MathOperators.lookup("+", MathOperators.Form.POSTFIX, true), "an explicit form has no fallback");
        Check.same(MathOperators.Category.F, MathOperators.lookup("(", MathOperators.Form.INFIX, false), "prefix fence after unsuccessful infix and postfix");
        Check.same(MathOperators.Category.G, MathOperators.lookup(")", MathOperators.Form.PREFIX, false), "postfix fence fallback");
        Check.same(MathOperators.Category.FORCE_DEFAULT, MathOperators.lookup("|", MathOperators.Form.INFIX, false), "vertical line suppresses fallback");
        Check.same(MathOperators.Category.J, MathOperators.lookup("\u2211", MathOperators.Form.PREFIX, false), "summation");
        Check.same(MathOperators.Category.H, MathOperators.lookup("\u222b", MathOperators.Form.PREFIX, false), "integral");
        Check.isTrue(MathOperators.Category.J.movableLimits && !MathOperators.Category.H.movableLimits, "limits distinguish summation and integral");
        Check.isTrue(MathOperators.Category.F.symmetric && MathOperators.Category.F.stretchy, "opening fences stretch symmetrically");
        Check.equal(0, MathOperators.Category.M.left, "separator left spacing");
        Check.equal(3, MathOperators.Category.M.right, "separator right spacing");
    }

    /** Checks reserved ASCII encodings, overlays and supplementary stretch characters. ASCII 예약 문자, 겹침 부호 및 보충 평면의 늘이기 문자를 확인한다. */
    public void testOperatorEncodingAndStretchAxis() {
        Check.same(MathOperators.Category.B, MathOperators.lookup("&&", MathOperators.Form.INFIX, true), "an ASCII pair uses its reserved entry");
        Check.same(MathOperators.Category.DEFAULT, MathOperators.lookup("\u0322", MathOperators.Form.INFIX, true), "direct reserved input does not use the ASCII entry");
        Check.same(MathOperators.Category.B, MathOperators.lookup("+\u0338", MathOperators.Form.INFIX, true), "combining overlay uses the underlying operator");
        String arabic = new String(Character.toChars(0x1eef0));
        Check.same(MathOperators.Category.I, MathOperators.lookup(arabic, MathOperators.Form.POSTFIX, true), "supplementary postfix is recognized");
        Check.isTrue(MathOperators.stretchesInline(arabic) && MathOperators.stretchesInline("\u2192"), "inline stretching uses the complete code point");
        Check.isTrue(!MathOperators.stretchesInline("\u2191") && !MathOperators.stretchesInline("\u2192\u0338")
                && !MathOperators.stretchesInline("("), "vertical or multi-character operators stretch in the block axis");
    }
}
