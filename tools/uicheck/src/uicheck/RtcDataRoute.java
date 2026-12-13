package uicheck;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.util.Arrays;

/**
 * Moves DTLS datagrams between two same-host test sockets and injects a fixed loss pattern.
 * / 같은 호스트의 시험용 소켓 두 개를 연결하고 정해진 패턴으로 DTLS 데이터그램을 누락·재정렬한다.
 */
final class RtcDataRoute {
    /** DTLS application-data content type. / DTLS 응용 데이터 레코드 형식. */
    private static final int APPLICATION = 23;
    /** DTLS GCM and SCTP DATA headers before the padded fixture payload. / 시험 페이로드 앞 DTLS GCM 및 SCTP DATA 헤더 길이. */
    private static final int HEADERS = 65;

    /** Same-machine address for both proxy and fixture endpoints. / 프록시와 양쪽 시험 피어가 공유하는 로컬 주소. */
    private final InetAddress local;
    /** Relay socket that talks directly to Chromium. / Chromium과 패킷을 직접 교환하는 릴레이 소켓. */
    private final DatagramSocket nativeSide;
    /** Relay socket that talks directly to Swing. / Swing과 패킷을 직접 교환하는 릴레이 소켓. */
    private final DatagramSocket swingSide;
    /** Chromium's test candidate registered via the offer. / 제안을 통해 등록한 Chromium 시험 후보. */
    private volatile InetSocketAddress nativePeer;
    /** Swing's test candidate registered via the answer. / 응답을 통해 등록한 Swing 시험 후보. */
    private volatile InetSocketAddress swingPeer;
    /** First protected record held for out-of-order delivery. / 순서를 바꿔 보낼 대기 보호 레코드. */
    private byte[] held;
    /** Whether the zero-retry record has already been dropped. / 재전송 0회 레코드를 이미 버렸는지 여부. */
    private boolean droppedRetryLimited;
    /** Whether the first timed data record has been dropped. / 수명 채널의 첫 레코드를 버렸는지 여부. */
    private boolean droppedTimed;

    /** Binds the two relays strictly to an assigned IPv4 address. / 두 릴레이를 지정한 로컬 IPv4 주소에 바인딩한다.
     * @param ipv4 numeric local IPv4 address / 숫자 로컬 IPv4 주소
     * @throws IOException if the test sockets cannot be bound / 시험 소켓을 바인딩할 수 없을 때 */
    RtcDataRoute(String ipv4) throws IOException {
        if (!ipv4.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            throw new IllegalArgumentException("Expected an assigned numeric IPv4 address");
        }
        local = InetAddress.getByName(ipv4);
        if (NetworkInterface.getByInetAddress(local) == null) {
            throw new IllegalArgumentException("The UDP fixture only accepts a same-host address");
        }
        nativeSide = new DatagramSocket(new InetSocketAddress(local, 0));
        try {
            swingSide = new DatagramSocket(new InetSocketAddress(local, 0));
        } catch (IOException unavailable) {
            nativeSide.close();
            throw unavailable;
        }
        startDirection(true);
        startDirection(false);
    }

    /** Substitutes a proxy candidate and registers the original same-host UDP endpoint. / 프록시 후보로 바꾸고 원래 로컬 UDP 끝점을 등록한다.
     * @param sdp SDP published by one fixture peer / 시험 피어가 게시한 SDP
     * @param offer true for the Chromium offer, false for the Swing answer / Chromium 제안은 true, Swing 응답은 false
     * @return SDP advertising only the relevant proxy endpoint / 해당 프록시 끝점만 후보로 알리는 SDP */
    String relayDescription(String sdp, boolean offer) {
        StringBuilder rewritten = new StringBuilder(sdp.length());
        InetSocketAddress endpoint = null;
        // 지정한 동일 호스트의 컴포넌트 1 UDP 후보 하나로만 양쪽 경로를 구성한다.
        for (String line : sdp.split("\\r?\\n")) {
            if (line.startsWith("a=candidate:")) {
                String[] fields = line.split(" +");
                if (endpoint != null || fields.length < 8 || !"1".equals(fields[1])
                        || !"UDP".equalsIgnoreCase(fields[2]) || !"host".equals(fields[7])) {
                    continue;
                }
                // 두 시험 피어가 같은 컴퓨터에 있으므로 Chromium의 mDNS 후보에는 지정 주소를 사용한다.
                if (!local.getHostAddress().equals(fields[4]) && !(offer && fields[4].endsWith(".local"))) {
                    continue;
                }
                int port = Integer.parseInt(fields[5]);
                if (port < 1 || port == nativeSide.getLocalPort() || port == swingSide.getLocalPort()) {
                    continue;
                }
                endpoint = new InetSocketAddress(local, port);
                line = fields[0] + " 1 UDP " + fields[3] + " " + local.getHostAddress() + " "
                        + (offer ? swingSide.getLocalPort() : nativeSide.getLocalPort()) + " typ host";
            }
            rewritten.append(line).append("\r\n");
        }
        if (endpoint == null) {
            throw new IllegalArgumentException("Missing local IPv4 UDP candidate in the fixture SDP");
        }
        if (offer) {
            nativePeer = endpoint;
        } else {
            swingPeer = endpoint;
        }
        return rewritten.toString();
    }

