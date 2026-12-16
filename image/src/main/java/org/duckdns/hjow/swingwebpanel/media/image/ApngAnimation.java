package org.duckdns.hjow.swingwebpanel.media.image;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.PngDecoder.Segments;

/** Reads APNG frames and composites them over the canvas. / APNG 프레임을 읽어 캔버스에 합성한다. */
public final class ApngAnimation implements PngAnimation {
    /**
     * Chunk type acTL (APNG animation control).
     * <p>
     * 청크 유형 acTL(APNG 애니메이션 제어).
     */
    private static final int ACTL = 0x6163544C;

    /**
     * Chunk type fcTL (APNG frame control).
     * <p>
     * 청크 유형 fcTL(APNG 프레임 제어).
     */
    private static final int FCTL = 0x6663544C;

    /**
     * Chunk type fdAT (APNG frame data).
     * <p>
     * 청크 유형 fdAT(APNG 프레임 데이터).
     */
    private static final int FDAT = 0x66644154;

    /**
     * APNG dispose operation: leave the canvas as it is.
     * <p>
     * APNG 처리 방법: 캔버스를 그대로 둔다.
     */
    private static final int DISPOSE_NONE = 0;

    /**
     * APNG dispose operation: clear the frame region to transparent black.
     * <p>
     * APNG 처리 방법: 프레임 영역을 투명한 검정으로 지운다.
     */
    private static final int DISPOSE_BACKGROUND = 1;

    /**
     * APNG dispose operation: restore the canvas to its state before the frame.
     * <p>
     * APNG 처리 방법: 캔버스를 프레임을 그리기 전 상태로 되돌린다.
     */
    private static final int DISPOSE_PREVIOUS = 2;

    /**
     * Replacement delay for frames whose delay is 10 ms or less.
     * <p>
     * 지연이 10 ms 이하인 프레임에 쓰는 대체 지연.
     */
    private static final int MIN_DELAY_REPLACEMENT_MS = 100;

    /**
     * One APNG frame description with the location of its data.
     * <p>
     * 데이터 위치를 포함한 APNG 프레임 하나의 설명.
     */
    private static final class Frame {
        /**
         * Frame width.
         * <p>
         * 프레임 가로.
         */
        int width;

        /**
         * Frame height.
         * <p>
         * 프레임 세로.
         */
        int height;

        /**
         * Horizontal offset on the canvas.
         * <p>
         * 캔버스에서의 가로 위치.
         */
        int x;

        /**
         * Vertical offset on the canvas.
         * <p>
         * 캔버스에서의 세로 위치.
         */
        int y;

        /**
         * Delay numerator.
         * <p>
         * 지연 분자.
         */
        int delayNum;

        /**
         * Delay denominator (0 means 100).
         * <p>
         * 지연 분모(0 이면 100).
         */
        int delayDen;

        /**
         * Dispose operation.
         * <p>
         * 처리 방법.
         */
        int dispose;

        /**
         * Blend operation (0 source, 1 over).
         * <p>
         * 합성 방법(0 source, 1 over).
         */
        int blend;

        /**
         * Compressed data pieces of the frame (the IDAT pieces for a frame that is the default image).
         * <p>
         * 프레임의 압축 데이터 조각(기본 이미지인 프레임은 IDAT 조각).
         */
        Segments data = new Segments();
    }

    /**
     * True if an acTL chunk was found before the image data.
     * <p>
     * 이미지 데이터 앞에서 acTL 청크를 찾았으면 true.
     */
    private boolean hasActl;

    /**
     * Number of plays from acTL (0 forever).
     * <p>
     * acTL 의 재생 횟수(0 이면 무한).
     */
    private int numPlays;

    /**
     * APNG frames in order.
     * <p>
     * 순서대로의 APNG 프레임.
     */
    private List<Frame> frames = new ArrayList<Frame>();

    /**
     * True if the default image is the first animation frame.
     * <p>
     * 기본 이미지가 첫 애니메이션 프레임이면 true.
     */
    private boolean defaultIsFrame;

