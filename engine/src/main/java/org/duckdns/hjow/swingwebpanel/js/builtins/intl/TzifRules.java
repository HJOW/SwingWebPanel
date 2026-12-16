package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Arrays;

/** Reads time-zone transition and type data from a TZif archive entry. / TZif 자료 항목에서 시간대 전환과 유형을 읽는다. */
final class TzifRules {
    /** Type of local time after a transition. / 전환 이후 지역 시간의 유형. */
    static final class LocalType {
        /** UTC offset in seconds, including any applicable saving. / 적용 절약 시간을 포함한 초 단위 UTC 오프셋. */
        final int offset;
        /** Whether this is a daylight time type. / 일광 절약 시간 유형인지 여부. */
        final boolean daylight;
        /** Abbreviation recorded in the IANA data. / IANA 자료에 기록한 약어. */
        final String abbreviation;

        /** Describes one clock offset and abbreviation. / 시계 오프셋과 약어 하나를 저장한다. */
        LocalType(int offset, boolean daylight, String abbreviation) {
            this.offset = offset;
            this.daylight = daylight;
            this.abbreviation = abbreviation;
        }
    }

    /** Strictly increasing POSIX seconds of explicit clock transitions. / 엄격히 증가하는 명시 시계 전환의 POSIX 초. */
    private final long[] transitions;
    /** Type selected at each corresponding transition. / 각 대응 전환에서 선택한 지역 시간 유형. */
    private final byte[] indices;
    /** Local-time types defined by the TZif block. / TZif 블록이 정의한 지역 시간 유형. */
    private final LocalType[] types;
    /** Rule for instants beyond the last transition, if present. / 마지막 전환 이후의 시점에 적용할 선택 규칙. */
    private final PosixTzRule future;

    /** Creates the rules from the explicit transition table and recurring footer. / 명시 전환 표와 반복 끝 데이터에서 규칙을 만든다. */
    private TzifRules(long[] transitions, byte[] indices, LocalType[] types, PosixTzRule future) {
        this.transitions = transitions;
        this.indices = indices;
        this.types = types;
        this.future = future;
    }

    /** Returns the historical or recurring time type for a UTC instant. / UTC 시점에 대한 역사적 또는 반복 시간 유형을 반환한다. */
    LocalType type(double millis) {
        long time = (long) Math.floor(millis / 1000);
        if (future != null && (transitions.length == 0 || time > transitions[transitions.length - 1])) {
            return future.type(time);
        }
        int index = Arrays.binarySearch(transitions, time);
        if (index < 0) {
            index = -index - 2;
        }
        return types[index < 0 ? 0 : indices[index] & 255];
    }

