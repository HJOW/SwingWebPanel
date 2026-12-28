# uicheck

실제 Swing 창에 `SwingWebPanel` 을 띄우고, 정해 둔 순서(페이지 열기, 스크롤, 링크 클릭, 뒤로/앞으로/새로고침, 폐기)대로 실행하면서 창의 스크린샷을 저장하는 확인 도구입니다.
화면 밖에서 도는 자동 시험이 확인하지 못하는 부분(실제 창, 글꼴, 스크롤 막대, 실제 마우스 클릭)을 눈으로 확인할 때 씁니다.

## 사용 방법

1. 제품을 `./build.sh` 또는 `build.bat`로 빌드합니다. 기본 제품 JAR는 `browser/target/swingwebpanel.jar`입니다.
2. 도구를 빌드합니다: `tools/uicheck/build.sh` (Windows: `tools\uicheck\build.bat`)
3. 실행합니다: `tools/uicheck/run.sh --out build/uicheck --url classpath://org/duckdns/hjow/swingwebpanel/examples/pages/index.html --shot first --scroll 400 --shot scrolled --dispose`
   (Windows: `tools\uicheck\run.bat ...`)

`--out` 디렉터리에 `first.png`, `scrolled.png` 같은 스크린샷이 저장됩니다. 실행하는 동안 창이 화면 맨 위에 잠시 나타납니다.

## 옵션과 단계

- `--out DIR` 스크린샷을 저장할 디렉터리(필수), `--size WxH` 창 내용 크기(기본 800x600)
- `--url 주소`, `--shot 이름`, `--scroll 위치`, `--click X Y`, `--back`, `--forward`, `--refresh`, `--wait 밀리초`, `--expect-title 글`, `--example 예제이름`(예제 창 사용, 먼저 `examples/run.sh StaticPageExample --smoke` 로 예제를 컴파일), `--press 단추글`, `--window 예제이름`(패널 없는 예제 창), `--dialogshot 이름`(팝업 대화상자 촬영), `--wheel 칸수`(실제 마우스 휠), `--dispose`
- `--realmouse` 클릭을 실제 마우스로 합니다(포인터는 클릭 뒤 원래 자리로 돌아옵니다). 주지 않으면 사용자의 마우스를 건드리지 않습니다.

종료 코드는 0(성공), 1(실패), 2(사용법 오류), 3(화면 없음)입니다.

## 실제 키보드, 한글 입력기, 클립보드, 폼, 다운로드 (2026-11-19 추가)

- `--serve` 내장 HTTP 서버(127.0.0.1, 빈 포트)를 켭니다. `tools/uicheck/pages` 의 확인용 페이지(`input.html`, `links.html`, `form.html`, `dl.html`)를 내주고,
  `/echo` 로 보낸 폼 요청을 그대로 보여 주며(표준 출력에도 `[echo]` 로 찍힘), `/download` 는 한글 이름·크기 불명·느린·끊기는 첨부 파일을 돌려줍니다.
  이후 `--url` 값의 `{base}` 가 서버 주소로 바뀝니다. 예: `--serve --url "{base}input.html"`
- `--key 지정` 실제 키를 누릅니다(`TAB`, `shift+TAB`, `ctrl+C`, `BACK_SPACE*3`, `ENTER` 등. 이름은 `KeyEvent.VK_` 뒤 부분).
- `--type 글` 실제 키로 ASCII 글을 칩니다. 한글 모드이면 시스템 입력기가 조합합니다(`gksrmf` → "한글").
- `--hangul on|off` 포커스를 가진 컴포넌트의 입력기를 한글/영문 모드로 바꿉니다(한/영 키 대신; JDK 6 의 Robot 은 그 키를 누를 수 없습니다).
- `--realclick X Y` 실제 마우스 클릭. `--window`에서 연 창은 루트 패널의 왼쪽 위가 기준입니다. `--hover X Y` 실제 포인터를 올려 둠, `--drag X1 Y1 X2 Y2` 실제 끌기, `--clickbutton 글` 어느 창이든(파일 선택기, 확인 창 포함) 글이 그렇게 시작하는 단추를 실제 마우스로 누름.

