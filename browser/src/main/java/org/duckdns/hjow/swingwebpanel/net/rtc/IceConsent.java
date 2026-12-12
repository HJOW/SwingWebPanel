package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;

/** Maintains consent for one nominated ICE candidate pair. / 지명한 ICE 후보 쌍 하나의 전송 동의를 유지한다. */
final class IceConsent {
    /** Lifetime of the most recent positive consent. / 가장 최근 전송 동의의 유효 기간. */
    private static final long EXPIRY = TimeUnit.SECONDS.toNanos(30);
    /** Outstanding request response window. / 전송 동의 요청별 응답 대기 기간. */
    private static final long RESPONSE_WINDOW = TimeUnit.SECONDS.toNanos(12);
    /** Lower bound on each randomized send interval. / 무작위 검사 간격의 하한. */
    private static final int MIN_DELAY_MS = 4000;
    /** Width of the randomized 4–6 second interval in milliseconds. / 4~6초 무작위 간격 범위의 밀리초 크기. */
    private static final int DELAY_RANGE_MS = 2000;

    /** Local consent username fragment. / 로컬 동의 사용자 이름 조각. */
    private final IceCredentials local;
    /** Negotiated remote short-term credentials. / 협상한 상대 단기 인증 정보. */
    private final IceCredentials remote;
    /** Unpredictable transaction and jitter source. / 예측 불가능한 트랜잭션과 간격 난수 공급원. */
    private final SecureRandom random;
    /** Single-send consent transactions awaiting replies. / 응답을 기다리는 한 번만 송신한 동의 트랜잭션. */
    private final List<Attempt> outstanding = new ArrayList<Attempt>();
    /** Most recent authenticated successful response or ICE nomination. / 마지막 인증 성공 응답 또는 ICE 지명 시각. */
    private long latestConsent;
    /** Earliest time to send the next consent transaction. / 다음 동의 트랜잭션 송신이 가능한 최초 시각. */
    private long nextRequest;
    /** Whether consent has irrevocably ended on this ICE generation. / 현재 ICE 세대에서 동의가 확정 종료됐는지 여부. */
    private boolean ended;

    /** Opens consent maintenance after the selected pair is validated. / 선택한 후보 쌍이 검증된 뒤 전송 동의 유지를 연다.
     * @param local local ICE credentials / 로컬 ICE 인증 정보
     * @param remote remote ICE credentials / 원격 ICE 인증 정보
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수 공급원
     * @param now initial consent time in monotonic nanoseconds / 단조 나노초로 표시한 최초 동의 시각 */
    IceConsent(IceCredentials local, IceCredentials remote, SecureRandom random, long now) {
        this.local = local;
        this.remote = remote;
        this.random = random;
        this.latestConsent = now;
        this.nextRequest = now + delay();
    }

    /** Tests and permanently expires consent at the hard deadline. / 유효 기간을 확인하고 기한에 동의를 종료한다.
     * @param now monotonic time in nanoseconds / 단조 시각(나노초)
     * @return whether the path still permits application data / 경로에서 응용 데이터 송신이 허용되는지 여부 */
    synchronized boolean permits(long now) {
        if (!ended && now - latestConsent >= EXPIRY) {
            end();
        }
        return !ended;
    }

    /** Starts one new consent transaction when the randomized interval expires. / 무작위 간격이 지나면 새 동의 트랜잭션 하나를 시작한다.
     * @param now monotonic time in nanoseconds / 단조 시각(나노초)
     * @return fresh request, or null when idle or expired / 새 요청, 대기 또는 만료면 null */
    synchronized byte[] poll(long now) {
        if (!permits(now) || now - nextRequest < 0) {
            return null;
        }
        discardOld(now);
        byte[] id = new byte[StunMessage.TRANSACTION_ID_SIZE];
        random.nextBytes(id);
        outstanding.add(new Attempt(id, now));
        nextRequest = now + delay();
        return IceBinding.consentRequest(id, local, remote);
    }

    /** Consumes a matching response from the selected source. / 선택한 출발지에서 온 대응 응답을 처리한다.
     * @param response parsed Binding message / 해석한 Binding 메시지
     * @param now monotonic time in nanoseconds / 단조 시각(나노초)
     * @return whether an authenticated response revoked consent / 인증 응답이 동의를 철회했는지 여부 */
    synchronized boolean receive(StunMessage response, long now) {
        if (!permits(now)) {
            return false;
        }
        discardOld(now);
        Iterator<Attempt> attempts = outstanding.iterator();
        // 이전 송신 트랜잭션도 유효 기간 내에서 응답과 대조하고 한 번만 소비한다.
        while (attempts.hasNext()) {
            Attempt attempt = attempts.next();
            int status = IceBinding.consentStatus(response, attempt.id, remote);
            if (status == 200) {
                latestConsent = now;
                attempts.remove();
                return false;
            }
            if (status == 403) {
                end();
                return true;
            }
        }
        return false;
    }

    /** Drops requests that exceeded their maximum waiting interval. / 응답 대기 시간을 넘긴 요청을 버린다.
     * @param now monotonic time in nanoseconds / 단조 시각(나노초) */
    private void discardOld(long now) {
        Iterator<Attempt> attempts = outstanding.iterator();
        // 요청은 재전송하지 않으며 늦은 응답의 식별자도 해제한다.
        while (attempts.hasNext()) {
            if (now - attempts.next().sentAt >= RESPONSE_WINDOW) {
                attempts.remove();
            }
        }
    }

    /** Selects an interval from 0.8 to 1.2 of the five-second period. / 5초 기본 주기의 0.8~1.2배 간격을 선택한다.
     * @return randomized delay in nanoseconds / 무작위 지연 시간(나노초) */
    private long delay() {
        return TimeUnit.MILLISECONDS.toNanos(MIN_DELAY_MS + random.nextInt(DELAY_RANGE_MS + 1));
    }

    /** Ends consent and discards every outstanding transaction. / 동의를 끝내고 모든 대기 트랜잭션을 버린다. */
    private void end() {
        ended = true;
        outstanding.clear();
    }

    /** A request issued exactly once on the selected path. / 선택 경로에서 한 번만 발급한 요청. */
    private static final class Attempt {
        /** Unpredictable identifier unique to this request. / 이 요청의 예측 불가능한 고유 식별자. */
        final byte[] id;
        /** Send time, on the consent clock. / 동의 시계의 전송 시각. */
        final long sentAt;

        /** Captures a request identifier and its time. / 요청 식별자와 시각을 확보한다.
         * @param id independent transaction ID / 독립 트랜잭션 ID
         * @param sentAt monotonic send time / 단조 전송 시각 */
        Attempt(byte[] id, long sentAt) {
            this.id = id;
            this.sentAt = sentAt;
        }
    }
}
