package unicodegen;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Converts fixed UAX #29 code point properties to sorted engine lookup tables. / 고정 UAX #29 코드 포인트 속성을 정렬한 엔진 조회 표로 변환한다. */
final class SegmentGen {
    /** Prevents instances of the table generator. / 표 생성기의 인스턴스 생성을 막는다. */
    private SegmentGen() {
    }

    /** Generates all the needed boundary and auxiliary property ranges in stable order. / 경계와 보조 속성 범위를 고정 순서로 생성한다. */
    static void write(File input, File output) throws IOException {
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(output), "UTF-8"));
        try {
            writer.write("# Unicode 18.0.0 UAX #29 data. See META-INF/LICENSE-unicode.txt.\n");
            table(writer, input, "GraphemeBreakProperty.txt", "grapheme", null);
            table(writer, input, "WordBreakProperty.txt", "word", null);
            table(writer, input, "SentenceBreakProperty.txt", "sentence", null);
            table(writer, input, "DerivedCoreProperties.txt", "conjunct", "InCB");
            table(writer, input, "emoji-data.txt", "emoji", "Extended_Pictographic");
        } finally {
            writer.close();
        }
    }

    /** Reads one UCD source, selecting an auxiliary property when necessary. / UCD 원본 하나를 읽으며 필요한 경우 보조 속성을 선택한다. */
    private static void table(BufferedWriter writer, File input, String file, String name, String filter) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(new File(input, file)), "UTF-8"));
        TreeMap<Integer, Range> ranges = new TreeMap<Integer, Range>();
        try {
            String line;
            while ((line = reader.readLine()) != null) { // 주석과 다른 보조 속성을 제외한다.
                int comment = line.indexOf('#');
                String value = (comment < 0 ? line : line.substring(0, comment)).trim();
                if (value.length() == 0) {
                    continue;
                }
                String[] fields = value.split("\\s*;\\s*");
                if (fields.length < 2 || filter != null && !filter.equals(fields[1])) {
                    continue;
                }
                String[] limits = fields[0].split("\\.\\.", 2);
                int first = Integer.parseInt(limits[0], 16);
                int last = limits.length == 1 ? first : Integer.parseInt(limits[1], 16);
                String property = fields[fields.length - 1].toUpperCase(Locale.US);
                if (ranges.put(first, new Range(last, property)) != null || last < first || last > 0x10ffff) {
                    throw new IOException("Invalid UCD boundary range in " + file + ": " + line);
                }
            }
        } finally {
            reader.close();
        }
        if (ranges.isEmpty()) {
            throw new IOException("Missing UCD boundary property: " + name);
        }
        int last = -1;
        for (Map.Entry<Integer, Range> row : ranges.entrySet()) { // 중복 없이 정렬된 코드 포인트 범위를 쓴다.
            Range value = row.getValue();
            if (row.getKey().intValue() <= last) {
                throw new IOException("Overlapping UCD boundary ranges for " + name);
            }
            writer.write(name + "\t" + Integer.toHexString(row.getKey().intValue()) + "\t" + Integer.toHexString(value.last) + "\t" + value.property + "\n");
            last = value.last;
        }
    }

    /** Property assigned through an inclusive endpoint. / 닫힌 범위의 끝값까지 할당하는 속성. */
    private static final class Range {
        /** Last code point in the range. / 범위의 마지막 코드 포인트. */
        private final int last;
        /** UCD property value. / UCD 속성 값. */
        private final String property;

        /** Stores the end and value of a validated range. / 검증한 범위의 끝과 값을 보관한다. */
        Range(int last, String property) {
            this.last = last;
            this.property = property;
        }
    }
}