`--serve`의 `/devtools.html`에서 F12로 데스크톱 개발자 도구를 열어 실제 창을 촬영할 수 있습니다. `--expect-storage pageF12 no`는 F12 입력이 페이지의 키 리스너에 전달되지 않았음을 확인합니다.
  실제 마우스를 쓴 단계가 있으면 도구가 끝날 때 포인터를 처음 자리로 되돌립니다.
- `--drop-file 파일 X Y`는 보조 창에서 파일을 끌어 브라우저의 보이는 영역 좌표에 놓습니다. `--expect-storage`로 페이지가 받은 내용을 확인할 수 있습니다.
- `--log` 페이지의 sessionStorage/localStorage 를 찍습니다(확인용 페이지가 이벤트 기록을 거기에 남깁니다). `--expect-storage 키 값` 값을 확인합니다.
- `--hyperlinks` 하이퍼링크 리스너를 달아 사건을 찍습니다. `--clipboard` 시스템 클립보드의 형식과 글을 찍습니다. `--focusinfo` 포커스를 가진 컴포넌트를 찍습니다. `--expect-file 경로` 파일이 있는지 확인합니다.
- 다운로드 기본 폴더가 사용자의 실제 Downloads 가 되지 않도록 `UICHECK_JVM_OPTS="-Duser.home=<빌드 아래 빈 폴더>"` 로 실행하는 것을 권합니다.

예(한글 입력): `tools/uicheck/run.sh --out build/uicheck --size 640x360 --serve --url "{base}input.html" --realclick 160 57 --hangul on --type gksrmf --key SPACE --log`

이 도구는 실제 마우스와 키보드를 움직이므로 실행하는 동안 컴퓨터를 만지지 마세요(키가 다른 창으로 갈 수 있습니다). 소리를 귀로 듣는 확인은 이 도구로 할 수 없습니다.

`--serve --url '{base}datalist.html'`에서 텍스트·수치·색의 입력 제안을 시험할 수 있습니다. 목록에서 값을 고르면 `--expect-storage change-city Jeju`, `--expect-storage change-quantity 16`, `--expect-storage change-color '#2060a0'`으로 확인합니다. 폼을 제출하면 `/echo/datalist`의 쿼리에 선택값이 기록됩니다.

`--serve --url '{base}form-adjustments.html'`에는 단계 조절과 날짜·시간 선택을 시험하는 폼이 있습니다. 숫자에 `--key UP`, 날짜·시간·월·주·지역 날짜와 시간에는 `--key F4`를 사용합니다. `--dialogshot`으로 대화상자에서 조절할 위치를 확인하고 `--dialogclick`으로 선택한 뒤 `/echo/adjustments` 또는 `/echo/calendar`에서 제출값을 확인합니다.

`--serve --url '{base}edit-cancel.html'`은 폼 입력에서 `keydown`·`keypress`·`beforeinput`을 차례로 취소하는 재현 페이지입니다. 입력란을 누른 뒤 `--type axy --wait 800 --key Z --wait 500 --key B --wait 500 --log`로 값과 이벤트 순서를 확인합니다.

같은 창에서 `--click 52 35 --editor-type axyzb --expect-storage value ab`를 실행하면 시험 패널의 폼 편집기에서만 Swing 키 이벤트를 처리합니다. `--editor-type`의 인수는 ASCII 영문자, 숫자와 공백입니다.

`--serve --url '{base}canvas-animation.html'`은 캔버스 애니메이션이 도는 동안의 프레임 수와 입력 반응을 확인하는 페이지입니다. `--realclick`으로 캔버스를 누르면 흰 점이 찍히고 좌우 방향키로 초록 상자가 움직입니다. `--log`로 초당 프레임 수와 처리한 입력 수를 확인합니다.

## 독립 Chromium과 VP8 확인

선택 비디오 프로필의 실행 JAR을 `SWP_CLASSES`에 지정하고 도구를 빌드합니다. 다음 예제에서 `[serve]`가 알린 루프백 주소의 `rtc-sender.html`을 별도 Chromium 브라우저로 엽니다. 화면은 캔버스 패턴으로 생성합니다. 카메라와 마이크를 사용하지 않습니다.

