package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ExifOrientation;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoder;

/** Decodes tag-based JPEG XR files containing unfiltered 8-bit grayscale DC-only images.
 * 태그 기반 JPEG XR 파일의 필터 없는 8비트 회색 DC 전용 영상을 복호한다. */
public final class JpegXrDecoder implements ImageDecoder {
    /** Byte representation of the 8bppGray pixel format UUID. / 8bppGray 픽셀 형식 UUID의 바이트 표현. */
    private static final byte[] GRAY8 = { 0x24, (byte) 0xC3, (byte) 0xDD, 0x6F, 0x03, 0x4E, (byte) 0xFE, 0x4B,
            (byte) 0xB1, (byte) 0x85, 0x3D, 0x77, 0x76, (byte) 0x8D, (byte) 0xC9, 8 };
    /** Corresponding TIFF orientations for the eight T.832 transforms. / T.832 변환 여덟 개에 대응하는 TIFF 방향. */
    private static final int[] TIFF_ORIENTATION = { 1, 4, 2, 3, 6, 7, 5, 8 };

    /** Creates the JPEG XR decoder for the common image registry. / 공통 이미지 등록부에 넣을 JPEG XR 복호기를 만든다. */
    public JpegXrDecoder() {
    }

    /** Returns the decoder's format name. / 복호기의 형식 이름을 반환한다.
     * @return JPEG XR format name / JPEG XR 형식 이름 */
    public String getFormatName() {
        return "jpegxr";
    }

    /** Returns the MIME types used for tag-based JPEG XR. / 태그 기반 JPEG XR에서 쓰는 MIME 타입을 반환한다.
     * @return JPEG XR MIME types / JPEG XR MIME 타입 */
    public String[] getMimeTypes() {
        return new String[] { "image/vnd.ms-photo", "image/jxr" };
    }

    /** Checks the JPEG XR tagged-file signature. / JPEG XR 태그 기반 파일 서명을 확인한다.
     * @param head initial encoded bytes / 처음 부호화 바이트
     * @return true when the signature is present / 서명이 있으면 true */
    public boolean accepts(byte[] head) {
        return head != null && head.length >= 3 && head[0] == 'I' && head[1] == 'I' && (head[2] & 255) == 0xBC;
    }

