package uicheck;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;

/** Exports an odd-sized VP8 color fixture for an independent decoder. / 독립 복호기에 홀수 치수의 VP8 색상 시험 화면을 내보낸다. */
public final class Vp8EncoderFixture {
    /** Visible columns in the fixture. / 시험 화면의 표시 열 수. */
    private static final int WIDTH = 19;
    /** Visible rows in the fixture. / 시험 화면의 표시 행 수. */
    private static final int HEIGHT = 21;

    /** Prevents construction of the command-line fixture. / 명령줄 시험 도구의 생성을 막는다. */
    private Vp8EncoderFixture() {
    }

    /** Writes one VP8 frame in a minimal IVF file at an unused path. / 지정한 새 경로의 최소 IVF 파일에 VP8 프레임을 쓴다.
     * @param args single output file / 출력 파일 인수 하나
     * @throws Exception when an input or output error occurs / 입력 또는 출력 오류 때 발생 */
    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            throw new IllegalArgumentException("Usage: Vp8EncoderFixture OUTPUT.ivf");
        }
        LiveVideoEncoder encoder = (LiveVideoEncoder) Class.forName("org.duckdns.hjow.swingwebpanel.video.WebmVideoProvider").newInstance();
        BufferedImage picture = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        int[] colors = { 0xf02020, 0x20e020, 0x2050e0, 0xddd020 };
        for (int row = 0; row < HEIGHT; row++) { // 네 매크로블록의 색을 다르게 만들어 색차까지 확인한다.
            for (int col = 0; col < WIDTH; col++) { // 오른쪽과 아래의 부분 매크로블록을 포함한다.
                picture.setRGB(col, row, colors[(col < 16 ? 0 : 1) + (row < 16 ? 0 : 2)]);
            }
        }
        byte[] encoded = encoder.encodeVp8(picture);
        ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.put(new byte[] { 'D', 'K', 'I', 'F' }).putShort((short) 0).putShort((short) 32);
        header.put(new byte[] { 'V', 'P', '8', '0' }).putShort((short) WIDTH).putShort((short) HEIGHT);
        header.putInt(30).putInt(1).putInt(1).putInt(0).putInt(encoded.length).putLong(0L);
        File destination = new File(args[0]);
        if (!destination.createNewFile()) {
            throw new IllegalArgumentException("Fixture destination already exists");
        }
        FileOutputStream output = new FileOutputStream(destination);
        try {
            output.write(header.array());
            output.write(encoded);
        } finally {
            output.close();
        }
        System.out.println("[vp8] " + WIDTH + "x" + HEIGHT + " key frame, " + encoded.length + " bytes");
    }
}
