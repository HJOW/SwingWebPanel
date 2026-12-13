package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.HashMap;
import java.util.Map;

/** Provides bounded table intervals from a TrueType or OpenType sfnt directory. / TrueType 또는 OpenType sfnt 디렉터리에서 경계를 제한한 표 구간을 제공한다. */
final class PdfSfnt {
    /** sfnt table directory parsed by four-byte tag. / 네 바이트 태그로 해석한 sfnt 표 디렉터리. */
    private final Map<Integer, Table> tables = new HashMap<Integer, Table>();
    /** Outer file offset for error diagnostics. / 오류 진단에 사용할 바깥 파일 위치. */
    private final long offset;

    /** Resolves a table directory, accepting the first face of a collection. / 컬렉션의 첫 글꼴을 허용하여 표 디렉터리를 해석한다.
     * @param data decoded font bytes / 디코딩한 글꼴 바이트
     * @param offset document source position / 문서 원본 위치
     * @throws PdfException on a damaged directory or unsupported sfnt signature / 손상 디렉터리 또는 미지원 sfnt 서명 시
     */
    PdfSfnt(byte[] data, long offset) throws PdfException {
        this.offset = offset;
        Table file = new Table(data, 0, data.length, offset);
        long signature = file.u32(0);
        int directory = 0;
        if (signature == tag("ttcf")) {
            if (file.u32(8) == 0) {
                throw PdfLexer.error("Empty PDF sfnt font collection", offset);
            }
            directory = file.index(file.u32(12), 12);
            signature = file.u32(directory);
        }
        if (signature != 0x00010000L && signature != tag("true") && signature != tag("OTTO")) {
            throw PdfLexer.error("Unsupported PDF sfnt signature", offset);
        }
        int count = file.u16(directory + 4);
        if (count == 0 || count > 256) {
            throw PdfLexer.error("PDF sfnt table count outside its limit", offset);
        }
        file.check(directory, 12 + 16 * count);
        // 디렉터리의 각 태그와 길이를 파일 안의 독립 구간으로 바꾼다.
        for (int i = 0; i < count; i++) {
            int entry = directory + 12 + 16 * i;
            int name = (int) file.u32(entry);
            int start = file.index(file.u32(entry + 8), entry + 8);
            int length = file.index(file.u32(entry + 12), entry + 12);
            if (tables.put(Integer.valueOf(name), file.slice(start, length)) != null) {
                throw PdfLexer.error("Duplicate PDF sfnt table", offset + entry);
            }
        }
    }

    /** Looks up a table by its four-byte tag. / 네 바이트 태그로 표를 찾는다.
     * @param name ASCII table name / ASCII 표 이름
     * @return bounded table or null / 경계를 제한한 표 또는 null
     */
    Table table(String name) {
        return tables.get(Integer.valueOf(tag(name)));
    }

    /** Looks up a table required for the selected outline format. / 선택한 외곽선 형식에 필수인 표를 찾는다.
     * @param name ASCII table name / ASCII 표 이름
     * @return existing bounded table / 기존 경계 제한 표
     * @throws PdfException if the selected table is absent / 선택한 표가 없을 때
     */
    Table required(String name) throws PdfException {
        Table value = table(name);
        if (value == null) {
            throw PdfLexer.error("Missing PDF font sfnt table " + name, offset);
        }
        return value;
    }

    /** Packs a four-byte ASCII sfnt tag. / 네 바이트 ASCII sfnt 태그를 묶는다.
     * @param name four-byte name / 네 바이트 이름
     * @return packed tag value / 묶은 태그 값
     */
    private static int tag(String name) {
        return name.charAt(0) << 24 | name.charAt(1) << 16 | name.charAt(2) << 8 | name.charAt(3);
    }

    /** Reads byte values only within a validated table or table subsection. / 검증한 표 또는 표 하위 구간 안에서만 바이트 값을 읽는다. */
    static final class Table {
        /** Shared decoded sfnt bytes. / 공유 디코딩 sfnt 바이트. */
        private final byte[] bytes;
        /** Table-relative zero point in the source array. / 원본 배열에서 표 상대 0의 위치. */
        private final int start;
        /** Number of bytes in this table interval. / 이 표 구간의 바이트 수. */
        final int length;
        /** Document position for the beginning of this interval. / 이 구간 시작의 문서 위치. */
        final long offset;

        /** Opens a standalone font program as a bounded table. / 독립 글꼴 프로그램을 경계를 제한한 표로 연다.
         * @param bytes complete program bytes / 전체 프로그램 바이트
         * @param offset source document position / 원본 문서 위치
         * @return bounded view over the input bytes / 입력 바이트를 덮는 한도 있는 보기
         */
        static Table wrap(byte[] bytes, long offset) {
            return new Table(bytes, 0, bytes.length, offset);
        }

