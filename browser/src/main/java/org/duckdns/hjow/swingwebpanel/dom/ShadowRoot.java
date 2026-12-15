package org.duckdns.hjow.swingwebpanel.dom;

/** Root of a tree belonging to a shadow host. / 섀도 호스트에 속하는 트리의 루트. */
public final class ShadowRoot extends DocumentFragment {
    /** Element hosting this tree. / 이 트리를 소유하는 요소. */
    private final Element host;
    /** Visibility of the root via the host. / 호스트에서 루트를 공개할지 지정하는 모드. */
    private final String mode;
    /** Whether the host delegates focus into this tree. / 호스트가 트리 안에 포커스를 위임하는지 여부. */
    private final boolean delegatesFocus;
    /** Slot assignment policy. / 슬롯 할당 방식. */
    private final String slotAssignment;
    /** Whether the host's clone includes this root. / 호스트를 복제할 때 루트를 복제하는지 여부. */
    private final boolean clonable;
    /** Whether markup serialization can include this root. / 마크업 직렬화에 이 루트를 포함할 수 있는지 여부. */
    private final boolean serializable;
    /** Whether attachShadow can claim the parser-created root. / attachShadow로 파서가 만든 루트를 인수할 수 있는지 여부. */
    private boolean declarative;

    /** Constructs a root with the host's owner document. / 호스트와 소유 문서가 같은 루트를 만든다. */
    ShadowRoot(Element host, String mode, boolean delegatesFocus, String slotAssignment, boolean clonable, boolean serializable,
            boolean declarative) {
        super(host.getOwnerDocument());
        this.host = host;
        this.mode = mode;
        this.delegatesFocus = delegatesFocus;
        this.slotAssignment = slotAssignment;
        this.clonable = clonable;
        this.serializable = serializable;
        this.declarative = declarative;
    }

    /** Returns the shadow host. / 섀도 호스트를 반환한다. */
    public Element getHost() { return host; }

    /** Returns open or closed. / open 또는 closed를 반환한다. */
    public String getMode() { return mode; }

    /** Returns the focus delegation flag. / 포커스 위임 플래그를 반환한다. */
    public boolean getDelegatesFocus() { return delegatesFocus; }

    /** Returns named or manual. / named 또는 manual을 반환한다. */
    public String getSlotAssignment() { return slotAssignment; }

    /** Returns whether cloning the host can copy this root. / 호스트 복제 시 루트를 복제할 수 있는지 반환한다. */
    public boolean getClonable() { return clonable; }

    /** Returns whether serialization may include this root. / 직렬화에 이 루트를 포함할 수 있는지 반환한다. */
    public boolean getSerializable() { return serializable; }

    /** Returns whether this root may be claimed by the host. / 호스트가 이 루트를 인수할 수 있는지 반환한다. */
    boolean isDeclarative() { return declarative; }

    /** Claims the declarative root and clears the parser-created children. / 선언적 루트를 인수하고 파서가 만든 자식을 제거한다. */
    void claim() {
        replaceChildren();
        declarative = false;
    }

    /** Serializes the root's children. / 루트의 자식을 직렬화한다. */
    public String getInnerHtml() {
        return document().requireMarkupSupport().serialize(this, false);
    }

    /** Parses and replaces the root's children in the context of its host. / 호스트를 문맥으로 마크업을 분석해 루트의 자식을 교체한다. */
    public void setInnerHtml(String markup) {
        DocumentFragment fragment = document().requireMarkupSupport().parseFragment(host, markup == null ? "" : markup);
        replaceChildren(fragment);
    }

    /** Copies the root and its tree to the cloned host. / 복제한 호스트에 루트와 트리를 복제한다. */
    ShadowRoot copyForHost(Element target) {
        ShadowRoot copy = new ShadowRoot(target, mode, delegatesFocus, slotAssignment, clonable, serializable, declarative);
        // 호스트를 얕게 복제할 때도 섀도 루트의 하위 트리는 모두 복제한다.
        for (Node child = getFirstChild(); child != null; child = child.getNextSibling()) {
            copy.appendUnchecked(child.cloneInternal(target.getOwnerDocument(), true));
        }
        return copy;
    }
}
