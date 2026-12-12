package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JavaScript stream membership and independently stoppable track views. / JavaScript 스트림 구성원과 독립적으로 정지할 수 있는 트랙 뷰를 확인한다. */
public final class MediaStreamApiTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public MediaStreamApiTest() {
    }

    /** Checks the constructor, copy operations, receiver checks and iterator cleanup. / 생성자, 복제, 수신 객체 검사 및 반복자 정리를 확인한다. */
    public void testConstructsEmptyStreamsAndClosesBadIterators() {
        WebFixture fixture = new WebFixture();
        Check.equal("true,true,false,0,0,0,true", fixture.js("let s = new MediaStream(), t = new MediaStream(s);"
                + "[s instanceof EventTarget,t.id!==s.id,s.active,s.getTracks().length,s.getAudioTracks().length,"
                + "s.getVideoTracks().length,s.getTrackById('none')===null].join(',')"), "empty stream and independent identity");
        Check.equal("true,true,true", fixture.js("let closed=false, invalid=false, receiver=false;"
                + "let bad = {[Symbol.iterator]() {return {next(){return {value:{},done:false}},return(){closed=true;return {}}}}};"
                + "try { new MediaStream(bad) } catch(e) { invalid=e instanceof TypeError }"
                + "try { MediaStream.prototype.removeTrack.call({}) } catch(e) { receiver=e instanceof TypeError }"
                + "[closed,invalid,receiver].join(',')"), "iterator and Web IDL errors");
        Check.equal("true", fixture.js("try { new MediaStreamTrack(); false } catch (e) { e instanceof TypeError }"),
                "track cannot be directly constructed");
    }

    /** Checks that copies and explicit stops affect only the corresponding tracks. / 복제 및 명시 정지가 해당 트랙에만 영향을 주는지 확인한다. */
    public void testTrackSetAndStop() {
        WebFixture fixture = new WebFixture();
        MediaStreamApi.Track muted = new MediaStreamApi.Track(new MediaStreamApi.Source(null));
        fixture.scripts.getRealm().getGlobalObject().createDataProperty("received", fixture.scripts.getBridge().wrap(muted));
        Check.equal("true,true,video,true,true,1,true", fixture.js("let s=new MediaStream([received,received]);"
                + "let q=new MediaStream(s), count=0; s.onaddtrack=()=>count++; s.addTrack(received);"
                + "let list=s.getTracks(); list.length=0;"
                + "[received instanceof MediaStreamTrack,q.getTracks()[0]===received,received.kind,received.muted,"
                + "s.active,s.getVideoTracks().length,s.getTrackById(received.id)===received].join(',')"), "track object identity");
        Check.equal("true,true,true,false,live,ended,0", fixture.js("let c=s.clone(), fresh=c.getTracks()[0];"
                + "let events=0; received.onended=()=>events++; received.enabled=false; received.stop(); s.removeTrack(received);"
                + "[fresh.id!==received.id,c.active,fresh.enabled,q.active,fresh.readyState,received.readyState,events+count].join(',')"),
                "clone creates independent track, explicit stop does not fire ended");
        Check.equal("true", fixture.js("try { s.addTrack(null); false } catch(e) { e instanceof TypeError }"), "track type check");
    }
}
