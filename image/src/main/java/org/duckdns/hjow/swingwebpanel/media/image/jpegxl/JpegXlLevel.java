package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Limits for the JPEG XL Main profile levels defined by ISO/IEC 18181-1.
 * <p>
 * ISO/IEC 18181-1이 정의한 JPEG XL Main 프로필의 레벨 한도.
 */
enum JpegXlLevel {

    /** Level assumed if no other level is signalled. / 다른 레벨을 표시하지 않았을 때의 기본 레벨. */
    LEVEL_5(1L << 18, 1L << 28),

    /** Level for larger images and additional channel formats. / 더 큰 이미지와 추가 채널 형식을 위한 레벨. */
    LEVEL_10(1L << 30, 1L << 40);

    /** Largest permissible width or height in pixels. / 허용하는 최대 너비 또는 높이의 화소 수. */
    private final long maximumSide;

    /** Largest permissible product of width and height. / 너비와 높이 곱의 최대값. */
    private final long maximumArea;

    /**
     * Records the image bounds of the specified level.
     * <p>
     * 해당 레벨에서 허용하는 이미지 크기를 기록한다.
     *
     * @param maximumSide largest dimension / 최대 치수
     * @param maximumArea largest pixel count / 최대 화소 수
     */
    JpegXlLevel(long maximumSide, long maximumArea) {
        this.maximumSide = maximumSide;
        this.maximumArea = maximumArea;
    }

    /**
     * Verifies the bounds of a main image or frame against its declared level.
     * <p>
     * 주 이미지나 프레임의 크기가 선언된 레벨의 한도를 지키는지 검사한다.
     *
     * @param width width in pixels / 너비의 화소 수
     * @param height height in pixels / 높이의 화소 수
     * @throws MediaException if the image dimensions contradict the declared level / 치수가 레벨과 맞지 않을 때 발생
     */
    void validateSize(long width, long height) throws MediaException {
        // 각 변을 먼저 검사하여 화소 수를 계산할 때 정수 범위를 넘지 않게 한다.
        if (width <= 0 || height <= 0 || width > maximumSide || height > maximumSide || width * height > maximumArea) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XL image size exceeds " + name());
        }
    }
}
