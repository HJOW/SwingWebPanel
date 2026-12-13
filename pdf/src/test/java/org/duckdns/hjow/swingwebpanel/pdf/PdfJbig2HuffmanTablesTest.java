package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the explicit Annex B prefixes and endpoint values for all standard tables. / 전체 표준 표에 대해 부속서 B의 명시 접두어와 끝값을 검증한다. */
public final class PdfJbig2HuffmanTablesTest {
    /** Test data derived from the explicit binary prefix and value columns of Annex B. / 부속서 B의 명시 이진 접두어 및 값 열에서 얻은 시험 데이터. */
    private static final Vector[] VECTORS = {
        // B.1의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(8, 871280350093L,
                "03e00bff00006ffffe00000001ffffffffc0"),
        // B.2의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(10, -9222551364546302981L,
                "5b877f01effe00000000fbfffffffff0"),
        // B.3의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(14, -6828470245591499719L,
                "fe00feff5b877f01efffc00000003fffffffffff000000007efffffffff8"),
        // B.4의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(9, 27354621012006L,
                "5b877f01effe00000001fffffffff0"),
        // B.5의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(13, 8031848231714121704L,
                "fc01fbfd6e1dfc07bffe00000001ffffffffffe00000000fbfffffffc0"),
        // B.6의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(28, -110737994403808619L,
                "e001cffe0011ff9009ffa015ffa077ff03dfb05fc007f4017f600fff0019ffd0037fff800000003efffffffffc00000003ffffff"
                + "fff0"),
        // B.7의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(30, -32501805139629612L,
                "80047fc000ff9013ff406bfd837fa057ec17fe039fe81dff0067f2007fd0017fd800ffff000000007bffffffffe00000001fffff"
                + "ffff"),
        // B.8의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(36, -2588554616295614447L,
                "fc1f9ff8fe7f5fbfefca075d409fdbbd85fe033fb037ff0073ff803cfff403efffa007bffff800000003fdffffffffff00000000"
                + "ffffffffffa0"),
        // B.9의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(43, -8569593615755048600L,
                "fc0fcffe1fcff4fdffafefe3e6954567d35e9d6027fb3bec17fc033fd80dffe0073ffc00f3ffe803efffd001efffff000000007f"
                + "bfffffffffe00000001ffffffffff0"),
        // B.10의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(34, -1438028755730644424L,
                "f41ebff3de00f3b7cfd407fd035fdc1bff8038ff901cffe803affec01dfffc003cfffe800fbffff800000003fbfffffffffc0000"
                + "0003fffffffffe"),
        // B.11의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(24, 8147040537362950913L,
                "4b9adf1cf4efe1e7e8f5fb1effc0f9ff41f7ff80fdfff00000000fffffffffe0"),
        // B.12의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(22, 7957433612451046494L,
                "59bcebbf1e7d7b7bfc3e7f47dff83f7ff03fbffe00000001fffffffffe"),
        // B.13의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(22, -2908209383452716766L,
                "4ce6b745fd3af677f83cfe87bff03effe03f7ffc00000003fffffffff8"),
        // B.14의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(5, 26752351L,
                "95b8"),
        // B.15의 명시 접두어와 각 범위 양 끝을 부호화한 독립 자료다.
        new Vector(21, 1070321971608352479L,
                "f81f3fc3cf8e722ef5dfa7bfd0fbff800000003f7fffffffff00000000fffffffffe")
    };

    /** Creates the standard table tests. / 표준 표 시험을 만든다. */
    public PdfJbig2HuffmanTablesTest() {
    }

    /** Decodes every assigned prefix and checks both ends of each suffix range. / 할당한 모든 접두어를 디코딩하고 각 접미 범위 양 끝을 검사한다.
     * @throws IOException if a test vector cannot be read / 시험 벡터를 읽지 못할 때
     */
    public void testAllStandardTableCodesAndRanges() throws IOException {
        // 표 번호별로 고정한 이진 코드에 대한 값 순서를 검증한다.
        for (int i = 0; i < VECTORS.length; i++) {
            Vector fixture = VECTORS[i];
            byte[] data = PdfJpxTileSamplesTest.hex(fixture.encoded);
            PdfJbig2Bits bits = new PdfJbig2Bits(PdfJbig2PageTest.payload(53, data));
            PdfJbig2Huffman table = PdfJbig2HuffmanTables.get(i + 1);
            long fingerprint = 1;
            // 명시 코드마다 디코딩 값을 읽고 순서까지 반영하도록 누적한다.
            for (int entry = 0; entry < fixture.values; entry++) {
                fingerprint = 31 * fingerprint + table.decode(bits);
            }
            Check.equal(fixture.fingerprint, fingerprint, "all prefix and range values for Table B." + (i + 1));
        }
    }

    /** Rejects numbers outside the normative table directory. / 표준 표 목록 밖의 번호를 거부한다.
     * @throws IOException on an unexpected data error / 예상 밖 데이터 오류 시
     */
    public void testInvalidStandardTableNumbers() throws IOException {
        reject(0);
        reject(16);
    }

    /** Checks that a number outside B.1–B.15 is diagnosed. / B.1~B.15 범위 밖의 번호가 진단되는지 확인한다.
     * @param number invalid table number / 잘못된 표 번호
     * @throws IOException on an unrelated error / 관련 없는 오류 시
     */
    private static void reject(int number) throws IOException {
        try {
            PdfJbig2HuffmanTables.get(number);
            Check.fail("Accepted an invalid standard Huffman table number");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "standard Huffman table number", "range diagnostic for standard tables");
        }
    }

    /** Contains packed explicit codes and a check value for their decoded sequence. / 압축한 명시 부호와 디코딩 값 순서의 검사값을 보관한다. */
    private static final class Vector {
        /** Number of values encoded before the final byte padding. / 마지막 바이트 채움 앞에 있는 인코딩 값 수. */
        final int values;
        /** Expected ordered hash of all decoded values. / 모든 디코딩 값에 대한 기대 순서 해시. */
        final long fingerprint;
        /** Packed code words and range suffix endpoints. / 압축 부호어와 접미 범위의 끝값. */
        final String encoded;

        /** Saves the expected value sequence and encoded bit stream together. / 기대 값 순서와 인코딩 비트 스트림을 함께 저장한다.
         * @param values number of decoded values / 디코딩 값 수
         * @param fingerprint expected ordered hash / 기대 순서 해시
         * @param encoded hexadecimal encoded data / 16진수 인코딩 데이터
         */
        Vector(int values, long fingerprint, String encoded) {
            this.values = values;
            this.fingerprint = fingerprint;
            this.encoded = encoded;
        }
    }
}