```sh
tools/uicheck/run.sh --out build/rtc --size 300x220 --serve --video-module \
  --url '{base}rtc-receiver.html' --wait 55000 --expect-storage rtc.receiver 96x70 --panel-shot vp8 --dispose
```

성공한 연결은 `[rtc] swing decoded 96x70`과 저장한 화면으로 확인합니다. 제안·응답은 도구를 끝내면 사라지는 루프백 메모리에만 둡니다.

## 독립 Chromium과 WebRTC 데이터 채널 확인

현재 버전으로 빌드한 브라우저 합본과 TLS 모듈을 실행 클래스패스에 둡니다. 다음 명령으로 Swing 피어를 열고 `[serve]`의 루프백 주소에 붙인 `rtc-data-native.html`을 별도 Chromium 브라우저로 엽니다.

```sh
tools/uicheck/run.sh --out build/rtc --size 300x220 --serve +  --url '{base}rtc-data-swing.html' --wait 55000 --expect-storage rtc.data exchanged-and-closed --dispose
```

한글과 바이너리를 왕복한 뒤 Chromium에서 채널을 닫습니다. 양쪽 로그에 채널 닫힘이 나타나고 `[expect-storage] ok`가 나오면 성공입니다.
동의 갱신도 검사하려면 `--wait 61000`으로 늘리고 종료 전에 `--expect-storage rtc.data.consent connected`를 추가합니다. Chromium 피어는 검사가 끝날 때까지 열어 둡니다.

Trickle ICE 시험에서는 Swing과 Chromium 양쪽 URL에 `?trickle`을 붙이고 `--expect-storage rtc.data.trickle exchanged-and-closed`를 사용합니다. 후보를 비운 SDP를 먼저 교환하고, 별도 루프백 메시지로 후보와 완료를 전달한 뒤 데이터가 왕복해야 통과합니다.

두 URL에 `?trickle-restart`를 붙이면 첫 채널이 닫힌 뒤 Chromium이 ICE를 재시작합니다. `--expect-storage rtc.data.restart connected-and-stale-rejected`로 새 연결과 이전 세대 후보 거부를 확인할 수 있습니다.

두 URL에 `?partial`을 붙이고 `--expect-storage rtc.data.partial both-policies-and-limits`를 사용하면 부분 신뢰를 확인합니다. Chromium의 비순차 재전송 0회 채널과 Swing의 순차 수명 4000 ms 채널에서 양방향 메시지와 닫힘을 확인합니다. 시험용 SDP의 한도인 8192바이트와 12288바이트를 각각 한 바이트씩 넘는 송신은 거부됩니다.

유실과 재정렬을 시험하려면 `--serve`를 `--serve-rtc-loss LOCAL_IPV4`로 바꾸고 두 URL에 `?partial-loss`를 붙입니다. `LOCAL_IPV4`는 같은 컴퓨터에서 두 피어가 사용하는 IPv4 주소입니다. `--expect-storage rtc.data.loss reordered-and-retried`와 `[rtc-route]` 로그에서 재전송 0회 데이터의 포기, 두 패킷의 재정렬, 수명 채널의 재전송을 확인합니다. 시험 릴레이는 같은 호스트에 등록한 두 시험 끝점만 연결하고 암호문과 길이만 사용합니다.

비표준 PDF 용지의 인쇄 스트림을 확인하려면 선택 PDF 모듈을 클래스패스에 넣고 `--pdf-module --url file:///.../sample.pdf --print-pdf-postscript sample.ps`를 실행합니다. 별도 PDF 변환기에서 이 PostScript의 쪽 크기를 확인할 수 있습니다. 마이크 입력 가용성은 `--microphone-info`로 실제 장치를 열지 않고 확인합니다.

실제 마이크를 검증할 때는 Java 6에서 도구·브라우저·엔진을 클래스패스에 넣고 `uicheck.MicrophoneProbe`를 실행합니다. 기본 마이크를 잠시 열어 약 40ms의 PCM을 읽고 닫으며, 레이트와 프레임 수만 출력합니다. 연결된 지원 입력이 없으면 종료 코드 2를 반환합니다.

