package org.duckdns.hjow.swingwebpanel.video.vp9;

/** Finds VP9 inter motion predictors in current and previous frame grids. / 현재와 이전 프레임 격자에서 VP9 인터 움직임 예측 후보를 찾는다. */
final class Vp9MotionCandidates {

    /** Row/column search offsets for each block shape in VP9 block-size order. / VP9 블록 크기 순서에 따른 모양별 행·열 검색 오프셋. */
    private static final int[][] NEIGHBORS = {
        { -1, 0, 0, -1, -1, -1, -2, 0, 0, -2, -2, -1, -1, -2, -2, -2 },
        { -1, 0, 0, -1, -1, -1, -2, 0, 0, -2, -2, -1, -1, -2, -2, -2 },
        { -1, 0, 0, -1, -1, -1, -2, 0, 0, -2, -2, -1, -1, -2, -2, -2 },
        { -1, 0, 0, -1, -1, -1, -2, 0, 0, -2, -2, -1, -1, -2, -2, -2 },
        { 0, -1, -1, 0, 1, -1, -1, -1, 0, -2, -2, 0, -2, -1, -1, -2 },
        { -1, 0, 0, -1, -1, 1, -1, -1, -2, 0, 0, -2, -1, -2, -2, -1 },
        { -1, 0, 0, -1, -1, 1, 1, -1, -1, -1, -3, 0, 0, -3, -3, -3 },
        { 0, -1, -1, 0, 2, -1, -1, -1, -1, 1, 0, -3, -3, 0, -3, -3 },
        { -1, 0, 0, -1, -1, 2, -1, -1, 1, -1, -3, 0, 0, -3, -3, -3 },
        { -1, 1, 1, -1, -1, 2, 2, -1, -1, -1, -3, 0, 0, -3, -3, -3 },
        { 0, -1, -1, 0, 4, -1, -1, 2, -1, -1, 0, -3, -3, 0, 2, -1 },
        { -1, 0, 0, -1, -1, 4, 2, -1, -1, -1, -3, 0, 0, -3, -1, 2 },
        { -1, 3, 3, -1, -1, 4, 4, -1, -1, -1, -1, 0, 0, -1, -1, 6 }
    };
    /** Inter entropy context keyed by the sum of the two primary neighbors' counters. / 주위 두 이웃의 계수 합에 따른 인터 엔트로피 문맥. */
    private static final int[] CONTEXT = { 2, 3, 4, 1, 3, -1, 0, -1, -1, 5, 5, -1, 5, -1, -1, -1, -1, -1, 6 };

    /** Current frame width in mode-info cells. / 모드 정보 셀 단위의 현재 프레임 너비. */
    private final int columns;
    /** Current frame height in mode-info cells. / 모드 정보 셀 단위의 현재 프레임 높이. */
    private final int rows;
    /** Current frame reference sign biases. / 현재 프레임 참조의 부호 편향. */
    private final boolean[] bias;
    /** Whether the frame permits eighth-sample vectors. / 프레임이 1/8 표본 정밀도 벡터를 허용하는지 여부. */
    private final boolean highPrecision;
    /** Already decoded current-grid blocks. / 이미 복호한 현재 격자 블록. */
    private final Vp9BlockMode[] current;
    /** Previous frame grid when permitted by the frame flags. / 프레임 플래그가 허용하는 경우의 이전 프레임 격자. */
    private final Vp9BlockMode[] previous;
    /** Start of the current tile column in mode-info units. / 모드 정보 단위의 현재 타일 시작 열. */
    private int left;
    /** Exclusive end of the current tile column in mode-info units. / 모드 정보 단위의 현재 타일 끝 열(미포함). */
    private int right;

    /** Stores the current and optional previous tile mode grids. / 현재 및 선택적 이전 타일의 모드 격자를 보관한다.
     * @param header current frame flags / 현재 프레임 플래그
     * @param current live grid of decoded blocks / 복호한 블록의 현재 격자
     * @param previous previous frame grid or null / 이전 프레임 격자 또는 null
     */
    Vp9MotionCandidates(Vp9FrameHeader header, Vp9BlockMode[] current, Vp9BlockMode[] previous) {
        columns = (header.size.width + 7) >> 3;
        rows = (header.size.height + 7) >> 3;
        bias = header.signBias;
        highPrecision = header.highPrecision;
        this.current = current;
        this.previous = previous;
        right = columns;
    }

