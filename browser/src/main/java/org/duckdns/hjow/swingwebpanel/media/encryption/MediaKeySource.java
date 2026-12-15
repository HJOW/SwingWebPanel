package org.duckdns.hjow.swingwebpanel.media.encryption;

/** Supplies temporary keys to a protected media decoder. / 보호 미디어 복호기에 임시 키를 전달한다. */
public interface MediaKeySource {
    /**
     * Transfers an independent key copy to the calling decoder. / 독립 키 복사본을 호출한 복호기에 넘긴다.
     *
     * @param id key identifier / 키 식별자
     * @return decoder-owned key, or null if unavailable / 복호기가 소유하는 키, 없으면 null
     */
    byte[] keyFor(byte[] id);
}
