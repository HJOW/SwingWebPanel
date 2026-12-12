package org.duckdns.hjow.swingwebpanel;

import java.net.IDN;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Immutable policy for deciding which documents may run JavaScript.
 * 문서별 JavaScript 실행을 결정하는 불변 정책이다. SwingWebPanel에 설정해 사용한다. */
public final class ScriptExecutionPolicy {
    /** The JavaScript execution modes used by the browser. / 브라우저의 JavaScript 실행 모드. */
    public enum Mode {
        /** Use the normal JavaScript setting. / 일반 JavaScript 설정을 따른다. */
        DEFAULT,
        /** Prevent scripts on every document. / 모든 문서에서 스크립트 실행을 차단한다. */
        BLOCK_ALL,
        /** Permit scripts only on the listed hosts. / 목록에 있는 호스트에서만 스크립트 실행을 허용한다. */
        ALLOW_LIST
    }

    /** Normal scripting behavior with an empty allow list. / 허용 목록이 비어 있는 기본 스크립트 동작. */
    public static final ScriptExecutionPolicy DEFAULT = new ScriptExecutionPolicy(Mode.DEFAULT, Collections.<String>emptyList());
    /** Selected execution mode. / 선택한 실행 모드. */
    private final Mode mode;
    /** Immutable normalized host list in the supplied order. / 입력 순서로 정규화한 불변 호스트 목록. */
    private final List<String> allowedHosts;
    /** Index of normalized host names and IP addresses. / 정규화한 호스트 이름과 IP 주소의 인덱스. */
    private final Set<String> allowedHostIndex;

    /** Creates a policy with a defensive copy of the exact hosts.
     * 정확한 호스트 일치에 사용할 목록을 복사해 정책을 만든다.
     * @param mode selected execution mode / 선택한 실행 모드
     * @param hosts domain names or IPv4/IPv6 literals / 도메인 이름 또는 IPv4·IPv6 리터럴
     * @throws IllegalArgumentException for null or invalid hosts / null 또는 잘못된 호스트를 전달했을 때 */
    public ScriptExecutionPolicy(Mode mode, Collection<String> hosts) {
        if (mode == null || hosts == null) {
            throw new IllegalArgumentException("Script execution mode and hosts are required");
        }
        Set<String> normalized = new LinkedHashSet<String>();
        // 목록을 복사하는 동안 모든 항목을 검사하고 중복을 제거한다.
        for (String host : hosts) {
            normalized.add(normalizeHost(host));
        }
        this.mode = mode;
        this.allowedHostIndex = Collections.unmodifiableSet(normalized);
        this.allowedHosts = Collections.unmodifiableList(new ArrayList<String>(normalized));
    }

    /** Gets the selected mode. / 선택한 모드를 반환한다.
     * @return script execution mode / 스크립트 실행 모드 */
    public Mode getMode() {
        return mode;
    }

    /** Gets the immutable normalized hosts. / 정규화한 불변 호스트 목록을 반환한다.
     * @return exact domains and IP literals / 정확하게 일치시킬 도메인과 IP 리터럴 */
    public List<String> getAllowedHosts() {
        return allowedHosts;
    }

    /** Checks a final document address or an inherited origin address.
     * 문서의 최종 주소나 물려받은 오리진 주소를 검사한다.
     * @param address actual document or inherited origin URL / 실제 문서 또는 상속 오리진의 URL
     * @return true when this policy permits scripts / 정책이 스크립트 실행을 허용하면 true */
    public boolean permits(String address) {
        if (mode != Mode.ALLOW_LIST) {
            return mode == Mode.DEFAULT;
        }
        try {
            String host = Origin.of(address).getHost();
            return host != null && host.length() != 0 && allowedHostIndex.contains(normalizeHost(UrlUtil.percentDecode(host)));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    /** Normalizes a single host without resolving domain names. / DNS 조회 없이 호스트 하나를 정규화한다.
     * @param value provided host / 제공된 호스트
     * @return normalized host key / 정규화한 호스트 키 */
    private static String normalizeHost(String value) {
        if (value == null || value.trim().length() == 0) {
            throw new IllegalArgumentException("Empty allowed host");
        }
        String host = value.trim();
        // 대괄호가 있는 IPv6과 대괄호가 없는 IPv6을 같은 형식으로 비교한다.
        if (host.startsWith("[") && host.endsWith("]")) {
            return normalizeIpv6(host.substring(1, host.length() - 1));
        }
        if (host.indexOf(':') >= 0) {
            return normalizeIpv6(host);
        }
        String domain = host.replace((char) 0x3002, '.').replace((char) 0xff0e, '.').replace((char) 0xff61, '.');
        if (domain.endsWith(".")) {
            domain = domain.substring(0, domain.length() - 1);
        }
        StringBuilder labels = new StringBuilder();
        // Java 6에서는 비ASCII 레이블을 먼저 IDN 변환한 다음 ASCII 결과에 호스트 문법을 적용한다.
        for (String label : domain.split("\\.", -1)) {
            String asciiLabel = IDN.toASCII(label);
            if (!asciiLabel.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?")) {
                throw new IllegalArgumentException("Invalid allowed host: " + value);
            }
            if (labels.length() != 0) {
                labels.append('.');
            }
            labels.append(asciiLabel);
        }
        String ascii = labels.toString().toLowerCase(Locale.ENGLISH);
        if (ascii.length() == 0 || ascii.length() > 253) {
            throw new IllegalArgumentException("Invalid allowed host: " + value);
        }
        return ascii.matches("[0-9.]+") ? normalizeIpv4(ascii) : ascii;
    }

    /** Validates the four decimal IPv4 octets. / IPv4의 네 십진수 옥텟을 검증한다.
     * @param host supplied IPv4 address / 입력한 IPv4 주소
     * @return address in dotted decimal / 점으로 구분한 십진수 주소 */
    private static String normalizeIpv4(String host) {
        String[] octets = host.split("\\.", -1);
        if (octets.length != 4) {
            throw new IllegalArgumentException("Invalid IPv4 address: " + host);
        }
        StringBuilder result = new StringBuilder();
        // 각 옥텟은 0~255 범위의 십진수로 비교한다.
        for (String octet : octets) {
            if (octet.length() == 0 || octet.length() > 3 || Integer.parseInt(octet) > 255) {
                throw new IllegalArgumentException("Invalid IPv4 address: " + host);
            }
            if (result.length() != 0) {
                result.append('.');
            }
            result.append(Integer.parseInt(octet));
        }
        return result.toString();
    }

    /** Converts a valid IPv6 literal to the JRE's canonical numeric representation.
     * 유효한 IPv6 리터럴을 JRE의 정규 숫자 형식으로 변환한다.
     * @param host supplied IPv6 literal without brackets / 대괄호를 제외한 IPv6 리터럴
     * @return canonical bracketed address / 대괄호를 씌운 정규 주소 */
    private static String normalizeIpv6(String host) {
        // 콜론을 포함한 숫자 리터럴로 제한해 이름 조회 경로로 진입하지 않는다.
        if (host.indexOf(':') < 0 || !host.matches("[0-9A-Fa-f:.]+")) {
            throw new IllegalArgumentException("Invalid IPv6 address: " + host);
        }
        try {
            InetAddress address = InetAddress.getByName(host);
            String normalized = address.getHostAddress();
            return "[" + (address instanceof Inet4Address ? "::ffff:" + normalized : normalized) + "]";
        } catch (UnknownHostException invalid) {
            throw new IllegalArgumentException("Invalid IPv6 address: " + host, invalid);
        }
    }
}
