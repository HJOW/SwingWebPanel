package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsArray;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.host.BrowsingContext;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Catalog;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Device;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Discovers devices off the page thread and publishes only the information a document may see. /
 * 문서 스레드 밖에서 장치를 탐색하고 문서에 공개할 수 있는 정보만 전달한다. */
final class MediaDeviceEnumeration {
    /** Delay between queries for a visible document that watches devices. / 보이는 문서가 장치 변경을 보는 동안의 조회 간격. */
    private static final int POLL_MILLIS = 750;
    /** Document that owns discovery. / 탐색을 소유하는 문서. */
    private final PageScripts page;
    /** Browser services for the owning document. / 소유 문서의 브라우저 서비스. */
    private final WebApis api;
    /** navigator.mediaDevices event target. / navigator.mediaDevices 이벤트 대상. */
    private final MediaDevicesApi.Devices target;
    /** Private document salt for physical grouping. / 물리 장치 묶음에 쓰는 문서 비공개 salt. */
    private final String groupSalt = UUID.randomUUID().toString();
    /** Prefix for stable same-origin device IDs. / 오리진에 고정된 장치 ID 접두사. */
    private final String deviceSalt;
    /** Pending promise calls, accessed on the document thread. / 문서 스레드에서 다루는 대기 중 프라미스 호출. */
    private final List<Request> requests = new ArrayList<Request>();
    /** Scheduled scan or visibility recheck. / 예약한 탐색 또는 가시성 재확인. */
    private Scheduler.Handle scheduled;
    /** Only one provider query may run per document at a time. / 한 문서에서 동시에 하나의 공급자 쿼리만 실행한다. */
    private Scan scan;
    /** Last public snapshot used to compare changes. / 장치 변경 비교에 쓰는 직전 공개 스냅샷. */
    private List<Info> previous;
    /** Whether camera labels have been unlocked by capture in this document. / 이 문서의 카메라 캡처로 레이블 공개가 해제됐는지 여부. */
    private boolean cameraExposed;
    /** Whether microphone labels have been unlocked by capture in this document. / 이 문서의 마이크 캡처로 레이블 공개가 해제됐는지 여부. */
    private boolean microphoneExposed;

