package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Parses Master and Media Playlists according to RFC 8216. / RFC 8216의 마스터 및 미디어 플레이리스트를 구분한다. */
final class HlsManifest {
    /** Maximum playlist size before UTF-8 decoding. / UTF-8 복호 전 플레이리스트 크기 한도. */
    private static final int MAX_PLAYLIST = 1024 * 1024;
    /** Playlist encoding. / 플레이리스트 문자 인코딩. */
    private static final Charset UTF8 = Charset.forName("UTF-8");
    /** Variant streams in the Master Playlist. / 마스터 플레이리스트의 변형 스트림. */
    final List<Variant> variants;
    /** Separately described audio renditions. / 별도로 설명한 오디오 렌디션. */
    final List<Rendition> audio;
    /** Media segments in playback order. / 재생 순서의 미디어 세그먼트. */
    final List<Segment> segments;
    /** Target segment duration for Media Playlist reload. / 미디어 플레이리스트 갱신 기준 세그먼트 길이. */
    final long targetDuration;
    /** Whether more segments can be added to the playlist. / 플레이리스트에 세그먼트를 더 추가할 수 있는지 여부. */
    final boolean live;

    /** Variant link with capabilities and advertised bitrate. / 재생 능력과 표기 전송률이 있는 변형 링크. */
    static final class Variant {
        /** Variant playlist address. / 변형 플레이리스트 주소. */
        final String url;
        /** Peak bandwidth in bits per second. / 초당 최대 비트 전송률. */
        final long bandwidth;
        /** Advertised codec list, if supplied. / 제공한 코덱 목록. */
        final String codecs;
        /** Audio rendition group, if the audio is separately described. / 오디오를 따로 설명한 경우의 렌디션 그룹. */
        final String audioGroup;
        /** Whether presence of video is implied by the attributes. / 속성이 영상의 존재를 나타내는지 여부. */
        final boolean video;

        /** Creates a variant from STREAM-INF attributes. / STREAM-INF 속성으로 변형 항목을 만든다. */
        Variant(String base, String reference, Map<String, String> attributes) throws MediaException {
            url = SegmentResource.resolve(base, reference);
            bandwidth = SegmentResource.unsigned(attributes.get("BANDWIDTH"));
            if (bandwidth == 0) {
                throw SegmentResource.invalid("HLS variant bandwidth must be positive");
            }
            codecs = attributes.get("CODECS");
            audioGroup = attributes.get("AUDIO");
            video = attributes.containsKey("RESOLUTION") || attributes.containsKey("FRAME-RATE");
        }
    }

    /** An alternate audio rendition listed in a Master Playlist. / 마스터 플레이리스트의 대체 오디오 렌디션. */
    static final class Rendition {
        /** Rendition group identifier. / 렌디션 그룹 식별자. */
        final String group;
        /** Media Playlist address or null for muxed audio. / 미디어 플레이리스트 주소, 다중화 오디오는 null. */
        final String url;
        /** True for a group default. / 그룹 기본값이면 true. */
        final boolean preferred;

        /** Reads an EXT-X-MEDIA audio rendition. / EXT-X-MEDIA 오디오 렌디션을 읽는다. */
        Rendition(String base, Map<String, String> attributes) throws MediaException {
            group = attributes.get("GROUP-ID");
            if (group == null || group.length() == 0 || !attributes.containsKey("NAME")) {
                throw SegmentResource.invalid("HLS AUDIO rendition has no group or name");
            }
            String uri = attributes.get("URI");
            url = uri == null ? null : SegmentResource.resolve(base, uri);
            preferred = "YES".equals(attributes.get("DEFAULT"));
        }
    }

    /** AES-128 envelope parameters for one segment or initialization resource. / 세그먼트 또는 초기화 리소스의 AES-128 암호 설정. */
    static final class Key {
        /** Key address if the method can be supplied by the HTTP playlist. / 플레이리스트에서 키를 제공할 때 그 주소. */
        final String url;
        /** Explicit 128-bit initialization vector, when supplied. / 제공된 명시적 128비트 초기화 벡터. */
        final byte[] explicitIv;
        /** Encryption method. / 암호화 방식. */
        final String method;

