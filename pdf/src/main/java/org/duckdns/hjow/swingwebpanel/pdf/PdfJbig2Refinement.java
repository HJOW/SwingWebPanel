package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Reconstructs a JBIG2 refinement bitmap using a previously decoded reference. / 이전에 디코딩한 참조로 JBIG2 개선 비트맵을 복원한다. */
final class PdfJbig2Refinement {
    /** Reference column offsets of the fixed samples in the two templates. / 두 템플릿의 고정 샘플 참조 열 변위. */
    private static final int[][] REFERENCE_COLUMNS = { { -1, 0, 1, -1, 0, 1, -1, 0, 1 }, { 0, -1, 0, 1, 0, 1 } };
    /** Corresponding reference row offsets in reading order. / 읽기 순서에 대응하는 참조 행 변위. */
    private static final int[][] REFERENCE_ROWS = { { -1, -1, -1, 0, 0, 0, 1, 1, 1 }, { -1, 0, 0, 0, 1, 1 } };
    /** Figure 14 and 15 prediction contexts with the center reference bit set. / 참조 중심 비트를 설정한 그림 14·15 예측 문맥. */
    private static final int[] TYPICAL = { 16, 8 };

    /** Reconstructed neighbor's adaptive column or its fixed nominal offset. / 복원한 이웃의 적응 열 또는 고정 기본 변위. */
    private final int currentX;
    /** Reconstructed neighbor's adaptive row or its fixed nominal offset. / 복원한 이웃의 적응 행 또는 고정 기본 변위. */
    private final int currentY;
    /** Effective reference column sampling positions. / 참조 열의 적용 샘플 위치. */
    private final int[] referenceColumns;
    /** Effective reference row sampling positions. / 참조 행의 적용 샘플 위치. */
    private final int[] referenceRows;
    /** Context index for prediction or negative if disabled. / 예측 문맥 색인, 비활성이면 음수. */
    private final int typical;

    /** Selects a refinement template and its optional adaptive samples. / 개선 템플릿과 선택 적응 샘플을 고른다.
     * @param template refinement template number / 개선 템플릿 번호
     * @param offsets four adaptive offsets for template zero, or empty for template one / 템플릿 0의 적응 변위 네 개, 템플릿 1이면 빈 배열
     * @param predict whether to apply typical pixel prediction / 전형 화소 예측을 적용하는지 여부
     * @param offset source location for a template error / 템플릿 오류를 표시할 원본 위치
     * @throws PdfException if the adaptive output location is not yet decoded / 적응 출력 위치가 아직 디코딩되지 않았을 때
     */
    PdfJbig2Refinement(int template, int[] offsets, boolean predict, int offset) throws PdfException {
        if (template < 0 || template > 1 || offsets.length != (template == 0 ? 4 : 0)) {
            throw PdfLexer.error("Invalid PDF JBIG2 refinement template", offset);
        }
        currentX = template == 0 ? offsets[0] : -1;
        currentY = template == 0 ? offsets[1] : -1;
        if (currentY > 0 || currentY == 0 && currentX >= 0) {
            throw PdfLexer.error("Invalid PDF JBIG2 refinement adaptive output pixel", offset);
        }
        referenceColumns = REFERENCE_COLUMNS[template].clone();
        referenceRows = REFERENCE_ROWS[template].clone();
        if (template == 0) {
            referenceColumns[0] = offsets[2];
            referenceRows[0] = offsets[3];
        }
        typical = predict ? TYPICAL[template] : -1;
    }

    /** Reads adaptive coordinates after the refinement template is known. / 개선 템플릿 선택 뒤의 적응 좌표를 읽는다.
     * @param input cursor at the first optional signed coordinate / 선택 부호 좌표의 첫 위치에 있는 커서
     * @param template refinement template number / 개선 템플릿 번호
     * @param typical whether to apply typical prediction / 전형 예측 적용 여부
     * @return configured refinement decoder / 구성된 개선 디코더
     * @throws PdfException on incorrect or missing coordinates / 좌표 오류 또는 누락 시
     */
    static PdfJbig2Refinement read(Cursor input, int template, boolean typical) throws PdfException {
        int offset = input.position;
        int[] coordinates = new int[template == 0 ? 4 : 0];
        // 13비트 템플릿에서만 출력 및 참조의 적응 변위를 읽는다.
        for (int i = 0; i < coordinates.length; i++) {
            coordinates[i] = (byte) input.read(1);
        }
        return new PdfJbig2Refinement(template, coordinates, typical, offset);
    }

    /** Allocates reset MQ contexts for this refinement template. / 이 개선 템플릿의 초기화된 MQ 문맥을 할당한다.
     * @return a caller-owned refinement context array / 호출자가 소유할 개선 문맥 배열
     */
    byte[] newContexts() {
        return new byte[1 << (4 + referenceColumns.length)];
    }

