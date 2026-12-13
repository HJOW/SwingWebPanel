package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Authenticates responder state over a single DTLS path. / 하나의 DTLS 경로에서 응답자의 상태를 인증한다.
 */
final class SctpStateCookie {
    /** Identifies this private cookie format. / 내부 쿠키 형식을 식별하는 값. */
    private static final int FORMAT = 0x53575031;
    /** Bytes of signed responder state. / 서명하는 응답자 상태의 바이트 수. */
    private static final int BODY_LENGTH = 44;
    /** Width of the full HMAC-SHA256 result. / 전체 HMAC-SHA256 결과 크기. */
    private static final int MAC_LENGTH = 32;
    /** Cookie lifetime measured on the issuing path's clock. / 발급 경로에서 사용하는 쿠키 유효 기간. */
    static final long LIFETIME_MILLIS = 60000L;
    /** The HMAC algorithm used on Java 6. / Java 6에서 사용하는 HMAC 알고리즘. */
    private static final String ALGORITHM = "HmacSHA256";
    /** Authenticated stream reconfiguration flag. / 인증된 스트림 재구성 플래그. */
    private static final int RECONFIG = 1;
    /** Authenticated partial reliability flag. / 인증된 부분 신뢰 플래그. */
    private static final int FORWARD_TSN = 2;

    /** Secret scoped to the selected path. / 선택 경로에 한정한 비밀 키. */
    private final SecretKeySpec secret;

    /** Creates a cookie issuer for one authenticated path. / 인증한 경로 하나의 쿠키 발급자를 만든다.
     * @param key random 32-byte key unique to the path / 경로마다 고유한 32바이트 무작위 키 */
    SctpStateCookie(byte[] key) {
        if (key == null || key.length != MAC_LENGTH) {
            throw new IllegalArgumentException("Expected a 32 byte SCTP cookie key");
        }
        this.secret = new SecretKeySpec(key, ALGORITHM);
    }

    /** Signs the parameters required to create an association after COOKIE ECHO. / COOKIE ECHO 뒤 연결을 만드는 데 필요한 값을 서명한다.
     * @param localPort responder's SCTP port / 응답자의 SCTP 포트
     * @param peerPort initiator's SCTP port / 시작자의 SCTP 포트
     * @param localTag responder's initiate tag / 응답자의 초기화 태그
     * @param localTsn responder's first TSN / 응답자의 첫 TSN
     * @param peerInit initiator's INIT / 시작자의 INIT
     * @param outbound negotiated responder send stream count / 협상된 응답자 송신 스트림 수
     * @param inbound negotiated responder receive stream count / 협상된 응답자 수신 스트림 수
     * @param now monotonic path clock in milliseconds / 밀리초 단위 단조 경로 시계
     * @return signed state cookie / 인증 값을 붙인 상태 쿠키 */
    byte[] issue(int localPort, int peerPort, long localTag, long localTsn, SctpInit peerInit, int outbound, int inbound, long now) {
        ByteBuffer wire = ByteBuffer.allocate(BODY_LENGTH + MAC_LENGTH);
        wire.putInt(FORMAT).putLong(now);
        wire.putShort((short) localPort).putShort((short) peerPort);
        wire.putInt((int) localTag).putInt((int) peerInit.tag).putInt((int) localTsn).putInt((int) peerInit.initialTsn);
        wire.putInt((int) peerInit.receiveCredit).putShort((short) outbound).putShort((short) inbound);
        wire.putInt((peerInit.supports(SctpReconfig.TYPE) ? RECONFIG : 0) | (peerInit.forwardTsnSupported ? FORWARD_TSN : 0));
        byte[] signed = wire.array();
        wire.put(authenticate(signed));
        return signed;
    }

    /** Checks integrity, ports and verification tag before returning the state. / 무결성과 포트·검증 태그를 확인하고 상태를 반환한다.
     * @param opaque echoed state cookie / 상대가 되돌려 보낸 상태 쿠키
     * @param packet incoming COOKIE ECHO packet / 수신한 COOKIE ECHO 패킷
     * @param now monotonic path clock in milliseconds / 밀리초 단위 단조 경로 시계
     * @return authenticated state, possibly expired, or null for an invalid cookie / 만료됐을 수 있는 인증 상태, 잘못된 쿠키이면 null */
    Binding verify(byte[] opaque, SctpPacket packet, long now) {
        if (opaque == null || opaque.length != BODY_LENGTH + MAC_LENGTH) {
            return null;
        }
        byte[] mac = authenticate(opaque);
        int mismatch = 0;
        // 서로 다른 바이트를 만나도 중단하지 않고 전체 MAC을 검사한다.
        for (int i = 0; i < mac.length; i++) {
            mismatch |= mac[i] ^ opaque[BODY_LENGTH + i];
        }
        if (mismatch != 0) {
            return null;
        }
        ByteBuffer fields = ByteBuffer.wrap(opaque);
        int format = fields.getInt();
        long issuedAt = fields.getLong();
        int localPort = fields.getShort() & 0xffff;
        int peerPort = fields.getShort() & 0xffff;
        long localTag = fields.getInt() & 0xffffffffL;
        long age = now - issuedAt;
        // 인증된 상태라도 다른 SCTP 헤더 또는 유효하지 않은 경로 시계에 연결하지 않는다.
        if (format != FORMAT || localPort != packet.getDestinationPort() || peerPort != packet.getSourcePort()
                || localTag != packet.getVerificationTag() || age < 0) {
            return null;
        }
        long peerTag = fields.getInt() & 0xffffffffL;
        long localTsn = fields.getInt() & 0xffffffffL;
        long peerTsn = fields.getInt() & 0xffffffffL;
        long peerCredit = fields.getInt() & 0xffffffffL;
        int outbound = fields.getShort() & 0xffff;
        int inbound = fields.getShort() & 0xffff;
        int extensions = fields.getInt();
        return new Binding(localTag, peerTag, localTsn, peerTsn, peerCredit, outbound, inbound,
                (extensions & RECONFIG) != 0, (extensions & FORWARD_TSN) != 0, age);
    }

