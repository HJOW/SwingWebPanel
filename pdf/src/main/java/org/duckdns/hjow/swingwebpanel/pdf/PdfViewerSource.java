package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;

/** Owns the bytes or file used to open and save a viewer document. / 뷰어 문서를 열고 저장할 바이트 또는 파일을 소유한다. */
final class PdfViewerSource {
    /** Maximum staged response size, matching PDF input. / PDF 입력과 같은 최대 응답 저장 크기. */
    private static final long MAX_LENGTH = 1024L * 1024 * 1024;
    /** Maximum wait for a remote connection or interrupted read to return. / 원격 연결 또는 중단한 읽기가 돌아올 때까지의 최대 대기 시간. */
    private static final int TIMEOUT = 5000;

    /** Document location used to resolve relative links. / 상대 링크 해석에 사용하는 문서 주소. */
    final URL location;
    /** Backing file for local and staged remote input. / 로컬 또는 저장한 원격 입력 파일. */
    final File file;
    /** Copied original bytes for an in-memory document. / 메모리 문서의 복사한 원본 바이트. */
    final byte[] bytes;
    /** Whether this source owns its backing file. / 이 원본이 파일의 소유자인지 여부. */
    private final boolean staged;

    /** Creates a source specification or a prepared remote input. / 원본 지정 또는 준비한 원격 입력을 만든다.
     * @param location original document location / 원래 문서 주소
     * @param file backing file for local or staged input / 로컬 또는 저장한 입력의 파일
     * @param bytes owned in-memory bytes / 소유한 메모리 바이트
     * @param staged whether to delete the file when closed / 닫을 때 파일을 삭제할지 여부
     */
    PdfViewerSource(URL location, File file, byte[] bytes, boolean staged) {
        this.location = location;
        this.file = file;
        this.bytes = bytes;
        this.staged = staged;
    }

    /** Stages a URL response once, allowing password retries to reuse the same file. / URL 응답을 한 번 저장해 암호를 다시 입력할 때 같은 파일을 사용한다.
     * @return local or in-memory source ready to open / 열기 준비가 끝난 로컬 또는 메모리 원본
     * @throws IOException when the response cannot be read or exceeds the limit / 응답 읽기 실패 또는 한도 초과 시
     */
    PdfViewerSource prepare() throws IOException {
        PdfInput.checkInterrupted();
        if (file != null || bytes != null) {
            return this;
        }
        URLConnection connection = location.openConnection();
        connection.setConnectTimeout(TIMEOUT);
        connection.setReadTimeout(TIMEOUT);
        connection.setUseCaches(false);
        File backing = null;
        try {
            InputStream input = connection.getInputStream();
            try {
                backing = File.createTempFile("swingwebpanel-pdf-", ".pdf");
                FileOutputStream output = new FileOutputStream(backing);
                try {
                    copy(input, output);
                } finally {
                    output.close();
                }
            } finally {
                input.close();
            }
            PdfViewerSource prepared = new PdfViewerSource(connection.getURL(), backing, null, true);
            backing = null;
            return prepared;
        } finally {
            if (backing != null) {
                backing.delete();
            }
            if (connection instanceof HttpURLConnection) {
                ((HttpURLConnection) connection).disconnect();
            }
        }
    }

    /** Opens the prepared backing data with the supplied password. / 전달한 암호로 준비한 원본 자료를 연다.
     * @param password optional PDF password / 선택 PDF 암호
     * @return open engine file / 열린 엔진 파일
     * @throws IOException on password, I/O or format failure / 암호·입출력 또는 형식 오류 시
     */
    PdfFile open(char[] password) throws IOException {
        return bytes != null ? PdfFile.open(bytes, password) : PdfFile.open(file, password);
    }

    /** Releases a staged response file after all engine readers have closed. / 모든 엔진 판독기를 닫은 뒤 저장한 응답 파일을 해제한다. */
    void release() {
        if (staged) {
            file.delete();
        }
    }

    /** Copies a bounded PDF body in interruptible blocks. / 중단 가능한 블록으로 크기 한도가 있는 PDF 본문을 복사한다.
     * @param input original response stream / 원래 응답 스트림
     * @param output temporary file output / 임시 파일 출력
     * @throws IOException on cancellation, I/O or excessive input / 중단·입출력 또는 과도한 입력 시
     */
    private static void copy(InputStream input, FileOutputStream output) throws IOException {
        byte[] buffer = new byte[32768];
        long total = 0;
        // 블록마다 취소와 PDF 입력 크기 한도를 확인한다.
        while (true) {
            PdfInput.checkInterrupted();
            int count = input.read(buffer);
            if (count < 0) {
                return;
            }
            if (count > MAX_LENGTH - total) {
                throw PdfLexer.limit("PDF response exceeds 1 GiB", 0);
            }
            output.write(buffer, 0, count);
            total += count;
        }
    }
}
