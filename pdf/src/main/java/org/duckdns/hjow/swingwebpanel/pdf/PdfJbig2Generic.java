package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Decodes JBIG2 arithmetic generic bitmaps using T.88 §6.2.5 templates. / T.88 §6.2.5 템플릿으로 JBIG2 산술 일반 비트맵을 해석한다. */
final class PdfJbig2Generic {
    /** Nominal relative columns from Figures 3–6, in row and column order. / 그림 3~6의 행 및 열 순서로 지정한 기본 상대 열. */
    private static final int[][] COLUMNS = {
        { -2, -1, 0, 1, 2, -3, -2, -1, 0, 1, 2, 3, -4, -3, -2, -1 },
        { -1, 0, 1, 2, -2, -1, 0, 1, 2, 3, -3, -2, -1 },
        { -1, 0, 1, -2, -1, 0, 1, 2, -2, -1 },
        { -3, -2, -1, 0, 1, 2, -4, -3, -2, -1 }
    };
    /** Nominal relative rows in the same reading order. / 같은 읽기 순서로 지정한 기본 상대 행. */
    private static final int[][] ROWS = {
        { -2, -2, -2, -2, -2, -1, -1, -1, -1, -1, -1, -1, 0, 0, 0, 0 },
        { -2, -2, -2, -2, -1, -1, -1, -1, -1, -1, 0, 0, 0 },
        { -2, -2, -2, -1, -1, -1, -1, -1, 0, 0 },
        { -1, -1, -1, -1, -1, -1, 0, 0, 0, 0 }
    };
    /** Positions replaced by adaptive coordinates A1 through A4. / 적응 좌표 A1~A4가 대체하는 위치. */
    private static final int[][] ADAPTIVE = { { 11, 5, 4, 0 }, { 9 }, { 7 }, { 5 } };
    /** Row prediction contexts from Figures 8–11 in the same nominal reading order. / 그림 8~11의 행 예측 문맥을 동일한 기본 읽기 순서로 쓴 값. */
    private static final int[] TYPICAL = { 0x9b25, 0x0795, 0x00e5, 0x0195 };

    /** Effective columns, including the substituted adaptive locations. / 대체한 적응 위치를 포함한 적용 열. */
    private final int[] columns;
    /** Effective rows, including the substituted adaptive locations. / 대체한 적응 위치를 포함한 적용 행. */
    private final int[] rows;
    /** Context for row prediction or negative when prediction is disabled. / 전형 행 예측 문맥, 예측이 꺼져 있으면 음수. */
    private final int typical;

    /** Selects a fixed template and substitutes the requested adaptive points. / 고정 템플릿을 고르고 요청한 적응 위치를 대체한다.
     * @param template T.88 template number / T.88 템플릿 번호
     * @param adaptive successive signed horizontal and vertical offsets / 부호 있는 가로와 세로 변위 쌍
     * @param typicalPrediction whether to decode the row prediction flag / 행 예측 플래그를 디코딩할지 여부
     * @param offset input location for malformed adaptive coordinates / 잘못된 적응 위치의 입력 주소
     * @throws PdfException when the template number or adaptive positions are invalid / 템플릿 번호 또는 적응 위치가 잘못되었을 때
     */
    PdfJbig2Generic(int template, int[] adaptive, boolean typicalPrediction, int offset) throws PdfException {
        if (template < 0 || template >= COLUMNS.length || adaptive.length != 2 * ADAPTIVE[template].length) {
            throw PdfLexer.error("Invalid PDF JBIG2 generic region template", offset);
        }
        columns = COLUMNS[template].clone();
        rows = ROWS[template].clone();
        typical = typicalPrediction ? TYPICAL[template] : -1;
        // 템플릿의 각 적응 위치를 교체하되 현재 위치 전에 해석한 비트만 읽을 수 있게 한다.
        for (int i = 0; i < ADAPTIVE[template].length; i++) {
            int x = adaptive[2 * i];
            int y = adaptive[2 * i + 1];
            if (y > 0 || y == 0 && x >= 0) {
                throw PdfLexer.error("Invalid PDF JBIG2 generic adaptive pixel", offset + 2 * i);
            }
            int position = ADAPTIVE[template][i];
            columns[position] = x;
            rows[position] = y;
        }
    }

