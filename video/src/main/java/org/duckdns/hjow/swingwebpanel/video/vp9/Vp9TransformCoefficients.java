package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Applies VP9 coefficient scan order, probability bands and energy contexts to a transform block.
 * The output is the signed quantized coefficient plane in raster order.
 * <p>
 * 변환 블록에 VP9 계수 주사 순서, 확률 대역과 에너지 문맥을 적용한다.
 * 출력은 래스터 순서의 부호 있는 양자화 계수 평면이다.
 */
final class Vp9TransformCoefficients {

    /** Inverse transform choices and their associated scans. / 역변환 선택과 대응 주사 순서. */
    enum Type {
        /** DCT in both dimensions. / 양방향 DCT. */
        DCT_DCT,
        /** Asymmetric sine in one dimension, row scan. / 한 방향의 비대칭 사인 변환과 행 주사. */
        ADST_DCT,
        /** Asymmetric sine in one dimension, column scan. / 한 방향의 비대칭 사인 변환과 열 주사. */
        DCT_ADST,
        /** Asymmetric sine in both dimensions. / 양방향 비대칭 사인 변환. */
        ADST_ADST
    }

    /** Start positions for transform sizes 4, 8, 16 and 32 within a scan family. / 각 주사 종류에서 4·8·16·32 변환 크기의 시작 위치. */
    private static final int[] OFFSETS = { 0, 16, 80, 336 };
    /** Offset of the row scan family. / 행 주사의 오프셋. */
    private static final int ROW = 1360;
    /** Offset of the column scan family. / 열 주사의 오프셋. */
    private static final int COLUMN = 1696;
    /** Coefficient bands in 4×4 scan order. / 4×4 주사 순서의 계수 대역. */
    private static final int[] BANDS_4 = { 0, 1, 1, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 5, 5, 5 };
    /** Scan permutations packed by tools/vp9probgen from section 10.1. / 10.1절에서 tools/vp9probgen으로 모은 주사 순열. */
    private static final short[] SCAN = loadScans();

    /** Coefficients at their raster positions. / 래스터 위치의 계수. */
    final int[] samples;
    /** Number of coefficients traversed before end of block. / 블록 종료 전까지 읽은 계수 수. */
    final int end;

    /** Captures the decoded transform block. / 복호한 변환 블록을 담는다.
     * @param samples coefficients in raster order / 래스터 순서의 계수
     * @param end number of traversed coefficients / 순회한 계수 수
     */
    private Vp9TransformCoefficients(int[] samples, int end) {
        this.samples = samples;
        this.end = end;
    }

    /**
     * Decodes one complete transform block.
     * <p>
     * 변환 블록 하나를 끝까지 복호한다.
     * @param input tile entropy reader / 타일 엔트로피 판독기
     * @param probabilities current coefficient context / 현재 계수 문맥
     * @param tx transform width index (0 for 4 pixels) / 변환 너비 번호(4화소이면 0)
     * @param type transform and scan type / 변환과 주사 유형
     * @param chroma whether the plane is chroma / 평면이 색차인지 여부
     * @param inter whether the block predicts from a reference frame / 블록이 참조 프레임으로 예측하는지 여부
     * @param dcContext count of nonzero neighboring transforms, zero through two / 0이 아닌 이웃 변환 수(0~2)
     * @param depth sample bit depth / 표본 비트 깊이
     * @return the decoded coefficients and end offset / 복호 계수와 종료 위치
     * @throws MediaException if the transform data is truncated / 변환 데이터가 잘렸으면
     */
    static Vp9TransformCoefficients read(Vp9BoolDecoder input, byte[] probabilities, int tx, Type type,
            boolean chroma, boolean inter, int dcContext, int depth) throws MediaException {
        int size = 4 << tx;
        Type scanType = tx == 3 || chroma ? Type.DCT_DCT : type;
        int start = scanStart(tx, scanType);
        int length = size * size;
        int[] samples = new int[length];
        byte[] energy = new byte[length];
        int probabilityBase = Vp9CompressedHeader.COEFFICIENT + tx * Vp9CompressedHeader.COEFFICIENTS_PER_TRANSFORM
                + ((chroma ? 2 : 0) + (inter ? 1 : 0)) * 99;
        boolean checkEnd = true;
        int i = 0;
        for (; i < length; i++) { // 주사 순열에 따라 계수 대역·이웃 문맥을 골라 토큰을 읽는다.
            int position = SCAN[start + i];
            int band = tx == 0 ? BANDS_4[i] : i < 10 ? BANDS_4[i] : i < 21 ? 4 : 5;
            int neighbors = i == 0 ? dcContext : coefficientContext(position, size, scanType, energy);
            int bandOffset = band == 0 ? 0 : 9 + (band - 1) * 18;
            int value = Vp9CoefficientToken.read(input, probabilities, probabilityBase + bandOffset + neighbors * 3, checkEnd, depth);
            if (value == Vp9CoefficientToken.END) {
                break;
            }
            samples[position] = value;
            energy[position] = (byte) Vp9CoefficientToken.energy(value);
            checkEnd = value != 0;
        }
        return new Vp9TransformCoefficients(samples, i);
    }

