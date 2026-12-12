package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunAddress;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.Attribute;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;

/** Builds and validates ICE connectivity checks over authenticated STUN Binding transactions. / 인증된 STUN Binding 트랜잭션의 ICE 연결 검사를 구성하고 검증한다. */
final class IceBinding {
    /** STUN USERNAME type. / STUN USERNAME 유형. */
    private static final int USERNAME = 0x0006;
    /** ICE candidate PRIORITY type. / ICE 후보 PRIORITY 유형. */
    private static final int PRIORITY = 0x0024;
    /** ICE USE-CANDIDATE flag type. / ICE USE-CANDIDATE 플래그 유형. */
    private static final int USE_CANDIDATE = 0x0025;
    /** The controlled role and its tie breaker. / 피제어 역할과 타이 브레이커. */
    private static final int ICE_CONTROLLED = 0x8029;
    /** The controlling role and its tie breaker. / 제어 역할과 타이 브레이커. */
    private static final int ICE_CONTROLLING = 0x802a;

    /** Verified attributes of an incoming connectivity check. / 수신 연결 검사에서 검증한 속성. */
    static final class Request {
        /** Captured identifier of the Binding transaction. / Binding 트랜잭션의 확보된 식별자. */
        private final byte[] transactionId;
        /** Sender's ICE username fragment. / 송신 측 ICE 사용자 이름 조각. */
        private final String remoteFragment;
        /** Agent priority for peer-reflexive discovery. / 피어 반사 후보 발견의 에이전트 우선순위. */
        private final int priority;
        /** Whether the sender is the controlling agent. / 송신 측이 제어 에이전트인지 여부. */
        private final boolean controlling;
        /** Tie-breaker bits for a possible role conflict. / 역할 충돌에 사용할 타이 브레이커 비트. */
        private final long tieBreaker;
        /** Whether the controlling agent nominated this pair. / 제어 에이전트가 이 쌍을 지명했는지 여부. */
        private final boolean nominated;

        /** Saves the authenticated values for ICE processing. / ICE 처리를 위해 인증된 값을 보관한다.
         * @param transactionId received transaction ID / 수신 트랜잭션 ID
         * @param remoteFragment sender username fragment / 송신 측 사용자 이름 조각
         * @param priority peer-reflexive priority / 피어 반사 후보 우선순위
         * @param controlling whether the sender is controlling / 송신 측이 제어 역할인지 여부
         * @param tieBreaker role tiebreaker / 역할 타이 브레이커
         * @param nominated nomination flag / 지명 플래그 */
        private Request(byte[] transactionId, String remoteFragment, int priority, boolean controlling, long tieBreaker, boolean nominated) {
            this.transactionId = transactionId;
            this.remoteFragment = remoteFragment;
            this.priority = priority;
            this.controlling = controlling;
            this.tieBreaker = tieBreaker;
            this.nominated = nominated;
        }

        /** Returns the authenticated sender username fragment. / 인증된 송신 측 사용자 이름 조각을 반환한다.
         * @return remote ICE username fragment / 원격 ICE 사용자 이름 조각 */
        String getRemoteFragment() {
            return remoteFragment;
        }

        /** Returns the peer-reflexive priority. / 피어 반사 후보 우선순위를 반환한다.
         * @return priority from the request / 요청의 우선순위 */
        int getPriority() {
            return priority;
        }

        /** Returns the sender's declared ICE role. / 송신 측이 선언한 ICE 역할을 반환한다.
         * @return true if controlling / 제어 역할이면 true */
        boolean isControlling() {
            return controlling;
        }

        /** Returns the tie breaker, representing the unsigned bit pattern. / 부호 없는 비트 패턴을 표현한 타이 브레이커를 반환한다.
         * @return tie-breaker bits / 타이 브레이커 비트 */
        long getTieBreaker() {
            return tieBreaker;
        }

        /** Returns whether USE-CANDIDATE was authenticated. / USE-CANDIDATE가 인증됐는지 반환한다.
         * @return true if the sender nominated the pair / 송신 측이 쌍을 지명했으면 true */
        boolean isNominated() {
            return nominated;
        }
    }

    /** Utility class. / 유틸리티 클래스. */
    private IceBinding() {
    }

    /** Encodes a connectivity check authenticated with the receiver's credentials. / 수신 측 인증 정보로 인증한 연결 검사를 인코딩한다.
     * @param transactionId unpredictable Binding transaction ID / 예측 불가 Binding 트랜잭션 ID
     * @param local sender credentials / 송신 측의 인증 정보
     * @param remote receiver credentials / 수신 측의 인증 정보
     * @param priority local peer-reflexive candidate priority / 로컬 피어 반사 후보 우선순위
     * @param controlling whether the sender controls nomination / 송신 측이 지명을 제어하는지 여부
     * @param tieBreaker role tiebreaker bits / 역할 타이 브레이커 비트
     * @param nominate whether this transaction nominates the pair / 트랜잭션에서 쌍을 지명하는지 여부
     * @return authenticated Binding request bytes / 인증한 Binding 요청 바이트 */
    static byte[] request(byte[] transactionId, IceCredentials local, IceCredentials remote, int priority, boolean controlling,
            long tieBreaker, boolean nominate) {
        if (priority <= 0 || (nominate && !controlling)) {
            throw new IllegalArgumentException("Invalid ICE priority or nomination role");
        }
        StunMessage.Builder builder = new StunMessage.Builder(StunMessage.BINDING, MessageClass.REQUEST, transactionId);
        String username = remote.getUsernameFragment() + ":" + local.getUsernameFragment();
        builder.add(USERNAME, username.getBytes(IceCredentials.ASCII));
        builder.add(PRIORITY, ByteBuffer.allocate(4).putInt(priority).array());
        builder.add(controlling ? ICE_CONTROLLING : ICE_CONTROLLED, ByteBuffer.allocate(8).putLong(tieBreaker).array());
        if (nominate) { // USE-CANDIDATE는 제어 에이전트의 지명 검사에만 넣는다.
            builder.add(USE_CANDIDATE, new byte[0]);
        }
        return StunIntegrity.encode(builder, remote.key(), true);
    }

