package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.nio.charset.Charset;
import java.text.Normalizer;
import java.util.Arrays;

/** Prepares a Unicode query password for PDF standard security revisions 5 and 6. / PDF 표준 보안 개정 5·6에서 비교할 유니코드 암호를 전처리한다. */
final class PdfPassword {

    /** Maximum UTF-8 bytes used to validate or derive a PDF password. / PDF 암호 검증과 키 파생에 사용하는 UTF-8 최대 바이트 수. */
    private static final int MAX_BYTES = 127;
    /** Work budget for the input before normalization and UTF-8 truncation. / 정규화와 UTF-8 자르기 전에 처리할 입력 길이 한도. */
    private static final int MAX_CHARS = 65536;
    /** Password byte encoding required by the PDF security handler. / PDF 보안 처리기가 요구하는 암호 인코딩. */
    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** Prevents construction of the password helper. / 암호 도우미의 인스턴스 생성을 막는다. */
    private PdfPassword() {
    }

    /** Applies SASLprep mappings, Unicode 3.2 normalization and BiDi, and truncates UTF-8 bytes. / SASLprep 매핑과 Unicode 3.2 정규화·양방향 규칙을 적용한 뒤 UTF-8 바이트를 자른다.
     * @param password user-provided characters or null for an empty password / 사용자에게 받은 문자 또는 빈 암호이면 null
     * @return prepared password bytes, which the caller should clear after use / 준비한 암호 바이트. 호출자가 사용 후 지운다.
     * @throws IOException on cancellation, preparation error or excessive input size / 중단·전처리 오류·입력 길이 한도 초과 시
     */
    static byte[] prepare(char[] password) throws IOException {
        PdfInput.checkInterrupted();
        if (password == null || password.length == 0) {
            return new byte[0];
        }
        if (password.length > MAX_CHARS) {
            throw new PdfException(PdfException.Kind.LIMIT_EXCEEDED, "PDF password exceeds the preparation budget");
        }
        String prepared = normalize(password);
        verify(prepared);
        byte[] bytes = prepared.getBytes(UTF8);
        if (bytes.length <= MAX_BYTES) {
            return bytes;
        }
        byte[] truncated = Arrays.copyOf(bytes, MAX_BYTES);
        Arrays.fill(bytes, (byte) 0);
        return truncated;
    }

    /** Maps RFC 4013 spaces and deletions, then applies Unicode 3.2 NFKC. / RFC 4013의 공백과 삭제를 매핑한 뒤 Unicode 3.2 NFKC를 적용한다.
     * @param password source Unicode input / 원본 유니코드 입력
     * @return mapped and normalized string / 매핑하고 정규화한 문자열
     * @throws IOException on cancellation / 중단되었을 때
     */
    private static String normalize(char[] password) throws IOException {
        StringBuilder result = new StringBuilder(password.length);
        StringBuilder assigned = new StringBuilder();
        int offset = 0;
        int check = 0;
        // 비교용 암호에서 Unicode 3.2 미할당 문자는 경계로 두어 이후 판본의 분해 규칙을 적용하지 않는다.
        while (offset < password.length) {
            if (offset >= check) {
                PdfInput.checkInterrupted();
                check = offset + 4096;
            }
            int point = Character.codePointAt(password, offset, password.length);
            offset += Character.charCount(point);
            if (contains(PdfStringprepData.REMOVE, point)) {
                continue;
            }
            if (contains(PdfStringprepData.SPACES, point)) {
                assigned.append(' ');
            } else if (contains(PdfStringprepData.UNASSIGNED, point)) {
                appendNormalized(result, assigned);
                result.appendCodePoint(point);
            } else {
                assigned.appendCodePoint(normalization32(point));
            }
        }
        appendNormalized(result, assigned);
        return result.toString();
    }

    /** Appends normalized assigned characters and clears the run for reuse. / 정규화한 할당 문자를 추가한 뒤 다음 구간을 위해 버퍼를 비운다.
     * @param result complete normalized result / 완성 중인 정규화 결과
     * @param assigned run of assigned code points / 할당한 코드 포인트의 구간
     */
    private static void appendNormalized(StringBuilder result, StringBuilder assigned) {
        if (assigned.length() != 0) {
            result.append(Normalizer.normalize(assigned, Normalizer.Form.NFKC));
            assigned.setLength(0);
        }
    }

    /** Restores the Unicode 3.2 mappings later changed by Unicode Corrigendum 4. / 이후 Unicode Corrigendum 4에서 변경한 코드 포인트의 Unicode 3.2 매핑을 복원한다.
     * @param point original code point / 원래 코드 포인트
     * @return code point with the Unicode 3.2 decomposition / Unicode 3.2 분해 값을 적용한 코드 포인트
     */
    private static int normalization32(int point) {
        switch (point) {
            case 0x2F868: return 0x2136A;
            case 0x2F874: return 0x5F33;
            case 0x2F91F: return 0x43AB;
            case 0x2F95F: return 0x7AAE;
            case 0x2F9BF: return 0x4D57;
            default: return point;
        }
    }

    /** Rejects prohibited characters and invalid right-to-left password strings. / 금지 문자와 잘못된 오른쪽에서 왼쪽 방향의 암호를 거부한다.
     * @param text mapped and normalized text / 매핑 및 정규화한 텍스트
     * @throws IOException on validation failure or cancellation / 검증 실패 또는 중단 시
     */
    private static void verify(String text) throws IOException {
        boolean hasRight = false;
        boolean hasLeft = false;
        int offset = 0;
        int check = 0;
        // 출력 금지 범위와 문자열 전체의 양방향 속성을 Unicode 3.2 표로 확인한다.
        while (offset < text.length()) {
            if (offset >= check) {
                PdfInput.checkInterrupted();
                check = offset + 4096;
            }
            int point = text.codePointAt(offset);
            if (contains(PdfStringprepData.PROHIBITED, point)) {
                throw new PdfException(PdfException.Kind.PASSWORD_REQUIRED, "PDF password contains a prohibited SASLprep character");
            }
            hasRight |= contains(PdfStringprepData.RIGHT_TO_LEFT, point);
            hasLeft |= contains(PdfStringprepData.LEFT_TO_RIGHT, point);
            offset += Character.charCount(point);
        }
        if (hasRight && (hasLeft || !contains(PdfStringprepData.RIGHT_TO_LEFT, text.codePointAt(0))
                || !contains(PdfStringprepData.RIGHT_TO_LEFT, text.codePointBefore(text.length())))) {
            throw new PdfException(PdfException.Kind.PASSWORD_REQUIRED, "PDF password violates SASLprep bidirectional rules");
        }
    }

    /** Searches a table of sorted inclusive range pairs. / 정렬된 닫힌 범위 쌍으로 이루어진 표를 검색한다.
     * @param ranges flattened start and end pairs / 한 배열에 담은 시작·끝 경계 쌍
     * @param point candidate code point / 후보 코드 포인트
     * @return true if the point is in the table / 코드 포인트가 표에 있으면 true
     */
    private static boolean contains(int[] ranges, int point) {
        int low = 0;
        int high = ranges.length / 2;
        // 중간 범위보다 앞에 있는지 뒤에 있는지 비교해 탐색 구간을 줄인다.
        while (low < high) {
            int middle = (low + high) >>> 1;
            int start = middle * 2;
            if (point < ranges[start]) {
                high = middle;
            } else if (point > ranges[start + 1]) {
                low = middle + 1;
            } else {
                return true;
            }
        }
        return false;
    }
}
