package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.datatype.DatatypeFactory;
import org.duckdns.hjow.swingwebpanel.content.xhtml.XhtmlParser;
import org.duckdns.hjow.swingwebpanel.content.xhtml.XhtmlResult;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads DASH MPD representations, inherited addressing and segment timelines. / DASH MPD의 표현, 상속한 주소 지정, 세그먼트 시간축을 읽는다. */
final class DashManifest {
    /** Standard DASH presentation namespace. / 표준 DASH 프레젠테이션 이름 공간. */
    private static final String NAMESPACE = "urn:mpeg:dash:schema:mpd:2011";
    /** Maximum accepted encoded MPD size. / 받아들이는 MPD의 최대 인코딩 길이. */
    private static final int MAX_MPD = 1024 * 1024;
    /** Maximum references materialized from one representation. / 표현 하나에서 구체화할 최대 세그먼트 참조 수. */
    private static final int MAX_SEGMENTS = 16384;
    /** Shared ceiling on references across a single MPD. / MPD 하나의 전체 참조 한도. */
    private static final int MAX_REFERENCES = 65536;
    /** ISO duration profile for a media timeline in whole days plus time. / 날짜와 시각 단위의 ISO 미디어 시간축 기한 문법. */
    private static final Pattern DURATION = Pattern.compile("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+(?:\\.\\d+)?)S)?)?");
    /** Whether this presentation is updated over time. / 프레젠테이션이 시간에 따라 갱신되는지 여부. */
    final boolean live;
    /** Recommended time between dynamic MPD reloads, in seconds. / 동적 MPD 갱신 간격 권장값(초). */
    final double updatePeriod;
    /** Declared presentation duration when known. / 명시한 프레젠테이션 길이. */
    final double duration;
    /** Periods in document order. / 문서 순서의 구간들. */
    final List<Period> periods;

    /** Consecutive presentation period. / 프레젠테이션의 연속 구간. */
    static final class Period {
        /** Origin of the period on the presentation clock. / 프레젠테이션 시계 기준 구간 시작. */
        final double start;
        /** Declared period duration, or NaN. / 명시한 구간 길이, 없으면 NaN. */
        final double duration;
        /** Available media representations. / 사용할 수 있는 미디어 표현. */
        final List<Representation> representations;

        /** Stores the period and its selectable representations. / 구간과 선택 가능한 표현을 보관한다. */
        Period(double start, double duration, List<Representation> representations) {
            this.start = start;
            this.duration = duration;
            this.representations = Collections.unmodifiableList(representations);
        }
    }

    /** One advertised encoding, with initialization and individually addressed segments. / 초기화와 개별 주소 세그먼트가 있는 인코딩 표현 하나. */
    static final class Representation {
        /** Representation identifier for URL templates and reload selection. / URL 템플릿 및 갱신 선택의 표현 식별자. */
        final String id;
        /** Content kind when declared by the manifest. / 매니페스트가 명시한 콘텐츠 종류. */
        final String kind;
        /** Container MIME type, if declared. / 명시한 컨테이너 MIME 유형. */
        final String mime;
        /** Comma-separated codec list, if declared. / 명시한 쉼표 구분 코덱 목록. */
        final String codecs;
        /** Advertised peak bits per second. / 명시한 초당 최대 비트 전송률. */
        final long bandwidth;
        /** Media-time translation onto the shared presentation timeline. / 미디어 시간에서 공통 프레젠테이션 시간축으로의 이동 값. */
        final double offset;
        /** Number of media ticks per second. / 초당 미디어 틱 수. */
        final long timescale;
        /** Initialization resource for fragmented streams. / 조각화 스트림의 초기화 리소스. */
        final SegmentResource initialization;
        /** Direct media resource for single-segment presentations. / 단일 세그먼트 프레젠테이션의 직접 미디어 리소스. */
        final SegmentResource complete;
        /** Ordered segment references for the current update window. / 현재 갱신 창의 순서가 있는 세그먼트 참조. */
        final List<Segment> segments;

