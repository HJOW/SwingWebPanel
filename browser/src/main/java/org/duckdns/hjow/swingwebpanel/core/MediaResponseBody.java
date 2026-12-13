package org.duckdns.hjow.swingwebpanel.core;

import java.io.IOException;
import java.io.OutputStream;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.net.ResponseHandler;

/** Receives media responses through the existing memory cache or a temporary spool. / 미디어 응답을 기존 메모리 캐시 또는 임시 스풀로 받는다. */
public final class MediaResponseBody implements ResponseHandler, CancelToken.Hook {
    /** Opens a decoder on a body while the spool still receives data. / 스풀의 본문 수신 중에 디코더를 연다. */
    public interface EarlyReader {
        /** Receives ownership of an input reader. / 입력 판독기의 소유권을 받는다.
         * @param input reader for the active spool / 현재 스풀 판독기
         * @param length declared decoded length or -1 / 선언된 디코딩 후 크기 또는 -1
         * @param mime response MIME type / 응답 MIME 타입 */
        void start(MediaSpool.Reader input, long length, String mime);
    }

    /** Spool for the current response, when selected. / 선택된 경우 현재 응답의 스풀. */
    private volatile MediaSpool spool;
    /** Request cancellation. / 요청 취소 토큰. */
    private final CancelToken token;
    /** Optional early reader of spooled audio. / 스풀로 받는 중인 오디오의 선택적 판독기. */
    private final EarlyReader streaming;

    /** Creates a body handler for a single media request. / 미디어 요청 하나의 본문 처리기를 만든다.
     * @param callback optional audio callback / 선택적 오디오 콜백
     * @param token the request cancellation token / 요청 취소 토큰 */
    public MediaResponseBody(EarlyReader callback, CancelToken token) {
        this.token = token;
        streaming = callback;
        // 전송 계층의 취소 훅보다 먼저 등록해 연결을 닫기 전에 판독기를 깨운다.
        if (streaming != null) {
            token.addHook(this);
        }
    }

    /** Streams large, unknown-length, or transport-compressed bodies. / 크거나 길이 미상이거나 전송 중 압축된 본문을 스트림으로 받는다.
     * @param head response headers / 응답 헤더
     * @return spool or null to use the normal memory path / 스풀. 메모리 경로를 쓰면 null
     * @throws IOException if the size exceeds the encoded media limit / 인코딩된 미디어 한도를 넘으면 */
    public OutputStream onResponse(ResourceResponse head) throws IOException {
        return onResponse(head, MediaSpool.MAX_BYTES);
    }

    /** Applies a format-specific limit while receiving a standalone response. / 독립 응답을 받으면서 형식별 한도를 적용한다.
     * @param head response headers / 응답 헤더
     * @param limit maximum decoded file body size / 디코딩한 파일 본문 최대 크기
     * @return optional response spool / 선택 응답 스풀
     * @throws IOException if the response is too large / 응답이 너무 클 때
     */
    OutputStream onResponse(ResourceResponse head, long limit) throws IOException {
        discard();
        // 재검증 응답 대신 캐시에 저장된 실제 응답을 나중에 받는다.
        if (head.getStatus() == 304) {
            return null;
        }
        long size = head.getDeclaredLength();
        String encoding = head.getHeader("Content-Encoding");
        boolean uncompressed = encoding == null || encoding.trim().length() == 0 || "identity".equalsIgnoreCase(encoding.trim());
        if (uncompressed && size > limit) {
            throw new IOException("media body exceeds the encoded file limit");
        }
        if (uncompressed && size >= 0 && size <= MediaSpool.MEMORY_LIMIT) {
            return null;
        }
        MediaSpool pending = new MediaSpool(MediaSpool.MEMORY_LIMIT, limit);
        spool = pending;
        if (streaming != null && !head.isError()) {
            token.throwIfCancelled();
            streaming.start(pending.openStream(), uncompressed && size >= 0 ? size : -1, head.getMimeType());
        }
        return pending;
    }

    /** Stops a pending receiver from the cancelling thread. / 취소 스레드에서 완료되지 않은 저장소를 멈춘다. */
    public void onCancel() {
        MediaSpool pending = spool;
        if (pending != null) {
            pending.discard();
        }
    }

    /** Gives the caller ownership of the complete response body. / 완료된 본문의 소유권을 호출자에게 넘긴다.
     * @param response final response / 최종 응답
     * @return owned data / 소유권을 넘긴 데이터
     * @throws IOException if reception could not finish / 수신을 마무리할 수 없는 경우 */
    public MediaData finish(ResourceResponse response) throws IOException {
        if (response.isStreamed()) {
            MediaSpool pending = spool;
            if (pending == null) {
                throw new IOException("no storage for the streamed media body");
            }
            return pending.finish();
        }
        byte[] body = response.getBody();
        return MediaData.of(body == null ? new byte[0] : body);
    }

    /** Removes unfinished storage, leaving a transferred data object intact. / 인계한 데이터는 보존하고 미완료 저장소를 없앤다. */
    public void discard() {
        MediaSpool pending = spool;
        if (pending != null) {
            spool = null;
            pending.discard();
        }
    }
}
