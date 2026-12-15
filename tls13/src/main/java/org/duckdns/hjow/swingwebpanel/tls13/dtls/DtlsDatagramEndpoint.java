package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.proto.RecordLayer;

/** DTLS peer endpoint for an owner that supplies the selected datagram route and a timer. / 선택 데이터그램 경로와 타이머를 제공하는 소유자용 DTLS 피어 끝점. */
public final class DtlsDatagramEndpoint {
    /** Initial DTLS handshake retransmission delay. / 초기 DTLS 핸드셰이크 재전송 지연. */
    private static final long FIRST_RETRY = TimeUnit.SECONDS.toNanos(1);
    /** The maximum interval between handshake retries. / 핸드셰이크 재시도 사이의 최대 간격. */
    private static final long MAX_RETRY = TimeUnit.SECONDS.toNanos(60);
    /** Deadline for this initial DTLS handshake. / 초기 DTLS 핸드셰이크 마감. */
    private static final long TIMEOUT = TimeUnit.SECONDS.toNanos(60);
    /** Maximum authenticated payload bytes waiting for the owner. / 소유자의 수신을 기다리는 인증 페이로드 바이트의 최댓값. */
    private static final int MAX_PENDING_APPLICATION = 1024 * 1024;
    /** Maximum count of queued application records. / 대기 중인 응용 레코드 수의 최댓값. */
    private static final int MAX_QUEUED_RECORDS = 256;
    /** Empty datagram array for operations with no output. / 출력이 없는 작업용 빈 데이터그램 배열. */
    private static final byte[][] NO_PACKETS = new byte[0][];

    /** Per-identity randomness. / 식별자별 난수원. */
    private final SecureRandom random = new SecureRandom();
    /** Owned certificate and signature key. / 소유한 인증서와 서명 키. */
    private final DtlsIdentity identity;
    /** Authenticated records waiting to be routed to the upper protocol. / 상위 프로토콜 전달을 기다리는 인증 레코드. */
    private final List<byte[]> application = new ArrayList<byte[]>();
    /** Active DTLS association after the selected route is known. / 선택 경로가 정해진 뒤의 DTLS 연결. */
    private DtlsHandshakeSession session;
    /** Current count of bytes in the application queue. / 응용 대기열의 현재 바이트 수. */
    private int applicationBytes;
    /** Monotonic instant when the handshake was started. / 핸드셰이크를 시작한 시점의 단조 시각. */
    private long started;
    /** Monotonic time at which the next flight retry is due. / 다음 비행 재시도의 단조 예약 시각. */
    private long retryAt;
    /** Current exponential retransmission interval in nanoseconds. / 현재 지수 증가 재전송 간격(나노초). */
    private long retryInterval;
    /** Whether the owner released the endpoint. / 소유자가 끝점을 해제했는지 여부. */
    private boolean closed;

    /** Creates a fresh endpoint certificate for the local SDP. / 로컬 SDP에 사용할 새 끝점 인증서를 만든다. */
    public DtlsDatagramEndpoint() {
        identity = new DtlsIdentity(random, System.currentTimeMillis());
    }

    /** Creates an endpoint that owns an independent copy of the supplied signer. / 지정한 서명기의 독립 복사본을 소유하는 끝점을 만든다.
     * @param certificate application-selected DTLS identity / 앱에서 선택한 DTLS 식별자 */
    public DtlsDatagramEndpoint(DtlsIdentity certificate) {
        identity = certificate.copy(random);
    }

    /** Returns the local SHA-256 certificate fingerprint. / 로컬 인증서의 SHA-256 지문을 반환한다.
     * @return independent fingerprint bytes / 독립 지문 바이트 */
    public byte[] getFingerprint() {
        return identity.getFingerprint();
    }

    /** Enables DTLS on the selected peer route and returns the initial ClientHello if applicable. / 선택한 피어 경로에 DTLS를 적용하고 필요하면 초기 ClientHello를 반환한다.
     * @param client whether this endpoint starts the handshake as client / 클라이언트 역할로 핸드셰이크를 시작하는지 여부
     * @param fingerprints pinset from the remote description / 원격 설명의 지문 집합
     * @param peerBinding selected remote address and port bytes / 선택한 원격 주소와 포트 바이트
     * @param nowNanos monotonic transport time / 단조 전송 시각
     * @return outbound DTLS datagrams / 송신 DTLS 데이터그램
     * @throws Tls13Exception on initial protocol failure / 초기 프로토콜 실패 시 */
    public synchronized byte[][] start(boolean client, byte[][] fingerprints, byte[] peerBinding, long nowNanos) throws Tls13Exception {
        return start(client, fingerprints, peerBinding, nowNanos, false);
    }

