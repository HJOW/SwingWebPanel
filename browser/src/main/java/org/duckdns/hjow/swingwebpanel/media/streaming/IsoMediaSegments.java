package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.Bytes;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4File;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4Track;

/** Frames fragmented ISO base media streams using the MSE byte-stream format.
 * MSE 바이트 스트림 형식에 따라 조각화 ISO 기본 미디어 스트림을 구분한다. */
final class IsoMediaSegments extends MediaSegments {
    /** Maximum coded samples in a single track run. / 단일 트랙 런의 최대 인코딩 표본 수. */
    private static final long MAX_RUN_SAMPLES = 262144L;

    /** Bounds and type of one complete ISO box. / 완성 ISO 상자 하나의 범위와 유형. */
    private static final class Box {
        /** Four-character type. / 네 글자 유형. */
        final String type;
        /** Payload offset in the input array. / 입력 배열의 본문 위치. */
        final int body;
        /** Exclusive end of the box. / 상자 끝 다음 위치. */
        final int end;

        /** Creates a box location. / 상자 위치를 만든다.
         * @param type box type / 상자 유형
         * @param body payload offset / 본문 위치
         * @param end exclusive end / 끝 다음 위치 */
        Box(String type, int body, int end) {
            this.type = type;
            this.body = body;
            this.end = end;
        }
    }

    /** Retained complete initialization for validating sample offsets. / 표본 위치를 검증하기 위한 완성 초기화 데이터. */
    private byte[] initialization;
    /** Most recent track ID to timestamp scale mapping. / 최근의 트랙 식별자별 시간 단위. */
    private final Map<Integer, Integer> timescales = new HashMap<Integer, Integer>();
    /** Start of the current initialization or fragment; -1 between units. / 현재 초기화 또는 조각 시작. 단위 사이에서는 -1. */
    private int start = -1;
    /** True when an ftyp is waiting for moov. / ftyp 뒤의 moov를 기다리면 true. */
    private boolean haveFileType;
    /** True after moof until all referenced bytes have arrived. / moof 이후 참조하는 모든 바이트가 올 때까지 true. */
    private boolean haveFragment;
    /** Earliest fragment decode timestamp. / 조각의 가장 이른 복호 시각. */
    private double timestamp;
    /** Latest decode interval end of the current fragment. / 현재 조각의 가장 늦은 복호 구간 끝. */
    private double endTimestamp;
    /** Fragment decode start times by track ID. / 트랙 ID별 조각 복호 시작 시각. */
    private final Map<Integer, Double> starts = new HashMap<Integer, Double>();
    /** Available media payload ranges, relative to the start of the unit. / 단위 시작 기준으로 받은 미디어 본문 범위. */
    private final List<int[]> payload = new ArrayList<int[]>();

    /** Extracts initialization and media units in byte order. / 바이트 순서대로 초기화와 미디어 단위를 추출한다.
     * @param end whether no further bytes are expected / 추가 입력이 없을지 여부
     * @param result destination of complete units / 완성 단위를 넣을 곳
     * @return number of consumed bytes / 소비한 바이트 수
     * @throws MediaException if the segment structure is invalid / 세그먼트 구조가 올바르지 않으면 */
    @Override
    int parseUnits(boolean end, List<Segment> result) throws MediaException {
        while (cursor < count) { // 입력 경계 안에서 완성된 최상위 상자를 하나씩 처리한다.
            Box box = box(cursor, count, end);
            if (box == null) {
                break;
            }
            if ("ftyp".equals(box.type)) {
                if (start != -1 || box.end - box.body < 8 || (box.end - box.body) % 4 != 0) {
                    throw invalid("invalid ftyp in media byte stream");
                }
                start = cursor;
                haveFileType = true;
            } else if ("moov".equals(box.type)) {
                if (!haveFileType) {
                    throw invalid("moov is missing its ftyp");
                }
                verifyInit(box, 0);
                byte[] init = copy(start, box.end);
                Map<Integer, Integer> scales = new HashMap<Integer, Integer>();
                Mp4File file = Mp4File.parse(init);
                for (Mp4Track track : file.getTracks()) { // 새 초기화의 트랙 시간 단위를 수집한다.
                    if (track.getId() == 0 || scales.put(Integer.valueOf(track.getId()), Integer.valueOf(track.getTimescale())) != null) {
                        throw invalid("invalid track ID in media initialization");
                    }
                }
                if (scales.isEmpty()) {
                    throw invalid("media initialization has no tracks");
                }
                timescales.clear();
                timescales.putAll(scales);
                initialization = init;
                result.add(new Segment(true, Double.NaN, Double.NaN, init, file.hasSupportedProtection(), file.protectionHeaders()));
                resetUnit();
            } else if ("styp".equals(box.type)) {
                if (start != -1 || initialization == null || box.end - box.body < 8) {
                    throw invalid("invalid styp in media byte stream");
                }
                start = cursor;
            } else if ("moof".equals(box.type)) {
                if (haveFileType || haveFragment || initialization == null) {
                    throw invalid("moof requires a complete initialization and previous fragment");
                }
                if (start < 0) {
                    start = cursor;
                }
                timestamp = fragmentTime(box);
                haveFragment = true;
            } else if ("mdat".equals(box.type)) {
                if (!haveFragment) {
                    throw invalid("mdat without a preceding moof");
                }
                payload.add(new int[] { box.body - start, box.end - start });
                Mp4File complete = completeFragment(box.end);
                if (complete != null) {
                    result.add(new Segment(false, timestamp, endTimestamp, copy(start, box.end),
                            complete.hasSupportedProtection(), complete.protectionHeaders(initialization.length)));
                    resetUnit();
                }
            }
            cursor = box.end;
        }
        return start < 0 ? cursor : start;
    }

