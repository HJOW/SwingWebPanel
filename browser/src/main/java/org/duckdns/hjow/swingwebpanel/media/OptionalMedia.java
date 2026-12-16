package org.duckdns.hjow.swingwebpanel.media;

/** Loads optional media providers using the browser class path. / 브라우저 클래스패스의 선택 미디어 공급자를 불러온다. */
public final class OptionalMedia {
    /** Prevents construction of the loader. / 로더 객체 생성을 막는다. */
    private OptionalMedia() {
    }

    /** Returns a provider of the expected type or null if it cannot be loaded. / 기대 타입 공급자를 반환하고 로드할 수 없으면 null을 돌려준다. */
    public static <T> T load(String name, Class<T> type) {
        try {
            return type.cast(Class.forName(name).newInstance());
        } catch (LinkageError unavailable) {
            return null;
        } catch (Exception unavailable) {
            return null;
        }
    }
}
