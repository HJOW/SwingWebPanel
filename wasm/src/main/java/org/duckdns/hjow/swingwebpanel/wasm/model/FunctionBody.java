package org.duckdns.hjow.swingwebpanel.wasm.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One decoded function body (Core §5.5.13): local variable groups and decoded
 * instructions. Local groups are kept compressed so a huge declared count
 * cannot allocate a huge array during decoding; the total is checked to fit a
 * Java int.
 * <p>
 * 해석한 함수 몸체 하나(Core §5.5.13)이다. 지역 변수 그룹과 해석한 명령을 담는다.
 * 선언된 개수가 커도 해석 중 거대한 배열을 할당하지 않도록 그룹을 압축한 채 보관하며,
 * 합계가 Java int 범위인지 확인한다.
 */
public final class FunctionBody {
    /** Number of locals in each group. / 그룹마다의 지역 변수 수. */
    private final int[] groupCounts;

    /** Type of each local group. / 그룹마다의 지역 변수 타입. */
    private final ValueType[] groupTypes;

    /** Total number of locals, checked to fit an int. / int 범위임을 확인한 전체 지역 변수 수. */
    private final int localCount;

    /** Encoded size in bytes. / 부호화 크기(바이트). */
    private final int byteSize;

    /** Decoded instructions including the final end. / 마지막 end 를 포함한 해석한 명령. */
    private final List<Instruction> instructions;

    /**
     * Creates a function body.
     * 함수 몸체를 만든다.
     *
     * @param groupCounts locals per group / 그룹별 지역 변수 수
     * @param groupTypes type per group / 그룹별 타입
     * @param localCount checked total / 확인한 합계
     * @param instructions decoded instructions / 해석한 명령
     */
    public FunctionBody(int[] groupCounts, ValueType[] groupTypes, int localCount, List<Instruction> instructions) {
        this(groupCounts, groupTypes, localCount, instructions, 0);
    }

    /**
     * Creates a function body that remembers its encoded size.
     * 부호화한 크기를 기억하는 함수 몸체를 만든다.
     *
     * @param groupCounts locals per group / 그룹별 지역 변수 수
     * @param groupTypes type per group / 그룹별 타입
     * @param localCount checked total / 확인한 합계
     * @param instructions decoded instructions / 해석한 명령
     * @param byteSize size of the body in the binary / 바이너리 안의 몸체 크기
     */
    public FunctionBody(int[] groupCounts, ValueType[] groupTypes, int localCount, List<Instruction> instructions,
            int byteSize) {
        this.groupCounts = groupCounts.clone();
        this.groupTypes = groupTypes.clone();
        this.localCount = localCount;
        this.instructions = Collections.unmodifiableList(new ArrayList<Instruction>(instructions));
        this.byteSize = byteSize;
    }

    /** Returns the encoded size of the body, including the local declarations. / 지역 변수 선언을 포함한 몸체의 부호화 크기를 반환한다.
     * @return byte size / 바이트 크기 */
    public int getByteSize() {
        return byteSize;
    }

    /**
     * Returns the number of local groups.
     * 지역 변수 그룹 수를 반환한다.
     *
     * @return group count / 그룹 수
     */
    public int getGroupCount() {
        return groupCounts.length;
    }

    /**
     * Returns one group's local count.
     * 한 그룹의 지역 변수 수를 반환한다.
     *
     * @param index group index / 그룹 위치
     * @return local count / 지역 변수 수
     */
    public int getGroupCount(int index) {
        return groupCounts[index];
    }

    /**
     * Returns one group's type.
     * 한 그룹의 타입을 반환한다.
     *
     * @param index group index / 그룹 위치
     * @return group type / 그룹 타입
     */
    public ValueType getGroupType(int index) {
        return groupTypes[index];
    }

    /**
     * Returns the total number of locals.
     * 전체 지역 변수 수를 반환한다.
     *
     * @return local count / 지역 변수 수
     */
    public int getLocalCount() {
        return localCount;
    }

    /**
     * Returns the read-only decoded instructions.
     * 읽기 전용 해석 명령을 반환한다.
     *
     * @return instruction list ending with end / end 로 끝나는 명령 목록
     */
    public List<Instruction> getInstructions() {
        return instructions;
    }
}