    /** Reads the encoded adaptive coordinates for a template. / 템플릿을 위해 인코딩한 적응 좌표를 읽는다.
     * @param input cursor at the first adaptive coordinate / 첫 적응 좌표에 있는 커서
     * @param template generic template field / 일반 영역 템플릿 필드
     * @param typicalPrediction whether to use typical row prediction / 전형 행 예측을 사용하는지 여부
     * @return the effective template / 적용 템플릿
     * @throws PdfException on missing or invalid coordinates / 좌표 누락 또는 오류 시
     */
    static PdfJbig2Generic read(Cursor input, int template, boolean typicalPrediction) throws PdfException {
        int offset = input.position;
        int[] adaptive = new int[template == 0 ? 8 : 2];
        // 좌표는 각각 부호 있는 1바이트이고 가로, 세로 순으로 반복한다.
        for (int i = 0; i < adaptive.length; i++) {
            adaptive[i] = (byte) input.read(1);
        }
        return new PdfJbig2Generic(template, adaptive, typicalPrediction, offset);
    }

    /** Reads the coding header and decodes the payload of a generic region segment. / 일반 영역 세그먼트의 부호화 머리부를 읽고 본문을 디코딩한다.
     * @param input payload after the common region header / 공통 영역 머리부 다음의 본문
     * @param width region width / 영역 너비
     * @param height actual row count / 실제 행 수
     * @param streaming whether the segment length was initially unknown / 처음에 세그먼트 길이를 몰랐는지 여부
     * @return completed generic region bitmap / 완성한 일반 영역 비트맵
     * @throws IOException on invalid headers, truncated data or cancellation / 머리부 오류·데이터 잘림 또는 중단 시
     */
    static PdfJbig2Bitmap readRegion(Cursor input, int width, int height, boolean streaming) throws IOException {
        int flags = (int) input.read(1);
        int index = flags >>> 1 & 3;
        boolean mmr = (flags & 1) != 0;
        if ((flags & 0xf0) != 0 || mmr && index != 0) {
            throw PdfLexer.error("Invalid PDF JBIG2 generic region flags", input.position - 1);
        }
        if (!mmr) {
            PdfJbig2Generic generic = read(input, index, (flags & 8) != 0);
            PdfMqDecoder decoder = openArithmetic(input);
            PdfJbig2Bitmap result = generic.decode(decoder, generic.newContexts(), width, height, null);
            checkArithmeticEnd(input, decoder);
            return result;
        }
        if (!streaming) {
            return PdfJbig2Bitmap.mmr(input, width, height, true);
        }
        // 스트리밍 종료의 두 0 바이트는 T.6의 EOFB와 별개로 붙는다.
        Cursor coded = input.take(input.remaining() - 2);
        PdfJbig2Bitmap bitmap = PdfJbig2Bitmap.mmr(coded, width, height, false);
        if (coded.remaining() != 0 || input.read(2) != 0) {
            throw PdfLexer.error("Invalid PDF JBIG2 MMR streaming end", coded.position);
        }
        return bitmap;
    }

    /** Opens a bounded arithmetic block that ends in the T.88 FLUSH marker. / T.88 FLUSH 종료 표식으로 끝나는 한정 산술 블록을 연다.
     * @param input compressed block without following fields / 후속 필드를 뺀 압축 블록
     * @return newly initialized arithmetic decoder / 새로 초기화한 산술 디코더
     * @throws PdfException if the block lacks its declared termination / 블록에 선언한 종료 표식이 없을 때
     */
    static PdfMqDecoder openArithmetic(Cursor input) throws PdfException {
        if (input.remaining() < 2 || (input.bytes[input.end - 2] & 255) != 255 || (input.bytes[input.end - 1] & 255) != 0xac) {
            throw PdfLexer.error("Missing PDF JBIG2 arithmetic termination marker", input.position);
        }
        return new PdfMqDecoder(input.bytes, input.position, input.remaining());
    }

