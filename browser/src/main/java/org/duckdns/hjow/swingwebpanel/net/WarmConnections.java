package org.duckdns.hjow.swingwebpanel.net;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;

/** Idle preconnected sockets scoped to a component, initiating origin and credentials mode. / 컴포넌트·요청 오리진·자격 증명 모드별 선행 소켓. */
final class WarmConnections {
    /** Maximum simultaneous speculative connections. / 동시에 허용할 사전 연결 상한. */
    private static final int MAX_CONNECTIONS = 8;
    /** Time from reservation until idle socket expiry. / 예약 이후 유휴 소켓의 만료 시간. */
    private static final int TTL_MS = 8000;

    /** Idle and connecting reservations; guarded by this object. / 유휴 및 연결 중인 예약이며 이 객체가 보호한다. */
    private final Map<String, Reservation> waiting = new HashMap<String, Reservation>();

    /** Expiry timer, present only while this pool owns a reservation. / 풀이 예약을 소유한 동안에만 유지하는 만료 타이머. */
    private Timer expiry;

    /** Runs a DNS-only hint or opens a TCP connection without writing HTTP data. / DNS 힌트를 처리하거나 HTTP 데이터를 쓰지 않고 TCP 연결을 연다. */
    void prepare(String address, Origin initiator, boolean credentials, boolean connect, CancelToken token, int connectTimeout) {
        if (token.isCancelled() || initiator == null || initiator.isOpaque()) {
            return;
        }
        Reservation entry = null;
        try {
            URL url = new URL(address);
            String scheme = url.getProtocol();
            if (!("http".equals(scheme) || "https".equals(scheme)) || url.getHost().length() == 0 || SocketHttpClient.viaProxy(url)) {
                return;
            }
            if (!connect) {
                InetAddress.getAllByName(url.getHost());
                return;
            }
            entry = reserve(key(initiator, Origin.of(address), credentials), token);
            if (entry != null) {
                int port = url.getPort() < 0 ? url.getDefaultPort() : url.getPort();
                // HTTPS에도 TCP까지만 미리 연결하고 TLS는 실제 요청이 기존 설정으로 처리한다.
                entry.socket.connect(new InetSocketAddress(url.getHost(), port), Math.min(connectTimeout, TTL_MS));
                available(entry);
            }
        } catch (IOException e) {
            discard(entry);
        } catch (RuntimeException e) {
            discard(entry);
        }
    }

    /** Reserves a bounded pool entry and binds it to page cancellation and expiry. / 제한된 풀 항목을 예약하고 페이지 취소와 만료에 연결한다. */
    private Reservation reserve(String key, CancelToken token) {
        Reservation entry;
        synchronized (this) {
            if (waiting.size() >= MAX_CONNECTIONS || waiting.containsKey(key) || token.isCancelled()) {
                return null;
            }
            entry = new Reservation(key, token);
            waiting.put(key, entry);
            try {
                if (expiry == null) {
                    expiry = new Timer("swingwebpanel-preconnect-expiry", true);
                }
                expiry.schedule(entry, TTL_MS);
            } catch (RuntimeException failed) {
                discard(entry);
                return null;
            }
        }
        token.addHook(entry);
        return entry;
    }

    /** Publishes a fully connected TCP socket. / 연결된 TCP 소켓을 공개한다. */
    private synchronized void available(Reservation entry) {
        entry.ready = true;
    }

    /** Claims a warm socket once for a matching request. / 조건이 같은 요청에 선행 소켓을 한 번 넘긴다. */
    Socket take(Origin initiator, String address, boolean credentials) {
        if (initiator == null || initiator.isOpaque()) {
            return null;
        }
        Reservation entry;
        synchronized (this) {
            String key = key(initiator, Origin.of(address), credentials);
            entry = waiting.get(key);
            if (entry == null || !entry.ready || entry.token.isCancelled()) {
                return null;
            }
            waiting.remove(key);
            endExpiry(entry);
        }
        entry.token.removeHook(entry);
        return entry.socket;
    }

    /** Removes and closes a reservation unless a request already owns the socket. / 요청이 소켓을 인수하지 않았으면 예약을 제거하고 소켓을 닫는다. */
    private void discard(Reservation entry) {
        if (entry == null) {
            return;
        }
        synchronized (this) {
            if (waiting.get(entry.key) != entry) {
                return;
            }
            waiting.remove(entry.key);
            endExpiry(entry);
        }
        entry.token.removeHook(entry);
        try {
            entry.socket.close();
        } catch (IOException ignored) {
            // 유휴 소켓을 닫는 중 오류가 나도 풀에서 제거한 상태를 유지한다.
        }
    }

    /** Drops a timer registration and shuts down the timer of an empty pool under the lock. / 잠금을 유지하며 예약을 지우고 풀이 비면 타이머를 종료한다. */
    private void endExpiry(Reservation entry) {
        entry.cancel();
        if (expiry == null) {
            return;
        }
        // 예약이 하나도 없으면 타이머의 데몬 스레드도 종료한다.
        if (waiting.isEmpty()) {
            expiry.cancel();
            expiry = null;
        } else {
            expiry.purge();
        }
    }

    /** Returns the initiating origin, destination origin and credentials key. / 요청 오리진, 대상 오리진 및 자격 증명 키를 만든다. */
    private static String key(Origin initiator, Origin destination, boolean credentials) {
        return initiator.serialize() + '\n' + destination.serialize() + '\n' + credentials;
    }

    /** A connecting or idle socket that can be closed from the timer or the page. / 타이머나 페이지가 닫을 수 있는 연결 중 또는 유휴 소켓. */
    private final class Reservation extends TimerTask implements CancelToken.Hook {
        /** Pool key of this reservation. / 예약에 해당하는 풀 키. */
        final String key;
        /** Cancellation of the originating page. / 연결을 예약한 페이지의 취소 표시. */
        final CancelToken token;
        /** Socket owned by the pool until it is claimed or removed. / 인수·제거 전까지 풀이 소유하는 소켓. */
        final Socket socket = new Socket();
        /** Whether the TCP handshake completed. / TCP 핸드셰이크가 완료되었는지 여부. */
        boolean ready;

        /** Creates the pool reservation. / 풀 예약을 만든다. */
        Reservation(String key, CancelToken token) {
            this.key = key;
            this.token = token;
        }

        /** Expires the connection. / 연결을 만료시킨다. */
        public void run() { discard(this); }

        /** Ends the hint when its page closes. / 페이지 종료 시 사전 연결을 닫는다. */
        public void onCancel() { discard(this); }
    }
}
