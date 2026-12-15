package org.duckdns.hjow.swingwebpanel.media.speech;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.List;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the local model with actual recordings by speakers held out from training. / 학습에 포함하지 않은 화자의 실제 녹음으로 로컬 모델을 검증한다. */
public final class KeywordRecognizerTest {
    /** Creates the model test suite. / 모델 시험 묶음을 만든다. */
    public KeywordRecognizerTest() {
    }

    /** Classifies two real recordings and checks the published vocabulary and ranked scores. / 실제 녹음 두 개를 분류하고 지원 어휘와 후보의 점수 순서를 확인한다. */
    public void testHeldOutCommands() throws Exception {
        KeywordRecognizer model = KeywordRecognizer.installed();
        KeywordFeatures features = new KeywordFeatures();
        Check.equal("[down, go, left, no, right, stop, up, yes]", Arrays.toString(model.getVocabulary()), "bundled vocabulary");
        for (String word : new String[] {"left", "yes"}) { // 서로 다른 검증 화자의 음성으로 명령을 분류한다.
            short[] clip = audio(word);
            List<KeywordRecognizer.Result> ranking = model.rank(features.extract(clip));
            Check.isTrue(model.accepts(ranking), "clear " + word + " accepted");
            Check.equal(word, ranking.get(0).word, "held-out " + word);
            Check.isTrue(ranking.get(0).getConfidence() > ranking.get(1).getConfidence(), "higher confidence for closest word");
            for (int i = 0; i < clip.length; i++) { // 입력 음량이 낮아져도 분류 결과가 일치하는지 확인한다.
                clip[i] /= 2;
            }
            Check.equal(word, model.rank(features.extract(clip)).get(0).word, "held-out " + word + " at half volume");
        }
    }

    /** Checks that silent input and empty hypotheses cannot claim a recognized command. / 무음 입력과 빈 후보 목록에 명령을 인식했다고 표시하지 않는지 확인한다. */
    public void testSilence() {
        KeywordRecognizer model = KeywordRecognizer.installed();
        KeywordFeatures features = new KeywordFeatures();
        Check.isTrue(features.extract(new short[16000]) == null, "silence provides no features");
        Check.isTrue(!model.accepts(model.rank(null)), "silence cannot produce a command");
    }

    /** Reads a held-out PCM fixture as sample values. / 검증에 쓰는 PCM 입력을 표본 값으로 읽는다. */
    private static short[] audio(String name) throws Exception {
        AudioInputStream in = AudioSystem.getAudioInputStream(new BufferedInputStream(
                KeywordRecognizerTest.class.getResourceAsStream("/media/speech/" + name + ".wav")));
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            int n;
            while ((n = in.read(chunk)) != -1) { // WAV 컨테이너 내 PCM 표본을 순서대로 읽는다.
                bytes.write(chunk, 0, n);
            }
            byte[] pcm = bytes.toByteArray();
            short[] samples = new short[pcm.length / 2];
            for (int i = 0; i < samples.length; i++) { // 리틀 엔디언 표본을 부호 있는 short로 복원한다.
                samples[i] = (short) ((pcm[i * 2] & 255) | pcm[i * 2 + 1] << 8);
            }
            return samples;
        } finally {
            in.close();
        }
    }
}
