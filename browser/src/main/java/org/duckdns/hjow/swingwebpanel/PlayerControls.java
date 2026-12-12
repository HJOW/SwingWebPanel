package org.duckdns.hjow.swingwebpanel;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.duckdns.hjow.swingwebpanel.MediaPlayerPanel.State;
import org.duckdns.hjow.swingwebpanel.render.MediaControls;

/** Provides keyboard and mouse controls for the independent players. / 독립 재생기의 키보드와 마우스 조작부를 제공한다. */
final class PlayerControls extends JPanel {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;
    /** Fractional seek units spanning the duration. / 전체 길이를 나눈 탐색 단위. */
    private static final int SEEK_UNITS = 1000;
    /** Controlled player. / 조작할 재생기. */
    private final MediaPlayerPanel player;
    /** Playback toggle. / 재생과 일시정지 전환. */
    private final JButton play = new JButton("Play");
    /** Stop and rewind button. / 정지 및 되감기 단추. */
    private final JButton stop = new JButton("Stop");
    /** Mute toggle. / 음소거 전환. */
    private final JButton mute = new JButton("Mute");
    /** Download button. / 다운로드 단추. */
    private final JButton download = new JButton("Download");
    /** Playback position selector. / 재생 위치 선택기. */
    private final JSlider position = new JSlider(0, SEEK_UNITS, 0);
    /** Audio volume selector. / 오디오 음량 선택기. */
    private final JSlider volume = new JSlider(0, 100, 100);
    /** Formatted time and duration. / 형식을 지정한 시간과 길이. */
    private final JLabel time = new JLabel();
    /** Prevents programmatic changes from becoming commands. / 내부 갱신이 명령으로 전달되지 않게 한다. */
    private boolean updating;

    /** Builds native Swing controls for the media. / 미디어를 조작할 Swing 조작부를 만든다.
     * @param player controlled component / 조작 대상 컴포넌트 */
    PlayerControls(final MediaPlayerPanel player) {
        super(new BorderLayout());
        this.player = player;
        position.getAccessibleContext().setAccessibleName("Playback position");
        volume.getAccessibleContext().setAccessibleName("Volume");
        volume.setPreferredSize(new Dimension(80, volume.getPreferredSize().height));
        add(position, BorderLayout.NORTH);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        buttons.add(play);
        buttons.add(stop);
        buttons.add(time);
        buttons.add(mute);
        buttons.add(volume);
        buttons.add(download);
        add(buttons, BorderLayout.CENTER);
        play.addActionListener(new ActionListener() {
            /** Toggles playback. / 재생과 일시정지를 전환한다.
             * @param event button action / 단추 동작 */
            public void actionPerformed(ActionEvent event) {
                if (player.getState() == State.PLAYING) {
                    player.pause();
                } else {
                    player.play();
                }
            }
        });
        stop.addActionListener(new ActionListener() {
            /** Stops playback. / 재생을 정지한다.
             * @param event button action / 단추 동작 */
            public void actionPerformed(ActionEvent event) {
                player.stop();
            }
        });
        mute.addActionListener(new ActionListener() {
            /** Toggles muted output. / 출력의 음소거를 전환한다.
             * @param event button action / 단추 동작 */
            public void actionPerformed(ActionEvent event) {
                player.setMuted(!player.isMuted());
            }
        });
        download.addActionListener(new ActionListener() {
            /** Starts the download. / 다운로드를 시작한다.
             * @param event button action / 단추 동작 */
            public void actionPerformed(ActionEvent event) {
                player.download();
            }
        });
        position.addChangeListener(new ChangeListener() {
            /** Seeks when the user operates the slider. / 사용자가 슬라이더를 조작하면 탐색한다.
             * @param event slider change / 슬라이더 변경 */
            public void stateChanged(ChangeEvent event) {
                if (!updating && position.isEnabled() && !position.getValueIsAdjusting()) {
                    player.seek(player.getDuration() * position.getValue() / SEEK_UNITS);
                }
            }
        });
        position.addMouseListener(new MouseAdapter() {
            /** Allows a click on the track to choose the absolute position. / 트랙을 클릭해 절대 위치를 선택한다.
             * @param event mouse release / 마우스 단추를 뗀 이벤트 */
            public void mouseReleased(MouseEvent event) {
                // LAF 기본 트랙 동작은 한 블록만 움직일 수 있으므로 클릭 위치를 적용한다.
                if (position.isEnabled() && SwingUtilities.isLeftMouseButton(event)) {
                    double fraction = (double) (event.getX() - 8) / Math.max(1, position.getWidth() - 16);
                    if (!position.getComponentOrientation().isLeftToRight()) {
                        fraction = 1 - fraction;
                    }
                    player.seek(player.getDuration() * Math.max(0, Math.min(1, fraction)));
                }
            }
        });
        volume.addChangeListener(new ChangeListener() {
            /** Applies the user's volume selection. / 사용자가 선택한 음량을 적용한다.
             * @param event slider change / 슬라이더 변경 */
            public void stateChanged(ChangeEvent event) {
                if (!updating && volume.isEnabled()) {
                    player.setVolume(volume.getValue() / 100.0);
                }
            }
        });
    }

    /** Refreshes the controls from the current player state. / 현재 재생기 상태로 조작부를 갱신한다. */
    void update() {
        State state = player.getState();
        boolean alive = state != State.DISPOSED;
        boolean selected = player.getSource() != null && alive;
        double duration = player.getDuration();
        double seconds = player.getPosition();
        updating = true;
        try {
            play.setEnabled(selected);
            play.setText(state == State.PLAYING ? "Pause" : "Play");
            stop.setEnabled(selected);
            mute.setEnabled(alive);
            mute.setText(player.isMuted() ? "Unmute" : "Mute");
            download.setVisible(player.isDownloadButtonVisible());
            download.setEnabled(selected);
            position.setEnabled(selected && duration > 0 && !Double.isInfinite(duration));
            // 드래그 도중에는 재생 중 주기 갱신이 사용자가 움직이는 손잡이를 덮어쓰지 않는다.
            if (!position.getValueIsAdjusting()) {
                position.setValue(position.isEnabled() ? (int) Math.round(SEEK_UNITS * seconds / duration) : 0);
            }
            volume.setEnabled(alive);
            volume.setValue((int) Math.round(100 * player.getVolume()));
            time.setText(MediaControls.formatTime(seconds) + " / " + MediaControls.formatTime(duration));
        } finally {
            updating = false;
        }
    }
}
