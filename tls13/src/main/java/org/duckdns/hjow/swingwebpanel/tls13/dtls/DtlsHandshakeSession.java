package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.net.ssl.SSLException;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Bytes;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.EcCurve;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Ecdh;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.HashAlg;
import org.duckdns.hjow.swingwebpanel.tls13.proto.HandshakeIo;
import org.duckdns.hjow.swingwebpanel.tls13.proto.RecordLayer;
import org.duckdns.hjow.swingwebpanel.tls13.x509.X509Cert;
import org.duckdns.hjow.swingwebpanel.tls13.x509.X509Exception;

/** Drives both sides of an initial mutually authenticated DTLS 1.2 handshake. / 초기 상호 인증 DTLS 1.2 핸드셰이크의 양쪽을 구동한다. */
public final class DtlsHandshakeSession {
    /** Visible state for the datagram transport owner. / 데이터그램 전송 소유자에게 표시하는 상태. */
    public enum State {
        /** No handshake started. / 핸드셰이크 시작 전. */
        NEW,
        /** Exchanging handshake messages. / 핸드셰이크 메시지 교환 중. */
        HANDSHAKING,
        /** The pinned peer proved its identity and Finished. / 고정 피어가 식별자와 Finished를 증명했다. */
        CONNECTED,
        /** Negotiation failed and keys were released. / 협상에 실패해 키를 해제했다. */
        FAILED,
        /** The session was closed. / 세션이 닫혔다. */
        CLOSED
    }

    /** Next handshake messages expected from the peer. / 피어에서 기대하는 다음 핸드셰이크 메시지. */
    private enum Step {
        /** Client hello sent to the server. / 서버에 보낸 클라이언트 Hello. */
        CLIENT_HELLO(HandshakeIo.CLIENT_HELLO),
        /** Server hello sent to the client. / 클라이언트에 보낸 서버 Hello. */
        SERVER_HELLO(HandshakeIo.SERVER_HELLO),
        /** Certificate of either peer. / 양쪽 피어의 인증서. */
        CERTIFICATE(HandshakeIo.CERTIFICATE),
        /** Server key and signature. / 서버 키와 서명. */
        SERVER_KEY(HandshakeIo.SERVER_KEY_EXCHANGE),
        /** Server's client authentication request. / 서버의 클라이언트 인증 요청. */
        REQUEST(HandshakeIo.CERTIFICATE_REQUEST),
        /** End of server flight. / 서버 첫 메시지 묶음 끝. */
        SERVER_DONE(HandshakeIo.SERVER_HELLO_DONE),
        /** Client's ECDHE key. / 클라이언트 ECDHE 키. */
        CLIENT_KEY(HandshakeIo.CLIENT_KEY_EXCHANGE),
        /** Client signature over the transcript. / 트랜스크립트에 대한 클라이언트 서명. */
        CERTIFICATE_VERIFY(HandshakeIo.CERTIFICATE_VERIFY),
        /** First protected Finished of a peer. / 피어의 첫 보호 Finished. */
        FINISHED(HandshakeIo.FINISHED);

        /** Wire handshake message type expected by the step. / 이 단계에서 기대하는 전송 핸드셰이크 유형. */
        final int type;

        /** Associates the message type with this step. / 이 단계에 메시지 유형을 연결한다.
         * @param type expected handshake message type / 기대하는 핸드셰이크 메시지 유형 */
        Step(int type) {
            this.type = type;
        }
    }

    /** One cached send item before record sequence allocation and protection. / 레코드 순번 배정·보호 이전에 보관한 송신 항목 하나. */
    private static final class FlightItem {
        /** DTLS record content type. / DTLS 레코드 내용 유형. */
        private final int type;
        /** Complete handshake or ChangeCipherSpec wire content. / 완전한 핸드셰이크 또는 ChangeCipherSpec 전송 내용. */
        private final byte[] plaintext;
        /** Whether to protect the item in epoch one. / 항목을 에포크 1에서 보호할지 여부. */
        private final boolean protectedRecord;

        /** Captures one owned flight payload before transmitting. / 송신 전에 소유한 메시지 묶음 페이로드 하나를 확보한다.
         * @param type record content type / 레코드 내용 유형
         * @param plaintext owned payload / 소유 페이로드
         * @param protectedRecord whether to use protected epoch one / 보호 에포크 1을 사용할지 여부 */
        FlightItem(int type, byte[] plaintext, boolean protectedRecord) {
            this.type = type;
            this.plaintext = plaintext;
            this.protectedRecord = protectedRecord;
        }
    }

