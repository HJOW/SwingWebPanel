package org.duckdns.hjow.swingwebpanel.media.image.avif;

import java.awt.image.BufferedImage;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Supplies complete AV1 temporal units to the shared decoder for the optional video module.
 * Keep one instance in decode order and discard it after a failed unit or a seek to a random access point.
 * <p>
 * 선택 비디오 모듈에서 쓰는 완전한 AV1 시간 단위를 공용 복호기에 전달한다.
 * 디코딩 순서대로 한 인스턴스를 쓰며, 실패하거나 임의 접근 지점으로 탐색하면 새 인스턴스를 만든다.
 */
public final class Av1VideoFrames {

    /** Decoder holding the current sequence and references. / 현재 시퀀스와 참조를 가진 복호기. */
    private final Av1Decoder decoder;

    /**
     * Initializes a video decode sequence.
     * <p>
     * 비디오 디코딩 시퀀스를 초기화한다.
     * @param limits the frame and encoded size limits / 프레임과 부호화 크기 제한
     * @param configObus sequence metadata from the configuration record / 초기화 레코드에서 가져온 시퀀스 메타데이터
     * @throws MediaException if settings are damaged or unsupported / 설정이 손상되었거나 미지원이면
     */
    public Av1VideoFrames(DecodeLimits limits, byte[] configObus) throws MediaException {
        this(limits, configObus, 0);
    }

    /** Initializes decoding and checks sequence headers against the container's recorded bit depth.
     * 디코딩을 초기화하고 시퀀스 헤더를 컨테이너의 비트 깊이와 대조한다.
     * @param limits frame and encoded size limits / 프레임과 부호화 크기 제한
     * @param configObus metadata from the configuration record / 초기화 레코드에서 가져온 메타데이터
     * @param bitDepth declared depth (8 or 10), or zero if unspecified / 선언한 비트 깊이(8 또는 10), 지정하지 않았으면 0
     * @throws MediaException if settings are damaged or unsupported / 설정이 손상되었거나 미지원이면 */
    public Av1VideoFrames(DecodeLimits limits, byte[] configObus, int bitDepth) throws MediaException {
        if (bitDepth != 0 && bitDepth != 8 && bitDepth != 10) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "AV1: unsupported video bit depth");
        }
        decoder = new Av1Decoder(limits, true, bitDepth);
        decoder.configure(configObus);
    }

    /**
     * Decodes a WebM packet, and returns its displayed image if the packet shows one.
     * <p>
     * WebM 패킷을 복호하고 화면을 표시하는 패킷이면 그 이미지를 반환한다.
     * @param packet the complete temporal unit / 완전한 시간 단위
     * @return the display image, or null for a hidden unit / 표시할 이미지 또는 숨은 단위이면 null
     * @throws MediaException if decoding fails / 복호 실패 시
     */
    public BufferedImage decode(byte[] packet) throws MediaException {
        try {
            List<Av1Picture> pictures = decoder.decodeTemporalUnit(packet, 0, packet.length);
            // 참조 전용 프레임은 복호기에 남고 표시할 화면만 변환한다.
            if (pictures.isEmpty()) {
                return null;
            }
            Av1Picture picture = pictures.get(0);
            int[] argb = AvifDecoder.toDisplayPixels(picture, null, false);
            BufferedImage image = new BufferedImage(picture.width, picture.height, BufferedImage.TYPE_INT_RGB);
            image.setRGB(0, 0, picture.width, picture.height, argb, 0, picture.width);
            return image;
        } catch (IndexOutOfBoundsException e) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid AV1 packet boundaries", e);
        }
    }
}
