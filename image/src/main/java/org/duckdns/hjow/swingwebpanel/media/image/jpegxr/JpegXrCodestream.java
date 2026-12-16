package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Opens the image and plane headers and locates coded tile packets (T.832 §§8.2, 8.5 and 8.6).
 * T.832 8.2·8.5·8.6절에 따라 이미지·평면 헤더를 열고 부호화 타일 패킷의 위치를 찾는다. */
final class JpegXrCodestream {
    /** Original file bytes. / 원본 파일 바이트. */
    private final byte[] bytes;
    /** Index entries in tile and frequency order, or -1 for an escape. / 타일과 주파수 순서의 인덱스. 이스케이프이면 -1. */
    private final int[] offsets;
    /** Sorted packet starts for finding the next physical packet boundary. / 다음 물리 패킷 경계를 찾기 위해 정렬한 시작 위치. */
    private final int[] sortedOffsets;

    /** Header of the entire coded image. / 전체 부호화 영상의 헤더. */
    final JpegXrImageHeader image;
    /** Header of the main colour plane. / 기본 색 평면의 헤더. */
    final JpegXrPlaneHeader primary;
    /** Header of the interleaved alpha plane, or null. / 교차 저장한 알파 평면 헤더. 없으면 null. */
    final JpegXrPlaneHeader alpha;
    /** First advertised profile, or -1 when absent. / 처음 표시한 프로파일. 없으면 -1. */
    final int profile;
    /** Level paired with the first advertised profile, or -1 when absent. / 처음 표시한 프로파일의 레벨. 없으면 -1. */
    final int level;

    /** Reads a coded image up to its first packet and validates all present offsets. / 첫 패킷까지 부호화 영상을 읽고 존재하는 오프셋을 모두 검증한다.
     * @param data file bytes / 파일 바이트
     * @param stream range of one coded image / 부호화 영상 하나의 범위
     * @param limits stream geometry and size limits / 스트림 치수와 크기 한도
     * @throws MediaException on an invalid or unsupported coded stream / 손상 또는 미지원 스트림이면 발생 */
    JpegXrCodestream(byte[] data, JpegXrContainer.Stream stream, DecodeLimits limits) throws MediaException {
        if (stream.length > limits.getMaxBytes()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XR: coded image exceeds the byte limit");
        }
        bytes = data;
        JpegXrBits bits = new JpegXrBits(data, stream);
        image = JpegXrImageHeader.read(bits, limits);
        primary = JpegXrPlaneHeader.read(bits, image.outputDepth, false);
        validateTileWidth(image, primary.color);
        alpha = image.hasAlphaPlane ? JpegXrPlaneHeader.read(bits, image.outputDepth, true) : null;
        if (alpha != null && alpha.bands > primary.bands) {
            throw corrupt("alpha contains more bands than the primary plane");
        }
        offsets = readIndex(bits, image, primary.bands);
        long extensionBytes = Math.max(0, variableLength(bits));
        int profileLevel = readProfiles(bits, extensionBytes);
        profile = profileLevel < 0 ? -1 : profileLevel >>> 8;
        level = profileLevel < 0 ? -1 : profileLevel & 255;
        int packetsStart = (int) (bits.bitPosition() >>> 3);
        int packetsEnd = stream.offset + stream.length;
        sortedOffsets = locatePackets(packetsStart, packetsEnd);
    }

    /** Enforces the T.832 §8.3.25 hard-tile width for subsampled chroma. / T.832 8.3.25절의 서브샘플링 색차 하드 타일 폭을 검증한다. */
    private static void validateTileWidth(JpegXrImageHeader image, int color) throws MediaException {
        if (image.hardTiles && image.overlapMode == 2 && (color == 1 || color == 2)) {
            for (int i = 1; i < image.tileColumns.length; i++) { // 부호화한 폭과 영상 치수에서 계산하는 마지막 폭을 함께 검증한다.
                if (image.tileColumns[i] - image.tileColumns[i - 1] < 2) {
                    throw corrupt("subsampled hard tile width is below two macroblocks in overlap mode 2");
                }
            }
        }
    }

    /** Finds a packet in raster tile and band order. / 래스터 타일 및 밴드 순서에서 패킷 범위를 찾는다.
     * @param index packet index / 패킷 번호
     * @return bounded packet bits or null for an escaped entry / 패킷 범위의 비트. 이스케이프 항목이면 null.
     * @throws MediaException if the packet range is invalid / 패킷 범위가 잘못되면 발생 */
    JpegXrBits packet(int index) throws MediaException {
        int start = offsets[index];
        if (start < 0) {
            return null;
        }
        int next = Arrays.binarySearch(sortedOffsets, start) + 1;
        return new JpegXrBits(bytes, new JpegXrContainer.Stream(start, sortedOffsets[next] - start));
    }

