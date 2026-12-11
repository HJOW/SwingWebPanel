# P34 선택형 CPU 비디오 재생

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