    /** Returns the coefficient position in a transform scan. / 변환 주사에서 계수 위치를 반환한다.
     * @param tx scan size index / 주사 크기 번호
     * @param type scan type / 주사 유형
     * @param index position within the scan / 주사 내 위치
     * @return raster position / 래스터 위치
     */
    static int scan(int tx, Type type, int index) {
        return SCAN[scanStart(tx, type) + index];
    }

    /** Selects one packed scan by size and direction. / 크기와 방향으로 배치된 주사 하나를 고른다.
     * @param tx scan size index / 주사 크기 번호
     * @param type scan type / 주사 유형
     * @return first table offset / 표 시작 위치
     */
    private static int scanStart(int tx, Type type) {
        int family = tx < 3 && type == Type.ADST_DCT ? ROW : tx < 3 && type == Type.DCT_ADST ? COLUMN : 0;
        return family + OFFSETS[tx];
    }

    /** Combines energy from the scan's two context neighbors. / 주사의 두 문맥 이웃에서 에너지를 합친다.
     * @param position the current AC coefficient position / 현재 AC 계수 위치
     * @param size transform width / 변환 너비
     * @param type the scan direction / 주사 방향
     * @param energy previously decoded coefficients' energy / 먼저 복호한 계수의 에너지
     * @return rounded neighbor context / 반올림한 이웃 문맥
     */
    private static int coefficientContext(int position, int size, Type type, byte[] energy) {
        // 위·왼쪽 중 하나가 경계 밖이면 존재하는 한쪽의 에너지를 두 번 사용한다.
        int up = position >= size ? position - size : position - 1;
        int left = position % size != 0 ? position - 1 : up;
        if (type == Type.ADST_DCT) {
            return energy[left];
        }
        if (type == Type.DCT_ADST) {
            return energy[up];
        }
        return (1 + energy[up] + energy[left]) >> 1;
    }

    /** Loads the packed 16-bit transform scans from the module. / 모듈의 16비트 변환 주사 표를 읽는다.
     * @return transform scan positions / 변환 주사 위치
     */
    private static short[] loadScans() {
        InputStream stream = Vp9TransformCoefficients.class.getResourceAsStream("scans.dat");
        if (stream == null) {
            throw new IllegalStateException("missing packaged VP9 scans");
        }
        DataInputStream input = new DataInputStream(stream);
        try {
            short[] result = new short[COLUMN + 336];
            for (int i = 0; i < result.length; i++) { // 파일의 빅 엔디언 위치를 읽는다.
                result[i] = input.readShort();
            }
            if (input.read() >= 0) {
                throw new IOException("unexpected VP9 scan table length");
            }
            return result;
        } catch (IOException ex) {
            throw new IllegalStateException("invalid packaged VP9 scans", ex);
        } finally {
            try {
                input.close();
            } catch (IOException ex) {
                // 판독기를 닫을 때의 오류는 이미 읽은 주사 표에 영향을 주지 않는다.
            }
        }
    }
}
