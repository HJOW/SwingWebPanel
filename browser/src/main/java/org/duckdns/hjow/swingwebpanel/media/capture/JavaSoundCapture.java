package org.duckdns.hjow.swingwebpanel.media.capture;

import java.io.IOException;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;

/** Uses the Java Sound microphone after the browser grants access. / 브라우저가 접근을 허용한 뒤 Java Sound 마이크를 사용한다. */
public final class JavaSoundCapture implements MediaCaptureProvider {
    /** Default device provider; creating it opens no device. / 기본 장치 공급자. 객체를 만들어도 장치를 열지 않는다. */
    public static final MediaCaptureProvider INSTANCE = new JavaSoundCapture();
    /** Microphone PCM sample rates in preference order. / 선호 순서대로 나열한 마이크 PCM 샘플 레이트. */
    private static final int[] SAMPLE_RATES = { 48000, 44100, 16000, 8000 };

    /** Creates the stateless Java Sound provider. / 상태 없는 Java Sound 공급자를 만든다. */
    private JavaSoundCapture() {
    }

    /** Opens the default microphone in supported mono PCM. / 기본 마이크를 지원하는 모노 PCM으로 연다.
     * @return microphone or null if none is available / 마이크, 사용할 수 없으면 null
     * @throws IOException when a supported line cannot be opened / 지원하는 라인을 열 수 없을 때 */
    public Audio openAudio() throws IOException {
        LineUnavailableException last = null;
        // 지원하는 형식 가운데 실제로 열 수 있는 첫 캡처 라인을 사용한다.
        for (int rate : SAMPLE_RATES) {
            AudioFormat format = new AudioFormat(rate, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
            if (!AudioSystem.isLineSupported(info)) {
                continue;
            }
            TargetDataLine line = null;
            boolean success = false;
            try {
                line = (TargetDataLine) AudioSystem.getLine(info);
                line.open(format);
                line.start();
                success = true;
                return new Microphone(line, format);
            } catch (LineUnavailableException busy) {
                last = busy;
            } finally {
                if (!success && line != null) {
                    line.close();
                }
            }
        }
        if (last != null) {
            throw new IOException("The microphone is unavailable", last);
        }
        return null;
    }

    /** Reports that Java Sound does not supply a camera. / Java Sound에 카메라 공급 기능이 없음을 나타낸다.
     * @return null indicating no camera / 카메라가 없어 null */
    public Video openVideo() {
        return null;
    }

    /** A single open Java Sound microphone input. / 열려 있는 Java Sound 마이크 입력 하나. */
    private static final class Microphone implements Audio {
        /** The open Java Sound input line. / 열려 있는 Java Sound 입력 라인. */
        private final TargetDataLine line;
        /** Format used to open the line. / 라인을 열 때 사용한 형식. */
        private final AudioFormat format;

        /** Records the new input. / 새 입력을 보관한다.
         * @param line started data line / 시작한 데이터 라인
         * @param format fixed PCM format / 고정 PCM 형식 */
        Microphone(TargetDataLine line, AudioFormat format) {
            this.line = line;
            this.format = format;
        }

        /** Reports the public default microphone label. / 공개 기본 마이크 이름을 반환한다.
         * @return human readable label / 읽을 수 있는 이름 */
        public String getLabel() {
            return "Default microphone";
        }

        /** Reports the captured PCM format. / 캡처하는 PCM 형식을 반환한다.
         * @return current line format / 현재 라인 형식 */
        public AudioFormat getFormat() {
            return format;
        }

        /** Reads a block of complete PCM frames. / 완전한 PCM 프레임의 블록을 읽는다.
         * @param target destination bytes / 대상 바이트
         * @return bytes read or minus one after closing / 읽은 바이트 수 또는 닫힌 뒤 -1 */
        public int read(byte[] target) {
            int bytes = line.read(target, 0, target.length);
            return bytes > 0 ? bytes : -1;
        }

        /** Closes the line and unblocks the capture worker. / 라인을 닫아 캡처 작업자를 깨운다. */
        public void close() {
            line.close();
        }
    }
}
