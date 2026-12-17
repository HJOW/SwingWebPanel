package org.duckdns.hjow.swingwebpanel.wasm.binary;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * Reads the header and the top-level section framing of a WebAssembly binary
 * module (Core §5.5.2–5.5.16). It checks that every known section appears at
 * most once and in the grammar order, that custom sections may appear anywhere
 * any number of times, and that every section payload fits in the input.
 * The payload contents are decoded by the later section readers.
 * <p>
 * WebAssembly 바이너리 모듈의 헤더와 최상위 섹션 경계를 읽는다(Core §5.5.2–5.5.16).
 * 알려진 섹션이 각각 한 번씩 문법 순서로 나오는지, 사용자 정의 섹션은 어디에든
 * 여러 번 나올 수 있는지, 각 섹션 본문이 입력 안에 들어가는지 확인한다.
 * 본문의 내용은 뒤의 섹션 판독기가 해석한다.
 */
public final class ModuleReader {
    /** Section id of a custom section (Core §5.5.1). / 사용자 정의 섹션 번호(Core §5.5.1). */
    public static final int CUSTOM_SECTION = 0;

    /** Grammar order of the non-custom sections; DataCount precedes Code. / 사용자 정의 섹션을 뺀 문법 순서. DataCount 는 Code 앞이다. */
    private static final int[] SECTION_ORDER = { 1, 2, 3, 4, 5, 6, 7, 8, 9, 12, 10, 11 };

    /** Complete module bytes. / 모듈 전체 바이트. */
    private final byte[] bytes;

    /**
     * Creates a reader for one complete module.
     * 모듈 하나를 읽는 판독기를 만든다.
     *
     * @param bytes complete module bytes / 모듈 전체 바이트
     */
    public ModuleReader(byte[] bytes) {
        if (bytes == null) {
            throw new IllegalArgumentException("Module bytes are null");
        }
        this.bytes = bytes;
    }

    /**
     * Reads the header and splits the sections without decoding their contents.
     * Each returned payload is an independent bounded reader, so a section
     * decoder cannot consume the next section's bytes.
     * 헤더를 읽고 내용을 해석하지 않은 채 섹션을 나눈다. 돌려주는 각 본문은 독립된
     * 범위 판독기이므로 한 섹션의 해석기가 다음 섹션의 바이트를 소비할 수 없다.
     *
     * @return sections in file order / 파일 순서의 섹션 목록
     */
    public List<Section> readSections() {
        if (!WasmModuleHeader.hasVersionOne(bytes)) {
            throw new WasmMalformedException("Bad WebAssembly header", 0);
        }
        BinaryReader reader = new BinaryReader(bytes, WasmModuleHeader.LENGTH, bytes.length - WasmModuleHeader.LENGTH);
        List<Section> sections = new ArrayList<Section>();
        int[] lastOrder = { -1 };
        boolean[] seen = new boolean[SECTION_ORDER.length];
        while (reader.hasRemaining()) {
            int id = reader.readU8();
            int size = reader.readU32();
            if (size < 0) {
                throw new WasmMalformedException("Section size overflows", reader.position());
            }
            BinaryReader payload = reader.subReader(size);
            if (id == CUSTOM_SECTION) {
                // 사용자 정의 섹션은 순서와 중복 제약이 없다.
                sections.add(new Section(id, payload));
                continue;
            }
            int order = orderOf(id);
            if (order < 0) {
                throw new WasmMalformedException("Unknown section id " + id, reader.position());
            }
            if (seen[order]) {
                throw new WasmMalformedException("Duplicate section id " + id, reader.position());
            }
            if (order <= lastOrder[0]) {
                throw new WasmMalformedException("Section out of order: " + id, reader.position());
            }
            seen[order] = true;
            lastOrder[0] = order;
            sections.add(new Section(id, payload));
        }
        return sections;
    }

