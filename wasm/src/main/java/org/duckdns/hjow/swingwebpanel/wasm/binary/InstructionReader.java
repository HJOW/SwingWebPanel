package org.duckdns.hjow.swingwebpanel.wasm.binary;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * Decodes WebAssembly instruction sequences (Core §5.4) from a bounded reader.
 * The expression reader builds a flat instruction list and links each
 * {@code block}, {@code loop} and {@code if} to its matching {@code else} and
 * {@code end}. Immediate operands are decoded per opcode family, and an
 * unknown opcode or an incomplete immediate is reported with its byte offset.
 * <p>
 * 범위가 제한된 판독기에서 WebAssembly 명령 열(Core §5.4)을 해석한다.
 * 식 판독기는 평면 명령 목록을 만들고 각 {@code block}·{@code loop}·{@code if} 를
 * 짝이 맞는 {@code else}·{@code end} 와 연결한다. 즉시값은 opcode 계열별로 해석하며,
 * 알 수 없는 opcode나 불완전한 즉시값은 바이트 위치와 함께 보고한다.
 */
public final class InstructionReader {
    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private InstructionReader() {
    }

    /**
     * Reads one expression: instructions up to and including the final
     * {@code end}. Nested blocks must be closed before that end.
     * 식 하나를 읽는다: 마지막 {@code end} 를 포함한 명령 열이다. 그 end 앞에서
     * 중첩 블록이 모두 닫혀야 한다.
     *
     * @param reader bounded body reader / 범위가 제한된 몸체 판독기
     * @return flat instructions ending with the final end / 마지막 end 로 끝나는 평면 명령 목록
     */
    public static List<Instruction> readExpression(BinaryReader reader) {
        List<Instruction> instructions = new ArrayList<Instruction>();
        List<Integer> open = new ArrayList<Integer>();
        // 식을 끝내는 end 를 만날 때까지 명령을 읽는다.
        while (true) {
            Instruction instruction = readInstruction(reader);
            int opcode = instruction.getOpcode();
            int index = instructions.size();
            if (opcode == Instruction.BLOCK || opcode == Instruction.LOOP || opcode == Instruction.IF) {
                open.add(Integer.valueOf(index));
            } else if (opcode == Instruction.ELSE) {
                if (open.isEmpty()) {
                    throw new WasmMalformedException("Misplaced else", reader.position() - 1);
                }
                Instruction opener = instructions.get(open.get(open.size() - 1).intValue());
                if (opener.getOpcode() != Instruction.IF || opener.getMatch() != -1) {
                    throw new WasmMalformedException("Misplaced else", reader.position() - 1);
                }
                opener.setMatch(index);
            } else if (opcode == Instruction.END) {
                if (open.isEmpty()) {
                    instructions.add(instruction);
                    return instructions;
                }
                Instruction opener = instructions.get(open.remove(open.size() - 1).intValue());
                if (opener.getMatch() == -1) {
                    opener.setMatch(index);
                } else {
                    instructions.get(opener.getMatch()).setMatch(index);
                }
            }
            instructions.add(instruction);
        }
    }

