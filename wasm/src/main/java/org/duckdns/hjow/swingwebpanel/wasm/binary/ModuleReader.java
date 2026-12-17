package org.duckdns.hjow.swingwebpanel.wasm.binary;

import java.util.ArrayList;
import java.util.List;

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
