package org.duckdns.hjow.swingwebpanel.pdf;

/** Reads an explicit-sized byte range of a JPEG 2000 container or codestream. / JPEG 2000 컨테이너나 코드스트림의 크기를 제한한 바이트 구간을 읽는다. */
final class PdfJpxCursor {
    /** Owned input shared by a cursor and all its bounded children. / 커서와 구간을 제한한 자식 커서 전부가 공유하는 소유 입력. */
    private final byte[] data;
    /** First byte beyond this cursor's range. / 커서 구간의 끝 다음 바이트. */
    private final int end;
    /** Offset of the next byte in the shared input. / 공유 입력에서 다음 바이트의 위치. */
    private int position;

    /** Starts a cursor over all encoded image bytes. / 인코딩 이미지 바이트 전부를 보는 커서를 시작한다.
     * @param data complete encoded bytes / 전체 인코딩 바이트
     */
    PdfJpxCursor(byte[] data) {
        this(data, 0, data.length);
    }

    /** Creates a validated subrange without copying input. / 입력을 복사하지 않고 검증한 하위 구간을 만든다.
     * @param data shared encoded bytes / 공유하는 인코딩 바이트
     * @param first first byte in this cursor / 이 커서의 첫 바이트 위치
     * @param end first byte outside this cursor / 이 커서 밖의 첫 바이트 위치
     */
    private PdfJpxCursor(byte[] data, int first, int end) {
        this.data = data;
        this.position = first;
        this.end = end;
    }

    /** Gives the next byte offset relative to the encoded image. / 인코딩 이미지에서 다음 바이트의 위치를 반환한다.
     * @return absolute input offset / 절대 입력 위치
     */
    int position() {
        return position;
    }

    /** Gives the number of bytes left in this bounded range. / 크기를 제한한 이 구간에 남은 바이트 수를 반환한다.
     * @return unread byte count / 읽지 않은 바이트 수
     */
    int remaining() {
        return end - position;
    }

    /** Peeks at the next unsigned 16-bit field. / 다음 부호 없는 16비트 필드를 엿본다.
     * @return next field value without moving the cursor / 커서를 이동하지 않고 읽은 필드 값
     * @throws PdfException when fewer than two bytes remain / 바이트가 두 개 미만으로 남았을 때
     */
    int peek16() throws PdfException {
        require(2);
        return (data[position] & 255) << 8 | data[position + 1] & 255;
    }

    /** Reads an unsigned byte. / 부호 없는 바이트 하나를 읽는다.
     * @return byte from zero to 255 / 0~255의 바이트
     * @throws PdfException on missing data / 데이터 누락 시
     */
    int u8() throws PdfException {
        require(1);
        return data[position++] & 255;
    }

    /** Reads a big-endian unsigned two-byte field. / 상위 바이트 우선의 부호 없는 두 바이트 필드를 읽는다.
     * @return unsigned field value / 부호 없는 필드 값
     * @throws PdfException when the field is truncated / 필드가 잘렸을 때
     */
    int u16() throws PdfException {
        int value = peek16();
        position += 2;
        return value;
    }

    /** Reads a big-endian unsigned four-byte field. / 상위 바이트 우선의 부호 없는 네 바이트 필드를 읽는다.
     * @return unsigned field value as a long / long으로 반환한 부호 없는 필드 값
     * @throws PdfException when the field is truncated / 필드가 잘렸을 때
     */
    long u32() throws PdfException {
        return (long) u16() << 16 | u16();
    }

    /** Creates a separate cursor over the next bytes and advances this cursor beyond them. / 다음 바이트 구간의 독립 커서를 만들고 현재 커서를 그 뒤로 옮긴다.
     * @param length number of bytes to reserve / 예약할 바이트 수
     * @return subrange cursor sharing the input / 입력을 공유할 하위 구간 커서
     * @throws PdfException when the range escapes the current boundary / 구간이 현재 경계를 벗어날 때
     */
    PdfJpxCursor take(int length) throws PdfException {
        require(length);
        PdfJpxCursor part = new PdfJpxCursor(data, position, position + length);
        position += length;
        return part;
    }

    /** Copies part of this range without allocating another source buffer. / 원본 버퍼를 새로 만들지 않고 이 구간의 일부를 복사한다.
     * @param destination target buffer / 대상 버퍼
     * @param offset first target byte / 대상의 첫 바이트 위치
     * @param length byte count to copy / 복사할 바이트 수
     * @throws PdfException if the source range is truncated / 원본 구간이 잘렸을 때
     */
    void transferTo(byte[] destination, int offset, int length) throws PdfException {
        require(length);
        System.arraycopy(data, position, destination, offset, length);
        position += length;
    }

    /** Duplicates this cursor over its remaining bytes. / 아직 읽지 않은 바이트에 대해 이 커서를 복제한다.
     * @return independently movable cursor / 독립적으로 이동할 커서
     */
    PdfJpxCursor copy() {
        return new PdfJpxCursor(data, position, end);
    }

    /** Rejects reads outside the current bounded range. / 현재 구간을 벗어난 읽기를 거부한다.
     * @param length required byte count / 필요한 바이트 수
     * @throws PdfException on insufficient remaining bytes / 남은 바이트가 충분하지 않을 때
     */
    private void require(int length) throws PdfException {
        if (length < 0 || length > remaining()) {
            throw PdfLexer.error("Truncated PDF JPEG 2000 data", position);
        }
    }
}
