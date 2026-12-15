package org.duckdns.hjow.swingwebpanel.js.host;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.js.IteratorHelper;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsArray;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/** Performance Timeline observation and task delivery for one page. / 페이지의 성능 타임라인 관찰 및 작업 전달. */
final class PagePerformanceObservers {
    /** Supported timeline entry types in the required lexical order. / 요구하는 사전 순서의 성능 항목 종류. */
    private static final String[] TYPES = { "mark", "measure", "navigation", "resource" };

    /** Page script environment. / 페이지 스크립트 환경. */
    private final PageScripts page;
    /** Timeline that owns the buffered entries. / 버퍼의 항목을 소유하는 타임라인. */
    private final PagePerformance timeline;
    /** Registered observers in observation order. / 등록된 관찰자를 등록 순서로 보관한다. */
    private final Set<Observer> observers = new LinkedHashSet<Observer>();
    /** Interface prototype used by callback entry lists. / 콜백에 전달할 항목 목록의 인터페이스 프로토타입. */
    private JsObject listPrototype;
    /** Scheduled notification handle, if supplied by the host. / 호스트가 제공한 통지 작업의 핸들. */
    private Scheduler.Handle pending;
    /** Whether a notification is already queued. / 통지 작업이 이미 대기 중인지 여부. */
    private boolean queued;

    /** Creates the observation controller. / 관찰 제어기를 만든다. */
    PagePerformanceObservers(PageScripts page, PagePerformance timeline) {
        this.page = page;
        this.timeline = timeline;
    }

