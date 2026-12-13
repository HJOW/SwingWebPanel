package uicheck;

import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.media.capture.JavaSoundCapture;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;

/** Checks one real Java Sound input without saving or displaying captured samples. / 캡처 표본을 저장하거나 표시하지 않고 실제 Java Sound 입력 하나를 확인한다. */
public final class MicrophoneProbe {
    /** Prevents construction of the command-line tool. / 명령줄 도구의 생성을 막는다. */
    private MicrophoneProbe() {
    }

    /** Opens the configured default input when explicitly run and checks its lifetime. / 명시적으로 실행하면 기본 입력을 열고 수명을 검증한다.
     * @param args empty arguments / 빈 인수 배열
     * @throws Exception if the device does not deliver or close in time / 장치의 전달 또는 닫힘이 제한 시간에 완료되지 않을 때 */
    public static void main(String[] args) throws Exception {
        if (args.length != 0) {
            throw new IllegalArgumentException("Usage: MicrophoneProbe");
        }
        FutureTask<String> probe = new FutureTask<String>(new Callable<String>() {
            /** Opens, reads and releases the default input in the bounded worker. / 제한된 작업자에서 기본 입력을 열고 읽은 뒤 해제한다.
             * @return format and count only, or null for absent input / 형식과 표본 수만 반환. 입력이 없으면 null
             * @throws Exception if the active input fails / 활성 입력이 실패할 때 */
            public String call() throws Exception {
                MediaCaptureProvider.Audio input = JavaSoundCapture.INSTANCE.openAudio();
                if (input == null) {
                    return null;
                }
                float rate = input.getFormat().getSampleRate();
                int frameSize = input.getFormat().getFrameSize();
                byte[] pcm = new byte[Math.max(1, (int) rate / 25) * frameSize];
                int count;
                try {
                    count = input.read(pcm);
                } finally {
                    Arrays.fill(pcm, (byte) 0);
                    input.close();
                }
                if (count <= 0 || count % frameSize != 0) {
                    throw new IllegalStateException("The input did not supply complete PCM frames");
                }
                return "rate=" + (int) rate + " frames=" + count / frameSize + " closed";
            }
        });
        Thread worker = new Thread(probe, "swingwebpanel-microphone-probe");
        worker.setDaemon(true);
        worker.start();
        String result;
        try {
            result = probe.get(8, TimeUnit.SECONDS);
        } finally {
            probe.cancel(true);
        }
        if (result == null) {
            System.err.println("[microphone-probe] no supported Java Sound microphone");
            System.exit(2);
            return;
        }
        System.out.println("[microphone-probe] " + result);
    }
}
