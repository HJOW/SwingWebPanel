# LNX-01 Linux 실기 검증

Linux 시스템에서 이어서 실행할 검증이다. Windows에서는 JRE 6u45로 독립 JAR 및 배포 실행 JAR의 미디어 조합을 확인했고, tar.gz의 셸 런처는 Git Bash로 실행했다. 당시 실제 Linux 실행은 WSL의 `HCS/ERROR_NO_SYSTEM_RESOURCES`로 확인하지 못했다. 이 문제는 2026-12-23 메모리 증설 뒤 해소되어 WSL에서 실행했다(아래 결과 기록). [기존 배포 검증](dist.md)

## 1. Linux JDK로 배포 빌드

- [x] Linux 배포판·커널·아키텍처와 `java -version`, JDK 6 `javac -version`, `mvn -version`을 기록한다. Maven은 JDK 8 이상으로 실행한다. 제품 호환성은 Linux의 JDK·JRE 6으로 검증하고 다른 JRE 결과와 구분한다.
- [x] 아래 명령으로 전체 회귀와 두 배포 파일을 만든다. 통과·실패·건너뜀을 기록한다. Linux 화면 서버나 장치가 필요한 사례는 해당 환경에서 실행할 때까지 미확인으로 둔다.

```sh
mvn -B -Pdesktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf clean verify
```

## 2. tar.gz와 런처

- [x] `desktopapp/target/dist/`의 Linux tar.gz를 공백과 한글이 들어간 쓰기 가능한 폴더에 푼다. `tar -tvf`에서 셸 런처의 0755 실행 권한을 확인한다. `lib/`의 이미지·오디오·비디오·PDF JAR, 프로젝트 라이선스와 제3자 고지를 확인한다.
- [x] `launcher` 변수에 압축을 푼 `swingwebpanel.sh`의 절대 경로를 넣고 아래 순서로 실행한다. 첫 두 명령은 `desktopapp TLS=module`, `desktopapp smoke ok`와 종료 0을 기대한다. 세 번째 명령은 설치 안내와 종료 1을 기대한다. 배포 폴더 밖에서 시작 주소를 인수로 넘기는 실행도 확인한다.

```sh
env PATH="$JAVA6_HOME/bin:$PATH" JAVA_HOME=/nonexistent "$launcher" --smoke
env PATH=/nonexistent JAVA_HOME="$JAVA6_HOME" "$launcher" --smoke
env PATH=/nonexistent JAVA_HOME= "$launcher" --smoke
```

## 3. 미디어 모듈과 화면

- [x] 아래 명령으로 제품 JAR 8개 조합을 모두 실행한다. 압축을 푼 앱에서도 `lib/`의 선택 JAR를 조정해 기본 구성과 전체 구성을 열어 본다. 기본 이미지·음성, 선택 형식의 표시와 오류, Canvas·Web Audio, AV1·VP9·VP8과 선택 Opus 트랙을 확인한다. AAC·H.265는 미지원 응답을 확인한다.

```sh
./tools/mediamatrix/build.sh
for image in 0 1; do
  for audio in 0 1; do
    for video in 0 1; do
      ./tools/mediamatrix/run.sh "$image" "$audio" "$video" || exit
    done
  done
done
```

- [x] Linux 데스크톱 세션에서 앱의 창, HTML 탐색, 오디오 출력과 PDF 도구 모음을 확인한다. 출력 장치 또는 PDF 프린터가 없으면 확인 가능한 화면·재생기 상태와 장치에서 확인하지 못한 동작을 각각 기록한다.

## 4. Linux 플랫폼 및 입력 장치

