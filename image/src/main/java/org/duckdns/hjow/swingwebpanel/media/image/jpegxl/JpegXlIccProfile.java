package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Wire keywords from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reverses JPEG XL's embedded ICC profile prediction.
 * <p>
 * JPEG XL 내장 ICC 프로파일의 예측을 역으로 계산한다.
 */
final class JpegXlIccProfile {

    /** ICC header size before the tag table. / 태그 표 앞의 ICC 머리 크기. */
    private static final int HEADER = 128;
    /** Upper bound on the reconstructed profile size. / 복원 프로파일 크기의 상한. */
    private static final long MAX_PROFILE = 1L << 28;
    /** Profile tag signatures coded from tag opcode four. / 태그 명령 4부터의 프로파일 태그 서명. */
    private static final String[] TAGS = {
        "cprt", "wtpt", "bkpt", "rXYZ", "gXYZ", "bXYZ", "kXYZ", "rTRC", "gTRC",
        "bTRC", "kTRC", "chad", "desc", "chrm", "dmnd", "dmdd", "lumi"
    };
    /** Type signatures coded from main-content opcode sixteen. / 본문 명령 16부터의 타입 서명. */
    private static final String[] TYPES = {"XYZ ", "desc", "text", "mluc", "para", "curv", "sf32", "gbd "};

    /** Reconstructed bytes and current write position. / 복원 바이트와 현재 쓰기 위치. */
    private final Cursor output;
    /** Serialized tag and main-content commands. / 직렬화된 태그와 본문 명령. */
    private final Cursor commands;
    /** Residual bytes after the command section. / 명령 절 뒤의 잔차 바이트. */
    private final Cursor data;

