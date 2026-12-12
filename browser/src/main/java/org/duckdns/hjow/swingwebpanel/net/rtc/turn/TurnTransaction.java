package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;

/** Drives one bounded request through TURN retransmissions and authentication challenges. / TURN 재전송과 인증 도전을 거치는 기한 있는 요청 하나를 실행한다. */
final class TurnTransaction {
    /** Creates a fresh unsigned STUN message for one transaction ID. / 트랜잭션 ID 하나로 서명 전 STUN 메시지를 생성한다. */
    interface Request {
        /** Supplies the method-specific attributes. / 메서드별 속성을 제공한다.
         * @param id newly allocated identifier / 새로 할당한 식별자
         * @return request before credentials are appended / 자격 증명 추가 전 요청 */
        StunMessage.Builder build(byte[] id);
    }

    /** First retransmission delay of one UDP transaction. / UDP 트랜잭션 하나의 최초 재전송 간격. */
    private static final int INITIAL_RTO_MS = 500;
    /** Standard maximum number of UDP transmissions for one request. / 요청 하나의 표준 UDP 송신 횟수 한도. */
    private static final int MAX_SENDS = 7;
    /** Bound on new transactions triggered by a changed challenge. / 도전 변경으로 새로 시작할 수 있는 트랜잭션 수의 한도. */
    private static final int MAX_CHALLENGES = 2;

    /** Server endpoint for every response in this request. / 이 요청에서 모든 응답을 받는 서버 끝점. */
    private final InetSocketAddress server;
    /** Shared long-term credential state of the allocation. / 할당이 공유하는 장기 자격 증명 상태. */
    private final TurnAuthentication authentication;
    /** Method number of the signed requests. / 서명 요청의 메서드 번호. */
    private final int method;
    /** Creates a request with the current request data for a new transaction. / 현재 요청 자료로 새 트랜잭션의 요청을 만드는 작성기. */
    private final Request factory;
    /** Source for unpredictable transaction identifiers. / 예측 불가능한 트랜잭션 식별자의 공급자. */
    private final SecureRandom random;
    /** Total deadline across all challenge attempts. / 모든 도전 시도에 적용하는 전체 기한. */
    private final long deadline;
    /** Current outbound transaction identifier. / 현재 송신 트랜잭션 식별자. */
    private final byte[] transactionId = new byte[StunMessage.TRANSACTION_ID_SIZE];
    /** Encoded request retained unchanged for retransmission. / 재전송을 위해 그대로 보관하는 인코딩한 요청. */
    private byte[] request;
    /** Earliest time for the next send. / 다음에 송신할 수 있는 최초 시각. */
    private long nextSend;
    /** The elapsed wait before retrying a request. / 다음 요청 재시도까지의 대기 시간. */
    private int rtoMs;
    /** Sends since the most recent nonce change. / 가장 최근 nonce 변경 이후의 송신 횟수. */
    private int sent;
    /** Number of valid credential challenges consumed. / 소비한 유효 자격 증명 도전 수. */
    private int challenges;
    /** Authenticated final response, or null before completion. / 완료한 인증 응답. 완료 전에는 null. */
    private StunMessage response;

    /** Starts a server-authenticated transaction on the owner's monotonic clock. / 소유자의 단조 시계에서 서버 인증 트랜잭션을 시작한다.
     * @param server configured UDP server / 설정한 UDP 서버
     * @param authentication shared allocation credentials / 공유 할당 자격 증명
     * @param method STUN method number / STUN 메서드 번호
     * @param factory factory for method-specific fields / 메서드별 속성 작성기
     * @param random cryptographic transaction randomness / 암호학적 트랜잭션 난수
     * @param now initial monotonic time / 최초 단조 시각
     * @param timeoutMs total request lifetime / 요청 전체 수명 */
    TurnTransaction(InetSocketAddress server, TurnAuthentication authentication, int method, Request factory, SecureRandom random,
            long now, int timeoutMs) {
        if (server == null || server.isUnresolved() || server.getPort() == 0 || timeoutMs <= 0) {
            throw new IllegalArgumentException("TURN requires a resolved server and a positive transaction timeout");
        }
        this.server = server;
        this.authentication = authentication;
        this.method = method;
        this.factory = factory;
        this.random = random;
        this.deadline = now + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        restart(now);
    }

