package org.duckdns.hjow.swingwebpanel.js.text;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.js.text.BoundaryData.Property;
import static org.duckdns.hjow.swingwebpanel.js.text.BoundaryData.Property.*;

/** Calculates UAX #29 grapheme, word and sentence boundaries as UTF-16 offsets. / UAX #29 글자·단어·문장 경계를 UTF-16 오프셋으로 계산한다. */
public final class TextBoundaries {
    /** No instances are needed for the boundary operations. / 경계 연산에 인스턴스는 필요 없다. */
    private TextBoundaries() {
    }

    /** Returns start and end offsets of the default segmentation in the requested granularity. / 요청한 기본 분할 단위의 시작 및 끝 오프셋을 반환한다. */
    public static int[] find(String text, String granularity) {
        if (text.length() == 0) {
            return new int[] {0};
        }
        Input input = new Input(text, granularity);
        int[] breaks = new int[input.points.length + 1];
        int count;
        if ("grapheme".equals(granularity)) {
            count = grapheme(input, breaks);
        } else if ("word".equals(granularity)) {
            count = word(input, breaks);
        } else {
            count = sentence(input, breaks);
        }
        breaks[count++] = text.length();
        return Arrays.copyOf(breaks, count);
    }

    /** Identifies a word segment containing an alphabetic or numeric character. / 문자 또는 숫자가 들어 있는 단어 구간인지 판정한다. */
    public static boolean isWordLike(String input, int start, int end) {
        for (int index = start; index < end;) { // 구간에 속한 유니코드 스칼라 값만 확인한다.
            int codePoint = input.codePointAt(index);
            if (UnicodeProperties.isLetterOrNumber(codePoint)) {
                return true;
            }
            index += Character.charCount(codePoint);
        }
        return false;
    }

    /** Lists grapheme boundaries using adjacent classes and rolling lookbehind state. / 인접 속성과 누적한 이전 상태로 글자 경계를 찾는다. */
    private static int grapheme(Input input, int[] breaks) {
        BoundaryData.Table conjunct = BoundaryData.table("conjunct");
        int count = 1;
        int regional = 0;
        boolean pictographic = false;
        boolean emojiJoin = false;
        boolean indicLinker = false;
        for (int i = 0; i < input.points.length; i++) { // 각 경계에서 바로 앞 군집 상태를 반영하고 다음 상태를 유지한다.
            Property b = input.properties[i];
            Property indic = conjunct.get(input.points[i]);
            boolean emoji = input.pictographic[i];
            if (i > 0 && graphemeBreak(input.properties[i - 1], b, regional, emojiJoin && emoji, indicLinker && indic == CONSONANT)) {
                breaks[count++] = input.offsets[i];
            }
            regional = b == REGIONAL_INDICATOR ? regional + 1 : 0;
            emojiJoin = b == ZWJ && pictographic;
            pictographic = emoji || b == EXTEND && pictographic;
            indicLinker = indic == LINKER || indic == EXTEND && indicLinker;
        }
        return count;
    }

    /** Applies grapheme rules GB3 through GB999 in priority order. / 글자 분할 GB3~GB999 규칙을 우선순위대로 적용한다. */
    private static boolean graphemeBreak(Property a, Property b, int regional, boolean emojiJoin, boolean indicJoin) {
        if (a == CR && b == LF) {
            return false;
        }
        if (a == CONTROL || a == CR || a == LF || b == CONTROL || b == CR || b == LF) {
            return true;
        }
        if ((a == L && (b == L || b == V || b == LV || b == LVT)) || ((a == LV || a == V) && (b == V || b == T))
                || ((a == LVT || a == T) && b == T)) {
            return false;
        }
        if (b == EXTEND || b == ZWJ || b == SPACINGMARK || a == PREPEND || indicJoin || emojiJoin) {
            return false;
        }
        return b != REGIONAL_INDICATOR || regional % 2 == 0;
    }

    /** Applies the default word boundary rules with constant lookaround per code point. / 각 코드 포인트에서 일정한 양의 앞뒤 정보를 사용해 기본 단어 규칙을 적용한다. */
    private static int word(Input input, int[] breaks) {
        Significant significant = new Significant(input.properties, true);
        int count = 1;
        for (int i = 1; i < input.points.length; i++) { // 원본 UTF-16 위치마다 WB3~WB999 경계 여부를 계산한다.
            Property rawA = input.properties[i - 1];
            Property rawB = input.properties[i];
            if (rawA == CR && rawB == LF || rawA == ZWJ && input.pictographic[i]
                    || rawA == WSEGSPACE && rawB == WSEGSPACE) {
                continue;
            }
            if (wordSeparator(rawA) || wordSeparator(rawB)) {
                breaks[count++] = input.offsets[i];
            } else if (!significant.ignored[i] && wordBreak(significant, i)) {
                breaks[count++] = input.offsets[i];
            }
        }
        return count;
    }

