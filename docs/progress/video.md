# P34 선택형 CPU 비디오 재생

## P63-03-c WebM의 레거시 VP9 코덱 문자열 (2026-12-15)

WebM의 `vp9`·`vp9.0`은 Profile 0으로 가정해 `probably`를 반환한다. 필수 숫자 필드가 없는 `vp09`과 지원 프로파일을 명시한 ISO 형식은 기존의 `maybe` 판정을 유지한다. 명시적 Profile 1·3과 HDR은 계속 거부한다. [VP Codec ISO Media File Format Binding](https://www.webmproject.org/vp9/mp4/)

Chromium은 이 레거시 별칭을 WebM에서만 읽고 프로파일 미지정 값을 Profile 0으로 설정하며 `probably`를 유지한다. 2026-12-15에 `tools/webfetch`로 조회했다. [media/base/mime_util_internal.cc](https://raw.githubusercontent.com/chromium/chromium/main/media/base/mime_util_internal.cc) [media/base/video_codec_string_parsers.cc](https://raw.githubusercontent.com/chromium/chromium/main/media/base/video_codec_string_parsers.cc)

## P35-20-d VP9 Profile 2 실제 재생과 배포 (2026-12-12)

선택형 WebM 모듈에서 VP9 Profile 2 10·12비트 SDR을 재생한다. 두 깊이에서 Profile 1 4:4:4 후보를 지나 원래 Profile 2 소스를 골랐다. 재생 후 3.2초로 갔다가 0.95초에 일시정지했을 때 실제 Swing `(22, 25)` 화소를 libvpx 평면에서 계산한 기준 RGB와 대조했다. `mvn -B -o -pl video -am verify -Dtest.filter=org.duckdns.hjow.swingwebpanel.video.`로 비디오 53건을 통과했고 JDK 6 `jar tf`에서 공급자, VP9 복호기 및 양자화 표의 포함을 확인했다.

## P35-20-c2 VP9 Profile 2 인터 화면과 숨은 참조 (2026-12-12)

`vp9-profile2-hidden-*`는 `testsrc2=s=80x64:r=12:d=3.5`를 4:2:0 10·12비트로 만들고 libvpx-vp9 두 패스로 부호화했다. 옵션은 `-profile:v 2 -g 30 -lag-in-frames 25 -auto-alt-ref 1 -arnr-maxframes 7 -deadline good -cpu-used 1 -b:v 150k -frame-parallel 1 -aq-mode 0 -colorspace bt709 -color_range tv`다. 출력마다 `trace_headers`로 숨은 프레임 다섯 개를 확인했다. 64×48의 기존 Profile 2 자료와 함께 절차를 검증했다.

JDK/JRE 6u45에서 키·인터와 숨은 참조가 있는 10·12비트 표시 화면 96개의 YUV 표본 700,416개가 libvpx 출력과 일치했다. 슈퍼프레임의 복합·분수·독립 서브블록 움직임을 시험했고, 기존 Profile 0을 포함한 비디오 52건을 통과했다. `<source>` 선택과 GUI의 자동 검증은 P35-20-d에서 다룬다.

## P35-20-c1 VP9 Profile 2 경계 필터 (2026-12-12)

VP9 v0.7 §8.8에 따라 임계값과 평탄도를 표본 깊이에 맞추고 부호 보정과 최종 범위를 조정한다. `vp9-profile2-filtered-*`는 `testsrc2=s=88x76:r=10:d=0.2`를 4:2:0 10·12비트로 만든 뒤 83×71로 자르고, `-profile:v 2 -g 1 -crf 44 -b:v 0 -lag-in-frames 0`으로 부호화했다. libvpx로 복호한 표본 35,668개가 JRE 6u45 복호기의 키 화면 4개와 일치했다. 경계 필터를 끄면 각 화면의 표본이 달라졌다. 비디오 모듈 51건을 통과했다.

## P35-20-b2b VP9 Profile 2 키 화면 (2026-12-12)

VP9 v0.7 §6.4.26의 분류 6 추가 비트, §8.6·8.7의 역양자화와 가역·비가역 역변환, 깊이별 인트라 경계와 표본 제한을 적용한다. `vp9-profile2-lossless-*`는 `testsrc2=s=56x40:r=10:d=0.2`를 10·12비트로 만들어 51×35로 자르고, 전체 범위와 `-profile:v 2 -lossless 1 -g 1 -lag-in-frames 0`으로 부호화했다. 기존 제한 범위 손실 자료의 두 키 프레임에서는 `trace_headers`의 비트 위치 74~79를 0으로 만들어 경계 필터 없이 비교했다. 각 자료를 libvpx-vp9로 복호한 16비트 리틀 엔디언 평면을 gzip으로 보관한다.

JRE 6u45의 `Vp9PacketTest`에서 실제 무손실·손실 키 화면 8개의 YUV 표본 29,316개가 libvpx 출력과 일치했다. 12비트의 TrueMotion 상한과 화면 가장자리 이웃 기본값도 확인했다. 경계 필터와 참조 예측은 다음 단계에 남아 있다.

## P35-20-a VP9 Profile 2 헤더 (2026-12-12)

VP9 v0.7 §6.2·§7.2의 낮은 비트부터의 프로파일 값과 `ten_or_twelve_bit`, Profile 2 인트라 전용 색 설정을 읽는다. 인터 프레임은 참조의 깊이·색 공간 일치를 확인한다. 이미 있는 화면을 표시할 때는 참조 슬롯의 표시·부호화 크기와 색 구성을 쓴다. 기준 PDF는 Java 6의 webfetch를 Zulu JRE 25에서 실행해 2026-12-11 조회한 자료다(SHA-256 `92a5bc772d11572c2f119680998ee202e249d075469515fe43bbb7feb51b963`). [VP9 규격 v0.7](https://storage.googleapis.com/downloads.webmproject.org/docs/vp9/vp9-bitstream-specification-v0.7-20170222-draft.pdf)

두 자료는 `testsrc2=s=64x48:r=10:d=0.6`에 `yuv420p10le`·`yuv420p12le`를 지정해 각각 libvpx-vp9 `-profile:v 2 -g 3 -crf 26 -b:v 0 -lag-in-frames 0 -deadline good -cpu-used 1 -frame-parallel 1`으로 부호화했다. 둘 다 BT.709 제한 범위며 여섯 패킷에 키 프레임 두 개가 있다. JRE 6u45 집중 시험 47건에서 두 자료의 헤더, 인트라 전용 전체 범위와 참조 재표시, 잘린 헤더·섞인 참조 깊이를 확인했다. 표본 처리 전까지 선택 모듈의 Profile 2 재생은 아직 미지원이다.

## P35-19-b AV1 Main 10비트 재생과 배포 (2026-12-12)

`WebmVideoProvider`가 Main 10비트 `av01`을 인식한다. `WebmSwingTest`에서 HDR로 표시한 후보를 지나 실제 10비트 SDR 소스를 선택했고, 무음 시간축으로 재생한 뒤 일시정지와 0.95초 탐색을 확인했다. 실제 Swing의 물리 화소 `(12, 16)`이 libdav1d 기준의 0.9초 표시 프레임과 일치했다. JRE 6u45에서 영상 시험 44건을 통과했고 JDK 6에서 선택 JAR의 공급자 및 복호 클래스 포함을 확인했다.

## P35-19-a AV1 Main 10비트 SDR 복호 (2026-12-12)

Matroska/WebM AV1 `CodecPrivate`의 `high_bitdepth`를 Main 8·10비트로 해석하고 `twelve_bit`를 거부한다. 복호기는 초기화 OBU와 각 영상 시퀀스의 깊이를 트랙 선언과 대조한다. 영상의 PQ·HLG와 다중 계층 제한은 기존과 같다. 매핑 원문은 `tools/webfetch`와 JRE 25로 2026-12-11 확인했다(ETag `ef55cc9d92b6f83255b385153841f2fe9e24fd1a66e5041887f28314be2adf1a`). [Matroska/WebM AV1 매핑](https://raw.githubusercontent.com/ietf-wg-cellar/matroska-specification/master/codec/av1.md)

`av1-main10.webm`과 `av1-main10-full.webm`은 FFmpeg `testsrc2=s=64x48:r=10`, `yuv420p10le`, libaom `-cpu-used 5 -lag-in-frames 0`으로 만들었다. 제한 범위는 BT.709, 12프레임, `-g 4 -crf 28`이고 전체 범위는 SMPTE 170M 행렬, BT.709 원색, 5프레임, `-g 3 -crf 25`다. `av1_metadata`로 시퀀스 헤더의 SDR 전달 코드 1을 명시했다. 별도 거부 자료에는 PQ 코드 16을 기록했다.

FFmpeg `N-125875-g5d4d3bdc61-20260731`과 libdav1d의 `yuv420p10le` 표본 78,336개가 JRE 6u45 복호 결과와 일치했다. RGB 참조는 libdav1d 출력에 `zscale`의 `chromalin=center:matrix=gbr:range=full:filter=bilinear`를 적용했다. 입력은 각각 `matrixin=709:rangein=limited`, `matrixin=170m:rangein=full`이며 `format=gbrp,format=rgb24`로 저장했다. RGB 채널 156,672개도 정확히 일치했다. 기본 FFmpeg 색차 확대는 다른 정렬을 사용해 경계에서 차이가 컸다. `WebmAv1VideoTest`는 고정 RGB와 두 탐색 방향, 설정 깊이 불일치·12비트 표시·다른 프로파일·PQ 거부를 반복 검증한다. JRE 6u45에서 비디오 모듈 43건과 AVIF 39건이 통과했다.

## P35-05-b까지 고정 소스의 전체 배포 검증 (2026-12-12)

`4e5c941`의 Git 스냅샷에서 `mvn -B -o verify`를 실행했다. JDK/JRE 6u45에서 엔진 892건, TLS 109건, 브라우저 4,032건, 비디오 41건, 데스크톱 64건을 합한 5,138건이 통과했다. 실패와 건너뜀은 없었다. 독립 TLS 서버는 Zulu 25이며 Opus의 RFC 6716·8251 시험 자료를 사용했다. 예제와 데스크톱 실행 JAR 기동도 통과했다. 선택 비디오는 스크립트 설정과 관계없이 가로 WebVTT 자막을 표시한다.

## P35-04-b 스크립트를 끈 문서의 WebVTT 자막 (2026-12-12)

`PageAudio`와 `UnscriptedMedia`는 확정된 문서에서 기본 자막을 골라 같은 오리진·CORS 방식으로 WebVTT를 읽는다. 트랙의 이벤트, cue 시각 처리 및 영상 합성은 스크립트가 켜진 문서와 같은 상태 기계를 사용한다. 페이지가 폐기되면 타이머와 파일 전송을 취소한다.

JRE 6u45에서 `TextLayout`을 사용한 자막이 `fontmanager.dll`에서 JVM을 종료하는 현상을 두 번 재현했다. 본문 그리기와 동일한 Java2D 글리프 매핑을 사용해 충돌 경로를 제거했다. 각 줄에 양방향 문자 군집 순서를 적용하며 문맥에 따른 글리프 모양 변환은 제한적이다. 라틴·히브리어 혼합 자막과 컨트롤 위 배치, 스크립트가 꺼진 상태의 기본 트랙을 `WebmSwingTest`에서 확인했다. 진행 중 HTTP 전송 종료는 시험 서버를 사용하는 브라우저 모듈의 `TextTrackIntegrationTest`에 둔다.

## P35-04-a 영상 위 WebVTT 가로 자막 (2026-12-12)

WebVTT 2026-05-20 CRD §3.3, §7.1–7.2를 참고했다. 2026-12-12에 `tools/webfetch`와 Zulu JRE 25를 사용해 HTTP 200을 확인했다. 서버의 수정 시각은 2026-05-20 14:48:38 UTC다. [WebVTT 그리기](https://www.w3.org/TR/2026/CRD-webvtt1-20260520/#rendering)

`TextTracks`의 활성 상태와 표시 모드를 영상 그림 명령에 전달한다. 가로 자막은 맞춤 배율이 적용된 화면 안에 배치하며 영상의 컨트롤 영역을 피한다. 줄 번호와 백분율 위치, 너비, 시작·가운데·끝 정렬, 연속된 자동 줄의 겹침 처리, 배경과 굵게·기울임·밑줄을 지원한다. 텍스트 트랙의 시각, 모드, 자막 목록과 자막 속성이 바뀌면 문서를 다시 그린다.

JRE 6u45의 `WebmSwingTest` 11건과 브라우저 텍스트 트랙 시험 18건이 통과했다. VP9 영상 위에서 외부 `<track>`의 표시·숨김, 자막 경계를 넘어가는 탐색, 일시정지한 상태에서 작성자가 추가한 자막의 위치·텍스트 수정과 제거를 Swing 화소와 비교했다. 스크립트를 끈 페이지, 세로 자막, WebVTT 영역, 루비 주석, `::cue` 및 사용자 스타일은 후속 범위다.

## P34-04-b 두 코덱의 선택 배포 (2026-12-12)

`4186e5f` 비디오 소스를 포함한 `mvn -B -o verify`가 JRE 6u45에서 통과했다. 엔진 892건, TLS 109건, 브라우저 4,012건, 비디오 37건, 데스크톱 64건이 통과했다. 실패와 건너뜀은 0건이다. 독립 TLS 서버는 Zulu 25를 쓰고 Opus의 RFC 6716·8251 자료를 함께 넣었다. 예제 다섯 개와 데스크톱 JAR 기동도 통과했다. JDK 6의 `jar tf`로 `WebmVideoProvider`와 VP9 복호 클래스가 선택 비디오 JAR에 들어 있는 것을 확인했다. 선택 JAR를 제외한 브라우저는 비디오 미지원 표시를 제공한다.

두 타일 행 시험인 `vp9-tile-rows.webm`은 libvpx로 부호화한 64×128 무손실 키 헤더의 타일 행 수를 2로 설정하고 행마다 64×64 DC 예측과 잔차 스킵을 산술 부호화했다. libvpx의 YUV420p 출력 12,288개 값이 모두 128이었다. JRE 6u45에서 이 행 시험과 실제 두 열의 영상 시험을 각각 확인했다.

P34의 범위는 WebM 안의 단일 계층 AV1 Main 8비트와 VP9 Profile 0의 4:2:0 SDR이며 BT.601·BT.709로 표시한다. VP9의 저장 크기와 표시 크기는 일치해야 한다. AV1·VP9 모두 패킷마다 표시 화면이 최대 하나이고 참조 슬롯은 여덟 개다. 파일은 64 MiB, 패킷은 4 MiB, 영상 패킷은 200,000개, 영상은 4시간, 키 간격은 600패킷, 화면은 2,073,600픽셀 이내로 제한한다. 다른 비트 깊이 또는 HDR, MP4와 여러 영상 계층은 범위 밖이다. 자동 검증은 PCM 전달을 포함한다. 사용자가 선택한 실제 청취는 별도다.

## P34-02-c2-b3-f VP9 비병렬 확률 적응과 음성 재생 (2026-12-12)

`Vp9ProbabilityCounts`가 §8.4·§9.3.4에 따라 실제·암묵 분기를 계수하고 압축 헤더 적용 전 확률과 결합한다. 타일의 관측치는 프레임 문맥 갱신을 알린 비병렬 프레임에서 모은다. 보조 비교에는 2026-12-12에 `tools/webfetch`로 받은 libvpx v1.15.2의 [벡터 관측치](https://raw.githubusercontent.com/webmproject/libvpx/v1.15.2/vp9/common/vp9_entropymv.c), [모드 복호](https://raw.githubusercontent.com/webmproject/libvpx/v1.15.2/vp9/decoder/vp9_decodemv.c), [계수 적응](https://raw.githubusercontent.com/webmproject/libvpx/v1.15.2/vp9/common/vp9_entropy.c) 및 [모드 적응](https://raw.githubusercontent.com/webmproject/libvpx/v1.15.2/vp9/common/vp9_entropymode.c)을 사용했다.

`vp9-adaptive.webm`은 `testsrc2=s=96x72:r=12:d=1.5`를 libvpx-vp9의 `-g 10 -crf 34 -b:v 0 -lag-in-frames 0 -deadline good -cpu-used 1 -frame-parallel 0 -aq-mode 0`으로 부호화했다. JRE 6u45 시험에서 libvpx의 18개 키·인터 화면과 186,624개 YUV 표본이 동일했다. 슈퍼프레임 시험은 복합 및 서로 다른 서브블록 벡터가 실제 선택된다는 점도 확인한다. 손상된 인터 산술 마커를 거부했고 새 키 구간을 정상 복호했다. `vp9-seek-opus.webm`은 `vp9-seek.webm`의 영상에 48 kHz 420 Hz Opus 합성음을 담았다. JRE 6u45의 비디오 모듈 시험 37건에서 공유 시간축 종료와 PCM 전달 및 출력 닫힘을 확인했다.

## P34-02-c2-b3-e VP9 세그먼트 맵과 양자화·필터 (2026-12-12)

`Vp9Segments`는 §6.2.11의 세그먼트 특성과 맵 갱신 헤더를 읽는다. `Vp9VideoTile`은 §6.4.7·§6.4.12의 맵 갱신·시간 예측을 수행한다. 해독된 세그먼트의 양자화·필터 강도 및 명시적 참조·스킵은 한 블록을 복호할 때 적용한다. `vp9-segments-1`과 `vp9-segments-3`은 `testsrc2=s=96x74:r=10:d=1.0`에 각각 libvpx-vp9의 `-aq-mode 1`과 `-aq-mode 3`을 사용했다. 공통 인수는 `-g 6 -crf 38 -b:v 100k -lag-in-frames 0 -deadline good -cpu-used 1 -frame-parallel 1`이다. JRE 6u45의 VP9 시험 26건에서 두 스트림의 맵 재사용·시간 예측 및 libvpx의 20화면·213,120표본을 확인했다.

## P34-02-c2-b3-d VP9 타일 경계 및 다중 타일 복원 (2026-12-12)

`Vp9VideoTile`이 §6.4의 타일 오프셋을 이용해 산술 구간과 상·좌 문맥을 분리한다. 인트라 예측과 움직임 후보는 왼쪽 타일 경계를 따른다. `vp9-multitile.webm`은 `testsrc2=s=528x258:r=8:d=0.5`를 libvpx-vp9의 `-g 4 -crf 32 -b:v 0 -lag-in-frames 0 -tile-columns 1 -tile-rows 1 -threads 4 -deadline good -cpu-used 1 -frame-parallel 1 -aq-mode 0`로 부호화했다. 이 입력의 실제 헤더에 타일 행 하나와 열 두 개가 있다. JRE 6u45에서 네 프레임의 817,344개 복원 표본이 libvpx-vp9 YUV420p 출력과 일치했고 초과 타일 길이도 거부했다.

## P34-03-b3 VP9 인터·슈퍼프레임 재생과 탐색 (2026-12-12)

`Vp9VideoFrames`가 참조 화면·확률·움직임 문맥을 프레임 사이에 유지하며 `WebmVp9Video`가 탐색 시 해당 키 패킷부터 다시 복호한다. 숨은 프레임은 슬롯을 갱신하고 기존 참조 표시 패킷은 지정한 슬롯을 사용한다. 두 테스트 클립의 72개 표시 화면과 YUV 표본 460,800개를 libvpx-vp9의 출력과 대조했다. `vp9-hidden.webm`은 `testsrc2=s=80x64:r=12:d=3.5`를 libvpx-vp9 두 패스로 부호화했다. 인코더 옵션은 `-g 32 -lag-in-frames 25 -auto-alt-ref 1 -arnr-maxframes 7 -deadline good -cpu-used 1 -b:v 150k -frame-parallel 1 -aq-mode 0 -colorspace bt709`다. `trace_headers`에서 숨은 프레임 다섯 개를 확인했다. `vp9-seek.yuv.gz`와 `vp9-hidden.yuv.gz`에 libvpx-vp9의 YUV420p 출력을 보관한다.

`mvn -B -o -pl video -am verify -Dtest.filter=org.duckdns.hjow.swingwebpanel.video.`의 JRE 6u45 비디오 모듈 32건이 통과했다. 숨은 참조가 있는 영상에서 다른 키 구간으로 순방향·역방향 탐색한 뒤 Swing에 화면을 표시했다. VP9 Profile 2 후보 다음 AV1을 선택하는 동작과 기존 참조 표시 후 다음 프레임의 표본을 검증했다.

## P34-02-c2-c3-b1 및 P34-02-c3-d2-a VP9 인터 타일과 참조 화면 복원 (2026-12-12)

`Vp9MotionCandidates`에서 §6.5의 현재 이웃·이전 화면 움직임 벡터를 읽는다. `Vp9VideoTile`은 모드의 참조 벡터와 예측을 부호화 순서로 선택하며 `Vp9Picture`와 `Vp9LoopFilter`가 인터 잔차·경계 필터를 적용한다. `vp9-seek.webm`은 두 키 프레임과 병렬 확률 문맥을 사용하며 `vp9-seek.yuv`는 FFmpeg의 libvpx-vp9 디코더를 지정해 표시 시각 그대로 얻은 8비트 4:2:0 출력이다. JRE 6u45에서 30프레임의 138,240표본이 일치했다. 탐색 상태와 실제 슈퍼프레임은 후속 시험에서 다룬다.

## P34-02-c2-b3-c VP9 인터 블록 참조와 모드 문맥 (2026-12-11)

`Vp9BlockMode`는 기존 인트라 정보를 공통 블록 정보로 확장했다. `Vp9InterReferences`는 §6.4.17·§9.3.2의 단일·복합 참조를 이웃 블록의 관계와 현재 헤더의 부호 편향에 따라 해독한다. JRE 6u45에서 위·왼쪽 이웃이 없거나 인트라·단일·복합 참조인 경우의 문맥, 부호 편향에 따른 복합 참조의 순서 및 인터 모드와 보간 트리 분기를 확인했다. 집중 VP9 시험 20건이 통과했다.

## P34-02-c3-d1 VP9 참조 평면 부분 화소 보간 (2026-12-11)

`Vp9InterPredictor`는 §8.5.2.2–8.5.2.4의 참조 배율과 시작 좌표, 범위를 벗어난 참조 표본의 반복, 두 축의 8탭 보간 및 두 참조의 평균을 계산한다. `tools/vp9probgen`은 §8.5.2.4의 위상별 필터 계수를 추출한 후 각 위상의 탭 가중치 합이 128인지 확인한다. JRE 6u45의 VP9 시험 19건에는 6×5 평면에서 네 필터를 거친 표본의 독립 합산 결과, 정수 복사, 경계 반복, 색차 참조 배율, 범위 오류 및 평균이 포함된다. 실제 인터 타일에 이 경로를 연결하는 작업은 P34-02-c3-d2에 남아 있다.

## P34-02-c2-c3-a VP9 움직임 벡터 차이와 인터 헤더 (2026-12-11)

`Vp9MotionVector`가 §6.4.19–6.4.20과 §9.3의 행·열 움직임 벡터 차이를 읽는다. 정밀도는 프레임 플래그와 예측 벡터 크기를 함께 사용하고 §7.4.13의 결과 범위를 검증한다. 고정 산술 부호는 §10.5의 기본 확률로 만들었다. JRE 6u45의 VP9 시험 18건에 부호·정밀도·등급·범위 사례를 포함했다. `vp9-seek.webm`의 첫 인터 패킷에 대한 FFmpeg `trace_headers` 출력으로 참조 슬롯 0·1·2, 동일한 부호 편향, 일반 8탭 필터, 문맥 갱신과 병렬 모드 플래그를 대조했다. 실제 인터 타일의 후보 목록 및 픽셀 연결은 남아 있다.

## P34-02-c3-c 및 P34-03-b2 VP9 인트라 루프 필터와 재생 (2026-12-11)

`Vp9IntraLoopFilter`는 §8.8의 블록·변환 경계, 밝기 변화 임계값 및 4·8·16 표본 범위의 필터를 적용한다. 필터 적용은 타일 전체 복원 뒤와 색 변환 전이다. `vp9-seek.webm`의 원본 키 프레임 두 개를 정상 libvpx로 복호한 YUV420p가 `vp9-intra-filtered.yuv`에 있다. 필터를 끈 이전 출력과 표본이 달라지는 것을 확인했다. `vp9-filter-odd-grid.webm`은 `testsrc2=s=82x70:r=8:d=0.25`를 libvpx-vp9의 `-g 1 -crf 46 -b:v 0 -deadline good -cpu-used 0 -lag-in-frames 0 -color_range tv -colorspace bt709`로 생성했다. 두 프레임의 8×8 격자는 11×9로 가로·세로 슈퍼블록 경계와 부분 색차 블록을 포함한다.

`mvn -B -o -pl video -am verify -Dtest.filter=org.duckdns.hjow.swingwebpanel.video.`의 JRE 6u45 비디오 회귀 25건을 통과했다. 두 입력의 필터 적용 결과 26,436표본이 libvpx-vp9와 정확히 일치했다. 브라우저에서 82×70 손실 영상의 두 번째 키 프레임으로 탐색해 표시했다. 미지원 인터 코딩을 포함한 WebM은 후보 선택에서 넘긴다.

## P34-02-c3-b VP9 손실 인트라 역변환 (2026-12-11)

`Vp9IntraFrame`은 `Vp9Quantizers`와 `Vp9InverseTransform`을 사용해 §8.6–8.7의 Profile 0 손실 인트라 표본을 복원한다. 규격의 8비트 DC·AC 양자화 표는 Java 6의 `vp9probgen`으로 추출했다. 복원 경로는 4·8·16·32점 역 DCT와 4·8·16점 역 ADST, 무손실 4점 WHT를 적용한다. 프레임 오른쪽·아래쪽의 부분 슈퍼블록도 변환 영역을 할당한다.

`vp9-unfiltered-keys.webm`은 `vp9-seek.webm`의 키 패킷 두 개를 골라 그 비압축 헤더의 6비트 루프 필터 강도만 0으로 바꾸고 WebM으로 다시 담은 입력이다. libvpx-vp9의 YUV420p 출력은 `ffmpeg -c:v libvpx-vp9 -i vp9-unfiltered-keys.webm -fps_mode passthrough -pix_fmt yuv420p -f rawvideo vp9-unfiltered-keys.yuv`로 만들었다. JRE 6u45 집중 시험 15건에서 손실 출력 9,216표본과 기존 무손실 4,608표본이 각각 일치했다. 루프 필터 구현이 끝날 때까지 손실 프레임의 복원은 시험에서 확인한다.

## P34-03-b1 VP9 무손실 키 프레임 WebM의 Swing 재생 (2026-12-11)

비디오 공급자는 첫 지원 WebM 영상 트랙에서 AV1 또는 VP9를 선택한다. VP9는 전체 패킷 헤더를 먼저 확인하고 단일 타일의 무손실 독립 키 프레임만 받은 후 재생한다. 행렬은 BT.601과 BT.709를 사용하고 색차는 4:2:0 표본 위치에 맞춰 확대한다. 손실·인터·세그먼트·참조 화면 표시·루프 필터·슈퍼프레임은 이 재생 범위에 들어 있지 않다. VP9 코덱 문자열로 무손실 부호화를 판정할 수 없어 `canPlayType()`는 `maybe`다.

`mvn -B -o -pl video -am verify -Dtest.filter=org.duckdns.hjow.swingwebpanel.video.`에서 JRE 6u45의 별도 비디오 JAR로 22건을 검증했다. VP9의 스크립트 탐색, 일반 Swing 그리기, 미지원 손실 VP9를 건너뛴 AV1 대체, 프로파일 2 거부가 포함되었다. P34-04의 전체 VP9 완료는 손실·인터 스펙 지원과 독립 참조 검증을 포함한다.

## P34-02-c3-a VP9 무손실 인트라 픽셀 및 P34-04-a AV1 배포 (2026-12-11)

`Vp9IntraTile`이 단일 타일 인트라 프레임의 슈퍼블록과 세 색면 변환을 엔트로피 패딩까지 읽는다. `Vp9IntraPredictor`와 `Vp9LosslessFrame`은 이웃 표본의 예측과 4×4 역 Walsh-Hadamard 변환으로 8비트 4:2:0 무손실 표본을 생성한다. 세그먼트 및 루프 필터를 끈 프레임을 대상으로 했다. `testsrc2=s=48x32:r=4:d=0.5`를 libvpx-vp9의 `-lossless 1 -g 1`로 부호화하고 libvpx로 읽은 YUV420p 원본과 비교했다. JRE 6u45 집중 시험 13건에서 두 프레임의 4,608표본이 일치했다. 기존 손실 키 프레임 두 개는 계수 구문까지 읽었으며 잘린 타일도 거부했다.

JDK/JRE 6u45에서 `mvn -B -o verify`를 실행했다. 브라우저·엔진·TLS·데스크톱은 Web Audio 시험을 보정한 `8fa90d8` 소스이며, 비디오 단계는 완료 전 합쳐진 `7fca971`의 계수 주사를 포함했다. 독립 TLS 서버는 Zulu 25로 실행했고 RFC 6716·8251 원본 벡터를 지정했다. 엔진 892건, TLS 109건, 브라우저 4,012건, 비디오 19건, 데스크톱 64건이 통과했고 실패와 건너뜀은 0건이다. 예제와 데스크톱 실행 JAR도 통과했다. JDK 6 `jar tf`에서 선택 공급자는 비디오 JAR에 들어 있으며 브라우저 JAR에는 없음을 확인했다. 이후 추가한 VP9 인트라 복원은 위 집중 시험에서 별도로 검증했다.

## P34-02-c2-c2-a VP9 변환 블록의 계수 주사 (2026-12-11)

`Vp9TransformCoefficients`는 §6.4.24–6.4.25의 주사·대역, §9.3.2의 이웃 에너지를 반영해 양자화 계수와 블록 종료 위치를 반환한다. `vp9probgen`에서 §10.1의 기본·행·열 순열을 추출한다. 32×32 변환과 색차에는 기본 주사를 사용한다.

JRE 6u45 VP9 시험 11건을 통과했다. 합성 비트열에서 0 다음의 0이 아닌 계수, 4×4 행과 열 주사의 저장 위치, 8×8 색차 기본 주사와 32×32 주사 범위를 검증했다. 계수를 실제 타일의 변환 순회와 역변환에 연결하는 작업은 남아 있다.

## P34-02-c2-c1 VP9 변환 계수 토큰 (2026-12-11)

`Vp9CoefficientToken`이 §6.4.24·§6.4.26·§9.3의 계수 토큰에서 블록 종료, 0, 부호 있는 크기와 문맥 에너지 분류를 읽는다. §10.3의 파레토 확률을 `vp9probgen`으로 추출해 계수 트리에서 사용한다. JDK/JRE 6u45에서 VP9 시험 10건을 통과했다. 검증에는 이전 계수가 0일 때 종료 분기를 생략하는 입력과 크기 분류의 추가 비트가 포함된다. 변환 주사 순서, 계수의 주변 문맥과 타일 잔차는 P34-02-c2-c2에서 연결한다.

## P34-02-c2-b3-b VP9 인트라 블록의 스킵과 모드 구문 (2026-12-11)

`Vp9IntraBlockMode`가 세그먼트 기능이 꺼진 인트라 프레임에서 §6.4.6–6.4.10의 스킵·변환 크기·휘도 및 색차 모드를 읽는다. 상·좌 이웃의 스킵, 변환 크기와 하위 예측 모드를 읽기 문맥에 반영한다. 작은 직사각형과 정사각형 서브블록에서 모드를 배치하고 마지막 휘도 모드로 색차 확률을 선택한다.

JRE 6u45에서 VP9 시험 9건이 통과했다. 합성 비트열로 스킵, 직사각형의 변환 크기 제한, 이웃이 있는 변환 크기 선택, 4×8 서브블록과 색차 모드를 확인했다. 실제 VP9 픽셀을 지원 범위에 추가하려면 세그먼트·인터 모드·계수 및 참조 복원을 더 검증해야 한다.

## P34-02-c2-b3-a VP9 타일 분할 순회 (2026-12-11)

`Vp9TilePartitions`가 §6.4.2–6.4.4와 §9.3.2에 맞춰 타일의 64×64 루트부터 분할을 깊이 우선으로 순회한다. 프레임 끝을 넘는 자식은 건너뛰고 각 블록을 읽은 뒤 상·좌의 분할 마스크를 갱신한다. 잎을 받을 때 동일한 산술 스트림에서 모드와 잔차를 읽을 수 있다.

JDK/JRE 6u45에서 `Vp9PacketTest` 8건을 통과했다. 72×72 합성 타일에서 중앙·오른쪽·아래쪽·모서리 블록의 위치와 크기, 분할 사이에 모드를 읽는 순서를 확인했다. 실제 VP9 영상의 잔차와 참조를 복원하는 작업은 남아 있다.

## P34-04-a 배포 회귀의 Web Audio 장치 준비 (2026-12-11)

첫 `mvn -B -o verify`에서 엔진 892건, TLS 104건, 브라우저 3,997건이 통과했다. TLS의 독립 서버 시험 5건과 브라우저의 Opus 원본 시험 12건은 환경 변수를 지정하지 않아 건너뛰었다. Web Audio 세 시험에서 진행 시각이 정해진 시간에 도달하지 못해 나머지 Maven 단계가 시작되지 않았다.

비디오 변경 전 `ef18a48` 배포 JAR의 집중 실행에서도 두 페이지 수명 시험 및 기본 출력의 Web Audio 시험이 실패했다. JRE 6u45 스레드 추적에서 Java Sound의 `SourceDataLine.start()` 호출이 300ms 뒤까지 남아 있다가 이후 재생이 진행되는 것을 관찰했다. 수정한 시험은 같은 재생 시각과 스레드 종료를 기다린다. 스레드 전체 수는 이전 시험의 비동기 종료에 영향을 받으므로 새 스레드의 실제 식별자로 소유와 종료를 대조한다. JRE 6u45에서 집중 시험 25건에 실패가 없었다.

## P34-02-c2-b2 VP9 타일 분할·인트라 예측 모드 구문 (2026-12-11)

`Vp9TileSyntax`는 VP9 §9.3의 네 가지 분할 및 인트라 휘도·색차 트리 분기를 읽는다. 프레임 오른쪽과 아래쪽에서는 가능한 분기로만 제한한다. 키 프레임은 고정 분할·휘도 확률을 사용한다. 인터 프레임은 해당 프레임 문맥의 분할 확률과 인트라 블록의 휘도 확률을 사용한다.

JDK/JRE 6u45에서 `Vp9PacketTest` 7건을 통과했다. 고정 산술 부호에서 중앙과 끝의 분할 선택 및 DC·TrueMotion 예측 모드를 확인했다. 실제 타일의 연속 블록과 상·좌 문맥은 P34-02-c2-b3에서 연결한다.

## P34-02-c2-b1 VP9 기본 확률 표 (2026-12-11)

`tools/vp9probgen`으로 VP9 v0.7 §10.4–10.5의 확률 표를 재현 가능하게 추출했다. 압축 헤더 순서에 맞는 1,805개 확률과 키 프레임·색차 표를 합친 2,933바이트를 모듈 리소스로 배치했다. 압축 헤더에 쓰지 않는 계수 문맥은 제거했다. JDK 6으로 생성한 자료의 원본 판본과 해시는 [도구 지침](../../tools/vp9probgen/AGENTS.md)에 있다.

JRE 6u45의 `Vp9PacketTest` 6건을 통과했다. 규격 값과 비교한 그룹 경계, 초기 문맥 사본, libvpx의 압축 헤더 30개에 대한 실제 기본 확률 갱신을 확인했다. 타일 복호와 프레임 사이 문맥 적응 검증은 남아 있다.

## P34-02-c2-a VP9 Boolean 복호와 압축 헤더 (2026-12-11)

`Vp9BoolDecoder`와 `Vp9CompressedHeader`가 VP9 v0.7 §6.3·§9.2의 산술 복호 및 압축 헤더 구문을 처리한다. 지정한 확률 문맥의 복사본에 변환 크기, 계수, 스킵, 인터·참조·보간 모드, 휘도 모드, 분할 및 움직임 벡터 확률 갱신을 적용한다. 파티션이 범위를 넘거나 마커·패딩이 잘못된 경우에는 오류로 처리한다.

JDK 6u45의 `javac -encoding UTF-8 -source 1.6 -target 1.6`과 JRE 6u45에서 `Vp9PacketTest` 5건을 확인했다. libvpx의 키·인터 WebM 압축 헤더 30개를 고정 초기 확률로 읽어 파티션 종료와 갱신 적용을 검증했다. 차분 확률 역매핑, 잘린 파티션, 마커 변경과 원본 문맥 보존을 확인했다. 이 검증은 파티션 구문 범위다. 기본 확률 및 프레임 문맥·타일 적응과 화면 복원은 후속 항목에서 확인한다.

## P34-02-c1 VP9 프레임 경계와 비압축 헤더 (2026-12-11)

`Vp9Packet`, `Vp9Bits`, `Vp9FrameHeader`가 VP9 v0.7 §6.1–6.2 및 부속서 B의 패킷, 비압축 헤더, 압축 파티션 경계와 타일을 읽는다. Profile 0의 키·인터·기존 화면 표시 분기에서 부호화 크기를 얻으며, 갱신 마스크를 사용해 수락한 프레임의 참조 크기만 적용한다. 참조 구현의 비교에는 2026-12-11에 `tools/webfetch`로 받은 [libvpx v1.15.2의 프레임 디코더](https://raw.githubusercontent.com/webmproject/libvpx/v1.15.2/vp9/decoder/vp9_decodeframe.c)를 참고했다.

`vp9-seek.webm`은 FFmpeg의 `testsrc2=s=64x48:r=12:d=2.5`를 libvpx-vp9 Profile 0, `-g 15 -crf 29 -b:v 0`로 인코딩했다. `Vp9PacketTest` 3건에서 패킷 30개와 키 프레임 2개, 두 번째 키에서의 새 참조 표, 기존 화면 표시, 합성 슈퍼프레임과 손상 경계를 확인했다. JRE 6u45 명령은 `mvn -B -o -pl video -am test -Dtest.filter=Vp9`이다. 위 시험은 비압축 헤더 단계의 검증이며 VP9 화면 복원은 P34-02-c2·c3에서 진행한다.

## P34-03-a 선택 모듈의 AV1 WebM 브라우저 연동 (2026-12-11)

`SwingWebPanel.setVideoModuleEnabled(true)`에 별도 JAR의 WebM 공급자를 연결했다. 선택한 공급자는 한 리소스 로드 동안 유지된다. 기존 HTML 미디어 상태 기계가 후보 선택과 재생·정지·탐색을 담당한다. 작업 스레드에서 복호한 화면은 문서 큐를 통해 다시 그리며, UI 스레드는 그림의 읽기 전용 참조를 받는다. 영상과 함께 들어 있는 첫 Opus·Vorbis 음성 트랙을 기존 WebM 오디오 복호기로 열고, 오디오 출력의 현재 위치와 WebM 시각에 따라 영상을 표시한다. 무음 영상은 장치 없이 단조 시계를 쓴다. 앞뒤 비어 있는 오디오 구간은 무음으로 처리한다.

JRE 6u45에서 `swingwebpanel-video.jar`와 `swingwebpanel.jar`를 클래스패스에 둔 `WebmSwingTest` 5건이 통과했다. 모듈 기본 비활성, 일시정지 상태 탐색과 화면, 음성 없는 영상의 재생·일시정지, Opus PCM과 출력 닫힘, 스크립트 없는 직접 WebM URL, 읽을 수 없는 VP9 후보 다음의 AV1 선택을 확인했다. 브라우저 합본 JAR만 둔 `MediaElementsTest`·`ImagePaintTest` 32건도 통과했다. 오디오 장치는 시험용 출력으로 대체했다. [배포 사용법](../../video/README.md)

## P34-02-b AV1 WebM CPU 복호와 탐색 (2026-12-11)

`video` Maven 모듈의 `WebmAv1Video`는 트랙 패킷의 WebM 표시 시각과 키 플래그부터 색인한다. 새 참조 사슬이 필요하면 가장 가까운 이전 키 프레임부터 복호한다. 숨은 프레임은 동일한 디코더의 참조 상태를 갱신한다. 브라우저의 `Av1VideoFrames`와 `AvifColor`를 통해 비디오 시간 단위를 복호하고 화면만 sRGB로 변환한다.

현재 범위는 단일 계층 AV1 Main 8비트 SDR WebM이다. 입력 크기 64 MiB, WebM 영상 패킷 200,000개, 개별 패킷 4 MiB, 블록당 AV1 프레임 헤더 8개, 임의 접근 지점 사이 600 패킷, 2,073,600 픽셀/화면, 영상 시간축 4시간으로 제한한다. 탐색 비용의 상한은 패킷·프레임·픽셀 수로 정하며 실시간 복호 속도는 플랫폼에 따라 다르다. 한 시각에 출력 화면 하나를 지원하며 비단조 표시 시각, 영상 레이싱, 콘텐츠 인코딩 트랙은 지원하지 않는다.

시험 자료는 FFmpeg `N-125875-g5d4d3bdc61-20260731`에서 64×48로 만든 합성 영상이다. `av1-seek`은 libaom의 10 fps, `-g 5 -lag-in-frames 0 -crf 25`, BT.709 제한 범위 및 합성 Opus 음성이다. `av1-hidden`은 16 fps, `-g 32 -lag-in-frames 25 -crf 32`, SMPTE 170M 행렬의 전체 범위이며 `trace_headers`에서 숨은 프레임 22개를 확인했다. 각 WebM을 libdav1d로 해독한 RGB를 gzip으로 고정했다. 비교 허용치는 RGB 색 변환의 보간과 반올림 차이를 포함해 채널당 4다.

`mvn -B -o -pl video -am test -Dtest.filter=Webm`에서 JRE 6u45 WebM 17건과 모듈 3건이 통과했다. 두 클립에서 프레임 65개와 여러 방향의 탐색 결과를 각각 비교했다. 손상 AV1 OBU는 오류를 반환하고 이후 온전한 키 프레임에서 다시 출력한다. 선택 JAR의 브라우저 연결 및 VP9 복호는 후속 작업이다.

## P34-02-a WebM 영상 패킷 색인 (2026-12-11)

`WebmFile.parseVideoSource`는 기존 EBML 판독기로 영상 트랙의 블록과 타임스탬프를 색인한다. 패킷의 오프셋과 크기를 보관하고 SimpleBlock 키 플래그와 BlockGroup의 ReferenceBlock을 구분한다. 블록에 길이가 없으면 트랙의 DefaultDuration을 반환한다. 오디오 전용 입구는 기존 레이싱과 잘린 꼬리 처리 정책을 사용한다. 영상 입구는 완전한 WebM 리소스를 기준으로 잘린 요소와 시각 오버플로를 거부하고 트랙 수와 패킷 수를 제한한다. 영상 레이싱은 미지원으로 보고한다.

`mvn -B -o -pl browser -am test -Dtest.filter=Webm`에서 JRE 6u45 WebM 시험 17건이 통과했다. `WebmVideoIndexTest`에서 혼합 트랙, 음수 상대 시각, 다른 TimecodeScale, 두 키 플래그 방식, 알려지지 않은 요소 길이, 패킷 제한과 손상 입력을 확인했다. 두 Java 파일의 sourcecheck 결과는 위반 0건이다. 다음은 P34-02-b AV1 복호 모듈이다.

## P34-01 규격과 검증 범위 (2026-12-11)

| 영역 | 판본과 원본 | 적용 |
| --- | --- | --- |
| AV1 | [AOMedia AV1 v1.0.0 Errata 1](https://aomediacodec.github.io/av1-spec/av1-spec.pdf) | §5 구문, §6 의미, §7 복호 |
| VP9 | [WebM Project VP9 v0.7, 2017-02-22](https://storage.googleapis.com/downloads.webmproject.org/docs/vp9/vp9-bitstream-specification-v0.7-20170222-draft.pdf) | §5–§8 프레임 구문과 복호, 슈퍼프레임 |
| 컨테이너 | [WebM Container Guidelines](https://www.webmproject.org/docs/container/), [Matroska Codec Mapping 초안 21](https://www.ietf.org/archive/id/draft-ietf-cellar-codec-21.txt) §3.3.1·§3.3.29 | `V_AV1`, `V_VP9`, 각 블록의 표시 시각과 키 프레임 표시, AV1 초기화 레코드 |

위 자료는 2026-12-11에 `tools/webfetch`와 Zulu JRE 25로 조회했다. 각각 HTTP 200을 확인했고, AV1 PDF의 SHA-256은 `ec44e9fc42c4e5851faa879a1818dcb9014d834bbdd9420ccca7dcea05a3abe9`, VP9 PDF는 `92a5bc772d11572c2f119680998ee202e249d075469515fe43bbb7feb51b963`이다. WebM 문서의 서버 수정 시각은 2026-05-08 17:48:00 UTC다. 초안과 실제 컨테이너의 AV1 CodecPrivate 형식 비교에는 [WebM의 AV1 매핑](https://raw.githubusercontent.com/ietf-wg-cellar/matroska-specification/master/codec/av1.md)도 조회했다(ETag `ef55cc9d92b6f83255b385153841f2fe9e24fd1a66e5041887f28314be2adf1a`).

첫 대상은 `video/webm`과 코덱 문자열 `av01`·`vp9`·`vp09`다. AV1 Main 8비트와 VP9 Profile 0의 Y′CbCr 4:2:0 SDR을 기준으로 잡고, BT.601과 BT.709 영상의 제한·전체 범위 색 변환을 검증한다. 함께 제공되는 오디오는 기존 WebM의 Opus·Vorbis 경로를 이용한다. 10·12비트·HDR·알파 및 MP4 영상의 재생 지원은 별도 검증이 필요하다.

`Av1Decoder`는 시간 단위별 프레임 복호, 보이지 않는 프레임, 8개 참조 슬롯과 표시 프레임 재사용을 이미 처리한다. [AVIF 검증](media-matrix.md#103-검증-libdav1d-와의-비트-단위-비교)의 독립 기준은 39개 시퀀스 321프레임이다. 이를 비디오 어댑터에서 재사용하고 WebM 시간 단위의 압축 버퍼와 타임스탬프는 컨테이너에서 공급한다. `WebmFile`은 EBML, 트랙, 클러스터와 레이싱을 읽지만 오디오 트랙만 인덱싱한다. 같은 판독기에서 비디오 메타데이터, 타임스탬프, 임의 접근 플래그를 읽는다. VP9의 엔트로피 해독과 예측·복원은 AV1 구문과 달라 별도 구현한다.

직접 생성한 짧은 WebM에 움직이는 픽셀, 여러 키 프레임과 키에 의존하는 프레임, 영상·오디오 동시 트랙을 넣는다. 참조 프레임은 libdav1d(AV1)와 libvpx(VP9)로 평면을 디코딩해 프레임별 체크섬을 구하고, ffprobe로 블록 시각을 별도 확인한다. 조사 환경의 FFmpeg `N-125875-g5d4d3bdc61-20260731`에서 참조 인코더·디코더가 있음을 확인했다. 참조 프로그램은 개발 환경의 기준 자료 생성에만 쓰며, 제품과 JRE 6 회귀는 Java와 고정 시험 데이터로 실행한다. 손상 검증은 잘린 블록·OBU·슈퍼프레임, 잘못된 시각과 참조 슬롯, 압축·해상도 한도 초과를 포함한다.
