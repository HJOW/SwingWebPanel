package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.GZIPInputStream;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies VP9 packet framing and reconstruction with libvpx output. / libvpx 출력으로 VP9 패킷 경계와 복원을 검증한다. */
public final class Vp9PacketTest {

    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp9PacketTest() {
    }

    /** Checks the libvpx stream through decode order and a later independent key frame.
     * libvpx 스트림의 복호 순서와 이후의 독립 키 프레임을 검증한다.
     * @throws Exception on failure / 실패 시
     */
    public void testLibvpxPackets() throws Exception {
        byte[] data = fixture();
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 30).getTracks().get(0);
        Check.equal("V_VP9", track.getCodecId(), "track codec");
        Check.equal(30, track.getFrameCount(), "WebM packet count");
        Vp9FrameHeader.Size[] slots = new Vp9FrameHeader.Size[8];
        int keyCount = 0;
        for (int i = 0; i < track.getFrameCount(); i++) { // 각 패킷의 프레임과 참조 갱신을 검증한다.
            byte[] frame = payload(data, track, i);
            Vp9Packet packet = Vp9Packet.parse(frame);
            Check.equal(1, packet.count(), "one coded frame in each fixture packet");
            Vp9FrameHeader result = header(frame, slots);
            Check.equal(track.isKeyFrame(i), result.key, "codec and container key flags");
            Check.equal(64, result.size.width, "coded width");
            Check.equal(48, result.size.height, "coded height");
            Check.equal(64, result.size.renderWidth, "render width");
            Check.equal(48, result.size.renderHeight, "render height");
            Check.isTrue(result.show && result.compressedEnd > result.compressedStart, "display frame with compressed partition");
            Check.equal(result.compressedEnd, result.tileStarts[0], "start of its sole tile");
            Check.equal(frame.length, result.tileEnds[0], "end of its sole tile");
            if (i == 1) { // 독립 trace_headers 출력에 기록된 참조·필터·확률 문맥을 대조한다.
                Check.isTrue(Arrays.equals(new int[] { 0, 1, 2 }, result.referenceSlots), "Last, Golden and AltRef slots");
                Check.isTrue(Arrays.equals(new boolean[3], result.signBias) && !result.compoundAllowed, "unbiased references");
                Check.isTrue(!result.switchableFilter && result.interpolationFilter == 0, "fixed regular eight-tap interpolation");
                Check.isTrue(result.refreshContext && result.parallelContext && !result.errorResilient, "parallel context refresh");
                Check.equal(0, result.resetContext, "keep previous contexts");
                Check.equal(0, result.contextIndex, "first probability context");
            }
            result.refreshReferences(slots);
            if (result.key) {
                keyCount++;
            }
        }
        Check.equal(2, keyCount, "two independently coded groups");
        slots = new Vp9FrameHeader.Size[8];
        Vp9FrameHeader later = header(payload(data, track, 15), slots);
        Check.isTrue(later.key, "a clean decoder can seek to the next key frame");
        later.refreshReferences(slots);
        Vp9FrameHeader shown = header(new byte[] { (byte) 0x8b }, slots);
        Check.equal(3, shown.showExisting, "show slot 3");
        Check.isTrue(shown.size == later.size && shown.tileStarts.length == 0, "uses the reference and has no tile data");
        Check.isTrue(!header(payload(data, track, 16), slots).key, "inter packet resolves after seeking");
    }

    /** Checks a superframe combining libvpx key and inter payloads and a malformed extent.
     * libvpx 키·인터 페이로드를 합친 슈퍼프레임과 손상 경계를 검증한다.
     * @throws Exception on failure / 실패 시
     */
    public void testSuperframeBoundaries() throws Exception {
        byte[] data = fixture();
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 30).getTracks().get(0);
        byte[] key = payload(data, track, 0);
        byte[] inter = payload(data, track, 1);
        ByteArrayOutputStream joined = new ByteArrayOutputStream();
        joined.write(key);
        joined.write(inter);
        joined.write(0xc9);
        joined.write(key.length & 255);
        joined.write(key.length >> 8);
        joined.write(inter.length & 255);
        joined.write(inter.length >> 8);
        joined.write(0xc9);
        byte[] bytes = joined.toByteArray();
        Vp9Packet packet = Vp9Packet.parse(bytes);
        Check.equal(2, packet.count(), "two superframe members");
        Check.equal(key.length, packet.end(0), "first member length");
        Check.equal(key.length, packet.start(1), "second member offset");
        Check.equal(key.length + inter.length, packet.end(1), "second member end");
        Vp9FrameHeader.Size[] refs = new Vp9FrameHeader.Size[8];
        Vp9FrameHeader first = Vp9FrameHeader.parse(bytes, packet.start(0), packet.end(0), refs, DecodeLimits.DEFAULT);
        first.refreshReferences(refs);
        Check.isTrue(first.key && !Vp9FrameHeader.parse(bytes, packet.start(1), packet.end(1), refs, DecodeLimits.DEFAULT).key,
                "both coded frames are bounded and usable in order");
        bytes[bytes.length - 2] = (byte) 255;
        try {
            Vp9Packet.parse(bytes);
            throw new AssertionError("invalid superframe accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "overflowing member length");
        }
    }

    /** Checks profile, size, reference and partition failures.
     * 프로파일, 크기, 참조, 파티션 오류를 검증한다.
     * @throws Exception on failure / 실패 시
     */
    public void testMalformedFrameHeader() throws Exception {
        byte[] data = fixture();
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 30).getTracks().get(0);
        byte[] key = payload(data, track, 0);
        byte[] inter = payload(data, track, 1);
        rejected(inter, MediaException.Kind.CORRUPT);
        rejected(new byte[] { (byte) 0x88 }, MediaException.Kind.CORRUPT);
        Vp9FrameHeader parsed = header(key, new Vp9FrameHeader.Size[8]);
        rejected(Arrays.copyOf(key, parsed.compressedEnd), MediaException.Kind.CORRUPT);
        rejected(Arrays.copyOf(key, 3), MediaException.Kind.CORRUPT);
        key[0] |= (byte) 0x20;
        rejected(key, MediaException.Kind.UNSUPPORTED_FORMAT);
    }

    /** Reads actual 10-bit and 12-bit Profile 2 headers, then shows an already retained reference.
     * 실제 10·12비트 Profile 2 헤더를 읽은 뒤 보관한 참조 화면을 표시한다.
     * @throws Exception if parsing or the fixture fails / 해석 또는 자료 실패 시 */
    public void testProfileTwoKeyInterAndShowExistingHeaders() throws Exception {
        int[] depths = { 10, 12 };
        // 비트 깊이마다 실제 키·인터 패킷을 순서대로 읽고 참조를 갱신한다.
        for (int depth : depths) {
            byte[] data = fixture("vp9-profile2-" + depth + ".webm");
            WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 8).getTracks().get(0);
            Vp9FrameHeader.Size[] refs = new Vp9FrameHeader.Size[8];
            Vp9FrameHeader previous = null;
            Check.equal(6, track.getFrameCount(), "six coded packets");
            // 두 키 구간에서 프레임마다 동일한 깊이와 크기가 전달되는지 확인한다.
            for (int i = 0; i < track.getFrameCount(); i++) {
                byte[] bytes = payload(data, track, i);
                Vp9FrameHeader frame = Vp9FrameHeader.parse(bytes, 0, bytes.length, refs, DecodeLimits.DEFAULT, previous);
                Check.equal(2, frame.profile, "profile bits appear least significant first");
                Check.equal(depth, frame.size.color.depth, "declared or inherited bit depth");
                Check.equal(2, frame.size.color.space, "BT.709 color space");
                Check.isTrue(!frame.size.color.fullRange, "limited sample range");
                Check.equal(i == 0 || i == 3, frame.key, "key and inter frames in each group");
                Check.equal(64, frame.size.width, "key or inherited width");
                Check.equal(48, frame.size.height, "key or inherited height");
                Check.equal(bytes.length, frame.tileEnds[0], "tile ends at the packet boundary");
                frame.refreshReferences(refs);
                previous = frame;
            }
            Vp9FrameHeader shown = header(new byte[] { (byte) 0x9b }, refs);
            Check.equal(3, shown.showExisting, "existing slot");
            Check.isTrue(shown.size == refs[3], "show-existing keeps the retained size and depth");
            rejected(Arrays.copyOf(payload(data, track, 0), 4), MediaException.Kind.CORRUPT);
        }
    }

    /** Reads a constructed Profile 2 intra-only header, including its independent full-range color configuration.
     * 제작한 Profile 2 인트라 전용 헤더의 독립 전체 범위 색 설정을 읽는다.
     * @throws Exception if the header fails validation / 헤더 검증 실패 시 */
    public void testProfileTwoIntraOnlyColorConfiguration() throws Exception {
        // Profile 2, 오류 복원, 인트라 전용, 12비트 전체 범위 BT.709, 64×48, 참조 마스크 2, 더미 파티션 두 개다.
        byte[] data = { (byte) 0x95, (byte) 0xa4, (byte) 0xc1, (byte) 0xa1, 0x54, 0x08, 0, (byte) 0xfc, 0, (byte) 0xbc,
                0, 0, 0, 0, 1, 0, 0 };
        Vp9FrameHeader.Size[] refs = new Vp9FrameHeader.Size[8];
        Vp9FrameHeader frame = header(data, refs);
        Check.isTrue(frame.intra && frame.errorResilient && !frame.key && !frame.show, "hidden intra-only frame");
        Check.equal(2, frame.profile, "profile");
        Check.equal(12, frame.size.color.depth, "explicit bit depth");
        Check.equal(2, frame.size.color.space, "explicit color space");
        Check.isTrue(frame.size.color.fullRange, "explicit full range");
        Check.equal(15, frame.compressedStart, "compressed partition begins after 120 syntax bits");
        frame.refreshReferences(refs);
        Check.isNull(refs[0], "unselected slot stays empty");
        Check.equal(12, header(new byte[] { (byte) 0x99 }, refs).size.color.depth, "show-existing sees the intra-only color config");
    }

    /** Rejects an inter header that points to a reference of a different bit depth.
     * 다른 비트 깊이의 화면을 참조하는 인터 헤더를 거부한다.
     * @throws Exception on missing reference fixtures / 참조 자료를 읽지 못한 경우 */
    public void testProfileTwoInterDepthMismatch() throws Exception {
        byte[] ten = fixture("vp9-profile2-10.webm");
        byte[] twelve = fixture("vp9-profile2-12.webm");
        WebmFile.Track a = WebmFile.parseVideoSource(new ArrayByteSource(ten), 8).getTracks().get(0);
        WebmFile.Track b = WebmFile.parseVideoSource(new ArrayByteSource(twelve), 8).getTracks().get(0);
        Vp9FrameHeader.Size[] refs = new Vp9FrameHeader.Size[8];
        Vp9FrameHeader prior = header(payload(ten, a, 0), refs);
        prior.refreshReferences(refs);
        byte[] inter = payload(ten, a, 1);
        Vp9FrameHeader normal = header(inter, refs);
        refs[normal.referenceSlots[0]] = header(payload(twelve, b, 0), refs).size;
        try {
            Vp9FrameHeader.parse(inter, 0, inter.length, refs, DecodeLimits.DEFAULT, prior);
            throw new AssertionError("inter packet accepted a 12-bit reference in a 10-bit sequence");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "reference configuration mismatch");
        }
    }

    /** Reads every compressed partition with a supplied context and verifies that only a successful parse publishes it.
     * 모든 압축 파티션을 주어진 문맥으로 읽고 분석에 성공할 때만 갱신 결과를 제공하는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testCompressedProbabilityUpdates() throws Exception {
        byte[] data = fixture();
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 30).getTracks().get(0);
        Vp9FrameHeader.Size[] refs = new Vp9FrameHeader.Size[8];
        byte[] probability = Vp9DefaultProbabilities.newContext();
        byte[] initial = probability.clone();
        int modified = 0;
        for (int i = 0; i < track.getFrameCount(); i++) { // libvpx가 쓴 각 압축 헤더를 끝까지 읽는다.
            byte[] copy = payload(data, track, i);
            Vp9FrameHeader frame = header(copy, refs);
            Vp9CompressedHeader changes = Vp9CompressedHeader.parse(copy, frame, probability);
            Check.isTrue(changes.transformMode >= 0 && changes.transformMode <= 4, "transform mode");
            Check.isTrue(changes.referenceMode >= 0 && changes.referenceMode <= 2, "reference mode");
            for (int j = 0; j < changes.probabilities.length; j++) { // 복사본의 갱신 여부와 원본 보존을 확인한다.
                Check.equal(initial[j], probability[j], "original probability");
                if (probability[j] != changes.probabilities[j]) {
                    modified++;
                }
            }
            frame.refreshReferences(refs);
        }
        Check.isTrue(modified > 0, "the stream updates the initial context");
        byte[] key = payload(data, track, 0);
        Vp9FrameHeader first = header(key, new Vp9FrameHeader.Size[8]);
        key[first.compressedStart] |= (byte) 0x80;
        try {
            Vp9CompressedHeader.parse(key, first, probability);
            throw new AssertionError("nonzero partition marker accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "compressed partition rejection");
        }
        key[first.compressedStart] &= 0x7f;
        first.compressedEnd = first.compressedStart + 1;
        try {
            Vp9CompressedHeader.parse(key, first, probability);
            throw new AssertionError("truncated compressed partition accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "truncated partition");
        }
    }

    /** Covers first, middle and terminal entries of the inverse probability map.
     * 역확률 매핑 표의 처음·중간·마지막 값을 검증한다.
     */
    public void testProbabilityMap() {
        Check.equal(124, Vp9CompressedHeader.remap(0, 128), "first inverse-map value");
        Check.equal(255, Vp9CompressedHeader.remap(19, 1), "last regularly spaced value");
        Check.equal(127, Vp9CompressedHeader.remap(20, 128), "start of the tail map");
        Check.equal(9, Vp9CompressedHeader.remap(26, 1), "first omitted tail value");
        Check.equal(248, Vp9CompressedHeader.remap(0, 255), "upper endpoint reflected");
        Check.equal(254, Vp9CompressedHeader.remap(254, 1), "terminal duplicated entry");
    }

    /** Checks the independent DC and AC tables at each depth and the clipped index boundaries.
     * 깊이별 독립 DC·AC 표와 범위로 제한한 양자화 번호를 확인한다. */
    public void testQuantizerTablesForEveryBitDepth() {
        int[] depths = { 8, 10, 12 };
        int[][] midpoints = { { 138, 173 }, { 550, 688 }, { 2199, 2750 } };
        int[][] endpoints = { { 1336, 1828 }, { 5347, 7312 }, { 21387, 29247 } };
        // 같은 번호라도 깊이·변환 성분마다 다른 규격 값을 읽는지 확인한다.
        for (int i = 0; i < depths.length; i++) {
            int depth = depths[i];
            // DC와 AC를 각각 세 지점에서 비교한다.
            for (int component = 0; component < 2; component++) {
                Check.equal(4, Vp9Quantizers.get(depth, component, -1), "clipped lower index");
                Check.equal(midpoints[i][component], Vp9Quantizers.get(depth, component, 127), "interior quantizer");
                Check.equal(endpoints[i][component], Vp9Quantizers.get(depth, component, 256), "clipped upper index");
            }
        }
    }

    /** Checks signed motion-vector differences at both coded precisions.
     * 두 부호화 정밀도에서 부호 있는 움직임 벡터 차이를 확인한다.
     * @throws Exception for invalid or truncated test partitions / 시험 파티션이 잘못되었거나 잘렸으면
     */
    public void testMotionVectorDifferences() throws Exception {
        byte[] probs = Vp9DefaultProbabilities.newContext();
        // 등급 0의 음수 행 -6과 등급 2의 양수 열 +51을 기본 확률로 부호화한 데이터다.
        byte[] code = { 0x75, 0x29, 0x12, (byte) 0x80 };
        Vp9BoolDecoder input = new Vp9BoolDecoder(code, 0, code.length);
        Vp9MotionVector vector = Vp9MotionVector.read(input, probs, new Vp9MotionVector(3, -7), true);
        Check.equal(-3, vector.row, "negative eighth-precision row delta");
        Check.equal(44, vector.column, "positive class-2 column delta");
        input.finish();

        // 큰 기준 벡터는 고정밀 플래그가 켜져 있어도 1/4 표본만 읽는다.
        code = new byte[] { 0x19, (byte) 0x90 };
        input = new Vp9BoolDecoder(code, 0, code.length);
        vector = Vp9MotionVector.read(input, probs, new Vp9MotionVector(64, -12), true);
        Check.equal(64, vector.row, "no vertical delta");
        Check.equal(-2, vector.column, "omitted precision bit is one");
        input.finish();

        input = new Vp9BoolDecoder(new byte[2], 0, 2);
        Check.isTrue(Vp9MotionVector.read(input, probs, Vp9MotionVector.ZERO, false) == Vp9MotionVector.ZERO, "zero joint");
        input.finish();
        try {
            Vp9MotionVector.read(new Vp9BoolDecoder(code, 0, code.length), probs, new Vp9MotionVector(0, 16380), false);
            throw new AssertionError("out-of-bounds motion vector accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "invalid motion-vector magnitude");
        }
    }

    /** Checks all four filters, border extension, chroma scaling and two-reference rounding. / 네 필터, 경계 확장, 색차 배율과 두 참조의 반올림을 확인한다.
     * @throws Exception when the scale check reports a failure / 배율 검증이 실패하면
     */
    public void testInterPredictionKernel() throws Exception {
        short[] source = new short[30];
        for (int i = 0; i < source.length; i++) { // 표본 차이가 불규칙한 6×5 참조 평면을 만든다.
            int x = i % 6;
            int y = i / 6;
            source[i] = (short) ((31 * x + 47 * y + 9 * x * y) & 255);
        }
        int[][] expected = {
            { 63, 86, 132, 133, 213, 210 }, { 72, 112, 142, 118, 150, 154 },
            { 61, 79, 127, 133, 219, 216 }, { 68, 104, 139, 126, 171, 183 }
        };
        Vp9InterPredictor predictor = new Vp9InterPredictor(8);
        for (int filter = 0; filter < expected.length; filter++) { // 독립적으로 계산한 2차원 필터 결과와 비교한다.
            short[] output = new short[6];
            predictor.write(source, 6, 6, 5, 20, 8, 16, 16, 3, 2, filter, output, 0, 3, false);
            for (int i = 0; i < output.length; i++) { // 분수 위치의 모든 표본을 비교한다.
                Check.equal(expected[filter][i], output[i], "filter " + filter + " output " + i);
            }
        }
        short[] output = { 9, 9, 9 };
        predictor.write(source, 6, 6, 5, 80, -32, 16, 16, 2, 1, 0, output, 1, 3, true);
        Check.isTrue(Arrays.equals(new short[] { 9, 82, 82 }, output), "reference clipping and rounded averaging");
        int scale = Vp9InterPredictor.scale(64, 48);
        Check.equal(12288, scale, "luma reference scale");
        Check.equal(12, Vp9InterPredictor.step(scale), "scaled 1/16 step");
        Check.equal(55, Vp9InterPredictor.start(5, 0, 1, 8, -3, 0, scale), "luma fractional origin");
        Check.equal(53, Vp9InterPredictor.start(5, 0, 1, 8, -3, 1, scale), "chroma uses the luma fraction");
        Check.equal(-192, Vp9InterPredictor.start(0, 0, 1, 8, -1000, 0, 16384), "motion vector clipped before scaling");
        try {
            Vp9InterPredictor.scale(64, 129);
            throw new AssertionError("invalid reference scale accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "reference scale ratio");
        }
    }

    /** Checks reference and filter decision contexts and compound reference order. / 참조와 필터의 선택 문맥 및 복합 참조 순서를 확인한다.
     * @throws Exception if the reference flags cannot be decoded / 참조 플래그를 해독할 수 없으면
     */
    public void testInterReferenceContexts() throws Exception {
        Vp9BlockMode intra = block(0, 0);
        Vp9BlockMode last = block(1, 0);
        Vp9BlockMode golden = block(2, 0);
        Vp9BlockMode alt = block(3, 0);
        Vp9BlockMode lastAlt = block(1, 3);
        Vp9BlockMode goldAlt = block(2, 3);
        Check.equal(2, Vp9InterReferences.lastContext(intra, null), "LAST context at the first inter boundary");
        Check.equal(4, Vp9InterReferences.lastContext(last, lastAlt), "single and compound both use LAST");
        Check.equal(1, Vp9InterReferences.lastContext(golden, lastAlt), "only the compound neighbor uses LAST");
        Check.equal(3, Vp9InterReferences.goldenContext(last, intra), "intra and LAST select context 3");
        Check.equal(2, Vp9InterReferences.goldenContext(last, null), "LAST alone selects context 2");
        Check.equal(4, Vp9InterReferences.goldenContext(golden, last), "GOLDEN alongside LAST");
        Check.equal(4, Vp9InterReferences.goldenContext(golden, goldAlt), "GOLDEN in a single and compound pair");
        Check.equal(2, Vp9InterReferences.goldenContext(lastAlt, goldAlt), "two different compound pairs");

        byte[] data = fixture();
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 30).getTracks().get(0);
        Vp9FrameHeader header = header(payload(data, track, 0), new Vp9FrameHeader.Size[8]);
        header.signBias[2] = true;
        Vp9InterReferences compound = new Vp9InterReferences(header, 1);
        Check.equal(1, compound.compoundModeContext(last, alt), "only one neighbor uses fixed reference");
        Check.equal(3, compound.compoundModeContext(lastAlt, intra), "intra and compound selector");
        Check.equal(4, compound.compoundReferenceContext(last, alt), "fixed and first variable reference");
        Check.equal(0, compound.compoundReferenceContext(golden, goldAlt), "both use the second variable reference");
        Check.equal(2, compound.compoundReferenceContext(lastAlt, goldAlt), "different compound reference pairs");
        Vp9BlockMode current = block(1, 0);
        compound.read(tileSyntax(0, false), current, null, null);
        Check.equal(Vp9BlockMode.LAST, current.first, "backward slot is the first variable reference");
        Check.equal(Vp9BlockMode.ALTREF, current.second, "forward slot is the fixed reference");
        Check.equal(Vp9BlockMode.ZERO_MV, tileSyntax(0, false).interMode(2), "first inter mode tree branch");
        Check.equal(0, tileSyntax(0, false).interpolation(intra, golden), "first interpolation tree branch");
        Check.isTrue(!tileSyntax(0, false).isInter(alt, golden), "zero chooses intra with two inter neighbors");
    }

    /** Creates a neighbor with specific reference names for a context test. / 문맥 시험에 쓸 참조 이름으로 이웃 블록을 만든다.
     * @param first first reference, or 0 for intra / 첫 참조 또는 인트라의 경우 0
     * @param second second reference or 0 / 둘째 참조 또는 0
     * @return representative mode / 해당 모드
     */
    private static Vp9BlockMode block(int first, int second) {
        Vp9BlockMode mode = new Vp9BlockMode(false, 0, 8, 8, first != 0);
        mode.first = first;
        mode.second = second;
        return mode;
    }

    /** Reads a full intra mode for the unsegmented-block tests. / 비분할 세그먼트 시험에서 인트라 모드 전체를 읽는다.
     * @param syntax tile reader / 타일 판독기
     * @param width coded block width / 부호화 블록 너비
     * @param height coded block height / 부호화 블록 높이
     * @param tx transform selection mode / 변환 선택 모드
     * @param above upper block or null / 위 블록 또는 null
     * @param left left block or null / 왼쪽 블록 또는 null
     * @return decoded intra mode / 복호한 인트라 모드
     * @throws MediaException if the flags or modes are truncated / 플래그나 모드가 잘렸으면
     */
    private static Vp9BlockMode intraBlock(Vp9TileSyntax syntax, int width, int height, int tx, Vp9BlockMode above, Vp9BlockMode left)
            throws MediaException {
        Vp9BlockMode mode = Vp9BlockMode.readFlags(syntax, width, height, tx, above, left, false, Vp9Segments.UNSET);
        mode.readIntra(syntax, width, height, above, left);
        return mode;
    }

    /** Verifies generated values at group boundaries and independent mutable contexts.
     * 생성한 그룹의 경계 값과 독립적으로 수정할 수 있는 문맥을 확인한다.
     */
    public void testDefaultProbabilities() {
        byte[] context = Vp9DefaultProbabilities.newContext();
        Check.equal(1895, context.length, "stored compressed-header and chroma probabilities");
        Check.equal(1805, Vp9CompressedHeader.CHROMA_MODE, "chroma begins after all coded probability entries");
        Check.equal(120, context[Vp9CompressedHeader.CHROMA_MODE] & 255, "adaptive chroma default");
        Check.equal(100, context[Vp9CompressedHeader.TRANSFORM] & 255, "first 8x8 transform probability");
        Check.equal(195, context[Vp9CompressedHeader.COEFFICIENT] & 255, "first 4x4 coefficient probability");
        Check.equal(31, context[Vp9CompressedHeader.COEFFICIENT + 9] & 255, "unused coefficient contexts removed");
        Check.equal(192, context[Vp9CompressedHeader.SKIP] & 255, "first skip context");
        Check.equal(222, context[Vp9CompressedHeader.PARTITION + 36] & 255, "inter-frame 64x64 context");
        Check.equal(174, Vp9DefaultProbabilities.keyPartition(12, 0), "key-frame 64x64 context");
        Check.equal(92, Vp9DefaultProbabilities.keyLuma(0, 1, 0), "key luma context with left V");
        Check.equal(144, Vp9DefaultProbabilities.chroma(true, 0, 0), "key chroma with DC luma");
        Check.equal(120, Vp9DefaultProbabilities.chroma(false, 0, 0), "inter chroma with DC luma");
        context[0] = 0;
        Check.equal(100, Vp9DefaultProbabilities.newContext()[0] & 255, "context mutation is local");
    }

    /** Checks partition contexts, cropped edge choices and the intra mode tree.
     * 분할 문맥, 화면 끝에서의 분할 선택과 인트라 모드 트리를 확인한다.
     * @throws Exception on a malformed tile / 타일이 잘못되었으면
     */
    public void testTileModeTrees() throws Exception {
        Check.equal(Vp9TileSyntax.Partition.SPLIT, tileSyntax(100, true).partition(12, true, true),
                "key-frame root using fixed probabilities");
        Check.equal(Vp9TileSyntax.Partition.NONE, tileSyntax(100, false).partition(12, true, true),
                "inter-frame root using the current context");
        Check.equal(Vp9TileSyntax.Partition.HORIZONTAL, tileSyntax(0, true).partition(12, false, true), "bottom edge");
        Check.equal(Vp9TileSyntax.Partition.VERTICAL, tileSyntax(0, true).partition(12, true, false), "right edge");
        Check.equal(Vp9TileSyntax.Partition.SPLIT, tileSyntax(0, true).partition(12, false, false), "bottom-right corner");
        Check.equal(0, tileSyntax(0, true).lumaMode(0, 0, 0), "key DC luma mode");
        Check.equal(9, tileSyntax(70, true).lumaMode(0, 0, 0), "key true-motion luma mode");
        Check.equal(0, tileSyntax(0, false).lumaMode(0, 0, 3), "inter frame's intra DC luma mode");
        Check.equal(9, tileSyntax(74, true).chromaMode(0), "true-motion chroma after DC luma");
    }

    /** Checks the partition walker over the right, bottom and corner superblocks.
     * 오른쪽, 아래쪽과 모서리 슈퍼블록의 분할 순회를 확인한다.
     * @throws Exception on a malformed tile / 타일이 잘못되었으면
     */
    public void testTilePartitionWalk() throws Exception {
        Vp9TilePartitions walker = new Vp9TilePartitions(72, 72);
        final Vp9TileSyntax syntax = tileSyntax(0, true);
        final List<String> blocks = new ArrayList<String>();
        walker.walk(0, 9, 0, 9, syntax, new Vp9TilePartitions.BlockReader() {
            public void readBlock(int row, int column, int width, int height) throws MediaException {
                blocks.add(row + ":" + column + ":" + width + ":" + height);
                Check.equal(0, syntax.lumaMode(0, 0, 0), "reads mode before the next partition");
            }
        });
        Check.equal(Arrays.asList("0:0:64:64", "0:8:32:64", "8:0:64:32", "8:8:8:8"), blocks, "decoded edge leaf order");
    }

    /** Checks intra skip, transform selection and subblock mode placement.
     * 인트라 스킵, 변환 선택과 서브블록 모드 배치를 확인한다.
     * @throws Exception if the block data is malformed / 블록 데이터가 잘못되었으면
     */
    public void testUnsegmentedIntraBlock() throws Exception {
        Vp9BlockMode fixed = intraBlock(tileSyntax(0, true), 16, 8, 3, null, null);
        Check.isFalse(fixed.skip, "residual is present");
        Check.equal(1, fixed.transform, "rectangular block limits the transform to 8x8");
        Check.isTrue(Arrays.equals(new int[] { 0, 0, 0, 0 }, fixed.luma), "DC mode for the whole block");
        Vp9BlockMode selected = intraBlock(tileSyntax(0, true), 32, 32, 4, fixed, null);
        Check.equal(0, selected.transform, "selects a 4x4 transform with an available neighbor");
        Vp9BlockMode split = intraBlock(tileSyntax(0, true), 4, 8, 4, fixed, selected);
        Check.equal(0, split.transform, "a sub-8x8 block has implicit 4x4 transforms");
        Check.isTrue(Arrays.equals(new int[] { 0, 0, 0, 0 }, split.luma), "reads subblock luma");
        Check.equal(0, split.chroma, "subblock chroma is based on the final luma mode");
        Vp9BlockMode skipped = intraBlock(tileSyntax(127, true), 8, 8, 0, null, null);
        Check.isTrue(skipped.skip, "skip with an explicit one bit");
    }

    /** Covers coefficient token leaves, sign and category extra bits.
     * 계수 토큰 잎, 부호와 분류 추가 비트를 확인한다.
     * @throws Exception if the arithmetic symbol cannot be read / 산술 심볼을 읽을 수 없으면
     */
    public void testCoefficientTokens() throws Exception {
        Check.equal(Vp9CoefficientToken.END, coefficient(0, true), "end of block");
        Check.equal(0, coefficient(0, false), "without the end marker the same stream yields zero");
        Check.equal(0, coefficient(0x4000, true), "zero coefficient");
        Check.equal(1, coefficient(0x6000, true), "unit coefficient");
        Check.equal(-1, coefficient(0x6800, true), "signed unit coefficient");
        Check.equal(-2, coefficient(0x7400, true), "Pareto magnitude and sign");
        Check.equal(-5, coefficient(0x7e00, true), "category one");
        Check.equal(7, coefficient(0x7f00, true), "category two");
        Check.equal(29, coefficient(0x7fff, true), "category four with extra bits");
        Check.equal(5, Vp9CoefficientToken.energy(-29), "context energy ignores sign");
        Check.equal(6, Vp9DefaultProbabilities.pareto(2, 0), "even-probability Pareto interpolation");
    }

    /** Verifies scan placement, zero-run continuation and the end position.
     * 주사에 따른 위치, 0 계수 뒤의 토큰 계속 읽기와 종료 위치를 검증한다.
     * @throws Exception on damaged syntax / 구문이 손상되었으면
     */
    public void testTransformCoefficients() throws Exception {
        byte[] probabilities = new byte[Vp9CompressedHeader.PROBABILITIES];
        Arrays.fill(probabilities, (byte) 128);
        byte[] coded = { 0x50, 0, 0, 0, 0 };
        Vp9TransformCoefficients row = Vp9TransformCoefficients.read(new Vp9BoolDecoder(coded, 0, coded.length),
                probabilities, 0, Vp9TransformCoefficients.Type.ADST_DCT, false, false, 0, 8);
        Vp9TransformCoefficients column = Vp9TransformCoefficients.read(new Vp9BoolDecoder(coded, 0, coded.length),
                probabilities, 0, Vp9TransformCoefficients.Type.DCT_ADST, false, false, 0, 8);
        Check.equal(2, row.end, "reads zero then one before EOB");
        Check.equal(0, row.samples[0], "zero DC coefficient");
        Check.equal(1, row.samples[1], "second row scan position");
        Check.equal(1, column.samples[4], "second column scan position");
        Check.equal(0, column.samples[1], "column scan avoids the row position");
        Check.equal(1023, Vp9TransformCoefficients.scan(3, Vp9TransformCoefficients.Type.DCT_DCT, 1023),
                "last position of 32x32 scan");
        // 색차와 32×32에서 방향 주사를 요구해도 기본 주사가 적용된다.
        Vp9TransformCoefficients color = Vp9TransformCoefficients.read(new Vp9BoolDecoder(coded, 0, coded.length),
                probabilities, 1, Vp9TransformCoefficients.Type.ADST_DCT, true, true, 2, 8);
        Check.equal(1, color.samples[8], "second default 8x8 scan position");
    }

    /** Checks missing intra neighbors and full-width TrueMotion clipping at the highest bit depth.
     * 가장 깊은 표본에서 인트라 이웃이 없는 경우와 TrueMotion의 최대 범위 제한을 확인한다. */
    public void testTwelveBitIntraPredictionBoundaries() {
        short[] samples = new short[64];
        int[] dc = Vp9IntraPredictor.predict(samples, 8, 8, 8, 0, 0, 4, 0, false, true, 12);
        int[] vertical = Vp9IntraPredictor.predict(samples, 8, 8, 8, 0, 0, 4, 1, false, true, 12);
        int[] horizontal = Vp9IntraPredictor.predict(samples, 8, 8, 8, 0, 0, 4, 2, false, true, 12);
        Check.equal(2048, dc[0], "DC midpoint at two unavailable borders");
        Check.equal(2047, vertical[0], "unavailable upper sample");
        Check.equal(2049, horizontal[0], "unavailable left sample");
        // 왼쪽 위 모서리는 0으로 두고 위·왼쪽 경계의 나머지를 최대값으로 채운다.
        for (int i = 4; i < 8; i++) {
            samples[3 * 8 + i] = 4095;
            samples[8 * i + 3] = 4095;
        }
        int[] trueMotion = Vp9IntraPredictor.predict(samples, 8, 8, 8, 4, 4, 4, 9, true, false, 12);
        Check.equal(4095, trueMotion[0], "TrueMotion clips to the 12-bit maximum");
    }

    /** Reconstructs the lossless and unfiltered lossy keys at both Profile 2 depths.
     * 두 Profile 2 깊이에서 무손실 키와 경계 필터를 끈 손실 키를 복원한다.
     * @throws Exception if a reference differs or the stream is invalid / 참조가 다르거나 스트림이 잘못되었으면 */
    public void testProfileTwoKeyFrameSamples() throws Exception {
        compareProfileTwoKeys("vp9-profile2-lossless-10", 10, true, false);
        compareProfileTwoKeys("vp9-profile2-lossless-12", 12, true, false);
        compareProfileTwoKeys("vp9-profile2-10", 10, false, true);
        compareProfileTwoKeys("vp9-profile2-12", 12, false, true);
    }

    /** Compares luma and chroma at filtered high-bit-depth edges, including partial superblocks.
     * 부분 슈퍼블록을 포함한 고비트 깊이의 필터 경계에서 휘도와 색차 평면을 비교한다.
     * @throws Exception if a reference differs or the stream is invalid / 참조가 다르거나 스트림이 잘못되었으면 */
    public void testProfileTwoFilteredIntraFrames() throws Exception {
        compareProfileTwoKeys("vp9-profile2-filtered-10", 10, false, false);
        compareProfileTwoKeys("vp9-profile2-filtered-12", 12, false, false);
    }

    /** Compares every key packet in a Profile 2 fixture with libvpx's little-endian samples.
     * Profile 2 자료의 모든 키 패킷을 libvpx의 리틀 엔디언 표본과 대조한다.
     * @param name fixture base name / 자료 기본 이름
     * @param depth sample bit depth / 표본 비트 깊이
     * @param lossless whether the fixture uses the reversible transform / 가역 변환 자료인지 여부
     * @param clearFilter whether to compare with a reference decoded without the loop filter / 경계 필터를 끈 기준과 대조하는지 여부
     * @throws Exception on a reference or decoding failure / 참조 또는 복호 실패 시 */
    private static void compareProfileTwoKeys(String name, int depth, boolean lossless, boolean clearFilter) throws Exception {
        byte[] data = fixture(name + ".webm");
        byte[] reference = fixture(name + (clearFilter ? "-unfiltered-keys" : "") + ".yuv.gz");
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 8).getTracks().get(0);
        int offset = 0;
        // 프레임 사이 참조 없이 복원할 수 있는 키 화면만 선택한다.
        for (int i = 0; i < track.getFrameCount(); i++) {
            if (!track.isKeyFrame(i)) {
                continue;
            }
            byte[] bytes = payload(data, track, i);
            if (clearFilter) {
                // 두 고정 자료에서 비트 74~79가 필터 강도다. 기준 자료에도 같은 변경을 적용했다.
                bytes[9] &= (byte) 0xc0;
            }
            Vp9FrameHeader header = header(bytes, new Vp9FrameHeader.Size[8]);
            Check.equal(depth, header.size.color.depth, "fixture depth");
            Check.equal(lossless, header.lossless, "reconstruction branch");
            Vp9CompressedHeader compressed = Vp9CompressedHeader.parse(bytes, header, Vp9DefaultProbabilities.newContext());
            Vp9Picture decoded = Vp9Picture.decode(bytes, header, compressed);
            offset = checkPlanes(decoded, reference, offset, i);
            // 필터 기준 자료는 경계 필터가 실제로 어느 한 평면 이상의 표본을 바꿨는지도 확인한다.
            if (lossless || clearFilter) {
                Check.equal(0, header.filterLevel, "unfiltered comparison");
            } else {
                Check.isTrue(header.filterLevel != 0, "fixture enables the loop filter");
                header.filterLevel = 0;
                Vp9Picture unfiltered = Vp9Picture.decode(bytes, header, compressed);
                Check.isTrue(!Arrays.deepEquals(unfiltered.samples, decoded.samples), "filter changes reconstructed samples");
            }
        }
        Check.equal(reference.length, offset, "all key picture samples compared");
    }

    /** Reads both complete libvpx key-frame tiles through their final arithmetic padding.
     * libvpx 키 프레임 타일 두 개를 마지막 산술 패딩까지 읽는다.
     * @throws Exception if the tile cannot be decoded / 타일을 해독할 수 없으면
     */
    public void testCompleteKeyTileSyntax() throws Exception {
        byte[] data = fixture();
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 30).getTracks().get(0);
        int[] keys = { 0, 15 };
        for (int index : keys) { // 두 임의 접근 지점에서 각 타일을 독립 복호한다.
            byte[] packet = payload(data, track, index);
            Vp9FrameHeader frame = header(packet, new Vp9FrameHeader.Size[8]);
            Vp9CompressedHeader compressed = Vp9CompressedHeader.parse(packet, frame, Vp9DefaultProbabilities.newContext());
            final int[] seen = new int[4];
            Vp9VideoTile.decode(packet, frame, compressed, new Vp9VideoTile.TransformReceiver() {
                public void predictInter(int row, int column, int width, int height, Vp9BlockMode mode) {
                    throw new AssertionError("intra fixture contains an inter block");
                }

                public void transform(int plane, int x, int y, int size, int prediction, boolean leftAvailable, boolean notOnRight,
                        Vp9TransformCoefficients.Type type, int segment,
                        Vp9TransformCoefficients residual) {
                    seen[plane]++;
                    if (residual != null && residual.end > 0) {
                        seen[3]++;
                    }
                }
            }, null, null, null);
            Check.isTrue(seen[0] > 0 && seen[1] > 0 && seen[2] > 0, "all planes have transforms");
            Check.isTrue(seen[3] > 0, "key frame has nonzero residuals");
            frame.tileEnds[0] = frame.tileStarts[0] + 1;
            try {
                Vp9VideoTile.decode(packet, frame, compressed, new Vp9VideoTile.TransformReceiver() {
                    public void predictInter(int row, int column, int width, int height, Vp9BlockMode mode) {
                        throw new AssertionError("intra fixture contains an inter block");
                    }

                    public void transform(int plane, int x, int y, int size, int prediction, boolean leftAvailable, boolean notOnRight,
                            Vp9TransformCoefficients.Type type, int segment,
                            Vp9TransformCoefficients residual) {
                    }
                }, null, null, null);
                throw new AssertionError("truncated tile accepted");
            } catch (MediaException error) {
                Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "truncated coefficient data");
            }
        }
    }

    /** Compares reconstructed lossless intra samples with libvpx's three planes.
     * 무손실 인트라 복원 표본을 libvpx의 세 평면과 비교한다.
     * @throws Exception if the samples differ / 표본이 다르면
     */
    public void testLosslessIntraPixels() throws Exception {
        checkIntraPixels(fixture("vp9-lossless.webm"), fixture("vp9-lossless.yuv"), new int[] { 0, 1 }, true, false);
    }

    /** Compares unfiltered lossy intra samples with libvpx. / 필터를 끈 손실 인트라 표본을 libvpx와 비교한다.
     * @throws Exception if reconstruction differs / 화면 복원 결과가 다르면
     */
    public void testLossyIntraPixels() throws Exception {
        checkIntraPixels(fixture("vp9-unfiltered-keys.webm"), fixture("vp9-unfiltered-keys.yuv"), new int[] { 0, 1 }, false, false);
    }

    /** Compares deblocked key frames against libvpx's normal decoder output. / 경계 필터를 적용한 키 프레임을 libvpx의 정상 출력과 비교한다.
     * @throws Exception if deblocking or reconstruction differs / 경계 필터 또는 화면 복원 결과가 다르면
     */
    public void testFilteredIntraPixels() throws Exception {
        byte[] filtered = fixture("vp9-intra-filtered.yuv");
        Check.isTrue(!Arrays.equals(filtered, fixture("vp9-unfiltered-keys.yuv")), "deblocking changes decoded samples");
        checkIntraPixels(fixture(), filtered, new int[] { 0, 15 }, false, true);
        checkIntraPixels(fixture("vp9-filter-odd-grid.webm"), fixture("vp9-filter-odd-grid.yuv"), new int[] { 0, 1 }, false, true);
    }

    /** Compares inter frame sequences and reference updates with libvpx. / 인터 프레임 시퀀스와 참조 갱신 결과를 libvpx와 비교한다.
     * @throws Exception if reconstructed samples differ / 복원 표본이 다르면
     */
    public void testInterFramePixels() throws Exception {
        checkInterPixels("vp9-seek", false);
    }

    /** Compares a stream with hidden alternate reference pictures and coded superframes. / 숨은 대체 참조와 슈퍼프레임을 포함한 스트림을 대조한다.
     * @throws Exception if reconstructed samples differ / 복원 표본이 다르면
     */
    public void testHiddenInterFramePixels() throws Exception {
        checkInterPixels("vp9-hidden", true);
    }

    /** Compares a two-column picture across the tile boundary with libvpx. / 두 열로 구성된 화면의 타일 경계를 libvpx와 비교한다.
     * @throws Exception if a tile or its reconstructed samples differ / 타일 또는 복원 표본이 다르면
     */
    public void testMultiTilePixels() throws Exception {
        byte[] data = fixture("vp9-multitile.webm");
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 4).getTracks().get(0);
        byte[] key = payload(data, track, 0);
        Vp9FrameHeader first = header(key, new Vp9FrameHeader.Size[8]);
        Check.equal(1, first.tileColumns, "stream uses two tile columns");
        Check.equal(2, first.tileStarts.length, "each tile has its own arithmetic partition");
        checkInterPixels("vp9-multitile", false);
        key[first.compressedEnd] = (byte) 255;
        rejected(key, MediaException.Kind.CORRUPT);
    }

    /** Compares two tile rows with independent libvpx output. / 타일 행 두 개를 libvpx 출력과 비교한다.
     * @throws Exception if the coded tile or samples differ / 부호화 타일 또는 표본이 다르면
     */
    public void testMultiTileRows() throws Exception {
        byte[] data = fixture("vp9-tile-rows.webm");
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 1).getTracks().get(0);
        byte[] packet = payload(data, track, 0);
        Vp9FrameHeader first = header(packet, new Vp9FrameHeader.Size[8]);
        Check.equal(1, first.tileRows, "stream uses two coded tile rows");
        Check.equal(0, first.tileColumns, "stream uses a single column");
        byte[] reference = new byte[64 * 128 * 3 / 2];
        Arrays.fill(reference, (byte) 128);
        Vp9VideoFrames decoder = new Vp9VideoFrames(DecodeLimits.DEFAULT);
        Check.equal(reference.length, checkPlanes(decoder.decodePlanes(packet), reference, 0, 0), "decoded two rows of neutral-gray samples");
    }

    /** Compares segment-map persistence and temporal prediction with libvpx. / 세그먼트 맵 유지와 시간 예측을 libvpx와 비교한다.
     * @throws Exception if the segmented pictures differ / 세그먼트 화면이 다르면
     */
    public void testSegmentedPixels() throws Exception {
        checkSegmentHeaders("vp9-segments-1", false);
        checkSegmentHeaders("vp9-segments-3", true);
        checkInterPixels("vp9-segments-1", false);
        checkInterPixels("vp9-segments-3", false);
    }

    /** Compares a stream that uses backward probability adaptation across frames. / 프레임 간 후방 확률 적응이 있는 스트림을 대조한다.
     * @throws Exception if the probabilities or reconstructed samples differ / 확률 또는 복원 표본이 다르면
     */
    public void testAdaptiveFramePixels() throws Exception {
        byte[] data = fixture("vp9-adaptive.webm");
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 20).getTracks().get(0);
        Vp9FrameHeader first = header(payload(data, track, 0), new Vp9FrameHeader.Size[8]);
        Check.isTrue(!first.parallelContext && first.refreshContext, "the bitstream refreshes adaptive probability contexts");
        checkInterPixels("vp9-adaptive", false);
    }

    /** Verifies the fixture actually exercises segmentation and its expected map-update mode. / 시험 스트림이 세그먼트와 예상 맵 갱신 방식을 사용하는지 확인한다.
     * @param name fixture basename / 시험 자료의 기본 파일명
     * @param temporal true for a stream with temporal prediction / 시간 예측을 쓰는 스트림이면 true
     * @throws Exception if the headers do not parse / 헤더를 읽을 수 없으면
     */
    private static void checkSegmentHeaders(String name, boolean temporal) throws Exception {
        byte[] data = fixture(name + ".webm");
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 10).getTracks().get(0);
        Vp9FrameHeader.Size[] slots = new Vp9FrameHeader.Size[8];
        Vp9FrameHeader previous = null;
        boolean reusedMap = false;
        boolean predictedMap = false;
        boolean adjusted = false;
        for (int i = 0; i < track.getFrameCount(); i++) { // 각 프레임의 갱신 플래그와 실제 양자화 조정을 확인한다.
            byte[] packet = payload(data, track, i);
            Vp9FrameHeader next = Vp9FrameHeader.parse(packet, 0, packet.length, slots, DecodeLimits.DEFAULT, previous);
            reusedMap |= next.segments.enabled && !next.segments.update;
            predictedMap |= next.segments.temporal;
            for (int id = 0; id < Vp9Segments.COUNT; id++) { // 한 세그먼트라도 기본 양자화가 달라지는지 확인한다.
                adjusted |= next.segments.adjust(id, Vp9Segments.QUANTIZER, next.baseQuantizer, 255) != next.baseQuantizer;
            }
            next.refreshReferences(slots);
            previous = next;
        }
        Check.isTrue(adjusted, "a segment changes the quantizer");
        Check.isTrue(temporal ? predictedMap : reusedMap, "expected segment map behavior");
    }

    /** Displays an existing reference without changing the decoder's motion history. / 움직임 이력을 바꾸지 않고 기존 참조를 표시한다.
     * @throws Exception if the reference is missing or if the following frame changes / 참조가 없거나 이후 화면이 바뀌면
     */
    public void testShowExistingPicture() throws Exception {
        byte[] data = fixture();
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 30).getTracks().get(0);
        Vp9VideoFrames decoder = new Vp9VideoFrames(DecodeLimits.DEFAULT);
        Vp9Picture key = decoder.decodePlanes(payload(data, track, 0));
        Check.isTrue(key == decoder.decodePlanes(new byte[] { (byte) 0x8d }), "show existing resolves a key-updated reference slot");
        byte[] expected = fixture("vp9-seek.yuv.gz");
        int offset = checkPlanes(key, expected, 0, 0);
        checkPlanes(decoder.decodePlanes(payload(data, track, 1)), expected, offset, 1);
    }

    /** Rejects a corrupt compressed inter packet and decodes the next independent key interval. / 손상된 압축 인터 패킷을 거부하고 다음 독립 키 구간을 복호한다.
     * @throws Exception if decoding or its recovery differs / 복호 또는 복구 결과가 다르면
     */
    public void testCorruptInterFrameAndNewKey() throws Exception {
        byte[] data = fixture();
        byte[] samples = fixture("vp9-seek.yuv.gz");
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 30).getTracks().get(0);
        Vp9FrameHeader.Size[] slots = new Vp9FrameHeader.Size[8];
        byte[] first = payload(data, track, 0);
        header(first, slots).refreshReferences(slots);
        Vp9VideoFrames decoder = new Vp9VideoFrames(DecodeLimits.DEFAULT);
        decoder.decodePlanes(first);
        byte[] inter = payload(data, track, 1);
        Vp9FrameHeader damaged = header(inter, slots);
        inter[damaged.tileStarts[0]] |= (byte) 128;
        try {
            decoder.decodePlanes(inter);
            throw new AssertionError("invalid inter tile accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "invalid inter tile marker");
        }
        Vp9VideoFrames seek = new Vp9VideoFrames(DecodeLimits.DEFAULT);
        int offset = 15 * 64 * 48 * 3 / 2;
        int next = checkPlanes(seek.decodePlanes(payload(data, track, 15)), samples, offset, 15);
        checkPlanes(seek.decodePlanes(payload(data, track, 16)), samples, next, 16);
    }

    /** Compares high-bit-depth streams with and without hidden alternate references.
     * 숨은 대체 참조가 있는 경우와 없는 경우의 고비트 깊이 스트림을 비교한다.
     * @throws Exception on invalid compressed data or a sample mismatch / 압축 자료가 잘못되었거나 표본이 다르면 */
    public void testProfileTwoInterAndHiddenReferences() throws Exception {
        checkInterPixels("vp9-profile2-10", false, 10);
        checkInterPixels("vp9-profile2-12", false, 12);
        checkInterPixels("vp9-profile2-hidden-10", true, 10);
        checkInterPixels("vp9-profile2-hidden-12", true, 12);
    }

    /** Compares the Profile 0 decoder with libvpx's display pictures. / Profile 0 복호기와 libvpx의 표시 화면을 비교한다.
     * @param name fixture basename / 시험 자료의 기본 파일명
     * @param hidden true if the fixture must contain a coded superframe / 슈퍼프레임이 있는 시험 자료이면 true
     * @throws Exception if reconstructed samples differ / 복원 표본이 다르면
     */
    private static void checkInterPixels(String name, boolean hidden) throws Exception {
        checkInterPixels(name, hidden, 8);
    }

    /** Compares a coded sequence in its native sample precision. / 부호화 시퀀스를 원래 표본 정밀도로 비교한다.
     * @param name fixture basename / 시험 자료의 기본 파일명
     * @param hidden whether the fixture contains hidden superframe members / 슈퍼프레임에 숨은 화면이 있는지 여부
     * @param depth expected bit depth / 기대 비트 깊이
     * @throws Exception if reconstructed samples differ / 복원 표본이 다르면 */
    private static void checkInterPixels(String name, boolean hidden, int depth) throws Exception {
        byte[] data = fixture(name + ".webm");
        byte[] expected = fixture(name + ".yuv.gz");
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 80).getTracks().get(0);
        Vp9VideoFrames decoder = new Vp9VideoFrames(DecodeLimits.DEFAULT);
        Vp9VideoFrames.Inspector inspector = depth == 8 ? new Vp9VideoFrames.Inspector(DecodeLimits.DEFAULT) : null;
        int superframes = 0;
        int offset = 0;
        boolean compound = false;
        boolean subblockMotion = false;
        boolean fractionalMotion = false;
        for (int i = 0; i < track.getFrameCount(); i++) { // 실제 순서로 프레임별 확률과 참조를 갱신한다.
            byte[] packet = payload(data, track, i);
            if (inspector != null) {
                inspector.inspect(packet, track.isKeyFrame(i));
            }
            if (Vp9Packet.parse(packet).count() > 1) {
                superframes++;
            }
            Vp9Picture decoded = decoder.decodePlanes(packet);
            if (decoded != null) {
                Check.equal(depth, decoded.size.color.depth, "decoded plane depth");
                offset = checkPlanes(decoded, expected, offset, i);
            }
            if (hidden) { // 숨은 참조 자료의 복합 및 서브블록 예측이 실제 표본 비교에 들어갔는지 확인한다.
                for (Vp9BlockMode mode : decoder.previousModes) {
                    if (mode.inter) {
                        compound |= mode.second != 0;
                        Vp9MotionVector a = mode.motion[0][0];
                        Vp9MotionVector b = mode.motion[0][3];
                        subblockMotion |= a.row != b.row || a.column != b.column;
                        fractionalMotion |= ((a.row | a.column | b.row | b.column) & 7) != 0;
                    }
                }
            }
        }
        Check.equal(hidden, superframes > 0, "expected superframe layout");
        if (hidden) {
            Check.isTrue(compound && subblockMotion && fractionalMotion, "the fixture predicts compound, fractional and subblock samples");
        }
        Check.equal(expected.length, offset, "all inter reference samples were compared");
    }

    /** Compares two independently reconstructed key frames in a WebM fixture. / WebM 시험 자료의 키 프레임 두 개를 독립 복호 결과와 비교한다.
     * @param data WebM data / WebM 데이터
     * @param expected contiguous expected YUV planes / 연속된 YUV 평면 예상 결과
     * @param keys indexes of the key packets to decode / 복호할 키 패킷의 번호
     * @param lossless whether the frames use reversible transforms / 프레임의 가역 변환 사용 여부
     * @param filtered whether the loop filter is active / 경계 필터의 사용 여부
     * @throws Exception if the samples differ / 표본이 다르면
     */
    private static void checkIntraPixels(byte[] data, byte[] expected, int[] keys, boolean lossless, boolean filtered) throws Exception {
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(data), 30).getTracks().get(0);
        int offset = 0;
        for (int i : keys) { // 키 프레임마다 새 확률과 경계로 화면을 복원한다.
            byte[] packet = payload(data, track, i);
            Vp9FrameHeader frame = header(packet, new Vp9FrameHeader.Size[8]);
            Check.isTrue(frame.lossless == lossless && frame.key && (frame.filterLevel > 0) == filtered, "expected key-frame coding");
            Vp9CompressedHeader compressed = Vp9CompressedHeader.parse(packet, frame, Vp9DefaultProbabilities.newContext());
            Vp9Picture decoded = Vp9Picture.decode(packet, frame, compressed);
            offset = checkPlanes(decoded, expected, offset, i);
        }
        Check.equal(expected.length, offset, "all reference samples were compared");
    }

    /** Compares the coded samples of a frame with contiguous reference planes. / 프레임의 부호화 표본을 연속 참조 평면으로 비교한다.
     * @param decoded reconstructed planes / 복원한 평면
     * @param expected raw reference frames / 원시 참조 프레임
     * @param offset start position in the reference / 참조의 시작 위치
     * @param frame unit number for diagnostics / 진단에 쓰는 프레임 번호
     * @return next reference position / 다음 참조 위치
     */
    private static int checkPlanes(Vp9Picture decoded, byte[] expected, int offset, int frame) {
        for (int plane = 0; plane < 3; plane++) { // 휘도와 색차 표본을 원본 순서로 대조한다.
            int width = plane == 0 ? decoded.size.width : (decoded.size.width + 1) / 2;
            int height = plane == 0 ? decoded.size.height : (decoded.size.height + 1) / 2;
            for (int y = 0; y < height; y++) { // 각 평면의 실제 높이까지만 비교한다.
                for (int x = 0; x < width; x++) { // 행 간격을 적용해 패딩 밖의 표본만 비교한다.
                    int actual = decoded.samples[plane][y * decoded.strides[plane] + x];
                    int reference = expected[offset++] & 255;
                    if (decoded.size.color.depth > 8) {
                        reference |= (expected[offset++] & 255) << 8;
                    }
                    if (reference != actual) {
                        Check.equal(reference, actual, "frame " + frame + ", plane " + plane + ", sample " + x + "," + y);
                    }
                }
            }
        }
        return offset;
    }

    /** Reads one coefficient after a specific arithmetic code prefix.
     * 지정한 산술 부호의 첫 두 바이트에서 계수 하나를 읽는다.
     * @param value arithmetic prefix / 산술 부호 앞부분
     * @param checkEnd whether to read an end flag / 종료 플래그를 읽는지 여부
     * @return coefficient or VP9 end marker / 계수 또는 VP9 종료 표식
     * @throws MediaException if the partition is truncated / 파티션이 잘렸으면
     */
    private static int coefficient(int value, boolean checkEnd) throws MediaException {
        byte[] bytes = { (byte) (value >> 8), (byte) value, 0, 0, 0, 0 };
        byte[] probability = { (byte) 128, (byte) 128, (byte) 128 };
        return Vp9CoefficientToken.read(new Vp9BoolDecoder(bytes, 0, bytes.length), probability, 0, checkEnd, 8);
    }

    /** Starts a short partition with a fixed arithmetic code value.
     * 고정 산술 코드 값으로 짧은 파티션을 시작한다.
     * @param value first arithmetic byte / 첫 산술 바이트
     * @param intra whether to use intra probabilities / 인트라 확률 사용 여부
     * @return tile syntax reader / 타일 구문 판독기
     * @throws MediaException for an invalid partition / 잘못된 파티션이면
     */
    private static Vp9TileSyntax tileSyntax(int value, boolean intra) throws MediaException {
        byte[] partition = { (byte) value, 0, 0, 0 };
        return new Vp9TileSyntax(new Vp9BoolDecoder(partition, 0, partition.length), intra, Vp9DefaultProbabilities.newContext());
    }

    /** Reads a coded frame from a WebM packet range. / WebM 패킷 범위에서 부호화 프레임을 읽는다.
     * @param data whole container / 전체 컨테이너
     * @param track selected track / 선택한 트랙
     * @param i packet index / 패킷 번호
     * @return copied packet bytes / 복사한 패킷
     */
    private static byte[] payload(byte[] data, WebmFile.Track track, int i) {
        int offset = track.getOffset(i);
        return Arrays.copyOfRange(data, offset, offset + track.getSize(i));
    }

    /** Parses a single frame. / 단일 프레임을 분석한다.
     * @param bytes frame data / 프레임 데이터
     * @param refs reference sizes / 참조 크기
     * @return parsed header / 분석한 헤더
     * @throws MediaException on damaged data / 손상 데이터이면
     */
    private static Vp9FrameHeader header(byte[] bytes, Vp9FrameHeader.Size[] refs) throws MediaException {
        return Vp9FrameHeader.parse(bytes, 0, bytes.length, refs, DecodeLimits.DEFAULT);
    }

    /** Checks the expected rejection with a fresh reference table. / 빈 참조 표에서 예상 오류를 확인한다.
     * @param frame bytes to parse / 분석할 바이트
     * @param kind expected rejection kind / 예상 오류 종류
     * @throws Exception on failure / 실패 시
     */
    private static void rejected(byte[] frame, MediaException.Kind kind) throws Exception {
        try {
            header(frame, new Vp9FrameHeader.Size[8]);
            throw new AssertionError("invalid frame accepted");
        } catch (MediaException error) {
            Check.equal(kind, error.getKind(), "header rejection");
        }
    }

    /** Loads the fixed libvpx fixture. / 고정 libvpx 시험 자료를 읽는다.
     * @return encoded WebM / 부호화 WebM
     * @throws Exception on an input error / 읽기 오류 시
     */
    private static byte[] fixture() throws Exception {
        return fixture("vp9-seek.webm");
    }

    /** Loads the named VP9 test resource. / 이름으로 VP9 시험 리소스를 읽는다.
     * @param name test resource name / 시험 자료 이름
     * @return encoded WebM or reference data / 부호화 WebM 또는 기준 자료
     * @throws Exception on an input error / 읽기 오류 시
     */
    private static byte[] fixture(String name) throws Exception {
        InputStream input = Vp9PacketTest.class.getResourceAsStream("/media/" + name);
        Check.notNull(input, name);
        try {
            if (name.endsWith(".gz")) {
                input = new GZIPInputStream(input);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] page = new byte[4096];
            int n;
            while ((n = input.read(page)) >= 0) { // 시험 자료를 작은 버퍼로 읽는다.
                out.write(page, 0, n);
            }
            return out.toByteArray();
        } finally {
            input.close();
        }
    }
}
