package speechmodel;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Random;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import org.duckdns.hjow.swingwebpanel.media.speech.KeywordFeatures;
import org.duckdns.hjow.swingwebpanel.media.speech.KeywordRecognizer;

/** Trains the bundled local acoustic model with speaker-disjoint validation. / 화자가 겹치지 않는 검증을 사용해 번들 로컬 음향 모델을 학습한다. */
public final class SpeechModel {
    /** Vocabulary of the published TensorFlow miniature corpus. / TensorFlow가 공개한 소형 말뭉치의 어휘. */
    private static final String[] WORDS = {"down", "go", "left", "no", "right", "stop", "up", "yes"};
    /** Number of learned centers per word. / 단어당 학습하는 중심 수. */
    private static final int CENTERS = 64;
    /** Fixed seed for reproducible center initialization. / 초기 중심을 재현하는 고정 난수 씨앗. */
    private static final long SEED = 61955235L;
    /** Extractor shared across recordings during the offline run. / 오프라인 실행에서 녹음 사이에 공유하는 추출기. */
    private final KeywordFeatures features = new KeywordFeatures();
    /** Training vectors separated by word. / 단어별로 분리한 학습 특징 벡터. */
    private final List<List<float[]>> train = new ArrayList<List<float[]>>();
    /** Validation vectors separated by word. / 단어별로 분리한 검증 특징 벡터. */
    private final List<List<float[]>> validate = new ArrayList<List<float[]>>();
    /** Source paths associated with validation vectors in the same order. / 검증 벡터와 같은 순서의 원본 경로. */
    private final List<List<String>> validationNames = new ArrayList<List<String>>();
    /** Validation clips that contain insufficient speech. / 분석할 음성이 부족한 검증 음성 수. */
    private final int[] weak = new int[WORDS.length];

    /** Prepares the training and validation groups. / 학습 및 검증 그룹을 준비한다. */
    private SpeechModel() {
        for (int i = 0; i < WORDS.length; i++) { // 각 명령어의 학습과 검증을 별도 그룹에 둔다.
            train.add(new ArrayList<float[]>());
            validate.add(new ArrayList<float[]>());
            validationNames.add(new ArrayList<String>());
        }
    }

