# uicheck (AI용 문서)

## 목적

실제 Swing 창(`JFrame` + `JScrollPane` + `SwingWebPanel`)을 화면에 띄우고, 명령행에 적은 단계를 차례로 실행하면서 `java.awt.Robot` 으로 **실제 화면의 스크린샷**을 저장하는 개발 보조 도구이다.
화면 밖(오프스크린) 시험이 닿지 못하는 층(무거운 창, 플랫폼 글꼴, 실제 스크롤 막대, OS 마우스 입력)을 확인해 `docs/PROGRESS.md` P22-10 의 "자동 검증과 실제 확인의 구분"과
P09-08-b-2 같은 항목의 근거를 만든다. 제품 코드가 아니며 제품 JAR/시험은 이 도구에 의존하지 않는다(이 도구가 제품 클래스를 쓴다).
도구 출력(스크린샷)은 보조 자료이며 제품 기능 시험을 대신하지 않는다. 스크린샷은 AI 가 이미지로 직접 읽어(`Read` 도구) 눈으로 확인한다.

## 빌드와 실행

- 먼저 제품을 `./build.sh` 또는 `build.bat`로 빌드한다. 기본 제품 클래스패스는 `browser/target/swingwebpanel.jar`이다.
  `SWP_CLASSES`에 저장소 루트 기준의 다른 JAR 또는 클래스 디렉터리를 지정할 수 있다.
- 빌드: `tools/uicheck/build.sh` 또는 `tools\uicheck\build.bat` (JDK 6, `JAVA6_HOME`, 못 찾으면 종료 코드 1, 제품 클래스가 없으면 2)
- 실행: `tools/uicheck/run.sh [옵션] [단계...]` 또는 `tools\uicheck\run.bat ...` — 저장소 루트를 기준으로 실행한다. 클래스패스에 제품 JAR, `examples/target/classes`와 `examples/src/main/resources`를 둔다
  (그래서 `classpath://org/duckdns/hjow/swingwebpanel/examples/pages/index.html` 같은 예제 페이지를 열 수 있다).

## 인수

`--out DIR`(필수, 스크린샷 디렉터리), `--size WxH`(내용 크기, 기본 800x600), `--realmouse`(클릭에 Robot 으로 실제 OS 마우스를 쓴다; 끝나면 포인터를 원래 위치로 되돌린다.
기본은 AWT 이벤트 큐에 마우스 이벤트를 넣어 사용자의 실제 포인터를 건드리지 않는다), 그리고 단계(앞에서부터 차례로):

