# LNX-01 Linux 실기 검증

Linux 시스템에서 이어서 실행할 검증이다. Windows에서는 JRE 6u45로 독립 JAR 및 배포 실행 JAR의 미디어 조합을 확인했고, tar.gz의 셸 런처는 Git Bash로 실행했다. 실제 Linux 실행은 WSL의 `HCS/ERROR_NO_SYSTEM_RESOURCES`로 확인하지 못했다. [기존 배포 검증](dist.md)

## 1. Linux JDK로 배포 빌드

- [x] Linux 배포판·커널·아키텍처와 `java -version`, JDK 6 `javac -version`, `mvn -version`을 기록한다. Maven은 JDK 8 이상으로 실행한다. 제품 호환성은 Linux의 JDK·JRE 6으로 검증하고 다른 JRE 결과와 구분한다.
- [ ] 아래 명령으로 전체 회귀와 두 배포 파일을 만든다. 통과·실패·건너뜀을 기록한다. Linux 화면 서버나 장치가 필요한 사례는 해당 환경에서 실행할 때까지 미확인으로 둔다.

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

- [ ] Linux 데스크톱 세션에서 앱의 창, HTML 탐색, 오디오 출력과 PDF 도구 모음을 확인한다. 출력 장치 또는 PDF 프린터가 없으면 확인 가능한 화면·재생기 상태와 장치에서 확인하지 못한 동작을 각각 기록한다.

## 4. Linux 플랫폼 및 입력 장치

- [ ] 루프백 HTTP 서버로 이동해 요청 `User-Agent`와 문서·Worker·팝업의 `navigator.userAgent`·`navigator.platform`을 대조한다. `X11; Linux x86_64` 또는 실제 JVM 아키텍처에 맞는 값과 User-Agent 추가 문자열을 확인한다. Windows에서 합성 Linux 입력을 시험한 P63-13-a의 후속 확인이다. [API 계약 5.1절](../API_CONTRACT.md)
- [ ] 실제 마이크를 사용할 수 있는 Linux 세션에서 Java Sound의 입력 장치를 기록한다. JRE 6으로 `uicheck.MicrophoneProbe`를 실행해 PCM 표본 수신과 해제를 확인한다. 장치가 없거나 도구가 종료 2를 반환하면 P55-05-b2의 실기 결과를 미확인으로 남긴다. [장치 검사 방법](../../tools/uicheck/README.md) · [이전 장치 결과](webrtc.md#p55-05-b2-실제-입력-장치)

## 결과 기록

사용한 Linux와 JDK 버전, 각 명령과 종료 코드, 결과 파일 위치를 이 문서와 `docs/PROGRESS.md`에 기록한다. 실제 Linux에서 통과한 항목만 완료 표시하고 장치나 화면 서버가 필요한 미확인 항목에는 재실행 조건을 남긴다.

### 2026-12-16 Linux 실행 기록

- Debian 13.8 x86_64, 커널 6.12.121+deb13-amd64, X11 `:2`. Maven 3.9.11은 Debian OpenJDK 25.0.5.1에서 실행했다. 제품은 Debian 보관소의 OpenJDK 1.6.0_38(IcedTea6 1.13.10, JDK·JRE와 공통 라이브러리·2016d 시간대 자료)을 `/tmp/swp-linux-tools/`에 풀어 컴파일·실행했다. 시스템 설치와 영구 환경변수 변경은 하지 않았으며 `JAVA6_HOME`은 필요한 프로세스에만 전달했다. 이 결과는 Oracle JRE 6u45 결과가 아니다.
- `mvn -B -Pdesktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf -Dswp.jdk6.home=... clean verify`는 엔진에서 947 통과·1 실패로 종료 1. 사용자 요청 뒤 `verify`를 다시 실행해 같은 결과가 나왔다(`build/lnx-01-maven.log`, `build/lnx-01-full-rerun.log`). `DateTest.testRoundTrips`는 1900년 서울의 초 단위 시간대 오프셋을 분 단위 문자열로 왕복할 때 52초 차이였다. 전체 회귀 통과는 아니다.
- 별도의 `-DskipTests install`은 종료 0이며 두 배포판을 생성했다(`build/lnx-01-build.log`). `tar -tvzf`에서 sh 0755, 네 선택 JAR 및 라이선스 파일을 확인했다. `/tmp/swp-linux-tools/배포 시험/`에서 PATH Java 6과 `JAVA_HOME` Java 6은 각각 smoke 통과·종료 0, 둘 다 없으면 안내 후 종료 1, PATH Java 25는 `TLS=JRE`·종료 0이었다. `/tmp`에서 시작 URL을 전달한 앱이 루프백 서버의 `/devtools.html`을 요청했다(시간 제한으로 앱 종료 코드 124).
- `tools/mediamatrix`의 Java 6 검사 8개 조합과 압축 해제 앱의 기본·전체 구성은 각각 종료 0이었다. 기본 구성의 배포 런처 smoke도 종료 0이었다.
- X11에서 데스크톱 앱의 로컬 HTTP HTML과 오디오 컨트롤, 두 쪽 PDF 및 도구 모음을 화면 밖 그리기 결과로 확인했다(`build/lnx-01-ui/`). 시스템에 한국어 글꼴이 있지만 이 JRE에서 HTML 한국어 일부가 네모로 표시됐다. 실제 화면을 `--shot`으로 캡처할 때 이 구형 JRE의 `libmawt.so`가 SIGSEGV로 종료 134(`build/lnx-01-xrobot-hs_err.log`); 실제 화면 캡처는 미확인이다.
- 페이지의 사용자 에이전트는 `swingwebpanel/0.5 (X11; Linux x86_64)`, `navigator.platform`은 `Linux x86_64`였다. HTTP 요청과 팝업의 상속 시험은 통과했다. Worker를 포함한 전체 대조 결과는 회귀 기록을 확인한다.
- 사용자 지시에 따라 실제 물리 마이크·스피커·프린터 검증은 생략한다. 지시 전 Java Sound 검사에서는 48kHz 1,920프레임을 읽고 닫았으나 입력 장치의 물리 여부를 확인하지 못했으므로 P55-05-b2의 실제 물리 마이크 통과로 간주하지 않는다.
