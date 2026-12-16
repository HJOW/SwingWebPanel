package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Calendar;
import java.util.TimeZone;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.SvgTimeline;
import org.duckdns.hjow.swingwebpanel.js.date.DateParser;

/** Clock and offset values used by SVG's SMIL animation elements. / SVG SMIL 애니메이션 요소에서 쓰는 시계 값과 오프셋. */
public final class SvgAnimationTime {
    /** Full or partial clock with two-digit minute and second fields. / 두 자리 분·초 필드가 있는 전체 또는 부분 시계. */
    private static final Pattern CLOCK = Pattern.compile("(?:(\\d+):)?([0-5]\\d):([0-5]\\d(?:\\.\\d+)?)");
    /** Clock expressed as a quantity of a time unit. / 시간 단위의 양으로 표현한 시계. */
    private static final Pattern QUANTITY = Pattern.compile("(\\d+(?:\\.\\d+)?)(h|min|s|ms)?");
    /** A SMIL wall clock with an optional ISO date and zone. / 선택 ISO 날짜와 시간대를 가진 SMIL 실제 시계. */
    private static final Pattern WALL = Pattern.compile("wallclock\\(\\s*((?:\\d{4}-\\d{2}-\\d{2}(?:T|\\s+))?\\d{2}:\\d{2}"
            + "(?::\\d{2}(?:\\.\\d+)?)?(?:Z|[+-]\\d{2}:\\d{2})?|\\d{4}-\\d{2}-\\d{2})\\s*\\)");

    /** Prevents construction. / 인스턴스 생성을 막는다. */
    private SvgAnimationTime() {
    }

    /** Returns the outermost SVG time container for an element in its SVG fragment. / 요소가 속한 SVG 프래그먼트의 바깥 시간 컨테이너를 반환한다. */
    public static SvgTimeline timeline(Element element) {
        Element root = null;
        for (Element node = element; node != null && Namespaces.SVG.equals(node.getNamespaceURI());
                node = node.getParentElement()) { // HTML 경계 안에서 가장 바깥 SVG를 찾는다.
            if ("svg".equals(node.getLocalName())) {
                root = node;
            }
        }
        return root == null ? null : root.getSvgTimeline();
    }

    /** Identifies the SVG elements participating in the animation timing model. / 애니메이션 시간 모델에 참여하는 SVG 요소를 식별한다. */
    public static boolean isAnimationElement(Element element) {
        if (element == null || !Namespaces.SVG.equals(element.getNamespaceURI())) {
            return false;
        }
        String name = element.getLocalName();
        return "animate".equals(name) || "animateColor".equals(name) || "animateMotion".equals(name)
                || "animateTransform".equals(name) || "set".equals(name);
    }

    /** Returns the SVG TimeEvent type corresponding to a handler attribute suffix. / 핸들러 속성 접미사에 대응하는 SVG TimeEvent 유형을 구한다. */
    public static String handlerType(String name) {
        return "begin".equals(name) || "repeat".equals(name) || "end".equals(name) ? name + "Event" : name;
    }

    /** Parses a finite clock or signed offset in seconds, or NaN when it is invalid. / 유한한 시계 또는 부호 있는 오프셋을 초로 해석하고 잘못된 값에는 NaN을 반환한다. */
    public static double seconds(String raw, boolean allowSign) {
        if (raw == null) {
            return Double.NaN;
        }
        String text = raw.trim();
        double sign = 1;
        if (allowSign && (text.startsWith("+") || text.startsWith("-"))) {
            sign = text.charAt(0) == '-' ? -1 : 1;
            text = text.substring(1).trim();
        }
        Matcher clock = CLOCK.matcher(text);
        double seconds;
        if (clock.matches()) {
            String hours = clock.group(1);
            seconds = (hours == null ? 0 : Double.parseDouble(hours) * 3600)
                    + Double.parseDouble(clock.group(2)) * 60 + Double.parseDouble(clock.group(3));
        } else {
            Matcher quantity = QUANTITY.matcher(text);
            if (!quantity.matches()) {
                return Double.NaN;
            }
            String units = quantity.group(2);
            seconds = Double.parseDouble(quantity.group(1));
            if ("h".equals(units)) {
                seconds *= 3600;
            } else if ("min".equals(units)) {
                seconds *= 60;
            } else if ("ms".equals(units)) {
                seconds /= 1000;
            }
        }
        return Double.isInfinite(seconds) ? Double.NaN : sign * seconds;
    }

    /** Returns the explicit simple duration or infinity for an unspecified duration. / 명시된 단순 지속 시간 또는 지정하지 않은 경우 무한대를 반환한다. */
    public static double duration(String text) {
        double duration = seconds(text, false);
        return duration > 0 ? duration : Double.POSITIVE_INFINITY;
    }

    /** Resolves a SMIL wall-clock value relative to the containing presentation. / SMIL 실제 시계 값을 포함 표현 시간으로 해석한다. */
    static double wallClock(String text, SvgTimeline clock) {
        if (clock == null) {
            return Double.NaN;
        }
        Matcher match = WALL.matcher(text.trim());
        if (!match.matches()) {
            return Double.NaN;
        }
        String date = match.group(1).replaceAll("\\s+", "T");
        TimeZone zone = TimeZone.getDefault();
        if (date.charAt(2) == ':') {
            Calendar today = Calendar.getInstance(zone);
            date = today.get(Calendar.YEAR) + "-" + two(today.get(Calendar.MONTH) + 1) + "-" + two(today.get(Calendar.DAY_OF_MONTH)) + "T" + date;
        } else if (date.length() == 10) {
            date += "T00:00";
        }
        return clock.wallTime(DateParser.parse(date, zone));
    }

    /** Pads a wall clock field to two digits. / 실제 시계 필드를 두 자리 수로 채운다. */
    private static String two(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

}
