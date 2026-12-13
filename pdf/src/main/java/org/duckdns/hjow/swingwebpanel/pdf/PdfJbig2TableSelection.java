package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.List;

/** Selects standard or sequential user-defined Huffman tables for one JBIG2 segment. / JBIG2 세그먼트 하나에서 표준 또는 순차 사용자 정의 허프만 표를 선택한다. */
final class PdfJbig2TableSelection {
    /** Referred user tables in original segment header order. / 원래 세그먼트 머리부 순서의 참조 사용자 표. */
    private final List<PdfJbig2Huffman> custom;
    /** Source address of the table selection flags. / 표 선택 플래그의 원본 위치. */
    private final int offset;
    /** Index of the next unassigned user table. / 아직 할당하지 않은 다음 사용자 표의 색인. */
    private int next;

    /** Records the available tables and diagnostic source offset. / 사용 가능한 표와 진단할 원본 위치를 저장한다.
     * @param custom user table references in declaration order / 선언 순서의 사용자 표 참조
     * @param offset start of the selection flags / 선택 플래그 시작점
     */
    PdfJbig2TableSelection(List<PdfJbig2Huffman> custom, int offset) {
        this.custom = custom;
        this.offset = offset;
    }

    /** Resolves a selected table number or consumes the next user table. / 선택한 표 번호를 해석하거나 다음 사용자 표를 소비한다.
     * @param table standard table number, zero for a user table, or negative for a reserved value / 표준 표 번호, 사용자 표는 0, 예약 값은 음수
     * @param needsOutOfBand whether the field requires an OOB entry / 필드에 OOB 항목이 필요한지 여부
     * @return standard or referred table / 표준 또는 참조 표
     * @throws PdfException on a reserved selection, missing table or incompatible OOB entry / 예약 선택·표 누락 또는 호환되지 않는 OOB 항목 시
     */
    PdfJbig2Huffman choose(int table, boolean needsOutOfBand) throws PdfException {
        PdfJbig2Huffman selected;
        if (table > 0) {
            selected = PdfJbig2HuffmanTables.get(table);
        } else if (table == 0 && next < custom.size()) {
            selected = custom.get(next++);
        } else {
            throw PdfLexer.error("Invalid PDF JBIG2 Huffman table selection", offset);
        }
        if (selected.hasOutOfBand != needsOutOfBand) {
            throw PdfLexer.error("Incompatible PDF JBIG2 Huffman table out-of-band code", offset);
        }
        return selected;
    }

    /** Requires all referenced user tables to have a corresponding selection. / 모든 참조 사용자 표에 대응하는 선택이 있어야 한다.
     * @throws PdfException if a referred table remains unused / 참조 표가 사용되지 않은 채 남았을 때
     */
    void finish() throws PdfException {
        if (next != custom.size()) {
            throw PdfLexer.error("Unexpected PDF JBIG2 custom Huffman table reference", offset);
        }
    }
}
