package org.duckdns.hjow.swingwebpanel.video.vp9;

/** Per-frame binary branch counts for VP9 backward probability adaptation. / VP9 후방 확률 적응을 위한 프레임별 이진 분기 관측치. */
final class Vp9ProbabilityCounts {

    /** Zero counts indexed by probability entry. / 확률 항목별 0 심볼 관측치. */
    private final int[] zero = new int[Vp9CompressedHeader.PROBABILITIES];
    /** One counts indexed by probability entry. / 확률 항목별 1 심볼 관측치. */
    private final int[] one = new int[Vp9CompressedHeader.PROBABILITIES];

    /** Starts a fresh set of observations. / 빈 관측치로 시작한다. */
    Vp9ProbabilityCounts() {
    }

    /** Records one actual or implied decoded tree branch. / 실제 또는 암묵적으로 복호한 트리 분기 하나를 기록한다.
     * @param offset probability index / 확률 번호
     * @param symbol binary branch / 이진 분기
     */
    void count(int offset, int symbol) {
        if (symbol == 0) {
            zero[offset]++;
        } else {
            one[offset]++;
        }
    }

    /** Adapts the saved context using decoded symbols and the probabilities from before the compressed header.
     * 복호 심볼과 압축 헤더 적용 이전 확률을 써서 저장할 문맥을 적응시킨다.
     * @param original probability context preceding compressed-header changes / 압축 헤더 갱신 이전 확률 문맥
     * @param compressed parsed compressed header with its current probabilities / 현재 확률이 담긴 압축 헤더 읽기 결과
     * @param frame current uncompressed header / 현재 비압축 헤더
     * @param afterKey whether the last coded frame was a key picture / 마지막 부호화 프레임이 키 화면인지 여부
     * @return adapted probabilities for the selected storage context / 선택한 저장 문맥에 적용할 적응 확률
     */
    byte[] adapt(byte[] original, Vp9CompressedHeader compressed, Vp9FrameHeader frame, boolean afterKey) {
        int factor = !frame.intra && afterKey ? 128 : 112;
        byte[] result = compressed.probabilities.clone();
        for (int i = Vp9CompressedHeader.COEFFICIENT; i < Vp9CompressedHeader.SKIP; i++) { // 계수는 프레임 종류별 적응 상한을 사용한다.
            result[i] = (byte) merge(original[i] & 255, zero[i], one[i], 24, factor);
        }
        if (!frame.intra) { // 인터 프레임만 스킵·예측·필터·변환 및 움직임 확률을 적응시킨다.
            if (compressed.transformMode == 4) {
                mergeModes(original, result, Vp9CompressedHeader.TRANSFORM, Vp9CompressedHeader.COEFFICIENT);
            }
            int endSkipInterMode = frame.switchableFilter ? Vp9CompressedHeader.IS_INTER : Vp9CompressedHeader.INTERPOLATION;
            mergeModes(original, result, Vp9CompressedHeader.SKIP, endSkipInterMode);
            int endMotion = Vp9CompressedHeader.CHROMA_MODE - (frame.highPrecision ? 0 : 4);
            mergeModes(original, result, Vp9CompressedHeader.IS_INTER, endMotion);
            mergeModes(original, result, Vp9CompressedHeader.CHROMA_MODE, result.length);
        }
        return result;
    }

    /** Merges a group of mode or motion probabilities using the non-coefficient saturation and weight.
     * 모드 또는 움직임 확률 그룹을 비계수 포화도와 가중치로 혼합한다.
     * @param original prior saved probabilities / 이전에 저장한 확률
     * @param result output probabilities / 출력 확률
     * @param first first entry / 첫 항목
     * @param end exclusive last entry / 마지막 항목 다음 위치
     */
    private void mergeModes(byte[] original, byte[] result, int first, int end) {
        for (int i = first; i < end; i++) { // 같은 가중치의 비계수 확률 범위를 갱신한다.
            result[i] = (byte) merge(original[i] & 255, zero[i], one[i], 20, 128);
        }
    }

    /** Blends one saved probability with the observed frequency, clamping the weight at saturation. / 관측 빈도를 저장한 확률과 혼합하며 포화도에서 가중치를 제한한다.
     * @param previous saved probability / 저장한 확률
     * @param zeros zero count / 0 관측 수
     * @param ones one count / 1 관측 수
     * @param saturation minimum count for full weight / 최대 가중치에 필요한 최소 관측 수
     * @param maximumWeight maximum update factor / 최대 갱신 가중치
     * @return blended VP9 probability / 혼합한 VP9 확률
     */
    static int merge(int previous, int zeros, int ones, int saturation, int maximumWeight) {
        int total = zeros + ones;
        if (total == 0) {
            return previous;
        }
        int p = (int) ((256L * zeros + (total >> 1)) / total);
        int weight = maximumWeight * Math.min(total, saturation) / saturation;
        return (previous * (256 - weight) + Math.max(1, Math.min(255, p)) * weight + 128) >> 8;
    }
}
