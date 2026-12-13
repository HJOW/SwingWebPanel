package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies revision 4 stream, string, attachment and explicitly selected crypt filters. / 개정 4의 스트림·문자열·첨부와 명시 암호 필터를 검증한다. */
public final class PdfCryptFilterTest {

    /** Independently derived R4 key for the fixture's password and identifier. / 시험 암호와 식별자에서 독립 파생한 R4 키. */
    private static final String KEY = "30539d190dd328cac71f9ed43212fcd4";
    /** Test AES initialization vector, fixed for a reproducible fixture. / 시험의 재현을 위해 고정한 AES 초기화 벡터. */
    private static final String IV = "0f0e0d0c0b0a09080706050403020100";
    /** Independent owner check from the Java 6 JCE ARCFOUR reference. / Java 6 JCE ARCFOUR로 독립 생성한 소유자 검증 값. */
    private static final String O = "f1d82c0a02fb652c36b14be72f8d803d4a99de4ca839872feaa49eb2bac027ad";
    /** Independent user check from the Java 6 JCE ARCFOUR reference. / Java 6 JCE ARCFOUR로 독립 생성한 사용자 검증 값. */
    private static final String U = "06dd5778771667ae1be62e639fdac1b200000000000000000000000000000000";

    /** Creates the R4 crypt filter regression suite. / R4 암호 필터 회귀 시험 모음을 만든다. */
    public PdfCryptFilterTest() {
    }

