package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies PDF-embedded JBIG2 framing and dependency checks. / PDF 내장 JBIG2의 프레이밍과 의존 관계 검증을 시험한다. */
public final class PdfJbig2SegmentTest {
    /** Empty payload for a framing-only fixture. / 프레이밍 전용 시험의 빈 본문. */
    private static final byte[] EMPTY = new byte[0];

    /** Creates the segment format tests. / 세그먼트 형식 시험을 만든다. */
    public PdfJbig2SegmentTest() {
    }

    /** Reads the split global and page headers of the PDF specification's opening example. / PDF 규격 앞부분 예제의 전역 및 쪽 머리부를 읽는다.
     * @throws IOException if the published example cannot be read / 규격 예제를 읽을 수 없을 때
     */
    public void testPdfSpecificationExample() throws IOException {
        byte[] globals = PdfJpxTileSamplesTest.hex("0000000000010000000032000003fffdff02fefefe000000"
                + "01000000012ae225aea9a5a538b4d9999c5c8e56ef0f8727f2b53d4e37ef795cc5506dffac");
        byte[] page = PdfJpxTileSamplesTest.hex("0000000130000100000013" + "00000034000000420000000000000000400000"
                + "00000002062000010000001e" + "0000003400000042000000000000000002" + "00100000000231db51ce51ffac");
        PdfJbig2Segment[] segments = PdfJbig2Segment.read(page, globals);
        Check.equal(3, segments.length, "global dictionary, page information and image region");
        Check.equal(50, segments[0].data().remaining(), "global dictionary data size");
        Check.equal(52, segments[1].data().read(4), "page width from its information segment");
        Check.equal(52, segments[2].data().read(4), "region starts with its width");
        Check.isTrue(segments[2].references[0] == segments[0], "text region resolves the global dictionary");
    }

    /** Handles all reference width boundaries and extended counts out of stream order. / 스트림 순서와 관계없이 모든 참조 너비 경계와 확장 참조 수를 읽는다.
     * @throws IOException if the generated segment graph cannot be assembled / 생성한 세그먼트 그래프를 구성할 수 없을 때
     */
    public void testReferenceWidthsAndExtendedCount() throws IOException {
        byte[] globals = PdfJpxPacketRoutingTest.join(
                segment(2, 0, 0, EMPTY, 1), segment(8, 0, 0, EMPTY, 1), segment(7, 0, 0, EMPTY, 1),
                segment(6, 0, 0, EMPTY, 1), segment(5, 0, 0, EMPTY, 1), segment(4, 0, 0, EMPTY, 1),
                segment(3, 0, 0, EMPTY, 1), segment(255, 0, 0, EMPTY, 1),
                segment(256, 0, 0, EMPTY, 1, 255), segment(257, 0, 0, EMPTY, 2, 256),
                segment(65536, 0, 0, EMPTY, 2, 257), segment(65537, 0, 0, EMPTY, 4, 65536),
                segment(0xffffffffL, 0, 0, EMPTY, 4, 65537));
        byte[] text = segment(65538, 6, 1025, new byte[] { 77 }, 4, 8, 2, 7, 6, 5, 4, 3, 255, 65537);
        byte[] info = segment(1, 48, 1025, EMPTY, 1);
        PdfJbig2Segment[] parsed = PdfJbig2Segment.read(PdfJpxPacketRoutingTest.join(text, info), globals);
        PdfJbig2Segment region = parsed[parsed.length - 2];
        Check.equal(9, region.references.length, "extended count crosses a retention byte boundary");
        Check.equal(1025, region.page, "page association spans four bytes");
        Check.equal(65537, region.references[8].number, "four-byte reference retains its high bits");
        Check.equal(65536, region.references[8].references[0].number, "first four-byte width boundary");
        PdfJbig2Segment oneByte = region.references[8].references[0].references[0].references[0];
        Check.equal(256, oneByte.number, "256 still permits one-byte references");
        Check.equal(255, oneByte.references[0].number, "largest index in a one-byte reference");
        Check.equal(8, region.references[0].number, "references keep their original field order");
        Check.equal(77, region.data().read(1), "data range starts after all variable-size header fields");
        Check.equal(0xffffffffL, parsed[parsed.length - 1].number, "segment IDs are unsigned");
    }

