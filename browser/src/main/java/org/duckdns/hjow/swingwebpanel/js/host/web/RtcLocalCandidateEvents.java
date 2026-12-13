package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.js.host.web.RtcIceCandidateEventApi.CandidateEvent;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceCandidate;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Description;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.SdpDescription;
import org.duckdns.hjow.swingwebpanel.net.rtc.SdpDescription.Media;

/** Queues ICE candidate notifications for applied local descriptions. / 적용한 로컬 설명의 ICE 후보 통지를 예약한다. */
final class RtcLocalCandidateEvents implements RtcSignalingTasks.LocalDescriptionReceiver {
    /** Document event and scheduling services. / 문서 이벤트와 예약 서비스. */
    private final WebApis api;
    /** The peer that receives trusted events. / 신뢰 이벤트를 받는 피어. */
    private final EventTarget peer;
    /** Signaling chain used to discard stale descriptions. / 오래된 설명을 걸러낼 시그널링 체인. */
    private final RtcSignalingTasks tasks;
    /** Delivered candidate and completion keys by surviving generation. / 살아 있는 세대별 전달 후보·완료 키. */
    private final Map<RtcHostTransport, Set<String>> delivered = new WeakHashMap<RtcHostTransport, Set<String>>();
    /** Scheduled event delivery, canceled when superseded or closed. / 교체 또는 닫힘 때 취소할 예약 전달. */
    private Scheduler.Handle pending;

    /** Connects a peer and its signaling chain to the document scheduler. / 피어와 시그널링 체인을 문서 스케줄러에 연결한다.
     * @param api owning Window API / 소유 Window API
     * @param peer target of ICE events / ICE 이벤트 대상
     * @param tasks peer signaling chain / 피어 시그널링 체인 */
    RtcLocalCandidateEvents(WebApis api, EventTarget peer, RtcSignalingTasks tasks) {
        this.api = api;
        this.peer = peer;
        this.tasks = tasks;
    }

    /** Posts candidates in SDP order when the matching description has been applied. / 대응 설명을 적용하면 SDP 순서로 후보를 예약한다.
     * @param description applied local description / 적용한 로컬 설명
     * @param generation the generation that owns the candidates / 후보를 소유한 세대 */
    public void applied(Description description, RtcHostTransport generation) {
        cancelPending();
        Set<String> keys = delivered.get(generation);
        if (keys == null) {
            keys = new HashSet<String>();
            delivered.put(generation, keys);
        }
        Delivery batch = new Delivery(description, eventsFor(description.getSdp(), generation), keys);
        batch.post();
    }

    /** Cancels unreported candidates and drops delivery history. / 미전달 후보를 취소하고 전달 기록을 비운다. */
    void close() {
        cancelPending();
        delivered.clear();
    }

    /** Cancels the scheduled task if one is pending. / 예약 작업이 대기 중이면 취소한다. */
    private void cancelPending() {
        if (pending != null) {
            pending.cancel();
            pending = null;
        }
    }

    /** Copies negotiated media candidates and completion flags in transmission order. / 협상 미디어 후보와 완료 플래그를 전송 순서로 복사한다.
     * @param sdp applied local SDP / 적용한 로컬 SDP
     * @param generation local ICE generation / 로컬 ICE 세대
     * @return events indexed by deduplication keys / 중복 제거 키로 인덱싱한 이벤트 */
    private Map<String, CandidateEvent> eventsFor(SdpDescription sdp, RtcHostTransport generation) {
        Map<String, CandidateEvent> result = new LinkedHashMap<String, CandidateEvent>();
        String sharedFragment = first(sdp.getSession().getAttributes("ice-ufrag"), null);
        List<Media> media = sdp.getMedia();
        boolean hasTransport = false;
        boolean complete = true;
        for (int index = 0; index < media.size(); index++) { // 수락한 각 SDP 섹션을 선언 순서로 준비한다.
            Media section = media.get(index);
            String mid = first(section.getAttributes("mid"), null);
            String fragment = first(section.getAttributes("ice-ufrag"), sharedFragment);
            if (section.getPort() == 0 || mid == null || fragment == null) {
                continue;
            }
            hasTransport = true;
            for (String attribute : section.getAttributes("candidate")) { // 섹션 안에서 발견한 순서대로 전달한다.
                add(result, "candidate:" + attribute, mid, index, fragment, generation);
            }
            if (section.getAttributes("end-of-candidates").isEmpty()) {
                complete = false;
            } else {
                add(result, "", mid, index, fragment, generation);
            }
        }
        if (hasTransport && complete) {
            result.put("", new CandidateEvent("icecandidate", Js.NULL, null, false, false));
        }
        return result;
    }

