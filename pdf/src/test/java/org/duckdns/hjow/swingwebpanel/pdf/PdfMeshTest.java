package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks free-form and lattice mesh streams through the PDF page renderer. / PDF 쪽 렌더러를 통해 자유 형식 및 격자 메시 스트림을 확인한다. */
public final class PdfMeshTest {
    /** Packed RGB and coordinate decode settings for the free-form fixture. / 자유 형식 시험 문서의 압축 RGB와 좌표 해석 설정. */
    private static final String FREE = "/ShadingType 4 /ColorSpace /DeviceRGB /BitsPerCoordinate 8 /BitsPerComponent 1"
            + " /BitsPerFlag 4 /Decode [0 255 0 255 0 1 0 1 0 1] /BBox [0 0 28 24]";
    /** Shared lattice fields for the parametric fixture. / 매개변수 시험 문서의 공용 격자 항목. */
    private static final String LATTICE = "/ShadingType 5 /ColorSpace /DeviceGray /VerticesPerRow 2"
            + " /BitsPerCoordinate 32 /BitsPerComponent 4 /Decode [18.5 2.5 2.5 18.5 0 1] /Function 6 0 R";
    /** Indexed palette with red and blue endpoints. / 빨강·파랑 끝점을 가진 색인 팔레트. */
    private static final String INDEXED = "/ShadingType 5 /ColorSpace [/Indexed /DeviceRGB 1 <ff00000000ff>]"
            + " /VerticesPerRow 2 /BitsPerCoordinate 32 /BitsPerComponent 4 /Decode [18.5 2.5 2.5 18.5 0 1]";

    /** Creates the triangle mesh test suite. / 삼각형 메시 시험 모음을 만든다. */
    public PdfMeshTest() {
    }

    /** Checks edge flags, ignored high bits and padding, and painting outside the mesh. / 변 플래그, 상위 비트와 패딩 무시 및 메시 바깥을 확인한다.
     * @throws IOException if rendering fails / 그리기에 실패했을 때
     */
    public void testFreeFormTopologyAndComponents() throws IOException {
        BufferedImage image = render(fixture(), 1);
        pixel(image, 4, 4, new Color(239, 8, 8), "first triangle barycentric interior");
        pixel(image, 10, 13, new Color(0, 104, 151), "shared diagonal has both endpoint colours and no seam");
        pixel(image, 19, 19, new Color(239, 247, 247), "flag one reuses the second and third vertices");
        pixel(image, 23, 4, new Color(8, 143, 8), "flag two reuses the first and third vertices");
        pixel(image, 23, 19, Color.WHITE, "outside triangular boundary stays clear");
        pixel(image, 2, 2, Color.WHITE, "outside mesh extent stays clear");
    }

    /** Checks the lattice diagonal and that nonlinear functions receive interpolated inputs. / 격자 대각선과 비선형 함수가 보간한 입력을 받는지 확인한다.
     * @throws IOException if rendering fails / 그리기에 실패했을 때
     */
    public void testLatticeInterpolatesBeforeApplyingFunction() throws IOException {
        BufferedImage image = render(document(LATTICE, lattice(15), "/M sh"), 1);
        pixel(image, 6, 6, new Color(64, 64, 64), "first triangle squares its interpolated input");
        pixel(image, 10, 10, Color.WHITE, "standard diagonal shares the high endpoints");
        pixel(image, 14, 14, new Color(64, 64, 64), "second triangle uses matching topology");
        pixel(image, 18, 11, new Color(49, 49, 49), "unsigned 32-bit fields map to the reversed horizontal interval");
    }

    /** Checks palette expansion before interpolation and a mesh used as a shading pattern. / 보간 전 팔레트 펼치기와 음영 패턴의 메시 사용을 확인한다.
     * @throws IOException if rendering fails / 그리기에 실패했을 때
     */
    public void testIndexedMeshPatternUsesBaseComponents() throws IOException {
        BufferedImage image = render(document(INDEXED, lattice(15), "/Pattern cs /P scn 36 0 12 24 re f"), 1);
        pixel(image, 38, 6, new Color(128, 0, 128), "pattern blends palette samples in base RGB");
        pixel(image, 35, 10, Color.WHITE, "pattern fill respects its path");
        pixel(image, 48, 10, Color.WHITE, "no marks outside pattern path");
    }

