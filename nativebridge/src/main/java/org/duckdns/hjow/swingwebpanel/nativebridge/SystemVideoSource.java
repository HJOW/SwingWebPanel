package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.MediaException.Kind;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSourceException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;

/** Owns the system video and audio readers on one worker until close.
 * 닫을 때까지 시스템 영상·음성 판독기를 한 작업 스레드에서 관리한다. */
final class SystemVideoSource implements VideoSource {
    /** Selects the loaded operating system ABI. / 로딩한 운영체제 ABI를 선택한다. */
    private static final boolean LINUX = "Linux".equals(System.getProperty("os.name"));
    /** Ticks in one second. / 1초의 미디어 시간 단위 수다. */
    private static final long TICKS = 10000000L;
    /** Protects submission against simultaneous close. / 작업 제출과 닫기 사이의 경합을 막는다. */
    private final Object gate = new Object();
    /** Never shared between streams. / 스트림마다 독립적인 소유 스레드다. */
    private final ExecutorService owner = Executors.newSingleThreadExecutor(new ThreadFactory() {
        public Thread newThread(Runnable work) {
            Thread thread = new Thread(work, LINUX ? "swingwebpanel-gst-reader" : "swingwebpanel-mf-reader");
            thread.setDaemon(true);
            return thread;
        }
    });
    /** Dimensions, ticks, rate, channels and requested output depth.
     * 가로, 세로, 시간, 샘플레이트, 채널 수와 요청할 출력 비트 깊이다. */
    private final long[] meta = new long[6];
    /** Document track selection, when requested. / 요청한 경우 문서의 트랙 선택이다. */
    private TrackPlayback selection;
    /** Video track order in the demultiplexer. / 컨테이너 내 영상 트랙 순서다. */
    private final java.util.List<String> ids = new java.util.ArrayList<String>();
    /** Identifier of the system audio reader. / 시스템 음성 판독기 식별자다. */
    private String audioId;
    /** Video track currently open on the worker. / 작업자가 연 영상 트랙 순번이다. */
    private int active;
    /** Clockwise rotation of the first MP4 video track. / 첫 MP4 영상 트랙의 시계 방향 회전이다. */
    private int turns;
    /** Prevents new calls before cleanup. / 정리 전에 새 호출을 차단한다. */
    private volatile boolean closed;
    /** Next PCM frame on the playback thread. / 재생 스레드의 다음 PCM 프레임이다. */
    private long position;

    /** Creates a private worker before opening a source. / 소스를 열기 전에 전용 작업자를 만든다. */
    private SystemVideoSource() { }

    /** Opens only a complete local resource, preserving ownership in the caller.
     * 완성된 지역 리소스만 열고 소유권은 호출자에게 둔다.
     * @param data encoded resource / 인코딩된 리소스
     * @return ready source / 준비한 소스
     * @throws MediaException on invalid or unavailable input / 잘못된 입력 또는 미지원 시 */
    static SystemVideoSource open(final MediaData data) throws MediaException {
        return open(data, null);
    }

    /** Opens the stream with optional document track selection.
     * 문서 트랙 선택을 지정하여 스트림을 연다.
     * @param data encoded media / 인코딩된 미디어
     * @param tracks selection or null / 트랙 선택 또는 null
     * @return ready source / 준비한 소스
     * @throws MediaException on failure / 실패 시 */
    static SystemVideoSource open(final MediaData data, TrackPlayback tracks) throws MediaException {
        final SystemVideoSource result = new SystemVideoSource();
        result.selection = tracks;
        boolean success = false;
        try {
            result.call(new Callable<Void>() {
                public Void call() throws MediaException {
                    result.configure(data);
                    return null;
                }
            });
            success = true;
            return result;
        } finally {
            if (!success) {
                result.close();
            }
        }
    }