    /** Checks methods and boundaries of an encrypted document carrying several stream types. / 여러 스트림 종류를 담은 암호 문서의 암호 방식과 처리 범위를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRevisionFourAlternateFiltersAndPlaintextFields() throws Exception {
        byte[] bytes = document();
        PdfFile file = PdfFile.open(bytes, "open-r4".toCharArray());
        try {
            PdfObject root = file.resolve(file.trailer("Root"));
            Check.equal("AES title", text(root.entries().get("Secret").stringBytes()), "default AES string filter");
            Check.equal("default stream", decoded(file, 2), "default AES stream filter");
            Check.equal("<meta/>", decoded(file, 3), "unencrypted document metadata");
            Check.equal("explicit before Flate", decoded(file, 4), "explicit AES file key applied before Flate");
            Check.equal("attachment", decoded(file, 5), "EFF selects an RC4 object key");
            Check.equal("identity stream", decoded(file, 6), "explicit Identity overrides StmF");
            PdfJpxContainer image = file.jpxImage(file.object(new PdfObject.Reference(14, 0)));
            Check.equal(2, image.width, "AES and Flate precede the terminal native image filter");
            PdfFile.Indirect monochrome = file.object(new PdfObject.Reference(15, 0));
            PdfContent budget = new PdfContent(file);
            PdfImage layout = PdfImage.readXObject(file, new PdfColorSpace.Resolver(file, null), budget, monochrome, false, 0);
            PdfJbig2FilterTest.verifyExample(layout.readSamples(file, monochrome, budget));
            Check.equal("compressed string", text(file.resolve(root.entries().get("Compressed")).stringBytes()), "ObjStm string decoded once");
            PdfObject sig = file.resolve(root.entries().get("Signature"));
            Check.isTrue(Arrays.equals(new byte[] { 0, 127, -1 }, sig.entries().get("Contents").stringBytes()), "signature remains plaintext");
            Check.equal("reason", text(sig.entries().get("Reason").stringBytes()), "other signature strings use StrF");
            Check.equal(1, new PdfCatalog(file).pages().size(), "xref stream was read in plaintext");
        } finally {
            file.close();
        }
        PdfFile owner = PdfFile.open(bytes, "owner-r4".toCharArray());
        try {
            Check.equal("default stream", decoded(owner, 2), "owner password retrieves the same AES key");
        } finally {
            owner.close();
        }
    }

    /** A standalone Crypt filter with no explicit name is Identity. / 이름을 명시하지 않은 단독 Crypt 필터가 Identity인지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testImplicitIdentityAndIncorrectFilterOrder() throws Exception {
        byte[] raw = ascii("plain");
        byte[] clear = PdfFilters.decode(raw, PdfFiltersTest.object("/Crypt"), null, raw.length);
        Check.isTrue(Arrays.equals(raw, clear), "unnamed Crypt passes through");
        try {
            PdfFilters.decode(ascii("00>"), PdfFiltersTest.object("[/AHx /Crypt]"), null, 8);
            Check.fail("Crypt used after another filter");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "first stream filter", "explicit filter order");
        }
    }

    /** Constructs the R4 regression PDF with ciphertext from the JRE's AES and RC4 ciphers. / JRE의 AES와 RC4로 만든 암호문으로 R4 회귀 PDF를 구성한다.
     * @return complete fixture bytes / 완성한 시험 문서 바이트
     * @throws Exception if fixture generation fails / 시험 문서 생성 실패 시
     */
    static byte[] document() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int[] offsets = new int[17];
        String secret = encodeHex(aes(1, ascii("AES title"), false));
        offsets[1] = fixture.object(1, 0, "<< /Type /Catalog /Pages 10 0 R /Secret <" + secret
                + "> /Metadata 3 0 R /Compressed 9 0 R /Signature 12 0 R >>");
        offsets[2] = fixture.streamObject(2, "", aes(2, ascii("default stream"), false));
        offsets[3] = fixture.streamObject(3, "/Type /Metadata /Subtype /XML", ascii("<meta/>"));
        offsets[4] = fixture.streamObject(4, "/Filter [/Crypt /FlateDecode] /DecodeParms [<< /Name /AltAES >> null]",
                aes(4, PdfFiltersTest.deflate(ascii("explicit before Flate")), true));
        offsets[5] = fixture.streamObject(5, "/Type /EmbeddedFile", rc4(5, ascii("attachment")));
        offsets[6] = fixture.streamObject(6, "/Filter /Crypt /DecodeParms << /Name /Identity >>", ascii("identity stream"));
        offsets[7] = fixture.object(7, 0, "<< /Filter /Standard /V 4 /R 4 /O <" + O + "> /U <" + U + "> /P -4"
                + " /EncryptMetadata false /CF << /StdCF << /CFM /AESV2 /Length 16 >> /AltAES << /CFM /AESV2 >>"
                + " /Files << /CFM /V2 /Length 16 /AuthEvent /EFOpen >> >> /StrF /StdCF /StmF /StdCF /EFF /Files >>");
        offsets[8] = fixture.streamObject(8, "/Type /ObjStm /N 1 /First 4", aes(8, ascii("9 0\n(compressed string)"), false));
        offsets[10] = fixture.object(10, 0, "<< /Type /Pages /Count 1 /Kids [11 0 R] /MediaBox [0 0 100 100] >>");
        offsets[11] = fixture.object(11, 0, "<< /Type /Page /Parent 10 0 R >>");
        offsets[12] = fixture.object(12, 0, "<< /Type /Sig /Contents <007fff> /Reason <" + encodeHex(aes(12, ascii("reason"), false)) + "> >>");
        offsets[14] = fixture.streamObject(14, "/Type /XObject /Subtype /Image /Width 2 /Height 1"
                + " /Filter [/Crypt /FlateDecode /JPXDecode] /DecodeParms [<< /Name /AltAES >> null null]",
                aes(14, PdfFiltersTest.deflate(PdfJpxFilterTest.jp2()), true));
        offsets[15] = fixture.streamObject(15, "/Type /XObject /Subtype /Image /Width 52 /Height 66 /BitsPerComponent 1 /ColorSpace /DeviceGray"
                + " /Filter [/Crypt /FlateDecode /JBIG2Decode] /DecodeParms [<< /Name /AltAES >> null << /JBIG2Globals 16 0 R >>]",
                aes(15, PdfFiltersTest.deflate(hex(PdfJbig2FilterTest.EXAMPLE_IMAGE)), true));
        offsets[16] = fixture.streamObject(16, "/Filter /FlateDecode",
                aes(16, PdfFiltersTest.deflate(hex(PdfJbig2FilterTest.EXAMPLE_GLOBAL)), false));
        offsets[13] = fixture.position();
        ByteArrayOutputStream table = new ByteArrayOutputStream();
        row(table, 0, 0, 65535);
        // 9번은 객체 스트림 8 안에 있고, 다른 객체는 독립 오프셋으로 기록한다.
        for (int i = 1; i < offsets.length; i++) {
            row(table, i == 9 ? 2 : 1, i == 9 ? 8 : offsets[i], 0);
        }
        String id = "<000102030405060708090a0b0c0d0e0f>";
        fixture.streamObject(13, "/Type /XRef /W [1 4 2] /Size " + offsets.length + " /Root 1 0 R /Encrypt 7 0 R /ID [" + id + " " + id + "]",
                table.toByteArray());
        fixture.footer(offsets[13]);
        return fixture.data();
    }

    /** Encrypts one fixture value with the JRE standard AES-128 provider. / JRE 표준 AES-128 제공자로 시험 값 하나를 암호화한다.
     * @param object object number for normal object key derivation / 일반 객체 키 파생에 사용할 객체 번호
     * @param data clear payload bytes / 평문 페이로드 바이트
     * @param explicit whether to use the file key directly / 파일 키를 그대로 사용할지 여부
     * @return IV and padded encrypted payload / IV 및 패딩을 추가한 암호화 페이로드
     * @throws Exception if the JCE cipher fails / JCE 암호화 실패 시
     */
    private static byte[] aes(int object, byte[] data, boolean explicit) throws Exception {
        return PdfAesTest.payload(explicit ? hex(KEY) : derive(object, true), hex(IV), data, true);
    }

    /** Encrypts one fixture value with the JRE's ARCFOUR provider. / JRE의 ARCFOUR 제공자로 시험 값 하나를 암호화한다.
     * @param object object number used to derive an RC4 key / RC4 키 파생에 사용할 객체 번호
     * @param data plaintext / 평문
     * @return encrypted fixture data / 암호화한 시험 데이터
     * @throws Exception if JCE cannot create the ciphertext / JCE가 암호문을 만들지 못했을 때
     */
    private static byte[] rc4(int object, byte[] data) throws Exception {
        Cipher cipher = Cipher.getInstance("ARCFOUR");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(derive(object, false), "ARCFOUR"));
        return cipher.doFinal(data);
    }

    /** Computes the known fixture key for a generation-zero file object. / 세대 번호 0인 시험 객체에 지정된 키를 계산한다.
     * @param object object number smaller than 256 / 256 미만의 객체 번호
     * @param aes whether to append the AES salt marker / AES 표식을 추가할지 여부
     * @return 16-byte object key / 16바이트 객체 키
     * @throws Exception when MD5 is unavailable / MD5를 사용할 수 없을 때
     */
    private static byte[] derive(int object, boolean aes) throws Exception {
        MessageDigest md5 = MessageDigest.getInstance("MD5");
        md5.update(hex(KEY));
        md5.update(new byte[] { (byte) object, 0, 0, 0, 0 });
        if (aes) {
            md5.update(ascii("sAlT"));
        }
        return md5.digest();
    }

    /** Writes one seven-byte xref row in big-endian order. / 교차 참조 행의 7바이트를 빅 엔디언 순서로 쓴다.
     * @param output destination row buffer / 행을 받을 버퍼
     * @param type entry type / 항목 종류
     * @param position file offset or container object number / 파일 오프셋 또는 객체를 담은 스트림 번호
     * @param detail generation or compressed index / 세대 번호 또는 압축 인덱스
     */
    private static void row(ByteArrayOutputStream output, int type, int position, int detail) {
        output.write(type);
        // 위치 열은 상위 바이트부터 네 바이트를 쓴다.
        for (int i = 3; i >= 0; i--) {
            output.write(position >>> (8 * i));
        }
        output.write(detail >>> 8);
        output.write(detail);
    }

    /** Reads the decoded text of one generation-zero fixture stream. / 세대 번호 0인 시험 스트림의 디코딩된 텍스트를 읽는다.
     * @param file authenticated PDF / 암호 확인을 마친 PDF
     * @param object stream object number / 스트림 객체 번호
     * @return decoded fixture text / 해석한 시험 텍스트
     * @throws IOException if decryption or decoding fails / 복호화 또는 해제 실패 시
     */
    private static String decoded(PdfFile file, int object) throws IOException {
        return text(file.decodedStream(file.object(new PdfObject.Reference(object, 0)), 256));
    }

    /** Converts ASCII fixture text to bytes. / ASCII 시험 텍스트를 바이트로 바꾼다.
     * @param text fixture string / 시험 문자열
     * @return ASCII bytes / ASCII 바이트
     * @throws IOException if the encoding is unavailable / 인코딩을 사용할 수 없을 때
     */
    private static byte[] ascii(String text) throws IOException {
        return text.getBytes("US-ASCII");
    }

    /** Converts a fixture's plaintext bytes to ASCII. / 시험 평문 바이트를 ASCII 문자열로 바꾼다.
     * @param bytes raw bytes / 원시 바이트
     * @return ASCII fixture text / ASCII 시험 텍스트
     * @throws IOException when the encoding is unavailable / 인코딩을 사용할 수 없을 때
     */
    private static String text(byte[] bytes) throws IOException {
        return new String(bytes, "US-ASCII");
    }

    /** Encodes fixture bytes for placement in a hexadecimal PDF string. / 시험 바이트를 PDF 16진 문자열에 넣을 수 있게 인코딩한다.
     * @param bytes encrypted fixture bytes / 암호화한 시험 바이트
     * @return hexadecimal text / 16진 텍스트
     */
    private static String encodeHex(byte[] bytes) {
        StringBuilder text = new StringBuilder(bytes.length * 2);
        // 바이트마다 상위와 하위 숫자를 16진 문자로 적는다.
        for (byte value : bytes) {
            text.append(Character.forDigit((value & 255) >>> 4, 16));
            text.append(Character.forDigit(value & 15, 16));
        }
        return text.toString();
    }

    /** Reads hexadecimal fixture notation. / 시험용 16진 표기를 바이트로 읽는다.
     * @param text hexadecimal data / 16진 데이터
     * @return decoded bytes / 해석한 바이트
     */
    private static byte[] hex(String text) {
        return PdfRc4SecurityTest.hex(text);
    }
}
