package org.duckdns.hjow.swingwebpanel.media.image.svg;

/** Interpolates compatible SVG path command lists. / 구조가 일치하는 SVG 경로 명령 목록을 보간한다. */
final class SvgAnimatedPath {
    /** Prevents construction. / 인스턴스 생성을 막는다. */
    private SvgAnimatedPath() {
    }

    /** Interpolates matching operands, or returns null when the command lists differ. / 대응 피연산자를 보간한다. 명령 목록이 다르면 null을 반환한다. */
    static String interpolate(String first, String second, double ratio) {
        SvgScanner left = new SvgScanner(first);
        SvgScanner right = new SvgScanner(second);
        char previous = 0;
        StringBuilder result = new StringBuilder();
        while (true) { // 명시 명령과 생략되어 반복되는 명령을 같은 방식으로 비교한다.
            left.skipWsAndCommas();
            right.skipWsAndCommas();
            if (left.atEnd() || right.atEnd()) {
                return left.atEnd() && right.atEnd() ? result.toString() : null;
            }
            char a = command(left, previous);
            char b = command(right, previous);
            if (a == 0 || a != b || previous == 0 && Character.toUpperCase(a) != 'M') {
                return null;
            }
            char kind = Character.toUpperCase(a);
            double[] x = SvgPath.arguments(left, kind);
            double[] y = SvgPath.arguments(right, kind);
            if (x == null || y == null) {
                return null;
            }
            result.append(a);
            for (int i = 0; i < x.length; i++) { // 호 플래그는 수치를 보간한 결과가 0인지로 정한다.
                double value = x[i] * (1 - ratio) + y[i] * ratio;
                result.append(' ');
                if (SvgPath.isFlag(kind, i)) {
                    result.append(value == 0 ? '0' : '1');
                } else {
                    result.append(value);
                }
            }
            previous = a;
        }
    }

    /** Consumes a command letter or obtains the implicit repeated command. / 명령 문자를 소비하거나 생략된 반복 명령을 구한다. */
    private static char command(SvgScanner scanner, char previous) {
        char next = scanner.peek();
        if (SvgPath.isCommand(next)) {
            scanner.p++;
            scanner.skipWs();
            return next == 'z' ? 'Z' : next;
        }
        switch (previous) {
        case 'M':
            return 'L';
        case 'm':
            return 'l';
        case 'Z':
            return 0;
        default:
            return previous;
        }
    }
}
