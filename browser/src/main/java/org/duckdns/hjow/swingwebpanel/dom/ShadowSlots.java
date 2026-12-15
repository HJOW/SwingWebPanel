package org.duckdns.hjow.swingwebpanel.dom;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Slot assignment and fallback algorithms for the DOM tree. / DOM 트리의 슬롯 할당과 대체 콘텐츠 알고리즘. */
public final class ShadowSlots {
    /** Utility class. / 정적 슬롯 연산 전용 클래스. */
    private ShadowSlots() {
    }

    /** Tests whether the node is an HTML slot. / 노드가 HTML 슬롯인지 확인한다. */
    public static boolean isSlot(Node node) {
        if (!(node instanceof Element)) {
            return false;
        }
        Element element = (Element) node;
        return "slot".equals(element.getLocalName()) && Namespaces.HTML.equals(element.getNamespaceURI());
    }

    /** Tests whether the node may be assigned to a slot. / 노드를 슬롯에 할당할 수 있는지 확인한다. */
    public static boolean isSlottable(Node node) {
        return node instanceof Element || node instanceof Text;
    }

    /** Returns the assigned slot, optionally hiding closed roots from script. / 할당 슬롯을 반환하며 스크립트에는 닫힌 루트를 숨길 수 있다. */
    public static Element assignedSlot(Node node, boolean openOnly) {
        Element parent = node.getParentElement();
        ShadowRoot root = parent == null ? null : parent.getInternalShadowRoot();
        if (root == null || openOnly && !"open".equals(root.getMode()) || !isSlottable(node)) {
            return null;
        }
        // 노드를 포함하는 배정 목록을 찾는다.
        for (Map.Entry<Element, List<Node>> entry : root.slotAssignments().entrySet()) {
            if (entry.getValue().contains(node)) {
                return entry.getKey();
            }
        }
        return null;
    }

    /** Returns a snapshot of assigned nodes or recursively flattened fallback. / 배정된 노드 또는 재귀적으로 펼친 대체 콘텐츠의 스냅샷을 반환한다. */
    public static List<Node> assignedNodes(Element slot, boolean flatten) {
        ShadowRoot root = shadowRoot(slot);
        if (root == null) {
            return Collections.emptyList();
        }
        List<Node> assigned = assignmentsOf(root.slotAssignments(), slot);
        if (!flatten) {
            return Collections.unmodifiableList(assigned);
        }
        List<Node> flattened = new ArrayList<Node>();
        Deque<Iterator<Node>> pending = new ArrayDeque<Iterator<Node>>();
        pending.push(nodesToFlatten(slot, assigned).iterator());
        // 별도 스택으로 중첩 슬롯을 펼쳐 깊은 트리에서도 Java 호출 스택을 늘리지 않는다.
        while (!pending.isEmpty()) {
            Iterator<Node> current = pending.peek();
            if (!current.hasNext()) {
                pending.pop();
                continue;
            }
            Node child = current.next();
            ShadowRoot nested = isSlot(child) ? shadowRoot(child) : null;
            if (nested == null) {
                flattened.add(child);
            } else {
                Element inner = (Element) child;
                pending.push(nodesToFlatten(inner, assignmentsOf(nested.slotAssignments(), inner)).iterator());
            }
        }
        return flattened;
    }

    /** Uses slottable fallback children when there are no assignments. / 할당이 없으면 대체 자식 중 슬롯 가능 노드를 얻는다. */
    private static List<Node> nodesToFlatten(Element slot, List<Node> assigned) {
        if (!assigned.isEmpty()) {
            return assigned;
        }
        List<Node> fallback = new ArrayList<Node>();
        // 대체 콘텐츠의 요소와 텍스트 노드를 순서대로 고른다.
        for (Node child = slot.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (isSlottable(child)) {
                fallback.add(child);
            }
        }
        return fallback;
    }

    /** Stores a manual assignment and returns the slots whose assignments changed. / 수동 할당을 저장하고 할당이 바뀐 슬롯을 반환한다. */
    public static List<Element> assign(Element slot, List<Node> nodes) {
        Set<Node> unique = new LinkedHashSet<Node>(nodes);
        Set<ShadowRoot> affected = new LinkedHashSet<ShadowRoot>();
        affected.add(shadowRoot(slot));
        // 새 목록에서 빠진 노드는 이전 슬롯 링크를 해제한다.
        for (Node previous : slot.manualSlotNodes()) {
            if (!unique.contains(previous)) {
                previous.manualSlot = null;
            }
        }
        // 다른 슬롯에 있던 노드를 옮기고 목록 순서를 유지한다.
        for (Node node : unique) {
            Element previous = node.manualSlot;
            if (previous != null && previous != slot) {
                previous.manualSlotNodes().remove(node);
                affected.add(shadowRoot(previous));
            }
            node.manualSlot = slot;
        }
        slot.setManualSlotNodes(new ArrayList<Node>(unique));
        List<Element> changed = new ArrayList<Element>();
        // 실제 섀도 루트가 있는 슬롯의 수동 할당을 다시 계산한다.
        for (ShadowRoot root : affected) {
            if (root != null) {
                root.document().bumpVersion();
                root.refreshSlots(changed);
            }
        }
        return changed;
    }

