package org.duckdns.hjow.swingwebpanel.media.capture;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;

/** Uses the Java Sound microphone after the browser grants access. / 브라우저가 접근을 허용한 뒤 Java Sound 마이크를 사용한다. */
public final class JavaSoundCapture implements MediaCaptureProvider.Catalog {
    /** Default device provider; creating it opens no device. / 기본 장치 공급자. 객체를 만들어도 장치를 열지 않는다. */
    public static final MediaCaptureProvider INSTANCE = new JavaSoundCapture();
    /** Microphone PCM sample rates in preference order. / 선호 순서대로 나열한 마이크 PCM 샘플 레이트. */
    private static final int[] SAMPLE_RATES = { 48000, 44100, 16000, 8000 };

    /** Creates the stateless Java Sound provider. / 상태 없는 Java Sound 공급자를 만든다. */
    private JavaSoundCapture() {
    }

    /** Discovers mic-capable Java Sound mixers without opening any line. / 오디오 라인을 개방하지 않고 마이크를 지원하는 Java Sound 믹서를 찾는다.
     * @return default microphone followed by any other compatible inputs / 기본 마이크 다음에 호환 가능한 다른 입력이 오는 목록 */
    public List<Device> listDevices() {
        List<Device> devices = new ArrayList<Device>();
        Mixer.Info preferred = null;
        try {
            preferred = AudioSystem.getMixer(null).getMixerInfo();
        } catch (IllegalArgumentException unavailable) {
            // 기본 믹서가 지정되지 않아도 열거되는 입력을 사용할 수 있다.
        }
        Map<String, Integer> duplicates = new HashMap<String, Integer>();
        for (Mixer.Info info : AudioSystem.getMixerInfo()) { // PCM 입력을 지원하는 믹서를 골라 기본 입력을 앞에 둔다.
            Mixer mixer;
            try {
                mixer = AudioSystem.getMixer(info);
            } catch (IllegalArgumentException disconnected) {
                continue;
            }
            if (!supportsMicrophone(mixer)) {
                continue;
            }
            String identifier = info.getName() + '\n' + info.getVendor() + '\n' + info.getDescription() + '\n' + info.getVersion();
            Integer seen = duplicates.get(identifier);
            int sequence = seen == null ? 1 : seen.intValue() + 1;
            duplicates.put(identifier, Integer.valueOf(sequence));
            Device entry = new Device(false, identifier + '\n' + sequence, null, info.getName());
            if (info.equals(preferred)) {
                devices.add(0, entry);
            } else {
                devices.add(entry);
            }
        }
        return devices;
    }

    /** Checks that a mixer can supply one of the PCM capture formats. / 믹서가 캡처에 쓰는 PCM 형식 중 하나를 공급할 수 있는지 확인한다.
     * @param mixer available Java Sound mixer / 사용 가능한 Java Sound 믹서
     * @return true if the mixer can supply input / 믹서가 입력을 제공할 수 있으면 true */
    private static boolean supportsMicrophone(Mixer mixer) {
        for (int rate : SAMPLE_RATES) { // 실제 마이크 개방과 같은 PCM 형식을 조회한다.
            if (mixer.isLineSupported(new DataLine.Info(TargetDataLine.class, microphoneFormat(rate)))) {
                return true;
            }
        }
        return false;
    }

    /** Describes a compatible mono PCM microphone format. / 지원하는 모노 PCM 마이크 형식을 설명한다.
     * @param rate requested sample rate / 요청한 샘플 레이트
     * @return suitable Java Sound PCM format / 알맞은 Java Sound PCM 형식 */
    private static AudioFormat microphoneFormat(int rate) {
        return new AudioFormat(rate, 16, 1, true, false);
    }

    /** Opens the default microphone in supported mono PCM. / 기본 마이크를 지원하는 모노 PCM으로 연다.
     * @return microphone or null if none is available / 마이크, 사용할 수 없으면 null
     * @throws IOException when a supported line cannot be opened / 지원하는 라인을 열 수 없을 때 */
    public Audio openAudio() throws IOException {
        LineUnavailableException last = null;
        // 지원하는 형식 가운데 실제로 열 수 있는 첫 캡처 라인을 사용한다.
        for (int rate : SAMPLE_RATES) {
            AudioFormat format = microphoneFormat(rate);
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
