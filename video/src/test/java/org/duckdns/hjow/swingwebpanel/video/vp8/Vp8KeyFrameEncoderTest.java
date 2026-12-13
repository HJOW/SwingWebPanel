package org.duckdns.hjow.swingwebpanel.video.vp8;

import java.awt.image.BufferedImage;
import java.util.Random;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8Frame;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.RtpPacket;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.Vp8RtpAssembler;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.Vp8RtpPacketizer;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.video.YuvColor;

/** Checks independent VP8 pictures and the encoder's partial macroblock edges. / 독립 VP8 화면과 인코더의 부분 매크로블록 경계를 검증한다. */
public final class Vp8KeyFrameEncoderTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp8KeyFrameEncoderTest() {
    }

    /** Checks a changing color pattern, odd dimensions and the lower right extended corner. / 바뀌는 색상 패턴과 홀수 치수 및 우하단 모서리 확장을 검증한다.
     * @throws Exception on an invalid encoded frame / 부호화 프레임이 유효하지 않으면 발생 */
    public void testOddSizedColorPattern() throws Exception {
        BufferedImage raster = new BufferedImage(19, 21, BufferedImage.TYPE_INT_RGB);
        int[] colors = { 0xf02020, 0x20e020, 0x2050e0, 0xddd020 };
        for (int row = 0; row < raster.getHeight(); row++) { // 매크로블록 경계에서 사분면의 색을 바꾼다.
            for (int col = 0; col < raster.getWidth(); col++) { // 홀수 크기 때문에 색차 가장자리 확장을 함께 확인한다.
                raster.setRGB(col, row, colors[(col < 16 ? 0 : 1) + (row < 16 ? 0 : 2)]);
            }
        }
        byte[] packet = Vp8KeyFrameEncoder.encode(raster);
        Vp8FrameHeader header = Vp8FrameHeader.parse(packet, 0, packet.length, DecodeLimits.DEFAULT);
        Check.isTrue(header.key && header.show, "standalone visible key frame");
        Vp8Frame decoded = new Vp8VideoFrames(DecodeLimits.DEFAULT).decode(packet);
        Check.equal(19, decoded.getWidth(), "odd visible width");
        Check.equal(21, decoded.getHeight(), "odd visible height");
        for (int i = 0; i < colors.length; i++) { // 각 사분면의 끝에서 RGB 복원값을 대조한다.
            int x = i % 2 == 0 ? 15 : 18;
            int y = i / 2 == 0 ? 15 : 20;
            closeColor(colors[i], rgb(decoded, x, y));
        }
    }

    /** Checks luma at multiple block contexts with deterministic random monochrome levels. / 결정적 무작위 회색 단계로 여러 블록 문맥의 휘도를 검사한다.
     * @throws Exception on encode or decode failure / 부호화나 복호가 실패하면 발생 */
    public void testChangingLumaAcrossMacroblocks() throws Exception {
        BufferedImage raster = new BufferedImage(36, 44, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(7741);
        for (int row = 0; row < 44; row += 4) { // 매크로블록을 가로지르는 서브블록마다 휘도를 결정한다.
            for (int col = 0; col < 36; col += 4) { // 흑백은 최댓값과 최솟값을 포함할 수 있다.
                int gray = random.nextInt(256);
                for (int y = row; y < row + 4; y++) { // 지정한 행에 같은 회색을 뿌린다.
                    for (int x = col; x < col + 4; x++) { // 블록의 각 픽셀을 같은 값으로 채운다.
                        raster.setRGB(x, y, gray * 0x010101);
                    }
                }
            }
        }
        Vp8Frame frame = new Vp8VideoFrames(DecodeLimits.DEFAULT).decode(Vp8KeyFrameEncoder.encode(raster));
        for (int row = 3; row < 44; row += 4) { // 복원 문맥이 이어진 각 블록 중앙부를 검사한다.
            for (int col = 3; col < 36; col += 4) { // 다음 매크로블록에서 토큰 문맥이 유지되었는지 확인한다.
                closeColor(raster.getRGB(col, row), rgb(frame, col, row));
            }
        }
    }

    /** Verifies that a new encoded picture can be decoded immediately after partial UDP loss. / 일부 UDP 유실 직후 새 부호화 화면을 곧바로 복호할 수 있는지 확인한다.
     * @throws Exception on encode or decode failure / 부호화나 복호가 실패하면 발생 */
    public void testDecoderRecoversAtTheNextRtpKeyPicture() throws Exception {
        BufferedImage raster = new BufferedImage(192, 144, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < raster.getWidth(); x++) { // 밝은 줄무늬는 실제 인코더로 여러 RTP 조각을 만든다.
            for (int y = 0; y < raster.getHeight(); y++) { // 각 행에 지정한 휘도 값을 넣는다.
                raster.setRGB(x, y, (x & 4) == 0 ? 0xf0f0f0 : 0x303030);
            }
        }
        Vp8RtpPacketizer packetizer = new Vp8RtpPacketizer(100, 15L, 65534, 3000L, 0);
        Vp8RtpAssembler assembler = new Vp8RtpAssembler(100, 15L);
        byte[] bytes = Vp8KeyFrameEncoder.encode(raster);
        byte[][] partial = packetizer.packetize(bytes, 0L);
        Check.isTrue(partial.length > 1, "first picture spans multiple packets");
        Check.equal(null, assembler.offer(RtpPacket.parse(partial[0], 0, partial[0].length)), "an incomplete picture is withheld");
        Vp8RtpAssembler.Frame complete = null;
        for (byte[] packet : packetizer.packetize(bytes, 40000000L)) { // 다음 키 프레임의 모든 조각을 받는다.
            complete = assembler.offer(RtpPacket.parse(packet, 0, packet.length));
        }
        Check.isTrue(complete != null && complete.isKeyFrame() && complete.isDiscontinuous(), "loss is signaled on the next key picture");
        Vp8Frame picture = new Vp8VideoFrames(DecodeLimits.DEFAULT).decode(complete.getData());
        closeColor(0xf0f0f0, rgb(picture, 2, 118));
        closeColor(0x303030, rgb(picture, 6, 118));
    }

    /** Converts one reconstructed sample under BT.601 limited range. / 복원한 표본 하나를 BT.601 제한 범위로 변환한다.
     * @param frame decoded VP8 picture / 복호 VP8 화면
     * @param x column in the visible frame / 표시 화면의 열
     * @param y row in the visible frame / 표시 화면의 행
     * @return reconstructed RGB value / 복원 RGB 값 */
    private static int rgb(Vp8Frame frame, int x, int y) {
        byte[] samples = frame.copyYuv420();
        int luma = frame.getWidth() * frame.getHeight();
        int cols = (frame.getWidth() + 1) / 2;
        int chroma = cols * ((frame.getHeight() + 1) / 2);
        int index = y / 2 * cols + x / 2;
        return new YuvColor(8, false, false).rgb(samples[frame.getWidth() * y + x] & 255, samples[luma + index] & 255,
                samples[luma + chroma + index] & 255);
    }

    /** Asserts close quantized values for each display channel. / 표시 채널마다 양자화 값이 가까운지 확인한다.
     * @param expected source RGB / 원본 RGB
     * @param actual reconstructed RGB / 복원 RGB */
    private static void closeColor(int expected, int actual) {
        for (int shift = 0; shift <= 16; shift += 8) { // 채널별 양자화와 변환 반올림을 허용한다.
            int error = ((expected >>> shift) & 255) - ((actual >>> shift) & 255);
            Check.isTrue(Math.abs(error) <= 5, "color error for " + Integer.toHexString(expected) + ": " + Integer.toHexString(actual));
        }
    }
}
