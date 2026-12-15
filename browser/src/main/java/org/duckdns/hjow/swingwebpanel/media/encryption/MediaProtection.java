package org.duckdns.hjow.swingwebpanel.media.encryption;

import java.util.List;

/** Connects protected samples to the owning player and its key source. / 보호 표본을 소유 재생기 및 키 공급원과 연결한다. */
public interface MediaProtection extends MediaKeySource {
    /**
     * Reports a protected track and any initialization data in its container.
     * 보호 트랙과 그 컨테이너의 초기화 데이터를 알린다.
     *
     * @param headers groups of consecutive PSSH boxes / 연속 PSSH 상자 그룹들
     */
    void protectedTrack(List<byte[]> headers);

    /**
     * Reports a decryption wait or progress after the next protected read.
     * 키 대기 또는 다음 보호 표본 읽기의 재개를 알린다.
     *
     * @param waiting whether the player needs a key / 재생기에 키가 필요한지 여부
     */
    void keyWaiting(boolean waiting);
}
