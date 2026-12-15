package org.duckdns.hjow.swingwebpanel.media.capture;

import java.awt.AWTPermission;
import java.awt.AWTException;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Robot;
import java.awt.image.BufferedImage;
import java.io.IOException;

/** Captures pixels only inside an approved rectangle on one monitor. / 승인된 한 모니터의 지정 영역 안에서만 픽셀을 캡처한다. */
public final class DisplayVideoInput implements MediaCaptureProvider.Display {
    /** Robot bound to the approved screen. / 승인한 화면에 연결한 Robot. */
    private final Robot robot;
    /** Device identity at the time of approval. / 승인할 때의 화면 장치 ID. */
    private final String deviceId;
    /** Full device bounds at the time of approval. / 승인할 때의 장치 전체 영역. */
    private final Rectangle deviceBounds;
    /** Approved capture rectangle in device coordinates. / 화면 장치 좌표계의 승인된 캡처 영역. */
    private final Rectangle bounds;
    /** Human-readable name of the selected monitor. / 선택한 모니터의 표시 이름. */
    private final String label;
    /** Output picture width in pixels. / 픽셀 단위의 출력 너비. */
    private final int width;
    /** Output picture height in pixels. / 픽셀 단위의 출력 높이. */
    private final int height;
    /** Target frames per second. / 초당 목표 프레임 수. */
    private final int frameRate;
    /** Delay between successive frames in nanoseconds. / 나노초 단위의 목표 프레임 간격. */
    private final long period;
    /** Callback used to dismiss the sharing indicator. / 공유 표시를 닫을 때 호출하는 콜백. */
    private final Runnable onClose;
    /** Whether the source was stopped. / 입력이 정지되었는지 여부. */
    private boolean closed;
    /** Monotonic timestamp of the previous frame start. / 직전 프레임을 시작한 단조 시각. */
    private long lastFrame;
    /** Whether the first capture was scheduled. / 첫 캡처를 예약했는지 여부. */
    private boolean started;

    /**
     * Opens an authorized region on the given monitor. Zero limits keep the natural dimensions.
     * / 지정한 모니터에서 승인된 영역을 연다. 제한이 0이면 원래 크기를 유지한다.
     * @param device authorized monitor / 승인한 모니터
     * @param bounds authorized rectangle on that monitor / 해당 모니터에서 승인한 영역
     * @param label name shown on the track / 트랙에 표시할 이름
     * @param widthLimit maximum width or zero / 최대 너비 또는 0
     * @param heightLimit maximum height or zero / 최대 높이 또는 0
     * @param frameRate positive target rate / 양수인 목표 프레임 빈도
     * @param onClose callback when capture stops, or null / 캡처 종료 콜백 또는 null
     * @throws AWTException if the display cannot be captured / 화면을 캡처할 수 없을 때
     */
    public DisplayVideoInput(GraphicsDevice device, Rectangle bounds, String label, int widthLimit, int heightLimit,
            int frameRate, Runnable onClose) throws AWTException {
        // 선택한 장치 밖으로 캡처 영역이 넘어가지 않도록 한 번 더 확인한다.
        deviceBounds = device.getDefaultConfiguration().getBounds();
        if (bounds.isEmpty() || !deviceBounds.contains(bounds) || frameRate < 1) {
            throw new IllegalArgumentException("Invalid display capture bounds or rate");
        }
        SecurityManager manager = System.getSecurityManager();
        if (manager != null) {
            manager.checkPermission(new AWTPermission("readDisplayPixels"));
        }
        robot = new Robot(device);
        deviceId = device.getIDstring();
        this.bounds = new Rectangle(bounds);
        this.label = label;
        double fitWidth = widthLimit <= 0 ? 1.0 : (double) widthLimit / bounds.width;
        double fitHeight = heightLimit <= 0 ? 1.0 : (double) heightLimit / bounds.height;
        double scale = Math.min(1.0, Math.min(fitWidth, fitHeight));
        width = Math.max(1, (int) Math.round(bounds.width * scale));
        height = Math.max(1, (int) Math.round(bounds.height * scale));
        this.frameRate = frameRate;
        period = 1000000000L / frameRate;
        this.onClose = onClose;
    }

    /** Returns the selected monitor name. / 선택한 모니터 이름을 반환한다. */
    public String getLabel() {
        return label;
    }

    /** Returns the output width in pixels. / 픽셀 단위의 출력 너비를 반환한다. */
    public int getWidth() {
        return width;
    }

    /** Returns the output height in pixels. / 픽셀 단위의 출력 높이를 반환한다. */
    public int getHeight() {
        return height;
    }

    /** Returns the target rate in frames per second. / 목표 초당 프레임 수를 반환한다. */
    public double getFrameRate() {
        return frameRate;
    }

    /** Identifies this input as a monitor. / 이 입력을 모니터로 식별한다. */
    public String getDisplaySurface() {
        return "monitor";
    }

    /** Reads a picture, waiting for the frame interval. / 프레임 간격을 기다린 뒤 화면을 읽는다.
     * @return captured frame or null after closing / 캡처 화면 또는 종료 후 null
     * @throws IOException if the input thread is interrupted / 입력 스레드가 중단됐을 때 */
    public BufferedImage readFrame() throws IOException {
        synchronized (this) {
            // 문서 폐기나 사용자 정지 시에도 대기 중인 작업자를 곧바로 깨운다.
            while (!closed && started) {
                long remaining = period - (System.nanoTime() - lastFrame);
                if (remaining <= 0L) {
                    break;
                }
                try {
                    wait(remaining / 1000000L, (int) (remaining % 1000000L));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException(interrupted);
                }
            }
            if (closed) {
                return null;
            }
            started = true;
            lastFrame = System.nanoTime();
        }
        // 모니터를 분리하거나 크기를 바꾸면 앞서 승인받은 영역의 소유 관계를 다시 확인한다.
        if (!screenStillPresent()) {
            return null;
        }
        BufferedImage picture = robot.createScreenCapture(bounds);
        if (width != bounds.width || height != bounds.height) {
            BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = scaled.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(picture, 0, 0, width, height, null);
            } finally {
                graphics.dispose();
            }
            picture = scaled;
        }
        synchronized (this) {
            return closed ? null : picture;
        }
    }

    /** Reports whether the original monitor still owns the approved area. / 원래 모니터가 여전히 승인 영역을 소유하는지 확인한다.
     * @return true if the monitor still has the approved position and size / 모니터의 위치와 크기가 유지되면 true */
    private boolean screenStillPresent() {
        GraphicsDevice[] current = GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices();
        for (GraphicsDevice device : current) { // 연결된 장치의 ID와 화면 배치가 승인 당시와 같은지 확인한다.
            if (deviceId.equals(device.getIDstring())) {
                return deviceBounds.equals(device.getDefaultConfiguration().getBounds());
            }
        }
        return false;
    }

    /** Wakes the reader and dismisses the indicator once. / 읽기 작업을 깨우고 공유 표시를 한 번만 닫는다. */
    public void close() {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            notifyAll();
        }
        if (onClose != null) {
            onClose.run();
        }
    }
}
