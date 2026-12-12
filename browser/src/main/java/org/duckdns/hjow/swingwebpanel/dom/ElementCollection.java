package org.duckdns.hjow.swingwebpanel.dom;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A live collection of elements (<code>HTMLCollection</code>): the result of <code>getElementsByTagName</code>,
 * <code>getElementsByClassName</code> and <code>children</code>. It re-reads the tree when the document changed since the last access and
 * otherwise answers from a cache, so repeated access in a loop stays cheap while the result always reflects the current tree.
 * <p>
 * 요소의 라이브 컬렉션(<code>HTMLCollection</code>): <code>getElementsByTagName</code>, <code>getElementsByClassName</code>,
 * <code>children</code> 의 결과. 마지막 접근 뒤에 문서가 바뀌었으면 트리를 다시 읽고, 아니면 캐시로 답하므로 반복문에서 되풀이해 접근해도
 * 저렴하면서 결과는 항상 현재 트리를 반영한다.
 */
public abstract class ElementCollection {

    /**
     * Root of the search.
     * <p>
     * 검색의 루트.
     */
    private final Node root;

    /** True when list membership depends on a form state. 목록 요소가 폼 상태에 따라 바뀌면 true. */
    private final boolean observesFormState;

    /**
     * Cached result.
     * <p>
     * 캐시된 결과.
     */
    private List<Element> cache;

    /**
     * Document version of the cache.
     * <p>
     * 캐시의 문서 버전.
     */
    private long cacheVersion = -1;

    /** Document of the cached result, including across adoption. 캐시한 결과의 문서. 노드의 문서가 바뀌는 경우도 확인한다. */
    private WeakReference<Document> cachedDocument;

    /** Form state version of the cache if observed. 해당하는 경우 캐시한 폼 상태 버전. */
    private long cachedFormVersion = -1;

    /**
     * Creates a collection.
     * <p>
     * 컬렉션을 만든다.
     *
     * @param root root of the search / 검색의 루트
     */
    protected ElementCollection(Node root) {
        this(root, false);
    }

    /** Creates a collection, with optional form-state invalidation. / 필요하면 폼 상태 변경도 반영하는 컬렉션을 만든다.
     * @param root root of the search / 검색의 루트
     * @param observesFormState whether to observe the document's form state / 문서의 폼 상태를 확인할지 여부 */
    ElementCollection(Node root, boolean observesFormState) {
        this.root = root;
        this.observesFormState = observesFormState;
    }

    /**
     * Tells whether an element belongs to the collection.
     * <p>
     * 요소가 컬렉션에 속하는지 알려 준다.
     *
     * @param element candidate descendant of the root / 루트의 후손 후보
     * @return true if it matches / 일치하면 true
     */
    protected abstract boolean matches(Element element);

    /**
     * Tells whether only the children of the root are candidates (otherwise all descendants).
     * <p>
     * 루트의 자식만 후보인지 알려 준다(아니면 모든 후손).
     *
     * @return true for children only / 자식만이면 true
     */
    boolean childrenOnly() {
        return false;
    }

    /** Collects the members in their collection order. / 컬렉션 순서대로 요소를 모은다.
     * @param list destination of the matching elements / 일치하는 요소를 모을 목록 */
    void collect(List<Element> list) {
        if (childrenOnly()) {
            // 자식만 후보이면 자식 중 조건에 맞는 요소를 모은다.
            for (Node child = root.firstChild; child != null; child = child.nextSibling) {
                if (child instanceof Element && matches((Element) child)) {
                    list.add((Element) child);
                }
            }
        } else {
            // 모든 후손을 트리 순서로 훑으며 조건에 맞는 요소를 모은다.
            for (Node node = Node.nextInTree(root, root); node != null; node = Node.nextInTree(node, root)) {
                if (node instanceof Element && matches((Element) node)) {
                    list.add((Element) node);
                }
            }
        }
    }

    /**
     * Returns the current elements.
     * <p>
     * 현재 요소 목록을 반환한다.
     *
     * @return elements in collection order (do not modify) / 컬렉션 순서의 요소(수정 금지)
     */
    protected final List<Element> current() {
        Document document = root.doc;
        long version = document.getMutationVersion();
        long formVersion = observesFormState ? document.getFormSupport().getStateVersion() : -1;
        if (cache == null || cachedDocument.get() != document || cacheVersion != version || cachedFormVersion != formVersion) {
            List<Element> list = new ArrayList<Element>();
            collect(list);
            cache = list;
            cacheVersion = version;
            cachedFormVersion = formVersion;
            if (cachedDocument == null || cachedDocument.get() != document) {
                cachedDocument = new WeakReference<Document>(document);
            }
        }
        return cache;
    }

    /**
     * Returns the number of elements.
     * <p>
     * 요소의 수를 반환한다.
     *
     * @return length / 길이
     */
    public int getLength() {
        return current().size();
    }

    /**
     * Returns the element at an index.
     * <p>
     * 위치의 요소를 반환한다.
     *
     * @param index zero based index / 0 기반 위치
     * @return element or null if out of range / 요소. 범위 밖이면 null
     */
    public Element item(int index) {
        List<Element> list = current();
        return index >= 0 && index < list.size() ? list.get(index) : null;
    }

    /**
     * Returns the first element in the collection with a matching id or, for HTML elements, a matching name attribute.
     * <p>
     * 컬렉션 순서에서 id나 HTML name 속성이 일치하는 첫 요소를 반환한다.
     *
     * @param name id or name / id 또는 name
     * @return element or null / 요소 또는 null
     */
    public Element namedItem(String name) {
        if (name == null || name.length() == 0) {
            return null;
        }
        // 각 요소의 id와 HTML name을 함께 비교해 컬렉션 순서의 첫 일치를 찾는다.
        for (Element e : current()) {
            if (name.equals(e.getId()) || (Namespaces.HTML.equals(e.getNamespaceURI()) && name.equals(e.getAttribute("name")))) {
                return e;
            }
        }
        return null;
    }

    /** Returns supported property names in collection order. / 컬렉션 순서대로 지원 이름 프로퍼티를 반환한다.
     * @return distinct nonempty IDs and HTML names / 중복되지 않는 비어 있지 않은 ID와 HTML 이름 */
    public List<String> supportedNames() {
        Set<String> names = new LinkedHashSet<String>();
        // 먼저 요소의 ID를, HTML 요소이면 이어서 name을 추가한다.
        for (Element e : current()) {
            String id = e.getId();
            if (id != null && id.length() != 0) {
                names.add(id);
            }
            if (Namespaces.HTML.equals(e.getNamespaceURI())) {
                String name = e.getAttribute("name");
                if (name != null && name.length() != 0) {
                    names.add(name);
                }
            }
        }
        return new ArrayList<String>(names);
    }

    /**
     * Returns a snapshot copy of the elements.
     * <p>
     * 요소의 스냅샷 복사본을 반환한다.
     *
     * @return elements / 요소 목록
     */
    public List<Element> toList() {
        return new ArrayList<Element>(current());
    }
}
