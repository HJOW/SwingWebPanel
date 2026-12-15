package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.js.host.web.MediaStreamApi.Stream;
import org.duckdns.hjow.swingwebpanel.js.host.web.MediaStreamApi.Track;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.flac.FlacPcmEncoder;
import org.duckdns.hjow.swingwebpanel.media.audio.ogg.OggRecordingWriter;
import org.duckdns.hjow.swingwebpanel.media.audio.vorbis.VorbisPcmEncoder;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmRecordingWriter;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcAudioPacketizer;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcLiveAudio;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcLiveVideo;

/** Captures and serializes a MediaRecorder session outside the document thread. / 문서 스레드 밖에서 MediaRecorder 세션의 캡처와 직렬화를 담당한다. */
final class RecordingSession implements Runnable, WebRequestSource.Call {
    /** Maximum number of tracks encoded together. / 동시에 인코딩할 최대 트랙 수. */
    static final int MAX_TRACKS = 16;
    /** Limit on accepted but not yet encoded audio capture blocks. / 수신 후 아직 인코딩하지 않은 오디오 캡처 블록의 한도. */
    private static final int MAX_AUDIO_BLOCKS = 128;
    /** Maximum number of bytes retained for the next data event. / 다음 데이터 이벤트에 보관할 최대 바이트 수. */
    private static final int MAX_CHUNK_BYTES = 32 * 1024 * 1024;
    /** Upper bound for source geometry when no dimensions have yet been observed. / 아직 미디어 크기를 받지 못한 입력의 대기 시간. */
    private static final long VIDEO_START_WAIT_MS = 250;
    /** Maximum target sampling frequency for software VP8. / 소프트웨어 VP8의 목표 최대 화면 갱신 빈도. */
    private static final long VIDEO_INTERVAL_MILLIS = 33;
    /** Time to reorder audio packets and video frames before multiplexing. / 다중화 전 영상 프레임과 오디오 패킷의 순서를 정리할 시간. */
    private static final long INTERLEAVE_MILLIS = 120;

    /** Reports container data and lifecycle decisions back to the owning recorder. / 소유 녹음기에게 컨테이너 데이터와 수명 결정을 알린다. */
    interface Listener {
        /** Reports pause or resume at its FIFO position. / FIFO 순서로 일시정지나 재개를 알린다. */
        void stateEvent(String name);

        /** Reports the next owned Blob bytes. / 다음 소유 Blob 바이트를 알린다. */
        void data(byte[] bytes, double timecode);

        /** Reports final data and an optional recording failure. / 마지막 데이터와 선택적인 녹음 실패를 알린다. */
        void ended(RecordingSession session, byte[] bytes, double timecode, String error, String message);
    }

