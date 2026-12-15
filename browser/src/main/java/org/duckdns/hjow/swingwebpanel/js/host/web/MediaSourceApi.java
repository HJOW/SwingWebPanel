package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.List;
import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.IndexedObject;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4File;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4Track;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments.Segment;

/** Installs window Media Source Extensions bindings. / 창에 Media Source Extensions 바인딩을 설치한다. */
final class MediaSourceApi {
    /** Owning document. / 소유 문서. */
    final PageScripts page;
    /** Task and realm facade for this document. / 문서의 작업·렐름 연결. */
    final WebApis web;

    /** Creates the Window installer. / 창 설치기를 만든다.
     * @param page owning document / 소유 문서
     * @param web document Web APIs / 문서 Web API */
    MediaSourceApi(PageScripts page, WebApis web) {
        this.page = page;
        this.web = web;
    }

    /** Defines MediaSource and its indexed SourceBuffer objects. / MediaSource와 인덱스 접근이 있는 SourceBuffer 객체를 정의한다. */
    void install() {
        final DomBridge bridge = web.bridge();
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Classifies the native MSE targets. / 네이티브 MSE 대상을 분류한다.
             * @param target Java target to classify / 분류할 Java 대상
             * @return interface name or null / 인터페이스 이름 또는 null */
            public String classify(Object target) {
                if (target instanceof MediaSourceObject) {
                    return "MediaSource";
                }
                if (target instanceof SourceBufferObject) {
                    return "SourceBuffer";
                }
                return target instanceof MediaSourceObject.SourceBufferList ? "SourceBufferList" : null;
            }
        });
        final DomBridge.InterfaceInfo source = bridge.defineInterface("MediaSource", "EventTarget", MediaSourceObject.class, new String[] {
            "a:sourceBuffers", "a:activeSourceBuffers", "a:readyState", "a:duration=", "m:addSourceBuffer(String)", "m:removeSourceBuffer(Object)",
            "m:endOfStream(String?*)", "m:setLiveSeekableRange(double,double)", "m:clearLiveSeekableRange()"
        });
        DomBridge.InterfaceInfo buffer = bridge.defineInterface("SourceBuffer", "EventTarget", SourceBufferObject.class, new String[] {
            "a:mode=", "a:updating", "a:buffered", "a:timestampOffset=", "a:appendWindowStart=", "a:appendWindowEnd=",
            "m:remove(double,double)", "m:abort()", "m:changeType(String)"
        });
        DomBridge.InterfaceInfo list = bridge.defineInterface("SourceBufferList", "EventTarget", MediaSourceObject.SourceBufferList.class,
                new String[] { "a:length" });
        bridge.getEventHandlers().define(source.getPrototype(), MediaSourceObject.class, new String[] { "sourceopen", "sourceended", "sourceclose" });
        bridge.getEventHandlers().define(buffer.getPrototype(), SourceBufferObject.class,
                new String[] { "updatestart", "update", "updateend", "error", "abort" });
        bridge.getEventHandlers().define(list.getPrototype(), MediaSourceObject.SourceBufferList.class,
                new String[] { "addsourcebuffer", "removesourcebuffer" });
        bridge.setIndexed("SourceBufferList", new IndexedObject.Source() {
            /** Reads the live list length. / 현재 목록 길이를 읽는다.
             * @param target source buffer list / 소스 버퍼 목록
             * @return length / 길이 */
            public int length(Object target) {
                return ((MediaSourceObject.SourceBufferList) target).getLength();
            }

            /** Reads a live list member. / 현재 목록 구성원을 읽는다.
             * @param target source buffer list / 소스 버퍼 목록
             * @param index requested index / 요청 인덱스
             * @return buffer or null / 버퍼 또는 null */
            public Object item(Object target, int index) {
                return ((MediaSourceObject.SourceBufferList) target).item(index);
            }

            /** Source buffer lists have no named properties. / 소스 버퍼 목록에는 이름 있는 속성이 없다.
             * @param target source buffer list / 소스 버퍼 목록
             * @param name requested key / 요청 키
             * @return null / null */
            public Object named(Object target, String name) {
                return null;
            }
        });
        NativeFunction constructor = new NativeFunction(web.realm(), bridge.getInterface("EventTarget").getConstructor(), "MediaSource", 0,
                new NativeFunction.Call() {
                    /** Rejects calls without new. / new가 없는 호출을 거부한다.
                     * @param realm current realm / 현재 렐름
                     * @param self call receiver / 호출 수신자
                     * @param args parameters / 매개변수
                     * @return never / 반환하지 않음 */
                    public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                        throw JsException.typeError("MediaSource must be constructed with new");
                    }
                }, new NativeFunction.Construct() {
                    /** Wraps a detached source. / 미연결 소스를 래핑한다.
                     * @param realm current realm / 현재 렐름
                     * @param args parameters / 매개변수
                     * @param newTarget constructor new target / 생성자 new 대상
                     * @return source object / 소스 객체 */
                    public JsObject construct(JsRealm realm, JsValue[] args, JsObject newTarget) {
                        JsObject result = bridge.wrap(new MediaSourceObject(MediaSourceApi.this));
                        result.setPrototypeOf(Ops.getPrototypeFromConstructor(realm, newTarget, source.getPrototype()));
                        return result;
                    }
                });
        bridge.setConstructor("MediaSource", constructor);
        Natives.method(web.realm(), constructor, "isTypeSupported", 1, this, "isTypeSupported");
        Natives.method(web.realm(), buffer.getPrototype(), "appendBuffer", 1, this, "appendBuffer");
    }

    /** Checks a supported byte-stream content type and its codecs. / 지원 바이트 스트림 콘텐츠 유형과 코덱을 확인한다.
     * @param type full MIME type / 전체 MIME 유형
     * @return true if the current component can handle it / 현재 컴포넌트에서 처리할 수 있으면 true */
    boolean supports(String type) {
        String mime = AudioDecoders.normalizeMime(type);
        String codecs = AudioDecoders.codecsParameter(type);
        if ("video/webm".equals(mime)) {
            VideoProvider video = page.getEnvironment().getVideoProvider();
            return video != null && video.canPlayType(type).length() > 0;
        }
        if (!"audio/webm".equals(mime) && !"audio/mp4".equals(mime)) {
            return false;
        }
        if (codecs == null) {
            return true;
        }
        for (String member : codecs.split(",", -1)) { // 모든 명시 코덱을 현재 배포가 지원해야 한다.
            String codec = member.trim().toLowerCase(Locale.ENGLISH);
            if ("audio/webm".equals(mime) ? !"opus".equals(codec) && !"vorbis".equals(codec) : !"flac".equals(codec)) {
                return false;
            }
        }
        return true;
    }

    /** Implements MediaSource.isTypeSupported. / MediaSource.isTypeSupported를 구현한다.
     * @param self constructor receiver / 생성자 수신자
     * @param args MIME type argument / MIME 유형 인수
     * @return Boolean support result / 지원 여부 불리언 */
    JsValue isTypeSupported(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "isTypeSupported", "MediaSource");
        return Js.bool(supports(Ops.toString(args[0])));
    }

    /** Implements appendBuffer with a synchronous BufferSource snapshot. / BufferSource를 동기 복사하는 appendBuffer를 구현한다.
     * @param self source buffer receiver / 소스 버퍼 수신자
     * @param args byte source / 바이트 입력
     * @return undefined / undefined */
    JsValue appendBuffer(JsValue self, JsValue[] args) {
        SourceBufferObject buffer = (SourceBufferObject) DomBridge.targetOf(self, SourceBufferObject.class);
        if (buffer == null) {
            throw JsException.typeError("Illegal invocation");
        }
        Natives.requireArgs(args, 1, "appendBuffer", "SourceBuffer");
        if (!Natives.bufferSource(args[0], false)) {
            throw JsException.typeError("SourceBuffer requires a BufferSource");
        }
        try {
            buffer.append(TypedArrays.copyBytes(args[0]));
        } catch (DomException e) {
            throw web.bridge().domError(e);
        }
        return Js.UNDEFINED;
    }

    /** Rejects file tracks that the declared byte stream cannot play. / 선언한 바이트 스트림이 재생할 수 없는 파일 트랙을 거부한다.
     * @param segments newly parsed units / 새로 해석한 단위
     * @param type declared content type / 선언한 콘텐츠 유형
     * @throws MediaException for unsupported codecs / 코덱 미지원 시 */
    void validateInitialization(List<Segment> segments, String type) throws MediaException {
        String mime = AudioDecoders.normalizeMime(type);
        for (Segment segment : segments) { // 구성 정보가 바뀌는 초기화 단위만 검사한다.
            if (!segment.initialization) {
                continue;
            }
            byte[] bytes = segment.bytes();
            if ("audio/mp4".equals(mime)) {
                for (Mp4Track track : Mp4File.parse(bytes).getTracks()) { // 기본 배포 오디오의 ISO BMFF 복호는 FLAC을 지원한다.
                    if (!"soun".equals(track.getHandler()) || !"fLaC".equals(track.getFormat())) {
                        throw unsupportedTrack();
                    }
                }
            } else {
                for (WebmFile.Track track : WebmFile.parseVideoSource(new ArrayByteSource(bytes), 1).getTracks()) { // 실제 트랙의 코덱과 선언을 대조한다.
                    if (!track.isEnabled()) {
                        continue;
                    }
                    String codec = track.getCodecId();
                    if (track.hasContentEncodings()
                            || (track.getType() == 2 && !"A_OPUS".equals(codec) && !"A_VORBIS".equals(codec))
                            || (track.getType() == 1 && (!"video/webm".equals(mime)
                                || (!"V_VP8".equals(codec) && !"V_VP9".equals(codec) && !"V_AV1".equals(codec))))) {
                        throw unsupportedTrack();
                    }
                }
            }
        }
    }

    /** Reports an unsupported initialization codec. / 초기화에 미지원 코덱이 있음을 알린다.
     * @return decode error for the source buffer / 소스 버퍼에 전달할 복호 오류 */
    private static MediaException unsupportedTrack() {
        return new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "unsupported track in media initialization");
    }
}