    /**
     * Decodes a type section (Core §5.3.1, §5.5.4) into function types.
     * The vector count is bounded by the remaining bytes before any list is
     * allocated, and the payload must be consumed exactly.
     * <p>
     * 타입 섹션(Core §5.3.1, §5.5.4)을 함수 타입 목록으로 해석한다.
     * 개수는 목록을 할당하기 전에 남은 바이트로 제한하며, 본문은 정확히 소비되어야 한다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return function types in declaration order / 선언 순서의 함수 타입
     */
    public static List<FunctionType> readTypeSection(BinaryReader payload) {
        int count = readBoundedCount(payload, 3);
        List<FunctionType> types = new ArrayList<FunctionType>(count);
        for (int index = 0; index < count; index++) {
            int form = payload.readU8();
            if (form != 0x60) {
                throw new WasmMalformedException("Unknown type form 0x" + Integer.toHexString(form), payload.position() - 1);
            }
            ValueType[] params = readValueTypes(payload);
            ValueType[] results = readValueTypes(payload);
            types.add(new FunctionType(params, results));
        }
        requireConsumed(payload);
        return types;
    }

    /**
     * Reads a value type vector (Core §5.3.2).
     * 값 타입 벡터를 읽는다(Core §5.3.2).
     *
     * @param payload section payload / 섹션 본문
     * @return value types / 값 타입 목록
     */
    private static ValueType[] readValueTypes(BinaryReader payload) {
        int count = readBoundedCount(payload, 1);
        ValueType[] types = new ValueType[count];
        for (int index = 0; index < count; index++) {
            int code = payload.readU8();
            ValueType type = ValueType.forCode(code);
            if (type == null) {
                throw new WasmMalformedException("Unknown value type 0x" + Integer.toHexString(code), payload.position() - 1);
            }
            types[index] = type;
        }
        return types;
    }

    /**
     * Reads a vector count and bounds it by the remaining payload.
     * 벡터 개수를 읽고 남은 본문 크기로 제한한다.
     *
     * @param payload section payload / 섹션 본문
     * @param minimumBytesPerElement minimum encoded size of one element / 원소 하나의 최소 인코딩 크기
     * @return safe element count / 안전한 원소 수
     */
    private static int readBoundedCount(BinaryReader payload, int minimumBytesPerElement) {
        int count = payload.readVectorCount();
        if (count < 0 || count > payload.remaining() / minimumBytesPerElement) {
            throw new WasmMalformedException("Vector length exceeds section", payload.position());
        }
        return count;
    }

    /**
     * Requires that a section payload has no unread bytes.
     * 섹션 본문에 읽지 않은 바이트가 없는지 확인한다.
     *
     * @param payload section payload / 섹션 본문
     */
    private static void requireConsumed(BinaryReader payload) {
        if (payload.hasRemaining()) {
            throw new WasmMalformedException("Trailing bytes in section", payload.position());
        }
    }

    /**
     * Returns the grammar position of a known section id.
     * 알려진 섹션 번호의 문법 위치를 반환한다.
     *
     * @param id section id / 섹션 번호
     * @return position or -1 when unknown / 알 수 없으면 -1
     */
    private static int orderOf(int id) {
        for (int index = 0; index < SECTION_ORDER.length; index++) {
            if (SECTION_ORDER[index] == id) {
                return index;
            }
        }
        return -1;
    }

    /**
     * One framed section: its id and an independent reader over its payload.
     * 경계가 확인된 섹션 하나: 섹션 번호와 본문을 읽는 독립 판독기.
     */
    public static final class Section {
        /** Section id. / 섹션 번호. */
        private final int id;

        /** Bounded payload reader. / 범위가 제한된 본문 판독기. */
        private final BinaryReader payload;

        /**
         * Creates a framed section.
         * 경계가 확인된 섹션을 만든다.
         *
         * @param id section id / 섹션 번호
         * @param payload bounded payload reader / 범위가 제한된 본문 판독기
         */
        Section(int id, BinaryReader payload) {
            this.id = id;
            this.payload = payload;
        }

        /**
         * Returns the section id.
         * 섹션 번호를 반환한다.
         *
         * @return section id / 섹션 번호
         */
        public int getId() {
            return id;
        }

        /**
         * Returns the bounded payload reader.
         * 범위가 제한된 본문 판독기를 반환한다.
         *
         * @return payload reader / 본문 판독기
         */
        public BinaryReader getPayload() {
            return payload;
        }
    }
}