    /**
     * True if the APNG chunks are inconsistent.
     * <p>
     * APNG 청크가 일관되지 않으면 true.
     */
    private boolean apngBroken;


    /** Expected sequence number for the next frame chunk. / 다음 프레임 청크의 예상 순서 번호. */
    private int expectedSeq;
    /** Frame whose data is currently collected. / 현재 데이터를 모으는 프레임. */
    private Frame current;

    /** Creates an empty animation state. / 빈 애니메이션 상태를 만든다. */
    public ApngAnimation() {
    }

    /** Supplies a separate sequence for an image decode. / 이미지 디코딩에 개별 프레임 시퀀스를 제공한다. */
    public PngAnimation newImage() {
        return new ApngAnimation();
    }

    /** Updates the animation sequence from a checked PNG chunk. / 검증된 PNG 청크로 애니메이션 시퀀스를 갱신한다. */
    public void readChunk(int type, byte[] d, int start, int len, boolean sawIdat, boolean truncated) throws MediaException {
        switch (type) {
        case ACTL:
            if (!sawIdat && len == 8 && !truncated && !hasActl) {
                long frames = PixelOps.u32be(d, start);
                numPlays = (int) Math.min(PixelOps.u32be(d, start + 4), Integer.MAX_VALUE);
                hasActl = frames > 0;
            }
            break;
        case FCTL:
            if (hasActl && len == 26 && !truncated) {
                long seq = PixelOps.u32be(d, start);
                if (seq != expectedSeq) {
                    apngBroken = true;
                }
                expectedSeq++;
                current = new Frame();
                current.width = (int) Math.min(PixelOps.u32be(d, start + 4), Integer.MAX_VALUE);
                current.height = (int) Math.min(PixelOps.u32be(d, start + 8), Integer.MAX_VALUE);
                current.x = (int) Math.min(PixelOps.u32be(d, start + 12), Integer.MAX_VALUE);
                current.y = (int) Math.min(PixelOps.u32be(d, start + 16), Integer.MAX_VALUE);
                current.delayNum = PixelOps.u16be(d, start + 20);
                current.delayDen = PixelOps.u16be(d, start + 22);
                current.dispose = d[start + 24] & 0xFF;
                current.blend = d[start + 25] & 0xFF;
                if (current.dispose > 2 || current.blend > 1) {
                    apngBroken = true;
                }
                // IDAT 앞의 fcTL 이면 기본 이미지가 첫 프레임이다.
                if (!sawIdat) {
                    if (frames.size() == 0) {
                        defaultIsFrame = true;
                    } else {
                        apngBroken = true;
                    }
                }
                frames.add(current);
            } else if (hasActl) {
                apngBroken = true;
            }
            break;
        case FDAT:
            if (hasActl && current != null && len >= 4 && sawIdat) {
                long seq = PixelOps.u32be(d, start);
                if (seq != expectedSeq) {
                    apngBroken = true;
                }
                expectedSeq++;
                current.data.add(start + 4, len - 4);
            } else if (hasActl) {
                apngBroken = true;
            }
            break;
        default:
            break;
        }
    }

