package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Maps zero-based PDF page indices to document display labels. / 0부터 시작하는 PDF 쪽 번호를 문서의 표시 레이블로 바꾼다. */
final class PdfPageLabels {
    /** Individual label character budget including any prefix. / 접두어를 포함한 개별 레이블 문자 한도. */
    private static final int MAX_LENGTH = 4096;
    /** Roman numeral values in greedy conversion order. / 먼저 선택하는 순서대로 나열한 로마 숫자 값. */
    private static final int[] ROMAN_VALUES = { 1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1 };
    /** Roman numeral symbols associated with the greedy values. / 먼저 선택하는 값에 대응하는 로마 숫자 기호. */
    private static final String[] ROMAN_SYMBOLS = { "M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I" };

    /** Number of pages that can receive a label. / 레이블을 붙일 수 있는 쪽 수. */
    private final int pageCount;
    /** Ordered range definitions keyed by their starting page. / 시작 쪽을 키로 쓰는 정렬된 범위 정의. */
    private final TreeMap<Integer, Range> ranges = new TreeMap<Integer, Range>();

    /** Resolves a validated page label tree once for the document. / 문서에서 검증한 쪽 레이블 트리를 한 번 해석한다.
     * @param file document used to resolve label properties / 레이블 속성을 해석하는 문서
     * @param catalog document containing the page count and label tree / 쪽 수와 레이블 트리가 있는 문서
     * @throws IOException on invalid or oversized label definitions / 레이블 정의가 잘못됐거나 한도를 넘을 때
     */
    PdfPageLabels(PdfFile file, PdfCatalog catalog) throws IOException {
        pageCount = catalog.pages().size();
        if (PdfCatalog.missing(file.resolve(catalog.entries().get("PageLabels")))) {
            return;
        }
        PdfTree tree = catalog.numbers("PageLabels");
        if (tree.number(0) == null || tree.numberAtOrBefore(Long.MAX_VALUE) >= pageCount) {
            throw PdfLexer.error("PDF PageLabels must start at page zero and refer to document pages", 0);
        }
        long retained = 0;
        // 각 시작 쪽에 있는 사전만 읽어서 한 범위의 모든 쪽에서 공유한다.
        for (int page = 0; page < pageCount; page++) {
            PdfInput.checkInterrupted();
            PdfObject definition = tree.number(page);
            if (definition != null) {
                Range range = new Range(file, definition);
                retained += 96 + 2L * range.prefix.length();
                if (retained > PdfFilters.outputLimit() / 4L) {
                    throw PdfLexer.limit("PDF page label metadata exceeds its memory budget", 0);
                }
                ranges.put(Integer.valueOf(page), range);
            }
        }
    }

    /** Produces the label for an existing zero-based page index. / 존재하는 0부터 시작하는 쪽 번호의 레이블을 만든다.
     * @param page zero-based page index / 0부터 시작하는 쪽 번호
     * @return document label or ordinary one-based page number / 문서 레이블 또는 일반적인 1부터 시작하는 쪽 번호
     * @throws PdfException when the label exceeds its length or number budget / 레이블 길이 또는 번호가 한도를 넘을 때
     */
    String label(int page) throws PdfException {
        if (page < 0 || page >= pageCount) {
            throw new IndexOutOfBoundsException("PDF page index " + page);
        }
        if (ranges.isEmpty()) {
            return Integer.toString(page + 1);
        }
        Integer first = ranges.floorKey(Integer.valueOf(page));
        return ranges.get(first).label(page - first.intValue());
    }

    /** Immutable label parameters shared by a consecutive list of pages. / 연속한 쪽에서 함께 쓰는 불변 레이블 매개변수. */
    private static final class Range {
        /** Optional numbering style, with a zero character for prefix-only labels. / 선택 번호 양식, 접두어만 쓰는 경우 0 문자. */
        private final char style;
        /** Unicode prefix shared by all labels in the range. / 범위의 모든 레이블에서 공유하는 유니코드 접두어. */
        final String prefix;
        /** Positive first number, independent of physical page position. / 물리적인 쪽 위치와 무관한 양의 첫 번호. */
        private final long start;

