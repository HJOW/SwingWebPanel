package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;

/** Frames initialization data and clusters from an incremental WebM byte stream.
 * 증분 WebM 바이트 스트림에서 초기화 데이터와 클러스터를 구분한다. */
final class WebmSegments extends MediaSegments {
    /** EBML document header. / EBML 문서 헤더. */
    private static final int EBML = 0x1A45DFA3;
    /** WebM Segment parent. / WebM Segment 부모 요소. */
    private static final int SEGMENT = 0x18538067;
    /** Segment Info. / Segment Info 요소. */
    private static final int INFO = 0x1549A966;
    /** Segment Track Entries. / Segment의 트랙 항목. */
    private static final int TRACKS = 0x1654AE6B;
    /** Encoded media cluster. / 인코딩 미디어 클러스터. */
    private static final int CLUSTER = 0x1F43B675;
    /** Default timecode scale in nanoseconds. / 시간 단위의 기본 나노초 값. */
    private static final long DEFAULT_SCALE = 1000000L;

    /** Size and offsets of an EBML element whose header is available. / 헤더를 읽을 수 있는 EBML 요소의 길이와 위치. */
    private static final class Element {
        /** EBML ID including the leading length marker. / 길이 표식을 포함하는 EBML ID. */
        final int id;
        /** Offset of the first size byte. / 첫 길이 바이트 위치. */
        final int sizeAt;
        /** Start of the payload. / 본문 시작. */
        final int body;
        /** Payload size or -1 for unknown. / 본문 길이. 알 수 없으면 -1. */
        final long size;

        /** Creates parsed element bounds. / 해석한 요소 범위를 만든다.
         * @param id EBML ID / EBML ID
         * @param sizeAt size field offset / 길이 필드 위치
         * @param body input offset of the payload / 본문의 입력 위치
         * @param size payload size or -1 / 본문 길이 또는 -1 */
        Element(int id, int sizeAt, int body, long size) {
            this.id = id;
            this.sizeAt = sizeAt;
            this.body = body;
            this.size = size;
        }

        /** Returns the end of a finite element. / 길이가 있는 요소의 끝 위치를 반환한다.
         * @return exclusive end, or unbounded when size is unknown / 끝 다음 위치. 길이 미정이면 무제한 값 */
        long end() {
            return size < 0 ? Long.MAX_VALUE : body + size;
        }
    }

    /** Start of an unfinished initialization unit. / 끝나지 않은 초기화 단위의 시작. */
    private int initStart = -1;
    /** First size byte of the Segment parent. / Segment 부모의 첫 길이 바이트. */
    private int segmentSizeAt = -1;
    /** Number of bytes in the parent Segment size field. / 부모 Segment 길이 필드의 바이트 수. */
    private int segmentSizeBytes;
    /** End declared by the original Segment header during initialization. / 초기화 중 원래 Segment 헤더가 선언한 끝. */
    private long declaredEnd;
    /** Whether Info has been parsed in the active initialization unit. / 현재 초기화 단위의 Info를 읽었는지 여부. */
    private boolean haveInfo;
    /** Timecode scale parsed from the unfinished initialization. / 완료되지 않은 초기화에서 읽은 시간 단위. */
    private long pendingScale = DEFAULT_SCALE;
    /** Timecode scale from the last complete initialization. / 마지막 완성 초기화의 시간 단위. */
    private long scale = DEFAULT_SCALE;
    /** Codec delay by required audio and video track ID. / 각 클러스터에 필요한 오디오·영상 트랙의 코덱 지연. */
    private final Map<Integer, Long> tracks = new HashMap<Integer, Long>();
    /** Nominal sample durations available in the latest initialization. / 마지막 초기화의 기본 표본 길이. */
    private final Map<Integer, Long> durations = new HashMap<Integer, Long>();
    /** Whether a valid initialization has been received. / 유효한 초기화를 받았는지 여부. */
    private boolean initialized;
    /** Start of a pending cluster, or -1 between clusters. / 대기 중 클러스터의 시작. 클러스터 사이에서는 -1. */
    private int clusterStart = -1;
    /** Exclusive end offset of the current cluster, or -1 if its header has unknown size. / 현재 클러스터의 끝. 헤더의 길이가 미정이면 -1. */
    private int clusterEnd;
    /** Timestamp of the current cluster, -1 before reading Timecode. / 현재 클러스터의 시간값. Timecode를 받기 전에는 -1. */
    private long clusterTime;
    /** First block presentation time. / 첫 블록의 표시 시각. */
    private long firstTime;
    /** Presentation time of the last block in this cluster. / 이 클러스터의 마지막 블록 표시 시각. */
    private long lastTime;
    /** Tracks with at least one block in the current cluster. / 현재 클러스터에 블록이 있는 트랙. */
    private final Set<Integer> present = new HashSet<Integer>();
    /** Earlier timestamp per track, used when the track has no declared duration. / 트랙 길이 미지정 시 사용하는 트랙별 이전 시각. */
    private final Map<Integer, Long> previous = new HashMap<Integer, Long>();
    /** Latest inferred presentation end of the cluster in nanoseconds. / 추정한 가장 늦은 클러스터 표시 종료 나노초. */
    private double intervalEnd;

