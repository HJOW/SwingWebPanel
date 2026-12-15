package org.duckdns.hjow.swingwebpanel.media.capture;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Mixer;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Catalog;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Device;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks real Java Sound discovery without requesting audio input. / 오디오 입력 요청 없이 실제 Java Sound 탐색을 확인한다. */
public final class JavaSoundDeviceCatalogTest {
    /** Creates the regression suite. / 회귀 시험 모음을 만든다. */
    public JavaSoundDeviceCatalogTest() {
    }

    /** Confirms discovery has no device-opening side effect. / 탐색에 따른 장치 개방이 없는지 확인한다.
     * @throws Exception if the catalog cannot be queried / 장치 목록을 조회할 수 없을 때 */
    public void testJavaSoundCaptureCatalog() throws Exception {
        Set<Mixer.Info> previouslyClosed = new HashSet<Mixer.Info>();
        for (Mixer.Info info : AudioSystem.getMixerInfo()) { // 시스템의 처음 믹서 개방 상태를 보관한다.
            if (!AudioSystem.getMixer(info).isOpen()) {
                previouslyClosed.add(info);
            }
        }
        Catalog catalog = (Catalog) JavaSoundCapture.INSTANCE;
        List<Device> devices = catalog.listDevices();
        Set<String> keys = new HashSet<String>();
        for (Device device : devices) { // 탐색된 마이크마다 고유한 공급자 키가 있어야 한다.
            Check.isTrue(!device.isCamera(), "Java Sound reports microphone inputs");
            Check.isTrue(keys.add(device.getKey()), "catalog device keys are unique");
        }
        for (Mixer.Info info : previouslyClosed) { // 탐색 후에도 닫혀 있던 믹서가 닫혀 있어야 한다.
            Check.isTrue(!AudioSystem.getMixer(info).isOpen(), "discovery does not open a mixer");
        }
        Check.isTrue(catalog.listDevices() != devices, "the provider returns a new snapshot");
    }
}
