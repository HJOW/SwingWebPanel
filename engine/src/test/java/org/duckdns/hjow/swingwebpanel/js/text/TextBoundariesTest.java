package org.duckdns.hjow.swingwebpanel.js.text;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks default segmentation with focused examples and the original Unicode conformance corpus. / 대표 입력과 유니코드 원본 적합성 모음의 기본 분할을 검증한다. */
public final class TextBoundariesTest {
    /** Creates the boundary test suite. / 경계 시험 모음을 만든다. */
    public TextBoundariesTest() {
    }

    /** Checks combining marks, Hangul Jamo, Indian linkers, regional flags and chained pictographs. / 결합 문자, 한글 자모, 인도계 연결자, 국기 및 연결 그림 문자를 검증한다. */
    public void testGraphemeBoundaries() {
        check("á각क्क🇰🇷👩\u200d🚀", "grapheme", new int[] {0, 2, 5, 8, 12, 17});
    }

    /** Checks letters with internal punctuation, grouping punctuation and consecutive words. / 내부 구두점이 있는 문자와 숫자, 연속 단어를 검증한다. */
    public void testWordBoundaries() {
        check("can't 12,345", "word", new int[] {0, 5, 6, 12});
    }

    /** Checks numeric dots, terminal punctuation, and ignored intervening text. / 숫자의 점, 문장 종결 부호 및 그 사이에서 무시할 문자를 검증한다. */
    public void testSentenceBoundaries() {
        check("It is 4.2. Next sentence!", "sentence", new int[] {0, 11, 25});
    }

    /** Reads every conformance case from the Unicode 18.0.0 auxiliary corpus. / Unicode 18.0.0 보조 자료의 적합성 사례를 모두 읽는다. */
    public static void main(String[] args) throws IOException {
        File input = new File(args[0]);
        int failures = corpus(new File(input, "GraphemeBreakTest.txt"), "grapheme");
        failures += corpus(new File(input, "WordBreakTest.txt"), "word");
        failures += corpus(new File(input, "SentenceBreakTest.txt"), "sentence");
        if (failures != 0) {
            throw new AssertionError("Unicode text boundary failures: " + failures);
        }
    }

    /** Converts each corpus line from scalar values and boundary markers to UTF-16 offsets. / 각 적합성 행의 스칼라 값과 경계 표시를 UTF-16 위치로 변환한다. */
    private static int corpus(File file, String granularity) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
        int count = 0;
        int failures = 0;
        int lineNumber = 0;
        try {
            String line;
            while ((line = reader.readLine()) != null) { // 각 행의 주석을 제외한 적합성 입력을 확인한다.
                lineNumber++;
                String source = line.split("#", 2)[0].trim();
                if (source.length() == 0) {
                    continue;
                }
                StringBuilder text = new StringBuilder();
                List<Integer> expected = new ArrayList<Integer>();
                for (String item : source.split("\\s+")) { // 유니코드 경계 표시와 16진 스칼라 값을 분리한다.
                    if ("÷".equals(item)) {
                        expected.add(text.length());
                    } else if (!"×".equals(item)) {
                        text.appendCodePoint(Integer.parseInt(item, 16));
                    }
                }
                int[] actual = TextBoundaries.find(text.toString(), granularity);
                count++;
                if (!Arrays.toString(actual).equals(expected.toString())) {
                    failures++;
                    if (failures < 10) {
                        System.err.println(file.getName() + ":" + lineNumber + " " + source + " expected " + expected + ", got " + Arrays.toString(actual));
                    }
                }
            }
        } finally {
            reader.close();
        }
        System.out.println(file.getName() + ": " + (count - failures) + " passed, " + failures + " failed");
        return failures;
    }

    /** Compares UTF-16 offsets from a focused string input. / 집중 사례 문자열의 UTF-16 위치를 비교한다. */
    private static void check(String input, String granularity, int[] expected) {
        Check.equal(Arrays.toString(expected), Arrays.toString(TextBoundaries.find(input, granularity)), granularity + " boundaries");
    }
}
