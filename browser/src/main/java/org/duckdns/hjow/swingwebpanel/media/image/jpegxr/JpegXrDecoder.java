package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ExifOrientation;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoder;

/** Decodes tagged 8-bit grayscale and YUV444 JPEG XR images with optional separate opacity.
 * 태그 기반 8비트 회색과 YUV444 JPEG XR 영상을 별도 알파와 함께 복호한다. */
public final class JpegXrDecoder implements ImageDecoder {
    /** Prefix of the TIFF-ordered UUIDs for common JPEG XR pixel formats. / 일반 JPEG XR 픽셀 형식 UUID의 TIFF 순서 접두부. */
    private static final byte[] PIXEL_FORMAT_PREFIX = { 0x24, (byte) 0xC3, (byte) 0xDD, 0x6F, 0x03, 0x4E, (byte) 0xFE, 0x4B,
            (byte) 0xB1, (byte) 0x85, 0x3D, 0x77, 0x76, (byte) 0x8D, (byte) 0xC9 };
    /** 8bppGray pixel format selector. / 8bppGray 픽셀 형식 번호. */
    private static final int GRAY8 = 0x08;
    /** 32bppBGRA pixel format selector. / 32bppBGRA 픽셀 형식 번호. */
    private static final int BGRA = 0x0F;
    /** 32bppPBGRA pixel format selector. / 32bppPBGRA 픽셀 형식 번호. */
    private static final int PBGRA = 0x10;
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