| 단계 | 동작 |
| --- | --- |
| `--url U` | `setPage(U)` 를 부르고 진행률이 100 으로 400 ms 머물 때까지 기다린다(최대 30 초) |
| `--shot NAME` | 창의 스크린샷을 `DIR/NAME.png` 로 저장하고 `[shot] 경로 크기 page=... progress=... status=...` 를 출력한다 |
| `--panel-shot NAME` | EDT에서 브라우저 컴포넌트를 PNG에 직접 그려 `DIR/NAME.png`와 `[panel-shot]` 결과를 남긴다. 화면 캡처가 제한된 데스크톱에서 렌더링을 확인할 때 사용한다 |
| `--scroll Y` | 세로 스크롤 막대를 `Y` 로 옮긴다 |
| `--click X Y` | 보이는 영역(viewport) 기준 좌표를 클릭한다(눌림/뗌/클릭) 뒤 이동이 끝나기를 기다린다 |
| `--back`, `--forward`, `--refresh` | 같은 이름의 `SwingWebPanel` 메서드를 부르고 기다린다 |
| `--wait MS` | 쉰다 |
| `--expect-title TEXT` | 수신 원문에 `<title>` 과 `TEXT` 가 있는지 확인한다(없으면 실패 계수 증가) |
| `--example NAME` | `org.duckdns.hjow.swingwebpanel.examples.NAME` 의 `main`을 실행해 그 창을 쓴다. 점이 든 이름은 완전한 클래스 이름으로 본다(예: `org.duckdns.hjow.swingwebpanel.desktopapp.Main`. 이때 `SWP_CLASSES=desktopapp/target/swingwebpanel-desktopapp.jar` 로 실행하고 `UICHECK_JVM_OPTS=-Dswingwebpanel.desktopapp.home=<build 아래 폴더>` 로 사용자 데이터를 돌린다). 예제 클래스는 Maven이 `examples/target/classes`에 컴파일한다. |
| `--press TEXT` | 열려 있는 모든 창(팝업 대화상자 포함)에서 단추(글이 `TEXT` 인 `AbstractButton`)를 `doClick()` 으로 누르고 기다린다(예: `--press "<"`) |
| `--usepanel` | 지금 창에 보이는 브라우저 패널을 이어지는 단계의 패널로 쓴다(탭을 바꾼 데스크톱 앱에서 활성 탭의 패널을 고른다) |
| `--printpdf FILE` | 패널의 페이지를 `createPrintout` 으로 배치해 **이름에 PDF 가 든 인쇄 서비스**(예: Microsoft Print to PDF)로만, 대상 파일을 지정해 대화 상자 없이 인쇄하고 `[printpdf] service= pages= file= size=` 를 출력한다. 그런 서비스가 없으면 아무것도 인쇄하지 않고 실패한다. 종이에 인쇄하는 프린터는 고르지 않는다 |
| `--pdf-fixture FILE` | 크기가 다른 빨간색·파란색 두 쪽의 간단한 PDF를 새 파일에 만든다. 이미 존재하면 덮어쓰지 않고 실패한다 |
| `--pdf-standard-fixture FILE` | Letter·A4 두 쪽의 같은 시험 PDF를 새 파일에 만든다. 이미 존재하면 실패한다 |
| `--pdf-printer-info` | 인쇄하지 않고 PDF 프린터의 표준 용지 지원, `validatePage` 결과 및 공개 용지 목록에서 가장 가까운 크기와 PostScript 입력·JRE 스트림 출력 형식을 출력한다 |
| `--print-pdf-document FILE` | 현재 표시된 PDF를 `SwingWebPanel.printPdf`로 PDF 이름의 인쇄 서비스에만 대화 상자 없이 보낸다. 새 출력 파일에 PDF 끝 표식이 나타나기를 최대 60초 기다리고, 없으면 실패한다. 기존 파일은 덮어쓰지 않는다 |
| `--print-pdf-custom FILE` | 위 인쇄와 같지만 공개 `MediaSizeName`을 확장해 등록한 180×240포인트 사용자 정의 용지를 속성으로 요청한다. 서비스의 해당 속성 지원 여부를 함께 출력한다. 한 인쇄 작업 전체에 적용되는 속성이다 |
| `--print-pdf-postscript FILE` | 표시 중인 PDF를 JRE의 공개 `PAGEABLE` PostScript 스트림 인쇄 서비스로 보낸다. 새 PostScript 파일의 끝 표식이 기록된 뒤 `[print-pdf-postscript]` 로그와 바이트 수를 출력한다 |
| `--pdf-module` | 선택 PDF 모듈을 포함한 클래스패스에서 현재 패널의 PDF 표시를 켠다 |
| `--microphone-info` | Java Sound 기본 캡처의 48/44.1/16/8 kHz PCM 입력 지원 여부를 `[microphone-info]`로 출력한다. 장치는 열지 않는다 |
| `uicheck.MicrophoneProbe` | 도구·브라우저·엔진 클래스패스에서 명시적으로 호출하면 제품과 동일한 기본 Java Sound 마이크를 열어 약 40ms 모노 PCM 읽기와 닫힘을 시험한다. 출력은 레이트·표본 수·닫힘 상태다. 음성은 저장하거나 내보내지 않는다. 명령의 결과는 성공 0, 지원 입력 없음 2, 그 외 실패 1이다. JRE 6u45에서 입력 없음 2를 확인했다 |
| `--closedialogs` | 이 프로그램의 보이는 모든 대화 상자(`java.awt.Dialog`)를 실제 입력 없이 `dispose()` 하고 `[closedialogs] 수` 를 출력한다. 창을 닫으려고 `alt+F4` 를 보내지 않는다(활성 창이 다른 프로그램이면 그 프로그램을 닫는다) |
| `--window NAME` | `--example` 와 같지만 브라우저 패널이 없는 예제(예: `DownloadPopupExample`)의 첫 보이는 JFrame 을 창으로 쓴다 |
| `--dialogshot NAME` | 보이는 첫 JDialog(예: 다운로드 팝업)의 내용 영역을 `DIR/NAME.png` 로 저장한다(최대 10 초 기다림) |
| `--dialogclick X Y` | 보이는 대화 상자의 내용 영역 좌표를 실제 마우스로 누른다 |
| `--menu MENU ITEM` | 현재 창의 메뉴 이름과 직속 항목 이름을 찾아 실행한다. 모달 창이 열려도 이어지는 단계를 실행할 수 있다 |
| `--choose-file PATH` | 현재 보이는 Swing 파일 선택기에서 지정한 파일을 선택하고 승인한다 |
| `--file-read-limits FILE_BYTES DROP_BYTES` | 현재 패널의 파일당·드롭 합계 한도를 바이트 단위로 바꾼다 |
| `--wheel N` | Robot 으로 **실제 OS 마우스 휠**을 `N` 칸(양수 = 아래) 돌리고 `[wheel] notches=N scroll 전 -> 후` 를 출력한다(포인터는 되돌린다) |
| `--dispose` | 창을 폐기한다. 브라우저 패널이 있으면 함께 폐기한다 |
| `--serve` | 내장 HTTP/1.0 서버(`EchoServer`, 127.0.0.1 의 빈 포트)를 켜고 `[serve] 주소` 를 출력한다. `tools/uicheck/pages/*.html` 을 내주고, `/echo...` 는 요청(메서드, 대상, Content-Type, UTF-8 본문)을 `[echo]` 줄로 출력하며 같은 내용을 페이지로 돌려주고, `/download?name=&size=&unknown=1&slow=1&fail=1` 은 첨부 파일(한글 `filename*`, 길이 없음, 약 4초, 절반 뒤 끊김)을 돌려준다. 이후 `--url` 값의 `{base}` 가 서버 주소로 바뀐다 |
| `--video-module` | 현재 SwingWebPanel에서 선택 비디오 모듈을 켠다. `SWP_CLASSES`에 선택 모듈까지 포함한 앱 JAR을 지정한다 |
| (서버 경로) `/rtc-receiver.html`, `/rtc-sender.html` | Java 6 Swing 수신자와 별도 Chromium 송신자가 합성 캔버스의 VP8을 교환한다. `/rtc-bus/`는 임시 SDP와 상태만 루프백 안에서 중계하며 `[rtc]`는 연결과 첫 표시 상태를 기록한다. 성공하면 수신 페이지의 `sessionStorage` 키 `rtc.receiver`가 `96x70`이 된다 |
| (서버 경로) `/rtc-data-swing.html`, `/rtc-data-native.html` | 현재 Java 6 브라우저 합본과 TLS 모듈로 Swing 피어를 띄운다. 같은 포트의 Chromium 피어에서 한글·3바이트 메시지를 왕복한다. 양쪽이 연결을 유지한 채 채널을 닫으면 Swing의 `sessionStorage` 키 `rtc.data`가 `exchanged-and-closed`가 된다 |
| `uicheck.RtcAudioFixture SECONDS` | 브라우저·엔진·TLS와 도구 클래스를 클래스패스에 넣고 저장소 루트에서 실행한다. `[serve]`의 `/rtc-audio-native.html`을 Chromium에서 열고 `Start audio loopback`을 누른다. Swing 740 Hz와 Chromium 440 Hz 검출 및 양쪽 닫힘을 확인하면 `[rtc-audio]` 성공 줄과 종료 코드 0을 반환한다. 시간 초과·실패는 예외 및 종료 코드 1이다. JRE 6u45와 Chromium 159에서 확인했다. 물리 마이크와 출력 장치는 열지 않는다 |
| `uicheck.Vp8EncoderFixture OUTPUT.ivf` | 도구·브라우저·선택 비디오 모듈을 클래스패스에 추가한다. 새 경로에 19×21 RGB 원본의 키 프레임을 IVF로 쓴다. 정상 종료 코드는 0이며 기존 경로·입력 오류는 1이다. JRE 6u45로 생성하고 FFmpeg N-125875로 치수와 색을 확인했다 |
| `uicheck.RtcVideoFixture SECONDS [bundle\|bundle-offer\|bundle-pcma]` | 도구·브라우저·엔진·선택 비디오·TLS 클래스패스에서 시작한다. `[rtc-video] open`의 주소를 Chromium에서 열고 `Start video loopback`을 누른다. 양쪽 픽셀, 비활성 검정 화면과 닫힘을 확인하면 `[rtc-video]` 성공 줄과 종료 코드 0이다. `bundle`은 Chromium PCMU 제안, `bundle-offer`는 Swing 제안과 Chromium PCMU 응답, `bundle-pcma`는 Chromium PCMA 제안이다. 세 모드는 한 피어의 두 트랙 및 440·740 Hz 검출을 확인한다. 시간 초과·실패는 1이다. JRE 6u45와 Chromium 159에서 수행했고 물리 장치를 열지 않는다 |
| (서버 경로) 두 데이터 채널 페이지의 `?trickle` | SDP에서 초기 후보·완료를 제거하고 고정된 `/rtc-bus/offer-candidates`와 `/rtc-bus/answer-candidates` 슬롯에 후보 사전과 완료를 별도 전송한다. 같은 왕복 확인이 끝나면 `rtc.data.trickle`이 `exchanged-and-closed`가 된다 |
| (서버 경로) 두 데이터 채널 페이지의 `?trickle-restart` | 첫 데이터 채널의 닫힘 뒤 Chromium에서 ICE 재시작을 시작한다. `-restart` SDP·후보 슬롯으로 새 사용자 이름 조각 및 후보를 교환한다. 새 연결과 이전 세대 후보 거부가 모두 확인되면 `rtc.data.restart`가 `connected-and-stale-rejected`가 된다 |
| (서버 경로) 두 데이터 채널 페이지의 `?partial` | Chromium 재전송 0회와 Swing 4000 ms 수명 채널, 각 SDP의 8192/12288바이트 원격 한도에 따른 송신 예외, 채널 닫힘을 확인한다. 성공한 Swing의 `rtc.data.partial`은 `both-policies-and-limits`다 |
| `--serve-rtc-loss LOCAL_IPV4`와 두 데이터 채널 페이지의 `?partial-loss` | 루프백 HTTP와 지정한 동일 호스트 IPv4의 UDP 릴레이를 연다. 두 시험 피어의 SDP 후보를 각각 릴레이 포트로 바꾼다. Swing의 재전송 0회 첫 패킷을 버리고 수명 채널의 두 패킷을 역순으로 전달한 뒤 세 번째의 첫 전송을 버린다. 성공한 Swing의 `rtc.data.loss`는 `reordered-and-retried`다. 실제 패킷 처리 순서는 `[rtc-route]`에 기록한다 |
| (서버 경로) Swing의 `?trickle&turn=IPv4:PORT` | 로컬 시험 TURN 서버의 자격 증명을 사용한다. 릴레이 후보로만 왕복한 뒤 `rtc.data.relay`가 `exchanged-and-closed`가 되고 할당을 닫는다. Chromium의 선택 `test-host=IPv4`는 같은 호스트의 알려진 주소를 mDNS 후보 대신 로컬 시그널링 슬롯에 기록한다 |
| `--key SPEC` | Robot 으로 **실제 OS 키**를 누른다(`TAB`, `shift+TAB`, `ctrl+C`, `BACK_SPACE*2` 등; 이름은 `KeyEvent.VK_` 뒤). 키는 포커스를 가진 창(파일 선택기 등 대화상자 포함)으로 간다. **보호 장치**: 이 프로그램(JVM)의 창이 데스크톱의 활성 창일 때만 키를 보낸다. 아니면 창을 앞으로 가져오고, 그래도 아니면 제목 줄을 실제로 한 번 누른 뒤 다시 확인하며, 끝내 활성이 아니면 키를 **보내지 않고** `[SKIPPED] ... the keys were NOT sent` 를 출력하고 실패 계수를 올린다. 출력 `[key] SPEC  (active window: 제목)` 로 키를 받은 창을 확인한다. `--type` 도 같다 |
| `--type TEXT` | ASCII 글을 실제 키로 친다(미국/한국 자판 배열). 글 안의 `{base}` 는 `--serve` 의 서버 주소로 바뀐다. 입력기가 한글 모드이면 **Windows 한국어 입력기가 조합**한다(`gksrmf` → 한글) |
| `--hangul on\|off` | 포커스 소유자의 `InputContext` 를 한국어로 고르고 `setCharacterSubsets(HANGUL_SYLLABLES 또는 BASIC_LATIN)` 로 한글/영문 모드를 바꾼다(한/영 키 대신: JDK 6 Robot 은 `VK_KANA` 를 `Invalid key code` 로 거부). 페이지 패널(contenteditable)에서는 `off` 가 듣지 않았다(아래 제약) |
| `--realclick X Y` | `--realmouse` 없이도 그 클릭만 실제 마우스로 한다. `--window`의 좌표는 창 루트 패널 기준이다 |
| `--mousedown X Y`, `--mouseup` | 실제 왼쪽 단추를 누른 채 두었다가 뗀다(`:active` 확인) |
| `--hover X Y` | 실제 포인터를 보이는 영역의 점에 올려 둔다(호버 스타일, 링크 진입) |
| `--drag X1 Y1 X2 Y2` | 실제 왼쪽 단추로 12 단계에 걸쳐 끈다(텍스트 선택) |
| `--drop-file FILE X Y` | 보조 창의 AWT 파일 목록을 실제 마우스로 보이는 영역의 좌표에 놓는다. 네이티브 복사 성공을 확인하고 `[drop-file]`을 출력한다. 페이지가 파일을 받았는지는 `--expect-storage` 등으로 확인한다 |
| `--clickbutton PREFIX` | 보이는 모든 창에서 글이 `PREFIX` 로 시작하는 단추를 찾아(최대 10초) 실제 마우스로 누른다(예: `Save as`, `예`, `Close`) |
| `--log` | 패널의 sessionStorage/localStorage 항목을 `[storage]` 로 출력한다(확인용 페이지가 이벤트 기록을 남긴다) |
| `--expect-storage KEY VALUE` | 저장소 항목 값을 확인한다(다르면 실패 계수 증가) |
| `--hyperlinks` | 출력하는 `HyperlinkListener` 를 등록한다(`[hyperlink] TYPE url= desc= edt=`) |
| `--clipboard` | 시스템 클립보드의 형식, 글, HTML 을 출력한다 |
| `--focusinfo` | 포커스 소유자 컴포넌트 클래스를 출력한다 |
| `--expect-file PATH` | 파일이 있고 비어 있지 않은지 확인하고 크기와 첫 26 바이트를 출력한다 |
| (서버 경로) `/tone.wav?sec=&hz=&amp=` | `--serve` 의 서버가 22050 Hz 16비트 모노 사인파 WAV 를 만든다(오디오 장치 확인용; `pages/audio.html`, `audio2.html`) |
| (서버 경로) `/upload-check` | multipart POST의 선언된 본문을 고정 버퍼로 끝까지 읽어 `[upload]`에 수신 길이를 출력한다. `file-drop.html?check`가 이 경로를 사용한다 |
| (서버 페이지) `/datalist.html` | 텍스트·수치·색의 제안 UI를 검증한다. `input-*`과 `change-*`에 이벤트별 값을, `submitted`에 도시와 수량을 저장한다. `/echo/datalist`에 선택한 값 전체를 전달한다 |
| (서버 페이지) `/form-adjustments.html` | number 증감과 날짜·시간·월·주·지역 날짜와 시간 선택기를 검증한다. `change` 값은 입력 id로 저장하며 `/echo/adjustments`와 `/echo/calendar`에 표준 입력값을 보낸다 |
| (서버 페이지) `/edit-cancel.html` | x의 `keydown`, y의 `keypress`, z의 `beforeinput`을 취소한다. 실제 키 처리 뒤 `events`와 `value`에 DOM 이벤트 및 입력값을 저장한다 |
| (서버 페이지) `/devtools.html` | 초기 콘솔 메시지와 Fetch 버튼을 제공한다. 페이지에 F12가 전달되면 기본 동작을 취소하고 세션 저장소 `pageF12`를 `yes`로 바꾼다. 데스크톱 개발자 도구 명령이 먼저 처리하면 `no`가 유지된다 |
| (서버 페이지) `/canvas-animation.html` | 문단 600개와 움직이는 캔버스를 보인다. 저장소에 초당 프레임 `fps`(50 이상이면 `fps-ok`가 `yes`), 60프레임 구간의 최대 간격 `longest`, 캔버스 누름 `clicks`, 방향키 `keys`와 상자 위치 `box`, 입력란 값 `typed`, 입력 이벤트가 처리되기까지의 최대 지연 `delay`를 저장한다(P67-06) |
| `--editor-type TEXT` | 현재 시험 패널에서 포커스를 가진 폼 편집기에 `KeyboardFocusManager.redispatchEvent`로 ASCII 영문자·숫자·공백의 키를 보낸다. 로봇 키 입력이 없으며 포커스가 패널 밖이면 실패한다 |

