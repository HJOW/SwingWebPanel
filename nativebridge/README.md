# SwingWebPanel nativebridge

루트의 전체 빌드에는 이 모듈이 들어가지 않습니다. 먼저 루트에서 같은 버전의 브라우저와 엔진, 시험용 JAR를 Maven 로컬 저장소에 설치합니다. 그 다음 `nativebridge` 디렉터리에서 별도로 빌드합니다.

```sh
mvn -B -pl browser -am -DskipTests install
cd nativebridge
mvn -B clean install
```

`target/swingwebpanel-nativebridge.jar`가 생성됩니다. 데스크톱 선택 배포에 사용할 때는 위와 같이 `install`까지 실행합니다. JAR 생성 및 검증만 필요하면 두 번째 Maven 명령에서 `install` 대신 `verify`를 사용할 수 있습니다. 브라우저 API나 프로젝트 버전이 바뀌면 첫 명령부터 다시 실행합니다. `-Dmaven.test.skip=true`는 시험용 JAR 생성을 막으므로 첫 명령에서 사용하지 마십시오. Maven 자체와 별도로 Java 클래스 컴파일 및 시험에 JDK 6이 필요합니다. 이후 설명의 경로는 저장소 루트 기준입니다.

## 네이티브 파일 다시 만들기

- Windows에서 Visual Studio의 x64·ARM64 C++ 빌드 도구와 Windows SDK를 설치한 뒤 `nativebridge\build.bat`를 실행합니다. Visual Studio 루트는 `VSROOT`, JDK 6은 `JAVA6_HOME`으로 지정할 수 있습니다. MSVC 14.52와 JDK 6u45의 JNI 헤더로 두 DLL을 빌드했습니다.
- Linux에서 x86_64와 aarch64용 GCC, 해당 libc 개발 파일과 JNI 헤더를 준비하고 `sh nativebridge/build.sh`를 실행합니다. `CC_X64`, `CC_ARM64`로 컴파일러를 지정합니다. 기본 JDK는 `JAVA6_HOME` 또는 `/usr/lib/jvm/java-6-openjdk`입니다. 다른 JDK의 Linux 헤더를 사용하려면 `JNI_HOME`을 직접 지정합니다. WSL Ubuntu 26.04에서 GCC 15와 OpenJDK 17 헤더로 두 SO를 빌드했습니다.

```sh
JNI_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
CC_X64=x86_64-linux-gnu-gcc-15 CC_ARM64=aarch64-linux-gnu-gcc-15 \
sh nativebridge/build.sh
```

두 스크립트는 `src/main/resources/native/`의 해당 OS 파일만 갱신합니다. 소스 변경 뒤에는 영향을 받는 모든 대상을 다시 빌드하십시오. Maven은 네 파일의 SHA-256 목록을 생성하고 JAR 안에서 경로·중복·헤더·해시를 검사합니다. 이 검사는 패키징 오류를 감지하며 배포자 인증은 별도로 필요합니다. 코덱은 포함하지 않습니다. [실기 조건과 검증 기록](../docs/progress/nativebridge.md)을 참고하십시오.

## Windows 재생 시험 자료

Windows x64에서 `nativebridge\fixtures.bat`을 실행하면 설치된 Media Foundation 인코더를 사용해 `nativebridge/build/fixtures/` 아래에 160×96, 30fps, 2초 H.264 표본 두 개를 만듭니다. `colors.mp4`는 무음이고 `pulses.mp4`는 48kHz 스테레오 AAC의 왼쪽 채널에 시험 펄스 두 개를 넣습니다. 영상은 1초 지점에서 빨강에서 파랑으로 바뀝니다. 시험용 실행 파일과 자료는 제품에 포함하지 않습니다.

## Linux 미디어 빌드

GStreamer 1.x 코어와 app 개발 헤더가 필요합니다. 기본값은 `pkg-config --cflags gstreamer-app-1.0`입니다. 교차 빌드 시 대상별 헤더 경로를 `GST_CFLAGS_X64`, `GST_CFLAGS_ARM64`로 전달하거나 두 대상에서 같은 헤더를 사용할 수 있으면 `GST_CFLAGS`를 지정하십시오. 실행 시 시스템의 GStreamer와 플러그인만 조회합니다. 패키지를 설치하거나 코덱을 배포하지 않습니다.

## Linux 재생 시험 자료

저장소 루트에서 시험용 GStreamer의 `gst-launch-1.0`과 base·good 요소를 사용할 수 있는 셸에서 다음 명령으로 생성합니다. 디코더와 시험 파일은 제품에 포함하지 않습니다.

```sh
# 저장소 루트에서 실행합니다.
mkdir -p nativebridge/build/fixtures
cd nativebridge/build/fixtures
for codec in vp8 vp9; do
gst-launch-1.0 -q -e webmmux name=mux ! filesink location=colors-$codec.webm concat name=c ! videoconvert ! video/x-raw,format=I420,width=160,height=96,framerate=30/1 ! ${codec}enc deadline=1 keyframe-max-dist=10 ! queue ! mux.video_0 videotestsrc num-buffers=30 pattern=red ! c. videotestsrc num-buffers=30 pattern=blue ! c. || exit 1
done
gst-launch-1.0 -q -e webmmux name=mux ! filesink location=pulses-vp8.webm videotestsrc num-buffers=60 pattern=green ! video/x-raw,format=I420,width=160,height=96,framerate=30/1 ! vp8enc deadline=1 ! queue ! mux.video_0 concat name=c ! audio/x-raw,rate=48000,channels=2 ! audioconvert ! opusenc ! queue ! mux.audio_0 audiotestsrc num-buffers=50 samplesperbuffer=480 wave=silence ! c. audiotestsrc num-buffers=50 samplesperbuffer=480 wave=square ! c. audiotestsrc num-buffers=100 samplesperbuffer=480 wave=silence ! c.
```

