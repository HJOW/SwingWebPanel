package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.video.vp8.Vp8KeyFrameEncoder;

/** Verifies independent VP8 alpha frames across seeks. / 탐색할 때 독립 VP8 알파 프레임을 확인한다. */
public final class WebmAlphaTest {
    /** Creates this test. / 시험을 만든다. */
    public WebmAlphaTest() { }

    /** Builds a small EBML element with a two-byte size. / 2바이트 크기 표지를 쓰는 작은 EBML 요소를 만든다.
     * @param id element identifier / 요소 식별자
     * @param fields contents / 내용
     * @return encoded element / 인코딩한 요소 */
    private static byte[] element(int id, byte[]... fields) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // 식별자의 첫 유효 바이트부터 순서대로 기록한다.
        for (int shift = 24; shift >= 0; shift -= 8) {
            if ((id >>> shift) != 0) out.write(id >>> shift);
        }
        int length = 0;
        for (byte[] part : fields) length += part.length; // 본문 크기를 합산한다.
        Check.isTrue(length < 16383, "fixture length");
        out.write(0x40 | (length >>> 8));
        out.write(length);
        for (byte[] part : fields) out.write(part, 0, part.length); // 하위 요소를 순서대로 쓴다.
        return out.toByteArray();
    }

    /** Encodes one red picture and a gray opacity plane. / 빨강 영상과 회색 불투명도 평면을 인코딩한다.
     * @param time milliseconds / 밀리초
     * @param mask grayscale color / 회색 값
     * @return block group / 블록 그룹
     * @throws Exception on encoding failure / 인코딩 실패 시 */
    private static byte[] frame(int time, int mask) throws Exception {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        try {
            g.setColor(java.awt.Color.RED);
            g.fillRect(0, 0, 16, 16);
            byte[] color = Vp8KeyFrameEncoder.encode(image);
            g.setColor(new java.awt.Color(mask, mask, mask));
            g.fillRect(0, 0, 16, 16);
            byte[] alpha = Vp8KeyFrameEncoder.encode(image);
            return element(0xa0, element(0xa1, new byte[] { (byte) 0x81, 0, (byte) time, 0 }, color),
                    element(0x75a1, element(0xa6, element(0xa5, alpha))));
        } finally {
            g.dispose();
        }
    }

    /** Checks the alpha plane before and after a backwards seek. / 역방향 탐색 전후의 알파 평면을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testAlphaSeek() throws Exception {
        byte[] one = { 1 };
        byte[] header = element(0x1a45dfa3, element(0x4282, "webm".getBytes("US-ASCII")));
        byte[] track = element(0xae, element(0xd7, one), element(0x83, one), element(0x86, "V_VP8".getBytes("US-ASCII")),
                element(0xe0, element(0x53c0, one)));
        byte[] segment = element(0x18538067, element(0x1654ae6b, track),
                element(0x1f43b675, element(0xe7, new byte[] { 0 }), frame(0, 0), frame(80, 255)));
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        data.write(header);
        data.write(segment);
        WebmVp8Video video = new WebmVp8Video(new WebmVideoIndex(new ArrayByteSource(data.toByteArray()), "V_VP8"));
        int first = video.frameAt(0).getRGB(8, 8);
        int second = video.frameAt(80000000).getRGB(8, 8);
        Check.isTrue((first >>> 24) < 30 && (second >>> 24) > 220, "decoded alpha");
        Check.isTrue((first & 0xff0000) > 0xdc0000, "red");
        Check.equal(first, video.frameAt(0).getRGB(8, 8), "alpha seek");
    }
}
