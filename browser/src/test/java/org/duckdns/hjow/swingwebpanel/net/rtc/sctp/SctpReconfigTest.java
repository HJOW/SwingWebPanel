package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReconfig.Parameter;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReconfig.Request;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReconfig.Response;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests SCTP outgoing stream reset framing. / SCTP 송신 스트림 재설정 프레이밍을 시험한다. */
public final class SctpReconfigTest {
    /** A one-stream reset with a response and two padding bytes between them. / 개별 스트림 재설정, 응답과 그 사이의 2바이트 패딩. */
    private static final byte[] COMBINED = { 0, 13, 0, 18, -1, -1, -1, -1, -128, 0, 0, 1, -1, -1, -1, -2,
            -1, -2, 0, 0, 0, 16, 0, 12, -128, 0, 0, 1, 0, 0, 0, 6 };

    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpReconfigTest() {
    }

    /** Round-trips a request and response with unsigned numbers and padding. / 부호 없는 순번과 패딩이 있는 요청·응답을 왕복한다. */
    public void testCombinedRequestAndResponse() {
        Chunk chunk = Chunk.of(SctpReconfig.TYPE, 0, COMBINED);
        byte[] wire = SctpPacket.encode(5000, 5001, 14, Collections.singletonList(chunk));
        List<Parameter> result = SctpReconfig.parse(SctpPacket.parse(wire, 0, wire.length).getChunks().get(0));
        Check.equal(2, result.size(), "request and response, not padding");
        Request request = (Request) result.get(0);
        Response response = (Response) result.get(1);
        Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(request.sequence), "largest unsigned sequence");
        Check.equal(Long.valueOf(0x80000001L), Long.valueOf(request.responseSequence), "response sequence");
        Check.equal(Long.valueOf(0xfffffffeL), Long.valueOf(request.lastTsn), "last assigned TSN");
        Check.isTrue(Arrays.equals(new int[] { 65534 }, request.getStreams()), "unsigned stream number");
        Check.equal(Long.valueOf(request.responseSequence), Long.valueOf(response.sequence), "response acknowledges same request");
        Check.equal(Long.valueOf(SctpReconfig.IN_PROGRESS), Long.valueOf(response.code), "stream reset deferred");
        Check.isTrue(Arrays.equals(COMBINED, SctpReconfig.encode(request, response).getValue()), "canonical bundled bytes");
    }

    /** Separates final SCTP padding and supports the all-streams form. / 마지막 SCTP 패딩을 분리하고 전체 스트림 형식을 처리한다. */
    public void testStandaloneRequestAndEmptyStreamList() {
        Request single = new Request(0, 0xffffffffL, 7, new int[] { 3 });
        Chunk chunk = SctpReconfig.encode(single, null);
        Check.equal(18, chunk.getValue().length, "final padding excluded from chunk");
        byte[] wire = SctpPacket.encode(5000, 5001, 19, Collections.singletonList(chunk));
        Check.equal(36, wire.length, "four-byte alignment on SCTP packet");
        Request read = (Request) SctpReconfig.parse(SctpPacket.parse(wire, 0, wire.length).getChunks().get(0)).get(0);
        Check.equal(3, read.getStreams()[0], "single stream reset");
        Request all = new Request(1, 18, 23, new int[0]);
        Request copied = (Request) SctpReconfig.parse(SctpReconfig.encode(all, null)).get(0);
        Check.equal(0, copied.getStreams().length, "empty stream list applies to every stream");
    }

    /** Rejects truncated and unrelated reconfiguration forms. / 잘리거나 다른 재구성 형식을 거부한다. */
    public void testInvalidParameterLengthsAndCombinations() {
        bad(new byte[0]);
        bad(Arrays.copyOf(COMBINED, 19));
        bad(Arrays.copyOf(COMBINED, COMBINED.length - 1));
        byte[] oddLength = COMBINED.clone();
        oddLength[3] = 17;
        bad(oddLength);
        byte[] duplicate = Arrays.copyOf(COMBINED, 40);
        System.arraycopy(COMBINED, 0, duplicate, 20, 20);
        bad(duplicate);
        byte[] unsupported = COMBINED.clone();
        unsupported[1] = 14;
        bad(unsupported);
    }

    /** Requires a malformed RE-CONFIG value to be rejected. / 잘못된 RE-CONFIG 값이 거부되는지 확인한다.
     * @param value invalid chunk value / 잘못된 청크 값 */
    private static void bad(byte[] value) {
        try {
            SctpReconfig.parse(Chunk.of(SctpReconfig.TYPE, 0, value));
            throw new AssertionError("invalid SCTP RE-CONFIG was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("SCTP"), "reconfiguration diagnostic");
        }
    }
}