    /** Rejects partial vertices and rows, invalid starting flags and Indexed functions. / 불완전 정점·행, 잘못된 시작 플래그와 색인 함수를 거부한다.
     * @throws IOException on unexpected input or output errors / 예상 밖 입출력 오류 시
     */
    public void testRejectsMalformedMeshStreams() throws IOException {
        byte[] free = freeForm();
        reject(FREE, Arrays.copyOf(free, free.length - 1), 1, PdfException.Kind.INVALID_FORMAT, "Truncated PDF mesh vertex");
        free[0] |= 0x10;
        reject(FREE, free, 1, PdfException.Kind.INVALID_FORMAT, "edge flag");
        reject(LATTICE, Arrays.copyOf(lattice(15), 27), 1, PdfException.Kind.INVALID_FORMAT, "Incomplete PDF triangle mesh");
        reject(INDEXED + " /Function 6 0 R", lattice(1), 1, PdfException.Kind.INVALID_FORMAT, "Invalid PDF shading colour space");
        reject(FREE.replace("/BitsPerFlag 4", "/BitsPerFlag 16"), freeForm(), 1, PdfException.Kind.INVALID_FORMAT, "BitsPerFlag");
    }

    /** Bounds source vertices, indexed references and work on an overlapping mesh. / 원본 정점, 색인 참조와 겹치는 메시의 작업량을 제한한다.
     * @throws IOException on unexpected input or output errors / 예상 밖 입출력 오류 시
     */
    public void testMeshBudgets() throws IOException {
        reject(FREE, new byte[32769 * 3], 1, PdfException.Kind.LIMIT_EXCEEDED, "vertex limit");
        byte[] triangle = Arrays.copyOf(freeForm(), 9);
        byte[] repeated = new byte[1100 * triangle.length];
        // 겹치는 면을 생성해 실제로 참조와 화소의 작업량을 모두 늘린다.
        for (int at = 0; at < repeated.length; at += triangle.length) {
            System.arraycopy(triangle, 0, repeated, at, triangle.length);
        }
        reject(FREE, repeated, 1, PdfException.Kind.LIMIT_EXCEEDED, "spatial index limit");
        reject(FREE + " /AntiAlias true", Arrays.copyOf(repeated, 512 * triangle.length), 16,
                PdfException.Kind.LIMIT_EXCEEDED, "shading raster");
    }

    /** Checks error type and diagnostic when a mesh cannot be rendered. / 메시를 그릴 수 없을 때 오류 유형과 진단을 확인한다.
     * @param dictionary shading dictionary fields / 음영 사전 항목
     * @param data encoded mesh samples / 인코딩한 메시 샘플
     * @param zoom pixels per point / 포인트당 화소 수
     * @param kind expected exception type / 기대 예외 유형
     * @param diagnostic expected message fragment / 기대 메시지 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    private static void reject(String dictionary, byte[] data, int zoom, PdfException.Kind kind, String diagnostic) throws IOException {
        try {
            render(document(dictionary, data, "/M sh"), zoom);
            Check.fail("Accepted invalid or oversize PDF triangle mesh");
        } catch (PdfException error) {
            Check.equal(kind, error.getKind(), "mesh failure category");
            Check.contains(error.getMessage(), diagnostic, "mesh failure diagnostic");
        }
    }

    /** Creates an independent-reference PDF with solid RGB vertex colours. / 독립 대조용으로 RGB 정점 색을 지정한 PDF를 만든다.
     * @return fixture PDF bytes / 시험 PDF 바이트
     * @throws IOException if encoding fails / 인코딩에 실패했을 때
     */
    static byte[] fixture() throws IOException {
        return document(FREE, freeForm(), "/M sh");
    }

    /** Encodes shared triangles with flag and vertex padding deliberately set. / 플래그와 정점 패딩을 의도적으로 설정해 공유 삼각형을 인코딩한다.
     * @return encoded mesh / 인코딩한 메시
     */
    private static byte[] freeForm() {
        Packed data = new Packed();
        int[][] records = { { 12, 4, 4, 4 }, { 3, 20, 4, 2 }, { 15, 4, 20, 1 }, { 13, 20, 20, 7 }, { 14, 28, 4, 0 } };
        // 상위 플래그 비트와 각 정점 마지막 채움 비트까지 쓴다.
        for (int[] record : records) {
            data.write(record[0], 4);
            data.write(record[1], 8);
            data.write(record[2], 8);
            data.write(record[3], 3);
            data.align();
        }
        return data.bytes();
    }