    /** Sets up disjoint bounded command and residual streams. / 서로 겹치지 않는 제한된 명령 및 잔차 스트림을 준비한다. */
    private JpegXlIccProfile(byte[] prediction, long limit) throws MediaException {
        Cursor input = new Cursor(prediction, 0, prediction.length);
        long size = input.variable();
        if (size > Math.min(MAX_PROFILE, limit)) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL ICC profile limit exceeded");
        }
        long commandSize = input.variable();
        int commandEnd = input.end(commandSize);
        commands = new Cursor(prediction, input.position, commandEnd);
        data = new Cursor(prediction, commandEnd, prediction.length);
        if (size + 65536 < prediction.length) {
            throw invalid("implausible profile size");
        }
        output = new Cursor(new byte[(int) size], 0, (int) size);
    }

    /** Reconstructs a complete ICC byte stream within the caller's allocation limit. / 호출자의 할당 한도 내에서 ICC 바이트 스트림 전체를 복원한다. */
    static byte[] decode(byte[] prediction, long limit) throws MediaException {
        JpegXlIccProfile profile = new JpegXlIccProfile(prediction, limit);
        profile.header();
        if (profile.output.available() != 0) {
            profile.tags();
            profile.content();
        }
        if (profile.output.available() != 0 || profile.commands.available() != 0 || profile.data.available() != 0) {
            throw invalid("profile length does not match command or data lengths");
        }
        return profile.output.bytes;
    }

    /** Restores the fixed-size ICC header and predictions based on prior bytes. / 고정 크기 ICC 머리와 이전 바이트에 따른 예측을 복원한다. */
    private void header() throws MediaException {
        Cursor expected = new Cursor(new byte[HEADER], 0, HEADER);
        expected.write32(output.bytes.length);
        expected.bytes[8] = 4;
        expected.position = 12;
        expected.writeText("mntrRGB XYZ ");
        expected.position = 36;
        expected.writeText("acsp");
        expected.position = 68;
        expected.write32(0xf6d6);
        expected.write32(0x10000);
        expected.write32(0xd32d);
        int count = Math.min(HEADER, output.available());
        for (int index = 0; index < count; index++) {
            // 생성자 서명과 플랫폼의 남은 바이트는 앞에서 복원한 값에 따라 예측한다.
            if (index == 8) {
                System.arraycopy(output.bytes, 4, expected.bytes, 80, 4);
            } else if (index == 41) {
                expected.position = 41;
                if (output.bytes[40] == 'A') {
                    expected.writeText("PPL");
                } else if (output.bytes[40] == 'M') {
                    expected.writeText("SFT");
                }
            } else if (index == 42 && output.bytes[40] == 'S') {
                expected.position = 42;
                if (output.bytes[41] == 'G') {
                    expected.writeText("I ");
                } else if (output.bytes[41] == 'U') {
                    expected.writeText("NW");
                }
            }
            output.write(expected.bytes[index] + data.read());
        }
    }

    /** Restores tag signatures, offsets, sizes and the three-channel abbreviations. / 태그 서명, 위치, 크기와 세 채널 약어를 복원한다. */
    private void tags() throws MediaException {
        long count = commands.variable();
        if (count == 0) {
            return;
        }
        count--;
        output.write32(count);
        int tagTableEnd = output.end(count * 12);
        long previousOffset = HEADER + count * 12;
        long previousSize = 0;
        // 명령에 따라 태그 서명, 위치, 길이를 태그 표에 복원한다.
        while (commands.available() > 0) {
            int instruction = commands.read();
            int code = instruction & 63;
            if (code == 0) {
                break; // 태그 종료 이후는 프로파일 본문 명령이다.
            }
            long length = previousSize;
            if (code == 1) {
                output.transfer(data, 4);
            } else if (code == 2) {
                output.writeText("rTRC");
            } else if (code == 3) {
                output.writeText("rXYZ");
                length = 20;
            } else if (code - 4 < TAGS.length) {
                output.writeText(TAGS[code - 4]);
                if ((code >= 5 && code <= 10) || code == 20) {
                    length = 20;
                }
            } else {
                throw invalid("unknown tag signature");
            }
            long offset = (instruction & 64) != 0 ? commands.variable() : previousOffset + previousSize;
            if ((instruction & 128) != 0) {
                length = commands.variable();
            }
            output.write32(offset);
            output.write32(length);
            previousOffset = offset;
            previousSize = length;
            if (code == 2 || code == 3) {
                // TRC 태그는 데이터를 공유하고 XYZ 태그는 이어지는 각 채널의 위치를 쓴다.
                output.writeText(code == 2 ? "gTRC" : "gXYZ");
                output.write32(code == 2 ? offset : offset + length);
                output.write32(length);
                output.writeText(code == 2 ? "bTRC" : "bXYZ");
                output.write32(code == 2 ? offset : offset + length * 2);
                output.write32(length);
            }
            if (output.position > tagTableEnd) {
                throw invalid("too many profile tags");
            }
        }
        if (output.position != tagTableEnd) {
            throw invalid("incomplete profile tag table");
        }
    }

    /** Dispatches the content commands after the tag section. / 태그 절 뒤의 본문 명령을 실행한다. */
    private void content() throws MediaException {
        // 태그 표 뒤의 프로파일 본문을 명령 종류별로 이어 쓴다.
        while (commands.available() > 0) {
            int code = commands.read();
            if (code == 1) {
                output.transfer(data, commands.variable());
            } else if (code == 2 || code == 3) {
                unshuffle(commands.variable(), code == 2 ? 2 : 4, 0, 0);
            } else if (code == 4) {
                predict();
            } else if (code == 10) {
                output.writeText("XYZ ");
                output.write32(0);
                output.transfer(data, 12);
            } else if (code >= 16 && code < 16 + TYPES.length) {
                output.writeText(TYPES[code - 16]);
                output.write32(0);
            } else {
                throw invalid("unknown content command");
            }
        }
    }

    /** Reads the width, order and optional stride for a linear predictor. / 선형 예측의 폭, 차수와 선택적인 간격을 읽는다. */
    private void predict() throws MediaException {
        int flags = commands.read();
        int width = (flags & 3) + 1;
        int order = (flags >> 2) & 3;
        long stride = (flags & 16) != 0 ? commands.variable() : width;
        if (width == 3 || order == 3 || stride < width || stride * 4 >= output.position) {
            throw invalid("invalid linear predictor");
        }
        unshuffle(commands.variable(), width, (int) stride, order);
    }

    /** Writes interleaved residuals, optionally adding a linear prediction in bytes of a full word. / 교차 배치한 잔차를 쓰며 필요할 때 워드의 바이트에 선형 예측을 더한다. */
    private void unshuffle(long count, int width, int stride, int order) throws MediaException {
        int end = output.end(count);
        int dataEnd = data.end(count);
        int height = ((int) count + width - 1) / width;
        int column = 0;
        int sample = 0;
        int start = output.position;
        // 목표 길이까지 교차 배치된 잔차를 읽고 선형 예측값을 더해 바이트를 복원한다.
        while (output.position < end) {
            int predicted = 0;
            if (stride != 0) {
                int within = (output.position - start) % width;
                int word = output.position - within;
                int one = readWord(output.bytes, word - stride, width);
                int two = readWord(output.bytes, word - stride * 2, width);
                int three = readWord(output.bytes, word - stride * 3, width);
                int full = order == 0 ? one : order == 1 ? 2 * one - two : 3 * one - 3 * two + three;
                predicted = full >>> ((width - 1 - within) * 8);
            }
            output.write(predicted + data.bytes[data.position + sample]);
            sample += height;
            if (data.position + sample >= dataEnd) {
                sample = ++column; // 마지막 열을 지난 뒤 다음 전송 행의 시작으로 돌아온다.
            }
        }
        data.position = dataEnd;
    }

    /** Reads a preceding big-endian sample for linear prediction. / 선형 예측의 이전 빅 엔디언 표본을 읽는다. */
    private static int readWord(byte[] bytes, int at, int width) {
        int value = 0;
        for (int index = 0; index < width; index++) { // 상위 바이트부터 워드를 조립한다.
            value = (value << 8) | (bytes[at + index] & 255);
        }
        return value;
    }

    /** Creates a malformed-profile diagnostic. / 잘못된 프로파일의 진단을 만든다. */
    private static MediaException invalid(String detail) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XL ICC: " + detail);
    }

    /** Maintains the independent length and position of one ICC section. / ICC 절 하나의 독립적인 길이와 위치를 관리한다. */
    private static final class Cursor {
        /** Shared input or output bytes. / 공유 입력 또는 출력 바이트. */
        final byte[] bytes;
        /** Exclusive section limit. / 현재 절의 끝 위치. */
        private final int limit;
        /** Current offset. / 현재 위치. */
        int position;

        /** Selects one bounded section. / 제한된 절 하나를 지정한다. */
        Cursor(byte[] bytes, int start, int limit) {
            this.bytes = bytes;
            position = start;
            this.limit = limit;
        }

        /** Returns the number of available bytes. / 사용할 수 있는 바이트 수를 돌려준다. */
        int available() {
            return limit - position;
        }

        /** Validates a length and returns the exclusive position after it. / 길이를 검증하고 그 직후의 위치를 돌려준다. */
        int end(long count) throws MediaException {
            if (count < 0 || count > available()) {
                throw invalid("section exceeds its declared length");
            }
            return position + (int) count;
        }

        /** Reads one unsigned byte. / 부호 없는 바이트 하나를 읽는다. */
        int read() throws MediaException {
            end(1);
            return bytes[position++] & 255;
        }

        /** Reads a bounded 32-bit base-128 integer. / 범위를 검사하며 128진 부호 없는 32비트 정수를 읽는다. */
        long variable() throws MediaException {
            long value = 0;
            // 7비트씩 이어지는 가변 길이 정수를 하위 자리부터 조립한다.
            for (int shift = 0; shift <= 28; shift += 7) {
                int next = read();
                value |= (long) (next & 127) << shift;
                if ((next & 128) == 0 && value <= 0xffffffffL) {
                    return value;
                }
            }
            throw invalid("invalid variable integer");
        }

        /** Appends one byte modulo 256. / 256을 법으로 바이트 하나를 추가한다. */
        void write(int value) throws MediaException {
            end(1);
            bytes[position++] = (byte) value;
        }

        /** Appends an unsigned big-endian 32-bit field. / 부호 없는 빅 엔디언 32비트 필드를 추가한다. */
        void write32(long value) throws MediaException {
            if ((value & ~0xffffffffL) != 0) {
                throw invalid("profile field exceeds 32 bits");
            }
            end(4);
            for (int shift = 24; shift >= 0; shift -= 8) { // 상위 바이트부터 쓴다.
                bytes[position++] = (byte) (value >>> shift);
            }
        }

        /** Appends characters from a fixed ASCII field. / 고정 ASCII 필드의 문자를 추가한다. */
        void writeText(String text) throws MediaException {
            end(text.length());
            for (int index = 0; index < text.length(); index++) { // ICC 서명은 ASCII로 기록한다.
                bytes[position++] = (byte) text.charAt(index);
            }
        }

        /** Copies and advances disjoint source and destination sections. / 서로 다른 원본과 대상 절을 복사하고 함께 전진한다. */
        void transfer(Cursor origin, long count) throws MediaException {
            int end = end(count);
            int inputEnd = origin.end(count);
            System.arraycopy(origin.bytes, origin.position, bytes, position, (int) count);
            position = end;
            origin.position = inputEnd;
        }
    }
}