    /** Owning document's scheduling and cancellation facade. / 소유 문서의 예약·취소 연결. */
    private final WebApis web;
    /** Stream observed for track changes and automatic stop. / 트랙 변경과 자동 정지를 관찰하는 스트림. */
    private final Stream stream;
    /** Stream membership at the beginning of the recording. / 녹음 시작 시 스트림의 구성원. */
    private final List<Track> membership;
    /** Writer callbacks, always dispatched by the owning bindings. / 소유 바인딩이 전달하는 출력 콜백. */
    private final Listener listener;
    /** Codec and container selection. / 코덱·컨테이너 선택. */
    private final RecorderFormat format;
    /** Software VP8 encoder when available. / 사용 가능한 소프트웨어 VP8 인코더. */
    private final LiveVideoEncoder videoEncoder;
    /** Output slice duration or -1 for requestData and stop only. / 출력 조각 기한, 명시 요청 또는 정지만 처리하면 -1. */
    private final long timeslice;
    /** Previously stopped recording whose final events must be queued first. / 마지막 이벤트를 먼저 올려야 하는 이전 녹음. */
    private RecordingSession previous;
    /** Marks that this worker sent its final event or was cancelled. / 마지막 이벤트를 보냈거나 취소했음을 표시한다. */
    private final CountDownLatch done = new CountDownLatch(1);
    /** Audio and video route records in track number order. / 트랙 번호 순서의 음성 및 영상 경로 레코드. */
    private final List<Input> inputs = new ArrayList<Input>();
    /** Captured PCM ready for encoding. / 인코딩할 준비가 된 캡처 PCM. */
    private final ArrayBlockingQueue<AudioBlock> audio = new ArrayBlockingQueue<AudioBlock>(MAX_AUDIO_BLOCKS);
    /** Script commands reflected in their invocation order. / 호출 순서에 맞춰 적용할 스크립트 명령. */
    private final ConcurrentLinkedQueue<String> commands = new ConcurrentLinkedQueue<String>();
    /** Encoded packets waiting briefly to be merged by timestamp. / 타임스탬프 순으로 합치기 위해 잠깐 기다리는 인코딩 패킷. */
    private final PriorityQueue<Packet> pending = new PriorityQueue<Packet>();
    /** Current output bytes, reset between data events. / 데이터 이벤트 사이에 초기화하는 현재 출력 바이트. */
    private final ByteArrayOutputStream chunk = new ByteArrayOutputStream();
    /** Receives notifications on the document thread. / 문서 스레드에서 통지를 받는다. */
    private final Runnable streamObserver = new Runnable() {
        /** Stops on membership change or once all tracks end. / 구성원 변경 또는 모든 트랙 종료 시 녹음을 끝낸다. */
        public void run() {
            if (stream.trackSnapshot() != membership) {
                stop("InvalidModificationError", "The recorded stream track set changed");
            } else if (!stream.isActive()) {
                stop(null, null);
            }
        }
    };
    /** Whether PCM should no longer be accepted. / 더 이상 PCM을 받지 않는지 여부. */
    private volatile boolean stopping;
    /** Whether the document closed and must receive no more events. / 문서가 닫혀 추가 이벤트를 받지 않는지 여부. */
    private volatile boolean cancelled;
    /** Failure name forwarded when stopping in error. / 오류로 정지할 때 전달할 이름. */
    private String stopError;
    /** Failure detail forwarded when stopping in error. / 오류로 정지할 때 전달할 설명. */
    private String stopMessage;
    /** Start of the recording clock in monotonic nanoseconds. / 단조 나노초 단위 녹음 시계 시작. */
    private long started;
    /** Pause starting instant, zero during recording. / 일시정지 시작 때의 시각. 녹음 중이면 0. */
    private long pauseStarted;
    /** Total inactive interval subtracted from the clock. / 시계에서 뺄 누적 비활성 시간. */
    private long pausedTime;
    /** Frozen stop time while the worker drains accepted data. / 수신 데이터를 마저 쓰는 동안 고정하는 정지 시각. */
    private long stopped;
    /** Ogg container writer when chosen. / 선택한 경우 Ogg 컨테이너 출력기. */
    private OggRecordingWriter ogg;
    /** WebM container writer when chosen. / 선택한 경우 WebM 컨테이너 출력기. */
    private WebmRecordingWriter webm;
    /** Sequence number to stabilize packet order at the same time. / 시각이 같을 때 패킷 순서를 유지하는 순번. */
    private long packetOrder;
    /** Last timestamp written by the container. / 마지막으로 쓴 컨테이너 타임스탬프. */
    private long lastTimestamp;
    /** First packet timestamp belonging to the current chunk, or -1. / 현재 조각 첫 패킷 타임스탬프, 없으면 -1. */
    private long chunkStart = -1;
    /** Whether the first chunk has already been delivered. / 첫 조각을 이미 전달했는지 여부. */
    private boolean emitted;
    /** Most recent BlobEvent timecode. / 가장 최근 BlobEvent의 타임코드. */
    private double lastTimecode;
    /** End of the previous scheduled slice on the active clock. / 활성 시계에서 이전 예약 조각의 끝. */
    private long lastSlice;

    /** Creates a session from the validated live track set of an active stream. / 활성 스트림의 검증된 실시간 트랙 집합으로 세션을 만든다. */
    RecordingSession(WebApis web, Stream stream, List<Track> tracks, RecorderFormat format, LiveVideoEncoder encoder,
            long timeslice, RecordingSession previous, Listener listener) {
        this.web = web;
        this.stream = stream;
        membership = stream.trackSnapshot();
        this.format = format;
        videoEncoder = encoder;
        this.timeslice = timeslice;
        this.previous = previous;
        this.listener = listener;
        for (Track track : tracks) { // 활성 트랙의 원래 순서가 컨테이너 트랙 번호가 된다.
            inputs.add(new Input(track, inputs.size() + 1));
        }
    }

