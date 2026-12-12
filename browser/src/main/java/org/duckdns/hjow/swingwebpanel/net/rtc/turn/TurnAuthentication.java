package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.Attribute;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;

/** Holds long-term STUN credentials and the active challenge for one TURN server. / TURN 서버 하나의 장기 STUN 자격 증명과 현재 도전을 보관한다. */
final class TurnAuthentication {
    /** RFC 8489 username attribute. / RFC 8489 사용자 이름 속성. */
    static final int USERNAME = 0x0006;
    /** STUN code on an unsuccessful response. / 실패 응답의 STUN 코드 속성. */
    static final int ERROR_CODE = 0x0009;
    /** Authentication realm in a challenge or request. / 도전 또는 요청의 인증 영역 속성. */
    static final int REALM = 0x0014;
    /** Opaque server nonce. / 서버의 불투명 nonce 속성. */
    static final int NONCE = 0x0015;
    /** Chosen password key algorithm in a request. / 요청에서 고른 비밀번호 키 알고리즘 속성. */
    private static final int PASSWORD_ALGORITHM = 0x001d;
    /** Anonymous SHA-256 identity sent when the server requires it. / 서버가 요구할 때 쓰는 익명 SHA-256 식별 속성. */
    private static final int USERHASH = 0x001e;
    /** Offered password key algorithms. / 제시된 비밀번호 키 알고리즘 목록 속성. */
    static final int PASSWORD_ALGORITHMS = 0x8002;
    /** The password algorithm identifier for legacy interoperability. / 기존 서버 호환용 비밀번호 알고리즘 식별자. */
    private static final int MD5 = 1;
    /** The password algorithm identifier for SHA-256. / SHA-256 비밀번호 알고리즘 식별자. */
    private static final int SHA256 = 2;
    /** Error indicating the server needs credentials. / 서버가 자격 증명을 요구하는 오류. */
    static final int UNAUTHENTICATED = 401;
    /** Error indicating the nonce must be renewed. / nonce를 갱신해야 한다는 오류. */
    static final int STALE_NONCE = 438;
    /** Mask for the password-algorithm flag in the first base64 symbol. / 첫 base64 문자에서 비밀번호 알고리즘 플래그의 마스크. */
    private static final int ALGORITHMS_FLAG = 0x20;
    /** Mask for the anonymity flag in the first base64 symbol. / 첫 base64 문자에서 익명 플래그의 마스크. */
    private static final int ANONYMITY_FLAG = 0x10;
    /** UTF-8 used for STUN string attributes and the derived key. / STUN 문자열 속성과 키 파생에 쓰는 UTF-8. */
    private static final Charset UTF8 = Charset.forName("UTF-8");
    /** Modern nonce cookie prefix before the four base64 symbols. / 네 base64 문자 앞의 현대 nonce 쿠키 접두사. */
    private static final String NONCE_COOKIE = "obMatJos2";
    /** Strict alphabet for the encoded nonce security feature bits. / nonce 보안 기능 비트 인코딩용 엄격한 문자 집합. */
    private static final String BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

    /** User identity supplied for this server. / 이 서버에 제공한 사용자 식별자. */
    private final String username;
    /** Secret supplied for deriving this server's long-term key. / 이 서버의 장기 키를 파생하는 비밀. */
    private final String password;
    /** Server challenge realm. / 서버 도전의 인증 영역. */
    private String realm;
    /** Most recent usable nonce from the server. / 서버에서 받은 가장 최근의 사용 가능한 nonce. */
    private byte[] nonce;
    /** Exact copy of offered algorithms or null for a legacy server. / 제시된 알고리즘 원문 복사본. 기존 서버이면 null. */
    private byte[] algorithms;
    /** Password digest algorithm chosen from the server list. / 서버 목록에서 고른 비밀번호 다이제스트 알고리즘. */
    private int selected;
    /** Whether to send USERHASH in place of USERNAME. / USERNAME 대신 USERHASH를 보낼지 여부. */
    private boolean anonymous;
    /** Derived HMAC key for the active realm and algorithm. / 활성 인증 영역과 알고리즘에서 파생한 HMAC 키. */
    private byte[] key;

    /** Initializes credentials for an initial unauthenticated exchange. / 첫 미인증 교환을 위한 자격 증명을 초기화한다.
     * @param username configured printable user name / 설정한 출력 가능한 사용자 이름
     * @param password configured printable password / 설정한 출력 가능한 비밀번호 */
    TurnAuthentication(String username, String password) {
        this.username = printable(username, 508);
        this.password = printable(password, 1024);
    }

