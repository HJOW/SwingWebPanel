package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 packet parsing and code-block continuations across layers. / JPEG 2000 패킷과 계층에 걸친 코드 블록 데이터의 연결을 검사한다. */
public final class PdfJpxPacketsTest {
    /** Creates the packet contribution tests. / 패킷 기여분 시험을 만든다. */
    public PdfJpxPacketsTest() {
    }

    /** Joins two quality-layer contributions and verifies independent packet bounds. / 두 품질 계층의 기여분을 잇고 별도의 패킷 경계를 검증한다.
     * @throws IOException on fixture creation or read failure / 시험 자료 생성 또는 읽기 실패 시
     */
    public void testCodewordContinuesAcrossLayers() throws IOException {
        Fixture fixture = new Fixture();
        PdfJpxCursor data = cursor(0xE1, 0xA3, 0xE8, 0x60, 0x91, 0x55, 0x00, 0x72);
        PdfJpxPackets.Body first = fixture.packets.header(data, fixture.order.precinct(0), fixture.order.layer(0));
        Check.equal(1, first.length, "first body is one byte");
        first.consume(data);
        Check.equal(2, data.position(), "first packet stops at the next header");
        PdfJpxPackets.Body second = fixture.packets.header(data, fixture.order.precinct(1), fixture.order.layer(1));
        Check.equal(3, second.length, "second header increments Lblock before reading length");
        second.consume(data);
        Check.equal(0x72, data.u8(), "byte outside the packet remains untouched");

        PdfJpxPackets.Block block = fixture.packets.precincts[0][0].blocks[0];
        Check.equal(1, block.bounds.width(), "single coefficient block");
        Check.equal(0, block.zeroPlanes, "block has no leading zero planes");
        Check.equal(3, block.passes, "one first-layer pass and two second-layer passes");
        Check.equal(1, block.codewords.size(), "both contributions extend the same codeword");
        Check.equal(3, block.codewords.get(0).passes, "one continued segment covers the three passes");
        Check.equal(4, block.lengthBits, "incremented Lblock persists in the block");
        byte[] bytes = block.codewords.get(0).bytes();
        Check.equal(4, bytes.length, "codeword bytes joined");
        Check.equal(0xA3, bytes[0] & 255, "first contribution is before the second");
        Check.equal(0x91, bytes[1] & 255, "second contribution start");
        Check.equal(0x55, bytes[2] & 255, "second contribution middle");
        Check.equal(0, bytes[3] & 255, "binary byte is preserved");
    }

