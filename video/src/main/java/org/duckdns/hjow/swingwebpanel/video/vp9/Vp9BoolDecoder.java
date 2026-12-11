package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** VP9 Boolean arithmetic decoder for a bounded compressed partition. / 제한된 압축 파티션용 VP9 Boolean 산술 복호기. */
final class Vp9BoolDecoder {

    /** Raw bits within the partition. / 파티션 내부의 원시 비트. */
    private final Vp9Bits input;
    /** Number of raw data bits still available after the lookahead. / 선행 읽기 뒤에 남아 있는 데이터 비트 수. */
    private int remaining;
    /** Normalized arithmetic interval length. / 정규화한 산술 구간 길이. */
    private int range = 255;
    /** Offset into the arithmetic interval. / 산술 구간 안의 위치. */
    private int value;
    /** Probability observations when decoding an adapting frame. / 적응 프레임 복호에서의 확률 관측치. */
    private final Vp9ProbabilityCounts counts;

    /** Reads the initial value and validates the zero marker. / 초기값과 0 마커를 읽고 검증한다.
     * @param data the packet / 패킷
     * @param start compressed partition start / 압축 파티션 시작
     * @param end compressed partition end, exclusive / 압축 파티션 끝(미포함)
     * @throws MediaException for a damaged marker or incomplete partition / 마커가 잘못되었거나 파티션이 잘렸으면
     */
    Vp9BoolDecoder(byte[] data, int start, int end) throws MediaException {
        this(data, start, end, null);
    }

    /** Starts a tile partition with an optional branch counter. / 선택적 분기 관측치로 타일 파티션을 시작한다.
     * @param data packet bytes / 패킷 바이트
     * @param start partition start / 파티션 시작
     * @param end partition end, exclusive / 파티션 끝(미포함)
     * @param counts frame adaptation counts or null / 프레임 적응 관측치 또는 null
     * @throws MediaException for an invalid compressed partition / 압축 파티션이 잘못되었으면
     */
    Vp9BoolDecoder(byte[] data, int start, int end, Vp9ProbabilityCounts counts) throws MediaException {
        this.counts = counts;
        input = new Vp9Bits(data, start, end);
        remaining = (end - start - 1) * 8;
        value = input.read(8);
        if (bit(128) != 0) {
            throw new MediaException(MediaException.Kind.CORRUPT, "nonzero VP9 arithmetic partition marker");
        }
    }

    /** Reads a Boolean symbol under the probability of zero. / 0의 확률을 기준으로 Boolean 심볼을 읽는다.
     * @param probability integer probability between 0 and 255 / 0~255 사이 정수 확률
     * @return decoded bit / 복호 비트
     * @throws MediaException if renormalization exceeds the partition / 재정규화가 파티션 경계를 넘으면
     */
    int bit(int probability) throws MediaException {
        int split = 1 + (((range - 1) * probability) >> 8);
        int symbol = 0;
        if (value < split) {
            range = split;
        } else {
            symbol = 1;
            value -= split;
            range -= split;
        }
        while (range < 128) { // 구간을 다시 늘리면서 압축 파티션의 비트를 필요한 만큼 가져온다.
            value = (value << 1) | input.read(1);
            range <<= 1;
            remaining--;
        }
        return symbol;
    }

    /** Reads and records a branch from the current probability table. / 현재 확률 표에서 분기를 읽고 기록한다.
     * @param probabilities current table of probabilities / 현재 확률 표
     * @param index probability entry / 확률 항목
     * @return decoded branch / 복호한 분기
     * @throws MediaException if the tile ends early / 타일이 잘렸으면
     */
    int tracked(byte[] probabilities, int index) throws MediaException {
        int value = bit(probabilities[index] & 255);
        observe(index, value);
        return value;
    }

    /** Records a decoded or implicit branch for probability adaptation. / 확률 적응을 위해 복호했거나 암묵적인 분기를 기록한다.
     * @param index probability entry / 확률 항목
     * @param symbol boolean branch / Boolean 분기
     */
    void observe(int index, int symbol) {
        if (counts != null) {
            counts.count(index, symbol);
        }
    }

    /** Reads equiprobable symbols as an unsigned integer. / 같은 확률의 심볼을 부호 없는 정수로 읽는다.
     * @param count number of symbols / 심볼 수
     * @return decoded number / 복호 정수
     * @throws MediaException if the partition is exhausted / 파티션이 끝났으면
     */
    int literal(int count) throws MediaException {
        int result = 0;
        for (int i = 0; i < count; i++) { // 상위 비트부터 조립한다.
            result = (result << 1) | bit(128);
        }
        return result;
    }

    /** Validates the zero padding that follows the decoded partition fields. / 복호한 파티션 필드 뒤의 0 패딩을 검증한다.
     * @throws MediaException if trailing bits are nonzero / 끝 비트가 0이 아니면
     */
    void finish() throws MediaException {
        while (remaining > 0) { // 최대 한 바이트씩 남은 패딩을 확인한다.
            int count = Math.min(8, remaining);
            if (input.read(count) != 0) {
                throw new MediaException(MediaException.Kind.CORRUPT, "invalid VP9 arithmetic partition padding");
            }
            remaining -= count;
        }
    }
}
