package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies RFC RC4 vectors and standard-handler revision 2 and 3 fixtures. / RFC RC4 벡터와 표준 보안 처리기 개정 2·3의 시험 문서를 검증한다. */
public final class PdfRc4SecurityTest {

    /** First and second trailer ID used by the independent fixtures. / 독립 시험 문서의 첫째·둘째 트레일러 ID. */
    private static final String IDENTIFIER = "000102030405060708090a0b0c0d0e0f";

    /** Creates the security regression suite. / 보안 처리 회귀 시험 모음을 만든다. */
    public PdfRc4SecurityTest() {
    }

    /** Checks the 40-bit and 128-bit keystream against RFC 6229 section 2. / RFC 6229 2절에 맞춰 40비트·128비트 키 스트림을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRfc6229Keystreams() throws Exception {
        byte[] shortKey = hex("0102030405");
        byte[] longKey = hex("0102030405060708090a0b0c0d0e0f10");
        byte[] shortStream = new byte[16];
        byte[] longStream = new byte[16];
        PdfSecurity.rc4(shortStream, shortKey);
        PdfSecurity.rc4(longStream, longKey);
        Check.isTrue(Arrays.equals(hex("b2396305f03dc027ccc3524a0a1118a8"), shortStream), "40-bit RFC stream");
        Check.isTrue(Arrays.equals(hex("9ac7cc9a609d1ef7b2932899cde41b97"), longStream), "128-bit RFC stream");
    }

    /** Opens the revision 2 PDF with a blank user password and with the owner password. / 빈 사용자 암호와 소유자 암호로 개정 2 PDF를 연다.
     * @throws Exception on failure / 실패 시
     */
    public void testRevisionTwoEmptyUserAndOwnerPassword() throws Exception {
        byte[] data = fixture(2);
        verify(data, null, 2, 1);
        verify(data, "owner-R2".toCharArray(), 2, 1);
        reject(data, "incorrect-R2".toCharArray());
    }

    /** Opens a revision 3 PDF with PDFDocEncoding currency and accented characters. / PDFDocEncoding의 통화·악센트 문자를 사용해 개정 3 PDF를 연다.
     * @throws Exception on failure / 실패 시
     */
    public void testRevisionThreeUserAndOwnerPassword() throws Exception {
        byte[] data = fixture(3);
        verify(data, "€é".toCharArray(), 3, 2);
        verify(data, "owner-R3".toCharArray(), 3, 2);
        reject(data, null);
        reject(data, "wrong".toCharArray());
        reject(data, "한글".toCharArray());
    }

    /** Covers revision 3 with the 40-bit algorithm used by the published PDF 1.7 specification. / PDF 1.7 공개 규격 사본의 40비트 알고리즘과 개정 3 조합을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRevisionThreeWithFortyBitAlgorithm() throws Exception {
        byte[] data = fixture(3, 1);
        verify(data, "€é".toCharArray(), 3, 1);
        verify(data, "owner-R3".toCharArray(), 3, 1);
    }

    /** Checks nested strings, indirect generation, stream decryption and plaintext Encrypt entries. / 중첩 문자열·간접 세대 번호·스트림 복호화·평문 Encrypt 항목을 확인한다.
     * @param bytes encrypted fixture bytes / 암호화한 시험 문서 바이트
     * @param password user or owner password / 사용자 또는 소유자 암호
     * @param revision expected standard handler revision / 기대한 표준 처리기 개정 번호
     * @param version expected encryption algorithm version / 기대한 암호 알고리즘 번호
     * @throws IOException when authenticating or reading fails / 암호 확인 또는 읽기 실패 시
     */
    private static void verify(byte[] bytes, char[] password, int revision, int version) throws IOException {
        PdfFile file = PdfFile.open(bytes, password);
        try {
            PdfObject root = file.resolve(file.trailer("Root"));
            PdfObject value = root.entries().get("Secret");
            Check.equal("Legacy PDF text", new String(value.items().get(0).stringBytes(), "US-ASCII"), "direct nested string");
            byte[] second = value.items().get(1).entries().get("P").stringBytes();
            Check.equal("nested value", new String(second, "US-ASCII"), "dictionary string");
            PdfCatalog catalog = new PdfCatalog(file);
            Check.equal(1, catalog.pages().size(), "encrypted document page");
            PdfObject contents = catalog.pages().get(0).dictionary.get("Contents");
            PdfFile.Indirect stream = file.object(contents.reference());
            byte[] decoded = file.decodedStream(stream, 20);
            Check.equal("0 0 72 72 re f\n", new String(decoded, "US-ASCII"), "stream content decrypted before filters");
            PdfObject encrypt = file.resolve(file.trailer("Encrypt"));
            Check.equal(revision, encrypt.entries().get("R").integerValue(), "encryption dictionary readable");
            Check.isTrue(Arrays.equals(hex(ownerEntry(revision, version)), encrypt.entries().get("O").stringBytes()), "encryption dictionary remains plaintext");
        } finally {
            file.close();
        }
    }