    /** Consumes complete WebM elements and clusters. / 완성 WebM 요소와 클러스터를 처리한다.
     * @param end whether the stream is finished / 스트림이 끝났는지 여부
     * @param result completed initialization and cluster units / 완성 초기화 및 클러스터 단위
     * @return count of discarded bytes / 버릴 수 있는 바이트 수
     * @throws MediaException if elements are incomplete or invalid / 요소가 불완전하거나 올바르지 않으면 */
    @Override
    int parseUnits(boolean end, List<Segment> result) throws MediaException {
        while (cursor < count || clusterStart >= 0) { // 실제 헤더가 있는 동안 초기화와 클러스터 상태를 갱신한다.
            if (clusterStart >= 0) {
                if (!readCluster(end, result)) {
                    break;
                }
                continue;
            }
            Element element = header(cursor, count);
            if (element == null) {
                break;
            }
            if (initStart >= 0 && segmentSizeAt < 0) { // EBML 헤더 다음에는 Segment의 헤더가 필요하다.
                if (element.id != SEGMENT) {
                    throw invalid("WebM EBML header is missing its Segment");
                }
                segmentSizeAt = element.sizeAt;
                segmentSizeBytes = element.body - element.sizeAt;
                declaredEnd = element.end();
                cursor = element.body;
                continue;
            }
            if (element.id == CLUSTER) {
                if (!initialized || initStart >= 0 || element.size > MAX_UNIT_BYTES || element.end() > Integer.MAX_VALUE && element.size >= 0) {
                    throw invalid("unexpected WebM Cluster or excessive size");
                }
                clusterStart = cursor;
                clusterEnd = element.size < 0 ? -1 : (int) element.end();
                clusterTime = -1;
                firstTime = Long.MIN_VALUE;
                lastTime = Long.MIN_VALUE;
                intervalEnd = Double.NEGATIVE_INFINITY;
                present.clear();
                cursor = element.body;
                continue;
            }
            if (element.size < 0 || element.size > MAX_UNIT_BYTES) {
                throw invalid("invalid WebM element size");
            }
            if (element.end() > count) {
                break;
            }
            if (element.id == EBML) {
                if (initStart >= 0) {
                    throw invalid("WebM initialization was interrupted by an EBML header");
                }
                initStart = cursor;
                pendingScale = DEFAULT_SCALE;
            } else if (initStart >= 0) {
                readInitialization(element, result);
            } else if (!initialized) {
                throw invalid("WebM initialization must start with an EBML header");
            }
            cursor = (int) element.end();
        }
        return initStart >= 0 ? initStart : (clusterStart >= 0 ? clusterStart : cursor);
    }

