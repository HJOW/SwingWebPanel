package org.duckdns.hjow.swingwebpanel.dom;

import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/** The tree used for rendering and input after expanding shadow roots and slots. / 섀도 루트와 슬롯을 펼친 렌더링 및 입력 트리. */
public final class FlatTree {
    /** Utility class. / 정적 트리 연산 전용 클래스. */
    private FlatTree() {
    }

    /** Returns children in rendered order, including assigned or fallback nodes. / 배정 노드 또는 대체 노드를 포함한 렌더링 순서의 자식을 반환한다. */
    public static Iterable<Node> children(Node node) {
        Node source = node;
        if (node instanceof Element) {
            Element element = (Element) node;
            ShadowRoot root = element.getInternalShadowRoot();
            if (root != null) {
                source = root;
            } else if (ShadowSlots.isSlot(element)) {
                List<Node> assigned = ShadowSlots.assignedNodes(element, false);
                if (!assigned.isEmpty()) {
                    return assigned;
                }
            }
        }
        return new Children(source.getFirstChild());
    }

    /** Resolves the element parent for inheritance or input traversal. / 상속 또는 입력 순회에 사용할 부모 요소를 반환한다. */
    public static Element parentElement(Node node) {
        Node parent = node.getParentNode();
        if (parent instanceof ShadowRoot) {
            return ((ShadowRoot) parent).getHost();
        }
        if (!(parent instanceof Element)) {
            return null;
        }
        Element element = (Element) parent;
        if (element.getInternalShadowRoot() != null) {
            return ShadowSlots.assignedSlot(node, false);
        }
        if (ShadowSlots.isSlot(element) && !ShadowSlots.assignedNodes(element, false).isEmpty()) {
            return null;
        }
        return element;
    }

    /** Checks whether the flat element tree contains the target. / 합성 요소 트리가 대상을 포함하는지 확인한다. */
    public static boolean contains(Element ancestor, Element target) {
        // 호스트 및 슬롯 경계를 포함하는 조상 경로를 검사한다.
        for (Element element = target; element != null; element = parentElement(element)) {
            if (element == ancestor) {
                return true;
            }
        }
        return false;
    }

    /** Returns the element or a host visible from the given tree scope. / 주어진 트리 범위에서 보이는 요소 또는 호스트를 반환한다. */
    public static Element inScope(Element element, Node scope) {
        Element target = element;
        // 조회 범위에 닿을 때까지 내부 트리의 호스트 쪽으로 올라간다.
        while (target != null) {
            Node root = target.getRootNode();
            if (root == scope) {
                return target;
            }
            target = root instanceof ShadowRoot ? ((ShadowRoot) root).getHost() : null;
        }
        return null;
    }

    /** Returns the shadow tree containing a node, or null in the light tree. / 노드가 속한 섀도 트리를 반환하며 일반 트리라면 null을 반환한다. */
    public static ShadowRoot shadowRoot(Node node) {
        if (!node.document().hasShadowTrees()) {
            return null;
        }
        Node root = node.getRootNode();
        return root instanceof ShadowRoot ? (ShadowRoot) root : null;
    }

    /** Supplies an iterator over a normal sibling chain without copying it. / 일반 형제 연결을 복사 없이 순회한다. */
    private static final class Children implements Iterable<Node> {
        /** First item in the chain. / 형제 연결의 첫 항목. */
        private final Node first;

        /** Captures the first member. / 첫 항목을 저장한다. */
        Children(Node first) {
            this.first = first;
        }

        /** Iterates from the first child. / 첫 자식부터 순회한다. */
        public Iterator<Node> iterator() {
            return new Iterator<Node>() {
                /** Next sibling to return. / 다음에 반환할 형제. */
                private Node next = first;

                /** Tests whether a child remains. / 다음 자식이 있는지 확인한다. */
                public boolean hasNext() { return next != null; }

                /** Returns the next child. / 다음 자식을 반환한다. */
                public Node next() {
                    if (next == null) {
                        throw new NoSuchElementException();
                    }
                    Node result = next;
                    next = next.getNextSibling();
                    return result;
                }

                /** Preserves the DOM during rendering traversal. / 렌더링 순회 중 DOM을 유지한다. */
                public void remove() { throw new UnsupportedOperationException(); }
            };
        }
    }
}
