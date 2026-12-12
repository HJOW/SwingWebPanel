package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Decodes the high-bit-first LZW format used by PDF streams. / PDF 스트림의 상위 비트 우선 LZW 형식을 디코딩한다. */
final class PdfLzw {

    /** Clear-table code. / 사전 초기화 코드. */
    private static final int CLEAR = 256;
    /** End-of-data code. / 데이터 종료 코드. */
    private static final int END = 257;
    /** Initial dictionary slot after literal and control codes. / 리터럴·제어 코드 뒤의 첫 사전 슬롯. */
    private static final int FIRST = 258;
    /** Number of possible 12-bit codes. / 12비트 코드의 전체 개수. */
    private static final int CAPACITY = 4096;

    /** Prevents construction of this static decoder. / 정적 디코더의 인스턴스 생성을 막는다. */
    private PdfLzw() {
    }

    /** Inflates one PDF LZW stream without exceeding its output budget. / 출력 한도를 지키며 PDF LZW 스트림 하나의 압축을 푼다.
     * @param source compressed code range / 압축된 코드 구간
     * @param earlyChange 0 for the full-width transition or 1 for an earlier transition / 전체 범위 전환은 0, 빠른 전환은 1
     * @param limit decoded byte budget / 디코딩한 바이트 예산
     * @return decoded bytes / 디코딩한 바이트
     * @throws IOException on cancellation, invalid codes, missing EOD or excessive output / 중단·코드 형식·종료 누락·출력 한도 오류 시
     */
    static byte[] decode(PdfFilters.Source source, int earlyChange, int limit) throws IOException {
        Bits bits = new Bits(source);
        int[] prefix = new int[CAPACITY];
        byte[] suffix = new byte[CAPACITY];
        byte[] reversed = new byte[CAPACITY];
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        int width = 9;
        int next = FIRST;
        int previous = -1;
        int codes = 0;
        // 코드마다 사전의 문자열을 꺼내고 이전 문자열과 현재 첫 바이트를 이어 사전에 추가한다.
        while (true) {
            if ((codes++ & 4095) == 0) {
                PdfInput.checkInterrupted();
            }
            int code = bits.read(width);
            if (code == END) {
                source.consumed = bits.offset;
                return result.toByteArray();
            }
            if (code == CLEAR) {
                width = 9;
                next = FIRST;
                previous = -1;
                continue;
            }
            if (code < 0) {
                throw invalid("Missing PDF LZW end code");
            }
            boolean pending = code == next;
            if (code > next || (pending && previous < 0)) {
                throw invalid("Invalid PDF LZW dictionary code");
            }
            int cursor = pending ? previous : code;
            int length = 0;
            // 접두 코드는 항상 앞쪽을 가리킨다. 뒤에서부터 모은 문자열을 역순으로 내보낸다.
            while (cursor >= FIRST) {
                reversed[length++] = suffix[cursor];
                cursor = prefix[cursor];
            }
            int first = cursor;
            reversed[length++] = (byte) first;
            int count = pending ? length + 1 : length;
            PdfFilters.checkSize(count, limit - result.size());
            // 루트의 리터럴이 문자열의 첫 바이트다.
            for (int i = length - 1; i >= 0; i--) {
                result.write(reversed[i]);
            }
            // 아직 등록되지 않은 다음 코드는 직전 문자열과 그 문자열의 첫 바이트를 이어 쓴 값이다.
            if (pending) {
                result.write(first);
            }
            if (previous >= 0 && next < CAPACITY) {
                prefix[next] = previous;
                suffix[next++] = (byte) first;
                if (width < 12 && next + earlyChange == (1 << width)) {
                    width++;
                }
            }
            previous = code;
        }
    }

    /** Constructs a format error for a damaged LZW stream. / 손상된 LZW 스트림의 형식 오류를 만든다.
     * @param message specific decoding failure / 디코딩 실패 사유
     * @return classified format failure / 형식으로 분류한 오류
     */
    private static PdfException invalid(String message) {
        return new PdfException(PdfException.Kind.INVALID_FORMAT, message);
    }

    /** Small high-bit-first accumulator shared by all code widths. / 코드 너비에 관계없이 쓰는 상위 비트 우선 누적기. */
    private static final class Bits {
        /** Source bytes. / 원본 바이트. */
        private final byte[] data;
        /** Exclusive end of the encoded interval. / 인코딩 구간에서 끝 다음 위치. */
        private final int end;
        /** Next input byte index. / 다음 입력 바이트 인덱스. */
        private int offset;
        /** Pending bits in the low part of this word. / 정수의 아래쪽에 대기 중인 비트. */
        private int bits;
        /** Total pending bit count. / 대기 중인 비트 수. */
        private int count;

        /** Creates an accumulator over the compressed bytes. / 압축 바이트의 누적기를 만든다.
         * @param source encoded byte range / 인코딩한 바이트 구간
         */
        Bits(PdfFilters.Source source) {
            data = source.data;
            offset = source.start;
            end = source.end;
        }

        /** Reads the next code from the high end of the pending bits. / 대기 비트의 상위 부분에서 다음 코드를 읽는다.
         * @param width requested bit count / 읽을 비트 수
         * @return code or -1 if truncated / 코드 또는 잘렸으면 -1
         */
        int read(int width) {
            // 요청한 코드 너비에 도달할 때까지 바이트를 이어 붙인다.
            while (count < width) {
                if (offset == end) {
                    return -1;
                }
                bits = (bits << 8) | (data[offset++] & 255);
                count += 8;
            }
            count -= width;
            return (bits >>> count) & ((1 << width) - 1);
        }
    }
}
