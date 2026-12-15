package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Decodes one JPEG XR primary or alpha tile plane in macroblock order.
 * JPEG XR 기본 또는 알파 타일 평면 하나를 매크로블록 순서대로 복호한다. */
final class JpegXrTileDecoder {
    /** Plane settings used by the entropy and dequantization steps. / 엔트로피 해석과 역양자화에 사용하는 평면 설정. */
    private final JpegXrPlaneHeader plane;
    /** Packet inputs shared by the color and interleaved alpha tile planes. / 색·교차 알파 타일 평면이 공유하는 패킷 입력. */
    private final JpegXrTilePackets packets;
    /** The selected plane's tile-level quantizers. / 선택한 평면의 타일 양자화 지수. */
    private final JpegXrTileHeader.PlaneQuantizers quantizers;
    /** Adaptive DC context for this plane. / 현재 평면의 적응 DC 문맥. */
    private final JpegXrDcCoding dcReader;
    /** Adaptive low-pass context, absent for DC-only planes. / 적응 저역 문맥. DC 전용 평면이면 없음. */
    private final JpegXrLowpassCoding lowpass;
    /** Adaptive high-pass context, absent if the plane omits high-pass. / 적응 고역 문맥. 평면이 고역을 생략하면 없음. */
    private final JpegXrHighpassCoding highpass;
    /** First output component index for this plane. / 현재 평면의 첫 출력 성분 번호. */
    private final int componentOffset;
    /** Output sample stride at full resolution. / 전체 해상도의 출력 표본 행 간격. */
    private final int stride;
    /** Intermediate DC block stride at full resolution. / 전체 해상도에서 중간 DC 블록의 행 간격. */
    private final int blockStride;
    /** Column of the tile start in macroblocks. / 매크로블록 단위 타일 시작 열. */
    private final int tileX;
    /** Row of the tile start in macroblocks. / 매크로블록 단위 타일 시작 행. */
    private final int tileY;
    /** Previous macroblock row's reconstructed DC coefficients. / 이전 매크로블록 행에서 복원한 DC 계수. */
    private final int[][] previous;
    /** Previous DC values to the left of the preceding row's current macroblock. / 이전 행에서 현재 매크로블록의 왼쪽에 위치한 DC 값. */
    private final int[] diagonal;
    /** Current macroblock's DC coefficients. / 현재 매크로블록의 DC 계수. */
    private final int[] dc;
    /** Current macroblock's raster low-pass coefficients by component. / 현재 매크로블록의 성분별 행 우선 저역 계수. */
    private final int[][] lp;
    /** Current macroblock's raster high-pass block coefficients by component. / 현재 매크로블록의 성분별 행 우선 고역 블록 계수. */
    private final int[][] hp;
    /** Dequantization multipliers of the DC band by component. / DC 밴드의 성분별 역양자화 배율. */
    private final int[] dcMultipliers;
    /** Coefficients and samples for the first inverse transform. / 첫 역변환의 계수와 표본. */
    private final long[] first = new long[16];
    /** Workspace for the transform. / 역변환용 임시 배열. */
    private final long[] scratch = new long[16];

