# WebRTC와 VP8 영상 지원 조사

2026-12-12에 Maven 0.4.0 빌드와 Java 6u45에서 확인했다. 후속 구현은 [VP8 재생](../../AGENTS.md#p54-선택형-비디오-모듈의-vp8-webm-재생-확장)과 [WebRTC 연계](../../AGENTS.md#p55-webrtc-지원과-선택형-비디오-모듈-연계)에서 추적한다.

| 확인 항목 | 현재 상태와 근거 |
| --- | --- |
| WebRTC 및 캡처 API | 컴포넌트와 데스크톱에 미구현. JavaScript 바인딩에서 `RTCPeerConnection`, `RTCDataChannel`, `RTCIceCandidate`, `MediaStream`, `navigator.mediaDevices` 및 `navigator.getUserMedia`를 제공하지 않는다. Web Audio의 스트림 계열 메서드는 `NotSupportedError`를 반환한다. |
| 선택 비디오 모듈 | [WebmVideoProvider](../../video/src/main/java/org/duckdns/hjow/swingwebpanel/video/WebmVideoProvider.java)와 [WebmVideoIndex](../../video/src/main/java/org/duckdns/hjow/swingwebpanel/video/WebmVideoIndex.java)는 AV1·VP9 WebM을 처리한다. `V_VP8` 트랙과 VP8 코덱 표기는 미지원이다. |
| WebP 이미지의 VP8 | [Vp8Decoder](../../browser/src/main/java/org/duckdns/hjow/swingwebpanel/media/image/webp/Vp8Decoder.java)는 WebP에서 쓰는 VP8 키 프레임을 복호한다. VP8 동영상의 인터 프레임과 프레임 간 참조는 별도로 구현해야 한다. |
| 데스크톱 실행 JAR | [앱 패키징](../../desktopapp/src/assembly/app.xml)에 선택 비디오 모듈이 없으며 실행 JAR의 `SwingWebPanel.isVideoModuleAvailable()`은 `false`다. |

## 실행 확인

JRE 6u45에서 브라우저 합본과 비디오 모듈을 함께 두고 `setVideoModuleEnabled(true)`를 호출한 Swing 컴포넌트, 데스크톱 실행 JAR의 내장 컴포넌트에 같은 HTML을 로드했다. 위 WebRTC·캡처 프로퍼티의 `typeof`는 두 구성 모두 `undefined`였다. 영상의 `canPlayType` 결과도 확인했다.

| 입력 코덱 | Swing + 비디오 모듈 | 데스크톱 단독 JAR |
| --- | --- | --- |
| `video/webm; codecs=vp8` | 빈 문자열 | 빈 문자열 |
| `video/webm; codecs=vp9` | `maybe` | 빈 문자열 |
| `video/webm; codecs=av01.0.01M.08` | `probably` | 빈 문자열 |

검증 로그는 로컬 `build/p54-rtc-video-probe.log`에 있다. 지원 판정은 JavaScript의 코덱 응답과 비디오 트랙 선택 코드를 대조했다.

## 후속 설계 기준

- VP8 WebM은 [RFC 6386](https://www.rfc-editor.org/rfc/rfc6386)(2011-11)에 따라 키·인터 프레임을 함께 검증한다. WebM의 트랙 선택과 RTP의 패킷 조립은 다른 입력 경로로 두고 완전한 VP8 프레임의 복호를 공유할 수 있는지 확인한다.
- WebRTC API와 연결 상태는 [W3C WebRTC 권고안](https://www.w3.org/TR/2025/REC-webrtc-20250313/)(2025-03-13)을 기준으로 추적한다. 수신 영상은 [RFC 7741](https://www.rfc-editor.org/rfc/rfc7741)(2016-03)의 RTP 패킷 조립이 추가로 필요하다. 송신은 캡처 또는 다른 영상 입력과 인코더가 필요하다.
- [RFC 7742 §5](https://www.rfc-editor.org/rfc/rfc7742#section-5)(2016-03)의 WebRTC 브라우저 필수 비디오 코덱은 VP8과 H.264 Constrained Baseline이다. VP8 수신 경로와 전체 브라우저 호환성의 완료 기준은 별개다.
- 상단 제품 목표에 VP8이 추가되어 P54에서 선택 모듈의 지원을 확대한다. 사용자 목표에 포함된 P55는 WebRTC와 연계에 필요한 트랙을 다룬다. EXC-07·EXC-14의 지원 표기는 검증한 범위부터 갱신한다. 순수 Java·Java 6·선택 모듈 요구사항은 적용된다.

WebRTC 권고안과 RFC 6386은 2026-12-12에 `tools/webfetch`로 조회했다. RFC 7741과 RFC 7742도 같은 날 RFC Editor 본문에서 확인했다.

## P55-02-a Java 6 실행 환경

Windows와 Java 6u45에서 공개 Java API만 사용한 시험으로 루프백 UDP 송수신이 동작함을 확인했다. JCA/JCE에서 AES-CTR, AES-CBC, HmacSHA1, HmacSHA256 및 SHA-256을 만들 수 있었다. 이 JRE의 `SSLContext.getInstance("DTLS")`와 `KeyPairGenerator.getInstance("EC")`는 제공자를 찾지 못했다. [현재 TLS 모듈](../../tls13/README.md)은 TCP 소켓의 TLS를 처리한다. P55는 데이터그램 핸드셰이크와 암호 기능의 공급 경로를 따로 설계하고, 구현한 부분부터 두 피어와 검증한다. 실행 결과는 `build/p55-jre6/probe.log`에 있다.