    /**
     * Reads one instruction with its immediates (Core §5.4).
     * 즉시값을 포함한 명령 하나를 읽는다(Core §5.4).
     *
     * @param reader body reader / 몸체 판독기
     * @return decoded instruction / 해석한 명령
     */
    private static Instruction readInstruction(BinaryReader reader) {
        int position = reader.position();
        int opcode = reader.readU8();
        Instruction instruction = new Instruction(opcode);
        if (opcode >= Instruction.FIRST_NUMERIC && opcode <= Instruction.LAST_NUMERIC) {
            return instruction;
        }
        switch (opcode) {
        case Instruction.UNREACHABLE:
        case Instruction.NOP:
        case Instruction.RETURN:
        case Instruction.DROP:
        case Instruction.SELECT:
        case Instruction.REF_IS_NULL:
        case Instruction.ELSE:
        case Instruction.END:
            return instruction;
        case Instruction.BLOCK:
        case Instruction.LOOP:
        case Instruction.IF:
            instruction.setBlockType(reader.readS33());
            return instruction;
        case Instruction.BR:
        case Instruction.BR_IF:
            instruction.setA(reader.readU32());
            return instruction;
        case Instruction.BR_TABLE: {
            int count = readBoundedCount(reader, 1);
            int[] labels = new int[count];
            // br_table 의 분기 대상을 읽는다.
            for (int index = 0; index < count; index++) {
                labels[index] = reader.readU32();
            }
            instruction.setLabels(labels);
            instruction.setA(reader.readU32());
            return instruction;
        }
        case Instruction.CALL:
            instruction.setA(reader.readU32());
            return instruction;
        case Instruction.CALL_INDIRECT:
            instruction.setA(reader.readU32());
            instruction.setB(reader.readU32());
            return instruction;
        case Instruction.LOCAL_GET:
        case Instruction.LOCAL_SET:
        case Instruction.LOCAL_TEE:
        case Instruction.GLOBAL_GET:
        case Instruction.GLOBAL_SET:
        case Instruction.TABLE_GET:
        case Instruction.TABLE_SET:
            instruction.setA(reader.readU32());
            return instruction;
        case Instruction.I32_LOAD:
        case Instruction.I32_LOAD8_S:
        case Instruction.I32_LOAD8_U:
        case Instruction.I32_LOAD16_S:
        case Instruction.I32_LOAD16_U:
        case Instruction.I64_LOAD:
        case Instruction.I64_LOAD8_S:
        case Instruction.I64_LOAD8_U:
        case Instruction.I64_LOAD16_S:
        case Instruction.I64_LOAD16_U:
        case Instruction.I64_LOAD32_S:
        case Instruction.I64_LOAD32_U:
        case Instruction.F32_LOAD:
        case Instruction.F64_LOAD:
        case Instruction.I32_STORE:
        case Instruction.I32_STORE8:
        case Instruction.I32_STORE16:
        case Instruction.I64_STORE:
        case Instruction.I64_STORE8:
        case Instruction.I64_STORE16:
        case Instruction.I64_STORE32:
        case Instruction.F32_STORE:
        case Instruction.F64_STORE:
            // memarg: 정렬 힌트와 오프셋
            instruction.setA(reader.readU32());
            instruction.setB(reader.readU32());
            return instruction;
        case Instruction.MEMORY_SIZE:
        case Instruction.MEMORY_GROW:
            instruction.setA(reader.readU32());
            return instruction;
        case Instruction.I32_CONST:
            instruction.setA(reader.readS32());
            return instruction;
        case Instruction.I64_CONST:
            instruction.setA(reader.readS64());
            return instruction;
        case Instruction.F32_CONST:
            instruction.setA(reader.readF32Bits());
            return instruction;
        case Instruction.F64_CONST:
            instruction.setA(reader.readF64Bits());
            return instruction;
        case Instruction.SELECT_TYPED: {
            int count = readBoundedCount(reader, 1);
            ValueType[] types = new ValueType[count];
            // 타입 지정 select 의 결과 타입을 읽는다.
            for (int index = 0; index < count; index++) {
                types[index] = ModuleReader.readValueType(reader);
            }
            instruction.setValueTypes(types);
            return instruction;
        }
        case Instruction.REF_NULL:
            instruction.setA(ModuleReader.readReferenceType(reader).getCode());
            return instruction;
        case Instruction.REF_FUNC:
            instruction.setA(reader.readU32());
            return instruction;
        case Instruction.PREFIX_FC:
            readMiscInstruction(reader, instruction);
            return instruction;
        case Instruction.PREFIX_FD:
            readSimdInstruction(reader, instruction);
            return instruction;
        default:
            throw new WasmMalformedException("Unknown opcode 0x" + Integer.toHexString(opcode), position);
        }
    }

    /**
     * Reads the sub-opcode and immediates of a 0xFC instruction (Core §5.4.6).
     * 0xFC 명령의 하위 번호와 즉시값을 읽는다(Core §5.4.6).
     *
     * @param reader body reader / 몸체 판독기
     * @param instruction instruction being filled / 채우는 명령
     */
    private static void readMiscInstruction(BinaryReader reader, Instruction instruction) {
        int position = reader.position();
        int sub = reader.readU32();
        instruction.setSubOpcode(sub);
        switch (sub) {
        case 0: case 1: case 2: case 3:
        case 4: case 5: case 6: case 7:
            // 포화 변환은 즉시값이 없다.
            return;
        case 8: // memory.init dataidx memidx
            instruction.setA(reader.readU32());
            instruction.setB(reader.readU32());
            return;
        case 9: // data.drop dataidx
            instruction.setA(reader.readU32());
            return;
        case 10: // memory.copy dst src
            instruction.setA(reader.readU32());
            instruction.setB(reader.readU32());
            return;
        case 11: // memory.fill memidx
            instruction.setA(reader.readU32());
            return;
        case 12: // table.init elemidx tableidx
            instruction.setA(reader.readU32());
            instruction.setB(reader.readU32());
            return;
        case 13: // elem.drop elemidx
            instruction.setA(reader.readU32());
            return;
        case 14: // table.copy dst src
            instruction.setA(reader.readU32());
            instruction.setB(reader.readU32());
            return;
        case 15: case 16: case 17: // table.grow/size/fill tableidx
            instruction.setA(reader.readU32());
            return;
        default:
            throw new WasmMalformedException("Unknown 0xFC opcode " + sub, position);
        }
    }

