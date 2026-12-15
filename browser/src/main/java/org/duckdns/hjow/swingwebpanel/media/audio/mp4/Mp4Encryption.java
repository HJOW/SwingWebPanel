package org.duckdns.hjow.swingwebpanel.media.audio.mp4;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.Bytes;
import org.duckdns.hjow.swingwebpanel.media.encryption.SampleEncryption;

/** Reads ISO CENC settings and auxiliary information for an MP4 FLAC track. / MP4 FLAC 트랙의 ISO 공통 암호 설정과 보조 정보를 읽는다. */
final class Mp4Encryption {
    /** Fixed size of a key identifier. / 키 식별자의 고정 길이. */
    private static final int KEY_SIZE = 16;
    /** Empty subsample map, representing a wholly protected sample. / 표본 전체를 보호하는 빈 서브샘플 표. */
    private static final int[] WHOLE_SAMPLE = new int[0];
    /** First fragment-specific sample group index is this value plus one. / 조각 전용 표본 그룹 번호는 이 값의 다음 번호부터 시작한다. */
    private static final int FRAGMENT_GROUP_BASE = 65536;
    /** Encoded file shared temporarily by the MP4 parser. / MP4 구분기가 임시로 공유하는 인코딩 파일. */
    private final ByteSource data;

    /** Binds a reader to the encoded MP4 file. / 인코딩된 MP4 파일에 판독기를 연결한다. */
    Mp4Encryption(ByteSource data) {
        this.data = data;
    }

    /** Describes a bounded box inside the source. / 입력 안의 경계가 정해진 상자를 설명한다. */
    private static final class Box {
        /** Child type. / 자식 상자 종류. */
        final String type;
        /** Start of the body. / 본문 시작. */
        final int body;
        /** Exclusive end of the box. / 상자의 끝. */
        final int end;

        /** Stores an already checked boundary. / 확인한 경계를 보관한다. */
        Box(String type, int body, int end) {
            this.type = type;
            this.body = body;
            this.end = end;
        }
    }

    /** Describes the format and default protection of an encrypted FLAC sample entry. / 암호화된 FLAC 표본 항목의 기본 보호 설정을 설명한다. */
    static final class Defaults {
        /** Four-character protection scheme. / 보호 방식의 네 글자 코드. */
        final String scheme;
        /** Track encryption settings. / 트랙의 암호 설정. */
        final Settings settings;

        /** Keeps track settings with their mode. / 방식과 함께 트랙 설정을 보관한다. */
        Defaults(String scheme, Settings settings) {
            this.scheme = scheme;
            this.settings = settings;
        }
    }

    /** Records the settings inherited from tenc or selected by a sample group. / tenc에서 상속하거나 표본 그룹으로 선택한 설정을 기록한다. */
    private static final class Settings {
        /** Whether the assigned samples are protected. / 해당 표본들의 보호 여부. */
        final boolean protectedSample;
        /** Number of bytes contributed by each sample IV. / 개별 표본 IV가 제공하는 바이트 수. */
        final int ivSize;
        /** Identifier of the decryption key. / 복호 키 식별자. */
        final byte[] keyId;
        /** Shared IV where there is no per-sample IV. / 표본별 IV가 없을 때 사용하는 공용 IV. */
        final byte[] constantIv;
        /** Packed encryption pattern. / 묶어서 저장한 암호화 패턴. */
        final int pattern;

        /** Creates one immutable set of encryption settings. / 불변 암호 설정 하나를 만든다. */
        Settings(boolean protectedSample, int ivSize, byte[] keyId, byte[] constantIv, int pattern) {
            this.protectedSample = protectedSample;
            this.ivSize = ivSize;
            this.keyId = keyId;
            this.constantIv = constantIv;
            this.pattern = pattern;
        }
    }

    /** Records the protection tables of a track or track fragment. / 트랙 또는 트랙 조각의 보호 표를 기록한다. */
    static final class Auxiliary {
        /** Optional sample encryption box. / 선택적인 표본 암호 상자. */
        private Box entries;
        /** Possible auxiliary size boxes with distinct types. / 보조 데이터 유형별 크기 상자. */
        private final List<Box> sizes = new ArrayList<Box>();
        /** Possible auxiliary offset boxes with distinct types. / 보조 데이터 유형별 위치 상자. */
        private final List<Box> offsets = new ArrayList<Box>();
        /** Optional local sample group descriptions. / 선택적인 로컬 표본 그룹 설명. */
        private Box descriptions;
        /** Optional sample group assignment. / 선택적인 표본 그룹 배정. */
        private Box groups;
    }

