package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies PDF password preparation against RFC examples and Unicode 3.2 behavior. / RFC 예제와 Unicode 3.2 동작에 맞춰 PDF 암호 전처리를 검증한다. */
public final class PdfPasswordTest {

    /** Creates the SASLprep regression suite. / SASLprep 회귀 시험 모음을 만든다. */
    public PdfPasswordTest() {
    }

    /** Checks ignored code points, space conversion, case preservation and NFKC. / 코드 포인트 삭제·공백 변환·대소문자 보존과 NFKC를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRfcExamplesAndHangul() throws Exception {
        check("I" + (char) 0xAD + "X", "IX");
        check("USER", "USER");
        check(String.valueOf((char) 0xAA), "a");
        check(String.valueOf((char) 0x2168), "IX");
        check("a" + (char) 0x00A0 + (char) 0x200B + "b", "a b");
        check("한글Ａ", "한글A");
        Check.equal(0, PdfPassword.prepare(null).length, "empty user password");
    }

    /** Checks old normalization corrections and preservation of unassigned query characters. / 이전 정규화 보정과 미할당 비교용 문자의 보존을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testUnicodeThreeTwoAssignments() throws Exception {
        String correction = new String(Character.toChars(0x2F874));
        check(correction, String.valueOf((char) 0x5F33));
        String laterCharacter = String.valueOf((char) 0x1D2C);
        check(laterCharacter, laterCharacter);
    }

    /** Checks bidirectional failures, prohibited controls, private use and broken surrogate pairs. / 양방향 오류와 금지 제어 문자·사용자 정의 영역·잘못된 서로게이트를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testProhibitedOutputAndBidirectionalRules() throws Exception {
        check("א1א", "א1א");
        reject("ا1", "bidirectional");
        reject("אAא", "bidirectional");
        reject("x" + (char) 7, "prohibited");
        reject("x" + (char) 0xE000, "prohibited");
        reject("x" + (char) 0xD800, "prohibited");
    }

    /** Checks that the cutoff counts bytes after NFKC, including a split UTF-8 sequence. / NFKC 변환 후 UTF-8 바이트를 세고 시퀀스 중간에서도 잘리는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testPasswordTruncatesToExactly127Bytes() throws Exception {
        char[] text = new char[43];
        Arrays.fill(text, '한');
        byte[] original = new String(text).getBytes("UTF-8");
        byte[] bytes = PdfPassword.prepare(text);
        Check.equal(127, bytes.length, "UTF-8 cutoff");
        Check.isTrue(Arrays.equals(Arrays.copyOf(original, 127), bytes), "cutoff may split a UTF-8 sequence");
    }

    /** Compares a prepared character sequence with the expected UTF-8 bytes. / 전처리한 문자 시퀀스를 기대한 UTF-8 바이트와 비교한다.
     * @param input source password / 원본 암호
     * @param output expected normalized text / 기대한 정규화 텍스트
     * @throws IOException if preparation fails / 전처리 실패 시
     */
    private static void check(String input, String output) throws IOException {
        Check.isTrue(Arrays.equals(output.getBytes("UTF-8"), PdfPassword.prepare(input.toCharArray())), "SASLprep output");
    }

    /** Confirms that preparation failure can be shown as a password validation error. / 전처리 실패를 암호 검증 오류로 전달할 수 있는지 확인한다.
     * @param input invalid input / 잘못된 입력
     * @param diagnostic expected diagnostic fragment / 기대한 진단 일부
     * @throws IOException if the test encounters a different error / 시험 중 다른 오류가 생겼을 때
     */
    private static void reject(String input, String diagnostic) throws IOException {
        try {
            PdfPassword.prepare(input.toCharArray());
            Check.fail("Invalid SASLprep password accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.PASSWORD_REQUIRED, e.getKind(), "invalid password category");
            Check.contains(e.getMessage(), diagnostic, "password preparation diagnostic");
        }
    }
}
