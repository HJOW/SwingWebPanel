package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * One decoded function body (Core §5.5.13): local variable groups and the raw
 * expression bytes. Local groups are kept compressed so a huge declared count
 * cannot allocate a huge array during decoding; the total is checked to fit a
 * Java int. The expression is decoded into instructions by the instruction
 * reader.
 * <p>
 * 해석한 함수 몸체 하나(Core §5.5.13)이다. 지역 변수 그룹과 원시 식 바이트를 담는다.
 * 선언된 개수가 커도 해석 중 거대한 배열을 할당하지 않도록 그룹을 압축한 채 보관하며,
 * 합계가 Java int 범위인지 확인한다. 식은 명령 판독기가 명령어로 해석한다.
 */
public final class FunctionBody {
    /** Number of locals in each group. / 그룹마다의 지역 변수 수. */
    private final int[] groupCounts;

    /** Type of each local group. / 그룹마다의 지역 변수 타입. */
    private final ValueType[] groupTypes;

    /** Total number of locals, checked to fit an int. / int 범위임을 확인한 전체 지역 변수 수. */
    private final int localCount;

    /** Raw expression bytes including the final end opcode. / 마지막 end 명령을 포함한 원시 식 바이트. */
    private final byte[] expression;

    /**
     * Creates a function body and checks the local total.
     * 함수 몸체를 만들고 지역 변수 합계를 확인한다.
     *
     * @param groupCounts locals per group / 그룹별 지역 변수 수
     * @param groupTypes type per group / 그룹별 타입
     * @param localCount checked total / 확인한 합계
     * @param expression raw expression bytes / 원시 식 바이트
     */
    public FunctionBody(int[] groupCounts, ValueType[] groupTypes, int localCount, byte[] expression) {
        this.groupCounts = groupCounts.clone();
        this.groupTypes = groupTypes.clone();
        this.localCount = localCount;
        this.expression = expression.clone();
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
     * Returns a copy of the raw expression bytes.
     * 원시 식 바이트의 복사본을 반환한다.
     *
     * @return expression bytes / 식 바이트
     */
    public byte[] getExpression() {
        return expression.clone();
    }
}
