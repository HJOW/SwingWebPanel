package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Map;

/** Decodes packed coordinates and colours in PDF mesh shadings. / PDF 메시 음영에 압축한 좌표와 색을 해석한다. */
final class PdfMeshStream {
    /** Upper bound on the mesh stream's decoded length. / 메시 스트림을 해석한 길이의 상한. */
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    /** Supported magnitude of decoded coordinates. / 해석 좌표에서 지원하는 크기. */
    private static final double MAX_COORDINATE = 1.0E9;

    /** Decoded stream bytes. / 디코딩한 스트림 바이트. */
    private final byte[] bytes;
    /** Width of one coordinate field. / 좌표 필드 하나의 비트 수. */
    private final int coordinateBits;
    /** Width of one colour or function input field. / 색 또는 함수 입력 필드 하나의 비트 수. */
    private final int componentBits;
    /** Width of flag fields, or zero when omitted. / 플래그 필드의 비트 수 또는 생략 시 0. */
    private final int flagBits;
    /** Width of the encoded colour vector. / 인코딩한 색 벡터의 성분 수. */
    private final int components;
    /** Optional indexed space to expand at each source sample. / 원본 샘플마다 펼칠 선택 색인 공간. */
    private final PdfIndexedColor indexed;
    /** Decode pairs for x, y and every encoded colour component. / x, y 및 모든 인코딩 색 성분의 Decode 쌍. */
    private final double[] decode;
    /** Bit position of the next field. / 다음 필드의 비트 위치. */
    private int position;

    /** Reads the mesh parameters and retrieves the bounded stream data. / 메시 매개변수를 읽고 크기를 제한한 스트림을 얻는다.
     * @param file PDF document / PDF 문서
     * @param content shared rendering budget / 공용 그리기 예산
     * @param value mesh stream reference / 메시 스트림 참조
     * @param entries resolved stream dictionary / 해석한 스트림 사전
     * @param hasFlag whether the mesh includes edge flags / 메시가 변 플래그를 포함하는지 여부
     * @param components encoded colour component count / 인코딩 색 성분 수
     * @param indexed space to expand before interpolation, or null / 보간 전에 펼칠 색인 공간 또는 null
     * @param offset content operator offset / 콘텐츠 연산자 위치
     * @throws IOException on invalid stream data or limits / 스트림 데이터 오류 또는 한도 초과 시
     */
    PdfMeshStream(PdfFile file, PdfContent content, PdfObject value, Map<String, PdfObject> entries, boolean hasFlag,
            int components, PdfIndexedColor indexed, long offset) throws IOException {
        int coordinateWidth = positiveInteger(file, entries, "BitsPerCoordinate", offset);
        if (coordinateWidth != 1 && coordinateWidth != 2 && coordinateWidth != 4 && coordinateWidth != 8
                && coordinateWidth != 12 && coordinateWidth != 16 && coordinateWidth != 24 && coordinateWidth != 32) {
            throw PdfLexer.error("Invalid PDF mesh BitsPerCoordinate", offset);
        }
        int componentWidth = positiveInteger(file, entries, "BitsPerComponent", offset);
        if (componentWidth != 1 && componentWidth != 2 && componentWidth != 4 && componentWidth != 8
                && componentWidth != 12 && componentWidth != 16) {
            throw PdfLexer.error("Invalid PDF mesh BitsPerComponent", offset);
        }
        int flagWidth = hasFlag ? positiveInteger(file, entries, "BitsPerFlag", offset) : 0;
        if (hasFlag && flagWidth != 2 && flagWidth != 4 && flagWidth != 8) {
            throw PdfLexer.error("Invalid PDF mesh BitsPerFlag", offset);
        }
        this.components = components;
        this.indexed = indexed;
        coordinateBits = coordinateWidth;
        componentBits = componentWidth;
        flagBits = flagWidth;
        decode = PdfColorSpace.numbers(file, entries.get("Decode"), "mesh Decode", (2 + components) * 2, null);
        // 좌표 네 끝값을 먼저 확인해 면적과 공간 색인 계산이 유한한 범위에 머무르게 한다.
        for (int i = 0; i < 4; i++) {
            if (Math.abs(decode[i]) > MAX_COORDINATE) {
                throw PdfLexer.limit("PDF mesh coordinate exceeds supported range", offset);
            }
        }
        if (value == null || value.type != PdfObject.Type.REFERENCE) {
            throw PdfLexer.error("Expected indirect PDF mesh stream", offset);
        }
        PdfFile.Indirect stream = file.object(value.reference());
        if (stream == null || stream.streamOffset < 0) {
            throw PdfLexer.error("Expected a PDF mesh stream", offset);
        }
        int limit = Math.min(MAX_BYTES, PdfFilters.outputLimit());
        if (stream.streamLength > limit) {
            throw PdfLexer.limit("Encoded PDF mesh stream exceeds its byte limit", offset);
        }
        // 화면에 보이지 않는 음영이라도 필터 및 비트 해석 작업에 쪽 예산을 적용한다.
        content.chargeShading(Math.max(1, stream.streamLength), 1, offset);
        bytes = file.decodedStream(stream, limit);
        content.chargeShading(Math.max(1, bytes.length), 4, offset);
    }

