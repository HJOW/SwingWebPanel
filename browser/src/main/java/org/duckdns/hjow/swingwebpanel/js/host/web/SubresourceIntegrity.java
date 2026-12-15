package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;

/** Parses and checks Subresource Integrity metadata shared by Fetch and preload consumers.
 * Fetch와 선행 응답 소비자가 공유하는 하위 리소스 무결성 메타데이터를 해석하고 검사한다. */
public final class SubresourceIntegrity {
    /** Supported metadata algorithm names from weakest to strongest. / 약한 순서부터 강한 순서까지 지원 메타데이터 알고리즘 이름. */
    private static final String[] HASH_ALGORITHMS = { "sha256", "sha384", "sha512" };
    /** Corresponding standard JRE digest names. / 대응하는 표준 JRE 다이제스트 이름. */
    private static final String[] DIGEST_ALGORITHMS = { "SHA-256", "SHA-384", "SHA-512" };
    /** Shared immutable result of an absent attribute. / 속성이 없을 때 공유하는 불변 결과. */
    private static final SubresourceIntegrity EMPTY = new SubresourceIntegrity(Collections.<String>emptySet());
    /** Ordered set of recognized algorithm and hash expressions. / 인식한 알고리즘 및 해시 식의 정렬 집합. */
    private final Set<String> expressions;

    /** Stores privately owned parsed expressions. / 독립적으로 파싱한 식을 보관한다.
     * @param expressions parsed algorithm and digest set / 파싱한 알고리즘 및 다이제스트 집합 */
    private SubresourceIntegrity(Set<String> expressions) {
        this.expressions = expressions;
    }

    /** Parses recognized hashes without considering options after the first question mark.
     * 첫 물음표 이후의 옵션을 제외하고 인식되는 해시를 파싱한다.
     * @param metadata serialized integrity attribute / 직렬화한 무결성 속성
     * @return parsed metadata / 파싱한 메타데이터 */
    public static SubresourceIntegrity parse(String metadata) {
        if (metadata == null || metadata.length() == 0) {
            return EMPTY;
        }
        Set<String> values = new TreeSet<String>();
        // HTML 공백으로 나누고 지원하는 해시 알고리즘을 사용한 표현식만 남긴다.
        for (String token : metadata.split("[ \t\f\r\n]+")) {
            int options = token.indexOf('?');
            String expression = options < 0 ? token : token.substring(0, options);
            int separator = expression.indexOf('-');
            String algorithm = separator < 0 ? expression : expression.substring(0, separator);
            if (strength(algorithm) >= 0) {
                values.add(separator < 0 ? expression + "-" : expression);
            }
        }
        return values.isEmpty() ? EMPTY : new SubresourceIntegrity(values);
    }

    /** Tells whether the attribute names any supported hash algorithm. / 속성이 지원되는 해시 알고리즘을 하나라도 지정했는지 알려 준다.
     * @return true when a hash must match / 해시가 일치해야 하면 true */
    public boolean hasMetadata() {
        return !expressions.isEmpty();
    }

    /** Tells whether all recognized integrity hashes also occur in the CSP source list.
     * 인식한 무결성 해시가 CSP 소스 목록에도 모두 있는지 알려 준다.
     * @param sources CSP source expressions with their quotes / 따옴표를 붙인 CSP 소스 식
     * @return true if the metadata is nonempty and is covered / 메타데이터가 있고 목록에 모두 들었으면 true */
    public boolean matchesPolicyHashes(Collection<String> sources) {
        if (expressions.isEmpty()) {
            return false;
        }
        Set<String> hashes = new TreeSet<String>();
        // 인용한 CSP 해시의 알고리즘만 소문자로 비교하고 Base64 문자열의 대소문자는 유지한다.
        for (String source : sources) {
            int dash = source.indexOf('-');
            if (source.startsWith("'") && source.endsWith("'") && dash > 1 && dash < source.length() - 2) {
                String algorithm = source.substring(1, dash).toLowerCase(Locale.ENGLISH);
                String value = source.substring(dash + 1, source.length() - 1);
                if (strength(algorithm) >= 0 && value.matches("[A-Za-z0-9+/_-]+={0,2}")) {
                    hashes.add(algorithm + "-" + value);
                }
            }
        }
        return hashes.containsAll(expressions);
    }