        /** Stores the representation and resolved segment addresses. / 표현과 해석한 세그먼트 주소를 보관한다. */
        Representation(String id, String kind, String mime, String codecs, long bandwidth, double offset, long timescale,
                SegmentResource initialization, SegmentResource complete, List<Segment> segments) {
            this.id = id;
            this.kind = kind;
            this.mime = mime;
            this.codecs = codecs;
            this.bandwidth = bandwidth;
            this.offset = offset;
            this.timescale = timescale;
            this.initialization = initialization;
            this.complete = complete;
            this.segments = Collections.unmodifiableList(segments);
        }
    }

    /** One DASH segment reference on the media clock. / 미디어 시계를 따르는 DASH 세그먼트 참조 하나. */
    static final class Segment {
        /** Media URI and optional byte range. / 미디어 URI와 선택 바이트 범위. */
        final SegmentResource resource;
        /** Segment number used by URL templates. / URL 템플릿에서 사용하는 세그먼트 번호. */
        final long number;
        /** Timestamp in representation timescale units. / 표현 시간 단위의 타임스탬프. */
        final long time;
        /** Duration in representation timescale units. / 표현 시간 단위의 길이. */
        final long duration;

        /** Creates a resolved DASH segment record. / 해석된 DASH 세그먼트 레코드를 만든다. */
        Segment(SegmentResource resource, long number, long time, long duration) {
            this.resource = resource;
            this.number = number;
            this.time = time;
            this.duration = duration;
        }
    }

    /** Stores the loaded MPD snapshot. / 수신한 MPD 스냅샷을 보관한다. */
    private DashManifest(boolean live, double updatePeriod, double duration, List<Period> periods) {
        this.live = live;
        this.updatePeriod = updatePeriod;
        this.duration = duration;
        this.periods = Collections.unmodifiableList(periods);
    }