    /** Reads time scale and playable track info from initialization. / 초기화에서 시간 단위와 트랙 정보를 읽는다.
     * @param element complete Segment child / 완성 Segment 자식 요소
     * @param result destination for completed units / 완성 단위를 넣을 곳
     * @throws MediaException if Info and Tracks do not obey the initialization order / Info와 Tracks가 초기화 순서를 지키지 않으면 */
    private void readInitialization(Element element, List<Segment> result) throws MediaException {
        if (element.end() > declaredEnd) {
            throw invalid("WebM initialization exceeds the declared Segment size");
        }
        if (element.id == INFO) {
            haveInfo = true;
            int end = (int) element.end();
            for (int at = element.body; at < end;) { // Info의 시간 단위 값을 확인한다.
                Element field = contained(at, end);
                if (field.id == 0x2AD7B1) {
                    pendingScale = uint(field);
                    if (pendingScale < 1 || pendingScale > 1000000000L) {
                        throw invalid("invalid WebM TimecodeScale");
                    }
                }
                at = (int) field.end();
            }
        } else if (element.id == TRACKS) {
            if (!haveInfo) {
                throw invalid("WebM initialization Tracks precede Info");
            }
            byte[] init = copy(initStart, (int) element.end());
            int size = segmentSizeAt - initStart;
            init[size] = (byte) ((1 << (9 - segmentSizeBytes)) - 1);
            for (int i = 1; i < segmentSizeBytes; i++) { // 초기화와 각 미디어 조각을 함께 열 수 있도록 부모 길이를 미정으로 표시한다.
                init[size + i] = (byte) 255;
            }
            Map<Integer, Long> ids = new HashMap<Integer, Long>();
            Map<Integer, Long> times = new HashMap<Integer, Long>();
            for (WebmFile.Track track : WebmFile.parseVideoSource(new ArrayByteSource(init), 1).getTracks()) { // 현재 초기화로 알려진 미디어 트랙을 등록한다.
                if (track.isEnabled() && (track.getType() == 1 || track.getType() == 2)) {
                    long delay = track.getCodecDelay();
                    if (track.getNumber() < 1 || delay < 0 || delay > Integer.MAX_VALUE
                            || ids.put(Integer.valueOf(track.getNumber()), Long.valueOf(delay)) != null) {
                        throw invalid("invalid WebM track number or codec delay");
                    }
                    times.put(Integer.valueOf(track.getNumber()), Long.valueOf(track.getDefaultDuration()));
                }
            }
            if (ids.isEmpty()) {
                throw invalid("WebM initialization has no enabled media tracks");
            }
            tracks.clear();
            tracks.putAll(ids);
            durations.clear();
            durations.putAll(times);
            previous.clear();
            initialized = true;
            scale = pendingScale;
            resetUnit();
            result.add(new Segment(true, Double.NaN, Double.NaN, init));
        }
    }

    /** Consumes children of a finite or unknown-size Cluster. / 길이가 정해졌거나 미정인 Cluster의 자식 요소를 처리한다.
     * @param end whether the whole stream has finished / 전체 스트림이 끝났는지 여부
     * @param result destination for complete units / 완성 단위를 넣을 곳
     * @return true when one cluster finished / 클러스터 하나를 마치면 true
     * @throws MediaException if a child lies outside the cluster or lacks its timestamp / 자식이 범위 밖에 있거나 시간값이 없으면 */
    private boolean readCluster(boolean end, List<Segment> result) throws MediaException {
        int limit = clusterEnd < 0 ? count : Math.min(clusterEnd, count);
        while (cursor < limit) { // 수신한 클러스터 자식 요소를 순회한다.
            Element child = header(cursor, limit);
            if (child == null) {
                break;
            }
            if (clusterEnd < 0 && topLevel(child.id)) {
                publishCluster(result);
                return true;
            }
            if (child.size < 0 || child.size > MAX_UNIT_BYTES || (clusterEnd >= 0 && child.end() > clusterEnd)) {
                throw invalid("invalid WebM Cluster child size");
            }
            if (child.end() > limit) {
                break;
            }
            if (child.id == 0xE7) {
                if (clusterTime >= 0) {
                    throw invalid("duplicate WebM Cluster Timecode");
                }
                clusterTime = uint(child);
            } else if (child.id == 0xA3) {
                readBlock(child);
            } else if (child.id == 0xA0) {
                int boxEnd = (int) child.end();
                for (int at = child.body; at < boxEnd;) { // BlockGroup의 Block에서 트랙과 상대 시각을 확인한다.
                    Element member = contained(at, boxEnd);
                    if (member.id == 0xA1) {
                        readBlock(member);
                    }
                    at = (int) member.end();
                }
            }
            cursor = (int) child.end();
        }
        if (cursor == clusterEnd || (end && clusterEnd < 0 && cursor == count)) {
            publishCluster(result);
            return true;
        }
        if (clusterEnd >= 0 && count >= clusterEnd) {
            throw invalid("truncated WebM Cluster element");
        }
        return false;
    }

