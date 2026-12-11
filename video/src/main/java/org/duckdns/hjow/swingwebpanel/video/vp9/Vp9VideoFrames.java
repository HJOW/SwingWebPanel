package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Decodes VP9 pictures in packet order for one seek interval on a single worker.
 * <p>
 * 단일 작업 스레드에서 한 탐색 구간의 VP9 화면을 패킷 순서대로 복호한다.
 */
public final class Vp9VideoFrames {

    /** Accepted picture size limits. / 허용한 화면 크기 한도. */
    private final DecodeLimits limits;
    /** Validated sizes of the persisted references. / 유지 중인 참조 화면의 검증된 크기. */
    private final Vp9FrameHeader.Size[] sizes = new Vp9FrameHeader.Size[8];
    /** Filtered reference pictures. / 경계 필터를 적용한 참조 화면. */
    private final Vp9Picture[] pictures = new Vp9Picture[8];
    /** Probability tables stored by previously decoded frames. / 이전에 복호한 프레임이 저장한 확률 표. */
    private final byte[][] contexts = new byte[4][];
    /** Most recent frame that advanced coded state. / 부호화 상태를 갱신한 가장 최근 화면. */
    private Vp9FrameHeader predecessor;
    /** Last frame's motion and segmentation predictor grid. / 이전 프레임의 움직임 및 세그먼트 예측 격자. */
    Vp9BlockMode[] previousModes;

    /** Creates a decoder at an independent key frame. / 독립 키 프레임에서 복호기를 만든다.
     * @param limits bounds used for each coded picture / 부호화 화면마다 적용할 한도
     */
    public Vp9VideoFrames(DecodeLimits limits) {
        this.limits = limits;
        Arrays.fill(contexts, Vp9DefaultProbabilities.newContext());
    }

    /** Validates packet layouts before choosing a WebM source without decoding any tile data.
     * 타일 데이터를 복호하기 전에 WebM 후보의 패킷 배치를 검증한다.
     */
    public static final class Inspector {

        /** Accepted picture size limits. / 허용한 화면 크기 한도. */
        private final DecodeLimits limits;
        /** Picture sizes recovered in coded order. / 부호화 순서로 얻은 참조 화면 크기. */
        private final Vp9FrameHeader.Size[] sizes = new Vp9FrameHeader.Size[8];
        /** Last header carrying coded state for the next inter frame. / 다음 인터 프레임이 쓸 부호화 상태의 마지막 헤더. */
        private Vp9FrameHeader predecessor;

        /** Creates a header-only inspector. / 헤더 전용 검사기를 만든다.
         * @param limits picture size limits / 화면 크기 한도
         */
        public Inspector(DecodeLimits limits) {
            this.limits = limits;
        }

