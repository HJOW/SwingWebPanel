package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 packet-header fields and persistent tag trees. / JPEG 2000 패킷 머리부 필드와 상태가 유지되는 태그 트리를 검사한다. */
public final class PdfJpxPacketBitsTest {
    /** Creates packet-header and tag-tree tests. / 패킷 머리부와 태그 트리 시험을 만든다. */
    public PdfJpxPacketBitsTest() {
    }

    /** Checks Table B.5's successive inclusion and zero-plane tag trees and packet fields. / 표 B.5의 연속 패킷 포함·0 평면 태그 트리와 필드를 검사한다.
     * @throws PdfException if a valid field cannot be read / 유효한 필드를 읽지 못했을 때
     */
    public void testItuPacketHeaderExample() throws PdfException {
        PdfJpxTagTree includes = new PdfJpxTagTree(3, 2);
        PdfJpxTagTree zero = new PdfJpxTagTree(3, 2);
        PdfJpxPacketBits first = new PdfJpxPacketBits(cursor(0xF1, 0xF0, 0x96, 0x88, 0x00));
        Check.equal(1, first.bit(), "layer zero has data");
        Check.equal(0, includes.below(0, 0, 1, first), "upper left block included at layer zero");
        Check.equal(3, zero.below(0, 0, 37, first), "upper left coefficient has three zero planes");
        Check.equal(3, first.passes(), "three passes");
        Check.equal(3, first.lengthBits(3), "unchanged Lblock");
        Check.equal(4, first.read(4), "first block body length");
        Check.equal(0, includes.below(1, 0, 1, first), "second block included at layer zero");
        Check.equal(4, zero.below(1, 0, 37, first), "shared zero-plane prefix, new leaf value");
        Check.equal(2, first.passes(), "two passes");
        Check.equal(4, first.lengthBits(3), "incremented Lblock");
        Check.equal(4, first.read(5), "second block body length");
        Check.equal(-1, includes.below(2, 0, 1, first), "upper right block deferred");
        Check.equal(-1, includes.below(0, 1, 1, first), "lower left block deferred");
        Check.equal(-1, includes.below(1, 1, 1, first), "lower middle block deferred");
        Check.equal(-1, includes.below(2, 1, 1, first), "known parent bounds the lower right block");
        first.align();

        PdfJpxPacketBits next = new PdfJpxPacketBits(cursor(0xF1, 0x49, 0x86, 0x31, 0x00));
        Check.equal(1, next.bit(), "layer one has data");
        Check.equal(1, next.bit(), "upper left included again");
        Check.equal(3, next.passes(), "upper left pass count");
        Check.equal(3, next.lengthBits(3), "upper left retains Lblock");
        Check.equal(10, next.read(4), "upper left length");
        Check.equal(0, next.bit(), "upper middle excluded this layer");
        Check.equal(-1, includes.below(2, 0, 2, next), "upper right deferred");
        Check.equal(-1, includes.below(0, 1, 2, next), "lower left deferred");
        Check.equal(1, includes.below(1, 1, 2, next), "lower middle first included in next layer");
        Check.equal(3, zero.below(1, 1, 37, next), "shared three zero planes");
        Check.equal(1, next.passes(), "lower middle pass count");
        Check.equal(3, next.lengthBits(3), "lower middle Lblock");
        Check.equal(1, next.read(3), "lower middle length");
        Check.equal(1, includes.below(2, 1, 2, next), "lower right first included in next layer");
        Check.equal(6, zero.below(2, 1, 37, next), "six zero planes from separate branch");
        Check.equal(1, next.passes(), "lower right pass count");
        Check.equal(3, next.lengthBits(3), "lower right Lblock");
        Check.equal(2, next.read(3), "lower right length");
        next.align();
    }