    /** Reads one static or dynamic MPD snapshot using the supplied wall clock. / 제공한 벽시계로 정적 또는 동적 MPD 스냅샷 하나를 읽는다. */
    static DashManifest parse(byte[] data, String uri, long nowMillis) throws MediaException {
        if (data.length > MAX_MPD) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "DASH manifest is too large");
        }
        XhtmlResult xml = XhtmlParser.parseDocument(data, null, uri);
        if (!xml.isWellFormed() || xml.getDocument().getDoctype() != null) {
            throw SegmentResource.invalid("Invalid DASH XML manifest");
        }
        Element root = xml.getDocument().getDocumentElement();
        if (root == null || !NAMESPACE.equals(root.getNamespaceURI()) || !"MPD".equals(root.getLocalName())) {
            throw SegmentResource.invalid("Not a DASH MPD document");
        }
        String type = attr(root, "type");
        boolean live = "dynamic".equals(type);
        if (!type.isEmpty() && !live && !"static".equals(type)) {
            throw SegmentResource.invalid("Invalid DASH MPD type");
        }
        double end = live ? liveEnd(nowMillis, attr(root, "availabilityStartTime")) : Double.NaN;
        double depth = isoDuration(attr(root, "timeShiftBufferDepth"));
        double update = isoDuration(attr(root, "minimumUpdatePeriod"));
        double duration = isoDuration(attr(root, "mediaPresentationDuration"));
        String base = base(root, uri);
        List<Element> nodes = children(root, "Period");
        List<Period> periods = new ArrayList<Period>();
        double next = 0;
        int budget = MAX_REFERENCES;
        // 각 Period 시작과 끝에서 로컬 미디어 시각을 프레젠테이션 시각에 대응시킨다.
        for (int i = 0; i < nodes.size(); i++) {
            Element node = nodes.get(i);
            double start = isoDuration(attr(node, "start"));
            if (Double.isNaN(start)) {
                start = next;
            }
            if (Double.isNaN(start)) {
                throw SegmentResource.invalid("Unresolved DASH period start");
            }
            double length = isoDuration(attr(node, "duration"));
            if (Double.isNaN(length)) {
                double limit = i + 1 == nodes.size() ? duration : isoDuration(attr(nodes.get(i + 1), "start"));
                length = limit - start;
            }
            if (length < 0) {
                throw SegmentResource.invalid("Reversed DASH period bounds");
            }
            next = start + length;
            List<Representation> choices = new ArrayList<Representation>();
            String periodBase = base(node, base);
            for (Element adaptation : children(node, "AdaptationSet")) { // 각 적응 세트에서 표현의 MIME과 주소 정보를 상속한다.
                String adaptationBase = base(adaptation, periodBase);
                for (Element rep : children(adaptation, "Representation")) { // 표현별 초기화·미디어 주소를 만들어 둔다.
                    Address address = new Address(node, adaptation, rep, base(rep, adaptationBase));
                    double liveFrom = live ? Math.max(0, end - start - (Double.isNaN(depth) ? 60.0 : depth)) : 0;
                    Representation choice = address.build(start, length, liveFrom, end - start, budget);
                    choices.add(choice);
                    budget -= choice.segments.size();
                }
            }
            if (!choices.isEmpty()) {
                periods.add(new Period(start, length, choices));
            }
        }
        if (periods.isEmpty()) {
            throw SegmentResource.invalid("DASH presentation has no media representations");
        }
        return new DashManifest(live, Double.isNaN(update) ? 5 : update, duration, periods);
    }

    /** Inherited addressing state of one DASH representation. / DASH 표현 하나의 상속된 주소 지정 상태. */
    private static final class Address {
        /** Available inheritance levels, nearest first. / 가까운 것부터 나열한 상속 계층. */
        private final Element[] levels;
        /** Effective addressing elements, nearest first. / 가까운 것부터 나열한 적용 주소 지정 요소. */
        private final List<Element> nodes = new ArrayList<Element>();
        /** Nearest addressing kind, if explicitly signalled. / 명시된 가장 가까운 주소 지정 종류. */
        private String addressing;
        /** Fully resolved representation base. / 완전하게 해석한 표현 기준 URI. */
        private final String url;
        /** Representation ID. / 표현 식별자. */
        private final String id;
        /** Effective media type. / 적용 미디어 MIME 유형. */
        private final String mime;
        /** Effective codec list. / 적용 코덱 목록. */
        private final String codecs;
        /** Effective media kind. / 적용 미디어 종류. */
        private final String kind;
        /** Representation bandwidth for template expansion. / 템플릿에 사용할 표현 전송률. */
        private final long bandwidth;

        /** Collects fields inherited from an AdaptationSet or Period. / 적응 세트나 구간에서 상속한 필드를 모은다. */
        Address(Element period, Element adaptation, Element rep, String uri) throws MediaException {
            levels = new Element[] {rep, adaptation, period};
            url = uri;
            id = attr(rep, "id");
            kind = effective("contentType");
            mime = effective("mimeType");
            codecs = effective("codecs");
            bandwidth = integer(attr(rep, "bandwidth"), 0);
            // 가장 가까운 주소 방식과 같은 종류의 상위 요소에서 빠진 필드를 가져온다.
            for (Element level : levels) {
                Element candidate = child(level, "SegmentTemplate");
                if (candidate == null) {
                    candidate = child(level, "SegmentList");
                }
                if (candidate == null) {
                    candidate = child(level, "SegmentBase");
                }
                if (candidate != null) {
                    if (addressing == null) {
                        addressing = candidate.getLocalName();
                    } else if (!addressing.equals(candidate.getLocalName())) {
                        break;
                    }
                    nodes.add(candidate);
                }
            }
        }

        /** Materializes the relevant segments and their initialization source. / 관련 세그먼트와 초기화 소스를 구체화한다. */
        Representation build(double periodStart, double periodDuration, double liveFrom, double liveUntil, int budget) throws MediaException {
            long timescale = integer(address("timescale"), 1);
            long presentation = integer(address("presentationTimeOffset"), 0);
            if (timescale == 0) {
                throw SegmentResource.invalid("DASH timescale must be positive");
            }
            double offset = periodStart - (double) presentation / timescale;
            List<Segment> segments = new ArrayList<Segment>();
            SegmentResource initialization = null;
            SegmentResource whole = null;
            if (addressing == null || "SegmentBase".equals(addressing)) {
                whole = new SegmentResource(url);
            } else {
                long number = integer(address("startNumber"), 1);
                long endNumber = integer(address("endNumber"), Long.MAX_VALUE);
                String template = address("media");
                List<Element> explicit = mediaUrls();
                if (template.isEmpty() && explicit.isEmpty()) {
                    throw SegmentResource.invalid("DASH representation has no media addressing");
                }
                String initTemplate = address("initialization");
                if (!initTemplate.isEmpty()) {
                    initialization = new SegmentResource(SegmentResource.resolve(url, expand(initTemplate, number, presentation)));
                } else {
                    Element init = addressChild("Initialization");
                    if (init != null) {
                        initialization = addressed(attr(init, "sourceURL"), attr(init, "range"));
                    }
                }
                long upper = endNumber >= number ? endNumber - number : -1;
                if (!explicit.isEmpty()) {
                    upper = Math.min(upper, explicit.size() - 1);
                }
                Timeline timeline = new Timeline(segments, number, upper, template, explicit, timescale, presentation,
                        periodDuration, liveFrom, liveUntil, Math.min(budget, MAX_SEGMENTS));
                Element timing = addressChild("SegmentTimeline");
                if (timing == null) {
                    long duration = integer(address("duration"), 0);
                    if (duration == 0) {
                        throw SegmentResource.invalid("DASH addressing requires a segment duration or timeline");
                    }
                    timeline.constant(duration);
                } else {
                    timeline.addRuns(children(timing, "S"));
                }
            }
            return new Representation(id, kind, mime, codecs, bandwidth, offset, timescale, initialization, whole, segments);
        }

        /** Returns the closest effective attribute from representation, adaptation and period. / 표현·적응 세트·구간에서 가장 가까운 유효 속성을 반환한다. */
        private String effective(String attr) {
            for (Element level : levels) { // 표현에서 시작해 상위 계층으로 이동한다.
                if (level.hasAttribute(attr)) {
                    return level.getAttribute(attr);
                }
            }
            return "";
        }

        /** Looks up an attribute of the effective addressing elements. / 적용 주소 지정 요소의 속성을 찾는다. */
        private String address(String attr) {
            for (Element node : nodes) { // 가장 가까운 주소 요소가 설정한 값을 선택한다.
                if (node.hasAttribute(attr)) {
                    return node.getAttribute(attr);
                }
            }
            return "";
        }

        /** Gets the closest specified addressing child. / 가장 가까이 명시된 주소 지정 자식을 반환한다. */
        private Element addressChild(String name) {
            for (Element node : nodes) { // 하위 계층에 없는 자식 요소는 상위 계층에서 상속한다.
                Element found = child(node, name);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }

        /** Gets explicit SegmentURL references from the first applicable level. / 처음 적용되는 계층의 SegmentURL 참조들을 반환한다. */
        private List<Element> mediaUrls() {
            for (Element node : nodes) { // URL 목록 전체를 한 계층에서 사용한다.
                List<Element> found = children(node, "SegmentURL");
                if (!found.isEmpty()) {
                    return found;
                }
            }
            return Collections.emptyList();
        }

        /** Resolves a DASH byte range with inclusive start and end offsets. / 시작·끝을 포함하는 DASH 바이트 범위를 해석한다. */
        private SegmentResource addressed(String path, String range) throws MediaException {
            String resource = path.isEmpty() ? url : SegmentResource.resolve(url, path);
            if (range.isEmpty()) {
                return new SegmentResource(resource);
            }
            int dash = range.indexOf('-');
            if (dash < 1) {
                throw SegmentResource.invalid("Invalid DASH byte range");
            }
            long first = SegmentResource.unsigned(range.substring(0, dash));
            long last = SegmentResource.unsigned(range.substring(dash + 1));
            if (last < first || last == Long.MAX_VALUE) {
                throw SegmentResource.invalid("Invalid DASH byte range extent");
            }
            return new SegmentResource(resource, first, last - first + 1);
        }

        /** Expands a DASH template using the current version's standard substitutions. / 현재 판본의 표준 변수로 DASH 템플릿을 확장한다. */
        private String expand(String template, long number, long time) throws MediaException {
            StringBuilder out = new StringBuilder(template.length());
            // 리터럴과 달러로 둘러싼 템플릿 표현식을 구분한다.
            for (int i = 0; i < template.length(); i++) {
                char c = template.charAt(i);
                if (c != '$') {
                    out.append(c);
                    continue;
                }
                int close = template.indexOf('$', i + 1);
                if (close < 0) {
                    throw SegmentResource.invalid("Unclosed DASH URL template field");
                }
                String field = template.substring(i + 1, close);
                if (field.isEmpty()) {
                    out.append('$');
                } else if ("RepresentationID".equals(field) && !id.isEmpty()) {
                    out.append(id);
                } else {
                    int format = field.indexOf('%');
                    String name = format < 0 ? field : field.substring(0, format);
                    long value;
                    if ("Time".equals(name)) {
                        value = time;
                    } else if ("Bandwidth".equals(name)) {
                        value = bandwidth;
                    } else if ("Number".equals(name)) {
                        value = number;
                    } else {
                        throw SegmentResource.invalid("Unknown DASH URL template field");
                    }
                    int width = format < 0 ? 0 : width(field.substring(format + 1));
                    String digits = Long.toString(value);
                    for (int pad = digits.length(); pad < width; pad++) { // 요구한 길이에 맞게 왼쪽을 0으로 채운다.
                        out.append('0');
                    }
                    out.append(digits);
                }
                i = close;
            }
            return out.toString();
        }

        /** Reads a bounded decimal template field width. / 제한된 십진 템플릿 필드 폭을 읽는다. */
        private int width(String format) throws MediaException {
            if ("d".equals(format)) {
                return 0;
            }
            if (format.length() < 3 || !format.startsWith("0") || !format.endsWith("d")) {
                throw SegmentResource.invalid("Unsupported DASH URL template format");
            }
            long value = SegmentResource.unsigned(format.substring(1, format.length() - 1));
            if (value < 1 || value > 32) {
                throw SegmentResource.invalid("Invalid DASH URL template width");
            }
            return (int) value;
        }

        /** Materializes only the segments whose timeline entries lie in the active period or live window. / 활성 구간 또는 실시간 창에 놓인 세그먼트만 만든다. */
        private final class Timeline {
            /** Result references. / 결과 참조. */
            private final List<Segment> segments;
            /** First segment number in the period. / 구간에서 첫 세그먼트 번호. */
            private final long first;
            /** Highest permitted zero-based sequence index. / 허용하는 0 기준 최댓값 순번. */
            private final long upper;
            /** Media URL template. / 미디어 URL 템플릿. */
            private final String template;
            /** Optional explicit media URL elements. / 선택 명시적 미디어 URL 요소. */
            private final List<Element> explicit;
            /** Earliest retained time in media units. / 미디어 단위로 보유할 가장 이른 시각. */
            private final long earliest;
            /** Exclusive last time in media units, or MAX_VALUE when unspecified. / 미디어 단위 마지막 시각 경계, 미정이면 MAX_VALUE. */
            private final long end;
            /** First fixed-duration segment start, as defined by the presentation offset. / 프레젠테이션 이동이 정하는 첫 고정 길이 구간 시각. */
            private final long presentation;
            /** Whether segments must be complete by the latest time. / 최신 시각까지 세그먼트가 완료되어야 하는지 여부. */
            private final boolean live;
            /** Maximum references left for this representation. / 이 표현을 위해 남겨 둔 참조 한도. */
            private final int maxSegments;
            /** Sequence index of the next reference, including skipped intervals. / 건너뛴 구간도 계산한 다음 참조 순번. */
            private long index;

            /** Converts live and static bounds into the representation clock. / 실시간·정적 경계를 표현의 시계로 변환한다. */
            Timeline(List<Segment> segments, long first, long upper, String template, List<Element> explicit, long scale,
                    long presentation, double duration, double liveFrom, double liveUntil, int maxSegments) {
                this.segments = segments;
                this.first = first;
                this.upper = upper;
                this.template = template;
                this.explicit = explicit;
                this.presentation = presentation;
                this.maxSegments = maxSegments;
                live = !Double.isNaN(liveUntil) && (Double.isNaN(duration) || liveUntil < duration);
                double latest = live ? liveUntil : duration;
                earliest = Math.round(presentation + scale * Math.max(0, liveFrom));
                end = Double.isNaN(latest) ? Long.MAX_VALUE : Math.max(0, Math.round(presentation + scale * latest));
            }

            /** Adds evenly spaced segments bounded by the period or explicit URL list. / 구간 또는 URL 목록의 경계로 등간격 세그먼트를 추가한다. */
            void constant(long duration) throws MediaException {
                if (end == Long.MAX_VALUE && upper == Long.MAX_VALUE) {
                    throw SegmentResource.invalid("Unbounded DASH segment duration addressing");
                }
                long count = end == Long.MAX_VALUE ? upper + 1 : runs(end - presentation, duration);
                add(presentation, duration, count);
            }

            /** Expands SegmentTimeline S elements with forward or bounded indefinite repetition. / SegmentTimeline의 S 요소에서 유한 반복과 경계가 있는 무한 반복을 구체화한다. */
            void addRuns(List<Element> times) throws MediaException {
                long time = 0;
                for (int i = 0; i < times.size(); i++) { // 각 S 요소의 시작·길이·반복 수를 읽는다.
                    Element s = times.get(i);
                    time = integer(attr(s, "t"), time);
                    long duration = integer(attr(s, "d"), 0);
                    if (duration == 0) {
                        throw SegmentResource.invalid("Missing DASH segment timeline duration");
                    }
                    String repeat = attr(s, "r");
                    long count;
                    if ("-1".equals(repeat)) {
                        long limit = i + 1 < times.size() ? integer(attr(times.get(i + 1), "t"), end) : end;
                        if (limit == Long.MAX_VALUE && upper == Long.MAX_VALUE) {
                            throw SegmentResource.invalid("Unbounded DASH timeline repeat");
                        }
                        count = limit == Long.MAX_VALUE ? upper - index + 1 : runs(limit - time, duration);
                    } else {
                        long r = integer(repeat, 0);
                        if (r == Long.MAX_VALUE) {
                            throw SegmentResource.invalid("DASH timeline repeat overflow");
                        }
                        count = r + 1;
                    }
                    add(time, duration, count);
                    time += count * duration;
                }
            }

            /** Adds a checked timestamp run, skipping precedents outside the live window. / 시각 구간의 범위를 검사해 추가하되 실시간 창 이전은 건너뛴다. */
            private void add(long time, long duration, long count) throws MediaException {
                if (count < 0 || count > (Long.MAX_VALUE - time) / duration || count > Long.MAX_VALUE - index) {
                    throw SegmentResource.invalid("DASH segment timeline overflow");
                }
                long from = Math.min(count, Math.max(0, earliest - time) / duration);
                long until = Math.min(count, live ? Math.max(0, end - time) / duration : runs(end - time, duration));
                // 현재 구간에서 실제로 사용할 세그먼트의 URI만 해석한다.
                for (long i = from; i < until && index + i <= upper; i++) {
                    long position = index + i;
                    if (segments.size() >= maxSegments || position > Long.MAX_VALUE - first) {
                        throw new MediaException(MediaException.Kind.TOO_LARGE, "DASH segment index exceeds the limit");
                    }
                    long start = time + i * duration;
                    long number = first + position;
                    SegmentResource resource;
                    if (explicit.isEmpty()) {
                        resource = new SegmentResource(SegmentResource.resolve(url, expand(template, number, start)));
                    } else {
                        Element media = explicit.get((int) position);
                        resource = addressed(attr(media, "media"), attr(media, "mediaRange"));
                    }
                    segments.add(new Segment(resource, number, start, duration));
                }
                index += count;
            }
        }
    }

    /** Counts fixed-length intervals starting before a positive end. / 양수인 끝 시각 앞에서 시작하는 고정 길이 구간의 개수를 계산한다. */
    private static long runs(long span, long duration) {
        return span <= 0 ? 0 : 1 + (span - 1) / duration;
    }

    /** Parses a dynamic availability time as seconds elapsed on the presentation clock. / 동적 이용 시작부터 흐른 시간을 프레젠테이션 초로 계산한다. */
    private static double liveEnd(long now, String start) throws MediaException {
        try {
            long millis = DatatypeFactory.newInstance().newXMLGregorianCalendar(start).toGregorianCalendar().getTimeInMillis();
            return Math.max(0, (now - millis) / 1000.0);
        } catch (Exception failure) {
            throw new MediaException(MediaException.Kind.CORRUPT, "Invalid DASH availability start time", failure);
        }
    }

    /** Reads a DASH time duration, returning NaN when the attribute was omitted. / DASH 시간 기한을 읽고 속성이 없으면 NaN을 반환한다. */
    private static double isoDuration(String value) throws MediaException {
        if (value.isEmpty()) {
            return Double.NaN;
        }
        Matcher matcher = DURATION.matcher(value);
        if (!matcher.matches() || "P".equals(value) || value.endsWith("T") || value.length() > 60) {
            throw SegmentResource.invalid("Invalid DASH ISO duration");
        }
        return part(matcher, 1) * 86400 + part(matcher, 2) * 3600 + part(matcher, 3) * 60 + part(matcher, 4);
    }

    /** Gets a numeric duration component, defaulting to zero. / 기본값 0을 사용하는 기한 숫자 부분을 얻는다. */
    private static double part(Matcher matcher, int piece) {
        String value = matcher.group(piece);
        return value == null ? 0 : Double.parseDouble(value);
    }

    /** Reads an integer attribute with an explicit default. / 명시한 기본값으로 정수 속성을 읽는다. */
    private static long integer(String value, long fallback) throws MediaException {
        return value.isEmpty() ? fallback : SegmentResource.unsigned(value);
    }

    /** Reads a string attribute, treating an omitted field as empty. / 생략을 빈 문자열로 처리해 속성 값을 읽는다. */
    private static String attr(Element element, String name) {
        String value = element.getAttribute(name);
        return value == null ? "" : value;
    }

    /** Returns the assembled BaseURL at a hierarchy level. / 계층 한 단계의 조합된 BaseURL을 반환한다. */
    private static String base(Element element, String parent) throws MediaException {
        Element uri = child(element, "BaseURL");
        return uri == null ? parent : SegmentResource.resolve(parent, uri.getTextContent().trim());
    }

    /** Finds the first immediate child from the DASH namespace. / DASH 이름 공간의 첫 직계 자식을 찾는다. */
    private static Element child(Element parent, String name) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) { // XML 자식 가운데 일치하는 첫 요소를 찾는다.
            if (matches(node, name)) {
                return (Element) node;
            }
        }
        return null;
    }

    /** Collects immediate children from the DASH namespace. / DASH 이름 공간의 직계 자식을 모은다. */
    private static List<Element> children(Element parent, String name) {
        List<Element> result = new ArrayList<Element>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) { // XML 자식 가운데 일치하는 요소를 문서 순서로 모은다.
            if (matches(node, name)) {
                result.add((Element) node);
            }
        }
        return result;
    }

    /** Matches an element's namespace and local name. / 요소의 이름 공간과 로컬 이름을 대조한다. */
    private static boolean matches(Node node, String name) {
        return node instanceof Element && NAMESPACE.equals(((Element) node).getNamespaceURI())
                && name.equals(((Element) node).getLocalName());
    }
}