    /** Checks container signatures before passing bytes to the system.
     * 미디어 파운데이션에 바이트를 전달하기 전에 컨테이너 표지를 확인한다.
     * @param data original resource / 원본 리소스
     * @throws MediaException on read or format failure / 읽기 또는 형식 오류 시 */
    private void configure(MediaData data) throws MediaException {
        try {
            File file = data.getFile();
            WebmFile catalog = null;
            byte[] bytes = null;
            ByteSource input = data.open();
            try {
                // 재생 목록이나 주소를 운영체제에 넘기지 않는다.
                boolean webm = input.length() >= 4 && input.get(0) == 0x1a && input.get(1) == 0x45
                        && input.get(2) == 0xdf && input.get(3) == 0xa3;
                boolean mp4 = input.length() >= 12 && input.get(4) == 'f' && input.get(5) == 't'
                        && input.get(6) == 'y' && input.get(7) == 'p';
                if (!webm && !mp4) {
                    throw new MediaException(Kind.UNSUPPORTED_FORMAT, "Expected ISO BMFF or WebM");
                }
                if (mp4) {
                    try {
                        turns = org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4File.videoRotation(input);
                    } catch (MediaException failure) {
                        // 선택적인 회전 정보 조회가 불가능해도 시스템 판독기의 입력 범위는 유지한다.
                        if (failure.getKind() == Kind.CANCELLED || failure.getKind() == Kind.ACCESS_FAILED) throw failure;
                    }
                }
                // 일반 크기의 WebM에서만 공통 색인으로 실제 트랙 순서와 이름을 얻는다.
                if (webm && input.length() <= 64L * 1024 * 1024) {
                    try {
                        catalog = WebmFile.parseVideoSource(input, 200000, selection != null);
                        // Windows의 AV1 Main 10은 8비트 RGB 변환보다 먼저 P010 표본을 받는다.
                        for (WebmFile.Track track : catalog.getTracks()) {
                            if (track.getType() != 1) continue;
                            byte[] record = track.getCodecPrivate();
                            if (!LINUX && "V_AV1".equals(track.getCodecId()) && record != null
                                    && record.length >= 4 && (record[2] & 0x40) != 0) meta[5] = 10;
                            break;
                        }
                    } catch (MediaException failure) {
                        // 공통 색인이 해석하지 못하는 WebM도 시스템 판독기가 열 수 있다.
                        if (failure.getKind() != Kind.UNSUPPORTED_FORMAT) throw failure;
                    }
                }
                if (catalog != null) {
                    // 양쪽 시스템의 현재 RGB 출력은 별도 알파 블록을 버리므로 CPU 공급자에게 넘긴다.
                    for (WebmFile.Track track : catalog.getTracks()) {
                        if (track.hasAlpha() && track.isEnabled()) {
                            throw new MediaException(Kind.UNSUPPORTED_FORMAT, "Separate VP8 alpha requires the video module");
                        }
                    }
                }
                if (file == null) {
                    if (input.length() > DecodeLimits.DEFAULT_MAX_BYTES) {
                        throw new MediaException(Kind.TOO_LARGE, "Video memory input too large");
                    }
                    bytes = new byte[(int) input.length()];
                    if (input.read(0, bytes, 0, bytes.length) != bytes.length) {
                        throw new MediaException(Kind.CORRUPT, "Incomplete media data");
                    }
                }
            } finally {
                input.close();
            }
            if (closed || data.isReleased()) {
                throw cancelled();
            }
            String path = file == null ? null : file.getAbsolutePath();
            check(LINUX ? NativeBridgeLoader.linuxOpen(bytes, path == null ? null : path.getBytes("UTF-8"), meta)
                    : NativeBridgeLoader.windowsOpen(bytes, path, meta));
            DecodeLimits.DEFAULT.checkImageSize(meta[0], meta[1]);
            if (selection != null) publish(catalog);
        } catch (IOException ex) {
            throw new MediaException(data.isReleased() ? Kind.CANCELLED : Kind.ACCESS_FAILED, "Video input unavailable", ex);
        } catch (ByteSourceException ex) {
            throw ex.toMediaException();
        }
    }

    /** Publishes track identifiers in the same order as the system demultiplexer.
     * 시스템 디먹서와 같은 순서로 트랙 식별자를 공개한다.
     * @param file indexed WebM or null / 색인된 WebM 또는 null
     * @throws MediaException if the system cannot offer this selection / 선택을 지원할 수 없을 때 */
    private void publish(WebmFile file) throws MediaException {
        java.util.List<TrackPlayback.Track> tracks = new java.util.ArrayList<TrackPlayback.Track>();
        WebmFile.Track audio = null;
        int preferred = -1;
        int first = -1;
        if (file != null) {
            // 컨테이너가 지정한 기본 트랙이 없으면 첫 번째 영상을 사용한다.
            for (WebmFile.Track track : file.getTracks()) {
                if (track.getType() == 1) {
                    if (track.isEnabled() && !track.hasContentEncodings()) {
                        if (first == -1) first = ids.size();
                        if (track.isDefaultTrack() && preferred == -1) preferred = ids.size();
                    }
                    ids.add(Integer.toString(track.getNumber()));
                } else if (track.getType() == 2) {
                    if (audio != null) {
                        throw new MediaException(Kind.UNSUPPORTED_FORMAT, "Multiple audio tracks require a mixer");
                    }
                    audio = track;
                }
            }
        }
        if (ids.size() > 64) throw new MediaException(Kind.TOO_LARGE, "Too many video tracks");
        if (ids.isEmpty()) {
            ids.add("1");
            tracks.add(new TrackPlayback.Track("1", true, "", "", "", true));
        } else {
            if (first < 0) throw new MediaException(Kind.UNSUPPORTED_FORMAT, "No selectable video");
            if (preferred < 0) preferred = first;
            int ordinal = 0;
            // WebM의 트랙 번호는 영상 순번과 별개다.
            for (WebmFile.Track track : file.getTracks()) {
                if (track.getType() != 1) continue;
                if (track.isEnabled() && !track.hasContentEncodings()) {
                    tracks.add(new TrackPlayback.Track(ids.get(ordinal), true, "", track.getName(),
                            track.getLanguage(), ordinal == preferred));
                }
                ordinal++;
            }
        }
        if (hasAudio()) {
            audioId = audio == null ? "2" : Integer.toString(audio.getNumber());
            tracks.add(new TrackPlayback.Track(audioId, false, "", audio == null ? "" : audio.getName(),
                    audio == null ? "" : audio.getLanguage(), true));
        }
        selection.publish(tracks);
    }

