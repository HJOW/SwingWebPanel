package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Orders one local host candidate's remote UDP candidates. / 로컬 호스트 후보 하나에 대응하는 원격 UDP 후보를 정렬한다. */
final class IceHostChecklist {
    /** Default ICE checklist pair limit on one component. / 컴포넌트 하나에서 기본 ICE 체크리스트 후보 쌍 한도. */
    private static final int MAX_PAIRS = 100;
    /** Eligible numeric remote candidates in host-pair priority order. / 호스트 쌍 우선순위로 정렬한 숫자 원격 후보. */
    private final List<IceCandidate> ordered;
    /** Whether the signaled list permits authenticated host-name discovery. / 시그널링 목록에 인증한 호스트 이름의 학습을 허용하는 후보가 있는지 여부. */
    private final boolean privateHost;

    /** Builds the host checklist without resolving names or changing network state. / 이름을 조회하거나 네트워크 상태를 바꾸지 않고 호스트 후보 체크리스트를 구성한다.
     * @param local bound host candidate / 바인딩한 호스트 후보
     * @param remote signaled remote candidates / 시그널링한 원격 후보
     * @param controlling whether the local candidate is controlling / 로컬 후보가 제어 역할인지 여부 */
    IceHostChecklist(final IceCandidate local, List<IceCandidate> remote, final boolean controlling) {
        int addressWidth = local.getEndpoint().getAddress().getAddress().length;
        boolean hidden = false;
        List<IceCandidate> eligible = new ArrayList<IceCandidate>();
        // 첫 컴포넌트에서 같은 주소군의 호스트, 서버 반사 및 릴레이 UDP 후보를 수집한다.
        for (IceCandidate candidate : remote) {
            boolean host = "host".equals(candidate.getType());
            if (!"udp".equals(candidate.getTransport()) || (!host && !"srflx".equals(candidate.getType()) && !"relay".equals(candidate.getType()))
                    || candidate.getComponent() != 1) {
                continue;
            }
            InetSocketAddress endpoint = candidate.getEndpoint();
            if (endpoint == null) {
                String address = candidate.getAddress().toLowerCase(Locale.US);
                hidden |= host && (address.endsWith(".local") || address.endsWith(".local."));
            } else if (endpoint.getAddress().getAddress().length == addressWidth && !endpoint.getAddress().isAnyLocalAddress()
                    && !endpoint.getAddress().isMulticastAddress()) {
                eligible.add(candidate);
            }
        }
        Collections.sort(eligible, new Comparator<IceCandidate>() {
            /** Compares candidates by descending ICE pair priority. / ICE 쌍 우선순위의 내림차순으로 후보를 비교한다.
             * @param a first candidate / 첫 후보
             * @param b second candidate / 둘째 후보
             * @return negative if a is preferred / a를 우선하면 음수 */
            public int compare(IceCandidate a, IceCandidate b) {
                long left = pairPriority(local.getPriority(), a.getPriority(), controlling);
                long right = pairPriority(local.getPriority(), b.getPriority(), controlling);
                return left < right ? 1 : left == right ? 0 : -1;
            }
        });
        Set<InetSocketAddress> seen = new HashSet<InetSocketAddress>();
        List<IceCandidate> distinct = new ArrayList<IceCandidate>();
        // 정렬한 목록에서 같은 끝점을 처음 만났을 때만 넣고 후보 쌍 수를 제한한다.
        for (IceCandidate candidate : eligible) {
            if (distinct.size() == MAX_PAIRS) {
                break;
            }
            if (seen.add(candidate.getEndpoint())) {
                distinct.add(candidate);
            }
        }
        this.ordered = Collections.unmodifiableList(distinct);
        this.privateHost = hidden;
    }

    /** Computes the RFC 8445 candidate pair priority. / RFC 8445 후보 쌍 우선순위를 계산한다.
     * @param local local candidate priority / 로컬 후보 우선순위
     * @param remote remote candidate priority / 원격 후보 우선순위
     * @param controlling whether local has the controlling role / 로컬이 제어 역할인지 여부
     * @return positive 63-bit candidate-pair priority / 양의 63비트 후보 쌍 우선순위 */
    static long pairPriority(int local, int remote, boolean controlling) {
        int g = controlling ? local : remote;
        int d = controlling ? remote : local;
        return 0x100000000L * Math.min(g, d) + 2L * Math.max(g, d) + (g > d ? 1 : 0);
    }

    /** Returns the numeric host candidates of the checklist. / 체크리스트의 숫자 호스트 후보를 반환한다.
     * @return read-only ordered candidate list / 읽기 전용 정렬 후보 목록 */
    List<IceCandidate> getCandidates() {
        return ordered;
    }

    /** Reports whether a host name was intentionally hidden in SDP. / SDP의 호스트 이름이 의도적으로 가려졌는지 알려 준다.
     * @return true if a private host name can be learned from an authenticated check / 인증 검사에서 학습할 비공개 호스트 이름이면 true */
    boolean hasPrivateHost() {
        return privateHost;
    }
}