    /** Detects a control marker inside a block and consumes the validated coded range. / 블록 내부의 제어 표식을 감지하고 검증한 부호화 구간을 소비한다.
     * @param input arithmetic block originally passed to the decoder / 산술 디코더에 전달한 원래 블록
     * @param decoder decoder that reconstructed the expected content / 기대한 내용을 복원한 디코더
     * @throws PdfException if a false marker stopped the block prematurely / 거짓 표식으로 블록이 조기에 끝났을 때
     */
    static void checkArithmeticEnd(Cursor input, PdfMqDecoder decoder) throws PdfException {
        int marker = decoder.markerOffset();
        if (marker >= 0 && marker != input.end - 2) {
            throw PdfLexer.error("Premature PDF JBIG2 arithmetic termination marker", marker);
        }
        input.skip(input.remaining());
    }

    /** Creates reset MQ contexts for this template. / 이 템플릿을 위해 초기화한 MQ 문맥을 만든다.
     * @return independent probability state / 독립적인 확률 상태
     */
    byte[] newContexts() {
        return new byte[1 << columns.length];
    }

    /** Reconstructs one region using the supplied entropy decoder and probability states. / 제공한 엔트로피 디코더와 확률 상태를 사용해 영역 하나를 복원한다.
     * @param decoder current arithmetic code state / 현재 산술 부호 상태
     * @param states reset or inherited generic probability contexts / 초기화하거나 상속한 일반 영역 확률 문맥
     * @param width region width / 영역 너비
     * @param height region height / 영역 높이
     * @param skip optional bitmap of pixels to leave at zero without decoding / 해석하지 않고 0으로 둘 선택 화소 비트맵
     * @return decoded black-is-one bitmap / 검정이 1인 해석한 비트맵
     * @throws IOException on inconsistent state, cancellation or exceeded bounds / 상태 불일치·중단 또는 한도 초과 시
     */
    PdfJbig2Bitmap decode(PdfMqDecoder decoder, byte[] states, int width, int height, PdfJbig2Bitmap skip) throws IOException {
        if (states.length != 1 << columns.length || skip != null && (skip.width != width || skip.height != height)) {
            throw PdfLexer.error("Invalid PDF JBIG2 generic context or skip bitmap", decoder.position());
        }
        PdfJbig2Bitmap bitmap = new PdfJbig2Bitmap(width, height, false);
        int prediction = 0;
        // 위에서 아래로 읽으며 각 행에서 전형 예측 상태를 갱신한다.
        for (int y = 0; y < height; y++) {
            PdfInput.checkInterrupted();
            if (typical >= 0) {
                prediction ^= decoder.decode(states, typical);
            }
            if (prediction != 0) {
                bitmap.repeatPreviousRow(y);
                continue;
            }
            // 명시 행은 왼쪽부터 한 비트씩 해석하고 건너뛰기 위치에는 부호 결정을 소비하지 않는다.
            for (int x = 0; x < width; x++) {
                if (skip == null || skip.sample(x, y) == 0) {
                    bitmap.set(x, y, decoder.decode(states, context(bitmap, x, y)));
                }
            }
        }
        return bitmap;
    }

    /** Collects the current neighborhood in the template's nominal reading order. / 원래 템플릿 읽기 순서로 현재 위치의 이웃 비트를 모은다.
     * @param bitmap previously decoded bits / 이전에 디코딩한 비트
     * @param x target column / 대상 열
     * @param y target row / 대상 행
     * @return arithmetic probability context index / 산술 확률 문맥 색인
     */
    private int context(PdfJbig2Bitmap bitmap, int x, int y) {
        int context = 0;
        // 적응 위치가 움직여도 부호 문맥에서의 비트 순서를 변경하지 않는다.
        for (int i = 0; i < columns.length; i++) {
            context = context << 1 | bitmap.sample(x + columns[i], y + rows[i]);
        }
        return context;
    }
}
