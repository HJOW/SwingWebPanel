package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fonts and laid out texts that one drawing context used recently (plan item P67-03-c). Animations draw the same labels in every
 * frame, so the glyph outlines and the metrics are kept under a key of everything that the layout depends on. The fonts of a canvas
 * come from the installed fonts of the Java runtime only, whose list is read once, so an entry never becomes outdated. The number of
 * entries and of characters is limited, and the cache lives and dies with its context.
 * <p>
 * 그리기 컨텍스트 하나가 최근에 쓴 글꼴과 배치한 텍스트(계획 항목 P67-03-c). 애니메이션은 프레임마다 같은 글자를 그리므로, 배치가 의존하는 모든
 * 것을 키로 하여 글리프 윤곽과 치수를 보관한다. 캔버스의 글꼴은 Java 런타임에 설치된 글꼴에서만 오고 그 목록은 한 번만 읽으므로 항목이 낡는 일은
 * 없다. 항목 수와 글자 수를 제한하며 캐시는 컨텍스트와 수명이 같다.
 */
final class TextCache {

    /**
     * Largest number of kept layouts.
     * <p>
     * 보관하는 배치의 최대 수.
     */
    static final int MAX_LAYOUTS = 128;

    /**
     * Largest sum of the text lengths of the kept layouts.
     * <p>
     * 보관하는 배치의 텍스트 길이 합의 최댓값.
     */
    static final int MAX_CHARS = 4096;

    /**
     * Longest text that is kept.
     * <p>
     * 보관하는 가장 긴 텍스트의 길이.
     */
    static final int MAX_TEXT = 256;

    /**
     * Largest number of kept fonts.
     * <p>
     * 보관하는 글꼴의 최대 수.
     */
    static final int MAX_FONTS = 32;

    /**
     * Everything that the layout of a text depends on.
     * <p>
     * 텍스트 배치가 의존하는 모든 것.
     */
    private static final class Key {

        /**
         * The text. / 텍스트.
         */
        private final String text;

        /**
         * The font object. / 글꼴 객체.
         */
        private final CanvasFont font;

        /**
         * The keywords direction, alignment, baseline and kerning. / 방향, 정렬, 기준선, 커닝 키워드.
         */
        private final String[] keywords;

        /**
         * Letter and word spacing. / 글자 간격과 낱말 간격.
         */
        private final TextSpacing[] spacing;

        /**
         * Bits of the maximum width. / 최대 너비의 비트.
         */
        private final long maxWidth;

        /**
         * The hash code. / 해시 코드.
         */
        private final int hash;

        /**
         * Reads the key from a drawing state.
         * <p>
         * 그리기 상태에서 키를 읽는다.
         *
         * @param text     the text / 텍스트
         * @param s        the state / 상태
         * @param maxWidth the maximum width or NaN / 최대 너비 또는 NaN
         */
        Key(String text, DrawState s, double maxWidth) {
            this.text = text;
            this.font = s.font;
            this.keywords = new String[] { s.direction, s.textAlign, s.textBaseline, s.fontKerning };
            this.spacing = new TextSpacing[] { s.letterSpacing, s.wordSpacing };
            this.maxWidth = Double.doubleToLongBits(maxWidth);
            this.hash = ((text.hashCode() * 31 + System.identityHashCode(font)) * 31 + (int) (this.maxWidth ^ (this.maxWidth >>> 32))) * 31
                    + s.textAlign.hashCode() + s.textBaseline.hashCode();
        }

        /**
         * Compares every part of the key.
         * <p>
         * 키의 모든 부분을 비교한다.
         *
         * @param other the other key / 다른 키
         * @return true if equal / 같으면 true
         */
        public boolean equals(Object other) {
            if (!(other instanceof Key)) {
                return false;
            }
            Key k = (Key) other;
            return hash == k.hash && font == k.font && maxWidth == k.maxWidth && text.equals(k.text)
                    && java.util.Arrays.equals(keywords, k.keywords) && java.util.Arrays.equals(spacing, k.spacing);
        }

        /**
         * Returns the hash code.
         * <p>
         * 해시 코드를 반환한다.
         *
         * @return the hash code / 해시 코드
         */
        public int hashCode() {
            return hash;
        }
    }

