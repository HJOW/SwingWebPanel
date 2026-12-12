package org.duckdns.hjow.swingwebpanel.examples;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.CookieJar;
import org.duckdns.hjow.swingwebpanel.MediaPlayerPanel;
import org.duckdns.hjow.swingwebpanel.player.AudioPlayer;
import org.duckdns.hjow.swingwebpanel.player.VideoPlayer;

/** Demonstrates independent audio and video components in a desktop window. / 데스크톱 창에서 독립 오디오와 비디오 컴포넌트를 사용한다. */
public final class MediaPlayerExample {
    /** Prevents constructing the launcher. / 실행 클래스는 생성하지 않는다. */
    private MediaPlayerExample() {
    }

    /** Opens the example, optionally with an audio or video file or URL. / 예제 창을 열고 선택적으로 오디오·비디오 파일이나 URL을 지정한다.
     * @param args empty or two arguments such as audio and tone.wav / 비우거나 audio와 tone.wav처럼 두 인수 */
    public static void main(final String[] args) {
        if (args.length != 0 && (args.length != 2 || !("audio".equals(args[0]) || "video".equals(args[0])))) {
            throw new IllegalArgumentException("Usage: MediaPlayerExample [audio|video <file-or-url>]");
        }
        SwingUtilities.invokeLater(new Runnable() {
            /** Creates the example on the EDT. / EDT에서 예제를 만든다. */
            public void run() {
                show(args);
            }
        });
    }

    /** Embeds both components and disposes them when the window closes. / 두 컴포넌트를 배치하고 창을 닫으면 폐기한다.
     * @param args optional initial media / 선택적 시작 미디어 */
    private static void show(String[] args) {
        final JFrame window = new JFrame("SwingWebPanel Media Players");
        final CookieJar sharedCookies = new CookieJar();
        final AudioPlayer audio = new AudioPlayer(sharedCookies);
        final VideoPlayer video = new VideoPlayer(sharedCookies);
        if (VideoPlayer.isVideoModuleAvailable()) {
            video.setVideoModuleEnabled(true);
        }

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Audio", audio);
        tabs.addTab("Video", video);
        JMenu file = new JMenu("File");
        file.add(openItem("Open Audio", window, tabs, audio));
        file.add(openItem("Open Video", window, tabs, video));
        JMenuBar menu = new JMenuBar();
        menu.add(file);
        window.setJMenuBar(menu);
        window.add(tabs);
        window.setSize(560, 380);
        window.setLocationByPlatform(true);
        window.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        window.addWindowListener(new WindowAdapter() {
            /** Disposes both players after the window closes. / 창을 닫은 뒤 두 재생기를 폐기한다.
             * @param event window event / 창 이벤트 */
            public void windowClosed(WindowEvent event) {
                audio.dispose();
                video.dispose();
            }
        });

        if (args.length != 0) {
            MediaPlayerPanel selected = "video".equals(args[0]) ? video : audio;
            File source = new File(args[1]);
            // 실제 로컬 파일 또는 경로를 쓰고 그 외에 지정한 스킴 주소를 그대로 연다.
            if (source.isFile() || args[1].indexOf(':') < 0) {
                selected.setSource(source);
            } else {
                selected.setSource(args[1]);
            }
            tabs.setSelectedComponent(selected);
        }
        window.setVisible(true);
    }

    /** Creates the command to open a local recording in a tab. / 탭에서 로컬 미디어를 여는 명령을 만든다.
     * @param label menu text / 메뉴 글
     * @param window chooser parent / 선택 창의 부모
     * @param tabs container holding the player / 재생기를 담는 컨테이너
     * @param player target media player / 대상 미디어 재생기
     * @return action for the File menu / File 메뉴 동작 */
    private static JMenuItem openItem(String label, final JFrame window, final JTabbedPane tabs, final MediaPlayerPanel player) {
        JMenuItem item = new JMenuItem(label);
        item.addActionListener(new ActionListener() {
            /** Opens the selected file. / 고른 파일을 연다.
             * @param event menu action / 메뉴 동작 */
            public void actionPerformed(ActionEvent event) {
                JFileChooser picker = new JFileChooser();
                if (picker.showOpenDialog(window) == JFileChooser.APPROVE_OPTION) {
                    player.setSource(picker.getSelectedFile());
                    tabs.setSelectedComponent(player);
                }
            }
        });
        return item;
    }
}
