package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.content.PdfProvider;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;

/** Transfers a standalone media response once from the navigation to document playback.
 * 독립 미디어 응답을 문서 탐색에서 재생 경로에 한 번 인계한다. */
final class StandaloneMedia {
    /** Effective resource address. / 실제 리소스 주소. */
    final String address;
    /** Effective type used by the decoder. / 복호기에 쓰는 실제 미디어 타입. */
    final String mime;
    /** Suggested name carried by the response headers. / 응답 헤더에서 제안한 이름. */
    final String disposition;
    /** Response length or -1 if unknown. / 응답 길이. 알 수 없으면 -1. */
    final long length;
    /** PDF provider captured at the time this response was selected. / 응답을 선택한 시점에 보관한 PDF 공급자. */
    final PdfProvider pdf;
    /** Response data until playback takes it. / 재생기가 인수하기 전의 응답 데이터. */
    private MediaData pending;

    /** Packages a received response. / 수신 응답을 보관한다.
     * @param address effective resource address / 실제 리소스 주소
     * @param mime media type / 미디어 타입
     * @param disposition response content disposition or null / 응답의 content disposition 또는 null
     * @param length advertised length or -1 / 알린 길이 또는 -1
     * @param data owned data / 소유한 수신 데이터 */
    StandaloneMedia(String address, String mime, String disposition, long length, MediaData data) {
        this(address, mime, disposition, length, data, null);
    }

    /** Packages a response and the optional PDF provider selected for it. / 응답과 그에 대해 선택한 PDF 공급자를 보관한다.
     * @param address effective resource address / 실제 리소스 주소
     * @param mime media type / 미디어 타입
     * @param disposition content disposition or null / 콘텐츠 처리 정보 또는 null
     * @param length original length / 원래 길이
     * @param data owned response bytes / 소유한 응답 바이트
     * @param pdf optional PDF processor / 선택 PDF 처리기
     */
    StandaloneMedia(String address, String mime, String disposition, long length, MediaData data, PdfProvider pdf) {
        this.address = address;
        this.mime = mime;
        this.disposition = disposition;
        this.length = length;
        this.pdf = pdf;
        pending = data;
    }

    /** Copies only the response metadata for session history. / 세션 이력에는 응답 메타데이터만 복사한다.
     * @return media descriptor without retained response data / 원 응답을 보관하지 않는 미디어 설명 */
    StandaloneMedia withoutData() {
        return new StandaloneMedia(address, mime, disposition, length, null, pdf);
    }

    /** Tests the exact original playback address. / 원래 재생 주소와 일치하는지 확인한다.
     * @param requested address to play / 재생할 주소
     * @return true for the original resource / 원 리소스 주소이면 true */
    boolean isFor(String requested) {
        return address.equals(requested);
    }

    /** Transfers the original data to the matching playback request, if still held.
     * 일치하는 재생 요청에 아직 보관 중인 원 응답 데이터를 인계한다.
     * @param requested resource to play / 재생할 리소스 주소
     * @return owned data or null if unavailable / 인계한 데이터. 없으면 null */
    synchronized MediaData take(String requested) {
        if (!isFor(requested)) {
            return null;
        }
        MediaData result = pending;
        pending = null;
        return result;
    }

    /** Releases data that was never transferred. / 재생기에 인계되지 않은 데이터를 해제한다. */
    synchronized void close() {
        if (pending != null) {
            pending.release();
            pending = null;
        }
    }
}
