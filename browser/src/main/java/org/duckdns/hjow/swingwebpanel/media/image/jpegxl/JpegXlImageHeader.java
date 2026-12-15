package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Image dimensions and orientation at the start of the JPEG XL image header (ISO/IEC 18181-1 D.1 to D.3).
 * <p>
 * JPEG XL 이미지 헤더 앞부분에 기록된 이미지 크기와 방향(ISO/IEC 18181-1 D.1~D.3).
 */
final class JpegXlImageHeader {

    /** Bit widths selected by a full-size dimension field. / 전체 크기 필드가 선택하는 비트 너비. */
    private static final int[] SIZE_BITS = { 9, 13, 18, 30 };

    /** Numerators for aspect ratio codes one through seven. / 종횡비 코드 1~7의 분자. */
    private static final int[] ASPECT_WIDTH = { 1, 6, 4, 3, 16, 5, 2 };

    /** Denominators for aspect ratio codes one through seven. / 종횡비 코드 1~7의 분모. */
    private static final int[] ASPECT_HEIGHT = { 1, 5, 3, 2, 9, 4, 1 };

    /** Stored width before applying orientation. / 방향 적용 전 저장 너비. */
    final int width;

    /** Stored height before applying orientation. / 방향 적용 전 저장 높이. */
    final int height;

    /** Image orientation in the range 1 to 8. / 1~8 범위의 이미지 방향. */
    final int orientation;

    /**
     * Records checked dimensions and orientation.
     * <p>
     * 검증한 크기와 방향을 저장한다.
     *
     * @param width stored width / 저장 너비
     * @param height stored height / 저장 높이
     * @param orientation image orientation / 이미지 방향
     */
    private JpegXlImageHeader(int width, int height, int orientation) {
        this.width = width;
        this.height = height;
        this.orientation = orientation;
    }

    /**
     * Reads through the orientation field and leaves any following metadata in the bit reader.
     * <p>
     * 방향 필드까지 읽고 그 뒤의 메타데이터는 비트 판독기에 남겨 둔다.
     *
     * @param bits reader at the codestream start / 코드스트림 시작 위치의 판독기
     * @param level Main profile level / Main 프로필 레벨
     * @param limits decoder limits / 디코더 한도
     * @return checked header prefix / 검사한 헤더 앞부분
     * @throws MediaException if a field is invalid, truncated or exceeds the image size limits / 값이 잘못되었거나 잘렸거나 이미지 한도를 넘으면 발생
     */
    static JpegXlImageHeader read(JpegXlBits bits, JpegXlLevel level, DecodeLimits limits) throws MediaException {
        if (bits.read(16) != 0x0aff) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid JPEG XL codestream marker");
        }
        boolean multiplesOfEight = bits.read(1) != 0;
        long height = dimension(bits, multiplesOfEight);
        int ratio = (int) bits.read(3);
        // 종횡비 코드가 0일 때만 너비를 스트림에서 읽는다. 나머지는 정수 나눗셈으로 계산한다.
        long width = ratio == 0 ? dimension(bits, multiplesOfEight)
                : height * ASPECT_WIDTH[ratio - 1] / ASPECT_HEIGHT[ratio - 1];
        level.validateSize(width, height);
        limits.checkImageSize(width, height);
        boolean allDefault = bits.read(1) != 0;
        // 기본 메타데이터는 추가 필드 플래그도 저장하지 않는다.
        boolean extraFields = !allDefault && bits.read(1) != 0;
        int orientation = extraFields ? 1 + (int) bits.read(3) : 1;
        return new JpegXlImageHeader((int) width, (int) height, orientation);
    }

    /**
     * Returns the oriented image width.
     * <p>
     * 방향 적용 후의 이미지 너비를 돌려준다.
     *
     * @return displayed width / 표시 너비
     */
    int displayWidth() {
        return orientation >= 5 ? height : width;
    }

    /**
     * Returns the oriented image height.
     * <p>
     * 방향 적용 후의 이미지 높이를 돌려준다.
     *
     * @return displayed height / 표시 높이
     */
    int displayHeight() {
        return orientation >= 5 ? width : height;
    }

    /**
     * Reads a stored dimension in the representation selected by the size header.
     * <p>
     * 크기 머리가 선택한 형식에 따라 저장 치수 하나를 읽는다.
     *
     * @param bits image bits / 이미지 비트
     * @param multiplesOfEight whether to use the compact encoding / 8의 배수 축약 형식 사용 여부
     * @return dimension in pixels / 화소 단위 치수
     * @throws MediaException if the dimension is truncated / 치수가 잘렸을 때 발생
     */
    private static long dimension(JpegXlBits bits, boolean multiplesOfEight) throws MediaException {
        if (multiplesOfEight) {
            return (bits.read(5) + 1) * 8;
        }
        return 1 + bits.read(SIZE_BITS[(int) bits.read(2)]);
    }
}
