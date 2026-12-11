package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Supplies optional playback with independent, lossless VP9 key pictures.
 * <p>
 * 독립 무손실 VP9 키 화면을 선택 재생에 제공한다.
 */
public final class Vp9IntraVideoFrames {

    /** Utility class for independently coded pictures. / 독립 부호화 화면을 위한 유틸리티 클래스. */
    private Vp9IntraVideoFrames() {
    }

    /** Checks that a packet contains a supported independently coded frame. / 패킷에 지원하는 독립 부호화 프레임이 있는지 확인한다.
     * @param data a complete WebM packet / 완전한 WebM 패킷 하나
     * @param limits decoded size limits / 복호 크기 한도
     * @throws MediaException for damaged input or unsupported coding / 손상된 입력이거나 미지원 부호화이면
     */
    public static void validate(byte[] data, DecodeLimits limits) throws MediaException {
        header(data, limits);
    }

    /** Decodes a key packet and converts its color planes to a display image. / 키 패킷을 복호하고 색 평면을 표시 이미지로 바꾼다.
     * @param data a complete WebM packet / 완전한 WebM 패킷 하나
     * @param limits decoded size limits / 복호 크기 한도
     * @return the displayed image / 표시할 이미지
     * @throws MediaException if the packet is unsupported or corrupt / 패킷이 미지원이거나 손상되었으면
     */
    public static BufferedImage decode(byte[] data, DecodeLimits limits) throws MediaException {
        Vp9FrameHeader header = header(data, limits);
        Vp9CompressedHeader state = Vp9CompressedHeader.parse(data, header, Vp9DefaultProbabilities.newContext());
        Vp9LosslessFrame frame = Vp9LosslessFrame.decode(data, header, state);
        return display(frame, header);
    }

    /** Reads and validates the header of a supported key packet. / 지원하는 키 패킷의 헤더를 읽고 검증한다.
     * @param data a complete WebM packet / 완전한 WebM 패킷 하나
     * @param limits decoded size limits / 복호 크기 한도
     * @return checked frame header / 검증된 프레임 헤더
     * @throws MediaException if format or layout falls outside this decoder / 형식이나 배치가 복호기 지원 범위 밖이면
     */
    private static Vp9FrameHeader header(byte[] data, DecodeLimits limits) throws MediaException {
        Vp9Packet packet = Vp9Packet.parse(data);
        if (packet.count() != 1 || (data[0] & 0x0c) != 0) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "VP9 playback currently requires independent key frames");
        }
        Vp9FrameHeader header = Vp9FrameHeader.parse(data, 0, packet.end(0), new Vp9FrameHeader.Size[8], limits);
        if (!header.key || !header.show || !header.lossless || header.segmented || header.filterLevel != 0 || header.tileStarts.length != 1
                || header.colorSpace > 3 || header.size.width != header.size.renderWidth || header.size.height != header.size.renderHeight) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "VP9 playback requires unsegmented, single-tile lossless SDR key frames");
        }
        return header;
    }

    /** Converts the reconstructed BT.601 or BT.709 samples into display RGB. / 복원한 BT.601 또는 BT.709 표본을 표시 RGB로 바꾼다.
     * @param frame planar Profile 0 samples / Profile 0 평면 표본
     * @param header color configuration and picture size / 색상 설정과 화면 크기
     * @return display RGB image / 표시 RGB 이미지
     * @throws MediaException if the task is cancelled / 작업이 취소되면
     */
    private static BufferedImage display(Vp9LosslessFrame frame, Vp9FrameHeader header) throws MediaException {
        int width = header.size.width;
        int height = header.size.height;
        int[] pixels = new int[width * height];
        double kr = header.colorSpace == 2 ? 0.2126 : 0.299;
        double kb = header.colorSpace == 2 ? 0.0722 : 0.114;
        double kg = 1 - kr - kb;
        double chromaScale = header.fullRange ? 1 : 255.0 / 224;
        double lumaScale = header.fullRange ? 1 : 255.0 / 219;
        int lumaOffset = header.fullRange ? 0 : 16;
        for (int y = 0; y < height; y++) { // 휘도 위치마다 대응하는 4:2:0 색차 표본을 사용한다.
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "VP9 color conversion was cancelled");
            }
            int at = y * width;
            int luma = y * frame.strides[0];
            int chroma = (y / 2) * frame.strides[1];
            for (int x = 0; x < width; x++) { // 지정한 색상 행렬로 화소 하나를 변환한다.
                double yy = ((frame.samples[0][luma + x] & 255) - lumaOffset) * lumaScale;
                double cb = ((frame.samples[1][chroma + x / 2] & 255) - 128) * chromaScale;
                double cr = ((frame.samples[2][chroma + x / 2] & 255) - 128) * chromaScale;
                double red = yy + 2 * (1 - kr) * cr;
                double blue = yy + 2 * (1 - kb) * cb;
                double green = (yy - kr * red - kb * blue) / kg;
                pixels[at + x] = (channel(red) << 16) | (channel(green) << 8) | channel(blue);
            }
        }
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        return image;
    }

    /** Rounds and clips one display channel. / 표시 채널 하나를 반올림하고 범위를 제한한다.
     * @param sample converted channel sample / 변환한 채널 표본
     * @return an unsigned 8-bit display value / 부호 없는 8비트 표시 값
     */
    private static int channel(double sample) {
        return Math.max(0, Math.min(255, (int) Math.round(sample)));
    }
}