    /** Verifies that initialization has fragment defaults and no sample tables. / 초기화에 조각 기본값이 있고 실제 샘플 표가 비었는지 검증한다.
     * @param parent box whose children are examined / 자식 상자를 검사할 상위 상자
     * @param depth nesting level / 중첩 깊이
     * @throws MediaException if the box structure is invalid / 상자 구조가 올바르지 않으면 */
    private void verifyInit(Box parent, int depth) throws MediaException {
        if (depth > 12) {
            throw invalid("nested media initialization boxes exceed limit");
        }
        boolean fragmentDefaults = false;
        for (int at = parent.body; at < parent.end;) { // 중첩된 샘플 표의 항목 수를 확인한다.
            Box child = nested(at, parent.end);
            String type = child.type;
            if ("mvex".equals(type)) {
                fragmentDefaults = true;
            } else if ("trak".equals(type) || "mdia".equals(type) || "minf".equals(type) || "stbl".equals(type)) {
                verifyInit(child, depth + 1);
            } else if ("stco".equals(type) || "co64".equals(type) || "stsc".equals(type) || "stts".equals(type)
                    || "ctts".equals(type) || "stsz".equals(type)) {
                int entries = child.body + ("stsz".equals(type) ? 8 : 4);
                if (entries > child.end - 4 || Bytes.be32(bytes, entries) != 0) {
                    throw invalid("media initialization contains sample entries");
                }
            }
            at = child.end;
        }
        if (depth == 0 && !fragmentDefaults) {
            throw invalid("fragmented media initialization is missing mvex");
        }
    }

    /** Finds the earliest track decode time in a fragment. / 조각의 트랙들에서 가장 이른 복호 시각을 찾는다.
     * @param fragment moof bounds / moof 범위
     * @return timestamp in seconds / 초 단위 시각
     * @throws MediaException if a track has invalid timing or addressing / 트랙 시각이나 주소 지정이 올바르지 않으면 */
    private double fragmentTime(Box fragment) throws MediaException {
        int tracks = 0;
        boolean allDefaultBase = true;
        double first = Double.POSITIVE_INFINITY;
        for (int at = fragment.body; at < fragment.end;) { // 조각의 각 traf를 시간축에 대응시킨다.
            Box box = nested(at, fragment.end);
            if ("traf".equals(box.type)) {
                tracks++;
                Box header = null;
                Box time = null;
                boolean firstRun = true;
                for (int child = box.body; child < box.end;) { // tfhd·tfdt와 트랙 런을 검증한다.
                    Box field = nested(child, box.end);
                    if ("tfhd".equals(field.type)) {
                        header = field;
                    } else if ("tfdt".equals(field.type)) {
                        time = field;
                    } else if ("trun".equals(field.type)) {
                        if (field.end - field.body < 8 || Bytes.be32(bytes, field.body + 4) > MAX_RUN_SAMPLES
                                || (firstRun && (bytes[field.body + 3] & 1) == 0)) {
                            throw invalid("invalid movie-relative track run");
                        }
                        firstRun = false;
                    }
                    child = field.end;
                }
                if (header == null || header.end - header.body < 8 || time == null || time.end - time.body < 8 || firstRun
                        || (bytes[header.body + 3] & 1) != 0) {
                    throw invalid("invalid track fragment header, time or run");
                }
                Integer id = Integer.valueOf((int) Bytes.be32(bytes, header.body + 4));
                Integer scale = timescales.get(id);
                int version = bytes[time.body] & 255;
                if (scale == null || version > 1 || (version == 1 && time.end - time.body < 12)) {
                    throw invalid("invalid fragment decode time or track ID");
                }
                long ticks = version == 0 ? Bytes.be32(bytes, time.body + 4) : positiveLong(time.body + 4);
                double begin = (double) ticks / scale.intValue();
                starts.put(id, Double.valueOf(begin));
                first = Math.min(first, begin);
                allDefaultBase &= (bytes[header.body + 1] & 2) != 0;
            }
            at = box.end;
        }
        if (tracks == 0 || (tracks > 1 && !allDefaultBase)) {
            throw invalid("fragment does not use movie-fragment-relative addressing");
        }
        return first;
    }

