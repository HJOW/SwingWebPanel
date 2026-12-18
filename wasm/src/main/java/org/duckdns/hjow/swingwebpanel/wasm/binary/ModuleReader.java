package org.duckdns.hjow.swingwebpanel.wasm.binary;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.CustomSection;
import org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.Export;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionBody;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Global;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;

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
        // 남은 바이트가 없을 때까지 섹션을 차례로 읽는다.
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
     * Decodes the complete module: header, every section and the cross-section
     * consistency rules of Core §5.5.16 (function/code counts and data count
     * against data segments).
     * 전체 모듈을 해석한다: 헤더, 모든 섹션, 그리고 Core §5.5.16의 섹션 간 일치 규칙
     * (함수·코드 개수, 데이터 개수와 실제 데이터 세그먼트).
     *
     * @return decoded module before validation / 검증 전의 해석한 모듈
     */
    public WasmModule readModule() {
        List<FunctionType> types = new ArrayList<FunctionType>();
        List<Import> imports = new ArrayList<Import>();
        int[] functions = new int[0];
        List<TableType> tables = new ArrayList<TableType>();
        List<MemoryType> memories = new ArrayList<MemoryType>();
        List<Global> globals = new ArrayList<Global>();
        List<Export> exports = new ArrayList<Export>();
        int start = -1;
        List<ElementSegment> elements = new ArrayList<ElementSegment>();
        List<FunctionBody> codes = new ArrayList<FunctionBody>();
        List<DataSegment> data = new ArrayList<DataSegment>();
        int dataCount = -1;
        List<CustomSection> customSections = new ArrayList<CustomSection>();
        List<Section> sections = readSections();
        // 모은 섹션을 순서대로 해석한다.
        for (int index = 0; index < sections.size(); index++) {
            Section section = sections.get(index);
            BinaryReader payload = section.getPayload();
            switch (section.getId()) {
            case 0:
                customSections.add(new CustomSection(payload.readName(), payload.readBytes(payload.remaining())));
                break;
            case 1:
                types = readTypeSection(payload);
                break;
            case 2:
                imports = readImportSection(payload);
                break;
            case 3:
                functions = readFunctionSection(payload);
                break;
            case 4:
                tables = readTableSection(payload);
                break;
            case 5:
                memories = readMemorySection(payload);
                break;
            case 6:
                globals = readGlobalSection(payload);
                break;
            case 7:
                exports = readExportSection(payload);
                break;
            case 8:
                start = readStartSection(payload);
                break;
            case 9:
                elements = readElementSection(payload);
                break;
            case 12:
                dataCount = readDataCountSection(payload);
                break;
            case 10:
                codes = readCodeSection(payload);
                break;
            case 11:
                data = readDataSection(payload);
                break;
            default:
                throw new WasmMalformedException("Unknown section id " + section.getId());
            }
        }
        checkFunctionBodyCount(functions, codes);
        if (dataCount == -1) {
            // memory.init/data.drop 은 데이터 개수 섹션을 요구한다.
            for (int index = 0; index < codes.size(); index++) {
                List<Instruction> body = codes.get(index).getInstructions();
                // 함수 본문의 명령에서 데이터 인덱스 사용을 찾는다.
                for (int item = 0; item < body.size(); item++) {
                    Instruction instruction = body.get(item);
                    if (instruction.getOpcode() == Instruction.PREFIX_FC
                            && (instruction.getSubOpcode() == 8 || instruction.getSubOpcode() == 9)) {
                        throw new WasmMalformedException("data count section required");
                    }
                }
            }
        }
        if (dataCount != -1 && dataCount != data.size()) {
            throw new WasmMalformedException("Data count and data section length mismatch");
        }
        return new WasmModule(types, imports, functions, tables, memories, globals,
                exports, start, elements, codes, data, dataCount, customSections);
    }

    /**
     * Decodes a global section (Core §5.5.9): each entry is a global type and a
     * constant initialization expression.
     * 전역 섹션(Core §5.5.9)을 해석한다: 각 항목은 전역 타입과 상수 초기화 식이다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return globals in declaration order / 선언 순서의 전역 목록
     */
    public static List<Global> readGlobalSection(BinaryReader payload) {
        // 전역 하나는 타입·가변성·최소 end 세 바이트다.
        int count = readBoundedCount(payload, 3);
        List<Global> globals = new ArrayList<Global>(count);
        // 전역의 타입과 초기식을 읽는다.
        for (int index = 0; index < count; index++) {
            GlobalType type = readGlobalType(payload);
            globals.add(new Global(type, InstructionReader.readExpression(payload)));
        }
        requireConsumed(payload);
        return globals;
    }

    /**
     * Decodes an element section (Core §5.5.12) for flags 0–7.
     * 요소 섹션(Core §5.5.12)을 flags 0–7 에 대해 해석한다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return element segments in declaration order / 선언 순서의 요소 세그먼트
     */
    public static List<ElementSegment> readElementSection(BinaryReader payload) {
        int count = readBoundedCount(payload, 3);
        List<ElementSegment> segments = new ArrayList<ElementSegment>(count);
        // 요소 세그먼트를 플래그 형식에 따라 읽는다.
        for (int index = 0; index < count; index++) {
            int flags = payload.readU32();
            if (flags < 0 || flags > 7) {
                throw new WasmMalformedException("Unknown element segment flags " + flags, payload.position());
            }
            if (flags == 0) {
                List<Instruction> offset = InstructionReader.readExpression(payload);
                segments.add(new ElementSegment(flags, ElementSegment.ACTIVE, 0, offset, ValueType.FUNCREF,
                        readFunctionIndexVector(payload), null));
            } else if (flags == 1 || flags == 3) {
                ValueType type = readElementKind(payload);
                int mode = flags == 1 ? ElementSegment.PASSIVE : ElementSegment.DECLARATIVE;
                segments.add(new ElementSegment(flags, mode, -1, null, type,
                        readFunctionIndexVector(payload), null));
            } else if (flags == 2) {
                int table = payload.readU32();
                List<Instruction> offset = InstructionReader.readExpression(payload);
                ValueType type = readElementKind(payload);
                segments.add(new ElementSegment(flags, ElementSegment.ACTIVE, table, offset, type,
                        readFunctionIndexVector(payload), null));
            } else if (flags == 4) {
                List<Instruction> offset = InstructionReader.readExpression(payload);
                segments.add(new ElementSegment(flags, ElementSegment.ACTIVE, 0, offset, ValueType.FUNCREF,
                        null, readExpressionVector(payload)));
            } else if (flags == 5 || flags == 7) {
                ValueType type = readReferenceType(payload);
                int mode = flags == 5 ? ElementSegment.PASSIVE : ElementSegment.DECLARATIVE;
                segments.add(new ElementSegment(flags, mode, -1, null, type,
                        null, readExpressionVector(payload)));
            } else {
                int table = payload.readU32();
                List<Instruction> offset = InstructionReader.readExpression(payload);
                ValueType type = readReferenceType(payload);
                segments.add(new ElementSegment(flags, ElementSegment.ACTIVE, table, offset, type,
                        null, readExpressionVector(payload)));
            }
        }
        requireConsumed(payload);
        return segments;
    }

    /**
     * Decodes a data section (Core §5.5.14) for modes 0, 1 and 2.
     * 데이터 섹션(Core §5.5.14)을 모드 0·1·2 에 대해 해석한다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return data segments in declaration order / 선언 순서의 데이터 세그먼트
     */
    public static List<DataSegment> readDataSection(BinaryReader payload) {
        // 수동 세그먼트는 flags 와 길이 두 바이트로 최소다.
        int count = readBoundedCount(payload, 2);
        List<DataSegment> segments = new ArrayList<DataSegment>(count);
        // 데이터 세그먼트를 플래그 형식에 따라 읽는다.
        for (int index = 0; index < count; index++) {
            int flags = payload.readU32();
            if (flags == 0) {
                List<Instruction> offset = InstructionReader.readExpression(payload);
                segments.add(new DataSegment(DataSegment.ACTIVE, 0, offset, readByteVector(payload)));
            } else if (flags == 1) {
                segments.add(new DataSegment(DataSegment.PASSIVE, -1, null, readByteVector(payload)));
            } else if (flags == 2) {
                int memory = payload.readU32();
                List<Instruction> offset = InstructionReader.readExpression(payload);
                segments.add(new DataSegment(DataSegment.ACTIVE, memory, offset, readByteVector(payload)));
            } else {
                throw new WasmMalformedException("Unknown data segment flags " + flags, payload.position());
            }
        }
        requireConsumed(payload);
        return segments;
    }

    /**
     * Decodes a data count section (Core §5.5.15).
     * 데이터 개수 섹션(Core §5.5.15)을 해석한다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return declared data segment count / 선언된 데이터 세그먼트 수
     */
    public static int readDataCountSection(BinaryReader payload) {
        int count = payload.readU32();
        requireConsumed(payload);
        return count;
    }

    /**
     * Reads an elemkind byte (Core §5.5.12), which must be 0x00 (funcref).
     * elemkind 바이트(Core §5.5.12)를 읽는다. 0x00(funcref)이어야 한다.
     *
     * @param payload section payload / 섹션 본문
     * @return funcref
     */
    private static ValueType readElementKind(BinaryReader payload) {
        int kind = payload.readU8();
        if (kind != 0) {
            throw new WasmMalformedException("Unknown elemkind " + kind, payload.position() - 1);
        }
        return ValueType.FUNCREF;
    }

    /**
     * Reads a vector of function indices.
     * 함수 인덱스 벡터를 읽는다.
     *
     * @param payload section payload / 섹션 본문
     * @return function indices / 함수 인덱스 배열
     */
    private static int[] readFunctionIndexVector(BinaryReader payload) {
        int count = readBoundedCount(payload, 1);
        int[] indices = new int[count];
        // 함수 인덱스 목록을 읽는다.
        for (int index = 0; index < count; index++) {
            indices[index] = payload.readU32();
        }
        return indices;
    }

    /**
     * Reads a vector of constant expressions.
     * 상수 식 벡터를 읽는다.
     *
     * @param payload section payload / 섹션 본문
     * @return expressions / 식 목록
     */
    private static List<Instruction[]> readExpressionVector(BinaryReader payload) {
        int count = readBoundedCount(payload, 1);
        List<Instruction[]> expressions = new ArrayList<Instruction[]>(count);
        // 요소의 상수식을 차례로 읽는다.
        for (int index = 0; index < count; index++) {
            List<Instruction> expression = InstructionReader.readExpression(payload);
            expressions.add(expression.toArray(new Instruction[expression.size()]));
        }
        return expressions;
    }

    /**
     * Reads a vector of bytes with an explicit length.
     * 길이가 명시된 바이트 벡터를 읽는다.
     *
     * @param payload section payload / 섹션 본문
     * @return copied bytes / 복사한 바이트
     */
    private static byte[] readByteVector(BinaryReader payload) {
        int length = payload.readU32();
        if (length < 0 || length > payload.remaining()) {
            throw new WasmMalformedException("Byte vector length exceeds section", payload.position());
        }
        return payload.readBytes(length);
    }

    /**
     * Decodes an export section (Core §5.5.10) preserving declaration order.
     * Duplicate names are rejected later by validation; this reader keeps every
     * entry.
     * 내보내기 섹션(Core §5.5.10)을 선언 순서대로 해석한다. 이름 중복은 뒤의 검증
     * 단계에서 거부하며, 이 판독기는 모든 항목을 보존한다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return exports in declaration order / 선언 순서의 내보내기 목록
     */
    public static List<Export> readExportSection(BinaryReader payload) {
        int count = readBoundedCount(payload, 3);
        List<Export> exports = new ArrayList<Export>(count);
        // 내보내기 이름과 대상을 읽고 중복을 검사한다.
        for (int index = 0; index < count; index++) {
            String name = payload.readName();
            int kind = payload.readU8();
            if (kind > Export.GLOBAL) {
                throw new WasmMalformedException("Unknown export kind " + kind, payload.position() - 1);
            }
            exports.add(new Export(name, kind, payload.readU32()));
        }
        requireConsumed(payload);
        return exports;
    }

    /**
     * Decodes a start section (Core §5.5.11): the index of the start function.
     * 시작 섹션(Core §5.5.11)을 해석한다: 시작 함수의 인덱스다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return start function index / 시작 함수 인덱스
     */
    public static int readStartSection(BinaryReader payload) {
        int functionIndex = payload.readU32();
        requireConsumed(payload);
        return functionIndex;
    }

    /**
     * Decodes a table section (Core §5.5.7): a vector of table types.
     * 테이블 섹션(Core §5.5.7)을 해석한다: 테이블 타입 벡터다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return table types / 테이블 타입 목록
     */
    public static List<TableType> readTableSection(BinaryReader payload) {
        int count = readBoundedCount(payload, 3);
        List<TableType> tables = new ArrayList<TableType>(count);
        // 테이블 타입을 차례로 읽는다.
        for (int index = 0; index < count; index++) {
            tables.add(readTableType(payload));
        }
        requireConsumed(payload);
        return tables;
    }

    /**
     * Decodes a memory section (Core §5.5.8): a vector of memory types.
     * 메모리 섹션(Core §5.5.8)을 해석한다: 메모리 타입 벡터다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return memory types / 메모리 타입 목록
     */
    public static List<MemoryType> readMemorySection(BinaryReader payload) {
        int count = readBoundedCount(payload, 2);
        List<MemoryType> memories = new ArrayList<MemoryType>(count);
        // 메모리 타입을 차례로 읽는다.
        for (int index = 0; index < count; index++) {
            memories.add(readMemoryType(payload));
        }
        requireConsumed(payload);
        return memories;
    }

    /**
     * Decodes a function section (Core §5.5.6): type indices of defined functions.
     * 함수 섹션(Core §5.5.6)을 해석한다: 정의된 함수의 타입 인덱스 목록이다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return type indices / 타입 인덱스 배열
     */
    public static int[] readFunctionSection(BinaryReader payload) {
        int count = readBoundedCount(payload, 1);
        int[] typeIndices = new int[count];
        // 함수마다 타입 인덱스를 읽는다.
        for (int index = 0; index < count; index++) {
            typeIndices[index] = payload.readU32();
        }
        requireConsumed(payload);
        return typeIndices;
    }

    /**
     * Decodes a code section (Core §5.5.13): each entry is a size-bounded body
     * with local groups and a raw expression. The local total is accumulated in
     * a long so a declared count near 2^32 cannot wrap a Java int.
     * 코드 섹션(Core §5.5.13)을 해석한다: 각 항목은 크기로 제한된 몸체이며 지역 변수
     * 그룹과 원시 식을 담는다. 지역 변수 합계는 long 으로 누적하여 2^32 근처의 선언된
     * 개수가 Java int 를 넘치지 않게 한다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return function bodies in declaration order / 선언 순서의 함수 몸체
     */
    public static List<FunctionBody> readCodeSection(BinaryReader payload) {
        int count = readBoundedCount(payload, 2);
        List<FunctionBody> bodies = new ArrayList<FunctionBody>(count);
        // 코드 항목마다 선언 크기와 본문을 읽는다.
        for (int index = 0; index < count; index++) {
            int size = payload.readU32();
            if (size < 0) {
                throw new WasmMalformedException("Function body size overflows", payload.position());
            }
            BinaryReader body = payload.subReader(size);
            int groups = readBoundedCount(body, 2);
            int[] groupCounts = new int[groups];
            ValueType[] groupTypes = new ValueType[groups];
            long localTotal = 0;
            // 지역 변수 묶음의 개수와 타입을 읽는다.
            for (int group = 0; group < groups; group++) {
                groupCounts[group] = body.readU32();
                groupTypes[group] = readValueType(body);
                localTotal += groupCounts[group] & 0xffffffffL;
                if (localTotal > Integer.MAX_VALUE) {
                    throw new WasmMalformedException("Too many locals", body.position());
                }
            }
            List<Instruction> instructions = InstructionReader.readExpression(body);
            if (body.hasRemaining()) {
                throw new WasmMalformedException("Trailing bytes in function body", body.position());
            }
            bodies.add(new FunctionBody(groupCounts, groupTypes, (int) localTotal, instructions, size));
        }
        requireConsumed(payload);
        return bodies;
    }

    /**
     * Checks that the function and code sections declare the same number of
     * definitions (Core §5.5.16).
     * 함수 섹션과 코드 섹션이 같은 수의 정의를 선언하는지 확인한다(Core §5.5.16).
     *
     * @param functionTypeIndices function section result / 함수 섹션 결과
     * @param bodies code section result / 코드 섹션 결과
     */
    public static void checkFunctionBodyCount(int[] functionTypeIndices, List<FunctionBody> bodies) {
        if (functionTypeIndices.length != bodies.size()) {
            throw new WasmMalformedException("Function and code section length mismatch");
        }
    }

    /**
     * Decodes an import section (Core §5.3.7–10, §5.5.5) preserving declaration
     * order across the four kinds.
     * <p>
     * 가져오기 섹션(Core §5.3.7–10, §5.5.5)을 네 종류가 섞인 선언 순서대로 해석한다.
     *
     * @param payload bounded section payload / 범위가 제한된 섹션 본문
     * @return imports in declaration order / 선언 순서의 가져오기 목록
     */
    public static List<Import> readImportSection(BinaryReader payload) {
        int count = readBoundedCount(payload, 4);
        List<Import> imports = new ArrayList<Import>(count);
        // 가져오기 항목의 이름과 설명을 읽는다.
        for (int index = 0; index < count; index++) {
            String module = payload.readName();
            String name = payload.readName();
            int kind = payload.readU8();
            if (kind == Import.FUNCTION) {
                imports.add(Import.function(module, name, payload.readU32()));
            } else if (kind == Import.TABLE) {
                imports.add(Import.table(module, name, readTableType(payload)));
            } else if (kind == Import.MEMORY) {
                imports.add(Import.memory(module, name, readMemoryType(payload)));
            } else if (kind == Import.GLOBAL) {
                imports.add(Import.global(module, name, readGlobalType(payload)));
            } else {
                throw new WasmMalformedException("Unknown import kind " + kind, payload.position() - 1);
            }
        }
        requireConsumed(payload);
        return imports;
    }

    /**
     * Reads limits (Core §5.3.6): a flags byte and one or two u32 sizes.
     * Only flags 0 (minimum only) and 1 (minimum and maximum) exist in this
     * version; shared and 64-bit flags belong to later proposals.
     * 한도를 읽는다(Core §5.3.6): 플래그 바이트와 하나 또는 두 개의 u32 크기다.
     * 이 판본에는 플래그 0(최솟값만)과 1(최솟값·최댓값)만 있으며, 공유·64비트
     * 플래그는 뒤의 제안에 속한다.
     *
     * @param payload section payload / 섹션 본문
     * @return decoded limits / 해석한 한도
     */
    public static Limits readLimits(BinaryReader payload) {
        int flags = payload.readU8();
        if (flags == 0) {
            return new Limits(payload.readU32(), -1, false);
        }
        if (flags == 1) {
            int min = payload.readU32();
            int max = payload.readU32();
            return new Limits(min, max, true);
        }
        throw new WasmMalformedException("Unknown limits flags " + flags, payload.position() - 1);
    }

    /**
     * Reads a table type (Core §5.3.7): a reference type and limits.
     * 테이블 타입을 읽는다(Core §5.3.7): 참조 타입과 한도다.
     *
     * @param payload section payload / 섹션 본문
     * @return table type / 테이블 타입
     */
    public static TableType readTableType(BinaryReader payload) {
        ValueType element = readReferenceType(payload);
        return new TableType(element, readLimits(payload));
    }

    /**
     * Reads a memory type (Core §5.3.8): limits in pages.
     * 메모리 타입을 읽는다(Core §5.3.8): 페이지 단위 한도다.
     *
     * @param payload section payload / 섹션 본문
     * @return memory type / 메모리 타입
     */
    public static MemoryType readMemoryType(BinaryReader payload) {
        return new MemoryType(readLimits(payload));
    }

    /**
     * Reads a global type (Core §5.3.9): a value type and a mutability byte.
     * 전역 타입을 읽는다(Core §5.3.9): 값 타입과 가변성 바이트다.
     *
     * @param payload section payload / 섹션 본문
     * @return global type / 전역 타입
     */
    public static GlobalType readGlobalType(BinaryReader payload) {
        ValueType type = readValueType(payload);
        int mutability = payload.readU8();
        if (mutability > 1) {
            throw new WasmMalformedException("Unknown mutability " + mutability, payload.position() - 1);
        }
        return new GlobalType(type, mutability == 1);
    }

    /**
     * Reads a reference type (Core §5.3.5): funcref or externref.
     * 참조 타입을 읽는다(Core §5.3.5): funcref 또는 externref.
     *
     * @param payload section payload / 섹션 본문
     * @return reference value type / 참조 값 타입
     */
    public static ValueType readReferenceType(BinaryReader payload) {
        ValueType type = readValueType(payload);
        if (!type.isReference()) {
            throw new WasmMalformedException("Expected a reference type: " + type, payload.position() - 1);
        }
        return type;
    }

    /**
     * Reads one value type (Core §5.3.2).
     * 값 타입 하나를 읽는다(Core §5.3.2).
     *
     * @param payload section payload / 섹션 본문
     * @return value type / 값 타입
     */
    public static ValueType readValueType(BinaryReader payload) {
        int code = payload.readU8();
        ValueType type = ValueType.forCode(code);
        if (type == null) {
            throw new WasmMalformedException("Unknown value type 0x" + Integer.toHexString(code), payload.position() - 1);
        }
        return type;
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
        // 함수 타입을 형식 바이트와 함께 읽는다.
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
        // 타입 벡터의 값 타입을 읽는다.
        for (int index = 0; index < count; index++) {
            types[index] = readValueType(payload);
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
        // 섹션 ID 의 규정 순서를 찾는다.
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