    /** Records changes caused by child-list mutations or slot naming attributes. / 자식 목록 및 슬롯 이름 관련 속성에서 발생한 변경을 반환한다. */
    public static List<Element> mutated(MutationRecord record) {
        Node target = record.getTarget();
        if (!target.document().hasShadowTrees()) {
            return Collections.emptyList();
        }
        List<Element> changed = new ArrayList<Element>();
        if (record.getType() == MutationRecord.CHILD_LIST) {
            ShadowRoot asHost = target instanceof Element ? ((Element) target).getInternalShadowRoot() : null;
            if (asHost != null) {
                asHost.refreshSlots(changed);
            }
            ShadowRoot containing = shadowRoot(target);
            if (containing != null) {
                containing.refreshSlots(changed);
                // 빈 슬롯은 대체 자식 목록이 바뀌었을 때도 알린다.
                if (isSlot(target) && assignmentsOf(containing.slotAssignments(), (Element) target).isEmpty()) {
                    changed.add((Element) target);
                }
            }
        } else if (record.getType() == MutationRecord.ATTRIBUTES && record.getAttributeNamespace() == null) {
            String name = record.getAttributeName();
            ShadowRoot root = null;
            if ("slot".equals(name) && target.getParentElement() != null) {
                root = target.getParentElement().getInternalShadowRoot();
            } else if ("name".equals(name) && isSlot(target)) {
                root = shadowRoot(target);
            }
            if (root != null) {
                root.refreshSlots(changed);
            }
        }
        return changed;
    }

    /** Finds all slots and computes each slot's assigned nodes in tree order. / 모든 슬롯을 찾고 트리 순서에 따라 할당 노드를 계산한다. */
    static Map<Element, List<Node>> compute(ShadowRoot root) {
        Map<Element, List<Node>> assigned = new LinkedHashMap<Element, List<Node>>();
        Map<String, List<Node>> named = new HashMap<String, List<Node>>();
        boolean manual = "manual".equals(root.getSlotAssignment());
        Element host = root.getHost();
        // 일반 후손 트리에서 같은 이름의 첫 슬롯을 찾아 두며 중첩 섀도 루트는 따로 처리한다.
        for (Node child = root.getFirstChild(); child != null; child = Node.nextInTree(child, root)) {
            if (!isSlot(child)) {
                continue;
            }
            Element slot = (Element) child;
            List<Node> nodes = new ArrayList<Node>();
            assigned.put(slot, nodes);
            if (manual) {
                // 수동 배정 목록 중 이 호스트의 현재 직계 자식만 수집한다.
                for (Node candidate : slot.manualSlotNodes()) {
                    if (candidate.getParentNode() == host) {
                        nodes.add(candidate);
                    }
                }
            } else {
                String name = name(slot, "name");
                if (!named.containsKey(name)) {
                    named.put(name, nodes);
                }
            }
        }
        if (!named.isEmpty()) {
            // 호스트의 일반 직계 자식을 일치하는 첫 이름의 슬롯에 차례대로 넣는다.
            for (Node child = host.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (isSlottable(child)) {
                    String name = child instanceof Element ? name((Element) child, "slot") : "";
                    List<Node> slot = named.get(name);
                    if (slot != null) {
                        slot.add(child);
                    }
                }
            }
        }
        return assigned;
    }

    /** Returns a name, using the empty default. / 이름을 반환하며 지정되지 않으면 빈 문자열을 쓴다. */
    private static String name(Element element, String attr) {
        String value = element.getAttributeNS(null, attr);
        return value == null ? "" : value;
    }

    /** Gets a slot's assignment, with an empty list for a slot outside the shadow tree. / 할당 목록 또는 트리 밖 슬롯의 빈 목록을 얻는다. */
    static List<Node> assignmentsOf(Map<Element, List<Node>> assignments, Element slot) {
        List<Node> nodes = assignments.get(slot);
        return nodes == null ? Collections.<Node>emptyList() : nodes;
    }

    /** Returns the containing shadow root, or null outside a shadow tree. / 속한 섀도 루트 또는 트리 밖의 null을 반환한다. */
    private static ShadowRoot shadowRoot(Node node) {
        Node root = node.getRootNode();
        return root instanceof ShadowRoot ? (ShadowRoot) root : null;
    }
}