    /** Starts the selected datagram path with optional media protection. / 선택 데이터그램 경로에서 선택 미디어 보호를 시작한다.
     * @param client use the DTLS client role / DTLS 클라이언트 역할 사용 여부
     * @param fingerprints remote certificate fingerprints / 원격 인증서 지문
     * @param peerBinding selected peer address and port / 선택한 피어 주소와 포트
     * @param nowNanos monotonic transport time / 단조 전송 시각
     * @param requireSrtp whether to negotiate SRTP for this peer / 이 피어에 SRTP를 협상할지 여부
     * @return outbound DTLS datagrams / 송신 DTLS 데이터그램
     * @throws Tls13Exception on an initial protocol failure / 초기 프로토콜 실패 시 */
    public synchronized byte[][] start(boolean client, byte[][] fingerprints, byte[] peerBinding, long nowNanos, boolean requireSrtp)
            throws Tls13Exception {
        if (closed || session != null) {
            throw new IllegalStateException("The DTLS datagram endpoint has already started or closed");
        }
        session = new DtlsHandshakeSession(client, identity, fingerprints, random, peerBinding, requireSrtp);
        started = nowNanos;
        resetRetry(nowNanos);
        return encode(session.start());
    }

    /** Handles one packet from the authenticated candidate route. / 인증 후보 경로에서 데이터그램 하나를 처리한다.
     * @param wire complete DTLS datagram / 완전한 DTLS 데이터그램
     * @param nowNanos monotonic transport time / 단조 전송 시각
     * @param nowMillis wall clock for checking peer certificate validity / 피어 인증서 기한 확인용 벽시계
     * @return new outbound datagrams / 새 송신 데이터그램
     * @throws Tls13Exception when handshake or certificate verification fails / 핸드셰이크나 인증서 검증 실패 시 */
    public synchronized byte[][] receive(byte[] wire, long nowNanos, long nowMillis) throws Tls13Exception {
        if (!active()) {
            return NO_PACKETS;
        }
        List<DtlsRecord> input;
        try {
            input = DtlsRecord.parseDatagram(wire, 0, wire.length);
        } catch (Tls13Exception e) {
            return NO_PACKETS;
        }
        List<DtlsRecord> output = new ArrayList<DtlsRecord>();
        for (DtlsRecord record : input) { // 같은 데이터그램의 핸드셰이크 완료가 후속 응용 레코드에 먼저 적용된다.
            if (record.getType() == RecordLayer.APPLICATION_DATA) {
                acceptApplication(record);
            } else {
                output.addAll(session.receive(record.encode(), nowMillis));
            }
        }
        if (!output.isEmpty()) {
            resetRetry(nowNanos);
        }
        return encode(output);
    }

    /** Drives the retransmission time and expires a nonresponsive peer. / 재전송 시간을 구동하고 무응답 피어를 만료시킨다.
     * @param nowNanos monotonic transport time / 단조 전송 시각
     * @return datagrams to retransmit now, if any / 이제 재전송할 데이터그램
     * @throws Tls13Exception when the handshake expires or protection fails / 핸드셰이크가 만료되거나 보호에 실패하면 */
    public synchronized byte[][] tick(long nowNanos) throws Tls13Exception {
        if (!active() || session.getState() != DtlsHandshakeSession.State.HANDSHAKING) {
            return NO_PACKETS;
        }
        if (nowNanos - started >= TIMEOUT) {
            session.expire();
            identity.close();
            throw Tls13Exception.protocol(Tls13Exception.HANDSHAKE_FAILURE, "DTLS handshake timed out");
        }
        if (nowNanos - retryAt < 0) {
            return NO_PACKETS;
        }
        byte[][] retry = encode(session.retransmit());
        retryInterval = Math.min(MAX_RETRY, retryInterval * 2);
        retryAt = nowNanos + retryInterval;
        return retry;
    }

    /** Returns the peer's DTLS state for transport integration. / 전송 연계용 피어 DTLS 상태를 반환한다.
     * @return association state / 연결 상태 */
    public synchronized DtlsHandshakeSession.State getState() {
        return closed ? DtlsHandshakeSession.State.CLOSED : (session == null ? DtlsHandshakeSession.State.NEW : session.getState());
    }

    /** Gives a snapshot of certificates received over the authenticated association. / 인증된 연결을 통해 받은 인증서의 스냅샷을 반환한다. */
    public synchronized byte[][] getRemoteCertificates() {
        return getState() == DtlsHandshakeSession.State.CONNECTED ? session.getRemoteCertificates() : new byte[0][];
    }