        /** Reads the identity AES-128 envelope or preserves the unsupported method. / identity AES-128 암호 정보 또는 지원하지 않는 방식을 기록한다. */
        Key(String base, Map<String, String> attributes) throws MediaException {
            method = attributes.get("METHOD");
            if (method == null || method.length() == 0) {
                throw SegmentResource.invalid("HLS key has no encryption method");
            }
            String format = attributes.get("KEYFORMAT");
            if ("AES-128".equals(method) && (format == null || "identity".equals(format))) {
                url = SegmentResource.resolve(base, attributes.get("URI"));
                explicitIv = parseIv(attributes.get("IV"));
            } else {
                url = null;
                explicitIv = null;
            }
        }

        /** Returns an explicit or media-sequence-derived AES initialization vector. / 명시한 벡터 또는 미디어 순번으로 만든 AES 초기화 벡터를 반환한다. */
        byte[] iv(long sequence) {
            if (explicitIv != null) {
                return explicitIv.clone();
            }
            byte[] iv = new byte[16];
            for (int i = iv.length - 1; i >= 8; i--) { // 미디어 순번을 IV의 하위 64비트에 네트워크 순서로 넣는다.
                iv[i] = (byte) sequence;
                sequence >>>= 8;
            }
            return iv;
        }
    }

    /** An initialization resource and its independent encryption state. / 초기화 리소스와 그 독립 암호 상태. */
    static final class Initialization {
        /** Initialization address and byte range. / 초기화 주소와 바이트 범위. */
        final SegmentResource resource;
        /** Envelope in effect when this map was declared. / 초기화 선언 당시의 암호 설정. */
        final Key key;

        /** Creates a snapshot of the applicable EXT-X-MAP. / 적용되는 EXT-X-MAP의 스냅샷을 만든다. */
        Initialization(SegmentResource resource, Key key) throws MediaException {
            if (key != null && "AES-128".equals(key.method) && key.url != null && key.explicitIv == null) {
                throw SegmentResource.invalid("Encrypted HLS initialization requires an explicit IV");
            }
            this.resource = resource;
            this.key = key;
        }
    }

    /** One media reference and the state declared before its URI. / 미디어 참조 하나와 URI를 선언하기 전의 상태. */
    static final class Segment {
        /** Declared segment resource. / 선언된 세그먼트 리소스. */
        final SegmentResource resource;
        /** Media sequence number, preserved across live reloads. / 실시간 갱신 간 유지하는 미디어 순번. */
        final long sequence;
        /** Segment duration in seconds. / 초 단위 세그먼트 길이. */
        final double duration;
        /** Discontinuity sequence of the segment. / 세그먼트의 불연속 구간 번호. */
        final long discontinuity;
        /** Applicable initialization resource, if any. / 해당하는 초기화 리소스. */
        final Initialization initialization;
        /** Applicable envelope key, if encrypted. / 암호화할 때 쓰는 키 설정. */
        final Key key;
        /** True when the playlist declares the media unavailable. / 플레이리스트에 해당 미디어가 없다고 선언되면 true. */
        final boolean gap;

        /** Stores the effective attributes of one media URI. / 미디어 URI 하나에 적용되는 속성을 보관한다. */
        Segment(SegmentResource resource, long sequence, double duration, long discontinuity, Initialization initialization,
                Key key, boolean gap) {
            this.resource = resource;
            this.sequence = sequence;
            this.duration = duration;
            this.discontinuity = discontinuity;
            this.initialization = initialization;
            this.key = key;
            this.gap = gap;
        }
    }

    /** Copies the parsed results into an immutable playlist. / 구분 결과를 불변 플레이리스트로 복사한다. */
    private HlsManifest(Parser parser) {
        variants = Collections.unmodifiableList(parser.variants);
        audio = Collections.unmodifiableList(parser.audio);
        segments = Collections.unmodifiableList(parser.segments);
        targetDuration = parser.targetDuration;
        live = !parser.ended && variants.isEmpty();
    }

