# 선택 비디오 모듈

SwingWebPanel에서 AV1 Main 8비트 SDR과 손실·무손실 독립 키 프레임으로 구성한 VP9 Profile 0 SDR WebM을 재생합니다. Java 6에서 CPU로 복호하며, 같은 파일의 첫 Opus 또는 Vorbis 트랙을 브라우저 오디오 출력에 연결합니다.

저장소 루트에서 `mvn -pl video -am package`를 실행합니다. 클래스를 직접 배치하려면 `browser/target/swingwebpanel.jar`와 함께 `video/target/swingwebpanel-video.jar`를 클래스패스에 추가합니다. Maven에서는 `org.duckdns.hjow:swingwebpanel-video`가 브라우저 모듈을 가져옵니다.

```java
SwingWebPanel panel = new SwingWebPanel();
if (SwingWebPanel.isVideoModuleAvailable()) {
    panel.setVideoModuleEnabled(true);
}
panel.setPage("classpath://example.html");
```

창에 표시할 컴포넌트는 다른 Swing 컴포넌트처럼 `JScrollPane`으로 감쌀 수 있습니다. 비디오 설정은 새 미디어 요청에 적용합니다. 페이지를 이미 열었다면 `refresh()`로 다시 읽습니다. 모듈을 빼거나 끈 환경에서도 브라우저를 쓸 수 있습니다.

현재 WebM 파일을 모두 받은 뒤 재생합니다. 단일 계층, 화면당 2,073,600픽셀, 64 MiB 파일, 4 MiB 패킷, 200,000 패킷, 최대 4시간, 키 프레임 사이 600 패킷을 지원 범위로 정했습니다. VP9은 한 개의 타일과 세그먼트 기능을 끈 독립 키 프레임만 포함하는 영상에서 재생과 탐색을 지원합니다. VP9 인터 프레임과 슈퍼프레임, MP4 영상, HDR, 영상 알파, MSE 및 비디오의 Web Audio 그래프 연결은 미지원입니다. [검증 기록](../docs/progress/video.md)
