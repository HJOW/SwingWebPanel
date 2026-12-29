# SwingWebPanel Browser

압축을 푼 폴더에서 Java 6 이상으로 실행합니다.

- Windows 명령 프롬프트에서 `swingwebpanel.bat`
- Linux 터미널에서 `./swingwebpanel.sh`

명령 뒤에 시작 주소를 붙일 수 있습니다. 런처는 PATH의 Java를 먼저 사용합니다.
PATH에서 Java를 찾지 못하면 Java 설치 디렉터리를 `JAVA_HOME`으로 설정하세요.

Java 6과 7에서는 내장 TLS 모듈을 사용합니다. VP8, VP9, AV1 WebM 영상의 재생은 기본으로 켜져 있습니다. **도구 → 설정 → 콘텐츠 → 비디오 재생 사용**에서 재생 여부를 바꿀 수 있습니다.
PDF 문서는 기본적으로 브라우저 안에 표시합니다. **도구 → 설정 → 콘텐츠 → PDF 문서 표시**에서 이 기능을 끄거나 다시 켤 수 있습니다.

`lib/`의 이미지·오디오·비디오·PDF·WebAssembly JAR은 선택 사항입니다. 앱을 종료한 뒤 필요한 JAR를 남기거나 다시 넣고 시작하세요. 기본 PNG·GIF·JPEG·BMP·WBMP와 WAV·AIFF·AU의 기본 형식은 앱 JAR가 제공합니다. WebM 음성에는 오디오 JAR도 필요합니다. `lib/swingwebpanel-wasm.jar`가 있으면 웹 페이지와 Worker에서 WebAssembly 2.0을 실행하고, 없으면 `WebAssembly` 객체를 제공하지 않습니다.

선택 배포판의 `lib/swingwebpanel-nativebridge.jar`는 Windows와 Linux의 x64·ARM64용 연결 모듈입니다. **도구 → 설정 → 콘텐츠 → WebGL과 시스템 비디오에 nativebridge 사용**에서 끌 수 있습니다. 앱을 종료한 뒤 이 JAR를 제거해도 기존 비디오 모듈을 사용할 수 있습니다. Windows x64에서 시스템 디코더를 통한 H.264 MP4와 일부 WebM 재생을 확인했습니다. 다른 플랫폼과 코덱은 설치 상태 및 구현 범위에 따라 다릅니다. WebGL은 개발 중입니다.

프로젝트 라이선스는 `LICENSE`에 있고 포함된 자료의 고지는 `licenses/`에 있습니다.
