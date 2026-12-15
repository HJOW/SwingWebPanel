package org.duckdns.hjow.swingwebpanel.credential;

/** Immutable account record exchanged with a trusted host credential store. / 신뢰하는 호스트 자격 증명 저장소와 교환하는 불변 계정 정보. */
public final class CredentialRecord {
    /** Account identifier shown to the user. / 사용자에게 표시할 계정 식별자. */
    private final String id;
    /** Optional account display name. / 선택 계정 표시 이름. */
    private final String name;
    /** Optional account icon URL. / 선택 계정 아이콘 URL. */
    private final String iconUrl;
    /** Password for a password credential, otherwise null. / 암호 자격 증명의 암호. 다른 유형이면 null. */
    private final String password;
    /** Provider origin for federated credentials, otherwise null. / 연합 자격 증명의 공급자 오리진. 다른 유형이면 null. */
    private final String provider;
    /** Optional federated sign-in protocol. / 선택 연합 로그인 프로토콜. */
    private final String protocol;

    /** Creates a complete record of one credential type. / 한 자격 증명 유형의 완전한 레코드를 만든다. */
    private CredentialRecord(String id, String name, String iconUrl, String password, String provider, String protocol) {
        if (id == null || id.length() == 0) {
            throw new IllegalArgumentException("The credential identifier is empty");
        }
        this.id = id;
        this.name = name == null ? "" : name;
        this.iconUrl = iconUrl == null ? "" : iconUrl;
        this.password = password;
        this.provider = provider;
        this.protocol = protocol;
    }

    /** Creates a password credential for the store's origin partition. / 저장소의 오리진 구획에 쓸 암호 자격 증명을 만든다.
     * @param id account identifier / 계정 식별자
     * @param password nonempty password / 비어 있지 않은 암호
     * @param name optional display name / 선택 표시 이름
     * @param iconUrl optional image URL / 선택 이미지 URL
     * @return immutable password record / 불변 암호 자격 증명 */
    public static CredentialRecord password(String id, String password, String name, String iconUrl) {
        if (password == null || password.length() == 0) {
            throw new IllegalArgumentException("The credential password is empty");
        }
        return new CredentialRecord(id, name, iconUrl, password, null, null);
    }

    /** Creates a federated account reference for the store's origin partition. / 저장소의 오리진 구획에 쓸 연합 계정 참조를 만든다.
     * @param id account identifier / 계정 식별자
     * @param provider provider origin / 공급자 오리진
     * @param protocol optional protocol / 선택 프로토콜
     * @param name optional display name / 선택 표시 이름
     * @param iconUrl optional image URL / 선택 이미지 URL
     * @return immutable federated record / 불변 연합 자격 증명 */
    public static CredentialRecord federated(String id, String provider, String protocol, String name, String iconUrl) {
        if (provider == null || provider.length() == 0) {
            throw new IllegalArgumentException("The provider origin is empty");
        }
        return new CredentialRecord(id, name, iconUrl, null, provider, protocol);
    }

    /** Returns the account identifier. / 계정 식별자를 반환한다. */
    public String getId() { return id; }

    /** Returns the optional account display name as a string. / 선택 계정 표시 이름을 문자열로 반환한다. */
    public String getName() { return name; }

    /** Returns the optional icon URL as a string. / 선택 아이콘 URL을 문자열로 반환한다. */
    public String getIconUrl() { return iconUrl; }

    /** Returns the credential type. / 자격 증명 종류를 반환한다. */
    public String getType() { return password == null ? "federated" : "password"; }

    /** Returns sensitive password material for authorized use. / 권한 있는 사용에 필요한 민감한 암호 자료를 반환한다. */
    public String getPassword() { return password; }

    /** Returns the federated provider origin, if present. / 연합 공급자 오리진이 있으면 반환한다. */
    public String getProvider() { return provider; }

    /** Returns the federated protocol when specified. / 연합 프로토콜을 지정했으면 반환한다. */
    public String getProtocol() { return protocol; }
}
