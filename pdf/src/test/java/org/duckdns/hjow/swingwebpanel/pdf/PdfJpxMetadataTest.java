package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks bounded JPEG 2000 color, palette and channel metadata. / 범위를 제한한 JPEG 2000 색·팔레트·채널 메타데이터를 검사한다. */
public final class PdfJpxMetadataTest {
    /** Palette with two rows of unsigned eight-bit, signed ten-bit and unsigned 38-bit samples. / 8비트 부호 없는 값·10비트 부호 있는 값·38비트 부호 없는 값의 두 팔레트 행. */
    private static final String PALETTE = "0002030789250a03fd3fffffffff1401ff2000000001";
    /** Mapping from two components to two palette columns and one direct channel. / 두 성분에서 팔레트 열 두 개와 직접 채널 하나로의 매핑. */
    private static final String MAPPING = "000001000001000000000102";

    /** Creates container metadata tests. / 컨테이너 메타데이터 시험을 만든다. */
    public PdfJpxMetadataTest() {
    }

    /** Reads channel associations and a palette with different signed precisions. / 부호·정밀도가 다른 팔레트와 채널 연관을 읽는다.
     * @throws IOException if fixture metadata cannot be constructed or read / 시험 메타데이터를 만들거나 읽지 못했을 때
     */
    public void testPaletteChannelsAndSignedSampleWidths() throws IOException {
        PdfJpxMetadata metadata = metadata(2, box("pclr", PALETTE), box("cmap", MAPPING),
                box("cdef", "0003000200000001000000000002000100020000"));
        Check.equal(2, metadata.palette.entries.length, "palette entry count");
        Check.equal(3, metadata.palette.depths.length, "palette column count");
        Check.equal(0x89, metadata.palette.depths[1], "signed ten-bit column at declared precision");
        Check.equal(10, metadata.palette.entries[0][0], "first row first column");
        Check.equal(-3, metadata.palette.entries[0][1], "ten-bit sample uses two's-complement sign extension");
        Check.equal(511, metadata.palette.entries[1][1], "second signed value remains positive");
        Check.equal((1L << 38) - 1, metadata.palette.entries[0][2], "38-bit palette sample remains exact");
        Check.equal(1, metadata.mappings[1].component, "a channel can reference a different component");
        Check.equal(-1, metadata.mappings[1].column, "direct component mapping");
        Check.equal(2, metadata.mappings[2].column, "last channel uses palette column two");
        Check.equal(2, metadata.definitions[0].channel, "first color refers to the last mapped channel");
        Check.equal(2, metadata.definitions[2].role, "third definition marks premultiplied opacity");
        Check.equal(0, metadata.definitions[2].association, "opacity applies to the full image");
    }

    /** Sorts signed color priorities before comparing approximation ranks. / 부호 있는 색 우선순위를 정렬한 뒤 근사 등급을 대조한다.
     * @throws IOException if fixture metadata cannot be constructed or read / 시험 메타데이터를 만들거나 읽지 못했을 때
     */
    public void testColorDescriptionPriorityAndPayload() throws IOException {
        PdfJpxMetadata metadata = metadata(1, box("colr", "01fe0100000011"), box("colr", "01040400000013a1b2"),
                box("colr", "0304021144"));
        Check.equal(4, metadata.colors.size(), "alternate color specs and default are preserved");
        Check.equal(3, metadata.colors.get(0).method, "better approximation wins on the same precedence");
        Check.equal(0x1144, metadata.colors.get(0).payload.copy().u16(), "ICC bytes are bounded and ready for later validation");
        Check.equal(19, metadata.colors.get(1).enumeration, "second declaration specifies CIELab");
        Check.equal(0xA1B2, metadata.colors.get(1).payload.copy().u16(), "enumerated parameters remain present");
        Check.equal(-2, metadata.colors.get(3).precedence, "negative signed precedence has lower priority");
    }

    /** Rejects malformed palette and channel declarations before decoding sample data. / 샘플 복원 전에 잘못된 팔레트 및 채널 선언을 거부한다.
     * @throws IOException if creating test boxes fails / 시험 상자를 만들지 못했을 때
     */
    public void testInvalidPaletteAndChannelLinks() throws IOException {
        reject("palette component mapping", box("pclr", PALETTE));
        reject("component or palette index", box("pclr", PALETTE), box("cmap", "00020100"));
        reject("component or palette index", box("pclr", PALETTE), box("cmap", "00000103"));
        reject("component mapping mode", box("cmap", "00000001"));
        reject("component mapping size", box("cmap", "000000"));
        reject("channel definition index", box("cdef", "0001000200000001"));
        reject("channel definition type", box("cdef", "0001000100030001"));
        reject("palette sample padding", box("pclr", "0001010283"), box("cmap", "00000100"));
        reject("palette data length", box("pclr", "00010107"));
        reject("Duplicate PDF JPEG 2000", box("cmap", "00000000"), box("cmap", "00000000"));
    }

    /** Builds a JPX header with the requested supplemental boxes and reads its metadata. / 지정한 추가 상자가 있는 JPX 머리부를 만들고 메타데이터를 읽는다.
     * @param components declared source component count / 선언한 원본 성분 수
     * @param boxes supplemental channel and color boxes / 추가 채널·색 상자
     * @return parsed metadata / 해석한 메타데이터
     * @throws IOException when creating or reading fixture bytes fails / 시험 바이트를 만들거나 읽지 못했을 때
     */
    private static PdfJpxMetadata metadata(int components, byte[]... boxes) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] header = PdfJpxContainerTest.header(8, 8, components, 7, null);
        body.write(header, 8, header.length - 8);
        // 기본 이미지 머리부 다음에 검사할 메타데이터 상자를 붙인다.
        for (byte[] extra : boxes) {
            body.write(extra);
        }
        byte[] codestreamBox = box("jp2c", "ff4fffd9");
        byte[] bytes = PdfJpxContainerTest.container("jpx ", "jpxb", PdfJpxContainerTest.box("jp2h", body.toByteArray(), 0),
                codestreamBox, new byte[0]);
        return PdfJpxContainer.read(bytes).metadata;
    }

    /** Builds one bounded box from recorded bytes. / 보관한 바이트로 범위를 제한한 상자를 하나 만든다.
     * @param type box type / 상자 유형
     * @param hex hexadecimal body / 16진수 본문
     * @return encoded box / 인코딩한 상자
     * @throws IOException on fixture creation failure / 시험 자료 생성 실패 시
     */
    private static byte[] box(String type, String hex) throws IOException {
        return PdfJpxContainerTest.box(type, PdfJpxTileSamplesTest.hex(hex), 0);
    }

    /** Checks the diagnostic from malformed metadata. / 잘못된 메타데이터에서 보고한 진단을 확인한다.
     * @param message expected diagnostic fragment / 기대 진단 일부
     * @param boxes supplemental metadata boxes / 추가 메타데이터 상자
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    private static void reject(String message, byte[]... boxes) throws IOException {
        try {
            metadata(2, boxes);
            Check.fail("Accepted malformed JPEG 2000 metadata");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), message, "JPEG 2000 metadata diagnostic");
        }
    }
}
