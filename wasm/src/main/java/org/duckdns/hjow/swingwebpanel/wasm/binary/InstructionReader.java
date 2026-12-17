package org.duckdns.hjow.swingwebpanel.wasm.binary;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;

/**
 * Decodes WebAssembly instruction sequences (Core §5.4) from a bounded reader.
 * The expression reader builds a flat instruction list and links each
 * {@code block}, {@code loop} and {@code if} to its matching {@code else} and
 * {@code end}. Immediate operands of the opcode families are added by the
 * dedicated decoding steps.
 * <p>
 * 범위가 제한된 판독기에서 WebAssembly 명령 열(Core §5.4)을 해석한다.
 * 식 판독기는 평면 명령 목록을 만들고 각 {@code block}·{@code loop}·{@code if} 를
 * 짝이 맞는 {@code else}·{@code end} 와 연결한다. opcode 계열의 즉시값은 전용
 * 해석 단계에서 추가한다.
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
        while (true) {
            int position = reader.position();
            int opcode = reader.readU8();
            Instruction instruction = new Instruction(opcode);
            int index = instructions.size();
            if (opcode == Instruction.BLOCK || opcode == Instruction.LOOP || opcode == Instruction.IF) {
                instruction.setBlockType(reader.readS33());
                open.add(Integer.valueOf(index));
            } else if (opcode == Instruction.ELSE) {
                if (open.isEmpty()) {
                    throw new WasmMalformedException("Misplaced else", position);
                }
                Instruction opener = instructions.get(open.get(open.size() - 1).intValue());
                if (opener.getOpcode() != Instruction.IF || opener.getMatch() != -1) {
                    throw new WasmMalformedException("Misplaced else", position);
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
            } else if (opcode != Instruction.NOP && opcode != Instruction.UNREACHABLE) {
                throw new WasmMalformedException("Unsupported opcode 0x" + Integer.toHexString(opcode), position);
            }
            instructions.add(instruction);
        }
    }
}
