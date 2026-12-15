package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

/** Realm-independent IndexedDB operation failure named for its DOM exception. / DOM 예외 이름을 가진 렐름 독립 IndexedDB 작업 오류. */
public final class IdbFailure extends RuntimeException {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;
    /** DOM error name presented by the bindings. / 바인딩에서 표시할 DOM 오류 이름. */
    private final String name;

    /** Creates a named operation failure. / 이름이 있는 연산 오류를 만든다. */
    IdbFailure(String name, String message) {
        super(message);
        this.name = name;
    }

    /** Returns the requested DOM error name. / 요청한 DOM 오류 이름을 반환한다. */
    public String getName() {
        return name;
    }
}
