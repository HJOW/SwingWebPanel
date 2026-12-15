package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.JsChars;

/** A validated IndexedDB scalar or compound key path. / 검증한 단일 또는 복합 IndexedDB 키 경로. */
public final class IdbKeyPath {
    /** The scalar path or the paths of a compound key in order. / 단일 경로 또는 복합 키 경로의 순서 있는 목록. */
    private final List<String> paths;
    /** Whether the path was specified as a sequence. / 경로가 시퀀스로 지정됐는지 여부. */
    private final boolean compound;

    /** Records immutable validated syntax. / 불변의 검증된 경로 구문을 기록한다. */
    private IdbKeyPath(List<String> paths, boolean compound) {
        this.paths = paths;
        this.compound = compound;
    }

    /** Constructs one key path, with an empty string referring to the whole value. / 키 경로 하나를 만든다. 빈 문자열은 전체 값을 참조한다. */
    public static IdbKeyPath single(String path) {
        validate(path);
        return new IdbKeyPath(Collections.singletonList(path), false);
    }

    /** Constructs a nonempty compound key path. / 비어 있지 않은 복합 키 경로를 만든다. */
    public static IdbKeyPath sequence(List<String> value) {
        if (value.isEmpty()) {
            throw new IllegalArgumentException("An IndexedDB compound key path cannot be empty");
        }
        List<String> copy = new ArrayList<String>(value);
        for (String path : copy) { // 복합 경로의 각 문자열을 단일 경로 문법으로 확인한다.
            validate(path);
        }
        return new IdbKeyPath(Collections.unmodifiableList(copy), true);
    }

    /** Returns the stored paths in schema order. / 스키마 순서대로 저장한 경로를 반환한다. */
    public List<String> paths() {
        return paths;
    }

    /** Returns whether the path produces a compound key. / 경로가 복합 키를 만드는지 반환한다. */
    public boolean isCompound() {
        return compound;
    }

    /** Validates IdentifierName components separated only by dots. / 점으로만 구분한 IdentifierName 구성 요소들을 검증한다. */
    private static void validate(String path) {
        if (path == null) {
            throw new IllegalArgumentException("A key path cannot be null");
        }
        if (path.length() == 0) {
            return;
        }
        boolean start = true;
        for (int index = 0; index < path.length();) { // UTF-16 보충 문자를 한 코드 포인트로 읽으며 ECMAScript 식별자 문법을 검사한다.
            int cp = path.codePointAt(index);
            if (cp == '.' && !start) {
                start = true;
            } else {
                if (start ? !JsChars.isIdStart(cp) : !JsChars.isIdPart(cp)) {
                    throw new IllegalArgumentException("Invalid IndexedDB key path");
                }
                start = false;
            }
            index += Character.charCount(cp);
        }
        if (start) {
            throw new IllegalArgumentException("Invalid trailing dot in IndexedDB key path");
        }
    }
}
