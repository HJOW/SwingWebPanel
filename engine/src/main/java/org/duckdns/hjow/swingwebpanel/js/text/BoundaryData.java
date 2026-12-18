package org.duckdns.hjow.swingwebpanel.js.text;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Loads the pinned Unicode properties used by the default boundary algorithms. / 기본 경계 알고리즘에서 쓰는 고정 유니코드 속성을 읽는다. */
final class BoundaryData {
    /** UCD values for grapheme, word, sentence and auxiliary properties. / 글자·단어·문장 및 보조 속성의 UCD 값. */
    enum Property {
        /** No listed value. / 목록에 없는 값. */
        OTHER,
        /** Alphabetic letter of word breaking. / 단어 분할의 알파벳 문자. */
        ALETTER,
        /** Ambiguous sentence terminator. / 모호한 문장 종결 문자. */
        ATERM,
        /** Closing punctuation after a terminator. / 종결 뒤의 닫는 문장 부호. */
        CLOSE,
        /** Indic conjunct consonant. / 인도계 결합 자음. */
        CONSONANT,
        /** Control character. / 제어 문자. */
        CONTROL,
        /** Carriage return. / 캐리지 리턴 문자. */
        CR,
        /** Double quotation mark. / 큰따옴표 문자. */
        DOUBLE_QUOTE,
        /** Extending mark. / 앞 글자를 확장하는 표시. */
        EXTEND,
        /** Extended pictograph. / 확장 그림 문자. */
        EXTENDED_PICTOGRAPHIC,
        /** Connector extending words and numbers. / 단어와 수를 잇는 연결 문자. */
        EXTENDNUMLET,
        /** Format character. / 서식 문자. */
        FORMAT,
        /** Hebrew letter. / 히브리 문자. */
        HEBREW_LETTER,
        /** Katakana character. / 가타카나 문자. */
        KATAKANA,
        /** Hangul leading consonant. / 한글 초성. */
        L,
        /** Line feed. / 줄 바꿈 문자. */
        LF,
        /** Indic conjunct linker. / 인도계 결합 연결 부호. */
        LINKER,
        /** Lowercase letter. / 소문자 글자. */
        LOWER,
        /** Hangul syllable without trailing consonant. / 종성 없는 한글 음절. */
        LV,
        /** Hangul syllable with trailing consonant. / 종성 있는 한글 음절. */
        LVT,
        /** Punctuation inside words. / 단어 안의 문장 부호. */
        MIDLETTER,
        /** Punctuation inside numbers. / 수 안의 문장 부호. */
        MIDNUM,
        /** Punctuation inside words or numbers. / 단어나 수 안의 문장 부호. */
        MIDNUMLET,
        /** Newline character. / 새 줄 문자. */
        NEWLINE,
        /** Numeric character. / 숫자 문자. */
        NUMERIC,
        /** Other letter of sentence breaking. / 문장 분할의 그 밖의 글자. */
        OLETTER,
        /** Prepending character. / 뒤 글자에 붙는 선행 문자. */
        PREPEND,
        /** Regional indicator symbol. / 지역 표시 기호. */
        REGIONAL_INDICATOR,
        /** Sentence continuation punctuation. / 문장을 이어 가는 부호. */
        SCONTINUE,
        /** Sentence paragraph separator. / 문단 구분 문자. */
        SEP,
        /** Single quotation mark. / 작은따옴표 문자. */
        SINGLE_QUOTE,
        /** Sentence space. / 문장 분할의 공백. */
        SP,
        /** Spacing mark. / 폭이 있는 결합 표시. */
        SPACINGMARK,
        /** Sentence terminator. / 문장 종결 문자. */
        STERM,
        /** Hangul trailing consonant. / 한글 종성. */
        T,
        /** Uppercase letter. / 대문자 글자. */
        UPPER,
        /** Hangul vowel. / 한글 중성. */
        V,
        /** Word segmentation space. / 단어 분할의 공백. */
        WSEGSPACE,
        /** Zero width joiner. / 폭 없는 결합 문자. */
        ZWJ
    }

