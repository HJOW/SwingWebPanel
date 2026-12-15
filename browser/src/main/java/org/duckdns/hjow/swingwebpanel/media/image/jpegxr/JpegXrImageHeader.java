package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Image geometry and coding flags of the JPEG XR image header (T.832 §8.3).
 * T.832 8.3절이 정의하는 JPEG XR 이미지 헤더의 치수와 부호화 플래그. */
final class JpegXrImageHeader {
    /** First four bytes of the coded image signature. / 부호화 영상 서명의 처음 네 바이트. */
    private static final int SIGNATURE_FIRST = 0x574D5048;
    /** Last four bytes of the coded image signature. / 부호화 영상 서명의 끝 네 바이트. */
    private static final int SIGNATURE_LAST = 0x4F544F00;

    /** Size of the output image before display transformation. / 표시 변환 전의 출력 영상 너비. */
    int width;
    /** Height of the output image before display transformation. / 표시 변환 전의 출력 영상 높이. */
    int height;
    /** True when filtering is restricted to individual tiles. / 필터를 개별 타일에만 적용하면 true. */
    boolean hardTiles;
    /** True when the stream groups coefficients by frequency. / 스트림이 주파수별로 계수를 묶으면 true. */
    boolean frequencyMode;
    /** Default display transformation of a raw stream. / 원시 스트림의 기본 표시 변환. */
    int orientation;
    /** Whether a tile index follows the plane headers. / 평면 헤더 뒤에 타일 인덱스가 있는지 여부. */
    boolean hasIndex;
    /** Overlap filtering mode from 0 to 2. / 0부터 2까지의 중첩 필터 모드. */
    int overlapMode;
    /** True if the stream uses the long-word coefficient form. / 스트림이 긴 워드 계수 형식을 사용하면 true. */
    boolean longWords;
    /** True if a trim flag is present for frequency refinement bits. / 주파수 보정 비트에 절삭 플래그가 있으면 true. */
    boolean trimsFlexbits;
    /** True if red and blue output components keep their encoded order. / 빨강과 파랑 성분이 부호화 순서를 유지하면 true. */
    boolean redBlueNotSwapped;
    /** True if output components include premultiplied alpha. / 출력 성분이 사전 곱셈 알파를 포함하면 true. */
    boolean premultipliedAlpha;
    /** True if an alpha plane is carried in this stream. / 이 스트림이 알파 평면을 포함하면 true. */
    boolean hasAlphaPlane;
    /** Encoded output colour format identifier. / 부호화한 출력 색 형식 번호. */
    int outputColor;
    /** Encoded output bit depth identifier. / 부호화한 출력 비트 깊이 번호. */
    int outputDepth;
    /** Left border excluded from the output image. / 출력 영상에서 제외하는 왼쪽 여백. */
    int leftMargin;
    /** Top border excluded from the output image. / 출력 영상에서 제외하는 위쪽 여백. */
    int topMargin;
    /** Right border excluded from the output image. / 출력 영상에서 제외하는 오른쪽 여백. */
    int rightMargin;
    /** Bottom border excluded from the output image. / 출력 영상에서 제외하는 아래쪽 여백. */
    int bottomMargin;
    /** Horizontal tile boundaries in macroblocks, including the right edge. / 오른쪽 끝을 포함한 매크로블록 단위 가로 타일 경계. */
    int[] tileColumns;
    /** Vertical tile boundaries in macroblocks, including the bottom edge. / 아래쪽 끝을 포함한 매크로블록 단위 세로 타일 경계. */
    int[] tileRows;

    /** Creates a header for the bit reader to fill. / 비트 읽기 객체가 채울 헤더를 만든다. */
    private JpegXrImageHeader() {
    }

