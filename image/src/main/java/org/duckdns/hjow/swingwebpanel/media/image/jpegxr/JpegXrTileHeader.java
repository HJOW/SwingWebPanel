package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads a spatial or frequency tile packet header before its macroblock data (T.832 §8.7).
 * T.832 8.7절에 따라 매크로블록 자료 앞의 공간 또는 주파수 타일 패킷 머리를 읽는다. */
final class JpegXrTileHeader {
    /** Packet containing all spatially ordered bands. / 공간 순서의 전체 밴드를 담은 패킷. */
    static final int SPATIAL = -1;
    /** Frequency packet containing DC coefficients. / DC 계수를 담은 주파수 패킷. */
    static final int DC = 0;
    /** Frequency packet containing low-pass coefficients. / 저역 계수를 담은 주파수 패킷. */
    static final int LOWPASS = 1;
    /** Frequency packet containing high-pass coefficients. / 고역 계수를 담은 주파수 패킷. */
    static final int HIGHPASS = 2;
    /** Frequency packet containing refinement bits. / 보정 비트를 담은 주파수 패킷. */
    static final int FLEXBITS = 3;

    /** Quantizer fields supplied by this packet for the primary plane. / 현재 패킷이 기본 평면에 제공하는 양자화 필드. */
    final PlaneQuantizers primary;
    /** Quantizer fields for interleaved alpha, or null. / 교차 저장한 알파의 양자화 필드. 없으면 null. */
    final PlaneQuantizers alpha;
    /** Number of flexbits trimmed from coefficients of this tile. / 이 타일의 계수에서 절삭하는 플렉스비트 수. */
    final int trimFlexbits;

    /** A packet's quantizer fields for one plane. / 패킷 하나가 한 평면에 제공하는 양자화 필드. */
    static final class PlaneQuantizers {
        /** DC indices per component, or null outside the DC or spatial packet. / 성분별 DC 지수. DC 또는 공간 패킷이 아니면 null. */
        int[] dc;
        /** Low-pass indices or reuse marker, or null if the packet has no low-pass header. / 저역 지수 또는 재사용 표시. 저역 헤더가 없으면 null. */
        BandQuantizers lowpass;
        /** High-pass indices or reuse marker, or null if the packet has no high-pass header. / 고역 지수 또는 재사용 표시. 고역 헤더가 없으면 null. */
        BandQuantizers highpass;

        /** Creates a record of the plane's fields for a packet. / 패킷에 들어 있는 평면 필드 레코드를 만든다. */
        PlaneQuantizers() {
        }
    }

    /** Quantizer sets of one frequency band. / 주파수 밴드 하나의 양자화 지수 집합. */
    static final class BandQuantizers {
        /** Sets indexed by quantizer and component, or null to reuse the preceding band. / 지수 그룹과 성분별 값. 앞 밴드를 재사용하면 null. */
        final int[][] sets;

        /** Stores explicit quantizer sets or their reuse marker. / 명시 양자화 지수 집합 또는 재사용 표시를 저장한다.
         * @param sets the sets or null / 지수 집합 또는 null */
        BandQuantizers(int[][] sets) {
            this.sets = sets;
        }

        /** Reads a macroblock's quantizer selection when more than one set is available.
         * 양자화 지수 집합이 둘 이상이면 매크로블록의 집합 선택을 읽는다.
         * @param bits packet containing the selection / 집합 선택이 들어 있는 패킷
         * @return index of the selected quantizer set / 선택한 집합의 번호
         * @throws MediaException when the selection is truncated or invalid / 선택 값이 잘리거나 잘못되었으면 발생 */
        int readIndex(JpegXrBits bits) throws MediaException {
            // 첫 집합을 재사용하거나 집합이 하나뿐이면 선택 비트가 없다.
            if (sets == null || sets.length == 1 || !bits.flag()) {
                return 0;
            }
            int width = Math.max(1, 32 - Integer.numberOfLeadingZeros(sets.length - 2));
            int selected = bits.read(width) + 1;
            if (selected >= sets.length) {
                throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: reserved macroblock quantizer index");
            }
            return selected;
        }
    }

