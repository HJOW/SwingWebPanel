package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.List;

/** Applies JPEG 2000 Part 2 reverse gamma and lookup-table point transformations. / JPEG 2000 2부 감마와 조회표 점 역변환을 적용한다. */
final class PdfJpxNlt {
    /** Non-linearity point transformation marker. / 비선형 점 변환 마커. */
    static final int MARKER = 0xFF76;
    /** Number of possible 32-bit normalized input range positions minus one. / 가능한 32비트 정규화 입력 범위 위치 수에서 1을 뺀 값. */
    private static final double RANGE_SCALE = 4294967295.0;
    /** Marker selector indicating a default for all components. / 모든 성분의 기본값을 나타내는 마커 선택값. */
    private static final int ALL_COMPONENTS = 65535;
    /** An explicit declaration that suppresses an inherited transform. / 상속한 변환을 해제하는 명시 선언. */
    private static final int DISABLED = 0;
    /** Gamma transformation selector. / 감마 변환 선택값. */
    private static final int GAMMA = 1;
    /** Piecewise-linear lookup table transformation selector. / 조각 선형 조회표 변환 선택값. */
    private static final int TABLE = 2;

    /** Declared type of this point transform. / 선언한 점 변환 유형. */
    private final int type;
    /** Final sample representation after the transform. / 변환 뒤 최종 샘플 표현. */
    final int depth;
    /** Minimum output sample for the declared depth and sign. / 선언한 정밀도와 부호의 최저 출력 샘플. */
    final long minimum;
    /** Maximum output sample for the declared depth and sign. / 선언한 정밀도와 부호의 최고 출력 샘플. */
    final long maximum;
    /** Inverse exponent for an encoded gamma curve. / 부호화 감마 곡선의 역지수. */
    private final double exponent;
    /** Gamma toe segment slope. / 감마 곡선의 낮은 값 구간 기울기. */
    private final double slope;
    /** Normalized boundary of the linear gamma segment. / 감마의 선형 구간의 정규화 경계. */
    private final double threshold;
    /** Gamma power segment continuity multiplier. / 감마 거듭제곱 구간의 연속성 배율. */
    private final double a;
    /** Gamma power segment continuity offset. / 감마 거듭제곱 구간의 연속성 이동값. */
    private final double b;
    /** First normalized table input. / 첫 정규화 조회표 입력. */
    private final double low;
    /** Last normalized table input. / 마지막 정규화 조회표 입력. */
    private final double high;
    /** Evenly spaced normalized table output values. / 균일한 간격의 정규화 조회표 출력 값. */
    private final double[] table;

