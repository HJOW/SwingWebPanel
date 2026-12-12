package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.Locale;

/** Constructs small PDF inputs with explicit byte offsets. / 바이트 오프셋이 정해진 작은 PDF 시험 입력을 만든다. */
final class PdfFixture {

    /** One character per byte for deterministic fixture text. / 텍스트의 문자를 결정적으로 바이트에 대응시키는 문자셋. */
    private static final Charset LATIN1 = Charset.forName("ISO-8859-1");
    /** File bytes, in write order. / 기록 순서의 파일 바이트. */
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

    /** Starts a PDF 1.7 fixture. / PDF 1.7 시험 입력을 시작한다. */
    PdfFixture() {
        this("1.7");
    }

    /** Starts a fixture with the specified header version. / 지정한 머리말 판본으로 시험 입력을 시작한다.
     * @param version header version / 머리말 판본
     */
    PdfFixture(String version) {
        append("%PDF-" + version + "\r\n%\351\315\241\270\r\n");
    }

    /** Appends one byte for each character. / 각 문자를 바이트 하나로 추가한다.
     * @param text fixture text / 시험 입력 텍스트
     */
    void append(String text) {
        append(text.getBytes(LATIN1));
    }

    /** Appends an exact binary byte sequence. / 바이너리 바이트 시퀀스를 그대로 추가한다.
     * @param data fixture bytes / 시험 입력 바이트
     */
    void append(byte[] data) {
        bytes.write(data, 0, data.length);
    }

    /** Gets the offset at which the next byte will be written. / 다음 바이트를 쓸 오프셋을 반환한다.
     * @return next byte offset / 다음 바이트 오프셋
     */
    int position() {
        return bytes.size();
    }

    /** Adds a complete indirect object from a textual body. / 텍스트 본문으로 완전한 간접 객체를 추가한다.
     * @param number object number / 객체 번호
     * @param generation object generation / 객체 세대 번호
     * @param body object value / 객체 값
     * @return byte offset of the object header / 객체 헤더의 바이트 오프셋
     */
    int object(int number, int generation, String body) {
        int at = position();
        append(number + " " + generation + " obj\n" + body + "\nendobj\n");
        return at;
    }

    /** Adds an indirect stream with an exact encoded length. / 인코딩한 길이를 정확히 넣어 간접 스트림을 추가한다.
     * @param number stream object number / 스트림 객체 번호
     * @param fields additional dictionary entries / 추가 사전 항목
     * @param data encoded stream bytes / 인코딩된 스트림 바이트
     * @return object header offset / 객체 헤더 오프셋
     */
    int streamObject(int number, String fields, byte[] data) {
        int at = position();
        append(number + " 0 obj\n<< /Length " + data.length + " " + fields + " >>\nstream\n");
        append(data);
        append("\nendstream\nendobj\n");
        return at;
    }

    /** Writes one conventional 20-byte xref row. / 기존 형식의 20바이트 교차 참조 행을 쓴다.
     * @param offset offset or next free object / 오프셋 또는 다음 빈 객체
     * @param generation object generation / 객체 세대 번호
     * @param kind row status, n or f / 행 상태, n 또는 f
     */
    void row(int offset, int generation, char kind) {
        append(String.format(Locale.US, "%010d %05d %c \n", Integer.valueOf(offset), Integer.valueOf(generation), Character.valueOf(kind)));
    }

    /** Appends the startxref pointer and end marker. / startxref 포인터와 파일 끝 표식을 추가한다.
     * @param xref byte offset of the current section / 현재 교차 참조 구역의 바이트 오프셋
     */
    void footer(int xref) {
        append("startxref\r\n" + xref + "\r\n%%EOF\r\n");
    }

    /** Copies the fixture bytes for a reader. / 해석기에 넘길 시험 입력 바이트를 복사한다.
     * @return fixture byte array / 시험 입력 바이트 배열
     */
    byte[] data() {
        return bytes.toByteArray();
    }
}