    /** Decodes an IANA TZif version 1 or extended version 2–4 entry. / IANA TZif 1판 또는 확장 2–4판 자료를 복호한다. */
    static TzifRules read(byte[] data) throws IOException {
        DataInputStream input = new DataInputStream(new ByteArrayInputStream(data));
        int version = header(input);
        Counts counts = new Counts(input);
        boolean wide = version != 0;
        if (wide) {
            skip(input, counts.length(4));
            header(input);
            counts = new Counts(input);
        }
        int size = wide ? 8 : 4;
        if (counts.length(size) > input.available() || counts.types == 0 || counts.types > 256) {
            throw new IOException("Invalid TZif block size");
        }
        long[] times = new long[counts.times];
        for (int i = 0; i < times.length; i++) { // 넓은 블록의 전환은 부호 있는 64비트 POSIX 초로 읽는다.
            times[i] = wide ? input.readLong() : input.readInt();
            if (i > 0 && times[i - 1] >= times[i]) {
                throw new IOException("Unsorted TZif transitions");
            }
        }
        byte[] indices = new byte[counts.times];
        input.readFully(indices);
        for (byte index : indices) { // 모든 전환이 존재하는 지역 시간 유형을 참조하는지 확인한다.
            if ((index & 255) >= counts.types) {
                throw new IOException("Invalid TZif type index");
            }
        }
        int[][] descriptors = new int[counts.types][3];
        for (int[] descriptor : descriptors) { // 각 유형의 오프셋·일광 절약 여부·약어 위치를 읽는다.
            descriptor[0] = input.readInt();
            descriptor[1] = input.readUnsignedByte();
            descriptor[2] = input.readUnsignedByte();
            if (descriptor[1] > 1 || descriptor[2] >= counts.chars) {
                throw new IOException("Invalid TZif local type");
            }
        }
        byte[] abbreviations = new byte[counts.chars];
        input.readFully(abbreviations);
        LocalType[] types = new LocalType[counts.types];
        for (int i = 0; i < types.length; i++) { // 유형마다 0으로 끝나는 ASCII 약어를 복사한다.
            int[] d = descriptors[i];
            int end = d[2];
            while (end < abbreviations.length && abbreviations[end] != 0) { // 오프셋부터 약어의 끝을 찾는다.
                end++;
            }
            types[i] = new LocalType(d[0], d[1] != 0, new String(abbreviations, d[2], end - d[2], "US-ASCII"));
        }
        skip(input, counts.leaps * (size + 4) + counts.standard + counts.utc);
        byte[] footer = new byte[input.available()];
        input.readFully(footer);
        String rule = new String(footer, "US-ASCII").trim();
        PosixTzRule future = wide && rule.length() != 0 ? PosixTzRule.parse(rule) : null;
        if (wide && rule.length() != 0 && future == null) {
            throw new IOException("Unsupported TZif footer: " + rule);
        }
        return new TzifRules(times, indices, types, future);
    }

    /** Checks the TZif header and returns its version byte. / TZif 헤더를 검증하고 판본 바이트를 반환한다. */
    private static int header(DataInputStream input) throws IOException {
        if (input.readInt() != 0x545a6966) {
            throw new IOException("Invalid TZif signature");
        }
        int version = input.readUnsignedByte();
        if (version != 0 && (version < '2' || version > '4')) {
            throw new IOException("Invalid TZif version");
        }
        skip(input, 15);
        return version;
    }

    /** Skips a fixed-length part, requiring complete input. / 입력이 온전할 때 정해진 길이의 영역을 건너뛴다. */
    private static void skip(DataInputStream input, int count) throws IOException {
        if (input.skipBytes(count) != count) {
            throw new IOException("Truncated TZif data");
        }
    }

    /** Six counters describing a single TZif data block. / TZif 자료 블록 하나를 설명하는 여섯 카운터. */
    private static final class Counts {
        /** UTC indicators. / UTC 표지 수. */
        final int utc;
        /** Standard-time indicators. / 표준시 표지 수. */
        final int standard;
        /** Leap-second records. / 윤초 레코드 수. */
        final int leaps;
        /** Transition timestamps. / 전환 시각 수. */
        final int times;
        /** Local-time type descriptors. / 지역 시각 유형 기술자 수. */
        final int types;
        /** Abbreviation byte count. / 약어 바이트 수. */
        final int chars;

        /** Reads bounded binary header counters. / 범위가 제한된 이진 헤더 카운터를 읽는다. */
        Counts(DataInputStream input) throws IOException {
            utc = size(input);
            standard = size(input);
            leaps = size(input);
            times = size(input);
            types = size(input);
            chars = size(input);
        }

        /** Calculates the encoded length excluding headers and footer. / 헤더와 끝 영역을 제외한 부호화 길이를 계산한다. */
        int length(int secondsWidth) {
            return times * (secondsWidth + 1) + types * 6 + chars + leaps * (secondsWidth + 4) + standard + utc;
        }

        /** Rejects counts outside the supported archive record limit. / 지원 압축 레코드의 한도를 벗어난 수를 거부한다. */
        private static int size(DataInputStream input) throws IOException {
            int count = input.readInt();
            if (count < 0 || count > 200000) {
                throw new IOException("Invalid TZif count");
            }
            return count;
        }
    }
}
