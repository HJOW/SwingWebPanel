package org.duckdns.hjow.swingwebpanel.core;

import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.util.Collections;
import java.util.List;
import java.util.ArrayList;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.NotificationRequest;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Tests the Notifications API and the Java host extension point.
 * <p>
 * Notifications API 와 Java 호스트 확장 지점을 시험한다.
 */
public final class NotificationIntegrationTest {

    /** A panel recording notifications without making a Swing dialog. / Swing 대화상자를 만들지 않고 알림을 기록하는 패널. */
    private static final class RecordingPanel extends SwingWebPanel {
        /** Serialization id. / 직렬화 식별자. */
        private static final long serialVersionUID = 1L;
        /** Requests in display order. / 표시 순서의 요청. */
        final List<NotificationRequest> requests = Collections.synchronizedList(new ArrayList<NotificationRequest>());

        /** Records and confirms the display. / 표시를 기록하고 확정한다. */
        @Override
        protected void showNotification(final NotificationRequest request) {
            requests.add(request);
            request.setCloseAction(new Runnable() {
                /** Records nothing: this test has no UI. / 이 시험에는 UI 가 없으므로 아무것도 하지 않는다. */
                public void run() {
                }
            });
            SwingUtilities.invokeLater(new Runnable() {
                /** Simulates a host that finishes drawing before the show event. / 그리기 뒤 show 이벤트가 오는 호스트를 흉내 낸다. */
                public void run() {
                    request.shown();
                }
            });
        }
    }

    /** Creates the suite. / 시험 모음을 만든다. */
    public NotificationIntegrationTest() {
    }

