package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReconfig.Request;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReconfig.Response;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpStreamResets.Result;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests SCTP stream reset sequence tracking and retry. / SCTP 스트림 재설정 순번 추적과 재시도를 시험한다. */
public final class SctpStreamResetsTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpStreamResetsTest() {
    }

    /** Acknowledges only after all earlier DATA arrives, including a TSN wrap. / TSN 랩을 포함해 앞선 DATA가 모두 수신되면 확인한다. */
    public void testDeferredResetAndDuplicateAfterWrap() {
        SctpStreamResets a = new SctpStreamResets(0xffffffffL, 7, 30);
        SctpStreamResets b = new SctpStreamResets(7, 0xffffffffL, 30);
        List<Result> atA = new ArrayList<Result>();
        List<Result> atB = new ArrayList<Result>();
        a.request(3);
        a.request(3);
        Chunk request = a.poll(0, 6, 1, atA);
        Request requestValue = (Request) SctpReconfig.parse(request).get(0);
        Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(requestValue.sequence), "first reset uses initial TSN as sequence");
        Check.equal(Long.valueOf(0), Long.valueOf(requestValue.lastTsn), "last assigned TSN");
        Chunk early = b.receive(request, 0xfffffffeL, 2, atB);
        Check.equal(Long.valueOf(SctpReconfig.IN_PROGRESS), Long.valueOf(response(early).code), "missing DATA defers the reset");
        Check.equal(0, atB.size(), "no delivery before deferred reset completes");
        a.receive(early, 6, 3, atA);
        Check.isTrue(a.poll(0, 6, 1002, atA) == null, "in-progress response restarted the timer");
        Check.isTrue(b.poll(6, 0xffffffffL, 1002, atB) == null, "TSN zero still missing");
        Chunk success = b.poll(6, 0, 1003, atB);
        Check.equal(Long.valueOf(SctpReconfig.PERFORMED), Long.valueOf(response(success).code), "peer advanced through TSN zero");
        Check.equal(1, atB.size(), "one incoming reset notification");
        Check.isTrue(atB.get(0).incoming && atB.get(0).success, "incoming reset is successful");
        a.receive(success, 6, 1004, atA);
        Check.equal(1, atA.size(), "one outgoing reset notification");
        Check.isTrue(!atA.get(0).incoming && atA.get(0).success, "outgoing reset is successful");
        Check.isTrue(Arrays.equals(success.getValue(), b.receive(request, 0, 1005, atB).getValue()), "duplicate gets cached response");
        Check.equal(1, atB.size(), "no duplicate incoming notification");
        Check.isTrue(a.poll(0, 6, 1005, atA) == null, "repeated local close did not queue a second request");
        a.request(4);
        Request next = (Request) SctpReconfig.parse(a.poll(0, 6, 1006, atA)).get(0);
        Check.equal(Long.valueOf(0), Long.valueOf(next.sequence), "reset request sequence wraps");
    }

    /** Retries the same reset and rejects out-of-window requests for unnegotiated streams. / 같은 재설정을 재시도하고 순서 밖이거나 미협상 스트림인 요청을 거부한다. */
    public void testRetryAndInvalidRequests() {
        List<Result> events = new ArrayList<Result>();
        SctpStreamResets reset = new SctpStreamResets(3, 6, 2);
        reset.request(1);
        Chunk request = reset.poll(2, 5, 0, events);
        Check.isTrue(reset.poll(2, 5, 999, events) == null, "first reset RTO is 1000");
        Check.isTrue(Arrays.equals(request.getValue(), reset.poll(3, 5, 1000, events).getValue()), "retry does not change assigned TSN");
        Check.isTrue(reset.poll(3, 5, 2999, events) == null, "reset RTO doubles");
        Chunk wrong = SctpReconfig.encode(new Request(7, 2, 5, new int[] { 1 }), null);
        Check.equal(Long.valueOf(SctpReconfig.BAD_SEQUENCE), Long.valueOf(response(reset.receive(wrong, 5, 3000, events)).code), "wrong sequence");
        Chunk denied = SctpReconfig.encode(new Request(6, 2, 5, new int[] { 2 }), null);
        Check.equal(Long.valueOf(SctpReconfig.DENIED), Long.valueOf(response(reset.receive(denied, 5, 3001, events)).code), "unknown stream");
        Check.equal(0, events.size(), "invalid inputs do not reset anything");
        reset.receive(SctpReconfig.encode(null, new Response(3, SctpReconfig.DENIED)), 5, 3002, events);
        Check.equal(1, events.size(), "explicit outgoing denial is reported");
        Check.isFalse(events.get(0).success, "local reset rejected by remote");
    }

    /** Reads a single reset response. / 재설정 응답 하나를 읽는다.
     * @param chunk single response chunk / 응답 청크
     * @return parsed response / 해석한 응답 */
    private static Response response(Chunk chunk) {
        return (Response) SctpReconfig.parse(chunk).get(0);
    }
}
