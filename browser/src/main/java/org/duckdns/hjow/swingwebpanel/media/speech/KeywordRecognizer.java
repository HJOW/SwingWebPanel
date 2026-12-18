package org.duckdns.hjow.swingwebpanel.media.speech;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** Scores isolated English commands with a small, locally evaluated acoustic model. / 작은 로컬 음향 모델에서 고립된 영어 명령어의 점수를 계산한다. */
public final class KeywordRecognizer {
    /** File signature for the first model format. / 첫 모델 형식의 파일 서명. */
    public static final int FORMAT = 0x53574b31;
    /** Maximum feature-space mean squared distance for an accepted command. / 명령어로 받아들이는 특징 공간 평균 제곱 거리의 최댓값. */
    private static final double MAX_DISTANCE = 4.5;
    /** Minimum fractional distance separation between the best two classes. / 최적 클래스 두 개의 최소 상대 거리 차이. */
    private static final double MIN_MARGIN = .055;
    /** Labels in model storage order. / 모델 저장 순서의 레이블. */
    private final String[] labels;
    /** Prototype vectors for each label. / 각 레이블의 원형 벡터. */
    private final float[][][] templates;

    /** Loads the bundled model once for all windows. / 모든 창에서 사용할 번들 모델을 한 번 불러온다. */
    private static final class Installed {
        /** The bundled model, available independently of the audio device. / 오디오 장치와 무관하게 사용 가능한 번들 모델. */
        static final KeywordRecognizer MODEL = load();

        /** Prevents instances of the shared holder. / 공유 보관 클래스의 인스턴스 생성을 막는다. */
        private Installed() {
        }

        /** Opens the immutable gzip resource and decodes the pinned table. / 불변 gzip 자료를 열고 고정 표를 읽는다. */
        private static KeywordRecognizer load() {
            InputStream input = KeywordRecognizer.class.getResourceAsStream("keyword-model.bin.gz");
            if (input == null) {
                throw new IllegalStateException("Missing keyword acoustic model");
            }
            try {
                return read(new GZIPInputStream(input));
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read keyword acoustic model", e);
            } finally {
                try {
                    input.close();
                } catch (IOException ignored) {
                    // 불변 모델은 JAR 리소스 종료 결과와 독립이다.
                }
            }
        }
    }

    /** Stores checked model arrays. / 확인한 모델 배열을 보관한다. */
    private KeywordRecognizer(String[] labels, float[][][] templates) {
        this.labels = labels;
        this.templates = templates;
    }

    /** Returns the shared compiled model. / 공유하는 컴파일 모델을 반환한다. */
    public static KeywordRecognizer installed() {
        return Installed.MODEL;
    }

    /** Reads the versioned model format from uncompressed data. / 압축하지 않은 자료에서 버전이 있는 모델 형식을 읽는다. */
    public static KeywordRecognizer read(InputStream input) throws IOException {
        DataInputStream data = new DataInputStream(new BufferedInputStream(input));
        if (data.readInt() != FORMAT || data.readUnsignedShort() != KeywordFeatures.SIZE) {
            throw new IOException("Unsupported acoustic model format");
        }
        int classes = data.readUnsignedShort();
        if (classes < 2 || classes > 64) {
            throw new IOException("Invalid acoustic class count");
        }
        String[] labels = new String[classes];
        float[][][] templates = new float[classes][][];
        for (int i = 0; i < classes; i++) { // 단어와 원형 벡터를 읽고 비정상 크기와 실수 값을 거부한다.
            labels[i] = data.readUTF();
            int count = data.readUnsignedShort();
            if (!labels[i].matches("[a-z]{1,20}") || count < 1 || count > 128) {
                throw new IOException("Invalid acoustic label or template count");
            }
            templates[i] = new float[count][KeywordFeatures.SIZE];
            // 단어별 기준 특징을 모델 자료에서 차례로 읽는다.
            for (float[] template : templates[i]) {
                for (int f = 0; f < template.length; f++) {
                    float value = data.readFloat();
                    if (Float.isNaN(value) || Float.isInfinite(value)) {
                        throw new IOException("Invalid acoustic coefficient");
                    }
                    template[f] = value;
                }
            }
        }
        if (data.read() >= 0) {
            throw new IOException("Unexpected trailing bytes in acoustic model");
        }
        return new KeywordRecognizer(labels, templates);
    }