    /** Maximum reassembled body allocation for one handshake message. / 핸드셰이크 메시지 하나의 최대 재조립 본문 할당. */
    private static final int MAX_MESSAGE_BYTES = 1024 * 1024;
    /** Aggregate limit for retained handshake bodies and transcript independently. / 핸드셰이크 본문·트랜스크립트가 각각 보관하는 최대 크기. */
    private static final int MAX_HANDSHAKE_BYTES = 2 * MAX_MESSAGE_BYTES;
    /** Warning level on the DTLS close_notify alert. / DTLS close_notify 경보의 경고 등급. */
    private static final int WARNING = 1;

    /** Whether this endpoint is the DTLS client. / 이 끝점이 DTLS 클라이언트인지 여부. */
    private final boolean client;
    /** Whether the negotiated transport will carry protected media. / 협상 전송이 보호한 미디어를 전달하는지 여부. */
    private final boolean requireSrtp;
    /** Local identity owned by the caller. / 호출자가 소유한 로컬 식별자. */
    private final DtlsIdentity identity;
    /** Deep copy of the remote SDP SHA-256 fingerprints. / 원격 SDP SHA-256 지문의 깊은 복사본. */
    private final byte[][] remoteFingerprints;
    /** Ephemeral local ECDHE exchange, independent of the certificate key. / 인증서 키와 독립적인 로컬 임시 ECDHE 교환. */
    private final Ecdh exchange;
    /** Local random to place in the chosen Hello. / 선택한 Hello에 넣을 로컬 난수. */
    private final byte[] localRandom = new byte[32];
    /** Server cookie secret for this candidate path. / 이 후보 경로의 서버 쿠키 비밀. */
    private final byte[] cookieSecret;
    /** Stable peer endpoint context supplied by the transport owner. / 전송 소유자가 제공하는 고정 피어 끝점 문맥. */
    private final byte[] peerBinding;
    /** Peer Hello random retained for signatures and key expansion. / 서명과 키 확장에 보관하는 피어 Hello 난수. */
    private byte[] peerRandom;
    /** Peer certificate accepted by the SDP fingerprint. / SDP 지문으로 수락한 피어 인증서. */
    private X509Cert peerCertificate;
    /** Signature scheme required by the server's selected cipher suite. / 서버가 고른 암호군의 필수 서명 방식. */
    private int serverScheme;
    /** DER chain of a peer that sent a pinned end entity; published after Finished. / 지문이 일치하는 끝점의 DER 체인. Finished 이후에 공개한다. */
    private byte[][] remoteCertificates;
    /** Server ephemeral key received and verified by the client. / 클라이언트가 수신하고 검증한 서버 임시 키. */
    private byte[] serverPoint;
    /** Ordered inbound handshake reassembly. / 순서가 맞춰진 수신 핸드셰이크 재조립. */
    private final DtlsHandshakeReassembler incoming = new DtlsHandshakeReassembler(0, MAX_MESSAGE_BYTES, MAX_HANDSHAKE_BYTES);
    /** Canonical transcript shared by both roles. / 양쪽 역할에서 공유하는 정규 트랜스크립트. */
    private final DtlsTranscript transcript = new DtlsTranscript(MAX_HANDSHAKE_BYTES);
    /** Current write and read keys once ECDHE has completed. / ECDHE를 마친 뒤의 송신·수신 키. */
    private DtlsKeySchedule keys;
    /** Public connection state, guarded by this session. / 이 세션으로 보호하는 공개 연결 상태. */
    private State state = State.NEW;
    /** Next message expectation for the handshake. / 핸드셰이크에서 다음으로 기대하는 메시지. */
    private Step step;
    /** Outbound message counter within this initial handshake. / 초기 핸드셰이크 안의 송신 메시지 순번. */
    private int handshakeSequence;
    /** Outbound plaintext DTLS record sequence. / 송신 DTLS 평문 레코드 순번. */
    private long recordSequence;
    /** Whether the remote endpoint activated the protected epoch. / 원격 끝점이 보호 에포크를 활성화했는지 여부. */
    private boolean readProtected;
    /** Most recent flight's payloads without their record headers. / 레코드 헤더가 없는 최근 메시지 묶음 페이로드. */
    private final List<FlightItem> lastFlight = new ArrayList<FlightItem>();
    /** Saved repeated ClientHello message while waiting for its valid cookie. / 유효한 쿠키를 기다릴 때 반복 여부를 확인할 ClientHello 메시지. */
    private byte[] challengedHello;
    /** Previously issued cookie challenge handshake bytes. / 앞서 발행한 쿠키 요청 핸드셰이크 바이트. */
    private byte[] cookieChallenge;
    /** Authenticated client Finished used to respond to its protected retransmission. / 보호된 재전송에 응답하는 데 쓰는 인증된 클라이언트 Finished. */
    private byte[] acceptedClientFinished;

