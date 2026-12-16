package org.duckdns.hjow.swingwebpanel.media.audio;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reports a recognized audio variant whose provider is absent. / 인식한 오디오 변형의 공급자가 없음을 보고한다. */
public final class OptionalAudioUnavailableException extends MediaException {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /** Creates an unsupported format error for a known optional variant. / 알려진 선택 변형의 미지원 형식 오류를 만든다.
     * @param format identified format / 식별한 형식 */
    public OptionalAudioUnavailableException(String format) {
        super(Kind.UNSUPPORTED_FORMAT, format + " requires the optional audio module");
    }
}
