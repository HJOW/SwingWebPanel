package org.duckdns.hjow.swingwebpanel.js.host;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.MutationRecord;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.dom.StaticNodeList;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.ScriptAbortedException;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;

/**
 * <code>MutationObserver</code> of one page (plan item P15-11): the observers register for a node and a set of change kinds
 * (<code>childList</code>, <code>attributes</code>, <code>characterData</code>, <code>subtree</code>, <code>attributeOldValue</code>,
 * <code>characterDataOldValue</code>, <code>attributeFilter</code>); every DOM change is queued as a record for the observers that match,
 * and the records are delivered to the callbacks at the next microtask checkpoint (after the running script, or after the task). Changes
 * made by a callback are delivered in the same checkpoint. The node lists in a record are snapshots.
 * <p>
 * 한 페이지의 <code>MutationObserver</code>(계획 P15-11): 관찰자는 노드와 변경 종류 집합(<code>childList</code>, <code>attributes</code>,
 * <code>characterData</code>, <code>subtree</code>, <code>attributeOldValue</code>, <code>characterDataOldValue</code>,
 * <code>attributeFilter</code>)을 등록하고, 모든 DOM 변경은 맞는 관찰자의 기록으로 대기열에 들어가며 다음 마이크로태스크 검사점(실행 중인 스크립트나
 * 작업이 끝난 뒤)에 콜백으로 전달된다. 콜백이 만든 변경도 같은 검사점에서 전달된다. 기록의 노드 목록은 스냅샷이다.
 */
final class MutationObservers {

    /** The read-only record fields in the order stored in RecordObject. / RecordObject에 저장되는 순서의 읽기 전용 기록 필드. */
    private static final String[] RECORD_FIELDS = { "type", "target", "addedNodes", "removedNodes", "previousSibling", "nextSibling",
        "attributeName", "attributeNamespace", "oldValue" };

    /** Compares observers by their creation order. / 관찰자의 생성 순서를 비교한다. */
    private static final Comparator<Observer> CREATION_ORDER = new Comparator<Observer>() {
        /** Compares two creation indexes. / 두 생성 인덱스를 비교한다.
         * @param first one observer / 첫 관찰자
         * @param second the other observer / 둘째 관찰자
         * @return negative, zero, or positive based on order / 순서에 따라 음수, 0 또는 양수 */
        public int compare(Observer first, Observer second) {
            return first.creationIndex == second.creationIndex ? 0 : first.creationIndex < second.creationIndex ? -1 : 1;
        }
    };

    /** A record with properties supplied by the MutationRecord prototype. / MutationRecord 프로토타입이 프로퍼티를 제공하는 기록. */
    private static final class RecordObject extends JsObject {

        /** The values associated with the changes delivered to this observer. / 이 관찰자에 전달된 변경에 해당하는 값. */
        private final JsValue[] fields;

        /** Wraps the delivered values. / 전달할 값을 래핑한다.
         * @param proto the mutation record prototype / 변경 기록 프로토타입
         * @param fields field values in RECORD_FIELDS order / RECORD_FIELDS 순서대로 정렬된 필드 값 */
        RecordObject(JsObject proto, JsValue[] fields) {
            super(proto);
            this.fields = fields;
        }
    }

    /**
     * What one observer watches on one node.
     * <p>
     * 관찰자 하나가 노드 하나에서 보는 것.
     */
    private static final class Registration {
        /**
         * The observed node.
         * <p>
         * 관찰하는 노드.
         */
        Node target;
        /**
         * Whether child list changes are reported.
         * <p>
         * 자식 목록 변경을 보고하는지 여부.
         */
        boolean childList;
        /**
         * Whether attribute changes are reported.
         * <p>
         * 속성 변경을 보고하는지 여부.
         */
        boolean attributes;
        /**
         * Whether character data changes are reported.
         * <p>
         * 문자 데이터 변경을 보고하는지 여부.
         */
        boolean characterData;
        /**
         * Whether the whole subtree is observed.
         * <p>
         * 하위 트리 전체를 관찰하는지 여부.
         */
        boolean subtree;
        /**
         * Whether the old attribute value is recorded.
         * <p>
         * 이전 속성 값을 기록하는지 여부.
         */
        boolean attributeOldValue;
        /**
         * Whether the old character data is recorded.
         * <p>
         * 이전 문자 데이터를 기록하는지 여부.
         */
        boolean characterDataOldValue;
        /**
         * The attribute names to report, or null for all.
         * <p>
         * 보고할 속성 이름. 모두이면 null.
         */
        Set<String> attributeFilter;
    }