    /** Checks that the first empty packet leaves state sparse and a short second body fails. / 첫 빈 패킷에는 상태를 만들지 않고 두 번째 본문이 짧으면 실패하는지 확인한다.
     * @throws IOException on fixture creation or unexpected read failure / 시험 자료 생성 또는 예상 밖 읽기 실패 시
     */
    public void testEmptyPacketBeforeFirstInclusionAndTruncation() throws IOException {
        Fixture fixture = new Fixture();
        PdfJpxCursor data = cursor(0, 0xB0, 0x80);
        PdfJpxPackets.Body first = fixture.packets.header(data, fixture.order.precinct(0), fixture.order.layer(0));
        Check.equal(0, first.length, "empty packet contributes no bytes");
        Check.equal(null, fixture.packets.precincts[0], "empty packet requires no tag trees");
        first.consume(data);
        PdfJpxPackets.Body second = fixture.packets.header(data, fixture.order.precinct(1), fixture.order.layer(1));
        Check.equal(1, second.length, "first inclusion in the second layer has a one-byte body");
        try {
            second.consume(data);
            Check.fail("Accepted missing JPEG 2000 packet body");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "Truncated PDF JPEG 2000", "missing packet body error");
        }
    }

    /** Splits packets into continued MQ, raw and cleanup codewords at the bypass boundaries. / 우회 경계에 따라 계층에서 이어진 MQ·원시·정리 부호어로 패킷을 나눈다.
     * @throws IOException if the fixture cannot be constructed or read / 시험 자료를 만들거나 읽지 못했을 때
     */
    public void testBypassSegmentsAcrossThreeLayers() throws IOException {
        Fixture fixture = new Fixture(1, 3);
        read(fixture, 0, cursor(0xFE, 0x30, 0x40, 0x21, 0x22));
        read(fixture, 1, cursor(0xF8, 0x48, 0x80, 0x31, 0x41, 0x42, 0x51));
        read(fixture, 2, cursor(0xE1, 0x20, 0x61, 0x71));
        PdfJpxPackets.Block block = fixture.packets.precincts[0][0].blocks[0];
        Check.equal(16, block.passes, "all three packet pass counts are retained");
        Check.equal(5, block.codewords.size(), "initial MQ and alternating raw/MQ segments");
        codeword(block.codewords.get(0), false, 10, 0x21, 0x22, 0x31);
        codeword(block.codewords.get(1), true, 2, 0x41, 0x42);
        codeword(block.codewords.get(2), false, 1, 0x51);
        codeword(block.codewords.get(3), true, 2, 0x61);
        codeword(block.codewords.get(4), false, 1, 0x71);
    }

    /** Terminates every pass separately, including raw passes if both flags are used. / 두 플래그를 함께 쓸 때는 원시 패스까지 모든 패스를 개별 종료한다.
     * @throws IOException if the fixture cannot be constructed or read / 시험 자료를 만들거나 읽지 못했을 때
     */
    public void testEveryPassTerminatedWithOrWithoutBypass() throws IOException {
        Fixture terminated = new Fixture(4, 1);
        read(terminated, 0, cursor(0xF8, 0x29, 0x80, 0x13, 0x21, 0x22, 0x31, 0x32, 0x33));
        PdfJpxPackets.Block block = terminated.packets.precincts[0][0].blocks[0];
        Check.equal(3, block.codewords.size(), "three one-pass arithmetic codewords");
        codeword(block.codewords.get(0), false, 1, 0x13);
        codeword(block.codewords.get(1), false, 1, 0x21, 0x22);
        codeword(block.codewords.get(2), false, 1, 0x31, 0x32, 0x33);
        Fixture combined = new Fixture(5, 1);
        read(combined, 0, cursor(0xFE, 0x51, 0x24, 0x92, 0x49, 0x24, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10));
        block = combined.packets.precincts[0][0].blocks[0];
        Check.equal(11, block.codewords.size(), "TERMALL limits every segment to one pass");
        codeword(block.codewords.get(9), false, 1, 9);
        codeword(block.codewords.get(10), true, 1, 10);
    }

    /** Reads a complete synthetic packet. / 합성한 완전한 패킷 하나를 읽는다.
     * @param fixture packet parser and its progression / 패킷 해석기와 진행 순서
     * @param number packet index / 패킷 색인
     * @param input encoded packet / 인코딩한 패킷
     * @throws PdfException if encoded bytes or lengths cannot be read / 인코딩 바이트나 길이를 읽지 못했을 때
     */
    private static void read(Fixture fixture, int number, PdfJpxCursor input) throws PdfException {
        fixture.packets.header(input, fixture.order.precinct(number), fixture.order.layer(number)).consume(input);
        Check.equal(0, input.remaining(), "declared lengths account for the entire packet");
    }

    /** Checks one continued codeword's coding type, pass count and bytes. / 이어 붙인 한 부호어의 부호화 종류와 패스 수·바이트를 확인한다.
     * @param segment codeword read from the packet / 패킷에서 읽은 부호어
     * @param raw expected use of raw bits / 원시 비트 사용 여부의 기댓값
     * @param passes expected segment pass count / 기대 세그먼트 패스 수
     * @param bytes expected encoded bytes / 기대 인코딩 바이트
     * @throws PdfException if fixture bytes cannot be joined / 시험 자료 바이트를 연결하지 못했을 때
     */
    private static void codeword(PdfJpxPackets.Codeword segment, boolean raw, int passes, int... bytes) throws PdfException {
        Check.isTrue(raw == segment.raw, "raw or MQ mode");
        Check.equal(passes, segment.passes, "segment pass count");
        byte[] actual = segment.bytes();
        Check.equal(bytes.length, actual.length, "segment byte count");
        // 기여분을 이어 붙인 각 바이트를 순서대로 비교한다.
        for (int i = 0; i < bytes.length; i++) {
            Check.equal(bytes[i], actual[i] & 255, "segment byte " + i);
        }
    }

    /** Starts a cursor with unsigned fixture bytes. / 부호 없는 시험 바이트로 커서를 시작한다.
     * @param bytes unsigned input bytes / 부호 없는 입력 바이트
     * @return cursor positioned at the beginning / 시작에 위치한 커서
     */
    private static PdfJpxCursor cursor(int... bytes) {
        byte[] data = new byte[bytes.length];
        // 시험 입력을 바이트 단위로 조립한다.
        for (int i = 0; i < bytes.length; i++) {
            data[i] = (byte) bytes[i];
        }
        return new PdfJpxCursor(data);
    }

    /** One-pixel tile with two quality layers for packet fixtures. / 패킷 시험용 두 품질 계층을 가진 한 화소 타일. */
    private static final class Fixture {
        /** Shared code-block state for both packets. / 두 패킷에서 공유하는 코드 블록 상태. */
        final PdfJpxPackets packets;
        /** The two packets of the tile in LRCP order. / LRCP 순서로 저장한 타일의 두 패킷. */
        final PdfJpxProgression order;

        /** Creates the coding defaults for one block of reversible samples. / 가역 샘플 한 블록의 부호화 기본값을 만든다.
         * @throws IOException if the frame or coding settings cannot be read / 프레임이나 부호화 설정을 읽지 못했을 때
         */
        Fixture() throws IOException {
            this(0, 2);
        }

        /** Creates a fixture with requested coding style and layer count. / 요청한 부호화 설정과 계층 수로 시험 자료를 만든다.
         * @param style code-block style flags / 코드 블록 설정 플래그
         * @param layers quality layer count / 품질 계층 수
         * @throws IOException if the frame or coding settings cannot be read / 프레임이나 부호화 설정을 읽지 못했을 때
         */
        Fixture(int style, int layers) throws IOException {
            PdfJpxContainer container = PdfJpxContainer.read(PdfJpxGeometryTest.sizStream(
                    new int[] { 1, 1, 0, 0, 1, 1, 0, 0 }, new int[][] { { 7, 1, 1 } }));
            PdfJpxGeometry geometry = PdfJpxGeometry.read(container.codestream(), container);
            PdfJpxOptions options = new PdfJpxOptions(1);
            options.read(0xFF52, cursor(0, 0, 0, layers, 0, 0, 0, 0, style, 1));
            options.read(0xFF5C, cursor(0x40, 0x40));
            PdfJpxOptions.Effective resolved = options.resolve(null);
            PdfJpxPacketGrid grid = new PdfJpxPacketGrid(geometry, 0, resolved);
            order = new PdfJpxProgression(grid, resolved.coding);
            packets = new PdfJpxPackets(grid, resolved);
        }
    }
}
