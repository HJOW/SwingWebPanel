package org.duckdns.hjow.swingwebpanel.pdf;

/** Reads compact CFF1 INDEX objects using checked offset and data intervals. / 검증한 오프셋과 자료 구간에서 압축 CFF1 INDEX 객체를 읽는다. */
final class PdfCffIndex {
    /** Complete CFF byte region containing the INDEX. / INDEX를 포함한 전체 CFF 바이트 구간. */
    private final PdfSfnt.Table source;
    /** Object boundaries in the CFF region, including the final sentinel. / 최종 경계까지 포함하는 CFF 구간의 객체 위치. */
    private final int[] boundaries;
    /** First position following the INDEX data. / INDEX 자료 다음 첫 위치. */
    final int end;

    /** Reads the index offsets and verifies that all entries fit the enclosing data. / 색인 오프셋을 읽고 모든 항목이 상위 자료에 구간으로 들어가는지 검증한다.
     * @param source complete CFF table / 전체 CFF 표
     * @param start INDEX position / INDEX 위치
     * @throws PdfException when the offset array or data bounds are invalid / 오프셋 배열 또는 자료 경계가 잘못되었을 때
     */
    PdfCffIndex(PdfSfnt.Table source, int start) throws PdfException {
        this.source = source;
        int count = source.u16(start);
        boundaries = new int[count + 1];
        if (count == 0) {
            end = start + 2;
            return;
        }
        int width = source.u8(start + 2);
        if (width < 1 || width > 4) {
            throw PdfLexer.error("Invalid PDF CFF INDEX offset size", source.offset + start + 2);
        }
        int address = start + 3;
        int length = boundaries.length * width;
        source.check(address, length);
        int data = address + length - 1;
        long previous = 1;
        // 저장 오프셋은 1부터 시작하며 값이 감소하면 INDEX 구간이 잘못되었다.
        for (int i = 0; i < boundaries.length; i++) {
            long relative = 0;
            // 글꼴 INDEX가 지정한 너비로 빅 엔디언 오프셋을 읽는다.
            for (int j = 0; j < width; j++) {
                relative = (relative << 8) | source.u8(address++);
            }
            if (relative < previous || i == 0 && relative != 1) {
                throw PdfLexer.error("Invalid PDF CFF INDEX object offset", source.offset + address - width);
            }
            boundaries[i] = source.index(data + relative, address - width);
            previous = relative;
        }
        end = boundaries[count];
    }

    /** Counts indexed objects. / 색인화한 객체 수를 센다.
     * @return number of contained objects / 포함한 객체 수
     */
    int count() {
        return boundaries.length - 1;
    }

    /** Opens one already bounded INDEX object. / 경계 검증을 마친 INDEX 객체 하나를 연다.
     * @param item zero-based INDEX position / 0 기반 INDEX 위치
     * @return bounded data for the requested item / 요청 항목의 경계를 제한한 자료
     * @throws PdfException when the item is outside the index / 항목이 색인 범위 밖일 때
     */
    PdfSfnt.Table item(int item) throws PdfException {
        if (item < 0 || item >= count()) {
            throw PdfLexer.error("Invalid PDF CFF INDEX item", source.offset + end);
        }
        return source.slice(boundaries[item], boundaries[item + 1] - boundaries[item]);
    }
}
