package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests ICE consent deadlines, short-term credentials and transaction identity. / ICE 전송 동의의 기한·단기 인증 정보 및 트랜잭션을 시험한다. */
public final class IceConsentTest {
    /** Local test credentials. / 로컬 시험 인증 정보. */
    private static final IceCredentials LOCAL = new IceCredentials("left", "abcdefghijklmnopqrstuv");
    /** Remote test credentials. / 원격 시험 인증 정보. */
    private static final IceCredentials PEER = new IceCredentials("peer", "ABCDEFGHIJKLMNOPQRSTUVWXYZ");

    /** Creates the suite. / 시험 모음을 만든다. */
    public IceConsentTest() {
    }

    /** Uses fresh transactions and accepts an out-of-order response from the nominated peer. / 새 트랜잭션을 사용하고 지명 상대의 역순 응답을 수락한다.
     * @throws Exception if the loopback address cannot be created / 루프백 주소를 만들 수 없을 때 */
    public void testConsentRefreshAndExpiry() throws Exception {
        IceConsent consent = new IceConsent(LOCAL, PEER, new SecureRandom(), 0);
        Check.isTrue(consent.poll(ms(3999)) == null, "cannot send before four seconds");
        StunMessage first = parse(consent.poll(ms(6000)));
        Check.equal(MessageClass.REQUEST, first.getMessageClass(), "first one-shot consent transaction");
        Check.equal(null, first.getAttribute(0x0024), "consent does not add candidate priority");
        Check.equal(null, first.getAttribute(0x0025), "consent does not nominate");
        Check.isTrue(consent.poll(ms(9999)) == null, "period restarts from the previous send");
        StunMessage second = parse(consent.poll(ms(12000)));
        Check.isTrue(!Arrays.equals(first.getTransactionId(), second.getTransactionId()), "every request has a fresh ID");
        InetSocketAddress source = new InetSocketAddress(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), 5000);
        StunMessage success = parse(IceBinding.answerConsent(first, PEER, LOCAL, source));
        consent.receive(success, ms(12001));
        Check.isTrue(consent.permits(ms(41999)), "earlier outstanding transaction refreshed consent");
        consent.receive(success, ms(42000));
        Check.isFalse(consent.permits(ms(42001)), "replayed response cannot extend the original consent");
        Check.isTrue(consent.poll(ms(50000)) == null, "never resumes an expired path");
    }

    /** A mismatching or unauthenticated 403 never changes consent. / 일치하지 않거나 인증되지 않은 403은 동의를 변경하지 않는다. */
    public void testAuthenticatedRevocation() {
        IceConsent consent = new IceConsent(LOCAL, PEER, new SecureRandom(), 0);
        byte[] id = parse(consent.poll(ms(6000))).getTransactionId();
        byte[] different = id.clone();
        different[0] ^= 1;
        Check.isFalse(consent.receive(forbidden(different, PEER), ms(6001)), "wrong transaction does not revoke");
        Check.isFalse(consent.receive(forbidden(id, LOCAL), ms(6002)), "unverified response does not revoke");
        Check.isTrue(consent.permits(ms(6003)), "initial consent still valid");
        Check.isTrue(consent.receive(forbidden(id, PEER), ms(6004)), "authenticated 403 explicitly revokes consent");
        Check.isFalse(consent.permits(ms(6004)), "revocation takes effect immediately");
        Check.isTrue(consent.poll(ms(12000)) == null, "revoked session cannot start a new transaction");
    }

    /** A late or mismatched request cannot extend initial consent. / 늦거나 사용자가 일치하지 않는 요청은 초기 동의를 갱신하지 못한다.
     * @throws Exception if the loopback address cannot be created / 루프백 주소를 만들 수 없을 때 */
    public void testConsentRequestAuthenticationAndLateResponse() throws Exception {
        IceConsent consent = new IceConsent(LOCAL, PEER, new SecureRandom(), 0);
        StunMessage request = parse(consent.poll(ms(6000)));
        InetSocketAddress source = new InetSocketAddress(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), 5000);
        Check.equal(null, IceBinding.answerConsent(request, PEER, PEER, source), "sender fragment must match");
        Check.equal(null, IceBinding.answerConsent(request, LOCAL, LOCAL, source), "the nominated peer owns the credential");
        StunMessage success = parse(IceBinding.answerConsent(request, PEER, LOCAL, source));
        consent.receive(success, ms(30000));
        Check.isFalse(consent.permits(ms(30000)), "positive responses arriving after expiry cannot re-establish the grant");
    }

    /** Creates an authenticated Binding Forbidden response. / 인증한 Binding Forbidden 응답을 만든다.
     * @param id response transaction ID / 응답 트랜잭션 ID
     * @param key signing credentials / 서명 인증 정보
     * @return decoded error response / 해석한 오류 응답 */
    private static StunMessage forbidden(byte[] id, IceCredentials key) {
        StunMessage.Builder builder = new StunMessage.Builder(StunMessage.BINDING, MessageClass.ERROR_RESPONSE, id);
        builder.add(0x0009, new byte[] { 0, 0, 4, 3 });
        return parse(StunIntegrity.encode(builder, key.key(), true));
    }

    /** Parses a single STUN packet. / STUN 패킷 하나를 해석한다.
     * @param wire STUN bytes / STUN 바이트
     * @return parsed message / 해석한 메시지 */
    private static StunMessage parse(byte[] wire) {
        return StunMessage.parse(wire, 0, wire.length);
    }

    /** Converts a test time to the monotonic nanosecond scale. / 시험 시각을 단조 나노초로 변환한다.
     * @param time time in milliseconds / 밀리초 시각
     * @return time in nanoseconds / 나노초 시각 */
    private static long ms(long time) {
        return TimeUnit.MILLISECONDS.toNanos(time);
    }
}
