package org.duckdns.hjow.swingwebpanel.credential;

import java.io.IOException;
import java.util.List;

/** Host-provided credential storage partitioned by origin. Methods run away from the Swing and script threads. /
 * 오리진별 호스트 제공 자격 증명 저장소. 메서드는 Swing 및 스크립트 스레드 밖에서 실행한다. */
public interface CredentialStore {
    /** Lists the saved accounts for the supplied origin. / 지정한 오리진에 저장된 계정 목록을 반환한다.
     * @param origin serialized document origin / 직렬화된 문서 오리진
     * @return snapshot of that origin's accounts / 해당 오리진의 계정 스냅샷
     * @throws IOException if the store cannot be read / 저장소를 읽을 수 없을 때 */
    List<CredentialRecord> load(String origin) throws IOException;

    /** Inserts or updates a previously authorized account. / 이전에 저장을 승인한 계정을 삽입하거나 갱신한다.
     * @param origin serialized document origin / 직렬화된 문서 오리진
     * @param record previously approved credential / 저장을 허용한 자격 증명
     * @throws IOException if the store cannot be updated / 저장소를 갱신할 수 없을 때 */
    void save(String origin, CredentialRecord record) throws IOException;

    /** Optional host-managed, explicitly consented silent access preferences. / 호스트에서 관리하는 선택적 묵시적 접근 동의. */
    interface SilentAccess extends CredentialStore {
        /** Reports whether the user has authorized silent access for this origin. / 사용자가 해당 오리진의 묵시적 접근을 허용했는지 알려준다.
         * @param origin serialized document origin / 직렬화된 문서 오리진
         * @return true only for a user-authorized, persistent setting / 사용자가 승인한 영속 설정이 있으면 true
         * @throws IOException if the host preference is unavailable / 호스트 설정을 읽을 수 없을 때 */
        boolean permitsSilentAccess(String origin) throws IOException;

        /** Removes the opt-in for an origin. / 오리진의 묵시적 접근 허용을 철회한다.
         * @param origin serialized document origin / 직렬화된 문서 오리진
         * @throws IOException if the host preference cannot be updated / 호스트 설정을 갱신할 수 없을 때 */
        void preventSilentAccess(String origin) throws IOException;
    }
}