G.711 오디오 왕복은 저장소 루트에서 도구·브라우저·엔진·TLS의 빌드 결과를 클래스패스에 넣고 `uicheck.RtcAudioFixture 100`을 실행해 확인합니다. `[serve]` 주소에 `rtc-audio-native.html`을 붙여 Chromium에서 열고 `Start audio loopback`을 누릅니다. 실제 마이크와 스피커를 사용하지 않습니다. 두 시험 주파수 및 양쪽 피어의 닫힘을 확인하면 `[rtc-audio] both test tones verified and both peers closed`가 출력됩니다.

선택 VP8 인코더를 외부 복호기에서 확인하려면 도구·브라우저·비디오 모듈을 클래스패스에 넣고 `uicheck.Vp8EncoderFixture sample.ivf`를 실행합니다. 19×21 색상 패턴의 키 프레임을 새 IVF 파일에 저장합니다. `ffprobe sample.ivf`로 치수와 코덱을 확인하고, `ffmpeg -i sample.ivf -frames:v 1 -pix_fmt rgb24 -f rawvideo sample.rgb`로 RGB를 얻을 수 있습니다.

VP8 영상 왕복은 위 오디오 시험 클래스패스에 선택 비디오 모듈을 추가하고 `uicheck.RtcVideoFixture 100`으로 실행합니다. `[serve]` 주소에 `rtc-video-native.html`을 붙여 Chromium에서 열고 `Start video loopback`을 누릅니다. 합성 영상의 양쪽 색상과 트랙 비활성화 후 검정 화면 및 닫힘을 검증하면 `[rtc-video] both VP8 pictures verified and both peers closed`가 출력됩니다.

한 연결의 음성·영상 동시 시험은 `uicheck.RtcVideoFixture 100 bundle`을 실행합니다. 마지막 인수 `bundle-offer`는 Swing이 제안하는 PCMU 시험, `bundle-pcma`는 Chromium이 PCMA로 제안하는 시험입니다. `[rtc-video] open`에 표시한 주소에서 같은 버튼을 누릅니다. 양쪽에서 소리와 색상을 확인했을 때 `[rtc-video] BUNDLE audio and video verified in both directions and closed`가 출력됩니다.

같은 컴퓨터의 릴레이 시험에서는 브라우저 시험 클래스와 uicheck를 컴파일한 뒤 Java 6에서 아래 명령을 실행합니다. `LOCAL_IPV4`에는 Swing이 후보를 바인딩할 로컬 인터페이스의 숫자 주소를 입력합니다.

```bat
java -cp "tools/uicheck/build/classes;browser/target/test-classes;browser/target/classes;engine/target/classes" uicheck.LocalTurnFixture LOCAL_IPV4 90
```

Swing 페이지의 `?trickle&turn=IPv4:PORT`에 `[turn]`이 출력한 끝점을 지정합니다. 같은 컴퓨터의 Chromium 페이지에는 `?trickle&test-host=LOCAL_IPV4`를 지정합니다. 시험용 신호가 mDNS 후보를 지정한 숫자 주소로 바꿉니다. `--expect-storage rtc.data.relay exchanged-and-closed`와 시험 서버의 인증 할당·삭제 메시지를 함께 확인합니다. 서버는 지정한 로컬 주소에서 단일 시험 할당만 처리하고, 지정한 시간 후 종료합니다. Java 6u45에서 실행했으며 할당·삭제가 관측되지 않으면 종료 코드 1을 반환합니다.

## 데스크톱 앱과 PDF 인쇄 확인 (P31-11)

- 데스크톱 브라우저 앱의 실제 창을 확인하려면 예제 이름 자리에 완전한 클래스 이름을 줍니다.

  ```sh
  SWP_CLASSES=desktopapp/target/swingwebpanel-desktopapp.jar   UICHECK_JVM_OPTS="-Dswingwebpanel.desktopapp.home=build/uicheck-home -Dswingwebpanel.desktopapp.lang=ko"   tools/uicheck/run.sh --out build/uicheck --example org.duckdns.hjow.swingwebpanel.desktopapp.Main --shot first --key ctrl+F --type swing --shot find
  ```