실제 마우스 단계(`--realclick`/`--hover`/`--drag`/`--clickbutton`/`--wheel`)는 처음 포인터 위치를 기억해 끝날 때 되돌린다. 표준 출력은 플랫폼 기본 인코딩(이 PC 는 MS949)이므로 `iconv -f CP949 -t UTF-8` 로 읽는다.
다운로드 기본 폴더와 `JFileChooser` 가 사용자의 실제 폴더를 쓰지 않도록 `UICHECK_JVM_OPTS="-Duser.home=<build 아래 빈 폴더>"` 로 실행한다(단, Windows 의 `JFileChooser` 는 `user.home` 과 무관하게 실제 문서 폴더에서 열린다: 그 스크린샷은 저장소에 넣지 않는다).

종료 코드: 0 성공, 1 단계/기대 실패 또는 예외, 2 사용법 오류, 3 화면 없음(headless). 스크린샷은 창의 **내용 영역만**(루트 패널; 제목 줄과 눈에 보이지 않는 창 테두리 제외) 담는다. 주변에 있는 다른 창의 화면 조각이 사진에 섞여 개인 정보가 저장소에 들어가는 것을 막기 위해서이다(전체 화면 캡처는 하지 않는다).
`--click X Y` 의 좌표는 스크롤 창의 보이는 영역(viewport) 기준이다(스크린샷 좌표에서 도구 모음 등 위쪽 구성요소의 높이를 뺀 값).

