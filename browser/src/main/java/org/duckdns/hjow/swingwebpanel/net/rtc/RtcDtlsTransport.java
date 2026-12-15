package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Locale;

/** Bridge to the optional TLS module's datagram endpoint without a browser compile dependency. / 브라우저의 컴파일 의존성 없이 선택 TLS 모듈의 데이터그램 끝점에 연결한다. */
final class RtcDtlsTransport {
    /** Implementation class in the TLS module. / TLS 모듈의 구현 클래스. */
    private static final String ENDPOINT_CLASS = "org.duckdns.hjow.swingwebpanel.tls13.dtls.DtlsDatagramEndpoint";
    /** Datagram endpoint instance owned by this connection. / 연결이 소유하는 데이터그램 끝점 인스턴스. */
    private final Object endpoint;
    /** Optional application-selected identity preserved when replacing the route. / 경로를 교체할 때 유지하는 앱에서 고른 선택 식별자. */
    private final RtcCertificateIdentity certificate;
    /** Optional module method for the local certificate fingerprint. / 로컬 인증서 지문용 선택 모듈 메서드. */
    private final Method fingerprintMethod;
    /** Optional module method for starting DTLS. / DTLS 시작용 선택 모듈 메서드. */
    private final Method startMethod;
    /** Optional module method for receiving DTLS datagrams. / DTLS 데이터그램 수신용 선택 모듈 메서드. */
    private final Method receiveMethod;
    /** Optional module retransmission timer method. / 선택 모듈의 재전송 타이머 메서드. */
    private final Method tickMethod;
    /** Optional module application-output method. / 선택 모듈의 응용 출력 메서드. */
    private final Method drainMethod;
    /** Optional module application-send method. / 선택 모듈의 응용 전송 메서드. */
    private final Method sendMethod;
    /** Optional module connection-state method. / 선택 모듈의 연결 상태 메서드. */
    private final Method stateMethod;
    /** Optional module closure method. / 선택 모듈의 닫힘 메서드. */
    private final Method closeMethod;
    /** RFC 5764 key exporter of the optional module. / 선택 모듈의 RFC 5764 키 내보내기 메서드. */
    private final Method exportMethod;
    /** Reflective getter for authenticated remote certificates, when available. / 제공될 때 인증된 원격 인증서를 조회하는 리플렉션 메서드. */
    private final Method certificatesMethod;
    /** Whether the local endpoint uses the DTLS client role. / 로컬 끝점이 DTLS 클라이언트 역할을 쓰는지 여부. */
    private boolean client;
    /** Remote certificate fingerprints from the negotiated SDP. / 협상 SDP의 원격 인증서 지문. */
    private byte[][] pins;
    /** Whether the negotiated connection needs SRTP. / 협상 연결에 SRTP가 필요한지 여부. */
    private boolean media;
    /** Whether a protocol failure closed the association. / 프로토콜 오류로 연결을 닫았는지 여부. */
    private volatile boolean failed;

    /** Creates an endpoint with its own default signing identity. / 자체 기본 서명 식별자를 가진 끝점을 만든다.
     * @throws IOException if the optional module is missing or incompatible / 선택 모듈이 없거나 호환되지 않을 때 */
    RtcDtlsTransport() throws IOException {
        this(null);
    }

    /** Creates a DTLS endpoint from the selected certificate or a fresh default. / 고른 인증서 또는 새 기본 인증서로 DTLS 끝점을 만든다. */
    RtcDtlsTransport(RtcCertificateIdentity certificate) throws IOException {
        this.certificate = certificate;
        try {
            Class<?> type = Class.forName(ENDPOINT_CLASS);
            fingerprintMethod = type.getMethod("getFingerprint");
            startMethod = type.getMethod("start", Boolean.TYPE, byte[][].class, byte[].class, Long.TYPE, Boolean.TYPE);
            receiveMethod = type.getMethod("receive", byte[].class, Long.TYPE, Long.TYPE);
            tickMethod = type.getMethod("tick", Long.TYPE);
            drainMethod = type.getMethod("drainApplication");
            sendMethod = type.getMethod("sendApplication", byte[].class);
            stateMethod = type.getMethod("getState");
            closeMethod = type.getMethod("close");
            exportMethod = type.getMethod("exportSrtp");
            certificatesMethod = certificatesMethod(type);
            if (certificate == null) {
                endpoint = type.newInstance();
            } else {
                Object signer = certificate.key();
                endpoint = type.getConstructor(signer.getClass()).newInstance(signer);
            }
        } catch (ClassNotFoundException e) {
            throw new IOException("The optional SwingWebPanel TLS module is required for DTLS", e);
        } catch (Exception e) {
            throw new IOException("Cannot initialize the optional DTLS endpoint", e);
        } catch (LinkageError e) {
            throw new IOException("The optional DTLS endpoint could not be linked", e);
        }
    }