    /** Binary-search table of disjoint ranges. / 서로 겹치지 않는 범위의 이진 검색 표. */
    static final class Table {
        /** Start, end and value of each range. / 각 범위의 시작, 끝 및 값. */
        private final int[] ranges;
        /** Enum array for ordinal to value conversion. / 순번을 값으로 바꾸는 열거 배열. */
        private static final Property[] VALUES = Property.values();

        /** Packs the range table once. / 범위 표를 한 번 정수열로 포장한다. */
        Table(List<Integer> ranges) {
            this.ranges = new int[ranges.size()];
            for (int i = 0; i < this.ranges.length; i++) { // 원시 정수 배열에 자료를 복사한다.
                this.ranges[i] = ranges.get(i).intValue();
            }
        }

        /** Returns the matching UCD property or Other for unlisted characters. / 일치하는 UCD 속성 또는 목록에 없으면 Other를 반환한다. */
        Property get(int codePoint) {
            int lo = 0;
            int hi = ranges.length / 3 - 1;
            while (lo <= hi) { // 정렬 범위의 시작과 끝을 기준으로 검색한다.
                int mid = (lo + hi) >>> 1;
                int cell = mid * 3;
                if (codePoint < ranges[cell]) {
                    hi = mid - 1;
                } else if (codePoint > ranges[cell + 1]) {
                    lo = mid + 1;
                } else {
                    return VALUES[ranges[cell + 2]];
                }
            }
            return Property.OTHER;
        }
    }

    /** Thread-safe lazy publication of the data tables. / 자료 표의 스레드 안전 지연 게시. */
    private static final class Holder {
        /** All parsed properties. / 파싱한 전체 속성. */
        private static final Map<String, Table> TABLES = load();
    }

    /** Prevents construction of the resource reader. / 자료 판독기의 인스턴스 생성을 막는다. */
    private BoundaryData() {
    }

    /** Gets a named property table from the engine resource. / 엔진 자료에서 이름이 지정된 속성 표를 가져온다. */
    static Table table(String name) {
        Table table = Holder.TABLES.get(name);
        if (table == null) {
            throw new IllegalArgumentException("Missing Unicode boundary table: " + name);
        }
        return table;
    }

    /** Parses sorted UTF-8 data generated by unicodegen. / unicodegen이 만든 정렬 UTF-8 자료를 읽는다. */
    private static Map<String, Table> load() {
        InputStream input = BoundaryData.class.getResourceAsStream("boundaries.tsv");
        if (input == null) {
            throw new IllegalStateException("Missing Unicode boundary data");
        }
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
            Map<String, List<Integer>> rows = new HashMap<String, List<Integer>>();
            String line;
            while ((line = reader.readLine()) != null) { // 머리 주석 다음의 범위를 표별로 모은다.
                if (line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\t");
                List<Integer> table = rows.get(parts[0]);
                if (table == null) {
                    table = new ArrayList<Integer>();
                    rows.put(parts[0], table);
                }
                table.add(Integer.valueOf(parts[1], 16));
                table.add(Integer.valueOf(parts[2], 16));
                table.add(Integer.valueOf(Property.valueOf(parts[3]).ordinal()));
            }
            Map<String, Table> tables = new HashMap<String, Table>();
            for (Map.Entry<String, List<Integer>> entry : rows.entrySet()) { // 이진 검색용 원시 형 자료를 만든다.
                tables.put(entry.getKey(), new Table(entry.getValue()));
            }
            return tables;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read Unicode boundary data", e);
        } finally {
            try {
                input.close();
            } catch (IOException ignored) {
                // 이미 읽은 표는 자료 닫기 오류의 영향을 받지 않는다.
            }
        }
    }
}
