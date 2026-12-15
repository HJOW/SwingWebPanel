package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ExifOrientation;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoder;

/** Decodes tag-based JPEG XR files containing 8-bit grayscale images.
 * 태그 기반 JPEG XR 파일의 8비트 회색 영상을 복호한다. */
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

    /** Decodes grayscale pixels and applies the display orientation. / 회색 화소를 복호하고 표시 방향을 적용한다.
     * @param data complete JPEG XR file / 전체 JPEG XR 파일
     * @param limits encoded size and decoded image limits / 부호화 크기와 복호 영상 한도
     * @return decoded ARGB image / 복호한 ARGB 영상
     * @throws MediaException for invalid, unsupported, oversized or interrupted input / 손상, 미지원, 크기 초과 또는 취소 시 발생 */
    public DecodedImage decode(byte[] data, DecodeLimits limits) throws MediaException {
        JpegXrContainer container = JpegXrContainer.parse(data, limits);
        JpegXrCodestream stream = new JpegXrCodestream(data, container.image, limits);
        JpegXrImageHeader header = stream.image;
        if (!Arrays.equals(container.pixelFormat, GRAY8) || container.alpha != null || stream.alpha != null
                || stream.primary.color != 0 || header.outputColor != 0 || header.outputDepth != 1) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: only 8-bit grayscale images are supported");
        }
        boolean rotates = container.orientation >= 4;
        if (container.width != (rotates ? header.height : header.width) || container.height != (rotates ? header.width : header.height)) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: file and coded image dimensions disagree");
        }
        int codedWidth = header.tileColumns[header.tileColumns.length - 1] * 16;
        int codedHeight = header.tileRows[header.tileRows.length - 1] * 16;
        long count = (long) codedWidth * codedHeight;
        if (count > Integer.MAX_VALUE) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XR: pixel buffer would exceed the array limit");
        }
        int blockStride = codedWidth / 4;
        int[] blockDc = new int[blockStride * (codedHeight / 4)];
        int[] samples = new int[(int) count];
        int columns = header.tileColumns.length - 1;
        int rows = header.tileRows.length - 1;
        // 타일마다 각 밴드의 부호화 문맥을 따로 시작한다.
        for (int y = 0; y < rows; y++) {
            // 같은 행의 타일은 왼쪽부터 처리한다.
            for (int x = 0; x < columns; x++) {
                decodeTile(stream, x, y, blockDc, samples, codedWidth);
            }
        }
        // 모드 2에서는 첫 단계의 DC 블록 격자에도 타일 경계 필터를 적용한다.
        if (header.overlapMode == 2) {
            JpegXrOverlap.apply(blockDc, header, 4);
        }
        reconstructPixels(blockDc, blockStride, samples, codedWidth);
        // 두 번째 역변환의 겹침 필터는 모드 1과 모드 2에 공통으로 적용한다.
        if (header.overlapMode != 0) {
            JpegXrOverlap.apply(samples, header, 16);
        }
        int[] pixels = formatPixels(samples, header, codedWidth, stream.primary.scaled);
        DecodedImage decoded = new DecodedImage(header.width, header.height, pixels);
        return ExifOrientation.apply(decoded, TIFF_ORIENTATION[container.orientation]);
    }

    /** Restores the first inverse transform's blocks and high-pass coefficients in one tile.
     * 한 타일에서 첫 역변환의 블록과 고역 계수를 복원한다.
     * @param stream parsed stream / 해석한 스트림
     * @param column tile column / 타일 열
     * @param row tile row / 타일 행
     * @param blockDc intermediate DC plane with one entry per 4×4 pixel block / 화소 4×4 블록마다 항목 하나를 가진 중간 DC 평면
     * @param samples padded plane holding the dequantized high-pass coefficients / 역양자화한 고역 계수를 보관하는 여백을 포함한 평면
     * @param stride width of the padded plane / 여백을 포함한 평면 폭
     * @throws MediaException for invalid packets or cancellation / 패킷 오류 또는 취소 시 발생 */
    private static void decodeTile(JpegXrCodestream stream, int column, int row, int[] blockDc, int[] samples, int stride)
            throws MediaException {
        JpegXrImageHeader header = stream.image;
        int tileIndex = row * (header.tileColumns.length - 1) + column;
        JpegXrTilePackets packets = new JpegXrTilePackets(stream, tileIndex);
        JpegXrDcReader reader = new JpegXrDcReader(stream.primary);
        int tileX = header.tileColumns[column];
        int tileY = header.tileRows[row];
        int tileWidth = header.tileColumns[column + 1] - tileX;
        int tileHeight = header.tileRows[row + 1] - tileY;
        int blockStride = stride / 4;
        JpegXrLowpassReader lowpass = packets.lowpass == null ? null : new JpegXrLowpassReader(tileWidth);
        JpegXrHighpassReader highpass = packets.highpass == null ? null : new JpegXrHighpassReader(tileWidth);
        int[] lp = lowpass == null ? null : new int[16];
        int[] hp = highpass == null ? null : new int[256];
        int[] previous = new int[tileWidth];
        int[] left = { 0 };
        int[] top = { 0 };
        int[] diagonal = { 0 };
        int[] dc = { 0 };
        long[] first = new long[16];
        long[] scratch = new long[16];
        int dcIndex = packets.dcIndices[0];
        int multiplier = JpegXrInverse.quantizer(dcIndex, stream.primary.scaled, 1);
        // 이전 매크로블록 행의 복원 값만 유지하며 위쪽에서 아래쪽으로 읽는다.
        for (int y = 0; y < tileHeight; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: decoding interrupted");
            }
            // 같은 행에서 복원한 왼쪽 값과 이전 행의 위쪽 값을 함께 사용한다.
            for (int x = 0; x < tileWidth; x++) {
                int lpIndex = lowpass == null ? 0 : packets.lpQuantizers.readIndex(packets.lowpass);
                int hpIndex = highpass == null ? 0 : packets.hpQuantizers.readIndex(packets.highpass);
                top[0] = previous[x];
                reader.readMacroblock(packets.dc, dc, x, tileWidth);
                int direction = JpegXrDcPrediction.restore(dc, x == 0 ? null : left, y == 0 ? null : top, diagonal, 0);
                diagonal[0] = top[0];
                previous[x] = dc[0];
                left[0] = dc[0];
                Arrays.fill(first, 0);
                first[0] = (long) dc[0] * multiplier;
                int lpQuantizer = dcIndex;
                // DC 예측 방향과 양자화 집합을 확인한 뒤 저역 계수를 복원한다.
                if (lowpass != null) {
                    lowpass.readMacroblock(packets.lowpass, lp, x, direction, lpIndex);
                    lpQuantizer = packets.lpQuantizers.sets == null ? dcIndex : packets.lpQuantizers.sets[lpIndex][0];
                    int lpMultiplier = JpegXrInverse.quantizer(lpQuantizer, stream.primary.scaled, 1);
                    // DC를 제외한 위치만 저역 역양자화 값으로 채운다.
                    for (int i = 1; i < lp.length; i++) {
                        first[i] = (long) lp[i] * lpMultiplier;
                    }
                }
                // 복원한 저역 계수에 따라 고역 탐색 방향과 예측 위치를 결정한다.
                if (highpass != null) {
                    int hpDirection = JpegXrHighpassReader.direction(lp);
                    highpass.read(packets.highpass, packets.flex, packets.trim, x, y, hpDirection, hp);
                    JpegXrHighpassReader.predict(hp, hpDirection);
                    int q = packets.hpQuantizers.sets == null ? lpQuantizer : packets.hpQuantizers.sets[hpIndex][0];
                    int hpMultiplier = JpegXrInverse.quantizer(q, stream.primary.scaled, 1);
                    int start = ((tileY + y) * stride + tileX + x) * 16;
                    storeHighpass(hp, samples, start, stride, hpMultiplier);
                }
                JpegXrInverse.inverse4x4(first, scratch);
                int offset = ((tileY + y) * blockStride + tileX + x) * 4;
                // 첫 단계 표본은 각 4×4 화소 블록의 두 번째 단계 DC 계수다.
                for (int block = 0; block < first.length; block++) {
                    blockDc[offset + (block >>> 2) * blockStride + (block & 3)] = JpegXrOverlap.sample(first[block]);
                }
            }
        }
    }

    /** Stores dequantized high-pass coefficients at their second-transform positions.
     * 고역 계수를 역양자화해 두 번째 역변환에 쓰이는 위치에 저장한다.
     * @param values raster-ordered high-pass blocks / 행 우선 순서의 고역 블록
     * @param samples padded plane used for coefficients and later for pixels / 계수를 저장한 뒤 화소를 담는 여백 포함 평면
     * @param start first coded sample position of the macroblock / 매크로블록의 처음 부호화 표본 위치
     * @param stride width of the padded plane / 여백을 포함한 평면 폭
     * @param multiplier selected high-pass quantizer multiplier / 선택한 고역 양자화 배율
     * @throws MediaException if a dequantized coefficient overflows / 역양자화 계수의 범위를 넘으면 발생 */
    private static void storeHighpass(int[] values, int[] samples, int start, int stride, int multiplier) throws MediaException {
        // 고역 블록의 위치를 두 번째 역변환이 적용될 화소 좌표로 옮긴다.
        for (int block = 0; block < 16; block++) {
            int offset = start + (((block >>> 2) * stride + (block & 3)) * 4);
            // 블록의 첫 자리에 들어가는 DC는 중간 평면에서 별도로 읽는다.
            for (int i = 1; i < 16; i++) {
                samples[offset + (i >>> 2) * stride + (i & 3)] =
                        JpegXrCoefficientModel.checked((long) values[block * 16 + i] * multiplier);
            }
        }
    }

    /** Combines both coefficient planes in the second inverse transform. / 두 계수 평면을 두 번째 역변환으로 결합한다.
     * @param blockDc one DC coefficient per block / 블록마다 DC 계수 하나
     * @param blockStride width in blocks / 블록 단위 너비
     * @param samples high-pass plane overwritten with reconstructed samples / 복원 표본으로 바꿔 쓸 고역 평면
     * @param stride width in pixels / 화소 단위 너비
     * @throws MediaException if interrupted or if reconstructed samples overflow / 취소되었거나 복원 표본 범위를 넘으면 발생 */
    private static void reconstructPixels(int[] blockDc, int blockStride, int[] samples, int stride) throws MediaException {
        long[] coefficients = new long[16];
        long[] scratch = new long[16];
        int rows = blockDc.length / blockStride;
        // 먼저 복원한 DC 블록을 한 행씩 펼친다.
        for (int y = 0; y < rows; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: decoding interrupted");
            }
            // 각 블록의 역변환 뒤 여백을 포함해 결과의 네 행을 복사한다.
            for (int x = 0; x < blockStride; x++) {
                int offset = (y * stride + x) * 4;
                coefficients[0] = blockDc[y * blockStride + x];
                // 계수 위치에서 고역을 모은 뒤 역변환한 표본으로 같은 자리를 바꾼다.
                for (int i = 1; i < coefficients.length; i++) {
                    coefficients[i] = samples[offset + (i >>> 2) * stride + (i & 3)];
                }
                JpegXrInverse.inverse4x4(coefficients, scratch);
                // 겹침 처리에 쓸 부호 있는 값을 보관한다.
                for (int i = 0; i < coefficients.length; i++) {
                    samples[offset + (i >>> 2) * stride + (i & 3)] = JpegXrOverlap.sample(coefficients[i]);
                }
            }
        }
    }

    /** Converts the reconstructed plane to grayscale ARGB and clips coded padding. / 복원 평면을 회색 ARGB로 바꾸고 부호화 여백을 잘라낸다.
     * @param samples reconstructed signed plane / 부호 있는 복원 평면
     * @param header image dimensions / 영상 치수
     * @param stride sample plane width / 표본 평면 폭
     * @param scaled whether sample scaling was signalled / 표본 크기 조정을 표시했는지 여부
     * @return visible ARGB pixels / 표시 영역의 ARGB 화소
     * @throws MediaException if interrupted / 취소되면 발생 */
    private static int[] formatPixels(int[] samples, JpegXrImageHeader header, int stride, boolean scaled) throws MediaException {
        int count = header.width * header.height;
        int[] pixels = count == samples.length ? samples : new int[count];
        // 표시 영역의 시작은 상단·좌측 여백을 건너뛴 위치다.
        for (int y = 0; y < header.height; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: output formatting interrupted");
            }
            int offset = (header.topMargin + y) * stride + header.leftMargin;
            // 8비트 바이어스와 스케일을 적용하고 출력 범위 안으로 제한한다.
            for (int x = 0; x < header.width; x++) {
                long sample = samples[offset + x];
                long value = (scaled ? (sample + 3) >> 3 : sample) + 128;
                int gray = (int) Math.min(255, Math.max(0, value));
                pixels[y * header.width + x] = 0xFF000000 | (gray * 0x010101);
            }
        }
        return pixels;
    }
}
