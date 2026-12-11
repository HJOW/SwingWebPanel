package org.duckdns.hjow.swingwebpanel.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.css.media.MediaEnvironment;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoders;
import org.duckdns.hjow.swingwebpanel.render.ImageResource;

/** Selects icons for one top-level document on its document queue. / 문서 큐에서 최상위 문서 하나의 아이콘을 고른다. */
final class PageLinkIcons {
    /** Raw pixel edge of the host icon slot. / 호스트 아이콘 자리의 원시 픽셀 변 길이. */
    static final int EDGE = 16;
    /** Score penalty when a declared bitmap would require enlargement. / 선언한 비트맵을 확대해야 할 때의 점수 가산값. */
    private static final long ENLARGE = 2L * Integer.MAX_VALUE + 2;
    /** Score when none of the declared sizes is valid. / 유효한 선언 크기가 없을 때의 점수. */
    private static final long UNKNOWN = Long.MAX_VALUE;
    /** DOM version used in the previous collection. / 이전에 수집한 DOM 버전. */
    private long version = -1;
    /** Viewport width used for the previous media query evaluation. / 이전 미디어 질의가 평가한 뷰포트 폭. */
    private int width;
    /** Viewport height used for the previous media query evaluation. / 이전 미디어 질의가 평가한 뷰포트 높이. */
    private int height;
    /** Base URL used in the previous collection. / 이전에 수집할 때 쓴 기준 URL. */
    private String base;
    /** Candidates in preference order. / 선호 순서의 후보. */
    private List<Candidate> candidates = Collections.emptyList();

    /** Creates the selector with no running work. / 진행 중인 작업 없이 선택기를 만든다. */
    PageLinkIcons() {
    }

    /** Reads the best candidate using the shared image request cache. / 공유 이미지 요청 캐시로 최상의 후보를 읽는다.
     * @param document current DOM / 현재 DOM
     * @param resources page image cache / 페이지 이미지 캐시
     * @param viewportWidth current viewport width / 현재 뷰포트 폭
     * @param viewportHeight current viewport height / 현재 뷰포트 높이
     * @return a decoded candidate, or null while pending or absent / 디코딩한 후보. 요청 중이거나 없으면 null */
    DecodedImage select(Document document, PageResources resources, int viewportWidth, int viewportHeight) {
        String documentBase = document.getBaseUri();
        long now = document.getMutationVersion();
        // 같은 DOM과 미디어 조건이면 이미 고른 후보 목록을 재사용한다.
        if (version != now || width != viewportWidth || height != viewportHeight
                || (base == null ? documentBase != null : !base.equals(documentBase))) {
            version = now;
            width = viewportWidth;
            height = viewportHeight;
            base = documentBase;
            candidates = collect(document);
        }
        // 이미 실패한 후보만 건너뛴다. 완료 통지가 다음 뷰 갱신을 예약한다.
        for (Candidate candidate : candidates) {
            ImageResource image = resources.getImage(candidate.address);
            if (image.getState() != ImageResource.State.FAILED) {
                return image.getImage();
            }
        }
        return null;
    }

    /** Collects supported candidates, using the last link to break a tie. / 지원 후보를 모으고 동점이면 마지막 링크를 고른다.
     * @param document owning DOM / 소유 DOM
     * @return sorted candidates / 정렬한 후보 */
    private List<Candidate> collect(Document document) {
        List<Candidate> result = new ArrayList<Candidate>();
        MediaEnvironment environment = new MediaEnvironment(width, height);
        environment.setScripting(document.isScriptingEnabled());
        // 실제 문서 트리 안의 HTML link만 확인한다. 템플릿 내용은 별도 프래그먼트에 있다.
        for (Element link : document.getElementsByTagNameNS(Namespaces.HTML, "link").toList()) {
            if (!ExternalLink.hasRelation(link, "icon") || !ExternalLink.matchesMedia(link, environment)) {
                continue;
            }
            String type = link.getAttribute("type");
            if (type != null && type.trim().length() != 0 && !ImageDecoders.isSupportedMime(type)) {
                continue;
            }
            String address = ExternalLink.address(link, base);
            if (address != null) {
                result.add(new Candidate(address, score(link.getAttribute("sizes")), result.size()));
            }
        }
        Collections.sort(result);
        return result;
    }

    /** Ranks exact, scalable, downscaled, enlarged and undeclared sizes in that order. / 정확한 크기, 벡터, 축소, 확대, 미지정 순으로 점수를 매긴다.
     * @param sizes advisory sizes attribute / 참고할 sizes 속성
     * @return lower for closer sizes / 알맞을수록 낮은 점수 */
    private static long score(String sizes) {
        long best = UNKNOWN;
        // 각각의 유효한 크기 중 가장 낮은 점수를 쓴다.
        for (String token : ExternalLink.tokens(sizes)) {
            if ("any".equalsIgnoreCase(token)) {
                best = Math.min(best, 1);
                continue;
            }
            int x = Math.max(token.indexOf('x'), token.indexOf('X'));
            if (x <= 0 || x == token.length() - 1) {
                continue;
            }
            int w = dimension(token, 0, x);
            int h = dimension(token, x + 1, token.length());
            if (w > 0 && h > 0) {
                long distance = (long) Math.abs(w - EDGE) + Math.abs(h - EDGE);
                long penalty = w < EDGE || h < EDGE ? ENLARGE : 2;
                best = Math.min(best, distance == 0 ? 0 : distance + penalty);
            }
        }
        return best;
    }

    /** Parses strictly positive ASCII dimensions, capping huge advisory values. / 양수 ASCII 치수를 파싱하며 너무 큰 참고 값은 제한한다.
     * @param token size token / 크기 토큰
     * @param start inclusive digit start / 첫 숫자 위치
     * @param end exclusive digit end / 마지막 숫자 다음 위치
     * @return dimension or zero for invalid syntax / 치수. 문법이 잘못되면 0 */
    private static int dimension(String token, int start, int end) {
        if (token.charAt(start) == '0') {
            return 0;
        }
        long size = 0;
        // 앞자리 0, 중복 X 및 숫자가 아닌 모든 문자를 거부한다.
        for (int i = start; i < end; i++) {
            char digit = token.charAt(i);
            if (digit < '0' || digit > '9') {
                return 0;
            }
            size = Math.min(Integer.MAX_VALUE, size * 10 + digit - '0');
        }
        return (int) size;
    }

    /** Ranked absolute address. / 순위를 매긴 절대 주소. */
    private static final class Candidate implements Comparable<Candidate> {
        /** Resolved icon resource. / 해석한 아이콘 리소스. */
        final String address;
        /** Suitability score, lower is preferred. / 낮을수록 나은 적합도 점수. */
        final long score;
        /** Relative tree order. / 상대 트리 순서. */
        final int position;

        /** Stores one resolved candidate. / 해석한 후보 하나를 보관한다.
         * @param address resolved icon resource / 해석한 아이콘 리소스
         * @param score suitability score / 적합도 점수
         * @param position relative tree order / 상대 트리 순서 */
        Candidate(String address, long score, int position) {
            this.address = address;
            this.score = score;
            this.position = position;
        }

        /** Orders equal scores by descending tree order. / 점수가 같으면 트리 역순으로 비교한다.
         * @param other candidate to compare / 비교할 후보
         * @return comparison result / 비교 결과 */
        public int compareTo(Candidate other) {
            return score < other.score ? -1 : score > other.score ? 1 : other.position - position;
        }
    }
}
