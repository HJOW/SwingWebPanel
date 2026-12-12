package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests the DCT filter through PDF image and inline image decoding. / PDF 이미지와 인라인 이미지를 통해 DCT 필터를 시험한다. */
public final class PdfDctTest {
    /** Square DCT test frame size. / 정사각 DCT 시험 프레임 크기. */
    private static final int SIDE = 8;
    /** Basic RGB frame declaration. / 기본 RGB 프레임 선언. */
    private static final String RGB = "/Width 8 /Height 8 /BitsPerComponent 8 /ColorSpace /DeviceRGB";
    /** Single-component frame declaration. / 단일 성분 프레임 선언. */
    private static final String GRAY = RGB.replace("/DeviceRGB", "/DeviceGray");

    /** Creates the DCT tests. / DCT 시험을 만든다. */
    public PdfDctTest() {
    }

    /** Checks a progressive colour frame and a chained grayscale stream using Decode. / 진행형 색 프레임과 Decode를 적용한 연속 필터 회색 스트림을 확인한다.
     * @throws IOException on JPEG encoding or PDF rendering failure / JPEG 인코딩 또는 PDF 그리기 실패 시
     */
    public void testProgressiveRgbAndChainedGrayscale() throws IOException {
        Color blue = new Color(31, 143, 208);
        byte[] jpeg = jpeg(solid(blue), null, true);
        BufferedImage rgb = render(RGB + " /Filter /DCTDecode", jpeg);
        near(rgb, 8, 7, blue, "progressive RGB through standard DCT");
        BufferedImage gray = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_BYTE_GRAY);
        // 모든 회색 샘플을 동일하게 지정해 JPEG 양자화가 기대 색을 크게 바꾸지 않게 한다.
        for (int y = 0; y < SIDE; y++) {
            // 래스터의 실제 회색 샘플을 저장한다.
            for (int x = 0; x < SIDE; x++) {
                gray.getRaster().setSample(x, y, 0, 63);
            }
        }
        byte[] filtered = hex(jpeg(gray, null, false));
        BufferedImage decoded = render(GRAY + " /Filter [/ASCIIHexDecode /DCTDecode] /Decode [1 0]", filtered);
        near(decoded, 8, 7, new Color(192, 192, 192), "chained filter retains gray sample until Decode");
    }

    /** Checks inline JPEG data with deceptive bytes in a length-delimited segment. / 길이로 구분한 세그먼트에 종료 표식처럼 보이는 바이트를 넣어 인라인 JPEG를 확인한다.
     * @throws IOException on JPEG encoding or PDF rendering failure / JPEG 인코딩 또는 PDF 그리기 실패 시
     */
    public void testInlineDctSkipsFakeEndMarkers() throws IOException {
        Color red = new Color(195, 33, 41);
        byte[] encoded = insert(jpeg(solid(red), null, false), 0xFE, new byte[] { -1, -39, ' ', 'E', 'I', ' ' });
        ByteArrayOutputStream contents = new ByteArrayOutputStream();
        contents.write(PdfPageContentTest.ascii("q 16 0 0 8 2 2 cm BI /W 8 /H 8 /BPC 8 /CS /RGB /F /DCT ID "));
        contents.write(encoded);
        contents.write(PdfPageContentTest.ascii(" EI Q 0 1 0 rg 22 2 6 8 re f"));
        BufferedImage image = PdfMeshTest.render(PdfInlineImageTest.document(contents.toByteArray()), 1);
        near(image, 5, 5, red, "valid JPEG decoded through its actual EOI");
        PdfMeshTest.pixel(image, 24, 5, Color.GREEN, "following operator decoded after inline DCT image");
    }

    /** Rejects inconsistent image layouts and incomplete JPEG marker ranges. / 일치하지 않는 이미지 배치와 불완전 JPEG 마커 범위를 거부한다.
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    public void testDctInvalidDimensionsPrecisionAndEoi() throws IOException {
        byte[] jpeg = jpeg(solid(Color.RED), null, false);
        reject(RGB.replace("Width 8", "Width 4"), jpeg, "frame does not match");
        reject(RGB.replace("Component 8", "Component 4"), jpeg, "requires eight bits");
        reject(GRAY, jpeg, "frame does not match");
        reject(RGB, Arrays.copyOf(jpeg, jpeg.length - 2), "Missing PDF JPEG end marker");
        reject(RGB, new byte[] { -1, -40, -1, -32, 0, 20, 0 }, "Truncated PDF JPEG segment");
    }

    /** Creates a solid RGB source frame. / 단색 RGB 원본 프레임을 만든다.
     * @param color source colour / 원본 색
     * @return test raster / 시험 이미지
     */
    private static BufferedImage solid(Color color) {
        BufferedImage image = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_RGB);
        // 각 행을 같은 색으로 채운다.
        for (int y = 0; y < SIDE; y++) {
            // 각 열에서도 같은 색을 쓴다.
            for (int x = 0; x < SIDE; x++) {
                image.setRGB(x, y, color.getRGB());
            }
        }
        return image;
    }

    /** Encodes an image or raw interleaved components with the standard Java JPEG writer. / Java 표준 JPEG 기록기로 이미지 또는 원본 교차 성분을 인코딩한다.
     * @param image colour image or null when raw samples are provided / 색 이미지 또는 원본 성분 제공 시 null
     * @param samples raw interleaved samples or null / 교차 배치 원본 샘플 또는 null
     * @param progressive true for progressive JPEG / 진행형 JPEG이면 true
     * @return encoded JPEG bytes / 인코딩한 JPEG 바이트
     * @throws IOException when writing fails / 기록에 실패했을 때
     */
    static byte[] jpeg(BufferedImage image, Raster samples, boolean progressive) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageOutputStream output = new MemoryCacheImageOutputStream(buffer);
        try {
            writer.setOutput(output);
            ImageWriteParam settings = writer.getDefaultWriteParam();
            settings.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            settings.setCompressionQuality(1);
            settings.setProgressiveMode(progressive ? ImageWriteParam.MODE_DEFAULT : ImageWriteParam.MODE_DISABLED);
            IIOImage input = samples == null ? new IIOImage(image, null, null) : new IIOImage(samples, null, null);
            writer.write(null, input, settings);
        } finally {
            writer.dispose();
            output.close();
        }
        return buffer.toByteArray();
    }

    /** Inserts a length-delimited JPEG marker immediately after SOI. / SOI 다음에 길이로 구분한 JPEG 마커를 추가한다.
     * @param original complete JPEG bytes / 완성한 JPEG 바이트
     * @param marker one-byte marker number / 1바이트 마커 번호
     * @param payload segment payload / 세그먼트 본문
     * @return JPEG with the segment inserted / 세그먼트를 삽입한 JPEG
     * @throws IOException when compiling test data fails / 시험 데이터 제작에 실패했을 때
     */
    static byte[] insert(byte[] original, int marker, byte[] payload) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        buffer.write(original, 0, 2);
        buffer.write(255);
        buffer.write(marker);
        buffer.write((payload.length + 2) >> 8);
        buffer.write(payload.length + 2);
        buffer.write(payload);
        buffer.write(original, 2, original.length - 2);
        return buffer.toByteArray();
    }

    /** Wraps compressed data in a PDF ASCIIHex filter. / 압축 데이터를 PDF ASCIIHex 필터로 감싼다.
     * @param data original compressed bytes / 원본 압축 바이트
     * @return PDF ASCIIHex stream / PDF ASCIIHex 스트림
     * @throws IOException on encoding failure / 인코딩에 실패했을 때
     */
    private static byte[] hex(byte[] data) throws IOException {
        StringBuilder encoded = new StringBuilder(data.length * 2 + 1);
        // JPEG 바이트마다 16진 숫자 두 개를 쓴다.
        for (byte value : data) {
            encoded.append(Character.forDigit((value >>> 4) & 15, 16));
            encoded.append(Character.forDigit(value & 15, 16));
        }
        return PdfPageContentTest.ascii(encoded.append('>').toString());
    }

    /** Draws one JPEG image through the page's regular XObject path. / 쪽의 일반 XObject 경로로 JPEG 이미지 하나를 그린다.
     * @param dictionary image dictionary and filter fields / 이미지 사전과 필터 항목
     * @param data encoded image stream / 인코딩 이미지 스트림
     * @return page raster / 쪽 이미지
     * @throws IOException if opening or rendering fails / 열기 또는 그리기에 실패했을 때
     */
    static BufferedImage render(String dictionary, byte[] data) throws IOException {
        byte[] bytes = document(dictionary, data);
        return PdfMeshTest.render(bytes, 1);
    }

    /** Makes a PDF around JPEG data and a selected filter declaration. / JPEG 데이터와 선택한 필터 선언을 담은 PDF를 만든다.
     * @param dictionary image dictionary and filter fields / 이미지 사전과 필터 항목
     * @param data encoded image stream / 인코딩 이미지 스트림
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException if writing fails / 기록에 실패했을 때
     */
    static byte[] document(String dictionary, byte[] data) throws IOException {
        return PdfImageMaskTest.document(dictionary, data, "/Width 1 /Height 1 /ImageMask true", new byte[] { 0 },
                "q 16 0 0 12 2 2 cm /A Do Q");
    }

    /** Compares a pixel's channels allowing small DCT rounding error. / DCT의 작은 반올림 오차를 허용해 화소 성분을 대조한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal sample coordinate / 가로 샘플 좌표
     * @param y vertical sample coordinate / 세로 샘플 좌표
     * @param expected expected pixel / 기대 화소
     * @param detail diagnostic context / 진단 문맥
     */
    static void near(BufferedImage image, int x, int y, Color expected, String detail) {
        Color actual = new Color(image.getRGB(x, image.getHeight() - 1 - y));
        int delta = Math.max(Math.abs(expected.getRed() - actual.getRed()), Math.max(Math.abs(expected.getGreen() - actual.getGreen()),
                Math.abs(expected.getBlue() - actual.getBlue())));
        Check.isTrue(delta <= 3, detail + " expected " + expected + " actual " + actual);
    }

    /** Expects a format failure from malformed DCT filter input. / 잘못된 DCT 필터 입력이 형식 오류를 내는지 확인한다.
     * @param dictionary base image fields / 기본 이미지 항목
     * @param data encoded samples / 인코딩한 샘플
     * @param diagnostic expected diagnostic fragment / 기대하는 진단 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    private static void reject(String dictionary, byte[] data, String diagnostic) throws IOException {
        try {
            render(dictionary + " /Filter /DCTDecode", data);
            Check.fail("Accepted invalid PDF DCT image");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, error.getKind(), "DCT error category");
            Check.contains(error.getMessage(), diagnostic, "DCT error diagnostic");
        }
    }
}
