package org.duckdns.hjow.swingwebpanel.video.vp8;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8Decoder;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8Frame;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoDecoder;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.RtpPacket;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.Vp8RtpAssembler;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.video.WebmVideoProvider;

/** Checks actual VP8 WebM packets and RFC 6386 header boundaries. / 실제 VP8 WebM 패킷과 RFC 6386 헤더 경계를 검증한다. */
public final class Vp8FrameHeaderTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp8FrameHeaderTest() {
    }

    /** Reassembles and decodes every real VP8 packet delivered out of RTP sequence. / RTP 순번과 다르게 전달한 실제 VP8 패킷 모두를 재조립하고 복호한다.
     * @throws Exception on fixture, reassembly or decode failure / 자료·재조립 또는 복호 실패 시 */
    public void testRealVp8RtpPacketsReachTheOptionalDecoder() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        int ssrc = 0x10203040;
        Vp8RtpAssembler reassembler = new Vp8RtpAssembler(96, ssrc);
        Vp8VideoFrames direct = new Vp8VideoFrames(DecodeLimits.DEFAULT);
        Vp8VideoFrames overRtp = new Vp8VideoFrames(DecodeLimits.DEFAULT);
        LiveVideoDecoder live = new WebmVideoProvider().openVp8Stream();
        int sequence = 65532;
        int fragments = 0;
        for (int frame = 0; frame < track.getFrameCount(); frame++) { // 원래 압축 패킷마다 RTP 조각을 역순으로 전달한다.
            byte[] encoded = packet(bytes, track, frame);
            int count = (encoded.length + 399) / 400;
            Vp8RtpAssembler.Frame complete = null;
            for (int index = count - 1; index >= 0; index--) { // 마커에서 시작해 파티션 0 시작 패킷을 마지막으로 넣는다.
                int offset = index * 400;
                int length = Math.min(400, encoded.length - offset);
                byte[] wire = ByteBuffer.allocate(13 + length).put((byte) 0x80).put((byte) (index == count - 1 ? 0xe0 : 96))
                        .putShort((short) (sequence + index)).putInt(frame * 7500).putInt(ssrc)
                        .put((byte) (index == 0 ? 0x10 : 0)).put(encoded, offset, length).array();
                complete = reassembler.offer(RtpPacket.parse(wire, 0, wire.length));
                if (index > 0) {
                    Check.equal(null, complete, "needs the frame start before decoding");
                }
            }
            sequence += count;
            fragments += count;
            Check.equal(track.isKeyFrame(frame), complete.isKeyFrame(), "RTP reconstruction preserves the VP8 frame type");
            Check.isTrue(Arrays.equals(encoded, complete.getData()), "complete frame equals original WebM packet");
            Vp8Frame expected = direct.decode(encoded);
            Vp8Frame actual = overRtp.decode(complete.getData());
            Check.isTrue(Arrays.equals(expected.copyYuv420(), actual.copyYuv420()), "optional decoder reconstructs identical planes");
            BufferedImage picture = live.decode(complete.getData(), complete.isDiscontinuous());
            Check.equal(expected.getWidth(), picture.getWidth(), "live display width");
            Check.equal(expected.getHeight(), picture.getHeight(), "live display height");
        }
        live.close();
        Check.isTrue(fragments > track.getFrameCount(), "real stream exercised packet splitting and sequence rollover");
    }

    /** Tests hidden frames, reference loss and recovery on the real optional decoder. / 실제 선택 복호기의 숨은 화면, 참조 손실과 회복을 시험한다.
     * @throws Exception if the fixture cannot be read or valid frames fail to decode / 자료 읽기 또는 유효한 프레임 복호에 실패할 때 */
    public void testLiveProviderWaitsForAKeyFrameAfterLoss() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        byte[] key = packet(bytes, track, 0);
        byte[] inter = packet(bytes, track, 1);
        byte[] hidden = key.clone();
        hidden[0] &= ~16;
        LiveVideoDecoder live = new WebmVideoProvider().openVp8Stream();
        try {
            Check.equal(null, live.decode(inter, true), "missing references before first key");
            Check.equal(null, live.decode(hidden, false), "a hidden key establishes references without painting");
            Check.equal(96, live.decode(inter, false).getWidth(), "inter picture after hidden key");
            Check.equal(null, live.decode(inter, true), "inter pictures withheld after a loss");
            Check.equal(null, live.decode(inter, false), "the decoder continues waiting for a key");
            Check.equal(70, live.decode(key, false).getHeight(), "fresh key restored the picture");
            try {
                live.decode(new byte[3], false);
                throw new AssertionError("corrupt live key frame accepted");
            } catch (MediaException expected) {
                Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "malformed key frame");
            }
            Check.equal(null, live.decode(inter, false), "decoder discarded references after the decode failure");
            Check.equal(96, live.decode(key, false).getWidth(), "fresh key after a decode failure");
        } finally {
            live.close();
        }
        try {
            live.decode(key, false);
            throw new AssertionError("closed live decoder accepted data");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CANCELLED, expected.getKind(), "closed live decoder");
        }
    }

    /** Checks key and inter packets at their original WebM offsets. / 원래 WebM 위치에서 키·인터 패킷을 확인한다.
     * @throws Exception on failure / 실패 시 발생 */
    public void testReadsRealWebmFrameTags() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        Check.equal(12, track.getFrameCount(), "one packet for each displayed frame");
        Check.equal(1, track.getColorMatrix(), "WebM colour element declares BT.709");
        Check.equal(1, track.getColorRange(), "WebM colour element declares broadcast range");
        // 컨테이너와 FFprobe가 확인한 키 위치, 키 크기와 파티션 경계를 대조한다.
        for (int i = 0; i < track.getFrameCount(); i++) {
            int start = track.getOffset(i);
            int end = start + track.getSize(i);
            Vp8FrameHeader header = Vp8FrameHeader.parse(bytes, start, end, DecodeLimits.DEFAULT);
            boolean key = i == 0 || i == 6;
            Check.equal(track.isKeyFrame(i), header.key, "key flag agrees with WebM");
            Check.equal(key, header.key, "independent frame type");
            Check.isTrue(header.show, "the reference clip has no hidden frames");
            Check.equal(0, header.version, "libvpx emits default version zero");
            Check.equal(key ? 96 : 0, header.width, "coded width present in key packets");
            Check.equal(key ? 70 : 0, header.height, "coded height present in key packets");
            Check.equal(0, header.horizontalScale + header.verticalScale, "unscaled reference clip");
            Check.equal(start + (key ? 10 : 3), header.partitionStart, "compressed partition start");
            Check.isTrue(header.partitionStart < header.partitionEnd && header.partitionEnd < end, "partition and tokens fit the packet");
            if (i < 2) {
                // FFprobe의 패킷 덤프에서 첫 두 태그의 19비트 길이를 대조했다(0x002e90, 0x000b11).
                Check.equal(i == 0 ? 372 : 88, header.partitionEnd - header.partitionStart, "first partition length");
            }
        }
    }

    /** Rejects dimensions and reads that escape the supplied packet. / 허용 크기를 넘거나 지정 패킷을 벗어나는 읽기를 거부한다.
     * @throws Exception on failure / 실패 시 발생 */
    public void testRejectsMalformedOrOversizedHeaders() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        int start = track.getOffset(0);
        int end = start + track.getSize(0);
        rejected(bytes, start, start + 2, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        rejected(bytes, start, start + 381, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        rejected(bytes, start, bytes.length + 1, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        rejected(bytes, start, end, new DecodeLimits(96 * 69, 4096, 12, 80000), MediaException.Kind.TOO_LARGE);
        rejected(bytes, start, end, new DecodeLimits(96 * 70, 2527, 12, 80000), MediaException.Kind.TOO_LARGE);
        byte[] key = Arrays.copyOfRange(bytes, start, end);
        key[0] |= 8;
        rejected(key, 0, key.length, DecodeLimits.DEFAULT, MediaException.Kind.UNSUPPORTED_FORMAT);
        key[0] &= ~8;
        key[3] = 0;
        rejected(key, 0, key.length, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
        key[3] = (byte) 0x9d;
        key[6] = 0;
        rejected(key, 0, key.length, DecodeLimits.DEFAULT, MediaException.Kind.CORRUPT);
    }

    /** Preserves display flags, versions and scale codes for the reconstruction layer. / 복원 계층에서 사용할 표시 플래그·버전·배율을 보존한다.
     * @throws Exception on failure / 실패 시 발생 */
    public void testPreservesNonDisplayingAndScaledFrameInformation() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        int start = track.getOffset(0);
        int end = start + track.getSize(0);
        bytes[start] = (byte) ((bytes[start] & ~16) | 6);
        bytes[start + 7] |= (byte) 0x80;
        bytes[start + 9] |= (byte) 0xc0;
        Vp8FrameHeader header = Vp8FrameHeader.parse(bytes, start, end, DecodeLimits.DEFAULT);
        Check.isTrue(header.key && !header.show, "a hidden key still identifies itself as key");
        Check.equal(3, header.version, "version three remains available to reconstruction");
        Check.equal(96, header.width, "scale bits do not alter coded width");
        Check.equal(70, header.height, "scale bits do not alter coded height");
        Check.equal(2, header.horizontalScale, "horizontal scale code");
        Check.equal(3, header.verticalScale, "vertical scale code");
    }

    /** Reads the compressed header in decode order from the VP8 WebM fixture. / VP8 WebM 자료의 압축 헤더를 복호 순서로 읽는다.
     * @throws Exception on failure / 실패 시 발생 */
    public void testReadsRealCompressedHeadersAcrossTwoKeyFrames() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        Vp8CompressedHeader.Context previous = null;
        int splits = 0;
        // 참조 화면 표시기는 압축 헤더에서 읽고 다음 프레임에는 확정 문맥만 넘긴다.
        for (int i = 0; i < track.getFrameCount(); i++) {
            int start = track.getOffset(i);
            int end = start + track.getSize(i);
            Vp8FrameHeader frame = Vp8FrameHeader.parse(bytes, start, end, DecodeLimits.DEFAULT);
            Vp8CompressedHeader header = new Vp8CompressedHeader(bytes, end, frame, previous);
            Check.equal(1, header.tokens.length, "the reference encoder uses one coefficient partition");
            Check.isTrue(!header.modes.isOverrun(), "macroblock input remains bounded by the first partition");
            if (track.isKeyFrame(i)) {
                Check.isTrue(header.refreshLast && header.refreshGolden && header.refreshAlternate, "keys replace all references");
                Check.equal(0, header.intraProbability, "keys have no interframe prediction probabilities");
            } else {
                Check.isTrue(header.skipEnabled, "reference interframes include residual skip flags");
                Check.isTrue(header.intraProbability > 0 && header.lastProbability > 0, "interframes read reference probabilities");
                splits += countSplitBlocks(header, 6, 5);
            }
            previous = header.nextContext();
        }
        Check.isTrue(splits > 0, "the real stream exercises split motion syntax");
    }

    /** Parses all macroblock predictions and counts the split blocks. / 모든 매크로블록 예측을 읽고 분할 블록 수를 센다.
     * @param header compressed header for an interframe / 인터 프레임의 압축 헤더
     * @param columns macroblock columns / 매크로블록 열 수
     * @param rows macroblock rows / 매크로블록 행 수
     * @return count of split predictions / 분할 예측 수
     * @throws MediaException if a legal motion is rejected / 유효한 움직임 값을 거부하면 발생 */
    private static int countSplitBlocks(Vp8CompressedHeader header, int columns, int rows) throws MediaException {
        Vp8BlockModes modes = new Vp8BlockModes(header, columns, rows);
        Vp8BlockModes.Block[][] decoded = new Vp8BlockModes.Block[rows][columns];
        int splits = 0;
        for (int y = 0; y < rows; y++) { // 이전 행을 다음 행의 이웃으로 쓴다.
            for (int x = 0; x < columns; x++) { // 왼쪽 이웃이 확정된 순서로 예측을 읽는다.
                Vp8BlockModes.Block above = y == 0 ? null : decoded[y - 1][x];
                Vp8BlockModes.Block left = x == 0 ? null : decoded[y][x - 1];
                Vp8BlockModes.Block diagonal = y == 0 || x == 0 ? null : decoded[y - 1][x - 1];
                Vp8BlockModes.Block block = modes.read(x, y, 0, above, left, diagonal);
                decoded[y][x] = block;
                if (block.prediction == Vp8BlockModes.Prediction.SPLIT) {
                    Check.equal(16, block.splitMotion.length, "every luma subblock has a split vector");
                    Check.isTrue(block.motion.matches(block.motionAt(15)), "the lower-right vector is the next block's candidate");
                    splits++;
                }
            }
        }
        Check.isTrue(!header.modes.isOverrun(), "all macroblock modes fit the first partition");
        return splits;
    }

    /** Verifies key-state reset, inter-state inheritance and isolation on failure. / 키 문맥 초기화, 인터 문맥 전승과 실패 시 격리를 확인한다.
     * @throws Exception on failure / 실패 시 발생 */
    public void testCompressedContextsResetAndCarryForward() throws Exception {
        Vp8CompressedHeader.Context previous = new Vp8CompressedHeader.Context();
        previous.absoluteSegments = true;
        previous.segmentFilters[2] = 15;
        previous.referenceDeltas[1] = -4;
        previous.probabilities.coefficients[0] = 91;
        byte[] inter = new byte[72];
        inter[0] = 17;
        inter[1] = 8; // 첫 파티션에는 64개의 0 바이트가 있다.
        Vp8FrameHeader raw = Vp8FrameHeader.parse(inter, 0, inter.length, DecodeLimits.DEFAULT);
        Vp8CompressedHeader header = new Vp8CompressedHeader(inter, inter.length, raw, previous);
        Check.isTrue(!header.refreshEntropy && !header.refreshLast, "zero flags retain entropy and the previous reference");
        Check.equal(0, header.copyToGolden + header.copyToAlternate, "zero flags request no reference copies");
        Check.isTrue(header.context.absoluteSegments, "segment mode is kept without an update");
        Check.equal(15, header.context.segmentFilters[2], "segment feature data is kept");
        Check.equal(-4, header.context.referenceDeltas[1], "reference filter delta is kept");
        Check.isTrue(header.context.probabilities != previous.probabilities, "current entropy updates use private storage");
        Check.isTrue(header.nextContext().probabilities == previous.probabilities, "next frame gets the original entropy");
        try {
            new Vp8CompressedHeader(inter, inter.length, raw, null);
            throw new AssertionError("inter packet without prior key accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "missing context error");
        }
        inter[0] = 81;
        inter[1] = 0; // 첫 파티션을 2바이트로 잘라 다음 파티션을 헤더로 읽을 수 없는지 확인한다.
        raw = Vp8FrameHeader.parse(inter, 0, inter.length, DecodeLimits.DEFAULT);
        try {
            new Vp8CompressedHeader(inter, inter.length, raw, previous);
            throw new AssertionError("truncated compressed header accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "truncated compressed header error");
        }
        Check.equal(91, previous.probabilities.coefficients[0], "failed frame cannot publish entropy state");
        byte[] key = fixture();
        WebmFile.Track track = track(key);
        int start = track.getOffset(6);
        int end = start + track.getSize(6);
        Vp8CompressedHeader reset = new Vp8CompressedHeader(key, end, Vp8FrameHeader.parse(key, start, end, DecodeLimits.DEFAULT), previous);
        Check.isTrue(reset.refreshGolden && reset.refreshAlternate && reset.refreshLast, "a later key resets the references");
        Check.equal(128, reset.context.probabilities.coefficients[0], "key resets the prior context's first probability");
    }

    /** Compares both filtered VP8 key frames with independent decoded YUV samples. / 루프 필터를 적용한 VP8 키 화면 두 개를 독립 YUV 참조와 대조한다.
     * @throws Exception if reads, decoding or comparison fails / 읽기·복호·비교가 실패하면 발생 */
    public void testKeyFramePlanesMatchLibvpx() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        InputStream reference = Vp8FrameHeaderTest.class.getResourceAsStream("/media/vp8-motion-opus.yuv.gz");
        Check.isTrue(reference != null, "independent reference is packaged with the tests");
        DataInputStream decoded = new DataInputStream(new GZIPInputStream(reference));
        try {
            byte[] expected = new byte[10080];
            int checked = 0;
            // 표본은 표시 순서대로 있으므로 모든 화면을 읽고 키 화면을 비교한다.
            for (int i = 0; i < track.getFrameCount(); i++) {
                decoded.readFully(expected);
                if (track.isKeyFrame(i)) {
                    Vp8Frame frame = Vp8Decoder.decode(bytes, track.getOffset(i), track.getSize(i), DecodeLimits.DEFAULT);
                    Check.equal(96, frame.getWidth(), "visible plane width");
                    Check.equal(70, frame.getHeight(), "visible plane height");
                    byte[] actual = frame.copyYuv420();
                    Check.equal(expected.length, actual.length, "YUV data excludes padding");
                    for (int j = 0; j < actual.length; j++) { // 왼쪽·아래 부분 블록과 색차를 포함한 모든 표본을 맞춘다.
                        if (expected[j] != actual[j]) {
                            Check.equal(expected[j] & 255, actual[j] & 255, "key frame " + i + " sample " + j);
                        }
                    }
                    checked++;
                }
            }
            Check.equal(2, checked, "both independent key frames were compared");
            Check.equal(-1, decoded.read(), "reference contains exactly the expected pictures");
        } finally {
            decoded.close();
        }
    }

    /** Decodes the full two-GOP fixture through the video reference buffers. / 영상 참조 버퍼를 거쳐 키 구간 두 개의 전체 자료를 복호한다.
     * @throws Exception if decoding or the reference comparison fails / 복호 또는 참조 비교에 실패하면 발생 */
    public void testKeyAndInterPlanesMatchLibvpx() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        Vp8VideoFrames decoder = new Vp8VideoFrames(DecodeLimits.DEFAULT);
        InputStream reference = Vp8FrameHeaderTest.class.getResourceAsStream("/media/vp8-motion-opus.yuv.gz");
        Check.isTrue(reference != null, "independent reference is packaged with the tests");
        DataInputStream decoded = new DataInputStream(new GZIPInputStream(reference));
        try {
            byte[] expected = new byte[10080];
            for (int i = 0; i < track.getFrameCount(); i++) { // 표시 화면을 순서대로 원래 YUV와 비교한다.
                int offset = track.getOffset(i);
                Vp8Frame picture = decoder.decode(Arrays.copyOfRange(bytes, offset, offset + track.getSize(i)));
                Check.isTrue(picture != null, "all reference fixture frames are shown");
                decoded.readFully(expected);
                byte[] actual = picture.copyYuv420();
                Check.equal(expected.length, actual.length, "YUV frame size");
                for (int sample = 0; sample < actual.length; sample++) { // 휘도·두 색차 평면을 표본별로 확인한다.
                    if (expected[sample] != actual[sample]) {
                        Check.equal(expected[sample] & 255, actual[sample] & 255, "video frame " + i + " sample " + sample);
                    }
                }
            }
            Check.equal(-1, decoded.read(), "reference contains exactly the expected pictures");
        } finally {
            decoded.close();
        }
    }

    /** Checks invisible reference frames and a new key frame of a different size. / 숨은 참조 프레임과 크기가 다른 새 키 프레임을 확인한다.
     * @throws Exception on decoding or comparison failure / 복호 또는 비교 실패 시 발생 */
    public void testHiddenReferencesAndSizeChange() throws Exception {
        Vp8VideoFrames decoder = new Vp8VideoFrames(DecodeLimits.DEFAULT);
        Check.equal(2, compareClip(decoder, "vp8-hidden", 80, 64, 42), "the reference clip contains two hidden packets");
        Check.equal(0, compareClip(decoder, "vp8-resize", 64, 48, 3), "the next key replaces the old reference size");
    }

    /** Keeps display scaling separate from reconstructed reference dimensions. / 표시 배율을 복원 참조의 크기와 따로 적용한다.
     * @throws Exception on decoding failure / 복호 실패 시 발생 */
    public void testVideoScaleAndSeekMarkerValidation() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        byte[] key = packet(bytes, track, 0);
        key[7] |= (byte) 0x40;
        key[9] |= (byte) 0x80;
        Vp8VideoFrames.Inspector inspector = new Vp8VideoFrames.Inspector(DecodeLimits.DEFAULT);
        try {
            inspector.inspect(key, false);
            throw new AssertionError("incorrect WebM seek marker accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "key marker differs from the bitstream");
        }
        inspector.inspect(key, true);
        Vp8VideoFrames decoder = new Vp8VideoFrames(DecodeLimits.DEFAULT);
        Vp8Frame frame = decoder.decode(key);
        Check.equal(96, frame.getWidth(), "unscaled reference width");
        Check.equal(70, frame.getHeight(), "unscaled reference height");
        Check.equal(120, decoder.getDisplayWidth(), "five-fourths display width");
        Check.equal(117, decoder.getDisplayHeight(), "five-thirds display height rounded up to a pixel");
        decoder.decode(packet(bytes, track, 1));
        Check.equal(120, decoder.getDisplayWidth(), "display scale persists across interframes");
    }

    /** A failed frame leaves the reference state available for retransmission. / 프레임 복호가 실패해도 재전송에 필요한 참조 상태를 보존한다.
     * @throws Exception on decoding or comparison failure / 복호 또는 비교 실패 시 발생 */
    public void testKeepsReferencesAcrossARejectedPacket() throws Exception {
        byte[] bytes = fixture();
        WebmFile.Track track = track(bytes);
        byte[] key = packet(bytes, track, 0);
        byte[] inter = packet(bytes, track, 1);
        Vp8VideoFrames decoder = new Vp8VideoFrames(DecodeLimits.DEFAULT);
        try {
            decoder.decode(inter);
            throw new AssertionError("interframe without a reference was accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "interframe without prior key");
        }
        key[0] &= ~16;
        Check.isTrue(decoder.decode(key) == null, "the hidden key is reconstructed without publishing a picture");
        byte[] shortened = Arrays.copyOf(inter, 5);
        try {
            decoder.decode(shortened);
            throw new AssertionError("damaged frame was accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "truncated interframe is rejected");
        }
        Vp8VideoFrames fresh = new Vp8VideoFrames(DecodeLimits.DEFAULT);
        fresh.decode(packet(bytes, track, 0));
        Check.isTrue(Arrays.equals(fresh.decode(inter).copyYuv420(), decoder.decode(inter).copyYuv420()),
                "references from the hidden key survive the failed packet");
    }

    /** Matches an encoded clip against its independently decoded visible pictures. / 압축 영상과 독립 복호한 표시 화면을 비교한다.
     * @param decoder decoder, possibly containing references of another size / 다른 크기의 참조를 가질 수 있는 복호기
     * @param name fixture filename stem / 시험 자료 파일명 앞부분
     * @param width expected width / 기대 너비
     * @param height expected height / 기대 높이
     * @param shown number of expected visible pictures / 기대 표시 화면 수
     * @return count of invisible packets / 숨은 패킷 수
     * @throws Exception on decoding or mismatch / 복호 또는 비교 실패 시 발생 */
    private static int compareClip(Vp8VideoFrames decoder, String name, int width, int height, int shown) throws Exception {
        byte[] bytes = fixture(name);
        WebmFile.Track track = track(bytes);
        InputStream raw = Vp8FrameHeaderTest.class.getResourceAsStream("/media/" + name + ".yuv.gz");
        Check.isTrue(raw != null, "comparison resource exists");
        DataInputStream reference = new DataInputStream(new GZIPInputStream(raw));
        try {
            byte[] expected = new byte[width * height + 2 * ((width + 1) >> 1) * ((height + 1) >> 1)];
            int displayed = 0;
            for (int i = 0; i < track.getFrameCount(); i++) { // 숨은 참조는 화면을 반환하지 않지만 이후 복호 상태에는 반영한다.
                Vp8Frame frame = decoder.decode(packet(bytes, track, i));
                if (frame != null) {
                    Check.equal(width, frame.getWidth(), "decoded width");
                    Check.equal(height, frame.getHeight(), "decoded height");
                    reference.readFully(expected);
                    Check.isTrue(Arrays.equals(expected, frame.copyYuv420()), "independent YUV for " + name + " packet " + i);
                    displayed++;
                }
            }
            Check.equal(shown, displayed, "visible frame count");
            Check.equal(-1, reference.read(), "reference data is exhausted");
            return track.getFrameCount() - displayed;
        } finally {
            reference.close();
        }
    }

    /** Extracts an encoded video packet for the stateful decoder. / 상태를 가진 복호기용 영상 패킷을 추출한다.
     * @param bytes containing WebM file / 데이터를 담은 WebM 파일
     * @param track selected video track / 선택 영상 트랙
     * @param index frame index / 프레임 색인
     * @return encoded frame / 부호화한 프레임 */
    private static byte[] packet(byte[] bytes, WebmFile.Track track, int index) {
        int offset = track.getOffset(index);
        return Arrays.copyOfRange(bytes, offset, offset + track.getSize(index));
    }

    /** Requires the specified malformed-packet outcome. / 지정한 패킷 오류를 확인한다.
     * @param bytes containing array / 데이터를 담은 배열
     * @param start first packet byte / 패킷의 첫 바이트
     * @param end exclusive endpoint / 패킷의 끝 다음 위치
     * @param limits decode limits / 복호 한도
     * @param kind expected error / 기대 오류 */
    private static void rejected(byte[] bytes, int start, int end, DecodeLimits limits, MediaException.Kind kind) {
        try {
            Vp8FrameHeader.parse(bytes, start, end, limits);
            throw new AssertionError("invalid VP8 packet was accepted");
        } catch (MediaException error) {
            Check.equal(kind, error.getKind(), "header rejection");
        }
    }

    /** Reads the VP8 track from the clip. / 클립의 VP8 트랙을 읽는다.
     * @param bytes encoded WebM file / 압축된 WebM 파일
     * @return VP8 track / VP8 트랙
     * @throws MediaException if parsing fails / 분석에 실패하면 발생 */
    private static WebmFile.Track track(byte[] bytes) throws MediaException {
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(bytes), 100).getTracks().get(0);
        Check.equal("V_VP8", track.getCodecId(), "fixture video codec");
        return track;
    }

    /** Loads the independently verified WebM test fixture. / 독립 참조로 검증한 WebM 시험 자료를 읽는다.
     * @return encoded fixture / 압축된 시험 자료
     * @throws Exception if the resource cannot be read / 리소스를 읽을 수 없으면 발생 */
    private static byte[] fixture() throws Exception {
        return fixture("vp8-motion-opus");
    }

    /** Loads a specified independently verified WebM test fixture. / 지정한 독립 참조 WebM 시험 자료를 읽는다.
     * @param name fixture filename stem / 시험 자료 파일명 앞부분
     * @return encoded fixture / 압축된 시험 자료
     * @throws Exception if the resource cannot be read / 리소스를 읽을 수 없으면 발생 */
    private static byte[] fixture(String name) throws Exception {
        InputStream input = Vp8FrameHeaderTest.class.getResourceAsStream("/media/" + name + ".webm");
        Check.isTrue(input != null, "VP8 reference clip is packaged with the tests");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            byte[] bytes = new byte[4096];
            int count;
            // 패킷 위치와 길이를 검증할 수 있게 합성 WebM 입력을 그대로 모은다.
            while ((count = input.read(bytes)) != -1) {
                out.write(bytes, 0, count);
            }
        } finally {
            input.close();
        }
        return out.toByteArray();
    }
}