    /** Reads the spatial or frequency index before coded tiles. / 부호화 타일 앞의 공간 또는 주파수 인덱스를 읽는다.
     * @param bits current bitstream / 현재 비트 스트림
     * @param header coded geometry and frequency mode / 부호화 치수와 주파수 모드
     * @param bands number of primary plane bands / 기본 평면의 밴드 개수
     * @return relative packet offsets / 상대 패킷 위치
     * @throws MediaException on corrupt index data / 인덱스 자료가 손상되면 발생 */
    private static int[] readIndex(JpegXrBits bits, JpegXrImageHeader header, int bands) throws MediaException {
        if (!header.hasIndex) {
            return new int[] { 0 };
        }
        int entries = (header.tileColumns.length - 1) * (header.tileRows.length - 1) * (header.frequencyMode ? bands : 1);
        if (bits.read(16) != 1 || entries > bits.remainingBytes()) {
            throw corrupt("missing or truncated tile index");
        }
        int[] values = new int[entries];
        // 인덱스 항목에서 스트림에 넣을 수 없는 크기를 일찍 거부한다.
        for (int i = 0; i < values.length; i++) {
            long offset = variableLength(bits);
            if (offset > Integer.MAX_VALUE) {
                throw corrupt("tile packet offset is too large");
            }
            values[i] = (int) offset;
        }
        return values;
    }

    /** Reads the advertised profile records and skips any reserved extension. / 표시 프로파일 레코드를 읽고 예약된 확장을 건너뛴다.
     * @param bits current bitstream / 현재 비트 스트림
     * @param bytes advertised extension byte count / 표시한 확장 바이트 수
     * @return first packed profile and level, or -1 / 첫 프로파일과 레벨의 합성 값. 없으면 -1.
     * @throws MediaException when records do not fit the extension / 레코드가 확장 범위를 벗어나면 발생 */
    private static int readProfiles(JpegXrBits bits, long bytes) throws MediaException {
        if (bytes == 0) {
            return -1;
        }
        if (bytes < 4 || bytes > bits.remainingBytes()) {
            throw corrupt("invalid profile extension length");
        }
        int first = -1;
        // 종료 플래그를 확인할 때까지 4바이트 레코드만 읽는다.
        while (bytes >= 4) {
            int identification = bits.read(16);
            if (first < 0) {
                first = identification;
            }
            int reservedAndLast = bits.read(16);
            bytes -= 4;
            if ((reservedAndLast & 1) != 0) {
                bits.skipBytes(bytes);
                return first;
            }
        }
        throw corrupt("profile extension has no final record");
    }

    /** Reads a VLW_ESC integer and distinguishes the escape codes for index callers.
     * 인덱스 호출자가 이스케이프를 구별할 수 있게 VLW_ESC 정수를 읽는다.
     * @param bits current bitstream / 현재 비트 스트림
     * @return unsigned nonnegative value or -1 for an escape / 부호 없는 음이 아닌 값. 이스케이프이면 -1.
     * @throws MediaException for a truncated field or value above the supported range / 필드가 잘렸거나 값이 지원 범위를 넘으면 발생 */
    private static long variableLength(JpegXrBits bits) throws MediaException {
        int first = bits.read(8);
        if (first < 0xFB) {
            return first * 256 + bits.read(8);
        }
        if (first == 0xFB) {
            return bits.read(32) & 0xFFFFFFFFL;
        }
        if (first == 0xFC) {
            long most = bits.read(32);
            long least = bits.read(32) & 0xFFFFFFFFL;
            if (most < 0) {
                throw corrupt("variable-length integer exceeds the supported range");
            }
            return (most << 32) | least;
        }
        return -1;
    }

    /** Resolves relative offsets and sorts the physical packet starts plus the stream end.
     * 상대 오프셋을 해석하고 스트림 끝을 포함한 물리 패킷 시작 위치를 정렬한다.
     * @param start offset of the coded tiles / 부호화 타일의 시작 위치
     * @param end coded image end, exclusive / 부호화 영상 끝 다음 위치
     * @return sorted unique positions / 정렬한 중복 없는 위치
     * @throws MediaException when an offset begins outside the coded tile data / 오프셋이 부호화 타일 자료를 벗어나면 발생 */
    private int[] locatePackets(int start, int end) throws MediaException {
        int[] sorted = new int[offsets.length + 1];
        int count = 0;
        // 이스케이프가 아닌 인덱스는 최소한 패킷 시작 헤더 4바이트를 담을 수 있어야 한다.
        for (int i = 0; i < offsets.length; i++) {
            if (offsets[i] >= 0) {
                if (offsets[i] > end - start - 4) {
                    throw corrupt("tile packet is outside the coded tile data");
                }
                offsets[i] += start;
                sorted[count++] = offsets[i];
            }
        }
        sorted[count++] = end;
        Arrays.sort(sorted, 0, count);
        // 동일 위치를 가리킨 항목은 다음 물리 위치까지 같은 범위를 공유한다.
        int unique = 1;
        for (int i = 1; i < count; i++) {
            if (sorted[i] != sorted[unique - 1]) {
                sorted[unique++] = sorted[i];
            }
        }
        return Arrays.copyOf(sorted, unique);
    }

    /** Creates the classified codestream failure. / 코드 스트림 손상 오류를 만든다.
     * @param reason failure reason / 실패 이유
     * @return the classified media error / 분류된 미디어 오류 */
    private static MediaException corrupt(String reason) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: " + reason);
    }
}