    /** Prepares one candidate or media completion event. / 후보 또는 미디어 완료 이벤트 하나를 준비한다.
     * @param result ordered event map / 순서 있는 이벤트 맵
     * @param text candidate attribute or empty completion / 후보 속성 또는 빈 완료 표시
     * @param mid media identifier / 미디어 식별자
     * @param index media description index / 미디어 설명 색인
     * @param fragment ICE username fragment / ICE 사용자 이름 조각
     * @param generation local ICE generation / 로컬 ICE 세대 */
    private void add(Map<String, CandidateEvent> result, String text, String mid, int index,
            String fragment, RtcHostTransport generation) {
        IceCandidate local = text.length() == 0 ? null : generation.findLocalCandidate(text);
        JsValue value = api.rtcCandidates.wrapLocal(text, mid, index, fragment, local);
        String uri = local == null ? null : local.getDiscoveryUri();
        result.put(mid + '\n' + text, new CandidateEvent("icecandidate", value, uri, false, false));
    }

    /** Reads the first SDP attribute or its inherited value. / 첫 SDP 속성 또는 상속 값을 읽는다.
     * @param values matching attributes / 일치 속성
     * @param fallback inherited value / 상속 값
     * @return reported attribute value / 보고할 속성 값 */
    private static String first(List<String> values, String fallback) {
        return values.isEmpty() ? fallback : values.get(0);
    }

    /** Reports one still-current event per document task. / 아직 유효한 이벤트를 문서 작업마다 하나씩 보고한다. */
    private final class Delivery implements Runnable {
        /** Description identity used to detect rollback or replacement. / 롤백 또는 교체를 감지할 설명 식별자. */
        private final Description description;
        /** Remaining candidate and completion events. / 남은 후보 및 완료 이벤트. */
        private final Iterator<Map.Entry<String, CandidateEvent>> events;
        /** Delivery history shared by the generation's applied descriptions. / 세대의 적용 설명들이 공유하는 전달 기록. */
        private final Set<String> keys;

        /** Captures the pending events without touching the socket thread. / 소켓 스레드에 접근하지 않고 대기 이벤트를 확보한다.
         * @param description this batch's local description / 이 묶음의 로컬 설명
         * @param events event snapshots in delivery order / 전달 순서의 이벤트 스냅샷
         * @param keys generation's delivered keys / 세대의 전달 키 */
        Delivery(Description description, Map<String, CandidateEvent> events, Set<String> keys) {
            this.description = description;
            this.events = events.entrySet().iterator();
            this.keys = keys;
        }

        /** Posts the next delivery only while the description is still in effect. / 설명이 아직 적용 중일 때만 다음 전달을 예약한다. */
        void post() {
            if (events.hasNext() && tasks.getState() != State.CLOSED && tasks.description(false) == description) {
                pending = api.postLater(this, 0);
            }
        }

        /** Dispatches the next unreported event. / 다음 미보고 이벤트를 디스패치한다. */
        public void run() {
            pending = null;
            if (tasks.getState() == State.CLOSED || tasks.description(false) != description) {
                return;
            }
            while (events.hasNext()) { // 같은 ICE 세대에서 이미 보고한 이벤트를 건너뛴다.
                Map.Entry<String, CandidateEvent> next = events.next();
                if (keys.add(next.getKey())) {
                    peer.dispatchTrustedEvent(next.getValue());
                    post();
                    return;
                }
            }
        }
    }
}