    /**
     * The kept layouts, least recently used first.
     * <p>
     * 보관한 배치. 가장 오래전에 쓴 것이 앞에 있다.
     */
    private final Map<Key, CanvasText.Laid> layouts = new LinkedHashMap<Key, CanvasText.Laid>(32, 0.75f, true);

    /**
     * The kept fonts by element font size and text, least recently used first.
     * <p>
     * 요소 글꼴 크기와 글로 찾는 보관한 글꼴. 가장 오래전에 쓴 것이 앞에 있다.
     */
    private final Map<String, CanvasFont> fonts = new LinkedHashMap<String, CanvasFont>(8, 0.75f, true);

    /**
     * Sum of the text lengths of the kept layouts.
     * <p>
     * 보관한 배치의 텍스트 길이 합.
     */
    private int chars;

    /**
     * The outlines of single glyphs, for texts that change.
     * <p>
     * 바뀌는 텍스트에 쓰는 글리프별 윤곽.
     */
    private final GlyphShapes glyphs = new GlyphShapes();

    /**
     * Creates an empty cache.
     * <p>
     * 빈 캐시를 만든다.
     */
    TextCache() {
    }

    /**
     * Parses a font like {@link CanvasFont#parse(String, double)}; equal arguments give the same object while it is kept.
     * <p>
     * {@link CanvasFont#parse(String, double)} 처럼 글꼴을 해석한다. 보관하는 동안 같은 인수에는 같은 객체를 준다.
     *
     * @param text          the value of the <code>font</code> attribute / <code>font</code> 속성 값
     * @param elementSizePx the font size of the element / 요소의 글꼴 크기
     * @return the font, or null if the text is not valid / 글꼴. 글이 올바르지 않으면 null
     */
    CanvasFont font(String text, double elementSizePx) {
        if (text == null || text.length() > MAX_TEXT) {
            return CanvasFont.parse(text, elementSizePx);
        }
        String key = elementSizePx + " " + text;
        CanvasFont font = fonts.get(key);
        if (font == null) {
            font = CanvasFont.parse(text, elementSizePx);
            if (font != null) {
                fonts.put(key, font);
                trim(fonts, MAX_FONTS);
            }
        }
        return font;
    }

    /**
     * Lays out a text like {@link CanvasText#layout(String, DrawState, double, GlyphShapes)}. The caller must not change the result.
     * <p>
     * {@link CanvasText#layout(String, DrawState, double, GlyphShapes)} 처럼 텍스트를 배치한다. 호출자는 결과를 바꾸지 않아야 한다.
     *
     * @param text     the text / 텍스트
     * @param state    the drawing state / 그리기 상태
     * @param maxWidth the maximum width or NaN / 최대 너비 또는 NaN
     * @return the layout / 배치
     */
    CanvasText.Laid layout(String text, DrawState state, double maxWidth) {
        if (text.length() > MAX_TEXT) {
            return CanvasText.layout(text, state, maxWidth, null);
        }
        Key key = new Key(text, state, maxWidth);
        CanvasText.Laid laid = layouts.get(key);
        if (laid == null) {
            laid = CanvasText.layout(text, state, maxWidth, glyphs);
            layouts.put(key, laid);
            chars += text.length();
            Iterator<Key> oldest = layouts.keySet().iterator();
            // 한도를 넘는 동안 가장 오래전에 쓴 배치부터 버린다.
            while (layouts.size() > MAX_LAYOUTS || chars > MAX_CHARS) {
                chars -= oldest.next().text.length();
                oldest.remove();
            }
        }
        return laid;
    }

    /**
     * Returns the number of kept layouts.
     * <p>
     * 보관한 배치의 수를 반환한다.
     *
     * @return the number / 수
     */
    int layoutCount() {
        return layouts.size();
    }

    /**
     * Returns the number of kept fonts.
     * <p>
     * 보관한 글꼴의 수를 반환한다.
     *
     * @return the number / 수
     */
    int fontCount() {
        return fonts.size();
    }

    /**
     * Removes the least recently used entry when a map exceeds its limit.
     * <p>
     * 맵이 한도를 넘으면 가장 오래전에 쓴 항목을 지운다.
     *
     * @param map   the map in access order / 접근 순서의 맵
     * @param limit the largest size / 최대 크기
     */
    private static void trim(Map<?, ?> map, int limit) {
        if (map.size() > limit) {
            Iterator<?> oldest = map.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
    }
}