    /** Starts the worker and observes the original stream, without opening a new device. / 새 장치를 열지 않고 작업자를 시작해 원래 스트림을 관찰한다. */
    void launch() {
        stream.addObserver(streamObserver);
        web.track(this);
        Thread worker = new Thread(this, "swingwebpanel-media-recorder");
        worker.setDaemon(true);
        worker.start();
    }

    /** Pauses input immediately and queues the matching event in worker order. / 입력을 즉시 일시정지하고 작업자 순서에 맞춰 이벤트를 예약한다. */
    synchronized void pause(boolean value) {
        long now = System.nanoTime();
        if (value) {
            pauseStarted = now;
            commands.add("pause");
        } else {
            if (started != 0) {
                pausedTime += now - pauseStarted;
            }
            pauseStarted = 0;
            commands.add("resume");
        }
    }

    /** Queues a data request, including when recording is paused. / 녹음이 일시정지된 경우에도 데이터 요청을 예약한다. */
    void requestData() {
        commands.add("dataavailable");
    }

    /** Stops accepting samples and schedules completion after already accepted input. / 표본 수신을 멈추고 받은 입력을 처리한 뒤 종료하도록 예약한다. */
    synchronized void stop(String error, String message) {
        if (!stopping) {
            stopError = error;
            stopMessage = message;
            stopped = System.nanoTime();
            stopping = true;
        }
    }

    /** Releases the recording with its page, without closing the source device. / 출처 장치를 닫지 않고 페이지와 함께 녹음을 해제한다. */
    public void cancel() {
        cancelled = true;
        stop(null, null);
        stream.removeObserver(streamObserver);
    }

    /** Encodes accepted input and closes every recording subscription. / 수신한 입력을 인코딩하고 모든 녹음 구독을 닫는다. */
    public void run() {
        try {
            RecordingSession waitingFor = previous;
            previous = null;
            if (waitingFor != null) {
                waitingFor.done.await();
            }
            if (cancelled) {
                return;
            }
            synchronized (this) {
                started = System.nanoTime();
                if (pauseStarted != 0) {
                    pauseStarted = started;
                }
                if (stopped != 0 && stopped < started) {
                    stopped = started;
                }
            }
            for (Input input : inputs) { // 장치를 새로 열지 않고 기존 미디어 출처를 구독한다.
                input.attach();
            }
            listener.stateEvent("start");
            if (!stopping && !isPaused()) {
                for (Input input : inputs) { // 시작할 때 이미 확보한 첫 화면을 초기 시각에 기록한다.
                    input.captureVideo(0);
                }
            }
            encodeUntilStop();
            if (!cancelled) {
                drainAudio();
                commands();
                for (Input input : inputs) { // 마지막 부분 오디오와 Vorbis의 겹침을 끝까지 내보낸다.
                    input.finishAudio();
                }
                outputPackets(true);
                if (ogg != null) {
                    ogg.finish();
                }
                listener.ended(this, take(), timecode(), stopError, stopMessage);
            }
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            fail(failure);
        } catch (Exception failure) {
            fail(failure);
        } finally {
            for (Input input : inputs) { // 정상·오류·문서 종료에서 모든 캡처 구독을 해제한다.
                input.detach();
            }
            stream.removeObserver(streamObserver);
            web.untrack(this);
            audio.clear();
            commands.clear();
            pending.clear();
            done.countDown();
        }
    }

    /** Runs the bounded capture and encoding loop. / 제한된 캡처와 인코딩 반복을 진행한다. */
    private void encodeUntilStop() throws InterruptedException, MediaException, IOException {
        long lastVideo = -1;
        while (!stopping && !cancelled) { // 활성 중 입력, 이벤트 조각과 영상 샘플링을 차례로 진행한다.
            long now = time();
            if (!isPaused()) {
                if (lastVideo < 0 || now - lastVideo >= VIDEO_INTERVAL_MILLIS) {
                    for (Input input : inputs) { // 각 영상 트랙의 최신 화면을 읽고 원격 오디오 구독을 갱신한다.
                        input.refreshRemote();
                        input.captureVideo(now);
                    }
                    lastVideo = now;
                }
            }
            drainAudio();
            outputPackets(false);
            commands();
            if (timeslice >= 0 && now - lastSlice >= timeslice && !isPaused()) {
                emitData();
            }
            Thread.sleep(5);
        }
    }

