package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Reads T.88 Annex C Gray-coded bit planes as pattern indices. / T.88 부속서 C의 Gray 부호 비트 평면을 패턴 색인으로 읽는다. */
final class PdfJbig2Gray {
    /** Contains only static plane decoding operations. / 정적 평면 디코딩 연산만 담는다. */
    private PdfJbig2Gray() {
    }

    /** Reconstructs row-major pattern indices from the most significant plane to the least significant. / 최상위 평면부터 최하위까지 읽어 행 우선 패턴 색인을 복원한다.
     * @param input bounded payload for all bit planes / 전체 비트 평면에 한정한 본문
     * @param width number of grid columns / 격자 열 수
     * @param height number of grid rows / 격자 행 수
     * @param count number of dictionary patterns / 사전의 패턴 수
     * @param generic arithmetic template zero through three, or negative for MMR / 산술 템플릿 0~3, MMR이면 음수
     * @param skip optional bitmap of skipped grid cells / 생략할 격자 칸의 선택 비트맵
     * @param work shared decoding sample budget / 공유 디코딩 샘플 한도
     * @return a row-major array of dictionary indices / 사전 색인의 행 우선 배열
     * @throws IOException on malformed or excessive planes or on cancellation / 형식 오류·평면 한도 초과 또는 작업 중단 시
     */
    static int[] read(Cursor input, int width, int height, int count, int generic, PdfJbig2Bitmap skip,
            PdfJbig2Work work) throws IOException {
        int offset = input.position;
        long area = (long) width * height;
        if (area > PdfFilters.outputLimit() / 4) {
            throw PdfLexer.limit("PDF JBIG2 gray levels exceed the grid byte limit", offset);
        }
        int depth = Integer.SIZE - Integer.numberOfLeadingZeros(count - 1);
        work.reserve((area + height) * (1L + 2L * depth), offset);
        int[] levels = new int[(int) area];
        // 사전에 패턴이 하나이면 비트 평면이 없고 모든 색인은 0이다.
        if (depth == 0 && input.remaining() == 0) {
            return levels;
        }
        PdfMqDecoder mq = null;
        PdfJbig2Generic template = null;
        byte[] contexts = null;
        // 산술 평면들은 같은 부호 구간과 확률 상태를 공유한다.
        if (generic >= 0) {
            int[] adaptive = generic == 0 ? new int[] {3, -1, -3, -1, 2, -2, -2, -2}
                    : new int[] {generic == 1 ? 3 : 2, -1};
            template = new PdfJbig2Generic(generic, adaptive, false, offset);
            contexts = template.newContexts();
            mq = PdfJbig2Arithmetic.open(input);
        }
        // 높은 자리부터 읽고 바로 위의 복원 비트와 XOR하여 현재 자리를 추가한다.
        for (int bit = depth - 1; bit >= 0; bit--) {
            PdfJbig2Bitmap plane = mq == null ? PdfJbig2Bitmap.mmr(input, width, height, false)
                    : template.decode(mq, contexts, width, height, skip);
            int index = 0;
            // 비트맵의 각 행을 격자 배열의 같은 행과 맞춘다.
            for (int row = 0; row < height; row++) {
                PdfInput.checkInterrupted();
                // 종전 색인의 최하위 비트가 현재 자리의 기준이 된다.
                for (int column = 0; column < width; column++) {
                    int prefix = levels[index];
                    int binary = (prefix & 1) ^ plane.sample(column, row);
                    int level = (prefix << 1) | binary;
                    if (bit == 0 && level >= count) {
                        throw PdfLexer.error("PDF JBIG2 gray level exceeds its pattern dictionary", offset);
                    }
                    levels[index++] = level;
                }
            }
        }
        if (mq != null) {
            PdfJbig2Arithmetic.finish(input, mq);
        }
        if (input.remaining() != 0) {
            throw PdfLexer.error("Trailing data after PDF JBIG2 gray planes", input.position);
        }
        return levels;
    }
}