    /** Produces a first send or a byte-identical retransmission at the current timer tick. / 현재 타이머 시각에 최초 송신이나 바이트가 같은 재전송을 생성한다.
     * @param now monotonic time / 단조 시각
     * @return datagram to send or null while waiting / 보낼 데이터그램. 기다리는 동안 null
     * @throws SocketTimeoutException when no usable response arrives by the deadline / 기한에 쓸 수 있는 응답이 없을 때 */
    byte[] poll(long now) throws SocketTimeoutException {
        if (response != null) {
            return null;
        }
        if (now - deadline >= 0 || (sent >= MAX_SENDS && now - nextSend >= 0)) {
            throw new SocketTimeoutException("TURN request timed out");
        }
        if (now - nextSend < 0) {
            return null;
        }
        sent++;
        nextSend = now + TimeUnit.MILLISECONDS.toNanos(sent == MAX_SENDS ? INITIAL_RTO_MS * 16 : rtoMs);
        rtoMs *= 2;
        return request.clone();
    }

    /** Consumes matching responses and starts a new request only for an accepted challenge. / 일치하는 응답을 처리하고 수락한 도전의 경우에만 새 요청을 시작한다.
     * @param source actual UDP packet source / 실제 UDP 패킷 출처
     * @param message parsed STUN message / 해석한 STUN 메시지
     * @param now monotonic receive time / 단조 수신 시각
     * @throws IOException on an authenticated error or unusable credential challenge / 인증 오류 또는 사용할 수 없는 자격 증명 도전 시 */
    void receive(InetSocketAddress source, StunMessage message, long now) throws IOException {
        MessageClass kind = message.getMessageClass();
        if (response != null || sent == 0 || now - deadline >= 0 || !server.equals(source) || message.getMethod() != method
                || !Arrays.equals(transactionId, message.getTransactionId())
                || (kind != MessageClass.SUCCESS_RESPONSE && kind != MessageClass.ERROR_RESPONSE)
                || (message.getAttribute(StunIntegrity.FINGERPRINT) != null && !StunIntegrity.verifyFingerprint(message))) {
            return;
        }
        if (kind == MessageClass.SUCCESS_RESPONSE) {
            if (authentication.verify(message)) {
                response = message;
            }
            return;
        }
        int status = TurnAuthentication.errorCode(message.getAttribute(TurnAuthentication.ERROR_CODE));
        if (status == TurnAuthentication.UNAUTHENTICATED || status == TurnAuthentication.STALE_NONCE) {
            if (challenges >= MAX_CHALLENGES || !authentication.challenge(message)) {
                throw new IOException("TURN server authentication failed (" + status + ")");
            }
            challenges++;
            restart(now);
        } else if (authentication.verify(message)) {
            int verifiedStatus = TurnAuthentication.errorCode(authentication.covered(message, TurnAuthentication.ERROR_CODE));
            throw new IOException("TURN server rejected the request (" + verifiedStatus + ")");
        }
    }

    /** Supplies the final authenticated result when it is available. / 완료한 인증 결과가 있으면 제공한다.
     * @return authenticated response or null while pending / 인증 응답. 대기 중이면 null */
    StunMessage response() {
        return response;
    }

    /** Issues a fresh identifier distinct from retransmissions after a changed challenge. / 도전 변경 뒤 재전송과 구분되는 새 식별자를 발급한다.
     * @param now monotonic start time / 단조 시작 시각 */
    private void restart(long now) {
        random.nextBytes(transactionId);
        request = authentication.encode(factory.build(transactionId));
        sent = 0;
        nextSend = now;
        rtoMs = INITIAL_RTO_MS;
    }
}
