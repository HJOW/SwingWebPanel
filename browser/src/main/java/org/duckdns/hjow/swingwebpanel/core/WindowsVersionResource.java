package org.duckdns.hjow.swingwebpanel.core;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Reads the Windows NT major and minor numbers from the kernel library's PE version resource.
 * 커널 라이브러리의 PE 버전 리소스에서 Windows NT의 주 버전과 부 버전을 읽는다.
 */
final class WindowsVersionResource {

    /** PE resource type for version information. / 버전 정보의 PE 리소스 종류. */
    private static final int RT_VERSION = 16;

    /** High bit marking a resource directory rather than a data entry. / 데이터 항목 대신 디렉터리를 나타내는 최상위 비트. */
    private static final long DIRECTORY = 0x80000000L;

    /** Private constructor for the reader. / 판독기의 전용 생성자. */
    private WindowsVersionResource() {
    }

    /** Reads the Windows system library without loading it. / Windows 시스템 라이브러리를 로드하지 않고 읽는다.
     * @return NT version, or empty when unavailable / NT 버전. 읽을 수 없으면 빈 값 */
    static String readSystemVersion() {
        try {
            String root = System.getenv("SystemRoot");
            if (root == null || root.length() == 0) {
                return "";
            }
            return read(new File(root, "System32/kernel32.dll"));
        } catch (SecurityException restricted) {
            return "";
        } catch (IOException unreadable) {
            return "";
        }
    }

    /** Reads PE32 or PE32+ version metadata from a local file. / 로컬 파일에서 PE32 또는 PE32+의 버전 메타데이터를 읽는다.
     * @param path system library file / 시스템 라이브러리 파일
     * @return major and minor version or empty for an unrecognized format / 주 버전과 부 버전. 모르는 형식이면 빈 값
     * @throws IOException on I/O failure or truncated data / 입출력 실패나 데이터 잘림 시 발생 */
    static String read(File path) throws IOException {
        RandomAccessFile file = new RandomAccessFile(path, "r");
        try {
            if (u16(file, 0) != 0x5A4D) {
                return "";
            }
            long pe = u32(file, 0x3C);
            if (u32(file, pe) != 0x4550) {
                return "";
            }
            int sections = u16(file, pe + 6);
            long optional = pe + 24;
            int optionalSize = u16(file, pe + 20);
            int magic = u16(file, optional);
            int directoryStart = magic == 0x10B ? 96 : magic == 0x20B ? 112 : -1;
            // 선택 헤더의 세 번째 데이터 디렉터리가 리소스 표를 가리킨다.
            if (directoryStart < 0 || optionalSize < directoryStart + 24 || u32(file, optional + directoryStart - 4) < 3) {
                return "";
            }
            long resourceRva = u32(file, optional + directoryStart + 16);
            long resourceSize = u32(file, optional + directoryStart + 20);
            if (resourceRva == 0 || resourceSize < 16 || sections > 96) {
                return "";
            }
            long section = optional + optionalSize;
            // 리소스가 온전히 들어 있는 파일 섹션의 위치를 찾아 RVA를 파일 위치로 바꾼다.
            for (int i = 0; i < sections; i++, section += 40) {
                long sectionRva = u32(file, section + 12);
                long rawSize = u32(file, section + 16);
                long offset = resourceRva - sectionRva;
                if (offset >= 0 && offset <= rawSize - resourceSize) {
                    long base = u32(file, section + 20) + offset;
                    if (base <= file.length() - resourceSize) {
                        return versionAt(file, base, resourceSize, resourceRva);
                    }
                }
            }
            return "";
        } finally {
            file.close();
        }
    }

