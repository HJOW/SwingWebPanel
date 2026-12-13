package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the bounded JPEG 2000 container before codestream decoding. / 코드스트림 디코딩 전에 JPEG 2000 컨테이너 구간을 확인한다. */
public final class PdfJpxContainerTest {
    /** Start and end markers used to test codestream extraction. / 코드스트림 추출 시험에 쓰는 시작과 끝 표식. */
    private static final byte[] CODESTREAM = { (byte) 0xFF, 0x4F, (byte) 0xFF, (byte) 0xD9 };
    /** Colour specification for sRGB. / sRGB 색 공간 선언. */
    private static final byte[] COLOR = { 1, 0, 0, 0, 0, 0, 16 };

    /** Creates the JPEG 2000 container tests. / JPEG 2000 컨테이너 시험을 만든다. */
    public PdfJpxContainerTest() {
    }

    /** Checks raw, ordinary length and extended-length codestream extraction. / 원시·일반 길이·확장 길이 코드스트림 추출을 확인한다.
     * @throws IOException on malformed test data / 시험 데이터가 잘못되었을 때
     */
    public void testRawAndBoundedCodestream() throws IOException {
        PdfJpxContainer raw = PdfJpxContainer.read(CODESTREAM);
        Check.equal(0, raw.width, "raw codestream has no container dimensions");
        Check.equal(0xFF4F, raw.codestream().u16(), "raw codestream starts at SOC");
        byte[] metadata = box("xml ", new byte[] { 9, (byte) 0xFF, 0x4F, 7 }, 0);
        byte[] jp2 = container("jp2 ", "jp2 ", header(16, 13, 3, 7, null), box("jp2c", CODESTREAM, 1), metadata);
        PdfJpxContainer enclosed = PdfJpxContainer.read(jp2);
        Check.equal(16, enclosed.width, "container width");
        Check.equal(13, enclosed.height, "container height");
        Check.equal(3, enclosed.componentBits.length, "container components");
        Check.equal(7, enclosed.componentBits[2], "uniform eight-bit precision field");
        PdfJpxCursor data = enclosed.codestream();
        Check.equal(0xFF4F, data.u16(), "inside box starts at SOC");
        Check.equal(0xFFD9, data.u16(), "inside box ends at EOC");
        Check.equal(0, data.remaining(), "cursor does not include following metadata");
        Check.equal(0xFF4F, enclosed.codestream().u16(), "sample reader gets independent cursor each time");
    }

    /** Checks JPX compatibility, per-component depth and the last-box length convention. / JPX 호환, 성분별 비트 깊이와 마지막 상자 길이 관례를 확인한다.
     * @throws IOException on malformed test data / 시험 데이터가 잘못되었을 때
     */
    public void testJpxCompatibilityAndVariableDepths() throws IOException {
        byte[] levels = { 7, (byte) 0x8B, 9 };
        byte[] jp2 = container("jpx ", "jpxb", header(25, 21, 3, 255, levels), box("jp2c", CODESTREAM, 2), new byte[0]);
        PdfJpxContainer parsed = PdfJpxContainer.read(jp2);
        Check.equal(25, parsed.width, "JPX image width");
        Check.equal(7, parsed.componentBits[0], "first unsigned component depth");
        Check.equal(0x8B, parsed.componentBits[1], "signed 12-bit component declaration");
        Check.equal(9, parsed.componentBits[2], "third unsigned component depth");
        Check.equal(CODESTREAM.length, parsed.codestream().remaining(), "last box consumes the rest of its container");
    }

