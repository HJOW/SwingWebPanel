package org.duckdns.hjow.swingwebpanel.media.speech;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the bundled pronunciation data and deterministic audio synthesis without an audio device. / 오디오 장치 없이 번들 발음 자료와 결정적 음성 합성을 검증한다. */
public final class EnglishSpeechTest {
    /** Creates the speech test suite. / 음성 시험 모음을 만든다. */
    public EnglishSpeechTest() {
    }

    /** Compares dictionary phonemes, digit spelling and UTF-16 word boundaries. / 사전 음소, 숫자 읽기 및 UTF-16 단어 경계를 대조한다. */
    public void testPronunciationAndWordBoundaries() {
        Check.equal("[HH, AH0, L, OW1]", Arrays.toString(EnglishPronunciation.phones("Hello")), "CMUdict hello");
        Check.equal("[W, ER1, L, D]", Arrays.toString(EnglishPronunciation.phones("world")), "CMUdict world");
        Check.equal("[Z, IH1, R, OW0, T, UW1]", Arrays.toString(EnglishPronunciation.phones("02")), "digit spelling");
        EnglishSpeech speech = new EnglishSpeech("\uD83D\uDE00 Hello, world!", 1, 1, 1);
        try {
            List<EnglishSpeech.Boundary> words = speech.getBoundaries();
            Check.equal(Integer.valueOf(2), Integer.valueOf(words.size()), "two words");
            Check.equal(Integer.valueOf(3), Integer.valueOf(words.get(0).index), "first UTF-16 offset");
            Check.equal(Integer.valueOf(10), Integer.valueOf(words.get(1).index), "second UTF-16 offset");
            Check.equal(Integer.valueOf(5), Integer.valueOf(words.get(1).length), "second word length");
            Check.isTrue(words.get(1).frame > EnglishSpeech.SAMPLE_RATE / 3, "phrase has enough time for the first word and comma");
        } finally {
            speech.close();
        }
    }

    /** Verifies duration, volume and pitch controls separately and compares block subdivisions. / 길이, 음량, 높이 제어를 각각 확인하고 읽기 블록을 바꿔 비교한다. */
    public void testPcmControlsAndBlockBoundaries() throws Exception {
        byte[] normal = pcm(new EnglishSpeech("See, go!", 1, 1, 1), 530);
        byte[] split = pcm(new EnglishSpeech("See, go!", 1, 1, 1), 17);
        byte[] fast = pcm(new EnglishSpeech("See, go!", 2, 1, 1), 210);
        byte[] higher = pcm(new EnglishSpeech("See, go!", 1, 1.6, 1), 530);
        byte[] quiet = pcm(new EnglishSpeech("See, go!", 1, 1, .2), 530);
        Check.isTrue(Arrays.equals(normal, split), "PCM is independent of read subdivisions");
        Check.isTrue(Math.abs(normal.length - 2 * fast.length) < 30, "double rate approximately halves the frame count");
        Check.equal(Integer.valueOf(normal.length), Integer.valueOf(higher.length), "pitch leaves duration intact");
        Check.isTrue(!Arrays.equals(normal, higher), "pitch changes the excitation waveform");
        Check.isTrue(peak(normal) > 3000 && peak(quiet) < peak(normal) / 3, "volume changes the peak amplitude");
        Check.equal(Integer.valueOf(0), Integer.valueOf(peak(pcm(new EnglishSpeech("test", 1, 1, 0), 130))), "zero volume is silent");
    }

    /** Checks that phoneme-specific formants make the vowels spectrally distinct. / 음소별 포먼트 때문에 모음 스펙트럼이 서로 달라지는지 확인한다. */
    public void testVowelFormants() throws Exception {
        byte[] front = pcm(new EnglishSpeech("ee", 1, 1, 1), 543);
        byte[] back = pcm(new EnglishSpeech("ah", 1, 1, 1), 543);
        Check.isTrue(band(front, 2050, 2400) > band(back, 2050, 2400), "front vowel radiates more energy near its second formant");
        Check.isTrue(band(back, 660, 850) > band(front, 660, 850), "back vowel radiates more energy near its first formant");
    }

    /** Reads the complete sample stream in arbitrary-sized chunks. / 가변 크기 블록으로 전체 표본을 읽는다. */
    private static byte[] pcm(EnglishSpeech speech, int block) throws Exception {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] chunk = new byte[block];
            int count;
            while ((count = speech.read(chunk, 0, chunk.length)) >= 0) { // 소스가 EOF를 보고할 때까지 모은다.
                bytes.write(chunk, 0, count);
            }
            Check.equal(Long.valueOf(speech.getFrameCount() * 2), Long.valueOf(bytes.size()), "reported frame count");
            return bytes.toByteArray();
        } finally {
            speech.close();
        }
    }

    /** Computes a maximum absolute PCM peak. / PCM의 절대 첨두값을 계산한다. */
    private static int peak(byte[] samples) {
        int maximum = 0;
        for (int i = 0; i < samples.length; i += 2) { // 리틀 엔디언 부호 있는 표본을 복원한다.
            maximum = Math.max(maximum, Math.abs((short) ((samples[i] & 255) | samples[i + 1] << 8)));
        }
        return maximum;
    }

    /** Measures frequency-band energy in the middle of a vowel using the discrete Fourier transform. / 이산 푸리에 변환으로 모음 중간의 주파수 대역 에너지를 잰다. */
    private static double band(byte[] pcm, int low, int high) {
        double energy = 0;
        for (int hz = low; hz <= high; hz += 40) { // 대역에 고르게 분포한 주파수의 에너지를 합산한다.
            double real = 0;
            double imaginary = 0;
            for (int i = 280; i < 1550 && 2 * i < pcm.length; i++) { // 음소 처음의 서서히 커지는 구간을 대부분 제외한다.
                short sample = (short) ((pcm[2 * i] & 255) | pcm[2 * i + 1] << 8);
                double angle = 2 * Math.PI * i * hz / EnglishSpeech.SAMPLE_RATE;
                real += Math.cos(angle) * sample;
                imaginary += Math.sin(angle) * sample;
            }
            energy += real * real + imaginary * imaginary;
        }
        return energy;
    }
}
