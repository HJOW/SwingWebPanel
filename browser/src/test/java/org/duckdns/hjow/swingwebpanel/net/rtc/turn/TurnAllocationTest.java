package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunAddress;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests server-controlled TURN lifetime and teardown on a deterministic clock. / 결정적 시계에서 서버가 제어하는 TURN 수명과 해제를 검증한다. */
public final class TurnAllocationTest {
    /** Server controlling the test allocation. / 시험 할당을 제어하는 서버. */
    private static final InetSocketAddress SERVER = new InetSocketAddress("127.0.0.1", 3478);
    /** Address the server makes available to the remote peer. / 서버가 원격 피어에 제공하는 주소. */
    private static final InetSocketAddress RELAY = new InetSocketAddress("192.0.2.10", 45001);
    /** Address observed by the server on the client side. / 서버가 클라이언트 쪽에서 관측한 주소. */
    private static final InetSocketAddress MAPPED = new InetSocketAddress("192.0.2.11", 45002);

    /** Verifies a short grant, a proactive renewal and a signed Refresh with lifetime zero. / 짧은 할당, 사전 갱신과 수명 0으로 서명한 Refresh를 검증한다.
     * @throws Exception if the fixture exchange fails / 시험 교환에 실패할 때 */
    public void testRenewalAndAuthenticatedDelete() throws Exception {
        TurnAllocation allocation = open();
        byte[] key = key();
        StunMessage request = authenticate(allocation);
        reply(allocation, granted(request, RELAY, 4), key, 2);
        Check.equal(RELAY, allocation.relayed(ms(2)), "signed relay address becomes available");
        Check.equal(MAPPED, allocation.mapped(ms(2)), "signed observed client address is available");
        Check.equal(SERVER, allocation.server(), "chosen UDP destination");
        Check.equal(null, allocation.poll(ms(3001)), "does not refresh before the granted refresh interval");
        StunMessage refresh = parse(allocation.poll(ms(3002)));
        Check.equal(TurnWire.REFRESH, refresh.getMethod(), "refresh before actual expiry");
        Check.isTrue(StunIntegrity.verifyIntegrity(refresh, key), "renewal uses same authenticated server state");
        Check.equal(Long.valueOf(600), Long.valueOf(TurnWire.lifetime(refresh.getAttribute(0x000d))), "requested lifetime can exceed the short grant");
        StunMessage.Builder response = new StunMessage.Builder(4, MessageClass.SUCCESS_RESPONSE, refresh.getTransactionId())
                .add(0x000d, new byte[] { 0, 0, 0, 8 });
        reply(allocation, response, key, 3010);
        Check.equal(RELAY, allocation.relayed(ms(5000)), "server grant extends previous expiry");
        StunMessage delete = parse(allocation.close(ms(5000)));
        Check.equal(TurnWire.REFRESH, delete.getMethod(), "deallocation is a Refresh");
        Check.equal(Long.valueOf(0), Long.valueOf(TurnWire.lifetime(delete.getAttribute(0x000d))), "zero lifetime deletes the relay");
        Check.isTrue(StunIntegrity.verifyIntegrity(delete, key), "deallocation is authenticated");
        Check.equal(null, allocation.relayed(ms(5000)), "local route is closed before the response");
        Check.equal(null, allocation.close(ms(5000)), "idempotent local close");
    }

    /** Expires a relay with no refresh response and rejects the late response. / 갱신 응답이 없는 릴레이를 만료시키고 늦은 응답을 거부한다.
     * @throws Exception if the fixture exchange fails / 시험 교환에 실패할 때 */
    public void testSilentRefreshExpiresAndCannotRevive() throws Exception {
        TurnAllocation allocation = open();
        byte[] key = key();
        reply(allocation, granted(authenticate(allocation), RELAY, 4), key, 2);
        StunMessage renewal = parse(allocation.poll(ms(3002)));
        Check.equal(RELAY, allocation.relayed(ms(4001)), "usable until the grant expires");
        Check.equal(null, allocation.relayed(ms(4002)), "hard expiry even with an outstanding refresh");
        StunMessage.Builder response = new StunMessage.Builder(4, MessageClass.SUCCESS_RESPONSE, renewal.getTransactionId())
                .add(0x000d, new byte[] { 0, 0, 0, 8 });
        reply(allocation, response, key, 4030);
        Check.equal(null, allocation.poll(ms(4030)), "late response does not restore the allocation");
        Check.equal(null, allocation.close(ms(4030)), "expired relay requires no server delete");
    }

