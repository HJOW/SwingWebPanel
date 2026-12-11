package org.duckdns.hjow.swingwebpanel.media.audio.pcm;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteAudioDecoder;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSourceException;
import org.duckdns.hjow.swingwebpanel.media.audio.FileByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.FloatPcmSource;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.audio.testkit.AudioKit;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Compares PCM decoding from arrays and file windows across block boundaries.
 * <p>
 * 블록 경계에 걸친 배열 입력과 파일 창 입력의 PCM 디코딩을 비교한다.
 */
public final class PcmByteSourceTest {

    /** Creates the suite. / 시험 스위트를 만든다. */
    public PcmByteSourceTest() {
    }

    /**
     * Compares PCM from a growing WAV, AIFF and AU body before and after completing it.
     * <p>수신 중인 WAV·AIFF·AU 본문에서 완료 전후 PCM을 비교한다.
     * @throws Exception on failure / 실패 시
     */
    public void testProgressivePcmMatchesCompletedInput() throws Exception {
        byte[] samples = new byte[8192];
        // 첫 블록과 다음 블록이 구별되도록 표본을 채운다.
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (byte) (i * 7 + (i / 4096));
        }
        byte[][] encoded = {AudioKit.wav(1, 1, 8000, 16, samples, -1), AudioKit.aiff(null, 1, 16, 8000, 4096, samples),
                AudioKit.au(3, 1, 8000, samples, samples.length)};
        // 형식마다 헤더와 첫 PCM 블록만 수신한 상태에서 디코딩을 시작한다.
        for (byte[] body : encoded) {
            MediaSpool spool = new MediaSpool(256, body.length);
            MediaSpool.Reader reader = spool.openStream();
            PcmSource complete = AudioDecoders.open(body, null, null);
            MediaData result = null;
            try {
                int prefix = body.length - 4096;
                spool.write(body, 0, prefix);
                Check.equal(null, AudioDecoders.openProgressive(reader, -1, null, null), "unknown size selects the completed-body path");
                PcmSource live = AudioDecoders.openProgressive(reader, body.length, "audio/mpeg", null);
                try {
                    Check.equal(4096L, live.getFrameCount(), "length is based on the declared body, not the received fragment");
                    comparePcm(complete, live, 4096);
                    spool.write(body, prefix, body.length - prefix);
                    result = spool.finish();
                    comparePcm(complete, live, 4096);
                    Check.equal(-1, live.read(new byte[2], 0, 2), "end of the declared audio range");
                } finally {
                    live.close();
                }
            } finally {
                reader.close();
                complete.close();
                spool.discard();
                if (result != null) {
                    result.release();
                }
            }
        }
    }

    /**
     * Opens WAV and AIFF with a known total size but no trailing chunks available yet.
     * <p>전체 길이를 알지만 뒤쪽 청크는 아직 읽을 수 없는 WAV와 AIFF를 연다.
     * @throws Exception if reading beyond the available bytes or decoding fails / 가용 범위 밖을 읽거나 디코딩에 실패하면
     */
    public void testContainersDoNotReadPastFirstAudioChunk() throws Exception {
        byte[] pcm = {0x12, 0x34, 0x56, 0x78};
        ByteAudioDecoder[] decoders = {new WavDecoder(), new AiffDecoder()};
        byte[][] prefixes = {AudioKit.wav(1, 1, 8000, 16, pcm, -1), AudioKit.aiff(null, 1, 16, 8000, 2, pcm)};
        // WAV와 AIFF는 첫 데이터 청크까지만 받아도 형식을 열고 그 안의 PCM을 읽을 수 있다.
        for (int i = 0; i < decoders.length; i++) {
            final ArrayByteSource prefix = new ArrayByteSource(prefixes[i]);
            ByteSource pendingTail = new ByteSource() {
                /** Includes a trailing chunk whose bytes are unavailable. / 아직 받지 않은 뒤쪽 청크까지 포함한 길이. */
                public long length() {
                    return prefix.length() + 16;
                }

                /** Reads only from the prefix. / 이미 받은 앞부분에서만 읽는다. */
                public int get(long position) {
                    return prefix.get(position);
                }

                /** Reads only a range inside the received bytes. / 받은 바이트 안의 범위만 읽는다. */
                public int read(long position, byte[] target, int offset, int length) {
                    Check.isTrue(position + length <= prefix.length(), "the decoder did not access the pending tail");
                    return prefix.read(position, target, offset, length);
                }

                /** Closes the underlying reader. / 바탕 판독기를 닫는다. */
                public void close() {
                    prefix.close();
                }
            };
            PcmSource expected = decoders[i].open(prefixes[i], DecodeLimits.DEFAULT);
            PcmSource early = decoders[i].openSource(pendingTail, DecodeLimits.DEFAULT);
            try {
                Check.equal(2L, early.getFrameCount(), "frame count requires the headers through the first sound chunk");
                comparePcm(expected, early, pcm.length);
            } finally {
                early.close();
                expected.close();
            }
        }
    }

    /**
     * Writes a temporary encoded fixture. / 임시 인코딩 시험 파일을 쓴다.
     * @param data encoded data / 인코딩 데이터
     * @return the temporary file / 임시 파일
     * @throws IOException if writing failed / 쓰기에 실패하면
     */
    private static File fixture(byte[] data) throws IOException {
        File file = File.createTempFile("swp-pcm-source-", ".data");
        boolean written = false;
        try {
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(data);
            } finally {
                out.close();
            }
            written = true;
            return file;
        } finally {
            if (!written) {
                file.delete();
            }
        }
    }

    /**
     * Compares interleaved PCM, seeking and float channels using uneven file windows and a short last frame.
     * <p>
     * 고르지 않은 파일 창과 마지막 짧은 프레임을 사용해 교차 PCM, 탐색 및 float 채널을 비교한다.
     * @throws Exception if I/O or decoding fails / 입출력 또는 디코딩에 실패하면
     */
    public void testRawBlocksAndWideChannelsMatchTheArray() throws Exception {
        int frames = 4100;
        int start = 7;
        byte[] encoded = new byte[start + frames * 4 + 1];
        // 원문의 프레임마다 내용이 달라야 블록 시작과 탐색의 오프셋 오류가 드러난다.
        for (int i = start; i < encoded.length; i++) {
            encoded[i] = (byte) (i * 79 + 17);
        }
        File file = fixture(encoded);
        try {
            FileByteSource input = new FileByteSource(file, 31);
            PcmSource disk = (PcmSource) PcmSources.raw(false, input, start, encoded.length, SampleFormat.S16LE, 2, 8000, null);
            PcmSource mem = (PcmSource) PcmSources.raw(false, new ArrayByteSource(encoded), start, encoded.length, SampleFormat.S16LE, 2, 8000, null);
            try {
                Check.equal(frames, disk.getFrameCount(), "incomplete final frame is ignored");
                comparePcm(mem, disk, frames * 4);
                mem.seekToFrame(2047);
                disk.seekToFrame(2047);
                comparePcm(mem, disk, 68);
            } finally {
                disk.close();
                mem.close();
            }
            try {
                input.get(0);
                Check.fail("closing the decoder must close the owned file source");
            } catch (ByteSourceException expected) {
                Check.isTrue(expected.getMessage().indexOf("closed") >= 0, "the decoder closed its input");
            }

            FloatPcmSource diskWide = (FloatPcmSource) PcmSources.raw(true, new FileByteSource(file, 37), start, encoded.length,
                    SampleFormat.S16LE, 2, 8000, null);
            FloatPcmSource memWide = (FloatPcmSource) PcmSources.raw(true, new ArrayByteSource(encoded), start, encoded.length,
                    SampleFormat.S16LE, 2, 8000, null);
            try {
                float[][] actual = new float[2][frames];
                float[][] expected = new float[2][frames];
                Check.equal(frames, memWide.read(expected, 0, frames), "wide array frames");
                Check.equal(frames, diskWide.read(actual, 0, frames), "wide file frames");
                Check.isTrue(Arrays.equals(expected[0], actual[0]) && Arrays.equals(expected[1], actual[1]), "wide channels match");
            } finally {
                diskWide.close();
                memWide.close();
            }
        } finally {
            Check.isTrue(file.delete(), "the fixture can be deleted after all readers close");
        }
    }

    /**
     * Compares a block decoder with a short final IMA block and reports a closed input as an access failure.
     * <p>
     * 마지막 IMA 블록이 짧은 디코더를 비교하고 닫힌 입력을 접근 실패로 보고하는지 확인한다.
     * @throws Exception if I/O or decoding fails / 입출력 또는 디코딩에 실패하면
     */
    public void testShortAdpcmBlockAndInputFailure() throws Exception {
        byte[] encoded = {9, 8, 7, 1, 0, 0, 0, 0x23, 0x45, 0x67, 0x12, 7, 0, 0, 0};
        File file = fixture(encoded);
        FileByteSource input = new FileByteSource(file, 5);
        PcmSource mem = (PcmSource) PcmSources.adpcm(false, new ArrayByteSource(encoded), 3, encoded.length, AdpcmSource.IMA, 1, 8000, 8, 9, null, null);
        PcmSource disk = (PcmSource) PcmSources.adpcm(false, input, 3, encoded.length, AdpcmSource.IMA, 1, 8000, 8, 9, null, null);
        try {
            Check.equal(10, disk.getFrameCount(), "one complete block and one predictor sample");
            comparePcm(mem, disk, 20);
            mem.seekToFrame(8);
            disk.seekToFrame(8);
            comparePcm(mem, disk, 4);
            disk.seekToFrame(0);
            input.close();
            try {
                disk.read(new byte[2], 0, 2);
                Check.fail("a closed byte source cannot provide a new block");
            } catch (MediaException expected) {
                Check.equal(MediaException.Kind.ACCESS_FAILED, expected.getKind(), "closed input is an access failure");
            }
        } finally {
            disk.close();
            mem.close();
            Check.isTrue(file.delete(), "the ADPCM fixture can be deleted");
        }
    }

    /**
     * Decodes complete WAV, AIFF and AU headers from file windows and rejects their truncated headers consistently.
     * <p>
     * 파일 창에서 WAV·AIFF·AU 헤더를 읽어 디코딩하고 잘린 헤더를 같은 오류로 거부한다.
     * @throws Exception if I/O or decoding fails / 입출력 또는 디코딩에 실패하면
     */
    public void testContainerHeadersFromFile() throws Exception {
        byte[] bytes = {0x34, 0x12, 0x40, 0, 0x10, 0x70, 0x19, 0x54};
        ByteAudioDecoder[] decoders = {new WavDecoder(), new AiffDecoder(), new AuDecoder()};
        byte[][] container = {AudioKit.wav(1, 1, 8000, 16, bytes, -1), AudioKit.aiff(null, 1, 16, 8000, 4, bytes),
                AudioKit.au(3, 1, 8000, bytes, bytes.length)};
        // 형식별 배열과 파일의 표본 및 잘린 헤더를 확인한다.
        for (int i = 0; i < decoders.length; i++) {
            ByteAudioDecoder decoder = decoders[i];
            File file = fixture(container[i]);
            try {
                FileByteSource input = new FileByteSource(file, 7);
                Check.isTrue(decoder.acceptsSource(input), "the container signature is recognized on disk");
                PcmSource mem = decoder.open(container[i], DecodeLimits.DEFAULT);
                PcmSource disk = decoder.openSource(input, DecodeLimits.DEFAULT);
                try {
                    comparePcm(mem, disk, bytes.length);
                } finally {
                    mem.close();
                    disk.close();
                }

                FloatPcmSource diskWide = decoder.openWideSource(new FileByteSource(file, 5), DecodeLimits.DEFAULT);
                try {
                    Check.equal(4, diskWide.read(new float[1][4], 0, 4), "float PCM reads the complete file data");
                } finally {
                    diskWide.close();
                }
            } finally {
                Check.isTrue(file.delete(), "the container file was released");
            }

            File truncated = fixture(Arrays.copyOf(container[i], 12));
            FileByteSource input = new FileByteSource(truncated, 7);
            try {
                PcmSource opened = decoder.openSource(input, DecodeLimits.DEFAULT);
                opened.close();
                Check.fail("the truncated header should be rejected");
            } catch (MediaException expected) {
                Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "the incomplete header is corrupt");
            } finally {
                input.close();
                Check.isTrue(truncated.delete(), "the caller can release a failed input");
            }
        }
    }

    /**
     * Opens and seeks a WAV file bigger than the small-heap test JVM with bounded reads.
     * <p>
     * 작은 힙 시험 JVM보다 큰 WAV를 한정된 읽기로 열고 탐색한다.
     * @throws Exception if I/O or decoding fails / 입출력 또는 디코딩에 실패하면
     */
    public void testLargeFileWavCanSeekInBothDirections() throws Exception {
        int payload = 72 * 1024 * 1024;
        byte[] header = AudioKit.wav(1, 1, 8000, 16, new byte[0], payload);
        File file = fixture(header);
        try {
            RandomAccessFile writable = new RandomAccessFile(file, "rw");
            try {
                writable.setLength(header.length + payload);
                writable.seek(4);
                writable.writeInt(Integer.reverseBytes(header.length + payload - 8));
                writable.seek(header.length);
                writable.writeShort(0x3412);
                writable.seek(header.length + payload - 2);
                writable.writeShort(0x7856);
            } finally {
                writable.close();
            }
            PcmSource source = new WavDecoder().openSource(new FileByteSource(file), DecodeLimits.DEFAULT);
            try {
                Check.equal(payload / 2, source.getFrameCount(), "the complete file is represented in the frame count");
                byte[] sample = new byte[2];
                Check.equal(2, source.read(sample, 0, 2), "the first frame is readable");
                Check.isTrue(Arrays.equals(new byte[] {0x34, 0x12}, sample), "first frame contents");
                source.seekToFrame(payload / 2 - 1);
                Check.equal(2, source.read(sample, 0, 2), "the last frame is readable");
                Check.isTrue(Arrays.equals(new byte[] {0x78, 0x56}, sample), "last frame contents");
                source.seekToFrame(0);
                Check.equal(2, source.read(sample, 0, 2), "reading again after a reverse seek");
                Check.isTrue(Arrays.equals(new byte[] {0x34, 0x12}, sample), "first frame contents after seek");
            } finally {
                source.close();
            }
        } finally {
            Check.isTrue(file.delete(), "the large WAV was released");
        }
    }

    /**
     * Reads the same number of bytes from both decoders. / 두 디코더에서 같은 바이트 수를 읽는다.
     * @param mem array decoder / 배열 디코더
     * @param disk file decoder / 파일 디코더
     * @param bytes expected byte count / 기대하는 바이트 수
     * @throws MediaException if decoding fails / 디코딩이 실패하면
     */
    private static void comparePcm(PcmSource mem, PcmSource disk, int bytes) throws MediaException {
        byte[] actual = new byte[bytes];
        byte[] expected = new byte[bytes];
        Check.equal(bytes, mem.read(expected, 0, bytes), "array byte count");
        Check.equal(bytes, disk.read(actual, 0, bytes), "file byte count");
        Check.isTrue(Arrays.equals(expected, actual), "PCM matches byte for byte");
    }
}
