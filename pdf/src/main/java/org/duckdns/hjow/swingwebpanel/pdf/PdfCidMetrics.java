package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Shape;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Resolves horizontal and vertical PDF CIDFont metrics. / PDF CIDFont의 가로·세로 메트릭을 해석한다. */
final class PdfCidMetrics {
    /** Standard default vertical origin and displacement in thousand-unit space. / 1,000 단위 공간의 표준 기본 세로 원점과 이동. */
    private static final double[] DEFAULT_VERTICAL = { 880, -1000 };
    /** Horizontal advance when a CID has no explicit metric. / CID에 명시 메트릭이 없을 때의 가로 전진값. */
    private final double defaultWidth;
    /** Vertical origin's y coordinate for a CID without a W2 entry. / W2 항목 없는 CID의 세로 원점 y 좌표. */
    private final double defaultY;
    /** Vertical advance for a CID without a W2 entry. / W2 항목 없는 CID의 세로 전진값. */
    private final double defaultAdvance;
    /** Explicit horizontal widths organized as nonoverlapping spans. / 서로 겹치지 않는 구간으로 구성한 명시 가로 폭. */
    private final NavigableMap<Integer, Span> widths;
    /** Explicit vertical displacement and position vectors. / 명시 세로 전진 및 위치 벡터. */
    private final NavigableMap<Integer, Span> vertical;

    /** Loads the default metrics and both supported forms of W and W2. / 기본 메트릭과 W·W2의 두 지원 형식을 읽는다.
     * @param file source document / 원본 문서
     * @param dictionary CIDFont dictionary / CIDFont 사전
     * @param content shared page budget / 공유 쪽 한도
     * @param offset source position for errors / 오류 원본 위치
     * @throws IOException if a metric or CID interval is malformed / 메트릭 또는 CID 구간이 잘못되었을 때
     */
    PdfCidMetrics(PdfFile file, Map<String, PdfObject> dictionary, PdfContent content, long offset) throws IOException {
        PdfObject dw = file.resolve(dictionary.get("DW"));
        defaultWidth = PdfCatalog.missing(dw) ? 1 : value(dw, offset);
        double[] defaults = PdfColorSpace.numbers(file, dictionary.get("DW2"), "CIDFont DW2", 2, DEFAULT_VERTICAL);
        defaultY = defaults[0] / 1000;
        defaultAdvance = defaults[1] / 1000;
        widths = read(file, dictionary.get("W"), 1, content, offset);
        vertical = read(file, dictionary.get("W2"), 3, content, offset);
    }

    /** Builds the glyph instance with normalized values for the selected writing mode. / 선택한 쓰기 모드에 맞춰 값을 정규화한 글리프 인스턴스를 만든다.
     * @param outline unpositioned normalized glyph / 배치 전 정규화 글리프
     * @param cid CID supplying metrics / 메트릭을 제공하는 CID
     * @param verticalMode whether the font advances vertically / 글꼴이 세로로 전진하는지 여부
     * @return glyph with advance and writing origin / 전진값·쓰기 원점이 있는 글리프
     */
    PdfFont.Glyph glyph(Shape outline, int cid, boolean verticalMode) {
        Span w = span(widths, cid);
        double width = w == null ? defaultWidth : w.at(cid, 0);
        if (!verticalMode) {
            return new PdfFont.Glyph(outline, width);
        }
        Span v = span(vertical, cid);
        if (v == null) {
            return new PdfFont.Glyph(outline, defaultAdvance, width / 2, defaultY);
        }
        return new PdfFont.Glyph(outline, v.at(cid, 0), v.at(cid, 1), v.at(cid, 2));
    }

    /** Reads uniform spans and per-CID arrays into a bounded sorted index. / 균일 구간과 CID별 배열을 제한된 정렬 색인으로 읽는다.
     * @param file source document / 원본 문서
     * @param source optional W or W2 value / 선택 W 또는 W2 값
     * @param components metric component count per CID / CID마다의 메트릭 성분 수
     * @param content shared page budget / 공유 쪽 한도
     * @param offset source position for errors / 오류 원본 위치
     * @return explicit metric ranges / 명시 메트릭 범위
     * @throws IOException if an interval or metric record is malformed / 구간 또는 메트릭 레코드가 잘못되었을 때
     */
    private static NavigableMap<Integer, Span> read(PdfFile file, PdfObject source, int components, PdfContent content, long offset)
            throws IOException {
        NavigableMap<Integer, Span> result = new TreeMap<Integer, Span>();
        PdfObject field = file.resolve(source);
        if (PdfCatalog.missing(field)) {
            return result;
        }
        if (field.type != PdfObject.Type.ARRAY) {
            throw PdfLexer.error("Expected PDF CIDFont metric array", offset);
        }
        List<PdfObject> groups = field.items();
        int budget = 65536;
        // 시작 CID 뒤의 값에 따라 균일 구간 또는 연속 메트릭 배열을 읽는다.
        for (int i = 0; i < groups.size();) {
            PdfInput.checkInterrupted();
            if (i + 1 >= groups.size()) {
                throw PdfLexer.error("Truncated PDF CIDFont metric group", offset);
            }
            int first = cid(file.resolve(groups.get(i++)), offset);
            PdfObject data = file.resolve(groups.get(i++));
            int last;
            List<PdfObject> values;
            int from;
            int count;
            int step;
            if (data != null && data.type == PdfObject.Type.ARRAY) {
                values = data.items();
                from = 0;
                count = values.size();
                if (count == 0 || count % components != 0 || count / components > 65536 - first) {
                    throw PdfLexer.error("Invalid PDF CIDFont explicit metrics", offset);
                }
                last = first + count / components - 1;
                step = components;
            } else {
                last = cid(data, offset);
                if (last < first || i + components > groups.size()) {
                    throw PdfLexer.error("Invalid PDF CIDFont metric range", offset);
                }
                values = groups;
                from = i;
                count = components;
                i += components;
                step = 0;
            }
            if ((budget -= count / components) < 0) {
                throw PdfLexer.limit("PDF CIDFont metrics exceed their entry budget", offset);
            }
            content.chargeFontBytes(64 + 8 * count, offset);
            double[] normalized = new double[count];
            // 모든 메트릭을 1,000 단위 글리프 공간에서 텍스트 공간으로 변환한다.
            for (int n = 0; n < count; n++) {
                normalized[n] = value(file.resolve(values.get(from + n)), offset);
            }
            insert(result, new Span(first, last, normalized, 0, step));
        }
        return result;
    }

