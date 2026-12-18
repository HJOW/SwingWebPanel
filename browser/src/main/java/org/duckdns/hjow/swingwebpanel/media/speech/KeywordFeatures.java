package org.duckdns.hjow.swingwebpanel.media.speech;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.webaudio.dsp.Fft;

/** Extracts time-aligned mel cepstral features from 16 kHz mono speech. / 16 kHz 모노 음성에서 시간 정렬 멜 켑스트럼 특징을 추출한다. */
public final class KeywordFeatures {
    /** Model input rate. / 모델 입력 표본율. */
    public static final int SAMPLE_RATE = 16000;
    /** Number of evenly spaced analysis frames after endpoint detection. / 발화 경계를 감지한 뒤 일정 간격으로 분석할 프레임 수. */
    private static final int STEPS = 24;
    /** Count of filter-bank bands spanning the main speech frequencies. / 주요 음성 주파수 범위에서 쓰는 필터 뱅크 대역 수. */
    private static final int BANDS = 30;
    /** Count of low-order cepstral coefficients retained for each frame. / 프레임마다 유지할 저차 켑스트럼 계수의 수. */
    private static final int CEPS = 14;
    /** 25 ms Hann analysis window. / 25 밀리초 Hann 분석 창. */
    private static final int WINDOW = 400;
    /** FFT size including zero padding. / 0 채우기를 포함하는 FFT 크기. */
    private static final int FFT = 512;
    /** Fixed size of one utterance feature vector. / 발화 하나의 고정 특징 벡터 크기. */
    public static final int SIZE = STEPS * (CEPS + 1);
    /** Reusable, per-extractor FFT. / 추출기마다 재사용하는 FFT. */
    private final Fft transform = new Fft(FFT);
    /** FFT input and real output. / FFT 입력과 실수 출력. */
    private final double[] real = new double[FFT];
    /** FFT imaginary input and output. / FFT 허수 입력과 출력. */
    private final double[] imag = new double[FFT];
    /** Triangular mel filter weights. / 삼각형 멜 필터 가중치. */
    private final double[][] filters = new double[BANDS][FFT / 2 + 1];
    /** Discrete cosine projection from log mel bands to cepstral coefficients. / 로그 멜 대역을 켑스트럼 계수로 옮기는 이산 코사인 투영. */
    private final double[][] weights = new double[CEPS][BANDS];
    /** Hann analysis weights. / Hann 분석 가중치. */
    private final double[] window = new double[WINDOW];

    /** Precomputes fixed filter-bank and window weights for repeated feature extraction. / 특징을 반복 추출할 수 있도록 고정 필터 뱅크와 창의 가중치를 미리 계산한다. */
    public KeywordFeatures() {
        double low = mel(75);
        double high = mel(7600);
        double delta = (high - low) / (BANDS + 1);
        for (int band = 0; band < BANDS; band++) { // 주파수 영역에 겹치는 삼각형 대역들을 배치한다.
            double center = low + delta * (band + 1);
            for (int k = 0; k <= FFT / 2; k++) { // FFT 빈마다 해당 대역의 가중치를 저장한다.
                double point = mel((double) k * SAMPLE_RATE / FFT);
                filters[band][k] = Math.max(0, 1 - Math.abs(point - center) / delta);
            }
        }
        for (int c = 0; c < CEPS; c++) { // 평균 에너지를 제외한 켑스트럼 계수를 구할 가중치를 계산한다.
            for (int k = 0; k < BANDS; k++) {
                weights[c][k] = Math.cos(Math.PI * (c + 1) * (k + .5) / BANDS) * Math.sqrt(2.0 / BANDS);
            }
        }
        for (int i = 0; i < WINDOW; i++) { // 창의 양쪽에서 발생하는 분석 불연속을 줄인다.
            window[i] = .5 - .5 * Math.cos(2 * Math.PI * i / (WINDOW - 1));
        }
    }

    /** Converts a frequency to mel units. / Hz 주파수를 멜 단위로 바꾼다. */
    private static double mel(double hz) {
        return 1127 * Math.log(1 + hz / 700);
    }

