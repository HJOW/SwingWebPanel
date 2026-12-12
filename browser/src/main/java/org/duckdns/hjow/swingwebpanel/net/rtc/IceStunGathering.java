package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunBinding;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;

/** Gathers a server-reflexive address using the owned ICE candidate socket. / 소유한 ICE 후보 소켓으로 서버 반사 주소를 수집한다. */
final class IceStunGathering {
    /** First send interval for a new server transaction. / 새 서버 트랜잭션의 첫 송신 간격. */
    private static final int INITIAL_RTO = 500;
    /** Maximum wait allowed to the gathering caller. / 수집 호출자에게 허용하는 최대 대기 시간. */
    static final int MAX_TIMEOUT = 39500;
    /** Standard maximum number of sends including the original. / 첫 요청을 포함한 표준 최대 전송 횟수. */
    private static final int MAX_SENDS = 7;
    /** Largest datagram expected by this UDP receiver. / 이 UDP 수신기에서 예상하는 가장 큰 데이터그램. */
    private static final int MAX_DATAGRAM = 65535;

    /** Utility class. / 유틸리티 클래스. */
    private IceStunGathering() {
    }

    /** Issues one bounded discovery transaction before connectivity checks start. / 연결 검사 시작 전에 기한이 정해진 조회 트랜잭션 하나를 실행한다.
     * @param socket ICE host candidate socket with no competing reader / 다른 수신 작업이 없는 ICE 호스트 후보 소켓
     * @param server chosen resolved STUN server / 선택한 숫자 STUN 서버
     * @param random source of transaction identifiers / 트랜잭션 식별자 생성기
     * @param timeoutMs total wait in milliseconds / 총 대기 시간(밀리초)
     * @return endpoint observed by the server / 서버가 관측한 끝점
     * @throws IOException if the transaction cannot finish successfully / 트랜잭션을 성공적으로 끝내지 못할 때 */
    static InetSocketAddress gather(DatagramSocket socket, InetSocketAddress server, SecureRandom random, int timeoutMs)
            throws IOException {
        if (timeoutMs <= 0 || timeoutMs > MAX_TIMEOUT) {
            throw new IllegalArgumentException("Invalid STUN gathering timeout");
        }
        StunBinding binding = new StunBinding(server, random);
        byte[] request = binding.request();
        DatagramPacket output = new DatagramPacket(request, request.length, server);
        byte[] buffer = new byte[MAX_DATAGRAM];
        DatagramPacket input = new DatagramPacket(buffer, buffer.length);
        long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        int rtoMs = INITIAL_RTO;
        int previousTimeout = socket.getSoTimeout();
        try {
            for (int sent = 1; sent <= MAX_SENDS && end - System.nanoTime() > 0; sent++) { // 같은 식별자를 사용하고 매 재시도 간격을 늘린다.
                socket.send(output);
                int interval = sent == MAX_SENDS ? INITIAL_RTO * 16 : rtoMs;
                long until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(interval);
                InetSocketAddress mapped = receive(socket, server, binding, input, end, until);
                if (mapped != null) {
                    return mapped;
                }
                rtoMs *= 2;
            }
            throw new SocketTimeoutException("STUN Binding did not complete before the gathering deadline");
        } finally {
            try {
                socket.setSoTimeout(previousTimeout);
            } catch (IOException e) {
                // 소켓이 이미 닫혔다면 수신 또는 종료의 원래 결과를 전달한다.
                if (!socket.isClosed()) {
                    throw e;
                }
            }
        }
    }

    /** Reads matching results while preserving the fixed retry deadline. / 고정된 재전송 기한을 유지하며 대응 결과를 읽는다.
     * @param socket candidate socket / 후보 소켓
     * @param server current server / 현재 서버
     * @param binding outstanding transaction / 진행 중인 트랜잭션
     * @param input reusable receive packet / 다시 사용하는 수신 패킷
     * @param end total gathering deadline / 전체 수집 기한
     * @param until next send deadline / 다음 송신 기한
     * @return mapped endpoint or null when the next retry is due / 매핑 끝점. 재전송 시각이 되면 null
     * @throws IOException on server or socket failure / 서버 또는 소켓 오류 시 */
    private static InetSocketAddress receive(DatagramSocket socket, InetSocketAddress server, StunBinding binding,
            DatagramPacket input, long end, long until) throws IOException {
        for (;;) { // 다른 서버 패킷이나 손상된 메시지 때문에 대기 기한을 늘리지 않는다.
            long now = System.nanoTime();
            long timeLeft = Math.min(end - now, until - now);
            if (timeLeft <= 0) {
                return null;
            }
            socket.setSoTimeout((int) TimeUnit.NANOSECONDS.toMillis(timeLeft) + 1);
            input.setLength(input.getData().length);
            try {
                socket.receive(input);
            } catch (SocketTimeoutException e) {
                // OS 수신 타이머가 조금 일찍 끝나도 실제 재전송 기한을 지킨다.
                continue;
            }
            if (server.equals(input.getSocketAddress())) {
                StunMessage response;
                try {
                    response = StunMessage.parse(input.getData(), input.getOffset(), input.getLength());
                } catch (IllegalArgumentException e) {
                    continue;
                }
                InetSocketAddress result = binding.mappedAddress(server, response);
                if (result != null && end - System.nanoTime() > 0) {
                    return result;
                }
            }
        }
    }
}
