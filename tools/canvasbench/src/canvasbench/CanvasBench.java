package canvasbench;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Benchmark of the 2D canvas and of the page frame processing (plan item P67-01). It uses the product JAR only.
 * <p>
 * Usage: <code>CanvasBench PAGES_DIR [--calls] [--list] [--page NAME] [--runs N] [--run-ms N] [--frames N] [--filter TEXT]</code>
 * <p>
 * 2D 캔버스와 페이지 프레임 처리의 벤치마크(계획 항목 P67-01). 제품 JAR 만 사용한다.
 * <p>
 * 사용법: <code>CanvasBench 페이지_디렉터리 [--calls] [--list] [--page 이름] [--runs N] [--run-ms N] [--frames N] [--filter 글]</code>
 */
public final class CanvasBench {

    /**
     * No instances.
     * <p>
     * 인스턴스를 만들지 않는다.
     */
    private CanvasBench() {
    }

    /**
     * Formats a number with two decimals.
     * <p>
     * 수를 소수 둘째 자리까지 적는다.
     *
     * @param v the number / 수
     * @return the text / 문자열
     */
    static String decimal(double v) {
        return String.format(Locale.ENGLISH, "%.2f", Double.valueOf(v));
    }

    /**
     * Program entry point. Exit code 0: measured, 1: a page did not finish, 2: usage error.
     * <p>
     * 프로그램 진입점. 종료 코드 0: 측정함, 1: 끝나지 않은 페이지가 있음, 2: 사용법 오류.
     *
     * @param args command line arguments / 명령줄 인수
     * @throws Exception on failure / 실패 시
     */
    public static void main(String[] args) throws Exception {
        boolean calls = false;
        boolean list = false;
        List<String> pages = new ArrayList<String>();
        int runs = 7;
        int runMillis = 150;
        int frames = 300;
        String filter = null;
        try {
            // 첫 인수(페이지 디렉터리) 뒤의 옵션을 해석한다.
            for (int i = 1; i < args.length; i++) {
                String a = args[i];
                if ("--calls".equals(a)) {
                    calls = true;
                } else if ("--list".equals(a)) {
                    list = true;
                } else if ("--page".equals(a)) {
                    pages.add(args[++i]);
                } else if ("--runs".equals(a)) {
                    runs = positive(args[++i]);
                } else if ("--run-ms".equals(a)) {
                    runMillis = positive(args[++i]);
                } else if ("--frames".equals(a)) {
                    frames = positive(args[++i]);
                } else if ("--filter".equals(a)) {
                    filter = args[++i];
                } else {
                    throw new IllegalArgumentException("unknown option " + a);
                }
            }
            if (args.length == 0 || !new File(args[0]).isDirectory() || (!calls && !list && pages.isEmpty())) {
                throw new IllegalArgumentException("nothing to measure");
            }
        } catch (RuntimeException e) {
            System.err.println("[ERROR] " + e.getMessage());
            System.err.println("usage: CanvasBench PAGES_DIR [--calls] [--list] [--page NAME] [--runs N] [--run-ms N] [--frames N] [--filter TEXT]");
            System.exit(2);
            return;
        }
        System.out.println("runtime|java=" + System.getProperty("java.version") + "|vendor=" + System.getProperty("java.vendor") + "|vm="
                + System.getProperty("java.vm.name") + "|max_heap_bytes=" + Runtime.getRuntime().maxMemory());
        if (calls) {
            new CallBench(runMillis, runs, filter).run();
        }
        if (list) {
            ListBench.run(3000, Math.max(15, runs));
        }
        boolean ok = true;
        // 지정한 페이지를 차례로 잰다.
        for (int i = 0; i < pages.size(); i++) {
            ok &= PageBench.run(new File(args[0]), pages.get(i), frames);
        }
        System.exit(ok ? 0 : 1);
    }

    /**
     * Parses a positive count.
     * <p>
     * 양수를 해석한다.
     *
     * @param text the text / 글
     * @return the count / 수
     */
    private static int positive(String text) {
        int n = Integer.parseInt(text);
        if (n < 1) {
            throw new IllegalArgumentException("count out of range: " + text);
        }
        return n;
    }
}