    /** Initializes one tile plane and allocates its entropy and prediction state.
     * 타일 평면 하나를 초기화하고 엔트로피와 예측 상태를 확보한다.
     * @param stream containing image stream / 평면이 들어 있는 영상 스트림
     * @param packets opened packets for the tile / 타일에서 열어 둔 패킷
     * @param column spatial tile column / 공간 타일의 열
     * @param row spatial tile row / 공간 타일의 행
     * @param stride width of the coded sample plane / 부호화 표본 평면 폭
     * @param alpha whether to read the interleaved alpha plane / 교차 저장 알파 평면을 읽을지 여부
     * @throws MediaException if the plane's coefficient state cannot be supported / 평면의 계수 상태를 지원할 수 없으면 발생 */
    JpegXrTileDecoder(JpegXrCodestream stream, JpegXrTilePackets packets, int column, int row, int stride, boolean alpha)
            throws MediaException {
        this.packets = packets;
        this.stride = stride;
        blockStride = stride / 4;
        plane = alpha ? stream.alpha : stream.primary;
        quantizers = alpha ? packets.alpha : packets.primary;
        componentOffset = alpha ? stream.primary.components : 0;
        tileX = stream.image.tileColumns[column];
        tileY = stream.image.tileRows[row];
        int width = stream.image.tileColumns[column + 1] - tileX;
        int components = plane.components;
        dcReader = new JpegXrDcCoding(plane.components, plane.color);
        lowpass = quantizers.lowpass == null ? null : new JpegXrLowpassCoding(width, components, plane.color);
        highpass = quantizers.highpass == null ? null : new JpegXrHighpassCoding(width, components, plane.color);
        lp = lowpass == null ? null : new int[components][];
        hp = highpass == null ? null : new int[components][];
        previous = new int[width][components];
        diagonal = new int[components];
        dc = new int[components];
        dcMultipliers = new int[components];
        // 밝기 성분과 색차 성분의 역양자화에는 서로 다른 이동량을 사용한다.
        for (int i = 0; i < components; i++) {
            dcMultipliers[i] = JpegXrTransform.quantizer(quantizers.dc[i], plane.scaled, i == 0 ? 1 : 0);
            int blockCount = 16 / plane.sampleIntervalX(i) / plane.sampleIntervalY(i);
            if (lp != null) {
                lp[i] = new int[blockCount];
            }
            if (hp != null) {
                hp[i] = new int[blockCount * 16];
            }
        }
    }

    /** Reads one macroblock and stores its dequantized high-pass blocks and first-transform samples.
     * 매크로블록 하나를 읽고 역양자화한 고역 블록과 첫 역변환의 표본을 저장한다.
     * @param x macroblock column within the tile / 타일 내 매크로블록 열
     * @param y macroblock row within the tile / 타일 내 매크로블록 행
     * @param blockDc intermediate plane of reconstructed DC blocks / 복원한 DC 블록의 중간 평면
     * @param samples padded plane holding the dequantized high-pass coefficients / 역양자화한 고역 계수를 보관하는 여백 포함 평면
     * @throws MediaException if syntax is corrupt or if decoded coefficients overflow / 구문이 손상되거나 복호 계수 범위를 넘으면 발생 */
    void read(int x, int y, int[][] blockDc, int[][] samples) throws MediaException {
        int lpIndex = lowpass == null ? 0 : quantizers.lowpass.readIndex(packets.lowpass);
        int hpIndex = highpass == null ? 0 : quantizers.highpass.readIndex(packets.highpass);
        int[] top = previous[x];
        int[] left = x == 0 ? null : previous[x - 1];
        dcReader.readMacroblock(packets.dc, dc, x, previous.length);
        int direction = JpegXrDcPrediction.restore(dc, left, y == 0 ? null : top, diagonal, plane.color);
        System.arraycopy(top, 0, diagonal, 0, plane.components);
        System.arraycopy(dc, 0, top, 0, plane.components);
        int[] lpIndices = quantizers.dc;
        // DC 예측 방향과 양자화 집합을 확인한 뒤 저역 계수를 복원한다.
        if (lowpass != null) {
            lowpass.readMacroblock(packets.lowpass, lp, x, direction, lpIndex);
            if (quantizers.lowpass.sets != null) {
                lpIndices = quantizers.lowpass.sets[lpIndex];
            }
        }
        if (highpass != null) {
            readHighpass(x, y, hpIndex, lpIndices, samples);
        }
        // 각 성분의 DC와 저역에서 부호화 표본 간격에 맞는 중간 표본을 복원한다.
        for (int i = 0; i < plane.components; i++) {
            Arrays.fill(first, 0);
            first[0] = (long) dc[i] * dcMultipliers[i];
            if (lp != null) {
                int lpMultiplier = JpegXrTransform.quantizer(lpIndices[i], plane.scaled, i == 0 ? 1 : 0);
                // DC가 차지한 처음 위치를 제외하고 저역 역양자화 값을 채운다.
                for (int k = 1; k < lp[i].length; k++) {
                    first[k] = (long) lp[i][k] * lpMultiplier;
                }
            }
            int sampleX = plane.sampleIntervalX(i);
            int sampleY = plane.sampleIntervalY(i);
            int blockWidth = 4 / sampleX;
            int blockHeight = 4 / sampleY;
            if (blockWidth == 4) {
                JpegXrTransform.inverse4x4(first, scratch);
            } else {
                JpegXrTransform.inverseChroma(first, blockHeight);
            }
            int rescale = i > 0 && plane.scaled ? 2 : 1;
            int[] blocks = blockDc[componentOffset + i];
            int planeStride = blockStride / sampleX;
            int offset = (tileY + y) * planeStride * blockHeight + (tileX + x) * blockWidth;
            // 각 4×4 화소 블록의 두 번째 단계 DC 계수를 기록한다.
            for (int block = 0; block < blockWidth * blockHeight; block++) {
                blocks[offset + (block / blockWidth) * planeStride + block % blockWidth] = JpegXrOverlap.sample(first[block] * rescale);
            }
        }
    }