    /** Encodes the first anonymous request or adds the current authentication fields. / 첫 미인증 요청을 인코딩하거나 현재 인증 속성을 추가한다.
     * @param request unsigned TURN request builder / 서명 없는 TURN 요청 작성기
     * @return complete STUN datagram / 완전한 STUN 데이터그램 */
    byte[] encode(StunMessage.Builder request) {
        if (key == null) {
            return request.encode();
        }
        if (anonymous) {
            request.add(USERHASH, digest("SHA-256", username + ":" + realm));
        } else {
            request.add(USERNAME, username.getBytes(UTF8));
        }
        request.add(REALM, realm.getBytes(UTF8)).add(NONCE, nonce);
        if (algorithms != null) {
            request.add(PASSWORD_ALGORITHMS, algorithms).add(PASSWORD_ALGORITHM,
                    ByteBuffer.allocate(4).putShort((short) selected).putShort((short) 0).array());
            return StunIntegrity.encodeSha256(request, key, true);
        }
        return StunIntegrity.encode(request, key, true);
    }

    /** Tests whether the expected authenticated response covers this transaction. / 예상한 인증 응답이 이 트랜잭션을 보호하는지 검사한다.
     * @param response received STUN message from the expected transaction / 예상 트랜잭션에서 받은 STUN 메시지
     * @return true if response integrity and any fingerprint match / 응답 무결성과 지문이 맞으면 true */
    boolean verify(StunMessage response) {
        return key != null && fingerprintMatches(response) && (algorithms == null
                ? StunIntegrity.verifyIntegrity(response, key) : StunIntegrity.verifySha256(response, key));
    }

    /** Returns a value that precedes the verified HMAC on one response. / 응답 하나에서 검증한 HMAC에 앞서는 값을 반환한다.
     * @param response previously verified response / 이미 검증한 응답
     * @param type requested attribute type / 요청 속성 유형
     * @return the covered attribute or null / 무결성이 보호한 속성. 없으면 null */
    Attribute covered(StunMessage response, int type) {
        return algorithms == null ? StunIntegrity.authenticatedAttribute(response, type)
                : StunIntegrity.authenticatedSha256Attribute(response, type);
    }

