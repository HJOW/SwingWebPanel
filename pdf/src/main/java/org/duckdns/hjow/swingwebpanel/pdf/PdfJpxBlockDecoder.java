package org.duckdns.hjow.swingwebpanel.pdf;

/** Reconstructs one JPEG 2000 coefficient block from its coding passes. / 부호화 패스에서 JPEG 2000 계수 블록 하나를 복원한다. */
final class PdfJpxBlockDecoder {
    /** Flag for coefficients visited by the current significance propagation pass. / 현재 유의성 전파 패스에서 방문한 계수 플래그. */
    private static final int VISITED = 1;
    /** Flag for coefficients with a previously decoded refinement bit. / 앞서 복원한 크기 보정 비트가 있는 계수 플래그. */
    private static final int REFINED = 2;
    /** Maximum unshifted magnitude planes from the exponent and guard fields. / 지수와 보호 필드가 허용하는 이동 전 크기 평면 상한. */
    private static final int MAX_MAGNITUDE_PLANES = 37;

    /** Coefficient columns in the code block. / 코드 블록의 계수 열 수. */
    private final int width;
    /** Coefficient rows in the code block. / 코드 블록의 계수 행 수. */
    private final int height;
    /** Signed twice-midpoint of each coefficient reconstructed so far. / 현재까지 복원한 계수 구간의 부호 있는 두 배 중점. */
    private final long[] coefficients;
    /** Significance pass tracking and prior refinement status, indexed by coefficient. / 계수별 유의성 패스 방문 및 이전 크기 보정 상태. */
    private final byte[] flags;
    /** Neighborhood model over the current coefficients. / 현재 계수로 문맥을 구하는 이웃 모델. */
    private final PdfJpxBlockContexts contexts;
    /** Adaptive probability states for this block. / 이 블록의 적응 확률 상태. */
    private final byte[] probability = new byte[PdfJpxBlockContexts.COUNT];
    /** Current arithmetic codeword input. / 현재 산술 부호어 입력. */
    private PdfMqDecoder mq;
    /** Current literal codeword input when bypassing MQ. / MQ 우회 중 읽는 현재 원시 부호어 입력. */
    private PdfJpxRawDecoder raw;
    /** Power of two for the bit-plane currently being decoded. / 해석 중인 비트 평면을 나타내는 2의 거듭제곱. */
    private long plane;

    /** Allocates the state for the block and its context model. / 블록의 상태와 문맥 모델을 할당한다.
     * @param width number of coefficient columns / 계수 열 수
     * @param height number of coefficient rows / 계수 행 수
     * @param orientation sub-band orientation / 서브밴드 방향
     * @param causal whether to use vertically causal contexts / 수직 인과 문맥을 쓸지 여부
     */
    private PdfJpxBlockDecoder(int width, int height, int orientation, boolean causal) {
        this.width = width;
        this.height = height;
        coefficients = new long[width * height];
        flags = new byte[coefficients.length];
        contexts = new PdfJpxBlockContexts(coefficients, width, height, orientation, causal);
        PdfJpxBlockContexts.reset(probability);
    }

    /** Decodes the block using its declared number of magnitude planes. / 선언한 크기 평면 수를 사용해 코드 블록을 복원한다.
     * @param block codewords and their pass counts / 부호어와 각 부호어의 패스 수
     * @param magnitudePlanes magnitude bit planes signalled for this band / 이 서브밴드에 선언한 크기 비트 평면 수
     * @param orientation orientation from the sub-band layout / 서브밴드 배치의 방향
     * @param style coding flags from COD or COC / COD 또는 COC의 부호화 플래그
     * @return signed fixed-point values with one fractional bit / 소수부 비트 하나를 갖는 부호 있는 고정소수점 값
     * @throws PdfException on invalid planes, segment data or termination / 평면·세그먼트 데이터 또는 종료가 잘못되었을 때
     */
    static long[] decode(PdfJpxPackets.Block block, int magnitudePlanes, int orientation, int style) throws PdfException {
        return decode(block, magnitudePlanes, orientation, style, 0);
    }