    /** Prepares an initial DTLS exchange using the remote fingerprints from signaling. / 시그널링의 원격 지문을 사용해 초기 DTLS 교환을 준비한다.
     * @param client true for DTLS client, false for DTLS server / DTLS 클라이언트면 true, 서버면 false
     * @param identity local signing identity, retained by the caller / 호출자가 소유한 로컬 서명 식별자
     * @param fingerprints remote SHA-256 certificate fingerprints / 원격 SHA-256 인증서 지문
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수원 */
    public DtlsHandshakeSession(boolean client, DtlsIdentity identity, byte[][] fingerprints, SecureRandom random) {
        this(client, identity, fingerprints, random, new byte[0]);
    }

    /** Prepares DTLS on an already selected peer path. / 이미 선택한 피어 경로에서 DTLS를 준비한다.
     * @param client true for DTLS client, false for server / DTLS 클라이언트면 true, 서버면 false
     * @param identity caller-owned local identity / 호출자가 소유한 로컬 식별자
     * @param fingerprints remote SHA-256 fingerprints / 원격 SHA-256 지문
     * @param random cryptographically secure randomness / 암호학적으로 안전한 난수원
     * @param peerBinding fixed representation of the peer address and port / 피어 주소·포트의 고정 표현 */
    public DtlsHandshakeSession(boolean client, DtlsIdentity identity, byte[][] fingerprints, SecureRandom random, byte[] peerBinding) {
        this(client, identity, fingerprints, random, peerBinding, false);
    }

    /** Prepares DTLS on an already selected data or media route. / 이미 선택한 데이터 또는 미디어 경로로 DTLS를 준비한다.
     * @param client true for DTLS client, false for server / DTLS 클라이언트면 true, 서버면 false
     * @param identity caller-owned local identity / 호출자가 소유한 로컬 식별자
     * @param fingerprints remote SHA-256 fingerprints / 원격 SHA-256 지문
     * @param random cryptographically secure randomness / 암호학적으로 안전한 난수원
     * @param peerBinding fixed representation of the peer address and port / 피어 주소·포트의 고정 표현
     * @param requireSrtp whether to negotiate protected media on this route / 이 경로에서 보호 미디어를 협상할지 여부 */
    public DtlsHandshakeSession(boolean client, DtlsIdentity identity, byte[][] fingerprints, SecureRandom random, byte[] peerBinding,
            boolean requireSrtp) {
        if (identity == null || random == null || fingerprints == null || fingerprints.length == 0 || peerBinding == null) {
            throw new IllegalArgumentException("A DTLS peer needs its identity and remote fingerprints");
        }
        remoteFingerprints = new byte[fingerprints.length][];
        for (int i = 0; i < fingerprints.length; i++) { // 이후의 호출자 수정으로 고정하는 지문이 바뀌지 않는다.
            if (fingerprints[i] == null || fingerprints[i].length != 32) {
                throw new IllegalArgumentException("DTLS requires SHA-256 fingerprints");
            }
            remoteFingerprints[i] = fingerprints[i].clone();
        }
        this.client = client;
        this.identity = identity;
        this.requireSrtp = requireSrtp;
        this.peerBinding = peerBinding.clone();
        cookieSecret = client ? new byte[0] : new byte[32];
        random.nextBytes(cookieSecret);
        random.nextBytes(localRandom);
        exchange = new Ecdh(EcCurve.P256, random);
    }

    /** Returns the current association state. / 현재 연결 상태를 반환한다.
     * @return public state / 공개 상태 */
    public synchronized State getState() {
        return state;
    }

    /** Returns copies of the DER certificates after the peer completes authentication. / 피어 인증이 끝난 뒤 DER 인증서의 복사본을 반환한다. */
    synchronized byte[][] getRemoteCertificates() {
        if (state != State.CONNECTED || remoteCertificates == null) {
            return new byte[0][];
        }
        byte[][] result = new byte[remoteCertificates.length][];
        for (int i = 0; i < result.length; i++) { // 호출자가 원본 체인이나 다른 조회 결과를 변경하지 못하게 복사한다.
            result[i] = remoteCertificates[i].clone();
        }
        return result;
    }

