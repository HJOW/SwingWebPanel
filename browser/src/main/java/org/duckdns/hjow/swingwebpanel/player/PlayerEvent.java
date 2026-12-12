package org.duckdns.hjow.swingwebpanel.player;

import java.util.EventObject;
import org.duckdns.hjow.swingwebpanel.MediaPlayerPanel;

/** Describes a state change of an independent media player. / 독립 미디어 플레이어의 상태 변화를 나타낸다. */
public final class PlayerEvent extends EventObject {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;
    /** State before this change. / 변경 전 상태. */
    private final MediaPlayerPanel.State oldState;
    /** Committed state after this change. / 변경 후 확정 상태. */
    private final MediaPlayerPanel.State state;
    /** Media address at the transition. / 전환 시점의 미디어 주소. */
    private final String address;
    /** Optional error message. / 선택적 오류 설명. */
    private final String error;

    /** Captures a player transition. / 플레이어의 상태 전환을 기록한다.
     * @param player owning player component / 소유 플레이어 컴포넌트
     * @param before previous state / 이전 상태
     * @param after committed state / 확정된 상태
     * @param address current media address, or null / 현재 미디어 주소. 없으면 null
     * @param error error message or empty text / 오류 설명 또는 빈 문자열 */
    public PlayerEvent(MediaPlayerPanel player, MediaPlayerPanel.State before, MediaPlayerPanel.State after, String address, String error) {
        super(player);
        oldState = before;
        state = after;
        this.address = address;
        this.error = error;
    }

    /** Returns the component that dispatched this event. / 이벤트를 보낸 컴포넌트를 반환한다.
     * @return player component / 플레이어 컴포넌트 */
    public MediaPlayerPanel getPlayer() {
        return (MediaPlayerPanel) getSource();
    }

    /** Returns the previous state. / 이전 상태를 반환한다.
     * @return previous state / 이전 상태 */
    public MediaPlayerPanel.State getOldState() {
        return oldState;
    }

    /** Returns the new state. / 새 상태를 반환한다.
     * @return committed state / 확정된 상태 */
    public MediaPlayerPanel.State getState() {
        return state;
    }

    /** Returns the address of the media, when set. / 지정된 미디어 주소를 반환한다.
     * @return address or null / 주소 또는 null */
    public String getAddress() {
        return address;
    }

    /** Returns the captured error description. / 전환 때의 오류 설명을 반환한다.
     * @return error message or empty text / 오류 설명 또는 빈 문자열 */
    public String getErrorMessage() {
        return error;
    }
}