    /** A removed subtree that still uses the original observation options. / 원래 관찰 옵션을 계속 적용하는 제거된 하위 트리. */
    private static final class TransientRegistration {

        /** Root of the removed subtree. / 제거된 하위 트리의 루트. */
        final Node root;

        /** The original registration that supplies the options. / 옵션을 제공하는 원래 등록. */
        final Registration source;

        /** Keeps a detached root under observation until delivery. / 알림 시점까지 분리된 루트를 관찰한다.
         * @param root the removed root / 제거된 루트
         * @param source the original registration / 원래 등록 */
        TransientRegistration(Node root, Registration source) {
            this.root = root;
            this.source = source;
        }
    }

    /**
     * One observer.
     * <p>
     * 관찰자 하나.
     */
    private static final class Observer {
        /** Creation position within the page. / 페이지에서 생성한 순번. */
        final long creationIndex;

        /**
         * The callback function.
         * <p>
         * 콜백 함수.
         */
        JsObject callback;
        /**
         * The script object of the observer.
         * <p>
         * 관찰자의 스크립트 객체.
         */
        JsObject self;
        /**
         * The registrations.
         * <p>
         * 등록 목록.
         */
        final List<Registration> registrations = new ArrayList<Registration>();
        /** Detached subtrees that are watched until the next delivery. / 다음 알림 시점까지 관찰하는 분리된 하위 트리. */
        final List<TransientRegistration> transients = new ArrayList<TransientRegistration>();
        /**
         * The queued records as script objects.
         * <p>
         * 스크립트 객체로 만든 대기 중인 기록.
         */
        final List<JsValue> queue = new ArrayList<JsValue>();

        /** Creates an observer at the given position. / 주어진 순번의 관찰자를 만든다.
         * @param creationIndex the creation position / 생성 순번 */
        Observer(long creationIndex) {
            this.creationIndex = creationIndex;
        }
    }

    /**
     * The page.
     * <p>
     * 페이지.
     */
    private final PageScripts page;

    /**
     * All observers that have registrations or queued records.
     * <p>
     * 등록이나 대기 기록이 있는 모든 관찰자.
     */
    private final List<Observer> observers = new ArrayList<Observer>();

    /** Observers that need a notification or transient cleanup. / 알림 또는 임시 등록 해제가 필요한 관찰자. */
    private final Set<Observer> pending = new HashSet<Observer>();

    /** Slots that will receive a slotchange event after the observer callbacks. / 관찰자 콜백 이후 slotchange 이벤트를 받을 슬롯. */
    private final Set<Element> pendingSlots = new LinkedHashSet<Element>();

    /** Sequence number for the next observer. / 다음 관찰자의 생성 순번. */
    private long nextCreationIndex;

    /**
     * The prototype of the records (the interface <code>MutationRecord</code>).
     * <p>
     * 기록의 프로토타입(<code>MutationRecord</code> 인터페이스).
     */
    private JsObject recordProto;

    /** Whether there is already a queued or deferred notification. / 대기 중이거나 미뤄 둔 통지가 있는지 여부. */
    private boolean notificationQueued;

    /** The microtask that publishes pending records. / 대기 기록을 전달하는 마이크로태스크. */
    private final Runnable notification = new Runnable() {
        /** Delivers the notification once the active checkpoint allows it. / 현재 검사점이 허용하면 통지를 전달한다. */
        public void run() {
            if (hasPendingNotification() && !PageScripts.permitMutationDelivery(MutationObservers.this)) {
                return;
            }
            notificationQueued = false;
            deliver();
        }
    };

    /**
     * Creates the helper.
     * <p>
     * 도우미를 만든다.
     *
     * @param page the page / 페이지
     */
    MutationObservers(PageScripts page) {
        this.page = page;
    }