    /** Checks all pass-count prefix groups and the mandatory bit stuffing after FF. / 모든 패스 수 접두부 그룹과 FF 뒤 의무 채움을 검사한다.
     * @throws PdfException if a valid field cannot be read / 유효한 필드를 읽지 못했을 때
     */
    public void testPassCountsAndByteStuffing() throws PdfException {
        PdfJpxCursor encoded = cursor(0x59, 0xBD, 0xE0, 0xFF, 0x3F, 0xE0, 0x3F, 0xFF, 0x60, 0x32);
        PdfJpxPacketBits bits = new PdfJpxPacketBits(encoded);
        // 짧은 값과 중간·긴 접두부의 최솟값과 최댓값을 확인한다.
        for (int expected : new int[] { 1, 2, 3, 4, 5, 6, 36, 37, 164 }) {
            Check.equal(expected, bits.passes(), "packet pass boundary " + expected);
        }
        bits.align();
        Check.equal(0x32, encoded.u8(), "next byte belongs to the packet body");
        encoded = cursor(0xFF, 0x00, 0xEA);
        bits = new PdfJpxPacketBits(encoded);
        Check.equal(255, bits.read(8), "all ones in last header byte before stuffing");
        bits.align();
        Check.equal(0xEA, encoded.u8(), "alignment consumes the mandatory stuffed zero");
        rejectStuffing(cursor(0xFF), "Truncated PDF JPEG 2000");
        rejectStuffing(cursor(0xFF, 0x80), "packet header stuffing");
    }

    /** Checks that an excessive unary width or missing tag-tree bit is rejected. / 과도한 단항 너비나 누락된 태그 트리 비트를 거부하는지 검사한다.
     * @throws PdfException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    public void testInvalidLengthsAndTagTreeData() throws PdfException {
        try {
            new PdfJpxPacketBits(cursor(0x80)).lengthBits(31);
            Check.fail("Accepted an excessive packet length bit count");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, error.getKind(), "packet length work limit");
        }
        try {
            PdfJpxTagTree tree = new PdfJpxTagTree(1, 1);
            tree.below(0, 0, 3, new PdfJpxPacketBits(cursor()));
            Check.fail("Accepted a missing tag-tree byte");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "Truncated PDF JPEG 2000", "missing tag-tree data diagnosis");
        }
    }

    /** Reads a leading zero count larger than the one-byte RGN shift field. / 1바이트 RGN 이동 필드보다 큰 선행 0 평면 수를 읽는다.
     * @throws PdfException if a valid tag value cannot be decoded / 유효한 태그 값을 해석하지 못했을 때
     */
    public void testTagTreeWithMaxshiftLeadingZeros() throws PdfException {
        byte[] bits = new byte[36];
        bits[35] = 4;
        PdfJpxTagTree tree = new PdfJpxTagTree(1, 1);
        Check.equal(285, tree.below(0, 0, PdfJpxTagTree.PLANE_LIMIT, new PdfJpxPacketBits(new PdfJpxCursor(bits))),
                "leading zero planes can include the ROI shift in addition to the band range");
    }

    /** Creates a header byte cursor from unsigned byte literals. / 부호 없는 바이트 값으로 머리부 바이트 커서를 만든다.
     * @param values unsigned byte literals / 부호 없는 바이트 값
     * @return cursor for the sample / 표본 커서
     */
    private static PdfJpxCursor cursor(int... values) {
        byte[] data = new byte[values.length];
        // 각 표본 수치를 바이트로 저장한다.
        for (int i = 0; i < values.length; i++) {
            data[i] = (byte) values[i];
        }
        return new PdfJpxCursor(data);
    }

    /** Checks rejection of malformed padding after FF. / FF 뒤의 잘못된 패딩을 거부하는지 확인한다.
     * @param cursor incomplete or malformed stuffed bytes / 불완전하거나 잘못 채운 바이트
     * @param message expected error description / 기대 오류 설명
     * @throws PdfException on an unexpected error reading the complete prefix / 완전한 접두부를 읽는 중 예상 밖 오류 시
     */
    private static void rejectStuffing(PdfJpxCursor cursor, String message) throws PdfException {
        PdfJpxPacketBits bits = new PdfJpxPacketBits(cursor);
        bits.read(8);
        try {
            bits.align();
            Check.fail("Accepted malformed padding byte");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), message, "stuffing diagnosis");
        }
    }
}
