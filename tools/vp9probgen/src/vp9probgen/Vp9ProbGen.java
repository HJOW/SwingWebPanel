package vp9probgen;

import java.io.File;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts decoding tables from VP9 v0.7. / VP9 v0.7의 복호 표를 추출한다. */
public final class Vp9ProbGen {

    /** Reads active numeric entries of the VP9 text. / VP9 텍스트에서 숫자 항목을 읽는다. */
    private static final Pattern NUMBER = Pattern.compile("-?[0-9]+");

    /** The raw specification text with line and block comments removed. / 줄·블록 주석을 제거한 규격 본문. */
    private final String spec;

    /** Creates the reader. / 표 판독기를 만든다.
     * @param spec specification text / 규격 본문
     */
    private Vp9ProbGen(String spec) {
        this.spec = spec.replaceAll("(?m)^.*(?:VP9 Bitstream & Decoding Process Specification|Copyright © 2017 Google, Inc.).*$", "")
                .replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
    }

    /** Entry point for the extraction tool. / 추출 도구의 진입점.
     * @param args UTF-8 specification text and output files / UTF-8 규격 본문과 출력 파일
     * @throws IOException if extraction fails / 추출 실패 시
     */
    public static void main(String[] args) throws IOException {
        if (args.length < 2 || args.length > 5) {
            System.err.println("Usage: Vp9ProbGen vp9-v0.7.txt probabilities.dat [scans.dat [quantizers.dat [filters.dat]]]");
            System.exit(1);
        }
        Reader input = new InputStreamReader(new FileInputStream(new File(args[0])), "UTF-8");
        StringBuilder text = new StringBuilder();
        try {
            char[] buffer = new char[8192];
            int n;
            while ((n = input.read(buffer)) >= 0) { // 원본 텍스트를 읽는다.
                text.append(buffer, 0, n);
            }
        } finally {
            input.close();
        }
        Vp9ProbGen generator = new Vp9ProbGen(text.toString());
        byte[] bytes = generator.build();
        FileOutputStream output = new FileOutputStream(new File(args[1]));
        try {
            output.write(bytes);
        } finally {
            output.close();
        }
        if (args.length >= 3) {
            generator.writeScans(new File(args[2]));
        }
        if (args.length >= 4) {
            generator.writeQuantizers(new File(args[3]));
        }
        if (args.length == 5) {
            generator.writeFilters(new File(args[4]));
        }
    }

    /** Extracts numbered values from a table and checks its total entry count.
     * 표에서 숫자 값을 추출하고 전체 항목 수를 검증한다.
     * @param name specification table name / 규격 표 이름
     * @param count expected entry count / 예상 항목 수
     * @return probability values / 확률 값
     * @throws IOException when the table or its shape differs / 표가 없거나 형태가 다르면
     */
    private byte[] table(String name, int count) throws IOException {
        int[] values = numberTable(name, count, 0, 255);
        byte[] bytes = new byte[count];
        for (int i = 0; i < count; i++) { // 8비트로 확인한 확률을 결과 바이트에 담는다.
            bytes[i] = (byte) values[i];
        }
        return bytes;
    }

