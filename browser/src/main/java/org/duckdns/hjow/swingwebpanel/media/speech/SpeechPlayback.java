package org.duckdns.hjow.swingwebpanel.media.speech;

import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutput;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;

/** Streams synthesized speech to an output on a thread independent of Swing and the script realm. / Swing과 스크립트 렐름에서 독립된 스레드로 합성 음성을 출력한다. */
public final class SpeechPlayback implements Runnable {
    /** Receives playback notifications on the audio thread. / 오디오 스레드에서 재생 알림을 받는다. */
    public interface Listener {
        /** Reports a start, pause, resume, word boundary or successful end. / 시작, 일시정지, 재개, 단어 경계 또는 성공 종료를 보고한다. */
        void event(String type, int index, int length, double elapsed);

        /** Reports a terminal Web Speech error code. / 종료 원인인 Web Speech 오류 코드를 보고한다. */
        void failed(String error);
    }

    /** Factory for foreground PCM output. / 전경 PCM 출력 팩터리. */
    private final AudioOutputFactory outputs;
    /** Callback target that queues notifications for the owning document. / 소유 문서로 알림을 큐에 넣는 콜백 대상. */
    private final Listener listener;
    /** Utterance text prepared for the synthesizer. / 합성기에 전달할 발화 텍스트. */
    private final String text;
    /** Speech rate. / 재생 속도. */
    private final double rate;
    /** Speech pitch. / 음성 높이. */
    private final double pitch;
    /** Speech volume. / 음량. */
    private final double volume;
    /** Thread that owns the source and output. / PCM 소스와 출력을 소유한 스레드. */
    private final Thread thread;
    /** Desired output pause state. / 출력에 요청한 일시정지 상태. */
    private volatile boolean pause;
    /** Whether cancellation should stop the audio thread. / 취소로 오디오 스레드가 중단되어야 하는지 여부. */
    private volatile boolean stopped;

    /** Creates a stopped playback operation for one utterance. / 재생을 시작하기 전 발화 작업 하나를 만든다. */
    public SpeechPlayback(AudioOutputFactory factory, Listener callback, String text, double rate, double pitch, double volume) {
        outputs = factory;
        listener = callback;
        this.text = text;
        this.rate = rate;
        this.pitch = pitch;
        this.volume = volume;
        thread = new Thread(this, "swingwebpanel-speech-synthesis");
        thread.setDaemon(true);
    }

    /** Starts synthesis and playback on the operation's thread. / 이 작업의 스레드에서 합성과 재생을 시작한다. */
    public void start() {
        thread.start();
    }

    /** Changes the requested playback pause state without blocking the caller. / 호출자를 기다리게 하지 않고 재생 일시정지 상태를 바꾼다. */
    public synchronized void setPaused(boolean paused) {
        pause = paused;
        notifyAll();
    }

    /** Requests that synthesis and audio output stop. / 합성과 음성 출력을 중단하도록 요청한다. */
    public synchronized void cancel() {
        stopped = true;
        notifyAll();
    }

    /** Owns opening and closing the audio line, and maps terminal errors to Web Speech. / 음성 라인을 열고 닫으며 종료 오류를 Web Speech 코드로 변환한다. */
    public void run() {
        EnglishSpeech speech = null;
        AudioOutput output = null;
        String error = null;
        double elapsed = -1;
        try {
            speech = new EnglishSpeech(text, rate, pitch, volume);
            awaitResume();
            if (stopped) {
                return;
            }
            if (speech.getFrameCount() > 0) {
                output = outputs == null ? null : outputs.open(speech.getSampleRate(), speech.getChannels());
                if (output == null) {
                    throw new MediaException(MediaException.Kind.ACCESS_FAILED, "no speech audio output");
                }
            }
            elapsed = play(speech, output);
        } catch (MediaException e) {
            error = e.getKind() == MediaException.Kind.ACCESS_FAILED ? "audio-hardware" : "synthesis-failed";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            error = "interrupted";
        } catch (RuntimeException e) {
            error = "synthesis-failed";
        } finally {
            if (speech != null) {
                speech.close();
            }
            if (output != null) {
                if (stopped) {
                    output.stop();
                    output.flush();
                }
                output.close();
            }
        }
        if (!stopped) {
            if (error != null) {
                listener.failed(error);
            } else if (elapsed >= 0) {
                listener.event("end", text.length(), 0, elapsed);
            }
        }
    }

    /** Writes whole PCM frames and tracks boundaries using the rendered audio position. / 완전한 PCM 프레임을 쓰고 실제 재생 위치에 해당하는 경계를 알린다. */
    private double play(EnglishSpeech speech, AudioOutput output) throws MediaException, InterruptedException {
        awaitResume();
        if (stopped) {
            return -1;
        }
        listener.event("start", 0, 0, 0);
        if (output == null) {
            return 0;
        }
        output.start();
        byte[] buffer = new byte[2048];
        int count = 0;
        int offset = 0;
        long written = 0;
        int wordIndex = 0;
        int charIndex = 0;
        List<EnglishSpeech.Boundary> words = speech.getBoundaries();
        while (!stopped) { // 다음 PCM 블록을 쓰고 실제 재생 위치에 따른 이벤트를 알린다.
            long queued = output.getQueuedFrames();
            long rendered = Math.max(0, written - queued);
            double elapsed = (double) rendered / speech.getSampleRate();
            while (wordIndex < words.size() && words.get(wordIndex).frame <= rendered) { // 이미 재생을 시작한 단어의 경계를 순서대로 알린다.
                EnglishSpeech.Boundary word = words.get(wordIndex++);
                charIndex = word.index;
                listener.event("boundary", word.index, word.length, (double) word.frame / speech.getSampleRate());
            }
            if (count < 0 && queued == 0) {
                return elapsed;
            }
            if (pause) {
                output.stop();
                listener.event("pause", charIndex, 0, elapsed);
                awaitResume();
                if (stopped) {
                    return -1;
                }
                output.start();
                listener.event("resume", charIndex, 0, elapsed);
            }
            if (offset == count) {
                count = speech.read(buffer, 0, buffer.length);
                offset = 0;
            }
            int sent = count > 0 ? output.write(buffer, offset, count - offset) : 0;
            written += sent / 2;
            offset += sent;
            if (sent == 0) {
                awaitOutput();
            }
        }
        return -1;
    }

    /** Waits for resume or cancellation without using a Swing thread. / Swing 스레드를 사용하지 않고 재개 또는 취소를 기다린다. */
    private synchronized void awaitResume() throws InterruptedException {
        while (pause && !stopped) { // 일시정지 상태가 실제로 바뀔 때까지 대기한다.
            wait();
        }
    }

    /** Waits briefly for a full hardware buffer, with a wakeup on cancellation. / 꽉 찬 장치 버퍼를 잠시 기다리며 취소가 있으면 바로 깨어난다. */
    private synchronized void awaitOutput() throws InterruptedException {
        if (!stopped) {
            wait(6L);
        }
    }
}