    /**
     * Permission defaults to denied and an opt-in component gets events, structured-cloned data and host actions.
     * <p>
     * 권한은 거부가 기본이며 선택한 컴포넌트는 이벤트·구조화 복제 자료와 호스트 동작을 받는다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testPermissionEventsAndData() throws Exception {
        final RecordingPanel panel = panel();
        try {
            panel.setContent("<!doctype html><script>document.title=Notification.permission+':'+typeof Notification.requestPermission;"
                    + "try{new Notification('x')}catch(e){window.denied=e.name};</script>", "text/html");
            awaitContains(panel, "denied");
            Check.isTrue(panel.getTitle().contains("denied:function"), "surface: " + panel.getTitle());
            panel.setNotificationsEnabled(true);
            panel.setContent("<!doctype html><script>var log=[],n,d={x:1},sync=true;"
                    + "function note(s){log.push(s);document.title=log.join('|')}"
                    + "Notification.requestPermission(function(p){note('callback:'+p+':'+sync)}).then(function(p){note(p);"
                    + "n=new Notification('제목',{body:'본문',tag:'tag',dir:'ltr',lang:'ko',data:d});d.x=2;"
                    + "n.onshow=function(e){note('show:'+this.title+n.body+n.tag+n.dir+n.lang+n.data.x+':'+e.isTrusted)};"
                    + "n.onclick=function(){note('click')};n.onclose=function(){note('close')};"
                    + "});sync=false;</script>", "text/html");
            String shown = "callback:granted:false|granted|show:제목본문tagltrko1:true";
            awaitTitle(panel, shown);
            awaitCount(panel, 1);
            NotificationRequest request = panel.requests.get(0);
            Check.equal("제목", request.getTitle(), "title");
            Check.equal("본문", request.getBody(), "body");
            request.shown();
            request.clicked();
            awaitTitle(panel, shown + "|click");
            request.close();
            awaitTitle(panel, shown + "|click|close");
            Check.equal(1, panel.requests.size(), "one notification");
        } finally {
            panel.dispose();
        }
    }

    /** Verifies that the default Swing dialog is displayed and closed by script. / 기본 Swing 대화상자가 표시되고 스크립트로 닫히는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testDefaultSwingDialog() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            Check.skip("A display is required for the default notification dialog");
        }
        final SwingWebPanel panel = panelPlain();
        final JFrame[] frame = new JFrame[1];
        final JDialog[] dialog = new JDialog[1];
        try {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Shows the notification owner. / 알림 소유 창을 표시한다. */
                public void run() {
                    frame[0] = new JFrame("Notification API test");
                    frame[0].add(panel);
                    frame[0].setSize(360, 180);
                    frame[0].setVisible(true);
                }
            });
            panel.setNotificationsEnabled(true);
            panel.setContent("<script>var n=new Notification('실제 알림',{body:'<html>알림'});"
                    + "n.onshow=function(){document.title='shown'};n.onclick=function(){n.close()};"
                    + "n.onclose=function(){document.title='closed'}</script>", "text/html");
            awaitTitle(panel, "shown");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Inspects the owned dialog. / 소유 대화상자를 확인한다. */
                public void run() {
                    Window[] windows = frame[0].getOwnedWindows();
                    Check.equal(1, windows.length, "owned dialog count");
                    dialog[0] = (JDialog) windows[0];
                    Check.equal("실제 알림", dialog[0].getTitle(), "dialog title");
                    Check.isTrue(dialog[0].isShowing() && !dialog[0].isModal(), "visible non-modal notification");
                    JPanel buttons = (JPanel) dialog[0].getContentPane().getComponent(1);
                    ((JButton) buttons.getComponent(0)).doClick(0);
                }
            });
            awaitTitle(panel, "closed");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Checks the dialog was disposed. / 대화상자가 해제되었는지 확인한다. */
                public void run() {
                    Check.isFalse(dialog[0].isDisplayable(), "closed dialog is disposed");
                }
            });
        } finally {
            panel.dispose();
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Disposes the test frame. / 시험 창을 해제한다. */
                public void run() {
                    if (frame[0] != null) {
                        frame[0].dispose();
                    }
                }
            });
        }
    }

    /**
     * Permission and close are per component and a page navigation cannot finish a stale request.
     * <p>
     * 권한과 닫기는 컴포넌트별이며 페이지 이동 후 오래된 요청을 끝낼 수 없다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testComponentPermissionAndNavigation() throws Exception {
        RecordingPanel one = panel();
        SwingWebPanel two = panelPlain();
        try {
            two.setContent("<script>document.title=Notification.permission</script>", "text/html");
            awaitTitle(two, "denied");
            one.setNotificationsEnabled(true);
            one.setContent("<script>var n=new Notification('old');n.onshow=function(){document.title='old:show'};"
                    + "n.onclick=function(){document.title='old:click'}</script>", "text/html");
            awaitTitle(one, "old:show");
            NotificationRequest old = one.requests.get(0);
            one.setContent("<title>new</title>", "text/html");
            awaitTitle(one, "new");
            old.clicked();
            Thread.sleep(100);
            Check.equal("new", one.getTitle(), "stale notification does not run the old page");
        } finally {
            one.dispose();
            two.dispose();
        }
    }

    /** Creates a recording panel. / 기록 패널을 만든다. */
    private static RecordingPanel panel() throws Exception {
        final RecordingPanel[] result = new RecordingPanel[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Creates on the EDT. / EDT에서 만든다. */
            public void run() { result[0] = new RecordingPanel(); }
        });
        return result[0];
    }

    /** Creates an ordinary panel. / 일반 패널을 만든다. */
    private static SwingWebPanel panelPlain() throws Exception {
        final SwingWebPanel[] result = new SwingWebPanel[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Creates on the EDT. / EDT에서 만든다. */
            public void run() { result[0] = new SwingWebPanel(); }
        });
        return result[0];
    }

    /** Waits for the exact title. / 정확한 제목을 기다린다. */
    private static void awaitTitle(SwingWebPanel panel, String expected) throws Exception {
        long end = System.currentTimeMillis() + 15000;
        // 비동기 스크립트가 기대한 제목을 설정할 때까지 반복한다.
        while (System.currentTimeMillis() < end) {
            if (expected.equals(panel.getTitle())) return;
            Thread.sleep(10);
        }
        throw new AssertionError("expected " + expected + " but " + panel.getTitle());
    }

    /** Waits for a title fragment. / 제목 일부를 기다린다. */
    private static void awaitContains(SwingWebPanel panel, String part) throws Exception {
        long end = System.currentTimeMillis() + 15000;
        // 제목에 기대한 문자열이 나타날 때까지 반복한다.
        while (System.currentTimeMillis() < end) {
            if (panel.getTitle().indexOf(part) >= 0) return;
            Thread.sleep(10);
        }
        throw new AssertionError("missing " + part + " in " + panel.getTitle());
    }

    /** Waits for the host request count. / 호스트 요청 수를 기다린다. */
    private static void awaitCount(RecordingPanel panel, int count) throws Exception {
        long end = System.currentTimeMillis() + 15000;
        // EDT가 요청을 기록할 때까지 반복한다.
        while (System.currentTimeMillis() < end) {
            if (panel.requests.size() == count) return;
            Thread.sleep(10);
        }
        throw new AssertionError("expected requests " + count + " but " + panel.requests.size());
    }
}