    /** Finds both streaming terminators and leaves the following segment boundary intact. / 두 종류의 스트리밍 종료 표식을 찾고 다음 세그먼트의 경계를 유지한다.
     * @throws IOException if the framing fixture cannot be written or read / 프레이밍 시험 자료를 기록하거나 읽을 수 없을 때
     */
    public void testStreamingTerminatorAndRowCount() throws IOException {
        byte[] arithmetic = PdfJpxTileSamplesTest.hex("000000080000000900000000000000000000ffac0000000000000cffac00000003");
        byte[] mmr = PdfJpxTileSamplesTest.hex("000000080000000900000000000000000001f0010010000000000002");
        byte[] page = PdfJpxPacketRoutingTest.join(segment(1, 48, 1, EMPTY, 1),
                streaming(2, 38, arithmetic), streaming(3, 38, mmr), segment(4, 50, 1, EMPTY, 1));
        PdfJbig2Segment[] parsed = PdfJbig2Segment.read(page, null);
        Check.equal(4, parsed.length, "both streaming payloads preserve their successor");
        Check.equal(3, parsed[1].rows, "arithmetic row count at the terminator");
        Check.equal(2, parsed[2].rows, "MMR row count at the terminator");
        Check.equal(0, parsed[3].data().remaining(), "next fixed segment starts at the right byte");
        Check.equal(arithmetic.length - 4, parsed[1].data().remaining(), "row field is excluded from the codec payload");
        arithmetic[arithmetic.length - 1] = 10;
        reject(PdfJpxPacketRoutingTest.join(segment(1, 48, 1, EMPTY, 1), streaming(2, 38, arithmetic)), null, "row count");
    }

    /** Rejects invalid page membership, segment numbering and forbidden standalone sections. / 잘못된 쪽 소속, 세그먼트 번호와 허용하지 않는 독립 파일 구역을 거부한다.
     * @throws IOException on unexpected fixture writing or reading failure / 예상 밖 시험 기록 또는 읽기 실패 시
     */
    public void testPageAndHeaderErrors() throws IOException {
        byte[] info = segment(1, 48, 1, EMPTY, 1);
        reject(PdfJpxPacketRoutingTest.join(info, info), null, "Duplicate PDF JBIG2 segment number");
        reject(PdfJpxPacketRoutingTest.join(info, segment(2, 48, 1, EMPTY, 1)), null, "Duplicate PDF JBIG2 page information");
        reject(PdfJpxPacketRoutingTest.join(info, segment(2, 36, 2, EMPTY, 1)), null, "page association");
        reject(PdfJpxPacketRoutingTest.join(info, segment(2, 36, 0, EMPTY, 1)), null, "page association");
        reject(info, segment(2, 36, 0, EMPTY, 1), "page association");
        reject(PdfJpxPacketRoutingTest.join(info, segment(0, 36, 1, EMPTY, 1)), null, "Missing PDF JBIG2 page information");
        reject(PdfJpxPacketRoutingTest.join(info, segment(2, 49, 1, EMPTY, 1)), null, "Standalone end segment");
        reject(PdfJpxPacketRoutingTest.join(info, segment(2, 33, 1, EMPTY, 1)), null, "Reserved PDF JBIG2 segment type");
        reject(PdfJpxPacketRoutingTest.join(info, PdfJpxTileSamplesTest.hex("0000000232a00100000000")), null, "referred-to segment count");
        reject(PdfJpxPacketRoutingTest.join(info, PdfJpxTileSamplesTest.hex("0000000232e0020001")), null, "Too many PDF JBIG2 segment references");
        reject(PdfJpxPacketRoutingTest.join(info, PdfJpxTileSamplesTest.hex("0000000232000100000002ff")), null, "segment length");
    }