    /** Decodes a region using both its already written pixels and the adjusted reference. / 이미 기록한 화소와 위치를 조정한 참조를 사용해 개선 영역을 해석한다.
     * @param decoder current arithmetic code state / 현재 산술 부호 상태
     * @param states reset or inherited refinement contexts / 초기화했거나 상속한 개선 문맥
     * @param reference source bitmap / 참조 비트맵
     * @param width result width / 결과 너비
     * @param height result height / 결과 높이
     * @param dx signed horizontal displacement of the reference / 참조의 부호 있는 가로 변위
     * @param dy signed vertical displacement of the reference / 참조의 부호 있는 세로 변위
     * @return refined bitmap / 개선 비트맵
     * @throws IOException on an invalid context or bitmap size, or cancellation / 문맥 또는 비트맵 치수 오류나 작업 중단 시
     */
    PdfJbig2Bitmap decode(PdfMqDecoder decoder, byte[] states, PdfJbig2Bitmap reference, int width, int height, long dx, long dy)
            throws IOException {
        if (states.length != 1 << (4 + referenceColumns.length)) {
            throw PdfLexer.error("Invalid PDF JBIG2 refinement context size", decoder.position());
        }
        PdfJbig2Bitmap result = new PdfJbig2Bitmap(width, height, false);
        int prediction = 0;
        // 행을 위에서 아래로 해석하면서 SLTP의 차분으로 행의 예측 여부를 갱신한다.
        for (int y = 0; y < height; y++) {
            PdfInput.checkInterrupted();
            if (typical >= 0) {
                prediction ^= decoder.decode(states, typical);
            }
            long ry = (long) y - dy;
            // 참조의 3×3 예측 영역이 같을 때만 부호 결정을 생략한다.
            for (int x = 0; x < width; x++) {
                long rx = (long) x - dx;
                int value = prediction == 0 ? -1 : predicted(reference, rx, ry);
                if (value < 0) {
                    int context = context(result, reference, x, y, rx, ry);
                    value = decoder.decode(states, context);
                }
                result.set(x, y, value);
            }
        }
        return result;
    }

    /** Refines a symbol from shared arithmetic input or a bounded Huffman submember. / 공유 산술 입력 또는 허프만의 한정 하위 멤버로 심벌을 개선한다.
     * @param coding active symbol coding input / 활성 심벌 부호 입력
     * @param states shared refinement probabilities / 공유 개선 확률
     * @param reference base symbol bitmap / 원래 심벌 비트맵
     * @param width refined width / 개선 너비
     * @param height refined height / 개선 높이
     * @param dx reference displacement to the right / 참조의 오른쪽 변위
     * @param dy reference displacement downward / 참조의 아래쪽 변위
     * @param sizeTable Huffman table for the submember size / 하위 멤버 크기의 허프만 표
     * @param work shared decoding allowance / 공유 디코딩 작업 한도
     * @return refined symbol / 개선한 심벌
     * @throws IOException on invalid input, exhausted sample budget or cancellation / 입력 오류·샘플 한도 초과 또는 작업 중단 시
     */
    PdfJbig2Bitmap decodeSymbol(PdfJbig2Coding coding, byte[] states, PdfJbig2Bitmap reference, int width, int height,
            long dx, long dy, PdfJbig2Huffman sizeTable, PdfJbig2Work work) throws IOException {
        work.reserve((width + 1L) * height, coding.position());
        // 전체가 산술 부호이면 정수 필드에 이어 같은 산술 부호 위치에서 해석한다.
        if (coding.bits == null) {
            return decode(coding.mq, states, reference, width, height, dx, dy);
        }
        long length = coding.required(sizeTable, null);
        if (length < 0 || length > Integer.MAX_VALUE) {
            throw PdfLexer.error("Invalid PDF JBIG2 refinement member length", coding.position());
        }
        // 허프만 본문은 바이트 경계에서 정확히 지정한 MQ 구간만 분리한다.
        coding.bits.align();
        Cursor member = coding.bits.take((int) length);
        PdfMqDecoder mq = PdfJbig2Arithmetic.open(member);
        PdfJbig2Bitmap bitmap = decode(mq, states, reference, width, height, dx, dy);
        PdfJbig2Arithmetic.finish(member, mq);
        return bitmap;
    }

    /** Collects the output and reference pixel groups in the order of Figures 12 and 13. / 그림 12·13 순서로 출력 및 참조 화소 그룹을 모은다.
     * @param output already decoded portion of the refined bitmap / 이미 해석한 개선 비트맵 영역
     * @param reference base bitmap / 참조 비트맵
     * @param x current output column / 현재 출력 열
     * @param y current output row / 현재 출력 행
     * @param rx adjusted reference column / 조정한 참조 열
     * @param ry adjusted reference row / 조정한 참조 행
     * @return refinement probability context / 개선 확률 문맥
     */
    private int context(PdfJbig2Bitmap output, PdfJbig2Bitmap reference, int x, int y, long rx, long ry) {
        int value = output.sample(x + currentX, y + currentY) << 3 | output.sample(x, y - 1) << 2
                | output.sample(x + 1, y - 1) << 1 | output.sample(x - 1, y);
        // 기존 출력의 네 비트 뒤에 정렬한 참조 비트를 이어 붙인다.
        for (int i = 0; i < referenceColumns.length; i++) {
            value = value << 1 | reference.sample(rx + referenceColumns[i], ry + referenceRows[i]);
        }
        return value;
    }

    /** Finds a uniform 3-by-3 prediction neighborhood around a reference point. / 참조 위치 주위에서 값이 동일한 3×3 예측 이웃을 찾는다.
     * @param reference source bitmap / 참조 비트맵
     * @param x reference column / 참조 열
     * @param y reference row / 참조 행
     * @return predicted bit, or negative for a mixed neighborhood / 예측 비트, 이웃 값이 섞여 있으면 음수
     */
    private static int predicted(PdfJbig2Bitmap reference, long x, long y) {
        int center = reference.sample(x, y);
        // 중심과 다른 표본을 만나면 그 화소의 부호를 명시 해석한다.
        for (int dy = -1; dy <= 1; dy++) {
            // 참조 경계 밖은 같은 샘플 접근 규칙에 따라 흰색을 얻는다.
            for (int dx = -1; dx <= 1; dx++) {
                if (reference.sample(x + dx, y + dy) != center) {
                    return -1;
                }
            }
        }
        return center;
    }
}