    /** Classifies native failures so only unsupported formats allow a retry.
     * 시스템 오류를 분류해 형식 미지원만 재시도를 허용한다.
     * @param status system result / 시스템 반환값
     * @throws MediaException on failure / 실패 시 */
    private static void check(int status) throws MediaException {
        if (status >= 0) {
            return;
        }
        Kind kind = Kind.CORRUPT;
        // Linux의 내부 상태 값은 HRESULT와 구분한다.
        if (LINUX) {
            if (status == -1) kind = Kind.UNSUPPORTED_FORMAT;
            if (status == -3) kind = Kind.ACCESS_FAILED;
            if (status == -4) kind = Kind.TOO_LARGE;
            throw new MediaException(kind, "GStreamer reader status " + status);
        }
        // 지원하지 않는 스트림·미디어 형식 또는 미설치 디코더를 구분한다.
        if (status == 0xc00d36b3 || status == 0xc00d36b4 || status == 0xc00d36c4
                || status == 0xc00d3e98 || status == 0xc00d5212 || status == 0xc00d4654
                || status == 0xc00d6d6d || status == 0xc00d6d6e) {
            kind = Kind.UNSUPPORTED_FORMAT;
        } else if (status == 0x80070005 || status == 0x80070002 || status == 0x80030005 || status == 0x80030002) {
            kind = Kind.ACCESS_FAILED;
        } else if (status == 0x8007000e) {
            kind = Kind.TOO_LARGE;
        }
        throw new MediaException(kind, "Media Foundation HRESULT 0x" + Integer.toHexString(status));
    }

    /** Creates a cancellation result. / 취소 결과를 만든다.
     * @return cancelled operation / 취소한 작업 */
    private static MediaException cancelled() {
        return new MediaException(Kind.CANCELLED, "Video source closed");
    }

