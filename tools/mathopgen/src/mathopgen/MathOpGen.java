package mathopgen;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Generates browser data from the pinned MathML Core Appendix B tables.
 * 판본을 고정한 MathML Core 부록 B 표에서 브라우저 데이터를 생성한다.
 */
public final class MathOpGen {

    /** The source of the operator tables. 연산자 표의 원본 주소. */
    private static final String SOURCE = "https://www.w3.org/TR/2025/CR-mathml-core-20250624/";
    /** A line of Figure 25: declared count, ranges and single category letter. 그림 25의 한 줄로, 개수와 구간과 범주 글자를 읽는다. */
    private static final Pattern GROUP = Pattern.compile("^(\\d+) entries.*? in (?:infix|prefix|postfix) form: (.*), ([A-M])$");
    /** A code point or range in a figure entry. 표 항목의 코드 포인트 또는 범위. */
    private static final Pattern RANGE = Pattern.compile("U\\+([0-9A-F]+)(?:\\p{Pd}U\\+([0-9A-F]+))?");
    /** A two-character ASCII operator in the special table. 특수 표에 기록된 두 글자 ASCII 연산자. */
    private static final Pattern PAIR = Pattern.compile("'([ -~]{2})'");

    /** Prevents construction of the generator. 생성기의 인스턴스 생성을 막는다. */
    private MathOpGen() {
    }