    /** Holds indexed sample group settings and the default description index. / 표본 그룹 설정 목록과 기본 설명 번호를 보관한다. */
    static final class Descriptions {
        /** Sample-group settings in one-based index order. / 1부터 세는 그룹 번호 순서의 암호 설정. */
        private final List<Settings> entries = new ArrayList<Settings>();
        /** Group used for samples without an explicit assignment. / 명시적 배정이 없는 표본의 기본 그룹. */
        private int defaultIndex;

        /** Gets settings by the sample group's one-based index. / 1부터 세는 표본 그룹 번호로 설정을 조회한다. */
        private Settings get(long index) throws MediaException {
            if (index < 1 || index > entries.size()) {
                throw corrupt("Unknown CENC sample group");
            }
            return entries.get((int) index - 1);
        }
    }

    /** Reads a bounded child box allowing standard long size and parent-relative size. / 확장 크기와 부모 기준 크기를 지원해 자식 상자를 구분한다. */
    private Box boxAt(int at, int end) throws MediaException {
        require(at, 8, end);
        long size = u32(at);
        int header = 8;
        if (size == 1) {
            require(at, 16, end);
            size = u64(at + 8);
            header = 16;
        } else if (size == 0) {
            size = end - at;
        }
        if (size < header || size > end - at) {
            throw corrupt("Invalid protection box length");
        }
        return new Box(fourcc(at + 4), at + header, at + (int) size);
    }

    /** Finds one child of the given type within a protection container. / 보호 상자 내부에서 지정한 종류의 자식 하나를 찾는다. */
    private Box child(int at, int end, String type) throws MediaException {
        Box found = null;
        // 대상 상자는 한 번만 나올 수 있으므로 끝까지 검색한다.
        while (at < end) {
            Box box = boxAt(at, end);
            if (type.equals(box.type)) {
                found = unique(found, box);
            }
            at = box.end;
        }
        return found;
    }

    /** Reads sinf for FLAC and leaves other encrypted formats unrecognized. / FLAC의 sinf를 읽고 다른 암호화 형식은 지원 목록에 추가하지 않는다. */
    Defaults defaults(int start, int end) throws MediaException {
        Box sinf = child(start, end, "sinf");
        if (sinf == null) {
            throw corrupt("Encrypted audio sample entry has no sinf");
        }
        Box frma = child(sinf.body, sinf.end, "frma");
        if (frma == null || frma.end - frma.body != 4) {
            throw corrupt("Invalid original sample format box");
        }
        if (!"fLaC".equals(fourcc(frma.body))) {
            return null;
        }
        Box schm = child(sinf.body, sinf.end, "schm");
        Box schi = child(sinf.body, sinf.end, "schi");
        if (schm == null || schi == null) {
            throw corrupt("Missing FLAC protection scheme");
        }
        require(schm.body, 12, schm.end);
        String scheme = fourcc(schm.body + 4);
        if (!"cenc".equals(scheme) && !"cbcs".equals(scheme)) {
            return null;
        }
        Box tenc = child(schi.body, schi.end, "tenc");
        if (tenc == null || tenc.end - tenc.body < 24 || u32(tenc.body) != 0 && u32(tenc.body) != 0x01000000L) {
            throw corrupt("Missing or invalid track encryption box");
        }
        if (data.get(tenc.body) == 0 && data.get(tenc.body + 5) != 0) {
            throw corrupt("Pattern requires a version-1 track encryption box");
        }
        return new Defaults(scheme, settings(tenc.body + 4, tenc.end, scheme));
    }

