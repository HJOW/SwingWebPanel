package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Renders all three T.88 Annex H pages through PDF image XObjects with one shared globals stream. / 하나의 공유 전역 스트림을 참조하는 PDF 이미지 XObject로 T.88 부속서 H 세 쪽을 렌더링한다. */
public final class PdfJbig2ReferenceTest {
    /** SHA-256 of the two equivalent 64-by-56 pages independently rendered by Poppler at 432 DPI. / Poppler 432 DPI 독립 렌더에서 같은 두 64×56 쪽의 SHA-256. */
    private static final String FIRST = "d806f2e73907d03b1defbb7afadcee5962d80a009a844d3170d8b3f8f446a2fd";
    /** SHA-256 of the corresponding 37-by-8 third page sampled from Poppler. / Poppler에서 샘플링한 해당 37×8 셋째 쪽의 SHA-256. */
    private static final String THIRD = "526cc2159a020d99078126fd9325692cb62d251406b48752bffdfffc1edfceb9";

    /** Creates the Annex H comparison tests. / 부속서 H 대조 시험을 만든다. */
    public PdfJbig2ReferenceTest() {
    }

    /** Checks every rendered sample after composing generic, text and halftone regions in the page engine. / 페이지 엔진에서 일반·문자·하프톤 영역을 합성한 모든 렌더링 샘플을 확인한다.
     * @throws Exception on fixture, render or digest failure / 시험 자료·렌더링 또는 해시 오류 시
     */
    public void testThreeAnnexHPagesShareOneGlobalStream() throws Exception {
        PdfFile file = PdfFile.open(document());
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            int[] pages = {2, 0, 1, 2};
            // 서로 다른 순서에서 전역을 공유해도 페이지의 지역 사전과 결과는 독립적이다.
            for (int page : pages) {
                BufferedImage rendered = renderer.render(page, 6);
                byte[] expected = PdfJpxTileSamplesTest.hex(page == 2 ? THIRD : FIRST);
                byte[] observed = MessageDigest.getInstance("SHA-256").digest(samples(rendered, 6));
                // 쪽 전체 해시를 대조한다.
                for (int i = 0; i < expected.length; i++) {
                    Check.equal(expected[i], observed[i], "Annex H PDF page " + (page + 1) + " digest byte " + i);
                }
            }
        } finally {
            file.close();
        }
    }

    /** Constructs the Annex H PDF and reuses its global stream across all images. / 부속서 H PDF를 만들고 모든 이미지에서 전역 스트림을 재사용한다.
     * @return complete three-page PDF / 완성한 세 쪽 PDF
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    static byte[] document() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int[] offsets = new int[12];
        offsets[0] = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        offsets[1] = fixture.object(2, 0, "<< /Type /Pages /Kids [4 0 R 7 0 R 10 0 R] /Count 3 >>");
        offsets[2] = fixture.streamObject(3, "/Filter /FlateDecode", PdfFiltersTest.deflate(PdfJpxPacketRoutingTest.join(
                PdfJbig2TextTest.segment(0, 0, 0, PdfJbig2SymbolDictionaryTest.MMR),
                PdfJbig2TextTest.segment(16, 0, 0, PdfJbig2SymbolDictionaryTest.ANNEX_GLOBAL))));
        // 스캔 데이터 쪽마다 별도 XObject를 만들고 전역만 공유한다.
        for (int page = 1; page <= 3; page++) {
            int width = page == 3 ? 37 : 64;
            int height = page == 3 ? 8 : 56;
            int number = 3 * page + 1;
            offsets[number - 1] = fixture.object(number, 0, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + width + " "
                    + height + "] /Contents " + (number + 1) + " 0 R /Resources << /XObject << /Im " + (number + 2) + " 0 R >> >> >>");
            offsets[number] = fixture.streamObject(number + 1, "", PdfPageContentTest.ascii("q " + width + " 0 0 " + height + " 0 0 cm /Im Do Q"));
            offsets[number + 1] = fixture.streamObject(number + 2, "/Type /XObject /Subtype /Image /Width " + width + " /Height "
                    + height + " /ColorSpace /DeviceGray /BitsPerComponent 1 /Filter /JBIG2Decode /DecodeParms << /JBIG2Globals 3 0 R >>",
                    pageSegments(page, width, height));
        }
        return PdfPageContentTest.complete(fixture, offsets);
    }

    /** Recreates the documented page-associated segments without standalone headers or terminators. / 독립 머리부나 종료 없이 문서에 실린 쪽 연관 세그먼트를 재구성한다.
     * @param page original Annex H association number / 부속서 H 원래 쪽 연관 번호
     * @param width stated page width / 선언한 쪽 너비
     * @param height stated page height / 선언한 쪽 높이
     * @return all page-associated segments / 쪽 연관 세그먼트 전체
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    private static byte[] pageSegments(int page, int width, int height) throws IOException {
        int number = 7 * (page - 1) + 1;
        byte[] information = PdfJbig2SegmentTest.segment(number, 48, page, PdfJbig2PageTest.pageInformation(width, height, 1, 0), 1);
        if (page == 3) {
            return PdfJpxPacketRoutingTest.join(information,
                    PdfJbig2TextTest.segment(17, 0, 3, PdfJbig2SymbolDictionaryTest.ANNEX_AGGREGATE, 16),
                    PdfJbig2TextTest.segment(18, 7, 3, PdfJbig2SymbolDictionaryTest.ANNEX_TEXT, 17));
        }
        boolean mmr = page == 1;
        String dictionary = mmr ? PdfJbig2SymbolDictionaryTest.RAW : PdfJbig2SymbolDictionaryTest.ARITHMETIC;
        String text = mmr ? PdfJbig2TextTest.HUFFMAN : PdfJbig2TextTest.ARITHMETIC;
        String generic = "000000360000002c000000040000000b00" + (mmr ? "0126a071cea7fffffffffffffffffffffffffffffffffffffff8f0"
                : "0803fffdff02fefefe04eeed87fbcb2bffac");
        String patterns = mmr ? PdfJbig2PatternTest.MMR : PdfJbig2PatternTest.ARITHMETIC;
        String halftone = "0000002000000024000000100000000f00" + (mmr ? "01" : "02") + "0000000800000009000000000000000004000000"
                + (mmr ? PdfJbig2GrayTest.MMR : PdfJbig2GrayTest.ARITHMETIC);
        return PdfJpxPacketRoutingTest.join(information, PdfJbig2TextTest.segment(number + 1, 0, page, dictionary),
                PdfJbig2TextTest.segment(number + 2, 7, page, text, 0, number + 1),
                PdfJbig2TextTest.segment(number + 3, 39, page, generic), PdfJbig2TextTest.segment(number + 4, 16, page, patterns),
                PdfJbig2TextTest.segment(number + 5, 23, page, halftone, number + 4));
    }

    /** Packs the centers of rendered source pixels with white padding at the end of each row. / 렌더링한 원래 화소의 중심을 읽고 각 행 끝을 흰색으로 채워 압축한다.
     * @param rendered complete rendered page raster / 전체 렌더링 쪽 래스터
     * @param scale integer scale used to render / 렌더링에 사용한 정수 배율
     * @return top-down PDF image samples / 위에서 아래 순서의 PDF 이미지 샘플
     */
    private static byte[] samples(BufferedImage rendered, int scale) {
        int width = rendered.getWidth() / scale;
        int height = rendered.getHeight() / scale;
        int stride = (width + 7) / 8;
        byte[] packed = new byte[stride * height];
        Arrays.fill(packed, (byte) 255);
        // 원래 쪽의 행 순서로 단색 샘플을 압축한다.
        for (int y = 0; y < height; y++) {
            // 원래 화소의 확대 셀 안쪽만 샘플링한다.
            for (int x = 0; x < width; x++) {
                int rgb = rendered.getRGB(x * scale + 2, y * scale + 2);
                Check.isTrue(rgb == 0xff000000 || rgb == 0xffffffff, "bilevel page sample");
                if (rgb == 0xff000000) {
                    packed[y * stride + x / 8] &= ~(1 << (7 - x % 8));
                }
            }
        }
        return packed;
    }
}