    /**
     * Composes the animation frames onto a canvas.
     * <p>
     * 애니메이션 프레임을 캔버스에 합성한다.
     *
     * @param d      file data / 파일 데이터
     * @param p      parsed information / 해석한 정보
     * @param limits limits / 제한
     * @return animated image / 애니메이션 이미지
     * @throws MediaException on inconsistent or damaged frames / 프레임이 일관되지 않거나 손상되었을 때
     */
    public DecodedImage compose(byte[] d, PngDecoder.Parsed p, DecodeLimits limits) throws MediaException {
        if (!hasActl || apngBroken || frames.isEmpty()) {
            return null;
        }
        int n = frames.size();
        if (n > limits.getMaxFrames() || (long) n * p.width * p.height > limits.getMaxTotalPixels()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "the animation has too many frames or pixels");
        }
        int cw = p.width;
        int ch = p.height;
        int[] canvas = new int[cw * ch];
        int[] saved = null;
        Frame prev = null;
        int prevDispose = DISPOSE_NONE;
        List<DecodedFrame> out = new ArrayList<DecodedFrame>(n);
        // 프레임을 순서대로 그린다.
        for (int i = 0; i < n; i++) {
            PixelOps.checkCancelled();
            Frame f = frames.get(i);
            if (f.width < 1 || f.height < 1 || (long) f.x + f.width > cw || (long) f.y + f.height > ch) {
                throw new MediaException(MediaException.Kind.CORRUPT, "APNG frame lies outside the canvas");
            }
            if (i == 0 && defaultIsFrame && (f.width != cw || f.height != ch || f.x != 0 || f.y != 0)) {
                throw new MediaException(MediaException.Kind.CORRUPT, "the first APNG frame must cover the canvas");
            }
            // 직전 프레임의 처리 방법을 적용한다.
            if (prev != null) {
                if (prevDispose == DISPOSE_BACKGROUND) {
                    clearRegion(canvas, cw, prev);
                } else if (prevDispose == DISPOSE_PREVIOUS && saved != null) {
                    System.arraycopy(saved, 0, canvas, 0, canvas.length);
                }
            }
            // 첫 프레임의 PREVIOUS 는 BACKGROUND 와 같게 다룬다.
            int dispose = (i == 0 && f.dispose == DISPOSE_PREVIOUS) ? DISPOSE_BACKGROUND : f.dispose;
            saved = dispose == DISPOSE_PREVIOUS ? canvas.clone() : null;
            limits.checkImageSize(f.width, f.height);
            int[] fp = new int[f.width * f.height];
            PngDecoder.decodePixels(d, p, i == 0 && defaultIsFrame ? p.idat : f.data, f.width, f.height, fp);
            // 프레임 픽셀을 캔버스의 해당 영역에 합성한다.
            for (int y = 0; y < f.height; y++) {
                int di = (f.y + y) * cw + f.x;
                int si = y * f.width;
                // 각 항목을 차례로 처리한다.
                for (int x = 0; x < f.width; x++) {
                    canvas[di + x] = f.blend == 1 ? PixelOps.over(fp[si + x], canvas[di + x]) : fp[si + x];
                }
            }
            out.add(new DecodedFrame(canvas.clone(), delayMillis(f)));
            prev = f;
            prevDispose = dispose;
        }
        return new DecodedImage(cw, ch, out, numPlays);
    }

    /**
     * Clears a frame region of the canvas to transparent black.
     * <p>
     * 캔버스의 프레임 영역을 투명한 검정으로 지운다.
     *
     * @param canvas canvas pixels / 캔버스 픽셀
     * @param cw     canvas width / 캔버스 가로
     * @param f      the frame / 프레임
     */
    private static void clearRegion(int[] canvas, int cw, Frame f) {
        // 프레임이 차지한 행마다 영역을 0 으로 채운다.
        for (int y = 0; y < f.height; y++) {
            int di = (f.y + y) * cw + f.x;
            java.util.Arrays.fill(canvas, di, di + f.width, 0);
        }
    }

    /**
     * Converts the delay of a frame to milliseconds (a denominator of 0 means 100; 10 ms or less becomes 100 ms).
     * <p>
     * 프레임 지연을 밀리초로 바꾼다(분모 0 은 100 으로 본다. 10 ms 이하는 100 ms 가 된다).
     *
     * @param f the frame / 프레임
     * @return delay in milliseconds / 지연(밀리초)
     */
    private static int delayMillis(Frame f) {
        int den = f.delayDen == 0 ? 100 : f.delayDen;
        long ms = (long) f.delayNum * 1000L / den;
        if (ms <= 10) {
            return MIN_DELAY_REPLACEMENT_MS;
        }
        return (int) Math.min(ms, Integer.MAX_VALUE);
    }

}