    /** Applies the first layer and its stream declarations while skipping later streams. / 나중 스트림은 건너뛰고 첫 계층과 스트림 선언을 적용한다.
     * @throws IOException when building or reading the test boxes fails / 시험 상자 구성이나 읽기가 실패할 때
     */
    public void testFirstJpxLayerAndCodestream() throws IOException {
        byte[] global = header(8, 8, 3, 7, null);
        byte[] depth = { (byte) 0x8A };
        byte[] override = header(21, 13, 1, 255, depth);
        byte[] local = box("jpch", imageBoxes(override), 0);
        byte[] group = box("cgrp", box("colr", new byte[] { 1, -4, 0, 0, 0, 0, 17 }, 0), 0);
        byte[] registration = box("creg", new byte[] { 0, 4, 0, 2, 0, 0, 2, 2, 1, 0 }, 0);
        byte[] layer = box("jplh", PdfJpxPacketRoutingTest.join(group, registration), 0);
        byte[] first = box("jp2c", CODESTREAM, 0);
        byte[] later = PdfJpxPacketRoutingTest.join(box("jpch", new byte[0], 0),
                box("jplh", new byte[] { 0 }, 0), box("ftbl", new byte[] { 9 }, 0));
        byte[] boxes = PdfJpxPacketRoutingTest.join(local, layer, first);
        PdfJpxContainer image = PdfJpxContainer.read(container("jpx ", "jpxb", global, boxes, later));
        Check.equal(21, image.width, "first codestream overrides default width");
        Check.equal(13, image.height, "first codestream overrides default height");
        Check.equal(0x8A, image.componentBits[0], "first codestream depth used");
        Check.equal(17, image.metadata.colors.get(0).enumeration, "first layer replaces default color group");
        Check.equal(1, image.metadata.colors.size(), "default color omitted when layer declares a group");
        Check.equal(0xFF4F, image.codestream().u16(), "later fragmented stream skipped");
        PdfJpxContainer explicit = PdfJpxContainer.read(container("jpx ", "jpxb", new byte[0], boxes, new byte[0]));
        Check.equal(21, explicit.width, "effective metadata can all come from explicit JPX headers");
    }

    /** Checks that a first layer must identify one stream with valid registration fields. / 첫 계층이 올바른 등록 필드로 스트림 하나를 지정해야 하는지 확인한다.
     * @throws IOException when building the test boxes fails / 시험 상자 구성에 실패할 때
     */
    public void testJpxPrimaryRegistrationAndHeaderCount() throws IOException {
        byte[] global = header(16, 13, 3, 7, null);
        byte[] stream = box("jp2c", CODESTREAM, 0);
        byte[] invalid = { 0, 1, 0, 1, 0, 1, 1, 1, 0, 0 };
        byte[] layer = box("jplh", box("creg", invalid, 0), 0);
        reject(container("jpx ", "jpxb", global, layer, stream), PdfException.Kind.UNSUPPORTED_FEATURE, "first codestream");
        invalid[5] = 0;
        invalid[6] = 0;
        layer = box("jplh", box("creg", invalid, 0), 0);
        reject(container("jpx ", "jpxb", global, layer, stream), PdfException.Kind.INVALID_FORMAT, "registration grid");
        byte[] local = box("jpch", new byte[0], 0);
        reject(container("jpx ", "jpxb", global, PdfJpxPacketRoutingTest.join(local, stream), stream),
                PdfException.Kind.INVALID_FORMAT, "header count");
        reject(container("jp2 ", "jp2 ", global, stream, stream), PdfException.Kind.UNSUPPORTED_FEATURE, "Multiple");
    }

    /** Extracts the image header and depth boxes from a test JP2 header. / 시험 JP2 머리부에서 이미지 머리부와 정밀도 상자를 꺼낸다.
     * @param header complete JP2 header box with an sRGB declaration / sRGB 선언을 포함한 전체 JP2 머리부 상자
     * @return nested image and depth boxes / 내부 이미지 및 정밀도 상자
     */
    private static byte[] imageBoxes(byte[] header) {
        byte[] boxes = new byte[header.length - 16 - COLOR.length];
        System.arraycopy(header, 8, boxes, 0, boxes.length);
        return boxes;
    }

    /** Rejects missing headers, invalid depths and box ranges that escape their parents. / 머리부 누락, 잘못된 깊이와 바깥 구간을 넘는 상자를 거부한다.
     * @throws IOException on unexpected I/O failures / 예상 밖 입출력 실패 시
     */
    public void testInvalidBoxMetadataAndLengths() throws IOException {
        byte[] body = box("jp2c", CODESTREAM, 0);
        reject(container("mjp2", "mjp2", header(16, 13, 3, 7, null), body, new byte[0]),
                PdfException.Kind.UNSUPPORTED_FEATURE, "file type");
        reject(container("jp2 ", "jp2 ", header(16, 13, 3, 255, null), body, new byte[0]),
                PdfException.Kind.INVALID_FORMAT, "component depths box");
        reject(container("jp2 ", "jp2 ", header(16, 13, 3, 38, null), body, new byte[0]),
                PdfException.Kind.INVALID_FORMAT, "component precision");
        reject(container("jp2 ", "jp2 ", header(1000000, 13, 3, 7, null), body, new byte[0]),
                PdfException.Kind.LIMIT_EXCEEDED, "dimensions");
        reject(container("jp2 ", "jp2 ", new byte[0], body, new byte[0]), PdfException.Kind.INVALID_FORMAT, "header or codestream");
        body[3] = 30;
        reject(container("jp2 ", "jp2 ", header(16, 13, 3, 7, null), body, new byte[0]),
                PdfException.Kind.INVALID_FORMAT, "box length");
    }

