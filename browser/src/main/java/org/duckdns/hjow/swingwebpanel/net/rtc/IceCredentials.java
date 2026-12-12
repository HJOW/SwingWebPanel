package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.nio.charset.Charset;
import java.security.SecureRandom;

/** An ICE generation's username fragment and short-term password. / 한 ICE 세대의 사용자 이름 조각과 단기 비밀번호. */
public final class IceCredentials {
    /** Characters accepted in RFC 8839 ICE credentials. / RFC 8839 ICE 인증 정보에 허용된 문자. */
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    /** The generated username uses 48 bits of randomness. / 생성한 사용자 이름은 무작위 비트 48개를 사용한다. */
    private static final int USERNAME_LENGTH = 8;
    /** The generated password uses 144 bits of randomness. / 생성한 비밀번호는 무작위 비트 144개를 사용한다. */
    private static final int PASSWORD_LENGTH = 24;
    /** The validated credential alphabet is ASCII. / 검증된 인증 정보의 문자 집합은 ASCII다. */
    static final Charset ASCII = Charset.forName("US-ASCII");

    /** Username fragment advertised to the peer. / 피어에 알리는 사용자 이름 조각. */
    private final String usernameFragment;
    /** Password advertised as the short-term credential. / 단기 인증 정보로 알리는 비밀번호. */
    private final String password;

    /** Captures validated credentials locally generated or received from signaling. / 로컬에서 생성하거나 시그널링으로 받은 검증된 인증 정보를 확보한다.
     * @param usernameFragment ICE ufrag / ICE 사용자 이름 조각
     * @param password ICE password / ICE 비밀번호 */
    public IceCredentials(String usernameFragment, String password) {
        this.usernameFragment = RtcSdpTransport.iceText(usernameFragment, 4, "ice-ufrag");
        this.password = RtcSdpTransport.iceText(password, 22, "ice-pwd");
    }

    /** Generates unpredictable credentials for new negotiation. / 새 협상을 위해 예측하기 어려운 인증 정보를 생성한다.
     * @param random cryptographically secure randomness / 암호학적으로 안전한 난수원
     * @return the generated credentials / 생성한 인증 정보 */
    public static IceCredentials generate(SecureRandom random) {
        return new IceCredentials(randomText(random, USERNAME_LENGTH), randomText(random, PASSWORD_LENGTH));
    }

    /** Returns the SDP username fragment. / SDP 사용자 이름 조각을 반환한다.
     * @return local or remote username fragment / 로컬 또는 원격 사용자 이름 조각 */
    public String getUsernameFragment() {
        return usernameFragment;
    }

    /** Returns the SDP password for short-term STUN authentication. / STUN 단기 인증의 SDP 비밀번호를 반환한다.
     * @return local or remote password / 로컬 또는 원격 비밀번호 */
    public String getPassword() {
        return password;
    }

    /** Converts the ICE password to the negotiated STUN key bytes. / ICE 비밀번호를 협상한 STUN 키 바이트로 변환한다.
     * @return independent ASCII key bytes / 독립된 ASCII 키 바이트 */
    byte[] key() {
        return password.getBytes(ASCII);
    }

    /** Generates a string using six independent bits per character. / 각 문자에 독립 비트 6개를 사용해 문자열을 생성한다.
     * @param random secure random source / 안전한 난수원
     * @param count desired length / 요청 길이
     * @return string in the ICE alphabet / ICE 문자 집합의 문자열 */
    static String randomText(SecureRandom random, int count) {
        byte[] seeds = new byte[count];
        random.nextBytes(seeds);
        StringBuilder result = new StringBuilder(count);
        for (byte seed : seeds) { // 64개 문자에 균일하게 대응하는 하위 6비트를 선택한다.
            result.append(ALPHABET.charAt(seed & 0x3f));
        }
        return result.toString();
    }
}