    /** Reads a bounded integer table from the specification. / 규격에서 제한된 정수 표를 읽는다.
     * @param name specification table name / 규격 표 이름
     * @param count expected entry count / 예상 항목 수
     * @param minimum smallest permitted value / 허용하는 최소 값
     * @param maximum largest permitted value / 허용하는 최대 값
     * @return table entries / 표 항목
     * @throws IOException if the table differs / 표가 예상과 다르면
     */
    private int[] numberTable(String name, int count, int minimum, int maximum) throws IOException {
        Pattern declaration = Pattern.compile("(?m)^" + Pattern.quote(name) + "\\s*\\[[^=]*=\\s*\\{");
        Matcher found = declaration.matcher(spec);
        if (!found.find()) {
            throw new IOException("missing default table " + name);
        }
        int start = found.end();
        int end = start;
        int depth = 1;
        while (end < spec.length() && depth > 0) { // 표의 중괄호를 끝까지 맞춘다.
            char c = spec.charAt(end++);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
            }
        }
        if (depth != 0) {
            throw new IOException("incomplete default table " + name);
        }
        Matcher values = NUMBER.matcher(spec.substring(start, end));
        int[] result = new int[count];
        int pos = 0;
        while (values.find()) { // 각 항목의 값과 전체 길이를 확인한다.
            int value = Integer.parseInt(values.group());
            if (pos == count || value < minimum || value > maximum) {
                throw new IOException("bad entry in " + name + " at " + pos);
            }
            result[pos++] = value;
        }
        if (pos != count) {
            throw new IOException(name + " has " + pos + " values, expected " + count);
        }
        return result;
    }

    /** Writes the default and directional scan permutations in §10.1.
     * 10.1절의 기본·방향 주사 순열을 쓴다.
     * @param file output file / 출력 파일
     * @throws IOException if the scan table is invalid / 주사 표가 잘못되었으면
     */
    private void writeScans(File file) throws IOException {
        DataOutputStream output = new DataOutputStream(new FileOutputStream(file));
        try {
            for (String direction : new String[] { "default", "row", "col" }) { // 기본, 행, 열 주사 순서로 배치한다.
                int maximum = "default".equals(direction) ? 32 : 16;
                for (int size = 4; size <= maximum; size *= 2) { // 각 방향에서 지원하는 변환 크기를 처리한다.
                    int count = size * size;
                    int[] scan = numberTable(direction + "_scan_" + size + "x" + size, count, 0, count - 1);
                    boolean[] seen = new boolean[count];
                    for (int position : scan) { // 순열을 확인하고 16비트 오프셋을 쓴다.
                        if (seen[position]) {
                            throw new IOException("repeated position in " + direction + " " + size + "x" + size);
                        }
                        seen[position] = true;
                        output.writeShort(position);
                    }
                }
            }
        } finally {
            output.close();
        }
    }

    /** Writes the DC and AC quantizer tables for 8, 10 and 12 bits from §8.6.1.
     * 8.6.1절의 8·10·12비트 DC·AC 양자화 표를 쓴다.
     * @param file output file / 출력 파일
     * @throws IOException if the input table cannot be parsed / 입력 표를 분석할 수 없으면
     */
    private void writeQuantizers(File file) throws IOException {
        int[] dc = numberTable("dc_qlookup", 768, 0, 32767);
        int[] ac = numberTable("ac_qlookup", 768, 0, 32767);
        DataOutputStream output = new DataOutputStream(new FileOutputStream(file));
        try {
            // 깊이 순서로 DC, AC를 붙여 기존 8비트 데이터가 맨 앞에 남게 한다.
            for (int start = 0; start < dc.length; start += 256) {
                for (int i = start; i < start + 256; i++) { // 같은 깊이의 DC 값 256개를 쓴다.
                    output.writeShort(dc[i]);
                }
                for (int i = start; i < start + 256; i++) { // 같은 깊이의 AC 값 256개를 이어 쓴다.
                    output.writeShort(ac[i]);
                }
            }
        } finally {
            output.close();
        }
    }

    /** Writes the four fractional-pixel interpolation tables of §8.5.2.4.
     * §8.5.2.4의 네 가지 부분 화소 보간 표를 쓴다.
     * @param file output file / 출력 파일
     * @throws IOException when the spec table is invalid / 규격 표가 잘못되었으면
     */
    private void writeFilters(File file) throws IOException {
        int[] values = numberTable("subpel_filters", 4 * 16 * 8, -64, 128);
        DataOutputStream output = new DataOutputStream(new FileOutputStream(file));
        try {
            for (int phase = 0; phase < values.length; phase += 8) { // 8탭 응답의 합이 128인지 확인한다.
                int sum = 0;
                for (int i = phase; i < phase + 8; i++) { // 음수 탭도 부호 없는 바이트에 담도록 64를 더한다.
                    sum += values[i];
                    output.writeByte(values[i] + 64);
                }
                if (sum != 128) {
                    throw new IOException("invalid VP9 filter gain at phase " + phase / 8);
                }
            }
        } finally {
            output.close();
        }
    }

    /** Packs tables in compressed-header update order with key-frame and chroma tables appended.
     * 압축 헤더 갱신 순서로 표를 배치하고 키 프레임·색차 표를 끝에 붙인다.
     * @return packed defaults / 압축 기본값
     * @throws IOException if a specification table does not match / 규격 표가 예상과 다르면
     */
    private byte[] build() throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] transform = table("default_tx_probs", 24);
        for (int tx = 1; tx <= 3; tx++) { // 쓰는 변환 확률만 표의 구문 순서대로 붙인다.
            append(out, transform, 6 * tx, tx);
            append(out, transform, 6 * tx + 3, tx);
        }
        byte[] coefficient = table("default_coef_probs", 1728);
        for (int i = 0; i < 16; i++) { // 각 변환·평면·참조 그룹에서 사용하지 않는 첫 대역의 9개 항목을 뺀다.
            append(out, coefficient, 108 * i, 9);
            append(out, coefficient, 108 * i + 18, 90);
        }
        append(out, table("default_skip_prob", 3));
        append(out, table("default_inter_mode_probs", 21));
        append(out, table("default_interp_filter_probs", 8));
        append(out, table("default_is_inter_prob", 4));
        append(out, table("default_comp_mode_prob", 5));
        append(out, table("default_single_ref_prob", 10));
        append(out, table("default_comp_ref_prob", 5));
        append(out, table("default_y_mode_probs", 36));
        append(out, table("default_partition_probs", 48));
        appendMotion(out);
        append(out, table("kf_partition_probs", 48));
        append(out, table("kf_y_mode_probs", 900));
        append(out, table("kf_uv_mode_probs", 90));
        append(out, table("default_uv_mode_probs", 90));
        append(out, table("pareto_table", 1024));
        return out.toByteArray();
    }

    /** Interleaves motion vector table groups according to section 6.3.16.
     * 6.3.16절 순서대로 움직임 벡터 표 그룹을 교차 배치한다.
     * @param out packed result / 배치한 결과
     * @throws IOException when a table differs / 표가 예상과 다르면
     */
    private void appendMotion(java.io.ByteArrayOutputStream out) throws IOException {
        append(out, table("default_mv_joint_probs", 3));
        byte[] signs = table("default_mv_sign_prob", 2);
        byte[] classes = table("default_mv_class_probs", 20);
        byte[] classZero = table("default_mv_class0_bit_prob", 2);
        byte[] bits = table("default_mv_bits_prob", 20);
        for (int i = 0; i < 2; i++) { // 세로·가로 성분을 구문 순서대로 붙인다.
            out.write(signs[i]);
            append(out, classes, 10 * i, 10);
            out.write(classZero[i]);
            append(out, bits, 10 * i, 10);
        }
        byte[] classFractions = table("default_mv_class0_fr_probs", 12);
        byte[] fractions = table("default_mv_fr_probs", 6);
        byte[] classPrecision = table("default_mv_class0_hp_prob", 2);
        byte[] precision = table("default_mv_hp_prob", 2);
        for (int i = 0; i < 2; i++) { // 성분별 소수부 확률을 붙인다.
            append(out, classFractions, 6 * i, 6);
            append(out, fractions, 3 * i, 3);
        }
        for (int i = 0; i < 2; i++) { // 성분별 고정밀 확률을 붙인다.
            out.write(classPrecision[i]);
            out.write(precision[i]);
        }
    }

    /** Appends the whole probability group. / 확률 그룹 전체를 붙인다.
     * @param out output / 출력
     * @param table source values / 원본 값
     */
    private static void append(java.io.ByteArrayOutputStream out, byte[] table) {
        append(out, table, 0, table.length);
    }

    /** Appends part of a probability group. / 확률 그룹의 일부를 붙인다.
     * @param out output / 출력
     * @param table source values / 원본 값
     * @param offset first value / 첫 값 위치
     * @param length values to append / 붙일 값의 수
     */
    private static void append(java.io.ByteArrayOutputStream out, byte[] table, int offset, int length) {
        out.write(table, offset, length);
    }
}