    /** Restricts spatial candidates to the current tile column. / 공간 이웃 후보를 현재 타일 열로 제한한다.
     * @param start first mode-info column / 첫 모드 정보 열
     * @param end exclusive last column / 마지막 열 다음 위치
     */
    void tileColumns(int start, int end) {
        left = start;
        right = end;
    }

    /** Lists two predictor slots and the corresponding inter mode context, following §6.5. / §6.5에 따라 두 예측 슬롯과 인터 모드 문맥을 나열한다. */
    static final class Selection {

        /** Best and second predictor, with zero filling any missing entry. / 첫째와 둘째 예측 후보, 빈 값은 0 벡터. */
        final Vp9MotionVector[] vectors = { Vp9MotionVector.ZERO, Vp9MotionVector.ZERO };
        /** Inter mode tree context. / 인터 모드 트리 문맥. */
        int context;
        /** Number of distinct vectors already accepted. / 이미 추가한 서로 다른 벡터 수. */
        private int count;

        /** Initializes an empty candidate list. / 빈 후보 목록을 초기화한다. */
        Selection() {
        }

        /** Adds an available, distinct vector to the list. / 유효하고 중복되지 않는 벡터를 목록에 추가한다.
         * @param vector candidate motion vector / 움직임 벡터 후보
         */
        void add(Vp9MotionVector vector) {
            if (count == 0 || (count == 1 && !same(vector, vectors[0]))) {
                vectors[count++] = vector;
            }
        }
    }

    /** Searches neighboring and previous blocks by reference identity. / 참조 이름을 기준으로 이웃 및 이전 화면 블록을 검색한다.
     * @param row block mode-info row / 블록의 모드 정보 행
     * @param column block mode-info column / 블록의 모드 정보 열
     * @param width coded block width / 부호화 블록 너비
     * @param height coded block height / 부호화 블록 높이
     * @param ref the desired reference name / 찾을 참조 이름
     * @param sub subblock index or -1 for a full block / 서브블록 번호 또는 블록 전체라면 -1
     * @return ranked predictors and entropy context / 순위가 매겨진 예측 후보와 엔트로피 문맥
     */
    Selection find(int row, int column, int width, int height, int ref, int sub) {
        int group = Integer.numberOfTrailingZeros(Math.min(width, height)) - 2;
        int[] offsets = NEIGHBORS[group * 3 + (width == height ? 0 : width < height ? 1 : 2)];
        Selection result = new Selection();
        int counter = 0;
        for (int i = 0; i < offsets.length; i += 2) { // 같은 참조인 현재 이웃을 먼저 찾는다.
            int dc = offsets[i + 1];
            Vp9BlockMode candidate = block(row + offsets[i], column + dc);
            if (candidate == null) {
                continue;
            }
            int index = 3;
            if (i < 4) {
                int mode = candidate.luma[3];
                counter += !candidate.inter ? 9 : mode == Vp9BlockMode.ZERO_MV ? 3 : mode == Vp9BlockMode.NEW_MV ? 1 : 0;
                if (sub >= 0) {
                    index = dc == 0 ? 2 + (sub & 1) : 1 + (sub & 2);
                }
            }
            addMatching(result, candidate, ref, index);
        }
        Vp9BlockMode prior = previous == null ? null : previous[row * columns + column];
        addMatching(result, prior, ref, 3);
        for (int i = 0; i < offsets.length && result.count < 2; i += 2) { // 다른 참조일 때는 부호 편향을 맞춘다.
            addDifferent(result, block(row + offsets[i], column + offsets[i + 1]), ref);
        }
        addDifferent(result, prior, ref);
        result.context = CONTEXT[counter];
        for (int i = 0; i < 2; i++) { // 블록 바깥까지 허용하는 후보 벡터의 여백을 적용한다.
            Vp9MotionVector mv = result.vectors[i];
            int x = clamp(mv.column, column, Math.max(width, 8) / 8, columns, 128);
            int y = clamp(mv.row, row, Math.max(height, 8) / 8, rows, 128);
            if (sub < 0 && (!highPrecision || Math.abs(x) >= 64 || Math.abs(y) >= 64)) {
                x = x / 2 * 2;
                y = y / 2 * 2;
            }
            result.vectors[i] = new Vp9MotionVector(y, x);
        }
        return result;
    }