    /** Decodes the image and optional opacity, then applies the display orientation. / 영상과 선택 알파를 복호한 뒤 표시 방향을 적용한다.
     * @param data complete JPEG XR file / 전체 JPEG XR 파일
     * @param limits encoded size and decoded image limits / 부호화 크기와 복호 영상 한도
     * @return decoded ARGB image / 복호한 ARGB 영상
     * @throws MediaException for invalid, unsupported, oversized or interrupted input / 손상, 미지원, 크기 초과 또는 취소 시 발생 */
    public DecodedImage decode(byte[] data, DecodeLimits limits) throws MediaException {
        JpegXrContainer container = JpegXrContainer.parse(data, limits);
        JpegXrCodestream stream = new JpegXrCodestream(data, container.image, limits);
        JpegXrImageHeader header = stream.image;
        int format = pixelFormat(container.pixelFormat);
        boolean opaqueGray = format == GRAY8 && stream.primary.color == 0 && header.outputColor == 0;
        boolean alphaFormat = format == BGRA || format == PBGRA;
        boolean rgb = (format >= 0x0C && format <= 0x10) && header.outputColor == 7
                && (stream.primary.color == 0 || stream.primary.color == 3);
        // 현재 구현은 회색 또는 YUV444 색 평면과 별도 저장한 알파를 처리한다.
        if ((!opaqueGray && !rgb) || header.outputDepth != 1 || stream.alpha != null) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: unsupported image plane or pixel format");
        }
        if (alphaFormat != (container.alpha != null)) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: pixel format and separate alpha stream disagree");
        }
        boolean rotates = container.orientation >= 4;
        if (container.width != (rotates ? header.height : header.width) || container.height != (rotates ? header.width : header.height)) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: file and coded image dimensions disagree");
        }
        JpegXrCodestream alpha = container.alpha == null ? null : new JpegXrCodestream(data, container.alpha, limits);
        // 별도 알파도 독립적인 부호화 평면으로 처리하되 표시 치수는 색 평면과 같아야 한다.
        if (alpha != null) {
            if (alpha.alpha != null || alpha.primary.color != 0 || alpha.image.outputColor != 0 || alpha.image.outputDepth != 1) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: unsupported separate alpha plane");
            }
            if (alpha.image.width != header.width || alpha.image.height != header.height) {
                throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: alpha and color dimensions disagree");
            }
        }
        int[][] planes = reconstruct(stream);
        int[] alphaSamples = alpha == null ? null : reconstruct(alpha)[0];
        int[] pixels = formatPixels(planes, stream, alphaSamples, alpha, format == PBGRA);
        DecodedImage decoded = new DecodedImage(header.width, header.height, pixels);
        return ExifOrientation.apply(decoded, TIFF_ORIENTATION[container.orientation]);
    }

    /** Returns the selector of a pixel format from the supported UUID family. / 지원 UUID 계열에서 픽셀 형식 번호를 얻는다.
     * @param uuid file-format pixel format UUID bytes / 파일에 저장된 픽셀 형식 UUID 바이트
     * @return last byte if the prefix matches, or -1 / 접두부가 같으면 마지막 바이트, 다르면 -1 */
    private static int pixelFormat(byte[] uuid) {
        // 공통 UUID 접두부가 같은 경우에만 마지막 바이트가 형식을 나타낸다.
        for (int i = 0; i < PIXEL_FORMAT_PREFIX.length; i++) {
            if (uuid[i] != PIXEL_FORMAT_PREFIX[i]) {
                return -1;
            }
        }
        return uuid[PIXEL_FORMAT_PREFIX.length] & 255;
    }

    /** Reconstructs full-resolution signed planes including the coded padding. / 부호화 여백을 포함한 부호 있는 전체 해상도 평면을 복원한다.
     * @param stream primary image or separate alpha codestream / 기본 영상 또는 별도 알파의 부호화 스트림
     * @return padded sample planes in component order / 성분 순서의 여백 포함 표본 평면들
     * @throws MediaException if decoding fails or is interrupted / 복호가 실패하거나 취소되면 발생 */
    private static int[][] reconstruct(JpegXrCodestream stream) throws MediaException {
        JpegXrImageHeader header = stream.image;
        int codedWidth = header.width + header.leftMargin + header.rightMargin;
        int codedHeight = header.height + header.topMargin + header.bottomMargin;
        long count = (long) codedWidth * codedHeight;
        if (count > Integer.MAX_VALUE) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XR: pixel buffer would exceed the array limit");
        }
        int blockStride = codedWidth / 4;
        int[][] blockDc = new int[stream.primary.components][blockStride * (codedHeight / 4)];
        int[][] samples = new int[stream.primary.components][(int) count];
        int columns = header.tileColumns.length - 1;
        int rows = header.tileRows.length - 1;
        // 타일마다 각 밴드의 부호화 문맥을 따로 시작한다.
        for (int y = 0; y < rows; y++) {
            // 같은 행의 타일은 왼쪽부터 처리한다.
            for (int x = 0; x < columns; x++) {
                decodeTile(stream, x, y, blockDc, samples, codedWidth);
            }
        }
        // 각 성분을 독립적으로 두 단계 역변환과 겹침 필터에 전달한다.
        for (int i = 0; i < samples.length; i++) {
            // 모드 2에서는 첫 단계의 DC 블록 격자에도 타일 경계 필터를 적용한다.
            if (header.overlapMode == 2) {
                JpegXrOverlap.apply(blockDc[i], header, 4);
            }
            reconstructPixels(blockDc[i], blockStride, samples[i], codedWidth);
            // 두 번째 역변환의 겹침 필터는 모드 1과 모드 2에 공통으로 적용한다.
            if (header.overlapMode != 0) {
                JpegXrOverlap.apply(samples[i], header, 16);
            }
        }
        return samples;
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
    private static void decodeTile(JpegXrCodestream stream, int column, int row, int[][] blockDc, int[][] samples, int stride)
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
        int components = stream.primary.components;
        JpegXrLowpassReader lowpass = packets.lowpass == null ? null : new JpegXrLowpassReader(tileWidth, components);
        JpegXrHighpassReader highpass = packets.highpass == null ? null : new JpegXrHighpassReader(tileWidth, components);
        int[][] lp = lowpass == null ? null : new int[components][16];
        int[][] hp = highpass == null ? null : new int[components][256];
        int[][] previous = new int[tileWidth][components];
        int[] diagonal = new int[components];
        int[] dc = new int[components];
        long[] first = new long[16];
        long[] scratch = new long[16];
        boolean scaled = stream.primary.scaled;
        int[] dcMultipliers = new int[components];
        // 밝기 성분과 색차 성분의 스케일에는 서로 다른 이동량을 사용한다.
        for (int i = 0; i < components; i++) {
            dcMultipliers[i] = JpegXrInverse.quantizer(packets.dcIndices[i], scaled, i == 0 ? 1 : 0);
        }
        // 이전 매크로블록 행의 복원 값만 유지하며 위쪽에서 아래쪽으로 읽는다.
        for (int y = 0; y < tileHeight; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: decoding interrupted");
            }
            // 같은 행에서 복원한 왼쪽 값과 이전 행의 위쪽 값을 함께 사용한다.
            for (int x = 0; x < tileWidth; x++) {
                int lpIndex = lowpass == null ? 0 : packets.lpQuantizers.readIndex(packets.lowpass);
                int hpIndex = highpass == null ? 0 : packets.hpQuantizers.readIndex(packets.highpass);
                int[] top = previous[x];
                int[] left = x == 0 ? null : previous[x - 1];
                reader.readMacroblock(packets.dc, dc, x, tileWidth);
                int direction = JpegXrDcPrediction.restore(dc, left, y == 0 ? null : top, diagonal, stream.primary.color);
                System.arraycopy(top, 0, diagonal, 0, components);
                System.arraycopy(dc, 0, top, 0, components);
                int[] lpQuantizers = packets.dcIndices;
                // DC 예측 방향과 양자화 집합을 확인한 뒤 저역 계수를 복원한다.
                if (lowpass != null) {
                    lowpass.readMacroblock(packets.lowpass, lp, x, direction, lpIndex);
                    if (packets.lpQuantizers.sets != null) {
                        lpQuantizers = packets.lpQuantizers.sets[lpIndex];
                    }
                }
                // 복원한 저역 계수에 따라 고역 탐색 방향과 예측 위치를 결정한다.
                if (highpass != null) {
                    int hpDirection = JpegXrHighpassReader.direction(lp);
                    highpass.read(packets.highpass, packets.flex, packets.trim, x, y, hpDirection, hp);
                    int[] hpQuantizers = packets.hpQuantizers.sets == null ? lpQuantizers : packets.hpQuantizers.sets[hpIndex];
                    int start = ((tileY + y) * stride + tileX + x) * 16;
                    // 모든 전체 해상도 성분의 고역 예측은 같은 방향과 각 성분의 양자화 배율을 사용한다.
                    for (int i = 0; i < components; i++) {
                        JpegXrHighpassReader.predict(hp[i], hpDirection);
                        int hpMultiplier = JpegXrInverse.quantizer(hpQuantizers[i], scaled, 1);
                        storeHighpass(hp[i], samples[i], start, stride, hpMultiplier);
                    }
                }
                int offset = ((tileY + y) * blockStride + tileX + x) * 4;
                // 각 성분의 DC와 저역에서 중간 표본을 복원한다.
                for (int i = 0; i < components; i++) {
                    Arrays.fill(first, 0);
                    first[0] = (long) dc[i] * dcMultipliers[i];
                    if (lp != null) {
                        int lpMultiplier = JpegXrInverse.quantizer(lpQuantizers[i], scaled, i == 0 ? 1 : 0);
                        // DC가 차지한 처음 위치를 제외하고 저역 역양자화 값을 채운다.
                        for (int k = 1; k < lp[i].length; k++) {
                            first[k] = (long) lp[i][k] * lpMultiplier;
                        }
                    }
                    JpegXrInverse.inverse4x4(first, scratch);
                    // 색차를 2배로 복원하는 것은 부호화에서 절반의 양자화 배율을 쓴 경로에 해당한다.
                    int rescale = i > 0 && scaled ? 2 : 1;
                    // 첫 단계 표본은 각 4×4 화소 블록의 두 번째 단계 DC 계수다.
                    for (int block = 0; block < first.length; block++) {
                        blockDc[i][offset + (block >>> 2) * blockStride + (block & 3)] = JpegXrOverlap.sample(first[block] * rescale);
                    }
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

    /** Converts the reconstructed planes to straight ARGB and crops coded padding. / 복원 평면을 알파를 미리 곱하지 않은 ARGB로 바꾸고 부호화 여백을 잘라낸다.
     * @param samples reconstructed signed planes / 부호 있는 복원 평면들
     * @param stream coded color image / 부호화 색 영상
     * @param opacity reconstructed alpha samples, or null / 복원한 알파 표본. 없으면 null.
     * @param alpha separate alpha stream, or null / 별도 알파 스트림. 없으면 null.
     * @param premultiplied whether the color channels already contain the alpha multiplication / 색 채널에 알파가 미리 곱해졌는지 여부
     * @return visible ARGB pixels / 표시 영역의 ARGB 화소
     * @throws MediaException if interrupted / 취소되면 발생 */
    private static int[] formatPixels(int[][] samples, JpegXrCodestream stream, int[] opacity, JpegXrCodestream alpha, boolean premultiplied)
            throws MediaException {
        JpegXrImageHeader header = stream.image;
        int stride = header.width + header.leftMargin + header.rightMargin;
        boolean scaled = stream.primary.scaled;
        int alphaStride = alpha == null ? 0 : header.width + alpha.image.leftMargin + alpha.image.rightMargin;
        boolean scaledAlpha = alpha != null && alpha.primary.scaled;
        int count = header.width * header.height;
        int[] pixels = count == samples[0].length ? samples[0] : new int[count];
        // 표시 영역의 시작은 상단·좌측 여백을 건너뛴 위치다.
        for (int y = 0; y < header.height; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: output formatting interrupted");
            }
            int offset = (header.topMargin + y) * stride + header.leftMargin;
            int alphaOffset = alpha == null ? 0 : (alpha.image.topMargin + y) * alphaStride + alpha.image.leftMargin;
            // 색 변환 후 8비트 바이어스와 배율을 적용한다.
            for (int x = 0; x < header.width; x++) {
                int location = offset + x;
                long green = samples[0][location];
                long red = green;
                long blue = green;
                // T.832 9.10.4.3절의 정수 역색변환은 YUV444에만 적용한다.
                if (samples.length == 3) {
                    long t = -(long) samples[1][location];
                    long v = samples[2][location];
                    green -= t >> 1;
                    red = t + green - ((v + 1) >> 1);
                    blue = v + red;
                }
                int a = opacity == null ? 255 : toByte(opacity[alphaOffset + x], scaledAlpha);
                int r = toByte(red, scaled);
                int g = toByte(green, scaled);
                int b = toByte(blue, scaled);
                // 브라우저의 공통 픽셀 형식은 알파가 곱해지지 않은 성분을 사용한다.
                if (premultiplied) {
                    r = straight(r, a);
                    g = straight(g, a);
                    b = straight(b, a);
                }
                pixels[y * header.width + x] = a << 24 | r << 16 | g << 8 | b;
            }
        }
        return pixels;
    }

    /** Applies JPEG XR sample scaling and bias and clips to an unsigned byte. / JPEG XR 표본 배율과 바이어스를 적용하고 부호 없는 바이트 범위로 자른다.
     * @param sample signed reconstructed sample / 복원한 부호 있는 표본
     * @param scaled whether three-bit scaling was signalled / 3비트 배율 표시 여부
     * @return clipped eight-bit output / 범위를 제한한 8비트 출력 */
    private static int toByte(long sample, boolean scaled) {
        long value = (scaled ? (sample + 3) >> 3 : sample) + 128;
        return (int) Math.min(255, Math.max(0, value));
    }

    /** Converts a premultiplied component to straight opacity. / 알파를 미리 곱한 성분을 원래 색 값으로 바꾼다.
     * @param component premultiplied eight-bit value / 알파를 미리 곱한 8비트 값
     * @param alpha eight-bit opacity / 8비트 불투명도
     * @return equivalent straight component / 알파가 곱해지지 않은 성분 */
    private static int straight(int component, int alpha) {
        return alpha == 0 ? 0 : Math.min(255, (component * 255 + alpha / 2) / alpha);
    }
}
