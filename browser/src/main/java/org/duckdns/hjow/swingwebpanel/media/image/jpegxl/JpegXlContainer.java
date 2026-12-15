package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Extracts the image codestream from the JPEG XL file format (ISO/IEC 18181-2). A bare codestream can be passed through.
 * <p>
 * JPEG XL 파일 형식(ISO/IEC 18181-2)에서 이미지 코드스트림을 추출한다. 독립 코드스트림은 그대로 돌려줄 수 있다.
 */
final class JpegXlContainer {

    /** Required 12-byte signature box. / 필수 12바이트 서명 상자. */
    private static final byte[] SIGNATURE = { 0, 0, 0, 12, 'J', 'X', 'L', ' ', 13, 10, (byte) 0x87, 10 };

    /** The file type box. / 파일 유형 상자. */
    private static final int FILE_TYPE = 0x66747970;

    /** The JPEG XL major and compatible brand. / JPEG XL 주 브랜드와 호환 브랜드. */
    private static final int JXL_BRAND = 0x6a786c20;

    /** The signature box type. / 서명 상자의 유형. */
    private static final int SIGNATURE_TYPE = 0x4a584c20;

    /** A box containing the whole codestream. / 코드스트림 전부를 담은 상자. */
    private static final int CODESTREAM = 0x6a786c63;

    /** A box containing a numbered part of the codestream. / 코드스트림의 번호가 있는 부분을 담은 상자. */
    private static final int PARTIAL = 0x6a786c70;

    /** The optional box declaring the level of the codestream. / 코드스트림의 레벨을 선언하는 선택 상자. */
    private static final int LEVEL_BOX = 0x6a786c6c;

    /** Image codestream bytes, treated as read-only. / 읽기 전용으로 쓰는 이미지 코드스트림 바이트. */
    final byte[] codestream;

    /** The level declared by the file or implied by its absence. / 파일이 명시하거나 기본값으로 정한 레벨. */
    final JpegXlLevel level;

    /**
     * Stores the extracted stream and associated level.
     * <p>
     * 추출한 스트림과 그 레벨을 저장한다.
     *
     * @param codestream image codestream / 이미지 코드스트림
     * @param level codestream level / 코드스트림 레벨
     */
    private JpegXlContainer(byte[] codestream, JpegXlLevel level) {
        this.codestream = codestream;
        this.level = level;
    }