    /** Resolves the version type, resource name and first language leaf. / 버전 종류, 리소스 이름, 첫 언어 항목을 해석한다.
     * @param file open PE file / 열린 PE 파일
     * @param base file position of the resource root / 리소스 루트의 파일 위치
     * @param size bounded size of the resource section / 리소스 영역의 한정된 크기
     * @param resourceRva virtual address of the root / 루트의 가상 주소
     * @return major and minor version or an empty string / 주 버전과 부 버전 또는 빈 문자열
     * @throws IOException if reading fails / 읽기 실패 시 발생 */
    private static String versionAt(RandomAccessFile file, long base, long size, long resourceRva) throws IOException {
        long type = entry(file, base, size, 0, RT_VERSION, true);
        long name = entry(file, base, size, type, -1, true);
        long leaf = entry(file, base, size, name, -1, false);
        if (leaf < 0 || leaf > size - 16) {
            return "";
        }
        long start = u32(file, base + leaf) - resourceRva;
        long bytes = u32(file, base + leaf + 4);
        // VS_VERSION_INFO의 UTF-16 키와 정렬된 VS_FIXEDFILEINFO를 읽는다.
        if (start < 0 || bytes < 92 || start > size - bytes) {
            return "";
        }
        long block = base + start;
        int length = u16(file, block);
        if (length < 92 || length > bytes || u16(file, block + 2) < 52 || u16(file, block + 4) != 0) {
            return "";
        }
        String key = "VS_VERSION_INFO";
        // 블록의 키 이름을 문자마다 대조한다.
        for (int i = 0; i < key.length(); i++) {
            if (u16(file, block + 6 + 2 * i) != key.charAt(i)) {
                return "";
            }
        }
        if (u16(file, block + 36) != 0 || u32(file, block + 40) != 0xFEEF04BDL) {
            return "";
        }
        long product = u32(file, block + 56);
        long version = product == 0 ? u32(file, block + 48) : product;
        return version == 0 ? "" : (version >>> 16) + "." + (version & 0xFFFFL);
    }

    /** Looks up a named type or the first matching child of a PE resource directory. / PE 리소스 디렉터리에서 지정 종류 또는 첫 자식을 찾는다.
     * @param file open PE file / 열린 PE 파일
     * @param base file position of the resource root / 리소스 루트 파일 위치
     * @param size bounded resource size / 한정된 리소스 크기
     * @param table directory offset / 디렉터리 오프셋
     * @param id numeric entry id, or -1 for any / 숫자 항목 식별자. 아무 항목은 -1
     * @param directory whether the result must be a subdirectory / 결과가 자식 디렉터리여야 하는지 여부
     * @return entry offset or -1 / 항목 오프셋 또는 -1
     * @throws IOException if reading fails / 읽기 실패 시 발생 */
    private static long entry(RandomAccessFile file, long base, long size, long table, int id, boolean directory) throws IOException {
        if (table < 0 || table > size - 16) {
            return -1;
        }
        long header = base + table;
        int count = u16(file, header + 12) + u16(file, header + 14);
        if (count * 8L > size - table - 16) {
            return -1;
        }
        // 엔트리마다 숫자 종류와 자식 디렉터리 여부를 확인한다.
        for (long ptr = header + 16, end = ptr + count * 8L; ptr < end; ptr += 8) {
            long next = u32(file, ptr + 4);
            if ((id < 0 || u32(file, ptr) == id) && ((next & DIRECTORY) != 0) == directory) {
                return next & ~DIRECTORY;
            }
        }
        return -1;
    }

    /** Reads an unsigned little-endian word. / 부호 없는 리틀 엔디언 워드를 읽는다.
     * @param file input / 입력
     * @param position file position / 파일 위치
     * @return unsigned word / 부호 없는 워드
     * @throws IOException if reading fails / 읽기 실패 시 발생 */
    private static int u16(RandomAccessFile file, long position) throws IOException {
        file.seek(position);
        return Short.reverseBytes(file.readShort()) & 0xFFFF;
    }

    /** Reads an unsigned little-endian double word. / 부호 없는 리틀 엔디언 더블 워드를 읽는다.
     * @param file input / 입력
     * @param position file position / 파일 위치
     * @return unsigned double word / 부호 없는 더블 워드
     * @throws IOException if reading fails / 읽기 실패 시 발생 */
    private static long u32(RandomAccessFile file, long position) throws IOException {
        file.seek(position);
        return Integer.reverseBytes(file.readInt()) & 0xFFFFFFFFL;
    }
}