        /** Binds a range already checked against its backing data. / 실제 자료에 대해 검증한 구간을 연결한다.
         * @param bytes shared decoded data / 공유 디코딩 자료
         * @param start interval start / 구간 시작
         * @param length interval size / 구간 크기
         * @param offset document source position / 문서 원본 위치
         */
        private Table(byte[] bytes, int start, int length, long offset) {
            this.bytes = bytes;
            this.start = start;
            this.length = length;
            this.offset = offset;
        }

        /** Validates a requested table-relative interval. / 요청한 표 상대 구간을 검증한다.
         * @param first interval start / 구간 시작
         * @param count number of bytes / 바이트 수
         * @throws PdfException on a truncated, negative or overflowing interval / 잘리거나 음수거나 넘친 구간 시
         */
        void check(int first, int count) throws PdfException {
            if (first < 0 || count < 0 || first > length - count) {
                throw PdfLexer.error("Truncated PDF font sfnt table", offset + first);
            }
        }

        /** Narrows an unsigned file offset or length after bounds validation. / 범위를 검증한 뒤 부호 없는 파일 위치나 길이를 정수로 줄인다.
         * @param value unsigned candidate value / 부호 없는 후보 값
         * @param position position of the metadata field / 메타데이터 필드 위치
         * @return bounded integer / 범위를 적용한 정수
         * @throws PdfException if the value is outside this interval / 값이 이 구간 밖일 때
         */
        int index(long value, int position) throws PdfException {
            if (value < 0 || value > length) {
                throw PdfLexer.error("PDF font sfnt offset exceeds its table", offset + position);
            }
            return (int) value;
        }

        /** Creates a bounded view without replicating font data. / 글꼴 자료를 복제하지 않고 경계를 제한한 보기를 만든다.
         * @param first subsection start / 하위 구간 시작
         * @param count subsection length / 하위 구간 길이
         * @return bounded subsection / 경계를 제한한 하위 구간
         * @throws PdfException if the range is invalid / 범위가 잘못됐을 때
         */
        Table slice(int first, int count) throws PdfException {
            check(first, count);
            return new Table(bytes, start + first, count, offset + first);
        }

        /** Reads an unsigned byte at a table-relative position. / 표 상대 위치에서 부호 없는 바이트를 읽는다.
         * @param position byte offset / 바이트 오프셋
         * @return value from 0 through 255 / 0~255 값
         * @throws PdfException if the byte is missing / 바이트가 누락됐을 때
         */
        int u8(int position) throws PdfException {
            check(position, 1);
            return bytes[start + position] & 255;
        }

        /** Reads an unsigned big-endian word. / 부호 없는 빅 엔디언 워드를 읽는다.
         * @param position table-relative byte position / 표 상대 바이트 위치
         * @return unsigned word / 부호 없는 워드
         * @throws PdfException if the word is truncated / 워드가 잘렸을 때
         */
        int u16(int position) throws PdfException {
            check(position, 2);
            int index = start + position;
            return (bytes[index] & 255) << 8 | bytes[index + 1] & 255;
        }

        /** Reads a signed big-endian word. / 부호 있는 빅 엔디언 워드를 읽는다.
         * @param position table-relative byte position / 표 상대 바이트 위치
         * @return signed word / 부호 있는 워드
         * @throws PdfException if the word is truncated / 워드가 잘렸을 때
         */
        int s16(int position) throws PdfException {
            return (short) u16(position);
        }

        /** Reads a four-byte unsigned big-endian number. / 네 바이트 부호 없는 빅 엔디언 수를 읽는다.
         * @param position table-relative byte position / 표 상대 바이트 위치
         * @return unsigned number represented as long / long으로 표현한 부호 없는 수
         * @throws PdfException if the number is truncated / 수가 잘렸을 때
         */
        long u32(int position) throws PdfException {
            check(position, 4);
            int index = start + position;
            return (bytes[index] & 255L) << 24 | (bytes[index + 1] & 255L) << 16
                    | (bytes[index + 2] & 255L) << 8 | bytes[index + 3] & 255L;
        }

        /** Reads a compact name stored in this bounded table interval. / 경계를 제한한 이 표 구간에 보관한 짧은 이름을 읽는다.
         * @return one-to-one byte representation for comparison / 비교를 위한 바이트 일대일 표현
         * @throws PdfException when the name would exceed font name limits / 이름이 글꼴 이름 한도를 넘을 때
         */
        String name() throws PdfException {
            if (length > 127) {
                throw PdfLexer.limit("PDF embedded font name exceeds 127 bytes", offset);
            }
            char[] text = new char[length];
            // 이름 바이트를 문자로 일대일 옮겨 글리프와 글꼴 이름을 비교할 수 있게 한다.
            for (int i = 0; i < length; i++) {
                text[i] = (char) (bytes[start + i] & 255);
            }
            return new String(text);
        }
    }
}
