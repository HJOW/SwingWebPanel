package org.duckdns.hjow.swingwebpanel.dom.html;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A read-only list of files chosen in a file input or received in a drop. The host owns the file entries and gives the document
 * file data and metadata without local paths.
 * <p>
 * 파일 입력란에서 선택했거나 드롭으로 받은 파일의 읽기 전용 목록. 호스트가 파일 항목을 소유하고 로컬 경로 없이 파일 내용과 메타데이터를 제공한다.
 */
public final class FileList {

    /** The files. / 파일들. */
    private final List<FileEntry> files;

    /**
     * Creates a list.
     * <p>
     * 목록을 만든다.
     *
     * @param files the files / 파일들
     */
    FileList(List<FileEntry> files) {
        this(files, true);
    }

    /** Wraps either a snapshot or a live host list. / 스냅샷 또는 호스트의 실시간 목록을 감싼다.
     * @param files file entries / 파일 항목
     * @param copy whether to snapshot the entries / 항목을 스냅샷으로 복사할지 여부 */
    private FileList(List<FileEntry> files, boolean copy) {
        this.files = Collections.unmodifiableList(copy ? new ArrayList<FileEntry>(files) : files);
    }

    /** Provides a live read-only view for an event's data transfer. / 이벤트 데이터 전달을 위해 읽기 전용 실시간 목록을 제공한다.
     * @param files entries owned by the event data transfer / 이벤트 데이터 전달 객체가 소유한 항목
     * @return the live list / 실시간 목록 */
    public static FileList viewOf(List<FileEntry> files) {
        return new FileList(files, false);
    }

    /**
     * Returns an empty list (for example the <code>files</code> of a data transfer that holds no files).
     * <p>
     * 빈 목록을 반환한다(예: 파일이 없는 데이터 전달 객체의 <code>files</code>).
     *
     * @return a new empty list / 새 빈 목록
     */
    public static FileList empty() {
        return new FileList(new ArrayList<FileEntry>());
    }

    /**
     * Returns the number of files.
     * <p>
     * 파일 수를 반환한다.
     *
     * @return the length / 길이
     */
    public int getLength() {
        return files.size();
    }

    /**
     * Returns the file at an index.
     * <p>
     * 위치의 파일을 반환한다.
     *
     * @param index the index / 위치
     * @return the file or null / 파일 또는 null
     */
    public FileEntry item(int index) {
        return index >= 0 && index < files.size() ? files.get(index) : null;
    }

    /**
     * Returns the files as an unmodifiable list.
     * <p>
     * 파일을 수정할 수 없는 목록으로 반환한다.
     *
     * @return the files / 파일들
     */
    public List<FileEntry> toList() {
        return files;
    }
}
