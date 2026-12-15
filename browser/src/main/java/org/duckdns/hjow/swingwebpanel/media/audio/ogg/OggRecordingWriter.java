package org.duckdns.hjow.swingwebpanel.media.audio.ogg;

import java.io.IOException;
import java.io.OutputStream;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Emits Ogg audio headers and packets across independently delivered recording slices. / 독립적으로 전달하는 녹음 조각들에 걸쳐 Ogg 오디오 헤더와 패킷을 출력한다. */
public final class OggRecordingWriter {
    /** Ordered logical Ogg pages. / 순서가 있는 논리 Ogg 페이지. */
    private final OggPageWriter writer;
    /** Last packet that can still carry the final page flag. / 최종 페이지 플래그를 기록할 수 있는 마지막 패킷. */
    private byte[] pending;
    /** Ending granule of the pending packet. / 대기 패킷의 마지막 그라뉼. */
    private long granule;
    /** Whether the writer completed the logical stream. / 논리 스트림을 마쳤는지 여부. */
    private boolean ended;

    /** Writes separately paged identification and subsequent codec headers. / 식별 헤더와 다음 코덱 헤더를 별도 페이지로 기록한다. */
    public OggRecordingWriter(OutputStream out, int serial, byte[][] headers) throws IOException, MediaException {
        if (headers.length < 2) {
            throw new IllegalArgumentException("Missing Ogg recording headers");
        }
        writer = new OggPageWriter(out, serial);
        writer.packet(headers[0], 0);
        writer.flush(false);
        for (int i = 1; i < headers.length; i++) { // 식별 뒤의 코덱 헤더를 오디오 패킷 전까지 모두 저장한다.
            writer.packet(headers[i], 0);
        }
        writer.flush(false);
    }

    /** Queues the newest codec packet and emits the previous packet to the output. / 최신 코덱 패킷을 보관하고 이전 패킷을 출력에 기록한다.
     * @param data owned packet bytes / 소유 패킷 바이트
     * @param endingSample ending sample position / 마지막 표본 위치
     * @throws IOException on an output error / 출력 오류 시
     * @throws MediaException if the packet cannot be laced / 패킷을 레이싱할 수 없으면 */
    public void packet(byte[] data, long endingSample) throws IOException, MediaException {
        if (ended || data.length == 0 || endingSample < granule) {
            throw new IllegalArgumentException("Invalid or unordered Ogg recording packet");
        }
        if (pending != null) {
            writer.packet(pending, granule);
            writer.flush(false);
        }
        pending = data;
        granule = endingSample;
    }

    /** Writes the final complete packet with the EOS flag. / EOS 플래그로 마지막 완전 패킷을 쓴다. */
    public void finish() throws IOException, MediaException {
        if (ended) {
            return;
        }
        ended = true;
        if (pending != null) {
            writer.packet(pending, granule);
            writer.flush(true);
            pending = null;
        }
    }
}
