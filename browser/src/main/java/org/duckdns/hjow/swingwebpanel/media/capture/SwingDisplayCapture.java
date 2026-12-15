package org.duckdns.hjow.swingwebpanel.media.capture;

import java.awt.AWTException;
import java.awt.BorderLayout;
import java.awt.Frame;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import org.duckdns.hjow.swingwebpanel.DisplayCaptureRequest;

/** Asks the user to approve a monitor and shows controls while it is shared. / 모니터 공유 승인을 받고 공유 중에 조작 버튼을 표시한다. */
public final class SwingDisplayCapture {
    /** Prevents creation of a stateless helper. / 정적 도우미의 인스턴스 생성을 방지한다. */
    private SwingDisplayCapture() {
    }

    /** Presents the per-request selection on the Swing EDT. / Swing EDT에서 요청별 선택 창을 표시한다.
     * @param owner window displaying the requesting document / 요청 문서를 표시하는 창
     * @param request one pending permission request / 대기 중인 권한 요청 */
    public static void choose(Window owner, final DisplayCaptureRequest request) {
        if (GraphicsEnvironment.isHeadless()) {
            request.unavailable();
            return;
        }
        final GraphicsDevice[] screens = GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices();
        if (screens.length == 0) {
            request.unavailable();
            return;
        }
        final JDialog dialog = new JDialog(owner);
        dialog.setTitle("Share a screen");
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        final JComboBox choices = new JComboBox();
        final Rectangle[] listedBounds = new Rectangle[screens.length];
        choices.getAccessibleContext().setAccessibleName("Screen");
        for (int i = 0; i < screens.length; i++) { // 화면 이름과 크기만 보여 주고, 승인 전에는 픽셀을 읽지 않는다.
            Rectangle bounds = screens[i].getDefaultConfiguration().getBounds();
            listedBounds[i] = bounds;
            choices.addItem(screenName(i) + " (" + bounds.width + " × " + bounds.height + ")");
        }
        choices.setSelectedIndex(-1);
        final JButton share = new JButton("Share screen");
        JButton cancel = new JButton("Cancel");
        share.setEnabled(false);
        dialog.getRootPane().setDefaultButton(share);
        JPanel controls = new JPanel();
        controls.add(cancel);
        controls.add(share);
        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        content.add(new JLabel("Choose a screen to share with " + request.getOrigin()), BorderLayout.NORTH);
        content.add(choices, BorderLayout.CENTER);
        content.add(controls, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        choices.addActionListener(new ActionListener() {
            /** Enables confirmation after a monitor has been chosen. / 모니터를 고른 뒤 확인을 활성화한다. */
            public void actionPerformed(ActionEvent event) {
                share.setEnabled(choices.getSelectedIndex() >= 0);
            }
        });
        share.addActionListener(new ActionListener() {
            /** Opens only the explicitly chosen screen. / 명시적으로 고른 화면만 연다. */
            public void actionPerformed(ActionEvent event) {
                int index = choices.getSelectedIndex();
                dialog.dispose();
                if (index >= 0 && request.isPending()) {
                    share(screens[index], listedBounds[index], screenName(index), request);
                }
            }
        });
        cancel.addActionListener(new ActionListener() {
            /** Denies this request. / 이 요청을 거절한다. */
            public void actionPerformed(ActionEvent event) {
                dialog.dispose();
                request.reject();
            }
        });
        dialog.addWindowListener(new WindowAdapter() {
            /** Treats closing the chooser as cancellation. / 선택 창 닫기를 취소로 처리한다. */
            public void windowClosing(WindowEvent event) {
                dialog.dispose();
                request.reject();
            }
        });
        request.onCancel(new DisposeDialog(dialog));
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        if (request.isPending()) { // 대화 상자를 여는 사이 문서가 바뀌면 선택 창을 띄우지 않는다.
            dialog.setVisible(true);
        } else {
            dialog.dispose();
        }
    }

    /** Creates the source and its stop control after consent. / 승인 후 입력과 공유 중지 조작부를 만든다.
     * @param screen selected monitor / 선택한 모니터
     * @param bounds monitor coordinates displayed during selection / 선택할 때 표시한 화면 좌표
     * @param name visible monitor name / 모니터 표시 이름
     * @param request approved request / 승인한 요청 */
    private static void share(GraphicsDevice screen, Rectangle bounds, String name, DisplayCaptureRequest request) {
        if (!bounds.equals(screen.getDefaultConfiguration().getBounds())) { // 선택하는 동안 바뀐 화면은 새로 승인받아야 한다.
            request.unreadable();
            return;
        }
        final JDialog indicator = new JDialog((Frame) null, "Screen sharing", false, screen.getDefaultConfiguration());
        indicator.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        final DisplayVideoInput input;
        try {
            input = new DisplayVideoInput(screen, bounds, name, request.getWidthLimit(), request.getHeightLimit(),
                    request.getFrameRate(), new DisposeDialog(indicator));
        } catch (AWTException failed) {
            indicator.dispose();
            request.unreadable();
            return;
        } catch (RuntimeException failed) {
            indicator.dispose();
            request.unreadable();
            return;
        }
        try {
            JButton stop = new JButton("Stop sharing");
            JPanel contents = new JPanel();
            contents.add(new JLabel(name + " is shared with " + request.getOrigin()));
            contents.add(stop);
            indicator.setContentPane(contents);
            stop.addActionListener(new ActionListener() {
                /** Stops the track source. / 트랙 입력을 정지한다. */
                public void actionPerformed(ActionEvent event) {
                    input.close();
                }
            });
            indicator.addWindowListener(new WindowAdapter() {
                /** Stops sharing when the indicator is closed. / 공유 표시를 닫으면 공유를 정지한다. */
                public void windowClosing(WindowEvent event) {
                    input.close();
                }
            });
            indicator.setAlwaysOnTop(true);
            indicator.pack();
            indicator.setLocation(bounds.x + Math.max(0, (bounds.width - indicator.getWidth()) / 2), bounds.y + 24);
            if (request.isPending()) {
                indicator.setVisible(true);
            }
            request.approve(input);
        } catch (RuntimeException failed) {
            input.close();
            request.unreadable();
        }
    }

    /** Gives the chooser and track the same monitor name. / 선택 창과 트랙에 같은 모니터 이름을 부여한다.
     * @param index zero-based monitor position / 0부터 세는 모니터 번호
     * @return display name / 표시 이름 */
    private static String screenName(int index) {
        return "Screen " + (index + 1);
    }

    /** Disposes a dialog on the EDT regardless of which thread ended the request. / 요청을 종료한 스레드에 관계없이 EDT에서 대화 상자를 닫는다. */
    private static final class DisposeDialog implements Runnable {
        /** Dialog to release. / 해제할 대화 상자. */
        private final JDialog dialog;

        /** Stores the window to dismiss. / 닫을 창을 보관한다.
         * @param dialog owned dialog / 소유 대화 상자 */
        DisposeDialog(JDialog dialog) {
            this.dialog = dialog;
        }

        /** Disposes immediately on the EDT and schedules otherwise. / EDT이면 즉시 닫고 다른 스레드면 예약한다. */
        public void run() {
            if (SwingUtilities.isEventDispatchThread()) {
                dialog.dispose();
            } else {
                SwingUtilities.invokeLater(this);
            }
        }
    }
}
