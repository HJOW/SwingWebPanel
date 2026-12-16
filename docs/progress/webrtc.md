# WebRTC와 VP8 영상 지원 조사

2026-12-12에 Maven 0.4.0 빌드와 Java 6u45로 초기 상태를 조사했다. 현재 Java 6 Swing과 Chromium 159에서 신뢰·부분 신뢰 데이터 채널, 인증 G.711 오디오 및 선택 모듈 VP8 영상의 송수신을 확인했다. MSID를 공유하는 오디오·영상은 한 피어의 BUNDLE 전송을 사용하며 Swing의 `video.srcObject` 한 곳에서 재생할 수 있다. 데스크톱 `desktop-video` 빌드는 선택 모듈을 포함한다. 트랙 권한과 장치 수명·TURN·Trickle·ICE 재시작의 범위는 [WebRTC 연계 계획](../../AGENTS.md#p55-webrtc-지원과-선택형-비디오-모듈-연계)과 이 문서에 기록한다.

## 초기 조사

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

위 표는 후속 작업 착수 전의 조사 결과다. P54-04에서 선택 모듈에 VP8 WebM 파일 재생을 추가했다. WebRTC 실시간 전송과 비디오 연계는 P55에서 진행한다. [현재 VP8 검증](vp8.md)

## P55-03-b4-c1 UDP STUN 수집과 포트 변환

공개 피어는 `iceServers.urls`의 `stun:` 주소를 사용한다. 수집 작업은 후보가 바인딩한 UDP 소켓에서 매핑을 얻고 SDP에 `typ srflx`를 기록한다. Java 6u45의 로컬 시험에서 중복 서버 응답은 후보 하나로 정리되었고, 응답이 없는 서버에서도 호스트 후보를 발표했다. 새 ICE 세대는 새 포트에서 다시 수집했다. 포트를 변환하는 루프백 시험에서는 양방향 DTLS 응용 데이터를 대조했다. 공개 피어의 기본 주소는 IPv4 한 개이며, UDP 수집의 전체 기한은 5초다. 이름 조회는 별도 작업 스레드에서 운영 체제의 DNS를 사용한다.

기준은 [RFC 7064](https://www.rfc-editor.org/rfc/rfc7064)(2013-11), [RFC 8489](https://www.rfc-editor.org/rfc/rfc8489)(2020-02), [RFC 8445](https://www.rfc-editor.org/rfc/rfc8445)(2018-07)다. URI와 STUN 기준은 2026-12-13에 `tools/webfetch`로 조회했다. 집중 검증 로그는 `build/p55-jre6/stun-public-final.log`와 `build/p55-jre6/stun-translated-path.log`에 있다.

## P55-03-b4-c2 UDP TURN 할당과 릴레이 지명

Java 6u45에서 로컬 TURN 서버의 UDP 제어 소켓과 릴레이 소켓을 따로 열어 장기 인증, 할당, 피어 권한과 삭제를 검증했다. 두 Java 피어는 직접 후보가 응답하면 그 후보를 지명했다. 직접 패킷을 버리는 시험에서는 TURN 후보를 지명하고 동일한 ICE 소켓을 통해 양방향 DTLS 응용 데이터를 주고받았다. 선택한 연결을 닫으니 서버가 수명 0초 갱신을 인증하고 할당을 삭제했다. 시험 로그는 `build/p55-jre6/turn-selected-ice.log`에 있다.

현재 내부 전송은 ICE 세대당 UDP 릴레이 하나를 사용한다. 공개 `RTCPeerConnection`의 TURN 서버 목록과 릴레이 전용 정책, 후보 이벤트 및 독립 브라우저·TURN 서버 검증은 P55-03-b4-c3에서 이어서 추적한다. 2026-12-13에 `tools/webfetch`로 확인한 기준은 [TURN RFC 8656](https://www.rfc-editor.org/rfc/rfc8656)(2020-02), [STUN RFC 8489](https://www.rfc-editor.org/rfc/rfc8489)(2020-02), [RFC 8489 SHA-256 정오표](https://www.rfc-editor.org/errata/eid6268), [PRECIS OpaqueString RFC 8265](https://www.rfc-editor.org/rfc/rfc8265)(2017-10)다.

## 후속 설계 기준

- VP8 WebM은 [RFC 6386](https://www.rfc-editor.org/rfc/rfc6386)(2011-11)에 따라 키·인터 프레임을 함께 검증한다. WebM의 트랙 선택과 RTP의 패킷 조립은 다른 입력 경로로 두고 완전한 VP8 프레임의 복호를 공유할 수 있는지 확인한다.
- WebRTC API와 연결 상태는 [W3C WebRTC 권고안](https://www.w3.org/TR/2025/REC-webrtc-20250313/)(2025-03-13)을 기준으로 추적한다. 수신 영상은 [RFC 7741](https://www.rfc-editor.org/rfc/rfc7741)(2016-03)의 RTP 패킷 조립이 추가로 필요하다. 송신은 캡처 또는 다른 영상 입력과 인코더가 필요하다.
- [RFC 7742 §5](https://www.rfc-editor.org/rfc/rfc7742#section-5)(2016-03)의 WebRTC 브라우저 필수 비디오 코덱은 VP8과 H.264 Constrained Baseline이다. VP8 수신 경로와 전체 브라우저 호환성의 완료 기준은 별개다.
- 상단 제품 목표에 VP8이 추가되어 P54에서 선택 모듈의 지원을 확대한다. 사용자 목표에 포함된 P55는 WebRTC와 연계에 필요한 트랙을 다룬다. EXC-07·EXC-14의 지원 표기는 검증한 범위부터 갱신한다. 순수 Java·Java 6·선택 모듈 요구사항은 적용된다.

WebRTC 권고안과 RFC 6386은 2026-12-12에 `tools/webfetch`로 조회했다. RFC 7741과 RFC 7742도 같은 날 RFC Editor 본문에서 확인했다.

## P55-02-a Java 6 실행 환경

Windows와 Java 6u45에서 공개 Java API만 사용한 시험으로 루프백 UDP 송수신이 동작함을 확인했다. JCA/JCE에서 AES-CTR, AES-CBC, HmacSHA1, HmacSHA256 및 SHA-256을 만들 수 있었다. 이 JRE의 `SSLContext.getInstance("DTLS")`와 `KeyPairGenerator.getInstance("EC")`는 제공자를 찾지 못했다. [현재 TLS 모듈](../../tls13/README.md)은 TCP 소켓의 TLS를 처리한다. P55는 데이터그램 핸드셰이크와 암호 기능의 공급 경로를 따로 설계하고, 구현한 부분부터 두 피어와 검증한다. 실행 결과는 `build/p55-jre6/probe.log`에 있다.

## P55-02-b 연결과 미디어의 설계

| 단계 | 기준 판본과 구현 경계 | 완료 검증 |
| --- | --- | --- |
| P55-03-a 제안·응답 | [WebRTC 1.0 권고안](https://www.w3.org/TR/2025/REC-webrtc-20250313/)과 [JSEP RFC 9429](https://www.rfc-editor.org/rfc/rfc9429)(2024-04). SDP 중간 표현과 피어 상태를 분리한다. 웹 스크립트가 교환한 설명을 수신해 파싱과 상태 전이를 적용한다. | 정상·동시 제안, 응답, 롤백, 잘못된 설명, 미디어 섹션과 BUNDLE 식별자, Promise·이벤트 순서. |
| P55-03-b 연결 선택 | [ICE RFC 8445](https://www.rfc-editor.org/rfc/rfc8445)(2018-07), [Trickle ICE RFC 8838](https://www.rfc-editor.org/rfc/rfc8838)(2021-01), [STUN RFC 8489](https://www.rfc-editor.org/rfc/rfc8489)(2020-02), [TURN RFC 8656](https://www.rfc-editor.org/rfc/rfc8656)(2020-02). Java 6 `DatagramSocket`을 문서별 피어가 소유하고 ICE 후보와 선택 쌍을 연결한다. | 로컬 호스트 후보부터 검사하고 인증된 STUN, 릴레이, 역할 경합, 재시작·동의 유지, 종료 및 타임아웃을 검증한다. |
| P55-03-c 보안 전송 | [DTLS 1.2 RFC 6347](https://www.rfc-editor.org/rfc/rfc6347)(2012-01)와 [DTLS-SRTP RFC 5764](https://www.rfc-editor.org/rfc/rfc5764)(2010-05). 데이터그램 레코드와 핸드셰이크는 별도로 구현하며 기존 순수 Java TLS 프리미티브의 재사용 범위를 검토한다. | SDP에 전달된 인증서 지문, 데이터그램 경계·재전송과 순서 변경, 키 파생·종료를 확인한다. 지문 오류 시 피어 상태는 실패로 끝난다. |
| P55-03-d 데이터 채널 | [WebRTC Data Channels RFC 8831](https://www.rfc-editor.org/rfc/rfc8831)과 [DCEP RFC 8832](https://www.rfc-editor.org/rfc/rfc8832)(각 2021-01). SCTP는 인증된 데이터그램 전송 위에 둔다. | 비디오 JAR 없이 신뢰 전송·순서 옵션과 문자열·이진 메시지, 페이로드 경계·전송 버퍼·닫힘을 Java 6의 두 피어와 브라우저 상호 운용으로 검증한다. |
| P55-04 실시간 수신 | RTP/RTCP 및 SRTP 뒤 RFC 7741에 따라 압축된 VP8 프레임을 재구성하고 P54의 선택형 복호로 넘긴다. `MediaStreamTrack`과 `video.srcObject`는 타임스탬프와 표시 가능 프레임을 전달한다. | 파일 전송 없이 수신 화면을 Swing에 그린다. 패킷 손실·재정렬, 키 프레임 요청, 종료·화면 참조 해제 및 데스크톱의 선택 모듈 연결을 검사한다. |
| P55-05 입력과 송신 | [Media Capture and Streams](https://www.w3.org/TR/2026/CRD-mediacapture-streams-20261210/)(2026-12-10), RFC 7741·7742. Java Sound 마이크와 호스트가 공급할 수 있는 영상 입력의 계약을 먼저 정하고, 사용할 수 있는 입력만 노출한다. | 권한 허용·거부, 장치 없음, 캡처 중단, 합성 입력의 인코딩·수신, 실제 지원 장치 및 브라우저 상호 운용을 검사한다. 파일 재생 코덱과 송수신 코덱의 지원 범위를 기록한다. |

- 웹 인터페이스는 문서의 스크립트 실행 환경에 연결한다. 설명 설정과 큐 작업은 순서대로 상태를 확정하고 연결·ICE·채널 이벤트를 문서 작업에 전달한다. 인증·데이터그램 작업은 별도 스레드에서 하고, 페이지가 폐기될 때 진행 중 작업·소켓·캡처를 종료한다. 닫힌 세대의 늦은 결과는 전달하지 않는다.
- 데이터 채널은 브라우저 모듈에서 쓸 수 있으며, 동영상 공급자가 설치된 경우에만 검증한 RTP 동영상 코덱을 협상에 제공한다. 파일용 WebM의 디먹싱과 RTP 프레임 조립은 입력 순서가 다르므로 각각 처리한다. 복호기의 압축 프레임·타임스탬프 인터페이스를 공유한다.
- 로컬 캡처 접근은 규격이 요구하는 문맥과 문서 권한을 적용한다. 웹 API 호출이 장치 개방을 요청하면 Swing 호스트의 권한 처리 경로를 거친다. 장치와 Java 표준 API로 구현할 수 있는 범위는 검증한 결과를 기준으로 표시한다.

위 RFC와 W3C 판본의 URL과 발행일을 2026-12-12에 확인했다. DTLS·SCTP·RTP의 상세 하위 규격은 각 구현 단위 시작 시 추가로 고정한다.

## P55-03-a1 SDP 구조 읽기

`net.rtc.SdpDescription`이 [RFC 8866 §5](https://www.rfc-editor.org/rfc/rfc8866#section-5)(2021-01, `tools/webfetch` 2026-12-12 조회)의 세션과 미디어 영역을 읽는다. CRLF·LF의 원래 SDP, 섹션과 형식 순서, 속성의 여러 값과 거부된 포트 0을 보존한다. 필수 필드·미디어 포트·연결 정보가 잘못되면 1부터 세는 오류 줄을 제공한다. 다음 단계는 이 표현에서 JSEP의 피어 상태와 협상 의미를 적용한다. Java 6 집중 시험 3건이 통과했다.

## P55-03-a2-a 피어 시그널링 상태

`net.rtc.RtcSignalingSession`은 양쪽 피어의 제안과 잠정 응답을 대기 설명으로 유지한다. 최종 응답에서 설명 쌍을 확정한다. 롤백으로 대기 설명을 버린 뒤 이전에 협상한 설명을 다시 조회할 수 있다. 종료 뒤에도 마지막 설명을 조회할 수 있다. 잘못된 응답의 미디어 섹션 수·순서·전송 프로토콜·`mid`를 거부하고 대기 설명을 보존한다. 이 단위는 상태 전이와 설명 비교에 한정된다. 로컬에서 생성한 SDP 원문 대조, 전체 전송 속성 검증과 문서 작업의 암시적 롤백은 후속 단위에 있다. [WebRTC 1.0 §4.4.1.4](https://www.w3.org/TR/2025/REC-webrtc-20250313/#set-description), [JSEP RFC 9429 §5.5–5.8](https://www.rfc-editor.org/rfc/rfc9429#section-5.5)(2024-04, `tools/webfetch` 2026-12-12 조회)

Java 6u45에서 SDP와 시그널링 집중 시험 7건이 통과했다. 테스트는 양방향 제안과 잠정·최종 응답, 양쪽 롤백, 불일치·구문 오류에서의 복구, 순서 위반과 종료 후 작업 거부를 확인했다.

## P55-03-a2-b 문서 작업과 상태 이벤트

`RtcSignalingTasks`는 문서 스케줄러와 렐름의 프라미스 구현을 사용한다. 상태를 바꾼 문서 작업에서 `signalingstatechange`를 전달한다. 원격 제안 때문에 암시적 롤백이 필요하면 안정 상태 이벤트와 새 원격 제안을 서로 다른 문서 작업에서 확정한다. 설명 오류를 거부한 뒤 뒤따르는 작업을 계속 처리한다. 이벤트 도중 닫히거나 문서가 폐기되면 남은 설명을 전달하지 않는다. 공개 피어 인터페이스와 `RTCError` 프로토타입 연결은 P55-03-a4에서 처리한다. [WebRTC 1.0 §4.4.1.2–4.4.1.4](https://www.w3.org/TR/2025/REC-webrtc-20250313/#chain)

실제 페이지 스크립트 렐름과 수동 문서 시계의 집중 시험 4건이 Java 6u45에서 통과했다. 이벤트와 프라미스 반응 순서, 충돌하는 제안, 이벤트 내부 닫힘, 문서 폐기 후 작업 억제를 검사했다.

## P55-03-a3-a 데이터 채널 전송 매개변수

`RtcDataSdp`는 독립적으로 협상할 수 있는 UDP/DTLS/SCTP 데이터 채널 섹션의 위치, MID, ICE 인증 정보, DTLS 역할·SHA-256 지문, SCTP 포트와 수신 한도를 읽는다. 전송 속성은 세션 위치에서 상속하며 미디어의 값이 우선한다. 값이 있는 `tls-id`를 검증하고 상호 운용을 위해 생략도 허용한다. SCTP의 수신 한도는 생략 시 65,536바이트이며 0은 SDP에 따른 제한이 없음을 뜻한다. Java 6 집중 시험 4건에서 상속·양쪽 역할·범위 오류·거부 섹션·지문 복사를 확인했다. BUNDLE 전용이거나 TCP인 데이터 섹션은 현재 UDP 단독 전송의 후보에 포함되지 않는다. [JSEP RFC 9429 §5.8](https://www.rfc-editor.org/rfc/rfc9429#section-5.8), [ICE SDP RFC 8839 §5.4](https://www.rfc-editor.org/rfc/rfc8839#section-5.4), [SCTP SDP RFC 8841 §5–6](https://www.rfc-editor.org/rfc/rfc8841#section-5), [DTLS SDP RFC 8842 §5](https://www.rfc-editor.org/rfc/rfc8842#section-5) (2026-12-12 조회)

## P55-03-a3-b 로컬 데이터 채널 설명 생성

`RtcDataSdpWriter`는 별도 로컬 ICE·DTLS·SCTP 매개변수를 가진 제안·응답 설명을 만든다. 하나의 활성 데이터 섹션을 채택하고, 거부한 섹션은 상대 제안의 원래 위치에 포트 0으로 유지한다. 선택 섹션이 상대 BUNDLE 제안에 있으면 응답에도 그 식별자를 포함한다. Java 6u45에서 양쪽 SDP를 다시 파싱하고 시그널링 협상을 끝내는 왕복을 확인했다. ICE 후보를 실제로 수집하고 전달하는 작업은 P55-03-b에 있다. [JSEP RFC 9429 §5.2–5.3](https://www.rfc-editor.org/rfc/rfc9429#section-5.2), [BUNDLE RFC 9143 §7.3](https://www.rfc-editor.org/rfc/rfc9143#section-7.3) (2026-12-12 조회)

## P55-03-a4-a 설명 객체의 문서 인터페이스

문서에서 `RTCSessionDescription`으로 설명 사전의 타입과 SDP 원문을 확보할 수 있다. Web IDL의 변환 순서, 읽기 전용 속성과 독립 `toJSON()` 결과를 검증했다. 설명을 협상에 적용하는 피어 인터페이스는 P55-03-a4-c에 있다. Java 6의 문서 API 시험 3건과 같은 설치 경로를 쓰는 EventSource 회귀 14건이 통과했다. [WebRTC 1.0 §4.6.2](https://www.w3.org/TR/2025/REC-webrtc-20250313/#rtcsessiondescription-class)

## P55-03-a4-b WebRTC 오류 인터페이스

문서의 `RTCError`는 DOMException의 하위 타입이다. 필수 오류 열거형, 선택적 32비트 수치 변환 및 읽기 전용 속성을 지원한다. 시그널링 작업이 잘못된 SDP 구문을 거부할 때 같은 렐름의 `RTCError`에 `sdp-syntax-error`와 1부터 세는 줄 번호를 담는다. 신규 오류·문서 작업과 EventSource를 합친 Java 6 시험 23건이 통과했다. [WebRTC 1.0 §11](https://www.w3.org/TR/2025/REC-webrtc-20250313/#error-handling)

## P55-03-a4-c1 로컬 설명 생성과 적용 순서

`RtcSignalingTasks`가 문서 작업 체인에서 로컬 설명을 생성한다. 로컬에 적용할 SDP 원문이 생성한 마지막 설명과 다르면 `InvalidModificationError`가 반환된다. 로컬 유형·SDP를 생략하면 작업 실행 시점의 상태에 맞춰 제안 또는 응답을 적용한다. Java 6u45에서 원문 편집 후 거부와 동일 원문 재시도, 제안을 기다린 응답, 시그널링·SDP 생성 회귀를 포함한 9건이 통과했다. [WebRTC 1.0 setLocalDescription](https://www.w3.org/TR/2025/REC-webrtc-20250313/#dom-peerconnection-setlocaldescription), [JSEP RFC 9429 §5.4](https://www.rfc-editor.org/rfc/rfc9429#section-5.4)

## P55-03-b1 STUN 데이터그램 프레이밍

`net.rtc.stun.StunMessage`는 고정 헤더, 메서드·클래스, 96비트 트랜잭션 ID와 속성 경계를 보존한다. 속성 값 조회에서 정렬 패딩을 제외하며 무결성 검사에 사용할 원본 데이터그램은 패딩을 포함해 확보한다. Java 6u45에서 RFC 5769 §2.1의 요청, 모든 클래스의 인코딩·파싱 왕복, 잘린 입력·정렬·헤더 오류를 포함해 3건이 통과했다. [STUN RFC 8489 §5·14](https://www.rfc-editor.org/rfc/rfc8489#section-5), [참조 패킷 RFC 5769 §2.1](https://www.rfc-editor.org/rfc/rfc5769#section-2.1) (2026-12-12 조회)

## P55-03-b2-a STUN 무결성과 지문

`StunIntegrity`는 ICE의 HMAC-SHA1과 마지막 CRC32 지문을 표준의 각 길이 규칙에 따라 생성·검사한다. 인증된 속성 조회는 HMAC 앞에 있는 값만 제공한다. Java 6u45에서 표준 요청의 HMAC·CRC, 잘못된 키, 원문 손상, 무결성 범위를 포함해 프레이밍과 함께 6건이 통과했다. TURN의 장기 인증은 별도 작업으로 남아 있다. [STUN RFC 8489 §14.5·14.7](https://www.rfc-editor.org/rfc/rfc8489#section-14.5), [RFC 5769 §2.1](https://www.rfc-editor.org/rfc/rfc5769#section-2.1)

## P55-03-b2-b STUN IPv4·IPv6 주소

`StunAddress`는 IPv4·IPv6의 평문·XOR 주소와 16비트 포트를 숫자 주소로 처리한다. Java 6u45에서 RFC 5769 IPv4·IPv6 응답을 인증하고 포트 32853과 두 주소를 비교했다. 다시 인코딩한 XOR 주소, IPv4 매핑 IPv6의 주소군, 잘린 입력·미지원 주소군을 포함해 STUN 시험 9건이 통과했다. [STUN RFC 8489 §14.1–14.2](https://www.rfc-editor.org/rfc/rfc8489#section-14.1), [RFC 5769 §2.2–2.3](https://www.rfc-editor.org/rfc/rfc5769#section-2.2)

## P55-03-b3-a ICE Binding 검사 인증

`IceCredentials`는 새 세대의 사용자 이름 조각과 비밀번호에 각각 48·144비트 난수를 사용한다. `IceBinding`은 수신자와 송신자의 조각을 규격 순서로 붙이고 수신자의 단기 키로 검사에 서명한다. 응답은 같은 트랜잭션·키를 사용하며 검증한 역할·우선순위·지명과 매핑 주소만 전달한다. Java 6에서 정방향 및 응답 인증, 수신 조각과 트랜잭션 불일치, 이른 요청 및 제어 역할의 지명을 포함해 3건이 통과했다. [ICE RFC 8445 §5.2·7](https://www.rfc-editor.org/rfc/rfc8445#section-7)

## P55-03-b3-b 단일 ICE 호스트 후보의 양방향 검사

`IceHostConnection`은 시그널링한 한 쌍의 숫자 UDP 끝점에서 인증 검사를 교환한다. 일반 검사 성공과 제어 피어의 별도 정규 지명 이후에만 선택한 쌍을 게시한다. Windows Java 6의 IPv6 `DatagramSocket`은 지정 주소에 바인딩한 뒤 조회에서 와일드카드 주소를 보고했다. 요청한 인터페이스 주소와 실제 배정한 포트를 기록하고 응답의 인증된 매핑을 대조한다. 두 실제 소켓의 IPv4·IPv6 루프백 검증 2건이 통과했다. 여러 후보·STUN 외부 매핑·TURN과 문서 피어 연결은 후속 단계에 있다. [ICE RFC 8445 §7–8](https://www.rfc-editor.org/rfc/rfc8445#section-7)

## P55-03-b3-c ICE 호스트 검사 재시도와 수명

첫 검사 패킷의 응답을 보류해 다음 송신의 바이트와 트랜잭션 ID가 동일한지 확인했다. 일반 검사 성공 뒤 새 트랜잭션의 지명 응답이 도착할 때까지 선택을 보류했다. 무응답 검사 타임아웃과 명시적 닫힘 뒤에 같은 UDP 포트에 다시 바인딩해 소켓이 해제된 것을 확인했다. P55-03-b3의 Java 6 집중 시험 8건이 통과했다.

## P55-03-b4-a ICE 후보의 SDP 연결

`IceCandidate`는 실제 바인딩 주소·포트에서 로컬 UDP 호스트 후보를 생성하고, SDP 후보의 기반값·컴포넌트·우선순위·숫자 IPv4·IPv6 주소와 관련 주소·포트·확장 토큰을 읽는다. 상대 후보의 이름은 텍스트로 보존한다. `RtcDataSdpWriter`는 수집한 후보와 완료 여부의 스냅샷을 생성하고 `RtcDataSdp`는 선택한 데이터 섹션에서 읽는다. Java 6u45의 후보·SDP·호스트 검사 회귀 15건이 통과했다. 이름 해석 확장과 실행 중의 Trickle 후보 API는 피어 연결 단계에 남아 있다. [ICE SDP RFC 8839 §5.1](https://www.rfc-editor.org/rfc/rfc8839#section-5.1), [Trickle ICE RFC 8838](https://www.rfc-editor.org/rfc/rfc8838)

## P55-03-a4-c2-a 확정 설명을 사용하는 피어 소켓

`RtcHostTransport`는 로컬 후보 소켓과 해당 포트를 알리는 SDP 작성기를 함께 소유한다. 두 확정 설명에서 대응하는 데이터 섹션과 호환 호스트 후보를 찾은 뒤 ICE를 시작한다. Java 6u45에서 두 피어가 SDP의 후보를 사용해 UDP 연결을 선택했고 거부한 섹션에는 검사를 보내지 않았다. 종료한 포트를 다시 사용할 수 있음을 확인했다. SDP가 알리는 인증서 지문은 전송 생성자가 받으며 DTLS 핸드셰이크는 P55-03-c에서 연결한다.

## P55-03-a4-c2-b 문서에 연결한 ICE 소켓의 수명

문서 작업의 시그널링 세션은 전송 매개변수를 검증한 뒤 상태를 확정하고, 최종 응답 뒤 양쪽 SDP로 ICE를 시작한다. 문서 폐기를 요청하거나 피어를 닫으면 소유한 후보 소켓을 즉시 닫는다. Java 6u45의 실제 페이지 렐름 두 개에서 제안·응답 프라미스를 교환해 UDP 경로를 선택했다. 잘못된 전송 속성의 거부, 피어 닫힘과 페이지 폐기 뒤 포트 재사용을 포함한 9건이 통과했다. `RTCPeerConnection` 공개 진입점은 DTLS·데이터 전송과 함께 검증한다.

## P55-03-c1-a DTLS 레코드

선택 TLS 모듈의 `tls13.dtls.DtlsRecord`가 데이터그램에 담긴 레코드의 유형, 전송 버전, 16비트 에포크와 48비트 명시 순번을 읽고 생성한다. 초기 메시지의 DTLS 1.0 전송 헤더도 보존한다. Java 6u45에서 한 데이터그램의 여러 레코드, 잘린 경계, 평문·보호 조각 크기와 최대 순번을 포함한 4건이 통과했다. 암호화와 핸드셰이크는 후속 단위에서 연결한다. [DTLS 1.2 RFC 6347 §4.1](https://www.rfc-editor.org/rfc/rfc6347#section-4.1) (2026-12-12 조회)

## P55-03-c1-b DTLS 핸드셰이크 조각 재조립

`DtlsHandshakeFragment`가 24비트 길이·위치와 16비트 메시지 순번을 읽는다. `DtlsHandshakeReassembler`는 다음 메시지 순번과 본문별·전체 할당 한도를 적용한다. 순서가 바뀐 조각, 같은 값을 가진 겹침·중복, 빈 메시지와 충돌 후 기존 본문 보존을 검증했다. 완료한 메시지를 오프셋 0·전체 길이로 반환하므로 핸드셰이크 해시 입력이 분할 모양에 따라 바뀌지 않는다. Java 6u45의 DTLS 레코드와 조각 시험 8건이 통과했다. [DTLS RFC 6347 §4.2.2–4.2.3 및 §4.2.6](https://www.rfc-editor.org/rfc/rfc6347#section-4.2.2)

## P55-03-c2-a DTLS 레코드 보호와 재생 창

`DtlsAesGcm`은 기존 Java 6 AES-128-GCM으로 명시적인 에포크·순번과 헤더의 내용 유형·버전·평문 길이를 인증한다. 수신한 레코드는 태그 검증을 마쳐야 64개 순번의 재생 창을 변경할 수 있다. .NET `AesGcm`으로 얻은 독립 암호문과 태그를 Java 6 결과와 비교했다. 순번 재정렬, 창의 경계, 중복·변조·다른 에포크와 닫힘을 포함해 DTLS 시험 12건이 통과했다. [DTLS RFC 6347 §4.1.2](https://www.rfc-editor.org/rfc/rfc6347#section-4.1.2), [AES-GCM RFC 5288 §3](https://www.rfc-editor.org/rfc/rfc5288#section-3) (2026-12-12 조회)

## P55-03-c2-b DTLS 임시 식별자와 인증서 지문

`DtlsIdentity`가 Java 6에서 임시 P-256 키와 X.509 자체 서명 인증서를 생성한다. 전체 DER의 SHA-256 다이제스트를 SDP에서 사용할 수 있다. 상대 인증서의 지문·기한·P-256 공개 키를 검사한다. 핸드셰이크의 키 소유 증명에는 이 공개 키에 해당하는 ECDSA 서명이 필요하다. Java 6 시험 7건이 통과했고 JDK 25 JCA가 자체 서명과 별도 핸드셰이크 데이터의 서명을 독립 검증했다. 기존 `EcCurve`의 BigInteger 곡선 곱셈은 상수 시간 구현이 아니다. [WebRTC 보안 RFC 8827 §6.5](https://www.rfc-editor.org/rfc/rfc8827#section-6.5) (2026-12-12 조회)

## P55-03-c2-c1 DTLS 트랜스크립트와 확장 마스터 비밀

`DtlsTranscript`는 완료된 메시지를 조각화하지 않은 헤더를 포함해 쌓는다. 쿠키 재시작의 예비 기록을 제거할 수 있다. `DtlsKeySchedule`은 ClientKeyExchange까지의 해시로 확장 마스터 비밀을 파생하고 클라이언트·서버의 AES 키·salt와 Finished를 각각 계산한다. Python 표준 HMAC과 .NET AES-GCM으로 계산한 독립 값과 비교했고 양쪽 역할의 레코드를 서로 복호했다. Java 6u45 집중 시험 7건이 통과했다. [EMS RFC 7627 §3–5](https://www.rfc-editor.org/rfc/rfc7627#section-3), [DTLS RFC 6347 §4.2.6](https://www.rfc-editor.org/rfc/rfc6347#section-4.2.6)

## P55-03-c2-c2-a DTLS Hello와 키 교환 페이로드

`DtlsHello`는 DTLS 1.2의 ECDHE·ECDSA P-256·AES-128-GCM, NULL 압축과 확장 마스터 비밀을 확인한다. `DtlsHandshakePayloads`는 양쪽 인증서 목록, 서버 ECDHE 서명, 클라이언트 P-256 키와 CertificateVerify를 처리한다. Java 6u45의 양쪽 Hello·쿠키, 동일 ECDHE 비밀, 난수를 변경한 서명 거부 및 잘못된 공개 점 시험과 인증서 회귀 6건이 통과했다. 양쪽 핸드셰이크 상태에서 Finished를 교환하는 작업은 다음 단위에 있다.

## P55-03-c2-c2-b 양방향 DTLS 인증과 Finished

`DtlsHandshakeSession`의 클라이언트와 서버가 서로 고정한 인증서와 키 소유 증명, 보호된 Finished를 확인한다. Java 6u45에서 서버의 첫 레코드 순서를 뒤집어 주고 양쪽 보호 응용 레코드, close-notify를 교환했다. 지문이 다른 클라이언트는 연결을 완료하지 못했다. 현재 단위는 선택 TLS 모듈 내부의 DTLS 레코드 교환이며 쿠키·재전송·실제 UDP와 데이터 채널 연계는 후속 항목에서 검증한다.

## P55-03-c2-c3-a DTLS 쿠키 교환

서버는 ClientHello와 선택 경로의 피어 주소·포트 표현을 입력으로 하는 HMAC 쿠키가 맞을 때 인증서 비행을 보낸다. 클라이언트는 같은 Hello 매개변수로 쿠키를 돌려주며 예비 Hello와 HelloVerifyRequest는 Finished 해시에서 제외한다. 쿠키를 변경한 경우 다시 검증 요청을 받고 협상을 완료했다. Java 6u45의 집중 시험 6건이 통과했다. [DTLS RFC 6347 §4.2.1](https://www.rfc-editor.org/rfc/rfc6347#section-4.2.1)

## P55-03-c2-c3-b DTLS 비행 재전송

핸드셰이크 비행을 다시 보낼 때 메시지 순번과 본문을 유지한다. 평문과 보호 에포크는 각각 새 레코드 순번을 사용한다. 보호 Finished의 순번이 바뀌므로 새 nonce로 다시 암호화한다. 로컬 시험에서 쿠키 요청과 마지막 서버 비행을 유실시킨 뒤 양쪽이 Finished를 마쳤다. 서버는 보호된 응용 데이터를 받으면 마지막 비행 보관을 끝낸다. Java 6u45 피어 집중 시험 4건이 통과했다. [DTLS RFC 6347 §4.2.4](https://www.rfc-editor.org/rfc/rfc6347#section-4.2.4)

2026-12-12 로컬 UDP의 Java 6u45 DTLS 서버와 OpenSSL 3.2.3 클라이언트가 DTLS 1.2에서 상호 인증하고 양방향 응용 데이터를 교환했다. 서버는 클라이언트의 DER 지문을 검증했고 클라이언트는 서버 인증서를 신뢰 입력으로 지정했다. 이 결과는 선택 ICE 경로에 연결하기 전 독립 DTLS 호환 시험이다.

## P55-03-c2-c3-c1 DTLS 데이터그램 어댑터와 재전송 시계

`DtlsDatagramEndpoint`는 네트워크 소유자가 전달한 단조 시각에서 1초부터 늘어나는 재전송 간격과 핸드셰이크 만료를 적용한다. 레코드 출력과 인증한 응용 페이로드를 별도로 전달하고 종료 경보를 생성한다. 실제 루프백 소켓 두 개로 상호 인증·응용 데이터·닫힘을 검증했다. Java 6u45의 DTLS 집중 시험 6건과 OpenSSL 3.2.3 상호 운용이 통과했다.

## P55-03-c2-c3-c2 선택 ICE 소켓의 DTLS

브라우저의 `RtcDtlsTransport`는 선택 TLS 모듈을 실행 중에 불러온다. 브라우저 POM에서 선택 TLS 모듈에 대한 의존성을 추가하지 않았다. `RtcHostTransport`는 SDP의 역할과 SHA-256 지문으로 ICE가 검증한 같은 UDP 소켓에서 DTLS를 시작한다. Java 6u45에서 두 선택 경로의 인증된 양방향 데이터그램과 종료, SDP 지문 불일치의 실패를 확인했다. 선택 모듈을 클래스패스에 지정하여 `RtcSelectedDtlsTest`를 실행한다. 브라우저 모듈 단독 Maven 시험의 이 두 사례는 모듈을 제공하지 않으면 건너뛴다. [UDP 다중화 RFC 7983](https://www.rfc-editor.org/rfc/rfc7983)

## P55-03-c3-b DTLS-SRTP 협상과 키 추출

미디어 전송으로 시작한 DTLS 피어는 `use_srtp`에서 AES-128-CM/HMAC-SHA1-80을 협상한다. 양쪽의 Finished 인증 뒤에만 RFC 5764 순서의 마스터 키·salt 60바이트를 내보낸다. 데이터 전용 DTLS 연결은 이 키 자료를 제공하지 않는다. Java 6u45에서 양쪽에서 내보낸 키와 독립 Python HMAC 참조를 대조했고, 필요한 SRTP 프로파일을 상대가 반환하지 않을 때 거부하는 사례를 포함해 11건이 통과했다. [DTLS-SRTP RFC 5764 §4](https://www.rfc-editor.org/rfc/rfc5764#section-4), [Exporter RFC 5705 §4](https://www.rfc-editor.org/rfc/rfc5705#section-4) (2026-12-12 조회)

## P55-04-a1 RTP 패킷과 VP8 서술자

`RtpPacket`은 버전 2 RTP의 순번·타임스탬프·SSRC와 CSRC·헤더 확장 경계를 읽고 끝 패딩을 제거한다. `Vp8RtpPayload`는 파티션 시작, PictureID, 시간 계층과 키 인덱스에서 압축 바이트를 분리한다. Java 6u45의 잘린 헤더·패딩, 7·15비트 PictureID 및 예약 비트 시험 4건이 통과했다. [RTP RFC 3550 §5.1](https://www.rfc-editor.org/rfc/rfc3550#section-5.1), [VP8 RTP RFC 7741 §4.2](https://www.rfc-editor.org/rfc/rfc7741#section-4.2) (2026-12-12 조회)

## P55-04-a2 VP8 RTP 조각에서 압축 화면 복원

`Vp8RtpAssembler`는 선택 SSRC와 페이로드 유형의 프레임을 타임스탬프로 모은다. 파티션 0의 시작부터 마커까지 모든 순번을 받은 화면만 꺼낸다. 순서 뒤바뀜·중복·순번과 시각 넘김을 처리하고, 순번 공백은 다음 화면의 참조 복구 여부를 판단할 수 있게 표시한다. WebM 자료의 키·인터 프레임 12개를 RTP로 분할해 역순으로 전달했다. 각각 원본 압축 바이트와 일치했고 선택 비디오 복호기의 YUV 평면도 직접 복호와 일치했다. Java 6u45의 RTP 재조립과 기존 VP8 회귀 14건이 통과했다.

## P55-04-b1 SRTP 보호와 수신 재생 창

`SrtpRtp`는 SSRC와 방향별 세션 키를 사용해 RTP 페이로드와 패딩을 AES-CM으로 보호하고, RTP 패킷과 ROC를 잘린 80비트 HMAC으로 인증한다. 유효한 수신 인덱스만 64개 재생 창에 기록하고 송신 인덱스 재사용을 거부한다. Java 6u45에서 RFC 키 파생 값과 OpenSSL AES-CTR·Python HMAC으로 독립 계산한 순번 넘김 전후 패킷을 비교했다. 헤더·확장·페이로드·태그 변경, 창 경계, 순번 재정렬을 포함해 8건이 통과했다. [SRTP RFC 3711 §3.3, §4.1.1, §4.3과 부록 B.3](https://www.rfc-editor.org/rfc/rfc3711#section-3.3) (2026-12-12 조회)

## P55-04-b2 SRTCP 제어 보호와 VP8 화면 손실 알림

`SrtpRtcp`는 제어 전용 키·솔트와 암호화 여부 및 31비트 인덱스로 RTCP를 인증한다. 첫 헤더와 송신 SSRC 뒤부터 암호화할 수 있다. `RtcpPictureLoss`는 축소 크기 또는 복합 RTCP의 화면 손실 알림을 기록하고 읽는다. Java 6u45에서 참조 VP8 화면이 유실된 상황 뒤 인증한 PLI가 송신 피어에 전달하는 미디어 SSRC를 확인했다. OpenSSL AES-CTR·Python HMAC으로 독립 계산한 암호화된 복합·축소 크기 패킷과 인증된 평문 패킷을 비교했다. 보호·재조립 시험 11건이 통과했다. [SRTCP RFC 3711 §3.4](https://www.rfc-editor.org/rfc/rfc3711#section-3.4), [PLI RFC 4585 §6.3.1](https://www.rfc-editor.org/rfc/rfc4585#section-6.3.1), [축소 크기 RTCP RFC 5506](https://www.rfc-editor.org/rfc/rfc5506) (2026-12-12 조회)

## P55-04-b3-a 브라우저의 선택 ICE 경로에서 DTLS-SRTP 키 가져오기

`RtcDtlsTransport`의 미디어 모드는 선택 TLS 모듈에서 SRTP 프로파일을 요구한다. 인증 완료 뒤 RFC 5764 키 블록을 가져오고 DTLS 역할에 맞춰 송수신 키와 솔트를 선택한다. 실제 ICE 소켓 두 개에서 로컬 송신 값이 원격 수신 값과 같았고, 같은 피어의 두 방향에는 별도 키가 사용됐다. 인증 전·종료 뒤 및 데이터 전용 연결은 키를 제공하지 않았다. Java 6u45의 선택 모듈 연동 시험 3건이 통과했다. 미디어 모드를 SDP에서 선택하고 보호 RTP·RTCP를 사용하는 일은 후속 단위에서 검증한다.

## P55-04-b3-b 선택 UDP 소켓의 보호 VP8과 복합 RTCP

선택 ICE 소켓에서 `RtcVp8Transport`가 인증한 VP8 RTP를 재조립하고 RTCP를 분리한다. 참조 손실 또는 복호 대기 화면 4개 초과 뒤 인터 화면을 보류하고 PLI를 전송한다. 두 Java 6u45 피어의 실제 UDP에서 송신 순번을 건너뛰고 합성 압축 화면을 전달해 SRTCP의 키 프레임 요청과 새 키 프레임 뒤 화면 복구를 검증했다. 복합 RTCP에 수신 보고서와 SDES CNAME을 포함했고 원격 DTLS 종료 시 수신 큐·보호 문맥과 소켓이 해제됐다. 선택 TLS 모듈을 포함한 집중 시험 13건이 통과했다. [UDP 다중화 RFC 7983](https://www.rfc-editor.org/rfc/rfc7983), [RTP·RTCP 다중화 RFC 5761](https://www.rfc-editor.org/rfc/rfc5761) (2026-12-12 조회)

## P55-04-b3-c1 VP8 SDP 페이로드·방향·피드백

`RtcVp8Sdp`는 RTCP를 다중화하는 독립 활성 영상 섹션에서 VP8 90kHz 매핑, 송수신 방향, PLI 및 축소 크기 RTCP를 읽는다. FID의 첫 SSRC를 기본 출처로 해석하며 SSRC를 알리지 않은 설명도 읽는다. 제안한 페이로드와 미디어 위치·MID·방향·피드백을 응답과 비교한다. Java 6u45에서 미지원·거절·비활성 섹션과 잘못된 매핑을 포함한 SDP 시험 8건이 통과했다. [JSEP RFC 9429 §5.2–5.3](https://www.rfc-editor.org/rfc/rfc9429#section-5.2), [RTCP 다중화 RFC 5761 §5.1](https://www.rfc-editor.org/rfc/rfc5761#section-5.1) (2026-12-12 조회)

## P55-04-b3-c2-a 공통 ICE·DTLS SDP 전송 매개변수

`RtcSdpTransport`는 ICE 인증 정보와 후보, DTLS 역할·지문을 미디어 형식과 독립적으로 읽는다. 로컬 작성기도 전송 속성과 후보를 공통으로 쓴다. 데이터 SDP의 SCTP 속성과 공개 조회, 거절 섹션 처리와 실제 인증 경로를 포함해 Java 6u45 회귀 시험 17건이 통과했다.

## P55-04-b3-c2-b 독립 VP8 SDP와 선택 UDP 경로

영상 제안·응답은 실제 후보 주소와 인증서 지문으로 VP8의 방향·페이로드와 RTCP 피드백을 협상한다. Java 6u45의 두 피어는 송신 전용 제안과 수신 전용 응답을 교환해 선택 UDP에서 보호 미디어와 역방향 인증 PLI를 전달했다. 거절한 영상 섹션은 ICE 검사를 시작하지 않았다. 상대 SSRC가 생략됐을 때 첫 인증 패킷으로 출처를 선택한다. 합성 패킷의 미디어·데이터 회귀를 포함해 20건이 통과했다. 묶음의 영상·데이터 동시 전송 및 공개 웹 객체와 실제 비디오 디코더의 수신 연결은 후속 범위다.

## P55-04-c1 선택 비디오 모듈의 실시간 VP8 복호

`WebmVideoProvider`는 기존 파일 재생과 별도로 완전한 VP8 프레임을 받을 수 있는 독립 복호기를 제공한다. 유실·오류 뒤 키 프레임을 기다리고, 숨은 화면은 참조로만 사용한다. 실시간 RGB 표시는 VP8 기본 BT.601 SDR 스튜디오 범위를 적용하며 WebM 파일은 원래 색상 속성을 사용한다. RTP에서 복원한 실제 화면 12개의 표시 크기와 독립 YUV 비교, 단절·닫힘, 기존 WebM Swing 재생·탐색을 포함해 Java 6u45 시험 28건이 통과했다.

## P55-04-c2 선택 UDP에서 수신한 실제 VP8 화면 복호

`RtcLiveVideo`의 미디어 스레드가 인증한 RTP에서 조립한 화면을 선택 비디오 모듈로 보내고 RGB 결과와 펼친 RTP 시각을 게시한다. 두 Java 6 피어는 실제 VP8 자료를 여러 RTP 조각으로 나눠 보호 UDP로 전송했다. 초기 키와 인터 화면, 순번 유실로 인한 PLI 이후의 복구 화면이 선택 비디오 모듈의 직접 복호 결과와 모든 RGB 픽셀에서 일치했다. RTP 시각이 넘겨도 미디어 시각이 이어졌으며 원격 종료 뒤 화면과 복호 문맥이 해제됐다. 선택 TLS·비디오 모듈을 함께 지정한 집중 시험 18건이 통과했다. Swing 렌더링과 웹 트랙은 이어지는 단위에서 검증한다.

## P55-04-c3-a1 Window의 MediaStream과 수신 트랙 상태

`MediaStream`은 독립적인 트랙 집합을 만들며 기존 스트림 또는 반복 가능한 트랙 열을 생성자에 받을 수 있다. 트랙을 복제하면 식별자와 종료를 독립 관리한다. Java 6u45의 실제 Window 렐름에서 중복 방지, 독립 배열, 수신 객체 검사, 반복자 오류 시 정리, 이벤트 없는 명시적 트랙 정지를 확인했다. 5건이 통과했다. [Media Capture and Streams §4](https://www.w3.org/TR/2026/CRD-mediacapture-streams-20261210/#stream-api) (2026-12-12 조회)

## P55-04-c3-a2 인증 피어에서 문서 MediaStreamTrack으로 이어지는 수명

문서는 선택 비디오 모듈로 생성한 수신 트랙을 피어별로 보유한다. 수신 스레드에서 생기는 프레임·종료 통지는 문서 작업으로 전달한다. 실제 선택 ICE 소켓에서 보호 VP8을 수신한 Java 6 문서에서 처음 표시를 기다리는 muted 상태, 신뢰 unmute, 원격 종료의 신뢰 ended와 복호 자원 해제를 확인했다. 실제 소켓과 문서 수명 시험 8건이 통과했다.

## P55-04-c3-b MediaStream을 Swing의 video.srcObject로 표시

`video.srcObject`는 MediaStream을 우선 선택하며 URL 리소스를 가져오지 않는다. 실시간 재생에서는 탐색·속도 변경을 무시하고, 일시정지 중 화면과 위치를 보존한다. null을 할당하면 URL 소스 선택과 기존 preload 속성으로 돌아간다. 선택 TLS·비디오 모듈을 사용하는 Java 6u45의 실제 Swing 컴포넌트에 인증된 VP8 스트림을 할당했고 EDT에서 그린 표본 RGB가 직접 복호와 일치했다. 파일 미디어 회귀를 포함해 28건이 통과했다. [MediaStream과 미디어 요소 §6](https://www.w3.org/TR/2026/CRD-mediacapture-streams-20261210/#mediastreams-in-media-elements) (2026-12-12 조회)

## P55-04-c3-c1 데스크톱 선택 비디오 빌드

`desktop-video` 프로필은 선택 비디오 모듈을 포함하는 별도 실행 JAR을 만든다. 콘텐츠 탭의 비디오 재생 설정은 기본 해제 상태이며 모듈이 있을 때 새 미디어 선택부터 기존·신규 탭과 팝업에 적용한다. Java 6u45에서 각 실행 JAR의 점검과 데스크톱 회귀 72건씩 통과했다. [선택 비디오 빌드와 설정](../../desktopapp/README.md#선택-비디오-빌드)

## P55-04-c3-c2-a 문서 작업의 영상 제안·응답

선택 실시간 비디오 공급자가 있으면 문서의 시그널링 작업이 수신 전용 영상 제안·응답을 생성한다. 영상 SDP의 피어 방향·전송 역할 오류는 이전 대기 설명을 유지한 채 거절한다. 확정 응답이 선택 ICE 경로를 시작하면 문서에 수신 MediaStream을 전달한다. Java 6u45에서 선택 TLS·비디오 모듈을 포함한 18건이 통과했다.

## P55-04-c3-c2-b 공개 피어 연결의 영상 수신

공개 `RTCPeerConnection`의 `createOffer({offerToReceiveVideo:true})`와 `createAnswer()`는 비디오 공급자가 활성인 경우 독립 VP8 수신 섹션을 협상한다. 로컬 SDP의 호스트 후보를 사용하고 DTLS 인증 이후의 VP8을 재생한다. `track` 이벤트에서 수신기·트랜시버·MediaStream을 읽을 수 있다. 실제 Java 6 Swing 문서가 공개 API로 제안을 생성하고 두 피어의 SDP를 교환한 뒤 `event.streams[0]`을 `video.srcObject`에 할당하는 시험에서 표본 RGB가 일치했다. 모듈 비활성·부재 경로도 따로 확인했다. 독립 브라우저, STUN/TURN 서버, Trickle ICE와 SCTP 데이터 채널은 이어지는 작업에서 검증한다. [WebRTC 1.0 §4 및 §5](https://www.w3.org/TR/2025/REC-webrtc-20250313/#peerconnection) (2026-12-12 조회)

## P55-03-b4-b1 이름으로 가린 후보의 피어 반사 주소 학습

상대 후보가 .local 이름으로만 제공되면 수신 소켓에서 협상한 자격 증명으로 검사한 첫 STUN Binding 요청의 실제 출발지를 학습한다. 그 주소에 일반 ICE 검사와 지명을 적용한다. Java 6u45에서 잘못된 키의 요청에 응답하거나 주소를 확정하지 않았으며, 이어진 정상 요청에서 실제 주소를 지명하는 등 11건이 통과했다. 독립 Chromium의 영상 전용 SDP도 이 경로에서 ICE·DTLS를 연결하고 보호 VP8을 전달했다. [ICE RFC 8445 §7.3.1.3](https://www.rfc-editor.org/rfc/rfc8445#section-7.3.1.3) (2026-12-12 조회)

## P55-04-c3-c2-c 독립 Chromium 송신 검증

Chromium 159.0.0.0의 캔버스에서 VP8 전용 영상 제안을 보내고 Java 6u45 Swing이 수신 전용 응답을 보냈다. 별도 루프백 포트를 사용한 두 실행에서 양쪽의 ICE·전체 연결이 `connected`가 됐고 JavaScript의 `videoWidth`·`videoHeight`가 96×70으로 보고됐다. 두 번째 실행은 EDT에서 브라우저를 PNG에 그려 빨강·파랑 영역과 노란 패턴이 192×140으로 표시된 것도 확인했다. 도구의 화면 캡처는 이 세션에서 빈 이미지를 생성해 EDT에서 직접 그리는 `--panel-shot`을 추가했다. 로그는 `build/p55-jre6/chrome-interop/swing-live.log`와 `swing-panel.log`, 표시 결과는 같은 디렉터리의 `vp8-chrome-panel.png`에 있다. 이 두 실행은 새 피어를 사용했다. 같은 피어의 ICE 재시작 후 수신 복구는 P55-03-b4-b2 및 P55-04에서 추적한다.

## P55-03-d SCTP와 DCEP

선택 UDP 경로의 DTLS 평문 데이터그램에 SCTP 패킷을 싣는다. 패킷 프레이밍과 CRC32C, 기본 청크의 의미, 연결 상태와 수신 창, DCEP 채널과 DOM 인터페이스 순서로 개발한다. 비디오 모듈 없이 양방향 데이터 채널을 확인하는 Java 6 및 Chromium 시험까지 추적한다. [SCTP RFC 9260](https://www.rfc-editor.org/rfc/rfc9260)(2022-06), [WebRTC Data Channels RFC 8831](https://www.rfc-editor.org/rfc/rfc8831), [DCEP RFC 8832](https://www.rfc-editor.org/rfc/rfc8832)(2021-01, 모두 2026-12-12 `tools/webfetch` 조회)

`SctpPacket`은 공통 헤더와 청크를 분리하고 수신 바이트를 바꾸지 않고 CRC를 검사한다. JDK 25의 `java.util.zip.CRC32C`로 만든 INIT과 COOKIE ECHO·DATA 번들의 체크섬과 생성 바이트를 대조했다. 같은 청크의 0이 아닌 패딩, 유효 CRC를 가진 잘못된 청크 길이, 수신 버퍼의 시작 위치 및 손상을 검사한 Java 6 시험 4건이 통과했다. [RFC 9260 §3, §6.8 및 부록 A](https://www.rfc-editor.org/rfc/rfc9260#section-3)

`SctpInit`은 INIT/INIT ACK의 고정 필드와 순서가 있는 TLV를 다룬다. 두 방식으로 표시된 끝 매개변수 패딩을 읽고 쿠키 TLV의 내용만 COOKIE ECHO로 보낸다. 유일한 상태 쿠키와 빈 COOKIE ACK, 잘린 TLV 및 범위 오류를 포함한 Java 6 시험 7건이 통과했다. 쿠키 발급·만료와 확인 응답 재전송은 SCTP 연결 상태에서 처리한다. [RFC 9260 §3.2.1, §3.3.2–3 및 §3.3.11–12](https://www.rfc-editor.org/rfc/rfc9260#section-3.2.1)

`SctpData`와 `SctpSack`은 음수로 표현될 수 있는 전송 비트를 부호 없는 TSN·스트림·식별자로 읽는다. DATA 조각의 시작·끝과 순서 옵션, SACK의 0 수신 윈도, 순번 랩을 넘는 간격과 중복 TSN의 전송 바이트를 확인했다. 빈 DATA, 길이·개수 불일치와 역전된 구간을 포함한 Java 6 집중 시험 10건이 통과했다. [RFC 9260 §3.3.1 및 §3.3.4](https://www.rfc-editor.org/rfc/rfc9260#section-3.3.1)

`SctpStateCookie`는 경로별 HMAC-SHA256 키로 양쪽 포트와 태그·초기 순번·협상값을 인증한다. 검증한 상태만 복원하고 새 연결의 만료 응답에 필요한 초과 시간을 반환한다. Java 6u45에서 쿠키 각 바이트의 변조, 다른 경로 키·포트·태그와 60초 만료 경계를 포함한 SCTP 12건이 통과했다. [RFC 9260 §5.1.3–5.1.5](https://www.rfc-editor.org/rfc/rfc9260#section-5.1.3), [SCTP over DTLS RFC 8261](https://www.rfc-editor.org/rfc/rfc8261)(2017-11, 2026-12-12 `tools/webfetch` 조회)

`SctpAssociation`은 프로토콜 소유자가 제공하는 단조 시각에서 INIT부터 COOKIE ACK까지 처리한다. 선택한 포트를 확인하고 수동 피어는 쿠키가 돌아올 때까지 연관을 확정하지 않는다. 두 피어의 동시 시작·패킷 유실·잘못된 태그·만료 쿠키 오류와 설정 재시도 한도를 포함한 Java 6 집중 시험 17건이 통과했다. DTLS 소유자 연결, 설정 이후 SCTP 데이터 전송과 기존 연관 재시작은 후속 항목에 남아 있다. [RFC 9260 §5.1–5.3](https://www.rfc-editor.org/rfc/rfc9260#section-5.1)

제어 데이터그램의 정상 종료는 SHUTDOWN, SHUTDOWN ACK, SHUTDOWN COMPLETE를 교환하며 마지막 확인 유실은 반사 태그로 복구한다. Java 6 시험 20건에서 동시 종료, 상대 ABORT 태그와 하위 전송 종료에서 재전송 해제를 확인했다. 미확인 DATA 처리 및 누적 확인의 갱신은 수신·송신 상태를 연결할 때 적용한다. [RFC 9260 §8.4–8.5, §9.2](https://www.rfc-editor.org/rfc/rfc9260#section-8.4)

`SctpReceiver`는 누적 TSN과 추가 수신 구간, 중복 순번을 관리한다. 누락 순번에서 허용 크기의 메시지를 재조립할 수 있도록 수신 용량을 남기고, 버퍼의 연속 DATA를 완성된 메시지로 내보낸다. TSN 랩 양쪽에서의 재정렬·중복, 제한에 따른 드롭과 재전송, 잘못된 조각을 포함한 Java 6 집중 시험 23건이 통과했다. 스트림별 전달과 부분 신뢰 확장은 별도 항목에서 추적한다. [RFC 9260 §6.2, §6.9](https://www.rfc-editor.org/rfc/rfc9260#section-6.2)

`SctpSender`는 1,100바이트 단위로 메시지를 분할하고 수신 윈도와 고정 초기 전송량을 적용한다. 선택 확인만 받은 조각을 보관하고 누적 확인이 도착하면 송신 버퍼를 해제한다. 순번 랩에서의 재전송·선택 확인 철회, 닫힌 윈도 진단과 타임아웃을 포함한 Java 6 시험 26건이 통과했다. 동적 혼잡 제어와 경로 MTU 탐색은 후속 단계의 범위다. [RFC 9260 §6.1–6.3](https://www.rfc-editor.org/rfc/rfc9260#section-6.1)

연관에 DATA와 SACK 송수신을 연결했다. 인증된 COOKIE ECHO의 첫 DATA를 조립하고 SACK을 COOKIE ACK 뒤에 묶는다. 두 연관의 손실 복구에서 중복 조각이 재전달되지 않았고 정상 종료 전에 양쪽의 미확인 DATA가 전달됐다. Java 6 집중 시험 29건이 통과했다. [RFC 9260 §5.1.5, §9.2](https://www.rfc-editor.org/rfc/rfc9260#section-5.1.5)

`DcepMessage`는 OPEN/ACK와 스트림 정책을 읽고 쓴다. 텍스트·바이너리 및 각 빈 메시지에 해당하는 PPID를 적용한다. Java 6의 UTF-8 디코더가 서로게이트 바이트열을 수락하는 사례는 재인코딩한 바이트를 대조해 차단했다. 멀티바이트 길이, 알 수 없는 유형, 유효 시간·재전송 횟수와 빈 메시지를 포함한 Java 6 집중 시험 32건이 통과했다. [RFC 8831 §6.6](https://www.rfc-editor.org/rfc/rfc8831#section-6.6), [RFC 8832 §5–6](https://www.rfc-editor.org/rfc/rfc8832#section-5)

`RtcDataTransport`는 DTLS가 연결된 뒤에만 SCTP를 시작한다. SDP의 포트 5000·5002와 4,096바이트 메시지 한도를 적용한 Java 6 피어에서 같은 선택 UDP 소켓의 인증한 DTLS 응용 데이터로 문자열 및 4,096바이트 바이너리 조각을 양방향 교환했다. 4,097바이트를 거부했고 DTLS 종료가 양쪽 SCTP 상태에 반영됐다. 비디오 JAR 없이 SCTP 33건이 통과했다. DCEP 개설과 문서 API는 후속 항목에 있다. [RFC 8261 §4, §6.1](https://www.rfc-editor.org/rfc/rfc8261#section-4), [RFC 8841 §5–6](https://www.rfc-editor.org/rfc/rfc8841#section-5)

`RtcDataChannels`는 선택 소켓의 SCTP 스트림에서 DCEP OPEN과 ACK를 처리한다. Java 6 피어가 양쪽에서 개설한 채널에 DTLS 서버 홀수·클라이언트 짝수 ID를 배정했고 외부 협상의 ID도 확인했다. 두 채널로 문자열·바이너리를 주고받고 경로 종료에서 닫힘 통지를 확인했다. 집중 시험은 34건 통과했다. 개별 닫힘과 부분 신뢰는 별도로 구현한다. [RFC 8832 §6](https://www.rfc-editor.org/rfc/rfc8832#section-6)

`SctpReconfig`에서 개별 및 전체 스트림의 송신 SSN 재설정 요청과 일반 재구성 응답을 읽고 쓴다. 요청·응답 묶음, 32비트 부호 없는 순번, 마지막 DATA TSN, 잘린 TLV와 패딩을 포함한 Java 6 시험 37건이 통과했다. 요청의 타이머 및 수신 윈도와의 조정은 다음 단위에 있다. [RFC 6525 §3.1, §4.1 및 §4.4](https://www.rfc-editor.org/rfc/rfc6525#section-3.1)(2012-02, 2026-12-12 조회)

`SctpStreamResets`는 송신 재설정 한 건을 추적하고 마지막 DATA 확인 순번을 넘기 전에는 상대 요청을 보류한다. 같은 요청은 바로 전의 응답을 재전송하고 통지를 중복하지 않는다. TSN·요청 순번 랩, 타이머가 적용된 재전송, 알 수 없는 스트림과 실패 응답을 포함한 Java 6 시험 39건이 통과했다. [RFC 6525 §5.1–5.2](https://www.rfc-editor.org/rfc/rfc6525#section-5.1)

RE-CONFIG 지원을 INIT과 인증 쿠키에 반영하고, 양쪽 스트림의 재설정 완료 후 개별 DCEP 채널을 닫는다. 실제 선택 DTLS 경로에서 4,096바이트 메시지를 먼저 전달한 뒤 채널을 닫고 같은 ID로 다시 열었다. 다른 채널은 열려 있었다. 버퍼 조회는 SCTP 최초 송신을 기다리는 응용 페이로드만 집계한다. Java 6 집중 시험 39건이 통과했다. [RFC 6525 §5](https://www.rfc-editor.org/rfc/rfc6525#section-5), [RFC 8831 §6.7](https://www.rfc-editor.org/rfc/rfc8831#section-6.7)

문서의 `RTCPeerConnection.createDataChannel`은 신뢰 채널을 만든다. 두 Java 6 피어에서 `negotiationneeded` 후 실제 제안·응답을 교환하고 `RTCDataChannelEvent`와 `MessageEvent`의 브랜드 및 신뢰 상태를 검사했다. 한글 문자열, 슬라이스한 `Uint8Array`, `Blob` 및 `bufferedamountlow`를 확인했다. 문서에서 한 채널을 닫은 뒤 양쪽 피어는 계속 연결됐다. 공개 채널·시그널링과 영상 경로 회귀를 합한 시험 11건이 통과했다. 부분 신뢰 옵션과 브라우저 간 데이터 채널은 후속 항목이다. [WebRTC 권고안의 데이터 API](https://www.w3.org/TR/2025/REC-webrtc-20250313/#peer-to-peer-data-api)

Chromium 159.0.0.0의 제안과 Java 6u45 Swing의 응답으로 스트림 1의 DCEP 채널을 열었다. Chromium이 보낸 한글 문자열과 3바이트 이진값을 Swing에서 확인해 변환한 응답을 돌려보냈다. Chromium이 응답을 모두 확인한 뒤 채널을 닫았고 피어 연결을 유지한 상태에서 양쪽 닫힘과 Swing의 저장소 상태를 검사했다. 비디오 모듈을 뺀 브라우저 클래스패스와 TLS 모듈로 실행했다. 로그는 `build/p55-jre6/chrome-interop/swing-data-02.log`에 있다. 독립 피어의 부분 신뢰 및 유실·재정렬은 P55-03-d4-b에서 추적한다.

P55-03-d3-c2에서는 `maxPacketLifeTime`과 `maxRetransmits`를 DCEP OPEN에 연결했다. Java 6u45 피어 양쪽에서 순차 수명 채널과 비순차 재전송 0회 채널을 열었으며, 원격 옵션 조회, 바이너리 전송과 문자열 응답, 스트림 닫힘을 확인했다. 전송은 DCEP의 최대 32비트 매개변수를 사용하고 공개 읽기 속성은 unsigned short 범위로 표시한다. WebRTC 집중 회귀 70건이 통과했다. [WebRTC 데이터 채널 옵션](https://www.w3.org/TR/2025/REC-webrtc-20250313/#rtcdatachannelinit) · [DCEP](https://www.rfc-editor.org/rfc/rfc8832#section-5.1)

P55-03-d4-b1에서 Chromium 159.0.0.0과 Java 6u45 Swing이 비순차 재전송 0회 및 순차 수명 4000 ms 채널을 서로 개설했다. 양방향 데이터와 닫힘을 확인했고, 시험 SDP에서 알린 크기 8192바이트와 12288바이트를 한 바이트씩 초과하자 양쪽 송신에서 TypeError가 발생했다. 비디오 모듈을 제외한 클래스패스를 사용했다. 로그는 `build/p55-partial-chromium.log`에 있다.

P55-03-d4-b2는 같은 피어를 동일 호스트 UDP 릴레이로 연결했다. 릴레이가 재전송 0회 메시지를 유실시키고, 순차 데이터 두 개를 역순으로 전달한 뒤 세 번째 데이터의 첫 전송을 버렸다. Chromium이 포기된 메시지를 받지 않았고, 다른 채널에서 역순 전송과 재시도 뒤 세 메시지를 원래 순서로 받았다. 두 채널 닫힘 후 Swing의 성공 상태와 도구 종료 코드 0을 확인했다. 로그는 `build/p55-loss-chromium-02.log`에 있다.

## P55-03-b4-b2-a 선택 쌍의 동의 갱신

`IceConsent`가 지명한 주소에 4~6초마다 새 인증 Binding을 보내고 최대 12초 동안 해당 트랜잭션 응답을 기다린다. 인증 성공 응답으로 30초의 전송 동의를 갱신하고 만료·인증 403 이후에는 같은 경로의 응용 및 DTLS 송신을 중단한다. 가짜 키·잘못된 트랜잭션·순서가 뒤바뀐 응답과 만료를 포함한 Java 6 집중 시험 17건이 통과했다. 독립 Chromium과 데이터 채널을 닫은 시점부터 33초 뒤에도 연결이 유지되는 것을 Swing 페이지에서 확인했다. [RFC 7675 §5](https://www.rfc-editor.org/rfc/rfc7675#section-5)(2015-10, 2026-12-12 조회)

두 에이전트가 같은 ICE 역할로 시작하면 인증한 상대 타이 브레이커를 부호 없이 비교한다. 인증 487은 활성 트랜잭션에 해당할 때 역할·타이 브레이커를 바꾸고 새 검사로 이어진다. 실제 IPv4에서 두 제어 또는 두 피제어의 충돌 후 지명에 성공했다. 기존 ICE와 DTLS를 포함한 Java 6 시험 20건이 통과했다. [RFC 8445 §7.2.5.1, §7.3.1.1](https://www.rfc-editor.org/rfc/rfc8445#section-7.3.1.1)(2026-12-12 조회)

`IceHostChecklist`는 첫 UDP 컴포넌트와 호스트 주소 패밀리에 맞춰 원격 후보를 걸러내고 쌍 우선순위를 계산한다. 중복 끝점은 높은 우선순위만 남기고 상위 100개를 유지한다. 비공개 호스트 이름의 학습 허용 여부는 숫자 후보 목록과 함께 보존한다. Java 6에서 IPv4·IPv6, 후보 중복·우선순위와 선택 DTLS를 포함한 시험 9건이 통과했다. 검사 스레드에서 여러 쌍을 처리하는 기능은 다음 단위다. [RFC 8445 §6.1.2.3](https://www.rfc-editor.org/rfc/rfc8445#section-6.1.2.3)

단일 로컬 소켓의 여러 원격 호스트 쌍에 독립 검사와 정규 지명을 적용한다. 먼저 응답한 낮은 후보를 확인한 뒤에도 높은 후보를 기다리며, 해당 후보의 검사 기한이 끝나면 다음 유효 후보를 지명할 수 있다. 가장 높은 SDP 후보가 응답하지 않은 경우 다음 UDP 후보로 DTLS 응용 데이터를 보냈다. 검증한 소켓에만 보호 데이터를 보내며 Java 6 집중 시험 17건이 통과했다. [RFC 8445 §7.2, §8.1](https://www.rfc-editor.org/rfc/rfc8445#section-7.2)

호스트 전송 객체가 새 ICE 세대를 준비하면 기존 후보 소켓과 독립된 포트, 사용자 이름 조각과 비밀번호를 배정한다. SDP 원점 ID와 선택 경로의 ICE 역할을 보존하며 현재 지원하는 경로에서는 새 DTLS 문맥을 만든다. 원격 SDP에서 비밀번호와 사용자 이름 조각 모두 교체되어야 재시작으로 인식한다. Java 6 집중 시험 18건이 통과했다. [RFC 8445 §9](https://www.rfc-editor.org/rfc/rfc8445#section-9)

문서 작업의 재시작 제안 또는 원격 재시작 응답은 임시 전송에 연결된다. 롤백에서 임시 포트만 반환하고 새 쌍이 연결될 때까지 이전 쌍으로 응용 데이터를 처리할 수 있다. 두 문서의 실제 UDP 소켓에서 롤백·재시도·전환을 검증했고 시그널링 및 공개 채널 시험 11건이 통과했다. [RFC 8445 §9](https://www.rfc-editor.org/rfc/rfc8445#section-9), [RFC 8842 §3.1](https://www.rfc-editor.org/rfc/rfc8842#section-3.1)(2021-01, 2026-12-13 조회)

공개 `restartIce()`와 `createOffer({iceRestart:true})`를 Java 6 피어에서 검증했다. 새 ICE/DTLS 경로가 인증되면 이전 DTLS 연관과 채널을 종료하고 새 채널이 데이터를 전송할 수 있다. 같은 Swing 영상 요소는 새 `track`을 받아 재설정 후의 VP8 키 화면을 그렸다. 새 키 화면의 참조 픽셀과 EDT 결과가 일치했으며 공개·시그널링 시험 13건 및 실제 VP8 집중 시험 2건이 통과했다. [WebRTC 권고안의 restartIce](https://www.w3.org/TR/2025/REC-webrtc-20250313/#dom-rtcpeerconnection-restartice)

2026-12-16 정정: 위 기록의 새 `track` 기대는 현재 수신기·트랜시버의 트랙 유지 동작에 맞지 않는 오래된 시험이었다. [WebRTC 2025 권고안 RTP Media API](https://www.w3.org/TR/2025/REC-webrtc-20250313/#rtp-media-api)(2026-12-16 조회)는 수신기의 단일 트랙과 여러 출처 연결을 설명한다. Linux Java 6에서 새 ICE 후보가 선택된 후 동일한 `live` 수신 트랙을 통해 새 VP8 키 화면을 같은 Swing 요소에 그리는 것으로 시험을 정정했으며, 선택 TLS 포함 관련 2건이 Java 6u24와 OpenJDK 6u38 각각 통과했다. 상세는 [Linux 검증 기록](linux-verification.md)을 참조한다.

## P55-03-b4-c3a UDP TURN 서버 URI

`TurnServer`는 `turn:`의 호스트·포트와 전송 질의를 분리하고 DNS 조회를 수집 작업까지 미룬다. 기본 UDP 포트 3478, 숫자 IPv6 및 `?transport=udp`를 검증했다. TCP, `turns:`와 확장 전송은 미지원 오류로 보고한다. Java 6u45 집중 시험 3건이 통과했다. [RFC 7065 §3](https://www.rfc-editor.org/rfc/rfc7065#section-3) (2013-11, 2026-12-13 `tools/webfetch` 조회)

## P55-03-b4-c3b 공개 UDP TURN 구성

공개 피어에서 설정 순서로 서버를 시도해 첫 인증 TURN 할당을 SDP에 포함한다. 릴레이 전용 정책은 직접 후보·관련 주소를 공개하지 않으며 피어 패킷을 TURN으로만 송수신한다. Java 6에서 로컬 서버 두 개의 인증 대체와 두 문서 피어의 데이터 채널, 재시작 제안의 새 할당과 닫힘을 검증했다. [WebRTC 1.0 §4.2.2–4.2.3](https://www.w3.org/TR/2025/REC-webrtc-20250313/#rtciceserver-dictionary), [TURN RFC 8656](https://www.rfc-editor.org/rfc/rfc8656)

## P55-05-c1 공개 G.711 오디오

캡처 권한이 있는 문서가 `addTrack`을 호출하면 첫 협상에서 8000 Hz 모노 PCMU·PCMA를 제안할 수 있다. 원격 오디오는 `RTCTrackEvent`로 전달되며 `audio.srcObject`에 연결할 수 있다. Chromium 159.0.0.0은 Swing의 합성 740 Hz를 검출했고 Swing의 합성 출력은 Chromium의 440 Hz를 검출했다. 오디오 단독 PCMU와 BUNDLE PCMU·PCMA를 시험했다. 양쪽 피어와 Swing 로컬 트랙의 닫힘을 확인했다. 이 시험은 물리 장치를 열지 않는다. [RFC 3551 §4.5.14](https://www.rfc-editor.org/rfc/rfc3551#section-4.5.14), [RFC 7874 §3](https://www.rfc-editor.org/rfc/rfc7874#section-3)

## P55-05-c2 공개 VP8 영상

선택 모듈에 순수 Java 키 프레임 VP8 인코더를 추가했다. `MediaCaptureProvider`에서 받은 RGB를 4×4 블록 DC 성분과 4:2:0 색차로 보내므로 블록 내부의 세부 무늬는 보존되지 않는다. 독립 FFmpeg가 19×21 시험 화면의 색상을 복호했다. Chromium 159.0.0.0은 Swing이 보낸 192×128의 빨강·녹색과 트랙 비활성화 후 검정을 복호했다. Swing은 Chromium Canvas의 파란 화면을 그렸고 피어 및 로컬 트랙은 각각 닫혔다. RFC 7741의 PictureID와 90kHz 타임스탬프를 사용한다. [RFC 6386](https://www.rfc-editor.org/rfc/rfc6386), [RFC 7741](https://www.rfc-editor.org/rfc/rfc7741)

## P55-05-c3 필수 코덱과 복수 섹션

| 구성 | Java 6 Swing과 Chromium 159.0.0.0 검증 | 지원 경계 |
| --- | --- | --- |
| PCMU·PCMA | 양쪽에서 440·740 Hz 검출. PCMU는 Chromium과 Swing이 각각 제안한 BUNDLE에, PCMA는 Chromium이 PCMA만 제안한 BUNDLE에 적용했다. | 8000 Hz 모노 G.711. RFC 7874 §3의 Opus RTP, G.711의 CN 수신 및 `telephone-event` 협상은 미지원이다. 파일 Opus 복호 경로는 별도로 제공한다. |
| VP8 및 H.264 | 선택 모듈을 사용한 VP8 영상 왕복. Chromium은 Swing의 키 프레임을 복호했고 Swing은 Chromium의 VP8을 표시했다. | 송신은 4×4 DC 키 프레임이다. RFC 7742 §5는 VP8과 H.264 Constrained Baseline을 함께 요구한다. 현재 프로젝트가 허용한 영상 코덱은 AV1·VP9·VP8이며 실시간 경로에는 VP8을 사용한다. |
| BUNDLE과 MSID | 한 UDP·DTLS 연결에서 G.711과 VP8을 동시에 교환하고 동일 MSID의 트랙을 한 `MediaStream`과 영상 요소에서 재생했다. | 오디오 하나·영상 하나 및 서로 다른 RTP 페이로드 유형에 한한다. 별도 ICE 전송 여러 개, RTP MID 기반 중복 페이로드·다중 트랙 및 같은 연관의 SCTP 혼용은 미지원이다. |
| 장치와 브라우저 API | 호스트 합성 입력의 권한, 폐기, 양방향 전송 및 닫힘을 확인했다. | `getUserMedia`는 기본 또는 호스트 공급 입력을 연다. 장치 선택·고급 제약과 Web Audio의 `createMediaStream*`는 미지원이다. |

Chromium이 BUNDLE 응답의 비태그 섹션에 ICE 값을 반복하고 DTLS 설정을 생략하는 응답을 검증했다. 태그의 설정과 인증서를 함께 사용한다. Chromium 159가 두 G.711 코덱을 제안받은 뒤 PCMA만으로 응답했더라도 시험 구성에 따라 PCMU RTP를 송신했다. RFC 3264 §6.1에 따라 응답에 없는 페이로드는 거절한다. PCMA의 성공 검증에는 Chromium의 PCMA 단독 제안을 사용했다. [RFC 3264 §6.1](https://www.rfc-editor.org/rfc/rfc3264#section-6.1), [RFC 7874 §3](https://www.rfc-editor.org/rfc/rfc7874#section-3), [RFC 7742 §5](https://www.rfc-editor.org/rfc/rfc7742#section-5), [RFC 8830](https://www.rfc-editor.org/rfc/rfc8830), [RFC 9143](https://www.rfc-editor.org/rfc/rfc9143)

## P55-05-b2 실제 입력 장치

현재 Windows 세션에는 원격 오디오 끝점만 있다. JRE 6u45에서 48·44.1·16·8 kHz의 16비트 모노 `TargetDataLine` 지원 질의가 모두 `false`였고, 제품 기본 공급자를 직접 호출한 `uicheck.MicrophoneProbe`는 마이크 부재의 종료 코드 2를 반환했다. 합성 영상 공급자는 Chromium 왕복에서 확인했다. Java 6 공개 API는 카메라 입력을 제공하지 않아 응용 프로그램이 영상 공급자를 지정한다. 실제 마이크의 읽기와 닫힘은 Java Sound가 노출하는 입력을 연결한 세션에서 확인해야 한다. 시험은 표본을 일시 버퍼에서 읽고 지우며 형식과 프레임 수만 기록한다. [시험 실행 방법](../../tools/uicheck/README.md)

2026-12-13 사용자 요청으로 실제 사운드 장치를 사용하는 검증을 보류했다. 2026-12-16 사용자 지시에 따라 현재 환경에서는 실제 마이크 읽기와 해제 검증을 생략한다. 결과는 미검증 상태로 기록한다.