    /** Stores document identity and installs the device record interfaces. / 문서 ID를 보관하고 장치 정보 인터페이스를 설치한다. */
    MediaDeviceEnumeration(PageScripts page, WebApis api, MediaDevicesApi.Devices target) {
        this.page = page;
        this.api = api;
        this.target = target;
        String prefix = page.getEnvironment().getMediaDeviceIdSalt();
        Origin origin = Origin.of(page.getDocument().getOriginUrl());
        deviceSalt = (prefix == null || origin.isOpaque() ? groupSalt : prefix) + '\n' + origin.serialize();
        DomBridge bridge = api.bridge();
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Finds the DOM brand of device information. / 장치 정보의 DOM 브랜드를 찾는다. */
            public String classify(Object value) {
                return value instanceof InputInfo ? "InputDeviceInfo" : null;
            }
        });
        JsObject prototype = bridge.defineInterface("MediaDeviceInfo", null, Info.class,
                new String[] { "a:deviceId", "a:kind", "a:label", "a:groupId" }).getPrototype();
        Natives.method(api.realm(), prototype, "toJSON", 0, this, "deviceJson");
        bridge.defineInterface("InputDeviceInfo", "MediaDeviceInfo", InputInfo.class,
                new String[] { "m:getCapabilities()" });
        installChangeEvent(bridge);
    }

    /** Installs the event containing a frozen list of devices. / 변경된 장치의 불변 배열을 가진 이벤트를 설치한다. */
    private void installChangeEvent(final DomBridge bridge) {
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Preserves the event subclass in script. / 스크립트에서 이벤트 하위 타입을 유지한다. */
            public String classify(Object target) {
                return target instanceof Change ? "DeviceChangeEvent" : null;
            }
        });
        final JsObject prototype = bridge.defineInterface("DeviceChangeEvent", "Event", Change.class,
                new String[] { "a:devices", "a:userInsertedDevices" }).getPrototype();
        JsRealm realm = api.realm();
        NativeFunction constructor = new NativeFunction(realm, realm.getFunctionPrototype(), "DeviceChangeEvent", 1,
                new NativeFunction.Call() {
                    /** Requires construction. / 생성자 호출을 요구한다. */
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        throw JsException.typeError("DeviceChangeEvent must be constructed with new");
                    }
                }, new NativeFunction.Construct() {
                    /** Copies and freezes device lists from the initialization dictionary. / 초기화 사전의 장치 목록을 복사해 불변 배열로 만든다. */
                    public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                        Natives.requireArgs(args, 1, "constructor", "DeviceChangeEvent");
                        String type = Ops.toString(args[0]);
                        JsValue value = Js.arg(args, 1);
                        if (!(value instanceof JsObject) && value != Js.NULL && value != Js.UNDEFINED) {
                            throw JsException.typeError("DeviceChangeEventInit must be a dictionary");
                        }
                        JsObject init = value instanceof JsObject ? (JsObject) value : r.newObject();
                        Change event = new Change(type, eventList(r, init.get("devices")), eventList(r, Js.UNDEFINED),
                                Ops.toBoolean(init.get("bubbles")), Ops.toBoolean(init.get("cancelable")));
                        event.setComposed(Ops.toBoolean(init.get("composed")));
                        JsObject wrapper = bridge.wrap(event);
                        wrapper.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, prototype));
                        return wrapper;
                    }
                });
        bridge.setConstructor("DeviceChangeEvent", constructor);
    }

    /** Copies a DeviceChangeEventInit device sequence and validates its element types. / DeviceChangeEventInit 장치 열을 복사하며 요소 타입을 확인한다. */
    private static JsArray eventList(JsRealm realm, JsValue input) {
        List<JsValue> values = new ArrayList<JsValue>();
        if (input != Js.UNDEFINED) {
            IteratorRecord iterator = IteratorRecord.from(realm, input);
            try {
                JsValue entry;
                while ((entry = iterator.stepValue()) != null) { // 장치 정보 인터페이스를 구현한 값만 복사한다.
                    if (DomBridge.targetOf(entry, Info.class) == null) {
                        throw JsException.typeError("DeviceChangeEvent entries must be MediaDeviceInfo");
                    }
                    values.add(entry);
                }
            } catch (JsException invalid) {
                iterator.closeOnError();
                throw invalid;
            }
        }
        return freeze(realm.newArray(values));
    }

    /** Serializes a device record using the method's receiver. / 메서드의 수신 객체를 기준으로 장치 레코드를 직렬화한다. */
    JsValue deviceJson(JsValue self, JsValue[] args) {
        InputInfo info = (InputInfo) DomBridge.targetOf(self, InputInfo.class);
        if (info == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return info.toJSON();
    }

    /** Queues an asynchronous snapshot for the caller. / 호출자에게 비동기 스냅샷을 예약한다.
     * @param caller services for the result realm / 결과 렐름의 서비스
     * @return pending snapshot promise / 결과 스냅샷의 대기 프라미스 */
    JsValue enumerate(WebApis caller) {
        if (!active()) {
            return Promises.rejected(caller.realm(), caller.domError("InvalidStateError", "The document is not fully active")
                    .getValue(caller.realm()));
        }
        Request request = new Request(caller);
        requests.add(request);
        schedule(0);
        return request.promise.promise;
    }

    /** Records that getUserMedia produced input tracks. / getUserMedia가 입력 트랙을 만들었음을 기록한다. */
    void captured(boolean camera, boolean microphone) {
        HostEnvironment environment = page.getEnvironment();
        cameraExposed |= camera || environment.allowsMediaCapture(true, false);
        microphoneExposed |= microphone || environment.allowsMediaCapture(false, true);
    }

    /** Starts polling when a listener is added. / 리스너를 추가하면 조회를 시작한다. */
    void watch() {
        schedule(0);
    }

    /** Checks that the document is still attached to its browsing context. / 문서가 브라우징 문맥에 연결되어 있는지 확인한다. */
    private boolean active() {
        BrowsingContext context = page.getEnvironment().getBrowsingContext();
        return api.active() && (context == null || context.getMessageScripts() == page);
    }

    /** Checks the document and the user's device-information exposure. / 문서와 사용자의 장치 정보 공개 상태를 확인한다. */
    private boolean canQuery() {
        HostEnvironment host = page.getEnvironment();
        return host.isDocumentVisible() || (cameraExposed && host.allowsMediaCapture(true, false))
                || (microphoneExposed && host.allowsMediaCapture(false, true));
    }

    /** Schedules at most one discovery tick. / 탐색 요청 하나만 예약한다. */
    private void schedule(long delay) {
        if (scheduled != null || scan != null || !active()) {
            return;
        }
        scheduled = api.postLater(new Runnable() {
            /** Checks page state and starts discovery. / 문서 상태를 확인하고 탐색을 시작한다. */
            public void run() {
                scheduled = null;
                start();
            }
        }, delay);
    }

    /** Dispatches one provider query if a request or listener requires it. / 요청이나 리스너가 있을 때 공급자 조회 하나를 보낸다. */
    private void start() {
        if (requests.isEmpty() && !target.hasEventListeners("devicechange")) {
            previous = null;
            return;
        }
        if (!canQuery()) { // 숨은 미승인 문서에서는 화면에 나타나기 전까지 장치를 조회하지 않는다.
            schedule(POLL_MILLIS);
            return;
        }
        scan = new Scan(page.getEnvironment().getMediaCaptureProvider());
        api.track(scan);
        scan.worker.start();
    }

    /** Delivers a fresh snapshot and detects changes in the public view only. / 새 스냅샷을 전달하고 공개 목록에서만 변경을 찾는다. */
    private void complete(Scan done, List<Device> devices) {
        scan = null;
        api.untrack(done);
        if (!active()) {
            return;
        }
        if (done.provider != page.getEnvironment().getMediaCaptureProvider() || !canQuery()) {
            schedule(POLL_MILLIS);
            return;
        }
        if (devices == null) {
            for (Request request : takeRequests()) { // 공급자 오류를 대기 중인 호출에 전달한다.
                request.deliver(null);
            }
        } else {
            List<Info> snapshot = exposed(devices);
            for (Request request : takeRequests()) { // 각 호출은 자기 렐름의 새 배열을 받는다.
                request.deliver(snapshot);
            }
            boolean changed = previous != null && !previous.equals(snapshot);
            previous = snapshot;
            if (changed && target.hasEventListeners("devicechange")) {
                target.dispatchTrustedEvent(new Change("devicechange", freeze(array(api, snapshot)),
                        freeze(api.realm().newArray(Collections.<JsValue>emptyList())), false, false));
            }
        }
        if (target.hasEventListeners("devicechange") || !requests.isEmpty()) {
            schedule(POLL_MILLIS);
        }
    }

    /** Removes all pending requests from the document queue. / 문서 큐에서 대기 중 요청을 모두 꺼낸다. */
    private List<Request> takeRequests() {
        List<Request> result = new ArrayList<Request>(requests);
        requests.clear();
        return result;
    }

    /** Builds a permission-filtered list in microphone, then camera order. / 마이크와 카메라 순으로 권한을 적용한 목록을 만든다. */
    private List<Info> exposed(List<Device> devices) {
        HostEnvironment host = page.getEnvironment();
        List<Info> result = new ArrayList<Info>();
        if (host.allowsMediaDeviceEnumeration(false)) {
            append(result, devices, false, microphoneExposed && host.allowsMediaCapture(false, true));
        }
        if (host.allowsMediaDeviceEnumeration(true)) {
            append(result, devices, true, cameraExposed && host.allowsMediaCapture(true, false));
        }
        return result;
    }

    /** Appends one anonymous entry or the authorized details for a media kind. / 종류별로 익명 항목 하나 또는 승인한 장치 정보를 붙인다. */
    private void append(List<Info> result, List<Device> devices, boolean camera, boolean revealed) {
        String kind = camera ? "videoinput" : "audioinput";
        Set<String> seen = new HashSet<String>();
        for (Device device : devices) { // 비승인 문서는 해당 종류의 존재 여부만 알게 한다.
            if (device == null || device.isCamera() != camera || !seen.add(device.getKey())) {
                continue;
            }
            if (!revealed) {
                result.add(new Info(kind, "", "", ""));
                return;
            }
            String key = kind + '\n' + device.getKey();
            String group = device.getGroup();
            result.add(new Info(kind, id(deviceSalt, key), id(groupSalt, group.length() == 0 ? "device\n" + key : "group\n" + group),
                    device.getLabel()));
        }
    }

    /** Derives an opaque ID without exposing provider keys or linking origins. / 공급자 키나 오리진 간 연계를 노출하지 않는 식별자를 만든다. */
    private static String id(String salt, String key) {
        try {
            return UUID.nameUUIDFromBytes((salt + '\n' + key).getBytes("UTF-8")).toString();
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** Captures the result realm of a request. / 요청의 결과 렐름을 보관한다. */
    private static final class Request {
        /** Result realm and scheduler. / 결과 렐름과 스케줄러. */
        final WebApis caller;
        /** Promise returned before device discovery. / 장치를 탐색하기 전에 반환한 프라미스. */
        final Promises.Deferred promise;

        /** Creates the caller's deferred result. / 호출자의 대기 중 결과를 만든다. */
        Request(WebApis caller) {
            this.caller = caller;
            promise = Promises.create(caller.realm());
        }

        /** Fulfills with fresh wrappers in the caller's realm or reports device discovery failure. /
         * 호출자의 렐름 안에서 새 래퍼를 반환하거나 장치 탐색 실패를 알린다. */
        void deliver(final List<Info> snapshot) {
            caller.post(new Runnable() {
                /** Settles the pending call. / 대기 중인 호출을 확정한다. */
                public void run() {
                    if (snapshot == null) {
                        promise.reject(caller.domError("NotReadableError", "Media devices could not be listed").getValue(caller.realm()));
                    } else {
                        promise.resolve(array(caller, snapshot));
                    }
                }
            });
        }
    }

    /** Converts a snapshot to independent records in a realm. / 스냅샷을 렐름 안의 별도 장치 정보 객체로 변환한다. */
    private static JsArray array(WebApis caller, List<Info> snapshot) {
        List<JsValue> entries = new ArrayList<JsValue>(snapshot.size());
        for (Info entry : snapshot) { // 장치 레코드와 배열은 호출마다 새로 만든다.
            entries.add(caller.bridge().wrap(new InputInfo(caller.realm(), entry)));
        }
        return caller.realm().newArray(entries);
    }

    /** Freezes the dense device sequence used in an event. / 이벤트에서 사용하는 조밀한 장치 배열을 불변으로 만든다. */
    private static JsArray freeze(JsArray array) {
        long length = array.getLength();
        for (long i = 0; i < length; i++) { // 장치 항목을 열거할 수 있게 유지하며 교체와 삭제를 막는다.
            String index = Long.toString(i);
            array.defineOwnProperty(index, PropertyDescriptor.data(array.get(index), false, true, false));
        }
        array.defineOwnProperty("length", PropertyDescriptor.data(Js.num(length), false, false, false));
        array.preventExtensions();
        return array;
    }

    /** A device change event carrying the public snapshot. / 공개 스냅샷을 담는 장치 변경 이벤트. */
    public static final class Change extends Event {
        /** Current frozen public device list. / 현재 공개 장치의 불변 목록. */
        private final JsArray devices;
        /** Explicitly inserted devices when the host can identify them. / 호스트가 식별할 수 있는 경우 명시적으로 삽입한 장치 목록. */
        private final JsArray userInsertedDevices;

        /** Stores the event flags and its immutable lists. / 이벤트 플래그와 불변 목록을 보관한다. */
        Change(String type, JsArray devices, JsArray userInsertedDevices, boolean bubbles, boolean cancelable) {
            super(type, bubbles, cancelable);
            this.devices = devices;
            this.userInsertedDevices = userInsertedDevices;
        }

        /** Returns the public snapshot at the time of dispatch. / 전달 시점의 공개 스냅샷을 반환한다. */
        public JsArray getDevices() {
            return devices;
        }

        /** Returns the subset known to have been inserted. / 삽입 사실을 확인한 장치 목록을 반환한다. */
        public JsArray getUserInsertedDevices() {
            return userInsertedDevices;
        }
    }

    /** A cancelable query that never opens an input. / 입력 장치를 열지 않는 취소 가능한 조회. */
    private final class Scan implements Runnable, WebRequestSource.Call {
        /** Provider selected when the query started. / 조회를 시작할 때 선택한 공급자. */
        final MediaCaptureProvider provider;
        /** Worker interruptible on disposal. / 폐기 때 중단할 수 있는 작업자. */
        final Thread worker;
        /** Whether the document no longer wants the result. / 문서가 더 이상 결과를 원하지 않는지 여부. */
        private volatile boolean cancelled;

        /** Stores the provider for a single query. / 한 조회에 사용할 공급자를 보관한다. */
        Scan(MediaCaptureProvider provider) {
            this.provider = provider;
            worker = new Thread(this, "swingwebpanel-device-list");
            worker.setDaemon(true);
        }

        /** Pulls a provider snapshot and posts it to the page thread. / 공급자 스냅샷을 가져와 문서 스레드에 보낸다. */
        public void run() {
            if (cancelled) {
                return;
            }
            List<Device> result = null;
            try {
                List<Device> found = provider instanceof Catalog ? ((Catalog) provider).listDevices() : null;
                result = found == null ? Collections.<Device>emptyList() : new ArrayList<Device>(found);
            } catch (IOException unavailable) {
                // 장치 조회 실패는 대기 중인 프라미스에 전달한다.
            } catch (RuntimeException unavailable) {
                // 공급자 오류도 스크립트의 장치 조회 실패로 처리한다.
            }
            final List<Device> snapshot = result;
            if (!cancelled) {
                api.post(new Runnable() {
                    /** Commits the query if the document is live. / 문서가 활성 상태이면 조회 결과를 적용한다. */
                    public void run() {
                        complete(Scan.this, snapshot);
                    }
                });
            }
        }

        /** Interrupts provider discovery once the page is discarded. / 문서를 버릴 때 공급자 탐색을 중단한다. */
        public void cancel() {
            cancelled = true;
            worker.interrupt();
        }
    }

    /** Public metadata shared by the input device interface. / 입력 장치 인터페이스가 공유하는 공개 메타데이터. */
    public static class Info {
        /** MediaDeviceKind value. / 미디어 장치 종류 값. */
        private final String kind;
        /** Origin-scoped device ID or empty string. / 오리진별 장치 ID 또는 빈 문자열. */
        private final String deviceId;
        /** Document-scoped physical group ID or empty string. / 문서별 물리 장치 그룹 ID 또는 빈 문자열. */
        private final String groupId;
        /** Label or an empty string before exposure. / 레이블 또는 정보 공개 전의 빈 문자열. */
        private final String label;

        /** Stores a public device record. / 공개 장치 정보를 보관한다. */
        Info(String kind, String deviceId, String groupId, String label) {
            this.kind = kind;
            this.deviceId = deviceId;
            this.groupId = groupId;
            this.label = label;
        }

        /** Gets the DOM kind. / DOM 장치 종류를 반환한다. */
        public String getKind() { return kind; }

        /** Gets the public ID. / 공개 ID를 반환한다. */
        public String getDeviceId() { return deviceId; }

        /** Gets the physical group ID. / 물리 장치 그룹 ID를 반환한다. */
        public String getGroupId() { return groupId; }

        /** Gets the exposed label. / 공개한 레이블을 반환한다. */
        public String getLabel() { return label; }

        /** Compares what the document can see about the devices. / 문서가 볼 수 있는 장치 정보가 같은지 확인한다. */
        @Override
        public boolean equals(Object value) {
            if (!(value instanceof Info)) {
                return false;
            }
            Info other = (Info) value;
            return kind.equals(other.kind) && deviceId.equals(other.deviceId) && groupId.equals(other.groupId) && label.equals(other.label);
        }

        /** Hashes the publicly visible fields. / 공개 정보의 해시를 반환한다. */
        @Override
        public int hashCode() {
            return ((kind.hashCode() * 31 + deviceId.hashCode()) * 31 + groupId.hashCode()) * 31 + label.hashCode();
        }
    }

    /** A script-facing input record with a JSON serializer and input capabilities. / JSON 직렬화와 입력 기능 조회를 지원하는 스크립트 입력 정보. */
    public static final class InputInfo extends Info {
        /** Realm for returned JSON and capability dictionaries. / JSON과 기능 사전을 반환할 렐름. */
        private final JsRealm realm;

        /** Copies the discovery record into a JavaScript realm. / 탐색 기록을 자바스크립트 렐름에 복사한다. */
        InputInfo(JsRealm realm, Info record) {
            super(record.getKind(), record.getDeviceId(), record.getGroupId(), record.getLabel());
            this.realm = realm;
        }

        /** Returns the dictionary used by JSON serialization. / JSON 직렬화에 쓰는 사전을 반환한다. */
        public JsObject toJSON() {
            JsObject json = realm.newObject();
            json.createDataProperty("kind", Js.str(getKind()));
            json.createDataProperty("deviceId", Js.str(getDeviceId()));
            json.createDataProperty("groupId", Js.str(getGroupId()));
            json.createDataProperty("label", Js.str(getLabel()));
            return json;
        }

        /** Returns the authorized input identifiers, if known. / 허용된 입력 식별자를 알 수 있으면 반환한다. */
        public JsObject getCapabilities() {
            JsObject result = realm.newObject();
            if (getDeviceId().length() != 0) {
                result.createDataProperty("deviceId", Js.str(getDeviceId()));
                result.createDataProperty("groupId", Js.str(getGroupId()));
            }
            return result;
        }
    }
}