    /** Reads the pinned ZIP, creates the model, and prints metrics. / 고정 ZIP을 읽고 모델을 생성한 뒤 검증 지표를 출력한다. */
    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("usage: SpeechModel mini_speech_commands.zip keyword-model.bin.gz");
            System.exit(1);
            return;
        }
        try {
            SpeechModel model = new SpeechModel();
            model.load(args[0]);
            model.save(args[1]);
            model.evaluate(args[1]);
        } catch (IOException e) {
            System.err.println(e.getMessage());
            System.exit(2);
        } catch (UnsupportedAudioFileException e) {
            System.err.println(e.getMessage());
            System.exit(2);
        }
    }

    /** Opens the miniature Speech Commands corpus without extracting ZIP entries to the file system. / ZIP 항목을 풀지 않고 소형 Speech Commands 말뭉치를 연다. */
    private void load(String path) throws IOException, UnsupportedAudioFileException {
        ZipFile archive = new ZipFile(path);
        try {
            List<String> paths = new ArrayList<String>();
            Enumeration<? extends ZipEntry> entries = archive.entries();
            while (entries.hasMoreElements()) { // 보조 메타데이터 대신 원본 WAV만 가져온다.
                String name = entries.nextElement().getName();
                if (name.startsWith("mini_speech_commands/") && name.endsWith(".wav")) {
                    paths.add(name);
                }
            }
            Collections.sort(paths);
            for (String name : paths) { // 재실행 시 ZIP 안의 순서와 무관하게 같은 순서로 음성을 처리한다.
                String[] parts = name.split("/");
                int label = parts.length == 3 ? find(parts[1]) : -1;
                if (label < 0 || parts[2].indexOf("_nohash_") < 1) {
                    throw new IOException("Unexpected corpus entry " + name);
                }
                String speaker = parts[2].substring(0, parts[2].indexOf("_nohash_"));
                boolean test = (speaker.hashCode() & 7) == 0;
                float[] vector = features.extract(audio(archive, archive.getEntry(name)));
                if (vector != null) {
                    (test ? validate : train).get(label).add(vector);
                    if (test) {
                        validationNames.get(label).add(name);
                    }
                } else if (test) {
                    weak[label]++;
                }
            }
        } finally {
            archive.close();
        }
    }

    /** Returns the model index of a supported word. / 지원하는 단어의 모델 인덱스를 반환한다. */
    private static int find(String label) {
        for (int i = 0; i < WORDS.length; i++) { // 고정 어휘 목록에서 입력 레이블을 확인한다.
            if (WORDS[i].equals(label)) {
                return i;
            }
        }
        return -1;
    }

    /** Decodes an original 16 kHz PCM clip with Java Sound's public WAV reader. / Java Sound 공개 WAV 판독기로 16 kHz PCM 원본 음성을 읽는다. */
    private static short[] audio(ZipFile zip, ZipEntry entry) throws IOException, UnsupportedAudioFileException {
        if (entry.getSize() < 44 || entry.getSize() > 64000) {
            throw new IOException("Invalid command audio size " + entry.getName());
        }
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        InputStream bytes = zip.getInputStream(entry);
        try {
            byte[] chunk = new byte[2048];
            int n;
            while ((n = bytes.read(chunk)) != -1) { // 항목을 풀지 않고 고정 크기 청크로 읽는다.
                file.write(chunk, 0, n);
                if (file.size() > 64000) {
                    throw new IOException("Oversized command audio " + entry.getName());
                }
            }
        } finally {
            bytes.close();
        }
        AudioInputStream pcm = AudioSystem.getAudioInputStream(new ByteArrayInputStream(file.toByteArray()));
        try {
            AudioFormat spec = pcm.getFormat();
            if (!AudioFormat.Encoding.PCM_SIGNED.equals(spec.getEncoding()) || spec.getSampleRate() != KeywordFeatures.SAMPLE_RATE
                    || spec.getChannels() != 1 || spec.getSampleSizeInBits() != 16 || spec.isBigEndian()) {
                throw new IOException("Invalid command PCM format " + entry.getName());
            }
            ByteArrayOutputStream decoded = new ByteArrayOutputStream();
            byte[] chunk = new byte[2048];
            int size;
            while ((size = pcm.read(chunk)) != -1) { // RIFF 메타데이터를 제외한 원본 PCM 프레임만 읽는다.
                decoded.write(chunk, 0, size);
            }
            byte[] data = decoded.toByteArray();
            short[] samples = new short[data.length / 2];
            for (int i = 0; i < samples.length; i++) { // 부호 있는 리틀 엔디언 PCM 값을 복구한다.
                samples[i] = (short) ((data[2 * i] & 255) | data[2 * i + 1] << 8);
            }
            return samples;
        } finally {
            pcm.close();
        }
    }

    /** Trains each label's centers and writes the compact immutable model format. / 각 레이블의 중심을 학습하고 간결한 불변 모델 형식을 쓴다. */
    private void save(String path) throws IOException {
        for (int i = 0; i < WORDS.length; i++) { // 자료가 일부만 있는 경우 모델을 만들지 않는다.
            if (train.get(i).size() < CENTERS || validate.get(i).size() < 20) {
                throw new IOException("Insufficient corpus examples for " + WORDS[i]);
            }
        }
        DataOutputStream model = new DataOutputStream(new GZIPOutputStream(new FileOutputStream(path)));
        try {
            model.writeInt(KeywordRecognizer.FORMAT);
            model.writeShort(KeywordFeatures.SIZE);
            model.writeShort(WORDS.length);
            for (int i = 0; i < WORDS.length; i++) { // 학습한 중심 좌표를 레이블마다 묶어 담는다.
                model.writeUTF(WORDS[i]);
                float[][] templates = cluster(train.get(i));
                model.writeShort(templates.length);
                // 현재 단어의 중심을 하나씩 꺼내 저장한다.
                for (float[] center : templates) {
                    // 중심 벡터의 좌표를 차례로 float 로 쓴다.
                    for (float value : center) {
                        model.writeFloat(value);
                    }
                }
            }
        } finally {
            model.close();
        }
    }

    /** Groups example utterances by minimizing within-word squared distance. / 단어 내 제곱 거리를 최소화하여 발화 사례를 여러 중심으로 묶는다. */
    private static float[][] cluster(List<float[]> training) {
        List<float[]> shuffled = new ArrayList<float[]>(training);
        Collections.shuffle(shuffled, new Random(SEED));
        float[][] centers = new float[CENTERS][];
        for (int i = 0; i < CENTERS; i++) { // 고정 난수 순서의 초기 표본을 복사한다.
            centers[i] = shuffled.get(i).clone();
        }
        for (int round = 0; round < 12; round++) { // 배정과 평균 갱신을 같은 횟수로 반복하여 모델을 재현한다.
            float[][] totals = new float[CENTERS][KeywordFeatures.SIZE];
            int[] counts = new int[CENTERS];
            for (float[] sample : training) { // 각 벡터를 제곱 거리가 가장 작은 중심에 배정한다.
                float distance = Float.POSITIVE_INFINITY;
                int cluster = 0;
                // 표본과 각 중심의 거리를 비교해 가장 가까운 중심 번호를 고른다.
                for (int i = 0; i < CENTERS; i++) {
                    float d = KeywordRecognizer.squaredDistance(sample, centers[i]);
                    if (d < distance) {
                        distance = d;
                        cluster = i;
                    }
                }
                counts[cluster]++;
                // 배정된 중심의 특징 합계에 표본 값을 더한다.
                for (int f = 0; f < KeywordFeatures.SIZE; f++) {
                    totals[cluster][f] += sample[f];
                }
            }
            for (int i = 0; i < CENTERS; i++) { // 받은 표본이 있는 중심만 평균으로 갱신한다.
                if (counts[i] != 0) {
                    for (int f = 0; f < KeywordFeatures.SIZE; f++) {
                        centers[i][f] = totals[i][f] / counts[i];
                    }
                }
            }
        }
        return centers;
    }

    /** Reports held-out top-1 and accepted-match counts for each label. / 레이블별 분리 검증의 최상위 후보 및 수용 결과 수를 보고한다. */
    private void evaluate(String path) throws IOException {
        InputStream archive = new FileInputStream(path);
        KeywordRecognizer model;
        try {
            model = KeywordRecognizer.read(new GZIPInputStream(archive));
        } finally {
            archive.close();
        }
        int total = 0;
        int best = 0;
        int accepted = 0;
        int correct = 0;
        System.out.println("word	training	validation	top1	accepted	accepted_correct");
        for (int label = 0; label < WORDS.length; label++) { // 훈련 때 쓰지 않은 화자의 모든 음성을 점수화한다.
            int labelBest = 0;
            int labelAccepted = 0;
            int labelCorrect = 0;
            int example = -1;
            List<float[]> sounds = validate.get(label);
            // 현재 레이블의 검증 음성마다 순위를 매겨 일치와 수용 횟수를 센다.
            for (int i = 0; i < sounds.size(); i++) {
                List<KeywordRecognizer.Result> scores = model.rank(sounds.get(i));
                boolean match = scores.get(0).word.equals(WORDS[label]);
                if (match) {
                    labelBest++;
                }
                if (model.accepts(scores)) {
                    labelAccepted++;
                    if (match) {
                        labelCorrect++;
                        if (example < 0) {
                            example = i;
                        }
                    }
                }
            }
            int count = validate.get(label).size() + weak[label];
            total += count;
            best += labelBest;
            accepted += labelAccepted;
            correct += labelCorrect;
            System.out.println(WORDS[label] + "\t" + train.get(label).size() + "\t" + count + "\t" + labelBest + "\t"
                    + labelAccepted + "\t" + labelCorrect);
            if (example >= 0) {
                System.out.println("# example\t" + validationNames.get(label).get(example));
            }
        }
        System.out.println("total\t-\t" + total + "\t" + best + "\t" + accepted + "\t" + correct);
    }
}
