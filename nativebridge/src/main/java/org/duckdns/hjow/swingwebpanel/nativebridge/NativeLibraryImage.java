package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Checks the packaged library bytes before extraction and during packaging.
 * 내장 라이브러리를 추출하기 전과 배포 JAR 조립 시에 같은 기준으로 검사한다.
 */
final class NativeLibraryImage {
    /** Digest list generated from the four input files. / 네 입력 파일에서 만든 해시 목록이다. */
    static final String INDEX = "META-INF/swpbridge.properties";
    /** Allowed process targets. / 허용하는 프로세스 대상이다. */
    private static final String[] TARGETS = { "windows-x64", "windows-arm64", "linux-x64", "linux-arm64" };

    /** Utility class. / 유틸리티 클래스다. */
    private NativeLibraryImage() { }

    /** Consumes a bounded library stream and closes it.
     * 크기를 제한하여 라이브러리 스트림을 읽고 닫는다.
     * @param stream resource stream / 자원 스트림
     * @return complete bytes / 전체 바이트
     * @throws IOException for absent or oversized inputs / 누락 또는 크기 초과 시 */
    static byte[] read(InputStream stream) throws IOException {
        if (stream == null) {
            throw new IOException("Missing native library");
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] block = new byte[16384];
            int n;
            // 잘못 조립된 자원으로 힙을 소진하지 않게 상한을 둔다.
            while ((n = stream.read(block)) != -1) {
                if (out.size() + n > 64 * 1024 * 1024) {
                    throw new IOException("Native library too large");
                }
                out.write(block, 0, n);
            }
            return out.toByteArray();
        } finally {
            stream.close();
        }
    }

    /** Interprets an unsigned little-endian word. / 부호 없는 리틀 엔디언 워드를 읽는다.
     * @param data header bytes / 헤더 바이트
     * @param pos byte offset / 시작 위치
     * @return unsigned word / 부호 없는 값 */
    private static int word(byte[] data, int pos) {
        return (data[pos] & 255) | ((data[pos + 1] & 255) << 8);
    }

    /** Validates the machine, bitness and dynamic library flags.
     * 기계 형식과 비트 수, 동적 라이브러리 표시를 확인한다.
     * @param path library resource / 라이브러리 자원
     * @param data complete bytes / 전체 바이트
     * @return whether the header matches / 헤더 일치 여부 */
    static boolean matches(String path, byte[] data) {
        if (data.length < 64) {
            return false;
        }
        boolean arm = path.indexOf("-arm64/") >= 0;
        // DOS 헤더 끝의 PE 위치를 먼저 범위 검사한다.
        if (path.startsWith("native/windows-")) {
            int pos = word(data, 60) | (word(data, 62) << 16);
            return word(data, 0) == 0x5a4d && pos >= 64 && pos <= data.length - 26
                    && word(data, pos) == 0x4550 && word(data, pos + 2) == 0
                    && word(data, pos + 4) == (arm ? 0xaa64 : 0x8664)
                    && (word(data, pos + 22) & 0x2000) != 0 && word(data, pos + 24) == 0x20b;
        }
        // ELF64 리틀 엔디언 공유 객체만 받는다.
        return path.startsWith("native/linux-") && word(data, 0) == 0x457f && word(data, 2) == 0x464c
                && data[4] == 2 && data[5] == 1 && word(data, 16) == 3 && word(data, 18) == (arm ? 183 : 62);
    }

    /** Checks a resource against its digest and header.
     * 내장 자원을 해시와 헤더로 검사한다.
     * @param path resource name / 자원 이름
     * @param data library image / 라이브러리 내용
     * @param index digest list / 해시 목록
     * @throws IOException for a mismatched library / 일치하지 않는 경우 */
    static void verify(String path, byte[] data, Properties index) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder hex = new StringBuilder();
            // 선행 0을 보존하여 두 자리씩 비교한다.
            for (byte b : digest) {
                hex.append(Character.forDigit((b & 255) >>> 4, 16)).append(Character.forDigit(b & 15, 16));
            }
            if (!matches(path, data) || !hex.toString().equals(index.getProperty(path))) {
                throw new IOException("Invalid native library: " + path);
            }
        } catch (NoSuchAlgorithmException ex) {
            throw new IOException(ex);
        }
    }

    /** Reads and closes the digest index. / 해시 목록을 읽고 닫는다.
     * @param stream index resource / 목록 자원
     * @return digest properties / 해시 속성
     * @throws IOException for a missing index / 목록이 없을 때 */
    static Properties index(InputStream stream) throws IOException {
        if (stream == null) {
            throw new IOException("Missing native library index");
        }
        try {
            Properties result = new Properties();
            result.load(stream);
            return result;
        } finally {
            stream.close();
        }
    }

    /** Returns the set of required library paths.
     * 필요한 라이브러리 경로 집합을 만든다.
     * @return new set of resource names / 새 자원 이름 집합 */
    static Set<String> paths() {
        Set<String> paths = new HashSet<String>();
        // 플랫폼마다 올바른 파일 이름을 요구한다.
        for (String target : TARGETS) {
            paths.add("native/" + target + (target.startsWith("windows") ? "/swpbridge.dll" : "/libswpbridge.so"));
        }
        return paths;
    }

    /** Checks the final artifact before Maven distributes it.
     * Maven이 배포하기 전에 최종 파일을 검사한다.
     * @param args packaged jar path / 배포 JAR 경로
     * @throws IOException for duplicate, missing or invalid entries / 중복·누락·손상 시 */
    public static void main(String[] args) throws IOException {
        JarFile jar = new JarFile(new File(args[0]));
        try {
            Set<String> missing = paths();
            missing.add(INDEX);
            Enumeration<JarEntry> entries = jar.entries();
            // 같은 이름의 엔트리가 두 번 나오면 두 번째 제거가 실패한다.
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String path = entry.getName();
                if (!entry.isDirectory() && (path.startsWith("native/") || INDEX.equals(path)) && !missing.remove(path)) {
                    throw new IOException("Unexpected or duplicate entry: " + path);
                }
            }
            if (!missing.isEmpty()) {
                throw new IOException("Missing entries: " + missing);
            }
            Properties index = index(jar.getInputStream(jar.getJarEntry(INDEX)));
            // 경로와 해시의 대응을 실제 배포 바이트로 다시 확인한다.
            for (String path : paths()) {
                verify(path, read(jar.getInputStream(jar.getJarEntry(path))), index);
            }
        } finally {
            jar.close();
        }
    }
}
