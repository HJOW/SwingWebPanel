package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks where the PDF image filter chain delivers native JPEG 2000 data. / PDF 이미지 필터 연쇄가 원래 JPEG 2000 데이터를 전달하는 위치를 확인한다. */
public final class PdfJpxFilterTest {
    /** Creates tests for the JPEG 2000 stream boundary. / JPEG 2000 스트림 경계 시험을 만든다. */
    public PdfJpxFilterTest() {
    }

    /** Opens a boxed image after identity crypt and Flate and preserves other filter paths. / 항등 암호와 Flate 뒤의 상자형 이미지를 열고 다른 필터 경로를 확인한다.
     * @throws IOException if the fixture cannot be built or accessed / 시험 자료를 만들거나 접근할 수 없을 때
     */
    public void testXObjectWithCryptAndCompressionBeforeJpx() throws IOException {
        byte[] data = PdfFiltersTest.deflate(jp2());
        byte[] pdf = PdfImageTest.document("/Width 2 /Height 1 /Filter [/Crypt /FlateDecode /JPXDecode]", data,
                "/Width 1 /Height 1 /ColorSpace /DeviceGray /BitsPerComponent 8", new byte[1], "");
        PdfFile file = PdfFile.open(pdf);
        try {
            PdfJpxContainer image = file.jpxImage(file.object(new PdfObject.Reference(5, 0)));
            Check.equal(2, image.width, "image header recovered after the PDF byte filters");
            Check.equal(0xFF4F, image.codestream().u16(), "SOC remains at the start of the codestream");
            Check.isTrue(file.jpxImage(file.object(new PdfObject.Reference(6, 0))) == null, "ordinary image layout remains separate");
        } finally {
            file.close();
        }
    }

    /** Rejects an image filter order and an inline JPX filter that cannot deliver native planes. / 원래 평면을 전달할 수 없는 이미지 필터 순서와 인라인 JPX 필터를 거부한다.
     * @throws IOException if an invalid fixture cannot be built / 잘못된 시험 자료를 만들 수 없을 때
     */
    public void testJpxIsTerminalAndXObjectOnly() throws IOException {
        try {
            PdfFilters.hasJpx(PdfFiltersTest.object("[/JPXDecode /FlateDecode]"));
            Check.fail("Accepted a nonterminal JPXDecode");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "last image filter", "nonterminal JPX diagnostic");
        }
        byte[] commands = PdfPageContentTest.ascii("BI /W 1 /H 1 /BPC 8 /CS /G /F /JPXDecode ID X EI");
        try {
            PdfMeshTest.render(PdfInlineImageTest.document(commands), 1);
            Check.fail("Accepted an inline JPXDecode");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.UNSUPPORTED_FEATURE, error.getKind(), "inline JPX diagnostic kind");
            Check.contains(error.getMessage(), "JPXDecode", "inline JPX is not a packed byte filter");
        }
        try {
            PdfFilters.decode(jp2(), PdfFiltersTest.object("/JPXDecode"), null, 1000);
            Check.fail("Accepted a native image filter in a generic stream");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.UNSUPPORTED_FEATURE, error.getKind(), "generic stream does not use image context");
        }
    }

    /** Builds a bounded JP2 fixture for testing PDF bytes before image decoding. / 이미지 디코딩 전 PDF 바이트 시험에 쓸 범위를 제한한 JP2 자료를 만든다.
     * @return boxed JP2 payload / 상자형 JP2 본문
     * @throws IOException when writing the fixture fails / 시험 자료 쓰기에 실패할 때
     */
    static byte[] jp2() throws IOException {
        byte[] header = PdfJpxContainerTest.header(2, 1, 3, 7, null);
        byte[] stream = PdfJpxContainerTest.box("jp2c", PdfJpxTileSamplesTest.hex("ff4fffd9"), 0);
        return PdfJpxContainerTest.container("jp2 ", "jp2 ", header, stream, new byte[0]);
    }
}