    /** Returns the supported isolated-command vocabulary. / 인식할 수 있는 고립 명령어 목록을 반환한다. */
    public String[] getVocabulary() {
        return labels.clone();
    }

    /** Produces ranked local hypotheses, without asserting that an arbitrary sound is a known command. / 입력 소리가 알려진 명령이라고 단정하지 않고 로컬 후보를 점수순으로 반환한다. */
    public List<Result> rank(float[] feature) {
        if (feature == null || feature.length != KeywordFeatures.SIZE) {
            return Collections.emptyList();
        }
        List<Result> scores = new ArrayList<Result>();
        for (int label = 0; label < labels.length; label++) { // 클래스마다 가장 가까운 세 원형을 사용해 거리를 구한다.
            float[] nearest = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
            for (float[] prototype : templates[label]) {
                float distance = squaredDistance(feature, prototype);
                for (int n = 0; n < nearest.length; n++) { // 현재 거리보다 큰 점수를 오른쪽으로 옮긴다.
                    if (distance < nearest[n]) {
                        System.arraycopy(nearest, n, nearest, n + 1, nearest.length - n - 1);
                        nearest[n] = distance;
                        break;
                    }
                }
            }
            float score = nearest[0];
            if (nearest[2] < Float.POSITIVE_INFINITY) {
                score = .6f * nearest[0] + .25f * nearest[1] + .15f * nearest[2];
            }
            scores.add(new Result(labels[label], score / KeywordFeatures.SIZE));
        }
        Collections.sort(scores, new Comparator<Result>() {
            /** Orders the smallest acoustic distance first. / 음향 거리가 작은 순서로 정렬한다. */
            public int compare(Result a, Result b) {
                return Double.compare(a.distance, b.distance);
            }
        });
        double best = scores.get(0).distance;
        double mass = 0;
        for (Result item : scores) { // 클래스 점수를 상대 확신도로 바꾸어 약한 후보를 공개할 때 사용한다.
            item.confidence = Math.exp(-3 * (item.distance - best));
            mass += item.confidence;
        }
        // 후보마다 확신도를 전체 합으로 나눠 정규화한다.
        for (Result item : scores) {
            item.confidence /= mass;
        }
        return Collections.unmodifiableList(scores);
    }

    /** Rejects insufficiently distinct hypotheses, including silence and ambiguous sounds. / 무음과 모호한 소리를 포함해 충분히 구분되지 않은 후보를 거부한다. */
    public boolean accepts(List<Result> scores) {
        return scores.size() >= 2 && scores.get(0).distance < MAX_DISTANCE
                && (scores.get(1).distance - scores.get(0).distance) / Math.max(.001, scores.get(1).distance) >= MIN_MARGIN;
    }

    /** Returns squared Euclidean distance over aligned speaker features. / 시간 정렬한 화자 특징 사이의 유클리드 제곱 거리를 반환한다. */
    public static float squaredDistance(float[] a, float[] b) {
        float result = 0;
        for (int i = 0; i < a.length; i++) { // 모든 시간과 켑스트럼 차원의 차이를 합한다.
            float difference = a[i] - b[i];
            result += difference * difference;
        }
        return result;
    }

    /** One local recognition hypothesis. / 로컬 인식 후보 하나. */
    public static final class Result {
        /** Recognized word. / 인식한 단어. */
        public final String word;
        /** Acoustic dissimilarity of this hypothesis. / 이 후보의 음향 차이. */
        public final double distance;
        /** Normalized relative likelihood within the command vocabulary. / 명령어 집합 안에서 정규화한 상대 가능도. */
        private double confidence;

        /** Records the class score. / 클래스 점수를 기록한다. */
        Result(String word, double distance) {
            this.word = word;
            this.distance = distance;
        }

        /** Returns a relative likelihood in the range 0 to 1. / 0부터 1까지의 상대 가능도를 반환한다. */
        public double getConfidence() {
            return confidence;
        }
    }
}
