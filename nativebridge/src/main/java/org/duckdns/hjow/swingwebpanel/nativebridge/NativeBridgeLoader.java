package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URL;
import java.util.Properties;
import java.util.jar.JarFile;

/** Loads only the verified library beside this class. One attempt per class loader.
 * 이 클래스와 함께 배포한 라이브러리만 검증하여 클래스 로더당 한 번 로딩한다. */
class NativeBridgeLoader {
    /** Shared initialization result. / 공통 초기화 결과를 보존한다. */
    static final NativeBridgeLoader INSTANCE = new NativeBridgeLoader();
    /** Set after the first attempt. / 첫 시도가 끝나면 설정한다. */
    private boolean attempted;
    /** Failure message for diagnostics, null on success. / 진단용 실패 메시지이며 성공 시 null이다. */
    private String failure;

    /** Creates an uninitialized loader. / 초기화 전의 로더를 만든다. */
    NativeBridgeLoader() { }

    /** Returns a stable error, or null when the native ABI is ready.
     * 네이티브 ABI 준비가 끝나면 null, 실패하면 같은 오류 메시지를 반환한다.
     * @param path selected resource / 선택 자원
     * @return failure or null / 실패 사유 또는 null */
    synchronized String initialize(String path) {
        if (attempted) {
            return failure;
        }
        try {
            // 외부 문자열을 파일 경로로 사용하지 않는다.
            if (!NativeLibraryImage.paths().contains(path)) {
                throw new IOException("Unsupported native target");
            }
            URL url = NativeBridgeLoader.class.getProtectionDomain().getCodeSource().getLocation();
            if (!"file".equals(url.getProtocol())) {
                throw new IOException("Expected a local bridge module");
            }
            File source = new File(url.toURI());
            byte[] data;
            Properties index;
            // 다른 JAR에서 같은 이름의 자원을 대신 제공할 수 없게 출처를 고정한다.
            if (source.isDirectory()) {
                index = NativeLibraryImage.index(new FileInputStream(new File(source, NativeLibraryImage.INDEX)));
                data = NativeLibraryImage.read(new FileInputStream(new File(source, path)));
            } else {
                JarFile jar = new JarFile(source);
                try {
                    index = NativeLibraryImage.index(jar.getInputStream(jar.getJarEntry(NativeLibraryImage.INDEX)));
                    data = NativeLibraryImage.read(jar.getInputStream(jar.getJarEntry(path)));
                } finally {
                    jar.close();
                }
            }
            NativeLibraryImage.verify(path, data, index);
            extract(path, data, index);
        } catch (Exception ex) {
            failure = ex.toString();
        } catch (LinkageError ex) {
            failure = ex.toString();
        }
        attempted = true;
        return failure;
    }

    /** Selects an owner directory for extracted files. / 추출 파일 전용 사용자 디렉터리를 선택한다.
     * @return private directory / 전용 디렉터리
     * @throws IOException when no private home is available / 사용자 경로가 없을 때 */
    File directory() throws IOException {
        String home = System.getProperty("user.home");
        if (home == null || !new File(home).isAbsolute()) {
            throw new IOException("No user home for native extraction");
        }
        return new File(new File(home).getCanonicalFile(), ".swingwebpanel-native");
    }

    /** Writes a fresh file, checks it again and verifies the ABI returned by JNI.
     * 새 파일에 쓰고 다시 검사한 뒤 JNI가 보고하는 ABI를 확인한다.
     * @param path resource path / 자원 경로
     * @param data validated image / 검사한 바이너리
     * @param index expected digests / 기대 해시 목록
     * @throws IOException on extraction or ABI errors / 추출이나 ABI 오류 시 */
    private void extract(String path, byte[] data, Properties index) throws IOException {
        boolean windows = path.endsWith(".dll");
        File root = directory();
        if ((!root.mkdir() && !root.isDirectory()) || !root.equals(root.getCanonicalFile())) {
            throw new IOException("Invalid native extraction directory");
        }
        // 서로 다른 Linux JVM의 권한 변경과 정리가 경합하지 않게 고유 디렉터리를 사용한다.
        File dir = windows ? root : new File(root, java.util.UUID.randomUUID().toString());
        if (!windows && !dir.mkdir()) {
            throw new IOException("Cannot create native extraction directory");
        }
        try {
            writeAndLink(path, data, index, dir, windows);
        } finally {
            if (!windows && !dir.delete()) {
                dir.deleteOnExit();
            }
        }
    }