    /** Reads a complete UTF-8 playlist at its final retrieval address. / 최종 수신 주소를 기준으로 완성 UTF-8 플레이리스트를 읽는다. */
    static HlsManifest parse(byte[] data, String base) throws MediaException {
        if (data.length > MAX_PLAYLIST) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "HLS playlist is too large");
        }
        String text;
        try {
            text = UTF8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
        } catch (CharacterCodingException bad) {
            throw new MediaException(MediaException.Kind.CORRUPT, "HLS playlist is not UTF-8", bad);
        }
        return new Parser(base).parse(text);
    }

    /** Holds mutable playlist declarations only during parsing. / 구분하는 동안에만 가변 플레이리스트 선언을 보관한다. */
    private static final class Parser {
        /** URL of this Master or Media Playlist. / 이 마스터 또는 미디어 플레이리스트의 URL. */
        final String base;
        /** Collected Master Playlist variants. / 구분한 마스터 플레이리스트의 변형 목록. */
        final List<Variant> variants = new ArrayList<Variant>();
        /** Collected alternate audio renditions. / 구분한 대체 오디오 렌디션 목록. */
        final List<Rendition> audio = new ArrayList<Rendition>();
        /** Collected media segments. / 구분한 미디어 세그먼트 목록. */
        final List<Segment> segments = new ArrayList<Segment>();
        /** Target duration, zero until supplied. / 설정 전에는 0인 목표 길이. */
        long targetDuration;
        /** Whether the Media Playlist ended. / 미디어 플레이리스트 종료 여부. */
        boolean ended;
        /** First media sequence number. / 첫 미디어 순번. */
        private long sequence;
        /** Whether the initial media sequence has been assigned. / 시작 미디어 순번을 지정했는지 여부. */
        private boolean hasSequence;
        /** Current discontinuity sequence. / 현재 불연속 구간 번호. */
        private long discontinuity;
        /** Whether the initial discontinuity sequence has been assigned. / 시작 불연속 구간 번호를 지정했는지 여부. */
        private boolean hasDiscontinuity;
        /** Duration declared for the next segment, NaN until the EXTINF tag. / 다음 세그먼트의 길이. EXTINF 전에는 NaN. */
        private double duration = Double.NaN;
        /** Pending byte range for the next segment URI. / 다음 세그먼트 URI의 대기 바이트 범위. */
        private String byteRange;
        /** Pending declaration that the next segment cannot be fetched. / 다음 세그먼트를 가져올 수 없다는 대기 선언. */
        private boolean gap;
        /** Pending variant attributes until the next URI. / 다음 URI까지 기다리는 변형 속성. */
        private Map<String, String> variant;
        /** Current initialization declaration. / 현재 초기화 선언. */
        private Initialization map;
        /** Current envelope key. / 현재 암호 설정. */
        private Key key;
        /** Preceding media range for URI-relative implicit offsets. / URI 기준 위치를 생략했을 때 사용할 직전 미디어 범위. */
        private SegmentResource previous;

        /** Starts a parser with one manifest base URL. / 매니페스트 기준 URL로 구분기를 시작한다. */
        Parser(String base) {
            this.base = base;
        }

        /** Parses together playlist tags and their following URIs. / 플레이리스트 태그와 뒤따르는 URI를 함께 읽는다. */
        HlsManifest parse(String text) throws MediaException {
            String[] lines = text.split("\r?\n", -1);
            if (!"#EXTM3U".equals(lines[0]) || text.indexOf('\u0000') != -1) {
                throw SegmentResource.invalid("Missing or invalid HLS playlist header");
            }
            // 플레이리스트 순서대로 태그를 적용하고 URI에서 현재 상태를 확정한다.
            for (int i = 1; i < lines.length; i++) {
                String line = lines[i];
                if (line.length() == 0) {
                    continue;
                }
                if (line.charAt(0) != '#') {
                    reference(line);
                } else if (line.startsWith("#EXT")) {
                    tag(line);
                }
            }
            // 끝나지 않은 선언이나 마스터·미디어 태그의 혼합을 거부한다.
            if (variant != null || !Double.isNaN(duration) || byteRange != null || gap
                    || variants.isEmpty() && targetDuration == 0
                    || !variants.isEmpty() && (!segments.isEmpty() || targetDuration != 0 || map != null || key != null || ended)) {
                throw SegmentResource.invalid("Incomplete or mixed HLS playlist");
            }
            // 각 세그먼트의 반올림한 길이는 목표 길이 이하여야 한다.
            for (Segment segment : segments) {
                if (Math.round(segment.duration) > targetDuration) {
                    throw SegmentResource.invalid("HLS segment exceeds the target duration");
                }
            }
            return new HlsManifest(this);
        }

        /** Applies one tag to the current playlist declarations. / 태그 하나를 현재 플레이리스트 선언에 적용한다. */
        private void tag(String line) throws MediaException {
            int colon = line.indexOf(':');
            String name = colon < 0 ? line : line.substring(0, colon);
            String value = colon < 0 ? "" : line.substring(colon + 1);
            if ("#EXT-X-STREAM-INF".equals(name)) {
                if (variant != null) {
                    throw SegmentResource.invalid("HLS variant is missing its URI");
                }
                variant = attributes(value);
            } else if ("#EXT-X-MEDIA".equals(name)) {
                Map<String, String> values = attributes(value);
                if ("AUDIO".equals(values.get("TYPE"))) {
                    audio.add(new Rendition(base, values));
                }
            } else if ("#EXT-X-TARGETDURATION".equals(name)) {
                if (targetDuration != 0) {
                    throw SegmentResource.invalid("Duplicate HLS target duration");
                }
                targetDuration = SegmentResource.unsigned(value);
                if (targetDuration == 0) {
                    throw SegmentResource.invalid("HLS target duration must be positive");
                }
            } else if ("#EXT-X-MEDIA-SEQUENCE".equals(name)) {
                if (hasSequence || !segments.isEmpty()) {
                    throw SegmentResource.invalid("Misplaced HLS media sequence");
                }
                hasSequence = true;
                sequence = SegmentResource.unsigned(value);
            } else if ("#EXT-X-DISCONTINUITY-SEQUENCE".equals(name)) {
                if (hasDiscontinuity || !segments.isEmpty() || discontinuity != 0) {
                    throw SegmentResource.invalid("Misplaced HLS discontinuity sequence");
                }
                hasDiscontinuity = true;
                discontinuity = SegmentResource.unsigned(value);
            } else if ("#EXT-X-DISCONTINUITY".equals(name)) {
                if (discontinuity == Long.MAX_VALUE) {
                    throw SegmentResource.invalid("HLS discontinuity sequence overflow");
                }
                discontinuity++;
            } else if ("#EXTINF".equals(name)) {
                if (!Double.isNaN(duration)) {
                    throw SegmentResource.invalid("HLS segment is missing its URI");
                }
                duration = duration(value);
            } else if ("#EXT-X-MAP".equals(name)) {
                Map<String, String> values = attributes(value);
                String uri = SegmentResource.resolve(base, values.get("URI"));
                map = new Initialization(resource(uri, values.get("BYTERANGE"), map == null ? null : map.resource), key);
            } else if ("#EXT-X-BYTERANGE".equals(name)) {
                if (byteRange != null) {
                    throw SegmentResource.invalid("Duplicate HLS segment byte range");
                }
                byteRange = value;
            } else if ("#EXT-X-KEY".equals(name)) {
                Map<String, String> values = attributes(value);
                if ("NONE".equals(values.get("METHOD"))) {
                    if (values.size() > 1) {
                        throw SegmentResource.invalid("HLS NONE key method carries extra attributes");
                    }
                    key = null;
                } else {
                    key = new Key(base, values);
                }
            } else if ("#EXT-X-GAP".equals(name)) {
                gap = true;
            } else if ("#EXT-X-ENDLIST".equals(name)) {
                ended = true;
            }
        }

        /** Accepts the URI belonging to the current segment or variant. / 현재 세그먼트 또는 변형 항목의 URI를 받는다. */
        private void reference(String uri) throws MediaException {
            if (variant != null) {
                variants.add(new Variant(base, uri, variant));
                variant = null;
                return;
            }
            if (Double.isNaN(duration) || sequence > Long.MAX_VALUE - segments.size()) {
                throw SegmentResource.invalid("Unexpected URI in HLS playlist");
            }
            previous = resource(SegmentResource.resolve(base, uri), byteRange, previous);
            segments.add(new Segment(previous, sequence + segments.size(), duration, discontinuity, map, key, gap));
            duration = Double.NaN;
            byteRange = null;
            gap = false;
        }
    }

    /** Reads an HLS decimal segment duration without accepting Java scientific or hexadecimal syntax. / Java 과학·16진 문법을 거부하며 HLS 십진 세그먼트 길이를 읽는다. */
    private static double duration(String value) throws MediaException {
        int comma = value.indexOf(',');
        String number = comma < 0 ? value : value.substring(0, comma);
        if (number.length() == 0 || number.length() > 32) {
            throw SegmentResource.invalid("Invalid HLS segment duration");
        }
        boolean dot = false;
        for (int i = 0; i < number.length(); i++) { // 십진 숫자와 소수점 하나만 허용한다.
            char c = number.charAt(i);
            if (c == '.' && i > 0 && i < number.length() - 1 && !dot) {
                dot = true;
            } else if (c < '0' || c > '9') {
                throw SegmentResource.invalid("Invalid HLS segment duration");
            }
        }
        return Double.parseDouble(number);
    }

    /** Splits an HLS attribute list, retaining commas inside quoted strings. / 인용 문자열의 쉼표를 유지하며 HLS 속성 목록을 구분한다. */
    private static Map<String, String> attributes(String value) throws MediaException {
        Map<String, String> values = new HashMap<String, String>();
        int pos = 0;
        while (pos < value.length()) { // 속성 이름과 인용 또는 비인용 값을 차례로 읽는다.
            int eq = pos;
            while (eq < value.length() && attributeName(value.charAt(eq))) { // 이름에는 대문자·숫자·하이픈만 허용한다.
                eq++;
            }
            if (eq == pos || eq + 1 >= value.length() || value.charAt(eq) != '=') {
                throw SegmentResource.invalid("Invalid HLS attribute name");
            }
            int start = eq + 1;
            int next;
            String attr;
            if (value.charAt(start) == '"') {
                int close = value.indexOf('"', start + 1);
                if (close < 0) {
                    throw SegmentResource.invalid("Unclosed HLS quoted attribute");
                }
                attr = value.substring(start + 1, close);
                next = close + 1;
            } else {
                next = value.indexOf(',', start);
                next = next < 0 ? value.length() : next;
                attr = value.substring(start, next);
            }
            if (attr.length() == 0 || values.put(value.substring(pos, eq), attr) != null
                    || next < value.length() && (value.charAt(next) != ',' || next == value.length() - 1)) {
                throw SegmentResource.invalid("Invalid or duplicate HLS attribute");
            }
            pos = next + 1;
        }
        return values;
    }

    /** Checks an attribute-name character allowed by RFC 8216. / RFC 8216에서 허용하는 속성 이름 문자를 확인한다. */
    private static boolean attributeName(char c) {
        return c == '-' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9';
    }

    /** Resolves a complete or ranged request and checks implicit offsets. / 전체 또는 범위 요청을 해석하고 생략된 위치를 확인한다. */
    private static SegmentResource resource(String url, String range, SegmentResource previous) throws MediaException {
        if (range == null) {
            return new SegmentResource(url);
        }
        int at = range.indexOf('@');
        long length = SegmentResource.unsigned(at < 0 ? range : range.substring(0, at));
        long start;
        if (at >= 0) {
            start = SegmentResource.unsigned(range.substring(at + 1));
        } else {
            if (previous == null || previous.length < 1 || !url.equals(previous.url)) {
                throw SegmentResource.invalid("Implicit HLS byte range has no preceding range at the same URI");
            }
            start = previous.start + previous.length;
        }
        if (length < 1 || start > Long.MAX_VALUE - length) {
            throw SegmentResource.invalid("Invalid HLS byte range extent");
        }
        return new SegmentResource(url, start, length);
    }

    /** Parses a network-order HLS hexadecimal initialization vector. / 네트워크 순서의 HLS 16진 초기화 벡터를 읽는다. */
    private static byte[] parseIv(String value) throws MediaException {
        if (value == null) {
            return null;
        }
        if (value.length() < 3 || value.length() > 34 || value.charAt(0) != '0'
                || value.charAt(1) != 'x' && value.charAt(1) != 'X') {
            throw SegmentResource.invalid("Invalid HLS AES IV");
        }
        byte[] iv = new byte[16];
        // 오른쪽부터 16진 반 바이트를 읽어 벡터 왼쪽의 생략된 자리를 0으로 확장한다.
        for (int i = value.length() - 1, nibble = 0; i >= 2; i--, nibble++) {
            int v = Character.digit(value.charAt(i), 16);
            if (v < 0 || value.charAt(i) > 127) {
                throw SegmentResource.invalid("Invalid HLS AES IV digit");
            }
            iv[15 - nibble / 2] |= (byte) (v << ((nibble & 1) * 4));
        }
        return iv;
    }
}
