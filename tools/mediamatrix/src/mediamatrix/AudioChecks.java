package mediamatrix;

import java.io.File;
import org.duckdns.hjow.swingwebpanel.MediaPlayerPanel.State;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.player.AudioPlayer;

/** Exercises basic and optional sound without using a physical audio device. / 실제 출력 장치 없이 기본·선택 오디오를 검사한다. */
final class AudioChecks {
    /** Repository sound fixture directory. / 저장소 오디오 시험 자료 디렉토리. */
    private static final String FIXTURES = "browser/src/test/resources/media/audio/";
    /** Small base WAV sample. / 작은 기본 WAV 예제. */
    private static final String WAV = "wav/wav_u8_8000_mono.wav";
    /** Small optional MP3 sample. / 작은 선택 MP3 예제. */
    private static final String MP3 = "mp3/mp3_cbr16_8000_mono.mp3";

    /** Utility class. / 유틸리티 클래스다. */
    private AudioChecks() {
    }

    /** Checks registry, PCM, seek, progressive input, and Swing and web API integration.
     * 등록, PCM, 탐색, 점진 입력 및 Swing과 웹 API 연결을 확인한다.
     * @param installed audio JAR is present / 오디오 JAR가 있으면 true
     * @throws Exception if a check fails / 검사 실패 시 */
    static void run(boolean installed) throws Exception {
        String[][] optional = { { MP3, "audio/mpeg" }, { "flac/flac_c0_44100_st16.flac", "audio/flac" },
                { "vorbis/vorbis_qm1_8000_mono.ogg", "audio/ogg" }, { "opus/opus_voip_12k_8000_mono.opus", "audio/opus" } };
        for (String[] input : optional) { // 네 가지 선택 코덱 모두 등록과 실제 PCM 복호 결과를 확인한다.
            MediaMatrix.check((AudioDecoders.canPlayType(input[1]).length() != 0) == installed, input[1] + " canPlayType");
            open(input[0], input[1], installed);
        }
        open("wav/wav_f32_44100_st.wav", "audio/wav", true);
        open("wav/wav_mulaw_8000_mono.wav", "audio/wav", true);
        open("aiff/aiff_s32_44100_st.aiff", "audio/aiff", true);
        open("aiff/aifc_ulaw_8000_mono.aifc", "audio/aiff", true);
        open("au/au_mulaw_8000_mono.au", "audio/basic", true);
        open("wav/wav_s24_48000_st.wav", "audio/wav", installed);
        open("wav/wav_s16_44100_rf64.wav", "audio/wav", installed);
        open("aiff/aifc_fl32_44100_st.aifc", "audio/aiff", installed);
        open("au/au_f32_44100_st.au", "audio/basic", installed);
        MediaMatrix.check("probably".equals(AudioDecoders.canPlayType("audio/wav;codecs=1,3,6,7")), "base WAV codecs");
        MediaMatrix.check((AudioDecoders.canPlayType("audio/wav;codecs=2,17").length() != 0) == installed, "ADPCM canPlayType");
        MediaMatrix.check(AudioDecoders.canPlayType("audio/aac").length() == 0
                && AudioDecoders.canPlayType("audio/mp4;codecs=mp4a.40.2").length() == 0, "AAC stays unsupported");
        byte[] wav = MediaMatrix.fixture(FIXTURES + WAV);
        byte[] ima = MediaMatrix.fixture(FIXTURES + "wav/wav_ima_8000_mono.wav");
        progressive(wav, true);
        progressive(ima, installed);
        player(WAV, true);
        player(MP3, installed);
        browser(wav, MediaMatrix.fixture(FIXTURES + MP3), installed);
    }

    /** Reads and seeks a complete fixture. / 완전한 시험 자료를 읽고 탐색한다.
     * @param fixture path relative to the sound directory / 오디오 디렉토리 기준 경로
     * @param mime MIME hint / MIME 힌트
     * @param supported expected support / 예상 지원 여부
     * @throws Exception if the result differs / 결과가 다르면 */
    private static void open(String fixture, String mime, boolean supported) throws Exception {
        try {
            PcmSource source = AudioDecoders.open(MediaMatrix.fixture(FIXTURES + fixture), mime, DecodeLimits.DEFAULT);
            try {
                byte[] samples = new byte[32];
                MediaMatrix.check(supported && source.isSeekable() && source.getFrameCount() > 32
                        && source.read(samples, 0, samples.length) > 0, "decoded PCM: " + fixture);
                source.seekToFrame(10);
                MediaMatrix.check(source.read(samples, 0, samples.length) > 0, "PCM seek: " + fixture);
            } finally {
                source.close();
            }
        } catch (MediaException e) {
            if (supported || e.getKind() != MediaException.Kind.UNSUPPORTED_FORMAT) {
                throw e;
            }
        }
    }