    /** Parses fields shared by tenc and a seig sample group entry. / tenc와 seig 표본 그룹 항목이 공유하는 필드를 읽는다. */
    private Settings settings(int p, int end, String scheme) throws MediaException {
        require(p, 20, end);
        int pattern = data.get(p + 1);
        int state = data.get(p + 2);
        int ivSize = data.get(p + 3);
        // 방식에 맞지 않는 IV·패턴과 예약 보호 상태를 거부한다.
        if (data.get(p) != 0 || state > 1 || state == 0 && (ivSize != 0 || pattern != 0)
                || ivSize != 0 && ivSize != 8 && ivSize != 16
                || pattern != 0 && (!"cbcs".equals(scheme) || (pattern >>> 4) == 0)) {
            throw corrupt("Invalid CENC default fields");
        }
        byte[] key = Bytes.copy(data, p + 4, KEY_SIZE);
        byte[] iv = null;
        if (state == 1 && ivSize == 0) {
            require(p + 20, 1, end);
            int size = data.get(p + 20);
            if (!"cbcs".equals(scheme) || size != 8 && size != 16) {
                throw corrupt("Invalid CENC constant IV");
            }
            require(p + 21, size, end);
            iv = Bytes.copy(data, p + 21, size);
        }
        return new Settings(state == 1, ivSize, key, iv, pattern);
    }

    /** Collects a table in its containing track or fragment. / 테이블을 해당 트랙 또는 조각에 모은다. */
    void collect(Auxiliary aux, String type, int body, int end) throws MediaException {
        Box box = new Box(type, body, end);
        if ("senc".equals(type)) {
            aux.entries = unique(aux.entries, box);
        } else if ("saiz".equals(type)) {
            aux.sizes.add(box);
        } else if ("saio".equals(type)) {
            aux.offsets.add(box);
        } else if ("sgpd".equals(type) || "sbgp".equals(type)) {
            require(body, 8, end);
            // 다른 그룹 종류는 표본 보호 판독 대상에서 제외한다.
            if ("seig".equals(fourcc(body + 4))) {
                if ("sgpd".equals(type)) {
                    aux.descriptions = unique(aux.descriptions, box);
                } else {
                    aux.groups = unique(aux.groups, box);
                }
            }
        }
    }

    /** Reads a description table and its default mapping. / 설명 표와 기본 배정을 읽는다. */
    Descriptions descriptions(Auxiliary aux, String scheme) throws MediaException {
        Descriptions out = new Descriptions();
        Box box = aux.descriptions;
        if (box == null) {
            return out;
        }
        int version = data.get(box.body);
        int p = box.body + 8;
        require(p, version == 2 ? 12 : version == 1 ? 8 : 4, box.end);
        if (version > 2) {
            throw corrupt("Unsupported CENC group description version");
        }
        long fixed = version == 0 ? 0 : u32(p);
        p += version == 0 ? 0 : 4;
        long fallback = version == 2 ? u32(p) : 0;
        p += version == 2 ? 4 : 0;
        long count = u32(p);
        p += 4;
        if (count > (box.end - p) / 20 || fallback > count) {
            throw corrupt("Invalid CENC group description count");
        }
        out.defaultIndex = (int) fallback;
        // 이전 판본은 항목 자체에서 크기를 계산하고 새 판본은 선언된 길이를 사용한다.
        for (int i = 0; i < count; i++) {
            long length = fixed;
            if (version == 0) {
                require(p, 20, box.end);
                length = 20;
                if (data.get(p + 2) == 1 && data.get(p + 3) == 0) {
                    require(p + 20, 1, box.end);
                    length += 1 + data.get(p + 20);
                }
            } else if (fixed == 0) {
                require(p, 4, box.end);
                length = u32(p);
                p += 4;
            }
            if (length < 20 || length > box.end - p) {
                throw corrupt("Invalid CENC group description length");
            }
            int next = p + (int) length;
            out.entries.add(settings(p, next, scheme));
            p = next;
        }
        if (p != box.end) {
            throw corrupt("Unexpected CENC group description data");
        }
        return out;
    }

    /** Walks one CENC sample group assignment run at a time. / CENC 표본 그룹 배정을 구간 하나씩 진행한다. */
    private final class Assignment {
        /** End of the serialized run table. / 직렬화된 구간 표의 끝. */
        private final int end;
        /** Current serialized run position. / 현재 직렬화 구간 위치. */
        private int position;
        /** Number of samples left in the selected run. / 배정에 남은 표본 수. */
        private long remaining;
        /** Group number for the current run. / 현재 구간의 그룹 번호. */
        private long index;

