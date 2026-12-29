package org.duckdns.hjow.swingwebpanel.desktopapp.ui;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.desktopapp.model.Settings;
import org.duckdns.hjow.swingwebpanel.desktopapp.model.SettingsStore;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Starts a real window with the bridge disabled on disk. / 저장한 브리지 끄기 설정으로 실제 창을 시작한다. */
public final class DisabledBridgeTest extends WindowCase {
    /** Creates the suite. / 시험 모음을 만든다. */
    public DisabledBridgeTest() { }

    /** Writes an independent media preference. / 미디어 설정을 독립적으로 기록한다.
     * @throws Exception on write failure / 쓰기 실패 시 */
    protected void prepareHome() throws Exception {
        Settings settings = new Settings();
        settings.set(Settings.NATIVE_BRIDGE, "false");
        settings.set(Settings.VIDEO_PLAYBACK, "true");
        new SettingsStore(home).save(settings);
    }

    /** Checks startup and the settings dialog without a native probe.
     * 네이티브 탐색 없이 시작과 설정 창을 확인한다.
     * @throws Exception on Swing failure / Swing 실패 시 */
    public void testDisabledBridgeStartup() throws Exception {
        if (skipped()) {
            return;
        }
        onEdt(new Runnable() {
            /** Opens settings and commits the original policy. / 설정 창을 열고 원래 정책을 저장한다. */
            public void run() {
                Check.isFalse(window.getPanel().isNativeBridgeEnabled(), "first tab");
                window.showSettings().accept();
                SwingWebPanel panel = window.newTab(null, false).getPanel();
                Check.isFalse(panel.isNativeBridgeEnabled(), "new tab");
                Check.equal(Boolean.valueOf(SwingWebPanel.isVideoModuleAvailable(false)),
                        Boolean.valueOf(panel.isVideoModuleEnabled()), "only Java video allowed");
                Check.isTrue(app.getSettings().getBoolean(Settings.VIDEO_PLAYBACK), "video permission retained");
            }
        });
    }
}