    /** Gets a positive integer field when building the stream layout. / 스트림 배치를 만들 때 양의 정수 필드를 읽는다.
     * @param file PDF document / PDF 문서
     * @param entries stream dictionary / 스트림 사전
     * @param key required field name / 필수 필드 이름
     * @param offset caller source offset / 호출자 원본 위치
     * @return positive integer / 양의 정수
     * @throws IOException when the field cannot be read / 필드를 읽지 못했을 때
     */
    static int positiveInteger(PdfFile file, Map<String, PdfObject> entries, String key, long offset) throws IOException {
        PdfObject value = file.resolve(entries.get(key));
        if (value == null || value.type != PdfObject.Type.INTEGER || value.integerValue() < 1 || value.integerValue() > Integer.MAX_VALUE) {
            throw PdfLexer.error("Expected positive integer for PDF mesh " + key, offset);
        }
        return (int) value.integerValue();
    }

    /** Gets the required function input domain for a parametric mesh. / 매개변수 메시의 필수 함수 입력 정의역을 얻는다.
     * @return sorted decode interval / 순서대로 정렬한 Decode 구간
     */
    double[] domain() {
        return new double[] { Math.min(decode[4], decode[5]), Math.max(decode[4], decode[5]) };
    }

    /** Counts integral byte-aligned vertex records before creating geometry. / 영역을 만들기 전에 바이트에 정렬한 완전한 정점 레코드 수를 센다.
     * @return complete vertex count / 완전한 정점 수
     * @throws PdfException if a vertex record is truncated / 정점 레코드가 잘렸을 때
     */
    int vertexCount() throws PdfException {
        int record = (flagBits + 2 * coordinateBits + components * componentBits + 7) / 8;
        if (bytes.length % record != 0) {
            throw PdfLexer.error("Truncated PDF mesh vertex", bytes.length);
        }
        return bytes.length / record;
    }

    /** Reads the two low-order edge flag bits. / 변 플래그의 하위 두 비트를 읽는다.
     * @return edge flag from zero to three / 0~3의 변 플래그
     * @throws PdfException if the field is truncated / 필드가 잘렸을 때
     */
    int flag() throws PdfException {
        return (int) read(flagBits) & 3;
    }

    /** Decodes one horizontal or vertical coordinate. / 가로 또는 세로 좌표 하나를 해석한다.
     * @param axis zero for x, one for y / x는 0, y는 1
     * @return decoded coordinate / 해석한 좌표
     * @throws PdfException if the field is truncated / 필드가 잘렸을 때
     */
    double coordinate(int axis) throws PdfException {
        return sample(coordinateBits, axis * 2);
    }

    /** Decodes an entire colour vector, expanding palette indices before interpolation. / 색 벡터 전체를 읽으며 색인은 보간 전에 펼친다.
     * @return decoded continuous components / 해석한 연속 성분
     * @throws PdfException when a component is truncated / 성분이 잘렸을 때
     */
    double[] color() throws PdfException {
        if (indexed != null) {
            return indexed.unpack(sample(componentBits, 4));
        }
        double[] result = new double[components];
        // 스트림 순서대로 Decode 구간에 맞춘 성분을 기록한다.
        for (int i = 0; i < result.length; i++) {
            result[i] = sample(componentBits, 4 + i * 2);
        }
        return result;
    }

    /** Moves to the next byte boundary, discarding any trailing pad bits. / 끝 채움 비트를 버리고 다음 바이트 경계로 이동한다. */
    void align() {
        position = (position + 7) & ~7;
    }

    /** Checks for another complete-byte record. / 바이트로 맞춘 다음 레코드가 있는지 확인한다.
     * @return true if the cursor reached the stream end / 커서가 스트림 끝에 도달했으면 true
     */
    boolean finished() {
        return position == bytes.length * 8;
    }

    /** Expands an unsigned sample into its Decode interval. / 부호 없는 샘플을 Decode 구간으로 펼친다.
     * @param width number of encoded bits / 인코딩 비트 수
     * @param pair first index in the Decode pair / Decode 쌍의 첫 색인
     * @return mapped sample / 대응한 샘플
     * @throws PdfException if the packed field is truncated / 압축 필드가 잘렸을 때
     */
    private double sample(int width, int pair) throws PdfException {
        double fraction = read(width) / (double) ((1L << width) - 1);
        return decode[pair] * (1 - fraction) + decode[pair + 1] * fraction;
    }

    /** Reads a field and advances its bit cursor. / 필드를 읽고 비트 커서를 이동한다.
     * @param width field width / 필드 비트 수
     * @return unsigned field value / 부호 없는 필드 값
     * @throws PdfException if the field is truncated / 필드가 잘렸을 때
     */
    private long read(int width) throws PdfException {
        long field = PdfBits.unsigned(bytes, position, width);
        position += width;
        return field;
    }
}