        /** Checks the table framing before walking ranges. / 구간을 읽기 전에 표의 구조를 검사한다. */
        Assignment(Box box) throws MediaException {
            if (box == null) {
                end = 0;
                return;
            }
            int version = data.get(box.body);
            int countOffset = box.body + (version == 1 ? 12 : 8);
            require(countOffset, 4, box.end);
            position = countOffset + 4;
            end = box.end;
            if (version > 1 || u32(countOffset) * 8 != end - position) {
                throw corrupt("Invalid CENC sample group assignment");
            }
        }

        /** Returns the next group index or zero for an unassigned suffix. / 다음 그룹 번호 또는 배정되지 않은 뒷부분의 경우 0을 반환한다. */
        long next() throws MediaException {
            if (remaining == 0 && position < end) {
                remaining = u32(position);
                index = u32(position + 4);
                position += 8;
                if (remaining == 0) {
                    throw corrupt("Empty CENC sample group run");
                }
            }
            if (remaining == 0) {
                return 0;
            }
            remaining--;
            return index;
        }

        /** Verifies that all explicit assignments were within the sample count. / 명시한 배정이 표본 수를 넘지 않았는지 검사한다. */
        void finish() throws MediaException {
            if (remaining != 0 || position != end) {
                throw corrupt("CENC sample group exceeds the sample table");
            }
        }
    }

