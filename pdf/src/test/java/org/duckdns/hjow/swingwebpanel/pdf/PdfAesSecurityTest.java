package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies AES-256 R5 and R6 against independently calculated encryption fixtures. / 독립 계산한 암호화 시험 문서로 AES-256 R5와 R6를 검증한다. */
public final class PdfAesSecurityTest {

    /** AES-256 permission block generated with Java 25 JCE. / Java 25 JCE로 생성한 AES-256 권한 블록. */
    private static final String PERMS = "62c7fa906961e24a3898621bcaf1f87c";
    /** Independently encrypted AESV3 text string and IV. / 독립적으로 암호화한 AESV3 텍스트 문자열과 IV. */
    private static final String TITLE = "00000000000000000000000000000000a70951f5d24647efcf070d18d07c4567";
    /** Independently encrypted AESV3 content stream and IV. / 독립적으로 암호화한 AESV3 콘텐츠 스트림과 IV. */
    private static final String CONTENT = "000000000000000000000000000000003bbf2c4d230c927761cd358b27c961d7";

    /** Creates the AES-256 security regression suite. / AES-256 보안 회귀 시험 모음을 만든다. */
    public PdfAesSecurityTest() {
    }

    /** Opens R5 with an empty user password and with the configured owner password. / 빈 사용자 암호와 지정 소유자 암호로 R5 파일을 연다.
     * @throws Exception on failure / 실패 시
     */
    public void testRevisionFiveEmptyPasswordAndOwnerKey() throws Exception {
        byte[] fixture = document(5, -4);
        verify(fixture, null, 5);
        verify(fixture, "gold-owner".toCharArray(), 5);
        reject(fixture, "wrong".toCharArray(), PdfException.Kind.PASSWORD_REQUIRED, "password");
    }

    /** Opens R6 with normalized and unnormalized input, and validates an extended credential format. / 정규화 전후 암호로 R6를 열고 길이가 늘어난 확인 값 형식을 검증한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRevisionSixUnicodeAndOwnerKey() throws Exception {
        byte[] fixture = document(6, -4);
        verify(fixture, "한글IX".toCharArray(), 6);
        verify(fixture, "한글Ⅸ".toCharArray(), 6);
        verify(fixture, "gold-owner".toCharArray(), 6);
        reject(fixture, null, PdfException.Kind.PASSWORD_REQUIRED, "password");
    }

    /** Rejects a permission word that disagrees with the decrypted permission block. / 복호화한 권한 블록과 일치하지 않는 권한 비트를 거부한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRejectsModifiedPermissions() throws Exception {
        reject(document(5, -8), null, PdfException.Kind.INVALID_FORMAT, "Perms");
        reject(document(6, -8), "gold-owner".toCharArray(), PdfException.Kind.INVALID_FORMAT, "Perms");
    }

    /** Checks retry and file release after an incorrect password or cancelled open. / 암호가 틀렸거나 열기가 중단된 뒤 재시도와 파일 해제를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testPasswordFailureAndCancellationReleaseFile() throws Exception {
        File source = File.createTempFile("swingwebpanel-locked-pdf-", ".pdf");
        try {
            FileOutputStream output = new FileOutputStream(source);
            try {
                output.write(document(6, -4));
            } finally {
                output.close();
            }
            try {
                PdfFile opened = PdfFile.open(source, "incorrect".toCharArray());
                opened.close();
                Check.fail("incorrect on-disk password accepted");
            } catch (PdfException e) {
                Check.equal(PdfException.Kind.PASSWORD_REQUIRED, e.getKind(), "wrong password checks before opening a document");
            }
            Thread.currentThread().interrupt();
            try {
                PdfFile cancelled = PdfFile.open(source, "gold-owner".toCharArray());
                cancelled.close();
                Check.fail("cancelled encrypted document open succeeded");
            } catch (InterruptedIOException e) {
                Check.isTrue(Thread.currentThread().isInterrupted(), "interrupt is retained");
            } finally {
                Thread.interrupted();
            }
            PdfFile retry = PdfFile.open(source, "gold-owner".toCharArray());
            try {
                Check.equal(1, new PdfCatalog(retry).pages().size(), "retry succeeds after both failures");
            } finally {
                retry.close();
            }
        } finally {
            Check.isTrue(source.delete(), "failed and successful opens released the file");
        }
    }

    /** Opens an encrypted document with the reference stream and title. / 기준 스트림과 제목을 담은 암호화 문서를 연다.
     * @param data encrypted fixture / 암호화한 시험 문서
     * @param password user or owner password / 사용자 또는 소유자 암호
     * @param revision expected encryption revision / 예상 암호화 개정 번호
     * @throws IOException if authentication or decoding fails / 암호 확인 또는 해제가 실패했을 때
     */
    private static void verify(byte[] data, char[] password, int revision) throws IOException {
        PdfFile file = PdfFile.open(data, password);
        try {
            PdfCatalog catalog = new PdfCatalog(file);
            Check.equal(1, catalog.pages().size(), "AES-256 reader page tree");
            Check.equal(revision, file.resolve(file.trailer("Encrypt")).entries().get("R").integerValue(), "security revision");
            byte[] title = catalog.entries().get("Title").stringBytes();
            Check.equal("AES256 title", new String(title, "US-ASCII"), "decrypted AESV3 string");
            PdfObject.Reference stream = catalog.pages().get(0).dictionary.get("Contents").reference();
            byte[] content = file.decodedStream(file.object(stream), 64);
            Check.equal("0 0 24 24 re f\n", new String(content, "US-ASCII"), "file key applied directly to AESV3 stream");
        } finally {
            file.close();
        }
    }