        /** Reads a page label dictionary and its optional values. / 쪽 레이블 사전과 선택 값을 읽는다.
         * @param file document used to resolve indirect values / 간접 값을 해석하는 문서
         * @param raw label dictionary or its reference / 레이블 사전 또는 참조
         * @throws IOException on malformed values or an excessive prefix / 값이 잘못되었거나 접두어 길이가 한도를 넘을 때
         */
        Range(PdfFile file, PdfObject raw) throws IOException {
            Map<String, PdfObject> dictionary = PdfCatalog.dictionary(file.resolve(raw), "PageLabel");
            PdfObject type = file.resolve(dictionary.get("Type"));
            if (!PdfCatalog.missing(type) && (type.type != PdfObject.Type.NAME || !"PageLabel".equals(type.name()))) {
                throw PdfLexer.error("Invalid PDF PageLabel Type", 0);
            }
            PdfObject format = file.resolve(dictionary.get("S"));
            if (!PdfCatalog.missing(format) && (format.type != PdfObject.Type.NAME || format.name().length() != 1
                    || "DRrAa".indexOf(format.name().charAt(0)) < 0)) {
                throw PdfLexer.error("Invalid PDF PageLabel numbering style", 0);
            }
            style = PdfCatalog.missing(format) ? 0 : format.name().charAt(0);
            PdfObject label = file.resolve(dictionary.get("P"));
            if (!PdfCatalog.missing(label) && label.type != PdfObject.Type.STRING) {
                throw PdfLexer.error("Invalid PDF PageLabel prefix", 0);
            }
            if (PdfCatalog.missing(label)) {
                prefix = "";
            } else {
                byte[] bytes = label.stringBytes();
                if (bytes.length > MAX_LENGTH * 4) {
                    throw PdfLexer.limit("PDF page label exceeds its length budget", 0);
                }
                prefix = PdfTextStrings.decode(bytes);
                if (prefix.length() > MAX_LENGTH) {
                    throw PdfLexer.limit("PDF page label exceeds its length budget", 0);
                }
            }
            PdfObject first = file.resolve(dictionary.get("St"));
            if (!PdfCatalog.missing(first) && (first.type != PdfObject.Type.INTEGER || first.integerValue() < 1)) {
                throw PdfLexer.error("Invalid PDF PageLabel starting value", 0);
            }
            start = PdfCatalog.missing(first) ? 1 : first.integerValue();
        }

        /** Formats the relative page number using this range. / 이 범위의 상대 쪽 번호를 서식에 맞게 변환한다.
         * @param offset pages after the range start / 범위 시작부터 떨어진 쪽 수
         * @return prefixed formatted label / 접두어를 붙인 레이블
         * @throws PdfException when the number or label would exceed its budget / 번호나 레이블이 한도를 넘을 때
         */
        String label(int offset) throws PdfException {
            if (style == 0) {
                return prefix;
            }
            if (start > Long.MAX_VALUE - offset) {
                throw PdfLexer.limit("PDF page label number exceeds its range", 0);
            }
            long number = start + offset;
            String suffix;
            switch (style) {
                case 'D':
                    suffix = Long.toString(number);
                    break;
                case 'R': case 'r':
                    suffix = roman(number, MAX_LENGTH - prefix.length());
                    if (style == 'r') {
                        suffix = suffix.toLowerCase(Locale.ENGLISH);
                    }
                    break;
                default:
                    // A에서 Z를 한 번씩 쓴 뒤 AA에서 ZZ로 진행하는 같은 문자 반복 규칙이다.
                    long count = (number - 1) / 26 + 1;
                    if (count > MAX_LENGTH - prefix.length()) {
                        throw PdfLexer.limit("PDF page label exceeds its length budget", 0);
                    }
                    char letter = (char) (style + (number - 1) % 26);
                    StringBuilder repeated = new StringBuilder((int) count);
                    // 해당 번호의 알파벳을 글자 수만큼 반복한다.
                    for (int i = 0; i < count; i++) {
                        repeated.append(letter);
                    }
                    suffix = repeated.toString();
            }
            if (suffix.length() > MAX_LENGTH - prefix.length()) {
                throw PdfLexer.limit("PDF page label exceeds its length budget", 0);
            }
            return prefix + suffix;
        }
    }

    /** Converts a positive value to bounded Roman numerals. / 양수를 길이 한도 안에서 로마 숫자로 바꾼다.
     * @param number positive number / 양수
     * @param limit maximum output characters / 최대 출력 문자 수
     * @return uppercase Roman numeral / 대문자 로마 숫자
     * @throws PdfException when the resulting label exceeds the character budget / 결과 레이블이 문자 한도를 넘을 때
     */
    private static String roman(long number, int limit) throws PdfException {
        if (number / 1000 > limit) {
            throw PdfLexer.limit("PDF page label exceeds its length budget", 0);
        }
        StringBuilder numeral = new StringBuilder();
        // 큰 단위부터 차감하면서 IV·IX처럼 두 글자인 차감 표기도 함께 처리한다.
        for (int i = 0; i < ROMAN_VALUES.length; i++) {
            while (number >= ROMAN_VALUES[i]) {
                numeral.append(ROMAN_SYMBOLS[i]);
                number -= ROMAN_VALUES[i];
            }
        }
        return numeral.toString();
    }
}
