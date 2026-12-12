# 선택형 VP8 영상 설계와 검증 자료

## P54-02 대상과 구현 경계

- [RFC 6386](https://www.rfc-editor.org/rfc/rfc6386)(2011-11) §9.1의 프레임 태그·키 헤더로 버전·표시 여부·첫 파티션·코딩 크기·스케일을 읽는다. §9.2–9.11의 문맥, §11–15의 인트라 복원·잔차·필터, §16–18의 인터 예측을 차례로 검증한다. 키 화면에서 참조와 문맥을 초기화하고 숨은 화면은 표시하지 않으면서 필요한 참조를 갱신한다.
- [WebM 컨테이너 지침](https://www.webmproject.org/docs/container/)(2026-12-12 조회)의 `V_VP8`과 `video/webm; codecs=vp8` 및 `vp8.0`을 대상으로 한다. 8비트 Y′CbCr 4:2:0 SDR과 기존 BT.601·BT.709 색 변환을 사용한다. 기존 선택 모듈의 2,073,600픽셀, 파일 64 MiB, 패킷 4 MiB와 탐색 구간 한도를 적용한다. 키 헤더의 스케일 값을 보존하고 표시 지원을 WebM 연계에서 확인한다.
- WebM 색인·시각·음성은 P34 경로를 사용한다. VP8 프레임 복호는 압축 패킷과 참조 상태를 입력으로 받는다. WebP의 VP8 인트라 모드·계수·필터 중 공통 부분을 검토해 기존 WebP의 정지·애니메이션 회귀를 보존한다. RTP 및 영상 인코딩은 P55에서 추적한다.
- P54-03-b1은 불리언 산술 복호기와 계수 파티션 크기 표를 `media.codec.vp8.Vp8BoolDecoder`에 모았다. 파티션은 현재 프레임 경계로 제한하며 WebP도 같은 구현을 사용한다.

## 참조 입력과 기대 결과

`video/src/test/resources/media/vp8-motion-opus.webm`은 자체 합성한 96×70, 10 fps, 1.2초 영상과 48 kHz 430 Hz 합성음이다. FFmpeg `N-125875-g5d4d3bdc61-20260731`에서 libvpx와 libopus로 만들었다. FFprobe는 표시 화면 12개 중 0번과 6번을 키 화면으로 판정한다. 나머지 10개는 인터 화면이다. 영상 평면을 FFmpeg의 libvpx와 독립 VP8 디코더로 각각 풀어 전부 비교했다. 두 출력의 120,960개 8비트 YUV420p 표본이 일치했다. `vp8-motion-opus.yuv.gz`에 저장한 참조의 압축 해제 SHA-256은 `d473421d2875125212484ad112b18fcf9bc079b01f9312e16c35ef1df4c304b5`다.

```sh
ffmpeg -f lavfi -i 'testsrc2=s=96x70:r=10:d=1.2' -f lavfi -i 'sine=f=430:r=48000:d=1.2' -c:v libvpx -threads:v 1 -g 6 -keyint_min 6 -lag-in-frames 0 -auto-alt-ref 0 -deadline good -cpu-used 1 -crf 30 -b:v 120k -pix_fmt yuv420p -color_range tv -colorspace bt709 -c:a libopus -b:a 32k -f webm vp8-motion-opus.webm
ffmpeg -c:v libvpx -i vp8-motion-opus.webm -an -pix_fmt yuv420p -f rawvideo libvpx.yuv
ffmpeg -c:v vp8 -i vp8-motion-opus.webm -an -pix_fmt yuv420p -f rawvideo ffvp8.yuv
```

추가 독립 자료는 [WebM VP8 테스트 벡터 r1](https://chromium.googlesource.com/webm/vp8-test-vectors/+/refs/tags/r1/)이다. 2026-12-12에 `tools/webfetch`로 `vp80-00-comprehensive-001.ivf`를 받아 [libvpx의 SHA-1 목록](https://chromium.googlesource.com/webm/libvpx/+/1072267dc1d03df3415894dd2db86db605eaf05c/test/test-data.sha1)의 `5184c46ddca8b1fadd16742e8500115bc8f749da`와 일치함을 확인했다. 참조 벡터는 작업 디렉터리의 `build`에 있다. 숨은 참조와 해상도 변경, 손상 자료는 해당 하위 단계에서 추가한다.

## P54-03-b 압축 헤더와 문맥

`Vp8CompressedHeader`는 첫 파티션을 매크로블록 모드가 시작되는 위치까지 읽고 계수 파티션을 프레임 경계로 제한한다. 각 프레임의 변경은 독립 문맥에서 읽으며, 재구성이 성공한 뒤 `nextContext()`로 넘긴다. 엔트로피 갱신 플래그가 꺼지면 이전 확률을 전달하고 세그먼트·필터 상태는 해당 프레임의 갱신을 반영한다.

RFC 6386 §9·§12·§17.2와 libvpx v1.15.2의 [헤더](https://raw.githubusercontent.com/webmproject/libvpx/v1.15.2/vp8/decoder/decodeframe.c), [모드와 움직임 확률](https://raw.githubusercontent.com/webmproject/libvpx/v1.15.2/vp8/decoder/decodemv.c)을 2026-12-12에 대조했다. Java 6에서 실제 키 두 개의 참조 초기화, 인터의 참조 확률과 파티션, 합성 입력의 문맥 보존과 잘린 헤더를 확인했다. 화면 복원은 P54-03-c부터 이어진다.

## P54-03-c 키 화면 복원

기존 WebP VP8 디코더, 인트라 예측과 루프 필터를 `media.codec.vp8`로 옮겼다. WebP는 기존 ARGB 변환을 쓰고 비디오 시험은 테두리와 패딩을 제거한 Y, U, V 평면을 대조한다. Java 6u45에서 두 키 프레임의 20,160개 표본이 libvpx·FFmpeg 참조와 일치했다. 키·인터 헤더와 WebP 회귀를 합쳐 33건이 통과했다. 화면 사이의 참조와 예측은 P54-03-d에서 이어진다.

## P54-03-d3 참조와 인터 화면 복원

`Vp8VideoFrames`는 참조 슬롯과 코딩 영역을 확보하고 인터 모드·보간·계수·루프 필터를 사용한 뒤 상태를 확정한다. 표시 화면의 아래쪽 색차에서 차이가 발생해 참조 복사에 매크로블록 격자의 화면 밖 코딩 표본을 포함했다. 표시용 평면은 원래 크기를 유지한다. 이 수정 후 96×70의 12개 화면, 120,960표본이 libvpx와 독립 FFmpeg 디코더 기준에 일치했다.

참조 슬롯의 대체·골든 복사 순서와 VP8 디코더의 참조 평면 경계는 2026-12-12에 조회한 libvpx v1.15.2의 [참조 갱신](https://raw.githubusercontent.com/webmproject/libvpx/v1.15.2/vp8/decoder/onyxd_if.c) 및 [프레임 복호](https://raw.githubusercontent.com/webmproject/libvpx/v1.15.2/vp8/decoder/decodeframe.c)에서 대조했다.

## P54-03-d4 숨은 참조와 키 구간 변경

`vp8-hidden.webm`은 `testsrc2=s=80x64:r=12:d=3.5`를 libvpx 두 패스로 부호화했다. 옵션은 `-threads:v 1 -g 30 -lag-in-frames 25 -auto-alt-ref 1 -arnr-maxframes 7 -deadline good -cpu-used 1 -b:v 150k -pix_fmt yuv420p`다. FFprobe의 패킷 바이트에서 표시 플래그가 꺼진 두 패킷을 확인했다. 두 디코더의 표시 화면 42장, 322,560표본이 일치했다.

`vp8-resize.webm`은 `testsrc2=s=64x48:r=10:d=0.3`을 `-c:v libvpx -threads:v 1 -g 10 -lag-in-frames 0 -auto-alt-ref 0 -deadline good -cpu-used 1 -b:v 100k`로 부호화했다. 앞선 80×64 스트림에 이은 64×48 키 구간에서 3장, 13,824표본이 일치했다. 두 자료의 독립적인 libvpx·FFmpeg VP8 참조 평면을 압축해 시험 자료에 둔다.

Java 6에서는 숨은 키 프레임을 표시 없이 복원하고 그 참조를 같은 디코더에서 사용했다. 손상된 인터 프레임을 거부한 뒤 원래 패킷을 다시 넣어 새 디코더와 같은 결과가 나오는지 확인했다.

## P54-04-a·b WebM 공급자와 Swing 재생

`WebmVp8Video`는 `V_VP8` 트랙의 키 위치·압축 헤더를 검사하고, 탐색할 때 그 위치부터 참조를 복원한다. 숨은 패킷은 화면을 교체하지 않는다. [Matroska Colour](https://www.matroska.org/technical/elements.html)(2026-12-12 조회)의 행렬·범위·전달 특성을 읽어 BT.601·BT.709 SDR을 변환하고 VP8 키 헤더 배율을 적용한다.

Java 6u45의 Swing 컴포넌트에서 모듈 비활성, `vp8`·`vp8.0,opus` MIME, 미지원 소스의 건너뜀, 양방향 탐색, BT.709 화소 `0x1d3c00` 및 Opus PCM 출력·종료를 확인했다. AV1·VP9의 기존 Swing 사례와 합쳐 26건이 통과했다.

## P54-04-c 전체 Java 6 회귀

VP8 재생을 연결한 커밋 `ff74a149`에서 `mvn -B -o clean verify`를 실행해 0.4.0 전체 빌드를 성공했다. Java 6u45 시험은 엔진 892건, TLS 109건, 브라우저 4,345건, 영상 78건, 데스크톱 71건으로 총 5,495건이 통과했다. 실패와 건너뜀이 없었고 VP8·AV1·VP9 영상과 WebP를 포함했다. 배포 문서의 선택 모듈 활성 절차와 지원 표에 범위와 시험을 반영했다.