    /** Reads up to one bounded queue of PCM arriving from independent capture threads. / 독립 캡처 스레드에서 도착한 한정 큐 분량의 PCM을 읽는다. */
    private void drainAudio() throws MediaException, IOException {
        for (int i = 0; i < MAX_AUDIO_BLOCKS; i++) { // 지나치게 빠른 장치가 다른 작업을 굶기지 않도록 처리 횟수를 제한한다.
            AudioBlock block = audio.poll();
            if (block == null) {
                return;
            }
            block.input.encodeAudio(block);
        }
    }

    /** Processes any ordered recorder commands after captured data. / 캡처 데이터를 처리한 뒤 순서대로 녹음 명령을 실행한다. */
    private void commands() throws IOException, MediaException {
        String command;
        while ((command = commands.poll()) != null) { // 문서에서 요청한 명령을 작업에 들어온 순서로 처리한다.
            if ("dataavailable".equals(command)) {
                outputPackets(false);
                emitData();
            } else {
                listener.stateEvent(command);
            }
        }
    }

    /** Publishes one recording slice without resetting container state. / 컨테이너 상태를 초기화하지 않고 녹음 조각 하나를 공개한다. */
    private void emitData() {
        listener.data(take(), timecode());
        lastSlice = time();
    }

    /** Transfers independent bytes of the next event. / 다음 이벤트의 독립 바이트를 넘긴다. */
    private byte[] take() {
        byte[] bytes = chunk.toByteArray();
        chunk.reset();
        return bytes;
    }

    /** Computes the first timestamp of this chunk relative to the start of recording. / 녹음 시작을 기준으로 조각 첫 타임스탬프를 계산한다. */
    private double timecode() {
        double result = emitted ? chunkStart < 0 ? time() : chunkStart : 0;
        chunkStart = -1;
        emitted = true;
        lastTimecode = Math.max(lastTimecode, result);
        return lastTimecode;
    }

    /** Reports the accepted recorded duration, omitting paused intervals. / 일시정지 구간을 뺀 수신 녹음 시간을 반환한다. */
    private synchronized long time() {
        if (started == 0) {
            return 0;
        }
        long now = stopped != 0 ? stopped : System.nanoTime();
        if (pauseStarted != 0) {
            now = Math.min(now, pauseStarted);
        }
        return Math.max(0, (now - started - pausedTime) / 1000000L);
    }

    /** Checks the pause state from the encoder worker. / 인코더 작업자에서 일시정지 상태를 확인한다. */
    private synchronized boolean isPaused() {
        return pauseStarted != 0;
    }

    /** Delivers a recoverable recording error and a final data event. / 복구 가능한 녹음 오류 및 마지막 데이터 이벤트를 전달한다. */
    private void fail(Exception failure) {
        if (!cancelled) {
            stop("UnknownError", failure.getMessage());
            listener.ended(this, take(), timecode(), "UnknownError", failure.getMessage());
        }
    }

    /** Decides when the descriptors can be written, including initially silent video. / 처음에 화면이 없는 영상도 고려해 트랙 설명을 쓸 때를 정한다. */
    private boolean openWriter(boolean finalizing) throws IOException, MediaException {
        if (webm != null || ogg != null) {
            return true;
        }
        if (format.ogg) {
            ogg = new OggRecordingWriter(chunk, UUID.randomUUID().hashCode(), inputs.get(0).headers());
            return true;
        }
        List<WebmRecordingWriter.Track> tracks = new ArrayList<WebmRecordingWriter.Track>();
        for (Input input : inputs) { // 첫 영상 크기와 오디오 헤더가 준비되면 트랙 순서대로 초기화를 쓴다.
            if (input.video && input.width == 0) {
                if (!finalizing && time() < VIDEO_START_WAIT_MS) {
                    return false;
                }
                input.width = 16;
                input.height = 16;
            }
            tracks.add(input.video ? WebmRecordingWriter.Track.vp8(input.width, input.height, VIDEO_INTERVAL_MILLIS * 1000000L)
                    : WebmRecordingWriter.Track.vorbis(input.rate, input.channels, input.headers()));
        }
        webm = new WebmRecordingWriter(chunk, tracks);
        return true;
    }