    /** Returns a fixed feature vector, or null for input with no measurable speech. / 고정 특징 벡터를 반환하며 측정할 음성이 없으면 null을 반환한다. */
    public float[] extract(short[] pcm) {
        if (pcm.length < SAMPLE_RATE / 10 || pcm.length > 3 * SAMPLE_RATE) {
            return null;
        }
        int chunk = SAMPLE_RATE / 100;
        double[] energy = new double[(pcm.length + chunk - 1) / chunk];
        double peak = 0;
        for (int i = 0; i < energy.length; i++) { // 10 밀리초 구간의 RMS를 비교해 단어의 시간 범위를 찾는다.
            int end = Math.min((i + 1) * chunk, pcm.length);
            long power = 0;
            // 구간 안 표본의 제곱을 더해 에너지를 구한다.
            for (int j = i * chunk; j < end; j++) {
                power += (long) pcm[j] * pcm[j];
            }
            energy[i] = Math.sqrt((double) power / (end - i * chunk));
            peak = Math.max(peak, energy[i]);
        }
        if (peak < 95) {
            return null;
        }
        double cutoff = Math.max(55, peak * .14);
        int first = 0;
        int last = energy.length - 1;
        while (energy[first] < cutoff) { // 앞쪽 무음을 제외한다.
            first++;
        }
        while (energy[last] < cutoff) { // 뒤쪽 무음을 제외한다.
            last--;
        }
        if (last - first < 4) {
            return null;
        }
        int start = Math.max(0, first * chunk - chunk);
        int end = Math.min(pcm.length, (last + 2) * chunk);
        double[] power = new double[FFT / 2 + 1];
        double[] melBands = new double[BANDS];
        float[] result = new float[SIZE];
        double maxFrame = -Double.MAX_VALUE;
        for (int t = 0; t < STEPS; t++) { // 발화 길이에 동일한 수의 스펙트럼 분석 창을 맞춘다.
            int position = start + (int) ((t + .5) * (end - start) / STEPS) - WINDOW / 2;
            double frameLevel = frame(pcm, position, power, melBands, result, t * (CEPS + 1));
            result[t * (CEPS + 1) + CEPS] = (float) frameLevel;
            maxFrame = Math.max(maxFrame, frameLevel);
        }
        for (int t = 0; t < STEPS; t++) { // 전체 입력 음량 대신 발화 내부의 에너지 윤곽을 유지한다.
            int index = t * (CEPS + 1) + CEPS;
            result[index] = (float) Math.max(-5, (result[index] - maxFrame) * .72);
        }
        return result;
    }

    /** Extracts one analysis frame's cepstral coefficients and log energy. / 분석 프레임 하나에서 켑스트럼 계수와 로그 에너지를 추출한다. */
    private double frame(short[] pcm, int position, double[] power, double[] bands, float[] result, int offset) {
        Arrays.fill(real, 0);
        Arrays.fill(imag, 0);
        double level = 0;
        for (int i = 0; i < WINDOW; i++) { // 입력에 프리엠퍼시스와 Hann 창을 적용하고 원래 에너지를 따로 누적한다.
            int index = position + i;
            double sample = at(pcm, index);
            real[i] = (sample - .95 * at(pcm, index - 1)) * window[i] / 32768;
            level += sample * sample;
        }
        transform.transform(real, imag, false);
        for (int i = 0; i < power.length; i++) { // 필터 뱅크를 적용할 선형 스펙트럼의 에너지를 구한다.
            power[i] = real[i] * real[i] + imag[i] * imag[i];
        }
        for (int j = 0; j < BANDS; j++) { // 각 멜 대역의 에너지를 누적한 다음 로그를 취한다.
            double sum = 0;
            for (int k = 0; k < power.length; k++) {
                sum += power[k] * filters[j][k];
            }
            bands[j] = Math.log(sum + 1.e-7);
        }
        for (int c = 0; c < CEPS; c++) { // 높은 차수의 분산이 비교를 지배하지 않도록 가중한다.
            double sum = 0;
            for (int k = 0; k < BANDS; k++) {
                sum += bands[k] * weights[c][k];
            }
            result[offset + c] = (float) (sum / Math.sqrt(c + 2));
        }
        return Math.log(1 + level / WINDOW);
    }

    /** Reads a padded sample at an arbitrary analysis-window position. / 분석 창의 위치에서 패딩으로 처리한 표본을 읽는다. */
    private static double at(short[] pcm, int index) {
        return index < 0 || index >= pcm.length ? 0 : pcm[index];
    }
}