    /** Validates timing and records the track of a coded block. / 인코딩 블록의 시각을 검사하고 트랙을 기록한다.
     * @param block complete Block or SimpleBlock / 완성 Block 또는 SimpleBlock
     * @throws MediaException if block headers or ordering are invalid / 블록 헤더 또는 순서가 올바르지 않으면 */
    private void readBlock(Element block) throws MediaException {
        if (clusterTime < 0 || block.size < 5) {
            throw invalid("WebM block precedes a valid Cluster Timecode");
        }
        int width = width(bytes[block.body] & 255, 8);
        if (block.size < width + 4) {
            throw invalid("truncated WebM Block header");
        }
        long number = unsigned(block.body, width, true);
        if (number < 1 || number > Integer.MAX_VALUE) {
            throw invalid("invalid WebM Block track number");
        }
        int at = block.body + width;
        int relative = (short) (((bytes[at] & 255) << 8) | (bytes[at + 1] & 255));
        if (clusterTime > Long.MAX_VALUE / scale - Short.MAX_VALUE) {
            throw invalid("WebM block timestamp exceeds the supported range");
        }
        Integer track = Integer.valueOf((int) number);
        Long delay = tracks.get(track);
        long time = (clusterTime + relative) * scale - (delay == null ? 0L : delay.longValue());
        if (time < lastTime) { // 코덱 지연을 제하고 실제 표시 시각의 순서를 확인한다.
            throw invalid("WebM block presentation timestamps are out of order");
        }
        lastTime = time;
        if (firstTime == Long.MIN_VALUE) {
            firstTime = lastTime;
        }
        present.add(track);
        Long nominal = durations.get(track);
        Long prior = previous.put(track, Long.valueOf(time));
        double span = nominal != null ? nominal.longValue() : 0.0;
        if (span <= 0.0 && prior != null && time > prior.longValue()) {
            span = (double) time - prior.longValue();
        }
        intervalEnd = Math.max(intervalEnd, time + Math.max(0.0, span));
    }

    /** Emits the encoded cluster and its presentation timestamp. / 인코딩 클러스터와 표시 시각을 보낸다.
     * @param result destination of the completed unit / 완성 단위를 넣을 곳
     * @throws MediaException if a required media track has no block / 필요한 미디어 트랙에 블록이 없으면 */
    private void publishCluster(List<Segment> result) throws MediaException {
        if (!present.containsAll(tracks.keySet())) {
            throw invalid("WebM Cluster lacks a block for an enabled media track");
        }
        result.add(new Segment(false, firstTime / 1000000000.0, intervalEnd / 1000000000.0, copy(clusterStart, cursor)));
        clusterStart = -1;
        present.clear();
    }

    /** Checks headers that end an unknown-size cluster. / 길이 미정 클러스터를 끝내는 헤더인지 확인한다.
     * @param id candidate EBML ID / 후보 EBML ID
     * @return true for a known outer element / 인식하는 상위 요소면 true */
    private static boolean topLevel(int id) {
        return id == CLUSTER || id == EBML || id == 0x1C53BB6B || id == 0x1043A770 || id == 0x1254C367;
    }

    /** Reads a contained finite element. / 상위 요소 범위에 포함되고 길이가 정해진 요소를 읽는다.
     * @param start starting offset / 시작 위치
     * @param end parent element end / 부모 요소 끝
     * @return finite element / 길이가 정해진 요소
     * @throws MediaException if the element is incomplete / 요소가 불완전하면 */
    private Element contained(int start, int end) throws MediaException {
        Element element = header(start, end);
        if (element == null || element.end() > end) {
            throw invalid("invalid contained WebM element");
        }
        return element;
    }