    /** Builds a PDF using fixed independently generated R5 or R6 credentials and ciphertext. / 독립적으로 생성한 고정 R5 또는 R6 확인 값과 암호문으로 PDF를 만든다.
     * @param revision standard security revision / 표준 보안 개정 번호
     * @param permissions value to store in the P dictionary entry / P 사전 항목에 저장할 값
     * @return encrypted PDF bytes / 암호화한 PDF 바이트
     */
    static byte[] document(int revision, long permissions) {
        boolean newer = revision == 6;
        String o = newer ? "b730d07c26e9459a736d60f5120cdd418fd0bdfb45912eac3880699726cdb2760123456789abcdeffedcba9876543210"
                : "6bc11be230a08d989e80fa05281f3cc943469a09cf0742527ad394c348d3aeb20123456789abcdeffedcba9876543210";
        String u = newer ? "85d8c8acff773a940c3ad9c2e210d893d2bfbaf9687150fb285ca1088d3f51530f1e2d3c4b5a69788796a5b4c3d2e1f0"
                : "90ab52c21ac1e6fb1db50d98138b536ef4ea197049dedf17a080273f3dbe17590f1e2d3c4b5a69788796a5b4c3d2e1f0";
        String oe = newer ? "e546d57d286d504e3b5c68f8c83b692bb70903677c96b080bf369f61dbf8308f"
                : "e1a0e7b919d0d49f89155d0ddee3a7c528d8444532439363d2ae767d92f92d5a";
        String ue = newer ? "f8424eea648b4863bef9c392c09d270eb692e7bb0aa4c76517372757193f7200"
                : "9869605383b6bd2dfdd14c8604265a6e61ff13059361f6edc18c024561f1c18f";
        if (newer) {
            StringBuilder trailing = new StringBuilder();
            // Acrobat XI가 만든 R6 문서처럼 O와 U를 각각 127바이트로 늘린다.
            for (int i = 48; i < 127; i++) {
                trailing.append("55");
            }
            o += trailing;
            u += trailing;
        }
        PdfFixture fixture = new PdfFixture(newer ? "2.0" : "1.7");
        String extension = newer ? "" : " /Extensions << /ADBE << /BaseVersion /1.7 /ExtensionLevel 3 >> >>";
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 4 0 R /Title <" + TITLE + ">" + extension + " >>");
        int data = fixture.streamObject(2, "", PdfRc4SecurityTest.hex(CONTENT));
        int encrypt = fixture.object(3, 0, "<< /Filter /Standard /V 5 /R " + revision + " /Length 256 /P " + permissions
                + " /O <" + o + "> /U <" + u + "> /OE <" + oe + "> /UE <" + ue + "> /Perms <" + PERMS + ">"
                + " /CF << /StdCF << /CFM /AESV3 /AuthEvent /DocOpen /Length 32 >> >> /StmF /StdCF /StrF /StdCF >>");
        int pages = fixture.object(4, 0, "<< /Type /Pages /Kids [5 0 R] /Count 1 /Resources << >> /MediaBox [0 0 72 72] >>");
        int page = fixture.object(5, 0, "<< /Type /Page /Parent 4 0 R /Contents 2 0 R >>");
        int xref = fixture.position();
        fixture.append("xref\n0 6\n");
        fixture.row(0, 65535, 'f');
        int[] offsets = { root, data, encrypt, pages, page };
        // 각 간접 객체를 교차 참조 표에 기록한다.
        for (int offset : offsets) {
            fixture.row(offset, 0, 'n');
        }
        fixture.append("trailer\n<< /Size 6 /Root 1 0 R /Encrypt 3 0 R /ID [<00010203> <00010203>] >>\n");
        fixture.footer(xref);
        return fixture.data();
    }

    /** Confirms failure with the expected classification and message. / 기대한 분류와 메시지로 실패하는지 확인한다.
     * @param data encrypted fixture bytes / 암호화한 시험 문서 바이트
     * @param password supplied password / 입력하는 암호
     * @param kind expected failure type / 기대한 실패 종류
     * @param detail message fragment / 메시지 일부
     * @throws IOException on an unexpected read error / 예상 밖의 읽기 오류 시
     */
    private static void reject(byte[] data, char[] password, PdfException.Kind kind, String detail) throws IOException {
        try {
            PdfFile file = PdfFile.open(data, password);
            file.close();
            Check.fail("Rejected PDF AES-256 input was accepted");
        } catch (PdfException e) {
            Check.equal(kind, e.getKind(), "AES-256 open failure kind");
            Check.contains(e.getMessage(), detail, "AES-256 open failure message");
        }
    }
}