    /** Checks the error raised for an invalid encoded range. / 잘못된 인코딩 구간에서 발생한 오류를 확인한다.
     * @param data complete source bytes / 전체 원본 바이트
     * @param kind expected failure category / 기대 오류 분류
     * @param message expected diagnostic fragment / 기대하는 진단 일부
     * @throws IOException on unexpected I/O failures / 예상 밖 입출력 실패 시
     */
    private static void reject(byte[] data, PdfException.Kind kind, String message) throws IOException {
        try {
            PdfJpxContainer.read(data);
            Check.fail("Accepted invalid PDF JPEG 2000 container");
        } catch (PdfException error) {
            Check.equal(kind, error.getKind(), "JPX container error category");
            Check.contains(error.getMessage(), message, "JPX container diagnostic");
        }
    }

    /** Builds the JP2 image header and optional Bits Per Component box. / JP2 이미지 머리부와 선택 성분당 비트 상자를 만든다.
     * @param width container image width / 컨테이너 이미지 너비
     * @param height container image height / 컨테이너 이미지 높이
     * @param count image component count / 이미지 성분 수
     * @param uniform common depth declaration, or 255 / 공통 깊이 선언 또는 255
     * @param depths variable component fields or null / 가변 성분 필드 또는 null
     * @return complete JP2 Header box / 완성한 JP2 머리부 상자
     * @throws IOException when encoding fails / 인코딩에 실패했을 때
     */
    static byte[] header(int width, int height, int count, int uniform, byte[] depths) throws IOException {
        ByteArrayOutputStream attributes = new ByteArrayOutputStream();
        DataOutputStream fields = new DataOutputStream(attributes);
        fields.writeInt(height);
        fields.writeInt(width);
        fields.writeShort(count);
        fields.writeByte(uniform);
        fields.writeByte(7);
        fields.writeByte(0);
        fields.writeByte(0);
        ByteArrayOutputStream header = new ByteArrayOutputStream();
        header.write(box("ihdr", attributes.toByteArray(), 0));
        if (depths != null) {
            header.write(box("bpcc", depths, 0));
        }
        header.write(box("colr", COLOR, 0));
        return box("jp2h", header.toByteArray(), 0);
    }

    /** Builds a container with the requested main and compatibility brands. / 지정한 주요 브랜드와 호환 브랜드로 컨테이너를 만든다.
     * @param brand major file brand / 주요 파일 브랜드
     * @param compatibility one compatibility brand / 호환 브랜드 하나
     * @param header complete header box / 완성한 머리부 상자
     * @param codestream complete codestream box / 완성한 코드스트림 상자
     * @param after any boxes following the codestream / 코드스트림 뒤에 오는 상자들
     * @return JPEG 2000 container bytes / JPEG 2000 컨테이너 바이트
     * @throws IOException when encoding fails / 인코딩에 실패했을 때
     */
    static byte[] container(String brand, String compatibility, byte[] header, byte[] codestream, byte[] after) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(box("jP  ", new byte[] { 13, 10, (byte) 0x87, 10 }, 0));
        ByteArrayOutputStream type = new ByteArrayOutputStream();
        type.write(PdfPageContentTest.ascii(brand));
        type.write(new byte[4]);
        type.write(PdfPageContentTest.ascii(compatibility));
        result.write(box("ftyp", type.toByteArray(), 0));
        result.write(header);
        result.write(codestream);
        result.write(after);
        return result.toByteArray();
    }

    /** Encodes a box with a normal, extended or to-end length field. / 일반·확장·끝까지 중 하나를 길이 필드로 사용해 상자를 인코딩한다.
     * @param name four-character type code / 네 글자 유형 부호
     * @param body box bytes excluding its header / 머리부를 제외한 상자 바이트
     * @param mode 0 for ordinary, 1 for extended, 2 for to-end / 일반이면 0, 확장이면 1, 끝까지면 2
     * @return complete box bytes / 완성한 상자 바이트
     * @throws IOException when encoding fails / 인코딩에 실패했을 때
     */
    static byte[] box(String name, byte[] body, int mode) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        DataOutputStream fields = new DataOutputStream(result);
        fields.writeInt(mode == 0 ? body.length + 8 : mode == 1 ? 1 : 0);
        fields.write(PdfPageContentTest.ascii(name));
        if (mode == 1) {
            fields.writeLong(body.length + 16L);
        }
        fields.write(body);
        return result.toByteArray();
    }
}
