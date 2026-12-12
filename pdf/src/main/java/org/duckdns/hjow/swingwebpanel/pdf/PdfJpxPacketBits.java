package org.duckdns.hjow.swingwebpanel.pdf;

/** Reads byte-stuffed JPEG 2000 packet-header fields. / 바이트 채움 규칙에 따라 JPEG 2000 패킷 머리부 필드를 읽는다. */
final class PdfJpxPacketBits {
    /** Source at the start of the current packet header. / 현재 패킷 머리부 시작의 원본. */
    private final PdfJpxCursor input;
    /** Most recently loaded header byte. / 가장 최근에 읽은 머리부 바이트. */
    private int value;
    /** Unread bits from the current header byte. / 현재 머리부 바이트에서 읽지 않은 비트 수. */
    private int available;

    /** Starts reading one packet header at its byte boundary. / 바이트 경계에서 한 패킷 머리부 읽기를 시작한다.
     * @param input cursor advanced as bytes are taken / 바이트를 읽을 때 전진하는 커서
     */
    PdfJpxPacketBits(PdfJpxCursor input) {
        this.input = input;
    }

    /** Reads the next bit in the header. / 머리부의 다음 비트를 읽는다.
     * @return next bit, zero or one / 다음 비트인 0 또는 1
     * @throws PdfException on invalid stuffing or a truncated byte / 채움 규칙 오류 또는 바이트 잘림 시
     */
    int bit() throws PdfException {
        if (available == 0) {
            load();
        }
        return value >>> --available & 1;
    }

    /** Reads a fixed-width unsigned value most significant bit first. / 고정 너비의 부호 없는 값을 상위 비트부터 읽는다.
     * @param count bit count from zero through 31 / 0~31의 비트 수
     * @return nonnegative field value / 음이 아닌 필드 값
     * @throws PdfException if the width exceeds the decoder range or input is malformed / 필드 너비가 해석 범위를 넘거나 입력이 잘못되었을 때
     */
    int read(int count) throws PdfException {
        if (count < 0 || count > 31) {
            throw PdfLexer.limit("PDF JPEG 2000 packet length field exceeds its bit limit", input.position());
        }
        int result = 0;
        // 헤더 필드를 상위 비트부터 조립한다.
        for (int i = 0; i < count; i++) {
            result = result << 1 | bit();
        }
        return result;
    }

    /** Reads a coding-pass count as specified by Table B.4. / 표 B.4의 부호화 패스 수를 읽는다.
     * @return count from one through 164 / 1~164의 패스 수
     * @throws PdfException on invalid or truncated header data / 머리부가 잘못되었거나 잘렸을 때
     */
    int passes() throws PdfException {
        if (bit() == 0) {
            return 1;
        }
        if (bit() == 0) {
            return 2;
        }
        // 모두 1인 접두부는 다음 길이 그룹을 가리킨다.
        int shortCode = read(2);
        if (shortCode < 3) {
            return shortCode + 3;
        }
        int middleCode = read(5);
        return middleCode < 31 ? middleCode + 6 : read(7) + 37;
    }

    /** Applies the unary increment to a code block's Lblock field. / 코드 블록의 Lblock 필드에 단항 증가 값을 적용한다.
     * @param before previous Lblock for this code block / 코드 블록의 이전 Lblock
     * @return resulting Lblock / 적용한 Lblock
     * @throws PdfException if the width grows too large or there is no unary delimiter / 너비가 너무 커지거나 단항 구분자가 없을 때
     */
    int lengthBits(int before) throws PdfException {
        int width = before;
        // 0이 나올 때까지 1마다 이후 길이의 읽기 너비를 늘린다.
        while (bit() != 0) {
            width++;
            if (width > 31) {
                throw PdfLexer.limit("PDF JPEG 2000 packet Lblock exceeds its bit limit", input.position());
            }
        }
        return width;
    }

    /** Ends the header and leaves the source at the next byte after stuffing and padding. / 머리부를 끝내고 채움과 패딩 뒤의 다음 바이트에 원본 커서를 둔다.
     * @throws PdfException when required stuffing after a final 0xFF is absent or malformed / 마지막 0xFF 뒤에 필요한 채움이 없거나 잘못되었을 때
     */
    void align() throws PdfException {
        if (value == 255) {
            load();
        }
        available = 0;
        value = 0;
    }

    /** Loads a byte and excludes the stuffed zero bit after 0xFF. / 바이트를 가져오며 0xFF 뒤의 채움 0 비트를 제외한다.
     * @throws PdfException on a missing byte or a nonzero stuffing bit / 바이트가 없거나 채움 비트가 0이 아닐 때
     */
    private void load() throws PdfException {
        boolean stuffed = value == 255;
        value = input.u8();
        if (stuffed && (value & 128) != 0) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 packet header stuffing", input.position() - 1);
        }
        available = stuffed ? 7 : 8;
    }
}