    /** Validates a Binding request before reading its ICE selection attributes. / ICE 선택 속성을 읽기 전에 Binding 요청을 검증한다.
     * @param message received STUN message / 수신 STUN 메시지
     * @param local receiver credentials / 수신 측 인증 정보
     * @param remote expected sender credentials, or null before signaling arrives / 기대한 송신 측 인증 정보. 시그널링 도착 전에는 null
     * @return verified request or null / 검증한 요청 또는 null */
    static Request readRequest(StunMessage message, IceCredentials local, IceCredentials remote) {
        if (message.getMessageClass() != MessageClass.REQUEST || !authenticate(message, local)) {
            return null;
        }
        byte[] user = attribute(message, USERNAME);
        byte[] priority = attribute(message, PRIORITY);
        byte[] controlled = attribute(message, ICE_CONTROLLED);
        byte[] controlling = attribute(message, ICE_CONTROLLING);
        byte[] nomination = attribute(message, USE_CANDIDATE);
        if (user == null || priority == null || priority.length != 4 || (controlled == null) == (controlling == null)) {
            return null;
        }
        boolean isControlling = controlling != null;
        byte[] role = isControlling ? controlling : controlled;
        int candidatePriority = ByteBuffer.wrap(priority).getInt();
        if (role.length != 8 || candidatePriority <= 0 || (nomination != null && (nomination.length != 0 || !isControlling))) {
            return null;
        }
        String username = new String(user, IceCredentials.ASCII);
        int separator = username.indexOf(':');
        if (separator < 0 || !local.getUsernameFragment().equals(username.substring(0, separator))) {
            return null;
        }
        String fragment = username.substring(separator + 1);
        if (remote != null && !remote.getUsernameFragment().equals(fragment)) {
            return null;
        }
        try {
            RtcSdpTransport.iceText(fragment, 4, "request username fragment");
        } catch (IllegalArgumentException e) {
            return null;
        }
        return new Request(message.getTransactionId(), fragment, candidatePriority, isControlling, ByteBuffer.wrap(role).getLong(),
                nomination != null);
    }

    /** Replies to an authenticated check using the sender address observed by the socket. / 소켓에서 관측한 송신 주소로 인증한 검사에 응답한다.
     * @param request verified request / 검증한 요청
     * @param local receiver credentials / 수신 측 인증 정보
     * @param source actual request source / 실제 요청 출발지
     * @return authenticated Binding success response / 인증한 Binding 성공 응답 */
    static byte[] success(Request request, IceCredentials local, InetSocketAddress source) {
        byte[] id = request.transactionId;
        StunMessage.Builder builder = new StunMessage.Builder(StunMessage.BINDING, MessageClass.SUCCESS_RESPONSE, id);
        builder.add(StunAddress.XOR_MAPPED_ADDRESS, StunAddress.encodeXor(source, id));
        return StunIntegrity.encode(builder, local.key(), true);
    }

    /** Validates a success for one outstanding check and returns its observed endpoint. / 대기 중인 검사 하나의 성공을 검증하고 관측한 끝점을 반환한다.
     * @param message received STUN message / 수신 STUN 메시지
     * @param transactionId ID of the outstanding request / 대기 요청 ID
     * @param remote expected peer credentials / 기대하는 피어 인증 정보
     * @return mapped endpoint, or null for a mismatched response / 매핑된 끝점. 맞지 않는 응답이면 null */
    static InetSocketAddress readSuccess(StunMessage message, byte[] transactionId, IceCredentials remote) {
        if (message.getMessageClass() != MessageClass.SUCCESS_RESPONSE || !Arrays.equals(transactionId, message.getTransactionId())
                || !authenticate(message, remote)) {
            return null;
        }
        byte[] mapped = attribute(message, StunAddress.XOR_MAPPED_ADDRESS);
        if (mapped == null) {
            return null;
        }
        try {
            return StunAddress.decodeXor(mapped, transactionId);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Applies ICE's required STUN method, fingerprint and short-term authentication. / ICE 필수 STUN 메서드·지문·단기 인증을 적용한다.
     * @param message received STUN message / 수신 STUN 메시지
     * @param credentials credentials selected by the transaction direction / 트랜잭션 방향으로 선택한 인증 정보
     * @return true only after the required checks / 필수 검사를 마친 경우만 true */
    private static boolean authenticate(StunMessage message, IceCredentials credentials) {
        return message.getMethod() == StunMessage.BINDING && StunIntegrity.verifyFingerprint(message)
                && StunIntegrity.verifyIntegrity(message, credentials.key());
    }

    /** Reads the first authenticated attribute as an independent byte array. / 인증한 첫 속성을 독립 바이트 배열로 읽는다.
     * @param message authenticated message / 인증한 메시지
     * @param type attribute type / 속성 유형
     * @return value or null / 값 또는 null */
    private static byte[] attribute(StunMessage message, int type) {
        Attribute value = StunIntegrity.authenticatedAttribute(message, type);
        return value == null ? null : value.getValue();
    }
}
