package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests numeric host filtering, ordering and private ICE names. / 숫자 호스트 필터, 정렬과 비공개 ICE 이름을 시험한다. */
public final class IceHostChecklistTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public IceHostChecklistTest() {
    }

    /** Sorts eligible numeric hosts and keeps only the strongest duplicate endpoint. / 적합한 숫자 호스트를 정렬하고 중복 끝점의 가장 높은 후보만 유지한다.
     * @throws Exception if the test address is invalid / 시험 주소가 잘못됐을 때 */
    public void testPriorityDeduplicationAndPrivacyNames() throws Exception {
        IceCandidate local = IceCandidate.host(new InetSocketAddress(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), 5000));
        IceCandidate preferred = IceCandidate.parse("pref 1 udp 250 127.0.0.1 5002 typ host");
        IceCandidate second = IceCandidate.parse("next 1 udp 150 127.0.0.1 5001 typ host");
        IceCandidate reflexive = IceCandidate.parse("pass 1 udp 90 127.0.0.1 5006 typ srflx raddr 127.0.0.1 rport 5007");
        IceCandidate relay = IceCandidate.parse("relay 1 udp 80 127.0.0.1 5004 typ relay");
        IceHostChecklist checklist = new IceHostChecklist(local, Arrays.asList(
                IceCandidate.parse("low 1 udp 100 127.0.0.1 5002 typ host"),
                IceCandidate.parse("other 1 udp 300 ::1 5000 typ host"),
                IceCandidate.parse("rtcp 2 udp 310 127.0.0.1 5003 typ host"),
                IceCandidate.parse("hidden 1 udp 312 Example.LOCAL. 5003 typ host"),
                IceCandidate.parse("multicast 1 udp 350 224.0.0.1 5005 typ host"),
                relay, second, reflexive, preferred), true);
        Check.equal(Arrays.asList(preferred, second, reflexive, relay), checklist.getCandidates(), "IPv4 host, server-reflexive and relay pairs in order");
        Check.isTrue(checklist.hasPrivateHost(), "private name needs authenticated peer-reflexive learning");
        Check.equal(Long.valueOf(200L * 4294967296L + 2001), Long.valueOf(IceHostChecklist.pairPriority(1000, 200, true)),
                "controlling priority formula");
        Check.equal(Long.valueOf(200L * 4294967296L + 2000), Long.valueOf(IceHostChecklist.pairPriority(1000, 200, false)),
                "controlled priority formula");
    }

    /** Caps the checklist after ordering, retaining the strongest 100 candidates. / 정렬 뒤 체크리스트의 상위 후보 100개만 유지한다.
     * @throws Exception if the test IPv6 address is invalid / 시험 IPv6 주소가 잘못됐을 때 */
    public void testChecklistLimitAfterSorting() throws Exception {
        List<IceCandidate> remote = new ArrayList<IceCandidate>();
        byte[] ip = new byte[16];
        ip[15] = 1;
        IceCandidate local = IceCandidate.host(new InetSocketAddress(InetAddress.getByAddress(ip), 5000));
        // 작은 우선순위부터 110개를 제공해 제한이 정렬보다 먼저 적용되지 않도록 확인한다.
        for (int i = 0; i < 110; i++) {
            remote.add(IceCandidate.parse("test 1 udp " + (i + 1) + " ::1 " + (6000 + i) + " typ host"));
        }
        List<IceCandidate> candidates = new IceHostChecklist(local, remote, false).getCandidates();
        Check.equal(100, candidates.size(), "pair limit");
        Check.equal(6109, candidates.get(0).getPort(), "highest-priority endpoint kept");
        Check.equal(6010, candidates.get(99).getPort(), "lowest retained endpoint");
    }
}
