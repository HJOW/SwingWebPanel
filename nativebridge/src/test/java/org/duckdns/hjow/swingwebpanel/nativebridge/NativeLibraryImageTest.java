package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises the same packaging check as Maven. / Maven 배포 검사에 잘못된 JAR를 입력한다. */
public final class NativeLibraryImageTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public NativeLibraryImageTest() { }

    /** Tests wrong machines, duplicate entries, missing entries and stale hashes.
     * 기계 형식과 해시 불일치, 중복과 누락을 확인한다.
     * @throws Exception for test setup failures / 시험 준비 실패 시 */
    public void testBridgeBundle() throws Exception {
        checkInvalid("missing", "Missing entries");
        checkInvalid("duplicate", "duplicate entry");
        checkInvalid("corrupt", "Invalid native library");
        // 네 대상 각각에서 다른 프로세스의 기계 형식을 거부한다.
        for (String path : NativeLibraryImage.paths()) {
            byte[] data = bytes(path);
            Check.isTrue(NativeLibraryImage.matches(path, data), path);
            String other = path.contains("arm64") ? path.replace("arm64", "x64") : path.replace("x64", "arm64");
            Check.isFalse(NativeLibraryImage.matches(other, data), other);
            Check.isFalse(NativeLibraryImage.matches(path, new byte[63]), "truncated");
        }
    }

    /** Returns a library resource. / 내장 자원을 읽는다.
     * @param path resource name / 자원 이름
     * @return complete bytes / 전체 내용
     * @throws IOException if missing / 누락 시 */
    private static byte[] bytes(String path) throws IOException {
        return NativeLibraryImage.read(NativeLibraryImageTest.class.getResourceAsStream("/" + path));
    }

    /** Builds a deliberately invalid jar and requires a specific failure.
     * 잘못된 JAR를 만들어 해당 사유로 거부하는지 확인한다.
     * @param mode defect to inject / 입력 결함
     * @param message expected reason / 기대 사유
     * @throws Exception on fixture failure / 자료 생성 실패 시 */
    private static void checkInvalid(String mode, String message) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        JarOutputStream jar = new JarOutputStream(buffer);
        String index = NativeLibraryImage.INDEX;
        jar.putNextEntry(new JarEntry(index));
        jar.write(bytes(index));
        // 실제 배포 자료에서 한 항목만 바꾼다.
        for (String path : NativeLibraryImage.paths()) {
            byte[] data = bytes(path);
            if (path.contains("linux-x64")) {
                if ("missing".equals(mode)) {
                    continue;
                }
                if ("corrupt".equals(mode)) {
                    data[data.length - 1] ^= 1;
                }
            }
            jar.putNextEntry(new JarEntry(path));
            jar.write(data);
        }
        if ("duplicate".equals(mode)) {
            jar.putNextEntry(new JarEntry(index.replace("properties", "propertieX")));
        }
        jar.close();
        byte[] content = buffer.toByteArray();
        // JarOutputStream은 중복 이름을 막으므로 길이가 같은 임시 이름으로 만든 뒤 교체한다.
        if ("duplicate".equals(mode)) {
            content = new String(content, "ISO-8859-1").replace(index.replace("properties", "propertieX"), index).getBytes("ISO-8859-1");
        }
        File file = File.createTempFile("bridge-bundle", ".jar");
        try {
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(content);
            } finally {
                out.close();
            }
            try {
                NativeLibraryImage.main(new String[] { file.getPath() });
                Check.fail(mode);
            } catch (IOException ex) {
                Check.isTrue(ex.getMessage().indexOf(message) >= 0, ex.toString());
            }
        } finally {
            file.delete();
        }
    }
}