    /** Calculates the authentication code over the format and fixed state. / 형식과 고정 상태의 인증 코드를 계산한다.
     * @param cookie signed state followed by the MAC slot / 서명할 상태와 뒤의 MAC 위치
     * @return complete MAC / 전체 MAC */
    private byte[] authenticate(byte[] cookie) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(secret);
            mac.update(cookie, 0, BODY_LENGTH);
            return mac.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot authenticate SCTP state cookie", e);
        }
    }

    /** Authenticated responder association state. / 인증한 응답자의 SCTP 연결 상태. */
    static final class Binding {
        /** Local verification tag. / 로컬 검증 태그. */
        final long localTag;
        /** Peer verification tag. / 상대 검증 태그. */
        final long peerTag;
        /** Local initial TSN. / 로컬 최초 TSN. */
        final long localTsn;
        /** Peer initial TSN. / 상대 최초 TSN. */
        final long peerTsn;
        /** Initial peer receive credit. / 상대의 초기 수신 윈도. */
        final long peerCredit;
        /** Negotiated outgoing stream count. / 협상한 송신 스트림 수. */
        final int outbound;
        /** Negotiated incoming stream count. / 협상한 수신 스트림 수. */
        final int inbound;
        /** Whether the peer advertised stream reconfiguration. / 상대가 스트림 재구성을 알렸는지 여부. */
        final boolean peerReconfig;
        /** Whether the peer negotiated partial reliability. / 상대가 부분 신뢰를 협상했는지 여부. */
        final boolean peerForwardTsn;
        /** Monotonic age in milliseconds. / 단조 시계의 경과 시간(밀리초). */
        private final long age;

        /** Stores validated cookie fields. / 검증한 쿠키 값을 저장한다.
         * @param localTag local verification tag / 로컬 검증 태그
         * @param peerTag peer verification tag / 상대 검증 태그
         * @param localTsn local initial TSN / 로컬 최초 TSN
         * @param peerTsn peer initial TSN / 상대 최초 TSN
         * @param peerCredit initial peer receive window / 상대의 초기 수신 윈도
         * @param outbound negotiated outbound streams / 협상한 송신 스트림 수
         * @param inbound negotiated inbound streams / 협상한 수신 스트림 수
         * @param peerReconfig peer support for RE-CONFIG / 상대의 RE-CONFIG 지원 여부
         * @param peerForwardTsn peer support for FORWARD TSN / 상대의 FORWARD TSN 지원 여부
         * @param age monotonic age in milliseconds / 단조 시계의 경과 시간(밀리초) */
        Binding(long localTag, long peerTag, long localTsn, long peerTsn, long peerCredit, int outbound, int inbound,
                boolean peerReconfig, boolean peerForwardTsn, long age) {
            this.localTag = localTag;
            this.peerTag = peerTag;
            this.localTsn = localTsn;
            this.peerTsn = peerTsn;
            this.peerCredit = peerCredit;
            this.outbound = outbound;
            this.inbound = inbound;
            this.peerReconfig = peerReconfig;
            this.peerForwardTsn = peerForwardTsn;
            this.age = age;
        }

        /** Returns the staleness to report in a Stale Cookie error. / 만료 쿠키 오류로 알릴 초과 시간을 반환한다.
         * @return microseconds past expiry, with zero for a current cookie / 만료 이후 마이크로초, 유효한 쿠키면 0 */
        long stalenessMicros() {
            // 32비트 오류 값 범위를 넘는 경과 시간은 최대값으로 제한한다.
            long staleMillis = Math.max(0, age - LIFETIME_MILLIS);
            if (staleMillis > 0xffffffffL / 1000) {
                return 0xffffffffL;
            }
            return staleMillis * 1000;
        }
    }
}