    /** Reads EBML IDs and length fields without requiring their payload yet. / 본문 없이도 EBML ID 및 길이 필드를 읽는다.
     * @param start header offset / 헤더 위치
     * @param limit available bytes / 사용할 수 있는 바이트 수
     * @return header or null if incomplete / 헤더 또는 불완전하면 null
     * @throws MediaException for malformed integers / 정수 인코딩이 잘못됐으면 */
    private Element header(int start, int limit) throws MediaException {
        if (start >= limit) {
            return null;
        }
        int idBytes = width(bytes[start] & 255, 4);
        int sizeAt = start + idBytes;
        if (sizeAt >= limit) {
            return null;
        }
        int sizeBytes = width(bytes[sizeAt] & 255, 8);
        if (sizeAt + sizeBytes > limit) {
            return null;
        }
        int id = (int) unsigned(start, idBytes, false);
        long size = unsigned(sizeAt, sizeBytes, true);
        long unknown = (1L << (7 * sizeBytes)) - 1L;
        return new Element(id, sizeAt, sizeAt + sizeBytes, size == unknown ? -1 : size);
    }

    /** Reads an unsigned payload integer. / 부호 없는 본문 정수를 읽는다.
     * @param element complete integer element / 완성 정수 요소
     * @return nonnegative value / 음이 아닌 값
     * @throws MediaException if it is out of range / 범위를 벗어나면 */
    private long uint(Element element) throws MediaException {
        if (element.size < 1 || element.size > 8) {
            throw invalid("invalid WebM integer field");
        }
        long value = unsigned(element.body, (int) element.size, false);
        if (value < 0) {
            throw invalid("WebM integer exceeds supported range");
        }
        return value;
    }

    /** Reads a complete unsigned EBML integer. / 완성된 부호 없는 EBML 정수를 읽는다.
     * @param start byte offset / 바이트 위치
     * @param width encoded byte count / 인코딩 바이트 수
     * @param strip remove the width marker / 길이 표식을 지울지 여부
     * @return decoded bits / 복호한 비트 값 */
    private long unsigned(int start, int width, boolean strip) {
        long value = (bytes[start] & 255) & (strip ? (255 >>> width) : 255);
        for (int i = 1; i < width; i++) { // 빅 엔디언 바이트를 더한다.
            value = (value << 8) | (bytes[start + i] & 255);
        }
        return value;
    }

    /** Determines the field width from its leading set bit. / 첫 번째 1비트에서 필드 길이를 판정한다.
     * @param first first byte / 첫 바이트
     * @param max maximum width of this field / 이 필드의 최대 길이
     * @return width in bytes / 바이트 길이
     * @throws MediaException if no valid marker exists / 올바른 표식이 없으면 */
    private static int width(int first, int max) throws MediaException {
        int width = Integer.numberOfLeadingZeros(first) - 23;
        if (width > max) {
            throw invalid("invalid WebM variable-length integer");
        }
        return width;
    }

    /** Drops partially acquired initialization and cluster bounds. / 부분 수신한 초기화 및 클러스터 범위를 지운다. */
    @Override
    void resetUnit() {
        initStart = -1;
        segmentSizeAt = -1;
        haveInfo = false;
        clusterStart = -1;
        present.clear();
    }

    /** Translates pending offsets after advancing the buffer. / 버퍼의 앞부분을 버린 뒤 대기 중인 위치를 옮긴다.
     * @param amount removed prefix length / 제거한 접두부 길이 */
    @Override
    void discarded(int amount) {
        if (initStart >= 0) {
            initStart -= amount;
            if (segmentSizeAt >= 0) {
                segmentSizeAt -= amount;
                declaredEnd -= amount;
            }
        }
        if (clusterStart >= 0) {
            clusterStart -= amount;
            if (clusterEnd >= 0) {
                clusterEnd -= amount;
            }
        }
    }
}