    /** Returns queued authenticated application payloads in reception order. / 인증한 응용 페이로드를 수신 순서대로 반환한다.
     * @return independent batch of plaintext messages / 평문 메시지의 독립 묶음 */
    public synchronized byte[][] drainApplication() {
        byte[][] result = application.toArray(new byte[application.size()][]);
        application.clear();
        applicationBytes = 0;
        return result;
    }

    /** Protects one application payload for the selected route. / 선택 경로로 보낼 응용 페이로드 하나를 보호한다.
     * @param plaintext SCTP or other upper protocol payload / SCTP 또는 다른 상위 프로토콜 페이로드
     * @return one protected datagram / 보호 데이터그램 하나
     * @throws Tls13Exception on encryption failure / 암호화 실패 시 */
    public synchronized byte[] sendApplication(byte[] plaintext) throws Tls13Exception {
        if (getState() != DtlsHandshakeSession.State.CONNECTED) {
            throw new IllegalStateException("DTLS application data needs a connected transport");
        }
        return session.sendApplication(plaintext).encode();
    }

    /** Exports the authenticated SRTP traffic keys to the endpoint owner. / 인증된 SRTP 전송 키를 끝점 소유자에게 내보낸다.
     * @return RFC 5764 master keys and salts, or null for a data-only connection / RFC 5764 마스터 키와 salt. 데이터 전용 연결은 null */
    public synchronized byte[] exportSrtp() {
        if (getState() != DtlsHandshakeSession.State.CONNECTED) {
            throw new IllegalStateException("SRTP keys need a completed DTLS handshake");
        }
        return session.exportSrtp();
    }

    /** Releases owned keys and returns a close-notify for a connected peer. / 소유 키를 해제하고 연결된 피어에 보낼 close-notify를 반환한다.
     * @return zero or one final datagram / 마지막 데이터그램 0개 또는 1개
     * @throws Tls13Exception when a close alert cannot be protected / 닫힘 경보를 보호할 수 없을 때 */
    public synchronized byte[][] close() throws Tls13Exception {
        if (closed) {
            return NO_PACKETS;
        }
        closed = true;
        try {
            DtlsRecord last = session == null ? null : session.close();
            return last == null ? NO_PACKETS : new byte[][] { last.encode() };
        } finally {
            application.clear();
            applicationBytes = 0;
            identity.close();
        }
    }

    /** Tells whether network packets may be delivered to a live association. / 활성 연결에 네트워크 패킷을 전달할 수 있는지 알려 준다.
     * @return true for handshaking and connected states / 핸드셰이크·연결 상태이면 true */
    private boolean active() {
        DtlsHandshakeSession.State state = getState();
        return state == DtlsHandshakeSession.State.HANDSHAKING || state == DtlsHandshakeSession.State.CONNECTED;
    }

    /** Resets the exponential flight retry interval after sending a new flight. / 새 비행을 송신한 뒤 지수 재시도 간격을 초기화한다.
     * @param now monotonic instant / 단조 시각 */
    private void resetRetry(long now) {
        retryInterval = FIRST_RETRY;
        retryAt = now + FIRST_RETRY;
    }

    /** Authenticates an application record and queues plaintext for the owner. / 응용 레코드를 인증하고 소유자에게 줄 평문을 대기열에 넣는다.
     * @param record application data record / 응용 데이터 레코드 */
    private void acceptApplication(DtlsRecord record) {
        if (session.getState() != DtlsHandshakeSession.State.CONNECTED) {
            return;
        }
        try {
            byte[] plain = session.receiveApplication(record);
            if (plain != null && plain.length > 0 && plain.length <= MAX_PENDING_APPLICATION - applicationBytes
                    && application.size() < MAX_QUEUED_RECORDS) {
                application.add(plain);
                applicationBytes += plain.length;
            }
        } catch (Tls13Exception e) {
            // 인증하지 못한 응용 레코드는 전달하지 않는다.
        }
    }

    /** Encodes each complete record in its own datagram. / 각 완전한 레코드를 자체 데이터그램으로 인코딩한다.
     * @param records outbound record flight / 송신 레코드 묶음
     * @return independent wire data / 독립 전송 데이터 */
    private static byte[][] encode(List<DtlsRecord> records) {
        byte[][] output = new byte[records.size()][];
        for (int i = 0; i < output.length; i++) { // 한 레코드가 여러 데이터그램에 걸치지 않게 한다.
            output[i] = records.get(i).encode();
        }
        return output;
    }
}
