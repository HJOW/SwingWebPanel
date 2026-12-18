package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.wasm.binary.BinaryReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.InstructionReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.ModuleReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.WasmMalformedException;
import org.duckdns.hjow.swingwebpanel.wasm.binary.WasmModuleHeader;
import org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.Export;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionBody;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Global;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;

import java.util.List;

/**
 * Runs the WebAssembly module's self-contained unit tests under JRE 6.
 * Each check throws {@link AssertionError}; the JVM exit code is the result.
 * <p>
 * JRE 6 에서 WebAssembly 모듈의 자체 단위 시험을 실행한다.
 * 각 검사는 {@link AssertionError} 를 던지며 JVM 종료 코드가 결과가 된다.
 */
public final class WasmSelfTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmSelfTest() {
    }

    /**
     * Runs every registered check.
     * Every registered check runs. Any failure aborts with AssertionError.
     * <p>
     * 등록된 모든 검사를 실행한다.
     * 검사가 실패하면 AssertionError 로 중단한다.
     *
     * @param args unused command arguments / 사용하지 않는 명령행 인수
     */
    public static void main(String[] args) {
        checkSampleModules();
        checkBinaryReaderRanges();
        checkUnsignedLeb128();
        checkSignedLeb128();
        checkFloatBits();
        checkNamesAndVectors();
        checkModuleFraming();
        checkTypeSection();
        checkImportSection();
        checkFunctionAndCodeSections();
        checkTableAndMemorySections();
        checkExportAndStartSections();
        checkInstructionBlocks();
        checkInstructionImmediates();
        checkSimdImmediates();
        checkGlobalElementDataSections();
        checkFullModule();
        WasmValidationTest.run();
        WasmRuntimeTest.run();
        WasmScalarOpsTest.run();
        WasmSimdTest.run();
        WasmInstantiationTest.run();
        System.out.println("Wasm self tests OK");
    }

    /** Checks bounded ranges, exact ends and overrun without consumption. / 범위 제한, 정확한 끝, 소비 없는 초과를 확인한다. */
    static void checkBinaryReaderRanges() {
        byte[] bytes = { 1, 2, 3, 4, 5, 6 };
        BinaryReader reader = new BinaryReader(bytes);
        if (reader.position() != 0 || reader.remaining() != 6 || !reader.hasRemaining()) {
            throw new AssertionError("Initial reader state");
        }
        // 자식 범위를 읽어도 부모 커서는 자식 범위 끝으로만 이동한다.
        BinaryReader child = reader.subReader(2);
        if (child.readU8() != 1 || child.readU8() != 2 || child.hasRemaining()) {
            throw new AssertionError("Child content");
        }
        if (reader.position() != 2 || reader.readU8() != 3) {
            throw new AssertionError("Parent cursor after child");
        }
        // 자식에 남은 바이트가 있어도 부모의 다음 읽기에는 영향이 없다.
        BinaryReader partial = reader.subReader(2);
        if (partial.readU8() != 4) {
            throw new AssertionError("Partial child content");
        }
        if (reader.readU8() != 6) {
            throw new AssertionError("Parent after partial child");
        }
        // 정확히 끝까지 읽은 뒤의 추가 읽기는 실패해야 한다.
        BinaryReader last = reader.subReader(0);
        if (last.hasRemaining() || last.remaining() != 0) {
            throw new AssertionError("Empty child range");
        }
        expectMalformed(reader);
        // 범위를 넘는 요청은 위치를 바꾸지 않고 실패한다.
        int before = reader.position();
        try {
            reader.subReader(1);
            throw new AssertionError("Overrun accepted");
        } catch (WasmMalformedException expected) {
            if (reader.position() != before) {
                throw new AssertionError("Overrun moved the cursor");
            }
        }
        byte[] empty = new byte[0];
        BinaryReader emptyReader = new BinaryReader(empty);
        expectMalformed(emptyReader);
    }

    /** Asserts that reading from an exhausted reader fails. / 다 읽은 판독기의 읽기가 실패하는지 확인한다. */
    private static void expectMalformed(BinaryReader reader) {
        try {
            reader.readU8();
            throw new AssertionError("Read past end accepted");
        } catch (WasmMalformedException expected) {
            if (expected.getOffset() != reader.position()) {
                throw new AssertionError("Wrong failure offset");
            }
        }
    }

    /** Checks unsigned LEB128 values, padding and malformed encodings. / unsigned LEB128 의 값, 패딩, 잘못된 인코딩을 확인한다. */
    static void checkUnsignedLeb128() {
        expectU32(new byte[] { 0 }, 0);
        expectU32(new byte[] { 127 }, 127);
        expectU32(new byte[] { (byte) 0x80, 1 }, 128);
        expectU32(new byte[] { (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x0f }, -1);
        // 최대 길이의 0 패딩은 허용된다.
        expectU32(new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0 }, 0);
        expectU32(new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x08 }, Integer.MIN_VALUE);
        // 여섯째 바이트, 다섯째 바이트의 남는 비트, 잘린 계속 비트는 실패한다.
        expectBadU32(new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0 });
        expectBadU32(new byte[] { (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x1f });
        expectBadU32(new byte[] { (byte) 0x80 });
        expectBadU32(new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80 });
    }

    /** Reads one u32 and compares its raw bits. / u32 하나를 읽어 원시 비트를 비교한다. */
    private static void expectU32(byte[] bytes, int expected) {
        BinaryReader reader = new BinaryReader(bytes);
        int actual = reader.readU32();
        if (actual != expected || reader.hasRemaining()) {
            throw new AssertionError("u32 " + actual + " expected " + expected);
        }
    }

    /** Asserts that a u32 encoding is rejected. / u32 인코딩이 거부되는지 확인한다. */
    private static void expectBadU32(byte[] bytes) {
        try {
            new BinaryReader(bytes).readU32();
            throw new AssertionError("Bad u32 accepted: " + bytes.length + " bytes");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks signed LEB128 sign extension, boundaries and malformed encodings. / signed LEB128 의 부호 확장, 경계, 잘못된 인코딩을 확인한다. */
    static void checkSignedLeb128() {
        expectS32(new byte[] { 0 }, 0);
        expectS32(new byte[] { 0x7f }, -1);
        expectS32(new byte[] { 0x3f }, 63);
        expectS32(new byte[] { 0x40 }, -64);
        expectS32(new byte[] { (byte) 0xc0, 0 }, 64);
        expectS32(new byte[] { (byte) 0xbf, 0x7f }, -65);
        expectS32(new byte[] { (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x07 }, Integer.MAX_VALUE);
        expectS32(new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x78 }, Integer.MIN_VALUE);
        // 최대 길이에서 부호 확장 패딩은 허용된다.
        expectS32(new byte[] { (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x7f }, -1);
        expectBadS32(new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x70 });
        expectBadS32(new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0 });
        expectBadS32(new byte[] { (byte) 0x80 });

        expectS64(new byte[] { 0x7f }, -1L);
        expectS64(new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x7f }, Long.MIN_VALUE);
        expectS64(new byte[] { (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x00 }, Long.MAX_VALUE);
        expectBadS64(new byte[] { (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x01 });

        // s33 은 양수 타입 인덱스 2^32-1 을 int 로 자르지 않는다.
        expectS33(new byte[] { (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x0f }, 4294967295L);
        expectS33(new byte[] { 0x7f }, -1L);
        expectS33(new byte[] { 0 }, 0L);
        expectBadS33(new byte[] { (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x1f });
    }

    /** Reads one s32 and compares it. / s32 하나를 읽어 비교한다. */
    private static void expectS32(byte[] bytes, int expected) {
        int actual = new BinaryReader(bytes).readS32();
        if (actual != expected) {
            throw new AssertionError("s32 " + actual + " expected " + expected);
        }
    }

    /** Reads one s64 and compares it. / s64 하나를 읽어 비교한다. */
    private static void expectS64(byte[] bytes, long expected) {
        long actual = new BinaryReader(bytes).readS64();
        if (actual != expected) {
            throw new AssertionError("s64 " + actual + " expected " + expected);
        }
    }

    /** Reads one s33 and compares it. / s33 하나를 읽어 비교한다. */
    private static void expectS33(byte[] bytes, long expected) {
        long actual = new BinaryReader(bytes).readS33();
        if (actual != expected) {
            throw new AssertionError("s33 " + actual + " expected " + expected);
        }
    }

    /** Asserts that an s32 encoding is rejected. / s32 인코딩이 거부되는지 확인한다. */
    private static void expectBadS32(byte[] bytes) {
        try {
            new BinaryReader(bytes).readS32();
            throw new AssertionError("Bad s32 accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Asserts that an s64 encoding is rejected. / s64 인코딩이 거부되는지 확인한다. */
    private static void expectBadS64(byte[] bytes) {
        try {
            new BinaryReader(bytes).readS64();
            throw new AssertionError("Bad s64 accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Asserts that an s33 encoding is rejected. / s33 인코딩이 거부되는지 확인한다. */
    private static void expectBadS33(byte[] bytes) {
        try {
            new BinaryReader(bytes).readS33();
            throw new AssertionError("Bad s33 accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks raw little-endian float bits and short input. / 리틀 엔디언 float 원시 비트와 짧은 입력을 확인한다. */
    static void checkFloatBits() {
        expectF32(new byte[] { 0, 0, (byte) 0x80, 0x3f }, Float.floatToRawIntBits(1.0f));
        expectF32(new byte[] { 0, 0, 0, (byte) 0x80 }, Float.floatToRawIntBits(-0.0f));
        expectF32(new byte[] { 0, 0, (byte) 0x80, 0x7f }, Float.floatToRawIntBits(Float.POSITIVE_INFINITY));
        // NaN 페이로드는 변환하지 않고 그대로 보존되어야 한다.
        expectF32(new byte[] { 1, 0, (byte) 0xc0, 0x7f }, 0x7fc00001);
        expectF64(new byte[] { 0, 0, 0, 0, 0, 0, (byte) 0xf0, 0x3f }, Double.doubleToRawLongBits(1.0d));
        expectF64(new byte[] { 0, 0, 0, 0, 0, 0, 0, (byte) 0x80 }, Double.doubleToRawLongBits(-0.0d));
        expectF64(new byte[] { 1, 0, 0, 0, 0, 0, (byte) 0xf8, 0x7f }, 0x7ff8000000000001L);
        expectShortF32(new byte[] { 0, 0, 0 });
        expectShortF64(new byte[] { 0, 0, 0, 0, 0, 0, 0 });
    }

    /** Reads f32 bits and compares them. / f32 비트를 읽어 비교한다. */
    private static void expectF32(byte[] bytes, int expected) {
        int actual = new BinaryReader(bytes).readF32Bits();
        if (actual != expected) {
            throw new AssertionError("f32 bits " + Integer.toHexString(actual) + " expected " + Integer.toHexString(expected));
        }
    }

    /** Reads f64 bits and compares them. / f64 비트를 읽어 비교한다. */
    private static void expectF64(byte[] bytes, long expected) {
        long actual = new BinaryReader(bytes).readF64Bits();
        if (actual != expected) {
            throw new AssertionError("f64 bits " + Long.toHexString(actual) + " expected " + Long.toHexString(expected));
        }
    }

    /** Asserts that a short f32 input is rejected. / 짧은 f32 입력이 거부되는지 확인한다. */
    private static void expectShortF32(byte[] bytes) {
        try {
            new BinaryReader(bytes).readF32Bits();
            throw new AssertionError("Short f32 accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Asserts that a short f64 input is rejected. / 짧은 f64 입력이 거부되는지 확인한다. */
    private static void expectShortF64(byte[] bytes) {
        try {
            new BinaryReader(bytes).readF64Bits();
            throw new AssertionError("Short f64 accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks vector counts and strict UTF-8 names. / 벡터 개수와 엄격한 UTF-8 이름을 확인한다. */
    static void checkNamesAndVectors() {
        if (new BinaryReader(new byte[] { 3 }).readVectorCount() != 3) {
            throw new AssertionError("Vector count");
        }
        expectName(new byte[] { 0 }, "");
        expectName(new byte[] { 5, 'h', 'e', 'l', 'l', 'o' }, "hello");
        // "한글"의 UTF-8 바이트
        expectName(new byte[] { 6, (byte) 0xed, (byte) 0x95, (byte) 0x9c, (byte) 0xea, (byte) 0xb8, (byte) 0x80 }, "\ud55c\uae00");
        // 보조 평면 U+1F600
        expectName(new byte[] { 4, (byte) 0xf0, (byte) 0x9f, (byte) 0x98, (byte) 0x80 }, new String(Character.toChars(0x1f600)));
        // 과잉 인코딩, 서로게이트, 잘린 시퀀스, 입력보다 큰 길이, 잘못된 선두 바이트
        expectBadName(new byte[] { 2, (byte) 0xc0, (byte) 0x80 });
        expectBadName(new byte[] { 3, (byte) 0xed, (byte) 0xa0, (byte) 0x80 });
        expectBadName(new byte[] { 2, (byte) 0xe2, (byte) 0x82 });
        expectBadName(new byte[] { 5, 'a' });
        expectBadName(new byte[] { 1, (byte) 0xff });
    }

    /** Reads one name and compares it. / 이름 하나를 읽어 비교한다. */
    private static void expectName(byte[] bytes, String expected) {
        String actual = new BinaryReader(bytes).readName();
        if (!expected.equals(actual)) {
            throw new AssertionError("Name '" + actual + "' expected '" + expected + "'");
        }
    }

    /** Asserts that a name encoding is rejected. / 이름 인코딩이 거부되는지 확인한다. */
    private static void expectBadName(byte[] bytes) {
        try {
            new BinaryReader(bytes).readName();
            throw new AssertionError("Bad name accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks complete module assembly, cross-section counts and custom sections. / 완전한 모듈 조립, 섹션 간 개수, 사용자 정의 섹션을 확인한다. */
    static void checkFullModule() {
        WasmModule simple = new ModuleReader(WasmSampleModules.CONST42_EXPORT_MODULE).readModule();
        if (simple.getTypes().size() != 1 || simple.getFunctions().length != 1
                || simple.getExports().size() != 1 || !"answer".equals(simple.getExports().get(0).getName())
                || simple.getCodes().size() != 1 || simple.getCodes().get(0).getInstructions().size() != 2) {
            throw new AssertionError("Simple module assembly");
        }
        byte[] complete = concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 4, 1, 0x60, 0, 0 },
                new byte[] { 3, 2, 1, 0 },
                new byte[] { 4, 4, 1, 0x70, 0, 1 },
                new byte[] { 5, 3, 1, 0, 1 },
                new byte[] { 6, 6, 1, 0x7f, 0, 0x41, 0, 0x0b },
                new byte[] { 7, 5, 1, 1, 'f', 0, 0 },
                new byte[] { 9, 7, 1, 0, 0x41, 0, 0x0b, 1, 0 },
                new byte[] { 12, 1, 1 },
                new byte[] { 10, 4, 1, 2, 0, 0x0b },
                new byte[] { 11, 4, 1, 1, 1, 'x' },
                new byte[] { 0, 2, 1, 'c' });
        WasmModule module = new ModuleReader(complete).readModule();
        if (module.getTypes().size() != 1 || module.getFunctions().length != 1
                || module.getTables().size() != 1 || module.getMemories().size() != 1
                || module.getGlobals().size() != 1 || module.getExports().size() != 1
                || module.getElements().size() != 1 || module.getCodes().size() != 1
                || module.getData().size() != 1 || module.getDataCount() != 1
                || module.getCustomSections().size() != 1 || !"c".equals(module.getCustomSections().get(0).getName())) {
            throw new AssertionError("Complete module assembly");
        }
        // 데이터 개수와 실제 세그먼트 수가 다르면 해석 실패다.
        byte[] mismatch = concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 12, 1, 2 },
                new byte[] { 11, 4, 1, 1, 1, 'x' });
        expectBadFullModule(mismatch);
        // 섹션 본문에 남는 바이트도 해석 실패다.
        expectBadFullModule(concat(WasmSampleModules.EMPTY_MODULE, new byte[] { 1, 5, 0 }));
    }

    /** Asserts that complete module decoding is rejected. / 완전한 모듈 해석이 거부되는지 확인한다. */
    private static void expectBadFullModule(byte[] module) {
        try {
            new ModuleReader(module).readModule();
            throw new AssertionError("Bad full module accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks global, element, data and data count sections. / 전역·요소·데이터·데이터 개수 섹션을 확인한다. */
    static void checkGlobalElementDataSections() {
        List<Global> globals = ModuleReader.readGlobalSection(new BinaryReader(
                new byte[] { 1, 0x7f, 1, 0x41, 7, 0x0b }));
        if (globals.size() != 1 || globals.get(0).getType().getValueType() != ValueType.I32
                || !globals.get(0).getType().isMutable() || globals.get(0).getInit().size() != 2) {
            throw new AssertionError("Global section");
        }
        List<Global> references = ModuleReader.readGlobalSection(new BinaryReader(
                new byte[] { 1, 0x70, 0, (byte) 0xd0, 0x70, 0x0b }));
        if (references.get(0).getType().getValueType() != ValueType.FUNCREF) {
            throw new AssertionError("Reference global");
        }
        expectBadGlobalSection(new byte[] { 1, 0x7f, 0 });
        expectBadGlobalSection(new byte[] { 1, 0x7f, 0, 0x41 });

        List<ElementSegment> elements = ModuleReader.readElementSection(new BinaryReader(
                new byte[] { 1, 0, 0x41, 0, 0x0b, 2, 3, 4 }));
        ElementSegment active = elements.get(0);
        if (active.getMode() != ElementSegment.ACTIVE || active.getTableIndex() != 0
                || active.getFunctionIndices().length != 2 || active.getFunctionIndices()[1] != 4) {
            throw new AssertionError("Element flags 0");
        }
        List<ElementSegment> passive = ModuleReader.readElementSection(new BinaryReader(
                new byte[] { 1, 1, 0, 1, 5 }));
        if (passive.get(0).getMode() != ElementSegment.PASSIVE || passive.get(0).getFunctionIndices()[0] != 5) {
            throw new AssertionError("Element flags 1");
        }
        List<ElementSegment> expressions = ModuleReader.readElementSection(new BinaryReader(
                new byte[] { 1, 4, 0x41, 0, 0x0b, 1, (byte) 0xd2, 2, 0x0b }));
        if (expressions.get(0).getElementType() != ValueType.FUNCREF
                || expressions.get(0).getExpressions().size() != 1) {
            throw new AssertionError("Element flags 4");
        }
        List<ElementSegment> external = ModuleReader.readElementSection(new BinaryReader(
                new byte[] { 1, 5, 0x6f, 1, (byte) 0xd0, 0x6f, 0x0b }));
        if (external.get(0).getElementType() != ValueType.EXTERNREF) {
            throw new AssertionError("Element flags 5");
        }
        expectBadElementSection(new byte[] { 1, 8 });
        expectBadElementSection(new byte[] { 1, 1, 1, 0 });

        List<DataSegment> data = ModuleReader.readDataSection(new BinaryReader(
                new byte[] { 1, 0, 0x41, 0, 0x0b, 2, 'h', 'i' }));
        if (data.get(0).getMode() != DataSegment.ACTIVE || data.get(0).getMemoryIndex() != 0
                || data.get(0).length() != 2) {
            throw new AssertionError("Data mode 0");
        }
        List<DataSegment> passiveData = ModuleReader.readDataSection(new BinaryReader(
                new byte[] { 1, 1, 1, 'x' }));
        if (passiveData.get(0).getMode() != DataSegment.PASSIVE || passiveData.get(0).getMemoryIndex() != -1) {
            throw new AssertionError("Data mode 1");
        }
        List<DataSegment> explicit = ModuleReader.readDataSection(new BinaryReader(
                new byte[] { 1, 2, 1, 0x41, 0, 0x0b, 0 }));
        if (explicit.get(0).getMemoryIndex() != 1 || explicit.get(0).length() != 0) {
            throw new AssertionError("Data mode 2");
        }
        expectBadDataSection(new byte[] { 1, 3 });
        expectBadDataSection(new byte[] { 1, 1, 2, 'x' });
        if (ModuleReader.readDataCountSection(new BinaryReader(new byte[] { 3 })) != 3) {
            throw new AssertionError("Data count");
        }
    }

    /** Asserts that a global section payload is rejected. / 전역 섹션 본문이 거부되는지 확인한다. */
    private static void expectBadGlobalSection(byte[] payload) {
        try {
            ModuleReader.readGlobalSection(new BinaryReader(payload));
            throw new AssertionError("Bad global section accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Asserts that an element section payload is rejected. / 요소 섹션 본문이 거부되는지 확인한다. */
    private static void expectBadElementSection(byte[] payload) {
        try {
            ModuleReader.readElementSection(new BinaryReader(payload));
            throw new AssertionError("Bad element section accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Asserts that a data section payload is rejected. / 데이터 섹션 본문이 거부되는지 확인한다. */
    private static void expectBadDataSection(byte[] payload) {
        try {
            ModuleReader.readDataSection(new BinaryReader(payload));
            throw new AssertionError("Bad data section accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks SIMD sub-opcodes, constants, masks, memargs and lanes. / SIMD 하위 번호, 상수, 마스크, memarg, lane 을 확인한다. */
    static void checkSimdImmediates() {
        byte[] constant = { (byte) 0xfd, 12, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 0x0b };
        List<Instruction> constVector = readExpression(constant);
        byte[] bytes = constVector.get(0).getImmediateBytes();
        if (bytes.length != 16 || bytes[0] != 0 || bytes[15] != 15 || constVector.get(0).getSubOpcode() != 12) {
            throw new AssertionError("v128.const bytes");
        }
        List<Instruction> shuffle = readExpression(new byte[] { (byte) 0xfd, 13, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 0x0b });
        if (shuffle.get(0).getImmediateBytes().length != 16 || shuffle.get(0).getImmediateBytes()[7] != 7) {
            throw new AssertionError("shuffle mask");
        }
        expectImmediate(new byte[] { (byte) 0xfd, 0, 2, 8, 0x0b }, 2, 8);
        List<Instruction> loadLane = readExpression(new byte[] { (byte) 0xfd, 84, 3, 4, 5, 0x0b });
        if (loadLane.get(0).getA() != 3 || loadLane.get(0).getB() != 4 || loadLane.get(0).getLane() != 5) {
            throw new AssertionError("SIMD load lane");
        }
        List<Instruction> extract = readExpression(new byte[] { (byte) 0xfd, 21, 3, 0x0b });
        if (extract.get(0).getLane() != 3) {
            throw new AssertionError("SIMD extract lane");
        }
        List<Instruction> plain = readExpression(new byte[] { (byte) 0xfd, 110, 0x0b });
        if (plain.get(0).getSubOpcode() != 110) {
            throw new AssertionError("SIMD plain opcode");
        }
        // 두 바이트로 인코딩된 상위 하위 번호
        List<Instruction> high = readExpression(new byte[] { (byte) 0xfd, (byte) 0xfe, 0x01, 0x0b });
        if (high.get(0).getSubOpcode() != 254) {
            throw new AssertionError("SIMD high opcode");
        }
        expectBadExpression(new byte[] { (byte) 0xfd, (byte) 0x9a, 0x01, 0x0b });
        expectBadExpression(new byte[] { (byte) 0xfd, 12, 0, 1 });
        expectBadExpression(new byte[] { (byte) 0xfd, 0, 2 });
        expectBadExpression(new byte[] { (byte) 0xfd, 21 });
    }

    /** Checks scalar, reference, branch, call, memory and table immediates. / 스칼라·참조·분기·호출·메모리·테이블 즉시값을 확인한다. */
    static void checkInstructionImmediates() {
        List<Instruction> numeric = readExpression(new byte[] { 0x6a, 0x0b });
        if (numeric.size() != 2 || numeric.get(0).getOpcode() != 0x6a) {
            throw new AssertionError("Numeric opcode");
        }
        expectImmediate(new byte[] { 0x41, 42, 0x0b }, 42, 0);
        expectImmediate(new byte[] { 0x42, 0x7f, 0x0b }, -1, 0);
        expectImmediate(new byte[] { 0x43, 0, 0, (byte) 0x80, 0x3f, 0x0b }, 0x3f800000, 0);
        expectImmediate(new byte[] { 0x20, (byte) 0xac, 0x02, 0x0b }, 300, 0);
        expectImmediate(new byte[] { 0x24, 0, 0x0b }, 0, 0);
        expectImmediate(new byte[] { 0x10, 1, 0x0b }, 1, 0);
        expectImmediate(new byte[] { 0x11, 2, 1, 0x0b }, 2, 1);
        expectImmediate(new byte[] { 0x0c, 2, 0x0b }, 2, 0);
        expectImmediate(new byte[] { 0x28, 2, 100, 0x0b }, 2, 100);
        expectImmediate(new byte[] { 0x3f, 0, 0x0b }, 0, 0);
        expectImmediate(new byte[] { (byte) 0xd0, 0x70, 0x0b }, 0x70, 0);
        expectImmediate(new byte[] { (byte) 0xd2, 5, 0x0b }, 5, 0);
        expectImmediate(new byte[] { (byte) 0xfc, 10, 0, 0, 0x0b }, 0, 0);
        expectImmediate(new byte[] { (byte) 0xfc, 12, 1, 2, 0x0b }, 1, 2);

        List<Instruction> branchTable = readExpression(new byte[] { 0x0e, 2, 1, 3, 0, 0x0b });
        int[] labels = branchTable.get(0).getLabels();
        if (labels.length != 2 || labels[0] != 1 || labels[1] != 3 || branchTable.get(0).getA() != 0) {
            throw new AssertionError("br_table immediates");
        }
        List<Instruction> typedSelect = readExpression(new byte[] { 0x1c, 1, 0x7f, 0x0b });
        if (typedSelect.get(0).getValueTypes().length != 1
                || typedSelect.get(0).getValueTypes()[0] != ValueType.I32) {
            throw new AssertionError("Typed select");
        }
        expectBadExpression(new byte[] { 0x06, 0x0b });
        expectBadExpression(new byte[] { 0x41 });
        expectBadExpression(new byte[] { (byte) 0xfc, 18, 0x0b });
        expectBadExpression(new byte[] { (byte) 0xfd, 0, 0x0b });
        expectBadExpression(new byte[] { 0x1c, 1, 0x7a, 0x0b });
    }

    /** Reads a one-instruction expression and compares its two immediates. / 명령 하나짜리 식을 읽어 두 즉시값을 비교한다. */
    private static void expectImmediate(byte[] bytes, long a, long b) {
        List<Instruction> instructions = readExpression(bytes);
        if (instructions.size() != 2 || instructions.get(0).getA() != a || instructions.get(0).getB() != b) {
            throw new AssertionError("Immediates of 0x" + Integer.toHexString(instructions.get(0).getOpcode()));
        }
    }

    /** Checks block, loop, if/else and end linking and boundary errors. / block·loop·if/else·end 연결과 경계 오류를 확인한다. */
    static void checkInstructionBlocks() {
        List<Instruction> empty = readExpression(new byte[] { 0x0b });
        if (empty.size() != 1 || empty.get(0).getOpcode() != Instruction.END) {
            throw new AssertionError("Empty expression");
        }
        List<Instruction> nested = readExpression(new byte[] { 0x02, 0x40, 0x01, 0x0b, 0x0b });
        if (nested.size() != 4 || nested.get(0).getOpcode() != Instruction.BLOCK
                || nested.get(0).getBlockType() != -64 || nested.get(0).getMatch() != 2
                || nested.get(2).getOpcode() != Instruction.END || nested.get(3).getMatch() != -1) {
            throw new AssertionError("Nested block linking");
        }
        List<Instruction> withElse = readExpression(new byte[] { 0x04, 0x40, 0x01, 0x05, 0x01, 0x0b, 0x0b });
        if (withElse.get(0).getMatch() != 2 || withElse.get(2).getMatch() != 4) {
            throw new AssertionError("If/else linking");
        }
        List<Instruction> emptyElse = readExpression(new byte[] { 0x04, 0x40, 0x05, 0x0b, 0x0b });
        if (emptyElse.get(0).getMatch() != 1 || emptyElse.get(1).getMatch() != 2) {
            throw new AssertionError("Empty else linking");
        }
        expectBadExpression(new byte[] { 0x05, 0x0b });
        expectBadExpression(new byte[] { 0x04, 0x40, 0x05, 0x05, 0x0b, 0x0b });
        expectBadExpression(new byte[] { 0x02, 0x40, 0x0b });
        expectBadExpression(new byte[] { 0x02 });
    }

    /** Reads one expression from test bytes. / 시험 바이트에서 식 하나를 읽는다. */
    private static List<Instruction> readExpression(byte[] bytes) {
        return InstructionReader.readExpression(new BinaryReader(bytes));
    }

    /** Asserts that an expression is rejected. / 식이 거부되는지 확인한다. */
    private static void expectBadExpression(byte[] bytes) {
        try {
            readExpression(bytes);
            throw new AssertionError("Bad expression accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks table and memory declaration vectors and limits forms. / 테이블·메모리 선언 벡터와 한도 형식을 확인한다. */
    static void checkTableAndMemorySections() {
        List<TableType> tables = ModuleReader.readTableSection(new BinaryReader(
                new byte[] { 2, 0x70, 0, 1, 0x6f, 1, 2, 3 }));
        if (tables.size() != 2 || tables.get(0).getElementType() != ValueType.FUNCREF
                || tables.get(0).getLimits().hasMax() || tables.get(0).getLimits().getMin() != 1
                || tables.get(1).getElementType() != ValueType.EXTERNREF
                || tables.get(1).getLimits().getMin() != 2 || tables.get(1).getLimits().getMax() != 3) {
            throw new AssertionError("Table section");
        }
        List<MemoryType> memories = ModuleReader.readMemorySection(new BinaryReader(
                new byte[] { 2, 0, 0, 1, (byte) 0x80, 1, 1 }));
        if (memories.size() != 2 || memories.get(0).getLimits().hasMax()
                || memories.get(1).getLimits().getMin() != 128 || memories.get(1).getLimits().getMax() != 1) {
            throw new AssertionError("Memory section");
        }
        // 최소·최대 관계는 해석 단계에서 거부하지 않고 검증 단계로 넘긴다.
        expectBadTableSection(new byte[] { 1, 0x70, 2, 0 });
        expectBadMemorySection(new byte[] { 1, 0, 0, 0 });
        expectBadTableSection(new byte[] { 1, 0x7f, 0, 0 });
    }

    /** Asserts that a table section payload is rejected. / 테이블 섹션 본문이 거부되는지 확인한다. */
    private static void expectBadTableSection(byte[] payload) {
        try {
            ModuleReader.readTableSection(new BinaryReader(payload));
            throw new AssertionError("Bad table section accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Asserts that a memory section payload is rejected. / 메모리 섹션 본문이 거부되는지 확인한다. */
    private static void expectBadMemorySection(byte[] payload) {
        try {
            ModuleReader.readMemorySection(new BinaryReader(payload));
            throw new AssertionError("Bad memory section accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks export kinds and start section framing. / 내보내기 종류와 시작 섹션 경계를 확인한다. */
    static void checkExportAndStartSections() {
        List<Export> exports = ModuleReader.readExportSection(new BinaryReader(new byte[] {
            4,
            1, 'f', 0, 0,
            1, 't', 1, 0,
            1, 'm', 2, 1,
            1, 'g', 3, 2
        }));
        if (exports.size() != 4 || !"f".equals(exports.get(0).getName()) || exports.get(0).getKind() != Export.FUNCTION
                || exports.get(1).getKind() != Export.TABLE || exports.get(2).getKind() != Export.MEMORY
                || exports.get(2).getIndex() != 1 || exports.get(3).getKind() != Export.GLOBAL) {
            throw new AssertionError("Export section");
        }
        if (ModuleReader.readStartSection(new BinaryReader(new byte[] { 7 })) != 7) {
            throw new AssertionError("Start section");
        }
        expectBadExportSection(new byte[] { 1, 0, 4, 0 });
        expectBadExportSection(new byte[] { 1, 0, 0 });
        try {
            ModuleReader.readStartSection(new BinaryReader(new byte[] { 7, 0 }));
            throw new AssertionError("Start section trailing byte accepted");
        } catch (WasmMalformedException expected) {
            // 시작 섹션의 여분 바이트는 해석 실패다.
        }
    }

    /** Asserts that an export section payload is rejected. / 내보내기 섹션 본문이 거부되는지 확인한다. */
    private static void expectBadExportSection(byte[] payload) {
        try {
            ModuleReader.readExportSection(new BinaryReader(payload));
            throw new AssertionError("Bad export section accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks function type indices, body bounds, locals and count matching. / 함수 타입 인덱스, 몸체 범위, 지역 변수, 개수 일치를 확인한다. */
    static void checkFunctionAndCodeSections() {
        int[] types = ModuleReader.readFunctionSection(new BinaryReader(new byte[] { 2, 0, 1 }));
        if (types.length != 2 || types[0] != 0 || types[1] != 1) {
            throw new AssertionError("Function section");
        }
        byte[] code = {
            2,
            // 몸체 1: 지역 변수 없음, end 만
            2, 0, 0x0b,
            // 몸체 2: i32 두 개 그룹, 그 뒤 명령
            6, 1, 2, 0x7f, 0x41, 1, 0x0b
        };
        List<FunctionBody> bodies = ModuleReader.readCodeSection(new BinaryReader(code));
        if (bodies.size() != 2 || bodies.get(0).getLocalCount() != 0
                || bodies.get(0).getInstructions().size() != 1) {
            throw new AssertionError("First body");
        }
        FunctionBody second = bodies.get(1);
        if (second.getGroupCount() != 1 || second.getGroupCount(0) != 2
                || second.getGroupType(0) != ValueType.I32 || second.getLocalCount() != 2
                || second.getInstructions().size() != 2) {
            throw new AssertionError("Second body");
        }
        ModuleReader.checkFunctionBodyCount(types, bodies);
        try {
            ModuleReader.checkFunctionBodyCount(new int[] { 0 }, bodies);
            throw new AssertionError("Mismatched counts accepted");
        } catch (WasmMalformedException expected) {
            // 개수 불일치는 해석 실패다.
        }
        expectBadCodeSection(new byte[] { 1, 5, 0 });
        expectBadCodeSection(new byte[] { 1, 7, 1, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x0f, 0x7f });
        expectBadCodeSection(new byte[] { 0, 0 });
        // 몸체 식 뒤에 남는 바이트는 해석 실패다.
        expectBadCodeSection(new byte[] { 1, 3, 0, 0x0b, 0x0b });
        try {
            ModuleReader.readFunctionSection(new BinaryReader(new byte[] { 0, 0 }));
            throw new AssertionError("Trailing function bytes accepted");
        } catch (WasmMalformedException expected) {
            // 섹션 뒤 여분 바이트는 해석 실패다.
        }
    }

    /** Asserts that a code section payload is rejected. / 코드 섹션 본문이 거부되는지 확인한다. */
    private static void expectBadCodeSection(byte[] payload) {
        try {
            ModuleReader.readCodeSection(new BinaryReader(payload));
            throw new AssertionError("Bad code section accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks mixed import kinds, descriptors and malformed bytes. / 섞인 가져오기 종류, 설명자, 잘못된 바이트를 확인한다. */
    static void checkImportSection() {
        byte[] payload = {
            4,
            // 함수: env.f, 타입 0
            3, 'e', 'n', 'v', 1, 'f', 0, 0,
            // 테이블: 익명, funcref, 최소 1
            0, 0, 1, 0x70, 0, 1,
            // 메모리: 익명, 최소 1 최대 2
            0, 0, 2, 1, 1, 2,
            // 전역: 익명, 가변 i32
            0, 0, 3, 0x7f, 1
        };
        List<Import> imports = ModuleReader.readImportSection(new BinaryReader(payload));
        if (imports.size() != 4) {
            throw new AssertionError("Import count " + imports.size());
        }
        Import function = imports.get(0);
        if (!"env".equals(function.getModule()) || !"f".equals(function.getName())
                || function.getKind() != Import.FUNCTION || function.getTypeIndex() != 0) {
            throw new AssertionError("Function import");
        }
        Import table = imports.get(1);
        if (table.getKind() != Import.TABLE || table.getTableType().getElementType() != ValueType.FUNCREF
                || table.getTableType().getLimits().getMin() != 1 || table.getTableType().getLimits().hasMax()) {
            throw new AssertionError("Table import");
        }
        Import memory = imports.get(2);
        if (memory.getKind() != Import.MEMORY || memory.getMemoryType().getLimits().getMin() != 1
                || memory.getMemoryType().getLimits().getMax() != 2) {
            throw new AssertionError("Memory import");
        }
        Import global = imports.get(3);
        if (global.getKind() != Import.GLOBAL || global.getGlobalType().getValueType() != ValueType.I32
                || !global.getGlobalType().isMutable()) {
            throw new AssertionError("Global import");
        }
        expectBadImportSection(new byte[] { 1, 0, 0, 4 });
        expectBadImportSection(new byte[] { 1, 0, 0, 3, 0x7f, 2 });
        expectBadImportSection(new byte[] { 1, 0, 0, 2, 2, 0 });
        expectBadImportSection(new byte[] { 1, 0, 0, 1, 0x7f, 0, 0 });
        expectBadImportSection(new byte[] { 1, 0, 0, 2 });
        expectBadImportSection(new byte[] { 0, 0 });
    }

    /** Asserts that an import section payload is rejected. / 가져오기 섹션 본문이 거부되는지 확인한다. */
    private static void expectBadImportSection(byte[] payload) {
        try {
            ModuleReader.readImportSection(new BinaryReader(payload));
            throw new AssertionError("Bad import section accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks function types, value types and malformed signatures. / 함수 타입, 값 타입, 잘못된 시그니처를 확인한다. */
    static void checkTypeSection() {
        List<FunctionType> one = ModuleReader.readTypeSection(new BinaryReader(
                new byte[] { 1, 0x60, 0, 1, 0x7f }));
        if (one.size() != 1 || one.get(0).getParamCount() != 0 || one.get(0).getResultCount() != 1
                || one.get(0).getResult(0) != ValueType.I32) {
            throw new AssertionError("Single () -> i32 type");
        }
        List<FunctionType> mixed = ModuleReader.readTypeSection(new BinaryReader(
                new byte[] { 2, 0x60, 2, 0x7f, 0x7e, 0, 0x60, 0, 2, 0x7b, 0x6f }));
        if (mixed.size() != 2 || mixed.get(0).getParamCount() != 2 || mixed.get(0).getResultCount() != 0
                || mixed.get(1).getParamCount() != 0 || mixed.get(1).getResultCount() != 2
                || mixed.get(1).getResult(0) != ValueType.V128 || mixed.get(1).getResult(1) != ValueType.EXTERNREF) {
            throw new AssertionError("Mixed type section");
        }
        // 같은 시그니처의 두 인스턴스는 구조적으로 같다.
        FunctionType again = new FunctionType(new ValueType[] { ValueType.I32, ValueType.I64 }, new ValueType[0]);
        FunctionType same = new FunctionType(new ValueType[] { ValueType.I32, ValueType.I64 }, new ValueType[0]);
        if (!again.equals(same) || again.hashCode() != same.hashCode()) {
            throw new AssertionError("Function type equality");
        }
        expectBadTypeSection(new byte[] { 1, 0x5f, 0, 0 });
        expectBadTypeSection(new byte[] { 1, 0x60, 1, 0x7a, 0 });
        expectBadTypeSection(new byte[] { 1, 0x60, 0 });
        expectBadTypeSection(new byte[] { 1, 0x60, 0, 0, 0 });
        expectBadTypeSection(new byte[] { (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x0f });
        expectBadTypeSection(new byte[] { 2, 0x60, 0, 0 });
    }

    /** Asserts that a type section payload is rejected. / 타입 섹션 본문이 거부되는지 확인한다. */
    private static void expectBadTypeSection(byte[] payload) {
        try {
            ModuleReader.readTypeSection(new BinaryReader(payload));
            throw new AssertionError("Bad type section accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Checks section framing, order, custom placement and malformed sizes. / 섹션 경계, 순서, 사용자 정의 섹션 위치, 잘못된 크기를 확인한다. */
    static void checkModuleFraming() {
        expectSectionIds(WasmSampleModules.EMPTY_MODULE, new int[] {});
        expectSectionIds(WasmSampleModules.CONST42_EXPORT_MODULE, new int[] { 1, 3, 7, 10 });
        // 사용자 정의 섹션은 앞·중간·뒤 어디에든 여러 번 올 수 있다.
        byte[] custom = { 0, 3, 1, 'x', 0 };
        expectSectionIds(concat(WasmSampleModules.EMPTY_MODULE, custom, new byte[] { 1, 1, 0 }, custom),
                new int[] { 0, 1, 0 });
        // DataCount(12)는 Code(10)보다 앞에 와야 한다.
        expectSectionIds(concat(WasmSampleModules.EMPTY_MODULE, new byte[] { 12, 1, 0, 10, 1, 0 }),
                new int[] { 12, 10 });
        expectBadModule(concat(WasmSampleModules.EMPTY_MODULE, new byte[] { 10, 1, 0, 12, 1, 0 }));
        // 중복과 역순은 거부한다.
        expectBadModule(concat(WasmSampleModules.EMPTY_MODULE, new byte[] { 1, 1, 0, 1, 1, 0 }));
        expectBadModule(concat(WasmSampleModules.EMPTY_MODULE, new byte[] { 3, 1, 0, 1, 1, 0 }));
        // 잘린 본문, 넘치는 크기, 알 수 없는 번호는 거부한다.
        expectBadModule(concat(WasmSampleModules.EMPTY_MODULE, new byte[] { 1, 5, 0, 0 }));
        expectBadModule(concat(WasmSampleModules.EMPTY_MODULE, new byte[] { 1, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x0f }));
        expectBadModule(concat(WasmSampleModules.EMPTY_MODULE, new byte[] { 13, 1, 0 }));
        expectBadModule(new byte[] { 0, 'a', 's', 'm', 1, 0, 0 });
    }

    /** Reads a module's section ids and compares them. / 모듈의 섹션 번호를 읽어 비교한다. */
    private static void expectSectionIds(byte[] module, int[] expected) {
        List<ModuleReader.Section> sections = new ModuleReader(module).readSections();
        if (sections.size() != expected.length) {
            throw new AssertionError("Section count " + sections.size() + " expected " + expected.length);
        }
        // 섹션 순서를 확인한다.
        for (int index = 0; index < expected.length; index++) {
            if (sections.get(index).getId() != expected[index]) {
                throw new AssertionError("Section " + index + " id " + sections.get(index).getId());
            }
        }
    }

    /** Asserts that module framing is rejected. / 모듈 경계 해석이 거부되는지 확인한다. */
    private static void expectBadModule(byte[] module) {
        try {
            new ModuleReader(module).readSections();
            throw new AssertionError("Bad module accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Concatenates byte arrays for test inputs. / 시험 입력을 위해 바이트 배열을 이어 붙인다. */
    private static byte[] concat(byte[]... parts) {
        int length = 0;
        // 조각들의 전체 길이를 구한다.
        for (int index = 0; index < parts.length; index++) {
            length += parts[index].length;
        }
        byte[] result = new byte[length];
        int position = 0;
        // 조각을 순서대로 이어 붙인다.
        for (int index = 0; index < parts.length; index++) {
            System.arraycopy(parts[index], 0, result, position, parts[index].length);
            position += parts[index].length;
        }
        return result;
    }

    /** Checks the shared sample bytes against their expected stages. / 공용 표본 바이트를 기대 단계와 대조한다. */
    static void checkSampleModules() {
        expectHeader("empty", WasmSampleModules.EMPTY_MODULE);
        expectHeader("const42", WasmSampleModules.CONST42_EXPORT_MODULE);
        expectHeader("truncated-header", WasmSampleModules.TRUNCATED_HEADER);

        // 빈 모듈은 헤더 뒤에 섹션이 없어야 한다.
        int emptyEnd = sectionsEnd(WasmSampleModules.EMPTY_MODULE);
        if (emptyEnd != WasmSampleModules.EMPTY_MODULE.length) {
            throw new AssertionError("Empty module has trailing bytes");
        }
        // 상수 42 모듈은 타입·함수·내보내기·코드 섹션이 정확히 이어져야 한다.
        int end = sectionsEnd(WasmSampleModules.CONST42_EXPORT_MODULE);
        if (end != WasmSampleModules.CONST42_EXPORT_MODULE.length) {
            throw new AssertionError("const42 module sections end at " + end
                    + ", length " + WasmSampleModules.CONST42_EXPORT_MODULE.length);
        }
        int[] ids = sectionIds(WasmSampleModules.CONST42_EXPORT_MODULE);
        if (ids.length != 4 || ids[0] != 1 || ids[1] != 3 || ids[2] != 7 || ids[3] != 10) {
            throw new AssertionError("const42 section order");
        }
        // 기대 단계: 두 정상 모듈은 해석되고 잘린 헤더는 해석 실패한다.
        new ModuleReader(WasmSampleModules.EMPTY_MODULE).readModule();
        new ModuleReader(WasmSampleModules.CONST42_EXPORT_MODULE).readModule();
        expectBadFullModule(WasmSampleModules.TRUNCATED_HEADER);
    }

    /** Asserts that header recognition agrees with the expected stage. / 헤더 판별이 기대 단계와 같은지 확인한다. */
    private static void expectHeader(String name, byte[] bytes) {
        boolean recognized = WasmModuleHeader.hasVersionOne(bytes);
        boolean expected = WasmSampleModules.expectedStage(name) == WasmSampleModules.Stage.DECODE_OK;
        if (recognized != expected) {
            throw new AssertionError("Header result for " + name + " was " + recognized);
        }
    }

    /** Independent test-only section walker returning the end offset. / 섹션 끝 위치를 돌려주는 시험 전용 독립 순회기. */
    private static int sectionsEnd(byte[] module) {
        int[] cursor = { WasmModuleHeader.LENGTH };
        // 섹션을 차례로 건너뛴다.
        while (cursor[0] < module.length) {
            readU32(module, cursor);
            int size = readU32(module, cursor);
            if (size < 0 || cursor[0] + size > module.length) {
                throw new AssertionError("Section exceeds module");
            }
            cursor[0] += size;
        }
        return cursor[0];
    }

    /** Independent test-only section id list. / 시험 전용 독립 섹션 번호 목록. */
    private static int[] sectionIds(byte[] module) {
        int[] cursor = { WasmModuleHeader.LENGTH };
        int[] ids = new int[16];
        int count = 0;
        // 섹션 수를 센다.
        while (cursor[0] < module.length) {
            int id = readU32(module, cursor);
            int size = readU32(module, cursor);
            if (count < ids.length) {
                ids[count] = id;
            }
            count++;
            cursor[0] += size;
        }
        int[] result = new int[count];
        System.arraycopy(ids, 0, result, 0, count < ids.length ? count : ids.length);
        return result;
    }

    /** Independent test-only unsigned LEB128 reader. / 시험 전용 독립 unsigned LEB128 판독기. */
    private static int readU32(byte[] bytes, int[] cursor) {
        int result = 0;
        int shift = 0;
        // LEB128 바이트를 끝까지 읽는다.
        while (true) {
            if (cursor[0] >= bytes.length) {
                throw new AssertionError("Truncated LEB128");
            }
            int b = bytes[cursor[0]++] & 0xff;
            result |= (b & 0x7f) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
            shift += 7;
        }
    }
}