    /** Builds a document from fixed reference ciphertext generated with Java 6 JCE ARCFOUR. / Java 6 JCE ARCFOUR로 독립 생성한 고정 암호문에서 문서를 만든다.
     * @param revision standard security revision 2 or 3 / 표준 보안 개정 2 또는 3
     * @return complete encrypted PDF / 완성한 암호화 PDF
     */
    static byte[] fixture(int revision) {
        return fixture(revision, revision == 2 ? 1 : 2);
    }

    /** Builds a document for one independently generated revision and algorithm pair. / 독립적으로 만든 개정과 알고리즘 번호 조합의 문서를 구성한다.
     * @param revision standard security revision 2 or 3 / 표준 보안 개정 2 또는 3
     * @param version encryption algorithm version 1 or 2 / 암호 알고리즘 1 또는 2
     * @return complete encrypted PDF / 완성한 암호화 PDF
     */
    private static byte[] fixture(int revision, int version) {
        boolean extended = revision == 3;
        String secret = extended ? "56fd149ff4db80ca357150584425d6" : "2b5448cd2bb75aa0628ba5a1e92f18";
        String second = extended ? "74fd008af2c680ec105b0549" : "09545cd82daa5a8647a1f0b0";
        String data = extended ? "70af7f392db09198b1811b3f9d7203" : "0576bd868eea12b369260c3c99487a";
        String user = extended ? "f449e7417e8886737345f220d2baa71600000000000000000000000000000000"
                : "062a8eadef0125b4d59036a0c6bfb9249ed3a6ead59fe90ed150e9e8c3cd3ca9";
        if (extended && version == 1) {
            secret = "2c52a27e0c2468480d4c4bcacff157";
            second = "0e52b66b0a39686e28661edb";
            data = "b0bc54b49d5e26433f45f8168ac25e";
            user = "fcc12c1f4a0248f0d01fb254ed131b4c00000000000000000000000000000000";
        }
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 7, "<< /Type /Catalog /Pages 4 0 R /Secret [<" + secret + "> << /P <" + second + "> >>] >>");
        int content = fixture.streamObject(2, "", hex(data));
        int encrypt = fixture.object(3, 0, "<< /Filter /Standard /V " + version
                + " /R " + revision + " /Length " + (version == 2 ? 128 : 40)
                + " /O <" + ownerEntry(revision, version) + "> /U <" + user + "> /P -4 >>");
        int pages = fixture.object(4, 0, "<< /Type /Pages /Kids [5 0 R] /Count 1 /Resources << >> /MediaBox [0 0 144 144] >>");
        int page = fixture.object(5, 0, "<< /Type /Page /Parent 4 0 R /Contents 2 0 R >>");
        int xref = fixture.position();
        fixture.append("xref\n0 6\n");
        fixture.row(0, 65535, 'f');
        fixture.row(root, 7, 'n');
        fixture.row(content, 0, 'n');
        fixture.row(encrypt, 0, 'n');
        fixture.row(pages, 0, 'n');
        fixture.row(page, 0, 'n');
        fixture.append("trailer\n<< /Size 6 /Root 1 7 R /Encrypt 3 0 R /ID [<" + IDENTIFIER + "> <" + IDENTIFIER + ">] >>\n");
        fixture.footer(xref);
        return fixture.data();
    }

    /** Gets the owner validation bytes from the independent fixture. / 독립 시험 문서의 소유자 확인 바이트를 얻는다.
     * @param revision security handler revision / 보안 처리기 개정 번호
     * @param version encryption algorithm version / 암호 알고리즘 번호
     * @return O entry encoded as hexadecimal / 16진 문자열로 나타낸 O 항목
     */
    private static String ownerEntry(int revision, int version) {
        if (revision == 3 && version == 1) {
            return "b4a80081da42eb75e5fc55276b31dda21c438c2e9f2c5a094b46cb2ce0e2c99a";
        }
        return revision == 3 ? "f0c2619beb04e01976b0e1847d795cf37e7ea0f94f8a028215a4db09a8edc4d6"
                : "59d7dc34f1844096e534e9617d31960a0a1271bd744d113bcc128785f907d866";
    }

    /** Checks the classification used by the password prompt. / 암호 입력 창에서 사용할 실패 분류를 확인한다.
     * @param bytes encrypted document / 암호화 문서
     * @param password invalid password or null / 잘못된 암호 또는 null
     * @throws IOException on unexpected input failure / 예상 밖의 입력 실패 시
     */
    private static void reject(byte[] bytes, char[] password) throws IOException {
        try {
            PdfFile file = PdfFile.open(bytes, password);
            file.close();
            Check.fail("Incorrect PDF password was accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.PASSWORD_REQUIRED, e.getKind(), "password failure category");
        }
    }

    /** Parses hexadecimal test data without using the product's lexer. / 제품 렉서를 사용하지 않고 16진 시험 데이터를 읽는다.
     * @param value hexadecimal byte string / 16진 바이트 문자열
     * @return expected bytes / 기대한 바이트
     */
    static byte[] hex(String value) {
        byte[] result = new byte[value.length() / 2];
        // 두 자리를 읽어 한 바이트로 저장한다.
        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }
}