    /** Decodes, predicts and dequantizes the macroblock's high-pass coefficients.
     * 매크로블록의 고역 계수를 복호하고 예측해 역양자화한다.
     * @param x macroblock column within the tile / 타일 내 매크로블록 열
     * @param y macroblock row within the tile / 타일 내 매크로블록 행
     * @param hpIndex selected high-pass quantizer set index / 선택한 고역 양자화 집합의 번호
     * @param lpIndices low-pass quantizer indices for reuse / 재사용할 수 있는 저역 양자화 지수
     * @param samples padded plane holding the dequantized high-pass coefficients / 역양자화한 고역 계수를 보관하는 여백 포함 평면
     * @throws MediaException if decoding or prediction fails / 복호 또는 예측이 실패하면 발생 */
    private void readHighpass(int x, int y, int hpIndex, int[] lpIndices, int[][] samples) throws MediaException {
        int direction = JpegXrHighpassCoding.direction(lp, plane.color);
        JpegXrBits flex = plane.bands > 3 ? packets.flex : null;
        highpass.read(packets.highpass, flex, packets.trim, x, y, direction, hp);
        int[] indices = quantizers.highpass.sets == null ? lpIndices : quantizers.highpass.sets[hpIndex];
        // 각 성분의 하위 블록 수에 맞춰 좌표를 구하고 공통 방향과 성분별 양자화 배율을 적용한다.
        for (int i = 0; i < plane.components; i++) {
            int dx = plane.sampleIntervalX(i);
            int dy = plane.sampleIntervalY(i);
            int planeStride = stride / dx;
            int blockWidth = 4 / dx;
            int start = (tileY + y) * planeStride * (16 / dy) + (tileX + x) * (16 / dx);
            JpegXrHighpassCoding.predict(hp[i], blockWidth, direction);
            int multiplier = JpegXrTransform.quantizer(indices[i], plane.scaled, 1);
            storeHighpass(hp[i], samples[componentOffset + i], start, planeStride, blockWidth, multiplier);
        }
    }

    /** Stores dequantized high-pass coefficients at their second-transform positions.
     * 고역 계수를 역양자화해 두 번째 역변환에 쓰이는 위치에 저장한다.
     * @param values raster-ordered high-pass blocks / 행 우선 순서의 고역 블록
     * @param samples padded plane used for coefficients and later for pixels / 계수를 저장한 뒤 화소를 담는 여백 포함 평면
     * @param start first coded sample position of the macroblock / 매크로블록의 처음 부호화 표본 위치
     * @param planeStride sample stride in this component / 현재 성분의 표본 행 간격
     * @param blockWidth subblocks per row of the macroblock / 매크로블록 각 행의 하위 블록 개수
     * @param multiplier selected high-pass quantizer multiplier / 선택한 고역 양자화 배율
     * @throws MediaException if a dequantized coefficient overflows / 역양자화 계수의 범위를 넘으면 발생 */
    private static void storeHighpass(int[] values, int[] samples, int start, int planeStride, int blockWidth, int multiplier)
            throws MediaException {
        // 고역 블록의 위치를 두 번째 역변환이 적용될 화소 좌표로 옮긴다.
        for (int block = 0; block < values.length / 16; block++) {
            int offset = start + ((block / blockWidth) * planeStride + block % blockWidth) * 4;
            // 블록의 첫 자리에 들어가는 DC는 중간 평면에서 별도로 읽는다.
            for (int i = 1; i < 16; i++) {
                samples[offset + (i >>> 2) * planeStride + (i & 3)] =
                        JpegXrCoefficientModel.checked((long) values[block * 16 + i] * multiplier);
            }
        }
    }
}