    /** Checks that the available mdat boxes contain all sample extents from the existing MP4 index.
     * 기존 MP4 색인이 참조하는 모든 표본 범위를 현재 mdat 상자가 포함하는지 확인한다.
     * @param end end offset of the latest mdat / 최근 mdat의 끝 위치
     * @return the complete parsed fragment or null while incomplete / 완전히 구분한 조각 또는 미완성이면 null
     * @throws MediaException if offsets are invalid / 표본 위치가 올바르지 않으면 */
    private Mp4File completeFragment(int end) throws MediaException {
        int size = end - start;
        int header = initialization.length;
        if (size > MAX_UNIT_BYTES - header) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "initialization and fragment exceed media size limit");
        }
        byte[] indexed = new byte[header + size];
        System.arraycopy(initialization, 0, indexed, 0, header);
        System.arraycopy(bytes, start, indexed, header, size);
        boolean missing = false;
        boolean samples = false;
        endTimestamp = timestamp;
        Mp4File file = Mp4File.parse(indexed);
        for (Mp4Track track : file.getTracks()) { // 각 트랙 런의 표본 범위를 실제 mdat 본문과 비교한다.
            long duration = 0L;
            for (int i = 0; i < track.getSampleCount(); i++) { // 표본마다 인코딩된 범위를 검사한다.
                long offset = track.getOffset(i) - header;
                int length = track.getSize(i);
                if (offset < 0 || length <= 0 || offset > MAX_UNIT_BYTES - length) {
                    throw invalid("invalid fragmented media sample extent");
                }
                long limit = offset + length;
                samples = true;
                duration += track.getDuration(i);
                if (offset >= size) {
                    missing = true;
                    continue;
                }
                boolean found = false;
                for (int[] range : payload) { // 현재까지 수신한 mdat 범위에 온전히 들어 있는지 확인한다.
                    if (offset >= range[0] && limit <= range[1]) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    throw invalid("sample extent is outside the media data payload");
                }
            }
            Double begin = starts.get(Integer.valueOf(track.getId()));
            if (begin != null) {
                endTimestamp = Math.max(endTimestamp, begin.doubleValue() + (double) duration / track.getTimescale());
            }
        }
        if (!samples) {
            throw invalid("fragment has no samples");
        }
        return missing ? null : file;
    }

    /** Reads a complete contained box. / 부모 안의 완성 상자를 읽는다.
     * @param at box start / 상자 시작
     * @param end end of parent / 부모의 끝
     * @return complete child box / 완성 자식 상자
     * @throws MediaException if a child exceeds its parent / 자식이 부모 범위를 넘으면 */
    private Box nested(int at, int end) throws MediaException {
        Box child = box(at, end, true);
        if (child == null) {
            throw invalid("truncated contained ISO box");
        }
        return child;
    }

    /** Reads a size and type when the complete box is available. / 전체 상자가 수신되면 길이와 유형을 읽는다.
     * @param at box start / 상자 시작
     * @param limit number of bytes available in this scope / 이 범위에서 사용할 수 있는 바이트 수
     * @param end whether the scope is final / 범위가 완성 상태인지 여부
     * @return complete box, or null if more input is needed / 완성 상자 또는 입력이 더 필요하면 null
     * @throws MediaException for invalid box lengths / 상자 길이가 올바르지 않으면 */
    private Box box(int at, int limit, boolean end) throws MediaException {
        if (limit - at < 8) {
            return null;
        }
        long size = Bytes.be32(bytes, at);
        int header = 8;
        if (size == 1) {
            if (limit - at < 16) {
                return null;
            }
            size = positiveLong(at + 8);
            header = 16;
        } else if (size == 0) {
            if (!end) {
                return null;
            }
            size = limit - at;
        }
        String type = new String(bytes, at + 4, 4, java.nio.charset.Charset.forName("ISO-8859-1"));
        if ("uuid".equals(type)) {
            header += 16;
        }
        if (size < header || size > MAX_UNIT_BYTES) {
            throw invalid("invalid ISO media box length");
        }
        return size > limit - at ? null : new Box(type, at + header, at + (int) size);
    }

    /** Reads an unsigned 64-bit positive field that fits the supported Java range. / Java 범위에 들어 있는 부호 없는 64비트 필드를 읽는다.
     * @param at field offset / 필드 위치
     * @return field value / 필드 값
     * @throws MediaException for overflow / 값이 범위를 벗어나면 */
    private long positiveLong(int at) throws MediaException {
        long high = Bytes.be32(bytes, at);
        if ((high & 0x80000000L) != 0) {
            throw invalid("ISO media unsigned field exceeds supported range");
        }
        return (high << 32) | Bytes.be32(bytes, at + 4);
    }

    /** Clears state for one unfinished unit. / 완성하지 못한 단위 하나의 상태를 지운다. */
    @Override
    void resetUnit() {
        start = -1;
        haveFileType = false;
        haveFragment = false;
        payload.clear();
        starts.clear();
    }

    /** Translates the pending unit offset after clearing a consumed prefix. / 소비한 앞부분을 제거한 뒤 대기 단위 위치를 옮긴다.
     * @param amount removed prefix length / 제거한 접두부 길이 */
    @Override
    void discarded(int amount) {
        if (start >= 0) {
            start -= amount;
        }
    }
}