    /**
     * Reads the codestream and its level; a bare stream is kept by reference. The bytes must be treated as read-only.
     * <p>
     * 코드스트림과 레벨을 읽으며 독립 스트림은 원래 배열을 사용한다. 바이트는 읽기 전용으로 사용한다.
     *
     * @param data encoded image bytes / 인코딩된 이미지 바이트
     * @param limits decoder limits / 디코더 한도
     * @return consecutive codestream bytes and level / 연속한 코드스트림 바이트와 레벨
     * @throws MediaException on a bad signature, malformed boxes, unsupported versions or size limits / 잘못된 서명, 상자나 판본 또는 크기 초과 시 발생
     */
    static JpegXlContainer read(byte[] data, DecodeLimits limits) throws MediaException {
        if (data.length > limits.getMaxBytes()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL encoded size");
        }
        // 두 형식의 서명을 구분하고 독립 스트림은 복사하지 않는다.
        if (hasCodestreamMarker(data)) {
            return new JpegXlContainer(data, JpegXlLevel.LEVEL_5);
        }
        if (data.length < SIGNATURE.length) {
            throw corrupt("signature is truncated");
        }
        // 컨테이너 시작의 서명 상자는 고정 길이와 고정 페이로드를 가진다.
        for (int i = 0; i < SIGNATURE.length; i++) {
            if (data[i] != SIGNATURE[i]) {
                throw corrupt("invalid signature");
            }
        }

        Box fileType = boxAt(data, SIGNATURE.length);
        int version = fileVersion(data, fileType);
        JpegXlLevel level = JpegXlLevel.LEVEL_5;
        Box complete = null;
        long[] partPositions = null;
        int partCount = 0;
        int partBytes = 0;
        int finalIndex = -1;
        // 첫 파일 유형 상자 이후의 상자를 범위별로 순회하며 알 수 없는 메타데이터 상자는 건너뛴다.
        for (int offset = fileType.end; offset < data.length;) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XL container reading interrupted");
            }
            Box box = boxAt(data, offset);
            if (box.type == CODESTREAM) {
                if (complete != null || partCount != 0) {
                    throw corrupt("multiple codestreams");
                }
                complete = box;
            } else if (box.type == PARTIAL) {
                if (complete != null || box.end - box.payload < 4) {
                    throw corrupt("invalid partial codestream box");
                }
                int bits = readInt(data, box.payload);
                int index = bits & Integer.MAX_VALUE;
                // 파일 형식 버전 0은 번호 순서대로 기록한다. 마지막 플래그는 논리적인 마지막 부분 하나에만 붙는다.
                if ((version == 0 && index != partCount) || (finalIndex >= 0 && (bits < 0 || index > finalIndex))) {
                    throw corrupt("invalid partial codestream index");
                }
                if (bits < 0) {
                    finalIndex = index;
                }
                // 색인과 파일 내 위치를 정수 배열에 저장한다. 입력의 색인 값 자체로 배열을 할당하지 않는다.
                if (partPositions == null) {
                    partPositions = new long[8];
                } else if (partCount == partPositions.length) {
                    partPositions = Arrays.copyOf(partPositions, partCount * 2);
                }
                partPositions[partCount++] = ((long) index << 32) | offset;
                partBytes += box.end - (box.payload + 4);
            } else if (box.type == LEVEL_BOX) {
                // 레벨 상자는 파일 유형 바로 다음에 한 번만 나타날 수 있다.
                if (offset != fileType.end || box.end - box.payload != 1) {
                    throw corrupt("invalid level box");
                }
                int value = data[box.payload] & 255;
                if (value == 10) {
                    level = JpegXlLevel.LEVEL_10;
                } else if (value != 5) {
                    throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XL Main profile level " + value);
                }
            } else if (box.type == FILE_TYPE || box.type == SIGNATURE_TYPE) {
                throw corrupt("repeated header box");
            }
            offset = box.end;
        }

        byte[] result;
        if (complete != null) {
            result = Arrays.copyOfRange(data, complete.payload, complete.end);
        } else {
            result = joinParts(data, partPositions, partCount, partBytes, finalIndex);
        }
        if (!hasCodestreamMarker(result)) {
            throw corrupt("missing codestream marker");
        }
        return new JpegXlContainer(result, level);
    }

    /**
     * Reads the required JPEG XL file type box and checks its compatible brands.
     * <p>
     * 필수 JPEG XL 파일 유형 상자를 읽고 호환 브랜드를 검사한다.
     *
     * @param data encoded bytes / 인코딩된 바이트
     * @param box second box in the file / 파일의 두 번째 상자
     * @return minor file version / 파일 부버전
     * @throws MediaException on damage or an unsupported version / 손상 또는 미지원 판본일 때 발생
     */
    private static int fileVersion(byte[] data, Box box) throws MediaException {
        int length = box.end - box.payload;
        if (box.type != FILE_TYPE || length < 12 || (length & 3) != 0 || readInt(data, box.payload) != JXL_BRAND) {
            throw corrupt("missing JPEG XL file type");
        }
        int version = readInt(data, box.payload + 4);
        if (version != 0 && version != 1) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XL file version");
        }
        // 호환 브랜드 배열에서 JPEG XL을 찾는다. 그 밖의 브랜드는 해석할 필요가 없다.
        for (int offset = box.payload + 8; offset < box.end; offset += 4) {
            if (readInt(data, offset) == JXL_BRAND) {
                return version;
            }
        }
        throw corrupt("missing compatible JPEG XL brand");
    }

    /**
     * Concatenates partial box payloads by index.
     * <p>
     * 부분 상자의 본문을 색인 순서대로 이어 붙인다.
     *
     * @param data encoded file / 인코딩된 파일
     * @param positions part indices and offsets / 부분의 색인과 오프셋
     * @param count number of parts / 부분 수
     * @param bytes total length of the joined payload / 이은 본문의 전체 길이
     * @param finalIndex index marked as last / 마지막 표시가 있는 색인
     * @return combined codestream / 합친 코드스트림
     * @throws MediaException for invalid indices or an empty stream / 색인이 잘못되거나 스트림이 비었을 때 발생
     */
    private static byte[] joinParts(byte[] data, long[] positions, int count, int bytes, int finalIndex) throws MediaException {
        if (count == 0 || finalIndex != count - 1 || bytes < 3) {
            throw corrupt("incomplete partial codestream");
        }
        Arrays.sort(positions, 0, count);
        // 번호는 0부터 연속되어야 한다. 복사에 앞서 빠진 번호와 중복 번호를 모두 검사한다.
        for (int index = 0; index < count; index++) {
            if ((positions[index] >>> 32) != index) {
                throw corrupt("missing or duplicate partial codestream index");
            }
        }
        byte[] result = new byte[bytes];
        int written = 0;
        // 상자 머리와 4바이트 색인을 제외한 본문만 코드스트림으로 옮긴다.
        for (int index = 0; index < count; index++) {
            Box box = boxAt(data, (int) positions[index]);
            int start = box.payload + 4;
            int length = box.end - start;
            System.arraycopy(data, start, result, written, length);
            written += length;
        }
        return result;
    }

    /**
     * Reads one bounded box, including extended sizes and boxes ending at EOF.
     * <p>
     * 확장 길이와 파일 끝까지의 상자를 포함해 범위가 확인된 상자 하나를 읽는다.
     *
     * @param data file bytes / 파일 바이트
     * @param offset box start / 상자 시작 위치
     * @return checked box / 범위를 확인한 상자
     * @throws MediaException if the header or declared payload is out of bounds / 머리나 선언된 본문이 범위를 벗어나면 발생
     */
    private static Box boxAt(byte[] data, int offset) throws MediaException {
        int remaining = data.length - offset;
        if (remaining < 8) {
            throw corrupt("truncated box header");
        }
        long size = readInt(data, offset) & 0xffffffffL;
        int headerSize = 8;
        // 확장 길이의 상위 32비트가 0이어야 입력 배열에 들어갈 수 있다.
        if (size == 1) {
            headerSize = 16;
            if (remaining < headerSize || readInt(data, offset + 8) != 0) {
                throw corrupt("bad extended box size");
            }
            size = readInt(data, offset + 12) & 0xffffffffL;
        } else if (size == 0) {
            size = remaining;
        }
        if (size < headerSize || size > remaining) {
            throw corrupt("box size outside input");
        }
        return new Box(readInt(data, offset + 4), offset + headerSize, offset + (int) size);
    }

    /**
     * Checks the bare codestream marker and the presence of data after it.
     * <p>
     * 독립 코드스트림의 표식과 그 뒤에 데이터가 있는지 검사한다.
     *
     * @param data candidate codestream / 코드스트림 후보
     * @return whether the marker and payload are present / 표식과 본문의 존재 여부
     */
    private static boolean hasCodestreamMarker(byte[] data) {
        return data.length > 2 && data[0] == (byte) 0xff && data[1] == 10;
    }

    /**
     * Reads a 32-bit big-endian word at a previously validated position.
     * <p>
     * 검증된 위치에서 빅 엔디언 32비트 값을 읽는다.
     *
     * @param data bytes / 바이트 배열
     * @param offset word start / 값의 시작 위치
     * @return raw bits / 원시 비트
     */
    private static int readInt(byte[] data, int offset) {
        return (data[offset] & 255) << 24 | (data[offset + 1] & 255) << 16
                | (data[offset + 2] & 255) << 8 | (data[offset + 3] & 255);
    }

    /**
     * Reports damaged container data.
     * <p>
     * 손상된 컨테이너 데이터를 보고한다.
     *
     * @param message detail for the caller / 호출자에게 보여 줄 세부 정보
     * @return image failure / 이미지 오류
     */
    private static MediaException corrupt(String message) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XL: " + message);
    }

    /** Validated box bounds. / 범위를 검증한 상자. */
    private static final class Box {
        /** Four-character code as big-endian bits. / 상자 종류의 네 문자를 담은 빅 엔디언 비트. */
        final int type;
        /** First payload byte. / 본문 시작 바이트. */
        final int payload;
        /** End of box, exclusive. / 다음 상자의 시작 위치. */
        final int end;

        /**
         * Records the type and offsets of a checked box.
         * <p>
         * 검사한 상자의 종류와 위치를 기록한다.
         *
         * @param type box type / 상자 종류
         * @param payload payload start / 본문 시작
         * @param end first byte past the box / 상자 바로 뒤 첫 바이트
         */
        Box(int type, int payload, int end) {
            this.type = type;
            this.payload = payload;
            this.end = end;
        }
    }
}