    /** Returns the explicitly selected certificate for another transport generation. / 다음 전송 세대에서 쓸 명시적으로 선택한 인증서를 반환한다. */
    RtcCertificateIdentity certificate() {
        return certificate;
    }

    /** Looks for the certificate getter while preserving compatibility with earlier TLS modules. / 이전 TLS 모듈과 호환되도록 인증서 접근 메서드를 선택적으로 찾는다. */
    private static Method certificatesMethod(Class<?> type) {
        try {
            return type.getMethod("getRemoteCertificates");
        } catch (NoSuchMethodException unavailable) {
            return null;
        }
    }

    /** Returns the authenticated remote chain or no certificates on earlier TLS modules. / 인증된 원격 체인을 반환한다. 이전 TLS 모듈이면 빈 목록을 반환한다. */
    byte[][] remoteCertificates() {
        if (certificatesMethod == null) {
            return new byte[0][];
        }
        try {
            return (byte[][]) call(certificatesMethod);
        } catch (IOException unavailable) {
            return new byte[0][];
        }
    }

    /** Reports whether the optional DTLS implementation class exists. / 선택 DTLS 구현 클래스가 있는지 확인한다.
     * @return true when the endpoint implementation is loadable / 끝점 구현을 불러올 수 있으면 true */
    static boolean isAvailable() {
        try {
            Class.forName(ENDPOINT_CLASS, false, RtcDtlsTransport.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    /** Gets the real fingerprint to put in the local SDP. / 로컬 SDP에 넣을 실제 지문을 얻는다.
     * @return SHA-256 fingerprint bytes / SHA-256 지문 바이트
     * @throws IOException if the optional method fails / 선택 모듈 메서드가 실패하면 */
    byte[] fingerprint() throws IOException {
        return (byte[]) call(fingerprintMethod);
    }

    /** Stores roles and pins before establishing the ICE-selected route. / ICE가 선택한 경로를 설정하기 전에 역할과 지문을 보관한다.
     * @param client use the active DTLS role / 활성 DTLS 역할 사용 여부
     * @param pins independent peer certificate fingerprints / 독립적인 피어 인증서 지문
     * @param media require the negotiated SRTP profile / 협상한 SRTP 프로파일을 요구할지 여부 */
    synchronized void prepare(boolean client, byte[][] pins, boolean media) {
        this.client = client;
        this.pins = pins;
        this.media = media;
    }

    /** Starts authentication over the selected remote address and port. / 선택한 원격 주소·포트로 인증을 시작한다.
     * @param peer selected remote endpoint / 선택한 원격 끝점
     * @return initial network datagrams / 초기 네트워크 데이터그램
     * @throws IOException on failure to start DTLS / DTLS 시작에 실패하면 */
    synchronized byte[][] start(InetSocketAddress peer) throws IOException {
        byte[] address = peer.getAddress().getAddress();
        byte[] binding = ByteBuffer.allocate(address.length + 2).put(address).putShort((short) peer.getPort()).array();
        return (byte[][]) call(startMethod, Boolean.valueOf(client), pins, binding, Long.valueOf(System.nanoTime()),
                Boolean.valueOf(media));
    }

    /** Handles a packet from the selected route. / 선택한 경로의 패킷을 처리한다.
     * @param wire complete UDP datagram / 완전한 UDP 데이터그램
     * @return outgoing records / 송신 레코드
     * @throws IOException when peer validation fails / 피어 검증에 실패하면 */
    synchronized byte[][] receive(byte[] wire) throws IOException {
        return (byte[][]) call(receiveMethod, wire, Long.valueOf(System.nanoTime()), Long.valueOf(System.currentTimeMillis()));
    }

    /** Drives retransmission and checks for handshake timeout. / 재전송을 구동하고 핸드셰이크 시간 초과를 확인한다.
     * @return outgoing records / 송신 레코드
     * @throws IOException if the handshake timed out / 핸드셰이크 시간이 초과됐으면 */
    synchronized byte[][] tick() throws IOException {
        return (byte[][]) call(tickMethod, Long.valueOf(System.nanoTime()));
    }

    /** Returns authenticated application datagrams. / 인증한 응용 데이터그램을 반환한다.
     * @return pending plaintext payloads / 대기 중인 평문 페이로드
     * @throws IOException if the optional method fails / 선택 모듈 메서드가 실패하면 */
    byte[][] drain() throws IOException {
        return (byte[][]) call(drainMethod);
    }

    /** Protects a payload for sending through the chosen ICE route. / 선택 ICE 경로로 보낼 페이로드를 보호한다.
     * @param data plaintext datagram / 평문 데이터그램
     * @return protected datagram / 보호 데이터그램
     * @throws IOException if DTLS protection fails / DTLS 보호가 실패하면 */
    byte[] send(byte[] data) throws IOException {
        return (byte[]) call(sendMethod, data);
    }

    /** Returns locally directed SRTP key material only after authenticated completion. / 상호 인증이 끝난 뒤에만 로컬 방향별 SRTP 키 자료를 반환한다.
     * @return owned media keys or null without authenticated media / 소유한 미디어 키 또는 인증한 미디어가 없을 때 null
     * @throws IOException if the module cannot export the negotiated keys / 모듈이 협상 키를 내보낼 수 없을 때 */
    synchronized SrtpKeys mediaKeys() throws IOException {
        if (!media || !"connected".equals(state())) {
            return null;
        }
        byte[] material = (byte[]) call(exportMethod);
        if (material == null || material.length != 60) {
            throw new IOException("The DTLS-SRTP exporter returned an invalid key block");
        }
        try {
            return new SrtpKeys(material, client);
        } finally {
            Arrays.fill(material, (byte) 0);
        }
    }

    /** Owns imported directional key and salt arrays. / 가져온 방향별 키 및 솔트 배열을 소유한다. */
    static final class SrtpKeys {
        /** Local sender key. / 로컬 송신자 키. */
        final byte[] sendKey;
        /** Remote sender key. / 원격 송신자 키. */
        final byte[] receiveKey;
        /** Local sender salt. / 로컬 송신자 솔트. */
        final byte[] sendSalt;
        /** Remote sender salt. / 원격 송신자 솔트. */
        final byte[] receiveSalt;

        /** Splits client/server fields in RFC 5764 order. / RFC 5764 순서에 놓인 클라이언트·서버 필드를 분리한다.
         * @param material 60-byte key block / 60바이트 키 블록
         * @param client true if this peer uses the DTLS client role / 이 피어가 DTLS 클라이언트 역할이면 true */
        SrtpKeys(byte[] material, boolean client) {
            int local = client ? 0 : 1;
            int remote = 1 - local;
            sendKey = Arrays.copyOfRange(material, local * 16, (local + 1) * 16);
            receiveKey = Arrays.copyOfRange(material, remote * 16, (remote + 1) * 16);
            sendSalt = Arrays.copyOfRange(material, 32 + local * 14, 32 + (local + 1) * 14);
            receiveSalt = Arrays.copyOfRange(material, 32 + remote * 14, 32 + (remote + 1) * 14);
        }

        /** Clears the imported copy after deriving media and control session keys. / 미디어·제어 세션 키를 파생한 뒤 가져온 복사본을 지운다. */
        void clear() {
            Arrays.fill(sendKey, (byte) 0);
            Arrays.fill(receiveKey, (byte) 0);
            Arrays.fill(sendSalt, (byte) 0);
            Arrays.fill(receiveSalt, (byte) 0);
        }
    }

    /** Returns the DTLS association state independently of ICE. / ICE와 독립적인 DTLS 연결 상태를 반환한다.
     * @return lowercase state name / 소문자 상태 이름 */
    String state() {
        if (failed) {
            return "failed";
        }
        try {
            return call(stateMethod).toString().toLowerCase(Locale.US);
        } catch (IOException e) {
            return "failed";
        }
    }

    /** Releases the security context and makes any protected closure output available. / 보안 문맥을 해제하고 필요한 보호 종료 출력을 반환한다.
     * @return close notification datagrams / 종료 통지 데이터그램
     * @throws IOException if the optional module fails to close / 선택 모듈이 닫히지 않으면 */
    synchronized byte[][] close() throws IOException {
        return (byte[][]) call(closeMethod);
    }

    /** Calls an optional module method and retains the original protocol failure. / 선택 모듈 메서드를 호출하고 원래 프로토콜 오류를 유지한다.
     * @param method negotiated module method / 정해진 모듈 메서드
     * @param args method arguments / 메서드 인수
     * @return optional module result / 선택 모듈 결과
     * @throws IOException for transport or module errors / 전송 또는 모듈 오류 시 */
    private Object call(Method method, Object... args) throws IOException {
        try {
            return method.invoke(endpoint, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            failed = true;
            if (cause instanceof IOException) {
                throw (IOException) cause;
            }
            throw new IOException("Optional DTLS method failed", cause);
        } catch (IllegalAccessException e) {
            failed = true;
            throw new IOException("Cannot access the optional DTLS endpoint", e);
        }
    }
}
