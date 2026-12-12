package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.math.BigInteger;
import java.util.List;

/** Parameters for the data channel association in a JSEP description. / JSEP 설명의 데이터 채널 연결 매개변수. */
public final class RtcDataSdp {
    /** The supported unordered datagram transport profile. / 지원하는 데이터그램 전송 프로파일. */
    static final String UDP_PROFILE = "UDP/DTLS/SCTP";
    /** SDP format token for a WebRTC data channel association. / WebRTC 데이터 채널 연결의 SDP 형식 토큰. */
    static final String DATA_FORMAT = "webrtc-datachannel";
    /** RFC 8841 receive limit when absent from the description. / RFC 8841에서 설명에 생략됐을 때 수신 한도. */
    private static final BigInteger DEFAULT_MESSAGE_SIZE = BigInteger.valueOf(65536);

    /** Zero-based index of the offered or answered media section. / 제안하거나 응답한 미디어 섹션의 0부터 시작하는 위치. */
    private final int mediaIndex;
    /** Common SDP attributes for the supported ICE and DTLS route. / 지원 ICE·DTLS 경로의 공통 SDP 속성. */
    final RtcSdpTransport transport;
    /** The remote SCTP port carried by the selected media section. / 선택한 미디어 섹션이 제공한 원격 SCTP 포트. */
    private final int sctpPort;
    /** Local or remote willingness to receive messages, with zero meaning unbounded by SDP. / 로컬 또는 원격 메시지 수신 한도. 0이면 SDP가 한도를 두지 않는다. */
    private final BigInteger maxMessageSize;

    /** Reads an active, independently negotiable data channel section. / 독립 협상이 가능하고 활성 상태인 데이터 채널 섹션을 읽는다.
     * @param index media section position / 미디어 섹션 위치
     * @param media data section / 데이터 섹션
     * @param session session-level fallbacks / 세션 범위 기본값
     * @param port validated SCTP port / 검증한 SCTP 포트
     * @param offer whether setup is being read from an offer / 제안에서 setup을 읽는지 여부 */
    private RtcDataSdp(int index, SdpDescription.Media media, SdpDescription.Section session, int port, boolean offer) {
        mediaIndex = index;
        transport = new RtcSdpTransport(media, session, offer);
        sctpPort = port;
        String size = RtcSdpTransport.one(media, "max-message-size");
        maxMessageSize = size == null ? DEFAULT_MESSAGE_SIZE : number(size, "max-message-size");
    }

    /** Selects a supported, non-rejected UDP data channel section. / 지원 대상으로 거부되지 않은 UDP 데이터 채널 섹션을 고른다.
     * @param description offer or answer SDP / 제안 또는 응답 SDP
     * @param offer whether this is an initial offer / 최초 제안인지 여부
     * @return active data parameters, or null if no matching section exists / 활성 데이터 매개변수. 해당 섹션이 없으면 null
     * @throws IllegalArgumentException for malformed negotiation attributes / 협상 속성이 잘못됐을 때 */
    public static RtcDataSdp read(SdpDescription description, boolean offer) {
        List<SdpDescription.Media> sections = description.getMedia();
        for (int index = 0; index < sections.size(); index++) { // 협상할 수 있는 첫 독립 UDP 데이터 섹션을 고른다.
            SdpDescription.Media media = sections.get(index);
            if (media.getPort() != 0 && "application".equals(media.getKind()) && UDP_PROFILE.equals(media.getProtocol())
                    && media.getFormats().size() == 1 && DATA_FORMAT.equals(media.getFormats().get(0))) {
                BigInteger port = number(RtcSdpTransport.one(media, "sctp-port"), "sctp-port");
                if (port.signum() == 0) { // SCTP 포트 0도 연결을 거부한다.
                    continue;
                }
                if (port.bitLength() > 16) {
                    throw new IllegalArgumentException("Invalid SCTP port");
                }
                return new RtcDataSdp(index, media, description.getSession(), port.intValue(), offer);
            }
        }
        return null;
    }

    /** Returns the index of the selected section. / 선택한 섹션의 위치를 반환한다.
     * @return zero-based media section index / 0부터 시작하는 미디어 섹션 위치 */
    public int getMediaIndex() {
        return mediaIndex;
    }

    /** Returns the section identifier used in candidate signaling. / 후보 시그널링에서 쓰는 섹션 식별자를 반환한다.
     * @return media identifier / 미디어 식별자 */
    public String getMid() {
        return transport.mid;
    }

    /** Returns the ICE username fragment. / ICE 사용자 이름 조각을 반환한다.
     * @return username fragment / 사용자 이름 조각 */
    public String getUsernameFragment() {
        return transport.usernameFragment;
    }

    /** Returns the ICE short-term password. / ICE 단기 비밀번호를 반환한다.
     * @return ICE password / ICE 비밀번호 */
    public String getPassword() {
        return transport.password;
    }

    /** Returns the advertised DTLS setup role. / 알린 DTLS 설정 역할을 반환한다.
     * @return actpass, active or passive / actpass, active 또는 passive */
    public String getSetup() {
        return transport.setup;
    }

    /** Returns the DTLS session identifier supplied by the peer. / 피어가 제공한 DTLS 세션 식별자를 반환한다.
     * @return explicit identifier or null / 명시한 식별자 또는 null */
    public String getTlsId() {
        return transport.tlsId;
    }

    /** Returns independent copies of the allowed certificate fingerprints. / 허용 인증서 지문의 독립 복사본을 반환한다.
     * @return SHA-256 digests in SDP order / SDP 순서의 SHA-256 다이제스트 */
    public byte[][] getFingerprints() {
        return transport.getFingerprints();
    }

    /** Returns the SCTP association's port. / SCTP 연결 포트를 반환한다.
     * @return SCTP port / SCTP 포트 */
    public int getSctpPort() {
        return sctpPort;
    }

    /** Returns the peer's advertised receive limit. / 피어가 알린 수신 한도를 반환한다.
     * @return maximum message size or zero / 최대 메시지 크기 또는 0 */
    public BigInteger getMaxMessageSize() {
        return maxMessageSize;
    }

    /** Returns candidates carried in the selected media description. / 선택한 미디어 설명의 후보를 반환한다.
     * @return immutable list in declaration order / 선언 순서로 된 불변 목록 */
    public List<IceCandidate> getCandidates() {
        return transport.candidates;
    }

    /** Reports whether this description marked the candidate list complete. / 설명이 후보 목록 완료를 표시했는지 알려 준다.
     * @return true for the media-level end-of-candidates flag / 미디어 범위의 end-of-candidates 플래그가 있으면 true */
    public boolean hasEndOfCandidates() {
        return transport.endOfCandidates;
    }

    /** Parses an unsigned decimal attribute with no locale-specific digits. / 지역별 숫자 없이 부호 없는 10진 속성을 읽는다.
     * @param value attribute value / 속성 값
     * @param name attribute name / 속성 이름
     * @return nonnegative integer / 음수가 아닌 정수 */
    private static BigInteger number(String value, String name) {
        if (value == null || value.length() == 0) {
            throw new IllegalArgumentException("Missing SDP attribute " + name);
        }
        for (int i = 0; i < value.length(); i++) { // 빈 값·부호·공백과 ASCII 바깥 숫자를 거부한다.
            if (value.charAt(i) < '0' || value.charAt(i) > '9') {
                throw new IllegalArgumentException("Invalid number for " + name);
            }
        }
        return new BigInteger(value);
    }

}