    /** Installs observer and entry-list interfaces. / 관찰자와 항목 목록 인터페이스를 설치한다. */
    void install(JsObject global) {
        final JsRealm realm = page.getRealm();
        final JsObject prototype = new JsObject(realm.getObjectPrototype());
        NativeFunction ctor = new NativeFunction(realm, "PerformanceObserver", 1, new NativeFunction.Call() {
            /** Requires the constructor invocation form. / 생성자 호출 형식을 요구한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("PerformanceObserver requires new");
            }
        }, new NativeFunction.Construct() {
            /** Creates an unregistered observer. / 등록되지 않은 관찰자를 만든다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsValue callback = Js.arg(args, 0);
                if (!callback.isCallable()) {
                    throw JsException.typeError("PerformanceObserver callback must be callable");
                }
                return new Observer(Ops.getPrototypeFromConstructor(r, newTarget, prototype), callback);
            }
        });
        ctor.defineData("prototype", prototype, false, false, false);
        JsArray types = realm.newArray();
        // 지원 목록의 각 인덱스와 길이를 쓰거나 지울 수 없도록 정의한다.
        for (int i = 0; i < TYPES.length; i++) {
            types.defineOwnProperty(String.valueOf(i), PropertyDescriptor.data(Js.str(TYPES[i]), false, true, false));
        }
        types.defineOwnProperty("length", PropertyDescriptor.data(Js.num(TYPES.length), false, false, false));
        types.preventExtensions();
        ctor.defineData("supportedEntryTypes", types, false, true, true);
        prototype.defineBuiltin("constructor", ctor);
        prototype.defineOwnProperty(WellKnownSymbols.TO_STRING_TAG, PropertyDescriptor.data(Js.str("PerformanceObserver"), false, false, true));
        global.defineBuiltin("PerformanceObserver", ctor);
        prototype.defineBuiltin("observe", realm.newFunction("observe", 0, new NativeFunction.Call() {
            /** Configures buffered or live observation. / 버퍼 또는 실시간 관찰을 설정한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                observe(requireObserver(self), Js.arg(args, 0));
                return Js.UNDEFINED;
            }
        }));
        prototype.defineBuiltin("disconnect", realm.newFunction("disconnect", 0, new NativeFunction.Call() {
            /** Clears subscriptions and pending records. / 구독과 대기 기록을 비운다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Observer observer = requireObserver(self);
                observers.remove(observer);
                observer.types.clear();
                observer.records.clear();
                return Js.UNDEFINED;
            }
        }));
        prototype.defineBuiltin("takeRecords", realm.newFunction("takeRecords", 0, new NativeFunction.Call() {
            /** Takes records without calling the callback. / 콜백 호출 없이 기록을 꺼낸다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return r.newArray(take(requireObserver(self)));
            }
        }));
        listPrototype = timeline.interfaceObject(global, "PerformanceObserverEntryList", null, false);
        listPrototype.defineBuiltin("getEntries", realm.newFunction("getEntries", 0, entriesMethod(false, false)));
        listPrototype.defineBuiltin("getEntriesByType", realm.newFunction("getEntriesByType", 1, entriesMethod(false, true)));
        listPrototype.defineBuiltin("getEntriesByName", realm.newFunction("getEntriesByName", 1, entriesMethod(true, false)));
    }

    /** Returns a method that filters a callback's snapshot with the same rules as performance. / performance와 같은 규칙으로 콜백 스냅샷을 거르는 메서드를 만든다. */
    private NativeFunction.Call entriesMethod(final boolean nameFilter, final boolean typeFilter) {
        return new NativeFunction.Call() {
            /** Returns a sorted snapshot of matching entries. / 일치 항목을 정렬한 스냅샷을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                if (!(self instanceof EntryList) || (nameFilter || typeFilter) && args.length == 0) {
                    throw JsException.typeError("Invalid PerformanceObserverEntryList invocation");
                }
                String name = nameFilter ? Ops.toString(args[0]) : null;
                JsValue optionalType = nameFilter ? Js.arg(args, 1) : Js.UNDEFINED;
                String type = typeFilter ? Ops.toString(args[0]) : optionalType.isUndefined() ? null : Ops.toString(optionalType);
                return timeline.selectEntries(((EntryList) self).entries, name, type);
            }
        };
    }

    /** Converts a dictionary and registers one or more entry types. / 사전을 변환해 하나 이상의 항목 종류를 등록한다. */
    private void observe(Observer observer, JsValue input) {
        if (!(input instanceof JsObject)) {
            throw JsException.typeError("PerformanceObserver options require type or entryTypes");
        }
        JsObject options = (JsObject) input;
        JsValue buffered = options.get("buffered");
        JsValue types = options.get("entryTypes");
        Set<String> list = new LinkedHashSet<String>();
        if (!types.isUndefined()) {
            JsObject iterator = IteratorHelper.getIterator(page.getRealm(), types);
            // 목록의 각 항목을 문자열로 변환한 뒤 지원하는 종류만 보관한다.
            for (JsObject step = IteratorHelper.step(iterator); step != null; step = IteratorHelper.step(iterator)) {
                String name = Ops.toString(IteratorHelper.value(step));
                if (supported(name)) {
                    list.add(name);
                }
            }
        }
        JsValue single = options.get("type");
        String type = single.isUndefined() ? null : Ops.toString(single);
        boolean multiple = !types.isUndefined();
        if (multiple ? type != null || !buffered.isUndefined() : type == null) {
            throw JsException.typeError("Use either entryTypes alone or type with optional buffered");
        }
        if (observer.multiple != null && observer.multiple.booleanValue() != multiple) {
            throw page.getBridge().domError(new DomException("InvalidModificationError", DomException.INVALID_MODIFICATION_ERR,
                    "An observer cannot switch between type and entryTypes"));
        }
        observer.multiple = Boolean.valueOf(multiple);
        observer.reportDrops = true;
        if (multiple) {
            if (!list.isEmpty()) {
                observer.types.clear();
                observer.types.addAll(list);
                observers.add(observer);
            }
        } else if (supported(type)) {
            observer.types.add(type);
            observers.add(observer);
            if (Ops.toBoolean(buffered)) {
                observer.records.addAll(timeline.bufferedEntries(type));
                if (!observer.records.isEmpty()) {
                    schedule();
                }
            }
        }
    }

    /** Checks a normalized entry type against the advertised list. / 정규화한 항목 종류가 지원 목록에 있는지 확인한다. */
    private static boolean supported(String type) {
        // 대소문자를 구분하여 표준 항목 이름을 검사한다.
        for (String candidate : TYPES) {
            if (candidate.equals(type)) {
                return true;
            }
        }
        return false;
    }

    /** Queues an entry for the observers watching its type. / 항목 종류를 관찰하는 관찰자에게 항목을 예약한다. */
    void record(String type, JsObject entry) {
        boolean observed = false;
        // 각 관찰자의 버퍼에 일치 항목을 추가하고 알림 작업 하나를 예약한다.
        for (Observer observer : observers) {
            if (observer.types.contains(type)) {
                observer.records.add(entry);
                observed = true;
            }
        }
        if (observed) {
            schedule();
        }
    }

    /** Schedules a task rather than delivering inside the current script or microtask. / 현재 스크립트나 마이크로태스크 이후에 실행할 작업을 예약한다. */
    private void schedule() {
        if (queued || page.isDisposed()) {
            return;
        }
        queued = true;
        Runnable delivery = new Runnable() {
            /** Runs the notification under the page's error and execution policy. / 페이지의 오류 및 실행 정책으로 통지를 실행한다. */
            public void run() {
                page.runTask(new Runnable() {
                    /** Publishes the pending observer records. / 대기한 관찰자 기록을 전달한다. */
                    public void run() { deliver(); }
                });
            }
        };
        Scheduler scheduler = page.getEnvironment().getScheduler();
        if (scheduler == null) {
            page.getRealm().enqueueJob(delivery);
        } else {
            pending = scheduler.post(delivery, 0);
        }
    }

    /** Delivers the buffered records of observers with nonempty buffers. / 비어 있지 않은 관찰자 버퍼의 기록을 전달한다. */
    private void deliver() {
        pending = null;
        queued = false;
        // 콜백이 등록 목록을 바꿀 수 있으므로 각 대상의 스냅샷을 순회한다.
        for (Observer observer : new ArrayList<Observer>(observers)) {
            if (observer.records.isEmpty()) {
                continue;
            }
            EntryList entries = new EntryList(listPrototype, take(observer));
            JsObject options = page.getRealm().newObject();
            if (observer.reportDrops) {
                options.createDataProperty("droppedEntriesCount", Js.num(timeline.droppedEntries(observer.types)));
                observer.reportDrops = false;
            }
            try {
                Ops.call(observer.callback, observer, new JsValue[] { entries, observer, options });
            } catch (JsException e) {
                page.reportError(e);
            }
        }
    }

    /** Cancels pending deliveries when the page is disposed. / 페이지 폐기 시 대기한 전달을 취소한다. */
    void dispose() {
        if (pending != null) {
            pending.cancel();
            pending = null;
        }
        // 페이지 내부에 남은 버퍼 참조를 해제한다.
        for (Observer observer : observers) {
            observer.records.clear();
        }
        observers.clear();
        queued = false;
    }

    /** Checks the receiver before touching observer state. / 관찰 상태에 접근하기 전에 수신 객체를 검사한다. */
    private static Observer requireObserver(JsValue value) {
        if (!(value instanceof Observer)) {
            throw JsException.typeError("Illegal PerformanceObserver invocation");
        }
        return (Observer) value;
    }

    /** Takes a copy of the observer buffer and clears it. / 관찰 버퍼를 복사한 뒤 비운다. */
    private static List<JsObject> take(Observer observer) {
        List<JsObject> entries = new ArrayList<JsObject>(observer.records);
        observer.records.clear();
        return entries;
    }

    /** Script observer state and pending entries. / 스크립트 관찰자 상태와 대기 항목. */
    private static final class Observer extends JsObject {
        /** Callback supplied by the page. / 페이지가 제공한 콜백. */
        final JsValue callback;
        /** Entry types observed by this instance. / 이 객체가 관찰하는 항목 종류. */
        final Set<String> types = new LinkedHashSet<String>();
        /** Records accumulated since the last delivery. / 직전 전달 이후 누적한 기록. */
        final List<JsObject> records = new ArrayList<JsObject>();
        /** Null before the first observe call, true for entryTypes, false for type. / 첫 observe 전에는 null, entryTypes면 true, type이면 false. */
        Boolean multiple;
        /** Whether callback options should include a dropped count. / 콜백 옵션이 누락된 수를 포함할지 여부. */
        boolean reportDrops;

        /** Creates an unregistered observer. / 아직 등록되지 않은 관찰자를 만든다. */
        Observer(JsObject prototype, JsValue callback) {
            super(prototype);
            this.callback = callback;
        }
    }

    /** Read-only snapshot delivered to the callback. / 콜백으로 전달하는 읽기 전용 스냅샷. */
    private static final class EntryList extends JsObject {
        /** Records in the original observation order. / 원래 관찰 순서의 기록. */
        final List<JsObject> entries;

        /** Captures one delivered buffer. / 전달한 버퍼 하나를 보관한다. */
        EntryList(JsObject prototype, List<JsObject> entries) {
            super(prototype);
            this.entries = entries;
        }
    }
}
