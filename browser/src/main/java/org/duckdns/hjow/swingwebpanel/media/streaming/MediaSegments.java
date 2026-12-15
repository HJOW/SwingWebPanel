package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Incremental byte-stream framing shared by Media Source Extensions and streaming players.
 * Media Source Extensions와 스트리밍 재생기가 공통으로 사용하는 증분 바이트 스트림 구분기. */
public abstract class MediaSegments {
    /** Limit for encoded bytes in one unfinished unit. / 완료되지 않은 단위의 인코딩 바이트 한도. */
    public static final int MAX_UNIT_BYTES = 64 * 1024 * 1024;

    /** Completed and validated container unit. / 경계를 검증한 완성 컨테이너 단위. */
    public static final class Segment {
        /** True for initialization data. / 초기화 데이터이면 true. */
        public final boolean initialization;
        /** Earliest timestamp in seconds; NaN for initialization units. / 초 단위 최솟값 시각. 초기화 데이터이면 NaN. */
        public final double timestamp;
        /** End timestamp in seconds, or NaN for initialization units. / 초 단위 종료 시각. 초기화 단계이면 NaN. */
        public final double endTimestamp;
        /** This segment's immutable encoded bytes. / 세그먼트의 불변 인코딩 바이트. */
        private final byte[] data;
        /** Whether the indexed track requires common encryption. / 색인 트랙이 공통 암호를 사용하는지 여부. */
        private final boolean protectedTrack;
        /** Consecutive PSSH groups within this segment. / 이 세그먼트 안의 연속 PSSH 그룹. */
        private final List<byte[]> headers;

        /** Creates an owned segment. / 소유 세그먼트를 만든다.
         * @param initialization whether this is initialization data / 초기화 데이터인지 여부
         * @param timestamp earliest presentation time / 가장 이른 표시 시간
         * @param endTimestamp end of the coded timeline / 인코딩 시간축 끝
         * @param data owned encoded bytes / 소유 인코딩 바이트 */
        Segment(boolean initialization, double timestamp, double endTimestamp, byte[] data) {
            this(initialization, timestamp, endTimestamp, data, false, Collections.<byte[]>emptyList());
        }

        /** Creates an owned segment with its protection metadata. / 보호 메타데이터를 포함한 소유 세그먼트를 만든다.
         * @param initialization whether this is initialization data / 초기화 데이터인지 여부
         * @param timestamp earliest presentation time / 가장 이른 표시 시간
         * @param endTimestamp end of the coded timeline / 인코딩 시간축 끝
         * @param data owned encoded bytes / 소유 인코딩 바이트
         * @param protectedTrack whether the track is protected / 트랙 보호 여부
         * @param headers owned PSSH groups / 소유 PSSH 그룹 */
        Segment(boolean initialization, double timestamp, double endTimestamp, byte[] data, boolean protectedTrack, List<byte[]> headers) {
            this.initialization = initialization;
            this.timestamp = timestamp;
            this.endTimestamp = endTimestamp;
            this.data = data;
            this.protectedTrack = protectedTrack;
            this.headers = headers;
        }

        /** Reports whether this segment uses a protected track. / 이 세그먼트가 보호 트랙을 사용하는지 보고한다. */
        public boolean hasProtection() {
            return protectedTrack;
        }

        /** Returns independent EME initialization data copies. / EME 초기화 데이터의 독립 복사본들을 반환한다. */
        public List<byte[]> protectionHeaders() {
            List<byte[]> copy = new ArrayList<byte[]>(headers.size());
            for (byte[] header : headers) { // 각 그룹을 별개의 배열로 복사한다.
                copy.add(header.clone());
            }
            return copy;
        }

        /** Returns the number of retained bytes. / 보관한 바이트 수를 반환한다.
         * @return number of bytes / 바이트 수 */
        public int length() {
            return data.length;
        }

        /** Returns an independent copy of the encoded unit. / 인코딩 단위의 독립 복사본을 반환한다.
         * @return encoded bytes / 인코딩 바이트 */
        public byte[] bytes() {
            return data.clone();
        }

        /** Writes the bytes without lending their backing array. / 원래 배열을 외부에 공개하지 않고 바이트를 쓴다.
         * @param out destination stream / 출력 스트림
         * @throws IOException on write failure / 쓰기 실패 시 */
        void writeTo(OutputStream out) throws IOException {
            out.write(data);
        }
    }

    /** Allocated capacity may exceed the valid byte count. / 할당 용량이 유효 바이트 수보다 클 수 있다. */
    byte[] bytes = new byte[0];
    /** Number of buffered bytes. / 보관한 바이트 수. */
    int count;
    /** Offset of the next container element. / 다음 컨테이너 요소의 위치. */
    int cursor;

