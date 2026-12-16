package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Distance table from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Resolves JPEG XL match distances and retains decoded samples in a bounded sliding window.
 * <p>
 * JPEG XL 일치 거리를 해석하고 복호한 표본을 제한된 이동 창에 보관한다.
 */
final class JpegXlLz77 {

    /** Maximum number of previous samples retained. / 보관할 이전 표본의 최대 개수. */
    private static final int WINDOW = 1 << 20;
    /** Pairs of horizontal and vertical offsets used when a row width is known. / 행 폭을 알 때 쓰는 수평·수직 오프셋 쌍. */
    private static final byte[] OFFSETS = {
        0, 1, 1, 0, 1, 1, -1, 1, 0, 2, 2, 0, 1, 2, -1, 2,
        2, 1, -2, 1, 2, 2, -2, 2, 0, 3, 3, 0, 1, 3, -1, 3,
        3, 1, -3, 1, 2, 3, -2, 3, 3, 2, -3, 2, 0, 4, 4, 0,
        1, 4, -1, 4, 4, 1, -4, 1, 3, 3, -3, 3, 2, 4, -2, 4,
        4, 2, -4, 2, 0, 5, 3, 4, -3, 4, 4, 3, -4, 3, 5, 0,
        1, 5, -1, 5, 5, 1, -5, 1, 2, 5, -2, 5, 5, 2, -5, 2,
        4, 4, -4, 4, 3, 5, -3, 5, 5, 3, -5, 3, 0, 6, 6, 0,
        1, 6, -1, 6, 6, 1, -6, 1, 2, 6, -2, 6, 6, 2, -6, 2,
        4, 5, -4, 5, 5, 4, -5, 4, 3, 6, -3, 6, 6, 3, -6, 3,
        0, 7, 7, 0, 1, 7, -1, 7, 5, 5, -5, 5, 7, 1, -7, 1,
        4, 6, -4, 6, 6, 4, -6, 4, 2, 7, -2, 7, 7, 2, -7, 2,
        3, 7, -3, 7, 7, 3, -7, 3, 5, 6, -5, 6, 6, 5, -6, 5,
        8, 0, 4, 7, -4, 7, 7, 4, -7, 4, 8, 1, 8, 2, 6, 6,
        -6, 6, 8, 3, 5, 7, -5, 7, 7, 5, -7, 5, 8, 4, 6, 7,
        -6, 7, 7, 6, -7, 6, 8, 5, 7, 7, -7, 7, 8, 6, 8, 7
    };

    /** Number of samples per row or zero for a byte stream. / 행당 표본 수 또는 바이트 스트림이면 0. */
    private final int rowWidth;
    /** Previous unsigned samples, stored by their 32-bit representation. / 32비트 표현으로 저장한 이전 부호 없는 표본. */
    private int[] history = new int[16];
    /** Total number of samples produced. / 지금까지 출력한 표본 수. */
    private long produced;
    /** Absolute source position of the next match sample. / 다음 일치 표본의 절대 원본 위치. */
    private long source;
    /** Samples remaining in the current match. / 현재 일치에 남은 표본 수. */
    private long remaining;

    /** Prepares an empty history for the given row width. / 지정한 행 폭에 맞춰 빈 기록을 준비한다. */
    JpegXlLz77(int rowWidth) {
        this.rowWidth = rowWidth;
    }

    /** Reports whether the next value comes from the active match. / 다음 값이 진행 중인 일치에서 나오는지 반환한다. */
    boolean hasCopy() {
        return remaining != 0;
    }

    /** Starts a match from a linear or a nearby-row distance. / 직선 거리 또는 주변 행 거리에서 복사를 시작한다. */
    void start(long length, long distanceCode) throws MediaException {
        if (length > 0xffffffffL) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XL LZ77 length exceeds 32 bits");
        }
        int special = rowWidth == 0 ? 0 : OFFSETS.length / 2;
        long distance = distanceCode + 1 - special;
        if (distanceCode < special) {
            int index = (int) distanceCode * 2;
            distance = Math.max(1, OFFSETS[index] + (long) rowWidth * OFFSETS[index + 1]);
        }
        source = produced - Math.min(Math.min(distance, WINDOW), produced);
        remaining = length;
    }

    /** Returns a matched sample and makes it available to overlapping copies. / 일치 표본을 돌려주며 겹치는 복사에도 사용할 수 있도록 기록한다. */
    long copy() {
        int previous = history[(int) source++ & (history.length - 1)];
        remaining--;
        save(previous & 0xffffffffL);
        return previous & 0xffffffffL;
    }

    /** Appends a sample and grows the history only as needed before wrapping. / 표본을 더하고 순환하기 전 필요만큼만 기록 공간을 늘린다. */
    void save(long sample) {
        if (produced == history.length && history.length < WINDOW) {
            history = Arrays.copyOf(history, history.length * 2);
        }
        history[(int) produced++ & (history.length - 1)] = (int) sample;
    }
}