    /** Writes encoded packets in order, holding a short interleaving window for mixed media. / 혼합 미디어의 짧은 다중화 창을 보유하며 인코딩 패킷을 순서대로 쓴다. */
    private void outputPackets(boolean finalizing) throws IOException, MediaException {
        if (pending.isEmpty() || !openWriter(finalizing)) {
            return;
        }
        long cutoff = finalizing || inputs.size() == 1 ? Long.MAX_VALUE : time() - INTERLEAVE_MILLIS;
        while (!pending.isEmpty() && pending.peek().timestamp <= cutoff) { // 다중화 가능한 패킷만 시간과 입력 순서에 맞춰 꺼낸다.
            Packet packet = pending.remove();
            if (chunk.size() >= MAX_CHUNK_BYTES - packet.bytes.length) {
                throw new MediaException(MediaException.Kind.TOO_LARGE, "MediaRecorder slice exceeds the byte limit");
            }
            long timestamp = Math.max(lastTimestamp, packet.timestamp);
            if (webm != null) {
                webm.packet(packet.input.number, timestamp, packet.bytes, packet.padding);
            } else {
                ogg.packet(packet.bytes, packet.granule);
            }
            if (chunkStart < 0) {
                chunkStart = timestamp;
            }
            lastTimestamp = timestamp;
        }
    }

    /** Represents one encoded packet awaiting a writer. / 출력기를 기다리는 인코딩 패킷 하나. */
    private final class Packet implements Comparable<Packet> {
        /** Source track. / 출처 트랙. */
        final Input input;
        /** Relative presentation time in milliseconds. / 밀리초 단위 상대 표시 시각. */
        final long timestamp;
        /** Ogg audio ending granule. / Ogg 오디오 종료 그라뉼. */
        final long granule;
        /** WebM discard padding in nanoseconds. / 나노초 단위 WebM 제거 패딩. */
        final long padding;
        /** Encoded codec packet. / 인코딩 코덱 패킷. */
        final byte[] bytes;
        /** Tie-breaker for adjacent packets with equal times. / 시각이 같은 인접 패킷 순서의 결정값. */
        final long order = packetOrder++;

        /** Captures one owned encoded packet. / 소유 인코딩 패킷 하나를 보관한다. */
        Packet(Input input, long timestamp, long granule, long padding, byte[] bytes) {
            this.input = input;
            this.timestamp = timestamp;
            this.granule = granule;
            this.padding = padding;
            this.bytes = bytes;
        }

        /** Orders the packet by timestamp, then by input order. / 시각과 입력 순서로 패킷을 정렬한다. */
        public int compareTo(Packet other) {
            if (timestamp != other.timestamp) {
                return timestamp < other.timestamp ? -1 : 1;
            }
            return order < other.order ? -1 : order == other.order ? 0 : 1;
        }
    }

    /** Represents one copied input audio block. / 복사해 보관한 입력 오디오 블록 하나. */
    private static final class AudioBlock {
        /** Destination input state. / 목표 입력 상태. */
        final Input input;
        /** Owned interleaved PCM. / 소유 인터리브 PCM. */
        final short[] data;
        /** Approximate first sample recording timestamp. / 첫 표본의 근사 녹음 시각. */
        final long time;

        /** Creates a capture packet for the encoder worker. / 인코더 작업자용 캡처 패킷을 만든다. */
        AudioBlock(Input input, short[] data, long time) {
            this.input = input;
            this.data = data;
            this.time = time;
        }
    }

    /** Connects one captured or received track to its selected codec. / 캡처 또는 수신 트랙 하나를 선택 코덱과 연결한다. */
    private final class Input implements RtcAudioPacketizer.Consumer, CaptureFeed.PcmConsumer {
        /** Active track or ended recording input. / 활성 또는 끝난 녹음 트랙. */
        final Track track;
        /** One-based container number. / 1부터 세는 컨테이너 번호. */
        final int number;
        /** Whether this is a video track. / 영상 트랙인지 여부. */
        final boolean video;
        /** Borrowed local capture, when available. / 있을 경우 대여한 로컬 캡처. */
        final CaptureFeed local;
        /** Whether to preserve native device rate and channel order. / 장치 표본화율과 채널 순서를 보존할지 여부. */
        final boolean raw;
        /** Encoded audio sample rate. / 인코딩할 오디오 표본화율. */
        final int rate;
        /** Number of encoded audio channels. / 인코딩할 오디오 채널 수. */
        final int channels;
        /** Vorbis encoder when this audio format is selected. / Vorbis 음성 형식 선택 시 사용하는 인코더. */
        final VorbisPcmEncoder vorbis;
        /** FLAC encoder when this audio format is selected. / FLAC 음성 형식 선택 시 사용하는 인코더. */
        final FlacPcmEncoder flac;
        /** Held PCM block for the codec. / 코덱을 위해 보관한 PCM 블록. */
        final short[] accumulated;
        /** Number of samples already stored in the input block. / 입력 블록에 이미 저장한 표본 수. */
        int count;
        /** Number of valid audio frames already encoded. / 이미 인코딩한 유효 오디오 프레임 수. */
        long encoded;
        /** Time of the first accepted PCM frame. / 첫 수신 PCM 프레임 시각. */
        long audioStart = -1;
        /** Currently observed remote audio route. / 현재 관찰하는 원격 오디오 경로. */
        RtcLiveAudio remote;
        /** Most recent encoded picture identity. / 가장 최근 인코딩 화면 식별 정보. */
        RtcLiveVideo.Picture previousPicture;
        /** Current stored video geometry. / 현재 저장한 영상 크기. */
        int width;
        /** Current stored video geometry. / 현재 저장한 영상 높이. */
        int height;
        /** Video track's enabled flag on its last encoded picture. / 마지막 인코딩 화면의 영상 활성 플래그. */
        boolean lastEnabled;