    /** Returns a CID from an integer in the supported unsigned range. / 지원하는 부호 없는 범위에 있는 정수에서 CID를 얻는다.
     * @param value resolved PDF value / 해석한 PDF 값
     * @param offset source position / 원본 위치
     * @return integer CID / 정수 CID
     * @throws PdfException if the CID is absent or invalid / CID가 없거나 잘못되었을 때
     */
    private static int cid(PdfObject value, long offset) throws PdfException {
        if (value == null || value.type != PdfObject.Type.INTEGER || value.integerValue() < 0 || value.integerValue() > 65535) {
            throw PdfLexer.error("Invalid PDF CIDFont metric CID", offset);
        }
        return (int) value.integerValue();
    }

    /** Reads one finite, bounded metric and converts it to text space. / 유한하고 한도 내인 메트릭 하나를 읽어 텍스트 공간으로 변환한다.
     * @param value resolved PDF number / 해석한 PDF 숫자
     * @param offset source position / 원본 위치
     * @return normalized metric / 정규화 메트릭
     * @throws PdfException when the number is missing or excessive / 숫자가 없거나 너무 클 때
     */
    private static double value(PdfObject value, long offset) throws PdfException {
        double number = PdfGraphics.number(value, offset);
        if (!(Math.abs(number) <= 1E9)) {
            throw PdfLexer.limit("PDF CIDFont metric exceeds coordinate budget", offset);
        }
        return number / 1000;
    }

    /** Finds the explicit metric span that covers a CID. / CID를 덮는 명시 메트릭 구간을 찾는다.
     * @param ranges sorted metric spans / 정렬한 메트릭 구간
     * @param cid requested CID / 요청한 CID
     * @return covering span or null / 덮는 구간 또는 null
     */
    private static Span span(NavigableMap<Integer, Span> ranges, int cid) {
        Map.Entry<Integer, Span> entry = ranges.floorEntry(Integer.valueOf(cid));
        return entry == null || entry.getValue().to < cid ? null : entry.getValue();
    }

    /** Replaces explicit metrics while retaining previous measurements outside the new range. / 새 범위 밖의 이전 값을 유지하면서 명시 메트릭을 덮어쓴다.
     * @param ranges destination sparse index / 대상 희소 색인
     * @param added new span to insert / 삽입할 새 구간
     */
    private static void insert(NavigableMap<Integer, Span> ranges, Span added) {
        Span before = span(ranges, added.from);
        Span after = span(ranges, added.to);
        Integer first = Integer.valueOf(added.from);
        Integer last = Integer.valueOf(added.to);
        ranges.subMap(first, true, last, true).clear();
        if (before != null && before.from < added.from) {
            ranges.put(Integer.valueOf(before.from), before.slice(before.from, added.from - 1));
        }
        if (after != null && after.to > added.to) {
            ranges.put(Integer.valueOf(added.to + 1), after.slice(added.to + 1, after.to));
        }
        ranges.put(first, added);
    }

    /** One interval with either shared or consecutive metrics. / 공유 또는 연속 메트릭을 가지는 구간 하나. */
    private static final class Span {
        /** First included CID. / 처음 포함한 CID. */
        final int from;
        /** Last included CID. / 마지막으로 포함한 CID. */
        final int to;
        /** Shared normalized metrics. / 공유 정규화 메트릭. */
        private final double[] data;
        /** Index of the first metric in the array. / 배열의 첫 메트릭 색인. */
        private final int start;
        /** Number of array entries added for each successive CID. / 다음 CID마다 더하는 배열 항목 수. */
        private final int step;

        /** Builds an interval over all or part of a metric array. / 메트릭 배열 전체 또는 일부에서 구간을 만든다.
         * @param from first included CID / 처음 포함한 CID
         * @param to last included CID / 마지막으로 포함한 CID
         * @param data shared normalized metrics / 공유 정규화 메트릭
         * @param start index of first metric / 첫 메트릭 색인
         * @param step offset increment per CID / CID마다 증가할 오프셋
         */
        Span(int from, int to, double[] data, int start, int step) {
            this.from = from;
            this.to = to;
            this.data = data;
            this.start = start;
            this.step = step;
        }

        /** Gets one component for a known CID. / 알려진 CID의 한 성분을 얻는다.
         * @param cid CID inside this interval / 이 구간에 속한 CID
         * @param component component within a metric / 메트릭 내의 성분
         * @return normalized measurement / 정규화한 측정값
         */
        double at(int cid, int component) {
            return data[start + (cid - from) * step + component];
        }

        /** Retains a subinterval with the corresponding consecutive values. / 해당 연속 값으로 하위 구간을 유지한다.
         * @param startCid first retained CID / 보관한 첫 CID
         * @param endCid last retained CID / 보관한 마지막 CID
         * @return smaller interval sharing the same underlying array / 같은 자료 배열을 공유하는 더 작은 구간
         */
        Span slice(int startCid, int endCid) {
            return new Span(startCid, endCid, data, start + (startCid - from) * step, step);
        }
    }
}