    /** Returns the count of partially received bytes. / 부분 수신한 바이트 수를 반환한다.
     * @return bytes retained for an incomplete unit / 미완성 단위에 보관한 바이트 */
    public final int pendingLength() {
        return count;
    }

    /** Creates the parser for an already supported stream type. / 이미 지원을 확인한 스트림 형식의 구분기를 만든다.
     * @param webm true for WebM, false for ISO base media / WebM이면 true, ISO 기본 미디어이면 false
     * @return independent incremental parser / 독립 증분 구분기 */
    public static MediaSegments create(boolean webm) {
        return webm ? new WebmSegments() : new IsoMediaSegments();
    }

    /** Appends bytes and extracts all complete units available so far. / 바이트를 추가하고 현재 완성된 단위를 모두 추출한다.
     * @param data encoded bytes to copy / 복사할 인코딩 바이트
     * @return complete segments in input order / 입력 순서의 완성 세그먼트
     * @throws MediaException if the input is invalid or exceeds limits / 입력이 올바르지 않거나 한도를 넘으면 */
    public final List<Segment> append(byte[] data) throws MediaException {
        if (data.length > MAX_UNIT_BYTES - count) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "unfinished media segment exceeds the byte limit");
        }
        int total = count + data.length;
        if (total > bytes.length) {
            int capacity = Math.max(total, Math.min(MAX_UNIT_BYTES, Math.max(512, bytes.length * 2)));
            bytes = Arrays.copyOf(bytes, capacity);
        }
        System.arraycopy(data, 0, bytes, count, data.length);
        count = total;
        return parse(false);
    }

    /** Ends the input, consuming a final valid unknown-size unit and detecting truncated input. / 입력을 마치며 마지막 길이 미정 단위를 읽고 잘림을 검사한다.
     * @return final completed segments / 마지막 완성 세그먼트
     * @throws MediaException if the input ends in an incomplete element / 입력이 불완전한 요소에서 끝나면 */
    public final List<Segment> end() throws MediaException {
        List<Segment> result = parse(true);
        if (count != 0) {
            throw invalid("truncated media segment");
        }
        return result;
    }

    /** Drops bytes of an unfinished append while keeping the latest complete initialization. / 마지막 완성 초기화는 보유하고 끝나지 않은 추가의 바이트를 지운다. */
    public final void reset() {
        bytes = new byte[0];
        count = 0;
        cursor = 0;
        resetUnit();
    }

    /** Parses complete units at the current input position. / 현재 입력 위치에서 완성 단위를 처리한다.
     * @param end whether the input is finished / 입력이 끝났는지 여부
     * @return complete units / 완성 단위
     * @throws MediaException for invalid media framing / 미디어 구분이 올바르지 않으면 */
    private List<Segment> parse(boolean end) throws MediaException {
        List<Segment> result = new ArrayList<Segment>();
        int discard = parseUnits(end, result);
        if (discard > 0) { // 해석한 바이트를 한 번에 제거하여 남은 입력 조각을 보존한다.
            System.arraycopy(bytes, discard, bytes, 0, count - discard);
            count -= discard;
            cursor -= discard;
            discarded(discard);
            if (count == 0 && bytes.length > 1024 * 1024) {
                bytes = new byte[0];
            }
        }
        return result;
    }

    /** Parses elements and reports the consumed prefix. / 요소를 처리하고 처리한 접두부 길이를 반환한다.
     * @param end true when the input is finished / 입력이 끝났으면 true
     * @param result completed units / 완성 단위
     * @return byte count no longer needed / 더 이상 필요하지 않은 바이트 수
     * @throws MediaException for malformed input / 입력이 손상됐으면 */
    abstract int parseUnits(boolean end, List<Segment> result) throws MediaException;

    /** Clears partial framing specific to a container format. / 형식에 따른 부분 구분 상태를 지운다. */
    abstract void resetUnit();

    /** Updates container offsets after a prefix was discarded. / 접두부를 버린 뒤 형식별 위치를 옮긴다.
     * @param amount discarded bytes / 버린 바이트 수 */
    abstract void discarded(int amount);

    /** Copies precisely one encoded unit. / 인코딩 단위 하나의 범위를 복사한다.
     * @param start first byte / 첫 바이트
     * @param end exclusive last byte / 끝 다음 바이트
     * @return owned byte array / 소유 바이트 배열 */
    final byte[] copy(int start, int end) {
        return Arrays.copyOfRange(bytes, start, end);
    }

    /** Reports a malformed segment consistently for both formats. / 두 형식에서 손상 세그먼트 오류를 일관되게 알린다.
     * @param reason invalid structure / 올바르지 않은 구조
     * @return corruption failure / 손상 오류 */
    static MediaException invalid(String reason) {
        return new MediaException(MediaException.Kind.CORRUPT, reason);
    }
}
