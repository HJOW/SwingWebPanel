package org.duckdns.hjow.swingwebpanel.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Formats the UA system comment and the related navigator platform token. / UA 시스템 주석과 탐색기 플랫폼 값을 만든다. */
final class PlatformIdentity {

    /** Numeric operating-system version at the beginning of a property. / 환경 속성 첫머리의 숫자 운영체제 버전. */
    private static final Pattern NUMERIC_VERSION = Pattern.compile("^[0-9]+(?:\\.[0-9]+)*");

    /** Platform comment contents for the HTTP User-Agent. / HTTP User-Agent의 플랫폼 주석 내용. */
    final String comment;

    /** Legacy navigator.platform value. / 기존 navigator.platform 값. */
    final String platform;

    /** Captures the two forms of platform information. / 플랫폼 정보의 두 표현을 보관한다.
     * @param comment UA comment contents / UA 주석 내용
     * @param platform navigator platform / 탐색기 플랫폼 */
    private PlatformIdentity(String comment, String platform) {
        this.comment = comment;
        this.platform = platform;
    }

    /** Reads JVM properties and the Windows library version if applicable. / JVM 속성과 해당하는 경우 Windows 라이브러리 버전을 읽는다.
     * @return platform of this JVM / 이 JVM의 플랫폼 */
    static PlatformIdentity current() {
        String name = property("os.name");
        boolean windows = name.toLowerCase(Locale.ENGLISH).startsWith("windows");
        String winVersion = windows ? WindowsVersionResource.readSystemVersion() : "";
        String nativeArch = windows ? windowsNativeArch() : "";
        return of(name, property("os.version"), property("os.arch"), winVersion, nativeArch);
    }

    /** Formats platform information from explicit inputs for each supported OS family. / 운영체제별 플랫폼 정보를 입력값으로부터 만든다.
     * @param name OS name / 운영체제 이름
     * @param version reported version / 보고된 운영체제 버전
     * @param architecture JVM architecture / JVM 아키텍처
     * @param ntVersion actual NT version when available / 읽을 수 있는 실제 NT 버전
     * @param nativeArch native architecture when running under WOW64 / WOW64에서 실행할 때의 호스트 아키텍처
     * @return UA and navigator platform tokens / UA와 탐색기 플랫폼 값 */
    static PlatformIdentity of(String name, String version, String architecture, String ntVersion, String nativeArch) {
        String os = name.toLowerCase(Locale.ENGLISH);
        String arch = machine(architecture);
        // 운영체제 계열에 맞는 일반 데스크톱 브라우저 표기를 구성한다.
        if (os.startsWith("windows")) {
            String nt = numericVersion(ntVersion.length() == 0 ? version : ntVersion);
            String details = "Windows NT " + nt;
            if ("x86_64".equals(arch)) {
                details += "; Win64; x64";
            } else if ("aarch64".equals(arch)) {
                details += "; Win64; ARM64";
            } else if ("i686".equals(arch) && ("x86_64".equals(machine(nativeArch)) || "aarch64".equals(machine(nativeArch)))) {
                details += "; WOW64";
            }
            return new PlatformIdentity(details, "Win32");
        }
        if (os.startsWith("mac") || os.startsWith("darwin")) {
            return new PlatformIdentity("Macintosh; Intel Mac OS X " + numericVersion(version).replace('.', '_'), "MacIntel");
        }
        if (os.startsWith("linux")) {
            String linux = "Linux " + arch;
            return new PlatformIdentity("X11; " + linux, linux);
        }
        String safeName = name.replaceAll("[^A-Za-z0-9 ._-]", "").trim();
        String other = safeName.length() == 0 ? "Java" : safeName;
        return new PlatformIdentity(other + " " + arch, other);
    }

    /** Gets the Windows native architecture reported for a redirected process. / WOW64 프로세스에 보고된 Windows의 호스트 아키텍처를 얻는다.
     * @return environment value or empty / 환경 값 또는 빈 문자열 */
    private static String windowsNativeArch() {
        try {
            String value = System.getenv("PROCESSOR_ARCHITEW6432");
            return value == null ? "" : value;
        } catch (SecurityException restricted) {
            return "";
        }
    }

    /** Reads a platform property even when access can be denied. / 접근이 제한될 수 있는 플랫폼 속성을 읽는다.
     * @param key system property name / 시스템 속성 이름
     * @return property or empty / 속성 또는 빈 문자열 */
    private static String property(String key) {
        try {
            return System.getProperty(key, "");
        } catch (SecurityException restricted) {
            return "";
        }
    }

    /** Extracts the initial numeric version or gives a stable neutral fallback. / 앞쪽 숫자 버전을 뽑거나 기본값을 준다.
     * @param value version property / 버전 속성
     * @return numeric version / 숫자 버전 */
    private static String numericVersion(String value) {
        Matcher numeric = NUMERIC_VERSION.matcher(value);
        return numeric.find() ? numeric.group() : "0.0";
    }

    /** Normalizes common JVM architecture names for the UA. / 흔한 JVM 아키텍처 이름을 UA용으로 정규화한다.
     * @param value architecture name / 아키텍처 이름
     * @return normalized architecture token / 정규화한 아키텍처 값 */
    private static String machine(String value) {
        String arch = value.toLowerCase(Locale.ENGLISH);
        if ("amd64".equals(arch) || "x64".equals(arch) || "x86_64".equals(arch)) {
            return "x86_64";
        }
        if ("x86".equals(arch) || arch.matches("i[3-6]86")) {
            return "i686";
        }
        if ("arm64".equals(arch)) {
            return "aarch64";
        }
        String safe = arch.replaceAll("[^a-z0-9_.-]", "");
        return safe.length() == 0 ? "unknown" : safe;
    }
}
