package org.duckdns.hjow.swingwebpanel.player;

import java.util.EventListener;

/** Receives player state transitions on the Swing EDT. / Swing EDT에서 플레이어 상태 전환을 받는다. */
public interface PlayerListener extends EventListener {
    /** Reports a committed state change. / 확정된 상태 변화를 전달한다.
     * @param event immutable state transition / 불변 상태 전환 이벤트 */
    void stateChanged(PlayerEvent event);
}