    /** Runs a native operation on the sole reader thread.
     * 유일한 판독기 스레드에서 네이티브 작업을 수행한다.
     * @param <T> result type / 결과 형식
     * @param operation owner task / 소유자 작업
     * @return operation result / 작업 결과
     * @throws MediaException on cancellation or decoding failure / 취소 또는 복호 실패 시 */
    private <T> T call(Callable<T> operation) throws MediaException {
        Future<T> future;
        synchronized (gate) {
            if (closed || Thread.currentThread().isInterrupted()) {
                throw cancelled();
            }
            future = owner.submit(operation);
        }
        try {
            T value = future.get();
            if (closed) {
                throw cancelled();
            }
            return value;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw cancelled();
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof MediaException) {
                throw (MediaException) cause;
            }
            if (cause instanceof VirtualMachineError) {
                throw (VirtualMachineError) cause;
            }
            throw new MediaException(Kind.CORRUPT, "System media read failed", cause);
        }
    }

    /** Reports actual sound availability. / 실제 음성 유무를 확인한다. */
    public boolean hasAudio() { return meta[3] > 0; }

    /** Returns samples per second or the silent clock. / 초당 샘플 수 또는 무음 시계를 반환한다. */
    public int getSampleRate() { return hasAudio() ? (int) meta[3] : 1000; }

    /** Returns interleaved channel count. / 교차 채널 수를 반환한다. */
    public int getChannels() { return hasAudio() ? (int) meta[4] : 1; }

    /** Returns the timeline length in frames. / 프레임 단위 시간축 길이를 반환한다. */
    public long getFrameCount() { return (meta[2] * getSampleRate() + TICKS - 1) / TICKS; }

    /** Local sources allow seeks. / 지역 소스는 탐색을 허용한다. */
    public boolean isSeekable() { return true; }

    /** Seeks the next audio read. / 다음 음성 읽기 위치를 정한다. */
    public synchronized void seekToFrame(long frame) throws MediaException {
        if (closed) throw cancelled();
        position = Math.max(0, Math.min(getFrameCount(), frame));
    }

    /** Delivers aligned PCM without retaining the caller's output array.
     * 호출자의 출력 배열을 보관하지 않고 정렬된 PCM을 전달한다. */
    public synchronized int read(byte[] buffer, int offset, int length) throws MediaException {
        if (closed || Thread.currentThread().isInterrupted()) throw cancelled();
        if (offset < 0 || length < 0 || length > buffer.length - offset) throw new IndexOutOfBoundsException();
        int align = 2 * getChannels();
        int frames = (int) Math.min(getFrameCount() - position, Math.min(length, 65536) / align);
        if (frames == 0) return -1;
        final int count = frames * align;
        final long first = position;
        if (hasAudio() && (selection == null || selection.audio().contains(audioId))) {
            byte[] block = call(new Callable<byte[]>() {
                public byte[] call() throws MediaException {
                    byte[] result = new byte[count];
                    check(LINUX ? NativeBridgeLoader.linuxAudio(first, result)
                            : NativeBridgeLoader.windowsAudio(first, result, 0, count));
                    return result;
                }
            });
            System.arraycopy(block, 0, buffer, offset, count);
        } else {
            Arrays.fill(buffer, offset, offset + count, (byte) 0);
        }
        position += frames;
        return count;
    }

    /** Returns a snapshot whose pixels are never reused. / 화소를 재사용하지 않는 화면을 반환한다. */
    public BufferedImage frameAt(double seconds) throws MediaException {
        final long target = Math.max(0L, Math.min(meta[2] - 1, Math.round(seconds * TICKS)));
        return call(new Callable<BufferedImage>() {
            public BufferedImage call() throws MediaException {
                int next = selection == null ? 0 : ids.indexOf(selection.video());
                if (next < 0) return null;
                // 일시 정지 중에도 시각은 유지하고 선택한 영상의 판독기만 변경한다.
                if (next != active) {
                    active = -1;
                    check(LINUX ? NativeBridgeLoader.linuxSelect(next, meta)
                            : NativeBridgeLoader.windowsSelect(next, meta));
                    DecodeLimits.DEFAULT.checkImageSize(meta[0], meta[1]);
                    active = next;
                }
                BufferedImage image = new BufferedImage((int) meta[0], (int) meta[1], BufferedImage.TYPE_INT_RGB);
                int[] data = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
                check(LINUX ? NativeBridgeLoader.linuxFrame(target, data)
                        : NativeBridgeLoader.windowsFrame(target, data));
                if (turns == 0 || active != 0) return image;
                int w = image.getWidth(), h = image.getHeight();
                BufferedImage display = new BufferedImage(turns == 2 ? w : h, turns == 2 ? h : w, BufferedImage.TYPE_INT_RGB);
                int[] dest = ((DataBufferInt) display.getRaster().getDataBuffer()).getData();
                // 트랙의 회전 행렬을 표시 좌표로 옮겨 각 원본 화소를 정확히 한 번 복사한다.
                for (int y = 0; y < h; y++) {
                    int index = turns == 1 ? h - 1 - y : turns == 2 ? dest.length - 1 - y * w : (w - 1) * h + y;
                    int step = turns == 1 ? h : turns == 2 ? -1 : -h;
                    for (int x = 0; x < w; x++, index += step) dest[index] = data[y * w + x]; // 표시 행렬의 한 축을 따른다.
                }
                return display;
            }
        });
    }

    /** Queues release after in-flight operations and terminates the private worker.
     * 진행 중인 작업 뒤에 해제를 예약하고 전용 작업자를 종료한다. */
    public void close() {
        synchronized (gate) {
            if (closed) return;
            closed = true;
            owner.execute(new Runnable() {
                public void run() {
                    if (LINUX) NativeBridgeLoader.linuxClose();
                    else NativeBridgeLoader.windowsClose();
                }
            });
            owner.shutdown();
        }
        // 소유 스레드는 COM 종료까지 살아 있어야 한다. EDT와 취소된 호출자는 기다리지 않는다.
        if (!java.awt.EventQueue.isDispatchThread() && !Thread.currentThread().isInterrupted()) {
            try {
                owner.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
