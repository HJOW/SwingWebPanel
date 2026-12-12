package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests authenticated ICE checks and transaction direction. / 인증된 ICE 검사와 트랜잭션 방향을 시험한다. */
public final class IceBindingTest {
    /** Test offerer credentials. / 시험 제안 측 인증 정보. */
    private static final IceCredentials OFFERER = new IceCredentials("offr01", "abcdefghijklmnopqrstuvwx");
    /** Independent answerer credentials. / 독립적인 응답 측 인증 정보. */
    private static final IceCredentials ANSWERER = new IceCredentials("answ02", "ZYXWVUTSRQPONMLKJIHGFEDC");
    /** Deterministic transaction ID for the tests. / 시험용으로 고정한 트랜잭션 ID. */
    private static final byte[] TRANSACTION = { 1, 2, 5, 7, 9, 1, 2, 3, 5, 8, 13, 21 };
    /** A peer-reflexive candidate priority for component one. / 첫 컴포넌트의 피어 반사 후보 우선순위. */
    private static final int PRIORITY = (110 << 24) | (32500 << 8) | 255;

    /** Creates the suite. / 시험 모음을 만든다. */
    public IceBindingTest() {
    }

    /** Verifies a nominated Binding check and its authenticated response. / 지명한 Binding 검사와 인증된 응답을 검증한다.
     * @throws Exception on an unexpected IP or authentication failure / 예상하지 않은 IP 또는 인증 오류 시 */
    public void testBindingRequestAndAuthenticatedReply() throws Exception {
        long tie = 0xf0123456789abcdel;
        byte[] wire = IceBinding.request(TRANSACTION, OFFERER, ANSWERER, PRIORITY, true, tie, true);
        StunMessage message = StunMessage.parse(wire, 0, wire.length);
        Check.equal("answ02:offr01", new String(message.getAttribute(0x0006).getValue(), IceCredentials.ASCII), "receiver fragment comes first");
        IceBinding.Request check = IceBinding.readRequest(message, ANSWERER, OFFERER);
        Check.equal("offr01", check.getRemoteFragment(), "sender is authenticated");
        Check.equal(PRIORITY, check.getPriority(), "observed priority");
        Check.isTrue(check.isControlling(), "controlling role attribute");
        Check.equal(Long.valueOf(tie), Long.valueOf(check.getTieBreaker()), "unsigned bits survive the wire");
        Check.isTrue(check.isNominated(), "authenticated nomination");
        InetSocketAddress observed = new InetSocketAddress(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), 48001);
        byte[] response = IceBinding.success(check, ANSWERER, observed);
        StunMessage answer = StunMessage.parse(response, 0, response.length);
        Check.equal(observed, IceBinding.readSuccess(answer, TRANSACTION, ANSWERER), "mapped endpoint on the matching transaction");
        Check.equal(null, IceBinding.readSuccess(answer, new byte[12], ANSWERER), "independent transaction ID rejected");
        Check.equal(null, IceBinding.readSuccess(answer, TRANSACTION, OFFERER), "wrong remote credential rejected");
    }

    /** Validates requests early and excludes unrelated or altered checks. / 시그널링이 먼저 오지 않은 경우에도 검사하고 무관하거나 바뀐 검사를 제외한다. */
    public void testEarlyRequestRequiresLocalKeyAndCorrectPeer() {
        byte[] wire = IceBinding.request(TRANSACTION, OFFERER, ANSWERER, PRIORITY, false, 0, false);
        StunMessage message = StunMessage.parse(wire, 0, wire.length);
        IceBinding.Request early = IceBinding.readRequest(message, ANSWERER, null);
        Check.equal("offr01", early.getRemoteFragment(), "local password is sufficient while remote signaling is pending");
        Check.isFalse(early.isControlling(), "controlled role");
        Check.isFalse(early.isNominated(), "no nomination from the controlled agent");
        Check.equal(null, IceBinding.readRequest(message, OFFERER, ANSWERER), "request addressed to another ICE generation");
        Check.equal(null, IceBinding.readRequest(message, ANSWERER, new IceCredentials("other", OFFERER.getPassword())), "unexpected sender rejected");
        wire[wire.length - 1] ^= 1;
        Check.equal(null, IceBinding.readRequest(StunMessage.parse(wire, 0, wire.length), ANSWERER, OFFERER), "required fingerprint rejected");
    }

    /** Verifies ICE credential generation and sender-side nomination rules. / ICE 인증 정보 생성과 송신 측 지명 규칙을 확인한다. */
    public void testFreshCredentialsAndNominationValidation() {
        SecureRandom random = new SecureRandom();
        IceCredentials first = IceCredentials.generate(random);
        IceCredentials second = IceCredentials.generate(random);
        Check.equal(8, first.getUsernameFragment().length(), "48 bits of generated username");
        Check.equal(24, first.getPassword().length(), "144 bits of generated password");
        Check.isFalse(first.getPassword().equals(second.getPassword()), "independent credentials for a restart");
        try {
            IceBinding.request(TRANSACTION, first, second, PRIORITY, false, 0, true);
            throw new AssertionError("a controlled agent nominated a pair");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "invalid nomination rejected");
        }
    }

    /** Verifies that a role conflict needs the transaction ID and peer authentication. / 역할 충돌에 트랜잭션 ID와 상대 인증이 필요한지 검증한다. */
    public void testRoleConflictUsesCurrentTransaction() {
        byte[] wire = IceBinding.request(TRANSACTION, OFFERER, ANSWERER, PRIORITY, true, Long.MIN_VALUE, false);
        IceBinding.Request request = IceBinding.readRequest(StunMessage.parse(wire, 0, wire.length), ANSWERER, OFFERER);
        byte[] error = IceBinding.roleConflict(request, ANSWERER);
        StunMessage response = StunMessage.parse(error, 0, error.length);
        Check.isTrue(IceBinding.isRoleConflict(response, TRANSACTION, ANSWERER), "authenticated 487 for the current transaction");
        Check.isFalse(IceBinding.isRoleConflict(response, new byte[12], ANSWERER), "wrong transaction is ignored");
        Check.isFalse(IceBinding.isRoleConflict(response, TRANSACTION, OFFERER), "wrong HMAC is ignored");
        error[error.length - 1] ^= 1;
        Check.isFalse(IceBinding.isRoleConflict(StunMessage.parse(error, 0, error.length), TRANSACTION, ANSWERER),
                "invalid fingerprint is ignored");
    }
}
