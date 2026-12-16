package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Loads pinned CLDR locale aliases and likely-subtag data on first use. / 고정한 CLDR 로케일 별칭과 likelySubtags 자료를 처음 사용할 때 불러온다. */
final class CldrLocaleData {
    /** Thread-safe publication of the package resource. / 패키지 자료를 스레드 안전하게 게시한다. */
    private static final class Holder {
        /** Parsed table groups, retained for the engine class loader. / 엔진 클래스 로더에서 유지하는 표별 파싱 결과. */
        static final Map<String, Map<String, String>> TABLES = load("locale.tsv");

        /** Prevents holder instances. / 자료 보관 클래스의 인스턴스 생성을 막는다. */
        private Holder() {
        }
    }

    /** Loads the larger display names only when a name is requested. / 이름을 요청할 때만 용량이 큰 표시 이름 자료를 불러온다. */
    private static final class DisplayHolder {
        /** Immutable display-related tables. / 불변의 표시 이름 관련 표. */
        static final Map<String, Map<String, String>> TABLES = load("display-names.tsv");

        /** Prevents construction of the data holder. / 자료 보관 객체 생성을 막는다. */
        private DisplayHolder() {
        }
    }

    /** Loads date-format data on its first date or time-zone request. / 최초 날짜 또는 시간대 요청에 날짜 서식 자료를 불러온다. */
    private static final class DateHolder {
        /** Immutable date formatting tables. / 불변 날짜 서식 표. */
        static final Map<String, Map<String, String>> TABLES = load("date-formats.tsv");

        /** Prevents construction of the data holder. / 자료 보관 객체 생성을 막는다. */
        private DateHolder() {
        }
    }

    /** Prevents instances of the shared table access class. / 공용 표 접근 클래스의 인스턴스 생성을 막는다. */
    private CldrLocaleData() {
    }

    /** Returns the immutable named table, or an empty map if it has no rows. / 불변 상태의 지정 표를 반환하며 행이 없으면 빈 맵을 반환한다. */
    static Map<String, String> table(String name) {
        Map<String, String> values = (name.startsWith("display") ? DisplayHolder.TABLES
                : name.startsWith("date") ? DateHolder.TABLES : Holder.TABLES).get(name);
        return values == null ? Collections.<String, String>emptyMap() : values;
    }

    /** Applies a supplemental parent or truncates a final locale subtag. / 보충 자료의 상위 로케일을 적용하거나 마지막 부분 태그를 자른다. */
    static String parent(String name, boolean collation) {
        if ("root".equals(name)) {
            return null;
        }
        String value = collation ? table("collationParent").get(name) : null;
        if (value == null) {
            value = table("parent").get(name);
        }
        int end = name.lastIndexOf('-');
        return value != null ? LocaleIdentifier.lowerAscii(value) : end == -1 ? "root" : name.substring(0, end);
    }

    /** Reads a localized entry through CLDR inheritance. / CLDR 상속 순서로 지역 자료 항목을 읽는다. */
    static String inherited(String tableName, String locale, String keySuffix) {
        Map<String, String> table = table(tableName);
        String name = LocaleIdentifier.lowerAscii(locale);
        while (name != null) { // 가장 구체적인 로케일부터 루트까지 값을 확인한다.
            String value = table.get(name + keySuffix);
            if (value != null) {
                return value;
            }
            name = parent(name, false);
        }
        return null;
    }

    /** Reads the generated package resource without using host locale services. / 호스트 로케일 서비스에 의존하지 않고 생성하는 패키지 자료를 읽는다. */
    private static Map<String, Map<String, String>> load(String resource) {
        InputStream input = CldrLocaleData.class.getResourceAsStream(resource);
        if (input == null) {
            throw new IllegalStateException("Missing CLDR locale data: " + resource);
        }
        try {
            return read(new BufferedReader(new InputStreamReader(input, "UTF-8")));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load CLDR locale data: " + resource, e);
        } finally {
            try {
                input.close();
            } catch (IOException ignored) {
                // 메모리에 복사한 표는 패키지 입력 종료 오류의 영향을 받지 않는다.
            }
        }
    }

    /** Separates and freezes the tab-delimited groups. / 탭 구분 표를 분리한 뒤 불변 상태로 만든다. */
    private static Map<String, Map<String, String>> read(BufferedReader reader) throws IOException {
        Map<String, Map<String, String>> groups = new LinkedHashMap<String, Map<String, String>>();
        String line;
        while ((line = reader.readLine()) != null) { // 주석을 제외한 행에서 표 이름과 조회 키, 결과를 읽는다.
            if (line.startsWith("#")) {
                continue;
            }
            int groupEnd = line.indexOf('\t');
            int keyEnd = line.indexOf('\t', groupEnd + 1);
            if (groupEnd < 1 || keyEnd <= groupEnd + 1 || keyEnd == line.length() - 1) {
                throw new IOException("Malformed CLDR row");
            }
            String group = line.substring(0, groupEnd);
            Map<String, String> rows = groups.get(group);
            if (rows == null) {
                rows = new LinkedHashMap<String, String>();
                groups.put(group, rows);
            }
            String key = line.substring(groupEnd + 1, keyEnd);
            if (rows.put(key, line.substring(keyEnd + 1)) != null) {
                throw new IOException("Duplicate CLDR row: " + key);
            }
        }
        for (Map.Entry<String, Map<String, String>> table : groups.entrySet()) { // 호출자가 공용 자료를 바꿀 수 없게 한다.
            table.setValue(Collections.unmodifiableMap(table.getValue()));
        }
        return Collections.unmodifiableMap(groups);
    }
}