        /** Chooses native PCM when possible, falling back to the existing packetizer for wider inputs. / 가능하면 장치 PCM을 사용하고 더 넓은 입력에는 기존 패킷화 경로를 사용한다. */
        Input(Track track, int number) {
            this.track = track;
            this.number = number;
            video = "video".equals(track.getKind());
            local = track.localCapture();
            AudioFormat device = local == null ? null : local.audioFormat;
            raw = !video && RtcAudioPacketizer.supports(device) && device.getChannels() <= 2 && device.getSampleRate() <= 48000
                    && device.getSampleRate() == (int) device.getSampleRate();
            rate = raw ? (int) device.getSampleRate() : 8000;
            channels = raw ? device.getChannels() : 1;
            vorbis = !video && !format.flac ? new VorbisPcmEncoder(rate, channels) : null;
            flac = !video && format.flac ? new FlacPcmEncoder(rate, channels) : null;
            accumulated = video ? null : new short[VorbisPcmEncoder.HOP * channels];
        }

        /** Gets the headers of the selected audio codec. / 선택한 오디오 코덱의 헤더를 반환한다. */
        byte[][] headers() {
            return flac == null ? vorbis.headers() : flac.oggHeaders();
        }

        /** Subscribes a raw, converted or received audio input. / 원본, 변환 또는 원격 오디오 입력을 구독한다. */
        void attach() {
            if (!video && local != null && !local.isClosed()) {
                if (raw) {
                    local.subscribePcm(this);
                } else {
                    local.subscribeAudio(this);
                }
            }
            refreshRemote();
        }

        /** Updates the remote audio subscription after negotiated input changes. / 협상 입력 변경 뒤 원격 오디오 구독을 갱신한다. */
        void refreshRemote() {
            if (local == null && !video) {
                RtcLiveAudio current = track.recordingAudio();
                if (remote != current) {
                    if (remote != null) {
                        remote.unsubscribeRecording(this);
                    }
                    remote = current;
                    if (current != null) {
                        current.subscribeRecording(this);
                    }
                }
            }
        }

        /** Removes only this recorder's subscriptions. / 이 녹음기의 구독만 제거한다. */
        void detach() {
            if (local != null && !video) {
                if (raw) {
                    local.unsubscribePcm(this);
                } else {
                    local.unsubscribeAudio(this);
                }
            }
            if (remote != null) {
                remote.unsubscribeRecording(this);
            }
        }

        /** Copies native signed PCM before the capture worker reuses its input. / 캡처 작업자가 입력을 재사용하기 전에 원본 signed PCM을 복사한다. */
        public void pcm(byte[] data, int length) {
            if (stopping || isPaused() || "ended".equals(track.getReadyState())) {
                return;
            }
            short[] block = new short[length / 2];
            if (track.isEnabled()) {
                int high = local.audioFormat.isBigEndian() ? 0 : 1;
                for (int i = 0; i < block.length; i++) { // 장치 엔디언으로부터 입력 표본을 부호 있는 배열에 복사한다.
                    block[i] = (short) ((data[2 * i + high] << 8) | (data[2 * i + 1 - high] & 255));
                }
            }
            accept(block);
        }

