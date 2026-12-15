package org.duckdns.hjow.swingwebpanel.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Build-time constants that identify the SwingWebPanel library.
 * <p>
 * Use {@link #VERSION} to show the library version in an about box or log.
 * This class cannot be instantiated.
 * <p>
 * SwingWebPanel 라이브러리를 식별하는 상수 모음.
 * 정보 창이나 로그에 라이브러리 버전을 표시하려면 {@link #VERSION} 을 사용한다.
 * 이 클래스는 인스턴스를 만들 수 없다.
 */
public final class Version {

    /** Version format with the major and minor numbers in group one. / 첫 번째 그룹에 메이저와 마이너 번호를 담는 버전 형식. */
    private static final Pattern VERSION_PATTERN = Pattern.compile("([0-9]+\\.[0-9]+)(?:[.+-].*)?");

    /**
     * Product name.
     * <p>
     * 제품 이름.
     */
    public static final String PRODUCT_NAME = "SwingWebPanel";

    /**
     * Full library version supplied by Maven, or <code>0.0</code> if the build metadata is unavailable.
     * <p>
     * Maven이 제공한 전체 라이브러리 버전. 빌드 메타데이터를 쓸 수 없으면 <code>0.0</code>.
     */
    public static final String VERSION = loadVersion();

    /** Operating-system identifiers shared by requests, pages and workers. / 요청, 페이지, 워커에서 공유하는 운영체제 식별자. */
    private static final PlatformIdentity PLATFORM = PlatformIdentity.current();

    /**
     * Default User-Agent for requests and scripts, using the major and minor library version.
     * <p>
     * 라이브러리의 메이저와 마이너 버전을 사용하는 요청 및 스크립트의 기본 User-Agent.
     */
    public static final String DEFAULT_USER_AGENT = "swingwebpanel/" + VERSION_PATTERN.matcher(VERSION).replaceFirst("$1")
            + " (" + PLATFORM.comment + ")";

    /** Normalizes the optional text of the SwingWebPanel User-Agent. / SwingWebPanel User-Agent에 붙일 선택 텍스트를 정규화한다.
     * @param extra text to append / 붙일 텍스트
     * @return trimmed text / 앞뒤 공백을 제거한 텍스트
     * @throws IllegalArgumentException if null or containing a line break / null이거나 줄바꿈이 있으면 발생 */
    public static String normalizeAgentExtra(String extra) {
        if (extra == null || extra.indexOf('\r') >= 0 || extra.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("User-Agent extra text must not be null or contain CR or LF");
        }
        return extra.trim();
    }

    /** Appends normalized text to the library and OS identifiers. / 제품 및 운영체제 식별자에 정규화한 추가값을 붙인다.
     * @param extra normalized extra text / 정규화한 추가값
     * @return complete User-Agent header / 완성된 User-Agent 헤더 */
    public static String userAgent(String extra) {
        return extra.length() == 0 ? DEFAULT_USER_AGENT : DEFAULT_USER_AGENT + " " + extra;
    }

    /** Gets the legacy navigator.appVersion string derived from the wire value. / 전송 값에서 기존 navigator.appVersion 문자열을 얻는다.
     * @param agent complete User-Agent / 완성된 User-Agent
     * @return value after the product token's slash / 제품 값의 슬래시 다음 문자열 */
    public static String appVersion(String agent) {
        return agent.substring(agent.indexOf('/') + 1);
    }

    /** Gets the legacy navigator platform string. / 기존 탐색기 플랫폼 문자열을 얻는다.
     * @return navigator.platform value / navigator.platform 값 */
    public static String navigatorPlatform() {
        return PLATFORM.platform;
    }

    /**
     * Private constructor: this is a constants holder.
     * <p>
     * 비공개 생성자: 상수 보관용 클래스이다.
     */
    private Version() {
    }

    /**
     * Reads the version resource written by Maven.
     * <p>
     * Maven이 빌드할 때 기록한 버전 리소스를 읽는다.
     *
     * @return the full version, or <code>0.0</code> if missing or invalid / 전체 버전. 없거나 유효하지 않으면 <code>0.0</code>
     */
    private static String loadVersion() {
        InputStream stream = Version.class.getResourceAsStream("version.properties");
        // Maven으로 빌드하지 않은 클래스에서도 컴포넌트를 초기화할 수 있게 한다.
        if (stream == null) {
            return "0.0";
        }
        try {
            Properties metadata = new Properties();
            try {
                metadata.load(stream);
            } finally {
                stream.close();
            }
            String version = metadata.getProperty("version", "").trim();
            // 필터링되지 않은 템플릿이나 잘못된 버전 문자열은 사용하지 않는다.
            return VERSION_PATTERN.matcher(version).matches() ? version : "0.0";
        } catch (IOException ex) {
            return "0.0";
        } catch (IllegalArgumentException ex) {
            return "0.0";
        }
    }
}
