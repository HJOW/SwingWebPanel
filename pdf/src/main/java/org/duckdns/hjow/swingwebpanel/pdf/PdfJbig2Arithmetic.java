package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Reads JBIG2 MQ block boundaries and Annex A arithmetic integer procedures. / JBIG2 MQ 블록 경계와 부속서 A의 산술 정수 부호를 읽는다. */
final class PdfJbig2Arithmetic {
    /** Suffix widths in order of magnitude class in Figure A.1. / 그림 A.1의 크기 등급 순서인 접미 비트 너비. */
    private static final int[] WIDTHS = { 2, 4, 6, 8, 12, 32 };
    /** Initial magnitude in each class. / 각 등급의 시작 절대값. */
    private static final int[] BASES = { 0, 4, 20, 84, 340, 4436 };
    /** Maximum symbol ID length, limiting IAID to one MiB of contexts. / IAID 확률 문맥을 1 MiB까지 허용하는 최대 심벌 ID 길이. */
    private static final int MAX_ID_BITS = 20;

    /** Disallows an instance of the arithmetic utility. / 산술 도우미의 인스턴스 생성을 막는다. */
    private PdfJbig2Arithmetic() {
    }

    /** Opens a bounded arithmetic block that ends in the T.88 FLUSH marker. / T.88 FLUSH 종료 표식으로 끝나는 한정 산술 블록을 연다.
     * @param input compressed block without following fields / 후속 필드를 뺀 압축 블록
     * @return newly initialized arithmetic decoder / 새로 초기화한 산술 디코더
     * @throws PdfException if the block lacks its declared termination / 블록에 선언한 종료 표식이 없을 때
     */
    static PdfMqDecoder open(Cursor input) throws PdfException {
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
    static void finish(Cursor input, PdfMqDecoder decoder) throws PdfException {
        int marker = decoder.markerOffset();
        if (marker >= 0 && marker != input.end - 2) {
            throw PdfLexer.error("Premature PDF JBIG2 arithmetic termination marker", marker);
        }
        input.skip(input.remaining());
    }

    /** Maintains the probability history of one signed integer field such as IADW. / IADW처럼 부호 있는 정수 필드 하나의 확률 이력을 유지한다. */
    static final class IntegerContext {
        /** Independent states indexed by the nine-bit PREV register. / 9비트 PREV 레지스터를 색인으로 쓰는 독립 상태. */
        private final byte[] probabilities = new byte[512];

        /** Starts with a fresh probability context set. / 새 확률 문맥을 초기화한다. */
        IntegerContext() {
        }

        /** Decodes an Annex A.2 signed magnitude with this field's adaptive probability states. / 이 필드의 적응 확률 상태로 부속서 A.2의 부호와 크기를 읽는다.
         * @param decoder shared arithmetic block for this segment / 이 세그먼트의 공용 산술 블록
         * @return signed magnitude, or the OOB sentinel for negative zero / 부호를 적용한 크기, 음의 0은 OOB 표시
         */
        long decode(PdfMqDecoder decoder) {
            int sign = decoder.decode(probabilities, 1);
            int previous = 2 | sign;
            int group = 0;
            // 크기 접두어의 연속 1은 더 넓은 접미 범위를 선택한다.
            while (group < WIDTHS.length - 1) {
                int bit = decoder.decode(probabilities, previous);
                previous = previous << 1 | bit;
                if (bit == 0) {
                    break;
                }
                group++;
            }
            long suffix = 0;
            // 선행 1은 유지하고 실제로 직전에 읽은 비트만 문맥에 넣는다.
            for (int i = 0; i < WIDTHS[group]; i++) {
                int bit = decoder.decode(probabilities, previous);
                suffix = suffix << 1 | bit;
                previous = ((previous << 1 | bit) & 511) | (previous & 256);
            }
            long magnitude = BASES[group] + suffix;
            if (sign == 0) {
                return magnitude;
            }
            return magnitude == 0 ? PdfJbig2.OOB : -magnitude;
        }
    }

    /** Keeps IAID probabilities distinct from other fields and from other symbol ID streams. / IAID 확률을 다른 필드 및 다른 심벌 ID 스트림과 분리해 보관한다. */
    static final class IdentifierContext {
        /** Number of coded bits per symbol ID. / 심벌 ID마다 인코딩한 비트 수. */
        private final int width;
        /** One probability state per subtree prefix. / 하위 트리 접두어마다 확률 상태 하나. */
        private final byte[] probabilities;

        /** Reserves IAID contexts for the given symbol ID width. / 지정한 심벌 ID 너비에 대한 IAID 문맥을 확보한다.
         * @param width coded identifier bit count / 인코딩한 식별자의 비트 수
         * @param offset source location for a length error / 길이 오류를 표시할 원본 위치
         * @throws PdfException if the identifier width is out of range / 식별자 너비가 범위를 벗어날 때
         */
        IdentifierContext(int width, int offset) throws PdfException {
            if (width < 0 || width > MAX_ID_BITS) {
                throw PdfLexer.limit("PDF JBIG2 IAID length exceeds its limit", offset);
            }
            this.width = width;
            probabilities = new byte[1 << width];
        }

        /** Reads one fixed-width adaptive symbol identifier. / 너비가 고정된 적응 부호화 심벌 식별자 하나를 읽는다.
         * @param decoder current arithmetic block / 현재 산술 블록
         * @return decoded unsigned ID, including zero for an implicit ID / 부호 없는 해석한 ID, 암시 ID면 0
         */
        int decode(PdfMqDecoder decoder) {
            int previous = 1;
            // IAID는 부호 있는 정수 문맥과 달리 식별자의 모든 선행 비트를 보존한다.
            for (int i = 0; i < width; i++) {
                previous = previous << 1 | decoder.decode(probabilities, previous);
            }
            return previous - probabilities.length;
        }
    }
}