    /** Parses the exact NLT parameters after the component selector. / 성분 선택자 다음에서 정확한 NLT 매개변수를 해석한다.
     * @param fields data following the component selector / 성분 선택자 뒤의 데이터
     * @throws PdfException on an unknown type or an invalid transform declaration / 유형을 모르거나 변환 선언에 오류가 있을 때
     */
    private PdfJpxNlt(PdfJpxCursor fields) throws PdfException {
        depth = fields.u8();
        type = fields.u8();
        if ((depth & 127) >= 38 || type > TABLE) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 non-linearity depth or type", fields.position());
        }
        long pivot = 1L << (depth & 127);
        minimum = (depth & 128) == 0 ? 0 : -pivot;
        maximum = (depth & 128) == 0 ? pivot * 2 - 1 : pivot - 1;
        // 감마 유형이면 8비트 정수와 16비트 분수부로 이뤄진 값 다섯 개를 읽는다.
        if (type == GAMMA) {
            double gamma = fixed(fields);
            slope = fixed(fields);
            threshold = fixed(fields);
            a = fixed(fields);
            b = fixed(fields);
            if (gamma == 0 || slope == 0 || a == 0) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 gamma parameters", fields.position());
            }
            exponent = 1 / gamma;
        } else {
            exponent = slope = threshold = a = b = 0;
        }
        // 표 원소의 정밀도는 1·2·4바이트 저장 폭을 결정한다.
        if (type == TABLE) {
            int intervals = fields.u16();
            low = fields.u32() / RANGE_SCALE;
            high = fields.u32() / RANGE_SCALE;
            int precision = fields.u8();
            if (intervals == 0 || intervals > 8191 || low >= high || precision == 0 || precision > 32) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 non-linearity table declaration", fields.position());
            }
            int bytes = precision <= 8 ? 1 : precision <= 16 ? 2 : 4;
            if (fields.remaining() != (intervals + 1) * bytes) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 non-linearity table length", fields.position());
            }
            table = new double[intervals + 1];
            long maximumEntry = (1L << precision) - 1;
            // 각 원소의 높은 채움 비트가 0인지 검증하고 0~1로 정규화한다.
            for (int i = 0; i < table.length; i++) {
                long value = bytes == 1 ? fields.u8() : bytes == 2 ? fields.u16() : fields.u32();
                if (value > maximumEntry) {
                    throw PdfLexer.error("Invalid PDF JPEG 2000 non-linearity table sample", fields.position());
                }
                table[i] = value / (double) maximumEntry;
            }
        } else {
            low = high = 0;
            table = null;
        }
        if (fields.remaining() != 0) {
            throw PdfLexer.error("Excess PDF JPEG 2000 non-linearity parameters", fields.position());
        }
    }

    /** Determines each tile's effective NLT values after the component transform. / 성분 변환 뒤 타일마다 적용하는 NLT 값을 결정한다.
     * @param stream parsed codestream and retained marker segments / 해석한 코드스트림과 보관한 마커 세그먼트
     * @param components reconstructed component descriptions from SIZ or CBD / SIZ 또는 CBD의 복원 성분 정의
     * @return tile-by-component transforms, or null for a stream without NLT / 타일과 성분별 변환, NLT 없는 스트림이면 null
     * @throws PdfException when transform declarations or table sizes are invalid / 변환 선언 또는 표 크기가 올바르지 않을 때
     */
    static PdfJpxNlt[][] resolve(PdfJpxCodestream stream, PdfJpxGeometry.Component[] components) throws PdfException {
        if (!stream.geometry.hasNlt()) {
            return null;
        }
        int count = components.length;
        PdfJpxNlt[] main = read(stream.mainSegments, count);
        PdfJpxNlt[][] result = new PdfJpxNlt[stream.tiles.length][count];
        // 타일별 설정은 첫 타일 부분에서만 가져오며 주 머리부 설정보다 우선한다.
        for (int t = 0; t < result.length; t++) {
            PdfJpxNlt[] tile = read(stream.tiles[t].parts.get(0).segments, count);
            // 같은 머리부에서는 특정 성분 선언을 공통 선언보다 먼저 적용한다.
            for (int c = 0; c < count; c++) {
                PdfJpxNlt selected = tile[c] != null ? tile[c] : tile[count];
                if (selected == null) {
                    selected = main[c] != null ? main[c] : main[count];
                }
                if (selected != null && selected.type != DISABLED) {
                    if (selected.table != null && selected.table.length > (1L << components[c].precision)) {
                        throw PdfLexer.error("PDF JPEG 2000 non-linearity table exceeds the input sample count", 0);
                    }
                    result[t][c] = selected;
                }
            }
        }
        return result;
    }

    /** Applies the inverse transform to a sample in its pre-NLT integer domain. / NLT 전의 원래 정수 정의역에서 샘플에 역변환을 적용한다.
     * @param sample pre-NLT sample after inverse component transformation / 성분 역변환 뒤 NLT 전의 샘플
     * @param inputMinimum lowest representable sample before NLT / NLT 전에 표현할 수 있는 최소 샘플
     * @param inputMaximum highest representable sample before NLT / NLT 전에 표현할 수 있는 최대 샘플
     * @return rounded final sample in its declared representation / 선언한 표현으로 반올림한 최종 샘플
     */
    long sample(long sample, long inputMinimum, long inputMaximum) {
        double result;
        double scale = maximum - minimum;
        double inputScale = inputMaximum - inputMinimum;
        if (type == GAMMA) {
            double normalized = sample / inputScale;
            double magnitude = Math.abs(normalized);
            // 낮은 값에서는 기울기를 역적용하고 바깥에서는 거듭제곱의 역함수를 쓴다.
            double linear = magnitude <= threshold ? magnitude / slope : Math.pow((magnitude + b) / a, exponent);
            result = Math.copySign(linear * scale, normalized);
        } else {
            double normalized = (sample - inputMinimum) / inputScale;
            double position = (Math.max(low, Math.min(high, normalized)) - low) / (high - low) * (table.length - 1);
            int interval = Math.min((int) position, table.length - 2);
            double output = table[interval] + (position - interval) * (table[interval + 1] - table[interval]);
            result = output * scale + minimum;
        }
        return (long) Math.rint(Math.max(minimum, Math.min(maximum, result)));
    }

    /** Collects NLT declarations for individual components and an optional header default. / 개별 성분과 선택 머리부 기본값의 NLT 선언을 모은다.
     * @param markers supplemental markers in this header / 이 머리부의 추가 마커
     * @param components reconstructed component count / 복원 성분 수
     * @return per-component declarations followed by a default slot / 성분별 선언과 마지막 기본값 칸
     * @throws PdfException if a component index repeats or is out of bounds / 성분 색인이 중복되거나 범위를 벗어날 때
     */
    private static PdfJpxNlt[] read(List<PdfJpxCodestream.Segment> markers, int components) throws PdfException {
        PdfJpxNlt[] result = new PdfJpxNlt[components + 1];
        // NLT 본문을 독립 커서에서 읽으며 나머지 마커는 그대로 남긴다.
        for (PdfJpxCodestream.Segment marker : markers) {
            if (marker.code == MARKER) {
                PdfJpxCursor fields = marker.fields.copy();
                int selector = fields.u16();
                int index = selector == ALL_COMPONENTS ? components : selector;
                if (selector != ALL_COMPONENTS && selector >= components || result[index] != null) {
                    throw PdfLexer.error("Invalid or duplicate PDF JPEG 2000 non-linearity component", fields.position());
                }
                result[index] = new PdfJpxNlt(fields);
            }
        }
        return result;
    }

    /** Reads an unsigned 8-bit integer with a 16-bit normalized fraction. / 부호 없는 8비트 정수와 16비트 정규화 분수를 읽는다.
     * @param fields gamma parameter data / 감마 매개변수 데이터
     * @return decoded parameter value / 해석한 매개변수 값
     * @throws PdfException if the parameter is truncated / 매개변수가 잘렸을 때
     */
    private static double fixed(PdfJpxCursor fields) throws PdfException {
        return fields.u8() + fields.u16() / 65535.0;
    }
}