    /** Requires covered address fields and releases a server grant with an incompatible family. / 인증 범위 안 주소를 요구하고 주소군이 호환되지 않는 서버 할당을 해제한다.
     * @throws Exception if the fixture exchange fails / 시험 교환에 실패할 때 */
    public void testUnusableAuthenticatedGrantIsDeleted() throws Exception {
        TurnAllocation allocation = open();
        StunMessage request = authenticate(allocation);
        byte[] key = key();
        byte[] id = request.getTransactionId();
        byte[] signed = StunIntegrity.encode(new StunMessage.Builder(3, MessageClass.SUCCESS_RESPONSE, id)
                .add(0x0020, StunAddress.encodeXor(MAPPED, id)).add(0x000d, new byte[] { 0, 0, 0, 4 }), key, false);
        byte[] forgedTail = Arrays.copyOf(signed, signed.length + 12);
        ByteBuffer fields = ByteBuffer.wrap(forgedTail);
        fields.putShort(2, (short) (forgedTail.length - 20));
        fields.position(signed.length);
        fields.putShort((short) 0x0016).putShort((short) 8).put(StunAddress.encodeXor(RELAY, id));
        assertUnusable(allocation, parse(forgedTail));
        Check.isTrue(allocation.close(ms(3)) != null, "malformed signed allocation is released");
        TurnAllocation wrongFamily = open();
        byte[] wire = StunIntegrity.encode(granted(authenticate(wrongFamily), new InetSocketAddress("2001:db8::1", 45000), 4), key, true);
        assertUnusable(wrongFamily, parse(wire));
        Check.isTrue(wrongFamily.close(ms(3)) != null, "address family mismatch is released on server");
    }

    /** Gates both relay directions on an authenticated grant for the specific peer IP. / 주어진 피어 IP의 인증 권한으로 두 릴레이 방향을 제어한다.
     * @throws Exception if the fixture exchange fails / 시험 교환에 실패할 때 */
    public void testPeerPermissionGateAndRenewal() throws Exception {
        TurnAllocation allocation = open();
        byte[] key = key();
        reply(allocation, granted(authenticate(allocation), RELAY, 600), key, 2);
        InetSocketAddress peer = new InetSocketAddress("192.0.2.20", 46001);
        InetSocketAddress otherPort = new InetSocketAddress(peer.getAddress(), 46002);
        InetSocketAddress otherPeer = new InetSocketAddress("192.0.2.21", 46001);
        byte[] payload = { 7, 0, 3 };
        StunMessage incoming = incoming(otherPort, payload);
        Check.equal(null, allocation.send(peer, payload, ms(3)), "no outbound indication before a grant");
        Check.equal(null, allocation.receive(SERVER, incoming, ms(3)), "no incoming payload before a grant");
        StunMessage permission = parse(allocation.poll(ms(3)));
        Check.equal(8, permission.getMethod(), "CreatePermission transaction");
        Check.isTrue(StunIntegrity.verifyIntegrity(permission, key), "permission request is authenticated");
        Check.equal(new InetSocketAddress(peer.getAddress(), 0),
                StunAddress.decodeXor(permission.getAttribute(0x0012).getValue(), permission.getTransactionId()), "permission uses an IP rather than a port");
        StunMessage.Builder permissionReply = new StunMessage.Builder(8, MessageClass.SUCCESS_RESPONSE, permission.getTransactionId());
        allocation.receive(SERVER, parse(permissionReply.encode()), ms(4));
        Check.equal(null, allocation.send(peer, payload, ms(4)), "unsigned CreatePermission success is ignored");
        reply(allocation, permissionReply, key, 5);
        StunMessage outbound = parse(allocation.send(otherPort, payload, ms(5)));
        Check.equal(6, outbound.getMethod(), "permitted destination has a Send indication");
        Check.equal(otherPort, StunAddress.decodeXor(outbound.getAttribute(0x0012).getValue(), outbound.getTransactionId()), "data indication retains intended port");
        Check.equal(null, allocation.receive(new InetSocketAddress(SERVER.getAddress(), 3479), incoming, ms(5)), "indication must originate from the TURN server");
        Check.equal(null, allocation.receive(SERVER, incoming(otherPeer, payload), ms(5)), "unrequested peer cannot use the relay");
        TurnWire.PeerDatagram received = allocation.receive(SERVER, incoming, ms(6));
        Check.equal(otherPort, received.source, "permitted sender may use a different UDP port");
        Check.isTrue(Arrays.equals(payload, received.data), "received bytes exclude TURN framing");
        Check.equal(null, allocation.poll(ms(225004)), "no permission request before the renewal interval");
        StunMessage renewal = parse(allocation.poll(ms(225005)));
        Check.equal(8, renewal.getMethod(), "permission is proactively renewed");
        for (long time : new long[] { 225505, 226505, 228505, 229505 }) { // 서버가 응답하지 않고 요청 기한이 지날 때까지 진행한다.
            allocation.poll(ms(time));
        }
        Check.equal(RELAY, allocation.relayed(ms(300005)), "permission expiry does not terminate the allocation");
        Check.equal(null, allocation.receive(SERVER, incoming, ms(300005)), "expired peer permission blocks received data");
        Check.equal(null, allocation.send(peer, payload, ms(300005)), "expired peer permission blocks outgoing data");
        Check.isTrue(allocation.close(ms(300006)) != null, "closing still releases the active allocation");
        Check.equal(null, allocation.receive(SERVER, incoming, ms(300007)), "close removes permission and receive state");
    }

