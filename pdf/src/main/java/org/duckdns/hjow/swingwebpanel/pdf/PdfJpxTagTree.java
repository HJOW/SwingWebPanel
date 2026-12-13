package org.duckdns.hjow.swingwebpanel.pdf;

/** Tracks a JPEG 2000 tag tree's partial values across precinct packets. / 프리싱트 패킷에 걸친 JPEG 2000 태그 트리의 부분 값을 추적한다. */
final class PdfJpxTagTree {
    /** Limit on leaves to bound storage for a single precinct's tree. / 프리싱트 트리 하나의 저장소를 제한하는 리프 수 상한. */
    private static final int MAX_LEAVES = 262144;
    /** Exclusive tag value limit covering 37 magnitude planes and 255 ROI shift planes. / 크기 평면 37개와 ROI 이동 평면 255개를 포함하는 제외 태그 상한. */
    static final int PLANE_LIMIT = 293;
    /** Width of each tag tree level, leaf row first. / 리프 행부터 저장한 각 태그 트리 단계의 너비. */
    private final int[] widths;
    /** Offset of each level's first node into the shared node array. / 공유 노드 배열에서 각 단계의 첫 노드 위치. */
    private final int[] offsets;
    /** Current lower bounds for unresolved nodes and bitwise complements of confirmed values. / 확정 전 노드의 하한값 또는 확정값의 비트 단위 반전. */
    private final int[] nodes;
    /** Height at the leaf level. / 리프 단계의 높이. */
    private final int height;

    /** Starts a tag tree sized for the precinct's code blocks of one band. / 한 프리싱트의 한 서브밴드에 속하는 코드 블록 개수에 맞춰 태그 트리를 시작한다.
     * @param width number of leaf columns / 리프 열 수
     * @param height number of leaf rows / 리프 행 수
     * @throws PdfException on empty or overly large dimensions / 치수가 비어 있거나 너무 클 때
     */
    PdfJpxTagTree(int width, int height) throws PdfException {
        if (width <= 0 || height <= 0 || (long) width * height > MAX_LEAVES) {
            throw PdfLexer.limit("Invalid PDF JPEG 2000 tag tree dimensions", 0);
        }
        this.height = height;
        int levels = 1;
        int total = 0;
        int columns = width;
        int rows = height;
        // 루트에 닿을 때까지 각 축을 반으로 올림해 전체 노드 수를 계산한다.
        while (columns != 1 || rows != 1) {
            total += columns * rows;
            columns = (columns + 1) >>> 1;
            rows = (rows + 1) >>> 1;
            levels++;
        }
        nodes = new int[total + 1];
        widths = new int[levels];
        offsets = new int[levels];
        int offset = 0;
        // 단계마다 너비와 노드 시작 위치를 보관한다.
        for (int depth = 0; depth < levels; depth++) {
            widths[depth] = width;
            offsets[depth] = offset;
            offset += width * height;
            width = (width + 1) >>> 1;
            height = (height + 1) >>> 1;
        }
    }

    /** Reads the leaf's value if below the exclusive threshold and retains partial information. / 리프 값이 상한 미만이면 읽고 확정되지 않은 하한도 보존한다.
     * @param column leaf column in this precinct's band / 프리싱트 서브밴드의 리프 열
     * @param row leaf row in this precinct's band / 프리싱트 서브밴드의 리프 행
     * @param limit exclusive threshold to test for the leaf / 리프에 적용할 제외 상한
     * @param input current packet header bits / 현재 패킷 머리부 비트
     * @return confirmed value below the threshold, or negative if no value can be that small / 상한 미만의 확정값, 그보다 작은 값이 불가능하면 음수
     * @throws PdfException if the input ends before a decision can be reached / 판단에 필요한 데이터가 잘렸을 때
     */
    int below(int column, int row, int limit, PdfJpxPacketBits input) throws PdfException {
        if (column < 0 || row < 0 || column >= widths[0] || row >= height || limit <= 0 || limit > PLANE_LIMIT) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 tag tree query", 0);
        }
        int lower = 0;
        // 루트부터 내려가며 부모의 확정값 또는 이미 알려진 하한을 자식에 전달한다.
        for (int level = widths.length - 1; level >= 0; level--) {
            int index = offsets[level] + (row >>> level) * widths[level] + (column >>> level);
            int state = nodes[index];
            if (state < 0) {
                lower = ~state;
            } else {
                lower = Math.max(lower, state);
                // 0은 현재 하한보다 큰 값, 1은 현재 값의 확정을 뜻한다.
                while (lower < limit) {
                    if (input.bit() != 0) {
                        nodes[index] = ~lower;
                        break;
                    }
                    lower++;
                }
                if (nodes[index] >= 0) {
                    nodes[index] = lower;
                }
            }
            if (lower >= limit) {
                return -1;
            }
        }
        return lower;
    }
}