    /** Prioritizes already decoded subblocks within the current block. / 현재 블록 안에서 이미 해독한 서브블록을 우선한다.
     * @param outside candidates from the surrounding blocks / 주변 블록에서 얻은 후보
     * @param decoded decoded motion vectors in the current block / 현재 블록에서 복호한 움직임 벡터
     * @param sub current subblock index / 현재 서브블록 번호
     * @return nearest and near subblock predictors / 서브블록의 첫째와 둘째 예측 후보
     */
    static Selection forSubblock(Selection outside, Vp9MotionVector[] decoded, int sub) {
        if (sub == 0) {
            return outside;
        }
        Selection selected = new Selection();
        if (sub == 3) { // 네 번째 서브블록은 아래·위의 복호된 벡터를 먼저 사용한다.
            selected.add(decoded[2]);
            selected.add(decoded[1]);
        }
        selected.add(decoded[0]);
        selected.add(outside.vectors[0]);
        selected.add(outside.vectors[1]);
        return selected;
    }

    /** Locates an available mode cell in the current single tile. / 현재 단일 타일에서 유효한 모드 셀을 찾는다.
     * @param row candidate row / 후보 행
     * @param column candidate column / 후보 열
     * @return decoded neighbor or null / 복호한 이웃 또는 null
     */
    private Vp9BlockMode block(int row, int column) {
        return row < 0 || row >= rows || column < left || column >= right ? null : current[row * columns + column];
    }

    /** Adds the first exact reference match of a block. / 한 블록에서 참조가 일치하는 첫 후보를 추가한다.
     * @param result target candidate list / 후보를 담을 목록
     * @param mode decoded neighbor / 복호한 이웃
     * @param ref wanted reference name / 찾을 참조 이름
     * @param sub subblock index / 서브블록 번호
     */
    private static void addMatching(Selection result, Vp9BlockMode mode, int ref, int sub) {
        if (mode != null && mode.inter) {
            if (mode.first == ref) {
                result.add(mode.motion[0][sub]);
            } else if (mode.second == ref) {
                result.add(mode.motion[1][sub]);
            }
        }
    }

    /** Adds predictors using a different reference after normalizing their sign biases. / 다른 참조의 부호 편향을 맞춰 후보를 추가한다.
     * @param result target candidate list / 후보를 담을 목록
     * @param mode decoded neighbor / 복호한 이웃
     * @param ref wanted reference name / 찾을 참조 이름
     */
    private void addDifferent(Selection result, Vp9BlockMode mode, int ref) {
        if (mode == null || !mode.inter) {
            return;
        }
        Vp9MotionVector first = mode.motion[0][3];
        if (mode.first != ref) {
            result.add(scale(first, mode.first, ref));
        }
        if (mode.second != 0 && mode.second != ref && !same(mode.motion[1][3], first)) {
            result.add(scale(mode.motion[1][3], mode.second, ref));
        }
    }

    /** Negates a candidate if the direction of its reference differs. / 참조 방향이 다르면 후보의 부호를 반대로 바꾼다.
     * @param vector original vector / 원래 벡터
     * @param from original reference name / 원래 참조 이름
     * @param target target reference name / 목표 참조 이름
     * @return adjusted vector / 조정한 벡터
     */
    private Vp9MotionVector scale(Vp9MotionVector vector, int from, int target) {
        return bias[from - 1] == bias[target - 1] ? vector : new Vp9MotionVector(-vector.row, -vector.column);
    }

    /** Clamps a candidate to the current frame and motion border. / 현재 프레임과 움직임 벡터 여백으로 후보 범위를 제한한다.
     * @param value component to clamp / 범위를 제한할 성분
     * @param start block start in mode-info cells / 모드 정보 셀 단위 블록의 시작
     * @param extent block extent in mode-info cells / 모드 정보 셀 단위 블록의 크기
     * @param frameExtent frame extent in mode-info cells / 모드 정보 셀 단위 프레임 크기
     * @param border allowed border in motion-vector units / 움직임 벡터 단위의 허용 여백
     * @return clipped component / 범위를 제한한 성분
     */
    private static int clamp(int value, int start, int extent, int frameExtent, int border) {
        return Math.max(-start * 64 - border, Math.min((frameExtent - start - extent) * 64 + border, value));
    }

    /** Compares two candidate components. / 후보 벡터 두 개의 성분을 비교한다.
     * @param a first candidate / 첫 후보
     * @param b second candidate / 둘째 후보
     * @return whether both components match / 두 성분이 모두 일치하는지 여부
     */
    private static boolean same(Vp9MotionVector a, Vp9MotionVector b) {
        return a.row == b.row && a.column == b.column;
    }
}