    /** Builds a server data indication independently of the usable permission. / 활성 권한에 관계없이 서버 데이터 통지를 만든다.
     * @param source peer endpoint for the test / 시험 피어 끝점
     * @param payload peer payload / 피어 페이로드
     * @return complete indication / 완전한 통지 */
    private static StunMessage incoming(InetSocketAddress source, byte[] payload) {
        byte[] id = new byte[StunMessage.TRANSACTION_ID_SIZE];
        return parse(new StunMessage.Builder(7, MessageClass.INDICATION, id)
                .add(0x0012, StunAddress.encodeXor(source, id)).add(0x0013, payload).encode());
    }

    /** Asserts that an unusable server result fails without exposing a relay address. / 사용할 수 없는 서버 결과가 릴레이 주소를 게시하지 않고 실패하는지 확인한다.
     * @param allocation active allocation request / 진행 중인 할당 요청
     * @param response authenticated but unusable response / 인증됐으나 사용할 수 없는 응답 */
    private static void assertUnusable(TurnAllocation allocation, StunMessage response) {
        try {
            allocation.receive(SERVER, response, ms(2));
            throw new AssertionError("Unusable TURN allocation accepted");
        } catch (IOException expected) {
            Check.equal(null, allocation.relayed(ms(2)), "unusable result publishes no address");
        }
    }

    /** Creates one allocation fixture at time zero. / 시각 0에 할당 시험 객체 하나를 만든다.
     * @return allocation before any handshake / 핸드셰이크 전 할당 */
    private static TurnAllocation open() {
        return new TurnAllocation(SERVER, "user", "pass", false, new SecureRandom(), 0);
    }

    /** Completes the fixture's challenge and returns the outbound signed Allocate. / 시험 도전을 완료하고 송신할 서명 Allocate를 반환한다.
     * @param allocation pending allocation / 대기 중인 할당
     * @return signed Allocate request / 서명한 Allocate 요청
     * @throws IOException if the challenge fails / 도전 실패 시 */
    private static StunMessage authenticate(TurnAllocation allocation) throws IOException {
        byte[] id = parse(allocation.poll(0)).getTransactionId();
        StunMessage.Builder challenge = new StunMessage.Builder(3, MessageClass.ERROR_RESPONSE, id)
                .add(0x0009, new byte[] { 0, 0, 4, 1 }).add(0x0014, "realm".getBytes(TurnProfile.UTF8))
                .add(0x0015, "nonce".getBytes(TurnProfile.UTF8));
        allocation.receive(SERVER, parse(challenge.encode()), ms(1));
        return parse(allocation.poll(ms(1)));
    }

    /** Builds a server grant before signing it. / 서명하기 전 서버 할당 응답을 만든다.
     * @param request authenticated client request / 인증한 클라이언트 요청
     * @param relay offered relay endpoint / 제시한 릴레이 끝점
     * @param seconds granted lifetime / 허용한 수명
     * @return successful response builder / 성공 응답 작성기 */
    private static StunMessage.Builder granted(StunMessage request, InetSocketAddress relay, int seconds) {
        byte[] id = request.getTransactionId();
        return new StunMessage.Builder(3, MessageClass.SUCCESS_RESPONSE, id)
                .add(0x0016, StunAddress.encodeXor(relay, id)).add(0x0020, StunAddress.encodeXor(MAPPED, id))
                .add(0x000d, ByteBuffer.allocate(4).putInt(seconds).array());
    }

    /** Delivers an authenticated response at the fixture time. / 시험 시각에 인증 응답을 전달한다.
     * @param allocation active allocation / 활성 할당
     * @param response unsigned response fields / 서명 전 응답 필드
     * @param key fixture HMAC key / 시험 HMAC 키
     * @param time monotonic milliseconds / 단조 시각(밀리초)
     * @throws IOException if the response fails / 응답 실패 시 */
    private static void reply(TurnAllocation allocation, StunMessage.Builder response, byte[] key, long time) throws IOException {
        allocation.receive(SERVER, parse(StunIntegrity.encode(response, key, true)), ms(time));
    }

    /** Calculates the fixture's legacy TURN key. / 시험의 기존 TURN 키를 계산한다.
     * @return expected MD5 digest bytes / 예상 MD5 다이제스트 바이트
     * @throws Exception if MD5 cannot be initialized / MD5를 초기화할 수 없으면 */
    private static byte[] key() throws Exception {
        return MessageDigest.getInstance("MD5").digest("user:realm:pass".getBytes(TurnProfile.UTF8));
    }

    /** Parses a single complete message. / 완전한 메시지 하나를 해석한다.
     * @param wire STUN datagram / STUN 데이터그램
     * @return parsed datagram / 해석한 데이터그램 */
    private static StunMessage parse(byte[] wire) {
        return StunMessage.parse(wire, 0, wire.length);
    }

    /** Converts fixture milliseconds to monotonic nanoseconds. / 시험 밀리초를 단조 나노초로 변환한다.
     * @param value fixture time in milliseconds / 시험 시각(밀리초)
     * @return fixture time in nanoseconds / 시험 시각(나노초) */
    private static long ms(long value) {
        return TimeUnit.MILLISECONDS.toNanos(value);
    }
}