    /**
     * Installs the <code>MutationObserver</code> constructor on the global object.
     * <p>
     * 전역 객체에 <code>MutationObserver</code> 생성자를 설치한다.
     *
     * @param g the global object / 전역 객체
     */
    void install(JsObject g) {
        final JsRealm realm = page.getRealm();
        recordProto = InterfaceNames.define(page, g, "MutationRecord");
        installRecordAccessors(realm);
        final JsObject proto = realm.newObject();
        NativeFunction ctor = new NativeFunction(realm, "MutationObserver", 1, new NativeFunction.Call() {
            /**
             * Calling without new is an error.
             * <p>
             * new 없이 부르면 오류이다.
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args arguments / 인수
             * @return never / 반환하지 않음
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("Failed to construct 'MutationObserver': Please use the 'new' operator.");
            }
        }, new NativeFunction.Construct() {
            /**
             * Creates an observer with its callback.
             * <p>
             * 콜백과 함께 관찰자를 만든다.
             *
             * @param r         the realm / realm
             * @param args      arguments / 인수
             * @param newTarget the new target / new 대상
             * @return the observer object / 관찰자 객체
             */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsValue cb = Js.arg(args, 0);
                if (!cb.isCallable()) {
                    throw JsException.typeError("Failed to construct 'MutationObserver': The callback provided as parameter 1 is not a "
                            + "function.");
                }
                Observer o = new Observer(nextCreationIndex++);
                o.callback = (JsObject) cb;
                o.self = new ObserverObject(Ops.getPrototypeFromConstructor(r, newTarget, proto), o);
                return o.self;
            }
        });
        ctor.defineData("prototype", proto, false, false, false);
        proto.defineBuiltin("constructor", ctor);
        realm.method(proto, "observe", 1, new NativeFunction.Call() {
            /**
             * Starts observing a node.
             * <p>
             * 노드 관찰을 시작한다.
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args arguments / 인수
             * @return undefined / undefined
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                observe(r, observerOf(self), Js.arg(args, 0), Js.arg(args, 1));
                return Js.UNDEFINED;
            }
        });
        realm.method(proto, "disconnect", 0, new NativeFunction.Call() {
            /**
             * Stops observing and drops the queued records.
             * <p>
             * 관찰을 멈추고 대기 중인 기록을 버린다.
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args arguments / 인수
             * @return undefined / undefined
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Observer o = observerOf(self);
                o.registrations.clear();
                o.transients.clear();
                o.queue.clear();
                observers.remove(o);
                pending.remove(o);
                return Js.UNDEFINED;
            }
        });
        realm.method(proto, "takeRecords", 0, new NativeFunction.Call() {
            /**
             * Returns and clears the queued records.
             * <p>
             * 대기 중인 기록을 반환하고 비운다.
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args arguments / 인수
             * @return the records / 기록
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Observer o = observerOf(self);
                JsValue arr = r.newArray(new ArrayList<JsValue>(o.queue));
                o.queue.clear();
                return arr;
            }
        });
        g.defineBuiltin("MutationObserver", ctor);
    }

    /** Installs the read-only getters of the record interface. / 기록 인터페이스의 읽기 전용 getter를 설치한다.
     * @param realm the realm that owns the prototype / 프로토타입을 소유하는 렐름 */
    private void installRecordAccessors(JsRealm realm) {
        // 각 필드의 getter를 기록 프로토타입에 연결한다.
        for (int i = 0; i < RECORD_FIELDS.length; i++) {
            final int index = i;
            final String name = RECORD_FIELDS[i];
            JsObject getter = realm.newFunction("get " + name, 0, new NativeFunction.Call() {
                /** Reads the field of a branded mutation record. / 변경 기록 수신자에서 필드를 읽는다.
                 * @param currentRealm the current realm / 현재 렐름
                 * @param self the record receiver / 기록 수신자
                 * @param args the supplied arguments / 전달된 인수
                 * @return the stored value / 저장된 값 */
                public JsValue call(JsRealm currentRealm, JsValue self, JsValue[] args) {
                    if (!(self instanceof RecordObject)) {
                        throw JsException.typeError("MutationRecord." + name + " requires a mutation record");
                    }
                    return ((RecordObject) self).fields[index];
                }
            });
            recordProto.defineAccessor(name, getter, null, true, true);
        }
    }

    /**
     * The script object of an observer.
     * <p>
     * 관찰자의 스크립트 객체.
     */
    private static final class ObserverObject extends JsObject {
        /**
         * The observer behind the object.
         * <p>
         * 객체 뒤의 관찰자.
         */
        final Observer observer;

        /**
         * Creates the object.
         * <p>
         * 객체를 만든다.
         *
         * @param proto    the prototype / 프로토타입
         * @param observer the observer / 관찰자
         */
        ObserverObject(JsObject proto, Observer observer) {
            super(proto);
            this.observer = observer;
        }
    }

    /**
     * Returns the observer behind a receiver or throws a TypeError.
     * <p>
     * 수신자 뒤의 관찰자를 반환하거나 TypeError 를 던진다.
     *
     * @param self this value / this 값
     * @return the observer / 관찰자
     */
    private static Observer observerOf(JsValue self) {
        if (self instanceof ObserverObject) {
            return ((ObserverObject) self).observer;
        }
        throw JsException.typeError("Illegal invocation");
    }

    /**
     * Implements <code>observe(target, options)</code>.
     * <p>
     * <code>observe(target, options)</code> 를 구현한다.
     *
     * @param realm   the realm used to convert the filter / 필터 변환에 쓰는 렐름
     * @param o       the observer / 관찰자
     * @param target  the target value / 대상 값
     * @param options the options value / 옵션 값
     */
    private void observe(JsRealm realm, Observer o, JsValue target, JsValue options) {
        Node node = (Node) DomBridge.targetOf(target, Node.class);
        if (node == null) {
            throw JsException.typeError("Failed to execute 'observe' on 'MutationObserver': parameter 1 is not of type 'Node'.");
        }
        if (!options.isObject()) {
            throw JsException.typeError("Failed to execute 'observe' on 'MutationObserver': The options object must set at least one of "
                    + "'attributes', 'characterData', or 'childList' to true.");
        }
        JsObject op = (JsObject) options;
        Registration r = new Registration();
        r.target = node;
        // Web IDL 사전의 이름순으로 getter를 부르고 반환값을 즉시 변환한다.
        JsValue filter = op.get("attributeFilter");
        if (!filter.isUndefined()) {
            r.attributeFilter = attributeFilter(realm, filter);
        }
        JsValue attrOld = op.get("attributeOldValue");
        r.attributeOldValue = Ops.toBoolean(attrOld);
        JsValue attributes = op.get("attributes");
        JsValue characterData = op.get("characterData");
        JsValue dataOld = op.get("characterDataOldValue");
        r.characterDataOldValue = Ops.toBoolean(dataOld);
        r.childList = Ops.toBoolean(op.get("childList"));
        r.subtree = Ops.toBoolean(op.get("subtree"));
        // 선택 멤버가 명시됐는지에 따라 생략한 관찰 종류를 활성화한다.
        r.attributes = attributes.isUndefined() ? (!attrOld.isUndefined() || r.attributeFilter != null) : Ops.toBoolean(attributes);
        r.characterData = characterData.isUndefined() ? !dataOld.isUndefined() : Ops.toBoolean(characterData);
        if (!r.childList && !r.attributes && !r.characterData) {
            throw JsException.typeError("Failed to execute 'observe' on 'MutationObserver': The options object must set at least one of "
                    + "'attributes', 'characterData', or 'childList' to true.");
        }
        if ((r.attributeOldValue && !r.attributes) || (r.attributeFilter != null && !r.attributes)
                || (r.characterDataOldValue && !r.characterData)) {
            throw JsException.typeError("Failed to execute 'observe' on 'MutationObserver': The options object is inconsistent.");
        }
        // 같은 노드의 이전 등록은 새 등록으로 바꾼다.
        for (int i = o.registrations.size() - 1; i >= 0; i--) {
            if (o.registrations.get(i).target == node) {
                Registration previous = o.registrations.remove(i);
                // 바꾼 등록에서 파생된 임시 관찰도 없앤다.
                for (int j = o.transients.size() - 1; j >= 0; j--) {
                    if (o.transients.get(j).source == previous) {
                        o.transients.remove(j);
                    }
                }
            }
        }
        o.registrations.add(r);
        if (!observers.contains(o)) {
            observers.add(o);
        }
    }

    /** Converts a JavaScript iterable into a set of DOMString filter names. / 자바스크립트 이터러블을 DOMString 필터 이름 집합으로 변환한다.
     * @param realm realm used to resolve the iterator / 이터레이터를 찾는 렐름
     * @param value the sequence input / 시퀀스 입력
     * @return the converted names / 변환한 이름 집합 */
    private static Set<String> attributeFilter(JsRealm realm, JsValue value) {
        if (!value.isObject()) {
            throw JsException.typeError("MutationObserver attributeFilter must be an iterable object.");
        }
        IteratorRecord iterator = IteratorRecord.from(realm, value);
        Set<String> names = new HashSet<String>();
        // 이터레이터가 준 각 값을 읽은 순서대로 문자열로 변환한다.
        for (JsValue name = iterator.stepValue(); name != null; name = iterator.stepValue()) {
            realm.getLimits().tick();
            names.add(Ops.toString(name));
        }
        return names;
    }

    /**
     * Queues a DOM change for every observer that watches it.
     * <p>
     * 변경을 지켜보는 모든 관찰자의 대기열에 DOM 변경을 넣는다.
     *
     * @param rec the change / 변경
     */
    void record(MutationRecord rec) {
        if (observers.isEmpty()) {
            return;
        }
        // 관찰자마다 일반·임시 등록을 모아 변경 하나를 한 번만 기록한다.
        for (int i = 0; i < observers.size(); i++) {
            Observer o = observers.get(i);
            boolean match = false;
            boolean includeOldValue = false;
            // 일반 등록에서 변경과 일치하는 옵션을 찾는다.
            for (Registration r : o.registrations) {
                if (matches(r, r.target, rec)) {
                    match = true;
                    includeOldValue |= reportsOldValue(r, rec);
                }
            }
            // 제거된 트리에서 생긴 변경에도 원래 관찰 옵션을 적용한다.
            for (TransientRegistration r : o.transients) {
                if (matches(r.source, r.root, rec)) {
                    match = true;
                    includeOldValue |= reportsOldValue(r.source, rec);
                }
            }
            if (match) {
                o.queue.add(toJs(rec, includeOldValue));
            }
            boolean retained = !rec.getRemovedNodes().isEmpty() && observeRemovedSubtrees(o, rec);
            if (match || retained) {
                pending.add(o);
            }
        }
        // 첫 알림만 다른 마이크로태스크와 같은 큐에 예약한다.
        queueNotification();
    }

    /** Schedules one event per slot at the mutation observer checkpoint. / 변경 관찰자 검사점에서 슬롯당 이벤트 하나를 예약한다. */
    void signalSlots(List<Element> slots) {
        if (!slots.isEmpty()) {
            pendingSlots.addAll(slots);
            queueNotification();
        }
    }

    /** Tests whether observers or slots await delivery. / 관찰자 또는 슬롯이 알림을 기다리는지 확인한다. */
    private boolean hasPendingNotification() {
        return !pending.isEmpty() || !pendingSlots.isEmpty();
    }

    /** Schedules the next checkpoint notification only once. / 다음 검사점 통지를 한 번만 예약한다. */
    private void queueNotification() {
        if (hasPendingNotification() && !notificationQueued) {
            notificationQueued = true;
            PromiseJobs.enqueue(page.getRealm(), notification);
        }
    }

    /** Keeps each removed root under observation for matching subtree registrations.
     * 조건에 맞는 하위 트리 등록으로 제거된 각 루트를 계속 관찰한다.
     * @param observer the observer / 관찰자
     * @param record the child list change / 자식 목록 변경
     * @return whether any transient registration was added / 임시 등록을 추가했으면 true */
    private static boolean observeRemovedSubtrees(Observer observer, MutationRecord record) {
        Node parent = record.getTarget();
        Set<Registration> sources = new HashSet<Registration>();
        // 원래 부모를 지켜보는 일반 하위 트리 등록을 찾는다.
        for (Registration r : observer.registrations) {
            if (r.subtree && r.target.contains(parent)) {
                sources.add(r);
            }
        }
        // 이미 분리된 트리에서 자식이 다시 분리돼도 같은 출처로 계속 관찰한다.
        for (TransientRegistration r : observer.transients) {
            if (r.root.contains(parent)) {
                sources.add(r.source);
            }
        }
        boolean added = false;
        // 각 제거 노드에 출처별로 아직 없는 임시 등록을 만든다.
        for (Node root : record.getRemovedNodes()) {
            for (Registration source : sources) {
                boolean found = false;
                // 같은 루트와 출처가 이미 있으면 한 번만 유지한다.
                for (TransientRegistration r : observer.transients) {
                    if (r.root == root && r.source == source) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    observer.transients.add(new TransientRegistration(root, source));
                    added = true;
                }
            }
        }
        return added;
    }

    /**
     * Tells whether a registration watches a change.
     * <p>
     * 등록이 변경을 지켜보는지 알려 준다.
     *
     * @param r   the registration / 등록
     * @param root the observed root / 관찰 루트
     * @param rec the change / 변경
     * @return true if it matches / 맞으면 true
     */
    private static boolean matches(Registration r, Node root, MutationRecord rec) {
        Node t = rec.getTarget();
        if (t != root && !(r.subtree && root.contains(t))) {
            return false;
        }
        if (rec.getType() == MutationRecord.CHILD_LIST) {
            return r.childList;
        } else if (rec.getType() == MutationRecord.ATTRIBUTES) {
            if (!r.attributes) {
                return false;
            }
            return r.attributeFilter == null || (rec.getAttributeNamespace() == null && r.attributeFilter.contains(rec.getAttributeName()));
        }
        return r.characterData;
    }

    /** Tells whether a matching registration requests the old value. / 일치한 등록이 이전 값을 요청하는지 알려 준다.
     * @param registration the registration / 등록
     * @param record the change / 변경
     * @return whether the old value is requested / 이전 값을 요청하면 true */
    private static boolean reportsOldValue(Registration registration, MutationRecord record) {
        return record.getType() == MutationRecord.ATTRIBUTES ? registration.attributeOldValue
                : record.getType() == MutationRecord.CHARACTER_DATA && registration.characterDataOldValue;
    }

    /**
     * Builds the script object of a record.
     * <p>
     * 기록의 스크립트 객체를 만든다.
     *
     * @param rec the change / 변경
     * @param old whether a matching registration wants the old value / 맞는 등록에서 이전 값을 원하는지 여부
     * @return the record object / 기록 객체
     */
    private JsValue toJs(MutationRecord rec, boolean old) {
        DomBridge b = page.getBridge();
        return new RecordObject(recordProto, new JsValue[] {
            Js.str(rec.getTypeName()), b.toJs(rec.getTarget()), b.toJs(new StaticNodeList(rec.getAddedNodes())),
            b.toJs(new StaticNodeList(rec.getRemovedNodes())), b.toJs(rec.getPreviousSibling()), b.toJs(rec.getNextSibling()),
            rec.getAttributeName() == null ? Js.NULL : Js.str(rec.getAttributeName()),
            rec.getAttributeNamespace() == null ? Js.NULL : Js.str(rec.getAttributeNamespace()),
            old && rec.getOldValue() != null ? Js.str(rec.getOldValue()) : Js.NULL
        });
    }

    /**
     * Requeues a notification held because the previous checkpoint reached its limit.
     * <p>
     * 앞선 검사점의 한도 때문에 미룬 통지를 다시 큐에 넣는다.
     */
    void requeueNotification() {
        notificationQueued = hasPendingNotification();
        if (notificationQueued) {
            page.getRealm().enqueueJob(notification);
        }
    }

    /** Delivers a snapshot of the pending observers. / 대기 중인 관찰자의 스냅샷을 순서대로 통지한다. */
    private void deliver() {
        if (!hasPendingNotification()) {
            return;
        }
        List<Observer> delivery = new ArrayList<Observer>(pending);
        pending.clear();
        List<Element> slots = new ArrayList<Element>(pendingSlots);
        pendingSlots.clear();
        Collections.sort(delivery, CREATION_ORDER);
        // 이번 회차에 예약한 관찰자만 처리한다. 콜백에서 새로 예약하면 다음 회차가 처리한다.
        for (Observer o : delivery) {
            // 기록을 takeRecords로 먼저 꺼냈어도 알림 시점에는 분리된 등록을 해제한다.
            o.transients.clear();
            if (o.queue.isEmpty()) {
                continue;
            }
            JsValue records = page.getRealm().newArray(new ArrayList<JsValue>(o.queue));
            o.queue.clear();
            try {
                Ops.call(o.callback, o.self, new JsValue[] { records, o.self });
            } catch (JsException e) {
                page.reportError(e);
            } catch (ScriptAbortedException e) {
                page.reportError(e);
            }
        }
        // 관찰자 콜백을 마친 뒤 같은 검사점에 모인 슬롯 변경을 전달한다.
        for (Element slot : slots) {
            page.dispatchTrustedEvent(slot, new Event("slotchange", true, false));
        }
    }

    /**
     * Drops all observers (the page is disposed).
     * <p>
     * 모든 관찰자를 버린다(페이지가 폐기됨).
     */
    void dispose() {
        observers.clear();
        pending.clear();
        pendingSlots.clear();
        notificationQueued = false;
    }
}
