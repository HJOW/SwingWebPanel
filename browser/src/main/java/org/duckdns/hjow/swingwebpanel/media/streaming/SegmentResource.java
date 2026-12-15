package org.duckdns.hjow.swingwebpanel.media.streaming;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** An adaptive-stream resource with an optional byte range. / 선택적인 바이트 범위가 있는 적응형 스트림 리소스. */
final class SegmentResource {
    /** Resolved address. / 해석한 주소. */
    final String url;
    /** Offset of the first requested byte. / 요청할 첫 바이트의 위치. */
    final long start;
    /** Number of requested bytes or -1 for the complete response. / 요청할 바이트 수, 전체 응답이면 -1. */
    final long length;

    /** Creates a reference to the complete resource. / 전체 리소스 참조를 만든다. */
    SegmentResource(String url) {
        this(url, 0, -1);
    }

    /** Creates a reference to a checked range. / 검사한 범위를 참조한다. */
    SegmentResource(String url, long start, long length) {
        this.url = url;
        this.start = start;
        this.length = length;
    }

    /** Resolves a required URI relative to the final manifest address. / 필요한 URI를 매니페스트의 최종 주소 기준으로 해석한다. */
    static String resolve(String base, String reference) throws MediaException {
        if (reference == null || reference.trim().length() == 0) {
            throw invalid("Invalid or missing media segment URI");
        }
        try {
            String url = UrlUtil.resolve(base, reference);
            if (UrlUtil.getScheme(url) == null) {
                throw invalid("Media segment URI has no scheme");
            }
            return url;
        } catch (IllegalArgumentException failure) {
            throw new MediaException(MediaException.Kind.CORRUPT, "Invalid media segment URI", failure);
        }
    }

    /** Reads an ASCII unsigned integer with overflow detection. / 오버플로를 확인하며 ASCII 부호 없는 정수를 읽는다. */
    static long unsigned(String value) throws MediaException {
        long out = 0;
        if (value == null || value.length() == 0) {
            throw invalid("Missing unsigned manifest integer");
        }
        for (int i = 0; i < value.length(); i++) { // 한 자리씩 더하며 부호 있는 long의 범위를 넘지 않게 한다.
            int digit = value.charAt(i) - '0';
            if (digit < 0 || digit > 9 || out > (Long.MAX_VALUE - digit) / 10L) {
                throw invalid("Invalid unsigned manifest integer");
            }
            out = out * 10 + digit;
        }
        return out;
    }

    /** Reports structurally invalid adaptive stream metadata. / 구조가 잘못된 적응형 스트림 메타데이터를 알린다. */
    static MediaException invalid(String message) {
        return new MediaException(MediaException.Kind.CORRUPT, message);
    }
}
