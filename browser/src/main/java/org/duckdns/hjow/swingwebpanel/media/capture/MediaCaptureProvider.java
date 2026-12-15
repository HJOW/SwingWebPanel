package org.duckdns.hjow.swingwebpanel.media.capture;

import java.awt.image.BufferedImage;
import java.io.Closeable;
import java.io.IOException;
import java.util.List;
import javax.sound.sampled.AudioFormat;

/**
 * Supplies explicitly granted local capture devices to a component. Factories run on a capture worker.
 * Return null when a kind is unavailable, or throw IOException when a device fails to open.
 * / 명시적으로 허용한 로컬 캡처 장치를 컴포넌트에 제공한다. 팩터리는 캡처 작업자에서 실행한다.
 * 종류에 해당하는 장치가 없으면 null을 반환하고, 장치를 열 수 없으면 IOException을 던진다.
 */
public interface MediaCaptureProvider {
    /** Opens an independent audio input. / 독립된 오디오 입력을 연다.
     * @return live audio input or null / 실시간 오디오 입력 또는 null
     * @throws IOException if an available device cannot be opened / 사용 가능한 장치를 열 수 없을 때 */
    Audio openAudio() throws IOException;

    /** Opens an independent video input. / 독립된 비디오 입력을 연다.
     * @return live video input or null / 실시간 비디오 입력 또는 null
     * @throws IOException if an available device cannot be opened / 사용 가능한 장치를 열 수 없을 때 */
    Video openVideo() throws IOException;

    /** Optional device discovery for providers that can list devices without opening them. / 장치를 열지 않고 목록을 제공할 수 있는 공급자의 선택적 탐색 기능. */
    interface Catalog extends MediaCaptureProvider {
        /** Lists microphone and camera sources, with each default before the other sources of its kind. /
         * 마이크와 카메라 입력을 나열한다. 종류마다 기본 장치를 먼저 놓는다.
         * @return independent snapshot of available sources / 사용 가능한 입력의 독립 스냅샷
         * @throws IOException if device discovery fails / 장치 탐색에 실패하면 */
        List<Device> listDevices() throws IOException;
    }

    /** Identifies a provider's discoverable microphone or camera. / 공급자가 탐색할 수 있는 마이크나 카메라를 식별한다. */
    final class Device {
        /** Whether this is a video source. / 비디오 입력인지 여부. */
        private final boolean camera;
        /** Provider-local key for a device that remains connected. / 연결을 유지하는 장치의 공급자 내부 키. */
        private final String key;
        /** Shared physical device key when available. / 알 수 있다면 여러 입력이 공유하는 물리 장치 키. */
        private final String group;
        /** Human-readable device name. / 사람이 읽을 수 있는 장치 이름. */
        private final String label;

        /** Records a discoverable input without acquiring its handle. / 장치를 열지 않고 탐색할 수 있는 입력을 보관한다.
         * @param camera true for camera, false for microphone / 카메라는 true, 마이크는 false
         * @param key stable nonempty key within the provider for this kind / 해당 종류에서 쓸 공급자 내부의 비어 있지 않은 고정 키
         * @param group stable physical device key or null if unavailable / 한 물리 장치의 고정 키 또는 알 수 없으면 null
         * @param label human-readable device name, optionally empty / 표시할 장치 이름. 비어 있어도 된다 */
        public Device(boolean camera, String key, String group, String label) {
            if (key == null || key.length() == 0) {
                throw new IllegalArgumentException("Media device key is empty");
            }
            this.camera = camera;
            this.key = key;
            this.group = group == null ? "" : group;
            this.label = label == null ? "" : label;
        }

        /** Returns whether this device supplies video. / 이 장치가 영상을 제공하는지 확인한다. */
        public boolean isCamera() {
            return camera;
        }

        /** Gives the provider-local key for identity comparisons. / 동일 장치 확인에 쓰는 공급자 내부 키를 반환한다. */
        public String getKey() {
            return key;
        }

        /** Returns the device grouping key or an empty string if it is unknown. / 같은 장치의 묶음 키를 반환한다. 알 수 없으면 빈 문자열을 반환한다. */
        public String getGroup() {
            return group;
        }

        /** Returns the device name for an authorized document. / 승인된 문서에 제공할 장치 이름을 반환한다. */
        public String getLabel() {
            return label;
        }
    }

    /** Input lifetime shared by each set of cloned tracks. / 복제 트랙 집합이 공유하는 입력 수명. */
    interface Input extends Closeable {
        /** Gives the label shown after capture was granted. / 캡처 권한 부여 후 표시할 이름을 반환한다.
         * @return stable label or an empty string / 고정 이름 또는 빈 문자열 */
        String getLabel();

        /** Closes the source, promptly unblocking any pending read. Repeated calls must be safe. /
         * 입력을 닫고 대기 중인 읽기를 즉시 깨운다. 반복 호출은 안전해야 한다. */
        void close();
    }

    /** Raw audio input with one fixed PCM format. / 고정된 PCM 형식을 사용하는 원시 오디오 입력. */
    interface Audio extends Input {
        /** Gets the fixed PCM format without reading the device. / 장치를 읽지 않고 고정 PCM 형식을 반환한다.
         * @return PCM format with a positive sample rate and frame size / 양수 샘플 레이트 및 프레임 크기를 가진 PCM 형식 */
        AudioFormat getFormat();

        /** Waits for PCM samples or for the source to end. / PCM 샘플 또는 입력 종료를 기다린다.
         * @param target byte buffer with space for complete frames / 완전한 프레임을 받을 공간이 있는 바이트 버퍼
         * @return positive whole-frame byte count, or minus one at end / 완전한 프레임 바이트의 양수 합계 또는 종료 시 -1
         * @throws IOException if reading fails / 읽기에 실패했을 때 */
        int read(byte[] target) throws IOException;
    }

    /** Raw video input supplied by an application. / 응용 프로그램에서 제공하는 원시 비디오 입력. */
    interface Video extends Input {
        /** Waits for the next newly captured picture. Keep the returned picture immutable. / 다음 캡처 화면을 기다린다. 반환한 화면은 변경하지 않는다.
         * @return a picture or null when the source ends / 화면 또는 입력이 끝나면 null
         * @throws IOException if reading fails / 읽기에 실패했을 때 */
        BufferedImage readFrame() throws IOException;
    }

    /** Authorized display input with known output settings. / 출력 설정을 알 수 있는 허용된 화면 입력. */
    interface Display extends Video {
        /** Returns the output width in pixels. / 픽셀 단위의 출력 너비를 반환한다.
         * @return fixed output width / 고정 출력 너비 */
        int getWidth();

        /** Returns the output height in pixels. / 픽셀 단위의 출력 높이를 반환한다.
         * @return fixed output height / 고정 출력 높이 */
        int getHeight();

        /** Returns the target frame rate. / 목표 프레임 빈도를 반환한다.
         * @return frames per second / 초당 프레임 수 */
        double getFrameRate();

        /** Returns the kind of selected display surface. / 선택한 공유 화면의 종류를 반환한다.
         * @return monitor, window or browser / monitor, window 또는 browser */
        String getDisplaySurface();
    }
}
