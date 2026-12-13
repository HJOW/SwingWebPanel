package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.List;

/** Reads optional JPEG 2000 tile-part packet length indexes. / 선택 JPEG 2000 타일 부분 패킷 길이 색인을 읽는다. */
final class PdfJpxPacketLengths {
    /** PLT payload ranges indexed by marker sequence, with null for absent indexes. / 마커 순번으로 찾는 PLT 본문 구간, 없는 색인은 null. */
    private final PdfJpxCursor[] fragments;
    /** Index of the next fragment with unread packet lengths. / 읽지 않은 패킷 길이가 있는 다음 조각 색인. */
    private int next;

    /** Starts an iterator over the ordered fragment indexes. / 정렬한 조각 색인의 순회를 시작한다.
     * @param fragments packet length ranges by marker index / 마커 색인별 패킷 길이 바이트 구간
     */
    private PdfJpxPacketLengths(PdfJpxCursor[] fragments) {
        this.fragments = fragments;
    }

    /** Reads one tile part's PLT markers without copying their payloads. / 본문을 복사하지 않고 타일 부분의 PLT 마커를 읽는다.
     * @param segments tile-part supplemental segments / 타일 부분의 추가 세그먼트
     * @return packet-length iterator, or null when PLT is absent / 패킷 길이 순회, PLT가 없으면 null
     * @throws PdfException on duplicate indexes or empty length lists / 색인 중복 또는 빈 길이 목록 시
     */
    static PdfJpxPacketLengths read(List<PdfJpxCodestream.Segment> segments) throws PdfException {
        PdfJpxCursor[] list = null;
        // 주석이나 외부 머리부와 섞여 있어도 PLT만 색인으로 찾아온다.
        for (PdfJpxCodestream.Segment segment : segments) {
            if (segment.code != 0xFF58) {
                continue;
            }
            if (list == null) {
                list = new PdfJpxCursor[256];
            }
            PdfJpxCursor fields = segment.fields.copy();
            int index = fields.u8();
            if (list[index] != null || fields.remaining() == 0) {
                throw PdfLexer.error("Invalid or duplicate PDF JPEG 2000 PLT fragment", fields.position() - 1);
            }
            list[index] = fields;
        }
        return list == null ? null : new PdfJpxPacketLengths(list);
    }

    /** Determines whether another packet length remains in this part. / 이 부분에 읽을 패킷 길이가 더 있는지 확인한다.
     * @return true if the table declares another packet / 표에 다음 패킷 선언이 있으면 true
     */
    boolean hasNext() {
        // 비어 있거나 다 읽은 조각을 넘어간다.
        while (next < fragments.length && (fragments[next] == null || fragments[next].remaining() == 0)) {
            next++;
        }
        return next < fragments.length;
    }

    /** Compares the next declared length with the packet bytes just consumed. / 다음 선언 길이와 방금 소비한 패킷 바이트 수를 대조한다.
     * @param actual actual consumed byte count, including any inline header and SOP / 인라인 머리부와 SOP를 포함한 실제 소비 바이트 수
     * @param offset first byte of the packet body or inline packet / 패킷 본문 또는 인라인 패킷의 첫 바이트 위치
     * @throws PdfException on truncated or mismatched PLT data / PLT 데이터가 잘렸거나 일치하지 않을 때
     */
    void check(int actual, int offset) throws PdfException {
        if (!hasNext()) {
            throw PdfLexer.error("Missing PDF JPEG 2000 PLT entry for packet", offset);
        }
        PdfJpxCursor fields = fragments[next];
        long length = 0;
        int value;
        int groups = 0;
        // 각 바이트의 상위 비트가 1이면 같은 PLT 조각의 다음 7비트를 읽는다.
        do {
            if (++groups > 5 || fields.remaining() == 0) {
                throw PdfLexer.error("Truncated or oversized PDF JPEG 2000 PLT length", fields.position());
            }
            value = fields.u8();
            length = length << 7 | (value & 127);
        } while ((value & 128) != 0);
        if (length != actual) {
            throw PdfLexer.error("PDF JPEG 2000 packet length disagrees with PLT", offset);
        }
    }
}
