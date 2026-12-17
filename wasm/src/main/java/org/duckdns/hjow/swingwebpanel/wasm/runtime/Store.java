package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import java.util.ArrayList;
import java.util.List;

/**
 * Mutable store of WebAssembly runtime instances (Core §4.2.6). Addresses are
 * indices into this store, so the same number in two stores refers to
 * different resources. The store starts minimal and gains typed accessors as
 * the memory, table, global and function instances are implemented.
 * <p>
 * WebAssembly 실행 인스턴스의 가변 저장소(Core §4.2.6)이다. 주소는 이 저장소의
 * 인덱스이므로 두 저장소에서 같은 번호는 다른 자원을 가리킨다. 최소 형태로
 * 시작하며 메모리·테이블·전역·함수 인스턴스가 구현되면 타입별 접근자를 추가한다.
 */
public final class Store {
    /** Allocated resources in address order. / 주소 순서로 할당한 자원. */
    private final List<Object> resources = new ArrayList<Object>();

    /**
     * Allocates one resource and returns its address.
     * 자원 하나를 할당하고 주소를 반환한다.
     *
     * @param resource non-null instance / null 이 아닌 인스턴스
     * @return new address / 새 주소
     */
    public int allocate(Object resource) {
        if (resource == null) {
            throw new IllegalArgumentException("Cannot store null");
        }
        resources.add(resource);
        return resources.size() - 1;
    }

    /**
     * Returns the resource at an address.
     * 주소의 자원을 반환한다.
     *
     * @param address allocated address / 할당된 주소
     * @return stored instance / 저장된 인스턴스
     */
    public Object resolve(int address) {
        if (address < 0 || address >= resources.size()) {
            throw new IllegalArgumentException("Unknown store address " + address);
        }
        return resources.get(address);
    }

    /**
     * Returns the number of allocated resources.
     * 할당된 자원 수를 반환한다.
     *
     * @return resource count / 자원 수
     */
    public int size() {
        return resources.size();
    }
}