## 제약

- Windows RDP/콘솔 세션에서 실제 화면이 켜져 있어야 한다(잠긴 세션은 검은 화면이 찍힌다). 창은 약 5~20 초 동안 화면 맨 위에 나타난다.
- 실제 키·마우스를 움직이므로 실행 중에 사람이 컴퓨터를 쓰면 키가 다른 창으로 갈 수 있다. 한글 모드는 이 PC 의 입력 언어가 한국어(Microsoft IME, `0412`)여서 가능했다.
- `--hangul off` 는 폼 편집기(`JTextComponent`)에서는 듣지만 페이지 패널 자체(contenteditable)에서는 영문으로 돌아가지 않았다(원인 미확인; 실제 사용자는 한/영 키를 쓴다).
- 오디오를 **귀로 듣는** 확인은 이 도구가 하지 못한다. 클립보드는 다른 프로세스(PowerShell)로 넣고 읽어 교차 확인한다(`docs/progress/uicheck.md`).
- 도구는 Java 6 문법/API 로 작성했고(`java.awt.Robot`, `MouseInfo`, `java.awt.im.InputContext`, `java.net.ServerSocket`, `java.awt.datatransfer` 만 쓴다) JDK 6u45 로 컴파일·실행했다.

## 실행해 본 JRE

- `--pdf-fixture`, `--print-pdf-document`는 JDK 6으로 빌드하고 JRE 6u45 및 명시적으로 허용한 Zulu 25에서 실행했다(2026-12-13). 실제 PDF 프린터의 용지 크기 차이는 `docs/progress/pdf.md`에 기록한다.

JDK 6u45(`C:\Program Files\Java\jdk1.6.0_45`), Windows 10 Pro(RDP 세션, 입력 언어 한국어). 사례와 결과는 `docs/progress/uicheck.md` 에 있다(2026-11-18 창·마우스, 2026-11-19 키보드·한글 IME·클립보드·폼·다운로드).