    /** Reads and validates the image header before entering any image plane. / 이미지 평면으로 들어가기 전에 이미지 헤더를 읽고 검증한다.
     * @param bits bounded coded stream / 범위가 정해진 부호화 스트림
     * @param limits geometry and allocation limits / 치수와 메모리 할당 한도
     * @return fields and tile boundaries / 해석한 필드와 타일 경계
     * @throws MediaException for a different format, damaged fields or excess dimensions / 다른 형식, 손상된 필드 또는 치수 초과 시 발생 */
    static JpegXrImageHeader read(JpegXrBits bits, DecodeLimits limits) throws MediaException {
        if (bits.read(32) != SIGNATURE_FIRST || bits.read(32) != SIGNATURE_LAST) {
            throw corrupt("invalid image signature");
        }
        if (bits.read(4) != 1) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: unsupported coded image version");
        }
        JpegXrImageHeader header = new JpegXrImageHeader();
        header.hardTiles = bits.flag();
        bits.read(3);
        boolean tiled = bits.flag();
        header.frequencyMode = bits.flag();
        header.orientation = bits.read(3);
        header.hasIndex = bits.flag();
        header.overlapMode = bits.read(2);
        boolean shortHeader = bits.flag();
        header.longWords = bits.flag();
        boolean windowed = bits.flag();
        header.trimsFlexbits = bits.flag();
        bits.read(1);
        header.redBlueNotSwapped = bits.flag();
        header.premultipliedAlpha = bits.flag();
        header.hasAlphaPlane = bits.flag();
        header.outputColor = bits.read(4);
        header.outputDepth = bits.read(4);
        if (header.overlapMode == 3 || header.outputColor > 8 || header.outputDepth == 5
                || header.outputDepth > 10 && header.outputDepth < 15) {
            throw corrupt("reserved image header field");
        }
        int dimensionBits = shortHeader ? 16 : 32;
        long width = (bits.read(dimensionBits) & 0xFFFFFFFFL) + 1;
        long height = (bits.read(dimensionBits) & 0xFFFFFFFFL) + 1;
        limits.checkImageSize(width, height);
        header.width = (int) width;
        header.height = (int) height;
        header.readTileGeometry(bits, limits, shortHeader, tiled, windowed);
        return header;
    }

    /** Reads optional tile sizes and derives the padded image geometry. / 선택 타일 크기를 읽고 여백을 포함한 영상 치수를 정한다.
     * @param bits stream after the output dimensions / 출력 치수 다음에 놓인 스트림
     * @param limits boundary and allocation limits / 경계와 메모리 할당 한도
     * @param shortHeader whether tile extents are compact / 타일 크기가 짧은 형식인지 여부
     * @param tiled whether tile counts are present / 타일 개수가 있는지 여부
     * @param windowed whether margins are explicitly stored / 여백을 명시하는지 여부
     * @throws MediaException for malformed tile sizes or limits / 잘못된 타일 크기나 한도 초과 시 발생 */
    private void readTileGeometry(JpegXrBits bits, DecodeLimits limits, boolean shortHeader, boolean tiled, boolean windowed)
            throws MediaException {
        int columns = tiled ? bits.read(12) + 1 : 1;
        int rows = tiled ? bits.read(12) + 1 : 1;
        if (!hasIndex && (frequencyMode || columns != 1 || rows != 1)) {
            throw corrupt("missing required tile index");
        }
        int extentBits = shortHeader ? 8 : 16;
        tileColumns = boundaries(bits, columns, extentBits);
        tileRows = boundaries(bits, rows, extentBits);
        // 여백이 없으면 출력 치수를 다음 매크로블록 경계까지 늘린다.
        if (windowed) {
            topMargin = bits.read(6);
            leftMargin = bits.read(6);
            bottomMargin = bits.read(6);
            rightMargin = bits.read(6);
        } else {
            bottomMargin = (16 - (height & 15)) & 15;
            rightMargin = (16 - (width & 15)) & 15;
        }
        long codedWidth = (long) width + leftMargin + rightMargin;
        long codedHeight = (long) height + topMargin + bottomMargin;
        limits.checkImageSize(codedWidth, codedHeight);
        if (((codedWidth | codedHeight) & 15) != 0) {
            throw corrupt("coded dimensions are not aligned to macroblocks");
        }
        int finalColumn = (int) (codedWidth >>> 4);
        int finalRow = (int) (codedHeight >>> 4);
        if (finalColumn <= tileColumns[columns - 1] || finalRow <= tileRows[rows - 1]) {
            throw corrupt("tile boundaries exceed the coded image");
        }
        tileColumns[columns] = finalColumn;
        tileRows[rows] = finalRow;
    }

    /** Converts encoded tile extents to ordered boundaries. / 부호화 타일 크기를 순서 있는 경계로 바꾼다.
     * @param bits stream containing the extents / 크기가 들어 있는 스트림
     * @param tiles number of tile columns or rows / 가로 또는 세로 타일 개수
     * @param extentBits bit width of an extent / 크기 필드의 비트 수
     * @return boundaries with space for the final boundary / 끝을 채울 공간을 둔 경계 배열
     * @throws MediaException for empty tiles or truncated input / 빈 타일 또는 잘린 입력이면 발생 */
    private static int[] boundaries(JpegXrBits bits, int tiles, int extentBits) throws MediaException {
        int[] edges = new int[tiles + 1];
        // 규격은 마지막 타일을 제외한 크기만 순서대로 저장한다.
        for (int i = 1; i < tiles; i++) {
            int extent = bits.read(extentBits);
            if (extent == 0) {
                throw corrupt("empty tile");
            }
            edges[i] = edges[i - 1] + extent;
        }
        return edges;
    }

    /** Creates the classified header failure. / 헤더 손상 오류를 만든다.
     * @param detail reason for rejection / 거부 이유
     * @return classified media failure / 분류된 미디어 오류 */
    private static MediaException corrupt(String detail) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: " + detail);
    }
}