    /** Stores the quantizers and trim value of a packet. / 패킷에서 읽은 양자화 지수와 절삭 값을 저장한다.
     * @param primary primary plane fields / 기본 평면 필드
     * @param alpha interleaved alpha fields / 교차 저장한 알파 평면 필드
     * @param trimFlexbits trim value / 절삭할 비트 수 */
    private JpegXrTileHeader(PlaneQuantizers primary, PlaneQuantizers alpha, int trimFlexbits) {
        this.primary = primary;
        this.alpha = alpha;
        this.trimFlexbits = trimFlexbits;
    }

    /** Reads a tile header and leaves the stream at the first macroblock field. / 타일 헤더를 읽고 첫 매크로블록 필드에서 멈춘다.
     * @param bits bits bounded by the packet's physical length / 패킷 길이로 제한한 비트
     * @param stream coded image with its plane settings / 평면 설정이 있는 부호화 영상
     * @param band frequency band number or SPATIAL / 주파수 밴드 번호 또는 SPATIAL
     * @return parsed tile packet fields / 해석한 타일 패킷 필드
     * @throws MediaException for an invalid marker or a truncated packet / 잘못된 시작 코드나 잘린 패킷이면 발생 */
    static JpegXrTileHeader read(JpegXrBits bits, JpegXrCodestream stream, int band) throws MediaException {
        if (stream.image.frequencyMode ? band < DC || band >= stream.primary.bands : band != SPATIAL) {
            throw new IllegalArgumentException("invalid JPEG XR packet band");
        }
        if (bits.read(24) != 1) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: missing tile packet start code");
        }
        bits.read(8);
        int trim = (band == SPATIAL || band == FLEXBITS) && stream.image.trimsFlexbits ? bits.read(4) : 0;
        PlaneQuantizers primary = readPlane(bits, stream.primary, band);
        PlaneQuantizers alpha = stream.alpha == null ? null : readPlane(bits, stream.alpha, band);
        return new JpegXrTileHeader(primary, alpha, trim);
    }

    /** Reads the quantization parameters assigned to one plane within a packet. / 패킷 안에서 한 평면에 속한 양자화 정보를 읽는다.
     * @param bits current packet bits / 현재 패킷 비트
     * @param plane plane-wide settings / 평면 공용 설정
     * @param band frequency band number or SPATIAL / 주파수 밴드 번호 또는 SPATIAL
     * @return this packet's fields for the plane / 이 패킷이 평면에 제공하는 필드
     * @throws MediaException for invalid quantizer syntax or a truncated field / 잘못된 양자화 형식이나 잘린 필드면 발생 */
    private static PlaneQuantizers readPlane(JpegXrBits bits, JpegXrPlaneHeader plane, int band) throws MediaException {
        PlaneQuantizers fields = new PlaneQuantizers();
        if (band == SPATIAL || band == DC) {
            fields.dc = plane.dc == null ? JpegXrPlaneHeader.quantizers(bits, plane.components) : plane.dc;
        }
        if ((band == SPATIAL || band == LOWPASS) && plane.bands > 1) {
            fields.lowpass = readBand(bits, plane.lowpass, plane.components);
        }
        if ((band == SPATIAL || band == HIGHPASS) && plane.bands > 2) {
            fields.highpass = readBand(bits, plane.highpass, plane.components);
        }
        return fields;
    }

    /** Reads a plane-wide, inherited or tile-specific set of quantizer indices. / 공용 지수, 재사용 표시 또는 타일별 양자화 지수 집합을 읽는다.
     * @param bits current packet bits / 현재 패킷 비트
     * @param uniform plane-wide quantizers or null / 평면 공용 양자화 지수 또는 null
     * @param components coded component count / 부호화 성분 개수
     * @return quantizer sets or their reuse marker / 양자화 지수 집합 또는 재사용 표시
     * @throws MediaException for invalid quantizers or a truncated field / 잘못된 양자화 지수나 잘린 필드면 발생 */
    private static BandQuantizers readBand(JpegXrBits bits, int[] uniform, int components) throws MediaException {
        if (uniform != null) {
            return new BandQuantizers(new int[][] { uniform });
        }
        if (bits.flag()) {
            return new BandQuantizers(null);
        }
        int count = bits.read(4) + 1;
        int[][] sets = new int[count][];
        // 각 양자화 집합은 평면의 성분 개수에 맞춰 따로 해석한다.
        for (int i = 0; i < count; i++) {
            sets[i] = JpegXrPlaneHeader.quantizers(bits, components);
        }
        return new BandQuantizers(sets);
    }
}
