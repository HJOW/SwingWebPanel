package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

/** Maps PostScript glyph names to Unicode using the Adobe Glyph List and its naming rules. / Adobe Glyph List와 명명 규칙으로 PostScript 글리프 이름을 유니코드에 대응시킨다. */
final class PdfGlyphNames {
    /** Directory of licensed glyph data and standard AFM metrics. / 라이선스가 있는 글리프 자료와 표준 AFM 메트릭 디렉터리. */
    static final String FONT_DATA = "fonts/";
    /** Exact names and possibly multi-scalar values from the Adobe tables. / Adobe 표의 정확한 이름과 여러 스칼라가 될 수 있는 값. */
    private static Map<String, String> glyphs;
    /** Additional Zapf names used only by a Zapf Dingbats face. / Zapf Dingbats 글꼴에만 사용하는 추가 Zapf 이름. */
    private static Map<String, String> ornaments;

    /** Prevents construction of a static glyph helper. / 정적 글리프 도우미의 인스턴스화를 막는다. */
    private PdfGlyphNames() {
    }

    /** Opens required font data bundled with this module. / 이 모듈에 동봉한 필수 글꼴 자료를 연다.
     * @param name font resource basename / 글꼴 리소스 이름
     * @return reader owned by the caller / 호출자가 소유하는 읽기 객체
     * @throws IOException if an installed resource is missing / 설치한 리소스가 누락됐을 때
     */
    static BufferedReader open(String name) throws IOException {
        InputStream stream = PdfGlyphNames.class.getResourceAsStream(FONT_DATA + name);
        if (stream == null) {
            throw new IOException("Missing PDF font data: " + name);
        }
        return new BufferedReader(new InputStreamReader(stream, "US-ASCII"));
    }

    /** Returns the glyph name's Unicode text or the empty string for no mapping. / 글리프 이름의 유니코드 텍스트 또는 대응이 없으면 빈 문자열을 반환한다.
     * @param name PostScript glyph name / PostScript 글리프 이름
     * @param dingbats whether the name belongs to Zapf Dingbats / 이름이 Zapf Dingbats에 속하는지 여부
     * @return Unicode sequence without a replacement placeholder / 대체 방점을 포함하지 않은 유니코드 문자열
     * @throws IOException if the bundled glyph list cannot be read / 동봉한 글리프 목록을 읽을 수 없을 때
     */
    static String unicode(String name, boolean dingbats) throws IOException {
        if (name == null) {
            return "";
        }
        int suffix = name.indexOf('.');
        String base = suffix < 0 ? name : name.substring(0, suffix);
        StringBuilder result = new StringBuilder();
        Map<String, String> known = names(dingbats);
        // 마침표 뒤의 변형 접미어를 제거하고 밑줄로 묶은 각 구성 이름을 해석한다.
        for (String component : base.split("_", -1)) {
            String value = known.get(component);
            if (value == null) {
                value = generatedName(component);
            }
            if (value != null) {
                result.append(value);
            }
        }
        return result.toString();
    }

    /** Loads the two Adobe name lists once for the module. / 모듈의 두 Adobe 이름 목록을 한 번 읽는다.
     * @param dingbats whether to select the additional Zapf mapping / 추가 Zapf 매핑을 선택할지 여부
     * @return maps of exact glyph names to Unicode strings / 정확한 글리프 이름의 유니코드 문자열 매핑
     * @throws IOException if a resource is missing or malformed / 리소스 누락 또는 형식 오류 시
     */
    private static synchronized Map<String, String> names(boolean dingbats) throws IOException {
        if (glyphs == null) {
            Map<String, String> loaded = new HashMap<String, String>();
            read("glyphlist.txt", loaded);
            glyphs = loaded;
        }
        if (dingbats && ornaments == null) {
            Map<String, String> loaded = new HashMap<String, String>(glyphs);
            read("zapfdingbats.txt", loaded);
            ornaments = loaded;
        }
        return dingbats ? ornaments : glyphs;
    }

    /** Loads one named glyph list in the Adobe interchange format. / Adobe 교환 형식의 글리프 목록 하나를 읽는다.
     * @param name list resource name / 목록 리소스 이름
     * @param entries filled glyph table / 채울 글리프 표
     * @throws IOException if the list cannot be read or decoded / 목록을 읽거나 해석할 수 없을 때
     */
    private static void read(String name, Map<String, String> entries) throws IOException {
        BufferedReader reader = open(name);
        try {
            String line;
            // 주석을 빼고 이름과 세미콜론 뒤 유니코드 번호들을 분리한다.
            while ((line = reader.readLine()) != null) {
                if (line.length() == 0 || line.charAt(0) == '#') {
                    continue;
                }
                int separator = line.indexOf(';');
                if (separator <= 0) {
                    throw new IOException("Invalid PDF glyph list row in " + name);
                }
                StringBuilder values = new StringBuilder();
                // 합성한 글리프 이름에 대응하는 여러 코드 포인트를 순서대로 기록한다.
                for (String hex : line.substring(separator + 1).trim().split(" +")) {
                    if (!appendScalar(values, hex)) {
                        throw new IOException("Invalid PDF glyph scalar in " + name);
                    }
                }
                entries.put(line.substring(0, separator), values.toString());
            }
        } finally {
            reader.close();
        }
    }

    /** Interprets generated uniXXXX and uXXXXX names under the Adobe rules. / Adobe 규칙에 따른 uniXXXX 및 uXXXXX 생성 이름을 해석한다.
     * @param name one glyph name component / 글리프 이름 구성 하나
     * @return Unicode scalar sequence or null for a different or invalid format / 유니코드 스칼라열, 다른 형식 또는 오류면 null
     */
    private static String generatedName(String name) {
        StringBuilder result = new StringBuilder();
        if (name.startsWith("uni") && name.length() > 3 && (name.length() - 3) % 4 == 0) {
            // uni 뒤에는 서로게이트가 아닌 4자리 BMP 값이 한 개 이상 올 수 있다.
            for (int i = 3; i < name.length(); i += 4) {
                if (!appendScalar(result, name.substring(i, i + 4))) {
                    return null;
                }
            }
        } else if (!name.startsWith("u") || name.length() < 5 || name.length() > 7 || !appendScalar(result, name.substring(1))) {
            return null;
        }
        return result.toString();
    }

    /** Appends an uppercase hexadecimal Unicode scalar if it is well formed. / 형식이 올바른 대문자 16진수 유니코드 스칼라를 덧붙인다.
     * @param result receiving text / 받는 텍스트
     * @param hex uppercase hexadecimal value / 대문자 16진수 값
     * @return whether a scalar was appended / 스칼라를 덧붙였는지 여부
     */
    private static boolean appendScalar(StringBuilder result, String hex) {
        if (hex.length() < 4 || hex.length() > 6) {
            return false;
        }
        int value = 0;
        // 숫자와 대문자 A~F만 허용해 이름 규칙과 자료 형식을 유지한다.
        for (int i = 0; i < hex.length(); i++) {
            char digit = hex.charAt(i);
            if (digit >= '0' && digit <= '9') {
                value = value * 16 + digit - '0';
            } else if (digit >= 'A' && digit <= 'F') {
                value = value * 16 + digit - 'A' + 10;
            } else {
                return false;
            }
        }
        if (!Character.isValidCodePoint(value) || value >= 0xD800 && value <= 0xDFFF) {
            return false;
        }
        result.appendCodePoint(value);
        return true;
    }
}
