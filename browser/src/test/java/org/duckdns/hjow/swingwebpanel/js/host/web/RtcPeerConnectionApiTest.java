package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the public peer interface and disabled video behavior. / 공개 피어 인터페이스와 비디오 비활성 동작을 확인한다. */
public final class RtcPeerConnectionApiTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcPeerConnectionApiTest() {
    }

    /** Checks branded access, missing optional modules and Promise-based signaling. / 브랜드 검사, 선택 모듈 누락 및 프라미스 기반 시그널링을 검사한다. */
    public void testOptionalVideoAndPeerLifecycle() {
        WebFixture fixture = new WebFixture();
        try {
            Check.equal("function,true", fixture.js("[typeof RTCPeerConnection,typeof RTCTrackEvent==='function'].join(',')"),
                    "Window's RTC interfaces are present");
            Check.equal("true", fixture.js("try{RTCPeerConnection.prototype.createOffer.call({}); false}catch(e){e instanceof TypeError}"),
                    "public method detects a non-peer receiver");
            if (!RtcHostTransport.isDtlsAvailable()) {
                Check.equal("NotSupportedError", fixture.js("try {new RTCPeerConnection();'created'}catch(e){e.name}"),
                        "peer does not open without the TLS module");
                return;
            }
            Check.equal("true,new,stable,0", fixture.js("var p=new RTCPeerConnection(),value='';"
                    + "[p instanceof EventTarget,p.connectionState,p.signalingState,p.getReceivers().length].join(',')"),
                    "new peer starts without a remote track");
            fixture.js("p.createOffer({offerToReceiveVideo:true}).catch(e=>value=e.name)");
            fixture.run();
            Check.equal("NotSupportedError", fixture.js("value"), "video cannot be negotiated with its module disabled");
            fixture.js("p.createOffer().then(o=>p.setLocalDescription(o))");
            fixture.run();
            Check.equal("have-local-offer,true,true,new", fixture.js("[p.signalingState,p.localDescription instanceof RTCSessionDescription,"
                    + "p.pendingLocalDescription.sdp.indexOf('webrtc-datachannel')>=0,p.connectionState].join(',')"),
                    "data-only description and pending preview");
            Check.equal("closed,closed,closed", fixture.js("p.close();[p.signalingState,p.connectionState,p.iceConnectionState].join(',')"),
                    "close releases the candidate and stops tasks");
        } finally {
            fixture.scripts.dispose();
        }
    }
}
