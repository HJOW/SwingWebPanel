package org.duckdns.hjow.swingwebpanel;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.JLabel;
import javax.swing.SwingConstants;

/** Displays a video picture at its aspect ratio. / 영상 화면을 원래 가로세로 비율로 표시한다. */
final class VideoSurface extends JLabel {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;
    /** Component that owns the current picture. / 현재 화면을 소유한 컴포넌트. */
    private final MediaPlayerPanel player;

    /** Creates the picture surface with a centered fallback label. / 가운데 대체 문구가 있는 영상 표시 영역을 만든다.
     * @param player owner of the current picture / 현재 화면의 소유자 */
    VideoSurface(MediaPlayerPanel player) {
        super("", SwingConstants.CENTER);
        this.player = player;
        setOpaque(true);
        setBackground(Color.BLACK);
        setForeground(Color.WHITE);
        setPreferredSize(new Dimension(320, 180));
    }

    /** Updates the accessible fallback message. / 접근 가능한 대체 문구를 갱신한다.
     * @param text fallback message / 대체 문구 */
    void showMessage(String text) {
        setText(text);
    }

    /** Paints a centered aspect-preserving frame or the fallback label. / 화면 비율에 맞춘 가운데 영상 또는 대체 문구를 그린다.
     * @param graphics drawing target / 그리기 대상 */
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        BufferedImage frame = player.currentPicture();
        // 오류나 미수신 상태에서는 배경에 상태 문구만 남긴다.
        if (frame == null || player.getState() == MediaPlayerPanel.State.ERROR) {
            return;
        }
        double scale = Math.min((double) getWidth() / frame.getWidth(), (double) getHeight() / frame.getHeight());
        int width = (int) Math.round(frame.getWidth() * scale);
        int height = (int) Math.round(frame.getHeight() * scale);
        Graphics2D draw = (Graphics2D) graphics.create();
        try {
            draw.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            draw.drawImage(frame, (getWidth() - width) / 2, (getHeight() - height) / 2, width, height, null);
        } finally {
            draw.dispose();
        }
    }
}