## 그래픽 시험

Linux 빌드는 EGL 1.5 개발 헤더도 사용합니다. 실행 시에는 X11과 EGL을 조회합니다. `GraphicsTest`는 37×29 오프스크린 표본을 확인합니다. TestRunner에 `-Dswp.test.gpu=hardware`를 지정하면 가속 불가를 실패로 처리하고 `-Dswp.test.gpu=reject`를 지정하면 소프트웨어 렌더러나 표시 장치 부재에서 GPU가 거부되는지 확인합니다. 기본 WSL의 렌더러가 llvmpipe인 경우와 실제 GPU를 사용하는 경우의 차이는 [시험 기록](../docs/progress/nativebridge.md)을 참조하십시오.

### 빌드한 JAR로 WebGL 검사하기

저장소 루트에서 `mvn -B install`을 실행한 뒤 `nativebridge`로 이동해 `mvn -B clean install`을 실행합니다. 이후 명령은 해당 디렉터리에서 실행합니다. 실행 중 창을 표시할 수 있는 환경이 필요합니다. 모듈이 실제로 로드되는지 확인하기 위해 클래스패스에 브리지 JAR를 지정합니다.

Windows PowerShell에서 JRE 6으로 실행하는 예입니다.

```powershell
$java = 'C:\Program Files\Java\jdk1.6.0_45\bin\java.exe'
$cp = 'target/swingwebpanel-nativebridge.jar;target/test-classes;../browser/target/swingwebpanel.jar;../engine/target/swingwebpanel-js-tests.jar'
$runner = 'org.duckdns.hjow.swingwebpanel.testing.TestRunner'
& $java '-Dswp.test.gpu=hardware' '-Dswp.test.filter=BridgeWebGL' -cp $cp $runner --scan target/test-classes
```

Linux에서는 `JAVA_HOME`을 시험에 사용할 JDK로 설정합니다. 드라이버를 별도로 지정할 때는 시험 출력에 보고된 장치를 함께 확인합니다.

```sh
cp='../browser/target/swingwebpanel.jar:../engine/target/swingwebpanel-js-tests.jar:target/swingwebpanel-nativebridge.jar:target/test-classes'
"$JAVA_HOME/bin/java" -Djava.awt.headless=false -Dswp.test.gpu=hardware -Dswp.test.filter=BridgeWebGL -cp "$cp" org.duckdns.hjow.swingwebpanel.testing.TestRunner --scan target/test-classes
```

### Khronos 원본 페이지 선택하기

[고정 리비전의 ZIP](https://codeload.github.com/KhronosGroup/WebGL/zip/2b9666b8a8d14939e0f3133b6b1e74f0e41b8d4b)을 `nativebridge/build/khronos/webgl.zip`에 둡니다. 위 PowerShell 명령의 변수에 이미지·비디오 모듈을 더해 WebGL 2의 GLSL 3.00 페이지 34개를 실행하는 예입니다.

```powershell
$cp += ';../image/target/swingwebpanel-image.jar;../video/target/swingwebpanel-video.jar'
& $java -Xmx768m '-Dswp.test.filter=BridgeKhronos' '-Dswp.test.timeout=3600000' '-Dswp.khronos.zip=build/khronos/webgl.zip' '-Dswp.khronos.version=2.0.0' '-Dswp.khronos.video=true' '-Dswp.khronos.quiet=true' '-Dswp.khronos.cases=/conformance2/glsl3/' '-Dswp.khronos.ms=60000' -cp $cp $runner --scan target/test-classes
```

`swp.khronos.cases`는 ZIP 안의 페이지 경로에 적용할 정규식입니다. 이 옵션을 빼면 전체 목록이 대상이 됩니다. `swp.khronos.start` 이상 `swp.khronos.stop` 미만의 0부터 시작하는 번호를 지정해 긴 목록을 분할할 수 있습니다. `swp.khronos.ms`는 페이지 하나의 완료 보고 대기 시간이며 단위는 밀리초입니다. 페이지 자체의 스크립트 실행 한도와 전체 시험 한도인 `swp.test.timeout`도 적용됩니다. 미완료·실패·건너뜀을 구분한 [장치별 결과](../docs/progress/nativebridge.md)를 참고하십시오.

진행 보고가 느린 페이지를 장시간 시험할 때는 `-Dswp.khronos.ms=900000 -Dswp.khronos.stallMs=45000`을 함께 지정할 수 있습니다. 이 설정의 전체 대기 상한은 페이지당 15분이며 45초 동안 진행 보고가 바뀌지 않으면 시간 초과로 기록합니다. 스크립트가 중단된 경우 마지막 실패 보고를 기다리는 시간은 최대 3초입니다. `stallMs` 기본값은 0으로 기존 전체 대기 상한만 적용합니다. 브라우저의 스크립트 시간·단계 한도는 그대로 유지됩니다. 긴 목록은 시험 전체의 `swp.test.timeout`도 충분히 지정하거나 구간별로 실행하십시오.
