package unicodegen;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Repackages data-only TZif rules from a pinned IANA distribution wheel. / 지정한 IANA 배포 휠에서 데이터 전용 TZif 규칙을 추출한다. */
final class TzifData {
    /** Prevents construction of the archive repacker. / 자료 압축 도구의 인스턴스 생성을 막는다. */
    private TzifData() {
    }

    /** Writes a reproducible archive of named zone rules without packaging executable files. / 실행 파일을 포함하지 않고 이름 시간대 규칙을 재현 가능한 압축 자료로 쓴다. */
    static void write(File input, File output) throws IOException {
        ZipFile archive = new ZipFile(input);
        try {
            Set<String> names = names(archive);
            ZipOutputStream result = new ZipOutputStream(new FileOutputStream(output));
            try {
                for (String name : names) { // IANA 이름 순서로 TZif 자료 항목만 복사한다.
                    ZipEntry entry = archive.getEntry("tzdata/zoneinfo/" + name);
                    if (entry == null || entry.getSize() < 44 || entry.getSize() > 200000) {
                        throw new IOException("Missing or invalid TZif data: " + name);
                    }
                    InputStream bytes = archive.getInputStream(entry);
                    try {
                        if (bytes.read() != 'T' || bytes.read() != 'Z' || bytes.read() != 'i' || bytes.read() != 'f') {
                            throw new IOException("Invalid TZif signature: " + name);
                        }
                        ZipEntry copy = new ZipEntry(name);
                        copy.setTime(0);
                        result.putNextEntry(copy);
                        result.write(new byte[] {'T', 'Z', 'i', 'f'});
                        byte[] buffer = new byte[4096];
                        int count;
                        while ((count = bytes.read(buffer)) >= 0) { // 검증한 항목의 나머지 TZif 바이트를 복사한다.
                            result.write(buffer, 0, count);
                        }
                        result.closeEntry();
                    } finally {
                        bytes.close();
                    }
                }
            } finally {
                result.close();
            }
        } finally {
            archive.close();
        }
    }

    /** Reads and validates the explicit IANA zone names manifest. / 명시 IANA 시간대 이름 목록을 읽고 검증한다. */
    private static Set<String> names(ZipFile archive) throws IOException {
        ZipEntry entry = archive.getEntry("tzdata/zones");
        if (entry == null || entry.getSize() <= 0 || entry.getSize() > 100000) {
            throw new IOException("Missing or oversized TZif name manifest");
        }
        Set<String> result = new TreeSet<String>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(archive.getInputStream(entry), "UTF-8"));
        try {
            String line;
            while ((line = reader.readLine()) != null) { // 자료 경로로 쓰기 전에 시간대 이름의 허용 문자를 검사한다.
                if (!line.matches("[A-Za-z0-9_+-]+(?:/[A-Za-z0-9_+-]+)*") || !result.add(line)) {
                    throw new IOException("Invalid or duplicate zone name: " + line);
                }
            }
        } finally {
            reader.close();
        }
        if (!result.contains("Etc/UTC") || !result.contains("America/New_York")) {
            throw new IOException("Incomplete TZif manifest");
        }
        return result;
    }
}