- [x] 루프백 HTTP 서버로 이동해 요청 `User-Agent`와 문서·Worker·팝업의 `navigator.userAgent`·`navigator.platform`을 대조한다. `X11; Linux x86_64` 또는 실제 JVM 아키텍처에 맞는 값과 User-Agent 추가 문자열을 확인한다. Windows에서 합성 Linux 입력을 시험한 P63-13-a의 후속 확인이다. [API 계약 5.1절](../API_CONTRACT.md)
- [ ] 실제 마이크를 사용할 수 있는 Linux 세션에서 Java Sound의 입력 장치를 기록한다. JRE 6으로 `uicheck.MicrophoneProbe`를 실행해 PCM 표본 수신과 해제를 확인한다. 장치가 없거나 도구가 종료 2를 반환하면 P55-05-b2의 실기 결과를 미확인으로 남긴다. [장치 검사 방법](../../tools/uicheck/README.md) · [이전 장치 결과](webrtc.md#p55-05-b2-실제-입력-장치)

## 결과 기록

사용한 Linux와 JDK 버전, 각 명령과 종료 코드, 결과 파일 위치를 이 문서와 `docs/PROGRESS.md`에 기록한다. 실제 Linux에서 통과한 항목만 완료 표시하고 장치나 화면 서버가 필요한 미확인 항목에는 재실행 조건을 남긴다.

### 2026-12-16 Linux 실행 기록

- Debian 13.8 x86_64, 커널 6.12.121+deb13-amd64, X11 `:2`. Maven 3.9.11은 Debian OpenJDK 25.0.5.1에서 실행했다. 제품은 Debian 보관소의 OpenJDK 1.6.0_38(IcedTea6 1.13.10, JDK·JRE와 공통 라이브러리·2016d 시간대 자료)을 `/tmp/swp-linux-tools/`에 풀어 컴파일·실행했다. 시스템 설치와 영구 환경변수 변경은 하지 않았으며 `JAVA6_HOME`은 필요한 프로세스에만 전달했다. 이 결과는 Oracle JRE 6u45 결과가 아니다.
- `mvn -B -Pdesktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf -Dswp.jdk6.home=... clean verify`는 엔진에서 947 통과·1 실패로 종료 1. 사용자 요청 뒤 `verify`를 다시 실행해 같은 결과가 나왔다(`build/lnx-01-maven.log`, `build/lnx-01-full-rerun.log`). `DateTest.testRoundTrips`는 1900년 서울의 초 단위 시간대 오프셋을 분 단위 문자열로 왕복할 때 52초 차이였다. 전체 회귀 통과는 아니다.
- 별도의 `-DskipTests install`은 종료 0이며 두 배포판을 생성했다(`build/lnx-01-build.log`). `tar -tvzf`에서 sh 0755, 네 선택 JAR 및 라이선스 파일을 확인했다. `/tmp/swp-linux-tools/배포 시험/`에서 PATH Java 6과 `JAVA_HOME` Java 6은 각각 smoke 통과·종료 0, 둘 다 없으면 안내 후 종료 1, PATH Java 25는 `TLS=JRE`·종료 0이었다. `/tmp`에서 시작 URL을 전달한 앱이 루프백 서버의 `/devtools.html`을 요청했다(시간 제한으로 앱 종료 코드 124).
- `tools/mediamatrix`의 Java 6 검사 8개 조합과 압축 해제 앱의 기본·전체 구성은 각각 종료 0이었다. 기본 구성의 배포 런처 smoke도 종료 0이었다.
- X11에서 데스크톱 앱의 로컬 HTTP HTML과 오디오 컨트롤, 두 쪽 PDF 및 도구 모음을 화면 밖 그리기 결과로 확인했다(`build/lnx-01-ui/`). 시스템에 한국어 글꼴이 있지만 이 JRE에서 HTML 한국어 일부가 네모로 표시됐다. 실제 화면을 `--shot`으로 캡처할 때 이 구형 JRE의 `libmawt.so`가 SIGSEGV로 종료 134(`build/lnx-01-xrobot-hs_err.log`); 실제 화면 캡처는 미확인이다.
- 페이지의 사용자 에이전트는 `swingwebpanel/0.5 (X11; Linux x86_64)`, `navigator.platform`은 `Linux x86_64`였다. HTTP 요청, 추가 문자열, 팝업 상속 및 Worker와 문서의 사용자 에이전트·플랫폼 일치 시험은 통과했다(`build/lnx-01-browser-batch-00.log`, `build/lnx-01-browser-batch-09.log`).
- 사용자 지시에 따라 실제 물리 마이크·스피커·프린터 검증은 생략한다. 지시 전 Java Sound 검사에서는 48kHz 1,920프레임을 읽고 닫았으나 입력 장치의 물리 여부를 확인하지 못했으므로 P55-05-b2의 실제 물리 마이크 통과로 간주하지 않는다.

### 회귀 재실행과 미해결 사례

- 최초 전체 명령이 엔진에서 멈춘 뒤 나머지 모듈을 독립적으로 실행했다. TLS는 선택 서버 미설정에서 134 통과·5 건너뜀이었고, 이후 JDK 25 루프백 서버를 각 프로세스에 지정해 다시 실행한 결과 139 통과·0 실패·0 건너뜀이었다(`build/lnx-01-tls-rerun.log`). 비디오는 93 통과·2 건너뜀이었으며, TLS JAR를 추가한 두 시험은 1 통과·1 실패였다. Swing 영상의 ICE 재시작 상태 대기는 단독 재실행에서도 실패했다(`build/lnx-01-video-tls*.log`). 이미지·오디오·Wasm·예제 모듈의 개별 Maven verify는 성공했으며, 이 성공만으로 해당 모듈의 전체 시험을 대체하지 않는다.
- 데스크톱은 73 통과·2 실패·2 건너뜀(`build/lnx-01-desktopapp.log`). GTK 룩앤필은 선택 후 Motif가 남아 단독 재실행에서도 실패했다. 종료된 탭 수거는 전체 실행에서 12개 중 1개가 남았으나 단독 재실행에서는 통과했다. 두 건너뜀은 선택 TLS 서버 미설정이다.
- 브라우저 Maven 전체 스캔은 중도 종료 143으로 완료되지 않았다(`build/lnx-01-other-modules.log`). 사용자 요청에 따라 동일 테스트 실행기의 테스트 클래스 717개를 40개씩 묶어 새 Java 6 프로세스에서 재실행했다. 각 `build/lnx-01-browser-batch-*.log`에는 합계 또는 JVM 충돌 지점이 있다. 18개 원래 묶음의 출력에는 4,651 통과·17 실패·1 시간 초과·82 건너뜀이 있으며, 이 중 두 묶음은 런타임 충돌로 합계 없이 중단됐다. 미실행 접미부를 별도 실행해 189건, Canvas 후속 두 클래스에서 13건을 추가로 통과했다. 메소드 단위 복구 결과는 `build/lnx-01-single-*.log`다. 중복 재시도와 중단된 묶음을 하나의 전체 통과 건수로 합치지 않는다.
- 브라우저에서 반복 확인된 문제는 SVG foreignObject 배경, Worker 비추출 키 복제 60초 시간 초과, 없는 Lucida 시험 자료, 0.5배 선택 화소다. 그 밖에 그리드·문장부호·루비 레이아웃 5건, SVG 참조 화소 3건, 텍스트 사각형·한국어 결합 문자·세로 글자 화소 3건이 실패했다. ICE 루프백 바인딩 3건은 재실행 시 2건 통과, `RtcHostTransportTest.testSdpOfferAnswerConnectsAdvertisedHostCandidates`는 `Address already in use`가 재현됐다. 원인 분석과 환경 차이 판정은 미완료다.
- 구형 JRE가 JPEG ImageIO 작성기 초기화 등에서 종료 134했다. PDF 전체 실행, Canvas 이미지 내보내기, 색상 프로파일 및 WBMP 시험의 충돌 로그는 `build/lnx-01-{pdf,browser-batch-07,browser-batch-12,browser-recovery-314,wbmp}-hs_err.log`에 있다. 같은 충돌을 반복하지 않기 위해 PDF DCT 두 클래스와 일부 JPEG·Canvas 내보내기 사례는 미확인으로 남겼다. 구별 가능한 비JPEG 사례는 개별 실행했다.
- PDF는 DCT 두 클래스를 제외한 4개 묶음에서 433 통과·4 실패였다(`build/lnx-01-pdf-batch-*.log`). 블렌딩 2건과 중첩 투명도 1건은 `RasterFormatException`, ICC 색상 1건은 기대 색상과 달랐다. 블렌딩 2건은 단독 재실행에서도 실패했다. `PdfMissingFontTest` 2건은 통과했으나, 조건부 한국어 글꼴 화소 비교가 항상 실행되는 시험은 아니므로 P64-05의 구현·검증 근거로 삼지 않는다.
- 실제 장치 의존 사례를 피하기 위해 `JavaSoundDeviceTest`, `JavaSoundOutputTest`, `JavaSoundDeviceCatalogTest`를 브라우저 전체 묶음에서 제외했다. 이 중 가짜 라인을 사용하는 `JavaSoundOutputTest`의 9개 메소드는 별도 실행해 통과했다. 실제 장치가 필요한 나머지는 사용자 지시에 따라 미확인이다.

### 2026-12-16 추가 Java 6 환경과 전체 회귀

- OpenJDK 6u38의 JRE 충돌로 빠진 사례를 확인하기 위해 Fiji의 `java6-linux64` 저장소 리비전 `f374d130be7a75e108c00a316ebc84886513d845`에서 별도의 Linux x86_64 JDK를 임시 경로에 풀었다. 확인된 출력은 `Java(TM) SE Runtime Environment 1.6.0_24-b07`, `Java HotSpot(TM) 64-Bit Server VM 19.1-b02`이며 **OpenJDK 6u38과 다른 런타임**이다. 원본 `https://codeload.github.com/fiji/java6-linux64/tar.gz/refs/heads/master`, 조회일 2026-12-16, 받은 압축 파일의 SHA-256은 `eaced0ff2a63626e2bb5597fdc7a1cbcbe83c0319f3c11342c3196db9fb47c61`이다. 동봉된 Java 3D와 vecmath 확장 JAR은 임시 JRE의 자동 확장 경로에서 제외했다. 배포·제품에는 추가하지 않았다.
- 빌드·시험은 `bwrap`에서 저장소와 전용 임시 경로만 쓰기 가능하게 두고 진행했다. 전체 회귀에서는 `/dev/snd`와 사용자 PulseAudio·PipeWire 소켓을 가려 물리 오디오 장치 접근을 막았다. 이 상태에서 실제 라인을 여는 두 시험이 `no Java Sound mixer`로 건너뛰어짐을 확인했다. 루프백 네트워크와 X11은 테스트에 사용했으며 시스템 설치나 영구 환경변수 변경은 하지 않았다.
- `mvn -B -o -Pdesktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf -Dswp.jdk6.home=... clean verify`의 엔진은 **948 통과·0 실패**, TLS는 **134 통과·0 실패·5 건너뜀**, 브라우저 전체 스캔은 **4,939 통과·10 실패·60 건너뜀**이었다. 브라우저 실패로 Maven은 종료 1이며 후속 모듈을 건너뛰었다(`build/lnx-01-java6u24-full.log`). 이전에 OpenJDK 6u38에서 실패한 서울 날짜 왕복, Worker 비추출 키 복제와 Lucida 부재 사례는 이번 환경에서 통과했다. OpenJDK 6u38의 실패가 해소됐다는 뜻은 아니다.
- Java 6u24 브라우저의 실패는 SVG foreignObject 초기 배경, 0.5배 선택 화소, WOFF2 시험의 글꼴 폭 전제(176.396과 180.762의 차이가 요구치 5 미만), 그리드 폭, 문장부호 상속, 루비 줄바꿈, CJK 양쪽 정렬, SVG 참조 화소, ICE 종료 후 UDP 포트 재바인드, Range 사각형 위치다. 상세 시험명과 기대·실제 값은 위 로그에 있다. ICE 실패는 `RtcHostTransportTest.assertReleased`에서 `close()` 직후 같은 로컬 주소로 다시 `DatagramSocket`을 열 때 발생한다. 반환 직후 소켓 해제 보장이나 경쟁 상태는 추가 분석이 필요하다.
- 후속 모듈을 동일 Java 6에서 개별 Maven `verify`로 실행했다. PDF는 **443 통과·0 실패·0 건너뜀**으로 DCT 및 앞서 실패했던 합성 사례를 포함한다(`build/lnx-01-java6u24-pdf.log`). 비디오는 **93 통과·2 건너뜀**, 데스크톱은 **75 통과·2 건너뜀**이며 smoke는 `TLS=module`로 성공했다. 이미지·오디오·Wasm·예제 모듈의 verify도 성공했으나 모듈 빌드 성공만을 회귀 사례 수로 세지 않는다. 각 로그는 `build/lnx-01-java6u24-<모듈>.log`다.
- 선택 TLS 시험 서버를 로컬 Java 25로 지정해 TLS 상호운용 5건과 데스크톱 TLS 시험 5건을 각각 다시 실행했고 전부 통과했다(`build/lnx-01-java6u24-{tls13,desktopapp}-tls.log`). 비디오와 선택 TLS를 함께 넣은 별도 JVM에서는 보호 VP8 자료 시험 1건 통과, Swing 영상의 ICE 재시작 상태 대기 1건 실패였다(`build/lnx-01-java6u24-video-tls.log`). 이 실패는 OpenJDK 6u38에서도 재현됐다.
- 전체 모듈을 `-DskipTests verify`로 다시 조립한 뒤 Windows ZIP과 Linux tar.gz의 **19개 파일 SHA-256이 모두 일치**하고 Linux 런처 모드가 0755임을 확인했다. 배포판의 이미지·오디오·비디오·PDF JAR 네 개는 해당 모듈의 이번 JAR과 바이트 단위로 일치한다(`build/lnx-01-java6u24-dist-audit.log`). 이 조립 성공을 전체 회귀 통과로 기록하지 않는다. 새 산출물에서 미디어 8개 조합과 압축을 푼 앱의 기본·전체 구성이 통과했으며, 공백·한글 경로의 런처에서 PATH Java, `JAVA_HOME`만, 둘 다 없음의 종료 코드는 각각 0·0·1이었다(`build/lnx-01-java6u24-mediamatrix-final.log`).
- Java 6u24에서도 실제 화면 캡처를 위한 `Robot`이 `libmawt.so`에서 SIGSEGV로 종료 134했다(`build/lnx-01-java6u24-xrobot-hs_err.log`). Java 25에서 보조 캡처를 시도했으나 PDF 열기 단계에서 응답이 없어 중단했다(`build/lnx-01-java25-desktop-shot.log`, 종료 130). 두 결과 모두 실제 화면 확인 성공으로 취급하지 않는다. 기존 컴포넌트의 화면 밖 그리기 결과는 유지한다.
- 기본 브라우저 회귀에서 선택 TLS·비디오 모듈이 없어 건너뛴 시험을 확인하기 위해 두 JAR을 포함한 클래스패스로 관련 11개 스위트를 다시 실행했다. 전체 실행은 **49 통과·3 실패·0 건너뜀**이었고, 기본 회귀에서 해당 사유로 건너뛴 38건 중 37건이 통과했다(`build/lnx-01-java6u24-browser-optional.log`). 남은 1건과 이 스위트에서 다시 실패한 2건은 `close()` 뒤 UDP 주소를 재바인드하는 검사에서 `Address already in use`였다. 이전 회귀와 중복된 시험을 별도 전체 통과 건수에 더하지 않는다. 헤드리스 환경에서만 실행되는 개발자 도구 사례도 별도 JVM에서 통과했다(`build/lnx-01-java6u24-headless.log`).
- RFC 6716·8251의 원본 Opus 벡터를 [공식 자료](https://opus-codec.org/static/testvectors/)에서 받고 `docs/progress/media-opus.md`의 고정 SHA-256과 일치시켰다. 환경변수 대신 JVM 속성으로 원본 경로를 전달해 각 판본의 6개 묶음, 총 **12건 통과·0 실패·0 건너뜀**을 확인했다. 디코딩된 PCM·최종 범위·참조 품질을 비교하며 각 시험 제한 시간은 이 환경에서 120초로 지정했다. 시험별 실제 시간과 결과는 `build/lnx-01-java6u24-opus-{vectors,8251}.log`다.
- WOFF2 시험은 기본 `LucidaBrightDemiBold.ttf`의 폭 차이가 전제인 5px에 미치지 못해 제품 WOFF2 경로를 실행하기 전에 실패했다. JRE 파일은 바꾸지 않고 별도 마운트 네임스페이스에서 해당 파일만 숨겨 시험의 기존 대체 경로인 `LucidaSansRegular.ttf`를 사용하자 실제 HTTP WOFF2 표시 시험이 통과했다(`build/lnx-01-java6u24-woff2-fallback.log`). 원래 글꼴 환경의 실패는 그대로 유지한다.
- SVG foreignObject 배경 시험의 `(16,10)` 픽셀은 `hi` 글자의 잉크가 겹치는 위치였다. 동일한 문서에서 글자 색만 투명하게 하면 Java 6u24에서 해당 픽셀이 검정 `(0,0,0)`에서 기대 녹색 `(0,255,0)`으로 바뀌었다. 배경·영역 확장 시험이 글자 잉크에 의존하지 않도록 시험 입력의 글자 색을 투명하게 보정했다. 두 Java 6에서 `MixedDocumentsIntegrationTest` 각각 **32건 통과**, Java 25의 해당 사례도 통과했다(`build/lnx-01-svg-testfix-{fiji,openjdk,java25}.log`). 초기 전체 회귀에 기재된 실패 횟수는 보정 전 결과이며 전체 회귀를 다시 통과한 것으로 바꾸지 않는다.
- 보조 Java 25 개별 시험에서도 확대율 선택, 그리드 폭, 문장부호 상속, SVG 참조 화소, Range 사각형 위치는 실패했고 루비 줄바꿈과 CJK 양쪽 정렬은 통과했다(`build/lnx-01-java25-test*.log`). ICE 종료 뒤 포트 재바인드 사례는 Java 25에서 통과했다(`build/lnx-01-java25-rtc-rebind.log`). 이는 JRE 6 결과를 대체하지 않으며 플랫폼·런타임 차이의 원인은 계속 미확인이다.
- Range의 줄별 사각형 시험은 첫 글자 폭을 5px로 고정해 Linux의 실제 고정폭 글꼴 폭 약 6.02px과 맞지 않았다. 기존의 글자 폭 검사 도우미가 실행 JRE의 글꼴에서 측정한 값으로 기대 좌표를 계산하도록 시험만 수정했다. Java 6u24·OpenJDK 6u38·Java 25에서 `RangeRectsTest`가 각각 **6건 통과**했다(`build/lnx-01-range-testfix-{fiji,openjdk,java25}.log`). 선택한 시작 글자, 줄별 사각형 수와 각 줄의 위치 검사는 유지한다. 수정 전 전체 회귀의 실패 기록은 그대로 둔다.
- 확대율 선택 시험은 0.5배에서 `Math.round(0.5 × 69.3125)`로 35행을 검사했지만 실제 강조는 34행까지이고 35행은 흰색이었다. 진단 시 34행의 선택 구간은 파란 화소 19개, 35행은 0개였다(`build/lnx-01-zoom-probe.log`). 아래 경계 밖으로 반올림되지 않게 `Math.floor`를 사용한 뒤 Java 6u24·OpenJDK 6u38·Java 25에서 `TextZoomTest`가 각각 **6건 통과**했다(`build/lnx-01-zoom-testfix-{fiji,openjdk,java25}.log`). 드래그 선택 문자열과 선택 안팎의 강조 검사는 유지한다. 수정 전 전체 회귀의 실패 기록은 그대로 둔다.
- WOFF2 시험의 첫 후보 글꼴이 비교 글꼴과 5px보다 충분히 다르지 않으면 기존 두 번째 후보를 고르도록 시험 자료 선택을 보정했다. 변환된 WOFF2의 폭 차이와 실제 HTTP 페이지 표시 단정은 그대로다. Java 6u24의 기본 글꼴 구성에서 `WebFontIntegrationTest` **7건 통과**, OpenJDK 6u38의 기본 구성에서는 글꼴 파일 부재로 **7건 건너뜀**이었다(`build/lnx-01-woff2-testfix-{fiji,openjdk}.log`). 별도 마운트에서 첫 후보 위치에 폭 차이가 충분한 DejaVu Sans를 넣고 두 번째 후보를 숨긴 경우에도 해당 WOFF2 시험은 통과했다(`build/lnx-01-woff2-testfix-preferred-only.log`).
- OpenJDK 6u38에 임시 Lucida 시험 글꼴만 마운트한 추가 실행은 **1 통과·6 실패**였다(`build/lnx-01-woff2-testfix-openjdk-fonts.log`). 두 폭이 모두 0으로 측정된 사례 2건과 HTTP 글꼴 요청 수가 0이었던 사례 4건이 포함되며 원인은 미확정이다. 임시 마운트는 해제했고 원래 JRE 구성의 7건 건너뜀을 이 결과로 덮어쓰지 않는다.

### 시험 보정 후 전체 회귀 재실행 (2026-12-16)

- Linux Java(TM) SE 6u24를 사용하는 `mvn -B -o -Pdesktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf -Dswp.jdk6.home=... clean verify`를 재실행했다. JVM 속성으로 공식 Opus 벡터 두 묶음을 지정하고 로컬 Java 25 TLS 시험 서버를 사용했다. 엔진 **948 통과·0 실패·0 건너뜀**, TLS **139 통과·0 실패·0 건너뜀**, 브라우저 **4,953 통과·8 실패·48 건너뜀**이었다(`build/lnx-01-final-full.log`). 시험 입력을 보정한 SVG 배경, Range, 확대율 선택, WOFF2 사례와 공식 Opus 벡터 12개 시험은 이 실행에서 통과했다.
- 실패는 비추출 암호화 키 복제의 60초 시간 초과, `RtcSignalingTasksTest.testRestartOwnershipAndRollback`과 `RtcHostTransportTest.testSdpOfferAnswerConnectsAdvertisedHostCandidates`의 UDP 주소 즉시 재바인드, `GridLayoutTest.testFlexibleTrackGrowsWithContent`, `HangingPunctuationLayoutTest.testInheritance`, `RubyLayoutTest.testMergedAnnotationWrapsByColumn`, `TextJustifyCharacterTest.testCjkText`, `SvgReferenceTest.testStructure`다. 정확한 기대값·실제값과 스택은 위 전체 로그와 `browser/target/regression.log`에 있다. UDP 실패만으로 소켓이 영구적으로 해제되지 않는다고 판정하지 않는다.
- 키 복제는 이전 전체 회귀에서 22ms에 통과했다. 별도 Java 6u24 프로세스에서 시험별 제한을 150초로 늘려 재실행하자 **1 통과·0 실패·0 건너뜀**, 1,221ms였다(`build/lnx-01-final-crypto-diagnostic.log`). 전체 회귀의 시간 초과 원인은 확정되지 않아 간헐적 미해결로 유지한다.
- 브라우저 실패로 Maven이 종료 1을 반환하고 후속 모듈을 건너뛰었다. 위에 기록한 PDF 443건, 비디오 93건, 데스크톱 75건과 선택 모듈·배포 검증은 같은 Java 6u24에서 앞서 별도 실행한 결과이며 이번 전체 실행의 통과 건수에 합치지 않는다. 제품 코드는 이 개별 검증 이후 변경하지 않았다.
- 실제 물리 장치와 실제 포인터를 쓰는 검증은 사용자 요청으로 생략했다. 물리 장치가 필요 없는 Java 6 화면 캡처는 두 런타임의 `Robot` 충돌로 미확인이며, 선택 TLS 비디오 재시작 실패와 OpenJDK 6u38의 별도 실패도 남는다. LNX-01은 미완료로 유지한다. 다음 구현 작업은 P65보다 앞선 P64-05-a 다국어 PDF 대체 글꼴 API 설계다.
- `HangingPunctuationLayoutTest.testInheritance`의 마지막 단정은 괄호가 `hanging-punctuation:none`인 자식 바깥에 있어 부모의 `last`를 따르는 경우에도 두 줄을 기대했다. 같은 스위트의 `testLast`는 `last`인 마지막 닫는 괄호가 매달려 한 줄에 들어가야 한다고 검사한다. 글꼴 두께 차이를 피하도록 자식을 `span`으로 두고 부모 속성이 없으면 두 줄, `last`이면 한 줄인지 비교하도록 보정했다. 기존 자식 내부 상속 및 자식의 `none` 검사도 유지했다. Java 6u24와 Java 25에서 스위트 각각 **4 통과·0 실패**, OpenJDK 6u38 헤드리스에서 상속 시험은 통과하고 다른 CJK 여는 괄호 사례가 실패해 **3 통과·1 실패**였다(`build/lnx-01-hanging-fix-{fiji,openjdk,java25}.log`). OpenJDK 실패의 원인은 미확정이며 이전 전체 회귀 수치는 수정 전 결과다.
- 그리드 회귀의 `minmax(0,1fr)`는 단위 없는 `CssNumber` 0을 `auto` 최소 트랙으로 취급해 내용에 따라 120.5078px까지 늘어난 것이 원인이었다. 수정 전 동일 시험에서 해당 0만 `0px`로 바꾸면 통과했다(`build/lnx-01-grid-probe.log`). 단위 없는 0을 길이 0으로 분류하고 단일 트랙과 `minmax`의 최소·최대에 대한 검사를 추가했다. 수정 후 `GridLayoutTest`·`GridSizingTest`는 Java 6u24·OpenJDK 6u38·Java 25에서 각각 **47 통과·0 실패**였고(`build/lnx-01-grid-suites-{fiji,openjdk,java25}.log`), Java 6u24 Maven 그리드 필터 회귀는 **59 통과·0 실패**, 종료 0이었다(`build/lnx-01-grid-maven.log`). 전체 회귀는 아직 수정 후 재실행하지 않았다.
- 그리드 추가 진단에서 `fit-content(0px)` 열에 단어가 있어도 열 너비가 0인 별도 사례가 관찰됐다(`build/lnx-01-grid-fit-zero-probe.log`). 이 사례의 규격 해석과 원인은 추가 확인이 필요하며 위 단위 없는 트랙 크기 수정으로 해결됐다고 간주하지 않는다.
- CJK `inter-word` 회귀는 글꼴에 관계없이 줄 끝에 1px 이상의 빈 공간이 있다고 가정했다. Java 6u24에서 실제 첫 줄의 자연 너비는 75px, 대상 폭은 약 75.31738px이어서 공백 없는 줄이 늘어나지 않아도 단정에 실패했다(`build/lnx-01-cjk-probe.log`). 같은 입력의 왼쪽 정렬과 첫 줄 문자·자연 너비를 대조해 불필요한 정렬 간격이 없는지 검사하도록 바꿨다. `inter-character`와 `auto`의 오른쪽 끝 검사도 유지한다. Java 6u24·OpenJDK 6u38·Java 25에서 해당 스위트는 각각 **4 통과·0 실패**였다(`build/lnx-01-cjk-fix-{fiji,openjdk,java25}.log`). 진행 중인 전체 회귀는 이 보정 전에 컴파일됐다.
- RTC 소켓 실패의 가정을 제품 코드 없이 분리해 조사했다. 루프백 UDP 수신 중 `DatagramSocket.close()` 직후 같은 주소에 재바인드하는 20회 시험에서 지연은 Java 6u24 10회, OpenJDK 6u38 7회, Java 25 10회 발생했고 관찰된 최대 지연은 각각 12·12·14ms였다(`build/lnx-01-udp-close-probe-{fiji,openjdk,java25}.log`). 이 결과가 각 RTC 실패의 원인을 증명하지는 않지만 즉시 재바인드 가정이 안전하지 않음을 보여 준다.
- RTC 종료·롤백 시험의 재바인드를 공통 도우미로 옮겨 `BindException`에 한해 최대 1초간 재시도한다. 점유된 포트는 약 1초 뒤 실패하고 해제된 포트는 성공함을 독립 진단으로 확인했다(`build/lnx-01-udp-held-probe.log`). 종료 상태와 후보 해제 단정은 유지했다. 선택 TLS를 포함한 호스트·TURN·DTLS·시그널링 4개 스위트는 Java 6u24와 OpenJDK 6u38 각각 **27 통과·0 실패·1 건너뜀**(선택 비디오 부재)이었다(`build/lnx-01-udp-fix-{fiji,openjdk}.log`). 제품 코드는 변경하지 않았고, 진행 중인 전체 회귀는 이 보정 전 컴파일 결과다.
- `RubyLayoutTest.testMergedAnnotationWrapsByColumn`은 고정 45px에 세 열 중 둘만 들어간다고 가정했다. Java 6u24에서 실제 세 열은 각각 15px이어서 전부 들어갔다(`build/lnx-01-ruby-probe.log`). 같은 원본을 넓게 배치해 기반 열의 실제 가로 너비와 세로 높이를 측정하고, 두 열과 세 번째 열 절반 사이의 크기로 줄바꿈을 검사하도록 바꿨다. 넓은 경우, `keep-all`, 주석 연결과 원본 범위 검사도 유지한다. Java 6u24와 Java 25에서 전체 루비 스위트 각각 **50 통과·0 실패**, OpenJDK 6u38에서는 보정한 사례가 통과하고 별도의 `testHiddenSpanningAnnotationReleasesColumns`가 실패해 **49 통과·1 실패**였다(`build/lnx-01-ruby-fix-{fiji,openjdk,java25}.log`). 진행 중인 전체 회귀는 이 보정 전에 컴파일됐다.
- OpenJDK 6u38의 `testHiddenSpanningAnnotationReleasesColumns`도 두 기반 열이 기존 고정 폭 25px에 들어가지 않는다는 가정이었다. 각 폭이 약 12.002px이라 두 개가 25px에 들어가는 것을 확인했다(`build/lnx-01-ruby-hidden-probe.log`). 넓은 배치에서 실제 두 기반 폭을 측정하고 하나와 두 번째 절반 사이의 폭을 사용하도록 보정한 뒤, Java 6u24·OpenJDK 6u38·Java 25에서 루비 스위트가 각각 **50 통과·0 실패**였다(`build/lnx-01-ruby-hidden-fix-{fiji,openjdk,java25}.log`). 숨김 주석과 줄 분리 검사는 유지한다.
- `SvgReferenceTest.testStructure`의 `a-element` 자료에는 Arial 문자와 두 도형이 함께 있는데 기존 글꼴 확인은 별도의 `testText`에만 있었다. 링크 자료의 위쪽 60행은 문자 없이 도형만 포함하므로 해당 화소를 기존 한계로 항상 비교하고, 링크 전체 비교는 Arial이 실제 설치된 경우 별도 시험으로 실행하게 분리했다. Java 6u24와 Java 25는 각각 **12 통과·0 실패·2 건너뜀**(Arial 등 글꼴 부재), OpenJDK 6u38은 링크 도형이 통과하고 패턴과 선 참조가 실패해 **10 통과·2 실패·2 건너뜀**이었다(`build/lnx-01-svg-reference-fix-{fiji,openjdk,java25}.log`). Arial을 설치한 환경의 전체 링크 비교는 미확인이며 건너뜀을 통과로 취급하지 않는다. 진행 중인 전체 회귀는 이 보정 전 컴파일 결과다.
- OpenJDK 6u38의 CJK 여는 괄호 시험은 괄호의 전진 폭이 ASCII 고정폭 글자 이상이라는 가정이 틀렸다. 실제 괄호의 시작 위치는 -6.00098px이고 ASCII 폭은 6.02051px이었다(`build/lnx-01-corner-probe.log`). 렌더링된 첫 조각이 사용하는 글꼴에서 괄호의 전진 폭을 재어 그만큼 매달렸는지 비교하도록 바꿨다. Java 6u24·OpenJDK 6u38·Java 25에서 문장부호 스위트는 각각 **4 통과·0 실패**였다(`build/lnx-01-corner-fix-{fiji,openjdk,java25}.log`).
- 그리드 제품 수정 직후 커밋 `4ccdd25a`의 소스로 시작한 Java 6u24 전체 `clean verify`는 엔진 **948 통과**, TLS **139 통과**, 브라우저 **4,957 통과·5 실패·48 건너뜀**, Maven 종료 1이었다(`build/lnx-01-post-grid-full.log`). 각 시험 제한은 150초, Opus 벡터 및 Java 25 루프백 TLS 서버를 지정했다. 그리드·문장부호 상속·암호화 키 복제는 통과했고, 실패는 RTC 포트 즉시 재바인드 2건과 루비 고정 폭·CJK 고정 여백·Arial 포함 SVG 링크 참조 각 1건이었다. 이 실행 도중 위 다섯 사례의 시험을 보정했지만 이미 컴파일된 회귀에는 포함되지 않았다. 이후 최신 시험으로 전체 회귀를 다시 시작했다(`build/lnx-01-latest-full.log`).
- 선택 TLS를 추가한 VP8 재시작 실패의 조건을 분리하자 `renewedApplied=true`, 연결 `connected`, 시그널링 `stable`, 수신기 1개였고 트랙은 이전과 동일한 `live`였다(`build/lnx-01-video-restart-probe.log`). 기존 시험은 이 트랙이 종료되고 새 트랙이 생겨야 한다고 기대해 화면 재검증 전에 실패했다. 기준 [WebRTC 2025 권고안 RTP Media API](https://www.w3.org/TR/2025/REC-webrtc-20250313/#rtp-media-api)는 수신기의 단일 트랙에 여러 송신 출처가 연결될 수 있다고 설명한다. 2026-12-16 Java 25의 `tools/webfetch`로 해당 판본을 조회했다(`build/lnx-01-webrtc-2025-fetch.log`).
- 시험을 동일한 `live` 트랙 유지로 정정하되 새 후보 주소가 기존과 다르고 수신기의 선택 원격 포트가 새 후보와 일치함을 먼저 확인한다. 그 뒤 새 경로로 전송한 VP8 키 화면과 Swing 표시 화소를 비교하는 기존 검사는 유지한다. 선택 TLS 포함 `RtcVp8PlaybackTest`는 Java 6u24·OpenJDK 6u38에서 각각 **2 통과·0 실패·0 건너뜀**이었다(`build/lnx-01-video-final-{fiji,openjdk}.log`). 제품 코드는 변경하지 않았다.

### 격리 가상 X 화면 검증 (2026-12-16)

- 기존 X11 `:2`에서 Java 6 `Robot`이 충돌한 경로를 구분하기 위해 Debian `xvfb` 2:21.1.16-1.3+deb13u4 amd64 패키지(SHA-256 `893d87bf159b6de077a929fc796a73c39f837d45310b2076e3eeebebb80552b6`)를 `/tmp/swp-linux-tools/`에 풀고 1280×900×24 가상 X 서버를 실행했다. 시스템 패키지를 설치하지 않았다. 클라이언트는 별도 네트워크·마운트 네임스페이스에서 원래 `DISPLAY` 값을 바꾸지 않고 가상 X 소켓에 연결했다. 사용자 화면과 포인터에는 접근하지 않았고 실제 오디오 장치 및 서버 소켓도 가렸다.
- Java 6u24 `uicheck --shot`은 가상 화면에서 종료 0으로 성공했다(`build/lnx-01-xvfb-uicheck.log`). 데스크톱 앱 창에서 로컬 HTML, WAV와 두 쪽 PDF를 열고 실제 화면을 캡처했으며 HTML 링크를 이벤트로 눌러 `desk2.html`로 이동했다(`build/lnx-01-xvfb-desktop.log`, `build/lnx-01-xvfb-interaction.log`). 그다음 PDF 도구 모음의 다음 쪽과 확대를 눌러 2쪽의 파란 화면과 확대된 화면을 확인했다(`build/lnx-01-xvfb-pdf-controls.log`). 최초 `--press`는 HTML 도구 모음을 Swing 단추로 찾지 못해 종료 1이었으며, 좌표 클릭 후속 실행으로 확인했다.
- 직접 확인한 화면은 `build/lnx-01-xvfb-ui/{html,desktop,navigated,audio,pdf,pdf2,pdfzoom}.png`다. HTML 한국어는 이 JRE에서 네모로 표시됐다. 오디오는 정지된 2초 WAV 컨트롤 상태만 확인했고 소리 출력과 물리 프린터는 사용자 지시에 따라 생략했다. 가상 X는 실제 데스크톱 창 관리자나 물리 화면 출력을 증명하지 않으며 기존 X11 `:2`의 Java 6 `Robot` 충돌은 해당 환경의 미해결 결과로 유지한다.

### 최신 브라우저 회귀와 Worker 초기화 순서 (2026-12-16)

- 위 RTC·루비·CJK·SVG 시험 보정 뒤 시작한 Java 6u24 전체 회귀는 엔진 **948 통과·0 실패**, TLS **139 통과·0 실패**, 브라우저 **4,962 통과·1 실패·49 건너뜀**, Maven 종료 1이었다(`build/lnx-01-latest-full.log`). 유일한 실패는 `WorkerBroadcastTest.testWorkersHearEachOtherAndClosedChannelsAreSilent`의 이름 없는 `heard::hello from A`였다. 브라우저 실패로 후속 모듈은 이 실행에서 건너뛰었다.
- 기존 시험은 각 Worker가 자기 이름을 받자마자 방송했으므로 상대 Worker가 자기 이름을 받기 전에 첫 메시지를 처리할 수 있었다. 두 Worker의 `ready`를 모두 받은 뒤 각각 방송하도록 조정해 순서를 정하고, 양방향 방송·페이지 수신·닫힌 채널·Worker 종료 검사는 유지했다. Java 6u24·OpenJDK 6u38·Java 25의 전체 방송 스위트 각각 **3 통과·0 실패**였고, Java 6u24에서 실패 사례를 별도 JVM으로 5회 반복해 모두 통과했다(`build/lnx-01-worker-fix-{fiji,openjdk,java25}.log`, `build/lnx-01-worker-repeat.log`). 제품 코드는 변경하지 않았다. 최신 전체 회귀는 이 보정 전에 컴파일됐다.
- 앞서 관찰한 `fit-content(0px)` 열의 내용 최소 크기를 [CSS Grid Layout Level 1, 2025-03-26 CRD 6.6](https://www.w3.org/TR/2025/CRD-css-grid-1-20250326/#min-size-auto) 및 [fit-content 정의](https://www.w3.org/TR/2025/CRD-css-grid-1-20250326/#funcdef-grid-template-columns-fit-content)와 대조했다. 이 경우의 자동 최소 크기는 내용 기반이며 `fit-content()` 인수는 고정 최대 트랙처럼 그 최소 크기를 제한하지 않는다. Java 6u24 진단에서는 단어의 폭 약 18.076px 대신 열 폭이 0px이었다(`build/lnx-01-grid-fit-zero-probe.log`). `GridLayouter.fixedMaxSpan`은 현재 `fit-content` 인수를 고정 최대로 포함하므로 관련 원인 후보이며, 다른 크기 분배 경로도 확인한 뒤 수정·회귀 검증해야 한다. 이는 위 단위 없는 0 수정과 별개의 미해결 사례다. 규격은 2026-12-16 Java 25의 `tools/webfetch`로 조회했다(`build/lnx-01-css-grid-2025-fetch.log`).
- 2026-12-20 Windows JRE 6u45에서는 위 `fit-content(0px)` 사례를 재현하지 못했다. 단일·두 열, `inline-grid`, 익명 텍스트 항목, `span`·블록 항목 모두 단어 너비를 유지했고 `GridLayoutTest.testMinmaxAndFitContent`에 회귀 사례로 남겼다. Linux 진단 입력이 저장소에 없어 원인은 Linux에서 다시 확인한다.

### 현재 전체 회귀와 닫힌 탭 참조 분석 (2026-12-16)

- Worker 시험 보정 후 Java 6u24 전체 `clean verify`는 엔진 **948 통과·0 실패·0 건너뜀**, TLS **139 통과·0 실패·0 건너뜀**, 브라우저 **4,963 통과·0 실패·49 건너뜀**, 비디오 **93 통과·0 실패·2 건너뜀**, PDF **443 통과·0 실패·0 건너뜀**, 데스크톱 **76 통과·1 실패·0 건너뜀**이었다(`build/lnx-01-current-full.log`). 이미지·오디오·Wasm·예제 모듈도 성공했다. 데스크톱 `WindowLifecycleTest.testOpeningAndClosingLeavesNothingBehind`에서 닫힌 탭 12개 중 1개가 20초간 수거되지 않아 Maven은 종료 1이고 이번 실행의 배포 압축은 생성되지 않았다. 브라우저의 Worker·그리드·루비·CJK 수정 사례와 SVG 링크 도형은 통과했고 Arial이 필요한 링크 전체 화소는 건너뛰었다.
- 같은 Java 6u24에서 실패한 탭 수거 사례를 독립 JVM으로 3회 실행하자 모두 12개 중 1개가 남았다(`build/lnx-01-lifecycle-repeat.log`). AWT 이벤트 큐에 빈 작업을 추가한 3회와 약한 참조 개수 확인을 별도 메서드로 분리한 3회도 모두 같은 실패였다(`build/lnx-01-lifecycle-{sentinel,count}-probe.log`). 단순히 대기나 검사 방법만 바꿔 통과시킨 결과는 없다.
- 진단용 실행의 힙에서 강한 참조 경로 하나가 X11 커서 관리자의 정적 관리자 → 닫힌 개발자 도구 `JDialog` → 콘솔 → `DevToolsEvaluation` → `BrowserSession` → 탭 패널로 이어졌다(`build/lnx-01-lifecycle-jhat-roots.html`). 이는 해당 힙에서 관찰한 경로이며 다른 경로가 없다는 증거는 아니다. 개발자 도구의 탭 내용만 분리한 임시 수정도 같은 수거 실패를 보였고(`build/lnx-01-lifecycle-product-probe.log`), 검증되지 않아 제품 소스에서 되돌렸다. 분석용 힙 덤프와 로그는 `build/lnx-01-lifecycle-*`에 있으며 저장소 커밋에는 포함하지 않는다.
- 사용자 요청으로 이 지점에서 작업을 일시 중지한다. 재개 시 닫힌 개발자 도구 창과 그 외 보유 경로를 더 분석하고 수거 및 개발자 도구 열기·닫기 회귀를 검증한 뒤 전체 회귀와 최신 배포 산출물을 다시 확인한다. 실제 물리 하드웨어 검증은 계속 제외하며 다음 기능 작업 P64-05-a는 P65보다 먼저 수행한다.

### 2026-12-20 Windows PC에서의 재확인

- 이 PC(Windows 10 Pro)에서 WSL `Ubuntu-26.04`는 한 번 시작됐으나(JDK 25만 있음), 같은 날 다시 시작하려 하자 `Wsl/Service/CreateInstance/CreateVm/HCS/ERROR_NO_SYSTEM_RESOURCES`로 두 번 실패했다(그때 물리 메모리 13.9 GB 중 4.5 GB 사용 가능).
- Linux용 JDK 6은 이 PC와 WSL에 없다. 받으려면 사용자 허락이 필요하다. 따라서 LNX-01의 남은 항목은 이 PC에서 진행하지 못했고 미완료로 유지한다. P55-05-b2(실제 마이크)와 P63-05-a2-b3(JPEG XL 전체 규격)은 2026-12-16 사용자 결정에 따라 생략한 상태 그대로다.

### 2026-12-23 WSL Ubuntu 26.04 실행 기록

환경: Windows 10 Pro의 WSL2 `Ubuntu-26.04`(커널 6.18.58.1, x86_64, WSL 메모리 13 GB). Maven 3.8.9는 Ubuntu OpenJDK 25.0.5.1에서 실행했다. 제품은 Azul Zulu `zulu6.22.0.3-jdk6.0.119-linux_x64.tar.gz`(https://cdn.azul.com/zulu/bin/, 64,378,729바이트, SHA-256 `dd4765b45d9f1fc319a6e5be0bbc79371582daa8fd77872d51072f16deca2625`, `openjdk version "1.6.0-119"`)로 컴파일·실행했다. 이 결과는 Oracle JRE 6u45 결과가 아니다. 셸 설정과 환경변수 설정은 바꾸지 않고 JDK 경로는 `-Dswp.jdk6.home`, TLS 시험 서버(Java 25) 경로는 해당 프로세스에만 전달했다. 저장소 복제본, Windows가 쓰는 Maven 저장소(`H:\Libraries\Maven`, `org/duckdns` 제외)의 사본, 공식 Opus 벡터 두 묶음은 WSL의 `~/swp-linux/`에 두었다. 창을 띄우는 시험은 Xvfb 가상 화면에서 실행했다. 실제 소리 장치는 Java Sound에 잡히지 않았다. 로그는 `build/lnx-01-wsl-*.log`, 화면은 `build/lnx-01-wsl-ui/`다.

회귀 결과:

| 모듈 | 결과 | 시험한 커밋 |
| --- | --- | --- |
| 엔진 | 1,004 통과·0 실패·0 건너뜀 | `988252d0` |
| TLS | 134 통과·0 실패, 서버가 필요한 5건은 경로를 바로잡아 별도 실행해 5 통과 | `988252d0`·`5f265def` |
| 브라우저 | 4,934 통과·6 실패·74 건너뜀. 그중 밑줄 1건은 `42e4d6f5`에서 고쳐 해당 스위트 3 통과 | `5f265def` |
| 비디오 | 93 통과·0 실패·2 건너뜀 | `988252d0` |
| PDF | 440 통과·4 실패·4 건너뜀 | `988252d0` |
| 데스크톱 | 77 통과·1 실패·0 건너뜀(TLS 시험 포함) | `5f265def` |
| 이미지·오디오·WebAssembly·예제 | Maven verify 성공(자체 회귀 실행 없음) | `988252d0` |

WebAssembly Core·WPT 시험(`tools/wasmtest`)은 Linux에서 실행하지 않았다.

이번에 고친 것:
- `pom.xml`의 JDK 6 검사가 `java version` 형식만 받아 Zulu의 `openjdk version "1.6…"`를 거부했다.
- `DateTest.testRoundTrips`: Zulu 6의 1900년 서울 오프셋은 +08:27:52인데 `toString()`은 분까지만 적으므로, 남는 초를 기대값에 반영했다. Windows 6u45는 +08:30이다.
- 제품 결함: Linux의 OpenJDK 6은 y가 0이 아닌 `GlyphVector.getOutline(x, y)`에 깨진 좌표(약 -67,108,856)를 돌려준다. 그래서 `text-decoration-skip-ink`가 동작하지 않았다. `TextRenderer`는 원점의 윤곽을 받아 옮긴다.
- 시험 전제: 줄 경계가 화소 중간일 때의 첫 줄 배경 검사, 클립한 채우기의 끝 화소 한 열 차이, Lucida 글꼴이 없는 JRE의 CSP 글꼴 사례 건너뜀.

남은 실패(Lucida 글꼴을 넣은 JDK 사본에서도 같았다):
- `TextPaintTest.testKoreanCombiningAndSurrogates`: `Monospaced` 글꼴에서 결합 부호가 있는 문자열의 `getStringBounds`·`TextLayout` 폭이 0이다. 고정폭 글꼴의 결합 문자가 겹쳐 그려질 수 있다.
- `SvgReferenceTest.testStrokes`: `BasicStroke.createStrokedShape`가 `IllegalPathStateException`을 던진다(OpenJDK의 Pisces 렌더러). `testShapesAndPaths`(큰 좌표)와 `testPatterns`는 화소 차이다.
- `CanvasPathsTest.testStrokeShapes`: 사각 끝 모양의 끝 화소 알파가 223이다(기대 255).
- PDF 4건: Pisces의 `NullPointerException`(타일 패턴 스텐실), `RasterFormatException`(중첩 투명도 그룹), 클립 화소 1건, ICC 색 1건.
- 데스크톱 `LookAndFeelTest`: GTK 룩앤필을 고른 뒤 Motif가 남는다.
- 이전 실패였던 닫은 탭 수거(`WindowLifecycleTest`)는 이번 실행에서 통과했다.

배포와 화면:
- tar.gz와 zip을 만들었다. tar.gz의 `swingwebpanel.sh`는 0755, `lib/`의 선택 JAR 네 개와 라이선스 파일을 확인했다.
- ASCII·공백 경로에서 런처는 PATH의 Java 6, `JAVA_HOME`만, Java 25 각각 `smoke ok`·종료 0, Java가 없으면 안내 뒤 종료 1이었다.
- 한글 경로에서는 Zulu 6이 빈 시험 JAR도 열지 못한다(`Could not find or load main class`). Java 25는 연다. 런처가 아니라 이 JRE의 한계다. 2026-12-16의 OpenJDK 6u38은 한글 경로에서 통과했다.
- `tools/mediamatrix` 8개 조합 모두 종료 0.
- WSLg 화면(`:0`): 배포판 앱의 창 생성, HTML·PDF의 화면 밖 그리기는 정상이다. `Robot` 캡처는 `libmawt.so`에서 SIGSEGV(종료 134)로 충돌한다.
- Xvfb: HTML(한글 포함)·밑줄 건너뛰기, 링크 클릭 이동, PDF 다음 쪽·확대, 오디오 컨트롤을 캡처로 확인했다. PDF 쪽 번호 입력칸의 숫자는 아래쪽이 잘려 보인다(Windows의 이전 캡처는 정상).
- 소리 출력, 물리 마이크·프린터는 확인하지 않았다(2026-12-16 사용자 결정).

LNX-01은 위 회귀 실패가 남아 미완료로 유지한다.

### 2026-12-23 OpenJDK 6 그리기 결함 네 건의 회피

위 남은 실패 중 예외 세 건과 폭 0 한 건을 제품 코드에서 피했다. 같은 Zulu 6u119로 다시 확인했다.

| 결함(OpenJDK 6) | 조건 | 회피 |
| --- | --- | --- |
| `IllegalPathStateException` | 길이가 있는 선분 없이 닫힌 부분 경로(`M Z`)의 `createStrokedShape` | `layout.SafeStroke`가 빈 닫기를 빼고 다시 그린다. SVG·캔버스·CSS shape·PDF가 쓴다 |
| 길이 0 선·점선에 끝 모양이 없음(위 예외에 가려 있던 차이) | 둥근·사각 끝 | 이 JRE로 판정되면 `SafeStroke`가 점·사각형을 더하고 0 점선을 0.01로 그린다 |
| `NullPointerException` | 빈 클립에서 채우기 | `pdf.PdfSafeFill`이 그리기를 건너뛴다 |
| `RasterFormatException` | 안티앨리어싱 도형이 그림 오른쪽·아래 끝에 닿고 PDF 혼합 합성기를 쓸 때 | `PdfSafeFill`이 덮임을 임시 그림에 그린 뒤 합성한다. 다른 JRE의 경로는 그대로다 |
| 결합 문자 묶음의 폭 0 | `Monospaced` 글꼴의 `getStringBounds` | `layout.CombiningMarks`가 배치 엔진 없이 글리프를 놓고 부호를 기본 글자 위에 겹친다 |

회피를 처음 넣었을 때 그림 크기를 `getDeviceConfiguration().getBounds()`로 읽었는데, `BufferedImage`에서는 먼저 만든 같은 종류 그림의 크기를 돌려줄 수 있어 시험 순서에 따라 화소가 빠졌다. 그림 크기를 직접 넘기도록 고쳤고 `PdfSafeFillTest`를 더했다.

Linux 결과(커밋 `325cf02b`): 엔진 1,004 통과, TLS 134 통과·5 건너뜀, 브라우저 4,943 통과·3 실패·74 건너뜀, 비디오 93 통과·2 건너뜀, PDF 443 통과·2 실패·4 건너뜀, 데스크톱 77 통과·1 실패. 로그는 WSL `~/swp-linux/logs/`다.

남은 실패(모두 화소·화면 차이): `CanvasPathsTest.testStrokeShapes`(끝 화소 알파 223), `SvgReferenceTest.testPatterns`·`testShapesAndPaths`(큰 좌표), PDF 클립 화소 1건·ICC 색 1건, GTK 룩앤필 1건. 한 번의 실행에서만 `MixedDocumentsIntegrationTest.testSvgSmilTimeEvents`가 시간 초과였고 `SvgDecoderTest.testUseBombIsBounded`가 제한 20초를 0.3초 넘겼다. 뒤의 실행에서는 둘 다 통과했고 후자는 단독 실행에서도 통과했다.

### 2026-12-23 완료 처리

사용자 결정으로 LNX-01을 완료 처리한다. 아래는 고치지 않고 남기는 OpenJDK 6 환경의 차이다. 화소 차이와 GTK 룩앤필은 Windows의 Oracle 6u45에서는 통과하지만 원인을 끝까지 추적하지는 않았다.

- 화소 차이 5건: `CanvasPathsTest.testStrokeShapes`, `SvgReferenceTest.testPatterns`·`testShapesAndPaths`, `PdfGraphicsTest.testFillClipAndRotation`, `PdfTransparencyGroupTest.testCalibratedAndIccGroupSpaces`
- GTK 룩앤필을 고른 뒤 Motif가 남는다.
- PDF 도구 모음 쪽 번호 입력칸의 숫자 아래가 잘린다(원인 미확인).
- 실제 화면의 `Robot` 캡처가 `libmawt.so`에서 충돌한다. 한글 폴더의 JAR를 Zulu 6이 열지 못한다.
- 간헐 실패 2건: `testSvgSmilTimeEvents` 시간 초과, `testUseBombIsBounded`의 20초 제한 초과.
- 실제 마이크(§4의 마지막 항목)·스피커·프린터는 확인하지 않았다. 입력 장치가 있는 Linux에서 `uicheck.MicrophoneProbe`로 확인할 수 있다.
