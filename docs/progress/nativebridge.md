# 선택형 nativebridge의 계약과 검증 기록

## P68-01 기준 (2026-12-29)

[공개 계약 5.70](../API_CONTRACT.md#570-선택형-nativebridge-p68)과 [구조](../ARCHITECTURE.md#선택형-nativebridge-p68)를 기준으로 한다. 아래는 기대 결과이며 실제 통과 기록은 각 작업에 추가한다.

| 사례 | 구성과 입력 | 기대 결과 |
| --- | --- | --- |
| NB-01 | 두 JAR 없음 또는 손상된 브리지 단독 | 3D는 null, 비디오 미지원, 2D·문서·기본 오디오 정상 |
| NB-02 | video만 있음 또는 브리지 설정 끔 + video | 브리지 로딩 0회, WebM은 기존 공급자 |
| NB-03 | 브리지만 있음, GPU만 초기화 성공 | 가속 가능한 버전만 노출, 비디오 미지원 |
| NB-04 | 브리지만 있음, 시스템 재생만 가능 | 3D는 null, 설치된 디코더에 한해 MP4 재생 |
| NB-05 | 두 JAR, WebM 양쪽 지원, H.264·HEVC MP4와 무음 영상 | 중복 형식은 시스템 우선, 미지원은 video에 한 번 위임, WebRTC VP8 유지 |
| NB-06 | 비디오 끔, 브리지 켬 | 재생 공급자 없음, 그래픽 설정 유지 |
| NB-07 | 두 패널과 Worker, 전환·취소·이동·폐기 반복 | 패널 간 격리, 지연 콜백 차단, 소유 자원과 임시 파일 정리 |
| NB-08 | 데스크톱 설정 저장 후 재실행, JAR 제거·복원 | 두 설정 보존, 끈 상태에서 추출 없음 |
| NB-09 | 정상·소프트웨어 GPU, 화면 겹침, 손실·복원, 적합성 시험 | 장치 검증 후 가속 허용, 버전별 화소·오류·이벤트 확인 |

## 플랫폼별 실기 조건

| OS | JVM 프로세스 | 내장 파일 (native/ 기준) | 시스템 재생 | 그래픽 후보 |
| --- | --- | --- | --- | --- |
| Windows | x64 | windows-x64/swpbridge.dll | Media Foundation | D3D11 또는 OpenGL |
| Windows | ARM64 | windows-arm64/swpbridge.dll | Media Foundation | D3D11 또는 OpenGL |
| Linux | x64 | linux-x64/libswpbridge.so | GStreamer 1.x | EGL·OpenGL |
| Linux | ARM64 | linux-arm64/libswpbridge.so | GStreamer 1.x | EGL·OpenGL |

JDK 6으로 Java 코드를 컴파일한다. JRE 6u45의 실제 회귀와 플랫폼별 추가 JVM 실행을 분리한다. 설치 OS와 JVM이 다르면 프로세스 ABI를 따른다. ARM64는 해당 JVM을 명시하고 실기 전까지 미검증이다. 각 행에 OS·JVM·라이브러리 버전, 드라이버와 장치명, 가속 증거, 컨테이너·영상 프로파일·음성별 성공과 실패를 남긴다. WSL 결과도 별도 구분한다.

## 판정 자료

2026-12-29 `tools/webfetch`(Zulu 25)로 확인했다. 개발 중 수정되는 본문과 적합성 시험은 동일한 [Khronos WebGL 리비전](https://github.com/KhronosGroup/WebGL/tree/2b9666b8a8d14939e0f3133b6b1e74f0e41b8d4b)의 `specs/latest/1.0`, `specs/latest/2.0`과 `sdk/tests`로 고정한다. [WebGL 1.0.3](https://registry.khronos.org/webgl/specs/1.0.3/)(GLSL ES 1.00)과 [WebGL 2.0.0](https://registry.khronos.org/webgl/specs/2.0.0/)(GLSL ES 3.00)을 비교해 차이를 기록한다. 필수 시험의 성공·실패·건너뜀을 버전과 장치별로 센다.

[Windows 지원 코덱](https://learn.microsoft.com/en-us/windows/apps/develop/media-authoring-processing/supported-codecs)과 [GStreamer playbin](https://gstreamer.freedesktop.org/documentation/playback/playbin.html)은 기능 탐색의 참고 자료다. 지원 여부는 설치된 시스템의 조회 결과와 실제 디코딩으로 확인한다. 코덱을 설치하거나 배포하지 않는다.

## P68-04~05 빌드와 로딩 결과 (2026-12-29)

[재현 명령](../../nativebridge/README.md)에 따라 만든 DLL과 SO를 Maven 선택 JAR에 넣었다. `NativeLibraryImage`는 네 엔트리와 해시를 확인한다. `NativeBridgeLoader`는 자기 코드와 같은 로컬 JAR 또는 빌드 디렉터리에서만 읽고 사용자 홈의 `.swingwebpanel-native` 아래에 임의 이름으로 기록한다. 절대 경로로 로딩하기 전에 다시 검사하고 ABI 1과 컴파일 대상을 JNI에서 대조한다. 실패 결과는 클래스 로더마다 보존한다.

- Windows x64 JRE 6u45와 Ubuntu 26.04 WSL x64 OpenJDK 17.0.21.1에서 같은 배포 JAR의 실제 JNI 조회와 모듈 시험 5건을 통과했다. WSL 사용자 캐시에 푼 JDK의 설정 파일 링크를 같은 캐시의 etc로 수정하고 재실행했다.
- Linux는 로딩 직후 파일과 전용 하위 디렉터리를 삭제한다. Windows에서 열린 DLL은 즉시 삭제되지 않아 종료 시도 후에도 남을 수 있다. 다음 실행에서 하루가 지난 전용 이름의 잠기지 않은 DLL을 정리한다.
- Windows ARM64와 Linux ARM64는 교차 컴파일과 PE·ELF 헤더 판정만 완료했다. 실제 ARM64 실행은 P75-04에서 별도로 확인한다. 이 결과는 코덱과 GPU 가속 지원 판정에 사용하지 않는다.

## P69-01-a Windows 디코더 조회 (2026-12-29)

Windows SDK 10.0.26100.0의 mfapi.h, mfreadwrite.h와 Microsoft의 [MFTEnumEx](https://learn.microsoft.com/en-us/windows/win32/api/mfapi/nf-mfapi-mftenumex), [MFCreateSourceReaderFromByteStream](https://learn.microsoft.com/en-us/windows/win32/api/mfreadwrite/nf-mfreadwrite-mfcreatesourcereaderfrombytestream)를 참고했다(2026-12-29 tools/webfetch, Zulu 25). mfplat.dll과 mfreadwrite.dll은 시스템 디렉터리에서 미디어 요청 시에만 열고 실패하면 비디오 가용성만 0으로 둔다.

Windows x64 JRE 6u45에서 MFTEnumEx로 두 번 열거한 비트 값은 893이었다. 하위 비트부터 H.264, HEVC, VP8, VP9, AV1, AAC, Opus, Vorbis, MP3, FLAC 순이다. HEVC와 Vorbis는 열거되지 않았다. 등록 정보는 컨테이너·프로파일별 실제 재생을 보장하지 않는다. 두 DLL을 dumpbin /dependents로 검사해 ole32.dll과 KERNEL32.dll만 정적으로 필요한 것을 확인했다. ARM64 실행과 미디어 기능이 빠진 Windows의 동작은 미확인이다.

## P69-02-a1 Windows 표본 (2026-12-29)

[Sink Writer 문서](https://learn.microsoft.com/en-us/windows/win32/medfound/tutorial--using-the-sink-writer-to-encode-video), [위치 지정](https://learn.microsoft.com/en-us/windows/win32/api/mfreadwrite/nf-mfreadwrite-imfsourcereader-setcurrentposition), [RGB32 변환](https://learn.microsoft.com/en-us/windows/win32/medfound/mf-source-reader-enable-video-processing)을 tools/webfetch(Zulu 25)로 확인했다. [생성 방법](../../nativebridge/README.md)에 따라 Windows x64에서 colors.mp4 2,637바이트, pulses.mp4 24,412바이트를 만들었다. 두 파일은 주어진 URL이나 타인의 영상·음악을 사용하지 않고 테스트 코드로 생성한다.

## P69-02 Windows 재생 (2026-12-29)

- Windows x64 JRE 6u45에서 같은 MP4를 파일과 메모리로 열어 0초·1.5초·0.2초의 화소와 길이를 대조했다. 두 음성 펄스의 간격과 역방향 탐색 후 위치는 오차 4프레임 이내였다. 음성 표본 항목이 미지원인 경우 영상은 유지했고 중간에 잘린 입력은 CORRUPT로 거부했다.
- `SystemVideoProvider`는 등록된 디코더와 선언을 비교해 지원 가능성이 있으면 maybe를 반환한다. `WindowsVideoSource`는 첫 프레임을 실제로 얻은 뒤 재생 경로를 확정한다. AV1에서 첫 출력 속성 변경을 무조건 거부하던 문제를 수정한 뒤 selectable-vp8.webm, vp9-seek.webm, av1-hidden.webm 세 표본이 Windows에서 열렸다. 동적 해상도 변경은 추가 검증이 필요하다.
- HTTP로 제공한 colors.mp4를 HTML video/source와 독립 VideoPlayer에서 열고 각각 탐색했다. 요청은 각 1회였다. 재생·일시정지, 두 소스 중 하나를 읽는 도중 종료, 남은 소스의 프레임과 스레드 종료를 확인했다. 두 JAR 구성의 AV1에서 WindowsVideoSource가 선택됐다. HEVC 등록과 실기, ARM64 실행, 다중 트랙과 사이트별 호환성은 확인하지 못했다.

## P70-01-a Linux 시스템 조회 (2026-12-29)

- [GStreamer 초기화](https://gstreamer.freedesktop.org/documentation/gstreamer/gst.html), [팩토리 목록 필터](https://gstreamer.freedesktop.org/documentation/gstreamer/gstelementfactory.html), [appsrc](https://gstreamer.freedesktop.org/documentation/app/appsrc.html), [appsink](https://gstreamer.freedesktop.org/documentation/app/appsink.html), [decodebin](https://gstreamer.freedesktop.org/documentation/playback/decodebin.html) 문서와 Ubuntu 26.04의 GStreamer 1.28.2 헤더를 대조했다. GStreamer 코어·app은 LGPL 2.1 이상 시스템 라이브러리다. 헤더로 함수 원형을 검사하고 실행 시 동적으로 심볼을 얻는다. 해당 라이브러리와 플러그인은 배포하지 않는다.
- WSL x64 OpenJDK 17에서 별도 JVM 세 개로 시험했다. `LD_LIBRARY_PATH`에 열 수 없는 코어 파일을 먼저 두거나 기본 코어만 사용하면 결과는 0이었다. 별도 시험용 디렉터리에 Ubuntu base·good과 VPx·Opus·Vorbis 의존 파일을 풀어 `GST_PLUGIN_PATH`와 독립 `GST_REGISTRY`로 실행하면 3276이었다. MP4(1024), WebM(2048), VP8(4), VP9(8), Opus(64), Vorbis(128)다. 등록만으로 재생을 확정하지 않는다.
- GCC 15로 두 ELF를 빌드했다. x64의 `readelf -d`에서 NEEDED는 libc.so.6 하나다. ARM64에서는 실행하지 못했다. GLib 2.88의 공통 64비트 리틀 엔디언 설정 헤더를 사용했다.

## P70-01-b·P70-02 Linux 시스템 재생 (2026-12-29)

- WindowsVideoSource를 공통 `SystemVideoSource`로 변경했다. Linux는 같은 소유 스레드에서 GStreamer 1.28.2의 로컬 appsrc와 독립된 영상·음성 appsink를 관리한다. 컴포넌트의 URL을 시스템에 전달하지 않는다. 입력은 메모리나 일반 파일로 한정하고 MP4와 WebM 표지를 검사한다. 실제 첫 표본을 수신하기 전에는 재생 성공으로 처리하지 않는다.
- [시험 자료 생성 명령](../../nativebridge/README.md)으로 만든 두 색상 표본 및 0.5~1초에 신호가 있는 스테레오 Opus를 사용했다. 앞뒤 탐색의 영상 화소, 무음·음성 구간, 끝에서의 부분 읽기, 동시에 판독기 하나를 닫을 때 다른 영상의 연속성, 스레드 종료를 확인했다. 첫 영상과 음성 트랙만 연다. 가변 해상도와 긴 영상의 동기화는 추가 검증이 필요하다.
- WSL x64 OpenJDK 17에서 GStreamer 시험 구성을 사용했다. Windows 시험용 H.264를 열면 디코더 누락이 반환됐다. 오류 버스를 100ms마다 확인해 3초간 대기하던 경우를 줄였다. HTML과 독립 플레이어에서 VP8을 각각 1회 요청해 160×96과 탐색을 확인했다. 두 모듈 구성에서 VP8은 시스템, AV1은 CPU로 열렸다. 클래스 디렉터리를 먼저 검색한 WSL 실행은 첫 로딩이 지연돼 제한 시간을 넘겼다. 브라우저와 시험 JAR를 클래스 경로 앞에 두고 같은 시간 제한으로 재검증했다.
- 기본 WSL의 코어 단독 구성에서는 재생할 수 없다. HEVC와 Linux H.264의 디코더 설치 환경, Linux ARM64 실기는 미검증이다.

## P71-02-a WebM 트랙과 출력 (2026-12-29)

- 두 모듈을 함께 둔 JDK 6u45에서 `WebmSwingTest` 24건 중 처음 7건이 실패했다. HTML·DASH·MediaSource의 트랙 목록, 전환, MediaRecorder 재생, VP9 프로파일과 AV1 색상을 보완하여 같은 24건이 모두 통과했다. CPU 전용 시험의 기대 화소를 바꾸지 않았다.
- `SystemVideoProvider`는 `TrackPlayback.VideoTracks`를 구현한다. 64 MiB 이내 WebM은 공통 색인에서 식별자·언어와 선택 정보를 읽는다. 여러 오디오 트랙의 혼합이나 시스템에서 탐색할 수 없는 스트림은 미지원으로 분류해 가능하면 기존 공급자가 처리한다. MP4 및 공통 색인이 없는 경우에는 첫 번째 영상과 실제 출력 가능한 첫 번째 음성만 표시한다.
- Windows의 영상 트랙 변경은 기존 출력 형식 재설정을 피하고, Linux는 같은 입력에서 해당 영상 패드로 영상 파이프라인만 재구성한다. 두 OS x64에서 같은 0.31초에 빨강→파랑→빨강 및 트랙 해제를 확인했다.
- Windows에서 AV1 Main 10의 시스템 RGB32와 기존 참조 화소가 달랐다. [시스템 출력 형식 선택](https://learn.microsoft.com/en-us/windows/win32/api/mfreadwrite/nf-mfreadwrite-imfsourcereader-setcurrentmediatype)과 [P010 표본 배치](https://learn.microsoft.com/en-us/windows/win32/medfound/10-bit-and-16-bit-yuv-video-formats) 문서를 확인하고 시스템이 복호한 10비트 표본에 기존 SDR 표시 규칙의 색차 보간과 범위·행렬 변환을 적용했다. 제한 범위 12프레임, 전체 범위 5프레임의 전체 RGB가 기존 참조와 일치했다. HDR 출력은 광고하지 않는다.
- 기본 `mvn -B -o verify` 재실행은 12분 36초 후 성공했다. 브라우저 4991건 통과 56건 생략, 데스크톱 앱 smoke 성공이다. 별도 WebAssembly WPT 보고는 통과 2291, 기존 예상 실패 16, 예상 밖 실패 0, 생략 90이다.

## P71 구성 대조 (2026-12-29)

- Windows JDK 6u45에서 `-Dswp.test.filter=BridgeVideoMatrix`와 `-Dswp.test.modules=`의 값으로 빈 문자열, video, native, nativevideo를 각각 지정했다. browser 디렉터리에서 브라우저 JAR와 engine 시험 JAR 및 browser 시험 클래스에 각 구성 JAR를 추가하고 TestRunner로 검사했다. 네 프로세스가 모두 통과했다. WebM VP8은 두 모듈이 지원할 때 시스템 공급자를 선택했다.
- `AdaptiveFormat`과 `AdaptiveStream`은 선언을 WebM으로 대조한다. MP4 파일 지원이 DASH의 MP4 세그먼트 지원을 뜻하지 않는다. VP8 DASH, MediaSource의 트랙 전환, VP9·AV1 영상 및 녹화 재생을 두 모듈의 WebmSwingTest로 확인했다. 직접 영상과 생성 문서의 요청 대조는 SystemDocumentsTest에 있다.
- `video`가 있는 두 구성에서 실제 VP8 인코더와 디코더로 32×24 빨간 화면을 왕복했고 없는 두 구성은 LiveVideoProvider와 LiveVideoEncoder를 노출하지 않았다. 선택 tls13 JAR도 함께 둔 두 구성에서 RtcVp8PlaybackTest의 협상된 송수신과 Swing 실시간 표시가 각각 두 건 통과했다.

## P72-01-a·b 오프스크린 가속 판정 (2026-12-29)

- 양 플랫폼의 드라이버에서 OpenGL ES 2·3 프로파일과 GLSL ES를 직접 요청할 수 있어 WGL과 EGL로 결정했다. D3D11 단독 경로에는 별도 셰이더 변환이 필요하다. WGL에서 ES 프로파일을 생성할 수 없는 드라이버는 미지원이다. Linux는 X11 또는 XWayland와 EGL 1.5가 필요하다. Windows OpenGL32와 Linux의 시스템 Mesa·EGL·GLX·X11은 실행 시 조회한다. 별도 그래픽 런타임을 재배포하지 않는다.
- 기준 자료는 [WGL ES 프로파일](https://registry.khronos.org/OpenGL/extensions/EXT/WGL_EXT_create_context_es2_profile.txt), [WGL 가속 속성](https://registry.khronos.org/OpenGL/extensions/ARB/WGL_ARB_pixel_format.txt), [GDI 화소 형식](https://learn.microsoft.com/en-us/windows/win32/api/wingdi/ns-wingdi-pixelformatdescriptor), [EGL 드라이버](https://registry.khronos.org/EGL/extensions/MESA/EGL_MESA_query_driver.txt), [EGL pbuffer](https://registry.khronos.org/EGL/sdk/docs/man/html/eglCreatePbufferSurface.xhtml), [GLX Mesa 렌더러 조회](https://registry.khronos.org/OpenGL/extensions/MESA/GLX_MESA_query_renderer.txt)다. 공통 `surface.c`는 드라이버 확인 후 RGBA FBO에 자홍색을 써서 읽고 초기화한다. 영문 장치 정보는 내부 진단용이다.
- Windows x64 JRE 6u45, AMD Radeon(TM) Graphics 31.0.12027.9001, ATI Technologies Inc., OGLP-230330에서 WGL의 화소 형식 2가 전체 가속을 보고했다. OpenGL ES 2.0과 3.0 각각 37×29 화소 전부의 초기값 0x00000000 및 출력 0xffff00ff, 짧은 배열 거부, 중복 생성 제한과 반복 종료를 3회 확인했다.
- WSLg Ubuntu 26.04 x64, OpenJDK 17.0.21.1, Mesa 26.0.8에서 기본 llvmpipe 소프트웨어 경로는 사용하지 않는다. 시험용 환경 변수 `GALLIUM_DRIVER=d3d12`에서 Microsoft Corporation D3D12 (AMD Radeon(TM) Graphics), OpenGL ES 3.1이었다. EGL의 로더 이름은 양쪽 모두 swrast다. 같은 렌더러 이름으로 GLX_RENDERER_ACCELERATED_MESA가 참인지 대조했다. Mesa·D3D12 내부 스레드가 남아 있을 때 런타임을 내리는 시점에 JVM 충돌이 1회 있었다. 사용 중인 런타임 코드 매핑을 유지하고 개별 컨텍스트·화면·연결을 파기하도록 수정한 뒤 10개 프로세스에서 총 60회 생성·그리기·해제가 성공했다. 소프트웨어 강제, DISPLAY 없음, libEGL.so.1 로딩 불가에서 각각 ES 2·3 거부를 확인했다.
- JDK 6 컴파일, MSVC 14.52와 GCC 15의 x64·ARM64 빌드 완료. ARM64 실행은 미검증이다. 이 결과는 그래픽 장치 시험이며 WebGL API 적합성을 뜻하지 않는다.

## P68-06-b·P72-01-c·P72-03-a 장치 분리 (2026-12-29)

- 같은 클래스 로더에서 최대 16개 컨텍스트, 전체 33,554,432화소, 대상 하나당 16,777,216화소까지 허용한다. 드라이버가 허용하는 실제 크기가 더 작을 수 있다. 각 컨텍스트가 전용 데몬 스레드에서 장치를 열고 명령과 삭제를 직렬화한다. 닫기는 비동기이며 드라이버가 반환한 뒤 같은 스레드에서 컨텍스트와 예약을 해제한다. 분리된 표면을 더 이상 참조하지 않으면 대기 중인 소유자도 종료한다.
- Windows JRE 6 및 WSLg JRE 17에서 GraphicsTest로 각각 ES 2·3과 두 표면의 동시 사용을 확인했다. 빨간 화면은 9×5에서 7×3으로 바꾸고 아래 두 행만 반투명 초록(ARGB 8000ff00)으로 칠했다. 위쪽은 0을 유지했다. 판독 중 닫기와 중복 닫기 뒤 다른 표면은 파랑을 유지했다. 한도 초과 시 해당 표면이 종료됐으며 소유자 수는 시작값으로 돌아왔다.
- 브라우저의 모의 공급자에서 한 서비스의 UnsatisfiedLinkError가 다른 서비스에 전파되지 않았다. Windows의 헤드리스 JVM에서 GPU를 거부해도 시스템 미디어가 유지됐다. Linux에서는 GStreamer 플러그인 검색 경로를 비우고 독립 레지스트리를 지정해 비디오가 없는 상태에서도 가속 장치를 열었다. 반대로 base·good을 복원하고 llvmpipe 또는 DISPLAY가 없는 상태에서 그래픽은 거부하고 미디어는 탐색했다. 이 검사는 Java 공급자 수준이며 문서나 Worker의 수명은 P72-03-b에서 확인한다.

## P73-01-a 문서의 기본 컨텍스트 (2026-12-29)

- 고정한 WebGL 1.0 리비전의 컨텍스트 생성과 속성 부분을 tools/webfetch로 재확인했다. WebGLPageTest가 실제 HTML과 같은 문서의 OffscreenCanvas에서 모드 독점, 두 ID의 래퍼 동일성, 새 속성 객체, 색상 지우기와 잘림, 2D로 복사한 영상, 설정을 끈 문서와 이동 후 해제를 검사한다. Windows 6u45와 WSLg 17의 GPU에서 화면 위아래의 빨강·파랑이 일치했고 llvmpipe에서는 전역 인터페이스와 컨텍스트가 없었다.
- 현재 색상 버퍼만 사용한다. 깊이·스텐실·멀티샘플 속성은 false다. 프레임 게시 뒤 preserveDrawingBuffer=false의 초기화와 WebGL의 나머지 상태·그리기·손실 규칙은 후속 단계에서 처리한다. 이 단계에서는 Worker에서의 캔버스 전송을 확인하지 않았다.

## P72-02-b 실제 창과 전달 시간 (2026-12-29)

`GraphicsWindowTest`를 TestRunner에서 `-Dswp.test.gpuWindow=true -Dswp.test.filter=BridgeVisibleGraphics`로 실행했다. 포커스를 가져오지 않는 실제 JFrame과 JScrollPane에서 requestAnimationFrame 21회 중 빨강·파랑이 모두 표시됐다. 스크롤 뒤 100%·200%에서 녹색 전경과 캔버스, 오른쪽과 아래쪽 잘림을 EDT에서 실제 JViewport를 그린 결과로 대조했다. 바탕 화면이나 다른 앱의 화소를 수집하지 않았다.

320×240 ARGB, 10회 준비 후 100회 평균(ms), 한 번에 한 프레임을 요청했다.

| 환경 | 지우기와 판독 | EDT 왕복(복사 포함) | 스냅샷 복사만 |
| --- | ---: | ---: | ---: |
| Windows x64 6u45 WGL | 0.850 | 0.211 | 0.143 |
| WSLg x64 17 EGL D3D12 | 1.001 | 0.479 | 0.259 |

[P67-04](canvas-perf.md#10-p67-04-디스플레이-리스트-재사용-2026-12-28)의 6u45 문단 3,000개 및 2D 캔버스 스크립트·렌더링 기준은 0.15ms다. 위 수치는 다른 부하로 측정한 GPU 읽기와 프레임 전달 비용이다. 이 값으로 게임 FPS나 P67 대비 개선율을 추정하지 않는다.

## P73-01-b Worker의 캔버스 전송 (2026-12-29)

[HTML Living Standard 4.12.5 OffscreenCanvas](https://html.spec.whatwg.org/multipage/canvas.html#the-offscreencanvas-interface)를 tools/webfetch로 확인했다. 전송 목록을 만들 때와 메시지의 속성 접근자 실행 후 원본 상태를 검사한다. 컨텍스트를 이미 선택했다면 InvalidStateError, 중복·분리된 전송 대상 또는 전송 목록에서 빠진 캔버스는 DataCloneError다. 성공할 때만 원래 객체를 분리한다. 원본 요소에 표시되는 캔버스는 같은 표면과 변경 알림을 유지하고 수신 영역에서 새 래퍼를 생성한다. MessageEvent.ports에는 포트만 전달한다.

기본 WorkerCanvasTest에서 전송 중 상태 변경과 버퍼 보존, 포트를 함께 실은 전송 및 반환을 검증했다. WebGLPageTest에서는 Worker가 원본 요소에 녹색을 그린 뒤 재전송이 거부되고, clean()에서 실제 장치가 해제됐다.

## P73-01-c·P72-03-b 패널 수명 (2026-12-29)

- WebGLPageTest의 Policy는 잘못된 powerPreference에서 TypeError를 확인하고 유효한 모드를 다시 선택한다. 캔버스를 클릭해 설정 변경 전후의 기존 컨텍스트 동일성, 새 요청 거부와 재활성화를 검사했다. 별도 패널에서 4회 반복한 대상 한도 초과와 애니메이션 중 이동·clean 뒤 첫 패널의 장치 두 개와 빨간 화소를 유지했다.
- Media에서는 첫 패널의 비디오를 로드하고 브리지 설정을 껐다. 다른 패널 3개에서 가속 버퍼 하나의 할당 실패와 다른 버퍼의 정상 동작을 확인하고 폐기한 뒤 첫 비디오를 1.5초로 이동했다. 요청은 1회였고 2D 캔버스에 파란 화소가 보였다. Windows 6u45와 WSLg JRE 17, 시스템 VP8을 사용했다. 장치 손실은 할당 한도 초과로 재현했다. 물리적인 GPU 제거와 드라이버 강제 재설정은 시험하지 않았다.

## P73-02-a 셰이더와 프로그램 (2026-12-29)

고정 리비전의 WebGL 1.0 shaderSource와 식별자 규칙을 tools/webfetch로 대조했다. 각 명령은 소유 컨텍스트에서 실행한다. Windows와 WSLg에서 실제 정점·프래그먼트 셰이더를 컴파일하고 링크한 뒤 지정한 속성 위치 2를 조회했다. 선언하지 않은 변수의 진단, 링크에 필요한 단계 누락, 다른 장치에서 사용, 연결 중 삭제와 분리 후 접근도 시험했다.

이 단계의 소스 검사는 완전한 WebGL용 GLSL 검증기가 아니다. 주석을 제거하고 GLSL ES 1.00의 제한된 범위만 허용한다. 반복문·임의 전처리·확장과 복잡한 입력은 제한한다. 배열 접근, 자료형·유효 범위와 자원 사용에 관한 추가 검증은 P73-04에 남아 있다.

## P73-02-b 삼각형 그리기 (2026-12-29)

Windows 6u45 및 WSLg 17의 WebGLPageTest에서 Float32Array의 부분 뷰를 24바이트 정점 버퍼에 복사했다. drawArrays와 Uint16Array의 오프셋 2부터 시작하는 drawElements 모두 중심은 자홍색, 모서리는 검정이고 삼각형의 좁은 위와 넓은 아래가 일치했다. 한 정점 초과, 인덱스 9, 비정렬 위치, 끝을 넘는 읽기·쓰기, 삭제 후 접근을 검사했다. Java와 네이티브 구현이 각각 정점 범위를 검사한다. JNI는 장치 버퍼를 바인딩한 뒤에만 오프셋을 사용한다. 단일 자료 16MiB·컨텍스트의 Java 측 버퍼 합계 64MiB·호출당 정점 4,194,304개·속성 최대 16개로 제한한다.

## P73-03-b 텍스처 (2026-12-29)

Windows 6u45와 WSLg 17에서 WebGLPageTest의 두 텍스처 사례를 통과했다. 빈 텍스처의 투명 검정, 부분 갱신, 텍스처 단위, 큐브 면과 밉맵, 짧은 배열, OffscreenCanvas의 행 반전, ImageData의 알파 곱셈을 확인했다. 두 HTTP 출처의 PNG와 VP8 WebM 중 동일 출처의 빨강만 샘플링되고 다른 출처는 SecurityError를 발생시켰다. 임의 크기 텍스처의 완전성, 압축 포맷과 모든 색상 변환 조합은 미검증이다.

## P73-03-c 화면과 사용자 프레임버퍼 (2026-12-29)

WebGL 1.0 고정 리비전의 초기화와 프레임버퍼 연결 제한을 기준으로 깊이는 1, 스텐실과 색상은 0, 불투명 화면의 알파는 1로 초기화한다. 별도 렌더버퍼는 컨텍스트당 64MiB까지 예약한다. Windows 6u45와 WSLg 17에서 2×2 화면을 빨강으로 지우고 4×4 텍스처에 파랑을 그렸다. 마지막 화소는 파랑, 화면을 그린 2D 캔버스는 빨강이었다. 연결 누락 시 읽기 대상은 바뀌지 않았고, 4×3 깊이·스텐실 버퍼를 4×4로 재할당하면 완전한 대상이 됐다. 사용자 대상 바인딩 중 화면 크기 변경과 바인딩 복구, 삭제 후 기본 버퍼의 검정, RGBA4 저장 공간 초기화도 확인했다.

## P73-03-d 그리기 상태 (2026-12-29)

Windows JRE 6과 WSLg JRE 17에서 BridgeWebGL 15건씩 통과했다. 깊이 비교에 따라 빨강과 파랑 중 남는 삼각형, 감기 방향에 따른 면 제거, 색상 쓰기를 막고 기록한 스텐실 값 3과 비교한 결과, 앞뒷면 마스크가 다를 때의 INVALID_OPERATION을 확인했다. 크기 변경 후에는 깊이 1과 스텐실 0에서 시작하되 색상 쓰기 제한은 유지한다. 반투명 빨강과 파랑의 혼합은 채널별 한 단계 오차 안에서 확인했다. 역차감, 상수 계수, 금지된 상수 색·알파 혼용, 선 너비, 힌트 및 표본 상태도 검사했다. 안티앨리어싱과 멀티샘플 버퍼는 아직 제공하지 않는다.

## P73-04-a 손실과 복원 (2026-12-29)

고정한 [WEBGL_lose_context 명세](https://raw.githubusercontent.com/KhronosGroup/WebGL/2b9666b8a8d14939e0f3133b6b1e74f0e41b8d4b/extensions/WEBGL_lose_context/extension.xml)와 WebGL 1.0의 손실 이벤트 절차를 tools/webfetch로 확인했다. Windows 6u45와 WSLg 17에서 같은 컨텍스트와 확장 객체가 복원 뒤에도 유지되며 프로그램, 버퍼와 텍스처의 이전 핸들은 사용할 수 없었다. 오류는 한 번만 보고한다. 창에서는 확장 호출, 전용 Worker에서는 과도한 크기로 변경한 OffscreenCanvas를 다시 줄여 복원된 파랑을 확인했다. 이벤트 전달 중이거나 취소하지 않은 경우 복원이 거부됐다. 실제 장치 제거와 드라이버 재시작은 미검증이다.

## P73-04-c 셰이더·샘플러 검증 (2026-12-29)

선언 범위를 벗어난 상수 인덱스는 두 ES 컴파일러에서 거부됐다. 동적 인덱스는 현재 제한한다. 활성 샘플러의 위치는 프로그램 링크 후 조회하고 현재 단위와 읽기·쓰기 충돌은 그리기 전에 확인한다. Windows 6u45와 WSLg 17에서 비거듭제곱 반복과 미완성 밉맵은 불투명한 검정으로 읽혔고 설정 복구 및 밉맵 생성 후 빨강이 돌아왔다. 같은 텍스처에 출력하는 요청은 INVALID_OPERATION과 원래 빨강을 유지했다. 별도 단위로 전환하면 정상 동작했다. 두 환경의 BridgeWebGL 21건씩 통과 결과는 이 제한된 입력의 시험이며 전체 적합성 판정은 아니다.

## P73-05-a Khronos 원본 시험 실행 (2026-12-29)

[고정 ZIP](https://codeload.github.com/KhronosGroup/WebGL/zip/2b9666b8a8d14939e0f3133b6b1e74f0e41b8d4b)은 tools/webfetch와 Zulu 25로 받았다. 36,272,784바이트, SHA-256 `b277fd50008fc495c01c9b62a699b7c1c6c8d27c95a040d22d042dd650019c4c`인 사본을 무시 경로인 nativebridge/build/khronos/webgl.zip에 두었다. Java 6 시험 클래스 WebGLConformanceTest가 압축 파일의 sdk/tests/00_test_list.txt에서 시작해 하위 목록을 순회한다. js/webgl-test-harness.js의 최소·최대 버전 상속을 적용했고 느린 항목도 포함한다. 1.0.3의 765개 경로가 1.0.4의 971개에 모두 포함된다. 1.0.4는 고정 소스의 추가 항목을 고르기 위한 필터 값이다.

TestHttpServer에 ZIP 안의 원본 자료를 제공하고 별도의 부모 문서에서 iframe으로 페이지를 열어 js/js-test-pre.js의 reportResults와 notifyFinished 콜백을 받는다. 결과 행의 세 숫자는 성공·실패·건너뜀 횟수다. 실패나 건너뜀이 하나라도 있거나 빈 보고, 시간 초과인 경우 성공으로 집계하지 않는다. 첫 10개 표본은 Windows x64 JRE 6에서 4개 통과, 5개 실패, 1개 시간 초과였다. gl-geterror는 5개 검사가 모두 성공했다. gl-object-get-calls는 동기식 XHR을 열지 못해 종료 보고가 없었다.

독립 빌드와 시험 컴파일 후 nativebridge 디렉터리에서 다음 명령을 실행한다. 전체 실행은 swp.khronos.cases 인수를 생략한다. 목록만 확인하려면 -Dswp.khronos.list=true, 0 기준 인덱스 구간을 선택하려면 swp.khronos.start 이상 swp.khronos.stop 미만을 사용한다. 페이지별 제한은 swp.khronos.ms로 지정하고 기본은 15초다. 재현에는 실제 가속 장치가 필요하다.

```bat
"C:\Program Files\Java\jdk1.6.0_45\bin\java" -Xmx1024m -Dswp.test.filter=BridgeKhronos -Dswp.test.timeout=36000000 -Dswp.khronos.zip=build/khronos/webgl.zip -Dswp.khronos.version=1.0.3 -Dswp.khronos.cases=state/gl-geterror -cp "target/classes;target/test-classes;../browser/target/swingwebpanel.jar;../engine/target/swingwebpanel-js-tests.jar;../video/target/swingwebpanel-video.jar" org.duckdns.hjow.swingwebpanel.testing.TestRunner --scan target/test-classes
```

### P73-05-b5d1 정수 반복문

[GLSL ES 1.00.17 부록 A](https://registry.khronos.org/OpenGL/specs/es/2.0/GLSL_ES_Specification_1.00.pdf) (2009-05-12, 2026-12-29 조회)의 제한된 반복문을 참고했다. 정수 리터럴의 시작·끝·증감에 한정하며, 전위 증감도 허용한다. 배열 참조를 포함하고 break·continue가 없는 16회 이내의 본문은 상수로 펼쳐 기존 인덱스 검사를 거친다. 중첩, float 제어 변수와 일반 상수 식은 미지원이다.
Windows 6u45와 WSLg 17의 BridgeWebGLLoops 통과. Windows 고정 SDK 1.0.4의 compare-loop-index-to-uniform, init-array-with-loop, ogles/GL/acos와 atan 총 34개 검사 통과.

### P73-05-b5d2  화면 합성과 그리기 버퍼

화면에 연결된 캔버스에서 preserveDrawingBuffer가 꺼져 있으면 현재 스크립트의 동기 호출과 마이크로태스크 후 문서 큐에서 스냅샷을 고정한다. 버전을 유지한 채 장치 기본 버퍼와 스크립트 읽기 비트맵을 초기화한다. 사용자 FBO, scissor, 색·깊이·스텐실 쓰기 상태는 복원한다. 이 시점은 렌더러의 실제 모니터 주사 시각과 일치하지 않을 수 있다. display:none 등 CSS 가시성까지 구별하지 않는다.
WebGLPageTest.testBridgeWebGLComposite는 Windows 6u45, WSLg 17에서 통과했다. Windows 원본 SDK 1.0.4 buffer-offscreen(9), buffer-preserve(29) 모두 통과했다.

### P73-05-b4 문서 동기 GET과 원본 도구 스크립트

Windows JRE 6의 WebRequestApiTest.testXhrSynchronousNavigation에서 두 출처를 사용했다. 같은 출처 본문을 읽고, 리디렉션 목적지에 요청을 보내지 않았고, 8초 지연 응답 중 탐색·폐기를 각각 4초 미만에 마쳤다. 기존 비동기 경로와 별도로 동작한다. 상세 정책은 [webapi.md](webapi.md) 참조.
초기 로그에서 동기 요청 예외가 발생한 SDK 21개를 16초 한도로 재실행했다. gl-enum-tests(66)와 gl-object-get-calls(130)를 포함한 17개 통과. object-deletion-behaviour 3개, webgl-specific 2개, draw-elements-out-of-bounds 2개 오류와 multisample-corruption 시간 초과가 남았다. 전수 통과로 판정하지 않았다.

### P73-05-b3 · b5d3 최초 전수 실행과 후속 대조 (2026-12-29)

위 P73-05-a의 고정 SDK ZIP, Windows x64 AMD Radeon, JRE 6u45, -Xmx1024m, 버전 1.0.4, 페이지당 8초, 선택 필터 없이 971개 모두 실행했다(약 28분 7초). 제품은 20261229-050, 실행기는 051이다. 1.0.3 목록의 765개 경로가 모두 포함돼 경로로 분리했다. [페이지별 표](webgl1-20261229.tsv)에서 index는 1.0.4 목록의 0부터 시작하는 번호이고 since는 두 목록 중 처음 나타난 목록이다. baseline과 result에는 상태 및 해당 페이지에서 보고한 성공/실패/건너뜀 검사 수를 표시한다. TIMEOUT은 종료 통지를 못 받았으므로 검사 수를 알 수 없다. 예외로 스크립트가 중단된 경우도 여기에 포함된다.

| 목록 | 페이지 | 최초 통과 | 실패 | 시간 초과 | 재시험 반영 통과 | 실패 | 시간 초과 |
|---|---:|---:|---:|---:|---:|---:|---:|
| 1.0.3 | 765 | 453 | 167 | 145 | 588 | 137 | 40 |
| 1.0.4 추가 | 206 | 133 | 50 | 23 | 138 | 45 | 23 |
| 합계 | 971 | 586 | 217 | 168 | 726 | 182 | 63 |

최초 실행에서 목록상 미실행, SKIP, EMPTY는 모두 0이다. 두 단계 모두 필수 적합성 검증 미완료다. 재시험 반영 수치는 선택한 196개 경로의 마지막 실행과 나머지 최초 결과의 혼합이다. -062 기준 전체 재실행 수치가 아니며, 제한 시간 차이도 있다. retest의 -는 최초 결과만 있음을 뜻한다. 재시험 묶음은 다음과 같다.

- limits(-052), copy2(-053), attributes(-056)는 한도·텍스처 복사·정점 검증에 대응한다.
- guard-suite(-054)는 OGLES 141개(20초 한도, 110 통과, 8 실패, 23 시간 초과), loops2(-057)는 반복문 4개, composite(-058)는 화면 보존 2개다.
- sync-suite(-061)는 동기 요청 오류 21개, syncfix(-062)는 객체 수명과 그리기 경계 등 10개(각 16초 한도)다. 같은 경로를 다시 실행하면 최근 실행을 적었다.

| 묶음 | 재시험 반영 실패 | 시간 초과 |
|---|---:|---:|
| conformance/canvas | 3 | 0 |
| conformance/context | 5 | 4 |
| conformance/extensions | 10 | 0 |
| conformance/glsl | 57 | 10 |
| conformance/limits | 2 | 0 |
| conformance/misc | 5 | 1 |
| conformance/ogles | 8 | 21 |
| conformance/offscreencanvas | 7 | 1 |
| conformance/programs | 3 | 0 |
| conformance/reading | 0 | 1 |
| conformance/renderbuffers | 1 | 0 |
| conformance/rendering | 3 | 2 |
| conformance/textures | 49 | 17 |
| conformance/uniforms | 18 | 2 |
| conformance/more | 8 | 0 |
| deqp/data | 3 | 4 |
| 합계 | 182 | 63 |

대표 원인은 컨텍스트 생성 한도와 크기 변경, 미지원 셰이더 전처리·배열·반복문, 객체·형식의 오류 판정, 텍스처 소스별 픽셀 차이, 미지원 확장과 워커 경로다. 확장 탐지 실패와 미지원 시 허용되는 동작을 구별해야 한다. 시간 초과와 JS 예외를 장치 자체의 실패로 단정하지 않는다. 후속 보완은 AGENTS.md P73-05-b5d5 이후에 추적한다.

### P73-05-b5d5 프레임버퍼 상태

-064에서 부착점의 형식 불일치(INCOMPLETE_ATTACHMENT)와 복수 보조 부착(UNSUPPORTED)을 분리했다. WebIDL의 객체 인수 검사는 바인딩 검사보다 먼저 처리한다. Windows 6u45 SDK 1.0.4의 선택식 `framebuffer|renderbuffers/|webgl-specific-stencil-settings|bad-arguments-test`로 18개 페이지 1,571개 검사 통과. 별도 BridgeWebGLFramebuffer는 Windows 6u45 및 WSLg 17에서 통과했다.

### P73-05-b5d6a 문서별 장치 회수

새 할당이 실패하면 브리지가 16개 또는 총 33,554,432화소 한도에 해당하는지 재확인한다. 요청한 문서와 그 전용 워커가 함께 관리하는 가장 오래된 장치 한 개만 회수하고 다시 시도한다. 다른 프레임·탭이나 공유 워커는 각자의 대기열을 유지한다. 대기열과 요청 캔버스의 잠금을 놓은 상태에서 회수하고 재시도 전에 종료와 권한을 다시 검사한다. 회수된 장치에는 손실을 통지하고 CPU 비트맵·공유 보기·스냅샷도 해제한다. 해제 대기는 스크립트 스레드에서 최대 1.5초이며 EDT에서는 회수하지 않는다. 할당 실패가 계속되면 null로 응답한다.
최초 대형 캔버스 반복에서 1 GiB Java 힙이 소진되어 화소 복사본 회수 추가 후 같은 힙으로 실행했다. Windows 6u45의 context-attributes-alpha-depth-stencil-antialias, context-creation-and-destruction, context-creation, context-eviction-with-garbage-collection 4페이지(각 90초 제한) 728개 검사 통과. 활성 패널과 워커를 두고 새 문서에서 21개를 만드는 BridgeWebGLEviction은 WSLg에서 해제 대기 250ms일 때 한 차례 20개까지만 생성됐다. 대기 상한 조정 후 Windows와 WSLg 모두 통과했다.

### P73-05-b5d6b1 정수 정의와 최소 한도

셰이더 전처리에서 한 번 정의한 최대 네 자리의 0 이상 십진 정수만 식별자 단위로 치환한다. 함수 매크로, 예약 이름, 중복과 자기 참조를 거부한다. P73-05-b5d1의 배열 반복 전개 한도를 16에서 256으로 올리되 펼친 결과의 길이와 인덱스 개수·범위 검사를 유지한다. Windows JRE 6의 SDK gl-min-attribs·textures·uniforms와 init-array-with-loop 14개 검사 통과. BridgeWebGLShaderBounds는 Windows와 WSLg에서 정상 입력, 중복·예약 매크로, 과도한 배열과 잘못된 구문을 검증했다.

### P73-05-b5d6b3a~b 크기 변경

같은 크기를 다시 지정한 WebGL의 색·깊이·스텐실을 유지한다. 2D의 기존 초기화 규칙은 유지한다. WebGL 장치의 긴 축은 4,096으로 제한하고 나머지 축은 같은 배율로 줄여 최소 1로 할당한다. HTML/OffscreenCanvas의 요청 크기는 보존하며 viewport 초기값, scissor, readPixels와 복사의 범위에는 실제 그리기 버퍼 크기를 사용한다. 포화된 정수 크기는 여전히 거부한다.
이전 20,000 입력은 비례 축소 대상으로 바뀌어 별도로 정상 동작을 시험한다. 이전 강제 손실 시험은 정수 포화 입력 4,294,967,296을 사용한다. 1.0.4 SDK drawingbuffer 3개, render-after-resize, zero-sized-canvas에서 123개 검사 통과. WSLg에서 제목 갱신 직후 마지막 화상이 아직 그려지지 않은 경우가 있어 화면 반영을 최대 3초 확인하도록 했다.

### P73-05-b5d6b3c1 정점 배열 확장

[OES_vertex_array_object](https://github.com/KhronosGroup/WebGL/blob/2b9666b8a8d14939e0f3133b6b1e74f0e41b8d4b/extensions/OES_vertex_array_object/extension.xml)를 고정 ZIP에서 대조했다. 배열별 속성 포인터·활성 여부·인덱스 버퍼를 관리하고 상수 속성은 공유한다. 바인딩하지 않은 배열의 버퍼 참조는 버퍼 삭제 후에도 마지막 참조가 분리될 때까지 유지한다.
Windows SDK 1.0.4 oes-vertex-array-object 및 bufferData 100개 검사, context의 손실·복원 242개, OffscreenCanvas 손실 7개 검사 통과. 별도 OffscreenCanvas 손실 후 복원 시험 2개는 canvas-tests-utils.js의 testOESTextureFloat가 미지원 장치에서 참을 반환하지 않아 실패했다. Windows와 WSLg에서 WebGLPageTest.testBridgeWebGLVertexArray의 복원 격리와 실제 그리기를 확인했다.

### P73-05-b5d6b3c2a 부동소수점 텍스처

[OES_texture_float](https://registry.khronos.org/webgl/extensions/OES_texture_float/)와 [OES_texture_float_linear](https://registry.khronos.org/webgl/extensions/OES_texture_float_linear/)를 참고했다(2026-12-29 조회, 고정 SDK의 extensions 디렉터리). 장치의 ES 버전과 확장 이름을 확인한 뒤 컨텍스트별 활성화를 요구한다. RGBA, RGB, LUMINANCE_ALPHA, LUMINANCE, ALPHA 입력의 한도는 화소당 16바이트로 계산한다. ALPHA의 FLOAT 질감이 Windows 장치에서 INVALID_OPERATION을 반환해 (0,0,0,A)로 저장한다. WEBGL_color_buffer_float 미지원으로 FLOAT 색 부착은 불완전한 것으로 판정한다. 실수 밉맵 자동 생성 미지원.
Windows 6u45에서 SDK oes-texture-float, oes-vertex-array, context-lost 선택식에 해당한 14페이지 1,305개 검사 모두 통과했다. 창과 워커의 손실·복원 포함이다. Windows와 WSLg 장치 모두 FLOAT를 지원했으며, 확장 활성화 전 거부와 선형 필터 별도 요청을 확인했다. 실물 미지원 장치에서의 반환은 미확인이다.

### P73-05-b5d6b3c2b1 ImageBitmap 메시지 전달

[HTML Living Standard ImageBitmap](https://html.spec.whatwg.org/multipage/imagebitmap-and-animations.html) 2026-12-21 판(최종 URL 동일, 2026-12-29 tools/webfetch JRE 25 조회). 닫힌 비트맵이나 origin-clean 표시가 없는 그림은 전달하지 않는다. 직렬화 중 접근자 실행 뒤 다시 검사하고 전달 목록 전체가 성공하면 원본을 분리한다. 수신한 비트맵은 MessageEvent.ports에 넣지 않는다. 전달 목록 없는 일반 복제는 여기서 구현하지 않았다.
WorkerCanvasTest.testWorkerCanvasBitmapTransfer에서 2D 왕복, 참조 동일성, 송신자 분리와 오류 시 다른 항목 유지를 확인했다. 원본 SDK의 48개 순차·워커·중첩 워커 조합은 아직 시간 초과와 DataCloneError가 발생해 별도로 추적한다.

### P73-05 전용 워커 연속 생성과 중첩 전송 재검증

2026-12-29 Windows x64 JRE 6u45에서 같은 주소의 iframe 재로드, 문서와 전용 워커 사이의 장치 회수, 워커 수명과 중첩 생성을 차례로 고쳤다. 앞에서 기록한 SDK 1.0.4 `offscreencanvas-transfer-image-bitmap`의 48개 조합이 원본 그대로 241개 검사 통과로 바뀌었다. 시간 초과를 늘려 통과시킨 사례는 아니다. 재실행 시간은 약 6초다.

전용 워커가 만든 자식도 같은 문서의 16개 한도에 포함한다. 한도에서만 응답을 보낸 뒤 리스너와 예약 작업이 없는 단발 전용 워커를 회수한다. 포트를 사용한 워커, 격리된 워커, 모듈 워커와 자식이 살아 있는 부모는 보수적으로 유지한다. 중첩 요청은 생성한 워커의 최종 URL과 CSP를 사용하고, 종료 시 직계 자식부터 재귀적으로 정리한다. 공유 및 서비스 워커 안에서의 추가 생성은 이번 범위에 포함하지 않았다. `WorkerLifecycleTest`에서 35회 연속 호출과 타이머, 상대 주소·ArrayBuffer 왕복, 다른 출처 거부, 모듈 CSP 거부, 부모와 자식 15개의 정리를 확인했다.

### P73-05 캔버스 및 컨텍스트 회귀 (2026-12-29)

WEBGL_lose_context 확장의 잘못된 중복 손실 또는 조기 복원 요청은 장치가 손실된 동안에도 INVALID_OPERATION을 반환한다. 일반 연산의 손실 처리와 분리했다. Windows x64 6u45에서 SDK 1.0.4 선택식 `conformance/(canvas|context|limits|offscreencanvas)/`, 페이지당 90초 제한, 1 GiB 힙으로 재실행했다. 첫 실행 50/56, 수정 뒤 56/56페이지 2,585건 통과. BridgeWebGL의 31개 검사는 Windows와 WSLg에서 각각 통과했다.

### P73-05 uniform 한도와 첨자 (2026-12-29)

공시한 단계별 uniform 벡터 수는 하드웨어 한도와 셰이더 검사 상한 256 중 작은 값이다. 기본 자료형 활성 선언의 원소 수와 벡터·행렬 행 수를 대조한다. 구조체 멤버의 배열 위치 조회에서 마지막 첨자만 정규화한다. 자바 쪽 검사는 모든 구조체의 재귀적 배치나 혼합 배열의 단편화를 계산하지 않으며 드라이버의 링크 성공도 요구한다.

정점 셰이더의 기본 자료형 uniform 배열에 인덱스 변수 하나로 접근하면 양쪽 경계에서 가장 가까운 유효 원소를 선택하는 상수 첨자 식으로 바꾼다. 생성한 식에 기존 길이·깊이·첨자 개수 제한을 적용한다. 부작용이 있는 식, 동적 샘플러 인덱스, 프래그먼트 단계의 임의 첨자는 지원하지 않는다.

Windows JRE 6u45에서 SDK 1.0.4의 `uniforms/|shader-with-too-many-uniforms|shader-uniform-packing|shader-with-array-of-struct|shader-with-arbitrary-index` 36페이지 중 35페이지 1,246건 통과. 32초 대기에서 out-of-bounds-uniform-array-access가 미완료로 남아 별도 대조한다. WebGLPageTest의 정점 입력 -5, 1, 8 및 구조체 안의 배열 두 개를 이용한 실제 화소를 포함해 BridgeWebGL은 Windows와 WSLg 모두 32/32 통과.

같은 Windows JRE 6u45에서 `uniforms/out-of-bounds-uniform-array-access`를 페이지 대기 210초로 실행했다. 원본과 런타임의 스크립트 작업 한도 변경 없이 150.48초에 32개 검사가 모두 통과했다. 앞의 35페이지와 합해 선택 범위 36페이지 1,278개 검사 통과다. 실행기는 검사 31건까지 매번, 그 뒤에는 100건마다 진행 수를 갱신하고 완료 통지를 받기 전 시간 초과에는 마지막 수를 남긴다.

### P73-05 전처리 조건과 자원 상수 (2026-12-29)

기존 정수 매크로에 16진수, 단일 토큰, 공백 치환 및 빈 단일 인수 함수 매크로, undef, defined, 제한된 정수 비교와 elif를 추가했다. 승인하지 않은 확장 지시문은 거부한다. 비활성 분기의 문자는 검사 대상에서 제외한다. 주석의 줄 연속을 처리하고 긴 공백을 줄인다. 입력은 최대 1 MiB 분량의 문자(1,048,576 UTF-16 코드 단위)이며, 네이티브 전달은 버전 줄 포함 65,536문자 이내다. GLSL의 gl_Max 계열 상수는 실제 노출값을 따른다. 임의의 매크로 치환·식 연산은 계속 제한한다.

SDK 1.0.4의 `shader-with-(256-character|version|gles|hex-int|long-line)|character-set|preprocessor/|glsl/misc/.*(macro|define|comment)|webgl-draw-buffers|gl-min-(uniforms|textures)|shader-with-too-many-uniforms|glsl-built-ins` 24페이지 167개 검사 통과. Windows와 WSLg의 BridgeWebGL 32/32 각각 통과. WEBGL_draw_buffers는 미제공 상태의 매크로 부재와 단일 출력 한도 검사만 통과했다.

### P73-05 중첩 반복 (2026-12-29)

정수 또는 정수로 정확히 나타낼 수 있는 제한된 부동소수점 제어 변수, 짧은 상수 가감식과 단순문을 처리한다. 반복당 512회, 중첩 8단계, 바깥 반복 횟수를 곱한 총 2,048회와 전개 후 소스 크기 제한을 함께 적용한다. 배열 첨자 전개 시 break나 continue가 있으면 각 회차의 블록을 원래 반복문에서 조건부 실행한다. 제어 변수 자체를 수정하는 본문은 거부한다.

Windows JRE 6u45 SDK 1.0.4의 반복문·구조체·벡터 행렬 인덱스·최소 한도와 OGLES array 13페이지 54건 통과. Windows와 WSLg에서 BridgeWebGLLoops 통과. 같은 시험 집합의 추가 OGLES build·mat·control_flow 등은 컴파일 중단 등으로 하위 단계에서 별도로 확인한다.

### P73-05 OGLES 및 단일 출력 (2026-12-29)

괄호로 묶인 소수·조건식과 이전 객체 정의를 참조하는 제한된 매크로를 처리한다. 선택적 확장 지시문은 기능을 켜지 않고 소비하며 필수 요청은 거부한다. 기본 gl_FragData는 0번만 허용한다. 정점 uniform 첨자에는 작은 정수 가감도 허용한다. 45×45 중첩의 바깥 반복까지 총 2,070회를 수용하도록 합산 한도는 3,072회로 조정했다. 60×60은 계속 거부한다. 단일 반복·중첩 깊이와 최종 코드 한도는 동일하다.

JRE 6u45에서 SDK 1.0.4 선택식 `ogles/GL/(array/|build/|control_flow/|mat/|sin/|struct/)|shaders/fragdata` 41페이지 550건 통과. Windows·WSLg BridgeWebGL 32/32 각각 통과.

### P73-05 전역·지역 초기화 (2026-12-29)

기본 자료형, 상수 길이 배열과 구조체의 일반 변수 선언을 분해해 초기화한다. 지역 변수는 선언 직후, 별도 실행이 필요한 전역 변수는 main 진입 시 파일 끝에 정의한 내부 함수에서 순서대로 초기화한다. uniform 등 외부 입력과 구조체 필드 선언 자체에는 대입을 삽입하지 않는다. 임의 전역 호출을 허용하지 않으며, 선언 형태와 생성 길이에 제한이 있다. 모든 GLSL 문법의 초기화를 지원하는 단계는 아니다.

Windows SDK 1.0.4 `uniform-structs|struct-specifiers|empty-declaration|fragcolor-fragdata|uninitialized-local-global|global-variable-init|shaders/fragdata|ogles/GL/build/build_0(01|09|17)|glsl-function-texture2dprojlod` 11페이지 268건 통과. 중간에 확인된 구조체 필드·빈 선언·gl_FragData invariant와 main 뒤의 전역 선언 문제를 수정한 뒤의 결과다. BridgeWebGLInitialization에서 드로우마다 달라지는 uniform과 지역·전역 영 초기화를 실제 화소로 확인했다(Windows 6u45, WSLg 17).

### P73-05-b5d7d2b·c1 셰이더 선언과 이름

Windows JRE 6u45에서 SDK 1.0.4의 `invarian|precision-mismatch|uniform-structs|precision-qual|gl-min-uniform|function-scoped|functional-scoping|struct-nesting|struct-unary|struct-specifiers|global-variable-init|uninitialized-local-global|ogles/GL/build/build_0(01|09|17)` 20페이지 372건 통과. 단계마다 정밀도와 불변 지정을 분리하고 링크 전에 비교한다. 함수 매개변수를 같은 범위에서 재선언하거나 구조체를 다섯 단계로 중첩한 경우도 검사했다.

ES 1.00 식별자가 후속 판과 드라이버의 예약어에 걸리면 컴파일·속성 지정·위치 조회에서 같은 이름으로 치환하고 활성 변수 경로는 원래 이름으로 복원한다. 외부의 이름 길이 제한은 256자를 유지한다. Windows와 WSLg의 BridgeWebGL 35/35에서 구조체 필드 X__Xu와 uint 속성, buffer uniform, length 내장 함수 및 내부 이름 조회 차단을 확인했다. 네 대상 라이브러리를 다시 빌드했다.

SDK의 shader-with-non-reserved-words 8페이지 2,472건 통과. shader-with-double-underscore의 정점 셰이더는 통과했다. 같은 페이지의 프래그먼트 셰이더는 정점 전용 `attribute vec4 foo__bar;`를 선언하며 컴파일 성공을 요구한다. 현재 드라이버가 단계 오류로 거부하여 원본 결과는 FAIL이다. 원본이나 단계 검사를 완화하지 않았다.

### P73-05-b5d7d3a·b1·b2 프레임 통지와 실행 제한

원본 시험 페이지의 `window.parent.webglTestHarness` 호출이 부모의 마지막 스크립트 작업 시각과 누적 단계 수를 물려받았다. 10초를 넘긴 후 첫 제한 확인에서 중단됐다. 진단용 ExecutionLimits 사본에서 함수 본문의 tick이 taskDepth=0 상태인 것을 확인했다. Interpreter.enter·leave가 호출의 양쪽에서 한도를 관리하도록 수정했다. 이미 실행 중인 작업은 중첩 호출에서도 한도가 초기화되지 않는다. Windows JDK 6u45에서 새 LimitsTest는 변경 전 256단계 초과, 변경 뒤 취소·중첩 호출까지 통과했다. Maven engine 시험 1,008건 모두 통과했다.

SDK 1.0.4의 기본 출력과 스크립트 한도 그대로 재실행했다. conversions_vector_combine 31,957건, functions 13,045건 모두 통과해 앞서 functions에서 관측한 실패는 재현되지 않았다. preprocessor 7,139건 통과·190건 실패, shader-with-reserved-words 753건 통과·8건 실패로 네 페이지 모두 종료했다. 실행 시 `-Dswp.khronos.quiet=true`로 원본의 quiet=1을 선택할 수 있다. 중단 시 마지막 진행 수와 진단을 기록한다.

[고정한 WebGL 1.0 본문](https://github.com/KhronosGroup/WebGL/blob/2b9666b8a8d14939e0f3133b6b1e74f0e41b8d4b/specs/latest/1.0/index.html#DOUBLE_UNDERSCORE_IN_SHADER_IDENTIFIERS)의 Double-Underscore in Shader Identifiers는 연속 밑줄을 허용한다(2026-12-29 원본 ZIP 대조). 기존 shader-with-reserved-words는 __foo와 foo__bar를 네 종류의 위치마다 금지한다. 본문을 따르고 8건을 실패로 유지한다. 후속 shader-with-double-underscore의 프래그먼트 단계 오류도 별도로 남겨 둔다.

### P73-05-b5d7d3b3 전처리 지시문

Windows JRE 6u45에서 동일 리비전 dEQP preprocessor의 실패가 매크로 재정의와 여러 줄 주석 수정 뒤 190건에서 164건, 정수 연산자 우선순위와 단락 평가 적용 뒤 24건, 파일·줄 번호와 pragma 적용 뒤 0건이 됐다. 성공한 컴파일 뒤 실행하는 검사까지 총 10,693건 통과했다. 원본 선택식 `glsl-function-nodes|vector-matrix-constructor-scalarization|conformance/glsl/preprocessor/|glsl/misc/.*(macro|define|comment)|shader-with-(256-character|version|gles|hex-int|long-line)|character-set|gl-min-(uniforms|textures)|glsl-built-ins|invarian|/shaders/preprocessor\.html` 26페이지 10,927건 통과(line092). Windows와 WSLg에서 WebGLPageTest의 ShaderBounds도 통과했다.

치환은 32단계, 셰이더당 전개량 제한이 있으며 전처리 정수식의 길이는 4,096자, 중첩은 48단계로 제한한다. 드라이버에는 검증한 버전과 지원하는 invariant 지정만 보내고 나머지 pragma는 무시한다. 원본 시험 통과는 임의 크기의 셰이더 처리나 전체 GLSL 지원을 의미하지 않는다.

### P73-05-b5d7d3b4 OGLES·dEQP 재검증

2026-12-29 Windows x64 JRE 6u45, SDK 1.0.4 원본 `conformance/ogles/|tests/deqp/`, 20261229-092 소스 스냅샷(ogdeqp092). 기본 출력, 페이지별 완료 대기 155초, 스크립트 작업당 10초 한도로 508.94초 동안 실행했다. OGLES 141페이지와 dEQP 31페이지에서 181,806건 통과, 실패·건너뜀·미완료 모두 0. 별개 GLSL 시험의 연속 밑줄 차이는 남아 있다.

### P73-05-b5d8c2c2 투명 WebM

2026-12-29 `tools/webfetch/run.bat --text`로 JRE 25에서 [Matroska Element Specifications](https://www.matroska.org/technical/elements.html) 2026-07-19 수정본과 [WebM Alpha Channel](https://wiki.webmproject.org/alpha-channel) 조회일 판본 Method 1을 확인했다. VP8 영상의 AlphaMode가 1이면 같은 BlockGroup 안의 BlockAddID 1인 BlockAdditional을 별도 VP8 비트스트림으로 취급하며, 휘도 평면의 표본을 알파로 사용한다. 알파 표지가 없는 트랙과 다른 ID는 분리한다. Windows 시스템 RGB32 경로에서는 투명도 정보가 사라져 원본 texture-video-transparent에서 240개 색상 검사가 실패했다.

- 재생을 활성화한 Windows SDK 실행에는 browser·image·video·nativebridge를 포함하고 `-Dswp.khronos.video=true -Dswp.khronos.quiet=true`를 지정했다. 두 시스템 출력에서 알파를 보존하지 못하는 VP8은 미지원 형식으로 반환해 video 모듈이 독립적인 색상·알파 디코더를 사용한다. 현재 64 MiB 이내의 공통 WebM 색인을 사용하며 별도 알파 VP8 재생에는 video 모듈이 필요하다. VP9의 추가 알파 평면은 검증하지 않았다.
- Windows JRE 6, alpha106에서 texture-video-transparent 242개, video-rotation 65개, texture-corner-case-videos 16개 검사가 통과했다. WebmAlphaTest는 합성한 두 키 프레임의 서로 다른 알파와 역방향 탐색을 검사한다.

### P73-05-b5d8d3 텍스처와 화소 읽기 전체 실행

2026-12-29 Windows JRE 6u45, AMD Radeon, 위와 같은 모듈 및 quiet·video 옵션으로 `conformance/(textures|reading)/` 167페이지를 120초 한도로 검사했다. textures106은 165페이지 통과(37,471개 검사), 1페이지 실패, 1페이지 시간 초과였다. tex-image-and-sub-image-2d-with-array-buffer-view는 스크립트 작업당 10초 제한에 걸렸고 같은 코드로 다시 실행한 array106은 8,082개 검사를 통과했다. texture-srgb-upload는 비디오를 실제 재생할 때 WebGL2RenderingContext 상수를 읽다가 중단돼 P74에서 다시 대조한다. 비디오 비활성 시의 조기 성공과 구분한다.

### P73-05-b5d8d4 sRGB 텍스처

고정한 WebGL ZIP의 extensions/EXT_sRGB/extension.xml을 기준으로 ES 3에 실제로 연결된 WebGL 1 컨텍스트에서만 EXT_sRGB를 노출한다. ES 3 가속이 가능하면 1.0에도 그 장치를 우선 사용하고, 열 수 없을 때는 ES 2로 다시 시도한다. Windows와 WSLg에서 회색 127이 54로 선형화되고 부분 업로드와 렌더버퍼·텍스처의 연결점 부호화가 일치했다. Windows tex111c 7페이지 전부 통과, texture-srgb-upload 7개, 투명 영상 242개, 배열 8,082개 포함. 텍스처 전환 성능 검사는 srgb111b에서 0.80배로 실패해 별도 재실행에서 통과했다. 원본 textures·reading 167건은 106 실행과 후속 보완을 합쳐 모두 한 번 이상 통과했으며 단일 전체 실행 결과와 구분한다.

### P74-01-a WebGL 2 컨텍스트 (2026-12-29)

창과 워커의 WebGL 2 최초 할당·버전별 독점·기존 표면 재사용·크기 변경과 손실 후 복원, 전송된 워커 버퍼의 초록 화소를 Windows JRE 6과 WSLg JRE 17 D3D12에서 확인했다. WSLg에서 Mesa에 `MESA_GLES_VERSION_OVERRIDE=2.0`을 설정한 별도 JVM은 2.0 요청 후 같은 캔버스에 WebGL 1을 만들었다. ES 2 전용 물리 장치가 아닌 버전 제한 시험이다. llvmpipe를 사용한 JVM은 둘 다 거부하고 2D 캔버스를 만들었다. 아직 2.0 전용 메서드 및 GLSL ES 3.00의 구현·검증을 마치지 않았다.

### P74-01-b2 및 P74-04-a 버전별 균일 변수 (2026-12-29)

Windows x64 JRE 6u45에서 위 고정 SDK의 `js/webgl-test-utils.js`가 해석하는 `webglVersion=2`를 2.0 이상 공유 페이지에도 전달했다. `-Dswp.khronos.version=2.0.0` 목록 2669개에서 gl-uniform-bool, gl-uniformmatrix4fv, gl-getstring 3개를 골라 모두 통과했다. 2.0.1 목록 2865개에서는 같은 세 개와 2.0.1부터 추가된 uniform-struct-with-non-square-matrix, gl-uniform-arrays-sub-source(1594개 검사)를 포함한 5개가 통과했다. 필터는 `gl-uniformmatrix4fv|gl-uniform-arrays-sub-source|uniform-struct-with-non-square-matrix|gl-getstring|gl-uniform-bool`이다. WebGL 2 전치 허용 여부는 공유 gl-uniformmatrix4fv의 버전별 분기를 기준으로 확인했다. 전체 실행과 장치별 대조는 남았다.

### P73-05-b5d9c WebGL 1 전수 재검증 (2026-12-29)

[페이지별 결과](webgl1-20261229.tsv)의 앞 여섯 열은 기존 기록이다. all073·all104·all111은 같은 Windows x64 JRE 6u45 AMD Radeon 환경에서 20261229의 해당 번호까지 반영한 전수 실행이다. recheck는 뒤에 따로 실행한 시험 이름이고 latest는 all111에서 그 행만 재시험 결과로 대체한 값이다. 페이지별 수치는 통과/실패/건너뜀 검사 수다.

| 실행 | 통과 | 실패 | 시간 초과 | 1.0.3 통과 / 765 | 1.0.4 추가분 통과 / 206 |
|---|---:|---:|---:|---:|---:|
| all073 | 821 | 108 | 42 | 653 | 168 |
| all104 | 965 | 5 | 1 | 763 | 202 |
| all111 | 966 | 4 | 1 | 761 | 205 |
| latest (9개 재시험 합산) | 969 | 2 | 0 | 764 | 205 |

모두 위 ZIP의 1.0.4 목록을 사용했다. 페이지당 대기 시간은 각 18초, 240초, 180초다. 뒤 두 번은 image·video 및 브리지와 함께 `-Dswp.khronos.quiet=true -Dswp.khronos.video=true`로 실행했다. 두 전수 실행의 일부 시간대가 겹쳤다. 스크립트 작업 한도는 10초다. all111에서 ext-sRGB는 밉맵 오류 검사 한 건이 실패했다. glsl-function-texture2dprojlod는 스크립트 종료 표시가 없었고 out-of-bounds-uniform-array-access는 스크립트가 중단돼 시간 초과로 집계했다.

20261229-120까지 반영해 같은 옵션으로 페이지당 300초, `-Dswp.khronos.cases=out-of-bounds-uniform-array-access|glsl-function-texture2dprojlod|ext-sRGB|texture-switch-performance|tex-image-and-sub-image-2d-with-array-buffer-view|texture-video-transparent|texture-srgb-upload|shader-with-double-underscore|shader-with-reserved-words`를 인수 하나로 주고 실행했다. recheck120은 7개 통과, 2개 실패였다. 위 세 페이지의 검사 61·101·32개가 각각 통과했다. 전수 실행과 선택 재시험 모두 실패가 있어 종료 코드는 1이다.

이중 밑줄 이름을 금지한 기존 시험 8건과 별도 시험의 프래그먼트 셰이더 1건이 남았다. 후자는 프래그먼트 단계에 정점 입력 전용 `attribute`를 선언한다. 고정한 본문 및 단계 규칙을 유지하고 두 페이지를 실패로 기록했다. 이 결과로 전체 적합성을 선언하지 않는다.

### WebGL 2 정점 처리와 버퍼 (2026-12-29)

WebGLPageTest의 `BridgeWebGL2` 계열은 브리지의 ES 3 가속 컨텍스트에서 GLSL ES 3.00과 정수 입력, 인스턴스, 정점 배열과 버퍼 변경, uniform 블록과 변환 피드백을 검사한다. WebGL 2의 전체 적합성은 미확인이다. Windows x64 JRE 6u45의 고정 SDK 2.0.1 중 uniform 블록 관련 13페이지(block139)가 통과했다. `conformance2/transform_feedback/` 10페이지 및 get-buffer-sub-data-validity의 초기 실행(capture142)은 8개가 통과했고 3개가 시간 초과였다. 해당 페이지는 각각 createQuery, 픽셀 버퍼에서 texImage2D로 업로드, fenceSync에서 진행을 멈췄다.

WSLg x64의 Mesa 26.0.8 D3D12에서 gl_PointSize를 출력하는 점을 기록할 때 vec2의 순서가 반복 실행마다 달라졌다. glFinish와 출력 바인딩 해제로는 해결되지 않았다. 동일한 셰이더의 선 출력은 일치했다. 2026-12-29에 tools/webfetch(JRE 25)로 [Mesa 26.0.8의 셰이더 선택](https://raw.githubusercontent.com/chaotic-cx/mesa-mirror/mesa-26.0.8/src/gallium/drivers/d3d12/d3d12_compiler.cpp)과 [출력 대상 선택](https://raw.githubusercontent.com/chaotic-cx/mesa-mirror/mesa-26.0.8/src/gallium/drivers/d3d12/d3d12_draw.cpp)을 확인했다. 점의 확장 여부에 따라 다른 경로가 있음을 참고했다.

D3D12에서 점을 기록할 때 화면 출력이 필요하면 본래 점을 먼저 그린다. 기록은 래스터화를 끄고 같은 정점 셰이더의 선 끝점 순으로 얻는다. 홀수 정점의 짝에 필요한 비공개 입력 패딩은 0으로 채우고 인스턴스마다 추가된 출력은 버린다. 이때 별도 그리기와 임시 저장소 비용이 든다. 드라이버 종류와 무관하게 출력은 그리기마다 즉시 회수한다. 큰 버퍼와 잦은 기록의 처리량은 미측정이다.

### Windows MP4 표시 영역 (2026-12-29)

고정 SDK ZIP의 `sdk/tests/resources/npot-video-1920x1080.mp4`는 Windows x64 Media Foundation에서 최초 형식 1920×1080, 첫 출력 형식 1920×1088, 유효 영역 1920×1080을 보고했다. 저장 높이를 표시 높이로 해석해 0xc00d36b4로 열기를 거부했던 경우다. [Microsoft의 MF_MT_MINIMUM_DISPLAY_APERTURE 설명](https://learn.microsoft.com/en-us/windows/win32/medfound/mf-mt-minimum-display-aperture-attribute)(2026-12-29 tools/webfetch, JRE 25 조회)에 따라 유효 사각형과 실제 행 간격·저장 높이를 구분한다. 영역의 정수 경계를 확인하고 음수 보폭과 P010의 색차 시작을 저장 높이 기준으로 계산한다. 소수점 오프셋 및 P010의 홀수 경계는 지원하지 않는다.

JRE 6u45의 `-Dswp.khronos.zip=build/khronos/webgl.zip -Dswp.test.filter=WindowsNpot` 판독 시험과 Khronos 2.0.1 `npot-video-sizing` 원본이 모두 통과했다. 후자는 HTML 영상에서 WebGL 텍스처로 전송한 높이를 검사한다.

### WebGL 2 텍스처와 샘플러 (2026-12-29)

위에 고정한 Khronos SDK ZIP의 2.0.1 목록에서 아래 필터를 각각 사용했다. Windows x64 6u45의 `WebGLConformanceTest`에 `-Dswp.khronos.version=2.0.1 -Dswp.khronos.ms=30000`과 `-Dswp.khronos.cases=<필터>`를 지정했다. 각 결과의 기준 커밋이 다르고 일부 페이지가 겹치므로 합산하지 않는다.

| 커밋 | 필터 | 결과 |
| --- | --- | --- |
| 20261229-154 | `tex-unpack-params\|framebuffer-texture-layer\|textures/canvas/tex-3d-rgba8-rgba-unsigned_byte` | 5/5 |
| 20261229-156 | `conformance2/textures/misc/(tex-storage\|immutable-tex-render-feedback\|copy-texture)` | 10/10 |
| 20261229-157 | `conformance2/samplers/\|incompatible-texture-type-for-sampler\|immutable-tex-render-feedback\|sampler-uniforms` | 6/6. 샘플러 형식과 텍스처 조합 5468건 포함 |

Windows에서 1×1×2 배열은 추가 밉 단계가 없는데도 생성 명령을 보낸 직후 10회 중 6회 JVM이 종료됐다. 차원을 줄일 수 없는 경우에 입력 검증만 수행한 뒤 같은 두 시험을 15개 프로세스에서 실행해 30회 통과했다. Windows x64 및 WSLg x64의 `BridgeWebGL2`는 157 기준 각각 44개를 통과했다. ARM64와 다른 GPU는 실기 결과가 없다. 텍스처의 가변 단계를 재정의하면서 읽기 영역을 벗어나는 동일 객체 복사는 RGBA8 일부 사례만 확인했다.

### 프레임버퍼와 표본 해소 (2026-12-29)

Windows x64 6u45에서 166 기준 Khronos 2.0.1의 필터 `conformance2/(renderbuffers/(multisample|readbuffer)|rendering/(blitframebuffer|multisampling|framebuffer-to-texture))|context-attributes-alpha-depth-stencil-antialias`로 22개를 선택해 모두 통과했다. `-Dswp.khronos.ms=26000`을 사용했다. 기본 화면 해소에 실패하던 2건을 포함해 blitframebuffer-resolve-to-back-buffer 30건과 framebuffer-to-texture 12건을 확인했다. 색상의 비트 수와 실제 저장 형식은 기본 화면의 alpha 설정에 따르며, 멀티샘플 대상 간 형식이 맞지 않으면 거부한다. 버퍼 무효화 힌트는 영역과 연결 지점을 검증하고 초기화된 내용을 유지한다. SDK 원본 invalidate-framebuffer 41건을 165에서 확인했다.

기본 antialias 요청 시 ES 3 장치에서 4배 색상·깊이·스텐실 저장소와 읽기 전용 단일 표본 이미지를 둔다. ES 2 장치, 최초 8388608화소 초과 또는 할당 실패에서는 단일 표본을 사용한다. 멀티샘플 화면을 33554432표본보다 크게 확대하면 문맥이 손실된다. 크기 변경, 합성, 가위 영역 밖 읽기와 복사 뒤에도 실제 장치 할당값을 보고한다. 166의 Windows 6u45와 WSLg 17 x64에서 BridgeWebGL 각 90건과 BridgeVisibleGraphics 각 1건을 통과했다. 1.0.4의 `context-attributes|conformance/(canvas|context|renderbuffers)/|conformance/rendering/(rendering-sampling-feedback-loop|preserve|draw-)` 52개도 Windows에서 모두 통과했다. ARM64 실기 결과는 없다.

### P74-03-d1 전용 워커의 프레임 콜백

[HTML Living Standard, Animation frames](https://html.spec.whatwg.org/multipage/imagebitmap-and-animations.html#animation-frames)에서 Window와 DedicatedWorkerGlobalScope의 AnimationFrameProvider를 확인했다. tools/webfetch 원문 및 최종 URL은 https://html.spec.whatwg.org/multipage/imagebitmap-and-animations.html 이다. 2026-12-29 JRE 25 조회, Last-Modified 2026-12-21 19:23:13 GMT, ETag `"6b297ca1-1ba6e"`. 기존 WorkerGlobalScopeTest가 requestAnimationFrame을 페이지 전용으로 보던 기대를 갱신하고 공유 워커에서는 두 메서드 모두 없는지도 검사한다. 전용 워커는 약 16ms 뒤 자체 큐에서 같은 프레임의 콜백을 한 번씩 실행한다. 시각은 performance.now()와 같은 단조 시계 기준이다. 실제 모니터 수직 동기화는 보장하지 않는다. Windows JRE 6의 Khronos 2.0.1 worker170에서 query 3개와 offscreencanvas-query까지 4/4 통과.

### P74-03-d 및 P74-02-f4 질의와 동기화

WebGL 2 문맥마다 질의와 동기화 지점을 각각 최대 4096개까지 만든다. 동기화 포인터는 네이티브 문맥 안에서만 보관한다. 클라이언트 대기 한도는 0ns이며 완료되지 않은 결과는 다음 작업에서 다시 조회한다. 문맥을 복원하면 이전 객체는 사용할 수 없다. Windows JRE 6 및 WSLg Linux JRE 17 x64의 BridgeWebGL2 54/54씩 통과. CaptureSync는 점 3개를 기록하면서 가시성과 기록 수를 동시에 질의하고, 동기화 후 복사한 버퍼의 실수 6개를 대조한다. Windows의 Khronos 2.0.1 sync171은 14/14 통과했다. simultaneous_binding 131건, transform_feedback 124건, get-buffer-sub-data-validity 27건과 워커·동기화 시험을 포함한다. 전체 적합성과 ARM64 실기 결과는 별도다.

### P74-01-c3 자원 수명과 코어 승격

같은 Khronos ZIP의 specs/latest/1.0/webgl.idl 및 specs/latest/2.0/webgl2.idl을 기준으로 WebGLObject에서 파생되는 11종을 확인했다. Windows JRE 6 및 Linux JRE 17 x64에서 BridgeWebGL2ResourceLifetime은 자원별 이름·프로토타입·바인딩·삭제, 손실·복원 뒤 이전 이름 무효화, 새 객체 생성과 승격된 확장 8종의 비노출을 확인했다. Windows 2.0.0 ctx174는 문맥·texture-srgb-upload·texture2dprojlod 등 11/11 통과. 1.0.4 ctx1fix174는 4/6으로 같은 문맥 손실·sRGB·샘플러 시험이 통과하고 기존 이중 밑줄 관련 원본 2개가 계속 실패했다. 2.0.0의 공통 glsl 목록에서도 같은 두 실패를 확인했다. P73-05와 P74-04에서 해당 실패를 추적하며 이 결과는 두 버전의 전체 적합성 통과를 의미하지 않는다.

### P74-04-b1·b3 장시간 실행 중 장치 회수

Windows x64 6u45의 2.0.0 초기 실행(es2base144)에서 canvas_sub_rectangle 도중부터 문맥 생성이 연속 실패했다. JDK 6 jstack으로 대기 중 GPU 스레드 16개를 확인했고 jmap -histo:live 직후 소유 스레드가 0개로 돌아왔다. 같은 원본 구간을 새 JVM(es2b171)에서 열면 문맥을 생성할 수 있었다. 이와 별도로 분리한 DOM 요소보다 텍스처가 오래 살아 있는 시험을 추가했다. BridgeWebGLDetachedDisposal은 Windows 6u45와 WSLg 17 양쪽에서 폐기 후에도 6개씩 남았다. GPU 표면을 요소 키와 독립된 약한 참조로 관리하자 두 환경 모두 0개로 돌아왔고 BridgeWebGL 97/97씩 통과했다. 처음 실행한 전체 목록은 여러 변경 전 자료이며, 그때의 모든 실패 원인을 한 가지로 단정하지 않는다.

es2b171의 1850~2668번은 799/819 통과했다. 실패한 20개는 canvas_sub_rectangle에서 FLOAT를 전송하는 2D와 3D 시험이다. WebGLTextures의 예약량을 저장 형식으로 계산하고 참조 큐에서 회수한 뒤 float175의 해당 20개 모두 통과했다. 단일 문맥의 64 MiB 한도와 명시적인 삭제는 유지한다.

### P74-04-b2d2b 이미지 준비 시점 (2026-12-29)

위 고정 SDK의 `tests/conformance/more/functions/texImage2DHTML.html`은 다른 출처 이미지 i2의 비동기 완료만 기다리고 data PNG인 i의 완료를 확인하지 않은 채 그리기와 전송을 실행한다. Windows x64 JRE 6 단독 프로세스 반복에서 1.0.4는 4회 중 2회, 2.0.0은 진단용 7회 중 2회 통과했다. 후자의 실패 5회 모두 i에 대한 bitmapSource가 완전한 화소를 아직 받지 못해 INVALID_VALUE를 반환했다. 두 버전에서 i2 및 오염된 캔버스의 SecurityError 검사는 통과했다. 원본에 대기를 추가하거나 결과를 제외하지 않는다.

WebGLPageTest의 BridgeWebGLImageReady는 두 버전에서 PNG를 할당한 직후 미완료 상태와 INVALID_VALUE를 검증한다. 이어서 같은 PNG의 load 이벤트를 기다려 이미지와 이를 그린 2D 캔버스 각각을 전송하고 프레임버퍼에서 빨간 화소를 읽는다. Windows x64와 Linux x64에서 모두 통과했다. 원본의 간헐 실패는 별도로 유지한다.

### P74-04-b2d4 비영 기준 단계 (2026-12-29)

Windows AMD Radeon ES 3에서 가변 RGBA8의 2~4단계만 채우고 8×8을 2×2로 축소하면 4단계 대신 2단계를 선택했다. 0~1단계까지 채우거나 불변 저장소를 사용한 대조군 및 Linux D3D12는 올바른 색이었다. Windows ATI Technologies Radeon 장치에서만 가변 RGBA8 2D 텍스처의 앞 단계가 누락되거나 일치하지 않고 축소 단계가 여럿이면 그리기 동안 GPU에서 해당 범위를 복사한다. 저장량과 복사 비용이 추가되며 다른 형식·큐브·입체 텍스처의 같은 장치 문제까지 검증하지 않았다. BridgeWebGL2PartialMip는 서로 다른 기본 단계, 재생성, 읽기 대상과 활성 텍스처 복구를 확인한다. SDK mip185의 mipmap-fbo와 tex-mipmap-levels는 40개 검사 모두 통과했다.

### P74-04-b2c2 반복문 전체 원본 (2026-12-29)

Windows x64 JRE 6u45의 SDK 2.0.0 loopwide180에서 페이지마다 600초까지 대기해 shaderloop_for 8,002,103개, shaderloop_while 8,002,103개, shaderloop_do_while 7,752,042개 보고가 모두 통과했다. 전체 소요 시간은 1,091,720ms였다. 이는 부모 시험 콜백의 집계이며 고유한 셰이더 수가 아니다. ES 1.00의 상수 반복 전개와 달리 ES 3.00은 조건과 부작용을 보존하고 셰이더 실행당 3,072회로 반복을 제한한다. 더 긴 입력의 결과는 다를 수 있다.

### P74-04-b2e1 페이지 대기와 작업 제한 (2026-12-29)

Windows x64 6u45에서 many-draw-calls, multisample-corruption, out-of-bounds-uniform-array-access, uniform-default-values의 원본 프레임을 페이지당 최대 420초 대기로 재실행했다. 1.0.4 long1183과 2.0.0 long2185에서 각각 4/4 통과했다. 제품 작업 한도 변경은 없다.

기본 WebGLConformanceTest는 원본을 프레임에 띄우고 SDK 행으로 기록한다. 진단용 `-Dswp.khronos.diagnosticTaskMs=120000`을 별도로 지정하면 해당 루프백 주소를 최상위 문서로 열고 첫 스크립트 바로 앞에 결과 수신 스크립트를 삽입한다. 원본 ZIP과 시험 스크립트 본문은 변경하지 않는다. 이 변형은 문서 구조와 실행 제한이 다르므로 DIAGNOSTIC 행으로 분리하고 기본 결과에 합산하지 않는다. 지정 가능 범위는 1~600000ms다.

2.0.0 task189b에서 vector-dynamic-indexing 15개와 fbocolorbuffer/tex2d_04 1,877,641개가 진단 조건으로 통과했다. uninitialized-test-2는 state184 프레임에서 44개 뒤 시간 초과, finaldata189 원본과 task189b·task189d 진단에서 47개 뒤 2억 단계 한도에 도달했다. 스크립트가 끝나지 않아 successfullyParsed 검사가 실패했으며 나머지 초기화 결과를 추정하지 않는다.

### P74-04-b2e3b 잘못된 대기 플래그 (2026-12-29)

고정 리비전 specs/latest/2.0/index.html의 CLIENT_WAIT_SYNC 절은 SYNC_FLUSH_COMMANDS_BIT 외 비트에 INVALID_OPERATION을 요구한다. 같은 리비전의 sdk/tests/deqp/functional/gles3/es3fNegativeFragmentApiTests.js 중 client_wait_sync는 0x04에 INVALID_VALUE를 기대한다. WebGLQueries와 Windows·Linux BridgeWebGL2AttachmentErrors는 규격의 WAIT_FAILED와 INVALID_OPERATION을 유지한다. SDK 2.0.0 negative192의 negativefragmentapi 20개 통과·1개 실패는 원본 그대로 기록한다.

### P74-04-b2e4a WebGL 1 후속 전수 (2026-12-29)

[전수와 시간 초과 재시험](webgl1-retest-20261229.tsv)은 Windows x64 JRE 6u45, 위 고정 ZIP의 1.0.4 목록으로 실행한 es1all174, retry1178, long1183 순서다. 페이지 순서와 경로를 [기존 목록](webgl1-20261229.tsv)과 대소문자까지 대조했다. 971개 모두 일치하며 누락·중복이 없다. quiet와 video 옵션을 사용했다.

- es1all174에서 964개 통과, 2개 실패, 5개 시간 초과였다. retry1178에서 7개 중 5개, long1183에서 4개 중 4개가 통과했다. 표의 last_result는 이 세 실행에서 해당 행의 마지막 결과다. 슬래시로 구분한 세 수는 통과·실패·건너뜀 콜백 수다. TIMEOUT 옆의 수는 마지막 진행 보고이므로 최종 검사 개수가 아니다.
- 세 실행 합산 969/971이다. 기존 1.0.3 범위는 764/765, 추가분은 205/206이다. 두 이중 밑줄 시험은 앞서 기록한 원본 판정 차이가 남아 있다. 합산 결과가 단일 전수 통과를 의미하지 않는다.
- 921번 texImage2DHTML은 전수에서 통과했지만 P74-04-b2d2b 별도 4회 중 2회 실패했다. 이 재현 실험 및 진단 실행은 시간 초과 재시험 합계에 넣지 않았다.

### P74-04-b2e4b1 WebGL 2 초기 전수 (2026-12-29)

[초기 전수 결과](webgl2-baseline-20261229.tsv)는 Windows x64 JRE 6u45와 Radeon에서 20261229-144 시점의 독립 복사본으로 실행한 SDK 2.0.0 원본 목록이다. quiet·video 옵션과 페이지당 8,500ms 대기를 사용했다. 0~2668 각각에 시작과 결과 한 쌍이 있고 경로 중복이 없다. 총 실행 시간은 8,139,683ms다. TIMEOUT은 완료 보고가 없으며 옆에 수가 있으면 마지막으로 관측한 통과/실패/건너뜀 보고 횟수다.

| 목록 범위 | 대상 | 통과 | 실패 | 시간 초과 |
| --- | --- | ---: | ---: | ---: |
| 0~887 | 공통 conformance | 865 | 16 | 7 |
| 888~902 | dEQP 셰이더 입력 | 9 | 5 | 1 |
| 903~1662 | dEQP 프레임워크·기능 | 63 | 421 | 276 |
| 1663~2668 | conformance2 | 83 | 433 | 490 |
| 전체 | 2,669개 | 1,020 | 875 | 774 |

이 실행 중 앞서 설명한 문맥 소유자 16개 한도에 도달했다. 3D 텍스처·동기화·멀티샘플 및 수명 관리 보완을 반영하기 전의 결과다. 이 자료만으로 현재의 기능별 실패율이나 ARM64 상태를 추정하지 않는다.

### P74-04-b2e3d2b 동적 첨자 원본 재실행 (2026-12-29)

Windows x64 JRE 6u45 Radeon에서 SDK 2.0.0의 `tests/deqp/functional/gles3/shaderindexing/` 아래 입력을 재실행했다. 표의 숫자는 원본 하네스의 보고 횟수다. es2a171은 페이지마다 10,500ms 대기 후 종료했다. subscript195는 350,000ms씩 기다리며 6개를 1,161,618ms에 완료했고 vec4는 rep190의 400,000ms 대기 실행에서 확인했다. 모두 기본 스크립트 시간·단계 한도를 유지했다.

| 파일 | es2a171 시간 초과 시 실패 보고 | 재실행 통과 보고 | 재실행 실패·건너뜀 |
| --- | ---: | ---: | ---: |
| varying.html | 13 | 3,498,073 | 0 |
| uniform.html | 4 | 1,334,089 | 0 |
| tmp.html | 12 | 5,335,001 | 0 |
| vec4.html | 0 | 3,001,173 | 0 |
| mat_00.html | 12 | 4,001,385 | 0 |
| mat_01.html | 12 | 4,001,385 | 0 |
| mat_02.html | 14 | 4,001,385 | 0 |

동적 읽기·쓰기 컴파일 실패가 나던 여섯 페이지에서 완료 보고를 받았다. vec2·vec3의 짧은 실행은 별도로 추적한다.

### P74-04-b2e3d3a 프로그램과 셰이더 회수 (2026-12-29)

rep190의 `uniformapi/value_assigned.html`은 63,686건 통과, 334건 실패였다. 이전에는 삭제 API 호출이 없는 스크립트에서 Java 핸들이 수거된 뒤에도 2,048개 예약이 남았다. WebGLPrograms는 약한 참조와 문맥별 큐로 수거를 확인하고 생성 직전에 같은 문맥에서 드라이버에 삭제를 요청한다. 프로그램의 예약 정보는 연결한 단계의 예약만 가리킨다. 마지막 연결이 해제될 때까지 삭제된 셰이더의 예약과 사용 중인 프로그램을 유지한다. 명시적으로 삭제된 이름이 큐에 늦게 들어와도 다시 삭제하지 않는다.

Windows x64 JRE 6u45와 WSLg Linux x64 JRE 17에서 BridgeWebGL2ProgramReclaim 통과. 2,047개 프로그램과 공유 셰이더를 유지하면 추가 요청에서 OUT_OF_MEMORY가 발생했다. 순환 참조한 한 프로그램을 놓은 뒤 한 자리만 회수되고 마지막 연결을 해제하면 셰이더도 회수된다. 시험에서만 수거를 유도했다. Windows assign198에서 원본의 객체 생성 실패가 사라지고 76,173건 통과, 중첩 구조체 렌더링 4건 실패로 좁혀졌다.

### P74-04-b2e3d3b 중첩 부울 배열의 뒤쪽 필드 (2026-12-29)

Windows Radeon ES 3에서 `bvec4`와 `bool`로 된 구조체 배열을 포함한 레코드 뒤의 bool은 getUniform에서 참인데 화소로 읽으면 거짓이었다. 정수와 실수 양쪽으로 설정해도 동일했다. 배열 원소의 선언 끝에 사용하지 않는 비공개 vec4를 추가하면 실제 화소와 조회가 일치했다. WebGLDeclarations는 Radeon 표시가 있는 ES 3.00의 해당 구조체가 고정 길이 배열 필드로만 쓰인 경우에 적용한다. uniform 블록 또는 생성자를 쓰는 경우는 제외한다. 스크립트의 원래 셰이더 소스, 위치 이름, 입력값은 유지한다. 모든 드라이버와 레코드 배치에 일반화한 결과는 아니다.

- BridgeWebGL2BooleanRecord에서 참·거짓 화소, 활성 목록에 내부 필드가 없는지, 생성자의 원래 인자 개수를 확인했다. Windows x64 JRE 6u45, WSLg x64 JRE 17 모두 통과했다.
- Windows SDK 2.0.0 uall200의 uniformapi 네 페이지가 모두 통과했다. info_query 52,883건, value_initial 26,079건, value_assigned 76,177건, random 12,618건이며 실패와 건너뜀이 없다.

### P74-04-b2e3d3c 장시간 dEQP 대표 입력 (2026-12-29)

SDK 2.0.0 Windows x64 JRE 6u45, Radeon. rep190은 12개 중 9개 통과, 1개 실패, 2개 시간 초과다. 페이지 대기는 400,000ms였고 하네스 전체는 1,472,316ms였다. 아래는 `tests/deqp/functional/gles3/` 기준 상대 경로다.

| 입력 | rep190 | 추가 실행 |
| --- | --- | --- |
| draw/draw_arrays.html | 통과 14,975,210 | — |
| fbocolorbuffer/tex2d_04.html | 시간 초과, 통과 보고 305,300 직후 10초 스크립트 한도 | task189b 진단에서만 통과 |
| shaderindexing/vec4.html | 통과 3,001,173 | 앞 절 참조 |
| shadermatrix/mul_uniform_highp.html | 대기 시간 초과, 통과 보고 1,994,600 | recheck197 통과 2,781,757 |
| texturefiltering/2d_formats_01.html | 통과 2,021 | — |
| textureformat/sized_color_2d_pot_02.html | 통과 337 | — |
| textureshadow/2d_nearest_never.html | 통과 463 | — |
| texturespecification/basic_teximage3d_2d_array_00.html | 통과 1,544,547 | — |
| transformfeedback/point_size.html | 통과 151 | — |
| uniformapi/value_assigned.html | 실패 334 | uall200 통과 76,177 |
| uniformbuffers/multi_nested_struct.html | 통과 337 | — |
| vertexarrays/single_attribute.output_type.int.html | 통과 4,290,477 | — |

recheck197은 subscript195의 실행 복사본으로 페이지당 1,800,000ms를 허용했다. 별도로 고른 buffercopy.html도 99,876건 통과했고 두 페이지의 전체 시간은 401,784ms였다. 작업별 시간 한도를 올린 진단 기록은 원본 통과 수에서 제외한다.

### P74-04-b2e3d3d1 실수 깊이 텍스처 (2026-12-29)

[OpenGL ES 3.0.6](https://registry.khronos.org/OpenGL/specs/es/3.0/es_spec_3.0.pdf) 2019-11-01 판 §3.8.3, 인쇄 126쪽을 2026-12-29 tools/webfetch JRE 25로 확인했다. 전송할 깊이값은 0~1로 제한한다. WebGLTextures.typed에서 정렬과 행·층 선택을 마친 사본의 실수 깊이에만 적용한다. 스텐실 워드와 일반 실수 색상은 그대로 둔다.

Windows JRE 6u45 및 WSLg JRE 17의 WebGL2DepthClamp·DepthAttach·DepthSample 각 3개 통과. DEPTH_COMPONENT32F에 -2, 3, 0.5를 전송해 셰이더에서 각각 0, 1, 0.5와 같은지 검증했다. 부분 입력 오프셋과 픽셀 버퍼 오프셋을 적용한 뒤에도 JS 배열과 버퍼 원본은 변하지 않았다. SDK 2.0.0 shadowquick202는 두 페이지 모두 실수 깊이 비교 오류 1건을 보고한 뒤 스크립트 10초 제한에 도달했다. 전송 단계 수정만으로는 원본 그림자 시험을 해결하지 못했다.

### P74-04-b2e3d3e conformance2 재시험 (2026-12-29)

es2final199는 JRE 6u45, Radeon에서 프로그램 회수 적용 후 1663~2668번을 100개씩 별도 JVM에서 실행했다. 페이지 대기 24,000ms, 스크립트 기본 한도다. 초기 전수와 대소문자 포함 경로가 같은 1,006개 중 1,003개 통과, 3개 실패였다.

- misc/uninitialized-test-2.html은 47건 보고 뒤 2억 단계 한도에서 중단됐다.
- renderbuffers/framebuffer-test.html은 56건 통과, 4건 실패다. 실패 문구에는 FRAMEBUFFER_ATTACHMENT_RED_SIZE와 FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE가 있지만 실제 네 호출은 FRAMEBUFFER_RED_SIZE와 FRAMEBUFFER_DEPTH_SIZE를 넘긴다. 같은 리비전 specs/latest/2.0/index.html의 getFramebufferAttachmentParameter 표에 없는 이름이므로 INVALID_ENUM을 유지한다. Windows JRE 6u45와 WSLg JRE 17에서 BridgeWebGL2MissingAttachment가 읽기 및 그리기 대상을 검사했다. 올바른 이름으로 빈 연결의 크기를 조회하면 INVALID_OPERATION이고 OBJECT_NAME은 오류 없이 null이다.
- textures/canvas_sub_rectangle/tex-3d-rgb32f-rgb-float.html은 507건 통과, 6건 실패다. 전송 시 OUT_OF_MEMORY 세 번과 각 화소 불일치가 있었다. 원본은 매회 새 텍스처를 만들고 명시적으로 지우지 않는다. 64 MiB 문맥 한도와 기존 참조 큐를 유지했다. depth201 복사본에서 RGB32F와 RGBA32F를 함께 독립 JVM으로 세 번 반복한 canvas202v1~3은 각각 두 페이지 513건씩 통과했다. 회수 시점의 영향을 배제하지 못하므로 간헐 실패로 남긴다.

### P74-04-b2e3d3d2 비교 모드와 실수 색상 확장 분리 (2026-12-29)

기존에는 DEPTH_COMPONENT32F에도 일반 실수 색상의 선형 필터 확장을 요구했다. 색상 형식으로 분류한 결과, 텍스처를 불완전하다고 판단해 그림자 비교 결과가 검게 출력됐다. 별도 진단에서 0.5를 비교하는 네 좌표 묶음 모두에서 오차를 확인했다. SDK의 nearest_mipmap_nearest는 축소 시 최근접 밉맵, 확대 시 LINEAR를 사용한다. 장치의 깊이 비교가 켜진 경우 실수 색상 확장 없이 선형 필터를 사용하도록 수정했다. 비교를 끈 깊이와 정수 텍스처에는 최근접 필터 제한을 유지한다.

- Windows x64 JRE 6u45와 WSLg x64 JRE 17에서 WebGL2Depth 4/4씩 통과했다. 0.5 깊이와 같은 참조값에 LEQUAL이면 녹색, LESS이면 검정이다. 별도 샘플러와 비교를 끈 상태도 확인했다.
- Windows SDK 2.0.0 shadow203에서 원본 2d_nearest_mipmap_nearest_less_or_equal.html 31,898건, less.html 21,146건을 33,098ms에 모두 통과했다. 기본 스크립트 한도를 유지했다. 시간이 오래 걸리던 원인은 실패 화소의 추가 판정 비용도 포함했다. 이전 진단과 변경 전 장시간 실행을 통과로 합산하지 않는다.

### P70-03-a Linux VP9 영상의 색상 범위 (2026-12-29)

WSLg Ubuntu 26.04 x64 JRE 17, GStreamer 1.28.2. SDK의 720p VP9 BT.709 영상에서 BGRx 출력은 회색 125였고 정적 RGB 대조군은 127이었다. 16비트 중간 색상 변환에서는 128·127·128이었다. [videoconvert의 원시 형식](https://gstreamer.freedesktop.org/documentation/videoconvertscale/videoconvert.html)과 [색상 정보](https://gstreamer.freedesktop.org/documentation/video/video-color.html)를 tools/webfetch JRE 25로 2026-12-29 확인했다.

시스템이 복호·색차 보간한 AYUV와 협상된 색상 정보를 읽는다. bt601·bt709는 제한 범위의 휘도와 색차를 기존 YuvColor와 같은 계수의 16.16 고정소수점으로 RGB 변환한다. 행렬을 알 수 없으면 해당 파이프라인을 닫고 BGRx 변환으로 다시 연다. 코덱과 플러그인은 포함하지 않는다. 매 프레임 2,048화소씩 전달한다.

- Linux SDK 1.0.4 linux1v205의 texture-srgb-upload는 영상 3건 실패였다. 수정 뒤 grayre206(1.0.4)과 graytwo206(2.0.0) 모두 같은 원본 7건 통과, texture-video-transparent도 각각 242건 통과, JVM 종료 0. 영상 회색은 127, sRGB 표본은 54다.
- BridgeLinux의 PCM·반복 종료·미지원 AVC·패널·탐색 화소 5/5 통과. GCC 15로 양쪽 ELF를 재빌드하고 readelf로 x64·AArch64와 JNI 심볼, libc 및 로더 의존성을 확인했다. ARM64 실기 및 Linux H.264·HEVC 재생은 미검증이다.

### P74-04-b2e4b3a 장치의 텍스처 오프셋 경계 (2026-12-29)

WSLg linux2v205에서 드라이버가 MIN_PROGRAM_TEXEL_OFFSET보다 1 작은 값과 MAX_PROGRAM_TEXEL_OFFSET보다 1 큰 값을 받아들였다. 고정 리비전 specs/latest/2.0/index.html의 텍스처 조회 오프셋 제한에 따라 ES 3.00 식 검사 시 textureOffset, textureProjOffset, texelFetchOffset, LodOffset 및 GradOffset 계열의 실제 오프셋 인수를 구분한다. 명시적 ivec2·ivec3 생성자의 정수식과 장치 경계 상수를 토큰 단위로 확인한다. 다른 변수로 전달된 복합 상수와 나머지 형식은 장치 컴파일러 검사가 필요하다.

Windows JRE 6u45 offset206win 및 Linux JRE 17 offset206의 원본 texture-offset-out-of-range 모두 6/6 통과. 두 환경의 BridgeWebGL2TexelBounds에서 양 경계, 한 칸 밖, 정수식과 중첩 좌표 인수를 확인했다.

### P74-04-b2e4b3b 셰이더 반복문의 부수 효과

WSLg D3D12에서 `loops-with-side-effects.html`의 처음 두 검사에 실패했다(8/10). 다른 카운터가 3에서 멈출 때 생기는 색상을 비교하는 작은 시험을 추가했다. 반복문 보호 카운터의 0 이하 탈출과 호출 전체 3,072회 상한을 유지하면서, 감소식 결과의 하한을 명시했다. Windows JRE 6과 WSLg JRE 17 각각 `BridgeWebGL2DynamicLoops` 및 SDK 2.0.0 `/conformance2/glsl3/` 34/34 통과(glsl207, linglsl207). 수정 전후의 차이는 이 장치에서 재현한 결과이며 드라이버 내부 원인은 확정하지 않았다.

### P73-05-b5d7d2c4 WebGL 1.0.4 재검증 (2026-12-29)

[페이지별 대조표](webgl1-final-20261229.tsv)의 세 수치는 원본 페이지 내부 통과/실패/건너뜀 횟수다. `-`는 선택하지 않은 입력이다. 971개 경로를 이전 목록과 대조한 결과 누락과 중복이 없었다.

- Windows JRE 6u45의 es1final204는 32초 제한, 125개씩 나누어 966개 통과, 2개 실패, 3개 시간 초과였다. retry1206에서 350초로 늘려 many-draw-calls, multisample-corruption, out-of-bounds-uniform-array-access와 uniform-default-values를 실행해 모두 통과했다. 마지막 열은 이 조합으로 969/971이다.
- WSLg JRE 17 linux1v205는 11개 중 8개 통과했다. 색 변환 수정 후 grayre206의 sRGB 및 투명 영상 시험은 모두 통과했다. 두 x64 환경 모두 shader-with-reserved-words에서 이중 밑줄 8건, shader-with-double-underscore에서 프래그먼트 단계의 attribute 1건이 실패했다. 위에 기록한 규격 판정을 유지하며 P73-05의 미해결 항목으로 남긴다.

### P74-04-b2e4b3c1 D3D12의 깊이·스텐실 전송 (2026-12-29)

WSLg D3D12에서 `UNSIGNED_INT_24_8`의 깊이를 0으로 고정하고 하위 스텐실을 0에서 1로 바꾸면 깊이 표본이 1로 읽혔다. `0x12345678`의 깊이를 빨강으로 출력하면 255가 나왔고, 하위 바이트를 0으로 바꾸면 18이었다. 전체 입력과 부분 갱신에서 모두 재현했다. WebGLTextures가 선택한 연속 바이트를 확인하고 surface.c의 D3D12 경로에서만 원본 스텐실을 유지한 채 임시 텍스처의 깊이만 다시 복사한다. 스텐실이 모두 0이면 이 과정은 생략한다. 추가 메모리는 한 층의 복사본과 임시 GPU 저장소이며 64 MiB 입력 제한을 유지한다.

- nativebridge/build.bat 및 build.sh로 Windows MSVC, Linux GCC 15의 x64와 ARM64 라이브러리를 빌드했다. ARM64는 실행하지 못했다.
- JRE 6u45 Windows와 WSLg JRE 17의 `BridgeWebGL2Depth` 각각 6/6 통과. 참조값 1.1, -0.1, 0.5를 고정소수점과 실수 깊이에서 대조했다. 가위 검사로 가려진 위치에 부분 갱신한 깊이와 스텐실 109를 독립적으로 확인했다. 스텐실 비교값 108은 그려지지 않았으며 입력 배열, 가위 검사 및 양쪽 프레임버퍼 바인딩을 유지했다.

### P74-04-b2e4b3c2 및 P74-04-b2e4b3 원본 대조 (2026-12-29)

[WSLg와 Windows 선택 시험](webgl2-wslg-20261229.tsv)은 초기 2,669개 인덱스와 원본 경로에 맞춰 검증했다. Windows 표시가 없는 열은 Linux x64 WSLg D3D12 JRE 17이다. 숫자는 페이지 안의 통과/실패/건너뜀 보고 수이며 `-`는 미선택이다.

- linux2v205에서 48개 중 41개 통과, 5개 실패, 2개 시간 초과였다. 깊이 비교가 중단된 두 페이지에서 0.5를 기준으로 DEPTH24_STENCIL8 화소 오차가 보고됐다. 수정 뒤 `textureshadow/2d_nearest_mipmap_nearest_less_or_equal.html` 31,898건과 `2d_nearest_mipmap_nearest_less.html` 21,146건이 두 장치 모두 통과했다. lshadow209의 대기는 65초, Windows wshadow209는 80초였다.
- 동일한 48개를 110초 대기로 다시 실행한 l48v209는 45개 통과, 3개 실패였다. 그림자 비교, 반복문 부수 효과, 텍스처 오프셋 시험이 통과했으며 문맥·균일 변수·부동소수점 전송 등도 재확인했다. 남은 세 페이지는 Windows와 같은 negativefragmentapi의 대기 오류 코드, framebuffer-test의 정의되지 않은 속성, uninitialized-test-2의 스크립트 단계 한도다. graytwo206의 별도 영상 2건은 48개 통계에서 제외했다. 두 장치 모두 전체 적합성 미확인이다.

### P69-01-b1 Windows x64의 선언과 첫 화면 (2026-12-29)

JRE 6u45의 `BridgeWindowsDeclarations`, `BridgeWindowsWebmProbe`로 시스템 공급자를 직접 조회했다. 디코더 등록 비트는 893이다. MP4 표본의 avcC에서 프로파일·호환성·레벨을 읽어 선언했다. Media Foundation의 첫 프레임을 확인한 범위는 아래와 같다.

| 입력 | MIME 및 codecs | canPlayType | 실제 열기 |
| --- | --- | --- | --- |
| colors.mp4 | video/mp4, avc1.42c00b | maybe | 통과 |
| pulses.mp4 | video/mp4, avc1.42c00b와 mp4a.40.2 | maybe | 통과 |
| selectable-vp8.webm | video/webm, vp8 | maybe | 통과 |
| vp9-seek.webm | video/webm, vp9 | maybe | 통과 |
| av1-hidden.webm | video/webm, av01 | maybe | 통과 |
| HEVC Main, Main 10 선언 | video/mp4, hvc1.1.6.L93.B0 및 hev1.2.4.L120.B0 각각 | 빈 문자열 | 디코더와 재생 표본 부재로 미확인 |

HEVC의 등록을 가정한 단위 시험은 실기 통계에 넣지 않았다. 이 PC의 응답과 첫 화면을 다른 설치 조합이나 임의의 프로파일에 적용할 수 없다.

### P74-04-b2e4b4 구조체 및 필드 배열 (2026-12-29)

Windows x64 SDK 2.0.0 wprec210의 shaderstruct는 2,305,184건 통과 및 16건 컴파일 오류를 보고한 뒤 10초 스크립트 한도에 도달했다. WebGLArraySizes에서 구조체 배열과 중첩 필드의 길이를 접근 경로에 따라 구한다. 바깥 배열의 길이 조회 경로는 같은 형식의 첫 원소로 구성하므로 사용자 첨자를 다시 평가하지 않는다. 호출이나 복합 중첩식 전체를 해석하지는 않는다. struct212에서 3,417,406건 통과 및 역순 접근을 쓰는 4건 컴파일 실패로 좁혔다. 이어 `2-i`도 정수 첨자로 처리했다.

- 이름은 같고 길이가 다른 두 필드에 범위 밖 정수로 읽기와 쓰기를 시도해 결과 화소를 확인했다. Windows JRE 6과 WSLg JRE 17 각각 BridgeWebGL2Array 3/3 통과, Windows ia212 및 ia212b에서 glsl3 전체와 arrays·constant_expressions·functions·scoping 원본 38/38 통과.
- nb-default210은 변경 전 브라우저로 전체 설치 성공했다. 이 JAR와 새 시험을 혼합한 nb-standalone210은 ArrayFields 1건 실패, 147건 통과, 9건 건너뜀이다. 동일 소스 버전으로 루트 설치부터 다시 진행한다.

### P75-05-b2b2 x64 실제 창과 영상 경로 (2026-12-29)

- Windows 10 x64 JRE 6u45, WGL AMD Radeon OGLP-230330. 브라우저·video JAR와 nativebridge를 사용하고 `-Dswp.test.gpu=hardware -Dswp.test.gpuWindow=true -Dswp.test.expectVideo=true`로 TestRunner를 실행했다. 150건 통과, 7건 건너뜀이다. Linux 영상 5건과 SDK를 지정해야 하는 2건을 별도 실행했다. `BridgeWindowsNpot`은 원본 ZIP으로 1/1 통과했고 WebGLConformanceTest의 적합성 시험은 위 표에 구분했다. 실제 창의 320×240 지우기와 읽기 평균 433µs, EDT 처리 243µs였다.
- Ubuntu 26.04 WSLg x64 JRE 17, AMD Radeon D3D12 Mesa 26.0.8. `GALLIUM_DRIVER=d3d12`에서 BridgeGraphics 4건, BridgeWebGL 123건, BridgeLinux 5건과 별도 BridgeVisibleGraphics 1건이 통과했다. 320×240 지우기와 읽기 846µs, EDT 처리 360µs였다. 측정 값은 다른 작업도 실행 중인 이 PC에서 관찰한 값이다. `MESA_GLES_VERSION_OVERRIDE=2.0` 및 `GALLIUM_DRIVER=llvmpipe`의 BridgeWebGL2Fallback이 각각 통과했다. 후자는 BridgeGraphics 3건 통과, 하드웨어 캔버스 1건 건너뜀으로 ES 2·3 모두 거부했다.
- JRE 6u45 BridgeVideoMatrix의 `swp.test.modules`를 빈 문자열·video·native·nativevideo로 바꾸고 해당 JAR만 포함해 4/4 통과했다. 데스크톱의 `-Dswp.test.desktop.bridge=true -Dswp.test.filter=BridgeLive`는 SettingsTest 두 건 통과다. 최초 실행에서 관계없는 TLS 시험 클래스 로딩에 누락됐던 tls13과 시험 JAR를 클래스패스에 추가해 전체 탐색도 확인했다. 실제 설정 변경 전후의 탭·프레임·팝업·재생 경로를 검사했다.

최종 struct212b에서 shaderstruct는 3,584,064건 통과, 실패와 건너뜀 0건으로 완료했다. 같은 실행의 shaderbuiltinvar는 fragcoord_xyz에서 통과 보고 104,700건 뒤 스크립트 시간 한도(10초)로 중단돼 600초 대기에도 완료 보고가 없었다. 이전 vertex_id 오류는 재보고되지 않았으나 이 페이지를 통과로 간주하지 않는다. WSLg linarray213도 배열·함수·GLSL 원본 38개를 모두 통과했다.

### P74-04-b2e4b2 WebGL 2.0.0 결과 대조 (2026-12-29)

[후속 실행 표](webgl2-retest-20261229.tsv)는 Windows x64 Radeon, JRE 6u45에서 얻었다. 초기 목록의 경로와 번호를 대소문자까지 대조했으며 누락이나 중복은 없었다. 단계마다 다른 시점의 빌드로 시험했으므로 한 빌드의 전수 통과율로 해석할 수 없다.

- segment171은 es2a171(0~1849번, 1,180개 통과·37개 실패·633개 시간 초과)과 es2b171(1850~2668번, 799개 통과·20개 실패)의 합이다. 이후 es2last176은 1650~2668번에서 994개 통과, 20개 실패, 5개 시간 초과였다.
- later_runs에는 선택 회귀와 장시간 실행을 나열했다. last_run과 last_result는 해당 경로의 마지막 적용 결과다. es2last176과 겹치는 ctx174·float175는 이전 기록으로만 보관했다. `-`는 선택하지 않은 경로다. 보고 횟수는 통과/실패/건너뜀 순서다. 원본을 수정한 진단과 별도 수신기에서 한도를 늘린 실행은 집계에서 제외했다.

| 번호 | 목록 | 통과 | 실패 | 시간 초과 |
| --- | --- | ---: | ---: | ---: |
| 0~887 | conformance | 885 | 3 | 0 |
| 888~902 | dEQP 셰이더 자료 | 15 | 0 | 0 |
| 903~1662 | dEQP 기능 | 170 | 1 | 589 |
| 1663~2668 | conformance2 | 1,004 | 2 | 0 |
| 합계 | 2,669개 | 2,074 | 6 | 589 |

295·334번은 이중 밑줄 식별자와 프래그먼트 한정자, 869번은 이미지 완료 시점, 1630번은 clientWaitSync 오류 코드, 1722번은 스크립트 2억 단계 한도, 1732번은 정의되지 않은 프레임버퍼 속성에서 실패했다. 위 절의 개별 재현 및 판정 근거를 유지한다.

시간 초과 589개 중 51개는 로그에 스크립트 시간 한도가 명시됐다. 그 외 494개는 중간 진행 보고가 있었고 44개는 보고 횟수가 없었다. textureshadow 112개, texturefiltering 102개, texturespecification 78개, framebufferblit 40개, shaderoperator 37개, shadermatrix 32개, transformfeedback 28개가 포함된다. 짧은 구간 시험의 대기 시간과 페이지 내부 한도는 구분해야 한다. 예를 들어 wprec210에서 shaderprecision_float는 30,977건 통과했지만 shaderswitch는 345초 동안 4,667,600건까지 보고하고 완료되지 않았다. 남은 시간 초과와 실패는 P74-04 전체 적합성 판정에 남긴다.

### P75-05-b2b1 최종 설치 및 JAR 검사 (2026-12-29)

Windows x64에서 루트 `mvn -B -o install`과 그 다음 nativebridge 디렉터리의 `mvn -B -o clean install`이 모두 성공했다. JDK/JRE 6u45로 제품과 회귀 시험을 실행했다. 새 배열 시험과 이전 브라우저가 섞였던 nb-standalone210의 실패는 동일한 소스로 다시 빌드한 nb-standalone213에서 해소됐다.

- nb-default213은 TestRunner 기준 엔진 1,008건, TLS 134건, 브라우저 5,006건, 비디오 96건, PDF 449건, 데스크톱 78건으로 6,771건 통과, 실패 0건, 건너뜀 65건이다. WebAssembly WPT 별도 113개 변형에서 2,292건 통과, 알려진 실패 15건, 예상 밖 0건, 건너뜀 90건이었다.
- 별도 실행에서는 기존 build/p33-research의 두 Opus 원본 벡터 디렉터리를 지정해 28/28 통과했다. Zulu 25를 상호 운용 서버로 지정해 JsseInteropTest와 데스크톱 TLS 시험 클래스가 각각 5/5 통과했다. TLS 모듈과 headless 모드에서 브라우저 선택 시험 클래스 51개 통과, 창 4개와 VP8 2개 건너뜀이다. video·TLS를 함께 둔 영상 시험 2/2, RTC 송수신·신호 클래스 12/12 통과다. 호스트 포인터를 직접 움직이거나 화면을 캡처하는 opt-in 시험 3건은 실행하지 않았다. 별도 결과는 기본 합계에 더하지 않았다.
- nb-standalone213은 148건 통과, 실패 0건, 건너뜀 9건이다. 별도 실행한 항목은 video JAR, 실제 창, Linux 영상 5건 및 SDK 2건이다. 적합성 시험 결과에는 위의 실패와 시간 초과가 남아 있다.
- JRE 6에서 NativeLibraryImage로 완성한 JAR를 검사했다. 리소스 및 META-INF/swpbridge.properties에 있는 네 SHA-256이 각 원본과 일치했다.

| JAR 내 경로 | SHA-256 |
| --- | --- |
| native/linux-arm64/libswpbridge.so | `5836dd87113d6a3c3fb4d3f2e6a7c767966d897da07da18319e62d41077224c3` |
| native/linux-x64/libswpbridge.so | `9b7c974518427b4b3b3eb717775aa8b5fd899889b12cb0b186780b2f19d2c972` |
| native/windows-arm64/swpbridge.dll | `4be87d15c64cd7f154760dfef1c28ae6765e17efe612c71f8d3791e646f24ab1` |
| native/windows-x64/swpbridge.dll | `23a3dd243f33fd4d8aae3e696f015b0558b8d21ec0fe15619dcd2f095315217d` |

### P74-04-c2 스크립트 한도와 페이지 대기 분리 (2026-12-30)

[원본 재시험과 별도 진단 95개 경로](webgl2-limits-20261230.tsv)는 이전 표의 대소문자 포함 인덱스 및 경로와 일치한다. Windows JRE 6u45의 브라우저와 선택 JAR를 독립 폴더에 복사해 16개 이하씩 실행했다. 앞서 첫 보고가 없었던 44개 원본은 first218에서 23개 통과, 21개는 첫 보고 후 10초 스크립트 한도에 도달했다. `swp.khronos.ms=900000`, `swp.khronos.stallMs=45000`을 적용했다.

그 21개와 이전 표에서 이미 스크립트 시간 한도를 확인한 51개만 diag219에서 별도로 실행했다. SDK 원본 ZIP은 그대로 두고 시험 클래스의 로컬 진단 수신기를 사용했다. `swp.khronos.diagnosticTaskMs=90000`, `swp.khronos.stallMs=105000`으로 로컬 시험 페이지의 한도만 조정했다. 60개가 완료됐고 12개는 2억 단계 한도에 걸렸다. 후자는 fbocolorbuffer 6개, texturefiltering 2개, vertexarrays 3개, shaderbuiltinvar다. 제품의 기본 실행 한도는 변경하지 않았고 진단 결과는 원본 통계에 더하지 않는다.

### P74-04-c1 WebGL 2.0.0 장시간 재시험 (2026-12-30)

[원본 2,669개 최종 대조표](webgl2-final-20261230.tsv)의 previous 열은 12월 29일 구간별 집계다. 시간 초과 589개 중 당시 스크립트 한도가 명시된 51개를 제외한 538개를 Windows x64 JRE 6u45와 Radeon에서 다시 실행했다. 독립 폴더의 동일한 JAR로 번호와 경로를 고정하고 16개 이하씩 새 JVM을 사용했다. `swp.khronos.ms=900000`, `swp.khronos.stallMs=45000`, `swp.khronos.quiet=true`, `swp.khronos.video=true`로 실행했다. 브라우저의 스크립트 한도와 SDK 원본은 유지했다.

| 대상 | 페이지 | 통과 | 실패 | 스크립트 10초 중단 |
| --- | ---: | ---: | ---: | ---: |
| first218, 이전 중간 보고 없음 | 44 | 23 | 0 | 21 |
| even218, 이전 중간 보고 있음·짝수 | 245 | 220 | 0 | 25 |
| odd218, 이전 중간 보고 있음·홀수 | 249 | 230 | 0 | 19 |
| 이 세 실행 | 538 | 473 | 0 | 65 |
| 이전 결과와 경로별 합산 | 2,669 | 2,547 | 6 | 116 |

대상 경로의 누락·중복이 없고, 116개 모두 스크립트의 시간 제한이 기록됐다. texturefiltering 33개, fbocolorbuffer 24개, vertexarrays 19개, texturespecification 13개, shadertexturefunction 12개, framebufferblit 7개, fbomultisample 3개, fborender 2개, shadermatrix 2개, shaderbuiltinvar 1개다. 6개 실패는 위 P74-04-b2e4b2에 기록한 경로와 같다. 903~1662번 dEQP 760개 중 643개가 통과했다. 이 집계는 장치·시점별 합산이고 WebGL 2 전체 적합성은 미완료다.

### P74-04-c 스크립트 중단 116개 최종 진단 (2026-12-30)

[원본 결과와 로컬 진단 대조표](webgl2-diagnostic-20261230.tsv)는 원본 116개 각각에 대해 한 번의 진단을 기록했다. diag219의 72개 외에 even218·odd218에서 시간 제한에 도달한 44개도 같은 조건에서 살펴봤다. diag220은 26개 중 17개, diag221은 18개 중 3개가 완료됐다. 세 실행에서 모두 80개가 진단 조건으로 통과했다. 나머지 36개는 스크립트 2억 단계 한도에 도달했다. vertexarrays 15개, shadertexturefunction 8개, fbocolorbuffer 6개, fbomultisample 3개, texturefiltering 2개, texturespecification 및 shaderbuiltinvar 각각 1개다. 시간 한도와 단계 한도는 제품에서 유지했다. 시험 모드에서만 통과한 80개도 원본 시간 초과 집계에 남겼다.

추가로 시험 실행기만 바꾼 뒤 nativebridge의 `mvn -B -o verify`를 실행해 148개 통과, 0개 실패, 9개 건너뜀을 재확인했다. 재포장한 JAR와 설치·배포한 JAR의 압축 항목 37개는 경로와 각 항목 SHA-256이 일치했다. 보관한 결과물은 배포판과 동일한 설치 빌드로 맞췄다. SHA-256은 `02b5859ce0aefbe26ef33abd538181f5ba0b53c582e8c0e7d6b66e86e4122081`이다.