    /** Decodes a code block and restores the ROI coefficient bit positions. / 코드 블록을 복원하고 ROI 계수의 비트 위치를 복구한다.
     * @param block codewords and their pass counts / 부호어와 각 부호어의 패스 수
     * @param magnitudePlanes unshifted magnitude bit-plane count / 이동 전 크기 비트 평면 수
     * @param orientation orientation from the sub-band layout / 서브밴드 배치의 방향
     * @param style coding flags from COD or COC / COD 또는 COC의 부호화 플래그
     * @param roiShift additional magnitude planes from RGN / RGN의 추가 크기 평면 수
     * @return signed values with one fractional bit after reversing Maxshift / Maxshift 복구 뒤 소수부 비트 하나를 가진 부호 있는 값
     * @throws PdfException on invalid magnitude planes, segment data or termination / 크기 평면·세그먼트 데이터 또는 종료가 잘못되었을 때
     */
    static long[] decode(PdfJpxPackets.Block block, int magnitudePlanes, int orientation, int style, int roiShift)
            throws PdfException {
        int planes = magnitudePlanes + roiShift - block.zeroPlanes;
        if (magnitudePlanes < 1 || magnitudePlanes > MAX_MAGNITUDE_PLANES || roiShift < 0 || roiShift > 255
                || planes <= 0 || block.passes < 1 || block.passes > 3 * planes - 2) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 code block magnitude or pass count", 0);
        }
        // 아직 코딩하지 않은 아래 평면은 이동량으로 남겨 255비트 ROI도 long 범위에서 읽는다.
        int codedPlanes = 1 + (block.passes + 1) / 3;
        int omitted = planes - codedPlanes;
        PdfJpxBlockDecoder decoder = new PdfJpxBlockDecoder(block.bounds.width(), block.bounds.height(), orientation, (style & 8) != 0);
        decoder.read(block, codedPlanes, style, omitted == 0);
        decoder.restoreScale(omitted, magnitudePlanes, roiShift);
        return decoder.coefficients;
    }

    /** Runs the pass scheduler from the most significant coded plane down. / 부호화된 최상위 평면에서 낮은 평면으로 패스를 실행한다.
     * @param block code block with ordered codewords / 부호어 순서가 정해진 코드 블록
     * @param planes number of planes addressed by actual passes / 실제 패스가 다루는 평면 수
     * @param style code-block style flags / 코드 블록 설정 플래그
     * @param completePlanes true when the coded planes can reach the final magnitude plane / 부호화한 평면이 마지막 크기 평면에 도달할 수 있으면 true
     * @throws PdfException when a codeword segment is malformed / 부호어 세그먼트가 잘못되었을 때
     */
    private void read(PdfJpxPackets.Block block, int planes, int style, boolean completePlanes) throws PdfException {
        plane = 1L << (planes - 1);
        int pass = 2;
        // 부호어마다 산술 레지스터를 다시 시작하고 패스 순번과 확률 문맥은 이어간다.
        for (PdfJpxPackets.Codeword word : block.codewords) {
            byte[] bytes = word.bytes();
            if (word.raw) {
                raw = new PdfJpxRawDecoder(bytes);
                mq = null;
            } else {
                mq = new PdfMqDecoder(bytes, 0, bytes.length);
                raw = null;
            }
            // 최상위의 첫 정리 뒤에는 유의성 전파·크기 보정·정리를 반복한다.
            for (int p = 0; p < word.passes; p++) {
                switch (pass) {
                    case 0:
                        propagate();
                        pass = 1;
                        break;
                    case 1:
                        refine();
                        pass = 2;
                        break;
                    default:
                        if (mq == null) {
                            throw PdfLexer.error("Unexpected raw PDF JPEG 2000 cleanup pass", 0);
                        }
                        cleanup();
                        if ((style & 32) != 0) {
                            segmentationSymbol();
                        }
                        plane >>>= 1;
                        pass = 0;
                        break;
                }
                if ((style & 2) != 0) {
                    PdfJpxBlockContexts.reset(probability);
                }
            }
            if (mq != null && mq.markerOffset() >= 0) {
                throw PdfLexer.error("Unexpected marker in PDF JPEG 2000 MQ codeword", mq.markerOffset());
            }
            // 계층이 부호어 중간에서 끝나면 종료 바이트가 없을 수 있다.
            if ((style & 16) != 0 && (word.passes == word.passLimit || (completePlanes && plane == 0))) {
                if (raw != null) {
                    raw.verifyTermination();
                } else {
                    mq.verifyTermination();
                }
            }
        }
    }

    /** Restores omitted low planes and undoes Maxshift without shifting long values by a full ROI range. / long 값을 ROI 범위만큼 통째로 밀지 않고 하위 생략 평면과 Maxshift를 복구한다.
     * @param omitted count of inactive low planes / 처리하지 않은 하위 평면 수
     * @param magnitudePlanes unshifted magnitude plane count / 이동 전 크기 평면 수
     * @param roiShift RGN maximum shift / RGN 최대 이동량
     * @throws PdfException if a reconstructed coefficient exceeds the declared range / 복원한 계수가 선언 범위를 넘을 때
     */
    private void restoreScale(int omitted, int magnitudePlanes, int roiShift) throws PdfException {
        if (omitted == 0 && roiShift == 0) {
            return;
        }
        // 가장 높은 유의 비트 위치로 ROI와 배경을 가르고 이동 전 범위에 되돌린다.
        for (int i = 0; i < coefficients.length; i++) {
            long value = coefficients[i];
            if (value == 0) {
                continue;
            }
            long magnitude = Math.abs(value);
            int highest = 62 - Long.numberOfLeadingZeros(magnitude);
            int scale = omitted;
            if (roiShift != 0 && highest + omitted >= roiShift) {
                scale -= roiShift;
            }
            if (highest + scale >= magnitudePlanes) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 Maxshift coefficient magnitude", 0);
            }
            if (scale >= 0) {
                magnitude <<= scale;
            } else if (Long.numberOfTrailingZeros(magnitude) >= -scale) {
                magnitude >>>= -scale;
            } else {
                // 이동으로 보간 비트가 제거되면 원래 정수에 대응하는 반 비트 중점을 복원한다.
                magnitude = ((magnitude >>> (1 - scale)) << 1) + 1;
            }
            coefficients[i] = value < 0 ? -magnitude : magnitude;
        }
    }

    /** Checks the four uniform segmentation bits after a cleanup pass. / 정리 패스 뒤의 균등 확률 세그먼트 비트 네 개를 검사한다.
     * @throws PdfException if the symbol is not the required binary 1010 / 기호가 요구하는 이진수 1010이 아닐 때
     */
    private void segmentationSymbol() throws PdfException {
        int symbol = 0;
        // 문맥이 바뀌지 않는 균등 확률 결정 네 개를 상위부터 모은다.
        for (int i = 0; i < 4; i++) {
            symbol = (symbol << 1) | mq.decode(probability, PdfJpxBlockContexts.UNIFORM);
        }
        if (symbol != 10) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 cleanup segmentation symbol", mq.position());
        }
    }

    /** Decodes insignificant coefficients that currently have significant neighbors. / 유의한 이웃이 있지만 아직 유의하지 않은 계수를 해석한다.
     * @throws PdfException if a bypass codeword's stuffing is malformed / 우회 부호어의 채움이 잘못되었을 때
     */
    private void propagate() throws PdfException {
        // 네 행을 한 줄무늬로 하여 열마다 위에서 아래로 진행한다.
        for (int stripe = 0; stripe < height; stripe += 4) {
            int end = Math.min(height, stripe + 4);
            // 줄무늬 안의 왼쪽 열부터 유의성 결정을 읽는다.
            for (int x = 0; x < width; x++) {
                // 현재 열의 각 계수를 위에서 아래로 예측한다.
                for (int y = stripe; y < end; y++) {
                    int i = y * width + x;
                    if (coefficients[i] != 0) {
                        continue;
                    }
                    int context = contexts.significance(x, y);
                    if (context != 0) {
                        flags[i] |= VISITED;
                        if (decision(context) != 0) {
                            significant(i, x, y);
                        }
                    }
                }
            }
        }
    }

    /** Refines coefficients that were significant before this bit-plane. / 이 비트 평면을 읽기 전에 유의했던 계수의 크기를 보정한다.
     * @throws PdfException if a bypass codeword's stuffing is malformed / 우회 부호어의 채움이 잘못되었을 때
     */
    private void refine() throws PdfException {
        // 유의성 전파와 같은 줄무늬 순서로 이미 유의한 계수만 보정한다.
        for (int stripe = 0; stripe < height; stripe += 4) {
            int end = Math.min(height, stripe + 4);
            // 줄무늬 안에서 열 순서를 유지한다.
            for (int x = 0; x < width; x++) {
                // 전부터 유의했던 각 계수의 알려진 비트를 한 비트씩 늘린다.
                for (int y = stripe; y < end; y++) {
                    int i = y * width + x;
                    long coefficient = coefficients[i];
                    if (coefficient != 0 && (flags[i] & VISITED) == 0) {
                        int context = raw == null ? contexts.refinement(x, y, (flags[i] & REFINED) != 0) : 0;
                        long adjustment = decision(context) == 0 ? -plane : plane;
                        coefficients[i] += coefficient < 0 ? -adjustment : adjustment;
                        flags[i] |= REFINED;
                    }
                }
            }
        }
    }

    /** Decodes all remaining coefficients using zero-run aggregation when eligible. / 연속 0을 모을 수 있으면 모아 읽고 남은 계수를 모두 해석한다.
     * @throws PdfException on an unexpected bypass bit decoding failure / 예상 밖의 우회 비트 오류 시
     */
    private void cleanup() throws PdfException {
        // 네 행을 한 번에 예측할 수 있으면 열의 첫 유의한 계수까지 건너뛴다.
        for (int stripe = 0; stripe < height; stripe += 4) {
            int end = Math.min(height, stripe + 4);
            // 앞 열의 정리 결과로 갱신한 문맥을 다음 열에도 사용한다.
            for (int x = 0; x < width; x++) {
                int y = stripe;
                if (end - stripe == 4 && canRun(x, stripe)) {
                    if (mq.decode(probability, PdfJpxBlockContexts.RUN) == 0) {
                        continue;
                    }
                    y += mq.decode(probability, PdfJpxBlockContexts.UNIFORM) << 1;
                    y += mq.decode(probability, PdfJpxBlockContexts.UNIFORM);
                    significant(y * width + x, x, y);
                    y++;
                }
                // 이미 방문했거나 유의한 계수에는 새 유의성 비트가 없다.
                for (; y < end; y++) {
                    int i = y * width + x;
                    if (coefficients[i] == 0 && (flags[i] & VISITED) == 0
                            && mq.decode(probability, contexts.significance(x, y)) != 0) {
                        significant(i, x, y);
                    }
                }
            }
        }
        // 다음 평면이 새로 방문할 수 있도록 이 평면의 방문 표시만 초기화한다.
        for (int i = 0; i < flags.length; i++) {
            flags[i] &= REFINED;
        }
    }

    /** Checks whether four consecutive candidates can use the cleanup run context. / 연속 계수 후보 네 개를 정리 패스의 연속 문맥으로 읽을 수 있는지 확인한다.
     * @param x column in the block / 블록의 열
     * @param stripe first row of a full four-row stripe / 네 행을 가진 줄무늬의 첫 행
     * @return true if all are unvisited, insignificant and isolated / 모두 미방문·비유의 상태이며 유의한 이웃이 없으면 true
     */
    private boolean canRun(int x, int stripe) {
        // 네 계수 중 하나라도 사전 정보가 있으면 각 계수의 문맥을 따로 사용한다.
        for (int y = stripe; y < stripe + 4; y++) {
            int i = y * width + x;
            if (coefficients[i] != 0 || (flags[i] & VISITED) != 0 || contexts.significance(x, y) != 0) {
                return false;
            }
        }
        return true;
    }

    /** Decodes a sign and sets the midpoint of a newly significant coefficient. / 부호를 복원하고 새로 유의해진 계수의 구간 중점을 기록한다.
     * @param index coefficient index in sample order / 샘플 순서의 계수 색인
     * @param x coefficient column / 계수 열
     * @param y coefficient row / 계수 행
     * @throws PdfException if a bypass codeword's stuffing is malformed / 우회 부호어의 채움이 잘못되었을 때
     */
    private void significant(int index, int x, int y) throws PdfException {
        // 우회 부호어의 부호는 예측 비트 없이 바로 저장된다.
        int sign = raw == null ? contexts.sign(x, y) : 0;
        int bit = decision(sign >>> 1) ^ (sign & 1);
        coefficients[index] = bit == 0 ? 3 * plane : -3 * plane;
    }

    /** Reads a symbol from the currently selected codeword coder. / 현재 선택한 부호어 부호기에서 기호를 읽는다.
     * @param context MQ probability context when arithmetic coding is active / 산술 부호화가 활성화된 경우의 MQ 확률 문맥
     * @return binary decision / 이진 결정
     * @throws PdfException if a bypass codeword's stuffing is malformed / 우회 부호어의 채움이 잘못되었을 때
     */
    private int decision(int context) throws PdfException {
        return raw == null ? mq.decode(probability, context) : raw.bit();
    }
}