    /** Enters the initial handshake and sends ClientHello if this is the client. / 초기 핸드셰이크로 진입하고 클라이언트라면 ClientHello를 보낸다.
     * @return initial record flight, empty for a server / 초기 레코드 묶음. 서버면 빈 목록
     * @throws Tls13Exception if the initial message could not be serialized / 초기 메시지를 직렬화할 수 없으면 */
    public synchronized List<DtlsRecord> start() throws Tls13Exception {
        if (state != State.NEW) {
            throw new IllegalStateException("DTLS handshake has already started");
        }
        state = State.HANDSHAKING;
        if (!client) {
            step = Step.CLIENT_HELLO;
            return Collections.emptyList();
        }
        step = Step.SERVER_HELLO;
        List<DtlsRecord> output = new ArrayList<DtlsRecord>();
        emit(HandshakeIo.CLIENT_HELLO, DtlsHello.client(localRandom, new byte[0], requireSrtp), false, output);
        return output;
    }

    /** Applies records from one peer datagram and returns any resulting flight. / 피어의 데이터그램 하나에서 레코드를 적용하고 결과 메시지 묶음을 반환한다.
     * @param wire datagram bytes / 데이터그램 바이트
     * @param nowMillis validation time for peer certificates / 피어 인증서 검증 시각
     * @return outbound handshake or alert records / 송신 핸드셰이크 또는 경보 레코드
     * @throws Tls13Exception for a failed handshake or verified fatal alert / 실패한 핸드셰이크 또는 검증한 치명적 경보 시 */
    public synchronized List<DtlsRecord> receive(byte[] wire, long nowMillis) throws Tls13Exception {
        if (state != State.HANDSHAKING && state != State.CONNECTED) {
            return Collections.emptyList();
        }
        List<DtlsRecord> records;
        try {
            records = DtlsRecord.parseDatagram(wire, 0, wire.length);
        } catch (Tls13Exception e) {
            return Collections.emptyList();
        }
        List<DtlsRecord> output = new ArrayList<DtlsRecord>();
        try {
            for (DtlsRecord record : records) { // 같은 UDP 데이터그램의 레코드를 수신 순서대로 반영한다.
                if (state == State.CLOSED || state == State.FAILED) {
                    break;
                }
                processRecord(record, nowMillis, output);
            }
            return output;
        } catch (Tls13Exception e) {
            release(State.FAILED);
            throw e;
        }
    }

    /** Re-encodes the latest flight with fresh record sequences and unchanged handshake message sequences. / 새 레코드 순번과 원래 핸드셰이크 메시지 순번으로 최근 메시지 묶음을 다시 인코딩한다.
     * @return retransmitted flight, or empty while waiting silently / 재전송 묶음. 조용히 대기 중이면 빈 목록
     * @throws Tls13Exception on sequence exhaustion or unsupported protection / 순번 공간 소진 또는 지원하지 않는 보호 시 */
    public synchronized List<DtlsRecord> retransmit() throws Tls13Exception {
        if (state != State.HANDSHAKING && (state != State.CONNECTED || client)) {
            return Collections.emptyList();
        }
        List<DtlsRecord> output = new ArrayList<DtlsRecord>(lastFlight.size());
        for (FlightItem item : lastFlight) { // 보호 레코드도 매 송신에 새 순번과 nonce를 사용한다.
            output.add(encode(item));
        }
        return output;
    }

    /** Protects an application record after mutual authentication and Finished. / 상호 인증과 Finished 뒤 응용 레코드를 보호한다.
     * @param plaintext application bytes / 응용 바이트
     * @return authenticated application record / 인증한 응용 레코드
     * @throws Tls13Exception if record protection fails / 레코드 보호가 실패하면 */
    public synchronized DtlsRecord sendApplication(byte[] plaintext) throws Tls13Exception {
        requireConnected();
        return keys.getWrite().seal(RecordLayer.APPLICATION_DATA, plaintext);
    }

    /** Opens an application record from a completed session. / 완료된 세션에서 응용 레코드를 복호한다.
     * @param record received application record / 수신한 응용 레코드
     * @return authenticated plaintext or null for the wrong type, replay or epoch / 인증한 평문. 유형·재생·에포크가 맞지 않으면 null
     * @throws Tls13Exception for a failed record authentication / 레코드 인증 실패 시 */
    public synchronized byte[] receiveApplication(DtlsRecord record) throws Tls13Exception {
        requireConnected();
        byte[] plaintext = record.getType() == RecordLayer.APPLICATION_DATA ? keys.getRead().open(record) : null;
        if (plaintext != null && !client) { // 인증된 응용 데이터는 피어가 마지막 비행을 받았음을 확인한다.
            acceptedClientFinished = null;
            lastFlight.clear();
        }
        return plaintext;
    }