    /** Computes a CSP inline digest over the UTF-8 source with padded Base64 encoding.
     * UTF-8 원문의 인라인 CSP 다이제스트를 패딩한 Base64로 계산한다.
     * @param algorithm lowercase CSP hash algorithm / 소문자 CSP 해시 알고리즘
     * @param source the inline text / 인라인 텍스트
     * @return encoded digest or null when the algorithm is unavailable / 인코딩한 다이제스트. 알고리즘이 없으면 null */
    public static String inlineDigest(String algorithm, String source) {
        int rank = strength(algorithm);
        if (rank < 0) {
            return null;
        }
        try {
            return Encodings.base64Encode(MessageDigest.getInstance(DIGEST_ALGORITHMS[rank]).digest(Encodings.utf8(source)));
        } catch (NoSuchAlgorithmException unavailable) {
            return null;
        }
    }

    /** Matches an existing preload when this consumer has no metadata or the parsed sets are equal.
     * 소비자 메타데이터가 없거나 파싱한 집합이 같으면 기존 선행 응답과 일치한다.
     * @param existing metadata of the existing preload / 기존 선행 응답의 메타데이터
     * @return true if the consumer may take the preload / 소비자가 선행 응답을 가져갈 수 있으면 true */
    public boolean permitsPreload(SubresourceIntegrity existing) {
        return expressions.isEmpty() || expressions.equals(existing.expressions);
    }

    /** Returns an unambiguous identifier for declaration deduplication, ignoring order and unknown options.
     * 순서와 알 수 없는 옵션을 제외하고 선언 중복 제거에 쓸 식별자를 반환한다.
     * @return stable identifier / 안정된 식별자 */
    public String identifier() {
        StringBuilder result = new StringBuilder();
        // 값의 길이도 기록해 잘못된 해시의 구분 문자가 다음 값과 섞이지 않도록 한다.
        for (String expression : expressions) {
            result.append(expression.length()).append(':').append(expression);
        }
        return result.toString();
    }

    /** Checks the body against any declared digest of the strongest supported algorithm.
     * 가장 강한 지원 알고리즘으로 선언한 다이제스트 중 하나에 본문이 일치하는지 확인한다.
     * @param body response body / 응답 본문
     * @return true when the body matches or no algorithm was specified / 본문이 일치하거나 알고리즘을 지정하지 않았으면 true */
    public boolean matches(byte[] body) {
        int strongest = -1;
        // 선언된 알고리즘 중 가장 강한 값을 결정한다.
        for (String expression : expressions) {
            strongest = Math.max(strongest, strength(expression.substring(0, expression.indexOf('-'))));
        }
        if (strongest < 0) {
            return true;
        }
        byte[] actual;
        try {
            actual = MessageDigest.getInstance(DIGEST_ALGORITHMS[strongest]).digest(body);
        } catch (NoSuchAlgorithmException unavailable) {
            return false;
        }
        String prefix = HASH_ALGORITHMS[strongest] + "-";
        // 가장 강한 알고리즘을 사용한 각 후보를 검사한다.
        for (String expression : expressions) {
            if (expression.startsWith(prefix)) {
                byte[] expected = Encodings.base64Decode(expression.substring(prefix.length()));
                if (expected != null && MessageDigest.isEqual(actual, expected)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Checks a response whose CORS result has already been validated by the consumer.
     * 소비자가 CORS 결과를 확인한 응답의 본문을 검증한다.
     * @param response fetched response / 가져온 응답
     * @param origin initiating origin / 시작 오리진
     * @param corsGranted true when the request had a successful CORS mode / CORS 모드 요청이 허가되었으면 true
     * @return true for a matching response or absent recognized metadata / 응답이 일치하거나 인식한 메타데이터가 없으면 true */
    public boolean matchesResponse(ResourceResponse response, Origin origin, boolean corsGranted) {
        if (!hasMetadata()) {
            return true;
        }
        Origin source = Origin.of(response.getFinalUrl());
        boolean readable = corsGranted || response.getBlobUrlEntry() != null || source.isDataDocument() || origin.isSameOrigin(source);
        return readable && matches(response.getBody());
    }

    /** Returns the priority of a supported algorithm. / 지원되는 알고리즘의 순위를 반환한다.
     * @param name metadata algorithm name / 메타데이터의 알고리즘 이름
     * @return rank or -1 if unsupported / 순위. 지원하지 않으면 -1 */
    private static int strength(String name) {
        // 표에 있는 알고리즘의 위치가 상대적 강도이다.
        for (int i = 0; i < HASH_ALGORITHMS.length; i++) {
            if (HASH_ALGORITHMS[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }
}