- `--usepanel` 은 탭을 바꾼 뒤 지금 보이는 탭의 페이지를 이어지는 단계의 대상으로 삼습니다.
- `--printpdf 파일.pdf` 는 페이지를 실제 인쇄 시스템으로 인쇄하되 **이름에 PDF 가 든 인쇄 서비스로만**(예: Microsoft Print to PDF) 대화 상자 없이 그 파일에 씁니다.
  그런 서비스가 없으면 아무것도 인쇄하지 않고 실패합니다. 종이 프린터로는 절대 보내지 않습니다.
- `--pdf-fixture 파일.pdf`는 크기와 색이 다른 두 쪽의 시험 PDF를 새로 만듭니다. `--print-pdf-document 출력.pdf`는 브라우저에 표시한 PDF를 PDF 인쇄 서비스로 인쇄하고 출력 파일의 끝 표식을 기다립니다. 두 명령은 이미 존재하는 파일을 덮어쓰지 않습니다. PDF 모듈이 포함된 실행 JAR을 `SWP_CLASSES`로 지정해야 합니다.
- `--pdf-standard-fixture 파일.pdf`는 Letter와 A4 쪽을 만듭니다. `--pdf-printer-info`는 인쇄하지 않고 PDF 프린터가 공개한 용지와 크기 검증 결과, PostScript 입력 및 JRE 스트림 출력 형식을 보여 줍니다.
- `--print-pdf-custom 출력.pdf`는 표시 중인 PDF를 180×240포인트 사용자 정의 용지 속성으로 인쇄하여 프린터의 지원 여부와 실제 출력을 비교합니다. 속성은 작업 전체에 적용되며, 기존 파일은 덮어쓰지 않습니다.
- `--closedialogs` 는 열려 있는 대화 상자를 실제 입력 없이 모두 닫습니다. 창을 닫으려고 `--key alt+F4` 를 쓰지 마십시오.
- **실제 키는 그때의 활성 창으로 갑니다.** 그래서 `--key` 와 `--type` 은 이 도구가 띄운 프로그램의 창이 활성 창일 때만 키를 보냅니다.
  활성 창이 아니면 창을 앞으로 가져오고 제목 줄을 한 번 눌러 본 뒤, 그래도 아니면 키를 보내지 않고 그 단계를 실패로 셉니다(`[SKIPPED] ... the keys were NOT sent`).
  실행하는 동안 다른 창을 누르지 않는 것이 좋습니다. 키를 받은 창은 출력의 `(active window: 제목)` 에서 확인합니다.

## 파일 드롭 확인 (P37)

`build/sample.txt`에 `sample`을 넣은 뒤 다음처럼 실행합니다. 입력란에는 파일 이름이 표시되고 드롭 영역에서는 파일 내용을 읽습니다. 파일 읽기가 끝날 시간을 두고 저장소를 확인합니다.

```sh
tools/uicheck/run.sh --out build/p37-ui --size 640x380 --serve --url '{base}file-drop.html' --drop-file build/sample.txt 105 74 --wait 750 --expect-storage picked sample.txt --drop-file build/sample.txt 110 136 --wait 750 --expect-storage hover Files:0 --expect-storage dropped sample.txt --shot file-drop --dispose
```

데스크톱 앱에서는 앞 절의 `SWP_CLASSES`와 `UICHECK_JVM_OPTS`를 설정하고 `--example org.duckdns.hjow.swingwebpanel.desktopapp.Main`을 `--serve` 앞에 추가합니다.

## 대용량 업로드와 읽기 한도 확인 (P38)

`file-drop.html?check`의 폼은 루프백 서버의 `/upload-check`에 전송합니다. 서버가 선언된 multipart 본문을 끝까지 읽으면 `Upload received` 페이지를 표시하고 실제 길이를 `[upload]` 로그에 남깁니다.

- `--file-read-limits FILE_BYTES DROP_BYTES`로 현재 패널의 한도를 바이트 단위로 지정합니다. 실제 파일 선택기를 연 다음 `--choose-file PATH`로 승인할 수 있습니다. `picked`, `pickedSize`, `pickCanceled` 저장소 값으로 결과를 확인합니다.
- 데스크톱 설정을 열 때는 `--menu Tools Settings...`처럼 표시된 메뉴와 항목 이름을 사용합니다. `--dialogshot`으로 위치를 확인한 뒤 `--dialogclick X Y`로 대화 상자를 조작합니다.
