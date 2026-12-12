package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoDecoder;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoProvider;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.Vp8RtpAssembler;

/** Decodes one negotiated incoming video stream off the UDP and Swing threads. / 협상한 수신 비디오 스트림 하나를 UDP 및 Swing 밖의 스레드에서 복호한다. */
public final class RtcLiveVideo {
    /** VP8 timestamp frequency in RTP. / RTP에서 VP8 타임스탬프의 주파수. */
    private static final double CLOCK_HZ = 90000.0;
    /** Mask for unsigned RTP timestamps. / 부호 없는 RTP 타임스탬프의 마스크. */
    private static final long RTP_TIMESTAMP_MASK = 0xffffffffL;

    /** The current read-only image together with its live presentation position. / 현재 읽기 전용 이미지와 실시간 표시 위치. */
    public static final class Picture {
        /** Visible VP8 RGB frame. / 표시할 VP8 RGB 화면. */
        private final BufferedImage image;
        /** Elapsed media time in seconds. / 초 단위로 경과한 미디어 시간. */
        private final double seconds;

        /** Captures one visible picture. / 표시 화면 하나를 확보한다.
         * @param image completed RGB image / 완성 RGB 이미지
         * @param seconds elapsed media seconds / 경과한 미디어 초 */
        Picture(BufferedImage image, double seconds) {
            this.image = image;
            this.seconds = seconds;
        }

        /** Returns the image shared with presentation. / 표시 계층과 공유하는 이미지를 반환한다.
         * @return read-only decoded image / 읽기 전용 복호 이미지 */
        public BufferedImage getImage() {
            return image;
        }

        /** Returns the media clock position of the frame. / 프레임의 미디어 시계 위치를 반환한다.
         * @return elapsed seconds from the first picture timestamp / 첫 화면 타임스탬프부터 경과한 초 */
        public double getSeconds() {
            return seconds;
        }
    }

    /** Authenticated receive path supplying complete pictures. / 완성 화면을 제공하는 인증 수신 경로. */
    private final RtcVp8Transport route;
    /** Optional module capable of opening one independent VP8 decoder. / 독립 VP8 복호기를 열 수 있는 선택 모듈. */
    private final LiveVideoProvider provider;
    /** Notification after picture or lifetime changes, issued on the decoding thread or during closure. / 복호 스레드 또는 종료 중에 보내는 화면·수명 변경 통지. */
    private final Runnable changed;
    /** Worker for the lifetime of the receive track. / 수신 트랙 동안 사용하는 작업 스레드. */
    private final Thread worker;
    /** Current visible picture, or null when none is available. / 현재 표시 화면. 화면이 없으면 null. */
    private volatile Picture picture;
    /** Whether playback and presentation have ended. / 재생과 표시가 끝났는지 여부. */
    private volatile boolean ended;

    /** Attaches a decoder and starts a daemon for this receive stream. / 이 수신 스트림에 복호기를 연결하고 데몬을 시작한다.
     * @param route negotiated video path / 협상한 비디오 경로
     * @param provider available live video provider / 사용 가능한 실시간 비디오 공급자
     * @param changed optional picture and end notification / 선택 화면 및 종료 통지 */
    RtcLiveVideo(RtcVp8Transport route, LiveVideoProvider provider, Runnable changed) {
        this.route = route;
        this.provider = provider;
        this.changed = changed;
        worker = new Thread(new Runnable() {
            /** Runs the sole decoder worker. / 단일 복호 작업 스레드를 실행한다. */
            public void run() {
                decodeFrames();
            }
        }, "swingwebpanel-vp8-playback");
        worker.setDaemon(true);
        worker.start();
    }

    /** Returns the latest picture and time as one snapshot. / 마지막 화면과 시각을 하나의 스냅샷으로 반환한다.
     * @return current picture or null before decoding or after close / 현재 화면. 복호 전 또는 닫힌 뒤에는 null */
    public Picture getPicture() {
        return picture;
    }

    /** Reports termination of the track's presentation. / 트랙 표시가 종료됐는지 알려 준다.
     * @return true after playback terminates / 재생이 종료됐으면 true */
    public boolean isEnded() {
        return ended;
    }

    /** Reads frames sequentially and publishes the latest rendered image. / 프레임을 순서대로 읽고 최신 표시 이미지를 게시한다. */
    private void decodeFrames() {
        LiveVideoDecoder decoder = null;
        try {
            decoder = provider.openVp8Stream();
            long previous = -1;
            long elapsed = 0;
            while (!ended) { // 소켓 수신이나 화면 표시 스레드를 막지 않고 압축 화면을 기다린다.
                Vp8RtpAssembler.Frame[] batch = route.awaitFrames();
                if (batch == null) {
                    break;
                }
                for (Vp8RtpAssembler.Frame frame : batch) { // 참조 프레임의 순서대로 복호한다.
                    if (ended) {
                        return;
                    }
                    long timestamp = frame.getTimestamp();
                    if (previous >= 0) {
                        elapsed += (timestamp - previous) & RTP_TIMESTAMP_MASK;
                    }
                    previous = timestamp;
                    try {
                        BufferedImage image = decoder.decode(frame.getData(), frame.isDiscontinuous());
                        if (image != null) {
                            publish(new Picture(image, elapsed / CLOCK_HZ));
                        }
                    } catch (MediaException error) {
                        if (error.getKind() == MediaException.Kind.CANCELLED) {
                            return;
                        }
                        // 손상 뒤 복호기가 새 키 프레임에서 복구할 수 있게 수신을 계속한다.
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            try {
                if (decoder != null) {
                    decoder.close();
                }
            } finally {
                finish();
            }
        }
    }

    /** Stops decoding and releases the currently published picture without waiting on the Swing thread. / Swing 스레드를 기다리게 하지 않고 복호를 끝내고 현재 게시 화면을 해제한다. */
    public void close() {
        try {
            finish();
        } finally {
            worker.interrupt();
        }
    }

    /** Updates the snapshot only while the track remains live. / 트랙이 살아 있는 동안만 스냅샷을 갱신한다.
     * @param next decoded picture and media time / 복호 화면 및 미디어 시각 */
    private void publish(Picture next) {
        synchronized (this) {
            if (ended) {
                return;
            }
            picture = next;
        }
        notifyChange();
    }

    /** Publishes termination once and releases the snapshot. / 종료를 한 번만 게시하고 스냅샷을 해제한다. */
    private void finish() {
        synchronized (this) {
            if (ended) {
                return;
            }
            picture = null;
            ended = true;
        }
        notifyChange();
    }

    /** Signals a view that its snapshot may have changed. / 스냅샷이 바뀌었을 수 있음을 뷰에 알린다. */
    private void notifyChange() {
        if (changed != null) {
            changed.run();
        }
    }
}
