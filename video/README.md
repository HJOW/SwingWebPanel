# 선택 비디오 모듈

SwingWebPanel에서 VP8 8비트, AV1 Main 8·10비트, VP9 Profile 0 8비트 및 Profile 2 10·12비트 SDR WebM의 키·인터 프레임을 CPU로 복호합니다. 오디오 JAR가 있으면 같은 파일의 Opus 또는 Vorbis 트랙을 브라우저 오디오 출력에 연결합니다. 영상은 오디오 JAR 없이도 재생할 수 있습니다.

데스크톱에서는 `desktop-video` Maven 프로필로 모듈을 포함한 실행 JAR을 빌드할 수 있습니다. 모듈을 활성화하면 WebRTC로 보호 VP8 영상을 수신해 Swing의 `video.srcObject`에 표시합니다. Chromium 송신과 Java 6 수신을 검증했습니다. [지원 범위와 계획](../docs/progress/webrtc.md)

저장소 루트에서 `mvn -pl video -am package`를 실행합니다. 클래스를 직접 배치하려면 `browser/target/swingwebpanel.jar`와 함께 `video/target/swingwebpanel-video.jar`를 클래스패스에 추가합니다. Maven에서는 `org.duckdns.hjow:swingwebpanel-video`가 브라우저 모듈을 가져옵니다.

```java
SwingWebPanel panel = new SwingWebPanel();
if (SwingWebPanel.isVideoModuleAvailable()) {
    panel.setVideoModuleEnabled(true);
}
panel.setPage("classpath://example.html");
```

창에 표시할 컴포넌트는 다른 Swing 컴포넌트처럼 `JScrollPane`으로 감쌀 수 있습니다. 비디오 설정은 새 미디어 요청에 적용합니다. 페이지를 이미 열었다면 `refresh()`로 다시 읽습니다. 모듈을 빼거나 끈 환경에서도 브라우저를 쓸 수 있습니다.

가로 WebVTT 자막은 `<track kind="captions" src="captions.vtt" default>`로 지정할 수 있습니다. 이 기본 트랙은 JavaScript를 꺼도 표시되며, 재생 위치와 탐색에 맞춰 갱신됩니다.

현재 WebM 파일을 모두 받은 뒤 재생합니다. 화면당 2,073,600픽셀, 64 MiB 파일, 4 MiB 패킷, 200,000 패킷, 최대 4시간, 키 프레임 사이 600 패킷을 지원합니다. AV1은 단일 계층이고 VP9은 타일, 세그먼트, 프레임 사이의 확률 적응을 처리합니다. 영상 패킷마다 WebM 시각에 대응하는 표시 화면은 최대 하나입니다. Y′CbCr 4:2:0 SDR을 BT.601 또는 BT.709로 표시합니다. VP8에서는 키 프레임의 표시 배율과 WebM Colour 영역의 색 행렬·표본 범위를 적용합니다. `<source>`의 코덱 표기에서 VP8에 `vp8` 또는 `vp8.0`, AV1 Main 10비트에 `av01.0.01M.10`, VP9 Profile 2 12비트에 `vp09.02.10.12`를 사용할 수 있습니다. 레벨과 티어는 파일에 맞춰 적습니다. MP4 영상, HDR, 영상 알파, MSE 및 비디오의 Web Audio 그래프 연결은 미지원입니다. [AV1·VP9 검증](../docs/progress/video.md) · [VP8 검증](../docs/progress/vp8.md)