    /** Resolves word rules after the early raw-neighbor checks and ignored characters. / 원본 이웃과 무시 문자 검사를 마친 뒤 단어 규칙을 판정한다. */
    private static boolean wordBreak(Significant input, int right) {
        int left = input.previous[right];
        Property a = input.get(left);
        Property b = input.get(right);
        Property before = left < 0 ? OTHER : input.get(input.previous[left]);
        Property after = input.get(input.next[right]);
        boolean aLetter = wordLetter(a);
        boolean bLetter = wordLetter(b);
        if (aLetter && bLetter || (aLetter && b == NUMERIC) || (a == NUMERIC && bLetter) || (a == NUMERIC && b == NUMERIC)) {
            return false;
        }
        if ((aLetter && midLetter(b) && wordLetter(after)) || (wordLetter(before) && midLetter(a) && bLetter)
                || (a == HEBREW_LETTER && b == SINGLE_QUOTE)
                || (a == HEBREW_LETTER && b == DOUBLE_QUOTE && after == HEBREW_LETTER)
                || (before == HEBREW_LETTER && a == DOUBLE_QUOTE && b == HEBREW_LETTER)) {
            return false;
        }
        if ((a == NUMERIC && midNumber(b) && after == NUMERIC) || (before == NUMERIC && midNumber(a) && b == NUMERIC)
                || (a == KATAKANA && b == KATAKANA) || (wordCore(a) || a == EXTENDNUMLET) && b == EXTENDNUMLET
                || a == EXTENDNUMLET && wordCore(b)) {
            return false;
        }
        return a != REGIONAL_INDICATOR || b != REGIONAL_INDICATOR || input.regional[left] % 2 == 0;
    }

    /** Identifies the paragraph separators that take precedence over ignored word classes. / 무시할 단어 속성보다 먼저 검사할 문단 구분자를 판정한다. */
    private static boolean wordSeparator(Property value) {
        return value == CR || value == LF || value == NEWLINE;
    }

    /** Identifies alphabetic word classes. / 알파벳 계열 단어 속성을 판정한다. */
    private static boolean wordLetter(Property value) {
        return value == ALETTER || value == HEBREW_LETTER;
    }

    /** Identifies word classes that connect to ExtendNumLet. / ExtendNumLet에 연결되는 단어 속성을 판정한다. */
    private static boolean wordCore(Property value) {
        return wordLetter(value) || value == NUMERIC || value == KATAKANA;
    }

    /** Identifies punctuation that can join two letters across the boundary. / 경계를 가로질러 문자 두 개를 결합할 구두점을 판정한다. */
    private static boolean midLetter(Property value) {
        return value == MIDLETTER || value == MIDNUMLET || value == SINGLE_QUOTE;
    }

    /** Identifies punctuation that can join two numeric runs across the boundary. / 경계를 가로질러 숫자 열 둘을 결합할 구두점을 판정한다. */
    private static boolean midNumber(Property value) {
        return value == MIDNUM || value == MIDNUMLET || value == SINGLE_QUOTE;
    }

    /** Applies SB3–SB998 using precomputed terminal contexts and decisive lookahead. / 종결 부호 문맥과 결정적 앞쪽 정보를 사용해 SB3~SB998을 적용한다. */
    private static int sentence(Input input, int[] breaks) {
        Significant significant = new Significant(input.properties, false);
        int size = input.points.length;
        Property[] afterClose = new Property[size];
        Property[] afterSpace = new Property[size];
        Property[] decisive = new Property[size + 1];
        decisive[size] = OTHER;
        for (int i = size - 1; i >= 0; i--) { // SB8의 정지 문자 또는 소문자까지의 앞쪽 정보를 계산한다.
            Property value = significant.get(i);
            decisive[i] = sentenceDecisive(value) ? value : decisive[i + 1];
        }
        int count = 1;
        for (int i = 0; i < size; i++) { // 바로 앞 문장 종결 부호와 공백·닫는 구두점 뒤의 관계를 계산한다.
            Property current = significant.get(i);
            int left = significant.previous[i];
            Property a = significant.get(left);
            Property close = left < 0 ? OTHER : afterClose[left];
            Property space = left < 0 ? OTHER : afterSpace[left];
            afterClose[i] = current == CLOSE ? close : current;
            afterSpace[i] = current == SP ? space : afterClose[i];
            if (i == 0 || input.properties[i - 1] == CR && input.properties[i] == LF) {
                continue;
            }
            if (sentenceSeparator(input.properties[i - 1])) {
                breaks[count++] = input.offsets[i];
            } else if (!significant.ignored[i] && sentenceBreak(significant, i, a, close, space, decisive[i])) {
                breaks[count++] = input.offsets[i];
            }
        }
        return count;
    }

    /** Resolves abbreviation and terminal-suffix rules at a non-ignored boundary. / 무시하지 않는 경계에서 약어와 종결 부호 접미사 규칙을 처리한다. */
    private static boolean sentenceBreak(Significant input, int right, Property a, Property close, Property space, Property decisive) {
        Property b = input.get(right);
        int left = input.previous[right];
        Property before = left < 0 ? OTHER : input.get(input.previous[left]);
        if (a == ATERM && (b == NUMERIC || b == UPPER && (before == UPPER || before == LOWER))
                || space == ATERM && decisive == LOWER
                || terminal(space) && (b == SCONTINUE || terminal(b))) {
            return false;
        }
        if (terminal(close) && (b == CLOSE || b == SP || sentenceSeparator(b))
                || terminal(space) && (b == SP || sentenceSeparator(b))) {
            return false;
        }
        return terminal(space);
    }