    /** Decodes DC-only grayscale pixels and applies the display orientation. / 회색 DC 전용 화소를 복호하고 표시 방향을 적용한다.
     * @param data complete JPEG XR file / 전체 JPEG XR 파일
     * @param limits encoded size and decoded image limits / 부호화 크기와 복호 영상 한도
     * @return decoded ARGB image / 복호한 ARGB 영상
     * @throws MediaException for invalid, unsupported, oversized or interrupted input / 손상, 미지원, 크기 초과 또는 취소 시 발생 */
    public DecodedImage decode(byte[] data, DecodeLimits limits) throws MediaException {
        JpegXrContainer container = JpegXrContainer.parse(data, limits);
        JpegXrCodestream stream = new JpegXrCodestream(data, container.image, limits);
        JpegXrImageHeader header = stream.image;
        if (!Arrays.equals(container.pixelFormat, GRAY8) || container.alpha != null || stream.alpha != null
                || stream.primary.color != 0 || stream.primary.bands != 1 || header.outputColor != 0 || header.outputDepth != 1
                || header.overlapMode != 0) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: only unfiltered 8-bit grayscale DC images are supported");
        }
        boolean rotates = container.orientation >= 4;
        if (container.width != (rotates ? header.height : header.width) || container.height != (rotates ? header.width : header.height)) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: file and coded image dimensions disagree");
        }
        long count = (long) header.width * header.height;
        if (count > Integer.MAX_VALUE) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XR: pixel buffer would exceed the array limit");
        }
        int[] pixels = new int[(int) count];
        int columns = header.tileColumns.length - 1;
        int rows = header.tileRows.length - 1;
        // 타일마다 DC 부호화 문맥을 따로 시작한다.
        for (int y = 0; y < rows; y++) {
            // 같은 행의 타일은 왼쪽부터 처리한다.
            for (int x = 0; x < columns; x++) {
                decodeTile(stream, x, y, columns, pixels);
            }
        }
        DecodedImage decoded = new DecodedImage(header.width, header.height, pixels);
        return ExifOrientation.apply(decoded, TIFF_ORIENTATION[container.orientation]);
    }

    /** Restores and paints the DC macroblocks in one tile. / 한 타일의 DC 매크로블록을 복원하고 그린다.
     * @param stream parsed stream / 해석한 스트림
     * @param column tile column / 타일 열
     * @param row tile row / 타일 행
     * @param columns total tile columns / 총 타일 열 수
     * @param pixels final image pixels / 최종 영상 화소
     * @throws MediaException for invalid packets or cancellation / 패킷 오류 또는 취소 시 발생 */
    private static void decodeTile(JpegXrCodestream stream, int column, int row, int columns, int[] pixels) throws MediaException {
        JpegXrImageHeader header = stream.image;
        JpegXrBits packet = stream.packet(row * columns + column);
        if (packet == null) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: the DC tile packet is missing");
        }
        JpegXrTileHeader tile = JpegXrTileHeader.read(packet, stream, header.frequencyMode ? JpegXrTileHeader.DC : JpegXrTileHeader.SPATIAL);
        JpegXrDcReader reader = new JpegXrDcReader(stream.primary);
        int tileX = header.tileColumns[column];
        int tileY = header.tileRows[row];
        int tileWidth = header.tileColumns[column + 1] - tileX;
        int tileHeight = header.tileRows[row + 1] - tileY;
        int[] previous = new int[tileWidth];
        int[] left = { 0 };
        int[] top = { 0 };
        int[] diagonal = { 0 };
        int[] dc = { 0 };
        long[] first = new long[16];
        long[] second = new long[16];
        long[] scratch = new long[16];
        int multiplier = JpegXrInverse.quantizer(tile.primary.dc[0], stream.primary.scaled, 1);
        // 이전 매크로블록 행의 복원 값만 유지하며 위쪽에서 아래쪽으로 읽는다.
        for (int y = 0; y < tileHeight; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: decoding interrupted");
            }
            // 같은 행에서 복원한 왼쪽 값과 이전 행의 위쪽 값을 함께 사용한다.
            for (int x = 0; x < tileWidth; x++) {
                top[0] = previous[x];
                reader.readMacroblock(packet, dc, x, tileWidth);
                JpegXrDcPrediction.restore(dc, x == 0 ? null : left, y == 0 ? null : top, diagonal, 0);
                diagonal[0] = top[0];
                previous[x] = dc[0];
                left[0] = dc[0];
                Arrays.fill(first, 0);
                first[0] = (long) dc[0] * multiplier;
                JpegXrInverse.inverse4x4(first, scratch);
                // 첫 단계 표본은 두 번째 단계에서 각 4×4 블록의 DC 계수로 쓰인다.
                for (int block = 0; block < first.length; block++) {
                    Arrays.fill(second, 0);
                    second[0] = first[block];
                    JpegXrInverse.inverse4x4(second, scratch);
                    int px = (tileX + x) * 16 + (block & 3) * 4 - header.leftMargin;
                    int py = (tileY + y) * 16 + (block >>> 2) * 4 - header.topMargin;
                    paintBlock(pixels, header, px, py, second, stream.primary.scaled);
                }
            }
        }
    }

    /** Converts one 4×4 sample block to grayscale ARGB and clips coded padding. / 4×4 표본 블록을 회색 ARGB로 바꾸고 부호화 여백을 잘라낸다.
     * @param pixels final image pixels / 최종 영상 화소
     * @param header image dimensions / 영상 치수
     * @param x block left coordinate / 블록 왼쪽 좌표
     * @param y block top coordinate / 블록 위쪽 좌표
     * @param samples reconstructed sample block / 복원 표본 블록
     * @param scaled whether sample scaling was signalled / 표본 크기 조정을 표시했는지 여부 */
    private static void paintBlock(int[] pixels, JpegXrImageHeader header, int x, int y, long[] samples, boolean scaled) {
        // 잘라낼 여백은 화소 배열에 접근하기 전에 제외한다.
        for (int py = Math.max(y, 0); py < Math.min(y + 4, header.height); py++) {
            // 표시할 열의 표본만 회색 ARGB로 바꾼다.
            for (int px = Math.max(x, 0); px < Math.min(x + 4, header.width); px++) {
                long sample = samples[(py - y) * 4 + px - x];
                long value = (scaled ? (sample + 3) >> 3 : sample) + 128;
                int gray = (int) Math.min(255, Math.max(0, value));
                pixels[py * header.width + px] = 0xFF000000 | (gray * 0x010101);
            }
        }
    }
}