    /** Exports DTLS-SRTP keys only after both Finished messages are authenticated. / 양쪽 Finished를 인증한 뒤에만 DTLS-SRTP 키를 내보낸다.
     * @return client key, server key, client salt, server salt, or null for data-only sessions / 클라이언트 키, 서버 키, 클라이언트 salt, 서버 salt. 데이터 전용 세션은 null */
    public synchronized byte[] exportSrtp() {
        requireConnected();
        return requireSrtp ? keys.exportSrtp() : null;
    }

    /** Closes the session, returning a protected close-notify if one can be sent. / 세션을 닫고 보낼 수 있으면 보호한 close-notify를 반환한다.
     * @return outbound close notification or null / 송신 종료 통지 또는 null
     * @throws Tls13Exception when the close alert cannot be protected / 종료 경보를 보호할 수 없을 때 */
    public synchronized DtlsRecord close() throws Tls13Exception {
        try {
            if (state == State.CONNECTED) {
                return keys.getWrite().seal(RecordLayer.ALERT, new byte[] { WARNING, 0 });
            }
            return null;
        } finally {
            release(State.CLOSED);
        }
    }

    /** Releases an incomplete association whose transport handshake deadline expired. / 전송 핸드셰이크 기한을 넘긴 미완성 연결을 해제한다. */
    synchronized void expire() {
        if (state == State.HANDSHAKING) {
            release(State.FAILED);
        }
    }

    /** Dispatches a plaintext or authenticated protected record to the handshake parser. / 평문 또는 인증된 보호 레코드를 핸드셰이크 파서에 전달한다.
     * @param record validated wire framing / 검증한 전송 프레이밍
     * @param nowMillis certificate validation time / 인증서 검증 시각
     * @param output receiver of newly sent records / 새로 보낼 레코드의 수신 목록
     * @throws Tls13Exception if a relevant handshake or protocol alert fails / 관련 핸드셰이크 또는 프로토콜 경보 처리가 실패하면 */
    private void processRecord(DtlsRecord record, long nowMillis, List<DtlsRecord> output) throws Tls13Exception {
        int type = record.getType();
        if (type == RecordLayer.CHANGE_CIPHER_SPEC && record.getEpoch() == 0 && state == State.HANDSHAKING && step == Step.FINISHED) {
            byte[] signal = record.getFragment();
            if (signal.length == 1 && signal[0] == 1) {
                readProtected = true;
            }
            return;
        }
        if (type != RecordLayer.HANDSHAKE && type != RecordLayer.ALERT) {
            return;
        }
        byte[] data;
        if (record.getEpoch() == 0) { // 보호 에포크를 시작한 뒤에는 평문 경보와 과거 핸드셰이크가 상태를 바꾸지 않는다.
            if (readProtected || state == State.CONNECTED) {
                return;
            }
            data = record.getFragment();
        } else {
            if (!readProtected || keys == null) {
                return;
            }
            try {
                data = keys.getRead().open(record);
            } catch (Tls13Exception e) {
                return;
            }
            if (data == null) {
                return;
            }
        }
        if (type == RecordLayer.ALERT) {
            receiveAlert(data, output);
        } else if (state == State.HANDSHAKING) {
            for (DtlsHandshakeFragment fragment : DtlsHandshakeFragment.parse(data)) { // 레코드 내 조각 순서와 메시지 순번을 별도로 적용한다.
                if (step == Step.CLIENT_HELLO && challengedHello != null && MessageDigest.isEqual(challengedHello, fragment.encode())) {
                    writeCookieChallenge(record.getSequence(), output);
                } else if ((fragment.getType() == HandshakeIo.FINISHED) == (record.getEpoch() != 0)) {
                    incoming.offer(fragment);
                }
            }
            DtlsHandshakeFragment complete;
            while (state == State.HANDSHAKING && (complete = incoming.poll()) != null) { // 다음 메시지가 완성될 때만 상태를 전진시킨다.
                apply(complete, record.getSequence(), nowMillis, output);
            }
        } else if (acceptedClientFinished != null) { // 서버의 마지막 비행을 잃은 클라이언트가 인증된 Finished를 새 레코드로 다시 보냈다.
            for (DtlsHandshakeFragment fragment : DtlsHandshakeFragment.parse(data)) {
                if (MessageDigest.isEqual(acceptedClientFinished, fragment.encode())) {
                    output.addAll(retransmit());
                    break;
                }
            }
        }
    }

