package org.duckdns.hjow.swingwebpanel.layout;

import java.util.Arrays;

/**
 * Looks up a MathML operator in the pinned MathML Core dictionary.
 * 판본을 고정한 MathML Core 사전에서 연산자를 찾는다.
 */
final class MathOperators {

    /** Operator positions in a formula. 수식에서 연산자가 쓰이는 위치. */
    enum Form {
        /** Operator between operands. 항 사이의 연산자. */
        INFIX,
        /** Operator before an operand. 항 앞의 연산자. */
        PREFIX,
        /** Operator after an operand. 항 뒤의 연산자. */
        POSTFIX
    }

    /** The spacing and layout behavior of an operator category. 연산자 범주의 간격과 배치 동작. */
    enum Category {
        /** Fallback when no entry is found. 사전 항목을 찾지 못한 경우. */
        DEFAULT(null, 5, 5, 0),
        /** A forced infix fallback that stops searching other forms. 다른 형태를 찾지 않는 강제 중위 기본값. */
        FORCE_DEFAULT(null, 5, 5, 0),
        /** Stretchy infix such as a right arrow. 오른쪽 화살표처럼 늘어나는 중위 연산자. */
        A(Form.INFIX, 5, 5, 1),
        /** Additive infix such as plus. 더하기처럼 덧셈에 쓰는 중위 연산자. */
        B(Form.INFIX, 4, 4, 0),
        /** Tightly spaced infix such as multiplication. 곱하기처럼 간격이 좁은 중위 연산자. */
        C(Form.INFIX, 3, 3, 0),
        /** Unspaced prefix such as unary plus. 단항 더하기처럼 간격 없는 전위 연산자. */
        D(Form.PREFIX, 0, 0, 0),
        /** Unspaced postfix such as factorial. 계승처럼 간격 없는 후위 연산자. */
        E(Form.POSTFIX, 0, 0, 0),
        /** Symmetric stretchy opening fence. 대칭으로 늘어나는 여는 구분자. */
        F(Form.PREFIX, 0, 0, 3),
        /** Symmetric stretchy closing fence. 대칭으로 늘어나는 닫는 구분자. */
        G(Form.POSTFIX, 0, 0, 3),
        /** Symmetric large integral operator. 대칭인 큰 적분 연산자. */
        H(Form.PREFIX, 3, 3, 6),
        /** Stretchy postfix such as an accent. 장식처럼 늘어나는 후위 연산자. */
        I(Form.POSTFIX, 0, 0, 1),
        /** Symmetric large operator with movable limits. 한계가 이동하는 대칭 큰 연산자. */
        J(Form.PREFIX, 3, 3, 14),
        /** Unspaced infix such as invisible multiplication. 보이지 않는 곱하기처럼 간격 없는 중위 연산자. */
        K(Form.INFIX, 0, 0, 0),
        /** Prefix with space on its left such as partial differential. 편미분기호처럼 왼쪽에 간격이 있는 전위 연산자. */
        L(Form.PREFIX, 3, 0, 0),
        /** Infix separator with trailing space. 뒤에 간격이 있는 중위 구분 기호. */
        M(Form.INFIX, 0, 3, 0);

        /** The required form of dictionary entries in this group. 이 범주에 속한 사전 항목의 형태. */
        private final Form form;
        /** The left space in eighteenth-em units. 1/18em 단위의 왼쪽 간격. */
        final int left;
        /** The right space in eighteenth-em units. 1/18em 단위의 오른쪽 간격. */
        final int right;
        /** Whether the operator can stretch. 늘어날 수 있는지 여부. */
        final boolean stretchy;
        /** Whether stretching is symmetric around the math axis. 수학 축을 기준으로 대칭인지 여부. */
        final boolean symmetric;
        /** Whether display style lays it out as a large operator. 표시 스타일에서 큰 연산자로 배치하는지 여부. */
        final boolean largeOp;
        /** Whether compact style may move its limits to side scripts. compact 스타일에서 한계를 옆첨자로 옮기는지 여부. */
        final boolean movableLimits;

        /**
         * Records one row of the category property table. 범주의 속성 표 한 행을 보관한다.
         * @param form the matching form / 일치하는 형태
         * @param left left spacing in eighteenth-em units / 1/18em 단위 왼쪽 간격
         * @param right right spacing in eighteenth-em units / 1/18em 단위 오른쪽 간격
         * @param flags stretchy, symmetric, largeop and movablelimits as successive bits / 늘이기, 대칭, 큰 연산자, 한계 이동 비트
         */
        Category(Form form, int left, int right, int flags) {
            this.form = form;
            this.left = left;
            this.right = right;
            this.stretchy = (flags & 1) != 0;
            this.symmetric = (flags & 2) != 0;
            this.largeOp = (flags & 4) != 0;
            this.movableLimits = (flags & 8) != 0;
        }
    }

