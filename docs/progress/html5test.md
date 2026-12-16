# P63 HTML5test 대조

[HTML5test](https://html5test.co/)는 브라우저가 HTML5와 관련 규격의 기능을 얼마나 지원하는지 점수로 보여 주는 사이트다. 2026-12-14 사용자 요구: 브라우저 컴포넌트와 데스크톱 앱으로 이 사이트를 열었을 때, 사용자가 명시적으로 지원하지 않는다고 적은 기능과 Java의 한계로 구현할 수 없는 기능을 제외한 모든 항목이 지원으로 표시되어야 한다. 이 문서는 사이트가 지원하지 않는다고 표시한 항목의 진위를 확인한 결과다. 후속 작업은 `AGENTS.md`의 P63에 있다.

## DNS 조회와 연결 힌트 (2026-12-15)

JRE 6u45의 컴포넌트와 데스크톱 기본 구성 모두 442/588이다. `resource.dns-prefetch`와 `resource.preconnect` 두 항목이 모두 Yes다. 루프백 시험에서 HTTP 요청을 보내기 전에 TCP가 연결됐고 첫 요청에 같은 소켓이 쓰였다. 결과는 `build/p63-07-f-html5test/report.tsv` 및 `build/p63-07-f-html5test-desktop/report.tsv`에 저장했다.

## Web Components 및 AAC 재검사 (2026-12-15)

JRE 6u45에서 컴포넌트 기본과 데스크톱 기본 모두 440/588이다. `components.custom`, `components.shadowdom`, `components.template`는 두 구성에서 모두 Yes다. `audio.codecs.aac`, `audio.codecs.m4a.aac`, `audio.codecs.mp4.aac`는 사용자 결정대로 두 구성에서 모두 No다. 결과는 `build/p63-06-html5test-{component,desktop}/report.tsv`에 저장했다.

## P63-07-b~e 재개 검증 (2026-12-15)

재개 후 JRE 6u45에서 전용 시험 33건이 모두 통과했다. 실제 Swing 창에서 Pointer Lock의 뷰포트 중앙 복귀와 Esc, 기본 Notifications 창의 Open과 스크립트 닫기를 확인했다. HTML5test의 `input.pointerLock`, `output.notifications`, `communication.beacon`, `streams.writeable`은 컴포넌트와 데스크톱이 모두 Yes(432/588)다. 최초 중지 시점의 확인 내용은 아래에 남긴다.

| 항목 | 현재 구현 | 검증 | 미해결 |
| --- | --- | --- | --- |
| P63-07-b Pointer Lock | `Element.requestPointerLock()`, `Document.exitPointerLock()`·`pointerLockElement`, `pointerlockchange/error`, `MouseEvent.movementX/Y`, 요소 제거·페이지 종료, 호스트 `isPointerLocked()`, Esc 닫기, Robot 재중심·투명 커서와 Robot 불가 시 논리적 잠금 | JDK 6u45 집중 `PointerLockIntegrationTest` 3/3 통과. 같은 Maven 실행에서 제품 소스와 시험 소스가 Java 6으로 컴파일됨 | 보이는 실제 Swing 창에서 Robot의 화면 재중심·커서 숨김·가장자리 이동은 미확인. Java 6 공개 API에 OS 전체 포인터 독점과 원시 이동량이 없어 `unadjustedMovement`는 형식만 받고 효과는 없음 |
| P63-07-c Notifications | 기본 거부 호스트 권한, `setNotificationsEnabled`·속성 통지, `Notification.permission/requestPermission/maxActions`, 생성자·옵션·구조화 복제 `data`·close, show/click/close/error, Swing 비모달 대화상자·`NotificationRequest` 확장점, 이동·폐기 정리 | JDK 6u45에서 권한 분리·탐색·늦은 클릭 수명 시험 1건 통과. 제품과 시험 컴파일 통과 | `testPermissionEventsAndData`에서 호스트가 `shown()`을 보냈어도 `onshow`가 제목 로그에 도착하지 않는 결함 1건. 작업 중지 시 수동 진단도 끝내지 않음. 실제 Swing 알림 창 미확인 |
| P63-07-d sendBeacon | Window 전용 `navigator.sendBeacon`, 64 KiB BodyInit 제한, HTTP/HTTPS만 허용, POST/no-cors/include/no-store/keepalive, 공통 UA·헤더·쿠키·SSL·CSP/CORS·리디렉션 경로, 페이지 리소스 취소와 Web API 취소에서 keepalive 제외 | 제품 코드가 Pointer Lock 집중 Maven에서 Java 6으로 컴파일됨 | 새 `BeaconIntegrationTest` 미실행. 페이지 이탈 뒤 서버 수신, CSP, CORS, 64 KiB 경계, 브라우저 사이트 재확인 없음 |
| P63-07-e Streams | `WritableStream`, `TransformStream`, `pipeTo/pipeThrough`, `TextEncoderStream/TextDecoderStream`, Fetch의 `duplex: "half"` 업로드 스트림 | JRE 6 Streams 7/7, Fetch 15/15, Encoding 13/13, 관련 웹 API 256 통과/선택 12 건너뜀, sourcecheck 0 위반 | 전체 Maven·HTML5test 재실행을 하지 않음. 업로드 `ReadableStream`은 16 MiB 이하에서 먼저 반복 본문으로 버퍼링하며 HTTP/1.1 chunked upload는 미지원 |

최초 중지 때 종료했던 Notifications 시험의 실패는 스크립트에서 알림 래퍼의 속성과 `close()`를 읽을 때 대상을 꺼내지 못한 점과 시험 로그가 페이지 제목을 갱신하지 않은 점을 수정해 해소했다.

## JPEG XL 미지원 임시 표시 (P63-05-a4, 2026-12-15)

화소 복호를 구현하기 전에는 `image/jxl`과 독립 코드스트림·컨테이너 서명을 식별해 `JPEG XL 미지원`, 이미지 URL 및 지정한 `alt`를 표시했다. JRE 6u45의 전용 및 인접 시험 28건으로 실제 HTTP의 `img`와 직접 탐색, 크기가 있는 자리의 대체 그리기, MIME 판정·첨부 다운로드 분류, 컨테이너·헤더를 검증했다. 2026-12-16 디코더 등록 후의 동작과 점수는 아래 P63-05-a3-e에 기록했다.

## JPEG XL 판본 확인 (2026-12-15)

JPEG 위원회의 작업표에 따르면 코어는 ISO/IEC 18181-1:2024(2판), 컨테이너는 ISO/IEC 18181-2:2026(3판), 적합성은 ISO/IEC 18181-3:2025(2판), 참조 소프트웨어는 ISO/IEC 18181-4:2022(1판)다. ISO의 코어 표준 페이지는 403 응답을 반환했다. 위원회 백서와 libjxl 개요는 공개되어 있으며 규범 본문 및 적합성 벡터는 확인이 필요하다. [JPEG XL 작업표](https://jpeg.org/jpegxl/workplan.html) [JPEG XL 공개 자료](https://jpeg.org/jpegxl/documentation.html) [libjxl 형식 개요](https://raw.githubusercontent.com/libjxl/libjxl/main/doc/format_overview.md)

libjxl 참조 소스의 BSD 3조항은 재배포 시 고지 보존 조건을 두고, 별도 PATENTS는 해당 구현에 대한 Google 보유 권리의 범위를 설명한다. 참조 소스와 규격 본문의 재이용 조건은 각각 확인한다. [libjxl LICENSE](https://raw.githubusercontent.com/libjxl/libjxl/main/LICENSE) [libjxl PATENTS](https://raw.githubusercontent.com/libjxl/libjxl/main/PATENTS)

### JPEG XL 컨테이너 확인

ISO/IEC 18181-2:2026의 공개 미리보기에서 코어가 담기는 상자 구조를 확인했다. 확장·파일 끝 길이와 부분 코드스트림을 구현했다. 참조 구현이 호환하는 `ftyp` 부버전 1의 순서가 바뀐 조각도 색인으로 재조립한다. 공개 미리보기와 참조 소스는 2026-12-15에 `tools/webfetch`·JRE 25로 조회했다. [Part 2 미리보기](https://cdn.standards.iteh.ai/samples/iso/iso-iec-18181-2-2026/8fe37de68af84f79a5df779b89a66a83/iso-iec-18181-2-2026.pdf) [libjxl의 부버전 1 지원](https://github.com/libjxl/libjxl/releases)

3×2 RGB 무손실 시험 스트림은 합성 PPM을 FFmpeg의 libjxl(`-distance 0 -effort 3`)로 인코딩했다. 다시 복호한 PPM은 입력과 SHA-256이 일치했다. JRE 6u45의 컨테이너 시험 4건은 그 스트림의 독립 형식·단일 상자·분할 상자와 잘못된 입력을 확인한다. 공개 적합성 자료 `cafe`(381,505→381,255바이트), `bench_oriented_brg`(184,341→183,981바이트), `alpha_triangles`(61→61바이트)에서도 JRE 6u45로 꺼낸 코드스트림과 원래 입력을 FFmpeg의 libjxl로 복호하면 각각 RGBA64LE 화소가 일치했다. [libjxl 적합성 자료](https://github.com/libjxl/conformance)

Part 1 2판 B.2.1과 D.1~D.3에 따라 하위 비트부터 필드를 읽고 원래 크기와 표시 방향을 얻는다. 2026-12-15에 판매처 미리보기와 공개 색인에서 필요한 구절을 확인했다. 적합성 자료 세 개와 3×2 무손실 스트림의 표시 크기를 FFmpeg의 libjxl과 대조했다. 전치 방향 5인 `bench_oriented_brg`는 저장 크기 500×606, 표시 크기 606×500이다. JRE 6u45에서 일곱 종횡비와 네 크기 부호의 상한, 잘림 및 한도를 포함한 전용 검증 7건을 통과했다. [2024년판 미리보기](https://cdn.standards.iteh.ai/samples/85066/82cf93f5519e4d5b8ff2a9e06f69d97e/ISO-IEC-18181-1-2024.pdf) [D.1~D.3 공개 색인](https://previewnorm.com/iso/ISO%20IEC%2018181-1-2024%20PDF.pdf#page=24)

Part 2 9.3에 따라 `jxll`은 파일 유형 바로 다음에 놓일 수 있으며, 생략된 파일은 레벨 5를 사용한다. Main 프로필의 레벨 5·10에 맞는 치수와 화소 수를 검사한다. 세부 수치는 2024년 Part 1의 부속서 M에 해당하는 2022년 개정문의 공개 표에서 대조했다. JRE 6u45에서 레벨 10 적합성 자료 `cmyk_layers`의 추출 길이는 387,091바이트, 표시 크기는 참조 디코더와 같은 512×512였다. 기본·명시 레벨, 위치·길이, 중복과 레벨별 한도 시험을 포함한 JPEG XL 전용 9건이 통과했다. [Part 2 9.3 미리보기](https://cdn.standards.iteh.ai/samples/85253/b33aefceade04c1d921bdf9eabac49c3/ISO-IEC-18181-2-2024.pdf#page=9) [레벨 개정문 공개 표](https://cdn.standards.iteh.ai/samples/81554/e06f9be5943943f6840b6a9dc24b0dba/ISO-IEC-18181-1-2022-Amd-1-2022.pdf#page=7)

Part 1 D.3.3~D.3.4의 선택 표시 치수, 미리보기와 애니메이션 헤더를 읽는다. `animation_newtons_cradle`은 JRE 6u45와 libjxl 기반 ffprobe에서 모두 480×360, 프레임 시계 단위 1/100초였다. 합성 헤더는 권장 128×64, 미리보기 128×72, 24000/1001 틱, 32비트 반복 횟수 및 선택 필드 이후 비트 위치를 검증했다. JPEG XL 전용 11건이 통과했다. Part 1의 공개 PDF 미리보기는 14쪽이며 공개 색인이 추가 구절을 제공한다. 참조 적합성 목록과 입력을 확보했고 Part 1과 Part 3 전체 판본 확인은 P63-05-a2-b3에 기록했다. [D.3.3~D.3.4 공개 색인](https://previewnorm.com/iso/ISO%20IEC%2018181-1-2024%20PDF.pdf#page=26) [적합성 모음](https://github.com/libjxl/conformance)

### JPEG XL 적합성 자료

공개 `animation_spline` 파일을 JRE 6u45 내부 복호와 FFmpeg의 libjxl 출력으로 대조했다. 320×320에서 60프레임과 프레임당 20ms가 일치했고 전체 6,144,000화소의 8비트 RGBA 최대 오차는 1·1·1·0이었다. [libjxl 스플라인 적합성 파일](https://github.com/libjxl/conformance/tree/master/testcases/animation_spline)

2026-12-15에 Part 1과 Part 3 2판의 전체 본문이 IEC 판매 목록에 있음을 확인했다. Part 3의 6쪽짜리 공개 미리보기로 4~6절의 시험 구조를 확인했다. 코어 적합성은 레벨별 목록의 모든 입력에서 기준 화소와 지정 오차를 대조하며, 확장 적합성에는 메타데이터 및 JPEG 비트스트림 복원이 추가된다. 레벨 10 비교에는 16비트 PNG를 넘어서는 표본 정밀도가 필요하다. 두 판본 전체 본문 확인은 P63-05-a2-b3에 남아 있다. [IEC Part 1](https://webstore.iec.ch/en/publication/98695) [IEC Part 3](https://webstore.iec.ch/en/publication/105206) [Part 3 공개 미리보기](https://cdn.standards.iteh.ai/samples/87633/ca656a5e61be465e94a17a585ff95970/ISO-IEC-18181-3-2025.pdf)

Part 3이 가리키는 공식 전자 첨부 파일과 공개 libjxl의 레벨별 목록을 확인했다. 공개 모음의 사례별 `test.json`은 프레임과 RMS·최대 절대 오차, 색 프로파일, 채널 설명과 기준 파일의 해시를 제공한다. `alpha_triangles`의 `reference_image.npy`는 `tools/webfetch`·JRE 25로 받아 SHA-256이 manifest의 `1d8471e3b7f0768f408b5e5bf5fee0de49ad6886d846712b1aaa702379722e2b`와 일치하는 것을 확인했다. [ISO 전자 첨부](https://standards.iso.org/iso-iec/18181/-3/ed-2/en/) [공개 적합성 모음](https://github.com/libjxl/conformance) [alpha_triangles manifest](https://raw.githubusercontent.com/libjxl/conformance/master/testcases/alpha_triangles/test.json)

2026-12-16에 공식 전자 첨부에서 온전히 읽힌 12개 `test.json`과 `tools/webfetch`·JRE 25로 받은 리비전 `b1d0f990b03e57bf6d137c365cd5dc8b470b9191`의 공개 manifest를 비교했다. 알파 세 사례, 애니메이션 다섯 사례, 방향 지정 두 사례, 자전거 두 사례에서 프레임 수와 모든 프레임의 RMS·최대 허용 오차, 기준 NPY·ICC의 SHA-256이 일치했다. 대조 결과는 `build/p63-jxl-conformance-public-compare/index.log`에 있다. [고정 공개 시험 모음](https://github.com/libjxl/conformance/tree/b1d0f990b03e57bf6d137c365cd5dc8b470b9191/testcases)

공식 `alpha_triangles`의 1024×1024 RGBA에서 화면 색 변환 전 원래 9비트 Modular 채널을 읽고 `tools/jpegxlcheck`로 NPY와 직접 비교했다. JRE 6u45에서 네 채널 총 4,194,304표본의 최대 RMS는 `1.766147080e-08`, 최대 절대 오차는 `7.045245676e-08`이었다. 공칭 범위를 넘는 값도 유지했다. 네 채널이 각각의 `0.001953125` 오차 한도를 통과했고 0 오차를 요구하는 대조 실행은 실패했다. 결과는 `build/p63-jxl-alpha-triangles-npy.log`에 있다. 이 시험은 한 사례의 정수 표본 결과이며, Part 1·3 전체 본문과 레벨 전체 코어·확장 적합성은 별도 확인 대상으로 남아 있다.

공식 ZIP은 ISO 목록에 171,814,078바이트로 표시된다. 첫 요청은 도구의 기본 32 MiB 한도에 걸렸으며, `--max-bytes 180000000`으로 다시 요청한 전송은 일시 중지에 맞춰 종료했다. 공식 ZIP의 해시와 내부 목록 대조가 남아 있다.

2026-12-16에 같은 공식 URL을 JRE 25의 tools/webfetch로 재조회했다. 서버가 표기한 길이와 받은 길이는 171,814,078바이트였으며 SHA-256은 `296ade67e1475f3e656bd0e8b9400b2dcddc7f58f28555be828bb0554c83b7c5`였다. 별도 HTTP 206의 마지막 65,536바이트는 전체 다운로드 끝과 동일했으나 ZIP 중앙 디렉터리 종료 레코드가 없었다. 순차 열람도 `bike_5/reference_image.npy` 도중 잘림을 보고했다. 앞쪽의 `alpha_triangles` manifest와 참조 NPY는 읽을 수 있었고 NPY 해시가 manifest와 일치했다. 전체 첨부 검증에는 정상 ZIP과 규범 본문이 필요하다. [ISO 전자 첨부](https://standards.iso.org/iso-iec/18181/-3/ed-2/en/)

Part 1 D.3의 표본 깊이·보조 채널을 JRE 6u45에서 읽었다. `alpha_triangles`의 9비트 주 채널과 알파, `cmyk_layers`의 8비트 검정 채널과 알파가 독립 manifest와 일치했다. 합성 표본은 16비트 부동 소수점, 별색 RGBA, 이름, 기본 알파, 잘린 필드와 다음 비트 위치를 확인한다. libjxl v0.11.1의 필드 분포를 2026-12-16 도구로 조회했다. [libjxl image_metadata.cc](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/image_metadata.cc) [적합성 자료](https://github.com/libjxl/conformance)

2026-12-16에 libjxl v0.11.1의 변환 필드와 ICC 스트림 머리를 대조했다. JRE 6u45 시험에서 사용자 지정 옵신 행렬·바이어스와 2·4·8배 가중치의 마스크, 잘림·유한값·0 정렬 비트를 확인했다. ICC가 없는 3×2 샘플은 변환 뒤 바이트 경계에 도달했고, 적합성 모음의 CMYK 샘플은 U64 예측 기호 수 뒤의 ICC 엔트로피 시작 위치에 도달했다. ICC 엔트로피와 미리보기 프레임의 복호가 뒤에 필요하다. [libjxl icc_codec.cc](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/icc_codec.cc)

2026-12-16에 libjxl v0.11.1의 접두 부호 비트 배치를 tools/webfetch와 JRE 25로 조회했다. `JpegXlHuffman`은 고정 길이 부호표와 기호 순서를 사용하며, 길이별 정준 범위에서 실제 소비 비트 수만 읽는다. JRE 6u45에서 별도 비트열의 단일 기호·네 잎 트리·연속 반복과 손상을 대조했다. 사용한 표의 BSD 고지는 브라우저 JAR의 `META-INF/LICENSE-libjxl.txt`에 들어 있다. [libjxl dec_huffman.cc](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_huffman.cc) [libjxl BSD 라이선스](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/LICENSE)

같은 날 ANS 빈도 비트 배치와 정밀도, 별칭 슬롯 배치 순서를 tools/webfetch·JRE 25로 확인했다. JRE 6u45에서 독립 비트열의 단일·이중·균일·가변 빈도 분포, 32비트 상태의 정규화와 16비트 보충, 불완전한 입력을 검증했다. [libjxl dec_ans.cc](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_ans.cc) [libjxl ans_common.cc](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/ans_common.cc)

같은 날 문맥 지도, 혼합 정수, LZ77 및 ICC 문맥을 이어서 확인했다. JRE 6u45에서 직접·정준·MTF 문맥과 행 거리 및 겹치는 복사를 시험했다. 독립 적합성 이미지 `cmyk_layers`의 예측 기호 557,098개를 읽고 끝의 ANS 서명을 검증했다. 다음 비트 위치는 3,012,204였으며 이 단계의 기호는 아직 역예측 전이므로 ICC 해시와 나중에 대조한다. [libjxl context map](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_context_map.cc) [libjxl ICC context](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/icc_codec_common.cc) [CMYK 적합성 manifest](https://raw.githubusercontent.com/libjxl/conformance/master/testcases/cmyk_layers/test.json)

2026-12-16에 `cmyk_layers`의 역예측으로 복원한 557,168바이트 ICC는 manifest의 `original.icc` SHA-256 `4855b8fabb96bdc6495d45d089bb8c8efb1ae18389e0dc9e75a5f701a9c0b662`와 일치했다. JRE 6u45에서 ICC 뒤의 0 패딩과 3,012,208번째 비트의 프레임 경계를 확인했다. [libjxl ICC command decoder](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/icc_codec.cc) [CMYK 적합성 manifest](https://raw.githubusercontent.com/libjxl/conformance/master/testcases/cmyk_layers/test.json)

2026-12-16에 프레임 및 루프 필터 필드의 libjxl v0.11.1 참고 구현을 tools/webfetch·JRE 25로 확인했다. 독립 3×2 Modular 정지 프레임과 `animation_newtons_cradle`의 첫 480×360 Modular 프레임, 5틱 지속을 JRE 6u45에서 읽었다. VarDCT `cafe`, `bench_oriented_brg`와 Modular `cmyk_layers`도 그룹 목록 앞까지 읽었다. 합성한 점진 패스와 커스텀 필터는 다음 비트 및 잘린 입력까지 시험했다. [libjxl FrameHeader](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/frame_header.cc) [libjxl LoopFilter](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/loop_filter.cc)

같은 날 libjxl v0.11.1의 그룹 목록과 Lehmer 치환을 대조했다. JRE 6u45에서 `animation_newtons_cradle`의 36프레임이 총 82틱이며 개별 지속 시간도 FFprobe 결과와 같았다. 여섯 독립 파일의 마지막 그룹이 코드스트림 끝에 맞았다. 별도 미리보기 자료는 독립 libjxl 3×2 무손실 프레임을 이용해 조합했다. ICC 포함 여부에 따른 첫 전체 프레임의 55·80바이트 경계와 FFmpeg 참조 화면의 해시를 검증했다. [libjxl group table](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/toc.cc) [libjxl permutation](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/coeff_order.cc) [libjxl preview API discussion](https://github.com/libjxl/libjxl/issues/4787)

2026-12-16에 FFmpeg의 libjxl로 RGB16, RGBA16, RGB32 부동 소수점 견본을 별도 인코딩했다. JRE 6u45에서 FFprobe와 표본 깊이 및 치수가 일치했으며 처음 프레임의 끝이 코드스트림 끝에 도달했다. 공개 `spot`도 16비트 알파 및 별색 두 채널이 manifest와 일치했다. [별색 적합성 manifest](https://raw.githubusercontent.com/libjxl/conformance/master/testcases/spot/test.json)

2026-12-16에 tools/webfetch·JRE 25로 Modular 메타 적응 트리의 문맥을 조회했다. JRE 6u45에서 참조 파일 여섯 개의 첫 Modular 트리 및 잔차 표를 읽었다. 별도 시험은 분기 조건과 부호 있는 잔차, 도달 불가능한 분기, 노드 한도를 검증한다. [libjxl Modular tree](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/modular/encoding/dec_ma.cc)

같은 조회 경로로 Modular 예측 및 직전 오차의 계산식을 확인했다. JRE 6u45에서 경계 표본의 자동 확장, 참조 채널의 경사 잔차, 고정 소수점 가중 오차를 대조했다. [libjxl Modular predictors](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/modular/encoding/context_predict.h)

같은 날 JRE 6u45의 단일 그룹 복호로 libjxl이 인코딩한 3×2 RGB32 및 16×10 RGB32의 부동 소수점 표본 전체를 원본과 비교했다. 큰 표본의 1,920바이트 SHA-256이 원본 `884a0b45cf274cacd3c047af0145bdbcb79f98123d7e166077dd5c36b938aa40`과 일치했다. 지역 트리를 쓰는 별도 그룹은 검증에서 고정값을 재구성했다. [libjxl Modular groups](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/modular/encoding/encoding.cc)

2026-12-16에 JRE 6u45에서 단일 그룹의 역 RCT 및 팔레트를 연결했다. 독립 RGB8, RGB16 및 RGBA16의 원시 출력 해시는 libjxl 참조와 일치했다. `alpha_triangles`는 1,048,576화소의 색과 알파를 한계 내 9비트 값으로 변환해 모두 비교했다. 16비트 화면 재배율에서 RGB 최대 차이 1, 알파 차이 0이었다. [libjxl RCT](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/modular/transform/rct.cc) [libjxl palette](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/modular/transform/palette.h)

같은 날 수평·수직 스퀴즈와 초기 미리보기용 기본 배치를 조회했다. JRE 6u45에서 홀수 길이 및 두 잔차 배치를 검증했다. libjxl이 별도로 인코딩한 32×19 Modular 파일에서 팔레트, RCT, 스퀴즈를 거쳐 복원한 RGB 1,824바이트가 참조와 일치했다. [libjxl squeeze](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/modular/transform/squeeze.cc)

이어 JRE 6u45에서 다중 그룹의 홀수 치수 RGBA16 613×367, 회색16 605×361, 손실 RGB8 613×367 파일을 읽었다. 원시 표본의 SHA-256은 모두 각각의 libjxl 참조와 일치했다. 2패스의 합성 자료로 비어 있는 첫 패스, 전역 및 타일 경계와 마지막 열을 확인했다. [libjxl Modular tiled decoding](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_modular.cc)

2026-12-16에 Modular 내부 디코더의 합성을 JRE 6u45에서 검증했다. `animation_newtons_cradle` 36프레임의 RGBA SHA-256이 libjxl 참조와 일치했다. `blendmodes`와 `mul_no_extra_channels`의 8비트 출력에는 각각 최대 2 및 1의 성분 차이가 있었다. 합성 시험의 자르기·참조 픽셀 및 밀리초 지연은 기대값과 일치했다. [libjxl blending](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/blending.cc) [libjxl alpha operations](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/alpha.cc)

같은 날 화면용 열거 색도와 내장 ICC를 연결했다. `cmyk_layers`의 참조 PNG와 JRE 6u45 출력은 8비트 RGBA 각 성분 최대 9·2·1·0 차이였다. `spot` 참조 PNG의 ProPhoto ICC를 Little CMS로 sRGB에 맞춘 후 유효 범위로 비교한 RGBA 최대 차이는 15·12·7·0이었다. RGB 평균 절대 차이는 각각 0.109·0.199·0.108이었다. PNG가 보여 주는 8비트 값의 비교이며 Part 3의 NPY 실수 오차 한도 검증은 남았다. [CMYK 참조 PNG](https://raw.githubusercontent.com/libjxl/conformance/master/testcases/cmyk_layers/ref.png) [별색 참조 PNG](https://raw.githubusercontent.com/libjxl/conformance/master/testcases/spot/ref.png) [libjxl ICC와 CMYK](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/cms/jxl_cms.cc)

2026-12-16에 libjxl v0.11.1의 동결 옵신 행렬과 DC 배율 및 전체 해상도 JFIF 계산을 대조했다. 독립 32×19 XYB Modular 스트림의 Java 출력은 참조 libjxl의 8비트 RGBA와 최대 1·1·1·0 차이였다. 사용자 지정 옵신 항등 행렬과 DC 배율, 중심화한 JFIF YCbCr의 검정 및 포화 빨강을 JRE 6u45에서 직접 시험했다. [libjxl opsin parameters](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/cms/opsin_params.h) [libjxl source color conversion](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_xyb.cc)

2026-12-16에 VarDCT 전역 DC 구간에서는 양자화값, 블록 문맥 지도 및 휘도 상관을 읽었다. JRE 6u45에서 `cafe`, `bench_oriented_brg`, `grayscale`의 다음 Modular 트리와 표까지 읽어 경계를 확인했다. [libjxl global DC](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_frame.cc) [libjxl block context map](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/entropy_coder.cc)

이어서 같은 JRE에서 독립 8×8 VarDCT의 DC 성분·블록 모드·AC 시작 위치를 확인했다. `cafe`와 `bench_oriented_brg`의 8×8 격자, `grayscale`의 비정방형 변환까지 블록 경계와 지역 휘도 상관을 읽었다. [libjxl DC group](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_modular.cc) [libjxl DC dequantization](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/compressed_dc.cc)

2026-12-16에 기본 표를 사용하는 VarDCT의 열·행 주사와 패스별 AC를 읽었다. 독립 8×8 파일, 공개 `grayscale`, libjxl로 만든 600×366 다중 그룹 파일에서 JRE 6u45의 엔트로피 상태와 그룹 끝을 확인했다. [libjxl scan order](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/coeff_order.cc) [libjxl AC contexts](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/ac_context.h) [libjxl AC groups](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_group.cc)

같은 JRE에서 공개 `cafe`와 `bench_oriented_brg`의 원시 양자화 표 및 36,788개 블록의 AC 종료 상태까지 확인했다. 합성 자료로 대역, 승수, AFV 보조 대역 및 다음 필드 경계를 시험했다. [libjxl quantization tables](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/quant_weights.cc) [libjxl Modular raw tables](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_modular.cc)

2026-12-16에 일반 VarDCT의 블록 역양자화와 DC 저주파 확대·역코사인 변환을 적용했다. JRE 6u45 임시 검증기에서 독립 8×8 XYB와 `cafe`의 1280×1600 YCbCr을 libjxl과 대조했다. Gaborish와 색차 보간을 검증기에서 각각 적용했고, 8비트 RGBA 최대 오차는 1·1·1·0이었다. `cafe`는 내장 ICC 적용 전 부호값을 비교했다. [libjxl inverse transforms](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_transforms-inl.h) [libjxl quantizer bias](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/quantizer-inl.h)

같은 날 공개 cjxl v0.11.1로 512×384의 세 파일을 생성해 모든 특수 변환과 양자화 시프트가 있는 2패스를 대조했다. 단일 패스와 2패스의 Java 출력은 바이트가 같았고, 참조 출력과의 8비트 RGBA 최대 오차는 1·1·2·0이었다. 입력 생성 시 Gaborish와 EPF를 비활성화해 블록 복원을 직접 검증했다. [cjxl v0.11.1](https://github.com/libjxl/libjxl/releases/tag/v0.11.1)

이어서 Gaborish와 EPF 1·2·3을 활성화한 200×200, 512×384, 503×379 파일을 대조했다. JRE 6u45에서 실제 프레임 경계를 반사할 때 모든 입력의 8비트 RGBA 최대 오차가 1·1·1·0이었다. [libjxl Gaborish](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/render_pipeline/stage_gaborish.cc) [libjxl EPF](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/render_pipeline/stage_epf.cc)

2026-12-16에 2·4·8배 기본 커널을 사용한 Modular·VarDCT 503×379 파일 여섯 개, 다른 확대율의 알파 한 개, 사용자 4배 최근접 커널 한 개를 독립 인코딩했다. 참조 RGBA에 비해 기본 커널의 색·알파 차이는 8비트 양자화 한 단계 이내였으며 사용자 커널의 96화소는 일치했다. [libjxl upsampling stage](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/render_pipeline/stage_upsampling.cc) [libjxl default kernels](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/image-metadata.cc)

같은 날 1000 cd/m² PQ·HLG의 중성 및 유색 48×15 밝기 단계를 만들고 djxl의 255 cd/m² sRGB 출력과 대조했다. VarDCT와 동일 장면의 무손실 Modular 모두 8비트 RGB 최대 오차가 1·1·1이었다. [libjxl tone mapping stage](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/render_pipeline/stage_tone_mapping.cc) [libjxl tone mapper](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/cms/tone_mapping.h)

2026-12-16에 독립 cjxl 0.11.1의 1·2단 DC 참조 파일 두 개를 JRE 6u45로 복원했다. 각 503×379 표시 프레임의 8비트 RGBA 최대 오차는 1·1·1·0이었다. [libjxl DC reference storage](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/passes_state.cc)

이후 VarDCT 알파를 같은 JRE로 복원했다. 독립 5×3 파일의 알파는 바이트가 일치했다. 503×379 파일의 일반 알파와 8배 확대 알파는 참조 대비 각각 최대 0과 1단계 차이였으며, 후자는 2배 색 평면과 DC 참조·점진 AC를 함께 사용했다. [libjxl frame groups](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_frame.cc)

같은 JRE에서 512×384와 503×379의 VarDCT 입자, 2배 확대 VarDCT 입자 및 Modular 입자를 cjxl·djxl v0.11.1과 대조했다. 각 파일의 8비트 RGBA 최대 오차는 1·1·1·0이었다. [libjxl noise input](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_noise.cc) [libjxl noise stages](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/render_pipeline/stage_noise.cc)

2026-12-16에 숨은 참조 프레임과 패치를 갖는 520×356 VarDCT·Modular, 512×384 VarDCT를 JRE 6u45에서 복원했다. 세 입력의 8비트 RGBA 최대 오차는 모두 1·1·1·0이었다. [libjxl patch dictionary](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/dec_patch_dictionary.cc) [libjxl patch blending](https://raw.githubusercontent.com/libjxl/libjxl/v0.11.1/lib/jxl/blending.cc)

## 운영체제 정보가 포함된 User-Agent (2026-12-15)

Windows는 PE의 리소스 디렉터리에서 `RT_VERSION`을 찾고 `VS_FIXEDFILEINFO`를 읽는다. macOS와 Linux는 런타임의 운영체제 속성을 정규화한다. 2026-12-15에 자료를 조회했다. [Microsoft PE 형식](https://learn.microsoft.com/en-us/windows/win32/debug/pe-format) [Microsoft VS_FIXEDFILEINFO](https://learn.microsoft.com/en-us/windows/win32/api/verrsrc/ns-verrsrc-vs_fixedfileinfo)

JRE 6의 새 데스크톱 설정으로 HTML5test가 Windows 10과 414점을 표시했다. 드래그 앤 드롭과 편집의 묶음·하위 행 25개가 Yes였다.

## Streams API의 쓰기·변환·문자 연결 (P63-07-e, 2026-12-15)

JRE 6u45에서 `WritableStream`의 기본 작성기, 큐 크기 전략과 `ready` 흐름 제어, 잠금·해제, 쓰기 순서, 닫기와 중단을 실제 엔진 스크립트로 검증했다. `ReadableStream.pipeTo()`는 읽기와 쓰기 잠금을 보유하고 한 청크씩 기다리며, 오류 시 원본 취소와 대상 중단 정책, `AbortSignal`, `preventClose`·`preventCancel`·`preventAbort`를 적용한다. `pipeThrough()`는 읽기 출력을 돌려주고 전달 프라미스의 거부를 처리한다. `TransformStream`은 변환기의 `start`·`transform`·`flush`, 컨트롤러의 `enqueue`·`error`·`terminate`, 양쪽 기본 흐름 제어와 닫힘을 연결한다.

`TextEncoderStream`은 입력 문자열을 청크마다 USVString으로 바꾸어 UTF-8 `Uint8Array`를 만들고, `TextDecoderStream`은 불완전 UTF-8 시퀀스와 BOM·fatal·ignoreBOM 상태를 청크 사이에 유지한다. Fetch의 요청 본문으로 `ReadableStream`을 사용할 때는 `duplex: "half"`가 필수이고 `Uint8Array` 청크만 받는다. 현재 네트워크 계층은 `RequestBody`에 정확한 길이와 반복 읽기를 요구하므로, 이 단계에서는 스트림을 16 MiB 이하 바이트로 먼저 모은 뒤 반복 가능한 요청으로 전송한다. 따라서 HTTP/1.1 chunked upload는 지원하지 않으며 더 큰 업로드는 `RangeError`다. `keepalive: true`인 Fetch는 페이지 수명 관리자에 등록하지 않아 본문 버퍼링과 전송 경로가 페이지 이동 뒤에도 기존 WebRequest keepalive 정책대로 유지된다. 이는 JRE 6의 Swing·네트워크 계층과 기존 캐시·재전송 계약을 유지하기 위한 범위 제한이다.

검증 명령은 JDK 6u45 직접 컴파일과 `TestRunner`의 `ReadableStreamTest`·`FetchTest`, 이어 `WebTypesTest` 및 `org.duckdns.hjow.swingwebpanel.js.host.web` 관련 묶음이다. 스트림 집중 7건, Fetch 15건, TextEncoder·Decoder 회귀 13건, 관련 웹 API 묶음 256건이 모두 통과했고 실패는 0건이다. 관련 묶음의 건너뜀 12건은 선택 TLS·비디오 모듈이 필요한 WebRTC 시험이다. 전체 Maven 검증은 같은 시점에 P63-07-b 담당 작업이 `PageRuntime.java`를 편집해 문법 오류를 남긴 상태라 실행할 수 없었다.

## 1. 검사 방법과 환경

- 사이트: `https://html5test.co/`(niutech/html5test, 엔진 `scripts/9/engine.js` 판 9, 최대 588점). GitHub Pages가 응답한 `index.html`의 `Last-Modified: Thu, 24 Jul 2025 11:46:14 GMT`. 사이트는 `api.whichbrowser.net`의 WhichBrowser로 브라우저를 판정한 뒤 검사한다.
- 도구: [`tools/html5test`](../../tools/html5test/AGENTS.md). 실제 `SwingWebPanel`(Java 6·7이면 선택 TLS 모듈 사용)이나 데스크톱 앱 `Main`으로 사이트를 열고, 점수가 표시되면 개발자 도구 평가 경로로 결과 표의 `row-<키>` 행을 읽는다. 결과는 사이트가 화면에 표시한 판정 그대로다. `--probe`로 같은 페이지에서 확인 식을 실행해 실패 항목을 실제 동작과 대조했다.
- 환경: Windows 11 Pro, JDK 6u45로 도구 빌드, JRE 6u45 실행. 클래스패스는 HEAD `cf3ab2b5` 이후 빌드한 `desktopapp/target/swingwebpanel-desktopapp-video.jar`(브라우저·엔진·TLS·비디오·PDF 모듈 포함). 사용자 홈은 `build/html5test/home`으로 바꿔 실제 설정을 건드리지 않았다.

| 실행 | 구성 | 점수 | missing 행 |
| --- | --- | --- | --- |
| `component` | 컴포넌트 기본값(UA `swingwebpanel/0.4`, 비디오 모듈 비활성) | 401/588 | 126 |  
| `desktop` | 데스크톱 앱 기본 설정(같은 UA, 비디오 재생 기본 해제) | 401/588 | 126(컴포넌트와 같음) |  
| `component --video` | 컴포넌트 + 선택 비디오 모듈 활성 | 401/588 | 124(WebM VP8·AV1 통과) |  
| `component --ua "Mozilla/5.0 (Windows NT 10.0; Win64; x64) swingwebpanel/0.4"` | 플랫폼 표기를 넣은 UA | 413/588 | 101(드래그 앤 드롭·편집 25행 통과) |  

비디오 코덱 행은 점수 그룹의 보너스로 계산되어 모듈을 켜도 총점이 바뀌지 않았다. 행에 `missing` 클래스가 붙은 것은 사이트가 No, Partial, Buggy, Unknown 등으로 표시한 행이며 하위 항목이 있는 묶음 행도 포함한다.

## 2. 빠진 점수(187점)의 분포

사이트의 분야별 점수에서 빠진 점수: 3D·VR 25, 저장소 25, 위치·방향 20, 웹 앱 12, 사용자 상호작용 12, 보안 11, 출력 10, 하드웨어 10, P2P 10, Web Components 8, 센서 5, 입력 5, 결제 5, 오디오 5, 스트리밍 5, 비디오 4, 자원 로딩 3, SVG 3, 통신·스트림·스크립팅 각 2, WebAssembly·2D 그래픽·오프스크린 각 1.

배점이 큰 실패 행: `storage.indexedDB.basic` 21, `location.geolocation` 15, `3d.webgl` 15, `offline.serviceWorkers` 10, `output.requestFullScreen`·`output.notifications`·`streaming.mediasource`·`security.crypto`·`media.getDisplayMedia`·`payments.payments`·`sensors.api`·`hardware.bluetooth`·`hardware.usb`·`3d.webgl2`·`3d.webxr`·`interaction.editing.elements.contentEditable` 각 5. `rtc.objectrtc`는 WebRTC 지원 시 배점에서 빠지고 `storage.sqlDatabase`는 IndexedDB 지원 시 배점에서 빠진다.

## 3. 주요 확인 결과

1. **드래그 앤 드롭·편집 25행은 사이트의 오판이다.** `draggable`, `ondrag*`, `contentEditable`, `isContentEditable`, `designMode`, `execCommand`, `queryCommand*`, `:read-write`·`:read-only`가 모두 있다. 사이트는 WhichBrowser가 브라우저 종류를 `desktop`으로 판정하지 못하면 이 두 분야를 `UNCONFIRMED`로 처리한다. 기본 UA `swingwebpanel/0.4`에는 운영체제 정보가 없어 판정에 실패한다(콘솔 `BLOCKED: interaction.dragdrop is on the blacklist`). 같은 컴포넌트에 플랫폼 표기 UA를 지정하면 WhichBrowser가 `Windows 10`, 종류 `desktop`으로 판정하고 25행이 모두 통과했다. 기본 UA 형식은 상단 요구사항과 P01-02 계약이 정했으므로 사용자는 운영체제 표기를 넣기로 결정했다(7절 1, P63-13-a).
2. **`img.width`·`img.height`가 실제 결함이다.** `DomInterfaces`가 두 IDL 속성을 콘텐츠 속성의 단순 반영(`r:width::uint`)으로 정의해, 속성이 없으면 0을 반환한다. HTML5 2014 §4.7.1은 렌더링 중이면 렌더링 크기, 아니면 밀도 보정한 고유 크기를 반환하라고 한다. 확인 식에서 문서 밖·문서 안 이미지 모두 `naturalWidth` 42에 `width` 0이었다(P63-03-a).
3. **`data:` 이미지 감지.** `svg.image`, `canvas.webpLoad`, `canvas.avif`, `canvas.jxl`, `canvas.heic`는 `data:` URL 이미지를 불러와 감지한다. `data:`는 상단 요구사항의 스킴 제한으로 지원하지 않는다(EXC-05). 같은 바이트를 `blob:`으로 불러오면 SVG·WebP·AVIF는 성공하고 JPEG XL·HEIC는 디코더가 없어 실패했다. 따라서 디코더를 구현해도 `data:` 정책이 바뀌지 않으면 이 다섯 행은 계속 No로 표시된다. 사용자는 `data:` 지원을 결정했다(7절 2, P63-13-b).
4. **canPlayType 확신도.** 사이트는 `"probably"`만 통과로 본다. `audio/flac`은 FLAC 디코더가 있는데도 `"maybe"`, `audio/mp4; codecs="flac"`은 빈 문자열이다. `audio/aac`·`audio/x-aac`는 `"maybe"`이며 HE-AAC의 SBR/PS 미구현(AUD-05)을 고려하면 현재 값은 정직하다. 비디오 모듈을 켜면 `video/webm; codecs="vp8"`과 AV1은 `"probably"`이나 `codecs="vp9"`은 `"maybe"`다(P63-03-b·c, P63-09-a).
5. **OffscreenCanvas 2D.** `new OffscreenCanvas(16,16).getContext('2d')`는 규격대로 `OffscreenCanvasRenderingContext2D`를 반환한다. 사이트는 `instanceof CanvasRenderingContext2D`를 검사하는데 HTML Living Standard에서 두 인터페이스는 상속 관계가 없다. 사이트 검사의 문제지만 사용자는 호환을 작업 대상으로 정했다(7절 4, P63-13-i).
6. **`bitmaprenderer`.** `ImageBitmapRenderingContext`는 2D 비트맵 표시 컨텍스트인데 EXC-02가 3D 예외와 함께 null로 처리한다. 사용자의 3D 미지원 요구에 해당하지 않으므로 구현 대상으로 바꾼다(P63-05-e).
7. **WebRTC 전송 인터페이스.** 사이트는 `rtc.objectrtc`를 `window.RTCIceTransport`로 검사한다. P63-07-k에서 WebRTC 1.0 전송, 인증서, 트랜시버를 구현한 뒤 해당 행이 Yes로 바뀌었다.
8. **데스크톱 비디오 기본값.** 데스크톱 앱은 `media.videoPlayback` 기본값이 `false`라 배포 JAR에 비디오 모듈이 있어도 WebM 코덱 행이 No다. 2026-12-14 사용자 결정으로 모듈을 사용할 수 있으면 기본값을 켜짐으로 바꾼다(P63-02).
9. **이미지 형식 대상 확대.** 2026-12-14 사용자 결정으로 JPEG XL, HEIC, JPEG XR을 구현 대상에 넣는다. P00-07은 이 형식들을 판정 대상 밖으로 두었으므로 기능 표 8절의 원칙도 함께 갱신한다(P63-05).

## 4. 판정 기준

- **사용자 명시 미지원**: 3D 가속·WebGL·WebGPU, AV1·VP9·VP8 외 비디오 코덱, 허용 목록 밖 URL 스킴, Web SQL(EXC-18). 계속 No로 남는다.
- **Java 한계 후보**: JRE 6 공개 API에 해당 장치·서비스 접근 수단이 없고 네이티브 코드가 금지되어 실제 기능을 만들 수 없는 것. 사용자는 이 항목들을 제외하기로 정했다(7절 3, EXC-17).
- **오판·비규격 검사·설정 기본값**: 기능은 있으나 사이트의 판정이나 기본 설정 때문에 No로 표시된 것.
- **실제 결함·실제 차이·미구현**: 구현이나 수정이 필요한 것.
- **결정 필요**: 기존 프로젝트 예외(EXC-07·08·09·16)나 폐기·비표준 규격과 겹쳐 사용자가 범위를 정해야 하는 것. 7절의 결정에 따라 5절의 판정과 작업 번호를 갱신했다.

## 5. 실패 행 전체 판정(컴포넌트 기본 구성, 126행)

| 키 | 사이트 표시 | 판정 | 근거 | 작업 |
| --- | --- | --- | --- | --- |
| `components.custom` | No | 미구현 | customElements·attachShadow 없음 | P63-06 |
| `components.shadowdom` | No | 미구현 | customElements·attachShadow 없음 | P63-06 |
| `location.geolocation` | No | Java 한계(제외) | navigator.geolocation 없음. 장치 위치는 JRE 6에서 얻을 수 없음 | EXC-17 |
| `location.orientation` | No | Java 한계(제외) | DeviceOrientationEvent·DeviceMotionEvent 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `location.motion` | No | Java 한계(제외) | DeviceOrientationEvent·DeviceMotionEvent 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `sensors.api` | No | Java 한계(제외) | Generic Sensor 인터페이스 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `sensors.low.accelerometer` | No | Java 한계(제외) | Generic Sensor 인터페이스 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `sensors.low.gyroscope` | No | Java 한계(제외) | Generic Sensor 인터페이스 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `sensors.low.magnetometer` | No | Java 한계(제외) | Generic Sensor 인터페이스 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `sensors.high.linearacceleration` | No | Java 한계(제외) | Generic Sensor 인터페이스 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `sensors.high.absoluteorientation` | No | Java 한계(제외) | Generic Sensor 인터페이스 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `sensors.high.relativeorientation` | No | Java 한계(제외) | Generic Sensor 인터페이스 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `sensors.high.ambientlight` | No | Java 한계(제외) | Generic Sensor 인터페이스 없음. 센서는 JRE 6에서 접근 불가 | EXC-17 |
| `hardware.bluetooth` | No | Java 한계(제외) | Bluetooth·USB·NFC 장치 API가 JRE 6에 없고 네이티브 코드 금지 | EXC-17 |
| `hardware.usb` | No | Java 한계(제외) | Bluetooth·USB·NFC 장치 API가 JRE 6에 없고 네이티브 코드 금지 | EXC-17 |
| `hardware.nfc` | No | Java 한계(제외) | Bluetooth·USB·NFC 장치 API가 JRE 6에 없고 네이티브 코드 금지 | EXC-17 |
| `output.requestFullScreen` | No | 구현 완료(P63-07-a) | requestFullscreen 없음 → 구현. 2026-12-15 컴포넌트·데스크톱 모두 Yes, 점수 420/588 | P63-07-a |
| `output.notifications` | Yes | 검증 완료(2026-12-15) | JRE 6 집중 3건, 기본 Swing 표시·Open·스크립트 닫기, 실제 HTML5test 두 구성 확인 | P63-07-c |
| `input.getGamepads` | No | Java 한계(제외) | getGamepads 없음. 게임패드는 JRE 6에서 접근 불가 | EXC-17 |
| `input.pointerLock` | Yes | 검증 완료(2026-12-15) | JRE 6 집중 4건과 실제 Swing 창의 Robot 재배치·상대 이동·Esc, 실제 HTML5test 두 구성 확인 | P63-07-b |
| `communication.beacon` | Yes | 검증 완료(2026-12-15) | 스킴·64 KiB 공유 한도·CSP·CORS 사전 요청·탐색 수명 통합 4건, 실제 HTML5test 두 구성 확인 | P63-07-d |
| `streams.writeable` | Yes | 검증 완료(2026-12-15) | JRE 6 Streams·Fetch 집중 22건, 실제 HTML5test 두 구성 확인. Fetch 업로드 범위는 계약 5.50 참조 | P63-07-e |
| `rtc.objectrtc` | Yes | WebRTC 전송 | ICE·DTLS·SCTP, 인증서와 트랜시버 확인. 실제 전송은 선택 TLS 모듈 사용 | P63-07-k |
| `media.getDisplayMedia` | Yes | 모니터 공유 | Swing 선택·승인, Java 6 Robot 화면 트랙 및 트랙 수명 | P63-07-i |
| `media.enumerateDevices` | Yes | 캡처 장치 열거 | Java Sound 마이크와 호스트 카메라, 캡처 전 익명화, 장치 변경 이벤트 | P63-07-j |
| `rtc.recorder` | Yes | 구현 | WebM Vorbis, Ogg Vorbis·FLAC, 선택 모듈 VP8 녹화 및 BlobEvent | P63-08-e |
| `interaction.dragdrop.attributes` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.dragdrop.attributes.draggable` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.dragdrop.events` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.dragdrop.events.ondrag` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.dragdrop.events.ondragstart` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.dragdrop.events.ondragenter` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.dragdrop.events.ondragover` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.dragdrop.events.ondragleave` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.dragdrop.events.ondragend` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.dragdrop.events.ondrop` | No | 오판(구현됨) | API·이벤트 존재 확인. 사이트가 UA를 데스크톱으로 판정하지 못해 UNCONFIRMED 블랙리스트 적용. 플랫폼 표기 UA로 통과 확인 | P63-13-a |
| `interaction.editing.elements` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.elements.contentEditable` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.elements.isContentEditable` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.documents` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.documents.designMode` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.selectors` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.selectors.read-write` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.selectors.read-only` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.apis` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.apis.execCommand` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.apis.queryCommandEnabled` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.apis.queryCommandIndeterm` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.apis.queryCommandState` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.apis.queryCommandSupported` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `interaction.editing.apis.queryCommandValue` | No | 오판(구현됨) | contentEditable·designMode·execCommand·:read-write 존재 확인. 위와 같은 블랙리스트 | P63-13-a |
| `native.webassembly` | No | 미구현 | WebAssembly 없음. 선택 모듈을 넣은 최종 구성에서 재검사 | P65 (기존 P63-12) |
| `resource.dns-prefetch` | No | 미구현 | relList.supports("dns-prefetch") false | P63-07-f |
| `resource.preconnect` | No | 미구현 | relList.supports("preconnect") false | P63-07-f |
| `resource.performance-observer` | No | 미구현 | PerformanceObserver 없음 | P63-07-g |
| `security.crypto` | No | 미구현 | crypto.subtle 없음 | P63-07-h |
| `security.authentication` | Yes | 사이트의 Credential Management 탐지 | 사이트는 navigator.credentials만 검사. 실제 문서의 PublicKeyCredential은 undefined | EXC-17 |
| `security.credential` | Yes | 검증 완료 | 보안 문서의 암호·연합 자격 증명, 호스트 저장소와 사용자 동의 | P63-07-l |
| `payments.payments` | No | Java 한계(제외) | PaymentRequest 없음. 결제 처리기·외부 서비스 필요 | EXC-17 |
| `video.audiotracks` | Yes | 검증 완료 | 실시간·지원 파일 오디오 트랙 활성화와 공통 시간축 | P63-08-a |
| `video.videotracks` | Yes | 검증 완료 | 실시간·선택 모듈 WebM 영상 트랙 선택 | P63-08-a |
| `video.codecs.mp4.mpeg4` | No | 사용자 명시 미지원 | AV1·VP9·VP8 외 비디오 코덱 | 제외(EXC-01) |
| `video.codecs.mp4.h264` | No | 사용자 명시 미지원 | AV1·VP9·VP8 외 비디오 코덱 | 제외(EXC-01) |
| `video.codecs.mp4.h265` | No | 사용자 명시 미지원 | AV1·VP9·VP8 외 비디오 코덱 | 제외(EXC-01) |
| `video.codecs.mp4.h266` | No | 사용자 명시 미지원 | AV1·VP9·VP8 외 비디오 코덱 | 제외(EXC-01) |
| `video.codecs.mp4.evc` | No | 사용자 명시 미지원 | AV1·VP9·VP8 외 비디오 코덱 | 제외(EXC-01) |
| `video.codecs.ogg.theora` | No | 사용자 명시 미지원 | AV1·VP9·VP8 외 비디오 코덱 | 제외(EXC-01) |
| `video.codecs.webm.vp8` | No (모듈 활성 시 통과) | 설정 기본값 | 모듈 활성 시 "probably"로 통과 확인. 컴포넌트·데스크톱 기본값은 모듈 비활성 | P63-02 |
| `video.codecs.webm.vp9` | No | 실제 차이 | 모듈 활성 시 canPlayType이 "maybe"(사이트는 "probably" 요구). 기본 구성은 모듈 비활성 | P63-02, P63-03-c |
| `video.codecs.webm.av1` | No (모듈 활성 시 통과) | 설정 기본값 | 모듈 활성 시 "probably"로 통과 확인. 컴포넌트·데스크톱 기본값은 모듈 비활성 | P63-02 |
| `audio.speechrecognition` | No | 미구현 | SpeechRecognition·speechSynthesis 없음. JRE 6 음성 API 없음(EXC-09) | P63-13-e·f |
| `audio.speechsynthesis` | No | 미구현 | SpeechRecognition·speechSynthesis 없음. JRE 6 음성 API 없음(EXC-09) | P63-13-e·f |
| `audio.codecs.aac` | No | 사용자 지정 미지원 | AAC-LC와 HE-AAC를 제외한다. 기존 복호 코드는 Maven 밖 `commercialCodecs`에 보관 | P63-09-a |
| `audio.codecs.mp4.ac3` | No | 미구현 | AC-3·E-AC-3·AC-4·MPEG-H 디코더 없음 | P63-09 |
| `audio.codecs.mp4.ec3` | No | 미구현 | AC-3·E-AC-3·AC-4·MPEG-H 디코더 없음 | P63-09 |
| `audio.codecs.mp4.ac4` | No | 미구현 | AC-3·E-AC-3·AC-4·MPEG-H 디코더 없음 | P63-09 |
| `audio.codecs.mp4.mhm_x` | No | 미구현 | AC-3·E-AC-3·AC-4·MPEG-H 디코더 없음 | P63-09 |
| `audio.codecs.flac` | No | 실제 차이 | audio/flac이 "maybe"(FLAC 디코더 있음). audio/mp4; codecs="flac" 미지원 | P63-03-b |
| `streaming.mediasource` | Yes | 검증 완료 | WebM과 조각화 MP4의 지원 코덱에 증분 재생을 연결 | P63-08-b |
| `streaming.eme` | No | 검증 완료 | 2026-12-15 두 구성 모두 Yes, 실제 Clear Key CBCS 복호 확인 | P63-08-c |
| `streaming.type.dash` | No | 검증 완료 | 2026-12-16 두 구성에서 Yes, MP4 FLAC과 선택 WebM 재생 확인 | P63-08-d |
| `streaming.type.hls` | No | 검증 완료 | 2026-12-16 두 구성에서 Yes, MP4 FLAC과 패킹 MP3 재생 확인 | P63-08-d |
| `streaming.video.codecs` | No | 미구현(묶음) | 하위 항목 참조 | P63-08-b |
| `streaming.video.codecs.mp4.h264` | No | 사용자 명시 미지원 | H.264/H.265 비디오 | 제외(EXC-01) |
| `streaming.video.codecs.mp4.h265` | No | 사용자 명시 미지원 | H.264/H.265 비디오 | 제외(EXC-01) |
| `streaming.video.codecs.ts.h264` | No | 사용자 명시 미지원 | H.264/H.265 비디오 | 제외(EXC-01) |
| `streaming.video.codecs.ts.h265` | No | 사용자 명시 미지원 | H.264/H.265 비디오 | 제외(EXC-01) |
| `streaming.video.codecs.webm.vp8` | 모듈 활성 시 Yes | 검증 완료 | 선택 모듈의 VP8 재생 | P63-08-b |
| `streaming.video.codecs.webm.vp9` | 모듈 활성 시 Yes | 검증 완료 | 선택 모듈의 VP9 재생 | P63-08-b |
| `streaming.video.codecs.webm.av1` | 모듈 활성 시 Yes | 검증 완료 | 선택 모듈의 AV1 재생 | P63-08-b |
| `streaming.audio.codecs` | No | 미구현 | MediaSource 없음 | P63-08-b |
| `streaming.audio.codecs.mp4.aac` | No | 미구현 | MediaSource 없음 | P63-08-b |
| `streaming.audio.codecs.mp4.ac3` | No | 미구현 | MediaSource 없음 | P63-08-b |
| `streaming.audio.codecs.mp4.ec3` | No | 미구현 | MediaSource 없음 | P63-08-b |
| `streaming.audio.codecs.ts.aac` | No | 미구현 | MediaSource 없음 | P63-08-b |
| `streaming.audio.codecs.ts.ac3` | No | 미구현 | MediaSource 없음 | P63-08-b |
| `streaming.audio.codecs.ts.ec3` | No | 미구현 | MediaSource 없음 | P63-08-b |
| `streaming.audio.codecs.webm.vorbis` | Yes | 검증 완료 | WebM Vorbis 스트림 | P63-08-b |
| `streaming.audio.codecs.webm.opus` | Yes | 검증 완료 | WebM Opus 스트림 | P63-08-b |
| `svg.image` | No | 결함+data: 스킴 | data: 이미지 차단(사용자 명시). blob:으로는 불러오지만 img.width/height가 0(naturalWidth 42) | P63-03-a, P63-13-b |
| `svg.foreignobject` | Yes | 구현 | SVGForeignObjectElement 기하와 HTML/CSS 스냅샷 그리기 | P63-10-a |
| `svg.filters` | Yes | 구현 | SVGFE* 필터 DOM과 기존 필터의 재그리기 검증 | P63-10-b |
| `canvas.hittest` | Yes | 구현 | 2015 Canvas 2D 히트 영역과 MouseEvent.region. JRE 6 Swing 클릭 검증 | P63-13-h |
| `canvas.jpegxr` | No | 미구현 | toDataURL("image/vnd.ms-photo") 인코더 없음 | P63-05-c |
| `canvas.webp` | No | 미구현 | toDataURL("image/webp")가 PNG로 대체 | P63-05-d |
| `canvas.webpLoad` | No | data: 스킴 | blob:으로 같은 WebP 디코드 성공. 사이트가 data: URL로 감지 | P63-13-b |
| `canvas.jxl` | No | 미구현+data: 스킴 | JPEG XL 디코더 없음(blob:도 error) | P63-05-a, P63-13-b |
| `canvas.avif` | No | data: 스킴 | blob:으로 같은 AVIF 디코드 성공. 사이트가 data: URL로 감지 | P63-13-b |
| `canvas.heic` | No | 미구현+data: 스킴 | HEIC 디코더 없음(blob:도 error) | P63-05-b, P63-13-b |
| `3d.webgl` | No | 사용자 명시 미지원 | 3D 가속·WebGL·WebGPU(WebVR/WebXR은 WebGL 렌더링 전제) | 제외(EXC-02) |
| `3d.webgl2` | No | 사용자 명시 미지원 | 3D 가속·WebGL·WebGPU(WebVR/WebXR은 WebGL 렌더링 전제) | 제외(EXC-02) |
| `3d.webgpu` | No | 사용자 명시 미지원 | 3D 가속·WebGL·WebGPU(WebVR/WebXR은 WebGL 렌더링 전제) | 제외(EXC-02) |
| `3d.webvr` | No | 사용자 명시 미지원 | 3D 가속·WebGL·WebGPU(WebVR/WebXR은 WebGL 렌더링 전제) | 제외(EXC-02) |
| `3d.webxr` | No | 사용자 명시 미지원 | 3D 가속·WebGL·WebGPU(WebVR/WebXR은 WebGL 렌더링 전제) | 제외(EXC-02) |
| `offscreen.context` | No | 미구현 | getContext("bitmaprenderer") null. EXC-02가 2D인 ImageBitmapRenderingContext를 3D 예외로 잘못 분류 | P63-05-e |
| `offscreen.2d` | No | 사이트 비규격 검사(구현 대상) | OffscreenCanvas 2D 구현됨. 규격상 OffscreenCanvasRenderingContext2D인데 사이트는 instanceof CanvasRenderingContext2D 검사 | P63-13-i |
| `offscreen.webgl` | No | 사용자 명시 미지원 | WebGL | 제외(EXC-02) |
| `offline.serviceWorkers` | No | 미구현 | navigator.serviceWorker 없음 | P63-11-b |
| `offline.pushMessages` | No | Java 한계(제외) | PushManager 없음. 푸시 서비스 필요 | EXC-17 |
| `storage.indexedDB.basic` | No | 미구현 | indexedDB 없음 | P63-11-a |
| `storage.indexedDB.blob` | No | 미구현 | indexedDB 없음 | P63-11-a |
| `storage.indexedDB.arraybuffer` | No | 미구현 | indexedDB 없음 | P63-11-a |
| `storage.sqlDatabase` | No | 사용자 명시 미지원 | `window.openDatabase` 미노출. IndexedDB 지원 시 배점에서 빠짐 | P63-13-j, EXC-18 |
| `files.getFileSystem` | 기본 No / 활성 Yes | 기본 비활성 | `navigator.getFileSystem`을 Java 호스트 활성 구성에서 검증 | P63-13-k |
| `files.fileSystem` | 기본 No / 활성 Yes | 기본 비활성 | `window.requestFileSystem`과 활성 구성의 실제 파일 작업을 검증 | P63-13-k |
| `scripting.es6.i18n` | No | 미구현 | Intl 없음(EXC-16) | P63-13-g |

## 6. 재현

```sh
mvn -B -o -Pdesktop-video,desktop-pdf package
tools/html5test/build.sh
tools/html5test/run.sh --out build/html5test/component
tools/html5test/run.sh --video --out build/html5test/component-video --probe <확인 식 파일>
tools/html5test/run.sh --mode desktop --home build/html5test/home --out build/html5test/desktop
```

확인 식 파일에는 위 3절의 API 존재 확인, `blob:` 이미지 적재(사이트 `engine.js`의 base64 자료를 `Blob`으로 바꿔 `img.src`에 지정), `canPlayType` 값을 한 줄씩 적었다. 사이트의 스크립트와 자료는 저장소에 복사하지 않았다.

## 7. 사용자 결정(2026-12-14)

1. **User-Agent**: User-Agent는 항상 `swingwebpanel/<메이저>.<마이너> (<운영체제 정보>)`로 시작한다(예: `swingwebpanel/0.4 (Windows NT 10.0; Win64; x64)`). 버전과 운영체제 정보는 실행 환경에서 구한다. `setUserAgent`로 지정한 값은 앞부분 뒤에 공백 하나를 두고 붙는 `<추가사항>`이며 기본값은 빈 문자열이다. 앞부분은 바꿀 수 없고 `getUserAgent()`는 `<추가사항>`만 반환한다. 사용자가 상단 "목표 - 지원 기능"의 두 메서드 설명을 이 정책으로 고쳤다(P63-13-a). JRE 6u45와 7u80은 이 PC(Windows 11)에서 각각 `Windows 8`·`6.2`, `Windows 8.1`·`6.3`을 보고하고 JRE 8u202 이상은 `Windows 10`·`10.0`을 보고했다. 따라서 Java 6·7에서는 실제 Windows 버전을 따로 구해야 한다.
2. **URL 스킴**: `data:`와 `javascript:`를 지원 스킴에 추가한다(P63-13-b·c). 사용자가 상단 "목표 - 지원 기능"의 지원 스킴 목록에 두 스킴을 직접 추가했다.
3. **장치·외부 서비스 API**: Java 한계로 제외한다(기능 표 EXC-17).
4. **기존 예외와 폐기·비규격 감지 항목**: 음성 합성·인식, `Intl`, 캔버스 히트 영역, OffscreenCanvas 2D의 `instanceof` 호환을 P63-13-e~i로 추적한다. Web SQL 및 FileSystem API에는 12월 15일의 아래 결정을 적용한다.
5. **이미지 형식**: JPEG XL, HEIC, JPEG XR을 구현 대상에 넣는다(P63-05).
6. **데스크톱 비디오**: 비디오 모듈을 사용할 수 있으면 비디오 재생 설정을 기본으로 켠다(P63-02).

사용자가 지정한 미지원 항목과 EXC-17의 장치·외부 서비스 API 행은 No로 남는다. `security.authentication`은 사이트가 `navigator.credentials`만 검사하므로 Credential Management를 구현하면 통과로 표시될 수 있다.

### Web SQL과 FileSystem API 정책 (2026-12-15)

Web SQL은 미지원으로 확정했다(P63-13-j). FileSystem API는 호스트가 Java 메서드로 켤 수 있게 구현하며 기본값은 비활성이다(P63-13-k). HTML5test 엔진 9와 W3C 자료를 `tools/webfetch`로 JRE 25에서 2026-12-15에 조회했다. 레거시 디렉터리·파일 동작은 2012년 작업 초안을 기준으로 하고, 2014년 노트에 작업 중단이 기록되어 있다. [HTML5test 검사 코드](https://html5test.co/scripts/9/engine.js) [2012년 작업 초안](https://www.w3.org/TR/2012/WD-file-system-api-20120417/) [2014년 중단 노트](https://www.w3.org/TR/2014/NOTE-file-system-api-20140424/)

JRE 6u45 데스크톱 기본 실행에서 세 행이 모두 No였다. 같은 페이지에서 `openDatabase`와 `openDatabaseSync`, `requestFileSystem`과 `webkitRequestFileSystem`, `navigator.getFileSystem`, `resolveLocalFileSystemURL`이 모두 `undefined`임을 확인했다(`build/p63-filesystem-default/`). FileSystem API 활성 구성에서는 두 파일 시스템 행과 실제 파일 읽기·쓰기를 검증한다.

2026-12-16의 완료 재검사에서 JRE 6u45 기본 컴포넌트·기본 데스크톱은 두 행 모두 No였고 `--file-system` 컴포넌트에서는 두 행 모두 Yes였다. 세 구성의 점수는 476/588이었다. 활성 페이지의 확인 식으로 파일을 생성해 `P63 FileSystem` 문자열을 쓰고 다시 읽은 뒤 삭제했다. `navigator.getFileSystem()`이 같은 임시 루트를 반환했고, 기본 구성에서 두 진입점은 `undefined`였다. 보고서: `build/p63-13-k-component/`, `build/p63-13-k-enabled/`, `build/p63-13-k-desktop/`.

## 8. 데이터 URL 구현 확인(2026-12-15)

JRE 6u45의 새 데스크톱 설정에서 415/588점을 얻었다. `svg.image`, `canvas.webpLoad`, `canvas.avif`가 모두 Yes였다. 같은 실행의 `canvas.jxl`과 `canvas.heic`는 개별 디코더 작업에서 추적한다. 보고서는 `build/p63-13-b-html5test/report.tsv`에 있다.

Maven의 `-Dtest.filter=DataUrl` 전용 시험 7건에서 하위 리소스, 가져오기, 불투명 프레임·워커, 다운로드, CSP와 문자 해석을 검증했다. 근거 자료는 RFC 2397(1998-08), WHATWG Fetch의 data URL 처리기(서버 수정일 2026-12-08), MDN의 페이지 시작 최상위 이동 설명이다. 저장소의 `tools/webfetch`를 JRE 25로 실행해 2026-12-15에 열었다. [RFC 2397](https://www.rfc-editor.org/rfc/rfc2397), [Fetch의 data URL 처리기](https://fetch.spec.whatwg.org/#data-url-processor), [MDN의 data URL 정책](https://developer.mozilla.org/en-US/docs/Web/URI/Reference/Schemes/data#security_issues)

## 9. HEVC 배포 권리 확인(2026-12-15)

P63-05-b가 제안한 HEIC 지원에는 HEVC Main·Main Still Picture 복호기가 필요하다. H.265 (01/2026) 규격 PDF는 공개 열람할 수 있다. ITU·ISO·IEC 공동 특허 정책에 따르면 실시 라이선스와 사용료의 조건은 당사자가 정한다. ITU의 H.265 특허 선언 목록은 신고 자료이며 특허 범위나 목록의 완전성을 보증하지 않는다. [ITU H.265 (01/2026)](https://www.itu.int/rec/T-REC-H.265-202601-I/en) [ITU·ISO·IEC 공동 특허 정책](https://www.itu.int/ITU-T/dbase/patent/patent-policy.html) [H.265 특허 선언](https://www.itu.int/ITU-T/recommendations/related_ps.aspx?id_prod=11885)

HEVC Advance는 소프트웨어에 들어 있는 HEVC 디코더도 라이선스 대상으로 설명한다. FAQ에 따르면 무료 다운로드 HEVC 소프트웨어에도 일반적으로 라이선스가 필요하고 예외는 제품별로 문의하도록 안내한다. 종전 Via LA의 HEVC/VVC 프로그램은 Access Advance의 VCL Advance로 이전했다. 공개 설명에서 순수 Java로 독립 작성한 정지영상 전용 디코더를 무료 JAR과 데스크톱 앱으로 배포하는 방식에 적용되는 면제를 확인하지 못했다. 검토 기준은 2026-12-15의 프로그램 설명과 FAQ이다. [HEVC Advance 적용 범위](https://accessadvance.com/topic-what-do-we-license/) [무료 소프트웨어 FAQ](https://accessadvance.com/faq/) [VCL Advance](https://accessadvance.com/licensing-programs/vcl-advance/)

일단 P63-05-b는 보류한다. 재개 판단에는 정지영상 전용 복호와 무료 바이너리 배포, 배포 지역, 제3자의 재배포 범위에 맞는 라이선스 확인이 필요하다. HEIF는 컨테이너이며 프로젝트에서 검증한 AVIF는 그 안에 AV1 이미지를 담는다. 이번 보류는 HEVC로 부호화한 이미지 대상이다. `canvas.heic`는 No로 추적한다. [AOM AVIF v1.2.0](https://aomediacodec.github.io/av1-avif/v1.2.0.html)

위의 ITU와 Access Advance 공개 페이지는 `tools/webfetch`를 JRE 25로 실행해 2026-12-15에 확인했다.

## 10. JPEG XR 태그 기반 파일 구조(2026-12-15)

ITU-T T.832 (06/2019) 부속서 A의 첫 이미지 디렉터리를 Java로 해석했다. 기본·별도 알파 스트림의 범위와 파일 표지를 검사한다. 파일 크기와 화면 치수에 기존 복호 한도를 적용한다. Microsoft Community Promise는 T.832 등을 대상 규격에 포함한다. 규격과 적용 약속을 `tools/webfetch` 및 JRE 25로 조회했고 구현은 규격으로부터 작성했다. [ITU-T T.832](https://www.itu.int/rec/T-REC-T.832-201906-I/en) [Microsoft Community Promise](https://learn.microsoft.com/en-us/openspecs/dev_center/ms-devcentlp/8b8d1b7a-a10a-4667-9558-6d9c43adf60d)

`browser/src/test/resources/media/image/jpegxr/wic-bgra-lossless.wdp`는 Windows Imaging Component의 `WmpBitmapEncoder`가 2026-12-15에 생성한 2×2 무손실 32비트 BGRA 자료이다. 원본 화소는 좌상단부터 빨강·녹색·파랑·흰색이며 흰색의 알파는 127이다. 원본 JXR 바이트 661개의 SHA-256은 `40d30c036a76e20b6c65d9f151532e4dcb45213352a124854249feed1a3a92e6`이다. 제품과 시험 실행은 해당 인코더에 의존하지 않는다. ITU의 적합성 자료 안내는 새 테스트 신호 앱으로 연결된다. [ITU-T T.834](https://www.itu.int/rec/T-REC-T.834-201410-I/en)

`wic-gray-dc.wdp`는 같은 인코더로 만든 32×32 회색 영상을 압축 영역에서 `ImageDataDiscardLevel=3`으로 다시 저장한 DC 전용 파일이다. 입력의 16×16 사분면 밝기는 좌상단부터 26, 92, 128, 241이다. 생성 파일 189바이트의 SHA-256은 `fd81cebce8ad8e1cb2c89a2ff048b536086c7ac734586a94d48babacfe1d1601`이다. 이 자료는 주파수 패킷의 DC 잔차와 타일 내 예측 과정에 사용한다. [WIC HD Photo 인코더 옵션](https://learn.microsoft.com/en-us/windows/win32/wic/hdphoto-format-overview#imagedatadiscard-option)

`wic-gray-dc-unfiltered.wdp`는 같은 데이터에서 겹침 모드 필드(파일 오프셋 `0x9f`)를 `0x45`에서 `0x44`로 바꿔 모드 0의 복호 경로를 검증한다. WIC로 이 파일을 다시 읽어 16×16 사분면의 회색값이 각각 56, 102, 128, 209임을 확인했다. 이 파일의 SHA-256은 `37e939749279ec7123b46a6396b80d222614630ce08fffbc6eb53fa49b755fba`이다. JRE 6u45에서 화소 1,024개가 모두 일치하며 CSS 이미지와 두 가지 캔버스 접근도 확인했다.

겹침 모드 1은 WIC로 원본 `wic-gray-dc.wdp`를 다시 읽은 1,024바이트 Gray8 자료와 비교했다. 여백이 있는 47×29 영상은 WIC 겹침 수준 1에서 좌상단 21을 기준으로 매크로블록 열마다 43, 행마다 80을 더한 회색 입력을 인코딩한 뒤 다시 `ImageDataDiscardLevel=3`을 적용했다. `wic-gray-padded-dc.wdp`와 WIC의 출력 `wic-gray-padded-dc.raw`의 SHA-256은 각각 `b5b8e96d2986148accc8b4bc378aa916fb7a2703a00cbda0498e8f0c2a70147b`, `fcd53defa88c0847310092288d7c02e36c84917f78eaa1e029ed4d7392b90317`이다. 두 영상의 화소 2,387개를 JRE 6u45에서 모두 대조했다. 인접 타일 경계와 교차 지점은 합성 두 행·두 열 평면에서 별도로 검증했다.

겹침 모드 2를 확인하는 `wic-gray-padded-dc-mode2.wdp`는 같은 47×29 DC 스트림의 겹침 모드(파일 오프셋 `0x9f`)를 `0x45`에서 `0x46`으로 바꾸었다. WIC의 압축 영역 재저장이 이 회색 DC 전용 파일에 모드 1을 기록하므로 필드만 고친 입력을 WIC로 다시 읽어 독립 화소 비교 자료를 만들었다. WDP와 Gray8 출력의 SHA-256은 각각 `5d335091e1160718ffa3d5050bfd5dec241c36379a090088470bad32be532ea7`, `2e06ffdbd4eb6d2822516388254e4860c106b216606a1b870ef262de64826f71`이며 1,363개 화소가 JRE 6u45 출력과 일치했다.

저역 자료는 36×35 Gray8의 4×4 블록 좌표 `bx, by`에서 `(37 + 11*bx + 17*by + 3*(bx/2)*(by/2)) & 255`를 입력하고 WIC의 `QualityLevel=1`, `OverlapLevel=0`으로 인코딩한 뒤 압축 영역에서 `ImageDataDiscardLevel=2`로 저장했다. 주파수 전용 패킷(`wic-gray-lp-freq.wdp`), 공간 매크로블록(`wic-gray-lp-spatial.wdp`)의 SHA-256은 각각 `b23141d6c62e418618eb052ef75518ecac040c43f4c652382ddba6b68d16fbbd`, `137e2230279179e95ab3a31a186065bc9e6958888f069e3e72da82a3665aa695`이다. 두 파일을 WIC로 읽은 Gray8 화소가 동일해 `wic-gray-lp.raw`에 한 번만 저장했다. 출력 SHA-256은 `eaafd6a1579fbcea2501189ec1aa112513ef52c8f12f88540e6543f70fcfc302`이며 JRE 6u45에서 두 경로의 화소 1,260개씩을 대조했다.

고역 블록 패턴 예제 `wic-gray-full-freq.wdp`는 WIC의 주파수 순서, `QualityLevel=1`, `OverlapLevel=0`으로 저장한 35×34 Gray8 전체 밴드 파일이다. 4×4 블록 좌표 `bx, by`에서 `(bx+2*by)%3 == 0`인 블록은 일정한 밝기를 주고 나머지 블록은 가로·세로 변화량을 추가했다. 첫 매크로블록의 고역 마스크 `0x6BD6`은 변동을 넣은 블록의 위치와 일치한다. 파일 SHA-256은 `baf06b25e24fe48f58ebfc8161ee9a5dd2b8223fd1c1fe35eccce8be1bbcd039`이다.

같은 입력을 공간 순서로 저장한 `wic-gray-full-spatial.wdp`의 SHA-256은 `1aaa72d39e297f55e02dcf1473a03d2ee4a437cb12acd5b95fb12691b1f697f6`이다. WIC가 복원한 두 파일의 동일 화소는 `wic-gray-full.raw`에 저장했다(SHA-256 `6c5f8a1da3e3ddeee0f865cacb45444d994f57e5e6a75c71de1c0b1119259cbf`).

활성 플렉스비트를 확인하기 위해 `System.Random(903)`의 0~255 입력으로 만든 48×37 Gray8 영상을 WIC의 `QualityLevel=17`, `OverlapLevel=2`, 주파수 순서로 저장했다. `wic-gray-noise-full.wdp`와 독립 화소 자료 `wic-gray-noise-full.raw`의 SHA-256은 각각 `56ae50d60adef90048a0422feadbdce740ff2a50ea9b0489a3cd6d1dd4948282`, `81af8b76ec5586c2ea38a3f511e9d333de2e213df1ee7c71fb80e4b0c1c13ffd`이다. 같은 입력에서 `ImageDataDiscardLevel=1`을 적용한 `wic-gray-noise-noflex.wdp`와 독립 화소 자료 `wic-gray-noise-noflex.raw`의 SHA-256은 각각 `a4395a272063c9a8a69aa3f5a8c1af6622f77fa6f3f1d7e638724d3f36646f78`, `433c26375e9ffc75fd95f709e97d7465c569e2d4dcb373772f277bbe58f175ac`이다. JRE 6u45에서 네 파일의 표시 화소 5,932개를 모두 대조했다.

`wic-bgra-dc.wdp`는 34×31 BGRA에서 16×16 블록마다 색·알파가 바뀌는 입력을 WIC로 8비트 YUV444 주파수 스트림과 별도 알파 스트림으로 저장하고 압축 영역에서 색·알파에 각각 `ImageDataDiscardLevel=3`, `AlphaDataDiscardLevel=3`을 적용했다. WIC에서 같은 파일을 복호한 `wic-bgra-dc.raw`와 JRE 6u45 출력은 1,054개 화소의 색과 알파가 모두 일치한다. WDP와 BGRA 자료의 SHA-256은 각각 `487dddaae145d576aa1e13ab47cdedfd1c91fbe247529a3c456a46254e4b5d11`, `4f3ef01aa0be68fec98ccd978d21d4a57c4ab9de3c5d12bf12c8d97f162e82a4`이다.

YUV444 저역 예제는 가로·세로로 색과 알파가 변하는 35×33 BGRA 자료를 WIC의 `QualityLevel=1`, `AlphaQualityLevel=1`, `OverlapLevel=0`으로 저장하고 색·알파에 각각 `ImageDataDiscardLevel=2`, `AlphaDataDiscardLevel=2`를 적용했다. 주파수 파일 `wic-bgra-lp-freq.wdp`과 공간 파일 `wic-bgra-lp-spatial.wdp`의 SHA-256은 각각 `fb42e0bcb352b9192634361c5ad1028ac7107a9d6814e1580268f729f5129be8`, `b8743add9098e7fa849540db6f69ea8d18ae67e5c1b2d0b8af5f622d841d2c7e`이다. 두 파일의 WIC 복호 출력이 같아 화소 기준은 `wic-bgra-lp.raw`에 한 번만 저장했다(SHA-256 `a7d98abfbcf47f8156ab4fd3b033d19d316362b6b90d3833e00fd2d1f23f278f`).

동일 입력에서 대역을 버리기 전의 WIC 자료 `wic-bgra-full-freq.wdp`, `wic-bgra-full-spatial.wdp`에는 색과 별도 알파의 모든 대역이 포함된다. SHA-256은 각각 `086eef7a6cc097f5753619553031ab1adce78c71a0920636cb5cbcef9dab5735`, `266fa47bac4053cf58d8f3863b39941006960274119babafacf8cbbcbb7af405`이며, WIC 복호 화소 `wic-bgra-full.raw`의 SHA-256은 `72c4c5fba45c4ca1593327b0713635e886bc7e4d6ef9fc0b7787273429edd2e8`이다.

손실 BGR 예제는 `System.Random(127).NextBytes`로 채운 49×37 입력을 WIC에서 YUV444, `QualityLevel=23`, `OverlapLevel=2`, 주파수 순서로 저장했다. `wic-bgr-lossy-full.wdp`와 WIC가 불투명 BGRA로 복원한 `wic-bgr-lossy-full.raw`의 SHA-256은 각각 `e54e2cd002c6f01d56d6a52fef4663910172aef851a14aeacd74b7e3d69b6528`, `8fe24369fcafd72beef1028ab544f56be182acb7681bac99480e19eb81fcc6cc`이다. JRE 6u45의 표시 화소 전체와 일치한다.

교차 알파 예제는 색과 알파가 변하는 25×32 BGRA·PBGRA를 WIC의 `QualityLevel=1`, `AlphaQualityLevel=1`, `OverlapLevel=0`, `InterleavedAlpha=true`로 공간 및 주파수 순서에 각각 저장했다. `wic-inline-bgra-freq.wdp`, `wic-inline-bgra-spatial.wdp`의 SHA-256은 `c68d8797aca48756c221bdf147bb23c01fc92ea7430ce591aa01bd5b95bc955c`, `140ea6483e8afad766c7a523992d849aca0159851e82b9196f09c9913b47bd5d`이며, `wic-inline-pbgra-freq.wdp`, `wic-inline-pbgra-spatial.wdp`의 SHA-256은 `793b1cf56017ce66a03ece37d3baffda70902847197c10c59042286f6a1fe093`, `756fd9d2cfd3804524607d683711797f9d848807af7cb3365f99c08aab905449`이다. WIC 복호 후 사전 곱셈이 없는 BGRA로 변환해 두 기준 파일을 만들었다. `wic-inline-bgra.raw`와 `wic-inline-pbgra.raw`의 SHA-256은 `fcb37a80fd9278cb0de92a5547d4606ece54e83750a66605941cafc4e3c929e5`, `9356efcd9f4c6f74e4c6288add0f8b07ce3e68d26106c0b3341551e18440aa81`이며, 전체 3,200 화소를 JRE 6u45에서 대조했다.

YUV420·YUV422 DC 예제는 WIC에서 가로·세로 색이 변하는 49×37 BGR을 `QualityLevel=21`, `SubsamplingLevel=1`·`2`, `OverlapLevel=1`로 저장하고 압축 영역에서 같은 양자화와 서브샘플링을 지정하여 `ImageDataDiscardLevel=3`으로 다시 저장했다. WDP의 SHA-256은 각각 `b58bed7b9f21cac29a33b0be4ea6fc711d7d93c7a76886753cbe7063dc57eb81`, `19409716adcb0bbe705cae00da670b641f2f6af5bfc49998cbde31c7b1e41382`이다. 독립 WIC의 BGRA 두 자료와 비교한 최대 채널 차이는 각각 5와 3이었다. T.832 표 181의 두 탭 확대는 허용 예시이며, 규격이 지정한 위치와 가장자리 계산을 별도 검증했다. 일정한 BGR(84, 115, 202)을 입력한 18×17 두 WDP는 같은 서브샘플링 설정의 DC 저장본에서 겹침 모드를 0으로 고쳐 만들었다. 두 파일의 출력은 모두 WIC의 ARGB `0xffb37762`와 일치했다.

같은 입력을 `ImageDataDiscardLevel=2`로 저장한 `wic-yuv420-lp.wdp`, `wic-yuv422-lp.wdp`의 SHA-256은 각각 `98723ba9fbbdb1fa34c959bff7d5f6a22b2fd4daccc3c0889285641cbbc6aa3e`, `c22acbff31ec8db5625b3191f29a7c89f6c690746095adeed9ab1601afbe7256`이다. JRE 6u45에서 두 파일의 표시 화소를 WIC와 대조했으며 최대 채널 편차는 각각 14와 8이었다.

전체 밴드 49×37 WIC 출력의 스트림 헤더에서 색차 중심을 0으로 지정한 `wic-yuv420-full-cosited.wdp`, `wic-yuv422-full-cosited.wdp`의 SHA-256은 각각 `13a1e558c4b269b5bf84f1b612f15b8cdbf92bbbdda67dc3c2339e28a509a1fd`, `c523e561087a91dec53c11d725501dd4d5702b4c3488c9d58ee65c0c5e14b24a`이다. Microsoft JxrDecApp(2013)에서 `-i <원본> -o <BMP> -c 0`으로 복호한 RGB에 불투명 알파를 넣어 기준 BGRA를 만들었다. 이 외부 참조의 두 파일에서 기존 중심 2와 변경한 중심 0의 BMP가 같음을 확인했다. `jxrlib-yuv420-full-cosited.raw`, `jxrlib-yuv422-full-cosited.raw`의 SHA-256은 각각 `a903ed7b3aaf73f11da497b157728d334665cad1eac4b084cdf5a9375073d898`, `89539062cb2617308e5d0d2046f3383f6c267dfddaee50b43f3d97d7731b4570`이며 화소 3,626개가 JRE 6u45 출력과 일치했다.

겹침 모드 2 시험 자료는 `System.Random(613).NextBytes`의 63×61 BGR을 WIC에서 주파수 순서, `QualityLevel=21`, 가로·세로 타일 분할 2로 저장하고 색차 중심을 0으로 지정했다. YUV420의 하드 타일 표시를 켠 `wic-yuv420-mode2-hard.wdp`와 소프트 타일 YUV422 `wic-yuv422-mode2-soft.wdp`의 SHA-256은 각각 `0b28dc45f5fc5585d490b7e4ba0d288bd2752cdf9fd9f030b6fa1bb7b65b5978`, `98db82cfd24e125ed885eda2f6e4f6935e8c8a5e5afd77555b5c0fd9172e5954`이다. 두 JxrDecApp BGRA 결과와 7,686개 화소가 일치했다.

같은 형식의 31×29 YUV420·YUV422 하드 타일에서는 타일 폭이 매크로블록 하나여서 T.832 표 154·155 코너 처리와 JxrDecApp의 화소 결과에 차이가 있다. 동일 계수로 모드 1을 지정하면 참조 복호기와 일치한다. JxrDecApp에서 쓰는 `strInvTransform.c`의 좁은 하드 타일 모서리 보정 분기와 대조했으며, 검증되지 않은 모드 2 배치는 미지원으로 분류했다. 31×29 거부 시험 파일의 SHA-256은 `e0784fac20a19c1191108d8c5cf2ec1057e753991ba157230d93ca8f8310e8a4`이다. [jxrlib 참조 소스, 2026-12-15 조회](https://github.com/4creators/jxrlib/blob/master/image/decode/strInvTransform.c)

2026-12-15에 T.834 (10/2014) 공개 적합성 묶음을 찾아 `tools/webfetch`·JRE 25로 조회했다. 61,448,825바이트 ZIP의 SHA-256은 `c066c5e24a212f3bb09eaf235cf21359754ffbb747d9fedc620e09629ca2a55d`이다. 모드 2와 4:2:0·4:2:2가 함께 쓰인 하드 타일 파일 여덟 개는 모두 타일 너비가 매크로블록 두 개다. `Hard_Tile_Boundaries`의 Seattle 64×64 공간·주파수 파일에서 두 양자화 조건을 복호해 JxrDecApp `-c 0`의 32,768화소와 대조했다. 이 묶음에는 너비 한 매크로블록인 해당 배치가 없다. ITU 파일은 로컬 검증에 사용했다. [ITU-T T.834 (10/2014)](https://www.itu.int/rec/T-REC-T.834-201410-I/en) [시험 자료 목록](https://www.itu.int/myworkspace/t-signals/vectors?val=32)

2026-12-16에 T.832 (06/2019) §8.3.25를 확인했다. YUV420·YUV422, 겹침 모드 2 및 하드 타일을 모두 사용하면 스트림에 기록한 타일 폭과 영상 치수에서 계산한 마지막 타일 폭이 각각 두 매크로블록 이상이어야 한다. 이 조건에서 한 매크로블록 폭은 손상으로 분류한다. 두 폭의 거부 경로와 적합한 하드·소프트 타일 기준 화소를 포함한 JPEG XR JRE 6u45 회귀 74건을 통과했다. [ITU-T T.832 §8.3.25](https://www.itu.int/rec/T-REC-T.832-201906-I/en)

깊이 시험 자료 `wic-depth-*.wdp`는 좌표마다 표본을 바꾼 19×17 BlackWhite, Gray16, Rgb48, Rgba64, Prgba64, Bgr555, Bgr565, Bgr101010을 WIC에서 무손실·주파수 순서로 인코딩했다. WIC 복호에서 원래 형식의 표본을 추출해서 16비트는 상위 8비트를 쓰고 포장 RGB는 채널 범위를 0~255로 반올림했다. Prgba64는 16비트에서 알파의 사전 곱셈을 되돌린 뒤 상위 8비트를 썼다. 이 과정을 거쳐 BGRA로 정리한 `wic-depth-*.raw`와 JRE 6u45에서 모든 표시 화소를 대조했다.

`wic-linear-*.wdp`는 음수와 1보다 큰 값도 담은 21×19 Gray32Float, Rgb128Float, Rgba128Float, Prgba128Float를 WIC에서 무겹침·주파수 순서로 저장한 자료다. WIC가 복원한 원래 32비트 표본을 추출했다. `jpegxr-depth-fixed16.wdp`, `-fixed32.wdp`, `-half.wdp`는 19×17 `wic-depth-gray16.wdp`의 부호화 표본을 각각 s2.13, 시프트 11인 s7.24, IEEE 절반 정밀도로 해석하도록 픽셀 형식과 평면 헤더를 바꾼 자료다. JxrDecApp(2013) `-c 4`·`-c 7`·`-c 5`로 만든 비압축 TIFF에서 원래 숫자 표본을 읽었다. 두 출처의 표본에 알파를 제거하고 필요한 경우 `[0, 1]`로 자른 뒤 정확한 sRGB 식을 적용해 기준 BGRA를 만들었다. JRE 6u45에서 2,565화소의 알파가 일치하고 색 채널은 sRGB 조회 표 반올림 때문에 최대 1 차이를 허용했다. [ITU-T T.832 (06/2019)](https://www.itu.int/rec/T-REC-T.832-201906-I/en)

`jpegxr-rgbe.wdp`는 색마다 서로 다른 지수·가수와 검정을 넣은 23×21 WIC 무손실 RGB48 자료의 헤더를 RGBE로 재구성한 것이다. JxrDecApp `-c 16`이 출력한 Radiance 자료의 8비트 가수에 공유 지수 배율 `2^(E−136)`을 적용하고 sRGB로 변환해 `jpegxr-rgbe.raw`를 작성했다. 색 채널 오차 최대 1 이내로 화소 483개를 비교했다. 일부 채널만 음수인 실험에서 2013 참조 구현이 큰 오른쪽 시프트를 잘라내는 영향으로 0 가수를 1로 남긴 경우가 있었다. 구현은 T.832 표 193의 비음수 큰 시프트에서 0이 되는 결과를 유지한다.

`wic-cmyk32.wdp`는 네 채널에 좌표별 잉크 양을 저장한 23×21의 WIC 무손실 YUVK 파일이다. `jpegxr-cmyk64.wdp`는 출력 깊이와 출력 시프트를 16비트·8로 바꿨다. JxrDecApp `-c 17`·`-c 18`로 만든 비압축 TIFF의 CMYK 원래 표본을 기준으로 사용했다. CMYKDIRECT 두 파일은 각 파일의 출력 색과 픽셀 형식을 DIRECT로 바꿨다. JxrDecApp은 두 파일의 GUID를 지원하지 않아 독립 CMYK TIFF 표본에서 T.832 표 186을 역산해 YUVK를 얻고 표 187의 색판 위치와 바이어스로 CMYKDIRECT 기준을 구했다. JRE 6u45에서 네 파일의 7,728개 잉크 표본이 모두 일치했다.

CMYK 화면 출력은 T.832 부속서 C가 권장하는 지각 변환(`A2B0`)과 SWOP TR 003 기본 프로파일을 사용한다. `SWOP2006_Coated3v2.icc`는 X-Rite 저작물이며 IDEAlliance에서 변경 없이 공유하거나 포함할 수 있게 제공했다. ICC 등록소의 파일과 이용 조건을 `tools/webfetch`·JRE 25로 2026-12-15에 확인했다. 원본 SHA-256은 `27dc90dbeb399b76c0f91a6b387fe30c38939f034d2500712f3c43094be15e3b`이다. `*-display.raw`는 Little CMS에서 잉크 표본의 지각 변환을 적용한 결과다. Java의 4차원 보간이 만든 색 채널 최대 차이는 5였다. `jpegxr-cmyk-profile-alpha.wdp`는 L*=50의 중립색을 내는 검증용 내장 ICC와 독립 WIC Gray8 알파를 담았다. JxrDecApp TIFF에서 얻은 알파와 지정한 중립색에서 계산한 `jpegxr-cmyk-profile-alpha.raw`의 483개 화소가 일치했다. [ICC 등록소](https://registry.color.org/profile-registry/SWOP2006_Coated3v2) [ICC.1:2022 lut16Type](https://www.color.org/specifications/ICC.1-2022-05.pdf#page=68)

`jpegxr-cmyk-profile-mft1.wdp`와 `jpegxr-cmyk-profile-mab.wdp`는 같은 WIC 잉크·알파 스트림에 시험 목적의 ICC를 각각 넣었다. 8비트 표는 시안에 따라 Lab 밝기를 선형으로 바꾼다. mAB 표는 비균일 3×2×2×2 격자, A의 제곱 함수, M의 항등 곡선, 3×3 행렬과 오프셋, B의 1.5승을 거쳐 Lab 밝기를 바꾼다. 각 곡선과 행렬에서 얻는 밝기를 식으로 계산하고 해당 Lab 중립색을 sRGB로 변환하여 화면 기준값을 정했다. 구현의 색은 허용 편차 1 이내였으며 JxrDecApp의 별도 알파는 두 입력에서 모두 일치했다. ICC.1:2022 문서는 `tools/webfetch`와 JRE 25로 2026-12-15에 확인했다. [ICC.1:2022](https://www.color.org/specifications/ICC.1-2022-05.pdf#page=70)

WIC의 23×21 다성분 파일 세 개는 `0x20`의 3채널 8비트, `0x30`의 5색과 교차 알파가 있는 8비트, `0x2B`의 8채널 16비트다. 각 채널의 좌표별 변화가 있는 원래 해상도 표본을 보존했다. 3채널 출력은 그 표본을 sRGB로 표시한다. 알파가 있는 5색과 8색 출력은 처음 네 성분에 SWOP 프로파일의 4축 보간을 독립적으로 계산한 기준과 비교했다. ICC 표시 판단에 쓰지 않는 별색도 WIC 원래 표본과 대조했다.

`jpegxr-ycc*.wdp`는 WIC 부호화 RGB 파일의 출력 식별자를 YCC로 바꾸고 PTM 메타데이터를 지정한 시험 파일이다. WIC·JxrDecApp의 RGB 기준값을 T.832의 정수 색변환으로 원래 YCC 표본에 다시 대응시킨 뒤 부속서 A.7.21.5의 YCgCo·BT.601·BT.709 표시 계산을 적용했다. 별도 알파와 8·10·16비트 및 고정 소수점 16비트 444 출력은 독립 기준과 정확히 일치했다. 균일한 420·422는 WIC RGB 출력에서 중심값으로 되돌릴 때의 역변환 전후 반올림으로 각각 최대 채널 차이 1·2를 허용했다.

16비트 YCC444 파일에 BT.2020 상수 휘도, PQ ICtCp, HLG ICtCp의 PTM 태그를 적용한 세 자료도 작성했다. WIC 원래 RGB48 자료로부터 YCC 표본을 계산하고, 상수 휘도에서는 부호에 따른 색차 배율을, ICtCp에서는 T.832의 두 행렬의 역을 각각 계산했다. PQ 기준 백색 203 cd/m²와 HLG 기준 백색·1000 cd/m² 최고 휘도를 적용한 뒤 원색 변환으로 계산한 기준 출력과 JRE 6u45의 969화소를 색 채널 최대 1 이내로 비교했다.

`jpegxr-icc-gray16.wdp`는 선형 회색 곡선, `jpegxr-icc-rgba64.wdp`와 `jpegxr-icc-ycc444-alpha.wdp`는 D50에 맞춘 Adobe RGB 원색과 선형 곡선을 갖는 검증용 ICC를 넣었다. 원래 WIC 표본 또는 원시 YCC의 행렬을 거쳐 복원한 RGB에 ICC 곡선·색 행렬과 Bradford 백색점 변환을 독립적으로 계산해 기준 BGRA를 작성했다. JRE 6u45의 알파는 일치했고 1,801화소의 색 채널은 허용 편차 1 이내였다.

`jpegxr-icc-rgb-lookup.wdp`는 RGBA64에 3축 LUT16을 넣었고 `jpegxr-icc-5-spot.wdp`와 `jpegxr-icc-8-spot.wdp`는 WIC 다성분 파일에 각각 5축·8축 mAB를 넣었다. 마지막 별색 축에 독립 가중치를 주어 표에 명시된 별색이 화면의 밝기를 바꾸는지 검증했다. ICC의 축 가중합·Lab 중립색을 수식으로 계산한 표시 기준에 1,289개 화소가 허용 차이 1 이내로 일치했으며 알파는 원래 표본과 일치했다.

`JpegXrEncoder`는 매크로블록 내 색과 알파가 균일한 입력을 무손실 JPEG XR로 내보낸다. 273×35 불투명 영상과 별도 알파 영상에서 블록별 RGB를 바꿔 16열 적응 경계와 잘린 우하단을 검증했다. Java 6으로 생성한 389·504바이트 WDP를 JxrDecApp `-c 9`와 `-c 22 -a 2`로 복호해 입력 화소 19,110개와 정확히 대조했다. Swing 페이지에서는 `toDataURL('image/vnd.ms-photo')`, `toBlob(..., 'image/jxr')`, `OffscreenCanvas.convertToBlob({type:'image/vnd.ms-photo'})`의 MIME과 화소를 확인했다. 일반 입력은 저역·고역 인코더가 완성될 때까지 PNG로 대체한다.

전체 대역 인코더가 연결된 뒤 277×35 RGB 및 알파 시험 영상을 생성했다. 앞부분에는 각 축의 예측을 달리하는 줄무늬를, 나머지에는 `Random(6151)`의 임의 표본을 넣었다. Java 6이 만든 40,186·53,470바이트 WDP를 JxrDecApp에서 앞과 같은 방식으로 복호했으며 입력의 19,390개 ARGB 화소와 일치했다. Swing 페이지 시험은 한 블록 안에 서로 다른 색을 그려 일반 전체 대역에서도 세 캔버스 출력 진입점을 확인한다.

품질 0.25에서 같은 277×35 알파 영상이 53,470바이트에서 19,712바이트로 줄었다. Java와 JxrDecApp의 손실 색·알파가 9,695화소에서 일치했으며 원래 알파는 정확히 보존됐다. 품질 1과 미지정·범위 밖 인수는 무손실을 사용한다.

JRE 6u45에서 JPEG XR 전용 Maven 검증 74건과 데스크톱 실행 시험을 통과했다(`build/p63-05-c3-b4-mvn.log`). 실제 HTML5test를 컴포넌트와 새 데스크톱 기본 설정에서 실행했고 두 구성 모두 `canvas.jpegxr`가 Yes, 총점은 415/588이었다(`build/p63-05-c3-html5test-component/`, `build/p63-05-c3-html5test/`).
## AAC 라이선스 조사 (P63-09-a, 2026-12-15)

현재 SwingWebPanel Java 디코더는 ADTS·MP4/M4A의 AAC-LC를 재생한다. HE-AAC에서 복호하는 범위는 저대역 코어이며 SBR과 PS는 구현하지 않았다. 프로젝트의 Apache 2.0 소스 라이선스와 제3자 코덱 특허의 실시·배포 조건은 별개로 확인해야 한다. [AAC-LC 검증 범위](../FEATURE_MATRIX.md#82-오디오)

- Via LA의 현행 AAC 프로그램은 AAC-LC, HE-AAC v1·v2와 추가 프로필을 포함하며 인코더 또는 디코더 제품 개발자·제조사를 대상으로 한다. FAQ에서 AAC 비트스트림의 전송·배포 요금과 디코더 제품 배포의 라이선스를 구분한다. 공개 요금표와 별개로 PC 소프트웨어 가격은 Via LA의 승인을 받은 제품에 적용된다고 설명한다. 이 프로젝트의 무상 JAR에 해당 조건이나 요율이 적용되는지는 공개 자료에서 확인되지 않았다. [Via LA AAC 프로그램 및 FAQ](https://www.via-la.com/licensing-programs/aac/)
- 2020년 SEC에 공개된 특정 사업자의 2017년 양식 계약에는 무상 이전이 `Otherwise Supply` 범위에 포함된다. 개별 계약 사례이며 현행 계약이나 이 프로젝트의 조건을 확정하지 않는다. 연구에서 배포 JAR의 가격이 0이라는 사실만으로 라이선스 적용 여부를 판단할 근거는 확보하지 못했다. [SEC 공개 계약 §1.17·§4](https://www.sec.gov/Archives/edgar/data/1649009/000121390020021035/filename14.htm)
- 최신 공개 목록 링크의 판본은 2026년 3분기다. 풀의 프로필 목록이나 과거 특허의 만료만으로 특정 구현과 국가에 남는 청구항을 판정할 수 없다. 검토 시 실제 지원 도구, 배포·사용 국가, 공개 소스와 JAR의 배포 형태, 다운스트림 재배포를 확인할 필요가 있다. [Via LA AAC 특허 목록 2026년 3분기](https://www.via-la.com/wp-content/uploads/2026/09/26Q3-AAC-Patent-List-website.pdf)

자료 조회는 `tools/webfetch` 및 JRE 25로 수행했다. 사용자 결정에 따라 AAC-LC·HE-AAC를 기본 배포에서 제외하고 기존 복호 코드를 `commercialCodecs`에 이관했다. AAC MIME 및 `mp4a.40.*`의 `canPlayType`은 빈 문자열로 응답한다. MP4의 FLAC은 계속 확인한다. [별도 보관 코덱](../../commercialCodecs/README.md)

## 성능 관찰 및 리소스 시간 (P63-07-g, 2026-12-15)

JRE 6u45에서 컴포넌트와 데스크톱의 실제 HTML5test를 실행했다. 두 구성에서 `resource.performance-observer`가 Yes, 총점이 443/588이다. 원본 보고서는 `build/p63-07-g-html5test-component/report.tsv`와 `build/p63-07-g-html5test-desktop/report.tsv`에 남겼다. 별도 루프백 시험은 실제 응답 시간·본문 크기, 동일 오리진·불투명 응답·CORS와 Timing-Allow-Origin, 관찰자 및 보존 버퍼 이벤트를 검증했다.

기준은 2026-12-15에 `tools/webfetch`와 JRE 25로 조회한 [Performance Timeline](https://www.w3.org/TR/performance-timeline/)(Last-Modified 2025-05-21)과 [Resource Timing](https://www.w3.org/TR/resource-timing/)(Last-Modified 2026-12-11)이다.

## Web Cryptography (P63-07-h, 2026-12-15)

JRE 6u45 실제 컴포넌트와 데스크톱 기본 구성에서 `security.crypto`가 Yes였고 두 총점은 448/588이었다. 같은 사이트 문서에서 다이제스트, HMAC, HKDF·PBKDF2, AES-CBC·CTR·GCM·KW, RSA-OAEP·PSS·PKCS1, 세 곡선 각각의 ECDSA·ECDH를 직접 호출했다. 두 보고서의 알고리즘 시험 17개가 모두 성공했다. 원본 결과는 `build/p63-07-h4-html5test-component/`와 `build/p63-07-h4-html5test-desktop/`에 있다.

AAC 관련 다섯 행은 두 구성 모두 No였다. 일반 재생의 `audio.codecs.aac`, `audio.codecs.m4a.aac`, `audio.codecs.mp4.aac`와 스트리밍의 `streaming.audio.codecs.mp4.aac`, `streaming.audio.codecs.ts.aac`를 확인했다.

## 화면 공유 (P63-07-i, 2026-12-15)

JRE 6u45 실제 컴포넌트와 데스크톱에서 `media.getDisplayMedia`가 Yes였고 두 총점은 453/588이었다. 두 사이트 문서에서 직접 호출한 사용자 활성화 없는 요청은 모두 `InvalidStateError`로 거절됐다. 원본은 `build/p63-07-i2-html5test-component/`와 `build/p63-07-i2-html5test-desktop/`에 있다. 별도 Swing 시험은 실제 선택 창의 취소와 시험이 그린 영역을 Robot으로 읽은 영상 화소, 트랙 설정 및 문서 이동 후 장치 종료를 확인했다.

## 캡처 장치 열거 (P63-07-j, 2026-12-15)

JRE 6u45 실제 컴포넌트·데스크톱 모두 `media.enumerateDevices`가 Yes이고 두 총점이 456/588이었다. 두 사이트의 실제 문서에서 API와 `DeviceChangeEvent`를 확인하고 캡처 전 호출 결과의 레이블과 ID가 비어 있는지 검사했다. 별도 시험은 마이크·카메라 두 종류의 모의 입력으로 권한별 메타데이터와 장치 유실 이벤트를 검증했다. 원본은 `build/p63-07-j2-html5test-component/`와 `build/p63-07-j2-html5test-desktop/`에 있다.

## WebRTC 전송 인터페이스 (P63-07-k, 2026-12-15)

JRE 6u45 실제 컴포넌트·데스크톱의 클래스패스에 선택 TLS JAR을 추가해 확인했다. 두 구성에서 `rtc.objectrtc`가 Yes였고 총점은 456/588이었다. 실제 사이트 스크립트에서 발급한 인증서로 피어를 만들고, `addTransceiver('audio', {direction: 'recvonly'})`가 같은 지문과 수신 방향을 담은 SDP를 만드는 것을 확인했다. 원본은 `build/p63-07-k4-html5test-component/`와 `build/p63-07-k4-html5test-desktop/`에 있다.

## 자격 증명 관리 (P63-07-l, 2026-12-15)

JRE 6u45의 실제 컴포넌트와 데스크톱 기본 구성에서 모두 `security.credential`과 `security.authentication`이 Yes였고 총점은 462/588이었다. 같은 사이트 문서에서 암호 자격 증명 생성과 기본 무인 조회 결과 `null`을 확인했다. 사이트의 인증 행은 `navigator.credentials`를 탐지하며 두 구성에서 `PublicKeyCredential`은 `undefined`다. 원본은 `build/p63-07-l2-component/`와 `build/p63-07-l2-desktop/`에 있다.

## 컨테이너 트랙 시험 자료 (P63-08-a2-a, 2026-12-15)

FFmpeg의 `lavfi sine`로 만든 440 Hz·880 Hz를 다중 트랙으로 묶었다. `flac/dual-tracks.mp4`는 8 kHz FLAC 두 트랙, `opus/dual-tracks.ogg`는 48 kHz Opus 두 논리 스트림, `webm/dual-tracks.webm`은 48 kHz Opus 두 트랙과 `lavfi color`로 만든 32×24 빨강·파랑 VP8 두 트랙으로 구성했다. `ffprobe`로 각 트랙을 확인했다. MP4의 각 `-map 0:a:<번호> -c:a pcm_s16le -f hash -hash sha256` 결과를 `ContainerAudioTest`에서 대조한다.

JRE 6u45의 실제 컴포넌트와 데스크톱 기본 구성은 `video.audiotracks`와 `video.videotracks`가 모두 Yes였고 총점은 466/588이다. 동일한 목록 객체, 빈 목록 및 `TrackEvent`를 별도 스크립트로 확인했다. 선택 모듈 시험의 `selectable-vp8.webm`은 위 WebM에서 `-map 0:v -c:v copy`로 두 영상만 분리했다. 정지 상태의 0.32초에서 Swing으로 그린 빨강·파랑 화소를 대조했다. 원본은 `build/p63-08-a-component/`와 `build/p63-08-a-desktop/`에 있다.

## Media Source 바이트 스트림 자료 (P63-08-b1, 2026-12-15)

`tools/webfetch`와 JRE 25로 W3C Media Source Extensions 2016 권고안과 2026-11-09에 수정된 WebM·ISO BMFF 바이트 스트림을 조회했다. [MSE 권고안](https://www.w3.org/TR/2016/REC-media-source-20161117/) · [WebM 바이트 스트림](https://www.w3.org/TR/mse-byte-stream-format-webm/) · [ISO BMFF 바이트 스트림](https://www.w3.org/TR/mse-byte-stream-format-isobmff/)

`flac/stream-fragments.mp4`는 FFmpeg `lavfi sine=frequency=620:sample_rate=8000:duration=1.05`와 `-c:a flac -strict -2 -movflags +empty_moov+default_base_moof+frag_keyframe -frag_duration 250000`으로 만들었다. `MediaSegmentsTest`는 실제 WebM·MP4를 작은 조각으로 추가하고 경계, 타임스탬프, 입력 잘림·리셋을 확인한다. 조각화 FLAC은 재구성한 8,400 표본을 전체 파일의 직접 복호와 대조했다.

`flac/cenc-ctr.mp4`는 같은 신호를 FFmpeg `-c:a copy -strict -2 -encryption_scheme cenc-aes-ctr -encryption_key 2b7e151628aed2a6abf7158809cf4f3c -encryption_kid 00112233445566778899aabbccddeeff`로 복사해 만들었다. `Mp4EncryptionTest`는 Java 6 AES로 별도 CBCS 조각을 생성하고 CENC 파일의 8,400 표본과 CBCS의 첫 2,048 표본을 독립 FFmpeg PCM16 SHA-256과 대조한다.

JRE 6u45의 컴포넌트 기본, 컴포넌트 선택 비디오 활성 및 데스크톱 기본 설정에서 `streaming.mediasource`·WebM Opus·Vorbis가 Yes였고 세 점수는 471/588이었다. 선택 비디오를 켠 컴포넌트와 비디오를 포함한 데스크톱 실행 JAR에서는 VP8·VP9·AV1 스트리밍 행이 Yes였다. 같은 사이트 문서에서 추가한 MP4 FLAC은 세 구성에서 `ended:1:1.05`를 반환했다. AAC의 MP4와 TS 스트리밍 행은 세 구성 모두 No였다. 원본은 `build/p63-08-b-component/`·`build/p63-08-b-desktop/`·`build/p63-08-b-optional/`에 있다.

별도 Java 6 시험에서 종료 전 PCM, 다음 조각을 추가한 뒤 재생 재개, 영상 VP8 두 트랙의 정지 위치 전환, 별도 FLAC 트랙의 늦은 추가 및 VP9·AV1의 최초 Swing 화면을 확인했다. `late-source-buffer.mp4`는 위 FLAC 시험 자료와 같은 옵션에 870 Hz·0.72초 사인파를 입력했다.

## Clear Key 재생 (P63-08-c, 2026-12-15)

JRE 6u45 기본 컴포넌트와 데스크톱의 실제 HTML5test는 `streaming.eme`가 Yes이며 총점이 각각 471/588이다. 사이트 문서 안에서 CBCS MP4 FLAC을 SourceBuffer로 추가한 검사는 보안 컨텍스트와 `setMediaKeys`, 신뢰 `encrypted` 이벤트와 CENC 키 두 개의 요청 및 0.256초 재생 완료를 확인했다. Widevine 요청은 `NotSupportedError`로 거부됐다. 원본은 `build/p63-08-c3-component/`와 `build/p63-08-c3-desktop/`에 있다.

`EncryptedPlaybackTest`에서 직접 파일의 PCM 해시, 첫 키 대기와 CBCS 중간 키 교체, 한 요소당 키 객체 연결, 문서 종료 시 키 폐기, 교차 오리진 리디렉션의 초기화 정보 가림을 검증했다. 범위와 규격은 기능 표 WEB-33에 기록했다.

## HLS와 MPEG-DASH (P63-08-d, 2026-12-16)

JRE 6u45 기본 컴포넌트와 데스크톱은 실제 HTML5test 두 스트리밍 형식 행이 Yes이며 총점은 각각 471/588이다. 사이트 문서의 별도 HLS·DASH 매니페스트로 추가한 FLAC은 두 형식 모두 `1.05:1`로 끝났다. 매니페스트 일반 유형은 `maybe`, FLAC 선언은 `probably`, AAC 선언은 빈 문자열이었다. 원본은 `build/p63-08-d3-component/`와 `build/p63-08-d3-desktop/`에 있다.

Java 6 시험에서는 HTTP 리디렉션 기준 URL, 분할 범위와 하위 CSP, 탐색한 DASH 문서의 매니페스트 재사용을 확인했다. 선택 영상을 켠 Swing 시험은 DASH WebM의 0.31초 화면에서 선택한 빨강 VP8 트랙의 화소를 대조했다.

## IndexedDB (P63-11-a5, 2026-12-16)

JRE 6u45에서 기본 SwingWebPanel 구성으로 실제 사이트 판 9의 `storage.indexedDB.basic`, `storage.indexedDB.blob`, `storage.indexedDB.arraybuffer` 세 행이 모두 Yes였다. 점수는 501/588이다. 원본은 `build/p63-11-a5-html5test/report.tsv`에 있다.

사이트 감지와 별도로 `IndexedDbIntegrationTest`에서 페이지 및 Worker 요청과 연결 대기, 레코드·인덱스·커서, 파일 재열기 뒤 File과 ArrayBuffer 복원을 검증했다. 선택 TLS 환경에서 RTCCertificate의 만료와 서명기 핸들 보존을 확인했다.

## Service Worker (P63-11-b3-a, 2026-12-16)

JRE 6u45 기본 SwingWebPanel에서 실제 사이트 판 9의 `offline.serviceWorkers`가 Yes이고 총점은 511/588이었다. 원본은 `build/p63-11-b-html5test/report.tsv`에 있다. 로컬 HTTP 시험은 같은 오리진에서 워커를 설치·활성화하고, 기본 서버 경로가 없는 주소의 탐색과 Fetch 요청에 미리 보관한 Cache 응답을 제공하는 것을 확인했다.

## 오디오 코덱 규격 조사 (P63-09-b·c)

2026-12-16에 tools/webfetch와 JRE 25로 ATSC A/52:2018 문서 페이지를 확인했다. 연결된 ATSC PDF 요청은 403이었다. AC-3·E-AC-3의 프레임과 복호 기준을 대조할 수 있는 ETSI TS 102 366 V1.4.1(2017-09) PDF는 공개 응답으로 확보했다. [ATSC A/52](https://www.atsc.org/atsc-documents/a522012-digital-audio-compression-ac-3-e-ac-3-standard-12172012/) [ETSI TS 102 366](https://www.etsi.org/deliver/etsi_ts/102300_102399/102366/01.04.01_60/ts_102366v010401p.pdf)

`DolbyDigitalHeaderTest`의 독립 입력은 FFmpeg에서 440 Hz 44.1 kHz AC-3와 530 Hz 48 kHz E-AC-3 사인파를 192 kbps 스테레오로 인코딩해 만들었다. ffprobe와 프레임 바이트 수, 표본율, 스테레오 채널 수 및 프레임당 표본 수를 대조했다. 제품 복호기로 아직 등록하지 않는다.

AC-4는 기본 AC-4인 TS 103 190-1 V1.4.1과 몰입·개인화 음향인 TS 103 190-2 V1.3.1(두 판본 모두 2025-07)을 확인하고 각각 PDF를 확보했다. 기본 복호와 몰입·객체 렌더링의 구현 및 독립 PCM 대조가 필요하다. [ETSI Part 1](https://www.etsi.org/deliver/etsi_ts/103100_103199/10319001/01.04.01_60/ts_10319001v010401p.pdf) [ETSI Part 2](https://www.etsi.org/deliver/etsi_ts/103100_103199/10319002/01.03.01_60/ts_10319002v010301p.pdf)

MPEG-H 3D Audio는 ISO/IEC 23008-3:2026(4판)으로 추적한다. MPEG 공개 회의 목록의 2024-07-20 DIS `w24059.zip`은 30,735,940바이트로 받았다. 참조 소프트웨어는 Part 6, 적합성 검사는 Part 9가 맡는다. 공개 DIS와 배포 가능한 코드·자료의 권한은 별개로 취급한다. DIS는 규격 대조 자료로 사용하며 코드나 PDF를 제품에 포함하지 않는다. 지원 프로필과 MP4 표본 진입점, 참조 파형을 연결하는 작업은 남아 있다. [ISO/IEC 23008-3:2026](https://www.iso.org/standard/90199.html) [MPEG 공개 문서 목록](https://www.mpeg.org/standards/MPEG-H/3/) [Part 6](https://www.mpeg.org/standards/MPEG-H/6/) [Part 9 적합성](https://www.iso.org/standard/81584.html)

### 상용 코덱 범위 (2026-12-16)

사용자 결정으로 H.265 기반 HEIC, AAC, E-AC-3와 결합된 Dolby Digital 경로, AC-4 및 MPEG-H 3D Audio를 제품의 구현 범위에서 제외한다. HEVC·AC-4·MPEG-H의 공식 라이선스 프로그램과 Dolby Digital·Dolby Digital Plus의 제품 라이선스 설명을 확인했다. 기존 AAC-LC 복호와 AC-3·E-AC-3 공용 헤더 파서는 `commercialCodecs`에 보관한다. 소스 조사에서 HEVC·AC-4·MPEG-H 전용 복호 구현은 발견되지 않았다. 독립 AC-3에 적용되는 국가별 권리 범위와 계약은 현재 자료로 검증하지 않았다. [HEVC Advance](https://accessadvance.com/hevc-advance-patent-pool-general-pool-terms/) [Dolby AC-4 및 Dolby Digital Plus 제품 정보](https://professional.dolby.com/en-gb/technologies/ac-4/) [MPEG-H 3D Audio 라이선스 프로그램](https://www.via-la.com/licensing-programs/mpeg-h/)

## P63-14 네 구성의 HTML5test (2026-12-16)

Windows 10의 JRE 6u45에서 비디오·PDF 프로필로 만든 패키지의 복사본을 사용해 HTML5test 판 9를 다시 열었다. 네 화면 모두 사이트가 표시한 점수는 518/588이었다. 실제 구성 차이는 개별 행을 비교해 확인했다. [HTML5test](https://html5test.co/)

| 구성 | No 행 개수 | FileSystem 두 행 | WebM VP8·VP9·AV1의 재생 및 MSE |
| --- | ---: | --- | --- |
| 기본 SwingWebPanel | 59 | No | No |
| 선택 비디오 모듈 활성 SwingWebPanel | 52 | No | Yes |
| FileSystem 호스트 활성 SwingWebPanel | 57 | Yes | No |
| 별도 사용자 홈의 데스크톱 앱 기본 설정 | 52 | No | Yes |

FileSystem 활성 구성에서 페이지가 가상 파일을 생성하고 `P63 FileSystem`을 쓴 뒤 읽어 삭제했다. 기본 구성에서는 `requestFileSystem`과 `navigator.getFileSystem`이 없었다. Web SQL은 네 구성 모두 No이고 `openDatabase`가 없었다. IndexedDB 기본·Blob·ArrayBuffer, Cache/Service Worker, 음성 인식·합성 및 SVG foreignObject·filter 행은 모두 Yes다.

- 모든 구성에서 No인 위치·방향·동작, 센서, Bluetooth·USB·NFC, 게임패드, 결제 및 푸시는 EXC-17의 사용자 결정에 따른다.
- WebGL·WebGPU, WebVR·WebXR와 OffscreenCanvas의 3D 행은 3D 미지원 정책에 대응한다. Web SQL과 FileSystem은 EXC-18 및 P63-13-k의 정책과 일치한다.
- 비디오 미지원 목록은 선택 모듈의 VP8·VP9·AV1 범위와 일치한다. H.265·AAC·Dolby 계열·MPEG-H 및 HEIC는 위 상용 기술 범위에 대응한다.
- 이 재검사의 WebAssembly 결과는 No였다. 구현과 활성 구성의 재검사는 최종 작업 P65로 이관했다(기존 P63-12). JPEG XL은 이 재검사 시점에 구현 중이었으며 `canvas.jxl`은 네 구성 모두 No였다. JPEG XR의 사이트 판정은 Yes이며, 좁은 하드 타일 적합성의 한계는 P63-05-c와 기능 표 IMG-11에서 추적한다.

원본은 `build/p63-14-component`, `build/p63-14-video`, `build/p63-14-filesystem`, `build/p63-14-desktop`에 있다. 첫 패키지는 코드 리비전 `4d1700a2`의 네 JAR을 사용했다. 이어진 구현 변경사항은 P63-14-b에서 다시 검사한다.

2026-12-16 중간 재실행에는 JPEG XL Modular 역색 변환·팔레트까지 포함한 패키지를 사용했다. Windows JRE 6u45의 기본·비디오·FileSystem·데스크톱 네 구성이 이전과 같은 518/588점이었다. No 행은 각각 59·52·57·52개였고 `canvas.jxl`은 No였다. 결과 원본은 `build/p63-14-{component,video,filesystem,desktop}-2/report.tsv`에 있다. Maven 회귀 재실행은 브라우저 시험 4,898개가 통과했고 물리 오디오를 열지 못한 HLS HTTP 시험 하나가 실패했다. 해당 시험에 기존 시험용 오디오 출력을 연결한 뒤 HTTP 범위 요청과 PCM 전달을 포함한 집중 시험 세 개가 통과했다. [HTML5test](https://html5test.co/)

HLS 시험 출력을 수정한 리비전 `5ffb6841`에서 비디오·PDF 선택 프로필의 전체 Maven 회귀가 성공했다. JRE 6u45에서 6,583건 통과, 실패 0, 건너뜀 58건이었다. 외부 TLS 참조 서버만 JRE 25를 사용했다. 로그는 `build/p63-14-maven-regression-5.log`이며 이후의 JPEG XL 스퀴즈·다중 그룹·합성 코드는 각 작업의 집중 시험으로 검증했다.

### JPEG XL 디코더 등록 (P63-05-a3-e, 2026-12-16)

Windows JRE 6u45 기본 컴포넌트에서 `canvas.jxl`은 Yes였다. 총점은 518/588로 유지됐다. 브라우저 JAR의 클래스패스 앞에 이 작업에서 JDK 6u45로 컴파일한 이미지 디코더와 변경 클래스를 배치해 실행했다. 원본은 `build/p63-jxl-html5test/report.tsv`에 있다. HTML `picture`, CSS 배경, Canvas 2D `drawImage`, HTTP Blob의 `createImageBitmap`, 직접 이미지 탐색은 Java 통합 시험으로 확인했다. 다른 세 구성과 전체 Maven 회귀는 P63-14-b에 남아 있다. [HTML5test](https://html5test.co/)

### P63-14-b1 네 구성 재실행

2026-12-16에 JPEG XR 최소 타일 폭과 국제화 시간대 변경을 포함한 제품 소스로 패키지를 생성하고 Windows JRE 6u45에서 HTML5test 엔진 9를 열었다. 네 구성 모두 518/588점이었고, 사이트의 `missing` 행 수는 기본 컴포넌트 59, 비디오 활성 53, FileSystem 활성 57, 데스크톱 53이었다. `report.tsv`의 키별 Yes·No를 중간 재실행과 대조하니 네 구성 모두에서 `canvas.jxl`만 Yes로 바뀌었다. `canvas.jpegxr`와 SVG 이미지·인라인·외부 객체·필터는 모두 Yes였다. 원본은 `build/p63-14-current-{component,video,filesystem,desktop}`에 있다. [HTML5test](https://html5test.co/)

`files.fileSystem`과 `files.getFileSystem`은 호스트 활성 구성에서만 Yes였다. 같은 문서에서 파일을 생성하고 `P63 FileSystem`을 쓰고 읽은 뒤 삭제했다. Web SQL은 네 구성 모두 사용자 정책에 따라 No였고, `native.webassembly`는 P65 대상이므로 No였다. 나머지 No의 기능별 사유는 P63-14-a의 항목 분류와 같다.

### P63-14-b2 전체 회귀와 배포 파일

`mvn -B -o -Pdesktop-video,desktop-pdf,desktop-dist install`을 JDK 25에서 실행하고 Maven 회귀는 전부 JRE 6u45로 실행했다. 엔진 948, TLS 134, 브라우저 4,951, 비디오 93, PDF 443, 데스크톱 75건이 통과했다. 합계 6,644건 통과, 실패 0건, 조건부 건너뜀 65건이며 Maven은 성공했다. 실행 결과와 건너뜀 사유는 `build/p63-14-full-verified.log`에 있다. 마지막 정적 소스 수정은 서식 문자열의 공백 표기와 주석을 바꿨다. 변경 파일 28개의 sourcecheck와 날짜·수 집중 시험 16건도 통과했다.

새 Windows ZIP과 Linux tar.gz에 CLDR와 IANA 자료 고지, 앱 JAR 및 두 런처가 포함됐다. 압축을 풀어 Windows에서 배치 런처와 Git Bash의 셸 런처로 각각 `--smoke`를 실행해 `desktopapp TLS=module`과 `desktopapp smoke ok`를 확인했다. tar의 셸 런처 모드는 0755였다. Linux 운영체제에서의 실행은 이번 검사 범위에 포함되지 않았다. 원본은 `build/p63-14-dist-{windows,linux}-{entries,smoke}.log`에 있다.
