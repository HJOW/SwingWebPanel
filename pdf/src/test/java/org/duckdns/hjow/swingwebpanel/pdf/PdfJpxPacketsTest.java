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
        Check.equal(3, block.codeword.passes, "both contributions extend the same codeword");
        Check.equal(4, block.lengthBits, "incremented Lblock persists in the block");
        byte[] bytes = block.codeword.bytes();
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
            PdfJpxContainer container = PdfJpxContainer.read(PdfJpxGeometryTest.sizStream(
                    new int[] { 1, 1, 0, 0, 1, 1, 0, 0 }, new int[][] { { 7, 1, 1 } }));
            PdfJpxGeometry geometry = PdfJpxGeometry.read(container.codestream(), container);
            PdfJpxOptions options = new PdfJpxOptions(1);
            options.read(0xFF52, cursor(0, 0, 0, 2, 0, 0, 0, 0, 0, 1));
            options.read(0xFF5C, cursor(0x40, 0x40));
            PdfJpxOptions.Effective resolved = options.resolve(null);
            PdfJpxPacketGrid grid = new PdfJpxPacketGrid(geometry, 0, resolved);
            order = new PdfJpxProgression(grid, resolved.coding);
            packets = new PdfJpxPackets(grid, resolved);
        }
    }
}