    /** Releases both UDP sockets and finishes their daemon threads. / UDP 소켓 두 개를 해제하고 데몬 스레드를 종료한다. */
    void close() {
        nativeSide.close();
        swingSide.close();
    }

    /** Starts one direction of the relay. / 릴레이의 한 방향을 시작한다.
     * @param fromSwing whether packets originate from Swing / 패킷이 Swing에서 오는지 여부 */
    private void startDirection(final boolean fromSwing) {
        Thread worker = new Thread(new Runnable() {
            /** Forwards datagrams until the socket closes. / 소켓을 닫을 때까지 데이터그램을 전달한다. */
            public void run() {
                forward(fromSwing);
            }
        }, fromSwing ? "uicheck-swing-udp" : "uicheck-chromium-udp");
        worker.setDaemon(true);
        worker.start();
    }

    /** Forwards packets between the registered peers. / 등록한 두 피어 사이에서 패킷을 전달한다.
     * @param fromSwing whether to apply the Swing-to-Chromium fixture pattern / Swing에서 Chromium으로 향하는 시험 패턴을 적용할지 여부 */
    private void forward(boolean fromSwing) {
        DatagramSocket input = fromSwing ? swingSide : nativeSide;
        DatagramSocket output = fromSwing ? nativeSide : swingSide;
        byte[] buffer = new byte[16384];
        // 등록한 출발지와 목적지가 모두 준비된 패킷만 지정 방향으로 보낸다.
        while (!input.isClosed()) {
            DatagramPacket received = new DatagramPacket(buffer, buffer.length);
            try {
                input.receive(received);
                InetSocketAddress source = fromSwing ? swingPeer : nativePeer;
                InetSocketAddress target = fromSwing ? nativePeer : swingPeer;
                if (target == null || source == null || !source.equals(received.getSocketAddress())) {
                    continue;
                }
                if (fromSwing && received.getLength() > 0 && buffer[0] == APPLICATION && alter(received, output, target)) {
                    continue;
                }
                output.send(new DatagramPacket(buffer, received.getLength(), target));
            } catch (IOException error) {
                if (!input.isClosed()) {
                    System.out.println("[rtc-route] stopped: " + error.getMessage());
                    close();
                }
                return;
            }
        }
    }

    /** Applies the fixed fixture loss pattern without inspecting DTLS plaintext. / DTLS 평문에 접근하지 않고 정해진 시험 유실 패턴을 적용한다.
     * @param packet protected packet from Swing / Swing에서 보낸 보호 패킷
     * @param output Chromium-facing socket / Chromium과 연결한 소켓
     * @param target registered Chromium address / 등록한 Chromium 주소
     * @return true if this method consumed the datagram / 이 메서드가 데이터그램을 처리했으면 true
     * @throws IOException if an explicitly reordered packet cannot be sent / 순서를 바꾼 패킷을 보낼 수 없을 때 */
    private boolean alter(DatagramPacket packet, DatagramSocket output, InetSocketAddress target) throws IOException {
        int length = packet.getLength();
        if (length == HEADERS + 204 && !droppedRetryLimited) {
            droppedRetryLimited = true;
            System.out.println("[rtc-route] dropped retry-limited data");
            return true;
        }
        if (length == HEADERS + 244 && held == null) {
            held = Arrays.copyOf(packet.getData(), length);
            return true;
        }
        if (length == HEADERS + 284 && held != null) {
            output.send(new DatagramPacket(packet.getData(), length, target));
            output.send(new DatagramPacket(held, held.length, target));
            held = null;
            System.out.println("[rtc-route] reversed two timed data records");
            return true;
        }
        if (length == HEADERS + 324) {
            if (!droppedTimed) {
                droppedTimed = true;
                System.out.println("[rtc-route] dropped first timed data record");
                return true;
            }
            System.out.println("[rtc-route] forwarded timed data retry");
        }
        return false;
    }
}
