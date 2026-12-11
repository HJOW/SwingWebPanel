package html5audit;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.html.HtmlParser;
import org.duckdns.hjow.swingwebpanel.html.TreeDump;

/**
 * Compares HTML5 parser output with a local html5lib tree-construction corpus.
 * HTML5 파서 결과를 로컬 html5lib 트리 생성 사례와 대조한다.
 */
public final class Html5Audit {

    /** Maximum length emitted behind a mismatch. 불일치 뒤에 출력할 최대 문자열 길이. */
    private static final int MAX_DETAIL = 240;

    /** Number of numbered cases. 번호를 매긴 사례 수. */
    private int cases;
    /** Number of parser runs. 파서를 실행한 횟수. */
    private int runs;
    /** Number of parser runs that disagreed with the fixture. 시험 자료와 결과가 다른 실행 수. */
    private int failures;
    /** UTF-8 report including the first difference of every failure. 각 실패의 첫 차이가 담긴 UTF-8 보고서. */
    private final PrintWriter report;

    /**
     * Creates an audit with the given report destination. 지정한 보고서 출력 대상으로 검사를 만든다.
     * @param report report destination / 보고서 출력 대상
     */
    private Html5Audit(PrintWriter report) {
        this.report = report;
    }

    /**
     * Runs a file or directory and reports aggregate results. 파일 또는 디렉터리를 검사하고 합계 결과를 보고한다.
     * @param args one directory or file / 디렉터리 또는 파일 한 개
     * @throws IOException if UTF-8 output or an input file cannot be read / UTF-8 출력 또는 입력 파일을 처리하지 못하면
     */
    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            System.err.println("Usage: Html5Audit <tree-construction-directory | file.dat>");
            System.exit(2);
        }
        PrintWriter writer = new PrintWriter(new OutputStreamWriter(System.out, "UTF-8"), true);
        Html5Audit audit = new Html5Audit(writer);
        try {
            audit.audit(new File(args[0]));
        } catch (IOException badInput) {
            writer.println("ERROR " + badInput.getMessage());
            System.exit(2);
        }
        writer.println("cases=" + audit.cases + " runs=" + audit.runs + " passed=" + (audit.runs - audit.failures) + " failed=" + audit.failures);
        System.exit(audit.failures == 0 ? 0 : 1);
    }

    /**
     * Runs one file or the released, nonscripted files in the given directory.
     * 파일 하나 또는 해당 디렉터리의 확정된 스크립트 비실행 사례를 검사한다.
     * @param input the fixture path / 시험 자료 경로
     * @throws IOException if the input is invalid or unreadable / 입력이 잘못됐거나 읽을 수 없으면
     */
    private void audit(File input) throws IOException {
        if (input.isFile()) {
            auditFile(input);
        } else {
            File[] files = input.listFiles();
            if (files == null) {
                throw new IOException("no such readable directory: " + input);
            }
            Arrays.sort(files);
            // 확정되지 않은 변경과 스크립트를 실제로 실행하는 하위 디렉터리는 자동 합계에서 제외한다.
            for (File file : files) {
                if (file.isFile() && file.getName().endsWith(".dat") && !file.getName().startsWith("pending-")) {
                    auditFile(file);
                }
            }
        }
        if (cases == 0) {
            throw new IOException("no tree-construction cases: " + input);
        }
    }

    /**
     * Compares all registered cases in a fixture file. 시험 자료 파일에 등록된 사례를 모두 대조한다.
     * @param file the input fixture / 입력 시험 자료
     * @throws IOException if a case header or boundary is invalid / 사례의 머리 또는 범위 표기가 잘못됐으면
     */
    private void auditFile(File file) throws IOException {
        List<String> lines = read(file);
        int index = 0;
        int perFile = 0;
        int firstFailure = failures;
        // 원문, 오류 진단부, 예상 트리의 구분을 유지하며 사례별로 읽는다.
        while (index < lines.size()) {
            int start = index;
            if (!"#data".equals(lines.get(index))) {
                throw new IOException(location(file, index) + " expected #data");
            }
            int errors = directive(lines, index + 1, "#errors");
            int tree = errors < 0 ? -1 : directive(lines, errors + 1, "#document");
            if (tree < 0) {
                throw new IOException(location(file, index) + " incomplete case");
            }
            String data = join(lines, start + 1, errors);
            String context = null;
            boolean enabled = true;
            boolean disabled = true;
            // 두 상태 중 하나만 지정한 경우 해당 상태에서만 파싱한다.
            for (int j = errors + 1; j < tree; j++) {
                String line = lines.get(j);
                if ("#document-fragment".equals(line) && j + 1 < tree) {
                    context = lines.get(++j);
                } else if ("#script-off".equals(line)) {
                    enabled = false;
                } else if ("#script-on".equals(line)) {
                    disabled = false;
                }
            }
            index = directive(lines, tree + 1, "#data");
            if (index < 0) {
                index = lines.size();
            }
            int end = index;
            // 사례 사이의 빈 줄만 제거한다.
            while (end > tree + 1 && lines.get(end - 1).length() == 0) {
                end--;
            }
            String expected = join(lines, tree + 1, end);
            perFile++;
            cases++;
            if (enabled) {
                compare(file, start, data, context, true, expected);
            }
            if (disabled) {
                compare(file, start, data, context, false, expected);
            }
        }
        report.println("FILE " + file.getName() + " cases=" + perFile + " failed-runs=" + (failures - firstFailure));
    }

    /**
     * Reads a fixture as literal UTF-8 lines. 시험 자료를 UTF-8 원문 줄로 읽는다.
     * @param file the input fixture / 입력 시험 자료
     * @return the lines / 원문 줄
     * @throws IOException if the fixture cannot be read / 시험 자료를 읽지 못하면
     */
    private static List<String> read(File file) throws IOException {
        InputStreamReader reader = new InputStreamReader(new FileInputStream(file), "UTF-8");
        StringBuilder text = new StringBuilder();
        try {
            char[] buffer = new char[4096];
            int count;
            // 기대 텍스트 안의 실제 CR을 보존하고 LF만 자료의 행 구분으로 읽는다.
            while ((count = reader.read(buffer)) != -1) {
                text.append(buffer, 0, count);
            }
        } finally {
            reader.close();
        }
        return Arrays.asList(text.toString().split("\n", -1));
    }

    /**
     * Finds the next complete directive line. 다음 지시어 한 줄을 찾는다.
     * @param lines fixture contents / 시험 자료의 줄
     * @param start where to search / 검색 시작 위치
     * @param marker directive text / 지시어 텍스트
     * @return the line index or -1 / 줄 인덱스. 없으면 -1
     */
    private static int directive(List<String> lines, int start, String marker) {
        // 정확히 일치하는 줄을 찾는다.
        for (int i = start; i < lines.size(); i++) {
            if (marker.equals(lines.get(i))) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Joins a range of lines with literal line feeds. 줄 범위를 실제 줄바꿈 문자로 이어 붙인다.
     * @param lines fixture contents / 시험 자료의 줄
     * @param start first included line / 첫 포함 줄
     * @param end first excluded line / 첫 제외 줄
     * @return the joined text / 이어 붙인 텍스트
     */
    private static String join(List<String> lines, int start, int end) {
        StringBuilder text = new StringBuilder();
        // 마지막 데이터 줄 뒤에는 별도의 줄바꿈을 붙이지 않는다.
        for (int i = start; i < end; i++) {
            if (i > start) {
                text.append('\n');
            }
            text.append(lines.get(i));
        }
        return text.toString();
    }

    /**
     * Parses and compares a single document or fragment. 문서 또는 조각 하나를 파싱해 비교한다.
     * @param file original fixture / 원본 시험 자료
     * @param line offset of its case header / 사례 머리의 줄 인덱스
     * @param data HTML source / HTML 원문
     * @param context fragment element name with optional namespace, or null / 선택적 네임스페이스가 붙은 조각 요소 이름. 없으면 null
     * @param scripting whether scripting is enabled for parsing / 파서에서 스크립트 플래그를 켤지 여부
     * @param expected expected tree without the terminal newline / 끝 줄바꿈이 없는 예상 트리
     */
    private void compare(File file, int line, String data, String context, boolean scripting, String expected) {
        runs++;
        String location = location(file, line) + " script=" + scripting;
        try {
            String actual = TreeDump.dumpChildren(parse(data, context, scripting), false);
            // 예상 트리 표기에 없는 덤프의 마지막 줄바꿈 하나만 뺀다.
            if (actual.endsWith("\n")) {
                actual = actual.substring(0, actual.length() - 1);
            }
            if (!expected.equals(actual)) {
                failures++;
                int offset = 0;
                // 양쪽 문자열의 공통 접두사 뒤부터 불일치를 표시한다.
                while (offset < Math.min(expected.length(), actual.length()) && expected.charAt(offset) == actual.charAt(offset)) {
                    offset++;
                }
                report.println("FAIL " + location + " offset=" + offset + " expected=" + detail(expected, offset) + " actual=" + detail(actual, offset));
            }
        } catch (RuntimeException failure) {
            failures++;
            report.println("FAIL " + location + " " + failure);
        }
    }

    /**
     * Uses the browser's normal document and fragment parsers. 브라우저의 일반 문서 및 조각 파서를 사용한다.
     * @param data HTML markup / HTML 마크업
     * @param context fragment element name with optional namespace, or null / 선택적 네임스페이스가 붙은 조각 요소 이름. 없으면 null
     * @param scripting whether scripting is enabled / 스크립트 플래그 사용 여부
     * @return document or fragment root / 문서 또는 조각 루트
     */
    private static Node parse(String data, String context, boolean scripting) {
        if (context == null) {
            return HtmlParser.parseDocument(data, "about:blank", null, scripting);
        }
        Document doc = HtmlParser.parseDocument("<!doctype html>", "about:blank", null, scripting);
        String namespace = Namespaces.HTML;
        String name = context;
        // 외부 문맥에는 자료가 지정한 SVG 또는 MathML 네임스페이스를 사용한다.
        if (context.startsWith("svg ")) {
            namespace = Namespaces.SVG;
            name = context.substring(4);
        } else if (context.startsWith("math ")) {
            namespace = Namespaces.MATHML;
            name = context.substring(5);
        }
        return HtmlParser.parseFragment(doc.createElementInternal(namespace, null, name), data, scripting);
    }

    /**
     * Formats a fixture location in the report. 보고서에 쓸 시험 자료의 위치를 만든다.
     * @param file fixture / 시험 자료
     * @param line zero-based line index / 0부터 시작하는 줄 인덱스
     * @return file name and one-based line / 파일 이름과 1부터 시작하는 줄 번호
     */
    private static String location(File file, int line) {
        return file.getName() + ":" + (line + 1);
    }

    /**
     * Limits the report excerpt and escapes its line delimiters. 보고서 발췌 길이를 제한하고 줄 구분 문자를 이스케이프한다.
     * @param text original tree / 원래 트리
     * @param offset offset of the first difference / 첫 차이의 오프셋
     * @return a bounded single-line excerpt / 길이를 제한한 한 줄 발췌
     */
    private static String detail(String text, int offset) {
        return '"' + text.substring(offset, Math.min(text.length(), offset + MAX_DETAIL))
                .replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r") + '"';
    }
}
