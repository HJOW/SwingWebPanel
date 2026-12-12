package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;

/** Reassembles one DTLS handshake direction in message-sequence order. / 한 방향의 DTLS 핸드셰이크를 메시지 순번 순으로 재조립한다. */
public final class DtlsHandshakeReassembler {
    /** Maximum number of early message sequences kept ahead of the expected one. / 기대 순번보다 앞서 보관할 미래 메시지의 최대 개수. */
    private static final int FUTURE_WINDOW = 16;

    /** One in-progress body and the bit set of received bytes. / 진행 중인 본문 하나와 수신 바이트 비트 집합. */
    private static final class Assembly {
        /** Type advertised by all fragments of this message. / 이 메시지의 모든 조각이 알린 유형. */
        private final int type;
        /** The bounded complete body buffer. / 상한을 확인한 전체 본문 버퍼. */
        private final byte[] body;
        /** Set positions that already received their byte. / 이미 바이트를 받은 위치의 집합. */
        private final BitSet filled;
        /** Number of body bytes still missing. / 아직 받지 못한 본문 바이트 수. */
        private int missing;

        /** Creates a bounded incomplete body. / 상한을 확인한 미완성 본문을 만든다.
         * @param type handshake type / 핸드셰이크 유형
         * @param size full expected body size / 기대 전체 본문 크기 */
        Assembly(int type, int size) {
            this.type = type;
            body = new byte[size];
            filled = new BitSet(size);
            missing = size;
        }

        /** Adds bytes after checking every received overlap. / 이미 받은 모든 겹침을 확인한 뒤 바이트를 추가한다.
         * @param fragment incoming fragment / 수신 조각
         * @throws Tls13Exception when the fragment disagrees with the saved data / 조각이 저장 데이터와 다를 때 */
        void add(DtlsHandshakeFragment fragment) throws Tls13Exception {
            byte[] bytes = fragment.getData();
            int offset = fragment.getOffset();
            for (int i = 0; i < bytes.length; i++) { // 앞서 받은 값과 충돌할 경우 이전 상태를 바꾸지 않는다.
                int position = offset + i;
                if (filled.get(position) && body[position] != bytes[i]) {
                    throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "Inconsistent overlapping DTLS handshake fragments");
                }
            }
            for (int i = 0; i < bytes.length; i++) { // 새 바이트만 누락 카운트에서 뺀다.
                int position = offset + i;
                if (!filled.get(position)) {
                    body[position] = bytes[i];
                    filled.set(position);
                    missing--;
                }
            }
        }
    }

    /** Message bodies buffered by negotiated sequence number. / 협상 순번을 키로 저장한 메시지 본문. */
    private final Map<Integer, Assembly> messages = new HashMap<Integer, Assembly>();
    /** Upper limit for one retained message body. / 본문 하나에 적용하는 상한. */
    private final int maxMessageBytes;
    /** Upper limit for all retained bodies. / 보관한 전체 본문에 적용하는 상한. */
    private final int maxBufferedBytes;
    /** Next sequence to deliver, or 65536 after the last sequence. / 다음 전달 순번. 최종 순번 뒤에는 65536. */
    private int expected;
    /** Sum of bytes allocated for retained body buffers. / 할당한 보관 본문 버퍼의 바이트 합. */
    private int bufferedBytes;

    /** Starts reassembly at the next expected sequence with bounded body memory. / 다음 기대 순번과 제한된 본문 메모리로 재조립을 시작한다.
     * @param firstSequence first expected sequence / 처음 기대하는 순번
     * @param maxMessageBytes maximum body length for one message / 메시지 하나의 최대 본문 길이
     * @param maxBufferedBytes total body allocation limit / 전체 본문 할당 상한 */
    public DtlsHandshakeReassembler(int firstSequence, int maxMessageBytes, int maxBufferedBytes) {
        if (firstSequence < 0 || firstSequence > DtlsHandshakeFragment.MAX_SEQUENCE || maxMessageBytes <= 0
                || maxMessageBytes > DtlsHandshakeFragment.MAX_MESSAGE_LENGTH || maxBufferedBytes < maxMessageBytes) {
            throw new IllegalArgumentException("Invalid DTLS handshake reassembly limits");
        }
        expected = firstSequence;
        this.maxMessageBytes = maxMessageBytes;
        this.maxBufferedBytes = maxBufferedBytes;
    }

    /** Accepts a sequenced fragment, ignoring copies of delivered or far-future messages. / 순번이 있는 조각을 수락하며 전달했거나 아직 먼 미래인 복사본은 건너뛴다.
     * @param fragment received plaintext fragment / 수신한 평문 조각
     * @throws Tls13Exception when lengths or overlapping bytes conflict / 길이나 겹치는 바이트가 충돌할 때 */
    public void offer(DtlsHandshakeFragment fragment) throws Tls13Exception {
        int sequence = fragment.getSequence();
        if (sequence < expected || sequence - expected > FUTURE_WINDOW) {
            return;
        }
        int size = fragment.getMessageLength();
        Integer key = Integer.valueOf(sequence);
        Assembly current = messages.get(key);
        if (current == null) {
            if (size > maxMessageBytes || size > maxBufferedBytes - bufferedBytes) { // 본문 길이만으로 큰 버퍼를 무제한 할당하지 않는다.
                throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "DTLS handshake buffer limit exceeded");
            }
            current = new Assembly(fragment.getType(), size);
            messages.put(key, current);
            bufferedBytes += size;
        } else if (current.type != fragment.getType() || current.body.length != size) {
            throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "Conflicting DTLS handshake message header");
        }
        current.add(fragment);
    }

    /** Removes the next completed message and returns its canonical unfragmented form. / 다음 완료 메시지를 꺼내 표준의 조각화되지 않은 형태로 반환한다.
     * @return next complete message or null while data is missing / 다음 완전한 메시지. 데이터가 부족하면 null */
    public DtlsHandshakeFragment poll() {
        Integer key = Integer.valueOf(expected);
        Assembly next = messages.get(key);
        if (next == null || next.missing != 0) {
            return null;
        }
        messages.remove(key);
        bufferedBytes -= next.body.length;
        return new DtlsHandshakeFragment(next.type, next.body.length, expected++, 0, next.body);
    }
}
