package org.duckdns.hjow.swingwebpanel.dom.html;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.dom.NodeList;

/**
 * The live <code>labels</code> list of a labelable element: the <code>label</code> elements, in tree order, whose labeled control is the element.
 * <p>
 * 라벨을 붙일 수 있는 요소의 라이브 <code>labels</code> 목록: labeled control 이 그 요소인 <code>label</code> 요소(트리 순서).
 */
final class LabelList implements NodeList {

    /** The labeled element. / 라벨이 붙은 요소. */
    private final HtmlControl control;

    /** The root used by the last query. / 마지막 조회에 사용한 루트. */
    private Node cachedRoot;

    /** The document version used by the last query. / 마지막 조회에 사용한 문서 버전. */
    private long cachedVersion = -1;

    /** The labels at that version. / 해당 버전의 라벨. */
    private List<Node> cachedLabels;

    /**
     * Creates the list of an element.
     * <p>
     * 요소의 목록을 만든다.
     *
     * @param control the labelable element / 라벨을 붙일 수 있는 요소
     */
    LabelList(HtmlControl control) {
        this.control = control;
    }

    /**
     * Collects the labels in the tree that contains the element.
     * <p>
     * 요소가 속한 트리에서 label 을 모은다.
     *
     * @return the labels / label 들
     */
    private List<Node> current() {
        Node root = control.getRootNode();
        long version = control.document().getMutationVersion();
        if (root != cachedRoot || version != cachedVersion) {
            List<Node> labels = new ArrayList<Node>();
            // 분리된 label 자신이 트리 루트일 수 있으므로 루트부터 라벨 후보를 검사한다.
            for (Node n = root; n != null; n = Node.nextInTree(n, root)) {
                if (n instanceof HtmlLabelElement && ((HtmlLabelElement) n).getControl() == control) {
                    labels.add(n);
                }
            }
            cachedRoot = root;
            cachedVersion = version;
            cachedLabels = labels;
        }
        return cachedLabels;
    }

    /** Returns the current number of labels. / 현재 라벨 수를 반환한다.
     * @return the length / 길이 */
    public int getLength() {
        return current().size();
    }

    /** Returns the label at the given index. / 지정한 위치의 라벨을 반환한다.
     * @param index the zero-based index / 0 기반 인덱스
     * @return the label or null outside the list / 라벨. 목록 밖이면 null */
    public Node item(int index) {
        List<Node> labels = current();
        return index >= 0 && index < labels.size() ? labels.get(index) : null;
    }

    /** Copies the current labels into a Java list. / 현재 라벨의 Java 목록 복사본을 만든다.
     * @return a snapshot of the labels / 라벨 스냅샷 */
    public List<Node> toList() {
        return new ArrayList<Node>(current());
    }
}
