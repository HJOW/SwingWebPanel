package org.duckdns.hjow.swingwebpanel.media.audio.reference;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.audio.aac.AacDecoder;
import org.duckdns.hjow.swingwebpanel.media.audio.testkit.AudioKit;
import org.duckdns.hjow.swingwebpanel.media.audio.wide.WideAccuracyTest;
import org.duckdns.hjow.swingwebpanel.media.audio.wide.WideEqualsNarrowTest;
import org.duckdns.hjow.swingwebpanel.media.audio.wide.WideReferenceTest;
import org.duckdns.hjow.swingwebpanel.media.webaudio.decode.AudioBufferDecoderTest;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** AAC reference comparisons for an explicit test run of the isolated codec. / 분리 코덱을 명시적으로 시험할 때 수행하는 AAC 참조 비교. */
public final class AacReferenceDecodeTest {
    /** Shared reference test operations. / 공통 참조 시험 연산. */
    private final ReferenceDecodeTest checks = new ReferenceDecodeTest();

    /** Creates an AAC comparison suite. / AAC 비교 시험 모음을 만든다. */
    public AacReferenceDecodeTest() {
    }

    /** Enables the decoder in this test process only. / 이 시험 프로세스에서만 디코더를 활성화한다. */
    public void setUp() {
        if (!AudioDecoders.isSupportedMime("audio/aac")) {
            AudioDecoders.register(new AacDecoder());
        }
    }

    /**
     * Checks file-backed AAC for ADTS, edited MP4, multichannel audio and an ADTS header with CRC bytes.
     * <p>
     * ADTS, 편집한 MP4, 다채널 오디오와 CRC 바이트를 가진 ADTS 헤더의 파일 디코딩을 확인한다.
     * @throws Exception on I/O or decode failure / 입출력 또는 해독에 실패하면
     */
    public void testAacFilePcmMatchesArrayPcm() throws Exception {
        int count = 0;
        AacDecoder decoder = new AacDecoder();
        // 거부 대상으로 기록된 ALAC를 제외한 모든 ADTS·MP4 음원을 비교한다.
        for (ReferenceFixture fixture : ReferenceFixture.ofGroup("aac")) {
            if (fixture.isRefused()) {
                continue;
            }
            byte[] data = fixture.readFile();
            checks.compareFileSources(decoder, fixture.name, data, true);
            if (fixture.name.equals("aac_adts_44100_mono_24k")) {
                int size = ((data[3] & 3) << 11) | ((data[4] & 255) << 3) | ((data[5] & 255) >> 5);
                byte[] protectedFrame = new byte[data.length + 2];
                System.arraycopy(data, 0, protectedFrame, 0, 7);
                System.arraycopy(data, 7, protectedFrame, 9, data.length - 7);
                protectedFrame[1] &= 0xFE;
                protectedFrame[3] = (byte) ((protectedFrame[3] & 0xFC) | ((size + 2) >> 11));
                protectedFrame[4] = (byte) ((size + 2) >> 3);
                protectedFrame[5] = (byte) ((protectedFrame[5] & 0x1F) | (((size + 2) & 7) << 5));
                checks.compareFileSources(decoder, fixture.name + " with CRC field", protectedFrame, true);
                PcmSource ordinary = decoder.open(data, DecodeLimits.DEFAULT);
                PcmSource withCrc = decoder.open(protectedFrame, DecodeLimits.DEFAULT);
                try {
                    Check.isTrue(Arrays.equals(AudioKit.readAll(ordinary), AudioKit.readAll(withCrc)), "ADTS skips the CRC field before decoding");
                } finally {
                    ordinary.close();
                    withCrc.close();
                }
            }
            count++;
        }
        Check.equal(25, count, "all reference AAC files were checked");
    }

    /**
     * AAC files of ffmpeg's native encoder: ADTS and MP4, sampling frequency indexes, channel configurations.
     * <p>
     * ffmpeg 기본 인코더가 만든 AAC 파일: ADTS 와 MP4, 샘플링 주파수 인덱스, 채널 구성.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testAacMatchesFfmpeg() throws Exception {
        checks.checkGroup("aac");
    }

    /** Checks the completed-response path for AAC transports. / AAC 전송 형식의 완성 응답 경로를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testAacUsesTheCompletedResponse() throws Exception {
        ReferenceDecodeTest.checkCompletedResponses(new String[] {"aac/aac_adts_44100_mono_24k.aac", "aac/aac_m4a_44100_st_96k.m4a",
                "aac/aac_m4a_44100_mono_faststart.m4a", "aac/aac_m4a_44100_mono_frag.m4a"});
    }

    /** Includes AAC in the wide PCM fixture comparisons. / 넓은 PCM 시험 자료 대조에 AAC를 포함한다.
     * @throws Exception on failure / 실패 시 */
    public void testWideAacMatchesThePcmReferences() throws Exception {
        WideEqualsNarrowTest wide = new WideEqualsNarrowTest();
        wide.testWideReducedTo16BitIsTheNarrowPath();
        wide.testWideGivesTheChannelsOfTheFile();
        new WideAccuracyTest().testWideIsAtLeastAsCloseToTheFloatReferenceAsThe16BitPath();
        new WideReferenceTest().testMultichannelFilesMatchTheReferenceChannelByChannel();
    }

    /** Includes AAC in the Web Audio sample and channel comparisons. / Web Audio 표본 및 채널 대조에 AAC를 포함한다.
     * @throws Exception on failure / 실패 시 */
    public void testAacInWebAudioBuffers() throws Exception {
        AudioBufferDecoderTest buffers = new AudioBufferDecoderTest();
        buffers.testEveryFixtureDecodesToTheSamplesOfTheMediaDecoder();
        buffers.testMultichannelFilesKeepEveryChannel();
        buffers.testUnsupportedAndNonAudioDataGiveEncodingErrors();
    }
}