    /**
     * Parses figures 24, 25 and 28 and writes a deterministic source file.
     * 그림 24, 25, 28을 파싱하고 재현 가능한 소스 파일을 쓴다.
     * @param args input text, webfetch metadata and output directory / 입력 텍스트, webfetch 메타데이터, 출력 디렉터리
     * @throws IOException if input or output is invalid or inaccessible / 입출력이 잘못됐거나 접근할 수 없을 때
     */
    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("Usage: MathOpGen mathml-core.txt webfetch.meta output-directory");
            System.exit(1);
        }
        String date = retrievalDate(new File(args[1]));
        String[] groups = new String[13];
        List<String> pairs = new ArrayList<String>();
        List<String> inline = new ArrayList<String>();
        boolean inAxisList = false;
        int lastAxis = -1;
        int entries = 0;
        BufferedReader reader = read(new File(args[0]));
        try {
            String line;
            // 표의 요약 행과 늘이기 축의 코드 포인트 목록을 읽는다.
            while ((line = reader.readLine()) != null) {
                Matcher group = GROUP.matcher(line);
                if (line.startsWith("Operators_2_ascii_chars18 entries")) {
                    Matcher pair = PAIR.matcher(line);
                    // 원본 순서가 예약 코드 포인트에 대응하므로 바꾸지 않는다.
                    while (pair.find()) {
                        pairs.add(pair.group(1));
                    }
                } else if (group.matches()) {
                    int category = group.group(3).charAt(0) - 'A';
                    if (groups[category] != null) {
                        throw new IOException("Duplicate operator category " + group.group(3));
                    }
                    int expected = Integer.parseInt(group.group(1));
                    groups[category] = ranges(group.group(2), expected);
                    entries += expected;
                } else if (line.equals("U+003D,")) {
                    inAxisList = true;
                    lastAxis = 0x003d;
                    inline.add("0x003D");
                } else if (inAxisList && line.startsWith("Figure 28 Sorted list")) {
                    break;
                } else if (inAxisList) {
                    if (!line.matches("U\\+[0-9A-F]+,")) {
                        throw new IOException("Invalid stretch axis entry " + line);
                    }
                    String hex = line.substring(2, line.length() - 1);
                    int cp = Integer.parseInt(hex, 16);
                    if (cp <= lastAxis || !Character.isValidCodePoint(cp)) {
                        throw new IOException("Unsorted or invalid stretch axis entry " + line);
                    }
                    lastAxis = cp;
                    inline.add("0x" + hex);
                }
            }
        } finally {
            reader.close();
        }
        if (entries != 725 || pairs.size() != 18 || inline.size() != 246) {
            throw new IOException("Unexpected appendix counts: " + entries + " categories, " + pairs.size() + " pairs, " + inline.size() + " stretch axes");
        }
        write(new File(args[2], "MathOperatorData.java"), date, groups, pairs, inline);
        System.out.println("Generated 725 operator entries, 18 ASCII pairs and " + inline.size() + " stretch axes.");
    }

    /**
     * Opens a UTF-8 input. UTF-8 입력을 연다.
     * @param path source file / 입력 파일
     * @return reader that the caller closes / 호출자가 닫는 리더
     * @throws IOException if opening fails / 열지 못할 때
     */
    private static BufferedReader read(File path) throws IOException {
        return new BufferedReader(new InputStreamReader(new FileInputStream(path), "UTF-8"));
    }

    /**
     * Verifies the pinned source and returns the date recorded by webfetch. 고정한 원본 주소를 확인하고 조회 날짜를 반환한다.
     * @param file webfetch metadata / webfetch 메타데이터
     * @return retrieval date / 조회 날짜
     * @throws IOException if metadata is invalid / 메타데이터가 잘못됐을 때
     */
    private static String retrievalDate(File file) throws IOException {
        boolean matchesSource = false;
        String date = null;
        BufferedReader reader = read(file);
        try {
            String line;
            // 메타데이터에서 고정 주소와 조회 날짜만 보관한다.
            while ((line = reader.readLine()) != null) {
                if (line.equals("# source-url: " + SOURCE)) {
                    matchesSource = true;
                } else if (line.matches("# retrieved: [0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                    date = line.substring(13);
                }
            }
        } finally {
            reader.close();
        }
        if (!matchesSource || date == null) {
            throw new IOException("Metadata must identify " + SOURCE + " and its retrieval date");
        }
        return date;
    }

    /**
     * Parses ordered ranges and checks the listed entry count.
     * 오름차순의 구간을 읽고 표에 적힌 항목 개수를 확인한다.
     * @param text the figure's range list / 표의 구간 목록
     * @param expected expected expanded count / 펼쳤을 때의 예상 개수
     * @return comma-separated pair constants / 쉼표로 구분한 구간 시작·끝 상수
     * @throws IOException if any range or count is invalid / 구간이나 개수가 잘못됐을 때
     */
    private static String ranges(String text, int expected) throws IOException {
        StringBuilder out = new StringBuilder();
        Matcher matcher = RANGE.matcher(text);
        int previous = -1;
        int count = 0;
        // 구간을 펼친 개수를 확인하되 출력은 압축된 시작·끝 쌍으로 유지한다.
        while (matcher.find()) {
            String low = matcher.group(1);
            String high = matcher.group(2) == null ? low : matcher.group(2);
            int start = Integer.parseInt(low, 16);
            int end = Integer.parseInt(high, 16);
            if (start <= previous || end < start || end > 0xffff) {
                throw new IOException("Unsorted operator range: " + matcher.group());
            }
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append("0x").append(low).append(", 0x").append(high);
            count += end - start + 1;
            previous = end;
        }
        if (count != expected) {
            throw new IOException("Expected " + expected + " entries but parsed " + count);
        }
        return out.toString();
    }

    /**
     * Writes the browser constants. 브라우저 상수 소스를 쓴다.
     * @param destination Java output file / Java 출력 파일
     * @param date retrieval date / 조회 날짜
     * @param groups individual category ranges / 범주별 구간
     * @param pairs ASCII pairs / 두 글자 ASCII 연산자
     * @param inline inline-axis code points / 인라인 늘이기 축의 코드 포인트
     * @throws IOException if output cannot be written / 출력할 수 없을 때
     */
    private static void write(File destination, String date, String[] groups, List<String> pairs, List<String> inline) throws IOException {
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(destination), "UTF-8"));
        try {
            writer.write("package org.duckdns.hjow.swingwebpanel.layout;\n\n"
                    + "/**\n * Generated from MathML Core CR 2025-06-24, Appendix B.1, retrieved " + date + ".\n"
                    + " * MathML Core 부록 B.1에서 생성한 연산자 표이다.\n * @see <a href=\"" + SOURCE + "#operator-dictionary\">MathML Core</a>\n */\n"
                    + "final class MathOperatorData {\n\n"
                    + "    /** Two-character ASCII operators in dictionary order. 사전 순서의 두 글자 ASCII 연산자. */\n"
                    + "    static final String[] ASCII_PAIRS = {");
            // 예약 문자에 대응하는 ASCII 항목을 순서대로 출력한다.
            for (int i = 0; i < pairs.size(); i++) {
                writer.write(i % 9 == 0 ? "\n        " : " ");
                writer.write("\"" + pairs.get(i) + "\",");
            }
            writer.write("\n    };\n\n    /** Inclusive code point ranges for categories A through M. 범주 A~M의 양끝을 포함하는 코드 포인트 구간. */\n"
                    + "    static final int[][] RANGES = {\n");
            // 범주마다 구간을 한 배열에 쓴다.
            for (int i = 0; i < groups.length; i++) {
                writer.write("        { // " + (char) ('A' + i));
                String[] constants = groups[i].split(", ");
                // 한 줄에 네 구간씩 써서 구간의 시작과 끝이 나뉘지 않게 한다.
                for (int j = 0; j < constants.length; j++) {
                    writer.write(j % 8 == 0 ? "\n            " : " ");
                    writer.write(constants[j] + ",");
                }
                writer.write("\n        },\n");
            }
            writer.write("    };\n\n    /** Sorted code points that stretch inline. 인라인으로 늘어나는 문자들의 정렬된 코드 포인트. */\n"
                    + "    static final int[] INLINE_AXIS = {");
            // 12개씩 한 줄에 써서 입력과 대조할 수 있게 한다.
            for (int i = 0; i < inline.size(); i++) {
                writer.write(i % 12 == 0 ? "\n        " : " ");
                writer.write(inline.get(i) + ",");
            }
            writer.write("\n    };\n\n    /** Prevents construction of the data holder. 데이터 클래스의 인스턴스 생성을 막는다. */\n"
                    + "    private MathOperatorData() {\n    }\n}\n");
        } finally {
            writer.close();
        }
    }
}