    /** Accepts an initial challenge or a fresh nonce after verifying source and transaction externally. / 외부에서 출처와 트랜잭션을 확인한 뒤 첫 도전 또는 새 nonce를 받아들인다.
     * @param response matched TURN error response / 일치한 TURN 오류 응답
     * @return true when a new transaction can use the supplied challenge / 제공한 도전으로 새 트랜잭션을 시작할 수 있으면 true */
    boolean challenge(StunMessage response) {
        try {
            int status = errorCode(unique(response, ERROR_CODE));
            if (response.getMessageClass() != MessageClass.ERROR_RESPONSE || !fingerprintMatches(response)
                    || (status != UNAUTHENTICATED && status != STALE_NONCE)
                    || (key == null ? status != UNAUTHENTICATED : status != STALE_NONCE)) {
                return false;
            }
            boolean signed = response.getAttribute(StunIntegrity.MESSAGE_INTEGRITY) != null
                    || response.getAttribute(StunIntegrity.MESSAGE_INTEGRITY_SHA256) != null;
            if (signed && (!verify(response) || covered(response, ERROR_CODE) == null)) {
                return false;
            }
            Attribute realmField = unique(response, REALM);
            Attribute nonceField = unique(response, NONCE);
            Attribute algorithmField = unique(response, PASSWORD_ALGORITHMS);
            if (realmField == null || nonceField == null || (signed && (covered(response, REALM) == null
                    || covered(response, NONCE) == null || (algorithmField != null && covered(response, PASSWORD_ALGORITHMS) == null)))) {
                return false;
            }
            byte[] nextNonce = nonceField.getValue();
            byte[] offered = algorithmField == null ? null : algorithmField.getValue();
            String nextRealm = printable(new String(realmField.getValue(), UTF8), 127);
            int features = nonceFeatures(printable(new String(nextNonce, UTF8), 127));
            if ((features & ALGORITHMS_FLAG) != 0 && offered == null) {
                return false;
            }
            boolean nextAnonymous = (features & ANONYMITY_FLAG) != 0;
            int nextSelected = offered == null ? MD5 : selection(offered);
            if (key != null && (!realm.equals(nextRealm) || Arrays.equals(nonce, nextNonce) || selected != nextSelected
                    || anonymous != nextAnonymous || !Arrays.equals(algorithms, offered))) {
                return false;
            }
            // 검증한 도전만 저장하고 인증 방식이 바뀌지 않는 nonce 갱신에서는 기존 키를 사용한다.
            if (key == null) {
                key = digest(nextSelected == SHA256 ? "SHA-256" : "MD5", username + ":" + nextRealm + ":" + password);
            }
            realm = nextRealm;
            nonce = nextNonce;
            algorithms = offered;
            selected = nextSelected;
            anonymous = nextAnonymous;
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    /** Reads the numeric RFC 8489 error status. / RFC 8489 숫자 오류 상태를 읽는다.
     * @param field ERROR-CODE attribute, if present / ERROR-CODE 속성. 없으면 null
     * @return error status or zero if malformed or absent / 오류 상태. 잘못됐거나 없으면 0 */
    static int errorCode(Attribute field) {
        if (field == null) {
            return 0;
        }
        byte[] bytes = field.getValue();
        if (bytes.length < 4 || (bytes[2] & 7) < 3 || (bytes[2] & 7) > 6 || (bytes[3] & 0xff) > 99) {
            return 0;
        }
        return (bytes[2] & 7) * 100 + (bytes[3] & 0xff);
    }

    /** Finds an unambiguous challenge field. / 모호하지 않은 도전 속성을 찾는다.
     * @param response decoded server message / 해석한 서버 메시지
     * @param type requested attribute type / 요청 속성 유형
     * @return single field or null / 속성 하나. 없으면 null
     * @throws IllegalArgumentException if there are duplicates / 중복이면 */
    private static Attribute unique(StunMessage response, int type) {
        Attribute found = null;
        for (Attribute field : response.getAttributes()) { // 중복 도전 필드는 해석하지 않는다.
            if (field.getType() == type) {
                if (found != null) {
                    throw new IllegalArgumentException("Duplicate TURN challenge attribute");
                }
                found = field;
            }
        }
        return found;
    }

    /** Finds the first supported key algorithm and validates the entire advertisement. / 전체 알고리즘 목록을 검사하고 처음 지원하는 키 알고리즘을 선택한다.
     * @param offered full encoded algorithm list / 인코딩한 전체 알고리즘 목록
     * @return supported key algorithm number / 지원 키 알고리즘 번호 */
    private static int selection(byte[] offered) {
        ByteBuffer data = ByteBuffer.wrap(offered);
        int selection = 0;
        while (data.remaining() >= 4) { // 지원하지 않는 항목의 매개변수와 패딩도 정확히 건너뛴다.
            int id = data.getShort() & 0xffff;
            int length = data.getShort() & 0xffff;
            int padded = (length + 3) & ~3;
            if (padded > data.remaining()) {
                throw new IllegalArgumentException("Truncated TURN password algorithm");
            }
            if (selection == 0 && length == 0 && (id == SHA256 || id == MD5)) {
                selection = id;
            }
            data.position(data.position() + padded);
        }
        if (data.hasRemaining() || selection == 0) {
            throw new IllegalArgumentException("Unsupported TURN password algorithms");
        }
        return selection;
    }

    /** Reads the nonce feature flags and validates all four encoded symbols. / nonce 기능 플래그를 읽고 네 인코딩 문자를 검사한다.
     * @param value received nonce text / 수신 nonce 문자열
     * @return first base64 symbol value or zero for a legacy nonce / 첫 base64 문자 값. 기존 nonce이면 0 */
    private static int nonceFeatures(String value) {
        if (!value.startsWith(NONCE_COOKIE)) {
            return 0;
        }
        int first = NONCE_COOKIE.length();
        if (value.length() < first + 4) {
            throw new IllegalArgumentException("Truncated TURN nonce cookie");
        }
        for (int i = first; i < first + 4; i++) { // 쿠키의 보안 기능을 나타내는 고정 길이 Base64를 검사한다.
            if (BASE64.indexOf(value.charAt(i)) < 0) {
                throw new IllegalArgumentException("Invalid TURN nonce cookie");
            }
        }
        return BASE64.indexOf(value.charAt(first));
    }

    /** Checks the optional datagram fingerprint. / 선택 데이터그램 지문을 확인한다.
     * @param response recently parsed message / 방금 해석한 메시지
     * @return true if the fingerprint is absent or valid / 지문이 없거나 유효하면 true */
    private static boolean fingerprintMatches(StunMessage response) {
        return response.getAttribute(StunIntegrity.FINGERPRINT) == null || StunIntegrity.verifyFingerprint(response);
    }

    /** Reads the printable ASCII subset of the credential profile. / 자격 증명 프로파일의 출력 가능한 ASCII 부분을 검사한다.
     * @param text credential or challenge text / 자격 증명 또는 도전 텍스트
     * @param maximum maximum number of ASCII characters / 최대 ASCII 문자 수
     * @return original text when valid / 유효하면 원래 텍스트 */
    private static String printable(String text, int maximum) {
        if (text == null || text.length() == 0 || text.length() > maximum) {
            throw new IllegalArgumentException("Invalid TURN text length");
        }
        for (int i = 0; i < text.length(); i++) { // 제어 문자와 이 단계에서 지원하지 않는 문자 범위를 거부한다.
            if (text.charAt(i) < 0x20 || text.charAt(i) > 0x7e) {
                throw new IllegalArgumentException("Invalid TURN credential or challenge text");
            }
        }
        return text;
    }

    /** Derives a STUN key or user hash in the selected digest algorithm. / 선택한 다이제스트 알고리즘으로 STUN 키 또는 사용자 해시를 파생한다.
     * @param algorithm digest service name / 다이제스트 서비스 이름
     * @param value normalized fields separated by colons / 콜론으로 구분한 정규화 필드
     * @return independent digest bytes / 독립 다이제스트 바이트 */
    private static byte[] digest(String algorithm, String value) {
        try {
            return MessageDigest.getInstance(algorithm).digest(value.getBytes(UTF8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Required TURN digest algorithm unavailable", e);
        }
    }
}