    /** Rejects missing dependencies, reference type errors and repeated refinement of intermediate bitmaps. / 누락 참조, 참조 유형 오류와 같은 중간 비트맵의 반복 개선을 거부한다.
     * @throws IOException on unexpected fixture writing or reading failure / 예상 밖 시험 기록 또는 읽기 실패 시
     */
    public void testReferenceGraphErrors() throws IOException {
        byte[] info = segment(1, 48, 1, EMPTY, 1);
        byte[] intermediate = segment(2, 36, 1, EMPTY, 1);
        byte[] refine = segment(3, 40, 1, EMPTY, 1, 2);
        reject(PdfJpxPacketRoutingTest.join(info, segment(3, 6, 1, EMPTY, 1, 0)), null, "Missing or inaccessible");
        reject(PdfJpxPacketRoutingTest.join(info, segment(3, 6, 1, EMPTY, 1, 3)), null, "lower segment number");
        reject(PdfJpxPacketRoutingTest.join(info, segment(3, 6, 1, EMPTY, 1, 1)), null, "reference type");
        reject(PdfJpxPacketRoutingTest.join(info, segment(3, 22, 1, EMPTY, 1)), null, "reference count");
        reject(PdfJpxPacketRoutingTest.join(info, intermediate, refine, segment(4, 43, 1, EMPTY, 1, 2)), null,
                "Repeated reference to an intermediate");
    }

    /** Writes a synthetic fixed-length segment using the test's explicit reference width. / 시험에서 지정한 참조 너비로 고정 길이 세그먼트를 합성한다.
     * @param number segment number / 세그먼트 번호
     * @param type type field / 유형 필드
     * @param page page association / 쪽 연관 번호
     * @param data payload / 본문
     * @param width reference byte count / 참조 바이트 수
     * @param refs referred-to numbers / 참조하는 번호
     * @return complete segment / 완전한 세그먼트
     * @throws IOException on writing failure / 기록 실패 시
     */
    static byte[] segment(long number, int type, long page, byte[] data, int width, int... refs) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt((int) number);
        out.writeByte(type | (page > 255 ? 64 : 0));
        if (refs.length <= 4) {
            out.writeByte(refs.length << 5);
        } else {
            out.writeInt(0xe0000000 | refs.length);
            out.write(new byte[(refs.length + 8) / 8]);
        }
        // 해석기와 독립적으로 시험에서 선택한 길이만큼 각 번호를 기록한다.
        for (int ref : refs) {
            if (width == 1) {
                out.writeByte(ref);
            } else if (width == 2) {
                out.writeShort(ref);
            } else {
                out.writeInt(ref);
            }
        }
        if (page > 255) {
            out.writeInt((int) page);
        } else {
            out.writeByte((int) page);
        }
        out.writeInt(data.length);
        out.write(data);
        return bytes.toByteArray();
    }

    /** Replaces the fixed length to form an otherwise identical streaming header. / 고정 길이 필드를 바꾸어 나머지가 동일한 스트리밍 머리부를 만든다.
     * @param number segment number / 세그먼트 번호
     * @param type segment kind / 세그먼트 종류
     * @param data region data through the row count / 행 수까지 포함한 영역 데이터
     * @return complete streaming segment / 완전한 스트리밍 세그먼트
     * @throws IOException on writing failure / 기록 실패 시
     */
    private static byte[] streaming(int number, int type, byte[] data) throws IOException {
        byte[] segment = segment(number, type, 1, data, 1);
        // 길이 필드의 바이트 네 개를 모두 1로 채운다.
        for (int i = 7; i < 11; i++) {
            segment[i] = (byte) 255;
        }
        return segment;
    }

    /** Checks the reason a framing fixture is rejected. / 프레이밍 시험 자료를 거부하는 이유를 확인한다.
     * @param page image stream bytes / 이미지 스트림 바이트
     * @param globals optional global stream bytes / 선택 전역 스트림 바이트
     * @param diagnostic expected message fragment / 기대 메시지 조각
     * @throws IOException on unexpected decoding errors / 예상 밖 디코딩 오류 시
     */
    private static void reject(byte[] page, byte[] globals, String diagnostic) throws IOException {
        try {
            PdfJbig2Segment.read(page, globals);
            Check.fail("Accepted an invalid PDF JBIG2 segment graph");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "segment error diagnostic");
        }
    }
}