        /** Validates a complete packet and its optional WebM seek flag. / 전체 패킷과 필요 시 WebM 탐색 플래그를 검증한다.
         * @param data a complete packet / 전체 패킷 하나
         * @param key whether the container promises an independent entry / 컨테이너가 독립 접근을 알리는지 여부
         * @throws MediaException for unsupported or invalid input / 미지원이거나 잘못된 입력이면
         */
        public void inspect(byte[] data, boolean key) throws MediaException {
            Vp9Packet packet = Vp9Packet.parse(data);
            int visible = 0;
            for (int i = 0; i < packet.count(); i++) { // 숨은 화면도 임의 접근과 참조 슬롯의 유효성을 검사한다.
                Vp9FrameHeader frame = Vp9FrameHeader.parse(data, packet.start(i), packet.end(i), sizes, limits, predecessor);
                check(frame);
                // 전체 스트림과 Swing 경로를 연결하기 전까지 후보 선택에서는 8비트 재생만 알린다.
                if (frame.size.color.depth != 8) {
                    throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "VP9 WebM source selection currently requires 8-bit samples");
                }
                if (key && i == 0 && !frame.key) {
                    throw new MediaException(MediaException.Kind.CORRUPT, "WebM VP9 seek packet must start with a key frame");
                }
                visible += frame.show ? 1 : 0;
                frame.refreshReferences(sizes);
                if (frame.showExisting < 0) {
                    predecessor = frame;
                }
            }
            if (key && visible == 0) {
                throw new MediaException(MediaException.Kind.CORRUPT, "WebM VP9 seek packet does not display a frame");
            }
            if (visible > 1) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "multiple VP9 display frames share one WebM timestamp");
            }
        }
    }

    /** Decodes one packet in the current reference sequence. / 현재 참조 시퀀스에서 패킷 하나를 복호한다.
     * @param data a complete WebM packet / 완전한 WebM 패킷 하나
     * @return the display image or null for a hidden packet / 표시할 이미지 또는 화면이 숨겨졌으면 null
     * @throws MediaException if the packet is unsupported or corrupt / 패킷이 미지원이거나 손상되었으면
     */
    public BufferedImage decode(byte[] data) throws MediaException {
        Vp9Picture frame = decodePlanes(data);
        return frame == null ? null : display(frame);
    }

    /** Decodes all members and retains the one visible picture. / 패킷의 모든 화면을 복호하고 표시할 화면 하나를 남긴다.
     * @param data a complete WebM packet / 완전한 WebM 패킷 하나
     * @return visible planar frame, if any / 표시할 평면 그림 또는 없으면 null
     * @throws MediaException if format or layout falls outside this decoder / 형식이나 배치가 복호기 지원 범위 밖이면
     */
    Vp9Picture decodePlanes(byte[] data) throws MediaException {
        Vp9Packet packet = Vp9Packet.parse(data);
        Vp9Picture visible = null;
        for (int i = 0; i < packet.count(); i++) { // 슈퍼프레임에서도 숨은 화면이 앞선 참조를 갱신한다.
            Vp9FrameHeader frame = Vp9FrameHeader.parse(data, packet.start(i), packet.end(i), sizes, limits, predecessor);
            check(frame);
            Vp9Picture picture = frame.showExisting < 0 ? decodePicture(data, frame) : pictures[frame.showExisting];
            if (frame.show) {
                if (visible != null) {
                    throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "multiple VP9 pictures in a WebM display packet");
                }
                visible = picture;
            }
        }
        return visible;
    }

    /** Decodes and publishes one accepted reference picture. / 화면 하나를 복호하고 참조로 저장한다.
     * @param data packet containing the encoded frame / 부호화 프레임이 있는 패킷
     * @param frame validated frame header / 검증한 프레임 헤더
     * @return reconstructed and filtered picture / 복원 및 경계 필터를 적용한 화면
     * @throws MediaException if a coded frame cannot be reconstructed / 부호화 화면을 복원할 수 없으면
     */
    private Vp9Picture decodePicture(byte[] data, Vp9FrameHeader frame) throws MediaException {
        if (frame.key || frame.errorResilient || (frame.intra && frame.resetContext == 3)) {
            Arrays.fill(contexts, Vp9DefaultProbabilities.newContext());
        } else if (frame.intra && frame.resetContext == 2) {
            contexts[frame.contextIndex] = Vp9DefaultProbabilities.newContext();
        }
        int contextIndex = frame.intra || frame.errorResilient ? 0 : frame.contextIndex;
        byte[] original = contexts[contextIndex];
        Vp9CompressedHeader state = Vp9CompressedHeader.parse(data, frame, original);
        Vp9ProbabilityCounts counts = frame.refreshContext && !frame.parallelContext ? new Vp9ProbabilityCounts() : null;
        boolean sameSize = !frame.intra && !frame.errorResilient && predecessor != null
                && frame.size.width == predecessor.size.width && frame.size.height == predecessor.size.height;
        boolean usePrevious = sameSize && !predecessor.intra && predecessor.show;
        Vp9Picture picture = Vp9Picture.decode(data, frame, state, pictures, usePrevious ? previousModes : null,
                sameSize ? previousModes : null, counts);
        frame.refreshReferences(sizes);
        for (int i = 0; i < pictures.length; i++) { // 수락한 화면을 갱신 마스크에 표시된 슬롯에 보관한다.
            if ((frame.refreshMask & (1 << i)) != 0) {
                pictures[i] = picture;
            }
        }
        if (frame.refreshContext) {
            contexts[contextIndex] = counts == null ? state.probabilities : counts.adapt(original, state, frame, predecessor != null && predecessor.key);
        }
        predecessor = frame;
        previousModes = picture.modes;
        picture.modes = null;
        return picture;
    }

    /** Checks layouts supported by the picture decoder. / 화면 복호기가 지원하는 배치를 확인한다.
     * @param frame validated VP9 header / 검증한 VP9 헤더
     * @throws MediaException for out-of-scope streams / 지원 범위 밖의 스트림이면
     */
    private static void check(Vp9FrameHeader frame) throws MediaException {
        if (frame.showExisting >= 0) {
            return;
        }
        if (frame.size.color.space > 3 || frame.size.width != frame.size.renderWidth || frame.size.height != frame.size.renderHeight) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "VP9 playback requires SDR frames with matching coded and display dimensions");
        }
    }

    /** Converts the reconstructed BT.601 or BT.709 samples into display RGB. / 복원한 BT.601 또는 BT.709 표본을 표시 RGB로 바꾼다.
     * @param frame reconstructed planar samples / 복원한 평면 표본
     * @return display RGB image / 표시 RGB 이미지
     * @throws MediaException if the task is cancelled / 작업이 취소되면
     */
    private static BufferedImage display(Vp9Picture frame) throws MediaException {
        int width = frame.size.width;
        int height = frame.size.height;
        int[] pixels = new int[width * height];
        double kr = frame.colorSpace == 2 ? 0.2126 : 0.299;
        double kb = frame.colorSpace == 2 ? 0.0722 : 0.114;
        double kg = 1 - kr - kb;
        int depth = frame.size.color.depth;
        int shift = depth - 8;
        int fullScale = (1 << depth) - 1;
        double chromaScale = 255.0 / (frame.fullRange ? fullScale : 224 << shift);
        double lumaScale = 255.0 / (frame.fullRange ? fullScale : 219 << shift);
        int lumaOffset = frame.fullRange ? 0 : 16 << shift;
        int chromaOffset = 128 << shift;
        for (int y = 0; y < height; y++) { // 휘도 위치마다 대응하는 4:2:0 색차 표본을 사용한다.
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "VP9 color conversion was cancelled");
            }
            int at = y * width;
            int luma = y * frame.strides[0];
            int chroma = (y / 2) * frame.strides[1];
            for (int x = 0; x < width; x++) { // 지정한 색상 행렬로 화소 하나를 변환한다.
                double yy = (frame.samples[0][luma + x] - lumaOffset) * lumaScale;
                double cb = (frame.samples[1][chroma + x / 2] - chromaOffset) * chromaScale;
                double cr = (frame.samples[2][chroma + x / 2] - chromaOffset) * chromaScale;
                double red = yy + 2 * (1 - kr) * cr;
                double blue = yy + 2 * (1 - kb) * cb;
                double green = (yy - kr * red - kb * blue) / kg;
                pixels[at + x] = (channel(red) << 16) | (channel(green) << 8) | channel(blue);
            }
        }
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        return image;
    }

    /** Rounds and clips one display channel. / 표시 채널 하나를 반올림하고 범위를 제한한다.
     * @param sample converted channel sample / 변환한 채널 표본
     * @return an unsigned 8-bit display value / 부호 없는 8비트 표시 값
     */
    private static int channel(double sample) {
        return Math.max(0, Math.min(255, (int) Math.round(sample)));
    }
}