    /** Categories in the same order as the generated range lists. 생성된 범위 배열과 같은 순서의 범주. */
    private static final Category[] DICTIONARY = Category.values();

    /** Prevents construction of the dictionary helpers. 사전 도우미의 인스턴스 생성을 막는다. */
    private MathOperators() {
    }

    /**
     * Looks up the requested form and falls back to the standard form order when allowed.
     * 요청한 형태를 찾고 허용되는 경우 규격에 정한 다른 형태를 차례로 확인한다.
     * @param content text of the operator / 연산자 텍스트
     * @param form requested or inferred form / 지정 또는 추정한 형태
     * @param explicit whether the author supplied a valid form / 작성자가 유효한 형태를 지정했는지 여부
     * @return the category of the operator / 연산자의 범주
     */
    static Category lookup(String content, Form form, boolean explicit) {
        int key = key(content);
        Category category = category(key, form);
        if (explicit || category != Category.DEFAULT) {
            return category;
        }
        category = category(key, Form.INFIX);
        if (category == Category.DEFAULT) {
            category = category(key, Form.POSTFIX);
        }
        return category == Category.DEFAULT ? category(key, Form.PREFIX) : category;
    }

    /**
     * Checks whether the operator stretches in the inline direction. 연산자가 인라인 방향으로 늘어나는지 확인한다.
     * @param content text of the operator / 연산자 텍스트
     * @return true when a single character has inline stretch axis / 한 글자의 늘이기 축이 인라인이면 true
     */
    static boolean stretchesInline(String content) {
        if (content.length() == 0) {
            return false;
        }
        int cp = content.codePointAt(0);
        return content.length() == Character.charCount(cp) && Arrays.binarySearch(MathOperatorData.INLINE_AXIS, cp) >= 0;
    }

    /**
     * Maps the supported UTF-16 strings to dictionary code points.
     * 지원하는 UTF-16 문자열을 사전 코드 포인트에 대응시킨다.
     * @param content operator text / 연산자 텍스트
     * @return dictionary key or -1 / 사전 키. 없으면 -1
     */
    private static int key(String content) {
        if (content.length() == 1) {
            char c = content.charAt(0);
            return c >= 0x0320 && c <= 0x03ff ? -1 : c;
        }
        if (content.length() != 2) {
            return -1;
        }
        char overlay = content.charAt(1);
        if (overlay == 0x0338 || overlay == 0x20d2) {
            return content.charAt(0);
        }
        int cp = content.codePointAt(0);
        if (cp == 0x1eef0 || cp == 0x1eef1) {
            return cp;
        }
        // 두 글자 ASCII 연산자는 생성한 표의 순서대로 예약 영역에 대응시킨다.
        for (int i = 0; i < MathOperatorData.ASCII_PAIRS.length; i++) {
            if (content.equals(MathOperatorData.ASCII_PAIRS[i])) {
                return 0x0320 + i;
            }
        }
        return -1;
    }

    /**
     * Searches the ranges of the matching categories. 형태가 같은 범주의 구간을 검색한다.
     * @param key dictionary code point / 사전 코드 포인트
     * @param form the form to search / 검색할 형태
     * @return matching category or DEFAULT / 일치하는 범주 또는 DEFAULT
     */
    private static Category category(int key, Form form) {
        if (key < 0) {
            return Category.DEFAULT;
        }
        if (form == Form.INFIX && (key == '|' || key == 0x223c)) {
            return Category.FORCE_DEFAULT;
        }
        if (form == Form.POSTFIX && (key == 0x1eef0 || key == 0x1eef1)) {
            return Category.I;
        }
        // 세 구문 형태 중 일치하는 범주만 검색한다.
        for (int i = 0; i < MathOperatorData.RANGES.length; i++) {
            Category candidate = DICTIONARY[Category.A.ordinal() + i];
            if (candidate.form == form && inRange(MathOperatorData.RANGES[i], key)) {
                return candidate;
            }
        }
        return Category.DEFAULT;
    }

    /**
     * Tests membership in a sorted list of inclusive pairs. 정렬된 양끝 포함 구간에 코드 포인트가 속하는지 확인한다.
     * @param ranges range starts and ends / 각 구간의 시작과 끝
     * @param key a code point / 코드 포인트
     * @return true when a range contains the code point / 포함하는 구간이 있으면 true
     */
    private static boolean inRange(int[] ranges, int key) {
        int low = 0;
        int high = ranges.length / 2 - 1;
        // 한 쌍을 한 단위로 이분 검색한다.
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (key < ranges[2 * mid]) {
                high = mid - 1;
            } else if (key > ranges[2 * mid + 1]) {
                low = mid + 1;
            } else {
                return true;
            }
        }
        return false;
    }
}