    /** Encodes a 2-by-2 grid with alternating corner values. / 모서리 값이 교대하는 2×2 격자를 인코딩한다.
     * @param high highest encoded component sample / 성분에 쓰는 가장 큰 인코딩 샘플
     * @return encoded mesh / 인코딩한 메시
     */
    private static byte[] lattice(int high) {
        Packed data = new Packed();
        long maximum = 0xFFFFFFFFL;
        long[][] records = { { maximum, 0, 0 }, { 0, 0, high }, { maximum, maximum, high }, { 0, maximum, 0 } };
        // 32비트 부호 없는 좌표 두 개와 4비트 성분 하나마다 바이트를 맞춘다.
        for (long[] record : records) {
            data.write(record[0], 32);
            data.write(record[1], 32);
            data.write(record[2], 4);
            data.align();
        }
        return data.bytes();
    }

    /** Builds a PDF with one mesh, a square function and an optional pattern use. / 메시 하나, 제곱 함수와 선택 패턴 사용을 가진 PDF를 만든다.
     * @param dictionary shading dictionary entries / 음영 사전 항목
     * @param data encoded mesh stream bytes / 인코딩한 메시 스트림 바이트
     * @param drawing page drawing commands / 쪽 그리기 명령
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException if fixture construction fails / 시험 문서를 만들지 못했을 때
     */
    static byte[] document(String dictionary, byte[] data, String drawing) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 64 42] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Shading << /M 5 0 R >>"
                + " /Pattern << /P << /PatternType 2 /Shading 5 0 R /Matrix [1 0 0 1 32 0] >> >> >> >>");
        int commands = fixture.streamObject(4, "", PdfPageContentTest.ascii(drawing));
        int stream = fixture.streamObject(5, dictionary, data);
        int function = fixture.object(6, 0, "<< /FunctionType 2 /Domain [0 1] /C0 [0] /C1 [1] /N 2 >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, commands, stream, function);
    }

    /** Draws the fixture and closes the document. / 시험 문서를 그리고 닫는다.
     * @param bytes complete fixture PDF / 완성한 시험 PDF
     * @param zoom pixels per point / 포인트당 화소 수
     * @return rendered page / 그린 쪽
     * @throws IOException when opening or rendering fails / 열기 또는 그리기에 실패했을 때
     */
    static BufferedImage render(byte[] bytes, int zoom) throws IOException {
        PdfFile file = PdfFile.open(bytes);
        try {
            return new PdfPageRenderer(file).render(0, zoom);
        } finally {
            file.close();
        }
    }

    /** Compares one opaque pixel in PDF lower-left coordinates. / PDF 왼쪽 아래 원점 좌표에서 불투명 화소 하나를 대조한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal coordinate / 가로 좌표
     * @param y vertical coordinate / 세로 좌표
     * @param expected desired colour / 기대 색
     * @param detail assertion description / 확인 항목 설명
     */
    static void pixel(BufferedImage image, int x, int y, Color expected, String detail) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - y - 1), detail);
    }

    /** Minimal big-endian writer for constructing packed test streams. / 비트 압축 시험 스트림을 만드는 간단한 상위 비트 우선 기록기. */
    static final class Packed {
        /** Encoded whole bytes. / 인코딩한 완전한 바이트. */
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        /** Incomplete current byte. / 아직 채우지 않은 현재 바이트. */
        private int accumulator;
        /** Number of bits used in the current byte. / 현재 바이트에서 사용한 비트 수. */
        private int bits;

        /** Starts an empty stream. / 빈 스트림을 시작한다. */
        Packed() {
        }

        /** Appends the specified number of low bits in high-to-low order. / 지정한 개수의 하위 비트를 높은 것부터 추가한다.
         * @param value packed source value / 압축할 원본 값
         * @param width number of bits to append / 추가할 비트 수
         */
        void write(long value, int width) {
            // 높은 비트부터 이어 붙이고 한 바이트가 채워질 때마다 내보낸다.
            for (int i = width - 1; i >= 0; i--) {
                accumulator = accumulator << 1 | (int) (value >>> i & 1);
                if (++bits == 8) {
                    buffer.write(accumulator);
                    bits = 0;
                    accumulator = 0;
                }
            }
        }

        /** Fills padding with ones to detect readers consuming pad bits. / 읽는 쪽의 패딩 소비를 검출하도록 채움 비트를 1로 쓴다. */
        void align() {
            if (bits != 0) {
                write(0xFF, 8 - bits);
            }
        }

        /** Returns the encoded bytes following a record boundary. / 레코드 경계까지 인코딩한 바이트를 반환한다.
         * @return complete byte sequence / 완전한 바이트 시퀀스
         */
        byte[] bytes() {
            return buffer.toByteArray();
        }
    }
}
