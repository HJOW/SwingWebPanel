package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;

/** Reads bits within one bounded CCITT coded stream. / 크기가 제한된 CCITT 부호화 스트림 안의 비트를 읽는다. */
final class PdfFaxBits {
    /** Encoded bytes containing the fax stream. / 팩스 스트림을 담은 인코딩 바이트. */
    private final byte[] bytes;
    /** Absolute exclusive bit limit. / 절대 비트 위치의 끝 다음 값. */
    private final int end;
    /** Absolute position of the next bit. / 다음 비트의 절대 위치. */
    private int position;

    /** Starts with the most significant bit of the first source byte. / 원본 첫 바이트의 최상위 비트에서 시작한다.
     * @param source encoded byte range / 인코딩 바이트 구간
     */
    PdfFaxBits(PdfFilters.Source source) {
        bytes = source.data;
        position = source.start * 8;
        end = source.end * 8;
    }

    /** Gets the current bit position for inspection or candidate parsing. / 검사나 후보 해석에 쓸 현재 비트 위치를 얻는다.
     * @return absolute bit position / 절대 비트 위치
     */
    int position() {
        return position;
    }

    /** Restores a bit cursor recorded before a damaged row. / 손상 행 전에 기록한 비트 커서를 복원한다.
     * @param start saved position belonging to this input / 같은 입력에서 보관한 위치
     */
    void restore(int start) {
        position = start;
    }

    /** Returns the byte after the last used bit, rounding up to the byte boundary. / 마지막 사용 비트 뒤의 바이트 위치를 올림해서 구한다.
     * @return first unused byte offset / 사용하지 않은 첫 바이트 위치
     */
    int consumed() {
        return (position + 7) >>> 3;
    }

    /** Advances to the nearest following byte boundary. / 다음 바이트 경계로 이동한다. */
    void align() {
        position = (position + 7) & ~7;
    }

    /** Peeks a fixed-width code, padding the unavailable tail with zero bits. / 지정한 너비의 부호를 엿보고 없는 마지막 비트를 0으로 채운다.
     * @param width number of bits from one to sixteen / 1~16의 비트 수
     * @return left-to-right bit value without advancing / 진행하지 않고 얻은 왼쪽에서 오른쪽 순의 비트 값
     */
    int peek(int width) {
        int index = position >>> 3;
        int limit = end >>> 3;
        int word = index < limit ? (bytes[index] & 255) << 16 : 0;
        if (index + 1 < limit) {
            word |= (bytes[index + 1] & 255) << 8;
        }
        if (index + 2 < limit) {
            word |= bytes[index + 2] & 255;
        }
        return (word >>> (24 - width - (position & 7))) & ((1 << width) - 1);
    }

    /** Moves past a complete coded field. / 완전한 부호 필드를 지나간다.
     * @param width number of consumed bits / 소비할 비트 수
     * @throws PdfException if the field escapes the input / 필드가 입력을 벗어났을 때
     */
    void skip(int width) throws PdfException {
        if (width > end - position) {
            throw PdfLexer.error("Truncated PDF CCITT code", position >>> 3);
        }
        position += width;
    }

    /** Reads one required bit. / 필수 비트 하나를 읽는다.
     * @return zero or one / 0 또는 1
     * @throws PdfException if the input ended / 입력이 끝났을 때
     */
    int bit() throws PdfException {
        int value = peek(1);
        skip(1);
        return value;
    }

    /** Checks for an EOL code, with optional zero fill before it. / 앞에 0 채움 비트가 있을 수 있는 EOL 부호를 검사한다.
     * @return true when a complete EOL was consumed / 완전한 EOL을 소비했으면 true
     * @throws IOException on cancellation / 중단 시
     */
    boolean endOfLine() throws IOException {
        int start = position;
        // 12비트 안에 이른 1이 있으면 런 부호이므로 위치를 바꾸지 않는다.
        if (end - position < 12 || peek(11) != 0) {
            return false;
        }
        position += 11;
        // 채움용 0을 지나 첫 1에서 EOL을 끝낸다.
        while (position < end) {
            if ((position & 4095) == 0) {
                PdfInput.checkInterrupted();
            }
            int bit = peek(1);
            position++;
            if (bit != 0) {
                return true;
            }
        }
        position = start;
        return false;
    }

    /** Searches forward for the next EOL and leaves the cursor at that code. / 다음 EOL을 앞으로 탐색하고 커서를 그 부호에 둔다.
     * @return true if a synchronization point was found / 동기화 위치를 찾았으면 true
     * @throws IOException on cancellation / 중단 시
     */
    boolean seekEndOfLine() throws IOException {
        int zeros = 0;
        // 손상한 행의 나머지에서 연속 0 열한 개 이상에 뒤따르는 첫 1을 찾는다.
        while (position < end) {
            if ((position & 4095) == 0) {
                PdfInput.checkInterrupted();
            }
            int bit = peek(1);
            position++;
            if (bit == 0) {
                zeros++;
            } else if (zeros >= 11) {
                position -= 12;
                return true;
            } else {
                zeros = 0;
            }
        }
        return false;
    }
}
