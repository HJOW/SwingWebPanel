package org.duckdns.hjow.swingwebpanel;

/**
 * Immutable size limits for reading files explicitly selected in SwingWebPanel. The per-file limit applies to file selection and drops.
 * The aggregate limit applies to one drop, including drops received by a web page's drop handler.
 * <p>
 * 사용자가 SwingWebPanel에서 직접 선택한 파일을 읽을 때 적용하는 불변 용량 한도이다. 파일당 한도는 파일 선택과 드롭 모두에 적용한다.
 * 합계 한도는 웹페이지 처리기가 받는 드롭을 포함해 드롭 한 번에 적용한다.
 */
public final class FileReadLimits {
    /** Default limit for each setting, 64 MiB. / 각 설정의 기본 한도인 64 MiB. */
    private static final long DEFAULT_BYTES = 64L * 1024 * 1024;
    /** Default limits for a new component. / 새 컴포넌트의 기본 한도. */
    public static final FileReadLimits DEFAULT = new FileReadLimits(DEFAULT_BYTES, DEFAULT_BYTES);

    /** Maximum bytes in any selected file. / 선택한 파일 하나의 최대 바이트 수. */
    private final long maxFileBytes;
    /** Maximum bytes captured for one drop. / 드롭 한 번에서 확보하는 최대 바이트 수. */
    private final long maxDropBytes;

    /** Creates a pair of positive limits in bytes. / 양수인 두 바이트 한도를 만든다.
     * @param maxFileBytes maximum size per file / 파일 하나의 최대 크기
     * @param maxDropBytes maximum total size in one drop / 드롭 한 번의 최대 합계 크기
     * @throws IllegalArgumentException if either limit is less than one byte / 한도가 하나라도 1바이트 미만이면 발생 */
    public FileReadLimits(long maxFileBytes, long maxDropBytes) {
        if (maxFileBytes < 1 || maxDropBytes < 1) {
            throw new IllegalArgumentException("File read limits must be positive");
        }
        this.maxFileBytes = maxFileBytes;
        this.maxDropBytes = maxDropBytes;
    }

    /** Returns the limit for an individual file. / 파일 하나의 한도를 반환한다.
     * @return maximum file size in bytes / 최대 파일 크기(바이트) */
    public long getMaxFileBytes() {
        return maxFileBytes;
    }

    /** Returns the aggregate limit for one drop. / 드롭 한 번의 합계 한도를 반환한다.
     * @return maximum drop size in bytes / 드롭 한 번의 최대 크기(바이트) */
    public long getMaxDropBytes() {
        return maxDropBytes;
    }

    /** Compares the two limit values. / 두 한도 값을 비교한다.
     * @param other object to compare / 비교할 객체
     * @return true if both limits match / 두 한도가 모두 같으면 true */
    public boolean equals(Object other) {
        if (!(other instanceof FileReadLimits)) {
            return false;
        }
        FileReadLimits limits = (FileReadLimits) other;
        return maxFileBytes == limits.maxFileBytes && maxDropBytes == limits.maxDropBytes;
    }

    /** Computes a hash from both limit values. / 두 한도 값으로 해시를 계산한다.
     * @return hash for these limits / 이 한도의 해시 값 */
    public int hashCode() {
        return 31 * (int) (maxFileBytes ^ (maxFileBytes >>> 32)) + (int) (maxDropBytes ^ (maxDropBytes >>> 32));
    }
}