    /**
     * Reads the sub-opcode and immediates of a 0xFD SIMD instruction
     * (Core §5.4.8). Memory instructions read a memarg, lane instructions a
     * lane byte, and the constant and shuffle instructions 16 bytes.
     * 0xFD SIMD 명령의 하위 번호와 즉시값을 읽는다(Core §5.4.8). 메모리 명령은
     * memarg, lane 명령은 lane 바이트, 상수·셔플 명령은 16바이트를 읽는다.
     *
     * @param reader body reader / 몸체 판독기
     * @param instruction instruction being filled / 채우는 명령
     */
    private static void readSimdInstruction(BinaryReader reader, Instruction instruction) {
        int position = reader.position();
        int sub = reader.readU32();
        instruction.setSubOpcode(sub);
        if (!isDefinedSimdOpcode(sub)) {
            throw new WasmMalformedException("Unknown 0xFD opcode " + sub, position);
        }
        if (sub <= 11) {
            readMemoryArgument(reader, instruction);
        } else if (sub == 12 || sub == 13) {
            // v128.const 와 shuffle 의 16바이트 즉시값
            instruction.setBytes(reader.readBytes(16));
        } else if (sub >= 21 && sub <= 34) {
            instruction.setLane(reader.readU8());
        } else if (sub >= 84 && sub <= 91) {
            readMemoryArgument(reader, instruction);
            instruction.setLane(reader.readU8());
        } else if (sub == 92 || sub == 93) {
            readMemoryArgument(reader, instruction);
        }
    }

    /**
     * Tells whether a SIMD sub-opcode exists in this specification version.
     * The gaps are reserved and the relaxed-SIMD codes above 254 belong to a
     * later proposal.
     * SIMD 하위 번호가 이 판본에 존재하는지 알려 준다. 빈 번호는 예약이며 254 초과의
     * Relaxed SIMD 번호는 뒤의 제안에 속한다.
     *
     * @param sub SIMD sub-opcode / SIMD 하위 번호
     * @return true for a defined opcode / 정의된 번호이면 true
     */
    private static boolean isDefinedSimdOpcode(int sub) {
        if (sub < 0 || sub > 254) {
            return false;
        }
        int[] gaps = { 154, 162, 165, 166, 175, 176, 178, 179, 180, 187, 194, 197, 198, 207, 208, 210, 211, 225, 237 };
        // 배정되지 않은 하위 opcode 인지 목록에서 찾는다.
        for (int index = 0; index < gaps.length; index++) {
            if (gaps[index] == sub) {
                return false;
            }
        }
        return true;
    }

    /**
     * Reads a memarg: alignment hint and offset.
     * memarg 를 읽는다: 정렬 힌트와 오프셋.
     *
     * @param reader body reader / 몸체 판독기
     * @param instruction instruction being filled / 채우는 명령
     */
    private static void readMemoryArgument(BinaryReader reader, Instruction instruction) {
        instruction.setA(reader.readU32());
        instruction.setB(reader.readU32());
    }

    /**
     * Reads a vector count bounded by the remaining bytes.
     * 남은 바이트로 제한한 벡터 개수를 읽는다.
     *
     * @param reader body reader / 몸체 판독기
     * @param minimumBytesPerElement minimum element size / 원소 최소 크기
     * @return safe count / 안전한 개수
     */
    private static int readBoundedCount(BinaryReader reader, int minimumBytesPerElement) {
        int count = reader.readVectorCount();
        if (count < 0 || count > reader.remaining() / minimumBytesPerElement) {
            throw new WasmMalformedException("Vector length exceeds input", reader.position());
        }
        return count;
    }
}