    /** Identifies paragraph separators in Sentence_Break. / Sentence_Break의 문단 구분자를 판정한다. */
    private static boolean sentenceSeparator(Property value) {
        return value == CR || value == LF || value == SEP;
    }

    /** Identifies SATerm in the sentence rules. / 문장 규칙의 SATerm을 판정한다. */
    private static boolean terminal(Property value) {
        return value == ATERM || value == STERM;
    }

    /** Identifies code points that stop abbreviation lookahead. / 약어의 뒤쪽 탐색을 멈추는 코드 포인트 속성을 판정한다. */
    private static boolean sentenceDecisive(Property value) {
        return value == OLETTER || value == UPPER || value == LOWER || terminal(value) || sentenceSeparator(value);
    }

    /** Original code-point sequence and corresponding UTF-16 offsets. / 원본 코드 포인트 열과 대응하는 UTF-16 오프셋. */
    private static final class Input {
        /** Unicode code points in logical order. / 논리 순서의 유니코드 코드 포인트. */
        private final int[] points;
        /** UTF-16 starting offset of each code point. / 각 코드 포인트의 UTF-16 시작 위치. */
        private final int[] offsets;
        /** UCD property of each code point. / 각 코드 포인트의 UCD 속성. */
        private final Property[] properties;
        /** Extended_Pictographic flag of each point. / 각 코드 포인트의 Extended_Pictographic 플래그. */
        private final boolean[] pictographic;

        /** Captures a string's code points with the selected UCD property family. / 문자열의 코드 포인트와 선택한 UCD 속성 종류를 기록한다. */
        Input(String text, String granularity) {
            int length = text.codePointCount(0, text.length());
            points = new int[length];
            offsets = new int[length];
            properties = new Property[length];
            pictographic = new boolean[length];
            BoundaryData.Table table = BoundaryData.table(granularity);
            BoundaryData.Table emoji = BoundaryData.table("emoji");
            int offset = 0;
            for (int i = 0; i < length; i++) { // 대리 쌍은 하나의 코드 포인트로 분석하면서 원래 UTF-16 위치를 유지한다.
                int cp = text.codePointAt(offset);
                points[i] = cp;
                offsets[i] = offset;
                properties[i] = table.get(cp);
                pictographic[i] = emoji.get(cp) == EXTENDED_PICTOGRAPHIC;
                offset += Character.charCount(cp);
            }
        }
    }

    /** Compact lookaround indexes that implement the word and sentence ignore rules. / 단어 및 문장 무시 문자 규칙을 적용하는 앞뒤 인덱스. */
    private static final class Significant {
        /** Effective property at an original position. / 원래 위치에서 적용하는 속성. */
        private final Property[] values;
        /** Marks code points skipped by WB4 or SB5. / WB4 또는 SB5에서 건너뛰는 코드 포인트 표시. */
        private final boolean[] ignored;
        /** Previous significant position, or -1. / 이전 유효 위치. 없으면 -1. */
        private final int[] previous;
        /** Next significant position, or length. / 다음 유효 위치. 없으면 길이. */
        private final int[] next;
        /** Consecutive RI count ending at a significant position. / 유효 위치에서 끝나는 연속 RI 개수. */
        private final int[] regional;

        /** Computes ignore and adjacent indexes, preserving initial and paragraph-initial characters. / 시작 및 문단 첫 문자를 보존하면서 무시 문자와 이웃 인덱스를 구한다. */
        Significant(Property[] raw, boolean word) {
            int size = raw.length;
            values = raw.clone();
            ignored = new boolean[size];
            previous = new int[size];
            next = new int[size];
            regional = new int[size];
            int at = -1;
            int count = 0;
            for (int i = 0; i < size; i++) { // 왼쪽에서 무시 문자를 건너뛰고 앞쪽 인덱스를 계산한다.
                previous[i] = at;
                Property value = raw[i];
                if (value == EXTEND || value == FORMAT || word && value == ZWJ) {
                    if (at < 0 || (word ? wordSeparator(raw[at]) : sentenceSeparator(raw[at]))) {
                        values[i] = OTHER;
                    } else {
                        ignored[i] = true;
                        continue;
                    }
                }
                count = values[i] == REGIONAL_INDICATOR ? count + 1 : 0;
                regional[i] = count;
                at = i;
            }
            at = size;
            for (int i = size - 1; i >= 0; i--) { // 오른쪽에서 무시 문자를 건너뛰고 뒤쪽 인덱스를 계산한다.
                next[i] = at;
                if (!ignored[i]) {
                    at = i;
                }
            }
        }

        /** Returns the effective property, defaulting at both text edges. / 적용 속성을 반환하며 양쪽 텍스트 경계에서는 기본값을 반환한다. */
        Property get(int index) {
            return index < 0 || index >= values.length ? OTHER : values[index];
        }
    }
}
