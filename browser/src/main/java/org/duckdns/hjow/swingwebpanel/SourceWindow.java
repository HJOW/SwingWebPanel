package org.duckdns.hjow.swingwebpanel;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Window;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.WindowConstants;

/** Presents an original source snapshot in a modeless window. / 수신 원문 스냅샷을 비모달 창에 표시한다. */
final class SourceWindow extends JDialog {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;
    /** The reusable source view. / 재사용 가능한 원문 보기. */
    private final SourceView view;

    /** Creates the source window without showing it. / 원문 보기 창을 만든다. 아직 표시하지 않는다.
     * @param owner parent window, if any / 부모 창. 없을 수 있음
     * @param url committed address / 확정 주소
     * @param type committed media type / 확정 MIME 타입
     * @param original received source text / 수신 원문 */
    SourceWindow(Window owner, String url, String type, String original) {
        super(owner, SourceView.text("Source of ", "소스 보기 ") + url, Dialog.ModalityType.MODELESS);
        setName("source-window");
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JLabel info = new JLabel(url + "   " + type + "   " + original.length() + SourceView.text(" characters", "자"));
        info.setName("source-info");
        info.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        view = new SourceView(original);
        add(info, BorderLayout.NORTH);
        add(view, BorderLayout.CENTER);
        setSize(760, 560);
        setLocationRelativeTo(owner);
    }

    /** Stops view tasks and releases the native peer. / 표시 작업을 멈추고 창 자원을 해제한다. */
    public void dispose() {
        view.close();
        super.dispose();
    }
}