    /** Applies the next expected authenticated handshake message. / 기대하는 다음 인증 핸드셰이크 메시지를 적용한다.
     * @param incomingMessage complete canonical handshake message / 완전한 정규 핸드셰이크 메시지
     * @param inputRecordSequence sequence of the last contributing record / 마지막으로 기여한 레코드의 순번
     * @param nowMillis certificate validation time / 인증서 검증 시각
     * @param output new outbound records / 새 송신 레코드
     * @throws Tls13Exception if expected message or proof does not match / 기대 메시지나 증명이 맞지 않으면 */
    private void apply(DtlsHandshakeFragment incomingMessage, long inputRecordSequence, long nowMillis, List<DtlsRecord> output) throws Tls13Exception {
        byte[] body = incomingMessage.getData();
        if (client && step == Step.SERVER_HELLO && incomingMessage.getType() == DtlsHello.HELLO_VERIFY_REQUEST) {
            byte[] cookie = DtlsHello.readVerifyRequest(body);
            transcript.reset(); // ClientHello와 HelloVerifyRequest의 예비 교환을 Finished 해시에서 뺀다.
            lastFlight.clear();
            emit(HandshakeIo.CLIENT_HELLO, DtlsHello.client(localRandom, cookie, requireSrtp), false, output);
            return;
        }
        if (incomingMessage.getType() != step.type) {
            throw Tls13Exception.protocol(Tls13Exception.UNEXPECTED_MESSAGE, "Unexpected DTLS handshake message");
        }
        switch (step) {
            case CLIENT_HELLO:
                DtlsHello hello = DtlsHello.read(body, true);
                byte[] expectedCookie = HashAlg.SHA256.hmac(cookieSecret, peerBinding, DtlsHello.cookieInput(body));
                if (!MessageDigest.isEqual(expectedCookie, hello.cookie)) { // 안 맞는 쿠키도 새 검증 요청으로 되돌린다.
                    byte[] challenge = DtlsHello.verifyRequest(expectedCookie);
                    DtlsHandshakeFragment verify = new DtlsHandshakeFragment(DtlsHello.HELLO_VERIFY_REQUEST, challenge.length,
                            handshakeSequence++, 0, challenge);
                    cookieChallenge = verify.encode();
                    challengedHello = incomingMessage.encode();
                    writeCookieChallenge(inputRecordSequence, output);
                    return;
                }
                Bytes.wipe(cookieSecret);
                challengedHello = null;
                cookieChallenge = null;
                if (requireSrtp && !hello.srtp) {
                    throw Tls13Exception.protocol(Tls13Exception.HANDSHAKE_FAILURE, "The DTLS client did not offer the required SRTP profile");
                }
                recordSequence = Math.max(recordSequence, inputRecordSequence);
                peerRandom = hello.random;
                transcript.add(incomingMessage);
                sendServerFlight(hello, output);
                step = Step.CERTIFICATE;
                return;
            case SERVER_HELLO:
                DtlsHello server = DtlsHello.read(body, false);
                if (server.srtp != requireSrtp) {
                    throw Tls13Exception.protocol(Tls13Exception.HANDSHAKE_FAILURE, "The DTLS server did not select the offered transport profile");
                }
                peerRandom = server.random;
                serverScheme = server.serverScheme();
                transcript.add(incomingMessage);
                step = Step.CERTIFICATE;
                return;
            case CERTIFICATE:
                try {
                    byte[][] chain = DtlsHandshakePayloads.readCertificates(body);
                    peerCertificate = DtlsIdentity.readPeerCertificate(chain[0], remoteFingerprints, nowMillis);
                    remoteCertificates = chain;
                } catch (X509Exception e) {
                    throw Tls13Exception.protocol(Tls13Exception.BAD_CERTIFICATE, e.getMessage());
                }
                if (client && DtlsIdentity.scheme(peerCertificate) != serverScheme) {
                    throw Tls13Exception.protocol(Tls13Exception.BAD_CERTIFICATE, "The server certificate does not match the DTLS cipher suite");
                }
                step = client ? Step.SERVER_KEY : Step.CLIENT_KEY;
                break;
            case SERVER_KEY:
                serverPoint = DtlsHandshakePayloads.readServerKey(body, localRandom, peerRandom, peerCertificate);
                step = Step.REQUEST;
                break;
            case REQUEST:
                DtlsHandshakePayloads.readCertificateRequest(body, identity.scheme());
                step = Step.SERVER_DONE;
                break;
            case SERVER_DONE:
                if (body.length != 0) {
                    throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "ServerHelloDone has a nonempty body");
                }
                transcript.add(incomingMessage);
                sendClientFlight(output);
                step = Step.FINISHED;
                return;
            case CLIENT_KEY:
                byte[] point = DtlsHandshakePayloads.readClientKey(body);
                transcript.add(incomingMessage);
                derive(point);
                step = Step.CERTIFICATE_VERIFY;
                return;
            case CERTIFICATE_VERIFY:
                DtlsHandshakePayloads.readCertificateVerify(body, transcript.snapshot(), peerCertificate);
                step = Step.FINISHED;
                break;
            case FINISHED:
                if (!readProtected || !MessageDigest.isEqual(keys.finished(!client, transcript.hash()), body)) {
                    throw Tls13Exception.protocol(Tls13Exception.DECRYPT_ERROR, "DTLS Finished verification failed");
                }
                transcript.add(incomingMessage);
                lastFlight.clear();
                if (!client) {
                    acceptedClientFinished = incomingMessage.encode();
                    sendFinished(output);
                }
                state = State.CONNECTED;
                return;
            default:
                throw new IllegalStateException("Unknown DTLS handshake step");
        }
        transcript.add(incomingMessage);
    }

    /** Sends the server's authenticated first flight. / 서버의 인증된 첫 메시지 묶음을 보낸다.
     * @param hello validated ClientHello / 검증한 ClientHello
     * @param output new outbound records / 새 송신 레코드
     * @throws Tls13Exception when record creation fails / 레코드 생성이 실패할 때 */
    private void sendServerFlight(DtlsHello hello, List<DtlsRecord> output) throws Tls13Exception {
        emit(HandshakeIo.SERVER_HELLO, DtlsHello.server(localRandom, hello, requireSrtp, identity.scheme()), false, output);
        emit(HandshakeIo.CERTIFICATE, DtlsHandshakePayloads.certificate(identity.getCertificate()), false, output);
        emit(HandshakeIo.SERVER_KEY_EXCHANGE, DtlsHandshakePayloads.serverKey(exchange.publicKey(), peerRandom, localRandom, identity), false, output);
        emit(HandshakeIo.CERTIFICATE_REQUEST, DtlsHandshakePayloads.certificateRequest(), false, output);
        emit(HandshakeIo.SERVER_HELLO_DONE, new byte[0], false, output);
    }

    /** Sends the client's identity proof and first encrypted Finished. / 클라이언트 식별자 증명과 첫 암호화 Finished를 보낸다.
     * @param output new outbound records / 새 송신 레코드
     * @throws Tls13Exception on a key or encoding failure / 키 또는 인코딩 실패 시 */
    private void sendClientFlight(List<DtlsRecord> output) throws Tls13Exception {
        lastFlight.clear();
        emit(HandshakeIo.CERTIFICATE, DtlsHandshakePayloads.certificate(identity.getCertificate()), false, output);
        emit(HandshakeIo.CLIENT_KEY_EXCHANGE, DtlsHandshakePayloads.clientKey(exchange.publicKey()), false, output);
        derive(serverPoint);
        emit(HandshakeIo.CERTIFICATE_VERIFY, DtlsHandshakePayloads.certificateVerify(transcript.snapshot(), identity), false, output);
        sendFinished(output);
    }

    /** Sends ChangeCipherSpec and the role's signed transcript confirmation. / ChangeCipherSpec와 역할별 서명 트랜스크립트 확인을 보낸다.
     * @param output new outbound records / 새 송신 레코드
     * @throws Tls13Exception when protection fails / 보호가 실패하면 */
    private void sendFinished(List<DtlsRecord> output) throws Tls13Exception {
        send(new FlightItem(RecordLayer.CHANGE_CIPHER_SPEC, new byte[] { 1 }, false), output);
        emit(HandshakeIo.FINISHED, keys.finished(client, transcript.hash()), true, output);
    }

    /** Records and encodes the next outbound message. / 다음 송신 메시지를 기록하고 인코딩한다.
     * @param type handshake message type / 핸드셰이크 메시지 유형
     * @param body complete message body / 완전한 메시지 본문
     * @param secure whether to apply epoch-one protection / 에포크 1 보호를 적용할지 여부
     * @param output new outbound records / 새 송신 레코드
     * @throws Tls13Exception on encoding or encryption failure / 인코딩 또는 암호화 실패 시 */
    private void emit(int type, byte[] body, boolean secure, List<DtlsRecord> output) throws Tls13Exception {
        DtlsHandshakeFragment message = new DtlsHandshakeFragment(type, body.length, handshakeSequence++, 0, body);
        transcript.add(message);
        send(new FlightItem(RecordLayer.HANDSHAKE, message.encode(), secure), output);
    }

    /** Replies to a new or repeated ClientHello with the matching cookie challenge. / 같거나 반복된 ClientHello에 대응하는 쿠키 요청을 보낸다.
     * @param clientSequence received ClientHello record sequence / 수신 ClientHello 레코드 순번
     * @param output new outbound records / 새 송신 레코드 */
    private void writeCookieChallenge(long clientSequence, List<DtlsRecord> output) {
        output.add(new DtlsRecord(RecordLayer.HANDSHAKE, DtlsRecord.VERSION_10, 0, clientSequence, cookieChallenge));
        recordSequence = Math.max(recordSequence, clientSequence + 1);
    }

    /** Caches a flight item and sends it with a fresh record sequence. / 메시지 묶음 항목을 보관하고 새 레코드 순번으로 보낸다.
     * @param item outgoing payload / 송신 페이로드
     * @param output new outbound records / 새 송신 레코드
     * @throws Tls13Exception on record protection or sequence failure / 레코드 보호 또는 순번 실패 시 */
    private void send(FlightItem item, List<DtlsRecord> output) throws Tls13Exception {
        output.add(encode(item));
        lastFlight.add(item);
    }

    /** Encodes a flight item with the next sequence of its own epoch. / 해당 에포크의 다음 순번으로 메시지 묶음 항목을 인코딩한다.
     * @param item outbound flight payload / 송신 메시지 묶음 페이로드
     * @return fresh DTLS record / 새 DTLS 레코드
     * @throws Tls13Exception on sequence exhaustion or protection failure / 순번 공간 소진 또는 보호 실패 시 */
    private DtlsRecord encode(FlightItem item) throws Tls13Exception {
        if (item.protectedRecord) {
            return keys.getWrite().seal(item.type, item.plaintext);
        }
        if (recordSequence > DtlsRecord.MAX_SEQUENCE) {
            throw Tls13Exception.protocol(Tls13Exception.INTERNAL_ERROR, "DTLS plaintext record sequence exhausted");
        }
        return new DtlsRecord(item.type, DtlsRecord.VERSION_12, 0, recordSequence++, item.plaintext);
    }

    /** Finishes ECDHE and derives keys through ClientKeyExchange. / ECDHE를 완료하고 ClientKeyExchange까지의 기록으로 키를 파생한다.
     * @param point peer ephemeral key / 피어 임시 키
     * @throws Tls13Exception when the key exchange could not be completed / 키 교환을 완료할 수 없으면 */
    private void derive(byte[] point) throws Tls13Exception {
        byte[] premaster = null;
        try {
            premaster = exchange.sharedSecret(point);
            keys = new DtlsKeySchedule(premaster, client ? localRandom : peerRandom, client ? peerRandom : localRandom, transcript.hash(), client);
        } catch (SSLException e) {
            throw Tls13Exception.protocol(Tls13Exception.ILLEGAL_PARAMETER, "DTLS ECDHE exchange failed");
        } finally {
            if (premaster != null) {
                Bytes.wipe(premaster);
            }
            exchange.destroy();
        }
    }

    /** Handles DTLS close-notify and fatal alerts. / DTLS close-notify와 치명적 경보를 처리한다.
     * @param alert alert bytes / 경보 바이트
     * @param output outgoing alert records / 송신 경보 레코드
     * @throws Tls13Exception when the peer reports a fatal failure / 피어가 치명적 실패를 보고할 때 */
    private void receiveAlert(byte[] alert, List<DtlsRecord> output) throws Tls13Exception {
        if (alert.length == 2 && alert[1] == 0) {
            DtlsRecord response = close();
            if (response != null) {
                output.add(response);
            }
        } else if (alert.length == 2 && alert[0] == 2) {
            throw Tls13Exception.protocol(alert[1] & 0xff, "DTLS peer sent a fatal alert");
        }
    }

    /** Requires that the peer proved its certificate and completed the handshake. / 피어가 인증서를 증명하고 핸드셰이크를 마쳤어야 한다. */
    private void requireConnected() {
        if (state != State.CONNECTED) {
            throw new IllegalStateException("DTLS application data needs an authenticated handshake");
        }
    }

    /** Releases protocol-owned secrets and sets the final state. / 프로토콜이 소유한 비밀을 해제하고 최종 상태를 설정한다.
     * @param finalState closed or failed association state / 종료 또는 실패 연결 상태 */
    private void release(State finalState) {
        if (keys != null) {
            keys.close();
        }
        exchange.destroy();
        Bytes.wipe(cookieSecret);
        transcript.reset();
        lastFlight.clear();
        challengedHello = null;
        cookieChallenge = null;
        acceptedClientFinished = null;
        remoteCertificates = null;
        state = finalState;
    }
}
