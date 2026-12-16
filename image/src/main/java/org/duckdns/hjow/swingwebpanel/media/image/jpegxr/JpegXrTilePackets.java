package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Opens a JPEG XR tile's band inputs in shared spatial or separate frequency mode.
 * 공간 공용 또는 주파수별 모드에서 JPEG XR 타일 밴드 입력을 연다. */
final class JpegXrTilePackets {
    /** DC input or the shared spatial packet. / DC 입력 또는 공간 공용 패킷. */
    final JpegXrBits dc;
    /** Low-pass input or null if the band is absent. / 저역 입력. 밴드가 없으면 null. */
    final JpegXrBits lowpass;
    /** High-pass input or null if the band is absent. / 고역 입력. 밴드가 없으면 null. */
    final JpegXrBits highpass;
    /** Refinement input or null if the packet is omitted. / 보정 입력. 패킷을 생략했으면 null. */
    final JpegXrBits flex;
    /** Main plane quantizers for all present bands. / 있는 각 밴드에서 기본 평면의 양자화 지수. */
    final JpegXrTileHeader.PlaneQuantizers primary;
    /** Interleaved alpha quantizers, or null when absent. / 교차 저장 알파의 양자화 지수. 없으면 null. */
    final JpegXrTileHeader.PlaneQuantizers alpha;
    /** Number of refinement bits discarded by the encoder. / 인코더가 버린 보정 비트 수. */
    final int trim;

    /** Opens the tile inputs, consuming the header of each before macroblock data.
     * 타일 입력을 열고 각 패킷의 매크로블록 자료 앞까지 패킷 머리를 읽는다.
     * @param stream parsed coded image / 해석한 부호화 영상
     * @param tile raster tile index / 행 우선 타일 번호
     * @throws MediaException if a required packet is missing or if a header is damaged / 필수 패킷이 없거나 패킷 머리가 손상되면 발생 */
    JpegXrTilePackets(JpegXrCodestream stream, int tile) throws MediaException {
        int bands = stream.primary.bands;
        if (!stream.image.frequencyMode) {
            dc = requiredPacket(stream, tile);
            JpegXrTileHeader header = JpegXrTileHeader.read(dc, stream, JpegXrTileHeader.SPATIAL);
            primary = header.primary;
            alpha = header.alpha;
            lowpass = bands > 1 ? dc : null;
            highpass = bands > 2 ? dc : null;
            flex = bands > 3 ? dc : null;
            trim = header.trimFlexbits;
            return;
        }
        int base = tile * bands;
        dc = requiredPacket(stream, base);
        JpegXrTileHeader dcHeader = JpegXrTileHeader.read(dc, stream, JpegXrTileHeader.DC);
        primary = dcHeader.primary;
        alpha = dcHeader.alpha;
        // 주파수 모드에서는 각 대역의 패킷과 양자화 머리를 독립적으로 읽는다.
        lowpass = bands > 1 ? requiredPacket(stream, base + JpegXrTileHeader.LOWPASS) : null;
        if (lowpass != null) {
            JpegXrTileHeader lpHeader = JpegXrTileHeader.read(lowpass, stream, JpegXrTileHeader.LOWPASS);
            primary.lowpass = lpHeader.primary.lowpass;
            if (alpha != null) {
                alpha.lowpass = lpHeader.alpha.lowpass;
            }
        }
        highpass = bands > 2 ? requiredPacket(stream, base + JpegXrTileHeader.HIGHPASS) : null;
        if (highpass != null) {
            JpegXrTileHeader hpHeader = JpegXrTileHeader.read(highpass, stream, JpegXrTileHeader.HIGHPASS);
            primary.highpass = hpHeader.primary.highpass;
            if (alpha != null) {
                alpha.highpass = hpHeader.alpha.highpass;
            }
        }
        flex = bands > 3 ? stream.packet(base + JpegXrTileHeader.FLEXBITS) : null;
        trim = flex == null ? 0 : JpegXrTileHeader.read(flex, stream, JpegXrTileHeader.FLEXBITS).trimFlexbits;
    }

    /** Opens a required spatial, DC, low-pass or high-pass packet. / 필수 공간·DC·저역·고역 패킷을 연다.
     * @param stream parsed coded image / 해석한 부호화 영상
     * @param index packet number in the tile index / 타일 인덱스의 패킷 번호
     * @return bits bounded by the packet's boundaries / 패킷 경계로 제한한 비트
     * @throws MediaException if the packet is missing or invalid / 패킷이 없거나 잘못되면 발생 */
    private static JpegXrBits requiredPacket(JpegXrCodestream stream, int index) throws MediaException {
        JpegXrBits packet = stream.packet(index);
        if (packet == null) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: a required tile packet is missing");
        }
        return packet;
    }
}