    /** Opens a growing file and releases its spool on both outcomes. / 수신 중 파일을 열고 양쪽 결과에서 스풀을 해제한다.
     * @param data encoded WAV fixture / 인코딩한 WAV 시험 자료
     * @param supported expected support / 예상 지원 여부
     * @throws Exception if the result differs / 결과가 다르면 */
    private static void progressive(byte[] data, boolean supported) throws Exception {
        MediaSpool spool = new MediaSpool(16, 16384);
        MediaSpool.Reader reader = spool.openStream();
        File backing = null;
        try {
            spool.write(data, 0, 128);
            backing = spool.getFile();
            try {
                PcmSource source = AudioDecoders.openProgressive(reader, data.length, "audio/wav", DecodeLimits.DEFAULT);
                try {
                    MediaMatrix.check(supported && source != null && source.getFrameCount() > 0, "progressive WAV metadata");
                    spool.write(data, 128, data.length - 128);
                    spool.close();
                    source.seekToFrame(10);
                    MediaMatrix.check(source.read(new byte[16], 0, 16) > 0, "progressive WAV PCM and seek");
                } finally {
                    if (source != null) {
                        source.close();
                    }
                }
            } catch (MediaException e) {
                if (supported || e.getKind() != MediaException.Kind.UNSUPPORTED_FORMAT) {
                    throw e;
                }
            }
        } finally {
            reader.close();
            spool.discard();
        }
        MediaMatrix.check(backing != null && !backing.exists(), "progressive spool deletion");
    }

    /** Uses the independent Swing audio player on the same runtime class path. / 같은 실행 클래스 경로에서 독립 Swing 오디오 플레이어를 사용한다.
     * @param fixture relative audio fixture path / 상대 오디오 자료 경로
     * @param supported expected support / 예상 지원 여부
     * @throws Exception if the result differs / 결과가 다르면 */
    private static void player(String fixture, boolean supported) throws Exception {
        AudioPlayer player = new AudioPlayer();
        try {
            player.setSource(new File(FIXTURES + fixture));
            long end = System.currentTimeMillis() + 15000;
            while (player.getState() != State.READY && player.getState() != State.ERROR && System.currentTimeMillis() < end) {
                // 스윙 EDT의 플레이어 상태 통지를 기다린다.
                Thread.sleep(20);
            }
            MediaMatrix.check(player.getState() == (supported ? State.READY : State.ERROR), "AudioPlayer " + fixture + " " + player.getState());
        } finally {
            player.dispose();
        }
    }

    /** Tests HTML source selection, Web Audio decoding, error handling and direct audio navigation.
     * HTML 소스 선택, Web Audio 복호, 오류와 직접 오디오 탐색을 검사한다.
     * @param wav basic WAV data / 기본 WAV 자료
     * @param mp3 optional MP3 data / 선택 MP3 자료
     * @param installed audio JAR presence / 오디오 JAR 유무
     * @throws Exception if a check fails / 검사 실패 시 */
    private static void browser(byte[] wav, byte[] mp3, boolean installed) throws Exception {
        String wavUrl = MediaMatrix.dataUrl("audio/wav", wav);
        String mp3Url = MediaMatrix.dataUrl("audio/mpeg", mp3);
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent("<!doctype html><audio id=a preload=metadata><source type='audio/mpeg' src='" + mp3Url
                    + "'><source type='audio/wav' src='" + wavUrl + "'></audio>"
                    + "<audio id=missing alt='missing sound'></audio><script>"
                    + "var a=document.getElementById('a'),m=document.getElementById('missing');"
                    + "function decode(url){return fetch(url).then(r=>r.arrayBuffer()).then(b=>ctx.decodeAudioData(b))"
                    + ".then(b=>b.length>0?'PCM':'empty',e=>e.name);}"
                    + "var ctx=new OfflineAudioContext(1,128,8000);"
                    + "var meta=new Promise(function(done){if(a.readyState){done();return;}a.onloadedmetadata=done;});"
                    + "var error=new Promise(function(done){m.onerror=function(){done(m.error.code);};m.src='data:audio/wav;base64,AAAA';});"
                    + "Promise.all([meta,decode('" + wavUrl + "'),decode('" + mp3Url + "'),error]).then(function(values){"
                    + "document.title=[a.currentSrc.indexOf('audio/mpeg')>=0,!!a.canPlayType('audio/mpeg'),values[1],values[2],"
                    + "ctx.createGain().gain.value,values[3],MediaRecorder.isTypeSupported('audio/ogg;codecs=vorbis')].join(':');});</script>",
                    "text/html");
            MediaMatrix.title(panel, installed ? "true:true:PCM:PCM:1:4:true" : "false:false:PCM:EncodingError:1:4:false");
            panel.setPage(mp3Url);
            MediaMatrix.page(panel, mp3Url);
            MediaMatrix.check(panel.getContent().contains("<audio"), "standalone audio or unavailable document");
        } finally {
            panel.dispose();
        }
    }
}