    /** Restricts access before writing the library.
     * 라이브러리 기록 전에 접근 권한을 제한한다.
     * @param path resource path / 자원 경로
     * @param data validated image / 검증한 내용
     * @param index digest list / 해시 목록
     * @param dir extraction directory / 추출 디렉터리
     * @param windows Windows file locking policy / 윈도우 잠금 정책
     * @throws IOException on write or verification failure / 기록 또는 검증 실패 시 */
    private void writeAndLink(String path, byte[] data, Properties index, File dir, boolean windows) throws IOException {
        // Windows에서는 개인 프로필의 ACL을 상속한다. Linux에서는 다른 사용자의 접근을 막는다.
        if (!windows && !(dir.setReadable(false, false) && dir.setWritable(false, false)
                && dir.setExecutable(false, false) && dir.setReadable(true, true)
                && dir.setWritable(true, true) && dir.setExecutable(true, true))) {
            throw new IOException("Cannot restrict native directory permissions");
        }
        if (windows) {
            removeExpired(dir);
        }
        File file = File.createTempFile("swpbridge-", windows ? ".dll" : ".so", dir);
        try {
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(data);
            } finally {
                out.close();
            }
            NativeLibraryImage.verify(path, NativeLibraryImage.read(new FileInputStream(file)), index);
            String expected = "1:" + path.substring("native/".length(), path.lastIndexOf('/'));
            if (!expected.equals(link(file))) {
                throw new IOException("Unexpected native ABI, expected " + expected);
            }
        } finally {
            // 사용 중인 DLL은 삭제할 수 없으므로 종료 시와 다음 실행 때 다시 정리한다.
            if (!file.delete()) {
                file.deleteOnExit();
            }
        }
    }

    /** Retries removal of old, unlocked bridge DLLs only.
     * 오래된 브리지 DLL 중 잠금이 풀린 파일의 삭제만 다시 시도한다.
     * @param dir extraction directory / 추출 디렉터리 */
    private static void removeExpired(File dir) {
        File[] files = dir.listFiles();
        long cutoff = System.currentTimeMillis() - 86400000L;
        if (files != null) {
            // 다른 프로세스가 준비 중인 새 파일과 사용자가 둔 파일은 건드리지 않는다.
            for (File file : files) {
                if (file.getName().matches("swpbridge-[0-9]+[.]dll") && file.isFile() && file.lastModified() < cutoff) {
                    file.delete();
                }
            }
        }
    }

    /** Loads the extracted library and queries its compiled identity.
     * 추출한 라이브러리를 로드하고 빌드한 대상 이름을 조회한다.
     * @param file verified file / 검증한 파일
     * @return ABI and target / ABI와 대상 */
    String link(File file) {
        System.load(file.getAbsolutePath());
        return identify();
    }

    /** Reports the native ABI version and target. / 네이티브 ABI 버전과 대상을 반환한다.
     * @return compiled identity / 빌드한 식별자 */
    private static native String identify();

    /** Creates a hardware-backed offscreen framebuffer on the calling thread.
     * 호출 스레드에 하드웨어 가속 화면 버퍼를 만든다.
     * @param major requested ES version / 요청할 ES 주 버전
     * @param width pixel width / 화소 너비
     * @param height pixel height / 화소 높이
     * @return device report or failure / 장치 정보 또는 실패 사유 */
    static native String gpuOpen(int major, int width, int height);

    /** Resizes the drawing buffer without replacing its context. / 컨텍스트를 유지하며 버퍼 크기를 바꾼다.
     * @param width pixel width / 화소 너비
     * @param height pixel height / 화소 높이
     * @return true on success / 성공 시 참 */
    static native boolean gpuResize(int width, int height);

    /** Sets the bottom-origin clipping rectangle. / 아래를 기준으로 자르기 영역을 설정한다.
     * @param enabled whether to clip / 자르기 여부
     * @param x left offset / 왼쪽 위치
     * @param y bottom offset / 아래쪽 위치
     * @param width rectangle width / 영역 너비
     * @param height rectangle height / 영역 높이
     * @return true on success / 성공 시 참 */
    static native boolean gpuScissor(boolean enabled, int x, int y, int width, int height);

    /** Clears the current target. / 현재 그리기 대상을 지운다.
     * @param red red component / 빨강
     * @param green green component / 초록
     * @param blue blue component / 파랑
     * @param alpha alpha component / 투명도
     * @return true on success / 성공 시 참 */
    static native boolean gpuClear(float red, float green, float blue, float alpha);

    /** Copies the current target in Swing row order. / 현재 대상을 Swing 행 순서로 복사한다.
     * @param argb destination / 대상 배열
     * @return true on success / 성공 시 참 */
    static native boolean gpuRead(int[] argb);

    /** Runs a graphics operation on the owning thread. / 소유 스레드에서 그래픽 명령을 실행한다.
     * @param operation command number / 명령 번호
     * @param values input and output / 입력과 출력
     * @param data optional binary data / 선택 바이너리 자료
     * @param text optional source / 선택 원문
     * @return device status / 장치 상태 */
    static native int gpuCommand(int operation, int[] values, byte[] data, String text);

    /** Reads an object diagnostic. / 객체 진단을 읽는다.
     * @param program program or shader / 프로그램 또는 셰이더
     * @param id object name / 객체 이름
     * @return diagnostic / 진단 */
    static native String gpuLog(boolean program, int id);

    /** Releases the current GPU context and its objects. / 현재 GPU 컨텍스트와 객체를 해제한다. */
    static native void gpuClose();

    /** Queries system decoder registration independently of graphics.
     * 그래픽과 독립적으로 시스템 디코더 등록을 확인한다.
     * @return media decoder flags, zero if unavailable / 디코더 비트 또는 미지원 시 0 */
    static int decoderFlags() {
        String path = new SystemBridge().libraryResource();
        if (path == null || INSTANCE.initialize(path) != null) {
            return 0;
        }
        try {
            return path.startsWith("native/windows-") ? windowsDecoders() : linuxDecoders();
        } catch (LinkageError unavailable) {
            return 0;
        }
    }

    /** Enumerates installed Media Foundation decoders. / 설치된 Media Foundation 디코더를 열거한다.
     * @return supported subtype bits / 지원 입력 형식 비트 */
    private static native int windowsDecoders();

    /** Checks the GStreamer 1.x registry. / GStreamer 1.x 등록 상태를 확인한다.
     * @return decoder and container flags / 디코더와 컨테이너 비트 */
    private static native int linuxDecoders();

    /** Opens a GStreamer reader on the owner thread. / 소유 스레드에서 GStreamer 판독기를 연다.
     * @param data encoded memory or null / 메모리 입력 또는 null
     * @param path UTF-8 spool path or null / UTF-8 임시 파일 경로 또는 null
     * @param metadata dimensions, duration, sample rate and channels / 크기, 시간, 표본율과 채널 수
     * @return status code / 결과 코드 */
    static native int linuxOpen(byte[] data, byte[] path, long[] metadata);

    /** Fetches one BGRx frame. / BGRx 영상 한 장을 읽는다.
     * @param time ticks of 100 ns / 100 ns 단위의 시각
     * @param pixels RGB destination / RGB 대상
     * @return status code / 결과 코드 */
    static native int linuxFrame(long time, int[] pixels);

    /** Reads interleaved stereo samples. / 교차 스테레오 샘플을 읽는다.
     * @param position first sample frame / 첫 샘플 프레임
     * @param output whole PCM block / PCM 블록 전체
     * @return status code / 결과 코드 */
    static native int linuxAudio(long position, byte[] output);

    /** Stops the thread's pipelines. / 현재 스레드의 파이프라인을 종료한다. */
    static native void linuxClose();

    /** Opens a memory or file resource on the owning thread.
     * 소유 스레드에서 메모리나 파일 자원을 연다.
     * @param data memory bytes or null / 메모리 바이트 또는 null
     * @param file spool path or null / 임시 파일 경로 또는 null
     * @param metadata dimensions, duration, audio format and optional input depth at index 5
     * / 출력 크기, 길이, 음성 형식 및 선택적인 색 깊이 입력(인덱스 5)
     * @return system status / 시스템 상태 */
    static native int windowsOpen(byte[] data, String file, long[] metadata);

    /** Reads RGB rows at a presentation time. / 표시 시각의 RGB 행을 읽는다.
     * @param time time in 100 ns units / 100 ns 단위 시각
     * @param pixels destination array / 대상 배열
     * @return system status / 시스템 상태 */
    static native int windowsFrame(long time, int[] pixels);

    /** Reads interleaved PCM at the given audio frame. / 지정한 프레임부터 채널 교차 PCM을 읽는다.
     * @param position first sample frame / 첫 샘플 프레임
     * @param output destination bytes / 대상 바이트
     * @param offset byte offset / 바이트 시작점
     * @param length aligned byte count / 프레임 정렬한 바이트 수
     * @return system status / 시스템 상태 */
    static native int windowsAudio(long position, byte[] output, int offset, int length);

    /** Releases the reader on the owning thread. / 소유 스레드에서 판독기를 해제한다. */
    static native void windowsClose();

    /** Switches Media Foundation video streams. / Media Foundation 영상 스트림을 전환한다.
     * @param index video ordinal / 영상 순번
     * @param metadata output dimensions / 출력 크기
     * @return status code / 상태 코드 */
    static native int windowsSelect(int index, long[] metadata);

    /** Switches GStreamer video pads. / GStreamer 영상 패드를 전환한다.
     * @param index video ordinal / 영상 순번
     * @param metadata output dimensions / 출력 크기
     * @return status code / 상태 코드 */
    static native int linuxSelect(int index, long[] metadata);
}
