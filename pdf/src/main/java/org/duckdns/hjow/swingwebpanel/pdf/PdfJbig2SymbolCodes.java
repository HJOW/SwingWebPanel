package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Huffman.Line;

/** Decodes run-length coded symbol identifiers used in Huffman text regions. / 허프만 문자 영역의 반복 길이로 부호화한 심벌 식별자를 해석한다. */
final class PdfJbig2SymbolCodes {
    /** Contains only static symbol table decoding. / 정적 심벌 표 디코딩만 담는다. */
    private PdfJbig2SymbolCodes() {
    }

    /** Builds the identifier table from the 35 run codes and aligns the following text body. / 반복 부호 35개로 식별자 표를 만들고 뒤쪽 문자 본문을 정렬한다.
     * @param input bit reader at the start of the run code lengths / 반복 부호 길이의 시작에 있는 비트 리더
     * @param symbols number of symbols in the concatenated input dictionaries / 입력 사전을 이어 붙인 심벌 개수
     * @return canonical identifier table, or null if there are no coded identifiers / 정준 식별자 표, 부호화한 식별자가 없으면 null
     * @throws IOException on invalid table lengths, cancellation or truncated data / 표 길이 오류·작업 중단 또는 잘린 데이터 시
     */
    static PdfJbig2Huffman read(PdfJbig2Bits input, int symbols) throws IOException {
        int offset = input.position();
        Line[] headers = new Line[35];
        // 전송된 네 비트 길이를 반복 부호 번호에 직접 대응한다.
        for (int code = 0; code < headers.length; code++) {
            int suffix = code < 32 ? 0 : code == 32 ? 2 : code == 33 ? 3 : 7;
            headers[code] = new Line((int) input.read(4), suffix, (long) code << 7, false);
        }
        if (symbols == 0) {
            input.align();
            return null;
        }
        PdfJbig2Huffman runs = new PdfJbig2Huffman(headers, offset);
        List<Line> codes = new ArrayList<Line>();
        int previous = 0;
        int first = 0;
        // 길이 0인 심벌은 식별자 표에 넣지 않고 원래의 사전 색인은 유지한다.
        while (first < symbols) {
            PdfInput.checkInterrupted();
            int run = (int) runs.decode(input);
            int code = run >>> 7;
            int length = run & 127;
            int copies = 1;
            int prefix = code;
            if (code >= 32) {
                if (code == 32 && first == 0) {
                    throw PdfLexer.error("Missing previous PDF JBIG2 symbol code length", input.position());
                }
                copies = length + (code == 34 ? 11 : 3);
                prefix = code == 32 ? previous : 0;
            }
            if (copies > symbols - first) {
                throw PdfLexer.error("PDF JBIG2 symbol length run exceeds its dictionary", input.position());
            }
            if (prefix != 0) {
                if (copies > PdfJbig2Huffman.MAX_LINES - codes.size()) {
                    throw PdfLexer.limit("Too many PDF JBIG2 symbol codes", input.position());
                }
                // 같은 접두어 길이도 기존 심벌 순서대로 표에 추가한다.
                for (int i = 0; i < copies; i++) {
                    codes.add(new Line(prefix, 0, first + i, false));
                }
            }
            first += copies;
            previous = prefix;
        }
        input.align();
        return codes.isEmpty() ? null : new PdfJbig2Huffman(codes.toArray(new Line[codes.size()]), offset);
    }
}