    /** Indexes one sample table or fragment. / 표본 표 또는 조각 하나를 색인한다. */
    void index(Mp4Track track, Auxiliary aux, Descriptions local, int first, long base,
            List<Integer> runStarts) throws MediaException {
        int count = track.sizes.length - first;
        Assignment assignment = new Assignment(aux.groups);
        String scheme = track.protection.scheme;
        AuxReader reader = new AuxReader(aux, scheme, count, base, runStarts);
        if (count != 0) {
            track.encryption = Arrays.copyOf(track.encryption, track.sizes.length);
        }
        // 표본 그룹과 보조 데이터를 같은 순서로 읽으며 표본 표의 각 위치에 연결한다.
        for (int i = 0; i < count; i++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "CENC indexing was interrupted");
            }
            long index = assignment.next();
            Settings sample = track.protection.settings;
            if (index > FRAGMENT_GROUP_BASE) {
                sample = local.get(index - FRAGMENT_GROUP_BASE);
            } else if (index != 0) {
                sample = track.groups.get(index);
            } else if (local.defaultIndex != 0) {
                sample = local.get(local.defaultIndex);
            } else if (track.groups.defaultIndex != 0) {
                sample = track.groups.get(track.groups.defaultIndex);
            }
            track.encryption[first + i] = reader.sample(i, sample, scheme, track.sizes[first + i]);
        }
        reader.finish();
        assignment.finish();
    }

    /** Reads equal-size, explicitly sized or inline auxiliary entries. / 고정 크기, 개별 크기 또는 인라인 보조 항목을 읽는다. */
    private final class AuxReader {
        /** Number of samples that have inline encryption records. / 인라인 암호 레코드가 있는 표본 수. */
        private final int inlineCount;
        /** Whether each inline record includes a subsample count. / 인라인 레코드에 서브샘플 개수가 있는지 여부. */
        private final boolean inlineSubsamples;
        /** Exclusive end of inline records. / 인라인 레코드의 끝. */
        private final int inlineEnd;
        /** Current position within inline or external records. / 인라인 또는 외부 레코드의 현재 위치. */
        private int position;
        /** Default size in bytes, zero if a table provides individual sizes. / 바이트 단위 기본 크기, 개별 크기 표일 때 0. */
        private final int defaultSize;
        /** Position of the explicit size table, or -1 if the associated size box is absent. / 개별 크기 표의 위치 또는 크기 상자가 없을 때 -1. */
        private final int sizeTable;
        /** Absolute auxiliary offsets. / 외부 보조 정보의 절대 위치. */
        private final long[] offsets;
        /** Sample index of each chunk or run's beginning. / 각 청크 또는 런이 시작하는 표본 번호. */
        private final List<Integer> runStarts;
        /** Current chunk or run. / 현재 청크 또는 런. */
        private int run;

        /** Validates metadata and determines how the offsets and lengths are supplied. / 메타데이터를 확인하고 위치와 길이를 공급하는 방식을 판단한다. */
        AuxReader(Auxiliary aux, String scheme, int count, long base, List<Integer> runStarts) throws MediaException {
            this.runStarts = runStarts;
            Box inline = aux.entries;
            if (inline == null) {
                inlineCount = 0;
                inlineSubsamples = false;
                inlineEnd = 0;
            } else {
                require(inline.body, 8, inline.end);
                long flags = u32(inline.body);
                long entries = u32(inline.body + 4);
                if ((flags & ~2L) != 0 || entries != 0 && entries != count) {
                    throw corrupt("Invalid sample encryption box");
                }
                inlineCount = (int) entries;
                inlineSubsamples = (flags & 2) != 0;
                position = inline.body + 8;
                inlineEnd = inline.end;
                if (inlineCount == 0 && position != inlineEnd) {
                    throw corrupt("Unexpected empty sample encryption data");
                }
            }
            Box sizes = auxiliaryBox(aux.sizes, scheme);
            Box saio = auxiliaryBox(aux.offsets, scheme);
            if (sizes == null) {
                defaultSize = 0;
                sizeTable = -1;
            } else {
                int p = auxiliaryBody(sizes);
                require(p, 5, sizes.end);
                defaultSize = data.get(p);
                sizeTable = p + 5;
                if (data.get(sizes.body) != 0 || u32(p + 1) != count
                        || sizes.end - sizeTable != (defaultSize == 0 ? count : 0)) {
                    throw corrupt("Invalid CENC auxiliary size table");
                }
            }
            offsets = offsets(saio, base, runStarts.size());
            if (inlineCount == 0 && (offsets.length != 0 && sizeTable < 0
                    || sizeTable >= 0 && offsets.length == 0 && defaultSize > 0 && count != 0)) {
                throw corrupt("Incomplete CENC auxiliary table");
            }
        }

        /** Reads and checks the entry for one sample. / 표본 하나의 항목을 읽고 검사한다. */
        SampleEncryption sample(int index, Settings sample, String scheme, int size) throws MediaException {
            int length = sizeTable < 0 ? -1 : defaultSize == 0 ? data.get(sizeTable + index) : defaultSize;
            boolean inline = index < inlineCount;
            if (!inline && length > 0 && offsets.length == 0) {
                throw corrupt("Missing CENC auxiliary offset");
            }
            // 연속 보조 정보에는 첫 표본 위치만 있고 청크별 표에는 각 런의 시작 위치가 있다.
            if (offsets.length != 0 && (offsets.length == 1 ? index == 0 : run < offsets.length && index == runStarts.get(run))) {
                int offset = (int) offsets[run++];
                if (inline && offset != position) {
                    throw corrupt("CENC inline and auxiliary offsets disagree");
                }
                position = offset;
            }
            int bound = inline ? inlineEnd : (int) data.length();
            int entryStart = position;
            if (length >= 0) {
                require(position, length, bound);
                bound = position + length;
            }
            if (!inline && length < 0 && sample.ivSize != 0) {
                throw corrupt("Missing per-sample CENC IV");
            }
            byte[] iv = sample.constantIv;
            if (sample.ivSize > 0) {
                require(position, sample.ivSize, bound);
                iv = Bytes.copy(data, position, sample.ivSize);
                position += sample.ivSize;
            }
            int[] extents = WHOLE_SAMPLE;
            if (inline ? inlineSubsamples : length > sample.ivSize) {
                require(position, 2, bound);
                int count = Bytes.be16(data, position);
                position += 2;
                require(position, count * 6, bound);
                extents = new int[count * 2];
                // 각 구간의 평문 길이와 암호문 길이를 표본 크기에 맞는 정수로 읽는다.
                for (int i = 0; i < count; i++) {
                    long encrypted = u32(position + 2);
                    if (encrypted > size) {
                        throw corrupt("CENC protected range exceeds sample size");
                    }
                    extents[2 * i] = Bytes.be16(data, position);
                    extents[2 * i + 1] = (int) encrypted;
                    position += 6;
                }
            }
            if (length >= 0 && position - entryStart != length || !sample.protectedSample && extents.length != 0) {
                throw corrupt("CENC auxiliary entry length or protection flag disagrees");
            }
            return sample.protectedSample ? new SampleEncryption(scheme, sample.keyId, iv,
                    sample.pattern >>> 4, sample.pattern & 15, extents, size) : null;
        }

        /** Checks that the declared auxiliary data was read completely. / 선언한 보조 정보를 끝까지 읽었는지 검사한다. */
        void finish() throws MediaException {
            if (inlineEnd != 0 && inlineEnd != position && inlineCount > 0 || run != offsets.length) {
                throw corrupt("Unused CENC auxiliary encryption data");
            }
        }
    }

    /** Finds a size or offset box of the effective protection scheme. / 해당 보호 방식의 크기 또는 위치 상자를 찾는다. */
    private Box auxiliaryBox(List<Box> candidates, String scheme) throws MediaException {
        Box found = null;
        // 해당 방식의 기본 또는 명시적 유형만 선택한다.
        for (Box box : candidates) {
            int body = auxiliaryBody(box);
            if (body == box.body + 4 || scheme.equals(fourcc(box.body + 4)) && u32(box.body + 8) == 0) {
                found = unique(found, box);
            }
        }
        return found;
    }

    /** Advances past FullBox flags and optional auxiliary type fields. / FullBox 플래그와 선택 보조 유형 필드를 건너뛴다. */
    private int auxiliaryBody(Box box) throws MediaException {
        require(box.body, 4, box.end);
        int flags = (int) u32(box.body) & 0xffffff;
        if (flags > 1) {
            throw corrupt("Invalid CENC auxiliary box flags");
        }
        int length = flags == 1 ? 12 : 4;
        require(box.body, length, box.end);
        return box.body + length;
    }

    /** Reads one absolute auxiliary offset per sample run or region. / 표본 런 또는 연속 범위마다 절대 보조 위치를 읽는다. */
    private long[] offsets(Box box, long base, int runs) throws MediaException {
        if (box == null) {
            return new long[0];
        }
        int p = auxiliaryBody(box);
        require(p, 4, box.end);
        long count = u32(p);
        p += 4;
        int version = data.get(box.body);
        int width = version == 0 ? 4 : 8;
        if (version > 1 || count * width != box.end - p || count != 0 && count != 1 && count != runs) {
            throw corrupt("Invalid CENC auxiliary offset table");
        }
        long[] out = new long[(int) count];
        // 트랙 조각의 보조 위치에는 표본 런과 같은 기준 주소를 적용한다.
        for (int i = 0; i < out.length; i++) {
            long relative = version == 0 ? u32(p) : u64(p);
            if (relative < 0 || base < 0 || relative > data.length() - base) {
                throw corrupt("CENC auxiliary offset exceeds file extent");
            }
            out[i] = base + relative;
            p += width;
        }
        return out;
    }

    /** Rejects a duplicated protection box. / 중복된 보호 상자를 거부한다. */
    private static Box unique(Box old, Box next) throws MediaException {
        if (old != null) {
            throw corrupt("Duplicate CENC box: " + next.type);
        }
        return next;
    }

    /** Checks an extent inside the parent before reading bytes. / 바이트를 읽기 전에 부모 상자 내부 범위를 검사한다. */
    private static void require(int at, int length, int end) throws MediaException {
        if (at < 0 || at > end - length) {
            throw corrupt("Truncated CENC metadata");
        }
    }

    /** Reads a four-character box or scheme code. / 네 글자 상자 또는 보호 방식 코드를 읽는다. */
    private String fourcc(int at) {
        return new String(new char[] {(char) data.get(at), (char) data.get(at + 1),
            (char) data.get(at + 2), (char) data.get(at + 3)});
    }

    /** Reads an unsigned 32-bit network-order value. / 네트워크 순서의 부호 없는 32비트 값을 읽는다. */
    private long u32(int at) {
        return Bytes.be32(data, at);
    }

    /** Reads an unsigned 64-bit offset for subsequent range checking. / 뒤에서 범위를 검사할 부호 없는 64비트 오프셋을 읽는다. */
    private long u64(int at) {
        return u32(at) << 32 | u32(at + 4);
    }

    /** Reports damaged metadata. / 손상된 메타데이터를 알린다. */
    private static MediaException corrupt(String message) {
        return new MediaException(MediaException.Kind.CORRUPT, message);
    }
}
