# LNX-01 Linux 실기 검증

Linux 시스템에서 이어서 실행할 검증이다. Windows에서는 JRE 6u45로 독립 JAR 및 배포 실행 JAR의 미디어 조합을 확인했고, tar.gz의 셸 런처는 Git Bash로 실행했다. 실제 Linux 실행은 WSL의 `HCS/ERROR_NO_SYSTEM_RESOURCES`로 확인하지 못했다. [기존 배포 검증](dist.md)

## 1. Linux JDK로 배포 빌드

- [ ] Linux 배포판·커널·아키텍처와 `java -version`, `"$JAVA6_HOME/bin/javac" -version`, `mvn -version`을 기록한다. Maven은 JDK 8 이상으로 실행한다. 제품 호환성은 Linux의 JDK·JRE 6으로 검증하고 다른 JRE 결과와 구분한다.
- [ ] 아래 명령으로 전체 회귀와 두 배포 파일을 만든다. 통과·실패·건너뜀을 기록한다. Linux 화면 서버나 장치가 필요한 사례는 해당 환경에서 실행할 때까지 미확인으로 둔다.

```sh
mvn -B -Pdesktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf clean verify
```

## 2. tar.gz와 런처

- [ ] `desktopapp/target/dist/`의 Linux tar.gz를 공백과 한글이 들어간 쓰기 가능한 폴더에 푼다. `tar -tvf`에서 셸 런처의 0755 실행 권한을 확인한다. `lib/`의 이미지·오디오·비디오·PDF JAR, 프로젝트 라이선스와 제3자 고지를 확인한다.
- [ ] `launcher` 변수에 압축을 푼 `swingwebpanel.sh`의 절대 경로를 넣고 아래 순서로 실행한다. 첫 두 명령은 `desktopapp TLS=module`, `desktopapp smoke ok`와 종료 0을 기대한다. 세 번째 명령은 설치 안내와 종료 1을 기대한다. 배포 폴더 밖에서 시작 주소를 인수로 넘기는 실행도 확인한다.

```sh
env PATH="$JAVA6_HOME/bin:$PATH" JAVA_HOME=/nonexistent "$launcher" --smoke
env PATH=/nonexistent JAVA_HOME="$JAVA6_HOME" "$launcher" --smoke
env PATH=/nonexistent JAVA_HOME= "$launcher" --smoke
```

## 3. 미디어 모듈과 화면

- [ ] 아래 명령으로 제품 JAR 8개 조합을 모두 실행한다. 압축을 푼 앱에서도 `lib/`의 선택 JAR를 조정해 기본 구성과 전체 구성을 열어 본다. 기본 이미지·음성, 선택 형식의 표시와 오류, Canvas·Web Audio, AV1·VP9·VP8과 선택 Opus 트랙을 확인한다. AAC·H.265는 미지원 응답을 확인한다.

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