        /** Copies received or resampled PCM and suppresses disabled track content. / 수신하거나 재표본화한 PCM을 복사하고 비활성 트랙을 무음으로 한다. */
        public void audioPacket(short[] samples) {
            if (!stopping && !isPaused() && !"ended".equals(track.getReadyState())) {
                accept(track.isEnabled() ? samples.clone() : new short[samples.length]);
            }
        }

        /** Places a bounded capture batch onto the encoding queue. / 제한된 캡처 묶음을 인코딩 큐에 넣는다. */
        private void accept(short[] block) {
            synchronized (RecordingSession.this) {
                // 복사 중 일시정지·종료가 요청되었을 수 있어 큐에 넣기 직전에 다시 확인한다.
                if (!stopping && !cancelled && pauseStarted == 0) {
                    long start = Math.max(0, time() - block.length * 1000L / (rate * channels));
                    if (!audio.offer(new AudioBlock(this, block, start))) {
                        stop("UnknownError", "MediaRecorder could not keep up with the audio input");
                    }
                }
            }
        }

        /** Writes complete audio codec blocks with their source timeline. / 완전한 오디오 코덱 블록과 출처 시간축을 기록한다. */
        void encodeAudio(AudioBlock block) {
            if (audioStart < 0) {
                audioStart = block.time;
            }
            int start = 0;
            while (start < block.data.length) { // 음성 캡처 블록을 코덱의 고정 홉 길이로 모은다.
                int copy = Math.min(accumulated.length - count, block.data.length - start);
                System.arraycopy(block.data, start, accumulated, count, copy);
                start += copy;
                count += copy;
                if (count == accumulated.length) {
                    encodeBlock(count / channels);
                    count = 0;
                }
            }
        }

        /** Advances the exact audio sample clock by one complete or final partial block. / 일반 또는 마지막 부분 블록으로 정확한 오디오 표본 시계를 진행한다. */
        private void encodeBlock(int frames) {
            byte[] result;
            long firstSamples;
            long granule;
            if (flac != null) {
                result = flac.encode(accumulated, frames);
                firstSamples = encoded;
                granule = encoded + frames;
            } else {
                result = vorbis.encode(accumulated, frames);
                firstSamples = Math.max(0, encoded - VorbisPcmEncoder.HOP);
                granule = encoded;
            }
            pending.add(new Packet(this, audioStart + firstSamples * 1000L / rate, granule, 0, result));
            encoded += frames;
        }

        /** Finishes a partial audio block and drains any Vorbis overlap. / 부분 오디오 블록을 끝내고 Vorbis 겹침을 남김없이 출력한다. */
        void finishAudio() {
            if (video || audioStart < 0) {
                return;
            }
            int remainder = count / channels;
            if (remainder > 0) {
                encodeBlock(remainder);
            }
            if (vorbis != null) {
                int padding = remainder == 0 ? 0 : VorbisPcmEncoder.HOP - remainder;
                long start = Math.max(0, encoded + padding - VorbisPcmEncoder.HOP) * 1000L / rate;
                pending.add(new Packet(this, audioStart + start, encoded, padding * 1000000000L / rate,
                        vorbis.encode(new short[0], 0)));
            }
        }

        /** Samples the newest picture, substituting black for a disabled live track. / 최신 화면을 샘플링하며 비활성 실시간 트랙에는 검정 화면을 넣는다. */
        void captureVideo(long now) throws MediaException {
            if (!video) {
                return;
            }
            RtcLiveVideo.Picture picture = track.recordingPicture();
            if (picture == null && width == 0 || picture == previousPicture && lastEnabled == track.isEnabled()) {
                return;
            }
            previousPicture = picture;
            lastEnabled = track.isEnabled();
            BufferedImage image = picture == null || !lastEnabled ? null : picture.getImage();
            if (width == 0 && picture != null) {
                width = picture.getImage().getWidth();
                height = picture.getImage().getHeight();
            }
            if (image == null || image.getWidth() != width || image.getHeight() != height) {
                BufferedImage fixed = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                if (image != null) {
                    Graphics2D graphics = fixed.createGraphics();
                    try {
                        graphics.drawImage(image, 0, 0, width, height, null);
                    } finally {
                        graphics.dispose();
                    }
                }
                image = fixed;
            }
            pending.add(new Packet(this, now, 0, 0, videoEncoder.encodeVp8(image)));
        }
    }
}
