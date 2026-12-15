# SwingWebPanel 진행 현황 (인수인계 문서)

이 문서는 작업 간 인수인계와 진행 상황 공유가 목적이다. 새 작업을 시작하는 AI/사람은
`AGENTS.md`의 "개발 계획"과 이 문서를 먼저 읽고, 선행 단계가 끝난 첫 번째 미완료 항목을 고른다.
작업을 끝낼 때마다 아래 "현재 상태" 블록과 "작업 로그"를 갱신한 뒤 commit 한다. (push 는 사용자에게 맡긴다.)

작업 시작일: 2026-11-16
기준 환경: Windows 10 Pro, JDK 6u45(`C:\Program Files\Java\jdk1.6.0_45`), 기본 `java` = Zulu OpenJDK 25.
JDK 7/8 도 설치되어 있다(`jdk1.7.0_80`, `jdk1.8.0_202`). 제품 검증은 JDK 6 으로만 한다.

## 현재 상태

```text
=== P63-13-g2-c2 Intl.Locale 지역별 정보 (2026-12-16) ===
현재 작업 번호: P63-13-g2 완료.
완료한 내용: CLDR 48의 달력, 정렬, 시간제, 기본 숫자 체계, 글 방향과 주간 선호도 및 IANA tzdb 2026c 지역 시간대 목록을 사용해 Locale 조회 메서드 일곱 개를 구현했다.
변경 파일: LocaleInfo, LocaleBuiltins, IntlLocaleTest, unicodegen 도구, locale.tsv, 작업 계획·공개 계약·기능 표.
검증 결과: JRE 6u45 Maven Locale 집중 시험 16건 통과(build/p63-13-g2-c2-focus.log). 지역 및 키워드의 우선순위, ISO 주말 순서, 명시 지역 시간대 배열, 반환값의 독립성과 메서드 내부 슬롯을 확인했다. CLDR 및 IANA 자료를 JDK 6에서 두 번 생성한 288,570바이트 표의 SHA-256은 6F22A35A360090CCE3EFCB4032F4DE1EC5114D2F7B06D43A6D242E62A4B054F8로 일치했다.
미해결 사항: 실제 숫자·날짜·목록 서식, 정렬, 분할, 구간 및 지역별 이름 서비스의 P63-13-g3 구현과 검증.
다음 작업 번호: P63-13-g3.

=== P63-11-b3-b2-a 교차 오리진 Service Worker 응답 (2026-12-16) ===
현재 작업 번호: P63-11-b3-b2-a 완료.
완료한 내용: 제어 문서의 교차 오리진 HTTP Fetch를 워커에 전달하고, 같은 오리진 모드의 CORS 응답을 거부한다. 합성 응답을 호출자 모드로 필터링하고 워커가 가져온 CORS 응답의 공개 범위를 유지한다.
변경 파일: ServiceWorkerRegistry, ServiceWorkerRuntime, ResourceResponse, WebApis, PageWebRequests, ServiceWorkerIntegrationTest, 공개 계약과 기능 표.
검증 결과: JRE 6u45 Maven ServiceWorker 집중 시험 12건 통과(build/p63-11-b3-b2-a-focus.log). 두 HTTP 오리진에서 합성 응답, 원격 CORS 공개 헤더, no-cors 가림과 허용하지 않은 Fetch의 TypeError를 확인했다. WHATWG Fetch 본문의 main fetch 및 HTTP fetch 절을 2026-12-16에 tools/webfetch로 대조했다(원본 Last-Modified 2026-12-08).
미해결 사항: 불투명 네트워크 응답을 보존한 전달, 스트리밍 본문과 네트워크 중단·재시작 시험.
다음 작업 번호: P63-11-b3-b2 및 P63-13-g2-c2.

=== P63-11-b2-b2-c 서비스 워커 모듈 그래프 갱신 (2026-12-16) ===
현재 작업 번호: P63-11-b2 완료.
완료한 내용: 모듈 그래프의 의존 파일을 현재 워커의 가로채기와 분리해 가져온다. 진입점과 정적 모듈 파일의 응답 바이트 해시를 평가 전에 비교하며, 재시작에 설치한 그래프를 재사용한다.
변경 파일: ScriptSource, ScriptText, PageRuntime, WorkerScope, ServiceWorkerApi, ServiceWorkerRegistry, ServiceWorkerRuntime, ServiceWorkerIntegrationTest 및 작업 문서.
검증 결과: JRE 6u45 Maven ServiceWorker 집중 시험 11건 통과(build/p63-11-b2-b2-c-final.log). 바뀌지 않은 그래프를 건너뛰고 의존 파일만 바뀐 버전을 설치했다. 의존 서버가 오류를 반환하는 동안 설치 버전을 재시작해 보관한 모듈 응답으로 요청을 처리했다.
미해결 사항: 교차 오리진 응답 및 스트리밍 요청·응답 가로채기(P63-11-b3-b2)와 구형 importScripts 의존성의 전체 업데이트 규칙.
다음 작업 번호: P63-11-b3-b2.

=== P63-11-b2-b2-b2 등록 해제와 독립 네트워크 수명 (2026-12-16) ===
현재 작업 번호: P63-11-b2-b2-b 완료.
완료한 내용: Service Worker 고유 요청 스코프를 만들어 생성자가 닫힌 후에도 직접 Fetch를 처리한다. 해제 중인 등록은 조회와 새 탐색에 사용하지 않으며 기존 제어 문서가 모두 닫힐 때 워커를 종료한다.
변경 파일: ServiceWorkerRegistry, ServiceWorkerRuntime, ServiceWorkerApi, WorkerWebHost, WorkerScope, HostEnvironment, PageRuntime, PageWebRequests, ServiceWorkerIntegrationTest 및 공개 계약.
검증 결과: JRE 6u45 Maven ServiceWorker 집중 시험 10건 통과(build/p63-11-b2-b2-b2-focus.log). 최초 문서가 이동한 뒤와 등록 해제 이후 기존 제어 문서에서 실제 HTTP 프록시 요청이 성공하고 다음 문서는 제어 워커가 없음을 확인했다.
미해결 사항: 모듈 그래프 변경 및 교차 오리진·스트리밍 Fetch 적합성.
다음 작업 번호: P63-11-b2-b2-c.

=== P63-11-b2-b2-b1 Service Worker Clients와 메시지 (2026-12-16) ===
현재 작업 번호: P63-11-b2-b2-b1 완료.
완료한 내용: 워커에서 같은 오리진 Window 클라이언트를 찾고 claim으로 스코프 창을 제어한다. 양방향 메시지는 기존 구조화 복제와 전송 목록을 사용한다. 워커 쪽에서 ExtendableMessageEvent로 받고 메시지의 송신자를 전달한다.
변경 파일: ServiceWorkerClients, ServiceWorkerApi, ServiceWorkerRuntime, ServiceWorkerRegistry, ServiceWorkerIntegrationTest 및 합의 문서.
검증 결과: JRE 6u45 Maven ServiceWorker 집중 시험 9건 통과(build/p63-11-b2-b2-b1-focus.log). claim 후 controllerchange와 제어 범위를 확인했고, 두 방향으로 전송한 ArrayBuffer의 원본 분리·바이트·수신 송신자·오리진을 대조했다.
미해결 사항: 등록 해제 뒤 제어 중인 문서의 수명, 서비스 워커를 시작한 원래 문서가 닫힐 때의 등록 네트워크 서비스, 모듈 갱신. Windows 이외 클라이언트와 WindowClient의 포커스·탐색 동작은 검증하지 않았다.
다음 작업 번호: P63-11-b2-b2-b2.

=== P63-11-b2-b2-a Service Worker 복수 제어 문서 및 대기 갱신 (2026-12-16) ===
현재 작업 번호: P63-11-b2-b2-a 완료.
완료한 내용: Window의 리소스 요청과 컨트롤러에 같은 문서 식별자를 적용했다. 활성 워커를 사용하는 문서가 모두 닫힐 때까지 새 워커는 설치 상태로 대기하며, 같은 컴포넌트 안의 프레임 생성은 기존 창의 실행 워커를 재시작하지 않는다.
변경 파일: ServiceWorkerApi, ServiceWorkerRegistry, ServiceWorkerRuntime, HostEnvironment, PageRuntime, ServiceWorkerIntegrationTest 및 작업 문서.
검증 결과: JRE 6u45 Maven ServiceWorker 집중 시험 8건 통과(build/p63-11-b2-b2-a-focus.log). 외부 스코프의 창에서 업데이트를 요청했고, 제어 프레임 두 개 중 마지막 프레임이 닫힐 때 활성 워커가 교체됐다.
미해결 사항: clients 조회와 메시지, 등록 해제의 지연 수명, 모듈 변경의 종속 그래프 대조.
다음 작업 번호: P63-11-b2-b2-b.

=== P63-10-c3-b3-b1 SVG 절대 좌표와 글리프 길이 (2026-12-16) ===
현재 작업 번호: P63-10-c3-b3-b1 완료.
완료한 내용: SVG 2의 텍스트 배치 절차에 맞춰 같은 경로의 수평 textLength 보정을 절대 x·y로 나뉜 덩어리에도 적용한다. 이어지는 배치가 각 덩어리의 절대 위치를 반영한다.
변경 파일: SvgText, DomBindingTest, AGENTS.md, SVG 진행 기록.
검증 결과: JRE 6u45 Maven SvgTextLength 집중 시험 2건 통과(build/p63-10-c3-b3-b1-focus.log). 서로 다른 절대 좌표의 글리프 두 개가 시작 좌표를 각각 유지하고 길이 50씩을 갖는지, 연속 텍스트의 두 모드와 중첩 보정도 확인했다.
미해결 사항: 양방향 혼합군의 내부 간격 조절, 지원하지 않는 경로 전환과 SVG 1.1 레거시 연산.
다음 작업 번호: P63-10-c3-b3-b2.

=== P63-13-f3 Window 로컬 음성 인식 및 권한 (2026-12-16) ===
현재 작업 번호: P63-13-f 완료.
완료한 내용: 보안 Window의 SpeechRecognition과 결과·오류 이벤트를 호스트의 마이크 권한에 연결했다. 별도 캡처 작업자가 권한을 확인하고 발화 시작·종료와 결과를 전달한다. 장치 소유와 종료는 호스트 캡처 계약을 따른다.
변경 파일: SpeechRecognitionApi, CommandCapture, WebApis, SpeechRecognitionIntegrationTest, 작업 계획과 공개 계약·기능 표.
검증 결과: JRE 6u45 Maven SpeechRecognition 집중 시험 2건 통과(build/p63-13-f3-integration.log). 승인 서버에서 보류 화자의 yes 녹음을 인식하고, 입력을 정확히 한 번 열고 닫았으며 거부 이유별로 장치를 열지 않는 것을 확인했다. 실제 HTML5test 판 9에서 518/588, audio.speechrecognition 및 audio.speechsynthesis Yes(build/p63-13-f3-html5test/report.tsv).
미해결 사항: 일반 받아쓰기와 원격 인식은 제공하지 않는다. 실제 마이크 검증은 현재 환경에서 생략했다.
다음 작업 번호: P63-10-c3-b3-b 및 남은 P63 항목.

=== P63-13-f2 로컬 음성 명령어 인식 모델 (2026-12-16) ===
현재 작업 번호: P63-13-f2 완료.
완료한 내용: Java 6 학습 도구와 시간 정렬 멜 켑스트럼 분석, 클래스별 원형 모델을 구현했다. 미국 영어 down, go, left, no, right, stop, up, yes를 분류하며 모호하거나 무음인 입력은 거부할 수 있다.
변경 파일: KeywordFeatures, KeywordRecognizer, KeywordRecognizerTest, 음향 모델·귀속 표시·검증 음성, speechmodel 도구와 작업 문서.
검증 결과: JRE 6u45에서 별도 검증 화자의 1,031개 음성 중 최상위 후보가 751개에서 정답이었다. 모델이 수용한 839개 중 689개가 정답이었다. 두 번 생성한 모델의 SHA-256이 일치했다(build/p63-13-f2-repro.log). 실제 검증 화자의 음성·음량 변경과 무음 집중 시험 2건 통과(build/p63-13-f2-focus.log).
미해결 사항: 사용 가능한 언어는 미국 영어이며 자발 발화나 일반 받아쓰기는 아직 지원하지 않는다. 브라우저 캡처 권한과 이벤트 연결이 남았다.
다음 작업 번호: P63-13-f3.

=== P63-13-e3 Window 음성 합성과 출력 (2026-12-16) ===
현재 작업 번호: P63-13-e 완료.
완료한 내용: Web Speech 합성 객체와 음성 목록을 설치하고 창별 큐, 신뢰 이벤트, 일시정지, 취소·재개, 장치 오류를 연결했다. CSS Speech에는 여전히 문서 음성 매체와 음성 레이아웃이 필요하다고 재판정했다.
변경 파일: SpeechSynthesisApi, SpeechPlayback, WindowGlobals, SpeechSynthesisIntegrationTest, 계획 및 공개 계약·기능 표.
검증 결과: JRE 6u45 Maven Speech 집중 시험 5건 통과(build/p63-13-e3-focus.log). 기록용 오디오 출력에서 실제 PCM과 일시정지·재개·단어 경계를 검증했다. 장치 열기 실패 경로를 확인했다. 실제 HTML5test 판 9에서 515/588, audio.speechsynthesis Yes(build/p63-13-e3-html5test/report.tsv).
미해결 사항: CSS 문서 음성 렌더러는 EXC-09에 기록했다. 물리 오디오 장치 대조는 생략했다. 음성 인식은 별도 P63-13-f에서 추적한다.
다음 작업 번호: P63-13-f2 및 남은 P63 항목.

=== 상용 코덱 분리와 검증 범위 갱신 (2026-12-16) ===
현재 작업 번호: P63-05-b 및 P63-09 정책 적용 완료.
완료한 내용: H.265·AAC 등 상용 라이선스가 필요한 형식을 토대로 한 복호 구현을 범위에서 제외한다. 이전 AAC-LC 분리에 더해 AC-3·E-AC-3 공용 헤더 파서와 전용 시험을 commercialCodecs로 옮겼다. 별도 검토 대상에는 복호 코드가 없는 AC-4·MPEG-H를 추가하지 않았다. 갱신한 사용자 목표에서 P63-12를 제외하고 P63-14를 수행한다.
변경 파일: AGENTS.md, commercialCodecs 문서·소스·시험, MediaElementsTest, 공개 계약과 기능 표, HTML5test·WebRTC 진행 기록.
검증 결과: JRE 6u45로 기본 JAR을 새로 만들고 분리 대상 코덱 패키지 0개와 별도 JAR의 AAC 및 Dolby Digital 헤더를 확인했다. 별도 시험 21건 통과(build/p63-commercial-codecs-tests.log), 기본 canPlayType 집중 시험 1건 통과(build/p63-commercial-advertising.log).
미해결 사항: AC-3 단독 구현에 적용되는 국가별 권리 범위와 현재 환경에서의 실제 마이크 읽기·닫힘(P55-05-b2)은 검증을 생략했다.
다음 작업 번호: P63-13-e3 및 남은 P63 항목.

=== P63-13-e2 미국 영어 형식 음성 합성 (2026-12-16) ===
현재 작업 번호: P63-13-e2 완료.
완료한 내용: CMUdict에서 음소와 강세를 읽고 주기·잡음 여기 및 세 포먼트 공진으로 22,050 Hz 모노 PCM을 순차 생성한다. 발화의 UTF-16 위치를 PCM 프레임 경계와 연결하고 속도, 높이와 음량을 독립적으로 적용한다.
변경 파일: EnglishPronunciation, SpeechPhone, EnglishSpeech, EnglishSpeechTest, CMUdict 자료 및 고지, 작업 계획.
검증 결과: JRE 6u45 Maven EnglishSpeech 집중 시험 3건 통과(build/p63-13-e2-focus.log). 발음 사전, 발화 경계, 블록 크기 독립성, 두 모음의 다른 주파수 분포와 무음 등을 확인했다.
미해결 사항: Web Speech 인터페이스와 재생 큐·이벤트·장치 경로, CSS Speech 재판정.
다음 작업 번호: P63-13-e3.

=== P63-13-e1·f1 Web Speech 규격과 음향 자료 (2026-12-16) ===
현재 작업 번호: P63-13-e1·f1 완료.
완료한 내용: Web Speech API 편집자 초안과 합성용 CMU 발음 사전, 인식용 Speech Commands 자료의 출처와 이용 조건을 확인했다. 미국 영어 합성부터 구현하며, 인식에서 먼저 대조할 음성은 영어 명령 여덟 단어이다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/progress/webapi.md.
검증 결과: tools/webfetch(JRE 25)로 Web Speech 초안, CMUdict 고정 리비전 사전과 고지, Google 튜토리얼의 독립 음성 ZIP을 확보했다. ZIP 목차에서 여덟 라벨에 1,000개씩 존재함을 확인했다.
미해결 사항: 합성 PCM과 인식 모델, 언어·어휘 성능 대조 및 브라우저 연동.
다음 작업 번호: P63-13-e2 및 P63-13-f2.

=== P63-13-g2-c1 Intl 로케일 목록과 Locale 생성·변환 (2026-12-16) ===
현재 작업 번호: P63-13-g2-c1 완료.
완료한 내용: 엔진 렐름에 Intl.getCanonicalLocales와 Intl.Locale을 설치했다. 유사 배열 접근 순서, 옵션·프로퍼티 슬롯, 명시적 태그의 확장과 변형, 클래스 상속, maximize와 minimize를 연결했다.
변경 파일: StandardBuiltins, IntlInstaller, LocaleBuiltins, LocaleIdentifier, IntlLocaleTest, LocaleFallbackTest, 계획 및 사용자·지원 문서.
검증 결과: Maven IntlLocale 집중 시험 3건 통과(build/p63-13-g2-c1-focus.log). JRE 6u45 TestRunner의 Locale 회귀 14건 통과(build/p63-13-g2-c1-locale.log).
미해결 사항: Locale의 지역별 정보 조회, Intl 서식·정렬 등의 서비스 및 toLocaleString 계열 연동.
다음 작업 번호: P63-13-g2-c2.

=== P63-13-g2-b 로케일 정규화와 최대화·최소화 (2026-12-16) ===
현재 작업 번호: P63-13-g2-b 완료.
완료한 내용: CLDR 48의 복합·단일 부분 태그 별칭, 지역 후보, 확장 및 하위 행정 구역 별칭을 적용했다. 로케일 변형·확장 순서를 정규화하고 언어·문자 체계·지역의 likelySubtags 최대화와 최소화를 지원한다.
변경 파일: LocaleIdentifier, LocaleBase, LocaleIdentifierTest 및 작업 계획.
검증 결과: JRE 6u45 Maven LocaleIdentifier 집중 시험 5건 통과(build/p63-13-g2-b-focus.log). UTS #35의 복합 변형·지역 예와 ICU 78.3의 별도 결과에서 정규화의 멱등성, 별칭, U·T 확장 중복, 미등록 언어와 사설 확장 보존을 대조했다.
미해결 사항: 공개 생성자·옵션과 로케일별 조회 자료.
다음 작업 번호: P63-13-g2-c.

=== P63-13-g2-a CLDR 48 로케일 자료 (2026-12-16) ===
현재 작업 번호: P63-13-g2-a 완료.
완료한 내용: Unicode CLDR 48.0 core.zip에서 별칭, likelySubtags 및 BCP 47 확장 자료를 읽는 unicodegen 모드를 추가했다. 엔진은 생성된 표를 처음 사용할 때 메모리로 읽으며 배포 시 원본 Unicode License V3를 포함한다.
변경 파일: unicodegen CLDR 모드와 스크립트 및 설명서, CldrLocaleData, LocaleIdentifierTest, locale.tsv, CLDR 고지, 계획 및 구조 문서.
검증 결과: JRE 6u45 도구가 9,146개 자료 행을 생성했다. 엔진 JAR에서 자료 259,466바이트(압축 45,652바이트)와 고지를 확인했다. JRE 6u45 Maven LocaleIdentifier 집중 시험 3건 통과(build/p63-13-g2-a-focus.log).
미해결 사항: 별칭 적용 순서 및 최대화·최소화, 공개 Intl 객체.
다음 작업 번호: P63-13-g2-b.

=== P63-13-g1 ECMA-402 로케일 문법 (2026-12-16) ===
현재 작업 번호: P63-13-g1 완료.
완료한 내용: ECMA-402 §6.2.1의 언어·문자 체계·지역·변형, U·T 확장과 사설 사용 구문을 검증하는 엔진 클래스를 추가했다. 중복 키는 문법 단계에서 허용하고 중복 변형과 싱글턴은 거부한다.
변경 파일: LocaleIdentifier, LocaleIdentifierTest, 작업 계획과 국제화 진행 기록.
검증 결과: JRE 6u45 Maven LocaleIdentifier 집중 시험 2건 통과(build/p63-13-g1-focus.log). U·T 중복 키, 혼합 확장과 잘못된 로케일을 Node v26.13.0 ICU 78.3의 별도 결과와 대조했다.
미해결 사항: CLDR 정규화 자료의 제품 연결, 로케일 선택, Intl 객체와 기존 프로토타입 메서드.
다음 작업 번호: P63-13-g2.

=== P63-11-b3-b1 Service Worker POST 및 iframe 응답 (2026-12-16) ===
현재 작업 번호: P63-11-b3-b1 완료.
완료한 내용: 제어 문서의 버퍼 요청 본문과 모드·자격 증명·리디렉션 옵션을 FetchEvent에 연결했다. 보안 문맥을 유지하는 프레임은 해당 탐색 주소의 등록을 사용하고 Fetch 대상에 frame 또는 iframe을 기록한다.
변경 파일: ResourceRequest, ResourceFetcher, PageWebRequests, NetworkPageLoader, ServiceWorkerRegistry, FetchApi, ServiceWorkerIntegrationTest 및 작업 문서.
검증 결과: JRE 6u45 Maven ServiceWorker 집중 시험 7건 통과(build/p63-11-b3-b1-focus.log). Swing 페이지의 이진 POST 원본·복제에서 동일한 바이트를 읽고 불변 헤더를 확인했다. 서버에 없는 iframe 주소는 워커 응답을 문서로 표시했다.
미해결 사항: 교차 오리진 응답 필터, 스트리밍 본문, 네트워크 중단·재시작과 복수 클라이언트 등록 수명.
다음 작업 번호: P63-11-b3-b2 및 P63-11-b2-b2.

=== P63-05-a3-a2 JPEG XL 색 부호화와 확장 (2026-12-16) ===
현재 작업 번호: P63-05-a3-a2 완료.
완료한 내용: JPEG XL ImageMetadata 묶음의 XYB 플래그, 색 공간과 색도, 전달 함수, ICC 사용 여부, 톤 매핑 및 확장의 비트 길이를 읽는다. libjxl v0.11.1의 image_metadata.cc와 color_encoding_internal.cc로 값과 순서를 대조했다.
변경 파일: JpegXlBits, JpegXlImageMetadata, JpegXlImageHeaderTest 및 작업 계획.
검증 결과: JRE 6u45 Maven JpegXl 집중 시험 18건 통과(build/p63-05-a3-a2-focus.log). 독립 alpha_triangles·cmyk_layers의 XYB 및 ICC 표지를 대조하고 합성 감마·톤 매핑·확장 및 잘림에서 묶음 경계를 검증했다.
미해결 사항: 후속 사용자 지정 변환, 압축 ICC, 미리보기·프레임과 화소 복호.
다음 작업 번호: P63-05-a3-a3.

=== P63-09-b1 AC-3·E-AC-3 동기 프레임 (2026-12-16) ===
현재 작업 번호: P63-09-b1 완료.
완료한 내용: ETSI TS 102 366 V1.4.1의 AC-3·E-AC-3 동기 프레임 헤더에서 길이, 표본율, 블록 수, 채널·저주파 효과 및 서브스트림을 읽는다.
변경 파일: DolbyDigitalHeader, DolbyDigitalHeaderTest, 작업 계획과 자료 기록.
검증 결과: JRE 6u45 Maven DolbyDigitalHeader 전용 3건 통과(build/p63-09-b1-focus.log). FFmpeg의 192 kbps 스테레오 AC-3 44.1 kHz의 교차 프레임(834·836바이트)과 E-AC-3 48 kHz의 768바이트 프레임을 ffprobe와 비교했다. 합성 절반 표본율, 블록 수 및 예약 헤더 거부를 검증했다.
미해결 사항: 오디오 블록 복호와 독립 PCM 일치, MP4·TS 통합 및 실제 재생 시험.
다음 작업 번호: P63-09-b2.

=== P63-05-a3-a1 JPEG XL 표본과 보조 채널 (2026-12-16) ===
현재 작업 번호: P63-05-a3-a1 완료.
완료한 내용: ISO/IEC 18181-1 D.3의 정수·부동 소수점 표본 깊이와 알파·별색·CMYK 등의 보조 채널 메타데이터를 읽는다. libjxl v0.11.1의 image_metadata.cc를 도구로 조회해 표본 분포와 기본값을 대조했다.
변경 파일: JpegXlSampleFormat, JpegXlImageHeaderTest, 작업 계획 및 자료 기록.
검증 결과: JRE 6u45 `mvn -B -o -pl browser -am '-Dtest.filter=JpegXl' '-Dswp.test.jvmArgs=-XX:MaxPermSize=256m' test` 16건 통과(build/p63-05-a3-a1-focus.log). alpha_triangles의 9비트 주 채널·알파, cmyk_layers의 8비트 검정 채널·알파를 manifest와 대조했다. 합성 16비트 부동 소수점 및 이름 있는 별색, 값 잘림과 이어지는 필드의 비트 위치를 확인했다.
미해결 사항: 색 부호화와 톤 매핑·확장, 엔트로피·프레임 및 화소 복호. JPEG XL 표시는 기존 사용자 정책을 따른다.
다음 작업 번호: P63-05-a3-a2.

=== P63-11-b2-b1 및 P63-11-b3-a Service Worker 기본 수명과 오프라인 응답 (2026-12-16) ===
현재 작업 번호: P63-11-b2-b1 및 P63-11-b3-a 완료.
완료한 내용: 보안 Window에 navigator.serviceWorker를 설치하고 등록·조회·변경 없는 갱신·해제, 설치·활성화 이벤트와 waitUntil을 연결했다. 등록한 Service Worker의 Cache API 응답이 최상위 탐색과 제어 문서의 후속 요청을 제공한다. 워커 자신의 Fetch는 가로채기를 건너뛰며 전용 네트워크 동시 실행 슬롯을 사용한다.
변경 파일: ServiceWorkerApi, ServiceWorkerRegistry, ServiceWorkerRuntime, WorkerScope, WorkerGlobals, WorkerWebHost, WebApis, FetchApi, WebRequest, ResourceFetcher, ResourceRequest, ResourceResponse, HttpCache, HttpFetcher, PageRuntime, PageWebRequests, BrowserSession, SwingWebPanel, HostEnvironment, WindowGlobals, ServiceWorkerIntegrationTest 및 지원 문서.
검증 결과: JRE 6u45 `mvn -B -o '-Pdesktop-video,desktop-pdf' '-Dtest.filter=ServiceWorker' '-Dswp.test.jvmArgs=-XX:MaxPermSize=256m' verify` Service Worker 6건과 데스크톱 스모크 통과(build/p63-11-b3-final.log). 실제 HTML5test 기본 컴포넌트 511/588, offline.serviceWorkers Yes(build/p63-11-b-html5test/report.tsv).
미해결 사항: 복수 클라이언트 수명 및 대기 워커, clients와 메시지, 교차 오리진·요청 본문·프레임·스트림 경로 및 전체 독립 적합성 검증을 추적한다.
다음 작업 번호: P63-11-b2-b2, P63-11-b3-b 및 의존하지 않는 남은 P63 항목.

=== P63-05-a2-b3·P63-09-c1 코덱 자료 확인 (2026-12-16) ===
현재 작업 번호: P63-09-c1 완료. P63-05-a2-b3는 자료 일부를 확인했다.
완료한 내용: JPEG XL Part 3 공식 ZIP을 다시 받고 크기와 SHA-256을 기록했다. Alpha Triangles의 manifest와 기준 NPY는 공개 모음과 일치했다. AC-3·E-AC-3 공개 ETSI 규격과 AC-4 Part 1·2 PDF, MPEG-H 3D Audio 4판 목록 및 공개 DIS를 확보했다.
변경 파일: 작업 계획, 진행 문서와 HTML5test 자료 기록.
검증 결과: 도구 실행 JRE 25. JPEG XL ZIP은 171,814,078바이트, 서버에서 따로 받은 마지막 65,536바이트와 다운로드 끝이 일치하지만 ZIP 중앙 디렉터리가 없다. Alpha Triangles NPY의 SHA-256은 공식 ZIP에서 읽은 manifest와 일치했다. MPEG-H 공개 DIS는 30,735,940바이트를 받았다.
미해결 사항: JPEG XL 완전한 Part 3 첨부와 Part 1·3 전체 규범 본문, AC-3·E-AC-3와 AC-4·MPEG-H 복호 및 독립 PCM 대조.
다음 작업 번호: P63-05-a3-a1, P63-09-b 및 P63-09-c2·c3.

=== P63-11-b2-a Service Worker 진입 및 스코프 정책 (2026-12-16) ===
현재 작업 번호: P63-11-b2-a 완료.
완료한 내용: Service Workers CRD 2026-12-11의 Register·Update·Match Registration 알고리즘을 기준으로 HTTP(S) 등록 URL과 스코프를 검증한다. 같은 오리진·보안 문맥, 인코딩한 경로 구분자, 기본 디렉터리 상한과 Service-Worker-Allowed 헤더를 처리한다. 요청에는 Service-Worker: script와 worker-src 정책을 적용할 경로를 마련했다.
변경 파일: ServiceWorkerScopePolicy, ScriptSource, ScriptText, PageRuntime, RequestPurpose, ContentSecurityPolicy, HttpFetcher, ServiceWorkerScopePolicyTest.
검증 결과: JRE 6u45에서 Maven ServiceWorkerScopePolicy 집중 시험 3건 통과(build/p63-11-b2-a-recheck.log). 로컬 HTTP의 Service Worker 진입 리디렉션 차단과 일반 Worker의 리디렉션 동작을 비교했다.
미해결 사항: navigator 등록 API와 Worker 수명 주기 연결, 실제 통합 및 가로채기.
다음 작업 번호: P63-11-b2-b.

=== P63-11-b1 CacheStorage와 Cache (2026-12-16) ===
현재 작업 번호: P63-11-b1 완료.
완료한 내용: 보안 Window와 Worker의 이름 있는 캐시에 Fetch 요청·응답의 헤더와 본문을 저장한다. Vary를 적용하고, addAll을 한 번에 반영하며, 컴포넌트 clean에서 프로세스 캐시를 지운다. Service Workers CRD 2026-12-11 §5를 2026-12-16 tools/webfetch 및 JRE 25로 조회했다(https://www.w3.org/TR/2026/CRD-service-workers-20261211/).
변경 파일: CacheStorage, CacheStorageApi, FetchApi, WebApis, WorkerScope, LocalStorageManager, BrowserSession, CacheStorageIntegrationTest 및 작업 문서.
검증 결과: JRE 6u45 `mvn -B -o -pl browser -am '-Dtest.filter=CacheStorage' '-Dswp.test.jvmArgs=-XX:MaxPermSize=256m' test` 2건 통과(build/p63-11-b1-final.log). 실제 Swing과 Worker, 로컬 HTTP 서버에서 캐시 적중과 본문, Vary·ignoreSearch, 실패 배치와 clean을 확인했다.
미해결 사항: Service Worker 등록·활성화와 요청 가로채기는 남아 있다.
다음 작업 번호: P63-11-b2.

=== P63-11-a5 IndexedDB 사이트 검사 (2026-12-16) ===
현재 작업 번호: P63-11-a5 및 P63-11-a 완료.
완료한 내용: JRE 6u45의 SwingWebPanel 기본 구성으로 실제 HTML5test를 열어 IndexedDB 감지 결과를 확인했다.
변경 파일: 작업 계획, 진행 문서 및 실제 HTML5test 기록.
검증 결과: `tools/html5test/run.bat --out build/p63-11-a5-html5test --timeout 75` 점수 501/588, `storage.indexedDB.basic`, `storage.indexedDB.blob`, `storage.indexedDB.arraybuffer` 모두 Yes. 실제 페이지·Worker에서 데이터 읽기·쓰기와 이전 연결 차단, 별도 파일 재읽기 검사는 P63-11-a3·a4에서 확인했다.
미해결 사항: Service Worker와 Cache API는 P63-11-b에 남아 있다.
다음 작업 번호: P63-11-b.

=== P63-11-a3-b IndexedDB 스키마 연산 순서와 중단 (2026-12-16) ===
현재 작업 번호: P63-11-a3-b 및 P63-11-a3 완료.
완료한 내용: 업그레이드 중 객체 저장소와 인덱스의 이름을 쓰기 가능하게 하고 기존 핸들과 커서가 같은 소스를 유지하게 했다. 스키마 변경 이전에 예약한 레코드 연산은 전용 뷰에 순서대로 적용하며 이벤트는 작업 큐에서 보낸다. 고유 인덱스의 기존 데이터 중복과 요청 처리기 예외는 변경을 롤백한다.
변경 파일: IdbDatabase, IndexedDbApi, IndexedDbRecords, Event, JsListener, HandlerListener, IndexedDbIntegrationTest 및 작업 문서.
검증 결과: JRE 6u45 IndexedDb 집중 Maven 시험 12건 통과, 선택 TLS가 필요한 1건 건너뜀(build/p63-11-a3-b-focus.log). 실제 페이지에서 저장소·인덱스 연속 이름 변경, 선행 레코드 읽기·쓰기, 고유 인덱스 중복 및 성공 리스너 예외로 인한 롤백을 확인했다.
미해결 사항: 독립 Web Platform Tests 전체는 실행하지 않았다. 실제 HTML5test 결과와 Service Worker·Cache API는 별도 항목이다.
다음 작업 번호: P63-11-a5 및 P63-11-b.

=== P63-11-a4-b IndexedDB 트랜잭션 파일 (2026-12-16) ===
현재 작업 번호: P63-11-a4-b 및 P63-11-a4 완료.
완료한 내용: 오리진·DB별 임시 파일에 스키마, 키 생성기, 인덱스와 구조화 복제 데이터를 보관한다. 체크섬과 길이, 헤더를 검증하고 파일 교체가 성공해야 변경을 확정한다. 파일을 다시 읽을 때 손상을 발견하면 그 DB를 초기화한다. clean은 열린 연결·요청을 종료하고 파일을 지운다.
변경 파일: IdbDatabaseFile, IndexedDbPersistenceTest, IdbDatabase, IdbCatalog, IdbOpenQueue, IndexedDbApi, LocalStorageManager, IndexedDbIntegrationTest 및 작업 문서.
검증 결과: JRE 6u45에서 `mvn -B -o '-Pdesktop-video,desktop-pdf' '-Dtest.filter=IndexedDb' '-Dswp.test.jvmArgs=-XX:MaxPermSize=256m' verify` 브라우저 10건 통과, 선택 TLS 필요한 1건 건너뜀(build/p63-11-a4-b-focus.log). 데스크톱 스모크 통과. 선택 TLS를 넣은 인증서 검사는 a4-a에서 별도 통과했다.
미해결 사항: 스크립트 바인딩의 전체 스키마 적합성(P63-11-a3-b)과 실제 HTML5test 검사(P63-11-a5).
다음 작업 번호: P63-11-a3-b 및 P63-11-a5.

=== P63-11-a4-a IndexedDB 구조화 복제 파일 표현 (2026-12-16) ===
현재 작업 번호: P63-11-a4-a 완료.
완료한 내용: 순환 객체와 공유 참조를 번호로 표현하고 Blob·File·ArrayBuffer의 바이트와 서로게이트를 포함한 문자열을 보존하는 이진 형식을 구현했다. RTCCertificate와 CryptoKey는 파일에 비공개 키를 쓰지 않고 프로세스 내부 핸들을 참조한다.
변경 파일: CloneStorageFormat, IndexedDbCloneStorageTest, 작업 계획.
검증 결과: JRE 6u45 Maven IndexedDb 집중 시험에서 8건 통과하고 선택 TLS 모듈이 필요한 1건은 건너뛰었다(build/p63-11-a4-a-focus.log). TLS 모듈을 클래스패스에 넣어 같은 JRE의 TestRunner에서 IndexedDbCloneStorageTest 2건이 모두 통과했다(build/p63-11-a4-a-dtls.log). 복원한 RTCCertificate로 같은 오리진의 RTCPeerConnection을 만들고 만료와 같은 서명기 핸들을 확인했다.
미해결 사항: 데이터베이스 확정 파일과 깨진 스냅샷 초기화, 공개 clean의 연동을 별도로 검증한다.
다음 작업 번호: P63-11-a4-b.

=== P63-11-a3-a IndexedDB 스크립트 바인딩 (2026-12-16) ===
현재 작업 번호: P63-11-a3-a 완료.
완료한 내용: Window와 Worker에 팩토리, 요청·연결 이벤트, 버전 변경 큐와 객체 저장소·인덱스·커서를 연결했다. 요청과 완결 이벤트는 렐름의 작업 큐에서 전달하며 마이크로태스크 검사점에서 활성 상태를 정리한다. Blob·File 바이트, ArrayBuffer 및 순환 참조는 구조화 복제한다.
변경 파일: IndexedDbApi, IndexedDbRecords, IndexedDbKeys, IdbOpenQueue, IdbCatalog, IdbDatabase, LocalStorageManager, WebApis, WorkerScope, BrowserSession, BlobApi, StructuredClone, IndexedDbIntegrationTest, 작업 계획 및 지원 문서.
검증 결과: JRE 6u45에서 `mvn -B -o -pl browser -am '-Dtest.filter=IndexedDb' '-Dswp.test.jvmArgs=-XX:MaxPermSize=256m' test` 7건 통과(build/p63-11-a3-recheck.log). 첫 실행에서 파생 이벤트 브랜드가 기본 Event에 가려진 문제를 우선순위 분류기로 수정했다. 실제 페이지와 Worker에서 업그레이드·연결 차단·삭제, 생성 키·오류 취소, 인덱스 역순 커서·요청 재사용, 순환·File·ArrayBuffer 복제를 확인했다.
미해결 사항: 스키마 이름 변경과 요청이 남은 상태의 스키마 변경, 처리기 예외 이후 자동 중단, 프로세스 임시 파일, HTML5test, Service Worker·Cache API.
다음 작업 번호: P63-11-a4-a 및 P63-11-a3-b.

=== P63 일시 중지 전 회귀 검증 (2026-12-16) ===
현재 작업 번호: 사용자 요청에 따라 P63-11-a2-c까지 마치고 일시 중지한다. P63 전체 완료 조건인 P63-14는 아직 남아 있다.
완료한 내용: IndexedDB의 키·키 경로, 카탈로그, 트랜잭션 예약, 객체 저장소와 인덱스, 커서의 저장 계층까지 검증했다. Pointer Lock의 실제 마우스 시험이 잠금 성공 표시와 이후 이동을 함께 보관하도록 수정했다.
변경 파일: PointerLockIntegrationTest, docs/PROGRESS.md.
검증 결과: JRE 6u45에서 `mvn -B -o -Pdesktop-video,desktop-pdf '-Dswp.test.jvmArgs=-XX:MaxPermSize=256m -Dswp.test.realPointer=true' verify`를 실행했다. 엔진 892건, TLS 134건(5건 건너뜀), 브라우저 4,842건(50건 건너뜀)이 통과했다. 실제 마우스 이동이 시험 페이지의 잠금 성공 표시를 덮어쓴 한 건이 실패해 Maven 실행이 종료됐다(build/p63-pause-full-verify.log).
재검증: 시험 수정 후 Pointer Lock 집중 시험 4건이 통과했다(build/p63-pause-pointer-recheck.log). 같은 Maven 명령에 `-Dtest.filter=PointerLock`을 추가해 4건의 통과를 재확인했고 전체 모듈 빌드 및 데스크톱 실행 JAR 스모크가 성공했다(build/p63-pause-reactor-recheck.log). 나머지 모듈을 JRE 6u45 TestRunner로 각각 실행해 비디오 93건(2건 건너뜀), PDF 443건, 데스크톱 75건(2건 건너뜀)이 통과했다(build/p63-pause-video-regression.log, build/p63-pause-pdf-regression.log, build/p63-pause-desktopapp-regression.log).
미해결 사항: IndexedDB의 Window·Worker 연결과 영속 저장, Service Worker·Cache API, WebAssembly, SVG의 나머지 인터페이스, Web Speech·Intl 및 남은 이미지·오디오 범위의 구현 또는 판정이 남아 있다. JPEG XL 복호는 보류하고 대체 표시를 제공한다. AAC는 기본 배포에서 미지원이며 AAC-LC 소스는 Maven 대상에서 제외한 commercialCodecs에 보관한다.
다음 작업 번호: P63-11-a3. Window·Worker의 IndexedDB 요청, 이벤트, 연결 수명과 업그레이드를 이어서 구현한다.

=== P63-11-a2-c IndexedDB 커서 저장 계층 (2026-12-16) ===
현재 작업 번호: P63-11-a2-c 및 P63-11-a2 완료. JS 요청 및 이벤트는 P63-11-a3에서 시작한다.
완료한 내용: 인덱스·객체 저장소의 키 범위를 조회하는 커서와 개수를 구현했다. 정방향·역방향 및 중복 제외 순서, 인덱스·기본 키 쌍 이동, 레코드 갱신·삭제 뒤 위치 유지와 새 항목의 순회를 검증했다.
변경 파일: IdbDatabase, IdbDatabaseTest, 작업 계획과 기능 표.
검증 결과: JRE 6u45 집중 검사 13건 통과(build/p63-11-a2-c-focus.log). IndexedDB 3.0 작업 초안(https://www.w3.org/TR/2026/WD-IndexedDB-3-20261030/#iterate-a-cursor)의 범위·정렬·중복 규칙을 대조했다.
미해결 사항: Window·Worker에서 IDB 팩토리, 열린 연결과 업그레이드, 트랜잭션 작업·이벤트, 저장 파일, 실제 HTML5test.
다음 작업 번호: P63-11-a3.

=== P63-11-a2-b IndexedDB 레코드·인덱스·키 생성기 (2026-12-16) ===
현재 작업 번호: P63-11-a2-b 완료. 커서 저장소와 JS 연결은 진행 중이다.
완료한 내용: 트랜잭션 전용 스토어에서 기본 키·보조 인덱스·생성 키를 함께 갱신한다. 고유 제약과 사용량을 변경 전에 검사하고, 범위가 다른 동시 커밋이 합쳐져 한도를 초과하는 경우에는 뒤 작업의 전용 변경을 폐기한다.
변경 파일: IdbDatabase, IdbKey, IdbDatabaseTest, 작업 계획과 기능 표.
검증 결과: JRE 6u45 집중 검사 11건 통과(build/p63-11-a2-b-focus.log). 고유 인덱스 실패 후 레코드와 인덱스 유지, 삭제·중단 후 생성 키, 합산 용량 초과 시 트랜잭션 롤백을 확인했다.
미해결 사항: 범위 커서와 스크립트 요청·트랜잭션 이벤트, 영속 파일 및 실제 페이지 검증.
다음 작업 번호: P63-11-a2-c.

=== P63-11-a2-a IndexedDB 카탈로그와 트랜잭션 예약 (2026-12-16) ===
현재 작업 번호: P63-11-a2-a 완료. P63-11-a2의 인덱스와 커서는 진행 중이다.
완료한 내용: 오리진별 메모리 카탈로그, 버전 변경 전용 작업, 겹치는 범위의 생성 순서 예약과 범위가 다른 동시 쓰기, 커밋과 롤백을 구현했다. 카탈로그 초기화 시 이전 DB와 대기·진행 트랜잭션을 무효화한다.
변경 파일: IdbCatalog, IdbDatabase, IdbFailure, IdbDatabaseTest, 계획·설계·기능 표.
검증 결과: JRE 6u45 집중 검사 8건 통과(build/p63-11-a2-a-focus.log). IndexedDB 3.0 작업 초안(https://www.w3.org/TR/2026/WD-IndexedDB-3-20261030/#transaction-scheduling) §2.7.1·2.7.2의 범위별 예약 및 버전 변경 조건을 대조했다.
미해결 사항: 인덱스·키 생성기·사용량·커서, 팩토리와 요청 이벤트, 구조화 복제 영속 파일.
다음 작업 번호: P63-11-a2-b.

=== P63-11-a1-b IndexedDB 키 경로와 multiEntry (2026-12-16) ===
현재 작업 번호: P63-11-a1-b 및 P63-11-a1 완료.
완료한 내용: ECMAScript 식별자 구문을 사용하는 단일·복합 키 경로, 내장 File·Blob과 배열·문자열의 허용 속성, multiEntry의 유효 키 선택과 중복 제거 및 생성 키의 자체 속성 주입을 구현했다.
변경 파일: IdbKeyPath, IndexedDbKeys, IndexedDbKeysTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 검사 5건 통과(build/p63-11-a1-b-focus.log). 경로 순회, 이터레이터 변환·오류 종료, 키 중복 제거, 상속 속성 회피와 생성 키 주입을 확인했다. IndexedDB 3.0 작업 초안(https://www.w3.org/TR/2026/WD-IndexedDB-3-20261030/) §2.5 및 §7을 대조했다.
미해결 사항: 객체 저장소, 트랜잭션·인덱스와 스크립트 요청, 구조화 복제 값의 저장.
다음 작업 번호: P63-11-a2 객체 저장소·트랜잭션.

=== P63-11-a1-a IndexedDB 키와 범위 (2026-12-16) ===
현재 작업 번호: P63-11-a1-a 완료, IndexedDB 팩토리와 저장소는 진행 중이다.
완료한 내용: 저장소의 불변 키 타입과 비교, 자바스크립트 키 변환과 IDBKeyRange 바인딩을 구현했다. 숫자·날짜·문자열·바이너리·배열의 순서를 보존하고 서로 다른 입력의 가변 데이터는 분리한다.
변경 파일: IdbKey, IdbKeyRange, IndexedDbKeys, IndexedDbKeysTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 검사 3건 통과(build/p63-11-a1-a-focus.log). 잘못된 키·분리 버퍼·순환·홀, 음의 0·무한대, 범위의 끝 포함 그리고 원본 및 반환 배열의 변경 격리를 확인했다. W3C IndexedDB 3.0 2026-10-30 작업 초안(https://www.w3.org/TR/2026/WD-IndexedDB-3-20261030/)의 키 비교와 변환·범위를 2026-12-16 대조했다.
미해결 사항: 키 경로와 multiEntry, 객체 저장소·트랜잭션, 팩토리 노출, 파일 영속화와 실제 페이지 검사.
다음 작업 번호: P63-11-a1-b.

=== P63-13-k4 FileSystem 실제 HTML5test 검증 (2026-12-16) ===
현재 작업 번호: P63-13-k4 및 P63-13-k 완료.
완료한 내용: tools/html5test에 컴포넌트의 FileSystem API를 페이지 이동 전에 켜는 --file-system을 추가하고 실행 및 사용자 안내를 갱신했다.
변경 파일: Html5TestCheck, tools/html5test의 AGENTS·README, README, 개발 계획·진행 문서·기능 표·HTML5test 기록.
검증 결과: JRE 6u45 Maven FileSystem 집중 회귀 10건과 전체 reactor 빌드 성공(build/p63-13-k-maven.log). 실제 HTML5test 기본 컴포넌트와 데스크톱에서 두 FileSystem 행은 No, 활성 컴포넌트에서 두 행은 Yes였다. 세 구성 모두 476/588점이고 Web SQL은 미노출이다. 활성 구성에서 파일 생성, Blob으로 쓰기, 다시 읽기, navigator 루트 동일성 및 삭제를 확인했다(build/p63-13-k-component/, build/p63-13-k-enabled/, build/p63-13-k-desktop/).
미해결 사항: 최종 전체 회귀 및 네 가지 HTML5test 구성 재검사는 P63-14에서 수행한다.
다음 작업 번호: P63-11-a IndexedDB 저장소와 트랜잭션.

=== P63-13-k2-b FileSystem 볼륨 수명 검증 (2026-12-16) ===
현재 작업 번호: P63-13-k2-b 및 P63-13-k2 완료.
완료한 내용: 같은 컴포넌트의 같은 오리진에서 PERSISTENT가 페이지 이동과 새로고침에 유지되는지 검증했다. 공개 clean은 볼륨을 비우고 활성 상태를 유지하며, 공개 dispose가 파일 데이터를 정리하므로 교체 컴포넌트의 볼륨은 빈 상태다. 기본 가상 저장소 계약은 컴포넌트 메모리 범위다.
변경 파일: FileSystemIntegrationTest, 작업 계획·계약·기능 표.
검증 결과: JRE 6u45 집중 검사 22건 통과(build/p63-13-k2-b-focus.log). 실제 Swing 문서에서 작성한 텍스트의 이동·새로고침·정리·폐기 결과를 확인했다.
미해결 사항: HTML5test의 기본과 활성 구성 및 활성 구성의 실제 작업을 검증한다.
다음 작업 번호: P63-13-k4.

=== P63-13-k3-c Worker 동기 파일 시스템 (2026-12-16) ===
현재 작업 번호: P63-13-k3-c 및 P63-13-k1·k3 완료.
완료한 내용: Worker의 동기 볼륨 요청·URL 해석, EntrySync·DirectoryReaderSync 및 FileWriterSync·FileReaderSync를 연결했다. 같은 가상 볼륨을 사용하고 기존 동기 핸들도 호스트 권한을 매번 검사한다.
변경 파일: FileSystemSyncApi, FileSystemApi, FileReaderApi, FileSystemIntegrationTest, 계획·계약·기능 표.
검증 결과: JRE 6u45 집중 검사 21건 통과(build/p63-13-k3-c-focus.log). 실제 전용 Worker에서 동기 생성·복사·이동·URL 조회·쓰기·절단 및 파일 바이트 읽기, 기존 작성기·디렉터리·함수의 권한 해제를 확인했다. Window의 동기 진입점은 노출되지 않는다.
미해결 사항: PERSISTENT의 컴포넌트 종료 이후 유지 범위와 실제 HTML5test 기본·활성 구성 검사.
다음 작업 번호: P63-13-k4의 검사 도구 활성 설정 및 P63-13-k2-b 영속 저장.

=== P63-13-k3-b FileWriter 비동기 쓰기 (2026-12-16) ===
현재 작업 번호: P63-13-k3-b 완료, Worker 동기 인터페이스는 진행 중이다.
완료한 내용: FileEntry.createWriter의 비동기 FileWriter를 연결했다. 상태와 커서, Blob 쓰기, seek·truncate, abort, 진행·완료·오류 이벤트를 가상 저장소에 적용한다. 실제 쓰기 직전 권한과 파일 참조를 다시 검사한다.
변경 파일: FileWriterApi, FileSystemApi, FileSystemStore, FileSystemIntegrationTest, 계획·계약·기능 표.
검증 결과: JRE 6u45 집중 검사 20건 통과(build/p63-13-k3-b-focus.log). 실제 Swing 페이지에서 이벤트 순서·신뢰 여부, Blob 바이트·음수 seek·0 채움, writestart 중단, 쓰기 중 새 작업 거부와 용량 초과를 확인했다. File API: Writer 작업 초안(https://www.w3.org/TR/2012/WD-file-writer-api-20120417/)을 2026-12-16 tools/webfetch로 대조했다.
미해결 사항: Worker 동기 API, PERSISTENT 볼륨의 종료 이후 유지, 실제 HTML5test 활성 구성.
다음 작업 번호: P63-13-k3-c Worker 동기 API.

=== P63-13-k3-a FileSystem 비동기 진입점 (2026-12-16) ===
현재 작업 번호: P63-13-k3-a 완료, P63-13-k3의 작성기와 Worker 동기 API는 진행 중이다.
완료한 내용: Window·Worker의 볼륨 요청과 URL 해석, FileSystem·Entry 계열, DirectoryReader·File 읽기 및 navigator.getFileSystem의 Promise 호환 진입점을 연결했다. 활성화 상태에서 생성된 문맥에만 노출하며 기존 참조도 작업마다 권한을 검사한다.
변경 파일: FileSystemApi, WebApis, WorkerScope, FileSystemStore, FileSystemIntegrationTest, 계획·계약·기능 표.
검증 결과: JRE 6u45 집중 검사 19건 통과(build/p63-13-k3-a-focus.log). 실제 Swing에서 두 컴포넌트의 초기 비노출, 새로고침, 프레임·Worker 상속, 기존 함수 및 객체의 권한 해제, 한글 URL 해석과 교차 오리진 거부를 검증했다. navigator 확장 근거는 W3C 편집자 초안(https://w3c.github.io/filesystem-api/, 2016-08-18 자료, 2026-12-16 도구 조회)이다.
미해결 사항: 파일 쓰기·절단·중단과 Worker 동기 인터페이스, PERSISTENT 볼륨 종료 이후 유지 정책, 실제 HTML5test 활성 구성.
다음 작업 번호: P63-13-k3-b FileWriter.

=== P63-13-k2-a FileSystem 가상 파일 트리 (2026-12-16) ===
현재 작업 번호: P63-13-k2-a 완료. P63-13-k2의 영속 볼륨 수명 검증 및 스크립트 연결 진행 중.
완료한 내용: 오리진과 저장 유형별 컴포넌트 메모리 파일 트리를 구현했다. 경로 해석, 용량·깊이 한도, 쓰기와 절단, 복사·이동·삭제 및 권한 변경을 같은 저장소 잠금으로 처리한다. clean은 파일 데이터와 지난 세대의 접근 참조를 무효화한다.
변경 파일: FileSystemStore, FileSystemStoreTest, BrowserSession, PageRuntime, HostEnvironment, 계획·계약·기능 표·설계 문서.
검증 결과: JRE 6u45 공개 API 및 저장소 집중 검사 16건 통과(build/p63-13-k2-focus.log). 앞선 SVG 변경을 패키징한 같은 JRE의 Maven SVG 회귀 109건 통과(build/p63-svg-latest-maven.log). 실제 HTML5test 컴포넌트·데스크톱에서 svg.foreignobject와 svg.filters 모두 Yes, 476/588(build/p63-svg-latest-component/, build/p63-svg-latest-desktop/).
미해결 사항: PERSISTENT 볼륨의 컴포넌트 종료 이후 유지, 스크립트 파일 시스템 진입점·콜백·동기 Worker 연결 및 정책 회귀.
다음 작업 번호: P63-13-k3 스크립트 파일 API, 이어서 P63-13-k2-b와 P63-13-k1-b·k4를 검증한다.

=== P63-13-k1-a FileSystem 호스트 설정 (2026-12-16) ===
현재 작업 번호: P63-13-k1-a 완료. 스크립트 진입점과 저장소 작업은 진행 중이다.
완료한 내용: SwingWebPanel에서 컴포넌트별 FileSystem API 설정을 기본 false로 제공한다. 페이지 환경에는 세션 설정을 전달하고 폐기 후에는 접근을 차단한다.
변경 파일: SwingWebPanel, BrowserSession, PageRuntime, HostEnvironment, SwingWebPanelTest, 계획·계약·기능 표.
검증 결과: JRE 6u45 호스트 공개 API 검사 12건 통과(build/p63-13-k1-a-focus.log). 두 패널의 독립 설정, EDT 변경, clean 후 설정 유지, 폐기 후 변경 거부를 확인했다.
미해결 사항: 오리진별 가상 파일 트리, 페이지·Worker 진입점, 노출과 비활성화 뒤 스크립트 검증.
다음 작업 번호: P63-13-k2 가상 파일 트리.

=== P63-10-c3-b3-b4 SVG 뷰포트 및 다시 그리기 호환 (2026-12-16) ===
현재 작업 번호: P63-10-c3-b3-b4 완료, 상위 P63-10-c3-b3-b 진행 중.
완료한 내용: SVG 뷰포트 조상, 읽기 전용 뷰포트 치수, 기준 픽셀 길이, 레거시 콘텐츠 유형 속성 반영 및 문서 선택 해제를 연결했다. SVG 2의 다시 그리기 메서드 호환 동작을 적용했다.
변경 파일: SvgViewportBindings, SvgDomBindings, HostEnvironment, PageRuntime, DomBindingTest, MixedDocumentsIntegrationTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 95건 통과(build/p63-10-c3-b3-b4-focus.log). SVG 1.1 구조·타입·스크립트·스타일 및 SVG 2 구조 문서를 2026-12-16 tools/webfetch로 조회했다.
미해결 사항: SVG 1.1 뷰 변경과 환경별 실제 배율 및 팬, 교차 영역, 애니메이션 시계 등의 레거시 연산과 길이 배치 예외를 추적한다.
다음 작업 번호: P63-10-c3-b3-b의 나머지 레거시 연산.

=== P63-10-c3-b3-b3-b SVG와 HTML 혼합 선택 (2026-12-16) ===
현재 작업 번호: P63-10-c3-b3-b3-b 및 상위 P63-10-c3-b3-b3 완료.
완료한 내용: DOM 선택 범위가 HTML과 여러 SVG text 배치에 걸치면 문서 순서대로 SVG 글리프 강조와 복사 문자열을 HTML의 선택 조각과 조합한다.
변경 파일: TextSelections, TextSelectionIntegrationTest, 작업 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 93건 통과(build/p63-10-c3-b3-b3-b-focus.log). 실제 Swing에서 HTML 시작·끝 범위, SVG 배치 두 개와 클립보드 및 화면 강조를 검증했다.
미해결 사항: SVG 1.1 뷰포트·애니메이션 인터페이스 및 textLength의 양방향 텍스트·분리 덩어리 처리를 계속 추적한다.
다음 작업 번호: P63-10-c3-b3-b의 레거시 뷰포트·애니메이션과 길이 배치 작업.

=== P63-10-c3-b3-b3-a SVG 루트 CSS 좌표 정합 (2026-12-16) ===
현재 작업 번호: P63-10-c3-b3-b3-a 완료, 상위 P63-10-c3-b3-b3 진행 중.
완료한 내용: 인라인 SVG 루트의 CSS transform을 호스트 상자가 적용하면 SVG 래스터화 쪽에서 그 루트의 변환을 생략한다. 화면 행렬과 선택 표시도 같은 조건을 사용한다.
변경 파일: LayoutBox, DisplayListBuilder, InlineSvg, SvgImage, SvgRenderer, PageRuntime, HostEnvironment, SvgCoordinateQueries, TextSelections, MixedDocumentsIntegrationTest, TextSelectionIntegrationTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 92건 통과(build/p63-10-c3-b3-b3-a-focus.log). SVG 루트와 HTML 조상의 CSS 변환, SVG transform 특성보다 CSS transform이 우선하는 위치, Swing 픽셀 및 선택 강조 좌표를 확인했다.
미해결 사항: SVG text 배치 여러 개 또는 HTML을 가로지르는 선택을 후속 작업에서 처리한다.
다음 작업 번호: P63-10-c3-b3-b3-b.

=== P63-10-c3-b3-b2 SVG 선택 강조와 복사 (2026-12-16) ===
현재 작업 번호: P63-10-c3-b3-b2 완료, 상위 P63-10-c3-b3-b 진행 중.
완료한 내용: 같은 SVG text 배치 안의 선택에서 글리프 셀을 치환 뷰포트와 HTML CSS 변환으로 페이지 좌표에 대응시켜 강조한다. 검사한 범위의 주소 가능 문자를 기존 Swing 복사 경로에 넘긴다.
변경 파일: TextSelections, TextSelectionIntegrationTest, 작업 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 91건 통과(build/p63-10-c3-b3-b2-focus.log). CSS 변환을 거친 실제 Swing 픽셀과 Ctrl+C 복사 결과를 확인했다.
미해결 사항: 인라인 SVG 루트에 직접 준 CSS transform이 기존 두 계층을 통해 중복 적용되는 사례를 확인했다. SVG text 요소 여러 개 또는 HTML을 가로지르는 범위의 SVG 문자 처리도 후속 작업이다.
다음 작업 번호: P63-10-c3-b3-b3.

=== P63-10-c3-b3-b1 SVG 부분 문자열 선택 (2026-12-16) ===
현재 작업 번호: P63-10-c3-b3-b1 완료, 상위 P63-10-c3-b3-b 진행 중.
완료한 내용: selectSubString에서 주소 지정 가능한 문자를 원본 DOM 노드와 UTF-16 위치로 대응시켜 문서의 Selection 범위를 설정한다. 마지막 문자까지 선택할 수 있도록 SVG 1.1의 초과 개수 절단 동작을 채택했다.
변경 파일: SvgDomTree, SvgElement, SvgText, SvgTextMetric, SvgTextQueries, DomBindingTest, 작업 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 82건 통과(build/p63-10-c3-b3-b1-focus.log). SVG 1.1 §10.17.1(https://www.w3.org/TR/SVG11/text.html#InterfaceSVGTextContentElement)과 SVG 2 §11을 2026-12-16 tools/webfetch로 대조했다.
미해결 사항: 선택 강조와 클립보드 복사에 SVG 글리프 배치를 연결한다.
다음 작업 번호: P63-10-c3-b3-b2.

=== P63-10-c3-b3-a SVG 텍스트 길이 보정 (2026-12-16) ===
현재 작업 번호: P63-10-c3-b3-a 완료, 상위 P63-10-c3-b3 진행 중.
완료한 내용: 연속 가로 텍스트의 textLength를 간격과 글리프 배율에 적용하고 문자 위치·폭 및 부분 문자열 길이를 같은 배치에서 구한다. 중첩 tspan은 자손부터 보정한다.
변경 파일: SvgText, SvgTextMetric, SvgTextQueries, DomBindingTest, SvgDecoderTest, 작업 계획과 기능 표 및 SVG 진행 문서.
검증 결과: JRE 6u45 집중 시험 81건 통과(build/p63-10-c3-b3-a-focus.log), sourcecheck 위반 0건. SVG 2 §11(https://www.w3.org/TR/SVG2/text.html#ResolveTextLength)을 2026-12-16 도구로 대조했다.
미해결 사항: 절대 좌표로 나뉜 덩어리의 길이 보정, 분리할 수 없는 양방향 조판 구간 내 간격 분배, 텍스트 선택과 레거시 뷰포트·애니메이션 연산.
다음 작업 번호: P63-10-c3-b3-b.

=== P63-10-c3-b2 SVG 길이·점 목록 (2026-12-16) ===
현재 작업 번호: P63-10-c3-b2 완료.
완료한 내용: x·y·dx·dy의 SVGAnimatedLengthList와 polygon·polyline의 SVGPointList를 연결했다. 속성 재대입, 항목 변경·분리, 인덱스 접근 및 읽기 전용 animVal을 처리한다.
변경 파일: SvgReflectedList, SvgLengthList, SvgPointList, SvgAnimatedLength, SvgDomBindings, SvgTextQueries, SvgTransformBindings, SvgImage, DomBindingTest, MixedDocumentsIntegrationTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 79건 통과(build/p63-10-c3-b2-focus.log). 퍼센트 축과 목록 변경에 따른 문자 좌표 및 다각형 픽셀을 확인했다. SVG 2 텍스트·도형 DOM 인터페이스를 2026-12-16 대조했다.
미해결 사항: 명시적 textLength의 그리기 보정, 텍스트 선택 및 SVG 1.1 레거시 멤버는 P63-10-c3-b3에서 추적한다.
다음 작업 번호: P63-10-c3-b3.

=== P63-10-c3-b1 SVG 텍스트 문자 측정 (2026-12-16) ===
현재 작업 번호: P63-10-c3-b1 완료.
완료한 내용: 실제 글리프 배치에서 문자 수·길이·시작·끝·경계·회전과 점에 해당하는 문자 인덱스를 반환한다. 하위 tspan, rotate 목록 반영 및 textLength의 계산 기본값을 연결했다.
변경 파일: SvgTextQueries, SvgTextMetric, SvgText, SvgImage, SvgRenderer, SvgAnimatedLength, SvgDomBindings, DomBindingTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 77건 통과(build/p63-10-c3-b-focus.log), sourcecheck 위반 0건. SVG 2 텍스트 장(https://www.w3.org/TR/SVG2/text.html)을 2026-12-16 tools/webfetch로 조회했다.
미해결 사항: 길이 목록과 점 목록, 명시적 textLength의 그리기 보정, 텍스트 선택과 남은 SVG 1.1 레거시 멤버를 계속 추적한다.
다음 작업 번호: P63-10-c3-b2.

=== P63-10-c3-a SVG 마커 방향과 각도 (2026-12-16) ===
현재 작업 번호: P63-10-c3-a 완료.
완료한 내용: SVGAngle과 SVGAnimatedAngle, 방향 유형 및 orient·orientAngle 반영, createSVGAngle·setOrientToAngle·setOrientToAuto를 연결했다. 각도 단위 변환과 실제 마커 다시 그리기를 검증했다.
변경 파일: SvgAnimatedAngle, SvgDomBindings, SvgImage, DomBindingTest, MixedDocumentsIntegrationTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 76건 통과(build/p63-10-c3-a-focus.log), sourcecheck 위반 0건. SVG 2 §13.12.1(https://www.w3.org/TR/SVG2/painting.html#InterfaceSVGMarkerElement), §4.5.3(https://www.w3.org/TR/SVG2/types.html#InterfaceSVGAngle)을 2026-12-16 조회했다.
미해결 사항: SVG 텍스트와 나머지 레거시 연산을 P63-10-c3-b에서 추적한다.
다음 작업 번호: P63-10-c3-b.

=== P63-10-c2-b2 SVG 변환 목록 및 값 생성 (2026-12-16) ===
현재 작업 번호: P63-10-c2-b2, P63-10-c2-b 및 P63-10-c2 완료.
완료한 내용: SVGTransform의 유형·각도·실시간 행렬과 SVGTransformList의 목록 연산·인덱스 쓰기·행렬 합성을 연결했다. SVG 루트의 길이·점·사각형·행렬·변환 생성 메서드를 제공한다.
변경 파일: SvgTransformBindings, SvgTransformList, SvgTransformValue, SvgAnimatedLength, SvgDomBindings, MatrixBindings, SvgImage, SvgTransforms, DomBindingTest, MixedDocumentsIntegrationTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 74건 통과(build/p63-10-c2-b2-focus.log), sourcecheck 위반 0건. 실시간 행렬·리스트 갱신·분리 객체·Swing 화소·Canvas/DOMMatrix 회귀를 확인했다. SVG 2 좌표계 규격(https://www.w3.org/TR/SVG2/coords.html)을 2026-12-16 tools/webfetch로 조회했다.
미해결 사항: 2D 변환을 지원하며 시간 애니메이션은 별개다. 각도 생성과 마커·텍스트의 레거시 연산은 P63-10-c3에서 추적한다.
다음 작업 번호: P63-10-c3.

=== P63-10-c2-b1 SVG 뷰포트 행렬 (2026-12-16) ===
현재 작업 번호: P63-10-c2-b1 완료.
완료한 내용: getCTM·getScreenCTM·getTransformToElement를 SVG 렌더러의 중첩 뷰박스 변환과 인라인 SVG 상자의 HTML 뷰포트 위치·CSS 변환에 연결했다.
변경 파일: SvgCoordinateQueries, SvgDomBindings, SvgImage, SvgRenderer, HostEnvironment, PageRuntime, PagePresentation, DomBindingTest, MixedDocumentsIntegrationTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 59건 통과(build/p63-10-c2-b1-focus.log). 중첩 SVG와 각 요소 상대 행렬, CSS 변환을 포함한 화면 행렬 및 실제 Swing 화소를 검증했다. SVG 2 §4.4.2(https://www.w3.org/TR/SVG2/types.html#InterfaceSVGGraphicsElement)를 2026-12-16 조회했다.
미해결 사항: SVGTransform 객체와 목록, 루트 기본 생성 메서드는 P63-10-c2-b2에서 연결한다.
다음 작업 번호: P63-10-c2-b2.

=== P63-10-c2-a SVG 로컬 기하 질의 (2026-12-16) ===
현재 작업 번호: P63-10-c2-a 완료.
완료한 내용: 렌더러의 로컬 윤곽으로 getTotalLength·getPointAtLength·isPointInFill·isPointInStroke를 계산한다. 반영 속성 pathLength, 분리 경로 구간 및 채움 규칙을 검증했다.
변경 파일: SvgGeometryQueries, SvgDomBindings, SvgImage, SvgRenderer, DomBindingTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 57건 통과(build/p63-10-c2-a-focus.log). SVG 2 §4.4.3(https://www.w3.org/TR/SVG2/types.html#InterfaceSVGGeometryElement)을 2026-12-16 조회했다.
미해결 사항: 곡선 길이는 로컬 사용자 단위에서 평탄화해 계산한다. 좌표 변환과 변환 목록은 P63-10-c2-b에서 이어서 구현한다.
다음 작업 번호: P63-10-c2-b.

=== P63-10-c1 SVG 요소 프로토타입 및 기하 반영 (2026-12-16) ===
현재 작업 번호: P63-10-c1 완료.
완료한 내용: SVG 1.1과 SVG 2의 요소별 프로토타입을 추가했다. 도형, 그래디언트와 마스크 등 정의 요소, 링크·이미지 및 뷰포트의 길이·문자열·열거·뷰박스 반영을 연결했다.
변경 파일: SvgMoreElements, SvgElementReflections, SvgDomBindings, SvgFilterBindings, SvgAnimatedLength, SvgAnimatedScalar, DomBindingTest, 계획과 기능 표.
검증 결과: JRE 6u45 집중 시험 56건 통과(build/p63-10-c1-focus.log), sourcecheck 위반 0건. XML 파서, 인라인 HTML 및 분리 요소로 타입과 실시간 값을 확인했다. SVG IDL 판본 1.1(https://www.w3.org/TR/SVG11/idl.html)과 2(https://www.w3.org/TR/SVG2/idlindex.html)를 2026-12-16 tools/webfetch로 확인했다.
미해결 사항: 좌표계·변환 목록·기하 연산과 텍스트·레거시 연산의 남은 항목은 후속 작업에서 처리한다.
다음 작업 번호: P63-10-c2.

=== P63-10-b SVG 필터 DOM (2026-12-16) ===
현재 작업 번호: P63-10-b 완료.
완료한 내용: SVGFilterElement와 25개 필터·보조 요소의 프로토타입, 열거 상수, 길이·문자열·숫자·정수·열거·불리언·숫자 목록·가로세로비 반영 및 표준편차 설정을 연결했다. feOffset 속성 변경이 기존 필터의 다시 그리기로 이어진다.
변경 파일: SvgFilterBindings, SvgAnimatedScalar, SvgAnimatedNumbers, SvgAnimatedAspectRatio, SvgDomBindings, SvgImage, DomBindingTest, MixedDocumentsIntegrationTest, 계획·기능 표·계약·HTML5test 문서.
검증 결과: JRE 6u45 집중 시험 55건(build/p63-10-b-focus.log), Maven verify(Svg 필터, 비디오·PDF 프로필) 브라우저 90건 및 데스크톱 기동 통과(build/p63-10-b-maven.log). 컴포넌트·데스크톱 실제 HTML5test 모두 476/588, svg.filters Yes(build/p63-10-b-component, build/p63-10-b-desktop). Filter Effects Level 1(https://www.w3.org/TR/filter-effects-1/)과 SVG 2 데이터 유형(https://www.w3.org/TR/SVG2/types.html)을 2026-12-16 tools/webfetch로 조회했다.
미해결 사항: 시간에 따른 SVG 애니메이션 및 광원 효과의 화소 연산 범위는 API 계약 5.68과 IMG-07에 기록했다.
다음 작업 번호: P63-10-c.

=== P63-10-a SVG foreignObject (2026-12-16) ===
현재 작업 번호: P63-10-a 완료.
완료한 내용: SVGForeignObjectElement의 실시간 치수와 getBBox를 연결했다. 인라인 SVG와 SVG 이미지에서 XHTML·CSS를 SVG 좌표에 그리며 스냅샷은 외부 리소스 연결 없이 구성한다.
변경 파일: SvgDomBindings, SvgAnimatedLength, SvgBounds, SvgRenderer, SvgForeignContent, DomBindingTest, SvgDecoderTest, MixedDocumentsIntegrationTest, 계획·기능 표·계약·HTML5test 문서.
검증 결과: JRE 6u45 집중 시험 52건(build/p63-10-a-focus.log), Maven verify(Svg 필터, 비디오·PDF 프로필) 브라우저 87건 및 데스크톱 기동 통과(build/p63-10-a-maven.log). 실제 HTML5test 컴포넌트와 데스크톱은 각각 475/588이고 svg.foreignobject Yes다(build/p63-10-a-component, build/p63-10-a-desktop). SVG 2 §12(https://www.w3.org/TR/SVG2/embedded.html)를 2026-12-16 tools/webfetch로 조회했다.
미해결 사항: 스냅샷 스타일, 포인터 및 외부 리소스의 범위는 API 계약 5.67에 기록했다.
다음 작업 번호: P63-10-b.

=== P63-13-h 캔버스 히트 영역 (2026-12-16) ===
현재 작업 번호: P63-13-h 완료.
완료한 내용: 캔버스 영역 등록·제거·영역 초기화를 추가했다. 기본 경로와 클립 및 투명 사각형을 반영하며 CSS 변환·크기를 적용한 포인터 위치에 MouseEvent.region을 채운다.
변경 파일: PageInput, MouseEvent, DomInterfaces, PageScripts, CanvasBindings, CanvasSurface, Context2D, Context2DBindings, HitRegions, CanvasExtrasTest, CanvasIntegrationTest, 계획·기능 표·계약·HTML5test 문서.
검증 결과: JRE 6u45 집중 시험 18건(build/p63-13-h-focus.log), Maven verify(Canvas 필터, 비디오·PDF 프로필) 브라우저 95건·PDF 2건 및 데스크톱 기동 통과(build/p63-13-h-maven.log). 컴포넌트와 데스크톱에서 HTML5test canvas.hittest Yes, 각각 474/588(build/p63-13-h-component, build/p63-13-h-desktop). W3C 2015 권고안(https://www.w3.org/TR/2015/REC-2dcontext-20151119/)을 2026-12-16 tools/webfetch로 확인했다.
미해결 사항: OS 접근성 가상 영역과 scrollPathIntoView는 기능 표 WEB-05i에 기록했다.
다음 작업 번호: P63-10(SVG DOM 및 렌더링), P63-09-b·c 배포 범위 확인 대기.

=== P63-08-e3 MediaRecorder와 MediaStream 연결 (2026-12-16) ===
현재 작업 번호: P63-08-e3, P63-08-e 및 P63-08 완료.
완료한 내용: MediaStream의 로컬 PCM·원격 오디오·영상 스냅샷을 녹음기에 연결했다. 시작·일시정지·재개·조각 요청·자동 종료를 구현하고 BlobEvent에 연속 컨테이너의 조각을 반환한다.
변경 파일: MediaRecorderApi, RecorderFormat, RecordingSession, CaptureFeed, MediaStreamApi, RtcLiveAudio, WebApis, MediaRecorderApiTest, WebmSwingTest, 계획과 기능 표·계약·HTML5test 문서.
검증 결과: JRE 6u45 직접 시험 21건 통과(build/p63-08-e3-focus.log), Maven verify(MediaRecorder 필터, 비디오·PDF 프로필)에서 브라우저 3건과 선택 비디오 1건 및 데스크톱 기동 성공(build/p63-08-e3-maven.log). 실제 HTML5test 컴포넌트·데스크톱은 각각 473/588이고 rtc.recorder Yes다(build/p63-08-e3-packaged-component, build/p63-08-e3-desktop).
미해결 사항: 출력 코덱·비트율 및 버퍼 한도는 API 계약 5.65에 기록했다. 합성 장치로 실제 캡처 경로를 시험했다.
다음 작업 번호: P63-09-b·c.

=== P63-08-e2 WebM 및 Ogg 녹음 컨테이너 (2026-12-16) ===
현재 작업 번호: P63-08-e2 완료.
완료한 내용: Vorbis 오디오·VP8 키 프레임을 다중 트랙 WebM 초기화·클러스터로 출력한다. Ogg Vorbis·FLAC을 페이지 순서와 종료 그라뉼을 유지한 채 전달하며, PCM16 verbatim FLAC은 샘플 번호 및 CRC를 기록한다.
변경 파일: WebmRecordingWriter, OggRecordingWriter, FlacPcmEncoder, RecordingMuxTest, 계획·진행 문서.
검증 결과: JDK/JRE 6u45 집중 시험 18건 통과(build/p63-08-e2-focus.log), sourcecheck 위반 0건. FFmpeg 독립 복호에서 Ogg FLAC의 20,772 PCM 바이트가 기준과 완전히 일치했고 WebM Vorbis의 2,359프레임과 마지막 패딩을 확인했다. RFC 9639(https://www.rfc-editor.org/rfc/rfc9639.html)를 2026-12-16 tools/webfetch로 조회했다.
미해결 사항: 실제 MediaStream과 VP8 모듈 구동, MIME·상태·데이터 이벤트 및 문서 수명은 P63-08-e3에서 연결한다.
다음 작업 번호: P63-08-e3.

=== P63-08-e1 녹음용 Vorbis PCM 인코더 (2026-12-16) ===
현재 작업 번호: P63-08-e1 완료.
완료한 내용: 모노·스테레오 PCM16의 8–48kHz 입력에서 Vorbis I 식별·주석·설정 헤더와 규격의 겹침 MDCT·플로어·잔차 패킷을 작성한다. Ogg 시험의 첫 그라뉼과 종료 패딩을 재생 길이에 맞췄다.
변경 파일: VorbisPcmEncoder, VorbisFloor1, VorbisPcmEncoderTest, 계획·진행 문서.
검증 결과: JDK/JRE 6u45 집중 시험 13건 통과(build/p63-08-e1-focus.log), sourcecheck 위반 0건. 독립 FFmpeg 복호의 16kHz 스테레오 결과는 기준과 같은 5,193프레임이며 상대 RMS 오차는 0.255%였다. Xiph Vorbis I(https://xiph.org/vorbis/doc/Vorbis_I_spec.html), W3C MediaStream Recording(https://www.w3.org/TR/mediastream-recording/) 및 WebM Container Guidelines(https://www.webmproject.org/docs/container/)를 2026-12-16 tools/webfetch로 조회했다.
미해결 사항: WebM·Ogg 출력과 이벤트 조각, 선택 영상, MediaStream 연결 및 실제 HTML5test는 P63-08-e2·e3에서 진행한다.
다음 작업 번호: P63-08-e2.

=== P63-08-d3 HLS·DASH HTTP 및 독립 문서 재생 (2026-12-16) ===
현재 작업 번호: P63-08-d3 및 P63-08-d 완료.
완료한 내용: 매니페스트 MIME·확장자를 일반 미디어 요소와 독립 미디어 문서에서 인식하고 canPlayType이 선택 코덱에 맞게 응답하게 했다. 하위 요청에 기존 CSP·쿠키·공통 헤더·취소 규칙을 적용하며 HTTP 바이트 범위의 응답 위치를 검사한다. 독립 문서는 탐색 응답의 매니페스트를 재사용한다.
변경 파일: PageResources·NetworkPageLoader, MediaRequestSource·MediaElements, AdaptiveStream·MimeTypes, AdaptiveNetworkPlaybackTest·WebmSwingTest, 계획·진행·계약·기능 표·HTML5test 문서.
검증 결과: JDK/JRE 6u45 HTTP·스트림 집중 시험 8건 및 선택 영상 1건 통과(build/p63-08-d3-focus.log, build/p63-08-d3-video-focus.log), Maven Dash 필터 브라우저 8건·영상 1건·PDF 1건 및 데스크톱 실행 성공(build/p63-08-d3-maven.log). sourcecheck 위반 0건. 실제 컴포넌트와 데스크톱 각각 471/588, streaming.type.hls·dash Yes, 두 스트림 모두 1.05초 FLAC 재생 완료.
미해결 사항: HLS의 MPEG-2 TS는 P63-09-b의 지원 코덱을 평가한다. AAC 변형은 계속 거부한다. 재생 품질은 지원 표현 중 정적으로 선택한다.
다음 작업 번호: P63-08-e.

=== P63-08-d2 적응형 미디어의 분할 입력 재생 (2026-12-16) ===
현재 작업 번호: P63-08-d2 완료.
완료한 내용: 적응형 입력 판독기가 지원하는 변형·표현만 선택하고 초기화·바이트 범위·조각을 MediaSource와 같은 StreamingInput으로 전달한다. HLS AES-128 identity 키와 초기화 벡터, 순번 기반 라이브 목록 갱신, DASH 표현의 시간축과 재요청 생략, 읽은 구간의 메모리 회수를 연결했다.
변경 파일: AdaptiveFormat, AdaptiveStream, DashManifest, MediaBuffer·StreamingInput·StreamingPlayback, AdaptiveStreamTest, 계획·진행 문서.
검증 결과: JDK/JRE 6u45 집중 시험 90건 통과(build/p63-08-d2-focus.log), sourcecheck 위반 0건. HLS 범위와 AAC 변형 생략, 독립 JRE AES 암호 조각·라이브 갱신, DASH 템플릿, 패킹 MP3 및 취소를 확인했다. 8kHz FLAC이 공통 48kHz PCM 재생 시간축에 원래 620Hz 신호로 전달됐다.
미해결 사항: 일반 HTTP·독립 미디어 문서, 선택 영상, canPlayType과 HTML5test는 P63-08-d3에서 검증한다.
다음 작업 번호: P63-08-d3.

=== P63-08-d1 HLS와 DASH 매니페스트 판독 (2026-12-15) ===
현재 작업 번호: P63-08-d1 완료.
완료한 내용: HLS 마스터·미디어 재생 목록의 변형, 대체 오디오, 세그먼트·초기화 바이트 범위, 시퀀스 및 AES-128 설정을 구분한다. DASH MPD의 Period·AdaptationSet·Representation, BaseURL 상속과 SegmentTemplate·SegmentList·SegmentBase, SegmentTimeline의 제한된 음수 반복과 실시간 창을 해석한다.
변경 파일: HlsManifest, DashManifest, SegmentResource, AdaptiveManifestTest, 계획·진행 문서.
검증 결과: JDK/JRE 6u45 집중 시험 85건 통과(build/p63-08-d1-focus.log), sourcecheck 위반 0건. 경계·간접 범위·잘못된 XML·숫자 오버플로·시간창을 검사했다. IETF RFC 8216(https://datatracker.ietf.org/doc/html/rfc8216)과 DASH-IF Timing Model(https://dashif.org/Guidelines-TimingModel/) 및 IOP v4.2(https://dashif.org/docs/DASH-IF-IOP-v4.2-clean.htm)를 2026-12-15 tools/webfetch로 조회했다.
미해결 사항: 미디어 획득과 증분 재생, MIME/코덱 지원 질의 및 실제 검사 연결은 P63-08-d2·d3에서 진행한다.
다음 작업 번호: P63-08-d2.

=== P63-08-c3 Clear Key를 사용하는 직접 MP4와 MediaSource (2026-12-15) ===
현재 작업 번호: P63-08-c3 및 P63-08-c 완료.
완료한 내용: 보안 Window에서 HTMLMediaElement의 키 연결과 MediaEncryptedEvent를 제공한다. 직접 MP4 및 SourceBuffer는 초기화 정보를 알리고, 보호 표본의 키 대기와 키 갱신에 따른 재생 재개를 처리한다. 한 요소에 연결된 MediaKeys의 수명과 문서 종료 시 키 삭제를 관리한다. 교차 오리진 리디렉션의 초기화 데이터는 가린다.
변경 파일: ClearKeyApi·ClearKeyObjects·WebApis, MediaElements·PageScripts·MediaRequestSource·PageResources, MediaPlayer·MediaProtection·ContainerAudio·Mp4File·MediaSegments·IsoMediaSegments·StreamingPlayback, SourceBufferObject·MediaSourceObject, EncryptedPlaybackTest 및 문서.
검증 결과: JRE 6u45 집중 시험 78건 통과(build/p63-08-c3-focus.log), Maven 필터 4건 및 데스크톱 실행 성공(build/p63-08-c3-maven.log), sourcecheck 위반 0건. 기본 컴포넌트와 데스크톱에서 실제 HTML5test 471/588과 streaming.eme Yes, 같은 문서 CBCS 0.256초 완주 및 Widevine NotSupportedError를 확인했다.
미해결 사항: FLAC 이외의 EME 코덱, 영속 키, 상용 키 시스템은 지원 범위 밖이다. 미디어 요청의 CORS 모드는 기존 동작을 따른다.
다음 작업 번호: P63-08-d.

=== P63-08-c2-b MP4 암호 표본 색인과 FLAC PCM (2026-12-15) ===
현재 작업 번호: P63-08-c2-b 및 P63-08-c2 완료.
완료한 내용: MP4 FLAC의 enca·sinf·tenc로 방식을 식별하고 규격의 연속 pssh·senc·saiz·saio·seig 그룹 정보를 보존했다. 표본별 키 조회와 복호를 FLAC 프레임에 적용하며 대기 뒤 같은 표본부터 진행할 수 있다.
변경 파일: Mp4File·Mp4Track·Mp4Encryption, Mp4FlacSource·FlacDecoder·BlockPcmSource, MediaKeySource, Mp4EncryptionTest·Mp4TestBuilder·cenc-ctr.mp4, 계획·진행·HTML5test 문서.
검증 결과: JDK/JRE 6u45 집중 시험 48건 통과(build/p63-08-c2-b-focus.log), sourcecheck 위반 0건. FFmpeg가 쓴 CENC MP4와 Java 6 표준 AES가 암호화한 CBCS 조각을 독립 FFmpeg PCM 해시와 대조했다. 별도 saiz·saio, 조각별 키 교체, 누락 키 재시도, 일부 입력 손상을 확인했다.
미해결 사항: MP4 FLAC의 보호 설명은 샘플 항목 하나를 사용한다. HTMLMediaElement 및 SourceBuffer에서 키 요청·대기·복호 후 재생 재개는 P63-08-c3에 남아 있다.
다음 작업 번호: P63-08-c3.

=== P63-08-c2-a CENC 표본 복호 (2026-12-15) ===
현재 작업 번호: P63-08-c2-a 완료.
완료한 내용: ISO/IEC 23001-7:2016 §9–10에 맞춰 CENC의 8·16바이트 IV와 평문 사이를 이어가는 64비트 AES-CTR, CBCS의 서브샘플별 IV 초기화와 crypt/skip 패턴, 불완전한 블록 보존을 구현했다. 키 대기와 손상된 데이터를 구분한다.
변경 파일: SampleEncryption, MediaException, SampleEncryptionTest, 계획·진행 문서.
검증 결과: JDK/JRE 6u45 집중 시험 23건 통과(build/p63-08-c2-a-focus.log), sourcecheck 위반 0건. NIST SP 800-38A 및 Java 6 AES 참조로 샘플 전체, 평문 범위, 카운터 순환, CBC 체인과 손상 서브샘플을 확인했다. ISO/IEC 23001-7:2016 공개 발췌(https://standards.iteh.ai/catalog/standards/iso/2ec06b80-4aa5-4905-832e-eb75b37a5bf8/iso-iec-23001-7-2016)를 2026-12-15 tools/webfetch로 조회했다.
미해결 사항: 컨테이너의 보호 메타데이터와 복호 경로 연결은 P63-08-c2-b에서 진행한다.
다음 작업 번호: P63-08-c2-b.

=== P63-08-c1 Clear Key 임시 세션과 키 메시지 (2026-12-15) ===
현재 작업 번호: P63-08-c1 완료.
완료한 내용: 보안 Window에서 org.w3.clearkey 임시 세션을 구성하고 지원 코덱·보호 스킴을 협의한다. keyids와 Common SystemID PSSH 초기화, UTF-8 JWK Set 갱신, MediaKeyMessageEvent와 MediaKeyStatusMap 순회, 제거·종료를 구현했다. 키는 세션에 저장하며 Java 재생 경로에는 독립 복사본을 반환한다.
변경 파일: ClearKeyApi·ClearKeyConfiguration·ClearKeyObjects·ClearKeyMessages, ProtectionHeaders, CryptoApi의 Base64url 처리 재사용, WebApis·WindowGlobals, ClearKeyApiTest, 계획·진행 문서.
검증 결과: JDK/JRE 6u45 집중 시험 18건 통과(build/p63-08-c1-focus.log), sourcecheck 위반 0건. 보안 상태, Clear Key 선택, 비인가 키 시스템과 AAC·영속 세션 거부, 손상 PSSH·라이선스, 프라미스 및 메시지 이벤트 순서를 검증했다. W3C EME REC 2017-09-18과 ISO Common Encryption Group Note 2024-07-18 및 cenc 초기화 2026-06-04판을 2026-12-15 tools/webfetch로 조회했다.
미해결 사항: MP4 표본 복호는 P63-08-c2, HTMLMediaElement 연결 및 실제 HTML5test는 P63-08-c3에서 진행한다.
다음 작업 번호: P63-08-c2-a.

=== P63-08-b3 MediaSource의 진행 중 재생과 실제 브라우저 검사 (2026-12-15) ===
현재 작업 번호: P63-08-b3 및 P63-08-b 완료.
완료한 내용: SourceBuffer의 시각·추가 창·삭제 구간을 MediaPlayer 시간축으로 전달한다. FLAC이 스트림 종료 전 재생되며 재생 구간을 소진한 뒤 다음 조각이 오면 같은 출력에서 이어진다. 선택 모듈은 VP8·VP9·AV1의 WebM 화면과 별도 오디오 버퍼의 재생 트랙을 지원한다.
변경 파일: StreamingInput, StreamingPlayback, MediaBuffer, MediaPlayer, PlaybackListener, TrackPlayback, MediaElements, PlaybackTracks, MediaSourceApiTest, WebmSwingTest, 늦게 추가하는 FLAC 시험 파일, 문서.
검증 결과: JRE 6u45 Maven MediaSource 필터 브라우저 7건 및 선택 모듈 시험과 데스크톱 기동 성공(build/p63-08-b3-maven-verified.log). 선택 모듈 전용 집중 시험 2건 통과(build/p63-08-b3-video-focus.log). 실제 HTML5test 세 구성에서 471/588과 MSE·WebM Opus·Vorbis Yes를 확인했다. 선택 모듈을 켠 두 구성에서 VP8·VP9·AV1 스트리밍 행이 Yes였다. 실제 페이지에서 조각화 FLAC을 추가해 세 구성 모두 ended:1:1.05를 확인했다.
미해결 사항: 기본 배포는 AAC를 계속 거부하며 MPEG-2 TS 재생은 P63-09-b와 함께 검토한다. 현재 버퍼는 삭제 후에도 예측 참조를 보존하므로 장시간 연속 추가에는 버퍼당 인코딩 바이트 한도가 적용된다.
다음 작업 번호: P63-08-c1.

=== P63-08-b2 MediaSource 객체 URL과 SourceBuffer 갱신 (2026-12-15) ===
현재 작업 번호: P63-08-b2 완료.
완료한 내용: 창의 MediaSource·SourceBuffer·SourceBufferList에 객체 URL, 형식 질의, 작업 이벤트, appendBuffer·abort·remove·endOfStream을 연결했다. 기존 Blob URL 파티션과 CSP media-src를 적용하고 바이트 복사와 백그라운드 구분, 제거·중단 시 늦은 작업 격리를 검증했다.
변경 파일: MediaSourceApi, MediaSourceObject, SourceBufferObject, MediaBuffer, 바이트 스트림 시간 구간, BlobUrlStore·UrlApi, MediaElements·PageScripts·WindowGlobals, PageResources·PageRuntime, MediaSourceApiTest, StaticStateAuditTest.
검증 결과: JDK/JRE 6u45 집중 검사 60건 통과(build/p63-08-b2-focus.log). 실제 로컬 HTTP 문서에서 CSP 차단, 오리진이 다른 객체 URL 조회 거부, 독립 배열 복사, 비동기 이벤트 순서를 확인했다. sourcecheck 위반 0건.
미해결 사항: 타임스탬프를 적용한 지속 추가·제거와 실제 PCM·영상 출력, 해당 HTML5test 행은 P63-08-b3에서 연결한다.
다음 작업 번호: P63-08-b3.

=== P63-08-b1 WebM·조각화 ISO BMFF 바이트 스트림 구분 (2026-12-15) ===
현재 작업 번호: P63-08-b1 완료.
완료한 내용: WebM의 EBML 헤더·Info·Tracks·Cluster와 ISO BMFF의 ftyp·moov·moof·mdat 범위를 분리 수신한다. 시간 단위와 ISO tfdt, WebM 블록의 코덱 지연을 반영한 표시 시각, 파일 내부의 미디어 표본 범위를 확인한다. 길이 미정 WebM 클러스터는 다음 상위 요소 또는 스트림 끝에서 완성한다. W3C MSE REC 2016-11-17 및 WebM·ISO BMFF 바이트 스트림 2026-11-09 수정본을 2026-12-15 tools/webfetch로 조회했다.
변경 파일: MediaSegments, IsoMediaSegments, WebmSegments, MediaSegmentsTest, stream-fragments.mp4, 계획·진행·HTML5test 기록.
검증 결과: JDK/JRE 6u45 집중 24건 통과(build/p63-08-b1-focus.log), sourcecheck 위반 0건. 정상 실파일의 헤더·본문을 불규칙하게 잘라 추가하고 손상·취소·최종 무한 클러스터를 확인했다. 재구성한 8kHz FLAC의 8,400 PCM 표본이 전체 입력 직접 복호와 일치했다.
미해결 사항: JavaScript 인터페이스와 요소에 실제 미디어 연결은 P63-08-b2·b3에서 구현한다.
다음 작업 번호: P63-08-b2.

=== P63-08-a2-b WebM 영상 트랙 선택과 실제 브라우저 검사 (2026-12-15) ===
현재 작업 번호: P63-08-a2-b, P63-08-a2 및 P63-08-a 완료.
완료한 내용: 선택 영상 모듈에서 지원 WebM 영상·오디오 트랙을 열거하고 공통 시간축에 연결했다. 영상 선택 시 해당 복호기를 현재 위치에 맞추며 일시정지 중에도 새 화면을 요청한다.
변경 파일: MediaPlayer, MediaElements, WebmFile, WebmVideoProvider, WebmVideoIndex, WebmTrackPictures, WebmSwingTest, 선택 시험 자료, 계획·진행·계약·기능 표·HTML5test 기록.
검증 결과: JRE 6u45 Maven Webm 필터 브라우저 18건 및 선택 영상 26건 통과와 데스크톱 기동(build/p63-08-a2b-webm-maven.log). 실제 Swing에서 같은 정지 위치의 빨강·파랑 VP8 화소를 확인했다. 실제 두 HTML5test 기본 구성에서 오디오·비디오 트랙 행이 모두 Yes이고 총점은 466/588이었다.
미해결 사항: 영상 파일 안의 영상 트랙 재생은 선택 비디오 모듈의 지원 코덱을 따른다. MSE 바이트 스트림과 지속 추가 재생은 P63-08-b에서 검증한다.
다음 작업 번호: P63-08-b1.

=== P63-08-a2-a 컨테이너 오디오 트랙 선택과 PCM 시간축 (2026-12-15) ===
현재 작업 번호: P63-08-a2-a 완료.
완료한 내용: MediaPlayer의 기존 호출은 유지하고 HTML 미디어 요소에서 컨테이너 PCM 트랙의 ID·레이블·언어와 활성 선택을 연결했다. WebM Opus·Vorbis, MP4 FLAC 및 Ogg의 초기 Opus·Vorbis·FLAC 멀티플렉스에 적용한다. 두 활성 트랙은 하나의 PCM 출력에 합치고 전부 비활성화하면 같은 시계에서 무음을 출력한다. AAC 미지원은 유지된다.
변경 파일: ContainerAudio, TrackAudioMix, TrackPlayback, MediaPlayer, MediaElements, PlaybackTracks, WebM·MP4·Ogg 색인/복호 진입점, ContainerAudioTest, 440/880 Hz 시험 미디어 3개, 계획·진행·계약·HTML5test 기록.
검증 결과: JDK/JRE 6u45에서 브라우저·선택 모듈 JAR에 변경을 연결해 미디어·자막·WebRTC 및 컨테이너 회귀 91건 통과(build/p63-08-a2-a-focus.log). MP4 FLAC 두 트랙은 FFmpeg가 복호한 PCM16과 해시가 일치했다. Ogg·WebM Opus는 두 트랙을 같은 시각에서 독립적으로 선택해 주파수를 확인했다. sourcecheck 위반 0건.
미해결 사항: 파일 비디오 트랙과 두 실제 HTML5test 비교는 P63-08-a2-b에서 완료한다.
다음 작업 번호: P63-08-a2-b.

=== P63-08-a1 미디어 요소의 오디오·비디오 트랙 목록 (2026-12-15) ===
현재 작업 번호: P63-08-a1 완료.
완료한 내용: HTMLMediaElement에 정체성을 유지하는 AudioTrackList·VideoTrackList와 변경 이벤트를 추가했다. MediaStream의 구성원, 오디오별 enabled와 단일 영상 selected를 실제 재생에 적용한다. 리소스 교체는 이벤트 없이 목록을 비우며 스트림 구성원 변경은 TrackEvent를 예약한다. 기준은 WHATWG HTML LS §4.8.11.10·15(2026-12-14 판본, 2026-12-15 tools/webfetch 조회)다.
변경 파일: PlaybackTracks, MediaElements, TextTrackBindings, MediaStreamApi, MediaElementsTest, MediaDevicesApiTest, 계획·진행·계약 문서.
검증 결과: JDK/JRE 6u45에서 브라우저·선택 TLS 및 비디오 JAR에 변경분을 연결해 미디어 요소, 실제 로컬 캡처, 텍스트 트랙 및 WebRTC 회귀 59건 통과(build/p63-08-a1-focus.log). sourcecheck 위반 0건.
미해결 사항: 인코딩된 파일의 트랙 열거와 재생 선택, 실제 HTML5test 검증은 P63-08-a2에서 진행한다.
다음 작업 번호: P63-08-a2.

=== P63-07-l2 호스트 자격 증명 저장소와 사용자 동의 (2026-12-15) ===
현재 작업 번호: P63-07-l2 및 P63-07-l 완료.
완료한 내용: 보안 문서의 navigator.credentials.get·store·preventSilentAccess에 선택형 오리진별 CredentialStore와 Swing 저장·선택 동의를 연결했다. 활성 문서와 프레임의 오리진, 사용자 거절, AbortSignal, 문서 이동 및 늦은 동의 콜백을 처리한다. 저장소는 기본으로 등록하지 않으며 무인 조회는 호스트의 명시적 허용을 요구한다.
변경 파일: CredentialRequest, CredentialStore, SwingCredentialConsent, CredentialOperations, CredentialApi, SwingWebPanel, BrowserSession, PageRuntime, HostEnvironment, AbortSignal, CredentialApiTest, WebFixture, 계획·진행·계약·기능 표·HTML5test 기록.
검증 결과: JRE 6u45 Maven Credential 집중 18건 통과 및 데스크톱 기동(build/p63-07-l2-credential-maven.log). 실제 기본 컴포넌트·데스크톱은 각각 462/588이고 두 구성에서 security.credential가 Yes였다. security.authentication는 사이트의 navigator.credentials 탐지로 Yes이며 실제 문서의 PublicKeyCredential는 undefined다.
미해결 사항: WebAuthn 인증 장치는 EXC-17에 해당한다. 연합 자격 증명은 호스트가 저장·공유하는 계정 정보이며 외부 로그인 프로토콜은 제공하지 않는다.
다음 작업 번호: P63-08-a1.

=== P63-07-l1 보안 창의 암호·연합 자격 증명 객체 (2026-12-15) ===
현재 작업 번호: P63-07-l1 완료.
완료한 내용: 보안 Window의 Credential·PasswordCredential·FederatedCredential 및 navigator.credentials.create를 연결했다. HTML 폼의 실제 제출 항목과 autocomplete 토큰을 읽고 new-password를 우선한다. 사전의 origin을 생략한 이전 사용법에는 현재 문서의 오리진을 바인딩하며, 지정할 때는 호출 문서와 같은 오리진을 요구한다. Credential Management Level 1 WD 2026-11-22(https://www.w3.org/TR/2026/WD-credential-management-1-20261122/, 2026-12-15 조회)를 참고했다.
변경 파일: CredentialRecord, CredentialApi, WebApis, WindowGlobals, CredentialApiTest, 계획·진행 문서.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 집중 회귀 11건 통과(build/p63-07-l1-credential-focus.log), sourcecheck 위반 0건. 보안 문맥, 브랜드, 새 암호 우선순위, 공급자 오리진 및 사전 오류를 검증했다.
미해결 사항: 호스트에 등록하는 저장소, 동의 창, 계정 조회와 자동 로그인 차단은 P63-07-l2에서 연결한다.
다음 작업 번호: P63-07-l2.

=== P63-07-k4-b 수신 트랙 재사용과 WebRTC 실제 비교 (2026-12-15) ===
현재 작업 번호: P63-07-k4-b, P63-07-k4 및 P63-07-k 완료.
완료한 내용: 협상 전 트랜시버가 제공한 수신 트랙과 그 복제에 실제 원격 오디오·비디오를 연결한다. 합의한 미디어 방향과 수신 스트림 수명을 알리고, 기존 경로를 대체할 때 같은 트랜시버 객체를 유지한다.
변경 파일: RtcPeerConnectionApi, RtcSignalingTasks, MediaStreamApi, WebApis, WindowGlobals, PageScripts, 수신·시그널링 시험, 계획·진행·계약·기능 표·HTML5test 기록.
검증 결과: JRE 6u45 선택 TLS·비디오 포함 실제 피어 집중 회귀 27건 통과(build/p63-07-k4b-media-focus.log). Maven RTC 필터 54건 통과, 선택 모듈 관련 39건 건너뜀 및 데스크톱 실행 성공(build/p63-07-k4b-rtc-maven.log). sourcecheck 위반 0건. 선택 TLS를 포함한 실제 두 HTML5test에서 rtc.objectrtc Yes 및 456/588. 두 사이트 문서에서 생성한 인증서 지문과 recvonly 제안이 일치했다.
미해결 사항: 한 피어의 오디오와 비디오는 기존 코덱·전송 범위를 따른다. 인코딩 옵션 및 같은 종류의 복수 미디어 섹션은 계약 5.59에 기록했다.
다음 작업 번호: P63-07-l.

=== P63-07-k4-a addTransceiver 구성과 SDP 방향 (2026-12-15) ===
현재 작업 번호: P63-07-k4-a 완료.
완료한 내용: 미디어 종류 또는 로컬 캡처 트랙으로 트랜시버를 등록하고 송수신 객체, 방향 및 중지 상태를 제공한다. 오디오와 비디오의 방향을 제안·응답 SDP에 각각 적용한다. 음성이 들어오기 전에는 종류가 확정된 음소거 수신 트랙을 제공한다.
변경 파일: RtcPeerConnectionApi, RtcSignalingTasks, RtcHostTransport, MediaStreamApi, RtcPeerConnectionApiTest, RtcAudioSenderApiTest, 계획·진행 문서.
검증 결과: JDK 6u45 컴파일, JRE 6u45 선택 TLS·비디오 포함 집중 회귀 18건 통과(build/p63-07-k4a-transceiver-focus.log), sourcecheck 위반 0건. 실제 녹음 시험 입력으로 sendonly SDP, 스트림 ID 및 보호 오디오 경로를 확인했다.
미해결 사항: 협상한 원격 오디오·영상이 초기 수신 트랙과 같은 객체로 이어지도록 P63-07-k4-b에서 연결하고 실제 HTML5test를 확인한다.
다음 작업 번호: P63-07-k4-b.

=== P63-07-k3-c RTCCertificate 구조화 복제와 발급 오리진 (2026-12-15) ===
현재 작업 번호: P63-07-k3-c와 P63-07-k3 완료.
완료한 내용: RTCCertificate를 생김새나 스크립트가 붙인 속성 대신 내부 슬롯으로 복제하고 발급 오리진과 불투명 서명기 핸들을 유지한다. 다른 오리진의 창은 공개 지문을 읽을 수 있으며 피어 인증서로 지정할 때 InvalidAccessError를 받는다.
변경 파일: RtcCertificateObject, RtcCertificateApi, RtcCertificateIdentity, StructuredClone, RtcCertificateApiTest, 계획·진행 문서.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 선택 TLS 인증서 및 구조화 복제 집중 시험 4건 통과(build/p63-07-k3c-certificates.log), sourcecheck 위반 0건.
미해결 사항: P63-11-a가 영속 저장소를 구현할 때 인증서 핸들의 저장·복원 및 수명을 검증한다.
다음 작업 번호: P63-07-k4.

=== P63-07-k3-b RSA WebRTC 인증서와 DTLS 인증 (2026-12-15) ===
현재 작업 번호: P63-07-k3-b 완료.
완료한 내용: RSA 2048·65537·SHA-256 인증서를 생성하고 DTLS에서 ECDHE_RSA_AES_128_GCM_SHA256과 RSA PKCS#1 v1.5 서명을 협상한다. 서버 인증서가 선택한 암호군의 서명 방식과 일치해야 하며, 클라이언트 인증서는 별도로 제안한 서명 방식으로 검증한다. RFC 5246·5289(2026-12-15 조회)를 참고했다.
변경 파일: RtcCertificateApi, RtcCertificateIdentity, CryptoApi, DtlsHello, DtlsHandshakeSession, DtlsHandshakePayloads, DtlsIdentity, 브라우저 인증서·TLS 시험, 계획·진행 문서.
검증 결과: JRE 6u45 DTLS Maven 29건 통과(build/p63-07-k3b-rsa-maven.log). 새 JAR에서 선택 TLS를 사용한 RSA·ECDSA 조합의 실제 인증서 시험 3건, SCTP·RTP·STUN·TURN 등 전송 시험 21건 통과(build/p63-07-k3b-certificates-focus.log, build/p63-07-k3b-rtc-transport-retest.log). 선택 TLS 미포함의 오류 시험 통과, sourcecheck 위반 0건.
미해결 사항: 인증서 구조화 복제는 P63-07-k3-c의 작업이다.
다음 작업 번호: P63-07-k3-c.

=== P63-07-k3-a ECDSA WebRTC 인증서 생성과 실제 DTLS 사용 (2026-12-15) ===
현재 작업 번호: P63-07-k3-a 완료.
완료한 내용: ECDSA P-256 인증서를 브라우저의 제한된 암호 작업 큐에서 생성하며 유효 기간과 오리진을 검증한다. RTCCertificate는 만료 시각과 SHA-256 지문을 제공하고, 선택 TLS의 DTLS 끝점은 별도 서명기 복사본을 사용한다. 앱 인증서는 ICE 재시작 뒤에도 같은 SDP 지문을 유지한다.
변경 파일: RtcCertificateApi, RtcCertificateIdentity, RtcPeerConnectionApi, CryptoApi, RtcDtlsTransport, RtcHostTransport, 선택 TLS의 DtlsDatagramEndpoint 및 DtlsIdentity, RtcCertificateApiTest, 계획·진행 문서.
검증 결과: JDK 6u45 컴파일 및 PDF·비디오 프로필 Maven Identity 집중 회귀 16건 통과(build/p63-07-k3a-certificate-maven.log). 새 브라우저 JAR에서 선택 TLS 없이 API 오류 시험 1건, TLS 동봉 시 실제 DER 지문·재시작·재사용과 만료 시험 2건 통과(build/p63-07-k3a-detached-cert.log, build/p63-07-k3a-certificates-focus.log). sourcecheck 위반 0건.
미해결 사항: RSA 서명 및 인증서 생성은 P63-07-k3-b, 같은 오리진의 인증서 구조화 복제는 P63-07-k3-c에 남아 있다.
다음 작업 번호: P63-07-k3-b.

=== P63-07-k2 WebRTC 전송 객체와 상태 이벤트 (2026-12-15) ===
현재 작업 번호: P63-07-k2 완료.
완료한 내용: 협상된 전송을 RTCIceTransport·RTCDtlsTransport·RTCSctpTransport로 노출했다. pc.sctp, RTP 송수신자 전송, ICE 후보 쌍과 인증 정보, DTLS의 원격 DER ArrayBuffer 및 SCTP 협상 한도를 실제 경로에 연결했다. 같은 전송 세대의 래퍼는 정체성을 유지하고 새 전송이 확정되면 이전 래퍼에 종료 상태를 알린다.
변경 파일: RtcTransportApi, RtcPeerConnectionApi, RtcIceCandidateApi, RtcHostTransport, IceHostConnection, RtcDataChannelApiTest, RtcAudioSenderApiTest, 계획·진행 문서.
검증 결과: JDK 6u45 컴파일과 선택 TLS·비디오 JAR을 포함한 JRE 6u45 실제 피어 연결 집중 시험 17건 통과(build/p63-07-k2-rtc-retest.log). 후보·지문 검증을 마친 원격 DER, 상태 변경·종료 이벤트, 재시작, SCTP 및 RTP 송수신 객체를 확인했다.
미해결 사항: 브라우저 인증서 생성·주입은 P63-07-k3, addTransceiver·SDP 및 최종 HTML5test는 P63-07-k4에서 진행한다.
다음 작업 번호: P63-07-k3.

=== P63-07-k1 ICE·DTLS·SCTP 실전송 스냅샷 (2026-12-15) ===
현재 작업 번호: P63-07-k1 완료.
완료한 내용: 기존 UDP 경로에서 ICE 역할, 양쪽 인증 정보와 후보, 지명 쌍을 가져오게 했다. DTLS가 원격 Finished를 확인한 뒤 피어 DER 체인을 복사해 반환하며, 이전 선택 TLS JAR도 전송에 사용할 수 있다. SCTP는 연관을 맺은 뒤 협상한 채널 한도를 제공한다. WebRTC REC 2025-03-13(https://www.w3.org/TR/2025/REC-webrtc-20250313/, 2026-12-15 조회)의 전송 인터페이스를 참고했다.
변경 파일: IceCandidate, IceHostConnection, RtcHostTransport, RtcDtlsTransport, RtcDataTransport, 선택 TLS의 DTLS 실행·페이로드·핸드셰이크, ICE·DTLS·SCTP 시험, 계획·진행 문서.
검증 결과: JRE 6u45 DTLS Maven 집중 시험 29건 통과(build/p63-07-k1-rtc-dtls-maven.log). 새 브라우저·선택 TLS JAR의 실제 IPv4·IPv6·STUN·TURN·SCTP 및 인증 전후 시험 26건 통과(build/p63-07-k1-selected-transport.log). sourcecheck 위반 0건.
미해결 사항: 브라우저 인터페이스와 전송 이벤트는 P63-07-k2, 스크립트 인증서와 transceiver는 P63-07-k3·k4에 남아 있다.
다음 작업 번호: P63-07-k2.

=== P63-07-j2 스크립트 장치 목록과 변경 이벤트 (2026-12-15) ===
현재 작업 번호: P63-07-j2 및 P63-07-j 완료.
완료한 내용: 보안 문서에서 마이크와 카메라 목록을 열거한다. 캡처하기 전 종류마다 익명 항목 하나까지 반환하고, 응답·프레임 정책 및 호스트 권한을 적용한다. 캡처 후 허용된 입력의 레이블, 오리진 단위 장치 ID와 문서 단위 그룹 ID를 공개한다. 공개 목록을 비교해 devicechange의 불변 스냅샷을 전달하며 문서 이동 때 탐색을 중단한다.
변경 파일: MediaDeviceEnumeration, MediaDevicesApi, HostEnvironment, BrowserSession, PageRuntime, MediaDevicesApiTest, WebFixture, 계획·기능 표·계약·구조·진행·HTML5test 기록.
검증 결과: JRE 6u45 Maven 캡처 집중 회귀 23건 통과, 별도 실화면 시험 2건 건너뜀(build/p63-07-j2-enumeration-maven.log). sourcecheck 위반 0건. 실제 컴포넌트·데스크톱 모두 media.enumerateDevices Yes, 456/588이며 두 사이트 문서에서 캡처 전 레이블·ID 제한을 확인했다.
미해결 사항: 출력 장치 선택과 물리적인 삽입 판별은 현재 공급자 계약 범위 밖이다. 환경에 카메라가 없어 장치 변경·레이블은 주입한 장치 목록과 실제 루프백 문서를 사용해 검증했다.
다음 작업 번호: P63-07-k.

=== P63-07-j1 Java Sound 및 호스트 캡처 입력 목록 (2026-12-15) ===
현재 작업 번호: P63-07-j1 완료.
완료한 내용: 기존 공급자 계약에 선택적 Catalog를 추가해 입력을 열지 않고 마이크·카메라 목록과 내부 키를 제공할 수 있게 했다. 기본 공급자는 Java Sound 믹서의 캡처 PCM 형식을 확인하고 사용할 수 있는 기본 믹서를 앞에 둔다.
변경 파일: MediaCaptureProvider, JavaSoundCapture, JavaSoundDeviceCatalogTest, 계획·진행 문서.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 Java Sound 목록 시험 1건 통과(build/p63-07-j1-catalog-focus.log), sourcecheck 위반 0건. 가용 믹서가 없는 환경에서도 새 스냅샷을 반환하며 탐색 과정에서 믹서를 개방하지 않는다.
미해결 사항: 스크립트 목록, 식별자 공개 정책, 장치 변경 통지는 P63-07-j2에서 연결한다. Media Capture and Streams CRD 2026-12-10(https://www.w3.org/TR/2026/CRD-mediacapture-streams-20261210/, 2026-12-15 조회)를 참고했다.
다음 작업 번호: P63-07-j2.

=== P63-07-i2 Swing 모니터 선택과 실제 화면 공유 (2026-12-15) ===
현재 작업 번호: P63-07-i2 및 P63-07-i 완료.
완료한 내용: 요청별 모니터 선택·취소 대화 상자, 승인 화면의 Java 6 Robot 입력, 공유 중지 창과 화면 트랙 설정을 구현했다. 화면 입력은 트랙 복제·정지·이동 수명을 따르며 연결과 화면 배치 변경을 확인한다.
변경 파일: SwingWebPanel, SwingDisplayCapture, DisplayVideoInput, MediaCaptureProvider, CaptureFeed, MediaStreamApi, DisplayCaptureIntegrationTest, 계획·계약·구조·기능 표·진행·HTML5test 기록.
검증 결과: JRE 6u45 PDF·비디오 프로필 Maven 집중 회귀 22건 통과. 실제 Swing 동의 창 취소 및 시험 창의 Robot 색상 프레임·스케일·트랙 복제·이동을 검증했다(build/p63-07-i2-capture-maven.log). sourcecheck 및 새 브라우저 JAR의 정적 상태 검사 통과. 실제 컴포넌트·데스크톱 모두 media.getDisplayMedia Yes, 453/588이며 사용자 활성화 없는 호출은 InvalidStateError다.
미해결 사항: 기본 공유는 모니터 영상에 적용한다. P63-07-h까지의 중간 Maven 전체 회귀는 6,358건 통과, 55건 건너뜀 및 JRE 6 데스크톱 실행 성공(build/p63-webcrypto-full-verify.log). 최종 회귀는 P63 나머지 작업 뒤에 수행한다.
다음 작업 번호: P63-07-j.

=== P63-07-i1 화면 공유 요청과 문서의 권한 확인 (2026-12-15) ===
현재 작업 번호: P63-07-i1 완료.
완료한 내용: 보안 창의 getDisplayMedia가 요청마다 일시적 사용자 활성화, 창 포커스와 display-capture 권한을 확인한다. 문서 종료 시 선택을 취소하고 늦게 전달된 장치를 닫는다. Screen Capture 작업 초안(2026-08-27, https://www.w3.org/TR/2026/WD-screen-capture-20260827/, 2026-12-15 조회)을 참고했다.
변경 파일: DisplayCaptureRequest, SwingWebPanel, BrowserSession, FrameContext, PageRuntime, HostEnvironment, MediaDevicesApi, CrossOriginPolicy, MediaDevicesApiTest, CapturePolicyTest, WebFixture, 계획·진행 문서.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 집중 회귀 16건 통과(실제 포인터 선택 시험 1건 건너뜀, build/p63-07-i1-capture-focus.log). sourcecheck 위반 0건.
미해결 사항: 기본 모니터 선택 대화 상자, Robot 캡처, 공유 표시, 실제 HTML5test는 P63-07-i2에 남아 있다.
다음 작업 번호: P63-07-i2.

=== P63-07-h4-c Web Crypto 실제 HTML5test 확인 (2026-12-15) ===
현재 작업 번호: P63-07-h4-c 및 P63-07-h 완료.
완료한 내용: 컴포넌트와 데스크톱 기본 구성의 실제 HTML5test를 비교하고, 사이트 문서에서 프로젝트 대상 알고리즘별 서명·암복호·키 파생을 실행했다.
변경 파일: 계획, 기능 표, 진행 및 HTML5test 기록.
검증 결과: JRE 6u45 두 구성에서 security.crypto Yes, 448/588, 알고리즘별 스크립트 시험 17개 모두 성공(build/p63-07-h4-html5test-component/, build/p63-07-h4-html5test-desktop/). 일반·스트리밍 AAC 관련 다섯 행은 두 구성 모두 No.
미해결 사항: P63 전체 최종 회귀는 남은 작업 후 실행한다.
다음 작업 번호: P63-07-i.

=== P63-07-h4-b 세 NIST 곡선의 ECDSA·ECDH (2026-12-15) ===
현재 작업 번호: P63-07-h4-b 완료.
완료한 내용: 기존 NIST 곡선과 ECDSA 검증을 공용 모듈로 이관하고 P-256·384·521 ECDSA 서명과 ECDH 키 파생을 연결했다. 원시 점과 SPKI·PKCS#8·JWK를 처리하고 범위·곡선·개인 키와 공개 점의 일치를 검증한다.
변경 파일: 공용 EcCurve·Ecdsa 및 선택 TLS 래퍼, CryptoDer, CryptoEc, CryptoApi, CryptoKeyObject, CryptoRsa, EcCryptoIntegrationTest, 계획·계약·구조 문서.
검증 결과: JDK 6u45 컴파일, RFC 6979·5903과 Web Crypto 키 형식·세 곡선·TLS EC 회귀 19건 통과(build/p63-07-h4b-ec-focus.log), sourcecheck 위반 0건. PDF·비디오 프로필 clean verify에서 암호 통합 13건 통과 및 JRE 6 데스크톱 실행 성공(build/p63-07-h4-crypto-maven.log).
미해결 사항: BigInteger의 산술 시간은 값에 따라 달라질 수 있어 비밀 스칼라 연산에 스칼라·좌표 블라인딩을 적용했다. 실제 HTML5test 비교는 P63-07-h4-c에서 기록한다.
다음 작업 번호: P63-07-h4-c.

=== P63-07-h4-a RSA 서명·암호화와 키 형식 (2026-12-15) ===
현재 작업 번호: P63-07-h4-a 완료.
완료한 내용: RSA-OAEP·PSS·PKCS1과 SPKI·PKCS#8·JWK 키를 구현했다. 공개 Java RSA 원시 연산과 소스 내 OAEP·PSS 인코딩을 사용한다. JRE 6u45의 SHA-512 OAEP 공급자가 MGF1의 마지막 부분에서 오류가 나는 것을 확인해 동일한 RFC 8017 MGF1 계산 경로를 적용했다.
변경 파일: CryptoRsa, CryptoApi, CryptoKeyObject, RsaCryptoIntegrationTest, RFC 9474 공개 벡터, 계획·계약·구조·기능 표.
검증 결과: RSA의 JRE 6u45 집중 시험 3건 통과(build/p63-07-h4a-rsa-only.log). PDF·비디오 Maven verify에서 실제 패키지의 RSA·대칭 암호 통합 11건과 데스크톱 실행 성공(build/p63-07-h4a-rsa-maven-fixed.log). 새 browser JAR에서 연결 힌트·세션 수명·정적 상태 검사 12건 통과(build/p63-07-worker-lifecycle-retest.log).
미해결 사항: 타원 곡선과 실제 HTML5test 알고리즘별 검사는 P63-07-h4-b·c에 남아 있다.
다음 작업 번호: P63-07-h4-b.

=== P63-07-f·h 회귀에서 확인한 작업자와 소켓 수명 (2026-12-15) ===
현재 작업 번호: 사전 연결 타이머 수명 수정 및 암호 작업 큐 정적 상태 검사 등록.
완료한 내용: 사전 연결 풀마다 예약이 있는 동안에만 만료 타이머를 유지하고 마지막 예약을 인수·취소·만료할 때 종료한다. 암호 작업 큐는 제한된 큐와 유휴 작업자 종료를 정적 상태 검사에 기록했다.
변경 파일: WarmConnections, ConnectionHintIntegrationTest, StaticStateAuditTest, 계약과 진행 문서.
검증 결과: 전체 Maven 회귀 중 소켓 타이머의 잔류 스레드와 두 정적 필드 검사 실패를 확인했다(build/p63-webcrypto-symmetric-verify.log). 타이머 종료 확인과 세션 생성·폐기를 포함한 JRE 6u45 집중 회귀 68건이 통과했다(build/p63-07-h4a-rsa-focus.log). 정적 검사와 전체 회귀는 새 JAR로 다시 실행한다.
미해결 사항: P63-07-h4 RSA·EC 및 P63 최종 회귀가 진행 중이다.
다음 작업 번호: P63-07-h4.

=== P63-07-h3-b Web Crypto AES 네 모드와 키 래핑 (2026-12-15) ===
현재 작업 번호: P63-07-h3-b 및 P63-07-h3 완료.
완료한 내용: AES-CBC·CTR·GCM 암복호, AES-KW 및 암복호 모드의 키 래핑·해제, AES-128·192·256 키 생성과 raw·JWK 입출력, 파생 AES 키를 연결했다. GCM 태그와 KW 무결성 실패에서 복호 결과로 키를 만들지 않는다.
변경 파일: crypto/AesModes, CryptoAes, CryptoApi, AesCryptoIntegrationTest, 계획·기능 표·계약.
검증 결과: JDK 6u45 컴파일, JRE 6u45 루프백 페이지의 SP 800-38A, SP 800-38D, RFC 3394와 Java 25 JCA 참고 벡터 및 Web Crypto·구조화 복제·워커 집중 회귀 57건 통과(build/p63-07-h3b-crypto-focus.log), sourcecheck 위반 0건.
미해결 사항: AES 다음의 RSA·EC 키와 서명, SPKI·PKCS#8 및 실제 HTML5test 대조가 남아 있다.
다음 작업 번호: P63-07-h4.

=== P63-07-h3-a 공용 AES·GHASH와 블록 복호 (2026-12-15) ===
현재 작업 번호: P63-07-h3-a 완료.
완료한 내용: 기존 AES와 GHASH를 Java 6 공용 crypto 모듈로 이관했다. AES-128·192·256 복호가 기존 비트 평면과 S-box 회로를 이용한다. 브라우저 모듈 JAR와 선택 TLS JAR에 동일한 공용 클래스를 포함한다.
변경 파일: crypto 모듈, Maven 상위·브라우저·선택 TLS POM, TLS의 AES·GHASH 호출과 패키지 검사, AesGcmTest, 계획·구조 문서.
검증 결과: JRE 6u45 FIPS 197·기존 GCM·GHASH 시험 7건 통과(build/p63-07-h3a-primitive.log), Maven TLS 회귀 134건 통과·5건 건너뜀 및 모듈 경계 검사 성공(build/p63-07-h3a-tls-verify.log). PDF·비디오 프로필 clean verify의 암호 시험 5건과 데스크톱 실행 성공(build/p63-07-h3a-bundles-verify.log). 브라우저·선택 TLS·데스크톱 JAR마다 AES 클래스가 한 번 포함되며 브라우저 JAR에는 TLS 및 AAC 클래스가 없다.
미해결 사항: AES 블록 모드와 Web Crypto 키·래핑은 P63-07-h3-b에서 구현한다.
다음 작업 번호: P63-07-h3-b.

=== P63-07-h2-b HKDF·PBKDF2와 CryptoKey 복제 (2026-12-15) ===
현재 작업 번호: P63-07-h2-b 및 P63-07-h2 완료.
완료한 내용: HKDF와 PBKDF2의 원시 입력 키, deriveBits 및 HMAC deriveKey를 연결했다. PBKDF2는 암호를 바이트로 보존하며 브라우저 작업 시간과 문맥 수명 안에서 반복한다. 창의 구조화 복제와 워커 메시지는 비추출 키의 불투명 핸들과 내부 권한을 보존한다.
변경 파일: CryptoDerivation, CryptoApi, CryptoKeyObject, StructuredClone, WorkerGlobals, WorkerScope, CryptoIntegrationTest, 계획·기능 표·계약.
검증 결과: JDK 6u45 컴파일, JRE 6u45 루프백 스크립트의 RFC 5869 첫 벡터, RFC 8018 PBKDF2 및 독립 Python hashlib 대조값, 창·워커 키 복제와 주변 구조화 복제·워커 회귀 106건 통과(build/p63-07-h2-kdf-focus.log).
미해결 사항: AES와 AES 대상 키 파생, RSA·EC 및 실제 HTML5test 대조는 P63-07-h3·h4에 남아 있다.
다음 작업 번호: P63-07-h3.

=== P63-07-h2-a HMAC 비밀 키와 서명·검증 (2026-12-15) ===
현재 작업 번호: P63-07-h2-a 완료.
완료한 내용: HMAC 키를 생성하거나 raw·JWK에서 가져와 서명하고 검증한다. CryptoKey의 내부 권한과 해시는 스크립트에 보이는 메타데이터와 독립적이다. raw·JWK 내보내기의 비추출 키 제약과 JWK 사용 범위를 검사한다.
변경 파일: CryptoApi, CryptoKeyObject, CryptoIntegrationTest, 계획·기능 표·계약.
검증 결과: JDK 6u45 컴파일, JRE 6u45 실제 페이지에서 RFC 4231 첫 벡터와 JWK 왕복, 비추출 키, 키 메타데이터 변경 격리 및 부분 바이트 키를 포함해 집중 회귀 65건 통과(build/p63-07-h2-hmac-focus.log).
미해결 사항: HKDF·PBKDF2, 키 복제 및 후속 암호 알고리즘은 P63-07-h2-b~h4에 남아 있다.
다음 작업 번호: P63-07-h2-b.

=== P63-07-h1 창·워커 Web Crypto 다이제스트 (2026-12-15) ===
현재 작업 번호: P63-07-h1 완료. P63-07-h는 키·서명·암호화를 남겨 뒀다.
완료한 내용: Window와 Worker에 Crypto를 설치하고 보안 문맥에 SubtleCrypto와 randomUUID를 노출한다. SHA-1·256·384·512는 호출 시점의 BufferSource 내용을 복사해 작업자에서 계산하고 소유 렐름의 작업 큐에서 프라미스를 확정한다. 소유 문서와 조상 문서의 보안 여부를 기존 isSecureContext 규칙으로 판정한다.
변경 파일: CryptoApi, WebApis, WorkerScope, HostEnvironment, WindowGlobals, LegacyWebApi, CryptoIntegrationTest, LegacyWebApiTest, 계획·계약·기능 표·구조 문서.
검증 결과: JDK 6u45 컴파일, JRE 6u45 실제 루프백 창·전용 워커와 주변 API 회귀 64건 통과(build/p63-07-h1-crypto-focus.log), sourcecheck 위반 0건. JRE 6 공급자 조사 결과는 build/p63-webcrypto-jre6-providers.log.
미해결 사항: JRE 6u45 기본 공급자는 AES를 128비트로 제한하며 AES-GCM, RSA-OAEP·PSS, ECDSA·ECDH 연산을 제공하지 않는다. 남은 하위 작업에서 기존 순수 Java 블록 암호와 타원 곡선 연산을 재사용할 경계를 정한다.
다음 작업 번호: P63-07-h2.

=== P63-07-g2 문서 리소스 시간과 성능 관찰 검증 (2026-12-15) ===
현재 작업 번호: P63-07-g2 및 P63-07-g 완료.
완료한 내용: 완료된 문서 리소스 요청의 단조 시계 시각과 본문 바이트를 성능 타임라인·관찰자에 전달한다. Timing-Allow-Origin과 CORS에 따라 시간·크기와 응답 상태를 제한하며 자원 버퍼 이벤트·한도·지우기를 적용했다.
변경 파일: ResourceTiming, ResourceRequest, ResourceResponse, ResourceFetcher, HttpFetcher, PageResources, PageRuntime, PagePresentation, PageWebRequests, PageScripts, PagePerformance 및 관찰자, 성능 통합 시험, 계획·기능 표·계약·HTML5test 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 집중 시험 89건 통과(build/p63-07-g-resource-focus.log). 실제 HTML5test 컴포넌트와 데스크톱에서 resource.performance-observer Yes, 443/588.
미해결 사항: DNS·TCP·TLS 세부 측정, 교차 오리진 중간 응답의 시간 공개, Worker와 문서 생성 전 선행 요청의 시간 수집은 계약 5.55에 기록했다. 최종 P63 회귀는 남은 작업 후 실시한다.
다음 작업 번호: P63-07-h.

=== P63-07-g1 성능 관찰자와 사용자·탐색 시간 항목 (2026-12-15) ===
현재 작업 번호: P63-07-g1 완료. P63-07-g는 리소스 시간 항목을 남겨 뒀다.
완료한 내용: PerformanceObserver와 PerformanceObserverEntryList를 추가하고 마크·측정 및 load 완료 탐색을 관찰한다. 단일·복수 형식, buffered, takeRecords, disconnect, 지원 종류의 동결 배열, 문서 작업 안의 콜백 전달을 적용했다.
변경 파일: PagePerformance, PagePerformanceObservers, PageScripts, PagePerformanceTest, PerformanceIntegrationTest.
검증 결과: JDK 6u45 컴파일, JRE 6u45 수동 시계·실제 Swing 탐색 및 문서 스크립트 회귀 42건 통과(build/p63-07-g-observer-focus.log). P63-06까지 포함한 전체 Maven verify는 6,333건 통과, 57건 건너뜀, 실패 0과 데스크톱 실행 성공(build/p63-web-components-verify.log).
미해결 사항: Resource Timing 항목 수집과 교차 오리진 노출, 수집 한도, 실제 HTML5test 대조는 P63-07-g2에서 처리한다.
다음 작업 번호: P63-07-g2.

=== P63-07-f DNS 조회와 연결 힌트 (2026-12-15) ===
현재 작업 번호: P63-07-f 완료.
완료한 내용: 문서·최종 Link·103 Early Hints의 dns-prefetch와 preconnect를 처리한다. DNS 조회와 조건이 일치하는 이후 HTTP 요청에 재사용되는 TCP 연결을 백그라운드에서 수행한다. CSP 차단, 프록시, 연결 수와 수명 한도, 페이지 취소를 적용했다.
변경 파일: HttpLinkPreload, PageLinkPreloads, PageResources, LinkAttributeValues, WarmConnections, HttpFetcher, 소켓 URLConnection과 루프백 통합 시험, 계획·계약·기능 표·HTML5test 기록.
검증 결과: JDK 6u45 컴파일, JRE 6u45 연결 힌트·기존 103·선행 요청·네트워크 56건 통과(build/p63-07-f-focus.log). 실제 HTML5test에서 resource.dns-prefetch와 resource.preconnect 모두 컴포넌트·데스크톱 Yes(442/588).
미해결 사항: HTTPS의 사전 연결은 TCP까지 수행하며 실제 요청이 TLS 협상을 진행한다.
다음 작업 번호: P63-07-g.

=== P63-06-d3-c 슬롯·파트 스타일과 실제 HTML5test (2026-12-15) ===
현재 작업 번호: P63-06-d3-c 및 P63-06 완료.
완료한 내용: ::slotted가 슬롯에 배정된 요소를, ::part가 노출된 요소를 선택한다. 중첩 exportparts 매핑, 여러 파트 이름, 상태 의사 클래스와 생성 자식을 적용했다. Web Components의 지원 범위를 계약에 반영했다.
변경 파일: ShadowProjection, ShadowStyleTargets, 선택자 파서·매처·계단식, Element·DomInterfaces, ShadowDomIntegrationTest, SwingRenderingTest, 계획·계약·기능 표·HTML5test 기록.
검증 결과: JDK 6u45 컴파일, JRE 6u45 CSS·DOM·Swing 집중 시험 95건, 최종 화소를 포함한 SwingRenderingTest 13건 통과. 실제 컴포넌트와 데스크톱에서 components.custom·components.shadowdom·components.template 모두 Yes(440/588). AAC 코덱 세 행은 두 구성 모두 No다.
미해결 사항: P63-06의 구현 범위 밖에 있는 기능은 계약 5.53 참조. P63 전체 회귀는 나머지 작업이 끝난 뒤 실행한다.
다음 작업 번호: P63-07-f.

=== P63-06-d3-b 섀도 호스트 선택자와 우선순위 (2026-12-15) ===
현재 작업 번호: P63-06-d3-b 완료.
완료한 내용: :host, :host() 및 :host-context()가 현재 시트의 호스트를 선택하며 결합자는 해당 섀도 경계에서 호스트까지만 접근한다. 일반 선언은 외부 문맥, 중요 선언은 내부 문맥이 우선하며 같은 문맥에서는 style 속성의 우선순위를 보존한다.
변경 파일: PseudoClasses, SelectorParser, SimpleSelector, MatchContext, SelectorMatcher, StyleResolver, ShadowDomIntegrationTest.
검증 결과: JDK 6u45 컴파일, JRE 6u45에서 호스트·내부 자식 선택, 동적 클래스 변경과 캡슐화 우선순위를 포함한 집중 회귀 53건 통과(build/p63-06-style-host-focus.log).
미해결 사항: 슬롯·파트 선택자와 실제 HTML5test 대조는 P63-06-d3-c에 남아 있다.
다음 작업 번호: P63-06-d3-c.

=== P63-06-d3-a 섀도 스타일 시트 격리 (2026-12-15) ===
현재 작업 번호: P63-06-d3-a 완료.
완료한 내용: 작성자 시트와 가져온 하위 시트는 소유 요소가 속하는 트리의 규칙이 된다. 문서와 섀도 루트의 styleSheets를 분리하고 섀도 트리의 style.sheet를 연결했다. 루트 간 일반 선택자 격리, 시트 본문 변경의 재계산과 문서의 기존 CSP 판정을 확인했다.
변경 파일: DocumentStyleSheets, CssEngine, RuleIndex, StyleResolver, FlatTree, PagePresentation, CssomBindings, ShadowDomIntegrationTest, 계획과 기능 표.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 CSSOM·CSP·DOM·섀도 통합 52건 통과(build/p63-06-style-scope-focus.log).
미해결 사항: :host·::slotted·::part의 트리 교차 매칭, 시트의 섀도 이름 범위 및 생성 시트 채택은 이 검증에 포함하지 않았다.
다음 작업 번호: P63-06-d3-b.

=== P63-06-d2 섀도 합성 트리 표시와 입력 (2026-12-15) ===
현재 작업 번호: P63-06-d2 완료.
완료한 내용: 호스트의 섀도 자식, 슬롯의 배정·대체 노드를 일반 흐름·플렉스·그리드·표 상자 모델과 스타일 상속에 연결했다. 실제 입력은 내부 표시 상자를 선택하고 문서 히트 조회는 호스트로 대상이 바뀐다. 수동 배정 뒤 재배치를 요청하며 포커스 위임과 루트별 activeElement를 연결했다.
변경 파일: FlatTree, FocusManager, ShadowRoot, DialogState, BoxBuilder, StyleResolver, HitTester, 문서 조회 바인딩·표시 갱신 연결, SwingRenderingTest, ShadowDomIntegrationTest, 계획과 기능 표.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 실제 Swing 화소·포인터·포커스, DOM·파서·편집 회귀 총 160건 통과(build/p63-06-layout-focus.log).
미해결 사항: 섀도 스타일 격리와 :host·::slotted·::part의 계단식 검증, 실제 HTML5test 대조가 남아 있다.
다음 작업 번호: P63-06-d3.

=== P63-06-d1 섀도 합성 이벤트 (2026-12-15) ===
현재 작업 번호: P63-06-d1 완료.
완료한 내용: 슬롯을 포함하는 경로와 그 경로에서 보이는 대상·관련 대상을 전달 전에 확보한다. 호스트의 대상 단계, 비합성 이벤트의 경계, 닫힌 루트의 composedPath 숨김을 적용했다. 마우스·키보드·포커스·입력 관련 이벤트의 합성 플래그를 연결했다.
변경 파일: Event, EventTarget, EventPath, Node, ShadowRoot, Element, FocusManager, MouseEvent, FocusEvent, RelatedEvent, PageInput, PageKeyboard, PageFormHost, Editor, ShadowDomIntegrationTest, 계획과 기능 표.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 섀도·기존 UI 이벤트·입력·편집·파서 회귀 152건 통과(build/p63-06-events-focus.log). AAC 수정과 P63-06-c1까지 포함한 Maven -Pdesktop-video,desktop-pdf verify는 6,320건 통과, 57건 건너뜀, 실패 0 및 데스크톱 JAR 실행 성공(build/p63-aac-shadow-verify.log).
미해결 사항: 최종 P63 회귀는 이후 작업까지 포함해 다시 실행한다. 합성 트리의 표시·입력과 스타일은 P63-06-d2·d3에서 이어간다.
다음 작업 번호: P63-06-d2.

=== P63-06-c3 섀도 슬롯 배정 (2026-12-15) ===
현재 작업 번호: P63-06-c3 및 P63-06-c 완료.
완료한 내용: 첫 이름 슬롯과 수동 배정을 계산하고 assignedSlot·assignedNodes·assignedElements를 연결했다. 평탄화 옵션은 중첩 슬롯과 대체 콘텐츠를 펼치며 닫힌 트리의 assignedSlot은 숨긴다. slotchange는 변경 관찰자 콜백 뒤에 슬롯별로 한 번 전달한다.
변경 파일: ShadowSlots, ShadowRoot, Element, Node, Document, DomInterfaces, ShadowDomApi, PageScripts, MutationObservers, ShadowDomIntegrationTest, 계획과 기능 표.
검증 결과: JDK 6u45 컴파일, JRE 6u45 이름·수동 배정, 상태 변경, 닫힌 루트와 slotchange를 포함한 집중 회귀 88건 통과(build/p63-06-slot-focus.log).
미해결 사항: 합성 이벤트 경로와 레이아웃, 스타일을 아직 연결해야 한다.
다음 작업 번호: P63-06-d1.

=== P63-06-c2 선언적 섀도 루트 (2026-12-15) ===
현재 작업 번호: P63-06-c2 완료.
완료한 내용: 전체 문서의 template shadowrootmode가 지원 호스트에 open·closed 루트를 만들고 그 안으로 토큰을 보낸다. 같은 모드의 attachShadow로 선언적 루트를 인수할 수 있다. 잘못된 호스트·중복 선언·disabledFeatures·innerHTML의 조각 파싱에서는 일반 템플릿이 생성된다.
변경 파일: TreeBuilderBase, ParserListener와 어댑터, ParsingPageLoader, PageScripts, ShadowDomIntegrationTest, 계획과 기능 표.
검증 결과: JDK 6u45 컴파일, JRE 6u45 Swing Shadow DOM·맞춤 요소, 문서 스크립트·DOM·파서 회귀 총 85건 통과(build/p63-06-shadow-parser-focus.log).
미해결 사항: 섀도 루트의 새 개별 등록부와 ElementInternals 연결은 검증 범위에 포함하지 않았다. 슬롯과 이벤트·표시 연동은 P63-06-c3·d에 남아 있다.
다음 작업 번호: P63-06-c3.

=== P63-06-c1 Shadow DOM 기본 루트 (2026-12-15) ===
현재 작업 번호: P63-06-c1 완료.
완료한 내용: 호스트의 일반 자식 트리와 open·closed 루트를 분리하고 루트 속성·innerHTML·트리 범위 조회를 연결했다. 합성 루트의 연결 상태, 호스트를 포함한 순환 검사, 복제 및 문서 입양을 적용했다. Media Source 계획에는 P63-09-a AAC 제외를 명시했다.
변경 파일: ShadowRoot, Element, Node, Document, DomInterfaces, ShadowDomApi, CustomElements, PageScripts, ShadowDomIntegrationTest, 계획과 기능 표.
검증 결과: JDK 6u45 컴파일, JRE 6u45 Swing Shadow DOM·Custom Elements와 파서·DOM·문서 스크립트 회귀 84건 통과(build/p63-06-shadow-focus.log).
미해결 사항: 선언적 호스트와 슬롯은 P63-06-c2·c3, 합성 트리 표시와 이벤트는 P63-06-d에 남아 있다.
다음 작업 번호: P63-06-c2.

=== P63-09-a AAC 이관 후 회귀 시험 조정 (2026-12-15) ===
현재 작업 번호: P63-09-a 후속 검증 완료.
완료한 내용: 기존 전체 회귀에서 기본 배포판이 AAC를 복호한다고 가정하던 시험 5건을 확인했다. 기본 시험은 AAC 25개를 지원하지 않는 입력으로 검증한다. AAC의 응답 완료 후 열기, 넓은 PCM, Web Audio 복호 비교는 별도 등록 시험에서 실행한다.
변경 파일: ReferenceDecodeTest, WideEqualsNarrowTest, AudioBufferDecoderTest, commercialCodecs의 AacReferenceDecodeTest.
검증 결과: JDK 6u45 컴파일, JRE 6u45 기본 복호 시험 42건과 분리 AAC 시험 18건이 통과했다(build/p63-aac-main-test-correction.log, build/p63-aac-isolated-test-correction.log). 수정 전 전체 회귀 실패 5건을 해당 집중 검증에서 모두 재확인했다.
미해결 사항: 수정 사항을 포함한 최종 Maven 전체 회귀가 남아 있다.
다음 작업 번호: P63-06-c.

=== P63-06-b 내장 확장과 파서·DOM 반응 (2026-12-15) ===
현재 작업 번호: P63-06-b 완료.
완료한 내용: 알려진 내장 HTML 상위 생성자와 createElement·파서의 is를 연결했다. 새 자율 파서 요소의 생성자는 토큰 속성을 받기 전에 실행하며, 잘못 생성된 자율 요소의 자리에는 초기 상태의 실패 노드를 넣는다. 콜백은 요소별 큐에 쌓아 재진입의 경우에도 오래된 반응을 먼저 전달한다.
변경 파일: ParserListener, ParserListenerAdapter, TreeBuilderBase, ParsingPageLoader, CustomElements, PageScripts, CustomElementsIntegrationTest, 계획과 기능 표.
검증 결과: JDK 6u45로 변경 파일을 컴파일했다. JRE 6u45에서 Swing 맞춤 요소 6건과 DOM·문서 스크립트·파서를 합쳐 68건이 통과했다(build/p63-06-parser-focus.log).
미해결 사항: Shadow DOM 트리의 생성, 콜백, 스타일·이벤트·레이아웃 연동은 P63-06-c·d에 남아 있다.
다음 작업 번호: P63-06-c.

=== P63-09-a AAC 배포 제외와 commercialCodecs 이관 (2026-12-15) ===
현재 작업 번호: P63-09-a 완료.
완료한 내용: Via LA AAC 프로그램, 2026년 3분기 특허 목록 및 SEC 공개 계약을 조사했다. 사용자 결정에 따라 AAC-LC와 HE-AAC를 기본 지원에서 제외했다. 기존 AAC-LC 소스와 전용 시험을 Maven 외부의 commercialCodecs로 이관했다. AAC 디코더의 이름 기반 자동 등록을 제거하고 MP4 FLAC 등록을 기존 FLAC 디코더에 명시했다.
변경 파일: commercialCodecs, AudioDecoders, FlacDecoder, AudioBufferDecoder, 기본 미디어·Web Audio 시험, README·구조·계약·기능 표·HTML5test 기록.
검증 결과: 깨끗하게 빌드한 브라우저 합본 JAR에 AAC 클래스가 없고 별도 JAR에만 AacDecoder가 있음을 확인했다. JRE 6u45의 기본 지원 여부·복호 거부 전용 시험 2건과 별도 AAC 전용 15건(ADTS·MP4 참조 25개 포함)이 통과했다. 별도 sh·bat 빌드와 sourcecheck 위반 0건을 확인했다.
미해결 사항: Maven 전체 회귀를 실행 중이다(build/p63-aac-exclusion-verify.log). AAC No는 사용자 지정 제외로 본다.
다음 작업 번호: P63-06-b의 파서 반응 확인.

=== P63-06-b 내장 확장과 DOM 반응 중간 검증 (2026-12-15) ===
현재 작업 번호: P63-06-b 진행 중.
완료한 내용: 내장 확장의 등록 및 HTML 상위 생성자, 파서와 createElement의 is 식별자, DOM 공개 연산의 반응 큐와 adoptedCallback을 연결했다.
변경 파일: CustomElements와 CustomElementsIntegrationTest, Element, TreeBuilderBase, DomBridge, DomInterfaces, MemberInstaller.
검증 결과: JDK 6u45 컴파일, JRE 6u45 Swing·문서 스크립트·DOM 52건 통과(build/p63-06-b-focus-final.log). 이전 P63-07-b~e와 JPEG XL 임시 표시 시점의 전체 Maven verify도 6,327건 통과, 57건 건너뜀, 실패 0이다(build/p63-pause-verify-final.log).
미해결 사항: 정의를 읽은 뒤 파서가 만드는 새 요소의 생성·연결 반응 시점 및 생성 실패 문서 반환을 추가로 검증한다.
다음 작업 번호: 사용자 결정에 따른 P63-09-a AAC 이관 후 P63-06-b의 파서 확인.

=== P63-06-a 자율 Custom Elements (2026-12-15) ===
현재 작업 번호: P63-06-a 완료.
완료한 내용: 문서별 등록부와 이름·생성자 검사, whenDefined 프라미스, HTML 상위 생성자, 새 요소와 기존 요소의 업그레이드 및 연결·제거·관찰 속성 반응을 구현했다.
변경 파일: CustomElements, Element, PageScripts, CustomElementsIntegrationTest, 계획과 기능 표.
검증 결과: JDK 6u45 컴파일과 JRE 6u45에서 Swing 페이지·PageScripts·DomBinding 51건 통과(build/p63-06-a-focus.log). 변경 파일 sourcecheck 위반 0건.
미해결 사항: 내장 확장, 입양, DOM 연산별 반응 시점, 섀도 트리와 렌더링은 P63-06-b~d에 남았다.
다음 작업 번호: P63-06-b.

=== P63-05-a4 JPEG XL 미지원 임시 표시 (2026-12-15) ===
현재 작업 번호: P63-05-a4 완료. P63-05-a의 JPEG XL 화소 복호는 보류.
완료한 내용: image/jxl과 두 바이트 서명을 식별하며 브라우저가 JPEG XL 화소를 읽지 못할 때 JPEG XL 미지원·URL·대체 텍스트를 표시한다. 인라인 이미지 문서도 같은 표시를 쓴다. 디코더 지원 목록과 Accept에는 등록하지 않는다.
변경 파일: JpegXlFormat, JpegXlContainer, ImageDecoders, ContentClassifier, MimeTypes, PageResources, ImageResource, DisplayListBuilder, ImageReplacedResolver, 분류·로드·렌더링 시험, 계획·계약·기능 표.
검증 결과: JDK 6u45 컴파일, JRE 6u45의 분류·실제 HTTP·대체 렌더링·컨테이너 및 헤더 28건 통과(build/p63-jxl-fallback-test.log).
미해결 사항: JPEG XL 화소 복호 및 적합성은 P63-05-a2-b3·a3에 남아 있으며 P63은 미완료다.
다음 작업 번호: 전체 회귀 확인.

=== P63-07-e Streams 및 Fetch 업로드 회귀 (2026-12-15) ===
현재 작업 번호: P63-07-e 완료.
완료한 내용: 작성기·변환·파이프·문자 인코딩 스트림을 다시 검증했다. ReadableStream 업로드는 Fetch의 duplex: "half"에서 지원하며 no-cors 및 keepalive 조합을 TypeError로 거부한다. 반복 가능한 Fetch 본문의 keepalive는 공통 요청 계층까지 전달한다.
변경 파일: FetchApi, FetchTest, 계획·계약·기능 표·HTML5test 기록.
검증 결과: JDK 6u45 컴파일, JRE 6u45 Streams 7건·Fetch 15건 통과. 실제 HTML5test의 streams.writeable은 컴포넌트와 데스크톱 모두 Yes(432/588).
미해결 사항: 업로드는 16 MiB까지 버퍼링한다. HTTP/1.1 청크 업로드, BYOB와 스트림 전송은 지원하지 않는다.
다음 작업 번호: 사용자 요청에 따라 P63-05-a4의 JPEG XL 미지원 표시 후 전체 회귀.

=== P63-07-d Beacon 전송 한도와 CORS (2026-12-15) ===
현재 작업 번호: P63-07-d 완료.
완료한 내용: 진행 중인 Beacon·Fetch keepalive 본문의 공용 64 KiB 한도, MIME에 따른 CORS 사전 요청, 스킴·스트림의 TypeError를 적용했다.
변경 파일: BeaconApi, WebRequest, PageWebRequests, BeaconIntegrationTest, 계획·기능 표·계약·HTML5test 기록.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 집중 4건 통과. 루프백 HTTP에서 CSP 차단, CORS 허용·거부, 탐색 뒤 요청 유지, 정확히 64 KiB 경계를 확인했다. 실제 HTML5test의 communication.beacon은 컴포넌트와 데스크톱 모두 Yes(432/588).
미해결 사항: 관련 Fetch 업로드 범위와 전체 Maven 회귀는 P63-07-e에서 기록한다.
다음 작업 번호: P63-07-e.

=== P63-07-c Notifications 이벤트 및 실제 창 (2026-12-15) ===
현재 작업 번호: P63-07-c 완료.
완료한 내용: JavaScript 래퍼에서 알림 대상을 꺼내 속성과 close를 동작시킨다. 권한 콜백과 신뢰 이벤트는 문서 큐에 올린다. 알림 표시·종료를 한 번만 보고하며 기본 Swing 대화상자의 본문은 평문으로 표시한다.
변경 파일: NotificationApi, NotificationRequest, SwingWebPanel, NotificationIntegrationTest, 계획·기능 표·계약·HTML5test 기록.
검증 결과: JDK 6u45 컴파일, JRE 6u45의 전용 시험 3건 통과. 실제 Swing 알림 창이 표시되고 Open 단추가 JavaScript close를 실행했다. 실제 HTML5test의 output.notifications는 컴포넌트와 데스크톱 모두 Yes(432/588).
미해결 사항: 기본 Swing 표시는 평문 제목·본문과 Open 단추를 제공한다. 세부 지원 범위는 계약 5.48 참조.
다음 작업 번호: P63-07-d.

=== P63-07-b Pointer Lock 실제 창 검증 (2026-12-15) ===
현재 작업 번호: P63-07-b 완료.
완료한 내용: 스크롤 가능한 실제 컴포넌트의 뷰포트 중앙 재배치, 이동량, 투명 커서와 Esc 해제를 확인했다. 잠금 동안 이동을 합치지 않고 대상에 전달하며 누름·뗌과 클릭도 대상에 전달한다. 샌드박스 제한과 원시 이동량 요청의 거부를 적용했다.
변경 파일: PageInput, BrowserSession, PageRuntime, SandboxFlags, PointerLockApi, PointerLockIntegrationTest, 계획·기능 표·계약·HTML5test 기록.
검증 결과: JDK 6u45 컴파일, JRE 6u45에서 -Dswp.test.realPointer=true를 포함한 전용 4건 통과. 실제 HTML5test의 input.pointerLock은 컴포넌트와 데스크톱 모두 Yes(432/588).
미해결 사항: JRE 6에서 운영체제 전체 입력 독점과 원시 이동량을 제공하지 않는다. 계약 5.47 참조.
다음 작업 번호: P63-07-c.

=== P63-07-b~e 중간 작업 중지 (2026-12-15) ===
현재 작업 번호: P63-07-b~e 미완료. 사용자 요청으로 이 시점에서 작업을 중지한다.
완료한 내용:
- P63-07-b: Pointer Lock API·문서 잠금 상태·`movementX/Y`·요소 제거/이동·Esc·Robot 재중심/논리적 잠금과 호스트 조회까지 연결했다. `PointerLockIntegrationTest` 3건이 JRE 6u45에서 통과했다.
- P63-07-c: Notifications 권한(기본 거부), 생성자/옵션/구조화 복제 data, show/click/close/error, Swing 비모달 표시와 `NotificationRequest` 확장점, 이동·폐기 정리를 구현했다. 권한 분리·탐색 수명 시험 1건은 통과했다.
- P63-07-d: Window 전용 `sendBeacon`, 64 KiB BodyInit 제한, POST/no-cors/include/no-store/keepalive와 공통 CSP/CORS/쿠키/SSL 요청 계층 연결을 구현했다.
- P63-07-e: WritableStream, TransformStream, pipeTo/pipeThrough, TextEncoderStream/TextDecoderStream, Fetch 업로드 스트림을 구현했다. JRE 6 Streams 7/7, Fetch 15/15, Encoding 13/13, 관련 웹 API 256건 통과(선택 12건 건너뜀), sourcecheck 0 위반이다.
변경 파일: SwingWebPanel, core/{BrowserSession,PageInput,PageKeyboard,PageRuntime,PageWebRequests}, dom/MouseEvent, js/dom/DomInterfaces, js/host/{HostEnvironment,PageScripts,PointerLockApi,WindowGlobals,WebRequest}, js/host/web/{NotificationApi,BeaconApi,WritableStreamObject,WritableStreams,ScriptWritableSink,TransformStreams,ReadableStreamPipe,BodyApi,EncodingApi,FetchApi,ReadableStreams,WebApis}, NotificationRequest, 해당 시험 5개와 AGENTS·API/기능·HTML5test 문서.
검증 결과: Pointer Lock 집중 Maven BUILD SUCCESS, 3 passed/0 failed. Notifications 집중 검증은 1 passed/1 failed이며 `show` 이벤트가 시험 제목에 도착하지 않았다. Beacon 시험은 실행하지 않았다. 스트림 집중은 위 수치대로 통과했다. 제품 소스는 Pointer Lock Maven에서 JDK 6u45 `javac -source 1.6 -target 1.6`으로 컴파일됐다. 중지 전 실행하던 `mvn ... NotificationIntegrationTest verify`를 종료했다.
미해결 사항:
- P63-07-b의 보이는 실제 Swing 창에서 Robot 재중심·투명 커서·화면 가장자리 동작 미확인. Java 6에는 OS 전체 포인터 독점과 원시 이동량 API가 없다.
- P63-07-c의 `NotificationRequest.shown()` → `NotificationApi.deliver()` → EventTarget/문서 작업 큐 연결에서 `onshow` 미도착. 실제 Swing 대화상자 미확인.
- P63-07-d의 BeaconIntegrationTest 미실행. 페이지 이탈 뒤 keepalive, CSP, 64 KiB·스킴 경계를 확인해야 한다.
- P63-07-e 전체 Maven 및 HTML5test 재검증 미실행. 업로드 스트림은 16 MiB 이하 사전 버퍼링이며 HTTP/1.1 chunked upload 미지원.
다음 작업 번호: 재개 시 P63-07-c의 show 이벤트 진단 → P63-07-d 집중 시험 → P63-07-b/e 회귀 → 전체 Maven → HTML5test.

=== P63-07-a Fullscreen API (2026-12-15) ===
현재 작업 번호: P63-07-a 완료.
완료한 내용: requestFullscreen/exitFullscreen/fullscreenElement/fullscreenEnabled/fullscreen, fullscreenchange·fullscreenerror와 onfullscreen* 핸들러(콘텐츠 속성 없음), :fullscreen·:modal, UA 스타일과 ::backdrop, fullscreen 권한 정책(Permissions-Policy 헤더, allowfullscreen, allow), 프레임의 부모 전파와 자식 종료, Esc 닫기 요청, 호스트 isFullscreen()·exitFullscreen()·fullscreenChanged(boolean)·PROPERTY_FULLSCREEN. 기본은 컴포넌트 뷰포트 안의 전체 화면이다.
변경 파일: js/host/FullscreenApi(신규), dom/Document, css/selector/{PseudoClasses,HtmlStates,SelectorMatcher}, css/cssom/UaStyleSheet, layout/BoxBuilder, net/{CrossOriginPolicy,OriginPermission}, core/{PageRuntime,FrameContext,BrowserSession,PagePresentation,PageKeyboard}, js/host/{HostEnvironment,PageScripts,WindowGlobals}, SwingWebPanel, 시험 core/FullscreenIntegrationTest(신규), docs(API_CONTRACT 5.46, FEATURE_MATRIX WEB-18·API-42, progress/html5test·api-surface·cssg), AGENTS.md 계획.
검증 결과: JDK 6u45 `mvn -B -o verify` 전체 BUILD SUCCESS(엔진 892, TLS 133(5 건너뜀), 브라우저 4678(48 건너뜀), 나머지 모듈 88·443·75, 실패 0). FullscreenIntegrationTest 6건. 실제 HTML5test(tools/html5test, JRE 6u45)에서 output.requestFullScreen이 component·desktop 모두 Yes, 점수 420/588. 규격: fullscreen.spec.whatwg.org(Last Updated 2026-11-13), HTML 닫기 요청(조회 2026-12-15).
미해결 사항: 키보드 잠금, display-mode: fullscreen, 비디오 컨트롤 전체 화면 단추, 팝오버 없음. 데스크톱 앱은 fullscreenChanged를 재정의하지 않아 탭 영역 안에서만 전체 화면이다. 일시적 활성화는 컴포넌트가 하나를 공유한다. 실제 창에서 사람이 눈으로 확인하지는 않았다(화소 시험으로 대체). tools/sourcecheck가 이번에 건드리지 않은 core/WindowsVersionResource 반복문 주석 1건을 보고한다.
다음 작업 번호: P63-07-b(Pointer Lock).

=== P63-05-a2-b3 JPEG XL 적합성 자료 확인과 작업 중지 (2026-12-15) ===
현재 작업 번호: P63-05-a2-b3 미완료. 사용자 요청으로 이 상태에서 목표를 일시 중지한다.
완료한 내용: ISO/IEC 18181-3:2025 공개 미리보기와 공식 전자 첨부를 찾았다. 공개 libjxl 모음에서 레벨별 목록, 시험 오차와 기준 화소 파일의 출처를 기록했다.
변경 파일: AGENTS.md 개발 계획, docs/progress/html5test.md, 이 문서.
검증 결과: 공개 alpha_triangles 기준 NPY를 tools/webfetch로 받아 manifest의 SHA-256과 대조했다. Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=JpegXl verify에서 JRE 6u45 전용 11건과 데스크톱 실행 시험을 통과했다(build/p63-05-a2-pause-mvn.log).
미해결 사항: Part 1·3 전체 본문, 공식 적합성 ZIP의 해시·내부 목록 및 JPEG XL 실제 복호. 공식 ZIP 전송은 일시 중지에 맞춰 종료했다. HEIC는 H.265 배포 권리 확인 또는 지원 제외 결정까지 보류한다. FileSystem API는 기본 비활성 호스트 설정 계약을 기록했고 구현은 P63-13-k에 남아 있다.
다음 작업 번호: 재개 시 P63-05-a2-b3의 본문 확보 상태를 확인하고 공개 자료로 진행 가능한 P63-05-a3-a를 수행한다.

=== P63-05-a2-b2-b JPEG XL 선택 메타데이터 (2026-12-15) ===
현재 작업 번호: P63-05-a2-b2-b 및 P63-05-a2-b2 완료.
완료한 내용: 기본·추가 메타데이터 플래그와 권장 표시 치수, 미리보기 크기, 애니메이션 틱·반복 수·시각 코드를 읽는다.
변경 파일: JpegXlBits, JpegXlImageHeader, 헤더 시험, 계획과 형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XL 11건 통과(build/p63-05-a2-b2-b.log). 공개 animation_newtons_cradle의 480×360과 1/100초 시계를 ffprobe와 대조했다. 합성 헤더로 선택 필드의 다음 비트 위치와 미리보기 한도를 검증했다.
미해결 사항: Part 1·Part 3 전체 본문 공개 가용성(P63-05-a2-b3). 확보한 구절로 표본 깊이·채널과 색 메타데이터를 진행할 수 있다.
다음 작업 번호: P63-05-a2-b3의 자료 출처를 확인한 뒤 P63-05-a3-a.

=== P63-05-a2-b2-a JPEG XL 컨테이너 레벨 (2026-12-15) ===
현재 작업 번호: P63-05-a2-b2-a 완료.
완료한 내용: jxll이 파일 유형 다음에 있을 때 Main 레벨 5·10을 읽는다. 기본 레벨, 위치, 중복, 길이를 검사하고 선언된 레벨의 치수와 화소 한도를 코어 헤더에 적용한다.
변경 파일: JpegXlContainer, JpegXlLevel, JpegXlImageHeader, 전용 시험, 계획과 형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XL 9건 통과(build/p63-05-a2-b2-a.log). 공개 cmyk_layers 적합성 자료의 레벨 10과 512×512를 읽어 ffprobe의 크기와 대조했다.
미해결 사항: 기본·추가 필드와 내재 크기·미리보기·애니메이션 시계 연결, 색 형식 및 화소 복호.
다음 작업 번호: P63-05-a2-b2-b.

=== P63-05-a2-b1 JPEG XL 이미지 크기와 방향 (2026-12-15) ===
현재 작업 번호: P63-05-a2-b1 완료.
완료한 내용: 코어의 하위 비트 우선 판독과 명시적 크기·종횡비·방향 필드를 읽는다. 크기는 DecodeLimits로 검사한다. Part 1 2판 공개 미리보기와 색인에서 필요한 구절을 확인했다.
변경 파일: JpegXlBits, JpegXlImageHeader와 헤더 시험, 계획·진행 및 형식 기록.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 JPEG XL 7건 통과(build/p63-05-a2-b1.log). libjxl로 만든 무손실 영상 한 개와 공개 적합성 스트림 3개의 표시 치수를 ffprobe와 대조했다. 방향 5인 자료는 500×606에서 606×500으로 바뀐다.
미해결 사항: Part 1 Annex M의 레벨 확인, Part 2 jxll 및 코어 메타데이터의 나머지.
다음 작업 번호: P63-05-a2-b2.

=== P63-05-a2-a JPEG XL 컨테이너 (2026-12-15) ===
현재 작업 번호: P63-05-a2-a 완료.
완료한 내용: JPEG XL 독립 코드스트림과 jxlc·jxlp 상자에서 연속한 코어 스트림을 추출한다. ffmpeg/libjxl의 3×2 무손실 파일을 기준으로 버전 0·1, 확장 길이와 EOF 상자, 분할 순서와 손상 입력을 검증했다.
변경 파일: JpegXlContainer, JpegXlContainerTest, 계획·기능 표·구조 문서·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 전용 시험 4건 및 Maven 데스크톱 실행 시험 통과(build/p63-05-a2-a-mvn.log). libjxl 공개 적합성 자료 3개에서 추출 전후 참조 RGBA64LE 복호 결과의 SHA-256이 각각 일치했다.
미해결 사항: Part 1의 규범 본문 범위 확인, 코어 헤더와 화소 복호, 이미지 등록부 연결.
다음 작업 번호: P63-05-a2-b.

=== P63-05-c3-c JPEG XR 캔버스 최종 확인 (2026-12-15) ===
현재 작업 번호: P63-05-c3-c 및 P63-05-c3 완료.
완료한 내용: HTMLCanvas·OffscreenCanvas의 세 내보내기 진입점과 실제 HTML5test 판정을 대조했다.
변경 파일: AGENTS.md, docs/progress/html5test.md, 이 문서.
검증 결과: Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=JpegXr verify의 JRE 6u45 전용 74건 및 데스크톱 실행 시험 통과(build/p63-05-c3-b4-mvn.log). JRE 6u45의 tools/html5test 컴포넌트와 데스크톱 모두 canvas.jpegxr Yes, 415/588.
미해결 사항: 폭 한 매크로블록 하드 타일의 중첩 모드 2 복호. HEIC 배포 권리 확인.
다음 작업 번호: P63-05-a2의 규격·적합성 자료 가용성과 컨테이너 작업을 재확인한다.

=== P63-13-j·k Web SQL 및 FileSystem API 정책 반영 (2026-12-15) ===
현재 작업 번호: P63-13-j 완료, P63-13-k 계획 갱신.
완료한 내용: 사용자가 지원 기능 단락에 추가한 대로 Web SQL을 명시적 예외(EXC-18)로 기록했다. 기본 비활성 FileSystem API의 컴포넌트별 Java 설정과 저장, 스크립트 연결, 기본·활성 구성 시험을 P63-13-k1~k4에 적었다.
변경 파일: AGENTS.md 개발 계획, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/progress/html5test.md, 이 문서.
검증 결과: tools/webfetch(JRE 25)로 W3C 초안과 HTML5test 엔진 9 확인. tools/html5test 데스크톱 기본 실행(JRE 6u45, build/p63-filesystem-default/)에서 storage.sqlDatabase·files.fileSystem·files.getFileSystem은 No이며 확인식 6개의 API가 모두 undefined였다.
미해결 사항: FileSystem API와 활성 상태 시험(P63-13-k). JPEG XR 캔버스 실측 결과의 기록이 남아 있다.
다음 작업 번호: P63-05-c3-c.

=== P63-05-c3-b4 JPEG XR 색 품질과 무손실 알파 (2026-12-15) ===
현재 작업 번호: P63-05-c3-b4 및 P63-05-c3-b 완료.
완료한 내용: 캔버스 품질 인수를 JPEG XR 색 양자화에 적용한다. 품질 1과 미지정·범위 밖 인수는 무손실이며 알파는 품질과 관계없이 무손실이다.
변경 파일: JpegXrEncoder·CanvasEncoder, 품질 및 알파 검증, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 74건 통과(build/p63-05-c3-b4.log). 품질 0.25의 277×35 파일 19,712바이트(무손실 53,470바이트)를 JxrDecApp으로 복호해 Java 출력 9,695화소와 정확히 대조했고 원래 알파가 모두 유지됐다.
미해결 사항: 실제 HTML5test 캔버스 판정, 별개인 폭 한 매크로블록 하드 타일의 모드 2 복호.
다음 작업 번호: P63-05-c3-c.

=== P63-05-c3-b3 JPEG XR 일반 영상의 무손실 출력 (2026-12-15) ===
현재 작업 번호: P63-05-c3-b3 완료.
완료한 내용: 저역·고역의 방향 예측과 블록 패턴, 두 단계 변환, 전체 대역을 공간 순서 RGB 스트림 및 별도 알파로 인코딩한다. 입력이 균일한 매크로블록으로만 이루어졌다면 DC 압축을 유지한다. 시각 영역 이후의 여백은 가장자리 화소를 복제한다.
변경 파일: JpegXrEncoder·JpegXrLowpassCoding·JpegXrHighpassCoding·JpegXrHighpassPattern 및 계수 모델, CanvasEncoder, 일반 영상과 Swing 페이지 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 73건 통과(build/p63-05-c3-b3.log). Swing에서 서로 다른 화소가 있는 캔버스를 세 내보내기 진입점으로 검증했다. 불투명 및 알파가 있는 277×35 전체 대역 파일의 19,390화소가 JxrDecApp 결과와 정확히 일치했다.
미해결 사항: 품질 인수와 실제 HTML5test 캔버스 판정. 폭 한 매크로블록 하드 타일의 모드 2 복호는 별개다.
다음 작업 번호: P63-05-c3-b4.

=== P63-05-c3-b2 JPEG XR 런·수준과 보정 쓰기 (2026-12-15) ===
현재 작업 번호: P63-05-c3-b2 완료.
완료한 내용: 저역·고역에 공통인 적응 탐색과 런·수준 기호, 끝 위치 코드, 부호·보정 비트 쓰기를 구현했다. 가변 길이 표와 적응 상태를 읽기 코드와 공유한다.
변경 파일: JpegXrAdaptiveScan·JpegXrRunLevel·JpegXrCoefficientModel, JpegXrEncoderTest, 계획과 진행 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 73건 통과(build/p63-05-c3-b2.log). 다른 수준·부호·희소도·보정 너비를 가진 블록 1,500개에서 계수와 적응 탐색 왕복을 검증했다.
미해결 사항: 저역·고역의 매크로블록 예측과 하위 블록 패턴 쓰기를 전체 스트림에 연결해야 한다.
다음 작업 번호: P63-05-c3-b3.

=== P63-05-c3-b1 JPEG XR 가역 순방향 변환 (2026-12-15) ===
현재 작업 번호: P63-05-c3-b1 완료.
완료한 내용: 두 단계의 변환에 사용할 4×4 순방향 정수 리프팅을 연결했다. 순방향 및 역방향이 행 우선 위치와 같은 반올림 계약을 공유한다.
변경 파일: JpegXrTransform(이전 JpegXrInverse)과 호출부, JpegXrEncoderTest, 계획·구조 문서와 진행 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 72건 통과(build/p63-05-c3-b1.log). 부호와 반올림 경계가 다른 4×4 블록 1,024개와 둘째 단계 DC 64개에서 정수 왕복을 확인했다. 앞선 색 형식 완료본은 전체 Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am verify 6,286건 통과·57건 건너뜀과 데스크톱 실행 시험을 확인했다(build/p63-05-c2-c3-b3-b2-c3-b-all.log).
미해결 사항: 순방향 계수를 저역·고역 패킷에 기록하는 기능과 독립 복호 시험.
다음 작업 번호: P63-05-c3-b2.

=== P63-05-c3-a JPEG XR DC 무손실 캔버스 출력 (2026-12-15) ===
현재 작업 번호: P63-05-c3-a 완료.
완료한 내용: 16×16 매크로블록 안에서 값이 일정한 RGB·알파를 QP 0의 DC 공간 순서 JPEG XR로 인코딩한다. HTMLCanvas·OffscreenCanvas의 이미지 저장 시 두 MIME을 선택할 수 있다. 고역이 필요한 입력은 PNG로 대체한다.
변경 파일: JpegXrEncoder·JpegXrBitWriter·JpegXrDcCoding(이전 JpegXrDcReader)·JpegXrDcPrediction·JpegXrVlc, CanvasEncoder, 무손실 인코딩과 Swing 페이지 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 71건 통과(build/p63-05-c3-a-retry.log). Swing에서 toBlob·convertToBlob·toDataURL의 MIME과 createImageBitmap의 화소를 확인했다. 불투명 및 별도 알파의 273×35 WDP를 JxrDecApp으로 복호해 원래 19,110개 화소와 정확히 대조했다.
미해결 사항: 일반 입력의 순방향 변환·저역·고역·품질 인수와 HTML5test 결과, 폭 한 매크로블록의 하드 타일 겹침 모드 2.
다음 작업 번호: P63-05-c3-b.

=== P63-05-c2-c2-d3-c2 T.834 하드 타일 적합성 자료 재검토 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-d3-c2 미완료.
완료한 내용: ITU의 공개 2014 적합성 묶음을 내려받아 전체 파일에서 모드 2 YUV420·YUV422 하드 타일의 열 너비를 검사했다. 해당하는 8개 파일의 하드 타일 너비는 모두 매크로블록 2개였다.
변경 파일: 진행 문서와 적합성 자료 기록. 공식 자료는 개발 검증에만 사용하고 저장소에 포함하지 않았다.
검증 결과: 64×64의 T.834 공간·주파수, 4:2:0·4:2:2 모드 2 파일 여덟 개를 JRE 6u45와 JxrDecApp으로 복호했다. 불투명 RGB 화소 32,768개가 일치했다.
미해결 사항: 폭 한 매크로블록 하드 타일에 적용할 규범 코너 처리 순서를 검증할 공식 기준 화소가 T.834 2014 묶음에 없어 해당 배치의 분류를 유지한다.
다음 작업 번호: 독립 작업 P63-05-c3-a.

=== P63-05-c2-c3-b3-b2-c3-b JPEG XR RGB 및 별색 ICC 조회 표 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b2-c3-b 및 색·알파·깊이 변형 P63-05-c2-c3-b3 완료.
완료한 내용: IccLookupProfile에서 채널 수가 일치하는 지각 ICC 조회 변환을 적용한다. RGB·회색의 조회 변환과 최대 8색까지의 별색 축 보간을 지원한다. 프로파일 채널 수가 맞지 않으면 부속서 C 기본값을 적용한다.
변경 파일: IccLookupProfile(이전 CmykColorProfile)·IccProfile·JpegXrDecoder·JpegXrYcc·JpegXrYccTransfer, RGB·별색 프로파일 시험 파일, 계획·구조·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 68건 통과(build/p63-05-c2-c3-b3-b2-c3-b.log). RGB16과 별색 5·8채널의 1,289화소를 독립 ICC 수식과 대조했다. 알파는 일치하며 색 채널 허용 편차는 1이다. 8채널에서 5채널 표시자로 잘못 지정한 프로파일은 SWOP 기본 출력으로 복원했다.
미해결 사항: T.834 또는 규범 해석이 필요한 폭 한 매크로블록 하드 타일 겹침 모드 2, 캔버스 인코더.
다음 작업 번호: P63-05-c2-c2-d3-c2 재검토와 독립으로 진행 가능한 P63-05-c3.

=== P63-05-c2-c3-b3-b2-c3-a JPEG XR RGB 및 회색조 ICC (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b2-c3-a 완료.
완료한 내용: JPEG XR의 내장 ICC 행렬·전달 곡선을 화면의 8비트 값으로 낮추기 전에 적용한다. 원시 YCC는 신호 행렬로 복원한 RGB에 프로파일을 적용하고 알파를 유지한다.
변경 파일: ColorProfile·JpegXrDecoder·JpegXrYcc·JpegXrSampleFormat, ICC 삽입 자료와 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 67건 통과(build/p63-05-c2-c3-b3-b2-c3-a.log). Gray16, RGBA64, 별도 알파가 있는 원시 YCC444의 1,801화소를 독립 행렬·곡선 계산으로 얻은 기준과 대조했다. 알파는 일치하며 색 채널 허용 편차는 1이다.
미해결 사항: RGB ICC 조회 변환과 별색 프로파일, 좁은 하드 타일과 인코더.
다음 작업 번호: P63-05-c2-c3-b3-b2-c3-b.

=== P63-05-c2-c3-b3-b2-c2-b JPEG XR 선형 광을 사용하는 YCC 행렬 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b2-c2-b 및 P63-05-c2-c3-b3-b2-c2 완료.
완료한 내용: T.832 표 A.9와 A.7.21.5절에 따라 BT.2020 상수 휘도의 부호별 색차 역변환과 ICtCp의 LMS 역변환을 적용한다. PQ·HLG 신호는 원색 변환 후 표준 동적 범위 sRGB로 표시한다.
변경 파일: JpegXrYcc·JpegXrYccTransfer·ColorProfile, HDR 색 시험 자료와 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 66건 통과(build/p63-05-c2-c3-b3-b2-c2-b.log). BT.2020 상수 휘도, PQ ICtCp, HLG ICtCp의 969화소를 독립 행렬·곡선 계산 기준과 대조했다. 허용 색 편차는 1이다.
미해결 사항: RGB·회색·별색 ICC, 좁은 하드 타일과 인코더.
다음 작업 번호: P63-05-c2-c3-b3-b2-c3.

=== P63-05-c2-c3-b3-b2-c2-a JPEG XR 원시 YCC 신호 범위와 행렬 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b2-c2-a 완료.
완료한 내용: YCC420·422·444와 8·10·16비트·부호 있는 16비트 고정 소수점 표본을 표시한다. PTM 색 정보의 전체·제한 신호 범위, 비상수 휘도 계수와 YCgCo를 적용하고 알파를 보존한다.
변경 파일: JpegXrContainer·JpegXrDecoder·JpegXrSampleFormat·JpegXrYcc, 독립 자료와 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 65건 통과(build/p63-05-c2-c3-b3-b2-c2-a.log). 444의 깊이별 출력과 별도 알파가 있는 2,124화소가 정확히 일치했다. 420·422의 균일한 612화소는 역색변환과 양자화 반올림에 따라 각각 채널 편차 1·2를 허용했다.
미해결 사항: BT.2020 상수 휘도·ICtCp, RGB·회색·별색 ICC, 좁은 하드 타일과 인코더.
다음 작업 번호: P63-05-c2-c3-b3-b2-c2-b.

=== P63-05-c2-c3-b3-b2-c1 JPEG XR 다성분의 기본 색 해석 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b2-c1 완료.
완료한 내용: T.832 부속서 A의 NCOMPONENT 형식에서 3~8색 성분 수와 깊이·알파를 검증한다. 부속서 C에 따라 3성분을 sRGB로, 4성분 이상을 처음 네 잉크의 SWOP CMYK로 표시한다. 나머지 성분도 스트림에서는 복원한다.
변경 파일: JpegXrDecoder·JpegXrSampleFormat, WIC 다성분 원래 표본과 화면 출력을 대조하는 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 64건 통과(build/p63-05-c2-c3-b3-b2-c1.log). 3성분 RGB8, 교차 알파가 있는 5색8, 8색16에서 WIC 원래 표본 8,211개가 일치했다. 표시 화소 1,449개에서 알파 일치, 색 채널 허용 편차 1을 확인했다. 직전 ICC 확장까지는 Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=JpegXr verify 63건 및 데스크톱 실행 시험 통과(build/p63-05-c2-c3-b3-b2-b2-b-mvn.log).
미해결 사항: 원시 YCC, RGB·회색·별색 ICC 표시, 좁은 하드 타일과 인코더.
다음 작업 번호: P63-05-c2-c3-b3-b2-c2.

=== P63-05-c2-c3-b3-b2-b2-b JPEG XR CMYK ICC 조회 형식 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b2-b2-b 및 P63-05-c2-c3-b3-b2-b 완료.
완료한 내용: ICC.1:2022 10.10~10.12절에 따라 CMYK 지각 인텐트의 lut8Type·lut16Type·lutAToBType을 해석한다. 다단계 표의 독립 축·함수 곡선·행렬과 구형/현행 Lab 부호화를 적용한다.
변경 파일: CmykColorProfile·IccProfile, 내장 ICC 두 형식의 JPEG XR 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 63건 통과(build/p63-05-c2-c3-b3-b2-b2-b.log). 별도 알파를 공유하는 lut8Type·lutAToBType 영상 966화소의 알파가 일치했다. 수식으로 구한 색과의 최대 허용 편차는 1이다.
미해결 사항: 원시 YUV·다성분 출력, 별도 RGB·회색 ICC의 JPEG XR 통합, 좁은 하드 타일과 인코더.
다음 작업 번호: P63-05-c2-c3-b3-b2-c.

=== P63-05-c2-c3-b3-b2-b2-a JPEG XR CMYK 화면 변환과 별도 알파 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b2-b2-a 완료.
완료한 내용: JPEG XR의 CMYK·CMYKDIRECT를 화면에 표시한다. ICC A2B0 lut16Type과 기본 SWOP TR 003 프로파일을 Java로 해석하고 색만 sRGB로 변환한다. 내장 변환이 유효하지 않으면 기본 프로파일을 적용한다.
변경 파일: CmykColorProfile·IccProfile·JpegXrContainer·JpegXrDecoder, 기본 프로파일과 저작권 고지, CMYK 시험 자료 및 진행 문서.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 62건 통과(build/p63-05-c2-c3-b3-b2-b2.log). Little CMS와 검정판을 포함한 색을 비교했고, 내장 프로파일·별도 알파 화소 483개를 기준과 정확히 대조했다. 이 변경 전의 고정·부동소수점 색까지는 전체 Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am verify 6,276건 통과·57건 건너뜀과 데스크톱 실행 시험을 확인했다(build/p63-05-c2-c3-b3-b1-all.log).
미해결 사항: CMYK의 lut8Type·lutAToBType 프로파일, 원시 YUV·다성분 출력, 좁은 하드 타일과 인코더.
다음 작업 번호: P63-05-c2-c3-b3-b2-b2-b.

=== P63-05-c2-c3-b3-b2-b1 JPEG XR YUVK 잉크 채널 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b2-b1 완료.
완료한 내용: YUVK의 네 성분과 적응 가중치를 DC·저역·고역에 반영했다. CMYK는 색 역변환과 서로 다른 색판 바이어스를 적용한다. CMYKDIRECT는 성분을 재배열한다. 8·16비트 원래 표본을 복원한다.
변경 파일: JPEG XR 계수 모델·대역별 판독기·표본 변환기, CMYK 자료와 시험, 계획·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 60건 통과(build/p63-05-c2-c3-b3-b2-b1.log). JxrDecApp CMYK32·64의 잉크 표본 및 T.832 방식으로 계산한 CMYKDIRECT 기준과 7,728개 성분이 일치했다.
미해결 사항: 시험 도구 JxrDecApp의 CMYKDIRECT 파일 GUID 거부. CMYK의 브라우저 출력에서 ICC 변환과 알파 적용을 검증한다.
다음 작업 번호: P63-05-c2-c3-b3-b2-b2.

=== P63-05-c2-c3-b3-b2-a JPEG XR 공유 지수 RGBE (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b2-a 완료.
완료한 내용: T.832 표 193에 따라 세 색의 가수를 공유 지수에 정렬하고 최종 선형 채널을 8비트 sRGB로 변환한다.
변경 파일: JpegXrDecoder·JpegXrSampleFormat·JpegXrPlaneHeader, RGBE 자료와 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 59건 통과(build/p63-05-c2-c3-b3-b2-a.log). JxrDecApp의 Radiance 표본에서 계산한 23×21 표시 화소와 색 채널 최대 1 이내로 일치했다.
미해결 사항: CMYK·다성분·원시 YUV 출력, 폭 한 매크로블록 하드 타일의 색차 모드 2, 캔버스 인코더.
다음 작업 번호: P63-05-c2-c3-b3-b2-b.

=== P63-05-c2-c3-b3-b1 JPEG XR 고정 및 부동소수점 색 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-b1 완료.
완료한 내용: T.832 9.10절과 부속서 A에 따라 BD16S·BD32S·BD16F·BD32F를 복원한다. 선형 색은 8비트 sRGB로 바꾸며 부동소수점 알파의 사전 곱셈은 변환 전에 제거한다. 알파는 선형 8비트로 표시한다.
변경 파일: JpegXrSampleFormat·JpegXrDecoder·JpegXrPlaneHeader·ColorProfile, JpegXrDecoderTest와 독립 색 깊이 자료, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 58건 통과(build/p63-05-c2-c3-b3-b1.log). JxrDecApp TIFF·WIC 원래 표본에서 계산한 7개 영상의 2,565화소를 비교했다. 알파는 모두 일치하며 sRGB 유한 정밀도 표의 RGB 허용 편차는 1이다.
미해결 사항: RGBE·CMYK·다성분 출력, 폭 한 매크로블록 하드 타일의 색차 모드 2, 캔버스 인코더.
다음 작업 번호: P63-05-c2-c3-b3-b2.

=== P63-05-c2-c3-b3-a JPEG XR 흑백·부호 없는 16비트·포장 RGB (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b3-a 완료.
완료한 내용: JPEG XR 흑백, 부호 없는 16비트 회색·RGB·알파, 포장 555·565·101010 색에 T.832의 깊이별 바이어스·반올림·채널 순서를 반영했다. 16비트 알파의 사전 곱셈은 원래 정밀도에서 제거한 뒤 표시값으로 줄인다.
변경 파일: JpegXrSampleFormat·JpegXrDecoder, WIC 깊이별 영상과 화소 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 관련 56건 통과(build/p63-05-c2-c3-b3-a.log). 19×17의 WIC 영상 여덟 개에서 원래 표본으로 계산한 ARGB 화소 2,584개가 일치했다.
미해결 사항: 고정 소수점·부동소수점과 기타 색 형식, 폭 한 매크로블록 하드 타일의 색차 모드 2, 캔버스 인코더.
다음 작업 번호: P63-05-c2-c3-b3-b.

=== P63-05-c2-c2-d3-c1 JPEG XR 서브샘플 색차 두 단계 필터 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-d3-c1 완료.
완료한 내용: T.832 9.9.3절의 첫 단계 색차 2점·2×2 겹침 필터와 모서리 예측을 연결해 일반 하드·소프트 타일에서 모드 2를 복원한다.
변경 파일: JpegXrOverlap·JpegXrDecoder, 독립 참조 비교 자료와 시험, 계획·기능 표·형식 기록.
검증 결과: Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=JpegXr verify에서 교차 경계가 있는 색차 사례를 포함해 JRE 6u45 JPEG XR 53건과 데스크톱 실행 시험 통과(build/p63-05-c2-c2-d3-c-mvn.log). 추가 미지원 형식 분류는 JRE 6u45 전용 시험에서 확인했다(build/p63-05-c2-c2-d3-c1.log).
미해결 사항: 폭 한 매크로블록의 하드 타일에서 모드 2의 색차 모서리가 JxrDecApp과 다르다. 같은 파일의 모드 1은 일치했다. 해당 모드 2 입력의 미지원 상태를 유지하고 T.832 표 154·155의 좁은 타일 모서리 순서를 적합성 자료와 대조한다.
다음 작업 번호: P63-05-c2-c2-d3-c2 및 독립적으로 진행할 수 있는 P63-05-c2-c3-b3의 추가 깊이.

=== P63-05-c2-c2-d3-b2 JPEG XR YUV422·YUV420 고역·전체 대역 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-d3-b2 및 서브샘플링 저역·고역 P63-05-c2-c2-d3-b 완료.
완료한 내용: 서브샘플링 색차의 고역 그룹 예측과 4·8개 블록 스캔, 보정, 방향별 예측 및 해상도별 역변환 연결을 구현했다.
변경 파일: JpegXrHighpassPattern·JpegXrHighpassReader·JpegXrTileDecoder·JpegXrDecoder, WIC 부호화 영상과 JxrDecApp 복호 기준, 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 JPEG XR 관련 52건 통과(build/p63-05-c2-c2-d3-b2.log). 색차 중심 위치 0을 지정한 WIC YUV420·YUV422의 독립 JxrDecApp 화소 3,626개와 모두 일치했다. 앞서 YUV444 및 교차 알파까지 포함한 Maven verify는 JRE 6u45에서 6,266건 통과·57건 건너뜀 및 데스크톱 실행 성공(build/p63-05-c2-c2-d2-c-all.log).
미해결 사항: YUV420·YUV422의 모드 2 첫 단계 색차 필터, 기타 깊이와 인코더.
다음 작업 번호: P63-05-c2-c2-d3-c.

=== P63-05-c2-c2-d3-b1 JPEG XR YUV422·YUV420 저역 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-d3-b1 완료.
완료한 내용: 서브샘플링 저역의 공동 존재 마스크와 U·V 런, 계수 전치 및 보정, 색차 위치별 예측을 첫 역변환과 연결했다.
변경 파일: JpegXrLowpassReader·JpegXrCoefficientModel·JpegXrTileDecoder·JpegXrDecoder, WIC YUV422·YUV420 저역 파일과 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일, JRE 6u45 JPEG XR 관련 51건 통과(build/p63-05-c2-c2-d3-b1.log). WIC의 49×37 저역 두 파일을 비교하여 색 채널의 최대 차이 8(4:2:2)·14(4:2:0)를 기록했다. 현재 경로는 T.832의 두 탭 확대 예시를 사용한다.
미해결 사항: 색차 서브샘플링 고역·플렉스비트, 첫 단계 겹침 필터, 기타 깊이와 인코더.
다음 작업 번호: P63-05-c2-c2-d3-b2.

=== P63-05-c2-c2-d3-a JPEG XR YUV422·YUV420 DC 평면과 색차 확대 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-d3-a 완료.
완료한 내용: 색차를 축마다 절반의 표본 간격으로 복원하고 2×2·2×4 첫 역변환, 한 단계 겹침 필터, 표본 위치를 반영하는 T.832 9.10.3절 두 탭 색차 확대를 구현했다.
변경 파일: JpegXrDecoder·JpegXrTileDecoder·JpegXrPlaneHeader·JpegXrOverlap·JpegXrInverse·JpegXrChroma, 합성 위치 시험과 WIC 자료, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 JPEG XR 관련 50건 통과(build/p63-05-c2-c2-d3-a.log). 균일 색의 WIC 화소 612개가 정확히 일치했다. 겹침 모드 1의 비균일 색 화소 3,626개는 WIC와 비교해 4:2:2 채널 최대 3, 4:2:0 채널 최대 5의 차이를 보였다. T.832는 다른 확대 필터를 허용한다.
미해결 사항: 서브샘플링 색차의 저역·고역·플렉스비트, 겹침 모드 2, 기타 깊이, 인코더.
다음 작업 번호: P63-05-c2-c2-d3-b.

=== P63-05-c2-c2-d2-c JPEG XR 교차 저장·사전 곱셈 알파 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-d2-c 및 YUV444 전체 대역·알파 P63-05-c2-c2-d2 완료.
완료한 내용: 타일 평면별 엔트로피·예측 상태를 분리해 같은 공간 또는 주파수 패킷에서 기본·알파 매크로블록을 순서대로 읽는다. 사전 곱셈 PBGRA는 공통 ARGB의 곱하지 않은 값으로 변환한다.
변경 파일: JpegXrTileDecoder·JpegXrTilePackets·JpegXrDecoder, 독립 WIC 교차 저장 BGRA·PBGRA 자료, 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 관련 48건 통과(build/p63-05-c2-c2-d2-c.log). 두 패킷 배치의 BGRA·PBGRA 화소 3,200개가 WIC와 일치했다.
미해결 사항: YUV422·YUV420의 색차 복원과 확대, 기타 깊이와 JPEG XR 캔버스 인코더.
다음 작업 번호: P63-05-c2-c2-d3.

=== P63-05-c2-c2-d2-b JPEG XR YUV444 고역과 전체 대역 BGRA/BGR (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-d2-b 완료.
완료한 내용: YUV444의 공동 색 블록 패턴, 성분별 HP 스캔·보정·역양자화·예측 및 두 겹침 필터를 연결했다. 별도 알파를 포함한 전체 대역 JPEG XR을 복원한다.
변경 파일: JpegXrHighpassPattern·JpegXrHighpassReader·JpegXrCoefficientModel·JpegXrDecoder, 독립 WIC BGRA·BGR 자료와 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 관련 46건 통과(build/p63-05-c2-c2-d2-b.log). 무손실 공간·주파수 BGRA와 손실 모드 2 BGR의 WIC 화소 4,123개가 일치했다.
미해결 사항: 교차 저장·사전 곱셈 알파, YUV422·YUV420과 기타 깊이, JPEG XR 캔버스 인코더.
다음 작업 번호: P63-05-c2-c2-d2-c.

=== P63-05-c2-c2-d2-a JPEG XR YUV444 및 알파 저역 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-d2-a 완료.
완료한 내용: YUV444 저역의 성분 존재 마스크와 적응 통계, 휘도·색차 보정 모델, 성분별 양자화·이웃 예측을 공간 및 주파수 패킷에 연결했다. 별도 알파는 자체 저역 모델로 복원한다.
변경 파일: JpegXrLowpassReader·JpegXrDecoder, 독립 WIC BGRA 파일과 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45로 컴파일하고 JRE 6u45 JPEG XR 관련 시험 43건 통과(build/p63-05-c2-c2-d2-a.log). 공간·주파수 BGRA 파일의 35×33 화소 전체가 WIC와 일치했다.
미해결 사항: YUV444 색 고역·플렉스비트, 교차 저장·사전 곱셈 알파, 서브샘플링과 다른 깊이 및 인코더.
다음 작업 번호: P63-05-c2-c2-d2-b.

=== P63-05-c2-c2-d1 JPEG XR 8비트 YUV444 DC와 별도 알파 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-d1 완료.
완료한 내용: YUV444 DC를 다성분으로 예측·역양자화하고 성분마다 두 단계 역변환과 필터를 적용한다. 별도 YONLY 스트림을 알파로 합치고 8비트 ARGB에 정수 역색변환을 적용한다.
변경 파일: JpegXrDecoder, WIC 34×31 BGRA 자료와 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 JPEG XR 시험 41건 통과(build/p63-05-c2-c2-d1.log). WIC의 색·알파 화소 1,054개와 일치했다.
미해결 사항: 색 저역·고역·플렉스비트, 교차 저장 및 사전 곱셈 알파 검증, 서브샘플링과 다른 깊이, JPEG XR 캔버스 인코더.
다음 작업 번호: P63-05-c2-c2-d2-a.

=== P63-05-c2-c2-c3 JPEG XR 회색 전체 대역 화소 복원 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-c3 및 회색 고역 P63-05-c2-c2-c, 역변환 연결 P63-05-c2-c3-b2-b 완료.
완료한 내용: 8비트 회색 JPEG XR의 고역 블록 예측 및 역양자화를 두 번째 역변환에 연결했다. 공간 공용·주파수별 패킷, 분리 보정과 생략, 손실·무손실, 두 단계 겹침 필터를 검증했다.
변경 파일: JpegXrDecoder·JpegXrTilePackets·JpegXrHighpassReader, WIC 전체 밴드·보정 생략 자료와 Swing·화소 시험, 계획·기능 표·형식 기록.
검증 결과: Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=JpegXr verify에서 JRE 6u45 시험 40건과 데스크톱 실행 시험 통과(build/p63-05-c2-c2-c3-mvn.log). 독립 회색 화소 5,932개와 실제 Swing 이미지·CSS·drawImage·createImageBitmap을 확인했다.
미해결 사항: 색·알파·깊이 변형과 JPEG XR 캔버스 인코더. HTML5test JPEG XR 행은 인코더에서 판정한다.
다음 작업 번호: P63-05-c2-c2-d 및 P63-05-c2-c3-b3.

=== P63-05-c2-c2-c2 JPEG XR 회색 고역 스캔과 플렉스비트 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-c2 완료.
완료한 내용: 회색 고역의 수평·수직 적응 스캔과 계층형 하위 블록 배치, 고역 모델과 개별·교차 플렉스비트 및 절삭을 구현했다. 저역도 같은 스캔과 보정 함수를 사용한다.
변경 파일: JpegXrHighpassReader·JpegXrAdaptiveScan, JpegXrCoefficientModel·JpegXrLowpassReader, 전용 시험과 계획.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 JPEG XR 36건 통과(build/p63-05-c2-c2-c2.log). 합성 자료로 두 스캔 방향, 모델 너비 변경, 분리·교차 보정과 생략·절삭·잘림 사례를 확인했다.
미해결 사항: 고역 예측·역양자화를 두 번째 역변환에 연결하고 독립 회색 파일의 화소를 검증한다.
다음 작업 번호: P63-05-c2-c2-c3.

=== P63-05-c2-c2-c1 JPEG XR 회색 고역 블록 패턴 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-c1 완료.
완료한 내용: T.832 8.7.17·8.10절의 회색 고역 블록·그룹 플래그와 적응 VLC, 인접 블록·직접·반전 예측을 구현했다.
변경 파일: JpegXrHighpassPattern, 합성 시험 및 WIC 주파수 패킷, 계획과 형식 기록.
검증 결과: JDK 6u45에서 컴파일하고 JRE 6u45 JPEG XR 시험 33건을 통과했다(build/p63-05-c2-c2-c1.log). WIC에서 첫 매크로블록의 변동 블록에 해당하는 마스크 0x6BD6을 읽었다. 앞서 두 단계 겹침 필터까지 포함한 전체 Maven verify는 JRE 6u45에서 6,242건 통과·57건 건너뜀 및 데스크톱 실행 성공(build/p63-05-c2-c3-b2-a-all.log).
미해결 사항: 고역 계수와 플렉스비트, 고역 예측·역변환 및 색·알파.
다음 작업 번호: P63-05-c2-c2-c2.

=== P63-05-c2-c2-b JPEG XR 회색 저역 계수 복호 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-b 완료.
완료한 내용: JPEG XR 회색 저역의 적응 스캔과 보정, DC 방향과 양자화 지수에 따른 이웃 예측을 공간·주파수 타일에서 복호해 첫 역변환에 연결했다.
변경 파일: JpegXrLowpassReader·JpegXrCoefficientModel, 타일·DC·이미지 디코더, WIC 검증 자료와 시험, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45에서 관련 시험 30건 통과(build/p63-05-c2-c2-b.log). 주파수·공간 패킷 각각 WIC 36×35의 화소 1,260개와 일치하며 양자화 지수 선택의 비트 수와 예약값 거부도 검증했다.
미해결 사항: HP 블록 패턴 및 엔트로피·플렉스비트, 색과 알파, JPEG XR 출력 인코더.
다음 작업 번호: P63-05-c2-c2-c1.

=== P63-05-c2-c2-a JPEG XR 런과 계수 크기의 적응 복호 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c2-a 완료.
완료한 내용: T.832 8.7.18·8.8절의 첫 계수와 후속 계수 접두 표, 0 런, 부호와 계수 크기, 성분 그룹·연속 여부에 따른 문맥 선택과 표 갱신을 구현했다. DC 경로도 공용 절대값 표를 사용한다.
변경 파일: JpegXrVlc, JpegXrRunLevel, JpegXrDcReader, 합성 시험과 계획.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 JPEG XR 관련 27건 통과(build/p63-05-c2-c2-a.log). 경계 기호, 표의 양방향 전환, 런 범위 초과와 잘림을 검증했다.
미해결 사항: LP 존재 부호·보정·스캔과 예측, HP·플렉스비트의 브라우저 연결.
다음 작업 번호: P63-05-c2-c2-b.

=== P63-05-c2-c3-b2-a JPEG XR 두 단계 겹침 필터 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b2-a 완료.
완료한 내용: 4×4 화소 블록당 한 계수의 중간 평면에 첫 역변환 결과를 저장하고 겹침 모드 2에서 첫 필터를 적용한다. 두 번째 역변환 이후 모드 1·2의 공통 필터를 사용한다.
변경 파일: JpegXrDecoder, 화소 비교 시험과 WIC 출력 자료, 계획·기능 표·형식 기록.
검증 결과: JDK 6u45로 컴파일하고 JRE 6u45에서 JPEG XR 관련 24건 통과(build/p63-05-c2-c3-b2-a.log). 모드 2의 47×29 화소 전체가 WIC와 일치했다.
미해결 사항: JPEG XR의 저역·고역·플렉스비트, 색·알파·깊이 변형과 인코더.
다음 작업 번호: P63-05-c2-c2.

=== P63-05-c2-c3-b1 JPEG XR 한 단계 겹침 필터 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-b1 완료.
완료한 내용: 8비트 회색 DC 전용 영상에서 T.832 2단계 겹침 필터를 적용하고 하드·소프트 타일 경계와 부호화 여백을 반영한다.
변경 파일: JpegXrOverlap·JpegXrInverse·JpegXrDecoder, JPEG XR 시험 및 WIC 검증 자료, 계획·기능 표·형식 기록.
검증 결과: Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=JpegXr verify에서 JRE 6u45 JPEG XR 시험 24건 통과(build/p63-05-c2-c3-b1-mvn.log). 독립 WIC 화소 2,387개와 합성 타일 경계 세 곳을 대조했다.
미해결 사항: 두 단계 겹침 모드 및 저역·고역·플렉스비트와 색·알파 변형, 캔버스 JPEG XR 인코더.
다음 작업 번호: P63-05-c2-c3-b2-a 및 P63-05-c2-c2.

=== P63-05-c2-c3-a JPEG XR 회색 DC 영상 복호 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c3-a 완료.
완료한 내용: 겹침 필터 없는 8비트 회색 DC 전용 JPEG XR을 순수 Java로 복호한다. DC 역양자화 및 두 단계 정수 역변환, 좌표 여백과 표시 방향, 회색 ARGB 변환을 공통 이미지 경로에 연결했다.
변경 파일: JpegXrInverse·JpegXrDecoder, 공통 이미지 등록과 파일 서명 판정, WIC 참조 자료, 화소와 실제 Swing 시험, 계획·기능 표·형식 기록.
검증 결과: Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=JpegXr verify에서 JRE 6u45 JPEG XR 전용 시험 21건과 데스크톱 실행 시험을 통과했다(build/p63-05-c2-c3-a-mvn.log). WIC의 화소 1,024개와 모두 일치했다.
미해결 사항: 겹침 필터, 저역·고역·플렉스비트, 색·알파 변형과 출력 인코더. HTML5test 인코더 행은 P63-05-c3에서 검증한다.
다음 작업 번호: P63-05-c2-c2 및 P63-05-c2-c3-b.

=== P63-05-c2-c1 JPEG XR DC 계수 복호와 예측 (2026-12-15) ===
현재 작업 번호: P63-05-c2-c1 완료.
완료한 내용: 매크로블록의 DC 잔차 플래그, 적응 접두 표, 이스케이프와 부호를 읽고 타일 안의 인접 계수로 예측값을 더한다.
변경 파일: JpegXrDcReader·JpegXrDcPrediction, DC 시험과 WIC 회색 DC 스트림, 계획 및 형식 기록.
검증 결과: JRE 6u45에서 WIC의 DC 전용 2×2 매크로블록과 YUV·적응 코드 합성 사례 3건 통과(build/p63-05-c2-c1.log).
미해결 사항: 저역·고역·플렉스비트 해석과 픽셀 복원 및 브라우저 연결은 별도 후속 항목이다.
다음 작업 번호: P63-05-c2-c2 또는 DC 계수의 검증된 부분을 이용하는 P63-05-c2-c3의 화소 복원.

=== P63-05-c2-b2-b JPEG XR 타일 헤더 (2026-12-15) ===
현재 작업 번호: P63-05-c2-b2-b 및 P63-05-c2-b 완료.
완료한 내용: 공간·주파수 패킷 각각의 타일 시작 코드, 플렉스비트 절삭, 밴드별 양자화 지수 목록과 재사용 표시를 해석한다.
변경 파일: JpegXrTileHeader, JpegXrTileHeaderTest, 계획과 이 문서.
검증 결과: JDK 6u45로 JPEG XR 클래스와 시험을 컴파일하고 JRE 6u45에서 관련 시험 15건을 통과했다(build/p63-05-c2-b2-b.log). WIC 주파수 패킷에서 매크로블록 자료 시작 위치와 양자화 지수를 확인했고, 합성 패킷에서 공간 재사용 및 복수 집합을 검증했다.
미해결 사항: 각 밴드의 계수 및 픽셀 복원, 상위 디코더 연결은 P63-05-c2-c에서 구현한다.
다음 작업 번호: P63-05-c2-c.

=== P63-05-c2-b2-a JPEG XR 타일 인덱스 (2026-12-15) ===
현재 작업 번호: P63-05-c2-b2-a 완료.
완료한 내용: 주파수·공간 타일 인덱스와 VLW_ESC·프로파일 확장을 해석하고 물리 위치가 바로 다음인 패킷을 각 읽기 범위의 끝으로 사용한다.
변경 파일: JpegXrCodestream, JpegXrBits의 범위 처리, JpegXrCodestreamTest와 계획.
검증 결과: javac -source 1.6 -target 1.6 및 JRE 6u45 TestRunner에서 인덱스·프로파일 시험 2건 통과(build/p63-05-c2-b2-a.log). WIC 기본·알파 스트림에서 패킷 시작 위치와 시작 코드·패킷 범위를 확인했다.
미해결 사항: 밴드별 타일 머리와 계수 디코딩은 후속 항목에서 다룬다.
다음 작업 번호: P63-05-c2-b2-b.

=== P63-05-c2-b1 JPEG XR 평면 헤더와 양자화 지수 (2026-12-15) ===
현재 작업 번호: P63-05-c2-b1 완료.
완료한 내용: 평면의 내부 색 형식·성분·색차 위치·밴드, 출력 정수 시프트 및 부동소수점 속성과 공용 양자화 지수를 읽는다.
변경 파일: JpegXrPlaneHeader, JpegXrPlaneHeaderTest, 계획과 이 문서.
검증 결과: javac -source 1.6 -target 1.6 및 JRE 6u45 TestRunner에서 3건 통과(build/p63-05-c2-b1.log). WIC RGB 및 회색 알파 평면 끝에서 타일 인덱스 시작 코드를 확인했다.
미해결 사항: 타일 인덱스·프로파일·타일별 양자화와 계수 복호는 후속 작업에 남아 있다.
다음 작업 번호: P63-05-c2-b2.

=== P63-05-c2-a JPEG XR 이미지 헤더 (2026-12-15) ===
현재 작업 번호: P63-05-c2-a 완료.
완료한 내용: 기본·별도 알파 스트림의 이미지 헤더에서 출력 크기와 색, 플래그, 매크로블록 기준 타일 경계 및 여백을 읽는다. 비트 읽기 범위를 스트림 내부로 제한한다.
변경 파일: media.image.jpegxr.JpegXrBits·JpegXrImageHeader, 이미지 헤더 시험과 계획.
검증 결과: JRE 6u45에서 이미지 헤더·컨테이너 6건 통과(build/p63-05-c2-a.log). javascript URL 작업 직후 Maven 전체 회귀도 6,218건 통과, 0건 실패, 57건 건너뜀(build/p63-13-c-all.log).
미해결 사항: 평면·타일별 계수와 픽셀 코덱은 후속 작업에서 검증한다.
다음 작업 번호: P63-05-c2-b.

=== P63-05-c1 JPEG XR 태그 기반 컨테이너 (2026-12-15) ===
현재 작업 번호: P63-05-c1 완료.
완료한 내용: T.832 부속서 A에서 첫 이미지의 화면 크기·UUID·방향과 기본·별도 알파 스트림의 범위를 읽는다. 손상 범위와 치수 한도를 검증한다.
변경 파일: media.image.jpegxr.JpegXrContainer, JpegXrContainerTest, WIC 무손실 참조 파일, 계획·기능 표·형식 기록.
검증 결과: javac -source 1.6 -target 1.6 및 JRE 6u45 TestRunner에서 3건 통과(build/p63-05-c1.log). WIC가 생성한 661바이트 파일을 사용했다.
미해결 사항: 헤더와 이미지 데이터 해석, 화소 검증과 HTML·CSS·캔버스 연결 및 인코더는 P63-05-c2·c3에 남아 있다.
다음 작업 번호: P63-05-c2.

=== P63-05-b H.265 라이선스 조사 (2026-12-15) ===
현재 작업 번호: P63-05-b 보류.
완료한 내용: 공개 H.265 권고안과 특허 신고 자료, HEVC Advance의 적용 범위 및 무료 다운로드 FAQ, VCL Advance 이전 공지를 확인했다. 이 프로젝트의 정지영상 전용 디코더를 무료 JAR·데스크톱 앱으로 배포하는 방식의 면제는 확인하지 못했다.
변경 파일: AGENTS.md, docs/progress/html5test.md와 이 문서.
검증 결과: tools/webfetch를 JRE 25로 실행해 공식 설명과 규격 PDF에 접근했다. HTML5test 415점 실행에서 canvas.heic는 No, canvas.avif는 Yes였다.
미해결 사항: 배포에 적용되는 라이선스 조건 또는 HEIC 목표 제외 결정. P63-05-a2의 JPEG XL 규범 본문 접근도 보류 상태다.
다음 작업 번호: P63-05-c.

=== P63-13-c3 프레임·팝업의 javascript 탐색 (2026-12-15) ===
현재 작업 번호: P63-13-c3 및 P63-13-c 완료.
완료한 내용: 프레임의 초기 빈 문서와 기존 활성 문서, 연결된 새 팝업의 초기 문서에서 탐색 대상의 스크립트 환경을 쓴다. 프레임의 로컬 이력에서 생성 HTML을 유지하고 샌드박스·오리진·CSP를 확인한다.
변경 파일: FrameContext·FrameNavigator·BrowserSession·ParsingPageLoader, 프레임과 새 창 통합 시험, 계획·기능 표·계약·README.
검증 결과: JRE 6u45 Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=JavascriptNavigation verify의 전용 시험 5건 및 실행 JAR 스모크 통과(build/p63-13-c3-mvn.log).
미해결 사항: P63-05-a2의 JPEG XL 규범 본문 접근을 다시 확인하는 동안 다른 형식의 작업을 진행한다.
다음 작업 번호: P63-05-b.

=== P63-13-c2 최상위 javascript 탐색 (2026-12-15) ===
현재 작업 번호: P63-13-c2 완료.
완료한 내용: 페이지의 링크·폼·Location에서 대상 문서의 실행 영역을 사용한다. 탐색은 대상 문서 확정과 오리진·CSP 확인 뒤 문서 큐에서 실행한다. 문자열 완료는 같은 URL의 이력 항목을 교체하고 이력 이동은 생성한 HTML 원문을 복원한다. 호스트의 setPage에는 기존 미지원 주소 오류 페이지를 적용한다.
변경 파일: BrowserSession·FrameNavigator·PageRuntime·PageSnapshot·ParsingPageLoader, URL·클릭 경로, 새로고침 및 PDF 링크 제한, 탐색 통합 시험과 계획·계약.
검증 결과: JRE 6u45에서 ScriptNavigationTest, PageInputTest, MetaRefreshIntegrationTest, UrlUtilTest, LegacyScriptCompatTest 및 ScriptExecutionPolicyTest 49건 통과(build/p63-13-c2-regression.log).
미해결 사항: 프레임과 새 창의 실행 및 이력은 P63-13-c3에서 확인한다.
다음 작업 번호: P63-13-c3.

=== P63-13-c1 javascript URL 평가 (2026-12-15) ===
현재 작업 번호: P63-13-c1 완료.
완료한 내용: 퍼센트 인코딩한 URL의 본문 전체를 문서의 기존 스크립트 환경에서 평가한다. 원시 문자열 완료만 HTML 후보로 돌려준다. CSP 탐색 유형은 script-src-elem의 대체 규칙을 사용하고 문서의 스크립트 허용 상태와 기존 오류·작업 시간 한도를 적용한다.
변경 파일: PageScripts·ContentSecurityPolicy·PageScriptsTest, 계획과 이 문서.
검증 결과: JDK 6u45 javac로 변경 클래스를 컴파일하고 JRE 6u45 TestRunner로 PageScriptsTest 및 ContentSecurityPolicyTest 47건 통과(build/p63-13-c1.log). WHATWG HTML과 CSP Level 3 초안을 도구로 2026-12-15 조회했다(HTML 서버 수정일 2026-12-14, CSP 2026-12-08). https://html.spec.whatwg.org/multipage/browsing-the-web.html#the-javascript:-url-special-case 및 https://w3c.github.io/webappsec-csp/#effective-directive-for-inline-check.
미해결 사항: 브라우저 탐색과 프레임·팝업 연결은 P63-13-c2·c3에서 검증한다.
다음 작업 번호: P63-13-c2.

=== P63-13-b EventSource 회귀 검증 (2026-12-15) ===
현재 작업 번호: P63-13-b 완료 후 인접 회귀 갱신.
완료한 내용: 기존 실패 시험의 데이터 URL을 계속 미지원인 주소로 바꾸고, 새로 허용된 데이터 URL의 이벤트 전달·불투명 오리진·연결 종료를 실제 Swing 문서에서 확인한다.
변경 파일: EventSourceIntegrationTest와 이 문서.
검증 결과: JRE 6u45에서 EventSourceIntegrationTest 8건 통과. 최초 전체 실행에서는 기존 실패 시험이 data URL을 계속 거부한다고 가정했다.
미해결 사항: P63-14에서 최종 전체 회귀를 다시 실행한다.
다음 작업 번호: P63-13-c1.

=== P63-13-b 데이터 URL (2026-12-15) ===
현재 작업 번호: P63-13-b 완료.
완료한 내용: 공통 요청 계층에서 data URL의 MIME, 퍼센트 바이트와 base64를 처리한다. 호스트 탐색과 iframe, 하위 리소스, 웹 요청·전용 워커 및 명시적 다운로드에서 처리한다. 페이지가 시작한 최상위 탐색을 막고 불투명 문서에 저장소·클래스패스 권한을 부여하지 않는다.
변경 파일: net.DataResourceLoader·UrlUtil·SchemePolicy·ResourceFetcher·Origin, 코어 요청·탐색·프레임·다운로드 계층, 워커·캔버스 및 관련 시험, 계획과 계약·기능 표.
검증 결과: Maven -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=DataUrl verify에서 JRE 6u45 전용 시험 7건과 실행 JAR 스모크를 통과했다. 다음으로 새 데스크톱 설정으로 실제 HTML5test 415/588점을 얻었으며 svg.image·canvas.webpLoad·canvas.avif가 모두 Yes였다. build/p63-13-b-focused.log 및 build/p63-13-b-html5test/report.tsv.
미해결 사항: SharedWorker에는 기존 동일 오리진·객체 URL 정책을 적용한다. JPEG XL·HEIC의 HTML5test 행에는 각 디코더가 필요하다. P63 전체 회귀와 재검사는 P63-14에서 추적한다.
다음 작업 번호: P63-13-c.

=== P63-13-a 제품 및 운영체제 User-Agent (2026-12-15) ===
현재 작업 번호: P63-13-a 완료.
완료한 내용: 요청과 창·워커의 User-Agent에 항상 Maven 메이저·마이너와 운영체제 정보를 포함한다. 데스크톱과 독립 플레이어까지 추가값만 설정·조회한다. 이전 데스크톱 설정 파일의 사용자 문자열은 접미어로 적용한다. Windows는 PE 버전 리소스를 순수 Java로 읽고 파일을 읽을 수 없으면 JVM 값으로 돌아간다.
변경 파일: SwingWebPanel, BrowserSession·Version·PlatformIdentity·WindowsVersionResource, MediaPlayerPanel, 페이지·워커 탐색기, 데스크톱 설정, 통합 시험과 사용자·도구 문서.
검증 결과: mvn -B -o -Pdesktop-video,desktop-pdf verify 성공. JRE 6u45에서 6,205건 통과, 실패 0건, 57건 건너뜀. 새 데스크톱 설정 경로의 HTML5test에서 swingwebpanel/0.5 (Windows NT 10.0; Win64; x64)로 414/588점 및 드래그 앤 드롭·편집 25개 행 Yes. 이 PC에서 JRE 6u45·7u80·8u202·25 모두 실제 PE 읽기와 플랫폼 형식 시험을 통과했다. build/p63-13-a-verify.log 및 build/p63-13-a-html5test/report.tsv.
미해결 사항: Linux·macOS와 32비트의 형식은 합성 입력으로 검증했다. 실물 실행은 Windows의 64비트 JVM에서 했다.
다음 작업 번호: P63-13-b.

=== P63-13-i 오프스크린 2D 인스턴스 호환 (2026-12-15) ===
현재 작업 번호: P63-13-i 완료.
완료한 내용: CanvasRenderingContext2D의 Symbol.hasInstance가 동일 영역의 실제 오프스크린 2D 컨텍스트도 받아들인다. 두 프로토타입, 컨텍스트별 메서드와 이름은 HTML LS의 구분을 유지한다.
변경 파일: CanvasBindings, CanvasOffscreenTest, AGENTS.md, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md 및 이 문서.
검증 결과: JRE 6u45 Canvas 회귀 92건 통과. 별도 프로토타입, 위조한 프로토타입과 메서드 수신자 오류 및 기존 그리기 시험을 확인했다. HTML5test offscreen.2d는 Yes였다. build/p63-13-i-canvas.log와 build/p63-13-i-html5test/report.tsv.
미해결 사항: 다른 HTML5test 미지원 항목은 각각의 P63 번호에서 추적한다.
다음 작업 번호: P63-13-a.

=== P63-05-e 비트맵 표시 캔버스 컨텍스트 (2026-12-15) ===
현재 작업 번호: P63-05-e 완료.
완료한 내용: HTML 캔버스와 OffscreenCanvas에서 ImageBitmapRenderingContext를 선택할 수 있다. transferFromImageBitmap은 원본 래퍼를 분리하고 화소와 오리진 표시를 넘긴다. null로 빈 그림을 복구하고 alpha:false이면 검정에 합성한다. 2d 모드와 상호 배타적이며 WebGL·WebGPU는 기존 정책을 유지한다.
변경 파일: CanvasBindings·OffscreenBindings, CanvasSurface·CanvasBitmap·ImageBitmapValue, BitmapRenderingContext, CanvasIntegrationTest·CanvasOffscreenTest, AGENTS.md 및 기능 표·진행 문서.
검증 결과: JRE 6u45 Canvas 회귀 92건과 래퍼 수명 처리 후 BitmapRenderer 재시험 2건 통과. Swing 실제 그리기, 크기가 다른 출력 그림, 오리진 플래그, 분리 오류, 컨텍스트 상호 배제와 불투명 합성을 확인했다. HTML5test의 offscreen.context는 Yes였다. build/p63-05-e-canvas.log, build/p63-05-e-wrapper.log, build/p63-05-e-html5test/report.tsv.
미해결 사항: OffscreenCanvas 2D의 instanceof 탐지는 P63-13-i에서 별도로 다룬다.
다음 작업 번호: P63-05의 미완료 이미지 디코더 및 P63-13의 독립 작업.

=== P63-05-d 무손실 Canvas WebP 출력 (2026-12-15) ===
현재 작업 번호: P63-05-d 완료.
완료한 내용: 순수 Java VP8L로 알파를 포함한 화소를 무손실 인코딩한다. toDataURL, toBlob, OffscreenCanvas.convertToBlob에서 image/webp로 출력한다. 품질 0.5 이상은 앞 행까지 탐색해 압축을 시도하며 모든 품질 설정이 원본 화소를 보존한다.
변경 파일: WebpLosslessEncoder, Vp8lDecoder, CanvasEncoder, 캔버스·WebP 시험, AGENTS.md, 기능 표 및 이 문서.
검증 결과: JRE 6u45 Canvas 회귀 90건과 WebpDecoderTest 3건 통과. FFmpeg N-125875-g5d4d3bdc61이 인코더의 257×23 RGBA 파일 두 개를 독립 복호해 원본과 SHA-256이 같았다. 품질 0에서 22,238바이트, 1에서 1,222바이트였다. HTML5test canvas.webp가 Yes였다. build/p63-05-d-canvas.log, build/p63-05-d-webp.log, build/p63-05-d-html5test/report.tsv.
미해결 사항: canvas.webpLoad는 P63-13-b의 data URL 지원이 필요하다.
다음 작업 번호: P63-05-e.

=== P63-05-a1 JPEG XL 자료와 판본 조사 (2026-12-15) ===
현재 작업 번호: P63-05-a1 완료. P63-05-a는 미완료.
완료한 내용: JPEG 위원회 작업표에서 18181-1:2024 코어, 18181-2:2026 파일 형식, 18181-3:2025 적합성, 18181-4:2022 참조 소프트웨어를 확인했다. 공개 개요와 libjxl의 BSD 3조항 및 별도 PATENTS 고지 범위를 기록했다.
변경 파일: AGENTS.md, docs/progress/html5test.md 및 이 문서.
검증 결과: tools/webfetch를 JRE 25에서 사용했다. JPEG 작업표, libjxl 형식 개요와 라이선스는 HTTP 200, ISO 18181-1 표준 페이지는 HTTP 403이었다.
미해결 사항: 해당 판의 규범 본문과 적합성 자료는 확인하지 못했다. 컨테이너·모듈러·VarDCT 복호, 애니메이션·알파·16비트와 독립 화소 비교는 미완료다.
다음 작업 번호: P63-05-a2, 자료 접근과 별개로 진행 가능한 P63-05-d.

=== P63-03-c WebM VP9 형식 판정 (2026-12-15) ===
현재 작업 번호: P63-03-c 및 P63-03 완료.
완료한 내용: 모듈이 활성화되면 WebM의 vp9·vp9.0을 Chromium과 같이 Profile 0으로 해석해 probably를 반환한다. 숫자 필드가 없는 vp09은 maybe를 유지하고, 명시적 Profile 1·3 및 MP4 재생은 미지원이다.
변경 파일: WebmVideoProvider, WebmSwingTest, AGENTS.md, 기능 표, docs/progress/video.md 및 이 문서.
검증 결과: Java 6 선택형 비디오 JAR로 WebmSwingTest 19건 통과(실패·건너뜀 0건). 새 데스크톱 설정 경로의 tools/html5test --mode desktop에서 video.codecs.webm.vp9이 Yes였다. build/p63-03-c-vp9.log 및 build/p63-03-html5test/report.tsv.
미해결 사항: HTML5test의 스트리밍 VP9 행은 P63-08-b에 남는다.
다음 작업 번호: P63-05-a.

=== P63-03-b MP4 FLAC과 형식 판정 (2026-12-15) ===
현재 작업 번호: P63-03-b 완료.
완료한 내용: ISO 기본 미디어의 fLaC·dfLa와 오디오 샘플 표를 읽어 기존 FLAC 프레임 복호기에 연결했다. 16비트 재생과 부동 소수점 PCM은 같은 복호기를 쓰고, 재생의 탐색은 샘플 표에서 위치를 찾는다. 두 FLAC MIME과 audio/mp4의 명시적 flac 코덱은 probably를 반환한다.
변경 파일: Mp4File, FlacDecoder·Mp4FlacSource, AudioDecoders, AudioIntegrationTest·ReferenceDecodeTest·AudioDecodersTest와 FFmpeg 참조 자료, AGENTS.md 및 기능 표·진행 문서.
검증 결과: JRE 6u45의 FLAC·MP4·레지스트리·독립 디코더 집중 시험 43건과 Maven -Dtest.filter=Mp4Flac verify의 실제 Swing 탐색·출력 및 참조 시험 2건 통과. FFmpeg N-125875-g5d4d3bdc61의 일반·조각 MP4를 3,200개 스테레오 프레임과 대조해 비트 단위로 일치했고 1,013 프레임 탐색 후도 같았다. HTML5test에서 FLAC 행은 Yes였다. build/p63-03-b-flac-focused.log, build/p63-03-b-playback.log, build/p63-03-html5test/report.tsv.
미해결 사항: ISO 기본 미디어 파서에서 사용하는 첫 오디오 트랙과 첫 미디어 편집 범위를 적용한다.
다음 작업 번호: P63-03-c.

=== P63-03-a 이미지 크기 IDL (2026-12-15) ===
현재 작업 번호: P63-03-a 완료.
완료한 내용: HTMLImageElement.width·height는 레이아웃의 콘텐츠 치수, 밀도를 보정한 고유 치수, 0 순으로 결정한다. 대입과 Image 생성자 인수는 HTML5 2014 unsigned long 반영으로 콘텐츠 속성에 기록한다.
변경 파일: DomInterfaces, ElementExtras, HostEnvironment, PageRuntime, PagePresentation, ImageLoadsTest, ImageLoadIntegrationTest, AGENTS.md, docs/FEATURE_MATRIX.md 및 이 문서.
검증 결과: JRE 6u45에서 mvn -B -o -pl browser -am -Dtest.filter=Image test를 실행해 이미지 시험 180건이 통과했다. 실제 HTTP 페이지에서 숨김·분리·깨진 이미지, 2x, CSS·테두리·변환·0px, 속성 대입을 확인했다. build/p63-03-a-image.log.
미해결 사항: HTML5test의 SVG data URL 검사는 P63-13-b와 함께 확인한다.
다음 작업 번호: P63-03-b.

=== P63-02 데스크톱 비디오 기본값 (2026-12-15) ===
현재 작업 번호: P63-02 완료.
완료한 내용: 선택 비디오 모듈이 있는 데스크톱 앱에서 재생을 기본으로 켠다. 이전 설정 파일은 자동 저장한 false와 직접 고른 false를 구별할 수 없어 저장된 값을 보존한다. 모듈이 없는 실행 JAR에서 체크 상자는 해제·비활성화되고 다른 설정을 저장해도 기존 비디오 값은 유지된다.
변경 파일: 데스크톱 Settings·SettingsDialog, SettingsStoreTest·SettingsTest, 앱·배포 안내, AGENTS.md, docs/progress/desktopapp.md·dist.md 및 이 문서.
검증 결과: mvn -B -o -pl desktopapp -am -Dtest.filter=desktopapp verify를 기본 및 -Pdesktop-video 구성에서 실행했다. JRE 6u45 데스크톱 시험이 각각 75건 통과했고 2건(독립 TLS 서버 미설정)을 건너뛰었다. 두 실행 JAR 모두 Java 6 smoke가 통과했다. 새 설정 경로의 tools/html5test --mode desktop에서 video.codecs.webm.vp8 및 video.codecs.webm.av1이 Yes였다. build/p63-02-basic.log, build/p63-02-video.log, build/p63-02-html5test/report.tsv.
미해결 사항: HTML5test의 MSE 스트리밍 행은 P63-08-b에서 구현한다.
다음 작업 번호: P63-03-a.

=== 버전 0.5.0 변경 (2026-12-15) ===
현재 작업 번호: 사용자 요청 버전 변경 완료.
완료한 내용: 루트와 일곱 모듈 POM의 버전을 0.5.0으로 변경하고 현재 체크아웃 좌표와 User-Agent 예시를 갱신했다. README 두 파일의 Maven XML 예제는 Maven Central 배포 전이므로 0.4.0을 유지했다. 버전 변경 절차에 PDF 모듈을 추가했다.
변경 파일: pom.xml, browser/desktopapp/engine/examples/pdf/tls13/video의 pom.xml, README.md, README.ko.md, docs/API_CONTRACT.md, docs/VERSIONING.md, docs/PROGRESS.md.
검증 결과: mvn -B -o clean verify 성공(JDK 6u45 제품 컴파일·회귀, 데스크톱 Java 6 smoke 성공). 선택 TLS 서버 미설정 등 일부 시험은 건너뛰었다. 아홉 제품 JAR의 Implementation-Version 및 엔진·브라우저 버전 리소스가 0.5.0임을 확인했다. Java 6에서 패키징된 데스크톱 JAR의 aboutText는 앱·컴포넌트 0.5.0, 기본 UA는 swingwebpanel/0.5, JSR 223 팩터리 버전과 ENGINE_VERSION 매개변수는 0.5.0을 반환했다. README XML 블록은 git HEAD와 동일하다.
미해결 사항: Maven Central에 0.5.0이 배포된 뒤 사용자가 README 두 파일의 Maven XML 예제를 갱신한다. 최초 보조 확인에서 ScriptEngine.get(ENGINE_VERSION)을 잘못 조회해 null을 얻었으며, 팩터리의 getParameter로 수정해 확인했다. 기존 P63-13-a UA 정책 구현 및 P55-05-b2 실제 장치 검증은 별도 미완료다.
다음 작업 번호: P63-02.

=== P63-04 사용자 결정 반영 (2026-12-14) ===
현재 작업 번호: P63-04와 P63-13-d 완료. P63-02, P63-03, P63-05~P63-14(P63-13-d 제외) 미완료.
완료한 내용: 사용자 결정을 계획과 기능 표에 기록했다. User-Agent는 항상 swingwebpanel/<메이저>.<마이너> (<운영체제 정보>)로 시작하고 setUserAgent 값은 그 뒤에 공백 하나를 두고 붙는 <추가사항>이다(기본 빈 문자열, getUserAgent는 <추가사항>만 반환, P63-13-a). data:·javascript: 스킴을 지원 대상에 추가했다(P63-13-b·c). 장치·외부 서비스 API는 Java 한계로 제외했다(EXC-17). 음성 합성·인식, Intl, 캔버스 히트 영역, OffscreenCanvas 2D instanceof 호환, Web SQL, FileSystem API를 작업으로 추가했다(P63-13-e~k).
변경 파일: AGENTS.md, docs/FEATURE_MATRIX.md, docs/progress/html5test.md, docs/PROGRESS.md.
검증 결과: 문서 작업이며 제품 코드는 변경하지 않았다. JRE 6u45와 7u80은 이 PC(Windows 11)에서 os.name·os.version을 Windows 8·6.2, Windows 8.1·6.3으로 보고했고 JRE 8u202 이상은 Windows 10·10.0으로 보고했다(P63-13-a 설계 근거).
미해결 사항: 사용자가 상단 "목표 - 지원 기능"의 지원 스킴 목록(20261214-002 커밋에 함께 포함)과 setUserAgent·getUserAgent 설명을 새 정책으로 고쳤다. getUserAgent()는 <추가사항>만 반환한다. 계약(API_CONTRACT 5.1, P01-12)은 P63-13-a·b·c 구현 때 갱신한다.
다음 작업 번호: P63-02.

=== P63-01 HTML5test 대조와 후속 작업 등록 (2026-12-14) ===
현재 작업 번호: P63-01 완료. P63-02~P63-14 미완료. P55-05-b2는 사용자 요청으로 계속 보류.
완료한 내용: 실제 SwingWebPanel과 데스크톱 앱으로 https://html5test.co/ 를 열어 사이트가 표시한 결과를 기록하는 tools/html5test를 만들었다. 실패 126행을 확인 식으로 대조해 판정하고 후속 작업을 AGENTS.md P63으로 등록했다. 사용자 결정(JPEG XL·HEIC·JPEG XR 구현 대상, 모듈 사용 가능 시 데스크톱 비디오 재생 기본 켜짐)을 계획과 기능 표에 반영했다.
변경 파일: tools/html5test(소스, sh·bat, AGENTS.md, README.md), AGENTS.md, docs/progress/html5test.md, docs/FEATURE_MATRIX.md, docs/ARCHITECTURE.md, docs/PROGRESS.md.
검증 결과: JDK 6u45로 도구를 빌드하고 JRE 6u45로 실행했다(클래스패스 desktopapp/target/swingwebpanel-desktopapp-video.jar). 컴포넌트·데스크톱 기본 구성 401/588점, missing 126행. 비디오 모듈 활성 시 WebM VP8·AV1 통과. 플랫폼 표기 UA로 413점(드래그 앤 드롭·편집 25행 통과). img.width/height가 0을 반환하는 결함(naturalWidth 42)과 blob:으로 SVG·WebP·AVIF 적재 성공, JPEG XL·HEIC 실패를 확인했다. 제품 코드는 변경하지 않았다.
미해결 사항: P63-04의 사용자 결정(기본 UA 운영체제 표기, data: 이미지, 장치·외부 서비스 API, EXC-09·16 재검토, 폐기·비규격 감지 항목)이 필요하다.
다음 작업 번호: P63-02.

=== P55-05-b2 실제 사운드 장치 검증 보류 (2026-12-13) ===
현재 작업 번호: P55-05-b2 및 상위 P55-05-b·P55-05 보류. 나머지 계획 항목 완료.
완료한 내용: 사용자 요청에 따라 실제 사운드 장치가 필요한 검증을 이번 작업에서 보류했다. 합성 입력과 Chromium 상호 운용의 검증 결과는 아래 작업 기록에 있다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/progress/webrtc.md.
검증 결과: 1885945a 작업 트리에서 JDK 6u45로 uicheck를 다시 빌드했다. JRE 6u45의 MicrophoneProbe는 현재 원격 Windows 세션에서 지원하는 Java Sound 입력이 없음을 알렸으며 종료 코드는 2였다. 장치 보류 후 제품 코드는 변경하지 않았다.
미해결 사항: 사용자가 재개를 요청하면 Java Sound에서 인식하는 실제 마이크가 있는 환경에서 PCM 읽기와 닫힘을 검증한다.
다음 작업 번호: 실제 장치 검증 재개 시 P55-05-b2.

=== P55-05-c3c WebRTC 상호 운용 범위와 실제 장치 확인 (2026-12-13) ===
현재 작업 번호: P55-05-c3c, P55-05-c3 및 P55-05-c 완료. 실제 입력 검증 P55-05-b2와 상위 P55-05-b·P55-05 미완료.
완료한 내용: Chromium이 BUNDLE 대답의 비태그 섹션에 ICE 정보를 반복하더라도 DTLS 속성은 태그에서 얻는다. 양쪽이 각각 제안하는 PCMU와 Chromium이 제안하는 PCMA에서 BUNDLE VP8·음성을 동시에 왕복했다. RFC 7742·7874의 필수 코덱 및 구현 범위를 기능 표와 계약에 반영하고 실제 마이크를 열어 샘플 수·닫힘만 확인하는 도구를 추가했다.
변경 파일: RtcBundleSdp·RtcBundleSdpTest, Web Audio 주석, uicheck의 양방향 시험과 MicrophoneProbe, AGENTS.md, docs/API_CONTRACT.md, docs/ARCHITECTURE.md, docs/FEATURE_MATRIX.md, docs/progress/webrtc.md 및 docs/PROGRESS.md.
검증 결과: 5f4cfa5e 스냅샷에서 mvn -B -o -Pdesktop-video,desktop-pdf verify 성공. Maven JDK 8u202에서 JDK/JRE 6u45 제품을 빌드·시험해 6204건 통과, 48건 건너뜀, 0건 실패. 데스크톱 실행 점검 및 PDF 443건 포함. build/p55-bundle-final-maven/verify.log. 후속 DTLS 태그 수정의 JRE 6u45 집중 RTC 85건 통과. build/p55-bundle-final-rtc.log.
검증 결과: Chromium 159.0.0.0에서 Swing 제안의 PCMU 및 Chromium PCMA 단독 제안이 각각 440·740 Hz, 양쪽 색상, 카메라 비활성 검정과 닫힘을 통과했다. build/p55-final-bundle-offer.log와 build/p55-final-bundle-pcma.log. Chromium이 PCMA만 응답하면서 PCMU RTP를 보낸 구성은 해당 페이로드를 거절했다. build/p55-bundle-swing-offer-chromium-trace.log.
미해결 사항: 현재 Windows 세션의 오디오 끝점은 원격 오디오 한 개다. Java Sound 지원 형식 네 개 모두에서 캡처 라인이 없으며 Java 6 실제 장치 도구의 결과는 종료 코드 2다. build/p55-jre6/microphone-info.log와 microphone-device-probe.log. Java Sound에서 인식하는 실제 마이크가 있는 환경에서 읽기·닫힘의 성공을 확인해야 한다.
다음 작업 번호: P55-05-b2.

=== P55-05-c3b 공개 오디오·영상 BUNDLE 및 스트림 연결 (2026-12-13) ===
현재 작업 번호: P55-05-c3b 완료, P55-05-c3c 미완료.
완료한 내용: 초기 협상 전 종류별 송신기 하나를 등록한다. MSID 트랙·스트림 식별자를 협상해 두 수신 이벤트가 동일한 원격 MediaStream을 공유할 수 있다. 한 비디오 요소에서 영상과 오디오를 재생하고 영상 트랙을 끝내도 남은 오디오를 계속 재생한다.
변경 파일: RtcMsid, RtcHostTransport, RtcSignalingSession, RtcSignalingTasks, RtcPeerConnectionApi, MediaStreamApi, MediaElements, 공개 회귀, uicheck와 시험 페이지, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 집중 공개 미디어 시험 3건 통과, 실패·건너뜀 0건. Chromium 159.0.0.0의 max-bundle 제안과 Swing 응답에서 같은 스트림의 두 트랙을 확인했다. Swing은 440 Hz 및 파란 화면을 받았고 Chromium은 740 Hz 및 빨강·녹색, 카메라 비활성 검정을 받았다. 양쪽 피어가 닫혔다. build/p55-bundle-public-stream-02.log 및 build/p55-bundle-chromium.log. RFC 8830은 2026-12-13에 tools/webfetch로 조회했다.
미해결 사항: 필수 코덱·섹션 호환 범위를 문서에 반영하고, 일관된 최신 회귀 검증을 남겨야 한다. 물리 마이크 샘플 검증에는 JRE 6 Java Sound가 제공하는 캡처 끝점이 필요하다.
다음 작업 번호: P55-05-c3c.

=== P55-05-c3a2 공통 경로의 보호 음성·영상 (2026-12-13) ===
현재 작업 번호: P55-05-c3a2 및 P55-05-c3a 완료, P55-05-c3b 미완료.
완료한 내용: 공통 ICE·DTLS에 서로 다른 G.711·VP8 페이로드 유형과 송신 SSRC를 연결했다. SRTP와 수신 큐는 출처별로 적용하고 공유한 제어 인증은 송신 SSRC별 SRTCP 재생 창을 유지한다. 같은 인증 출처가 다른 페이로드로 두 섹션에 들어갈 수 없다.
변경 파일: RtcBundledMedia, RtcHostTransport, RtcG711Transport, RtcVp8Transport, SrtpRtp, SrtpRtcp, RtcSelectedDtlsTest, SrtpRtcpTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 RTC 84건 통과, 실패·건너뜀 0건. 동일 UDP·DTLS 경로의 양방향 ±988 PCM과 서로 다른 VP8 바이트와 MID를 대조하고 공유 피어의 닫힘 후 두 종류의 수신이 함께 닫혔다. SRTCP가 두 송신 출처에서 인덱스 0을 독립 수락하고 위조·재생은 거부했다. build/p55-bundle-srtp-rtc.log.
미해결 사항: 공개 피어의 각 송신기, 두 수신 이벤트·요소 및 독립 Chromium 교환을 연결해야 한다.
다음 작업 번호: P55-05-c3b.

=== P55-05-c3a1 오디오·영상 BUNDLE SDP (2026-12-13) ===
현재 작업 번호: P55-05-c3a1 완료, P55-05-c3a2 미완료.
완료한 내용: 태그 미디어만 ICE 후보와 DTLS 매개변수를 제공하는 오디오·영상 제안과 응답을 만든다. 포트 0의 BUNDLE 전용 제안과 비태그 응답을 읽고 정확히 대응하는 위치의 코덱·방향·RTP 출처를 검증한다. 그룹 없는 응답과 충돌하는 페이로드 유형·출처를 BUNDLE로 확정하지 않는다.
변경 파일: RtcBundleSdp, RtcAudioSdp, RtcVp8Sdp, RtcDataSdpWriter, RtcSignalingSession, RtcBundleSdpTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 RTC 82건 통과, 실패·건너뜀 0건. 공통 ICE 자격 증명과 포트 0의 BUNDLE 전용 제안 및 충돌·누락 그룹의 JSEP 실패를 확인했다. build/p55-bundle-sdp-rtc.log. RFC 9143과 RFC 9429는 2026-12-13에 tools/webfetch로 조회했다.
미해결 사항: SDP가 가리키는 공통 경로에 두 SRTP 출처를 연결하고 공개 피어에서 사용할 수 있게 해야 한다.
다음 작업 번호: P55-05-c3a2.

=== P55-05-c2d 공개 카메라 트랙과 Chromium VP8 왕복 (2026-12-13) ===
현재 작업 번호: P55-05-c2d 및 P55-05-c2 완료, P55-05-c3a 미완료.
완료한 내용: 선택 VP8 인코더를 켠 문서의 카메라 캡처 트랙을 공개 addTrack과 연결했다. 보호 경로가 성립한 뒤 캡처 스레드에서 RGB를 부호화하고 트랙 비활성화는 같은 치수의 검정 화면을 보낸다. 피어 닫힘은 카메라를 정지시키지 않으며, 정지·문서 폐기는 장치를 해제한다.
변경 파일: CaptureFeed, MediaStreamApi, RtcPeerConnectionApi, RtcSignalingTasks, RtcHostTransport, RtcVideoFixture 및 독립 브라우저 시험 페이지, uicheck 안내, AGENTS.md 및 진행 문서.
검증 결과: JDK/JRE 6u45 RTC 80건 통과, 실패·건너뜀 0건. Chromium 159.0.0.0에서 Swing 합성 카메라의 빨강·녹색과 비활성 검정을 검출했고, Swing EDT는 Chromium Canvas에서 온 파란 프레임을 그렸다. 양쪽 피어 및 각 캡처 트랙을 닫았다. build/p55-vp8-camera-rtc.log와 build/p55-vp8-camera-chromium.log.
검증 결과: 75e53dab 스냅샷의 별도 빌드에서 Maven 데스크톱 video·pdf 프로필 verify 성공. JRE 6u45의 6,195건 통과, 45건 건너뜀, 0건 실패. build/p55-audio-final-maven/verify.log. 후속 VP8 변경은 위 집중 실행에서 확인했다.
미해결 사항: RTP 섹션을 한 피어의 공통 전송에 함께 연결하는 기능, 필수 코덱 호환 문서, JRE 6 실제 마이크의 가용 환경 확인이 남았다.
다음 작업 번호: P55-05-c3a.

=== P55-05-c2c VP8 RTP 분할 및 보호 송신 (2026-12-13) ===
현재 작업 번호: P55-05-c2c 완료, P55-05-c2d 미완료.
완료한 내용: VP8 프레임을 1100바이트 조각으로 나누어 15비트 PictureID, 파티션 0 시작 비트와 마지막 패킷 마커를 붙인다. 캡처 단조 시계를 90kHz RTP 시계로 바꾸고 협상한 페이로드 유형과 SSRC를 사용해 선택된 DTLS-SRTP 경로로 보낸다.
변경 파일: Vp8RtpPacketizer, RtcHostTransport, RtcVp8Transport 및 RTP·UDP·선택 복호기 시험, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 RTC 80건, 분할 1건, 선택 모듈 VP8 3건 통과, 실패·건너뜀 0건. 실제 인증 UDP에서 5000바이트의 보호 프레임 바이트가 일치했다. 순번·시각·PictureID 랩, 재정렬 및 불완전한 조각 다음의 새 키 화면 색상을 확인했다. build/p55-vp8-packetizer-rtc.log, build/p55-vp8-packetizer-fragments.log, build/p55-vp8-packetizer-decode.log. RFC 7741 §4는 2026-12-13에 tools/webfetch로 조회했다.
미해결 사항: 공개 카메라 트랙의 캡처 콜백 연결과 실제 Chromium 수신 확인이 남았다.
다음 작업 번호: P55-05-c2d.

=== P55-05-c2b RGB VP8 키 프레임 인코더 (2026-12-13) ===
현재 작업 번호: P55-05-c2b 완료, P55-05-c2c 미완료.
완료한 내용: 선택 모듈의 LiveVideoEncoder가 RGB를 제한 범위 BT.601 Y′CbCr 4:2:0으로 변환하고 4×4 DC 예측 잔차를 VP8 키 프레임으로 쓴다. 오른쪽과 아래 표시 경계를 확장하며 모든 프레임을 독립 복호할 수 있다.
변경 파일: LiveVideoEncoder, Vp8CoeffTables, Vp8KeyFrameEncoder, Vp8DcTokens, WebmVideoProvider, Vp8KeyFrameEncoderTest, Vp8EncoderFixture, uicheck 안내, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 VP8 프레임 시험 2건 통과, 실패·건너뜀 0건. FFmpeg N-125875-g5d4d3bdc61도 165바이트의 19×21 yuv420p 프레임을 복호했다. 네 사분면 RGB가 소스 채널당 3 이내였다. 생성한 IVF와 RGB는 build/p55-vp8-encoder-fixture 파일에 있다.
미해결 사항: 송신 인코더는 4×4 DC만 사용하는 키 프레임 방식이다. 블록 안의 세부 색상·질감, 프레임 간 압축과 비트율 제어는 없다. RTP 분할과 공개 영상 송신이 남았다.
다음 작업 번호: P55-05-c2c.

=== P55-05-c2a VP8 산술 파티션 쓰기 (2026-12-13) ===
현재 작업 번호: P55-05-c2a 완료, P55-05-c2b 미완료.
완료한 내용: 확률별 구간 분할, 정규화, 이미 쓴 바이트로 올림 전파, 고정 폭 리터럴과 파티션 종료를 선택 비디오 모듈에 추가했다.
변경 파일: Vp8BoolEncoder, Vp8BoolEncoderTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 집중 시험 2건 통과, 실패·건너뜀 0건. 극단 확률을 포함한 24000개 결정과 32비트 리터럴을 기존 복호기로 왕복했다. build/p55-vp8-bool-encoder.log. RFC 6386 §7은 2026-12-13에 tools/webfetch로 조회했다.
미해결 사항: VP8 키 프레임의 계수와 RGB 변환을 연결해야 한다.
다음 작업 번호: P55-05-c2b.

=== P55-05-c1c3 수신 오디오 재생과 Chromium 왕복 (2026-12-13) ===
현재 작업 번호: P55-05-c1c3, P55-05-c1c 및 P55-05-c1 완료.
완료한 내용: 공개 피어에서 오디오 RTCTrackEvent를 발행하고 audio.srcObject를 통해 인증한 PCM을 재생한다. 일시정지·음소거·음량과 피어·문서 수명에 맞춰 합성 출력 장치의 열기·닫힘을 확인했다. 원격 DTLS 닫힘과 SCTP 탐색의 경합도 연결 잠금으로 처리했다.
변경 파일: RtcLiveAudio, RtcHostTransport, IceHostConnection, RtcDataTransport, MediaElements, PageScripts, WindowGlobals, WebApis, MediaStreamApi, RtcPeerConnectionApi, RtcSignalingTasks, 관련 시험 및 uicheck 오디오 시험 자료와 안내.
검증 결과: JDK/JRE 6u45 RTC 회귀 79건 통과, 실패·건너뜀 0건. Chromium 159.0.0.0과 PCMU를 협상해 Chromium이 740 Hz, Swing이 440 Hz를 검출했으며 둘 다 닫혔다. 로그 build/p55-live-audio-final-rtc.log 및 build/p55-audio-chromium-05.log.
미해결 사항: 캡처 실제 장치, 영상 송신·복수 섹션, 전체 WebRTC 오디오 필수 코덱 지원이 남았다. Chromium 왕복은 PCMU, PCMA는 코덱 시험, 수신·선택과 송신용 보호 전송 시험 범위다.
다음 작업 번호: P55-05-c2a.

=== P55-05-c1c2 공개 캡처 트랙의 오디오 송신 (2026-12-13) ===
현재 작업 번호: P55-05-c1c2 완료, P55-05-c1c3 미완료.
완료한 내용: RTCPeerConnection.addTrack에서 초기 협상 전에 승인한 로컬 PCM 오디오 트랙을 등록하고 RTCRtpSender를 돌려준다. 선택 경로가 인증된 뒤에만 캡처에서 만든 PCM 블록을 보내며, 트랙을 끄면 송신 시계를 유지하고 무음을 보낸다. 피어 닫힘으로 구독을 제거한다.
변경 파일: RtcPeerConnectionApi, RtcSignalingTasks, MediaStreamApi, CaptureFeed, RtcHostTransport, WebFixture, RtcAudioSenderApiTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 공개 오디오 시험 1건 통과, 실패·건너뜀 0건. 문서에서 합성 마이크를 얻고 UDP 피어와 SDP·DTLS를 교환해 988 PCM과 트랙 비활성의 무음을 각각 확인했다. 중복 addTrack과 피어 종료 다음의 트랙 독립 정지도 확인했다.
미해결 사항: 수신 오디오 트랙과 요소 재생, Chromium 왕복, 복수 트랙 및 스트림 연계가 남았다. 현재 한 피어는 초기 협상에서 하나의 캡처 오디오 트랙만 보낸다.
다음 작업 번호: P55-05-c1c3.

=== P55-05-c1c1 캡처 PCM 블록 변환 (2026-12-13) ===
현재 작업 번호: P55-05-c1c1 완료, P55-05-c1c2 미완료.
완료한 내용: 16비트 교차 PCM의 바이트 순서를 읽고 채널을 모노로 혼합한다. 기존 대역 제한 리샘플러를 유지한 상태로 8000Hz에 맞춰 20ms마다 완전한 PCM 블록을 제공한다.
변경 파일: RtcAudioPacketizer, RtcAudioPacketizerTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 집중 시험 2건 통과, 실패·건너뜀 0건. 빅 엔디언 스테레오의 부호와 160번째 표본까지 보류하는 동작 및 리틀 엔디언 44.1kHz 신호의 분할·연속 읽기 출력 일치를 확인했다.
미해결 사항: 캡처 작업자의 블록을 공개 피어의 협상된 음성 송신기에 전달해야 한다.
다음 작업 번호: P55-05-c1c2.

=== P55-05-c1b2 보호 G.711 오디오 전송 (2026-12-13) ===
현재 작업 번호: P55-05-c1b 완료, P55-05-c1c1 미완료.
완료한 내용: 협상한 오디오의 UDP 경로에서 DTLS 키를 내보내 SRTP를 양방향 적용했다. RTP 표본 시계와 순번을 별도로 움직이고 인증한 최대 16개 PCM 블록을 시계 순으로 보관한다. 오디오 제어 패킷의 인증과 재생 검사를 수행한다.
변경 파일: RtcAudioBlock, RtcG711Transport, RtcRtpTransport, RtcVp8Transport, IceHostConnection, RtcHostTransport, RtcAudioTransportTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 WebRTC 회귀 75건 통과, 실패·건너뜀 0건. 실제 두 루프백 UDP 피어로 해당 방향 SRTP 키와 PCMU 양방향 데이터 및 정리를 확인했다. 별도 실제 DTLS 키로 PCMA의 RTP 시계 랩, 인증 태그 변조, 재전송과 재정렬을 대조했다.
미해결 사항: 로컬 캡처 리샘플링, 공개 MediaStream 송신·수신 및 RTCP 보고를 연결해야 한다.
다음 작업 번호: P55-05-c1c1.

=== P55-05-c1b1 G.711 오디오 SDP (2026-12-13) ===
현재 작업 번호: P55-05-c1b1 완료, P55-05-c1b2 미완료.
완료한 내용: 오디오 제안에서 고정 PCMU·PCMA를 광고하고, 응답에서 같은 번호의 모노 G.711 매핑을 선택한다. 동적 번호, 피어 선호, RTCP 다중화와 방향·SSRC를 읽고 오디오 전송 속성을 확정 전에 확인한다. 기존 VP8과 RTP SDP의 공통 속성 파서를 공유한다.
변경 파일: RtcRtpAttributes, RtcAudioSdp, RtcDataSdpWriter, RtcSignalingSession, RtcVp8Sdp 및 사용처, RtcAudioSdpTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 SDP 회귀 22건 통과, 실패·건너뜀 0건. 동적 A-law와 고정 μ-law, 스테레오 매핑 제외, 송신 전용 제안의 수신 전용 응답, 잘못된 방향의 협상 상태 보존 및 기존 데이터·VP8을 검증했다.
미해결 사항: 협상된 음성을 선택 UDP·DTLS 경로에서 SRTP로 교환해야 한다.
다음 작업 번호: P55-05-c1b2.

=== P55-05-c1a G.711 및 RTP 샘플 (2026-12-13) ===
현재 작업 번호: P55-05-c1a 완료, P55-05-c1b 미완료.
완료한 내용: 8000Hz 모노 PCMU·PCMA의 압축·확장과 기본 RTP 데이터그램 쓰기를 추가했다. RTP 유형 0/8, 20ms 160개 표본, 부호 없는 순번·타임스탬프·SSRC를 확인한다.
변경 파일: PcmConverter, RtpPacket, G711Payload, G711PayloadTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 RTP·SRTP 회귀 17건 통과, 실패·건너뜀 0건. FFmpeg N-125875의 PCMU 바이트와 PCMA 양자화 중심·포화 표본 및 256개 PCMA 중심 왕복을 확인했다. 최초 비교는 FFmpeg와 분할 경계 샘플 선택이 일부 달라, PCMA 독립 비교 입력을 각 분할의 중심 값으로 고정했다. RFC 3551·7874는 webfetch JRE 25로 2026-12-13 조회했다.
미해결 사항: G.711을 오디오 SDP, 보호 경로 및 공개 오디오 스트림에 연결해야 한다. RFC 7874가 함께 요구하는 Opus의 WebRTC 송신은 별도 검증 필요.
다음 작업 번호: P55-05-c1b.

=== P62-05-c2b2 비표준 PDF 용지 출력 및 P55-05-b2 장치 확인 (2026-12-13) ===
현재 작업 번호: P62 완료, P55-05-b2 미완료.
완료한 내용: 브라우저 및 독립 PdfViewer로 JRE 6 Pageable PostScript를 생성하고 Ghostscript 10.08.1의 pdfwrite 장치에서 실제 PDF를 출력했다. 독립 뷰어에 설정한 PrinterJob을 전달하는 API와 검증 도구를 추가했다. Java Sound 장치 조회를 uicheck에 추가했다.
변경 파일: PdfViewer, tools/uicheck 및 tools/pdfcheck의 인쇄 검증과 문서, AGENTS.md, README.md, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/progress/pdf.md, docs/PROGRESS.md.
검증 결과: Poppler에서 두 출력의 240×180 및 360×240pt MediaBox, 빨강·파랑 화소와 양쪽 경로의 129600화소 동일성을 확인했다. 처음 클래스 디렉터리로 실행한 PDF 회귀는 JAR 검사 3건이 실패했다. 아티팩트와 swp.jar 속성을 제공한 JDK/JRE 6u45 재시험은 443건 통과, 실패·건너뜀 0건이다. 앞선 캡처 변경 뒤 WebRTC 회귀도 70건 통과했다.
미해결 사항: 현재 세션은 Java Sound 모노 PCM 48/44.1/16/8 kHz에서 마이크 라인을 제공하지 않는다. 실제 입력은 검증하지 못했으며 합성 입력 검증은 이전 작업에 있다. Microsoft Print to PDF의 비표준 용지는 A4로 대체된다.
다음 작업 번호: P55-05-c1.

=== P55-05-a2c 및 P55-05-b1 승인한 입력과 트랙 수명 (2026-12-13) ===
현재 작업 번호: P55-05-a 완료, P55-05-b1 완료, P55-05-b2 미완료.
완료한 내용: 허용한 getUserMedia가 작업자에서 지정한 입력을 열고 문서에 MediaStream을 반환한다. Java Sound 마이크와 Swing 호스트 입력 공급자를 추가했다. 각 장치는 복제 트랙과 수명을 공유하며 복제본을 포함한 마지막 정지에서 해제한다.
변경 파일: SwingWebPanel, BrowserSession, PageRuntime, HostEnvironment, MediaCaptureProvider, JavaSoundCapture, MediaDevicesApi, MediaStreamApi, CaptureFeed, RtcLiveVideo, MediaDevicesApiTest, AGENTS.md, docs/PROGRESS.md 및 docs/API_CONTRACT.md.
검증 결과: JDK/JRE 6u45 캡처 시험 5건 통과, 실패·건너뜀 0건. 8000Hz 모노 PCM·24×12 영상, capture 스트림의 속성과 Swing video.srcObject 상태, 복제·정지, 부분 개방 실패, 탐색으로 중단한 뒤 늦은 입력 반환을 검증했다. 첫 합성 시험의 resize 이벤트 대기를 프레임·트랙 상태 확인으로 바꿨다.
미해결 사항: 설치한 실제 캡처 장치의 가용성을 확인해야 한다. 캡처 소스는 기본 장치 선택만 지원하며 장치별 제약, 오디오 재생, 인코딩 및 RTP 송수신은 후속 단계다.
다음 작업 번호: P55-05-b2.

=== P55-05-a2b 보안 MediaDevices 요청 (2026-12-13) ===
현재 작업 번호: P55-05-a2b 완료, P55-05-a2c 미완료.
완료한 내용: 보안 Window에 MediaDevices와 getUserMedia를 추가했다. 요청 사전, 실제 수신 객체 문서의 활성 상태, 캡처 권한을 확인한 뒤 오류를 Promise로 전달한다. 승인 요청을 해결할 실제 소스 연결은 다음 작업이다.
변경 파일: WindowGlobals, WebApis, MediaDevicesApi, MediaDevicesApiTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 MediaDevicesApiTest 2건 통과, 실패·건너뜀 0건. 첫 iframe 시험에서는 자식 프라미스가 처리되기 전에 프레임을 제거했다. 부모 렐름의 메서드를 빌려 호출하는 상황에서 실제 수신 문서의 정책과 호출 메서드 렐름의 프라미스를 사용하도록 수정하고, 허용·거부·분리 검사를 순서대로 확인했다.
별도 전체 회귀: 커밋 79075055의 격리 Maven 실행은 브라우저 4546 통과·41 건너뜀·1 실패에서 중단됐다. Web Audio의 44.1→48 kHz 길이 시험에서 23920 프레임을 관측했다. 같은 빌드에서 MediaElementSourceScriptTest만 다시 실행하자 이 사례를 포함한 10건이 통과했다. 로그는 build/p55-partial-full-jre6.log 및 build/p55-partial-webaudio-retry.log다.
미해결 사항: 승인한 입력의 비동기 개방·Stream 연결 및 정지·폐기를 구현한다.
다음 작업 번호: P55-05-a2c.

=== P55-05-a2a 캡처 응답·프레임 권한 정책 (2026-12-13) ===
현재 작업 번호: P55-05-a2a 완료, P55-05-a2b 미완료.
완료한 내용: 기존 오리진 허용 목록 파서를 camera·microphone 응답 헤더와 iframe allow에도 적용한다. 문서의 권한과 컨테이너 권한을 모두 검사하고 상위에서 거부한 캡처 기능의 재위임을 막는다.
변경 파일: OriginPermission(이전 IsolationPermission), CrossOriginPolicy, FrameContext, PageRuntime, CapturePolicyTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 권한 1건 및 기존 응답·격리 회귀 4건 통과, 실패·건너뜀 0건. 최초 묶음 필터가 단일 문자열 검색으로 처리되어 0건이 실행되어 각각 실행했다. 두 기능의 독립 선언, 헤더 제한, 동일 오리진 상속, 명시적 위임, 불투명 대상 거부를 확인했다.
미해결 사항: 공개 MediaDevices의 브랜딩, 요청 형식·활성 문서 및 Promise 결과를 연결해야 한다.
다음 작업 번호: P55-05-a2b.

=== P55-05-a1 오리진별 호스트 캡처 권한 (2026-12-13) ===
현재 작업 번호: P55-05-a1 완료, P55-05-a2 미완료.
완료한 내용: SwingWebPanel의 setMediaCapturePermission이 신뢰할 수 있는 오리진에 카메라·마이크 권한을 각각 설정한다. 컴포넌트 기본값은 두 권한 거부이며 세션과 오리진 사이에서 권한을 공유하지 않는다. 문서 런타임은 자기 오리진의 호스트 권한만 조회한다.
변경 파일: SwingWebPanel, BrowserSession, HostEnvironment, PageRuntime, BrowserSessionTest, AGENTS.md 및 docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 BrowserSessionTest 16건 통과, 실패·건너뜀 0건. 기본 거부, 포트 분리, 불투명 및 보안 요건을 충족하지 않는 오리진, 컴포넌트 분리, 권한 교체·철회와 폐기 후 요청을 확인했다. 초기 컴파일에서 생성자 로컬 변수에 접근한 오류를 이미 보관하던 문서 오리진 URL 사용으로 수정했다.
미해결 사항: 보안 컨텍스트·임베딩 정책·문서 수명 검사와 getUserMedia, Java Sound 및 호스트 소스, 미디어 송수신을 연결해야 한다.
다음 작업 번호: P55-05-a2.

=== P55-03-d4-b2 Chromium 데이터그램 유실·재정렬 (2026-12-13) ===
현재 작업 번호: P55-03 완료, P55-05-a1 미완료.
완료한 내용: uicheck의 동일 호스트 UDP 릴레이로 Chromium과 Swing 사이의 DTLS 데이터그램을 정해진 패턴으로 조작하고 스크립트에서 결과를 검증했다.
변경 파일: tools/uicheck의 RtcDataRoute, EchoServer, UiCheck, 시험 HTML 및 사용 문서, AGENTS.md, docs/PROGRESS.md, docs/FEATURE_MATRIX.md 및 docs/progress/webrtc.md.
검증 결과: Chromium 159.0.0.0 및 JRE 6u45 Swing에서 재전송 0회 패킷을 버리고, 뒤이은 순차 수명 패킷 두 개를 역순으로 전달했으며, 세 번째의 첫 전송을 버린 뒤 재시도를 전달했다. 별도 Chromium 피어가 순차 복구와 재전송 0회 메시지 생략을 확인했고 Swing 저장소가 두 채널의 닫힘 뒤 성공을 기록했다. 로그는 build/p55-loss-chromium-02.log다. 초기 Windows 배치 명령에서 URL의 &가 분리되어 단일 쿼리 토큰 partial-loss로 실행했다.
미해결 사항: WebRTC 로컬 장치 권한, 캡처, 인코딩·송수신 및 PDF 비표준 용지 검증.
다음 작업 번호: P55-05-a1.

=== P55-03-d4-b1 Chromium 부분 신뢰 및 수신 한도 (2026-12-13) ===
현재 작업 번호: P55-03-d4-b1 완료, P55-03-d4-b2 미완료.
완료한 내용: 루프백 시험 페이지의 partial 모드에서 Chromium이 비순차 재전송 0회 채널을, Swing이 순차 수명 4000 ms 채널을 개설한다. 두 피어에 서로 다른 SDP 수신 한도를 알린다.
변경 파일: tools/uicheck/pages/rtc-data-native.html, rtc-data-swing.html, tools/uicheck/AGENTS.md, tools/uicheck/README.md, AGENTS.md, docs/PROGRESS.md, docs/progress/webrtc.md.
검증 결과: 독립 Chromium 159.0.0.0과 JRE 6u45 Swing에서 DCEP 옵션, 양방향 메시지와 채널 닫힘을 확인했다. Chromium은 8193바이트, Swing은 12289바이트 송신에서 TypeError를 반환했고 uicheck 저장소 단언과 종료 코드 0을 확인했다. 로그는 build/p55-partial-chromium.log에 있다.
미해결 사항: 실제 선택 경로의 유실·재정렬과 재전송을 확인해야 한다.
다음 작업 번호: P55-03-d4-b2.

=== P55-03-d3-c2 공개 부분 신뢰 데이터 채널 (2026-12-13) ===
현재 작업 번호: P55-03-d3 완료, P55-03-d4-b1 미완료.
완료한 내용: createDataChannel의 두 부분 신뢰 옵션을 Web IDL unsigned short로 변환하고 한 번에 하나를 DCEP로 교환한다. 제어 메시지는 계속 순차 신뢰 방식으로 보내며, 채널 사용자 메시지에 협상한 SCTP 정책을 적용한다.
변경 파일: RtcPeerConnectionApi, RtcDataChannelApi, RtcDataChannels, RtcDataChannelApiTest, AGENTS.md, docs/PROGRESS.md, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md 및 docs/progress/webrtc.md.
검증 결과: JDK/JRE 6u45 WebRTC 회귀 70건 통과, 실패·건너뜀 0건. 두 Java 피어가 순차 수명 및 비순차 재전송 0회 채널에서 상대의 속성, 양방향 문자열·바이너리와 닫힘을 확인했다. 앞선 경로 크기 탐색의 별도 WebRTC 회귀도 69건 통과했다.
미해결 사항: 독립 브라우저의 부분 신뢰, 다른 메시지 크기와 유실·재정렬을 확인해야 한다.
다음 작업 번호: P55-03-d4-b1.

=== P55-03-d2-c3e3b SCTP 보호 경로 크기 탐색 (2026-12-13) ===
현재 작업 번호: P55-03-d2 완료, P55-03-d3-c2 미완료.
완료한 내용: 선택한 DTLS 경로에서 확인된 탐색 크기로 새 SCTP DATA 조각과 송신 혼잡 계산의 기준을 갱신하고, 이미 순번을 받은 조각의 경계를 보존한다.
변경 파일: RtcDataTransport, SctpAssociation, SctpCongestion, SctpSender, RtcDataTransportTest, SctpAssociationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 SCTP 회귀 59건 통과, 실패·건너뜀 0건. 제어 시계에서 확인 전후의 조각 크기와 수신 바이트를 대조했고 실제 DTLS 소켓 양쪽에서 크기 상향과 데이터 왕복을 확인했다.
미해결 사항: 보호 경로에서 이미 번호를 받은 조각이 새 MTU를 넘을 때에는 기존 조각 경계를 유지한다. 다음 작업에서 DCEP와 공개 채널에 부분 신뢰 옵션을 연결한다.
다음 작업 번호: P55-03-d3-c2.

=== P55-03-d2-c3e3a SCTP 경로 탐색 청크 (2026-12-13) ===
현재 작업 번호: P55-03-d2-c3e3a 완료, P55-03-d2-c3e3b 미완료.
완료한 내용: DTLS 캡슐화 여유를 두고 HEARTBEAT와 PAD를 조합해 정확한 크기의 SCTP 탐색을 만든다. 현재 nonce가 일치하는 확인에만 한도를 올리고 연속 손실에는 작은 크기로 다시 탐색한다.
변경 파일: SctpPathMtu, SctpPathMtuTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 집중 시험 2건 통과, 실패·건너뜀 0건. RFC 8899 §6.2.3 및 RFC 4820 §3에 맞춰 바이트 길이, 지연·위조 응답, 탐색 재시도와 하향 전환을 검사했다.
미해결 사항: 연관과 실제 DTLS 경로 및 송신 DATA 조각 크기에 연결해야 한다.
다음 작업 번호: P55-03-d2-c3e3b.

=== P55-03-d2-c3e2 SCTP 송신 혼잡 및 빠른 재전송 (2026-12-13) ===
현재 작업 번호: P55-03-d2-c3e2 완료, P55-03-d2-c3e3 미완료.
완료한 내용: 송신기가 패딩을 포함한 DATA 크기로 혼잡 윈도를 계산하고 새로운 SACK의 누락 보고로 빠른 재전송을 결정한다. RTT 표본에서 모호한 재전송을 제외하고, 타이머 만료 뒤 첫 복구 패킷의 확인까지 추가 재전송을 기다린다.
변경 파일: SctpData, SctpSender, SctpAssociation, RtcDataTransport, SctpSenderTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 SCTP 회귀 56건 통과, 실패·건너뜀 0건. 기존 SACK 철회 시험은 복구 패킷 확인 전에 두 번째 재전송을 기다려 실패했다. RFC 9260 §7.2.3에 맞춰 확인 전 대기와 확인 후 철회 조각 재전을 각각 확인했다. RFC 8899 원본은 webfetch JRE 25로 2026-12-13 조회했다.
미해결 사항: 보호 경로의 탐색 및 송신 조각 크기 갱신, 이후 공개 부분 신뢰 채널이 남았다.
다음 작업 번호: P55-03-d2-c3e3.

=== P55-03-d2-c3e1 SCTP 혼잡·RTT 상태 (2026-12-13) ===
현재 작업 번호: P55-03-d2-c3e1 완료, P55-03-d2-c3e2 미완료.
완료한 내용: SctpCongestion이 주소군별 초기 윈도, 느린 시작·혼잡 회피, 빠른 유실·시간 초과 감소와 RTT 보정 및 RTO 상한을 보관한다.
변경 파일: SctpCongestion, SctpCongestionTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 집중 시험 2건 통과, 실패·건너뜀 0건. RFC 9260 §6.3.1, §7.2의 고정 사본에서 증감 규칙과 RTT 계산을 대조했다.
미해결 사항: 송신기 SACK·빠른 재전송과 경로 크기 갱신에 혼잡 상태를 연결해야 한다.
다음 작업 번호: P55-03-d2-c3e2.

=== P55-03-d2-c3d SCTP 부분 신뢰 협상 및 연관 (2026-12-13) ===
현재 작업 번호: P55-03-d2-c3c 및 P55-03-d2-c3d 완료, P55-03-d2-c3e 미완료.
완료한 내용: INIT·INIT ACK와 인증 쿠키에서 부분 신뢰를 합의한다. 협상 뒤에만 FORWARD TSN을 생성하고 처리하며 미협상 청크에는 SCTP 오류로 응답한다. 유실한 전달 확인은 재전송하고 확인 전에는 종료하지 않는다.
변경 파일: SctpInit, SctpStateCookie, SctpAssociation, RtcDataTransport, SCTP 연관 및 실제 DTLS 전송 시험, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45와 선택 TLS 모듈의 SCTP 집중 회귀 52건 통과, 실패·건너뜀 0건. 제어 시계에서 유실·재설정·종료와 미지원 피어를, 실제 선택 DTLS에서 양쪽 협상과 부분 신뢰 메시지를 확인했다.
미해결 사항: 혼잡·경로 크기 갱신, DCEP 및 공개 옵션 연계가 남았다.
다음 작업 번호: P55-03-d2-c3e1.

=== P55-03-d2-c3c1 SCTP 부분 신뢰 송신기 (2026-12-13) ===
현재 작업 번호: P55-03-d2-c3c1 완료, P55-03-d2-c3c2와 P55-03-d2-c3d 미완료.
완료한 내용: 송신기가 메시지 수명과 조각 재전송 한도를 적용한다. 같은 메시지의 남은 조각을 함께 포기하고 앞선 신뢰 DATA를 넘어가지 않는 FORWARD TSN을 생성하거나 재전송한다.
변경 파일: SctpSender, SctpSenderTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45의 SCTP 회귀 49건 통과, 실패·건너뜀 0건. 미전송·미확인 조각 일괄 포기와 신뢰 메시지 앞의 지연, 32비트 TSN 랩, ACK 유실과 비순차 SSN 생략을 검증했다.
미해결 사항: 연관의 INIT·쿠키 및 수신과 연결한 뒤 실제 FORWARD TSN 확인이 스트림 재설정과 종료에서 반영되는지 확인해야 한다.
다음 작업 번호: P55-03-d2-c3d, 이후 P55-03-d2-c3c2.

=== P55-03-d2-c3b3 SCTP 수신 FORWARD TSN (2026-12-13) ===
현재 작업 번호: P55-03-d2-c3b3 및 P55-03-d2-c3b 완료, P55-03-d2-c3c 미완료.
완료한 내용: 수신기가 FORWARD TSN을 처리해 누적 확인과 지정한 스트림의 SSN을 진행한다. 단절 조각을 해제하고 생략 구간에서 이미 도착한 완성 메시지는 순서대로 전달한다.
변경 파일: SctpReceiver, SctpReceiverTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 SCTP 회귀 47건 통과, 실패·건너뜀 0건. TSN·SSN 랩의 유실과 재조립, 같은 FORWARD TSN의 재수신, 영향 없는 스트림과 윈도 회계를 확인했다.
미해결 사항: 송신 정책·포기와 FORWARD TSN 재전송을 구현한 뒤 INIT 협상 및 연관에 연결해야 한다.
다음 작업 번호: P55-03-d2-c3c.

=== P55-03-d2-c3b2 TSN 간격과 독립 메시지 전달 (2026-12-13) ===
현재 작업 번호: P55-03-d2-c3b2 완료, P55-03-d2-c3b3 미완료.
완료한 내용: 누적 TSN 앞에 간격이 있어도 이미 완성할 수 있는 메시지를 조립하고 해당 스트림 규칙에 따라 전달한다. 데이터가 해제된 슬롯은 SACK 및 중복 판정에 보존한다.
변경 파일: SctpReceiver, SctpReceiverTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 SCTP 회귀 45건 통과, 실패·건너뜀 0건. 누락 TSN 앞에서 독립 순차 스트림과 역순 비순차 조각을 전달하고, 누적 ACK가 그대로 유지되는지와 윈도·중복 회계를 검증했다.
미해결 사항: 수신 FORWARD TSN의 생략 조각·순번 처리와 송신·협상이 남았다.
다음 작업 번호: P55-03-d2-c3b3.

=== P55-03-d2-c3b1 SCTP 스트림 순서 및 수신 재설정 (2026-12-13) ===
현재 작업 번호: P55-03-d2-c3b1 완료, P55-03-d2-c3b2 미완료.
완료한 내용: 완성된 순차 메시지는 스트림별 SSN에 따라 전달하며, 비순차 메시지는 대기하지 않는다. SSN을 기다리는 메시지를 수신 윈도에 반영하고 RE-CONFIG 수신 완료에서 순번을 초기화한다.
변경 파일: SctpReceiver, SctpAssociation, SctpReceiverTest, SctpAssociationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45와 선택 TLS·비디오 클래스패스에서 SCTP 43건, Rtc 필터 69건이 각각 통과했다. 중복 SSN 차단, 다른 스트림의 앞선 전달, 스트림 재개설 및 기존 공개 데이터 채널을 확인했다.
미해결 사항: 전송 순번 간격 앞뒤의 별도 메시지 전달, FORWARD TSN 적용, 송신 만료·협상과 혼잡 제어가 남았다.
다음 작업 번호: P55-03-d2-c3b2.

=== P55-03-d2-c3a SCTP FORWARD TSN 프레이밍 (2026-12-13) ===
현재 작업 번호: P55-03-d2-c3a 완료, P55-03-d2-c3b1 미완료.
완료한 내용: RFC 3758의 타입 192 청크와 누적 TSN·생략 스트림/SSN 쌍을 읽고 쓴다. 수신 예약 플래그는 무시하고 송신 시 0을 사용한다. 수신·송신·협상·혼잡 검증을 하위 항목으로 나눴다.
변경 파일: SctpForwardTsn, SctpForwardTsnTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 TestRunner net.rtc.sctp 42건 통과, 실패·건너뜀 0건. RFC 3758 §3.2(2004-05, 기존 2026-12-12 tools/webfetch 사본)를 참고해 고정 청크 바이트와 unsigned 경계·잘림을 대조했다.
미해결 사항: 수신 스트림 전달, 송신 만료와 포기, 초기화 협상 및 혼잡 제어가 남았다.
다음 작업 번호: P55-03-d2-c3b1.

=== P55-03-b4-c3c3c3 Chromium Trickle TURN 릴레이 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3c3c3, P55-03-b4-c3 및 P55-03-b 완료. P55-03-d2-c3 미완료.
완료한 내용: Java 6 Swing 릴레이 전용 피어와 Chromium 간에 후보 없는 SDP 뒤 후보·완료를 교환했다. 로컬 TURN 서버로 한글과 바이너리를 왕복하고 채널과 할당을 닫았다.
변경 파일: tools/uicheck LocalTurnFixture·데이터 채널 페이지·공용 스크립트·사용 문서, AGENTS.md, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/PROGRESS.md.
검증 결과: JRE 6u45와 Chromium 159.0.0.0, 동일 호스트 UDP TURN 시험 서버에서 `--expect-storage rtc.data.relay exchanged-and-closed` 통과. 서버가 인증 Allocate와 Refresh 삭제를 확인했다. 로그는 build/p55-trickle-relay-numeric.log와 build/p55-local-turn-fixture-numeric.log.
미해결 사항: Chromium이 mDNS 이름만 제공한 첫 시험에서는 양쪽 ICE가 실패했다. 성공 시험은 같은 호스트의 알려진 숫자 주소를 루프백 시그널링에서 제공했다. 제품의 릴레이 전용 모드가 mDNS를 직접 해석하는 기능은 검증 범위 밖으로 기록한다.
다음 작업 번호: P55-03-d2-c3.

=== P55-03-b4-c3c3c2 Chromium Trickle 재시작 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3c3c2 완료, P55-03-b4-c3c3c3 미완료.
완료한 내용: 첫 채널 종료 뒤 Chromium이 ICE를 재시작하도록 루프백 시험을 확장했다. 양쪽의 새 사용자 이름 조각과 후보·완료를 확인하고 Swing에 이전 Chromium 후보를 다시 보내 OperationError를 받았다.
변경 파일: tools/uicheck 데이터 채널 페이지·공용 스크립트·EchoServer·사용 문서, AGENTS.md, docs/PROGRESS.md.
검증 결과: JRE 6u45 Swing 및 Chromium 159.0.0.0에서 양쪽 연결 상태가 다시 connected로 돌아왔다. `--expect-storage rtc.data.restart connected-and-stale-rejected` 통과. 로그는 build/p55-trickle-restart.log.
미해결 사항: 독립 브라우저와 로컬 TURN 서버를 함께 사용한 릴레이 전용 연결 검증이 남았다. Ubuntu WSL의 대체 서버 준비는 현재 실행에서 ERROR_SYSTEM_RESOURCE로 실패했다.
다음 작업 번호: P55-03-b4-c3c3c3.

=== P55-03-b4-c3c3c1 Chromium Trickle 데이터 채널 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3c3c1 완료, P55-03-b4-c3c3c2 미완료.
완료한 내용: uicheck 루프백 페이지에 후보 없는 SDP와 독립된 후보·완료 전송을 추가했다. Java 6 Swing과 Chromium 159.0.0.0에서 데이터가 왕복한 뒤 채널을 닫았다.
변경 파일: tools/uicheck의 EchoServer, 데이터 채널 시험 페이지·공용 스크립트, AGENTS.md·README.md, 계획·진행 문서.
검증 결과: JDK 6u45로 EchoServer를 컴파일하고 JRE 6u45 Swing과 내장 Chromium을 같은 로컬 서버에 연결했다. 양쪽 후보·완료 수신, connected, 한글·3바이트 왕복 및 채널 닫힘을 확인했고 `--expect-storage rtc.data.trickle exchanged-and-closed`가 통과했다. 로그는 build/p55-trickle-chrome-cua.log. sourcecheck 7개 위반 0건.
미해결 사항: 별도 Chrome 앱 자동 시작은 이 환경의 UI 접근으로 사용할 수 없어 내장 Chromium을 사용했다. 독립 브라우저의 재시작과 별도 로컬 TURN 서버의 릴레이 검증이 남았다.
다음 작업 번호: P55-03-b4-c3c3c2.

=== P55-03-b4-c3c3b2 공개 addIceCandidate (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3c3b2 및 P55-03-b4-c3c3b 완료, P55-03-b4-c3c3c 미완료.
완료한 내용: JS addIceCandidate와 canTrickleIceCandidates를 연결했다. 후보·빈 완료·null을 시그널링 작업 순서대로 읽고 현재 실행 중인 세대에 적용한다.
변경 파일: RtcPeerConnectionApi, RtcIceCandidateApi, RtcSignalingTasks, RtcSignalingSession, RtcSdpTransport, RtcPeerConnectionApiTest, AGENTS.md, docs/API_CONTRACT.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45와 TLS·비디오 선택 모듈로 TestRunner Rtc 69건 통과, 실패·건너뜀 0건. 공개 JavaScript 피어끼리 후보 없는 SDP를 먼저 협상한 뒤 실제 후보와 완료를 전달해 데이터 채널을 열었다. 미디어 ID 오류·중복·프라미스 오류와 전송 데이터를 확인했다.
미해결 사항: 독립 브라우저에서 Trickle·재시작·릴레이 상호 운용을 검증해야 한다.
다음 작업 번호: P55-03-b4-c3c3c.

=== P55-03-b4-c3c3b1 실행 중인 ICE 체크리스트 갱신 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3c3b1 완료, P55-03-b4-c3c3b2 미완료.
완료한 내용: Trickle을 알린 SDP는 후보가 비어 있어도 검사를 열고 이후 도착한 같은 세대 스냅샷을 수신 작업에 전달한다. 기존 쌍 상태와 정규 지명을 유지하고 완료 뒤 검사 기한을 적용한다.
변경 파일: IceHostConnection, RtcHostTransport, RtcSdpTransport, IceHostConnectionTest, RtcSelectedDtlsTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 및 선택 TLS 모듈로 TestRunner net.rtc 150건 통과, 실패·건너뜀 0건. 실제 UDP에서 지연 후보의 첫 검사를 관찰하고, 무응답하는 높은 후보 뒤에 도착한 후보가 지명되어 양방향 DTLS 데이터를 교환했다.
미해결 사항: JavaScript의 addIceCandidate와 독립 브라우저 검증이 남았다.
다음 작업 번호: P55-03-b4-c3c3b2.

=== P55-03-b4-c3c3a 원격 SDP 후보와 완료 표시 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3c3a 완료, P55-03-b4-c3c3b 미완료.
완료한 내용: 원격 후보를 미디어 ID 또는 색인과 ICE 인증 정보로 확인하고 해당하는 대기·확정 SDP에 추가한다. 후보 중복과 완료 이후의 늦은 후보를 무시하고 롤백 시 세대별 스냅샷을 보존한다.
변경 파일: RtcRemoteCandidates, SdpDescription, RtcSignalingSession, RtcSignalingSessionTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 TestRunner RtcSignalingSessionTest 6건 통과, 실패·건너뜀 0건. 별도 고정 소스 93d19ca5에서 JDK 8 Maven과 JDK/JRE 6으로 `mvn -B -o -Pdesktop-video,desktop-pdf verify`는 전체 6,154건 통과, 실패 0건, 39건 건너뜀 및 데스크톱 smoke 통과. 전체 회귀는 공개 TURN 구성까지 포함한다. C3a 이후 변경은 위 집중 시험으로 검증했다.
미해결 사항: 공개 후보 추가와 실행 중인 UDP 검사 연결, 독립 브라우저 검증이 남았다.
다음 작업 번호: P55-03-b4-c3c3b.

=== P55-03-b4-c3c2b 세대별 로컬 ICE 후보 이벤트 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3c2b 및 P55-03-b4-c3c2 완료, P55-03-b4-c3c3 미완료.
완료한 내용: 적용한 로컬 설명에서 후보, 미디어별 빈 후보 및 전체 null 후보를 각각 문서 작업으로 전달한다. 같은 ICE 세대의 중복을 제외하고 재시작은 새 후보를 전달한다. STUN·TURN 후보에 실제 탐색 URI를 보관한다.
변경 파일: RtcLocalCandidateEvents, RtcPeerConnectionApi, RtcSignalingTasks, RtcIceCandidateApi, WebApis, ICE 후보·전송·서버 클래스, RtcPeerConnectionApiTest, AGENTS.md, docs/API_CONTRACT.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 TLS·비디오 선택 모듈 포함 TestRunner Rtc 65건 통과, 실패·건너뜀 0건. TURN 후보의 서버 URI, 신뢰 이벤트, 후보 순서, 반복 설명, 롤백·닫힘 및 재시작을 확인했다. 첫 시험에서 전역 Window에 이미 있는 closed 이름을 사용해 실패했고 시험 변수 이름을 바꿔 재실행했다.
미해결 사항: SDP는 수집을 마친 묶음으로 생성한다. 원격 후보 추가, 동작 중인 체크리스트, 독립 브라우저 Trickle 검증은 남았다.
다음 작업 번호: P55-03-b4-c3c3a.

=== P55-03-b4-c3c2a 공개 ICE 후보 이벤트 타입 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3c2a 완료, P55-03-b4-c3c2b 미완료.
완료한 내용: RTCPeerConnectionIceEvent 생성자, 브랜드 있는 후보와 선택 URL 및 Event 플래그를 연결했다. DOM 요소에 디스패치한 사용자 이벤트에서 같은 후보 객체와 취소 여부를 확인했다.
변경 파일: RtcIceCandidateEventApi, RtcIceCandidateApi, WebApis, RtcIceCandidateApiTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 TestRunner IceCandidate 6건 통과, 실패·건너뜀 0건. 최초 시험의 일반 EventTarget 생성이 이 저장소의 구현에서 지원되지 않아 실제 DOM 요소를 대상으로 재실행했다.
미해결 사항: 피어의 세대별 네트워크 후보와 완료 이벤트를 예약하는 경로, 원격 Trickle과 독립 브라우저 검증이 남았다.
다음 작업 번호: P55-03-b4-c3c2b.

=== P55-03-b4-c3c1 공개 ICE 후보 객체 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3c1 완료, P55-03-b4-c3c2 미완료.
완료한 내용: Window에 RTCIceCandidate 생성자와 읽기 전용 속성 및 toJSON을 제공한다. 원문을 보존하며 해석할 수 없는 후보는 파생 속성을 null로 반환한다.
변경 파일: RtcIceCandidateApi, IceCandidate, WebApis, RtcIceCandidateApiTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 TestRunner IceCandidate 필터 5건 통과, 실패·건너뜀 0건. TCP 유형, 미디어 식별자 필수 여부, Web IDL 변환 및 기본 객체 프로토타입 오염과의 분리를 확인했다.
미해결 사항: 로컬 후보 이벤트와 addIceCandidate 및 독립 브라우저의 실제 Trickle 검증이 남았다.
다음 작업 번호: P55-03-b4-c3c2.

=== P55-03-b4-c3b3 공개 TURN 및 릴레이 전용 피어 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3b3 및 P55-03-b4-c3b 완료, P55-03-b4-c3c 미완료.
완료한 내용: 공개 생성자에서 TURN URL, 사용자 이름, 비밀번호와 릴레이 정책을 받는다. 실제 문서의 두 피어에서 잘못된 서버 자격 증명 뒤 대체 릴레이로 데이터 채널을 열고 메시지를 전달했다.
변경 파일: RtcPeerConnectionApi, RtcPeerConnectionApiTest, TurnTestServer, AGENTS.md, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/progress/webrtc.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 TLS·비디오 선택 모듈을 포함한 TestRunner Rtc 시험 61건 통과, 실패·건너뜀 0건. 새 소켓에서의 공개 ICE 재시작과 기존 호스트 주소 비노출, 닫힘 때 인증한 할당 삭제를 확인했다. 첫 시험에서는 시험 서버가 루프백 주소 외에는 응답하지 않아 실패했다. 브라우저가 바인딩한 로컬 인터페이스의 양 끝점으로 응답을 제한해 재실행했다.
미해결 사항: 동시 활성 TURN 할당의 독립 브라우저 전환과 Trickle 상호 운용은 미검증이다.
다음 작업 번호: P55-03-b4-c3c1.

=== P55-03-b4-c3b2 ICE 릴레이 전용 경로 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3b2 완료, P55-03-b4-c3b3 미완료.
완료한 내용: 릴레이 전용 세대는 STUN 수집과 직접 피어 패킷을 제한하고 SDP에서 직접 후보와 릴레이 관련 주소·포트를 생략한다. TURN 할당이 없으면 실패 상태로 닫는다. ICE 재시작에서도 동일 정책을 사용한다.
변경 파일: IceCandidate, IceHostConnection, RtcHostTransport, RtcIceCandidates, RtcTurnGatheringTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK 6u45 javac 및 JRE 6u45의 TLS 포함 TestRunner net.rtc 147건 통과, 실패·건너뜀 0건. 연결 가능한 직접 피어에도 릴레이로 DTLS가 연결됐고, 인증 실패 시 직접 후보나 응답 경로가 나타나지 않으며 포트가 해제됐다. sourcecheck Java 5개 위반 0건.
미해결 사항: 스크립트의 공개 피어 설정과 Trickle 연계가 남았다.
다음 작업 번호: P55-03-b4-c3b3.

=== P55-03-b4-c3b1 설정 TURN 후보 수집 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3b1 완료, P55-03-b4-c3b 미완료.
완료한 내용: 기존 제한된 STUN 수집 작업에서 TURN도 순서대로 시도한다. 인증을 거부하거나 응답하지 않은 끝점은 건너뛰고 첫 성공 할당을 해당 ICE 세대의 SDP에 게시한다.
변경 파일: RtcHostTransport, RtcIceCandidates, TurnServerCredentials, RtcTurnGatheringTest, TurnTestServer, StaticStateAuditTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45로 Maven 정적 상태 시험 1건과 선택 TLS 클래스패스를 포함한 TestRunner net.rtc 회귀 145건 통과, 실패·건너뜀 0건. 로컬 서버 두 개로 잘못된 비밀번호 거부와 다음 서버 할당, 새 세대의 포트·기존 할당 삭제, 대기 중 닫힘의 포트 반환을 확인했다. sourcecheck Java 6개 위반 0건.
미해결 사항: ICE 세대당 TURN 할당 하나를 수집한다. 릴레이 전용 정책과 공개 구성, Trickle이 남았다.
다음 작업 번호: P55-03-b4-c3b2.

=== P55-03-b4-c3a UDP TURN URI (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3a 완료, P55-03-b4-c3b 미완료.
완료한 내용: 비계층 TURN URI의 서버와 전송을 분리하고 기본 포트, 숫자 IPv6, 중복 비교와 미지원 전송 구분을 적용했다. 공개 구성 연계는 수집, 릴레이 전용 경로, JS 구성으로 나눴다.
변경 파일: TurnServer, TurnServerTest, AGENTS.md, docs/progress/webrtc.md, docs/PROGRESS.md.
검증 결과: Maven JDK 8u202 및 컴파일·시험 JDK/JRE 6u45에서 `mvn -B -o -pl browser -am -Dtest.filter=TurnServerTest test` 3건 통과, 실패·건너뜀 0건. sourcecheck Java 2개 위반 0건.
미해결 사항: 공개 구성, 후보 수집, Trickle이 남았다. Windows 설치 프린터 목록에는 이전 검증에서 비표준 크기를 보존하지 못한 Microsoft Print to PDF 외에 PDF 출력 장치가 없다.
다음 작업 번호: P55-03-b4-c3b1.

=== P55-03-b4-c3 공개 TURN 연계 계획 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c3a 준비, P55-03-b4-c3 미완료.
완료한 내용: 선행 P62의 비표준 프린터 장치 조건을 남기고 독립적인 공개 TURN 연계를 URI 해석, 피어 설정·릴레이 수집, Trickle 이벤트의 검증 가능한 단위로 나눴다. P55-03-b4-c2-b2는 두 하위 작업과 검증이 이미 끝났고 기존 진행 기록에도 완료로 적혀 있어 누락된 상위 체크를 맞췄다.
변경 파일: AGENTS.md, docs/PROGRESS.md.
검증 결과: 기존 StunServer, TurnAllocation, IceHostConnection, RtcHostTransport와 공개 RTCPeerConnection 설정·기존 회귀 사례를 읽었다. RFC 7065(2013-11) 원문을 tools/webfetch의 JRE 25로 2026-12-13 조회해 URI 문법과 비계층 해석 요구를 확인했다(HTTP 200, build/p55-rfc7065.txt). 문서 계획만 변경했다.
미해결 사항: TURN 공개 설정·릴레이 전용 정책·Trickle과 P62 비표준 인쇄는 아직 구현 또는 검증이 끝나지 않았다.
다음 작업 번호: P55-03-b4-c3a.

=== P62-05-d1 PDF 사용·제약 문서 (2026-12-13) ===
현재 작업 번호: P62-05-d1 완료, P62-05-d2 및 P62 미완료.
완료한 내용: PDF 선택 모듈·독립 뷰어·데스크톱 설정과 실제 프린터의 비표준 용지 제약을 한국어·영어 사용 문서와 API 계약에 반영했다. 기능 표에 PDF 구현·검증·남은 제약을 추가하고 구조 문서의 미래형 설명을 고쳤다.
변경 파일: README.md, README.ko.md, desktopapp/README.md, docs/API_CONTRACT.md, docs/ARCHITECTURE.md, docs/FEATURE_MATRIX.md, AGENTS.md, docs/PROGRESS.md.
검증 결과: 소스의 PdfViewer·PdfProvider와 시험 클래스 이름, 배포 조립의 Adobe CMap·Unicode·글리프 라이선스 3개 및 THIRD-PARTY-NOTICES의 대응을 확인했다. 앞서 검증한 압축 해제 배포판에도 세 라이선스와 고지가 있다. 문서 변경만 수행했다.
미해결 사항: 비표준 용지의 출력 보존과 최종 문서 대조는 P62-05-c2b2·d2에 남긴다. P62 전체를 완료 처리하지 않는다.
다음 작업 번호: P55-03-b4-c3의 독립 선행 작업 및 장치가 준비되면 P62-05-c2b2.

=== P62-05-c2b1 사용자 정의 인쇄 속성 확인 (2026-12-13) ===
현재 작업 번호: P62-05-c2b1 완료, P62-05-c2b2 및 P62-05-c2 미완료.
완료한 내용: Java 6 공개 MediaSizeName·MediaSize로 180×240pt 사용자 정의 매체를 등록해 실제 PDF 인쇄에 요청하고, 프린터의 속성·스트림 형식 지원을 확인했다.
변경 파일: tools/uicheck의 UiCheck.java·AGENTS.md·README.md, docs/progress/pdf.md, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 도구 빌드 및 새 데스크톱 설정의 표시 PDF 인쇄 성공. Microsoft Print to PDF는 사용자 정의 속성을 미지원으로 보고했고 두 출력 쪽은 모두 595.32×841.92pt A4였다. JRE 스트림 인쇄는 PostScript를 제공했으나 이 프린터는 PostScript 스트림 입력을 지원하지 않았다. 출력과 로그는 build/p62-ui/custom-printed.pdf 및 custom-printer-retry.log. 최초 독립 패널은 PDF 선택 모듈이 꺼져 인쇄 접수에 실패했고 모듈을 활성화한 데스크톱 창으로 재실행했다.
미해결 사항: 다른 장치 또는 다른 공개 API에서 원본의 비표준 쪽 크기를 보존하는 경로를 확인하지 못했다. 현재 장치에서의 실패를 전체 프린터의 불가능으로 일반화하지 않는다. P62-05-c2b2, P62-05-c2와 P62-05는 미완료다.
다음 작업 번호: P62-05-c2b2의 장치 조건을 기록하고 독립적인 P62-05-d 및 P55-03-b4-c3을 진행한다.

=== P62-05-a PDF·비디오 포함 전체 모듈 회귀 (2026-12-13) ===
현재 작업 번호: P62-05-a 완료, P62-05-c2b 및 P62-05-d 미완료.
완료한 내용: 닫힌 창 참조 정리 이후 PDF·비디오 선택 모듈을 포함해 Maven 전체 verify를 다시 실행했다.
변경 파일: AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK 8u202 Maven에서 `mvn -B -o -Pdesktop-video,desktop-pdf verify`, 제품 컴파일과 시험은 JDK/JRE 6u45, TLS 시험 서버는 SWP_TLS_SERVER_JAVA_HOME=Zulu 25. 엔진 892건, TLS 138건, 브라우저 4520건, 비디오 83건, PDF 443건, 데스크톱 76건 통과, 실패 0건. 브라우저는 30건(선택 TLS·비디오 모듈이 해당 모듈의 시험 클래스패스에 없음, 전체 Opus 벡터 부재, headless 전용 사례), 비디오는 2건(선택 TLS 모듈 부재)을 건너뛰었다. JRE 6 데스크톱 JAR smoke 성공. 전체 로그 build/p62-full-reactor-retry.log.
미해결 사항: 비표준 PDF 용지의 실제 프린터 출력과 PDF 최종 문서 대조가 남는다. 건너뛴 시험은 각각 조건이 충족된 별도 환경에서 확인해야 한다.
다음 작업 번호: P62-05-c2b 및 P62-05-d.

=== P62-05-a1 닫힌 창의 페이지 참조 정리 (2026-12-13) ===
현재 작업 번호: P62-05-a1 완료, P62-05-a 미완료.
완료한 내용: 닫힌 창이 보관되더라도 탭 목록·Swing 자식·현재 탭·인쇄 미리보기가 페이지를 보유하지 않도록 연결을 끊었다. 창을 계속 보관한 채 페이지가 수거되는 검사와 폐기·컴포넌트 분리 검사를 추가했다.
변경 파일: BrowserWindow, BrowserTabsTest, BrowserAppTest, WindowLifecycleTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: 최초 PDF·비디오 포함 전체 회귀는 엔진 892건, TLS 133건, 브라우저 4520건, 비디오 83건, PDF 443건 통과 후 데스크톱의 닫힌 페이지 수거 1건이 실패했다(12개 중 2개 잔존). 수정 후 JRE 6 창 수명 검사 2건이 통과했다. 데스크톱 회귀 첫 재실행은 닫힌 창의 옛 탭 조회에 의존하던 시험 1건이 실패했으며 이를 조정했다. JDK 8 Maven, JDK/JRE 6 제품 및 SWP_TLS_SERVER_JAVA_HOME=JDK 25로 `mvn -B -o -Pdesktop-video,desktop-pdf -pl desktopapp -am -Dtest.filter=desktopapp verify` 재실행 시 76건 통과·실패와 건너뜀 0건, JRE 6 실행 JAR smoke 성공. sourcecheck 변경 파일 6개 위반 0건.
미해결 사항: 닫힌 창의 참조 해제로 관찰한 보유 경로는 제거했지만 최초 전체 회귀의 잔존 원인 전체를 단정할 수 없다. 수정 후 모든 모듈의 전체 회귀를 다시 실행해야 한다. PDF의 비표준 프린터 용지 보존도 미해결이다.
다음 작업 번호: P62-05-a 전체 재검증 및 P62-05-c2b.

=== P62-05-c2a PDF 프린터 용지 크기 비교 (2026-12-13) ===
현재 작업 번호: P62-05-c2a 완료, P62-05-c2b 미완료.
완료한 내용: uicheck에 Letter·A4 혼합 시험 PDF와 PDF 프린터 용지 진단을 추가했다. 같은 JRE 6 Microsoft Print to PDF에서 표준 두 용지는 각각 유지되며 두 쪽의 내용도 출력된다.
변경 파일: tools/uicheck/src/uicheck/UiCheck.java, tools/uicheck/AGENTS.md, tools/uicheck/README.md, docs/progress/pdf.md, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45 도구 빌드·실행 성공. 입력 Letter 612×792pt, A4 595×842pt는 출력에서 각각 612×792pt, 595.32×841.92pt였다. 프린터가 공개한 10개 용지에 앞서 사용한 비표준 크기는 없지만 validatePage는 원래 크기를 그대로 반환했다. 출력 PNG 두 쪽을 직접 확인했다.
미해결 사항: 비표준 크기는 실제 드라이버에서 A4로 대체된다. 공개 Java 6 API나 다른 PDF 인쇄 서비스에서 해결 가능한지 P62-05-c2b로 남긴다. 전체 Maven 회귀는 진행 중이다.
다음 작업 번호: P62-05-c2b 및 P62-05-a 결과 확인.

=== P62-05-b/c1 실제 PDF 창과 프린터 중간 확인 (2026-12-13) ===
현재 작업 번호: P62-05-b와 P62-05-c1 완료. P62-05-c2 미완료.
완료한 내용: Java 6 `tools/uicheck`에 두 쪽 PDF 시험 자료 생성과 PDF 이름의 서비스에만 표시 문서를 출력하는 단계를 추가했다. 실제 데스크톱 창의 첫 쪽·실제 마우스 다음 쪽·설정 끄기 및 Microsoft Print to PDF 출력의 두 쪽 내용을 확인했다. 기존 대상 덮어쓰기 거부도 확인했다.
변경 파일: tools/uicheck/src/uicheck/UiCheck.java, tools/uicheck/AGENTS.md, tools/uicheck/README.md, docs/progress/pdf.md, AGENTS.md, docs/PROGRESS.md.
검증 결과: JRE 6u45 도구 빌드·실행 및 스크린샷 확인 성공. 원본 240×180pt와 360×240pt는 실제 PDF 프린터에서 각각 내용 크기는 유지했으나 용지는 모두 595.32×841.92pt(A4)로 나왔다. JRE 25에서도 같았다. 기존 가짜 프린터 검증은 이 차이를 잡지 못했다. 세부 결과와 캡처 위치는 docs/progress/pdf.md 참조.
미해결 사항: P62-05-c2에서 실제 프린터의 원본 용지 크기 보존을 조사·수정해야 한다. PDF·비디오 포함 전체 Maven 회귀는 별도로 진행 중이다.
다음 작업 번호: P62-05-c2 및 P62-05-a 결과 확인.

=== P62-04-c PDF 포함 데스크톱 배포판 (2026-12-13) ===
현재 작업 번호: P62-04-c 및 P62-04 완료.
완료한 내용: Windows·POSIX 배포 스크립트에서 PDF와 비디오 프로필을 함께 켜고 Adobe CMap·Unicode·글리프 자료의 고지를 압축에 넣었다. 배포 안내와 설정 설명을 갱신했다.
변경 파일: desktopapp 배포 스크립트·조립 서술자·사용 안내·제3자 고지, desktopapp/AGENTS.md, docs/progress/dist.md, docs/progress/desktopapp.md, AGENTS.md, docs/PROGRESS.md.
검증 결과: `desktopapp/dist.bat -o -Dtest.filter=desktopapp`에서 JRE 6 데스크톱 회귀 73건 통과·2건 건너뜀과 앱 smoke 성공. ZIP·tar.gz의 JAR SHA-256, 두 공급자, 라이선스 3개와 tar의 0755를 확인하고 두 압축에서 JRE 6 런처 smoke 성공. Git for Windows에서 `desktopapp/dist.sh -o -DskipTests`로 재생성한 압축도 검사했다. sourcecheck 원본·압축 해제본 9개 위반 0건.
미해결 사항: Linux 커널/JRE에서 배포판을 실행하지 못했다. P62-05의 PDF 전체 회귀, 실제 창 및 PDF 프린터 검증과 문서·라이선스 최종 검토가 남아 있다.
다음 작업 번호: P62-05.

=== P62-04-b 데스크톱 PDF 표시 설정 (2026-12-13) ===
현재 작업 번호: P62-04-b 완료.
완료한 내용: `content.pdfViewing` 기본 true와 콘텐츠 설정 체크 상자를 추가했다. 모듈이 없으면 상자를 비활성화하고, 모듈이 있으면 기존·새 탭과 팝업에 설정을 적용한다. 설정 취소와 저장·재시작을 확인했다.
변경 파일: 데스크톱 Settings, SettingsDialog, BrowserTab, SettingsStoreTest, SettingsTest, PopupsTest, API 계약·계획·진행 문서.
검증 결과: 기본 빌드와 `-Pdesktop-pdf`에서 각각 JDK/JRE 6u45 데스크톱 회귀 73건 통과, 실패 0건, 독립 TLS 서버 미설정으로 2건 건너뜀. 양쪽 JAR smoke 성공. 추가 JRE 6 집중 시험에서 PDF 공급자 부재·존재를 명시적으로 각각 확인했다. sourcecheck Java 파일 6개 위반 0건.
미해결 사항: 두 선택 모듈을 포함한 배포판과 PDF 자료 고지를 검증해야 한다.
다음 작업 번호: P62-04-c.

=== P62-04-a 데스크톱 선택 PDF 실행 JAR (2026-12-13) ===
현재 작업 번호: P62-04-a 완료.
완료한 내용: `desktop-pdf` 프로필과 실행 JAR 조립에 PDF 런타임 모듈을 연결했다. 프로필은 JAR 이름을 바꾸지 않으며 비디오 프로필과 결합할 수 있다.
변경 파일: desktopapp/pom.xml, desktopapp/src/assembly/app.xml, desktopapp/AGENTS.md, docs/progress/desktopapp.md, AGENTS.md, docs/PROGRESS.md.
검증 결과: Maven JDK 8u202, 제품 컴파일 JDK 6u45에서 기본 및 `-Pdesktop-pdf`의 `-pl desktopapp -am -Dmaven.test.skip=true package` 성공. 기본 JAR에 PDF 클래스가 없고 선택 JAR에 공급자·CMap 자료와 라이선스 3개가 있음을 확인했다. 두 JAR 모두 JRE 6u45 `--smoke` 성공. 시험은 위 명령에서 의도적으로 생략했다.
미해결 사항: 설정과 탭·팝업 적용 및 비디오를 함께 넣은 배포판 검증이 남아 있다.
다음 작업 번호: P62-04-b.

=== P62-03-c2b2b2c/d 프레임 PDF 메뉴와 링크 (2026-12-13) ===
현재 작업 번호: P62-03-c2b2b2c/d, P62-03-c 및 P62-03 완료.
완료한 내용: iframe PDF의 우클릭 메뉴에 다운로드·인쇄가 표시되고 원본이 저장되며, 프레임 교체 뒤 오래된 다운로드 명령은 무시되는 것을 확인했다. 내부 PDF 목적지와 외부 링크는 해당 프레임에서만 동작한다. 프레임 제거 시 새 PDF 원본 해제, 팝업 강제 새로고침과 자체 이력 보존도 확인했다.
변경 파일: PdfBrowserIntegrationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK 6u45 javac 및 JRE 6u45 TestRunner의 PdfBrowserIntegrationTest 17건 통과, 실패 0건. sourcecheck 변경 파일 2개 위반 0건. 팝업의 초기 이력은 한 건일 수 있으므로 새로고침 전후를 비교했다.
미해결 사항: PDF 모듈을 데스크톱 설정과 배포판에 연결하고 전체 회귀·실제 창과 PDF 프린터 검증을 진행한다. 편집기의 CSS 변환 및 iframe 상위 요소의 추가 클리핑은 아직 검증하지 않았다.
다음 작업 번호: P62-04.

=== P62-03-c2b2b2b 프레임 첨부 응답의 샌드박스 정책 (2026-12-13) ===
현재 작업 번호: P62-03-c2b2b2b 완료.
완료한 내용: 프레임이 첨부 응답을 받았을 때 샌드박스 다운로드 허용 여부를 확인한다. 거부·취소된 응답이 보관한 원본은 해제한다. 허용 시 다운로드 원본 바이트와 기존 PDF 프레임·부모 이력 보존을 검증했다.
변경 파일: FrameContext, PdfBrowserIntegrationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 `mvn -B -o -pl pdf -am -Dtest.filter=PdfBrowserIntegrationTest test` 15건 통과. JRE 6에서 FrameSandboxTest 7건, DownloadIntegrationTest 및 LinkDownloadIntegrationTest 12건 통과. sourcecheck 변경 Java·계획 3개 위반 0건. 다운로드 회귀를 처음 강제 headless로 잘못 실행해 실패했으며, 실제 화면 환경으로 다시 실행해 통과했다.
미해결 사항: 프레임 PDF 컨텍스트 메뉴의 다운로드·인쇄 및 오래된 메뉴 방어를 별도로 검증한다.
다음 작업 번호: P62-03-c2b2b2c.

=== P62-03-c2b2b2a 프레임 PDF 도구 모음 다운로드 정책 (2026-12-13) ===
현재 작업 번호: P62-03-c2b2b2a 완료.
완료한 내용: sandbox의 `allow-downloads` 유무에 따라 PDF 도구 모음의 다운로드 허용·차단을 실제 Swing 클릭으로 확인했다. 허용 시 URL 응답이 바뀐 뒤에도 표시한 PDF 원본이 저장되며 부모 URL·원문·이력이 유지된다.
변경 파일: PdfBrowserIntegrationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK 6u45 javac 및 JRE 6u45 TestRunner의 PdfBrowserIntegrationTest 14건 통과, 실패 0건. sourcecheck 변경 파일 2개 위반 0건. 문서 큐와 EDT 배리어로 차단 사례의 클릭 처리를 확인했다.
미해결 사항: iframe의 첨부 PDF 응답을 샌드박스 허용·거부 조건으로 확인하고 필요하면 수정해야 한다.
다음 작업 번호: P62-03-c2b2b2b.

=== P62-03-c2b2b1 프레임 PDF 원본 해제 (2026-12-13) ===
현재 작업 번호: P62-03-c2b2b1 완료.
완료한 내용: 1 MiB 넘는 유효 PDF를 iframe에서 표시하고 다른 PDF로 교체했다. 새 PDF의 화소와 이전 원본의 해제, 임시 스풀 삭제 및 PDF 핸들 종료, 부모 URL·원문·이력 보존을 확인했다.
변경 파일: PdfBrowserIntegrationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK 6u45 javac 및 JRE 6u45 TestRunner의 PdfBrowserIntegrationTest 13건 통과, 실패 0건. sourcecheck 변경 파일 2개 위반 0건.
미해결 사항: iframe의 첨부 응답과 샌드박스 다운로드 정책은 미검증이다. P62-03-c2b2b는 미완료다.
다음 작업 번호: P62-03-c2b2b2.

=== P62-03-c2b2a 프레임 PDF 편집기 연결 (2026-12-13) ===
현재 작업 번호: P62-03-c2b2a 완료.
완료한 내용: 프레임의 렌더링에서 편집 컨트롤을 찾고 최상위 문서로 좌표를 변환한다. 프레임마다 뷰포트를 교차해 Swing 편집기를 자르고 스크롤 시 재배치하며 문서 폐기 때 해당 편집기를 닫는다. PDF 레이블 입력과 두 단계 프레임 위치, 경계 클리핑, 일반 프레임 입력의 스크롤, 프레임 제거를 검증했다.
변경 파일: FrameEditorPlacement, ControlEditor, ControlOverlays, EditSpec, PageFormHost, PageView, PdfBrowserIntegrationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45에서 `mvn -B -o -pl pdf -am -Dtest.filter=PdfBrowserIntegrationTest test` 12건 통과. JRE 6 직접 실행에서 FormControlIntegrationTest 16건과 FrameInputTest 8건 통과. sourcecheck Java 파일 7개 위반 0건.
미해결 사항: 프레임 교체·제거 시 PDF 원본 해제와 다운로드·응답 정책은 P62-03-c2b2b에서 확인한다. 편집기의 CSS 변환 및 iframe 상위 요소의 추가 클리핑은 이번 검증 범위에 포함하지 않았다.
다음 작업 번호: P62-03-c2b2b.

=== P62-03-c2b2a 프레임 PDF 편집 입력 결함 확인 (2026-12-13) ===
현재 작업 번호: P62-03-c2b2a 진행 중, 미완료.
완료한 내용: iframe의 실제 렌더링 배치에서 쪽 번호 입력란의 좌표를 찾아 Swing 클릭과 레이블 입력을 시도하는 회귀 사례를 추가했다.
변경 파일: PdfBrowserIntegrationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK/JRE 6u45의 `mvn -B -o -pl pdf -am -Dtest.filter=PdfBrowserIntegrationTest test`는 기존 7건 통과, 신규 입력 시험 1건 실패. 프레임 배치에서 직접 얻은 좌표로 다시 실행한 JRE 6 시험도 동일하게 편집기가 열리지 않아 실패했다. sourcecheck 변경 파일 2개 위반 0건.
미해결 사항: `PageFormHost.openEditor`가 `PageView.getRenderedPage()`의 최상위 렌더링에서 프레임 컨트롤을 조회하므로 프레임의 상자를 찾지 못하는 경로를 확인했다. 중첩 프레임의 좌표 변환·스크롤·클리핑과 문서 교체 시 오버레이 정리를 포함해 수정하고 실패 시험을 통과시켜야 한다. P62-03-c2b2a와 P62-03은 미완료다.
다음 작업 번호: P62-03-c2b2a.

=== P62-03-c2b1 프레임 PDF 조작과 강제 새로고침 (2026-12-13) ===
현재 작업 번호: P62-03-c2b1 완료.
완료한 내용: iframe PDF의 다음 쪽을 실제 Swing 클릭으로 선택해 파란 쪽을 확인하고, 부모 강제 새로고침이 PDF 응답을 다시 요청하여 첫 쪽으로 돌아가는지 확인했다. 부모 주소와 이력은 유지된다.
변경 파일: PdfBrowserIntegrationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: Maven JDK 8u202, 컴파일·시험 JDK/JRE 6u45에서 `mvn -B -o -pl pdf -am -Dtest.filter=PdfBrowserIntegrationTest test`: 7건 통과, 실패 0건. sourcecheck 변경 파일 2개 위반 0건.
미해결 사항: 프레임 교체·제거 후 원본 수명, 편집 입력과 다운로드·응답 정책은 미검증이다. P62-03 전체는 미완료다.
다음 작업 번호: P62-03-c2b2.

=== P62-03-c2a 팝업 PDF 표시와 수명 (2026-12-13) ===
현재 작업 번호: P62-03-c2a 완료.
완료한 내용: 부모의 실제 클릭으로 팝업을 열어 PDF 공급자 상속과 HTTP PDF 표시·다음 쪽 클릭을 확인했다. 팝업 폐기 후 부모 URL·원문·이력도 확인했다.
변경 파일: PdfBrowserIntegrationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: Maven JDK 8u202, 컴파일·시험 JDK/JRE 6u45에서 `mvn -B -o -pl pdf -am -Dtest.filter=PdfBrowserIntegrationTest test`: 6건 통과, 실패 0건. sourcecheck 변경 파일 2개 위반 0건.
미해결 사항: 프레임 교체·제거 후 원본 수명, 입력·다운로드 정책 및 새로고침은 미검증이다. P62-03 전체는 미완료다.
다음 작업 번호: P62-03-c2b.

=== P62-03-c1 독립 PDF 프레임 표시 (2026-12-13) ===
현재 작업 번호: P62-03-c1 완료.
완료한 내용: HTTP로 받은 서로 다른 PDF 두 개를 iframe에 동시에 표시하고 실제 Swing 페인트의 빨강·파랑 화소, 부모 URL·원문·이력과 부모의 빈 페이지 이동을 확인했다.
변경 파일: PdfBrowserIntegrationTest, AGENTS.md, docs/PROGRESS.md.
검증 결과: Maven은 JDK 8u202, 컴파일 및 시험은 JDK/JRE 6u45로 `mvn -B -o -pl pdf -am -Dtest.filter=PdfBrowserIntegrationTest test` 실행: 5건 통과, 실패 0건. sourcecheck 변경 파일 2개 위반 0건.
미해결 사항: 프레임 교체·제거 후 원본 수명과 프레임 내 입력·다운로드 정책, 새로고침, 팝업 통합은 아직 검증하지 않았다. P62-03 전체는 미완료다.
다음 작업 번호: P62-03-c2.

=== P62-03-b2 브라우저 PDF 원본 저장과 인쇄 (2026-12-13) ===
현재 작업 번호: P62-03-b2 및 P62-03-b 완료. 사용자 요청으로 이 작업 단위에서 일시 중지.
완료한 내용: PDF 도구 모음과 컨텍스트 메뉴에 다운로드와 인쇄를 연결했다. 다운로드는 현재 응답을 공통 전송기로 넘기며, 호스트 PDF 인쇄 API는 원래 매체 크기와 인쇄 영역을 보존한다.
변경 파일: PDF 프레젠테이션과 브라우저 인쇄 API, PDF 컨텍스트 메뉴, 다운로드 응답·전송기, PDF 통합 시험, 계약·진행 문서.
검증 결과: JRE 6u45에서 PDF 회귀 430건, 기존 브라우저 다운로드 회귀 12건, PDF 탐색 2건 통과. Swing 우클릭 메뉴, URL 변경 뒤 원본 바이트 동일성, 가짜 인쇄 서비스 및 폐기 뒤 접수 작업 완료를 확인했다. sourcecheck 3476개 파일 위반 0건.
미해결 사항: iframe·팝업의 독립 보기, 배포 설정과 실제 PDF 프린터의 통합 검증이 필요하다.
다음 작업 번호: P62-03-c.

=== P62-03-b1 브라우저 PDF 표시와 입력 (2026-12-13) ===
현재 작업 번호: P62-03-b1 완료.
완료한 내용: PDF 작업 큐에서 원본을 열고 생성 문서의 캔버스에 그린다. 일반 HTML 입력칸에서 쪽 레이블과 암호를 받고 이동·확대와 PDF 링크 주석을 처리한다. JavaScript 설정과 별개로 작동한다.
변경 파일: PdfPagePresentation, PdfGeneratedDocument, PagePresentation, PageResources, HtmlPageDocument, ParsingPageLoader, PageInput, PageView 및 브라우저 PDF 통합 시험.
검증 결과: JRE 6u45에서 PDF 회귀 428건 통과. Swing 입력으로 레이블·암호, 쪽·배율, 링크 이벤트와 이동을 확인하고 빨강·파랑의 실제 패널 화소를 대조했다.
미해결 사항: PDF 원본 저장과 PDF 인쇄의 컨트롤·메뉴 연결, 프레임·팝업 통합 및 배포 검증이 필요하다.
다음 작업 번호: P62-03-b2.

=== P62-03-a2 브라우저 PDF 탐색 응답 (2026-12-13) ===
현재 작업 번호: P62-03-a2 및 P62-03-a 완료.
완료한 내용: 공급자가 활성화된 탐색에서 PDF MIME 및 서명을 판정하고 원본 응답을 보관한다. 인라인 PDF용 HTML을 생성하며 첨부 응답과 모듈 비활성 응답에는 다운로드 규칙을 적용한다.
변경 파일: ContentClassifier, NetworkPageLoader, ParsingPageLoader, BrowserSession, PageRequestContext, StandaloneMedia, MediaResponseBody, PdfGeneratedDocument, PdfNavigationLoadTest, 계획·진행 문서.
검증 결과: JRE 6u45에서 PDF 탐색 시험 2건, 기존 콘텐츠 분류 7건, PDF 회귀 426건 통과. 루프백에서 캐시 재사용, 원본 바이트, 임시 파일 삭제, PDF 다운로드 응답을 확인했다.
미해결 사항: 생성 문서의 대체 영역과 도구 모음을 PDF 화면 및 입력에 연결해야 한다.
다음 작업 번호: P62-03-b1.

=== P62-03-a1 브라우저 선택 PDF 공급자 (2026-12-13) ===
현재 작업 번호: P62-03-a1 완료.
완료한 내용: 브라우저 소유 PdfProvider 인터페이스 및 SwingWebPanel의 활성화 메서드를 만들었다. 선택 JAR의 공급자가 원 응답에서 문서를 열고 암호·쪽·링크·인쇄 어댑터를 제공하며 팝업은 설정을 상속한다.
변경 파일: PdfProvider, SwingPdfProvider, SwingWebPanel, PageView, 공급자 시험과 계약·진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 426건 통과, sourcecheck 461개 파일 위반 0건. PDF JAR 없이 실행한 브라우저는 미설치 활성화를 거부했다. 공급자는 닫힐 때 브라우저의 스풀 파일 소유권을 유지한다.
미해결 사항: 탐색 응답에서 PDF를 보관하고 생성 문서를 확정한 뒤 화면과 입력 경로에 연결해야 한다.
다음 작업 번호: P62-03-a2.

=== P62-02-c2 PDF 뷰어 링크와 텍스트 검색 (2026-12-13) ===
현재 작업 번호: P62-02-c2, P62-02-c 및 P62-02 완료.
완료한 내용: 표시 위치를 PDF 좌표로 바꾸어 링크 주석을 해석한다. 내부 목적지는 쪽·확대·위치를 적용하고 외부 URI는 Swing 이벤트로 전달한다. 우클릭 메뉴와 키보드로 저장·인쇄·검색·복사를 호출할 수 있다.
변경 파일: PdfViewer, PdfViewerCanvas, PdfPageRenderer, PdfAnnotations와 뷰어 상호작용 시험, 계약·진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 423건 통과, sourcecheck 456개 파일 위반 0건. 실제 Swing 마우스 이벤트의 내부·외부 맵 링크와 검색 반복·클립보드 전달을 확인했다.
미해결 사항: 표시할 콘텐츠 경계의 맞춤은 CropBox 기준이다. 브라우저의 선택 PDF 공급자와 생성 문서 연결, 실제 PDF 프린터 검증이 남아 있다.
다음 작업 번호: P62-03-a.

=== P62-02-c1 PDF 보존 저장과 원본 용지 인쇄 (2026-12-13) ===
현재 작업 번호: P62-02-c1 완료.
완료한 내용: 공용 안전 파일 교체로 PDF 원본 바이트를 저장하고 문서의 매체·크롭·회전·인쇄 주석을 적용하는 Pageable을 연결했다. 시작한 출력 작업이 원본을 보유해 뷰어 교체·폐기 후에도 끝난다.
변경 파일: SafeFiles, PdfViewer, PdfViewerSource, PdfViewerDocument, PdfPrintBook, PdfPageRenderer, 출력 시험과 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 421건 통과, sourcecheck 456개 파일 위반 0건. 기존 파일 교체 뒤 바이트 동일성 및 가짜 인쇄 서비스의 용지 치수·크롭·쪽 화소를 확인했다.
미해결 사항: 실제 PDF 프린터 확인과 PDF 링크·찾기 작업이 남아 있다.
다음 작업 번호: P62-02-c2.

=== P62-02-b PDF 연속 페이지와 확대 (2026-12-13) ===
현재 작업 번호: P62-02-b 완료.
완료한 내용: 스크롤 가능한 연속 쪽 캔버스에서 가시 이미지를 백그라운드로 그리고 메모리 한도의 최근 사용 캐시에 보관한다. 쪽 번호·레이블 입력, 이전·다음, 확대·맞춤과 키보드를 연결했다.
변경 파일: PdfViewer, PdfViewerCanvas, PdfPageRenderer, 뷰어 시험, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 419건 통과, sourcecheck 452개 파일 위반 0건. Swing 에디터의 레이블 입력, 스크롤과 선택, 배율 조절, 가시 화소와 키보드 연결을 확인했다.
미해결 사항: 저장·인쇄와 PDF 링크·텍스트 인터랙션이 남아 있다.
다음 작업 번호: P62-02-c1.

=== P62-02-a 독립 PDF 뷰어 원본 수명 (2026-12-13) ===
현재 작업 번호: P62-02-a 완료.
완료한 내용: PdfViewer의 URL·File·바이트 입력, 원격 응답 저장, 비동기 열기, 암호 입력과 재시도, 폐기를 구현했다. 새 원본을 선택하면 앞 작업을 취소하고 뒤늦은 결과를 폐기한다.
변경 파일: PdfViewer, PdfViewerSource, PdfPageRenderer, PdfViewerSourceTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 417건 통과, sourcecheck 450개 파일 위반 0건. 바이트 입력 복사, 파일 보존, URL 재요청 없는 암호 재시도, 읽기 도중 원본 교체 및 EDT 통지를 확인했다.
미해결 사항: 독립 뷰어의 가시 쪽 렌더링, 스크롤과 도구 모음을 연결해야 한다.
다음 작업 번호: P62-02-b.

=== P62-01 PDF 뷰어 공개 계약 (2026-12-13) ===
현재 작업 번호: P62-01 완료.
완료한 내용: 독립 PdfViewer의 입력·조회·탐색·확대·저장·인쇄와 수명 계약, 선택 PDF 공급자 및 생성 문서 표시 규칙을 정했다.
변경 파일: AGENTS.md, docs/API_CONTRACT.md, docs/PROGRESS.md.
검증 결과: P62 요구와 기존 P58 미디어·다운로드·선택 모듈 계약을 대조했다.
미해결 사항: 위젯과 브라우저 공급자 구현 및 JRE 6 검증이 남아 있다.
다음 작업 번호: P62-02-a.

=== P61-08-b2 PDF 엔진 전체 회귀 검증 (2026-12-13) ===
현재 작업 번호: P61-08-b2, P61-08-b, P61-08 및 P61 완료.
완료한 내용: PDF 주석 구현까지 포함한 고정 소스 305ab6f4에서 전체 모듈을 빌드·시험했다. PDF JAR의 렌더러·주석·CMap 고지와 도구 클래스 제외를 확인했다.
변경 파일: AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 Maven 8개 모듈 모두 통과. 엔진 892, TLS 133, 브라우저 4,518, 비디오 83, PDF 411, 데스크톱 72건으로 합계 6,109건 통과, 실패 0건, 건너뜀 39건. 이후 혼합 문서 시험을 포함한 PDF 단독은 414건 통과했다. 기록은 build/p61-pdf/p61-final-full-reactor.log다.
미해결 사항: P61 문서에 기록한 형식·표시 제약이 남아 있으며, 선택 PDF 뷰어와 브라우저 표시는 P62에서 구현한다.
다음 작업 번호: P62-01.

=== P61-08-b1 PDF 20쪽 혼합 렌더링 검증 (2026-12-13) ===
현재 작업 번호: P61-08-b1 완료.
완료한 내용: 글꼴·경로·RGB 이미지·그룹·주석을 넣은 혼합 20쪽 문서와 400만 화소 표본을 검증한다. 활성 그리기 중 취소와 한도를 넘는 래스터를 시험하고, JRE 6의 가변 힙 한도 안에서 출력 400만 화소를 허용했다.
변경 파일: PdfRenderCorpusTest, PdfPageRenderer, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 414건 통과, sourcecheck 454개 파일 위반 0건. 72 DPI 20쪽의 첫 표시 761.14ms, 후속 최대 6.81ms였다. 144 DPI Poppler 비교의 두 쪽에서 성분 오차 2를 넘긴 281화소는 각각 이미지와 그룹의 경계였다.
미해결 사항: PDF 기능 구현 커밋을 기준으로 Maven 전체 검증을 진행 중이다.
다음 작업 번호: P61-08-b2.

=== P61-08-a PDF 화소 비교와 성능 측정 도구 (2026-12-13) ===
현재 작업 번호: P61-08-a 완료.
완료한 내용: Java 6의 pdfcheck로 쪽 PNG 출력, 참조 PNG 성분 비교 및 연속 쪽 측정을 실행한다. Windows 배치와 sh 스크립트, 도구 사용 문서를 추가했다.
변경 파일: tools/pdfcheck, PdfPageRenderer, AGENTS.md, 구조 및 진행 문서.
검증 결과: JRE 6u45 64 MiB에서 432 DPI 79,200화소 재출력이 동일했다. 허용치 초과와 PNG 아닌 입력의 종료 코드 1과 2를 확인했다. Windows 배치와 Git Bash를 검증했고 PDF 회귀 411건, sourcecheck 453개 파일 위반 0건을 확인했다.
미해결 사항: 혼합 20쪽, 최대 래스터, 취소 및 전체 모듈 검증을 P61-08-b에서 기록한다.
다음 작업 번호: P61-08-b.

=== P61-07-d2b2 PDF 기본 위젯과 링크 외형 (2026-12-13) ===
현재 작업 번호: P61-07-d2b2, P61-07-d2b, P61-07-d2, P61-07-d 및 P61-07 완료.
완료한 내용: 저장 외형이 없으면 링크의 단순 테두리와 읽기 전용 위젯의 현재 값을 그린다. DA의 글꼴 크기와 장치 색, 정렬·줄바꿈, 위젯 배경 및 버튼 상태를 적용한다.
변경 파일: PdfAnnotationFallback, PdfFormField, PdfGraphics, PdfPageRenderer, PdfAnnotationFallbackTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 411건 통과, sourcecheck 446개 파일 위반 0건. 텍스트 정렬·여러 줄, 선택 표시 이름, 체크 상태, 배경·점선·밑줄과 저장 외형 우선을 확인했다.
미해결 사항: 대체 외형은 논리 글꼴과 기본 모양을 사용한다. 상호작용용 R·D 외형, 양식 편집 및 제출은 지원 범위에서 제외했다.
다음 작업 번호: P61-08-a.

=== P61-07-d2b1 PDF 위젯 필드 값 (2026-12-13) ===
현재 작업 번호: P61-07-d2b1 완료.
완료한 내용: 위젯과 상위 필드에서 적용할 값, 자료형, 표시 옵션과 정렬을 해석한다. 선택 값은 전송 문자열에서 실제 표시 문자열로 바꾸고, AS가 없으면 저장 외형을 고를 때 상속한 버튼 값을 확인한다.
변경 파일: PdfFormField, PdfAnnotations, PdfFormFieldTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 410건 통과, sourcecheck 444개 파일 위반 0건. 두 단계 상속, 위젯 속성 우선, 선택 표시 이름, AS 우선과 상위 필드 순환을 확인했다.
미해결 사항: AP 없는 필드를 실제 화면에 그리는 대체 외형과 링크 테두리가 남아 있다.
다음 작업 번호: P61-07-d2b2.

=== P61-07-d2a PDF 주석 외형 합성 (2026-12-13) ===
현재 작업 번호: P61-07-d2a 완료.
완료한 내용: N과 AS로 보통 외형을 선택한다. Matrix로 변환한 BBox를 Rect에 맞추고 완성된 쪽과 앞 주석을 배경으로 합성한다. 고정 화면 배율·방향과 보기·인쇄 규칙을 적용한다.
변경 파일: PdfAnnotations, PdfGraphics, PdfPageRenderer, PdfTransparencyGroup, PdfAnnotationAppearanceTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 408건 통과, sourcecheck 442개 파일 위반 0건. 432 DPI Poppler와 비교한 정상 평탄색 6곳의 최대 성분 차이는 1이었다. 형식 오류가 있는 외형의 부분 칠은 제품에서 제외했다.
미해결 사항: AP 없는 위젯과 링크에 기본 외형을 표시해야 한다. 현재 그리는 저장 외형은 N 상태다.
다음 작업 번호: P61-07-d2b1.

=== P61-07-d1 PDF 링크 주석 영역 (2026-12-13) ===
현재 작업 번호: P61-07-d1 완료.
완료한 내용: Annots를 붙이는 순서로 읽어 유효한 사변형이나 Rect에서 활성 링크를 찾는다. 표시·인쇄·선택 콘텐츠·읽기 전용 조건 및 확대와 회전 보정을 적용한다.
변경 파일: PdfAnnotations, PdfOutline의 보관량 계산, PdfAnnotationsTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 406건 통과, sourcecheck 441개 파일 위반 0건. 사변형의 행·반시계 순서, 겹침, 범위 밖 사변형, 보정 위치, 가시성·한도를 확인했다.
미해결 사항: 저장한 AP를 그리는 경로와 AP 없는 위젯의 값 표시가 필요하다.
다음 작업 번호: P61-07-d2a.

=== P61-07-c PDF 문서 개요 (2026-12-13) ===
현재 작업 번호: P61-07-c 완료.
완료한 내용: First·Last·Prev·Next와 Parent 연결을 따라 책갈피의 계층을 구성한다. 제목, 번호가 없는 이동, 초기 펼침, 색과 꼴을 해석한다. 형식 오류가 있는 목적지의 제목은 유지한다.
변경 파일: PdfCatalog, PdfOutline, PdfOutlineTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 404건 통과, sourcecheck 439개 파일 위반 0건. 유니코드·중첩·URI·내부 목적지와 순환·참조 세대·깊이 오류를 확인했다.
미해결 사항: 개요 항목의 Swing 표시와 이동은 P62에서 연결한다.
다음 작업 번호: P61-07-d1.

=== P61-07-b PDF 이동 목적지 (2026-12-13) ===
현재 작업 번호: P61-07-b 완료.
완료한 내용: 명시 목적지의 쪽 참조와 여덟 보기 양식을 해석한다. 이름 객체는 기존 Dests 사전, 바이트 문자열은 Names/Dests 트리에서 확인한다. GoTo 및 URI의 이동 대상과 클릭 좌표 플래그를 읽는다.
변경 파일: PdfCatalog, PdfNavigation, PdfNavigationTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 402건 통과, sourcecheck 437개 파일 위반 0건. 쪽 순서·참조 세대, XYZ 유지값, FitR 경계, 이름 키의 바이트, 문서 기준 URI와 쿼리 전용 주소를 확인했다.
미해결 사항: 좌표 배치와 URL 이동은 뷰어에서 연결한다. 지원 범위는 현재 문서 GoTo와 URI 대상이다.
다음 작업 번호: P61-07-c.

=== P61-07-a PDF 페이지 레이블 (2026-12-13) ===
현재 작업 번호: P61-07-a 완료.
완료한 내용: PageLabels 숫자 트리의 시작 쪽별 접두어와 번호 양식을 해석한다. 문서의 레이블 사전을 그대로 읽고 레이블이 없으면 1부터 시작하는 번호를 쓴다.
변경 파일: PdfPageLabels, PdfCatalog, PdfCatalogTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 399건 통과, sourcecheck 435개 파일 위반 0건. 대소문자 로마·알파벳, Z에서 AA 전환, 유니코드 접두어, 범위와 길이 한도를 확인했다.
미해결 사항: 레이블을 표시하고 입력받는 뷰어 연결은 P62에서 구현한다.
다음 작업 번호: P61-07-b.

=== P61-06-c4b PDF 텍스트 녹아웃 합성 (2026-12-13) ===
현재 작업 번호: P61-06-c4b, P61-06-c4, P61-06-c 및 P61-06 완료.
완료한 내용: 기본 TK의 텍스트 객체를 비고립 녹아웃으로 합성하고 TK false에서 글리프를 차례로 누적한다. 들여온 그래픽 상태 및 BT 안의 알파·혼합 변경을 개별 글리프에 적용하며 ET 이후에도 최종 상태를 유지한다.
변경 파일: PdfText, PdfGraphics, PdfTransparencyGroup, PdfType3Font와 텍스트·Type 3 시험, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 397건 통과, sourcecheck 434개 파일 위반 0건. 두 TK 값, Multiply, AIS, 소수점 경계, Type 3 내부 구성 요소를 독립 기댓값과 대조했다. 432 DPI 표본에서 Poppler와 PDFium은 기본 TK 겹침도 누적 합성했다.
미해결 사항: 큰 텍스트 그룹이나 FontBBox가 비어 있는 Type 3은 기존 투명도 계층 한도의 영향을 받는다. 외곽선 힌팅과 태그 트리에 따른 추출 순서 재배치는 지원 제약으로 기록했다.
다음 작업 번호: P61-07.

=== P61-06-c4a PDF 텍스트 렌더링 모드 (2026-12-13) ===
현재 작업 번호: P61-06-c4a 완료.
완료한 내용: Tr 0–7에 따라 외곽선을 채우거나 획을 그린다. 클립 모드는 외곽선을 쪽 좌표에 누적하여 ET에서 활성 클립과 교차한다.
변경 파일: PdfText, PdfGraphics, PdfTextRenderingTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 393건 통과, sourcecheck 434개 파일 위반 0건. 여덟 모드의 색·획·자르기, 빈 서체 외곽선, 앞서 적용한 자르기와 q/Q 복원을 확인했다.
미해결 사항: 텍스트 객체 안의 겹치는 글리프에 TK 합성 규칙을 연결해야 한다.
다음 작업 번호: P61-06-c4b.

=== P61-06-c3 PDF 유니코드 글꼴 대체 (2026-12-13) ===
현재 작업 번호: P61-06-c3 완료.
완료한 내용: 내장 외곽선이 없으면 설치한 PDF 글꼴 이름과 논리 글꼴에서 표시할 외곽선을 찾는다. 이름을 알 수 없는 단순 글리프에는 ToUnicode를 적용하고 CID는 ToUnicode 또는 문자 모음 매핑을 사용한다.
변경 파일: PdfFont, PdfCidFont, PdfMissingFontTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 391건 통과, sourcecheck 433개 파일 위반 0건. 가로 폭, 세로 W2 기준점과 전진, 한글 매핑의 전체 쪽 화소를 대조했다.
미해결 사항: 대상 문자에 맞는 글리프의 실제 모양은 실행 JRE와 OS에 설치된 글꼴에 따라 달라진다.
다음 작업 번호: P61-06-c4a.

=== P61-06-c2b PDF ActualText 대체 텍스트 (2026-12-13) ===
현재 작업 번호: P61-06-c2b 및 P61-06-c2 완료.
완료한 내용: 표시 콘텐츠의 직접·이름 속성에서 ActualText를 읽는다. PDFDocEncoding과 UTF-16BE·UTF-8 BOM 텍스트를 지원하고 바깥 대체가 중첩 텍스트를 한 번만 대신한다.
변경 파일: PdfTextStrings, PdfTextExtraction, PdfGraphics, PdfTextExtractionTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 389건 통과, sourcecheck 432개 파일 위반 0건. 중첩 대체·빈 대체·텍스트 없는 경로·이어진 대체 두 개와 보충 문자를 확인했다.
미해결 사항: 구조 트리의 개별 요소에만 붙은 ActualText는 지원하지 않는다. 내장 글꼴 없는 경우의 표시 대체를 개선해야 한다.
다음 작업 번호: P61-06-c3.

=== P61-06-c2a PDF 쪽 텍스트 추출 (2026-12-13) ===
현재 작업 번호: P61-06-c2a 완료.
완료한 내용: PdfPageRenderer의 추출 경로는 래스터 없이 쪽·폼 텍스트를 읽는다. 글꼴의 ToUnicode를 우선하며 단순 글리프 이름, CID의 Adobe 문자 모음과 Unicode 부호를 사용한다. 텍스트 위치와 방향으로 줄과 간격을 구분한다.
변경 파일: PdfPageRenderer, PdfGraphics, PdfText, PdfTextExtraction, PdfFont, PdfCidFont, PdfCMap, PdfType3Font, PdfTextExtractionTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 388건 통과, sourcecheck 431개 파일 위반 0건. 합성 표본에서 합자·한글·TJ 공백·줄바꿈·Tr 3 OCR·손상 ToUnicode 대체와 폼의 독립 폰트를 확인했다.
미해결 사항: 표시 콘텐츠의 ActualText와 PDF 텍스트 문자열 형식을 연결해야 한다. 읽기 순서는 콘텐츠에 나타나는 순서이며 태그 구조 기반 재정렬은 적용하지 않는다.
다음 작업 번호: P61-06-c2b.

=== P61-06-c1 PDF ToUnicode와 MacExpertEncoding (2026-12-13) ===
현재 작업 번호: P61-06-c1 완료.
완료한 내용: MacExpertEncoding 165개와 ToUnicode의 bfchar·bfrange 문자열/배열, UTF-16BE 문자 쌍·UseCMap을 해석한다. Adobe CID→Unicode 문자 모음 다섯 개와 이용 고지를 포함했다.
변경 파일: PdfToUnicode, PdfCMap, PdfFontEncoding, PDF cmap/unicode 리소스, .gitattributes, PdfToUnicodeTest, PdfFontEncodingTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 386건 통과, sourcecheck 429개 파일 위반 0건. 동봉 문자 모음 다섯 개를 실제 JAR에서 읽어 알려진 CID를 확인했다. 원본 리소스 여섯 개의 Git blob이 고정 Adobe 커밋과 일치했다. 범위 자리 올림·보충 문자·잘못된 UTF-16·상속 순환을 검증했다.
미해결 사항: 정규화한 문자를 쪽 텍스트 추출과 글꼴 대체에 연결해야 한다.
다음 작업 번호: P61-06-c2.

=== P61-06-b6 PDF FontFile3 내장 글꼴 표시 (2026-12-13) ===
현재 작업 번호: P61-06-b6 및 P61-06-b 완료.
완료한 내용: FontFile3의 Type1C·CIDFontType0C·OpenType을 CFF1 또는 TrueType 외곽선과 연결했다. PDF 인코딩 및 폭과 CID 글꼴 원점을 적용한다.
변경 파일: PdfFontFile3, PdfFont, PdfCidFont, PdfFontFile3Test, 글꼴 시험 생성기, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 382건 통과, sourcecheck 421개 파일 위반 0건. 내장 Nimbus Roman CFF와 OpenType 및 Source Han Sans KR의 원시 CID CFF에서 432 DPI 참조 대비 글리프별 임계 경계 차이는 최대 1화소였다. JRE 6u45는 같은 CID 윤곽을 원시와 OpenType 래퍼에서 동일하게 그렸다.
미해결 사항: Source Han Sans KR의 CID OpenType 표본은 Poppler와 PDFium에서 빈 쪽으로 표시됐다. 제품은 규격에 따라 원시 CFF와 동일한 외곽선을 적용한다. CFF2는 명시적으로 거부하며 텍스트 추출·대체·모드는 다음 작업이다.
다음 작업 번호: P61-06-c1.

=== P61-06-b5b PDF Type2 Flex와 글리프 합성 (2026-12-13) ===
현재 작업 번호: P61-06-b5b 및 P61-06-b5 완료.
완료한 내용: Type2 산술·조건·스택·임시 데이터, Flex 네 형태와 StandardEncoding 성분을 사용하는 endchar 합성을 실행한다. 합성 성분도 글리프 작업 한도를 공유하며 중첩 합성을 거부한다.
변경 파일: PdfType2Outline, PdfType2OutlineTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 379건 통과, sourcecheck 419개 파일 위반 0건. Nimbus Roman 855개, Source Han Sans KR 24,973개의 Type2 charstring을 해석해 정규 단위 1E-10 안에서 OpenType hmtx와 모두 일치했다. 추가 시험에서 Flex 제어점·스택 회전·합성 배치와 실패 경계를 검증했다.
미해결 사항: 화면에 그리는 경로에 Type1C·CIDFontType0C·OpenType FontFile3를 연결해야 한다. Flex의 장치 배율에 따른 직선 대체는 생략한다.
다음 작업 번호: P61-06-b6.

=== P61-06-b5a PDF Type2 폭과 외곽선 명령 (2026-12-13) ===
현재 작업 번호: P61-06-b5a 완료.
완료한 내용: Type2 charstring의 폭·직선·베지어·힌트 마스크와 지역·전역 Subrs를 실행한다. 하위 윤곽을 닫고 피연산자·좌표·호출 깊이·작업량을 제한한다.
변경 파일: PdfType2Outline, PdfType2OutlineTest, PdfCffProgramTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 376건 통과, sourcecheck 419개 파일 위반 0건. Nimbus Roman 855개 및 Source Han Sans KR 24,973개 글리프를 실행했고 OpenType hmtx 대비 1.1 설계 단위보다 큰 폭 차이가 없었다. 합성 자료에서 제어점·잘린 마스크·순환 호출·명령 한도를 확인했다.
미해결 사항: 확장 Type2 연산자·Flex·합성과 PDF FontFile3 연결을 이어서 구현해야 한다. 장치 격자 힌팅은 생략한다.
다음 작업 번호: P61-06-b5b.

=== P61-06-b4b PDF CFF1 글리프 키와 인코딩 (2026-12-13) ===
현재 작업 번호: P61-06-b4b 및 P61-06-b4 완료.
완료한 내용: Adobe 표준 SID 391개와 사전 정의 Charset·Encoding을 포함했다. 직접·범위·보충 인코딩과 이름·CID에서 GID로의 조회를 연결했다.
변경 파일: PdfCffStandardData, PdfCffCharset, PdfCffProgram, PdfCffCharsetTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 373건 통과, sourcecheck 417개 파일 위반 0건. Nimbus Roman A의 GID가 OpenType cmap과 일치했다. Source Han Sans KR의 글리프 24,973개를 CID로 찾았고 U+AC00의 GID 10,325와 CID 47,619를 확인했다.
미해결 사항: Type2 charstring의 경로·폭·서브루틴 실행과 PDF FontFile3 연결이 필요하다.
다음 작업 번호: P61-06-b5.

=== P61-06-b4a PDF CFF1 색인과 글꼴 사전 (2026-12-13) ===
현재 작업 번호: P61-06-b4a 완료.
완료한 내용: CFF1 헤더·Name/Top DICT/String/CharStrings INDEX, DICT 정수·십진 실수, 하위 글꼴 행렬과 FDSelect 0·3 및 지역·전역 서브루틴의 위치를 읽는다.
변경 파일: PdfCffIndex, PdfCffDict, PdfCffProgram, PdfSfnt, PdfCffProgramTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 370건 통과, sourcecheck 414개 파일 위반 0건. NimbusRoman-Regular.otf로 CharStrings 855개, 전역 서브루틴 271개, 지역 서브루틴 270개를 읽었다. 합성 CID 표본으로 FDSelect 두 형식과 잘린 범위·끝 경계를 확인했다.
미해결 사항: Charset·Encoding과 Type2 명령을 이어서 구현해야 한다. CFF2, SyntheticBase와 Type1 charstring을 담은 CFF는 지원하지 않는다.
다음 작업 번호: P61-06-b4b.

=== P61-06-b3 PDF CIDFontType2 가로·세로 표시 (2026-12-13) ===
현재 작업 번호: P61-06-b3 완료.
완료한 내용: Type0의 CMap 문자 코드에서 CID와 내장 Type2 GID를 고른다. CIDToGIDMap·notdef와 DW/W·DW2/W2, 가로/세로 원점·전진값·TJ를 연결했다.
변경 파일: PdfCidFont, PdfCidMetrics, PdfFont, PdfText, PdfTrueTypeFont, PdfCidFontTest, PdfTrueTypeOutlineTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 367건 통과, sourcecheck 410개 파일 위반 0건. 혼합 길이, 두 종류 메트릭 배열, 잘린 GID 워드와 범위 오류를 확인했다. 내장 Lucida 가로·세로 쪽의 432 DPI 비교에서 글리프별 경계가 Poppler 26.11.0과 최대 1화소 차이였다.
미해결 사항: 내장 글꼴이 없으면 현재 대체 문자 모양을 쓴다. CFF/OpenType과 유니코드 기반 대체는 P61-06-b4~b6 및 P61-06-c에서 이어간다.
다음 작업 번호: P61-06-b4.

=== P61-06-b2 PDF 사전 정의 CJK CMap (2026-12-13) ===
현재 작업 번호: P61-06-b2 완료.
완료한 내용: Adobe CNS1·GB1·Japan1·Korea1 CMap 원본 167개와 BSD 고지·판본을 포함했다. JAR에서 이름으로 읽고 UseCMap 기반 자료와 Identity-H/V를 연결한다.
변경 파일: PdfCMap, PdfPredefinedCMapTest, PDF cmap/adobe 리소스, .gitattributes, AGENTS.md와 진행 문서.
검증 결과: Adobe의 고정 커밋으로 받은 169개 파일의 Git blob과 길이가 원본과 일치했다. JRE 6u45 64 MiB PDF 회귀 364건 통과, sourcecheck 407개 파일 위반 0건. 실제 JAR의 CMap 167개, 각 지역의 실제 CID 및 일본어 세로 덮어쓰기를 검증했다.
미해결 사항: 해석한 CMap을 Type0 글꼴의 CIDToGIDMap과 가로·세로 배치에 연결해야 한다.
다음 작업 번호: P61-06-b3.

=== P61-06-b1 PDF 내장 CMap 해석 (2026-12-13) ===
현재 작업 번호: P61-06-b1 완료.
완료한 내용: 내장 CMap의 1~4바이트 코드 공간, CID 및 notdef 단일·범위 매핑과 UseCMap 상속을 해석한다. 잘못된 코드는 가장 오래 일치한 접두부의 코드 길이를 소비한다.
변경 파일: PdfCMap, PdfCMapRanges, PdfCMapTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 362건 통과, sourcecheck 237개 파일 위반 0건. 직사각형 범위, 중간 덮어쓰기, 세로 모드, 상속 순환·잘못된 범위·종결자 거부를 확인했다.
미해결 사항: 사전 정의 CJK 자료 로딩과 Type0 렌더 연결이 필요하다. ToUnicode는 P61-06-c에서 다룬다.
다음 작업 번호: P61-06-b2.

=== P61-06-a5 PDF Type3 글리프 콘텐츠 (2026-12-13) ===
현재 작업 번호: P61-06-a5 및 P61-06-a 완료.
완료한 내용: Type3 CharProcs를 FontMatrix의 좌표·폭으로 실행한다. 글꼴 또는 쪽 리소스를 선택하고 d0 색·d1 모양 및 이미지 마스크를 구분한다. 글리프 호출 후 호출자의 그래픽 상태를 복원한다.
변경 파일: PdfType3Font, PdfFont, PdfText, PdfGraphics, PdfContent, PdfType3FontTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 359건 통과, sourcecheck 234개 파일 위반 0건. 색 범위·BBox·Tr·누락 명령·순환을 확인했다. 평행이동 0의 432 DPI 참조에서 Poppler 26.11.0과 27,360화소 가운데 27,212화소가 일치했고 임계 색 분류는 모두 일치했다.
미해결 사항: FontMatrix의 평행이동을 넣은 표본에서 Poppler는 해당 이동을 생략했다. 제품은 ISO의 행렬 연결을 적용한다. CMap·CID 글꼴과 OpenType은 다음 작업이다.
다음 작업 번호: P61-06-b1.

=== P61-06-a4b PDF TrueType 내장 글리프 외곽선 (2026-12-13) ===
현재 작업 번호: P61-06-a4b 및 P61-06-a4 완료.
완료한 내용: FontFile2의 glyf 반복 플래그·직선과 2차 곡선·복합 성분의 행렬 및 점 연결을 쪽 텍스트에 적용했다. cmap에서 이름을 찾지 못하면 post를 사용하고, PDF Widths를 글리프 전진값으로 우선 적용한다.
변경 파일: PdfFont, PdfTrueTypeFont, PdfTrueTypeOutline, PdfTrueTypeNames, PdfContent, PdfTrueTypeFontTest, PdfTrueTypeOutlineTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 356건 통과, sourcecheck 232개 파일 위반 0건. Lucida 8종의 글리프 9,922개를 읽었다. 내장 Lucida 단순·악센트 글리프 3개를 432 DPI로 비교해 Poppler 26.11.0과 검정 임계 경계 상자가 각각 일치했다.
미해결 사항: TrueType 바이트코드 격자 맞춤과 복합 글리프의 가상 메트릭 점 연결, 가변 위치 보간은 구현하지 않았다. 다음 단순 글꼴은 Type3이다.
다음 작업 번호: P61-06-a5.

=== P61-06-a4a PDF TrueType 표와 문자 매핑 (2026-12-13) ===
현재 작업 번호: P61-06-a4a 완료.
완료한 내용: sfnt 표의 경계, head·maxp·loca·hmtx를 확인한다. Unicode·Macintosh·Windows Symbol cmap과 짧은·긴 glyf 위치를 해석한다.
변경 파일: PdfSfnt, PdfTrueTypeFont, PdfTrueTypeCmap, PdfFontEncoding, PdfTrueTypeFontTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 352건 통과, sourcecheck 229개 파일 위반 0건. Unicode BMP와 보충 영역, Mac 및 Symbol과 잘못된 디렉터리를 검증했다. JRE 6u45의 Lucida 8종에서 A의 glyph ID·전진 폭·glyf 구간을 읽었다.
미해결 사항: glyf 외곽선과 FontFile2 렌더링, post 이름 매핑을 연결해야 한다.
다음 작업 번호: P61-06-a4b.

=== P61-06-a3b PDF Type1 내장 외곽선 (2026-12-13) ===
현재 작업 번호: P61-06-a3b 및 P61-06-a3 완료.
완료한 내용: Type1 charstring의 폭·상대 직선과 곡선·서브루틴·seac·Flex를 처리하고 내장 FontMatrix와 PDF Widths를 연결했다. 확장 명령 및 전체 글꼴 자료에 쪽 작업 한도를 적용한다.
변경 파일: PdfType1Outline, PdfType1Program, PdfFont, PdfContent, PdfGraphics, PdfType1ProgramTest, PdfType1OutlineTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 350건 통과, sourcecheck 225개 파일 위반 0건. NimbusRoman-Regular의 글리프 855개를 오류 없이 해석했고, PDF 합성 글리프 시험의 432 DPI 출력 31,680화소 전부가 Poppler 26.11.0과 일치했다.
미해결 사항: Type1 힌트 명령을 소비하되 장치 격자 보정은 생략한다. 표준 Flex·힌트 교체 외의 PostScript OtherSubrs와 Multiple Master 변형은 지원하지 않는다. TrueType 내장 glyf가 다음 작업이다.
다음 작업 번호: P61-06-a4.

=== P61-06-a3a PDF Type1 FontFile 구간과 프로그램 자료 (2026-12-13) ===
현재 작업 번호: P61-06-a3a 완료.
완료한 내용: FontFile의 Length1·Length2·Length3, 이진·16진 eexec와 lenIV를 읽고 FontMatrix, Encoding, CharStrings·Subrs를 구성한다.
변경 파일: PdfType1Program, PdfType1ProgramTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 347건 통과, sourcecheck 223개 파일 위반 0건. 독립 암호화한 이진·16진 구간, 암호화·평문 charstring, Flate 글꼴 스트림과 잘린 구간·글리프를 확인했다.
미해결 사항: 디코딩한 charstring 연산의 기하와 내장 글꼴 렌더링 연결이 남았다.
다음 작업 번호: P61-06-a3b.

=== P61-06-a2 PDF 단순 글꼴 텍스트 위치와 표시 (2026-12-13) ===
현재 작업 번호: P61-06-a2 완료.
완료한 내용: Tf·ExtGState 글꼴, BT/ET, 글자·단어 간격, 가로 비율, 행간·상승, Tm·Td·TD·T*와 네 가지 표시 명령을 연결했다. AFM 및 명시 폭으로 글리프를 배치하고 기존 채우기·혼합·패턴 경로를 쓴다.
변경 파일: PdfFont, PdfText, PdfGraphics, PdfGraphicsState, PdfContent, PdfTextTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 345건 통과, sourcecheck 221개 파일 위반 0건. Courier 글리프 간격 5행은 Poppler 26.11.0 288 DPI와 최대 1화소 차이였다. 회전·상승·숨김, 잘못된 텍스트 구문과 글리프 한도를 확인했다. P61-05 완료 스냅샷 2ad2d350의 Maven 전체 검증은 6,037건 통과, 실패 0건, 건너뜀 39건이었다. 로그는 build/p61-pdf/f5-full-reactor.log에 있다.
미해결 사항: 내장 Type1·TrueType·Type3 및 복합 글꼴, 텍스트 획·클립과 추출이 남았다. 현재 대체 외곽선은 JRE 논리 글꼴이다.
다음 작업 번호: P61-06-a3.

=== P61-06-a1 PDF 표준 글꼴 폭과 인코딩 (2026-12-13) ===
현재 작업 번호: P61-06-a1 완료.
완료한 내용: 표준 14 AFM의 이름·폭·내장 부호를 읽고 Java 논리 대체 글꼴을 지정한다. Standard, WinAnsi, MacRoman, PDFDoc, 간접 Differences와 AGL 이름을 구현했다. AFM 원본과 동봉 안내·AGL 고지를 JAR 자원에 넣었다.
변경 파일: PdfStandardFonts, PdfFontEncoding, PdfGlyphNames, PdfFontEncodingTest, pdf/src/main/resources의 AFM·AGL 자원, .gitattributes, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 342건 통과, sourcecheck 218개 파일 위반 0건. 표준 14개의 폭과 기호 부호, 인코딩 경계, 차이 배열, BMP·보충 영역·Zapf 이름을 확인했다.
미해결 사항: 텍스트 연산과 렌더링 진입점에 새 글꼴 자료를 연결해야 한다. MacExpertEncoding은 아직 미지원이다.
다음 작업 번호: P61-06-a2.

=== P61-05-f5b PDF 투명도 통합 및 콘텐츠 렌더링 검증 (2026-12-13) ===
현재 작업 번호: P61-05-f5b, P61-05-f5, P61-05-f 및 P61-05 완료.
완료한 내용: Flate 벡터·타일·이미지와 ASCIIHex 이미지 마스크를 Luminosity 마스크 및 외부 Multiply가 있는 고립 폼에서 대조했다. 기록상 하위 항목이 모두 구현·검증된 P61-05-b도 함께 완료 표시했다.
변경 파일: PdfTransparencyIntegrationTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 339건 통과, sourcecheck 196개 파일 위반 0건. Poppler 26.11.0 432 DPI의 평탄 화소 8곳 중 6곳이 같고 나머지 2곳의 최대 성분 차이는 1이었다. 순환 마스크 폼·공유 계층 메모리와 작업 한도를 검증했다.
미해결 사항: P61 단계의 글꼴·텍스트, 주석·문서 구조와 종합 검증이 남았다.
다음 작업 번호: P61-06-a.

=== P61-05-f5a PDF 채우기와 획의 단일 표식 (2026-12-13) ===
현재 작업 번호: P61-05-f5a 완료.
완료한 내용: 투명한 결합 채우기·획을 하나의 원본으로 만들고 교차 영역에서 획을 우선한다. 원본에 외부 BM과 소프트 마스크를 한 번 적용한다.
변경 파일: PdfGraphics, PdfSoftMaskTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 337건 통과, sourcecheck 195개 파일 위반 0건. 25% 획과 50% 채우기·마스크의 교차, 단독 구간, 획의 알파가 0인 구간을 독립 계산과 대조했다.
미해결 사항: 필터와 벡터·이미지·타일의 통합 렌더 및 손상·공유 한도를 검증해야 한다.
다음 작업 번호: P61-05-f5b.

=== P61-05-f4c PDF 이미지 마스크 우선순위와 모양 (2026-12-13) ===
현재 작업 번호: P61-05-f4c 및 P61-05-f4 완료.
완료한 내용: 명시·색상 키 마스크, SMask, 내장 JPX 알파가 그래픽 상태 마스크에 우선한다. 녹아웃에서 소프트 이미지 알파를 불투명도로 쓸 때 별도 모양 평면을 유지한다.
변경 파일: PdfGraphics, PdfJpxRaster, PdfProcessPaint, PdfTransparencyGroup, PdfSoftMaskTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 336건 통과, sourcecheck 195개 파일 위반 0건. 단일 녹아웃 쪽의 명시·색상 키·SMask·JPX 표본과 AIS 두 값에서 독립 기대 화소 11곳을 확인했다.
미해결 사항: 한 경로의 채우기·획을 단일 표식으로 합성하고 필터·이미지·패턴·벡터 혼합 회귀 및 참조 렌더를 검증한다.
다음 작업 번호: P61-05-f5a.

=== P61-05-f4b PDF Luminosity 소프트 마스크 (2026-12-13) ===
현재 작업 번호: P61-05-f4b 완료.
완료한 내용: 비고립 마스크는 BC 위에서 렌더링하고 고립 마스크는 그룹 결과를 BC와 합성한다. 장치 명도, CalGray·CalRGB의 CIE Y, ICC 프로파일의 XYZ 변환을 거쳐 전달 함수를 적용한다.
변경 파일: PdfSoftMask, PdfTransparencyGroup, PdfGraphics, PdfColorSpace, PdfDeviceColor, PdfCalibratedColor, PdfIccColor, PdfSoftMaskTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 335건 통과, sourcecheck 195개 파일 위반 0건. 고립·비고립 RGB의 Multiply와 제곱 전달, CalGray 감마, CMYK 기본 검정, ICC PCS의 Y·부적격 색 공간·BC 범위를 검증했다.
미해결 사항: 이미지 마스크·색상 키와 그래픽 상태 마스크의 우선순위, AIS와 이미지 모양을 연결해야 한다.
다음 작업 번호: P61-05-f4c.

=== P61-05-f4a PDF 그래픽 상태 Alpha 소프트 마스크 (2026-12-13) ===
현재 작업 번호: P61-05-f4a 완료.
완료한 내용: gs 시점의 CTM으로 마스크 폼을 준비한다. Alpha 그룹은 모양과 알파만 합성하고 전달 함수와 바깥의 값을 반영한다. 완성한 표시·그룹·패턴에 외부 마스크를 붙이며 None과 q/Q 복원을 적용한다.
변경 파일: PdfSoftMask, PdfGraphicsState, PdfGraphics, PdfTransparencyGroup, PdfPageRenderer, PdfPattern, PdfSoftMaskTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 333건 통과, sourcecheck 195개 파일 위반 0건. gs 이동과 마스크 폼 확대, BBox 안팎, 전달 범위, None·복원, 녹아웃의 AIS 두 값을 확인했다.
미해결 사항: Luminosity 그룹의 BC·명도 및 이미지 마스크와 그래픽 상태의 우선순위를 연결해야 한다.
다음 작업 번호: P61-05-f4b.

=== P61-05-f2b2 PDF 음영 패턴의 암시 녹아웃 (2026-12-13) ===
현재 작업 번호: P61-05-f2b2, P61-05-f2b 및 P61-05-f2 완료.
완료한 내용: 음영 패턴을 비고립 녹아웃 그룹에서 평가한다. Background를 독립 표시로 칠한 뒤 패턴 내부 BM·알파로 음영을 평가하고 형상 바깥과 BBox의 차이를 유지한다. 칠하기 연산의 외부 투명도는 그룹 결과에 한 번 적용한다.
변경 파일: PdfShading, PdfShadingPattern, PdfGraphics, PdfPattern, PdfPatternSource, PdfShadingPatternTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 331건 통과, sourcecheck 193개 파일 위반 0건. 내부 Multiply와 외부 Screen이 있는 실제 회색 배경 및 흰 매체 위 부분 알파를 독립 계산과 대조했다.
미해결 사항: 그래픽 상태 소프트 마스크 및 이미지 마스크의 알파 원본 선택을 이어서 연결한다.
다음 작업 번호: P61-05-f4.

=== P61-05-f2b1 PDF 타일 패턴의 암시 투명도 그룹 (2026-12-13) ===
현재 작업 번호: P61-05-f2b1 완료.
완료한 내용: 모든 셀을 한 그룹에 그리고 내부 상태를 초기화한다. 배경이 필요한 셀은 실제 색을 이어받으며 외부 혼합과 불투명도는 한 번 적용한다. Normal 전용 정렬 격자의 밀집 텍스처 최적화와 무색 셀의 원래 색 성분을 유지한다.
변경 파일: PdfPattern, PdfGraphics, PdfTransparencyGroupTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 330건 통과, sourcecheck 193개 파일 위반 0건. 서로 다른 배경 두 행에서 겹친 내부 Multiply와 외부 Screen을 독립 계산했다. 밀집·희소·회전 격자 기존 회귀도 통과했다.
미해결 사항: 음영 패턴의 암시 녹아웃과 내부 그래픽 상태를 이어서 적용한다. 배경 의존 패턴은 셀별로 계산하므로 기존 반복 작업 한도를 적용한다.
다음 작업 번호: P61-05-f2b2.

=== P61-05-f3d2b PDF 음영과 이미지의 프로세스 샘플 (2026-12-13) ===
현재 작업 번호: P61-05-f3d2b, P61-05-f3d2, P61-05-f3d 및 P61-05-f3 완료.
완료한 내용: 음영과 이미지의 원래 성분을 ARGB 평면으로 전달한다. CMYK의 별도 K 평면은 기본 평면과 같은 보간·클립·마스크를 거친다. 마스크용 장치 변환은 복제한 캔버스에 적용한다.
변경 파일: PdfProcessPaint, PdfGraphics, PdfImage, PdfJpxRaster, PdfShading, PdfShadingPattern, PdfTransparencyGroup, PdfTransparencyGroupTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 329건 통과, sourcecheck 193개 파일 위반 0건. ASCIIHex 이미지, 보간 중간값, 절반 이미지 알파, 양쪽 음영 지점과 배경을 독립 CMYK Screen 계산으로 확인했다.
미해결 사항: 세부 샘플은 Java2D에 전달할 때 8비트로 반올림한다. 음영 패턴과 그래픽 상태 소프트 마스크의 그룹 동작은 별도 항목에서 연결한다.
다음 작업 번호: P61-05-f2b.

=== P61-05-f3d2a PDF 보정 및 ICC 혼합 프로세스 공간 (2026-12-13) ===
현재 작업 번호: P61-05-f3d2a 완료.
완료한 내용: CalGray·CalRGB의 역행렬과 감마, 양방향 ICC 프로세스 변환, 장치 기본 대체, 같은 프로세스 공간의 원래 단색 성분 보존을 연결한다. Lab·특이 행렬·일방향 ICC를 그룹 공간으로 지정하면 거부한다.
변경 파일: ColorProfile, PdfCalibratedColor, PdfColorSpace, PdfDeviceColor, PdfGraphics, PdfIccColor, PdfPageRenderer, PdfTransparencyGroup, PdfTransparencyGroupTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 328건과 브라우저 색 시험 12건 통과, sourcecheck 3,205개 파일 위반 0건. 보정 및 역변환 뒤 Multiply를 독립 수식과 Little CMS 2.19의 ICC 화소로 대조했다. JRE 공개 API가 Windows RSWOP의 4채널 LUT를 양방향으로 여는 것도 확인했다.
미해결 사항: 이미지·음영의 프로세스 샘플 보존이 남았다. 서로 다른 보정·ICC 공간의 변환은 현재 sRGB를 경유해 화면 색역 밖의 중간 성분이 제한될 수 있다.
다음 작업 번호: P61-05-f3d2b.

=== P61-05-f3d1 PDF 그룹의 장치 혼합 색 공간 (2026-12-13) ===
현재 작업 번호: P61-05-f3d1 완료.
완료한 내용: 쪽과 고립 폼이 명시한 DeviceGray·DeviceRGB·DeviceCMYK 공간을 해석한다. 비고립 폼은 상위의 공간과 초기 프로세스 성분을 받는다. 단색 경로의 원래 성분을 저장하고 상위 공간 또는 표시 공간으로 넘어갈 때 변환한다.
변경 파일: PdfDeviceColor, PdfGraphics, PdfGraphicsState, PdfPageRenderer, PdfTransparencyGroup, PdfTransparencyGroupTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 326건 통과, sourcecheck 192개 파일 위반 0건. 독립 수식으로 CMYK Screen의 K, 비고립 중첩, 단색 획, Gray Multiply와 CMYK→Gray 경계의 6개 화소를 확인했다.
미해결 사항: 보정·ICC와 장치 기본 대체, 이미지·음영의 프로세스 샘플을 이어서 연결한다. RGB→CMYK는 최대 검정 생성과 같은 양의 밑색 제거를 기본값으로 사용하며 그래픽 상태의 사용자 정의 함수는 아직 연결하지 않았다.
다음 작업 번호: P61-05-f3d2.

=== P61-05-f3c PDF 녹아웃의 모양과 알파 (2026-12-13) ===
현재 작업 번호: P61-05-f3c 완료.
완료한 내용: 쪽과 폼의 녹아웃 그룹에서 모양과 불투명도를 분리하고, 각 표시 및 비고립 하위 그룹에 최초 배경을 제공한다. AIS와 알파가 0인 표시도 합성에 반영한다.
변경 파일: PdfGraphics, PdfGraphicsState, PdfPageRenderer, PdfTransparencyGroup, PdfTransparencyGroupTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 325건 통과, sourcecheck 192개 파일 위반 0건. ISO 32000-1 §11.4.8의 독립 계산으로 불투명 경계·부분 모양·AIS·중첩 표본을 대조했다.
미해결 사항: Poppler 26.11.0은 이 녹아웃 표본의 겹침을 일반 합성처럼 표시해 규격 수식으로 판정했다. 명시 혼합 색 공간과 패턴·소프트 마스크, 복합 채우기·획 표식이 남았다.
다음 작업 번호: P61-05-f3d.

=== P61-05-f3b PDF 비고립 그룹의 배경과 알파 (2026-12-13) ===
현재 작업 번호: P61-05-f3b 완료.
완료한 내용: 비고립 폼을 현재 배경에서 시작하고 표시별 알파를 별도 누산한다. 그룹을 상위에 칠하기 전에 원래 배경의 기여를 제거한다.
변경 파일: PdfTransparencyGroup, PdfBlendComposite, PdfGraphics, PdfPageRenderer, PdfPattern, PdfShading 및 관련 시험, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 324건 통과, sourcecheck 192개 파일 위반 0건. 독립 사전 곱 수식의 평탄 화소 9곳에서 최대 오차 1. Poppler 26.11.0과 7곳에서 최대 1이었고 중첩 Screen 두 곳의 최대 성분 차이는 각각 8과 4였다.
미해결 사항: 중첩 Screen 판정은 규격 수식에 따른 독립 계산을 사용했다. 녹아웃 그룹과 암시 패턴 그룹, 명시 혼합 색 공간을 연결해야 한다.
다음 작업 번호: P61-05-f3c.

=== P61-05-f3a PDF 고립 쪽과 폼 투명도 그룹 (2026-12-13) ===
현재 작업 번호: P61-05-f3a 완료.
완료한 내용: 투명한 쪽을 그린 뒤 흰색 매체를 뒤에 둔다. 고립 폼의 경계를 장치 영역으로 자르고 내부 알파·혼합을 초기화한 다음 외부 상태로 한 번 합성한다.
변경 파일: PdfTransparencyGroup, PdfContent, PdfGraphics, PdfPageRenderer, PdfTransparencyGroupTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 323건 통과, sourcecheck 192개 파일 위반 0건. Poppler 26.11.0 432 DPI와 고립 쪽·중첩 폼의 7개 평탄 화소에서 성분 차이 최대 1이었다. JBIG2 완료 스냅샷 262d503e의 Maven 오프라인 전체 검증은 JDK 6 시험 6,013건 통과, 실패 0건, 건너뜀 39건으로 끝났다. 로그는 build/p61-pdf/e8-full-reactor.log에 있다.
미해결 사항: 비고립 배경, 녹아웃과 명시 혼합 색 공간을 차례로 연결해야 한다.
다음 작업 번호: P61-05-f3b.

=== P61-05-f2a PDF BM 그래픽 상태와 래스터 합성 (2026-12-13) ===
현재 작업 번호: P61-05-f2a 완료.
완료한 내용: ExtGState의 혼합 모드 이름·대체 배열을 저장 및 복원하고 경로, 이미지와 일반 음영에 적용한다. Java2D 합성 호출에서 래스터 형식, 작업 한도 및 취소를 처리한다.
변경 파일: PdfBlendMode, PdfBlendComposite, PdfGraphics, PdfGraphicsState, PdfPageRenderer, PdfShading, PdfShadingPattern, PdfBlendCompositeTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 322건 통과, sourcecheck 190개 파일 위반 0건. Poppler 26.11.0 432 DPI와 평탄색 7곳을 대조해 성분 차이가 최대 1이었다.
미해결 사항: P61-05-f2b 패턴의 올바른 혼합은 P61-05-f3의 투명도 그룹 동작이 선행되어야 한다.
다음 작업 번호: P61-05-f3.

=== P61-05-f1 PDF 표준 혼합 모드와 알파 계산 (2026-12-13) ===
현재 작업 번호: P61-05-f1 완료.
완료한 내용: PDF 표준 혼합 모드 16개와 Compatible 별칭, 가산·감산 성분, 비분리 명도·채도, 색과 알파의 소스 우선 합성을 구현했다.
변경 파일: PdfBlendMode, PdfBlendModeTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 319건 통과, sourcecheck 188개 파일 위반 0건. 독립 계산으로 모든 모드의 RGB, 범위 양끝, CMYK의 K, 단일 채널 및 부분 알파를 대조했다.
미해결 사항: ExtGState와 페이지 그래픽 연산에 합성기를 연결해야 한다.
다음 작업 번호: P61-05-f2.

=== P61-05-e8b PDF JBIG2 메타데이터와 다중 쪽 검증 (2026-12-13) ===
현재 작업 번호: P61-05-e8b, P61-05-e8 및 P61-05-e 완료.
완료한 내용: 전역·쪽 프로필의 배치와 목록 관계를 검사한다. 비필수 확장은 건너뛰고 필수 확장을 진단한다. 페이지 렌더에서 전역 스트림을 공유하는 부속서 H 세 쪽을 대조했다.
변경 파일: PdfJbig2, PdfJbig2Segment, PdfFile, PdfJbig2FilterTest, PdfJbig2SymbolDictionaryTest, PdfJbig2ReferenceTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 315건 통과, sourcecheck 186개 파일 위반 0건. 전역 Flate 스트림을 공유한 PDF 세 쪽의 7,464비트가 Poppler 26.11.0 432 DPI 출력과 일치했다. 인라인·잘못된 참조·치수·순서·작업 한도를 검증했다.
미해결 사항: T.88 2000-02 이후 필수 확장과 새 부호화 프로필은 지원 범위 밖이다. P61-05-f에서 PDF 투명도 그룹·혼합·소프트 마스크를 처리한다.
다음 작업 번호: P61-05-f.

=== P61-05-e8a PDF JBIG2 XObject와 전역 스트림 (2026-12-13) ===
현재 작업 번호: P61-05-e8a 완료.
완료한 내용: JBIG2를 이미지 XObject의 마지막 필터로 해석한다. 간접 DecodeParms, 전역 스트림 자체의 필터·복호화, 1비트 색·스텐실과 쪽 작업 한도를 연결했다.
변경 파일: PdfFile, PdfFilters, PdfGraphics, PdfImage, PdfJbig2, PdfJbig2Work, PdfJbig2FilterTest, PdfCryptFilterTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 311건 통과, sourcecheck 185개 파일 위반 0건. ISO 32000-1 예제의 3,432개 화소를 Poppler 26.11.0과 대조했고 이미지·반전 스텐실이 공유 전역을 사용했다. 개정 4 AES 문서의 이미지와 Flate 전역 스트림을 각각 복호화해 같은 샘플을 확인했다.
미해결 사항: JBIG2 메타데이터와 공개 렌더링의 전체 다중 쪽 회귀가 남았다.
다음 작업 번호: P61-05-e8b.

=== P61-05-e7d PDF JBIG2 심벌 개선·집계 (2026-12-13) ===
현재 작업 번호: P61-05-e7d 및 P61-05-e7 완료.
완료한 내용: 사전의 단일 개선과 여러 심벌 집계에서 고정 너비 ID로 앞선 심벌을 참조한다. 같은 적응 점과 템플릿 조합에서 일반·개선 확률을 상속한다.
변경 파일: PdfJbig2SymbolDictionary, PdfJbig2Text, PdfJbig2SymbolDictionaryTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 310건 통과, sourcecheck 184개 파일 위반 0건. 부속서 H 세 쪽의 전체 7,464비트가 Poppler 26.11.0 432 DPI 출력에 일치했다. 독립 허프만·산술 집계와 개선 문맥 상속을 검증했다.
미해결 사항: PDF 이미지 스트림 필터·전역 사전과 공개 렌더링 경로를 연결해야 한다.
다음 작업 번호: P61-05-e8.

=== P61-05-e7c2 PDF JBIG2 문자 인스턴스 개선 (2026-12-13) ===
현재 작업 번호: P61-05-e7c2 및 P61-05-e7c 완료.
완료한 내용: 문자 인스턴스의 개선 표시, 부호 치수 차와 중앙 배치 변위를 읽는다. 산술 본문은 같은 MQ 구간을 공유하고 허프만 본문은 선언 길이의 MQ 멤버를 분리한다.
변경 파일: PdfJbig2Text, PdfJbig2Refinement, PdfJbig2Huffman, PdfJbig2TableSelection, PdfJbig2SymbolDictionary, PdfJbig2TextTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 308건 통과, sourcecheck 184개 파일 위반 0건. 각 부호 방식의 13×12 시험 표본이 독립 산술 기대값과 Poppler 26.11.0 432 DPI 출력에 일치했다.
미해결 사항: 심벌 사전 안에서 단일 개선과 여러 심벌 집계를 적용해야 한다.
다음 작업 번호: P61-05-e7d.

=== P61-05-e7c1 PDF JBIG2 문자 띠와 심벌 배치 (2026-12-13) ===
현재 작업 번호: P61-05-e7c1 완료.
완료한 내용: 허프만 및 산술 문자 띠의 증분·심벌 ID를 읽고 참조 모서리, 진행 축 전환과 클립을 적용한다. 중간 및 즉시 문자 영역을 세그먼트 실행에 연결한다.
변경 파일: PdfJbig2, PdfJbig2Text, PdfJbig2TextTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 307건 통과, sourcecheck 184개 파일 위반 0건. 부속서 H 문자 영역 두 쪽 7,168비트가 Poppler 26.11.0과 일치했다. 여덟 모서리·방향 조합의 792개 비트를 독립 계산으로 확인했다.
미해결 사항: 문자 인스턴스의 선택 개선과 심벌 사전 안의 개선 집계를 구현해야 한다.
다음 작업 번호: P61-05-e7c2.

=== P61-05-e7b PDF JBIG2 직접 부호 심벌 사전 (2026-12-13) ===
현재 작업 번호: P61-05-e7b 완료.
완료한 내용: 산술 개별 비트맵과 허프만 높이 등급의 원시·MMR 공동 비트맵을 처리한다. 참조 사용자 표, 심벌 가져오기·내보내기 및 확률 상태 상속을 연결한다.
변경 파일: PdfJbig2SymbolDictionary, PdfJbig2Coding, PdfJbig2TableSelection, PdfJbig2, PdfJbig2Bitmap, PdfJbig2Huffman, PdfJbig2Work, PdfJbig2SymbolDictionaryTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 305건 통과, sourcecheck 182개 파일 위반 0건. 부속서 H의 MMR·원시·산술 사전을 그림과 대조하고 재내보내기, 문맥 누락, 동일 문맥의 두 소비 작업을 확인했다.
미해결 사항: 문자 배치와 문자 안의 개선, 심벌 사전 안의 개선 집계를 구현해야 한다.
다음 작업 번호: P61-05-e7c.

=== P61-05-e7a PDF JBIG2 심벌 식별자 부호 (2026-12-13) ===
현재 작업 번호: P61-05-e7a 완료.
완료한 내용: 35개 반복 부호로 심벌 ID의 길이를 읽고 색인 순서의 정준 표를 구성한다. 문자 본문을 바이트 경계에 맞춘다.
변경 파일: PdfJbig2SymbolCodes, PdfJbig2Huffman, PdfJbig2SymbolCodesTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 301건 통과, sourcecheck 178개 파일 위반 0건. 32심벌 표의 28개 사용 ID, 길이 138의 0 반복과 초과·선행 복사 오류를 확인했다.
미해결 사항: 영어판 규격의 예제 전송 바이트에서 0 한 개가 빠져 표의 선언한 길이대로 복원했다. 직접 부호화한 심벌 사전이 다음 단계다.
다음 작업 번호: P61-05-e7b.

=== P61-05-e6c PDF JBIG2 하프톤 격자 배치 (2026-12-13) ===
현재 작업 번호: P61-05-e6c 및 P61-05-e6 완료.
완료한 내용: 패턴 사전 참조, 부호 있는 고정소수 격자, 생략 마스크와 클립 합성을 중간·즉시 하프톤에 연결했다.
변경 파일: PdfJbig2, PdfJbig2Halftone, PdfJbig2Gray, PdfJbig2HalftoneTest, PdfJbig2PatternTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 299건 통과, sourcecheck 176개 파일 위반 0건. 부속서 H의 하프톤을 분리한 두 64×56 쪽의 7,168개 비트가 Poppler 26.11.0과 일치했다.
미해결 사항: 심벌 사전과 문자 영역·개선 집계가 남았다.
다음 작업 번호: P61-05-e7.

=== P61-05-e6b PDF JBIG2 하프톤 회색조 평면 (2026-12-13) ===
현재 작업 번호: P61-05-e6b 완료.
완료한 내용: MMR 평면의 EOFB와 산술 평면의 공용 확률 상태를 적용하고 Gray 코드 누적 XOR로 패턴 색인을 복원한다.
변경 파일: PdfJbig2Gray, PdfJbig2GrayTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 296건 통과, sourcecheck 174개 파일 위반 0건. 부속서 H의 두 8×9 색인 배열과 별도 부호화한 산술 생략 격자의 색인 12개를 확인했다.
미해결 사항: 하프톤의 격자 변환과 세그먼트 실행을 연결해야 한다.
다음 작업 번호: P61-05-e6c.

=== P61-05-e6a PDF JBIG2 패턴 사전 (2026-12-13) ===
현재 작업 번호: P61-05-e6a 완료.
완료한 내용: MMR 및 산술 패턴 사전을 공동 비트맵으로 읽고, 개별 패턴의 열을 클립하여 복사 없이 합성한다.
변경 파일: PdfJbig2Patterns, PdfJbig2Work, PdfJbig2Bitmap, PdfJbig2, PdfJbig2PatternTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 293건 통과, sourcecheck 172개 파일 위반 0건. 부속서 H의 두 사전 경계와 각각 16개 패턴을 그림 H.7에서 읽은 256비트와 대조했다.
미해결 사항: 회색조 비트 평면 디코딩과 쪽의 하프톤 세그먼트 연결이 남았다.
다음 작업 번호: P61-05-e6b.

=== P61-05-e5b PDF JBIG2 개선 세그먼트 실행 (2026-12-13) ===
현재 작업 번호: P61-05-e5b 및 P61-05-e5 완료.
완료한 내용: 개선 참조를 현재 쪽의 스냅샷 또는 앞선 보조 비트맵에 연결한다. 중간 참조를 한 번 사용하면 해제하고 후속 중간 결과에 연결한다.
변경 파일: PdfJbig2, PdfJbig2Bitmap, PdfJbig2Page, PdfJbig2Segment, PdfJbig2RefinementPageTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 291건 통과, sourcecheck 169개 파일 위반 0건. 전형 예측을 끈 바이트 정렬 쪽 참조와 중간 참조 연쇄의 364개 비트가 Poppler 26.11.0과 일치했다.
미해결 사항: Poppler의 전형 예측 및 비정렬 REPLACE 표본에서 차이가 있어 독립 MQ 부호와 규격 기대값으로 대조했다. 패턴·하프톤 실행은 다음 작업에서 시작한다.
다음 작업 번호: P61-05-e6a.

=== P61-05-e5a PDF JBIG2 개선 영역 템플릿 (2026-12-13) ===
현재 작업 번호: P61-05-e5a 완료.
완료한 내용: 13·10비트 개선 템플릿과 서로 다른 적응 위치, 부호 있는 좌표 이동과 3×3 전형 예측을 적용한다.
변경 파일: PdfJbig2Refinement, PdfJbig2Bitmap, PdfJbig2RefinementTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 287건 통과, sourcecheck 168개 파일 위반 0건. 독립 MQ로 만든 두 13×9 개선 비트맵의 234개 비트와 그중 예측 화소 109개를 검증했다.
미해결 사항: 쪽·중간 비트맵을 참조하는 실제 개선 세그먼트 실행이 남았다.
다음 작업 번호: P61-05-e5b.

=== P61-05-e4c PDF JBIG2 산술 정수와 IAID (2026-12-13) ===
현재 작업 번호: P61-05-e4c 및 P61-05-e4 완료.
완료한 내용: Annex A의 여섯 정수 크기 범위와 음의 0 OOB, 9비트 정수 문맥 및 별도 IAID 문맥을 구현했다. MQ의 JBIG2 종료 검사를 공용 경로로 옮겼다.
변경 파일: PdfJbig2Arithmetic, PdfJbig2ArithmeticTest, PdfJbig2, PdfJbig2Generic, PdfJbig2Huffman과 참조 시험, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 285건 통과, sourcecheck 166개 파일 위반 0건. 독립 MQ 인코더로 만든 정수 33개와 10비트 심벌 ID 17개를 교차해 대조했다.
미해결 사항: 개선 영역, 패턴·하프톤과 심벌·문자 실행에 산술 정수와 표를 연결해야 한다.
다음 작업 번호: P61-05-e5a.

=== P61-05-e4b PDF JBIG2 표준 허프만 표 (2026-12-13) ===
현재 작업 번호: P61-05-e4b 완료.
완료한 내용: T.88 부속서 B.1~15의 표준 표를 정준 코드로 생성하고 읽기 전용으로 공유한다. 영어판 B.9와 B.10의 접두어 표기 차이는 프랑스어판과 정준 코드로 확인했다.
변경 파일: PdfJbig2HuffmanTables, PdfJbig2HuffmanTablesTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 283건 통과, sourcecheck 164개 파일 위반 0건. 표 15개의 할당 접두어 184개와 수치 범위 끝·OOB를 포함한 319개 결과를 대조했다.
미해결 사항: MQ를 통한 부호 있는 산술 정수와 IAID를 적용해야 한다.
다음 작업 번호: P61-05-e4c.

=== P61-05-e4a PDF JBIG2 사용자 허프만 표 (2026-12-13) ===
현재 작업 번호: P61-05-e4a 완료.
완료한 내용: 유형 53의 부호 범위, 정준 접두어와 범위 바깥의 덧셈·뺄셈, OOB를 읽는다. 바이트 정렬 하위 본문의 경계도 유지한다.
변경 파일: PdfJbig2Bits, PdfJbig2Huffman, PdfJbig2HuffmanTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 281건 통과, sourcecheck 162개 파일 위반 0건. T.88 §B.4의 전송 표 예제와 255비트 접두어, 32비트 접미 범위, 손상 표를 확인했다.
미해결 사항: 표준 허프만 15개와 산술 정수는 다음 순서에서 다룬다.
다음 작업 번호: P61-05-e4b.

=== P61-05-e3c PDF JBIG2 일반 영역 배치 (2026-12-13) ===
현재 작업 번호: P61-05-e3c 및 P61-05-e3 완료.
완료한 내용: 일반 영역의 부호 플래그와 고정·스트리밍 경계를 적용하고 실제 행 수로 복원한다. 즉시 영역만 쪽에 합성하고 이미지 단위 누적 샘플 한도를 검사한다.
변경 파일: PdfJbig2, PdfJbig2Generic, PdfJbig2Test, PdfJbig2PageTest, PdfJbig2SegmentTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 276건 통과, sourcecheck 159개 파일 위반 0건. 부속서 H 산술·MMR의 쪽 위치와 3,584개 쪽 비트가 Poppler 26.11.0 참조와 일치했다.
미해결 사항: 개선, 심벌·문자, 패턴·하프톤 및 PDF 필터 경로는 P61-05-e4 이후에 연결한다.
다음 작업 번호: P61-05-e4a.

=== P61-05-e3b PDF JBIG2 산술 일반 영역 (2026-12-13) ===
현재 작업 번호: P61-05-e3b 완료.
완료한 내용: 네 종류의 일반 영역 템플릿과 적응 좌표를 MQ 확률 문맥에 적용한다. 전 행 복사와 건너뛰기 비트를 처리하고 스트림에서 전달받은 확률 상태를 갱신한다.
변경 파일: PdfJbig2Generic, PdfJbig2Bitmap, PdfJbig2GenericTest, PdfJbig2MmrTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 273건 통과, sourcecheck 157개 파일 위반 0건. 네 템플릿 각각 17×9와 부속서 H의 54×44 산술 영역이 Poppler 26.11.0 참조와 일치했다.
미해결 사항: 일반 영역 세그먼트의 헤더 및 쪽 배치·실행을 연결한다.
다음 작업 번호: P61-05-e3c.

=== P61-05-e3a PDF JBIG2 T.6 MMR 해석 (2026-12-13) ===
현재 작업 번호: P61-05-e3a 완료.
완료한 내용: 기존 팩스의 T.6 행 디코딩을 공유하고 JBIG2의 검정 1, 금지 확장, 바이트 경계와 선택·필수 EOFB를 적용한다.
변경 파일: PdfFax, PdfJbig2Bitmap, PdfJbig2MmrTest, PdfJbig2PageTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 269건 통과, sourcecheck 155개 파일 위반 0건. T.88 부속서 H 54×44 영역의 2,376개 비트가 Poppler 26.11.0 432 DPI의 화소 셀 내부 표본과 일치했다.
미해결 사항: 일반 영역의 산술 템플릿 및 세그먼트 실행 연결은 P61-05-e3b·e3c에 남았다.
다음 작업 번호: P61-05-e3b.

=== P61-05-e2 PDF JBIG2 비트맵과 쪽 합성 (2026-12-13) ===
현재 작업 번호: P61-05-e2 완료.
완료한 내용: 흑백 입력을 행마다 압축하고 영역 좌표에 맞춰 다섯 합성 연산을 적용한다. 쪽 기본 색, 외부 연산, 줄무늬 끝과 최종 PDF 극성을 검사한다.
변경 파일: PdfJbig2Bitmap, PdfJbig2Page, PdfJbig2PageTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 265건 통과, sourcecheck 154개 파일 위반 0건. 오프셋 27개와 연산 5개의 7,020개 비트, 기본색·줄무늬 및 오류 입력을 검증했다.
미해결 사항: 영역의 실제 MMR·산술 디코딩과 PDF 필터 연결은 다음 작업들에 남았다.
다음 작업 번호: P61-05-e3a.

=== P61-05-e1 PDF JBIG2 세그먼트와 참조 (2026-12-13) ===
현재 작업 번호: P61-05-e1 완료.
완료한 내용: PDF 내장 JBIG2 전역·쪽 스트림을 한정된 세그먼트로 읽고 부호 없는 번호로 정렬한다. 참조 종류·범위·개수와 스트리밍 구간의 끝 및 행 수를 검사한다.
변경 파일: PdfJbig2Segment, PdfJbig2SegmentTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 261건 통과, sourcecheck 151개 파일 위반 0건. ISO 32000-1 §7.4.7 예제와 T.88 부속서 H 세 쪽의 참조를 해석했다. 직전 JPEG 2000 코드 기준 전체 Maven 검증은 5,954건 통과, 실패 0건, 건너뜀 39건으로 성공했다.
미해결 사항: 페이지의 비트맵과 스트라이프, 영역 합성 및 내용 디코딩은 P61-05-e2 이후에 연결한다.
다음 작업 번호: P61-05-e2.

=== P61-05-d6e PDF JPEG 2000 독립 그림 대조 (2026-12-13) ===
현재 작업 번호: P61-05-d6e, P61-05-d6 및 P61-05-d 완료.
완료한 내용: OpenJPEG 2.5.4로 생성한 JP2·JPX 그림 여덟 개의 실제 PDF 표시를 대조했다. JBIG2 구현을 세그먼트부터 PDF 연결까지 검증 가능한 단위로 나눴다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/progress/pdf.md.
검증 결과: JRE 6u45 PDF 회귀 256건 통과. OpenJPEG 기반 기대값과 출력 성분 10,560개 중 10,528개가 일치했고 4:2:0 성분 32개는 차이 1이었다. Poppler 26.11.0 원본 PDF와 비교 가능한 세 표본은 일치했고 일반 PDF 샘플 대조판 여덟 개는 최대 차이 1이었다.
미해결 사항: Poppler 직접 표시는 4:2:0과 분할 JPX, 내장 알파에서 차이가 있었다. 이 표본은 OpenJPEG 출력과 일반 PDF 이미지·마스크 대조판을 기준으로 기록했다. 전체 Maven 회귀 결과는 P61-05-e1 기록에 있다.
다음 작업 번호: P61-05-e1.

=== P61-05-d6d3 PDF JPEG 2000 불투명도와 마스크 (2026-12-13) ===
현재 작업 번호: P61-05-d6d3 및 P61-05-d6d 완료.
완료한 내용: SMaskInData에 따라 내장 불투명도를 적용하고 사전 곱셈 색을 복원한다. 원래 정수로 JPX·PDF 색 키를 검사하고 기존 명시·소프트 마스크에 JPX와 압축 샘플을 조합한다.
변경 파일: PdfGraphics, PdfImage, PdfIndexedColor, PdfJpxRaster, PdfJpxPdfImageTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 256건 통과, sourcecheck 149개 파일 위반 0건. 내장 알파 모드와 우선순위, 부호 있는 색과 38비트 색 키, 팔레트 및 외부 마스크 교차 배치의 쪽 화소를 검증했다.
미해결 사항: OpenJPEG와 Poppler에서 생성·표시한 실제 JP2 및 JPX PDF를 별도로 대조한다.
다음 작업 번호: P61-05-d6e.

=== P61-05-d6d2 PDF JPEG 2000 색 래스터와 스텐실 (2026-12-13) ===
현재 작업 번호: P61-05-d6d2 완료.
완료한 내용: PDF 치수와 JPEG 2000 기준 격자를 대조해 색·팔레트 또는 1비트 스텐실을 기존 XObject 경로에 연결했다. 원본 성분 복원과 기존 색 변환이 쪽 이미지 작업량 한도를 함께 사용한다.
변경 파일: PdfFile, PdfGraphics, PdfImage, PdfJpxImage, PdfJpxRaster, PdfJpxTileSamples, PdfJpxImageTest, PdfJpxPdfImageTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 251건 통과, sourcecheck 149개 파일 위반 0건. PDF 색 재정의, 팔레트, 좌표, 단색·패턴 스텐실을 쪽 화소에서 확인했다.
미해결 사항: 내장 알파와 색 키 및 외부 마스크 교차 배치 검증은 다음 작업에 남겨 두었다.
다음 작업 번호: P61-05-d6d3.

=== P61-05-d6d1 PDF JPEG 2000 이미지 필터 연결 (2026-12-13) ===
현재 작업 번호: P61-05-d6d1 완료.
완료한 내용: XObject의 마지막 JPXDecode에 도달하기 전에 PDF 스트림 복호화와 선행 필터를 적용한다. JPEG 2000 본문을 원래 컨테이너로 열고 인라인 또는 잘못된 필터 배치를 거부한다.
변경 파일: PdfFilters, PdfFile, PdfJpxFilterTest, PdfCryptFilterTest, PdfImageTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 247건 통과, sourcecheck 147개 파일 위반 0건. 항등 Crypt·Flate 및 개정 4의 명시 AES·Flate 뒤에 있는 JP2를 확인했다.
미해결 사항: JPX 색 래스터와 스텐실을 실제 쪽 그리기에 연결해야 한다.
다음 작업 번호: P61-05-d6d2.

=== P61-05-d6c4 PDF JPEG 2000 ICC와 색 공간 선택 (2026-12-13) ===
현재 작업 번호: P61-05-d6c4 및 P61-05-d6c 완료.
완료한 내용: 제한·일반 ICC의 헤더와 태그를 검사하고 D50 상대 XYZ를 거쳐 sRGB로 변환한다. 사용할 수 없는 후보는 다음 우선순위로 넘기며 1·3·4채널은 장치 색 대체를 사용한다.
변경 파일: PdfJpxIcc, PdfJpxColor, PdfJpxColorTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 245건 통과, sourcecheck 146개 파일 위반 0건. GRACoL2006 CMYK 5화소는 Little CMS의 상대 색도 결과와 15개 채널 중 14개가 일치했고 나머지 차이는 1이었다.
미해결 사항: PDF 이미지 XObject의 JPXDecode 필터와 알파·마스크를 연결해야 한다.
다음 작업 번호: P61-05-d6d.

=== P61-05-d6c3 PDF JPEG 2000 CIEJab (2026-12-13) ===
현재 작업 번호: P61-05-d6c3 완료.
완료한 내용: CIEJab 코드값을 J와 직교 채도 좌표로 풀고 CIECAM97s 역변환을 적용한다. sRGB 표시의 D65·적응 휘도 16 cd/m²·20% 상대 배경·평균 주변 조건을 사용한다.
변경 파일: PdfJpxJab, PdfJpxColor, PdfJpxColorTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 244건 통과, sourcecheck 145개 파일 위반 0건. CIE 수치 예의 중립색 및 유채색 XYZ 2개와 독립 정변환한 RGB 및 부호 있는 샘플을 대조했다.
미해결 사항: 제한·일반 ICC 읽기와 우선순위에 따른 색 공간 대체가 남았다.
다음 작업 번호: P61-05-d6c4.

=== P61-05-d6c2 PDF JPEG 2000 CIELab·ROMM RGB·CMYK (2026-12-13) ===
현재 작업 번호: P61-05-d6c2 완료.
완료한 내용: CIELab의 기본 또는 명시 범위·오프셋과 표준 또는 색온도 조명체를 쓰고, ROMM RGB 계조·D50 및 CMYK 표시 변환을 연결한다.
변경 파일: PdfJpxLab, PdfJpxRommColor, PdfJpxColor, PdfJpxColorTest, PdfCalibratedColor, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 242건 통과, sourcecheck 144개 파일 위반 0건. 별도 계산한 CIELab D50·D65 및 ROMM RGB 참조 값을 대조했다. 7500 K 표본은 CIE 표 데이터 계산값과 채널당 1 이내였다.
미해결 사항: CIEJab와 ICC 후보 선택이 남았다.
다음 작업 번호: P61-05-d6c3.

=== P61-05-d6c1 PDF JPEG 2000 sRGB 계열 색 공간 (2026-12-13) ===
현재 작업 번호: P61-05-d6c1 완료.
완료한 내용: sRGB·회색과 IEC sYCC, PIMA e-sRGB·e-sYCC를 표시 sRGB로 변환한다. 가변 정밀도 및 부호 있는 색차와 축소 표본을 적용한다.
변경 파일: PdfJpxColor, PdfJpxColorTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 240건 통과, sourcecheck 142개 파일 위반 0건. PIMA 7667:2001의 10·12·16비트 중립 패치와 IEC 및 PIMA의 색차 계산 예를 검증했다.
미해결 사항: CIELab, ROMM-RGB, CMYK와 CIEJab·ICC 선택을 적용해야 한다.
다음 작업 번호: P61-05-d6c2.

=== P61-05-d6b4c PDF JPEG 2000 감마와 조회표 역변환 (2026-12-13) ===
현재 작업 번호: P61-05-d6b4c, P61-05-d6b4 및 P61-05-d6b 완료.
완료한 내용: NLT 감마 및 조각 선형표를 성분 역변환 다음에 적용한다. 타일 공통·개별 선언과 명시 해제를 적용하고 최종 부호와 정밀도를 계산한다.
변경 파일: PdfJpxNlt, PdfJpxNltTest, PdfJpxImage, PdfJpxCodestream, PdfJpxGeometry, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 237건 통과, sourcecheck 140개 파일 위반 0건. OpenJPEG 2.5.4 가역 RGB와 독립 계산으로 만든 감마·조회표 참조 샘플 5,145개와 모두 일치했다. MCT 및 NLT 복합 표본은 3개 샘플에서 최대 차이 1이었다.
미해결 사항: PDF에서 사용하는 JPX 내장 ICC와 열거 색 공간을 적용해야 한다.
다음 작업 번호: P61-05-d6c.

=== P61-05-d6b4b PDF JPEG 2000 비가역 배열 역변환 (2026-12-13) ===
현재 작업 번호: P61-05-d6b4b 완료.
완료한 내용: 웨이블릿 입력 성분을 행렬로 합치고 출력 오프셋과 CBD의 부호·정밀도를 적용한다. 입력과 출력 성분 수가 다를 수 있으며 JPX 헤더는 출력 기준으로 검증한다.
변경 파일: PdfJpxImage, PdfJpxGeometry, PdfJpxMctTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 233건 통과, sourcecheck 138개 파일 위반 0건. OpenJPEG 2.5.4의 웨이블릿 출력에 동일한 채널 순열을 적용한 참조의 5,145개 중 5,142개와 일치했고 최대 차이는 1이었다.
미해결 사항: 감마와 조각 선형표의 NLT 역변환을 적용해야 한다.
다음 작업 번호: P61-05-d6b4c.

=== P61-05-d6b4a PDF JPEG 2000 다성분 변환 선언 (2026-12-13) ===
현재 작업 번호: P61-05-d6b4a 완료.
완료한 내용: CBD 출력 깊이, 분할 MCT·MCC와 MCO 단계 선택을 처리한다. 타일마다 행렬·오프셋 재정의나 명시적 변환 해제를 지원한다.
변경 파일: PdfJpxMct, PdfJpxMctTest, PdfJpxCodestream, PdfJpxOptions, PdfJpxGeometry, PdfJpxImage, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 232건 통과, sourcecheck 138개 파일 위반 0건.
미해결 사항: 해석한 다성분 변환을 타일의 실제 화소에 적용하는 단계가 남았다. 배열 변환을 선택한 이미지에는 아직 미지원 오류를 반환한다.
다음 작업 번호: P61-05-d6b4b.

=== P61-05-d6b3 PDF JPEG 2000 JPX 계층 불투명도 (2026-12-13) ===
현재 작업 번호: P61-05-d6b3 완료.
완료한 내용: opct의 직선 및 사전 곱셈 알파는 마지막 채널에서 가져온다. 색 키는 매핑된 채널마다 정밀도와 부호를 적용해 비교하며 CRG의 분수 이동량은 화소 조회에만 적용한다.
변경 파일: PdfJpxContainer, PdfJpxMetadata, PdfJpxCodestream, PdfJpxImage, PdfJpxChannels와 두 시험 클래스, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 229건 통과, sourcecheck 136개 파일 위반 0건.
미해결 사항: JPX의 비가역 다성분 역변환과 NLT 기능을 적용해야 한다.
다음 작업 번호: P61-05-d6b4.

=== P61-05-d6b2 PDF JPEG 2000 파일 내 조각과 교차 참조 (2026-12-13) ===
현재 작업 번호: P61-05-d6b2 완료.
완료한 내용: ftbl·flst에서 mdat 내 첫 코드스트림 조각을 조립한다. cref가 가리키는 머리부·계층 상자를 첫 스트림 앞의 파일 범위에서 복구하고 외부·역순·범위 초과 조각을 거부한다.
변경 파일: PdfJpxContainer, PdfJpxCursor, PdfJpxContainerTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 226건 통과, sourcecheck 136개 파일 위반 0건. 다섯 조각에 저장한 OpenJPEG 2.5.4 가역 RGB의 5,145개 샘플이 참조와 일치했다.
미해결 사항: 계층의 opct 불투명도 방식과 색 키를 적용해야 한다.
다음 작업 번호: P61-05-d6b3.

=== P61-05-d6b1 PDF JPEG 2000 첫 JPX 합성 계층 (2026-12-13) ===
현재 작업 번호: P61-05-d6b1 완료.
완료한 내용: JPX의 첫 코드스트림과 첫 합성 계층을 선택한다. 개별 스트림의 이미지·팔레트와 계층의 색 그룹·채널을 공통 머리부 위에 적용하고 단일 코드스트림 등록을 확인한다.
변경 파일: PdfJpxContainer, PdfJpxContainerTest, PdfJpxPacketRoutingTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 224건 통과, sourcecheck 136개 파일 위반 0건.
미해결 사항: 첫 코드스트림 자체 또는 머리부 참조가 조각으로 나뉜 경우를 해석해야 한다.
다음 작업 번호: P61-05-d6b2.

=== P61-05-d6a2 PDF JPEG 2000 색·알파 샘플 채널 (2026-12-13) ===
현재 작업 번호: P61-05-d6a2 및 P61-05-d6a 완료.
완료한 내용: 컬러 연관으로 채널을 정렬하고 원래 성분 격자와 정밀도에 맞춰 직접·팔레트 샘플을 조회한다. 공통 불투명도의 연관과 사전 곱셈을 구분한다.
변경 파일: PdfJpxChannels, PdfJpxChannelsTest와 시험 공용 메서드 두 개, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 222건 통과, sourcecheck 136개 파일 위반 0건. OpenJPEG 2.5.4 RGBA 및 팔레트 JP2의 각 32개 샘플과 일치했다.
미해결 사항: JPX 첫 합성 계층의 상자와 연결 조각을 읽어야 한다.
다음 작업 번호: P61-05-d6b1.

=== P61-05-d6a1 PDF JPEG 2000 컨테이너 색과 팔레트 (2026-12-13) ===
현재 작업 번호: P61-05-d6a1 완료.
완료한 내용: colr 후보를 부호 있는 우선순위와 근사 등급으로 정렬한다. pclr·cmap·cdef의 가변 정밀도 값과 성분·채널 연결을 검증한다.
변경 파일: PdfJpxMetadata, PdfJpxContainer, PdfJpxMetadataTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 219건 통과, sourcecheck 134개 파일 위반 0건. OpenJPEG 2.5.4 RGBA 및 팔레트 입력에서 색 선언·채널 역할·팔레트 행을 확인했다.
미해결 사항: 메타데이터를 샘플과 실제 색·알파 채널에 연결해야 한다.
다음 작업 번호: P61-05-d6a2.

=== P61-05-d5c PDF JPEG 2000 전체 성분 복원 (2026-12-13) ===
현재 작업 번호: P61-05-d5c 및 P61-05-d5 완료.
완료한 내용: 가역·비가역 성분 역변환과 DC 레벨 복구를 적용하고 타일에서 원래 정밀도·간격의 성분 평면을 조립한다. 부호 있는 샘플과 38비트 정밀도, 성분 간 격자 호환을 검증한다.
변경 파일: PdfJpxImage, PdfJpxTileSamples, PdfJpxImageTest, PdfJpxTileSamplesTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 216건 통과, sourcecheck 132개 파일 위반 0건. OpenJPEG 2.5.4의 다중 타일 RCT 5,145개 샘플과 가역 16비트 회색 323개가 일치했고, ICT 5,145개 중 4개만 값 1 차이였다.
미해결 사항: 컨테이너의 채널·색·불투명도와 PDF XObject 처리를 연결해야 한다.
다음 작업 번호: P61-05-d6a.

=== P61-05-d5b2 PDF JPEG 2000 다중 해상도 타일 합성 (2026-12-13) ===
현재 작업 번호: P61-05-d5b2 및 P61-05-d5b 완료.
완료한 내용: 코드 블록의 서브밴드 계수를 짝홀 위치에 배치하고 행·열 웨이블릿을 낮은 해상도부터 적용한다. 복원 작업량과 성분 샘플 저장량을 제한한다.
변경 파일: PdfJpxTileSamples, PdfJpxTileSamplesTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 213건 통과, sourcecheck 130개 파일 위반 0건. OpenJPEG 2.5.4 비영 원점·다중 타일 표본의 가역 8·16비트 샘플 1,359개가 일치했다. 비가역 두 표본의 최대 차이는 8비트 값 1이었다.
미해결 사항: 성분 역색 변환·DC와 전체 이미지 샘플 저장을 연결해야 한다.
다음 작업 번호: P61-05-d5c.

=== P61-05-d5b1 PDF JPEG 2000 1차원 웨이블릿 합성 (2026-12-13) ===
현재 작업 번호: P61-05-d5b1 완료.
완료한 내용: 교차 배치한 저주파·고주파 계수에 가역 5/3 또는 비가역 9/7을 적용한다. 대칭 확장, 정수 내림, 짝홀과 한 샘플 조건을 처리한다.
변경 파일: PdfJpxInverseWavelet, PdfJpxInverseWaveletTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 211건 통과, sourcecheck 128개 파일 위반 0건. T.800 표 J.2의 저주파·고주파 9/7 임펄스를 짝수와 홀수 원점에서 확인했다.
미해결 사항: 서브밴드에서 전체 2차원 타일 성분을 연결하고 복원해야 한다.
다음 작업 번호: P61-05-d5b2.

=== P61-05-d5a PDF JPEG 2000 서브밴드 역양자화 (2026-12-13) ===
현재 작업 번호: P61-05-d5a 완료.
완료한 내용: 가역 정수 및 스칼라 유도·직접 양자화에서 크기 평면 수와 서브밴드 계수의 단계 값을 계산한다. 변환과 양자화 선택이 맞지 않으면 진단한다.
변경 파일: PdfJpxDequantization, PdfJpxOptions, PdfJpxDequantizationTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 208건 통과, sourcecheck 126개 파일 위반 0건. OpenJPEG 2.5.4 무분해 9/7 회색 두 표본에서 참조 샘플이 각각 609개 일치했다.
미해결 사항: 웨이블릿 단계별 합성 및 성분 역변환이 남았다.
다음 작업 번호: P61-05-d5b1.

=== P61-05-d4c2b PDF JPEG 2000 Maxshift ROI (2026-12-13) ===
현재 작업 번호: P61-05-d4c2b, P61-05-d4c2, P61-05-d4c와 P61-05-d4 완료.
완료한 내용: 성분별 RGN을 주·타일 머리부 우선순위로 적용한다. 하위 생략 평면을 별도 이동량으로 보관하고 ROI·배경의 부호 있는 계수와 중점을 복구한다.
변경 파일: PdfJpxOptions, PdfJpxCodestream, PdfJpxTagTree, PdfJpxPackets, PdfJpxBlockDecoder, 관련 시험 세 개, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 204건 통과, sourcecheck 124개 파일 위반 0건. OpenJPEG 2.5.4에서 생성한 RGN 크기 3·9·37·100·255의 표본마다 원래 무분해 회색 계수 609개와 일치했다.
미해결 사항: 서브밴드 역양자화와 웨이블릿 합성이 남았다. Pillow의 OpenJPEG 디코더는 RGN 37·100·255 표본을 열지 못해 해당 참조는 원래 비트맵의 계수와 직접 대조했다.
다음 작업 번호: P61-05-d5a.

=== P61-05-d4c2a PDF JPEG 2000 예측 가능 종료 (2026-12-13) ===
현재 작업 번호: P61-05-d4c2a 완료.
완료한 내용: 확실히 종료된 MQ 부호어의 소비 바이트 범위를 검증한다. 원시 부호어는 가상 비트 사용을 금지하고 0부터 시작하는 교대 패딩과 마지막 FF의 추가 패딩을 확인한다. 중간 계층에서 끊긴 부호어에는 종료 검사를 적용하지 않는다.
변경 파일: PdfMqDecoder, PdfJpxRawDecoder, PdfJpxBlockDecoder, PdfJpxBlockDecoderTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 201건 통과, sourcecheck 124개 파일 위반 0건. OpenJPEG 2.5.4 무분해 모드 16·63에서 표본당 계수 609개 일치. 고정 커밋 a2ae695c의 Maven 전체 검증 5,898건 통과, 실패 0건, 건너뜀 32건.
미해결 사항: RGN Maxshift를 적용한 ROI와 배경 계수의 위상 복원이 남았다.
다음 작업 번호: P61-05-d4c2b.

=== P61-05-d4c1 PDF JPEG 2000 원시 패스와 문맥 재설정 (2026-12-13) ===
현재 작업 번호: P61-05-d4c1 완료.
완료한 내용: 선택 우회의 원시 비트 및 부호를 해석하고 MQ 재설정, 정리 패스의 1010 표시와 채움 비트를 검증한다.
변경 파일: PdfJpxRawDecoder, PdfJpxBlockDecoder, PdfJpxBlockDecoderTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 200건 통과, sourcecheck 124개 파일 위반 0건. OpenJPEG 2.5.4 무분해 모드 1·2·5·32·47의 표본당 609개 계수 일치.
미해결 사항: 예측 가능 종료와 ROI Maxshift 처리가 남았다.
다음 작업 번호: P61-05-d4c2.

=== P61-05-d4b PDF JPEG 2000 산술 부호어의 계수 복원 (2026-12-13) ===
현재 작업 번호: P61-05-d4b 완료.
완료한 내용: 정리·유의성 전파·크기 보정의 MQ 결정을 네 행 줄무늬 순서에 적용한다. 재구성 중점과 부호를 보존하고 세그먼트와 크기 평면의 일관성을 검증한다.
변경 파일: PdfJpxBlockDecoder, PdfJpxBlockDecoderTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 198건 통과, sourcecheck 123개 파일 위반 0건. OpenJPEG 2.5.4 무분해 가역 표본의 모드 0·4·8·12에서 표본당 계수 609개가 일치했다.
미해결 사항: 원시 산술 우회, 문맥 재설정, 종료 및 ROI를 적용해야 한다.
다음 작업 번호: P61-05-d4c1.

=== P61-05-d4a PDF JPEG 2000 코드 블록 문맥 (2026-12-13) ===
현재 작업 번호: P61-05-d4a 완료.
완료한 내용: 서브밴드별 유의성과 가로·세로 부호 예측, 첫·후속 크기 보정 문맥을 계산한다. 수직 인과 설정에서 다음 줄무늬의 샘플을 배제하고 MQ 초기 확률을 맞춘다.
변경 파일: PdfJpxBlockContexts, PdfJpxBlockContextsTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 196건 통과, sourcecheck 121개 파일 위반 0건. ITU-T T.800 표 D.1의 네 서브밴드에 대해 가능한 45개 이웃 개수의 조합을 대조했다.
미해결 사항: 문맥을 순회하며 산술 부호를 계수로 복원하는 패스를 구현해야 한다.
다음 작업 번호: P61-05-d4b.

=== P61-05-d3d3b PDF JPEG 2000 PLT 패킷 길이 검증 (2026-12-13) ===
현재 작업 번호: P61-05-d3d3b, P61-05-d3d3, P61-05-d3d와 P61-05-d3 완료.
완료한 내용: PLT 길이 목록을 조각 번호로 읽고 소비한 패킷 바이트와 대조한다. PPT에서 빈 본문과 앞서 선언한 머리부를 해당 타일 부분에 연결하고 잘린·중복·누락 길이를 거부한다.
변경 파일: PdfJpxPacketLengths, PdfJpxPackets, PdfJpxPacketRoutingTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 193건 통과, sourcecheck 119개 파일 위반 0건. OpenJPEG 2.5.4 산술 우회·개별 종료·SOP·EPH 포함 인라인 타일 54개와 PPM·PPT 변형 24개를 읽었다.
미해결 사항: 산술 및 원시 부호어에서 서브밴드 계수 복원이 남았다.
다음 작업 번호: P61-05-d4a.

=== P61-05-d3d3a PDF JPEG 2000 부호어 세그먼트 분할 (2026-12-13) ===
현재 작업 번호: P61-05-d3d3a 완료.
완료한 내용: 개별 패스 종료와 선택적 산술 우회에 맞춰 코드 블록의 부호어를 나눈다. 품질 계층 경계에서 기존 부호어가 이어질 때 그 바이트와 패스 수를 보존한다.
변경 파일: PdfJpxPackets, PdfJpxPacketsTest, PdfJpxPacketRoutingTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 191건 통과, sourcecheck 118개 파일 위반 0건. OpenJPEG 2.5.4 네 가지 코드 블록 모드의 타일 부분 48개에서 PLT 패킷 경계 288건이 일치했다.
미해결 사항: PLT 표 자체 및 PPT에서의 패킷 경계 대조가 남았다.
다음 작업 번호: P61-05-d3d3b.

=== P61-05-d3d2b PDF JPEG 2000 타일 부분 패킷 연결 (2026-12-13) ===
현재 작업 번호: P61-05-d3d2b 및 P61-05-d3d2 완료.
완료한 내용: 타일 부분에서 인라인·PPM·PPT의 머리부와 본문을 연결한다. SOP 순번과 플래그, EPH 위치, 머리부 조각 및 타일 부분의 바이트 경계를 검증한다.
변경 파일: PdfJpxPackets, PdfJpxProgression, PdfJpxPacketRoutingTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 189건 통과, sourcecheck 118개 파일 위반 0건. PPM·PPT 입력 24개에서 원래 부호어 바이트가 일치했고 인라인 타일 34개를 읽었다.
미해결 사항: 개별 패스 종료, 선택적 산술 우회의 세그먼트 분할 및 PLT 대조가 남았다.
다음 작업 번호: P61-05-d3d3a.

=== P61-05-d3d2a PDF JPEG 2000 코드 블록 기여분 (2026-12-13) ===
현재 작업 번호: P61-05-d3d2a 완료.
완료한 내용: 패킷에서 새 코드 블록의 포함·0 평면 태그 트리를 읽고 기존 코드 블록의 Lblock을 계층 간 유지한다. 기본 MQ 부호어의 여러 패킷 조각을 본문에서 추출한다.
변경 파일: PdfJpxPackets, PdfJpxPacketsTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 186건 통과, sourcecheck 117개 파일 위반 0건. OpenJPEG 2.5.4 다섯 진행 순서의 PLT 및 개별 패킷 경계 총 3,060개가 일치했다. POC 두 표본과 16비트·비가역 스트림도 읽었다.
미해결 사항: 타일 부분별 인라인·PPM·PPT 선택과 SOP·EPH, 여러 부호어 세그먼트가 남았다.
다음 작업 번호: P61-05-d3d2b.

=== P61-05-d3d1 PDF JPEG 2000 외부 패킷 머리부 (2026-12-13) ===
현재 작업 번호: P61-05-d3d1 완료.
완료한 내용: PPM과 PPT의 조각을 머리부별 색인 순으로 연결한다. PPM 타일 부분별 크기와 전체 대응을 검증하고 PPT가 앞선 타일 부분에서 선언된 위치를 보존한다.
변경 파일: PdfJpxPacketHeaders, PdfJpxCursor, PdfJpxPacketHeadersTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 184건 통과, sourcecheck 115개 파일 위반 0건. PPM·PPT 변형 24개에서 옮긴 머리부 바이트가 일치했다. OpenJPEG 2.5.4는 그중 22개를 원본 값으로 복원했다.
미해결 사항: 패킷 포함 정보와 본문 연결이 남았다. OpenJPEG는 본문이 전혀 없는 1화소 표본의 PPM·PPT 두 변형에서 오류를 반환했다. 두 표본의 머리부 바이트는 확인했다.
다음 작업 번호: P61-05-d3d2.

=== P61-05-d3c2 PDF JPEG 2000 패킷 진행 변경 (2026-12-13) ===
현재 작업 번호: P61-05-d3c2 및 P61-05-d3c 완료.
완료한 내용: 주 머리부 및 타일 부분의 POC 볼륨과 우선순위를 적용하고 이미 배치한 프리싱트 계층을 건너뛴다. 타일 부분에 도달하기 전에 선언된 볼륨의 패킷만 사용할 수 있게 경계를 보존한다.
변경 파일: PdfJpxProgression, PdfJpxProgressionTest, PdfJpxCodestreamTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 181건 통과, sourcecheck 113개 파일 위반 0건. 주 POC 및 타일 부분 POC 표본에서 각각 72개 순서가 일치했다. OpenJPEG 2.5.4가 양쪽의 143개 화소를 원본과 동일하게 복원했다.
미해결 사항: PPM·PPT 머리부 집합과 코드 블록 부호어의 경계 처리가 남았다.
다음 작업 번호: P61-05-d3d1.

=== P61-05-d3c1 PDF JPEG 2000 기본 패킷 진행 순서 (2026-12-13) ===
현재 작업 번호: P61-05-d3c1 완료.
완료한 내용: COD의 LRCP·RLCP·RPCL·PCRL·CPRL 순서에 따라 타일의 품질 계층과 프리싱트 좌표를 계산한다. 공간 순서에서 성분의 샘플 주기와 타일 시작 위치를 반영한다.
변경 파일: PdfJpxProgression, PdfJpxProgressionTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 179건 통과, sourcecheck 113개 파일 위반 0건. OpenJPEG 2.5.4 공간 순서 표본당 패킷 612개를 T.800 식에 따라 전체 좌표를 순회하는 별도 검증기와 대조했다.
미해결 사항: POC로 여러 진행 볼륨을 선언하고 타일 부분별로 적용하는 처리가 남았다.
다음 작업 번호: P61-05-d3c2.

=== P61-05-d3b PDF JPEG 2000 패킷 격자 (2026-12-13) ===
현재 작업 번호: P61-05-d3b 완료.
완료한 내용: 기준 격자에서 성분·해상도·서브밴드 영역을 계산하고 프리싱트와 코드 블록을 자른다. 빈 프리싱트와 블록을 구분하고 타일 전체의 패킷 저장량을 제한한다.
변경 파일: PdfJpxPacketGrid, PdfJpxPacketGridTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 176건 통과, sourcecheck 111개 파일 위반 0건. 원점 (3, 5)과 OpenJPEG 2.5.4의 3×2 타일·3계층 표본에서 다섯 진행 순서의 PLT 패킷 수가 타일별로 일치했다.
미해결 사항: 격자 기반 패킷 순회, POC 및 패킷 본문 연결이 남았다.
다음 작업 번호: P61-05-d3c.

=== P61-05-d3a PDF JPEG 2000 패킷 비트와 태그 트리 (2026-12-13) ===
현재 작업 번호: P61-05-d3a 완료.
완료한 내용: 패킷 머리부의 0xFF 뒤 채움 비트와 정렬, 부호화 패스 수 및 Lblock 증가를 읽는다. 한 프리싱트의 태그 트리는 계층과 코드 블록 사이에 하한·확정값을 유지한다.
변경 파일: PdfJpxPacketBits, PdfJpxTagTree, PdfJpxPacketBitsTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 174건 통과, sourcecheck 109개 파일 위반 0건. ITU-T T.800 표 B.5의 두 계층에서 포함·0 평면·패스·길이가 일치했다.
미해결 사항: 타일의 서브밴드·프리싱트와 코드 블록 경계 및 실제 패킷 연결이 남았다.
다음 작업 번호: P61-05-d3b.

=== P61-05-d2 PDF MQ 산술 디코더 (2026-12-13) ===
현재 작업 번호: P61-05-d2 완료.
완료한 내용: JPEG 2000과 JBIG2에서 공유하는 47개 산술 상태와 문맥별 전이, 조건부 교환, 0xFF 뒤 비트 채움과 종료 마커를 구현했다.
변경 파일: PdfMqDecoder, PdfMqDecoderTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 171건 통과, sourcecheck 106개 파일 위반 0건. ITU-T T.88 H.2 표본의 256개 산술 결정이 일치했다. 종료 마커를 제외하도록 바이트 구간을 제한해도 결과가 같았다.
미해결 사항: 패킷 태그 트리와 코드 블록 배치·복원이 남았다.
다음 작업 번호: P61-05-d3a.

=== P61-05-d1b2b PDF JPEG 2000 타일 부분 경계 (2026-12-13) ===
현재 작업 번호: P61-05-d1b2b, P61-05-d1b2, P61-05-d1b와 P61-05-d1 완료.
완료한 내용: SOT·SOD·EOC를 검증하고 타일별 부분의 순서와 데이터 구간을 묶는다. Psot가 0인 마지막 부분과 길이·색인·배치 오류, PPM과 PPT의 혼용을 검증한다.
변경 파일: PdfJpxCodestream, PdfJpxCodestreamTest, PdfJpxGeometryTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 169건 통과, sourcecheck 104개 파일 위반 0건. OpenJPEG 2.5.4 3×2 타일 스트림 및 마지막 Psot를 0으로 바꾼 사본에서 6개 패킷 구간이 일치했다.
미해결 사항: 패킷 머리부와 부호어·샘플의 해석 및 PDF 연동이 남았다.
다음 작업 번호: P61-05-d2.

=== P61-05-d1b2a PDF JPEG 2000 부호화·양자화 설정 (2026-12-13) ===
현재 작업 번호: P61-05-d1b2a 완료.
완료한 내용: COD·COC와 QCD·QCC를 읽고 타일 성분, 타일 공통, 주 머리부 성분, 주 머리부 공통 순으로 적용한다. 프리싱트·코드 블록 지수와 가역·스칼라 양자화 단계 수를 확인한다.
변경 파일: PdfJpxOptions, PdfJpxOptionsTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 167건 통과, sourcecheck 102개 파일 위반 0건. OpenJPEG 2.5.4 가역 RGB·16비트 회색 및 비가역 CPRL 3계층의 사용자 지정 프리싱트와 7개 양자화 단계를 확인했다.
미해결 사항: 타일 부분 경계와 패킷·샘플 복원이 남았다.
다음 작업 번호: P61-05-d1b2b.

=== P61-05-d1b1 PDF JPEG 2000 SIZ 격자 (2026-12-13) ===
현재 작업 번호: P61-05-d1b1 완료.
완료한 내용: SIZ에서 기준 원점, 프레임, 타일 분할과 성분별 샘플 격자를 읽는다. 컨테이너의 치수·깊이와 대조하고 성분 샘플 수·타일 수를 제한한다.
변경 파일: PdfJpxGeometry, PdfJpxGeometryTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 164건 통과, sourcecheck 100개 파일 위반 0건. OpenJPEG 2.5.4 기본 RGB·16비트 회색 입력과 원점 (3, 5), 3×2 타일의 원시 코드스트림을 확인했다.
미해결 사항: 부호화 설정·양자화·타일 부분 경계와 패킷 해석이 남았다.
다음 작업 번호: P61-05-d1b2.

=== P61-05-d1a PDF JPEG 2000 컨테이너 경계 (2026-12-13) ===
현재 작업 번호: P61-05-d1a 완료.
완료한 내용: JP2·JPX의 시그니처와 호환 브랜드, 일반·확장·끝까지의 상자 길이를 읽는다. 이미지 크기와 성분 깊이를 확보하고 연속 또는 원시 코드스트림에 독립 구간을 제공한다.
변경 파일: PdfJpxCursor, PdfJpxContainer, PdfJpxContainerTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 161건 통과, sourcecheck 98개 파일 위반 0건. OpenJPEG 2.5.4로 만든 31×23 RGB JP2·원시 코드스트림과 17×19 16비트 회색 JP2의 머리부·코드스트림 위치를 확인했다.
미해결 사항: SIZ·COD·QCD 등 코드스트림 매개변수, 타일 패킷과 샘플 복원, PDF 색·알파 통합이 남았다.
다음 작업 번호: P61-05-d1b.

=== P61-05-c5c2 PDF CCITT 비압축 확장과 인라인 종료 (2026-12-13) ===
현재 작업 번호: P61-05-c5c2, P61-05-c5c, P61-05-c5 및 P61-05-c 완료.
완료한 내용: T.4·T.6 비압축 확장에서 원본 화소와 복귀 태그를 읽고 T.6의 행 경계를 잇는다. 인라인 팩스의 실제 종료 위치와 진행하지 않는 부호의 연산 한도를 검증한다.
변경 파일: PdfFax, PdfFaxTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 및 PDF Maven 검증 158건 통과, sourcecheck 95개 파일 위반 0건. 팩스 압축의 독립 TIFF 참조 결과는 P61-05-c5b에 기록했다.
미해결 사항: JPX, JBIG2 및 일반 투명도 그룹을 구현한다.
다음 작업 번호: P61-05-d.

=== P61-05-c5c1 PDF CCITT 손상 행 복구 (2026-12-13) ===
현재 작업 번호: P61-05-c5c1 완료.
완료한 내용: EOL을 사용하는 G3에서 손상 허용량 안에 있으면 다음 EOL로 다시 맞춘다. 첫 손상은 앞의 정상 행을 복사하고 첫 행이나 연속 손상은 흰색으로 대체한다. 대체한 행은 다음 2차원 행의 기준으로 사용한다.
변경 파일: PdfFax, PdfFaxBits, PdfFaxTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 155건 통과, sourcecheck 95개 파일 위반 0건. P61-05-c4b 고정 사본(0b970a60)의 Maven 데스크톱 배포·비디오 전체 시험에서 5,853건 통과, 0건 실패, 32건 건너뜀 및 BUILD SUCCESS.
미해결 사항: CCITT 비압축 모드와 인라인 종료를 검증한다.
다음 작업 번호: P61-05-c5c2.

=== P61-05-c5b PDF CCITT 2차원 팩스 행 (2026-12-13) ===
현재 작업 번호: P61-05-c5b 완료.
완료한 내용: K의 부호로 G3 혼합과 G4를 선택한다. 직전 행의 전환 위치에서 통과·수평·수직 모드를 해석하고 혼합 행 태그와 RTC·EOFB를 처리한다.
변경 파일: PdfFax, PdfFaxBits, PdfFaxTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 154건 통과, sourcecheck 95개 파일 위반 0건. TIFF에서 추출한 G3 혼합·G4 독립 스트립의 각각 2,263화소가 원본 래스터와 일치했다.
미해결 사항: 비압축 코드 확장, 손상 행 허용과 인라인 CCITT의 추가 검증이 남았다.
다음 작업 번호: P61-05-c5c.

=== P61-05-c5a PDF CCITT 1차원 팩스 행 (2026-12-13) ===
현재 작업 번호: P61-05-c5a 완료.
완료한 내용: CCITTFax에서 T.4 흑백 종단·보충 부호를 적용한다. 행의 EOL·바이트 정렬, RTC, 출력 비트 극성과 행 폭·입력 길이를 검증한다.
변경 파일: PdfFax, PdfFaxBits, PdfFaxCodes, PdfFilters, PdfFaxTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 152건 통과, sourcecheck 95개 파일 위반 0건. 코드표 195개 항목을 ITU-T 원본 표와 대조했다. Poppler 26.11.0의 144 DPI에서 Group 3 시험 문서의 9개 표본이 일치했다.
미해결 사항: 2차원 행, 혼합 G3, G4 종료, 비압축 확장과 손상 행 복구를 구현한다.
다음 작업 번호: P61-05-c5b.

=== P61-05-c4b PDF DCT 색 변환과 CMYK·YCCK (2026-12-13) ===
현재 작업 번호: P61-05-c4b 및 P61-05-c4 완료.
완료한 내용: APP14가 우선하고 표식이 없으면 ColorTransform 또는 성분 수에 따른 기본값을 사용한다. YCCK의 처음 세 성분을 복원하고 K를 보존하며 PDF Decode에서 극성을 적용한다. 2성분 DCT는 DeviceN 농도 함수에 연결한다.
변경 파일: PdfJpeg, PdfDctColorTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 148건 통과, sourcecheck 91개 파일 위반 0건. Poppler 26.11.0과 RGB 표본 9곳이 일치했다. YCCK와 동일한 비압축 CMYK를 별도로 비교해 색 변환 차이를 확인했다.
미해결 사항: CCITTFax를 연결하고 JPEG 2000·JBIG2 등 후속 디코더를 구현한다.
다음 작업 번호: P61-05-c5.

=== P61-05-c4a PDF DCT 이미지와 JPEG 경계 (2026-12-13) ===
현재 작업 번호: P61-05-c4a 완료.
완료한 내용: 기존 JPEG 성분 해석에서 PDF 이미지의 치수·성분 수와 일치하는 샘플을 얻고 DCT를 마지막 필터로 연결한다. 스캔 및 세그먼트가 끝난 실제 EOI에서 인라인 해석을 재개한다.
변경 파일: JpegDecoder, PdfFile, PdfFilters, PdfGraphics, PdfImage, PdfInlineImage, PdfJpeg, PdfDctTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 145건 및 브라우저 JPEG 회귀 10건 통과, sourcecheck 위반 0건. 진행형 RGB, ASCIIHex·DCT 회색에 역극성 Decode, 메타데이터 내부 가짜 종료 및 잘린 EOI를 검증했다.
미해결 사항: ColorTransform과 APP14에 따른 CMYK·YCCK 및 2성분 출력을 검증하고 독립 렌더러와 대조한다.
다음 작업 번호: P61-05-c4b.

=== P61-05-c3c PDF 소프트 이미지 마스크와 Matte (2026-12-13) ===
현재 작업 번호: P61-05-c3c 및 P61-05-c3 완료.
완료한 내용: SMask의 DeviceGray를 색 변환 없이 알파로 읽고 Mask보다 우선한다. Matte가 있으면 알파의 원본 정밀도로 Decode 뒤 주 이미지 색을 복원한다. 마스크 격자, 자르기 및 현재 불투명도를 합성에 적용한다.
변경 파일: PdfImage, PdfGraphics, PdfSoftImageMaskTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 142건 통과, sourcecheck 88개 파일 위반 0건. Poppler 26.11.0의 144 DPI에서 파란 Matte로 사전 합성한 문서의 표본 9곳이 모두 일치했다.
미해결 사항: DCT와 CCITTFax를 이미지에 연결하고 JPX·JBIG2 및 일반 투명도 그룹을 구현한다.
다음 작업 번호: P61-05-c4.

=== P61-05-c3b PDF 명시 이미지 마스크와 색 키 (2026-12-13) ===
현재 작업 번호: P61-05-c3b 완료.
완료한 내용: 색 키에서 Decode 전 정수 성분 전부를 검사한다. 명시 스텐실은 별도의 해상도·보간으로 원본과 같은 단위 사각형을 덮고, 장치 타일에서 원본과 합성한다. 중첩 마스크와 직접 순환을 거부한다.
변경 파일: PdfImage, PdfGraphics, PdfMaskedImage, PdfImageMaskTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 138건 통과, sourcecheck 87개 파일 위반 0건. Poppler 26.11.0의 144 DPI에서 명시 마스크·자르기·불투명도와 타일 이음 표본 10곳이 모두 일치했다.
미해결 사항: 이미지 SMask와 Matte 복원을 구현한다.
다음 작업 번호: P61-05-c3c.

=== P61-05-c3a PDF 이미지 스텐실 (2026-12-13) ===
현재 작업 번호: P61-05-c3a 완료.
완료한 내용: ImageMask XObject와 인라인 이미지를 Decode 극성에 따른 현재 채우기 색과 불투명도로 그린다. 패턴 채우기는 표시할 샘플로 자르고 무색 타일 안의 스텐실도 상속 색을 사용한다.
변경 파일: PdfImage, PdfGraphics, PdfImageStencilTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 134건 통과, sourcecheck 85개 파일 위반 0건. Poppler 26.11.0의 144 DPI에서 XObject의 반투명 스텐실, 인라인 역극성 및 그 밖의 표본 11곳이 모두 일치했다.
미해결 사항: 명시 이미지 마스크, 색 범위 키와 SMask·Matte가 남았다.
다음 작업 번호: P61-05-c3b.

=== P61-05-c2b 압축 PDF 인라인 이미지 (2026-12-13) ===
현재 작업 번호: P61-05-c2b 및 P61-05-c2 완료.
완료한 내용: Flate·LZW·RunLength·ASCIIHex·ASCII85 필터의 종료 위치에서 EI를 확인한다. 연속 필터의 DecodeParms·예측 복원과 샘플 길이, 인라인 이미지의 쪽 작업량을 검증한다.
변경 파일: PdfFilters, PdfLzw, PdfInlineImage, PdfInlineImageTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 및 PDF Maven 검증 131건 통과, sourcecheck 84개 파일 위반 0건. Poppler 26.11.0의 144 DPI에서 인라인 ASCII85 이미지와 뒤 연산의 표본 9곳이 일치했다.
미해결 사항: 이미지 마스크·SMask와 인라인에서 쓰이는 DCT·CCITTFax를 후속 항목에서 연결한다.
다음 작업 번호: P61-05-c3.

=== P61-05-c2a 비압축 PDF 인라인 이미지 (2026-12-13) ===
현재 작업 번호: P61-05-c2a 완료.
완료한 내용: BI 사전의 표준 키와 약어를 읽고 ID 다음의 고정 길이 원본 샘플을 EI와 구분한다. 현재 색 공간 리소스를 쓰고 페이지와 폼의 스트림에서 다음 연산을 이어서 처리한다.
변경 파일: PdfContent, PdfGraphics, PdfInlineImage, PdfInlineImageTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 128건 통과, sourcecheck 84개 파일 위반 0건. 본문에 들어 있는 EI와 공백, CR·CRLF, 색인 약어·리소스, 잘리거나 잘못 놓인 종료 토큰을 확인했다.
미해결 사항: 압축 인라인 이미지의 필터 경계와 스텐실 처리가 남았다.
다음 작업 번호: P61-05-c2b.

=== P61-05-c1 PDF 이미지 XObject (2026-12-13) ===
현재 작업 번호: P61-05-c1 완료.
완료한 내용: 행 단위 샘플과 Decode·색 공간을 해석하고 CTM·자르기·불투명도·Interpolate에 맞춰 이미지 XObject를 그린다. 원본 화소·압축과 해제 바이트·쪽 작업량 예산을 적용한다.
변경 파일: PdfImage, PdfContent, PdfGraphics, PdfImageTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 124건 통과, sourcecheck 82개 파일 위반 0건. Poppler 26.11.0과 이미지 위치·반전·클립·반투명 표본 13곳이 일치했다. P61-05-b7c의 고정 커밋 7c413dd5에서는 Maven 데스크톱 배포·비디오 전체 시험 5,815건 통과, 0건 실패, 32건 건너뜀 및 BUILD SUCCESS.
미해결 사항: 인라인 이미지, 이미지 마스크·SMask, DCT·CCITTFax 및 JPX·JBIG2가 남았다.
다음 작업 번호: P61-05-c2.

=== P61-05-b8b PDF 곡면 패치 음영 (2026-12-13) ===
현재 작업 번호: P61-05-b8b 및 P61-05-b8 완료.
완료한 내용: 유형 6·7의 패치 제어점과 변·모서리 색 공유를 읽는다. 장치 배율에 따라 곡면을 분할하고 공유 변은 같은 정점 좌표를 사용한다. 패치 매개변수로 모서리 색을 쌍선형 보간한다.
변경 파일: PdfPatchMesh, PdfTriangleMesh, PdfMeshStream, PdfShading, PdfPatchMeshTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 119건 통과, sourcecheck 80개 파일 위반 0건. Poppler 26.11.0과 네 문서의 동일 위치 각 13곳을 대조했다. 고정색 Coons 패치가 13곳에서 일치했고 나머지 세 문서는 최대 채널 차이가 각각 3, 4, 10이었다.
미해결 사항: 장치 크기가 크거나 급하게 휘는 패치는 분할 상한 때문에 목표 오차를 넘을 수 있다. 다음은 PDF 이미지 처리다.
다음 작업 번호: P61-05-c.

=== P61-05-b8a PDF 삼각형 메시 음영 (2026-12-13) ===
현재 작업 번호: P61-05-b8a 완료.
완료한 내용: 유형 4·5에서 비트 압축 정점, 변 공유, 격자 대각선과 Decode를 해석한다. 색 공간 또는 매개변수를 무게중심 좌표로 보간하고 Indexed 팔레트는 기본 성분으로 펼친다. 각 정점·삼각형·공간 색인의 크기와 쪽 작업량을 제한한다.
변경 파일: PdfMeshStream, PdfTriangleMesh, PdfMeshTest, PdfShading, PdfShadingPattern, PdfIndexedColor, PdfGraphics, PdfPattern, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 115건 통과, sourcecheck 78개 파일 위반 0건. 8비트 정렬 시험의 13개 화소에서 Poppler 26.11.0과의 최대 채널 차이가 12였고 압축 폭을 바꾼 추가 시험의 차이도 상세 진행 문서에 기록했다.
미해결 사항: 유형 6·7의 곡면 패치와 공유 변을 구현한다.
다음 작업 번호: P61-05-b8b.

=== P61-05-b7c PDF 음영 패턴 (2026-12-13) ===
현재 작업 번호: P61-05-b7c 및 P61-05-b7 완료.
완료한 내용: 음영과 행렬·내부 불투명도를 패턴 채우기·획에 적용했다. Background를 BBox 바깥까지 유지하고 합성된 패턴에 호출자의 불투명도를 적용한다.
변경 파일: PdfGraphics, PdfPattern, PdfPatternSource, PdfShading, PdfShadingPattern, PdfShadingPatternTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB 회귀 및 PDF Maven 검증 110건 통과, sourcecheck 75개 파일 위반 0건. Poppler 26.11.0과 동일 위치 13곳 중 10곳이 채널 차이 1 이내였다. 배경과 알파가 함께 적용되는 3곳의 차이는 상세 진행 문서에 기록했다.
미해결 사항: 메시 음영과 투명도 관련 나머지 ExtGState 항목이 남았다.
다음 작업 번호: P61-05-b8.

=== P61-05-b7b PDF 원 음영 (2026-12-13) ===
현재 작업 번호: P61-05-b7b 완료.
완료한 내용: 유형 3의 움직이는 중심과 반경에서 샘플을 지나는 보간 원을 구해 가장 큰 유효 매개변수의 색을 사용한다. 양끝의 연장과 반경 0·접하는 원의 일차 해를 처리한다.
변경 파일: PdfShading, PdfRadialShadingTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 108건 통과, sourcecheck 72개 파일 위반 0건. Poppler 26.11.0의 144 DPI와 같은 물리 위치 21곳을 비교해 20곳이 일치했다. 공동 접점 한 곳에서 제품은 마지막 원의 파랑, Poppler는 배경을 사용했다.
미해결 사항: 음영을 PatternType 2에 연결하고 패턴 Background와 ExtGState를 적용한다.
다음 작업 번호: P61-05-b7c.

=== P61-05-b7a PDF 함수 기반·축 방향 음영 (2026-12-13) ===
현재 작업 번호: P61-05-b7a 완료.
완료한 내용: sh의 유형 1·2를 색 공간과 한 개 또는 성분별 함수로 평가한다. 함수 행렬·현재 CTM·축 투영, 끝 확장, BBox·현재 자르기, 샘플·메모리 예산을 적용한다.
변경 파일: PdfShading, PdfShadingFunctions, PdfShadingTest, PdfContent, PdfGraphics, PdfColorSpace, ICC·농도 및 함수 추정값, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 105건 통과, sourcecheck 71개 파일 위반 0건. 다성분 그라데이션, 부분 화소, 확장·색 상태·잘못된 정의와 과대 작업을 검증했다. P61-05-b6b 커밋 8128c296의 고정 사본에서 Maven 데스크톱 배포·비디오 전체 검증 5,804건 통과, 0건 실패, 32건 건너뜀 및 BUILD SUCCESS.
미해결 사항: 원 음영과 음영 패턴, 메시 음영이 남았다.
다음 작업 번호: P61-05-b7b.

=== P61-05-b6c PDF 밀집 패턴 이미지 타일 (2026-12-13) ===
현재 작업 번호: P61-05-b6c 및 P61-05-b6 완료.
완료한 내용: 정수 화소 격자의 겹치지 않는 작은 셀을 장치 좌표에서 ARGB 이미지로 한 번 그려 반복한다. 회전·반전과 외부 자르기·투명도를 배치에 적용한다.
변경 파일: PdfPattern, PdfGraphics, PdfPatternTextureTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 101건 통과, sourcecheck 68개 파일 위반 0건. 희소·밀집·회전·무색 쪽의 공통 영역 전체를 대조했다. Poppler 26.11.0 72 DPI 기준 세 쪽 280,768화소 가운데 280,609개가 같았으며 나머지 채널 차이의 최대값은 32였다.
미해결 사항: 비직교 격자·비정수 간격·겹치는 셀은 기존 벡터 반복 한도를 사용한다. 음영과 그 패턴 연결이 남았다.
다음 작업 번호: P61-05-b7.

=== P61-05-b6b PDF 무색 타일과 패턴 획 (2026-12-13) ===
현재 작업 번호: P61-05-b6b 완료.
완료한 내용: Pattern 기본 공간의 색으로 무색 스텐실을 칠하고 각 타일과 중첩 폼의 색 변경을 막는다. 획의 외곽선 및 1화소 세선에 패턴을 적용한다.
변경 파일: PdfPattern, PdfColorSpace, PdfGraphics, PdfPatternStencilTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 99건 통과, sourcecheck 67개 파일 위반 0건. RGB 스텐실·투명도, 중첩 폼, 획·세선·상태 복원, 색 연산·상태 오류를 확인했다.
미해결 사항: 촘촘한 반복에서 한 셀을 재사용하는 경로를 구현한다. 이미지 스텐실은 P61-05-c, 겹침·혼합 투명도는 P61-05-f에서 처리한다.
다음 작업 번호: P61-05-b6c.

=== P61-05-b6a PDF 색 있는 타일 (2026-12-13) ===
현재 작업 번호: P61-05-b6a 완료.
완료한 내용: 색 있는 타일 패턴을 명명 리소스로 선택해 페이지·폼의 초기 좌표에서 반복한다. Matrix와 BBox, 부호 있는 간격, 선택적 콘텐츠 및 셀 참조 예산을 적용한다.
변경 파일: PdfPattern, PdfContent, PdfGraphics, PdfGraphicsState, PdfColorSpace, PdfIndexedColor, PdfIccColor, PdfPatternTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 96건 통과, sourcecheck 66개 파일 위반 0건. 쪽의 사용자 CTM, 폼 CTM, 셀 BBox·틈, 숨긴 구역, 색 상태 복원, 재귀 및 과대 반복을 확인했다.
미해결 사항: 무색 셀과 패턴 획, 촘촘한 반복의 타일 이미지, 음영 패턴이 남았다.
다음 작업 번호: P61-05-b6b.

=== P61-05-b5b PDF 별색과 DeviceN 농도 (2026-12-13) ===
현재 작업 번호: P61-05-b5b 및 P61-05-b5 완료.
완료한 내용: Separation·DeviceN의 초기 농도와 합성 화면의 대체 함수를 적용하고 None·All 색소를 처리한다. Indexed의 기본 공간으로도 사용할 수 있게 연결했다.
변경 파일: PdfTintColor, PdfColorSpace, PdfGraphics, PdfTintColorTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 93건 통과, sourcecheck 64개 파일 위반 0건. 유형 2·4 농도, 순서·클립과 None 성분 유지, All·None, 투명 경로의 자르기 및 잘못된 선언을 화소와 오류 유형으로 확인했다.
미해결 사항: NChannel은 합성 출력의 대체 변환을 적용한다. 별도 분판·혼합 전달은 이 표시 경로에 포함되어 있지 않다. 다음으로 타일 패턴을 구현한다.
다음 작업 번호: P61-05-b6.

=== P61-05-b5a PDF 색인 팔레트 (2026-12-13) ===
현재 작업 번호: P61-05-b5a 완료.
완료한 내용: Indexed의 문자열·필터 스트림 팔레트를 읽고 색인을 반올림·클립한 뒤 각 샘플을 기본 색 공간의 성분 범위로 변환한다.
변경 파일: PdfIndexedColor, PdfColorSpace, PdfIndexedColorTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 90건 통과, sourcecheck 62개 파일 위반 0건. DeviceRGB와 Flate Lab 팔레트, 초기 색인, 경계, 획, 손상 표와 중첩 Indexed 거부를 확인했다.
미해결 사항: 별색과 DeviceN은 P61-05-b5b에서 팔레트의 기본 색 공간에도 연결한다. 이미지 색인과 이미지용 Decode는 P61-05-c 소관이다.
다음 작업 번호: P61-05-b5b.

=== P61-05-b4b PDF ICC와 장치 기본 색 공간 (2026-12-13) ===
현재 작업 번호: P61-05-b4b 및 P61-05-b4 완료.
완료한 내용: ICCBased에서 브라우저의 행렬·TRC RGB 및 Gray 프로파일 변환을 쓰고 지원 범위 밖에서는 Alternate 또는 성분 수에 따른 대체 공간을 사용한다. DefaultGray·DefaultRGB·DefaultCMYK 치환을 명시·암시 장치 선택 및 폼 리소스에 적용한다.
변경 파일: PdfColorSpace, PdfCalibratedColor, PdfIccColor, PdfGraphics, PdfIccColorTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB에서 PDF 회귀 87건 통과, sourcecheck 60개 파일 위반 0건. JRE 회색 ICC, 잘린·미지원 프로파일과 대체, 범위 클립, 기본 CMYK 초기값, 폼 리소스 범위와 치환 순환을 확인했다.
미해결 사항: CMYK·Lab ICC와 LUT 프로파일은 Alternate 경로로 표시한다. Indexed·Separation·DeviceN과 농도 변환을 연결한다.
다음 작업 번호: P61-05-b5.

=== P61-05-b4a PDF 보정 CIE 색 공간 (2026-12-13) ===
현재 작업 번호: P61-05-b4a 완료.
완료한 내용: CalGray·CalRGB·Lab의 백색점·검정점, 감마·행렬·성분 범위를 적용하고 브라우저 색 프로파일의 Bradford·sRGB 변환을 공유한다. CalCMYK는 DeviceCMYK로 표시한다.
변경 파일: ColorProfile, PdfColorSpace, PdfCalibratedColor, PdfDeviceColor, PdfGraphics, PdfGraphicsState, PdfColorSpaceTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB PDF 회귀 84건, 브라우저 ColorProfile 회귀 12건 통과, 전체 sourcecheck 5,309개 파일 위반 0건. 선택한 PDF 시험으로 Maven BUILD SUCCESS. 백색·검정, 선형 Lab 분기, 성분 클립, CalRGB의 각 열과 획, 리소스 순환을 확인했다.
미해결 사항: ICCBased 프로파일과 대체 공간, Default 계열 치환을 잇는다.
다음 작업 번호: P61-05-b4b.

=== P61-05-b3 PDF 유형 4 계산 함수 (2026-12-13) ===
현재 작업 번호: P61-05-b3 완료.
완료한 내용: 유형 4의 문법과 조건 블록을 검증하고 정수·실수·불리언 스택에서 산술·비교·논리·비트·스택 연산자를 실행한다. 스트림·중첩·명령·스택·실행 작업량을 제한한다.
변경 파일: PdfCalculatorFunction, PdfCalculatorStack, PdfFunction, PdfCalculatorFunctionTest, AGENTS.md와 진행 문서.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 64 MiB에서 PDF 회귀 81건 통과. sourcecheck 55개 파일 위반 0건. ISO의 DoubleDot 예제, 공식 연산자 목록과 여러 출력의 순서 및 구문·수치 오류와 네 종류의 작업 한도를 확인했다.
미해결 사항: 함수 간접 객체를 확장 색 공간과 음영에서 사용하도록 연결한다.
다음 작업 번호: P61-05-b4.

=== P61-05-b2 PDF 샘플 함수와 비트 표 (2026-12-13) ===
현재 작업 번호: P61-05-b2 완료.
완료한 내용: 유형 0 스트림의 상위 비트 우선 샘플과 성분·축 순서를 처리했다. Encode·Decode, 선형·3차 보간, 표 바이트와 평가 작업량 한도를 적용했다.
변경 파일: PdfSampledFunction, PdfBits, PdfFunction, PdfSampledFunctionTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB에서 PDF 회귀 75건 통과, sourcecheck 52개 파일 위반 0건. mvn -B -o -pl pdf -am -Dtest.filter=swingwebpanel.pdf. verify BUILD SUCCESS. 압축 다차원 표, 12비트 경계, 부호 없는 32비트, 3차 기준 값과 작은 표 대체, 잘림과 과대 조회를 확인했다.
미해결 사항: 유형 4 계산 함수와 그래픽 연산으로의 연결이 남았다.
다음 작업 번호: P61-05-b3.

=== P61-05-b1 PDF 함수의 지수 보간과 구간 연결 (2026-12-13) ===
현재 작업 번호: P61-05-b1 완료.
완료한 내용: PDF 함수 공통 정의역·치역과 유형 2 지수 보간, 유형 3 연결 함수를 구현했다. 간접 정의와 공유 그래프를 읽고 순환과 한도를 적용한다. P61-05-b의 함수·색 공간·패턴·음영을 검증 단위로 나눴다.
변경 파일: PdfFunction, PdfFunctionTest, AGENTS.md와 진행 문서.
검증 결과: JDK 6u45 컴파일 후 JRE 6u45 64 MiB PDF 회귀 71건 통과, sourcecheck 49개 파일 위반 0건. 구간 끝·부호 있는 0·역방향 Encode·출력 성분·정의역·순환을 검증했다. P61-05-a2 커밋 b9bc764e의 고정 사본으로 mvn -B -o -Pdesktop-dist,desktop-video verify 전체 실행 결과 5,763건 통과, 0건 실패, 32건 건너뜀과 BUILD SUCCESS를 기록했다.
미해결 사항: 유형 0과 유형 4 함수, 확장 색 공간과 패턴·음영 그리기가 남았다.
다음 작업 번호: P61-05-b2.

=== P61-05-a4b PDF 선택적 콘텐츠 용도 설정 (2026-12-13) ===
현재 작업 번호: P61-05-a4b, P61-05-a4 및 P61-05-a 완료.
완료한 내용: AS의 보기·인쇄·내보내기 이벤트와 배율·언어·권장 상태를 적용했다. 화면과 출력의 설정을 그리기 호출별로 해석하고 세 종류의 PDF 텍스트 문자열 인코딩에서 언어를 읽는다.
변경 파일: PdfOptionalContent, PdfPageRenderer, PdfDocEncoding, PdfOptionalContentTest, AGENTS.md와 진행 문서.
검증 결과: JDK 6u45 컴파일 후 JRE 6u45 64 MiB에서 PDF 회귀 68건 통과. sourcecheck 47개 파일 위반 0건. 배율 경계, 정확·선호 부분 언어 일치, 같은 이벤트의 복합 조건, 인쇄·내보내기 뒤 화면 상태와 문자열 인코딩 세 가지를 확인했다.
미해결 사항: P62에서 인쇄 컨트롤러가 PDF의 Print 이벤트로 그리도록 연결한다. 기본 뷰어에는 사용자 이름·직함·소속 입력이 없어 User 조건에 일치하는 가시성 권장 상태가 없다.
다음 작업 번호: P61-05-b.

=== P61-05-a4a PDF 선택적 콘텐츠 기본 상태 (2026-12-13) ===
현재 작업 번호: P61-05-a4a 완료.
완료한 내용: 기본 OCProperties 설정과 Intent, OCG·OCMD 정책과 가시성 식을 해석했다. 표시 콘텐츠가 숨겨져도 그래픽 상태와 클립을 적용하고, 숨긴 폼은 읽지 않는다.
변경 파일: PdfOptionalContent, PdfGraphics, PdfPageRenderer, PdfOptionalContentTest, AGENTS.md와 진행 문서.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 64 MiB 회귀 66건 통과. sourcecheck 47개 파일 위반 0건. 정책 네 가지, 중첩 가시성 식, Intent 불일치, 널·삭제 참조, 외부 클립·색, 숨긴 폼과 순환·균형 오류를 확인했다.
미해결 사항: 보기 배율과 로케일, 인쇄·내보내기용 AS 설정을 적용한다.
다음 작업 번호: P61-05-a4b.

=== P61-05-a3 PDF 폼 XObject (2026-12-13) ===
현재 작업 번호: P61-05-a3 완료.
완료한 내용: Do에서 이름을 해석하고 Form XObject의 Matrix와 BBox를 사용해 폼을 그린다. 폼에서 호출자 그래픽 상태를 복사하고 독립된 피연산자와 경로를 사용한다. 구형 폼의 리소스 상속과 폼 순환·중첩 한도를 적용한다.
변경 파일: PdfContent, PdfGraphics, PdfPageRenderer, PdfFormTest, AGENTS.md와 진행 문서.
검증 결과: JDK 6u45 컴파일 후 JRE 6u45 64 MiB에서 PDF 회귀 62건 통과. sourcecheck 45개 파일 위반 0건. 중첩 폼 화소, 외부 클립과 두 BBox, 리소스 우선순위와 구형 상속, 반복 그리기, 호출 상태, 순환, 잘못된 BBox와 33단계 폼 한도를 확인했다.
미해결 사항: 폼과 표시 콘텐츠의 선택적 가시성을 P61-05-a4에서 처리한다. 이미지 XObject와 투명도 그룹은 각각 P61-05-c와 P61-05-f 소관이다.
다음 작업 번호: P61-05-a4.

=== P61-05-a2 PDF 경로와 기본 그래픽 상태 (2026-12-13) ===
현재 작업 번호: P61-05-a2 완료.
완료한 내용: PDF 경로, CTM, 그래픽 상태 저장·복원, 획·채우기·자르기, 기본 장치 색 공간과 ExtGState의 선·불투명도 속성을 Java2D에 연결했다.
변경 파일: PdfGraphics, PdfGraphicsState, PdfDeviceColor, PdfPageRenderer, PdfGraphicsTest, PdfPageContentTest, AGENTS.md와 진행 문서.
검증 결과: JDK 6u45 컴파일 후 JRE 6u45 64 MiB에서 PDF 회귀 58건 통과. sourcecheck 44개 파일 위반 0건. Poppler 26.11.0의 72 DPI 기준과 두 방향에서 32개 화소를 대조해 31개가 일치했고 자르기 바로 바깥 1개에서 채널 최대 32 차이를 확인했다.
미해결 사항: Form XObject와 선택적 콘텐츠를 잇는다. 기본 CMYK는 장치 독립 대체식으로 확인했고 색 프로필은 P61-05-b에서 처리한다.
다음 작업 번호: P61-05-a3.

=== P61-05-a1 PDF 콘텐츠와 쪽 좌표계 (2026-12-13) ===
현재 작업 번호: P61-05-a1 완료.
완료한 내용: 여러 콘텐츠 스트림의 직접 값과 연산자를 읽고 배열 경계를 넘어 피연산자를 이어 준다. 잘라낸 영역과 회전·사용자 단위에 맞춰 Java2D 출력 좌표와 화소 예산을 적용한다.
변경 파일: PdfContent·PdfPageRenderer·PdfObjectReader, PdfPageContentTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45 64 MiB 힙에서 PDF 회귀 54건 통과, sourcecheck 위반 0건. 회전 네 방향의 이미지 폭·높이와 화소, 콘텐츠 순서·순환·잘린 연산자·초과 이미지 크기를 확인했다.
미해결 사항: 실제 그래픽 상태와 경로 및 기본 색상을 해석해 그리기에 연결한다. 인라인 이미지는 P61-05-c에서 바이너리 본문을 처리한다.
다음 작업 번호: P61-05-a2.

=== P61-04-e PDF 표준 보안 종합 검증 (2026-12-13) ===
현재 작업 번호: P61-04-e와 P61-04 완료.
완료한 내용: R2~R6 독립 문서와 Adobe·QPDF 암호화 PDF를 비교하고, 잘못된 암호·중단 후 파일 해제 및 정상 재시도를 추가 검증했다. 콘텐츠 그리기를 하위 작업으로 나눴다.
변경 파일: PdfAesSecurityTest, AGENTS.md·PDF 설계·진행 문서.
검증 결과: JRE 6u45 제한 힙 64 MiB에서 PDF 회귀 51건 통과, 실제 R2~R6 문서의 페이지와 콘텐츠를 확인했다. 데스크톱·비디오 프로필 전체 Maven 회귀를 시작했다.
미해결 사항: 선택형 PDF 엔진의 콘텐츠 해석과 페이지 그리기, P62 뷰어 연결.
다음 작업 번호: P61-05-a1.

=== P61-04-d2 PDF AES-256 R5와 R6 (2026-12-13) ===
현재 작업 번호: P61-04-d2 완료.
완료한 내용: R5와 R6의 사용자·소유자 검증, 파일 키 해제, Perms 권한 검사와 AESV3를 연결했다. Acrobat XI의 O·U에 붙은 추가 바이트를 허용한다.
변경 파일: PdfAesSecurity·PdfSecurity·PdfCryptFilters, PdfAesSecurityTest·PdfFixture, AGENTS.md·PDF 설계·진행 문서.
검증 결과: JRE 6u45 PDF 회귀 50건 통과, sourcecheck 위반 0건. 독립 JCE AES-256 자료로 빈 암호·한글 정규화·소유자 암호·Perms 불일치를 시험했다. 64 MiB에서 QPDF의 R5·R6과 Acrobat XI 문서의 각각 30쪽 및 콘텐츠를 복호화했고, 생성 문서는 Poppler에서도 AES-256으로 열었다.
미해결 사항: R2~R6 제한 힙·취소와 실제 문서의 종합 검증.
다음 작업 번호: P61-04-e.

=== P61-04-d1 PDF SASLprep 암호 전처리 (2026-12-13) ===
현재 작업 번호: P61-04-d1 완료.
완료한 내용: Unicode 3.2 StringPrep 표를 생성하고 PDF 암호의 공백·삭제 매핑, NFKC·보정, 금지 영역·양방향 검사, UTF-8 127바이트 자르기를 구현했다.
변경 파일: PdfPassword·PdfStringprepData·PdfPasswordTest, unicodegen과 두 사용 문서, AGENTS.md·아키텍처·PDF 설계·진행 문서.
검증 결과: Java 6u45 PDF 회귀 47건 통과, sourcecheck 위반 0건. RFC 예제, 한글·호환 문자·미할당 문자·금지 문자·장문과 UTF-16 오류를 확인했다. SASLprep 생성 재실행과 기존 TURN 모드의 생성 결과를 각각 대조했다.
미해결 사항: 전처리를 R5·R6 인증, 파일 암호 키, Perms 검증과 AESV3에 연결한다.
다음 작업 번호: P61-04-d2.

=== P61-04-c PDF R4 암호 필터 (2026-12-13) ===
현재 작업 번호: P61-04-c 완료.
완료한 내용: R4의 V2·AESV2·Identity와 StrF·StmF·EFF·명시 Crypt, 메타데이터·서명 평문 예외, 객체 스트림의 단일 복호화를 연결했다.
변경 파일: PdfCryptFilters·PdfSecurity·PdfFilters·PdfFile, PdfAesTest·PdfCryptFilterTest, AGENTS.md·PDF 설계·진행 문서.
검증 결과: Java 6u45 PDF 회귀 43건 통과, sourcecheck 위반 0건. 독립 JCE 혼합 필터 문서에서 사용자·소유자 암호와 데이터별 암·복호를 대조했다. Poppler 26.11.0이 같은 문서를 AES와 1쪽으로 인식했다.
미해결 사항: R5·R6의 암호 전처리·파일 키·권한 블록 및 AESV3.
다음 작업 번호: P61-04-d1.

=== P61-04-b PDF AES 블록과 CBC (2026-12-13) ===
현재 작업 번호: P61-04-b 완료.
완료한 내용: PDF용 AES-128·256 키 확장과 블록 암·복호, CBC와 IV 및 패딩 검증을 순수 Java로 구현했다.
변경 파일: PdfAes·PdfAesTest, AGENTS.md·PDF 설계·진행 문서.
검증 결과: JRE 6u45 PDF 회귀 41건 통과, sourcecheck 위반 0건. NIST 블록과 다중 CBC 블록 양방향, 독립 JCE AES-128 페이로드, 빈 원문 및 잘못된 패딩·길이를 확인했다.
미해결 사항: 암호화 문서의 R4 필터와 R5·R6 키·암호 전처리에 AES를 연결한다.
다음 작업 번호: P61-04-c.

=== P61-04-a RC4 표준 보안 처리기 (2026-12-13) ===
현재 작업 번호: P61-04-a 완료.
완료한 내용: 표준 보안 처리기 R2·R3의 RC4 40·128비트 암호 확인, PDFDocEncoding 암호, 문자열과 스트림 복호화, 암호화 사전과 xref 평문 예외를 적용한다.
변경 파일: PdfSecurity·PdfDocEncoding·PdfFile·PdfRecovery, PdfRc4SecurityTest, AGENTS.md·PDF 설계·진행 문서.
검증 결과: JRE 6u45 PDF 회귀 38건 통과, sourcecheck 위반 0건. RFC 6229와 JCE 독립 시험, 빈 암호·잘못된 암호·소유자 암호를 확인했다. 64 MiB 힙에서 Adobe 공개본의 756쪽, 목적지 이름 1,689개와 첫 쪽 콘텐츠를 읽었다.
미해결 사항: AES 블록과 CBC, R4~R6 암호 필터와 암호 전처리.
다음 작업 번호: P61-04-b.

=== P61-03-c2 PDF 파일 구조 한도와 중단 (2026-12-13) ===
현재 작업 번호: P61-03-c2, P61-03-c 및 P61-03 완료.
완료한 내용: 파일과 공백 스캔, 스트림 필터·예측기, 쪽과 이름·숫자 트리의 중단 및 메모리 예산을 적용한다. 복구 검색 한도 초과 시 같은 오류를 반환하고 파일을 닫는다.
변경 파일: PdfInput·PdfLexer·PdfFilters·PdfLzw·PdfPredictor·PdfObject·PdfCatalog·PdfTree·PdfXref, PdfBoundsTest, AGENTS.md·PDF 설계·진행 문서.
검증 결과: Maven PDF 회귀 34건 및 JRE 6u45 `-Xmx64m`의 별도 실행 34건 통과, sourcecheck 위반 0건. 22.5 MB Adobe 공개본의 756쪽을 64 MiB 힙으로 열거했다.
미해결 사항: 표준 보안 처리기의 암호 해제와 PDF 그리기.
다음 작업 번호: P61-04-a.

=== P61-03-c1 손상 PDF 교차 참조 복구 (2026-12-13) ===
현재 작업 번호: P61-03-c1 완료.
완료한 내용: startxref 또는 표가 손상된 경우 제한된 범위에서 각 객체와 트레일러를 찾는다. 복구한 표가 유효하면 삭제 정보를 유지하고, 재구성이 필요하면 완결된 객체와 읽을 수 있는 객체 스트림을 쓴다.
변경 파일: PdfRecovery·PdfFile·PdfXref·PdfException·PdfObjectStream, PdfRecoveryTest·PdfXrefStreamTest, AGENTS.md·PDF 설계·진행 문서.
검증 결과: Java 6u45 PDF 회귀 31건 통과, sourcecheck 위반 0건. 잘못된 시작 포인터, 손상된 표와 xref 스트림, 간접 길이, 스트림 안의 객체 모양 데이터를 확인했다.
미해결 사항: 삭제 표 정보가 사라진 경우 물리적 기록을 사용한다. 다음 단계에서 복구 검색·해제 제한과 중단을 제한 힙에서 검증한다.
다음 작업 번호: P61-03-c2.

=== P61-03-b2 LZW와 TIFF·PNG 예측 복원 (2026-12-13) ===
현재 작업 번호: P61-03-b2와 P61-03-b 완료.
완료한 내용: MSB 우선 LZW의 9~12비트 사전, EarlyChange 0·1과 초기화, TIFF 수평 차분 및 PNG 행별 다섯 필터를 구현했다. xref 스트림의 PNG Up 행을 해석한다.
변경 파일: PdfLzw·PdfPredictor·PdfFilters, PdfPredictorTest·PdfXrefStreamTest·PdfFiltersTest, AGENTS.md와 진행 문서.
검증 결과: Java 6u45 PDF 회귀 27건 통과, sourcecheck 위반 0건. LZW 사전 재사용·전환·초기화, TIFF의 비트 묶음과 다중 16비트 성분, PNG 행 태그, 예측된 교차 참조와 손상 입력을 확인했다.
미해결 사항: 손상 xref 복구와 제한 힙·중단의 종합 검증.
다음 작업 번호: P61-03-c1.

=== P61-03-a4 PDF 카탈로그와 문서 트리 (2026-12-13) ===
현재 작업 번호: P61-03-a4와 P61-03-a 완료.
완료한 내용: 카탈로그와 페이지 트리를 읽고 상속 리소스·매체와 표시 영역·회전·사용자 단위를 계산한다. 이름·숫자 트리에서 바이트 이름과 직전 숫자 범위를 검색하고 중복과 순환을 제한한다.
변경 파일: PdfCatalog·PdfTree·PdfCatalogTest, AGENTS.md와 진행 문서.
검증 결과: Java 6u45 PDF 회귀 21건 통과, sourcecheck 위반 0건. 실제 Adobe PDF에서 64 MiB 힙으로 756쪽과 첫 쪽의 595.22×842 영역을 해석했다.
미해결 사항: Adobe 공개본의 목적지 이름은 RC4로 암호화되어 P61-04 뒤에 확인한다. LZW, TIFF·PNG 예측기, 손상 교차 참조 복구가 남았다.
다음 작업 번호: P61-03-b2.

=== P61-03-a3 교차 참조 스트림과 압축 객체 (2026-12-13) ===
현재 작업 번호: P61-03-a3 완료.
완료한 내용: 교차 참조 스트림의 W·Index·기본 열 값과 혼합 표의 우선순위를 처리한다. 압축 객체의 N·First와 위치를 확인하고 최근 객체 스트림 하나를 보관한다.
변경 파일: PdfFile·PdfXref·PdfObjectStream, PdfFixture·PdfXrefStreamTest, AGENTS.md·PDF 설계·진행 문서.
검증 결과: Java 6u45 PDF 회귀 18건 통과, sourcecheck 위반 0건. Flate xref·압축 카탈로그·혼합 증분 갱신·희소 Index·손상 인덱스·길이 오류를 확인했다. Adobe 공개본의 기존 표도 다시 읽었다.
미해결 사항: 페이지·이름·숫자 트리와 LZW·TIFF/PNG 예측기.
다음 작업 번호: P61-03-a4.

=== P61-03-b1 PDF 기본 스트림 필터 (2026-12-13) ===
현재 작업 번호: P61-03-b1 완료.
완료한 내용: Flate·ASCIIHex·ASCII85·RunLength와 순서가 있는 필터·매개변수 배열을 처리한다. 스트림 해제 한도, 종료 표식과 잘린 입력을 검사하고 PdfFile에서 간접 Filter의 값을 해석한다.
변경 파일: PdfFilters·PdfFile, PdfFiltersTest, AGENTS.md와 진행 문서.
검증 결과: Java 6u45 PDF 회귀 14건 통과, sourcecheck 위반 0건. 결합 필터, 부분 그룹, 간접 Filter, 손상·해제 한도 실패 종류를 확인했다.
미해결 사항: xref·객체 스트림, LZW 및 TIFF·PNG 예측기.
다음 작업 번호: P61-03-a3.

=== P61-03-a2 교차 참조 표와 증분 갱신 (2026-12-13) ===
현재 작업 번호: P61-03-a2 완료.
완료한 내용: 마지막 startxref, 전통 교차 참조 표, 트레일러와 Prev를 해석한다. 새 세대와 삭제 표시가 이전 객체를 가리고, 직접·간접 Length의 인코딩 스트림 구간을 필요할 때 읽는다.
변경 파일: PdfFile·PdfXref, PdfFixture·PdfFileTest, AGENTS.md와 진행 문서.
검증 결과: Java 6u45 PDF Maven 회귀 10건 통과, sourcecheck 위반 0건. 22.5 MB Adobe 규격 원본에서 126,989개 교차 참조 행을 읽고 64 MiB 힙의 Java 6으로 카탈로그와 페이지 수 756을 확인했다.
미해결 사항: 교차 참조 스트림의 선행 작업인 Flate와 기본 스트림 필터 구현.
다음 작업 번호: P61-03-b1.

=== P61-03-a1 PDF 어휘와 직접 객체 (2026-12-13) ===
현재 작업 번호: P61-03-a1 완료.
완료한 내용: 메모리 배열과 랜덤 액세스 파일에서 이름, 리터럴·16진 문자열, 숫자, 키워드, 배열, 사전, 간접 참조를 읽는다. 바이트 구간·토큰·객체 수와 중첩 한도를 검사하고 해석한 값을 불변으로 전달한다.
변경 파일: PdfInput·PdfLexer·PdfObject·PdfObjectReader·PdfObjectReaderTest, AGENTS.md와 진행 문서.
검증 결과: `mvn -B -o -pl pdf -am "-Dtest.filter=swingwebpanel.pdf." verify` Java 6u45에서 6건 통과. PDF sourcecheck 0건. P60 전체 프로필 회귀 5,705건 통과, 32건 건너뜀, 실패 0건.
미해결 사항: xref와 간접 스트림은 P61-03-a2에서 구현한다. P60 전체 시험은 외부 Opus 벡터나 선택 TLS·비디오 클래스패스, 헤드리스 시나리오가 필요한 항목을 건너뛰었다.
다음 작업 번호: P61-03-a2.

=== P61-02 선택형 PDF 모듈과 경계 (2026-12-13) ===
현재 작업 번호: P61-02 완료.
완료한 내용: 부모 POM에서 PDF JAR를 빌드하고 공용 회귀 실행기를 연결한다. 브라우저 소스의 PDF 클래스 참조를 sourcecheck에서 검사하고 두 JAR의 클래스 경계를 시험한다. 파일 구조를 하위 작업으로 나눴다.
변경 파일: pom.xml, pdf/pom.xml, PdfException·PdfModuleTest, sourcecheck와 두 사용 문서, AGENTS.md·아키텍처·README·진행 문서.
검증 결과: 실제 JDK 6u45 직접 실행과 `mvn -B -o -pl pdf -am "-Dtest.filter=PdfModuleTest" verify`에서 각각 모듈 시험 2건을 통과했다. sourcecheck 자체 시험 통과 및 전체 검사 5,254파일에서 위반 0건.
미해결 사항: PDF 어휘와 객체부터 구현한다.
다음 작업 번호: P61-03-a1.

=== P61-01 PDF 엔진 규격과 모듈 설계 (2026-12-13) ===
현재 작업 번호: P61-01 완료.
완료한 내용: PDF 1.7과 2.0 정오표, 선택 모듈의 의존 방향, 파일·그래픽·글꼴·암호 범위, AFM·AGL·CMap 이용 조건, 입력 한도와 기준 화소 비교 방법을 정했다.
변경 파일: docs/progress/pdf.md, AGENTS.md, 진행 문서.
검증 결과: Java 25의 webfetch로 Adobe PDF 1.7 공개본, PDF 2.0 배포 안내·정오표, 글꼴 자료와 고지를 확인했다. Poppler 26.11.0으로 규격 표지를 렌더링해 판본을 확인했다.
미해결 사항: PDF 2.0 규격 전체는 후원 배포 절차를 통해 제공된다. PDF 모듈과 PDF 엔진 구현을 시작한다.
다음 작업 번호: P61-02.

=== P60-07 개발자 도구 종합 검증 (2026-12-13) ===
현재 작업 번호: P60-07 및 P60 완료.
완료한 내용: 실제 로컬 HTTP 페이지에서 요청·콘솔·원문, 모든 표시 위치와 창 수명을 확인하고 API 계약·기능 표·README를 갱신했다.
변경 파일: AGENTS.md, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, README 두 언어 및 진행 문서.
검증 결과: JRE 6u45에서 프레임·워커·리디렉션·304·압축·취소·CSP, 닫힌 창의 미기록, Console 평가, Sources 검색과 위치 이동을 확인했다. 데스크톱 74건과 반복 창 폐기·GC 시험이 통과했다. 실제 F12에서 Console·Sources·Network를 촬영했다.
미해결 사항: PDF 엔진과 뷰어 개발.
다음 작업 번호: P61-01.

=== P60-06 데스크톱 F12와 개발자 도구 메뉴 (2026-12-13) ===
현재 작업 번호: P60-06 완료.
완료한 내용: View 메뉴와 F12를 활성 탭의 개발자 창에 연결했다. AWT에서 페이지보다 먼저 처리하고 탭 전환·탭 폐기·팝업에서 해당 창을 식별한다. Ctrl+U 원문과 기존 콘솔 기능을 사용한다.
변경 파일: 데스크톱 BrowserWindow·BrowserMenu·Commands·TabPanel, PageToolsTest·WindowLifecycleTest, tools/uicheck 확인 페이지·사용 문서, AGENTS.md와 진행 문서.
검증 결과: JDK 6u45 데스크톱 74건 및 선택 비디오 포함 배포 실행 통과. uicheck 실제 F12와 세 탭을 확인했고 페이지의 F12 핸들러가 실행되지 않았음을 세션 저장소로 검증했다.
미해결 사항: P60 전체 Maven 검증의 최종 결과 및 사용자 문서 갱신.
다음 작업 번호: P60-07.

=== P60-05 Network 표와 응답 상세 (2026-12-13) ===
현재 작업 번호: P60-05 완료.
완료한 내용: 요청 이름·상태·종류·시작자·크기·시간과 상대 막대를 표시한다. 헤더·미리보기·시간은 선택 행에 따라 갱신하고 종류·문구 필터, 지우기, 탐색 간 보존을 제공한다.
변경 파일: DevToolsNetwork, DevToolsController, NetworkLog, DevToolsWindowTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 실제 Swing 창에서 Fetch 필터와 검색, 한글 응답·쿠키 마스킹·소요 시간, 세 페이지 간 보존 및 지우기, 닫힌 창의 미기록을 확인했다. 창·네트워크 집중 검증 13건 통과.
미해결 사항: 데스크톱 앱의 F12·메뉴와 종합 검증.
다음 작업 번호: P60-06.

=== P60-04 Sources 탐색기와 콘솔 원문 연결 (2026-12-13) ===
현재 작업 번호: P60-04 및 P60-03 완료.
완료한 내용: 수신한 문서·프레임·스크립트·스타일을 프레임·오리진·경로 탐색기로 표시한다. P57 원문 보기, 파일별 검색, 모든 파일 찾기와 줄 이동을 제공한다. Console에서 로그를 선택하면 소스와 줄로 이동한다.
변경 파일: DevToolsSources, DevToolsConsole·DevToolsController, SourceText·SourceView, BrowserSession·SwingWebPanel·SourceArchive, DevToolsWindowTest·SourceTextTest, AGENTS.md·진행 문서.
검증 결과: JRE 6u45의 실제 Swing에서 외부 스크립트의 Console 로그가 정확한 줄을 열고, 전체 원문의 검색 결과에서 CSS를 여는 것을 확인했다. 원문·검색·창 회귀 19건 통과.
미해결 사항: Network 화면과 데스크톱 F12 및 종합 검증.
다음 작업 번호: P60-05.

=== P60-03-b 문서별 콘솔 식 평가 (2026-12-13) ===
현재 작업 번호: P60-03-b 완료.
완료한 내용: 활성 최상위 문서·프레임을 선택해 각각의 JavaScript 문맥에서 식을 실행한다. 기존 시간·단계 제한을 적용하고 불변 결과를 Swing 트리에 그린다. 객체·배열의 데이터 프로퍼티만 펼치고 접근자나 프록시 트랩은 실행하지 않는다.
변경 파일: DevToolsEvaluation, ConsoleValue, PageScripts, SwingWebPanel·DevToolsController·DevToolsConsole, DevToolsWindowTest, AGENTS.md·진행 문서.
검증 결과: Java 6u45에서 실제 창의 프레임 선택, 객체·접근자·프록시 결과, 한도 초과, 탐색 뒤 새 문서와 JavaScript 비활성 처리를 포함해 18건 통과. 헤드리스 시나리오는 별도 실행으로 이미 검증했다.
미해결 사항: 콘솔 원문 위치 이동은 Sources 구현에서 연결한다.
다음 작업 번호: P60-04.

=== P60-03-a 개발자 창과 콘솔 목록 (2026-12-13) ===
현재 작업 번호: P60-03-a 완료.
완료한 내용: 컴포넌트마다 비모달 창을 열고 닫는 메서드와 EDT 상태 통지를 추가했다. 창을 닫으면 요청 관찰과 콘솔 리스너를 해제한다. Console에 수준·검색 필터, 지우기와 탐색 간 보존을 제공한다.
변경 파일: SwingWebPanel, DevToolsController, DevToolsConsole, DevToolsWindowTest, AGENTS.md·진행 문서.
검증 결과: JDK 6u45 실제 Swing 대화상자 1건과 헤드리스 1건 통과. 중복 열기, 버퍼를 유지하거나 지우는 탐색, clean, 숨김, 다시 열기, 창 및 리스너 폐기를 확인했다.
미해결 사항: 콘솔 식 평가와 결과 트리, 원문 위치 연결, Sources·Network 및 F12.
다음 작업 번호: P60-03-b.

=== P60-02-c2 원문 보관함 (2026-12-13) ===
현재 작업 번호: P60-02-c2, P60-02-c 및 P60-02 완료.
완료한 내용: 원래 문서와 프레임, 스크립트·스타일시트의 수신 바이트를 현재 탐색에 보관한다. 원문당 1 MiB, 전체 8 MiB·128개 한도를 적용하며 네트워크 기록 지우기와 원문 수명을 구분한다.
변경 파일: SourceArchive, TextBody, NetworkLog·NetworkLogTest, AGENTS.md 및 개발자 도구·진행 문서.
검증 결과: JDK 6u45에서 원문 보존·CSS 인코딩·개수와 크기 한도·새 탐색·창 폐기 조건의 자동 시험 9건 통과.
미해결 사항: 개발자 창과 콘솔·원문·네트워크 조작부, 실제 F12 검증.
다음 작업 번호: P60-03.

=== P60-02-c1 응답 본문 미리보기 (2026-12-13) ===
현재 작업 번호: P60-02-c1 완료.
완료한 내용: 텍스트 응답에 64 KiB·전체 8 MiB 미리보기 한도를 적용했다. HTTP 스트림·캐시에서 기존 수신자에게 보내는 바이트를 보존하고 미리보기만 복사한다.
변경 파일: NetworkLog, TextBody, RequestObserver·HttpObservation·HttpFetcher·HttpCache·ResourceFetcher, NetworkLogTest, AGENTS.md와 진행 문서.
검증 결과: JRE 6u45에서 압축된 한글 응답, 스트림의 전체 바이트 일치, 캐시 적중, 바이너리 제외 및 전체 한도 초과시 미리보기만 제거되는 동작을 확인했다. HTTP 회귀 총 49건 통과.
미해결 사항: Sources 원문 보관과 창 조작부.
다음 작업 번호: P60-02-c2.

=== P60-02-b2 103 정보 응답과 CORS 사전 요청 (2026-12-13) ===
현재 작업 번호: P60-02-b2 및 P60-02-b 완료.
완료한 내용: 탐색의 103 응답과 실제 CORS OPTIONS 요청을 구간 기록으로 표시한다. 선행 요청 판정과 최종 본문·헤더를 유지한다.
변경 파일: HttpObservation, HttpFetcher, NetworkLogTest, AGENTS.md 및 개발자 도구·진행 문서.
검증 결과: Java 6u45에서 로컬 103의 Link와 마스킹한 쿠키, 최종 200, OPTIONS 204와 뒤따르는 PUT을 확인했다. HTTP·CORS·선행 요청 관련 57건 통과.
미해결 사항: 미리보기와 실제 창의 세 탭.
다음 작업 번호: P60-02-c.

=== P60-02-b1 웹 요청과 다운로드의 종류 (2026-12-13) ===
현재 작업 번호: P60-02-b1 완료.
완료한 내용: Fetch·XHR·EventSource, 워커 진입과 하위 스크립트, 다운로드의 호출 유형과 문서 정보를 기록한다.
변경 파일: WebRequest와 세 호스트 호출 진입점, ResourceRequest·NetworkLog, PageWebRequests·PageRuntime·NavigationRequest, DownloadRequest·DownloadTask, NetworkDocumentIntegrationTest, AGENTS.md·진행 문서.
검증 결과: Java 6u45에서 실제 루프백 문서가 시작한 호출 다섯 종류와 첨부 다운로드의 전송·파일 저장을 확인했다. 네트워크 기록·스케줄러·웹 API·다운로드 집중 회귀 55건 통과.
미해결 사항: 103과 사전 요청, 응답 미리보기 및 개발자 도구 화면.
다음 작업 번호: P60-02-b2.

=== P60-02-a2b 문서와 프레임의 요청 기록 (2026-12-13) ===
현재 작업 번호: P60-02-a2b, P60-02-a2 및 P60-02-a 완료.
완료한 내용: 탐색 시점의 문서 주소와 최상위 탐색·프레임·프레임 내부 탐색 번호를 문서 및 해당 하위 요청에 전달한다.
변경 파일: RequestDocument, ResourceRequest, NetworkLog, FrameSet·FrameContext, NavigationRequest·PageRequestContext, NetworkPageLoader·PageResources·PageRuntime, NetworkDocumentIntegrationTest, AGENTS.md와 진행 문서.
검증 결과: Java 6u45 집중 시험 31건 통과. 동일 주소의 두 iframe이 같은 스크립트를 요청할 때 서로 다른 프레임 번호를 쓰며 프레임 주 문서와 그 스크립트는 번호를 공유한다.
미해결 사항: 웹 요청·워커·다운로드와 103 분류, 본문 미리보기, 개발자 창.
다음 작업 번호: P60-02-b.

=== P60-02-a2a HTTP 전송 구간 관찰 (2026-12-13) ===
현재 작업 번호: P60-02-a2a 완료.
완료한 내용: 구간별 메서드, 헤더, 상태, 경과 시간과 인코딩 전송·디코딩 본문 크기를 논리 요청에 연결했다. 리디렉션·304·캐시 적중·전송 전 취소·CSP 차단을 구분한다.
변경 파일: HttpObservation, HttpFetcher, ResourceFetcher, RequestObserver, NetworkLog·NetworkLogTest, AGENTS.md 및 진행 문서.
검증 결과: JDK 6u45에서 기록·HTTP 전송·캐시 집중 회귀 47건 통과. 별도로 P59 전체 배포 검증은 5,690건 통과, 31건 조건부 건너뜀으로 완료했다.
미해결 사항: 문서·프레임 식별, 103·특수 요청과 본문 미리보기, 개발자 도구 화면.
다음 작업 번호: P60-02-a2b.

=== P60-02-a1 선택 네트워크 관찰과 제한 기록 (2026-12-13) ===
현재 작업 번호: P60-02-a1 완료.
완료한 내용: 공통 ResourceFetcher의 선택 관찰자와 NetworkLog를 연결했다. 요청 시작 시각과 결과를 500건까지 보관하며 지우거나 닫은 기록에 늦은 결과를 적용하지 않는다. 인증·쿠키 값은 기록 전에 가린다.
변경 파일: net.RequestObserver, net.ResourceFetcher, devtools.NetworkLog·NetworkLogTest, AGENTS.md와 진행 문서.
검증 결과: JDK 6u45에서 네트워크 기록·HTTP 캐시 회귀 21건 통과. 리디렉션, 304, HTTP 오류, 스킴 차단, 기록 한도와 진단 오류가 본 응답을 바꾸지 않음을 확인했다.
미해결 사항: 개별 HTTP 시도, 프레임 표시, 본문 미리보기 및 개발자 창.
다음 작업 번호: P60-02-a2.

=== P60-01 개발자 도구 범위와 계약 (2026-12-13) ===
현재 작업 번호: P60-01 완료.
완료한 내용: 개발자 도구 세 탭, 공개 창 메서드, 독립 창과 F12, 기록 시점·한도·응답 및 헤더 정책을 결정했다.
변경 파일: AGENTS.md, docs/progress/devtools.md, docs/API_CONTRACT.md 및 진행 문서.
검증 결과: Chrome for Developers의 Sources·Console·Network 문서를 tools/webfetch와 OpenJDK 25로 조회해 HTTP 200과 각 응답의 Last-Modified를 확인했다. 기존 자원 요청과 JavaScript 작업 경로, P57 원문 화면을 검토했다.
미해결 사항: 기록 모델과 브라우저 연결, 세 탭과 데스크톱 창 구현.
다음 작업 번호: P60-02-a1.

=== P59-04 독립 플레이어 실제 창과 예제 (2026-12-13) ===
현재 작업 번호: P59-04 및 P59 완료.
완료한 내용: 두 플레이어를 Swing 창에 담아 로컬 파일이나 인수로 지정한 주소를 여는 예제를 추가했다. uicheck가 브라우저 패널 없는 창도 클릭하고 폐기할 수 있도록 수정했다.
변경 파일: MediaPlayerExample, tools/uicheck의 소스·사용 안내, AGENTS.md, 계약·기능 표, README 두 언어 및 진행 문서.
검증 결과: JRE 6u45 실제 창에서 오디오 재생·일시정지, 마우스 탐색(0:07/0:12), 슬라이더 키 입력, 192,044바이트 WAV 저장과 SHA-256 원본 일치, AV1 화면과 재생 단추, 창 폐기를 확인했다. 가짜 출력의 AV1·VP9·Opus와 장치·스풀 해제는 P59-02~03의 회귀에서 검증했다.
미해결 사항: 선택 PDF 뷰어 및 개발자 도구는 각 후속 단계에서 구현한다. 예제 창 확인에 무음 WAV를 사용했다.
다음 작업 번호: P60-01.

=== P59-03 선택 비디오 독립 컴포넌트 (2026-12-13) ===
현재 작업 번호: P59-03 완료.
완료한 내용: VideoPlayer를 기존 CPU 모듈과 공유 재생 시계에 연결했다. 원래 비율의 화면, 정지 중 탐색, 모듈 비활성·누락, 미지원 코덱 대체 문구를 구현했다.
변경 파일: MediaPlayerPanel, VideoSurface, player.VideoPlayer, SwingWebPanel, WebmSwingTest, AudioPlayerIntegrationTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 집중 회귀 24건과 모듈이 없는 클래스패스의 6건 통과. AV1의 탐색 전후 표면 화소, 4:3 영상 양옆 검정 여백, VP9·Opus 시계 완료와 가짜 출력 폐기를 확인했다.
미해결 사항: 독립 컴포넌트 예제와 실제 창에서의 조작 확인.
다음 작업 번호: P59-04.

=== P59-02-b 오디오 수신 중 재생과 장치 회복 (2026-12-13) ===
현재 작업 번호: P59-02-b 및 P59-02 완료.
완료한 내용: 스풀로 받는 길이 확정 PCM은 수신 중 열고, 나머지는 완성 본문으로 디코더를 연다. 원본 교체나 잘린 응답의 재생 스레드와 임시 파일을 해제하고 출력 실패 뒤 재생을 재시도할 수 있다.
변경 파일: MediaPlayerPanel, MediaResponseBody, PageResources, AudioPlayerIntegrationTest, AGENTS.md 및 진행 문서.
검증 결과: JDK 6u45 직접 컴파일과 오디오·브라우저 회귀 46건 통과. 서버의 마지막 조각을 보류한 동안 실제 재생과 임시 파일 생성, 교체 후 출력과 스풀 해제, 조기 EOF와 장치 실패·회복을 확인했다.
미해결 사항: 선택형 VideoPlayer, 공용 예제와 실제 창 검증.
다음 작업 번호: P59-03.

=== P59-02-a 독립 오디오 컴포넌트와 Swing 조작부 (2026-12-13) ===
현재 작업 번호: P59-02-a 완료.
완료한 내용: 전송과 디코더, Swing 조작부, 공통 다운로드를 브라우저 없이 사용하는 오디오 컴포넌트에 연결했다. 원본 교체·폐기 시 이전 전송·출력을 종료하고 늦은 callback을 폐기한다.
변경 파일: MediaPlayerPanel, PlayerControls, player.AudioPlayer·PlayerEvent·PlayerListener, MediaResponseBody, MediaPlayer, AudioPlayerIntegrationTest, AGENTS.md 및 진행 문서.
검증 결과: JDK 6u45 직접 컴파일, AudioPlayerIntegrationTest 2건과 브라우저 집중 시험 총 42건 통과. 로컬 WAV의 오디오 시계, 보류한 탐색, 정지·폐기, EDT 상태 통지, HTTP의 User-Agent·추가 헤더·쿠키, Swing 저장 파일의 바이트를 확인했다.
미해결 사항: 수신 중 복호, 장치 오류 회복, 비디오·실제 창 검증.
다음 작업 번호: P59-02-b.

=== P59-01 독립 미디어 플레이어 공개 계약 (2026-12-13) ===
현재 작업 번호: P59-01 완료.
완료한 내용: 원본 지정, 재생·탐색·상태, Swing 기본 컨트롤, 쿠키 공유와 선택 TLS·비디오, EDT와 폐기 계약을 확정했다.
변경 파일: AGENTS.md, docs/API_CONTRACT.md 및 이 문서.
검증 결과: 기존 MediaPlayer 시계와 복호, ResourceFetcher 및 공통 Swing 다운로드 API를 비교했다. 문서 작업이며 새 클래스는 P59-02부터 구현한다.
미해결 사항: 오디오·비디오 컴포넌트 구현.
다음 작업 번호: P59-02-a.

=== P58-06 독립 텍스트·미디어 표시 최종 검증 (2026-12-13) ===
현재 작업 번호: P58-06 및 P58 완료.
완료한 내용: HTTP·클래스패스·파일·익명 FTP 표시, 브라우저·프레임·팝업, 형식 판정과 저장을 검증했다. 공용 HTTP 시험 서버를 엔진의 시험 JAR에 두어 비디오 모듈의 Maven 시험에서도 사용할 수 있게 했다.
변경 파일: AGENTS.md, 진행 문서·기능 표·계약, README 두 언어, ContentIntegrationTest, 엔진 시험의 TestHttpServer.
검증 결과: Java 6u45에서 브라우저 전체 4,498건과 엔진·TLS 1,030건을 통과했다. 최초 비디오 시험 컴파일의 공용 클래스 누락을 수정했고, 후속 Maven 전체 모듈 빌드에서 WebmSwingTest 17건, 두 배포판 생성과 데스크톱 실행 확인을 통과했다. FTP WAV 집중 검증도 통과했다. 실제 창에서 WAV 재생·일시정지·탐색, 다운로드 창과 48,044바이트 원본 일치, AV1과 미지원 MP4 표시를 확인했다.
미해결 사항: PDF 표시와 PDF 인쇄는 P61~P62에서 진행한다.
다음 작업 번호: P59-02-a.

=== P58-05 프레임·팝업의 콘텐츠 표시 및 저장 (2026-12-13) ===
현재 작업 번호: P58-05 완료.
완료한 내용: iframe에서 우클릭 저장 시 프레임의 미디어 주소를 쓰는지, 미디어 팝업이 실제 Swing 다운로드 창을 소유하는지 확인했다. 팝업을 창·탭·대화 상자에 놓는 데스크톱 설정에서 CSV 원문을 검증했다.
변경 파일: DownloadIntegrationTest, PopupWindowsTest, 데스크톱 PopupsTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45에서 프레임 저장, 실제 미디어 팝업·소유 창 및 데스크톱 CSV 배치 집중 시험 3건 통과. 앞선 17 MiB 오디오와 AV1 iframe 재생 회귀를 함께 확인했다.
미해결 사항: P58 전체 빌드/실제 창 검증과 최종 문서 갱신.
다음 작업 번호: P58-06.

=== P58-04 독립 미디어 영역의 다운로드 메뉴 (2026-12-13) ===
현재 작업 번호: P58-04 완료.
완료한 내용: 독립 오디오·비디오와 미지원 비디오의 컨텍스트 메뉴에서 공통 다운로드를 연다. 메뉴의 문서나 프레임이 교체되면 기존 선택을 무시한다.
변경 파일: PageContextMenu, DownloadIntegrationTest, AGENTS.md·계약·진행 문서.
검증 결과: Java 6u45의 실제 AWT 오른쪽 단추 이벤트로 미지원 MP4 메뉴를 열었다. 저장 바이트와 탐색 주소 보존을 확인했다(build/p58-text/media-menu.log).
미해결 사항: iframe·팝업의 다운로드 경로와 실제 창 종합 검증.
다음 작업 번호: P58-05.

=== P58-03-b·c 독립 비디오 문서와 미지원 표시 (2026-12-13) ===
현재 작업 번호: P58-03-b·c 및 P58-03 완료.
완료한 내용: 영상 후보에 응답의 MIME·codecs를 전달하고 지원 후보에 수신 데이터를 인계한다. 모듈 비활성, 미지원 및 손상 비디오의 대체 표시와 오디오 다운로드 분기를 검증했다.
변경 파일: NetworkPageLoader, ParsingPageLoader, WebmSwingTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 비디오 Swing·콘텐츠 31건 통과(build/p58-text/video-audio-regression.log). iframe의 AV1 64×48과 추가 요청 없음, 대체 표시의 배경·경계선 화소와 기존 VP8·VP9·AV1 및 음성 시간축을 확인했다.
미해결 사항: 우클릭 다운로드와 실제 창의 중첩 표시·저장 검증.
다음 작업 번호: P58-04.

=== P58-03-a3 독립 미디어 다운로드 컨트롤 (2026-12-13) ===
현재 작업 번호: P58-03-a3 및 P58-03-a 완료.
완료한 내용: 독립 오디오의 막대에 다운로드 화살표와 포커스 D 키를 연결했다. 다운로드 이름과 타입을 원 응답에서 가져오며 공통 Swing 팝업을 사용한다.
변경 파일: MediaControls·MediaControlState·MediaControlsPainter, PageResources, PageInput·PageKeyboard, BrowserSession, 응답 메타데이터와 관련 시험 및 문서.
검증 결과: Java 6u45 컨트롤·다운로드·콘텐츠 회귀 36건 통과(build/p58-text/audio-controls-all.log). 실제 AWT 포인터·키 명령, 파일 바이트, 진행률·이력·원문 보존과 폭 50픽셀의 배치를 확인했다.
미해결 사항: 비디오 코덱·수신 데이터 연결, 미디어 영역 컨텍스트 메뉴.
다음 작업 번호: P58-03-b.

=== P58-03-a2 오디오 원 응답 스풀과 재생 인계 (2026-12-13) ===
현재 작업 번호: P58-03-a2 완료.
완료한 내용: 독립 오디오가 원 응답을 검증해 메모리 또는 임시 파일로 재생 경로에 넘긴다. 페이지 폐기와 읽기 실패에서 미인계 파일을 해제하고, 콘텐츠 보안 정책을 적용한다.
변경 파일: MediaResponseBody, StandaloneMedia, NetworkPageLoader, PageResources, PageSnapshot, PageRequestContext, ParsingPageLoader, 콘텐츠 통합 시험.
검증 결과: Java 6u45 콘텐츠·오디오 회귀 19건 통과(build/p58-text/audio-spool.log). iframe의 17 MiB no-store WAV를 추가 GET 없이 열었고 메타데이터의 재생 길이를 대조했다. sourcecheck 위반 0건.
미해결 사항: 재생 컨트롤러 다운로드 단추와 컨텍스트 메뉴, 비디오 문서 분기.
다음 작업 번호: P58-03-a3.

=== P58-03-a1 오디오 문서의 코덱 및 헤더 판정 (2026-12-13) ===
현재 작업 번호: P58-03-a1 완료.
완료한 내용: 오디오 MIME의 codecs와 수신 데이터를 기존 복호기로 확인한다. application/ogg의 지원 오디오는 audio 문서로 연결하고 손상·미지원은 기존 다운로드로 전달한다.
변경 파일: NetworkPageLoader, ContentIntegrationTest, AGENTS.md 및 이 문서.
검증 결과: Java 6u45 ContentIntegrationTest 13건 통과(build/p58-text/audio-header.log). WAV·Vorbis 표시 및 손상 WAV·미지원 codecs의 다운로드에서 이전 페이지 보존을 확인했다.
미해결 사항: 큰 미디어와 재생 요청의 원 응답 소유권, 컨트롤러 다운로드.
다음 작업 번호: P58-03-a2.

=== P58-02-b 텍스트 문자셋과 원문 보존 (2026-12-13) ===
현재 작업 번호: P58-02-b 및 P58-02 완료.
완료한 내용: BOM·전송 문자셋과 원문 디코딩을 공유한다. 일반 텍스트에서 HTML meta를 읽지 않고 XML은 XML 선언을 적용한다.
변경 파일: EncodingSniffer, NetworkPageLoader, 관련 통합 시험과 CSV 자원, AGENTS.md·기능 표·진행 문서. 중복 TextDecoder를 제거했다.
검증 결과: Java 6u45 분류·콘텐츠·팝업 35건과 평문 원문 메뉴 1건 통과. HTTP·file·classpath·FTP, CSV 이력·강제 새로고침·iframe·팝업, 응답 한도, 원문 CRLF·문자셋을 확인했다. sourcecheck 위반 0건.
미해결 사항: 오디오·비디오 판정과 재생 화면의 다운로드, PDF 모듈.
다음 작업 번호: P58-03-a.

=== P58-02-a CSV·로그 문서와 다운로드 판정 (2026-12-13) ===
현재 작업 번호: P58-02-a 완료.
완료한 내용: CSV MIME과 로그 확장자를 텍스트 문서로 연결했다. MIME 없는 텍스트 응답에 텍스트 확장자를 적용하며 명시 첨부와 바이너리는 다운로드한다.
변경 파일: ContentClassifier, MimeTypes, NetworkPageLoader, 분류·통합 시험, AGENTS.md, API 계약과 기능 표.
검증 결과: Java 6u45 분류·통합 15건 통과(build/p58-text/classify.log). CSV 첨부, MIME 없는 로그의 문자 그대로 표시, 같은 확장자의 바이너리, XHTML 루트 확인. sourcecheck 5파일 위반 0건.
미해결 사항: 문자셋 일관성, 파일·클래스패스·FTP 및 중첩 화면 검증.
다음 작업 번호: P58-02-b.

=== P58-01 비HTML 콘텐츠 표시 계약 확정 (2026-12-13) ===
현재 작업 번호: P58-01 완료.
완료한 내용: 표시 위치, 텍스트 형식·문자셋·메모리 한도, 미디어 판정·컨트롤러와 명시 다운로드 계약을 확정했다.
변경 파일: AGENTS.md, docs/progress/content-view.md 및 이 문서.
검증 결과: 기존 MIME 추정, 표시용 원문, 미디어 디코더와 다운로드 분기를 코드 및 계약과 대조했다.
미해결 사항: CSV·로그 판정, 디코딩, 미디어 헤더 판정과 화면 통합.
다음 작업 번호: P58-02-a.

=== P57-04 실제 데스크톱 소스 보기 확인 (2026-12-13) ===
현재 작업 번호: P57-04 및 P57 완료.
완료한 내용: 실제 Swing 창에서 Ctrl+U와 Shift+F10 메뉴로 수신 원문을 열고, 검색 결과 개수와 강조, 저장 파일을 확인했다.
변경 파일: AGENTS.md, 브라우저·데스크톱 README와 desktopapp/AGENTS.md, 기능 표 및 이 문서.
검증 결과: Java 6u45 tools/uicheck에서 실제 키 입력·마우스로 메뉴를 열고 찾기와 저장을 확인했다. 저장한 107바이트의 SHA-256이 로컬 HTML 원문과 같았다. 로그·화면은 build/p57-ui/ui-menu.log, context.png, source-by-menu.png, search.png에 있다. 앞선 집중 회귀 30건 및 데스크톱 70건 통과.
미해결 사항: P58의 미디어 문서 다운로드 메뉴와 PDF 메뉴는 별도 단계다.
다음 작업 번호: P58-01.

=== P57-03 기본 컨텍스트 메뉴와 데스크톱 명령 연결 (2026-12-13) ===
현재 작업 번호: P57-03 완료.
완료한 내용: 오른쪽 단추와 메뉴 키·Shift+F10이 입력을 받은 문서의 원문을 연다. 작성자·데스크톱 항목을 결합하고 취소한 요청·만료한 문서에 메뉴 명령을 적용하지 않는다. Ctrl+U가 브라우저의 공용 원문 창을 연다.
변경 파일: PageContextMenu, PageInput, FrameContext, PageKind·PageSnapshot·NetworkPageLoader, SwingWebPanel, BrowserWindow 및 확인 시험. 데스크톱 전용 SourceWindow를 제거했다.
검증 결과: Java 6u45 컨텍스트 메뉴·원문·콘텐츠 30건 통과(build/p57-menu/test.log). Java 6u45 데스크톱 시험 70건 통과·선택 환경 2건 건너뜀(build/p57-desktop-verify.log).
미해결 사항: 실제 데스크톱 검증 결과 및 기능 표·README 정리.
다음 작업 번호: P57-04.

=== P56-03 데스크톱 배포판 생성과 검증 (2026-12-13) ===
현재 작업 번호: P56-03 및 P56 완료.
완료한 내용: Maven 프로필과 생성 스크립트가 Windows ZIP·Linux tar.gz를 만들고 실행 JAR·두 런처·고지를 넣는다.
변경 파일: desktopapp/dist.bat·dist.sh·pom.xml·src/assembly/dist.xml·src/dist, 배포 안내와 AGENTS.md·기능 표.
검증 결과: cmd와 Git for Windows POSIX 셸에서 두 압축 형식 생성, tar 0755·UID/GID 0, 패키지의 동일 바이트, Java 6u45·25의 런처 smoke, 인수·종료 코드·미설치 안내 확인. 전체 JRE 6u45 회귀 5,648건 통과·실패 0건·건너뜀 40건(build/p56-dist-posix.log).
미해결 사항: WSL이 HCS/ERROR_NO_SYSTEM_RESOURCES로 시작하지 않아 대체 POSIX 셸에서 검증했다. Linux JRE 실행은 확인하지 못했다.
다음 작업 번호: P57-03.

=== P57-02-c 소스 보기 공개 명령과 창 수명 (2026-12-13) ===
현재 작업 번호: P57-02 및 P57-02-c 완료.
완료한 내용: SwingWebPanel.showSource()가 호출 시점 원문을 EDT에 전달한다. 보호 팩터리를 호출해 소유 창을 열고 재호출과 패널 폐기에서 닫는다.
변경 파일: SwingWebPanel, SourceWindowTest, AGENTS.md, 이 문서.
검증 결과: JRE 6u45 SourceWindowTest 3건 통과(build/p57-source-model/window-test.log). 스크립트 변경 전 원문, 실제 Swing 창 교체, 대기 중 폐기를 확인했다. sourcecheck 2파일 위반 0건.
미해결 사항: 작성자 및 호스트 메뉴와 결합하고 포인터·키보드·프레임 경로에 연결해야 한다.
다음 작업 번호: P57-03.

=== P57-02-b Swing 원문 보기와 저장 (2026-12-13) ===
현재 작업 번호: P57-02-b 완료.
완료한 내용: 줄 번호, 자동 줄바꿈, 구간 탐색, 백그라운드 찾기, 복사·모두 선택, UTF-8 저장을 Swing 원문 보기에 연결했다. 창을 닫으면 색인과 찾기 작업을 취소한다.
변경 파일: SourceView, SourceWindow, SafeFiles, SourceViewTest, AGENTS.md, 이 문서.
검증 결과: JDK 6u45에서 컴파일하고 JRE 6u45 SourceViewTest 2건을 통과했다(build/p57-source-model/view-test.log). 표시 구간을 넘는 이동·순환, 대소문자 전환과 UTF-8의 CRLF·보충 문자 바이트를 확인했다. sourcecheck 4파일 위반 0건.
미해결 사항: SwingWebPanel 공개 메서드, 창 수명 및 기본 컨텍스트 메뉴 연결.
다음 작업 번호: P57-02-c.

=== P57-02-a 소스 원문의 표시 색인과 검색 (2026-12-13) ===
현재 작업 번호: P57-02-a 완료.
완료한 내용: 원문을 16,384 UTF-16 단위 이하의 구간으로 색인하고 줄 번호를 보존한다. 리터럴 찾기는 구간 경계를 넘어 원문 전체를 검색한다.
변경 파일: SourceText, SourceTextTest, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 직접 컴파일과 JRE 6u45 SourceTextTest 3건 통과(build/p57-source-model/test.log). 3 MiB 단일 줄, 대리자 쌍·CRLF, 대소문자·검색 위치 순환 확인. sourcecheck 2파일 위반 0건.
미해결 사항: Swing 표시·찾기·저장, 호스트와 메뉴 연결. P56-03의 전체 Maven 회귀가 진행 중이다.
다음 작업 번호: P56-03 최종 확인, P57-02-b.

=== P57-01 소스 보기와 컨텍스트 메뉴 계약 (2026-12-13) ===
현재 작업 번호: P57-01 완료.
완료한 내용: 포인터·키보드 요청, 취소와 프레임 원문, 소스 창 공개 메서드와 확장 지점, 큰 원문의 구간 표시 계약을 확정했다.
변경 파일: AGENTS.md, docs/API_CONTRACT.md, 이 문서.
검증 결과: 현재 작성자 메뉴와 데스크톱 소스 창의 진입점을 대조했다. 문서 변경이며 구현은 P57-02부터다.
미해결 사항: 원문 구간·검색, 소스 창과 입력 연결.
다음 작업 번호: P56-03 검증 후 P57-02-a.

=== P56-02 배포판 실행 스크립트 작성 (2026-12-13) ===
현재 작업 번호: P56-02 완료.
완료한 내용: PATH를 먼저 확인하고 JAVA_HOME을 다음으로 사용하는 Windows·POSIX 런처를 추가했다.
변경 파일: desktopapp/src/dist/swingwebpanel.bat, desktopapp/src/dist/swingwebpanel.sh, AGENTS.md, 이 문서.
검증 결과: Java 6u45 sourcecheck 2파일 위반 0건. Windows cmd 및 Git for Windows의 sh에서 Java를 찾지 못했을 때 영어 안내와 종료 코드 1을 확인했다. cmd에서 JAVA_HOME만 설정했을 때 Java가 런처 옆의 JAR 경로를 받는 것을 확인했다.
미해결 사항: 압축 작성 스크립트와 배포판 실행 검증.
다음 작업 번호: P56-03.

=== P56-01 데스크톱 배포판 구성 확정 (2026-12-13) ===
현재 작업 번호: P56-01 완료.
완료한 내용: 버전 이름, 조립 순서, 런처와 고지, TLS·비디오 포함, PDF 후속 연결 방식을 확정했다.
변경 파일: AGENTS.md, docs/progress/dist.md, 이 문서.
검증 결과: 기존 Maven 실행 JAR·JDK 6 검증 경로와 제3자 고지 위치를 대조했다.
미해결 사항: 실행 스크립트·조립 서술자 구현과 압축 해제 후 검증.
다음 작업 번호: P56-02.

=== 콘텐츠 표시 계획에 사용자 결정 반영 (2026-12-13) ===
현재 작업 번호: P57-01·P58 계획 갱신.
완료한 내용: 사용자 결정을 계획에 반영했다. 재생할 수 없는 비디오(모듈 비활성, 미지원 코덱, 손상된 머리 부분)는 다운로드하지 않고 지금처럼 그 자리에 "미지원 비디오"를 표시한다. 다음 해석도 확정했다. "대화상자"는 `window.open`으로 연 팝업 창이다. 기본 컨텍스트 메뉴는 `contextmenu` 이벤트가 취소되지 않은 곳에만 보인다. `attachment` 응답과 `<a download>`는 계속 다운로드한다. CSV는 텍스트로 표시한다.
변경 파일: AGENTS.md(P57-01, P58), docs/PROGRESS.md.
검증 결과: 문서만 바꿨다.
미해결 사항: 남은 결정은 각 항목에서 정한다. 재생·일시정지 단추의 형태(P58-03), 개발자 도구의 기록 정책(P60-01), PDF 모듈의 의존 방향과 자료의 이용 조건(P61-01)이다. P55의 남은 항목은 P62 뒤에 재개한다.
다음 작업 번호: P56-01.

=== 추가 목표의 작업 계획 등록 (2026-12-13) ===
현재 작업 번호: P56~P62 계획 등록.
완료한 내용: 사용자가 "목표 - 지원 기능"에 추가한 네 요구를 P56~P62로 계획에 등록하고 다음 작업으로 지정했다. 네 요구는 데스크톱 배포판과 실행 스크립트, HTML이 아닌 콘텐츠의 화면 내 표시(컨트롤러, 다운로드·소스 보기 컨텍스트 메뉴, PDF 선택 모듈), 오디오·비디오·PDF 플레이어 컴포넌트, 개발자 도구다. 진행 순서는 P56 배포판 → P57 기본 컨텍스트 메뉴·소스 보기 창 → P58 텍스트·오디오·비디오 표시 → P59 플레이어 컴포넌트 → P60 개발자 도구 → P61 PDF 해석·그리기 모듈 → P62 PDF 뷰어와 표시다.
변경 파일: AGENTS.md(사용자의 요구사항 추가분, 계획 P56~P62, 진행 순서, 중간 실행 목표 표), docs/PROGRESS.md.
검증 결과: 문서만 바꿨다. 현재 코드에서 다음을 확인하고 계획에 반영했다. 비HTML 판정은 `ContentClassifier`가 하고, CSV·PDF는 다운로드로 보낸다. 최상위 이미지·오디오·비디오는 `NetworkPageLoader.mediaPage`가 생성 문서로 감싼다. 기본 컨텍스트 메뉴 항목은 없다(`createContextMenu`는 작성자 메뉴만 반환). 네트워크 관찰 API는 없다. 데스크톱 앱은 `ui.SourceWindow`·`ui.ConsoleWindow`와 실행 JAR 조립 서술자만 있다.
미해결 사항: 각 단계 첫 항목에서 정할 결정이 남아 있다. 컨텍스트 메뉴의 표시 조건, "대화상자"의 해석, attachment 응답의 처리, 재생·일시정지 단추의 형태, 개발자 도구의 기록 정책, PDF 모듈의 의존 방향과 자료의 이용 조건이다. P55의 남은 항목(P55-03-b4-c3, P55-03-d2-c3, P55-03-d3-c2, P55-03-d4-b, P55-05)은 P62 뒤에 재개한다.
다음 작업 번호: P56-01.

=== P55-03-b4-c2-d TURN 릴레이 후보의 ICE 지명과 DTLS (2026-12-13) ===
현재 작업 번호: P55-03-b4-c2-d 및 P55-03-b4-c2 완료.
완료한 내용: 한 ICE 소켓에서 직접 후보와 로컬 TURN 후보 쌍을 각각 검사한다. 실제 패킷의 직접·릴레이 경로를 확인하고 지명한 쌍에 DTLS·미디어·전송 동의를 연결한다. 선택 경로를 닫으면 TURN 할당을 삭제한다.
변경 파일: IceCandidate, IceHostChecklist, IceHostConnection, RtcDataSdpWriter, RtcHostTransport, IceStunGathering, 관련 시험 및 기능·계약·진행 문서.
검증 결과: Java 6u45 ICE·TURN·DTLS 및 공개 피어·Swing VP8 회귀 시험 44건 통과(build/p55-jre6/turn-pause-focused.log). 직접 후보가 응답하면 직접 경로를 사용했다. 직접 패킷을 버린 경우에는 릴레이를 지명해 양방향 DTLS 바이트를 대조하고 서버의 할당 삭제를 확인했다. Windows 수신 타이머가 일찍 끝날 때 STUN 재전송 기한을 다시 확인하도록 고쳤고 해당 시험 2건을 JVM 8회에서 재실행했다(build/p55-jre6/stun-gather-repeat.log). sourcecheck 97파일 위반 0건. 기준점 04609efa의 Maven -B -o -Pdesktop-video verify에서 5,651건 통과·실패 0건·건너뜀 29건(build/p55-jre6/verify-04609efa.log).
미해결 사항: TURN 공개 설정·릴레이 전용 정책과 Trickle, SCTP 부분 신뢰·혼잡 제어, 캡처·송신.
다음 작업 번호: P55-03-b4-c3.

=== P55-03-b4-c2-c2-b TURN 릴레이 데이터그램과 실제 UDP (2026-12-13) ===
현재 작업 번호: P55-03-b4-c2-c2 및 P55-03-b4-c2-c 완료.
완료한 내용: TURN 경로가 ICE 소켓에서 할당·인증·권한을 얻고, 송신을 Send로 감싸며 수신 Data를 실제 피어 주소로 복원한다. 릴레이만 종료한 뒤 기반 소켓을 유지한다.
변경 파일: TurnRoute, TurnTestServer, TurnRouteTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 TURN 집중 시험 6건 통과(build/p55-jre6/turn-relay-socket.log), sourcecheck 위반 0건. 로컬 서버 제어 및 릴레이 소켓을 구분하고 클라이언트·피어 데이터 왕복과 인증한 할당 삭제를 확인했다. 잘못된 비밀번호의 거부 뒤 같은 클라이언트 소켓을 재사용했다.
미해결 사항: ICE 릴레이 후보와 복수 경로 지명, 공개 TURN·Trickle 및 독립 브라우저 상호 운용.
다음 작업 번호: P55-03-b4-c2-d.

=== P55-03-b4-c2-c2-a TURN 피어 주소별 권한 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c2-c2-a 완료.
완료한 내용: TURN 서버에 주소별 CreatePermission을 요청하고 인증 성공부터 300초 동안 해당 주소의 포트로 Send·Data를 처리한다. 권한을 미리 갱신하고, 만료한 주소나 서버가 아닌 출처의 데이터는 거부한다.
변경 파일: TurnAllocation, TurnAllocationTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 TURN 집중 시험 9건 통과(build/p55-jre6/turn-permissions.log), sourcecheck 위반 0건. 인증 응답 전·후, 다른 포트와 다른 피어, 미응답 갱신·만료와 종료를 대조했다.
미해결 사항: TURN 소켓의 실제 데이터 전달과 ICE 릴레이 후보 선택.
다음 작업 번호: P55-03-b4-c2-c2-b.

=== P55-03-b4-c2-c1 TURN 할당 수명과 해제 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c2-c1 완료.
완료한 내용: 인증 범위의 릴레이 주소·관측 주소·수명을 기반으로 할당을 만든다. 서버 수명에 맞춰 갱신하고, 만료 시 늦은 응답을 버린다. 닫힘 또는 사용할 수 없는 할당에서는 인증한 수명 0초 Refresh를 생성한다.
변경 파일: TurnAllocation, TurnAllocationTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 TURN 집중 시험 10건 통과(build/p55-jre6/turn-allocation.log), sourcecheck 위반 0건. 제어 시계에서 조기 갱신, 확정 만료, 인증한 삭제 및 무결성 뒤 외부 주소를 확인했다.
미해결 사항: 피어 권한과 Send·Data 소켓 연계, 릴레이 ICE 후보.
다음 작업 번호: P55-03-b4-c2-c2.

=== STUN 수집 작업 풀의 정적 상태 검토 (2026-12-13) ===
현재 작업 번호: STUN 작업 풀 취소·검토 완료.
완료한 내용: 고정 소스 d19a7162 전체 검증에서 새 공유 STUN 풀 항목이 누락된 것을 확인했다. 정적 상태 검증 목록에 문서 참조가 없는 작업의 수명을 기록하고, 연결 종료 시 취소한 작업을 제한 큐에서 바로 제거한다.
변경 파일: RtcStunCandidates, RtcHostTransport, StaticStateAuditTest 및 진행 문서.
검증 결과: Java 6u45 정적 상태·공개 피어 집중 시험 4건 통과(build/p55-jre6/stun-static-audit.log), sourcecheck 위반 0건.
미해결 사항: 새 고정 소스 전체 검증과 TURN 할당·권한·릴레이 연계.
다음 작업 번호: P55-03-b4-c2-c.

=== P55-03-b4-c2-b3 TURN 인증 요청의 UDP 교환 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c2-b3 및 P55-03-b4-c2-b 완료.
완료한 내용: 랜덤 트랜잭션 식별자를 발급하고 재시도에서 유지한다. 401과 438 도전 뒤 신규 식별자를 쓰고, 지정 서버 주소에서 새 식별자로 인증한 성공 응답만 처리한다.
변경 파일: TurnTransaction, TurnTransactionTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 TURN 집중 시험 10건 통과(build/p55-jre6/turn-udp-transaction.log), sourcecheck 위반 0건. 로컬 UDP 서버에서 요청 유실·다른 출처·재전송·새 nonce·지연 인증 오류와 시간 초과를 재현했다.
미해결 사항: TURN 할당 수명·권한 갱신, 릴레이 및 ICE 후보 선택.
다음 작업 번호: P55-03-b4-c2-c.

=== P55-03-b4-c2-b2-b TURN 장기 인증의 유니코드 자격 증명 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c2-b2 완료.
완료한 내용: RFC 8265 OpaqueString으로 유니코드 자격 증명과 인증 영역 키를 준비한다. RFC 5892 결합·문맥을 확인하고 수신 nonce와 realm의 UTF-8 바이트를 요청에 같은 값으로 보낸다.
변경 파일: TurnProfile, TurnUnicodeData, TurnAuthentication, TurnAuthenticationTest, UnicodeNormalization, TextTransform, unicodegen 및 도구·진행 문서.
검증 결과: Java 6u45 STUN·TURN 집중 시험 9건 통과(build/p55-jre6/turn-opaque-string.log), sourcecheck 위반 0건. 한글, NFC, 전각과 대소문자 보존, Arabic과 Indic의 문맥 결합, 무시 문자·잘못된 UTF-8을 시험했다. RFC 8264·8265·5892와 Unicode 18.0.0의 DerivedJoiningType.txt·HangulSyllableType.txt를 같은 날 tools/webfetch로 조회했다.
미해결 사항: TURN 서버와 인증 Allocate 교환, 갱신·권한과 릴레이 선택.
다음 작업 번호: P55-03-b4-c2-b3.

=== P55-03-b4-c2-b2-a TURN 장기 인증의 도전과 응답 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c2-b2-a 완료.
완료한 내용: 첫 401 도전, 기존 MD5/HMAC-SHA1과 SHA-256 비밀번호·무결성, USERHASH, 오래된 nonce 교체를 처리한다. 최초 제시 목록을 에코하고 협상한 알고리즘이 빠진 nonce 갱신을 거부한다.
변경 파일: TurnAuthentication, TurnAuthenticationTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 TURN·STUN 인증 시험 7건 통과(build/p55-jre6/turn-authentication.log), sourcecheck 위반 0건. RFC 8489 MD5 키와 정오표의 SHA-256 판정, 서명 범위와 잘못된 nonce를 확인했다.
미해결 사항: 자격 증명의 다국어 처리, 실제 UDP 도전 교환, 할당·피어 권한·릴레이.
다음 작업 번호: P55-03-b4-c2-b2-b 및 P55-03-b4-c2-b3.

=== P55-03-b4-c2-b1 STUN HMAC-SHA256 무결성 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c2-b1 완료.
완료한 내용: ICE의 SHA-1 메시지와 함께 TURN 장기 인증용 전체 길이 HMAC-SHA256 속성을 작성하고 검증한다. 무결성 뒤에 붙는 속성은 인증한 범위에서 제외한다.
변경 파일: StunIntegrity, StunIntegrityTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 STUN·TURN·ICE 집중 시험 11건 통과(build/p55-jre6/turn-sha256.log), sourcecheck 위반 0건. 2026-12-13에 조회한 RFC 8489의 공식 정오표 6268과 패킷 및 다이제스트 전체를 대조했다.
미해결 사항: 장기 인증 알고리즘 협상, 401·438, TURN 서버 실행과 릴레이 경로.
다음 작업 번호: P55-03-b4-c2-b2.

=== P55-03-b4-c2-a TURN UDP 패킷 전송 형식 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c2-a 완료.
완료한 내용: RFC 8656의 Allocate·Refresh·CreatePermission 요청과 Send·Data 통지를 작성하거나 해석한다. 실제 피어 포트, IPv6 거래 식별자 마스크, 빈 데이터그램과 32비트 수명을 처리한다.
변경 파일: TurnWire, TurnWireTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 TURN·STUN 집중 시험 9건 통과(build/p55-jre6/turn-wire.log), sourcecheck 위반 0건. 기준점 6a3655db의 Maven -B -o -Pdesktop-video verify에서 5,638건 통과·실패 0건·건너뜀 26건(build/p55-jre6/verify-6a3655db.log).
미해결 사항: TURN 장기 인증·할당 상태, 피어 권한·릴레이와 공개 피어 연계.
다음 작업 번호: P55-03-b4-c2-b.

=== P55-03-b4-c1-c2-b 공개 ICE 서버 구성과 STUN 수집 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c1-c2-b 및 P55-03-b4-c1 완료.
완료한 내용: iceServers.urls의 UDP STUN 서버를 실제 후보 소켓에서 조회하고 다른 문서 작업을 진행하는 동안 새 주소를 수집한다. 세대별 SDP, 중복 응답 정리, 시간 초과 시 호스트 후보 및 대기 중 닫힘을 구현했다.
변경 파일: RtcStunCandidates, RtcHostTransport, RtcSignalingTasks, RtcPeerConnectionApi, RtcPeerConnectionApiTest, AGENTS.md 및 계약·진행 문서.
검증 결과: Java 6u45 공개 피어·데이터 채널·시그널링 집중 시험 15건 통과(build/p55-jre6/stun-public-final.log). 로컬 두 STUN 끝점, 유지한 UDP 출처, 별도 문서 타이머, 새 인증 정보와 포트, 시간 초과·닫힘을 확인했다. sourcecheck 위반 0건.
미해결 사항: TURN 할당·인증·전송과 공개 Trickle 이벤트, SCTP 부분 신뢰, 캡처와 송신.
다음 작업 번호: P55-03-b4-c2.

=== P55-03-b4-c1-c2-a UDP STUN 서버 URI (2026-12-13) ===
현재 작업 번호: P55-03-b4-c1-c2-a 완료.
완료한 내용: stun URI의 DNS 이름·숫자 주소와 포트를 조회 없이 해석한다. 기본 포트, 대소문자 및 명시 포트에서 동등한 끝점을 정리할 수 있다.
변경 파일: StunServer, StunServerTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 URI·Binding 집중 시험 5건 통과(build/p55-jre6/stun-server-uri.log), sourcecheck 위반 0건. 2026-12-13 RFC 7064 원문을 tools/webfetch로 조회했다.
미해결 사항: 공개 설정에 URI 목록을 연결하고 후보 세대의 비동기 수집을 검증한다.
다음 작업 번호: P55-03-b4-c1-c2-b.

=== P55-03-b4-c1-c1 서버 반사 후보와 변환 경로 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c1-c1 완료.
완료한 내용: SDP에서 서버 반사 후보의 매핑 주소와 기반 후보를 표현한다. 상대 SDP의 UDP 서버 반사 끝점을 검사하고 인증 응답에 들어 있는 관측 주소가 바인딩 주소와 달라도 후보를 선택한다.
변경 파일: IceCandidate, IceHostChecklist, IceHostConnection, IceHostChecklistTest, RtcSelectedDtlsTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 후보 수집·DTLS 집중 시험 11건 통과(build/p55-jre6/stun-translated-path.log), sourcecheck 위반 0건. 두 UDP 포트 변환기를 통과한 실제 인증 DTLS의 양방향 응용 바이트를 대조했다.
미해결 사항: 문서의 STUN 설정, 비동기 수집 및 후보의 세대 귀속.
다음 작업 번호: P55-03-b4-c1-c2.

=== P55-03-b4-c1-b 호스트 소켓에서 STUN 주소 수집 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c1-b 완료.
완료한 내용: ICE 호스트 후보와 같은 UDP 소켓에서 기한을 정해 STUN Binding을 재전송한다. 수집과 연결 검사의 수신 소유권을 구분하고 종료 시 수신을 즉시 해제한다.
변경 파일: IceStunGathering, IceHostConnection, IceStunGatheringTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 ICE·STUN·DTLS 집중 시험 17건 통과(build/p55-jre6/stun-host-gathering.log), sourcecheck 위반 0건. 동작 기준점 486b8bf5의 Maven -B -o -Pdesktop-video verify에서 5,630건 통과·실패 0건·건너뜀 27건(build/p55-jre6/verify-486b8bf5.log).
미해결 사항: SDP의 서버 반사 주소와 시그널링 연계, TURN 및 Trickle.
다음 작업 번호: P55-03-b4-c1-c.

=== P55-03-b4-c1-a STUN 서버 주소 매핑 트랜잭션 (2026-12-13) ===
현재 작업 번호: P55-03-b4-c1-a 완료.
완료한 내용: 외부 STUN 서버의 인증 없는 Binding 요청을 작성한다. 실제 송신 주소, 메서드, 트랜잭션 식별자와 지문을 확인한 뒤 IPv4·IPv6 XOR 매핑을 해석한다.
변경 파일: StunBinding, StunBindingTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 STUN 집중 시험 12건 통과(build/p55-jre6/stun-binding.log), sourcecheck 위반 0건. 2026-12-13 RFC 8489·8656·8838 원문을 tools/webfetch로 조회했다.
미해결 사항: 후보 소켓에서 서버에 질의하는 경로, 외부 후보와 TURN을 사용하는 시그널링.
다음 작업 번호: P55-03-b4-c1-b.

=== P55-03-b4-b2-b2-c3 공개 ICE 재시작과 VP8 복구 (2026-12-13) ===
현재 작업 번호: P55-03-b4-b2-b2-c3 및 P55-04 완료.
완료한 내용: restartIce와 createOffer의 iceRestart 옵션으로 호스트 후보의 새 인증 쌍에 연결한다. 기존 DTLS 연관의 채널과 수신 트랙을 종료한 뒤 새 연관에서 채널·트랙을 제공한다.
변경 파일: RtcPeerConnectionApi, RtcDataChannelApi, RtcDataChannelApiTest, RtcVp8PlaybackTest, AGENTS.md 및 기능·진행 문서.
검증 결과: Java 6u45 문서·공개 피어 시험 13건 통과(build/p55-jre6/public-ice-restart.log). 선택 TLS·비디오 클래스패스의 실제 Swing VP8 시험 2건 통과(build/p55-jre6/rtc-video-restart.log), 같은 공개 피어·video 요소에서 재시작한 경로의 보호 VP8 키 화면을 참조 픽셀과 대조했다.
미해결 사항: STUN 외부 매핑·TURN·Trickle, SCTP 부분 신뢰·혼잡 제어, 영상·오디오 캡처와 송신.
다음 작업 번호: P55-03-b4-c 및 P55-03-d2-c3.

=== P55-03-b4-b2-b2-c2 문서 시그널링의 ICE 재시작 소유권 (2026-12-13) ===
현재 작업 번호: P55-03-b4-b2-b2-c2 완료.
완료한 내용: 새 세대로 생성한 제안·응답의 소유권을 문서 작업 체인에 연결했다. 롤백은 임시 포트를 해제하며 확정된 새 경로가 연결될 때까지 기존 경로를 유지한다.
변경 파일: RtcSignalingTasks, RtcHostTransport, RtcSignalingTasksTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 문서 시그널링·공개 채널 시험 11건 통과(build/p55-jre6/rtc-restart-tasks-final.log). 두 문서의 실제 UDP 경로에서 롤백, 재시도, 새 쌍이 연결된 뒤 이전 포트 반환을 확인했다. sourcecheck 위반 0건.
미해결 사항: 공개 피어의 restartIce·제안 옵션과 미디어/데이터 교체 경로.
다음 작업 번호: P55-03-b4-b2-b2-c3.

=== P55-03-b4-b2-b2-c1 ICE 재시작 세대 준비 (2026-12-13) ===
현재 작업 번호: P55-03-b4-b2-b2-c1 완료.
완료한 내용: 기존 소켓을 닫지 않고 별도 후보 소켓과 새 ICE 자격 증명을 준비한다. 같은 SDP 원점 세션 ID와 직전에 지명한 ICE 역할을 보존하고 원격의 인증 정보 두 값이 바뀌었는지 검사한다.
변경 파일: IceHostConnection, RtcHostTransport, RtcHostTransportTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 ICE·DTLS 집중 시험 18건 통과(build/p55-jre6/ice-generation.log). 새 소켓·사용자 이름 조각·비밀번호, 원점 버전 및 취소 시 새 포트 해제를 확인했다. sourcecheck 위반 0건.
미해결 사항: 문서 시그널링 소유권과 롤백, 기존 경로 교체 및 공개 피어의 미디어 복구.
다음 작업 번호: P55-03-b4-b2-b2-c2.

=== 리디렉션의 Early Hints 검증 상태 대기 (2026-12-13) ===
현재 작업 번호: Early Hints 회귀 시험 수정 완료.
완료한 내용: 고정 소스 c9d68111 전체 실행에서 테스트가 도착 문서의 URL을 확정 전에 조회했다. 두 탐색이 끝나는 시점과 중간 clean의 빈 페이지가 확정되는 시점을 기다린다.
변경 파일: EarlyHintsNavigationTest와 이 문서.
검증 결과: Java 6u45의 EarlyHintsNavigationTest 18건과 리디렉션 시험의 별도 JVM 10회가 통과했다(build/p55-jre6/early-hints-redirect.log). sourcecheck 위반 0건.
미해결 사항: 최신 전체 회귀와 P55의 ICE 세대·나머지 기능.
다음 작업 번호: P55-03-b4-b2-b2-c1.

=== P55-03-b4-b2-b2-b 호스트 ICE 후보 여러 개 검사 및 전환 (2026-12-13) ===
현재 작업 번호: P55-03-b4-b2-b2-b 완료.
완료한 내용: 후보별로 새 검사와 재전송·검증·지명을 추적한다. 먼저 응답한 낮은 후보는 높은 후보의 검사 기한까지 대기하고 높은 후보가 응답하지 않으면 다음 후보를 검증해 지명한다.
변경 파일: IceHostConnection, RtcHostTransport, IceHostConnectionTest, RtcSelectedDtlsTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45 집중 시험 17건 통과(build/p55-jre6/ice-multiple-final.log). 낮은 후보의 조기 응답에서도 높은 후보를 택했고, 가장 높은 후보가 조용할 때는 다음 실제 UDP 후보에서 DTLS 응용 데이터를 전달했다. 기존 IPv4·IPv6, 동의, SCTP와 DCEP 경로의 검증도 유지했다.
미해결 사항: ICE 재시작 세대와 외부 후보 수집, 부분 신뢰 및 캡처·송신.
다음 작업 번호: P55-03-b4-b2-b2-c1.

=== P55-03-b4-b2-b2-a ICE 호스트 후보 체크리스트 (2026-12-13) ===
현재 작업 번호: P55-03-b4-b2-b2-a 완료.
완료한 내용: 컴포넌트·전송·주소 패밀리에 맞는 호스트 후보를 쌍 우선순위로 정렬하고 같은 주소의 중복과 목록 한도를 처리한다. 비공개 후보 이름은 별도로 유지한다.
변경 파일: IceHostChecklist, RtcHostTransport, IceHostChecklistTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 ICE 체크리스트 및 선택 DTLS 집중 시험 9건 통과(build/p55-jre6/ice-host-checklist.log). sourcecheck 위반 0건.
미해결 사항: 정렬된 후보들을 검사 스레드에서 순차적으로 시작하고 지명, 후보 전환과 새 ICE 세대를 구현한다.
다음 작업 번호: P55-03-b4-b2-b2-b.

=== P15-04-a 스크립트 병렬 가져오기 시험 안정화 (2026-12-13) ===
현재 작업 번호: P15-04-a 회귀 시험 수정 완료.
완료한 내용: 고정 소스 d29b3bb3의 전체 실행에서 파서 차단 스크립트의 스레드가 defer 스레드보다 먼저 실행됐을 때 시험이 실패했다. 차단 스크립트를 계속 대기시킨 상태에서 async와 defer 가져오기가 각각 시작하는지 기다려 병렬 동작을 검증한다.
변경 파일: ScriptLoadingTest와 이 문서.
검증 결과: JDK 6u45에서 ScriptLoadingTest 12건 및 문제가 난 시험을 별도 JVM 20회 실행해 모두 통과했다(build/p55-jre6/script-loading.log). sourcecheck 위반 0건.
미해결 사항: 최신 전체 회귀 및 P55의 남은 후보·송신 범위.
다음 작업 번호: P55-03-b4-b2-b2.

=== P55-03-b4-b2-b1 ICE 역할 충돌 복구 (2026-12-13) ===
현재 작업 번호: P55-03-b4-b2-b1 완료.
완료한 내용: 인증한 Binding 요청의 부호 없는 타이 브레이커에 따라 역할을 바꾸거나 487로 답한다. 활성 트랜잭션에 대응하는 인증 487을 받으면 타이 브레이커와 요청을 갱신한다.
변경 파일: IceBinding, IceHostConnection, IceBindingTest, IceHostConnectionTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 ICE·DTLS 집중 시험 20건 통과(build/p55-jre6/ice-role-conflict.log). 양쪽이 제어 또는 피제어 역할로 시작한 실제 IPv4 소켓의 지명, 다른 트랜잭션·인증 정보의 487 무시를 확인했다. sourcecheck 위반 0건.
미해결 사항: 복수 후보 검사·세대별 재시작과 경로 교체, 외부 매핑·릴레이, 데이터 부분 신뢰 및 캡처.
다음 작업 번호: P55-03-b4-b2-b2 및 P55-03-d2-c3.

=== P55-03-b4-b2-a ICE 선택 경로의 전송 동의 갱신 (2026-12-12) ===
현재 작업 번호: P55-03-b4-b2-a 완료.
완료한 내용: 지명한 주소로 4~6초 간격의 인증 Binding을 새 트랜잭션으로 보내고 30초 내 성공 응답에서 동의를 갱신한다. 기한이 지나거나 인증 403을 받으면 DTLS·응용 송신을 중단한다.
변경 파일: IceBinding, IceConsent, IceHostConnection, IceConsentTest, uicheck 데이터 피어, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 ICE·DTLS 집중 시험 17건 통과(build/p55-jre6/ice-consent.log). 독립 Chromium과 데이터 왕복 뒤 33초 넘게 양쪽 선택 경로를 유지했고 uicheck의 두 저장소 검사가 통과했다(build/p55-jre6/chrome-interop/swing-consent.log). RFC 7675 원문은 tools/webfetch로 조회했다(200).
미해결 사항: 역할 충돌, 복수 후보, ICE 재협상·릴레이, 데이터 부분 신뢰와 캡처.
다음 작업 번호: P55-03-b4-b2-b1 및 P55-03-d2-c3.

=== P55-03-d4-a Chromium과 WebRTC 데이터 채널 (2026-12-12) ===
현재 작업 번호: P55-03-d4-a 완료.
완료한 내용: 비디오 모듈 없이 Java 6u45 Swing과 독립 Chromium 159.0.0.0의 공개 WebRTC 피어에서 데이터 채널을 열고 닫았다.
변경 파일: tools/uicheck의 데이터 채널 양쪽 페이지와 사용 문서, AGENTS.md 및 기능·진행 문서.
검증 결과: SCTP 스트림 1을 실제 ICE·DTLS 경로로 협상했다. 한글 문자열과 3바이트 바이너리를 왕복한 뒤 Chromium의 채널 닫힘이 양쪽에 전달됐다. 양쪽 피어는 연결을 유지했고 uicheck 저장소 검사가 통과했다(build/p55-jre6/chrome-interop/swing-data-02.log).
미해결 사항: 부분 신뢰·혼잡 제어, 독립 브라우저 유실 및 재정렬 검증, ICE 재시작·릴레이와 캡처·송신.
다음 작업 번호: P55-03-d2-c3 및 P55-03-b4-b2.

=== P55-03-d3-c1 공개 RTCDataChannel과 문서 이벤트 (2026-12-12) ===
현재 작업 번호: P55-03-d3-c1 및 P55-03-a 완료.
완료한 내용: createDataChannel과 RTCDataChannelEvent를 노출하고 협상, 개설·메시지·버퍼 임계값·개별 닫힘을 문서 작업으로 연결했다.
변경 파일: RtcDataChannelApi, RtcPeerConnectionApi, RtcDataChannelApiTest, AGENTS.md 및 기능·진행 문서.
검증 결과: Java 6u45에서 공개 채널·피어와 시그널링 11건 통과(build/p55-jre6/public-data-channel-final.log). 실제 두 피어에서 양방향 한글 문장·슬라이스한 Uint8Array·Blob, 중간 종료 및 연결 유지까지 확인했다.
미해결 사항: 부분 신뢰 옵션, 독립 Chromium의 데이터 채널 검증, ICE 재시작·릴레이와 캡처·송신.
다음 작업 번호: P55-03-d4-a 및 P55-03-d2-c3.

=== P55-03-d2-c2-b · P55-03-d3-b2-b SCTP 채널 개별 종료 (2026-12-12) ===
현재 작업 번호: P55-03-d2-c2-b 및 P55-03-d3-b 완료.
완료한 내용: INIT·INIT ACK 및 상태 쿠키에 RE-CONFIG 협상을 연결했다. 송신 대기 바이트를 조회하고 양방향 스트림 재설정이 끝나면 해당 채널의 ID를 반환한다.
변경 파일: SctpInit, SctpStateCookie, SctpAssociation, SctpSender, SctpReconfig, RtcDataTransport, RtcDataChannels 및 집중 시험과 진행 문서.
검증 결과: JDK 6u45 컴파일·TLS 모듈을 포함한 집중 시험 39건 통과(build/p55-jre6/sctp-channel-close.log). 두 피어가 4,096바이트 메시지를 전달한 뒤 개별 채널을 닫고 같은 ID를 다시 열었다. 다른 채널은 계속 열려 있었다. sourcecheck 위반 0건.
미해결 사항: 공개 RTCDataChannel 및 피어 문서 이벤트, 부분 신뢰·스트림 순서·동적 혼잡 제어, Chromium 데이터 채널 검증.
다음 작업 번호: P55-03-d3-c 및 P55-03-d2-c3.

=== P55-03-d2-c2-a SCTP 스트림 재설정 상태와 재전송 (2026-12-12) ===
현재 작업 번호: P55-03-d2-c2-a 완료.
완료한 내용: 송신 스트림별 재설정 요청을 단일 전송으로 순서 처리한다. 상대가 명시한 마지막 TSN 수신까지 재설정을 보류하고 응답 재전송을 상태 변화 없이 처리한다.
변경 파일: SctpStreamResets, SctpStreamResetsTest, AGENTS.md 및 진행 문서.
검증 결과: JDK 6u45 컴파일 및 SCTP 집중 시험 39건 통과(build/p55-jre6/sctp-resets.log), sourcecheck 위반 0건.
미해결 사항: SCTP 확장 협상과 DATA 윈도에 상태 연결, DCEP 채널 닫힘·ID 재할당.
다음 작업 번호: P55-03-d2-c2-b 및 P55-03-d3-b2-b.

=== P55-03-d2-c1 SCTP 스트림 재설정 프레이밍 (2026-12-12) ===
현재 작업 번호: P55-03-d2-c1 완료.
완료한 내용: 대상 스트림과 마지막 DATA TSN을 담은 RE-CONFIG 요청·응답을 읽고 쓴다. 묶음의 TLV 길이와 패딩을 확인한다.
변경 파일: SctpReconfig, SctpReconfigTest, AGENTS.md 및 진행 문서.
검증 결과: JDK 6u45 컴파일 및 집중 시험 37건 통과(build/p55-jre6/sctp-reconfig.log). tools/webfetch로 RFC 6525·3758·4820을 Zulu 25에서 조회했다(HTTP 200). sourcecheck 위반 0건.
미해결 사항: DTLS 경로에서 확장을 협상하고 실제 SCTP 스트림과 개별 채널을 재설정한다. 부분 신뢰와 혼잡 제어는 후속 항목에 있다.
다음 작업 번호: P55-03-d2-c2 및 P55-03-d3-b2-b.

=== P55-03-d3-b2-a 선택 경로의 DCEP 양방향 채널 (2026-12-12) ===
현재 작업 번호: P55-03-d3-b2-a 완료.
완료한 내용: 양쪽이 DCEP OPEN과 ACK를 교환하고 DTLS 역할에 맞는 스트림 ID를 배정한다. 외부 협상 채널은 명시 ID를 쓰며 경로 종료에서 관련 채널을 모두 비운다.
변경 파일: RtcDataChannels, RtcDataTransport, RtcDataTransportTest, AGENTS.md 및 진행 문서.
검증 결과: JDK 6u45 컴파일, TLS 모듈을 포함한 Java 6 집중 시험 34건 통과(build/p55-jre6/dcep-transport.log). 서로 다른 역할에서 개설한 채널로 문자열과 바이너리를 실제 UDP 경로에서 보냈다. sourcecheck 위반 0건.
미해결 사항: 개별 스트림 리셋과 채널 버퍼, 부분 신뢰 및 문서 API.
다음 작업 번호: P55-03-d3-b2-b 및 P55-03-d2-c.

=== P55-03-d3-b1 SCTP와 선택 DTLS 경로 연동 (2026-12-12) ===
현재 작업 번호: P55-03-d3-b1 완료.
완료한 내용: 협상한 데이터 섹션의 양쪽 SCTP 포트와 메시지 크기, DTLS 역할을 바인딩했다. 인증한 ICE·DTLS 경로에서만 SCTP를 시작하고 하위 경로 닫힘을 연결했다.
변경 파일: RtcHostTransport, SctpAssociation, RtcDataTransport, RtcDataTransportTest, AGENTS.md 및 진행 문서.
검증 결과: JDK 6u45로 컴파일하고 비디오 JAR 없이 TLS JAR를 포함한 실제 두 루프백 피어에서 SCTP 33건이 통과했다(build/p55-jre6/sctp-dtls-all.log). 보호 전송 경로 회귀를 포함한 별도 6건도 통과했다(build/p55-jre6/sctp-dtls.log). sourcecheck 위반 0건.
미해결 사항: DCEP 개설과 공개 채널 상태·이벤트, 부분 신뢰·스트림 재설정, 독립 브라우저의 데이터 채널 검증.
다음 작업 번호: P55-03-d3-b2-a 및 P55-03-d2-c.

=== P55-03-d3-a DCEP 메시지와 SCTP 페이로드 유형 (2026-12-12) ===
현재 작업 번호: P55-03-d3-a 완료.
완료한 내용: DCEP OPEN/ACK와 채널 정책, 텍스트·바이너리 PPID를 처리한다. Java 6 UTF-8 디코더가 받아들인 비정규 서로게이트 시퀀스를 UTF-8 재인코딩 검사로 거부한다.
변경 파일: DcepMessage, DcepMessageTest, AGENTS.md 및 진행 문서.
검증 결과: JDK 6u45로 변경 파일을 컴파일하고 기존 TestRunner에서 net.rtc.sctp를 실행해 32건 통과(build/p55-jre6/dcep-checked.log). 초기 Maven 실행의 비정규 UTF-8 실패는 수정했다. sourcecheck 위반 0건.
미해결 사항: 선택 DTLS 전송에서 SCTP·DCEP 개설과 문서 채널 API, 부분 신뢰 및 스트림 리셋.
다음 작업 번호: P55-03-d3-b1 및 P55-03-d2-c.

=== P55-03-d2-b3 SCTP 연관의 데이터 전달 (2026-12-12) ===
현재 작업 번호: P55-03-d2-b3 및 P55-03-d2-b 완료.
완료한 내용: 연관에서 DATA와 SACK을 교환하고 인증된 COOKIE ECHO에 묶인 DATA도 처리한다. 정상 종료는 미확인 송신분이 전달될 때까지 기다린다.
변경 파일: SctpAssociation, SctpSender, SctpReceiver, SctpAssociationTest, AGENTS.md 및 진행 문서.
검증 결과: mvn -B -o -pl browser -am -Dtest.filter=net.rtc.sctp test 빌드 성공, Java 6u45 집중 시험 29건 통과. sourcecheck 위반 0건.
미해결 사항: 스트림 순서, 부분 신뢰·동적 혼잡 제어, DCEP 및 문서 API. DCEP 전송 형식은 이 작업에 의존하지 않으므로 구현을 시작할 수 있다.
다음 작업 번호: P55-03-d2-c 및 P55-03-d3-a.

=== P55-03-d2-b2 SCTP 송신 창과 조각 재전송 (2026-12-12) ===
현재 작업 번호: P55-03-d2-b2 완료.
완료한 내용: 유한 송신 버퍼에서 DATA 조각 TSN을 할당하고 누적·간격 확인, 확인 철회와 타임아웃, 상대 수신 윈도와 진단 전송을 적용했다.
변경 파일: SctpSender, SctpSenderTest, AGENTS.md 및 진행 문서.
검증 결과: mvn -B -o -pl browser -am -Dtest.filter=net.rtc.sctp test 빌드 성공, Java 6u45 집중 시험 26건 통과. sourcecheck 위반 0건.
미해결 사항: 연관에서 DATA/SACK를 교환하고 송신분이 남았을 때 종료를 지연하는 연결, 동적 혼잡 제어·부분 신뢰.
다음 작업 번호: P55-03-d2-b3.

=== P55-03-d2-b1 SCTP 수신 창과 메시지 조립 (2026-12-12) ===
현재 작업 번호: P55-03-d2-b1 완료.
완료한 내용: 유한 수신 창에서 TSN 재정렬·중복을 관리하고 순번의 32비트 랩을 포함해 DATA 조각을 재조립한다. SACK에 수신 구간과 남은 용량을 기록한다.
변경 파일: SctpData, SctpReceiver, SctpReceiverTest, AGENTS.md 및 진행 문서.
검증 결과: mvn -B -o -pl browser -am -Dtest.filter=net.rtc.sctp test 빌드 성공, Java 6u45 집중 시험 23건 통과. sourcecheck 위반 0건.
미해결 사항: 송신·유실 재전송과 연관 연결, 스트림별 전달과 부분 신뢰.
다음 작업 번호: P55-03-d2-b2.

=== P55-03-d2-a3 SCTP 종료와 타이머 해제 (2026-12-12) ===
현재 작업 번호: P55-03-d2-a3 및 P55-03-d2-a 완료.
완료한 내용: 단일 연관의 정상 종료·동시 종료·ABORT·하위 전송 닫힘을 처리하고 종료 확인 유실 시 반사 태그로 재확인한다.
변경 파일: SctpAssociation, SctpAssociationTest, AGENTS.md 및 진행 문서.
검증 결과: mvn -B -o -pl browser -am -Dtest.filter=net.rtc.sctp test 빌드 성공, Java 6u45 집중 시험 20건 통과. 별도 고정 소스 1f2ba616에서 mvn -B -o -Pdesktop-video verify는 5,575건 통과·실패 0·건너뜀 30건이다(build/p55-jre6/verify-1f2ba616.log). 건너뛴 항목은 선택 모듈·외부 TLS/Opus 자료·Java Sound 장치 조건이었다.
미해결 사항: 정상 종료에서 미확인 송신 데이터는 전송 상태를 연결하는 단위에서 함께 처리한다. 공개 데이터 채널 및 ICE 재시작·릴레이, 캡처·송신은 다음 단계에 남아 있다.
다음 작업 번호: P55-03-d2-b1.

=== P55-03-d2-a2 SCTP 연관 설정과 재전송 (2026-12-12) ===
현재 작업 번호: P55-03-d2-a2 완료.
완료한 내용: 단일 DTLS 경로에서 쓸 SCTP의 능동·수동 초기화와 동시 시작을 구현했다. 초기화 상태는 인증한 쿠키의 양쪽 태그와 포트가 일치할 때 확정하며 유실된 설정 데이터그램은 재전송한다.
변경 파일: SctpAssociation, SctpAssociationTest, AGENTS.md 및 진행 문서.
검증 결과: mvn -B -o -pl browser -am -Dtest.filter=net.rtc.sctp test 빌드 성공, Java 6u45 집중 시험 17건 통과. sourcecheck 위반 0건.
미해결 사항: 종료, SCTP 전송·조각·흐름 제어, DTLS 및 데이터 채널 통합. 이미 열린 연관의 SCTP 재시작과 송신 측 만료 쿠키 복구는 후속 상호 운용 범위에서 확인한다.
다음 작업 번호: P55-03-d2-a3.

=== P55-03-d2-a1 SCTP 상태 쿠키 인증 (2026-12-12) ===
현재 작업 번호: P55-03-d2-a1 완료.
완료한 내용: 경로별 키로 SCTP 응답자의 태그·포트·초기 순번·수신 윈도·스트림과 발급 시각을 인증한다.
변경 파일: SctpStateCookie, SctpStateCookieTest, AGENTS.md 및 진행 문서.
검증 결과: mvn -B -o -pl browser -am -Dtest.filter=net.rtc.sctp test 빌드 성공, Java 6u45 집중 시험 12건 통과. sourcecheck 위반 0건.
미해결 사항: 연결 상태에서 쿠키 발급·검사, 유실 복구와 종료.
다음 작업 번호: P55-03-d2-a2.

=== P55-03-d1-b2 SCTP 데이터와 선택 확인 응답 (2026-12-12) ===
현재 작업 번호: P55-03-d1-b2 및 P55-03-d1 완료.
완료한 내용: DATA의 조각 플래그, TSN·스트림 순번·PPID, SACK의 누적 TSN·수신 윈도·수신 구간·중복 순번을 읽고 쓴다.
변경 파일: SctpData, SctpSack, SctpDataTest, AGENTS.md 및 진행 문서.
검증 결과: mvn -B -o -pl browser -am -Dtest.filter=net.rtc.sctp test 빌드 성공, Java 6u45 집중 시험 10건 통과(sourcecheck 위반 0건).
미해결 사항: SCTP 상태·전송 재시도와 DTLS·DCEP 통합.
다음 작업 번호: P55-03-d2-a1.

=== P55-03-d1-b1 SCTP 초기화 필드와 쿠키 (2026-12-12) ===
현재 작업 번호: P55-03-d1-b1 완료.
완료한 내용: INIT/INIT ACK의 태그, 수신 윈도, 스트림 수, 첫 순번과 TLV 매개변수를 처리한다. 수신 쿠키를 COOKIE ECHO에 옮기고 COOKIE ACK의 빈 값을 검증한다.
변경 파일: SctpInit, SctpInitTest, AGENTS.md 및 진행 문서.
검증 결과: mvn -B -o -pl browser -am -Dtest.filter=net.rtc.sctp test 빌드 성공. Java 6u45의 집중 시험 7건 통과. sourcecheck 위반 0건.
미해결 사항: DATA·SACK, 연결 상태 및 데이터 채널 연동.
다음 작업 번호: P55-03-d1-b2.

=== P55-03-d1-a SCTP 공통 헤더와 CRC32C (2026-12-12) ===
현재 작업 번호: P55-03-d1-a 완료.
완료한 내용: SCTP의 포트·검증 태그와 청크 길이·패딩을 읽고 쓴다. 패킷의 CRC32C를 검사하고 INIT의 0 태그와 단독 청크를 검증한다.
변경 파일: SctpPacket, SctpPacketTest, AGENTS.md 및 진행 문서.
검증 결과: mvn -B -o -pl browser -am -Dtest.filter=SctpPacketTest test 빌드 성공, Java 6u45의 집중 시험 4건 통과. JDK 25 CRC32C로 만든 바이트와 대조, sourcecheck 위반 0건.
미해결 사항: 청크별 값과 SCTP 연결 상태, DTLS·데이터 채널 연동.
다음 작업 번호: P55-03-d1-b.

=== P55-03-d SCTP·DCEP 검증 단위 계획 (2026-12-12) ===
현재 작업 번호: P55-03-d1-a 착수.
완료한 내용: SCTP 패킷, 연결 상태, 문서 API 및 독립 브라우저 검증의 하위 작업과 완료 조건을 정했다.
변경 파일: AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: tools/webfetch로 RFC 9260, 8831, 8832 원문을 열었다. 모두 Zulu 25에서 HTTP 200.
미해결 사항: SCTP와 DCEP 코드 및 Java 6 검증.
다음 작업 번호: P55-03-d1-a.

=== P55-04-c3-c2-c 독립 Chromium VP8 수신과 표시 (2026-12-12) ===
현재 작업 번호: P55-04-c3-c2-c 및 DTLS 상호 운용 P55-03-c 완료.
완료한 내용: 독립 Chromium 159.0.0.0과 Java 6u45 Swing의 영상 전용 ICE·DTLS·SRTP를 연결하고 수신 화면을 컴포넌트에서 확인했다.
변경 파일: tools/uicheck의 UiCheck 및 사용 문서, video/README.md, AGENTS.md, 진행 문서와 기능 표.
검증 결과: 별도 두 루프백 실행에서 양쪽 connected, 첫 VP8 프레임 96×70을 확인했다. 두 번째 실행에서 EDT에 그린 PNG의 빨강·파랑·노랑 영역을 확인했다. build/p55-jre6/chrome-interop의 swing-live.log, swing-panel.log 및 vp8-chrome-panel.png.
미해결 사항: 같은 피어의 ICE 재시작과 전송 복구, 데이터 채널·복수 후보·릴레이, 영상·오디오 캡처와 송신.
다음 작업 번호: P55-03-d 및 P55-03-b4-b2.

=== P55-03-b4-b1 인증 Binding의 피어 반사 주소 학습 (2026-12-12) ===
현재 작업 번호: P55-03-b4-b1 완료.
완료한 내용: 숫자 후보가 없는 독립 피어의 .local SDP 후보에서 인증된 STUN Binding 요청의 실제 출발지를 학습한다. 검증되지 않은 주소를 잠그거나 응답하지 않는다.
변경 파일: IceHostConnection, RtcHostTransport, IceHostConnectionTest, RtcSelectedDtlsTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 실제 선택 소켓·DTLS 시험 11건 통과(build/p55-jre6/ice-peer-reflexive.log), 변경 Java 4개 sourcecheck 통과. 별도 Chromium 페이지와 Swing 수신 피어가 양쪽 connected 상태를 보고했고 VP8 96×70 첫 화면을 디코딩했다(build/p55-jre6/chrome-interop/swing-03.log).
미해결 사항: 독립 Chromium과 연결 중 실제 창 화면을 저장해 확인한다. ICE 복수 후보·동의·재시작·STUN 서버·TURN은 이어지는 단계에 남아 있다.
다음 작업 번호: P55-04-c3-c2-c와 P55-03-d.

=== P55-04-c3-c2-c Chromium 상호 운용 첫 시험 (2026-12-12) ===
현재 작업 번호: P55-04-c3-c2-c 및 P55-03-b4-b1 진행 중.
완료한 내용: 기존 uicheck 루프백 도구에 합성 VP8 송신·Swing 수신 페이지와 진단을 추가했다. Chromium의 실제 제안과 Java 6 Swing의 응답을 교환했다.
변경 파일: tools/uicheck의 EchoServer, UiCheck, 시험 페이지와 안내, AGENTS.md 및 이 문서.
검증 결과: 도구 Java 6 컴파일·sourcecheck 통과. 독립 Chromium의 호스트 후보가 mDNS 이름이어서 SDP 교환 뒤 ICE가 실패했다(build/p55-jre6/chrome-interop/swing-02.log). 별도 고정 소스 708e14f5의 mvn -B -o -Pdesktop-video verify는 5,591건 통과·실패 0·건너뜀 10건이다(build/p55-jre6/verify-708e14f5.log). 선택 TLS 연동 8건과 Java Sound 믹서 2건을 건너뛰었고 TLS·비디오 집중 연동은 별도 클래스패스로 검증했다.
미해결 사항: 인증한 수신 STUN에서 피어 반사 주소 학습, 독립 브라우저의 ICE·DTLS·영상 표시.
다음 작업 번호: P55-03-b4-b1 및 P55-04-c3-c2-c.

=== P55-04-c3-c2-b 공개 RTCPeerConnection의 VP8 수신 (2026-12-12) ===
현재 작업 번호: P55-04-c3-c2-b 완료.
완료한 내용: Window에서 공개 피어 생성·SDP 프라미스·설명 조회·상태·종료와 VP8 수신 트랙 이벤트를 제공한다. 공개 피어에서 받아 브라우저 배치의 video.srcObject를 통해 실제 Swing 화면을 그렸다.
변경 파일: RtcPeerConnectionApi, RtcSessionDescriptionApi, RtcSignalingTasks, MediaStreamApi, WebApis, DomBridge, RtcHostTransport, 관련 시험, AGENTS.md 및 진행 문서.
검증 결과: 선택 TLS·비디오 모듈 Java 6u45 시험 11건 통과(build/p55-jre6/public-rtc-video.log), 모듈 미포함 경로 1건 통과(build/p55-jre6/public-rtc-no-module.log), 변경 Java 9개 sourcecheck 통과.
미해결 사항: 독립 브라우저의 SDP·ICE/DTLS/영상 상호 운용, 완전한 ICE 후보 API와 STUN/TURN, SCTP/DCEP 및 캡처·송신.
다음 작업 번호: P55-04-c3-c2-c 및 P55-03-d.

=== P55-04-c3-c2-a 문서 작업의 VP8 SDP·수신 트랙 (2026-12-12) ===
현재 작업 번호: P55-04-c3-c2-a 완료.
완료한 내용: 문서 시그널링 작업에서 비디오 공급자가 활성일 때 수신 전용 VP8 제안과 응답을 생성하고, SDP 오류는 확정 전에 거절한다. 호환 응답은 문서의 수신 트랙으로 전달한다.
변경 파일: RtcSignalingTasks, RtcSignalingSession, RtcVp8Sdp, RtcHostTransport, 관련 시험, AGENTS.md 및 진행 문서.
검증 결과: 선택 TLS·비디오 모듈을 포함한 Java 6u45의 문서 SDP·전송 시험 18건 통과(build/p55-jre6/vp8-signaling-tasks.log), 변경 Java 7개 sourcecheck 통과.
미해결 사항: 공개 피어 설명·이벤트·종료와 독립 브라우저, 데이터 채널 및 캡처.
다음 작업 번호: P55-04-c3-c2-b 및 P55-03-d.

=== P55-04-c3-c1 데스크톱 비디오 선택 배포와 콘텐츠 설정 (2026-12-12) ===
현재 작업 번호: P55-04-c3-c1 완료.
완료한 내용: desktop-video 프로필이 별도 실행 JAR에 선택 모듈을 포함한다. 콘텐츠 설정의 비디오 사용을 기본 해제하고 사용 가능 시 기존·신규 탭과 팝업에 저장·적용한다.
변경 파일: desktopapp POM·어셈블리, Settings, SettingsDialog, BrowserTab, 관련 시험 및 문서.
검증 결과: Java 6u45의 기본·비디오 포함 데스크톱 빌드 각각 72건 통과와 java -jar smoke 성공(build/p55-jre6/desktop-default.log, desktop-optional-video.log), 변경 Java 6개 sourcecheck 통과. JDK 6 jar tf에서 비디오 포함 JAR의 VP8 공급자를 확인했다.
미해결 사항: 공개 피어 진입점의 영상 제안·응답, 독립 브라우저 연동, SCTP/DCEP·캡처. 41e039ff 이후 시작한 전체 reactor는 브라우저 4,409건 통과 후 실행 중 바뀐 비디오 통합 시험이 앞서 컴파일한 브라우저 API를 참조해 멈췄다(build/p55-jre6/verify-media-stream.log). 이후 모든 연결 모듈을 다시 빌드한 선택 배포 검증은 성공했다.
다음 작업 번호: P55-04-c3-c2-a 및 P55-03-d.

=== P55-04-c3-b video.srcObject에서 보호 VP8 화면을 Swing에 표시 (2026-12-12) ===
현재 작업 번호: P55-04-c3-b 완료.
완료한 내용: video.srcObject가 MediaStream을 선택해 화면, 재생·일시정지, 비탐색 시간축과 URL 소스 복귀를 처리한다. 기존 Swing 컴포넌트의 문서 큐에서 실제 선택 VP8 스트림을 할당해 화면을 그렸다.
변경 파일: MediaElements, MediaBindings, MediaRanges, RtcMediaStreamTest, RtcVp8PlaybackTest, AGENTS.md 및 진행 문서.
검증 결과: 선택 TLS·비디오 모듈을 포함한 Java 6u45의 영상 요소·실제 SRTP·Swing 렌더링 회귀 28건 통과(build/p55-jre6/video-src-object.log), 변경 Java 5개 sourcecheck 통과.
미해결 사항: 문서가 직접 생성할 수 있는 공개 피어 진입점, 독립 브라우저와 데스크톱 선택 배포, 데이터 채널과 캡처.
다음 작업 번호: P55-04-c3-c1 및 P55-03-d.

=== P55-04-c3-a2 협상 피어의 수신 영상 트랙 이벤트 (2026-12-12) ===
현재 작업 번호: P55-04-c3-a 완료.
완료한 내용: 문서가 협상한 수신 경로를 선택 실시간 비디오 모듈에 붙이고 안정된 MediaStream을 제공한다. 수신 스레드의 화면과 종료를 문서 작업으로 전달한다.
변경 파일: MediaStreamApi, WebApis, WindowGlobals, PageScripts, RtcHostTransport, RtcMediaStreamTest, RtcSelectedDtlsTest, AGENTS.md 및 진행 문서.
검증 결과: 선택 TLS 모듈로 Java 6u45의 실제 피어·문서 트랙 회귀 8건 통과(build/p55-jre6/rtc-media-stream-events.log), 변경 Java 7개 sourcecheck 통과. 실제 선택 ICE 경로의 RTP에서 문서 unmute·ended의 신뢰 표지와 종료 시 복호기 해제를 확인했다.
미해결 사항: video.srcObject 전환과 Swing 표시, 공개 피어·독립 브라우저·데스크톱.
다음 작업 번호: P55-04-c3-b와 P55-03-d.

=== P55-04-c3-a1 Window의 MediaStream과 MediaStreamTrack (2026-12-12) ===
현재 작업 번호: P55-04-c3-a1 완료.
완료한 내용: Window에서 MediaStream을 구성·복제하고 수신 영상 트랙의 식별자, 활성/정지 상태, 반복 가능한 트랙 목록과 이벤트 속성을 읽을 수 있다.
변경 파일: MediaStreamApi, WebApis, MediaStreamApiTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 웹 스트림과 RTC 설명 회귀 5건 통과(build/p55-jre6/media-stream-api.log), 변경 Java 3개 sourcecheck 통과.
미해결 사항: 실제 수신 화면을 문서의 트랙으로 전달하는 통합 시험, video.srcObject와 Swing 표시. 앞선 d8631c12 전체 검증이 ScriptLoadingTest 및 WebAudioOutputScriptTest의 순서 검사 2건에서 중단됐다(build/p55-jre6/verify-vp8-media.log). 두 실패 사례는 같은 빌드로 개별 재실행해 모두 통과했다(build/p55-jre6/retry-script-loading.log, retry-web-audio.log).
다음 작업 번호: P55-04-c3-a2 및 P55-03-d.

=== P55-04-c2 SRTP 수신의 실제 VP8 프레임 복호 (2026-12-12) ===
현재 작업 번호: P55-04-c2 완료.
완료한 내용: 인증된 완성 프레임을 전용 미디어 스레드에서 복호하고 RGB 화면과 RTP 시각을 게시한다. 원격 종료에서 대기 복호를 깨우고 화면과 참조를 해제한다.
변경 파일: RtcLiveVideo, RtcHostTransport, RtcVp8Transport, RtcVp8PlaybackTest, AGENTS.md 및 진행 문서.
검증 결과: 선택 TLS와 비디오 모듈을 함께 쓴 Java 6u45 시험 18건 통과(build/p55-jre6/vp8-live-playback.log), 변경 Java 4개 sourcecheck 통과. 실제 UDP로 나눈 VP8 키·인터 프레임의 전체 RGB 픽셀, RTP 시각 넘김, 손실 후 인증 PLI와 다음 키 복구, 원격 종료의 이미지 해제를 검증했다.
미해결 사항: 웹 MediaStream/트랙과 Swing의 video.srcObject, 데스크톱 선택 배포 및 독립 WebRTC 피어.
다음 작업 번호: P55-04-c3-a와 P55-03-d.

=== P55-04-c1 선택 비디오 모듈의 실시간 VP8 복호 인터페이스 (2026-12-12) ===
현재 작업 번호: P55-04-c1 완료.
완료한 내용: 선택 비디오 모듈에 완전한 VP8 프레임을 복호하는 독립 세션을 제공한다. 유실·복호 실패 뒤 새 키 프레임에서 참조를 확보하고 기존 WebM 재생과 화면 변환을 공유한다.
변경 파일: LiveVideoProvider, LiveVideoDecoder, LiveVp8Video, Vp8Display, WebmVideoProvider, WebmVp8Video, Vp8FrameHeaderTest, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 실제 VP8 RTP 그림 복호, 참조 복구, WebM·Swing 회귀 28건 통과(build/p55-jre6/live-vp8-provider.log), 변경 Java 7개 sourcecheck 통과.
미해결 사항: 인증한 선택 RTP에서 복호 작업을 구동하고 MediaStream 트랙과 Swing 표시, 데스크톱 배포를 연결한다.
다음 작업 번호: P55-04-c2 및 P55-03-d.

=== P55-04-b3-c2-b VP8 SDP 제안·응답과 보호 영상 (2026-12-12) ===
현재 작업 번호: P55-04-b 완료.
완료한 내용: 독립 VP8 영상 SDP와 실제 로컬 후보를 생성하고 송수신 방향, PLI와 RTCP 크기를 협상한다. 수신 SSRC를 알리지 않은 경우 인증한 패킷으로 확인한다.
변경 파일: RtcHostTransport, RtcDataSdpWriter, RtcVp8Transport, IceHostConnection, RtcVp8Sdp, SrtpRtp, SrtpRtcp, 관련 시험, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45의 SDP·실제 ICE/DTLS 영상·SRTP·SRTCP 시험 20건 통과(build/p55-jre6/negotiated-vp8-ice.log), 변경 Java 9개 sourcecheck 통과.
미해결 사항: 독립 영상 전송을 선택 비디오 복호기·MediaStream·Swing에 연결한다. 데이터와 영상의 혼합 BUNDLE, 독립 WebRTC 피어와 SCTP/DCEP·캡처 작업이 남았다.
다음 작업 번호: P55-04-c 및 P55-03-d.

=== P55-04-b3-c2-a 공통 ICE·DTLS SDP 전송 설정 (2026-12-12) ===
현재 작업 번호: P55-04-b3-c2-a 완료.
완료한 내용: 섹션별 ICE 인증 정보·후보와 DTLS 역할·지문 읽기, 로컬 전송·후보 속성 쓰기를 미디어 형식과 분리했다.
변경 파일: RtcSdpTransport, RtcDataSdp, RtcDataSdpWriter, IceBinding, IceCandidate, IceCredentials, AGENTS.md 및 진행 문서.
검증 결과: Java 6u45에서 SDP와 ICE·DTLS 선택 경로 회귀 17건 통과(build/p55-jre6/sdp-common-transport.log), 변경 Java 6개 sourcecheck 통과. d89df9bb의 mvn -B -o verify는 5,579건 통과·실패 0·건너뜀 4건이다(build/p55-jre6/verify-srtp-rtp.log). 건너뛴 항목은 Java Sound 믹서 2건과 선택 TLS 모듈 연동 2건이다. 선택 TLS 연동은 모듈 클래스패스로 별도 통과했다.
미해결 사항: 로컬 영상 제안과 응답 및 실제 UDP 경로 선택, 공개 WebRTC와 표시.
다음 작업 번호: P55-04-b3-c2-b 및 P55-03-d.

=== P55-04-b3-c1 VP8 SDP 영상·피드백 속성 (2026-12-12) ===
현재 작업 번호: P55-04-b3-c1 완료.
완료한 내용: VP8 90kHz 매핑과 활성 영상 섹션, 방향, RTCP 다중화·PLI·축소 크기와 선택 SSRC를 읽는다. 제공한 매핑과 응답 방향을 교차 검사한다.
변경 파일: RtcVp8Sdp, RtcVp8SdpTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 VP8 영상과 데이터 SDP 시험 8건 통과(build/p55-jre6/vp8-sdp.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 로컬 SDP 생성과 ICE/DTLS 전송 매개변수 연계, 공개 피어·미디어 트랙·화면.
다음 작업 번호: P55-04-b3-c2 및 P55-03-d.

=== P55-04-b3-b 같은 UDP 소켓의 보호 VP8과 손실 피드백 (2026-12-12) ===
현재 작업 번호: P55-04-b3-b 완료.
완료한 내용: 선택 ICE 소켓에서 STUN, DTLS, 보호 RTP와 RTCP를 분리한다. VP8 압축 화면을 재조립하고 참조 유실 또는 큐 포화 때 인증한 PLI를 보낸다. 원격 종료에서 키와 큐를 지우고 소켓을 해제한다.
변경 파일: RtcVp8Transport, IceHostConnection, RtcHostTransport, RtcpPictureLoss, RtcSelectedDtlsTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 실제 선택 UDP 경로와 ICE·SRTCP 시험 13건 통과(build/p55-jre6/selected-ice-vp8.log), 변경 Java 5개 sourcecheck 통과. 합성 RTP 화면의 키 프레임 요청·복구, 수신 큐 한도와 원격 종료 후 포트 재사용을 확인했다.
미해결 사항: 웹 API의 SDP 영상 협상, 실제 디코더 연동과 Swing 표시, 데이터 채널·독립 피어.
다음 작업 번호: P55-04-b3-c 및 P55-03-d.

=== P55-04-b3-a 선택 ICE 경로의 방향별 DTLS-SRTP 키 (2026-12-12) ===
현재 작업 번호: P55-04-b3-a 완료.
완료한 내용: 선택 TLS 모듈의 미디어 모드와 DTLS-SRTP exporter를 브라우저 경로에 연결했다. Finished 이후에만 60바이트의 원격·로컬 키를 구분한다.
변경 파일: RtcDtlsTransport, RtcHostTransport, RtcSelectedDtlsTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: 선택 TLS 모듈을 포함한 Java 6u45에서 실제 ICE 소켓의 DTLS 시험 3건 통과(build/p55-jre6/dtls-selected-media-keys.log), 변경 Java 3개 sourcecheck 통과. 송신 키·솔트와 상대 수신 값의 일치, 인증 전·종료 후 및 데이터 전용 연결의 키 미제공을 확인했다.
미해결 사항: SDP 미디어 협상, 같은 소켓의 보호 RTP·RTCP와 실제 복호·표시.
다음 작업 번호: P55-04-b3-b 및 P55-03-d.

=== P55-04-b2 SRTCP 보호와 RTCP 화면 손실 피드백 (2026-12-12) ===
현재 작업 번호: P55-04-b2 완료.
완료한 내용: 제어 전용 AES-CM·HMAC 키와 명시적 인덱스로 SRTCP를 보호한다. 복합·축소 크기 RTCP와 VP8 손실 이후 미디어 SSRC를 포함한 PLI를 검증했다.
변경 파일: RtcpPacket, RtcpPictureLoss, SrtpRtcp, SrtpRtcpTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 SRTCP·SRTP·VP8 재조립 시험 11건 통과(build/p55-jre6/srtcp.log). OpenSSL AES-CTR 및 Python HMAC의 암호화 복합·축소와 평문 제어 참조 패킷을 대조했다(build/p55-jre6/srtcp-independent.log). 변경 Java 4개 sourcecheck 통과.
미해결 사항: SDP에서 협상한 선택 UDP 경로의 보호 미디어 수신, 실제 PLI 송신과 트랙·화면 수명주기.
다음 작업 번호: P55-04-b3 및 P55-03-d.

=== P55-04-b1 SRTP 미디어 보호와 순번 넘김 (2026-12-12) ===
현재 작업 번호: P55-04-b1 완료.
완료한 내용: AES-CM/HMAC-SHA1-80으로 송신 SSRC의 RTP 페이로드를 보호한다. 순번과 ROC를 추적하고 인증을 통과한 수신 인덱스만 64개 재생 창에 반영한다.
변경 파일: SrtpCrypto, SrtpReplayWindow, SrtpRtp, SrtpRtpTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 SRTP·RTP 시험 8건 통과(build/p55-jre6/srtp-rtp.log). RFC 3711의 키 파생 벡터, OpenSSL AES-CTR 및 Python HMAC의 순번 넘김 전후 암호문과 태그 비교(build/p55-jre6/srtp-independent.log), 변경 Java 4개 sourcecheck 통과.
미해결 사항: SRTCP·PLI와 ICE 소켓 수명주기 연동, WebRTC 공개 데이터 채널과 미디어 API.
다음 작업 번호: P55-04-b2 및 P55-03-d.

=== P55-04-a2 RTP VP8 화면 재조립과 선택 복호 출력 (2026-12-12) ===
현재 작업 번호: P55-04-a 완료.
완료한 내용: 프레임의 시작·끝 마커와 순번에 따라 VP8 압축 화면을 재조립한다. WebM 실제 프레임 12개에서 RTP 조각을 역순 전달한 뒤 압축 바이트와 선택 복호기의 YUV 평면을 비교했다.
변경 파일: Vp8RtpAssembler, Vp8RtpAssemblerTest, Vp8FrameHeaderTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45 RTP 재조립·실제 VP8 디코더 회귀 14건 통과(build/p55-jre6/vp8-rtp-reassembly.log), 변경 Java 3개 sourcecheck 통과.
미해결 사항: SRTP·SRTCP 보호, RTCP 요청과 트랙·Swing 실시간 표시.
다음 작업 번호: P55-04-b1과 P55-03-d.

=== P55-04-a1 RTP UDP 패킷과 VP8 페이로드 서술자 (2026-12-12) ===
현재 작업 번호: P55-04-a1 완료.
완료한 내용: RTP의 순번·타임스탬프·SSRC와 CSRC·확장·패딩을 읽는다. VP8 압축 바이트를 파티션·PictureID·시간 계층과 키 인덱스에서 분리한다.
변경 파일: RtpPacket, Vp8RtpPayload, RtpPacketTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 RTP와 VP8 서술자 시험 4건 통과(build/p55-jre6/rtp-vp8-header.log), 변경 Java 3개 sourcecheck 통과.
미해결 사항: RTP 재조립·SRTP·실시간 선택 비디오 공급자와 WebRTC 데이터 채널.
다음 작업 번호: P55-04-a2.

=== P55-03-c3-b DTLS-SRTP 프로파일 및 인증 뒤 방향별 키 (2026-12-12) ===
현재 작업 번호: P55-03-c3 완료.
완료한 내용: DTLS의 use_srtp 확장과 AES-128-CM/HMAC-SHA1-80 선택, Finished 이후의 SRTP 마스터 키·salt 추출을 연결했다.
변경 파일: DtlsHello, DtlsHandshakeSession, DtlsDatagramEndpoint, DtlsKeySchedule, 관련 시험, AGENTS.md와 진행 문서.
검증 결과: Java 6u45의 DTLS·SRTP 협상 집중 시험 11건 통과(build/p55-jre6/dtls-srtp.log), 독립 Python HMAC 출력 비교 및 변경 Java 6개 sourcecheck 통과. 6ab88617의 mvn -B -o -Dtest.filter=dtls verify에서 TLS 시험 27건 통과(build/p55-jre6/maven-dtls-focused.log).
미해결 사항: SRTP 패킷 보호·VP8 재조립, SCTP 데이터 채널, 독립 WebRTC 브라우저.
다음 작업 번호: P55-04-a 및 P55-03-d.

=== P55-03-c2-c3-c2 선택 ICE 소켓에 DTLS 인증·전송 연결 (2026-12-12) ===
현재 작업 번호: P55-03-c2-c3-c2 및 P55-03-c3-a 완료.
완료한 내용: SDP의 DTLS 역할·인증서 지문으로 ICE에서 선택한 기존 UDP 소켓을 보호한다. 상호 인증 뒤 데이터를 교환하고 지문 오류, 보호 종료와 소켓 해제를 확인했다.
변경 파일: RtcDtlsTransport, RtcHostTransport, IceHostConnection, RtcSelectedDtlsTest, AGENTS.md, tls13/AGENTS.md와 이 문서.
검증 결과: 선택 TLS 클래스를 포함한 Java 6u45의 DTLS-ICE 및 문서 시그널링 시험 9건 통과(build/p55-jre6/dtls-selected-ice.log), 변경 Java 4개 sourcecheck 통과. 선택 모듈 없이 시행하는 단독 브라우저 Maven 시험에서 선택 연동 2건의 건너뜀을 허용한다.
미해결 사항: 독립 WebRTC 피어, SRTP 키·영상과 SCTP 데이터 채널을 연결한다.
다음 작업 번호: P55-03-c3-b 및 P55-03-d.

=== P55-03-c2-c3-c1 DTLS UDP 어댑터와 독립 OpenSSL 연결 (2026-12-12) ===
현재 작업 번호: P55-03-c2-c3-c1 완료.
완료한 내용: DTLS 데이터그램 어댑터에 재전송 타이머와 만료, 인증한 응용 바이트 전달과 종료를 연결했다. 실제 루프백에서 독립 OpenSSL 클라이언트와 상호 인증 및 데이터를 교환했다.
변경 파일: DtlsHandshakeSession, DtlsDatagramEndpoint, DtlsDatagramEndpointTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 DTLS 집중 시험 6건 통과(build/p55-jre6/dtls-udp-endpoint.log), OpenSSL 3.2.3의 DTLS 1.2 왕복(build/p55-jre6/openssl), 변경 Java 3개 sourcecheck 통과.
미해결 사항: 브라우저의 선택 ICE 경로에 연결하고 WebRTC 데이터 채널·미디어 연계를 구현한다.
다음 작업 번호: P55-03-c2-c3-c2.

=== P55-03-c2-c3-b DTLS 핸드셰이크 재전송과 유실 복구 (2026-12-12) ===
현재 작업 번호: P55-03-c2-c3-b 완료.
완료한 내용: 핸드셰이크 메시지 순번은 유지하고 새 레코드 순번·nonce로 비행을 재전송한다. 쿠키 요청과 최종 보호 Finished 유실 뒤 교환이 복구된다.
변경 파일: DtlsHandshakeSession, DtlsHandshakeSessionTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 쿠키·재전송·양방향 핸드셰이크 집중 시험 4건 통과(build/p55-jre6/dtls-retransmit.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 실제 UDP 경로의 타이머·독립 피어, 데이터 채널과 RTP 연계.
다음 작업 번호: P55-03-c2-c3-c.

=== P55-03-c2-c3-a DTLS HelloVerifyRequest와 쿠키 재검증 (2026-12-12) ===
현재 작업 번호: P55-03-c2-c3-a 완료.
완료한 내용: DTLS 서버가 Hello 매개변수와 선택 경로의 피어 끝점으로 쿠키를 확인한다. 잘못된 쿠키를 다시 요청하고 예비 교환을 해시에서 제외한 뒤 인증을 마친다.
변경 파일: DtlsHello, DtlsHandshakeSession, DtlsHandshakeSessionTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 쿠키·핸드셰이크 집중 시험 6건 통과(build/p55-jre6/dtls-cookie.log), 변경 Java 3개 sourcecheck 통과. e3f6862f 기준 전체 mvn -B -o verify의 Java 6 시험 5,555건 통과(892+124+4,390+78+71, build/p55-jre6/verify-dtls-identity.log).
미해결 사항: 쿠키·Finished 비행 유실과 재전송, 실제 선택 연결에서 독립 피어 호환 검증.
다음 작업 번호: P55-03-c2-c3-b.

=== P55-03-c2-c2-b DTLS 상호 지문·키 인증과 Finished (2026-12-12) ===
현재 작업 번호: P55-03-c2-c2 완료.
완료한 내용: Java 6 DTLS 피어 두 개가 인증서·ECDHE·서명과 보호 Finished를 확인하고 응용 레코드 및 종료 경보를 교환한다. 잘못된 SDP 지문은 인증을 거부한다.
변경 파일: DtlsHandshakeSession, DtlsHandshakeSessionTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 양방향 핸드셰이크·암호화 레코드와 지문 불일치 시험 2건 통과(build/p55-jre6/dtls-peer-handshake.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 쿠키, 재전송, 선택 UDP 연결 및 독립 피어 호환을 검증한다.
다음 작업 번호: P55-03-c2-c3-a.

=== P55-03-c2-c2-a DTLS Hello와 인증된 ECDHE 페이로드 (2026-12-12) ===
현재 작업 번호: P55-03-c2-c2-a 완료.
완료한 내용: DTLS 1.2의 Hello와 필수 암호 스위트·확장을 확인하고, 인증서·P-256 키 교환과 서명 페이로드를 생성·검증한다.
변경 파일: DtlsHello, DtlsHandshakePayloads, DtlsHandshakePayloadsTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45 집중 시험 6건 통과(build/p55-jre6/dtls-handshake-payloads.log), 변경 Java 3개 sourcecheck 통과.
미해결 사항: 피어 상태에서 인증을 적용해 Finished와 암호화 전송을 교환해야 한다.
다음 작업 번호: P55-03-c2-c2-b.

=== P55-03-c2-c1 DTLS 트랜스크립트와 방향별 확장 키 파생 (2026-12-12) ===
현재 작업 번호: P55-03-c2-c1 완료.
완료한 내용: 조각화하지 않은 핸드셰이크 기록에서 해시를 만들고 확장 마스터 비밀, AES-GCM 송수신 키·salt 및 양쪽 Finished를 파생한다.
변경 파일: DtlsTranscript, DtlsKeySchedule, DtlsKeyScheduleTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Python HMAC 및 .NET AES-GCM 독립 출력과 Java 6u45 DTLS 집중 시험 7건 통과(build/p55-jre6/dtls-key-schedule.log), 변경 Java 3개 sourcecheck 통과.
미해결 사항: Hello·인증서·키 교환을 양쪽 DTLS 상태에 연결한다.
다음 작업 번호: P55-03-c2-c2-a.

=== P55-03-c2-b P-256 DTLS 식별자와 SDP 지문 (2026-12-12) ===
현재 작업 번호: P55-03-c2-b 완료.
완료한 내용: Java 6에서 P-256 자체 서명 인증서와 ECDSA 서명을 생성하고, 상대 인증서의 SDP SHA-256 지문·기한·공개 키를 검증한다.
변경 파일: DtlsIdentity, DtlsIdentityTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45 집중 시험 7건 통과(build/p55-jre6/dtls-identity.log), JDK 25 JCA의 독립 인증서와 서명 검사 통과(build/p55-jre6/dtls-identity-jca.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: DTLS 키 교환·Finished·재전송을 실제 연결에 묶는다. 기존 BigInteger P-256 곡선 곱셈의 실행 시간은 입력에 따라 달라진다.
다음 작업 번호: P55-03-c2-c1.

=== P55-03-c2-a DTLS AES-GCM 레코드 인증과 재생 창 (2026-12-12) ===
현재 작업 번호: P55-03-c2-a 완료.
완료한 내용: DTLS 에포크의 방향별 AES-128-GCM 레코드를 보호·검증한다. 인증을 통과한 순번만 64개 재생 창에 반영하고 종료 시 암호 상태를 해제한다.
변경 파일: DtlsAesGcm, DtlsAesGcmTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: .NET AesGcm 독립 출력을 대조한 Java 6u45 DTLS 집중 시험 12건 통과(build/p55-jre6/dtls-aesgcm.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 피어 인증서·지문, DTLS 핸드셰이크에서 키를 파생하는 작업이 남아 있다.
다음 작업 번호: P55-03-c2-b.

=== P55-03-c1-b DTLS 핸드셰이크 조각과 순서 재조립 (2026-12-12) ===
현재 작업 번호: P55-03-c1 완료.
완료한 내용: 핸드셰이크 조각의 길이·범위·순번을 읽고 수신 순서와 무관하게 완전한 메시지를 제공한다. 중복·겹침을 처리하고 충돌·누락·할당 한도를 검사한다.
변경 파일: DtlsHandshakeFragment, DtlsHandshakeReassembler, DtlsHandshakeFragmentTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 레코드 프레이밍과 핸드셰이크 조각 집중 시험 8건 통과(build/p55-jre6/dtls-reassembly.log), 변경 Java 3개 sourcecheck 통과.
미해결 사항: 레코드 암호화, 키 교환·인증 및 DTLS 재전송 연계.
다음 작업 번호: P55-03-c2-a.

=== P55-03-c1-a DTLS 데이터그램 레코드의 경계와 순번 (2026-12-12) ===
현재 작업 번호: P55-03-c1-a 완료.
완료한 내용: 선택 TLS 모듈에 DTLS 레코드 파싱과 직렬화를 추가했다. 초기 전송 버전, 에포크·명시 순번, 평문과 보호 레코드 한도 및 다중 레코드 경계를 검사한다.
변경 파일: DtlsRecord, DtlsRecordTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 DTLS 레코드 집중 시험 4건 통과(build/p55-jre6/dtls-record.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 핸드셰이크 조각 재조립·암호 보호·인증과 피어 전송 연계가 남아 있다.
다음 작업 번호: P55-03-c1-b와 P55-03-b4-b.

=== P55-03-a4-c2-b 문서의 SDP 작업과 ICE 소켓 수명 연결 (2026-12-12) ===
현재 작업 번호: P55-03-a4-c2-b 완료.
완료한 내용: 문서의 제안·응답으로 실제 UDP 경로를 선택하고, 전송 속성이 잘못된 설명을 확정 전에 거부한다. 문서 폐기 요청과 피어 종료는 소켓을 반환한다.
변경 파일: PageScripts, RtcSignalingSession, RtcSignalingTasks, RtcSignalingTasksTest, AGENTS.md와 추적 문서.
검증 결과: Java 6u45의 문서 시그널링 및 호스트 전송 집중 시험 9건 통과(build/p55-jre6/rtc-document-lifecycle.log), 변경 Java 4개 sourcecheck 통과.
미해결 사항: RTCPeerConnection 공개 진입점에 필요한 DTLS·SCTP 및 ICE 나머지 범위를 구현한다.
다음 작업 번호: P55-03-c1-a와 P55-03-b4-b.

=== P55-03-a4-c2-a SDP 협상과 로컬 피어 소켓 소유권 (2026-12-12) ===
현재 작업 번호: P55-03-a4-c2-a 완료.
완료한 내용: 확정한 양쪽 SDP의 호스트 후보로 두 피어가 실제 UDP 경로를 선택한다. 거부한 연결엔 검사를 시작하지 않고 피어 종료 시 바인딩 포트를 반환한다.
변경 파일: IceCredentials, RtcHostTransport, RtcHostTransportTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 호스트 전송 집중 시험 2건 통과(build/p55-jre6/rtc-host-transport.log), 변경 Java 3개 sourcecheck 통과. d8a57593 기준 전체 mvn -B -o verify의 Java 6 시험 5,526건 통과(892+109+4,376+78+71, build/p55-jre6/verify.log).
미해결 사항: 문서에서 전송 소유권과 닫힘을 연결하고 실제 DTLS·SCTP·미디어 전송을 구현한다.
다음 작업 번호: P55-03-a4-c2-b.

=== P55-03-b4-a ICE 후보 SDP와 로컬 소켓 왕복 (2026-12-12) ===
현재 작업 번호: P55-03-b4-a 완료.
완료한 내용: 로컬 UDP 호스트 후보와 상대 후보 속성, 초기 후보·후보 완료 표시를 SDP에 연결했다. IP와 호스트 이름을 구분하고 관련 주소·포트와 확장 값을 보존한다.
변경 파일: IceCandidate, IceHostConnection, RtcDataSdp, RtcDataSdpWriter, IceCandidateTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 실제 소켓 후보 SDP 왕복과 ICE·SDP 회귀 15건 통과(build/p55-jre6/ice-candidate-sdp.log), 변경 Java 5개 sourcecheck 통과.
미해결 사항: 문서 API의 Trickle, 후보 전반의 역할·재시작·동의, 매핑과 릴레이를 이어 구현한다.
다음 작업 번호: P55-03-a4-c2와 P55-03-b4-b.

=== P55-03-b3-c ICE 검사 재전송과 타임아웃·종료 (2026-12-12) ===
현재 작업 번호: P55-03-b3 완료.
완료한 내용: 첫 로컬 요청 유실, 동일 트랜잭션 재전송, 별도의 지명 트랜잭션, 무응답 타임아웃과 명시 종료를 확인했다. 양쪽 종료 경로에서 UDP 포트를 재사용할 수 있다.
변경 파일: IceHostConnectionTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 Binding과 IPv4·IPv6 호스트 검사 집중 시험 8건 통과(build/p55-jre6/ice-host-lifecycle.log), 변경 Java 1개 sourcecheck 통과.
미해결 사항: 후보 시그널링·복수 후보·역할 충돌·릴레이와 피어 객체 연계가 남아 있다.
다음 작업 번호: P55-03-b4-a와 P55-03-a4-c2.

=== P55-03-b3-b IPv4·IPv6 ICE 호스트 검사와 선택 (2026-12-12) ===
현재 작업 번호: P55-03-b3-b 완료.
완료한 내용: 방금 시그널링한 UDP 주소에서 일반 검사와 제어 피어의 별도 지명을 교환한다. Java 6 IPv6 소켓 조회의 와일드카드 보고를 주소 기록에서 보정했다.
변경 파일: IceHostConnection, IceHostConnectionTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Windows Java 6u45에서 두 실제 UDP 소켓 간 IPv4·IPv6 정규 지명·선택 시험 2건 통과(build/p55-jre6/ice-loopback.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 재전송·실패·닫힘의 수명 검증과 다중 후보 소유권.
다음 작업 번호: P55-03-b3-c.

=== P55-03-b3-a ICE Binding 검사와 단기 자격 증명 (2026-12-12) ===
현재 작업 번호: P55-03-b3-a 완료.
완료한 내용: ICE 인증 정보 생성, 양쪽 조각과 단기 키를 사용하는 Binding 검사·응답, 검사 우선순위와 지명을 연결했다.
변경 파일: IceCredentials, IceBinding, IceBindingTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 검사 왕복과 잘못된 트랜잭션·피어·지문을 포함한 3건 통과(build/p55-jre6/ice-binding.log), 변경 Java 3개 sourcecheck 통과.
미해결 사항: 실제 UDP 왕복, 후보 선택 이후 소켓과 문서 소유권을 연결한다.
다음 작업 번호: P55-03-b3-b.

=== P55-03-b2-b STUN IPv4·IPv6 XOR 포트와 주소 (2026-12-12) ===
현재 작업 번호: P55-03-b2 완료.
완료한 내용: 숫자 주소와 포트의 평문·XOR STUN 값을 읽고 생성한다. IPv4 매핑 IPv6도 주소군을 보존한다.
변경 파일: StunAddress, StunAddressTest, StunIntegrityTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: RFC 5769의 IPv4·IPv6 응답과 전체 STUN 집중 시험 9건 통과(build/p55-jre6/stun-address.log), 변경 Java 3개 sourcecheck 통과.
미해결 사항: ICE 네트워크 후보 검사·지명과 피어 수명 연계를 구현한다.
다음 작업 번호: P55-03-b3.

=== P55-03-b2-a ICE용 STUN 무결성과 지문 (2026-12-12) ===
현재 작업 번호: P55-03-b2-a 완료.
완료한 내용: HMAC-SHA1과 CRC32 지문을 생성·검증한다. 보호된 속성 조회는 HMAC 뒤의 필드를 제외하고 중복 무결성 필드를 거부한다.
변경 파일: StunIntegrity, StunIntegrityTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 RFC 5769 참조 요청, 잘못된 인증 키, 손상 및 프레이밍 시험 6건 통과(build/p55-jre6/stun-integrity.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: IPv4·IPv6 XOR 주소와 UDP 후보 검사 및 선택을 계속 구현한다.
다음 작업 번호: P55-03-b2-b.

=== P55-03-b1 STUN 데이터그램과 속성 프레이밍 (2026-12-12) ===
현재 작업 번호: P55-03-b1 완료.
완료한 내용: STUN 메시지의 메서드·클래스·트랜잭션 ID와 정렬된 속성을 파싱하고 작성한다. 원본 패딩이 있는 RFC 패킷과 범위를 벗어난 길이를 검증했다.
변경 파일: StunMessage, StunMessageTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45 STUN 프레이밍 집중 시험 3건 통과(build/p55-jre6/stun-framing.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: STUN 무결성과 XOR 매핑 주소, 실제 피어 연결 소유권을 계속 구현한다.
다음 작업 번호: P55-03-b2와 P55-03-a4-c2.

=== P55-03-a4-c1 로컬 설명 생성, 원문 대조 및 적용 (2026-12-12) ===
현재 작업 번호: P55-03-a4-c1 완료.
완료한 내용: 로컬 설명 생성과 적용이 같은 문서 작업 체인을 따른다. 마지막 생성본과 다른 원문을 거부하고 생략한 로컬 유형과 내용을 앞선 작업의 확정 상태에 따라 생성한다.
변경 파일: RtcSignalingTasks, RtcSignalingTasksTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 문서 시그널링과 SDP 생성 집중 시험 9건 통과(build/p55-jre6/rtc-local-description.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 피어 인터페이스와 실제 ICE·DTLS·SCTP 전송을 연결해야 한다.
다음 작업 번호: P55-03-a4-c2와 P55-03-b.

=== P55-03-a4-b RTCError와 SDP 오류 브랜드 (2026-12-12) ===
현재 작업 번호: P55-03-a4-b 완료.
완료한 내용: RTCError의 DOMException 상속, 오류 열거형·정수 필드·읽기 전용 속성을 구현했다. SDP 구문 오류의 프라미스가 해당 렐름의 RTCError를 반환한다.
변경 파일: DomExceptionObjects, RtcErrorApi, RtcSignalingTasks, WebApis, 관련 시험, AGENTS.md와 지원 문서.
검증 결과: Java 6u45의 오류·시그널링·EventSource 회귀 23건 통과(build/p55-jre6/rtc-error-api.log), 변경 Java 6개 sourcecheck 통과.
미해결 사항: 문서의 피어 API, ICE·DTLS·SCTP와 미디어 트랙을 계속 구현한다.
다음 작업 번호: P55-03-a4-c.

=== P55-03-a4-a RTCSessionDescription 문서 인터페이스 (2026-12-12) ===
현재 작업 번호: P55-03-a4-a 완료.
완료한 내용: Window의 RTCSessionDescription 생성자와 열거형·DOMString 사전 변환, 읽기 전용 속성·toJSON을 연결했다.
변경 파일: WebApis, RtcSessionDescriptionApi, RtcSignalingSession, RtcSessionDescriptionApiTest, AGENTS.md와 지원 문서.
검증 결과: Java 6u45의 새 문서 API 및 EventSource 회귀 17건 통과(build/p55-jre6/rtc-description-api.log), 변경 Java 4개 sourcecheck 통과.
미해결 사항: RTCError 브랜드와 피어의 협상 API, ICE·DTLS·SCTP를 계속 구현한다.
다음 작업 번호: P55-03-a4-b.

=== P55-03-a3-b 로컬 데이터 채널 SDP 제안·응답 생성 (2026-12-12) ===
현재 작업 번호: P55-03-a3 완료.
완료한 내용: 로컬 ICE·DTLS·SCTP 매개변수로 SDP를 생성한다. 원격 제안의 미디어 순서·종류·프로토콜·식별자를 유지하면서 선택하지 않은 섹션을 거부한다.
변경 파일: RtcDataSdp, RtcDataSdpWriter, RtcDataSdpWriterTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 SDP 매개변수와 로컬 생성 집중 시험 7건 통과(build/p55-jre6/data-sdp-writer.log), 변경 Java 3개 sourcecheck 통과.
미해결 사항: 공개 피어 객체와 오류 타입, 선택 경로의 연결은 아직 구현 중이다.
다음 작업 번호: P55-03-a4.

=== P54-04-c VP8 전체 Java 6 및 배포 회귀 (2026-12-12) ===
현재 작업 번호: P54 완료.
완료한 내용: 선택형 VP8 WebM, AV1·VP9와 WebP를 포함한 전체 빌드를 확인하고 기능 표를 갱신했다.
변경 파일: AGENTS.md, docs/FEATURE_MATRIX.md, docs/progress/vp8.md 및 이 문서.
검증 결과: ff74a149 기준 mvn -B -o clean verify, Java 6u45 총 5,495건 통과(892+109+4,345+78+71), 실패·건너뜀 0건(build/p54-vp8/clean-full.log).
미해결 사항: 실시간 WebRTC 경로와 데스크톱의 선택 영상 모듈 연계는 P55에서 진행한다.
다음 작업 번호: P55-03-a3-b.

=== P55-03-a3-a 데이터 채널 SDP 전송 매개변수 읽기 (2026-12-12) ===
현재 작업 번호: P55-03-a3-a 완료.
완료한 내용: 독립 UDP 데이터 섹션의 ICE 인증 정보, DTLS 역할·SHA-256 지문, SCTP 포트·최대 수신 크기를 읽는다. 속성의 미디어 우선순위, 섹션 포트 또는 SCTP 포트 0과 일부 미지원 프로파일을 처리한다.
변경 파일: RtcDataSdp, RtcDataSdpTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45 집중 시험 4건 통과(build/p55-jre6/data-sdp.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 로컬 SDP 생성, 다중 전송 및 BUNDLE 전용 미디어 결합, 후보·전송과 문서 API를 계속 구현한다.
다음 작업 번호: P55-03-a3-b, P54-04-c.

=== P55-03-a2-b 시그널링 문서 작업과 이벤트 순서 (2026-12-12) ===
현재 작업 번호: P55-03-a2 완료.
완료한 내용: 시그널링 작업을 호출 순서대로 확정한다. 암시적 롤백은 별도의 문서 작업에서 확정하며 상태 이벤트와 프라미스 반응을 순서대로 전달한다. 피어 닫힘과 문서 폐기 뒤에는 대기 작업을 적용하지 않는다.
변경 파일: RtcSignalingTasks, RtcSignalingTasksTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 실제 문서 렐름 집중 시험 4건 통과(build/p55-jre6/signaling-page.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 데이터 채널 SDP 생성·검증, 공개 피어·RTCError 인터페이스와 전송이 남아 있다.
다음 작업 번호: P55-03-a3, P54-04-c.

=== P55-03-a2-a 피어 시그널링 상태와 설명 확정 (2026-12-12) ===
현재 작업 번호: P55-03-a2-a 완료.
완료한 내용: JSEP의 제안·잠정 응답·최종 응답을 적용해 대기·확정 설명과 상태를 관리한다. 잘못된 응답은 진행 중인 협상을 보존하고, 롤백은 직전 확정 설명을 복원한다.
변경 파일: RtcSignalingSession, RtcSignalingSessionTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 SDP와 시그널링 집중 시험 7건 통과(build/p55-jre6/signaling.log), 변경 Java 2개 sourcecheck 통과.
미해결 사항: 문서 스크립트 작업 순서, 로컬 설명 생성, ICE와 보안 전송을 계속 구현한다. P54-04-c 전체 회귀가 진행 중이다.
다음 작업 번호: P55-03-a2-b, P54-04-c.

=== P54-04-a·b VP8 WebM 공급자와 Swing 재생 연결 (2026-12-12) ===
현재 작업 번호: P54-04-a·b 완료.
완료한 내용: 선택 모듈의 VP8 WebM 트랙·MIME과 BT.601·BT.709 SDR 표시를 연결했다. Swing에서 VP8·Opus 재생과 앞뒤 탐색, 모듈 비활성을 검증했다.
변경 파일: WebmFile, WebmVideoIndex, WebmVideoProvider, WebmVp8Video, YuvColor, Vp8VideoFrames, Vp9VideoFrames, VP8·WebmSwing 시험, AGENTS.md와 지원 문서.
검증 결과: Java 6u45의 VP8·VP9·AV1 Swing 및 VP8 프레임 집중 시험 26건 통과(build/p54-vp8/playback.log), 변경 Java 9개 sourcecheck 통과. README 두 개의 기존 Maven XML 블록은 그대로 보존했다.
미해결 사항: P54-04-c의 깨끗한 전체 Maven 검증이 남아 있다. P55의 실시간 전송 연계와는 별개다.
다음 작업 번호: P54-04-c와 P55-03-a2.

=== P54-03-d4 VP8 숨은 참조, 해상도 변경과 패킷 오류 복구 (2026-12-12) ===
현재 작업 번호: P54-03 완료.
완료한 내용: 숨은 키와 인터 참조를 표시 없이 복호한다. 참조 크기 변경을 새 키부터 반영하고 실패한 패킷 뒤에도 기존 참조가 유효함을 확인했다.
변경 파일: Vp8Decoder, Vp8VideoFrames, Vp8FrameHeaderTest, VP8 참조 WebM·YUV 각 두 개, AGENTS.md, docs/progress/vp8.md 및 이 문서.
검증 결과: 숨은 두 패킷과 표시 42장, 이어서 크기를 바꾼 3장의 336,384개 YUV 표본을 대조했다. 손상 후 재시도를 포함한 Java 6u45 시험 9건 통과(build/p54-vp8/hidden-resize.log). 변경 Java 3개 sourcecheck 통과.
미해결 사항: WebM 트랙, 코덱 판정, Swing 재생과 탐색의 연결이 남아 있다.
다음 작업 번호: P54-04 및 P55-03-a2.

=== P54-03-d3-b VP8 인터 프레임의 완전한 YUV 표본 비교 (2026-12-12) ===
현재 작업 번호: P54-03-d3 완료.
완료한 내용: 참조 세 슬롯과 매크로블록 모드·보간·계수·필터를 이어 VP8 스트림을 복호한다. 참조에는 표시 영역 밖의 코딩 표본도 포함한다.
변경 파일: Vp8VideoFrames, Vp8Decoder, Vp8Frame, Vp8FrameHeaderTest, AGENTS.md, docs/progress/vp8.md 및 이 문서.
검증 결과: Java 6u45에서 96×70 VP8의 키·인터 12화면과 독립 참조의 전체 120,960 YUV 표본이 일치했다. VP8·WebP 집중 회귀 44건과 변경 Java 4개 sourcecheck 통과(build/p54-vp8/inter-planes.log).
미해결 사항: 숨은 참조, 크기 변경·손상 뒤 복구와 WebM 표시 경로는 P54-03-d4와 P54-04에 있다.
다음 작업 번호: P54-03-d4와 P55-03-a2.

=== P54-03-d3-a VP8 인터 매크로블록 복원과 공용 필터 (2026-12-12) ===
현재 작업 번호: P54-03-d3-a 완료.
완료한 내용: 공용 디코더에 래스터 순서의 인터 화면 조립을 연결했다. 참조 예측과 계수에 공용 역변환을 적용하며 인터 루프 필터의 경계 분산 임계값을 쓴다.
변경 파일: Vp8Decoder, Vp8LoopFilter, Vp8ReconstructionTest, AGENTS.md 및 이 문서.
검증 결과: Java 6u45에서 생략된 잔차와 부분 화면, 인터 참조의 경계 필터 및 키 화면·WebP 회귀 32건이 통과했다(build/p54-vp8/reconstruction.log). 변경 Java 3개 sourcecheck 통과.
미해결 사항: 동영상의 프레임 참조 슬롯과 매크로블록 보간을 연결해 실제 인터 표본을 비교하는 작업이 남아 있다.
다음 작업 번호: P54-03-d3-b 및 P55-03-a2.

=== P54-03-d2-c VP8 분할 매크로블록의 움직임 구문 (2026-12-12) ===
현재 작업 번호: P54-03-d2 완료.
완료한 내용: 분할 모드에서 자체·인접 매크로블록의 위·왼쪽 벡터를 추적한다. 각 파티션의 벡터를 휘도 서브블록에 적용하고 마지막 벡터를 다음 매크로블록 후보로 사용한다.
변경 파일: Vp8SplitMotion, Vp8BlockModes, Vp8BlockModesTest, Vp8FrameHeaderTest, AGENTS.md 및 이 문서.
검증 결과: Java 6u45에서 실제 VP8 WebM 인터 프레임의 전체 매크로블록 모드, 인위적인 위·아래 분할, 벡터 문맥 및 기존 화면 헤더를 포함한 14건이 통과했다(build/p54-vp8/split.log). 변경 Java 4개 sourcecheck 통과.
미해결 사항: 모드·보간을 잔차 복원, 필터와 참조 갱신에 연결할 단계가 남았다.
다음 작업 번호: P54-03-d3-a 그리고 독립 진행 가능한 P55-03-a2.

=== P54-03-d2-b2 VP8 매크로블록 예측 모드 (2026-12-12) ===
현재 작업 번호: P54-03-d2-b 완료.
완료한 내용: 세그먼트·잔차 생략, 매크로블록 인트라·인터 모드, 참조 선택과 새 움직임 벡터의 범위 제한을 연결했다.
변경 파일: Vp8ModeTables, Vp8BlockModes, Vp8BlockModesTest, AGENTS.md 및 이 문서.
검증 결과: Java 6u45의 모드 다섯 가지, 가중 문맥과 움직임 한도의 집중 시험 7건이 통과했다(build/p54-vp8/block-modes.log). 변경 Java 3개 sourcecheck 통과. 별도 전체 실행은 엔진 892, TLS 109, 브라우저 4,342, 비디오 67, 데스크톱 71건으로 총 5,481건을 통과했다(build/p54-key-full.log). 이 실행은 키 복호와 이전 인터 원시 계산까지 포함한다.
미해결 사항: 분할 내부의 모드와 이웃 참조 갱신은 아직 연결 전이다.
다음 작업 번호: P54-03-d2-c 및 P55-03-a2.

=== P55-03-a1 세션 설명의 구문과 미디어 구성 (2026-12-12) ===
현재 작업 번호: P55-03-a1 완료.
완료한 내용: SDP 원문과 세션·미디어 영역, 협상 포트·형식·반복 속성을 읽고 구문 오류 줄을 반환한다.
변경 파일: SdpDescription, SdpDescriptionTest, AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45에서 BUNDLE의 데이터·영상 섹션, 원본 CRLF, 포트 0, 반복·플래그 속성 및 오류 줄 시험 3건이 통과했다(build/p55-jre6/sdp.log). 변경 Java 2개 sourcecheck 통과.
미해결 사항: 피어의 시그널링 상태와 스크립트 API, 전송은 아직 연결 전이다.
다음 작업 번호: P54-03-d2-b2 및 P55-03-a2.

=== P54-03-d2-b1 VP8 이웃 움직임 후보의 문맥 (2026-12-12) ===
현재 작업 번호: P54-03-d2-b1 완료.
완료한 내용: 위·왼쪽·왼쪽 위의 움직임을 참조 부호와 가중치로 합치고 가까운 두 후보, 영 및 분할 문맥을 계산한다.
변경 파일: Vp8MotionVector, Vp8MotionCandidates, Vp8MotionCandidatesTest, AGENTS.md 및 이 문서.
검증 결과: Java 6u45에서 대각선에 반복된 후보, 참조 부호, 가중치 순서와 영 벡터의 문맥을 검증했다. 움직임 성분을 포함한 시험 5건과 변경 Java 3개 sourcecheck 통과(build/p54-vp8/motion-candidates.log).
미해결 사항: 매크로블록 모드 트리에서 문맥을 사용하는 연결이 남아 있다.
다음 작업 번호: P54-03-d2-b2 및 P55-03-a.

=== P55-02-b WebRTC 연결·전송·캡처 설계 (2026-12-12) ===
현재 작업 번호: P55-02 완료.
완료한 내용: JSEP 상태, ICE와 DTLS, 데이터 채널의 검증 항목을 규격에 연결했다. 브라우저의 페이지 수명주기와 선택형 비디오의 실시간 복호, 장치 권한의 경계를 정했다.
변경 파일: AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: W3C·IETF 판본 대조와 P55-02-a의 Java 6 네트워크·암호 시험을 설계의 입력으로 사용했다. 지원 표기는 P55-01의 실제 결과를 유지한다.
미해결 사항: P55-03의 SDP와 연결·전송은 구현 전이다. P54-03의 인터 모드와 연계도 남아 있다.
다음 작업 번호: P54-03-d2-b 및 독립 진행 가능한 P55-03-a.

=== P54-03-d2-a VP8 움직임 벡터 성분 읽기 (2026-12-12) ===
현재 작업 번호: P54-03-d2-a 완료.
완료한 내용: VP8의 짧은 성분 트리, 긴 성분의 비트 순서와 암시된 비트, 영 성분의 부호 생략을 해석한다.
변경 파일: Vp8MotionVector, Vp8MotionVectorTest, AGENTS.md 및 이 문서.
검증 결과: RFC 6386 §17.1의 분기열로 계산한 표본에서 영, 짧은 음수, 긴 최댓값과 낮고 높은 비트가 섞인 성분을 Java 6u45로 확인한 3건이 통과했다(build/p54-vp8/motion-vector.log). 변경 Java 2개 sourcecheck 통과.
미해결 사항: 매크로블록 문맥과 분할 모드를 적용할 단계가 남았다.
다음 작업 번호: P54-03-d2-b 및 P55-02-b.

=== P54-03-d1 VP8 인터 예측의 표본 보간 (2026-12-12) ===
현재 작업 번호: P54-03-d1 완료.
완료한 내용: Vp8InterPredictor가 참조 평면을 1/8화소 단위로 읽는다. 분수 변위는 버전에 따라 6탭 또는 선형 필터를 적용하고 각 방향의 복원 값을 반올림한다. 색차 변위와 테두리 확장을 처리한다.
변경 파일: Vp8InterPredictor, Vp8InterPredictorTest, AGENTS.md 및 이 문서.
검증 결과: Java 6u45에서 정수·음수 이동, 경계, 6탭·선형·두 방향의 계산 기준 및 색차 반올림을 확인한 시험 3건이 통과했다(build/p54-vp8/inter-filter.log). 새 Java 2개 sourcecheck 통과.
미해결 사항: 벡터를 스트림에서 읽고 이웃·분할 모드와 연결하는 단계가 남았다.
다음 작업 번호: P54-03-d2-a 및 P55-02-b.

=== P54-03-c VP8 키 화면 복원과 WebP 경로 공유 (2026-12-12) ===
현재 작업 번호: P54-03-c 완료.
완료한 내용: WebP의 VP8 키 화면 디코더와 루프 필터를 공용 VP8 패키지로 옮겼다. 영상의 표시 평면을 패딩 없이 추출할 수 있다.
변경 파일: WebpDecoder, Vp8Decoder·Vp8Frame·Vp8LoopFilter·Vp8ModeTables·Vp8Predict 이동, Vp8FrameHeaderTest, AGENTS.md, docs/progress/vp8.md 및 이 문서.
검증 결과: Java 6u45에서 실제 WebM 키 두 개의 20,160개 YUV 표본 일치. VP8 및 WebP 집중 회귀 33건과 변경 Java 7개 sourcecheck가 통과했다(build/p54-vp8/key.log).
미해결 사항: 인터 예측·잔차·화면 간 참조와 WebM 제공자 연결은 P54-03-d~04에서 진행한다.
다음 작업 번호: P54-03-d1 및 P55-02-b.

=== P54-03-b2-b VP8 압축 헤더와 프레임 문맥 전승 (2026-12-12) ===
현재 작업 번호: P54-03-b 완료.
완료한 내용: 세그먼트·루프 필터·양자화·참조·확률 정보를 읽고 계수 파티션을 연다. 이전 프레임 문맥을 파싱 도중 바꾸지 않는다.
변경 파일: Vp8CompressedHeader, Vp8Probabilities, Vp8FrameHeaderTest, AGENTS.md, docs/progress/vp8.md 및 이 문서.
검증 결과: Java 6u45의 실제 VP8 패킷과 인위적인 손상·문맥 전승 시험 5건 통과(build/p54-vp8/compressed.log). 별도 0.4.0 전체 실행은 P54-03-a 헤더 시험까지 포함해 5,467건 통과·실패 0·건너뜀 0(build/p040-full.log). P54-03-b의 공유·압축 제품 변경은 위 집중 검증을 사용했다.
미해결 사항: 키·인터 화면 복원과 WebM 재생 연계는 남아 있다.
다음 작업 번호: P54-03-c. P55-02-b의 설계도 남아 있다.

=== P55-02-a WebRTC 범위와 Java 6 전송 환경 확인 (2026-12-12) ===
현재 작업 번호: P55-02-a 완료.
완료한 내용: 사용자 목표에 P55가 포함된 것을 계획에 반영했다. Java 6 공개 API의 UDP, 암호 프리미티브, JSSE와 제공자 범위를 확인했다.
변경 파일: AGENTS.md, docs/progress/webrtc.md 및 이 문서.
검증 결과: Java 6u45의 UDP 루프백 1회 및 AES-CTR/CBC, HMAC, SHA-256 확인. JSSE DTLS와 EC 제공자는 사용할 수 없었다(build/p55-jre6/probe.log).
미해결 사항: DTLS 전송, 피어와 데이터 채널의 설계·구현 및 비디오·캡처 연계는 아직 남아 있다.
다음 작업 번호: P54-03-b2-b와 P55-02-b.

=== P54-03-b2-a VP8 계수 확률과 역양자화 표 공유 (2026-12-12) ===
현재 작업 번호: P54-03-b2-a 완료.
완료한 내용: VP8 DCT 토큰 확률과 역양자화 표를 media.codec.vp8에 두고, 독립 확률 문맥의 생성과 프레임별 갱신을 공유한다.
변경 파일: Vp8CoeffTables 이동, Vp8Decoder, Vp8BoolDecoderTest, AGENTS.md 및 이 문서.
검증 결과: 확률 사본 격리와 WebP의 libwebp·색상·방향·손상 회귀를 Java 6u45에서 27건 통과했다(build/p54-vp8/coefficients.log). 변경 Java 3개 sourcecheck 통과.
미해결 사항: 영상 압축 헤더 및 상태 전승은 다음 하위 단계에 있다.
다음 작업 번호: P54-03-b2-b.

=== P54-03-b1 VP8 계수 파티션과 WebP 산술 복호 공유 (2026-12-12) ===
현재 작업 번호: P54-03-b1 완료.
완료한 내용: 기존 WebP의 불리언 산술 복호기와 토큰 파티션을 media.codec.vp8로 옮겼다. WebP와 영상이 같은 파티션 경계 확인과 산술 복호를 사용한다.
변경 파일: Vp8BoolDecoder 이동, Vp8Decoder, Vp8BoolDecoderTest, AGENTS.md, docs/progress/vp8.md 및 이 문서.
검증 결과: 독립 1·2·4·8개 파티션, 길이 표와 경계 초과 시험 및 WebP/libwebp·색상·손상 회귀를 Java 6u45에서 26건 통과했다(build/p54-vp8/shared.log).
미해결 사항: 영상의 압축 프레임 헤더와 문맥 승계는 P54-03-b2에서 구현한다.
다음 작업 번호: P54-03-b2.

=== P54-03-a VP8 프레임 태그와 비압축 헤더 (2026-12-12) ===
현재 작업 번호: P54-03-a 완료.
완료한 내용: Vp8FrameHeader가 패킷 경계 내에서 키·인터, 비트스트림 버전과 표시 플래그, 키 프레임 크기·표시 배율 및 첫 파티션 범위를 읽는다.
변경 파일: Vp8FrameHeader, Vp8FrameHeaderTest, AGENTS.md 및 이 문서.
검증 결과: 실제 VP8 WebM의 키·인터 패킷 12개, FFprobe 태그 길이, 숨은 표시·배율 플래그, 범위 초과와 잘린 입력을 Java 6u45에서 확인한 3건이 통과했다(build/p54-vp8/header.log). 변경 Java 2개의 sourcecheck와 git diff --check도 통과했다.
미해결 사항: 압축 구문과 화면 복호·모듈 재생은 P54-03-b 이후에 구현한다.
다음 작업 번호: P54-03-b.

=== P54-02 VP8 영상 구현 범위와 독립 참조 자료 (2026-12-12) ===
현재 작업 번호: P54-02 완료.
완료한 내용: RFC 6386의 VP8과 WebM V_VP8의 구현 범위, 패킷·탐색 한도, WebP 공통 코드와 RTP의 경계를 정했다. 96×70 VP8·Opus 합성 클립과 참조 평면을 확보했다.
변경 파일: AGENTS.md, docs/progress/vp8.md, video/src/test/resources/media/vp8-motion-opus.webm·vp8-motion-opus.yuv.gz 및 이 문서.
검증 결과: 독립 libvpx·FFmpeg VP8 디코더의 12화면, 120,960표본이 일치했다(build/p54-vp8/reference.log). r1의 첫 공개 종합 벡터와 libvpx에 기록된 SHA-1도 대조했다.
미해결 사항: 제품의 VP8 코덱 및 재생 경로는 구현 전이다.
다음 작업 번호: P54-03-a.

=== P54·P55 VP8과 WebRTC 지원 조사 및 등록 (2026-12-12) ===
현재 작업 번호: P54-01·P55-01 완료. VP8 WebM 재생과 WebRTC 비디오 연계를 후속 계획으로 등록했다.
완료한 내용: WebRTC와 VP8 WebM은 미지원이다. WebP VP8 키 프레임 복호 범위와 AV1·VP9 영상 공급자, 데스크톱 실행 JAR의 모듈 부재를 확인했다.
변경 파일: AGENTS.md, docs/FEATURE_MATRIX.md, docs/progress/webrtc.md, video/README.md 및 이 문서.
검증 결과: 0.4.0 패키지에서 Java 6u45로 Swing+비디오 모듈과 데스크톱 단독 JAR의 WebRTC·캡처 전역과 canPlayType을 확인했다(build/p54-rtc-video-probe.log). 두 구성 모두 WebRTC API 미노출 및 VP8 빈 문자열을 확인했고, 활성 Swing 모듈의 VP9 maybe·AV1 probably를 함께 확인했다. 패키징 설정·영상 색인·코덱 판정 코드와 대조했다.
미해결 사항: 상단 제품 목표에 추가된 VP8의 모듈 구현은 P54-02 이후에 진행한다. WebRTC는 명시된 지원 예외의 확대 범위가 필요하다.
다음 작업 번호: P54-02. WebRTC 범위가 확정되면 P55-02를 진행한다.

=== Maven 0.4.0과 버전 변경 절차 (2026-12-12) ===
현재 작업 번호: 사용자 요청의 0.4.0 버전 변경 완료.
완료한 내용: 루트와 여섯 모듈의 POM을 0.4.0으로 맞추고 API 계약과 README의 현재 버전 예시를 갱신했다. 양쪽 README의 Maven XML 예제 4개는 그대로 유지했다. Maven이 기본 User-Agent swingwebpanel/0.4, 엔진·앱의 전체 버전과 JAR 메타데이터를 생성한다.
변경 파일: 7개 POM, README.md, README.ko.md, docs/API_CONTRACT.md, docs/VERSIONING.md 및 이 문서.
검증 결과: Java 6u45의 mvn -B -o -Dtest.filter=Jar clean verify로 JAR 관련 11건과 데스크톱 실행을 확인했다(build/p040-verify-jars.log). 7개 생성물의 Implementation-Version, 독립 엔진·브라우저 합본·데스크톱의 실행 버전을 추가로 확인했다(build/p040-release/runtime.log). HTTP와 navigator의 User-Agent를 포함한 집중 회귀 47건이 통과했다(build/p040-release/ua.log).
미해결 사항: 공개 저장소 배포는 사용자 작업이다. 배포를 확인할 때 README의 Maven 예제 갱신 절차를 적용한다.
다음 작업 번호: WebRTC 및 VP8 지원 조사·후속 작업 등록.

=== P53-05 Fetch·XHR 대용량 전송과 전체 회귀 (2026-12-12) ===
현재 작업 번호: P53 완료.
완료한 내용: HTML 폼, Fetch 및 XHR의 대용량 업로드 검증을 마치고 업로드 계약·기능 표·설계를 갱신했다.
변경 파일: AGENTS.md, docs/API_CONTRACT.md, docs/ARCHITECTURE.md, docs/FEATURE_MATRIX.md 및 이 문서.
검증 결과: 0.3.0의 최종 제품 코드 5b7b3e7c에서 Java 6u45로 mvn -B -o verify, 5,464건 통과·실패 0·건너뜀 0(build/p53-complete-full.log). 별도의 Java 6 -Xmx32m HTTP 307 및 HTTPS 308 수신 검증은 Fetch와 XHR 모두 통과했다(build/p53-fetch-xhr-network.log, 4건).
미해결 사항: 요청 본문으로 외부 ReadableStream 사용, Blob.stream() 및 BYOB 리더는 현재 기능 표의 제약으로 남아 있다.
다음 작업 번호: 사용자 요청의 Maven 0.4.0 변경과 절차 문서화.

=== P53-04 Fetch의 요청 본문 스트리밍과 복제 (2026-12-12) ===
현재 작업 번호: P53-04 완료.
완료한 내용: Fetch는 Blob·FormData의 고정된 본문을 네트워크에 넘긴다. Request 복제본은 독립적인 읽기 위치를 갖는다. request.body는 요청 시 최대 64 KiB씩 읽고 bytes·text·formData 등 본문 전체 변환은 16 MiB를 넘으면 RangeError로 거부한다.
변경 파일: BodyApi, FetchApi, ReadableStreams, BlobApi, RequestBody, MultipartRequestBody, FormEncoders, FetchTest, FormNavigationIntegrationTest, AGENTS.md 및 이 문서.
검증 결과: Java 6 집중 회귀 65건 통과(build/p53-fetch-focused.log). Java 6에서 -Xmx32m으로 Fetch·XHR HTTP 307(48 MiB 및 2 MiB)과 HTTPS 308(5 MiB 및 2 MiB)의 두 구간 수신 바이트를 확인한 4건 통과(build/p53-fetch-xhr-network.log). Fetch의 큰 본문은 64 KiB 청크와 전체 읽기 RangeError도 확인했다.
미해결 사항: P53-05의 전체 회귀가 진행 중이다(build/p53-complete-full.log).
다음 작업 번호: P53-05, 이어 사용자 요청의 0.4.0 버전 변경 및 절차 문서화.

=== P51·P52 반응형 이미지 및 프레임 뷰포트 전체 검증 (2026-12-12) ===
현재 작업 번호: P51-03·P52-02 완료.
완료한 내용: 뷰포트 변경에서 응답이 올 때까지 기존 그림을 유지하고, DOM 수정 없이도 성공한 후보를 그린다. 자식의 resize와 matchMedia는 실제 프레임 크기를 사용하고 인쇄 뷰포트는 화면에 영향을 주지 않는다.
변경 파일: AGENTS.md, docs/FEATURE_MATRIX.md 및 이 문서.
검증 결과: 제품 코드 377465cb에서 Java 6u45로 mvn -B -o verify, 전체 5,458건 통과·실패 0·건너뜀 0(build/p53-body-full.log). PageRuntimeIntegrationTest.testResponsiveImageReplacesPaintAfterCandidateLoads와 FrameRenderingTest.testFrameViewportChangesImageAndMedia, ImageLoadsTest의 후보 취소·실패·교체 시험 포함.
미해결 사항: P53-03 이후 Fetch·XHR 제품의 전체 회귀는 별도 실행한다.
다음 작업 번호: P53-04·P53-05.

=== P53-03 XMLHttpRequest의 반복 본문 전송과 307·308 재전송 (2026-12-12) ===
현재 작업 번호: P53-03 완료.
완료한 내용: XHR의 Blob·FormData를 WebRequest와 기존 HTTP 전송 계층으로 스트리밍한다. 자동 콘텐츠 타입, 업로드 바이트 합계와 GET·HEAD의 본문 생략을 처리한다.
변경 파일: WebRequest, PageWebRequests, BodyApi, Xhr, XhrApi, XhrTest, FormNavigationIntegrationTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45의 XHR·Fetch·CORS·취소·폼 집중 회귀 61건 통과(build/p53-xhr-focused.log). 32 MiB 힙에서 HTTP 307의 48 MiB와 2 MiB 파일, HTTPS 308의 5 MiB와 2 MiB 파일을 각각 보내 두 구간의 정확한 바이트·Content-Length 및 XHR 업로드 이벤트를 확인했다(build/p53-xhr-network.log).
미해결 사항: Fetch 경로는 P53-04에서 연결하고 양쪽 제품 전체 회귀를 P53-05에서 확인한다. P52와 P53-01~02의 기준 전체 회귀가 진행 중이다.
다음 작업 번호: P53-04 및 P51-03·P52-02 결과 확인.

=== P49·P50 및 P51 뷰포트 기준 코드 전체 검증 (2026-12-12) ===
현재 작업 번호: P49·P50 완료.
완료한 내용: HTMLCollection 이름 프로퍼티, DOM 변경 통지의 마이크로태스크 순서 및 페이지 소유 상태, 반응형 이미지 기준 코드를 전체 회귀에 포함했다.
변경 파일: AGENTS.md, FEATURE_MATRIX.md 및 이 문서.
검증 결과: 7bfef971 제품 코드의 Java 6u45 Maven 전체 회귀 5,455건 통과, 실패·건너뜀 0건(build/p51-viewport-full.log). 정적 상태 감사도 통과했다.
미해결 사항: P51-03은 DOM 변경 없이 이미지가 다시 그려지는 후속 수정의 전체 실행까지 확인한다. 그 수정과 P52·P53-01~02의 제품 코드 377465cb에 대한 전체 Maven을 별도로 실행 중이다(build/p53-body-full.log).
다음 작업 번호: P51-03·P52-02 결과 확인 및 P53-03.

=== P53-02 FormData와 Blob의 반복 전송 본문 (2026-12-12) ===
현재 작업 번호: P53-02 완료.
완료한 내용: 일반 HTML 폼과 스크립트 FormData가 공통 multipart 전송 형식을 사용한다. Blob 본문은 읽을 범위를 파일 스냅샷으로 고정할 수 있다. 현재 Fetch·XHR 요청 진입점은 이전 배열 경로를 사용한다.
변경 파일: MultipartRequestBody, FormEncoders, BlobApi, FormDataApi, FormDataFormTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 컴파일 및 Java 6 폼·FormData·웹 타입 집중 회귀 31건 통과(build/p53-body.log). UTF-8 텍스트, CRLF·파일명 인코딩·MIME, 원본 파일 삭제 및 FormData 수정 뒤의 조각 바이트와 길이, 반복 전송을 확인했다.
미해결 사항: Fetch·XHR 요청에 반복 본문을 전달하는 작업은 P53-03~05에 있다.
다음 작업 번호: P53-03 및 P49~P52 전체 회귀 검증.

=== P53-01 파일 스냅샷의 범위 스트리밍 (2026-12-12) ===
현재 작업 번호: P53-01 완료.
완료한 내용: FileEntry는 메모리 파일이나 디스크 스냅샷의 지정 범위를 호출자가 소유한 스트림에 전송한다. 전체 파일 전송 및 범위 읽기가 시작 위치 검사와 이동을 공유한다.
변경 파일: FileEntry, NativeFileDropTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45로 변경 파일을 컴파일했고 JRE 6u45의 32 MiB 힙에서 스냅샷 시험 2건이 통과했다(build/p53-range.log). 48 MiB 파일의 끝부분과 빈 범위, long 경계, 출력 실패와 재시도, 메모리 파일을 검증했다.
미해결 사항: FormData·Blob 표현과 Fetch·XHR 전송 경로는 P53-02~05에서 확인한다. P49~P51 이전 제품의 전체 회귀가 진행 중이다.
다음 작업 번호: P53-02 및 이전 전체 회귀 검증.

=== P53 Fetch·XHR의 파일 및 FormData 스트리밍 등록 (2026-12-12) ===
현재 작업 번호: P53-01 착수.
완료한 내용: P38의 기본 HTML 폼 스트리밍에 더해 스크립트의 FormData·Blob 본문도 같은 요청 계층으로 스트리밍하는 후속 작업을 등록했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: 2026-12-12 tools/webfetch가 JRE 25에서 Fetch·XHR Living Standard를 HTTP 200으로 조회했다. 응답 수정일은 각각 2026-12-08 및 2026-12-07이다. BodyApi, FormDataApi, WebRequest, PageWebRequests의 배열 변환 지점을 확인했다.
미해결 사항: 구현 및 검증. 앞선 P49~P51의 전체 회귀가 진행 중이며 P52 제품은 이후 전체 검증한다.
다음 작업 번호: P53-01 및 P49-03·P50-03·P51-03·P52-02 결과 확인.

=== P52-01 자식 프레임의 뷰포트 갱신과 반응형 이미지 다시 그리기 (2026-12-12) ===
현재 작업 번호: P52-01 완료.
완료한 내용: 화면에 배치하는 프레임의 새 크기를 자식 문서 큐로 전달한다. matchMedia는 자식의 뷰포트 크기를 사용한다. 인쇄 배치는 화면 크기·스크롤바·이벤트 상태를 건드리지 않는다. 이미지를 교체하면 스크립트가 DOM을 수정하지 않아도 직접 다시 배치·표시한다.
변경 파일: FrameContext, FrameSet, PagePresentation, PageResources, PageRuntime, PageScripts, HostEnvironment, ImageLoads, FrameSource, DisplayListBuilder, FrameRenderingTest, PageRuntimeIntegrationTest, ImageLoadsTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 컴파일과 JRE 6u45 프레임·인쇄·페이지 런타임·이미지 회귀 63건 통과(build/p52-viewport-fixed.log). 실제 Swing 프레임의 가로 크기를 200에서 620으로 바꿔 자식의 resize·innerWidth·matchMedia·이미지 화소를 확인했다. 첫 시험에서는 DOM의 currentSrc가 바뀌고 화소가 남는 문제가 있었고, 명시적인 이미지 배치 무효화로 수정했다. 인쇄와 초기 이미지 로딩 중 변화도 확인했다.
미해결 사항: P51의 이미지 다시 그리기 수정과 P52 제품의 전체 회귀. P49·P50·P51의 앞선 코드 전체 실행이 진행 중이다.
다음 작업 번호: P49-03·P50-03 및 P51-03·P52-02 전체 검증.

=== P52 하위 프레임의 뷰포트 변화 등록 (2026-12-12) ===
현재 작업 번호: P52-01 착수.
완료한 내용: 프레임이 배치 크기를 저장하면서도 자식 런타임에 알리지 않는 경로와 자식 matchMedia가 상위 뷰포트를 읽는 차이를 등록했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: FrameContext.picture, PageRuntime.viewportChanged·matchesMedia와 P51의 이미지 선택 경로를 대조했다.
미해결 사항: 구현 및 검증. 7bfef971 제품의 최신 전체 회귀는 진행 중이다(build/p51-viewport-full.log).
다음 작업 번호: P52-01 및 P49-03·P50-03·P51-03 결과 확인.

=== P51-02-b 뷰포트 변경과 반응형 이미지 교체 (2026-12-12) ===
현재 작업 번호: P51-02 완료.
완료한 내용: 뷰포트 변경으로 새 후보를 로드하는 동안 이전 이미지와 치수를 유지한다. 후보 로드가 성공하고 아직 화면 조건에 맞으면 캡처한 요청 정책으로 화면 및 DOM에 게시한다. 인쇄는 인쇄 너비를 기준으로 따로 선택한다.
변경 파일: ImageLoads, PageScripts, CorsImageRequestSource, PageResources, PagePresentation, PageRuntime, ImageSelection, CorsImageSource, ImageLookup, ImageReplacedResolver, DisplayListBuilder, PageRenderer, ImageLoadsTest, PageRuntimeIntegrationTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 컴파일 및 Java 6 집중 회귀 74건 통과(build/p51-viewport-final.log). 실제 Swing 컴포넌트의 너비를 EDT에서 변경해 HTTP 응답이 대기 중일 때 기존 DOM 값과 화소를, 성공 뒤 새 값과 화소를 확인했다. 별도 사례에서 실패, 연속 크기 변경, 소스 변경 및 폐기 뒤 늦은 응답을 검증했다.
미해결 사항: P49-03·P50-03·P51-03 최신 제품 전체 회귀. 이전 09571ef0 회귀의 정적 상태 감사 1건은 별도 수정·집중 검증 기록을 참고한다.
다음 작업 번호: P49-03·P50-03·P51-03 전체 재검증.

=== P50-02 후속 마이크로태스크 검사점의 페이지 소유 상태 (2026-12-12) ===
현재 작업 번호: P50-02 집중 재검증 완료.
완료한 내용: 통지 한도와 지연 목록은 기존 실행 진입 페이지가 소유한다. 가장 바깥 검사점의 종료 시 그 상태를 해제한다.
변경 파일: PageScripts 및 이 문서.
검증 결과: 09571ef0 제품의 전체 회귀 중 StaticStateAuditTest가 검토되지 않은 정적 ThreadLocal 필드를 검출했다(build/p51-dom-full.log). 이 필드를 제거한 코드로 JDK 6u45 컴파일 및 JRE 6u45의 정적 상태 감사·프레임·페이지 런타임 집중 회귀 65건이 통과했다(build/p50-audit.log).
미해결 사항: 수정 이후 P49·P50·P51의 배포 전체 회귀.
다음 작업 번호: P51-02-b 및 P49-03·P50-03 전체 재검증.

=== P51-02-a 이미지의 밀도 보정 자연 치수 (2026-12-12) ===
현재 작업 번호: P51-02-a 완료.
완료한 내용: ImageLoads는 디코딩한 픽셀 치수를 보관하고 naturalWidth·naturalHeight 조회 때 현재 선택한 밀도를 적용한다. 같은 URL의 sizes 변경에 이미 얻은 픽셀을 다시 쓴다.
변경 파일: ImageLoads, ImageLoadsTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 컴파일, JRE 6u45 이미지·페이지 스크립트 집중 회귀 54건 통과(build/p51-density.log). 로드 전·후 밀도 변경, 요청 1회, 실패 치수 0을 확인했다.
미해결 사항: P51-02-b 뷰포트 변경 후보 전환. P49·P50·P51-01 제품의 전체 회귀는 진행 중이다(build/p51-dom-full.log).
다음 작업 번호: P51-02-b 및 P49-03·P50-03 결과 확인.

=== P51-02 밀도 갱신과 뷰포트 후보 전환 작업 분리 (2026-12-12) ===
현재 작업 번호: P51-02-a 착수.
완료한 내용: 같은 URL의 자연 치수 환산과 뷰포트 변경으로 다른 후보가 선택될 때의 비동기 교체를 계획에 구체화했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: HTML Living Standard §4.8.4.3.12–13과 ImageLoads의 치수 보관, PageResources의 렌더링 선택 경로를 대조했다.
미해결 사항: P51-02 구현. 09571ef0 제품의 전체 Maven 회귀는 진행 중이다(build/p51-dom-full.log).
다음 작업 번호: P51-02-a.

=== P51-01 picture의 소스 삽입·제거 및 재선택 (2026-12-12) ===
현재 작업 번호: P51-01 완료.
완료한 내용: source 변경이 영향을 주는 뒤쪽 img와 picture에서 제거한 img를 모아 현재 작업 뒤에 최종 후보를 고른다. 분리된 picture도 처리하며 이전 요청의 결과는 현재 후보를 덮어쓰지 않는다.
변경 파일: ImageLoads, ImageLoadsTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45로 변경 파일을 컴파일했고 Java 6 이미지 선택·로드·페이지 스크립트 회귀 53건이 통과했다(build/p51-picture-final.log). 선택된 source 제거, 같은 작업에서 재삽입, img 뒤 source, 속성 변경, 분리된 picture와 늦은 응답을 검증했다.
미해결 사항: 환경 변경은 P51-02에서 작업한다. P49·P50 및 이 코드의 최신 전체 회귀를 실행한다.
다음 작업 번호: P51-02 및 P49-03·P50-03 결과 확인.

=== P46–P48 및 P49-01 DOM 전체 검증 (2026-12-12) ===
현재 작업 번호: P46·P47·P48 완료. P49-01을 포함해 전체 회귀를 확인했다.
완료한 내용: DOM 값 이터러블, MutationObserver 옵션 변환, 표 행 순서와 첫 행 삽입, HTMLCollection의 이름 조회 순서를 전체 회귀에 포함했다.
변경 파일: AGENTS.md, FEATURE_MATRIX.md 및 이 문서.
검증 결과: 92f46b65 제품 코드의 Java 6u45 Maven 전체 회귀 5,443건 통과, 실패·건너뜀 0건(build/p49-full.log).
미해결 사항: P49-02 및 P50의 최신 제품 전체 회귀. P51 그림 소스 작업 진행 중.
다음 작업 번호: P49-03·P50-03 및 P51-01.

=== P51 picture 소스와 환경 변경 반영 등록 (2026-12-12) ===
현재 작업 번호: P51-01 착수.
완료한 내용: picture의 source를 제거하거나 뷰포트가 바뀔 때 DOM과 페이지 이미지의 후보를 다시 맞추는 작업을 등록했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: tools/webfetch로 2026-12-12에 JRE 25에서 HTML Living Standard images.html을 조회했다(HTTP 200, 응답 수정일 2026-12-12). ImageLoads, ImageSelection, PageScripts의 뷰포트 진입점을 대조했다.
미해결 사항: 구현 및 검증. P46~P48·P49-01 전체 Maven 회귀 진행 중.
다음 작업 번호: P51-01.

=== P50-02 DOM 변경 통지를 공유 마이크로태스크 큐에 연결 (2026-12-12) ===
현재 작업 번호: P50-02 완료.
완료한 내용: 변경 통지가 최초 예약 위치에서 Promise·queueMicrotask와 순서대로 실행된다. 한 검사점의 통지 횟수가 기존 1,000회 한도에 이르면 다음 검사점에서 이어 간다.
변경 파일: MutationObservers, PageScripts, PageScriptsTest, PageRuntimeIntegrationTest, FrameWindowTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45로 컴파일했고 폼·페이지 런타임·파서·이벤트·프레임 Java 6 집중 회귀 86건이 통과했다(build/p50-microtask.log). 기존 클릭 통합 시험이 가정한 클릭·Promise·관찰자 순서를 실제 예약 순서인 클릭·관찰자·Promise로 갱신했다. 재귀 콜백의 한도 및 다음 검사점에서 이어지는 전달, 부모 스크립트가 같은 오리진 자식 문서를 바꿀 때의 큐를 확인했다.
미해결 사항: P50-03 및 P49-03의 최신 제품 전체 회귀. 앞선 P46~P48·P49-01 전체 Maven은 별도로 실행 중이다.
다음 작업 번호: P46-02·P47-02·P48-02 결과 확인 및 P49-03·P50-03.

=== P50-01 DOM 변경 통지의 관찰자 생성 순서 (2026-12-12) ===
현재 작업 번호: P50-01 완료.
완료한 내용: 같은 페이지에서 통지 대기 중인 관찰자를 생성 순서대로 호출한다. 재등록해도 생성 순서를 유지한다.
변경 파일: MutationObservers, PageScriptsTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45의 PageScriptsTest·DomBindingTest·InterfaceNamesTest 48건 통과(build/p50-order.log). 생성·등록·변경 순서가 다른 두 관찰자 및 콜백에서 생긴 후속 변경을 검증했다.
미해결 사항: Promise 및 queueMicrotask 사이의 마이크로태스크 통지 순서는 P50-02에서 작업한다.
다음 작업 번호: P50-02.

=== P50 변경 관찰 통지 순서 등록 (2026-12-12) ===
현재 작업 번호: P50-01 착수.
완료한 내용: 관찰자 생성 순서와 Promise·queueMicrotask 사이의 통지 순서를 후속 작업으로 등록했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: tools/webfetch로 2026-12-12에 조회한 DOM Standard의 관찰자 생성 인덱스 및 통지 마이크로태스크 알고리즘을 기존 PageScripts와 대조했다.
미해결 사항: 구현 및 검증. 앞선 전체 회귀 진행 중.
다음 작업 번호: P50-01.

=== P49-02 HTMLCollection의 이름 프로퍼티 (2026-12-12) ===
현재 작업 번호: P49-02 완료.
완료한 내용: 일반 HTMLCollection의 지원 이름을 중복 없이 Reflect.ownKeys에 반영했다. 이름은 프로토타입이나 기존 자체 프로퍼티를 가리지 않으며, 정수 인덱스에 해당하는 문자열 이름은 namedItem으로 조회한다.
변경 파일: ElementCollection, IndexedObject, DomInterfaces, DomBindingTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45의 DOM·폼·표·Microdata 집중 회귀 61건 통과(build/p49-names.log). 인덱스·문자열·심벌 순서, 읽기 전용과 열거 속성, 삭제·재정의, 라이브 갱신을 확인했다.
미해결 사항: P49-02가 포함된 제품의 전체 회귀. P46~P48·P49-01 제품의 전체 Maven 회귀는 진행 중이다.
다음 작업 번호: P46-02·P47-02·P48-02 결과 확인 및 P49-03.

=== P44-03 및 P45-03 폼과 DOM 전체 검증 (2026-12-12) ===
현재 작업 번호: P44·P45 완료.
완료한 내용: RadioNodeList의 상속·입양·명시적 값, MutationRecord의 정적 NodeList, 같은 문서에서 분리된 하위 트리의 임시 관찰을 전체 회귀에 포함했다.
변경 파일: AGENTS.md, FEATURE_MATRIX.md 및 이 문서.
검증 결과: d0222096 제품 코드의 Java 6u45 Maven 전체 회귀 5,435건 통과, 실패·건너뜀 0건(build/p45-full.log). 최초 개별 실행에서 지연된 PageRuntimeIntegrationTest도 전체 회귀에서 통과했다.
미해결 사항: 관찰 통지와 Promise의 상대적 마이크로태스크 순서, 문서 간 임시 관찰은 기능 표 DOM-10에 기록했다. P46~P48·P49-01 제품의 전체 회귀는 별도로 진행 중이다.
다음 작업 번호: P46-02·P47-02·P48-02 결과 확인 및 독립 작업 P49-02.

=== P49-01 HTMLCollection의 첫 ID 또는 이름 일치 (2026-12-12) ===
현재 작업 번호: P49-01 완료.
완료한 내용: HTMLCollection은 컬렉션 순서에서 ID 또는 HTML name이 맞는 첫 요소를 반환한다. HTMLOptionsCollection도 같은 구현을 사용한다.
변경 파일: ElementCollection, HtmlOptionsCollection, DomBindingTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 컴파일과 JRE 6u45의 DOM·폼·표·Microdata 집중 회귀 58건이 통과했다(build/p49-targeted.log). 이종 네임스페이스의 name 무시, ID 또는 이름 우선순위, 이름의 라이브 갱신을 확인했다.
미해결 사항: P49-02 지원 이름 프로퍼티와 P49-03 전체 회귀.
다음 작업 번호: P49-02.

=== P49 HTMLCollection 이름 조회 및 프로퍼티 등록 (2026-12-12) ===
현재 작업 번호: P49-01 착수.
완료한 내용: 일반 HTMLCollection에서 이름과 ID가 충돌하는 경우의 순서와 반영되지 않은 이름 키를 작업으로 등록했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: 2026-12-12에 tools/webfetch로 조회한 DOM Standard의 HTMLCollection 및 Web IDL 레거시 객체 규칙을 ElementCollection과 IndexedObject에 대조했다.
미해결 사항: 구현 및 검증. 앞선 전체 Java 6 회귀 진행 중.
다음 작업 번호: P49-01.

=== P48-01-a 빈 표의 첫 행 삽입 기록 (2026-12-12) ===
현재 작업 번호: P48-01-a 완료.
완료한 내용: 새 tbody가 필요한 첫 행 삽입에서 행을 본문에 먼저 붙이고 표에 본문을 삽입한다. 기존 빈 tbody에는 행을 직접 추가한다.
변경 파일: TableOps, PageScriptsTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45로 변경 파일을 컴파일했고 JRE 6u45에서 TableApiTest, PageScriptsTest, TableLayoutTest 57건이 통과했다(build/p48-insertion.log). 두 입력에서 알림의 대상과 추가 노드를 확인했다.
미해결 사항: P48-02 전체 회귀.
다음 작업 번호: P44-03·P45-03 결과 확인 및 P46~P48 전체 회귀.

=== P48-01 HTML 표의 행 그룹 순서와 인덱스 (2026-12-12) ===
현재 작업 번호: P48-01 완료.
완료한 내용: 라이브 table.rows가 thead, tbody·직접 자식, tfoot 순서로 반환한다. 각 그룹에서 트리 순서를 유지한다. 표 연산은 같은 행 순서를 쓰고 sectionRowIndex는 분리된 행 그룹에서도 그 그룹의 인덱스를 반환한다.
변경 파일: ElementCollection, ElementCollections, TableOps, TableApiTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45로 변경 파일을 컴파일했고 JRE 6u45의 표 DOM·레이아웃 및 일반 DOM 회귀 85건이 통과했다(build/p48-targeted.log). 여러 행 그룹, 직접 tr, 중첩 표·다른 네임스페이스, 인덱스 삽입·삭제를 확인했다.
미해결 사항: P46-02, P47-02, P48-02 전체 회귀. 행 순서와 무관한 표 메서드의 2014·현재 규격 차이와 headers 인터페이스는 이 항목의 검증에 포함하지 않았다.
다음 작업 번호: P44-03·P45-03 결과 확인 및 P46~P48 전체 회귀.

=== P48 HTML 표 행 순서 및 인덱스 등록 (2026-12-12) ===
현재 작업 번호: P48-01 착수.
완료한 내용: 소스 순서와 다른 HTMLTableElement.rows의 그룹 순서 및 분리된 구역의 sectionRowIndex를 계획에 추가했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: tools/webfetch로 JRE 25에서 HTML5 2014 §4.9를 2026-12-12에 HTTP 200으로 조회했다(2014-10-28 권고안). HTML Living Standard도 행 그룹 순서는 같다.
미해결 사항: 구현 및 검증. P44·P45의 이전 전체 Maven 회귀는 진행 중이다.
다음 작업 번호: P48-01.

=== P47-01 MutationObserverInit 사전과 attributeFilter 변환 (2026-12-12) ===
현재 작업 번호: P47-01 완료.
완료한 내용: MutationObserverInit 사전의 getter를 이름순으로 읽고 attributeFilter는 이터레이터에서 받은 값을 DOMString으로 즉시 변환한다. 변환이 실패하면 이전 등록이 유효하다.
변경 파일: MutationObservers, PageScriptsTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45로 변경 파일을 컴파일했고 JRE 6u45 TestRunner에서 PageScriptsTest, DomBindingTest, FormBindingTest, InterfaceNamesTest 63건이 통과했다(build/p47-targeted.log). Set·사용자 이터레이터, 프록시 읽기 순서, 잘못된 필터와 네임스페이스 속성, 명시적인 false 옵션을 확인했다.
미해결 사항: P47-02 및 P46-02 전체 회귀. 앞선 P44·P45 전체 Maven 회귀는 진행 중이다.
다음 작업 번호: P44-03·P45-03 결과 확인 및 P46-02·P47-02.

=== P47 MutationObserver 옵션 보완 등록 (2026-12-12) ===
현재 작업 번호: P47-01 착수.
완료한 내용: 목록 인덱스만 읽던 attributeFilter를 Web IDL 시퀀스로 처리하고 사전 읽기 순서를 맞추는 작업을 등록했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: 2026-12-12에 tools/webfetch로 조회한 DOM Standard §4.3.1 및 Web IDL §3.2.20–21을 기존 observe와 대조했다.
미해결 사항: 구현 및 검증. P44·P45 전체 실행이 진행 중이다.
다음 작업 번호: P47-01.

=== P46-01 DOM 값 이터러블 메서드 연결 (2026-12-12) ===
현재 작업 번호: P46-01 완료.
완료한 내용: NodeList와 DOMTokenList에 entries·keys·values·forEach를 Web IDL이 정한 프로퍼티 속성으로 연결했다. 배열 프로토타입이 변경된 뒤 DOM을 설치해도 원본 렐름 내장 함수를 참조한다.
변경 파일: DomInterfaces, ArrayMethods, DomBindingTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45로 변경 소스와 회귀를 컴파일했다. JRE 6u45 TestRunner의 DomBindingTest, FormBindingTest, PageScriptsTest, InterfaceNamesTest 61건 통과(build/p46-targeted.log). 라이브 목록과 정적 목록, forEach의 목록 인수, 기본 이터레이터와 프로퍼티 속성을 확인했다.
미해결 사항: P46-02 전체 회귀. P44·P45 전체 Maven 회귀가 진행 중이다.
다음 작업 번호: P44-03·P45-03 결과 확인 및 P46-02.

=== P46 DOM 값 이터러블 계획 등록 (2026-12-12) ===
현재 작업 번호: P46-01 착수.
완료한 내용: NodeList와 DOMTokenList에 없는 entries·keys·values와 기존 forEach의 속성 차이를 작업으로 등록했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: tools/webfetch로 2026-12-12 Web IDL Living Standard를 JRE 25에서 HTTP 200으로 조회했다(응답 수정일 2026-12-07). DOM Standard의 두 iterable 선언과 Web IDL §3.7.9를 DomInterfaces에 대조했다.
미해결 사항: 구현 및 검증. P44·P45 전체 Maven 회귀는 진행 중이다.
다음 작업 번호: P46-01.

=== P42-03 및 P43-03 실제 편집과 전체 검증 (2026-12-12) ===
현재 작업 번호: P42·P43 완료.
완료한 내용: Swing·데스크톱 실제 창의 편집 취소, 한글 IME 조합 직후 공백, 폼 및 옵션 컬렉션의 이름·인덱스 조회와 옵션 대입을 검증했다.
변경 파일: AGENTS.md, FEATURE_MATRIX.md 및 이 문서.
검증 결과: 9057981a 제품 코드의 Java 6u45 Maven 전체 회귀 5,428건 통과, 실패·건너뜀 0건(build/p43-full.log). 실제 키와 IME 결과는 build/p42-ime-after.log 및 build/p42-native-desktop.log에 있다.
미해결 사항: P44-03 및 P45-03 전체 Maven 검증은 별도로 진행 중이다.
다음 작업 번호: P44-03 및 P45-03.

=== P45-02 분리된 DOM 하위 트리 관찰 (2026-12-12) ===
현재 작업 번호: P45-02 완료.
완료한 내용: 같은 문서의 분리·이동 하위 트리에 원래 subtree 관찰 옵션을 임시로 유지한다. 같은 변경에 여러 등록이 맞아도 기록 하나만 전달하고, 그중 하나가 요청하면 oldValue를 포함한다. 재등록·disconnect·알림에서 임시 등록을 해제한다.
변경 파일: MutationObservers, PageScriptsTest, AGENTS.md 및 이 문서.
검증 결과: Swing 초기화 시험을 포함한 Java 6u45 회귀 51건 통과. 연속 분리, 이동, 필터, 중복 방지, takeRecords 뒤 임시 등록, 재등록·disconnect 및 콜백 중 후속 변경을 확인했다. PageRuntimeIntegrationTest의 첫 실행 지연 사례는 수정 전 코드와 수정 후 코드의 단일 시험에서 모두 재현됐고, 초기화 시험을 함께 실행하면 통과했다(build/p45-dom-headless.log, build/p45-dom-warm.log).
미해결 사항: P45-03과 P44-03 전체 Maven 검증. 최초 실행 지연 원인은 별도로 확인한다.
다음 작업 번호: P45-03 및 P44-03.

=== P45-01 MutationRecord 정적 NodeList (2026-12-12) ===
현재 작업 번호: P45-01 완료.
완료한 내용: addedNodes·removedNodes를 정적 NodeList로 전달하고 MutationRecord의 필드를 읽기 전용 프로토타입 접근자로 연결했다.
변경 파일: MutationObservers, PageScriptsTest, AGENTS.md 및 이 문서.
검증 결과: JRE 6u45 페이지 스크립트·DOM 요소 인터페이스·런타임 회귀 43건 통과. 같은 목록 객체, DOM 변경 전후 스냅샷, 노드 순서, takeRecords와 콜백, 빈 NodeList 및 getter 브랜드를 확인했다. tools/webfetch는 2026-12-12 JRE 25에서 DOM Standard를 HTTP 200으로 조회했다(응답 수정일 2026-12-08).
미해결 사항: P45-02 임시 관찰 및 전체 P45 검증, P44 전체 회귀, P42·P43 통합 전체 회귀.
다음 작업 번호: P45-02.

=== P45 DOM 변경 기록 및 임시 관찰 등록 (2026-12-12) ===
현재 작업 번호: P45-01 착수.
완료한 내용: 기능 표 DOM-10의 MutationRecord 노드 목록 및 분리된 하위 트리 관찰을 계획에 추가했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: DOM Standard §4.3.2–3을 MutationObservers 및 MutationRecord 코드와 대조했다.
미해결 사항: P45-01~03 구현과 검증, P44 전체 회귀, P42·P43 통합 전체 회귀.
다음 작업 번호: P45-01.

=== P44-02 RadioNodeList의 명시적 값 (2026-12-12) ===
현재 작업 번호: P44-02 완료.
완료한 내용: HTML5 2014의 RadioNodeList.value가 선택한 라디오 버튼의 명시적 value를 읽도록 맞췄다. 목록에 값을 쓰면 속성값이 일치하는 첫 버튼을 선택한다. 개별 input.value 및 폼 전송은 속성이 없는 라디오 버튼에 on을 사용한다.
변경 파일: RadioNodeList, FormBindingTest, AGENTS.md 및 이 문서.
검증 결과: JRE 6u45 폼 바인딩·DOM·선택 UI·레거시 메뉴 회귀 74건 통과. 기존 필드 값과 URL 인코딩된 폼 본문, 명시값으로 선택하는 경로를 확인했다.
미해결 사항: P44-03 전체 Maven 회귀. P42·P43 통합 전체 회귀는 별도로 진행 중이다.
다음 작업 번호: P44-03.

=== P44-01 RadioNodeList의 NodeList 상속 (2026-12-12) ===
현재 작업 번호: P44-01 완료.
완료한 내용: RadioNodeList를 실제 NodeList에 연결해 length와 item을 상속하도록 했다. form·fieldset의 소유 문서가 바뀌어도 이미 받은 목록의 캐시가 새 문서의 변경을 반영한다.
변경 파일: FormControlsCollection, FormElementList, RadioNodeList, DomInterfaces, FormBindingsCollections, FormBindingTest, FormControlStateTest, AGENTS.md 및 이 문서.
검증 결과: JRE 6u45 폼 바인딩·DOM·선택 UI·레거시 메뉴 회귀 73건 통과. 상속 메서드 수신자, DOM 문서 입양 뒤 이름 변경과 라이브 조회를 확인했다.
미해결 사항: P44-02~03 및 별도 P42·P43 통합 전체 회귀.
다음 작업 번호: P44-02.

=== P43-03 옵션 컬렉션 및 IME 통합 회귀 준비 (2026-12-12) ===
현재 작업 번호: P43-03 및 P42-03 통합 전체 회귀 준비 완료.
완료한 내용: 옵션 컬렉션의 프로토타입과 읽기·쓰기·호출, 키 이벤트 취소와 실제 입력기 확인을 기능 표에 기록했다.
변경 파일: 기능 표와 이 문서.
검증 결과: 옵션 컬렉션 집중 검증 53건, 키보드·편집·IME 집중 검증 79건, 실제 Swing·데스크톱에서 물리 키와 한글 입력기 결과 확인. 전체 Maven은 P43 및 P42의 IME 수정이 함께 들어 있는 코드로 실행한다.
미해결 사항: 통합 전체 Java 6 회귀 결과.
다음 작업 번호: P42-03·P43-03 및 독립 작업 P44-01.

=== P44 RadioNodeList 상속 등록 (2026-12-12) ===
현재 작업 번호: P44-01 준비.
완료한 내용: RadioNodeList가 스크립트 프로토타입으로 NodeList를 상속하지만 Java의 NodeList 수신자로 인식되지 않는 지점을 확인했다. HTML5 2014는 이 목록의 value를 이름이 같은 라디오 버튼의 실제 value 속성으로 조회한다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: P41에서 조회한 W3C 권고안 §2.7.2.2를 FormBindingsCollections, DomInterfaces, RadioNodeList와 대조했다.
미해결 사항: P44-01~03. IME 수정분을 포함한 P42·P43 전체 회귀를 별도로 확인한다.
다음 작업 번호: P44-01.

=== P42-03 실제 한글 입력기 캐럿 수정 및 확인 (2026-12-12) ===
현재 작업 번호: P42-03 실제 키와 입력기 확인 완료. 최종 코드 전체 회귀 필요.
완료한 내용: 실제 Windows 한글 입력기에서 일반 키 처리 변경 뒤 공백이 마지막 음절 앞에 들어가는 문제를 재현했다. 조합 직후 첫 키가 Swing의 확정된 캐럿을 반영하도록 수정했다.
변경 파일: ControlEditor, PageKeyboard, PageFormHost, FormControlIntegrationTest, 이 문서.
검증 결과: JRE 6u45의 폼·편집·입력기·클립보드·키보드 시험 79건 통과. 실제 Swing 및 데스크톱 시험 창에서 x·y·z 취소 뒤 ab, 한글 조합 뒤 공백이 있는 한글 값을 확인했다. build/p42-native-swing.log, build/p42-ime-baseline.log, build/p42-ime-after.log, build/p42-native-desktop.log.
미해결 사항: 현재 P42 전체 빌드는 수정 전 코드다. IME 수정과 P43을 포함한 새 전체 빌드 결과를 확인해야 한다.
다음 작업 번호: P42-03 및 P43-03.

=== P43-02 옵션 인덱스와 레거시 호출 (2026-12-12) ===
현재 작업 번호: P43-02 완료.
완료한 내용: select.options의 쓰기 가능한 인덱스와 폼·옵션 컬렉션의 이름 직접 호출을 연결했다. 큰 인덱스가 기존 한도보다 많은 옵션 생성을 요구하면 DOM을 변경하기 전에 IndexSizeError를 반환한다.
변경 파일: HtmlOptionsCollection, FormBindingsCollections, IndexedObject, FormCollectionObject, FormBindingTest, AGENTS.md 및 이 문서.
검증 결과: JRE 6u45 폼 바인딩·select·선택 UI와 레거시 메뉴 시험 53건 통과. 이름 충돌, 교체·누락 위치 채우기·null 삭제, 수신자와 기술자, 잘못된 값과 매우 큰 인덱스를 검증했다.
미해결 사항: P43-03 전체 회귀. P42 전체 회귀가 실행 중이며 실제 OS 입력기 재검증이 남아 있다.
다음 작업 번호: P43-03.

=== P43-01 옵션 컬렉션 프로토타입 (2026-12-12) ===
현재 작업 번호: P43-01 완료.
완료한 내용: HTMLOptionsCollection을 실제 HTMLCollection에 연결했다. HTMLCollection의 item과 namedItem을 상속하고 id 또는 name이 일치하는 첫 option을 트리 순서로 반환한다.
변경 파일: ElementCollection 및 파생 컬렉션, HtmlOptionsCollection, HtmlSelectElement, FormElementList, DomInterfaces, FormBindingsCollections, FormBindingTest, AGENTS.md 및 이 문서.
검증 결과: JRE 6u45 폼 바인딩·select DOM·선택 UI와 레거시 메뉴 시험 52건 통과. 프로토타입·암시적 이름과 숫자 접근·길이 변경·옵션 제거를 확인했다.
미해결 사항: P43-02~03 및 P42 전체 회귀와 실제 입력기 검증.
다음 작업 번호: P43-02.

=== P41-04 폼 컬렉션 전체 검증 (2026-12-12) ===
현재 작업 번호: P41 완료.
완료한 내용: P41 제품 코드 전체를 JRE 6u45로 검증했다.
변경 파일: AGENTS.md, 기능 표, 이 문서.
검증 결과: 고정 코드 4bb8d024의 mvn -B -o verify 성공. 엔진 892건, TLS 109건, 브라우저 4,298건, 비디오 53건, 데스크톱 71건으로 총 5,423건 통과. 실패·건너뜀 0건. 두 Opus 원본 벡터 세트와 실행 JAR 포함.
미해결 사항: P42-03 물리 키·IME 및 전체 회귀, P43의 옵션 컬렉션 상속·레거시 조회.
다음 작업 번호: P42-03 및 독립 항목 P43-01.

=== P43 옵션 컬렉션의 상속과 레거시 접근 등록 (2026-12-12) ===
현재 작업 번호: P43-01 준비.
완료한 내용: 옵션 컬렉션의 프로토타입이 HTMLFormControlsCollection에 연결되고, Java의 옵션 인덱스 setter가 스크립트에 연결되지 않는 것을 확인했다. HTML5 2014 §2.7.2.2~3의 레거시 호출과 함께 작업으로 분리했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: P41에서 조회한 W3C HTML5 2014 infrastructure와 DomInterfaces·FormBindingsCollections·IndexedObject를 대조했다.
미해결 사항: P43-01~03. P41 전체 회귀, P42 실제 IME 및 전체 회귀도 별도로 진행한다.
다음 작업 번호: P43-01.

=== P42-03 Swing·데스크톱 편집기 이벤트 확인 (2026-12-12) ===
현재 작업 번호: P42-03 실제 창과 전체 회귀를 확인 중.
완료한 내용: uicheck에 시험 창의 편집기에만 AWT 키를 보내는 단계를 추가했다. Swing과 데스크톱에서 axyzb 입력의 x·y·z가 각각 예상 이벤트에서 취소되고 값과 화면이 ab로 남는 것을 확인했다.
변경 파일: uicheck의 UiCheck.java 및 두 도구 문서, 이 문서.
검증 결과: JRE 6u45에서 두 창 모두 `--editor-type axyzb --expect-storage value ab` 통과. build/p42-editor-swing.log, build/p42-editor-desktop.log 및 build/p42-ui 스크린샷.
미해결 사항: 물리 키 및 OS 한글 입력기 재검증, P42 전체 Maven 결과. 물리 키 재확인에서는 별도 입력이 같은 창의 로그에 들어왔다.
다음 작업 번호: P42-03. P41-04 전체 회귀도 확인한다.

=== P42-02-b 삭제와 줄바꿈 (2026-12-12) ===
현재 작업 번호: P42-02 완료.
완료한 내용: Backspace·Delete와 textarea Enter를 문서 큐에서 처리한다. 키 이벤트가 취소된 경우 및 수정할 범위가 없는 경우 입력 이벤트가 발생하지 않는다. Shift+Delete 등의 플랫폼 단축키는 기존 경로를 이용한다.
변경 파일: PageKeyboard, PageFormHost, FormControlIntegrationTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 폼·편집·IME·클립보드 키 및 호스트 명령 회귀 78건 통과. Swing 컴포넌트에 직접 보낸 키로 삭제·줄바꿈 취소, 서로게이트 쌍과 커서 위치, inputType을 확인했다.
미해결 사항: P42-03 실제 키보드·IME 확인과 전체 Maven 회귀.
다음 작업 번호: P42-03. P41-04는 별도 전체 회귀 실행 중.

=== P42-02-a 일반 문자 키 이벤트 취소 반영 (2026-12-12) ===
현재 작업 번호: P42-02-a 완료.
완료한 내용: 일반 문자 키에 대해 keydown·keypress·beforeinput을 문서 큐에서 처리한 뒤 허용한 편집을 DOM과 Swing에 반영한다. 연속 입력 중 취소된 문자가 뒤 입력에 섞이지 않으며 수치의 미완성 표시값을 보존한다.
변경 파일: PageKeyboard, PageFormHost, FormControlIntegrationTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 폼·IME·편집·키보드 집중 검증 61건 통과. 실제 Swing 컴포넌트에 표준 KeyboardFocusManager로 연속 키를 전달한 FormControlIntegrationTest 14건도 통과했다.
미해결 사항: P42-02-b 삭제·줄바꿈, P42-03 실제 키와 전체 회귀. 실제 키 재확인 한 차례에 별도 입력이 섞여 그 결과는 완료 근거로 사용하지 않았다. P41 전체 Maven 실행 중.
다음 작업 번호: P42-02-b.

=== P40-04 수치·날짜·시간 전체 검증 (2026-12-12) ===
현재 작업 번호: P40 완료.
완료한 내용: 수치 조절과 날짜·시간 선택의 실제 창 확인에 이어 P40 제품 코드 전체를 JRE 6u45로 검증했다.
변경 파일: AGENTS.md, 기능 표, 이 문서.
검증 결과: 고정 코드 7a3b64dd의 mvn -B -o verify 성공. 엔진 892건, TLS 109건, 브라우저 4,295건, 비디오 53건, 데스크톱 71건으로 총 5,420건 통과. 실패·건너뜀 0건. 두 Opus 원본 벡터 세트와 실행 JAR 포함.
미해결 사항: P40 범위 없음. P41 전체 회귀 및 P42 키 이벤트 취소 진행.
다음 작업 번호: P42-02-a. P41-04 전체 검증도 확인한다.

=== P42-01 실제 키 이벤트 취소 재현 (2026-12-12) ===
현재 작업 번호: P42-01 완료.
완료한 내용: Swing 폼 편집기에 실제 키로 axyzb를 입력했다. 사이트가 x의 keydown과 y의 keypress, z의 beforeinput을 취소하면 ab가 기대되나 실제 값은 axyb였다. 로그에서 x·y의 input과 z의 input 생략을 확인했다.
변경 파일: AGENTS.md, uicheck의 edit-cancel.html, 도구 문서와 이 문서.
검증 결과: JRE 6u45 실제 창, build/p42-reproduction.log 및 build/p42-ui/swing/before.png. 키다운·키프레스의 취소 여부를 DOM 큐 뒤의 Swing 기본 동작에 전달할 필요가 있다.
미해결 사항: P42-02~03. P41 전체 회귀를 별도로 진행한다.
다음 작업 번호: P42-02-a.

=== P41-04 폼 컬렉션 회귀 준비 (2026-12-12) ===
현재 작업 번호: P41-04 전체 검증 준비 완료.
완료한 내용: 폼 컬렉션의 반환 타입, 선택 상태와 동명 목록에 대한 기능 표를 갱신했다.
변경 파일: 기능 표와 이 문서.
검증 결과: Java 6u45 폼 중심 회귀 69건 통과. P40 전체 빌드가 종료되면 4bb8d024 이후 제품 코드의 별도 전체 Maven 빌드를 실행한다.
미해결 사항: P41 전체 회귀 결과를 확인한다.
다음 작업 번호: P41-04.

=== P41-03 fieldset 동명 컨트롤 (2026-12-12) ===
현재 작업 번호: P41-03 완료.
완료한 내용: form과 fieldset의 HTMLFormControlsCollection이 이름 매칭을 공유했다. fieldset은 실제 후손을 기준으로 하며 동명 컨트롤이 여럿이면 라이브 RadioNodeList를 반환한다.
변경 파일: FormControlsCollection, HtmlFieldSetElement, RadioNodeList, FormBindingTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45의 폼 바인딩·DOM·선택 UI·레거시 메뉴 69건 통과. 다른 폼 소유자의 후손 포함, 외부 같은 이름 제외, 체크값과 제거·이름 변경에 따른 목록 갱신을 확인했다. tools/webfetch를 JRE 25로 실행해 W3C HTML5 2014 infrastructure §2.7.2.2를 조회했다(2026-12-12, HTTP 200, 응답 수정일 2014-10-24).
미해결 사항: P41 전체 Maven 회귀. P40 별도 전체 회귀 진행 중.
다음 작업 번호: P41-04.

=== P41-02 라이브 selectedOptions HTMLCollection (2026-12-12) ===
현재 작업 번호: P41-02 완료.
완료한 내용: select의 selectedOptions를 HTMLCollection에 연결했다. DOM 이동과 별도로 option 선택 상태가 바뀌어도 컬렉션을 다시 계산하고 해당 select가 소유한 선택된 옵션만 모은다.
변경 파일: ElementCollection, ElementCollections, HtmlSelectElement, FormElementList, FormBindingsCollections, FormBindingTest, AGENTS.md 및 이 문서.
검증 결과: JRE 6u45에서 FormBindingTest·FormSelectTest·FormPickerIntegrationTest·LegacyContextMenuIntegrationTest 50건 통과. HTMLCollection item·namedItem, 프로토타입·동일성, 폼 초기화, optgroup 및 비소속 옵션 이동을 검증했다.
미해결 사항: P41-03~04. P40 별도 전체 회귀.
다음 작업 번호: P41-03.

=== P41-01 라이브 labels NodeList (2026-12-12) ===
현재 작업 번호: P41-01 완료.
완료한 내용: labels를 NodeList에 연결했다. 분리된 트리의 루트인 라벨을 포함하고 제어 관계·입력 타입이 바뀌면 이전에 얻은 목록도 갱신한다.
변경 파일: HtmlControl, LabelList, LegacyContextMenu, FormElementList, FormBindingsCollections, FormControlStateTest, FormBindingTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45의 FormBindingTest·FormControlStateTest·LegacyContextMenuIntegrationTest 43건 통과. NodeList 프로토타입·숫자 인덱스·item·숨김 입력·동일성과 라이브 변경·분리된 암묵 라벨 확인.
미해결 사항: P41-02~04. P40 전체 Maven 검증 진행 중.
다음 작업 번호: P41-02.

=== P41 라이브 폼 컬렉션 등록 (2026-12-12) ===
현재 작업 번호: P41-01 착수. P40 전체 Maven 검증과 병행한다.
완료한 내용: HTML5 2014가 labels에 NodeList, selectedOptions에 HTMLCollection, fieldset.elements에 HTMLFormControlsCollection을 정한 것을 규격과 실제 코드로 대조했다. fieldset의 반환 타입은 맞으며 동명이 여러 개인 경우의 이름 접근이 남아 있다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: P39에서 조회한 W3C 권고안의 §4.10.4, §4.10.7, §4.10.15를 확인했다.
미해결 사항: P41-01~04 구현과 검증. P40-04 별도 전체 회귀.
다음 작업 번호: P41-01.

=== P40-04 실제 Swing 및 데스크톱 폼 조절 (2026-12-12) ===
현재 작업 번호: P40-04 전체 회귀 검증 중.
완료한 내용: 실제 Swing과 데스크톱 앱에서 수치 증감, 윤년 날짜와 밀리초 시간 선택·취소, 키와 버튼을 확인했다. 데스크톱에서 2020-W53의 연도를 조절해 2021-W52를 고르고, 월과 지역 날짜·시간도 바꿔 폼을 제출했다.
변경 파일: 제품 README, 기능 표, uicheck의 확인 페이지 및 사용 문서, 이 문서.
검증 결과: JRE 6u45 실제 창에서 amount=2, day=2024-02-29, time=09:36:02.015와 month=2027-10, week=2021-W52, local=2024-03-10T02:31:01.005를 서버가 수신했다. build/p40-swing-dialogs.log 및 build/p40-desktop-dialogs.log, build/p40-ui 스크린샷.
미해결 사항: 7a3b64dd 제품 코드의 전체 Maven 결과 기록.
다음 작업 번호: P40-04.

=== P40-03 월·주·지역 날짜와 시간 (2026-12-12) ===
현재 작업 번호: P40-03 완료.
완료한 내용: 달력·시계 필드를 합쳐 month·week·datetime-local을 연결했다. 52주와 53주 사이의 변경을 제한하고 지역 날짜·시간은 시간대 변환 없이 유지한다.
변경 파일: TemporalInputDialog, DateTimeSyntax, ControlDisplay, FormPickerIntegrationTest, TemporalInputDialogTest, AGENTS.md 및 이 문서.
검증 결과: JRE 6u45 분리 클래스패스의 폼·선택기·편집·유효성·레이아웃·페인트 78건 통과. 네 자리 연도, ISO 53주 제한, 지역 날짜·시간의 초·밀리초와 정규화된 제출을 확인했다.
미해결 사항: P40-04 실제 창과 전체 회귀.
다음 작업 번호: P40-04.

=== P39-02-c HTML 입력 제안 전체 검증 (2026-12-12) ===
현재 작업 번호: P39 완료.
완료한 내용: P39 제품 코드 전체를 JRE 6u45로 검증했다. 실제 Swing·데스크톱 선택과 폼 전송은 앞선 입력 제안 검증에 기록했다.
변경 파일: AGENTS.md, 기능 표, 이 문서.
검증 결과: 고정 코드 8c2fcb16의 mvn -B -o verify 성공. 엔진 892건, TLS 109건, 브라우저 4,288건, 비디오 53건, 데스크톱 71건, 총 5,413건이 통과했다. 실패·건너뜀 0건, 두 Opus 원본 벡터 세트와 실행 JAR 검증 포함.
미해결 사항: P39 범위 없음. 기능 표에 남아 있는 표준 호환성 및 P40 계속 진행.
다음 작업 번호: P40-03.

=== P40-02 날짜·시간 선택기 (2026-12-12) ===
현재 작업 번호: P40-02 완료.
완료한 내용: date·time에 Swing 선택기 단추와 F4 및 Alt+ArrowDown을 연결했다. 날짜는 월과 윤년에 맞춰 일수를 제한하고 시간은 초와 밀리초를 유지한다. 선택 또는 취소 뒤 값·이벤트·폼 전송을 확인했다.
변경 파일: TemporalInputDialog, ControlOverlays, PageFormHost, PageInput, ControlDisplay, DateTimeSyntax, ControlPainter, ControlSnapshot, FormPickerIntegrationTest, TemporalInputDialogTest, uicheck 폼 페이지, AGENTS.md 및 이 문서.
검증 결과: JRE 6u45의 분리 클래스패스에서 수치·날짜·시간, 폼, 편집, 레이아웃과 페인트 시험 76건 통과. 360×230 Swing 실제 창에서 수치 2, 2024-02-29, 09:36:02.015를 조절해 루프백 GET으로 전송했다. 262×133 날짜 및 262×159 시간 선택기의 스크린샷을 확인했고 Esc 취소를 시험했다. 로그 build/p40-swing-dialogs.log.
미해결 사항: month·week·datetime-local 연결, 데스크톱 실제 창 및 전체 회귀.
다음 작업 번호: P40-03.

=== P40-01 number 단계 조절 (2026-12-12) ===
현재 작업 번호: P40-01 완료.
완료한 내용: number의 오른쪽 위·아래 화살표와 단독 ArrowUp/ArrowDown에 수치 조절을 연결했다. min/max/step 계산을 공유하고 step=any의 사용자 조작은 1만큼 이동해 범위로 제한한다. 목록 화살표와 Alt+ArrowDown은 수치 제안을 연다. 취소된 DOM 클릭 또는 키와 변경하지 않은 조절은 값을 바꾸지 않는다.
변경 파일: HtmlInputElement, ControlPainter, ControlSnapshot, PageFormHost, PageInput, PageKeyboard, FormPickerIntegrationTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45의 FormPickerIntegrationTest·FormControlIntegrationTest·FormImeEventsTest·ControlPaintTest·ControlLayoutTest·FormValidationTest 73건 통과. sourcecheck 및 git diff --check 통과.
미해결 사항: 날짜·시간 선택 연결과 P40 실제 창·전체 검증. P39 별도 전체 회귀 진행 중.
다음 작업 번호: P40-02.

=== P40 수치 조절 및 날짜·시간 선택 등록 (2026-12-12) ===
현재 작업 번호: P40-01 착수.
완료한 내용: 기능 표 HTML-10에 남은 number 조절 및 날짜·시간 선택과 관련 회귀를 계획에 기록했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: P39에서 가져온 W3C HTML5 2014 폼 권고안의 수치 상태, stepUp·stepDown 및 날짜·시간 상태를 확인했다.
미해결 사항: P40-01~04 구현과 검증. P39 전체 Maven 회귀 실행 중.
다음 작업 번호: P40-01.

=== P39-02-c 실제 입력 제안 확인 (2026-12-12) ===
현재 작업 번호: P39-02-c 전체 회귀 중.
완료한 내용: 실제 Swing 및 데스크톱 앱 창에서 목록을 표시하고 키보드·마우스로 제안을 선택하거나 Esc로 닫았다. 텍스트 Jeju, 수치 16, 색 #2060a0을 선택해 각 change와 루프백 GET의 세 값을 확인했다.
변경 파일: uicheck의 datalist 확인 페이지 및 양쪽 문서, 제품 README, 기능 표, 이 문서.
검증 결과: JRE 6u45 uicheck 실제 창 두 실행에서 전송 성공. build/p39-real-swing.log와 build/p39-real-desktop.log 및 build/p39-ui의 스크린샷에 기록했다. 별도 전체 Maven 검증에는 P39 제품 코드 8c2fcb16을 사용한다.
미해결 사항: 전체 Maven 회귀 결과를 확인한 뒤 P39를 마무리한다.
다음 작업 번호: P39-02-c.

=== P39-02-b 수치·날짜·색과 마우스 제안 (2026-12-12) ===
현재 작업 번호: P39-02-b 완료.
완료한 내용: 숫자·날짜·월·주·시간·datetime-local·범위·색의 제안 값 검증과 정리, Alt+ArrowDown, 클릭할 수 있는 화살표를 연결했다. 슬라이더의 이동과 기존 색 선택 단추를 유지했다. 실제 창에서 드롭다운을 붙인 뒤 뷰포트를 배치해 표시할 행을 그린다.
변경 파일: HtmlInputElement, PageFormHost, ControlEditor, ControlOverlays, ControlPainter, ControlSnapshot, FormPickerIntegrationTest, AGENTS.md 및 이 문서.
검증 결과: Java 6u45에서 FormPickerIntegrationTest, FormControlIntegrationTest, FormImeEventsTest, ControlPaintTest, ControlLayoutTest 총 58건 통과. 실제 Swing 창에서 화살표 단추·마우스 선택, Esc, 색·수치 선택, GET 전송도 확인했다.
미해결 사항: P39-02-c의 데스크톱 및 전체 회귀 확인.
다음 작업 번호: P39-02-c.

=== P38-05 전체 Java 6 검증 (2026-12-12) ===
현재 작업 번호: P38 완료.
완료한 내용: Swing 컴포넌트와 데스크톱의 실제 업로드 검증과 별도로, P38 제품 코드 전체를 JRE 6u45로 검증했다.
변경 파일: AGENTS.md, 기능 표 및 이 문서.
검증 결과: 고정 코드 b1d63bb0의 mvn -B -o verify 성공. 엔진 892건, TLS 109건, 브라우저 4,282건, 비디오 53건, 데스크톱 71건으로 총 5,407건 통과. 실패·건너뜀 0건. 두 Opus 원본 벡터 세트, 예제 및 데스크톱 실행 JAR 확인 포함.
미해결 사항: P38 범위 없음. P39 제안 기능 및 기능 표에 남은 표준 호환성 진행 중.
다음 작업 번호: P39-02-b.

=== P39-02-a 텍스트 입력 제안 (2026-12-12) ===
현재 작업 번호: P39-02-a 완료.
완료한 내용: ArrowDown으로 텍스트 입력의 제안을 열고 Enter 또는 마우스로 고른다. 값과 라벨, Esc 취소, Tab 이동, 옵션 변경 재검사, 읽기 전용, beforeinput 취소와 input·change를 적용한다. 여러 이메일 주소는 입력 중인 마지막 조각을 대체하거나 유효한 주소들 뒤에 새 주소를 붙인다.
변경 파일: PageFormHost, ControlPicker, ControlOverlays, PickSpec, HtmlInputElement, FormPickerIntegrationTest, AGENTS.md 및 이 문서.
검증 결과: JDK 6u45 분리 클래스패스에서 FormPickerIntegrationTest·FormControlIntegrationTest·FormImeEventsTest 28건 통과. sourcecheck와 git diff --check 통과.
미해결 사항: 수치·날짜·시간·색·범위 제안 및 마우스로 목록 열기, 실제 창 확인.
다음 작업 번호: P39-02-b.

=== P39-01 datalist DOM 정합 (2026-12-12) ===
현재 작업 번호: P39-01 완료.
완료한 내용: datalist.options는 HTML option 후손의 라이브 HTMLCollection을 반환한다. password에는 list 연관을 적용하지 않는다.
변경 파일: HtmlDataListElement, HtmlInputElement, FormBindingTest, AGENTS.md, 기능 표 및 이 문서.
검증 결과: JDK 6u45에서 수정 파일을 컴파일하고 배포 JAR과 분리 클래스패스로 FormBindingTest·FormSelectTest 20건을 실행해 모두 통과했다. 컬렉션 종류·동일성·삽입·삭제·이름 공간·중복 ID·타입 변경을 확인했다.
미해결 사항: P39-02 컨트롤 입력 제안, P38-05 별도 전체 회귀.
다음 작업 번호: P39-02.

=== P39 HTML 폼의 datalist 제안 확인 (2026-12-12) ===
현재 작업 번호: P39-01 착수. P38-05 전체 빌드 회귀와 병행한다.
완료한 내용: 기존 계획의 전체 요구사항 기준과 기능 표를 대조했다. HTML5 2014 기본 범위인 datalist의 입력 제안이 미구현 상태이며, 기존 options 컬렉션 타입 및 password의 list 접근이 규격과 다른 것을 확인했다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 2026-12-12 tools/webfetch를 Zulu 25에서 실행해 W3C HTML5 2014-10-28 폼 권고안(HTTP 200, 응답 수정일 2014-10-24)을 확인했다.
미해결 사항: P39-01 DOM 정합 및 P39-02 실제 제안 UI. 기능 표에 남은 다른 호환성 항목은 전체 목표 검증에 포함한다.
다음 작업 번호: P39-01. P38-05 전체 빌드는 계속 확인한다.

=== P38-05 실제 업로드 점검 (2026-12-12) ===
현재 작업 번호: P38-05 전체 회귀 검증 중.
완료한 내용: 실제 Swing 파일 선택기에서 한도를 4 MiB에서 5 MiB로 바꿔 동일한 5 MiB 파일의 제외와 정확한 경계 수락을 확인했다. 데스크톱에서 업로드 설정을 70 MiB로 바꿔 65 MiB 파일을 놓고 폼을 제출했다.
변경 파일: 양쪽 README, 기능 표, tools/uicheck의 파일 선택·드롭/한도 및 루프백 수신 검증.
검증 결과: Java 6 실제 창에서 Swing POST 5,243,100바이트 및 데스크톱 POST 68,157,666바이트 수신을 확인했다. 재시작 및 기본값 복원 결과는 build/p38-ui에 기록했다.
미해결 사항: 전체 Maven 회귀 결과 기록.
다음 작업 번호: P38-05.

=== P38-04 데스크톱 업로드 설정 (2026-12-12) ===
현재 작업 번호: P38-04 완료.
완료한 내용: 업로드 탭에서 파일당 및 드롭 합계 한도를 MiB로 편집하고 복원한다. 설정 저장·복원과 현재·새 탭 및 팝업 적용을 연결했다.
변경 파일: Settings, SettingsStore, SettingsDialog, BrowserTab, 설정·팝업 시험 및 데스크톱 사용·구조 문서.
검증 결과: Java 6의 Settings 필터 23건과 실행 JAR smoke가 통과했다. 실제 창에서 1 및 70 MiB 입력, 65 MiB 드롭 거부·수락, POST 전송, 재시작, 복원 취소·확인을 검증했다.
미해결 사항: 컴포넌트 실제 파일 선택과 전체 회귀 결과 기록.
다음 작업 번호: P38-05.

=== P38-03 파일 읽기 한도 공개 설정 (2026-12-12) ===
현재 작업 번호: P38-03 완료.
완료한 내용: SwingWebPanel에서 두 읽기 한도를 설정·조회·복원할 수 있다. 파일 선택과 드롭은 시작 시에 설정값을 확보하고, 새 팝업은 여는 컴포넌트의 값을 복사한다.
변경 파일: FileReadLimits, SwingWebPanel, BrowserSession, PageFormHost, PageFileDrop, 파일 선택·드롭·팝업 시험 및 공개 계약.
검증 결과: Java 6 File 필터 92건과 팝업 집중 시험 1건 통과. 파일당 경계, 여러 파일의 드롭 합계, 선택기 중 설정 변경, 컴포넌트별 독립 설정, 기본값 복원과 폐기 후 변경 제한을 확인했다.
미해결 사항: 데스크톱 설정 저장 및 실제 Swing·데스크톱 검증.
다음 작업 번호: P38-04.

=== P38-02-b multipart 네트워크 스트리밍 (2026-12-12) ===
현재 작업 번호: P38-02 완료.
완료한 내용: multipart 인코더가 헤더와 길이를 계산하고 Java 6의 HTTP·HTTPS 연결에 파일 스냅샷을 순차 전송한다. 프레임·새 창 제출에 같은 재사용 본문을 전달하며 이력에서는 4 MiB 이하만 바이트 배열로 보관한다.
변경 파일: FormEncoders, FormSubmission, HtmlFormElement, PostData와 폼 탐색 경로, RequestBody·ResourceRequest·HTTP/TLS 소켓 전송, 통합 검증 및 문서.
검증 결과: Java 6의 Form 필터 187건 통과. 32 MiB 힙에서 HTTP의 48 MiB+2 MiB와 HTTPS의 5 MiB+2 MiB 업로드가 307 전후 모두 파일·경계 바이트가 일치했다. 전송 중 취소와 연결 끊김 각 1건 통과.
미해결 사항: 컴포넌트 읽기 한도 공개 설정과 데스크톱 설정 창.
다음 작업 번호: P38-03.

=== P38-02-a 디스크 파일 선택 스냅샷 (2026-12-12) ===
현재 작업 번호: P38-02-a 완료.
완료한 내용: 선택기·드롭의 파일을 최대 64 KiB 복사 버퍼로 임시 저장한다. DOM과 스크립트의 File·Blob 조각은 그 스냅샷을 공유하며, 파일 내용을 반환하는 API가 읽을 때만 필요한 바이트를 배열로 만든다. 스냅샷과 열린 읽기 핸들의 수명을 연결하고 미사용 파일과 정상 종료 때의 잔여 파일을 정리한다.
변경 파일: PageFormHost, FileEntry, FileSnapshot, FormEncoders, Blob 및 FileReader·FormData 연결, NativeFileDropTest, 계획 및 이 문서.
검증 결과: Java 6의 File 필터 86건과 최종 NativeFileDrop 6건 통과. -Xmx32m에서 48 MiB 캡처와 원본 삭제 뒤 범위 읽기, 독립 선택·인터럽트, iframe 탐색과 File 조각 읽기 검증. JVM 종료 후 시험 임시 폴더에 스냅샷 0개.
미해결 사항: 네트워크의 일반 폼 multipart 본문은 여전히 배열로 조립한다. P38-02-b에서 전송과 이력 경로를 나눈다.
다음 작업 번호: P38-02-b.

=== P38-01 최초 POST와 이력 본문 분리 (2026-12-12) ===
현재 작업 번호: P38-01 완료.
완료한 내용: 첫 POST를 구성할 때 본문 전체를 유지한다. 페이지 응답으로 남기는 제출 정보에는 기존과 같은 4 MiB 보관 한도를 적용한다. 이력 전용 데이터가 요청으로 유입되면 오류로 처리한다.
변경 파일: PostData, PageSnapshot, NetworkPageLoader, 폼·프레임·새 창 검증, 계획·API 계약·기능 표 및 이 문서.
검증 결과: Java 6에서 Form 필터 185건, 직접 실행한 FormNavigationIntegrationTest·FrameNavigationTest·PopupWindowsTest 33건 통과, 실패·건너뜀 0건. 경계 4 MiB 전후와 5 MiB 파일의 바이트, 프레임·새 창 POST, 이력과 새로고침을 확인했다. Java 파일 6개 소스 규칙 위반 0건.
미해결 사항: multipart와 파일 읽기의 메모리 사용, 공개 한도 설정 및 데스크톱 화면.
다음 작업 번호: P38-02-a.

=== P38 대용량 파일 업로드와 파일 읽기 한도 설정 등록 (2026-12-12) ===
현재 작업 번호: P38 계획 등록.
완료한 내용: 최초 POST 본문 유실 수정, multipart 스트리밍, 파일 읽기 한도 설정·조회·복원 공개 API, 데스크톱 앱의 설정 화면을 후속 작업으로 등록했다.
변경 파일: AGENTS.md, 기능 표, API 계약 및 이 문서.
검증 결과: Windows 10/JRE 6u45의 tools/uicheck에서 5 MiB 파일 선택 상태는 정상으로 확인됐다. 일반 multipart 폼을 제출하니 루프백 서버가 Content-Type 없는 GET과 본문 0바이트를 받았다.
미해결 사항: P38 구현·검증. 파일 선택기의 파일당 기본 한도와 드롭 한 번의 합계 기본 한도는 각각 64 MiB가 계획의 출발점이다.
다음 작업 번호: P38-01.

=== P37 전체 Maven 회귀 검증 (2026-12-12) ===
현재 작업 번호: P37 완료.
완료한 내용: SwingWebPanel과 데스크톱 앱에서 운영체제 파일을 파일 입력란 및 웹페이지 드롭 영역에 놓는 경로를 구현하고 검증했다.
변경 파일: 이 문서.
검증 결과: 고정 제품 코드 1c69f526에서 JDK/JRE 6u45의 mvn -B -o verify 성공. 엔진 892, TLS 109, 브라우저 4,271, 비디오 53, 데스크톱 69건으로 합계 5,394건 통과, 실패·건너뜀 0건. 공식 Opus 벡터 두 세트와 데스크톱 실행 JAR smoke, 변경 파일 24개의 소스 규칙 검사를 통과했다. 실제 파일 드롭은 Windows 10의 JRE 6u45에서 검증했다.
미해결 사항: P37의 열린 항목 없음. 지원 조건은 API 계약 5.37에 있다.
다음 작업 번호: P37 완료.

=== P37-03 실제 Swing 및 데스크톱 파일 드롭 검증 (2026-12-12) ===
현재 작업 번호: P37-03 완료. P37 구현과 집중 검증 완료.
완료한 내용: 실제 AWT 드래그를 Swing 창과 데스크톱 탭의 파일 입력란 및 드롭 영역에서 시험했다. 기존 파일 선택·제출과 웹 드롭 사용법, 제약과 검증 절차를 문서화했다.
변경 파일: uicheck FileDrag·UiCheck·file-drop.html 및 도구 문서, 양쪽 README, 데스크톱 README, API 계약, 기능 표, 구조·편집·데스크톱 문서 및 계획.
검증 결과: Java 6의 Drop 필터 38건과 데스크톱 실행 JAR smoke 통과. 실제 Windows 창에서 AWT 보조 창의 파일을 두 대상으로 놓았다. 폼 제출 후 루프백 요청의 파일명과 바이트, 웹 드롭의 보호 모드 및 파일 내용을 확인했다. 캡처는 build/p37-ui에 있다.
미해결 사항: 전체 Maven 회귀 검증. 실제 드롭 시험 환경은 Windows 10의 JRE 6이다.
다음 작업 번호: P37 전체 회귀 결과 기록.

=== P37-02 웹페이지 드롭 영역 (2026-12-12) ===
현재 작업 번호: P37-02 완료.
완료한 내용: 드래그가 지나가는 동안 플랫폼의 파일 형식만 제공한다. 웹페이지가 dragover에서 복사를 수락하면 drop에서 files와 items.getAsFile()로 파일을 받는다. 이벤트 뒤, 마이크로태스크 전에 DataTransfer와 실시간 파일 목록 연결을 끊는다. 이벤트에서 얻은 File은 계속 사용할 수 있다.
변경 파일: PageFileDrop, ClipboardData, DataTransferItem, FileList, ClipboardBindings, NativeFileDropTest, AGENTS.md 및 이 문서.
검증 결과: JDK/JRE 6u45의 mvn -B -o -pl browser -am test -Dtest.filter=Drop으로 38건 통과, 실패·건너뜀 0건. 파일 데이터 보호와 바이트, 취소·분리된 입력란, iframe 및 탐색 경계, 읽기 한도, 기존 내부 링크·텍스트 드래그를 확인했다.
미해결 사항: 데스크톱 실제 창과 전체 검증.
다음 작업 번호: P37-03.

=== P37-01 파일 입력란 직접 드롭 (2026-12-12) ===
현재 작업 번호: P37-01 완료.
완료한 내용: AWT 복사 전송을 파일 입력란의 기존 선택·제출 경로에 연결했다. 드롭 파일은 로더 스레드에서 한 번에 최대 64 MiB를 읽으며, 문서가 바뀌었거나 입력란이 분리·비활성화되면 결과를 적용하지 않는다.
변경 파일: PageFileDrop, PageInput, PageFormHost, HtmlInputElement, NativeFileDropTest, AGENTS.md 및 이 문서.
검증 결과: JDK/JRE 6u45의 NativeFileDrop 시험 1건 및 헤드리스 재실행 1건 통과. 단일·다중 선택, 비활성 필드셋, 신뢰된 이벤트, 제출 전 요청 없음과 이후 multipart 파일명·바이트를 확인했다. Form 필터 184건 통과.
미해결 사항: 스크립트의 파일 드롭 영역, 프레임·탐색 경계, 실제 운영체제 드롭 검증.
다음 작업 번호: P37-02.

=== P37 운영체제 파일 드래그 앤 드롭 계획 (2026-12-12) ===
현재 작업 번호: P37-01 착수.
완료한 내용: 운영체제 파일을 파일 입력란과 웹페이지 드롭 영역에서 받는 작업을 P37에 등록했다. 기존 파일 선택·전송 경로와 AWT 네이티브 수신 및 DOM 파일 항목이 연결될 위치를 확인했다.
변경 파일: AGENTS.md, docs/progress/edit.md 및 이 문서.
검증 결과: 기존 Swing 경로의 파일 선택과 multipart 전송을 Java 6 시험 및 실제 데스크톱 창에서 확인했다. 기존 코드에는 운영체제 파일을 받는 DropTarget이 없다.
미해결 사항: P37의 구현·검증.
다음 작업 번호: P37-01.

=== P36-04 보안 설정 전체 검증 (2026-12-12) ===
현재 작업 번호: P36 완료.
완료한 내용: 공개 CSP 및 스크립트 실행 설정을 먼저 완료한 뒤 데스크톱 보안 탭을 구현했다. 공개 API의 Javadoc 생성과 실제 보안 탭에서 설정 저장·재시작·취소·기본값 복원을 확인했다.
변경 파일: AGENTS.md, 기능 표 및 이 문서.
검증 결과: 고정 코드 236060d7에서 JDK/JRE 6u45의 mvn -B -o verify 성공. 엔진 892, TLS 109, 브라우저 4,267, 비디오 53, 데스크톱 69건으로 합계 5,390건 통과, 실패·건너뜀 0건. 공식 Opus 벡터 두 세트와 데스크톱 실행 JAR smoke를 포함했다. 변경 파일 소스 규칙 위반 0건.
미해결 사항: P36의 열린 항목 없음.
다음 작업 번호: P36 완료.

=== P36-03 데스크톱 보안 설정 탭 (2026-12-12) ===
현재 작업 번호: P36-03 완료.
완료한 내용: 별도 보안 탭의 CSP·실행 모드·복수 허용 호스트 편집과 저장을 구현했다. 기존·새 탭과 팝업에 적용되며 이 탭의 기본값 복원과 입력 검증을 제공한다.
변경 파일: 데스크톱 Settings, SettingsStore, SettingsDialog, BrowserTab과 데스크톱 시험 및 사용 문서.
검증 결과: JDK/JRE 6u45의 데스크톱 집중 시험 69건, 실행 JAR smoke가 통과했다. uicheck로 실제 창에서 입력·저장·재시작·기본값 복원·취소를 확인했다.
미해결 사항: 전체 Maven 검증.
다음 작업 번호: P36-04.

=== P36-02 스크립트 실행 모드와 다중 허용 호스트 (2026-12-12) ===
현재 작업 번호: P36-02 완료.
완료한 내용: 기본·전면 차단·허용 목록 모드 및 불변 공개 설정을 추가했다. 최종 주소 또는 상속 오리진을 기준으로 검사하며 허용되지 않는 기존 런타임과 워커를 중단한다.
변경 파일: ScriptExecutionPolicy, SwingWebPanel, BrowserSession, NavigationRequest, PageRequestContext, PagePresentation, ParsingPageLoader, PageRuntime, ScriptExecutionPolicyTest, PopupWindowsTest 및 공개 문서.
검증 결과: JDK/JRE 6u45에서 mvn -B -o -pl browser -am test -Dtest.filter=ScriptExecutionPolicy로 4건 통과. JRE 6의 IDN 처리에서 ASCII 호스트 문법을 변환 뒤 검사하도록 한 뒤 Unicode·Punycode의 일치를 확인했다.
미해결 사항: 데스크톱 보안 탭과 실제 창·전체 Maven 검증.
다음 작업 번호: P36-03.

=== P36-01 공개 호스트 CSP (2026-12-12) ===
현재 작업 번호: P36-01 완료.
완료한 내용: CSP 설정·조회·복원·입력 검증과 탐색 단위 설정 확보를 구현했다. 서버·meta 정책에 교집합으로 적용하며 중첩 문서·팝업·103·워커에도 전달한다.
변경 파일: SwingWebPanel, BrowserSession, NavigationRequest, PageRequestContext, PagePresentation, ParsingPageLoader, PageRuntime, PageEarlyHints, FrameContext, FrameSet, ContentSecurityPolicy, HostCspSettingsTest, PopupWindowsTest 및 문서.
검증 결과: Java 6의 Csp 필터 46건과 HostCsp 필터 4건 통과. 지연 응답 시험에서 확인한 초기 정책 덮어쓰기를 수정한 뒤 재검증했다.
미해결 사항: P36-02 스크립트 모드와 허용 목록, 데스크톱 앱 보안 탭.
다음 작업 번호: P36-02-a.

=== P35-28-d 전체 검증과 P36 후속 개발 등록 (2026-12-12) ===
현재 작업 번호: P35-28 완료. 사용자 요청의 후속 P36을 개발 계획에 등록했다.
완료한 내용: 워커 CSP 구현 전체와 기존 브라우저·데스크톱 경로를 검증했다. 공개 CSP 설정·조회·복원, XSS 대응용 스크립트 차단과 다중 IP·도메인 허용 목록, 데스크톱 앱 보안 탭을 후속 계획에 넣었다.
변경 파일: AGENTS.md, 기능 표 및 이 문서.
검증 결과: 고정 코드 a24bcbab에서 JDK/JRE 6u45로 mvn -B -o verify 성공. 엔진 892, TLS 109, 브라우저 4,259, 비디오 53, 데스크톱 66건으로 합계 5,379건 통과, 실패·건너뜀 0건. 공식 Opus 벡터 두 세트와 데스크톱 실행 JAR smoke를 확인했다. 독립 TLS 서버에는 Zulu 25를 사용했다.
미해결 사항: P36 구현과 검증. 표준 호환성의 알려진 제약은 기능 표에 있다.
다음 작업 번호: P36-01.

=== P35-28-c2 워커 의존 스크립트의 위반 보고 (2026-12-12) ===
현재 작업 번호: P35-28-c 완료.
완료한 내용: importScripts와 정적·동적 모듈 요청의 위반을 워커에 전달한다. 동적 import의 예약 전에 원문 위치를 확보하며 시작에 실패한 워커도 위반을 보고한다.
변경 파일: ModuleFetchOptions, PageRuntime, WorkerScope, Expressions, WorkerCspReportingTest 및 문서.
검증 결과: JDK/JRE 6u45에서 mvn -B -o -pl browser -am test -Dtest.filter=Worker로 67건 통과, 건너뜀 0건. Java 파일 5개 소스 규칙 위반 0건.
미해결 사항: 고정 커밋의 전체 Maven 검증.
다음 작업 번호: P35-28-d.

=== P35-28-c1 워커 실행·연결 위반의 이벤트와 보고 (2026-12-12) ===
현재 작업 번호: P35-28-c1 완료.
완료한 내용: 문자열 실행 및 연결 위반을 워커 전역의 신뢰 이벤트로 전달하고, 워커 최종 응답 주소·상태와 호출 위치로 보고한다. CSP에 막힌 EventSource는 재연결하지 않는다.
변경 파일: WorkerSecurityViolations, WorkerScope, WorkerWebHost, ScriptText, PageRuntime, PageWebRequests와 워커 검증 2개 및 문서.
검증 결과: JDK/JRE 6u45에서 mvn -B -o -pl browser -am test -Dtest.filter=Csp로 42건 통과, 건너뜀 0건. 기존 문서·리소스 보고와 현대·이전 형식, 워커 종료 시 이벤트 취소를 확인했다.
미해결 사항: 일반 및 모듈 워커가 불러오는 스크립트에 워커 보고 리스너 연결.
다음 작업 번호: P35-28-c2.

=== P35-28-b2 워커 연결의 CSP (2026-12-12) ===
현재 작업 번호: P35-28-b 완료.
완료한 내용: Fetch·XHR·EventSource의 제출에 워커 CSP를 전달한다. HTTP 응답에 CSP가 없어도 생성 문서에서 상속하지 않으며 blob 워커는 생성자의 확보한 정책을 사용한다.
변경 파일: WebRequest, PageWebRequests, WorkerWebHost, WorkerCspTest 및 문서.
검증 결과: JDK/JRE 6u45에서 mvn -B -o -pl browser -am test -Dtest.filter=Worker로 워커 회귀 64건 통과, 건너뜀 0건. Java 파일 4개 소스 규칙 위반 0건.
미해결 사항: 워커 전역의 위반 이벤트 및 보고 연결.
다음 작업 번호: P35-28-c1.

=== P35-28-b1 워커 문자열 컴파일 정책 (2026-12-12) ===
현재 작업 번호: P35-28-b1 완료.
완료한 내용: 워커 렐름의 eval과 Function 계열은 진입 응답 또는 blob 상속 CSP로 문자열을 검사한다. 문자열 타이머는 등록 전에 변환하고 거부 시 0을 반환한다.
변경 파일: WorkerScope, WorkerTimers, WorkerCspTest 및 계획·진행 문서.
검증 결과: JDK/JRE 6u45에서 mvn -B -o verify -Dtest.filter=WorkerCspTest로 통합 시험 1건 통과. Java 파일 3개 소스 규칙 위반 0건.
미해결 사항: 연결 요청 및 위반 이벤트·보고.
다음 작업 번호: P35-28-b2.

=== Maven 0.3.0 버전 변경 (2026-12-12) ===
현재 작업 번호: Maven 0.3.0 버전 갱신 완료.
완료한 내용: 루트 및 하위 모듈 6개의 Maven 버전을 0.3.0으로 맞췄다. 기본 User-Agent는 swingwebpanel/0.3이며, JSR 223 엔진 버전은 엔진의 Maven 리소스에서 가져온다. 증분 빌드에서도 JAR를 다시 만들어 갱신된 매니페스트를 기록한다.
변경 파일: POM 7개, 엔진 버전 리소스, JsScriptEngineFactory, EngineJarTest, 두 README의 본문, API 계약과 구조 문서 및 이 문서.
검증 결과: mvn -B -o verify -Dtest.filter=Jar로 전체 모듈 빌드, JDK/JRE 6u45의 JAR 회귀 11건 및 데스크톱 실행 JAR smoke 성공. JAR 8개의 Implementation-Version, 컴포넌트 User-Agent, JSR 223 엔진 버전, 데스크톱 정보 대화 상자 값을 확인했다. HTTP·navigator·공개 API 회귀 3건 및 Java 소스 규칙 검사 통과.
미해결 사항: 두 README의 Maven XML 예제는 0.2.0을 유지했다. Maven Central 배포 완료 후 갱신한다.
다음 작업 번호: 기존 개발 계획 재개 시 P35-28-b.

=== P35-27-d 모듈 요청 전체 검증 및 작업 중지 지점 (2026-12-12) ===
현재 작업 번호: P35-27 전체 및 P35-28-a 완료. 사용자 요청에 따른 목표 일시 중지 지점.
완료한 내용: P35-27 구현을 포함한 고정 커밋 2006f296에서 전체 Maven 검증을 끝냈다. P35-28-a는 별도 커밋 969c90ae에 워커 집중 및 회귀 검증과 함께 기록했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: JDK/JRE 6u45에서 mvn -B -o verify 성공. 엔진 892, TLS 109, 브라우저 4,253, 비디오 53, 데스크톱 66건으로 합계 5,373건 통과, 실패·건너뜀 0건. 기본 Swing 다운로드 팝업과 두 공식 Opus 벡터 세트의 시험 12건이 포함됐다. TLS 시험 서버에는 Zulu 25를 사용했다.
미해결 사항: 워커의 문자열 실행과 연결 요청은 P35-28-b, 워커 문맥의 위반 이벤트 및 보고는 P35-28-c에서 추적한다.
다음 작업 번호: 재개 시 P35-28-b.

=== P35-28-a 일반 워커 진입 및 importScripts의 CSP (2026-12-12) ===
현재 작업 번호: P35-28-a 완료.
완료한 내용: 일반 워커 진입에 생성자의 제출 시점 worker-src를 적용한다. HTTP 워커의 importScripts는 워커 자체 응답 정책을 따르며 blob 워커는 생성자 정책을 상속한다.
변경 파일: PageRuntime, ScriptSource, WorkerScope, ContentSecurityPolicy, CrossOriginPolicy, HttpFetcher, RequestPurpose, WorkerErrorTest 및 문서.
검증 결과: JDK/JRE 6u45의 Maven 워커 집중 62건 및 CSP·스크립트·워커·워크릿·조기 요청 회귀 199건 통과. Java 파일 8개 소스 규칙 위반 0건, git diff --check 통과.
미해결 사항: 워커의 문자열 실행·연결 요청 및 위반 전달.
다음 작업 번호: P35-28-b. 사용자 요청에 따라 목표를 재개할 때 이 항목에 착수한다.

=== P35-27-c3 워커 모듈과 독립 응답 정책 (2026-12-12) ===
현재 작업 번호: P35-27-c 전체 완료. P35-27-d 전체 검증 대기.
완료한 내용: 모듈 워커 진입에 생성자의 확보한 CSP를 사용하고, 정적·동적 의존 요청에는 워커 응답의 CSP와 Referrer-Policy를 사용한다. 생성 문서의 위반 통지에 워커 내부 정책을 섞지 않는다.
변경 파일: PageRuntime, ModuleFetchOptions, ModuleScriptSource, ScriptText, WorkerApi, WorkerScope, WorkerErrorTest 및 문서.
검증 결과: JDK/JRE 6u45의 Maven 워커 집중 61건, 브라우저 스크립트·CSP·워커·워크릿 회귀 198건과 엔진 전체 892건 통과. Java 파일 7개 규칙 위반 0건.
미해결 사항: P35-27 전체 Maven 검증. 일반 워커의 진입·importScripts·문자열·연결 요청 및 위반 전달은 P35-28에서 추적한다.
다음 작업 번호: P35-27-d와 독립 구현 P35-28-a.

=== P35-27-c2 일반 스크립트와 콜백의 동적 import (2026-12-12) ===
현재 작업 번호: P35-27-c2 완료.
완료한 내용: 별도 원문 키로 진단 이름이 같은 스크립트의 자격 증명·nonce·참조 정책을 구분한다. 인라인 일반 스크립트의 타이머·이벤트, 리디렉션된 외부 스크립트의 상대 import를 검증했다.
변경 파일: ScriptLoads, ScriptSource, ModuleFetchOptions, PageScripts, PageRuntime, ModuleScriptHttpTest 및 문서.
검증 결과: JDK/JRE 6u45의 Maven 모듈 집중 21건과 스크립트·CSP·선행 회귀 109건 통과. Java 파일 6개 규칙 위반 0건.
미해결 사항: 워커의 진입 및 모듈 의존 요청의 독립 정책.
다음 작업 번호: P35-27-c3.

=== P35-27-c1 모듈의 import() 호출과 CSP (2026-12-12) ===
현재 작업 번호: P35-27-c1 완료.
완료한 내용: 동적 가져오기 호출의 CSP를 프라미스 작업 전 확보한다. 모듈의 콜백이 선언의 자격 증명과 참조 정책을 사용하며 뒤에 설치한 meta는 그 이후 호출을 제한한다.
변경 파일: ModuleLoader, ModuleRecord, Interpreter, ModuleFetchOptions, PageScripts, ModuleScriptHttpTest 및 문서.
검증 결과: JDK/JRE 6u45의 Maven 모듈 집중 엔진 35건·브라우저 39건, 엔진 전체 직접 실행 892건 및 브라우저 CSP·선행·스크립트 회귀 88건 통과. Java 파일 6개 규칙 위반 0건.
미해결 사항: 일반 스크립트 호출자의 준비 옵션과 워커의 모듈 요청 정책.
다음 작업 번호: P35-27-c2.

=== P35-27-b2-b 모듈 의존 요청의 직접 참조와 정책 (2026-12-12) ===
현재 작업 번호: P35-27-b 완료.
완료한 내용: 정적 의존 요청에 직접 가져오는 모듈 키를 전달한다. 최초 요소의 referrerpolicy를 기록하고, 모듈의 최종 응답 주소와 유효 참조 정책으로 바로 다음 의존 요청을 구성한다.
변경 파일: ModuleLoader, ModuleRecord, ModuleScriptSource, ModuleFetchOptions, ScriptText, ScriptLoads, PageRuntime, PageScripts, ModuleScriptHttpTest 및 문서.
검증 결과: JDK/JRE 6u45에서 Maven 모듈 집중 엔진 35건과 브라우저 38건, JRE 직접 엔진 전체 892건과 브라우저 CSP·선행·스크립트 회귀 87건 통과. Java 파일 9개 규칙 위반 0건.
미해결 사항: 동적 import의 참조·활성 정책, 일반 스크립트와 워커의 해당 요청.
다음 작업 번호: P35-27-c1.

=== P35-26-d meta CSP 전체 검증 (2026-12-12) ===
현재 작업 번호: P35-26 전체 완료.
완료한 내용: P35-26 구현 전체를 포함한 고정 커밋에서 모든 모듈을 빌드·시험했다. 그래픽 환경의 기본 팝업과 공식 Opus 벡터도 포함했다.
변경 파일: AGENTS.md 및 이 문서.
검증 결과: 고정 391ce386에서 JDK/JRE 6u45의 `mvn -B -o verify` 성공. 엔진 892, TLS 109, 브라우저 4,245, 비디오 53, 데스크톱 66건으로 합계 5,365건 통과, 실패·건너뜀 0건. Zulu 25는 TLS 검증 서버에 사용했다.
미해결 사항: 모듈의 직접 참조 및 동적 import 메타데이터(P35-27).
다음 작업 번호: P35-27-b2-b.

=== P35-27-b2-a HTTP 리디렉션의 참조 정책 (2026-12-12) ===
현재 작업 번호: P35-27-b2-a 완료.
완료한 내용: HTTP 요청마다 참조 정책을 선택하고 각 구간에서 보낼 Referer를 계산한다. 응답 정책 변경, 교차 오리진에서 원문 주소 축소 및 Vary 캐시를 선행 요청으로 검증했다.
변경 파일: ReferrerPolicy, ResourceRequest, HttpFetcher, HttpCache, LinkAttributeValues, PageLinkPreloads, PageWebRequests, HttpLinkPreloadTest, HttpCacheTest 및 문서.
검증 결과: JDK/JRE 6u45의 Maven 참조 집중 4건, HTTP·CORS·선행·103·캐시 회귀 120건 통과. Java 파일 9개 규칙 위반 0건.
미해결 사항: 정적 모듈 의존 요청에 직접 참조한 모듈의 URL과 응답 정책을 연결해야 한다.
다음 작업 번호: P35-27-b2-b.

=== P35-27-b1 정적 모듈 의존 요청의 준비 정책 (2026-12-12) ===
현재 작업 번호: P35-27-b1 완료. P35-26-d 전체 검증 실행 중.
완료한 내용: 정적 의존 요청은 그래프 준비 때의 정책·nonce·파서 삽입·자격 증명으로 가져온다. 외부·인라인 진입과 중첩 JSON 모듈 및 meta 이후에 연결한 앞선 그래프를 확인했다.
변경 파일: PageScripts, ModuleScriptHttpTest 및 문서.
검증 결과: JDK/JRE 6u45의 Maven 모듈 집중 18건, 스크립트·CSP·선행·103 회귀 82건 통과. Java 파일 2개 규칙 위반 0건.
미해결 사항: 의존 요청의 직접 참조 파일과 최종 응답 Referrer-Policy, 동적 import와 워커 검증.
다음 작업 번호: P35-27-b2.

=== P35-27-a 문서 모듈의 처음 가져오기 설정 (2026-12-12) ===
현재 작업 번호: P35-27-a 완료. P35-26-d 전체 검증 실행 중.
완료한 내용: 외부·인라인 모듈을 준비할 때 자격 증명, nonce, 파서 삽입 및 정책을 보관한다. 외부 진입은 명시적 설정으로 가져오고 지연 실행은 수정 전 자격 증명을 사용한다.
변경 파일: ModuleFetchOptions, ModuleScriptSource, ScriptLoads, PageScripts, PageRuntime, ModuleScriptHttpTest 및 문서.
검증 결과: JDK/JRE 6u45에서 Maven 모듈 집중 17건, 스크립트·CSP·무결성·선행 요청·103 회귀 81건 통과. Java 파일 6개 규칙 위반 0건. 첫 시험은 루프백 서버를 시작한 뒤 포트를 읽도록 수정했다.
미해결 사항: 정적 의존 요청에 참조 모듈의 설정과 응답 정책을 전달하고 동적 import에도 연결해야 한다.
다음 작업 번호: P35-27-b1.

=== P35-26-c3 로컬 프레임·창·blob 탐색의 meta CSP (2026-12-12) ===
현재 작업 번호: P35-26-c3 완료. P35-26 전체 검증 대기.
완료한 내용: 프레임 탐색과 object에 확보한 출발 정책을 넘긴다. popup blank 및 blob 문서와 이력 원문 재파싱의 정책을 검증했다. HTTP로 탐색한 새 문서는 자체 응답 정책을 사용한다.
변경 파일: NavigationRequest, NetworkPageLoader, FrameContext, PageResources, BrowserSession, BlobResourceLoader, BlobUrlStore, MetaCspIntegrationTest, PopupWindowsTest, BlobUrlStoreTest 및 문서.
검증 결과: JDK/JRE 6u45의 최종 meta·blob 집중 14건, 프레임·팝업·보고·이력 회귀 124건 통과. 헤드리스 기본 팝업 표시 시험 한 건은 GUI를 쓰는 전체 단계에서 확인한다. Java 파일 10개 규칙 위반 0건.
미해결 사항: 고정 커밋의 전체 Maven 검증과 ES-HOST-MOD의 모듈 의존 요청 메타데이터. 초기에 빠진 FrameUrls 가져오기를 수정하고, 다른 패널의 blob은 허용한 정확한 탐색 항목만 받도록 로더를 연결한 뒤 통과했다.
다음 작업 번호: P35-26-d, 이후 P35-27-a.

=== P35-26-c2-c3-b 글꼴·오디오·동적 링크의 요청 정책 (2026-12-12) ===
현재 작업 번호: P35-26-c2-c3-b 및 표시 리소스 하위 단계 P35-26-c2-c 완료.
완료한 내용: 글꼴 면별 선택과 오디오 요청이 meta 추가 전의 진행 상태를 보존한다. 이후 같은 URL 선택은 활성 정책을 적용한다. 동적으로 연결한 stylesheet·preload와 새 prefetch를 검증했다.
변경 파일: PageResources, PagePresentation, PageLinkPreloads, PageLinkPrefetches, ParsingPageLoader, WebFontSet, MetaCspIntegrationTest, WebFontIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45의 최종 meta 집중 9건, 글꼴·오디오·조기 요청·무결성·캐시 회귀 93건 통과. Java 파일 8개 규칙 위반 0건. 고정 cf471ac7 전체 Maven 검증 5,358건 통과, 건너뜀 0건.
미해결 사항: 프레임 요청의 제출 정책과 로컬 탐색 상속, 히스토리 원문 재파싱. 글꼴 시험의 첫 실행은 대기 시간이 초과되어 실제 글자 배치와 서버 응답 게이트를 기준으로 고친 뒤 통과했다.
다음 작업 번호: P35-26-c3.

=== P35-26-c2-c3-a 인라인 CSS 원문과 CSP (2026-12-12) ===
현재 작업 번호: P35-26-c2-c3-a 완료.
완료한 내용: Document가 스타일 원문의 시점별 판정을 보관한다. HTML 스타일 요소·속성과 SVG에 먼저 적용한 원문을 유지하고, 편집한 원문에 현재 정책을 적용한다. CSSOM과 인라인 시트의 import도 확인했다.
변경 파일: Document, PagePresentation, MetaCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 CSP 통합 24건, CSS·DOM·Swing·보고 회귀 388건 통과. Java 파일 3개 규칙 위반 0건.
미해결 사항: 미디어·글꼴·선행 작업의 요청 시작 정책, 로컬 탐색 상속. 고정 cf471ac7의 전체 Maven 검증 진행 중.
다음 작업 번호: P35-26-c2-c3-b.

=== P35-26-c2-c2 이미지·object 선택과 CSP (2026-12-12) ===
현재 작업 번호: P35-26-c2-c2 완료.
완료한 내용: 요소가 선택한 이미지와 object 응답의 정책을 보존한다. 표시·상태 이벤트·캔버스에서 같은 요청을 사용하고 주소 또는 유형을 변경할 때에는 현재 정책을 적용한다.
변경 파일: PageResources, PagePresentation, PageRuntime, ParsingPageLoader, FrameSet, ImageLoads, ImageLookup, ImageReplacedResolver, CanvasHostImpl 및 호스트 인터페이스, MetaCspIntegrationTest와 문서.
검증 결과: JDK/JRE 6u45에서 meta 집중 6건, 이미지·object·프레임 삽입·Canvas 2D·그리기 회귀 153건 통과. Java 파일 14개 규칙 위반 0건.
미해결 사항: 인라인 CSS 원문·미디어 및 기타 표시 리소스의 정책 적용 시점과 로컬 탐색 상속. 고정 cf471ac7의 전체 Maven 검증 진행 중.
다음 작업 번호: P35-26-c2-c3-a.

=== P35-26-c2-c1 스타일시트와 목적별 선행 링크 CSP (2026-12-12) ===
현재 작업 번호: P35-26-c2-c1 완료.
완료한 내용: 외부 시트와 import가 소유자 선언의 정책을 유지한다. 이미지·글꼴 선행 링크의 요청과 결과는 각 선언에 적용한 정책을 따르며 새 정책에 막힌 링크는 서버에 연결하지 않는다.
변경 파일: PagePresentation, PageResources, PageLinkPreloads, MetaCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 meta 통합 5건과 스타일·글꼴·HTTP Link·103·무결성·선행 캐시 회귀 63건 통과. Java 파일 4개 규칙 위반 0건.
미해결 사항: 이미지와 object 요소가 렌더링·상태 조회에서 선택한 요청을 공유하는 처리, 인라인 CSS 및 기타 표시 리소스, 로컬 탐색 상속.
다음 작업 번호: P35-26-c2-c2.

=== P35-26-c2-b 스크립트·모듈 제출 시 정책 (2026-12-12) ===
현재 작업 번호: P35-26-c2-b 완료.
완료한 내용: 외부 스크립트와 모듈 진입점의 요청 제출 정책을 보관한다. 모듈 공유와 선행 응답에서 새 정책의 차단을 우회하지 않는다.
변경 파일: PageRuntime, ScriptLoads, ScriptSource, MetaCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45의 meta 집중 4건, HTTP 103·선행 요청·모듈·스크립트 회귀 52건 통과. Java 파일 4개 규칙 위반 0건. P35-25 최종 고정 f52154bf 전체 Maven 검증 5,348건 통과, 건너뜀 0건.
미해결 사항: 스타일시트·이미지 및 기타 표시 리소스의 제출 정책, 로컬 탐색 상속.
다음 작업 번호: P35-26-c2-c1.

=== P35-26-c2-a Fetch/XHR의 시작 시점 CSP (2026-12-12) ===
현재 작업 번호: P35-26-c2-a 완료.
완료한 내용: Fetch/XHR·스트림·트랙 요청을 시작한 스레드에서 정책을 캡처한다. meta 이전 요청은 진행되고 이후 요청은 저장 응답이 있어도 정책으로 차단된다.
변경 파일: PageWebRequests, PagePresentation, PageResources, PageRuntime, PageScripts, NetworkPageLoader, MetaCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 meta 집중 3건과 Fetch·XHR·CORS·트랙·보고 43건 통과. Java 파일 7개 규칙 위반 0건.
미해결 사항: 외부 스크립트, 파서가 수집한 스타일·이미지 리소스 및 로컬 탐색 상속.
다음 작업 번호: P35-26-c2-b.

=== P35-26-c1 현재 정책을 쓰는 스크립트·CSSOM (2026-12-12) ===
현재 작업 번호: P35-26-c1 완료.
완료한 내용: 인라인 스크립트·이벤트·JavaScript 및 CSSOM 문자열 호출에 활성 meta CSP를 적용한다. 파서와 동적 삽입, 제거 및 위반 이벤트를 검증했다.
변경 파일: PageScripts, DomBridge, MetaCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45의 최종 meta·인라인·보고·CSSOM·스크립트 회귀 38건 통과. Java 파일 3개 규칙 위반 0건. 첫 통합 실행에서 시험 기대값의 정렬 순서를 교정했다.
미해결 사항: 하위 리소스의 제출 정책과 로컬 탐색 상속. 고정 f52154bf 전체 Maven 검증 진행 중.
다음 작업 번호: P35-26-c2-a.

=== P35-26-b head 삽입에 따른 meta CSP 설치 (2026-12-12) ===
현재 작업 번호: P35-26-b 완료.
완료한 내용: DOM의 연결된 HTML head에서 meta를 삽입하면 관찰자에 통지하기 전에 정책을 추가한다. XHTML·비활성 문서·조각 삽입 및 설치한 정책의 수명을 검증했다.
변경 파일: Document, MetaContentSecurityPolicyTest 및 문서.
검증 결과: JDK/JRE 6u45에서 meta 집중 3건과 HTML·XHTML 파서 회귀 32건 통과. Java 파일 2개 규칙 위반 0건.
미해결 사항: 인라인·문자열 및 리소스 소비와 하위 탐색이 새 문서 정책을 사용하도록 연결한다.
다음 작업 번호: P35-26-c1.

=== P35-26-a meta CSP 정책 해석 (2026-12-12) ===
현재 작업 번호: P35-26-a 완료.
완료한 내용: meta 원문을 강제 정책 하나로 해석해 기존 정책 컨테이너를 변경하지 않고 추가한다. 금지 지시어를 제외하고 문서 오리진과 응답의 이름 있는 보고 목적지를 사용할 수 있다.
변경 파일: ContentSecurityPolicy, ContentSecurityPolicyTest 및 문서.
검증 결과: JDK/JRE 6u45의 CSP 단위 15건 통과. Java 파일 2개 규칙 위반 0건. P35-25 최종 고정 f52154bf 전체 Maven 검증 진행 중.
미해결 사항: head에 삽입한 meta를 문서 정책에 설치하고 실행·스타일·탐색에서 최신 정책을 읽도록 연결한다.
다음 작업 번호: P35-26-b.

=== P35-25-c4-c2 프레임·object 응답 CSP 보고 (2026-12-12) ===
현재 작업 번호: P35-25 완료.
완료한 내용: 프레임과 object의 frame-ancestors 위반을 최종 응답의 보고 목적지에 보낸다. 보고 전용 응답, 선택 취소된 문서, object 대체 표시 및 반복 레이아웃의 중복 방지를 검증했다.
변경 파일: PageView, NetworkPageLoader, FrameSet, CspReportingIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 실제 HTTP 보고 3건과 프레임·인라인·전송 29건 통과. Java 파일 4개 규칙 위반 0건. 선행 고정 b9f4729f의 전체 Maven 검증 5,341건 통과, 건너뜀 0건.
미해결 사항: P35의 나머지 기능 표 작업. 바로 이어서 HTML head의 meta 정책을 적용한다.
다음 작업 번호: P35-26-a.

=== P35-25-c4-c1 문서 CSP 위반의 네트워크 보고 (2026-12-12) ===
현재 작업 번호: P35-25-c4-c1 완료.
완료한 내용: DOM과 네트워크 보고가 정제한 위반 자료를 공유한다. 스크립트 비활성 문서의 스타일과 하위 리소스도 보고하고 일반 탐색과 clean·dispose에서 수명을 분리했다.
변경 파일: SecurityPolicyViolationEvent, PageSecurityViolations, HostEnvironment, PageRuntime, PageView, PagePresentation, ParsingPageLoader, NetworkPageLoader, CspReportingIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45의 보고 통합 2건, 인라인·수명·보고 전송 회귀 25건 통과. Java 파일 9개 규칙 위반 0건.
미해결 사항: 중첩 프레임 및 object의 응답 자체에서 생긴 frame-ancestors 위반의 전송. 고정 b9f4729f 전체 Maven 검증 진행 중.
다음 작업 번호: P35-25-c4-c2.

=== P35-25-c4-b CSP 보고 JSON과 전송 (2026-12-12) ===
현재 작업 번호: P35-25-c4-b 완료.
완료한 내용: 이전 보고와 Reporting API용 JSON의 비동기 POST 전송, 같은 오리진 자격 증명, CORS 사전 요청 및 410 제거, 이전 보고의 리디렉션 차단과 수명 취소를 구현했다.
변경 파일: CspReportSender, RequestPurpose, HttpFetcher, OriginPolicy, ContentSecurityPolicy, CspReportSenderTest 및 문서.
검증 결과: JDK/JRE 6u45에서 최종 보고 전송·HTTP·CORS 시험 36건 통과. Java 파일 6개 규칙 위반 0건. 고정 b9f4729f 전체 Maven 검증 진행 중.
미해결 사항: 페이지와 프레임·object 응답의 실제 위반을 전송기에 연결한다.
다음 작업 번호: P35-25-c4-c.

=== P35-25-c4-a CSP 보고 목적지 파싱 (2026-12-12) ===
현재 작업 번호: P35-25-c4-a 완료.
완료한 내용: report-uri 상대 주소 및 중복을 해석하고 report-to와 최종 응답의 Reporting-Endpoints 구조화 사전을 연결했다. 보고 그룹 우선순위와 신뢰할 수 있는 목적지를 검사한다.
변경 파일: CspReportingEndpoints, ContentSecurityPolicy, FrameEmbeddingPolicy, NetworkPageLoader, ContentSecurityPolicyTest 및 문서.
검증 결과: JDK/JRE 6u45에서 CSP 집중 13건, 최종 CSP·프레임 단위 집중 18건 통과. Java 파일 5개 규칙 위반 0건.
미해결 사항: 보고 페이로드와 비동기 전송 및 페이지·프레임·object 위반 연결.
다음 작업 번호: P35-25-c4-b.

=== P35-25-c3-c 응답 frame-ancestors의 위반 판정 (2026-12-12) ===
현재 작업 번호: P35-25-c3 완료.
완료한 내용: 최종 응답의 frame-ancestors 위반을 정책별 한 건으로 판정하고 응답 보고 리스너에 전달할 수 있게 했다. 보고 전용 위반과 상위·이전 문서의 문맥을 분리한다.
변경 파일: ContentSecurityPolicy, FrameEmbeddingPolicy, FrameEmbeddingPolicyTest, FrameEmbeddingIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 프레임 삽입 정책 집중 8건 통과. Java 파일 4개 규칙 위반 0건.
미해결 사항: 응답 보고 리스너 및 DOM 위반의 실제 네트워크 보고. 보고 주소 파싱과 HTTP 전송부터 진행한다.
다음 작업 번호: P35-25-c4-a.

=== P35-25-c3-b 페이지 요청 위반의 신뢰 이벤트 (2026-12-12) ===
현재 작업 번호: P35-25-c3-b 완료.
완료한 내용: 문서의 하위 리소스·Fetch·스크립트 및 frame-src 요청의 위반을 문서 작업 큐와 연결했다. 교차 오리진 차단 주소는 오리진까지만 제공한다.
변경 파일: PageSecurityViolations, PageScripts, ResourceRequest, PageResources, PagePresentation, PageWebRequests, PageRuntime, NetworkPageLoader, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 CSP 집중 17건과 프레임·리소스·선행 요청 38건 통과. Java 파일 9개 규칙 위반 0건.
미해결 사항: frame-ancestors 응답의 위반 자료와 네트워크 보고. 스크립트 런타임을 생성하지 않은 문서의 네트워크 보고는 보고 전송 단계에서 다룬다.
다음 작업 번호: P35-25-c3-c.

=== P35-25-c3-a HTTP 요청과 재사용 응답의 위반 판정 (2026-12-12) ===
현재 작업 번호: P35-25-c3-a 완료.
완료한 내용: 리소스 요청별 CSP 위반을 초기 주소·리디렉션·캐시 검사에서 전달하며 동일 시도의 중복을 방지한다. 재사용 응답의 중간 이동 주소도 검사한다.
변경 파일: ContentSecurityPolicy, ResourceRequest, ResourceFetcher, HttpFetcher, ContentSecurityPolicyTest 및 문서.
검증 결과: JDK/JRE 6u45에서 CSP 12건과 HTTP·캐시·리소스 50건 통과. Java 파일 5개 규칙 위반 0건.
미해결 사항: 페이지와 프레임의 요청이 위반 이벤트를 받도록 연결하고 교차 오리진 주소를 정제한다.
다음 작업 번호: P35-25-c3-b.

=== P35-25-c2-c 스타일 정책 위반 이벤트 (2026-12-12) ===
현재 작업 번호: P35-25-c2 완료.
완료한 내용: 스타일 요소와 속성, CSSOM 문자열 정책 위반을 문서 큐에 전달한다. CSS와 SVG의 반복 그리기가 같은 판정을 재사용하고 속성 변경은 다시 검사한다.
변경 파일: Document, Element, DocumentStyleSheets, DomBridge, PageScripts, PageSecurityViolations, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 CSP 집중 15건 및 순차 Style 회귀 169건 통과. Java 파일 7개 규칙 위반 0건. 선행 고정 3e47a247 전체 Maven 검증 5,329건 통과, 건너뜀 0건.
미해결 사항: 하위 리소스·중첩 탐색의 위반 및 네트워크 보고. Style 회귀 중 느린 스타일시트 시작 대기가 두 차례 시간 초과했고, 해당 단독 재실행 및 순차 Style 회귀에서 통과했다.
다음 작업 번호: P35-25-c3-a.

=== P35-25-c2-b 스크립트 CSP 위반 이벤트 (2026-12-12) ===
현재 작업 번호: P35-25-c2-b 완료.
완료한 내용: 인라인 스크립트, 이벤트 속성과 JavaScript 문자열 위반의 신뢰 이벤트를 문서 작업 큐로 보낸다. 보고 전용, 연결 대상, 마이크로태스크 순서 및 srcdoc 상속을 확인했다.
변경 파일: PageSecurityViolations, PageScripts, HostEnvironment, PageRuntime, ParsingPageLoader, Expressions, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 인라인 CSP 최종 14건 및 독립 엔진 892건 통과. Java 파일 7개 규칙 위반 0건.
미해결 사항: 스타일 문자열과 리소스·탐색 위반 이벤트 및 네트워크 보고. 고정 3e47a247 전체 Maven 검증 진행 중.
다음 작업 번호: P35-25-c2-c.

=== P35-25-c2-a 강제·보고 전용 정책 표현 (2026-12-12) ===
현재 작업 번호: P35-25-c2-a 완료.
완료한 내용: 최종 응답의 강제·보고 전용 헤더에서 원문과 처분을 보관한다. 인라인·문자열 검사는 위반을 정책별로 제공하고 report-sample을 적용한다.
변경 파일: ContentSecurityPolicy, NetworkPageLoader, ContentSecurityPolicyTest 및 문서.
검증 결과: JDK/JRE 6u45에서 CSP 단위 10건과 프레임·인라인 CSP 회귀 19건 통과. Java 파일 3개 규칙 위반 0건.
미해결 사항: 실제 정책 위반 결과의 문서 큐 전달과 네트워크 보고. 고정 3e47a247 전체 Maven 검증 진행 중.
다음 작업 번호: P35-25-c2-b.

=== P35-25-c1 정책 위반 DOM 이벤트 인터페이스 (2026-12-12) ===
현재 작업 번호: P35-25-c1 완료.
완료한 내용: SecurityPolicyViolationEvent 생성자, 초기화 사전, 읽기 전용 필드와 securitypolicyviolation 이벤트 핸들러를 등록했다.
변경 파일: SecurityPolicyViolationEvent, DomInterfaces, EventHandlers, UiEventBindingTest 및 문서.
검증 결과: JDK/JRE 6u45에서 집중 이벤트 시험 6건, 워커 오류와 History API 회귀 15건 통과. Java 파일 4개 규칙 위반 0건.
미해결 사항: 실제 위반과 이벤트 연결, 보고 전용 응답 정책과 네트워크 보고. 고정 3e47a247 전체 Maven 검증 진행 중.
다음 작업 번호: P35-25-c2-a.

=== P35-25-b2 CSSOM 문자열 파싱 정책 (2026-12-12) ===
현재 작업 번호: P35-25-b 완료.
완료한 내용: CSSOM 규칙, 선언 블록, 선택자 문자열에 style-src 또는 default-src의 unsafe-eval을 적용한다. 개별 프로퍼티 편집은 계속 허용한다.
변경 파일: ContentSecurityPolicy, DomBridge, CssomInterfaces, CssomBindings, StyleObject, ElementExtras, PageScripts, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 인라인 CSP 12건, Cssom 필터 집중 57건 통과(새 시험 1건 중복). Java 파일 8개 규칙 위반 0건.
미해결 사항: report-only 및 위반 이벤트·보고 경로. 기준 CSP3 초안에서 오류 방식이 미정이므로 CSSOM의 동기 차단에 SecurityError, replace에는 프라미스 거부를 사용한다.
다음 작업 번호: P35-25-c1.

=== P35-25-b1 페이지 JavaScript 문자열 컴파일 정책 (2026-12-12) ===
현재 작업 번호: P35-25-b1 완료.
완료한 내용: 직접·간접 eval과 Function 계열 생성자에 realm의 문서 정책을 적용하고, 차단된 문자열 타이머는 예약 없이 0을 반환한다.
변경 파일: JsRealm, Interpreter, ContentSecurityPolicy, PageScripts, Timers, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 집중 Maven 시험 11건과 독립 엔진 시험 892건 통과. Java 소스 6개 규칙 위반 0건. 선행 고정 커밋 d18e1740에서 전체 Maven verify 5,323건이 통과하고 건너뜀 0건이었다(원본 Opus 벡터 포함).
미해결 사항: CSSOM 문자열 정책과 CSP 보고. 워커 응답 정책은 별도 범위다.
다음 작업 번호: P35-25-b2.

=== P35-25-a3 blob 문서 탐색의 CSP 상속 (2026-12-12) ===
현재 작업 번호: P35-25-a 완료.
완료한 내용: blob 문서 원문을 설치할 때 탐색을 시작한 문서의 정책을 사용한다. 생성자와 시작자가 같은 오리진의 다른 문서인 최상위 탐색 및 프레임·object를 연결했다.
변경 파일: NavigationRequest, BrowserSession, NetworkPageLoader, FrameContext, FrameNavigator, PageRuntime, PageResources, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45의 blob 집중 16건 통과. 정책 시작 문서 구분, URL 해제, Java 호스트 탐색, 이미지·문서 및 오리진 회귀를 확인했다.
미해결 사항: 문자열 컴파일과 CSSOM 정책 및 위반 보고. 고정 d18e1740 전체 검증 진행 중.
다음 작업 번호: P35-25-b1.

=== P35-25-a2 팝업의 최초 문서에 CSP 상속 (2026-12-12) ===
현재 작업 번호: P35-25-a2 완료.
완료한 내용: 창 열기 요청에서 생성 문서의 정책을 보관하여 팝업의 최초 about:blank에 전달한다. 팝업을 HTTP 문서로 탐색하면 최종 응답이 정책을 정한다.
변경 파일: OpenRequest, BrowserSession, PopupWindowsTest 및 문서.
검증 결과: JDK/JRE 6u45에서 기존 팝업 9건 통과, 디스플레이가 필요한 1건은 headless 실행에서 건너뜀. 새 CSP 사례는 문서 확정 후 실제 클릭하는 시험으로 수정해 집중 재실행에서 통과했다. Java 파일 3개 규칙 위반 0건.
미해결 사항: blob: 탐색에서 시작 문서 정책을 전달한다. 고정 d18e1740 전체 검증 진행 중.
다음 작업 번호: P35-25-a3.

=== P35-25-a1 로컬 프레임 문서의 CSP 상속 (2026-12-12) ===
현재 작업 번호: P35-25-a1 완료.
완료한 내용: srcdoc는 컨테이너, 빈 문서는 시작 문서의 강제 CSP를 받아 파싱한다. 기존 문서 오리진 처리와 CSP의 시작 문서 조회를 이어 사용한다.
변경 파일: FrameContext, PageSnapshot, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45의 인라인 CSP·프레임 창·샌드박스 집중 28건 통과. srcdoc의 실제 스타일 화소와 빈 프레임의 document.write를 확인했다. Java 파일 3개 규칙 위반 0건.
미해결 사항: 팝업의 최초 문서, blob 탐색 및 나머지 CSP 기능. 고정 d18e1740 전체 Maven 회귀 진행 중.
다음 작업 번호: P35-25-a2.

=== P35-24-c3 SVG 표시와 인라인 스타일 CSP (2026-12-12) ===
현재 작업 번호: P35-24 완료.
완료한 내용: 인라인 SVG와 object의 독립 SVG를 그리는 XML에서 차단된 style 요소와 속성을 제외한다. DOM의 원문은 조회할 수 있다.
변경 파일: XmlSerializer, InlineSvg, InlineCspIntegrationTest, 계획·기능 표·구조·진행 문서.
검증 결과: JDK/JRE 6u45에서 Swing·혼합 문서·object SVG 21건, XML 파서·직렬화 19건 통과. Java 소스 규칙 3개 파일 위반 0건.
미해결 사항: 로컬 문서 정책 상속, 동적 문자열 사용 제한, CSP 위반 보고 및 다른 기능 표의 미완료 범위.
다음 작업 번호: P35-25-a.

=== P35-24-c2 style 속성 원문과 CSSOM 편집 (2026-12-12) ===
현재 작업 번호: P35-24-c2 완료.
완료한 내용: style 콘텐츠 속성의 원문을 캐스케이드 전에 검사한다. CSP로 막힌 원문은 DOM에 남아 있으며 CSSOM 개별 선언을 편집해도 이전에 차단한 선언이 되살아나지 않는다. 실제 Attr 값 수정과 DOM 속성 변경 시 다시 검사한다.
변경 파일: Element, Attr, StyleResolver, StyleObject, WebAnimationSet, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 Style 필터 집중 실행 169건 통과. 명시적 스위트와 자동 검색에서 겹친 3건을 포함한다. Java 파일 6개 규칙 위반 0건.
미해결 사항: SVG 렌더링의 직렬화에도 스타일 판정을 적용한다. CSP 초안의 CSSOM 문자열 API unsafe-eval 조건은 별도 항목이다.
다음 작업 번호: P35-24-c3.

=== P35-24-c1 style 요소의 CSP (2026-12-12) ===
현재 작업 번호: P35-24-c1 완료.
완료한 내용: style 요소의 인라인 원문이 허용된 경우에만 CSS 시트를 연결한다. nonce 또는 원문이 바뀌면 다시 검사하며 거부된 시트의 @import는 시작하지 않는다.
변경 파일: Document, ParsingPageLoader, DocumentStyleSheets, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45 집중 36건 통과 및 Java 파일 4개 규칙 위반 0건. nonce 변경·제거, 해시 적용과 변경, 스크립트 없는 실제 Swing 화소, 103·파서 시트 회귀를 확인했다.
미해결 사항: style 콘텐츠 속성과 SVG 래스터 출력.
다음 작업 번호: P35-24-c2.

=== P35-24-b2 이벤트 콘텐츠 속성의 실행 전 CSP (2026-12-12) ===
현재 작업 번호: P35-24-b 완료.
완료한 내용: 이벤트 핸들러가 속성 원문을 컴파일하기 전에 script-src-attr을 평가한다. CSP가 차단한 값도 DOM 속성으로 읽을 수 있고, JavaScript로 등록한 콜백과 리스너는 기존대로 동작한다.
변경 파일: PageScripts, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45 집중 23건 통과. 속성 추가·삭제와 해시 적용, 콜백 할당, addEventListener, 기존 PageScripts 회귀를 확인했다.
미해결 사항: 인라인 스타일의 문서 시트·CSSOM 및 SVG 표시 경로.
다음 작업 번호: P35-24-c1.

=== P35-24-b1 인라인 스크립트의 실행 전 CSP (2026-12-12) ===
현재 작업 번호: P35-24-b1 완료.
완료한 내용: 최종 응답의 CSP를 페이지 스크립트 환경에 전달한다. 파서와 동적으로 삽입된 인라인 고전·모듈 원문을 실행 또는 예약 전에 검사한다. HTML 토크나이저가 제거한 중복 속성도 nonce 적격성 판정에 사용한다.
변경 파일: HtmlToken, HtmlTokenizer, TreeBuilderBase, ParserNodeData, PageRuntime, PageScripts, InlineCspIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45 직접 실행으로 HTML·XHTML·SVG와 기존 HTTP 103 회귀 20건 통과. 고정 d37b0c05 전체 `mvn -B -o verify` 5,299건 통과, 실패 0건, 선택 Opus 12건 건너뜀. Opus 원본 벡터는 별도 직접 시험 12건 통과. TLS 독립 서버는 Zulu 25였으며 데스크톱 JAR를 JRE 6에서 실행했다.
미해결 사항: 인라인 이벤트·스타일 적용 및 새 변경을 포함한 전체 회귀.
다음 작업 번호: P35-24-b2.

=== P35-24-a 인라인 CSP 판정 (2026-12-12) ===
현재 작업 번호: P35-24-a 완료.
완료한 내용: 요소와 속성별 유효 지시어, 복수 강제 정책, 정확한 UTF-8 원문에 대한 SHA 해시, nonce와 unsafe-inline·unsafe-hashes·strict-dynamic을 검사한다.
변경 파일: ContentSecurityPolicy, SubresourceIntegrity, ContentSecurityPolicyTest 및 문서.
검증 결과: JDK/JRE 6u45 직접 TestRunner 12건과 Java 소스 규칙 3개 파일을 통과했다. 기존 전체 시험에서 건너뛴 RFC 6716·8251 Opus 벡터 시험은 보관한 원본 파일로 별도 실행해 12건을 모두 통과했다.
미해결 사항: 인라인 원문 판정을 스크립트 실행과 CSS 적용에 연결한다. 고정 d37b0c05 전체 Maven 회귀가 진행 중이다.
다음 작업 번호: P35-24-b1.

=== P35-23-b 중첩 SVG 문서의 Swing 표시 (2026-12-12) ===
현재 작업 번호: P35-23 완료.
완료한 내용: SVG 문서 루트 전체를 그리는 치환 상자를 만들고 실제 뷰포트와 작성자 CSS 크기를 사용한다. 동일 오리진 DOM 수정 뒤의 재표시, 교차 오리진 화면 및 거부 응답의 대체 콘텐츠를 연결했다.
변경 파일: BoxBuilder, HtmlPresentationalHints, ObjectSvgTest 및 문서.
검증 결과: JDK/JRE 6u45에서 ObjectSvgTest·MixedDocumentsIntegrationTest·FrameEmbeddingIntegrationTest 17건 통과. Java 소스 규칙 3개 파일 위반 0건.
미해결 사항: 일반 XML 표시와 SVG 개별 도형의 포인터 판정은 기능 표에 기록했다. 고정 d37b0c05 전체 Maven 회귀 및 문서의 인라인 CSP가 남아 있다.
다음 작업 번호: P35-24-a.

=== P35-23-a object SVG 원문과 XML 문서 (2026-12-12) ===
현재 작업 번호: P35-23-a 완료.
완료한 내용: object의 SVG 응답을 비트맵 캐시 대신 XML 문서 원문으로 디코딩한다. XML 파서는 자손을 처리하기 전에 SVG 루트와 네임스페이스를 검사하며 구문 오류에는 오류 문서를 제공한다.
변경 파일: PageResources, NetworkPageLoader, ParsingPageLoader, XhtmlBuilder, PageResourcesTest, ObjectSvgTest 및 문서.
검증 결과: JDK/JRE 6u45 직접 TestRunner 11건 통과. XML 선언의 문자셋, 접두사 있는 SVG 루트, 손상 XML 및 잘못된 HTML 루트의 미실행을 확인했다. Java 파일 6개 규칙 위반 0건.
미해결 사항: SVG 문서 루트의 표시 크기와 실제 픽셀 검증. 고정 d37b0c05 전체 Maven 회귀 실행 중.
다음 작업 번호: P35-23-b.

=== P35-21 초기 프레임 대기와 base 회귀 수정 (2026-12-12) ===
현재 작업 번호: P35-21 후속 회귀 수정 완료.
완료한 내용: base 요소를 프레임 후보로 세지 않는다. 검사에서 실제 중첩 문맥이 생기지 않아도 부모 load를 다시 확인한다.
변경 파일: FrameSet, PagePresentation, ObjectDomTest 및 진행 문서.
검증 결과: JDK/JRE 6u45 직접 검증 44건 통과. 전체 P35-21 스냅샷에서 실패한 Refresh 헤더 재요청과 base 상대 이동을 다시 통과했고, 숨긴 object가 load를 지연하지 않으며 보이게 하면 한 번만 요청함을 추가로 확인했다.
미해결 사항: 수정 뒤 전체 Maven 회귀를 확인한다. SVG 중첩 문서 작업이 남았다.
다음 작업 번호: P35-23-a.

=== P35-22-c object 문서의 삽입 정책 (2026-12-12) ===
현재 작업 번호: P35-22 완료.
완료한 내용: object의 최종 응답과 함께 삽입 정책을 보관하고 문서가 설치되기 전에 조상 오리진을 확인한다. 거부할 때는 원래 대체 콘텐츠와 error를 제공한다.
변경 파일: PageResources, FrameSet, FrameEmbeddingIntegrationTest, 계획·기능 표·구조·프레임 진행 문서.
검증 결과: JDK/JRE 6u45에서 `mvn -B -o -pl browser -am test -Dtest.filter=FrameEmbedding` 7건 통과, Java 소스 규칙 3개 파일 위반 0건. 정책이 허용한 문서, 거부한 본문의 미실행, 비트맵의 load와 거부 시 Swing 대체 표시를 확인했다.
미해결 사항: 전체 회귀에서 발견한 base와 프레임 초기 대기 확인을 고친 뒤 P35-23으로 진행한다.
다음 작업 번호: P35-23-a.

=== P35-22-b 프레임 탐색에서 삽입 정책 적용 (2026-12-12) ===
현재 작업 번호: P35-22-b 완료.
완료한 내용: 프레임 탐색을 예약할 때 활성 컨테이너 조상의 실제 오리진을 복사한다. 최종·캐시 응답의 삽입 정책을 그 목록과 비교하고 거부하면 불투명 오류 문서를 사용한다.
변경 파일: FrameSet, NavigationRequest, NetworkPageLoader, FrameEmbeddingIntegrationTest, EarlyHintsNavigationTest 및 문서.
검증 결과: JDK/JRE 6u45 직접 TestRunner에서 삽입 정책 단위·통합 6건, HTTP 103 탐색 18건을 통과했다. 원래 P35-21 스냅샷 전체 회귀에서 테스트가 파서 실행과 페이지 확정의 사이에 getPage를 확인하던 실패를 찾았다. 교체 페이지 확정을 기다린 후 검증하도록 시험을 수정했다.
미해결 사항: object 문서에도 동일한 응답 정책을 적용한다. 전체 회귀 재검증이 남아 있다.
다음 작업 번호: P35-22-c.

=== P35-22-a 프레임 응답 정책 판정 (2026-12-12) ===
현재 작업 번호: P35-22-a 완료.
완료한 내용: 최종 HTTP 응답의 강제 frame-ancestors와 X-Frame-Options를 조상 오리진 목록과 비교한다. 강제 CSP가 이전 헤더보다 우선하며 복수 정책은 모두 충족해야 한다.
변경 파일: ContentSecurityPolicy, FrameEmbeddingPolicy, FrameEmbeddingPolicyTest 및 문서.
검증 결과: JDK/JRE 6u45에서 `mvn -B -o -pl browser -am test -Dtest.filter=FrameEmbeddingPolicyTest` 4건 통과. Java 소스 규칙 3개 파일 위반 0건.
미해결 사항: 판정을 실제 프레임 응답과 object의 하위 문서 소비에 연결한다.
다음 작업 번호: P35-22-b.

=== P35-21-c2 object의 이미지 맵과 실제 영역 클릭 (2026-12-12) ===
현재 작업 번호: P35-21 완료.
완료한 내용: 비트맵 object의 콘텐츠 상자에 이미지 맵을 적용한다. Swing에서 area 클릭과 링크 탐색을 확인하고 문서·대체 콘텐츠·패딩에서 각자의 입력 대상이 선택되는지 검증했다.
변경 파일: ImageMaps, HitTester, ObjectImageMapTest, 계획·기능 표·구조·진행 문서.
검증 결과: JDK/JRE 6u45의 ObjectImageMapTest 1건 통과. 집중 시험에서 글자·스크롤 표시의 화소와 배경 화소를 구분하도록 시험 화면을 수정했다.
미해결 사항: 기능 표의 일반 XML·SVG 중첩 문서, HTML·DOM·CSS 등 부분 구현 항목. 기존 프레임 응답에서 frame-ancestors와 X-Frame-Options를 검사하는 작업을 계획에 추가했다.
다음 작업 번호: P35-22-a.

=== P35-21-c1 object DOM 접근자와 완료 이벤트 (2026-12-12) ===
현재 작업 번호: P35-21-c1 완료.
완료한 내용: HTMLObjectElement의 연결 창과 문서를 읽을 수 있다. 중첩 문서와 비트맵·실패의 신뢰된 이벤트를 부모 load 전에 전달하며, 주소·타입·연결이 다른 옛 완료는 버린다.
변경 파일: FrameApi, FrameSet, ObjectLoadEvents, ObjectDomTest 및 문서.
검증 결과: JDK/JRE 6u45의 `mvn -B -o -pl browser -am test -Dtest.filter=ObjectDomTest` 2건 통과. 동일·교차 오리진과 WindowProxy, XHTML·비트맵·대체 콘텐츠, 이벤트 순서와 문맥 폐기를 확인했다.
미해결 사항: 비트맵에만 이미지 맵을 적용하는 실제 포인터 경로 검증.
다음 작업 번호: P35-21-c2.

=== P35-21-b2 object의 중첩 문맥과 Swing 표시 (2026-12-12) ===
현재 작업 번호: P35-21-b 완료.
완료한 내용: 선택한 문서 원문을 기존 프레임의 파싱·탐색·입력·정리에 연결했다. 응답 지연, 주소 바뀜, 오류와 제거는 현재 요소의 구성에 따라 대체 콘텐츠를 표시한다.
변경 파일: HtmlObjectData, FrameSet, FrameContext, PageInput, PageResources, PagePresentation, ImageReplacedResolver, FrameSource, DisplayListBuilder, ObjectDocumentTest 및 문서.
검증 결과: JDK/JRE 6u45의 `mvn -B -o -pl browser -am test -Dtest.filter=ObjectDocumentTest` 2건 통과. 앞선 프레임 시험 66건은 통과했고 추가 시험 2건은 빈 본문에 색상 영역을 지정한 뒤 통과했다.
미해결 사항: HTMLObjectElement 두 접근자, 완료 이벤트 및 비트맵의 이미지 맵.
다음 작업 번호: P35-21-c1.

=== P35-21-b1 object 문서 유형과 원문 (2026-12-12) ===
현재 작업 번호: P35-21-b1 완료.
완료한 내용: 이미지 후보와 HTML·XHTML 문서 후보가 한 요청을 사용한다. 최종 주소, 문자셋, CSP와 선호 스타일을 문서 원문에 보관하고 첨부·오류·필수 MIME 불일치를 거부한다.
변경 파일: PageResources, NetworkPageLoader, PageResourcesTest, 계획과 진행 문서.
검증 결과: JDK/JRE 6u45에서 `mvn -B -o -pl browser -am test -Dtest.filter=PageResourcesTest`로 10건 통과. Java 소스 규칙 3개 파일 위반 0건.
미해결 사항: 원문을 실제 하위 브라우징 문맥과 표시·입력·스크립트에 연결한다.
다음 작업 번호: P35-21-b2.

=== P35-21-a2 object 비트맵과 대체 콘텐츠 표시 (2026-12-12) ===
현재 작업 번호: P35-21-a 완료. 사용자 요청으로 현재 작업 단위 커밋 후 목표 일시 중지.
완료한 내용: 배치와 그리기가 같은 비트맵을 사용한다. 고유 크기, HTML 크기와 작성자 CSS, 응답 대기·실패의 대체 콘텐츠를 연결했다. data·type 변경과 DOM 제거 후 이전 요청이 화면의 콘텐츠를 바꾸지 않는다.
변경 파일: ObjectImageSource, PageResources, ImageReplacedResolver, BoxBuilder, Replaced, DisplayListBuilder, MixedDocumentsIntegrationTest, 계획·기능 표·구조·진행 문서.
검증 결과: JRE 6u45 배치·렌더링·Swing·리소스 915건 통과, 실패·건너뜀 0건. 변경 Java 파일 7개 규칙 위반 0건. 비디오 완료 커밋 8c02cf34의 별도 전체 Maven verify 5,293건 통과.
미해결 사항: object 중첩 문서와 해당 스크립트 접근·이벤트·이미지 맵은 남아 있다. 다른 부분 구현 항목은 기능 표에 유지한다.
다음 작업 번호: P35-21-b.

=== P35-21-a1 object 이미지 요청과 응답 유형 (2026-12-12) ===
현재 작업 번호: P35-21-a1 완료.
완료한 내용: object 이미지 로드를 img와 분리하고 object-src 및 리디렉션에 같은 정책을 적용한다. 응답 MIME, 누락 시 유형 추정, 선언 타입과 typemustmatch를 처리한다.
변경 파일: PageResources, RequestPurpose, ContentSecurityPolicy, PageResourcesTest, 계획 및 진행 문서.
검증 결과: JRE 6u45 집중 24건 통과. 실제 HTTP에서 MIME 조합, 같은 오리진과 차단된 교차 오리진 리디렉션, no-store 응답의 페이지 내 재사용을 확인했다. Java 소스 규칙 4개 파일 위반 0건.
미해결 사항: 이미지 요청 상태를 레이아웃과 Swing에 연결해야 한다. 중첩 문서와 해당 DOM 인터페이스는 P35-21-b·c에 둔다.
다음 작업 번호: P35-21-a2.

=== P35-20-d VP9 Profile 2 WebM 배포와 Swing 재생 (2026-12-12) ===
현재 작업 번호: P35-20 완료.
완료한 내용: VP9 Profile 2 10·12비트 SDR을 WebM 후보 선택, 코덱 표기, 재생과 탐색에 연결했다. 실제 Swing에서 두 깊이의 역방향 탐색 결과를 기준 RGB와 대조했다.
변경 파일: WebmVideoProvider, Vp9VideoFrames, Vp9PacketTest, WebmSwingTest, VP9 Profile 1 거부 자료, 선택 모듈 README 및 진행 문서.
검증 결과: JRE 6u45 집중 53건과 선택 비디오 Maven verify 53건 통과, Java 소스 규칙 4개 파일 위반 0건. JDK 6 jar로 공급자·복호기·양자화 표를 확인했다.
미해결 사항: HTML object의 이미지·문서 표시 및 기능 표의 다른 부분 구현 항목.
다음 작업 번호: P35-21-a.

=== P35-20-c2 VP9 Profile 2 참조 화면과 모션 보간 (2026-12-12) ===
현재 작업 번호: P35-20-c 완료.
완료한 내용: 참조 보간의 두 패스와 표시 범위를 깊이에 맞추고 10·12비트로 키·인터·숨은 참조를 순서대로 복원한다.
변경 파일: Vp9InterPredictor, Vp9Picture, Vp9VideoFrames, Vp9PacketTest, libvpx 기준 WebM과 YUV 자료, 문서.
검증 결과: 두 깊이의 96개 표시 화면 YUV 표본 700,416개가 libvpx와 일치했다. 전체 비디오 집중 재실행 52건과 Java 소스 규칙 4개 파일 통과. 고정 b70cb96의 전체 Maven 5,287건도 통과했다.
미해결 사항: Profile 2를 선택 모듈의 WebM 후보 선택과 Swing 재생에 연결해야 한다.
다음 작업 번호: P35-20-d.

=== P35-20-c1 VP9 10·12비트 경계 필터 (2026-12-12) ===
현재 작업 번호: P35-20-c1 완료.
완료한 내용: 경계의 인접 차이·분산·평탄도 임계값, 4탭 보정의 부호 범위 및 결과 표본의 범위를 비트 깊이에 맞춘다.
변경 파일: Vp9LoopFilter, Vp9PacketTest, 10·12비트 필터 시험 영상·평면 자료 및 문서.
검증 결과: JDK/JRE 6u45에서 83×71 키 화면 4개의 YUV 표본 35,668개가 libvpx 출력과 일치했다. 필터를 끄면 표본이 바뀌는 경우를 확인했다. 비디오 51건과 Java 소스 규칙 2개 파일 통과.
미해결 사항: 높은 비트 깊이의 모션 보간, 참조 화면 비교 및 선택 모듈 재생 경로.
다음 작업 번호: P35-20-c2.

=== P35-20-b2b VP9 10·12비트 키 화면의 복원 (2026-12-12) ===
현재 작업 번호: P35-20-b 완료.
완료한 내용: 인트라 경계의 표본 값과 분류 6의 계수 정밀도를 비트 깊이에서 구한다. 무손실 WHT와 손실 DCT·ADST의 범위를 깊이에 맞춰 복원한다.
변경 파일: Vp9CoefficientToken, Vp9TransformCoefficients, Vp9VideoTile, Vp9IntraPredictor, Vp9InverseTransform, Vp9Picture, Vp9PacketTest, libvpx 기준 자료 및 문서.
검증 결과: JDK/JRE 6u45 집중 시험 50건 통과. 두 비트 깊이의 키 화면 8개에서 29,316개 YUV 표본이 libvpx와 일치했고 소스 규칙 7개 파일의 위반은 없었다.
미해결 사항: 높은 깊이에서 경계 필터와 인터 예측. 단계 검증은 경계 필터를 끈 키 화면까지다.
다음 작업 번호: P35-20-c1.

=== P35-20-b2a VP9 공용 표본 저장 확장 (2026-12-12) ===
현재 작업 번호: P35-20-b2a 완료.
완료한 내용: VP9 표본을 16비트 배열에 양수로 보관한다. 기존 Profile 0 인트라·인터 예측, 경계 필터와 표시 변환이 같은 표본을 사용한다.
변경 파일: Vp9Picture, Vp9IntraPredictor, Vp9InterPredictor, Vp9LoopFilter, Vp9VideoFrames, Vp9PacketTest 및 문서.
검증 결과: JRE 6u45에서 기존 libvpx의 모든 비교 평면과 Swing 재생을 포함한 비디오 48건 통과, Java 소스 규칙 6개 파일 위반 0건.
미해결 사항: 10·12비트 인트라 예측, 계수 토큰 및 역변환의 실제 복원.
다음 작업 번호: P35-20-b2b.

=== P35-20-b1 높은 비트 깊이의 VP9 양자화 표 (2026-12-12) ===
현재 작업 번호: P35-20-b1 완료.
완료한 내용: 8·10·12비트에 해당하는 DC·AC 역양자화 값을 규격에서 생성하고 세그먼트와 평면의 양자화 인덱스를 깊이별로 적용한다.
변경 파일: Vp9ProbGen, Vp9Quantizers, Vp9Picture, Vp9PacketTest, quantizers.dat, 도구 문서와 진행 문서.
검증 결과: `vp9probgen`을 JDK/JRE 6u45에서 빌드·실행했다. 기존 8비트 1,024바이트와 확률·주사·보간 파일은 다시 생성한 결과와 일치했다. 비디오 시험 48건과 Java 소스 규칙 4개 파일을 통과했다.
미해결 사항: 높은 깊이의 표본 저장, 계수 복원, 예측 및 필터.
다음 작업 번호: P35-20-b2a.

=== P35-20-a VP9 Profile 2 헤더와 참조 정보 (2026-12-12) ===
현재 작업 번호: P35-20-a 완료.
완료한 내용: 키·인트라 전용의 10·12비트 및 색 범위를 읽으며, 인터 프레임과 기존 화면 표시에 참조의 색 설정을 유지한다. 깊이와 색 공간이 다른 참조를 검증한다.
변경 파일: Vp9FrameHeader, Vp9Picture, Vp9VideoFrames, Vp9PacketTest, libvpx 기준 WebM 2개 및 문서.
검증 결과: 비디오 모듈 집중 47건, 실패·건너뜀 0건, Java 소스 규칙 4개 파일 위반 0건. 고정 da25a2c의 전체 Maven 회귀 5,281건과 예제·데스크톱 JAR 실행도 통과했다.
미해결 사항: 10·12비트 표본 복원과 표시. 선택 모듈은 복호가 준비될 때까지 Profile 2 재생을 거부한다.
다음 작업 번호: P35-20-b1.

=== P35-19-b AV1 Main 10비트 소스 선택과 Swing 표시 (2026-12-12) ===
현재 작업 번호: P35-19 완료.
완료한 내용: AV1 Main 10비트 SDR MIME 코덱 표기를 인식한다. 실제 Swing에서 HDR 후보를 지나 10비트 SDR 소스를 재생하고 일시정지·탐색할 수 있다.
변경 파일: WebmVideoProvider, WebmSwingTest, 선택 모듈 README, 기능 표와 진행 문서.
검증 결과: JRE 6u45의 선택 모듈 Maven verify 44건 통과, 실패·건너뜀 0건. JDK 6 jar로 공급자와 AV1·VP9 복호 클래스의 선택 JAR 포함을 확인했다. Java 파일 2개 규칙 위반 0건.
미해결 사항: VP9 Profile 2의 높은 비트 깊이와 기능 표의 남은 항목.
다음 작업 번호: P35-20-a.

=== P35-19-a WebM AV1 Main 10비트 SDR 복호 (2026-12-12) ===
현재 작업 번호: P35-19-a 완료.
완료한 내용: Main의 8·10비트 선언과 실제 시퀀스를 대조한다. 10비트 BT.709 제한 범위와 BT.601 전체 범위의 키·인터 프레임을 같은 시간축에서 표시하고 역방향 탐색을 지원한다.
변경 파일: Av1Decoder, Av1VideoFrames, WebmAv1Video, WebmAv1VideoTest, 기준 영상 3개·RGB 자료 2개 및 문서.
검증 결과: JRE 6u45에서 비디오 43건과 AVIF 39건 통과. 17프레임에서 libdav1d의 10비트 평면 표본 78,336개와 중앙 색차 보간 RGB 채널 156,672개가 모두 일치했다. Java 소스 규칙 4개 파일 위반 0건.
미해결 사항: 10비트 MIME 표기, `<source>`의 실제 선택 및 Swing 재생을 연결해 검증해야 한다.
다음 작업 번호: P35-19-b.

=== P35-18-c marquee 이벤트와 실제 링크 입력 (2026-12-12) ===
현재 작업 번호: P35-18 완료.
완료한 내용: 파서·DOM 생성·복제 시 시작 이벤트를 올리고 유한 반복을 재시작·반전·완료 이벤트와 연결한다. 실제 Swing에서 옮긴 링크를 클릭할 수 있으며, 일반 흐름의 marquee가 위치 지정 상자보다 위에 올라오지 않는다.
변경 파일: PageMarqueeEvents, MarqueePresentation, PagePresentation, PageView, ParsingPageLoader, Document, PaintWalker, AnimationIntegrationTest, MarqueeMotionTest 및 문서.
검증 결과: JDK/JRE 6u45에서 집중 시험 138건, 실패·건너뜀 0건, Java 소스 규칙 9개 파일 위반 0건. 전체 소스 빌드에서 발견한 단독 PagePresentation 생성 진입점을 복구하고 CanvasRepaintTest를 포함한 12건을 추가로 통과했다.
미해결 사항: 기능 표의 나머지 부분 구현 항목과 선택 영상의 비트 깊이 범위.
다음 작업 번호: P35-19.

=== P35-18-b3 활성 페이지와 프레임의 marquee 타이머 (2026-12-12) ===
현재 작업 번호: P35-18-b3 완료.
완료한 내용: 한 문서의 각 marquee가 배치 치수와 HTML 속성으로 다음 시각을 계산한다. 가장 빠른 프레임을 기존 표시 타이머에 예약하고 정지·숨김·완료·교체된 문서의 예약을 정리한다. 이동 중에도 레이아웃 치수는 공유한다.
변경 파일: MarqueePresentation, PagePresentation, PageRenderer, Document, HtmlMarqueeElement, SwingRenderingTest, AnimationIntegrationTest, MarqueeMotionTest 및 문서.
검증 결과: JDK/JRE 6u45에서 가시성·속성·일시정지의 고정 시각, 스크립트를 끈 주 문서·하위 프레임의 실제 Swing 화소, 클릭으로 재생 재개, 유한 반복 뒤 유휴 타이머 해제를 포함한 집중 시험 100건 및 Java 소스 규칙 8개 파일 통과.
미해결 사항: 신뢰된 생성·반전·완료 이벤트와 실제 이동 링크 클릭을 검증해야 한다.
다음 작업 번호: P35-18-c.

=== P35-18-b2 marquee 콘텐츠 그리기 위치 분리 (2026-12-12) ===
현재 작업 번호: P35-18-b2 완료.
완료한 내용: 자연 콘텐츠 경계를 측정하고 marquee의 외부 장식과 클립 안쪽에서 자손만 옮긴다. 화소와 포인터가 같은 변환과 클립을 사용하고 문서 스크롤 치수는 유지된다.
변경 파일: LayoutBox, LayoutResult, PaintSequence, PaintWalker, DisplayListBuilder, LegacyElementsTest 및 문서.
검증 결과: JDK/JRE 6u45에서 레거시·Swing·스택·변환·클리핑·포인터 52건과 소스 규칙 6개 파일을 통과했다. Web Audio 종료 수정이 들어간 고정 f2f3084의 전체 Maven 5,267건도 통과했다.
미해결 사항: 활성 문서에 시간 갱신을 연결하고 이벤트를 전달해야 한다.
다음 작업 번호: P35-18-b3.

=== P35-18-b1 고정 시각 marquee 이동 모델 (2026-12-12) ===
현재 작업 번호: P35-18-b1 완료.
완료한 내용: 물리 네 방향과 scroll·slide·alternate의 양끝 경계, 프레임 거리, 유한 반복, 일시정지 및 크기 변경 때의 이동량을 계산한다. 끝 경계 결과를 화면과 이벤트에서 함께 쓸 수 있다.
변경 파일: MarqueeMotion, MarqueeMotionTest 및 문서.
검증 결과: 실제 JDK/JRE 6u45에서 고정 시각 시험 6건과 Java 소스 규칙 2개 파일을 통과했다.
미해결 사항: 레이아웃과 표시·이벤트 작업 큐 연결. 고정 f2f3084 전체 Maven 회귀가 진행 중이다.
다음 작업 번호: P35-18-b2.

=== P35-18-a 이전 HTML marquee의 DOM 인터페이스 (2026-12-12) ===
현재 작업 번호: P35-18-a 완료.
완료한 내용: HTMLMarqueeElement의 속성과 숫자 반영 기본값, start·stop 상태, 레거시 이벤트 핸들러를 구현한다. 복제 노드는 초기 재생 상태를 가지며 원문 속성을 유지한다.
변경 파일: HtmlMarqueeElement, HtmlElementFactory, HtmlGenericElement, HtmlMoreInterfaces, HtmlInterfacesTest, PageScriptsTest 및 문서.
검증 결과: JDK/JRE 6u45에서 HTML 인터페이스 11건, 페이지 스크립트 20건, 레거시 파싱·레이아웃 19건, DOM 바인딩 13건, 폼 바인딩·활성화 22건, 정적 상태 1건 및 Java 소스 규칙 6개 파일 통과. 고정 66fb168의 전체 Maven 5,266건과 예제·데스크톱 JAR 실행 통과.
미해결 사항: 실제 marquee 콘텐츠 이동 및 자동 start·bounce·finish 이벤트. 고정 f2f3084 전체 Maven 회귀 실행 중.
다음 작업 번호: P35-18-b1.

=== P35-17 Web Audio 종료와 출력 해제 (2026-12-12) ===
현재 작업 번호: P35-17 완료.
완료한 내용: `AudioContext.close()`는 문서 큐 밖에서 렌더링 스레드의 출력 해제를 기다린 뒤 하드웨어 슬롯을 반환하고 Promise를 이행한다. 상태 변경 이벤트는 별도 작업으로 전달하고 종료를 요청한 직후의 추가 제어 호출은 거부한다.
변경 파일: ContextApi, WebAudioApi, RealtimeContextScriptTest, WebAudioOutputScriptTest, ManualOutput 및 문서.
검증 결과: 실제 JDK/JRE 6u45에서 Web Audio 출력 12건, 실시간 컨텍스트 8건, Worklet 수명 6건, 미디어 요소 소스 10건, 출력 컴포넌트 5건, 드라이버 15건, 디코딩 7건, 정적 상태 1건과 Java 소스 규칙 5개 파일을 통과했다.
미해결 사항: 실제 청취는 사용자의 게임 샘플 준비 후 확인한다. 고정 66fb168 전체 Maven 회귀가 실행 중이다.
다음 작업 번호: P35-18-a.

=== P35-16-c3e3b2 스크립트와 선행 링크 이벤트의 최종 정책 (2026-12-12) ===
현재 작업 번호: P35-16-c3e3b2 및 P35-16 완료.
완료한 내용: 외부 고전·모듈 진입 및 스타일시트가 요소의 nonce·파서 메타데이터를 사용해 CSP를 평가한다. Link가 받은 선행 응답을 실제 URL과 문서 조건으로 다시 평가하고 load 또는 error를 전달한다.
변경 파일: ScriptSource, ScriptLoads, PageScripts, PageRuntime, PagePresentation, PageResources, PageLinkPreloads, DocumentStyleSheets, ContentSecurityPolicy, EarlyHintsNavigationTest 및 문서.
검증 결과: 실제 JDK/JRE 6u45의 HTTP 103 탐색 18건을 포함한 표적 회귀 97건 및 Java 소스 규칙 10개 파일 통과. 고정 4d44987 전체 Maven 5,253건과 예제·데스크톱 JAR 검증도 통과했다.
미해결 사항: 103 별도 관찰은 직접 HTTP(S) 경로를 지원한다. CSP 인라인 코드·이벤트 속성·보고 정책은 전용 작업이 남아 있다. 자동 Web Audio 종료 시험에서 관찰한 완료 시점 경쟁을 이어서 해결한다.
다음 작업 번호: P35-17.

=== P35-16-c3e3b1 최종 HTTP CSP의 하위 리소스 소비 (2026-12-12) ===
현재 작업 번호: P35-16-c3e3b1 완료.
완료한 내용: 최종 HTTP CSP를 문서와 저장 원문의 설정에 유지하고 외부 리소스 요청에 전달한다. 최초 URL과 이미 받은 응답의 최종 URL이 모두 허용된 선행 응답은 다시 가져오지 않는다. 허용되지 않은 주소는 보관 응답을 쓰거나 네트워크에 요청하지 않는다.
변경 파일: PageSnapshot, NetworkPageLoader, ParsingPageLoader, PageRequestContext, PagePresentation, PageResources, PageWebRequests, PageEarlyHints, PageRuntime, EarlyHintsNavigationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 103 탐색 15건, 스크립트 선행 7건, 파서 스타일 13건, 웹 선행 5건, 이미지 선행 3건, 프레임 6건, 오디오 통합 14건, 정적 상태 1건 및 Java 소스 규칙 10개 파일 통과.
미해결 사항: 일반·모듈 스크립트의 마크업 nonce·파서 삽입 여부와 선행 링크 이벤트의 최종 정책 결과.
다음 작업 번호: P35-16-c3e3b2.

=== P35-16-c3e3a HTTP 103의 CSP 가져오기 규칙 (2026-12-12) ===
현재 작업 번호: P35-16-c3e3a 완료.
완료한 내용: 103에 포함한 CSP의 목적별 소스 목록을 읽어 처음 보낼 리소스 주소와 리디렉션 대상에 적용한다. 복수 정책, 대체 지시어, 주소 구성 요소 및 스크립트 nonce·해시 메타데이터 비교를 구현했다.
변경 파일: ContentSecurityPolicy, ResourceFetcher, HttpFetcher, HttpCache, ResourceRequest, FailureKind, SubresourceIntegrity, PageEarlyHints, PageLinkPreloads 및 시험과 문서.
검증 결과: 실제 JDK/JRE 6u45에서 CSP 5건, 103 탐색 11건, HTTP 23건, HTTP 캐시 17건, 스크립트 선행 7건, 정적 상태 1건 및 Java 소스 규칙 11개 파일 통과.
미해결 사항: 최종 문서 CSP를 선행 캐시 소비 및 다른 하위 리소스에 인계한다. 고정 4d44987의 전체 Maven은 진행 중이다.
다음 작업 번호: P35-16-c3e3b1.

=== P35-16-c3e2b 조건부 응답과 프레임의 HTTP 103 인계 (2026-12-12) ===
현재 작업 번호: P35-16-c3e2b 및 P35-16-c3e2 완료.
완료한 내용: HTTP 캐시 재검증의 네트워크 요청도 103을 관찰하고 304와 병합한 저장 원문에서 선행 리소스를 소비한다. 프레임 원문과 준비 상태를 문서 큐에 함께 넘긴다. 불투명 프레임은 103을 건너뛰며 첨부 다운로드도 최종 본문을 저장한다.
변경 파일: HttpCache, FrameContext, ParsingPageLoader, PageEarlyHints, DownloadTask, EarlyHintsNavigationTest, DownloadIntegrationTest 및 문서.
검증 결과: JDK/JRE 6u45에서 103 탐색 10건, 다운로드 26건, HTTP 캐시 17건, 프레임 16건, 교차 오리진 격리 4건 및 Java 소스 규칙 7개 파일을 통과했다.
미해결 사항: HTTP 103과 최종 문서의 콘텐츠 보안 정책. 고정 5f55d69에서 Web Audio 종료 시험 한 건이 실패했으며 엔진 892, TLS 109, 브라우저 4,132건은 통과했다.
다음 작업 번호: P35-16-c3e3a.

=== P35-16-c3e2a 최상위 탐색의 HTTP 103 선행 요청 (2026-12-12) ===
현재 작업 번호: P35-16-c3e2a 완료.
완료한 내용: 최상위 직접 HTTP(S) 탐색의 첫 103 링크를 최종 응답 전에 시작하고 문서가 생기면 같은 캐시를 넘긴다. 다른 오리진으로 이동하거나 취소·실패·다운로드가 생기면 아직 인계하지 않은 요청을 폐기한다. 본문을 다 읽은 일회용 HTTP 소켓도 닫는다.
변경 파일: PageEarlyHints, Navigation·DOM·리소스 로더와 표시 계층, HttpFetcher, ResponseHandler, 및 통합 시험과 문서.
검증 결과: JDK/JRE 6u45에서 새 탐색 6건, 다운로드 6건, HTTP 23건, HTTPS 9건, 소켓 21건, HTTP 캐시 17건, 기존 선행·파서·세션·정적 상태 35건과 Java 소스 규칙 13개 파일을 통과했다. 이미지 선행 시험은 이벤트 구독을 선행하도록 고쳐 세 번 연속 통과했다.
미해결 사항: 조건부 HTTP 응답과 프레임의 103 인계 및 콘텐츠 보안 정책. 고정 5f55d69 전체 검증에서 Web Audio 종료 스레드 관찰의 실패 한 건을 확인해 원인을 추적한다.
다음 작업 번호: P35-16-c3e2b.

=== P35-16-c3e1 HTTP 103 전송 관찰 (2026-12-12) ===
현재 작업 번호: P35-16-c3e1 완료.
완료한 내용: 직접 HTTP(S) 연결에서 103 머리를 전송 도중 별도로 전달한다. 중복 필드의 순서를 보관하고 1xx 응답을 최종 헤더·본문·쿠키와 분리한다.
변경 파일: ResponseHandler, HttpFetcher, SocketHttpClient, SocketHttpURLConnection, SocketHttpsURLConnection, TestHttpServer, HttpFetcherTest 및 문서.
검증 결과: 실제 JDK/JRE 6u45에서 HTTP 22건, HTTPS 9건, 소켓 21건, HTTP 캐시 17건 통과. Java 소스 규칙 7개 파일 통과.
미해결 사항: 탐색의 첫 103 선택과 선행 링크 인계, 취소 및 리디렉션. JVM 프록시 경로에서는 103을 별도 관찰할 수 없다.
다음 작업 번호: P35-16-c3e2.

=== P35-16-c3d3 스타일시트 무결성 (2026-12-12) ===
현재 작업 번호: P35-16-c3d3 및 P35-16-c3d 완료.
완료한 내용: 스타일시트의 선언 무결성을 파서 대기와 일반 CSS 로딩에 전달한다. 받아온 바이트를 디코딩 전에 검사하고 DOM 속성이 바뀌면 링크를 새 조건으로 평가한다.
변경 파일: PagePresentation, PageResources, DocumentStyleSheets, ParserStyleBlockingTest 및 문서.
검증 결과: JDK/JRE 6u45의 파서 스타일 13건, CSS 16건, CSSOM 8건, XML 스타일 2건, 선행 SRI 3건, 스크립트 선행 7건 및 Java 소스 규칙 4개 파일을 통과했다. 고정 be33e96의 전체 Maven 5,231건과 예제·데스크톱 JAR 검증도 통과했다.
미해결 사항: HTTP 103 정보 응답.
다음 작업 번호: P35-16-c3e.

=== P35-16-c3d2 외부 스크립트와 모듈 진입점 무결성 (2026-12-12) ===
현재 작업 번호: P35-16-c3d2 완료.
완료한 내용: 요소가 선언한 외부 고전·모듈 진입 스크립트 무결성을 가져오기 및 선행 응답 소비에 전달한다. 가져온 응답은 디코딩과 실행 전에 검증하며 서로 다른 해시 집합의 모듈 진입 요청을 분리한다.
변경 파일: ScriptSource, ModuleScriptSource, ScriptLoads, PageScripts, PageRuntime, PageResources, SubresourceIntegrity, PageScriptPreloadTest 및 문서.
검증 결과: 실제 JDK/JRE 6u45의 스크립트 선행·무결성 7건, 모듈 HTTP 6건, 병렬 및 일반 로딩 17건, PageScripts 19건, 선행 SRI 3건 및 Java 소스 규칙 8개 파일 통과.
미해결 사항: 스타일시트의 소비 검증, HTTP 103 정보 응답.
다음 작업 번호: P35-16-c3d3.

=== P35-16-c3d1 선행 응답과 Fetch 무결성 (2026-12-12) ===
현재 작업 번호: P35-16-c3d1 완료.
완료한 내용: 마크업과 HTTP Link의 선행 무결성을 Fetch와 공통 검사기로 검증한다. 소비자가 지정한 해시 집합의 일치 여부를 확인하고, 거부 결과도 성공 응답과 같은 문서 수명 동안 유지한다.
변경 파일: SubresourceIntegrity, PagePreloadCache, PageLinkPreloads, PageResources, PageWebRequests, FetchApi, WebRequest, ResourceRequest, ResourceResponse, FailureKind, PreloadIntegrityTest 및 문서.
검증 결과: JDK/JRE 6u45에서 SRI 선행 3건과 Fetch 13건, 웹 선행 5건, HTTP Link 3건, 스크립트 선행 4건, 이미지 선행 3건 및 Java 소스 규칙 11개 파일 통과.
미해결 사항: 고전·모듈 진입 스크립트와 스타일시트가 선언한 무결성, HTTP 103 정보 응답.
다음 작업 번호: P35-16-c3d2.

=== P35-16-c3c2 HTMLLinkElement의 선행 링크 관련 DOM 상태 (2026-12-12) ===
현재 작업 번호: P35-16-c3c2 및 P35-16-c3c 완료.
완료한 내용: 선행·아이콘 링크의 지원 관계를 DOMTokenList.supports로 조회하고 HTMLLinkElement의 열거 상태 및 blocking 목록을 읽는다. DOM 프로퍼티에서 바꾼 관계·목적·참조 정책이 실제 동적 링크 요청에 반영된다.
변경 파일: LinkAttributeValues, ClassList, MemberInstaller, DomInterfaces, ElementStates, PageLinkPreloads, HTML 인터페이스·요소 상태·이미지 선행 시험 및 문서.
검증 결과: JDK/JRE 6u45에서 HTML 인터페이스 10건, 요소 상태 17건, 이미지 선행 3건, 옛 링크 2건, DOM 바인딩 13건, 정적 상태 1건과 Java 소스 규칙 9개 파일 통과. 고정 3e3a7b6 전체 Maven 5,221건과 예제·데스크톱 JAR 실행도 통과했다.
미해결 사항: 선행 응답의 무결성 메타데이터, HTTP 103 정보 응답.
다음 작업 번호: P35-16-c3d1.

=== P35-16-c3c1 최종 HTTP Link 헤더의 선행 요청 (2026-12-12) ===
현재 작업 번호: P35-16-c3c1 완료.
완료한 내용: 최종 응답의 Link 헤더 여러 필드를 파싱해 문서를 해석하기 전에 공유 선행 캐시에 등록한다. 응답 상대 주소, 인용 매개변수, 미디어, MIME, 반응형 후보와 referrerpolicy를 처리한다.
변경 파일: HttpLinkPreload, PageSnapshot, NetworkPageLoader, ParsingPageLoader, PagePresentation, PageLinkPreloads, PageResources, PageWebRequests, HttpLinkPreloadTest 및 문서.
검증 결과: JDK/JRE 6u45에서 헤더 3건, Fetch·트랙 선행 5건, 스크립트 선행 4건, BrowserSession 15건, CSSOM 8건 및 Java 소스 규칙 9개 파일을 통과했다.
미해결 사항: 링크 DOM 상태 및 무결성, HTTP 103 Early Hints의 정보 응답 처리.
다음 작업 번호: P35-16-c3c2.

=== P35-16-c3b Fetch와 WebVTT 트랙 선행 소비 (2026-12-12) ===
현재 작업 번호: P35-16-c3b 완료.
완료한 내용: 일반 Fetch GET과 실제 WebVTT 트랙의 목적 및 자격 증명을 문서 선행 응답 재사용에 연결했다. 무단 응답이 드러나지 않도록 소비자의 원래 Fetch·트랙 필터를 적용하며, 대기 소비만 취소하고 문서의 선행 전송은 완료할 수 있다.
변경 파일: PageLinkPreloads, PagePreloadCache, PageResources, PageWebRequests, PagePresentation, PageRuntime, PageView, PageAudio, WebRequest, FetchApi, TextTracks, HTTP 요청 목적 및 PageWebPreloadTest와 문서.
검증 결과: 실제 JDK/JRE 6u45에서 새 통합 5건, 텍스트 트랙 3건, Fetch 13건, XHR 15건, 스크립트 선행 4건, 이미지 선행 3건과 Java 소스 규칙 14개 파일 통과.
미해결 사항: Link 응답 헤더, 링크 DOM 속성, 무결성. 고정 3e3a7b6 Maven 전체 검증 진행 중.
다음 작업 번호: P35-16-c3c.

=== P35-16-c3a 고전·모듈 스크립트 선행 요청 (2026-12-12) ===
현재 작업 번호: P35-16-c3a 완료.
완료한 내용: CDN의 CORS 모드를 포함해 스크립트 목적의 선행 응답을 같은 파일을 요청하는 실제 고전 스크립트 또는 모듈에서 소비한다. 파서와 동적 스크립트의 요청 경로를 연결했고 고전 스크립트의 명시적 CORS를 검사한다.
변경 파일: PageLinkPreloads, PagePreloadCache, PageResources, PagePresentation, PageRuntime, PageScripts, ScriptLoads, ScriptSource, OriginPolicy, RequestPurpose, ExternalLink, PageScriptPreloadTest 및 문서.
검증 결과: 실제 JDK/JRE 6u45에서 스크립트 선행 4건, 모듈 HTTP 6건, 병렬·일반 스크립트 로딩 17건, PageScripts 19건과 Java 소스 규칙 12개 파일 통과.
미해결 사항: Fetch·텍스트 트랙, 응답 헤더, 링크 DOM 속성, 무결성 및 최신 전체 Maven 재검증.
다음 작업 번호: P35-16-c3b.

=== P35-16-c2a 초기 이미지 속성 표시의 수명 수정 (2026-12-12) ===
현재 작업 번호: P35-16-c2a 정적 상태 회귀 수정. P35-16-c3a 진행 중.
완료한 내용: 파서의 초기 속성 묶음 표시는 해당 요소가 직접 소유하며 속성 복사가 끝날 때 해제한다.
변경 파일: Element, HTML·XHTML 파서, ParserNodeData, ImageLoads 및 진행 문서.
검증 결과: 고정 ea13700 전체 Maven 실행의 정적 상태 검사가 ParserNodeData의 스레드 지역 값 때문에 실패하는 것을 확인했다. 수정 오버레이를 같은 클래스 트리에 적용해 실제 JDK/JRE 6u45 정적 상태 1건, 이미지 선행 3건, HTML 트리 7건, XHTML 파서 12건, Java 소스 규칙 5개 파일을 통과했다.
미해결 사항: 수정 커밋 기준 Maven 전체 회귀, 스크립트·Fetch·트랙 선행 요청.
다음 작업 번호: P35-16-c3a.

=== P35-16-c2b 스타일시트와 글꼴 선행 요청 (2026-12-12) ===
현재 작업 번호: P35-16-c2b 및 P35-16-c2 완료.
완료한 내용: 스타일시트와 글꼴이 목적·CORS·자격 증명이 일치하는 선행 응답을 소비한다. 파서 차단 스타일은 진행 중인 요청을 기다리고 스타일 링크의 CORS 거부와 모드 변경을 반영한다. 익명 CORS로 선행한 웹 글꼴을 CSS 글꼴 요청에서 재사용한다.
변경 파일: PageResources, PagePresentation, PageLinkPreloads, DocumentStyleSheets, HTTP 요청 목적·CORS, ParserStyleBlockingTest, WebFontIntegrationTest와 관련 문서.
검증 결과: JDK/JRE 6u45에서 파서 스타일 11건, 웹 글꼴 6건, 이미지 선행 3건, CSSOM 8건, 스타일시트 16건, XML 스타일시트 2건, HTTP 캐시 17건과 Java 소스 규칙 9개 파일 통과.
미해결 사항: 스크립트·Fetch·트랙의 소비, 응답 헤더와 링크의 DOM 속성, 무결성.
다음 작업 번호: P35-16-c3a.

=== P35-16-c2a 문서별 preload 캐시와 반응형 이미지 (2026-12-12) ===
현재 작업 번호: P35-16-c2a 완료.
완료한 내용: 선행 응답을 문서에서 목적과 요청 모드별로 보관하고 일치한 첫 소비가 사용한다. 파서 및 동적으로 연결된 이미지 링크는 타입·미디어·반응형 크기와 CORS를 거친다. 시작 태그의 일부 속성만으로 일반 이미지가 임시 후보를 요청하던 동작을 고쳤다.
변경 파일: PagePreloadCache, PageLinkPreloads, PagePresentation, PageResources, ParsingPageLoader, ExternalLink, ImageSelection, ImageLoads, PageScripts, HTML·XHTML 파서와 PageImagePreloadTest 및 관련 문서.
검증 결과: JDK/JRE 6u45에서 이미지 선행 3건, prefetch 4건, 이미지 후보 7건, PageResources 7건, 파서 스타일 대기 9건, HTML 트리 7건, XHTML 파서 12건, Java 소스 규칙 13개 파일 통과.
미해결 사항: 스타일·글꼴 및 스크립트·Fetch·텍스트 트랙, 선행 무결성과 응답 헤더.
다음 작업 번호: P35-16-c2b.

=== P35-16-b 데스크톱 아이콘 시험의 Maven 경로 수정 (2026-12-12) ===
현재 작업 번호: P35-16-b의 시험 픽스처 수정. P35-16-c2a 진행 중.
완료한 내용: 데스크톱 탭 시험이 다른 Maven 모듈의 테스트 클래스 대신 자체 파일 시험 픽스처에서 SVG와 HTML을 사용한다.
변경 파일: desktopapp의 BrowserTabsTest, TestPages와 진행 문서.
검증 결과: 고정 9ddd62b 전체 Maven은 엔진 892건, TLS 109건, 브라우저 4,098건, 비디오 41건과 예제를 통과했으나 BrowserTabsTest가 TestHttpServer를 참조해 데스크톱 테스트 컴파일에 실패했다. 파일 픽스처로 수정한 뒤 Maven 테스트 컴파일, JRE 6u45 화면 환경 데스크톱 탭 5건, Java 소스 규칙 2개 파일은 통과했다.
미해결 사항: 수정 후 전체 Maven 재검증, 목적별 preload 구현.
다음 작업 번호: P35-16-c2a.

=== P35-16-c1 HTML 링크 prefetch와 HTTP 캐시 (2026-12-12) ===
현재 작업 번호: P35-16-c1 완료.
완료한 내용: link·a·area의 HTTP(S) prefetch 요청을 컴포넌트 HTTP 캐시로 연결했다. 실제 사용 요청을 먼저 준비하고 선행 요청을 문서마다 직렬로 보낸다. 중복 주소와 CORS 모드를 합쳐 가져오고, 연결된 link에 신뢰 이벤트를 보낸다.
변경 파일: PageLinkPrefetches, PageResources, PagePresentation, PageView, ParsingPageLoader, ExternalLink, HTTP 요청·목적·캐시와 PageLinkPrefetchesTest 및 문서.
검증 결과: JDK/JRE 6u45 prefetch 통합 4건, HTTP 캐시 17건, 문서 아이콘 3건, PageView 3건, Java 소스 규칙 11개 파일 통과. 네트워크 요청 횟수, 캐시 변형, 잘린 응답, CORS, 늦은 응답과 clean을 확인했다.
미해결 사항: 문서 내 preload 캐시, 목적별 실제 리소스 요청과 선행 응답 연결.
다음 작업 번호: P35-16-c2.

=== P35-16-b Swing 호스트 및 데스크톱 탭 아이콘 (2026-12-12) ===
현재 작업 번호: P35-16-b 완료.
완료한 내용: 최상위 문서의 선택 결과를 불변 Swing 아이콘으로 조회하고 EDT에서 변경을 통지한다. 데스크톱 탭 레이블에 선택 결과를 전하고 문서 교체·정리를 반영한다. 컨텍스트 메뉴도 같은 이미지 축소를 쓴다.
변경 파일: SwingWebPanel, PageView, IconBitmap, PageContextMenuIcons, BrowserTab, BrowserWindow, TabHeader 및 관련 시험·계약·진행 문서.
검증 결과: 실제 JDK/JRE 6u45, 문서 아이콘 3건, 공개 속성 1건, 작성자 메뉴 12건, 화면 환경 데스크톱 탭 5건, Java 소스 규칙 10개 파일 통과.
미해결 사항: preload/prefetch의 리소스 힌트 분류, 캐시 및 수명 연결.
다음 작업 번호: P35-16-c.

=== P35-16-a 문서 아이콘 후보와 이미지 요청 (2026-12-12) ===
현재 작업 번호: P35-16-a 완료.
완료한 내용: 최상위 link rel=icon을 주소·MIME·크기·미디어로 순위를 매겨 읽는다. 같은 점수는 마지막 선언을 택하고 실패하면 다음 후보를 읽는다. 파일 요청과 디코딩은 원래 이미지 캐시를 공유하며 DOM 및 뷰포트 변경을 다시 반영한다.
변경 파일: ExternalLink, PageLinkIcons, PagePresentation, PageView, PageLinkIconsTest와 계획·기능·진행 문서.
검증 결과: JDK/JRE 6u45로 PageLinkIconsTest 3건, PageViewTest 3건, Java 소스 규칙 5개 파일 통과. 별도로 ac60a3f Maven 전체 검증 5,195건과 예제 및 데스크톱 java -jar 실행이 통과했다.
미해결 사항: Java 호스트 및 데스크톱 탭 표시, preload/prefetch 요청.
다음 작업 번호: P35-16-b.

=== P35-15-c 옛 명령의 프로그램 클릭과 접근 키 대상 (2026-12-12) ===
현재 작업 번호: P35-15-c 및 P35-15 완료.
완료한 내용: command.click()의 체크·라디오와 신뢰되지 않은 클릭을 옛 실행 순서에 연결했다. label과 legend가 가리키는 명령의 현재 비활성·숨김 상태를 확인하고 실제 컨트롤을 포커스하거나 실행한다.
변경 파일: Element, ElementExtras, LegacyContextMenu, AccessKeys, ElementStatesTest, KeyboardFocusTest와 API·기능·진행 문서.
검증 결과: 실제 JDK/JRE 6u45 ElementStatesTest 16건, KeyboardFocusTest 11건, Java 소스 규칙 6개 파일 통과. 단순 이벤트와 click(), 스크립트 재진입, 분리 라디오와 프래그먼트 그룹, label 위임, legend 내부 건너뛰기 및 비활성을 확인했다.
미해결 사항: HTML-03의 문서 아이콘과 링크 선행 리소스.
다음 작업 번호: P35-16-a.

=== P35-15-b 옛 HTMLElement 명령 속성 (2026-12-12) ===
현재 작업 번호: P35-15-b 완료.
완료한 내용: 이전 초안의 commandType·label·icon·disabled·checked를 명령 상태로 노출한다. 링크 이미지의 상대 주소를 해석하고 일반 요소의 접근 키 명령 이름을 구하며 입력 및 명령 요소의 기존 반영 속성은 상속으로 유지한다.
변경 파일: Element, LegacyContextMenu, DomInterfaces, HtmlInterfacesTest와 진행 문서.
검증 결과: 실제 JDK/JRE 6u45 HTML IDL 9건, DOM 연결 13건, 요소 상태 15건과 Java 소스 규칙 4개 파일 통과. 명령 없는 요소의 null·false, 링크·버튼·폼 요소 타입, 속성 변경과 기존 setter를 확인했다.
미해결 사항: 옛 독립 명령의 프로그램 클릭, label·legend 접근 키의 대상 동작.
다음 작업 번호: P35-15-c.

=== P35-15-a 옛 문서 명령의 실시간 컬렉션 (2026-12-12) ===
현재 작업 번호: P35-15-a 완료.
완료한 내용: 2011년 Last Call의 document.commands를 HTMLDocument에 연결했다. ID가 있는 링크·단추·폼 선택지·명령 요소 및 접근 키가 할당된 HTML 요소를 실제 문서 순서로 제공한다.
변경 파일: Document, ElementCollections, AccessKeys, LegacyContextMenu, DomInterfaces, HtmlInterfacesTest와 진행 문서.
검증 결과: 실제 JDK/JRE 6u45 HtmlInterfacesTest 8건, Java 소스 규칙 6개 파일 통과. HTMLCollection의 동일성·인덱스·이름 조회, ID나 명령 조건 변경, 이동과 분리, 이름만 있는 요소 및 SVG 제외를 확인했다.
미해결 사항: 일반 HTMLElement 명령 속성과 프로그램 클릭.
다음 작업 번호: P35-15-b.

=== P35-14-b3 옛 도구 모음 선택 목록과 그룹 (2026-12-12) ===
현재 작업 번호: P35-14-b3 및 P35-14 완료.
완료한 내용: 같은 명령 모델로 이름 없는 그룹과 선택 목록을 펼친다. 구분선을 정리해 익명 상자로 그리고 실제 요소에 포커스와 폼 상태를 보존한다. 이름 있는 옵션 그룹을 드롭다운으로 표시한다.
변경 파일: LegacyContextMenu, BoxBuilder, UaStyleSheet, 선택자·포커스·입력 클래스, 메뉴·키보드 통합 시험, API·기능·진행 문서.
검증 결과: 실제 JDK/JRE 6u45 작성자 메뉴 통합 12건, 메뉴 DOM 5건, 키보드 10건, 레이아웃 548건, Java 소스 규칙 10개 파일 통과. 병행 검증에서 첫 HTTP 제목과 렌더링 대기가 5초를 넘은 두 경우는 실제 준비 상태를 계속 기다리도록 시험 제한을 조정했다.
미해결 사항: 이전 판본의 document.commands와 명령 인터페이스.
다음 작업 번호: P35-15-a.

=== P35-14-b2 옛 도구 모음의 이름 있는 하위 메뉴 (2026-12-12) ===
현재 작업 번호: P35-14-b2 완료.
완료한 내용: 이름 있는 하위 메뉴를 포커스 가능한 드롭다운 상자로 표시한다. 포인터와 Enter·Space의 클릭 뒤 열며, show 취소를 적용한다. 작성자 항목만 제공하고 이름이나 페이지가 바뀐 뒤 오래된 선택을 거부한다.
변경 파일: LegacyContextMenu, BoxBuilder, UaStyleSheet, 선택자·포커스·입력·팝업 클래스들과 LegacyContextMenuIntegrationTest, API·진행 문서.
검증 결과: 실제 JDK/JRE 6u45 메뉴 통합 11건, 키보드·포커스 9건, Java 소스 규칙 10개 파일 통과. Swing 표시와 선택, 포인터·키보드, show 취소, 비활성, 이름 제거 뒤 오래된 선택, 페이지 교체를 확인했다.
미해결 사항: 이름 없는 하위 메뉴와 선택 목록을 도구 모음에 펼치는 배치.
다음 작업 번호: P35-14-b3.

=== P35-13-b까지 고정 소스의 전체 Maven 검증 (2026-12-12) ===
현재 작업 번호: 6df932a 배포 검증 완료.
완료한 내용: 옛 command 구문과 접근 키의 실제 실행을 포함하는 고정 소스를 검증했다.
변경 파일: 배포 검증 기록.
검증 결과: JDK/JRE 6u45에서 mvn -B -o verify 5,190건 통과·실패 0·건너뜀 0. 엔진 892, TLS 109, 브라우저 4,083, 비디오 41, 데스크톱 65건. 예제 빌드 및 데스크톱 JAR 기동 확인. TLS 서버는 Zulu 25이며 두 Opus RFC 시험 자료를 사용했다.
미해결 사항: 옛 메뉴의 일반 명령 및 도구 모음 변경분의 전체 검증.
다음 작업 번호: P35-14-b3.

=== P35-14-b1 옛 도구 모음 명령 상자 (2026-12-12) ===
현재 작업 번호: P35-14-b1 완료.
완료한 내용: menu type=toolbar의 command와 menuitem을 버튼 상자와 표시 이름·선택 상태로 그린다. li·label 래퍼, 비활성, Tab·Enter·Space와 실제 포인터 클릭을 기존 입력에 연결한다.
변경 파일: LegacyContextMenu, PseudoClasses, SelectorMatcher, UaStyleSheet, FocusManager, PageInput, PageKeyboard, KeyboardFocusTest와 진행 문서.
검증 결과: 실제 JDK/JRE 6u45 키보드 9건, 메뉴 통합 10건, 선택자 19건, 스타일 16건, 상세 표시·이미지 맵 15건, 레이아웃 548건과 Java 소스 규칙 8개 파일 통과. 명령 이름 변경의 폭 갱신, 직접 명령과 래퍼, 일반 목록 및 비활성 클릭을 확인했다.
미해결 사항: 이름 있는 하위 메뉴의 Swing 팝업, 이름 없는 그룹과 선택 목록의 배치.
다음 작업 번호: P35-14-b2.

=== P35-14-a2 옛 메뉴의 폼 선택 명령 (2026-12-12) ===
현재 작업 번호: P35-14-a2 및 P35-14-a 완료.
완료한 내용: input의 단추·체크·라디오, select의 단일·다중 옵션, optgroup 하위 메뉴와 옛 옵션 구분선을 연결했다. 실제 선택 상태를 표시하고 기존 폼 컨트롤과 같은 입력·변경 이벤트를 전달한다.
변경 파일: LegacyContextMenu, HtmlOptionElement, PageInput, PageContextMenu, LegacyContextMenuIntegrationTest와 API·진행 문서.
검증 결과: 실제 JDK/JRE 6u45 작성자 메뉴 통합 10건, Java 소스 규칙 5개 파일 통과. 실제 HTML 체크박스 표시와 기본 활성화, 단일 옵션 선택, 다중 선택 토글, input·change 순서와 Swing 하위 메뉴를 확인했다.
미해결 사항: 옛 도구 모음에 명령의 화면 표시와 입력을 연결하는 작업.
다음 작업 번호: P35-14-b1.

=== P35-14-a1 옛 메뉴의 링크와 단추 명령 (2026-12-12) ===
현재 작업 번호: P35-14-a1 완료.
완료한 내용: 명시적 작성자 메뉴에서 링크와 단추 및 li·label 래퍼를 해석한다. 링크·단추의 텍스트와 첫 자손 이미지, 설명, 비활성을 표시하며 기존 탐색·폼 기본 동작에 연결한다.
변경 파일: LegacyContextMenu, PageContextMenu, PageInput, 메뉴 DOM·통합 시험과 계약·진행 문서.
검증 결과: 실제 JDK/JRE 6u45 작성자 메뉴 통합 9건·DOM 5건, PageInput 5건, 폼 통합 2건, 키보드 8건, Java 소스 규칙 5개 파일 통과. 실제 HTTP 이동과 메뉴에서의 폼 리셋을 확인했다.
미해결 사항: input·select 등의 선택 상태와 메뉴 구성, 옛 도구 모음 표시.
다음 작업 번호: P35-14-a2.

=== P35-13-b 실제 입력의 HTML 접근 키 (2026-12-12) ===
현재 작업 번호: P35-13-b 및 P35-13 완료.
완료한 내용: 포커스된 문서의 Alt+Shift 문자·숫자를 취소 가능 keydown의 기본 동작으로 전달한다. 접근 키를 반복하거나 Ctrl·Meta·AltGr를 같이 눌렀을 때 활성화하지 않는다. 포커스, 링크·단추·체크, 독립된 옛 명령을 기존 입력·활성화 경로에 연결한다.
변경 파일: PageKeyboard, HtmlPageDocument, PageContextMenu, LegacyContextMenu, KeyboardFocusTest와 API·기능·진행 문서.
검증 결과: 실제 JDK/JRE 6u45 키보드·포커스 8건, 작성자 메뉴 통합 8건, Java 소스 규칙 5개 파일 통과. 취소, 키 반복, 링크 클릭, 숨겨진 요소, 프레임의 우선 입력 및 스크립트 없는 DOM을 확인했다.
미해결 사항: ASCII 문자·숫자 밖의 접근 키와 ShadowRoot 내부의 할당, 이전 판본의 작성자 도구 모음.
다음 작업 번호: P35-14-a.

=== P35-12-d2까지 고정 소스의 전체 Maven 검증 (2026-12-12) ===
현재 작업 번호: 59f7774 배포 검증 완료.
완료한 내용: 키보드 컨텍스트 메뉴, 데스크톱 메뉴 결합, 작성자 이미지까지 포함하는 고정 소스를 검증했다.
변경 파일: 배포 검증 기록.
검증 결과: JDK/JRE 6u45에서 mvn -B -o verify 5,182건 통과·실패 0·건너뜀 0. 엔진 892, TLS 109, 브라우저 4,075, 비디오 41, 데스크톱 65건. 예제 빌드 및 데스크톱 JAR 기동 확인. TLS 서버는 Zulu 25이며 두 Opus RFC 시험 자료를 사용했다.
미해결 사항: command와 접근 키 변경분의 전체 검증.
다음 작업 번호: P35-14-a.

=== P35-13-a 접근 키의 문서 할당과 IDL (2026-12-12) ===
현재 작업 번호: P35-13-a 완료.
완료한 내용: Alt+Shift와 ASCII 문자·숫자의 문서 단축키를 할당한다. 순서가 있는 후보, 대문자와 소문자의 같은 물리 키, 기존 할당 유지, 비활성·숨김·inert·모달에 의한 실행 제한을 적용한다. accessKeyLabel에 할당 결과를 반영한다.
변경 파일: Document, AccessKeys, ElementStates, AccessKeysTest, ElementStatesTest와 진행 문서.
검증 결과: 실제 JDK/JRE 6u45 AccessKeysTest 2건, ElementStatesTest 15건, 소스 규칙 5개 파일 통과. 긴 토큰과 지원 밖 문자, 중복 뒤 대체 토큰, 새 요소 삽입과 제거·속성 변경, 비활성 fieldset의 legend 예외, JS 반영을 확인했다.
미해결 사항: 실제 키보드 입력의 기본 동작, 비 ASCII 키.
다음 작업 번호: P35-13-b.

=== P35-12-d3 HTML5 이전 command의 팝업 호환 (2026-12-12) ===
현재 작업 번호: P35-12-d3 및 P35-12 완료.
완료한 내용: 2011년 Last Call command를 head와 본문에서 빈 요소로 파싱하고 전용 IDL을 제공한다. 작성자 메뉴에 섞인 command는 클릭 전에 상태를 갱신하며 HTML 5.1 menuitem과 각각의 형제 라디오 그룹을 쓴다.
변경 파일: HtmlTags, HtmlTreeBuilder, HtmlMarkupSupport, XmlSerializer, UaStyleSheet, LegacyContextMenu, HtmlMoreInterfaces, HTML IDL·Swing 메뉴 통합 시험과 추적 문서.
검증 결과: 실제 JDK/JRE 6u45 메뉴 통합 8건, HTML IDL 7건, 트리 7건, 메뉴 DOM 4건, HTML 직렬화 6건, XML 직렬화 7건, 스타일 16건과 소스 규칙 9개 파일 통과. 고정 외부 HTML5 트리 3,074회 중 3,072회 일치. tests25.dat:79의 명령 다음 문자 한 사례는 두 스크립트 설정에서 모두 2011년 빈 요소 규칙과 비교 자료가 다르다.
미해결 사항: 옛 도구 모음 표시, 독립 command 접근 키 및 HTML-11의 나머지 details 선택자·표 역할.
다음 작업 번호: P35-13-a.

=== P35-12-d2 작성자 메뉴 이미지 (2026-12-12) ===
현재 작업 번호: P35-12-d2 완료.
완료한 내용: 메뉴 icon을 문서 기준 URL과 일반 이미지 요청·캐시에서 비동기로 가져온다. 첫 프레임을 16픽셀 범위에 종횡비와 알파를 유지해 표시한다. 불러오지 못한 아이콘의 이름과 명령은 계속 사용할 수 있다.
변경 파일: PageContextMenu, PageContextMenuIcons, LegacyContextMenuIntegrationTest와 API·진행 문서.
검증 결과: JDK/JRE 6u45 메뉴 통합 7건, PageResourcesTest 7건, SvgDecoderTest 20건과 Java 소스 규칙 3개 파일 통과. HTTP 상대 주소·User-Agent·캐시 공유, 응답 대기 중 명령 선택, SVG 픽셀·크기, 404와 미지원 스킴, 새 메뉴에서 오래된 아이콘 갱신 거부를 확인했다.
미해결 사항: HTML5 이전 command.
다음 작업 번호: P35-12-d3.

=== P35-12-c2까지 고정 소스의 전체 Maven 검증 (2026-12-12) ===
현재 작업 번호: 7246867 배포 검증 완료.
완료한 내용: 초기 제목, 내용 슬롯 표, 포인터 작성자 메뉴까지 포함하는 고정 소스를 검증했다.
변경 파일: 배포 검증 기록.
검증 결과: JDK/JRE 6u45에서 mvn -B -o verify 5,178건 통과·실패 0·건너뜀 0. 엔진 892, TLS 109, 브라우저 4,072, 비디오 41, 데스크톱 64건. 예제 빌드 및 데스크톱 JAR 기동 확인. TLS 서버는 Zulu 25이며 두 Opus RFC 시험 자료를 사용했다.
미해결 사항: 키보드·데스크톱·아이콘 변경분의 전체 검증.
다음 작업 번호: P35-12-d3.

=== P35-12-d1 데스크톱과 작성자 메뉴 결합 (2026-12-12) ===
현재 작업 번호: P35-12-d1 완료.
완료한 내용: 데스크톱 탭·팝업 창에서 작성자와 브라우저 명령을 한 Swing 팝업으로 구성한다. 포인터 히트와 키보드 포커스의 링크를 사용한다. 작성자 메뉴를 취소한 요청과 빈 페이지엔 브라우저 기본 명령을 제공한다.
변경 파일: SwingWebPanel, PageInput, PageKeyboard, PageContextMenu, BrowserTab, TabPanel, BrowserWindow, PopupWindow, PopupsTest와 API·기능·진행 문서.
검증 결과: 실제 JDK/JRE 6u45와 디스플레이에서 데스크톱 65건 통과·실패 0·건너뜀 0, Java 소스 규칙 9개 파일 통과. 데스크톱 모듈 디렉터리에서 TLS 시험 클래스와 Zulu 25 서버를 연결했다.
미해결 사항: 작성자 아이콘 및 HTML5 이전 command.
다음 작업 번호: P35-12-d2.

=== P35-12-c3 포커스된 요소의 키보드 메뉴 (2026-12-12) ===
현재 작업 번호: P35-12-c3 및 P35-12-c 완료.
완료한 내용: 메뉴 키와 Shift+F10을 포커스 대상의 취소 가능 contextmenu에 연결했다. 비포인터 ID와 보조 키를 전달하고 키 반복을 억제한다. 프레임, 스크롤 위치와 확대 배율을 반영한 포커스 상자 좌표에 Swing 팝업을 요청한다.
변경 파일: PageKeyboard, PageInput, PageContextMenu, LegacyContextMenuIntegrationTest와 API·기능·진행 문서.
검증 결과: JDK/JRE 6u45 메뉴 통합 6건, PageInput 5건, 포인터 5건, 대화상자 6건, details·이미지 맵·새로 고침 15건과 Java 소스 규칙 4개 파일 통과. 취소, 키 반복, 실제 CSS/컴포넌트 좌표와 srcdoc 프레임의 상대 위치를 확인했다.
미해결 사항: 데스크톱 기본 명령 결합, 작성자 아이콘과 HTML5 이전 command. sticky 보정은 키보드 메뉴의 앵커에 적용하지 않는다.
다음 작업 번호: P35-12-d1.

=== P35-12-c2 옛 메뉴 이벤트와 Swing 팝업 (2026-12-12) ===
현재 작업 번호: P35-12-c2 완료.
완료한 내용: 포인터 contextmenu가 허용되면 메뉴의 RelatedEvent(show)를 전달한다. 리스너 변경을 반영한 Swing 명령·체크·라디오·하위 메뉴를 만들고 선택을 문서 큐로 되돌린다. 페이지 교체와 clean/dispose에 맞춰 수명을 처리한다.
변경 파일: RelatedEvent, DomInterfaces, PageInput, PageContextMenu, SwingWebPanel, LegacyContextMenuIntegrationTest와 API·구조·진행 문서.
검증 결과: JDK/JRE 6u45 메뉴 통합 4건, 메뉴 DOM 4건, PageInput 5건, 포인터 통합 5건, 대화상자 6건, 제목 4건, HTML IDL 6건과 소스 규칙 6개 파일 통과. 두 이벤트의 취소, 확대 전 Swing 좌표, 마크업만 있는 팝업의 표시와 해제 경로를 확인했다.
미해결 사항: 메뉴 키와 Shift+F10, 데스크톱 기본 메뉴 조정, 아이콘과 command.
다음 작업 번호: P35-12-c3.

=== P35-12-c1 옛 메뉴 명령 실행 (2026-12-12) ===
현재 작업 번호: P35-12-c1 완료.
완료한 내용: 유효한 명령에 신뢰된 취소 가능 click을 보내고 메뉴를 요청한 요소를 relatedTarget으로 연결한다. 취소되지 않은 체크박스를 전환하고 같은 부모 아래 이름이 같은 라디오 항목을 하나만 체크한다. 비활성, 숨김, 분리된 명령과 오래된 연결을 다시 검사한다.
변경 파일: LegacyContextMenu, LegacyContextMenuTest와 진행 문서.
검증 결과: JDK/JRE 6u45 LegacyContextMenuTest 4건 통과, Java 소스 검사 2개 파일 위반 0건. click 중 기존 상태, 취소, 합성 click과 실제 선택, 라디오 이름의 대소문자와 그룹 범위, 팝업 제거를 검증했다.
미해결 사항: 작성자 show와 실제 Swing 팝업, 키보드 위치, 데스크톱 기본 동작.
다음 작업 번호: P35-12-c2.

=== P35-12-b 옛 컨텍스트 메뉴의 파싱과 IDL (2026-12-12) ===
현재 작업 번호: P35-12-b 완료.
완료한 내용: HTML 5.1의 빈 menuitem 파싱을 적용하고 메뉴 타입과 요소 참조 IDL을 반영한다. 명시적인 context/popup 메뉴 및 menuitem을 일반 페이지 흐름에서 숨긴다. 타입 없는 일반 메뉴는 목록 표시를 계속 지원한다.
변경 파일: HtmlTags, HtmlTreeBuilder, LegacyContextMenu, HtmlMoreInterfaces, EventHandlers, UaStyleSheet, HtmlInterfacesTest, StyleResolverTest, 트리 예상 자료 및 진행 문서.
검증 결과: JDK/JRE 6u45 HtmlInterfacesTest 6건, TreeConstructionTest 7건, HtmlParserTest 13건, LegacyContextMenuTest 2건, StyleResolverTest 16건과 Java 소스 검사 8개 파일 통과. html5lib-tests 고정 자료 1,545개, 스크립트 사용 여부를 포함한 3,074회 모두 일치했다.
미해결 사항: 사용자 트리거 이벤트와 Swing 팝업, 명령 실행, 데스크톱 메뉴·아이콘.
다음 작업 번호: P35-12-c1.

=== P35-10-d2b까지 고정 소스의 전체 Maven 검증 (2026-12-12) ===
현재 작업 번호: 4ba3064 배포 검증 완료.
완료한 내용: 내용 슬롯의 생성 상자, 정적·동적 선택자와 포커스 갱신까지 포함하는 고정 소스를 검증했다.
변경 파일: 배포 검증 기록.
검증 결과: JDK/JRE 6u45에서 mvn -B -o verify 5,166건 통과·실패 0·건너뜀 0. 엔진 892, TLS 109, 브라우저 4,060, 비디오 41, 데스크톱 64건. 예제 빌드와 데스크톱 JAR 기동을 확인했다. TLS 서버는 Zulu 25이며 두 Opus RFC 시험 자료를 사용했다.
미해결 사항: 이후 제목, 내용 슬롯 표, 컨텍스트 메뉴 변경분의 전체 검증.
다음 작업 번호: P35-12-c1.

=== P35-12-a 옛 컨텍스트 메뉴의 DOM 모델 (2026-12-12) ===
현재 작업 번호: P35-12-a 완료.
완료한 내용: contextmenu의 ID를 대상과 같은 트리에서 찾고 잘못된 참조는 조상으로 넘긴다. 메뉴의 고정 표시 목록에 기본 명령과 체크 상태, 라디오, 하위 그룹, 중복을 없앤 구분선을 담는다.
변경 파일: LegacyContextMenu, LegacyContextMenuTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45 LegacyContextMenuTest 2건과 소스 검사 2개 파일 위반 0건. 중복 ID, 분리 트리, 숨김·비활성, 설명과 아이콘 속성, 표시 목록 재사용을 확인했다.
미해결 사항: HTML 5.1의 파싱·IDL 및 Swing 표시와 명령 실행.
다음 작업 번호: P35-12-b.

=== P35-10-e 내용 슬롯의 표 생성 자식 (2026-12-12) ===
현재 작업 번호: P35-10-e 및 P35-10 완료.
완료한 내용: 표로 표시되는 내용 슬롯에서 앞뒤 생성 콘텐츠와 일반 자식을 익명 셀에 원래 순서로 묶는다. 실제 표 셀은 순서를 유지하고 닫힌 슬롯은 생성 자식을 그리지 않는다.
변경 파일: BoxBuilder, ListAndGeneratedContentTest 및 기능·진행 문서.
검증 결과: JDK/JRE 6u45 ListAndGeneratedContentTest 6건, DetailsMapRefreshIntegrationTest 15건, 레이아웃 회귀 548건 및 소스 검사 2개 파일 통과.
미해결 사항: 기능 표의 옛 메뉴 UI와 CSS 표에서 생성 자식이 명시하는 별도 표 내부 역할 등 잔여 동작.
다음 작업 번호: P35 HTML-11의 옛 컨텍스트 메뉴.

=== P35-11 처음 확정되는 문서 제목 (2026-12-12) ===
현재 작업 번호: P35-11 완료.
완료한 내용: 파서가 문서 소유권을 넘기기 전에 실제 DOM 제목을 읽어 최초 스냅샷으로 전달한다. 원문을 아직 파싱하는 스크립트가 만든 제목, 바꾼 제목, 지운 제목을 처음부터 알린다. 새 JVM에서 대화상자 준비를 알리는 제목도 즉시 확인했다.
변경 파일: ParsingPageLoader, LiveTitleTest, API 계약 및 진행 문서.
검증 결과: JDK/JRE 6u45 DialogInteractionTest 6건, LiveTitleTest 4건, XhtmlParserTest 12건 및 소스 검사 2개 파일 통과.
미해결 사항: 표 서식 내용 슬롯의 생성 자식과 기능 표의 나머지 항목.
다음 작업 번호: P35-10-e.

=== P35-10-d2b 내용 슬롯의 포인터·포커스 선택자 (2026-12-12) ===
현재 작업 번호: P35-10-d2b 및 P35-10-d 완료.
완료한 내용: 실제 내용 상자나 그 자손에 포인터가 있을 때 슬롯의 hover·active를 적용한다. 스크립트와 포인터를 통한 내부 포커스를 즉시 스타일에 전달한다. 요약, 호스트 경계 및 닫힌 슬롯의 포인터 조작을 검증했다.
변경 파일: PageInput, PagePresentation, SelectorMatcher, SimpleElementState, Document, FocusManager, DetailsSummary, HitResult, DetailsMapRefreshIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45 DetailsMapRefreshIntegrationTest 15건, PointerEventIntegrationTest 5건, PageInputTest 5건, 실제 창의 KeyboardFocusTest 5건 및 Java 소스 검사 9개 파일 통과. DialogInteractionTest 5건 통과 기록이 있고 나머지 1건의 새 JVM 단독 실행은 기존 f826b08에서도 첫 페이지의 준비 제목을 읽지 못했다. f826b08의 전체 회귀에서는 같은 시험이 통과했다.
미해결 사항: 표 서식의 생성 자식과 별도 실행의 대화상자 준비 제목 확인.
다음 작업 번호: P35-10-e.

=== P35-10-b까지 고정 소스의 전체 Maven 검증 (2026-12-12) ===
현재 작업 번호: f826b08 배포 검증 완료.
완료한 내용: 선호 스타일과 호환 시험 정정, AudioWorklet 첫 렌더링 대기 및 내용 슬롯 배치를 포함한 고정 소스를 검증했다.
변경 파일: 배포 검증 기록.
검증 결과: JDK/JRE 6u45에서 mvn -B -o verify 5,161건 통과·실패 0·건너뜀 0. 엔진 892, TLS 109, 브라우저 4,055, 비디오 41, 데스크톱 64건. 예제 빌드와 데스크톱 실행 JAR 기동을 확인했다. TLS 상대는 Zulu 25이며 두 Opus RFC 시험 자료를 사용했다.
미해결 사항: f826b08 이후 변경분의 전체 회귀를 추가로 실행한다.
다음 작업 번호: P35-10 후속.

=== P35-10-d2a 내용 슬롯의 정적 선택자 한정 (2026-12-12) ===
현재 작업 번호: P35-10-d2a 완료.
완료한 내용: 슬롯 뒤의 의사 클래스를 호스트의 선택자와 분리해 구체성과 직렬화에 반영한다. 언어·방향·정의 상태와 한 복합 선택자로 이루어진 논리 조건을 슬롯에 적용한다. 구조·범위 의사 클래스와 호스트의 열림은 슬롯 조건으로 일치하지 않는다.
변경 파일: CompoundSelector, SelectorMatcher, SelectorParser, SelectorTest, StyleResolverTest 및 진행 문서.
검증 결과: JDK/JRE 6u45의 SelectorTest 19건, StyleResolverTest 15건 및 소스 검사 5개 파일 통과.
미해결 사항: 슬롯의 포인터·포커스 상태, 표 서식의 생성 자식.
다음 작업 번호: P35-10-d2b.

=== P35-10-d1 내용 슬롯의 첫 줄·첫 글자·표식 (2026-12-12) ===
현재 작업 번호: P35-10-d1 완료.
완료한 내용: 내용 슬롯의 첫 줄과 첫 글자, 목록 항목인 슬롯의 표식을 기존 배치 경로에 연결했다. 작성자 요약의 스타일과 분리하고 닫힌 슬롯의 표식을 숨긴다.
변경 파일: DetailsSummary, BoxBuilder, FirstLine, PseudoElementLayoutTest, CssomIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45 PseudoElementLayoutTest 9건, CssomIntegrationTest 8건, FirstLineLayoutTest 7건, InitialLetterLayoutTest 4건 및 소스 검사 5개 파일 통과.
미해결 사항: 내용 슬롯에 이어지는 의사 클래스와 표의 생성 자식 배치.
다음 작업 번호: P35-10-d2.

=== P35-10-c2 ::details-content의 생성 자식 (2026-12-12) ===
현재 작업 번호: P35-10-c2 및 P35-10-c 완료.
완료한 내용: 슬롯의 ::before와 ::after를 연쇄 선택자로 읽고 각각의 구체성과 CSSOM 스타일을 계산한다. 호스트의 생성 상자와 독립적으로 그리며, 닫힌 슬롯에서 숨기고 가로 플렉스 슬롯에서 실제 자식 앞뒤에 배치한다.
변경 파일: DetailsSummary, SelectorParser, CompoundSelector, StyleResolver, ElementExtras, BoxBuilder, LayoutResult, SelectorTest, DetailsMapRefreshIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45 SelectorTest 19건, DetailsMapRefreshIntegrationTest 14건, ListAndGeneratedContentTest 5건 및 소스 검사 9개 파일 통과.
미해결 사항: 내용 슬롯의 다른 요소 기반 선택자와 표 서식에서의 생성 자식. 고정 소스 f826b08의 전체 배포 검증을 실행 중이다.
다음 작업 번호: P35-10-d.

=== P35-10-c1 ::details-content 이산 전환 검증 (2026-12-12) ===
현재 작업 번호: P35-10-c1 완료.
완료한 내용: 기존 CSS 전환 엔진에서 슬롯의 content-visibility와 opacity를 함께 진행했다. 열림 중간 이전과 닫힘 중간 이후에는 내용 상자가 존재하고, 닫힘 전환이 끝나면 사라지는 것을 시험 시계와 실제 배치 결과로 검증했다.
변경 파일: WebAnimationStyleTest 및 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 WebAnimationStyleTest 11건 및 소스 검사 1개 파일 통과.
미해결 사항: 슬롯의 연쇄 의사 요소 선택과 생성.
다음 작업 번호: P35-10-c2.

=== P35-10-b ::details-content 상자 배치 (2026-12-12) ===
현재 작업 번호: P35-10-b 완료.
완료한 내용: 첫 요약과 나머지 내용을 별도로 배치한다. 닫힌 상태에서는 기본적으로 슬롯의 자식만 숨으므로 지정한 경계와 배경이 그려진다. 일반 흐름, 플렉스·그리드, 인라인·표·contents와 작성자 표시 재정의, 기원 요소로 전달되는 포인터 및 자식 크기를 확인했다.
변경 파일: BoxBuilder, LayoutResult, DetailsMapRefreshIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 DetailsMapRefreshIntegrationTest 13건, 레이아웃 회귀 546건, Java 소스 검사 3개 파일 통과. 앞선 상자 집중 시험에서는 CssomIntegrationTest 8건도 통과했다.
미해결 사항: 연쇄 의사 요소와 콘텐츠 표시의 이산 전환을 검증한다. 제목 있는 대체 시트에 대한 기대값을 갱신한 뒤 전체 배포 검증을 다시 실행한다.
다음 작업 번호: P35-10-c.

=== P35-08 스타일시트 호환 회귀 기대값 (2026-12-12) ===
현재 작업 번호: P35-08 회귀 시험 갱신.
완료한 내용: 기존 LegacyLinkMetaTest가 제목 있는 대체 시트를 CSSOM 목록에서 제외하던 기대값을 갱신했다. 대체 시트의 비활성, 지속 시트의 활성 및 역방향 rev의 미연결을 한 시험에서 확인한다.
변경 파일: LegacyLinkMetaTest 및 진행 문서.
검증 결과: 고정 커밋 ab6ece8의 전체 검증에서 이 기존 기대값이 실패했다. 같은 실행의 AudioWorklet 수명 주기 시험은 통과했다. 갱신 이후 JDK/JRE 6u45 LegacyLinkMetaTest 2건 및 소스 검사 1개 파일을 통과했다.
미해결 사항: 갱신한 시험과 현재 구현을 포함한 배포 검증.
다음 작업 번호: P35-10-b.

=== P35-10-a ::details-content 계산 스타일 (2026-12-12) ===
현재 작업 번호: P35-10-a 완료.
완료한 내용: details 내용 슬롯의 선택자와 계산 스타일을 지원한다. 첫 작성자 summary 이외의 자식은 슬롯의 속성과 사용자 정의 속성을 상속한다. 닫힌 상태 기본값과 열림, 작성자 스타일, 일반 HTML·SVG 요소 및 DOM 선택자의 동작을 검증했다.
변경 파일: DetailsSummary, PseudoClasses, UaStyleSheet, StyleResolver, ElementExtras, CssomIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45 CssomIntegrationTest 8건, StyleResolverTest 14건, SelectorTest 19건, DetailsMapRefreshIntegrationTest 10건, ElementStatesTest 14건 및 소스 검사 6개 파일 통과.
미해결 사항: 실제 내용 상자와 포인터, 연쇄 의사 요소·전환. 공통 getComputedStyle 객체는 현재 계산 시점의 값을 보관한다.
다음 작업 번호: P35-10-b.

=== P35-09 AudioWorklet 회귀의 첫 렌더링 대기 (2026-12-12) ===
현재 작업 번호: P35-09 집중 검증 완료.
완료한 내용: AudioWorklet 수명 주기 시험은 실시간 컨텍스트가 실행 상태에 도달한 후 실제 계산 시간이 진행하는 것을 기다린다. 모듈 요청 오류와 렌더 시작 시간 초과도 시험 결과에 전달한다.
변경 파일: AudioWorkletComponentTest 및 진행 문서.
검증 결과: JDK/JRE 6u45에서 AudioWorkletComponentTest 4건을 5회 실행해 20건 통과, 소스 검사 위반 0건. 실제 청취는 사용자 합의에 따라 보류한다.
미해결 사항: 변경을 포함한 고정 소스의 전체 배포 검증.
다음 작업 번호: P35 HTML-11의 ::details-content 배치와 CSSOM.

=== P35-08-b HTML 기본 스타일과 HTTP Default-Style (2026-12-12) ===
현재 작업 번호: P35-08-b 및 P35-08 완료.
완료한 내용: 메타 요소가 문서에 삽입되면 선호 세트를 갱신하고 이미 보관 중인 CSSOM 객체에도 즉시 반영한다. 최종 응답 헤더는 수신 순서대로 적용하고 문서 메타가 이어서 갱신한다. 빈 메타, 제거와 재삽입, 스크립트 없는 화면, 리디렉션과 강제 새로고침을 확인했다.
변경 파일: Document, HtmlGenericElement, CssEngine, DocumentStyleSheets, PageSnapshot, ParsingPageLoader, NetworkPageLoader, HttpFetcher, CssomIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 CssomIntegrationTest 7건, MetaRefreshIntegrationTest 17건, MetaRefreshTest 2건, StyleSheetTest 16건 및 Java 소스 검사 9개 파일 통과.
미해결 사항: 전체 검증의 AudioWorklet 재생 시작 대기와 기능 표의 나머지 부분 구현.
다음 작업 번호: P35 AudioWorklet 회귀의 재생 시작 대기 점검.

=== P35-08-a 선호·대체 스타일시트 세트 (2026-12-12) ===
현재 작업 번호: P35-08-a 완료.
완료한 내용: 제목 없는 지속 시트와 첫 선호 제목, 같은 이름의 일반·대체 시트, 이름의 대소문자 구분을 지원한다. 대체 링크는 비동기로 읽고 CSSOM 목록에 연결하며, 수집을 다시 해도 스크립트가 바꾼 시트 객체와 비활성 상태를 유지한다.
변경 파일: Document, StyleSheet, DocumentStyleSheets, StyleSheetTest, CssomIntegrationTest 및 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 StyleSheetTest 16건, CssomIntegrationTest 5건, CssomSheetsTest 8건, CssomModelTest 6건 및 Java 소스 검사 5개 파일 통과. 고정 커밋 72f34f1의 전체 Maven은 엔진 892건·TLS 109건 통과, 브라우저 4,042건 통과와 AudioWorkletComponentTest.testTheThreadsEndWithThePage 1건 실패를 기록했다. 같은 커밋에서 그 시험을 단독으로 다시 실행해 5회 통과했다.
미해결 사항: HTML 메타·HTTP 헤더 선호 이름 처리와 전체 검증의 AudioWorklet 재생 시작 대기 점검.
다음 작업 번호: P35-08-b.

=== P35-07-c3 대화상자 beforetoggle과 전환 알림 (2026-12-12) ===
현재 작업 번호: P35-07-c3 및 P35-07 완료.
완료한 내용: 대화상자를 열거나 닫기 전 beforetoggle을 보내고, 비동기 toggle을 같은 요소의 첫·끝 상태로 합친다. 열기 취소, 닫기 진행, 모달의 중복 showModal과 show 호출, close 이벤트 순서를 검증했다.
변경 파일: ElementStates, EventHandlers, PageInput, ElementStatesTest 및 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 ElementStatesTest 14건, DialogInteractionTest 6건, ModalDialogTest 1건 및 Java 소스 검사 4개 파일 통과.
미해결 사항: 기능 표의 ::details-content, 옛 메뉴 UI 및 나머지 부분 구현 동작.
다음 작업 번호: P35 LEG-15 기본 스타일시트 세트.

=== P35-07-c2 대화상자 포커스 배치와 복원 (2026-12-12) ===
현재 작업 번호: P35-07-c2 완료.
완료한 내용: 대화상자는 표시되는 autofocus 또는 순차 포커스 후보를 선택한다. 빈 모달은 자체 포커스를 유지하고 Tab은 활성 모달 안에서 순환한다. 닫으면 이전 요소를 복원하며 비모달에서 사용자가 다른 곳으로 옮긴 포커스는 유지한다.
변경 파일: FocusManager, PageKeyboard, ElementStates, DialogInteractionTest, ElementStatesTest 및 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 DialogInteractionTest 6건, ElementStatesTest 13건 및 Java 소스 검사 5개 파일 통과.
미해결 사항: beforetoggle과 대화상자 비동기 전환 이벤트.
다음 작업 번호: P35-07-c3.

=== P35-07-c1 모달 외부의 포인터와 포커스 제한 (2026-12-12) ===
현재 작업 번호: P35-07-c1 완료.
완료한 내용: 맨 위 모달 밖 요소는 포커스와 포인터 입력에서 제외한다. 배경막의 pointer-events가 꺼진 경우와 떼는 순간 모달이 닫혀도 같은 조작의 클릭이 배경 컨트롤을 활성화하지 않는다.
변경 파일: Document, DialogState, FocusManager, HitTester, PageInput, PageKeyboard, DialogInteractionTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 DialogInteractionTest 5건, 히트·포인터·배경막 회귀 34건, 실제 창을 포함한 포커스 회귀 15건 통과. Java 소스 검사 7개 파일 위반 0건.
미해결 사항: 열 때의 포커스 배치, 모달 내부 Tab 순환, 닫을 때의 포커스 복원과 전환 이벤트.
다음 작업 번호: P35-07-c2.

=== P35-07-b2 dialog 바깥 포인터 닫기 (2026-12-12) ===
현재 작업 번호: P35-07-b2 및 P35-07-b 완료.
완료한 내용: 열린 마지막 대화상자의 바깥에서 같은 대화상자 범위의 누름·뗌을 추적하고 closedby=any이면 닫기를 요청한다. 취소, 모달 배경막, 내부에서 바깥으로 끝나는 포인터 조작 및 스크립트 없는 마크업을 확인했다.
변경 파일: Document, DialogState, PageInput, DialogInteractionTest 및 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 DialogInteractionTest 4건, 포인터 회귀 12건, Java 소스 검사 4개 파일 통과.
미해결 사항: 모달 외부 입력·포커스, 초점 이동·복원과 대화상자 전환 이벤트.
다음 작업 번호: P35-07-c1.

=== P35-07-b1 Escape와 열린 대화상자 순서 (2026-12-12) ===
현재 작업 번호: P35-07-b1 완료.
완료한 내용: 연결된 열린 대화상자를 열림 순서로 유지한다. Escape는 문서의 마지막 대화상자의 닫기 정책과 DOM 키 및 cancel 취소를 적용한다. 스크립트 없는 마크업에서도 동작한다.
변경 파일: Document, DialogState, HtmlGenericElement, PageInput, PageKeyboard, PageScripts, WindowGlobals, ElementStates, DialogInteractionTest 및 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 DialogInteractionTest 2건과 Java 소스 검사 9개 파일 통과.
미해결 사항: 바깥 포인터 닫기, 모달 외부 입력·포커스 및 전환 이벤트.
다음 작업 번호: P35-07-b2.

=== P35-05-b까지 고정 소스의 전체 Maven 검증 (2026-12-12) ===
현재 작업 번호: 4e5c941 배포 검증 완료.
완료한 내용: 해당 커밋의 고정 파일 집합에서 선택 비디오 및 자막, 브라우저, TLS, 예제와 데스크톱 실행 JAR를 검증했다.
변경 파일: 배포 검증 기록.
검증 결과: JDK/JRE 6u45의 mvn -B -o verify 5,138건 통과·실패 0·건너뜀 0. 엔진 892, TLS 109, 브라우저 4,032, 비디오 41, 데스크톱 64건이며 예제 및 데스크톱 JAR 기동을 통과했다. TLS 상대는 Zulu 25이고 두 Opus RFC 시험 자료를 사용했다.
미해결 사항: 4e5c941 이후의 P35-06과 P35-07은 개별 집중 시험을 적용하고 이후 전체 검증에 포함한다.
다음 작업 번호: P35의 dialog 호환성 후속.

=== P35-07-a dialog.requestClose와 closedBy (2026-12-12) ===
현재 작업 번호: P35-07-a 완료.
완료한 내용: requestClose가 취소할 수 있는 신뢰 cancel을 전달한 뒤 공통 close 경로를 이용한다. 반환값과 비동기 close 알림을 처리한다. closedBy는 작성자 값을 반영하고 모달·비모달의 계산 기본값을 반환한다.
변경 파일: ElementStates, ElementStatesTest, 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 ElementStatesTest 12건 및 Java 소스 검사 2개 파일 통과.
미해결 사항: 사용자 Escape·바깥 클릭, 모달 외부의 입력·포커스 및 전환 이벤트.
다음 작업 번호: P35-07-b1.

=== P35-06-b details ToggleEvent 상태와 합치기 (2026-12-12) ===
현재 작업 번호: P35-06-b 및 P35-06 완료.
완료한 내용: details 열림이 바뀌면 ToggleEvent에 첫 이전 상태와 마지막 상태를 담는다. 같은 요소의 예약은 갱신해 순서를 유지한다. 분리한 요소의 알림과 리스너 안의 새로운 전환, JS 생성자와 초기화 사전을 지원한다.
변경 파일: ToggleEvent, DomInterfaces, ElementStates, PageScripts, WindowGlobals, ElementStatesTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 ElementStatesTest 10건, DetailsMapRefreshIntegrationTest 10건, DomBindingTest 13건 통과. Java 소스 검사 6개 파일 위반 0건.
미해결 사항: dialog의 닫힘 요청 정책과 바깥 문서의 비활성 상태, details-content 스타일 등 기능 표 잔여 동작.
다음 작업 번호: P35 HTML-11 dialog 사용자 닫힘 요청.

=== P35-06-a details 배타적 이름 그룹 (2026-12-12) ===
현재 작업 번호: P35-06-a 완료.
완료한 내용: 동일 트리의 동일한 비어 있지 않은 이름에서 열림을 하나로 제한한다. 기존 항목의 열기는 이전 항목을 닫고 이미 열린 항목을 삽입·이동하거나 이름을 바꾸면 목적지의 기존 열림을 우선한다.
변경 파일: DetailsGroup, HtmlGenericElement, Node, DetailsMapRefreshIntegrationTest, 기능·진행 문서.
검증 결과: JDK/JRE 6u45 DetailsMapRefreshIntegrationTest 10건, DOM 회귀 162건, 소스 검사 4개 파일 통과.
미해결 사항: toggle의 상태 정보와 태스크 합치기.
다음 작업 번호: P35-06-b.

=== P35-05-b 브라우저의 기본 details 요약 (2026-12-12) ===
현재 작업 번호: P35-05-b 및 P35-05 완료.
완료한 내용: 작성자 요약이 없으면 열림 표식과 Details 문구를 블록·플렉스·그리드에서 표시한다. 합성 요약은 DOM 자식과 geometry·innerText 조회에 들어가지 않으며, 해당 요약의 포인터와 키 입력, 취소 여부에 맞춰 열림을 바꾼다.
변경 파일: DetailsSummary, FocusManager, PageInput, PageKeyboard, BoxBuilder, LayoutBox, HitResult, DetailsMapRefreshIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 DetailsMapRefreshIntegrationTest 8건과 레이아웃 회귀 546건 통과. Java 소스 검사 8개 파일 위반 0건.
미해결 사항: details 이름 그룹의 상호 배타적 열림 및 ::details-content 스타일. 기능 표의 다른 호환성 동작이 남아 있다.
다음 작업 번호: P35 HTML-11 details 이름 그룹.

=== P35-04-b 자막 전송 시험의 Maven 모듈 배치 (2026-12-12) ===
현재 작업 번호: P35-04-b의 회귀 배치 정정.
완료한 내용: 진행 중인 WebVTT 전송 취소는 공통 미디어 경로를 대상으로 브라우저 모듈에서 검증한다. 선택 비디오 모듈에는 실제 자막 그리기 검증을 둔다.
변경 파일: TextTrackIntegrationTest, WebmSwingTest 및 진행 문서.
검증 결과: 고정 소스 8995f82의 전체 Maven에서 엔진 892건, TLS 109건, 브라우저 4,026건 통과. 비디오 시험 컴파일은 브라우저 전용 TestHttpServer를 참조해 실패했다. 두 시험 파일을 이동한 뒤 JRE 6u45 TextTrackIntegrationTest 3건과 소스 검사 2개 파일이 통과했다.
미해결 사항: 옮긴 시험을 포함해 Maven 비디오 컴파일과 검증을 다시 확인한다.
다음 작업 번호: P35-05-b.

=== P35-05-a 작성자 summary의 키보드와 자식 조작 (2026-12-12) ===
현재 작업 번호: P35-05-a 완료.
완료한 내용: 첫 작성자 요약을 Tab으로 선택하고 Enter와 Space로 전환한다. 키 또는 합성 클릭의 취소, 후속 요약의 포커스·동작 차이, 자식 링크와 버튼의 독립된 클릭을 확인했다.
변경 파일: DetailsSummary, FormActivation, FocusManager, PageKeyboard, DetailsMapRefreshIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 DetailsMapRefreshIntegrationTest 5건, 포커스 회귀 14건 통과. 포커스 회귀에서 실제 창 시험 한 건은 헤드리스 실행으로 건너뛰었다. 소스 검사 5개 파일 위반 0건.
미해결 사항: 작성자 요약이 없는 경우의 사용자 에이전트 요약 상자.
다음 작업 번호: P35-05-b.

=== P35-04-b 스크립트를 끈 문서의 WebVTT 자막 (2026-12-12) ===
현재 작업 번호: P35-04-b와 P35-04 가로 자막 범위 완료.
완료한 내용: 공통 텍스트 트랙을 스크립트 없는 문서에서 로드하고 활성 자막을 그린다. 페이지를 떠나면 진행 트랙 전송과 화면을 정리한다. 시험 중 발견한 JRE 6 글꼴 충돌은 글리프 기반 배치로 고쳤다.
변경 파일: PageAudio, PageView, HtmlPageDocument, ParsingPageLoader, MediaElements, TextTracks, UnscriptedMedia, VttCaption, WebmSwingTest와 자막 자료, 기능·진행 문서.
검증 결과: JDK/JRE 6u45에서 WebmSwingTest 13건을 다섯 번 반복해 통과했다. 텍스트 트랙 18건과 미디어 상태 25건도 통과했다. 소스 검사 9개 파일 위반 0건.
미해결 사항: 세로 자막, WebVTT 영역·루비·사용자 스타일, 인밴드 트랙과 다른 호환성 작업. 64a6b4e 배포 시도는 이미 컴파일된 브라우저에 작업 중 추가한 자막 시험이 섞여 비디오 두 건이 실패했다. 동일 파일 집합의 전체 배포를 별도로 재실행한다.
다음 작업 번호: P35 HTML-11의 기본 summary와 활성화 동작.

=== P35-04-a WebVTT 가로 자막의 영상 그리기 (2026-12-12) ===
현재 작업 번호: P35-04-a 완료.
완료한 내용: 영상 합성에 활성 표시 cue를 연결했다. 가로 자막 상자의 위치·너비·줄·정렬, 기본 글꼴과 배경, 굵게·기울임·밑줄을 처리한다. 일시정지 중 텍스트·배치 변경과 숨김, 탐색 후 cue가 사라지는 화면을 검증했다.
변경 파일: MediaControlSource, PageResources, MediaElements, TextTracks, TextTrackCueValue, TextTrackBindings, DisplayListBuilder, DisplayCommands, VttCaption, WebmSwingTest, 자막 시험 자료 및 기능 문서.
검증 결과: JDK/JRE 6u45의 WebmSwingTest 11건, 브라우저 텍스트 트랙 시험 18건 통과. Java 소스 검사 10개 파일 위반 0건.
미해결 사항: 스크립트 없는 문서의 자막, 세로 자막, WebVTT 영역·루비·사용자 스타일 및 인밴드 트랙.
다음 작업 번호: P35-04-b.

=== P35-03 HTTP Refresh 응답 헤더 (2026-12-12) ===
현재 작업 번호: P35-03 완료.
완료한 내용: 최종 HTTP 응답의 Refresh로 문서 로드 뒤 이력 항목을 교체한다. 응답 URL 기준 주소, 선언적 이동 우선순위, 샌드박스 안의 자체 프레임 갱신, 탐색 시 타이머 취소를 처리한다.
변경 파일: MetaRefresh, NetworkPageLoader, PageSnapshot, ParsingPageLoader, HtmlPageDocument, PageScripts, MetaRefreshIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45에서 헤더 사례 7건을 포함한 MetaRefreshIntegrationTest 17건, MetaRefreshTest 2건과 혼합 문서 갱신 1건이 통과했다. 소스 검사 7개 파일 위반 0건.
미해결 사항: LEG-15의 default-style과 기능 표의 다른 잔여 동작. set-cookie 프라그마 무시는 HTML 규격에 따른다.
다음 작업 번호: P35의 VID-02 영상 자막 합성.

=== P34-04-b AV1·VP9 선택 CPU 비디오 전체 배포 검증 (2026-12-12) ===
현재 작업 번호: P34의 선정 범위 완료.
완료한 내용: 선택 비디오 JAR에서 두 코덱의 키·인터 프레임, 탐색, 숨은 참조, 음성 시간축 및 미지원 대체 표시를 검증했다. 다중 타일 열과 두 타일 행의 참조 출력도 확인했다.
변경 파일: P34 체크리스트, 기능·검증 문서, VP9 타일 행 시험 자료와 Vp9PacketTest.
검증 결과: 4186e5f 비디오 소스의 JRE 6u45 전체 Maven 5,114건 통과·실패 0·건너뜀 0. 예제와 데스크톱 실행 JAR 기동, JDK 6 JAR의 선택 공급자 분리를 확인했다. 별도 다중 타일 집중 시험 2건 통과. 소스 검사 4,939개 파일 위반 0건.
미해결 사항: 영상 형식과 리소스 제약은 VID-03에 있다. 기능 표 §13·14의 HTML·DOM·CSS·미디어 호환성 작업과 사용자 실제 청취는 구분해 남아 있다.
다음 작업 번호: P35의 기능 표 잔여 동작.

=== P35-02 이미지 제출 버튼 크기와 기본 동작 (2026-12-12) ===
현재 작업 번호: P35-02 완료.
완료한 내용: 이미지 제출 버튼의 표시·고유 크기 IDL, 패딩 제외 클릭 좌표, 실패·키보드·스크립트 활성화 원점을 처리한다.
변경 파일: FormHost, HtmlInputElement, PageFormHost, PagePresentation, PageKeyboard, FormBindings, FormBindingsMembers, ImageButtonIntegrationTest와 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 ImageButtonIntegrationTest 8건 및 ImagePaintTest 8건 통과. CSS와 고유 크기, 크기 속성 쓰기, 실패, 실제 키 리스너와 클릭·제출을 검증했다.
미해결 사항: 기능 표 §13·14의 다른 부분 구현 항목. 실제 청취는 사용자 확인으로 남긴다.
다음 작업 번호: P35의 LEG-15 HTTP Refresh 헤더.

=== P35-01 이미지 제출 버튼 리소스와 그리기 (2026-12-12) ===
현재 작업 번호: P35-01 완료. 기능 표의 나머지 범위가 남아 있다.
완료한 내용: 이미지 제출 버튼의 그림 로드·자연 크기·디코딩 화소·실패 안내, 속성 변경 및 로드·오류 이벤트의 순서를 기존 폼 경로와 연결했다.
변경 파일: ImageSelection, ImageLookup, ImageReplacedResolver, ControlSizes, DisplayListBuilder, ImageLoads, ImageButtonIntegrationTest, ImagePaintTest 및 기능·진행 문서.
검증 결과: JDK/JRE 6u45의 이미지 통합·그리기 시험 12건 통과. Java 소스 검사 8개 파일 위반 0건.
미해결 사항: 실패한 이미지 버튼의 좌표 기본값과 이미지 입력 너비·높이 IDL, 기능 표의 잔여 동작.
다음 작업 번호: P35의 남은 LEG-14 동작.

=== P34-02-c2-b3-f VP9 비병렬 확률 적응과 음성 재생 (2026-12-12) ===
현재 작업 번호: P34-02-c2-b3-f, P34-02-c2-c3-b2, P34-02-c3-d2-b 및 P34-03-b4 완료.
완료한 내용: VP9의 계수·모드·움직임 분기 관측치로 비병렬 확률을 적응시키고 다음 프레임에 넘긴다. 부호화된 복합·서브블록 예측, 손상 이후 독립 접근과 VP9·Opus 시간축을 검증했다.
변경 파일: Vp9ProbabilityCounts, Vp9BoolDecoder, Vp9CompressedHeader, Vp9DefaultProbabilities, Vp9TileSyntax, Vp9CoefficientToken, Vp9MotionVector, Vp9VideoTile, Vp9VideoFrames, Vp9Picture 및 VP9 시험 자료와 문서.
검증 결과: JDK/JRE 6u45의 비디오 모듈 시험 37건 통과. libvpx 비병렬 스트림 18화면의 186,624표본이 일치했다. 손상 타일 뒤의 새 키 구간과 VP9·Opus PCM·시간축·출력 해제를 확인했다.
미해결 사항: 현재 소스의 전체 Maven 배포와 JAR 분리 검증. 복수 타일 행의 독립 입력은 확보하지 못했다.
다음 작업 번호: P34-04.

=== P34-02-c2-b3-e VP9 세그먼트 맵과 양자화·필터 (2026-12-12) ===
현재 작업 번호: P34-02-c2-b3-e 완료. P34-02-c2-b3-f 진행 예정.
완료한 내용: 세그먼트 맵과 시간 예측, 양자화 및 필터 조정, 명시 참조와 스킵 특성의 파싱·타일 적용을 연결했다.
변경 파일: Vp9Segments, Vp9FrameHeader, Vp9BlockMode, Vp9VideoTile, Vp9Picture, Vp9LoopFilter, Vp9VideoFrames, 세그먼트 시험 자료와 사용·진행 문서.
검증 결과: JRE 6u45의 VP9 시험 26건 통과. libvpx의 AQ 1과 3 입력 20화면에서 맵 유지·시간 예측 및 213,120표본이 일치했다. Java 소스 32개 파일 위반 0건.
미해결 사항: 비병렬 확률 적응, 타일 행 다수의 독립 출력, 전체 P34 배포.
다음 작업 번호: P34-02-c2-b3-f.

=== P34-02-c2-b3-d VP9 다중 타일의 경계와 화면 복원 (2026-12-12) ===
현재 작업 번호: P34-02-c2-b3-d 완료. P34-02-c2-b3 진행 중.
완료한 내용: 타일별 독립 산술 구간의 끝, 타일 열의 인트라·움직임 예측 경계와 앞 행에서 이어지는 위쪽 문맥을 처리한다.
변경 파일: Vp9VideoTile, Vp9FrameHeader, Vp9VideoFrames, Vp9Picture, Vp9MotionCandidates, Vp9IntraPredictor, Vp9PacketTest, 두 열의 libvpx 자료와 사용·진행 문서.
검증 결과: JDK/JRE 6u45에서 두 타일 열을 가진 528×258 키·인터 프레임 네 개의 817,344표본이 일치했다. 범위를 넘은 타일 크기는 오류로 처리했다.
미해결 사항: 타일 행이 여러 개인 독립 출력 자료, 세그먼트, 비병렬 확률 적응 및 전체 배포 확인.
다음 작업 번호: P34-02-c2-b3의 세그먼트 정보 및 확률 적응.

=== P34-03-b3 VP9 인터·슈퍼프레임 재생과 탐색 (2026-12-12) ===
현재 작업 번호: P34-03-b3 완료. P34-02, P34-03과 P34-04 진행 중.
완료한 내용: VP9 선택 공급자가 WebM 키 플래그와 참조 슬롯을 확인한다. 키 구간에서 확률과 화면의 상태를 복원하고 숨은 슈퍼프레임 구성원과 기존 참조 표시를 처리한다.
변경 파일: Vp9VideoFrames, Vp9Picture, WebmVp9Video, WebmVideoProvider 관련 계약, Vp9PacketTest, WebmSwingTest, 숨은 화면과 Profile 2 입력, 사용·진행 문서.
검증 결과: JRE 6u45의 비디오 모듈 Maven verify 32건 통과, 비디오 Java 소스 31개 파일 위반 0건. libvpx의 두 시퀀스 72개 표시 화면의 460,800표본이 일치했다. 두 키 구간의 순방향·역방향 Swing 탐색과 Profile 2 다음의 AV1 선택을 확인했다.
미해결 사항: VP9 다중 타일, 세그먼트 및 비병렬 확률 적응 검증과 전체 P34 배포 확인.
다음 작업 번호: P34-02-c2-b3의 타일 경계, 세그먼트 및 프레임 간 확률 문맥.

=== P34-02-c2-c3-b1 및 P34-02-c3-d2-a VP9 인터 타일과 참조 화면 복원 (2026-12-12) ===
현재 작업 번호: P34-02-c2-c3-b1 및 P34-02-c3-d2-a 완료.
완료한 내용: 현재 이웃과 이전 화면의 참조 벡터, 서브블록 예측, 인터 잔차 및 루프 필터를 한 복호 경로에서 처리한다.
변경 파일: Vp9MotionCandidates, Vp9VideoTile, Vp9Picture, Vp9LoopFilter, Vp9FrameHeader, Vp9PacketTest와 libvpx 출력 자료 및 진행 문서.
검증 결과: JDK/JRE 6u45에서 libvpx의 64×48 키·인터 프레임 30개를 부호화 순서대로 복호해 138,240표본이 일치했다. 비디오 Java 소스 검사에 위반이 없다.
미해결 사항: WebM 탐색에 디코더 상태를 연결하고 숨은 슈퍼프레임·복합 참조·비병렬 확률 적응·세그먼트·다중 타일을 별도로 검증해야 한다.
다음 작업 번호: P34-03-b의 인터 영상과 슈퍼프레임 탐색.

=== P34-02-c2-b3-c VP9 인터 블록 참조와 모드 문맥 (2026-12-11) ===
현재 작업 번호: P34-02-c2-b3-c 완료. 인터 타일 연결 진행 중.
완료한 내용: 인트라 모드 정보와 인터 플래그·스킵·변환 크기의 공통 블록 정보를 분리해 읽는다. 단일·복합 참조, 부호 편향에 따른 참조 순서, 인터 예측 및 보간 모드의 산술 분기를 구현했다.
변경 파일: Vp9BlockMode, Vp9InterReferences, Vp9TileSyntax, Vp9IntraTile, Vp9IntraFrame, Vp9IntraLoopFilter, Vp9PacketTest와 진행 문서.
검증 결과: JDK/JRE 6u45의 집중 VP9 시험 20건 통과. 이웃 유무와 인트라·단일·복합 조합에 따른 문맥과 고정 참조 순서를 확인했다. VP9 Java 소스 검사 22개 파일 위반 0건.
미해결 사항: 이웃 및 이전 화면 움직임 후보, 실제 연속 타일과 화면 복원, 참조 상태 갱신 및 전체 시퀀스 재생.
다음 작업 번호: P34-02-c2-c3-b 및 P34-02-c3-d2.

=== P34-02-c3-d1 VP9 참조 평면 부분 화소 보간 (2026-12-11) ===
현재 작업 번호: P34-02-c3-d1 완료. 인터 복원 P34-02-c3-d 진행 중.
완료한 내용: VP9의 참조 배율, 휘도·색차 움직임 벡터 변환과 경계 확장, 네 계열의 8탭 보간 및 두 참조의 평균을 구현했다.
변경 파일: Vp9InterPredictor, filters.dat, tools/vp9probgen, Vp9PacketTest, AGENTS.md 및 진행 문서.
검증 결과: JDK/JRE 6u45의 집중 VP9 시험 19건 통과. 네 종류의 두 축 보간 출력, 참조 화면 경계, 색차 분수 위치, 잘못된 배율과 평균을 검증했다. 규격 자료 재생성으로 기존 확률·주사·양자화 파일이 유지됨을 확인했고 소스 검사 28개 파일 위반 0건.
미해결 사항: 실제 인터 타일의 참조·모드·벡터 선택, 잔차/필터 적용과 참조 상태 갱신 및 전체 시퀀스 재생.
다음 작업 번호: P34-02-c2-b3의 인터 타일 모드·참조 문맥 및 P34-02-c3-d2.

=== P34-02-c2-c3-a VP9 움직임 벡터 차이와 인터 헤더 (2026-12-11) ===
현재 작업 번호: P34-02-c2-c3-a 완료. P34-02-c2 인터 타일 진행 중.
완료한 내용: NEWMV에 쓰는 차이의 행·열 분기, 부호·등급·정수부·소수부, 정밀도 제한과 합산을 구현했다. 비압축 헤더에서 참조 슬롯·부호 편향·프레임 문맥·보간 선택을 보관한다.
변경 파일: Vp9MotionVector, Vp9FrameHeader, Vp9PacketTest, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: JDK/JRE 6u45의 VP9 시험 18건 통과. 1/4·1/8 정밀도, 부호와 두 등급, 0 벡터와 범위 오류를 검증했다. libvpx WebM의 첫 인터 패킷에서 ffmpeg trace_headers의 슬롯·확률 문맥·보간을 대조했다. Java 소스 3개 파일 위반 0건.
미해결 사항: 참조 후보·벡터 선택, 인터 보간·화면 복원, 참조 상태와 슈퍼프레임 재생.
다음 작업 번호: P34-02-c2-c3-b 및 P34-02-c3-d의 참조 보간.

=== P34-02-c3-c 및 P34-03-b2 VP9 인트라 경계 필터와 손실 키 프레임 재생 (2026-12-11) ===
현재 작업 번호: P34-02-c3-c와 P34-03-b2 완료. P34-02-c3과 P34-03-b 진행 중.
완료한 내용: 8비트 인트라 루프 필터의 경계·강도를 타일에서 받은 변환과 블록 배치에 적용한다. 선택 공급자에서 손실 독립 키 프레임의 WebM 화면·탐색을 연결했다.
변경 파일: Vp9IntraLoopFilter, Vp9FrameHeader, Vp9IntraFrame, Vp9IntraTile, Vp9IntraBlockMode, Vp9IntraVideoFrames, WebmVp9Video, WebmVideoProvider, VP9 프레임과 Swing 시험, 사용자·진행 문서.
검증 결과: JRE 6u45의 비디오 모듈 Maven verify에서 25건 통과. 루프 필터를 사용한 키 프레임 네 개의 26,436표본이 libvpx와 일치했다. 홀수 모드 정보 격자의 82×70 클립에서 Swing 표시 및 탐색을 검증했다. 비디오 Java 소스 27개 파일 검사 위반 0건.
미해결 사항: VP9 인터 모드·움직임 벡터·참조 복원과 슈퍼프레임, 전체 P34 배포 검증.
다음 작업 번호: P34-02-c2의 인터 타일 구문과 프레임 간 확률 문맥.

=== P34-02-c3-b VP9 손실 인트라 역변환 (2026-12-11) ===
현재 작업 번호: P34-02-c3-b 완료. P34-02-c3 진행 중.
완료한 내용: 8비트 DC·AC 역양자화, 4·8·16·32점 고정소수점 역 DCT 및 4·8·16점 역 ADST를 인트라 화면에 적용했다. 기존 무손실 WHT도 같은 평면 처리 경로를 사용한다.
변경 파일: Vp9IntraFrame, Vp9FrameHeader, Vp9Quantizers, Vp9InverseTransform, Vp9IntraVideoFrames, Vp9PacketTest, 손실 인트라 시험 자료, tools/vp9probgen 및 진행 문서.
검증 결과: JDK/JRE 6u45의 집중 VP9 시험 15건 통과. libvpx 무손실 4,608표본과 루프 필터를 끈 손실 9,216표본이 일치했다. vp9 관련 Java 소스 검사 19개 파일, 위반 0건.
미해결 사항: 필터 강도가 있는 손실 프레임 및 인터 참조, 슈퍼프레임 재생, 확장된 배포 검증.
다음 작업 번호: P34-02-c3-c 인트라 루프 필터.

=== P34-03-b1 VP9 무손실 키 프레임 WebM의 Swing 재생 (2026-12-11) ===
현재 작업 번호: P34-03-b1 완료. P34-03-b 및 P34-04 진행 중.
완료한 내용: 무손실 독립 키 프레임만 가진 VP9 Profile 0 WebM을 선택 모듈의 화면·시각·탐색에 연결했다. AV1과 VP9가 패킷 색인과 미디어 시간축을 공유한다.
변경 파일: WebmVideoIndex, WebmPictures, WebmAv1Video, WebmVp9Video, WebmVideoProvider, WebmVideoSource, Vp9IntraVideoFrames, Vp9FrameHeader, WebmSwingTest 및 사용·검증 문서.
검증 결과: mvn -B -o -pl video -am verify -Dtest.filter=org.duckdns.hjow.swingwebpanel.video. 에서 JRE 6u45의 비디오 모듈 22건 통과. VP9의 화면 표시, 탐색과 미지원 입력의 다음 후보 선택을 확인했다.
미해결 사항: 손실·인터 VP9 복호 및 루프 필터, 슈퍼프레임 재생, 확장된 배포 검증.
다음 작업 번호: P34-02-c3의 손실·인터 복원.

=== P34-02-c3-a VP9 무손실 인트라 픽셀 및 P34-04-a AV1 배포 (2026-12-11) ===
현재 작업 번호: P34-02-c2-c2-b, P34-02-c3-a 및 P34-04-a 완료.
완료한 내용: 단일 타일 VP9 인트라 구문을 끝까지 읽고 무손실 프레임을 세 평면으로 복원했다. 선택 AV1 재생이 포함된 전체 배포를 별도로 검증했다.
변경 파일: Vp9FrameHeader, Vp9IntraTile, Vp9IntraPredictor, Vp9LosslessFrame, Vp9PacketTest, VP9 시험 자료, AGENTS.md, docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/video.md.
검증 결과: 전체 Maven 5,096건 및 데스크톱 JAR 기동 통과. JRE 6u45의 후속 집중 시험 13건에서 두 무손실 키 프레임의 4,608표본이 libvpx와 같았다. 두 손실 키 프레임의 구문과 잘린 타일도 확인했다.
미해결 사항: VP9 손실·인터 프레임 및 영상 초깃값·움직임 벡터·역변환·루프 필터, VP9의 HTML/Swing 재생.
다음 작업 번호: P34-03-b의 무손실 인트라 연결 및 P34-02-c3의 손실·인터 복원.

=== P34-02-c2-c2-a VP9 변환 블록의 계수 주사 (2026-12-11) ===
현재 작업 번호: P34-02-c2-c2-a 완료. P34-02-c2-c2 진행 중.
완료한 내용: VP9의 4·8·16·32 변환 주사, 계수 대역과 이웃 에너지 문맥으로 양자화 계수를 공간 위치에 복원한다. Java 6 추출 도구에 변환 주사 순열을 추가했다.
변경 파일: Vp9TransformCoefficients, Vp9PacketTest, scans.dat, tools/vp9probgen, .gitattributes, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: JDK/JRE 6u45 VP9 시험 11건 통과. 행·열·기본 주사 계수 위치, 0 뒤의 계수와 종료 위치를 확인했다.
미해결 사항: 실제 타일의 색면별 변환 순회와 이웃 문맥, 계수 역양자화와 화소 복원, 움직임 벡터 및 VP9 재생.
다음 작업 번호: P34-02-c2-c2 타일 잔차 연결.

=== P34-02-c2-c1 VP9 변환 계수 토큰 (2026-12-11) ===
현재 작업 번호: P34-02-c2-c1 완료. P34-02-c2-c 진행 중.
완료한 내용: VP9 부호 있는 계수 토큰과 블록 종료, 크기 분류, 문맥 에너지 분류를 읽는다. Java 6 도구에서 규격의 파레토 확률 표를 생성한다.
변경 파일: Vp9CoefficientToken, Vp9DefaultProbabilities, probabilities.dat, Vp9PacketTest, tools/vp9probgen, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: JDK/JRE 6u45 VP9 회귀 10건 통과. 고정 산술 부호의 종료·0·부호 있는 크기 및 분류 추가 비트를 확인했다.
미해결 사항: 계수 주사·잔차 타일과 모드·움직임 벡터의 통합, VP9 화면 복원과 재생.
다음 작업 번호: P34-02-c2-c2와 P34-02-c2-b3의 모드 문맥.

=== P34-02-c2-b3-b VP9 비분할 세그먼트의 인트라 모드 구문 (2026-12-11) ===
현재 작업 번호: P34-02-c2-b3-b 완료. P34-02-c2-b3 진행 중.
완료한 내용: 세그먼트 기능이 꺼진 인트라 블록에서 상·좌 스킵과 변환 문맥, 전체 블록 및 서브블록 휘도·색차 모드를 읽는다.
변경 파일: Vp9IntraBlockMode, Vp9TileSyntax, Vp9PacketTest, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: JDK/JRE 6u45 VP9 회귀 9건 통과. 명시 스킵, 직사각형의 고정 변환 상한, 상단 블록이 있는 선택 변환, 4×8 서브블록 모드 사례를 확인했다.
미해결 사항: 실제 타일의 모든 모드와 잔차, 세그먼트, 참조 및 확률 문맥의 프레임 간 적용과 화소 복원.
다음 작업 번호: P34-02-c2-b3의 세그먼트와 모드 문맥 연결 및 P34-02-c2-c 잔차.

=== P34-02-c2-b3-a VP9 타일 분할 순회 (2026-12-11) ===
현재 작업 번호: P34-02-c2-b3-a 완료. P34-02-c2-b3 진행 중.
완료한 내용: VP9 슈퍼블록을 타일 순서대로 분할하고 상·좌 블록 분할 문맥을 갱신한다. 각 잎의 모드와 잔차를 같은 엔트로피 스트림에서 먼저 처리할 수 있게 했다.
변경 파일: Vp9TilePartitions, Vp9PacketTest, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: JDK/JRE 6u45 VP9 시험 8건 통과. 합성 72×72 타일의 네 잎의 위치·크기와 각 잎의 모드 판독 순서를 확인했다.
미해결 사항: 블록별 모드 문맥과 변환·계수·움직임 벡터를 연결해 실제 VP9 타일을 해독해야 한다.
다음 작업 번호: P34-02-c2-b3의 블록 모드 및 연결.

=== P34-04-a Web Audio 배포 회귀의 장치 준비 대기 (2026-12-11) ===
현재 작업 번호: P34-04-a 진행 중.
완료한 내용: Web Audio 회귀의 실제 출력 초기화와 페이지 스레드의 수명을 재현했다. 고정 지연 대신 재생 시각 진전과 해당 페이지가 시작한 스레드의 종료를 검증하도록 고쳤다.
변경 파일: WebAudioComponentTest, WebAudioOutputComponentTest, OutputRenderDriverTest, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: 첫 전체 실행에서 브라우저 3,997건 통과, Web Audio 3건 실패, Opus 원본 12건 건너뜀. 변경 전 배포 ef18a48에서도 장치 진행과 스레드 수 실패를 재현했다. JRE 6u45의 수정한 집중 Web Audio 회귀 25건이 통과했다.
미해결 사항: 독립 TLS 서버 및 Opus 원본을 넣은 전체 배포 재실행, VP9 타일·화소 복원과 브라우저 재생.
다음 작업 번호: P34-02-c2-b3 및 P34-04-a 전체 재검증.

=== P34-02-c2-b2 VP9 타일 분할·인트라 예측 모드 구문 (2026-12-11) ===
현재 작업 번호: P34-02-c2-b2 완료. P34-02-c2-b 진행 중.
완료한 내용: VP9 분할 트리의 프레임 경계 분기와 인트라 휘도·색차 모드 트리를 읽는다. 키·인터 확률 문맥 선택을 연결했다.
변경 파일: Vp9TileSyntax, Vp9PacketTest, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: JDK/JRE 6u45에서 VP9 시험 7건 통과. 시험 산술 부호에서 네 분할 결과와 DC·TrueMotion 모드를 확인했다.
미해결 사항: 실제 타일의 블록 순회와 이웃 문맥, 세그먼트·스킵·변환 및 인터의 완전한 구문, 화소 복원과 VP9 재생.
다음 작업 번호: P34-02-c2-b3.

=== P34-02-c2-b1 VP9 규격의 기본 확률 표 (2026-12-11) ===
현재 작업 번호: P34-02-c2-b1 완료. P34-02-c2-b 진행 중.
완료한 내용: VP9 v0.7의 기본 확률 표를 Java 6 도구로 추출하고 압축 헤더 읽기 및 타일에서 사용할 키 프레임 분할·휘도·색차 확률 조회에 연결했다.
변경 파일: tools/vp9probgen, Vp9DefaultProbabilities, probabilities.dat, Vp9PacketTest, .gitattributes, AGENTS.md, docs/{ARCHITECTURE,PROGRESS}.md, docs/progress/video.md.
검증 결과: JDK/JRE 6u45에서 표 생성 성공. 규격 표의 그룹 순서, 확률 문맥 사본 및 libvpx 압축 헤더를 포함해 VP9 회귀 6건 통과. sourcecheck 위반 0건.
미해결 사항: 타일 분할과 모드의 순회 및 확률 문맥 적응, 계수 및 움직임 벡터, 화소 복원과 VP9 재생.
다음 작업 번호: P34-02-c2-b의 타일 구문.

=== P34-02-c2-a VP9 Boolean 복호와 압축 헤더 (2026-12-11) ===
현재 작업 번호: P34-02-c2-a 완료. P34-02-c2 진행 중.
완료한 내용: VP9 Boolean 파티션을 범위 안에서 해독하고 압축 헤더의 변환·참조 모드와 확률 갱신을 적용한다.
변경 파일: Vp9BoolDecoder, Vp9CompressedHeader, Vp9FrameHeader, Vp9PacketTest, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: JDK 6u45 javac와 JRE 6u45 TestRunner로 VP9 시험 5건 통과. libvpx 헤더 30개, 압축 파티션 손상·절단, 확률 역매핑과 입력 문맥 보존을 확인했다.
미해결 사항: 기본 확률 문맥과 타일의 분할·모드·계수·움직임 벡터, 픽셀 복원 및 브라우저 연동.
다음 작업 번호: P34-02-c2-b.

=== P34-02-c1 VP9 프레임 경계와 비압축 헤더 (2026-12-11) ===
현재 작업 번호: P34-02-c1 완료. P34-02-c 진행 중.
완료한 내용: VP9 Profile 0 패킷과 슈퍼프레임 범위, 키·인터·기존 프레임 표시의 비압축 헤더, 타일 범위와 참조 슬롯 크기 갱신을 구현했다.
변경 파일: video/vp9의 Vp9Packet, Vp9Bits, Vp9FrameHeader와 Vp9PacketTest, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: mvn -B -o -pl video -am test -Dtest.filter=Vp9에서 JRE 6u45 시험 3건 통과. libvpx WebM 30개 패킷, 임의 접근 지점의 새 참조 표 및 잘린 헤더·없는 참조·슈퍼프레임 길이 오류를 확인했다. sourcecheck 위반 0건.
미해결 사항: 압축 헤더와 타일의 엔트로피, 예측과 실제 픽셀 복원 및 VP9 재생.
다음 작업 번호: P34-02-c2-a.

=== P34-03-a AV1 WebM 선택 모듈의 브라우저 연동 (2026-12-11) ===
현재 작업 번호: P34-03-a 완료.
완료한 내용: SwingWebPanel의 선택 설정, HTMLVideoElement의 리소스 선택과 상태, Swing 영상·컨트롤, 기존 WebM 음성 출력과 공유 시간축을 연결했다.
변경 파일: 브라우저 미디어·렌더링 연동, video 모듈의 공급자·결합 시간축·시험, AGENTS.md, 사용자·구조·계약·기능·진행 문서, sourcecheck 문서.
검증 결과: JRE 6u45에서 별도 영상 JAR를 사용한 Swing 시험 5건, 영상 JAR 없이 기존 미디어·그림 회귀 32건 통과. 클래스패스 직접 탐색, 소스 대체, 일시정지 탐색 및 Opus PCM·출력 닫힘을 확인했다. sourcecheck 위반 0건.
미해결 사항: VP9 타일 및 화소 복호, VP9 재생, 양쪽 코덱의 전체 P34 배포 검증. 오디오 장치 청취는 사용자 결정에 따라 별도 확인이다.
다음 작업 번호: P34-02-c1.

=== P34-02-b AV1 WebM CPU 복호와 탐색 (2026-12-11) ===
현재 작업 번호: P34-02-b 완료. P34-02 및 P34-03 진행 중.
완료한 내용: 별도 video 모듈에서 WebM의 AV1 시간 단위를 순수 Java로 복호한다. 컨테이너 시각과 키 플래그를 이용해 프레임을 표시하고 탐색 시 참조 상태를 복원한다.
변경 파일: pom.xml, video/, Av1Decoder, Av1VideoFrames, AvifDecoder, SourceCheck, AGENTS.md, docs/{FEATURE_MATRIX,ARCHITECTURE,PROGRESS}.md, docs/progress/video.md.
검증 결과: JRE 6u45 Maven WebM 회귀 17건과 영상 시험 3건 통과. libdav1d의 65개 표시 프레임과 임의 탐색을 비교하고 손상 OBU를 거부했다. 참조 도구에서 숨은 프레임 22개를 확인했다.
미해결 사항: VP9 CPU 디코더, HTMLVideoElement와 Swing의 재생 경로, 동기화 및 전체 패키지 검증.
다음 작업 번호: P34-03-a의 AV1 연동 및 P34-02-c의 VP9.

=== P34-02-a WebM 영상 패킷 색인 (2026-12-11) ===
현재 작업 번호: P34-02-a 완료.
완료한 내용: 기존 EBML 판독기에서 영상 패킷의 바이트 범위, 타임스탬프, 기본 길이와 키 프레임 플래그를 읽는다. 영상 색인에서 트랙·패킷 수를 제한하고 잘린 요소·시각 오버플로를 거부한다.
변경 파일: WebmFile, WebmVideoIndexTest, AGENTS.md, docs/PROGRESS.md, docs/progress/video.md.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=Webm의 JRE 6u45 WebM 회귀 17건, sourcecheck 2개 파일 통과.
미해결 사항: AV1·VP9의 독립 픽셀 비교와 선택형 모듈 재생.
다음 작업 번호: P34-02-b.

=== P34-01 선택 비디오 규격과 검증 범위 (2026-12-11) ===
현재 작업 번호: P34-01 완료.
완료한 내용: AV1·VP9 규격과 WebM 매핑, 우선 지원 프로파일, 대상과 실패 검증을 선정했다. 기존 AV1 복호기와 WebM 인덱스를 읽고 재사용 범위를 정했다.
변경 파일: AGENTS.md, docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/video.md.
검증 결과: tools/webfetch와 JRE 25로 고정 참조 문서를 HTTP 200으로 받았다. 참조 장비에서 libaom·libvpx 인코더와 libdav1d·libvpx 디코더를 확인했다.
미해결 사항: 영상 인덱스, 복호 및 재생 경로의 구현과 JRE 6 배포 검증.
다음 작업 번호: P34-02-a.

=== P22-16 현재 배포 범위 대조 (2026-12-11) ===
현재 작업 번호: P22-16 현재 배포 검증 완료.
완료한 내용: 공개 API와 프로토콜·미디어를 구현 및 회귀에 연결했다. 비디오 대체 표시와 WebGL/WebGPU 부재를 현재 배포 JAR에서 확인했다.
변경 파일: AGENTS.md, docs/{ARCHITECTURE,FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 고정 커밋 ef18a48의 mvn -B -o verify에서 JRE 6u45 회귀 5,073건과 데스크톱 JAR 실행 통과. 예제 5종 통과, 소스 검사 4,871개 파일 위반 0건. HTML 외부 트리 3,074회 중 3,072회 일치, 나머지는 HTML 5.1 menuitem의 두 스크립트 상태.
미해결 사항: Java Sound 믹서 부재로 실제 라인 시험 2건을 건너뛰었다. 기능 표 13·14절의 표준 호환성 차이와 P34의 선택형 비디오 재생이 남아 있다.
다음 작업 번호: 비디오 후속 목표 착수 시 P34-01.

=== P22-16 HTML 파싱과 SVG DOM을 포함한 배포 검증 (2026-12-11) ===
현재 작업 번호: P22-16 진행 중. 1ff66e3 전체 검증 완료.
완료한 내용: MathML, 외부 이름 공간 조각, 루비 파싱과 SVG 도형 경계를 포함한 JRE 6u45 배포를 확인했다.
변경 파일: docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: mvn -B -o verify에서 5,067건과 예제·데스크톱 JAR 실행 통과. 실제 출력 라인 시험 2건은 Java Sound 믹서 부재로 건너뛰었다.
미해결 사항: Grid·Flex 기준선과 SVG 요소 API를 포함하는 ef18a48의 전체 실행과 현재 배포 범위 대조.
다음 작업 번호: P22-16.

=== P22-16-l SVG 요소의 class와 공유 DOM API (2026-12-11) ===
현재 작업 번호: P22-16-l 완료. P22-16 배포 대조 진행 중.
완료한 내용: SVG className을 실시간 SVGAnimatedString으로 반영한다. SVG 요소의 스타일, dataset, tabindex 포커스와 이벤트 속성을 연결했다.
변경 파일: FocusManager, DomInterfaces, SvgDomBindings, ElementExtras, DomBindingTest, MixedDocumentsIntegrationTest, AGENTS.md, docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 변경 전 SVGAnimatedString이 없었다. JDK 6u45 컴파일과 JRE 6u45 집중 회귀 79건이 통과했다.
미해결 사항: SVG 전용 CSSOM 프로퍼티 및 표준 호환성 차이는 HEI-09에 기록했다. HTML·SVG 포함 고정 커밋의 전체 실행과 최신 조합 검증이 남았다.
다음 작업 번호: P22-16.

=== P22-16-k CSS Flex 행의 마지막 기준선 (2026-12-11) ===
현재 작업 번호: P22-16-k 완료. P22-16 진행 중.
완료한 내용: 첫·마지막 기준선을 두 독립 그룹으로 배치하고 행의 교차 크기에 반영했다. wrap-reverse에서도 논리 시작과 끝을 사용한다.
변경 파일: FlexLayouter, FlexLayoutTest, AGENTS.md, docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 변경 전 마지막 기준선 두 항이 어긋났다. JDK 6u45 컴파일과 JRE 6u45 집중 회귀 117건을 통과했다.
미해결 사항: 열과 직교 항목의 기준선 및 고정 커밋의 배포 검증.
다음 작업 번호: P22-16.

=== P22-16-j CSS Grid 행 기준선 (2026-12-11) ===
현재 작업 번호: P22-16-j 완료. P22-16 배포 대조 진행 중.
완료한 내용: Grid의 첫·마지막 행 기준선을 공유한다. 기준선 보정량을 고유 행 크기에 넣고 영역 높이가 순환 참조되면 대체 정렬을 적용한다.
변경 파일: GridLayouter, GridLayoutTest, AGENTS.md, docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 변경 전 첫·마지막 기준선이 각각 불일치했다. JDK 6u45 컴파일과 JRE 6u45 집중 회귀 99건이 통과했다.
미해결 사항: 열 기준선 그룹과 기준선 콘텐츠 정렬, flex 마지막 기준선, 최신 배포 전체 검증.
다음 작업 번호: P22-16.

=== P22-16-i3 SVG 객체 경계 조회 (2026-12-11) ===
현재 작업 번호: P22-16-i3 및 P22-16-i 완료.
완료한 내용: 인라인 SVG 그래픽 요소의 getBBox를 기존 렌더러의 객체 경계 계산에 연결하고 도형과 그룹의 프로토타입을 노출한다.
변경 파일: SvgDomBindings, SvgDomTree, SvgImage, SvgRenderer, DomBindingTest, AGENTS.md, docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 변경 전 SVGRectElement가 없었다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 77건 통과. 도형과 그룹, 자식 변환과 로컬 use를 검증했다.
미해결 사항: SVG DOM의 선택적 경계 옵션, 애니메이션 및 기타 호환성 차이는 기능 표 HEI-09에 기록했다.
다음 작업 번호: P22-16.

=== P22-16-i2-b SVG 루트 길이 반영 (2026-12-11) ===
현재 작업 번호: P22-16-i2-b 및 P22-16-i2 완료.
완료한 내용: x·y·width·height에 실시간 SVGAnimatedLength를 연결하고 스칼라 단위 변환, 특성 갱신 및 animVal 쓰기 거부를 구현했다.
변경 파일: DomInterfaces, SvgAnimatedLength, SvgDomBindings, SvgLength, PageScripts, DomBindingTest, MixedDocumentsIntegrationTest, AGENTS.md, docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 변경 전 길이 객체가 없었다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 76건 통과. 중첩 백분율, 물리·글꼴 단위와 실제 폭 변경을 확인했다.
미해결 사항: SVG 도형 경계와 그룹의 변환.
다음 작업 번호: P22-16-i3.

=== P22-16-i2-a SVG viewBox 속성 반영 (2026-12-11) ===
현재 작업 번호: P22-16-i2-a 완료.
완료한 내용: SVG 루트의 viewBox를 안정적인 SVGAnimatedRect 및 DOMRect 객체에 연결했다. 보유 중인 두 객체가 특성 변경을 반영하며 baseVal에 쓴 값은 렌더러에 전달된다.
변경 파일: DomRectReadOnly, SvgAnimatedRect, SvgDomBindings, SvgImage, DomBindingTest, MixedDocumentsIntegrationTest, AGENTS.md, docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 변경 전 viewBox 객체가 없었다. JDK 6u45 컴파일 및 JRE 6u45 집중 회귀 74건 통과. Swing 클릭 이후 SVG 화소가 바뀌는 사례를 포함했다.
미해결 사항: x·y·width·height의 SVGAnimatedLength와 도형 경계.
다음 작업 번호: P22-16-i2-b.

=== P22-16 MathML 포함 JRE 6u45 전체 검증 (2026-12-11) ===
현재 작업 번호: P22-16 진행 중. b6f3bdc 전체 배포 검증 완료.
완료한 내용: MathML 글꼴 첨자 배율까지 포함한 고정 Maven 소스에서 전체 모듈과 배포 JAR를 검증했다.
변경 파일: docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 엔진 892건, TLS 109건, 브라우저 3,996건, 데스크톱 64건 및 예제와 데스크톱 JAR 실행 성공. 장치 시험 2건은 Java Sound 믹서 부재로 건너뜀.
미해결 사항: 이후 HTML 외부 조각·루비 파싱과 SVG 루트 탐색은 각각 집중 회귀에서 확인했다. 인라인 SVG 반영 속성과 도형 기하 검증이 남았다.
다음 작업 번호: P22-16-i2.

=== P22-16-i1 SVG 루트와 소유 요소 탐색 (2026-12-11) ===
현재 작업 번호: P22-16-i1 완료.
완료한 내용: SVGSVGElement와 상위 프로토타입을 연결하고 ownerSVGElement 및 루트 범위 getElementById를 노출했다.
변경 파일: DomInterfaces, SvgDomBindings, DomBindingTest, MixedDocumentsIntegrationTest, AGENTS.md, docs/{FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 변경 전 SVGSVGElement가 전역에 없었다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 55건과 sourcecheck 통과.
미해결 사항: SVG 루트의 반영 속성과 도형 경계.
다음 작업 번호: P22-16-i2.

=== P22-16-h2 HTML5 외부 조각과 루비 파싱 (2026-12-11) ===
현재 작업 번호: P22-16-h2 및 P22-16-h 완료. P22-16 배포 대조 진행 중.
완료한 내용: HTML5 2014의 문서·조각 모드 구분에 맞게 외부 이름 공간을 처리하고 rp의 시작 태그가 rtc를 닫도록 했다.
변경 파일: HtmlTreeBuilder, html/tree/{fragments,special}.dat, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: JDK 6u45 컴파일, JRE 6u45 집중 회귀 110건 통과. 외부 자료 3,074회 중 3,072회 일치.
미해결 사항: 외부 자료의 나머지 두 실행은 HTML 5.1의 menuitem 처리이고 기준 HTML5 2014에 해당 항목이 없다. 전체 Maven 배포 검증 및 기능 표의 다른 제약은 P22-16에서 추적한다.
다음 작업 번호: P22-16.

=== P22-16-h1 외부 HTML5 트리 생성 대조 (2026-12-11) ===
현재 작업 번호: P22-16-h1 완료. P22-16 및 h2 진행 중.
완료한 내용: 2014-10-02 html5lib-tests를 고정하고 JRE 6u45에서 문서·조각의 DOM 트리를 대조하는 도구를 추가했다.
변경 파일: TreeDump, tools/html5audit, AGENTS.md, docs/{ARCHITECTURE,FEATURE_MATRIX,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 1,545개 사례에서 3,074회 중 3,058회 일치, 16회 불일치. bat·sh 결과 일치, 기존 트리 생성 시험 7건과 sourcecheck 10개 파일 통과.
미해결 사항: SVG·MathML 조각 6개, ruby와 menuitem 각 1개의 예상 트리를 기준 규격과 대조한다. 배포의 전체 Maven 검증은 별도로 실행 중이다.
다음 작업 번호: P22-16-h2.

=== P22-16-g3-e4 수식 글꼴의 첨자 배율과 갱신 (2026-12-11) ===
현재 작업 번호: P22-16-g3-e4, P22-16-g3-e, P22-16-g3 및 P22-16-g 완료. P22-16 배포 대조 진행 중.
완료한 내용: 상속한 첫 사용 가능 글꼴의 두 첨자 배율로 변경된 깊이의 font-size:math를 계산하고 글꼴이 도착하거나 빠지면 계산 스타일을 갱신한다.
변경 파일: PagePresentation, MathFontScale, StyleComputer, StyleResolver, CssStyleSource, FontResolver, LayoutEngine, WebFontSet, WebFontTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 웹 글꼴 도착 뒤에도 깊이 1의 크기가 28.4px였다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 227건과 sourcecheck 9개 소스 통과.
미해결 사항: 새 MathML 변경을 포함한 전체 Maven 배포 검증 및 현재 배포 범위 대조.
다음 작업 번호: P22-16.

=== P22-16-g3-e3-c3 수식 한계 보정과 장식 접점 (2026-12-11) ===
현재 작업 번호: P22-16-g3-e3-c3, P22-16-g3-e3-c 및 P22-16-g3-e3 완료.
완료한 내용: 위쪽 장식은 실제 글리프의 접점을 기반 중심과 맞춘다. 표시형 큰 연산자의 위아래 한계에는 기울임 보정의 절반을 서로 반대로 적용한다.
변경 파일: LayoutBox, MathGlyphPosition, MathLimits, MathOperatorSpacing, MathOperatorStretch, WebFontTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 0px 접점의 배치가 실패했다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 223건과 sourcecheck 6개 소스 통과.
미해결 사항: 글꼴 고유 depth 배율 및 글꼴 도착 시 계산 스타일 갱신.
다음 작업 번호: P22-16-g3-e4.

=== P22-16-g3-e3-c2 수식 뒤첨자의 기울임 보정 (2026-12-11) ===
현재 작업 번호: P22-16-g3-e3-c2 완료.
완료한 내용: 일반 글리프의 뒤 위첨자와 큰 연산자의 뒤 아래첨자를 선택한 글리프의 치수만큼 이동하고 고유 너비에 반영한다.
변경 파일: MathGlyph, MathGlyphAssembly, MathGlyphPosition, MathOperatorSpacing, MathOperatorStretch, MathScripts, MathFontDataTest, WebFontTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 이동량 0px를 재현했다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 223건과 sourcecheck 8개 소스 통과.
미해결 사항: 위아래 한계와 장식 접점, 글꼴 고유 depth 배율.
다음 작업 번호: P22-16-g3-e3-c3.

=== P22-16-g3-e3-c1 OpenType 글리프별 치수 읽기 (2026-12-11) ===
현재 작업 번호: P22-16-g3-e3-c1 완료.
완료한 내용: 글리프별 기울임 보정과 위쪽 장식 접점을 읽어 픽셀로 환산한다. 접점이 없거나 잘렸으면 대체 경로에 필요한 결측값을 반환한다.
변경 파일: MathFontData, MathFontDataTest, AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45 집중 회귀 222건 통과.
미해결 사항: 읽은 값을 첨자 및 장식 배치에 적용하는 작업.
다음 작업 번호: P22-16-g3-e3-c2.

=== P22-16-g3-e3-b OpenType 늘이기 글리프 조립 (2026-12-11) ===
현재 작업 번호: P22-16-g3-e3-b 완료.
완료한 내용: 선택된 웹 글꼴의 늘이기 변형과 GlyphAssembly를 연산자 및 근호에 연결했다. 두 방향에서 연결부를 겹치고 반복 부품을 배치했다.
변경 파일: InlineLayouter, MathFontData, MathGlyph, MathGlyphAssembly, MathOperatorSpacing, MathOperatorStretch, MathRadical, MathFontDataTest, WebFontTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 반복 윤곽 시험 실패를 재현했다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 221건과 sourcecheck 9개 파일 통과.
미해결 사항: 글리프별 기울임·장식 보정과 글꼴 고유 depth 배율.
다음 작업 번호: P22-16-g3-e3-c.

=== P22-16-g3-e3-a OpenType 글리프 변형과 큰 연산자 (2026-12-11) ===
현재 작업 번호: P22-16-g3-e3-a, P22-16-g3-c2-b 및 P22-16-g3-c 완료.
완료한 내용: MathVariants 커버리지와 크기 기록을 읽어 표시형의 큰 연산자 윤곽을 선택한다. compact와 largeop=false에는 기본 글리프를 적용한다.
변경 파일: MathFontData, MathOperatorStretch, MathOperatorSpacing, BlockLayouter, MathFontDataTest, WebFontTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: JRE 6u45 집중 회귀 219건 통과. 범위 검사 강화 후 글꼴·변형 11건과 sourcecheck 6개 파일 통과.
미해결 사항: 늘이는 글리프의 변형·조립 경로, 글리프별 보정 및 글꼴 고유 depth 배율.
다음 작업 번호: P22-16-g3-e3-b.

=== P22-16-g3-e2 웹 글꼴의 수식 치수 적용 (2026-12-11) ===
현재 작업 번호: P22-16-g3-e2 완료.
완료한 내용: 선택된 웹 글꼴의 OpenType MATH 치수를 분수·근호·첨자·축 배치에서 사용한다.
변경 파일: WebFontSet, FontResolver, MathFontMetrics, MathFraction, MathRadical, MathScripts, MathOperatorStretch, TableLayouter, MathFontDataTest, WebFontTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 웹 글꼴을 읽은 뒤 분수선이 1.5625px로 남았다. 변경 후 4px 분수선, 수학 축, 근호와 첨자 위치를 확인했다. JRE 6u45 집중 회귀 217건 및 sourcecheck 10개 파일 통과.
미해결 사항: MathVariants의 크기별 글리프·조립과 글꼴 고유 depth 배율.
다음 작업 번호: P22-16-g3-e3 및 P22-16-g3-c2-b.

=== P22-16-g3-e1 OpenType MATH 상수 읽기 (2026-12-11) ===
현재 작업 번호: P22-16-g3-e1 완료.
완료한 내용: sfnt MATH의 상수·크기·배율을 읽어 CSS 픽셀로 환산한다. 지원하지 않는 버전과 잘린 표는 대체 경로를 사용한다.
변경 파일: MathFontData, MathFontDataTest, AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: JDK 6u45 컴파일, JRE 6u45 상수 시험 2건 및 sourcecheck 2개 파일 통과.
미해결 사항: 선택된 글꼴과 수식 배치·글리프 변형의 연결.
다음 작업 번호: P22-16-g3-e2.

=== P22-16 고정 커밋 전체 배포 검증 (2026-12-11) ===
현재 작업 번호: P22-16 진행 중. 9ab0615의 Maven 배포 검증 완료.
완료한 내용: 한 커밋의 소스·시험을 추출해 JDK 6u45와 JRE 6u45로 전체 Maven 검증을 실행했다.
변경 파일: docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: 엔진 892건, TLS 109건, 브라우저 3,980건, 데스크톱 64건 및 예제 빌드 성공. RFC Opus 벡터 12건 통과. 실환경 Java Sound 믹서 시험 2건은 건너뜀.
미해결 사항: 이후 커밋의 MathML 기능은 집중 회귀로 확인했다. OpenType MATH와 남은 배포 항목은 진행 중이다.
다음 작업 번호: P22-16-g3-e.

=== P22-16-g3-d2 MathMLElement와 동적 수식 배치 (2026-12-11) ===
현재 작업 번호: P22-16-g3-d2 및 P22-16-g3-d 완료.
완료한 내용: MathML 노드의 DOM 인터페이스와 스타일·dataset·포커스·이벤트를 노출하고 Swing 클릭에서 수식 크기와 색이 한 화면에 반영되는지 검증했다.
변경 파일: DomInterfaces, ElementExtras, FocusManager, MixedDocumentsIntegrationTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 MathMLElement가 노출되지 않았다. 변경 후 JRE 6u45 집중 회귀 208건이 통과했다.
미해결 사항: 글꼴의 수식 치수·크기 변형·조립.
다음 작업 번호: P22-16-g3-e 및 P22-16-g3-c2-b.

=== P22-16-g3-d1 MathML 행렬의 행과 셀 (2026-12-11) ===
현재 작업 번호: P22-16-g3-d1 완료.
완료한 내용: MathML 행렬의 행·열 병합과 수학 축을 적용하고 셀을 수식 행으로 처리한다.
변경 파일: UaStyleSheet, MathLayout, MathScripts, MathOperatorSpacing, InlineLayouter, BoxBuilder, TableLayouter, MathTableLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 병합·셀 수식 배치 시험 2건 실패. 변경 후 JRE 6u45 집중 회귀 207건 및 sourcecheck 8개 파일 통과.
미해결 사항: 동적 속성 변경과 MathMLElement 인터페이스.
다음 작업 번호: P22-16-g3-d2.

=== P22-16-g3-c3 MathML 앞뒤 다중 첨자 (2026-12-11) ===
현재 작업 번호: P22-16-g3-c3 완료.
완료한 내용: 다중 첨자의 양쪽 열, 공통 기준선 이동값, RTL 및 빈 자리를 배치하고 잘못된 마크업은 일반 행으로 표시한다.
변경 파일: MathLayout, MathScripts, UaStyleSheet, MathMultiScriptLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 다중 첨자 시험 두 건 실패. 변경 후 JRE 6u45 집중 회귀 205건 및 sourcecheck 4개 파일 통과.
미해결 사항: 수식 표·MathMLElement와 OpenType MATH의 크기별 글리프 검증.
다음 작업 번호: P22-16-g3-d.

=== P22-16-g3-c2-a MathML 인라인 장식 늘이기 (2026-12-11) ===
현재 작업 번호: P22-16-g3-c2-a 완료.
완료한 내용: 기반 항의 폭에 맞춰 인라인 장식을 늘이고 포장된 장식의 핵심 연산자까지 너비를 전달한다.
변경 파일: MathOperatorStretch, MathOperatorSpacing, MathLimits, BlockLayouter, MathLimitLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 수정 전 장식 폭 28px로 실패. 수정 후 JRE 6u45 집중 회귀 203건 및 sourcecheck 5개 파일 통과.
미해결 사항: 큰 연산자 글리프 선택은 g3-e의 OpenType MATH 테이블 경로에 의존한다.
다음 작업 번호: P22-16-g3-c3.

=== P22-16-c11 유한한 CSS 형제 위치 검색 (2026-12-11) ===
현재 작업 번호: P22-16-c11 완료.
완료한 내용: 일정 위치까지만 일치할 수 있는 nth 선택자의 형제 탐색을 중단한다. MathML UA 규칙이 대형 HTML 문서를 늦추던 경로를 해결했다.
변경 파일: SelectorMatcher, AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: 고정 커밋 JAR이 대형 문서 시험 60초를 초과했다. 같은 JAR에서 매처만 교체해 문서 시험 7.4초, 선택자·견고성 25건, sourcecheck 1개 파일을 통과했다.
미해결 사항: 최신 배포 JAR 전체 재검증 및 MathML 인라인 장식.
다음 작업 번호: P22-16-g3-c2.

=== P22-16-c10 Web Audio 페이지 작업의 수명 검증 (2026-12-11) ===
현재 작업 번호: P22-16-c10 완료.
완료한 내용: 다수 페이지 폐기 시험은 자체 스레드 그룹에서 렌더링·디코딩 종료를 확인한다. 프라미스 시험은 렌더링이 문서 작업을 게시할 때까지 기다린다.
변경 파일: WebAudioLifecycleTest, AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: JRE 6u45에서 수명 시험 8건이 독립 프로세스 5회에서 통과했다. sourcecheck 1개 파일 통과.
미해결 사항: 전체 검증의 대형 HTML 문서 지연과 MathML 인라인 장식.
다음 작업 번호: P22-16-c11 및 P22-16-g3-c2.

=== P22-16-g3-c1 MathML 한계와 위아래 장식 (2026-12-11) ===
현재 작업 번호: P22-16-g3-c1 완료.
완료한 내용: 위·아래 한계를 기반 중심에 맞추고 이동 가능한 한계는 compact에서 옆첨자로 배치한다. 장식 속성의 글꼴 상속과 간격을 적용한다.
변경 파일: MathLimits, MathLayout, MathFraction, MathOperatorSpacing, UaStyleSheet, MathLimitLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 한계 위치 시험 2건 실패. 변경 후 JRE 6u45 집중 회귀 202건, sourcecheck 7개 파일 통과.
미해결 사항: 인라인 장식 글리프의 늘이기와 표시 모드의 큰 연산자.
다음 작업 번호: P22-16-g3-c2.

=== P22-16-g3-b3 MathML 수직 연산자와 구분자 (2026-12-11) ===
현재 작업 번호: P22-16-g3-b3 및 P22-16-g3-b 완료.
완료한 내용: 수식 행의 높이에 맞춰 괄호와 세로 연산자를 늘이고 대칭·최소·최대 크기와 핵심 텍스트 범위를 유지한다.
변경 파일: MathOperatorStretch, MathOperatorSpacing, LayoutBox, InlineLayouter, BlockLayouter, MathPresentationalHints, DisplayListBuilder, MathOperatorStretchTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 수직 늘이기 시험 2건 실패. 변경 후 JRE 6u45 집중 회귀 200건 및 sourcecheck 9개 파일 통과.
미해결 사항: 인라인 장식 글리프, 큰 연산자 배치, OpenType MATH의 글리프 변형·조립 및 전체 배포 검증.
다음 작업 번호: P22-16-g3-c.

=== P22-16-c9 웹 글꼴 요청의 시험 동기화 (2026-12-11) ===
현재 작업 번호: P22-16-c9 완료.
완료한 내용: 첫 화면과 테스트 HTTP 서버의 웹 글꼴 요청 신호를 기다린 뒤 글꼴 차단·교체·폐기를 검증한다.
변경 파일: FontBlockIntegrationTest, AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: 전체 빌드에서 요청 도착 전에 시간을 읽는 시험이 실패했다. 변경 후 JRE 6u45의 해당 시험 3건이 별도 프로세스 5회에서 통과했다. sourcecheck 1개 파일 통과.
미해결 사항: 전체 배포 검증의 WebAudioLifecycleTest 디코딩 스레드 사례 및 MathML 늘이기.
다음 작업 번호: P22-16-g3-b3.

=== P22-16-g3-b2 MathML 연산자의 문맥별 간격 (2026-12-11) ===
현재 작업 번호: P22-16-g3-b2 완료.
완료한 내용: 공백 계열 항을 제외해 연산자 형태를 결정하고 포장된 연산자의 바깥 간격에 핵심 mo의 길이·백분율 속성을 적용한다.
변경 파일: MathOperatorSpacing, BoxBuilder, BlockLayouter, LayoutBox, MathPresentationalHints, MathOperatorSpacingTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 간격 시험 2개 실패. 변경 후 JRE 6u45 집중 회귀 198건 및 sourcecheck 6개 파일 통과.
미해결 사항: 늘어나는 연산자·구분자와 수식 표 내부의 별도 셀 서식.
다음 작업 번호: P22-16-g3-b3.

=== P22-16-g3-b1 MathML 연산자 사전 (2026-12-11) ===
현재 작업 번호: P22-16-g3-b1 완료.
완료한 내용: MathML Core CR의 연산자 725항목과 두 글자 ASCII 18개, 인라인 늘이기 방향 246개를 생성하고 사전 검색을 구현했다.
변경 파일: tools/mathopgen/**, MathOperatorData, MathOperators, MathOperatorDictionaryTest, AGENTS.md, docs/{ARCHITECTURE,PROGRESS}.md, docs/progress/p22.md.
검증 결과: 고정 주소 HTTP 200, JDK 6u45의 sh·bat 생성물 해시 일치, JRE 6u45 사전 검색 시험 2건, sourcecheck 10개 파일 통과.
미해결 사항: 수식 행의 문맥별 간격과 늘이기 연결.
다음 작업 번호: P22-16-g3-b2.

=== P22-16-g3-a MathML 제곱근과 일반 근호 (2026-12-11) ===
현재 작업 번호: P22-16-g3-a 완료.
완료한 내용: 제곱근의 여러 항을 한 행으로 묶고 근호 글리프와 덮개선을 배치한다. 일반 근호의 지수와 RTL, 중첩 분수를 처리한다.
변경 파일: MathRadical, MathLayout, LayoutBox, PaintWalker, DisplayListBuilder, UaStyleSheet, MathRadicalLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 추가 전 합성 근호 상자가 없어 대표 사례 3건이 실패했다. 변경 후 JRE 6u45 집중 회귀 194건과 sourcecheck 7개 파일이 통과했다.
미해결 사항: OpenType MATH의 변형·글리프 조립, 연산자·장식·표·MathML 인터페이스 및 전체 배포 검증.
다음 작업 번호: P22-16-g3-b.

=== P22-16-g2-c MathML 위첨자와 아래첨자 (2026-12-11) ===
현재 작업 번호: P22-16-g2-c 및 P22-16-g2 완료.
완료한 내용: 첨자를 기반 식 뒤의 한 열에 놓고 수식 기준선·글꼴 깊이·방향을 유지한다. math-shift로 위첨자 간격을 줄일 수 있다.
변경 파일: MathLayout, MathScripts, MathFraction, LayoutBox, BoxBuilder, BlockLayouter, PaintWalker, Prop, PropertyTable, UaStyleSheet, AnimationEngine, KeyframeEffectModel, MathScriptLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 첨자 2개 사례에서 기준선 상대 배치가 실패했다. 변경 후 JDK 6u45 전체 브라우저 소스 컴파일, JRE 6u45 집중 회귀 191건, sourcecheck 13개 파일이 통과했다.
미해결 사항: OpenType MATH 전용 치수와 글리프 늘이기, 근호·연산자·장식·표 및 MathML 인터페이스.
다음 작업 번호: P22-16-g3.

=== P22-16-c8 오디오 디코딩 스레드의 수명 검증 (2026-12-11) ===
현재 작업 번호: P22-16-c8 완료.
완료한 내용: 오디오 디코딩의 지연 시작, 유휴 종료 및 닫기 시험에서 해당 서비스의 풀과 실제 콜백 스레드를 확인한다.
변경 파일: AudioDecodeService, AudioDecodeServiceTest, AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: 직전 전체 실행에서 엔진 892건, TLS 109건, 브라우저 3,958건이 통과했고 오디오 스레드 수 비교 한 건이 실패했다. 수정 후 해당 스위트 19건과 별도 프로세스 8회가 통과했다.
미해결 사항: 수정 후 전체 빌드 재검증. Java Sound 믹서가 없는 환경이라 실제 장치 시험 2건은 건너뛰었다.
다음 작업 번호: P22-16-g2-c.

=== P22-16-g2-b MathML 수식 스타일과 깊이 (2026-12-11) ===
현재 작업 번호: P22-16-g2-b 완료.
완료한 내용: CSS와 MathML 속성에서 수식 스타일 및 깊이를 계산하고 글꼴 크기와 분수 간격을 조절한다.
변경 파일: Prop, PropertyTable, UaStyleSheet, MathPresentationalHints, StyleComputer, MathFraction, AnimationEngine, KeyframeEffectModel, MathDepthLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: MathML 선택 Maven 검증 11건, JRE 6u45 집중 회귀 188건, sourcecheck 9개 파일이 통과했다.
미해결 사항: 첨자와 OpenType MATH 글꼴 치수. P22 배포 검증에서 AudioDecodeServiceTest 한 건 실패.
다음 작업 번호: P22-16-c8 및 P22-16-g2-c.

=== P22-16-g2-a MathML 분수의 항과 분수선 (2026-12-11) ===
현재 작업 번호: P22-16-g2-a 완료.
완료한 내용: 분자·분모를 가운데 정렬하고 수학 축과 외부 기준선, 길이·백분율·0 굵기의 분수선을 배치한다.
변경 파일: MathFraction, MathPresentationalHints, UaStyleSheet, BoxBuilder, BlockLayouter, LayoutBox, PaintWalker, DisplayListBuilder, MathFractionLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 분자와 분모가 같은 행에 나타났다. 변경 후 JDK 6u45 컴파일과 JRE 6u45 집중 회귀 162건이 통과했다.
미해결 사항: 상속된 수식 스타일·깊이, 첨자, OpenType MATH 글꼴의 전용 치수.
다음 작업 번호: P22-16-g2-b.

=== P22-16-g1-c MathML 공간과 표현 속성 (2026-12-11) ===
현재 작업 번호: P22-16-g1-c 및 P22-16-g1 완료.
완료한 내용: mspace의 너비·높이·기준선을 계산하고 방향·색·배경·글꼴 크기의 속성을 CSS 표현 힌트로 처리한다.
변경 파일: MathPresentationalHints, StyleResolver, UaStyleSheet, BlockLayouter, MathSpaceLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 공간 너비와 배경색이 적용되지 않았다. 변경 후 JDK 6u45 컴파일, JRE 6u45 집중 회귀 153건 및 sourcecheck 5개 파일이 통과했다.
미해결 사항: 분수·첨자 등 MathML 수식 조판 및 전체 배포 검증.
다음 작업 번호: P22-16-g2.

=== P34 최후순위 비디오 재생 계획 (2026-12-11) ===
현재 작업 번호: P34 계획만 등록. P22-16 작업 계속.
완료한 내용: 사용자 커밋 3126aa6이 비디오 목표와 P22-16-c7 완료 체크를 모두 포함함을 확인했다. 선택형 AV1·VP9 CPU 비디오 재생을 최후순위 P34에 기록했다.
변경 파일: AGENTS.md의 개발 계획, docs/FEATURE_MATRIX.md, docs/PROGRESS.md.
검증 결과: 직전 20261211-076은 AGENTS.md에 추가 변경을 만들지 않았다. 사용자 요구사항 원문과 SVG 완료 체크를 유지했다. 문서만 변경했다.
미해결 사항: P22의 현재 배포 검증, MathML 잔여 범위, P34 재생 전체.
다음 작업 번호: P22-16-g1-c.

=== P22-16-c7 JRE 6 SVG 글꼴 중단 우회 (2026-12-11) ===
현재 작업 번호: P22-16-c7 완료.
완료한 내용: JRE 6의 SVG는 양방향 문자 군집을 시각 순서로 배열한 뒤 Java2D GlyphVector에서 진행 폭과 윤곽을 얻는다. 더 새 JRE는 TextLayout을 쓴다.
변경 파일: SvgText, SvgDecoderTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 전체 Maven에서 재현한 fontmanager.dll 경로를 우회한다. JRE 6u45와 8u202에서 각각 50건, JRE 6u45 글자 두 사례 12회씩, sourcecheck 2개 파일이 통과했다.
미해결 사항: JRE 6의 SVG는 아랍어 연결·인도계 결합 등 문맥 조판을 생략한다. 전체 Maven 재검증과 MathML 나머지 작업은 진행 대상이다.
다음 작업 번호: P22-16-g1-c.

=== P22-16-c6 혼합 문서의 화면 게시 대기 (2026-12-11) ===
현재 작업 번호: P22-16-c6 완료.
완료한 내용: XHTML·SVG와 혼합 HTML 시험에서 Swing 화면을 확인한 뒤 getContent()의 원문을 검증한다.
변경 파일: MixedDocumentsIntegrationTest, AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: 변경 전 부하가 있는 실행에서 XHTML 스크립트가 끝난 뒤에도 빈 원문을 읽었다. 수정 후 JRE 6u45 집중 회귀 151건과 XHTML·SVG 8회가 통과했다.
미해결 사항: 전체 실행에서 확인한 JRE 6 SVG 글꼴 배열 중단과 MathML의 나머지 작업.
다음 작업 번호: P22-16-c7.

=== P22-16-g1-b MathML 수학 이탤릭 식별자 (2026-12-11) ===
현재 작업 번호: P22-16-g1-b 완료.
완료한 내용: math-auto를 적용하고 한 글자 식별자를 MathML Core의 수학 이탤릭 문자로 바꾼다. 보충 문자로 바뀌어도 원문 범위는 보존한다.
변경 파일: PropertyTable, UaStyleSheet, TextTransform, InlineLayouter, MathLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 x가 수학 이탤릭으로 변환되지 않았다. JDK 6u45 컴파일, MathML 네 건과 혼합 문서 시험의 게시 순서 보완을 포함한 JRE 6u45 회귀 151건이 통과했다.
미해결 사항: MathML 공간·표현 속성 및 전체 Maven 실행에서 확인한 JRE 6 SVG 글꼴 배열 문제.
다음 작업 번호: 혼합 문서·SVG 회귀 확인 후 P22-16-g1-c.

=== P22-16-g1-a MathML 기본 표시와 수식 행 (2026-12-11) ===
현재 작업 번호: P22-16-g1-a 완료.
완료한 내용: MathML의 인라인·블록 수식 표시를 계산하고 수식 행을 기준선으로 정렬한다. 블록 수식 내용은 가운데에 놓고 대체 주석은 배치에서 제외한다.
변경 파일: PropertyTable, PropertyRegistry, StyleComputer, StyleResolver, UaStyleSheet, Css, BoxBuilder, MathLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 인라인과 블록 수식의 계산값이 모두 inline이었다. 변경 후 JDK 6u45 컴파일, JRE 6u45 집중 회귀 150건 및 sourcecheck 8개 파일이 통과했다.
미해결 사항: 식별자 변환, 공간·표현 속성, 분수·첨자 및 다른 수식 배치.
다음 작업 번호: P22-16-g1-b.

=== P22-16-f 루비 검증 범위 대조 (2026-12-11) ===
현재 작업 번호: P22-16-f 완료, P22-16 유지.
완료한 내용: 하위 계획의 가로·세로·양방향 배치, 줄 분리, 장식 및 CSS 계산 검증을 기능 표에 연결했다. 다음 독립 항목인 MathML Core의 구현 단위를 정의했다.
변경 파일: AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 최신 루비 코드의 JRE 6u45 집중 회귀는 124건 통과했다. P22-16-c5에 전체 Maven 실행 중 확인한 두 브라우저 시험의 수정과 반복 검증을 기록했다.
미해결 사항: HTML-06의 고급 호환성 차이 및 기능 표의 HTML·CSS·DOM·미디어 항목. P22-16 전체 완료 조건은 남아 있다.
다음 작업 번호: P22-16-g1.

=== P22-16-c5 잘린 응답과 스트리밍 오디오 시험 동기화 (2026-12-11) ===
현재 작업 번호: P22-16-c5 완료.
완료한 내용: 탐색 시험은 오류 상태와 진행률 확정까지 기다린다. 오디오 시험은 가짜 장치 큐를 직접 소비해 재생 이벤트를 읽는 시점을 제어한다.
변경 파일: PendingNavigationIntegrationTest, AudioIntegrationTest, AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: 변경 전 전체 Maven 실행에서 두 사례가 간헐적으로 실패했다. 같은 JRE 6u45 제품 JAR에 검증 클래스만 바꿔 두 사례 각각 8회, 두 스위트 19건과 sourcecheck 2개 파일을 통과했다.
미해결 사항: 수정까지 포함한 전체 Maven 검증과 P22-16 최종 요구사항 대조.
다음 작업 번호: P22-16-f의 구현·검증 범위 최종 대조.

=== P22-16-f3-c9 루비 단위와 컨테이너의 기준선 정렬 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c9 완료.
완료한 내용: 기반과 주석의 vertical-align을 수준 기준선에 적용한다. 루비 컨테이너의 top과 bottom은 무시하고 상대 이동은 한 번만 적용한다.
변경 파일: BoxBuilder, InlineLayouter, LayoutBox, RubyLayout, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 32px 줄 높이의 25% 이동이 0이었다. 변경 후 JDK 6u45 컴파일과 JRE 6u45 집중 회귀 124건, sourcecheck 5개 파일이 통과했다.
미해결 사항: 전체 Maven 재검증과 P22-16 최종 대조에서 남은 HTML·CSS·DOM 작업.
다음 작업 번호: P22-16의 남은 검증과 P22-16-f3-c의 호환성 기록.

=== P22-16-f3-c8-d 루비 옆 주석의 텍스트 장식 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c8-d 및 P22-16-f3-c8 완료.
완료한 내용: 옆 주석 수준을 세로쓰기 좌표에서 장식하고 글자와 함께 회전한다. 재배치 때 이전 장식선을 제거한다.
변경 파일: RubyLayout, OrthogonalLayouter, BlockLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 두 옆 주석에 수준 장식이 없었다. JDK 6u45 컴파일과 JRE 6u45 집중 회귀 123건, sourcecheck 4개 파일이 통과했다.
미해결 사항: 기준선 상대 vertical-align, 장식용 글리프 건너뛰기와 전체 Maven 재검증.
다음 작업 번호: P22-16-f3-c9.

=== P22-16-f3-c8-c 루비 기반의 상위 텍스트 장식 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c8-c 완료.
완료한 내용: 루비와 조상이 지정한 장식선을 기반 수준의 할당 폭에 그린다. 기반에 직접 지정한 장식선은 그 기반의 콘텐츠만 덮는다.
변경 파일: BoxBuilder, RubyLayout, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 좁은 기반의 정렬 여유에 상위 장식 픽셀이 없었다. 변경 후 JDK 6u45 컴파일과 JRE 6u45 122건 및 sourcecheck 3개 파일이 통과했다.
미해결 사항: 글자 옆 주석 수준의 장식.
다음 작업 번호: P22-16-f3-c8-d.

=== P22-16-f3-c8-b 루비 수준의 텍스트 장식 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c8-b 완료.
완료한 내용: 명시적 기반·줄 위와 아래 주석 수준에 지정한 장식선을 같은 수준의 단위 사이에도 잇는다. 장식 상자는 가시 문서 텍스트를 늘리지 않는다.
변경 파일: BoxBuilder, LayoutBox, RubyLayout, PaintWalker, OrthogonalLayouter, DisplayListBuilder, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 기반 수준의 장식 픽셀이 없었다. 변경 후 가로·세로 픽셀, JDK 6u45 컴파일, JRE 6u45 회귀 121건과 sourcecheck 7개 파일이 통과했다.
미해결 사항: 루비와 조상의 장식 범위 및 글자 옆 주석 수준의 장식.
다음 작업 번호: P22-16-f3-c8-c.

=== P22-16-f3-c8-a 루비 겹침 속성과 줄 가장자리 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c8-a 완료.
완료한 내용: ruby-overhang: auto와 none을 계산·상속한다. 두 값에서 열 밖 겹침을 사용하지 않고 기본 정렬을 유지한다.
변경 파일: Prop, PropertyTable, LegacyUaStylesTest, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: Maven 루비 검증에서 JDK 6u45 빌드 및 JRE 6u45 52건, sourcecheck 4개 파일이 통과했다.
미해결 사항: 루비 수준의 텍스트 장식.
다음 작업 번호: P22-16-f3-c8-b.

=== P22-16-f3-c7 병합 루비 열 안의 줄바꿈 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c7 완료.
완료한 내용: 열 사이의 기회가 없거나 줄이 너무 좁으면 기반과 주석이 함께 나뉠 수 있는 열 내부에서 분리한다. 양 끝 조각은 각각 같은 줄의 인접 열과 병합한다.
변경 파일: RubyLayout, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 병합한 가운데 열이 한 줄뿐이었다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 146건과 sourcecheck 2개 파일이 통과했다.
미해결 사항: 루비의 텍스트 장식 및 줄 가장자리.
다음 작업 번호: P22-16-f3-c8.

=== P22-16-f3-c6-e display:contents의 상자 부모 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c6-e 및 P22-16-f3-c6 완료.
완료한 내용: 표시 변환은 실제 상자 부모를 따르고 글꼴 등은 DOM 부모에게서 상속한다. 옆 주석의 쓰기 모드도 같은 상자 부모에서 판정한다.
변경 파일: StyleResolver, StyleComputer, LegacyUaStylesTest, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 중첩 contents 아래의 루비 기반 자식이 블록으로 계산됐다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 145건과 sourcecheck 4개 파일이 통과했다. 직전 소스의 Maven 루비 검증은 48건이 통과했다.
미해결 사항: 병합 열 내부 줄바꿈과 루비의 장식·가장자리 사례.
다음 작업 번호: P22-16-f3-c7.

=== P22-16-f3-c6-d 비인라인 루비의 주 상자 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c6-d 완료.
완료한 내용: block ruby 계산값을 처리하고 블록·float·절대 위치·플렉스 및 그리드의 주 상자 내부에서 루비 대응을 유지한다.
변경 파일: PropertyTable, PropertyRegistry, StyleComputer, StyleResolver, BoxBuilder, RubyPairing, LegacyUaStylesTest, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전 두 새 사례가 계산값과 암시적 기반 대응에서 실패했다. 변경 후 JDK 6u45 컴파일, JRE 6u45 집중 회귀 86건 및 sourcecheck 8개 파일이 통과했다.
미해결 사항: display:contents를 통과한 표시 변환, 병합 열 내부 줄바꿈과 가장자리·장식 사례.
다음 작업 번호: P22-16-f3-c6-e.

=== P22-16-f3-c6-c 루비 역할별 줄 높이와 그리기 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c6-c 완료.
완료한 내용: 주석의 자체 줄 높이는 글꼴에 맞추고 기반의 줄 높이는 유지한다. 수준 컨테이너와 단위의 스타일 적용 차이를 검증했다.
변경 파일: BoxBuilder, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 변경 전에는 주석 줄 높이 100px 사례가 실패했다. 변경 후 JDK 6u45 컴파일, JRE 6u45 회귀 152건과 sourcecheck 2개 파일이 통과했다.
미해결 사항: 비인라인 루비와 흐름 밖 루비 컨테이너.
다음 작업 번호: P22-16-f3-c6-d.

=== P22-16-f3-c6-b 내부 역할의 익명 루비 컨테이너 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c6-b 완료.
완료한 내용: 루비 바깥에서 연속한 CSS 내부 역할과 사이 공백을 익명 루비로 묶어 대응시킨다. display:contents를 지나며 뒤쪽 공백과 원본 노드를 보존한다.
변경 파일: BoxBuilder, RubyPairing, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 작성자가 부여한 역할의 주석이 기반 위에 배치되지 않았다. JDK 6u45 컴파일과 JRE 6u45 회귀 151건, sourcecheck 3개 파일이 통과했다.
미해결 사항: 주석·기반·수준의 테두리·배경·기준선과 비인라인 루비.
다음 작업 번호: P22-16-f3-c6-c.

=== P22-16-f3-c6-a 루비의 인라인·블록 표시 변환 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c6-a 완료.
완료한 내용: 루비의 흐름에 있는 직접 자식의 블록·플렉스 등 표시를 인라인 수준으로 바꾸고, float·절대 위치의 루비 내부 역할을 블록화한다.
변경 파일: StyleComputer, LegacyUaStylesTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 루비 기반의 블록 자식이 block으로 유지됐다. JDK 6u45 컴파일과 JRE 6u45 회귀 131건, sourcecheck 2개 파일을 통과했다. CSS Display CR을 프로젝트 webfetch 도구로 확인했다.
미해결 사항: 익명 루비 컨테이너, 개별 역할의 테두리·배경 및 비인라인 루비.
다음 작업 번호: P22-16-f3-c6-b.

=== P22-16-f3-c5-d2 양방향 루비의 간격 배분 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c5-d2 및 P22-16-f3-c5 완료.
완료한 내용: 루비의 양방향 줄에서 글자·단어의 시각 순서대로 ruby-align 간격을 배분하고 원본 범위를 유지한다.
변경 파일: InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 RTL 주석에서 문자 간격을 배분하지 못했다. JDK 6u45 컴파일과 JRE 6u45 회귀 138건 및 sourcecheck 2개 파일이 통과했다.
미해결 사항: 내부 상자 디스플레이·서식과 병합 및 열 내부 줄 분리의 복합 사례.
다음 작업 번호: P22-16-f3-c6.

=== P22-16-f3-c5-d1 루비 상자 내부의 방향 재정의 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c5-d1 완료.
완료한 내용: 격리된 기반·주석 내부의 isolate-override에 따라 문자 수준을 강제한다. 원본 노드와 위치를 유지한다.
변경 파일: InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 기반의 LTR 재정의가 히브리 문자의 시각 순서를 바꾸지 못했다. JDK 6u45 컴파일, JRE 6u45 회귀 136건 및 sourcecheck 2개 파일을 통과했다.
미해결 사항: RTL 글자와 단어의 ruby-align 간격 배분, 내부 상자 스타일.
다음 작업 번호: P22-16-f3-c5-d2.

=== P22-16-f3-c5-c 걸친 주석과 병합 수준의 방향 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c5-c 완료.
완료한 내용: 한 묶음의 RTL 기반과 일반 주석 열을 같이 뒤집고, 병합 주석은 각 수준 컨테이너의 방향을 따른다. 걸친 옆 주석은 시각적으로 오른쪽인 기반의 오른쪽에 놓는다.
변경 파일: RubyLayout, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 수정 전 RTL 기반 순서가 유지되는 두 사례가 실패했다. JDK 6u45 컴파일과 JRE 6u45 회귀 135건 및 sourcecheck 2개 파일을 통과했다.
미해결 사항: 상자 내부 방향 재정의 및 양방향 간격, 내부 상자 스타일.
다음 작업 번호: P22-16-f3-c5-d.

=== P22-16-f3-c5-b 루비 세그먼트와 분리된 열의 시각 순서 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c5-b 완료.
완료한 내용: 루비 컨테이너의 direction으로 세그먼트 순서를, 기반 수준의 direction으로 그 안의 분리된 열 순서를 정한다. 주석은 대응 기반과 함께 배치한다.
변경 파일: BoxBuilder, RubyLayout, InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 LTR 문단 속 RTL 루비의 세그먼트 순서가 바뀌지 않았다. JDK 6u45 컴파일, JRE 6u45 회귀 133건, sourcecheck 4개 파일 통과.
미해결 사항: 한 묶음의 여러 열과 병합 수준의 독립 방향, 문자 재정의 및 간격 배분.
다음 작업 번호: P22-16-f3-c5-c.

=== P22-16-f3-c5-a 루비 양방향 격리 계산값 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c5-a 완료.
완료한 내용: 루비의 unicode-bidi normal·embed는 isolate로, bidi-override는 isolate-override로 계산한다. 일반 자손의 계산값은 각자 CSS를 따른다.
변경 파일: StyleComputer, LegacyUaStylesTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 작성자의 normal이 ruby에 그대로 적용됐다. JDK 6u45 컴파일, JRE 6u45의 UA 16건·CSS 339건·루비 배치 35건과 sourcecheck 2개 파일이 통과했다.
미해결 사항: 시각 순서의 루비 세그먼트와 열, 병합 수준의 독립 방향, 상자 내부 문자 방향과 간격.
다음 작업 번호: P22-16-f3-c5-b.

=== P22-16-f3-c4-c 섞인 루비 주석 수준과 계산 쓰기 모드 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c4-c 및 P22-16-f3-c4 완료.
완료한 내용: 가로 루비의 inter-character 주석과 자손에 vertical-rl 계산값을 적용하고 논리 속성을 해당 축에 맞춘다. 옆 주석을 공백 앞에 순서대로 붙이며 병합 예외와 직전 interlinear 수준에 따른 alternate를 확인했다.
변경 파일: StyleResolver, RubyPairing, BoxBuilder, RubyLayoutTest, LegacyUaStylesTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 기존 코드의 CSS 계산 쓰기 모드가 horizontal-tb였다. 수정 후 JDK 6u45 컴파일과 JRE 6u45 집중 회귀 147건, CSS 전체 339건, sourcecheck 5개 파일이 통과했다.
미해결 사항: 양방향 순서·내부 상자 스타일, 병합과 열 내부 줄 분리의 복합 사례.
다음 작업 번호: P22-16-f3-c5.

=== P22-16-f3-c4-b 가로 루비 옆의 세로 주석 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c4-b 완료.
완료한 내용: 가로 기반 오른쪽에 vertical-rl 주석을 배치한다. 자동 높이가 짧으면 기반 내용 높이까지 늘리고 ruby-align에 따라 정렬한다.
변경 파일: BoxBuilder, RubyLayout, OrthogonalLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 가로 기반 오른쪽에 주석이 배치되지 않았다. 수정 후 JDK 6u45 컴파일, JRE 6u45 회귀 130건 및 sourcecheck 4개 파일이 통과했다. 오른쪽 위치와 배경 픽셀, 주음 부호의 원문 범위를 확인했다.
미해결 사항: CSSOM의 계산 쓰기 모드와 여러 옆 주석·걸친 주석·alternate 조합, 양방향 및 내부 상자 서식.
다음 작업 번호: P22-16-f3-c4-c.

=== P22-16-f3-c4-a 세로 루비의 inter-character 대체 방향 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c4-a 완료.
완료한 내용: ruby-position의 inter-character를 계산값으로 인정한다. vertical-rl·vertical-lr에서는 첫 over 주석과 같은 쪽으로 이어서 배치한다.
변경 파일: PropertyTable, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 inter-character가 alternate로 해석됐다. JDK 6u45 컴파일과 JRE 6u45 회귀 92건, sourcecheck 2개 파일 위반 0건. 직전 줄별 병합 커밋은 Maven 브라우저 패키징 및 루비 30건을 통과했다.
미해결 사항: 가로쓰기에서 inter-character의 세로 주석, 기반 높이와 정렬, 섞인 주석 수준.
다음 작업 번호: P22-16-f3-c4-b.

=== P22-16-f3-c3-c 줄별 루비 병합과 대응 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c3-c 및 P22-16-f3-c3 완료.
완료한 내용: 기반이 허용하는 열 경계에서 루비를 나눈다. 각 줄에 있는 기반과 주석만으로 병합 폭을 계산하고 줄 끝의 접히는 공백을 없앤다.
변경 파일: BoxBuilder, RubyLayout, InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전 코드에서 병합 묶음이 좁은 줄에서도 하나였다. JDK 6u45 컴파일과 JRE 6u45 회귀 127건 통과, sourcecheck 4개 파일 위반 0건.
미해결 사항: inter-character, 양방향 배치 및 내부 상자 서식. 병합과 열 내부의 복합 줄 분리는 P22 상세 기록에 남겼다.
다음 작업 번호: P22-16-f3-c4.

=== P22-16-c4 루비 줄바꿈 이후 배포 JAR 회귀 (2026-12-11) ===
현재 작업 번호: P22-16-c4 후속 패키징 및 호환성 점검.
완료한 내용: 4ee5d57의 제품 코드로 원본 Opus 벡터를 포함한 Maven 전체 회귀를 수행했다. 독립 TLS 검증에서 건너뛴 사례를 Zulu 25 루프백 서버로 다시 실행했다.
변경 파일: docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: mvn -B -o verify 성공. JRE 6u45에서 엔진 892건, TLS 104건, 브라우저 3,918건, 데스크톱 62건 통과. 독립 TLS 5건과 데스크톱 TLS 2건을 별도 실행해 통과했다. 전체 sourcecheck는 4,814개 파일 위반 0건. 예제와 데스크톱 smoke 통과.
미해결 사항: Java Sound 믹서가 없어 실제 라인 2건을 건너뛰었다. 이후 루비 숨김·정렬·병합 변경은 해당 단위의 집중 검증 기록에 있다.
다음 작업 번호: P22-16-f3-c3-c.

=== P22-16-f3-c3-b 같은 줄의 루비 주석 폭 공유 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c3-b 완료.
완료한 내용: merge 수준의 주석 폭을 열 묶음 전체에서 공유한다. auto는 주석이 대응 기반보다 넓으면 공간을 공유한다. 같은 묶음의 separate 수준은 각 열에 정렬한다.
변경 파일: BoxBuilder, RubyLayout, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 긴 주석이 앞 기반 위 공간을 사용할 수 없었다. JDK 6u45 컴파일, JRE 6u45 회귀 125건과 최종 수정 후 루비 28건 통과, sourcecheck 3개 파일 위반 0건.
미해결 사항: 여러 줄에 걸치는 병합의 폭·대응, inter-character·양방향 및 내부 상자 서식.
다음 작업 번호: P22-16-f3-c3-c.

=== P22-16-f3-c3-a 루비 병합값과 주석 숨김 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c3-a 완료.
완료한 내용: ruby-merge의 계산값을 상속한다. merge인 주석 수준에서는 같은 원문과 collapse에 따른 기하 생략을 해제한다.
변경 파일: Prop, PropertyTable, RubyPairing, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전에는 상속한 merge에서 동일 원문 주석이 숨겨졌다. JDK 6u45 컴파일, JRE 6u45 회귀 124건 통과, sourcecheck 4개 파일 위반 0건.
미해결 사항: 실제 주석 폭 공유와 줄 분리, inter-character 및 양방향·내부 상자 규칙.
다음 작업 번호: P22-16-f3-c3-b.

=== P22-16-f3-c2-b 루비 단어와 글자 사이의 간격 배분 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c2-b 및 P22-16-f3-c2 완료.
완료한 내용: space-between과 space-around에 기존 text-justify의 단어·문자 정렬 기회를 사용한다. 정렬 기회가 없으면 중앙에 둔다.
변경 파일: InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 기존 코드에서 space-between이 양 끝에서 떨어졌다. JDK 6u45 컴파일과 JRE 6u45 회귀 123건 통과, sourcecheck 2개 파일 위반 0건.
미해결 사항: 병합한 주석 수준의 간격 분배, inter-character, 양방향 재배열 및 내부 상자 서식.
다음 작업 번호: P22-16-f3-c3.

=== P22-16-f3-c2-a 루비 시작·중앙 정렬 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c2-a 완료.
완료한 내용: ruby-align을 계산·상속 속성으로 등록한다. 루비 열의 폭을 기준으로 각 수준의 내용에 시작 또는 중앙 정렬을 적용한다.
변경 파일: Prop, PropertyTable, PropertyRegistry, RubyLayout, InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전 코드에서 주석 상자 안에 중앙 정렬 여유가 없었다. JDK 6u45 컴파일과 JRE 6u45 회귀 113건이 통과했다. sourcecheck 6개 파일 위반 0건.
미해결 사항: space-between·space-around의 간격 배분, 병합·inter-character·양방향 및 내부 상자 서식.
다음 작업 번호: P22-16-f3-c2-b.

=== P22-16-f3-c1-b 숨긴 루비 주석의 경계 공백 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c1-b 및 P22-16-f3-c1 완료.
완료한 내용: 숨겨진 주석 앞뒤의 접히는 주석 공백을 제거한다. 보존하는 주석 공백과 기반 수준의 독립 공백은 원문 범위를 유지한다.
변경 파일: RubyPairing, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 기존 코드에서 숨긴 주석 앞뒤의 접히는 공백이 남았다. JDK 6u45 컴파일과 JRE 6u45 회귀 120건 통과, sourcecheck 2개 파일 위반 0건.
미해결 사항: ruby-align·ruby-merge와 inter-character, 양방향 및 내부 상자 서식.
다음 작업 번호: P22-16-f3-c2.

=== P22-16-f3-c1-a 같은 원문과 collapse 루비 주석 숨김 (2026-12-11) ===
현재 작업 번호: P22-16-f3-c1-a 완료.
완료한 내용: 기반·주석 대응 후 원문이 같은 주석과 visibility:collapse 주석을 배치에서 제외한다. 숨겨진 걸친 주석이 기반 열 사이의 줄바꿈을 막지 않게 했다.
변경 파일: RubyPairing, BoxBuilder, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 직전 배포 JAR에서 숨겨야 할 주석 두 사례가 배치됐다. JDK 6u45 컴파일, JRE 6u45 회귀 119건 통과, sourcecheck 3개 파일 위반 0건.
미해결 사항: 숨겨진 주석 옆 공백과 ruby-merge의 자동 숨김 예외.
다음 작업 번호: P22-16-f3-c1-b.

=== P22-16 중간 실행 목표와 최종 기준의 P33 반영 (2026-12-11) ===
현재 작업 번호: P22-16 문서 대조.
완료한 내용: 중간 실행 목표 표에 TLS 1.3 양자내성암호의 검증 범위를 추가하고 전체 완료 범위를 P33까지 맞췄다.
변경 파일: AGENTS.md, docs/PROGRESS.md.
검증 결과: AGENTS의 P22-16 및 P33과 실행 목표 표를 대조했다. git diff --check 통과.
미해결 사항: P22-16-f3-c 및 전체 요구사항 최종 대조.
다음 작업 번호: P22-16-f3-c.

=== P22-16-f3-b3-b2 인라인 흐름 안의 루비 줄바꿈 (2026-12-11) ===
현재 작업 번호: P22-16-f3-b3-b2 및 P22-16-f3-b 완료.
완료한 내용: 루비의 첫 조각을 일반 인라인 내용 뒤의 남은 공간에 배치하고, 줄바꿈 금지 경계의 다음 열을 끝 조각과 같은 줄에 유지한다.
변경 파일: InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 기존 코드에서 두 사례가 실패했다. JDK 6u45 컴파일과 JRE 6u45 회귀 117건이 통과했다. sourcecheck 2개 파일 위반 0건.
미해결 사항: 양방향·정렬·병합·숨김과 inter-character. 루비 분리의 상세 제약은 P22 기록에 있다.
다음 작업 번호: P22-16-f3-c.

=== P22-16-f3-b3-b1 서식이 있는 루비 열의 동시 줄바꿈 (2026-12-11) ===
현재 작업 번호: P22-16-f3-b3-b1 완료.
완료한 내용: 인라인 서식이 있는 기반과 주석을 원본 항목 범위에 따라 나눈다. 열린 서식 요소는 이어지는 조각에 유지하고 inline-block은 대응한 한 줄에 통째로 배치한다.
변경 파일: RubyLayout, InlineLayouter, InlineItem, FirstLine, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 직전 배포 JAR에서 서식이 있는 기반이 한 조각인 현상을 재현했다. JDK 6u45 컴파일, JRE 6u45 회귀 107건 통과, sourcecheck 5개 파일 위반 0건.
미해결 사항: 주변 인라인 흐름과 인접 루비 열을 포함한 대기 단위에서 내부 줄바꿈을 적용해야 한다.
다음 작업 번호: P22-16-f3-b3-b2.

=== P22-16-f3-b3-a 텍스트 루비 기반과 주석의 동시 줄바꿈 (2026-12-11) ===
현재 작업 번호: P22-16-f3-b3-a 완료.
완료한 내용: 단일 텍스트 기반과 모든 대응 주석에 소프트 줄바꿈 기회가 있을 때 한 열을 여러 줄에 걸쳐 배치한다. 새 조각마다 원본 노드와 텍스트 범위를 유지한다.
변경 파일: RubyLayout, InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 직전 JAR은 좁은 줄의 기반과 주석을 한 상자로 배치했다. JDK 6u45 컴파일, JRE 6u45 회귀 106건 및 Maven 브라우저 verify의 루비 17건 통과, sourcecheck 3개 파일 위반 0건.
미해결 사항: 자손 서식과 원자적 내용이 있는 루비 내부 줄바꿈, 주변 내용 및 이어지는 열의 줄 경계.
다음 작업 번호: P22-16-f3-b3-b.

=== P22-16-f3-b2-c3 명시적 루비 기반의 뒤 공백 (2026-12-11) ===
현재 작업 번호: P22-16-f3-b2-c3 및 P22-16-f3-b2 완료.
완료한 내용: 기반 끝의 접히는 공백은 같은 줄에 남기고 바깥 줄 끝에서 제거한다. 공백을 포함한 상자의 white-space로 해당 줄바꿈 가능 여부를 판단한다.
변경 파일: LayoutBox, RubyLayout, InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전 JAR에서 같은 줄에 있는 뒤 공백이 사라짐을 재현했다. JDK 6u45 컴파일, JRE 6u45 회귀 105건과 Maven 브라우저 verify의 루비 16건을 통과했다. sourcecheck 4개 파일 위반 0건.
미해결 사항: 기반과 주석의 내부 동시 줄바꿈, 양방향·정렬·병합·숨김 등의 배치 규칙.
다음 작업 번호: P22-16-f3-b3.

=== P22-16-f3-b2-c2 루비 공백의 수준별 보존 (2026-12-11) ===
현재 작업 번호: P22-16-f3-b2-c2 완료.
완료한 내용: 줄 경계에서 공유 공백 열을 수준별로 처리한다. 남은 수준의 폭으로 열을 다시 배치하고 보존한 공백의 원본 위치를 유지한다.
변경 파일: RubyLayout, InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 수정 전에는 줄 경계에서 접히는 수준의 공백도 표시됐다. JDK 6u45 컴파일과 JRE 6u45 회귀 76건, Maven 브라우저 verify의 루비 15건 통과. sourcecheck 3개 파일 위반 0건.
미해결 사항: 명시적 기반 텍스트 자체의 뒤 공백과 열 내부 줄 분리.
다음 작업 번호: P22-16-f3-b2-c3.

=== P22-16-f3-b2-c1 루비 기반 수준의 줄바꿈 (2026-12-11) ===
현재 작업 번호: P22-16-f3-b2-c1 완료.
완료한 내용: 같은 기반 수준의 열 사이에서 rbc의 white-space와 word-break를 적용한다. 인접 기반이 다른 수준에 있으면 루비 컨테이너의 값을 사용한다.
변경 파일: BoxBuilder, RubyLayout, InlineLayouter, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전 JAR에서 rbc의 keep-all에도 한자 기반이 줄바꿈되는 결함을 재현했다. JDK 6u45 컴파일, JRE 6u45 루비·인라인·가로/세로쓰기·그리기 92건 통과, sourcecheck 4개 파일 위반 0건.
미해결 사항: 같은 공백 열의 수준별 보존과 명시적 기반 뒤 공백의 폭 및 원문 범위.
다음 작업 번호: P22-16-f3-b2-c2.

=== P01-02 POM 버전 연동 User-Agent (2026-12-11) ===
현재 작업 번호: P01-02 기본 User-Agent 계약 변경 완료.
완료한 내용: Maven이 기록한 전체 버전에서 메이저·마이너를 추려 기본 User-Agent를 만든다. POM 0.2.0에서 브라우저 초기값, 요청 헤더와 navigator.userAgent에 swingwebpanel/0.2를 사용한다.
변경 파일: browser/pom.xml, 버전 리소스, Version·BrowserSession·ResourceRequest·HostEnvironment·SwingWebPanel, 브라우저 회귀 9개 파일, AGENTS.md, README 두 판, docs/{API_CONTRACT,ARCHITECTURE,FEATURE_MATRIX,PROGRESS}.md.
검증 결과: mvn -B -o -pl browser -am -DskipTests package 성공(JDK 6u45). 합본 JAR로 JRE 6u45의 TestRunner에서 브라우저·공개 API·HTTP·스크립트·AudioWorklet·JAR 검증 106건 통과. sourcecheck Java 14개 파일 위반 0건, git diff --check 통과.
미해결 사항: 이 변경의 집중 검증은 완료했다. 전체 회귀는 이번 작업에서 실행하지 않았다.
다음 작업 번호: P22-16-f3-b2-c.

=== P22-16-f3-b2-b 루비 수준과 세그먼트의 공백 (2026-12-11) ===
현재 작업 번호: P22-16-f3-b2-b 완료.
완료한 내용: 일반 기반·주석의 대응 순서를 보존하면서 내부 공백을 독립 열에 대응한다. 수준 사이 들여쓰기를 버리고 접히는 공백은 가로·세로의 줄 끝에서 제거한다. 암시적 기반 앞에서 분리한 공백은 원본 노드와 오프셋을 가진다.
변경 파일: BoxBuilder, InlineLayouter, RubyLayout, RubyPairing, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전 JAR에서 공백 폭과 원본 노드의 배치가 빠진 사례를 재현했다. JDK 6u45 컴파일, JRE 6u45의 루비·인라인·줄바꿈·세로쓰기·다단·그리기 138건 통과, sourcecheck 5개 파일 위반 0건. Maven 브라우저 패키징과 JRE 6u45 루비 13건 통과.
미해결 사항: 기반 수준의 경계 재정의, 기반 텍스트 내부의 뒤 공백, 같은 공백 열의 수준별 보존 설정, 기반·주석 내부 동시 줄 분리.
다음 작업 번호: P22-16-f3-b2-c.

=== P22-16-f3-b2-a 공백 없는 루비 열의 줄바꿈 (2026-12-11) ===
현재 작업 번호: P22-16-f3-b2-a 완료.
완료한 내용: 루비 기반들을 이어 일반 인라인 텍스트의 규칙으로 줄바꿈 기회를 찾는다. 금지 경계의 열과 걸친 주석이 있는 열 묶음은 같은 줄에 둔다.
변경 파일: InlineLayouter, RubyLayout, RubyLayoutTest, AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: 이전 배포 JAR에서 keep-all인 루비의 기반이 두 줄로 나뉘었다. JDK 6u45 컴파일, JRE 6u45의 루비·인라인·줄바꿈·세로쓰기·그리기 114건 통과, sourcecheck 3개 파일 위반 0건.
미해결 사항: 루비 안의 공백 대응과 줄 끝 제거, 기반 수준에 별도 지정한 스타일의 경계 반영, 기반·주석 내부 동시 줄 분리.
다음 작업 번호: P22-16-f3-b2-b.

=== P22-16-f3-b1 루비 주석의 강제 줄바꿈 억제 (2026-12-11) ===
현재 작업 번호: P22-16-f3-b1 완료.
완료한 내용: 주석의 원문 개행과 br을 접히는 세그먼트 줄바꿈으로 처리한다. 중첩 컨테이너에 적용하고 기반의 줄바꿈과 원문 위치를 보존한다.
변경 파일: BoxBuilder, InlineLayouter, LayoutBox, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전 배포 JAR에서 한 줄이어야 할 주석이 네 줄이었다. JDK 6u45로 컴파일하고 JRE 6u45에서 루비·인라인·줄바꿈·세로쓰기·그리기 회귀 112건 통과. sourcecheck 4개 파일 위반 0건. Maven 브라우저 패키징 및 필터 검증에서 루비 7건 통과.
미해결 사항: 루비 내부 공백의 대응과 열·열 내부 줄 분리, 병합·정렬·숨김·양방향 세부 규칙.
다음 작업 번호: P22-16-f3-b2.

=== P22-16-f3-a 루비 주석의 방향과 그리기 (2026-12-11) ===
현재 작업 번호: P22-16-f3-a 완료.
완료한 내용: 루비의 over, under, alternate와 조합 값을 상속하고 수준 컨테이너별로 적용한다. 가로 기준선은 기반에 맞추고 vertical-rl과 vertical-lr의 주석을 줄 위·아래 방향으로 그린다.
변경 파일: Prop, PropertyTable, PropertyRegistry, BoxBuilder, RubyPairing, RubyLayout, PaintWalker, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전 배포 JAR에서 새 사례 3건 실패. 수정 후 JDK 6u45 컴파일, JRE 6u45 루비·인라인·세로쓰기·다단·선택 및 그리기 회귀 128건 통과, sourcecheck 8개 파일 위반 0건. Maven 브라우저 패키징 및 필터 검증에서 루비 6건 통과.
미해결 사항: 루비의 줄 분리·내부 공백과 inter-character·병합·정렬·숨김·양방향 세부 규칙.
다음 작업 번호: P22-16-f3-b.

=== P22-16-f2 HTML 루비 기반과 주석 대응 (2026-12-11) ===
현재 작업 번호: P22-16-f2 완료.
완료한 내용: 암시적·명시적 기반에 주석을 순서대로 대응시키고 별도 주석 수준, 걸친 주석 및 빈 열을 처리했다. 실제 인라인 배치에서 기반의 기준선과 원래 텍스트 노드·위치를 유지한다.
변경 파일: BoxBuilder, LayoutBox, BlockLayouter, RubyPairing, RubyLayout, RubyLayoutTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 이전 코드에서 새 사례 3건 모두 실패한 것을 재현했다. 수정 후 JDK 6u45 컴파일, JRE 6u45 루비·인라인·쓰기 모드·그리기 회귀 78건 통과, sourcecheck 6개 파일 위반 0건. Maven 브라우저 패키징 및 필터 검증에서 루비 3건 통과.
미해결 사항: 주석 위치의 작성자 지정과 수준별 방향, 줄바꿈, 세로 배치 검증, 루비 내부 공백·숨김·양방향 규칙.
다음 작업 번호: P22-16-f3-a.

=== P22-16-f1 HTML 루비의 기본 CSS 역할 (2026-12-11) ===
현재 작업 번호: P22-16-f1 완료.
완료한 내용: HTML5에 맞춰 기반·주석·컨테이너의 display, 주석의 크기와 문자 서식 기본값을 추가했다. 루비 실제 배치를 다음 두 하위 작업으로 나눴다.
변경 파일: UaStyleSheet, LegacyUaStylesTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 기존 JAR에서 rb의 CSS 역할이 잘못된 것을 재현했다. 수정 후 JDK 6u45 컴파일, JRE 6u45의 UA·인라인·텍스트 그림 38건 통과, sourcecheck 2개 파일 위반 0건. 앞선 innerText 수정은 별도 Maven verify 필터 시험과 패키징 통과.
미해결 사항: 기반과 주석 대응 및 실제 줄 배치와 CSS·HTML의 다른 호환성 항목.
다음 작업 번호: P22-16-f2.

=== P22-16-c4 Opus 원본 벡터 별도 검증 (2026-12-11) ===
현재 작업 번호: P22-16-c4 완료 후 선택 검증.
완료한 내용: 전체 회귀에서 건너뛴 RFC 6716·8251 Opus 벡터를 확보해 같은 배포 JAR에서 재검증했다.
변경 파일: docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 두 다운로드의 SHA-256이 기존 기록과 일치한다. JRE 6u45의 OpusVectorTest 28건 통과, 실패·건너뜀 0건. git diff --check 통과.
미해결 사항: Java Sound 실제 라인·청취, P22-16에 남은 HTML·DOM·CSS 호환성.
다음 작업 번호: P22-16의 남은 호환성 보완.

=== P22-16-b4 줄임표와 innerText 분리 (2026-12-11) ===
현재 작업 번호: P22-16-b4 완료.
완료한 내용: text-overflow가 그림에서 가린 변환 텍스트와 인라인 상자를 innerText에서 읽는다. 그리기와 기하의 기존 색인은 유지하고 논리 텍스트 조회에서 필요한 색인만 지연 생성한다.
변경 파일: 브라우저의 LayoutBox·LayoutResult·TextOverflow·RenderedText·PageRuntimeIntegrationTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 기존 제품에서 줄임표 위치의 innerText 잘림을 재현했다. JDK 6u45 컴파일, JRE 6u45 집중 회귀 64건 통과. sourcecheck 대상 5개 파일 위반 0건, git diff --check 통과.
미해결 사항: 옵션 자손의 개별 서식과 익명 표 상자 일부, 다른 HTML·CSS 호환성.
다음 작업 번호: P22-16의 최종 대조와 남은 호환성 보완.

=== P22-16-c4 배포 JAR의 JRE 6 전체 검증 (2026-12-11) ===
현재 작업 번호: P22-16-c4 완료.
완료한 내용: 이전에 실패한 웹 글꼴과 Web Audio 사례 네 건이 새 배포 JAR의 개별 실행과 Maven 전체 실행에서 모두 통과했다.
변경 파일: AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: mvn -B -o verify 성공. JRE 6u45에서 엔진 892건, TLS 109건, 브라우저 3,885건, 데스크톱 64건 통과. Opus 원본 12건과 Java Sound 실제 라인 2건 건너뜀. 예제 패키징과 데스크톱 JDK 6 smoke 통과.
미해결 사항: 빌드 이후의 innerText 보완 검증과 P22-16의 남은 HTML·DOM·CSS 호환성. 건너뛴 Opus 원본은 별도 실행 중이다.
다음 작업 번호: P22-16의 최종 대조 및 확인된 호환성 항목 보완.

=== P22-16-b3 옵션의 렌더링 텍스트와 CSS (2026-12-11) ===
현재 작업 번호: P22-16-b3 완료.
완료한 내용: select의 가상 옵션 상자에 옵션별 white-space와 text-transform을 적용한다. 일반 인라인 배치의 변환 함수와 옵션 DOM 텍스트 수집을 공유한다.
변경 파일: 브라우저의 HtmlOptionElement·InlineLayouter·TextTransform·RenderedText·PageRuntimeIntegrationTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/p22.md.
검증 결과: 기존 브라우저 JAR에서 공백·문자 변환 회귀를 실패로 확인했다. JDK 6u45 컴파일, JRE 6u45의 DOM·배치 회귀 37건 통과. sourcecheck 5개 파일 위반 0건과 git diff --check 통과.
미해결 사항: innerText의 나머지 특수 서식과 P22-16의 최종 요구사항 대조.
다음 작업 번호: P22-16-c4 배포 JAR 전체 회귀 결과 확인.

=== P22-16-e 화면 다단 분할 기준 대조 (2026-12-11) ===
현재 작업 번호: P22-16-e 완료. P22-16-c4의 전체 회귀는 실행 중.
완료한 내용: 열 분할과 다른 문맥의 규칙, 일반 블록 가장자리 전파, 분할 회피와 배치·렌더링을 두 기준 판본과 기존 시험으로 대조했다. 남은 분할 제약은 CSS-20·CSS-39에 유지한다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/progress/p22.md.
검증 결과: tools/webfetch로 기준 판본 두 개 HTTP 200 확인. JRE 6u45에서 새 브라우저 JAR 복사본의 다단·분할·그리기 35건 통과, git diff --check 통과.
미해결 사항: P22-16-c4 배포 JAR 전체 회귀 결과와 P22-16 최종 요구사항 대조.
다음 작업 번호: P22-16-c4.

=== P18-11 미디어 형식별 검증 대조 및 P18 완료 (2026-12-11) ===
현재 작업 번호: P18-11 및 P18 완료.
완료한 내용: 형식별 자료, 참조 픽셀·PCM, 실패·상태 전이의 근거를 기능 표와 연결했다. 비디오 미지원 표시 시험과 실제 인코더 비교 기록을 바로잡았다.
변경 파일: AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/media-matrix.md.
검증 결과: JRE 6u45에서 새 배포 JAR 복사본을 사용해 이미지·표시 236건, 오디오 참조 21건이 통과했다. 같은 JVM의 32 MiB 힙에서 72 MiB HTTP WAV 재검증 통과. git diff --check 통과.
미해결 사항: P22-16-c4 배포 JAR 회귀, P22-16-e 다단 분할 대조 및 최종 검증. 실제 스피커 청취는 개발자의 샘플 웹게임 확인으로 이월했다.
다음 작업 번호: P22-16-c4.

=== P18-08-d5-c3 활성 재생의 취소·오류 및 자동 재생 (2026-12-11) ===
현재 작업 번호: P18-08-d5-c3와 P18-08 완료.
완료한 내용: 활성 재생의 중단·잘림에서 출력과 스풀을 닫는다. 끝까지 필요한 프레임이 버퍼에 있으면 남은 비오디오 바이트가 늦더라도 허용된 자동 재생을 시작한다.
변경 파일: 브라우저의 MediaElements·MediaPlayer·MediaSpool·AudioIntegrationTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/media-play.md.
검증 결과: JDK 6u45 격리 컴파일, JRE 6u45의 재생·컨트롤·공통 요청·PCM 87건 통과. sourcecheck 대상 4개 파일 위반 0건, git diff --check 통과.
미해결 사항: 전체 미디어 입력 자료·결과 대조와 프로젝트 배포 회귀. 실제 장치 청취는 개발자의 샘플 웹게임 확인으로 이월했다.
다음 작업 번호: P18-11.

=== P18-08-d5-c2 미수신 위치 탐색과 요청 교체 (2026-12-11) ===
현재 작업 번호: P18-08-d5-c2 완료.
완료한 내용: 오디오 수신 중에는 목표 프레임을 받을 때까지 탐색을 보류한다. 새 위치로 바꾸면 이전 위치에 대한 진행과 완료 보고를 건너뛴다.
변경 파일: 브라우저의 MediaElements·MediaPlayer·AudioIntegrationTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/media-play.md.
검증 결과: JDK 6u45 격리 컴파일, JRE 6u45 오디오 요소·재생기·공통 요청·PCM 73건 통과. sourcecheck 대상 3개 파일 위반 0건, git diff --check 통과.
미해결 사항: 활성 재생이나 탐색 중 취소·실패 및 preload·autoplay 조합.
다음 작업 번호: P18-08-d5-c3.

=== P18-08-d5-c1 오디오 버퍼 고갈과 재개 (2026-12-11) ===
현재 작업 번호: P18-08-d5-c1 완료.
완료한 내용: PCM과 장치 큐가 소진되면 미디어 요소에 waiting을 알리고 다음 블록을 받으면 playing을 다시 보고한다. 입력 대기 중에도 재생 스레드가 재생·일시정지·닫기 명령을 확인한다.
변경 파일: 브라우저의 MediaElements·MediaPlayer·PlaybackListener·BufferedPcmSource·AudioIntegrationTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/media-play.md.
검증 결과: JDK 6u45 격리 컴파일, JRE 6u45 오디오 요소·재생기·스풀·PCM 72건 통과. sourcecheck 대상 5개 파일 위반 0건, git diff --check 통과.
미해결 사항: 미수신 위치 탐색과 활성 재생 중의 취소·실패·preload·autoplay 조합.
다음 작업 번호: P18-08-d5-c2.

=== P18-08-d5-b 오디오 요소의 수신 중 PCM 출력 (2026-12-11) ===
현재 작업 번호: P18-08-d5-b 완료.
완료한 내용: 스풀과 PCM 디코더의 수신 프레임으로 오디오 요소의 buffered와 준비 상태를 계산한다. 첫 재생 블록이 도착하면 재생 요청을 처리하며, 전송을 마칠 때 이미 발생한 loadeddata와 canplay를 중복하지 않는다.
변경 파일: 브라우저의 MediaElements·MediaPlayer·ByteSource·BufferedPcmSource·MediaSpool·RawPcmSource·AdpcmSource·AudioIntegrationTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/media-play.md.
검증 결과: JDK 6u45 격리 컴파일. JRE 6u45 오디오 요소·재생기·공통 미디어 요청·WAV·AIFF·AU 94건 통과. sourcecheck 대상 8개 파일 위반 0건, git diff --check 통과.
미해결 사항: 출력 중 버퍼 고갈과 재개, 미수신 위치 탐색, 활성 재생 중 취소·네트워크 실패 및 자동 재생 조합.
다음 작업 번호: P18-08-d5-c.

=== P18-08-d5-a 오디오 요소의 수신 중 메타데이터 (2026-12-11) ===
현재 작업 번호: P18-08-d5-a 완료.
완료한 내용: 오디오 요소는 수신 중에 플레이어를 열어 `HAVE_METADATA`와 `NETWORK_LOADING`을 보고한다. 헤더 인식 뒤 끊어진 응답을 네트워크 오류 코드 2로 분류하고 스풀을 해제한다.
변경 파일: 브라우저의 MediaElements·MediaPlayer·AudioIntegrationTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/media-play.md.
검증 결과: JDK 6u45 격리 컴파일. JRE 6u45에서 AudioIntegrationTest·MediaElementsTest·MediaPlayerTest·PageResourcesTest 65건 통과, sourcecheck 대상 3개 파일 위반 0건, git diff --check 통과.
미해결 사항: 실제 버퍼 범위, 수신 완료 전 PCM 출력, 정체·재개 및 미수신 위치 탐색.
다음 작업 번호: P18-08-d5-b.

=== P18-08-d4-c 압축 오디오의 완료 경로와 코덱별 범위 (2026-12-11) ===
현재 작업 번호: P18-08-d4 완료.
완료한 내용: MP3, ADTS/MP4 AAC, Ogg Vorbis·FLAC·Opus, 네이티브 FLAC, WebM 오디오의 완료 경로를 검증하고 선언 길이와 코덱별 동작을 기능 표에 기록했다.
변경 파일: ReferenceDecodeTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/media-play.md.
검증 결과: JDK 6u45 격리 컴파일. JRE 6u45 ReferenceDecodeTest 21건 통과. 새 사례는 참조 음원 11개가 응답 완료 뒤 기존과 동일한 PCM을 내는지 확인한다. sourcecheck 대상 1개 파일 위반 0건, git diff --check 통과.
미해결 사항: 오디오 요소와 재생기가 수신 중 경로를 사용하도록 연결하고 DOM 상태·이벤트를 검증한다.
다음 작업 번호: P18-08-d5.

=== P18-08-d4-b 수신 중 WAV·AIFF·AU 디코딩 (2026-12-11) ===
현재 작업 번호: P18-08-d4-b 완료.
완료한 내용: 선언 길이가 있는 스풀 본문에 고정 길이 바이트 원천을 제공한다. WAV·AIFF·AU 디코더는 이미 받은 프레임을 읽으며 미수신 범위는 기다린다.
변경 파일: 브라우저의 MediaRequestSource·MediaSpool·AudioDecoders·PageResourcesTest·PcmByteSourceTest, AGENTS.md, docs/PROGRESS.md, docs/progress/media-play.md.
검증 결과: JDK 6u45 격리 컴파일. JRE 6u45 공통 요청·오디오 요소·스풀·PCM 50건 통과. sourcecheck 대상 5개 파일 위반 0건, git diff --check 통과.
미해결 사항: 코덱별 완료 필요 조건과 실제 요소의 수신 중 재생·준비 상태 연결.
다음 작업 번호: P18-08-d4-c.

=== P18-08-d4-a WAV·AIFF 필수 청크에서 헤더 탐색 종료 (2026-12-11) ===
현재 작업 번호: P18-08-d4-a 완료.
완료한 내용: WAV·AIFF 디코더는 형식 정보와 첫 오디오 범위를 찾으면 뒤쪽 청크에 접근하지 않는다.
변경 파일: 브라우저의 WavDecoder·AiffDecoder·PcmByteSourceTest, AGENTS.md, docs/PROGRESS.md, docs/progress/media-play.md.
검증 결과: 이전 코드에서 미수신 뒤쪽 읽기로 새 시험 1건 실패. 수정 후 JDK 6u45 컴파일, JRE 6u45의 PCM·참조 음원 47건 통과, sourcecheck 대상 3개 파일 위반 0건, git diff --check 통과.
미해결 사항: 수신 중 바이트 원천과 코덱 및 요소 준비 상태를 연결한다.
다음 작업 번호: P18-08-d4-b.

=== P18-08-d3 미디어 수신 중 바이트 읽기 (2026-12-11) ===
현재 작업 번호: P18-08-d3 완료.
완료한 내용: 스풀을 사용하는 응답은 완료 전에도 인코딩 바이트를 읽을 수 있다. 전송 성공 시 같은 위치에서 완성된 저장소를 읽고, 잘린 응답과 페이지 취소는 입력 오류로 대기 중인 판독기를 깨운다.
변경 파일: 브라우저의 PageResources·MediaRequestSource·MediaSpool·PageResourcesTest·ByteSourceTest, AGENTS.md, docs/PROGRESS.md, docs/progress/media-play.md.
검증 결과: JDK 6u45 격리 컴파일. JRE 6u45 PageResourcesTest·ByteSourceTest·AudioIntegrationTest 22건 통과. sourcecheck 5개 파일 위반 0건, git diff --check 통과.
미해결 사항: 새 판독기를 코덱과 재생에 연결한다. 1 MiB 이하의 크기가 알려진 비압축 응답은 기존 메모리 캐시 경로를 사용한다.
다음 작업 번호: P18-08-d4.

=== P18-08-d2 오디오 preload 속성과 로더 해석 일치 (2026-12-11) ===
현재 작업 번호: P18-08-d2 완료.
완료한 내용: HTML 열거 속성 규칙으로 media.preload의 IDL과 로더를 통일했다. 원래 속성 문자열을 보존하며 미지정·빈 값·잘못된 값은 기본 auto로 해석한다.
변경 파일: 브라우저의 MediaPreload·DomBridge·DomInterfaces·MemberInstaller·MediaElements·MediaElementsTest, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX}.md, docs/progress/media-play.md.
검증 결과: JDK 6u45 격리 컴파일과 JRE 6u45 MediaElementsTest·DomBindingTest 33건 통과. sourcecheck 대상 6개 파일 위반 0건. git diff --check 통과.
미해결 사항: 전송 완료 전에 쓸 수 있는 인코딩 데이터와 메타데이터 및 재생 상태.
다음 작업 번호: P18-08-d3.

=== P33-04-d ML-DSA TLS 1.3 서버 인증과 P33 완료 (2026-12-11) ===
현재 작업 번호: P33-04-d 및 P33 완료.
완료한 내용: TLS 1.3에서 ML-DSA-44·65·87 서버 CertificateVerify를 협상하고 검증한다. 키 교환과 인증의 사용자 문서·기능 표를 갱신했다.
변경 파일: tls13의 SignatureAlgorithm·ClientHello·ClientHandshake·HandshakeFailureTest, tls13 문서, 루트 README 두 개, AGENTS.md, docs/{PROGRESS,FEATURE_MATRIX,API_CONTRACT}.md, docs/progress/tls-pq.md.
검증 결과: JDK 6u45로 빌드했다. JRE 6u45·7u80 TLS 회귀 각각 109건, JRE 6u45 브라우저 TLS 연동 5건 통과. OpenSSL 4.1.1의 ML-DSA 제한 서버로 독립 HTTPS 세 방식과 Swing 경로 양쪽 JVM에서 응답 확인. sourcecheck 대상 80개 파일 위반 0건.
미해결 사항: 전체 프로젝트 차원의 P18 미디어 네트워크·준비 상태 및 P22 마무리가 남아 있다.
다음 작업 번호: P18-08-d.

=== P33-04-c ML-DSA X.509 인증서 검증 (2026-12-11) ===
현재 작업 번호: P33-04-c 완료.
완료한 내용: RFC 9881의 공개 키와 발급자 서명, OID·길이·AlgorithmIdentifier 및 키 용도 조건을 인증서 파서와 경로 검증에 연결했다.
변경 파일: tls13.crypto의 MlDsa.java, tls13.x509의 SubjectKey·SignatureAlgorithm·PathValidator·X509Cert, MlDsaCertificateTest.java, mldsa-pkix.txt, AGENTS.md, docs/PROGRESS.md, docs/progress/tls-pq.md.
검증 결과: JDK 6u45로 컴파일했다. JRE 6u45·7u80에서 MlDsaCertificateTest·PathValidatorTest·TrustStoreTest 각각 14건 통과. 잘못된 발급자·서명·파라미터·길이·키 용도·이름을 거부했다. sourcecheck 대상 13개 파일 위반 0건.
미해결 사항: TLS 1.3 CertificateVerify 협상과 독립 HTTPS·Swing 상호 운용.
다음 작업 번호: P33-04-d.

=== P33-04-b FIPS 204 ML-DSA 서명 검증 (2026-12-11) ===
현재 작업 번호: P33-04-b 완료.
완료한 내용: ML-DSA-44·65·87 순수 서명 검증과 정규 부호화·계수 범위 검사를 구현했다.
변경 파일: tls13.crypto의 Keccak.java, MlDsa.java, MlDsaPolynomial.java, MlDsaTest.java 및 NIST 시험 자료 mldsa-acvp.txt, AGENTS.md, docs/PROGRESS.md, docs/progress/tls-pq.md.
검증 결과: JDK 6u45로 컴파일했다. JRE 6u45·7u80에서 MlDsaTest와 MlKemTest 각각 합계 5건 통과. NIST ACVP 서명 사례 12개 및 입력 오류 확인. sourcecheck 대상 32개 파일 위반 0건.
미해결 사항: RFC 9881 인증서 사슬과 TLS 1.3 CertificateVerify 연결.
다음 작업 번호: P33-04-c.

=== P33-04-a 양자내성 TLS 서버 인증 설계 (2026-12-11) ===
현재 작업 번호: P33-04-a 완료.
완료한 내용: FIPS 204, RFC 9881 정오표, TLS ML-DSA 초안과 IANA 번호를 대조하고 서명 검증, X.509, TLS 협상 작업으로 나눴다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/progress/tls-pq.md.
검증 결과: FIPS 204 원문과 정오표, RFC 정오표 8699, ACVP sigVer 벡터와 IANA 등록부 조회 성공. OpenSSL 4.1.1의 TLS 서명 목록에서 세 ML-DSA 방식 확인. git diff --check 통과.
미해결 사항: Java 6·7 대상 ML-DSA 구현과 검증, 해당 인증 방식의 TLS 상호 운용. 루트 파일을 지정하는 기존 API는 두 JVM의 루프백 HTTPS로 확인했다.
다음 작업 번호: P33-04-b.

=== P33-03 양자내성 TLS 키 교환 상호 운용 검증 (2026-12-11) ===
현재 작업 번호: P33-03 완료. P33-04는 미완료.
완료한 내용: 독립 OpenSSL 4.1.1에서 Java 6·7 독립 HTTPS 및 SwingWebPanel 경로를 확인했다. 하이브리드 그룹 필수 설정과 기존 호환 설정을 사용자 문서에 기록했다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/FEATURE_MATRIX.md, docs/API_CONTRACT.md, docs/progress/{tls13,tls-pq}.md, 루트 README 두 개, tls13/README.md.
검증 결과: Java 6u45·7u80에서 각각 하이브리드 그룹 3종과 고전 그룹 2개 연결의 HTTP 200·본문, 하이브리드 필수 설정의 협상 실패를 확인했다. 기본 모듈 경로로 시작한 패널이 하이브리드만 허용한 HTTPS 서버에서 원문을 받았다. 생성된 JAR로 OptionalTlsBrowserTest 5건(6u45) 통과. 문서 예제 JDK 6u45 컴파일 및 git diff --check 통과.
미해결 사항: 일반 Maven 데스크톱 회귀는 브라우저 중간 클래스 파일 접근 오류로 시험 컴파일 중단. 같은 JAR로 TLS 연동을 별도 검증했다. ML-DSA 서버 인증과 P18·P22의 기존 항목은 남아 있다.
다음 작업 번호: P33-04.

=== P33-02-c TLS 핸드셰이크 연결 (2026-12-11) ===
현재 작업 번호: P33-02-c 및 P33-02 완료.
완료한 내용: RFC 10024 하이브리드 그룹 세 가지, TLS 1.3 우선 그룹 및 기존 X25519 공유, HelloRetryRequest, 키 스케줄과 사용한 키 정리를 연결했다.
변경 파일: tls13의 Tls13Config, proto/{ClientHello,ClientHandshake,HybridKeyShare}, 프로토콜 시험, AGENTS.md, docs/PROGRESS.md.
검증 결과: JDK 6u45 컴파일 및 JRE 6u45·7u80 TLS TestRunner 스캔 각각 104건 통과. 테스트 독립 JSSE는 Zulu 25를 사용했다. 소스 및 시험 76개 파일 sourcecheck 위반 0건. OpenSSL 4.1.1에서 세 그룹 각각의 성공과 양자내성 필수 설정의 협상 실패를 확인했다.
미해결 사항: 독립 HTTPS 및 패널 검증 결과의 최종 문서 반영과 양자내성 인증.
다음 작업 번호: P33-03.

=== P33-02-b ML-KEM 키 생성과 역캡슐화 (2026-12-11) ===
현재 작업 번호: P33-02-b 완료.
완료한 내용: FIPS 203 ML-KEM-768·1024 클라이언트 연산과 키 폐기를 구현했다. NIST 정오표와 ACVP 원본 자료를 대조했다.
변경 파일: tls13.crypto의 MlKem.java, MlKemPolynomial.java, MlKemTest.java, 시험 자료 mlkem-acvp.txt, AGENTS.md, docs/PROGRESS.md, docs/progress/tls-pq.md.
검증 결과: JDK 6u45로 컴파일했고 JRE 6u45·7u80에서 각각 MlKemTest 3건 통과. 키 생성 8개 및 역캡슐화 8개 벡터, 잘못된 암호문·키, 폐기 시험을 포함한다. 대상 29개 파일 sourcecheck 위반 0건.
미해결 사항: TLS 그룹 연결, 연결 수명에 따른 키 정리, 독립 HTTPS 서버 검증과 보안 한계 문서화.
다음 작업 번호: P33-02-c.

=== P33-02-a SHA-3와 SHAKE (2026-12-11) ===
현재 작업 번호: P33-02-a 완료.
완료한 내용: FIPS 202의 SHA3-256/512 및 SHAKE128/256을 ML-KEM에서 사용할 수 있는 Java 6 구현으로 추가했다.
변경 파일: tls13.crypto의 Keccak.java 및 KeccakTest.java, AGENTS.md, docs/PROGRESS.md, docs/progress/tls-pq.md.
검증 결과: JDK 6u45로 컴파일했고 JRE 6u45·7u80에서 집중 시험이 각각 2건 통과했다. SWP_TLS_SERVER_JAVA_HOME=Zulu 25와 mvn -B -o -pl tls13 -am "-Dtest.filter=tls13" verify로 Java 6 전체 TLS 시험 99건 통과. 두 Java 파일 sourcecheck 위반 0건.
미해결 사항: ML-KEM 키 생성과 역캡슐화, 하이브리드 핸드셰이크와 상호 운용 검증이 남아 있다.
다음 작업 번호: P33-02-b.

=== P33 기준 회귀의 인증서 시험 시계 수정 (2026-12-11) ===
현재 작업 번호: P33-01 후 기준 회귀 정비.
완료한 내용: 신뢰하지 않는 루트 시험이 현재 날짜에 생성한 서버 인증서를 고정된 과거 시각으로 판단하던 문제를 고쳤다.
변경 파일: tls13/src/test/java의 proto/HandshakeFailureTest.java, docs/PROGRESS.md.
검증 결과: 변경 전 TLS 회귀 96건 통과, 1건 실패. 수정 뒤 JDK 6u45로 시험을 컴파일하고 JRE 6u45·7u80에서 testRejectedCertificates 통과.
미해결 사항: 다음 암호 구현 단위의 회귀에서 전체 TLS 시험을 다시 확인한다.
다음 작업 번호: P33-02-a.

=== P33-01 TLS 1.3 양자내성 키 교환 설계 (2026-12-11) ===
현재 작업 번호: P33-01 완료.
완료한 내용: RFC 10024의 하이브리드 그룹 세 가지, 호환 설정, 검증 방향과 실패 정책을 확정했다. 양자내성 인증은 P33-04와 NET-17에서 추적한다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/FEATURE_MATRIX.md, docs/progress/tls-pq.md.
검증 결과: tools/webfetch(Java 25)로 RFC 10024·9954·9846·9881, FIPS 202·203, TLS ML-DSA 초안 06 및 NIST ACVP 자료의 HTTP 200 응답 확인. RFC 10024의 그룹 번호·순서·길이를 설계 표와 대조했다. git diff --check 통과.
미해결 사항: 구현, 실행 검증, 독립 서버와의 상호 운용 검증이 남아 있다.
다음 작업 번호: P33-02-a.

=== P33 계획 및 독립 HTTPS 예제 (2026-12-11) ===
현재 작업 번호: P33 계획 수립. 구현은 시작하지 않음.
완료한 내용: 사용자 요청으로 TLS 1.3 양자내성암호를 다음 필수 작업 P33으로 추가하고, Java 6·7 독립 HTTPS 예제를 영문·한글 README에 기록했다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/FEATURE_MATRIX.md, README.md, README.ko.md.
검증 결과: 두 README의 Java 예제가 동일함을 비교하고 JDK 6u45 javac -source 1.6 -target 1.6으로 TLS 모듈 소스와 함께 컴파일했다. git diff --check 통과. 실제 네트워크 실행은 하지 않았다.
미해결 사항: 양자내성 키 교환 및 관련 인증·서명은 미구현. 대상 표준과 세부 범위는 P33-01에서 조사한다. 기존 P22 미해결 사항은 유지한다.
다음 작업 번호: P33-01.

=== P32-08-a·09 실행 JAR과 배포 검증, P32 완료 (2026-11-28) ===
현재 작업 번호: P32-01~09 완료.
완료한 내용: Java 6·7에서만 앱의 선택 TLS를 활성화한다. 배포 JAR의 모듈 경계, Mozilla CCADB 루트 자료와 라이선스를 확인하고 API·기능 표·사용 문서를 갱신했다.
변경 파일: AGENTS.md, docs/{PROGRESS,API_CONTRACT,FEATURE_MATRIX,ARCHITECTURE}.md, docs/progress/tls13.md, 루트 README 두 개, tls13·desktopapp 문서.
검증 결과: 전체 실행에서 엔진 892건, TLS 97건, 브라우저 3,872건 통과. 별도 앱 전체 시험 64건과 최종 브라우저 네트워크 시험 47건 통과. 최종 실행 JAR smoke 6u45·7u80은 모듈, 8u202·25는 JRE. JRE 7u80·8u202 TLS 시험 각각 97건 통과. sourcecheck 위반 0건.
미해결 사항: 전체 브라우저 회귀의 Web Audio 실패 3건은 변경 전 코드에서도 재현했으며 P22-16-c4에 남는다. Opus 전체 벡터 미설치로 12건을 건너뛰었다.
다음 작업 번호: P22 및 실환경 마무리(AGENTS.md 진행 순서 7).

=== P32-07 브라우저 TLS 연동과 P32-08-b 실제 앱 창 검증 (2026-11-28) ===
현재 작업 번호: P32-07 완료. P32-08-b 완료, P32-08-a 실행 JAR 확인 중.
완료한 내용: 선택 TLS API와 SSL 훅, 협상 실패에 한하는 JSSE 재시도를 구현했다. 데스크톱 앱의 Java 버전 탐지, 모든 패널의 활성화와 도움말 표시를 추가했다.
변경 파일: browser/SwingWebPanel·net/OptionalTlsModule·HttpFetcher, desktopapp의 TLS 정책·패널·진입점·조립, tls13의 시험 서버·시험 JAR, 계약·기능 표·uicheck 기록.
검증 결과: JRE 6u45 독립 브라우저 시험 1건과 루프백 연동 5건 통과. Java 6u45·7u80 실제 창에서 공개 TLS 1.3 및 TLS 1.2 전용 페이지의 HTTPS 주소와 제목을 확인했다.
미해결 사항: 실행 JAR smoke, 최종 전체 회귀와 라이선스 확인이 남았다. Java 6의 badssl 실제 창에서 본문 큰 글자가 일부만 표시됐다.
다음 작업 번호: P32-08-a, P32-09

=== P32-05-c·P32-06 독립 JSSE 상호 운용, 실제 사이트 및 성능 검증 (2026-11-28) ===
현재 작업 번호: P32-05(a~e) 및 P32-06(a~c) 완료.
완료한 내용: Zulu 25 루프백 서버로 두 TLS 버전과 정책·인증서 오류를 검증했다. Java 6u45·7u80의 실제 HTTPS 응답과 처리량을 기록했다.
변경 파일: tls13/src/test의 JsseServer·JsseFixture·JsseInteropTest, tools/tlsvectors의 LiveProbe·빌드·문서, docs/progress/tls13.md, AGENTS.md.
검증 결과: 모듈 회귀 97건씩 통과(JRE 6u45·7u80·8u202), Java 6·7에서 조사 대상 14개 호스트와 TLS 1.2 전용 주소의 HTTPS 응답 확인, 잘못된 인증서 4건 거부.
미해결 사항: 실제 HTTPS와 성능의 조건·결과는 docs/progress/tls13.md 6절에 있다. 브라우저와 앱 연동은 이어서 검증한다.
다음 작업 번호: P32-07

=== P32-05-a·b·d·e TLS 1.3·1.2 핸드셰이크, 레코드 계층, JSSE 소켓 ===
현재 작업 번호: P32-05 (a, b, d, e 완료. c 는 P32-06 의 상호 운용 서버와 함께 진행)
완료한 내용:
 - tls13 모듈의 프로토콜 계층(proto: RecordLayer, HandshakeIo, ClientHello, ServerHello, ClientHandshake, Connection, CipherSuite, Parameters)과
   공개 진입점(Tls13SocketFactory, Tls13Config, Tls13Exception, Tls13Failures)을 구현했다. TlsSocket/TlsSession 은 패키지 전용 JSSE 구현이다.
 - ClientHello 하나로 TLS 1.3 과 1.2 를 제안하고 서버가 고른 버전으로 진행한다. 세션 재개·재협상·클라이언트 인증서는 없다.
 - 실패를 종류로 구분한다(NEGOTIATION, CERTIFICATE, PROTOCOL, PEER_ALERT). JRE 로 다시 시도해도 되는 것은 NEGOTIATION 뿐이다.
 - 인수 없는 createSocket() 을 거절해 JRE 의 HttpsURLConnection 이 호스트 이름과 함께 소켓을 넘기게 한다(SNI 전송).
 - 시험용 TLS 서버(proto.ScriptedServer: 결함 주입, 조각·패딩·손상 레코드)와 공용 자료(proto.TlsFixture)를 만들었다.
변경 파일: tls13/src/main/java/.../tls13/{Tls13SocketFactory,Tls13Config,Tls13Exception,Tls13Failures,TlsSocket,TlsSession}.java,
 tls13/src/main/java/.../tls13/proto/*, tls13/src/main/java/.../tls13/crypto/Ecdh.java(개인 스칼라 생성자 공개),
 tls13/src/test/java/.../tls13/proto/{Rfc8448TraceTest,HandshakeTest,HandshakeFailureTest,RecordProtocolTest,SocketFactoryTest,ScriptedServer,TlsFixture}.java,
 tls13/AGENTS.md, docs/progress/tls13.md(5절), AGENTS.md(P32-05-a·b·d·e 완료 표시)
검증 결과:
 - mvn -B -o -pl tls13 -am "-Dtest.filter=tls13" verify (Maven 은 Zulu 25, 컴파일과 시험은 JDK 6u45): 92 passed, 0 failed, 0 skipped. BUILD SUCCESS.
 - proto 시험 30건을 JDK 7u80, JDK 8u202, Zulu 25 의 java 로도 실행: 모두 통과(JDK 6 으로 컴파일한 클래스).
 - tools\sourcecheck\run.bat tls13: 0 violation(s).
 - RFC 8448 추적 재현(3·5·7절)에서 클라이언트가 쓴 레코드가 추적과 바이트 단위로 같다.
미해결 사항:
 - P32-05-c: 시험 서버는 모듈의 암호 기본 요소로 만든 것이라 TLS 1.2 의 "독립 구현이 만든 서버 메시지" 검증이 아니다.
   JSSE 서버(더 새 JDK)의 메시지로 확인하는 일은 P32-06 의 상호 운용 서버와 함께 한다.
 - 실제 사이트 연결과 성능 측정은 P32-06, 브라우저 연결은 P32-07, desktopapp 은 P32-08.
다음 작업 번호: P32-05-c, P32-06
-----------------------------------------------------------------------------------------------
=== P32-04 X.509 해석·경로 검증·신뢰 저장소 완료 (2026-11-28) ===
현재 작업 번호: P32-04(a~c) 완료. P32-05 진행 중.
완료한 내용: (P32-04-c) tools/cabundle: CCADB "Mozilla Included CA Certificate Report" CSV 를 모듈 자료 mozilla-roots.txt 로 변환(웹 사이트 신뢰 비트가 있는 루트만, 지문 대조, 불신 날짜와 적용 제약 옮김, 지문 순 정렬). 2026-11-28 에 tools/webfetch 로 받은 보고서(460,554 바이트, SHA-256 f069fdc3699ef77359b3d7bc8ded208e473234b59c61065e507fd7210ad591b9)에서 루트 112개. META-INF/LICENSE-ccadb.txt(출처 고지 + CDLA-Permissive-2.0 문구, SPDX license-list-data 에서 2026-11-28 조회). (P32-04-a 마무리) tools/tlsvectors 에 ChainCapture(실제 HTTPS 서버의 사슬 기록) 추가, 14개 호스트의 사슬을 real-chains.txt 로 기록. 시험 x509.TrustStoreTest(내장 목록 적재와 루트별 키·CA 확인, 실제 사슬 검증과 네 가지 거부, KeyStore 저장소, 목록 형식 오류).
변경 파일: tools/cabundle/(신규), tools/tlsvectors/{src/tlsvectors/ChainCapture.java(신규),build.bat,AGENTS.md,README.md}, tls13/src/main/resources/{META-INF/LICENSE-ccadb.txt,org/.../x509/mozilla-roots.txt}(신규), tls13/src/test/resources/real-chains.txt(신규), tls13/src/test/java/.../x509/TrustStoreTest.java(신규), tls13/AGENTS.md, docs/ARCHITECTURE.md, docs/progress/tls13.md(4절), AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl tls13 -am "-Dtest.filter=tls13" verify(Maven 3.8.9 를 Zulu 25 로 실행, 컴파일·시험은 JDK 6u45, Windows 10): BUILD SUCCESS, 모듈 시험 62건 통과/0 실패/0 건너뜀. JAR(169,663 바이트)에 META-INF/LICENSE-ccadb.txt 와 x509/mozilla-roots.txt 가 들어 있다. tools\cabundle\build.bat 종료 코드 0, run.bat 종료 코드 0(루트 112개, 저장소의 자료와 같은 파일), 인수 없음은 1, 잘못된 입력은 2. tools\tlsvectors\build.bat 종료 코드 0(ChainCapture 포함). sourcecheck(tls13, tools/cabundle, tools/tlsvectors, docs/ARCHITECTURE.md) 위반 0건.
미해결 사항: tools/cabundle 의 sh 스크립트는 실행해 보지 않았다. 한계는 docs/progress/tls13.md 4.3절(폐기 확인 없음, SCT 미확인, 이름의 바이트 비교, 정책 확장 미강제).
다음 작업 번호: P32-05-a
-----------------------------------------------------------------------------------------------
=== P32-04-a·b 진행: X.509 해석, 경로 검증, 호스트 이름 검증 (2026-11-28) ===
현재 작업 번호: P32-04-b 완료. P32-04-a 는 구현과 생성 인증서 시험을 마쳤고 실제 사이트 인증서 시험이 남았다(P32-04-c 의 루트 목록과 함께 한다). P32-04-c 진행 중.
완료한 내용: x509.Der(엄격한 DER: 한 바이트 태그, 확정·최소 길이, 최소 INTEGER, OID, 이름 붙은 비트), X509Exception(Reason 열거형), SubjectKey(RSA, P-256/384/521 EC, 그 밖은 지원하지 않는 키로 보관), SignatureAlgorithm(인증서 AlgorithmIdentifier 와 TLS SignatureScheme, RSA PKCS #1 v1.5·PSS·ECDSA 검증, SHA-1·MD5 는 WEAK_SIGNATURE), X509Cert(버전·일련번호·이름·유효 기간·키·서명과 basicConstraints, keyUsage, extendedKeyUsage, subjectAltName, nameConstraints, 모르는 critical 확장), NameConstraints, HostNames(subjectAltName 만 사용, 맨 왼쪽 레이블 전체 와일드카드, IP 리터럴), TrustRoot, TrustStore(내장 목록 읽기, KeyStore, 인증서 목록, 제한 부여), PathValidator. 시험 도우미 DerWriter, TestKey, CertBuilder.
변경 파일: tls13/src/main/java/.../x509/(신규 9개), tls13/src/test/java/.../{DerWriter,TestKey,CertBuilder}.java, tls13/src/test/java/.../x509/{X509ParseTest,PathValidatorTest,HostNamesTest}.java, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 컴파일해 자체 실행기로 실행(Windows 10): x509 시험 18건 통과/0 실패(X509ParseTest 6: 모든 길이에서 자른 인증서와 바이트 하나씩 바꾼 인증서가 MALFORMED 로만 끝남 포함, PathValidatorTest 8, HostNamesTest 4). sourcecheck 위반 0건.
미해결 사항: 내장 루트 목록 자료(mozilla-roots.txt)가 아직 없어 TrustStore.mozilla() 는 예외를 던진다(P32-04-c 에서 만든다).
다음 작업 번호: P32-04-c
-----------------------------------------------------------------------------------------------
=== P32-03-f RSA 서명 검증, 대조 벡터 도구 tools/tlsvectors, P32-03 완료 (2026-11-28) ===
현재 작업 번호: P32-03-f 완료, P32-03(a~f) 완료. P32-04 진행 중.
완료한 내용: crypto.RsaVerify(RSASSA-PKCS1-v1_5 와 RSASSA-PSS 검증. 서명 길이 = 법 길이, s < n, 홀수 법, 3 이상의 홀수 지수). tools/tlsvectors(Java 6 문법 소스, 실행은 TLSVECTORS_JAVA_HOME 의 Java 11 이상. GCMParameterSpec 과 Cipher.updateAAD 는 리플렉션으로 호출. JRE 6 으로 실행하면 종료 코드 2)와 그 build/run 스크립트(sh, bat), AGENTS.md, README.md. 생성한 대조 자료 tls13/src/test/resources/jca-vectors.txt(168건, 머리 줄에 jre: 25 (Azul Systems, Inc.)). 시험 crypto.RsaVerifyTest, crypto.JcaCrossCheckTest. docs/ARCHITECTURE.md 도구 표와 tls13/AGENTS.md 구조 표 갱신.
변경 파일: tls13/src/main/java/.../crypto/RsaVerify.java, tls13/src/test/java/.../crypto/{RsaVerifyTest,JcaCrossCheckTest}.java, tls13/src/test/resources/jca-vectors.txt, tools/tlsvectors/(신규), docs/ARCHITECTURE.md, tls13/AGENTS.md, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 컴파일해 자체 실행기로 모듈 전체 실행(Windows 10): 40건 통과/0 실패/0 건너뜀(약 14초). 도구: tools\tlsvectors\build.bat 종료 코드 0, run.bat(Zulu 25) 종료 코드 0·172줄, run.bat(JDK 6u45) 종료 코드 2. sourcecheck(tls13, tools/tlsvectors, docs/ARCHITECTURE.md) 위반 0건. 작업 중 문서 치환 스크립트의 배열 구문 실수로 docs/ARCHITECTURE.md 와 tls13/AGENTS.md 의 줄바꿈이 깨졌으나 커밋 전에 git 으로 되돌리고 다시 적용했다(diff 는 각각 1줄, 3줄 추가).
미해결 사항: Maven 경로(mvn -pl tls13 -am verify)의 전체 실행은 P32-04 뒤에 함께 한다. TLS 1.2 PRF 의 SHA-384 와 KeyUpdate 비밀은 상호 운용(P32-06)에서 확인한다.
다음 작업 번호: P32-04-a
-----------------------------------------------------------------------------------------------
=== P32-03-e NIST 곡선의 ECDH 와 ECDSA 검증 (2026-11-28) ===
현재 작업 번호: P32-03-e 완료. P32-03-f 진행 중.
완료한 내용: crypto.EcCurve(y^2 = x^3 - 3x + b 의 P-256/P-384/P-521. BigInteger 위의 야코비 좌표 덧셈·두 배, 비밀 스칼라용 몽고메리 사다리 multiply, 공개 값용 multiplyTwo(u1*G + u2*Q), 비압축 점 decodePoint(길이·접두사·범위·곡선 방정식 검증)·encodePoint), crypto.Ecdh(기각 추출로 [1, n-1] 스칼라, 공유 비밀은 x 좌표), crypto.Ecdsa.verify(r·s 범위, 해시 왼쪽 비트, 공개 키의 곡선 검사). 시험 도우미 Vectors(줄 단위 벡터 자료 읽기)와 자료 ec-vectors.txt(RFC 6979, RFC 5903 원문에서 스크립트로 추출).
변경 파일: tls13/src/main/java/.../crypto/{EcCurve,Ecdh,Ecdsa}.java, tls13/src/test/java/.../{Vectors.java,crypto/EcTest.java}, tls13/src/test/resources/ec-vectors.txt, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 컴파일해 자체 실행기로 실행(Windows 10): EcTest 6건 통과/0 실패(약 3.7초). sourcecheck 위반 0건.
미해결 사항: P-256/P-384 ECDH 는 BigInteger 라 상수 시간이 아니다(docs/progress/tls13.md 1.6절의 한계). 더 새 JRE(JCA)가 만든 서명과의 대조는 P32-03-f 의 대조 자료에서 함께 한다.
다음 작업 번호: P32-03-f
-----------------------------------------------------------------------------------------------
=== P32-03-d X25519 (2026-11-28) ===
현재 작업 번호: P32-03-d 완료. P32-03-e 진행 중.
완료한 내용: crypto.X25519(RFC 7748. publicKey, sharedSecret. 스칼라 클램프, u 의 최상위 비트 무시, 비밀에 따른 분기 없는 사다리, 결과가 모두 0 이면 SSLException).
변경 파일: tls13/src/main/java/.../crypto/X25519.java, tls13/src/test/java/.../crypto/X25519Test.java, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 컴파일해 자체 실행기로 실행(Windows 10): X25519Test 4건 통과/0 실패(1,000회 반복 약 2초). sourcecheck 위반 0건.
미해결 사항: 없음.
다음 작업 번호: P32-03-e
-----------------------------------------------------------------------------------------------
=== P32-03-c ChaCha20-Poly1305 (2026-11-28) ===
현재 작업 번호: P32-03-c 완료. P32-03-d 진행 중.
완료한 내용: crypto.ChaCha20Poly1305(RFC 8439 의 AEAD. 카운터 0 블록이 일회용 Poly1305 키, 데이터는 카운터 1부터. 태그를 먼저 검증), crypto.Poly1305(26비트 림, 최종 감산을 마스크로 선택).
변경 파일: tls13/src/main/java/.../crypto/{ChaCha20Poly1305,Poly1305}.java, tls13/src/test/java/.../crypto/ChaChaPolyTest.java, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 컴파일해 자체 실행기로 실행(Windows 10): ChaChaPolyTest 5건 통과/0 실패. 임시 측정: seal 약 130 MB/s(16 KiB 레코드). sourcecheck 위반 0건.
미해결 사항: 없음.
다음 작업 번호: P32-03-d
-----------------------------------------------------------------------------------------------
=== P32-03-b AES(비트슬라이스)와 AES-GCM (2026-11-28) ===
현재 작업 번호: P32-03-b 완료. P32-03-c 진행 중.
완료한 내용: crypto.Aes(128/192/256비트 키의 암호화. 상태를 long 여덟 개의 비트 평면으로 두고 S-box 는 Boyar-Peralta 113 게이트 회로, ShiftRows·MixColumns 는 마스크와 이동. 표 조회와 비밀에 따른 분기가 없다. 키 확장의 SubWord 도 같은 회로), Ghash(구멍 기법의 캐리리스 64비트 곱과 카라추바, x^128 = x^7+x^2+x+1 접기), AesGcm(96비트 nonce, 128비트 태그, 태그를 먼저 검증한 뒤 복호화), 인터페이스 Aead.
변경 파일: tls13/src/main/java/.../crypto/{Aead,Aes,AesGcm,Ghash}.java, tls13/src/test/java/.../crypto/AesGcmTest.java, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 컴파일해 자체 실행기로 실행(Windows 10): AesGcmTest 6건 통과/0 실패. 임시 측정(저장소 밖 벤치): AES-128-GCM seal 약 13~16 MB/s(16 KiB 레코드, JDK 6u45 64비트). sourcecheck 위반 0건.
미해결 사항: 임의 길이·키에 대한 더 새 JRE(JCA)와의 대조는 P32-03 의 공통 대조 자료(tools/tlsvectors)에서 추가한다.
다음 작업 번호: P32-03-c
-----------------------------------------------------------------------------------------------
=== P32-03-a 해시·HMAC·HKDF·TLS 1.3 키 스케줄·TLS 1.2 PRF (2026-11-28) ===
현재 작업 번호: P32-03-a 완료. P32-03-b 진행 중.
완료한 내용: crypto.HashAlg(JRE MessageDigest 위의 SHA-256/384/512 와 직접 계산하는 HMAC. javax.crypto 를 쓰지 않아 빈 키도 된다), Hkdf(extract, expand, HKDF-Expand-Label, Derive-Secret), KeySchedule13(early → handshake → master 단계와 트래픽 비밀, 키·IV, Finished MAC, KeyUpdate 비밀), Prf12(TLS 1.2 PRF). 시험 도우미 Rfc8448: RFC 8448 원문(시험 자료)을 해석해 단계별 옥텟 문자열을 준다.
변경 파일: tls13/src/main/java/.../crypto/{HashAlg,Hkdf,KeySchedule13,Prf12}.java, tls13/src/test/java/.../{Rfc8448.java,crypto/KdfTest.java}, tls13/src/test/resources/rfc8448.txt(tools/webfetch 로 2026-11-27 에 https://www.rfc-editor.org/rfc/rfc8448.txt 에서 받음), AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 컴파일해 자체 실행기로 실행(Windows 10): KdfTest 6건 통과/0 실패. RFC 4231(HMAC 사례 1, 2, 6), RFC 5869 사례 1~3, RFC 8448 3절(early secret, c/s hs traffic, 서버 핸드셰이크 키·IV, 서버 Finished, c/s ap traffic, 클라이언트 응용 키·IV), TLS 1.2 PRF SHA-256 공개 벡터(100바이트). sourcecheck 위반 0건.
미해결 사항: TLS 1.2 PRF 의 SHA-384 는 길이만 확인했다(P32-06 의 상호 운용으로 확인한다). KeyUpdate 비밀은 RFC 8448 에 벡터가 없어 길이만 확인했다(P32-06).
다음 작업 번호: P32-03-b
-----------------------------------------------------------------------------------------------
=== P32-02 tls13 모듈 골격 (2026-11-27) ===
현재 작업 번호: P32-02 완료. P32-03 진행 중.
완료한 내용: Maven 하위 모듈 tls13/(swingwebpanel-tls13, 산출물 tls13/target/swingwebpanel-tls13.jar)을 만들어 부모 POM 의 engine 뒤에 등록했다. 실행·컴파일 의존성은 없고 시험 범위에서만 엔진의 시험 지원 JAR 을 쓴다. 첫 클래스 crypto.Bytes(분기 없는 비교, 지우기, 엔디언 도우미), 시험 도우미 Hex, 경계 시험 ModuleBoundaryTest(컴파일된 클래스의 상수 풀에 엔진·브라우저·AWT/Swing·sun.*·프로세스·네이티브·java.security.Security 참조가 없음). tls13/README.md, tls13/AGENTS.md. tools/sourcecheck 기본 경로와 시험 자료 예외에 tls13 추가, docs/ARCHITECTURE.md, 루트 README 두 개, javadoc.sh/javadoc.bat 에 모듈 추가.
변경 파일: pom.xml, tls13/(신규), tools/sourcecheck/src/sourcecheck/SourceCheck.java, tools/sourcecheck/AGENTS.md, docs/ARCHITECTURE.md, README.md, README.ko.md, javadoc.sh, javadoc.bat, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl tls13 -am "-Dtest.filter=tls13" verify(Maven 3.8.9 를 Zulu 25 로 실행, 컴파일·시험은 JDK 6u45, Windows 10): BUILD SUCCESS, 모듈 시험 2건 통과/0 실패/0 건너뜀. sourcecheck --selftest 통과, sourcecheck(tls13, tools/sourcecheck, 바꾼 문서와 스크립트) 위반 0건/25 파일. javadoc 스크립트는 실행해 보지 않았다.
미해결 사항: 없음.
다음 작업 번호: P32-03-a
-----------------------------------------------------------------------------------------------
=== P32-01 tls13 모듈의 범위·구조 확정 (2026-11-27) ===
현재 작업 번호: P32-01 완료. P32-02 진행 중.
완료한 내용: docs/progress/tls13.md 를 만들어 모듈(디렉터리 tls13/, swingwebpanel-tls13, 패키지 org.duckdns.hjow.swingwebpanel.tls13 과 하위 crypto·x509·proto), 공개 진입점(Tls13SocketFactory, Tls13Config, Tls13Failures), TLS 1.3·1.2 범위, 남은 세부 결정(Ed25519 미구현, P-521 은 인증서 서명 검증만, OCSP 스테이플링 미요청, SHA-1 서명·2048비트 미만 RSA 거부, 잘린 연결은 EOF), 암호 구현 방침(AES 비트슬라이스, 표 없는 GHASH, X25519 16림, P-256/P-384 는 BigInteger 라 상수 시간 아님), 성능 목표, 검증 자료 출처를 기록했다.
변경 파일: docs/progress/tls13.md(신규), AGENTS.md(P32-01), 이 문서.
검증 결과: 문서만 바꿨다. sourcecheck 는 커밋 전에 확인했다(위반 0건).
미해결 사항: 없음.
다음 작업 번호: P32-02
-----------------------------------------------------------------------------------------------
=== P32 계획 갱신: 루트 인증서 원본의 라이선스 확인과 결정 (2026-11-27) ===
현재 작업 번호: 계획 문서 갱신(사용자 요청: Mozilla CA 목록의 라이선스 확인). 구현은 하지 않았다.
완료한 내용: Mozilla CA 목록의 라이선스가 원본에 따라 다름을 확인했다. NSS certdata.txt 는 파일 머리에 MPL 2.0 고지가 있다(hg.mozilla.org NSS tip 과 Firefox release 브랜치의 GitHub 사본 둘 다). Mozilla CA FAQ("Can I use Mozilla's set of CA certificates?")의 "Data Usage Terms" 는 CCADB 이용 조건을 가리키며, CCADB 자료는 CDLA-Permissive-2.0(라이선스 문구 동봉과 CCADB 출처 표시 필요)이다. CCADB 의 "Mozilla Included CA Certificate Report" CSV 에는 PEM, Trust Bits, Distrust for TLS After Date, Mozilla Applied Constraints 열이 있다. MPL 2.0 은 파일 단위 카피레프트라(1.7 Larger Work, 1.10 Modifications, 3.3) certdata.txt 를 써도 서브프로젝트 전체를 MPL 로 할 필요는 없다는 점도 확인했다(이 저장소는 이미 MPL 2.0 인 Public Suffix List 를 Apache 2.0 브라우저 모듈 안에 파일 단위로 넣고 있다). 사용자 결정: CCADB 목록을 원본으로 하고 TLS 모듈은 Apache 2.0 을 유지한다(certdata.txt 는 쓰지 않음). AGENTS.md P32 의 사용자 결정, P32-01 루트 인증서 항목(출처, 라이선스, 생성, Mozilla 의 추가 신뢰 변경 중 반영 범위), P32-02(POM 라이선스 상속), P32-04-c, P32-09(라이선스 고지 확인), 진행 순서 6 을 고쳤다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 문서만 바꿨다. 원문 확인(2026-11-27): MPL 2.0 본문(https://www.mozilla.org/media/MPL/2.0/index.txt), https://wiki.mozilla.org/CA/FAQ, https://www.ccadb.org/rootstores/usage, CCADB 보고서 CSV 두 개의 머리 줄, https://wiki.mozilla.org/CA/Additional_Trust_Changes(항목: EV, OneCRL, Distrust After, Kamu SM, Symantec). 받은 파일은 세션 임시 폴더에만 두고 저장소에 넣지 않았다. tools\sourcecheck\run.bat AGENTS.md docs\PROGRESS.md: 위반 0건/2 파일.
미해결 사항: CDLA-Permissive-2.0 본문은 P32-04-c 에서 받아 리소스와 함께 배포한다. OneCRL(중간 인증서 폐기)은 반영하지 않는 한계로 남는다.
다음 작업 번호: P32-01
-----------------------------------------------------------------------------------------------
=== P32 계획 갱신: TLS 1.2 포함, 루트 인증서 정책 확정 (2026-11-27) ===
현재 작업 번호: 계획 문서 갱신(사용자 결정 반영). 구현은 하지 않았다.
완료한 내용: 사용자 결정 두 가지를 AGENTS.md 의 P32 에 반영했다. (1) 모듈에 TLS 1.2 도 구현한다: ClientHello 는 1.3 과 1.2 를 제안하고, 1.2 를 고른 서버에는 다운그레이드 표식을 검사한다. TLS 1.2 는 RFC 9325 권고에 따라 ECDHE + AEAD 스위트 여섯 개만 제안하고(x25519/secp256r1/secp384r1, extended_master_secret 항상 제안, renegotiation_info 빈 값), 세션 재개·재협상·CBC·RC4·3DES·정적 RSA·DHE·TLS 1.0/1.1 은 구현하지 않는다. (2) 루트 인증서는 작업 시점(P32-04-c)의 최신 Mozilla CA 목록을 넣고 자동 갱신은 하지 않는다: 원본은 NSS certdata.txt(기본안), 실행 중·빌드 중에 내려받지 않고 생성한 리소스를 커밋하며, 바꿀 때는 개발자가 도구를 다시 실행해 새 판을 낸다. 함께 바꾼 것: P32-03-a 에 TLS 1.2 PRF, P32-05 를 a~e 로 다시 나눔(c: TLS 1.2 핸드셰이크, d: 오류와 협상 실패의 구분, e: JSSE 소켓), P32-06 에 TLS 1.2 상호 운용 사례, P32-07 의 JRE 재시도는 협상 실패일 때만 하고 인증서·서명·Finished 실패와 다운그레이드 표식에는 하지 않음(모듈이 거부한 인증서를 JRE 의 낡은 목록이 받아들이거나 공격자가 약한 경로로 내리는 것을 막기 위해), 단계 제목과 진행 순서·중간 실행 목표 표의 이름을 "TLS 1.3·1.2" 로 바꿈.
변경 파일: AGENTS.md(P22-16, 진행 순서, P32 절, 중간 실행 목표 표), 이 문서.
검증 결과: 문서만 바꿨다. NSS certdata.txt 가 https://hg.mozilla.org/projects/nss/raw-file/tip/lib/ckfw/builtins/certdata.txt 에서 HTTP 200(1,338,990 바이트)으로 받아지고 머리에 MPL 2.0 고지가 있음을 확인했다(2026-11-27, 파일은 저장하지 않음). CCADB 의 Mozilla 포함 루트 목록(웹 신뢰)도 HTTP 200 이었다. tools\sourcecheck\run.bat AGENTS.md docs\PROGRESS.md: 위반 0건/2 파일.
미해결 사항: 모듈·메서드 이름은 "TLS 1.3 모듈" 을 따른 기본안(tls13, setTls13ModuleEnabled)이며 TLS 1.2 도 처리한다. 7u80 의 SNI 레이어링 동작은 P32-05-e 에서 확인한다.
다음 작업 번호: P32-01
-----------------------------------------------------------------------------------------------
=== P32 계획 추가: Java 6·7용 TLS 1.3 자체 구현 모듈 (2026-11-27) ===
현재 작업 번호: 계획 문서 갱신(사용자 요청). 구현은 하지 않았다.
완료한 내용: 사용자 요구를 P32(P32-01 ~ P32-09)로 AGENTS.md 개발 계획에 넣었다. TLS 1.3 을 순수 Java 로 자체 구현하되 engine·browser 에 내장하지 않고 별도 Maven 하위 모듈(기본안 tls13/, swingwebpanel-tls13)로 만들며, SwingWebPanel 에는 모듈을 선택적으로 불러오는 메서드(기본안 isTls13ModuleAvailable, setTls13ModuleEnabled/isTls13ModuleEnabled)를 더하고, desktopapp 은 java.specification.version 이 1.6·1.7 일 때만 모듈을 쓴다. 진행 순서는 6(P32, 다음 작업) → 7(P22 및 실환경 마무리)로 바꿨고, P22-16 의 전체 완료 조건과 중간 실행 목표 표에 P32 를 더했다. 상단 "SSL은 현재의 JRE 에서 지원하는 버전을 사용" 과의 관계(기본 동작 불변, 호스트가 켤 때만 사용)와 보안 원칙을 계획에 적었다.
계획의 근거(같은 날 조사, 저장소 밖 임시 실험, 커밋하지 않음): JRE 6u45 JSSE 는 SSLv2Hello/SSLv3/TLSv1 만 지원하고 SNI 가 없어 HTTPS 사이트 8곳 중 1곳만 연결됐다. TLS 1.3 에 필요한 AES-GCM, ChaCha20-Poly1305, X25519, RSASSA-PSS 는 6u45·7u80 모두에 없고 EC 는 6u45 에만 없다. 6u45·7u80 의 기본 JCE 정책은 AES 를 128비트로 제한한다(8u202 는 제한 없음). Bouncy Castle 1.87(jdk15to18) BCJSSE 를 configureSsl 재정의로 끼우면 6u45 에서 TLS 1.3 이 연결됐고, JRE 6 HttpsURLConnection 에 SNI 를 보내는 방법(연결되지 않은 createSocket() 이 원인 UnsupportedOperationException 의 SocketException 을 던지게 함)과 6u45 cacerts 로는 요즘 사이트의 사슬을 검증하지 못한다는 점을 확인했다. 외부 라이브러리 금지 때문에 BC 는 쓰지 않는다.
변경 파일: AGENTS.md(P22-16, "P23~P32 목표의 공통 사항과 진행 순서", P32 절, 중간 실행 목표 표), 이 문서.
검증 결과: 문서만 바꿨다. tools\sourcecheck\run.bat AGENTS.md docs\PROGRESS.md: 위반 0건/2 파일. 코드와 시험은 바꾸지 않았다.
미해결 사항: P32-01 에서 사용자 확인이 필요한 결정 사항 두 가지: (1) TLS 1.3 을 지원하지 않는 서버를 위해 모듈에 TLS 1.2 도 구현할지(기본안: 구현하지 않고 JRE 기본 JSSE 로 한 번 다시 시도), (2) 모듈에 넣을 루트 인증서 목록의 출처와 갱신 정책(기본안: Mozilla CA 목록에서 tools/ 도구로 생성). 7u80 에서 SNI 레이어링 동작은 아직 확인하지 않았다.
다음 작업 번호: P32-01
-----------------------------------------------------------------------------------------------
=== P31-13 룩앤필 설정의 기본값을 Nimbus 로 지정 (2026-11-27) ===
현재 작업 번호: P31-13 완료.
완료한 내용: desktopapp 설정의 룩앤필 기본값(빈 값, 설정 화면의 "(default)/(기본값)")을 Nimbus 로 바꿨다. 클래스 이름이 Java 판마다 달라 설치 목록에서 이름으로 찾는다(LookAndFeels.defaultClassName(), 없으면 Java 의 처음 것). 이전 판이 적은 view.lookAndFeel= (빈 값)도 새 기본값을 따른다. 시작할 때 저장된 룩앤필을 쓸 수 없으면 설정을 보존한 채 기본값을 쓴다(실행 중에 거부되면 지금처럼 쓰던 것을 둔다).
변경 파일: desktopapp 의 BrowserApp.java, ui/LookAndFeels.java, ui/SettingsDialog.java(주석), model/Settings.java(주석), 시험 ui/LookAndFeelTest.java, README.md, AGENTS.md. 루트 AGENTS.md(P31-13), docs/FEATURE_MATRIX.md(DESK-06), docs/progress/desktopapp.md(7.11절), 이 문서.
검증 결과: mvn -B -o -pl desktopapp -am "-Dtest.filter=desktopapp" verify(Maven 3.8.9, Zulu 25, 컴파일·시험은 JDK 6u45, Windows 10): 앱 시험 59건 통과/0 실패/0 건너뜀(새 시험 testNimbusIsTheDefaultAtStart 포함), 실행 JAR 의 run-app-smoke 통과(build/p31/laf-default-verify.log). 검증 범위는 desktopapp 모듈이다. 실제 창은 이번에 따로 띄워 확인하지 않았다.
미해결 사항: Nimbus 가 있는 런타임에서는 JVM 옵션 -Dswing.defaultlaf 가 앱의 기본값에 영향을 주지 않는다(다른 룩앤필은 설정에서 고른다).
다음 작업 번호: P22-16(선행: P22-16-c4, P22-16-e, P18-08-d)
-----------------------------------------------------------------------------------------------
=== P31-12 설정의 콘텐츠 구역에 룩앤필 선택 (2026-11-27) ===
현재 작업 번호: P31-12 완료. Nimbus 표시 차이 수정과 실제 창 확인을 마쳤다(2026-11-27).
완료한 내용: desktopapp 설정의 "콘텐츠" 구역에서 설치된 룩앤필을 선택하면 열린 창에 적용하고 저장한다. 초기 구현에서 탭 머리 글꼴, 닫기 단추 테두리, 찾기 필드 바탕색, 스크롤 창 테두리를 바로잡았다(b2cdf0b). 후속 작업에서 Java 6 Nimbus의 상위 컴포넌트 변경 알림이 탐색 도구 모음의 여백과 불투명도를 덮어쓰는 것을 재현했다. 도구 모음이 표시 가능해질 때 알림이 끝난 뒤 Nimbus UI를 다시 설치한다.
변경 파일: desktopapp의 ui/NavigationBar.java, 시험 ui/LookAndFeelTest.java, desktopapp/AGENTS.md, 루트 AGENTS.md(P31-12), docs/FEATURE_MATRIX.md(DESK-06), docs/progress/desktopapp.md(7.11절), 이 문서.
검증 결과: mvn -B -o -pl desktopapp -am "-Dtest.filter=desktopapp" verify(Maven 3.8.9, Zulu 25, 컴파일·시험은 JDK 6u45, Windows 10): 앱 시험 58건 통과/0 실패/0 건너뜀, 실행 JAR의 run-app-smoke 통과(build/p31/laf-nimbus-verify.log). 새 픽셀 비교 시험은 수정 전 실패했고, 수정 후 JRE 6u45·8u202·Zulu 25에서 통과했다. JRE 6u45에서 설치된 다섯 룩앤필을 섞은 15개 전환 단계는 모두 새 창과 내용 영역 위쪽의 픽셀 차이가 0이었다(build/p31/laf-nimbus-matrix.log). tools/uicheck로 실제 창의 키보드·마우스 조작과 재시작을 확인했다. Nimbus 전환·재시작 화면에서 탐색 버튼과 탭 줄의 픽셀 차이는 0이었다(build/p31/laf-nimbus-ui/). sourcecheck desktopapp docs AGENTS.md 위반 0건. 검증 범위는 desktopapp 모듈이다.
미해결 사항: 관찰된 Nimbus 표시 차이는 해결했다. 시작할 때 저장된 룩앤필을 쓸 수 없는 경우의 메시지는 설정 화면을 확인할 때 표시한다(7.11절의 기존 정책).
다음 작업 번호: P22-16(선행: P22-16-c4, P22-16-e, P18-08-d)
-----------------------------------------------------------------------------------------------
=== P31-11 검증과 문서화, P31 완료 (2026-11-27) ===
현재 작업 번호: P31-11 완료. 이로써 P31(P31-01 ~ P31-11)이 모두 끝났다. 남은 것은 P22 와 실환경 마무리(P18-08-d, P18-11, P22-16-c4, P22-16-e, P22-16).
완료한 내용: (검증) 전체 회귀, 앱 모듈 재검증, JRE 6u45·8u202 의 java -jar --smoke, sourcecheck 전체, 실제 창 확인(tools/uicheck: 실제 키·마우스, 화면 캡처, PDF 프린터 출력). (앱) 탭·창을 반복해 열고 닫은 뒤의 문서 스레드와 컴포넌트 수거 시험(ui.WindowLifecycleTest). 실제 키로 찾은 결함 수정: 주소 표시줄·찾기 막대에 포커스가 있을 때 Ctrl+H 가 방문 기록을 열지 않고 글자를 지우던 것(BrowserTab.releaseCommandKeys, 시험 PageToolsTest.testHistoryKeyInTextFields). (도구) tools/uicheck: --example/--window 에 완전한 클래스 이름, --usepanel, --printpdf(이름에 PDF 가 든 인쇄 서비스로만 대화 상자 없이 파일에 인쇄), --closedialogs, --type 의 {base} 치환, 그리고 실제 키 단계의 활성 창 보호 장치(이 프로그램의 창이 활성이 아니면 키를 보내지 않는다). (문서) desktopapp/README.md 를 사용자 안내로 다시 썼고, 루트 README 두 개에 찾기·인쇄·기본 글꼴·팝업 메서드와 앱 소개, 기능 표 15절(DESK-01~09)과 API-37·API-38, ARCHITECTURE, desktopapp/AGENTS.md, tools/uicheck 의 AGENTS.md·README.md, docs/progress/uicheck.md(2026-11-27 절), docs/progress/desktopapp.md 를 갱신했다.
변경 파일: desktopapp 의 ui/BrowserTab.java, ui/NavigationBar.java, ui/FindBar.java, 시험 ui/WindowLifecycleTest.java(신규)·ui/PageToolsTest.java, README.md, AGENTS.md. tools/uicheck 의 src/uicheck/UiCheck.java, pages/desk.html·desk2.html(신규), AGENTS.md, README.md. README.md, README.ko.md, docs/FEATURE_MATRIX.md, docs/ARCHITECTURE.md, docs/progress/uicheck.md, docs/progress/uicheck/2026-11-27-desk-*.png(6개), docs/progress/desktopapp.md, AGENTS.md, 이 문서.
검증 결과: (1) 전체 회귀 mvn -B -o verify(Maven 3.8.8 을 JDK 21 로 실행, JDK 6u45 javac·java, Windows 11, HEAD 1204e9a 에 누수 시험을 더한 작업 트리): BUILD SUCCESS, 10분 16초. 엔진 892건 통과/0 실패/0 건너뜀. 브라우저 3,874건 통과/0 실패/12 건너뜀(건너뛴 12건은 선택 자료인 Opus 원본 벡터). 앱 52건 통과/0 실패/0 건너뜀, run-app-smoke 통과. 이전 실행들에서 실패하던 WebAudioOutputComponentTest(P22-16-c4)는 이번 실행에서는 통과했다(원인을 고친 것이 아니므로 P22-16-c4 는 그대로 둔다). 로그 build/p31/regress-11.log. (2) Ctrl+H 수정 뒤 mvn -B -o -pl desktopapp -am "-Dtest.filter=desktopapp" verify: 앱 53건 통과/0 실패/0 건너뜀, run-app-smoke 통과(로그 build/p31/regress-11b.log). (3) java -jar desktopapp/target/swingwebpanel-desktopapp.jar --smoke: JRE 6u45 와 JRE 8u202 에서 "desktopapp smoke ok", 종료 코드 0. (4) sourcecheck 전체(기본 경로): 위반 0건/4,691 파일. (5) 실제 창 확인: docs/progress/uicheck.md 의 2026-11-27 절(찾기 막대, 주소 입력, 뒤로, 북마크, 새 탭, 콘솔·방문 기록·원본 창, 링크 위 주소, 파일 메뉴, 인쇄 미리 보기, 설정 대화 상자, 설정의 홈 페이지와 글꼴 크기, 팝업 창). (6) PDF 인쇄: 인쇄 서비스 "Microsoft Print to PDF" 로만 4쪽 PDF 를 출력해 내용을 확인했다(인쇄 매체 스타일, @page 여백, 줄을 가르지 않는 쪽 나눔, 강제 쪽 나눔, 벡터 글자). 종이 프린터로 보낸 것은 없다.
미해결 사항: 실제 창에서 확인하지 않은 것: 운영 체제의 페이지 설정·인쇄 대화 상자 조작과 종이 출력(사용자 요청에 따라 PDF 로만 확인), 설정 대화 상자의 글꼴 목록 조작, 북마크 관리 창의 마우스 조작, 탭의 가운데 단추 클릭, 한글 입력기로 찾기 막대에 입력하기. 실제 키 확인의 처음 몇 실행에서 앱 창이 활성 창이 아니어서 키 일부가 사용자의 다른 창으로 갔다(도구에 보호 장치를 넣고 다시 실행했다). 기능의 한계는 기능 표 API-37(찾기), API-38(인쇄), DESK-01~09 에 있다. P31 밖의 미완료: P18-08-d, P18-11, P22-16-c4, P22-16-e, P22-16(전체 완료 판정).
다음 작업 번호: P22-16(선행: P22-16-c4, P22-16-e, P18-08-d)
-----------------------------------------------------------------------------------------------
=== P31-10 인쇄: 인쇄 API(createPrintout, PagePrintout), 쪽 나눔, 인쇄 이벤트, desktopapp 페이지 설정·미리 보기·인쇄 (2026-11-27) ===
현재 작업 번호: P31-10 완료. P31-11(검증과 문서화) 진행 중.
완료한 내용: (브라우저, 계약 5.30, 기능 표 API-38) SwingWebPanel.createPrintout(PageFormat, boolean, PrintoutListener), 공개 타입 PagePrintout(java.awt.print.Pageable·Printable)과 PrintoutListener, 확장 지점 printRequested()(window.print()). core.PrintLayout: 같은 스타일 시트를 print 매체의 두 번째 StyleResolver 로 계산해 쪽 영역 폭으로 배치하고(화면의 엔진·레이아웃·스크롤·확대는 그대로), @page 의 size·margin(:first/:left/:right)으로 쪽마다의 PageFormat 을 만들며, 넓은 내용은 폭에 맞게 줄이고(0.4 까지), 쪽을 그린다(고정 배치 상자는 쪽마다 되풀이, 배경을 넣을 때 캔버스 색으로 쪽 영역 채우기). layout.PageBreaks: 강제 나눔(break-before/after 의 page 계열과 page-break-* 별칭), 줄·치환 요소·표의 행·변환 상자를 가르지 않기, break-inside: avoid, orphans/widows, avoid 로 묶인 이웃. render.DisplayListBuilder 의 배경 빼기(print-color-adjust: exact 예외). 인쇄 이벤트 beforeprint → 배치 → afterprint(js.host.PageLifecycle.printing, core.PageView.print). window.print() → HostEnvironment.print → BrowserSession.printFromPage → EDT 의 printRequested(). css.cascade.PageStyles 에 호스트 용지 기본값과 isMarginSet, layout.CssStyleSource 에 리졸버 바꾸기. (앱) BrowserApp.Printing(프린터에 닿는 유일한 경계: PrinterJob 의 페이지 설정·인쇄 대화 상자·작업)과 getPaper/setPaper, model.PaperFormat(설정 print.paper), model.PrintDocument(머리글: 제목·날짜, 바닥글: 주소·쪽/전체 쪽), ui.PrintPreview(쪽 넘기기, 크기, 인쇄), BrowserWindow.pageSetup/printTab/showPreview/startPrint/printRequested, TabPanel.printRequested. 명령 page-setup, print-preview, print 가 동작한다.
변경 파일: browser 의 SwingWebPanel.java, PagePrintout.java·PrintoutListener.java(신규), core/PrintLayout.java(신규), core/PagePresentation.java, core/PageView.java, core/BrowserSession.java, core/HtmlPageDocument.java, core/PageRuntime.java, layout/PageBreaks.java(신규), layout/CssStyleSource.java, css/cascade/PageStyles.java, render/PageRenderer.java, render/DisplayListBuilder.java, js/host/PageLifecycle.java, js/host/HostEnvironment.java, js/host/WindowGlobals.java, 시험 PrintoutTest.java(신규). desktopapp 의 BrowserApp.java, model/Settings.java, model/PaperFormat.java·PrintDocument.java(신규), ui/PrintPreview.java(신규), ui/BrowserWindow.java, ui/BrowserTab.java, ui/TabPanel.java, ui/PopupWindow.java, 시험 FakePrinting.java·model/PrintModelTest.java·ui/PrintingTest.java(신규), ui/WindowCase.java(가짜 인쇄 시스템), AGENTS.md. docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/progress/desktopapp.md, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 덧컴파일해 자체 실행기로 실행(Windows 11). 브라우저 PrintoutTest 6건 통과(C-PRINT-1~6). 관련 기존 스위트 통과: PageRule 10, PageStyle 1, Fragmentation 10, BoxDecorationPaint 29, PageLifecycle 19, RootWindowClosing 6, FindInPage 5. 앱 시험 51건 통과/0 실패/0 건너뜀(PrintModelTest 2, PrintingTest 3 추가). sourcecheck(browser/src, desktopapp) 위반 0건/2,814 파일. 개발 중 인쇄물의 쪽을 PNG 로 그려 눈으로 확인했다(한글·고정폭·serif·굵은 글, 여백). **프린터로 보낸 것은 없다**: 모든 시험은 쪽을 BufferedImage 에 그리고, 창 시험은 FakePrinting 을 쓴다. 전체 회귀(mvn -B -o verify)와 PDF 프린터 출력 확인은 P31-11 에서 한다.
미해결 사항: 쪽을 나눠도 내용을 옮기지 않으므로 상자 장식이 쪽 경계에서 잘리고, 쪽 경계의 여백을 줄이지 않으며, 다단·flex·grid·프레임 안에서는 쪽을 따로 나누지 않는다. 쪽 여백 상자(@top-center 등), 이름 있는 쪽(page), marks/bleed, 쪽 번호 카운터, 표 머리글 행의 되풀이는 없다. 프레임의 문서에는 인쇄 이벤트가 가지 않는다. 페이지 설정·인쇄 대화 상자의 실제 조작과 PDF 프린터 출력은 P31-11 에 남는다.
다음 작업 번호: P31-11
-----------------------------------------------------------------------------------------------
=== P31-09 페이지 보조 기능: 페이지 안 찾기 API, 찾기 막대, 원본·콘솔·방문 기록 창, 개인 정보 삭제 (2026-11-27) ===
현재 작업 번호: P31-09 완료. P31-10(인쇄) 진행 중.
완료한 내용: (브라우저, 계약 5.29, 기능 표 API-37) SwingWebPanel.find(String, boolean, boolean)/clearFind()/getFindResult(), 공개 타입 FindResult(검색어, 대소문자 구분, 개수, 현재 번호), 속성 findResult. core.PageFind 가 문서 큐에서 찾고 결과와 강조를 EDT 에서 게시하며 현재 일치로 스크롤한다. render.TextSearch 가 현재 렌더링의 그려진 글을 모은다(블록 안에서는 접힌 공백을 한 칸으로 잇고 블록 사이에는 일치하지 않는 문자). 모든 일치는 노랑, 현재 일치는 주황으로 선택 강조 아래에 그린다(core.PageView.paint). 새 레이아웃마다 다시 찾고, 페이지가 교체되면 끝난다. (앱) ui.FindBar(창마다 하나, 활성 탭에서만 찾기, Enter/Shift+Enter/Esc), ui.SourceWindow(수신 원문을 고정폭 평문으로), model.ConsoleLog(탭마다 최근 1,000개)와 ui.ConsoleWindow(수준별 색, 수준 목록, 지우기, 활성 탭 따라가기), ui.HistoryDialog(세션 이력, 현재 항목 표시, 고른 항목으로 back/forward), BrowserTab.getConsole/goToHistory/clearPrivateData, BrowserWindow.find/findClosed/showSource/showConsole/showHistory/clearPrivateData/clearPages, BrowserApp.clearPrivateData(모든 탭·팝업 clean(), CookieJar.clear(), session.txt 비움). 명령 find, find-next, find-previous, view-source, console, history, clear-private-data 가 동작한다.
변경 파일: browser 의 SwingWebPanel.java, FindResult.java(신규), core/PageFind.java(신규), core/PageView.java, render/TextSearch.java(신규), render/TextSelections.java(패키지 전용 다리 메서드), 시험 FindInPageTest.java(신규). desktopapp 의 BrowserApp.java, model/ConsoleLog.java(신규), ui/FindBar.java·SourceWindow.java·ConsoleWindow.java·HistoryDialog.java(신규), ui/BrowserTab.java, ui/BrowserWindow.java, 시험 model/ConsoleLogTest.java·ui/PageToolsTest.java(신규), AGENTS.md. docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/progress/desktopapp.md, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 덧컴파일해 자체 실행기로 실행(Windows 11). 브라우저 FindInPageTest 5건 통과(C-FIND-1~5: 개수와 순환, 표시되는 글, 강조 화소와 스크롤, 페이지 따라가기, 인수와 폐기). 앱 시험 46건 통과/0 실패/0 건너뜀(PageToolsTest 5: 찾기 막대, 원본 창, 콘솔 창, 방문 기록 창, 개인 정보 삭제; ConsoleLogTest 2 추가). sourcecheck(browser/src, desktopapp) 위반 0건/2,803 파일. 전체 회귀(mvn -B -o verify)는 P31-10 뒤에 함께 실행한다.
미해결 사항: 찾기는 폼 컨트롤·프레임·캔버스 안의 글을 찾지 않고, 낱말 단위·정규식 찾기가 없다. 팝업 창에는 찾기 막대가 없다. 찾기 막대·보조 창의 실제 키보드·마우스 조작은 실제 창 확인(P31-11)에 남는다. 개발 중 확인한 사실: 편집 도구가 Java 소스의 유니코드 이스케이프(백슬래시 u 00A0 형태)를 실제 문자로 바꿔 쓸 수 있으므로 그런 문자는 (char) 0x00A0 처럼 수로 적는다(sourcecheck 의 invisible-char 규칙이 잡는다).
다음 작업 번호: P31-10
-----------------------------------------------------------------------------------------------
=== 모듈별 Javadoc 생성 스크립트 (2026-11-27) ===
현재 작업 번호: 별도 사용자 요청. 개발 계획의 다음 작업은 P31-09.
완료한 내용: 루트의 javadoc.bat과 javadoc.sh가 기존 JDK 6 탐색 스크립트로 JDK를 찾고, 네 모듈의 src/main/java를 docs/javadoc/<모듈> 아래에 UTF-8로 문서화한다. 의존 타입은 모듈의 소스 경로에서 해석하므로 Maven 빌드가 필요 없다. 생성물은 Git에서 무시한다.
변경 파일: javadoc.bat, javadoc.sh, .gitignore, README.md, README.ko.md, docs/ARCHITECTURE.md, 이 문서.
검증 결과: Windows에서 JDK 6u45로 javadoc.bat과 Git Bash의 javadoc.sh를 각각 저장소 밖에서 실행해 모두 종료 코드 0을 확인했다. 네 모듈의 index.html, 대표 클래스의 한글 UTF-8 문서, 모듈별 입력 소스(242·1120·8·29개)를 확인했다. 잘못된 JAVA6_HOME에 대해 두 스크립트 모두 종료 코드 1을 반환했다.
미해결 사항: 기존 소스 주석 때문에 engine에서 경고 3건, browser에서 16건이 출력된다. 모듈 문서는 모두 생성되었다.
다음 작업 번호: P31-09
-----------------------------------------------------------------------------------------------
=== P31-08 새 탭·새 창·팝업, P31-04-b 링크를 새 탭에서 열기 (2026-11-27) ===
현재 작업 번호: P31-08 완료(하위 a~g), P31-04-b 완료(P31-04 닫음). P31-09 진행 중.
완료한 내용: (브라우저, 계약 5.28, 기능 표 API-36) window.open 이 새 창의 창 객체를 돌려준다: 관계있는 창은 문서 스레드 하나를 함께 쓰고(core.DocumentLoop, NavigationController(DocumentLoop)), 호출 안에서 스크립트 가능한 about:blank(오리진·기준 주소 상속)를 가지며, 여는 창이 문서 읽기·쓰기, location 이동, close()/closed, postMessage 를 하고 팝업의 window.opener 는 여는 창이다. sessionStorage 복사, 이름 있는 창의 재사용(core.WindowGroup), 창 기능 문자열(noopener, noreferrer, width, height, left, top; core.OpenRequest). 팝업 차단 setPopupBlockingEnabled/isPopupBlockingEnabled(기본 켬, 속성 popupBlockingEnabled): 신뢰 입력 뒤 5초의 일시적 활성화를 window.open 한 번이 소비하고, 없으면 null 과 popupBlocked(WindowRequest). 확장 지점 createPopupPanel(PopupSeed)(스크립트 스레드), canOpenPopupWindows, openPopupWindow(기본 PopupDialog: 소유자 있는 비모달 JDialog), openNewWindow(LINK: _blank 링크·폼, USER: Ctrl·Shift·가운데 클릭), popupBlocked, closeOpenedWindow. 공개 타입 WindowRequest. 닫기: 페이지가 연 창은 웹 콘텐츠가 만든 창으로 그 창만 닫히고(읽는 중·보이기 전 포함) 여는 창은 다른 오리진이 된 자기 팝업도 닫는다(familiar 규칙에 opener 추가). disposeKeepingStorage(): localStorage 를 남기는 폐기. COOP 로 그룹 떠나기(net.CrossOriginPolicy.requiresGroupSwitch, BrowserSession.applyOpenerPolicy; 떠난 창은 다른 그룹에게 닫힌 창). 샌드박스: allow-popups-to-escape-sandbox 가 있을 때만 새 창. 읽는 중인 창으로 보낸 postMessage 는 설치된 새 페이지가 받는다(BrowsingContext.getMessageScripts). (앱) ui.TabPanel(탭 컴포넌트를 최상위 클래스로, 늦은 탭 묶기), BrowserTab(app, panel), ui.PopupWindow(읽기 전용 주소·상태 표시줄만 있는 팝업 창), BrowserWindow.popupOpened/windowRequested/contextMenuRequested, 설정 popups.block·popups.place·links.place·tabs.selectNew 적용, 상태 표시줄의 차단 알림과 "이 팝업 열기" 단추, 링크 문맥 메뉴(새 탭·새 창에서 열기, 주소 복사, 뒤로·앞으로·새로고침·복사·모두 선택), 탭 닫기를 disposeKeepingStorage() 로 바꿈(이전에는 탭 하나를 닫으면 모든 탭의 localStorage 가 지워졌다).
변경 파일: browser 의 SwingWebPanel.java, WindowRequest.java·PopupDialog.java(신규), core/DocumentLoop.java·OpenRequest.java·WindowOpener.java·WindowGroup.java(신규), core/BrowserSession.java, NavigationController.java, NavigationRequest.java, FrameNavigator.java, FrameContext.java, TopContext.java, PageInput.java, PageRuntime.java, ParsingPageLoader.java, core/frames/SandboxFlags.java, js/host/BrowsingContext.java, FrameApi.java, HostEnvironment.java, PageScripts.java, WindowProxy.java, net/CrossOriginPolicy.java, storage/SessionStorage.java, 시험 PopupWindowsTest.java·core/DocumentLoopTest.java(신규). desktopapp 의 BrowserApp.java, ui/TabPanel.java·ui/PopupWindow.java(신규), ui/BrowserTab.java, ui/BrowserWindow.java, ui/StatusBar.java, 시험 ui/PopupsTest.java(신규), ui/TestPages.java, AGENTS.md. docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/progress/desktopapp.md, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 덧컴파일해 자체 실행기로 실행. 브라우저 PopupWindowsTest 10건 통과(C-POPUP-1~10; 10 은 실제 JDialog 를 띄운다), core.DocumentLoopTest 2건 통과. 관련 기존 스위트 통과: core.frames 66, 메시지(Messag) 56, WindowClosing 7, ScriptNavigation 6, PageInput 5, FormNavigation 5, LinkDownload 3, LifecycleTest 52, CrossOrigin 22, WindowProxy 3, HostMessage 14, DefaultFonts 5, CookieJar 4, LiveTitle 3. 앱 시험 39건 통과/0 실패/0 건너뜀(PopupsTest 4 추가: 열 위치 세 가지와 스크립트의 제어·닫기, 차단 알림과 단추, 실제 AWT 마우스 이벤트의 Ctrl·가운데·Shift 클릭과 _blank 링크·문맥 메뉴, 탭 닫기의 localStorage 유지). sourcecheck(browser/src, desktopapp) 위반 0건/2,792 파일. 규격 조회: tools/webfetch 로 HTML Living Standard 7.2.2.1(2026-11-27 조회, 2026-11-26 00:20:43 GMT 판본). P31-07 뒤의 전체 회귀(별도 작업 트리, HEAD 6548a11, mvn -B -o verify, JDK 6u45): 엔진 892건 통과/0 실패, 브라우저 3,849건 통과/1 실패/13 건너뜀. 실패 1건은 P22-16-c4 의 기존 실패(WebAudioOutputComponentTest.testDefaultOutputLetsAContextRunWithoutAScriptError)이다. P31-08 뒤의 전체 회귀는 다음 블록에 기록한다.
미해결 사항: 샌드박스의 팝업 상속 없음(allow-popups-to-escape-sandbox 가 있을 때만 새 창). 파싱 중의 window.open 은 관계없는 창을 열고 null. 처음 빈 문서의 Window 재사용 없음(w.onload 미전달), 그 문서의 document.domain 이 여는 문서와 다름. blob: 주소는 팝업과 공유되지 않음. 관계있는 창은 사이트가 달라도 스레드 하나를 쓴다. 앱의 문맥 메뉴는 페이지가 contextmenu 를 취소해도 보인다. 모달 대화 상자 안의 컴포넌트가 연 기본 팝업의 조작, 팝업 창·문맥 메뉴의 실제 마우스 조작은 실제 창 확인(P31-11)에 남는다.
다음 작업 번호: P31-09
-----------------------------------------------------------------------------------------------
=== P31-07 desktopapp 설정과 컴포넌트별 기본 글꼴 (2026-11-27) ===
현재 작업 번호: P31-07 완료(전체 회귀는 아래 참고). P31-08 진행 중.
완료한 내용: (브라우저) SwingWebPanel 에 컴포넌트별 기본 글꼴 API: setDefaultFontFamily/getDefaultFontFamily(standard, serif, sans-serif, monospace), setDefaultFontSize/getDefaultFontSize, setDefaultMonospaceFontSize/getDefaultMonospaceFontSize, 속성 defaultFonts(계약 5.27, 기능 표 API-35). 구현: core.FontDefaults(값과 사용자 스타일 시트), PageView→PagePresentation 전달(프레임 포함), css.cascade.StyleResolver.setDefaultFontSize 와 StyleComputer 의 기본 크기·키워드 비례, layout.WebFontSet.setGenericFamilies 와 FontResolver 의 일반 이름 대응. 다른 문서의 요소를 getComputedStyle 에 넘길 때 Java 예외가 새던 것을 고쳤다(js.host.ElementExtras). (앱) 설정 항목 확장(model.Settings: 시작 페이지, 새 탭 전환, 인쇄, 글꼴, JavaScript, 스크립트의 탭 닫기, User-Agent, 다운로드 폴더, 팝업 차단과 열 위치, 창 위치), 파일 저장(SettingsStore), 세션(SessionStore), 설정 대화 상자(ui.SettingsDialog: 일반/탭과 창/글꼴/콘텐츠/인쇄, 글꼴 미리보기, 확인·취소·기본값으로), 탭별 적용(BrowserTab.applySettings, TabPanel 의 getDownloadDirectory·closeRootWindow 재정의), 시작 페이지와 세션 복원(BrowserApp.start, saveSession), 창 위치 기억.
변경 파일: browser 의 SwingWebPanel.java, core/FontDefaults.java(신규), core/PagePresentation.java, core/PageView.java, css/cascade/StyleResolver.java, css/cascade/StyleComputer.java, layout/WebFontSet.java, layout/FontResolver.java, js/host/ElementExtras.java, 시험 DefaultFontsTest.java(신규). desktopapp 의 BrowserApp.java, Main.java, model/Settings.java, model/SettingsStore.java·SessionStore.java(신규), ui/SettingsDialog.java(신규), ui/BrowserTab.java, ui/BrowserWindow.java, 시험 model/SettingsStoreTest.java·ui/SettingsTest.java(신규), FakePrompts.java. docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/progress/desktopapp.md, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 바뀐 소스를 컴파일하고 자체 실행기로 실행. 브라우저 DefaultFontsTest 5건 통과(C-FONT-1~5). 앱 시험 35건 통과/0 실패/0 건너뜀(SettingsStoreTest 4, SettingsTest 4 추가). sourcecheck(바뀐 브라우저 패키지와 desktopapp) 위반 0건. 스타일 계산을 건드렸으므로 전체 회귀(mvn -B -o verify)는 이 커밋 뒤에 별도 작업 트리에서 실행하고 결과를 다음 블록에 적는다.
미해결 사항: 팝업 차단·열 위치(P31-08)와 인쇄(P31-10) 설정은 값과 컨트롤만 있고 동작은 아직 없다. font-family: initial 은 표준 글꼴이 아니라 serif 이다. 캔버스 2D 의 글꼴과 미디어 질의의 em 은 기본 글꼴 설정을 따르지 않는다. 설정 대화 상자의 실제 조작은 실제 창에서 확인해야 한다(P31-11).
다음 작업 번호: P31-08
-----------------------------------------------------------------------------------------------
=== P31-06 desktopapp 북마크 (2026-11-27) ===
현재 작업 번호: P31-06 완료. P31-07 진행 중.
완료한 내용: 북마크 모델(model.BookmarkNode, BookmarkModel: 추가, 삭제, 이름·주소 변경, 이동, 위·아래, 주소로 찾기, 리스너), 파일 저장(model.BookmarkStore: bookmarks.txt, 한 줄에 항목 하나, 탭 구분과 이스케이프, 손상 파일은 .broken 으로 보존; model.TextFiles: UTF-8 읽기, 임시 파일에 쓴 뒤 교체), Netscape 북마크 HTML 가져오기·내보내기(model.BookmarkHtml: 텍스트로만 읽고 H3/A/DL 만 처리). 응용 프로그램이 북마크 모델 하나를 모든 창과 공유하고 변경마다 저장한다(BrowserApp.getBookmarks, takeStorageProblem). 명령: 이 페이지를 북마크에 추가(Ctrl+D, 중복이면 묻는다), 모든 탭을 북마크에 추가(Ctrl+Shift+D), 북마크 관리(Ctrl+Shift+B). 북마크 메뉴는 열릴 때마다 채우고 현재 탭/새 탭(Ctrl)/새 창(Shift)에서 연다. 관리 창(ui.BookmarkDialog): 트리, 이름·주소 편집, 새 폴더, 삭제, 위·아래, 폴더로 옮기기, 열기, 가져오기, 내보내기.
변경 파일: desktopapp 의 BrowserApp.java, pom.xml(시험의 사용자 데이터 위치), model/BookmarkNode.java·BookmarkModel.java·BookmarkStore.java·BookmarkHtml.java·TextFiles.java(신규), ui/BookmarkDialog.java(신규), ui/BrowserWindow.java, 시험 model/BookmarkModelTest.java·ui/BookmarksTest.java(신규), BrowserAppTest.java, ui/BrowserTabsTest.java·ui/BrowserWindowTest.java(WindowCase 상속으로 정리). AGENTS.md, docs/progress/desktopapp.md, 이 문서.
검증 결과: mvn -B -o -pl desktopapp -am "-Dtest.filter=desktopapp" verify(Maven 3.8.8, JDK 6u45 javac·java) 성공. 앱 시험 27건 통과/0 실패/0 건너뜀(AddressInputTest 4, PageFilesTest 3, BookmarkModelTest 3, BrowserWindowTest 4, BrowserTabsTest 4, BrowserMenuTest 3, BookmarksTest 3, BrowserAppTest 2, AppBoundaryTest 1), run-app-smoke 통과. 로그 build/p31/p3106.log. sourcecheck desktopapp 위반 0건(42개 파일).
미해결 사항: 북마크를 끌어다 놓아 옮기는 기능은 없다(위·아래와 "폴더로 옮기기"로 옮긴다). 관리 창의 실제 마우스 조작과 파일 선택기는 실제 창에서 확인해야 한다(P31-11). 저장 실패는 다음 북마크 명령의 상태 표시줄 알림으로만 보인다.
다음 작업 번호: P31-07
-----------------------------------------------------------------------------------------------
=== P31-05 desktopapp 메뉴와 단축키 (2026-11-27) ===
현재 작업 번호: P31-05 완료(하위 a·b). P31-06 진행 중.
완료한 내용: (a) 키 소비를 바꾼 뒤의 전체 회귀를 실행해 P31-05-a 를 닫았다. (b) 메뉴 막대(ui.BrowserMenu: 파일, 편집, 보기, 이동, 탭, 북마크, 도구, 도움말)와 명령(ui.Commands, BrowserWindow.perform). 메뉴 항목·키 바인딩·시험이 모두 perform(명령 이름)을 거친다. 가속 키와 메뉴 항목 없는 키(Ctrl+숫자패드 +/-/0, Ctrl+R, Ctrl+Shift+R, Ctrl+PageUp/PageDown, Ctrl+F4, F6, Alt+D, F3, Ctrl+1~9), Ctrl+Tab 을 포커스 이동 키에서 빼기, 탭 줄과 스크롤 창의 Ctrl+PageUp/PageDown 끄기. 새 창(newWindow), 끝내기(BrowserApp.exit), 파일 열기, 페이지 저장(model.PageFiles: 제안 이름, UTF-8, HTML/XHTML 은 바이트 순서 표시), 확대 단계(model.ZoomSteps), 도구 모음·상태 표시줄 보이기(설정 view.toolbar, view.statusBar), 기본 확대 비율(설정 zoom.default), 정보(BrowserApp.aboutText), 편집 명령의 대상 고르기(창 자체의 텍스트 필드 또는 페이지). BrowserApp.Prompts 에 chooseFile, inform, ask 를 더했고 사용자 데이터 디렉터리(BrowserApp.homeDirectory, 속성 swingwebpanel.desktopapp.home)를 정했다.
변경 파일: desktopapp 의 BrowserApp.java, model/Settings.java, model/PageFiles.java·model/ZoomSteps.java(신규), ui/Commands.java·ui/BrowserMenu.java(신규), ui/BrowserWindow.java, ui/BrowserTab.java, ui/NavigationBar.java, 시험 FakePrompts.java·ui/WindowCase.java·ui/BrowserMenuTest.java·model/PageFilesTest.java(신규), ui/BrowserTabsTest.java. AGENTS.md, docs/progress/desktopapp.md, 이 문서.
검증 결과: (a) 별도 작업 트리(HEAD d8d79a1)에서 mvn -B -o verify(Maven 3.8.8 을 JDK 21 로 실행, JDK 6u45 javac·java): 엔진 892건 통과/0 실패. 브라우저 3,845건 통과/1 실패/12 건너뜀, 10분 56초. 실패 1건은 P22-16-c4 의 기존 실패(WebAudioOutputComponentTest.testDefaultOutputLetsAContextRunWithoutAScriptError: 재생 시각이 진행하지 않음)이다. 브라우저 단계가 실패로 끝나 그 실행에서 desktopapp 단계는 돌지 않았다. (b) JDK 6u45 javac 로 앱을 컴파일하고 자체 실행기로 앱 시험 21건 통과/0 실패/0 건너뜀(AddressInputTest 4, PageFilesTest 3, BrowserWindowTest 4, BrowserTabsTest 4, BrowserMenuTest 3, BrowserAppTest 2, AppBoundaryTest 1). sourcecheck desktopapp 위반 0건(34개 파일).
미해결 사항: 메뉴에는 북마크(P31-06), 설정·개인 정보 삭제(P31-07, P31-09), 찾기·원본·콘솔·방문 기록(P31-09), 인쇄(P31-10) 항목이 있고 그 명령은 아직 "아직 쓸 수 없는 명령" 알림만 낸다. 창 자체의 텍스트 필드에 포커스가 있을 때의 편집 명령과 실제 키보드 입력은 실제 창에서 확인해야 한다(P31-11). 이 PC 는 Windows 11, Maven 3.8.8(JDK 21 로 실행)이며 이전 기록의 PC(Windows 10, JDK 8u202 로 Maven 실행)와 다르다.
다음 작업 번호: P31-06
-----------------------------------------------------------------------------------------------
=== P31-05-a 호스트 편집 명령 (2026-11-27) ===
현재 작업 번호: P31-05-a 구현과 집중 시험까지. 사용자 요청(사용 한도)으로 여기서 중단했다.
완료한 내용: SwingWebPanel.copy()/cut()/paste()/selectAll() (계약 5.26, 기능 표 API-34). core.PageKeyboard.editCommand 가 문서 큐에서 포커스 요소에 명령을 실행하고, 폼 텍스트 컨트롤의 편집기가 열려 있으면 그 편집기가 처리한다(core.ControlOverlays.getActiveEditor). 컴포넌트가 스스로 명령으로 처리하는 키(Ctrl+C/Insert/A, 붙여넣기 키, 확대 키, 편집 가능한 곳의 Ctrl+X/B/I/U/Z/Y 와 Shift+Delete)는 KeyEvent 를 소비해 호스트 메뉴의 가속 키가 같은 일을 두 번 하지 않게 했다.
변경 파일: browser 의 SwingWebPanel.java, core/PageKeyboard.java, core/ControlOverlays.java, 시험 core/EditCommandsTest.java(신규). docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/progress/desktopapp.md, README.md, README.ko.md, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 javac 로 바뀐 소스만 덧컴파일해 자체 실행기로 core.EditCommandsTest 5건 통과(C-EDITCMD-1~5). mvn -B -o -pl desktopapp -am "-Dtest.filter=desktopapp" verify 성공(전체 모듈 컴파일, 앱 시험 15건, run-app-smoke). 키 소비를 바꾼 뒤의 브라우저 전체 회귀(mvn -B -o verify)는 실행하지 않았다.
미해결 사항: (1) 브라우저 전체 회귀를 실행해 키 소비 변경의 영향을 확인해야 P31-05-a 를 체크할 수 있다. (2) P31-05-b(메뉴 막대)는 시작하지 않았다. 설계는 docs/progress/desktopapp.md 7.4절에 있다. 커밋하지 않은 초안 파일(Commands, BrowserMenu, ZoomSteps, PageFiles, PageFilesTest)은 git 이 무시하는 build/p31/stage 에만 있으므로 그 폴더가 없으면 7.4절의 설계로 다시 만든다.
다음 작업 번호: P31-05-a 의 전체 회귀, 이어서 P31-05-b
-----------------------------------------------------------------------------------------------
=== P31-04-a desktopapp 탭 브라우징 (2026-11-27) ===
현재 작업 번호: P31-04-a 완료. P31-04-b(링크를 새 탭에서 열기)는 P31-08의 확장 지점과 함께 한다. P31-05 진행 중.
완료한 내용: 창마다 JTabbedPane 과 탭 머리(ui.TabHeader: 제목, 읽는 중 표시, 닫기 단추, 도구 설명). 새 탭(도구 모음의 + 단추, 설정 tabs.newTabPage), 탭 닫기(닫기 단추, 가운데 클릭), 닫은 탭 다시 열기(창마다 20개), 탭 전환(selectTab, selectNextTab), 활성 탭에 따른 제목 표시줄·주소 표시줄·버튼·상태 표시줄 전환, 탭을 닫으면 dispose, 마지막 탭을 닫으면 창 닫기, 탭이 여럿인 창을 닫기 전 확인(설정 tabs.confirmClose, BrowserApp.Prompts). SwingWebPanel 에 쿠키 저장소 공유(CookieJar, new SwingWebPanel(CookieJar), getCookieJar(), clearCookies(); 계약 5.24, 기능 표 API-32)와 살아 있는 문서 제목(getTitle() 과 title 속성이 document.title 변경을 따름; 계약 5.25, API-33)을 추가했다.
변경 파일: browser 의 CookieJar.java(신규), SwingWebPanel.java, core/BrowserSession.java, core/PageSnapshot.java, core/PageRuntime.java, 시험 CookieJarTest·LiveTitleTest(신규). desktopapp 의 BrowserApp.java, model/Settings.java, ui/BrowserTab.java, ui/BrowserWindow.java, ui/NavigationBar.java, ui/TabHeader.java(신규), 시험 ui/BrowserTabsTest(신규)·ui/TestPages. docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/progress/desktopapp.md, README.md, README.ko.md, desktopapp/README.md, desktopapp/AGENTS.md, AGENTS.md, 이 문서.
검증 결과: JDK 8u202 의 mvn -B -o verify(JDK 6u45 javac·java). 엔진 892건 통과/0 실패. 브라우저 3,837건 통과/4 실패/12 건너뜀. 실패 4건은 모두 Web Audio 실시간 출력 스레드 시험이다: WebAudioComponentTest.testNavigationEndsTheContexts, WebAudioOutputComponentTest.testDefaultOutputLetsAContextRunWithoutAScriptError, OutputRenderDriverTest.testNoDeviceIsSilentButTheTimeRunsAtRealSpeed(이 3건은 P22-16-c4 에 기록된 기존 실패), WebAudioComponentTest.testScriptsOffAndDispose(같은 스위트에서 렌더링 스레드 수 기대 3, 실제 2. 이번 실행에서 처음 보았고 따로 다시 실행해 보지 못했다). 브라우저 단계가 실패로 끝나 이 실행에서는 desktopapp 단계가 돌지 않았으므로 mvn -B -o -pl desktopapp -am "-Dtest.filter=desktopapp" verify 를 따로 실행했다: 성공, JRE 6u45 에서 앱 시험 15건 통과(AddressInputTest 4, BrowserWindowTest 4, BrowserTabsTest 4, BrowserAppTest 2, AppBoundaryTest 1), run-app-smoke 통과(이 실행의 작업 트리에는 P31-05-a 의 변경도 들어 있었다). 실제 창 화면 캡처(JRE 6u45, Windows 10)로 탭 줄과 탭 머리를 확인했다.
미해결 사항: P31-04-b(링크의 가운데 클릭, Ctrl+클릭, 문맥 메뉴로 새 탭 열기)와 탭 전환 단축키(P31-05)가 남았다. WebAudioComponentTest.testScriptsOffAndDispose 의 원인은 확인하지 않았다(P22-16-c4 와 함께 볼 것). 쿠키는 파일에 저장하지 않으므로 프로그램을 끝내면 사라진다. 실제 마우스·키보드 조작 확인은 P31-11 에 남는다.
다음 작업 번호: P31-05
-----------------------------------------------------------------------------------------------
=== P31-03 desktopapp 주 창과 탐색 도구 모음 (2026-11-26) ===
현재 작업 번호: P31-03 완료. P31-04 진행 중.
완료한 내용: 제목 표시줄(페이지 제목 또는 주소 + 앱 이름), 탐색 도구 모음(뒤로·앞으로·새로고침·멈춤·홈 버튼, 이력 메뉴, Shift+새로고침), 주소 표시줄(입력 정규화, 편집 중인 글 보호, Enter/Esc, 읽는 중인 주소 표시), 상태 표시줄(상태 문구, 진행 막대, 확대 비율). 설정 모델(홈 페이지, 검색 주소 서식; 파일 저장은 P31-07)과 UI 글의 영어·한국어 선택을 넣었다.
변경 파일: desktopapp의 Texts.java, model/AddressInput.java, model/Settings.java, model/package-info.java, ui/BrowserTab.java, ui/NavigationBar.java, ui/StatusBar.java, ui/Icons.java(신규), BrowserApp.java, ui/BrowserWindow.java, 시험 model/AddressInputTest.java, ui/BrowserWindowTest.java, ui/TestPages.java(신규), AppBoundaryTest.java, desktopapp/README.md, desktopapp/AGENTS.md, docs/progress/desktopapp.md, AGENTS.md, 이 문서.
검증 결과: JDK 8u202의 mvn -B -o -pl desktopapp -am "-Dtest.filter=desktopapp" verify 성공. JRE 6u45에서 앱 시험 11건 통과, 건너뜀 0건(AddressInputTest 4, BrowserWindowTest 4, BrowserAppTest 2, AppBoundaryTest 1). run-app-smoke 통과. sourcecheck desktopapp 위반 0건. 로그 build/p31/p3103.log. 실제 창 확인: JRE 6u45, Windows 10에서 창을 띄워 classpath 예제 페이지를 읽고 화면을 캡처했다(build/p31/shot/p3103.png: 제목 표시줄, 아이콘 버튼의 활성·비활성, 주소, 상태 문구 Done, 100%).
미해결 사항: 창 시험은 버튼을 doClick()으로 눌렀다. 실제 마우스·키보드·한글 입력기 조작은 확인하지 않았다(P31-11). 링크 위 주소 표시는 컴포넌트의 상태 문구에 맡겼고 실제 포인터로는 확인하지 않았다.
다음 작업 번호: P31-04
-----------------------------------------------------------------------------------------------
=== P31-02 desktopapp 모듈 골격 (2026-11-26) ===
현재 작업 번호: P31-02 완료. P31-03 진행 중.
완료한 내용: Maven 모듈 desktopapp(swingwebpanel-desktopapp)을 만들어 부모 POM에 등록했다. Main(주소 인수, --smoke), BrowserApp(열린 창 목록, 마지막 창이 닫히면 종료), ui.BrowserWindow(JScrollPane 안의 SwingWebPanel, 제목 표시줄에 페이지 제목과 앱 이름). 실행 JAR desktopapp/target/swingwebpanel-desktopapp.jar는 앱과 SwingWebPanel, 엔진 클래스를 합친 단일 JAR이다. run.sh/run.bat, README.md, AGENTS.md를 두었다. sourcecheck 기본 경로와 ARCHITECTURE, 루트 README에 모듈을 추가했다.
변경 파일: pom.xml, desktopapp/**(신규), tools/sourcecheck/src/sourcecheck/SourceCheck.java, tools/sourcecheck/AGENTS.md, docs/ARCHITECTURE.md, README.md, README.ko.md, AGENTS.md, 이 문서.
검증 결과: JDK 8u202의 mvn -B -o -pl desktopapp -am "-Dtest.filter=desktopapp" verify 성공(JDK 6u45 javac·java). 앱 시험 3건 통과(AppBoundaryTest 1, BrowserAppTest 2), 건너뜀 0건. run-app-smoke: JDK 6u45에서 java -jar swingwebpanel-desktopapp.jar --smoke가 "desktopapp smoke ok"와 종료 코드 0. 실행 JAR의 MANIFEST에 Main-Class 확인, browser/target/swingwebpanel.jar에 desktopapp 클래스 0개. sourcecheck 위반 0건. 로그 build/p31/p3102.log.
미해결 사항: 실제 창을 띄워 눈으로 확인하는 일은 P31-11에서 한다. 이 실행의 창은 보이지 않게 만든 것이다.
다음 작업 번호: P31-03
-----------------------------------------------------------------------------------------------
=== P31-01 desktopapp 범위와 구조 확정 (2026-11-26) ===
현재 작업 번호: P31-01 완료. P31-02 진행 중.
완료한 내용: docs/progress/desktopapp.md를 새로 써서 범위(필수 기능과 범위 밖), 모듈(desktopapp/, swingwebpanel-desktopapp, 실행 JAR), 구조(model/ui 분리, 탭 하나 = SwingWebPanel 하나), 사용자 데이터(사용자 홈/.swingwebpanel/desktopapp, UTF-8 텍스트, 임시 파일 후 교체, 손상 파일 보존), SwingWebPanel 보완 목록의 결정을 기록했다.
변경 파일: docs/progress/desktopapp.md(신규), AGENTS.md, 이 문서.
검증 결과: 문서만 변경했다. 보완 목록은 코드를 확인해 작성했다(FontResolver의 정적 글꼴 대응, FrameApi/FrameNavigator의 새 창 처리, SwingWebPanel의 쿠키 저장소 필드와 BrowserSession.dispose()의 저장소 비우기, PageKeyboard의 편집 단축키, window.print()와 인쇄 이벤트의 현재 상태).
미해결 사항: P31-02 이후 구현. P30 구현 중 확인한 사실(파싱 중 스크립트는 로더 스레드에서 실행)을 P31-08-a·b 설계에서 다시 확인해야 한다.
다음 작업 번호: P31-02
-----------------------------------------------------------------------------------------------
=== P30-02·P30-03 본 창 닫기 허용 구현과 검증, P30 완료 (2026-11-26) ===
현재 작업 번호: P30-02, P30-03 완료. P30 완료.
완료한 내용: setRootWindowClosingEnabled/isRootWindowClosingEnabled, closeRootWindow()(기본 System.exit(0)), 속성 rootWindowClosingEnabled를 추가했다. window.close()와 window.closed를 구현했다(최상위 창, 프레임에서 본 top, 교차 오리진 창이 같은 판정을 쓴다). 창마다 "웹 콘텐츠가 만든 창" 표시와 닫는 중 상태를 BrowserSession에 두고, 닫기 요청은 세션 수준 처리기(WindowCloseHandler)로 EDT에 전달한다. 호스트가 만든 창은 설정이 켜졌을 때 같은 컴포넌트의 문서가 부른 경우만 닫는다. 페이지의 이동은 닫기를 취소하지 않고 호스트 조작(setPage, setContent, back, forward, refresh, clean, dispose, JavaScript 끄기, 설정 끄기)만 취소한다. 닫기 전에 언로드 이벤트를 한 번 실행한다.
변경 파일: SwingWebPanel.java, core/BrowserSession.java, core/WindowCloseHandler.java(신규), core/TopContext.java, core/FrameContext.java, js/host/BrowsingContext.java, js/host/FrameApi.java, js/host/CrossOriginWindow.java, js/host/WindowGlobals.java, js/host/PageScripts.java, browser/pom.xml, 예제 BlankPageExample.java와 examples/README.md(시작 페이지의 window.close() 단추, JRE 6u45에서 --smoke 통과), 시험 RootWindowClosingTest.java·RootWindowClosingExitMain.java·core/WebContentWindowClosingTest.java(신규), 전역 변수 이름을 바꾼 시험 5개(ElementStatesTest, CanvasOffscreenTest, MediaElementSourceScriptTest, RealtimeContextScriptTest, WebAudioOutputScriptTest), README.md, README.ko.md, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, AGENTS.md, 이 문서.
검증 결과: JDK 8u202의 mvn -B -o verify(JDK 6u45 javac·java)에서 엔진 892건 통과. 브라우저 3,822건 통과, 11건 실패, 13건 건너뜀(Opus 원본 벡터 12건, 부하로 측정 생략 1건). 로그 build/p30-verify.log. 실패 11건의 내역: (1) 전역 변수 이름 closed를 쓰던 시험 스크립트 5건(ElementStatesTest.testDialog, MediaElementSourceScriptTest 2건, RealtimeContextScriptTest.testLimitOfOpenContexts, WebAudioOutputScriptTest.testSuspendResumeAndCloseControlTheOutput). window.closed가 브라우저와 같이 읽기 전용 접근자가 되어 대입이 무시된 것이며, 변수 이름을 바꾼 뒤 재실행에서 통과했다. (2) 기존 P22-16-c4 실패 3건(WebAudioComponentTest.testNavigationEndsTheContexts, WebAudioOutputComponentTest.testDefaultOutputLetsAContextRunWithoutAScriptError, OutputRenderDriverTest.testNoDeviceIsSilentButTheTimeRunsAtRealSpeed). 재실행에서도 같은 증상으로 실패했다. (3) 전체 실행에서만 실패하고 재실행에서 통과한 3건(AudioWorkletComponentTest.testTheThreadsEndWithThePage, AudioWorkletLifecycleTest.testManyPagesLeaveNoThreads, WorkerBroadcastTest.testWorkersHearEachOtherAndClosedChannelsAreSilent). 재실행: -Dtest.filter=webaudio 500건 통과·3건 실패((2)의 3건, 로그 build/p30-webaudio.log), JRE 6u45 직접 실행으로 ElementStatesTest·CanvasOffscreenTest·WorkerBroadcastTest 23건 통과. P30 시험: -Dtest.filter=WindowClosing 7건 통과, run-root-close-exit는 허용 시 종료 코드 0·미허용 대조 3. sourcecheck 위반 0건(3,355개 파일). 시험 스크립트를 고친 뒤 전체 회귀를 다시 돌리지는 않았다.
미해결 사항: 웹 콘텐츠가 만든 창을 실제로 만드는 경로(팝업, _blank)는 P31-08에서 추가한다. 이 컴포넌트는 이동이 시작되면 떠나는 페이지의 스크립트를 중단하므로 location 대입 뒤의 close()는 실행되지 않는다(계약 5.23에 기록). P22-16-c4의 기존 실패(Web Audio 재생 시각, 웹 글꼴)는 그대로 남아 있다.
다음 작업 번호: P31-01
-----------------------------------------------------------------------------------------------
=== P30-01 본 창 닫기 허용 계약 확정 (2026-11-26) ===
현재 작업 번호: P30-01 완료. P30-02 진행 중.
완료한 내용: API_CONTRACT 5.23절(본 창 닫기 허용)을 새로 쓰고 2절 요약표, 3절 초기 상태, 4절 속성 통지, 5.13/5.14절, 10절 사례(C-ROOTCLOSE-1~8)를 갱신했다. 기능 표에 API-31 행(미구현)을 추가했다.
변경 파일: docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, AGENTS.md, 이 문서.
검증 결과: 문서만 변경했다. tools/webfetch(JRE 25 실행)로 https://html.spec.whatwg.org/multipage/nav-history-apis.html 을 조회했다(상태 200, last-modified Thu, 26 Nov 2026 00:20:43 GMT, Last Updated 26 November 2026). close() 단계, script-closable, closed 정의를 본문에서 확인했다.
미해결 사항: 구현과 시험(P30-02, P30-03).
다음 작업 번호: P30-02
-----------------------------------------------------------------------------------------------
=== P30 구현 방안 수정: P31 팝업·탭과의 충돌 제거 (2026-11-26) ===
현재 작업 번호: 계획 문서 작업. P30·P31 구현은 시작하지 않았다.
완료한 내용: P30이 P31에서 일으킬 문제를 검토해 P30-01~03을 고쳤다. 찾은 문제: 팝업의 window.close()가 closeRootWindow()를 거쳐 System.exit(0)로 프로그램을 끝낼 수 있음, 같은 오리진 팝업의 opener.close()로 종료 가능, "이동하면 예약 취소" 규칙 때문에 로딩 중인 팝업(w = window.open(url); w.close())이 닫히지 않음, Swing 부품이 붙기 전의 팝업에 닫기를 전달할 곳이 없음, 닫기 뒤 dispose()의 언로드 이벤트 중복. 수정: 창마다 표준의 "웹 콘텐츠가 만든 창" 표시를 두고, 호스트가 만든 창만 설정과 closeRootWindow()를 쓴다. 웹 콘텐츠가 만든 창은 담은 쪽만 닫는다. 호스트가 만든 창은 같은 컴포넌트 안의 호출만 받는다. 닫는 중 상태는 창(BrowserSession/TopContext)에 두고 isClosed()로 통일한다. 페이지 이동은 닫기를 취소하지 않고 호스트 조작만 취소한다. 닫기는 세션 수준 처리기로 전달한다. 언로드는 한 번만 보낸다. P31-08(요청 객체로 만든 창의 표시, 닫기 경로, 시험)과 창·탭 닫기 문구도 맞췄다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 문서만 변경했다. 표준은 HTML Living Standard(nav-history-apis, document-sequences, 2026-11-26 갱신본)를 조회해 script-closable·is created by web content·closed·window.close() 단계를 확인했다(P30-01에서 tools/webfetch로 다시 고정한다). 코드: TopContext.isClosed()는 session.isDisposed()만 본다. clean()/dispose()는 BrowserSession.unloadCurrentPage()로 언로드 이벤트를 보낸다.
미해결 사항: P22-16-c4, P18-08-d, P22-16-e는 P31 뒤에 진행한다.
다음 작업 번호: P30-01
-----------------------------------------------------------------------------------------------
=== P31-08-g 기본 팝업 창을 JDialog로 변경 (2026-11-26) ===
현재 작업 번호: 계획 문서 작업. P30·P31 구현은 시작하지 않았다.
완료한 내용: 사용자 질문에 따라 SwingWebPanel 기본 팝업 창과 desktopapp의 "팝업 창"을 JFrame 대신 비모달 JDialog(소유자: 여는 패널의 창, 다운로드 팝업과 같은 방식)로 바꿨다. 근거: 모달 대화 상자 안의 SwingWebPanel에서도 팝업을 조작할 수 있고, 여는 창 위에 머물며 작업 표시줄에 따로 생기지 않는다. 차이(최소화·최대화 단추 없음, 소유자 창과 함께 닫힘)는 계약과 기능 표에 기록하도록 했다. desktopapp의 "새 창"은 JFrame으로 유지했다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 문서만 변경했다. 확인한 코드: download.SwingDownloadDialog는 패널의 창을 소유자로 하는 MODELESS JDialog이다.
미해결 사항: P22-16-c4, P18-08-d, P22-16-e는 P31 뒤에 진행한다.
다음 작업 번호: P30-01
-----------------------------------------------------------------------------------------------
=== P31-08 팝업 차단과 열 위치 결정 (2026-11-26) ===
현재 작업 번호: 계획 문서 작업. P30·P31 구현은 시작하지 않았다.
완료한 내용: 사용자 결정을 기록했다. 사용자 조작 없이 연 팝업은 기본 차단하고 SwingWebPanel 메서드(setPopupBlockingEnabled, 기본안 이름)로 바꿀 수 있다. 팝업은 기본으로 팝업 창에 열고 desktopapp 설정에서 새 창·새 탭으로 바꿀 수 있다. P31-08-f(차단)·g(열 위치), P31-07 설정 항목, 검증 항목을 추가했다. SwingWebPanel은 다운로드 팝업과 같은 재정의 가능한 기본 팝업 창을 제공하는 것을 기본안으로 했다. 이에 따라 "기본 동작을 바꾸지 않는다"는 P31 규칙에 팝업 예외를 적었다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 문서만 변경했다.
미해결 사항: P22-16-c4, P18-08-d, P22-16-e는 P31 뒤에 진행한다.
다음 작업 번호: P30-01
-----------------------------------------------------------------------------------------------
=== P31-08 팝업 제어 결정과 구현 방안 검토 (2026-11-26) ===
현재 작업 번호: 계획 문서 작업. P30·P31 구현은 시작하지 않았다.
완료한 내용: 사용자 결정에 따라 window.open이 돌려준 창 객체로 팝업을 제어하는 기능을 필수로 기록했다. 구현 방안을 검토해 P31-08-a~e로 나누었다. 채택안: opener로 이어진 창들이 문서 스레드(이벤트 루프)를 공유한다. 새 세션은 문서 스레드에서 Swing 부품 없이 동기적으로 만들고(스크립트 가능한 처음 about:blank, 오리진 상속), 호스트 부품은 나중에 EDT에서 붙인다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 문서만 변경했다. 확인한 코드: NavigationController가 컴포넌트마다 문서 스레드 하나를 만들고 폐기할 때 shutdownNow로 끝낸다. 프레임은 같은 스레드에서 실행되며 WindowProxy(문맥별 정체성)와 CrossOriginWindow로 접근한다. 페이지마다 잠금과 Promise 작업 큐가 따로 있다. 최상위 문서의 opener는 P27의 호스트 창이다. FrameContext는 스크립트를 실행할 수 있는 처음 about:blank 문서를 오리진 상속으로 만든다.
미해결 사항: 팝업 차단 여부, 팝업을 창과 탭 중 어디에 열지(사용자 검토 중). P22-16-c4, P18-08-d, P22-16-e는 P31 뒤에 진행한다.
다음 작업 번호: P30-01
-----------------------------------------------------------------------------------------------
=== P31 범위에 탭과 인쇄 추가 (2026-11-26) ===
현재 작업 번호: 계획 문서 작업. P30·P31 구현은 시작하지 않았다.
완료한 내용: 사용자 결정으로 desktopapp(P31)의 필수 범위에 탭 브라우징과 인쇄를 넣었다. P31-04(탭)와 P31-10(인쇄)을 추가하고 이후 항목 번호를 P31-11까지 조정했다. SwingWebPanel 보완 후보에 탭·창 사이 쿠키 공유(g)와 인쇄 API(h)를 추가했다. 팝업 관련 사항(opener 관계, 팝업 차단, 창/탭 선택)은 사용자가 검토 중이므로 P31-08에 "사용자 결정 대기"로 표시했다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 문서만 변경했다. 확인한 코드: SwingWebPanel은 isShowing()으로 document.visibilityState를 바꾼다. 쿠키 저장소는 컴포넌트마다 따로이다(BrowserSession에 저장소를 받는 생성자는 있지만 SwingWebPanel에서 지정할 수 없다). window.print()는 빈 함수이고 beforeprint/afterprint는 처리기 속성만 있으며 @page는 CSSOM으로만 해석한다.
미해결 사항: 팝업 관련 사용자 결정. P22-16-c4, P18-08-d, P22-16-e는 P31 뒤에 진행한다.
다음 작업 번호: P30-01
-----------------------------------------------------------------------------------------------
=== P30·P31 작업 계획 추가 (2026-11-26) ===
현재 작업 번호: 계획 문서 작업. P30·P31 구현은 시작하지 않았다.
완료한 내용: 사용자 요청으로 AGENTS.md 개발 계획에 P30(setRootWindowClosingEnabled: 본 창의 window.close() 허용, 허용 시 System.exit(0))과 P31(Maven 하위 모듈 desktopapp: SwingWebPanel 기반 Swing 웹 브라우저)을 추가했다. 진행 순서를 P30 → P31 → P22 및 실환경 마무리로 갱신하고, P22-16의 전체 완료 조건과 중간 실행 목표 표에 P30·P31을 넣었다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 문서만 변경했다. 계획 작성 전 현재 코드를 확인했다: WindowGlobals의 window.close()는 빈 함수이고 최상위 창에 closed가 없다. FrameApi의 window.open은 새 창이 필요하면 null을 반환하고, FrameNavigator는 링크·폼의 _blank를 현재 문맥에서 연다. FontResolver의 일반 글꼴 대응은 정적이다.
미해결 사항: P22-16-c4(즉시 응답 웹 글꼴 1건, Web Audio 재생 시각 3건)와 P18-08-d, P22-16-e는 P31 뒤에 이어 진행한다.
다음 작업 번호: P30-01
-----------------------------------------------------------------------------------------------
=== P22-16-c3 배포 JAR 전체 회귀 기록 (2026-11-26) ===
현재 작업 번호: P22-16-c3 완료. P22-16-c4와 P22-16 전체는 미완료.
완료한 내용: 고정 커밋 1a28381에서 배포 JAR로 전체 JRE 6 회귀를 실행했다. 앞선 디렉터리 클래스패스와 결과를 대조하고, 실패를 두 배포 JAR에서 개별 재실행했다.
변경 파일: AGENTS.md, progress/p22.md, 이 문서.
검증 결과: JDK 8u202의 mvn -B -o verify에서 JRE 6u45 엔진 892건 통과, 브라우저 3,835건 통과·4건 실패·건너뜀 0건. 캐시 첫 이동과 호스트 경계 검사는 통과했다. RFC 6716/8251 원본 Opus 벡터와 Java Sound 라인의 무음 입력 시험을 통과했다. StaticPageExample과 MessageExample의 JRE 6u45 독립 실행도 통과했다. 로그는 build/p22-verify-1a28381.log에 있다.
미해결 사항: 즉시 응답하는 웹 글꼴 선택 1건 및 Web Audio 재생 시각 3건. 이전 JAR에서도 각 실패를 최소 한 번 재현했으며 정확한 원인은 남아 있다. 실제 스피커 청취는 개발자의 샘플 웹게임 확인으로 이월했다.
다음 작업 번호: 재개 후 P22-16-c4와 P18-08-d를 진행한다.
-----------------------------------------------------------------------------------------------
=== P22-16-c3 JRE 6 회귀에서 배포 JAR 사용 (2026-11-26) ===
현재 작업 번호: P22-16-c3 완료. P22-16 전체는 미완료.
완료한 내용: 브라우저 Maven 회귀는 실제 합본 JAR을 클래스패스 앞에 둔다. 호스트 바이트코드 검사에서 디렉터리와 JAR을 읽는다.
변경 파일: pom.xml, browser/pom.xml, HostIndependenceTest.java, AGENTS.md, progress/p22.md, 이 문서.
검증 결과: 디렉터리 클래스패스의 새 JRE 6에서 첫 캐시 이동 제한 시간 오류를 재현했다. 스레드는 파일에서 CoreLibInstaller를 읽고 있었다. 같은 커밋의 합본 JAR은 새 JRE 6 프로세스 4회 통과했다. 변경 후 mvn -B -o -Dtest.filter=CacheIntegrationTest test의 JRE 6 캐시 시험 6건과 합본 JAR의 호스트 경계 검사 1건이 통과했다. sourcecheck·diff 검사 위반 0건.
미해결 사항: 합본 JAR로 전체 브라우저 회귀를 다시 실행한다. P18-08-d 미디어 적합성과 P22-16 HTML·CSS·DOM 기능 격차를 계속 검증한다.
다음 작업 번호: P22-16-c의 고정 커밋 전체 회귀 및 P22-16-e.
-----------------------------------------------------------------------------------------------
=== P18-08-d1 오디오의 진행·정체 이벤트 간격 (2026-11-26) ===
현재 작업 번호: P18-08-d1 완료. P18-08 전체는 미완료.
완료한 내용: HTML5 REC §4.7.10.5에 맞춰 들어온 바이트를 350 ms 창에서 합친다. 새 바이트가 없는 중복 통지는 정체 기한을 바꾸지 않는다. 취소와 새 로드는 해당 전송의 진행·정체 타이머를 정리한다.
변경 파일: MediaElements.java, MediaElementsTest.java, AudioIntegrationTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: 2026-11-26 webfetch로 HTML5 2014 REC를 조회했다. JDK 6u45 컴파일과 JRE 6u45의 집중 미디어 요소 24건, 실제 HTTP·미디어·컨트롤 회귀 47건이 통과했다. sourcecheck·diff 검사 위반 0건. 고정 커밋 2455a5f의 별도 Maven 전체 실행이 진행 중이며 첫 캐시 사례에서 진행률 50 제한 시간 오류가 발생했다.
미해결 사항: 첫 캐시 이동 진행률 원인, 오디오 데이터 가용성·기준 판본 대조, HTML·CSS·DOM 잔여 적합성. 실제 스피커 청취는 개발자의 샘플 웹게임 확인으로 이월했다.
다음 작업 번호: 캐시 진행률 재현 후 P18-08-d와 P22-16 적합성.
-----------------------------------------------------------------------------------------------
=== P18-08-c3b HTTP와 로컬 페이지의 긴 오디오 스풀 (2026-11-26) ===
현재 작업 번호: P18-08-c3b, P18-08-c3 및 P18-08-c 완료. P18-08 전체는 미완료.
완료한 내용: 큰 응답·길이 미상·전송 압축 오디오를 받은 뒤 1 MiB가 넘으면 임시 파일을 쓴다. 작은 비압축 HTTP 응답과 304는 기존 메모리 캐시를 쓰며 변경된 큰 조건부 응답도 스트림으로 처리한다. 요청·대기 DOM 작업·재생기 소유 단계에서 실패·폐기·취소를 정리한다.
변경 파일: PageResources.java, MediaRequestSource.java, MediaElements.java, MediaData.java, HttpCache.java, AudioIntegrationTest.java, MediaElementsTest.java, TestHttpServer.java, AGENTS.md, FEATURE_MATRIX.md, ARCHITECTURE.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 컴파일했다. JRE 6u45 -Xmx32m의 실제 HTTP 72 MiB WAV, 304/조건부 변경, 탐색·PCM·중단·스풀 삭제와 file/classpath를 포함한 통합 시험 10건 통과. HTTP 캐시·미디어·blob·텍스트 트랙 포함 집중 실행 127건 통과. 폐기·오래된 파일 콜백을 보강한 미디어 요소 24건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: 미디어의 기준 판본 이벤트와 데이터 가용성 대조, HTML·CSS·DOM 최종 적합성. 실제 스피커 청취는 개발자의 샘플 웹게임 확인으로 이월했다.
다음 작업 번호: P18-08-d1.
-----------------------------------------------------------------------------------------------
=== P18-08-c3a 오디오 레지스트리와 재생기에 파일 전달 (2026-11-26) ===
현재 작업 번호: P18-08-c3a 완료.
완료한 내용: 레지스트리는 같은 MIME 힌트·시그니처 순서로 파일을 열고 재생기는 소스와 데이터를 닫는다. 메모리 진입점은 유지하며 파일 전용 재생에서도 배열 전용 등록 코덱에는 기존 16 MiB 한도 안에서 복사한 입력을 준다.
변경 파일: AudioDecoders.java, MediaData.java, MediaPlayer.java, MediaPlayerTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 컴파일했다. JRE 6u45의 -Xmx32m에서 MIME가 잘못 지정된 72 MiB WAV의 끝 탐색·PCM 출력, 디코딩 거부 후 삭제, 배열 전용 코덱의 재열기 등 재생기 시험 22건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: 본문을 받는 요청과 DOM 미디어 수명을 재생기 파일 경로로 연결한다.
다음 작업 번호: P18-08-c3b.
-----------------------------------------------------------------------------------------------
=== P18-08-c2d2 WebM의 페이지 단위 재포장과 파생 파일 (2026-11-26) ===
현재 작업 번호: P18-08-c2d2, P18-08-c2d 및 P18-08-c2 완료.
완료한 내용: WebM의 Vorbis·Opus 패킷을 공통 Ogg 페이지 작성기로 스풀에 쓰고 파생 자료를 디코더가 소유한다. 페이지 경계와 CRC, 시작·끝 샘플 보정을 유지한다. 원본 파일 핸들은 재포장 후 닫고 파생 파일은 PCM을 닫을 때 지운다.
변경 파일: MediaData.java, OggPageWriter.java, OpusInOgg.java, VorbisInOgg.java, WebmDecoder.java, OggReaderTest.java, WebmDecoderTest.java, ReferenceDecodeTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 컴파일했다. JRE 6u45의 -Xmx32m에서 파일과 배열의 실제 WebM, 두 경계의 Ogg 페이지·그라뉼, 1 MiB를 넘는 파생 Ogg의 탐색·삭제, 다른 오디오 참조 포함 47건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: 파일 디코더 레지스트리와 브라우저 재생의 요청·수명 연결.
다음 작업 번호: P18-08-c3a.
-----------------------------------------------------------------------------------------------
=== P18-08-c2d1 WebM/Matroska의 파일 색인 (2026-11-26) ===
현재 작업 번호: P18-08-c2d1 완료.
완료한 내용: EBML 요소, 트랙 및 레이싱 오프셋을 바이트 원천에서 읽고 페이로드는 복사하지 않는다. 산술 범위를 검사하고 형식·코덱 식별자와 초기화 레코드의 크기를 제한한다.
변경 파일: WebmFile.java, WebmDecoderTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 컴파일했다. JRE 6u45에서 레이싱 네 방식의 완전·잘린 파일을 배열과 비교하고 WebM·Opus 회귀 포함 12건을 통과했다. sourcecheck·diff 검사 위반 0건.
미해결 사항: WebM의 Ogg 재포장 및 파생 파일의 수명, 페이지 요청·재생 연결.
다음 작업 번호: P18-08-c2d2.
-----------------------------------------------------------------------------------------------
=== P18-08-c2c2b 네이티브·Ogg FLAC의 파일 읽기 (2026-11-26) ===
현재 작업 번호: P18-08-c2c2b, P18-08-c2c2 및 P18-08-c2c 완료.
완료한 내용: FLAC 메타데이터와 탐색 표는 바이트 원천에서 읽는다. 네이티브는 64 KiB부터 펼치는 읽기 창으로 프레임을 읽고 Ogg에서는 파일 패킷을 사용한다. CRC·탐색·입력 소유권을 유지한다.
변경 파일: FlacDecoder.java, FlacPcmSource.java, NativeFlacSource.java, OggFlacSource.java, ReferenceDecodeTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 컴파일했다. JRE 6u45와 -Xmx32m에서 FLAC 15개와 80,000바이트 이상의 네이티브 프레임을 검증했다. FLAC·Ogg·참조 오디오·다채널 회귀 44건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: WebM의 파일 읽기와 파생 자료, 브라우저 다운로드·재생기 적재.
다음 작업 번호: P18-08-c2d1.
-----------------------------------------------------------------------------------------------
=== P18-08-c2c2a Vorbis·Opus의 파일 패킷 연결 (2026-11-26) ===
현재 작업 번호: P18-08-c2c2a 완료.
완료한 내용: Vorbis·Opus 코덱은 Ogg 바이트 원천에서 패킷을 읽는다. 기존 배열의 시그니처·PCM·탐색과 연쇄 정책을 유지한다. PCM 소스가 인코딩 입력을 닫는다.
변경 파일: VorbisDecoder.java, VorbisSource.java, OpusDecoder.java, OpusSource.java, ReferenceDecodeTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 컴파일했다. JRE 6u45에서 Vorbis 9개, Opus 12개, 채널 배치가 바뀌는 Opus 연쇄의 16비트·float PCM과 역탐색, 파일 닫힘을 확인했다. 관련 Ogg·Vorbis·Opus·WebM·참조 회귀 포함 64건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: 네이티브 및 Ogg FLAC와 WebM, 브라우저 요청·재생기 적재.
다음 작업 번호: P18-08-c2c2b.
-----------------------------------------------------------------------------------------------
=== P18-08-c2c1 Ogg 페이지와 패킷의 파일 읽기 (2026-11-26) ===
현재 작업 번호: P18-08-c2c1 완료.
완료한 내용: 파일의 캡처와 페이지 헤더를 색인하고 패킷 읽기는 CRC를 검증한 페이지 버퍼 하나를 재사용한다. 분할 패킷과 그라뉼, 손상 복구 동작을 보존한다. 컨테이너 호출자가 원천을 소유한다.
변경 파일: OggPage.java, OggReader.java, OggStream.java, OggPacketStream.java, OggReaderTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 컴파일했다. JRE 6u45에서 Ogg 컨테이너 9건, Vorbis·Opus·FLAC·WebM 및 참조 음원 포함 총 70건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: Vorbis·Opus·FLAC 디코더의 파일 소유 및 연결과 브라우저 적재.
다음 작업 번호: P18-08-c2c2a.
-----------------------------------------------------------------------------------------------
=== P18-08-c2b2 AAC의 디스크 원시 블록 디코딩 (2026-11-26) ===
현재 작업 번호: P18-08-c2b 및 P18-08-c2b2 완료.
완료한 내용: ADTS 프레임과 MP4 샘플을 바이트 원천으로 색인한다. 좁은·float PCM 디코더가 한 블록 버퍼를 공유하며 파일 오류와 닫힘을 처리한다. MP4 AAC 접근 단위의 버퍼 한도는 1 MiB로 정했다.
변경 파일: AacDecoder.java, AacBlockInput.java, AacSource.java, AacFloatSource.java, ReferenceDecodeTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 컴파일했다. JRE 6u45에서 참조 AAC 25개와 CRC 필드 변형의 16비트·float PCM·탐색·닫힘 및 기존 AAC·MP4·참조 오디오 회귀 총 38건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: Ogg, FLAC, WebM의 디스크 원천과 브라우저 다운로드 적재.
다음 작업 번호: P18-08-c2c1.
-----------------------------------------------------------------------------------------------
=== P18-08-c2b1 MP4 샘플 표의 파일 읽기 (2026-11-26) ===
현재 작업 번호: P18-08-c2b1 완료.
완료한 내용: MP4 박스 및 샘플 표를 탐색 가능한 원천에서 읽으며 `mdat` 본문은 건너뛴다. 잘린 박스와 확장 크기 및 조각 필드의 범위를 확인하고 코덱 초기화 기록은 64 KiB 이내로 복사한다.
변경 파일: Mp4File.java, Mp4FileTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 컴파일했다. JRE 6u45의 -Xmx32m에서 72 MiB mdat, 일반·조각 샘플 표, 잘못된 확장 길이 등 MP4 시험 5건 통과. AAC·참조 오디오·float 회귀 포함 37건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: AAC 디코더에 파일의 원시 블록을 연결해야 한다. 다운로드와 재생기 연결은 P18-08-c3에 남는다.
다음 작업 번호: P18-08-c2b2.
-----------------------------------------------------------------------------------------------
=== P18-08-c2a MP3 프레임의 파일 디코딩 (2026-11-26) ===
현재 작업 번호: P18-08-c2a 완료.
완료한 내용: MP3 파일의 태그와 프레임 색인은 바이트 원천으로 읽는다. 디코딩은 프레임 하나의 버퍼를 재사용하고, 기존 지연·패딩 보정과 탐색 프리롤을 유지한다. 재생 중 입력 읽기 오류는 접근 실패로 전달한다.
변경 파일: Mp3Decoder.java, Mp3Header.java, Mp3Source.java, ReferenceDecodeTest.java, AGENTS.md, progress/media-play.md, progress/p22.md, 이 문서.
검증 결과: JDK 6u45로 컴파일했다. JRE 6u45에서 실제 MP3 16개와 잘린 사본의 파일/배열 PCM·탐색·닫힘을 확인했다. 기존 MP3·참조 오디오·float 회귀 포함 32건 통과. sourcecheck·diff 검사 위반 0건. 별도 고정 커밋 0a46d4a 전체 회귀는 엔진 892건, 브라우저 3,817건 통과와 출력 장치 2건 건너뜀으로 종료했다.
미해결 사항: AAC·FLAC·Ogg·WebM 바이트 원천과 페이지의 요청 연결. 전체 회귀 결과에는 PCM 및 MP3 파일 변경이 포함되지 않는다.
다음 작업 번호: P18-08-c2b1.
-----------------------------------------------------------------------------------------------
=== P18-08-c1b WAV·AIFF·AU의 파일 디코딩 (2026-11-26) ===
현재 작업 번호: P18-08-c1 및 P18-08-c1b 완료. 페이지 요청 연결은 미완료.
완료한 내용: 포맷 헤더를 바이트 원천에서 파싱하고 배열 API를 그대로 제공한다. 파일에서 필요한 블록만 읽어 16비트 및 float PCM을 출력한다.
변경 파일: ByteAudioDecoder.java, WavDecoder.java, AiffDecoder.java, AuDecoder.java, PcmSources.java, PcmByteSourceTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 컴파일했다. JRE 6u45와 -Xmx32m으로 72 MiB WAV의 첫·마지막 표본 및 역탐색을 포함한 파일 검증 4건을 통과했다. PCM·ADPCM·원천·참조 디코딩 회귀 55건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: 압축 코덱과 페이지 요청·플레이어의 임시 파일 연결. 실제 청취는 사용자 요청에 따라 샘플 웹게임 검증으로 이월했다.
다음 작업 번호: P18-08-c2a.
-----------------------------------------------------------------------------------------------
=== P18-08-c1a PCM·ADPCM 블록을 바이트 원천에서 읽기 (2026-11-26) ===
현재 작업 번호: P18-08-c1a 완료. 파일 헤더와 다운로드 연결은 미완료.
완료한 내용: PCM·float 경로는 최대 2,048프레임, ADPCM은 블록 한 개를 원천에서 읽는다. 배열 경로의 변환과 탐색은 보존하며 디코더가 닫힐 때 바이트 원천도 닫는다. 파일 읽기 오류를 미디어 접근 오류로 전달한다.
변경 파일: PcmSources.java, RawPcmSource.java, RawFloatSource.java, AdpcmSource.java, PcmByteSourceTest.java, AGENTS.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 바뀐 클래스를 직접 컴파일했다. JRE 6u45의 파일/배열 PCM과 float 비교, 짧은 ADPCM 블록, 탐색, 원천 닫힘, 참조 코덱 등을 포함해 53건을 통과했다. sourcecheck·diff 검사 위반 0건.
미해결 사항: WAV/AIFF/AU 헤더의 ByteSource 처리, 압축 코덱, 임시 파일의 요청·플레이어 연결. 0a46d4a 전체 회귀는 별도 작업 트리에서 실행 중이다.
다음 작업 번호: P18-08-c1b.
-----------------------------------------------------------------------------------------------
=== P22-16-c2 프레임 제거 시험의 첫 요청 동기화 (2026-11-26) ===
현재 작업 번호: P22-16-c2 완료. P22-16 전체는 미완료.
완료한 내용: 프레임이 첫 HTTP 응답을 받아 알린 뒤 부모가 제거하도록 시험을 동기화했다. 프레임 요청이 중단되고 부모의 요청은 계속되는 기존 단언을 유지한다.
변경 파일: FrameLifecycleTest.java, AGENTS.md, progress/p22.md, 이 문서.
검증 결과: JDK 6u45로 시험을 컴파일하고 JRE 6에서 해당 사례를 새 프로세스 5회, 프레임 수명 스위트 6건 실행해 전부 통과했다. sourcecheck·diff 검사 위반 0건.
미해결 사항: 최신 소스 전체 Maven 검증 및 P18-08의 오디오 자원 적재와 P22-16 적합성 범위.
다음 작업 번호: P18-08의 자원 적재, P22-16 적합성, 전체 검증.
-----------------------------------------------------------------------------------------------
=== P18-08-b3c 속성을 생략한 오디오 컨트롤 (2026-11-26) ===
현재 작업 번호: P18-08-b와 b3c 완료. P18-08 전체는 미완료.
완료한 내용: 문서의 스크립트 상태를 미디어 질의와 배치·그리기·입력에 전달한다. 스크립트를 끄면 controls가 없어도 오디오 막대를 만들고 원문과 실제 HTML 속성은 유지한다. 작성자의 숨김 스타일은 그대로 적용된다.
변경 파일: Document.java, Element.java, FocusManager.java, UaStyleSheet.java, PagePresentation.java, ParsingPageLoader.java, HtmlPageDocument.java, PageInput.java, DisplayListBuilder.java, MediaElements.java, AudioControlsIntegrationTest.java, AGENTS.md, FEATURE_MATRIX.md, progress/media-play.md, 이 문서.
검증 결과: 바뀐 클래스를 JDK 6u45로 컴파일하고 JRE 6의 오디오·포커스·샌드박스·CSS 미디어 질의·UA 스타일 등 집중 회귀 92건이 통과했다. 새 사례가 동적 재배치, 숨김 요소 건너뜀, 키보드 재생·마우스 일시정지, 원문 보존을 확인한다. sourcecheck·diff 검사 위반 0건.
미해결 사항: P18-08의 압축 자원 일괄 수신·용량과 일부 컨트롤 제약, 최신 Maven 전체 검증 및 P22-16의 적합성 항목. 스피커 청취는 사용자의 샘플 웹게임 확인으로 이월했다.
다음 작업 번호: P22-16-c2, P18-08의 자원 적재와 P22-16의 적합성.
-----------------------------------------------------------------------------------------------
=== P18-08-b3b 열린 문서의 JavaScript 비활성화와 오디오 재연결 (2026-11-26) ===
현재 작업 번호: P18-08-b3b 완료. P18-08-b3 전체는 미완료.
완료한 내용: JavaScript를 끄면 런타임과 그 출력을 닫고 동일 문서에 스크립트 없는 컨트롤을 연결한다. 현재 문서는 기존 재생을 자동 재시작하지 않으며 사용자가 재생하면 처음부터 시작한다. 파싱 중 끈 문서는 확정 때 새 문서의 리소스 정책으로 연결한다.
변경 파일: BrowserSession.java, PageRuntime.java, HtmlPageDocument.java, PageAudio.java, ParsingPageLoader.java, AudioControlsIntegrationTest.java, AGENTS.md, FEATURE_MATRIX.md, progress/media-play.md, 이 문서.
검증 결과: JRE 6u45 전환·파싱 경합 집중 시험 2건 통과. 미디어·프레임·컨텍스트·worker 회귀에서 72건 통과, 기존 프레임 제거 시험 1건 실패 후 같은 빌드의 단독 실행에서 통과했다. Web Audio의 장치·작업자 정리 5건을 포함했다. sourcecheck와 diff 검사 위반 0건.
미해결 사항: 기존 프레임 제거 시험은 첫 프레임 요청 전에 시간만으로 제거할 수 있어 더 확실한 동기화가 필요하다. 속성을 생략한 컨트롤의 UI와 최신 코드 전체 회귀가 남았다. 사용자는 청취를 샘플 웹게임으로 이월했다.
다음 작업 번호: P18-08-b3c 및 프레임 제거 회귀의 재현 조건 정리.
-----------------------------------------------------------------------------------------------
=== P22-07·P22-10·P22-16-c 고정 커밋 전체 검증과 청취 이월 (2026-11-26) ===
현재 작업 번호: P22-07, P22-10, P22-16-c와 P25-07의 자동 검증 범위 완료. P22-16 전체는 미완료.
완료한 내용: 별도 작업 트리의 4b87469에서 Maven 회귀와 패키징을 끝냈다. 사용자는 실제 스피커 청취를 이번 작업에서 건너뛰고 샘플 웹게임으로 직접 확인하기로 했다. JRE 6 실환경 증거와 시험 출력·실제 장치 미확인 결과를 구분했다.
변경 파일: AGENTS.md, progress/p22.md, 이 문서.
검증 결과: JDK 8u202에서 mvn -B -o verify, JDK/JRE 6u45에서 엔진 892건·브라우저 3,811건 통과, 실패 0건. Opus 원본 포함, Java Sound 믹서 부재로 장치 시험 2건 건너뜀. 패키징 JAR의 StaticPageExample·MessageExample smoke 통과.
미해결 사항: 4b87469 이후 변경의 전체 검사와 P18 오디오 잔여 동작 및 P22-16의 적합성 대조. 사람의 청취는 사용자 후속 확인이다.
다음 작업 번호: P18-08-b3 및 P22-16 잔여 기능.
-----------------------------------------------------------------------------------------------
=== P18-08-b3a 스크립트 없는 하위 문서의 오디오 (2026-11-26) ===
현재 작업 번호: P18-08-b3a 완료. P18-08-b3 전체는 미완료.
완료한 내용: 하위 프레임도 스크립트 없는 미디어 호스트를 사용한다. 문서에 적용된 샌드박스 자동 기능 권한을 고정하여, allow-scripts가 없는 프레임에서는 autoplay를 무시하지만 사용자 제어는 전달한다.
변경 파일: ParsingPageLoader.java, PageAudio.java, HostEnvironment.java, MediaElements.java, AudioControlsIntegrationTest.java, AGENTS.md, FEATURE_MATRIX.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 파일을 컴파일하고 JRE 6에서 오디오·프레임 배치·이동·샌드박스 회귀 57건 통과(실패 및 건너뜀 0). 프레임의 작성자 스크립트와 자동 재생 요청 없음, 입력 후 실제 PCM 수신, 프레임 폐기의 출력 닫힘을 확인했다. sourcecheck와 diff 검사 위반 0건.
미해결 사항: 열린 페이지에서 스크립트를 끌 때의 전환, controls 생략 시 조작 UI, 오디오 실제 청취와 최종 통합 검증.
다음 작업 번호: P18-08-b3b와 P18-08-b3c.
-----------------------------------------------------------------------------------------------
=== P18-08-b2 스크립트가 꺼진 새 최상위 문서의 오디오 (2026-11-26) ===
현재 작업 번호: P18-08-b2 완료. P18-08-b 전체는 미완료.
완료한 내용: 별도 스크립트 렐름 없이 기존 MediaElements로 최상위 문서의 오디오를 가져오고 재생한다. 리소스와 종료 이벤트는 확정된 문서 큐에서 처리하고 페이지를 해제하면 요청·출력을 닫는다. preload=none, 자동 재생, 실패 정리 및 원문의 보존을 검증했다.
변경 파일: PageAudio.java, UnscriptedMedia.java, ParsingPageLoader.java, HtmlPageDocument.java, MediaElements.java, AudioControlsIntegrationTest.java, AGENTS.md, FEATURE_MATRIX.md, progress/media-play.md, 이 문서.
검증 결과: 바뀐 클래스를 JDK 6u45로 컴파일한 뒤 JRE 6u45에서 오디오·포커스·텍스트 트랙·스크립트 페이지 수명·메타 갱신의 집중 회귀 91건 통과(실패 및 건너뜀 0). 별도 실행으로 스크립트 비활성 사례 2건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: 현재 페이지에서 스크립트를 끌 때의 이행, 하위 문서의 오디오, controls 생략 시 조작 UI, 실장치 청취. 4b87469의 별도 작업 트리에서 Maven 전수 실행 중이다.
다음 작업 번호: P18-08-b3 및 P22-16-c.
-----------------------------------------------------------------------------------------------
=== P18-08-b1 사용자 재생과 스크립트 프라미스 분리 (2026-11-26) ===
현재 작업 번호: P18-08-b1 완료. 스크립트 비활성 문서에서의 재생 연결은 미완료.
완료한 내용: 마우스·키보드 재생은 MediaElements의 공통 상태 전이를 직접 호출한다. 스크립트 play()는 기존 프라미스 이행·거부 동작을 유지한다. preload=metadata의 DOM 상태와 가져오기 제약을 구분했다.
변경 파일: MediaElements.java, AudioControlsIntegrationTest.java, AGENTS.md, FEATURE_MATRIX.md, progress/media-play.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 컴파일했다. 실제 JRE 6u45에서 미디어 컨트롤·DOM·텍스트 트랙·Web Audio 연결 58건 통과(실패 및 건너뜀 0). 문서가 Promise.prototype.catch를 바꿔도 사용자 재생이 그 메서드를 호출하지 않음을 확인했다. sourcecheck와 diff 검사 위반 0건.
미해결 사항: 스크립트 호스트가 없는 문서에서 기존 미디어 상태 기계를 연결해야 한다. 실장치 청취도 남았다.
다음 작업 번호: P18-08-b2 및 P22-16-c 전체 회귀 구분.
-----------------------------------------------------------------------------------------------
=== P18-08-a 오디오 컨트롤 키보드 입력 (2026-11-26) ===
현재 작업 번호: P18-08-a 완료. P18-08 전체는 미완료.
완료한 내용: controls 오디오는 탭 순서에 들어간다. 포커스한 오디오는 Space·Enter로 재생/일시정지, 좌우로 5초 탐색, 위아래로 음량 10% 조정, M으로 음소거를 지원한다. 취소된 keydown은 미디어를 조작하지 않는다.
변경 파일: FocusManager.java, PageKeyboard.java, HtmlPageDocument.java, AudioControlsIntegrationTest.java, AGENTS.md, FEATURE_MATRIX.md, progress/media-play.md, README.md, README.ko.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 별도 컴파일하고 JRE 6u45에서 AudioControlsIntegrationTest, AudioIntegrationTest, KeyboardFocusTest, EditingInputTest 28건을 실행해 모두 통과했다. sourcecheck와 git diff 검사 위반 0건. HTML5 REC §4.7.10.13을 2026-11-26에 webfetch로 조회했다.
미해결 사항: 현 세션 Java Sound 믹서 0개이며 스피커 청취는 미확인이다. JavaScript 비활성 상태, 자원 가져오기와 실제 컨트롤의 남은 제약은 AUD-10에서 추적한다.
다음 작업 번호: P18-08 잔여 동작과 P22-16-c 전체 회귀 확인.
-----------------------------------------------------------------------------------------------
=== P22-16-e2 다단에서 블록 가장자리의 분할 전파 (2026-11-26) ===
현재 작업 번호: P22-16-e2 완료. P22-16-e 전체는 미완료.
완료한 내용: 일반 블록의 첫째·마지막 정상 흐름 자식에서 전달되는 분할 값을 조상의 값과 합친다. 탐색 깊이 8의 제약을 없앴으며 다른 다단 문맥에는 안쪽 열 나눔을 전파하지 않는다.
변경 파일: MulticolLayouter.java, FragmentationBreakTest.java, AGENTS.md, FEATURE_MATRIX.md, progress/p22.md, 이 문서.
검증 결과: JDK 6u45로 변경 클래스를 별도 컴파일하고 JRE 6 TestRunner의 P22-16-e1 배치·렌더링·CSSOM 스위트에 사례 2건을 더해 70건 통과(실패 및 건너뜀 0). sourcecheck 및 diff 검사 위반 0건.
미해결 사항: CSS-20의 중첩 컨테이너 분할과 CSS-39의 다른 레이아웃 모드·인쇄 등. 현재 전체 회귀의 첫 브라우저 캐시 사례는 첫 이동을 확정했으나 30초 내 진행률이 100이 되지 않았다. 별도 실행 결과와 원인 조사가 필요하다.
다음 작업 번호: P18-08 오디오 및 P22-16-c 전체 회귀 판정.
-----------------------------------------------------------------------------------------------
=== P22-16-e1 화면 다단 분할과 쪽 나눔 구분 (2026-11-26) ===
현재 작업 번호: P22-16-e1 완료. P22-16 및 다단 분할 검토는 미완료.
완료한 내용: 쪽·영역 나눔을 요청하는 속성이 화면의 열을 강제로 나누지 않게 했다. 예전 별칭의 always는 원래의 쪽·열 키워드로 해석하며, var() 치환과 CSSOM 재직렬화에서도 별칭 의미를 보존한다.
변경 파일: PropertyRegistry.java, CssStyleDeclaration.java, MulticolLayouter.java, FragmentationBreakTest.java, AGENTS.md, FEATURE_MATRIX.md, progress/p22.md, 이 문서.
검증 결과: 기존 제품 JAR 위에 변경 클래스를 JDK 6u45로 컴파일하고 JRE 6u45 TestRunner로 집중 회귀 68건 통과(실패 및 건너뜀 0). 첫 실행의 잘못 지정한 CSSOM 스위트 이름을 CssomModelTest·StyleSheetTest로 고쳤다. sourcecheck 및 diff 검사 위반 0건. CSS Fragmentation 3의 2018-12-04 CR을 2026-11-26에 webfetch로 조회했다.
미해결 사항: 이미 시작한 Maven 전체 검증은 CSSOM 재직렬화 변경 전의 브라우저 클래스까지 포함한다. P22-16-e의 추가 제약과 상단 요구사항의 잔여 범위는 기능 표와 p22.md에 남아 있다.
다음 작업 번호: P22-16-e 다단 분할 전파 및 P22-16-c 전체 회귀 확인.
-----------------------------------------------------------------------------------------------
=== P22-16-c1 디코딩 취소 회귀와 대기 한도 분리 (2026-11-26) ===
현재 작업 번호: P22-16-c1 완료. P22-16-c 전체 회귀 미완료.
완료한 내용: 무작위 취소 사례의 전용 서비스가 디코딩 속도와 관계없이 시험 입력 150건을 받는다. 콜백·카운터 검증 중 실패해도 서비스를 닫는다. 제품의 요청 수·바이트 한도는 변경 없이 전용 사례로 확인한다.
변경 파일: AGENTS.md, AudioDecodeServiceTest.java, progress/p22.md, 이 문서.
검증 결과: JDK 8u202의 Maven에서 JDK/JRE 6u45로 실행한 `mvn -B -o -Dtest.filter=AudioDecodeServiceTest test`는 19건 통과(실패 및 건너뜀 0). JRE 6u45 독립 실행 12회 통과. sourcecheck와 `git diff --check` 위반 0건.
미해결 사항: 새 실행에서도 JRE 6 Java Sound 믹서가 없어 실제 라인 시험 2건을 건너뛰었다. P22-16의 전체 통합 검증과 규격 차이는 progress/p22.md에 기록한다.
다음 작업 번호: P22-16-c 전체 검증과 P22-16의 지원 범위 대조.
-----------------------------------------------------------------------------------------------
=== P22-15 검증 인계와 목표 일시 중지 (2026-11-26) ===
현재 작업 번호: P22-15 완료. 사용자 요청으로 현재 작업의 검증·문서 커밋 후 목표 일시 중지.
완료한 내용: 사용자 순서대로 P29·P27·P28을 완료했다. README.ko.md 소개의 원본 바이트를 보존하고 나머지를 갱신했으며 README.md를 영어로 작성했다(f475a6b). P22에서 innerText·0초 meta refresh·교체된 문서의 늦은 활성화를 개선하고 실환경 결과와 남은 규격 차이를 정리했다.
변경 파일: AGENTS.md, FEATURE_MATRIX.md, progress/p22.md 및 이 문서. 제품·시험 변경과 세부 검증은 아래 기록에 있다.
검증 결과: 루트 mvn -B -o -DskipTests package 성공, 실제 JRE 6의 패키징된 StaticPageExample·MessageExample 통과. 1952dc9의 mvn -B -o verify는 JRE 6 엔진 892건 통과, 브라우저 3,799건 통과·6건 실패·4건 건너뜀. 캐시 6건·워커 수명 12건·메시지 포트/글꼴 10건은 최신 JAR 별도 실행에서 통과했다. 전체 원본 Opus 시험 12건을 포함한 OpusVectorTest 28건은 전부 통과했다. sourcecheck 위반 0건.
미해결 사항: 브라우저 무실패 전체 회귀 확인이 남았다. AudioDecodeServiceTest.testRandomCancellationKeepsTheBooks는 다른 전체 실행과 단독 실행에서 64개 디코딩 요청 한도 오류가 재현됐다. JRE 6 실제 출력 믹서가 있는 세션에서 청취가 필요하다. HTML·CSS·DOM의 남은 범위와 건너뜀 근거는 progress/p22.md 4~5절에 기록했다.
다음 작업 번호: 재개 시 P18-08·P18-11·P22-07·P22-10·P25-07의 실환경 확인과 P22-16-c·P22-16의 전체 회귀 및 규격 대조.
-----------------------------------------------------------------------------------------------
=== P22-16-d 확정과 정리의 스케줄러 경합 (2026-11-26) ===
현재 작업 번호: P22-16-d 완료.
완료한 내용: 페이지 확정 직후 clean/dispose가 교체한 스냅샷은 늦은 활성화를 거부한다. 실행 환경이 활성화되지 않은 문서에서는 메타 갱신·하위 프레임을 시작하지 않는다.
변경 파일: DocumentScheduler.java, PageRuntime.java, HtmlPageDocument.java, DocumentSchedulerTest.java, AGENTS.md, 이 문서.
검증 결과: 전체 실행 로그에서 확정 직후 스케줄러 예외를 확인했다. 이전 스냅샷을 실제로 교체한 뒤 활성화와 콜백 전달을 거부하는 회귀, 페이지·프레임 수명과 호스트 메시지 등 JRE 6u45 집중 시험 54건이 예외·실패 없이 통과했다.
미해결 사항: 이 수정까지 포함한 Maven 전체 검증과 문서 인계가 남았다. 실제 스피커 청취는 Java Sound 출력이 있는 환경이 필요하다.
다음 작업 번호: P22-16-c 전체 검증, P22-15.
-----------------------------------------------------------------------------------------------
=== P22-16-c 0초 갱신 및 async 회귀의 타이밍 수정 (2026-11-26) ===
현재 작업 번호: P22-16-c 집중 검증 완료.
완료한 내용: JRE 6 Swing Timer는 이전 콜백의 알림 정리를 실행하기 전 같은 타이머가 0ms로 다시 예약되면 새 알림도 지울 수 있다. 이 문서 타이머에서 알림 병합을 끈다. 병렬 스크립트 시험은 URL이 먼저 확정되는 정상 경로를 반영해 페이지 load 뒤 실행 결과를 읽는다.
변경 파일: HtmlPageDocument.java, MetaRefreshIntegrationTest.java, ParallelScriptLoadingTest.java, AGENTS.md, 이 문서.
검증 결과: 별도 checkout의 회귀에서 시간 의존 실패 두 건을 확인했고, JDK 6u45 javap로 Timer의 알림 처리 순서를 대조했다. 기존 갱신과 프레임·취소 및 0초 갱신 24회 반복, 페이지 확정·load 경계를 포함해 JRE 6 집중 회귀 18건 통과. sourcecheck·diff 검사 위반 0건.
미해결 사항: 검증 중인 이전 checkout은 두 실패가 확인돼 중단했고 최신 커밋 기준으로 전체 Maven 검증을 다시 실행한다.
다음 작업 번호: P22-16-c 전체 검증, P22-15.
-----------------------------------------------------------------------------------------------
=== P22-16-b2 innerText의 렌더링 텍스트 (2026-11-26) ===
현재 작업 번호: P22-16-b 완료. 최종 적합성 항목 P22-16은 미완료.
완료한 내용: 현재 배치를 반영해 CSS 공백·문자 변환·가시성, 블록·단락·br·표, 소프트 하이픈과 기본 select 옵션을 읽는다. 분리되었거나 상자가 없는 요소에는 DOM 텍스트를 반환한다.
변경 파일: RenderedText.java, PagePresentation.java, PageRuntime.java, HostEnvironment.java, ElementExtras.java, PageRuntimeIntegrationTest.java, AGENTS.md, FEATURE_MATRIX.md, progress/p22.md, 이 문서.
검증 결과: JDK 6u45로 컴파일하여 실제 SwingWebPanel 파싱 중·스타일 변경 직후 조회와 선택·편집·기하 회귀를 실행했다. 64건 통과, 실패 0, 시스템 클립보드 1건은 헤드리스 환경에서 건너뜀. WHATWG HTML §3.2.7의 2026-11-26 응답을 참조했다.
미해결 사항: DOM-05의 특수 서식 사례, P22-16의 HTML/CSS 부분 구현, 실장치 확인. 앞선 결과와 최신 산출물의 전체 검증을 최종 인계에 기록한다.
다음 작업 번호: P22-15.
-----------------------------------------------------------------------------------------------
=== P22-16-b1 innerText 쓰기 (2026-11-26) ===
현재 작업 번호: P22-16-b1 완료.
완료한 내용: innerText에 null을 쓰면 기존 자식을 비우고 CRLF·CR·LF는 각각 HTML br 하나로 바꾼다. 그 사이의 문자열은 텍스트 노드가 되고 기존 자식은 문서 조각으로 한 번에 교체된다.
변경 파일: ElementExtras.java, ElementExtrasTest.java, AGENTS.md, FEATURE_MATRIX.md, 이 문서.
검증 결과: 실제 JDK 6u45 javac 및 JRE 6u45에서 ElementExtrasTest, PageScriptsTest, NodeApiTest 34건 통과. 마크업 모양의 텍스트, 줄바꿈 순서·네임스페이스, null·undefined, MutationObserver 단일 기록을 확인했다. 기준은 WHATWG HTML §3.2.7의 2026-11-26 응답이다.
미해결 사항: DOM-05 읽기의 렌더링 텍스트 수집은 후속 항목이다.
다음 작업 번호: P22-16-b2.
-----------------------------------------------------------------------------------------------
=== P22-14 재집계 및 P22-16-a 최종 조건 대조 (2026-11-26) ===
현재 작업 번호: P22-16-a 완료. P22-07·P22-10 검증 계층 기록.
완료한 내용: 상단 요구사항 대응과 실제 구현·시험을 비교했다. 스크립트 비활성 상태의 meta refresh, 문서 이탈 이벤트, 마우스 드래그·포인터, EventSource와 요소 기하의 낡은 판정을 정정했다. 현재 Maven 산출물의 OS·Swing 확인과 오디오 장치 제약을 기록했다.
변경 파일: AGENTS.md, FEATURE_MATRIX.md, progress/{p22.md,media-opus.md}, 이 문서.
검증 결과: 전체 회귀에서 MetaRefreshIntegrationTest, LegacyWebApiIntegrationTest, PageLifecycleIntegrationTest, ProtocolMatrixIntegrationTest 및 StorageComponentIntegrationTest 통과. opus-codec.org 원본 두 아카이브를 지정한 JRE 6u45 OpusVectorTest 28건 통과(원본 12건 포함, 실패·건너뜀 0). JRE 6·7·8의 JavaSoundDeviceTest에서 형식 실패 경로 통과, 장치 사례 각 2건 건너뜀. 전체 sourcecheck는 3,334개 파일 위반 0.
미해결 사항: JRE 6에 실제 출력 믹서와 청취 환경이 필요하다. P22-16은 p22.md 4절의 부분 구현과 선행 항목을 완료해야 한다. 테스트 정리 후 전체 Maven 검증을 다시 실행 중이다.
다음 작업 번호: P22-15 최신 검증 인계, P22-16-b DOM-05.
-----------------------------------------------------------------------------------------------
=== P28-07·P28-09 성능 및 문서 완료 (2026-11-26) ===
현재 작업 번호: P28 완료.
완료한 내용: NetStorm 네 조합이 시작·메뉴 시간과 안정 구간 rAF 목표를 만족했다. 관련 웹 API, ES 변환, 사용자 문서와 실행 보고서를 갱신했다.
변경 파일: AGENTS.md와 이 문서. 앞선 커밋에 FEATURE_MATRIX, README 두 종, progress/netstorm.md와 계측 도구를 갱신했다.
검증 결과: JRE 6u45 엔진 전체 892건 통과. 안전 정수 변환 23건, 페이지별 제한과 취소 30건, Number(BigInt) 24건, 클래스패스 스트리밍 31건 통과. 실제 샘플에서 제한·콘솔·메뉴를 두 JRE와 두 진입점으로 검증했다.
미해결 사항: 첫 Maven 전체 브라우저 실행의 Web Audio 5건은 시험 수정 후 42건 집중 회귀에서 통과했다. Maven 전수 재실행과 오디오 실환경 확인은 P22 기록에서 이어간다.
다음 작업 번호: P22 실환경·최종 대조.
-----------------------------------------------------------------------------------------------
=== P28-07·P25-07 오디오 회귀 실행 간 상태 격리 (2026-11-26) ===
현재 작업 번호: P28-07 전체 회귀에서 드러난 시험 환경 수정.
완료한 내용: MediaElementsTest가 사례마다 페이지를 폐기하고 오디오 수명 시험은 자신이 만든 오프라인 스레드의 종료를 확인한다. 플레이어 스레드 검사는 일치하는 전체 이름으로 한정하고 콘솔 시험은 렌더링 프라미스의 완료를 기다린다.
변경 파일: MediaElementsTest.java, WebAudioPage.java, WebAudioComponentTest.java, WebAudioLifecycleTest.java, WebAudioOutputComponentTest.java, 이 문서.
검증 결과: 첫 Maven 회귀의 Web Audio 5건 실패 뒤 해당 세 스위트 단독 실행은 18건 통과했다. JRE 6 스레드 덤프에서 기존 미디어 플레이어 스레드와 이름 접두어를 공유하는 AudioWorklet 스레드를 확인했다. 수정한 시험을 JDK 6u45로 컴파일해 MediaElements와 세 Web Audio 스위트 42건을 순서대로 실행했고 모두 통과했다. sourcecheck·diff 검사는 위반 0건이다.
미해결 사항: 수정한 시험을 전체 Maven 검증에서 다시 실행한다. 스피커 청취는 실제 출력 장치가 연결된 환경이 필요하다.
다음 작업 번호: P28-07-b, P28-07, P28-09.
-----------------------------------------------------------------------------------------------
=== P28-08 NetStorm Swing 실행 확인 (2026-11-26) ===
현재 작업 번호: P28-08 완료.
완료한 내용: 사용자 샘플의 번들·ES 모듈을 JRE 6u45와 7u80으로 열었다. 실제 Swing 창과 Robot으로 시작 및 환영 버튼을 검증하는 계측 옵션을 추가했다.
변경 파일: AGENTS.md, FEATURE_MATRIX.md, progress/netstorm.md, tools/netstormrun/{AGENTS.md,README.md,probe.js,src/netstormrun/NetstormRun.java}, 이 문서.
검증 결과: 네 조합 모두 시작 대기 20.4~25.4초, 메인 메뉴 34.9~41.4초, 메뉴 안정 구간 초당 약 32~34회 rAF, 콘솔 오류 0건. 실제 창의 JRE 6 번들과 JRE 7 모듈에서 Welcome2 도달. JRE 7 게임이 버튼 효과음과 메뉴 음악 재생을 시작했다. 샘플 파일은 변경되지 않았다.
미해결 사항: 현재 Windows 세션에서 JRE 6·7·8의 Java Sound 믹서 수가 0이며 스피커 청취는 별도 실환경 검증이 필요하다. P28-07의 전체 회귀는 Maven에서 실행 중이다.
다음 작업 번호: P28-07-b, P28-07, P28-09.
-----------------------------------------------------------------------------------------------
=== README 언어별 문서 갱신 (2026-11-26) ===
현재 작업 번호: 사용자 요청 README 갱신 완료.
완료한 내용: README.ko.md의 소개 두 단락을 보존하고 Maven 0.1.2, file:/blob:, Fetch·클립보드, 스크립트 시간 정책과 지원 예외를 갱신했다. README.md는 영어로 작성했다.
변경 파일: README.md, README.ko.md, 이 문서.
검증 결과: 원본 소개 구간과 갱신 파일의 머리를 바이트 단위로 비교했다. 두 UTF-8 파일의 내부 링크 대상, 코드 블록 구분, POM 버전 및 영어 본문을 확인했다.
미해결 사항: README가 연결한 NetStorm 문서에 남은 JVM 조합과 실제 입력·오디오 검증을 추가한다.
다음 작업 번호: P28-07-b 및 P28-08 최종 비교.
-----------------------------------------------------------------------------------------------
=== P28-08-b 클래스패스 Fetch의 큰 자산 스트림 (2026-11-26) ===
현재 작업 번호: P28-08-b 완료.
완료한 내용: 클래스패스 Fetch 응답은 전체 사본을 만들기 전에 리더에 청크를 주고 자산별 32 MiB로 제한한다. HTTP와 일괄 응답 소비의 16 MiB 한도, 무결성 검사, Java의 다운로드 경로를 유지한다.
변경 파일: ClasspathLoader.java, ResponseHandler.java, PageWebRequests.java, FetchApi.java, ClasspathFetchStreamTest.java, AGENTS.md, FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45에서 17 MiB를 넘는 생성 자료의 청크·정확한 바이트 수·일괄 소비 RangeError·취소와 인접 회귀 31건이 통과했다. JRE 6 번들과 JRE 7 모듈이 음악 17,988,172바이트를 포함해 총 26,571,744바이트를 읽었고, 메인 메뉴 5초 및 music=playing을 콘솔 오류 없이 확인했다.
미해결 사항: 나머지 JVM·진입점 조합, 실제 창의 입력과 장치 출력, 병목 수치를 이어서 확인한다.
다음 작업 번호: P28-07-b 및 P28-08 최종 비교.
-----------------------------------------------------------------------------------------------
=== P28-08-a Number의 명시적 BigInt 변환 (2026-11-26) ===
현재 작업 번호: P28-08-a 완료.
완료한 내용: ECMA-262 제17판 21.1.1.1절에 맞춰 Number 함수와 생성자가 ToNumeric의 BigInt 값을 IEEE 754 Number로 반올림한다. 다른 암시적 ToNumber의 BigInt 거부는 유지한다.
변경 파일: NumberLib.java, NumberGlobalTest.java, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 숫자 회귀 24건 통과. 인수 없는 변환, BigInt 원시값·객체 기본값·래퍼·짝수 반올림 경계·Infinity·단항 + 거부 검증. JRE 6 번들은 선택한 작업 시간 한도에서 기존 TypeError 없이 자산 초기화·클릭 대기·시작 그림을 지나 약 37.6초에 메인 메뉴를 보고했다.
미해결 사항: 클래스패스의 17,988,172바이트 메뉴 음악은 16 MiB 응답 한도로 실패하여 전체 게임 시험은 미완료다.
다음 작업 번호: P28-08-b.
-----------------------------------------------------------------------------------------------
=== P28-07-b2 최상위 페이지의 작업 시간 정책 (2026-11-26) ===
현재 작업 번호: P28-07-b2 완료.
완료한 내용: Swing 호스트가 관리하는 최상위 URL에 작업별 시간 한도를 제공한다. 하위 프레임과 0 이하 반환값은 10초 기본값이다. 단계 제한과 Java 탐색·폐기 취소를 유지한다.
변경 파일: SwingWebPanel.java, PageView.java, PageRuntime.java, HostEnvironment.java, ScriptTaskPolicyIntegrationTest.java, tools/netstormrun, AGENTS.md, API_CONTRACT.md, 이 문서.
검증 결과: JDK 6u45에서 리디렉션 최종 URL, 기본값, 프레임, 시간·단계·취소를 포함한 30건이 통과했다. P28-06-e 기준 mvn -B -o verify는 엔진 891건과 브라우저 3,789건 통과, 14건 건너뜀, 패키지 예제까지 성공했다. NetStorm JRE 6 번들은 선택한 60초 한도에서 8,583,572바이트 적재 후 다음 초기화 단계까지 진행했다.
미해결 사항: Number(BigInt)가 잘못 거부되고 17,988,172바이트 메뉴 음악이 클래스패스 버퍼 한도를 넘긴다. 구동 후 성능 목표와 비교를 이어서 검증한다. 전체 파일 검증의 건너뜀은 선택 Opus 벡터 12건과 실제 Java Sound 믹서 2건이다.
다음 작업 번호: P28-08-a, P28-08-b 뒤 P28-07-b 비교 측정.
-----------------------------------------------------------------------------------------------
=== P28-07-b1 안전 정수의 십진 변환 비용 감소 (2026-11-26) ===
현재 작업 번호: P28-07-b 진행 중.
완료한 내용: ECMAScript 안전 정수의 십진 표기에 다중 정밀도 연산 대신 정수 표기 경로를 사용한다. 큰 수·유한 소수·특수 수의 기존 경로와 실행 한도를 유지한다.
변경 파일: NumberConversion.java, NumberConversionTest.java, 이 문서.
검증 결과: JDK 6u45 NumberConversionTest 및 NumberGlobalTest 23건 통과. 안전 정수 양·음 경계, 부호 있는 int 범위를 넘는 인덱스, 기존 왕복 및 포맷 검증을 수행했다.
미해결 사항: 변경 클래스의 실제 NetStorm 시작 계측에서 자산 이후 초기화는 여전히 기본 10초를 넘긴다. 장시간이 필요한 호스트 제공 페이지의 한도를 독립 설정해 진행 시간을 확인한다.
다음 작업 번호: P28-07-b2.
-----------------------------------------------------------------------------------------------
=== P28-07-a NetStorm 기본 실행 계측 (2026-11-26) ===
현재 작업 번호: P28-07-a 완료.
완료한 내용: 파서 도구에 단일 번들 파싱 계측을 추가하고, 외부 HTML의 메모리 응답에만 계측용 스크립트를 붙여 Swing의 실제 자산·상태·콘솔·rAF를 수집한다.
변경 파일: tools/netstormparse, tools/netstormrun, AGENTS.md, ARCHITECTURE.md, docs/progress/netstorm.md, 이 문서.
검증 결과: JDK 6u45로 두 도구 컴파일, JRE 6u45·7u80 기본 최대 힙 3,321,888,768바이트로 번들 3,283,377 UTF-16 단위 파싱 및 실제 로딩 측정. 양쪽에서 8,583,572바이트를 읽은 다음 10초 스크립트 시간 중단을 관측했다. JRE 7 ES 모듈은 약 26.5초에 첫 로딩 표본을 보냈다. 외부 webpj/www에 변경 없음. sourcecheck 위반 0.
미해결 사항: 실제 초기화의 정수 프로퍼티 키 변환 비용을 줄이고 기본 시간 한도에서 다시 계측한다. JRE 6/7 모두 실제 오디오 장치와 메인 메뉴는 아직 판정 전이다.
다음 작업 번호: P28-07-b.
-----------------------------------------------------------------------------------------------
=== P28-06-e 로컬 파일 URL과 웹 요청 경계 (2026-11-26) ===
현재 작업 번호: P28-06 완료.
완료한 내용: Java 호스트와 로컬 파일 문서에서 file: URL을 지원한다. 로컬 GET·HEAD, 한글·공백 경로, Windows 드라이브와 상대 주소를 처리하며 파일 본문을 직접 스트리밍할 수 있다. 원격·불투명 문맥, 원격 호스트·UNC 경로와 HTTP 리디렉션의 로컬 파일 접근을 거부했다.
변경 파일: FileResourceLoader.java, UrlUtil.java, SchemePolicy.java, ResourceFetcher.java, Origin.java, HttpFetcher.java, BrowserSession의 로더·프레임·이동 정책·웹 요청 계층, LocalFileIntegrationTest.java, 네트워크와 공개 계약 회귀 시험, AGENTS.md, API_CONTRACT.md, ARCHITECTURE.md, FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45의 LocalFileIntegrationTest, 네트워크·다운로드·미디어·스토리지 회귀에서 126건과 ScriptNavigationTest 6건 통과. sourcecheck 위반 0. 직전 전체 회귀는 엔진 891건 통과, 브라우저 3,784건 통과, 14건 건너뜀, 과거 blob: 차단을 전제로 한 두 시험 실패. 현재 커밋에서 그 전제를 교정했고 두 시험이 포함된 집중 검증은 모두 통과했다.
미해결 사항: 현재 기준 전체 Maven 검증을 다시 실행한다. 실제 NetStorm 제시 자료의 번들이 JDK 6 Swing 로딩 화면에 그려지는 것은 확인했고 다음 단계에서 시간을 측정하고 메뉴 경로를 검증한다.
다음 작업 번호: P28-07.
-----------------------------------------------------------------------------------------------
=== P28-06-d2-c 객체 URL 다운로드 (2026-11-26) ===
현재 작업 번호: P28-06-d2 완료.
완료한 내용: 분리된 앵커의 click()과 실제 링크 활성화, Java의 바이너리 객체 이동을 기존 Swing 다운로드에 연결했다. 객체를 전송 전에 확보하고 문서 이동을 시작하지 않는다. 샌드박스는 이 링크 다운로드에 allow-downloads를 요구한다.
변경 파일: BrowserSession.java, NavigationRequest.java, NetworkPageLoader.java, PageInput.java, PageRuntime.java, SandboxFlags.java, DownloadRequest.java, DownloadTask.java, ElementExtras.java, HostEnvironment.java, DownloadIntegrationTest.java, ClasspathAndDispatchTest.java, AGENTS.md, API_CONTRACT.md, ARCHITECTURE.md, FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45 실제 Swing 요청 계층의 DownloadIntegrationTest, LinkDownloadIntegrationTest, BlobUrlIntegrationTest, FrameSandboxTest, BlobUrlStoreTest에서 26건 통과, ClasspathAndDispatchTest와 MediaFallbackIntegrationTest에서 10건 통과. 실패·건너뜀 및 sourcecheck 위반 0. 테스트 팝업에서 전송 시작을 보류하고 원래 페이지가 URL 해제와 조회 실패를 확인한 뒤 PNG를 저장했다. 크기·색상·길이, 바이너리 원본 바이트, 취소된 링크, 페이지 실행과 이력을 확인했다.
미해결 사항: 기본 Swing 팝업을 포함한 실제 게임 흐름은 P28-08/P22-10에서 확인한다. 등록하지 않은 객체 URL은 기존 차단 스킴과 달리 조회 실패로 판정한다.
다음 작업 번호: P28-06-e.
-----------------------------------------------------------------------------------------------
=== P28-06-d2-b 객체 URL 문서와 프레임 이동 (2026-11-26) ===
현재 작업 번호: P28-06-d2-b 완료.
완료한 내용: 이동을 시작할 때 객체 URL을 확보한다. 최상위 문서·프레임에서 생성자 오리진을 상속하고 샌드박스는 새 불투명 오리진을 받는다. 생성한 미디어 문서는 처음 확보한 이미지·오디오 소스를 사용한다.
변경 파일: BrowserSession.java, FrameContext.java, FrameNavigator.java, NavigationPolicy.java, NavigationRequest.java, NetworkPageLoader.java, PageRequestContext.java, PageResources.java, PageRuntime.java, ParsingPageLoader.java, FrameApi.java, BlobUrlStore.java, BlobUrlIntegrationTest.java, AGENTS.md, 이 문서.
검증 결과: JDK 6u45로 변경 소스를 컴파일했다. TestRunner의 BlobUrlIntegrationTest, BlobUrlStoreTest, FrameNavigationTest, FrameWindowTest, FrameSandboxTest, TopWindowNavigationTest에서 43건 통과, 실패·건너뜀 0. Java setPage, 링크 클릭, SVG 픽셀, 해제된 URL, 불투명 오리진 상속과 교차 오리진 프레임 차단을 확인했다. sourcecheck 0 위반.
미해결 사항: 다운로드 요청에 확보한 객체를 넘기고 저장 중 페이지가 계속 실행되는지 확인한다.
다음 작업 번호: P28-06-d2-c.
-----------------------------------------------------------------------------------------------
=== P28-06-d2-a 객체 URL 웹 요청과 하위 리소스 (2026-11-26) ===
현재 작업 번호: P28-06-d2-a 완료.
완료한 내용: Fetch·XHR가 시작 때 유효한 blob 바이트를 확보한다. 문서의 객체 URL 범위를 이미지·스타일·오디오·글꼴, 일반·모듈 스크립트와 워커에 전달했다. CSSOM은 로더가 검증한 동일 오리진의 시트를 불투명 URL에서도 읽는다.
변경 파일: BlobUrlStore.java, PageWebRequests.java, PageRuntime.java, PagePresentation.java, PageResources.java, CssomBindings.java, CSSOM의 LoadedStyleSheet·StyleSheet·DocumentStyleSheets·StyleSheetBuilder, WorkerApi.java, WorkerScope.java, BlobUrlIntegrationTest.java, AGENTS.md, 이 문서.
검증 결과: JDK 6u45에서 실제 페이지의 Fetch·XHR·중간 해제·다른 오리진 차단, 불투명 문서의 스크립트·CSSOM·SVG·WAV 메타데이터·워커를 확인했다. 인접 회귀를 합쳐 38건 통과, 실패와 건너뜀 0건. sourcecheck 0 위반.
미해결 사항: 최상위 문서·링크·프레임의 이동과 다운로드. WAV는 메타데이터 로딩을 확인했으며 실제 장치 재생은 P22-10에서 검증한다.
다음 작업 번호: P28-06-d2-b.
-----------------------------------------------------------------------------------------------
=== P28-06-d1 객체 URL의 등록과 리소스 응답 (2026-11-26) ===
현재 작업 번호: P28-06-d1 완료.
완료한 내용: File API 객체 URL을 컴포넌트 내부에 등록하고 오리진·파티션을 적용했다. 문서·워커별 수명과 해제, 조회한 요청의 바이트 보존, 조각·쿼리 구별, 단일 바이트 범위와 취소를 공통 리소스 계층에 추가했다.
변경 파일: BlobUrlStore.java, BlobResourceLoader.java, ResourceFetcher.java, ResourceRequest.java, ResourceResponse.java, Origin.java, SchemePolicy.java, UrlUtil.java, WebApis.java, UrlApi.java, HostEnvironment.java, PageRuntime.java, WorkerWebHost.java, BlobUrlStoreTest.java, WebTypesTest.java, UrlUtilTest.java, AGENTS.md, 이 문서.
검증 결과: JDK 6u45에서 제품 검증 JAR와 변경 클래스를 함께 실행했다. BlobUrlStoreTest 3건, URL.createObjectURL/revokeObjectURL 바인딩 1건, DOM·URL·Fetch·Worker·클립보드 인접 회귀를 합쳐 58건 통과. File API 8.2~8.4절(https://w3c.github.io/FileAPI/, 2026-11-22 응답 판본, 2026-11-26 조회)과 sourcecheck 0 위반.
미해결 사항: 실제 웹 요청·하위 리소스·프레임·최상위 이동과 다운로드의 입구 연결은 P28-06-d2에서 검증한다.
다음 작업 번호: P28-06-d2-a.
-----------------------------------------------------------------------------------------------
=== P28-06-c 비동기 일반 텍스트 클립보드 (2026-11-26) ===
현재 작업 번호: P28-06-c 완료.
완료한 내용: Secure Window의 navigator.clipboard를 P11-08 호스트 클립보드에 연결했다. 실제 클릭·키 입력에서 쓰기, Ctrl+V·Shift+Insert에서 읽기를 허용한다. 활성화는 입력 작업과 마이크로태스크 동안 유지한다. 호스트 제공 클래스패스도 보안 Window 문맥에 포함하며 네트워크의 교차 오리진 격리 판정은 기존 함수를 사용한다.
변경 파일: ClipboardApi.java, SwingWebPanel.java, BrowserSession.java, HtmlPageDocument.java, PageRuntime.java, PageInput.java, PageKeyboard.java, HostEnvironment.java, PageScripts.java, WindowGlobals.java, ClipboardApiIntegrationTest.java, 시험 리소스 webapi/clipboard.html, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45에서 제품 검증 JAR로 실제 Swing 입력과 대체 클립보드의 4건 및 인접 회귀 29건 통과. 비보안 문맥, 교차 오리진 프레임, 합성 입력, 타이머, 비어 있거나 사용할 수 없는 클립보드를 확인했다. Clipboard API 7.3·9절(https://w3c.github.io/clipboard-apis/, 2026-06-24 응답 판본, 2026-11-26 조회) 및 sourcecheck 0 위반.
미해결 사항: live OS 클립보드 수동 검증은 P22-10에서 다룬다. blob: 및 file: 지원이 남았다.
다음 작업 번호: P28-06-d1.
-----------------------------------------------------------------------------------------------
=== P28-06-a 이벤트 등록 후 페이지 수명 주기 회귀 수정 (2026-11-26) ===
현재 작업 번호: P28-06-a 후속 보완 완료.
완료한 내용: 중단 신호 옵션을 추가한 등록 경로가 Document와 Window의 언로드 리스너 표시를 건너뛰던 문제를 공통 등록 훅으로 수정했다. 중단 신호가 없는 호출의 기존 등록 경로도 유지했다.
변경 파일: EventTarget.java, Document.java, DomInterfaces.java, Window.java, PageLifecycleTest.java, 이 문서.
검증 결과: JDK 6u45 합성 검증 JAR에서 DOM·페이지 수명·클립보드·정적 상태 회귀 51건 통과. 전체 회귀에서 실패한 언로드 시험 3건과 MetaRefresh를 포함해 확인했다. sourcecheck 0 위반.
미해결 사항: MetaRefresh의 간헐 실패는 단독 실행에서 재현되지 않았다. 전체 검증으로 재확인한다.
다음 작업 번호: P28-06-c.
-----------------------------------------------------------------------------------------------
=== P28-06-b2-b HTTP 응답의 헤더와 진행 중 청크 (2026-11-26) ===
현재 작업 번호: P28-06-b2-b 및 P28-06-b2 완료.
완료한 내용: 필터링한 HTTP 응답 헤더와 청크를 본문이 도착하는 중에 페이지로 넘긴다. 기존 HTTP 캐시·16 MiB 제한과 무결성 검사를 유지한다. 읽기 취소·신호 중단·전송 오류와 복제된 본문의 독립적인 바이트를 연결했다.
변경 파일: PageWebRequests.java, WebRequestSource.java, BodyApi.java, BodyStreamReader.java, BodyStreamTee.java, FetchApi.java, ReadableStreams.java, HttpCache.java, HttpFetcher.java, ResponseHandler.java, WebRequestApiTest.java, FetchTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, docs/progress/webapi.md, 이 문서.
검증 결과: JDK 6u45에서 분리 컴파일 후 Fetch·스트림·캐시·HTTP·EventSource·정적 상태 회귀 79건 통과, 실패와 건너뜀 0건. 송신 서버가 대기 중일 때 헤더와 첫 청크가 각각 도착했고, 취소와 신호 중단도 서버가 본문을 끝내기 전에 전달됐다. 첫 실행의 JRE 연결이 취소 시 읽기 잠금을 기다려 기존 스트리밍 소켓 경로를 사용하도록 수정했다. sourcecheck 0 위반.
미해결 사항: 클립보드, blob: 및 file: 주소에서의 후속 검증. BYOB·파이프·변환·스트림 전송은 기능 표의 제약 참조.
다음 작업 번호: P28-06-c.
-----------------------------------------------------------------------------------------------
=== P28-06-b2-a 버퍼 응답의 본문 스트림 (2026-11-26) ===
현재 작업 번호: P28-06-b2-a 완료.
완료한 내용: 생성자·클래스패스·일괄 수신 응답의 본문에 ReadableStream을 연결했다. 기존 일괄 소비와 읽기·취소가 bodyUsed를 공유하며, 잠금 중에는 복제와 일괄 읽기를 거부한다. 복제된 응답에서 한쪽 청크를 변경해도 다른 쪽에 영향을 주지 않는다.
변경 파일: BodyApi.java, FetchApi.java, ReadableStreams.java, WebApis.java, FetchTest.java, WebRequestApiTest.java, 시험 리소스 webapi/page.html, AGENTS.md, 이 문서.
검증 결과: JDK 6u45에서 변경 클래스와 제품 JAR를 함께 분리 컴파일. FetchTest, ReadableStreamTest, WebRequestApiTest 31건 통과. 실제 classpath 페이지에서 Array.fromAsync로 받은 바이트와 반복 이후 잠금 해제를 확인했다. sourcecheck 0 위반.
미해결 사항: HTTP 응답 헤더·청크를 수신하는 중에 전달하는 P28-06-b2-b.
다음 작업 번호: P28-06-b2-b.
-----------------------------------------------------------------------------------------------
=== P28-06-b1 기본 읽기 스트림과 비동기 반복 (2026-11-26) ===
현재 작업 번호: P28-06-b1 완료.
완료한 내용: ReadableStream의 기본 소스와 기본 리더, 청크·오류·닫기 큐, 잠금과 취소, 순서대로 실행하는 비동기 반복자를 연결했다. 기본 컨트롤러는 start·pull·cancel 및 큐 전략을 사용한다.
변경 파일: ReadableStreamObject.java, ReadableStreams.java, ReadableStreamIterator.java, ScriptReadableSource.java, WebApis.java, ReadableStreamTest.java, AGENTS.md, 이 문서.
검증 결과: JDK 6u45 변경 클래스와 제품 JAR 분리 컴파일. ReadableStreamTest 4건 및 Fetch·Worker·DOM·정적 상태 회귀 31건 통과. Streams Standard 4.2~4.4절(https://streams.spec.whatwg.org/, 2026-10-25 응답 판본, 2026-11-26 조회)과 기본 읽기·취소·반복 동작을 대조했다. sourcecheck 0 위반.
미해결 사항: Fetch 본문과 네트워크 청크 연결은 P28-06-b2에서 진행한다. byte stream 전용 BYOB 리더, 파이프·변환·스트림 전송은 이 구현에 없다.
다음 작업 번호: P28-06-b2-a.
-----------------------------------------------------------------------------------------------
=== P28-06-a 중단 신호를 사용한 이벤트 리스너 (2026-11-26) ===
현재 작업 번호: P28-06-a 완료.
완료한 내용: 공통 DOM 리스너 등록에서 signal을 검증하고, 중단 이벤트 전에 정확한 등록을 제거하도록 연결했다. 수동 제거, once 및 페이지 정리에서 신호 연결도 제거한다.
변경 파일: EventTarget.java, DomInterfaces.java, AbortSignal.java, AbortListenerIntegrationTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45에서 변경 클래스를 제품 JAR와 함께 분리 컴파일했다. 실제 컴포넌트 AbortListenerIntegrationTest 2건과 DOM·Worker·Fetch·정적 상태 회귀를 합쳐 66건 통과, 실패·건너뜀 0건. DOM Standard 2.7절(https://dom.spec.whatwg.org/#interface-eventtarget, 2026-11-25 응답 판본, 2026-11-26 조회)과 등록·제거 순서를 대조했다. sourcecheck 0 위반.
미해결 사항: 응답 스트림, 클립보드, blob: 및 file: 지원.
다음 작업 번호: P28-06-b1.
-----------------------------------------------------------------------------------------------
=== P28-06 웹 API와 로컬 주소 범위 정리 (2026-11-26) ===
현재 작업 번호: P28-06 진행 중.
완료한 내용: 리스너 중단, 스트림·Fetch 연동, 클립보드, 객체 URL과 로컬 파일 지원을 구현·검증 단위로 나눴다. P01-12 하단 계획과 사용자가 갱신한 상단 지원 스키마를 맞췄다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: JRE 25에서 Java 6 호환 tools/webfetch로 DOM Standard(2026-11-25, ETag 6b0689cc-296ca1), Streams Standard(2026-10-25, ETag 6ade0b79-1d120d), Clipboard API(2026-06-24, ETag 6a3b9b08-84097), File API(2026-11-22, ETag 6b0332fa-7d0cc)를 2026-11-26에 조회해 모두 HTTP 200을 확인했다. 날짜는 응답의 Last-Modified 기준이다. sourcecheck 0 위반.
미해결 사항: P28-06-a~e의 구현과 실제 페이지 검증.
다음 작업 번호: P28-06-a.
-----------------------------------------------------------------------------------------------
=== P27 완료 및 P28 인계 (2026-11-26) ===
현재 작업 번호: P27-06 및 P27 완료.
완료한 내용: 로컬 HTTP와 클래스패스 페이지에서 Java 호스트와 스크립트의 메시지 왕복, 파서 대기 중 응답, 오리진과 수명, EDT 통지, 큐 상한 및 값 복제를 검증했다. P01-12·P28-06 개발 계획에 사용자 결정에 따른 blob: 지원 범위를 반영했다.
변경 파일: AGENTS.md, 이 문서. P27 구현·시험·사용자 문서의 변경은 P27-01~06 각 작업 기록에 있다.
검증 결과: mvn -B -o verify 성공. JDK 6u45 엔진 891건과 브라우저 3,757건 통과, 실패 0건, 14건 건너뜀. 최신 합본 JAR와 예제 JAR를 사용한 MessageExample --smoke 통과. sourcecheck 3,305개 파일에서 위반 0건.
미해결 사항: 선택 Opus 원본 검증 12건과 Java Sound 믹서 시험 2건은 자료·장치 부재로 건너뛰었다. P28-06~09와 실환경 검증이 남았다.
다음 작업 번호: P28-06.
-----------------------------------------------------------------------------------------------
=== P27-06 클래스패스 예제와 파싱 중 왕복 (2026-11-26) ===
현재 작업 번호: P27-06 진행 중.
완료한 내용: MessageExample과 클래스패스 페이지를 추가했다. 파서의 별도 마이크로태스크 검사점이 작업 종료 훅을 호출하도록 하여 확정 전 준비 알림을 전달한다. 파서 대기 중의 EDT 응답, Worker에 호스트 창이 없는 동작, API·사용자 문서를 확인했다.
변경 파일: PageScripts.java, WebMessageEvent.java, HostInboundMessageTest.java, HostOutboundMessageTest.java, MessageExample.java, messages.html, README.md, examples/README.md, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, docs/ARCHITECTURE.md, 이 문서.
검증 결과: JDK 6u45에서 변경 클래스를 제품 JAR와 함께 분리 컴파일했다. HostInboundMessageTest·HostOutboundMessageTest·HostMessageQueueTest·HostMessageLifecycleTest 합계 12건 및 클래스패스 MessageExample --smoke 통과. sourcecheck 0 위반. mvn -B -o verify 실행 중.
미해결 사항: 최종 엔진·브라우저 전체 회귀와 최종 배포 JAR의 클래스패스 예제 확인.
다음 작업 번호: P27-06, 이후 P28-06.
-----------------------------------------------------------------------------------------------
=== P27-05 메시지 순서·부하·수명 검증 (2026-11-26) ===
현재 작업 번호: P27-05-a, P27-05-b 및 P27-05 완료.
완료한 내용: EDT 대기 1,000건과 복제 데이터 예상 총량 16 MiB를 함께 제한한다. 초과 수는 콘솔 HOST_ERROR로 통지한다. 발신 작업과 Promise 마이크로태스크 뒤에 EDT에서 통지하며 리스너의 비치명적 오류를 격리한다. 문서·컴포넌트 수명은 약한 참조로 연결한다.
변경 파일: WebMessageDispatcher.java, HostMessageWindow.java, HostMessageReader.java, HostMessageValues.java, StructuredClone.java, MessagingApi.java, HostEnvironment.java, PageRuntime.java, HostMessageQueueTest.java, HostMessageLifecycleTest.java, HostInboundMessageTest.java, AGENTS.md, docs/API_CONTRACT.md, 이 문서.
검증 결과: JDK 6u45 변경 클래스 분리 컴파일과 제품 JAR에서 HostMessageQueueTest 3건, HostMessageLifecycleTest 3건, HostInboundMessageTest 3건, HostOutboundMessageTest 2건 통과. 느린 EDT에서도 발신 완료, count·byte 한도, 두 콜백의 Promise 순서, clean·disable·dispose 및 보관한 이벤트·호스트 창의 수거를 확인했다. sourcecheck 0 위반.
미해결 사항: 클래스패스 예제 및 모드별 통합 회귀와 P27 문서(P27-06).
다음 작업 번호: P27-06.
-----------------------------------------------------------------------------------------------
=== P27-04 페이지에서 Java로 전달 및 문서별 응답 (2026-11-26) ===
현재 작업 번호: P27-04-a, P27-04-b 및 P27-04 완료.
완료한 내용: WebMessageEvent·WebMessageListener를 통지기에 연결해 스크립트 작업의 검사점 이후 EDT에서 Java 복사본과 발신 정보를 통지한다. reply는 원래 문서를 약하게 보관하고 해당 문서와 오리진에만 보낸다. 호스트 창의 오리진·옵션·전송 오류와 프레임 경로를 연결했다.
변경 파일: WebMessageEvent.java, WebMessageListener.java, SwingWebPanel.java, WebMessageDispatcher.java, BrowserSession.java, PageRuntime.java, PageScripts.java, HostInboundMessageTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=HostInboundMessageTest에서 JDK 6u45 3건 통과. EDT 안의 왕복, 오리진·시각·일련번호, options와 ArrayBuffer 분리·오류, 같은/다른 오리진 프레임 및 프레임 교체 뒤 응답 폐기를 확인했다. sourcecheck 0 위반.
미해결 사항: 전달 큐 한도·정리·수거의 집중 검증 및 통합 예제(P27-05~06).
다음 작업 번호: P27-05.
-----------------------------------------------------------------------------------------------
=== P27-03 Java에서 페이지로 메시지 전달 (2026-11-26) ===
현재 작업 번호: P27-03-a, P27-03-b 및 P27-03 완료.
완료한 내용: SwingWebPanel.postMessage가 호출 시의 최상위 실행 환경에 복사값을 묶는다. 파싱 중인 문서는 확정 후 큐를 실행하고, 취소한 문서는 큐를 폐기한다. 허용한 오리진으로 신뢰 MessageEvent를 전달하고 window.opener와 event.source에 문서별 제한 호스트 창을 사용한다.
변경 파일: SwingWebPanel.java, BrowserSession.java, PageRuntime.java, Origin.java, HostEnvironment.java, HostMessageWindow.java, PageScripts.java, MessagingApi.java, FrameApi.java, CrossOriginWindow.java, HostOutboundMessageTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=HostOutboundMessageTest에서 JDK 6u45 실제 컴포넌트 2건 통과. 후속 패키지에서 FrameWindowTest, FrameNavigationTest, TopWindowNavigationTest, WorkerGlobalScopeTest, MessagingApiTest, StaticStateAuditTest 총 38건 통과. sourcecheck 0 위반.
미해결 사항: 호스트 창에서 Java로의 메시지 리스너 연결, 수명·통지 한도와 왕복 예제(P27-04~06).
다음 작업 번호: P27-04.
-----------------------------------------------------------------------------------------------
=== P27-02-b 페이지 메시지의 Java 변환 (2026-11-26) ===
현재 작업 번호: P27-02-b와 P27-02 완료.
완료한 내용: 구조화 복제 기록을 Java 읽기 전용 컬렉션, 날짜와 유효 바이트의 복사본으로 해석한다. 참조 정체성과 삽입 순서를 보존한다. Java 결과 변환과 한도 검사를 마치고 나서 ArrayBuffer를 분리한다.
변경 파일: StructuredClone.java, HostMessageValues.java, HostMessageReader.java, HostCollectionMap.java, HostMessageReaderTest.java, AGENTS.md, docs/API_CONTRACT.md, 이 문서.
검증 결과: JDK 6u45에서 변경 클래스를 제품 JAR와 함께 분리 컴파일해 HostMessageReaderTest 5건, HostMessageValuesTest 3건, StructuredCloneTest 21건, StructuredCloneSharedMemoryTest 3건(합계 32건) 통과. sourcecheck 0 위반.
미해결 사항: Java → 페이지 송신과 페이지 → Java 통지(P27-03~06).
다음 작업 번호: P27-03.
-----------------------------------------------------------------------------------------------
=== P27-02-a Java 송신값의 호출 스레드 복사 (2026-11-26) ===
현재 작업 번호: P27-02-a 완료.
완료한 내용: Java 원시값·문자열·Map·Collection·배열·Date를 렐름에 독립적인 구조화 복제 형식에 보관하고 수신 렐름에 복원한다. 반복 참조는 보존하며 순환, 살아 있는 핸들, 허용하지 않는 값과 메시지 한도를 검사한다.
변경 파일: HostMessageValues.java, HostMessageValuesTest.java, AGENTS.md, docs/API_CONTRACT.md, 이 문서.
검증 결과: JDK 6u45에서 변경 클래스를 제품 JAR 위에 분리 컴파일한 뒤 HostMessageValuesTest 3건 통과. 수신 객체의 프로토타입, 원본 변경 후 재복원, 수치와 바이트, 중첩·크기·형식 오류를 확인했다. sourcecheck 0 위반.
미해결 사항: 페이지 송신값의 Java 변환과 실제 컴포넌트 전송(P27-02-b~06).
다음 작업 번호: P27-02-b.
-----------------------------------------------------------------------------------------------
=== P27-01 Java 호스트 메시지의 공개 계약 (2026-11-26) ===
현재 작업 번호: P27-01 완료.
완료한 내용: 공개 API 시그니처와 고정 호스트 오리진, window.opener와 이벤트 source, 대상 오리진 및 라이프사이클을 5.22절에 확정했다. 사용자 지정 순서를 개발 계획에 반영했다. WHATWG HTML Web messaging과 Window 규칙은 2026-11-26 조회한 Last-Modified 2026-11-25 11:33:24 GMT 판본이다.
변경 파일: AGENTS.md, docs/API_CONTRACT.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: tools/webfetch를 JRE 25로 실행해 web-messaging.html(ETag 6b06c784-2043a) 및 nav-history-apis.html(ETag 6b06c784-c818f) 모두 HTTP 200과 9.1·9.3.2~3·7.2.1~2 절을 확인했다. 계약의 타입·오류·이벤트 예시를 작업 계획과 대조했다. sourcecheck 0 위반.
미해결 사항: 계약의 구현·검증(P27-02~06).
다음 작업 번호: P27-02-a.
-----------------------------------------------------------------------------------------------
=== P29 완료 및 P27 인계 (2026-11-26) ===
현재 작업 번호: P29-10-e3, P29-10-e, P29-10 및 P29 완료.
완료한 내용: ECMA-262 제17판과 이전 판본의 단계별 격차를 보완했다. 내장 표 759개 항목, 호스트·독립 엔진 경계, Unicode 18 및 ECMA-402 없는 지역화와 배포 JAR를 확인했다.
변경 파일: AGENTS.md, 이 문서. 구현·시험·사용자 문서의 변경은 P29-01~10의 각 작업 기록에 있다.
검증 결과: mvn -B -o verify 성공. JDK 6u45 엔진 891건 통과, 브라우저 3,737건 통과·0건 실패·14건 건너뜀. 엔진 분리와 합본/분리 JAR 테스트 포함. 배포 JAR를 이용한 JDK 6 예제 --smoke 7개, Unicode 18 공식 자료 20,171행 및 단독 입력 1,096,958건, sourcecheck 전체 0 위반과 자체 검사 통과.
미해결 사항: 선택 Opus 원본 검증 12건은 원본 자료, Java Sound 장치 2건은 믹서가 없어 건너뛰었다. HTML 모듈 로더의 제약과 명시적 예외는 기능 표에 남긴다. P27, P28 잔여 항목, 오디오 실환경 확인과 P22 마감이 남았다.
다음 작업 번호: P27-01(2026-11-26 사용자 지정 순서).
-----------------------------------------------------------------------------------------------
=== P29-10-e3 배포 JAR의 예제 구동 (2026-11-26) ===
현재 작업 번호: P29-10-e3 진행 중.
완료한 내용: Swing 창 예제의 --smoke가 로드 진행과 콘솔 이벤트 전달을 확인한 뒤 종료한다. 1초 타이머로 종료하던 실행에서는 페이지가 about:blank에 남거나 두 로그를 받기 전에 창이 닫혔다.
변경 파일: examples의 BlankPageExample.java와 ConsoleExample.java, 이 문서.
검증 결과: JDK 6u45로 재컴파일해 생성한 합본 JAR에 대해 BlankPageExample(about:text, 진행률 100)과 ConsoleExample(이벤트 2개) 통과. 같은 JAR에서 StaticPageExample(배치 및 픽셀), EditingExample(클래스패스 원문), DownloadPopupExample(3,145,728바이트) 통과. 엔진 JAR만 사용한 EngineExample 및 script.ScriptEngineExample 통과. Unicode 18 공식 자료의 20,171행 및 단독 입력 1,096,958건도 최종 엔진 JAR로 재확인했다. mvn -B -o verify의 최종 엔진 시험 891건 통과, 브라우저 회귀 진행 중. sourcecheck 전체 0 위반, 도구 자체 검사 통과.
미해결 사항: 브라우저 전체 회귀 및 예제 Maven 모듈 결과 확인.
다음 작업 번호: P29-10-e3, 이후 P27-01.
-----------------------------------------------------------------------------------------------
=== P29-10-e3 전체 회귀의 시험 전제와 JSR 223 메타데이터 (2026-11-26) ===
현재 작업 번호: P29-10-e3 진행 중.
완료한 내용: 공유 메모리의 IDL·AudioWorklet 시험에 격리된 호스트 조건을 부여하고 Worker 진입 모듈에 같은 오리진 시작점을 지정한다. 오류 페이지 및 정적 상태 점검을 갱신하고, 미디어 테스트는 실제 출력 생성 및 렌더링 시계 진행을 확인한다. JSR 223 언어 판본 표기를 17로 갱신했다.
변경 파일: StaticStateAuditTest.java, ErrorPageBuilderTest.java, HttpFetcherTest.java, MediaElementsTest.java, CanvasPixelsTest.java, WebFixture.java, WebTypesTest.java, WebAudioPage.java, DecodeAudioDataTest.java, WebAudioInterfaceTest.java, AudioWorkletModulesTest.java, AudioWorkletRealtimeTest.java, JsEngine.java, JsScriptEngineFactory.java, ScriptEngineDiscoveryTest.java, README.md, docs/ARCHITECTURE.md, docs/FEATURE_MATRIX.md, docs/progress/es2026.md, 이 문서.
검증 결과: 최초 mvn -B -o verify에서 JDK 6u45 엔진 890건 통과, 브라우저 3,726건 통과·11건 실패·14건 건너뜀. 위 수정 시험을 분리 컴파일해 브라우저 89건 통과(부하에 따른 작업량 측정 1건 건너뜀), HttpFetcherTest 20건 통과, ScriptEngineDiscoveryTest 4건 통과. 11건의 실패 사례를 모두 재확인했다. sourcecheck 변경 파일 검사 0 위반.
미해결 사항: 최종 트리로 mvn -B -o verify 재실행 및 생성한 JAR의 예제 smoke. 첫 전체 실행에서 선택 Opus 원본 자료 12건과 Java Sound 믹서가 필요한 2건을 건너뛰었다.
다음 작업 번호: P29-10-e3, 이후 P27-01.
-----------------------------------------------------------------------------------------------
=== P29-10-e2 정규식 일반 범주 접기의 제17판 대조 (2026-11-26) ===
현재 작업 번호: P29-10-e2 완료.
완료한 내용: 제17판 §22.2.2.9에 따라 /iv에서 명시형 gc=Lu를 접고, 축약형 Lu는 접은 입력을 원시 범주와 비교한다. 동치 집합 표현을 유지해 중첩 클래스의 여집합·교집합·차집합에 적용한다.
변경 파일: UnicodeProperties.java, CaseFold.java, RegExpParser.java, Es2026RegExpUnicodeSetsTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45에서 변경 클래스 분리 컴파일 후 Es2026RegExpUnicodeSetsTest 11건, Es2022RegExpTest 12건, RegExpTest 필터 43건 통과. sourcecheck 0 위반.
미해결 사항: 엔진·브라우저 전체 회귀와 배포물 및 문서(P29-10-e3).
다음 작업 번호: P29-10-e3.
-----------------------------------------------------------------------------------------------
=== P29-10-e1 부속서 B 반복문의 제17판 대조 (2026-11-26) ===
현재 작업 번호: P29-10-e1 완료.
완료한 내용: ECMA-262 제17판 §14.7.5.7에 따라 비엄격 for-in/of/await의 호출 좌변을 평가한 뒤 정상·갑작스러운 완료 모두 ReferenceError로 끝낸다. 이 분기는 이터레이터의 return을 호출하지 않는다. async value 접근 오류도 좌변 처리 전에 전파된다.
변경 파일: Statements.java, AnnexB17ConformanceTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45에서 두 변경 Java 파일을 분리 컴파일하고 AnnexB17ConformanceTest 15건, ModernAsyncIteratorTest 12건, GeneratorTest 7건 통과. 일반 좌변의 setter 예외는 IteratorClose와 AsyncIteratorClose를 거쳐 전파된다. sourcecheck 0 위반.
미해결 사항: 엔진·브라우저 전체 회귀와 패키지 확인(P29-10-e2).
다음 작업 번호: P29-10-e2.
-----------------------------------------------------------------------------------------------
=== P29-10-d2 ECMA-262 기본 지역화 (2026-11-26) ===
현재 작업 번호: P29-10-d2 및 P29-10-d 완료.
완료한 내용: localeCompare가 피연산자를 순서대로 문자열로 변환한 뒤 Unicode 18 NFC를 적용한다. Intl 전역 부재와 String·Object·Number·BigInt·Date·Array·TypedArray의 기본 지역화, 예약 인수 생략, 수신 객체와 원소 접근 오류 순서를 대조했다.
변경 파일: StringBuiltins.java, LocaleFallbackTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45의 Maven 엔진 회귀 LocaleFallbackTest 3건 통과. Unicode 공식 자료 시험은 P29-10-d1에 기록했다. sourcecheck 0 위반.
미해결 사항: 엔진·브라우저 전체 회귀와 문서 최종 대조(P29-10-e).
다음 작업 번호: P29-10-e.
-----------------------------------------------------------------------------------------------
=== P29-10-d1 Unicode 18 정규화 (2026-11-26) ===
현재 작업 번호: P29-10-d1 완료.
완료한 내용: Unicode 18.0.0의 정준·호환 분해, 결합 문자 재정렬, 재조합과 제외 규칙, 한글 음절, 네 정규화 형식과 UTF-16 경계를 엔진에 구현했다. Unicode 18.0.0 UAX #15 개정 58과 공식 NormalizationTest.txt를 2026-11-26에 tools/webfetch 및 JRE 25로 확인했다. 공식 시험 자료 SHA-256은 25A50D816764B04ABFB4A646D3EB2B2A803284C3873D9A06757B94FE4513DDE3이고 생성한 Java 표의 SHA-256은 D634CD7B7B0F66C60BCCFD9AC26278B21E580705D65F130708154F3D67E29814이다.
변경 파일: UnicodeGen.java, UnicodePropertyData.java, UnicodeNormalization.java, TextTransform.java, UnicodeNormalizationTest.java, tools/unicodegen/AGENTS.md, tools/unicodegen/README.md, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45에서 UnicodeGen 재생성 결과 일치, 엔진 887건 및 Unicode 공식 자료의 20,171행과 단독 입력에서 변화가 없어야 하는 1,096,958 코드 포인트의 네 정규화 형식 통과. sourcecheck 0 위반.
미해결 사항: Intl 없는 기본 지역화와 전체 회귀(P29-10-d2~e).
다음 작업 번호: P29-10-d2.
-----------------------------------------------------------------------------------------------
=== P29-10-c3c 호스트의 격리 권한과 공유 메모리 (2026-11-26) ===
현재 작업 번호: P29-10-c3c, P29-10-c3 및 P29-10-c 완료.
완료한 내용: COOP·COEP 및 Permissions-Policy로 창·프레임·Worker의 격리 권한을 정한다. 격리된 창·Worker·AudioWorklet에서 공유 메모리를 쓰고, 다른 오리진이나 격리 권한이 없는 렐름으로는 구조화 복제를 거부한다.
변경 파일: CrossOriginPolicy.java, IsolationPermission.java, FrameContext.java, PageRuntime.java, PageWebRequests.java, HostEnvironment.java, PageScripts.java, WindowGlobals.java, ScriptSource.java, WebRequest.java, SharedMemoryScope.java, WorkerScope.java, WorkerGlobals.java, WorkerWebHost.java, WorkletScope.java, 관련 시험·시험 도우미 9개, .gitattributes, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45 CrossOriginIsolationTest 4건, FrameWindowTest 13건, WorkerSharedMemoryTest 2건, WorkerAtomicsHostTest 2건, AudioWorkletMessagingTest 9건, StructuredCloneSharedMemoryTest 3건, WorkerSharedTest 7건, WorkerRequestTest 3건 통과. 오류 이벤트의 기존 계약에 맞춰 시험을 고친 뒤 변경한 스위트를 JDK 6에서 재컴파일했다. 엔진 경계 검증은 P29-10-b3에서 완료했다. sourcecheck 0 위반.
미해결 사항: 제17판 Unicode 정규화, 지역화 폴백과 전체 회귀(P29-10-d1~e).
다음 작업 번호: P29-10-d1.
-----------------------------------------------------------------------------------------------
=== P29-10-c3b COEP·CORP 리소스 및 캐시 정책 (2026-11-26) ===
현재 작업 번호: P29-10-c3b 완료.
완료한 내용: 리소스 소비 전 COEP·CORP를 검사한다. credentialless 교차 구간에서 자격 증명 및 Set-Cookie를 생략하며 캐시를 시작 오리진별로 나눈다. 프레임 응답을 검사하고 srcdoc·빈 프레임은 부모의 삽입 정책을 물려받는다.
변경 파일: ResourceRequest.java, ResourceFetcher.java, HttpFetcher.java, HttpCache.java, CrossOriginPolicy.java, PublicSuffixList.java 및 원본 데이터, FailureKind.java, ErrorPageBuilder.java, PageResources.java, PageRuntime.java, PageWebRequests.java, PagePresentation.java, FrameContext.java, NetworkPageLoader.java, OriginPolicyTest.java, CrossOriginIsolationTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, README.md, 이 문서.
검증 결과: JDK 6u45 CrossOriginIsolationTest 3건, OriginPolicyTest 8건, HttpCacheTest 17건, CorsPreflightTest 9건, FrameNavigationTest 11건, WebRequestApiTest 15건 통과. 최종 FTP 분기는 변경 클래스를 JDK 6으로 재컴파일한 뒤 OriginPolicyTest로 확인했다. JAR의 Public Suffix List 포함과 sourcecheck 0 위반을 확인했다.
미해결 사항: 창·Worker·AudioWorklet의 격리 권한과 공유 메모리 범위(P29-10-c3c), Unicode·최종 회귀.
다음 작업 번호: P29-10-c3c.
-----------------------------------------------------------------------------------------------
=== P29-10-c3a 최종 응답의 격리 정책 메타데이터 (2026-11-26) ===
현재 작업 번호: P29-10-c3a 완료.
완료한 내용: 최종 HTTP 응답의 COOP와 COEP 구조화 토큰을 파싱하고, 신뢰 가능한 오리진에서만 문서·스크립트 응답 정보와 이력에 전달한다. isSecureContext가 파싱된 호스트와 스킴으로 루프백을 확인한다.
변경 파일: Origin.java, CrossOriginPolicy.java, NetworkPageLoader.java, PageSnapshot.java, PageRequestContext.java, ParsingPageLoader.java, PageRuntime.java, ScriptText.java, ScriptSource.java, WindowGlobals.java, OriginPolicyTest.java, CrossOriginIsolationTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45 CrossOriginIsolationTest 1건, OriginPolicyTest 7건 통과. sourcecheck 0 위반.
미해결 사항: COEP·CORP 요청 적용 및 호스트별 격리·공유 메모리(P29-10-c3b~c3c), Unicode·최종 회귀.
다음 작업 번호: P29-10-c3b.
-----------------------------------------------------------------------------------------------
=== P29-10-c2b 최상위 WindowProxy의 이동 수명 (2026-11-26) ===
현재 작업 번호: P29-10-c2b와 P29-10-c2 완료.
완료한 내용: 컴포넌트마다 최상위 브라우징 문맥을 하나 할당한다. 파싱하는 스크립트에는 자신의 전역을 제공하고, 다른 호출에는 확정 문서를 제공한다.
변경 파일: BrowserSession.java, HtmlPageDocument.java, PageRuntime.java, TopContext.java, PageScripts.java, TopWindowNavigationTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45 TopWindowNavigationTest 1건, FrameWindowTest 13건, FrameNavigationTest 11건, ScriptNavigationTest 6건, PageScriptsTest 19건 통과. sourcecheck 0 위반.
미해결 사항: COOP/COEP와 공유 메모리 조건(P29-10-c3a~c3c), Unicode·최종 회귀.
다음 작업 번호: P29-10-c3a.
-----------------------------------------------------------------------------------------------
=== P29-10-c2a WindowProxy 프레임 속성과 반사 (2026-11-26) ===
현재 작업 번호: P29-10-c2a 완료.
완료한 내용: 프레임 인덱스를 WindowProxy의 자체 데이터 속성으로 노출한다. 교차 오리진 허용 속성의 접근자·메서드·폴백 기술자와 열거 순서를 규격에 맞췄다.
변경 파일: WindowProxy.java, FrameApi.java, CrossOriginWindow.java, FrameWindowTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=FrameWindowTest에서 JDK 6u45 13건 통과. sourcecheck 0 위반.
미해결 사항: 최상위 문서 이동의 WindowProxy 정체성(P29-10-c2b), COOP/COEP와 공유 메모리 조건(P29-10-c3), Unicode·최종 회귀.
다음 작업 번호: P29-10-c2b.
-----------------------------------------------------------------------------------------------
=== P29-10-c1 활성 레코드 소유 렐름과 모듈 로더 (2026-11-26) ===
현재 작업 번호: P29-10-c1 완료.
완료한 내용: 활성 원문 레코드에 소유 렐름을 등록했다. 타 렐름 eval·Promise 및 중첩 이벤트 속성이 스택의 원문 소유 로더와 모듈 맵을 사용한다. 같은 컴포넌트 창의 프라미스 작업과 queueMicrotask는 현재 문서 작업에서 등록 순서로 진행한다.
변경 파일: RealmExecution.java, Interpreter.java, Expressions.java, ScriptFunction.java, ModuleRecord.java, ModuleAsyncEvaluation.java, GeneratorObject.java, AsyncGeneratorObject.java, AsyncFunction.java, PromiseJobCallback.java, PageScripts.java, Timers.java, ModernDynamicImportTest.java, FrameWindowTest.java, ModuleScriptTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45에서 ModuleScriptTest 9건, FrameWindowTest 12건, ModernDynamicImportTest 11건, PromiseJobContextTest 2건, WorkerGlobalScopeTest 5건, AudioWorkletModulesTest 10건 통과. 최종 Timers 변경은 JDK 6으로 변경 클래스 세 개를 재컴파일하여 FrameWindowTest로 검증했다. sourcecheck 0 위반.
미해결 사항: WindowProxy 반사, COOP/COEP와 공유 메모리 조건(P29-10-c2~c3), Unicode·최종 회귀.
다음 작업 번호: P29-10-c2.
-----------------------------------------------------------------------------------------------
=== P29-10-b3 독립 엔진과 JSR 223 경계 (2026-11-26) ===
현재 작업 번호: P29-10-b3, P29-10-b 완료.
완료한 내용: Java 진입점에서 Float16Array·가변 및 공유 버퍼, 오류 핸들, import attributes JSON 로더를 검증했다. 분리 후 복사와 공유 저장소 스냅숏 및 JSR 223 예외의 원본 객체를 확인했다.
변경 파일: JsEngineValuesTest.java, JsScriptEngineTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, README.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 884건 통과(엔진 분리 4건 포함). 별도 JDK 6u45 TestRunner에서 ModuleScriptTest 8건, WorkerMessagingTest 8건, AudioWorkletModulesTest 10건 통과. sourcecheck 0 위반.
미해결 사항: 렐름(P29-10-c1~c3), Unicode·최종 회귀.
다음 작업 번호: P29-10-c1.
-----------------------------------------------------------------------------------------------
=== P29-10-b2 오류 객체의 구조화 복제 (2026-11-26) ===
현재 작업 번호: P29-10-b2 완료.
완료한 내용: Error.cause와 AggregateError.errors의 자체 데이터 값, 공유·순환 참조와 수신 렐름의 오류 프로토타입을 보존한다.
변경 파일: StructuredClone.java, StructuredCloneTest.java, MessagingApiTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45에서 StructuredCloneTest 21건, MessagingApiTest 7건, DomExceptionIsErrorTest 2건 통과. sourcecheck 0 위반.
미해결 사항: 독립 엔진과 JSR 223 경계(P29-10-b3), 렐름·Unicode·최종 회귀.
다음 작업 번호: P29-10-b3.
-----------------------------------------------------------------------------------------------
=== P29-10-b1 가변 버퍼와 뷰의 구조화 복제 (2026-11-26) ===
현재 작업 번호: P29-10-b1 완료.
완료한 내용: 가변 버퍼의 최대 길이와 Float16Array·DataView의 고정 및 자동 길이를 복원한다. 전송에서는 getter 실행 뒤 저장소를 읽고 전체 전송 목록을 재검사한 뒤 분리한다.
변경 파일: StructuredClone.java, TypedSupport.java, TypedArrays.java, StructuredCloneTest.java, FrameWindowTest.java, WorkerMessagingTest.java, AudioWorkletMessagingTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45에서 Maven StructuredCloneTest 19건과 별도 TestRunner 실행 FrameWindowTest 11건, WorkerMessagingTest 8건, AudioWorkletMessagingTest 9건 통과. sourcecheck 0 위반.
미해결 사항: 오류 객체 복제와 독립 엔진 경계(P29-10-b2~b3), 렐름·Unicode·최종 회귀.
다음 작업 번호: P29-10-b2.
-----------------------------------------------------------------------------------------------
=== P29-10-a3d 이터레이터 기록과 내장 객체 표 완료 (2026-11-26) ===
현재 작업 번호: P29-10-a3d, P29-10-a3, P29-10-a 완료.
완료한 내용: Async-from-Sync 어댑터의 공용 내장 프로토타입을 만들고 for-await 및 yield*에서 next를 한 번 읽는다. 19~28장 및 B.2의 현재 표와 명시한 호스트 확장을 검증했다.
변경 파일: IteratorRecord.java, AsyncIteratorHelper.java, IteratorBuiltins.java, Statements.java, Expressions.java, ConformanceTable.java, ModernAsyncIteratorTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 880건과 내장 표 759개 항목 통과. sourcecheck 0 위반.
미해결 사항: 구조화 복제와 독립 엔진 경계(P29-10-b1~b3), 렐름·Unicode·최종 회귀.
다음 작업 번호: P29-10-b1.
-----------------------------------------------------------------------------------------------
=== P29-10-a3c 함수 종류별 동적 생성자 (2026-11-26) ===
현재 작업 번호: P29-10-a3c 완료.
완료한 내용: AsyncFunction과 AsyncGeneratorFunction, AsyncIteratorPrototype을 설치했다. Function 계열의 newTarget과 타 렐름 기본 프로토타입, 비동기 제너레이터 함수별 자체 prototype을 연결했다.
변경 파일: JsRealm.java, Ops.java, FunctionBuiltins.java, IteratorBuiltins.java, AsyncGeneratorObject.java, Interpreter.java, ScriptFunction.java, Parser.java, ConformanceTable.java, MetaConformanceTest.java, ModernAsyncIteratorTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 877건과 현재 표 755개 항목 통과. sourcecheck 0 위반.
미해결 사항: Async-from-Sync 내장 프로토타입과 for await/yield*의 next 기록(P29-10-a3d).
다음 작업 번호: P29-10-a3d.
-----------------------------------------------------------------------------------------------
=== P29-10-a3b 이터레이터 내장 객체와 공용 next (2026-11-26) ===
현재 작업 번호: P29-10-a3b 완료.
완료한 내용: Iterator, 헬퍼, 내장 이터레이터의 메서드·태그·상속을 표에 추가했다. 배열과 형식화 배열은 같은 ArrayIteratorPrototype과 next를 사용한다.
변경 파일: IteratorBuiltins.java, ArrayIteratorObject.java, TypedArrayLib.java, TypedArrayMethods.java, TypedArrayIterator.java(제거), BuiltinPropertiesTest.java, TypedArrayScriptTest.java, ConformanceTable.java, MetaConformanceTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 874건과 현재 표 732개 항목 통과. sourcecheck 0 위반.
미해결 사항: 제너레이터와 async 함수용 동적 생성자의 상속 및 실행(P29-10-a3c).
다음 작업 번호: P29-10-a3c.
-----------------------------------------------------------------------------------------------
=== P29-10-a3a 약한 참조와 Promise·반사 표 (2026-11-26) ===
현재 작업 번호: P29-10-a3a 완료.
완료한 내용: WeakRef·FinalizationRegistry의 태그와 계층, Promise.try/withResolvers, Reflect·Proxy의 제17판 표를 대조했다. 호스트 확장 세 건과 근거를 표준 항목과 함께 점검한다.
변경 파일: ConformanceTable.java, MetaConformanceTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 873건과 현재 표 695개 항목 통과. sourcecheck 0 위반.
미해결 사항: 이터레이터와 동적 함수의 메타데이터·정체성(P29-10-a3b~c).
다음 작업 번호: P29-10-a3b.
-----------------------------------------------------------------------------------------------
=== P29-10-a2 제17판 내장 객체 표 23~25장 (2026-11-26) ===
현재 작업 번호: P29-10-a2 완료.
완료한 내용: Array·TypedArray, Map·Set·WeakMap, 버퍼·DataView·Atomics·JSON을 내장 표에 반영했다. TypedArray.includes를 추가해 NaN과 검색 도중 버퍼 축소를 처리한다.
변경 파일: TypedArrayMethods.java, TypedArrayScriptTest.java, BuiltinPropertiesTest.java, ConformanceTable.java, MetaConformanceTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 873건과 현재 표 688개 항목 통과. sourcecheck 0 위반.
미해결 사항: 제17판 26~28장과 이터레이터 및 동적 함수 생성자의 계층(P29-10-a3a~c).
다음 작업 번호: P29-10-a3a.
-----------------------------------------------------------------------------------------------
=== P29-10-a1 제17판 내장 객체 표 19~22장 (2026-11-26) ===
현재 작업 번호: P29-10-a1 완료.
완료한 내용: 전역, 기본 객체, 숫자·날짜, 텍스트 및 B.2의 메타데이터를 대조했다. BigInt 호출·구성·프로토타입과 큰 폭 절단, Function 제한 접근자의 고정 기술자를 수정했다.
변경 파일: JsRealm.java, FunctionBuiltins.java, BigIntLib.java, PropertyAttributesTest.java, BigIntCoreTest.java, ConformanceTable.java, MetaConformanceTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 871건 통과. 현재 표 576개 항목 통과. sourcecheck 0 위반.
미해결 사항: 제17판 23~28장 표(P29-10-a2~a3), 호스트 경계와 최종 회귀.
다음 작업 번호: P29-10-a2.
-----------------------------------------------------------------------------------------------
=== P29-09-e 구판과 제17판 통합 호환 (2026-11-26) ===
현재 작업 번호: P29-09-e 및 P29-09 완료.
완료한 내용: 구판 호이스팅·eval/Function·매핑된 arguments·with·생성자 프로토타입 및 ES5 내장을 현재 문법과 함께 검증했다. HTML 주석, 레거시 문자열 escape, 라벨·switch·if 함수 선언, catch var 경계를 확인했다.
변경 파일: EsLegacyCompatTest.java, AnnexB17ConformanceTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 868건 통과. sourcecheck 0 위반.
미해결 사항: P29-10의 내장 표, 호스트 경계, Unicode/지역화와 최종 회귀.
다음 작업 번호: P29-10-a1.
-----------------------------------------------------------------------------------------------
=== P29-09-d3b Promise 작업 콜백 (2026-11-26) ===
현재 작업 번호: P29-09-d3b 및 P29-09-d 완료.
완료한 내용: HTML 창·워커·워크릿의 Promise 반응 및 thenable 콜백이 등록 당시의 활성 원문 키와 incumbent를 복원한다. 독립 엔진은 기본 JobCallback을 사용한다.
변경 파일: JsRealm.java, RealmExecution.java, PromiseJobCallback.java, PromiseBuiltins.java, PromiseReaction.java, PageScripts.java, WorkerScope.java, WorkletScope.java, PromiseJobContextTest.java, ModuleScriptTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45 엔진 전체 861건, 브라우저 ModuleScriptTest 8건, FrameWindowTest 10건, WorkerGlobalScopeTest 5건, AudioWorkletModulesTest 10건, PageScriptsTest 19건 통과. sourcecheck 0 위반.
미해결 사항: 구판 통합(P29-09-e). 다른 렐름의 eval이 활성 레코드 소유 렐름의 모듈 로더를 사용하는 것과 중첩 이벤트 콜백의 원문 탐색은 P29-10 호스트 경계에서 대조한다.
다음 작업 번호: P29-09-e.
-----------------------------------------------------------------------------------------------
=== P29-09-d3a 활성 스크립트와 모듈 재개 (2026-11-26) ===
현재 작업 번호: P29-09-d3a 완료.
완료한 내용: 함수, eval, 모듈의 활성 원문 키를 오류 위치와 별도로 저장한다. 상대 import는 이 키를 사용한다. 최상위 await 재개 시 이전 문장을 다시 실행하지 않는다.
변경 파일: RealmExecution.java, Interpreter.java, ScriptFunction.java, Expressions.java, AsyncFunction.java, GeneratorObject.java, AsyncGeneratorObject.java, ModuleRecord.java, ModuleAsyncEvaluation.java, Statements.java, PageScripts.java, ModernDynamicImportTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45 엔진 전체 859건, ModuleScriptTest 6건 통과. sourcecheck 0 위반.
미해결 사항: Promise 작업 콜백의 등록 시 문맥 보존(P29-09-d3b), 구판 통합(P29-09-e).
다음 작업 번호: P29-09-d3b.
-----------------------------------------------------------------------------------------------
=== P29-09-d2 호스트 객체의 private 요소 (2026-11-26) ===
현재 작업 번호: P29-09-d2 완료.
완료한 내용: WindowProxy와 Location의 private 메서드·필드 추가를 거부한다. 필드 추가 시점, 중복 추가 오류, 클로저의 렉시컬 private 환경을 보완했다.
변경 파일: JsObject.java, ClassRuntime.java, Classes.java, Environment.java, Expressions.java, LocationObject.java, WindowGlobals.java, WindowProxy.java, CrossOriginWindow.java, ModernClassTest.java, FrameWindowTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: JDK 6u45 엔진 전체 857건, FrameWindowTest 10건, HtmlAllCollectionTest 2건 통과. sourcecheck 0 위반.
미해결 사항: Promise 작업 콜백의 활성 문맥 보존(P29-09-d3a~d3b), 구판 통합(P29-09-e).
다음 작업 번호: P29-09-d3a.
-----------------------------------------------------------------------------------------------
=== P29-09-d1 레거시 HTMLAllCollection (2026-11-26) ===
현재 작업 번호: P29-09-d1 완료.
완료한 내용: document.all에 라이브 컬렉션, 호출, 순서 있는 인덱스와 이름을 연결했다. [[IsHTMLDDA]]를 가진 객체에만 boolean, 느슨한 동등, typeof 예외를 적용한다.
변경 파일: JsValue.java, Ops.java, AllElements.java, Document.java, DocumentExtras.java, DomInterfaces.java, HtmlAllCollectionObject.java, HtmlAllCollectionTest.java, AnnexB17ConformanceTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, docs/progress/es2026.md, 이 문서.
검증 결과: JDK 6u45 엔진 전체 856건, HtmlAllCollectionTest 2건, DomBindingTest 8건 통과. sourcecheck 0 위반.
미해결 사항: private 요소 호스트 제한과 Promise 작업 콜백(P29-09-d2~d3), 구판 통합(P29-09-e).
다음 작업 번호: P29-09-d2.
-----------------------------------------------------------------------------------------------
=== P29-09-c2 정규식 뒤쪽 탐색 (2026-11-26) ===
현재 작업 번호: P29-09-c2 및 P29-09-c 완료.
완료한 내용: 뒤쪽 탐색을 현재 위치부터 역방향으로 실행한다. 대안 우선순위를 유지하며 캡처, 역참조, 중첩 단언과 공유 실행 한도를 적용한다.
변경 파일: RegExpCompiler.java, RegExpMatcher.java, RegExpProgram.java, Es2022RegExpTest.java, RegExpTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 855건 통과. sourcecheck 0 위반.
미해결 사항: 호스트 및 구판 검증(P29-09-d~e).
다음 작업 번호: P29-09-d.
-----------------------------------------------------------------------------------------------
=== P29-09-c1 레거시 정규식과 검색 시작 위치 (2026-11-26) ===
현재 작업 번호: P29-09-c1 완료.
완료한 내용: 이름 있는 그룹이 있는 패턴의 클래스에서 k identity escape를 거부한다. 비전역·비고정 검색 실패는 lastIndex에 쓰지 않는다. Unicode 검색 시작이 서로게이트 쌍 중간이면 쌍 전체에서 일치시키고 실제 일치 위치를 반환한다.
변경 파일: RegExpParser.java, RegExpProgram.java, RegExpBuiltins.java, AnnexB17ConformanceTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 853건 통과. sourcecheck 0 위반.
미해결 사항: 기존 뒤쪽 탐색을 실제 역방향 평가로 보완(P29-09-c2).
다음 작업 번호: P29-09-c2.
-----------------------------------------------------------------------------------------------
=== P29-09-b 판본 전이 및 Reflect 표면 (2026-11-26) ===
현재 작업 번호: P29-09-b 완료.
완료한 내용: ES2016에서 폐기된 Reflect.enumerate와 프록시 enumerate 트랩을 제거했다. Reflect의 13개 메서드와 제17판 toStringTag를 확인했다. 전이 시험에 숫자·공백·배열 길이·함수 기술자·문법, Date·RegExp·정렬을 추가했다.
변경 파일: ReflectBuiltins.java, EnumerateSupport.java, ProxyObject.java, ReflectTest.java, ProxyTest.java, ScriptLevelMetaTest.java, ConformanceTable.java, EditionTransitionTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 849건 통과. sourcecheck 0 위반.
미해결 사항: 정규식 Annex B 구문·검색 경계와 뒤쪽 탐색(P29-09-c1~c2), 호스트·구판 검증(P29-09-d~e).
다음 작업 번호: P29-09-c1.
-----------------------------------------------------------------------------------------------
=== P29-09-a2 Annex B 호출 대입 대상 (2026-11-26) ===
현재 작업 번호: P29-09-a 완료.
완료한 내용: 비엄격 코드의 일반 호출을 일부 대입·증감·반복문 대상으로 파싱한다. 호출을 실행하고 성공하면 우변이나 숫자 변환 전에 ReferenceError를 던진다. 반복 대상의 중단은 값을 다시 소비하지 않으며 오류 뒤 이터레이터를 닫는다.
변경 파일: ExpressionParser.java, Parser.java, Expressions.java, Statements.java, AnnexB17ConformanceTest.java, EarlyErrorTest.java, ParserExpressionTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 845건 통과. sourcecheck 0 위반.
미해결 사항: 판본 전이와 Reflect.enumerate(P29-09-b), 정규식 및 호스트 호환 대조(P29-09-c~e).
다음 작업 번호: P29-09-b.
-----------------------------------------------------------------------------------------------
=== P29-09-a1 Annex B for-in var 초기화 (2026-11-26) ===
현재 작업 번호: P29-09-a1 완료.
완료한 내용: 비엄격 for-in의 단일 var 식별자 초기화식을 허용한다. 바인딩을 먼저 결정해 초기화하고 우변을 평가한다. 제너레이터 중단 후에도 초기화와 바인딩 해석이 중복되지 않는다.
변경 파일: Parser.java, Statements.java, AnnexB17ConformanceTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 841건 통과. sourcecheck 0 위반.
미해결 사항: 함수 호출 대입 대상의 런타임 ReferenceError(P29-09-a2).
다음 작업 번호: P29-09-a2.
-----------------------------------------------------------------------------------------------
=== P29-09 호환 검증 하위 작업 계획 (2026-11-26) ===
현재 작업 번호: P29-09-a1 시작.
완료한 내용: Annex B 구문·런타임, 판본 전이, 비엄격 정규식 및 후방 단언, 호스트 정책, 구판 통합 검증을 독립 하위 작업으로 정했다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 제17판 B.3.5, P29-01 실측, 기존 Parser·Statements·ConformanceTable의 대응 경로를 대조했다.
미해결 사항: P29-09-a~e 및 P29-10.
다음 작업 번호: P29-09-a1.
-----------------------------------------------------------------------------------------------
=== P29-08-e2 Date 시간 형식 및 최신 내장 객체 단계 완료 (2026-11-26) ===
현재 작업 번호: P29-08 완료.
완료한 내용: Date 시간 문자열에 분 단위 UTC 오프셋을 적용하고 압축 오프셋을 호환 형식으로 처리한다. 24시에서 소수 초가 0이 아니면 거부하고, Date 인수 변환 뒤 realm 시간대를 읽는다. Promise, Error, Math, JSON과 시간대 오프셋을 모두 검증했다.
변경 파일: DateParser.java, DateBuiltins.java, TimeZoneOffsets.java, Es2026DateOffsetTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 838건 통과. sourcecheck 0 위반.
미해결 사항: 이전 판본과 Annex B 호환 검증 P29-09, 호스트 경계 및 적합성 표 P29-10. P29 뒤 P27을 진행한다.
다음 작업 번호: P29-09.
-----------------------------------------------------------------------------------------------
=== P29-08-e1 시간대 오프셋 나노초 파싱 (2026-11-26) ===
현재 작업 번호: P29-08-e1 완료.
완료한 내용: UTCOffset 문법의 부호, 시·분·초와 소수 초를 판정하고 정확한 부호 있는 나노초를 반환한다. 압축형과 콜론형을 구분하며 ASCII 구분자와 숫자, 범위를 검증한다.
변경 파일: TimeZoneOffsets.java, Es2026DateOffsetTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 835건 통과. sourcecheck 0 위반.
미해결 사항: Date Time String Format의 분 단위 오프셋 연결과 경계 검증(P29-08-e2).
다음 작업 번호: P29-08-e2.
-----------------------------------------------------------------------------------------------
=== P29-08-d2 JSON.parse reviver의 원문 문맥 (2026-11-26) ===
현재 작업 번호: P29-08-d 완료.
완료한 내용: reviver를 사용할 때 파싱한 값과 원시 토큰 위치를 기록한다. 콜백에 새 context를 세 번째 인수로 주고 원래 값과 SameValue인 원시 토큰에는 source를 제공한다. 중복 키는 마지막 토큰을 사용하고 교체한 컨테이너의 자식은 원문을 물려받지 않는다.
변경 파일: JsonBuiltins.java, JsonTokenizer.java, Es2026RawJsonTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 833건 통과. sourcecheck 0 위반.
미해결 사항: 시간대 오프셋 문자열과 Date 파싱(P29-08-e1~e2).
다음 작업 번호: P29-08-e1.
-----------------------------------------------------------------------------------------------
=== P29-08-d1 JSON 원문 토큰 (2026-11-26) ===
현재 작업 번호: P29-08-d1 완료.
완료한 내용: JSON.rawJSON은 앞뒤 공백 없는 단일 원시 토큰을 검증하고 정확한 원문을 동결 값에 저장한다. JSON.isRawJSON은 내부 브랜드를 확인한다. JSON.stringify는 toJSON과 replacer 뒤의 원문을 그대로 쓴다. 원시 BigInt에도 표준 toJSON 조회를 적용한다.
변경 파일: JsonBuiltins.java, AttributeTest.java, Es2026RawJsonTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 830건 통과. sourcecheck 0 위반.
미해결 사항: JSON.parse reviver 원문 문맥(P29-08-d2), Date와 오프셋(P29-08-e).
다음 작업 번호: P29-08-d2.
-----------------------------------------------------------------------------------------------
=== P29-08-c Math.sumPrecise (2026-11-26) ===
현재 작업 번호: P29-08-c 완료.
완료한 내용: 입력을 binary64 최소 비정규 단위의 정수로 누적한 뒤 짝수 쪽 중간값 규칙으로 한 번만 반올림한다. NaN, 무한대와 음의 0을 판정하고 비숫자 원소 오류에서 이터레이터를 닫으며 원소마다 실행 한도를 차감한다.
변경 파일: MathLib.java, PreciseSum.java, Es2026PromiseErrorMathTest.java, PropertyAttributesTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 827건 통과. sourcecheck 0 위반.
미해결 사항: JSON 원문·reviver 및 Date·오프셋(P29-08-d~e).
다음 작업 번호: P29-08-d1.
-----------------------------------------------------------------------------------------------
=== P29-08-b Error.isError 및 DOMException 브랜드 (2026-11-26) ===
현재 작업 번호: P29-08-b 완료.
완료한 내용: Error.isError가 내부 ErrorData 여부를 판정한다. Web IDL DOMException의 오류 브랜드를 연결하고 구조화 복제에서 Web IDL 이름과 메시지, 수신 realm의 프로토타입을 복원한다.
변경 파일: ErrorBuiltins.java, ErrorLib.java, DomExceptionObjects.java, DomInterfaces.java, StructuredClone.java, Es2026PromiseErrorMathTest.java, DomExceptionIsErrorTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 824건 통과. mvn -B -o -pl browser -am test -Dtest.filter=DomExceptionIsErrorTest 2건, 별도 JRE 6 TestRunner DomBindingTest 8건과 StructuredCloneTest 16건 통과. sourcecheck 0 위반.
미해결 사항: Math.sumPrecise, JSON, Date(P29-08-c~e).
다음 작업 번호: P29-08-c.
-----------------------------------------------------------------------------------------------
=== P29-08-a Promise.withResolvers 및 Promise.try (2026-11-26) ===
현재 작업 번호: P29-08-a 완료.
완료한 내용: 두 정적 메서드가 기존 NewPromiseCapability를 이용한다. withResolvers는 promise와 해결 함수 세트를 반환한다. try는 인수를 전달해 콜백을 즉시 호출하고 반환이나 예외로 생성된 promise를 해결하거나 거부한다.
변경 파일: PromiseBuiltins.java, Es2026PromiseErrorMathTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 823건 통과. 앞 P29-07의 브라우저 확인 mvn -B -o -pl browser -am test -Dtest.filter=StructuredCloneTest 16건 통과. sourcecheck 0 위반.
미해결 사항: 오류 내부 브랜드, 정밀 합산, JSON, Date(P29-08-b~e).
다음 작업 번호: P29-08-b.
-----------------------------------------------------------------------------------------------
=== P29-08 작업 분해 (2026-11-26) ===
현재 작업 번호: P29-08-a 시작.
완료한 내용: Promise, Error 브랜드, Math 정밀 합산, JSON 원문·reviver, 오프셋·Date를 독립적으로 검증할 하위 작업과 완료 조건을 정했다.
변경 파일: AGENTS.md, 이 문서.
검증 결과: 계획을 ECMA-262 제17판의 관련 절 및 기능 표와 대조했다. 구현 검증은 각 하위 작업에서 수행한다.
미해결 사항: P29-08-a~e, P29-09와 P29-10. P29 완료 뒤 P27을 진행한다.
다음 작업 번호: P29-08-a.
-----------------------------------------------------------------------------------------------
=== P29-07-e RegExp.escape 및 문자열·정규식 단계 완료 (2026-11-26) ===
현재 작업 번호: P29-07 완료.
완료한 내용: RegExp.escape가 원시 문자열만 받고 선두 ASCII 영숫자, 정규식 구문 문자, 예약 구두점, 공백, 일부 제어 문자, 짝 없는 서로게이트를 규격의 형식으로 이스케이프한다. 문자열 정합성, v 집합과 문자열, 중복 캡처 이름, 인라인 수정자까지 검증했다.
변경 파일: RegExpBuiltins.java, AttributeTest.java, Es2026RegExpModifiersAndEscapeTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 820건 통과. sourcecheck 0 위반.
미해결 사항: P29-08 Promise·Error·Math·JSON·Date. v 일반 범주 축약의 폴딩 차이는 기능 표에 기록했고 기존 뒤쪽 탐색의 소비 방향은 P29-09에서 대조한다.
다음 작업 번호: P29-08.
-----------------------------------------------------------------------------------------------
=== P29-07-d 인라인 정규식 수정자 (2026-11-26) ===
현재 작업 번호: P29-07-d 완료.
완료한 내용: 그룹 단위로 i·m·s를 켜거나 끈다. 대소문자 모드를 각 비교 명령에 넣고 위치 단언과 점은 적용 범위에 맞는 명령으로 컴파일한다. 클래스 집합 연산과 Unicode 단어 경계에도 해당 범위를 적용한다.
변경 파일: RegExpParser.java, RegExpNode.java, RegExpCompiler.java, RegExpProgram.java, RegExpMatcher.java, Es2026RegExpModifiersAndEscapeTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 818건 통과. sourcecheck 0 위반.
미해결 사항: RegExp.escape(P29-07-e).
다음 작업 번호: P29-07-e.
-----------------------------------------------------------------------------------------------
=== P29-07-c 분기별 중복 캡처 이름 (2026-11-26) ===
현재 작업 번호: P29-07-c 완료.
완료한 내용: 연결된 항목의 중복 이름을 거부하고 서로 배타적인 대안의 같은 이름을 허용한다. 역참조, groups, indices.groups와 이름 치환이 참여한 그룹을 선택한다. 뒤쪽 탐색이 바깥 캡처를 이어받고 성공 시 그 값을 보존한다.
변경 파일: RegExpParser.java, RegExpNode.java, RegExpCompiler.java, RegExpProgram.java, RegExpMatcher.java, RegExpBuiltins.java, Es2026RegExpNamedGroupsTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 815건 통과. sourcecheck 0 위반.
미해결 사항: 인라인 수정자와 escape(P29-07-d~e). 뒤쪽 탐색의 기존 시작 위치 순회와 규격의 역방향 소비 차이는 P29-09에서 대조한다.
다음 작업 번호: P29-07-d.
-----------------------------------------------------------------------------------------------
=== P29-07-b3 Unicode Sets 문자열 대안 및 v 단계 완료 (2026-11-26) ===
현재 작업 번호: P29-07-b 완료.
완료한 내용: v 클래스에 q 문자열 대안, 코드 포인트와 문자열을 아우르는 집합 연산, 코드 포인트 길이순 검색과 역추적을 추가했다. 여집합 제한은 실제 일치 집합과 별개로 문법에서 판정한다. EXC-15의 이모지 전용 속성 13종을 생성자에서 거부하고 리터럴의 조기 오류도 확인했다.
변경 파일: RegExpClassSet.java, RegExpCharSet.java, RegExpParser.java, Es2026RegExpUnicodeSetsTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 812건 통과. sourcecheck 0 위반.
미해결 사항: 중복 이름 그룹, 인라인 수정자, RegExp.escape(P29-07-c~e).
다음 작업 번호: P29-07-c.
-----------------------------------------------------------------------------------------------
=== P29-07-b2 Unicode Sets 문자 집합 (2026-11-26) ===
현재 작업 번호: P29-07-b2 완료.
완료한 내용: 중첩 클래스와 코드 포인트 범위, 합집합·교집합·차집합·여집합을 지원한다. v와 i를 함께 사용할 때 여집합을 만들기 전에 대소문자 동치 문자를 반영한다. 정규식 리터럴 기본 검증을 연결하고 Unicode 모드 밖의 p·P 이스케이프를 Annex B 리터럴로 처리한다.
변경 파일: RegExpCharSet.java, CaseFold.java, RegExpParser.java, Parser.java, RegExpValidator.java, Es2022RegExpTest.java, Es2026RegExpUnicodeSetsTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 809건 통과. sourcecheck 0 위반.
미해결 사항: 문자열 집합과 보완 조기 오류, 이모지 전용 속성 제외 확인(P29-07-b3). 일반 범주 축약의 대소문자 폴딩 차이는 기능 표에 명시했다.
다음 작업 번호: P29-07-b3.
-----------------------------------------------------------------------------------------------
=== P29-07-b1 정규식 Unicode Sets 플래그 (2026-11-26) ===
현재 작업 번호: P29-07-b1 완료.
완료한 내용: 생성자와 리터럴이 v를 인식하고 u·v 충돌을 거부한다. unicodeSets 접근자, flags 조회 순서, 검색 및 문자열 메서드의 코드 포인트 이동을 구현했다. String.matchAll의 전역 검사를 Symbol.matchAll 호출보다 먼저 실행한다. 정규식 문자열 이터레이터가 표준 Iterator 프로토타입을 상속하고 종료 후 exec를 호출하지 않게 했다.
변경 파일: RegExpFlags.java, RegExpCompiler.java, RegExpMatcher.java, RegExpParser.java, RegExpProgram.java, Lexer.java, RegExpBuiltins.java, StringBuiltins.java, AttributeTest.java, Es2026RegExpUnicodeSetsTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 806건 통과. sourcecheck 0 위반.
미해결 사항: v 클래스 문법·코드 포인트 집합(P29-07-b2)과 문자열 대안(P29-07-b3).
다음 작업 번호: P29-07-b2.
-----------------------------------------------------------------------------------------------
=== P29-07-a String UTF-16 정합성 (2026-11-26) ===
현재 작업 번호: P29-07-a 완료.
완료한 내용: String.prototype.isWellFormed와 toWellFormed를 설치했다. 완전한 UTF-16 쌍은 유지하고 짝 없는 코드 유닛만 U+FFFD로 바꾼다. 브라우저의 USVString 변환도 같은 코드 경로를 사용한다.
변경 파일: CodePoints.java, StringBuiltins.java, Web Natives.java, Es2026WellFormedStringTest.java, PropertyTableTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test에서 JDK 6u45 엔진 802건, mvn -B -o -pl browser -am test -Dtest.filter=WebTypesTest에서 JDK 6u45 브라우저 12건 통과. sourcecheck 0 위반.
미해결 사항: v 플래그와 집합·문자열 표현, 정규식 중복 이름·인라인 수정자·이스케이프(P29-07-b~e).
다음 작업 번호: P29-07-b1.
-----------------------------------------------------------------------------------------------
=== P29-06-e4 flatMap·concat 및 컬렉션과 Iterator 완료 (2026-11-26) ===
현재 작업 번호: P29-06 완료.
완료한 내용: flatMap은 바깥 값을 매핑해 내부 이터레이터를 순차 진행한다. Iterator.concat은 입력의 이터레이션 메서드를 즉시 읽고 각 이터레이터를 필요한 시점에 연다. 내부·외부 이터레이터의 조기 닫기와 오류 우선순위를 검증했다.
변경 파일: IteratorCompositeMethods.java, IteratorConstructor.java, IteratorMethodSupport.java, Es2026IteratorTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행) 800건 통과. sourcecheck 0 위반.
미해결 사항: P29-07 문자열·정규식의 제17판 잔여 항목 및 이후 P29-08~10.
다음 작업 번호: P29-07-a.
-----------------------------------------------------------------------------------------------
=== P29-06-e3 Iterator 단일 원본 지연 헬퍼 (2026-11-26) ===
현재 작업 번호: P29-06-e3 완료.
완료한 내용: 공통 Iterator Helper 프로토타입에서 map, filter, take, drop을 지연 실행한다. 시작 전·중단 후 return을 처리하고 실행 중 재진입을 거부한다. drop은 건너뛰는 요소의 value를 읽지 않는다.
변경 파일: IteratorHelperObject.java, IteratorLazyMethods.java, IteratorConstructor.java, IteratorRecord.java, Es2026IteratorTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행) 796건 통과. sourcecheck 0 위반.
미해결 사항: flatMap과 Iterator.concat의 안쪽 이터레이터·다중 원본 처리(P29-06-e4).
다음 작업 번호: P29-06-e4.
-----------------------------------------------------------------------------------------------
=== P29-06-e2 Iterator 즉시 소비 헬퍼 (2026-11-26) ===
현재 작업 번호: P29-06-e2 완료.
완료한 내용: toArray, forEach, reduce, some, every, find가 동기 이터레이터를 소비한다. 콜백이 잘못됐거나 실행 중 오류가 나면 원래 완료를 보존한 채 닫고, 조건이 결정되면 정상 닫기 결과를 따른다.
변경 파일: IteratorConstructor.java, IteratorEagerMethods.java, IteratorMethodSupport.java, Es2026IteratorTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행) 792건 통과. sourcecheck 0 위반.
미해결 사항: map·filter·take·drop과 flatMap·concat(P29-06-e3~e4).
다음 작업 번호: P29-06-e3.
-----------------------------------------------------------------------------------------------
=== P29-06-e1 전역 Iterator와 from (2026-11-26) ===
현재 작업 번호: P29-06-e1 완료.
완료한 내용: 기존 IteratorPrototype에 추상 Iterator 생성자와 접근자를 설치했다. Iterator.from은 next를 캡처한 뒤 기존 표준 이터레이터 객체를 그대로 반환하거나 수신 realm의 래퍼로 감싼다.
변경 파일: IteratorConstructor.java, IteratorBuiltins.java, IteratorRecord.java, JsRealm.java, Es2026IteratorTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행) 789건 통과. sourcecheck 0 위반.
미해결 사항: 소비·지연 헬퍼와 concat(P29-06-e2~e4).
다음 작업 번호: P29-06-e2.
-----------------------------------------------------------------------------------------------
=== P29-06-d Map·WeakMap getOrInsert (2026-11-26) ===
현재 작업 번호: P29-06-d 완료.
완료한 내용: Map과 WeakMap에 getOrInsert, getOrInsertComputed를 설치했다. 기존 undefined와 항목 없음을 구분하고, 콜백 중 재삽입한 키의 위치를 유지하면서 계산 결과를 저장한다.
변경 파일: MapUpserts.java, CollectionBuiltins.java, OrderedTable.java, Es2026CollectionMethodsTest.java, datajson/AttributeTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행) 785건 통과. sourcecheck 0 위반.
미해결 사항: 전역 Iterator와 래핑, 지연·즉시 소비 헬퍼(P29-06-e).
다음 작업 번호: P29-06-e1.
-----------------------------------------------------------------------------------------------
=== P29-06-c2 Set 포함 관계와 교집합 여부 (2026-11-26) ===
현재 작업 번호: P29-06-c 완료.
완료한 내용: isSubsetOf·isSupersetOf·isDisjointFrom은 상대 크기와 연산에 따라 현재 수신 집합 또는 상대의 키를 순회한다. 상대 키 순회를 조기에 끝낼 때 return을 호출하고 해당 오류를 전파한다.
변경 파일: SetOperations.java, IteratorRecord.java, Es2026CollectionMethodsTest.java, datajson/AttributeTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행) 783건 통과. sourcecheck 0 위반.
미해결 사항: Map/WeakMap upsert와 Iterator(P29-06-d~e).
다음 작업 번호: P29-06-d.
-----------------------------------------------------------------------------------------------
=== P29-06-c1 Set 프로토콜과 집합 연산 (2026-11-26) ===
현재 작업 번호: P29-06-c1 완료.
완료한 내용: GetSetRecord로 size, has, keys를 읽고 union·intersection·difference·symmetricDifference를 실행한다. 상대 크기에 따른 순서와 소스 변경을 고려하며 결과는 내장 Set 프로토타입을 사용한다.
변경 파일: SetOperations.java, CollectionBuiltins.java, Es2026CollectionMethodsTest.java, datajson/AttributeTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행) 781건 통과. sourcecheck 0 위반.
미해결 사항: 조기 닫기를 포함한 집합 조건 검사 3종(P29-06-c2), Map/WeakMap upsert와 Iterator(P29-06-d~e).
다음 작업 번호: P29-06-c2.
-----------------------------------------------------------------------------------------------
=== P29-06-b Object.groupBy 및 Map.groupBy (2026-11-26) ===
현재 작업 번호: P29-06-b 완료.
완료한 내용: 공통 GroupBy 순회로 객체 프로퍼티 키와 Map 키를 그룹화한다. 객체 결과는 null 프로토타입이고 Map 결과는 내장 Map 프로토타입을 사용한다. 캡처한 next로 순회하고 콜백이나 키 변환이 실패하면 이터레이터를 닫는다.
변경 파일: IteratorRecord.java, GroupByBuiltins.java, ObjectBuiltins.java, ObjectLib.java, CollectionBuiltins.java, Es2026GroupByTest.java, PropertyAttributesTest.java, datajson/AttributeTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행) 777건 통과. sourcecheck 0 위반. 기본 Object 설치와 CoreLib 교체 설치, 데이터 라이브러리 단독 설치의 속성 시험을 확인했다.
미해결 사항: Set 집합 연산, Map/WeakMap upsert, Iterator(P29-06-c~e).
다음 작업 번호: P29-06-c1.
-----------------------------------------------------------------------------------------------
=== P29-06-a 비등록 Symbol 약한 참조 (2026-11-26) ===
현재 작업 번호: P29-06-a 완료.
완료한 내용: 비등록 및 well-known Symbol을 WeakMap·WeakSet·WeakRef·FinalizationRegistry에 연결했다. WeakMap의 키를 순환 참조하는 값도 수거되고, well-known 심볼을 키로 사용하는 맵과 값도 수거된다. WeakRef 생성과 역참조는 현재 작업의 체크포인트까지 대상을 유지한다.
변경 파일: Ops.java, JsWeakKey.java, JsObject.java, JsSymbol.java, WellKnownSymbols.java, JsRealm.java, CollectionBuiltins.java, WeakReferenceBuiltins.java, Es2026WeakSymbolTest.java, CollectionTest.java, Es2022BuiltinsTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행) 774건 통과. sourcecheck 0 위반. 기존 GC 검사는 다음 GC 전에 앞 작업의 체크포인트를 실행하도록 보완했다.
미해결 사항: GroupBy·Set·Upsert·Iterator(P29-06-b~e). 살아 있는 일반 키에 붙은 값의 만료 항목 제거는 해당 키의 약한 연관표 사용 시점에 지연될 수 있다.
다음 작업 번호: P29-06-b.
-----------------------------------------------------------------------------------------------
=== P29-05-e3-b Canvas·Web Audio 공유 경계와 공유 메모리 완료 (2026-11-26) ===
현재 작업 번호: P29-05 완료.
완료한 내용: Canvas ImageData 및 Web Audio의 복사·분석·디코딩에서 공유·가변 저장소가 잘못 들어오는 경우를 각 IDL 타입에 맞게 거부한다. 공유 버퍼와 Atomics, 브라우저에서의 정책과 대기 종료까지 하위 시험을 완료했다.
변경 파일: CanvasBindings.java, Web Audio Idl.java, ContextApi.java, CanvasPixelsTest.java, WebAudioInterfaceTest.java, DecodeAudioDataTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=SharedMemory에서 JDK 6u45 엔진 7건과 브라우저 12건 통과. 같은 JRE의 TestRunner CanvasPixelsTest·DecodeAudioDataTest·WebAudioInterfaceTest 26건 통과. WorkerLifecycleTest 12건 단독 재실행이 통과했으며 이전 광범위 Worker 실행의 60초 초과는 기록으로 남겼다. sourcecheck 0 위반.
미해결 사항: COOP/COEP 기반 호스트 정책 대조, 기존 Worker·오디오의 전체 회귀 재검증은 P29-10. 다음은 컬렉션에 대한 P29-06.
다음 작업 번호: P29-06-a.
-----------------------------------------------------------------------------------------------
=== P29-05-e3-a 공유 가능한 Web IDL 바이트 입력 (2026-11-26) ===
현재 작업 번호: P29-05-e3-a 완료.
완료한 내용: TextEncoder의 공유 Uint8Array 쓰기와 TextDecoder의 공유 버퍼·뷰 읽기를 추가했다. Encode/Decode의 IDL에는 AllowResizable이 없어 성장·가변 버퍼를 거부한다. Blob과 Fetch/XHR 바디의 합집합에서 공유 뷰는 TypeError이고 공유 버퍼 객체는 문자열 항목으로 변환된다. Crypto는 고정·비공유 뷰를 검증한다.
변경 파일: TypedArrays.java, ArrayBufferObject.java, Natives.java, EncodingApi.java, BlobApi.java, BodyApi.java, XhrApi.java, LegacyWebApi.java, WebTypesTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=WebTypesTest에서 JDK 6u45 브라우저 12건 통과. sourcecheck 0 위반.
미해결 사항: Web Audio와 Canvas의 IDL 바이트 경계(P29-05-e3-b). P29-05-e2 이후 JRE 6 확장 재실행에서 FrameWindow 9건, StructuredClone 22건, AudioWorkletMessaging 8건이 통과했고 Worker 55건은 통과했으나 기존 testTerminateStopsAnEndlessLoopAndSilencesTheWorker가 60초를 넘겼다. 종료 대기 해제 신설 사례는 통과했다.
다음 작업 번호: P29-05-e3-b.
-----------------------------------------------------------------------------------------------
=== P29-05-e2 브라우저 메시징 공유 메모리 연결 (2026-11-26) ===
현재 작업 번호: P29-05-e2 완료.
완료한 내용: 컴포넌트별 클러스터 토큰과 문서의 유효 오리진을 Window, Worker와 AudioWorklet에 지정했다. Window, Worker, MessagePort, BroadcastChannel과 AudioWorklet 옵션·포트에서 같은 범위의 버퍼가 원본 바이트를 공유하고, 수신 범위가 다르면 messageerror가 발생한다.
변경 파일: BrowserSession.java, PageRuntime.java, HostEnvironment.java, PageScripts.java, MessagingApi.java, EventHandlers.java, ClonedValue.java, WorkerApi.java, WorkerScope.java, WorkerGlobals.java, Messages.java, PortApi.java, WorkletApi.java, WorkletScope.java, FrameWindowTest.java, WorkerSharedMemoryTest.java, AudioWorkletMessagingTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=SharedMemory에서 JDK 6u45 엔진 7건과 브라우저 7건 통과. sourcecheck 0 위반.
미해결 사항: Web IDL에서 공유 버퍼·가변 버퍼를 받는 API의 바이트 경계(P29-05-e3). 에이전트 클러스터는 컴포넌트와 유효 오리진으로 결정하며 COOP/COEP 헤더의 crossOriginIsolated는 브라우저 정책 목표 P29-10에서 확인한다.
다음 작업 번호: P29-05-e3-a.
-----------------------------------------------------------------------------------------------
=== P29-05-e1 공유 메모리 구조화 복제 (2026-11-26) ===
현재 작업 번호: P29-05-e1 완료.
완료한 내용: 메시징용 복제가 공유 저장소 참조를 유지하며, 같은 에이전트 클러스터와 오리진의 수신 realm에서만 새로운 래퍼·길이 추적 뷰를 만드는 경로를 마련했다. 일반 복제와 전달 목록에서는 SharedArrayBuffer를 거부한다.
변경 파일: StructuredClone.java, ClonedValue.java, SharedMemoryScope.java, SharedBufferReference.java, DataViewObject.java, TypedArrays.java, StructuredCloneSharedMemoryTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=StructuredClone에서 JDK 6u45 브라우저 22건 통과. sourcecheck 0 위반.
미해결 사항: 브라우저 컴포넌트·프레임·Worker의 클러스터 지정과 messageerror 통합(P29-05-e2), Web IDL 바이트 경계(P29-05-e3).
다음 작업 번호: P29-05-e2.
-----------------------------------------------------------------------------------------------
=== P29-05-d2 브라우저 에이전트의 Atomics 대기 정책 (2026-11-26) ===
현재 작업 번호: P29-05-d 완료.
완료한 내용: 문서와 AudioWorklet에서 동기 대기를 거부하고 Worker에서는 허용한다. 유휴 문서·Worker·AudioWorklet은 외부 작업을 통해 waitAsync 시간 초과를 실행한다.
변경 파일: JsRealm.java, PageScripts.java, WorkerScope.java, WorkletScope.java, WorkerAtomicsHostTest.java, AudioWorkletModulesTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=Atomics에서 JDK 6u45 엔진 10건·브라우저 3건 통과. 같은 JRE의 TestRunner --scan target/test-classes --filter Worker 54건 및 --filter AudioWorklet 64건 통과(두 경우 -Xms256m -Xmx512m -XX:MaxPermSize=256m). sourcecheck 0 위반.
미해결 사항: 브라우저 공유 버퍼 구조화 복제와 호스트 경계(P29-05-e).
다음 작업 번호: P29-05-e1.
-----------------------------------------------------------------------------------------------
=== P29-05-d1 Atomics 대기와 통지 (2026-11-26) ===
현재 작업 번호: P29-05-d1 완료.
완료한 내용: 공유 바이트 위치별 FIFO 대기열에서 wait, waitAsync, notify를 구현했다. 시간 초과는 대기 에이전트의 작업에서 처리하고 실행 제한 취소 시 동기·비동기 대기 및 예약 타이머를 제거한다.
변경 파일: AtomicsLib.java, AtomicsWait.java, SharedWaiters.java, SharedByteBlock.java, ExecutionLimits.java, JsRealm.java, JobQueue.java, SimpleJobQueue.java, Es2026AtomicsWaitTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 770건 통과. sourcecheck 0 위반.
미해결 사항: Window와 AudioWorklet의 차단 금지 및 브라우저 작업 예약(P29-05-d2), 브라우저 구조화 복제(P29-05-e).
다음 작업 번호: P29-05-d2.
-----------------------------------------------------------------------------------------------
=== P29-05-c Atomics 읽기·쓰기와 산술 (2026-11-26) ===
현재 작업 번호: P29-05-c 완료.
완료한 내용: Atomics의 정수·BigInt 읽기, 쓰기, 산술·비트 연산, 교환, 비교 교환과 isLockFree를 설치했다. 초기 뷰 길이를 사용해 인덱스를 변환하고 모든 피연산자 변환 후 경계를 다시 확인한다.
변경 파일: AtomicsLib.java, ElementType.java, SharedByteBlock.java, TypedLibInstaller.java, Es2026SharedMemoryTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 763건 통과. sourcecheck 0 위반.
미해결 사항: 동기/비동기 대기와 정리, 에이전트별 차단 허용(P29-05-d), 브라우저 구조화 복제(P29-05-e).
다음 작업 번호: P29-05-d1.
-----------------------------------------------------------------------------------------------
=== P29-05-b2 SharedArrayBuffer 생성자와 성장 (2026-11-26) ===
현재 작업 번호: P29-05-b 완료.
완료한 내용: SharedArrayBuffer의 고정·성장 가능 생성자, byteLength, maxByteLength, growable, grow, slice와 species·toStringTag를 설치했다. 서로 다른 래퍼가 같은 블록을 참조할 때 species가 복사 대상으로 반환하면 거부한다.
변경 파일: SharedArrayBufferLib.java, ArrayBufferLib.java, TypedLibInstaller.java, TypedSupport.java, Es2026SharedMemoryTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 760건 통과. sourcecheck 0 위반.
미해결 사항: Atomics 연산과 대기(P29-05-c~d), 브라우저 구조화 복제와 호스트 경계(P29-05-e). 여러 realm의 생성자가 원시 prototype을 반환하는 공통 기본 프로토타입 조회는 P29-10에서 대조한다.
다음 작업 번호: P29-05-c.
-----------------------------------------------------------------------------------------------
=== P29-05-b1 공유 버퍼와 뷰 연결 (2026-11-26) ===
현재 작업 번호: P29-05-b1 완료.
완료한 내용: TypedArray, DataView와 Uint8Array Base64·Hex 변환에서 공유 바이트 저장소에 직접 접근한다. 같은 공유 블록을 가리키는 뷰의 set은 원본 범위를 복제하고 copyWithin은 겹치는 방향을 고려한다.
변경 파일: js/builtins/typed의 ArrayBufferObject, SharedArrayBufferObject, ElementType, ArrayBufferLib, TypedArrayObject, TypedArrayFactory, TypedArrayMethods, TypedArrays, DataViewLib, Uint8ArrayConversions, Uint8Base64 및 SharedByteBlockTest, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 756건 통과. sourcecheck 0 위반.
미해결 사항: SharedArrayBuffer 전역 설치와 species 검증(P29-05-b2), Atomics 및 브라우저 호스트 정책(P29-05-c~e).
다음 작업 번호: P29-05-b2.
-----------------------------------------------------------------------------------------------
=== P29-05-a 공유 바이트 저장소 (2026-11-26) ===
현재 작업 번호: P29-05-a 완료.
완료한 내용: Java 6 AtomicLongArray 페이지를 쓰는 공유 바이트 저장소를 구현했다. 한 워드 내 접근은 원자적으로 처리하며 워드 경계를 넘는 비정렬 DataView용 접근은 바이트로 나눈다. 성장 후에도 기존 워드의 객체를 공유한다.
변경 파일: SharedByteBlock.java, SharedByteBlockTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 755건 통과. sourcecheck 0 위반.
미해결 사항: SharedArrayBuffer 객체·뷰 연결, Atomics 및 브라우저 호스트 정책(P29-05-b~e).
다음 작업 번호: P29-05-b1.
-----------------------------------------------------------------------------------------------
=== P29-04-f2 Uint8Array Base64 변환 (2026-11-26) ===
현재 작업 번호: P29-04 완료.
완료한 내용: fromBase64, toBase64와 setFromBase64를 설치했다. 두 알파벳과 패딩, 마지막 조각 정책, read/written, 옵션 접근 중 버퍼 크기와 분리 상태를 검증했다.
변경 파일: Uint8Base64.java, Uint8ArrayConversions.java, Es2026Uint8Base64HexTest.java, BuiltinPropertiesTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 753건 통과. sourcecheck 0 위반.
미해결 사항: SharedArrayBuffer와 Atomics(P29-05), 이후 P29-06~10. 호스트 경계와 기존 실제 장치·실시간 검증은 해당 항목에 남아 있다.
다음 작업 번호: P29-05.
-----------------------------------------------------------------------------------------------
=== P29-04-f1 Uint8Array Hex 변환 (2026-11-26) ===
현재 작업 번호: P29-04-f1 완료.
완료한 내용: fromHex, toHex, setFromHex를 Uint8Array에 설치했다. 두 문자씩 검증하며 있는 바이트만 소비한다. 오류 전에 완성한 접두부, read/written, 뷰 오프셋 및 가변·분리 버퍼를 확인했다.
변경 파일: Uint8ArrayConversions.java, TypedArrayLib.java, Es2026Uint8Base64HexTest.java, BuiltinPropertiesTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 750건 통과. sourcecheck 0 위반.
미해결 사항: 타입별 Base64 변환과 부분 입력(P29-04-f2).
다음 작업 번호: P29-04-f2.
-----------------------------------------------------------------------------------------------
=== P29-04-e4 공개 ArrayBuffer 크기 변경과 전송 (2026-11-26) ===
현재 작업 번호: P29-04-e 완료.
완료한 내용: resize, transfer와 transferToFixedLength를 설치했다. 길이 변환 후의 실제 바이트를 복사하고 성공한 전송만 원본을 분리한다. 가변성 보존과 고정 길이 전송, 기존 TypedArray 및 DataView의 분리를 검증했다.
변경 파일: ArrayBufferLib.java, ArrayBufferObject.java, Es2026ResizableBufferTest.java, BuiltinPropertiesTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 748건 통과. sourcecheck 0 위반.
미해결 사항: Uint8Array 인코딩(P29-04-f1~f2), 가변 버퍼의 구조화 복제와 호스트 경계(P29-10).
다음 작업 번호: P29-04-f1.
-----------------------------------------------------------------------------------------------
=== P29-04-e3 DataView 길이 추적과 경계 (2026-11-26) ===
현재 작업 번호: P29-04-e3 완료.
완료한 내용: 길이를 생략한 가변 버퍼의 DataView를 현재 버퍼 길이에 연결한다. 뷰가 범위를 벗어나면 접근자와 읽기·쓰기가 TypeError를 내고, 유효한 뷰에서 요청 크기만 범위를 넘으면 RangeError를 낸다. 생성 시 사용자 코드가 프로토타입을 반환한 뒤 경계를 다시 읽는다.
변경 파일: DataViewObject.java, DataViewLib.java, TypedArrays.java, DataViewTest.java, Es2026ResizableBufferTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 746건 통과. sourcecheck 0 위반.
미해결 사항: JavaScript resize와 transfer 진입점과 버퍼 전송 통합 시험(P29-04-e4).
다음 작업 번호: P29-04-e4.
-----------------------------------------------------------------------------------------------
=== P29-04-e2 TypedArray 길이 추적과 경계 (2026-11-26) ===
현재 작업 번호: P29-04-e2 완료.
완료한 내용: 가변 버퍼 위의 자동 길이와 고정 길이 뷰를 구분한다. 뷰와 이터레이터의 범위를 검사하고 축소 후 재확대에서 접근을 복구한다. 콜백 또는 인수 변환에 따라 길이가 바뀔 때 캡처한 길이와 실제 경계를 구분한다. TypedArray 복사 생성자는 최신 규격대로 내장 ArrayBuffer를 만든다.
변경 파일: TypedArrayObject.java, TypedArrayFactory.java, TypedArrayMethods.java, TypedArrayIterator.java, TypedSupport.java, TypedArrays.java, Es2026ResizableBufferTest.java, TypedArrayConstructorTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 744건 통과. sourcecheck 0 위반.
미해결 사항: DataView의 자동 길이와 전송·크기 변경의 스크립트 메서드(P29-04-e3~e4). TypedArray 요소 프로퍼티 기술자의 판본 차이는 P29-09 대조에 포함한다.
다음 작업 번호: P29-04-e3.
-----------------------------------------------------------------------------------------------
=== P29-04-e1 가변 ArrayBuffer 저장소 (2026-11-26) ===
현재 작업 번호: P29-04-e1 완료.
완료한 내용: 최대 길이 옵션과 resizable, maxByteLength, detached 접근자, 바이트를 보존하고 새 구간을 0으로 채우는 재할당을 추가했다.
변경 파일: ArrayBufferObject.java, ArrayBufferLib.java, BuiltinPropertiesTest.java, Es2026ResizableBufferTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 742건 통과. sourcecheck 0 위반.
미해결 사항: TypedArray와 DataView의 현재 경계 및 스크립트 resize/transfer 진입점(P29-04-e2~e4).
다음 작업 번호: P29-04-e2.
-----------------------------------------------------------------------------------------------
=== P29-04-d IEEE 754 반정밀도 (2026-11-26) ===
현재 작업 번호: P29-04-d 완료.
완료한 내용: binary64에서 binary16으로 한 번만 반올림하는 순수 Java 변환을 추가했다. Math.f16round, Float16Array, DataView 접근이 이를 공유한다.
변경 파일: Float16.java, MathLib.java, ElementType.java, DataViewLib.java, TypedLibInstaller.java, Es2026Float16Test.java, BuiltinPropertiesTest.java, PropertyAttributesTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 740건 통과. sourcecheck 0 위반.
미해결 사항: 가변 ArrayBuffer와 Uint8Array 인코딩(P29-04-e~f). Float16 호스트 경계는 P29-10에서 대조한다.
다음 작업 번호: P29-04-e.
-----------------------------------------------------------------------------------------------
=== P29-04-c2 Array.fromAsync 순차 소비 (2026-11-26) ===
현재 작업 번호: P29-04-c 완료.
완료한 내용: 비동기·동기 이터레이터와 유사 배열을 입력으로 받는다. 규격에 따라 필요한 값과 매퍼를 기다리고 결과를 쓴 뒤 다음 요소를 요청한다. 생성자 this와 오류 발생 시 iterator.return의 대기 및 원래 거부 이유를 검증했다.
변경 파일: ArrayBuiltins.java, ArrayFromAsync.java, ArrayBuiltinsTest.java, PropertyTableTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 737건 통과. sourcecheck 0 위반.
미해결 사항: Float16, 가변 ArrayBuffer 및 Uint8Array 인코딩(P29-04-d~f).
다음 작업 번호: P29-04-d.
-----------------------------------------------------------------------------------------------
=== P29-04-c1 내장 Promise 대기와 동기 이터레이터 변환 (2026-11-26) ===
현재 작업 번호: P29-04-c1 완료.
완료한 내용: await는 intrinsic PromiseResolve와 PerformPromiseThen을 호출한다. 비동기 래퍼의 동기 next 메서드를 한 번 읽고 done 뒤에 value를 읽으며, 이행 전 값이 거부되면 열린 이터레이터를 닫고 원래 오류를 전달한다.
변경 파일: PromiseBuiltins.java, PromiseCapability.java, PromiseInterop.java, AsyncIteratorHelper.java, IteratorHelper.java, ModernAsyncTest.java, ModernAsyncIteratorTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 734건 통과. Maven으로 생성한 엔진·브라우저 JAR을 클래스패스로 사용한 JRE 6u45 문서 모듈·Worker·AudioWorklet 54건 통과. sourcecheck 0 위반.
미해결 사항: Array.fromAsync의 입력 선택과 순차 소비(P29-04-c2).
다음 작업 번호: P29-04-c2.
-----------------------------------------------------------------------------------------------
=== P29-04-b TypedArray 역방향 탐색과 복사 (2026-11-26) ===
현재 작업 번호: P29-04-b 완료.
완료한 내용: TypedArray의 findLast, findLastIndex, toReversed, toSorted, with를 추가했다. 복사 메서드는 내장 요소 형식을 유지하고 원본의 사용자 정의 생성자를 조회하지 않는다. 버퍼 분리 뒤의 인덱스 조회와 값 변환 순서를 확인했다.
변경 파일: TypedArrayMethods.java, TypedArrayFactory.java, TypedArrayMethodsTest.java, BuiltinPropertiesTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 732건 통과. sourcecheck 0 위반.
미해결 사항: Array.fromAsync, Float16, 가변 ArrayBuffer 및 Uint8Array 인코딩(P29-04-c~f). 가변 버퍼의 메서드 경계는 P29-04-e에서 추가 검증한다.
다음 작업 번호: P29-04-c.
-----------------------------------------------------------------------------------------------
=== P29-04-a Array 역방향 탐색과 복사 (2026-11-26) ===
현재 작업 번호: P29-04-a 완료.
완료한 내용: findLast와 findLastIndex, toReversed, toSorted, toSpliced, with를 추가했다. 프로퍼티 읽기 순서, 희소 배열의 밀집 복사, 원본 constructor 미조회, 범위와 타입 오류 및 ES2026의 @@unscopables 목록을 검증했다.
변경 파일: ArrayMethods.java, ArrayMethodsTest.java, PropertyTableTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 730건 통과. sourcecheck 0 위반.
미해결 사항: TypedArray 복사·탐색, Array.fromAsync, Float16, 가변 ArrayBuffer, Uint8Array 인코딩(P29-04-b~f).
다음 작업 번호: P29-04-b.
-----------------------------------------------------------------------------------------------
=== P29-03-e3 AudioWorklet의 JSON 선취득 (2026-11-26) ===
현재 작업 번호: P29-03 완료.
완료한 내용: AudioWorklet에서 모듈 타입별로 그래프를 렐름 잠금 밖에서 미리 가져온다. JSON을 정적 의존성으로 링크하며 동적 import는 저장된 모듈이 있어도 TypeError로 거부한다. credentials: omit는 동일 오리진에서도 쿠키를 보내지 않는다.
변경 파일: ModuleGraphFetcher.java, WorkletScope.java, WorkletApi.java, ModuleSources.java, WorkerApi.java, JsRealm.java, ModuleRequest.java, Interpreter.java, ModuleRecord.java, AudioWorkletComponentTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: Maven의 AudioWorklet 필터 실행 62건 통과, 실시간 타이밍 1건 실패. 동일 JRE 6u45로 문서·AudioWorklet 집중 시험 16건 통과, 힙을 -Xms256m -Xmx512m으로 설정한 AudioWorklet 전체 63건 통과. sourcecheck 0 위반.
미해결 사항: 기본 힙의 그룹 실행에서 AudioWorkletRealtimeTest.testABusyWorkletDoesNotHoldTheRenderingThread의 최소 40 quantum 조건이 두 차례 실패(9, 20 quantum)했다. P29-04 이후 미완료.
다음 작업 번호: P29-04-a.
-----------------------------------------------------------------------------------------------
=== P29-03-e2 Worker의 JSON 모듈 (2026-11-26) ===
현재 작업 번호: P29-03-e2 완료.
완료한 내용: 일반 Worker에서 동적 import를, 모듈 Worker와 SharedWorker에서 정적·동적 의존성 로드를 연결했다. 모듈 Worker의 자격 증명 모드와 진입 요청의 동일 오리진 제한을 적용했다.
변경 파일: WorkerApi.java, WorkerScope.java, WorkerGlobals.java, PageRuntime.java, ModuleScriptSource.java, ModuleSources.java, HttpFetcher.java, RequestPurpose.java, WorkerErrorTest.java, WorkerMessagingTest.java, WorkerSharedTest.java, AGENTS.md, docs/progress/worker.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=Worker (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 브라우저 52건 통과. sourcecheck 0 위반.
미해결 사항: AudioWorklet의 타입별 모듈 선취득(P29-03-e3).
다음 작업 번호: P29-03-e3.
-----------------------------------------------------------------------------------------------
=== P29-03-e1 브라우저 문서의 JSON 모듈 (2026-11-26) ===
현재 작업 번호: P29-03-e1 완료.
완료한 내용: 문서 스크립트 로더가 모듈 타입별로 MIME을 검사하고 UTF-8로 읽는다. 캐시는 URL과 속성으로 구분하고, 같은 오리진 자격 증명 모드를 리디렉션의 각 구간에 적용한다.
변경 파일: PageRuntime.java, ModuleScriptSource.java, ModuleSources.java, PageScripts.java, ModuleScriptHttpTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=ModuleScript (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 브라우저 13건 통과. sourcecheck 0 위반.
미해결 사항: Worker와 AudioWorklet의 모듈 타입별 요청(P29-03-e2~e3).
다음 작업 번호: P29-03-e2.
-----------------------------------------------------------------------------------------------
=== P29-03-d 엔진의 JSON 합성 모듈 (2026-11-26) ===
현재 작업 번호: P29-03-d 완료.
완료한 내용: ModuleLoader.WithAttributes가 제공한 JSON 본문을 공통 JSON 파서로 읽고 default 하나만 내보낸다. 해석된 URL과 속성을 키로 삼아 모듈과 JSON 구문 오류를 공유한다. 미완성 순환 그래프의 재시도와 export * as 이름의 네임스페이스 연결도 수정했다.
변경 파일: ModuleLoader.java, ModuleRequest.java, ModuleRecord.java, ModuleAsyncEvaluation.java, Interpreter.java, JsonBuiltins.java, Parser.java, ProgramInfo.java, ModernDynamicImportTest.java, ModuleTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 727건 통과. sourcecheck 0 위반.
미해결 사항: 문서·Worker·AudioWorklet의 네트워크 요청과 MIME·CORS 검증(P29-03-e1~e3).
다음 작업 번호: P29-03-e1.
-----------------------------------------------------------------------------------------------
=== P29-03-c 동적 가져오기 옵션 (2026-11-26) ===
현재 작업 번호: P29-03-c 완료.
완료한 내용: 동적 import의 두 번째 인수와 후행 쉼표를 파싱한다. 옵션 객체의 with에서 열거 가능한 자체 문자열 키의 값만 읽고 호스트의 속성 제약을 확인한다. 인수 표현식의 예외는 동기 예외로 전달하며 지정자 문자열 변환과 속성 조회 중 오류부터 Promise를 거부한다.
변경 파일: ExpressionParser.java, AstDump.java, Expressions.java, Interpreter.java, ModuleRecord.java, ParserExpressionTest.java, ModernDynamicImportTest.java, AGENTS.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 724건 통과. sourcecheck 0 위반.
미해결 사항: type 속성에 따른 JSON 모듈 로드와 캐시, 브라우저 MIME·CORS 검사(P29-03-d~e).
다음 작업 번호: P29-03-d.
-----------------------------------------------------------------------------------------------
=== P29-03-b 정적 모듈 요청 속성 (2026-11-26) ===
현재 작업 번호: P29-03-b 완료.
완료한 내용: 정적 import와 재내보내기의 with 절을 파싱해 모듈 지정자와 문자열 속성을 요청 키에 보존한다. 중복 키와 문자열 구문 오류를 거부하고, 속성 순서와 무관하게 요청을 비교하며, 기존 지정자 목록을 유지한다.
변경 파일: ModuleRequest.java, ProgramInfo.java, Parser.java, ModuleRecord.java, ParserStatementTest.java, ModuleTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 722건 통과. sourcecheck 0 위반.
미해결 사항: 아직 로더가 처리하지 않는 속성은 가져오기 전에 거부한다. 동적 옵션과 JSON 모듈의 로더 연결은 P29-03-c~e에서 진행한다.
다음 작업 번호: P29-03-c.
-----------------------------------------------------------------------------------------------
=== P29-03-a Hashbang 주석 (2026-11-26) ===
현재 작업 번호: P29-03-a 완료.
완료한 내용: Script와 Module의 오프셋 0에 있는 해시뱅을 줄 주석처럼 읽는다. 이후 토큰의 줄과 열을 추적하고 eval 및 Function 생성자와 private 식별자에 미치는 영향을 검증했다.
변경 파일: Lexer.java, LexerTest.java, DynamicCodeTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 719건 통과. sourcecheck 0 위반.
미해결 사항: 정적·동적 가져오기 속성과 JSON 모듈 연결(P29-03-b~e).
다음 작업 번호: P29-03-b.
-----------------------------------------------------------------------------------------------
=== P29-02-h2b 프레임 WindowProxy와 메시지 출처 (2026-11-26) ===
현재 작업 번호: P29-02 완료.
완료한 내용: 창 참조를 프레임 브라우징 문맥에 연결했다. 참조를 유지한 채 이동하면 현재 문서 기준으로 오리진을 검사한다. 이동 중 이전 문서가 새 load 이벤트를 보내던 문제를 수정했다. 프레임 메시지는 호출 스크립트의 realm을 기준으로 보낸 창을 전달하므로 수신자는 event.source로 응답할 수 있다.
변경 파일: FrameContext.java, WindowProxy.java, FrameApi.java, CrossOriginWindow.java, WindowGlobals.java, PageScripts.java, MessagingApi.java, RealmExecution 및 인터프리터 실행 코드, FrameWindowTest.java, JsEngineBasicsTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, docs/ARCHITECTURE.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=FrameWindowTest (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 8건 통과. 제품 테스트 클래스패스로 JRE 6u45의 프레임·메시징·페이지·Worker·AudioWorklet 102건 통과. sourcecheck 0 위반.
미해결 사항: 전체 회귀의 Web Audio·Worker 다섯 실패는 개별 재실행에서도 재현되어 P22/P25 검증 기록에 남긴다. WindowProxy의 최상위 문서 교체 수명은 P29-10에서 호스트 경계와 함께 대조한다.
다음 작업 번호: P29-03-a.
-----------------------------------------------------------------------------------------------
=== P29-02-h2a 실행 중인 realm 식별 (2026-11-26) ===
현재 작업 번호: P29-02-h2a 완료.
완료한 내용: JavaScript 실행과 내장 함수 진입에서 실행 realm을 스레드에 지정하고 종료 때 복원한다. 서로 다른 realm의 꼬리 호출은 대상 인터프리터에서 실행한다. 일반·엄격 호출, 생성자, 제너레이터, 모듈 및 예외 이후 복원 상태를 직접 프로퍼티 접근으로 관찰했다.
변경 파일: RealmExecution.java, NativeFunction.java, 인터프리터·함수·모듈 실행 코드, JsEngineBasicsTest.java, AGENTS.md, 이 문서.
검증 결과: 변경 클래스를 JDK 6u45로 build/p29-02-h2a에 컴파일하고 TestRunner --filter ExecutingRealm을 JRE 6u45로 실행했다. 1건 통과, 실패 0건. sourcecheck 0 위반.
미해결 사항: 브라우저의 창 프록시 연결과 접근 검사(P29-02-h2b), P29-03~10.
다음 작업 번호: P29-02-h2b.
-----------------------------------------------------------------------------------------------
=== P29-02-h1 호스트 지정 전역 this 값 (2026-11-26) ===
현재 작업 번호: P29-02-h1 완료.
완료한 내용: JsRealm을 만들 때 호스트 전역 this 값을 지정할 수 있다. 일반 스크립트, eval과 비엄격 함수는 이 값을 사용한다. 전역 식별자와 선언을 처리하는 전역 객체는 각 realm에 속한다. 독립 실행과 모듈 최상위 this를 함께 검증했다.
변경 파일: JsRealm.java, GlobalBuiltins.java, Interpreter.java, JsEngineBasicsTest.java, AGENTS.md, 이 문서.
검증 결과: 바뀐 엔진 소스를 JDK 6u45 javac -encoding UTF-8 -source 1.6 -target 1.6으로 build/p29-02-h1에 컴파일하고 기존 엔진 빌드 경로보다 앞에 지정하여 TestRunner의 JsEngineBasicsTest를 JRE 6u45로 실행했다. 18건 통과, 실패 0건, 건너뜀 0건. sourcecheck 0 위반.
미해결 사항: P29-02-h2의 실제 브라우저 WindowProxy 연동과 P29-03~10.
다음 작업 번호: P29-02-h2.
-----------------------------------------------------------------------------------------------
=== P29-02-g2 Unicode 18.0.0 대소문자와 정규식 그룹 이름 (2026-11-26) ===
현재 작업 번호: P29-02-g 완료.
완료한 내용: 문자열의 기본 전체 대소문자 변환과 정규식의 단순 접기·레거시 정규형을 Unicode 18.0.0으로 갱신했다. 어말 시그마와 다중 코드 포인트 매핑을 검증했다. 정규식 그룹 이름의 Unicode 이스케이프를 플래그와 관계없이 처리한다.
변경 파일: UnicodeCase.java, UnicodeProperties.java, UnicodePropertyData.java, TextTransform.java, CaseFold.java, RegExpParser.java, Es2022RegExpTest.java, tools/unicodegen, AGENTS.md, docs/FEATURE_MATRIX.md, docs/ARCHITECTURE.md, docs/progress/es2026.md, 이 문서.
검증 결과: mvn -B -o verify의 JDK 6u45 엔진 단계 715건 통과, 실패 0건, 건너뜀 0건. 재생성 SHA-256 일치. 독립 엔진 JAR 1,102,421바이트. sourcecheck 0 위반.
미해결 사항: JRE에 위임한 String#normalize 판본 차이는 P29-10 대조에 남겼다. P29-02-h의 WindowProxy와 P29-03~10은 미완료이다.
다음 작업 번호: P29-02-h1.
-----------------------------------------------------------------------------------------------
=== P29-02-g1 Unicode 18.0.0 공통 분류와 정규식 속성 (2026-11-26) ===
현재 작업 번호: P29-02-g1 완료.
완료한 내용: UCD 18.0.0에서 생성한 표를 렉서와 정규식에 연결했다. 정확한 이름과 별칭, Unassigned/Unknown, Script_Extensions 기본값과 대체 범위, 이모지 속성 거부를 검증했다. 동일한 속성의 별칭에 범위 데이터를 공유하도록 생성했다.
변경 파일: JsChars.java, CharClass.java, UnicodeProperties.java, UnicodePropertyData.java, RegExpCharSet.java, LICENSE-unicode.txt, Es2022RegExpTest.java, tools/unicodegen, AGENTS.md, docs/FEATURE_MATRIX.md, docs/ARCHITECTURE.md, docs/progress/es2026.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 713건 통과, 실패 0건, 건너뜀 0건. UnicodeGen을 JDK 6u45로 두 번 실행해 같은 SHA-256을 확인했다. 독립 엔진 JAR은 1,102,629에서 1,082,342바이트로 줄었다. sourcecheck 0 위반.
미해결 사항: P29-02-g2 대소문자 데이터, P29-02-h WindowProxy, P29-03~10.
다음 작업 번호: P29-02-g2.
-----------------------------------------------------------------------------------------------
=== P29-02-f 실행 환경별 globalThis 기술자 (2026-11-26) ===
현재 작업 번호: P29-02-f 완료. P29-02-h에서 이동을 가로지르는 WindowProxy를 추적한다.
완료한 내용: 독립 엔진, 일반 페이지, 같은 오리진 iframe, 전용·공유 Worker, AudioWorklet의 globalThis 값과 기술자를 검증했다. 독립 엔진에서 globalThis 대입과 삭제 뒤에도 스크립트 최상위 this가 유지되는지 확인했다.
변경 파일: JsEngineBasicsTest.java, PageScriptsTest.java, FrameWindowTest.java, WorkerGlobalScopeTest.java, AudioWorkletModulesTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl browser -am test -Dtest.filter=testGlobalThis (JDK 6u45 컴파일·실행, Maven은 JDK 8u202) 엔진 1건과 브라우저 4건 통과, 실패 0건. sourcecheck 0 위반.
미해결 사항: FrameApi는 같은 오리진에 문서별 전역 객체를 직접 반환한다. WindowProxy가 문맥 이동 후에도 같은 객체여야 하는 범위를 P29-02-h로 분리했다. P29-02-g1/g2 및 P29-03~10도 열려 있다.
다음 작업 번호: P29-02-g1.
-----------------------------------------------------------------------------------------------
=== P29-02-e Array.prototype.sort의 비교와 쓰기·삭제 순서 (2026-11-26) ===
현재 작업 번호: P29-02-e 완료.
완료한 내용: 기본 정렬에서 비교할 때 두 값을 문자열로 변환하고, 정렬 후 남은 모든 인덱스에 삭제 연산을 적용한다. 희소·상속 프로퍼티를 포함한 프록시 연산 순서, 비교 함수나 문자열 변환 예외, 삭제 실패 전에 이미 반영된 쓰기를 검증했다.
변경 파일: ArrayMethods.java, ArraySorter.java, Es2022BuiltinsTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45로 컴파일·실행, Maven은 JDK 8u202) 709건 통과, 실패 0건, 건너뜀 0건. sourcecheck 0 위반.
미해결 사항: P29-02-f~g와 P29-03~10.
다음 작업 번호: P29-02-f.
-----------------------------------------------------------------------------------------------
=== P29-02-d for-in 속성 열거 (2026-11-26) ===
현재 작업 번호: P29-02-d 완료.
완료한 내용: for-in을 지연 이터레이터에 연결하여 자체 키와 자체 속성 기술자로 열거한다. 정수 키 순서, 프로토타입 가림, 심볼 제외 및 제너레이터 중단 중에 삭제한 키 처리를 검증했다. 프록시의 ownKeys와 getOwnPropertyDescriptor를 사용하며 has와 ES2015 enumerate 트랩은 for-in에서 호출하지 않는다.
변경 파일: EnumerateSupport.java, Interpreter.java, Statements.java, ControlFlowTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45로 컴파일·실행, Maven은 JDK 8u202) 707건 통과, 실패 0건, 건너뜀 0건. sourcecheck 0 위반.
미해결 사항: P29-02-e~g와 P29-03~10. ES2015 Reflect.enumerate 공개 진입점의 제거는 P29-09에 둔다.
다음 작업 번호: P29-02-e.
-----------------------------------------------------------------------------------------------
=== P29-02-c Function.prototype.toString 원문과 네이티브 표현 (2026-11-26) ===
현재 작업 번호: P29-02-c 완료.
완료한 내용: 정적 메서드의 원문이 static 수정자부터 시작하는 문제를 바로잡았다. 명시적 클래스 생성자의 원문 범위는 파싱 중에 정한다. 네이티브 함수는 공개 name 속성의 변경이나 접근자 호출 없이 최초 이름을 사용한다. 네이티브 구문에 맞지 않는 호스트 이름은 익명 형태로 표시한다.
변경 파일: ExpressionParser.java, Classes.java, JsFunction.java, NativeFunction.java, FunctionLib.java, FunctionTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45로 컴파일·실행, Maven은 JDK 8u202) 705건 통과, 실패 0건, 건너뜀 0건. sourcecheck 0 위반.
미해결 사항: P29-02-d~g와 P29-03~10.
다음 작업 번호: P29-02-d.
-----------------------------------------------------------------------------------------------
=== P29-02-b JSON 상위 집합 문자열과 JSON.stringify 서로게이트 (2026-11-26) ===
현재 작업 번호: P29-02-b 완료.
완료한 내용: 문자열 리터럴에 U+2028/U+2029를 그대로 보존하고 토큰 위치에 반영한다. CR/LF 거부와 이스케이프 줄 연속 처리를 검증했다. JSON.stringify는 문자열 값과 키의 고립 서로게이트만 이스케이프하고 유효한 쌍은 보존한다. JSON.parse 역변환을 확인했다.
변경 파일: Lexer.java, JsonBuiltins.java, LexerTest.java, JsonTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: mvn -B -o -pl engine test (JDK 6u45로 컴파일·실행, Maven은 JDK 8u202) 703건 통과, 실패 0건, 건너뜀 0건. sourcecheck 0 위반.
미해결 사항: P29-02-c~g와 P29-03~10. 이후 사용자 지정 순서에 따라 P27을 진행한다.
다음 작업 번호: P29-02-c.
-----------------------------------------------------------------------------------------------
=== P29-02-a 태그 템플릿의 realm별 객체 동일성 및 이스케이프 검증 (2026-11-26) ===
현재 작업 번호: P29-02-a 완료.
완료한 내용: 컴파일된 스크립트를 두 realm에서 번갈아 실행할 때 템플릿 객체가 바뀌는 문제를 고쳤다. 살아 있는 파싱 노드별 객체를 각 realm의 평가기에서 보관한다. 잘못된 이스케이프의 cooked/raw, 비태그 조기 오류, 조각별 값, 배열 동결 및 서로 다른 파싱 위치의 구분을 확인했다.
변경 파일: Expressions.java, Node.java, JsEngineBasicsTest.java, AGENTS.md, docs/FEATURE_MATRIX.md, 이 문서와 작업 로그.
검증 결과: engine\test.bat --filter JsEngineBasicsTest -o (JDK 6u45로 컴파일·실행, Maven은 JDK 8u202) 16건 통과, 실패 0건. sourcecheck 0 위반.
미해결 사항: P29-02-b~g와 P29-03~10. 사용자 지정 순서에 따라 P29 다음 P27을 진행하고 나머지는 AGENTS.md 순서로 확인한다.
다음 작업 번호: P29-02-b.
-----------------------------------------------------------------------------------------------
=== P29-01 ECMAScript 2026 기준 판본과 전체 격차·호환 목록 확정 (2026-11-25) ===
현재 작업 번호: P29-01 완료.
완료한 내용:
  1. 오프라인 정본 docs/es2026/(ECMA-262 17th edition, June 2026, 53,284줄, 1~29장·부속서 A~F)과 tools/webfetch(JRE 25.0.5.0.2)로 확인한 공식 스냅샷(https://tc39.es/ecma262/2026/ HTTP 200 7,530,216B ETag "6b0628b1-72e6e8", https://raw.githubusercontent.com/tc39/ecma262/es2026/spec.html HTTP 200 2,979,557B, https://262.ecma-international.org/ HTTP 403 무우회)을 docs/FEATURE_MATRIX.md 0절에 고정하고, 제13판(docs/es2022/) 대비 추가된 모든 문법 생성규칙 5개 영역과 전 장을 7.1~7.7절에 매핑했다.
  2. JDK 6u45(C:\Program Files\Java\jdk1.6.0_45)에서 현행 swingwebpanel-js.jar에 대해 44건의 실측 감사를 수행해 정확한 출발 상태를 확정했다:
     - ES2015 기반 중 숨은 격차: js.text.CharClass가 JRE 6 Character(Unicode 4.0)에 위임되어 Unicode 4.1+ 식별자를 거부함(정규식 \p{}는 Unicode 13.0 표라 불일치 → P29-02 통합), ES2016에서 제거된 Reflect.enumerate 잔존(→ P29-09/10 제거).
     - ES2016~ES2022 잔여분: 태그 템플릿 개정·캐싱(ESX-SYNTAX-2018)과 독립 JsRealm globalThis 기술자는 동작 확인(경계·다중 문맥 시험 P29-02), 문자열 생 U+2028/U+2029 허용과 JSON.stringify 고립 서로게이트 이스케이프는 미구현 확인(P29-02), SharedArrayBuffer/Atomics는 미구현(P29-05).
     - ES2023~ES2026(ES26-* 23행): Hashbang, Import Attributes·JSON 모듈, 배열/형식화 배열/Float16Array/Uint8Array Base64·Hex/가변 ArrayBuffer, Weak Symbol, groupBy/Set 7종/Map·WeakMap getOrInsert*/Iterator 헬퍼·concat, isWellFormed/정규식 /v·중복 그룹·인라인 수정자·escape, Promise.withResolvers·try/Error.isError(브라우저 DomExceptionObjects 오류 브랜드 연동 포함)/Math.sumPrecise/JSON.rawJSON·reviver context/Date 시간대 오프셋 연산의 구현 클래스와 검증 시험 계획을 연결했다.
     - 이전 판본 및 부속서 B·E·F(ES-COMPAT-* 3행): B.1.1·B.2·B.3.1~3.4 및 Annex E·F 핵심 항목 동작 확인, 비엄격 for(var x = init in obj)(B.3.5)와 함수 호출 좌변 런타임 ReferenceError(B.3.9) 미구현 확인(→ P29-09).
  3. ECMA-262 제17판 §2 Conformance의 조건부 적합성 조항 및 JRE 6 CLDR 부재·JAR 용량 제약을 근거로 전역 Intl 미제공을 명시적 예외 EXC-16으로 확정하고, 비-ECMA-402 기본 toLocaleString/localeCompare(정준 동치 포함) 준수 범위를 고정했다. 상세는 docs/progress/es2026.md에 기록했다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/FEATURE_MATRIX.md, docs/progress/es2026.md.
검증 결과: tools/webfetch(JRE 25) 스냅샷 HTTP 200 확인, JDK 6u45 엔진 실측 프로브 44건 실행 완료, 상단 보호 단락 무변경 git diff 확인, tools/sourcecheck 0 위반.
미해결 사항: P29-01에서 식별·고정한 코드 격차(P29-02~P29-10)는 순서대로 구현·검증한다.
다음 작업 번호: P29-02.
-----------------------------------------------------------------------------------------------
=== JavaScript 규격 목표 ES2026 상향과 작업 계획·순서 개편 (2026-11-25) ===
현재 작업 번호: ES2026 목표 상향에 따른 계획·순서 및 문서 개편 완료.
완료한 내용: 상단 "목표 - 지원 기능"이 ES2026 및 이전 버전 ES 호환으로 변경됨에 따라 AGENTS.md 개발 계획 전반과 진행 순서를 개편하고 P29(P29-01~10: ES2016~ES2022 잔여 항목, ES2023~ES2026 문법·내장 객체·이진 데이터·컬렉션·정규식·JSON 모듈, ES1~ES5.1 및 제17판 Annex B 하위 호환, 호스트·독립 엔진 경계와 적합성 표 확장)를 신설했다. 진행 순서는 P29(ES2026 완성) → P28-06~09(웹 API·완성된 실행기 기준 성능 최적화·NetstormJava 구동) → P27(postMessage) → P22 마무리로 재조정했다. docs/es2026(ECMA-262 제17판)과 docs/es2022를 전수 비교하여 docs/FEATURE_MATRIX.md(0절 판본, 7.5절 필수 승격, 7.6절 ES26-* 23행, 7.7절 ES-COMPAT-* 3행, 10·11·13절)와 ARCHITECTURE/API_CONTRACT/progress 문서를 갱신했다.
변경 파일: AGENTS.md, docs/PROGRESS.md, docs/FEATURE_MATRIX.md, docs/ARCHITECTURE.md, docs/API_CONTRACT.md, docs/progress/netstorm.md, docs/progress/es2015-conformance.md, docs/progress/README.md.
검증 결과: 문서만 변경했다. 상단 보호 단락("프로젝트 목표", "목표 - 지원 기능", "주의사항") 무변경 git diff 확인 및 tools/sourcecheck UTF-8·규칙 검사 통과.
미해결 사항: 상단 "목표 - 지원 기능" 안내 줄에 적힌 docs/es2022 표기는 보호 단락 규칙에 따라 수정하지 않고, 실제 제17판 오프라인 사본 경로인 docs/es2026/과 함께 개발 계획·기능 표에 안내했다. P29 구현 전이므로 ES26-* 행과 일부 ESX-* 잔여 행은 미구현/부분 구현 상태이다.
다음 작업 번호: P29-01.
-----------------------------------------------------------------------------------------------
=== P28-05 ES2022 현대 내장 객체 완료 (2026-11-25) ===
현재 작업 번호: P28-05 완료(P28-05-a~c).
완료한 내용: Object/Array/String/TypedArray/Symbol/Promise/Error 확장, Error cause/AggregateError, named group·lookbehind·/d·matchAll, Unicode 13 일반 범주·Script/Script_Extensions·이진 속성, WeakRef/FinalizationRegistry와 ES2019 안정 sort를 구현했다. Unicode 표는 tools/unicodegen(Java 6)이 생성하며 사용자 지시로 Emoji 13 속성은 EXC-15로 제외했다. Netstorm 원본 경로는 H:\Workspace\git\NetstormReborn\webpj\www로 정정했다.
변경 파일: engine js core/builtins/regexp와 시험·적합성 표, UnicodePropertyData 생성 소스, tools/unicodegen, AGENTS/README/ARCHITECTURE/FEATURE_MATRIX/netstorm, 이 문서.
검증 결과: P28 집중 `Es2022` 15 passed/0 failed, 기존+신규 RegExp 36 passed/0 failed(실제 실행 묶음에서 35개 표), WeakRef GC 수거 시험 3회 연속 통과, 전체 엔진 699 passed/0 failed, Java 6 source/target 컴파일과 JAR 경계 시험 통과, P28 변경 영역 sourcecheck 0 violation/101 files. `test.bat -pl browser -am`은 엔진 699/0 뒤 브라우저 3685 passed/1 failed/14 skipped였고 실패는 기존 시간 민감 `AudioDecodeServiceTest.testCloseDuringADecoding`; 해당 시험을 3회 반복 실행하면 모두 통과했다.
미해결 사항: Emoji 전용 정규식 속성은 EXC-15(의도적 제외). 브라우저 전체 실행의 단일 시간 민감 시험은 재현 실패 없이 3회 단독 통과했으나 3685/1 기록은 남겨 둔다.
다음 작업 번호: P28-06.
-----------------------------------------------------------------------------------------------
=== P28-05-a 현대 내장 객체 1차 묶음 (2026-11-25) ===
현재 작업 번호: P28-05-a 완료. P28-05는 계속 진행.
완료한 내용: Object.entries/values/fromEntries/getOwnPropertyDescriptors/hasOwn, Array.flat/flatMap/at, String.at/replaceAll/matchAll 표면, TypedArray.at, Promise.allSettled/any/finally, Symbol.description/asyncIterator/matchAll, Error cause와 AggregateError를 구현했다.
변경 파일: engine js WellKnownSymbols/ErrorKind와 corelib ObjectLib/SymbolLib/ErrorLib, stringarray ArrayMethods/StringBuiltins, typed TypedArrayMethods, meta PromiseBuiltins, Es2022BuiltinsTest, AGENTS.md, 이 문서.
검증 결과: `.\engine\test.bat --filter js.interp.Es2022BuiltinsTest` JDK 6u45: 6 passed/0 failed. engine package JDK 6 source/target 컴파일 성공.
미해결 사항: String/RegExp matchAll의 실제 @@matchAll iterator·named groups·d 플래그·lookbehind·Unicode properties, WeakRef/FinalizationRegistry와 P28-05 전체 회귀는 다음 작업.
다음 작업 번호: P28-05-b.
-----------------------------------------------------------------------------------------------
=== P28-04 BigInt 완료 (2026-11-25) ===
현재 작업 번호: P28-04 완료(P28-04-a~d).
완료한 내용: BigInt 원시값·연산·래퍼/BigInt 내장 객체, BigInt64Array/BigUint64Array/DataView BigInt 접근, JSON TypeError, 구조화 복제, java.math.BigInteger/JSR 223 왕복과 문서를 구현했다.
변경 파일: engine js core/interp/typed/datajson/embed/script와 시험, browser StructuredClone와 시험, AGENTS.md, README.md, docs/FEATURE_MATRIX.md, docs/progress/netstorm.md, 이 문서.
검증 결과: BigIntCore 5, BigIntTypedArray 4, JsEngineValues 11, JsScriptEngine 14, StructuredClone 16건 통과. 전체 엔진 684/0. 전체 브라우저 실행 3,687 passed/1 failed/12 skipped였고 실패는 실행마다 다른 기존 시간 의존 시험(MetaRefresh, Web Audio thread close) 한 건이었으며 둘 다 단독 재실행 통과. sourcecheck 0 violation/1,964 files. netstormparse 번들 3,283,377자·module 1,059·import 2,486·syntax/missing 0.
미해결 사항: 실제 Netstorm 번들 실행은 P28-05~08에서 계속한다.
다음 작업 번호: P28-05.
-----------------------------------------------------------------------------------------------
=== P28-04-c BigInt JSON·구조화 복제·Java 변환 (2026-11-25) ===
현재 작업 번호: P28-04-c 완료.
완료한 내용: JSON BigInt TypeError와 replacer 변환, StructuredClone의 BigInt 원시/래퍼/BigInt 형식화 배열 복제, java.math.BigInteger ↔ script BigInt와 javax.script 경계 변환을 구현했다.
변경 파일: engine JsonBuiltins/JavaValues/JsEngine와 embed/script 시험, browser StructuredClone/ClonedValue/StructuredCloneTest, BigIntCoreTest, AGENTS.md/이 문서.
검증 결과: BigIntCoreTest 5, JsEngineValuesTest 11, JsScriptEngineTest 14, StructuredCloneTest 16건 JRE 6u45 통과. sourcecheck 0 위반.
미해결 사항: P28-04-d 전체 엔진/브라우저 회귀·외부 번들 구문 검사·기능 표/문서 최종 갱신.
다음 작업 번호: P28-04-d.
-----------------------------------------------------------------------------------------------
=== P28-04-b BigInt 형식화 배열과 DataView (2026-11-25) ===
현재 작업 번호: P28-04-b 완료.
완료한 내용: BigInt64Array/BigUint64Array, 64비트 감싸기·엔디언·형식 변환, DataView get/setBigInt64/get/setBigUint64와 모든 typed-array 메서드의 BigInt 보존을 구현했다.
변경 파일: engine/src/main/java/.../js/builtins/typed/{ElementType,TypedArrayObject,TypedArrayMethods,TypedArrayFactory,TypedArrayIterator,DataViewLib,TypedArrayLib,package-info}, BigIntTypedArrayTest, BuiltinPropertiesTest, AGENTS.md/이 문서.
검증 결과: BigIntTypedArrayTest 4건과 형식화 배열·DataView 전체 86건 JRE 6u45 통과. sourcecheck 0 위반.
미해결 사항: JSON/구조화 복제/Java 변환(P28-04-c), 전체 문서·회귀(P28-04-d).
다음 작업 번호: P28-04-c.
-----------------------------------------------------------------------------------------------
=== P28-04-a BigInt 원시값·연산·내장 객체 (2026-11-25) ===
현재 작업 번호: P28-04-a 완료.
완료한 내용: JsBigInt/JsType.BIGINT, typeof, ToNumeric/ToBigInt, 산술·비트·시프트·비교·갱신 연산, BigInt 래퍼와 BigInt()/asIntN/asUintN/toString/valueOf를 구현했다.
변경 파일: engine/src/main/java/.../js/JsBigInt·JsType·JsValue·Js·Ops·JsRealm, parser/ExpressionParser, ast/AstDump, interp/Expressions, corelib/BigIntLib·CoreLibInstaller, BigIntCoreTest와 PropertyAttributesTest, AGENTS.md/이 문서.
검증 결과: 진행 중 작업의 집중 시험 BigIntCoreTest 4건, 핵심 속성 표 PropertyAttributesTest 4건, 기존 parser 40건 통과. 전체 엔진·최종 sourcecheck는 P28-04-d에서 다시 실행한다.
미해결 사항: BigInt64Array/DataView(P28-04-b), JSON/구조화 복제/Java 변환(P28-04-c), 전체 문서·회귀(P28-04-d).
다음 작업 번호: P28-04-b.
-----------------------------------------------------------------------------------------------
=== P28-03 ES2016~ES2022 실행 의미 완료 (2026-11-25) ===
현재 작업 번호: P28-03 완료(P28-03-a~f).
완료한 내용: Number 지수·spread/rest·optional/nullish·논리 대입, class field/private/static block, async function/await, async generator/yield*/for-await, dynamic import/import.meta/top-level await, 페이지 dispose와 실행 제한에서의 재개 중단을 구현했다. BigInt 실행 의미는 P28-04로 분리했다.
변경 파일: AGENTS.md(P28-03 완료), engine/src/main/java js·interp, browser PageScripts, ModernExpression/Class/Async/AsyncIterator/DynamicImport 시험과 PageDisposal/ModuleScript 시험, docs/FEATURE_MATRIX.md, 이 문서.
검증 결과: `test.bat -pl browser -am` JDK 6u45 엔진 675 passed/0 failed/0 skipped, 브라우저 3,688 passed/0 failed/12 skipped. sourcecheck 0 위반. netstormparse 번들 3,283,377자, module 1,059, import 2,486, syntax/missing 0.
미해결 사항: 실제 Netstorm 게임 실행은 P28-04의 BigInt와 P28-08 통합 구동에서 계속한다.
다음 작업 번호: P28-04.
-----------------------------------------------------------------------------------------------
=== P28-02 ES2016~ES2022 파서 완료 (2026-11-25) ===
현재 작업 번호: P28-02 완료(P28-02-a~f).
완료한 내용: P28-02-a~e의 문법 구현을 마쳤고 P28-02-f용 Java 6 도구 `tools/netstormparse`를 추가했다. 외부 Netstorm 번들 3,283,377 UTF-16 문자, `debug.html` inline module 1개, 현재 원본 모듈 1,059개, static import 2,486건을 자체 파서로 구문 오류 0·missing module 0으로 확인했다. 계획 당시 1,057개에서 원본이 두 파일 늘어난 현재 개수를 기록한다. 외부 검증 중 단항 위치의 await, await 뒤 async function IIFE 호출, 정규식 `/d` 플래그 어휘 인식의 실제 파서 결함을 고쳤다.
변경 파일: AGENTS.md(P28-02/f 완료), engine/src/main/java/.../ast·parser, engine/src/test/java/.../parser, tools/netstormparse/{AGENTS,README,build/run,src}, docs/ARCHITECTURE.md, docs/FEATURE_MATRIX.md, docs/progress/netstorm.md, 이 문서.
검증 결과: `engine\test.bat --filter js.parser` JDK 6u45 40 passed/0 failed/0 skipped. `tools/netstormparse/run.bat H:\Workspace\git\NetstormReborn\webpj\www` JRE 6u45 syntax-errors 0, missing-modules 0. 제품과 도구 모두 Java 6 source/target 컴파일.
미해결 사항: 파서는 완료되었지만 async/optional chain/class field/BigInt 등의 실행 의미는 P28-03~05, 정규식 `/d`의 indices 결과는 P28-05이다.
다음 작업 번호: P28-03.
-----------------------------------------------------------------------------------------------
=== P28-01 ECMAScript 2022 기준 판본과 대상 목록 확정 (2026-11-25) ===
현재 작업 번호: P28-01 완료.
완료한 내용: ECMA-262 제13판(ECMAScript 2022, June 2022)을 P28 기준 판본으로 고정했다. 기능 표 7.5절을 ES2016~ES2022의 문법/실행 의미/내장 객체 행으로 다시 나누고 각 행에 NetstormJava 번들 사용 횟수나 사용 여부를 적었다. ES2023 이후 기능은 ESX-OUT-2023+로 분리했다. `**` 구문 오류와 이름 있는 정규식 캡처의 `groups`/`$<name>` 미구현 판정을 명시적으로 유지했다. NetstormReborn 원본 소스 위치를 사용자 제공 경로 `H:\Workspace\git\NetstormReborn\webpj\www`로 정정했다.
변경 파일: AGENTS.md(P28-01 완료 표시), docs/FEATURE_MATRIX.md(0절 판본 표, 7.5절 ESX 목록), docs/progress/netstorm.md(경로와 8절 판본 조회 기록), 이 문서.
검증 결과: 저장소의 [`docs/es2022`](es2022/) 오프라인 규격서 서문에서 제13판과 ES2016~ES2022 추가 기능 목록을 확인했다. `tools/webfetch`를 JRE 25.0.5.0.2로 실행해 공식 HTML/PDF URL은 모두 HTTP 403임을 확인했고(User-Agent 우회 안 함), TC39 공식 저장소 `es2022/spec.html`은 HTTP 200, 2,657,094바이트, ETag ffa4eed67e5c1aeee0f8bd4740f43a1ade7a8f0345195ac3b267ac110f7ef11a로 조회했다. 정정한 Netstorm 원본 경로와 `dist/netstorm.bundle.js`(3,445,839바이트)가 실제로 존재함을 확인했다. 문서 변경만 수행했다.
미해결 사항: P28-02부터 실제 렉서/파서 구현과 시험이 필요하다. ECMA 공식 URL은 계속 접근 제한되므로 직접 조회 성공 여부는 다음 조회에서도 장담하지 않는다.
다음 작업 번호: P28-02.
-----------------------------------------------------------------------------------------------
=== NetstormJava 게임 구동 점검과 P28 계획 추가 (2026-11-24) ===
현재 작업 번호: P28 계획 추가 완료. P28-01은 위 2026-11-25 기록에서 완료했다.
완료한 내용: 사용자 프로젝트 NetstormJava(`H:\Workspace\eclipse photon\NetstormJava`, `setPage("classpath://www/index.html")`)의 구동 오류를 JDK 7u80과 JDK 6u45에서 재현했다. 오류는 `classpath://www/dist/netstorm.bundle.js:1:782 Uncaught Invalid or unexpected token`이고, 원인은 ES2022 private 메서드 `#e`이다. 번들(webpack, 변환 없음)이 쓰는 ES2016~ES2022 문법을 집계했고, 엔진 단독과 실제 페이지에서 기능별로 판정했다(엔진 언어 판정 49개 중 14개 통과). 웹 API는 대부분 동작했고, 없는 것은 `addEventListener`의 `signal`, `ReadableStream`, `navigator.clipboard`, `Blob`/`FileReader`/`createObjectURL` 중 일부였다. 계획 P28(P28-01~09)을 AGENTS.md에 추가했고, 기능 표 7.5절에 `ESX-*` 행을 만들었다. ES-EXPR 행의 `**` 검증 완료 표기는 실제와 달라 바로잡았다.
변경 파일: AGENTS.md(P22-16 메모, 공통 사항 제목, P28, 중간 실행 목표 표), docs/FEATURE_MATRIX.md(ES-EXPR, 7.5절), docs/progress/netstorm.md(새 문서), 이 문서.
검증 결과: 문서만 변경했다. 판정에 쓴 임시 프로그램(헤드리스 페이지 실행기, 엔진 기능 판정기, acorn 집계 스크립트)은 저장소 밖의 세션 임시 디렉터리에서 실행했다. 재현 조건과 결과는 netstorm.md 1~4절에 있다.
미해결 사항: 사용자 지시로 첫 오류 뒤의 실행(그리기·소리·입력·성능)과 `debug.html` 경로는 확인하지 않았다(P28-08). `blob:` 주소 정책은 사용자 결정이 필요하다(P28-06).
다음 작업 번호: P27-01(기존 순서). P28은 P27에 의존하지 않으므로 사용자가 지시하면 P28-01부터 먼저 진행한다.
-----------------------------------------------------------------------------------------------
=== Maven Central 배포 설정 보완 (2026-11-24) ===
현재 작업 번호: P23 후속 배포 확인.
완료한 내용: release 프로필을 적용하는 Central 배포 명령과 업로드 없이 서명된 번들을 만드는 옵션을 문서화했다. Central 플러그인은 0.12.0을 사용한다.
변경 파일: pom.xml, README.md, docs/progress/maven.md, 이 문서.
검증 결과: 기본 배포 플러그인의 저장소 누락 오류를 재현했다. release 프로필의 로컬 번들 생성, 세 모듈의 GPG 서명 10개, JAR 시험 7건을 확인했다.
미해결 사항: 실제 Portal 토큰과 게시 계정으로 수행하는 Central 게시.
다음 작업 번호: P27-01.
-----------------------------------------------------------------------------------------------
=== Maven 전환 완료 (2026-11-24) ===
현재 작업 번호: P23-02~07 완료.
완료한 내용: Maven 부모 POM과 엔진·브라우저·예제 모듈을 연결했다. JDK 6 빌드와 자체 시험, 기존 제품 JAR 세 개, 배포 프로필을 연결했다.
변경 파일: pom.xml과 모듈 POM, Maven 표준 소스·리소스 디렉터리, 실행 스크립트, 도구의 경로 설정, README와 설계·진행 문서.
검증 결과: Windows에서 Maven 3.8.8/JDK 8u202로 mvn -o verify 실행. JDK 6u45 회귀 시험 4,334건 통과, 실패 0건, 선택 Opus 벡터 12건 건너뜀. 기존 JAR 세 개와 항목·MANIFEST 일치, 모든 클래스 major 50.
미해결 사항: 선택 Opus 원본 벡터가 있는 환경에서는 해당 12건을 추가로 실행할 수 있다. release 프로필은 소스·Javadoc 생성까지 검증했다.
다음 작업 번호: P27-01.
-----------------------------------------------------------------------------------------------
=== 이전 Maven 1단계 점검 (2026-11-24) ===
현재 작업 번호: P23 Maven 설정 1단계(`ceef525`) 점검. P23-01 완료, P23-02~07 미완료.
환경: Maven 3.8.8이 JDK 8u202로 실행된다. JDK 6u45도 설치되어 있고 사용자 toolchains.xml은 없다.
검증 결과: 커밋의 깨끗한 복사본에서 Maven validate는 성공했고 test와 package는 엔진 클래스 누락으로 컴파일에서 실패했다. 기존 JDK 6 스크립트의 JAR 관련 시험 7건은 통과했다.
다음 작업 번호: 기존 순서대로 P27-01. Maven 전환 재개 시 P23-02부터 진행한다.
-----------------------------------------------------------------------------------------------
=== 이전 요약 (2026-11-22 밤) ===
현재 작업 번호: P25(Web Audio)·P24(콘솔 이벤트)·P26(엔진 분리) 완료, P23-01(Maven 도입 방식 결정) 완료. **2026-11-22 사용자 요청으로 P27(Java 호스트와 페이지 스크립트 간 메시지 통신, `postMessage`/`message` 이벤트)을 계획에 추가했고 P23(Maven 전환)보다 먼저 한다.** 다음 작업은 P27-01(계약 확정; 기본안은 AGENTS.md P27, 계약 초안은 `docs/API_CONTRACT.md` 5.22)이다. P23-02(Maven 표준 구조 전환)는 P27 뒤에 하며 이 PC 에 `mvn` 이 없어 막혀 있다.
이 날(2026-11-22)에 끝낸 것: P24 전부, P26 전부(`engine/` 분리, `js.embed`, `javax.script` 제공자, JAR 셋), P25-01~06, P25-08(Web Audio: 그래프 엔진, 노드 전부, 디코딩, JavaScript 바인딩, 실시간 출력, `<audio>` 연결, `ScriptProcessorNode`, AudioWorklet, 실제 Chromium 156 과의 비교 시험), P23-01. 마지막 전체 회귀(JDK 6u45, `BUILD_DIR=build sh test.sh`): 4331 통과/1 실패/14 건너뜀(실패 `XhrTest.testTimeout` 은 시험을 고쳐 8회 연속 통과한 뒤 병합; 건너뜀 14건은 선택적 Opus 원본 벡터 12건과 Java Sound 믹서가 필요한 2건).
미해결 사항(AGENTS.md 의 `[ ]`):
  - AI 가 다음에 할 것: P27-01~06(Java 호스트 메시지. 계획과 계약 초안만 있고 코드는 없다; 기능 표 API-30 은 `미구현`).
  - 사람이 해야 하는 것: P25-07, P18-08, P22-10, P22-07(소리가 나는 장치가 있는 PC 에서 실제 소리 청취와 JRE 6 실제 실행 확인; `docs/progress/media-play.md` 미확인 표에 항목이 있다), P18-11(P18-08 뒤).
  - Maven 설치가 필요한 것: P23-02~07(Maven 3.9 이상을 JDK 8 로 실행, `~/.m2/toolchains.xml` 에 JDK 6u45 정의; 절차는 `docs/progress/maven.md` 5절).
  - 마지막에 할 것: P22-15(이 인수인계), P22-16(요구사항 최종 대조; 위 항목들이 끝나야 체크).
빌드/시험: `build.sh`/`test.sh`(엔진 단계 + 브라우저 단계, 시험 JVM 은 `-XX:MaxPermSize=256m`), 소규모는 `scripts/pkgtest.sh`(JavaScript/컴포넌트 시험은 소스 패키지에 `js dom html css net storage core content layout render download media @root`). 소스 규칙 검사 `sh tools/sourcecheck/run.sh <경로>`. 회귀가 전체에서만 가끔 실패하는 시험은 단독으로 3~6회 돌려 확인하고 시간 의존 구조면 고친다(이 PC 는 다른 프로그램이 함께 돌아 시간 시험이 흔들린다).
저장소 상태: `main`(HEAD `20261122-020`, P27 계획 추가), 미병합 브랜치 없음(작업자 worktree 브랜치 `worktree-agent-*` 는 모두 `main` 에 병합되었고 지워도 된다), push 는 하지 않았다.
-----------------------------------------------------------------------------------------------
현재 작업 번호: 2026-11-20 사용자 요청으로 AGENTS.md 개발 계획에 P23~P26 을 추가했다(구현은 시작하지 않음). 그 전 상태는 아래 "2026-11-19 재개 세션" 절.
완료한 내용:
  - 2026-11-20 계획 추가(문서만): P23 Maven 프로젝트 전환, P24 콘솔 출력 이벤트(console.log/console.error 리스너 통지), P25 Web Audio API, P26 JavaScript 엔진 분리와 Java Scripting API(javax.script) 지원. 진행 순서는 P23 → P26. P22-16 에 "P23~P26 도 끝나야 전체 개발 완료" 메모, "중간 실행 목표" 표에 행 추가. 상단 세 단락(프로젝트 목표/목표 - 지원 기능/주의사항)은 고치지 않았다.
  - 2026-11-20 주 패키지를 `swingwebpanel` 에서 `org.duckdns.hjow.swingwebpanel` 로 변경했다(소스 경로 `src/org/duckdns/hjow/swingwebpanel`). 자세한 내용과 미병합 브랜치에 미치는 영향은 아래 "2026-11-20 주 패키지명 변경" 절. 전체 회귀 3752 통과/0 실패/12 건너뜀(JDK 6u45).
  - CSS-L 마무리와 병합: JRE 의 Lucida 글꼴로 만든 시험 자료(WOFF2 네 개, Brotli 스트림 하나)를 지우고 브랜치 이력에서도 지운 뒤(filter-branch) 시험을 합성 글꼴과 시험 때 JRE 글꼴 변환으로 바꿨다. 병합 뒤 전체 3644 통과/0 실패/14 건너뜀.
  - MEDIA-D 마무리와 병합: MP3 탐색의 비트 저장소 사전 해독(WIP 수정이 실제로 필요함을 확인), 탐색 시험의 위치 계산 결함 수정, media-matrix 11절 작성. 병합 회귀 3658 íµê³¼/1 ì¤í¨(FontDisplayIntegrationTest.testOptionalFontThatArrivesAtOnceIsUsed ìê° ì´ê³¼, ë¨ë ì¬ì¤í 4/4 íµê³¼)/14 ê±´ëë.
  - P10-08-g 구현(font-display block 기간의 보이지 않는 텍스트와 기간 끝 다시 그리기), P10-08-e 보강(독립 인코더 fontTools 의 WOFF2 세 개). AGENTS 에서 P10-08-d/e/f/g 체크, P10-08-h(남은 CSS 항목) 신설.
  - FEATURE_MATRIX 13절 개수표 재집계, ARCHITECTURE 에 CSS-L 구성과 tools/brotlidict.
변경 파일: `git log` 의 20261119 커밋들.
검증 결과: 최종 전체 회귀(JDK 6u45, P10-08-g 와 MEDIA-D 를 모두 포함한 master) 3668 íµê³¼/0 ì¤í¨/14 ê±´ëë. 건너뜀은 선택적 Opus 원본 벡터 12건과 Java Sound 믹서가 필요한 실제 오디오 라인 시험 2건.
미해결 사항: 남은 `[ ]`: P10-08-h(와 상위 P10-08), P11-02/P11-10(한글 IME, 사람), P18-08(소리 청취, 사람), P18-11(P18 마지막 항목이라 P18-08 뒤에), P22-07/10/15/16(마무리). 미병합 브랜치 없음. 보존 WIP 브랜치: `wip/cssi-page-unverified`(지워도 됨), `wip/frames-forms-unverified`.
다음 작업 번호: P10-08-h(남은 CSS 항목을 구현하거나 근거 있는 예외로 확정) → P22-07/10/15/16 마무리 문서. 사람이 할 일은 "2026-11-19 재개 세션" 3번.
  (2026-11-20 갱신) AGENTS.md 기준으로 P10-08-h, P11-02, P11-10 은 이미 체크되어 있다. 남은 `[ ]` 는 P18-08, P18-11, P22-07/10/15/16 과 새 P23~P26 이다. 사람이 확인해야 하는 항목을 빼면 AI 가 진행할 수 있는 첫 항목은 P23-01(Maven 도입 방식 조사·결정)이다.
  (2026-11-22 갱신) **사용자 지시로 진행 순서를 바꿨다: P23(Maven 전환)은 최대한 나중으로 미룬다.** 순서는 P24 → P25 → P26 → P23(마지막)이며, 그 전까지 현재 `src`/`tests/src` 구조와 `build.sh`/`test.sh` 를 쓴다. 이 PC 에는 Maven 이 없고 사용자가 직접 설치하겠다고 했다(P23 을 시작할 때 `mvn` 이 PATH 에 있는지 먼저 확인하고 없으면 사용자에게 요청한다). P26 은 Maven 없이 `engine/` 디렉터리 + 기존 스크립트로 분리하고 P23 에서 그 디렉터리를 Maven 모듈로 옮긴다(`docs/progress/briefs/engine.md`).
  (2026-11-22) **P24 완료**(아래 작업 로그). 다음: P25(Web Audio)와 P26(엔진 분리)을 작업자 두 명이 병렬로(`docs/progress/briefs/webaudio.md`, `engine.md`), 조정자는 병합·전체 회귀를 맡는다.
  (2026-11-22) **P26 완료·main 병합**(커밋 `20261122-200`~`204`, 엔진 작업자). 엔진을 `engine/` 으로 분리하고(`engine/src`, `engine/tests`, `engine/resources`) 독립 API `js.embed`, `javax.script` 제공자 `js.script`, JAR 세 개를 만들었다. **빌드/시험 구조가 바뀌었다**: `build.sh|bat` 는 엔진→브라우저→합친 클래스 순서로 빌드하고 `test.sh|bat` 는 엔진 단계(엔진 클래스만, headless)와 브라우저 단계를 차례로 돌려 `=== TOTAL (engine + browser): ... ===` 를 출력한다. 엔진 소스 경로는 `src/.../js/{*.java,ast,parser,interp,builtins,date,num,regexp,text}` → `engine/src/...` (브라우저는 `js.host/dom/worker` 만 `src` 에 남음). 전체 회귀(조정자가 직접 재실행, JDK 6u45): **3823 통과/0 실패/14 건너뜀**(엔진 648 + 브라우저 3175). 상세 `docs/progress/engine.md`.
  (2026-11-22) **P25 A1 병합**(그래프 엔진·AudioParam·1차 노드, 커밋 `20261122-100`~`109`, `media/webaudio`). AGENTS 에서 P25-01, P25-03 체크, P25-02/04 는 미완료 유지(실시간 오디오 스레드는 C, 남은 노드는 A2). 진행 중 작업자 2명: **A2**(WaveShaper/Convolver/DynamicsCompressor/Analyser/Panner·HRTF/MediaElementAudioSource, 커밋 번호 110~139, `tools/hrtfgen` 추가 예정)와 **B**(AudioBuffer 마무리·`decodeAudioData` 순수 Java 쪽·리샘플러·비동기 디코딩 서비스, 140~169). 이후 C(JavaScript 바인딩·실시간 출력·`ScriptProcessorNode`), D(AudioWorklet·검증) → P23.
  (2026-11-22) **P25 B 병합**(`20261122-140`~`147`, `media/webaudio/decode`·`AudioBuffer`): 조정자 전체 회귀 **4005 통과/0 실패/14 건너뜀**(JDK 6u45). 이 시점 main = aad54f2 + 문서 커밋. B 작업자는 이어서 **B2**(P18 디코더에 원래 채널 수·float 정밀도 선택 경로 추가, 잘린 파일은 디코딩한 만큼 돌려주는 관대 정책; 커밋 148~)를 진행 중이고 A2 는 `tools/hrtfgen` 까지 커밋했다. P25-05 는 JavaScript 노출(C 단계)이 남아 미완료.
  (2026-11-22) **P25 A2 병합**(`20261122-110`~`117`, 나머지 노드): 조정자 전체 회귀 **4097 통과/0 실패/14 건너뜀**(JDK 6u45). main = fc209dc + 문서 커밋. 남은 것: B2(진행 중), C1(JavaScript 바인딩), C2(실시간 출력·`ScriptProcessorNode`·`<audio>` 어댑터·수명), D(AudioWorklet·검증). P25-04 체크는 C2 의 `<audio>` 어댑터 뒤.
  (2026-11-22) **P25 B2 병합**(`20261122-148`~`155`, P18 디코더 아홉 개의 넓은 경로 + 관대 손상 정책): 아래 로그 참조. 진행 중: **C1**(JavaScript 바인딩·OfflineAudioContext·decodeAudioData, 커밋 번호 170~199).
  (2026-11-22) **P25 C1 병합**(`20261122-170`~`175`): 전체 회귀 **4186 통과/0 실패/14 건너뜀**(JDK 6u45, 시험 안정화 뒤). AGENTS 에서 **P25-05 체크**. 진행 중: C2a 완료·회귀 중(실시간 출력 구동기, `ScriptProcessorNode` 엔진 노드, 커밋 300~303), 다음은 **C2b**(JS 연결: `OutputRenderDriver` 로 교체, `createScriptProcessor`, `createMediaElementSource` `<audio>` 어댑터, 수명)와 D(AudioWorklet·검증).
  (2026-11-22) **P25 C2a 병합**(`20261122-300`~`303`, 전체 회귀 4231/0/14)과 **C2b 병합**(`20261122-330`~`335`): 전체 회귀 **4270 통과/0 실패/14 건너뜀**. AGENTS 에서 P25-02, **P25-04 체크**. 남은 P25: P25-06(AudioWorklet, D1 작업자 진행 중, 커밋 번호 360~389), P25-07(실제 소리 장치 청취 확인, 사람), P25-08(최종 검증과 문서, D2). 그 뒤 P23(Maven, `mvn` 설치 필요).
  (2026-11-22) **P25 D1 병합**(`20261122-360`~`369`, AudioWorklet)과 **P25-08 체크**: **P25 의 남은 `[ ]` 는 P25-07 하나**(실제 소리 장치 출력과 청취 확인, 사람이 소리 장치가 있는 PC 에서; 코드와 자동 검증은 끝남). 전체 회귀 4331/1/14(실패는 P25 와 무관한 `XhrTest.testTimeout`, 고쳐서 8회 연속 통과 뒤 병합). P25-08 정리 문서 `docs/progress/webaudio-verify.md`, 실제 Chromium 156 과의 비교(`ChromeReferenceTest`) 결과는 아래 작업 로그. 다음: P23(Maven; `mvn` 설치 필요), 그 뒤 P22-15(인수인계)/P22-16(최종 대조).
```

## 2026-11-20 주 패키지명 변경: `swingwebpanel` → `org.duckdns.hjow.swingwebpanel`

사용자 요청으로 주 패키지명을 바꿨다. 기능 변경은 없고 이동과 이름 치환만 했다. 작업 번호가 있는 계획 항목이 아니므로 체크 상태는 바꾸지 않았다.

### 1. 한 일
- **디렉터리 이동**(`git mv`, 1857 파일이 rename 으로 잡힘): `src/swingwebpanel`, `tests/src/swingwebpanel`, `examples/src/swingwebpanel`, `tests/resources/swingwebpanel`, `examples/resources/swingwebpanel` 를 각각 `.../org/duckdns/hjow/swingwebpanel` 로 옮겼다. 클래스패스 자료(`tests/resources`, `examples/resources` 의 옛 `swingwebpanel/` 아래)도 같은 이유로 새 경로로 옮겼다.
- **내용 치환**(텍스트 파일 1783 개를 검사해 1779 개 변경): `package`/`import`/완전한 이름/Javadoc `{@link}`/`Class.forName` 문자열/`--filter` 문자열의 `swingwebpanel.` → `org.duckdns.hjow.swingwebpanel.`, 경로 문자열(`src/swingwebpanel`, `classpath://swingwebpanel/…`, `/swingwebpanel/js/…`, JAR 항목 이름 검사 `swingwebpanel/`) → `org/duckdns/hjow/swingwebpanel/`. 대상은 제품/시험/예제 소스, build.sh·bat, test.sh·bat, examples/run.*, scripts/*, tools/*(`UiCheck` 의 import 와 코드 생성기 `BrotliDict`/`EntityGen`/`VoGen` 이 내보내는 `package` 줄 포함), 모든 문서다.
- **바꾸지 않은 것**(패키지명이 아님): User-Agent 기본값과 시험의 기대값 `swingwebpanel/1.0`(AGENTS.md 목표 절이 정한 값), `swingwebpanel.jar`(JAR 이름), 스레드 이름 `swingwebpanel-…`, 임시 디렉터리 `<tmp>/swingwebpanel/localstorage-…`, 시스템 속성 `swingwebpanel.opus.vectors*`, WOFF2 시험 메타데이터의 `swingwebpanel.woff2.test`, `tools/webfetch` 의 UA `swingwebpanel-webfetch/1.0`.
- **문서**: AGENTS.md 는 "개발 계획" 절의 P01-01, P02-01, P07-07-b-3, P09-08-b 네 줄만 바꿨고(P01-01 에 변경 사실과 유지한 이름 메모 추가) "프로젝트 목표/목표 - 지원 기능/주의사항" 단락은 그대로다. README.md 사용법에 `import org.duckdns.hjow.swingwebpanel.SwingWebPanel;` 와 이전 이름에서 바뀌었다는 안내를 넣었다. ARCHITECTURE.md 의 구성 그림/패키지 표를 새 이름으로 고쳤다.
- 이동 중 `git mv src/swingwebpanel …` 가 "Permission denied" 로 한 번에 옮겨지지 않아 하위 항목을 하나씩 옮겼다(원인 불명, 다른 JVM/편집기가 디렉터리 핸들을 쥔 것으로 추정; 최종 결과는 동일).

### 2. 검증(JDK 6u45, 실제 실행)
- `sh test.sh`: 제품 빌드, 시험 컴파일, 전체 실행 **3752 통과 / 0 실패 / 12 건너뜀**(651 초). 이름 변경 전 master 의 마지막 기록(3752/0/12)과 같다. 건너뜀은 선택적 Opus 원본 벡터 12건이다. 실패 사례에서 실행기가 종료 코드 1 을 내는 자체 점검도 통과.
- 제품 JAR(`build/swingwebpanel.jar`): 항목 3280 개가 모두 `org/duckdns/hjow/swingwebpanel/` 와 `META-INF` 아래에 있고 옛 `swingwebpanel/` 항목이 없다. 진입 클래스의 class 파일 major 버전 50.
- `tools/sourcecheck`(인코딩, 금지 API, 영/한 Javadoc, 반복문 주석): 2796 파일 **0 위반**(문서 수정 뒤 다시 실행해도 같음).
- 예제: `sh examples/run.sh BlankPageExample --smoke`, `StaticPageExample --smoke`(페이지 `classpath://org/duckdns/hjow/swingwebpanel/examples/pages/index.html` 표시, renderedHeight=942), `examples\run.bat BlankPageExample --smoke`(Windows cmd) 모두 smoke OK.
- 도구 컴파일: `tools/{uicheck,brotlidict,entitygen,vogen,webfetch,sourcecheck}` 모두 JDK 6 으로 빌드 성공.
- 확인하지 못한 것: `test.bat`/`build.bat` 전체 실행(스크립트는 클래스 이름만 바뀌었고 `examples/run.bat` 으로 같은 형태를 확인), 실제 Swing 창 조작(`tools/uicheck` 실행)은 이번에 다시 하지 않았다.

### 3. 미병합 브랜치 세 개도 새 패키지로 옮겼다(같은 날 이어서 처리, commit 20261120-002~004)
master 에 병합하지 않은 브랜치 세 개는 옛 경로(`src/swingwebpanel/...`)와 옛 `package` 줄을 쓰고 있어, 그대로 두면 브랜치가 새로 만든 파일이 옛 경로에 놓이고 옛 패키지를 선언해 컴파일되지 않는다. 브랜치마다 가장 알맞은 방식으로 옮겼다.

| 브랜치 | 방식 | 결과 |
| --- | --- | --- |
| `worktree-agent-a3f9075cc7e969e4f`(`.claude/worktrees/agent-a3f9075cc7e969e4f`, P18-08 MEDIA-E 3 커밋) | master 를 병합(`merge.directoryRenames=true`). 이 브랜치가 새로 만든 파일 7개(제품 6, 시험 1)는 새 경로로 옮기고 `package`/`import` 를 같은 규칙으로 치환 | 병합 commit 20261120-004, 충돌 0. master 가 이 브랜치의 조상이라 `git merge --ff-only` 로 반영할 수 있다. master 대비 변경은 MEDIA-E 의 13개 파일뿐. 전체 회귀(JDK 6u45) **3757 통과 / 0 실패 / 12 건너뜀**(master 3752 + 이 브랜치의 새 시험 5) |
| `wip/cssi-page-unverified` | 브랜치 위에 이동·치환 commit 하나(20261120-002). master 내용은 섞지 않음 | JDK 6u45 로 제품과 시험이 컴파일된다(시험은 실행하지 않음) |
| `wip/frames-forms-unverified` | 같음(20261120-003) | 같음 |

왜 WIP 두 개에는 master 를 병합하지 않았나: 이름과 무관하게 master 와 실제로 갈라져 있다. 옛 tip 과 master 의 병합 충돌이 cssi 17건, frames 45건이다(master 가 이후에 같은 파일을 계속 고쳤고, frames 의 `FrameContext` 등은 master 에도 이미 있어 add/add 이다). 어느 쪽 구현을 택할지 정하는 일이라 임의로 해소하지 않았다. 이름 변경 commit 을 얹으면 cssi 의 충돌 수가 17건에서 74건으로 늘어난다(master 가 먼저 같은 `import` 줄을 바꿔 생기는 잡음). 그래서 이 두 브랜치는 `git merge master` 보다 필요한 변경만 골라 master 위에서 다시 적용하는 편이 낫다.

주의: 내용 치환 규칙(Perl)은 한 번만 적용한다. 옛 경로를 설명하는 문장도 새 경로로 바꾸기 때문에, 이 브랜치에서 두 번째로 돌렸을 때 이 절이 망가져 병합 commit 에서 master 의 원본으로 되돌렸다. 작업을 위해 만든 임시 worktree(`.claude/worktrees/port-cssi`, `port-frames`)는 끝난 뒤 지웠다.

### 4. 한계
- 호환용 옛 이름 클래스(`swingwebpanel.SwingWebPanel` 위임 클래스)는 만들지 않았다. 이 컴포넌트를 쓰던 코드는 `import` 를 바꿔야 한다.
- `docs/progress/*.md` 와 이 문서의 과거 기록 안의 경로와 클래스 이름도 기계적으로 새 이름으로 바꿨다. 그 기록이 적힌 당시에는 옛 경로였다. `--filter swingwebpanel` 처럼 부분 문자열인 시험 필터는 새 이름에도 들어 있어 그대로 유효하다.

## 2026-11-19 재개 세션 (조정자 혼자, 작업자 없음)

### 1. 한 일
- **CSS-L(P10-08-d)**: WIP 954 를 마무리했다. `Woff2Test` 의 실제 글꼴 시험을 둘로 나눴다(저장소의 합성 글꼴 기준 자료 `testReferenceFilesDecodeToTheSyntheticFont`, 시험 때 실행 중인 JRE 의 Lucida 세 글꼴을 `Woff2Builder` 로 바꿔 비교하는 `testJreFontsDecodeToTheOriginal`), `WebFontTest`/`WebFontIntegrationTest` 는 JRE 글꼴을 시험 때 WOFF2 로 바꿔 쓴다(없으면 건너뜀). 생성 스크립트 둘을 다시 실행하면 저장소의 자료와 바이트 단위로 같음을 확인했다. **Lucida 파생 파일 6개를 브랜치 이력에서 지웠다**(인수인계에 적힌 명령은 `woff2/` 디렉터리 전체를 지워 새 합성 자료까지 없앴을 것이므로 파일 6개만 지정했다). master 를 병합(속성 id 312~315 충돌 없음)한 뒤 전체 회귀 3644 통과/0 실패/14 건너뜀, master 빨리 감기(`.git` 소유자 문제로 `git fetch .` 대신 `git update-ref` 로 ff 만 확인하고 옮김). 기록: `docs/progress/cssg.md` 32.10~32.12.
- **WOFF2 독립 인코더(P10-08-e 보강)**: 임시 가상 환경에서 fontTools 4.68.0 + brotli 1.2.1 로 합성 글꼴을 세 가지로 인코딩해 시험 자료로 넣었다(`synthetic-fonttools-{xf,glyf,null}.woff2`, `generation/make-woff2-fonttools.py`). 우리 디코더가 그 파일들을 원본 합성 글꼴로 풀어 낸다(시각 필드 둘만 fontTools 가 바꿈). cssg 32.12.
- **MEDIA-D(P18-11)**: WIP 568 의 `Mp3Source.prerollStart`(작은 VBR 프레임 뒤에서 비트 저장소를 채울 만큼 앞에서부터 해독)가 맞음을 확인했다(옛 코드로는 `mp3_v2_44100_st_gap` 의 23152 프레임 탐색이 순차와 다름, SNR 12.8 dB). 시험의 새 탐색 위치 `frames*3/4+1100` 이 짧은 자료에서 끝을 넘던 결함(`NegativeArraySizeException`)을 고쳤다. `docs/progress/media-matrix.md` 11절(자료 117개+거부 4개, 허용 오차와 근거, 고친 결함 12가지, 미확인, P18-11 판단)을 썼다. 병합 회귀 3658 íµê³¼/1 ì¤í¨(FontDisplayIntegrationTest.testOptionalFontThatArrivesAtOnceIsUsed ìê° ì´ê³¼, ë¨ë ì¬ì¤í 4/4 íµê³¼)/14 ê±´ëë.
- **P10-08-g**: `font-display` 의 block 기간(`auto`/`block` 3초, `fallback`/`optional` 100ms, `swap` 없음)에 웹 글꼴을 기다리는 텍스트를 대체 글꼴 자리만 차지하고 그리지 않으며, 기간이 끝나면 페이지가 스스로 다시 렌더링한다. cssg 33절. 시험 `FontBlockPaintTest` 5, `FontBlockIntegrationTest` 3.
- **문서**: AGENTS P10-08-d/e/f/g 체크와 P10-08-h 신설, FEATURE_MATRIX 13절 재집계(집계 규칙은 13절 첫 문장), ARCHITECTURE(CSS-L 구성, `tools/brotlidict`).

### 2. P18-11 판단
기록 작업(형식별 입력, 기대 PCM/화소, 실패 사례)은 이미지·오디오 모두 끝났고 비디오 예외를 뺀 대상 표에 미구현 행이 없다. 그러나 P18-11 은 P18 의 마지막 항목이라 "단계의 마지막 완료 항목은 그 단계의 모든 작업과 검증이 끝나야 체크" 규칙에 따라 **P18-08(소리를 귀로 확인, 사람 필요)이 닫힐 때까지 체크하지 않는다**(media-matrix 11.7).

### 3. 사람이 해야 하는 것(자동으로 할 수 없음)
- 한글 IME 입력·조합·삭제와 포커스 이동(P11-02, P11-10, P20-06): `examples/run.sh EditingExample` 등.
- 오디오를 실제 스피커로 듣기(P18-08, P22-07, P22-10): 이 PC 의 JRE 6 Java Sound 믹서로 재생되는지와 소리.
- 실제 키보드 Tab/입력란, 클립보드 서식 붙여넣기(P11-08, P20-06), 다운로드 팝업의 `JFileChooser` 조작(REQ-04).
- 실제 Swing 창 눈 확인 목록에 더할 것: `resize` 핸들 끌기, 세로쓰기 강조점, `filter: url(#id)`, WOFF2 글꼴 페이지, `position-try-fallbacks` 로 뒤집힌 상자, `font-display: block` 의 깜빡임 없는 표시(cssg 32.8 의 6번, 33.3).

### 4. 다음 할 일(권장 순서)
1. P10-08-h: cssg 32.7 의 남은 항목(`cross-fade()`/`element()`, `::file-selector-button`/`::backdrop`/`::highlight()`, `@font-feature-values`, `contain-intrinsic-*`, Motion Path 의 남은 부분, `element.animate()`)을 기능 표의 판본과 대조해 구현하거나 근거 있는 예외로 확정한다. 끝나면 P10-08 과 P10 을 닫을 수 있는지 본다.
2. P22-07/10: `docs/progress/uicheck.md` 와 media-matrix 8절을 바탕으로 자동 검증과 실제 확인을 나눈 표를 최종 정리한다(사람 확인 결과가 오면 반영).
3. P22-15/16: 위가 끝나고 사람 확인이 반영되면 최종 인수인계와 요구사항 대응표 최종 대조.

### 5. 알아 둘 것
- **커밋 메시지는 AGENTS.md 규칙대로 한 줄**이다(도구가 권하는 `Co-Authored-By` 줄을 붙이지 않는다; 사용자 규칙이 우선).
- 이 저장소의 `.git` 은 Administrators 소유라 `git fetch .` 같은 로컬 원격 조작이 `safe.directory` 오류로 실패한다. 빨리 감기는 `git merge-base --is-ancestor` 확인 뒤 `git update-ref refs/heads/master <새> <옛>` 로 한다(또는 master 를 체크아웃한 상태에서 `git merge --ff-only`).
- 바쁜 컴퓨터에서 첫 페이지의 확정까지 수 초~20초 걸릴 수 있다(전체 회귀를 같이 돌릴 때 관찰). 시간에 민감한 시험은 그 상태에서 판정하지 말고 단독으로 다시 돌린다: `FrameLifecycleTest`, `WorkerLifecycleTest`, `PendingNavigationIntegrationTest`, `MediaElementsTest`, `ScriptLoadingTest`, `XhrTest.testTimeout`, `CanvasTextStyleTest.testKerning`, 그리고 `FontDisplayIntegrationTest.testOptionalFontThatArrivesAtOnceIsUsed`(700KB 글꼴이 100ms 안에 와야 함; 이번 MEDIA-D 병합 회귀에서 60초 시간 초과, 단독 재실행 4/4 통과).
- fontTools 는 시험 자료 생성 때만 쓴다(`python -m venv` 의 임시 환경, 저장소에 넣지 않음).

## 인수인계(과거 기록): 2026-11-17~18 중단 시점 — 2026-11-19 재개 세션이 이 절의 재개 절차 1~4 를 처리했다

### 0. 중단 시점 (2026-11-18, 사용자 요청: "작업 잠시 멈춰야 해 — 모두 중단하고 인수인계 작성, git 커밋 후 중단")

**멈춘 것**: 백그라운드 작업자 둘(CSS-L, MEDIA-D)을 `TaskStop` 으로 멈췄고, 그들이 돌리던 JDK 6 전체 회귀 java 프로세스도 종료했다(이 PC 의 `java.exe` 가 0 개인 것을 확인). 두 worktree 의 미커밋 작업은 **WIP 커밋으로 보존**했다(아래 표). master 는 깨끗하다(미커밋 없음), push 하지 않았다(사용자 몫).

**master 상태**: 마지막 코드 병합은 MEDIA-C(`5e9c5dd`, P18-03 체크, 통합 전체 3542 통과/0 실패/12 건너뜀). 이 세션(2026-11-17 오후~2026-11-18)에 master 로 들어간 것: CANVAS(P20-05/-b 체크), WEBAPI-B/C(P11-01, P20-13 체크), CSS-I/J/K(P10-08-a~c 체크), MEDIA-B/C(P18-03 체크), MEDIA-A 문서 반영(P18-01/02/10 체크), `tools/uicheck`(P09-08-b-2/P09-08-b/P09-08 체크, REQ-01 검증 완료, REQ-04 근거 보강), 결함 수정 둘(깨진 이미지 대체 상자의 긴 주소 줄바꿈 `DisplayCommands.Placeholder.wrapLine`, 다운로드 팝업 "Size:" 줄 갱신 `SwingDownloadDialog`). 마지막으로 master 전체를 돌린 회귀는 MEDIA-C 병합 상태이며 그 뒤 master 에는 문서 커밋뿐이다.

**미병합 브랜치 둘(둘 다 worktree 에 있고 커밋되어 있다)**

| 작업자 | 브랜치와 위치 | 상태 |
| --- | --- | --- |
| CSS-L (P10-08-d) | `worktree-agent-a6f38b8e380c3ad12`, `.claude/worktrees/agent-a6f38b8e380c3ad12`, 마지막 커밋 `75cde31`(954 WIP) | 커밋 940~953 은 완료·시험됨: `resize` 핸들, `shape-outside` 이미지 모양, SVG 요소 참조(`filter`/`clip-path`/`mask` 의 `url(#id)`), 세로쓰기 `text-emphasis`, 다단 `box-decoration-break: clone`, `calc()` 안 `anchor()`·암묵 앵커, `font-display` 기간 모델(block 기간의 보이지 않는 텍스트 제외), **Brotli 디코더(RFC 7932)와 WOFF2 디코더**(`media.font.{Brotli,BrotliData,Woff2}`, 도구 `tools/brotlidict`), `@position-try` 규칙·`position-try-fallbacks/order`·`position-try`·`position-visibility`·`anchor-scope`·`anchor-center`. 그 브랜치의 마지막 전체 회귀(952 기준): 3626 통과/1 실패/14 건너뜀(실패 `CanvasTextStyleTest.testKerning` 은 단독 재실행에서 통과하는 간헐 실패). **954 는 미완성 WIP 이며 이 브랜치의 일부 시험은 지금 깨져 있다**(아래 라이선스 정리 도중에 멈춤). 새 CSS 속성 id: `position-try-fallbacks` 312, `position-try-order` 313, `position-visibility` 314, `anchor-scope` 315(`Prop.COUNT` 315; master 의 마지막 id 는 `image-orientation` 311 이라 충돌하지 않을 것이다). 규칙 종류 `CssRule.POSITION_TRY_RULE` 106. 자세한 것은 `docs/progress/cssg.md` 32절. |
| MEDIA-D (P18-11) | `worktree-agent-a3245f3d8aed5ed68`, `.claude/worktrees/agent-a3245f3d8aed5ed68`, 마지막 커밋 `b1264bf`(568 WIP) | 오디오 디코더를 이 PC 의 ffmpeg 가 만든 참조 파일과 참조 PCM 으로 비교(`tests/resources/media/audio/**` + `generation/`, 시험 `media.audio.reference.ReferenceDecodeTest`). 이 과정에서 실제 인코더 파일에서만 드러나는 결함을 고쳤다(커밋 561~567): MP3 MPEG-2.5 8 kHz 짧은 블록 경계, AAC 샘플링 주파수 인덱스 12·채널 구성 11/12/14, Vorbis/Opus 다채널 섞기 순서, WAV RF64/BW64, AIFF-C `ima4` 추가, AAC 손상 블록의 예외 대신 무음 처리, 손상 사본 시험, 거부해야 하는 형식 시험 자료 4개. **WIP 568 에는 검증하지 않은 수정이 들어 있다**: `Mp3Source`(갭리스), `AiffDecoder`, `WavDecoder`, `make_audio_fixtures.py`, 참조 자료 재생성(`mp3_v2_44100_st_gap.mp3` 등), 문서 일부. **`docs/progress/media-matrix.md` 의 MEDIA-D 절(11절)과 "조정자 요청"은 아직 쓰지 않았다.** 마지막 전체 회귀 결과는 없다(작업자가 돌리던 것을 중단시켰다). |

**재개 절차(권장 순서)**
1. `git status`, `git log --oneline -5`, `git worktree list` 로 위 상태를 확인한다. 전체 회귀는 병합할 때마다 그 worktree 에서 `BUILD_DIR=build/coord sh test.sh > build/coord-full.log`(약 9~10 분, 백그라운드)로 돌린다. 충돌 표시 확인: `grep -rln '^<<<<<<<' src tests docs AGENTS.md tools`.
2. **CSS-L 마무리(먼저, 라이선스 문제)**: CSS-L 은 JRE 에 든 **Lucida 글꼴(Bigelow & Holmes, Java 용으로만 허락된 글꼴)을 변환한 파일을 저장소에 넣었다**(`tests/resources/org/duckdns/hjow/swingwebpanel/media/font/woff2/Lucida*.woff2` 4개와 `brotli/font-LucidaBrightDemiBold.br`·`.txt`). 954 WIP 는 그것들을 지우고 시험을 "시험 시간에 JRE 의 `java.home/lib/fonts/*.ttf` 를 읽어 `Woff2Builder`(시험용 Java 인코더)로 WOFF2 를 만들어 쓰기"로 바꾸다 중단되었다. 해야 할 일: `BrotliTest`(큰 입력은 글꼴이 아닌 합성/클래스 바이트 자료로), `Woff2Test`, `WebFontTest`, `WebFontIntegrationTest` 가 삭제된 파일을 더는 참조하지 않게 바꾸고 JDK 6u45 로 다시 돌리며, `cssg.md` 32.5 와 기능 표의 "저장소에 둔 Lucida WOFF2" 문구를 바로잡는다. **병합 전에 브랜치 이력에서 그 파일들을 지워야 한다**(미푸시이므로 가능): 그 worktree 의 작업을 모두 커밋한 상태에서 `git filter-branch -f --index-filter 'git rm -r --cached --ignore-unmatch -q tests/resources/org/duckdns/hjow/swingwebpanel/media/font/woff2 tests/resources/org/duckdns/hjow/swingwebpanel/media/font/brotli/font-LucidaBrightDemiBold.br tests/resources/org/duckdns/hjow/swingwebpanel/media/font/brotli/font-LucidaBrightDemiBold.txt' f37c11a..HEAD` 후 `git update-ref -d refs/original/refs/heads/worktree-agent-a6f38b8e380c3ad12`. (이 방식은 uicheck 스크린샷 정리 때 이미 한 번 썼다.) 그 다음 master 를 병합하고(`image-orientation` 311 이후에 312~315 가 붙었으므로 속성 id 충돌은 없을 것이다) 전체 회귀 → 기능 표/ARCHITECTURE/AGENTS 반영: ARCHITECTURE 에 `media.font.{Brotli,BrotliData,Woff2}`, `tools/brotlidict`, `layout.{Resizing,FloatShapes}`, `media.image.svg.SvgReference`, `layout.TextEmphasis`(세로쓰기), PositionTry 계열, `css.cssom.CSSPositionTryRule` 를 적고, AGENTS 의 P10-08-d 를 하위로 나눠(권장: `P10-08-d` 로 resize/shape-outside/SVG 참조/세로쓰기 text-emphasis/multicol clone/anchor 확장 완료 체크, `P10-08-e` WOFF2 체크, `P10-08-f` `position-try-*` 체크, `P10-08-g` `font-display` block 기간의 보이지 않는 텍스트 미구현으로 남김). `cssg.md` 32.7 의 체크 후보 판단을 읽고 P10-08 상위 항목은 **g 가 끝나거나 근거 있는 예외로 확정된 뒤** 체크한다.
3. **MEDIA-D 마무리**: 그 worktree 에서 WIP 568 의 변경(MP3 갭리스 `Mp3Source`, `AiffDecoder`, `WavDecoder`, 생성 스크립트와 자료 재생성)이 맞는지 `scripts/pkgtest.sh md "js dom html css net storage core content layout render download media @root" "js core render @root layout content download dom html css net storage media" --filter org.duckdns.hjow.swingwebpanel.media.audio` 로 확인한다(`ReferenceDecodeTest` 포함). 틀리면 WIP 변경을 줄이고 위 561~567 까지만 병합해도 된다. 그 뒤 `docs/progress/media-matrix.md` 에 MEDIA-D 절(11절)과 3절 표의 "시험용 인코더 기준" 표현 정정을 쓴다(형식별로 어떤 인코더/파일/참조로 어떤 오차까지 확인했는지, 확인하지 못한 것, **허용 오차와 근거**). 전체 회귀 후 병합하고, 새 정적 상태가 있으면 `core.StaticStateAuditTest` 의 REVIEWED 에 이유와 함께 추가한다. P18-11 은 보고를 읽고 판단한다(이미지 쪽은 대상 표에 미구현이 없다; P18-08 은 소리 청취가 사람 몫이라 체크 불가; 비디오 예외를 뺀 대상 표 전체 판정이 남는다).
4. **기능 표 13절 개수표 재집계**: 13절의 "축별 대조" 표와 "축별로 남은 행"을 현재 값으로 다시 센다. 행을 `|` 로 나눌 때 백틱 안의 `|` 를 건너뛰고, 상태 칸은 열 수가 표마다 달라 뒤에서부터 "검증 완료/부분 구현/미구현/예외" 로 시작하는 칸을 찾으며, 축은 ID 접두사로 정한다(ES→JavaScript 언어, DOM·HEI·WEB→DOM, UI·EVT→DOM 이벤트, HTML·LEG→HTML 표시, CSS→CSS 표시, IMG·AUD·VID→미디어, API·REQ·NET·STO·CNT→공개 API와 프로토콜). 2026-11-18 오후(CSS-K·MEDIA-B 병합 뒤 CSS-L/MEDIA-D 전)의 집계: ES 33/3/0/0, DOM 28/18/0/0, DOM 이벤트 5/8/0/0, HTML 표시 18/17/0/1, CSS 표시 14/32/0/0, 미디어 18/3/0/1, 공개 API 54/1/0/1(부분 구현 REQ-04 하나). 그 뒤 REQ-01 이 검증 완료가 되었고 MEDIA-C/CSS-L/MEDIA-D 가 행을 고쳤으므로 다시 세어야 한다(집계 스크립트는 `build/` 아래 임시 파일이라 저장소에 없다 — 위 규칙으로 다시 쓴다; 한글을 명령행 인수로 넘기지 말 것).
5. **P22 마무리**: P22-07(JRE 6 실제 실행: 이 PC 의 JRE 6 Java Sound 믹서는 3 개로 확인했으나 소리 청취는 사람 몫이라 미체크), P22-10(자동 검증/실제 확인의 구분 기록: `docs/progress/uicheck.md` 에 표가 있다. 한글 IME·소리·`JFileChooser` 가 사람 몫이라 미체크), P22-15(최종 인수인계), P22-16(요구사항 대응표 최종 대조: 기능 표 10절의 각 행이 구현·검증 사례에 연결되어 있고 `REQ-04` 같은 부분 구현 행이 정직한지 확인). 모든 선행 단계가 닫히기 전에는 체크하지 않는다.
6. **작업자는 한 번에 2명 이하**(사용자 지시, 메모리 규칙 `background-agent-limit`)이고 병합은 보고가 오는 대로 한다(`merge-workers-promptly`). 작업자 브리프의 공통 규칙은 `docs/progress/briefs/common.md`(거기 적힌 "최대 3명"은 2명으로 읽는다). 작업자 시작 명령/브리프 예는 이 세션의 `Agent` 호출(`isolation: worktree`, 커밋 번호 대역 지정, `AGENTS.md`/`PROGRESS.md`/`ARCHITECTURE.md`/`API_CONTRACT.md`/`scripts` 수정 금지)과 같다.

**알아 둘 것(이 세션에서 새로 알게 된 것)**
- 이 PC 에는 ffmpeg(libaom/libdav1d/librav1e/libsvtav1/libmp3lame/libvorbis/libopus 등)와 Node.js v26(`zlib.brotliCompressSync`)가 이미 있어 시험 자료(기준 스트림·참조 PCM·Brotli 스트림) 생성에 쓸 수 있다(내려받기 불필요; 제품·시험 실행에는 필요 없고 생성한 자료와 기대 값을 커밋한다). Python 에는 fontTools/brotli 가 없다.
- JRE 6u45 가 일부 문자(히브리어 등)를 글자 배치 API(`Font.layoutGlyphVector`/`TextLayout`)에 주면 `fontmanager.dll` 접근 위반으로 JVM 이 죽는 일이 있다. 전체 회귀에서 한두 번 간헐적으로 났고(`SvgDecoderTest.testTextInk` 에서 한 번) 같은 시험은 단독으로 통과했다. `hs_err_pid*.log` 는 `.gitignore` 대상이다.
- worktree 를 지울 때: 현재 디렉터리가 그 안이면 Windows 가 지우지 못한다(`Permission denied`). 다른 곳으로 옮긴 뒤 `git worktree remove -f -f <경로>` 와 `rm -rf <경로>`, `git worktree prune`.
- 실제 Swing 창 확인은 `tools/uicheck`(`tools/uicheck/AGENTS.md`): `--example`/`--window`/`--press`/`--click`/`--wheel`/`--dialogshot`/`--shot` 등. 스크린샷은 창 내용 영역만 찍는다(다른 창의 내용이 섞여 개인 정보가 저장소에 들어가는 것을 막기 위해). 다운로드 팝업 스크린샷은 사용자 계정 경로가 보여 저장소에 넣지 않았다.
- 한글을 perl 스크립트에 명령행 인수나 환경 변수로 넘기지 말 것(인코딩이 깨진다; 이번에 AGENTS.md 에서 한 번 발생해 고쳤다).

### 1. 저장소 상태
- 브랜치 `master`, 마지막 커밋 `20261117-060`(이 인수인계 커밋은 061). push 하지 않았다(사용자 몫).
- JDK 6: `C:\Program Files\Java\jdk1.6.0_45`(`JAVA6_HOME`). 제품 검증은 JDK 6 으로만 한다.
- 마지막 **전체** 회귀는 LAYOUT-F 병합 직후(스냅샷 `lfmerge`) 2405 통과/0 실패였다. 그 뒤 커밋 057(PageResources 종료 경쟁 수정), 058(전환/애니메이션 이벤트 스크립트 노출), 059(FEATURE_MATRIX), 060(a/area URL 유틸리티)은 `PageResourcesTest`, `AnimationIntegrationTest`, `css` 148건, `js.dom` 35건만 돌렸다. **새 세션의 첫 일은 전체 회귀이다**: `sh scripts/snaptest.sh full "src tests" "js dom html css net storage core content layout render download media @root" "js dom html css net storage core content layout render download media testing @root"` 를 백그라운드로 돌리고(10분 안팎) 결과 파일의 마지막 `===` 줄을 본다. 소스 규칙 점검은 `sh tools/sourcecheck/run.sh`(기본 경로 전체, 0 위반이어야 함).
- 제품 JAR: `./build.sh` → `build/swingwebpanel.jar`. 예제는 `examples/run.sh <클래스> --smoke`.

### 2. 작업자 (2026-11-18: CSS-L, MEDIA-D 실행 중; CSS-I, WEBAPI, CANVAS, MEDIA, WEBAPI-B, CANVAS-B, CSS-J, WEBAPI-C, MEDIA-B, CSS-K, MEDIA-C 는 병합 완료)

병합이 끝난 작업자(OPUS, FRAMES, WORKER, CSS-G, TEXTSEL, LEGACY, CSS-H, CSSOM, EDIT, CSS-I)의 worktree 는 지웠다. 현재 실행 중인 작업자(브리프와 규칙은 시작 때의 프롬프트에 있고 `docs/progress/briefs/` 가 보조 자료):

| 작업자 | 일 | 시작점 | 커밋 번호 대역 | 기록 |
| --- | --- | --- | --- | --- |
| MEDIA-D | P18-11: 오디오 디코더(WAV/AIFF/AU/MP3/AAC/Vorbis/Opus/FLAC)를 이 PC 의 ffmpeg 로 만든 참조 파일·참조 PCM 과 비교(시험용 인코더 기준만으로는 약함), 대상 표 최종 대조 | master(MEDIA-C 병합 뒤) | 560~ | `docs/progress/media-matrix.md` |
| CSS-L | P10-08-d: 세로쓰기 `text-emphasis`, `resize` 핸들, `shape-outside` 이미지 모양, SVG 요소 참조 `filter`/`clip-path`/`mask`, `anchor()` 확장, WOFF2(Brotli)·`font-display`, 다단 `box-decoration-break: clone` | master(CSS-K 병합 뒤) | 940~ | `docs/progress/cssg.md` |

작업자는 `git worktree list` 에서 `.claude/worktrees/agent-*` 로 찾는다(브랜치 `worktree-agent-<id>`). 작업자 보고는 모델 출력이다. **병합은 보고가 오는 대로 바로 한다**(사용자 요청): 해당 worktree 에서 `git rebase master`(충돌은 의미를 보고 양쪽을 합친다 — 같은 파일을 여러 작업자가 고쳤으면 병합 커밋 한 번이 낫다; 충돌 표시가 남은 채 `rebase --continue` 하지 않도록 `grep -rn '^<<<<<<<'` 로 확인; 마지막 커밋이 "WIP 미검증"이면 `wip/*` 브랜치로 빼고 `git reset --hard HEAD~1`) → 그 worktree 에서 `sh test.sh`(전체 회귀, 10분 이상; 컴파일 오류가 나면 병합 때문에 생긴 의미 충돌) → 실패는 단독 재실행으로 간헐 여부 판단 → master 에서 `git merge --ff-only <브랜치>` → 문서 반영(AGENTS 체크) → worktree 제거(`git worktree remove -f -f`). 여러 브랜치를 한 줄로 쌓아 회귀를 한 번만 돌릴 수도 있다. 동시 작업자는 **2명 이하**(사용자 지시 2026-11-17: 실행 중이던 CSS-I·WEBAPI·CANVAS 가 끝난 뒤부터 적용; 메모리 규칙 `background-agent-limit`), 병합은 즉시(`merge-workers-promptly`). 앞으로 시작할 작업자 후보: CSS-I(P10-08 남은 것: `@page`(`wip/cssi-page-unverified`), `backdrop-filter`, `text-emphasis` 등), MEDIA(P18-08/10 오디오 재생 나머지, P18-03 AVIF 인터 프레임), UIEVENTS(PointerEvent, 페이지 수명 이벤트 pageshow/pagehide/beforeunload/visibilitychange, `isComposing`), CANVAS(P20-05-b).

### 3. 열린 계획 항목(AGENTS.md 에서 `[ ]`)과 막힌 이유
- **작업자 진행 중**: LEGACY, TEXTSEL, CSS-H(위 2절). 병합 완료: P18-07(Opus), P20-09-b(WORKER), P20-02 의 구현(FRAMES; 체크는 시간 민감 시험 재확인 뒤), P10-08 의 일부(CSS-G). P22-09 의 프레임 부분은 아직.
- **P20-01**(HTML 요소 인터페이스): 이 세션에서 28개 인터페이스, 표 객체 모델, document 멤버, a/area URL 유틸리티를 했다. 남은 것: `HTMLMapElement.areas`, `HTMLDialogElement.show/showModal/close/returnValue`, `HTMLTrackElement.readyState/track`, `HTMLObjectElement.form/contentDocument`(설계 초안은 이 세션에서 작성했으나 시험 전이라 저장소에 넣지 않았다: 요소 상태 멤버를 `js/dom` 의 새 클래스에서 `defineAccessor`/`defineBuiltin` 으로 연결하면 된다), `document.elementFromPoint`, `rowSpan` 기본값 1(`uint1` 비슷한 새 반영 형식), 항목 단위 점검표(`docs/progress/htmlifaces-audit.md` 갱신).
- **P10-08**: 미구현 CSS 모듈 목록은 `docs/progress/layout-f.md` 의 표(`filter`, `mix-blend-mode`, `mask`, `shape-outside`, 논리 속성, `break-*`, `@layer`/`@container`, `::selection`/`::placeholder`, `@counter-style` 등). 새 작업자("CSS-G") 후보.
- **P11-01/02/08/10**: 텍스트 선택, 캐럿, 복사/붙여넣기, 페이지 확대(P11-08)와 실제 AWT 입력·한글 IME 확인(사람 필요). 선택/확대는 새 작업자("TEXTSEL") 후보.
- **P20-03**(Range 화면 좌표는 요소 단위 근사), **P20-05-b**(OffscreenCanvas, ImageBitmap, filter 등과 `crossorigin` 이미지의 `Origin`), **P20-06**(드래그/드롭, contenteditable, 데이터 전달), **P20-10**(WebSocket 등 스킴 정책 기록), **P20-11/12**(문서 모드·프레임·SVG/MathML 혼합 검증과 축별 대조).
- **P18-01/02/03/08/10/11**: 미디어 점검(AVIF 는 인트라 프레임만이라 P18-03 은 열림), 오디오 컨트롤 막대 조작과 상태(P18-08), 실제 장치 청취(사람 필요).
- **P15-08-c-2**(`<a download>`와 폼 제출): 구현과 시험(`LinkDownloadIntegrationTest`, `FormNavigationIntegrationTest`)은 있으나 AGENTS.md 체크가 빠져 있다 — 근거를 확인한 뒤 체크 가능성이 높다. P15-08/P15-08-c 상위도 확인한다.
- **사람이 필요한 것**: P09-08-b-2(실제 Swing 창), P11-02/10(IME), P22-07(오디오 장치 청취), P22-10(자동 검증과 실제 확인 구분 기록). 이 PC 의 JRE 6 Java Sound 는 믹서 0개라 소리를 낼 수 없다.
- **마무리**: P22-14(FEATURE_MATRIX 갱신), P22-15(PROGRESS 인수인계), P22-16(요구사항 대응표 최종 대조)은 모든 단계가 끝난 뒤.

### 4. 알려진 한계와 관찰(새로 알게 된 것)
- JRE 6u45 는 TLS 1.0 만 지원해 요즘 HTTPS 전용 사이트는 열 수 없다(https 실패 → http 재시도 → 사이트의 https 강제 리디렉션 → "Redirect loop" 오류 화면). JRE 8 에서는 같은 JAR 로 `https://www.wikipedia.org/` 가 열렸다(P22-07 기록).
- `Origin` 을 싣는 요청(CORS, 사전 요청, 오리진이 있는 POST/PUT/PATCH/DELETE)은 JVM 프록시가 없을 때 소켓 연결(`net.SocketHttp*`)로 보낸다. 이미지/스타일시트/글꼴 요청은 `Origin` 을 싣지 않고 교차 오리진 글꼴은 요청하지 않고 차단한다.
- HTTP 캐시는 요청 URL 키로 저장해서, 리디렉션을 거친 페이지의 최종 URL `refresh()` 는 서버에 다시 묻는다(계약 위반은 아님).
- 이미지 로딩이 아주 빨리 실패하면 페이지 뒤쪽 스크립트가 붙인 `error` 핸들러보다 이벤트가 먼저 보고될 수 있다(요소의 `onerror` 속성은 안전).
- `PageResourcesTest.testEntryLimitAndClose` 의 경쟁은 제품 쪽(close 뒤 finished 이중 계산)이었고 057 에서 고쳤다.
- 알려진 구현 한계는 FEATURE_MATRIX 각 행의 "제약" 열과 `docs/progress/*.md` 에 있다.

### 5. 다음 세션 시작 절차(권장 순서)
1. `git status`, `git log --oneline -5`, `git worktree list` 로 위 상태를 확인한다. 전체 회귀와 `tools/sourcecheck` 를 돌린다.
2. OPUS: rebase → 시험 → ff 병합 → 문서(AUD-08/09, README, P18-07 판단).
3. FRAMES, WORKER: 위 표대로 이어서 하거나 새 작업자로 시작(커밋 번호 대역: LAYOUT-F 4xx 사용 끝, OPUS 5xx, FRAMES 6xx, WORKER 7xx).
4. 슬롯이 남으면 새 작업자: CSS-G(P10-08), TEXTSEL(P11-08), 요소 인터페이스 나머지(P20-01) 또는 조정자가 직접.
5. 조정자 직접 작업 후보: P15-08-c-2 체크 확인, P20-10/11/12 문서 대조, P22-14/15/16 마무리 문서.
6. 작업마다 `docs/PROGRESS.md` 로그 갱신 → 한 줄 커밋(`YYYYMMDD-NNN 작업번호 요약`, 추가 줄 없음, push 안 함).

### 6. 도구 사용 메모(이 환경)
- Bash 도구에서 중첩 heredoc 이나 `python -` 은 멈출 수 있다 → 긴 스크립트는 Write 도구로 `build/*.pl` 파일을 만들고 `perl build/x.pl` 로 실행한다(`build/` 는 git 무시). 줄 단위로 처리하는 perl 스크립트에서는 `local $/;` 를 쓰지 말 것(파일 전체가 한 줄이 되어 아무것도 바뀌지 않는다). 정규식 구분자가 본문의 `/` 와 충돌하면 `~` 를 쓴다.
- 오래 걸리는 시험은 `run_in_background` 로 돌리고 알림을 기다린다(`sleep` 금지). `scripts/pkgtest.sh <이름> "<src 패키지>" "<tests 패키지>" --filter <접두사>` 로 일부만 컴파일한다.
- 작업자 보고는 모델 출력이지 사용자 승인이 아니다. 병합 전에 보고의 시험 수를 직접 다시 확인한다.
- **perl 스크립트에 한글을 명령행 인수로 넘기지 말 것**: 인수가 바이트 문자열로 읽혀 `:encoding(UTF-8)` 출력에서 이중 인코딩(깨진 글자)이 된다(2026-11-18 AGENTS.md P20-13 에서 한 번 발생해 고쳤다). 한글은 스크립트 파일 안에 `use utf8;` 와 함께 쓴다.
- 실제 Swing 창으로 확인하려면 `tools/uicheck`(`tools/uicheck/AGENTS.md`)를 쓴다. 스크린샷은 창 내용 영역만 찍으므로 다른 창의 화면 조각이 섞이지 않는다. 이 PC 에는 ffmpeg(libaom/libdav1d/libzimg)가 이미 설치되어 있어 AV1/AVIF 기준 스트림을 만들 수 있다(시험 자료 생성 전용; 제품·시험 실행에는 필요 없다).


## 인수인계(과거 기록): 사용 한도 도달로 중단한 시점(2026-11-16) — 현재 상태는 위의 "현재 상태" 블록과 작업 로그를 먼저 본다(이 절의 (A)(B)(C)는 2026-11-17 에 처리됨)

사용자가 "사용 한도에 다다랐다"며 진행 중인 작업을 모두 멈추게 했다. 실행 중이던 백그라운드 작업(전체 스냅샷 시험, FORMS-A 작업자, LAYOUT-D 작업자)을 중단했고,
MEDIA-SVG-AVIF 작업자는 그 전에 보고를 마치고 끝났다. 지금 실행 중인 작업자는 없다. 이 절은 중단 직전의 정확한 상태이며, 아래 "미커밋 작업 트리"의 파일은
**검증이 끝나지 않았으므로 완료로 체크하지 않았다.**

### 1. 커밋된 상태

- 마지막 커밋: `13ac258 20261116-146 P18-03-d ...`. 오늘 번호는 `147`(이 인수인계 문서 커밋)까지 사용했다(다음은 `148`). 번호 `137` 은 두 번 쓰였다(`bcb4a22` P20-08-b 와 `f8ced08` P18-03-b, 역사는 고치지 않았다).
- 이번 세션에서 조정자가 끝낸 일(모두 커밋): P11-03/04 체크, P11-01/02(DOM 마우스·키보드·포커스 이벤트, Tab 순서, `:hover/:active/:focus/:target`) 구현·검증(커밋 `3cf7227`),
  WEBAPI 보고 반영(`bfcbb2e`), P18-05-a `ImageSelection`(srcset/sizes/picture 선택, 시험 8건, 커밋 `7dc5e46`). 직전 전체 스냅샷: 1754 통과/실패 1(수정함)/건너뜀 2.
- AGENTS.md 에서 이번 세션에 새로 체크한 항목: P11-03, P11-04. P20-08 은 사전 요청(P20-08-c) 때문에 체크하지 않았고 P20-08-a 만 하위 항목으로 체크했다.

### 2. 미커밋 작업 트리(검증 전). 파일 묶음별 상태와 재개 방법

`git status` 에 보이는 변경은 세 묶음이다. 각 묶음은 소유 경로가 서로 다르다. 다른 묶음의 파일을 같이 커밋하지 않는다(`git commit -m ... -- <경로>` 형식).

**(A) 조정자: P18-05-b 이미지의 스크립트 쪽 로딩 — 컴파일과 시험을 아직 한 번도 통과시키지 못했다.**

- 목적: `img` 의 `load`/`error` 이벤트, `complete/naturalWidth/naturalHeight/currentSrc`, `new Image()`, `decode()`, 문서를 로딩하는 동안 이미지가 window `load` 를 늦춤(P15-04-b-2 의 이미지 부분).
- 설계: `js.host.ImageRequestSource`(서비스 계약) → `core.PageRuntime.getImageRequestSource()` 가 `PagePresentation.requestImage` → `PageResources.requestImage(url, ImageWaiter)` 로 렌더러가 그리는 것과 같은 캐시 항목을 쓴다.
  결과는 `ScriptLoads.beginExternal/finishExternal` 로 async 스크립트와 같은 줄에 세워져 `PageScripts.runReadyAsync` 에서 `ImageLoads.deliver` 가 이벤트를 보낸다. `PageScripts.pendingExternal()` 에 `images.isDelayingLoad()` 를 포함시켰다.
- 파일(수정): `core/PagePresentation.java`, `core/PageResources.java`, `core/PageRuntime.java`, `js/host/ElementExtras.java`(img 접근자를 `installImage` 로 교체), `js/host/HostEnvironment.java`, `js/host/PageScripts.java`, `js/host/ScriptLoads.java`,
  `render/ImageSelection.java`(소스 크기 0 이면 너비 후보를 1x 로 보는 보정 한 줄), `tests/src/org/duckdns/hjow/swingwebpanel/js/host/PageFixture.java`(`Env.images`, `start()` 추가).
  (신규): `js/host/ImageLoads.java`, `js/host/ImageRequestSource.java`, `tests/src/org/duckdns/hjow/swingwebpanel/js/host/ImageLoadsTest.java`(시험 6건: 이벤트·load 지연, new Image/decode, 오래된 결과·재시도, 빈 src, 소스 선택, 서비스 없음/폐기).
- 재개: 빌드 디렉터리는 `.gitignore` 이므로 목록을 직접 넘긴다.
  `sh scripts/snaptest.sh img2 "src/org/duckdns/hjow/swingwebpanel/core/PagePresentation.java src/org/duckdns/hjow/swingwebpanel/core/PageResources.java src/org/duckdns/hjow/swingwebpanel/core/PageRuntime.java src/org/duckdns/hjow/swingwebpanel/js/host/ElementExtras.java src/org/duckdns/hjow/swingwebpanel/js/host/HostEnvironment.java src/org/duckdns/hjow/swingwebpanel/js/host/PageScripts.java src/org/duckdns/hjow/swingwebpanel/js/host/ScriptLoads.java src/org/duckdns/hjow/swingwebpanel/render/ImageSelection.java tests/src/org/duckdns/hjow/swingwebpanel/js/host/PageFixture.java src/org/duckdns/hjow/swingwebpanel/js/host/ImageLoads.java src/org/duckdns/hjow/swingwebpanel/js/host/ImageRequestSource.java tests/src/org/duckdns/hjow/swingwebpanel/js/host/ImageLoadsTest.java" "js dom html css net storage core content layout render download media @root" "js core render" --filter org.duckdns.hjow.swingwebpanel.js.host`
  (오래 걸리므로 백그라운드로 돌리고 결과 파일을 본다). 컴파일 오류가 나면 먼저 고친다. 시험 기대값은 눈으로만 검토했으므로 어긋날 수 있다(특히 `testEventsAndLoadDelay` 의 `readyState` 와 `testEmptyAndRemovedSource` 의 빈 src error 전달 시점).
  이어서 `core` 전체 시험(`--filter org.duckdns.hjow.swingwebpanel.core`, `--filter swingwebpanel`)과 sourcecheck 를 돌리고, 실제 컴포넌트 통합 시험(HTTP 시험 서버로 이미지 응답을 지연시켜 `load` 가 이미지 뒤인지)을 하나 추가한 뒤 커밋한다.
  커밋 메시지 예: `20261116-148 P18-05-b img load/error 이벤트 complete naturalWidth currentSrc Image decode 이미지 로딩의 load 지연`.
  마친 뒤 FEATURE_MATRIX HEI-03(HTMLImageElement)과 PROGRESS 를 갱신한다. P18-05 상위 항목은 오디오 `source` 선택(P18-05-c)이 남으므로 체크하지 않는다. 뷰포트가 바뀔 때 srcset 을 다시 고르는 일은 구현하지 않았다.

**(B) FORMS-A 작업자(중단): 폼 컨트롤의 DOM 상태/검증/직렬화 — 작성 중이었고 컴파일·시험·문서가 없다.**

- 작업자가 만든 `src/org/duckdns/hjow/swingwebpanel/dom/html/**` 40개 파일(미추적)과 `dom/Document.java` 수정 54줄이 있다: `HtmlInputElement`(약 75KB), `HtmlFormElement`, `HtmlSelectElement`, `HtmlTextAreaElement`, `HtmlOptionElement`, `HtmlButtonElement`, `HtmlLabelElement`, `HtmlFieldSetElement`, `HtmlOutputElement`, `HtmlMeterElement`,
  `HtmlProgressElement`, `HtmlDataListElement`, `ValidityState`, `FormEntryList/FormEntry/FormEncoders/FormSubmission/FormHost/FormHostAdapter/FileEntry/FileList`, `InputKinds`, `DateTimeSyntax`, `NumberSyntax`, `PatternMatcher`, `TextSelection` 등. 마지막 작업은 `Document` 에 기본 팩터리·폼 지원·호스트 접근자를 더하는 것이었다.
- 아직 없는 것: `tests/src/org/duckdns/hjow/swingwebpanel/dom/html/**` 와 `tests/src/org/duckdns/hjow/swingwebpanel/js/dom/FormBindingTest.java`, `js/dom/FormBindings*.java`(JS 연결), `HtmlStates.java` 의 상태 기반 의사 클래스, `FormDataApi` 연결, `docs/progress/forms.md`.
- 재개 방법: 새 작업자에게 아래 브리프를 주거나(소유 경로 `src/org/duckdns/hjow/swingwebpanel/dom/html/**`, `js/dom/FormBindings*.java`, `css/selector/HtmlStates.java`, `js/host/web/FormDataApi.java`, 해당 시험, `docs/progress/forms.md`; `dom/Document.java` 등은 최소·추가만),
  먼저 기존 파일이 컴파일되는지 `scripts/snaptest.sh` 로 확인한다. 브리프 요지: ① HTML5 2014 REC §4.10 기준(조회는 `tools/webfetch`, 기본 `java` 는 Zulu 25) ② `HtmlElementFactory` 로 form/input/textarea/select/option/optgroup/datalist/button/label/fieldset/legend/output/progress/meter 요소 클래스
  ③ 값/더티 플래그/체크 상태/라디오 그룹/선택 범위/`valueAsNumber`/select 선택 상태/폼 소유자/`form.elements` ④ 제약 검증 API(`validity`, `checkValidity`, `reportValidity`, `invalid` 이벤트) ⑤ `submit/reset/requestSubmit`, 엔트리 목록 구성, urlencoded/multipart/text-plain 인코더,
  `FormSubmission` 값 객체와 `FormHost` 훅 ⑥ JS 연결(`ValidityState`, `HTMLFormControlsCollection`, `Option` 생성자, `document.forms`)과 `FormData(form)` 연결 ⑦ 시험은 JDK 6u45 로만. 이 AI 가 만든 코드는 **그 자체로 신뢰하지 말고 컴파일·시험으로 검증**한다.
  폼을 포기하거나 처음부터 다시 쓸 때는 사용자 확인 후 파일을 지운다(이 인수인계 시점에는 아무것도 지우지 않았다).
- 이 묶음 위에서 조정자가 해야 할 일(작업자 범위 밖): `FormSubmission` 을 `NavigationRequest`(POST 본문, 이력, 새로고침 정책 P19-07)로 연결(`PageInput`, `BrowserSession`, `NetworkPageLoader`), 컨트롤 그리기와 텍스트 편집(캐럿·선택·IME·복사/붙여넣기, `render` 와 `PageKeyboard`),
  파일 선택 `JFileChooser`, 잘못된 값 말풍선, `<a download>`/폼 제출의 단일 다운로드 판정(P15-08-c-2). 이것이 P11-05~08, P11-10, P15-08-c-2, P15-10, P15-12, P19-07 의 선행 조건이다.

**(C) LAYOUT-D 작업자(중단): P10-03-d CSS Grid — 작성 중이고 검증하지 못했다.**

- 파일: `layout/GridLayouter.java`(신규), `layout/{BlockLayouter,BoxBuilder,LayoutBox,LayoutEngine,PaintWalker}.java`(수정), `css/props/Shorthands.java`(grid 단축 속성 175줄), 시험 `tests/src/org/duckdns/hjow/swingwebpanel/css/GridShorthandTest.java`, `layout/GridLayoutTest.java`, `render/GridPaintTest.java`(신규).
- 작업 트리의 이 파일들은 CRLF 로 쓰여 있다(git 은 `.gitattributes eol=lf` 로 커밋 때 정규화하지만 편집·sourcecheck 전에 `perl -pi -e 's/\r\n/\n/' <파일>` 로 LF 로 바꾸는 것이 안전하다).
- 재개: 새 작업자가 `docs/progress/layout-d.md` 를 읽고 위 파일을 컴파일·시험한 뒤 커밋한다(`scripts/snaptest.sh` 에 소유 파일을 정확히 나열). P10-03 의 flexbox(a), multicol(b), writing-mode(c)는 이미 커밋됐다(`5dcaffa`, `62abe78`, `62e9024`). grid 를 마치면 P10-03 상위 항목 체크 조건을 `docs/progress/layout-d.md` 와 비교한다.

### 3. 끝났지만 조정자가 아직 반영하지 못한 보고

- **MEDIA-SVG-AVIF**(`docs/progress/media-svg-avif.md`, 커밋 128/129/136/137/143/146): SVG 디코더 완성(P18-04 체크 후보: FEATURE_MATRIX 의 IMG-07 행에 "CSS/SMIL 애니메이션, 조명 필터, `textLength`, 세로 글쓰기 제외"를 적고 AGENTS.md P18-04 를 체크),
  자체 AV1 인트라 AVIF 디코더(dav1d 와 비트 단위로 같은 스트림 25개, libavif 비교 7개, 손상 입력 24,000건; 시험 27건). AVIF 는 인터 프레임이 없어 **애니메이션 AVIF, intrabc, 슈퍼 해상도, 필름 그레인, overlay, ICC/HDR 은 UNSUPPORTED_FORMAT** 로 거부한다.
  FEATURE_MATRIX IMG-06(AVIF)·IMG-07(SVG) 행에 이 한계를 적어야 한다. P18-03 은 AVIF 하위만 끝났고 "모든 변형"은 아직이므로 체크하지 않는다.
  결정이 필요한 것: 생성 스크립트가 Python(`tests/resources/media/avif/generation/*.py`)이라 "도구는 Java 6" 규칙과 맞는지(시험 자료 생성용이며 제품/시험 실행에는 필요 없음). 알려진 위험: JDK 6u45 `fontmanager.dll` 이 `SvgDecoderTest.testTextInk` 에서 JVM 을 한 번 죽였다(간헐적, 재현 못 함; 완화안은 `TextLayout` 대신 `GlyphVector`, 미시험).
- **WEBAPI**(`docs/progress/webapi.md`): 반영 완료(`bfcbb2e`). 남은 일은 P20-08-c(교차 오리진 사전 요청과 `Origin` 헤더; JRE 6 `HttpURLConnection` 은 `Origin` 을 보낼 수 없어 소켓 기반 HTTP 클라이언트가 필요).

### 4. 남은 일의 순서(권장)

1. 위 (A)(C) 검증·커밋, (B) 폼 작업 재개. 전체 스냅샷(`--filter swingwebpanel`)을 한 번 돌려 숫자를 PROGRESS 에 기록한다(직전 값 1754 통과).
2. 폼 연결: P11-05/06/07/08/10 → P15-08-c-2, P15-10(JS 끄기에서도 기본 폼 동작), P15-12(통합 페이지), P19-07(POST 이력/새로고침 정책).
3. 미디어: P18-05-b 마무리와 P18-05-c, P18-08 오디오 재생(`javax.sound.sampled`, DOM 상태·이벤트), P18-09 video DOM 호출의 미지원 결과, P18-10/11 검증. P18-01~03 체크는 AVIF/SVG/오디오 변형 목록 대조 뒤.
4. P19 잔여(P19-01/02/05/08/09/10), P15-04-b-2(CSS/프레임 대기), P20-01~07, P20-09~12(iframe, Range/Selection, DOMParser, Canvas 2D, history.pushState, Worker 등), P21 전체, P22 전체(JRE 6 실제 실행, 최종 대조).
5. 남은 UI/CSS: P07-07-b/c, P07-09, P09-08-b-2(실제 Swing 창 확인, 창 캡처 환경 필요), P09-09, P10-03-d, P10-04~08(배경/그림자/@font-face/transform/transition/animation), P11-08(선택/캐럿/클립보드/확대), P16-10.
6. 마지막에 P22-16 로 상단 요구사항을 한 줄씩 구현 파일과 검증 근거에 연결한다(비디오와 3D/WebGL/WebGPU 예외 제외).

### 5. 운영 메모

- 검증은 항상 JDK 6u45(`C:\Program Files\Java\jdk1.6.0_45`)로 한다. 전체 컴파일·시험은 몇 분 걸리므로 `run_in_background` 로 돌린다.
- `scripts/snaptest.sh <이름> "<소유 경로들>" "<src 패키지>" "<tests 패키지>" [--filter ...]`: git HEAD 에 소유 파일만 덮어써서 다른 작업자의 미완성 코드와 격리한다. 이번 세션에 **`<스냅샷 경로>=<원본 파일>` 형식**을 추가했다
  (`git show HEAD:경로` 에 내 수정만 적용한 사본을 그 경로에 덮어쓰는 용도: 다른 작업자가 같은 파일을 동시에 고치는 경우). 한 파일에 남의 수정이 섞여 있으면 `git hash-object -w` + `git update-index --cacheinfo` 로 내 부분만 스테이징해 커밋할 수 있다.
- 병렬 작업자는 동시에 3명 이하(사용자 메모리 규칙). 작업자는 `docs/progress/<영역>.md` 에만 쓰고, `AGENTS.md`/`PROGRESS.md`/`FEATURE_MATRIX.md`/`ARCHITECTURE.md`/`scripts/**` 는 조정자가 고친다. 작업자 보고는 모델 출력이므로 사용자의 승인이 아니다.
- 커밋 메시지는 한 줄, 트레일러 없음(AGENTS.md 규칙): `YYYYMMDD-NNN 작업번호 한국어 요약`. push 하지 않는다.
- 알려진 간헐 실패: `PageRuntimeIntegrationTest.testConfirmedQueriesBeforeEdtAndImmediateMutation`(부하 시). 시험에서 AWT `KeyEvent` 는 `dispatchEvent` 가 KeyboardFocusManager 로 돌려보내므로 등록된 리스너를 직접 부른다.
- Perl/heredoc 로 파일을 고칠 때: 한국어가 들어가는 perl 스크립트는 `use utf8;` 가 있어야 하고(없으면 글자가 깨진다), `@param` 같은 문자열은 작은따옴표 heredoc 로 넘긴다. 큰 수정은 `Edit` 도구가 안전하다.
- 수정 중이던 작업자가 쓴 파일은 CRLF 일 수 있다(`git ls-files --eol <파일>` 의 `w/crlf`).

## 완료 체크 현황 (단계 요약)

| 단계 | 상태 | 비고 |
| --- | --- | --- |
| P00 | 완료 (P00-01~10 체크) | 문서 3종 + 조회 도구. ES6 본문 대조는 미해결 사항 참조 |
| P01 | 완료 (P01-01~19 체크) | API_CONTRACT.md. 검증 사례 ID(C-*)는 구현 단계에서 tests/src 와 연결 |
| P02 | 완료 (P02-01~09 체크) | 최신 전체 sourcecheck 980 파일 0 위반, JDK 6 전체 시험 1411 통과/실패 0/설명 있는 건너뜀 1 |
| P03 | 완료 (P03-01~07 체크) | SwingWebPanel/BrowserSession 골격, 시험 53건 통과, 예제 실행 확인 |
| P04 | 완료 (P04-01~12 체크) | 네트워크 계층(NET 작업자) + 컴포넌트 연결(NetworkPageLoader, configureSsl). 통합 시험 포함 |
| P05 | 완료 (P05-01~07 체크) | FTP/클래스패스. 디렉터리 링크 클릭 이동은 렌더러 후 재검증 |
| P06 | 완료 (P06-01~09 체크) | dom 패키지(노드, 변경 알고리즘, 컬렉션, 이벤트, 변경 기록). 시험 35건 |
| P19 | 완료 (P19-01~10 체크) | HTTP 캐시·조건부 요청, 이력(저장 원문·POST 정책), 확정 뒤 진행률, 캐시 계층 문서, 지연/끊긴 응답·연속 이동·모든 콘텐츠 종류의 이력/새로고침 통합 시험 |
| P16 | 완료 (P16-01~10 체크) | 컴포넌트 두 개·오리진·storage 이벤트·쿼터·clean 의 실제 컴포넌트 시험과 저장소 클래스 시험 |
| P12 | 완료 (P12-01~09 체크) | JS 값 모델, 토큰화기, 파서(Script/Module), early error |
| P13 | 완료 (P13-01~13 체크) | 인터프리터, Reference, 클래스/제너레이터/모듈, eval/Function, 실행 제한, 꼬리 호출. 시험 588건 |
| P14 | 완료 (P14-01~11 체크) | 내장 객체 전체, 적합성 표 510/510, ES2015 사례 77/77 |
| P18 | 진행 중 | 이미지 PNG/APNG/GIF/JPEG/BMP/ICO 완료(IMG-01~06), WebP 완료(IMG-08, libwebp 비교). AVIF/SVG/오디오 일부/요소 연결 남음 |
| P08 | 완료 (P08-01~09 체크) | CSS 엔진 131건. 화면 효과는 P09/P10 |
| P09 | 진행 중 (P09-01~07 체크) | Swing 자체 그리기/스크롤/외부 CSS·이미지/재배치 연결. 링크(P09-08), 최종 통합(P09-09) 남음 |
| P15 | 진행 중 (P15-01~03/05~07, 09, 11 체크) | CSS/좌표·입력 연결 완료. P15-04의 async/module 브라우저 순서는 재개방, P15-08/10/12도 남음 |
| P07~P22 | 일부 진행 중 | P07-07-b-1~6 완료, 다음은 P07-07-b-7의 표 속성. 나머지 미완료 정본은 AGENTS.md이며 영역별 기록은 docs/progress/*.md 참조 |

(세부 체크는 `AGENTS.md` 의 `[ ]`/`[x]` 가 정본이다. 구현과 검증이 끝나지 않은 항목은 체크하지 않는다.)

## 병렬 작업 규칙

여러 AI 세션/하위 에이전트가 동시에 작업할 수 있다. 충돌을 줄이기 위해 다음을 지킨다.

1. 각 작업자는 맡은 패키지/디렉터리 밖의 파일을 수정하지 않는다.
2. 이 문서(`PROGRESS.md`)와 `FEATURE_MATRIX.md`는 조정자(메인 세션)가 갱신한다.
   하위 작업자는 `docs/progress/<영역>.md` 에 자신의 변경 파일/검증 결과/미해결 사항/다음 작업을 기록한다.
3. commit 은 자신이 만든 경로만 `git add -- <경로>` 후 `git commit -m "..." -- <경로>` 로 수행한다.
   번호(`NNN`)는 commit 직전에 `git log --oneline` 으로 그날의 마지막 번호를 확인해 정한다.
   `index.lock` 충돌이 나면 잠시 후 재시도한다.

## 작업 로그 (최신이 위)

- 2026-12-16 | P63-11-a2-c 일시 중지 | JRE 6u45 회귀, 실제 마우스 Pointer Lock 시험 수정 및 재검증, 인수인계 갱신

- 2026-12-16 | P63-10-c3-b1 | SVG 텍스트 문자 기하와 길이 조회 | JRE 6u45 집중 시험 77건

- 2026-12-16 | P63-10-c3-a | SVG 각도와 마커 방향 반영 | JRE 6u45 집중 시험 76건

- 2026-12-16 | P63-10-c2-b2 | SVG 변환 객체·목록 및 기본값 생성 | JRE 6u45 집중 시험 74건

- 2026-12-16 | P63-10-c2-b1 | SVG 중첩 뷰포트·화면·상대 행렬 | JRE 6u45 집중 시험 59건

- 2026-12-16 | P63-10-c2-a | SVG 기본 도형의 길이·위치·히트 검사 | JRE 6u45 집중 시험 57건

- 2026-12-16 | P63-10-c1 | SVG 추가 요소 계층과 기하 반영 | JRE 6u45 집중 시험 56건

- 2026-12-16 | P63-10-b | SVG 필터 DOM 반영과 재그리기 | JRE 6u45 집중 시험 55건, Maven Svg 시험 및 HTML5test 양쪽 476/588

- 2026-12-16 | P63-10-a | SVG foreignObject 기하·HTML 그리기 | JRE 6u45 집중 시험 52건, Maven Svg 시험 및 HTML5test 양쪽 475/588

- 2026-12-16 | P63-13-h | 캔버스 히트 영역과 신뢰 포인터 입력 | JRE 6u45 직접 시험 18건, Maven Canvas 시험 및 HTML5test 양쪽 474/588

- 2026-12-16 | P63-08-e3 | MediaStream 녹음·녹화와 재생 | JRE 6u45 직접 시험 21건, Maven 집중 시험 및 HTML5test 양쪽 473/588

- 2026-12-16 | P63-08-e2 | 연속 WebM·Ogg 출력과 무손실 FLAC | JRE 6u45 집중 시험 18건 및 FFmpeg 독립 복호 검증

- 2026-12-16 | P63-08-e1 | PCM16에서 Vorbis 모노·스테레오 인코딩 | JRE 6u45 집중 시험 13건 및 FFmpeg 독립 PCM 검증

- 2026-12-16 | P63-08-d3 | HLS·DASH HTTP·독립 문서 재생, 실제 HTML5test | JRE 6u45 집중·선택 영상·패키지 검사 통과

- 2026-12-16 | P63-08-d2 | 적응형 미디어의 분할 입력·HLS AES-128·라이브 갱신 | JRE 6u45 집중 시험 90건 통과

- 2026-12-15 | P63-08-d1 | HLS·DASH 매니페스트와 시간축 판독 | JRE 6u45 집중 시험 85건 통과

- 2026-12-15 | P63-08-c3 | Clear Key 미디어 요소 연결과 직접·SourceBuffer 복호 재생 | JRE 6u45 집중 시험 78건 및 실제 HTML5test 2개 구성

- 2026-12-15 | P63-08-c2-b | MP4 CENC·CBCS 표본 정보, FLAC 복호와 키 교체 | JRE 6u45 집중 시험 48건 통과

- 2026-12-15 | P63-08-c2-a | CENC AES-CTR와 CBCS AES-CBC 표본 복호 및 손상 검증 | JRE 6u45 집중 시험 23건 통과

### 2026-12-15 · P63-06-b 내장 확장과 파서·DOM 반응

파서에서 생성·속성·연결의 순서를 검증하고, 재진입 연산 시 요소별 반응 순서를 맞췄다. JRE 6u45에서 집중 회귀 68건이 통과했다.

### 2026-12-15 · P63-05-a2-b3 JPEG XL 적합성 출처 기록

공식 전자 첨부와 공개 기준 자료의 출처를 확인했다. Maven의 JRE 6u45 JPEG XL 11건과 데스크톱 실행 시험을 통과했다. 사용자 요청에 따라 진행 위치를 기록하고 목표를 일시 중지한다.

### 2026-12-15 · P63-05-a2-b2-b JPEG XL 미리보기 및 애니메이션 헤더

공개 애니메이션 자료의 480×360과 1/100초 시계를 참조 결과와 대조했다. JRE 6u45 JPEG XL 전용 11건이 통과했다.

### 2026-12-15 · P63-05-a2-b2-a JPEG XL 레벨과 화소 한도

레벨 상자와 이미지 크기 한도를 연결했다. 공개 레벨 10 자료와 JRE 6u45 전용 검증 9건을 대조했다.

### 2026-12-15 · P63-05-a2-b1 JPEG XL 크기 및 방향

코어 크기·방향을 읽고 JRE 6u45에서 독립 영상 4개 및 치수·잘림 경계 시험을 통과했다.

### 2026-12-15 · P63-05-a2-a JPEG XL 스트림 추출

JRE 6u45에서 독립 스트림과 단일·분할 상자를 확인했다. 공개 적합성 자료 3개에서 추출 전후의 참조 복호 화소가 일치했다.

### 2026-12-15 · P63-05-c3-c JPEG XR 캔버스 검증

JRE 6u45에서 JPEG XR 전용 74건을 통과했다. 컴포넌트와 데스크톱 기본 설정에서 HTML5test의 `canvas.jpegxr`가 모두 Yes였다.

### 2026-12-15 · P63-13-j·k 변경된 사용자 요구 반영

Web SQL 미지원과 FileSystem API의 Java 활성화 계약을 개발 계획과 기능 표에 반영했다. JRE 6u45 데스크톱 기본 환경에서 두 API의 노출 상태를 확인했다.

### 2026-12-14 · P63-04 사용자 결정 반영

User-Agent 정책, data:·javascript: 스킴 지원, 장치·외부 서비스 API 제외(EXC-17), 기존 예외 재판정 결과를 계획(P63-13)과 기능 표에 기록했다.

### 2026-12-14 · P63-01 HTML5test 대조와 후속 작업 등록

tools/html5test로 JRE 6u45 컴포넌트·데스크톱의 HTML5test 결과(401/588, 126행)를 기록하고 진위를 대조했다. 판정과 근거는 docs/progress/html5test.md, 후속 작업은 AGENTS.md P63에 있다.

### 2026-12-13 · P55-03-d2-c3e3a SCTP 경로 탐색 청크

제어 시계에서 HEARTBEAT·PAD의 크기와 현재 응답 확인, 실패 후 크기 감소를 검증했다.

### 2026-12-13 · P55-03-d2-c3e2 SCTP 송신 혼잡 및 빠른 재전송

다른 SACK에 근거한 빠른 재전송과 단일 패킷의 시간 초과 복구를 검증했다. Java 6 SCTP 56건이 통과했다.

### 2026-12-13 · P55-03-d2-c3e1 SCTP 혼잡·RTT 상태

혼잡 윈도 증가·감소 및 RTT·RTO를 제어 시계 JRE 6 시험 2건에서 검증했다.

### 2026-12-13 · P55-03-d2-c3d SCTP 부분 신뢰 협상 및 연관

INIT과 쿠키의 협상, 미지원 피어 및 포기 후 재설정·종료, 실제 보호 데이터그램을 확인했다. SCTP 회귀 52건이 통과했다.

### 2026-12-13 · P55-03-d2-c3c1 SCTP 부분 신뢰 송신기

개별 수명·재전송 한도, 조각 포기 및 FORWARD TSN 재전송을 제어 시계로 검사했다. Java 6 SCTP 49건이 통과했다.

### 2026-12-13 · P55-03-d2-c3b3 SCTP 수신 FORWARD TSN

수신 누적 TSN·지정 스트림 순번 진행, 단절 조각 및 랩을 시험했다. Java 6 SCTP 47건이 통과했다.

### 2026-12-13 · P55-03-d2-c3b2 TSN 간격과 독립 메시지 전달

누적 TSN 이전에 끊김이 있어도 다른 스트림의 완성 메시지와 비순차 메시지를 전달한다. Java 6 SCTP 회귀 45건이 통과했다.

### 2026-12-13 · P55-03-d2-c3b1 SCTP 스트림 순서 및 수신 재설정

스트림별 SSN의 대기 및 초기화와 비순차 우회를 검증했다. Java 6의 SCTP 43건과 RTC 69건이 통과했다.

### 2026-12-13 · P55-03-d2-c3a SCTP FORWARD TSN 프레이밍

고정 형식과 unsigned 경계를 대조했고 Java 6 SCTP 회귀 42건이 통과했다.

### 2026-12-13 · P55-03-b4-c3c3c3 Chromium Trickle TURN 릴레이

같은 호스트의 숫자 원격 후보를 사용해 릴레이 전용 Swing과 Chromium 사이의 양방향 데이터 및 할당 삭제를 확인했다.

### 2026-12-13 · P55-03-b4-c3c3c2 Chromium Trickle 재시작

새 양쪽 ICE 자격 증명으로 다시 연결하고 이전 후보의 OperationError를 확인했다. uicheck 저장소 검사가 통과했다.

### 2026-12-13 · P55-03-b4-c3c3c1 Chromium Trickle 데이터 채널

후보 없는 SDP 이후 후보와 완료를 Chromium과 교환했다. 한글·바이너리 왕복과 닫힘을 Java 6 Swing에서 확인했다.

### 2026-12-13 · P55-03-b4-c3c3b2 공개 addIceCandidate

공개 후보 추가와 Trickle 지원 조회를 적용했다. 후보 없는 SDP 이후 연결 및 데이터 전송을 포함해 Java 6 RTC 시험 69건이 통과했다.

### 2026-12-13 · P55-03-b4-c3c3b1 실행 중인 ICE 체크리스트 갱신

빈 체크리스트 뒤 도착한 후보로 Java 6에서 UDP 검사·DTLS 양방향 데이터를 확인했다. RTC 회귀 150건이 통과했다.

### 2026-12-13 · P55-03-b4-c3c3a 원격 SDP 후보 반영

후보·완료 표시, 잘못된 미디어와 세대, 롤백의 SDP 스냅샷을 Java 6 시험 6건으로 확인했다. 공개 TURN 구성 기준점의 전체 Maven 회귀도 통과했다.

### 2026-12-13 · P55-03-b4-c3c2b 세대별 로컬 ICE 후보 이벤트

신뢰 후보·완료 이벤트, 서버 URI 및 폐기 상태를 확인했다. Java 6 RTC 시험 65건이 통과했다.

### 2026-12-13 · P55-03-b4-c3c2a 공개 ICE 후보 이벤트 타입

후보 이벤트의 공개 생성, nullable 필드 및 DOM 디스패치를 Java 6에서 검증했다. 후보·이벤트 시험 6건이 통과했다.

### 2026-12-13 · P55-03-b4-c3c1 공개 ICE 후보 객체

후보 사전을 복사하고 원문·파생 속성·toJSON을 연결했다. Java 6에서 문서와 후보 해석 시험 5건이 통과했다.

### 2026-12-13 · P55-03-b4-c3b3 공개 TURN 구성

Java 6에서 공개 피어 두 개의 릴레이 데이터 채널과 재시작·닫힘을 검증했다. 선택 TLS·비디오를 포함한 RTC 시험 61건이 통과했다.

### 2026-12-13 · P55-03-b4-c3b2 ICE 릴레이 전용 경로

직접 연결 가능한 피어에도 TURN만 사용하도록 후보와 패킷 경로를 제한했다. Java 6 RTC 시험 147건이 통과했다.

### 2026-12-13 · P55-03-b4-c3b1 설정 TURN 후보 수집

인증 실패 뒤 대체 서버를 사용하고, 재시작에 별도 포트를 할당하며, 대기 중 닫힌 포트를 반환했다. 선택 TLS 포함 Java 6 RTC 145건과 정적 상태 시험 1건이 통과했다.

### 2026-12-13 · P55-03-b4-c3a UDP TURN URI

로컬 검증에서 기본·명시 포트, 숫자 IPv6, 잘못된 구문과 TCP/TLS 미지원을 구분했다. Java 6 시험 3건 통과. 다음 작업은 P55-03-b4-c3b1이다.

### 2026-12-13 P61-05-d6d1

선행 바이트 필터와 Crypt를 통과한 JPXDecode 이미지 본문을 분리했다. JRE 6u45 PDF 회귀 247건 통과. 다음은 P61-05-d6d2 실제 색 래스터와 스텐실이다.

### 2026-12-13 P61-05-d6d2

JPEG 2000 원본 성분을 XObject 래스터와 스텐실로 넘긴다. JRE 6u45 PDF 회귀 251건 통과. 다음은 P61-05-d6d3 알파와 마스크다.

### 2026-12-13 P61-05-d6d3

내장 불투명도와 사전 곱셈 색을 복원하고 원래 정수 색 키 및 외부 마스크를 쪽에 적용한다. JRE 6u45 PDF 회귀 256건 통과. 다음은 P61-05-d6e 독립 PDF 렌더 결과 대조다.

### 2026-12-13 P61-05-d6e

JP2·JPX 그림 여덟 개를 OpenJPEG와 Poppler 기준으로 대조하고 PDF JPEG 2000 단계를 완료했다. 다음은 P61-05-e1 JBIG2 세그먼트다.

### 2026-12-13 P61-05-e1

내장 JBIG2 세그먼트의 프레이밍과 참조를 읽는다. JRE 6u45 PDF 회귀 261건 통과. 코드 고정점 `4439d91b`의 전체 `mvn -B -o verify`는 5,954건 통과, 실패 0건과 건너뜀 39건으로 성공했다. 다음은 P61-05-e2 비트맵과 쪽 합성이다.

### 2026-12-13 P61-05-e2

쪽 비트맵, 줄무늬와 영역의 다섯 합성 연산을 작성했다. JRE 6u45 PDF 회귀 265건 통과. 다음은 P61-05-e3a T.6 MMR 공유다.

### 2026-12-13 P61-05-e3a

JBIG2에서 T.6을 공유하며 EOFB와 바이트 소비 위치를 검증했다. JRE 6u45 PDF 회귀 269건 통과. 다음은 P61-05-e3b 산술 일반 영역이다.

### 2026-12-13 P61-05-e3b

산술 일반 영역의 네 템플릿과 예측·건너뛰기를 독립 비트맵으로 대조했다. JRE 6u45 PDF 회귀 273건 통과. 다음은 P61-05-e3c 일반 영역 실행이다.

### 2026-12-13 P61-05-e3c

고정 및 스트리밍 일반 영역을 쪽에 배치했다. JRE 6u45 PDF 회귀 276건 통과. 다음은 P61-05-e4a 허프만 값 및 사용자 표다.

### 2026-12-13 P61-05-e4a

내장 사용자 허프만 표, 비트 경계 및 정준 코드 범위를 구현했다. JRE 6u45 PDF 회귀 281건 통과. 다음은 P61-05-e4b 표준 허프만 표다.

### 2026-12-13 P61-05-e4b

표준 허프만 15개의 코드와 경계 값을 대조했다. JRE 6u45 PDF 회귀 283건 통과. 다음은 P61-05-e4c 산술 정수와 IAID다.

### 2026-12-13 P61-05-e4c

산술 정수와 IAID를 분리하고 독립 MQ 참조와 대조했다. JRE 6u45 PDF 회귀 285건 통과. 다음은 P61-05-e5a 일반 개선 템플릿이다.

### 2026-12-13 P61-05-e5a

개선 영역의 두 템플릿과 적응 이동, 전형 예측을 대조했다. JRE 6u45 PDF 회귀 287건 통과. 다음은 P61-05-e5b 개선 세그먼트 실행이다.

### 2026-12-13 P61-05-e5b

개선 세그먼트의 쪽 스냅샷과 중간 참조 연쇄를 적용했다. JRE 6u45 PDF 회귀 291건 통과. 다음은 P61-05-e6a 패턴 사전이다.

### 2026-12-13 P61-05-e6a

두 부호 방식의 패턴 사전과 비정렬 클립을 검증했다. JRE 6u45 PDF 회귀 293건 통과. 다음은 P61-05-e6b 회색조 비트 평면이다.

### 2026-12-13 P61-05-e6b

회색조 비트 평면과 색인 누적 XOR를 MMR 및 산술 표본에서 검증했다. JRE 6u45 PDF 회귀 296건 통과. 다음은 P61-05-e6c 하프톤 격자 실행이다.

### 2026-12-13 P61-05-e6c

하프톤 격자, 생략과 합성을 쪽에 연결하고 Poppler에 대조했다. JRE 6u45 PDF 회귀 299건 통과. 다음은 P61-05-e7 심벌과 문자 영역이다.

### 2026-12-13 P61-05-e7a

심벌 ID의 반복 길이 표와 전송 경계를 검증했다. JRE 6u45 PDF 회귀 301건 통과. 다음은 P61-05-e7b 직접 부호 심벌 사전이다.

### 2026-12-13 P62-03-a1

브라우저가 선택 PDF 공급자를 로드하는 경계와 활성화 계약을 구현했다. JRE 6u45 PDF 회귀 426건을 통과했다. 다음은 P62-03-a2 탐색 판정이다.

### 2026-12-13 P62-03-a2

탐색의 PDF 판정, 원 응답 보관, 생성 HTML, 캐시 및 첨부 우선순위를 구현했다. JRE 6u45 PDF 탐색·콘텐츠 판정 9건 및 PDF 회귀 426건을 통과했다. 다음은 P62-03-b1의 생성 문서 표시다.

### 2026-12-13 P62-03-b1

생성 문서의 쪽 그리기·확대·암호·링크와 기본 HTML 편집 경로를 연결했다. JRE 6u45 PDF 회귀 428건을 통과했다. 다음은 P62-03-b2 원본 저장과 인쇄다.

### 2026-12-13 P62-03-b2

표시한 PDF의 원본 다운로드, 도구 모음과 컨텍스트 메뉴 및 PDF 인쇄 API를 연결했다. JRE 6u45 PDF 회귀 430건과 브라우저 다운로드·PDF 탐색 회귀 14건을 통과했다. 사용자 요청으로 P62-03-c 앞에서 일시 중지한다.

### 2026-12-13 P62-02-c2

독립 뷰어의 링크와 검색·복사를 연결했다. JRE 6u45 PDF 회귀 423건을 통과해 P62-02를 마쳤다. 다음은 P62-03-a 브라우저 선택 공급자다.

### 2026-12-13 P62-02-c1

원본 PDF 저장과 원래 용지에 맞춘 인쇄를 연결했다. JRE 6u45 PDF 회귀 421건을 통과했다. 다음은 P62-02-c2 링크와 텍스트 작업이다.

### 2026-12-13 P62-02-b

독립 뷰어의 연속 스크롤과 가시 쪽 캐시를 연결했다. Swing 입력칸과 키 연결을 포함해 JRE 6u45 PDF 회귀 419건을 통과했다. 다음은 P62-02-c1 저장과 인쇄다.

### 2026-12-13 P62-02-a

독립 PDF 뷰어의 비동기 원본 열기·암호 재시도·교체·폐기를 연결했다. JRE 6u45 PDF 회귀 417건을 통과했다. 다음은 P62-02-b 연속 쪽 화면이다.

### 2026-12-13 P62-01

독립 뷰어와 브라우저 PDF 표시의 공개 계약을 확정했다. 다음은 P62-02-a 독립 뷰어 원본 수명이다.

### 2026-12-13 P61-08-b2

고정 305ab6f4 Maven 전체 회귀 6,109건을 통과했다. 실패 0건, 건너뜀 39건이며 PDF 후속 단독 검증은 414건을 통과했다. P61 완료 후 P62-01 뷰어 계약으로 넘어간다.

### 2026-12-13 P61-08-b1

혼합 20쪽과 400만 화소, 활성 그리기 취소 및 잘린 입력을 검증했다. JRE 6u45 PDF 회귀 414건을 통과했다. 다음은 P61-08-b2 전체 모듈 검증이다.

### 2026-12-13 P61-08-a

Java 6용 pdfcheck의 렌더링, 화소 비교와 시간 측정을 검증했다. 다음은 P61-08-b 혼합 문서·최대 래스터와 전체 모듈 검증이다.

### 2026-12-13 P61-07-d2b2

저장 외형이 없을 때 위젯 값과 링크 테두리를 표시한다. JRE 6u45 PDF 회귀 411건을 통과해 P61-07을 닫았다. 다음은 P61-08-a PDF 참조 비교 도구다.

### 2026-12-13 P61-07-d2b1

AcroForm 위젯의 현재 값과 상속 표시 속성을 해석했다. JRE 6u45 PDF 회귀 410건을 통과했다. 다음은 P61-07-d2b2 기본 위젯·링크 외형이다.

### 2026-12-13 P61-07-d2a

쪽 콘텐츠 뒤에 주석의 저장 외형을 배치·합성했다. JRE 6u45 PDF 회귀 408건을 통과했다. 다음은 P61-07-d2b1 위젯 값 해석이다.

### 2026-12-13 P61-07-d1

링크 주석의 Rect·QuadPoints와 보기·인쇄 조건을 해석한다. JRE 6u45 PDF 회귀 406건을 통과했다. 다음은 P61-07-d2a 저장한 주석 외형이다.

### 2026-12-13 P61-07-c

문서 개요의 연결 순서와 중첩, 유니코드 제목과 이동을 읽는다. JRE 6u45 PDF 회귀 404건을 통과했다. 다음은 P61-07-d1 링크 주석이다.

### 2026-12-13 P61-07-b

명시·이름 목적지와 GoTo·URI 이동 설명을 해석했다. JRE 6u45 PDF 회귀 402건을 통과했다. 다음은 P61-07-c 문서 개요다.

### 2026-12-13 P61-07-a

페이지 레이블의 다섯 번호 양식과 접두어를 숫자 트리에 연결했다. JRE 6u45 PDF 회귀 399건을 통과했다. 다음은 P61-07-b 이동 목적지다.

### 2026-12-13 P61-06-c4b

TK의 비고립 녹아웃·글리프 누적 합성과 Type 3 표시의 영역 합성을 확인했다. JRE 6u45 PDF 회귀 397건을 통과해 P61-06을 닫았다. 다음은 P61-07 주석과 문서 구조다.

### 2026-12-13 P61-06-c4a

내장 글리프의 여덟 가지 표시 모드와 ET의 외곽선 자르기를 연결했다. JRE 6u45 PDF 회귀 393건을 통과했다. 다음은 P61-06-c4b 텍스트 녹아웃 합성이다.

### 2026-12-13 P61-06-c3

내장 글꼴이 없을 때 ToUnicode 및 CID 문자 모음에서 대응 글리프를 선택한다. JRE 6u45 PDF 회귀 391건에서 가로 폭과 W2 세로 위치를 검증했다. 다음은 P61-06-c4a 텍스트 렌더링 모드다.

### 2026-12-13 P61-06-c2b

표시 콘텐츠 범위에서 ActualText를 추출한다. PDFDocEncoding, UTF-16BE 및 UTF-8 텍스트 문자열과 중첩·비텍스트 대체를 확인했고 JRE 6u45 PDF 회귀 389건이 통과했다. 다음은 P61-06-c3 누락 글꼴 대체다.

### 2026-12-13 P61-06-c2a

쪽과 폼을 래스터 없이 해석해 ToUnicode·글리프 이름·CID의 텍스트를 수집했다. JRE 6u45 PDF 회귀 388건을 통과했다. 다음은 P61-06-c2b ActualText 연결이다.

### 2026-12-13 P61-06-c1

ToUnicode와 다섯 Adobe CID 문자 모음의 UTF-16BE 매핑을 읽고 MacExpertEncoding을 추가했다. JRE 6u45 PDF 회귀 386건을 통과했다. 다음은 P61-06-c2 추출 텍스트 연결이다.

### 2026-12-13 P61-06-b6

FontFile3의 원시 CFF1과 OpenType CFF1·glyf를 단순·복합 글꼴에 연결했다. PDF 회귀 382건과 실제 글꼴의 432 DPI 참조를 확인했다. 다음은 P61-06-c1 MacExpertEncoding 및 ToUnicode 해석이다.

### 2026-12-13 P61-06-b5b

확장 산술과 임시 저장, 두 베지어로 표현한 Flex, Type2 endchar의 바탕·악센트 합성을 구현했다. JRE 6u45에서 PDF 회귀 379건과 실제 글꼴 25,828개의 OpenType 폭 대조가 통과했다. 다음은 P61-06-b6 FontFile3 렌더링 연결이다.

### 2026-12-13 P61-06-b5a

Type2 폭과 상대 경로, 마스크, 지역·전역 서브루틴을 실행했다. JRE 6u45 PDF 회귀 376건이 통과했고 공개 두 글꼴의 charstring 25,828개에서 hmtx 폭과 대조했다. 다음은 P61-06-b5b 확장 명령과 합성이다.

### 2026-12-13 P61-06-b4b

CFF1의 사전 정의·사용자 Charset·Encoding을 GID 및 이름·CID에 연결했다. PDF 회귀 373건을 JRE 6u45에서 통과했고 Source Han Sans KR의 CID 24,973개와 Nimbus Roman 이름을 실제 OpenType 표에서 확인했다. 다음은 P61-06-b5 Type2 charstring 외곽선이다.

### 2026-12-13 P61-06-b4a

CFF1 INDEX와 Top/Private DICT 및 CID FDSelect를 해석했다. JRE 6u45 PDF 회귀 370건을 통과했고 NimbusRoman-Regular.otf의 글리프 855개와 지역·전역 서브루틴 위치를 읽었다. 다음은 P61-06-b4b Charset과 Encoding이다.

### 2026-12-13 P61-06-b3

Type0/CIDFontType2에서 CID 선택, GID 스트림, 가로·세로 폭과 원점을 텍스트에 연결했다. JRE 6u45 PDF 회귀 367건과 가로·세로 참조 비교를 통과했다. 다음은 P61-06-b4 CFF 자료 해석이다.

### 2026-12-13 P61-06-b2

사전 정의 CJK 매핑 167개를 원본 판본과 BSD 고지와 함께 동봉하고 JRE 6u45 JAR에서 모두 읽었다. 한국어·일본어·중국어 간체·번체 및 Identity의 코드→CID 표본이 통과했다. PDF 회귀 364건이 통과했다. 다음은 P61-06-b3 Type0/CIDFontType2 렌더 연결이다.

### 2026-12-13 P61-06-b1

내장 인코딩 CMap의 직사각형 코드 공간, CID·notdef 구간과 UseCMap 상속을 구현했다. JRE 6u45 PDF 회귀 362건을 통과했다. 다음은 P61-06-b2 사전 정의 CJK 매핑이다.

### 2026-12-13 P61-06-a5

Type3 글리프 스트림을 공유 콘텐츠 한도로 실행하고 d0의 지역 색, d1의 상속 색과 자르기, 폭과 FontMatrix를 확인했다. PDF 회귀 359건을 JRE 6u45에서 통과했고 432 DPI 참조의 형상 분류 27,360화소가 일치했다. 다음은 P61-06-b1 복합 글꼴 CMap이다.

### 2026-12-13 P61-06-a4b

내장 FontFile2에 단순·복합 TrueType 외곽선과 post 이름 매핑을 연결했다. JRE 6u45 PDF 회귀 356건을 통과했고 Lucida 8종의 글리프 9,922개를 읽었다. 432 DPI의 Lucida 글리프 3개를 Poppler 26.11.0과 비교했다. 다음은 P61-06-a5 Type3 콘텐츠 글리프다.

### 2026-12-13 P61-06-a4a

TrueType 표 디렉터리와 loca·hmtx 및 Unicode·Mac·Symbol cmap을 검증했다. JRE 6u45 PDF 회귀 352건을 통과했다. 다음은 P61-06-a4b TrueType 단순·복합 외곽선이다.

### 2026-12-13 P61-06-a3b

Type1 내장 외곽선과 명시 폭, 상대 곡선·Flex·seac 및 재귀 한도를 검증했다. JRE 6u45 PDF 회귀 350건과 소스 규칙 검사를 통과했다. 다음은 P61-06-a4 TrueType glyf다.

### 2026-12-13 P61-06-a3a

Type1 FontFile에서 이진·16진 eexec, lenIV 및 CharStrings·Subrs 구간을 독립 시험 자료로 검증했다. JRE 6u45 PDF 회귀 347건을 통과했다. 다음은 P61-06-a3b 내장 글리프 외곽선이다.

### 2026-12-13 P61-06-a2

단순 글꼴의 명시 폭과 표준 폭, 텍스트 행렬·간격과 표시 명령을 연결했다. JRE 6u45 PDF 회귀 345건과 소스 규칙 검사를 통과했으며, 콘텐츠 완료 스냅샷의 Maven 전체 검증도 성공했다. 다음은 P61-06-a3 Type1 내장 글꼴이다.

### 2026-12-13 P61-06-a1

표준 14 AFM과 AGL의 원본 자료·고지가 포함된 PDF JAR에서 폭과 네 가지 인코딩, Differences 및 이름 규칙을 검증했다. JRE 6u45 PDF 회귀 342건을 통과했다. 다음은 P61-06-a2 PDF 텍스트 표시 연산이다.

### 2026-12-13 P61-05-f5b

필터 이미지·마스크·패턴·벡터를 한 쪽에서 독립 계산 및 Poppler와 대조해 P61-05를 완료했다. JRE 6u45 PDF 회귀 339건과 소스 규칙 검사를 통과했다. 다음은 P61-06-a PDF 단순 글꼴과 인코딩이다.

### 2026-12-13 P61-05-f5a

복합 경로에서 채우기와 획의 내부 중첩, 외부 BM 및 마스크 1회 적용을 검증했다. JRE 6u45 PDF 회귀 337건과 소스 규칙 검사를 통과했다. 다음은 P61-05-f5b 투명도 통합 표본이다.

### 2026-12-13 P61-05-f4c

명시·색상 키·SMask·JPX 마스크 우선순위와 AIS에 따른 독립 모양을 검증했다. JRE 6u45 PDF 회귀 336건과 소스 규칙 검사를 통과했다. 다음은 P61-05-f5a 복합 채우기·획의 합성이다.

### 2026-12-13 P61-05-f4b

Luminosity 마스크의 고립·비고립 배경과 장치·보정·ICC 명도 계산을 검증했다. JRE 6u45 PDF 회귀 335건과 소스 규칙 검사를 통과했다. 다음은 P61-05-f4c 이미지 마스크 우선순위다.

### 2026-12-13 P61-05-f4a

Alpha 소프트 마스크의 좌표, 전달 함수, 그룹·패턴 적용과 상태 복원을 검증했다. JRE 6u45 PDF 회귀 333건과 소스 규칙 검사를 통과했다. 다음은 P61-05-f4b Luminosity 마스크다.

### 2026-12-13 P61-05-f2b2

음영 패턴의 비고립 녹아웃과 독립 Background·내부 혼합 상태를 검증했다. JRE 6u45 PDF 회귀 331건과 소스 규칙 검사를 통과했다. 다음은 P61-05-f4 그래픽 상태 소프트 마스크다.

### 2026-12-13 P61-05-f2b1

타일 패턴을 비고립 그룹으로 합성하고 배경 독립 셀의 밀집 반복을 유지했다. JRE 6u45 PDF 회귀 330건과 소스 규칙 검사를 통과했다. 다음은 P61-05-f2b2 음영 패턴 녹아웃이다.

### 2026-12-13 P61-05-f3d2b

보간한 CMYK 이미지와 소프트 마스크, 연속 음영의 프로세스 성분을 검증했다. JRE 6u45 PDF 회귀 329건과 소스 규칙 검사를 통과했다. 다음은 P61-05-f2b 자동 패턴 그룹이다.

### 2026-12-13 P61-05-f3d2a

보정 및 양방향 ICC 프로세스 그룹, 장치 기본 대체, 부적격 혼합 공간 진단을 검증했다. JRE 6u45 PDF 회귀 328건과 브라우저 색 시험 12건을 통과했다. 다음은 P61-05-f3d2b 이미지·음영의 원래 성분이다.

### 2026-12-13 P61-05-f3d1

쪽 및 폼에 장치 혼합 색 공간을 적용해 비고립 중첩의 CMYK와 Gray를 검증했다. JRE 6u45 PDF 회귀 326건과 소스 규칙 검사를 통과했다. 다음은 P61-05-f3d2 보정·ICC 공간 및 래스터 샘플이다.

### 2026-12-13 P61-05-f3c

쪽과 폼의 녹아웃 그룹에서 모양과 불투명도, 최초 배경 및 AIS를 독립 처리했다. JRE 6u45 PDF 회귀 325건과 소스 규칙 검사를 통과했다. 다음은 P61-05-f3d 그룹 혼합 색 공간이다.

### 2026-12-13 P61-05-f3b

비고립 그룹에서 원래 배경을 제거하고 누적 알파를 독립 검증했다. JRE 6u45 PDF 회귀 324건 통과. 다음은 P61-05-f3c 녹아웃 그룹이다.

### 2026-12-13 P61-05-f3a

고립 쪽과 중첩 고립 폼의 합성을 검증했다. JRE 6u45 PDF 회귀 323건 통과. 이전 JBIG2 스냅샷의 전체 Maven 검증도 성공했다. 다음은 P61-05-f3b 비고립 그룹이다.

### 2026-12-13 P61-05-f2a

경로·이미지·일반 음영에서 BM과 알파를 적용했다. JRE 6u45 PDF 회귀 322건 통과. 다음은 P61-05-f3 투명도 그룹이다.

### 2026-12-13 P61-05-f1

PDF 혼합 모드 16개와 소스 우선 알파 수치를 검증했다. JRE 6u45 PDF 회귀 319건 통과. 다음은 P61-05-f2 그래픽 상태 연결이다.

### 2026-12-13 P61-05-e8b

JBIG2 메타데이터와 다중 쪽 페이지 렌더를 검증했다. JRE 6u45 PDF 회귀 315건 통과. 다음은 P61-05-f PDF 투명도 그룹이다.

### 2026-12-13 P61-05-e8a

JBIG2 XObject·전역 필터와 독립 복호화를 검증했다. JRE 6u45 PDF 회귀 311건 통과. 다음은 P61-05-e8b 메타데이터·공개 렌더 검증이다.

### 2026-12-13 P61-05-e7d

심벌 사전의 단일 개선·여러 심벌 집계와 부속서 H 세 쪽을 대조했다. JRE 6u45 PDF 회귀 310건 통과. 다음은 P61-05-e8 PDF 이미지 필터 연결이다.

### 2026-12-13 P61-05-e7c2

문자 인스턴스 개선을 두 부호 방식에서 검증했다. JRE 6u45 PDF 회귀 308건 통과. 다음은 P61-05-e7d 심벌 개선·집계다.

### 2026-12-13 P61-05-e7c1

문자 띠의 두 부호와 여덟 방향 배치를 검증했다. JRE 6u45 PDF 회귀 307건 통과. 다음은 P61-05-e7c2 문자 인스턴스 개선이다.

### 2026-12-13 P61-05-e7b

직접 부호 심벌 사전을 실행하고 상속·재내보내기 표본을 검증했다. JRE 6u45 PDF 회귀 305건 통과. 다음은 P61-05-e7c 문자 배치다.

### 2026-12-13 P61-05-d6c4 및 P61-05-d6c

JPX 제한·일반 ICC와 열거 색의 우선순위 선택 및 장치 색 대체를 적용했다. JRE 6u45 PDF 회귀 245건 통과. 다음은 P61-05-d6d PDF 이미지 필터와 마스크 연결이다.

### 2026-12-13 P61-05-d6c3

CIEJab의 직교 채도와 명도에 CIECAM97s 역변환을 적용했다. JRE 6u45 PDF 회귀 244건 통과. 다음은 P61-05-d6c4 내장 ICC 및 색 후보 선택이다.

### 2026-12-13 P61-05-d6c2

CIELab의 코드 범위와 조명체, ROMM RGB와 CMYK를 sRGB에 연결했다. JRE 6u45 PDF 회귀 242건 통과. 다음은 P61-05-d6c3 CIEJab 역변환이다.

### 2026-12-13 P61-05-d6c1

sRGB·회색과 sYCC·e-sYCC·e-sRGB를 변환하고 부호·정밀도·축소 표본을 확인했다. JRE 6u45 PDF 회귀 240건 통과. 다음은 P61-05-d6c2 CIELab·ROMM-RGB·CMYK다.

### 2026-12-13 P61-05-d6b4c, P61-05-d6b4 및 P61-05-d6b

성분 복원 뒤 JPX 감마·조회표를 적용하고 부호·정밀도와 각 타일의 재정의를 검증했다. JRE 6u45 PDF 회귀 237건 통과. 다음은 P61-05-d6c 내장 색 공간이다.

### 2026-12-13 P61-05-d6b4b

비가역 행렬과 오프셋을 적용해 CBD 정밀도의 출력 평면을 조립했다. JRE 6u45 PDF 회귀 233건 통과. 독립 웨이블릿 결과의 채널 순열을 참조한 5,145개 샘플에서 최대 차이 1이었다. 다음은 P61-05-d6b4c의 NLT 역변환이다.

### 2026-12-13 P61-05-d6b4a

JPX 다성분 변환의 CBD·MCT·MCC·MCO 마커를 읽고 타일별 배열, 입출력 색인과 정밀도를 확정했다. JRE 6u45 PDF 회귀 232건 통과. 다음은 P61-05-d6b4b 배열 역변환과 출력 평면 조립이다.

### 2026-12-13 P61-05-d6b3

JPX opct에서 직선 및 사전 곱셈 불투명도와 색 키를 읽고 CRG 성분 등록을 적용했다. JRE 6u45 PDF 회귀 229건 통과. 다음은 P61-05-d6b4 JPEG 2000 확장 역변환이다.

### 2026-12-13 P61-05-d6b2

JPX 첫 스트림과 참조 메타데이터를 파일 내 조각에서 조립했다. JRE 6u45 PDF 회귀 226건 통과. 다섯 조각의 OpenJPEG RGB에서 참조 샘플 5,145개와 일치했다. 다음은 P61-05-d6b3 계층 불투명도다.

### 2026-12-13 P61-05-d6b1

JPX의 첫 합성 계층·코드스트림을 선택하고 공통 선언과 개별 머리부를 결합했다. JRE 6u45 PDF 회귀 224건 통과. 다음은 P61-05-d6b2 파일 내 조각과 참조다.

### 2026-12-13 P61-05-d6a2 및 P61-05-d6a

직접·팔레트·서브샘플 채널과 전체 색에 적용하는 알파를 연결했다. JRE 6u45 PDF 회귀 222건 통과. OpenJPEG RGBA 및 팔레트 표본에서 총 64개 샘플과 일치했다. 다음은 P61-05-d6b1 JPX 첫 계층이다.

### 2026-12-13 P61-05-d6a1

색 선언, 팔레트 정밀도, 성분 매핑과 채널 정의를 읽었다. JRE 6u45 PDF 회귀 219건 통과. 다음은 P61-05-d6a2 채널과 실제 샘플 연결이다.

### 2026-12-13 P61-05-d5c 및 P61-05-d5

타일 성분을 역변환하고 원래 부호·격자·정밀도로 합쳤다. JRE 6u45 PDF 회귀 216건 통과. OpenJPEG RCT·ICT 샘플 10,290개를 대조했다. 다음은 P61-05-d6a JP2 상자의 색·팔레트와 채널 정보다.

### 2026-12-13 P61-05-d5b2 및 P61-05-d5b

서브밴드 계수를 배치하고 여러 해상도의 2차원 타일 성분을 합성했다. JRE 6u45 PDF 회귀 213건 통과. OpenJPEG 가역 표본은 모두 일치했고 비가역 표본은 샘플 차이가 최대 1이었다. 다음은 P61-05-d5c 성분 역변환이다.

### 2026-12-13 P61-05-d5b1

가역 5/3·비가역 9/7의 1차원 합성을 구현했다. JRE 6u45 PDF 회귀 211건 통과. 다음은 P61-05-d5b2 서브밴드와 2차원 타일 합성이다.

### 2026-12-13 P61-05-d5a

역양자화의 가역·스칼라 직접·유도 단계 및 크기 평면 수를 확인했다. JRE 6u45 PDF 회귀 208건 통과. OpenJPEG 무분해 9/7 회색 표본의 샘플 1,218개를 대조했다. 다음은 P61-05-d5b1 웨이블릿 합성이다.

### 2026-12-13 P61-05-d4c2b, P61-05-d4c2, P61-05-d4c 및 P61-05-d4

RGN Maxshift를 적용하고 ROI 및 배경 계수를 복구했다. JRE 6u45 PDF 회귀 204건 통과. 8비트 회색 표본 다섯 개에서 3,045개 계수를 원본과 비교했다. 다음은 P61-05-d5a 역양자화다.

### 2026-12-13 P61-05-d4c2a

예측 가능 종료의 MQ 바이트 경계와 원시 패딩을 검증했다. Java 6 PDF 회귀 201건 통과. 고정 커밋 `a2ae695c`의 전체 `mvn -B -o verify`가 5,898건 통과, 실패 0건, 건너뜀 32건으로 성공했다. 로그는 `build/p61-pdf/d3-full-reactor.log`에 있다. 다음은 P61-05-d4c2b ROI Maxshift다.

### 2026-12-13 P61-05-d4c1

선택 우회, MQ 문맥 재설정과 정리 패스의 1010 표시를 적용했다. JRE 6u45 PDF 회귀 200건 통과. OpenJPEG 모드 다섯 개의 총 계수 3,045개를 대조했다. 다음은 P61-05-d4c2 예측 가능 종료와 ROI다.

### 2026-12-13 P61-05-d4b

산술 부호어의 세 패스로 계수 중점과 부호를 복원했다. JRE 6u45 PDF 회귀 198건 통과. OpenJPEG 2.5.4 무분해 표본 네 개에서 총 2,436개 계수를 대조했다. 다음은 P61-05-d4c1 산술 우회와 MQ 문맥 재설정이다.

### 2026-12-13 P61-05-d4a

서브밴드별 유의성, 부호와 크기 보정 문맥을 규격 표와 대조하고 네 행의 수직 인과 경계를 적용했다. JRE 6u45 PDF 회귀 196건 통과. 다음은 P61-05-d4b 산술 결정의 계수 복원이다.

### 2026-12-13 P61-05-d3d3b, P61-05-d3d3, P61-05-d3d 및 P61-05-d3

PLT의 가변 길이와 실제 패킷의 본문·머리부 경계를 대조했다. JRE 6u45 PDF 회귀 193건 통과. 다음은 P61-05-d4a 코드 블록 문맥이다.

### 2026-12-13 P61-05-d3d3a

개별 종료와 선택적 우회에 맞춰 MQ·원시 부호어 세그먼트를 분할했다. JRE 6u45 PDF 회귀 191건 통과. OpenJPEG 2.5.4의 코드 블록 모드 1·4·5·63에서 패킷 경계 288건을 대조했다. 다음은 P61-05-d3d3b PLT 검증이다.

### 2026-12-13 P61-05-d3d2b 및 P61-05-d3d2

인라인·PPM·PPT의 머리부와 본문을 연결하고 SOP·EPH 및 타일 부분 경계를 검증했다. JRE 6u45 PDF 회귀 189건 통과. 다음은 P61-05-d3d3a 별도 부호어 세그먼트다.

### 2026-12-13 P61-05-d3d2a

코드 블록의 포함·패스·Lblock을 계층별 패킷에서 읽고 MQ 부호어 구간을 연결했다. JRE 6u45 PDF 회귀 186건 통과. OpenJPEG PLT 패킷 경계 3,060건을 대조했다. 다음은 P61-05-d3d2b 타일 부분의 패킷 연결이다.

### 2026-12-13 P61-05-d3d1

PPM·PPT 조각을 색인으로 정렬하고 타일 부분의 그룹과 선언 위치를 검증했다. JRE 6u45 PDF 회귀 184건 통과. 패킷 머리부 이동 표본 24개에서 옮긴 바이트를 대조했다. 다음은 P61-05-d3d2 패킷 헤더와 부호어 연결이다.

### 2026-12-13 P61-05-d3c2 및 P61-05-d3c

POC 볼륨의 겹침·순서·선언 시점을 적용했다. JRE 6u45 PDF 회귀 181건 통과. 두 POC 표본 각각 72개 패킷 순서를 대조하고 독립 디코더의 화소 143개를 원본과 비교했다. 다음은 P61-05-d3d1 외부 패킷 머리부다.

### 2026-12-13 P61-05-d3c1

COD의 기본 진행 순서 다섯 개를 구현했다. JRE 6u45 PDF 회귀 179건 통과. OpenJPEG 2.5.4 공간 순서 표본의 위치·성분·해상도·계층을 표본당 612건 대조했다. 다음은 P61-05-d3c2 POC 진행 변경이다.

### 2026-12-13 P61-05-d3b

프리싱트와 코드 블록이 서브밴드의 계수를 한 번씩 덮도록 좌표를 계산했다. JRE 6u45 PDF 회귀 176건 통과. OpenJPEG 표본 다섯 개의 타일별 패킷 수를 대조했다. 다음은 P61-05-d3c 진행 순서다.

### 2026-12-13 P61-05-d3a

패킷 머리부를 읽고 품질 계층과 인접 블록 간 태그 트리 상태를 보존했다. ITU-T T.800 표 B.5 예제와 JRE 6u45 PDF 회귀 174건 통과. 다음은 P61-05-d3b 프리싱트·코드 블록 격자다.

### 2026-12-13 P61-05-d2

JPEG 2000과 JBIG2의 공용 MQ 산술 디코더로 T.88 H.2의 결정 256개를 검증했다. JRE 6u45 PDF 회귀 171건 통과. 다음은 P61-05-d3a 패킷 비트와 태그 트리다.

### 2026-12-13 P61-05-d1b2b, P61-05-d1b2, P61-05-d1b, P61-05-d1

타일 부분을 선언한 길이 또는 마지막 EOC까지 자르고 타일 안과 전체 코드스트림에서의 순서를 함께 보존했다. JRE 6u45 PDF 회귀 169건 통과. 다음은 P61-05-d2 산술 디코더다.

### 2026-12-13 P61-05-d1b2a

COD·COC 및 QCD·QCC의 우선순위와 선언을 검증했다. JRE 6u45 PDF 회귀 167건 통과. OpenJPEG 2.5.4 가역과 비가역 표본에서 부호화 매개변수를 확인했다. 다음은 P61-05-d1b2b 타일 부분이다.

### 2026-12-13 · P61-05-d1b1 PDF JPEG 2000 SIZ 격자

SIZ의 원점·타일·성분 격자와 컨테이너 일치 여부를 검증했다. Java 6u45 PDF 회귀 164건 통과. 다음은 P61-05-d1b2 부호화 설정과 타일 부분이다.

### 2026-12-13 · P61-05-d1a PDF JPEG 2000 컨테이너 경계

JP2·JPX 상자, 머리부 치수·성분 깊이와 원시 코드스트림 경계를 구현했다. Java 6u45 PDF 회귀 161건을 통과하고 OpenJPEG 2.5.4의 세 입력을 확인했다. 다음은 P61-05-d1b 코드스트림 매개변수와 타일이다.

### 2026-12-13 · P61-05-c5c2 PDF CCITT 비압축 확장과 인라인 종료

비압축 모드의 종료 태그와 T.6 행 연결, 인라인 팩스 뒤 연산 및 부호 한도를 검증했다. Java 6u45 PDF 회귀와 Maven 시험 158건 통과. 다음은 P61-05-d JPEG 2000이다.

### 2026-12-13 · P61-05-c5c1 PDF CCITT 손상 행 복구

EOL 기반 손상 행 재동기화, 연속 손상 대체와 허용 한도를 검증했다. Java 6u45 PDF 회귀 155건 통과. 다음은 P61-05-c5c2 비압축 모드와 인라인 종료다.

### 2026-12-13 · P61-05-c5b PDF CCITT 2차원 팩스 행

기준 행, 2차원 부호, G3 태그와 G4 EOFB를 검증했다. Java 6u45 PDF 회귀 154건 통과. TIFF에서 독립 생성한 두 모드의 원본과 각각 2,263화소가 일치했다. 다음은 P61-05-c5c 확장과 손상 행 복구다.

### 2026-12-13 · P61-05-c5a PDF CCITT 1차원 팩스 행

T.4 흑백 런, EOL·RTC와 행 정렬·극성을 구현했다. Java 6u45 PDF 회귀 152건 통과. Poppler와 표본 9곳이 일치했다. 다음은 P61-05-c5b CCITT 2차원 행이다.

### 2026-12-13 · P61-05-c4b PDF DCT 색 변환과 CMYK·YCCK

CMYK·YCCK 및 2성분 색 경로와 APP14·Decode 우선을 검증했다. Java 6u45 PDF 회귀 148건 통과. 독립 비교에서 JPEG RGB 화소가 일치했고 동일한 비압축 CMYK에서도 출력 색 변환 차이를 재현했다. 다음은 P61-05-c5 CCITTFax다.

### 2026-12-13 · P61-05-c4a PDF DCT 이미지와 JPEG 경계

기존 JPEG 성분 디코더를 DCT 및 인라인 이미지와 연결했다. Java 6u45 PDF 회귀 145건과 브라우저 JPEG 10건이 통과했다. 다음은 P61-05-c4b CMYK·YCCK다.

### 2026-12-13 · P61-05-c3c PDF 소프트 이미지 마스크와 Matte

SMask 우선, 독립 알파 격자, 원본 정밀도의 Matte 색 복원을 구현했다. Java 6u45 PDF 회귀 142건 통과. Poppler와 Matte 시험의 표본 9곳이 일치했다. 다음은 P61-05-c4 DCT다.

### 2026-12-13 · P61-05-c3b PDF 명시 이미지 마스크와 색 키

별도 해상도의 명시 마스크와 Decode 전 색 키를 구현했다. Java 6u45 PDF 회귀 138건 통과. Poppler와 명시 마스크 표본 10곳이 모두 일치했다. 다음은 P61-05-c3c SMask와 Matte다.

### 2026-12-13 · P61-05-c3a PDF 이미지 스텐실

일반·인라인 스텐실에 현재 색·불투명도와 패턴을 적용했다. Java 6u45 PDF 회귀 134건 통과. Poppler와 스텐실·역극성 표본 11곳이 일치했다. 다음은 P61-05-c3b 명시 마스크와 색 범위 키다.

### 2026-12-13 · P61-05-c2b 압축 PDF 인라인 이미지

첫 필터가 소비한 경계에서 EI를 확인하고 연속 필터·예측 복원 및 잘린 스트림을 검증했다. Java 6u45 PDF 회귀와 Maven 검증 131건을 통과했고 Poppler와 표본 9곳이 일치했다. 다음은 P61-05-c3 이미지 마스크다.

### 2026-12-13 · P61-05-c2a 비압축 PDF 인라인 이미지

BI·ID·EI와 사전 약어, 고정 길이 비압축 샘플을 연결했다. 바이너리 영역에 EI가 있어도 호출자가 다음 연산을 이어서 처리한다. Java 6u45 PDF 회귀 128건 통과. 다음은 P61-05-c2b 필터 경계다.

### 2026-12-13 · P61-05-c1 PDF 이미지 XObject

행으로 압축한 1~16비트 샘플, 색 공간·Decode, CTM·클립·알파 및 선택 보간을 적용했다. Java 6u45 PDF 회귀 124건을 통과했고 Poppler와 13개 화소가 일치했다. 다음은 P61-05-c2 인라인 이미지다.

### 2026-12-13 · P61-05-b8b PDF 곡면 패치 음영

유형 6·7의 제어점, 장치 배율에 맞춘 곡면 분할, 공유 곡선과 쌍선형 모서리 색을 구현했다. Java 6u45 PDF 회귀 119건을 통과했고 Poppler와 네 시험 문서를 대조했다. 다음은 P61-05-c 이미지다.

### 2026-12-13 · P61-05-b8a PDF 삼각형 메시 음영

유형 4·5의 자유·격자 삼각형, 색과 함수 입력 보간, Indexed 팔레트, 스트림·정점·공간 색인·래스터 한도를 적용했다. Java 6u45 PDF 회귀 115건을 통과했다. 다음은 P61-05-b8b 곡면 패치다.

### 2026-12-13 · P61-05-b7c PDF 음영 패턴

PatternType 2에서 채우기와 획의 행렬·자르기, Background·BBox, 내부와 외부 불투명도를 검증했다. Java 6u45에서 PDF 회귀 110건이 통과했다. 다음은 P61-05-b8 메시 음영이다.

### 2026-12-13 · P61-05-b7b PDF 원 음영

확대·축소·이동 원의 교차와 끝 연장을 적용했다. Java 6u45 PDF 회귀 108건 통과. Poppler의 물리 위치 일치 샘플 21개 중 20개가 화소 단위로 같았다. 다음은 P61-05-b7c 음영 패턴이다.

### 2026-12-13 · P61-05-b7a PDF 함수 기반·축 방향 음영

유형 1·2를 함수 좌표·CTM·자르기 및 장치 샘플에 연결했다. Java 6u45 PDF 회귀 105건 통과. P61-05-b6b 고정 사본의 전체 Maven 검증도 통과했다. 다음은 P61-05-b7b 원 음영이다.

### 2026-12-13 · P61-05-b6c PDF 밀집 패턴 이미지 타일

정수 화소에 맞는 밀집 격자를 이미지 셀로 반복하며 벡터·회전·Poppler 출력과 대조했다. Java 6u45 PDF 회귀 101건 통과. 다음은 P61-05-b7 음영이다.

### 2026-12-13 · P61-05-b6b PDF 무색 타일과 패턴 획

기본 색과 불투명도로 무색 셀을 칠하고 패턴 획·세선과 참조 폼의 스텐실 규칙을 적용했다. JRE 6u45 PDF 회귀 99건 통과. 다음은 P61-05-b6c 밀집 타일이다.

### 2026-12-13 · P61-05-b6a PDF 색 있는 타일

Matrix·BBox·간격을 읽어 콘텐츠 초기 상태에 따라 색 있는 타일을 배치했다. JRE 6u45 PDF 회귀 96건 통과. 다음은 P61-05-b6b 무색 타일과 획이다.

### 2026-12-13 · P61-05-b5b PDF 별색과 DeviceN 농도

다성분 농도 함수와 None·All의 합성 출력을 적용했다. JRE 6u45 PDF 회귀 93건 통과. 다음은 P61-05-b6 타일 패턴이다.

### 2026-12-13 · P61-05-b5a PDF 색인 팔레트

압축과 문자열 팔레트의 색인과 CIE 성분 범위를 적용했다. JRE 6u45 PDF 회귀 90건 통과. 다음은 P61-05-b5b 별색과 다성분 농도다.

### 2026-12-13 · P61-05-b4b PDF ICC와 장치 기본 색 공간

ICC 변환·대체와 장치 기본 색 공간을 쪽과 폼의 리소스에 연결했다. JRE 6u45 PDF 회귀 87건 통과. 다음은 P61-05-b5 팔레트와 별색이다.

### 2026-12-13 · P61-05-b4a PDF 보정 CIE 색 공간

CalGray·CalRGB·Lab을 쪽 리소스와 연결하고 브라우저의 색 적응을 재사용했다. Java 6u45에서 PDF 84건과 브라우저 색 프로파일 12건을 통과했다. 다음은 P61-05-b4b ICCBased와 기본 치환이다.

### 2026-12-13 · P61-05-b3 PDF 유형 4 계산 함수

유형 4의 공식 연산자와 조건을 제한된 타입 지정 스택에서 실행한다. Java 6u45 PDF 회귀 81건 통과. 다음은 P61-05-b4 보정 색 공간이다.

### 2026-12-13 · P61-05-b2 PDF 샘플 함수와 비트 표

비트 압축을 해석하고 축 순서에 따라 선형·3차로 보간한다. JRE 6u45에서 PDF 회귀 75건 통과, PDF 모듈 Maven 검증 성공. 다음은 P61-05-b3 유형 4 계산 함수다.

### 2026-12-13 · P61-05-b1 PDF 함수의 지수 보간과 구간 연결

공통 입력·출력 구간과 유형 2·3의 보간·인코딩·그래프를 구현했다. Java 6u45 PDF 회귀 71건 통과. 고정한 P61-05-a2 소스에서 데스크톱 배포와 비디오 프로필을 포함한 전체 Maven 검증도 통과했다. 다음은 P61-05-b2 유형 0 함수다.

### 2026-12-13 · P61-05-a4b PDF 선택적 콘텐츠 용도 설정

보기·인쇄·내보내기별 AS 설정을 해석했다. Java 6u45에서 PDF 회귀 68건 통과. 다음은 P61-05-b의 함수·색 공간이다.

### 2026-12-13 · P61-05-a4a PDF 선택적 콘텐츠 기본 상태

기본 구성, OCG·OCMD의 정책 및 가시성 식, Intent와 표시 콘텐츠·폼의 가시성을 적용했다. JRE 6u45에서 PDF 회귀 66건 통과. 다음은 AS 용도 설정이다.

### 2026-12-13 · P61-05-a3 PDF 폼 XObject

명명한 폼의 Matrix·BBox·Resources와 중첩 호출의 상태 복사를 적용한다. JRE 6u45에서 PDF 회귀 62건을 통과했다. 다음은 P61-05-a4 선택적 콘텐츠다.

### 2026-12-13 · P61-05-a2 PDF 경로와 기본 그래픽 상태

CTM·경로·획·채우기·자르기, 장치 색, 선과 불투명도 리소스를 적용한다. PDF 회귀 58건 통과. 회전 두 방향의 기준 화소 32개와 비교했고 자르기 직후 한 화소에만 안티앨리어싱 차이가 있었다. 다음은 P61-05-a3 폼이다.

### 2026-12-13 · P61-05-a1 PDF 콘텐츠와 쪽 좌표

콘텐츠 스트림을 순서대로 해석하고 회전·CropBox·UserUnit을 적용한 제한 출력 영역을 만든다. Java 6u45 제한 힙에서 54건 통과. 다음은 P61-05-a2 경로와 기본 그리기다.

### 2026-12-13 · P61-04-e PDF 표준 보안 처리기 검증 완료

JRE 6u45의 64 MiB 힙에서 51건을 통과했고 외부 R2~R6 문서의 암호와 콘텐츠를 확인했다. 다음은 P61-05-a1 콘텐츠 해석과 페이지 좌표계다.

### 2026-12-13 · P61-04-d2 AES-256 암호 확인 및 Perms

R5·R6 인증과 AESV3 스트림·문자열을 구현했다. Java 6u45 PDF 회귀 50건 통과, 외부 문서와 Poppler 비교 확인. 다음은 P61-04-e 제한 힙과 실제 문서 종합 검증이다.

### 2026-12-13 · P61-04-d1 PDF 암호의 Unicode 3.2 SASLprep

RFC 3454 자료 생성과 PDF 암호의 Unicode 3.2 SASLprep을 구현했다. JRE 6u45 PDF 회귀 47건 통과. 다음은 P61-04-d2 AES-256 인증과 권한 확인이다.

### 2026-12-13 · P61-04-c R4 암호 필터

기본·명시 암호 필터, 메타데이터와 첨부, 객체 스트림을 Java 6u45에서 검증했다. PDF 회귀 43건 통과. 다음은 P61-04-d1 PDF 2.0 암호 전처리다.

### 2026-12-13 · P61-04-b AES 블록과 CBC

독립 AES-128·256 블록 엔진과 PDF CBC 패딩 검사를 추가했다. JRE 6u45에서 NIST와 JCE 비교를 포함한 PDF 회귀 41건 통과. 다음은 P61-04-c R4 암호 필터다.

### 2026-12-13 · P61-04-a RC4 암호 확인과 객체 복호화

R2와 R3 문서에서 40·128비트 RC4와 빈 사용자 암호·소유자 암호를 검증했다. Java 6u45 PDF 회귀 38건 통과, 실제 Adobe 공개본의 목적지와 콘텐츠 복호화 확인. 다음은 P61-04-b AES다.

### 2026-12-13 · P61-03-c2 PDF 파일 구조 검증과 중단 처리

크기 초과·압축 출력·순환·중단과 재시도를 포함해 JRE 6u45와 64 MiB 힙에서 PDF 파일 구조 시험 34건을 통과했다. 다음은 P61-04-a RC4 표준 보안 처리기다.

### 2026-12-13 · P61-03-c1 교차 참조 복구

잘못된 startxref 및 누락되거나 손상된 표를 제한 검색으로 복구한다. Java 6u45 PDF 회귀 31건 통과. 다음은 P61-03-c2 손상 입력 한도와 중단 검증이다.

### 2026-12-13 · P61-03-b2 LZW, TIFF 및 PNG 예측

Flate와 LZW에 예측 복원을 연결하고 PNG Up 방식의 교차 참조 스트림을 확인했다. JRE 6 PDF 회귀 27건 통과. 다음은 P61-03-c1 손상 교차 참조 복구다.

### 2026-12-13 · P61-03-a4 PDF 카탈로그와 문서 트리

쪽 순서와 상속 속성, 목적지 이름과 숫자 트리, 순환·중복·범위 오류를 Java 6u45에서 검증했다. PDF 회귀 21건 통과. 다음은 P61-03-b2 LZW와 TIFF·PNG 예측기다.

### 2026-12-13 · P61-03-a3 교차 참조 스트림과 압축 객체

XRef와 ObjStm 스트림, 혼합 xref의 개정 우선순위를 구현했다. Java 6u45 PDF 회귀 18건 통과. 다음은 P61-03-a4 카탈로그와 페이지·이름·번호 트리다.

### 2026-12-13 · P61-03-b1 기본 PDF 스트림 필터

Flate, ASCIIHex, ASCII85, RunLength와 필터 연쇄를 추가했다. JRE 6에서 복합 해제와 잘림·해제 예산의 오류를 포함해 PDF 회귀 14건 통과. 다음은 xref·객체 스트림의 P61-03-a3이다.

### 2026-12-13 · P61-03-a2 PDF 교차 참조 표와 간접 스트림

JRE 6에서 전통 교차 참조 표, 간접 스트림 길이, 증분 갱신의 새 세대와 삭제, 손상된 참조 구역과 순환을 포함해 PDF 회귀 10건을 통과했다. 다음은 교차 참조 스트림이 사용할 P61-03-b1 필터다.

### 2026-12-13 · P61-03-a1 PDF 어휘와 직접 객체

메모리와 파일에서 같은 바이트 어휘와 구조를 읽고, 잘못된 구간·문자열·참조·중첩에 위치와 원인을 반환한다. Java 6u45 PDF 시험 6건 통과. P60의 전체 배포 프로필 회귀는 5,705건 통과, 32건 건너뜀으로 마쳤다. 다음은 P61-03-a2 xref 표와 간접 객체다.

### 2026-12-13 · P61-02 선택형 PDF 모듈 빌드

`pdf/`에서 Maven JAR와 공용 회귀 실행기를 연결하고 브라우저의 역방향 컴파일 참조를 sourcecheck로 검사한다. JDK 6u45로 만든 실제 JAR의 분리와 PDF 예외 분류를 확인했다. 다음은 P61-03-a1 어휘와 객체다.

### 2026-12-13 · P61-01 PDF 엔진 범위 확정

PDF 1.7 공개본과 PDF 2.0 공개 정오표, 글꼴 데이터 고지와 선택 모듈의 의존 방향, JRE 6 비교 검증 계획을 [PDF 설계 기록](progress/pdf.md)에 정리했다. 다음은 P61-02 모듈 골격이다.

### 2026-12-13 · P60-07 개발자 도구 완료

- `build/p60-devtools/desktop-ui.log`와 세 탭 캡처에서 F12 열기·닫기와 실제 표시를 확인했다. 페이지가 받을 때 저장소에 남기는 F12 기록은 `no`였다. 요청·창 검증에는 JDK 6u45의 `DevToolsWindowTest`, `NetworkLogTest`, `NetworkDocumentIntegrationTest` 및 데스크톱의 `PageToolsTest`, `WindowLifecycleTest`를 사용했다.

### 2026-12-13 · P60-06 데스크톱 F12 연결

- 활성 탭·팝업과 개발자 창의 소유 관계를 사용한다. 키 반복의 두 번째 눌림을 무시하고 창 에디터까지 포함해 브라우저가 페이지보다 먼저 F12를 받는다.
- Java 6u45 데스크톱 회귀 74건과 배포 실행을 통과했다(`build/p60-devtools/desktop-reactor.log`). 로컬 HTTP 확인 페이지에서 실제 F12로 열고 닫고, Console·Sources·Network를 촬영했다(`build/p60-devtools/desktop-ui.log`).

### 2026-12-13 · P60-05 Network 조작부

- 실제 Swing 표에서 요청을 고르면 HTTP 헤더와 미리보기 그리고 구간별 소요 시간·바이트가 보인다. 기록을 지우거나 창을 닫은 사이의 응답이 새 표에 나타나지 않는 것을 확인했다. Java 6u45에서 창 및 전송 기록의 집중 시험 13건 통과(`build/p60-devtools/network-window.log`).

### 2026-12-13 · P60-04 Sources 탐색과 검색

- 파일 트리와 전체 검색은 P57의 문자 오프셋·줄 색인을 사용한다. 전체 검색의 결과는 200건으로 제한한다. 16,384 UTF-16 단위 이상인 한 줄을 지나 CRLF 뒤 줄을 찾는 시험과 외부 JS·CSS의 실제 창 시험을 포함해 Java 6u45에서 19건 통과했다(`build/p60-devtools/sources-regression.log`).

### 2026-12-13 · P60-03-b 콘솔 평가와 값 미리보기

- 현재 문서의 작업 스레드에서 평가하고 완료 값만 EDT로 보낸다. 일반 객체와 배열의 자체 프로퍼티를 두 단계·객체당 50개·전체 250개 한도에서 표시한다. JDK 6u45의 Swing과 프레임 관련 18건을 통과했다(`build/p60-devtools/evaluation.log`).

### 2026-12-13 · P60-03-a 개발자 도구 공개 창과 Console

- JRE 6u45의 실제 대화상자에서 메시지 수준과 검색 문구가 함께 적용되고 로그 보존을 선택한 뒤 새 문서로 이동해도 이전 메시지가 보이는지 확인했다. 창 숨김과 호출형 닫기가 모두 리스너를 해제했다. JRE 6u45 헤드리스 실행은 창을 만들지 않았다(`build/p60-devtools/console-window.log`, `console-headless.log`).

### 2026-12-13 · P60-02-c2 Sources 원문 데이터

- 탐색 응답 및 현재 페이지에서 요청한 스크립트·스타일 원문을 제한적으로 복사한다. 네트워크 표시용 64 KiB 미리보기와 원문 보관 한도를 독립적으로 적용한다. JDK 6u45에서 새 탐색 뒤 이전 페이지의 늦은 자원이 보관함에 들어오지 않는 것을 포함해 9건을 통과했다(`build/p60-devtools/c2-tests.log`).

### 2026-12-13 · P60-02-c1 텍스트 응답 미리보기 한도

- 응답의 HTTP 문자셋과 HTML·XML의 인코딩 결정을 재사용한다. 64 KiB만 보관하는 스트림 시험에서 수신자에게 도착한 데이터는 128 KiB 원본과 일치했다. 8 MiB 한도에서는 오래된 미리보기만 제거했다(`build/p60-devtools/c1-tests.log`, Java 6u45 49건).

### 2026-12-13 · P60-02-b2 정보 응답과 사전 요청 관찰

- 기존 103 콜백을 전달하면서 별도 헤더·상태를 기록한다. 교차 오리진 사전 요청은 실제 전송한 경우에만 기록한다. HTTP·CORS·선행 요청 집중 검증 57건 통과(`build/p60-devtools/b2-tests.log`).

### 2026-12-13 · P60-02-b1 웹 API와 다운로드 요청

- 한 문서가 Fetch·XHR·EventSource, 워커와 워커의 `importScripts`를 실행하는 경우 각각 별개의 기록을 만들었다. 공통 다운로드 관리자가 HTTP 첨부 응답을 저장하는 경우에는 다운로드 행이 추가된다. Java 6u45에서 55건이 통과했다(`build/p60-devtools/b1-regression.log`).

### 2026-12-13 · P60-02-a2b 요청과 문서·프레임의 연결

- 프레임의 원소가 같은 주소를 반복해서 요청하는 경우에도 선택할 수 있도록 트리 번호와 프레임 탐색 번호를 복사한다. 기록은 문서나 Swing 컴포넌트를 참조하지 않는다. Java 6u45에서 프레임 네비게이션과 기록 회귀 31건을 통과했다(`build/p60-devtools/a2b-tests.log`).

### 2026-12-13 · P60-02-a2a HTTP 응답 구간과 본문 크기

- `build/p60-devtools/a2a-tests.log`에서 멀티홉 요청, 조건부 304, gzip 바이트, 취소·CSP 차단과 기존 HTTP 회귀 47건이 통과했다.
- P59 예제까지 포함한 `mvn -B -o -Pdesktop-dist,desktop-video verify`는 Java 6u45 검증 5,690건, 조건부 건너뜀 31건으로 성공했다(`build/p59-player/full-reactor.log`). 외부 Opus 벡터와 해당 테스트 런타임의 선택 TLS·비디오 조건이 건너뜀의 원인이다.

### 2026-12-13 · P60-02-a1 공통 요청 관찰 모델

- `NetworkLog`가 요청 시작 순서와 진행·완료 상태를 불변 스냅샷으로 제공한다. 리디렉션 주소와 헤더·본문 길이를 기록하고, 마스킹·행 제거 뒤에는 원래 민감한 헤더와 완료 콜백을 보관하지 않는다.
- Java 6u45의 `NetworkLogTest`와 `HttpCacheTest` 21건이 통과했다(`build/p60-devtools/a1-tests.log`). 이 항목의 요청 헤더는 요청 설정에서 읽었다. 실제 HTTP 구간과 프레임 식별은 다음 항목에서 다룬다.

### 2026-12-13 · P60-01 개발자 도구 계약

- `docs/progress/devtools.md`에 참고 자료의 날짜와 세 탭의 범위, 수명, 오류, 헤더 마스킹과 본문 한도를 기록했다. 선택 관찰자가 없는 경우 기존 요청 경로에서 기록을 만들지 않는다. 창을 열고 닫는 공개 계약은 API 계약 5.42에 추가했다.

### 2026-12-13 · P59-04 독립 플레이어 실제 창 검증

- `MediaPlayerExample`은 오디오와 비디오 탭의 생성부터 창을 닫을 때의 폐기까지 보여 준다. `tools/uicheck`로 실제 버튼과 슬라이더를 조작했고 `build/p59-player/ui-final.log`에서 다운로드·재생·폐기를 확인했다.
- 선택 모듈의 AV1 프레임과 4:3 비율, 오디오 슬라이더의 7초 위치를 캡처로 확인했다. 다운로드한 WAV와 원본의 SHA-256은 `ecce058691178795acf7f5b148d1478adc1d77a67048f2792e11907c5b792d5f`로 일치했다.

### 2026-12-13 · P59-03 독립 VideoPlayer

- AV1과 VP9·Opus를 Swing의 `VideoPlayer`에서 사용했다. 원본을 선택할 때 기존 웹 브라우저와 같은 선택 공급자를 사용하고, 모듈 설정을 바꾸면 이후에 선택하는 원본에 적용한다. 미지원 상태에도 다운로드를 열 수 있다.
- JDK 6u45에서 `WebmSwingTest` 등 24건과 모듈이 빠진 클래스패스의 6건을 통과했다(`build/p59-player/video-tests.log`, `no-video-tests.log`).

### 2026-12-13 · P59-02-b 오디오 수신 중 재생

- `MediaResponseBody`는 수신 중 판독기를 페이지 미디어와 독립 오디오에 제공한다. 길이를 아는 대용량 PCM은 이어서 복호하고 종료한 전송의 저장소를 재생기가 소유한다. 길이 미상이나 조기에 열 수 없는 형식은 복호 전에 본문이 완성되기를 기다린다.
- Java 6u45 집중 시험 46건을 통과했다(`build/p59-player/progressive-tests.log`). 원본 교체와 전송 조기 종료가 현재 원본과 장비를 해제하는지, AudioPlayer의 출력 장치 실패를 회복한 뒤 같은 원본을 재생하는지 확인했다.

### 2026-12-13 · P59-02-a 브라우저와 독립된 오디오 컴포넌트

- `AudioPlayer`에서 `MediaPlayer`의 상태를 EDT에 전달한다. 로컬 파일, 공유 쿠키가 있는 루프백 HTTP, Java Sound 대체 시험 출력과 Swing 다운로드를 연결했다. 긴 전송과 폐기의 네트워크 취소는 별도 스레드에서 실행한다.
- JDK 6u45의 집중 시험 42건에서 새 오디오 컴포넌트 2건을 포함해 페이지 표시·팝업·다운로드 회귀를 확인했다(`build/p59-player/initial-tests.log`). 선택 비디오 컴포넌트와 플레이어 예제는 후속 작업에 둔다.

### 2026-12-13 · P58-06 텍스트·미디어 표시 완료

- `build/p58-final-full.log`에서 브라우저 4,498건, 엔진과 TLS 1,030건 통과를 확인했다. 브라우저 건너뜀 29건은 외부 시험 벡터와 선택 TLS 런타임 조건이다.
- 최초 빌드에서 `WebmSwingTest`가 브라우저의 시험 클래스 `TestHttpServer`를 볼 수 없었다. 해당 자료를 이미 의존하는 엔진 시험 JAR로 옮겼다. `mvn -B -o -Pdesktop-dist,desktop-video -Dtest.filter=WebmSwingTest verify`는 비디오 17건과 배포·실행 관문을 통과했다(`build/p58-review-reactor.log`). 브라우저 집중 실행으로 FTP의 WAV와 로그 표시를 확인했다.
- `build/p58-ui/ui-final.log`와 창 캡처에서 WAV 재생·일시정지·탐색·저장, AV1과 미지원 MP4 표시를 확인했다. 저장 WAV는 SHA-256이 원본과 같았다. 프레임·팝업과 우클릭 경로는 P58-04~05의 실제 Swing 이벤트 시험과 함께 확인했다.

### 2026-12-13 · P59-01 독립 플레이어 공개 계약

`API_CONTRACT.md` 5.40절에 오디오·비디오 플레이어의 원본, Swing 제어, 상태 알림과 요청 정책을 기록했다.

### 2026-12-13 · P58-05 프레임과 팝업의 미디어 표시

프레임에서 다운로드한 비디오의 주소·바이트, 실제 팝업의 다운로드 창 소유권, 데스크톱이 지정한 세 화면의 CSV 원문을 Java 6u45에서 확인했다.

### 2026-12-13 · P58-04 미디어 문서의 다운로드 메뉴

AWT 팝업 트리거를 통해 미지원 비디오에서 파일을 저장하고 내려받은 바이트를 응답과 비교했다.

### 2026-12-13 · P58-03-b·c 영상 문서의 응답 타입과 대체 표시

Java 6u45에서 프레임의 원본 AV1 응답과 미지원·손상 비디오의 대체 화면을 검사했다. 고정 좌표 한 점에서 높이 차이로 실패하던 검증은 배경과 경계선 화소 개수를 확인하도록 수정했다.

### 2026-12-13 · P58-03-a3 독립 오디오 다운로드 단추

포인터와 D 키로 다운로드한 WAV의 원래 파일 이름과 바이트를 비교했다. 고정 기준점 `6101099f`의 Maven `-B -o -Pdesktop-video verify` 결과는 5,673건 통과, 실패 0, 건너뜀 31건이다(`build/p58-text-full-6101099f.log`).

### 2026-12-13 · P58-03-a2 독립 오디오 응답 재사용

Java 6u45에서 17 MiB 캐시 금지 WAV를 스풀로 수신하고 원 요청 한 번으로 재생 메타데이터를 제공했다.

### 2026-12-13 · P58-03-a1 단독 오디오 응답 판정

메모리에서 WAV·Ogg의 디코더 열기를 확인했다. 손상 헤더와 미지원 codecs는 이전 페이지를 유지하고 다운로드한다.

### 2026-12-13 · P58-02-b 텍스트 원문의 문자셋

HTTP·파일·클래스패스·FTP 및 중첩 문서의 평문 표시, 원문 다운로드 계약, 응답 한도를 Java 6u45에서 확인했다.

### 2026-12-13 · P58-02-a CSV·로그 응답 판정

Java 6u45에서 평문 CSV·로그, 명시 첨부와 바이너리 다운로드, XHTML 루트 처리의 분기를 확인했다.

### 2026-12-13 · P58-01 비HTML 문서 표시 계약

최상위·프레임·팝업의 공통 판정과 원문·첨부 보존, 오디오·비디오·PDF 분기를 [비HTML 콘텐츠 문서](progress/content-view.md)에 기록했다.

### 2026-12-13 · P57-04 실제 원문 창 확인

JRE 6u45의 실제 데스크톱 창에서 Shift+F10 메뉴와 Ctrl+U로 공용 원문 창을 열었다. 찾기 강조와 줄 번호를 확인하고 파일 선택기로 저장한 원문을 SHA-256으로 대조했다.

### 2026-12-13 · P57-03 프레임 원문과 기본 컨텍스트 메뉴

포인터·키보드가 가리키는 문서에 원문 보기를 제공하고 취소·문서 교체 시 선택을 무효화했다. 데스크톱 Ctrl+U를 공용 소스 창에 연결했다.

### 2026-12-13 · P56-03 데스크톱 배포판

두 압축 파일, JRE 6u45·25에서의 런처 실행, tar의 0755와 인코딩을 검증했다. 전체 Maven 결과와 WSL 제약은 [배포판 검증 기록](progress/dist.md)에 있다.
저장소의 생성 스크립트 `desktopapp/dist.sh`에 실행 비트도 기록했다.

### 2026-12-13 · P57-02-c 원문 보기 공개 메서드

JRE 6u45의 실제 Swing 창에서 원문 스냅샷, 창의 대체와 폐기, 백그라운드 호출 시 EDT 전달을 확인했다.

### 2026-12-13 · P57-02-b Swing 원문 보기

JRE 6u45에서 여러 표시 구간의 검색 이동·순환 및 UTF-8 내보내기 바이트를 확인했다.

### 2026-12-13 · P57-02-a 원문 색인과 리터럴 검색

JRE 6u45에서 3 MiB 단일 줄을 포함한 원문 구간과 경계 횡단 검색, 대소문자 구분을 3건으로 검증했다.

### 2026-12-13 · P57-01 소스 보기 계약

`API_CONTRACT.md` 5.39절에 기존 작성자 메뉴와 새 기본 메뉴의 결합 및 원문 스냅샷 창 정책을 기록했다. P57-02를 원문 모델, Swing 뷰, 호스트 연결로 세분화했다.

### 2026-12-13 · P56-02 배포판 런처

두 런처는 스크립트 위치에서 실행 JAR를 찾고 현재 디렉터리와 인수를 보존한다. cmd와 POSIX 셸의 Java 미설치 경로 및 MSWIN949·UTF-8 인코딩을 확인했다.

### 2026-12-13 · P56-01 배포판 구성 확정

[배포판 구성과 검증 기준](progress/dist.md)을 확정했다. 두 형식에 실행 JAR와 공통 런처를 넣고 비디오 재생은 앱 설정으로 제어한다.

### 2026-12-12 · P49 및 P50 전체 Java 6 검증

`7bfef971`의 제품 코드에 대해 `SWP_TLS_SERVER_JAVA_HOME`, `SWP_OPUS_VECTORS`, `SWP_OPUS_VECTORS_8251`을 지정한 `mvn -B -o verify`가 성공했다. JRE 6u45에서 5,455건을 통과했고 실패·건너뜀은 0건이었다. 로그는 `build/p51-viewport-full.log`에 있다.

### 2026-12-12 · P46–P48 및 P49-01 전체 Java 6 검증

`92f46b65`의 제품 코드에 대해 `SWP_TLS_SERVER_JAVA_HOME`, `SWP_OPUS_VECTORS`, `SWP_OPUS_VECTORS_8251`을 지정한 `mvn -B -o verify`가 성공했다. JRE 6u45에서 5,443건을 통과했고 실패·건너뜀은 0건이었다. 전체 실행은 `build/p49-full.log`에 있다.

### 2026-12-12 · P44-03 및 P45-03 전체 Java 6 검증

`d0222096`의 제품 코드에 대해 `SWP_TLS_SERVER_JAVA_HOME`, `SWP_OPUS_VECTORS`, `SWP_OPUS_VECTORS_8251`을 지정한 `mvn -B -o verify`가 성공했다. JRE 6u45에서 5,435건을 통과했고 실패·건너뜀은 0건이었다. 전체 실행은 `build/p45-full.log`에 있다.

### 2026-12-12 · P42-03 및 P43-03 전체 Java 6 검증

`9057981a`의 제품 코드에 대해 `SWP_TLS_SERVER_JAVA_HOME`, `SWP_OPUS_VECTORS`, `SWP_OPUS_VECTORS_8251`을 지정한 `mvn -B -o verify`가 성공했다. JRE 6u45에서 5,428건을 통과했고 실패·건너뜀은 0건이었다. 전체 실행은 `build/p43-full.log`에, 실제 창의 키 취소와 한글 조합 뒤 공백 입력은 `build/p42-ime-after.log` 및 `build/p42-native-desktop.log`에 있다.

### 2026-12-12 · P41-04 전체 Java 6 검증

`4bb8d024`의 제품 코드에 대해 `SWP_TLS_SERVER_JAVA_HOME`, `SWP_OPUS_VECTORS`, `SWP_OPUS_VECTORS_8251`을 지정한 `mvn -B -o verify`가 성공했다. JRE 6u45에서 5,423건을 통과했고 실패·건너뜀은 0건이었다. 로그는 `build/p41-full.log`에 있다.

### 2026-12-12 · P40-04 전체 Java 6 검증

`7a3b64dd`의 제품 코드에 대해 `SWP_TLS_SERVER_JAVA_HOME`, `SWP_OPUS_VECTORS`, `SWP_OPUS_VECTORS_8251`을 지정한 `mvn -B -o verify`가 성공했다. JRE 6u45에서 5,420건을 통과했고 실패·건너뜀은 0건이었다. 로그는 `build/p40-full.log`에 있다.

### 2026-12-12 · P39-02-c 전체 Java 6 검증

`8c2fcb16`의 제품 코드에 대해 `SWP_TLS_SERVER_JAVA_HOME`, `SWP_OPUS_VECTORS`, `SWP_OPUS_VECTORS_8251`을 지정한 `mvn -B -o verify`가 성공했다. JRE 6u45에서 5,413건 통과, 실패·건너뜀 0건이다. 출력은 `build/p39-full.log`에 있다.

### 2026-12-12 · P39-02 실제 입력 제안

`FormPickerIntegrationTest`에서 유효한 제안의 필터링·타입·선택과 이벤트를 다뤘다. JRE 6u45 실제 Swing·데스크톱 창의 `tools/uicheck/pages/datalist.html`에서 목록을 열고 닫은 뒤 텍스트·수치·색을 골라 `/echo/datalist?city=Jeju&quantity=16&color=%232060a0` 전송을 확인했다. P39 전체 회귀는 별도로 진행 중이다.

### 2026-12-12 · P38-05 전체 Java 6 검증

`b1d63bb0`의 제품 코드에 대해 `SWP_TLS_SERVER_JAVA_HOME`, `SWP_OPUS_VECTORS`, `SWP_OPUS_VECTORS_8251`을 지정한 `mvn -B -o verify`가 성공했다. JRE 6u45에서 5,407건을 통과했고 실패·건너뜀은 0건이었다. 상세 출력은 `build/p38-full.log`에 있다. 실제 5 MiB와 65 MiB 업로드는 아래 선택기·드롭 검증에 기록했다.

### 2026-12-12 · P39-01 datalist DOM 정합

- Java 6의 `FormBindingTest` 및 `FormSelectTest` 20건에서 HTMLCollection의 라이브 동작과 입력 요소의 list 연관을 검증했다.

### 2026-12-12 · P39 HTML5 입력 제안 등록

- HTML5 2014 폼의 datalist 요구와 기존 `FormBindingTest`를 대조했다. [폼 권고안](https://www.w3.org/TR/2014/REC-html5-20141028/forms.html#the-datalist-element)

### 2026-12-12 · P38-05 실제 선택기·드롭과 대용량 업로드

- `tools/uicheck`의 루프백 수신 구간에서 multipart POST 본문 전체가 도착했음을 확인했다. 로그 및 캡처는 `build/p38-ui/swing-verification.log`, `desktop-verification.log`, `restart-restore.log`, `swing-upload.png`, `desktop-upload.png`에 있다.

### 2026-12-12 · P38-04 데스크톱의 업로드 탭

- `mvn -B -o -pl desktopapp -am verify -Dtest.filter=Settings`를 통과했다. `tools/uicheck`의 실제 창에서 파일당 및 드롭 합계 한도의 저장·복원·취소·재시작과 루프백 POST를 검증했다.

### 2026-12-12 · P38-03 공개 파일 읽기 한도

- 두 한도를 바이트 단위 양의 long 값으로 정했다. Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=File`과 새 창 폼 시험에서 공개 API와 파일 입력 경계를 검증했다.

### 2026-12-12 · P38-02-b multipart 전송 스트리밍

- `mvn -B -o -pl browser -am test -Dtest.filter=Form` 및 Java 6의 `-Xmx32m` 집중 시험에서 최초 업로드·307 재전송의 파일 바이트를 루프백 서버에서 확인했다. HTTP 취소와 서버 연결 닫힘을 별도 검증했다.

### 2026-12-12 · P38-02-a 선택 파일 스냅샷

- `mvn -B -o -pl browser -am test -Dtest.filter=File`, 최종 `-Dtest.filter=NativeFileDrop` 및 Java 6의 `-Xmx32m` 직접 실행을 통과했다. iframe 시험이 서브문서 배치 및 새 주소 확정을 기다리도록 보강했다.

### 2026-12-12 · P38-01 최초 POST 본문 보존

- `mvn -B -o -pl browser -am test -Dtest.filter=Form`과 JRE 6의 세 통합 스위트를 실행했다. 테스트 서버가 multipart 경계 4 MiB 양쪽과 5 MiB 파일의 원래 바이트를 받았으며 프레임과 새 창도 첫 요청을 POST로 보냈다. 이력은 큰 본문을 제외하고 새로고침은 큰 제출을 다시 보내지 않았다.

### 2026-12-12 · P38 대용량 파일 업로드 및 한도 설정 등록

- `tools/uicheck`의 `file-drop.html`을 루프백으로 열고 5 MiB인 `five-mib.bin`을 파일 입력란에 놓았다. 선택을 확인한 뒤 폼을 제출했으나 서버는 `GET /echo`, Content-Type 없음, 본문 0바이트를 받았다. `PostData`가 첫 전송 전에 이력 보관 한도인 4 MiB를 적용하고 `NetworkPageLoader`가 본문이 사라진 요청을 GET으로 만든다.
- P38-01에서 첫 전송과 이력 보관을 분리한 뒤 P38-02에서 스트리밍을 구현한다. P38-03과 P38-04에서 컴포넌트 및 데스크톱 앱의 한도 설정을 이어 간다.

### 2026-12-12 · P37 전체 Maven 회귀 검증

- `SWP_TLS_SERVER_JAVA_HOME`에 Zulu 25를 지정하고 두 공식 Opus 벡터 폴더를 설정해 `mvn -B -o verify`를 실행했다. Java 6 시험 5,394건이 통과했고 실패와 건너뜀은 0건이다. 실행 JAR smoke도 성공했다. 로그는 `build/p37-full.log`에 있다.

### 2026-12-12 · P37-03 Swing과 데스크톱 실제 파일 드롭

- `mvn -B -o -pl desktopapp -am verify -Dtest.filter=Drop`에서 38건 및 JRE 6 데스크톱 실행 JAR smoke가 통과했다. `tools/uicheck --drop-file`은 실제 마우스로 보조 창에서 빌드 산출물 폴더의 임시 파일을 끌었으며 Windows 10 Swing 및 데스크톱 앱에서 두 드롭 경로를 확인했다.
- 데스크톱 폼에서 제출한 `POST /echo`는 `multipart/form-data`로 `p37.txt`와 원래 본문 `native-p37`를 보냈다. `build/p37-ui/component.png`, `desktop.png`, `desktop-upload.png`에 캡처를 보관했다.

### 2026-12-12 · P37-02 드롭 영역과 파일 데이터 보호

- 네이티브 파일 형식의 `dragenter`·`dragover`·`dragleave`와 읽기 전용 `drop`을 연결했다. 바이트 읽기는 드롭을 수락한 문서에 한정하고 전달 전 같은 문서인지 다시 확인한다.
- Drop 필터에서 38건 통과. 직접 입력 외에도 웹페이지 수락·거절·기본 동작 취소, 보호 모드, 드롭 후 `File` 내용 조회, DOM 분리, iframe과 문서 탐색을 시험했다.

### 2026-12-12 · P37-01 파일 입력란 직접 드롭

- AWT 콜백에서 사용자 드롭의 파일 참조를 확보하고, 문서 큐 조회 및 로더 스레드 읽기를 거쳐 파일 입력란에 기존 파일 선택 이벤트를 보낸다.
- `mvn -B -o -pl browser -am test -Dtest.filter=NativeFileDrop` 및 `-Dtest.filter=Form`과 Java 6 헤드리스 시험을 통과했다. 실제 운영체제 창의 제스처는 P37-03에서 확인한다.

### 2026-12-12 · P37 운영체제 파일 드래그 앤 드롭 등록

- Java 6의 AWT `DropTarget`과 `javaFileListFlavor`로 사용자가 놓은 파일을 받는다. 파일 입력란은 기존 파일 선택·제출 경로를 공유하고 스크립트 드롭 영역은 전용 파일 데이터 저장소를 사용한다.
- 2026-12-12 Zulu JRE 25의 `tools/webfetch`로 [HTML §6.11](https://html.spec.whatwg.org/multipage/dnd.html)(응답 수정일 2026-12-11 UTC)과 [AWT DropTargetListener API](https://docs.oracle.com/javase/8/docs/api/java/awt/dnd/DropTargetListener.html)를 조회했다. 실제 API 호환성은 JDK 6으로 검증한다.

### 2026-12-12 · P36-04 전체 Maven 검증

- `236060d7`에서 JDK/JRE 6u45로 `mvn -B -o verify`를 실행했다. `SWP_OPUS_VECTORS` 및 `SWP_OPUS_VECTORS_8251`에 공식 벡터를, `SWP_TLS_SERVER_JAVA_HOME`에 Zulu 25를 지정했다. 5,390건이 통과했다. 전체 로그는 `build/p36-04-full.log`, API Javadoc 검증 출력은 `build/p36-api-javadoc`에 있다.

### 2026-12-12 · P36-03 데스크톱 보안 설정 탭

- 브라우저 설정 구현 뒤 데스크톱에 보안 탭을 추가했다. `mvn -B -o -pl desktopapp -am verify -Dtest.filter=desktopapp`로 JRE 6u45 집중 시험 69건과 실행 JAR smoke를 통과했다. 실제 창에서 CSP와 호스트 두 개로 저장한 뒤 재시작했다. 취소 시 파일 해시가 유지되며 기본값 복원을 저장하면 CSP와 허용 목록이 비워지고 기본 실행 모드로 돌아갔다.

### 2026-12-12 · P36-02 스크립트 실행 모드와 다중 허용 호스트

- JDK/JRE 6u45에서 IDN·IPv4·IPv6 정규화, 변경 시 워커 취소, 수동 JavaScript 스위치, 최종 리디렉션 주소 및 팝업·중첩 문서의 정책을 확인했다. 브라우저 모듈 구현을 마쳤으며 이후 데스크톱 앱을 작업한다.

### 2026-12-12 · P36-01 공개 호스트 CSP

- [CSP Level 3 §7.8·§8.1](https://www.w3.org/TR/2026/WD-CSP3-20260505/#multiple-policies)(2026-05-05 WD)을 `tools/webfetch`와 JRE 25로 2026-12-12에 확인했다. 최상위 탐색에 설정을 확보하고 기존 작성자 정책에 결합한다. 제품 및 집중 시험은 JDK/JRE 6u45에서 실행했다.

### 2026-12-12 · P35-28-d 전체 Java 6 검증

- 고정 코드 `a24bcbab`에서 `mvn -B -o verify`가 성공했다. `SWP_OPUS_VECTORS`와 `SWP_OPUS_VECTORS_8251`에 두 원본 벡터 경로를, `SWP_TLS_SERVER_JAVA_HOME`에 Zulu 25를 지정했다. JDK/JRE 6u45에서 5,379건이 통과했으며 실패나 건너뜀은 없었다. 실행 기록은 `build/p35-28-d-full.log`에 있다.

### 2026-12-12 · P36 보안 설정 작업 등록

- P35-28 다음에 공개 CSP 설정 및 복원, XSS 대응용 전면 차단과 다중 허용 목록, 데스크톱의 별도 보안 탭 및 Java 6 검증을 진행한다.

### 2026-12-12 · P35-28-c2 워커 의존 스크립트의 위반 보고

- 일반 및 모듈 워커의 진입 확인은 생성자 정책의 리스너를 사용한다. 워커의 `importScripts()`, 정적 모듈 및 동적 `import()`는 워커 응답 정책의 리스너를 사용한다. `WorkerCspReportingTest`에서 강제·보고 전용 정책의 목적지, 시작 실패, 동적 호출 위치, 생성 문서의 독립 보고 및 교차 오리진 미전송을 확인했다.

### 2026-12-12 · P35-28-c1 워커 실행·연결 위반

- `WorkerCspReportingTest`에서 리디렉션 전 원문 주소, 최종 응답 상태, 원문 발췌, 동일 오리진 주소 및 교차 오리진 주소 축소를 확인했다. 워커가 닫히면 대기 이벤트를 폐기하고 이미 확보한 보고는 컴포넌트 전송기가 처리한다.

### 2026-12-12 · P35-28-b2 워커 연결의 CSP

- [CSP Level 3의 connect-src](https://www.w3.org/TR/2026/WD-CSP3-20260505/#directive-connect-src)에 따라 Fetch·XHR·EventSource에서 워커 정책을 검사한다. 강제 정책의 미전송 및 보고 전용·빈 HTTP 정책의 허용을 검증했다. 첫 실행의 쉼표 필터는 사례를 선택하지 않아 단일 `Worker` 필터로 재실행했다.

### 2026-12-12 · P35-28-b1 워커 문자열 컴파일 정책

- [CSP Level 3 §4.4](https://www.w3.org/TR/2026/WD-CSP3-20260505/#can-compile-strings)(2026-05-05 WD)와 [HTML Worker 처리 모델](https://html.spec.whatwg.org/multipage/workers.html#run-a-worker)(2026-12-11 개정)을 2026-12-12에 `tools/webfetch` 및 JRE 25로 조회했다. 일반·모듈·blob 워커의 강제 및 보고 전용 정책, 직접·간접 eval, Function 계열 네 가지와 타이머를 Java 6에서 검증했다.

### 2026-12-12 · Maven 0.3.0 버전 변경

- 부모 POM과 하위 모듈에 `0.3.0`을 적용했다. 증분 빌드에서 TLS 모듈 JAR가 이전 `Implementation-Version`을 보존한 것을 확인해 공통 JAR 플러그인이 매번 매니페스트를 쓰도록 설정했다.
- `mvn -B -o verify -Dtest.filter=Jar`로 증분 빌드를 다시 실행했다. JAR 시험 11건, 사용자 에이전트 관련 시험 3건, 데스크톱 실행 JAR의 smoke 실행이 JDK/JRE 6u45에서 통과했다. 생성된 JAR 8개의 매니페스트와 데스크톱 실행 JAR의 `getUserAgent()`, JSR 223 엔진 버전, 정보 대화 상자를 확인했다.
- API 계약과 사용자 문서의 기본 User-Agent 예시를 `swingwebpanel/0.3`으로 맞췄다. 두 README의 Maven XML 예제가 변경 전과 동일한 것을 확인했다.

### 2026-12-12 · P35-27-d 전체 JRE 6 검증 완료 및 작업 중지 지점

- P35-27 전체를 포함한 고정 커밋 `2006f296`에서 `mvn -B -o verify`를 실행했다. 시험 5,373건 통과, 실패와 건너뜀 0건. 기본 Swing 다운로드 팝업과 두 공식 Opus 벡터 세트의 시험 12건이 통과했다. 실행 로그는 `build/p35-27-complete-full-verify.log`에 남겼다.
- 일반 워커 진입 및 `importScripts()`의 CSP 변경과 해당 범위의 검증을 `969c90ae`에 기록했다. 재개 시 다음 작업은 P35-28-b다.

### 2026-12-12 · P35-28-a 일반 워커 진입 및 importScripts의 CSP

- 일반 워커의 최초 요청에 생성자의 `worker-src`를 적용했다. HTTP 워커의 `importScripts()`는 워커 응답의 `script-src`를 사용하고, blob 워커는 생성 당시의 정책을 상속한다. 생성 문서에서 뒤늦게 CSP를 추가해도 진행 중인 요청의 정책이 유지되는 것을 확인했다.
- `mvn -B -o -pl browser -am test -Dtest.filter=Worker`로 JDK/JRE 6u45 워커 집중 62건을 실행했다. 같은 JRE에서 `TestRunner`로 CSP·스크립트·워커·워크릿·조기 요청 회귀 199건을 추가 확인했다. 두 실행 모두 실패와 건너뜀은 0건이며 Java 파일 8개의 소스 규칙 검사와 `git diff --check`도 통과했다.

### 2026-12-12 · P35-27-c3 모듈 워커의 진입 및 의존 정책

- 워커가 만든 의존 요청에 워커의 최종 응답 정책을 적용한다. 앞선 진입의 정책을 보존하고, meta가 추가된 뒤의 새 진입 및 자체 응답 정책에서 거부한 의존 요청은 서버에 연결하지 않는다.
- Java 6의 워커 집중 61건, 모듈·일반 스크립트·CSP·워커·워크릿 회귀 198건, 독립 엔진 전체 892건 통과. 다음은 P35-27 전체 검증과 P35-28-a다.

### 2026-12-12 · P35-27-c2 일반 스크립트의 원문별 import 설정

- 인라인 일반 스크립트 두 개의 타이머·이벤트에서 각 소스의 자격 증명과 참조 정책을 사용한다. 외부 일반 스크립트는 리디렉션 응답의 최종 주소를 상대 import와 Referer의 기준으로 삼는다.
- Java 6에서 모듈 집중 21건과 브라우저 회귀 109건이 통과했다. 다음은 워커 모듈 요청 정책이다.

### 2026-12-12 · P35-27-c1 모듈 콜백의 동적 import 준비

- 타이머에서 meta를 붙이기 직전에 시작한 import는 쿠키와 참조 정책을 유지하며 성공했다. meta 직후 호출은 로컬 시험 서버에 요청을 보내기 전에 차단됐다.
- Java 6에서 모듈 집중 74건, 독립 엔진 전체 892건 및 브라우저 회귀 88건 통과. 다음은 일반 스크립트에서 준비 설정을 이어받는 P35-27-c2다.

### 2026-12-12 · P35-27-b2-b 정적 모듈의 직접 참조

- 엔진의 선택적 호스트 훅으로 직접 가져오는 모듈의 키를 전달한다. 진입 속성, 리디렉션 최종 주소, 응답 정책 변경 및 후속 JSON 의존 요청을 루프백으로 확인했다.
- Java 6의 Maven 모듈 집중 73건, 독립 엔진 전체 892건, 브라우저 회귀 87건 통과. 다음은 P35-27-c1이다.

### 2026-12-12 · P35-26-d 전체 JRE 6 검증 완료

- P35-26 전체를 포함한 고정 커밋 `391ce386`에서 `mvn -B -o verify`를 실행했다. 5,365건 통과, 실패와 건너뜀 0건. 두 공식 Opus 벡터 및 기본 GUI 팝업이 포함됐다. 작업 로그는 `build/p35-26-complete-full-verify.log`에 남겼다.
- 현재 다음 작업은 P35-27-b2-b다.

### 2026-12-12 · P35-27-b2-a 참조 정책과 HTTP 구간

- 같은 오리진의 첫 요청에서 전체 주소를 쓰고 교차 오리진 구간에서는 기본 정책으로 오리진만 보낸다. 리디렉션 응답을 받으면 유효한 Referrer-Policy를 다음 요청부터 적용한다.
- Java 6에서 집중 4건과 HTTP·CORS·선행·103·캐시 회귀 120건 통과. 같은 전송 헤더가 캐시 변형을 공유하고 프래그먼트는 보내지 않는 것을 확인했다. 다음은 P35-27-b2-b다.

### 2026-12-12 · P35-27-b1 정적 모듈의 준비 설정 상속

- 가져오기 호스트가 그래프 연결 중 확보한 정책과 nonce·파서 삽입·자격 증명으로 모든 정적 의존 요청을 처리한다. 진입 무결성은 각 진입점에서 확인한다.
- JRE 6u45의 모듈 집중 18건과 스크립트·CSP·선행·103 회귀 82건이 통과했다. 원래 CSP가 적용된 앞선 그래프, nonce를 가진 외부·인라인 모듈 및 두 단계 뒤의 JSON 모듈을 확인했다. 다음은 P35-27-b2다.

### 2026-12-12 · P35-27-a 모듈 진입 준비 설정

- [HTML Living Standard의 script fetch options](https://html.spec.whatwg.org/multipage/webappapis.html#script-fetch-options)를 `tools/webfetch`로 조회했다. 조회일 2026-12-12, Last-Modified 2026-12-11 23:18:11 GMT, 실행 JRE Zulu 25. nonce·파서 삽입과 자격 증명이 진입과 의존에 적용되며 진입 무결성은 별도로 확인한다.
- Java 6의 모듈 집중 17건 및 스크립트·CSP·무결성·선행·103 회귀 81건 통과. 루프백 교차 오리진으로 외부·인라인 모듈 요소를 지연 실행 전에 편집해도 하위 요청의 쿠키 모드가 유지되는 것을 확인했다. 다음은 P35-27-b1이다.

### 2026-12-12 · P35-26-c3 프레임·팝업·blob과 HTTP 이력

- 프레임 작업자가 컨테이너의 제출 정책을 사용하고, 로컬 srcdoc·빈 프레임·blob object는 해당 탐색과 가져오기에서 정한 정책을 물려받는다. 직접 blob을 연 팝업에는 여는 창에서 검증한 동일 주소의 항목을 전달한다.
- 원문에 있는 meta가 HTTP 캐시의 이력 복원과 강제 새로고침에서 다시 적용됨을 확인했다. 첫 실행에서 동적으로 넣은 meta는 새로 해석한 문서 원문에 없으므로 그 정책이 이어지지 않는다.
- Java 6에서 meta·blob 집중 14건 및 프레임·팝업·보고·이력 회귀 124건 통과. 헤드리스 GUI 시험 1건 건너뜀. 소스 검사 위반 0건. P35-26-d의 고정 커밋 전체 검증을 실행하고 ES-HOST-MOD의 미완료 작업을 P35-27에서 추적한다.

### 2026-12-12 · P35-26-c2-c3-b 글꼴·오디오와 동적 선행 작업

- 대기 중인 글꼴과 오디오의 요청 정책이 meta 추가 뒤에도 유지된다. meta 뒤의 새 글꼴과 오디오는 앞선 요청과 주소가 같아도 다시 정책을 검사한다.
- 연결된 DOM의 동적 stylesheet·preload 요청은 연결 시점 정책을 보관한다. prefetch 요청은 문서 작업이 선택한 정책으로 결과를 공유한다.
- Java 6의 최종 Maven meta 9건, JRE 6의 글꼴·오디오·선행·103·무결성 회귀 93건, 소스 검사 위반 0건. 첫 글꼴 시험이 `document.fonts.load()`에서 레이아웃용 요청을 기다릴 것으로 가정해 시간 초과됐다. 실제 배치와 CSS 위반 통지를 검사하는 사례로 교체했다. 고정 cf471ac7의 전체 `mvn -B -o verify`에서 엔진 892, TLS 109, 브라우저 4,238, 비디오 53, 데스크톱 66건이 통과했다. 다음은 P35-26-c3다.

### 2026-12-12 · P35-26-c2-c3-a 인라인 CSS의 원문별 적용 시점

- DOM 삽입과 CSS 원문 변경 시점의 정책을 기록한다. 문서에 meta 정책이 추가된 뒤에도 원래 스타일 요소와 속성, 인라인 SVG 및 해당 시트의 import를 유지한다. 원문 편집 후에는 현재 정책으로 판정한다.
- Java 6의 Maven CSP 통합 24건과 JRE 6의 CSS·DOM·Swing·보고 388건 통과. 소스 규칙 위반 0건, `git diff --check` 통과. 다음은 P35-26-c2-c3-b다.

### 2026-12-12 · P35-26-c2-c2 이미지와 object의 리소스 선택 유지

- 페이지 리소스가 요소별로 요청을 보존해 meta 이전의 선택을 이미 그린 이미지와 Canvas 2D, object 문서에 계속 제공한다. 새 요소의 같은 주소와 기존 요소의 새 주소에는 현재 정책을 적용한다.
- `MetaCspIntegrationTest`의 이미지·object 시험에서 서버 요청 수, DOM 자연 크기, 캔버스 알파, object 문서 접근, 변경 후 실패 상태 및 세 위반 이벤트를 대조했다.
- JDK/JRE 6u45에서 Maven meta 집중 6건, JRE 6의 이미지·object·프레임 삽입·Canvas 2D·그리기 회귀 153건 통과. 소스 규칙 위반 0건, `git diff --check` 통과. 다음은 P35-26-c2-c3-a다.

### 2026-12-12 · P35-26-c2-c1 스타일시트와 선행 링크의 제출 정책

- `PagePresentation`의 시트 로딩 범위가 소유자 선언의 요청 설정과 CSP를 보관한다. 부모 스타일시트가 나중에 도착해 `@import`를 처리할 때에도 같은 범위의 정책을 사용한다.
- `PageResources`의 워커가 확보한 정책으로 요청을 만들고, 새 정책을 가진 선언은 앞선 디코딩 또는 시트 처리 결과와 구분한다. `PageLinkPreloads`는 공유 응답을 각 선언의 정책으로 점검해 이전 링크의 load와 이후 링크의 error를 구분한다.
- `mvn -B -o -pl browser -am test -Dtest.filter=MetaCspIntegrationTest` 5건과 JRE 6u45 `TestRunner`의 스타일·글꼴·선행 요청·무결성·103 회귀 63건이 통과했다. 소스 규칙 위반 0건, `git diff --check` 통과. 다음은 P35-26-c2-c2다.

### 2026-12-12 · P35-26-c2-b 외부 스크립트와 모듈 CSP

- Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=MetaCspIntegrationTest` 4건, 브라우저 TestRunner의 HTTP 103·스크립트 선행 요청·모듈·일반 스크립트 52건이 통과했다. meta 이전에 제출한 고전·모듈 스크립트와 이후의 같은 URL 모듈, 캐시된 선행 응답 및 nonce가 있는 동적 스크립트를 확인했다.
- P35-25 최종 `f52154bf` 스냅샷의 `mvn -B -o verify`에서 Java 6u45 엔진 892건, TLS 109건, 브라우저 4,228건, 비디오 53건, 데스크톱 66건 모두 통과했다. TLS 시험 서버는 Zulu 25로 실행했다. 원본 Opus 벡터를 포함했고 건너뜀 0건이었다. 로그는 `build/p35-25-complete-full-verify.log`다.

### 2026-12-12 · P35-26-c2-a meta CSP 전후 Fetch/XHR 요청

- Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=MetaCspIntegrationTest` 3건과 브라우저 TestRunner의 Fetch·XHR·CORS·트랙·보고 시험 43건을 통과했다. 같은 스크립트 작업에서 meta 이전 시작 요청의 완료와, 이후 시작 요청의 캐시 우회 차단 및 위반 이벤트를 확인했다.

### 2026-12-12 · P35-26-c1 실시간 meta CSP 판정

- JDK 6으로 최종 집중 시험을 컴파일하고 브라우저 TestRunner에서 `MetaCspIntegrationTest`, `InlineCspIntegrationTest`, `CspReportingIntegrationTest`, `CssomDeclarationTest`, `ScriptLoadingTest` 38건을 실행했다. 초기 시험의 예상 이벤트 목록에서 style 속성과 CSSOM 평가의 사전 순서를 수정했다.

### 2026-12-12 · P35-26-b 연결된 head의 meta CSP

- Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=MetaContentSecurityPolicyTest` 3건과 브라우저 TestRunner의 HTML·XHTML 파서 32건으로 관찰자 통지 시점, XHTML 이름 공간, 비활성 조각, 재삽입 및 이전 정책 보관을 검증했다.

### 2026-12-12 · P35-26-a 인라인 meta CSP 정책 해석

- [WHATWG HTML의 Content security policy state](https://html.spec.whatwg.org/multipage/semantics.html#attr-meta-http-equiv-content-security-policy) 문서를 2026-12-12에 `tools/webfetch`와 JRE 25로 조회했다. 응답 Last-Modified는 2026-12-11 23:18:10 GMT다. [CSP3 WD 2026-05-05 §3.3](https://www.w3.org/TR/2026/WD-CSP3-20260505/#meta-element)의 단일 강제 정책에 맞췄다. Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=ContentSecurityPolicyTest` 15건이 통과했다.

### 2026-12-12 · P35-25-c4-c2 중첩 응답의 삽입 위반 보고

- Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=CspReportingIntegrationTest` 3건과 브라우저 TestRunner의 프레임·인라인·전송 29건이 통과했다. 리디렉션 최종 프레임, 대체 내용을 표시한 object, 계속 실행한 보고 전용 프레임의 위반을 각각 보호 응답의 주소와 정책으로 받았다.
- 고정 `b9f4729f`의 `mvn -B -o verify`가 Java 6u45에서 엔진 892건, TLS 109건, 브라우저 4,221건, 비디오 53건, 데스크톱 66건으로 모두 통과했다. TLS 시험 서버는 Zulu 25를 사용했다. 원본 Opus 벡터를 포함했고 건너뜀은 0건이다. 로그는 `build/p35-25-c4-a-full-verify.log`다.

### 2026-12-12 · P35-25-c4-c1 문서의 CSP 네트워크 위반 보고

- Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=CspReportingIntegrationTest` 2건과 브라우저 TestRunner의 인라인·수명·전송 25건이 통과했다. 두 보고 형식, 일반 탐색의 전송 수명, 스크립트 비활성 상태의 CSS·이미지 보고 및 clean 후 새 보고를 실제 루프백 HTTP 서버에서 검증했다.

### 2026-12-12 · P35-25-c4-b CSP 보고 HTTP 전송

- [CSP3 WD 2026-05-05 §5.3·§5.5](https://www.w3.org/TR/2026/WD-CSP3-20260505/#report-violation)와 [Reporting API §3.5](https://www.w3.org/TR/reporting-1/#send-reports)에 따라 두 가지 JSON을 구성한다. Java 6에서 `mvn -B -o -pl browser -am test -Dtest.filter=CspReportSenderTest`와 브라우저 TestRunner를 실행했다. 최종 전송·HTTP·CORS 36건에서 루프백 POST, JSON과 UTF-8, 자격 증명, 사전 요청 거부, 리디렉션, 410 및 큐 취소를 확인했다.

### 2026-12-12 · P35-25-c4-a CSP 보고 목적지

- [Reporting API §3.2~3.3](https://www.w3.org/TR/reporting-1/#header)를 `tools/webfetch`와 JRE 25에서 2026-12-12에 조회했다. 응답 Last-Modified는 2025-06-11 06:14:10 GMT다. [CSP3 WD 2026-05-05 §5.5](https://www.w3.org/TR/2026/WD-CSP3-20260505/#report-violation)의 보고 지시어 우선순위를 적용했다. Java 6의 CSP 시험 13건 및 최종 CSP·프레임 정책 시험 18건이 통과했다.

### 2026-12-12 · P35-25-c3-c 최종 응답의 삽입 정책 위반

- [CSP3 WD 2026-05-05 §4.2.5, §6.4.2.1](https://www.w3.org/TR/2026/WD-CSP3-20260505/#should-block-navigation-response)의 응답 소유 위반을 적용했다. Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=FrameEmbedding` 8건에서 처분, 리디렉션의 최종 URL, XFO 우선순위, 최상위 예외 및 상위 문서에 이벤트가 도달하지 않는 것을 확인했다.

### 2026-12-12 · P35-25-c3-b 페이지 하위 리소스 CSP 이벤트

- Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=InlineCspIntegrationTest` 17건과 브라우저 TestRunner의 프레임·리소스·스크립트 선행 요청·HTTP 103 38건이 통과했다. 루프백 서버 두 곳에서 같은 오리진 주소의 질의 보존, 교차 오리진 리디렉션의 경로·질의 숨김, 프레임 요소 대상 및 교체한 문서의 요청 취소를 확인했다.

### 2026-12-12 · P35-25-c3-a 리소스 요청별 CSP 위반

- Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=ContentSecurityPolicyTest` 12건과 브라우저 TestRunner의 `HttpCacheTest`, `HttpFetcherTest`, `PageResourcesTest` 50건이 통과했다. 실제 로컬 HTTP 리디렉션 및 캐시 재사용과 보관 응답의 중간 이동 거부를 확인했다.

### 2026-12-12 · P35-25-c2-c 스타일 CSS 정책 위반 이벤트

- Java 6에서 `mvn -B -o -pl browser -am test -Dtest.filter=InlineCspIntegrationTest` 15건이 통과했다. 브라우저 `TestRunner --filter Style --scan target/test-classes`는 두 실행에서 리소스 시작 대기 시간 초과가 있었으며 단독 및 순차 재검증에서는 각각 1건·169건이 통과했다. 적용·차단의 Swing 화소와 SVG 및 CSSOM의 보고 중복 방지를 확인했다.
- `3e47a247` 고정 스냅샷에서 `mvn -B -o verify`를 JRE 6u45로 수행했다. 엔진 892건, TLS 109건, 브라우저 4,209건, 비디오 53건, 데스크톱 66건이 모두 통과했다. TLS 시험 서버는 Zulu 25를 사용했다. 원본 Opus 벡터를 모두 사용했고 건너뜀은 0건이었다. 기록은 `build/p35-25-b-full-verify.log`다.

### 2026-12-12 · P35-25-c2-b 스크립트 위반 신뢰 이벤트

- [CSP3 WD 2026-05-05 §5.4~5](https://www.w3.org/TR/2026/WD-CSP3-20260505/#report-violation)를 기준으로 이벤트 대상과 보고 주소를 선택한다. Java 6에서 `mvn -B -o -pl browser -am test -Dtest.filter=InlineCspIntegrationTest`를 실행하고, 로컬 프레임 사례를 추가한 최종 스위트는 브라우저 JDK 6으로 다시 컴파일해 14건이 통과했다. 엔진 `TestRunner --scan target/test-classes`는 892건이 통과했다.

### 2026-12-12 · P35-25-c2-a 응답의 보고 전용 정책

- [CSP3 WD 2026-05-05 §2.2, §4.2.3, §4.4](https://www.w3.org/TR/2026/WD-CSP3-20260505/)의 정책 원문, 독립 처분 및 선택적 원문 발췌를 Java 6에서 검증했다. `mvn -B -o -pl browser -am test -Dtest.filter=ContentSecurityPolicyTest` 10건과 브라우저 TestRunner의 프레임 정책 및 인라인 통합 19건이 통과했다.

### 2026-12-12 · P35-25-c1 정책 위반 이벤트 인터페이스

- [CSP3 WD 2026-05-05 §5.1](https://www.w3.org/TR/2026/WD-CSP3-20260505/#securitypolicyviolationevent)의 이벤트 상속과 사전 변환, 읽기 전용 속성 및 합성 이벤트 전달을 Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=UiEventBindingTest`로 확인했다. 워커 오류와 History API 회귀는 브라우저 TestRunner에서 `WorkerErrorTest`, `HistoryApiTest`를 직접 실행했다.

### 2026-12-12 · P35-25-b2 CSSOM의 동적 문자열 정책

- `tools/webfetch`로 확보한 [CSP3 WD 2026-05-05 §6.1.13](https://www.w3.org/TR/2026/WD-CSP3-20260505/#directive-style-src)을 적용했다. Java 6의 `mvn -B -o -pl browser -am test -Dtest.filter=InlineCspIntegrationTest` 12건과 브라우저 `TestRunner --filter Cssom --scan target/test-classes` 57건에서 시트·그룹·키프레임의 규칙 편집, `selectorText`, `cssText`, `replace` 계열과 개별 프로퍼티 변경을 확인했다.

### 2026-12-12 · P35-25-b1 페이지 문자열 컴파일

- [CSP3 WD 2026-05-05 §4.4 및 §6.1.10](https://www.w3.org/TR/2026/WD-CSP3-20260505/#can-compile-strings)과 [HTML 타이머 초기화](https://html.spec.whatwg.org/multipage/timers-and-user-prompts.html#timer-initialisation-steps)를 확인했다. `tools/webfetch`와 JRE 25로 2026-12-12에 조회한 HTML 응답의 Last-Modified는 2026-12-11 23:18:11 GMT다. Java 6에서 `mvn -B -o -pl browser -am test -Dtest.filter=InlineCspIntegrationTest`와 엔진 `TestRunner --scan target/test-classes`가 각각 11건, 892건 통과했다.
- `d18e1740` 고정 스냅샷의 `mvn -B -o verify`는 Java 6u45에서 엔진 892건, TLS 109건, 브라우저 4,203건, 비디오 53건, 데스크톱 66건이 통과했다. TLS 시험 서버는 Zulu 25로 실행했다. 이미 확보한 두 Opus 벡터 디렉터리를 지정해 건너뜀 없이 수행했다. 실행 기록은 `build/p35-24-full-verify.log`다.

### 2026-12-12 · P35-25-a3 blob 탐색 시작 문서의 정책

- 최상위·프레임·object에 들어오는 blob 문서에 시작 문서 정책을 전달한다. 같은 오리진의 생성 문서와 시작 문서가 서로 다른 nonce를 가진 사례와 기존 오리진·해제 사례를 Java 6 집중 시험 16건에서 확인했다.

### 2026-12-12 · P35-25-a2 빈 팝업의 정책과 HTTP 전환

- 창을 여는 요청이 받은 CSP를 최초 문서 생성에 전달한다. 승인된 스크립트는 초기 팝업에서 실행되고, nonce 없는 인라인은 차단되며, 일반 HTTP 문서는 자체 정책에 따라 실행함을 Java 6에서 검증했다.

### 2026-12-12 · P35-25-a1 srcdoc와 about:blank의 정책 상속

- [WHATWG HTML 정책 컨테이너](https://html.spec.whatwg.org/multipage/browsers.html#policy-containers)를 JRE 25의 `tools/webfetch`로 2026-12-12 조회했다. Last-Modified는 2026-12-11 23:18:11 GMT다. srcdoc는 부모 정책을 사용하며 로컬 탐색은 시작 정책을 사용한다. JRE 6u45 집중 시험 28건 통과.

### 2026-12-12 · P35-24-c3 SVG 래스터 입력의 스타일 정책

- 인라인 SVG와 object SVG의 비허용 style 요소·속성을 렌더링용 XML에서 제외했다. 실측 Swing 화소로 허용한 시트만 그려짐을 확인하고, DOM 원문과 기본 XMLSerializer 경로를 검증했다. JRE 6u45 집중 시험 40건 통과.

### 2026-12-12 · P35-24-c2 style 콘텐츠 속성과 CSSOM

- 속성 원문과 CSSOM이 갱신한 선언을 구별한다. 해시로 허용하는 속성, 원문 반영, Attr·setAttribute 및 CSSOM 편집·제거를 계산 스타일로 확인했다. Java 6 집중 실행 169건 통과.

### 2026-12-12 · P35-24-c1 HTML·XHTML 인라인 시트 정책

- 시트 목록과 렌더링에 강제 CSP를 적용했다. 허용 nonce와 해시, 동적 변경·제거, 차단된 @import의 요청 횟수 및 스크립트 없는 화면을 Java 6 통합 시험에서 확인했다. 집중 36건 통과.

### 2026-12-12 · P35-24-b2 이벤트 속성 원문의 CSP

- 지연 컴파일 시 콘텐츠 속성의 CSP를 검사한다. 허용 해시, nonce가 붙은 차단 속성, 속성 제거 후 등록한 콜백과 리스너를 실제 문서에서 확인했다. Java 6 집중 시험 23건 통과.

### 2026-12-12 · P35-24-b1 파서와 동적 인라인 스크립트 실행 판정

- HTML·XHTML·SVG에서 허용·차단 스크립트, 고전·모듈, 정확한 해시 및 중복 속성의 nonce 제외를 확인했다. 기존 외부 스크립트와 HTTP 103 회귀를 포함한 JRE 6u45 집중 시험 20건 통과. 고정 d37b0c05 전체 회귀에서 앞서 수정한 페이지 확정과 Refresh 실패가 재발하지 않았다.

### 2026-12-12 · P35-24-a 인라인 소스 조건

- [CSP Level 3 §6.7.3, §6.8.2](https://www.w3.org/TR/2026/WD-CSP3-20260505/#matching-elements)에 따라 인라인 스크립트·스타일과 각 콘텐츠 속성을 검사한다. UTF-8 해시의 공백과 Base64 패딩, nonce의 대소문자, 복수 정책과 대체 순서를 JRE 6u45에서 확인했다.

### 2026-12-12 · P35-23-b SVG 문서 뷰포트와 실제 화소

- 기존 SVG 그리기로 XML 문서 루트의 기본 뷰포트와 CSS 백분율 크기를 표시한다. Swing에서 문맥 경계 클리핑, 동일 오리진의 도형 변경 후 색상, 교차 오리진 표시와 CSP 거부 시 대체 콘텐츠를 검증했다. 관련 시험 17건 통과했다.

### 2026-12-12 · P35-23-a object SVG 응답의 XML 문서화

- `image/svg+xml`을 XML 문서 경로로 보내 MIME, XML 선언의 문자 인코딩과 SVG 네임스페이스를 보존한다. 올바른 접두사와 손상·다른 네임스페이스 루트를 루프백 시험에서 확인했다. JRE 6u45 시험 11건 통과.

### 2026-12-12 · P35-21 base와 비표시 object의 문서 load

- 프레임 후보와 base 변경을 처리하는 경로를 수정했다. 선택할 문맥이 없는 검사 끝에도 부모 문서가 로드 완료를 다시 판단한다. MetaRefresh, HTTP 103, object 및 프레임 응답 정책 집중 시험 44건을 JRE 6u45에서 통과했다.

### 2026-12-12 · P35-22-c object 문서의 응답 정책

- HTML·XHTML을 고른 object에만 응답의 삽입 정책을 적용한다. 루프백 최종 응답이 문서 표시를 금지하면 스크립트를 실행하지 않고 대체 콘텐츠가 보인다. 동일 오리진 허용 및 비트맵의 load를 함께 검증했다. 집중 시험 7건 통과.

### 2026-12-12 · P35-22-b 프레임의 최종·캐시 응답 정책

- 프레임 네트워크 응답이 삽입을 금지하면 응답 코드와 선행 힌트를 자식 문서에 넘기지 않는다. 원문에 접근할 수 없는 오류 문서로 로드를 정리한다. 루프백에서 다단 조상·샌드박스·정책 우선순위, 리디렉션의 최종 응답과 직접 캐시 재사용을 확인했다.
- HTTP 103 교체 시험이 파서의 저장 이벤트 뒤에도 아직 확정 전일 수 있다는 점을 반영했다. JRE 6u45에서 프레임 삽입과 103 집중 시험 24건 통과했다.

### 2026-12-12 · P35-22-a 프레임의 응답 헤더 판정

- `FrameEmbeddingPolicy`의 독립 시험으로 여러 조상, 불투명 오리진, 최종 URL의 포트, 복수 강제 정책, X-Frame-Options 중복·충돌 및 report-only의 비강제 동작을 확인했다. JRE 6u45에서 4건 통과했다.

### 2026-12-12 · P35-21-c2 object 비트맵의 이미지 맵

- `ObjectImageMapTest`가 Swing 포인터로 비트맵 영역과 패딩을 클릭한다. 문서 링크는 해당 하위 문서에서 이동하고 대체 링크는 부모 DOM 이벤트를 받으며, area는 실제 부모 탐색으로 연결된다. JRE 6u45에서 통과했다.
- 프레임 진행 기록의 응답 정책 공백을 P35-22-a~c로 나눴다. [CSP Level 3](https://www.w3.org/TR/2026/WD-CSP3-20260505/#frame-ancestors)와 [WHATWG HTML X-Frame-Options](https://html.spec.whatwg.org/multipage/speculative-loading.html#x-frame-options)를 2026-12-12 JRE 25의 `tools/webfetch`로 조회했다. Last-Modified는 각각 2026-05-05 10:46:32 GMT, 2026-12-11 23:18:11 GMT다.

### 2026-12-12 · P35-21-c1 HTMLObjectElement의 문서·창 접근과 이벤트

- `ObjectDomTest`가 두 루프백 오리진에서 문서 조회, WindowProxy 접근 제한과 잘못된 접근자 수신자를 확인했다. 비트맵·문서의 load와 실패의 error가 부모 load보다 먼저 전달되고, data를 바꾸면 이전 창이 닫히며 name 변경에 비트맵 load가 반복되지 않는다.

### 2026-12-12 · P35-21-b2 중첩 object 문서 표시와 입력

- 실제 Swing에서 CSS 크기와 클리핑, 리디렉션된 문서의 상대 링크 클릭, 최상위 원문과 이력 유지, 같은 오리진의 이름 있는 문맥, 실패 시 대체 내용과 제거 후 지연 응답을 확인했다. 선택 범위는 HTML·XHTML이며 별도 XML 문서 렌더러가 필요한 형식은 대체 콘텐츠를 사용한다.

### 2026-12-12 · P35-21-b1 object 문서 원문 선택

- `PageResources`가 HTML·XHTML을 선택하면 `NetworkPageLoader`와 디코딩·응답 헤더 처리를 공유한다. 루프백 서버로 응답 유형, 문자셋, 최종 주소, 첨부·오류·불일치 및 no-store 본문의 요청 횟수를 확인했다.
- [HTML5 2014 §4.7.4](https://www.w3.org/TR/2014/REC-html5-20141028/embedded-content-0.html#the-object-element)를 2026-12-12 JRE 25의 `tools/webfetch`로 조회했다. Last-Modified는 2014-10-24 16:15:24 GMT다. JRE 6u45 집중 시험 10건과 Java 파일 3개 규칙 검사를 통과했다. 다음은 P35-21-b2다.

### 2026-12-12 · P35-21-a2 object 이미지와 대체 콘텐츠의 실제 표시

- `ObjectImageSource`를 거쳐 페이지별 `PageResources`의 비트맵을 고른다. 일반·플렉스·그리드 배치는 비트맵이 준비되면 그리기와 같은 스냅샷 및 고유 크기를 쓰고, 대기·실패 중에는 원래 대체 자식을 배치한다. 자식은 DOM에 남는다. 기존 플러그인 안내는 사용할 이미지와 대체 자식이 없는 경우에 보인다.
- `MixedDocumentsIntegrationTest`에서 JavaScript를 끄고 고유 치수, 작성자 CSS의 너비, HTML 높이 힌트와 대체 자식의 실제 화소를 확인했다. 또 느린 URL을 교체하고 `type`과 `typemustmatch`를 바꾸면서 현재 비트맵에서 원래 대체 자식으로 돌아오고 제거 뒤에는 그리지 않는 것을 확인했다. 로딩 목적과 실패·캐시는 `PageResourcesTest`에서 검증한다.
- `javac -encoding UTF-8 -source 1.6 -target 1.6`과 JRE 6u45 `TestRunner`로 전체 `layout`·`render` 시험과 `MixedDocumentsIntegrationTest`, `SwingRenderingTest`, `PageResourcesTest`, `PageImagePreloadTest`, `CrossOriginImageIntegrationTest`, `ImageLoadIntegrationTest`, `ContentSecurityPolicyTest` 915건을 실행했다. 실패와 건너뜀이 없었고 `tools/sourcecheck/run.bat`와 `git diff --check`도 통과했다.
- 비디오 배포 완료 커밋 `8c02cf34`의 `mvn -B -o verify`는 엔진 892, TLS 109, 브라우저 4,173, 비디오 53, 데스크톱 66건으로 5,293건을 통과했다. 예제와 데스크톱 JAR 검사도 성공했다. 다음은 P35-21-b의 중첩 문서다.

### 2026-12-12 · P35-21-a1 object 이미지 요청과 응답 유형

- [HTML5 2014 §4.7.4](https://www.w3.org/TR/2014/REC-html5-20141028/embedded-content-0.html#the-object-element)의 유형 결정에 따라 응답의 Content-Type, 선언한 타입, 필수 일치를 사용해 비트맵 후보를 구한다. 이미지가 아니거나 지원하지 않는 후보는 비트맵 로딩 경로에서 실패로 종료한다. `object-src`는 일반 `img-src`와 별도로 캐시 결과 및 리디렉션에도 적용한다.
- Java 6의 `javac -source 1.6 -target 1.6` 및 JRE 6u45 `TestRunner`로 `PageResourcesTest`, `ContentSecurityPolicyTest`, `CrossOriginImageIntegrationTest`, `PageImagePreloadTest`, `ImageLoadIntegrationTest` 24건이 통과했다. `tools/sourcecheck/run.bat`의 소스 규칙 위반 0건, `git diff --check` 통과. 다음은 P35-21-a2의 대체 콘텐츠와 이미지 표시다.

### 2026-12-12 · P35-20-d VP9 Profile 2 소스 선택과 배포

- 실제 Swing에서 VP9 Profile 1 후보를 지나 Profile 2의 10·12비트 SDR을 재생했다. 재생 시각을 진행한 뒤 3.2초로 탐색하고 다시 0.95초로 돌아와 기준 화소를 확인했다. `canPlayType()`의 세부 표기에서 PQ와 깊이가 맞지 않는 코덱을 거부했다. [선택 모듈 검증](progress/video.md#p35-20-d-vp9-profile-2-실제-재생과-배포-2026-12-12)
- JDK/JRE 6u45에서 직접 실행한 집중 비디오 시험 53건과 `mvn -B -o -pl video -am verify -Dtest.filter=org.duckdns.hjow.swingwebpanel.video.`의 비디오 53건을 통과했다. 변경 Java 파일 4개의 규칙 위반은 없다. 다음은 P35-21-a의 `object` 이미지 표시다. [HTML5 2014 §4.7.4](https://www.w3.org/TR/2014/REC-html5-20141028/embedded-content-0.html#the-object-element)는 JRE 25의 Java 6 webfetch로 2026-12-12 조회했다. Last-Modified는 2014-10-24 16:15:24 GMT다.

### 2026-12-12 · P35-20-c2 VP9 Profile 2 모션과 슈퍼프레임

- 10·12비트 참조 보간의 가로·세로 중간값과 출력에 깊이별 범위를 적용한다. Profile 2에서 키·인터 및 슈퍼프레임 안의 숨은 참조를 상태 유지 복호기로 읽는다. 실제 두 깊이의 분수 벡터, 복합 예측과 다른 서브블록 벡터를 검사했다. [참조 클립과 비교 범위](progress/video.md#p35-20-c2-vp9-profile-2-인터-화면과-숨은-참조-2026-12-12)
- 96개 표시 화면의 YUV 표본 700,416개가 JRE 6u45와 libvpx에서 일치했다. 비디오 52건과 소스 규칙 4개 파일을 통과했다. 첫 집중 실행의 AV1·Opus 완료 제목 시험은 한 번 시간 초과했으며, 같은 시험의 독립 5회와 전체 비디오 재실행에서 모두 통과했다.
- 고정 `b70cb96`의 `mvn -B -o verify`에서 JRE 6u45 엔진 892, TLS 109, 브라우저 4,173, 비디오 47, 데스크톱 66건으로 5,287건을 통과했다. 실패와 건너뜀은 없었다. 예제·데스크톱 JAR 실행을 포함했다. 다음은 P35-20-d의 VP9 Profile 2 WebM 선택과 Swing 표시다.

### 2026-12-12 · P35-20-c1 VP9 깊이별 루프 필터

- VP9 v0.7 §8.8의 인접·경계·분산·평탄도 임계값을 `1 << (BitDepth - 8)`에 맞춘다. 4탭 필터의 부호 범위와 표본 하한·상한에 현재 깊이를 적용하고 반올림은 규격의 상수를 사용한다.
- 83×71의 키 화면을 10·12비트에서 두 장씩 비교했다. JRE 6u45 복호의 35,668개 표본이 libvpx와 일치했고 필터가 각 화면의 실제 표본을 바꾸는지 확인했다. 기존 Profile 0을 포함한 51건과 소스 규칙 2개 파일이 통과했다. 다음은 P35-20-c2의 인터 예측이다.

### 2026-12-12 · P35-20-b2b VP9 10·12비트 키 평면

- VP9 v0.7 §6.4.26과 §8.6–8.7에 따라 분류 6에서 10비트는 상위 2개, 12비트는 상위 4개의 비트를 읽으며 역양자화 허용 폭은 `8 + BitDepth`다. 인트라 경계의 기본값과 복원 표본의 하한·상한도 해당 깊이를 쓴다. 최대값 4,095의 TrueMotion과 DC·경계 기본값을 시험했다.
- JRE 6u45에서 51×35 무손실 두 화면씩과 64×48 필터 강도 0의 손실 키 두 화면씩을 비교했다. 총 29,316개 복원 표본이 libvpx와 일치했다. 기존 Profile 0까지 포함해 비디오 50건과 Java 파일 7개의 소스 규칙을 통과했다. 기준 자료 생성은 [비디오 진행 문서](progress/video.md#p35-20-b2b-vp9-profile-2-키-화면-2026-12-12)에 기록했다. 다음은 P35-20-c1의 깊이별 경계 필터다.

### 2026-12-12 · P35-20-b2a VP9 공용 표본 평면

- 복원 평면과 경계 필터 작업 배열을 16비트 표본으로 바꿨다. Profile 0의 부호 보정을 제거해 같은 양수 표본을 인트라·인터·필터 및 Swing 변환에 전달한다. 8비트 참조 화면도 표본마다 2바이트를 쓴다.
- JDK/JRE 6u45에서 기존 Profile 0의 키·인터·숨은 화면, 필터, 표시 및 탐색을 포함한 선택 비디오 시험 48건과 Java 소스 규칙 6개 파일을 통과했다. 다음은 P35-20-b2b의 높은 비트 깊이 예측과 역변환이다.

### 2026-12-12 · P35-20-b1 VP9 깊이별 양자화 표

- `tools/vp9probgen`을 JDK/JRE 6u45에서 실행해 8·10·12비트 DC와 AC 256개씩을 생성했다. 3,072바이트의 앞 1,024바이트와 나머지 세 생성 자료는 기존 출력과 같다. `Vp9Quantizers`와 화면의 세그먼트별 역양자화 값이 헤더의 깊이를 사용한다. [도구 실행 순서와 해시](../tools/vp9probgen/AGENTS.md)
- JRE 6u45 비디오 시험 48건 및 Java 소스 규칙 4개 파일 통과. 각 깊이의 DC·AC 중간값과 잘린 인덱스 양 끝점, 기존 Profile 0의 참조 YUV 및 Swing 경로를 확인했다. 다음은 P35-20-b2a의 표본 저장 범위다.

### 2026-12-12 · P35-20-a VP9 Profile 2 헤더와 참조 상태

- [VP9 v0.7 §6.2·§7.2](https://storage.googleapis.com/downloads.webmproject.org/docs/vp9/vp9-bitstream-specification-v0.7-20170222-draft.pdf)에 따라 프로파일 두 비트를 낮은 쪽부터 읽고 Profile 2의 비트 깊이와 색 범위를 참조 슬롯에 보존한다. 헤더를 읽는 검사기와 실제 복호기가 같은 색 참조 정보를 쓴다. 완료 조건에 필요한 표본 복원은 P35-20-b/c에서 다룬다.
- libvpx의 10·12비트 실제 키·인터 패킷과 인트라 전용·기존 화면 표시의 고정 헤더를 검증했다. 얕거나 깊은 참조를 섞은 경우와 잘린 입력을 거부했다. JDK/JRE 6u45 집중 47건 통과, `tools/sourcecheck/run.bat` 네 파일 위반 0건. 다음은 P35-20-b1의 양자화 값이다.
- `da25a2c`의 고정 소스로 `mvn -B -o verify`가 07:32:55 KST에 성공했다. JRE 6u45에서 엔진 892, TLS 109, 브라우저 4,173, 비디오 41, 데스크톱 66건으로 5,281건을 통과했고 실패·건너뜀은 없었다. 두 종류의 Opus 원본 벡터, 예제와 데스크톱 JAR 기동도 포함했다.

### 2026-12-12 · P35-19-b AV1 Main 10비트 소스와 배포

- `WebmVideoProvider`는 단축 및 색 정보가 있는 Main 10비트 `av01`을 인식한다. `WebmSwingTest`에서 PQ를 명시한 후보를 지나 10비트 SDR 소스를 선택했다. 시계가 진행한 뒤 일시정지하고 0.95초로 탐색했을 때 0.9초 프레임의 기준 화소가 실제 Swing에 게시됐다.
- `mvn -B -o -pl video -am verify -Dtest.filter=org.duckdns.hjow.swingwebpanel.video.`로 JRE 6u45 비디오 모듈 44건을 통과했다. JDK 6의 `jar tf`로 공급자와 AV1·VP9 구현의 선택 JAR 포함을 확인했다. 다음은 P35-20-a의 VP9 Profile 2 헤더와 참조 정보다.

### 2026-12-12 · P35-19-a AV1 Main 10비트 SDR 참조 비교

- 2026-12-11에 `tools/webfetch`로 확인한 Matroska/WebM AV1 매핑의 `CodecPrivate`와 `Sequence Header OBU` 필드를 사용했다. WebM의 Main `high_bitdepth`를 반영하고, 트랙의 선언과 시퀀스 헤더가 다르면 손상으로 처리한다. 다른 프로파일, `twelve_bit`, 여러 동작 지점 및 PQ·HLG의 영상은 거부한다. [비트 필드와 출처](progress/video.md#p35-19-a-av1-main-10비트-sdr-복호-2026-12-12)
- JDK/JRE 6u45에서 비디오 모듈 43건, 공용 AV1과 AVIF 39건 및 소스 규칙 4개 파일을 통과했다. 서로 다른 두 색 범위에서 모든 표시 화면과 순방향·역방향 탐색을 확인했다. 다음은 P35-19-b의 MIME 표기와 Swing 통합이다.

### 2026-12-12 · P35-18-c marquee 이벤트와 실제 링크 입력

- `PageMarqueeEvents`는 [HTML5 2014 §11.3.2](https://www.w3.org/TR/2014/REC-html5-20141028/obsolete.html#the-marquee-element-0)의 생성·재시작·반전·완료를 신뢰된 작업으로 전달한다. 기존 파서 연동 스케줄러를 써서 파서와 DOM API의 생성 순서를 보존한다. `PaintWalker`는 움직이는 일반 흐름의 상자를 원래 단계에서 그린다. 위치 지정 상자와 그 자손의 화면·포인터 순서가 그 과정에서 바뀌지 않는다.
- 루프백 실제 Swing에서 파서·분리·복제·활성 문서·하위 프레임의 이벤트, 버블링과 취소 플래그, 이벤트별 Promise 마이크로태스크를 확인했다. 링크의 원래 자리와 옮긴 자리에 차례로 입력을 보내 옮긴 링크에서만 이동하는지 확인했고, 페이지 교체 뒤 무한 반복 및 먼 시각의 예약 스레드가 끝났다. JDK/JRE 6u45로 DOM·스크립트·작업 큐와 기존 Swing·CSS·프레임·그리기 17개 시험 모음 138건을 통과했다. `tools/sourcecheck/run.bat`에서 Java 파일 9개에 위반이 없었다. 다음은 P35-19의 WebM AV1 Main 10비트 SDR이다.
- 고정 `6902844`의 Maven 전체 소스 시험 컴파일에서 캔버스 시험의 단독 `PagePresentation` 생성자가 빠진 것을 발견했다. 기존 생성자를 되돌리고 세션이 없는 표현의 동작을 유지했다. 실제 JDK 6으로 `CanvasRepaintTest`를 다시 컴파일하고 JRE 6u45에서 캔버스·CSS 애니메이션·marquee 12건을 통과했다. 수정된 두 Java 파일의 소스 규칙 위반도 0건이다.

### 2026-12-12 · P35-18-b3 활성 문서와 하위 프레임의 marquee 재생

- `MarqueePresentation`이 자연 배치와 현재 표시 위치를 보관하며 `PagePresentation`은 문서마다 가장 이른 marquee 프레임 하나를 공유 타이머에 예약한다. 표시 작업은 문서 큐에 올라가고 새 위치만 적용한다. 임시로 숨긴 요소의 위치는 보관하지만 예약은 해제하고, 요소가 폐기되면 움직임 상태의 참조도 정리된다.
- 실제 JDK/JRE 6u45에서 `MarqueeMotionTest`, `SwingRenderingTest`, `AnimationIntegrationTest`, `LegacyElementsTest`, `FontBlockIntegrationTest`, `FontDisplayIntegrationTest`, `WebFontIntegrationTest`, `FrameRenderingTest`, `FrameInputTest`, `FrameLifecycleTest`, `StackingPaintTest`, `TransformPaintTest`, `HitTestTest`, `ClipPathPaintTest` 100건을 통과했다. `tools/sourcecheck/run.bat`는 8개 파일을 위반 없이 검사했다. 다음은 P35-18-c의 생성·반복 이벤트와 문서 폐기 경계다.

### 2026-12-12 · P35-18-b2 marquee 화소와 포인터 클리핑

- 콘텐츠를 옮겨 그려도 컨테이너의 문서 좌표와 스크롤 영역 크기가 유지된다. 그리기 스냅샷마다 콘텐츠 이동량을 따로 복사한다. `PaintWalker`는 소유 상자의 장식과 클립을 적용하고 그 안쪽에서 자손을 옮긴다. 포인터 판정의 `PaintSequence`도 같은 순서와 변환을 사용한다.
- `LegacyElementsTest`에서 가로 이동하는 링크의 표시 및 클릭 위치, 중첩된 가로·세로 이동, 두 클립, 원래 상자의 크기와 이전 스냅샷을 확인했다. JDK/JRE 6u45의 자체 실행기로 `LegacyElementsTest`, `SwingRenderingTest`, `StackingPaintTest`, `TransformPaintTest`, `HitTestTest`, `ClipPathPaintTest` 52건 통과. `tools/sourcecheck/run.bat` 6개 파일 규칙 위반 0건.
- `f2f3084`의 고정 소스로 `mvn -B -o verify` 성공. JRE 6u45의 엔진 892, TLS 109, 브라우저 4,159, 비디오 41, 데스크톱 66건으로 5,267건 통과, 실패·건너뜀 0건. 두 종류의 Opus 원본 벡터와 예제·데스크톱 JAR 실행을 포함했다. 다음은 P35-18-b3의 표시 타이머와 DOM 재생 상태 연결이다.

### 2026-12-12 · P35-18-b1 고정 시각 marquee 이동 모델

- [HTML5 2014 §10.5.10](https://www.w3.org/TR/2014/REC-html5-20141028/rendering.html#the-marquee-element)의 시작·끝 변과 프레임 거리 기준을 코드로 옮겼다. 프레임이 늦어도 한 프레임 거리만 이동하며, 멈춰 있던 시간을 재개할 때 더하지 않는다. 크기 변경은 같은 차례의 진행 비율을 보존한다. 이동할 수 없는 거리는 배경 프레임을 예약하지 않고 0ms 간격은 단조 시계의 다음 밀리초에 진행한다.
- JDK/JRE 6u45에서 세 동작과 네 방향, 양 끝점·반전·완료, 반복 재시작, 일시정지·재개 및 0 거리를 포함한 6건을 고정 시각으로 통과했다. 다음은 P35-18-b2에서 콘텐츠 이동과 자르는 표시 영역을 레이아웃과 함께 그리는 작업이다.

### 2026-12-12 · P35-18-a 이전 HTML marquee의 DOM 인터페이스

- [HTML5 2014 §11.3.2](https://www.w3.org/TR/2014/REC-html5-20141028/obsolete.html#the-marquee-element-0)와 [§2.7.1](https://www.w3.org/TR/2014/REC-html5-20141028/infrastructure.html#reflecting-content-attributes-in-idl-attributes)에 따라 `scrollAmount=6`, `scrollDelay=85`, `loop=-1`, `hspace=0`, `vspace=0`의 기본값을 적용한다. `trueSpeed`를 끈 동안 실효 간격은 최소 60ms이고 IDL의 `scrollDelay` 반영값은 그대로 읽는다. §2.7.1은 JRE 25의 webfetch로 2026-12-12 조회했으며 Last-Modified는 2014-10-24 16:15:24 GMT이다.
- 실제 JDK/JRE 6u45에서 DOM 및 회귀 86건을 통과했다. 숫자 변환과 원문 속성, 복제와 분리 중 조작, HTML 외 네임스페이스, 스크립트와 마크업으로 설정한 세 이벤트 핸들러의 호출을 검증했다. 이벤트를 자연 발생시키는 이동 연동은 후속 작업에서 확인한다.
- 고정 `66fb168`의 `mvn -B -o verify`가 06:46 KST에 완료됐다. 엔진 892, TLS 109, 브라우저 4,158, 비디오 41, 데스크톱 66건이 모두 실패와 건너뜀 없이 통과했다. 예제와 데스크톱 JAR이 실행됐다. 로그는 `build/p34-research/reactor-verify-p35-073.log`에 보관했다.
- 다음은 P35-18-b1의 고정 시각 이동 모델이다.

### 2026-12-12 · P35-17 Web Audio 종료와 출력 해제

- [Web Audio API 1.0 권고안의 AudioContext.close()](https://www.w3.org/TR/webaudio-1.0/#dom-audiocontext-close)를 JRE 25의 webfetch로 2026-12-12에 확인했다(2021-06-08 판본). 렌더러가 출력을 놓기 전에 Promise가 이행될 수 있던 경쟁 상태를 수정했다. `close()` 요청 중인 컨텍스트는 출력을 해제할 때까지 하드웨어 한도에 남는다. 이행 이후 별도 작업으로 `statechange`를 전달한다.
- 실제 JDK/JRE 6u45의 64건을 통과했다. 가짜 출력 해제를 보류하면 문서 타이머와 중복 종료 거부는 처리되며 상태 이벤트·Promise 이행은 기다렸다. 가짜 출력이 해제되고 렌더링 스레드가 종료된 뒤 Promise가 이행됐으며 출력 장치에서 소리를 재생하지 않았다. 예전 실시간 컨텍스트 시험은 하드웨어 슬롯을 다시 쓰기 전에 `close()`의 Promise를 명시적으로 기다린다.
- 다음은 P35-18-a의 `HTMLMarqueeElement` 상태와 인터페이스다. [HTML5 2014 §11.3.2](https://www.w3.org/TR/2014/REC-html5-20141028/obsolete.html#the-marquee-element-0)와 [§10.5.10](https://www.w3.org/TR/2014/REC-html5-20141028/rendering.html#the-marquee-element)을 2026-12-12에 조회했다. 두 문서의 응답 Last-Modified는 2014-10-24 16:15:24 GMT이다.

### 2026-12-12 · P35-16-c3e3b2 스크립트와 선행 링크 이벤트의 최종 정책

- 외부 고전 및 모듈 진입 스크립트가 nonce와 파서 삽입 조건을 그대로 전달한다. CSP에 따라 결과가 달라질 수 있을 때 같은 모듈 URL의 다른 승인 조건을 분리했다. 유효한 nonce가 붙은 고전은 일치 선행 응답을 실행하고, 승인되지 않은 파서 스크립트는 받았더라도 실행하지 않는다. 스타일시트 nonce 변경도 적용하며 `@import`는 자기 요청 조건을 쓴다.
- 선행 링크의 완료 상태는 유효 주소를 유지하고 문서가 이벤트를 전달할 때 현재 정책에 맞는지 검사한다. 허용된 `load`, 직접 및 리디렉션 목표가 차단된 `error`를 JDK/JRE 6u45에서 검증했다. 관련 표적 시험 97건과 소스 검사 10개 파일을 통과했다.
- 고정 `4d44987`의 `mvn -B -o verify`를 06:29 KST에 완료했다. 엔진 892, TLS 109, 브라우저 4,145, 비디오 41, 데스크톱 66건이 모두 통과했고, 실패·건너뜀은 각각 0건이었다. 예제와 데스크톱 JAR 실행도 통과했다. 로그는 `build/p34-research/reactor-verify-p35-070.log`에 보관했다.
- 다음은 P35-17의 Web Audio 종료 완료 시점이다.

### 2026-12-12 · P35-16-c3e3b1 최종 HTTP CSP의 하위 리소스 소비

- 최종 응답의 콘텐츠 보안 정책을 문서와 저장 원문의 설정으로 유지한다. 요청자는 실제 사용 시 초기 주소를 다시 평가하며, 보관한 응답이 있으면 최종 주소도 현재 정책에 맞는지 검사한다. 선행 응답을 만들 때의 CSP가 리디렉션을 거부했다면 문서 요청은 현재 정책으로 판정할 수 있다.
- JDK/JRE 6u45에서 64건을 통과했다. 최종 스타일 정책이 허용한 선행 `no-store` 시트 재사용, 교차 오리진 및 리디렉션 최종 주소의 차단, 선행 및 일반 Fetch의 차단, 일반 이미지와 프레임이 서버로 연결되지 않는 것을 검증했다.
- P35-16-c3e3b2에서는 마크업 스크립트의 nonce·파서 삽입 메타데이터를 로딩으로 전달하고 선행 링크 이벤트에서도 최종 정책을 확인한다.

### 2026-12-12 · P35-16-c3e3a HTTP 103의 CSP 가져오기 규칙

- [W3C CSP Level 3 작업 초안 2026-12-08](https://www.w3.org/TR/2026/WD-CSP3-20261208/)의 파싱, 목적별 대체 및 가져오기 소스 비교를 적용했다. JRE 25의 webfetch로 2026-12-12에 확인했다. URL 경로 조건은 최초 주소에 적용하고 리디렉션 이후에도 스킴·호스트·포트를 다시 검사한다. 복수 정책 중 첫 실패에서 중단한다.
- 실제 JDK/JRE 6u45에서 64건을 통과했다. 서버가 최종 응답을 보류했을 때 허용한 `no-store`는 문서에서 한 번 소비했고, 직접 및 리디렉션으로 도달하는 금지 주소 모두 서버에 연결하지 않았다. 정보 응답이 금지한 이미지는 이후 정책을 선언하지 않은 문서가 필요할 때 일반 요청으로 읽었다. 조건부 요청 복사에는 무결성 정보와 정책을 함께 유지한다.
- 최종 문서의 HTTP CSP와 선행·일반 소비는 P35-16-c3e3b에서 연결한다.

### 2026-12-12 · P35-16-c3e2b 조건부 응답과 프레임의 HTTP 103 인계

- 조건부 요청의 103은 실시간으로 전달하고 본문 처리기는 최종 네트워크 응답과 304 저장본에 중복으로 호출하지 않는다. 프레임의 원문 로더가 만든 준비 상태는 문서 큐의 DOM 및 리소스 소유권으로 인계한다. 큐 제출 실패, 취소, 리디렉션으로 인계하지 못한 준비 작업은 기존 취소 경로에서 폐기한다.
- JDK/JRE 6u45에서 73건을 통과했다. 서버가 304를 보류한 상태에서 시작한 리소스를 저장 원문이 소비하고, 프레임이 새 주소로 바뀌면 기존 힌트가 재사용되지 않았다. 불투명 오리진 프레임은 103 리소스를 가져오지 않으면서 최종 문서를 파싱했다. 다운로드의 두 HTTP 요청 모두에서 103을 보내고 최종 파일 바이트를 검증했다.
- 고정 `5f55d69` 전체 Maven은 `WebAudioOutputScriptTest.testSuspendResumeAndCloseControlTheOutput`에서 한 건이 실패해 브라우저 단계에서 종료했다. 기존 성공 기록과 이번 회귀 로그를 모두 보관했다. 이번 범위 다음 작업은 P35-16-c3e3a이다.

### 2026-12-12 · P35-16-c3e2a 최상위 탐색의 HTTP 103 선행 요청

- [WHATWG HTML의 탐색 응답 처리](https://html.spec.whatwg.org/multipage/browsing-the-web.html#populating-a-session-history-entry) 및 [Early Hints 절](https://html.spec.whatwg.org/multipage/semantics.html#early-hints)에 따라 같은 오리진 구간의 첫 103을 보관한다. 2026-12-12 조회 ETag는 각각 `"6b1bf906-79849"`, `"6b1bf905-5169f"`이다. 다른 오리진으로 리디렉션하면 이전 준비 상태를 버리고 다음 구간의 첫 103을 받아들인다.
- 서버에서 최종 응답을 보류하고 미리 보낸 스크립트 요청을 기다리는 시험으로 실제 선행 시점을 검증했다. 최종 헤더와 DOM의 중복 선언이 `no-store` 응답 하나를 재사용하고, 다른 오리진을 왕복하거나 탐색이 실패·취소·첨부 파일로 바뀌면 후속 문서가 자기 응답을 요청한다. 최종 삽입 정책이 바뀌면 새 정책의 허가를 검사한다.
- JDK/JRE 6u45에서 전송을 포함한 117건의 표적 회귀가 통과했다. 소켓 시험에서는 서버가 최종 본문을 다 보낸 뒤 연결을 보유할 때 클라이언트의 종료를 확인했다. 기존 이미지 시험이 빠르게 도착한 결과 이벤트의 구독 시점에 따라 간헐적으로 실패해 파싱 전에 관찰자를 설치했다. 조정 후 이미지 시험 3건을 세 번 반복해 모두 통과했다.
- 고정 `5f55d69`의 전체 검증 도중 `WebAudioOutputScriptTest.testSuspendResumeAndCloseControlTheOutput`에서 출력 종료 직후 스레드가 남은 사례를 확인했다. 다음은 P35-16-c3e2b의 프레임 탐색과 조건부 HTTP 응답이다.

### 2026-12-12 · P35-16-c3e1 HTTP 103 전송 관찰

- [RFC 8297 §2](https://www.rfc-editor.org/rfc/rfc8297.html#section-2)(2017-12) 및 [WHATWG HTML §4.2.4.5](https://html.spec.whatwg.org/multipage/semantics.html#early-hints)의 2026-12-12 조회본을 참고했다. RFC 원문은 JRE 25의 webfetch로 조회했다(ETag `W/"cef9de34222b509c162807d29d3aac8c"`). 관찰을 요청한 직접 HTTP(S) 연결은 기존 소켓 전송에 연결한다. JVM 프록시에는 기존 JRE 전송을 사용한다.
- JDK/JRE 6u45에서 최종 응답을 멈춘 서버의 103 두 건과 같은 이름의 헤더 보존, 100 및 임시 `Set-Cookie` 무시, 최종 본문 수신, 대기 중 취소를 검증했다. 기존 HTTPS·소켓·HTTP 캐시 회귀를 포함해 69건을 통과했다.
- 다음은 P35-16-c3e2에서 103의 링크 선행 요청을 실제 탐색에 연결하는 작업이다.

### 2026-12-12 · P35-16-c3d3 스타일시트 무결성

- [W3C Subresource Integrity의 HTML 하위 리소스 검증 절](https://w3c.github.io/webappsec-subresource-integrity/#verification-of-html-document-subresources)의 2026-12-12 조회본에 따라 링크 스타일시트가 받은 바이트를 디코딩 전에 검사하고, 일치하는 선행 응답으로 파서를 재개했다. 문서가 링크의 무결성 값을 바꾸면 기존 적용을 취소하고 현재 조건의 결과를 사용한다.
- 실제 JDK/JRE 6u45에서 CSS·CSSOM·파서·XML·선행 응답 회귀 49건과 소스 규칙 4개 파일이 통과했다. 같은 문서의 `no-store` 응답 재사용과 상이한 해시의 독립 요청, 불투명 응답 적용 거부를 HTTP로 확인했다.
- 고정 `be33e96`의 `mvn -B -o verify`가 성공했다. JRE 6u45의 엔진 892, TLS 109, 브라우저 4,123, 비디오 41, 데스크톱 66건 모두 실패·건너뜀 없이 통과했다. 예제와 데스크톱 JAR 실행도 통과했다. 로그는 `build/p34-research/reactor-verify-p35-064.log`에 보관했다. 다음 작업은 P35-16-c3e이다.

### 2026-12-12 · P35-16-c3d2 외부 스크립트와 모듈 진입점 무결성

- [W3C Subresource Integrity의 HTML 하위 리소스 검증 절](https://w3c.github.io/webappsec-subresource-integrity/#verification-of-html-document-subresources)의 2026-12-12 조회본을 코드 실행 경로에 적용했다. 외부 고전과 모듈 진입만 각 요소에서 메타데이터를 받고, 모듈 의존 항목에 진입 바이트의 메타데이터를 전파하지 않는다.
- JDK/JRE 6u45에서 스크립트 관련 49건과 선행 SRI 3건을 통과했다. 선행 응답 한 번을 실행한 고전 코드, 손상 및 불투명 코드 실행 거부, 같은 모듈 URL에 대한 상이한 해시의 실패와 정상 소비를 검증했다.
- 다음은 P35-16-c3d3의 스타일시트 무결성이다.

### 2026-12-12 · P35-16-c3d1 선행 응답과 Fetch 무결성

- [WHATWG HTML의 무결성 메타데이터 일치 규칙](https://html.spec.whatwg.org/multipage/urls-and-fetching.html#match-integrity-metadata) 및 [W3C Subresource Integrity 편집자 초안](https://w3c.github.io/webappsec-subresource-integrity/#does-response-match-metadatalist)의 2026-12-12 조회본을 사용했다. JRE 25의 webfetch로 확인한 ETag는 각각 `"6b1bf905-13d90"`, `"69bcdafc-33b2d"`이다.
- 실제 JDK/JRE 6u45에서 순서나 알 수 없는 옵션이 달라도 같은 해시 집합, 다른 집합의 독립 요청, 해시를 지정하지 않은 소비자로의 실패 유지, 정리 뒤 새 요청을 검증했다. 일치한 실패의 경우 네트워크 재요청 및 검증되지 않은 본문 전달이 일어나지 않는다.
- 다음은 P35-16-c3d2의 고전 및 모듈 진입 스크립트 무결성이다.

### 2026-12-12 · P35-16-c3c2 HTMLLinkElement의 선행 링크 관련 DOM 상태

- [WHATWG HTML의 link 요소 규칙](https://html.spec.whatwg.org/multipage/semantics.html#the-link-element)의 2026-12-12 조회본에 따라 실제 처리하는 관계만 지원 토큰으로 답한다. as·crossOrigin·referrerPolicy·fetchPriority는 표준 상태로 읽고 원문 속성은 별도로 유지한다. blocking은 토큰 목록을 노출하며 별도 렌더링 차단 제어는 이 단계에서 추가하지 않았다.
- 실제 JDK/JRE 6u45로 HTML 인터페이스 10건, 요소 상태 17건, 이미지 선행 3건, 옛 링크 2건, DOM 바인딩 13건, 정적 상태 1건이 통과했다. 동적 링크가 반영 속성 접근으로 HTTP 요청을 보내고 선언된 참조 정책을 적용하는 것을 확인했다.
- 고정 `3e3a7b6`의 `mvn -B -o verify`가 성공했다. JRE 6u45의 엔진 892, TLS 109, 브라우저 4,113, 비디오 41, 데스크톱 66건이 모두 실패·건너뜀 없이 통과하고 예제 및 데스크톱 JAR 실행도 통과했다. 로그는 `build/p34-research/reactor-verify-p35-061.log`에 보관했다.
- 다음 작업은 P35-16-c3d1의 선행 응답·Fetch 무결성이다.

### 2026-12-12 · P35-16-c3c1 최종 HTTP Link 헤더의 선행 요청

- [RFC 8288 (2017-10) 부록 B](https://www.rfc-editor.org/rfc/rfc8288.html#appendix-B)와 [WHATWG HTML의 Link 헤더 처리 절](https://html.spec.whatwg.org/multipage/semantics.html#processing-link-headers)을 참조했다. RFC 원문은 JRE 25의 도구로 2026-12-12 조회했다(ETag `W/"4682043dcdd44651b6423e90accd109b"`). 지원하는 선언은 최종 HTTP(S) 응답의 preload이며 별도 anchor 문맥은 채택하지 않는다.
- 실제 JDK/JRE 6u45로 헤더 구문·스크립트·스크립트 없는 반응형 이미지 3건과 후속 회귀 32건을 통과했다. 최종 주소, base 독립성, 참조 생략, 지원하지 않는 타입·매체 및 실제 HTTP 요청 횟수를 확인했다. 다음은 P35-16-c3c2이다.

### 2026-12-12 · P35-16-c3b Fetch와 WebVTT 트랙 선행 소비

- [WHATWG HTML의 링크 요청 작성 절](https://html.spec.whatwg.org/multipage/semantics.html#create-a-link-request)과 [preload 절](https://html.spec.whatwg.org/multipage/links.html#link-type-preload)의 2026-12-12 조회본을 이어서 적용했다. 문서 선행 응답이 일치하면 직접 완료 경로에서도 정상 응답과 같은 오리진·CORS 필터를 거친다.
- 실제 JDK/JRE 6u45에서 통합 5건과 회귀 38건을 확인했다. no-store의 지연 본문, POST의 독립 요청, 쿠키 생략과 익명 모드 차이, Fetch 중단과 링크 완료, 스크립트를 켜거나 끈 상태의 트랙 이벤트 및 정확히 한 번의 네트워크 요청을 검증했다.
- 고정 `ea13700` 검증에서 초기 속성의 정적 상태 검사를 제외한 브라우저 4,104건은 통과했다. 해당 결함은 3ea58fd에서 수정했고 수정 이후 고정 3e3a7b6의 전체 검증은 진행 중이다.
- 다음은 P35-16-c3c의 HTTP Link 응답 헤더 및 DOM이다.

### 2026-12-12 · P35-16-c3a 고전·모듈 스크립트 선행 요청

- [WHATWG HTML의 링크 요청 작성 절](https://html.spec.whatwg.org/multipage/semantics.html#create-a-link-request)과 [preload 절](https://html.spec.whatwg.org/multipage/links.html#link-type-preload)의 2026-12-12 조회본을 참고했다. 링크 요청 원문은 JRE 25의 `tools/webfetch`로 조회했다(Last-Modified 2026-12-11 13:22:13 GMT, ETag `"6b1bf905-5169f"`).
- 파서 진행 중 받은 no-store 응답을 고전 스크립트가 한 번만 요청하고 실행한다. 명시적 CORS로 받은 선행 응답은 동적 고전 스크립트와 모듈 목적에 맞춰 소비한다. CORS를 거부한 경우 같은 응답을 소비해도 코드는 실행하지 않는다. 실제 JDK/JRE 6u45로 총 46건과 Java 소스 규칙 12개 파일의 검증을 통과했다.
- 다음은 P35-16-c3b의 Fetch 및 트랙 소비다.

### 2026-12-12 · P35-16-c2a 초기 이미지 속성 표시의 수명

- 고정 `ea13700`의 Maven 브라우저 단계에서 `StaticStateAuditTest`가 새 파서 스레드 지역 표시를 발견했다. 초기 속성을 받고 있는 요소의 인스턴스에 표시를 두었으며, HTML과 XHTML 파서는 속성을 모두 복사한 뒤 표시를 초기화한다.
- 실제 JDK/JRE 6u45에서 동일 Maven 클래스 트리와 변경 클래스 오버레이로 정적 상태 1건, 이미지 선행 3건, HTML 트리 7건, XHTML 파서 12건을 통과했다. 다음 전체 Maven 검증은 이 수정과 스크립트 선행 요청을 포함한다.

### 2026-12-12 · P35-16-c2b 스타일시트와 글꼴 선행 요청

- [WHATWG HTML §4.6.8.20](https://html.spec.whatwg.org/multipage/links.html#link-type-preload)의 2026-12-12 조회본과 [CSSOM Working Draft 2021-08-26 §6.3.1](https://www.w3.org/TR/2021/WD-cssom-1-20210826/#fetching-css-style-sheets)을 참고했다. CSSOM은 `tools/webfetch` 및 JRE 25로 2026-12-12 조회했다.
- 실제 JDK/JRE 6u45에서 파서 스타일 11건, 웹 글꼴 6건, CSSOM 8건과 관련 회귀를 통과했다. 대기 중인 no-store 스타일·글꼴 응답의 실측 요청 수, CSS 적용과 레이아웃, CORS 실패 재사용, CSS 글꼴과 다른 모드의 선행 요청을 확인했다.
- 다음은 P35-16-c3a이다.

### 2026-12-12 · P35-16-c2a 문서별 preload 캐시와 반응형 이미지

- [WHATWG HTML §4.6.8.20](https://html.spec.whatwg.org/multipage/links.html#link-type-preload)의 2026-12-12 조회본 기준으로 타입·미디어와 이미지 소스 집합을 처리한다. 스크립트 없는 렌더링과 파서 이미지 로드에 같은 소비 키를 적용한다.
- 처음 통합 시험에서 반응형 시작 태그의 속성을 채우는 도중 일반 이미지가 다른 후보를 먼저 요청하는 사례를 찾았다. 파서의 초기 속성 묶음은 삽입 뒤 한 번 사용하며, 브라우저가 완료한 이미지 이벤트는 신뢰 이벤트로 전달한다.
- 실제 JDK/JRE 6u45에서 이미지 선행 3건과 회귀 46건을 검증했다. 진행 중인 no-store 응답의 재사용, 미디어·MIME 필터, CORS 실패와 일반 요청 분리, 동적 링크, 문서 load의 독립성을 확인했다. Java 소스 규칙은 13개 파일을 통과했다. 다음은 스타일과 글꼴 선행이다.

### 2026-12-12 · P35-16-b 데스크톱 탭 아이콘 시험의 Maven 경로

- 직접 JDK 6 검증의 클래스패스에는 브라우저 시험 서버가 있었지만 Maven 데스크톱 모듈에는 포함되지 않았다. 고정 9ddd62b의 `mvn -B -o verify`는 브라우저 4,098건을 포함한 선행 모듈에서 통과하고 데스크톱의 시험 컴파일에서 실패했다. `BrowserTabsTest`는 이제 데스크톱 계층의 `TestPages`로 작은 SVG와 HTML 파일을 만든다. 탭별 아이콘 색, 탭 선택, 교체와 정리의 기존 검증은 그대로 실행한다.
- `mvn -B -o -pl desktopapp -am -DskipTests test-compile`과 실제 JRE 6u45의 화면 환경에서 `BrowserTabsTest` 5건을 통과했다. 변경 Java 2개 파일의 소스 규칙도 통과했다. 전체 재검증 결과는 다음 기록에 남긴다.

### 2026-12-12 · P35-16-c1 HTML 링크 prefetch와 HTTP 캐시

- [W3C HTML5 Recommendation 2014-10-28 §4.8.4.9](https://www.w3.org/TR/2014/REC-html5-20141028/links.html#link-type-prefetch)와 [WHATWG HTML §4.6.8.19/20](https://html.spec.whatwg.org/multipage/links.html#link-type-prefetch)을 참고했다. Living Standard의 다중 페이지 사본은 `tools/webfetch`를 JRE 25에서 실행해 2026-12-12 조회했다(Last-Modified 2026-12-11 13:22:13 GMT, ETag `"6b1bf905-5c8ee"`).
- JRE 6의 기본 HTTP 연결이 `Sec-Purpose`를 보내지 않아 기존 공개 소켓 경로에 연결했다. 실제 헤더를 `Vary: Sec-Purpose` 비교에 사용하고 관리하는 기본 Accept와 Origin도 캐시 변형과 일치시켰다.
- 실제 JDK/JRE 6u45에서 prefetch 통합 4건, 캐시 17건, 아이콘 3건 및 PageView 3건이 통과했다. 기존 브라우저 탐색과 일치하는 따뜻한 캐시 및 다른 표현을 요구하는 Vary, 잘린 본문과 익명 CORS 거부·허용, 호스트 문서의 load와 정리 중 늦은 응답을 확인했다. 다음은 P35-16-c2이다.

### 2026-12-12 · P35-16-b Swing 호스트 및 데스크톱 탭 아이콘

- `SwingWebPanel.getPageIcon()`과 `PROPERTY_PAGE_ICON`을 추가했다. 아이콘은 원래 비율과 알파를 보존하고, 문서를 처음 표시하거나 변경 또는 정리할 때 EDT에서 바뀐 값을 통지한다.
- 실제 JDK/JRE 6u45에서 브라우저 아이콘 4건과 메뉴 통합 12건, 화면 환경 데스크톱 탭 5건을 검증했다. 두 탭의 다른 실제 화소, 선택, 문서 교체, 정리, 이전 이벤트 값, 비동기 이동 동안의 이전 아이콘, 이력 복귀, 폐기와 리스너 해제를 확인했다. 변경한 Java 소스 규칙 10개 파일을 통과했다.
- 다음은 P35-16-c의 링크 선행 리소스다.

### 2026-12-12 · P35-16-a 문서 아이콘 후보와 이미지 요청

- [W3C HTML5 Recommendation 2014-10-28 §4.8.4.5](https://www.w3.org/TR/2014/REC-html5-20141028/links.html#rel-icon)의 로컬 사본을 2026-12-12에 참조했다. 선언된 최상위 아이콘을 처리하며 자동 /favicon.ico 조회는 선택 사항이라 생략했다. 애니메이션 첫 프레임 및 다중 해상도 ICO의 기존 디코더 결과를 호스트에 전달할 예정이다.
- 실제 JDK/JRE 6u45로 `PageLinkIconsTest` 3건과 `PageViewTest` 3건을 통과했다. 이미지 요소와 아이콘이 같은 HTTP 요청을 쓰고, 손상 후보와 미지원 MIME을 건너뛰며, 미디어 조건 및 연결된 DOM 변경에 다시 선택한다. 이전 페이지의 지연 응답과 프레임 아이콘은 현재 최상위 아이콘이 되지 않는다.
- 이전 고정 커밋 `ac60a3f`의 `mvn -B -o verify`를 완료했다. JRE 6u45에서 엔진 892, TLS 109, 브라우저 4,088, 비디오 41, 데스크톱 65건, 예제 및 데스크톱 JAR 실행을 통과했다. 로그는 `build/p34-research/reactor-verify-p35-049.log`에 보관했다.
- 다음은 P35-16-b이다.

### 2026-12-12 · P35-15-c 옛 명령의 프로그램 클릭과 접근 키 대상

- 명령의 `click()`과 DOM 합성 이벤트 전달을 구분한다. `label` 또는 `legend`의 할당 키가 실제 명령을 찾아 기존 활성화 경로를 실행한다.
- 실제 JDK/JRE 6u45에서 요소 상태 16건과 키보드 11건을 통과했다. 다음은 P35-16-a의 문서 아이콘이다.

### 2026-12-12 · P35-15-b 옛 HTMLElement 명령 속성

- HTML5 Last Call 명령의 타입·레이블·아이콘·상태를 읽기 전용으로 제공한다. 입력·옵션·옛 명령의 요소별 속성은 기존 반영 경로를 계속 사용한다.
- 실제 JDK/JRE 6u45에서 HTML IDL 9건, DOM 연결 13건, 요소 상태 15건을 통과했다. 다음은 P35-15-c의 프로그램 클릭과 접근 키 대상 연결이다.

### 2026-12-12 · P35-15-a 옛 문서 명령의 실시간 컬렉션

- [HTML5 Last Call §4.11.5](https://dev.w3.org/html5/spec-LC/commands.html#commands)의 기존 조회 사본(2026-12-12)을 사용해 HTMLDocument 명령 컬렉션을 기존 실시간 요소 컬렉션으로 구현했다.
- 실제 JDK/JRE 6u45에서 HtmlInterfacesTest 8건과 소스 규칙 6개 파일을 통과했다. 다음은 P35-15-b의 이전 명령 속성이다.

### 2026-12-12 · P35-14-b3 옛 도구 모음 선택 목록과 그룹

- 명령 스냅샷으로 이름 없는 메뉴와 선택지를 정리한 뒤 실제 DOM 요소를 플렉스·일반 흐름 상자에 다시 연결한다. 옵션 그룹의 하위 항목은 같은 Swing 드롭다운과 폼 상태 변경 경로를 사용한다.
- 실제 JDK/JRE 6u45에서 메뉴 12건, 메뉴 DOM 5건, 키보드 10건과 레이아웃 548건을 통과했다. 다음은 P35-15-a의 살아 있는 문서 명령 컬렉션이다.

### 2026-12-12 · P35-14-b2 옛 도구 모음의 이름 있는 하위 메뉴

- 레이블 있는 메뉴는 도구 모음에서 드롭다운 컨트롤로 표시한다. 실제 클릭으로 메뉴를 요청하며 브라우저 기본 컨텍스트 메뉴 대신 작성자 항목을 연다. 그 위치는 포커스 상자의 프레임·배율 변환을 재사용한다.
- 실제 JDK/JRE 6u45에서 Swing 메뉴 통합 11건과 키보드 9건을 통과했다. 고정 커밋 `6df932a`의 Maven 검증 5,190건과 JAR 기동도 통과했다. 다음은 P35-14-b3의 이름 없는 메뉴와 선택 목록 전개다.

### 2026-12-12 · P35-14-b1 옛 도구 모음 명령 상자

- HTML5 Last Call §4.11.4.4에 따라 `menu type=toolbar`의 직접·투명 래퍼 자식인 명령을 페이지의 포커스 가능한 상자로 표시한다. 옛 `command`와 `menuitem`의 활성화 순서를 포인터와 키 입력에서도 유지한다.
- 실제 JDK/JRE 6u45에서 도구 모음의 포커스, 클릭, Enter·Space, 비활성, 레이블 갱신을 확인했다. 다음은 P35-14-b2의 이름 있는 하위 메뉴다.

### 2026-12-12 · P35-14-a2 옛 메뉴의 폼 선택 명령

- input 단추·체크·라디오와 select의 실제 옵션을 불변 표시 목록에 담고, 선택은 `ControlActions`의 일반 목록 동작으로 보낸다.
- 실제 JDK/JRE 6u45의 작성자 메뉴 통합 10건과 소스 규칙을 통과했다. 다음은 P35-14-b1의 도구 모음 표시와 입력이다.

### 2026-12-12 · P35-14-a1 옛 메뉴의 링크와 단추 명령

- [HTML5 Last Call 명령 항목](https://dev.w3.org/html5/spec-LC/commands.html)은 2026-12-12에 `tools/webfetch`와 Zulu 25에서 조회했다. Last-Modified는 2011-05-18이다. 명시적 팝업에 옛 링크·단추의 명령과 래퍼를 반영하며 타입을 생략한 메뉴는 HTML 5.1 생성 규칙을 사용한다.
- JDK/JRE 6u45에서 메뉴 회귀 14건과 입력·폼·키보드 검증을 통과했다. 다음은 P35-14-a2의 옛 폼 선택 명령이다.

### 2026-12-12 · P35-13-b 실제 입력의 HTML 접근 키

- 취소되지 않은 접근 키를 포커스 문서의 키 기본 동작에 연결했다. 단순 포커스·클릭·옛 명령 실행을 구분하고 같은 키의 반복을 한 번의 활성화로 처리한다.
- 실제 JDK/JRE 6u45에서 키보드 8건과 메뉴 통합 8건을 통과했다. 고정 커밋 `59f7774`의 전체 Maven 검증 5,182건과 데스크톱 JAR도 통과했다.
- 다음은 P35-14-a의 이전 판본 작성자 메뉴와 도구 모음에 들어가는 명령의 범위다.

### 2026-12-12 · P35-13-a 접근 키의 문서 할당과 IDL

- [HTML5 REC 2014 §7.5](https://www.w3.org/TR/2014/REC-html5-20141028/editing.html#assigning-keyboard-shortcuts)의 보관 사본을 참조했다. 문자와 숫자의 Alt+Shift를 지원한다. 초기 할당은 문서 순서를 쓰고 다른 요소의 변경은 기존 할당에 영향을 주지 않는다.
- 실제 JDK/JRE 6u45에서 DOM 할당 2건, ElementStates 15건과 소스 규칙을 통과했다. 다음은 P35-13-b의 실제 키보드 기본 동작이다.

### 2026-12-12 · P35-12-d3 HTML5 이전 command의 팝업 호환

- [HTML5 Last Call의 command](https://dev.w3.org/html5/spec-LC/interactive-elements.html#the-command-element)와 [트리 구축](https://dev.w3.org/html5/spec-LC/tree-construction.html)을 Java 6 호환 `tools/webfetch`와 Zulu 25로 2026-12-12에 조회했다. 두 문서의 Last-Modified는 2011-05-18이다. head·본문의 빈 태그, 별도 IDL, 클릭 전에 체크하는 옛 명령을 구현했다.
- 실제 JDK/JRE 6u45에서 메뉴 통합·HTML IDL·트리·직렬화·스타일 시험을 통과했다. 외부 고정 자료의 `tests25.dat:79`는 명령 뒤 텍스트를 그 자식으로 둔다. 제품은 이전 판본을 따라 형제로 두므로 스크립트 켬·끔 두 실행이 의도적으로 다르다.
- 다음은 P35-13의 접근 키다.

### 2026-12-12 · P35-12-d2 작성자 메뉴 이미지

- `PageContextMenuIcons`는 문서의 이미지 처리기에서 아이콘을 읽고, 첫 프레임의 표본으로 Swing 메뉴 아이콘을 만든다. 실패한 이미지는 기존 항목 이름과 명령을 그대로 사용할 수 있다.
- 실제 JDK/JRE 6u45에서 메뉴 통합 7건, 리소스 7건, SVG 20건과 소스 규칙을 통과했다. P35-12-c2 고정 검증도 총 5,178건과 데스크톱 JAR 기동에 성공했다. 다음은 P35-12-d3의 HTML5 초안 command이다.

### 2026-12-12 · P35-12-d1 데스크톱과 작성자 메뉴 결합

- 탭·팝업 창은 작성자 메뉴를 받는 같은 호스트 훅에서 링크, 탐색, 복사와 모두 선택 명령을 더한다. 빈 페이지와 작성자 메뉴를 취소한 경우에도 기본 명령을 공급한다.
- 실제 JDK/JRE 6u45 데스크톱 회귀 65건을 통과했다. 실제 Swing 창에서 호버 없는 포인터 위치, 포커스된 링크의 Shift+F10, 두 종류 명령의 단일 메뉴와 선택, 취소 뒤 기본 명령을 확인했다.
- 다음 작업은 P35-12-d2의 메뉴 아이콘이다.

### 2026-12-12 · P35-12-c3 포커스된 요소의 키보드 메뉴

- 키보드 기본 동작을 메뉴 키와 Shift+F10에 연결했다. 키를 반복해도 메뉴는 한 번만 요청하며 취소하면 요청하지 않는다.
- Pointer Events Level 3 §4.2.12의 기존 보관 자료(2026-11-17 조회)를 기준으로 비포인터 입력의 ID를 -1로 보낸다. 포커스 위치를 확대와 프레임 안팎의 좌표로 변환한다.
- 실제 JDK/JRE 6u45에서 메뉴 통합 6건과 관련 입력·대화상자·상세 내용 회귀를 통과했다. 다음 작업은 P35-12-d1의 데스크톱 기본 명령과 조정이다.

### 2026-12-12 · P35-12-c2 옛 메뉴 이벤트와 Swing 팝업

- 포인터 `contextmenu` 뒤 작성자 메뉴를 해석하며, 신뢰된 `RelatedEvent`인 `show` 이후의 항목을 Swing에 표시한다. 호스트는 EDT에서 최종 팝업을 선택할 수 있다.
- 실제 JDK/JRE 6u45에서 취소, 중복 트리거, 150% 확대 좌표, Swing 항목의 선택·스크립트 체크포인트, 스크립트 없이 열기, 팝업 수명, 오래된 명령을 확인했다.
- 다음 작업은 P35-12-c3의 키보드 메뉴와 위치이다.

### 2026-12-12 · P35-12-c1 옛 메뉴 명령 실행

- `LegacyContextMenu.activate`에서 연결을 확인하고 신뢰된 `MouseEvent`로 명령을 실행한다. 클릭을 취소하지 않았고 명령이 여전히 유효하면 체크 또는 같은 부모의 라디오 그룹을 갱신한다.
- `LegacyContextMenuTest` 4건과 두 Java 파일의 소스 규칙 검사를 실제 JDK/JRE 6u45에서 통과했다.
- 다음 작업은 P35-12-c2의 사용자 이벤트와 Swing 팝업 연결이다.

### 2026-12-12 · P35-12-b 옛 컨텍스트 메뉴의 파싱과 IDL

- [HTML 5.1 §8.2의 본문 파싱](https://www.w3.org/TR/2016/REC-html51-20161101/syntax.html#parsing-main-inbody)과 [요소 참조 반영](https://www.w3.org/TR/2016/REC-html51-20161101/infrastructure.html#reflection)을 `tools/webfetch`로 2026-12-12 확인했다. 두 문서는 2020-11-20 수정 시각을 반환했다. 기준 HTML5 2014의 일반 요소 폴백과 달리 컨텍스트 메뉴에 등록된 `menuitem`은 HTML 5.1의 빈 요소 규칙을 사용한다.
- 같은 html5lib-tests 리비전에서 기존의 두 `menuitem` 실행을 포함한 3,074회가 모두 일치했다. 메뉴 요소 참조와 일반 메뉴·팝업의 배치 차이도 검증했다.
- 고정 소스 `4ba3064`의 전체 빌드 검증 5,166건과 데스크톱 JAR 기동이 통과했다.

### 2026-12-12 · P35-12-a 옛 컨텍스트 메뉴의 DOM 모델

- 2026-12-12 `tools/webfetch`를 Zulu 25로 실행해 [HTML 5.1 2016 §4.11](https://www.w3.org/TR/2016/REC-html51-20161101/interactive-elements.html#context-menus), [HTML5 2014 REC](https://www.w3.org/TR/2014/REC-html5-20141028/single-page.html), [HTML5 2011 Last Call](https://dev.w3.org/html5/spec-LC/interactive-elements.html#context-menus)를 확인했다. 반환된 수정일은 각각 2020-11-20, 2019-03-20, 2011-05-18이었다. HTML5 2014 분할 문서의 interactive-elements.html은 404여서 단일 페이지를 사용했다.
- 메뉴 연결과 표시 항목은 HTML 5.1의 처리 순서를 따르며 이전 초안의 popup 이름도 인식한다. 명령 요소의 참조와 표시 문자열·선택 상태의 복사본을 JRE 6u45에서 확인했다.

### 2026-12-12 · P35-10-e 내용 슬롯의 표 생성 자식

- `display:table` 슬롯의 생성 콘텐츠를 익명 표 셀에 모으고, 실제 셀 전후의 배치와 닫힌 상태의 숨김을 검증했다.

### 2026-12-12 · P35-11 처음 확정되는 문서 제목

- 새 JVM에서 고정 커밋 `f826b08`과 후속 클래스 모두 파서가 스크립트로 정한 대화상자 준비 제목을 제때 공개하지 않는 경우를 재현했다. 파싱이 끝날 때 DOM에서 제목을 읽는 변경 이후 같은 회귀 시험을 통과했다.
- 페이지 제목을 생성·변경·제거할 때 잠시 이전 원문 제목을 공개하지 않는지도 JRE 6u45와 EDT 속성 이벤트로 검증했다.

### 2026-12-12 · P35-10-d2b 내용 슬롯의 포인터·포커스 선택자 및 배포 검증

- JRE 6u45의 Swing 입력으로 닫힌 내용 슬롯의 포인터와 호스트 경계가 같은 DOM 대상을 사용해도 다른 스타일을 적용하는 것을 확인했다. 문서의 내부 포커스 변경은 스크립트와 사용자 입력 모두에서 스타일을 갱신한다.
- 고정 소스 `f826b08`에서 전체 Maven 검증 5,161건과 데스크톱 JAR 기동이 통과했다. 두 모달 준비 제목 실행 방식의 차이는 현재 상태 블록에 기록했다.

### 2026-12-12 · P35-10-d2a 내용 슬롯의 정적 선택자 조건

- 호스트의 열린 상태나 구조가 슬롯의 조건이 되는 것을 막고, 상위 요소의 언어 변경과 슬롯에서 상속하는 언어·방향, 논리 의사 클래스, 연쇄 생성 자식까지 검증했다.

### 2026-12-12 · P35-10-d1 내용 슬롯의 첫 줄·첫 글자·표식

- 슬롯의 독립된 표식과 첫 줄의 조각, 실제 첫 글자와 두 번째 줄의 색, 작성자 요약 및 닫힌 슬롯의 표식을 JRE 6u45에서 확인했다.

### 2026-12-12 · P35-10-c2 ::details-content의 생성 자식

- [CSS Pseudo-Elements Level 4 Editor’s Draft §5](https://drafts.csswg.org/css-pseudo-4/#element-backed)를 `tools/webfetch`로 확인한 2026-12-11 판본의 요소 기반 상속과 연쇄 선택자를 참고했다.
- 호스트와 슬롯의 독립된 `::before`·`::after` 구체성, 슬롯에서 상속한 색 및 열기 전후·플렉스의 Swing 화소를 검증했다.

### 2026-12-12 · P35-10-c1 ::details-content 이산 전환 검증

- 시험 시계를 이용해 내용 표시의 이산 전환과 불투명도 보간을 같은 레이아웃에서 확인했다. CSS 전환 엔진의 제품 코드는 그대로 사용했다.

### 2026-12-12 · P35-10-b ::details-content 상자 배치

- 내용 슬롯을 호스트의 자식 상자로 배치하고 닫힌 상태는 CSS 표시 격리로 처리했다. 슬롯 자체의 상자와 자식의 기하를 구분하고 실제 포인터와 Swing 화소를 검증했다.

### 2026-12-12 · P35-08 기존 링크 관계 회귀 기대값

- 대체 `rel`을 다루는 기존 시험은 이름 있는 대체 시트가 연결되고 비활성인지를 확인한다. `rev`만 있는 링크가 시트를 만들지 않는 검증도 유지했다.

### 2026-12-12 · P35-10-a ::details-content 계산 스타일

- [CSS Pseudo-Elements Level 4 Editor’s Draft §5.2](https://drafts.csswg.org/css-pseudo-4/#details-content-pseudo)와 [HTML Living Standard §15.5.5](https://html.spec.whatwg.org/multipage/rendering.html#the-details-and-summary-elements)를 `tools/webfetch`의 Zulu 25로 2026-12-12 조회했다. 수정일은 각각 2026-12-11 15:42:07 UTC, 13:22:15 UTC였다.
- 닫혔을 때 `content-visibility`가 숨김으로 계산되는 것과, 첫 요약과 내용 자식이 서로 다른 상속 경로를 쓰는 것을 JRE 6u45에서 확인했다.

### 2026-12-12 · P35-09 AudioWorklet 회귀의 첫 렌더링 대기

- 고정 소스 72f34f1의 회귀에서 실행 상태가 `running`이어도 400 ms 시점의 `currentTime`이 아직 0인 경우가 있었다. 첫 렌더링의 계산 시간 진행을 기다리며, 이전 수명 주기 확인 조건을 유지한다.
- JDK/JRE 6u45의 AudioWorklet 통합 스위트를 반복 실행했다.

### 2026-12-12 · P35-08-b HTML 기본 스타일과 HTTP Default-Style

- [HTML Living Standard Default style state](https://html.spec.whatwg.org/multipage/semantics.html#attr-meta-http-equiv-default-style)와 [CSSOM Editor’s Draft §6.2.1](https://drafts.csswg.org/cssom/#the-http-default-style-header)을 `tools/webfetch`의 Zulu 25로 2026-12-12 조회했다. 수정일은 각각 2026-12-11 13:22:13 UTC, 15:42:07 UTC였다.
- 실제 HTTP 두 헤더의 순서, 마크업의 덮어쓰기, 스크립트 없는 Swing 그림과 새로고침, 갖고 있던 `CSSStyleSheet` 객체의 즉시 갱신을 확인했다.

### 2026-12-12 · P35-08-a 선호·대체 스타일시트 세트

- [CSSOM Editor’s Draft §6.2](https://drafts.csswg.org/cssom/#css-style-sheet-collections)과 [HTML Living Standard `rel=stylesheet`](https://html.spec.whatwg.org/multipage/links.html#link-type-stylesheet)를 `tools/webfetch`의 Zulu 25로 2026-12-12 조회했다. 수정일은 각각 2026-12-11 15:42:07 UTC, 13:22:13 UTC였다.
- 제목 조건과 CSSOM 객체 유지, 실제 HTTP에서 늦게 연결된 대체 시트의 플래그 및 Swing 화소를 JDK/JRE 6u45에서 검증했다.

### 2026-12-12 · P35-07-c3 대화상자 전환 이벤트

- 여닫기 전후 이벤트와 취소 가능 여부, 같은 작업의 전환 알림 합치기를 검증했다. [상세 결과](progress/legacy.md#p35-07-c3-대화상자-전환-이벤트-2026-12-12)

### 2026-12-12 · P35-07-c2 대화상자 포커스 배치와 복원

- 중첩·빈 모달, 모달 내부 Tab과 비모달의 기존 포커스를 검증했다. [상세 결과](progress/legacy.md#p35-07-c2-대화상자-포커스-배치와-복원-2026-12-12)

### 2026-12-12 · P35-07-c1 모달 외부 입력 제한

- 모달 배경막의 포인터 동작과 키·포커스 제한을 확인했다. [상세 결과](progress/legacy.md#p35-07-c1-모달-외부-입력-제한-2026-12-12)

### 2026-12-12 · P35-07-b2 dialog 바깥 포인터 닫기

- 바깥 포인터 조작의 닫기 정책, 취소, 모달 배경막 및 스크립트 없는 페이지를 검증했다. [상세 결과](progress/legacy.md#p35-07-b2-dialog-바깥-포인터-닫기-2026-12-12)

### 2026-12-12 · P35-07-b1 Escape와 열린 대화상자 순서

- 모달·비모달과 스크립트 없는 문서의 Escape, 키와 cancel 취소를 확인했다. [상세 결과](progress/legacy.md#p35-07-b1-escape와-열린-대화상자-순서-2026-12-12)

### 2026-12-12 · P35-05-b까지 고정 소스 전체 배포 검증

- `4e5c941`의 Maven 배포 검증 5,138건과 예제·데스크톱 JAR 기동이 통과했다. [비디오 배포 검증 기록](progress/video.md#p35-05-b까지-고정-소스의-전체-배포-검증-2026-12-12)

### 2026-12-12 · P35-07-a dialog.requestClose와 closedBy

- 계산된 닫기 정책, 취소, 반환값 및 close 태스크를 JRE 6u45에서 확인했다. [상세 결과](progress/legacy.md#p35-07-a-dialogrequestclose와-closedby-2026-12-12)

### 2026-12-12 · P35-06-b details ToggleEvent

- 예약 교체 순서, 첫·끝 상태, 분리된 요소, 리스너에서 이어지는 상태 변경을 JRE 6u45로 확인했다. [상세 결과](progress/legacy.md#p35-06-b-details-toggleevent-2026-12-12)

### 2026-12-12 · P35-06-a details 배타적 이름 그룹

- HTML 파서, DOM 속성·조각 이동, 스크립트 없는 사용자의 클릭에서 배타적 열림을 검증했다. [상세 결과](progress/legacy.md#p35-06-a-details-배타적-이름-그룹-2026-12-12)

### 2026-12-12 · P35-05-b 브라우저의 기본 details 요약

- 블록·플렉스·그리드의 기본 요약을 그리며 스크립트를 꺼도 키보드와 포인터로 전환된다. [상세 결과](progress/legacy.md#p35-05-b-브라우저의-기본-details-요약-2026-12-12)

### 2026-12-12 · P35-05-a 작성자 summary의 활성화

- 첫 요약의 키보드·포인터 활성화와 취소가 작동하며 하위 링크·버튼의 동작이 유지된다. [상세 결과](progress/legacy.md#p35-05-a-작성자-summary의-활성화-2026-12-12)

### 2026-12-12 · P35-04-b 스크립트를 끈 문서의 WebVTT 자막

- 기본 트랙의 로딩·합성·페이지 폐기와 Java 6 글리프 배치를 검증했다. [상세 결과](progress/video.md#p35-04-b-스크립트를-끈-문서의-webvtt-자막-2026-12-12)

### 2026-12-12 · P35-04-a 영상 위 WebVTT 가로 자막

- 선택형 VP9의 재생 화면에서 외부 자막과 작성자 cue의 표시, 편집, 제거 및 탐색을 JRE 6u45로 검증했다. [상세 결과](progress/video.md#p35-04-a-영상-위-webvtt-가로-자막-2026-12-12)

### 2026-12-12 · P35-03 HTTP Refresh 응답 헤더

- 최종 응답의 주소를 기준으로 선언적 갱신을 예약한다. 로드 대기, 이력 교체, 잘못된 헤더 뒤의 마크업, 프레임과 취소를 JRE 6u45에서 확인했다. [상세 결과](progress/legacy.md#p35-03-http-refresh-응답-헤더-2026-12-12)

### 2026-12-11 · P22-16 현재 배포 범위 대조

- `ef18a48`의 JRE 6u45 배포 검증 5,073건이 통과했다. 실제 오디오 라인 2건의 건너뜀, 외부 HTML 판본 차이와 기능별 호환성 한계를 기록했다. [상세 결과](progress/p22.md#99-p22-16-현재-배포-범위-대조-2026-12-11)

### 2026-12-11 · P22-16 HTML 파싱과 SVG DOM을 포함한 배포 검증

- `1ff66e3`의 `mvn -B -o verify`에서 5,067건과 예제·데스크톱 JAR 실행이 통과했다. [상세 결과](progress/p22.md#98-p22-16-html-파싱과-svg-dom을-포함한-배포-검증-2026-12-11)

### 2026-12-11 · P22-16-l SVG 요소의 class와 공유 DOM API

- 클래스 반영, SVG 포커스와 DOM 이벤트를 화면 결과와 함께 검증했다. JRE 6u45 집중 회귀 79건이 통과했다. [상세 결과](progress/p22.md#97-p22-16-l-svg-요소의-class와-공유-dom-api-2026-12-11)

### 2026-12-11 · P22-16-k CSS Flex 행의 마지막 기준선

- 플렉스 행의 두 기준선 그룹과 교차축 반전을 JRE 6u45 집중 회귀 117건에서 검증했다. [상세 결과](progress/p22.md#96-p22-16-k-css-flex-행의-마지막-기준선-2026-12-11)

### 2026-12-11 · P22-16-j CSS Grid 행 기준선

- 첫·마지막 기준선과 고유 크기 보정을 JRE 6u45 집중 회귀 99건에서 확인했다. [상세 결과](progress/p22.md#95-p22-16-j-css-grid-행-기준선-2026-12-11)

### 2026-12-11 · P22-16-i3 SVG 객체 경계 조회

- getBBox의 사용자 좌표와 자식 변환을 렌더러에서 계산한다. JRE 6u45 집중 회귀 77건이 통과했다. [상세 결과](progress/p22.md#94-p22-16-i3-svg-객체-경계-조회-2026-12-11)

### 2026-12-11 · P22-16-i2-b SVG 루트 길이 반영

- SVG 루트의 스칼라 길이를 단위 있는 객체에 반영했다. JRE 6u45 집중 회귀 76건에서 크기 변경까지 확인했다. [상세 결과](progress/p22.md#93-p22-16-i2-b-svg-루트-길이-반영-2026-12-11)

### 2026-12-11 · P22-16-i2-a SVG viewBox 속성 반영

- viewBox 객체의 양방향 반영과 Swing 화소 변경까지 JRE 6u45 집중 회귀 74건에서 검증했다. [상세 결과](progress/p22.md#92-p22-16-i2-a-svg-viewbox-속성-반영-2026-12-11)

### 2026-12-11 · P22-16 MathML 포함 JRE 6u45 전체 검증

- `b6f3bdc`의 전체 배포 검증에서 5,061건과 예제·데스크톱 JAR 실행이 통과했다. [상세 결과](progress/p22.md#91-p22-16-mathml-포함-jre-6u45-전체-검증-2026-12-11)

### 2026-12-11 · P22-16-i1 SVG 루트와 소유 요소 탐색

- SVG 루트의 프로토타입과 문서 안팎의 하위 트리 탐색을 JRE 6u45에서 검증했다. 집중 회귀 55건이 통과했다. [상세 결과](progress/p22.md#90-p22-16-i1-svg-루트와-소유-요소-탐색-2026-12-11)

### 2026-12-11 · P22-16-h2 HTML5 외부 조각과 루비 파싱

- SVG·MathML 조각과 `rp`에서 나타난 기준 판본의 파싱 차이를 고쳤다. JRE 6u45 집중 회귀 110건이 통과했다. [상세 결과](progress/p22.md#89-p22-16-h2-html5-외부-조각과-루비-파싱-2026-12-11)

### 2026-12-11 · P22-16-h1 외부 HTML5 트리 생성 대조

- JRE 6u45의 html5lib 트리 대조에서 1,545개 사례의 3,074회 실행 중 16회 불일치를 확인했다. [상세 결과](progress/p22.md#88-p22-16-h1-외부-html5-트리-생성-대조-2026-12-11)

### 2026-12-11 · P22-16-g3-e4 수식 글꼴의 첨자 배율과 갱신

- `font-size:math`는 글꼴의 두 첨자 배율을 사용한다. JRE 6u45 집중 회귀 227건에서 배율과 글꼴 교체를 검증했다. [상세 결과](progress/p22.md#87-p22-16-g3-e4-수식-글꼴의-첨자-배율과-갱신-2026-12-11)

### 2026-12-11 · P22-16-g3-e3-c3 수식 한계 보정과 장식 접점

- 장식 접점과 큰 연산자의 한계 보정을 배치에 반영한다. JRE 6u45 집중 회귀 223건이 통과했다. [상세 결과](progress/p22.md#86-p22-16-g3-e3-c3-수식-한계-보정과-장식-접점-2026-12-11)

### 2026-12-11 · P22-16-g3-e3-c2 수식 뒤첨자의 기울임 보정

- 글꼴이 지정한 기울임 보정을 뒤첨자 위치와 수식 너비에 적용한다. JRE 6u45 집중 회귀 223건이 통과했다. [상세 결과](progress/p22.md#85-p22-16-g3-e3-c2-수식-뒤첨자의-기울임-보정-2026-12-11)

### 2026-12-11 · P22-16-g3-e3-c1 OpenType 글리프별 치수 읽기

- 글리프별 치수 표의 두 커버리지 형식과 범위를 검증했다. JRE 6u45 집중 회귀 222건이 통과했다. [상세 결과](progress/p22.md#84-p22-16-g3-e3-c1-opentype-글리프별-치수-읽기-2026-12-11)

### 2026-12-11 · P22-16-g3-e3-b OpenType 늘이기 글리프 조립

- 두 방향에서 글꼴의 원래 변형·부품으로 연산자를 늘인다. JRE 6u45 집중 회귀 221건이 통과했다. [상세 결과](progress/p22.md#83-p22-16-g3-e3-b-opentype-늘이기-글리프-조립-2026-12-11)

### 2026-12-11 · P22-16-g3-e3-a OpenType 글리프 변형과 큰 연산자

- 큰 연산자의 실제 글꼴 변형을 선택하고 원문 연결을 유지한다. JRE 6u45 집중 회귀 219건이 통과했다. [상세 결과](progress/p22.md#82-p22-16-g3-e3-a-opentype-글리프-변형과-큰-연산자-2026-12-11)

### 2026-12-11 · P22-16-g3-e2 웹 글꼴의 수식 치수 적용

- 실제로 선택된 웹 글꼴의 OpenType MATH 상수를 분수·근호·첨자·축에 적용했다. JRE 6u45 집중 회귀 217건이 통과했다. [상세 결과](progress/p22.md#81-p22-16-g3-e2-웹-글꼴의-수식-치수-적용-2026-12-11)

### 2026-12-11 · P22-16-g3-e1 OpenType MATH 상수 읽기

- 글꼴의 수식 상수를 경계 안에서 읽어 픽셀로 환산한다. JRE 6u45 상수 시험과 소스 검사를 통과했다. [상세 결과](progress/p22.md#80-p22-16-g3-e1-opentype-math-상수-읽기-2026-12-11)

### 2026-12-11 · P22-16 고정 커밋 전체 배포 검증

- `9ab0615`의 Maven 전체 검증이 JRE 6u45에서 통과했다. [상세 결과](progress/p22.md#79-p22-16-고정-커밋-전체-배포-검증-2026-12-11)

### 2026-12-11 · P22-16-g3-d2 MathMLElement와 동적 수식 배치

- MathML 인터페이스와 이벤트를 연결했다. JRE 6u45 집중 회귀 208건에 Swing 이벤트 이후 수식 크기와 배경색이 바뀌는 사례를 포함했다. [상세 결과](progress/p22.md#78-p22-16-g3-d2-mathmlelement와-동적-수식-배치-2026-12-11)

### 2026-12-11 · P22-16-g3-d1 MathML 행렬의 행과 셀

- MathML 행렬의 병합, 가운데 축과 셀의 수식 배치를 연결했다. JRE 6u45 집중 회귀 207건이 통과했다. [상세 결과](progress/p22.md#77-p22-16-g3-d1-mathml-행렬의-행과-셀-2026-12-11)

### 2026-12-11 · P22-16-g3-c3 MathML 앞뒤 다중 첨자

- 빈 자리와 유효하지 않은 첨자 쌍을 처리한다. JRE 6u45 집중 회귀 205건에서 양방향 열과 공통 기준선을 검증했다. [상세 결과](progress/p22.md#76-p22-16-g3-c3-mathml-앞뒤-다중-첨자-2026-12-11)

### 2026-12-11 · P22-16-g3-c2-a MathML 인라인 장식 늘이기

- 기반 항 너비에 맞춰 직접·포장된 장식 연산자를 확대하고 JRE 6u45 집중 회귀 203건에서 픽셀과 원문 범위를 확인했다. [상세 결과](progress/p22.md#75-p22-16-g3-c2-a-mathml-인라인-장식-늘이기-2026-12-11)

### 2026-12-11 · P22-16-c11 유한한 CSS 형제 위치 검색

- MathML UA 규칙이 유발하던 형제 탐색을 유한한 위치에서 멈춘다. 5만 요소 문서가 JRE 6u45에서 기존 제한 내에 통과했다. [상세 결과](progress/p22.md#74-p22-16-c11-유한한-css-형제-위치-검색-2026-12-11)

### 2026-12-11 · P22-16-c10 Web Audio 페이지 작업의 수명 검증

- 다수 페이지 폐기를 전용 그룹에서 시험하고 렌더링 결과가 게시됐는지 대기한다. JRE 6u45 수명 시험 8건이 독립 프로세스 5회에서 통과했다. [상세 결과](progress/p22.md#73-p22-16-c10-web-audio-페이지-작업의-수명-검증-2026-12-11)

### 2026-12-11 · P22-16-g3-c1 MathML 한계와 위아래 장식

- 위·아래 한계 및 장식의 배치와 compact의 옆첨자 변경을 구현했다. JRE 6u45 집중 회귀 202건이 통과했다. [상세 결과](progress/p22.md#72-p22-16-g3-c1-mathml-한계와-위아래-장식-2026-12-11)

### 2026-12-11 · P22-16-g3-b3 MathML 수직 연산자와 구분자

- JRE 6u45 집중 회귀 200건에서 괄호의 세로 늘이기, 포장된 연산자, 색상 픽셀, 텍스트 범위 및 크기 제약을 검증했다. [상세 결과](progress/p22.md#71-p22-16-g3-b3-mathml-수직-연산자와-구분자-2026-12-11)

### 2026-12-11 · P22-16-c9 웹 글꼴 요청의 시험 동기화

- 웹 글꼴 요청이 서버에 도착하면 시간을 게시하는 신호를 추가했다. JRE 6u45에서 시험 3건을 별도 프로세스 5회로 검증했다. [상세 결과](progress/p22.md#70-p22-16-c9-웹-글꼴-요청의-시험-동기화-2026-12-11)

### 2026-12-11 · P22-16-g3-b2 MathML 연산자의 문맥별 간격

- 사전 형태와 길이·백분율 간격을 수식 행에 적용하고 JRE 6u45 집중 회귀 198건에서 RTL 및 포장된 연산자 간격을 확인했다. [상세 결과](progress/p22.md#69-p22-16-g3-b2-mathml-연산자의-문맥별-간격-2026-12-11)

### 2026-12-11 · P22-16-g3-b1 MathML 연산자 사전

- MathML Core 부록 B.1에서 연산자 범주와 늘이기 축 자료를 생성하고 형태 대체를 검증했다. sh·bat의 생성물은 일치했다. [상세 결과](progress/p22.md#68-p22-16-g3-b1-mathml-연산자-사전-2026-12-11)

### 2026-12-11 · P22-16-g3-a MathML 제곱근과 일반 근호

- 기준선을 유지하는 제곱근·일반 근호를 구현했다. JRE 6u45 집중 회귀 194건에서 분수 안팎의 배치, RTL과 합성 부품 가시성을 검증했다. [상세 결과](progress/p22.md#67-p22-16-g3-a-mathml-제곱근과-일반-근호-2026-12-11)

### 2026-12-11 · P22-16-g2-c MathML 위첨자와 아래첨자

- JRE 6u45 집중 회귀 191건에서 분수·첨자 배치, 첨자 픽셀과 원문 범위, RTL 및 상속된 간격의 적용을 검증했다. [상세 결과](progress/p22.md#66-p22-16-g2-c-mathml-위첨자와-아래첨자-2026-12-11)

### 2026-12-11 · P22-16-c8 오디오 디코딩 스레드의 수명 검증

- 풀과 실제 콜백 스레드를 해당 서비스 단위로 검증한다. JRE 6u45의 서비스 스위트 19건과 별도 프로세스 8회가 통과했다. [상세 결과](progress/p22.md#65-p22-16-c8-오디오-디코딩-스레드의-수명-검증-2026-12-11)

### 2026-12-11 · P22-16-g2-b MathML 수식 스타일과 깊이

- CSS의 수식 스타일·깊이와 MathML 표현 속성을 적용해 인라인·블록 수식의 중첩 분수 크기를 검증했다. JRE 6u45 집중 회귀 188건이 통과했다. [상세 결과](progress/p22.md#64-p22-16-g2-b-mathml-수식-스타일과-깊이-2026-12-11)

### 2026-12-11 · P22-16-g2-a MathML 분수의 항과 분수선

- 분수의 정상 흐름 두 항과 선택적 분수선을 배치하고 잘못된 항 개수에서는 일반 수식 행을 사용한다. JRE 6u45 집중 회귀 162건이 통과했다. [상세 결과](progress/p22.md#63-p22-16-g2-a-mathml-분수의-항과-분수선-2026-12-11)

### 2026-12-11 · P22-16-g1-c MathML 공간과 표현 속성

`mspace`의 너비와 기준선, 수식 방향·색·크기 속성을 처리한다. 작성자 CSS와 잘못된 값을 포함한 JRE 6u45 집중 회귀 153건이 통과했다. [상세 검증](progress/p22.md#62-p22-16-g1-c-mathml-공간과-표현-속성-2026-12-11)

### 2026-12-11 · P34 최후순위 비디오 재생 계획

사용자 커밋의 비디오 목표와 SVG 완료 체크를 확인했다. P34에 Java 6 선택 모듈의 AV1·VP9 CPU 재생을 등록했다. 현재 배포에서는 기능 표 VID-01의 미지원 표시를 적용한다.

### 2026-12-11 · P22-16-c7 JRE 6 SVG 글꼴 중단 우회

JRE 6의 SVG에서 글자 진행 폭과 윤곽을 구할 때 중단된 글꼴 배열 경로를 피한다. JRE 6u45·8u202에서 각각 50건과 JRE 6u45 글자 시험 24회가 통과했다. [상세 검증](progress/p22.md#61-p22-16-c7-jre-6-svg-글꼴-중단-우회-2026-12-11)

### 2026-12-11 · P22-16-c6 혼합 문서의 화면 게시 대기

혼합 문서 시험은 Swing 화면에서 대상 픽셀을 확인한 뒤 원문을 읽는다. JRE 6u45의 XHTML·SVG 반복 시험 8회와 집중 회귀 151건이 통과했다. [상세 검증](progress/p22.md#60-p22-16-c6-혼합-문서의-화면-게시-대기-2026-12-11)

### 2026-12-11 · P22-16-g1-b MathML 수학 이탤릭 식별자

MathML Core의 한 글자 수학 이탤릭 대응을 추가하고 원문 UTF-16 범위를 보존한다. JRE 6u45 집중 회귀 151건이 통과했다. [상세 검증](progress/p22.md#59-p22-16-g1-b-mathml-수학-이탤릭-식별자-2026-12-11)

### 2026-12-11 · P22-16-g1-a MathML 기본 표시와 수식 행

MathML의 인라인·블록 수식과 행 배치, 대체 주석 숨김 및 HTML 표시값 대체를 적용했다. JRE 6u45 집중 회귀 150건이 통과했다. [상세 검증](progress/p22.md#58-p22-16-g1-a-mathml-기본-표시와-수식-행-2026-12-11)

### 2026-12-11 · P22-16-f 루비 검증 범위 대조

루비 배치 계획을 JRE 6u45 검증과 연결하고 MathML 수식 배치를 P22-16의 다음 독립 작업으로 기록했다. [상세 검증](progress/p22.md#57-p22-16-f-루비-검증-범위와-mathml-계획-2026-12-11)

### 2026-12-11 · P22-16-c5 잘린 응답과 스트리밍 오디오 시험 동기화

잘린 문서 응답에서 상태 완료를 기다리고 오디오 시험에서 출력 큐를 직접 제어한다. 각 사례 8회와 두 스위트 19건이 같은 JRE 6u45 제품 JAR에서 통과했다. [상세 검증](progress/p22.md#56-p22-16-c5-잘린-응답과-스트리밍-오디오-시험-동기화-2026-12-11)

### 2026-12-11 · P22-16-f3-c9 루비 단위와 컨테이너의 기준선 정렬

기반과 주석 수준에서 각각 기준선 상대 이동을 적용한다. 바깥 루비의 단일 이동을 포함해 JRE 6u45 집중 회귀 124건이 통과했다. [상세 검증](progress/p22.md#55-p22-16-f3-c9-루비-단위와-컨테이너의-기준선-정렬-2026-12-11)

### 2026-12-11 · P22-16-f3-c8-d 루비 옆 주석의 텍스트 장식

가로 루비에 딸린 세로 옆 주석을 각각 장식한다. JRE 6u45 집중 회귀 123건이 통과했다. [상세 검증](progress/p22.md#54-p22-16-f3-c8-d-루비-옆-주석의-텍스트-장식-2026-12-11)

### 2026-12-11 · P22-16-f3-c8-c 루비 기반의 상위 텍스트 장식

루비 기반의 정렬 여유에서는 상위 요소의 장식선만 그린다. 장식 색상과 범위를 포함한 JRE 6u45 집중 회귀 122건이 통과했다. [상세 검증](progress/p22.md#53-p22-16-f3-c8-c-루비-기반의-상위-텍스트-장식-2026-12-11)

### 2026-12-11 · P22-16-f3-c8-b 루비 수준의 텍스트 장식

기반과 줄 위·아래 주석 수준에 각각 한 장식선을 그린다. 색과 공백 구간이 포함된 JRE 6u45 집중 회귀 121건이 통과했다. [상세 검증](progress/p22.md#52-p22-16-f3-c8-b-루비-수준의-텍스트-장식-2026-12-11)

### 2026-12-11 · P22-16-f3-c8-a 루비 겹침 속성과 줄 가장자리

`ruby-overhang`을 등록하고 긴 주석의 가로·세로 경계를 확인했다. Maven 배포 JAR를 사용하는 JRE 6u45 루비 관련 52건이 통과했다. [상세 검증](progress/p22.md#51-p22-16-f3-c8-a-루비-겹침-속성과-줄-가장자리-2026-12-11)

### 2026-12-11 · P22-16-f3-c7 병합 루비 열 안의 줄바꿈

병합 묶음에서 모든 대응 수준이 허용하는 열 내부 줄바꿈을 사용한다. JRE 6u45 집중 회귀 146건이 통과했다. [상세 검증](progress/p22.md#50-p22-16-f3-c7-병합-루비-열-안의-줄바꿈-2026-12-11)

### 2026-12-11 · P22-16-f3-c6-e display:contents의 상자 부모

루비와 플렉스·그리드 표시 변환에서 중첩한 `display:contents` 상자를 건너뛴다. CSS 상속과 배치를 포함한 JRE 6u45 집중 회귀 145건이 통과했다. [상세 검증](progress/p22.md#49-p22-16-f3-c6-e-displaycontents의-상자-부모-2026-12-11)

### 2026-12-11 · P22-16-f3-c6-d 비인라인 루비의 주 상자

작성자 지정과 흐름 밖 루비의 블록 주 상자에 서식과 위치를 적용하고 내부 루비에서 암시적 기반과 주석을 대응시킨다. JRE 6u45 집중 회귀 86건이 통과했다. [상세 검증](progress/p22.md#48-p22-16-f3-c6-d-비인라인-루비의-주-상자-2026-12-11)

### 2026-12-11 · P22-16-f3-c6-c 루비 역할별 줄 높이와 그리기

주석의 자체 줄 높이와 기반 줄 높이, 수준 컨테이너의 장식 적용 범위를 확인했다. JRE 6u45 회귀 152건이 통과했다. [상세 검증](progress/p22.md#47-p22-16-f3-c6-c-루비-역할별-줄-높이와-그리기-2026-12-11)

### 2026-12-11 · P22-16-f3-c6-b 내부 역할의 익명 루비 컨테이너

작성자가 일반 요소에 지정한 루비 내부 역할을 주변 인라인 흐름의 익명 루비에서 대응시킨다. 가로·세로의 위치와 원본 노드가 포함된 JRE 6u45 회귀 151건을 통과했다. [상세 검증](progress/p22.md#46-p22-16-f3-c6-b-내부-역할의-익명-루비-컨테이너-2026-12-11)

### 2026-12-11 · P22-16-f3-c6-a 루비의 인라인·블록 표시 변환

루비의 흐름에 남는 직접 자식에 인라인 수준 표시를 부여하고 위치 지정과 float의 내부 루비 역할을 블록화한다. JRE 6u45 회귀 131건이 통과했다. [상세 검증](progress/p22.md#45-p22-16-f3-c6-a-루비의-인라인블록-표시-변환-2026-12-11)

### 2026-12-11 · P22-16-f3-c5-d2 양방향 루비의 간격 배분

루비의 RTL 문자·단어를 시각 순서대로 놓고 양 끝과 내부의 추가 간격을 계산한다. 가로·세로 및 히브리어·라틴어 혼합 입력에서 JRE 6u45 회귀 138건을 통과했다. [상세 검증](progress/p22.md#44-p22-16-f3-c5-d2-양방향-루비의-간격-배분-2026-12-11)

### 2026-12-11 · P22-16-f3-c5-d1 루비 상자 내부의 방향 재정의

루비 기반과 주석 안에서 LTR·RTL 재정의를 적용한다. 라틴어와 히브리어 조각의 배치와 원본 위치를 포함한 JRE 6u45 회귀 136건이 통과했다. [상세 검증](progress/p22.md#43-p22-16-f3-c5-d1-루비-상자-내부의-방향-재정의-2026-12-11)

### 2026-12-11 · P22-16-f3-c5-c 걸친 주석과 병합 수준의 방향

걸친 기반의 RTL 순서를 적용하면서 옆 주석을 물리적으로 오른쪽에 둔다. 병합 수준은 수준 자체의 순서를 사용한다. JRE 6u45 회귀 135건이 통과했다. [상세 검증](progress/p22.md#42-p22-16-f3-c5-c-걸친-주석과-병합-수준의-방향-2026-12-11)

### 2026-12-11 · P22-16-f3-c5-b 루비 세그먼트와 분리된 열의 시각 순서

루비 컨테이너와 기반 수준의 방향을 따로 사용해 분리된 열과 주석을 배치한다. JRE 6u45 회귀 133건에서 LTR·RTL 문단과 주석 대응을 확인했다. [상세 검증](progress/p22.md#41-p22-16-f3-c5-b-루비-세그먼트와-분리된-열의-시각-순서-2026-12-11)

### 2026-12-11 · P22-16-f3-c5-a 루비 양방향 격리 계산값

루비 컨테이너·수준 컨테이너·기반·주석의 `unicode-bidi` 계산값을 CSS Ruby 격리 규칙에 맞췄다. JRE 6u45 UA 16건, CSS 339건과 루비 배치 35건이 통과했다. [상세 검증](progress/p22.md#40-p22-16-f3-c5-a-루비-양방향-격리-계산값-2026-12-11)

### 2026-12-11 · P22-16-f3-c4-c 섞인 루비 주석 수준과 계산 쓰기 모드

명시적 옆 주석의 계산 쓰기 모드에 논리 속성과 자손 상속을 연결한다. 옆 주석의 소스 순서, 걸친 주석, 사이 공백과 `alternate`를 검증했다. JRE 6u45 집중 회귀 147건 및 CSS 339건을 통과했다. [상세 검증](progress/p22.md#39-p22-16-f3-c4-c-섞인-루비-주석-수준과-계산-쓰기-모드-2026-12-11)

### 2026-12-11 · P22-16-f3-c4-b 가로 루비 옆의 세로 주석

가로 기반 옆에 주음 부호를 세로로 배치했다. 높이 보정, `ruby-align:start`와 기본 중앙, 원본 범위 및 그리기를 포함해 JRE 6u45 회귀 130건을 통과했다. [상세 검증](progress/p22.md#38-p22-16-f3-c4-b-가로-루비-옆의-세로-주석-2026-12-11)

### 2026-12-11 · P22-16-f3-c4-a 세로 루비의 inter-character 대체 방향

`inter-character` 계산값을 보존하고 세로쓰기에서 `over` 배치를 사용한다. JRE 6u45 회귀 92건이 통과했다. [상세 검증](progress/p22.md#37-p22-16-f3-c4-a-세로-루비의-inter-character-대체-방향-2026-12-11)

### 2026-12-11 · P22-16-f3-c3-c 줄별 루비 병합과 대응

병합한 루비를 기반의 실제 줄바꿈 기회에서 나누고 줄마다 주석을 독립적으로 재배치한다. JRE 6u45 회귀 127건에서 가로·세로, `keep-all`, 줄 끝 공백과 원본 범위가 통과했다. [상세 검증](progress/p22.md#36-p22-16-f3-c3-c-줄별-루비-병합과-대응-2026-12-11)

### 2026-12-11 · P22-16-c4 루비 줄바꿈 이후 배포 JAR 회귀

제품 코드 `4ee5d57`의 전체 빌드와 시험을 마쳤다. 원본 Opus 벡터의 12개 시험과 별도 TLS 7개 시험이 통과했다. Java Sound 실제 라인 2건은 믹서가 없는 환경에서 건너뛰었다. [상세 검증](progress/p22.md#35-p22-16-c4-루비-줄바꿈-이후-배포-jar-회귀-2026-12-11)

### 2026-12-11 · P22-16-f3-c3-b 같은 줄의 루비 주석 폭 공유

한 줄에서 `merge`의 주석은 기반 묶음의 여유 너비를 공유한다. `auto`는 좁은 기반이 있는 수준을 공유하고 `separate` 수준을 유지한다. JRE 6u45 회귀 125건이 통과했다. [상세 검증](progress/p22.md#34-p22-16-f3-c3-b-같은-줄의-루비-주석-폭-공유-2026-12-11)

### 2026-12-11 · P22-16-f3-c3-a 루비 병합값과 주석 숨김

`ruby-merge`를 등록하고 주석 수준이 `merge`를 상속하거나 `separate`로 재정의할 때의 주석 기하를 확인했다. JRE 6u45 회귀 124건이 통과했다. [상세 검증](progress/p22.md#33-p22-16-f3-c3-a-루비-병합값과-주석-숨김-2026-12-11)

### 2026-12-11 · P22-16-f3-c2-b 루비 단어와 글자 사이의 간격 배분

`space-between`은 내부 기회에 간격을 나누고 `space-around`는 양 끝에도 나눈다. JRE 6u45 회귀 123건에서 가로·세로 위치와 원문 범위를 확인했다. [상세 검증](progress/p22.md#32-p22-16-f3-c2-b-루비-단어와-글자-사이의-간격-배분-2026-12-11)

### 2026-12-11 · P22-16-f3-c2-a 루비 시작·중앙 정렬

기반·주석 단위의 너비와 내부 정렬을 분리한다. `ruby-align:start`와 `center`의 상속 및 가로·세로 글자 위치를 확인했다. JRE 6u45 회귀 113건이 통과했다. [상세 검증](progress/p22.md#31-p22-16-f3-c2-a-루비-시작중앙-정렬-2026-12-11)

### 2026-12-11 · P22-16-f3-c1-b 숨긴 루비 주석의 경계 공백

숨긴 주석을 기준으로 주석 수준을 나눠 앞뒤의 접히는 공백을 제거한다. `pre-wrap` 공백의 크기·원본 범위와 기반 공백을 가로·세로에서 검증했다. JRE 6u45 회귀 120건 통과. [상세 검증](progress/p22.md#30-p22-16-f3-c1-b-숨긴-루비-주석의-경계-공백-2026-12-11)

### 2026-12-11 · P22-16-f3-c1-a 같은 원문과 collapse 루비 주석 숨김

공백과 문자 변환 전 원문이 일치하거나 `visibility:collapse`인 주석을 숨기고 기존 대응을 보존한다. JRE 6u45 회귀 119건이 통과했다. [상세 검증](progress/p22.md#29-p22-16-f3-c1-a-같은-원문과-collapse-루비-주석-숨김-2026-12-11)

### 2026-12-11 · P22-16 중간 실행 목표와 최종 기준의 P33 반영

P22-16과 P33에 맞춰 실행 목표 표에 TLS 1.3 하이브리드 키 교환과 클라이언트의 ML-DSA 서버 인증 검증을 추가했다. 완료 범위는 P00~P33이다. 문서 대조와 `git diff --check`가 통과했다.

### 2026-12-11 · P22-16-f3-b3-b2 인라인 흐름 안의 루비 줄바꿈

앞의 인라인 요소 뒤에 루비가 시작할 공간을 사용하고, 나뉜 루비의 마지막 조각과 분리할 수 없는 다음 열을 같은 줄에 놓는다. JRE 6u45 회귀 117건이 통과했다. [상세 검증](progress/p22.md#28-p22-16-f3-b3-b2-인라인-흐름-안의-루비-줄바꿈-2026-12-11)

### 2026-12-11 · P22-16-f3-b3-b1 서식이 있는 루비 열의 동시 줄바꿈

루비 열을 나눌 때 원본 인라인 요소를 이어 붙이고 원자적 상자의 원본과 크기를 보존한다. JRE 6u45 회귀 107건이 통과했다. [상세 검증](progress/p22.md#27-p22-16-f3-b3-b1-서식이-있는-루비-열의-동시-줄바꿈-2026-12-11)

### 2026-12-11 · P22-16-f3-b3-a 텍스트 루비 기반과 주석의 동시 줄바꿈

모든 대응 수준이 허용할 때 텍스트 루비 열을 나눠 여러 줄에 배치한다. JRE 6u45 회귀 106건에서 가로·세로 조각, 줄바꿈 금지 및 원문 범위를 확인했다. [규격 근거와 검증 기록](progress/p22.md#26-p22-16-f3-b3-a-텍스트-루비-기반과-주석의-동시-줄바꿈-2026-12-11)

### 2026-12-11 · P22-16-f3-b2-c3 명시적 루비 기반의 뒤 공백

기반 텍스트의 접히는 공백을 같은 줄에서 표시하고 바깥 줄 끝에서 제거한다. 공백을 직접 포함하는 상자의 `white-space`와 가로·세로의 원본 범위를 검증했다. JRE 6u45 회귀 105건이 통과했다. [상세 검증](progress/p22.md#25-p22-16-f3-b2-c3-명시적-루비-기반의-뒤-공백-2026-12-11)

### 2026-12-11 · P22-16-f3-b2-c2 루비 공백의 수준별 보존

줄 끝에 있는 공유 공백 열에서 접히는 수준만 제거한다. 가로·세로의 남은 폭, 글꼴 크기가 다른 수준 및 공백의 원본 범위를 확인했다. JRE 6u45 회귀 76건과 Maven 루비 15건을 통과했다. [상세 검증](progress/p22.md#24-p22-16-f3-b2-c2-루비-공백의-수준별-보존-2026-12-11)

### 2026-12-11 · P22-16-f3-b2-c1 루비 기반 수준의 줄바꿈

명시적 `rbc`의 `white-space`와 `word-break`를 같은 수준의 루비 열 사이에 적용했다. 인접한 두 열이 서로 다른 기반 수준에 있을 때에는 루비 컨테이너의 값을 적용한다. JDK 6u45 컴파일, JRE 6u45 회귀 92건과 sourcecheck 4개 파일을 통과했다. [규격 근거와 검증 기록](progress/p22.md#23-p22-16-f3-b2-c1-루비-기반-수준의-줄바꿈-2026-12-11)

### 2026-12-11 · P01-02 · POM 버전 연동 User-Agent

브라우저 JAR의 매니페스트와 `Version.VERSION`이 Maven의 전체 버전 `0.2.0`과 일치하고, 기본 User-Agent는 `swingwebpanel/0.2`임을 JRE 6u45에서 검증했다. `setUserAgent`로 지정한 값은 기본값보다 우선한다.

### 2026-12-11 · P22-16-f3-b2-b · 루비 수준과 세그먼트의 공백

기반과 주석 사이의 공백을 별도 열로 대응해 일반 기반의 순서를 보존한다. 가로·세로 줄바꿈에서 공백을 접고, 한자·가나 사이의 세그먼트 줄 끝과 한글 사이의 구분 공백을 JRE 6에서 확인했다.

### 2026-12-11 · P22-16-f3-b2-a · 공백 없는 루비 열의 줄바꿈

기반 텍스트를 이어 계산한 일반 인라인 줄바꿈 기회에서만 대응한 열을 함께 옮긴다. 한자·한글·가나·라틴어, `keep-all`·`break-all`·`nowrap`, 걸친 주석과 가로·세로 예제를 JRE 6에서 검증했다.

### 2026-12-11 · P22-16-f3-b1 · 루비 주석의 강제 줄바꿈 억제

주석 원문의 연속 개행과 `br`을 접히는 구분 공백으로 처리한다. 기반의 `br`과 DOM 원문은 유지한다. JRE 6u45에서 루비·줄바꿈·인라인·그리기 사례 112건이 통과했다.

### 2026-12-11 · P22-16-f3-a · 루비 주석 방향과 그리기

`ruby-position`의 `over`·`under`·`alternate`를 기반 기준선 기준으로 배치한다. `vertical-rl`과 `vertical-lr` 모두 주석의 배경을 지정된 쪽에 그리고, 가로 주석의 글리프가 기반 아래에 실제로 그려지는지 JRE 6에서 검증했다.

### 2026-12-11 · P22-16-f2 · 루비 기반과 주석 대응

HTML5의 mono·group 루비, 명시적 기반, 여러 수준과 세그먼트에 걸친 주석, 비어 있거나 남는 기반·주석을 JRE 6에서 검증했다. 기반과 주석을 실제 레이아웃 상자로 만들며 DOM과 원문 위치를 유지한다. 주석 위치, 공백, 줄 분리 및 그리기 후속 검증을 P22-16-f3에 기록했다.

### 2026-12-11 · P22-16-f1 · 루비 기본 CSS

`ruby`, `rb`, `rt`, `rbc`, `rtc`의 기본 배치 역할과 주석 글꼴·강조점·공백 기본값을 추가했다. `rp` 숨김과 작성자 CSS의 재정의를 포함해 JRE 6u45에서 38건 통과했다. 실제 주석 배치의 입력과 완료 조건을 AGENTS.md에 기록했다.

### 2026-12-11 · P22-16-c4 · Opus 원본 벡터 재검증

공식 RFC 6716·8251 아카이브를 받고 기록한 SHA-256과 일치함을 확인했다. JRE 6u45 배포 JAR에서 원본 시험 12건을 포함한 `OpusVectorTest` 28건이 통과했다.

### 2026-12-11 · P22-16-b4 · `text-overflow`와 `innerText`

줄임표가 그려져도 `innerText`는 가려진 인라인 자손과 CSS로 변환한 글자를 읽는다. 그림에서 잘린 기존 제품과 비교했고 JRE 6u45의 DOM·인라인·줄임표·그리기 회귀 64건이 통과했다.

### 2026-12-11 · P22-16-c4 · 새 배포 JAR의 전체 검증

이전 웹 글꼴과 Web Audio 실패 네 사례가 모두 새 배포 JAR의 개별 실행과 전체 Maven 검증에서 통과했다. 엔진 892건, TLS 109건, 브라우저 3,885건, 앱 64건이 통과했고 브라우저의 Opus 원본·실제 출력 라인 시험 14건은 환경 조건에 따라 건너뛰었다. 패키징과 실행 JAR smoke에 성공했다.

### 2026-12-11 · P22-16-b3 · select 옵션의 `innerText`

기존 JAR에서 가상 옵션 상자가 공백을 항상 접고 대소문자 변환을 생략하는 사례를 재현했다. 옵션별 CSS 적용을 추가한 뒤 JRE 6u45에서 DOM 및 배치 회귀 37건이 통과했다.

### 2026-12-11 · P22-16-e · 다단 분할 재검증

CSS Fragmentation 3과 CSS Multi-column Layout 1의 기준 판본을 다시 읽고 기존 두 하위 작업의 완료 근거와 CSS-20·CSS-39에 남은 제약을 대조했다. 새 브라우저 JAR로 JRE 6u45의 다단·분할 회귀 35건이 통과했다.

### 2026-12-11 · P18-11 · 미디어 검증 자료 대조

이미지와 오디오의 참조 자료, 실패 사례, 비디오의 명시적 예외를 기능 표 및 `docs/progress/media-matrix.md` 13절에 연결했다. JRE 6u45 배포 JAR의 이미지·표시 236건과 오디오 참조 21건이 통과했고, 32 MiB 힙에서 72 MiB HTTP WAV를 다시 확인했다. P18의 자동 검증을 완료로 기록했다.

### 2026-12-11 · P18-08-d5-c3 · 활성 재생의 취소와 자동 재생

실제 HTTP가 첫 PCM을 내보낸 뒤 끊어지면 네트워크 오류를 한 번 보고하고, 페이지가 바뀌면 기존 페이지에 오류를 보내지 않으며 장치와 스풀을 닫는다. `none`과 `metadata` 힌트의 자동 재생은 필요한 프레임이 모두 도착했을 때 시작했다. JRE 6u45 집중 회귀 87건이 통과했다.

### 2026-12-11 · P18-08-d5-c2 · 미수신 위치 탐색

서버가 2초 위치의 프레임을 보내기 전에 요청을 1초로 바꾸었다. 1초의 바이트가 도착한 뒤 해당 위치에서만 `seeked`와 PCM을 받았고, JRE 6u45 집중 회귀 73건이 통과했다.

### 2026-12-11 · P18-08-d5-c1 · 오디오 버퍼 고갈과 재개

서버가 두 번째 조각을 지연하는 동안 장치와 PCM 버퍼가 비면 `HAVE_CURRENT_DATA`와 `waiting`을 보고하고, 다음 조각의 PCM과 `playing`을 재개했다. JRE 6u45의 실제 조각 응답 시험과 집중 회귀 72건이 통과했다.

### 2026-12-11 · P18-08-d5-b · 오디오 응답의 수신 중 재생

받은 WAV 프레임 4,096개의 버퍼 범위와 `HAVE_FUTURE_DATA`에서의 PCM 출력을 실제 HTTP 조각 응답으로 확인했다. 이후 전송을 완료했을 때 `loadeddata`와 `canplay`가 각각 한 번 게시됐다. JRE 6u45 집중 회귀 94건이 통과했다.

### 2026-12-11 · P18-08-d5-a · 수신 중 오디오 응답의 메타데이터

완료 전 WAV 헤더로 오디오 요소가 `loadedmetadata`를 보고함을 확인했다. 응답 완료의 준비 상태와 전송 중 잘림의 네트워크 오류 코드 2, 페이지 이동 시 파일 해제를 실제 HTTP로 시험했고 JRE 6u45 집중 회귀 65건이 통과했다.

### 2026-12-11 · P18-08-d4-c · 코덱별 수신 중 디코딩 범위

참조 음원 11개로 MP3, AAC ADTS와 세 가지 MP4 배치, Ogg Vorbis·Opus·FLAC, 네이티브 FLAC, WebM Vorbis·Opus가 응답 완료 경로를 사용해 기존 PCM을 유지함을 확인했다. JRE 6u45 참조 음원 회귀 21건이 통과했다. 수신 중 재생의 기능 범위는 AUD-10에 기록했다.

### 2026-12-11 · P18-08-d4-b · WAV·AIFF·AU 수신 중 PCM

`AudioDecoders.openProgressive`는 선언 길이가 있는 세 PCM 컨테이너를 수신 중에 열 수 있다. 길이를 알 수 없거나 다른 형식은 완료 경로에서 해석한다. JRE 6u45에서 최종 데이터와 동일한 PCM 및 수신 중 HTTP WAV의 첫 PCM을 확인하고 회귀 50건을 통과했다.

### 2026-12-11 · P18-08-d4-a · WAV와 AIFF의 필수 청크

두 디코더는 형식과 첫 오디오 청크를 찾은 뒤 읽을 수 없는 후속 청크를 건드리지 않고 PCM 소스를 만든다. 새 회귀를 변경 전 JRE 6u45에서 실패로 확인했고 수정 후 참조 음원 비교를 포함해 47건이 통과했다. HTTP 수신 중 실제 요소의 재생은 후속 연결에서 검증한다.

### 2026-12-11 · P18-08-d3 · 수신 중 오디오 바이트 읽기

공통 미디어 요청의 `StreamingAudioCallback`은 스풀 응답의 본문을 수신 중에 읽을 수 있다. 판독기는 메모리에서 파일로 저장 위치가 바뀌어도 위치를 유지한다. 성공·잘림·취소를 격리한 로컬 HTTP 시험과 기존 오디오 회귀를 포함해 JRE 6u45에서 22건 통과했다. 인코딩 바이트의 전달 방법과 남은 코덱 연결은 `docs/progress/media-play.md`에 기록했다.

### 2026-12-11 · P18-08-d2 · 미디어 preload 열거 속성

`HTMLMediaElement.preload`와 오디오 로더는 `MediaPreload`에서 같은 값을 사용한다. `NoNe`는 가져오기를 미루고 공백이 붙은 ` none `은 기본값 `auto`를 사용한다. IDL로 읽으면 정규 키워드를 반환하며 `getAttribute`는 원래 값을 보존한다. JRE 6u45에서 `MediaElementsTest`와 `DomBindingTest` 33건이 통과했다. 판본과 입력 사례는 `docs/progress/media-play.md`에 기록했다.

### 2026-12-11 · P33-04-d · TLS 1.3 ML-DSA 서버 인증

- 순수 ML-DSA 세 방식의 TLS 1.3 서버 인증을 연결했다. OpenSSL과 Java 6·7로 검증해 P33을 완료했다. [상호 운용 기록](progress/tls-pq.md#p33-04-d-tls-13-certificateverify-상호-운용)

### 2026-12-11 · P33-04-c · RFC 9881 인증서 사슬 검증

- ML-DSA 공개 키와 발급자 서명을 인증서 파서·경로 검증에 연결했다. OpenSSL이 만든 세 조합과 오류 사례가 Java 6·7에서 예상대로 동작했다.

### 2026-12-11 · P33-04-b · ML-DSA-44·65·87 검증

- 순수 신뢰 서명 검증을 구현했다. NIST의 유효·무효 서명 12개와 잘못된 길이, 힌트, 응답 계수를 Java 6·7에서 확인했다.

### 2026-12-11 · P33-04-a · ML-DSA 서버 인증 범위 확정

- FIPS 204, RFC 9881 및 TLS ML-DSA 초안의 인증 경로를 검토했다. 세 매개변수 집합과 시험 조건을 [인증 설계](progress/tls-pq.md#p33-04-a-양자내성-인증-설계)에 기록했다.

### 2026-12-11 · P33-03 · Java 6·7 양자내성 TLS 상호 운용

- 각 JVM에서 OpenSSL 루프백 서버와 하이브리드 TLS 1.3 협상, HTTPS 상태와 본문, SwingWebPanel의 응답 원문을 확인했다. [검증표](progress/tls-pq.md#p33-02-c와-p33-03-협상-및-상호-운용-검증)

### 2026-12-11 · P33-02-c · 하이브리드 TLS 그룹

- 하이브리드 그룹 세 가지를 협상과 키 스케줄에 연결했다. 두 JRE의 TLS 회귀가 각각 104건 통과했다. OpenSSL 독립 서버에서 세 그룹의 TLS 1.3 연결을 확인했다.

### 2026-12-11 · P33-02-b · ML-KEM-768·1024 연산

- Java 6에서 키 생성과 역캡슐화를 구현하고 NIST ACVP 벡터 및 오류 사례를 Java 6·7에서 확인했다. 고정 커밋과 원본 해시는 시험 자료에 있다. [설계와 검증 기록](progress/tls-pq.md)

### 2026-12-11 · P33-02-a · FIPS 202 SHA-3와 SHAKE

- SHA-3 다이제스트와 SHAKE 스트림을 Java 6으로 구현했다. 독립 참고값을 사용한 집중 시험이 Java 6·7에서 통과했고 Java 6 TLS 모듈 회귀 99건이 통과했다.

### 2026-12-11 · P33-01 · 하이브리드 TLS 범위 확정과 기준 시험 정비

- [P33 설계](progress/tls-pq.md)에 RFC 10024 및 독립 서버 검증 조건을 기록했다. 제품 코드를 바꾸기 전 전체 TLS 회귀에서 발견한 인증서 시험의 시계 불일치를 수정하고 JRE 6·7에서 해당 시험을 검증했다.

### 2026-11-27 · P31-13 desktopapp 룩앤필 기본값 Nimbus

- 룩앤필 설정의 기본값을 Nimbus 로 바꿨다. 내용과 검증은 위 현재 상태의 P31-13 블록, 설계는 `docs/progress/desktopapp.md` 7.11절에 있다.

### 2026-11-27 · P31-12 Nimbus 탐색 도구 모음 표시 수정

- 탐색 도구 모음에 Nimbus 스타일을 다시 적용해 실행 중에 바꾼 창과 Nimbus로 시작한 창의 도구 모음·탭 줄이 같게 보이도록 했다. 회귀 시험과 실제 창 검증 결과는 위 현재 상태의 P31-12 블록에 있다.

### 2026-11-27 · P31-12 desktopapp 룩앤필 선택

- 설정의 "콘텐츠" 구역에 룩앤필 선택을 추가했다. 내용과 검증은 위 현재 상태의 P31-12 블록, 설계는 `docs/progress/desktopapp.md` 7.11절에 있다.

### 2026-11-27 · P31 데스크톱 웹 브라우저(desktopapp) 완료

- P31-01~11을 모두 끝냈다. 항목별 내용은 위 현재 상태의 P31 블록들, 설계와 결정은 `docs/progress/desktopapp.md`, 실제 창 확인은 `docs/progress/uicheck.md`의 2026-11-27 절에 있다.
- 인쇄 확인은 PDF 인쇄 서비스로만 했다. 실제 창 확인을 다시 할 때도 `tools/uicheck --printpdf` 만 쓰고, 앱의 "인쇄..." 명령은 실제 창에서 실행하지 않는다.

### 2026-11-27 · 모듈별 Javadoc 생성 스크립트

- `javadoc.bat`과 `javadoc.sh`로 네 모듈의 문서를 생성했다. 실행 방법은 루트 README에, JDK 6u45 검증 결과는 위 현재 상태에 기록했다.

### 2026-11-26 · P29-10-c3c 브라우저 격리 권한과 공유 저장소

- [HTML Living Standard의 Workers §10.2](https://html.spec.whatwg.org/multipage/workers.html#worker-processing-model) 2026-11-25 11:33:24 GMT 판 및 [Permissions Policy §9.7](https://www.w3.org/TR/permissions-policy/#algo-define-inherited-policy-in-container) 2026-10-26 판을 2026-11-26에 `tools/webfetch`로 조회했다.
- 실제 HTTP 문서에서 전용 Worker 및 OfflineAudioContext의 AudioWorklet과 공유 버퍼가 왕복한다. Worker 응답에 COEP가 없으면 로딩 오류를 보낸다. iframe의 `allow`와 문서의 Permissions-Policy의 거부·위임, 서로 다른 오리진의 `messageerror`를 확인했다. 공유 Worker는 자신의 응답 정책으로 격리 능력을 얻는다.
- 응답 정책의 보고 전용 전송과 별도 브라우저 창 그룹은 제품 범위에서 제공하지 않는다. 독립 엔진은 HTML 호스트의 권한 모델 없이 ECMA-262 공유 메모리를 제공한다.

### 2026-11-26 · P29-10-c3b 교차 오리진 리소스 제한과 credentialless

- [WHATWG Fetch §3.7](https://fetch.spec.whatwg.org/#cross-origin-resource-policy-header) 2026-11-20 13:36:47 GMT 판의 CORP 판정과 HTML §7.1.4의 프레임 응답 조건을 적용했다. CORS 응답은 기존 검사를 유지한다. 304는 캐시 헤더 병합 뒤 검사한다.
- [Public Suffix List](https://publicsuffix.org/list/public_suffix_list.dat) 2026-11-25_16-42-05_UTC판(`b859dc136777a7efd40c38fbf27a673a45ee31cf`, SHA-256 `ea25e3e99ba3732764294e1a3cc1e4e339a0dc73c21eac886d2ce0c7d9cc768b`)을 2026-11-26에 `tools/webfetch`로 조회했다. ICANN 및 민간 규칙과 MPL 2.0 고지를 포함한 원본을 JAR에 싣는다.
- 실제 HTTP 요청에서 CORP가 없는 캐시된 스크립트의 차단, 명시적 CORP 및 CORS 허용, 프레임 탐색과 credentialless 리디렉션·캐시를 검증했다.

### 2026-11-26 · P29-10-c3a COOP·COEP 응답 메타데이터와 신뢰 가능한 오리진

- [WHATWG HTML Living Standard §7.1.3~7.1.4](https://html.spec.whatwg.org/multipage/browsers.html) 2026-11-25 11:33:24 GMT 판과 [W3C Secure Contexts §3.1](https://www.w3.org/TR/secure-contexts/#is-origin-trustworthy) 2023-11-10 판을 2026-11-26에 `tools/webfetch`로 조회했다.
- 구조화 헤더의 토큰과 선택 매개변수를 검사하고 중복 헤더, 목록, 따옴표로 감싼 정책 값은 기본 정책으로 처리한다. 최종 문서 및 일반·모듈 스크립트의 리디렉션과 루프백을 확인했다.

### 2026-11-26 · P29-10-c2b 이동 전후 최상위 WindowProxy 정체성

- [WHATWG HTML Living Standard §7.2.3](https://html.spec.whatwg.org/multipage/nav-history-apis.html#the-windowproxy-exotic-object) 2026-11-25 11:33:24 GMT 판의 최상위 창 정체성에 맞춰 컴포넌트 단위로 문맥을 유지한다.
- 로딩 중 스크립트의 자기 참조와 확정 문서 교체를 시험했다. 대체된 요청을 늦게 완료시켜도 보관한 프록시의 속성이 새 전역에서 조회된다. 기존 `window.name` 값은 문서별 수명을 유지한다.

### 2026-11-26 · P29-10-c2a 동일·교차 오리진 창의 반사 연산

- [WHATWG HTML Living Standard §7.2](https://html.spec.whatwg.org/multipage/nav-history-apis.html#the-windowproxy-exotic-object) 2026-11-25 11:33:24 GMT 판을 2026-11-26에 `tools/webfetch`로 조회했다.
- 서로 다른 서버의 프레임에서 숫자·이름 조회, 프로토타입의 불변성, 자체 키와 기술자, 허용 목록 외 속성의 SecurityError를 실제 HTTP로 확인했다. 교차 오리진의 `close`는 기존 단일 컴포넌트 창 동작과 같은 빈 메서드이다.

### 2026-11-26 · P29-10-c1 타 렐름 eval과 중첩 이벤트 속성의 활성 레코드

- [WHATWG HTML Living Standard §8.1.6.7](https://html.spec.whatwg.org/multipage/webappapis.html#hostloadimportedmodule)과 [§8.1.8.1](https://html.spec.whatwg.org/multipage/webappapis.html#event-handler-attributes)의 기존 2026-11-26 조회 자료를 사용했다. 모듈 가져오기는 실제 실행 렐름과 독립적으로 활성 스크립트 레코드의 설정을 사용한다.
- 이벤트 속성은 자체 레코드 없이 생성한다. 중첩 실행은 현재 호출의 바깥 레코드를 쓰고 직접 전달한 이벤트는 문서 base URL을 사용한다. iframe 시험은 부모 모듈의 단일 네임스페이스, 자식 쪽 eval Promise와 등록 순서가 유지되는 마이크로태스크를 확인한다.
- 브라우저 Maven 필터와 JDK 6u45 TestRunner로 엔진·브라우저 관련 시험 49건을 통과했다.

### 2026-11-26 · P29-10-b3 독립 엔진 및 표준 Java 스크립팅 경계

- JDK 6u45에서 Java 배열 입력, 버퍼 크기 변경·분리, 공유 버퍼의 직접 바이트 접근 제한과 독립 스냅숏을 확인했다. `ScriptEngineManager`로 얻은 JSR 223 엔진에서 컴파일 스크립트의 형식화 배열 핸들과 오류의 `cause`·`errors` 정체성을 확인했다.
- ECMAScript 제17판 §16.2의 타입 지정 JSON 모듈을 `ModuleLoader.WithAttributes`로 연결해 JSR 223의 동적 import와 독립 엔진의 정적 import가 같은 값을 쓰는지 확인했다. 창·Worker·AudioWorklet 관련 스위트와 모듈 경계·상수 풀 검사도 통과했다.

### 2026-11-26 · P29-10-b2 오류 원인과 집계 목록의 구조화 복제

- [WHATWG HTML LS §2.7](https://html.spec.whatwg.org/multipage/structured-data.html) 2026-11-25 11:33:23 GMT 판의 오류 부가 데이터 범위에 근거했다. AggregateError 유형의 복원은 이 프로젝트의 기존 확장을 유지한다. 비교 실행한 V8 14.6(Node 26.13)은 이 입력을 Error로 복원하고 cause를 보존한다.
- 오류를 먼저 등록하고 원인과 집계 목록을 같은 그래프로 처리한다. 접근자와 상속된 필드는 직렬화에서 건너뛰고 자체 값 undefined는 보존한다. 원인에 복제 불가능한 DOM 노드가 들어 있으면 DataCloneError를 던진다.
- `mvn -B -o -pl browser -am test -Dtest.filter=StructuredCloneTest`와 별도 JDK 6u45 TestRunner로 관련 30건을 검증했다.

### 2026-11-26 · P29-10-b1 가변 버퍼의 구조화 복제와 전송

- [WHATWG HTML Living Standard §2.7](https://html.spec.whatwg.org/multipage/structured-data.html) 2026-11-25 11:33:23 GMT 판을 2026-11-26에 `tools/webfetch`로 조회했다.
- 가변 버퍼와 정적 버퍼의 구분, 뷰의 자동 길이, 같은 저장소를 공유하는 참조를 보존한다. 직렬화 getter가 전송 버퍼를 축소하면 전송 시점의 바이트와 최대 길이를 사용한다. 수신 측에서 크기를 다시 늘리면 뷰를 사용할 수 있다.
- `mvn -B -o -pl browser -am test -Dtest.filter=StructuredCloneTest` 및 JDK 6u45 `TestRunner --scan target/test-classes --filter <이름>`으로 브라우저 시험 47건을 통과했다.

### 2026-11-26 · P29-10-a3d 동기·비동기 위임 이터레이터

- 제17판 §27.1.5, for-await 및 yield* 의미에 따라 Async-from-Sync 어댑터는 공용 프로토타입을 상속하고 next를 기록에 저장한다. 순회 중 next가 교체되어도 저장한 메서드를 사용한다. return과 throw는 요청할 때 읽으며 동기 위임 종료의 예외를 보존한다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 880건과 전체 내장 표 759개 항목 통과. 차이 허용 목록은 비어 있고, 자체 프로퍼티 순회에서 문서화한 호스트 확장 세 건의 사유를 검증한다.

### 2026-11-26 · P29-10-a3c 동적 함수 종류와 비동기 제너레이터

- 제17판 §20.2.1.1.1·§27.3~27.7에 따라 GeneratorFunction, AsyncFunction, AsyncGeneratorFunction의 동적 매개변수와 본문을 구분하고 newTarget의 프로토타입을 적용했다. 바인딩·프록시 대상의 렐름에서 기본 프로토타입을 조회한다.
- 비동기 제너레이터는 함수별 prototype을 상속하며 공용 AsyncIteratorPrototype의 @@asyncIterator를 사용한다. 프로토타입과 생성자 태그·기술자, await·yield, 동적 생성과 파라미터 조기 오류를 검증했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 877건과 현재 내장 표 755개 항목 통과.

### 2026-11-26 · P29-10-a3b 이터레이터 프로토타입

- 제17판 §23.1.5 및 §23.2.3의 배열·형식화 배열 이터레이터를 하나의 구현으로 통합했다. 서로의 next를 사용할 수 있으며, 형식화 배열에 덮어쓴 length 대신 현재 뷰 경계를 확인한다. 축소 때문에 일시적으로 접근할 수 없으면 TypeError가 발생하고 재성장 후 같은 인덱스에서 재개한다.
- Iterator, 헬퍼, 래퍼, String·RegExp·Map·Set 이터레이터의 자체 속성과 상속을 표에 추가했다. 표에 없는 프로퍼티는 문서화한 세 확장을 제외하고 실패로 기록한다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 874건, 현재 내장 표 732개 항목 통과.

### 2026-11-26 · P29-10-a3a 약한 참조, Promise, Reflect, Proxy

- 제17판 26~28장의 해당 객체를 대조했다. 기존 독립 엔진의 console·print와 FinalizationRegistry.cleanupSome에는 확장 사유를 등록했고 해당 프로퍼티의 존재와 표준 목록 중복 여부를 확인한다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 873건, 현재 내장 표 695개 항목 통과.

### 2026-11-26 · P29-10-a2 내장 객체 표 23~25장

- 구체 TypedArray 12종의 BYTES_PER_ELEMENT 값·기술자, 생성자/프로토타입 상속 사슬, Array의 length와 unscopables, 배열·키 컬렉션·버퍼·Atomics·JSON의 추가 메서드를 확인했다.
- 제17판 §23.2.3.16의 TypedArray.includes를 추가했다. 초기 길이를 기준으로 탐색하고 fromIndex 변환으로 사라진 인덱스는 undefined로 비교한다. `BuiltinPropertiesTest`의 기존 속성 목록과 신규 회귀를 함께 검증했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 873건, 현재 내장 표 688개 항목 통과.

### 2026-11-26 · P29-10-a1 내장 객체 표 19~22장, B.2

- `ConformanceTable`에 globalThis, Object.groupBy, Error.isError, BigInt, Math.f16round/sumPrecise, String well-formed·pad·trim 별칭, RegExp.escape·플래그 getter와 상속 사슬을 추가했다. 함수 프로토타입의 caller·arguments는 같은 %ThrowTypeError% 접근자를 공유하며 함수 메타데이터는 변경할 수 없다.
- 제17판 §21.2에 맞춰 인수 없는 BigInt 호출은 TypeError, newTarget 검사에서는 생성자로 인식되지만 직접 구성은 TypeError로 처리한다. BigInt.prototype은 일반 객체이며 toString은 radix 변환 전에 수신자를 검증한다. 이미 범위 안에 드는 큰 ToIndex 폭은 그대로 처리하고 Java 6에서 표현 불가능한 결과는 RangeError로 보고한다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 871건, 현재 표 576개 항목 통과.

### 2026-11-26 · P29-09-e 구판 통합 회귀

- `EsLegacyCompatTest` 4건과 `AnnexB17ConformanceTest` 3건을 추가했다. 구판 코드와 현대 내장 객체를 같은 스크립트에서 실행하고, Annex B의 허용 문맥과 조기 오류를 구분해 확인했다. 라벨·switch 함수 및 매핑된 arguments의 비교 값은 V8 14.6.202.34에서도 확인했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 868건 통과. P29-10의 전수 표와 호스트 검증 항목을 나눴다.

### 2026-11-26 · P29-09-d3b HostMakeJobCallback 및 HostCallJobCallback

- ECMA-262 제17판 B.3.7과 WHATWG HTML §8.1.6.6.1·§8.1.6.6.6(`https://html.spec.whatwg.org/multipage/webappapis.html`, Last-Modified 2026-11-25, 조회 2026-11-26, JRE 25 `tools/webfetch`)을 대조했다.
- 이행·거부 반응과 thenable 작업이 등록한 곳의 활성 원문 키와 incumbent를 실행 동안 복원한다. 외부 스크립트의 `.then(eval)`이 별도 스크립트에서 확정되어도 등록 경로로 가져오며, 활성 레코드가 없는 이벤트 속성은 문서의 기준 URL을 쓴다.
- `mvn -B -o -pl engine test` 861건, `mvn -B -o -pl browser -am test -Dtest.filter=ModuleScriptTest` 8건, JDK 6u45 TestRunner의 프레임·워커·워크릿·페이지 시험 44건이 통과했다.

### 2026-11-26 · P29-09-d3a eval·재개 시 활성 원문 키

- ECMA-262 제17판 함수의 ScriptOrModule과 eval·모듈 실행을 대조했다. 실행 범위에 상대 import에 쓰는 키를 저장한다. 파생 함수·꼬리 호출·await/yield에서 정의 위치를 복원한다. 이벤트 속성 함수는 활성 스크립트 레코드 없이 실행해 호스트 기준 URL을 사용할 수 있다.
- 최상위 await가 여러 개 있는 모듈에서 이전 await와 그 앞 문장을 다시 실행하던 문제를 수정했다. 재개 상태가 모듈의 문장 위치를 보존한다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 859건, `mvn -B -o -pl browser -am test -Dtest.filter=ModuleScriptTest` 6건 통과.

### 2026-11-26 · P29-09-d2 HostEnsureCanAddPrivateElement

- ECMA-262 제17판 B.3.8과 WHATWG HTML §8.1.6.1(`https://html.spec.whatwg.org/multipage/webappapis.html#hostensurecanaddprivateelement`, Last-Modified 2026-11-25, 조회 2026-11-26, JRE 25 `tools/webfetch`)을 기준으로 현재 문서와 교차 오리진의 WindowProxy·Location에 private 요소 추가를 제한한다.
- private 메서드는 필드 초기화 전에 추가하고 필드는 초기화 뒤에 추가한다. 부분 초기화 중의 존재 검사, 중복 추가, private 이름을 캡처하는 중첩 함수, 확장 불가 일반 객체, 별도 프록시 객체를 검증했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 857건, TestRunner의 FrameWindowTest 10건과 HtmlAllCollectionTest 2건 통과.

### 2026-11-26 · P29-09-d1 HTMLAllCollection과 [[IsHTMLDDA]]

- ECMA-262 제17판 B.3.6, WHATWG HTML §2.6.4.1, Web IDL §3.9를 기준으로 브라우저의 기존 일반 컬렉션 래퍼를 바꿨다. `document.all`은 호출과 인덱스·이름 조회를 지원하고, 같은 이름이 여러 번 나타나면 라이브 HTMLCollection을 반환한다. 정체성, 열거 여부, DOM 변경 후 조회, 프록시와 독립 엔진의 동작을 검증했다.
- HTML Living Standard 원문은 `https://html.spec.whatwg.org/multipage/common-dom-interfaces.html#htmlallcollection` (Last-Modified 2026-11-25, 조회 2026-11-26, JRE 25 `tools/webfetch`)에서 확인했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 856건, `mvn -B -o -pl browser -am test -Dtest.filter=HtmlAllCollectionTest` 2건, TestRunner의 DomBindingTest 8건 통과.

### 2026-11-26 · P29-09-c2 정규식 뒤쪽 탐색

- ECMA-262 제17판 §22.2.2의 뒤쪽 탐색과 역참조 순서에 맞춰 현재 위치에서 역방향으로 검색한다. 대안 우선순위, 탐욕·지연 반복, 중첩 단언 방향, 캡처 되돌리기, 보충 문자 및 단계 한도에 대한 회귀 시험을 추가했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 855건 통과.

### 2026-11-26 · P29-09-c1 레거시 정규식과 lastIndex

- 부속서 B.1.2의 8진·클래스 제어·identity escape와 선택적 선행 탐색, B.2.4의 원래 패턴 재컴파일을 JDK 6u45에서 검증했다. `mvn -B -o -pl engine test` 853건이 통과했다.
- 제17판 §22.2.7.2는 검색기 입력에 전체 코드 포인트를 사용하되 결과 배열의 시작을 원래 lastIndex로 기술한다. V8 14.6.202.34 대조에 따라, 서로게이트 쌍 중간에서 성공하면 전체 문자의 시작과 길이를 반환한다. 뒤쪽 탐색은 P29-09-c2에서 진행한다.

### 2026-11-26 · P29-09-b 판본 전이

- ECMA-262 제17판 §28.1과 부속서 E·F를 대조했다. 스크립트와 프록시에 남은 ES2015 전용 enumerate를 제거했고 실제 for-in에서 기존 열거 동작을 검증했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 849건 통과. 이진·8진 변환, U+180E, 배열 길이 변환의 부작용, 조기 오류와 런타임 오류 경계, 현재 기술자를 확인했다.
- 다음은 P29-09-c1 정규식의 레거시 구문·검색 경계다.

### 2026-11-26 · P29-09-a2 호출 대입 대상과 P29-09-a 완료

- 비엄격 코드의 대입·증감·for-in/of/await에서만 B.3.9 런타임 검사를 적용한다. 엄격 코드, 논리 대입, 선택적 체인과 구조 분해는 조기 오류다.
- 제17판 §14.7.5.7의 반복문은 호출 평가 완결 직후 ReferenceError를 직접 던지므로 호출 실패의 원래 오류와 IteratorClose가 생략된다. TC39 편집본(https://tc39.es/ecma262/multipage/ecmascript-language-statements-and-declarations.html, 2026-11-25 Last-Modified, 2026-11-26 조회, JRE 25)에서도 같은 순서를 확인했다. Web 호환을 위해 V8 14.6.202.34와 같이 원래 호출 오류를 보존하고 이터레이터 닫기를 실행한다.
- JDK 6u45로 `mvn -B -o -pl engine test` 845건 통과. 제너레이터·비동기 중단 뒤 호출 및 닫기, 호출의 부작용과 우변 평가 순서를 검증했다. 다음은 P29-09-b다.

### 2026-11-26 · P29-09-a1 비엄격 for-in 초기화식

- ECMA-262 제17판 B.3.5에 맞춰 우변보다 먼저 초기화하며 nullish 우변에서도 초기화한다. with에서 결정한 바인딩과 제너레이터 상태를 보존한다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 841건 통과. 엄격 모드·for-of·구조 분해·복수 선언의 조기 오류와 익명 함수 이름 추론을 확인했다.
- 다음은 P29-09-a2 호출 대입 대상이다.

### 2026-11-26 · P29-09 하위 작업 계획

- 앞 단계에서 확인한 B.3.5/B.3.9, Reflect.enumerate, 뒤쪽 탐색을 별도로 정리했다. 호스트와 구판 통합 검증을 이어간다.
- 다음 구현은 P29-09-a1이다.

### 2026-11-26 · P29-08-e2 Date 시간 형식 및 P29-08 완료

- ECMA-262 제17판 §21.4.1.32~33에 맞춰 일반 오프셋 문법과 Date의 분 단위 형식을 구분한다. V8 14.6에서 압축 오프셋의 호환 동작과 24시 소수 초 제약을 대조했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 838건을 검증했다. UTC 날짜 전용, 현지 시각, 음의 0 오프셋, TimeClip 양쪽 경계, 명시 오프셋 적용과 인수 변환 중 시간대 변경을 확인했다.
- 다음 작업은 P29-09의 이전 판본 및 Annex B 호환 검증이다.

### 2026-11-26 · P29-08-e1 시간대 오프셋

- ECMA-262 제17판 §21.4.1.33/A.7대로 부호가 있는 시간, 선택한 분·초, 점·쉼표와 1~9자리 소수 초를 검사한다. 혼합 구분자와 한도를 넘긴 값은 거부한다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 835건 통과. 다음 작업은 P29-08-e2 Date 형식 적용 및 경계 검증이다.

### 2026-11-26 · P29-08-d2 JSON.parse 원문 문맥 및 P29-08-d 완료

- ECMA-262 제17판 §25.5.2.4에 맞춰 원래 원시 토큰의 source를 제공한다. 객체·배열 또는 교체한 값에는 독립된 빈 context가 전달된다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 833건을 검증했다. 정밀 숫자·이스케이프, 배열 요소·형제 속성 변경, 삭제 실패, 중복 키, 콜백에서의 재진입을 확인했다.
- 다음 작업은 P29-08-e1 시간대 오프셋 문자열이다.

### 2026-11-26 · P29-08-d1 JSON 원문 토큰

- ECMA-262 제17판 §25.5.1·3·4에 맞춰 유효한 원문의 숫자 정밀도와 이스케이프 표기를 보존한다. 잘못된 유니코드 이스케이프는 거부하고 JSON 문법에 맞는 단독 서로게이트 코드 단위나 이스케이프를 그대로 유지한다. 이 동작은 V8 14.6에서도 확인했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 830건이 통과했다. 교차 realm과 프록시의 브랜드, 동결 기술자, 숫자·문자열 토큰, toJSON·replacer 순서를 확인했다.
- 다음 작업은 P29-08-d2의 reviver 원문 문맥이다.

### 2026-11-26 · P29-08-c Math.sumPrecise

- ECMA-262 제17판 §21.3.2.34의 이터레이션과 합산을 구현했다. 상쇄, 작은 비정규 수, 중간값, 최대 유한 값과 무한대의 경계를 검증했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 827건 통과. NaN 뒤에도 입력 검사를 계속하고, 호출자 오류와 이터레이터 자체 오류에서 닫기 동작이 달라짐을 확인했다.
- 다음 작업은 원문 JSON 값 P29-08-d1이다.

### 2026-11-26 · P29-08-b 오류 내부 브랜드

- ECMA-262 제17판 §20.5.2.1과 Web IDL §3.14의 내부 슬롯을 기준으로 두 Error 설치 경로 및 브라우저 DOMException을 연결했다.
- JDK 6u45에서 다른 realm, 프록시·철회된 프록시, 프로토타입 제거, DOM에서 발생한 오류와 구조화 복제의 수신자 프로토타입을 검증했다. 엔진 824건, 관련 브라우저 26건이 통과했다.
- 다음 작업은 P29-08-c의 Math.sumPrecise다.

### 2026-11-26 · P29-08-a Promise 정적 메서드

- ECMA-262 제17판 §27.2.4.8~9대로 capability를 먼저 생성한다. 반환한 thenable을 받아들이고 콜백의 오류를 거부로 전달한다. 사용자 해결 함수의 오류는 직접 전파된다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 823건, P29-07 후속 브라우저 StructuredCloneTest 16건을 검증했다. 다음은 P29-08-b다.

### 2026-11-26 · P29-08 하위 작업 계획

- Promise capability와 Error 내부 브랜드, Math.sumPrecise, JSON 직렬화와 원문 복원, Date 오프셋을 각각 구현·검증하도록 하위 작업을 추가했다.
- JSON 원문 값과 reviver, 일반 오프셋 문법과 Date 문자열 형식을 각각 분리했다. 첫 구현은 P29-08-a다.

### 2026-11-26 · P29-07-e RegExp.escape 및 P29-07 완료

- ECMA-262 제17판 §22.2.5.1과 §22.2.5.1.1의 고정 길이 16진 이스케이프, 구문 문자와 구두점, 공백과 고립 서로게이트를 구현했다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 820건을 검증했다. 일반·u·v 모드의 생성자와 리터럴 왕복, 선행 역참조·NUL 이스케이프 뒤의 숫자, 비문자열 인수와 기술자를 확인했다.
- 다음 작업은 P29-08의 최신 내장 객체와 Date 규격 대조다.

### 2026-11-26 · P29-07-d 인라인 정규식 수정자

- ECMA-262 제17판 §22.2.2.7.4의 그룹 범위에 맞춰 i·m·s를 적용한다. 중복 및 비허용 플래그, 빈 수정자, 변경 뒤의 외부 범위 복원과 속성 조회를 확인했다.
- JDK 6u45로 `mvn -B -o -pl engine test` 818건을 실행했다. 줄 시작 검색, 점과 줄 끝 문자, 지연 반복 역추적, 뒤쪽 탐색, Unicode 클래스·단어 경계와 이름 역참조가 범위에 맞게 동작했다.
- 다음 작업은 P29-07-e RegExp.escape다.

### 2026-11-26 · P29-07-c 분기별 중복 캡처 이름

- ECMA-262 제17판 §22.2.1.4 기준으로 서로 다른 대안 사이의 이름만 공유한다. 기존 번호 캡처는 유지하고 이름 배열은 처음 선언한 순서로 생성한다.
- JDK 6u45에서 `mvn -B -o -pl engine test` 815건 통과. 중첩·반복 대안, 불참 캡처, 뒤쪽 탐색의 바깥 참조, 숫자 인덱스와 이름 인덱스의 배열 동일성, 문자열·함수 치환을 확인했다.
- 다음 작업은 P29-07-d 인라인 정규식 수정자다.

### 2026-11-26 · P29-07-b3 Unicode Sets 문자열 대안

- 코드 포인트 하나인 대안은 기존 문자 구간에 합치고, 길이가 0 또는 2 이상인 대안은 코드 포인트 열로 보관한다. 긴 대안부터 검색하고 짧은 대안과 빈 대안은 역추적에서 사용한다.
- 문자열 집합의 교집합·차집합·여집합 문법, 후방 탐색, 단독 서로게이트 열과 보충 문자 구분, 이모지 전용 속성의 거부를 JDK 6u45로 검증했다. `mvn -B -o -pl engine test` 812건이 통과했다.
- 다음 작업은 P29-07-c 중복 이름 캡처 그룹이다.

### 2026-11-26 · P29-07-b2 Unicode Sets 문자 집합

- 정렬된 구간에 교집합과 차집합을 적용한다. 보충 평면과 단독 서로게이트, 중첩 여집합, 예약 구두점, 잘못된 연산자 연결을 검증했다.
- 대소문자 폴딩으로 `\P{Lowercase_Letter}`와 `\W`의 여집합을 검증했다. ECMA-262 제17판 §22.2.2.9의 일반 범주 축약 분기에는 폴딩 단계가 빠져 있다. 웹 조회 도구로 같은 문구를 TC39 편집본에서 재확인했다(https://tc39.es/ecma262/multipage/text-processing.html, 2026-11-25 Last-Modified, 2026-11-26 조회, JRE 25). Node에 포함된 V8 14.6.202.34 대조에서는 `\p{Lu}`와 `\p{gc=Lu}`에 동일한 폴딩이 적용되므로 구현도 그 결과를 사용한다.
- JDK 6u45로 `mvn -B -o -pl engine test` 809건을 확인했다. 다음 작업은 문자열 집합 P29-07-b3이다.

### 2026-11-26 · P29-07-b1 Unicode Sets 플래그와 검색

- ECMA-262 제17판 §22.2.6에 맞춰 프로토콜 메서드가 수신 객체의 flags를 사용하고, g 없이 직접 호출한 `RegExp.prototype[Symbol.matchAll]`이 일치 하나를 반환하게 했다.
- JDK 6u45로 `mvn -B -o -pl engine test` 806건을 검증했다. 대체 Symbol.species, sticky와 d 인덱스, 빈 일치의 서로게이트 이동, 종료 후 이터레이터와 직접 호출을 확인했다.
- 다음 작업은 P29-07-b2의 코드 포인트 집합이다.

### 2026-11-26 · P29-07-a 짝 없는 서로게이트 치환

문자열 양쪽 끝과 연속한 짝 없는 단위, 완전한 상하위 쌍, 일반 수신자와 Symbol의 문자열 변환 오류, 기술자를 검증했다. Web IDL USVString을 같은 스캔으로 연결한 뒤 브라우저 인코딩·웹 타입 시험을 재실행했다.

### 2026-11-26 · P29-06-e4 여러 원본을 잇는 Iterator

flatMap에서 직접 이터레이터와 iterable을 사용하고, 내부 순회 실패나 조기 종료로 내부·외부를 닫는 순서와 처음 발생한 예외를 확인했다. concat에서는 @@iterator getter를 먼저 읽고 입력이 필요할 때만 호출하며, 열지 않은 입력에 return을 호출하지 않는 것을 검증했다.

### 2026-11-26 · P29-06-e3 이터레이터 헬퍼 중단 상태

map의 결과와 filter의 입력 인덱스, take(0)의 원본 닫기, drop에서 건너뛴 value 접근자의 미실행을 확인했다. Infinity·음의 소수·NaN 한계, 시작 전 return과 재진입 오류 이후 완료 상태를 검증했다.

### 2026-11-26 · P29-06-e2 조건 단락과 누산

초기값이 생략된 reduce와 undefined가 전달된 reduce, 콜백 인수와 this, 조건 단락 뒤 제너레이터의 finally를 확인했다. 콜백 유효성 검사, next getter, next 결과의 value getter, 정상 닫기와 콜백 오류의 순서를 검증했다.

### 2026-11-26 · P29-06-e1 기존 프로토타입 위의 Iterator

생성자 직접 호출 및 직접 생성 거부, 서브클래싱, 배열·제너레이터 이터레이터의 동일성, 다른 realm 이터레이터의 래핑을 검증했다. 래퍼가 next를 처음에만 읽고 return을 호출할 때 확인하는 점과 프로토타입 접근자의 수신자별 쓰기도 대조했다.

### 2026-11-26 · P29-06-d 키가 없을 때 계산·삽입

삽입 콜백이 받은 양의 0과 undefined this, 콜백 중 재삽입 후 기존 순서 보존, 콜백 예외 뒤 부수 효과와 잘못된 약한 키의 검사 순서를 확인했다.

### 2026-11-26 · P29-06-c2 Set 조건 검사와 조기 닫기

상대 크기만으로 끝낼 때도 size·has·keys는 확인하는 것을 검증했다. 조기 종료에서 return의 수신 객체, 인수 수, 오류 및 원시 결과 거부를 확인했다.

### 2026-11-26 · P29-06-c1 Set 결과를 만드는 네 연산

Map과 임의 set-like 객체를 인수로 사용했다. size의 변환 및 has·keys와 next의 조회 순서, 살아 있는 집합에서 삭제·재삽입, 차집합의 복사 시점, 대칭차집합의 중복 키를 확인했다.

### 2026-11-26 · P29-06-b GroupBy 공통 순회

문자열·심볼·숫자 키와 `__proto__`, NaN·음의 0·객체 동일성, 최초 등장 순서를 확인했다. next의 getter를 한 번만 평가하고, 콜백과 키 변환의 원래 예외를 유지하며 순회를 닫는 것을 검증했다.

### 2026-11-26 · P29-06-a 약한 심볼 키와 정리

동일한 설명을 가진 다른 심볼, 등록 심볼, 엔진 공용 심볼, 정리 등록과 해제 토큰을 검사했다. 덜 접근하는 WeakMap 값이 자기 키를 참조해도 키의 약한 참조가 해제됐으며, 공용 심볼 키가 버려진 맵을 참조 경로로 유지하지 않는 것을 JRE 6 GC로 확인했다.

### 2026-11-26 · P29-05-e3-b Canvas와 Web Audio의 저장소 검증

Canvas의 공유·가변 입력과 길이 0, Web Audio에서 공유·가변 데이터의 복사·분석·디코딩 거부를 확인했다. 기존 오디오 디코딩 및 Canvas 픽셀 시험도 JDK 6에서 재실행했다.

`tools/webfetch/run.bat`로 JRE 25에서 2026-11-26에 조회한 [HTML Living Standard의 ImageData](https://html.spec.whatwg.org/multipage/imagebitmap-and-animations.html#imagedata) 2026-11-25 수정본과 [Web Audio API 편집자 초안](https://webaudio.github.io/web-audio-api/) 2026-11-17 수정본의 IDL을 사용했다.

### 2026-11-26 · P29-05-e3-a Encoding과 웹 바디의 공유 입력

공유 뷰의 대상 바이트에 UTF-8을 기록하고 TextDecoder 옵션 getter가 바꾼 바이트를 읽는 사례를 확인했다. Web IDL 합집합의 공유 버퍼 객체와 형식화 뷰 분기는 일반 웹 요청·Blob·Crypto 시험으로 확인했다.

`tools/webfetch/run.bat`로 JRE 25에서 2026-11-26에 확인한 기준은 [Encoding Living Standard](https://encoding.spec.whatwg.org/) 2026-11-20, [Web IDL Living Standard](https://webidl.spec.whatwg.org/) 2026-11-14, [Fetch Living Standard](https://fetch.spec.whatwg.org/) 2026-11-20, [File API 편집자 초안](https://w3c.github.io/FileAPI/) 2026-11-22, [Web Cryptography 편집자 초안](https://w3c.github.io/webcrypto/) 2026-10-22 수정본이다.

### 2026-11-26 · P29-05-e2 브라우저에서 공유 버퍼 왕복

로컬 HTTP 페이지와 Worker가 공유 바이트를 갱신하고 양쪽에서 Atomics 대기를 깨웠다. 포트와 브로드캐스트, AudioWorklet 옵션, 같은 오리진 프레임이 같은 저장소를 사용하고, 다른 포트의 프레임은 데이터를 받는 대신 messageerror를 받는 것을 확인했다. Worker 종료는 공유 블록을 유지하는 페이지가 있을 때도 해당 Worker의 대기를 지웠다.

### 2026-11-26 · P29-05-e1 공유 바이트를 유지하는 구조화 복제

같은 클러스터·오리진의 다른 realm으로 순환 객체와 공유 버퍼를 보내 별도 래퍼 아래에서 성장과 바이트 갱신이 보이는 것을 확인했다. 다른 포트나 클러스터, 별도의 불투명 realm, Java/저장용 복제 및 잘못된 전달 목록에서의 거부도 검증했다.

### 2026-11-26 · P29-05-d2 문서·Worker·AudioWorklet 작업 큐

로컬 HTTP 문서와 Worker에서 차단 규칙 및 유휴 이벤트 루프의 시간 초과 전달을 확인했다. 오프라인 AudioWorklet에서도 렌더링을 시작하지 않고 비동기 시간 초과 결과가 전달됐다.

### 2026-11-26 · P29-05-d1 바이트 위치별 Atomics 대기열

동기 에이전트가 정지하기 직전 받은 통지를 놓치지 않고, Int32Array와 BigInt64Array가 같은 바이트 위치에 등록한 대기자가 FIFO로 선택되는 것을 확인했다. Promise 해결 작업은 대기 에이전트가 실행하고, 무한 대기라도 실행 시간 한도 또는 취소 시 기록을 제거한다.

### 2026-11-26 · P29-05-c 원자적 읽기-수정-쓰기

ECMA-262 제17판 §25.4에 따라 동일한 연산을 일반 버퍼와 공유 버퍼에서 비교했다. 두 realm에서 Uint32와 BigUint64 카운터를 함께 늘리면서 같은 워드의 별도 Uint16 필드를 갱신했다. 인덱스와 피연산자 변환 중 버퍼 성장·축소·분리를 검증했다.

### 2026-11-26 · P29-05-b2 공유 버퍼 생성자와 병행 grow

ECMA-262 제17판 §25.2에 맞춰 고정 길이와 성장 가능 길이의 속성, 인수 변환 순서, 일반 ArrayBuffer와의 구분, slice의 저장소 검사를 확인했다. 한 공유 블록을 사용하는 두 realm에서 8192바이트와 16384바이트로 경합하며 키웠을 때 최종 길이와 기존·신규 바이트를 검증했다.

### 2026-11-26 · P29-05-b1 공유 저장소 위에서 뷰 읽기와 쓰기

같은 공유 저장소의 서로 다른 래퍼로 겹치는 범위를 복사하고, 요소 크기가 다른 뷰 사이에서도 원본 바이트가 보존되는 것을 확인했다. DataView는 엔디언에 따라 비정렬 BigInt를 읽고 길이 추적 뷰는 성장한 저장소를 사용한다. Java의 `getData()`는 공유 버퍼의 바이트 사본을 반환한다.

### 2026-11-26 · P29-05-a 원자적 공유 바이트 저장소

세 스레드가 하나의 워드 안에서 두 필드를 원자적으로 증가시키는 동안 버퍼를 확장했다. 두 카운터와 인접한 바이트를 확인했고, 페이지 두 개에 걸친 비정렬 읽기·쓰기에서 두 엔디언의 결과를 대조했다.

### 2026-11-26 · P29-04-f2 Base64 변환과 배열 단계 검증

RFC 4648 예시, base64url, 공백 건너뛰기, 정규 패딩과 사용하지 않는 비트, 용량이 부족한 묶음의 처리, 오류 뒤 앞부분의 바이트를 검증했다. 옵션 getter에서 크기를 바꾸거나 분리하는 경우 경계를 다시 읽는 것도 확인했다.

### 2026-11-26 · P29-04-f1 16진 문자열 변환

대소문자 입력, 소문자 출력, 원시 문자열 요구, 홀수 길이, 유효 접두부 뒤 오류, 남은 용량과 가변 버퍼의 경계 복구를 검증했다.

### 2026-11-26 · P29-04-e4 ArrayBuffer resize와 transfer

스크립트에서 최대 길이를 넘는 전송 실패, 잘린 바이트의 0 채움, 기본 길이, 가변성 유지와 고정 길이 전송, 길이 변환 중의 분리 및 slice 도중 축소를 검증했다. 새 버퍼는 내장 프로토타입을 쓰며 저장소를 준비한 뒤 원본을 분리한다.

### 2026-11-26 · P29-04-e3 DataView 가변 경계

고정 및 추적 뷰, 양 엔디언, 경계 이탈 및 재확대 뒤 복구, 값 변환과 변형한 newTarget 프로토타입 접근 중 버퍼 축소, 분리된 뷰의 byteOffset·byteLength 오류를 검증했다.

### 2026-11-26 · P29-04-e2 TypedArray 가변 경계

홀수 바이트의 추적 뷰, 고정 뷰의 범위 이탈과 복원, subarray에서 길이 추적 유지, 이터레이터 오류, at·with·set·fill·findLastIndex 도중의 크기 변경을 시험했다. 형식화 배열 복사 생성자에서 원본 버퍼의 species 조회 여부도 ECMA-262 제17판 §23.2.5.1.2와 대조했다.

### 2026-11-26 · P29-04-e1 ArrayBuffer 최대 길이와 바이트 저장소

길이와 옵션의 관찰 가능한 변환 순서, 최대 길이 초과, 고정·가변 버퍼 접근자, 축소 후 재확대 시 0 채움과 분리 뒤의 상태를 검증했다. JavaScript 재할당은 두 뷰의 경계를 연결한 뒤 P29-04-e4에서 공개한다.

### 2026-11-26 · P29-04-d 반정밀도 이진 데이터

16비트 패턴 65,536개를 검사했다. 유한 값, 무한대와 quiet NaN은 왕복하며 signaling NaN은 NaN으로 읽힌다. JRE의 signaling NaN 형변환 제약을 고려했다. 비정규수·경계 반올림, 부호 있는 0, DataView 양 엔디언 및 NaN 페이로드를 함께 대조했다.

### 2026-11-26 · P29-04-c2 비동기 배열 생성

동기 이터레이터와 유사 배열의 값 대기, 실제 비동기 이터레이터의 원래 value 전달, 비동기 매퍼 순서와 사용자 생성자를 확인했다. 매핑·쓰기 실패는 return을 기다린 뒤 원래 오류를 전달하며 next 호출 실패는 다시 닫지 않는 경계도 검증했다.

### 2026-11-26 · P29-04-c1 Array.fromAsync 기반 연산

공개 Promise 메서드가 바뀌어도 await가 정상적으로 이행하는지 검증했다. 동기 이터레이터에서 next getter를 한 번만 호출하고 done 다음에 value를 읽으며, 거부된 yield 뒤 return이 던져도 원래 거부 이유가 전달되는 것을 확인했다. 직접 클래스 디렉터리 실행에서 ArrayBuiltins.class가 빠진 산출물 문제를 확인하고 두 Maven JAR로 재검증했다.

### 2026-11-26 · P29-04-b 형식화 배열 탐색과 복사

Number와 BigInt 배열의 결과, 정렬의 부호 있는 0과 NaN, 파생 배열의 프로토타입, 비교 콜백의 원본 변형과 고정 버퍼 분리 시 동작을 검증했다.

### 2026-11-26 · P29-04-a 배열 탐색과 복사

JDK 6의 엔진 시험에서 역방향 콜백 인수와 빈 칸 처리, Proxy 인덱스 읽기 순서, 건너뛸 인덱스, 오류 발생 전후 접근, 메서드 기술자를 확인했다. 로컬 ES2026 본문 §23.1.3.41의 항목에 따라 배열의 `with` 메서드는 `@@unscopables` 목록에 추가하지 않았다.

### 2026-11-26 · P29-03-e3 AudioWorklet 모듈과 전체 구문 단계 검증

JSON에서 읽은 값을 실물 HTTP 연결로 가져온 프로세서의 파라미터로 확인했다. 동일 URL을 JavaScript 진입점으로 열면 MIME 검사를 다시 적용했고, 쿠키 생략과 동적 import의 TypeError도 확인했다. 호스트 정책의 근거는 WHATWG HTML Living Standard의 [HostLoadImportedModule](https://html.spec.whatwg.org/multipage/webappapis.html#hostloadimportedmodule)이며 조회 기록은 P29-03-e1과 같다. 정확한 실시간 타이밍 실패와 재검증 환경은 현재 상태에 기록했다.

### 2026-11-26 · P29-03-e2 Worker 모듈 로더

일반 Worker의 동적 JSON, 전용·공유 모듈 Worker의 정적 JSON, top-level await, 모듈 Worker의 importScripts 거부, MIME, CORS 및 리디렉션을 검증했다. 다른 오리진으로 향한 Worker 진입 리디렉션에는 실제 요청을 보내지 않았다. 참고: WHATWG HTML Living Standard의 [Web workers](https://html.spec.whatwg.org/multipage/workers.html)(webfetch, JRE 25, 2026-11-26 조회, 리비전 ETag `6b06c784-4a8bc`, Last-Modified 2026-11-25 11:33:24 UTC).

### 2026-11-26 · P29-03-e1 문서 모듈 HTTP 검증

정적·동적 요청의 동일 객체, `+json` 및 `text/json` MIME, 잘못된 모듈 타입 거부, UTF-8 BOM과 응답의 인코딩 선언 처리, CORS 및 리디렉션별 쿠키를 실제 로컬 HTTP 요청으로 확인했다. 모듈 타입과 원본·최종 URL 규칙은 WHATWG HTML Living Standard의 [fetch a single module script](https://html.spec.whatwg.org/multipage/webappapis.html#fetch-a-single-module-script)를 참고했다(webfetch, JRE 25, 2026-11-26 조회, 리비전 ETag `6b06c784-c4bd4`, Last-Modified 2026-11-25 11:33:24 UTC).

### 2026-11-26 · P29-03-d JSON 합성 모듈과 캐시

정적·동적 가져오기와 재내보내기에서 하나의 JSON 객체를 공유하고, 같은 키의 JavaScript와 JSON을 각각 한 번 가져왔다. JSON 문법 오류의 재전달, 스칼라 값, 읽기 전용 import, 기본 내보내기 외 이름 미노출 및 누락된 의존성이 생긴 뒤 순환 그래프의 재시도를 시험했다. 미디어 타입 검사는 다음 작업에서 브라우저 호스트가 맡는다.

### 2026-11-26 · P29-03-c 동적 모듈 요청 옵션

두 인수 평가, 지정자 문자열 변환, 속성 객체와 Proxy의 자체 속성 접근 순서를 검증했다. 인수 평가 예외와 Promise 거부의 경계, 지원하지 않는 속성의 거부, 빈 속성 객체에서 기존 모듈을 한 번만 가져오는 경우를 포함했다.

### 2026-11-26 · P29-03-b 정적 모듈 요청 속성

문자열과 식별자 키, 이스케이프를 풀면 중복되는 키, 줄바꿈, 빈 속성 절, 재내보내기 및 속성 순서를 파서 시험에 넣었다. 모듈 그래프는 실제 속성으로 요청을 연결하며 지원하지 않는 속성을 받은 로더가 지정자만으로 가져오는 것을 막았다.

### 2026-11-26 · P29-03-a 해시뱅

해시뱅이 비어 있거나 CRLF로 끝나는 경우와 일반 Script·Module·eval에서의 구문을 검증했다. 앞에 공백이나 BOM이 붙은 경우와 Function 생성자에서의 거부도 확인했다.

### 2026-11-26 · P29-02-h2b 프레임 창 참조와 메시지

JRE 6u45의 실제 HTTP 프레임 이동에서 same-origin·cross-origin, `globalThis`, 메시지 출처와 프레임 제거 후 `closed`를 검증했다.

### 2026-11-26 · P29-02-g2 후속 JAR 분리 시험

`mvn -B -o verify`의 JDK 6u45 전체 실행 결과는 엔진 715건 통과, 브라우저 3,686건 통과, 실패 6건, 선택 벡터 12건 건너뜀이었다. 여섯 실패 중 하나는 새 유니코드 라이선스를 브라우저 항목으로 판단한 JAR 시험이었다. 엔진 소유 항목으로 분류하고 라이선스 포함 여부를 직접 검증했다. JRE 6u45 `BrowserJarsTest` 3건이 통과했다.

나머지 다섯 실패는 `WebAudioComponentTest` 2건, `WebAudioOutputComponentTest` 1건, `OutputRenderDriverTest` 1건과 `WorkerLifecycleTest` 1건이다. 개별 시험과 후속 전체 회귀 결과를 별도로 대조한다. 다음 구현 작업은 P29-02-h2b이다.

### 2026-11-26 · P29-02-h2a 실행 realm

문서 이동 뒤 WindowProxy에서 접근 오리진을 판단할 수 있도록 엔진에서 현재 실행 realm을 추적한다. JRE 6u45에서 다른 realm의 함수와 예외를 지나도 호출자의 realm이 복원됨을 확인했다.

### 2026-11-26 · P29-02-h1 호스트 전역 this

ECMA-262의 전역 객체와 전역 this 값 구분을 호스트 생성 경로에 연결했다. 실제 브라우저의 창 프록시는 P29-02-h2에서 연결한다.

### 2026-11-26 · P29-02-g2 대소문자 매핑과 그룹 이름

유니코드 단순 접기·레거시 대문자 규칙과 문자열 전체 매핑을 생성 데이터에 연결했다. 새 코드 포인트를 사용한 정규식 그룹 이름의 이스케이프도 검증했다.

### 2026-11-26 · P29-02-g1 Unicode 18.0.0

식별자와 공백, 정규식 속성의 기준을 하나의 Unicode 18.0.0 표로 옮겼다. JDK 6u45 엔진 회귀와 재생성 결과, 출처는 현재 상태 및 [ES2026 진행 문서](progress/es2026.md)에 기록했다.

### 2026-11-26 · P29-02-f globalThis 기술자

JDK 6u45에서 독립 실행과 브라우저 호스트 네 경로를 확인했다. 현재 문서 내 동일성과 문맥 이동 후 지속되는 동일성을 별도로 추적한다.

### 2026-11-26 · P29-02-e 배열 정렬의 비교와 쓰기·삭제

ECMA-262 제17판 §23.1.3.30의 순서에 따라 기본 비교와 정렬 후 삭제를 수정했다. 비교 예외와 삭제 예외의 경계를 검증하고 ESX-SEMANTICS-2019를 검증 완료로 바꿨다.

### 2026-11-26 · P29-02-d for-in 속성 열거

ECMA-262 제17판 §14.7.5.9에 따라 for-in의 열거를 자체 키와 속성 기술자 기반으로 통합했다. 상세 검증은 현재 상태에 기록했다.

### 2026-11-26 · P29-02-c 함수 원문과 네이티브 표현

ECMA-262 제17판 §20.2.3.5에 따라 함수, 화살표, async, 제너레이터, 클래스, 메서드, 접근자, 동적 생성자와 네이티브 표현을 JDK 6u45에서 검증했다.

### 2026-11-26 · P29-02-b JSON 상위 집합 문자열과 서로게이트

ECMA-262 제17판 §12.9.4와 §25.5.2.3을 기준으로 문자열 렉서와 JSON 직렬화를 수정했다. JDK 6u45 엔진 회귀 전체가 통과했다.

### 2026-11-26 · P29-02-a 태그 템플릿

같은 파싱 노드를 두 realm에서 번갈아 평가할 때 기존 캐시가 덮어써지는 실패를 회귀 시험으로 재현했다. 평가기별 캐시로 이동한 후 두 realm 모두 객체 동일성을 유지했다. 자세한 검증 결과는 현재 상태에 기록했다.

### 2026-11-24 · P23 Maven Central 배포 오류 확인

- 비활성 상태의 `release` 프로필에서는 `maven-deploy-plugin:3.1.2:deploy`가 실행되고 일반 Maven 저장소 주소를 요구한다. 원본 복사본의 `mvn -N -Dmaven.install.skip=true deploy`에서 사용자가 보고한 오류를 재현했다.
- `release` 프로필에 Central 0.12.0과 `central.skipUpload` 옵션을 지정했다. 실제 게시 명령은 `mvn -Prelease clean deploy`이며 Central의 게시 완료 상태까지 기다린다. 참고한 Sonatype Maven 문서는 2026-11-06 수정본을 2026-11-24에 `tools/webfetch`로 조회했다. [Sonatype Maven 배포 문서](https://central.sonatype.org/publish/publish-portal-maven/)
- 임시 복사본에서 Maven 3.8.8과 JDK 8u202로 `mvn -Prelease -Dcentral.skipUpload=true -Dtest.filter=Jar deploy`를 실행했다. 검증에는 임시 GPG 키, 토큰 없는 Maven 설정과 로컬 테스트 URL을 사용했다. 엔진 2건과 브라우저 5건이 통과했고 업로드 없이 `target/central-publishing/central-bundle.zip`이 생성됐다.
- 번들 안의 부모 POM, 엔진, 브라우저의 POM·바이너리·소스·Javadoc과 엔진 시험 JAR를 확인했다. 서명 10개를 `gpg --verify`로 검사했고 필수 체크섬이 있으며 예제 산출물과 로컬 Maven 메타데이터가 제외됐다. 일반 `mvn -o -Dtest.filter=Jar test`도 7건이 통과했다.

### 2026-11-24 · P23 Maven 전환과 JDK 6 검증

- 사용자 요청으로 P23을 진행했다. Maven 표준 경로로 2,978개 파일을 옮기고 부모 POM에서 `engine`, `browser`, `examples` 모듈을 연결했다. 기존 sh/bat는 Maven 래퍼로 갱신했고 독립 도구와 예제 실행은 기존 JDK 6 경로 탐색기를 사용한다. [빌드, 좌표 및 경로 대응표](progress/maven.md)
- `mvn -o -pl engine,browser,examples clean` 다음 `mvn -o verify`가 성공했다. JDK 6u45 엔진 648건 통과, 브라우저 3,686건 통과, 총 4,334건 통과와 12건 건너뜀이다. 양쪽 실행기는 실패 묶음의 종료 코드 1 확인도 통과했다. `test.bat --filter Jar -o -ntp`에서 엔진 2건과 브라우저 5건이 통과했다.
- 전환 전 JDK 6u45 `test.bat`로 4,333건 통과, 1건 실패, 12건 건너뜀을 재현했다. Maven에서도 같은 4,346건을 실행했다. 결과가 달라진 한 건은 느린 AudioWorklet 시험이다. 이 환경에서 100ms 시간 한도보다 200만 단계 한도에 먼저 도달하므로, `processorerror`가 도달한 한도를 보고하고 컨텍스트가 계속 동작하는지 확인하도록 수정했다. 모듈로 나뉜 클래스패스에서도 정적 상태, 스레드 생성, 브라우저 JavaScript 연결 검사가 모두 실행된다.
- 전환 전 JDK 6u45 `build.sh`와 항목 이름과 MANIFEST 값을 비교했다. 합본 3,662개, 브라우저 2,999개, 엔진 670개 항목이 각각 일치한다. HRTF 자료와 `javax.script` 서비스 파일 내용이 일치하며 제품 클래스는 모두 major 50이다.
- JDK 6u45에서 정적 페이지와 독립 엔진 및 `javax.script` 예제 세 가지의 smoke 시험, `tools/sourcecheck` 자체 점검과 전체 검사(3,159개 파일, 위반 0건), `tools/uicheck/build.bat`가 통과했다. `JAVA6_HOME`의 누락 경로와 JDK 8을 지정하면 `validate`가 각각 실패함을 확인했다. 격리된 로컬 Maven 저장소에 설치한 뒤 소비 프로젝트가 브라우저 좌표로 엔진 JAR까지 해석했고, 두 JAR에서 JDK 6 정적 페이지 예제를 실행했다.
- `mvn -o -Prelease -Dgpg.skip=true -Dmaven.test.skip=true verify`로 릴리스용 소스와 Javadoc JAR 생성을 확인했다. 실제 서명과 외부 게시에는 릴리스 환경이 필요하다.

### 2026-11-24 · P23 Maven 설정 1단계 점검

- 변경 파일은 `docs/PROGRESS.md`이다. `ceef525`의 POM과 Eclipse 설정을 검토했다. POM은 `src`만 컴파일하는 단일 JAR 프로젝트이며, Eclipse의 `.classpath`에는 `engine/src`와 `engine/resources`가 등록되어 있다.
- `mvn -o -B -ntp validate`는 통과했다. `git archive`로 만든 깨끗한 복사본에서 `mvn -o -B -ntp test`와 `mvn -o -B -ntp package`는 각각 종료 코드 1이었다. 두 명령 모두 `compile`에서 `JsException`, `JsRealm` 등 `engine/src`에 있는 클래스를 찾지 못했다. `mvn -o -B -ntp -X compile`로 JDK 8u202의 컴파일러가 Java 6의 소스·대상 옵션을 받아 실행되는 것을 확인했다(`fork = false`).
- `mvn -o -B -ntp resources:testResources surefire:test`는 기본 `src/test/resources`를 건너뛰고 `No tests to run`을 출력했다. POM에 `tests/src`, `engine/tests`와 자체 `TestRunner`가 연결되어 있지 않다. 제품 리소스 단계도 기본 `src/main/resources`를 건너뛴다. HRTF 자료와 `javax.script` 제공자 등록 파일을 각각 브라우저와 엔진 모듈의 리소스로 연결해야 한다.
- 같은 복사본에서 JDK 6u45의 `build.bat`로 JAR 3개를 만들고 `test.bat --filter Jar`로 엔진 2건과 브라우저 5건을 통과했다. 두 단계 모두 실행기의 실패 종료 코드 점검을 통과했다. 기존 합본 JAR의 HRTF 자료와 `javax.script` 서비스 등록 파일을 확인했고, `javap -verbose`로 기존 `SwingWebPanel`과 `JsRealm`의 class 파일 major 버전 50을 확인했다.
- 남은 사항은 Maven 모듈·리소스·시험 연결, JDK 6 toolchain 지정, `0.1.0` 및 기존 JAR·MANIFEST 계약 반영, 문서·스크립트 갱신과 전체 검증이다. 기본 `verify`에 GPG 서명이 연결되어 있고 Central 자동 게시가 설정되어 있다. 배포 설정을 별도 프로필로 분리하는 방안을 P23에서 검토한다. Maven JAR과 전체 회귀 검증은 컴파일이 해결된 뒤 진행한다.

### 2026-11-22 · P27 계획 추가 · Java 호스트와 페이지 스크립트 간 메시지(postMessage) (문서만, 커밋 `20261122-020`)
- **요청**: 사용자가 웹 브라우저 컴포넌트에 `message` 이벤트 지원을 추가해, 본래 팝업 창 사이의 통신용인 `window.postMessage`(MDN https://developer.mozilla.org/ko/docs/Web/API/Window/postMessage, 2026-04-15 수정본, 2026-11-22 조회)를 Java 코드와 페이지 스크립트 간 통신에 쓰고자 했다. **우선순위는 Maven 도입(P23)보다 높다.**
- **변경 문서**: `AGENTS.md`(개발 계획에 P27 단계와 P27-01~06 추가, "P23~P27 추가 목표의 공통 사항"에 진행 순서 P24 → P25 → P26 → P27 → P23 과 "P24~P27 의 선행 작업에 적힌 P23 은 적용하지 않는다"를 기록, P22-16 메모와 중간 실행 목표 표 갱신; 상단 세 단락은 고치지 않음), `docs/API_CONTRACT.md`(2절 표에 계획 행, 5.22절 계약 초안, 10절 C-MESSAGE 계획 행), `docs/FEATURE_MATRIX.md`(API-30 `미구현`, 13절 개수표 제외 메모), 이 문서.
- **기본안 요약**(확정은 P27-01): Java 호스트를 페이지를 연 다른 창처럼 다룬다. Java → 페이지는 `SwingWebPanel.postMessage(Object[, String targetOrigin])` 가 최상위 문서의 `window` 에 `message` 이벤트(`origin` = `SwingWebPanel.HOST_ORIGIN`, 기본안 `"swingwebpanel://host"`, `source` = 호스트 창)를 작업으로 보낸다. 페이지 → Java 는 호스트 창(최상위 문서의 `window.opener` 이자 호스트 메시지의 `event.source`, 다른 오리진 창과 같은 제한된 면)의 `postMessage` 이며 `WebMessageListener`(EDT)가 `WebMessageEvent`(`getData/getOrigin/getDocumentUrl/getSourceKind/reply`)로 받는다. 값은 양방향 복사 변환(Java 객체 비노출, 순환·크기 초과 거부), 대상 오리진 검사, 대기 상한 1000, 이동/clean/dispose 수명 규칙. 제외한 방식(자기 window 메시지 엿듣기, 비표준 전역 객체)과 이유는 P27-01 에 적었다.
- **검증**: 문서만 바꿨으므로 빌드/시험은 실행하지 않았다. 코드는 아직 없다.
- **다음 작업**: P27-01(계약 확정, HTML Standard "Web messaging" 판본을 `tools/webfetch` 로 고정) → P27-02~06. 그 뒤 P23(Maven; `mvn` 설치 필요).

### 2026-11-22 · P25 D1 AudioWorklet 병합과 P25-08 최종 검증 (WEBAUDIO-D1 작업자, 커밋 `20261122-360`~`369`; 조정자 `-014`~`-016`)
- **D1 구현**: 엔진 `media.webaudio.{AudioWorkletNode, WorkletProcessorException}`, 바인딩 `js.host.webaudio.WorkletApi`와 하위 패키지 `js.host.webaudio.worklet`(`WorkletScope`, `WorkletGlobals`, `ProcessorRunner`, `ModuleGraphFetcher` 등), 새 공개 클래스 `js.worker.ChannelPorts`. worklet realm 은 컨텍스트마다 공정 잠금으로 직렬화하고 `process()` 는 렌더링 스레드가 부른다(실시간은 `tryLock` 2 ms 로 못 쥐면 그 quantum 무음 + 콘솔 경고, 오프라인은 기다리며 결정적, 한 호출 200만 단계 한도, 실패는 `processorerror` + 영구 무음). `inputs`/`outputs`/`parameters` 는 얼린 배열을 재사용. 상세 `docs/progress/webaudio-d1.md`. **`addModule` 실패 의미는 Chromium 156 에서 직접 확인해 맞췄다**: 구문 오류는 그 오류로 reject, 평가 중 예외(와 모듈 안의 `registerProcessor` 오류)는 resolve 하고 콘솔 보고, 404·스킴·오리진·MIME 실패만 `AbortError`.
- **P25-08(최종 검증)**: AGENTS 체크. 정리 문서 `docs/progress/webaudio-verify.md`(검증의 층, 노드별 시험, 알려진 한계, 재현 명령). **새로 한 독립 검증**: 이 PC 의 실제 Chromium 156(내장 브라우저)으로 67개 시나리오를 `OfflineAudioContext` 로 렌더링한 참조(`tests/resources/webaudio/chrome/ref`)와 `ChromeReferenceTest` 가 표본 단위로 비교한다. 약 60개가 float 정밀도로 일치하고 채널 믹스·IIR·계단 자동화·컨볼버 비정규화는 비트 단위로 같으며 컴프레서도 1e-5 로 같다. 설명되는 차이 6가지: ① 웨이브셰이퍼 과표본화 지연(Chromium 임펄스 정점이 2배 128, 4배 192 프레임, 이 엔진 63/74.5; 정렬하면 파형 2e-5 이내), ② 나이퀴스트 가까이 발진기 기본파(Chromium 이 약 3% 로 줄임), ③ 순환 안의 지연(이 엔진은 규격대로 128 프레임 하한, Chromium 은 되먹임 경로에 한 quantum 추가), ④ 버퍼 원천 `offset` 의 소수 프레임(Chromium 버림, 이 엔진 보간), ⑤ 프레임 사이 시작 시각(Chromium 올림, 이 엔진 정확한 시각), ⑥ 컨볼버 정규화 상수(규격 본문 0.00125 대 Chromium 10^(-58/20)). 엔진 결함은 발견되지 않았다. A1 이 "측정하지 않았다"고 적은 ②를 실제로 측정했다. 비교하지 않은 것: HRTF 패너, AnalyserNode.
- **검증(JDK 6u45)**: 조정자 전체 회귀(D1 + 시험 안정화 뒤): **4331 통과/1 실패/14 건너뜀** — 실패 1건 `js.host.web.XhrTest.testTimeout` 은 P25 와 무관한 기존 시험(제품이 제한 시간의 시작을 실제 시계로 재서 남은 시간을 수동 시계에 예약하는데 시험이 100 ms 단위라 느린 환경에서 실제 경과 시간이 숫자를 넘으면 실패; B2 이전 스냅샷도 단독 실행 5/6 실패)이라 제한 시간을 1초대로 고쳐 8회 연속 통과(`-016`)한 뒤 병합. 직전 전체 회귀(4330/2/14)의 실패 2건(`FrameLifecycleTest`, `AudioWorkletRealtimeTest.testTheCostOfSeveralProcessors`)도 부하에 민감한 시험이라 각각 멈춤 확인 창을 넓히고(`-015`) 렌더링을 2초 분량으로 줄였다(`-369`).
- **이 PC 의 부하와 시험 안정성(알아 둘 것)**: 이 PC 는 4코어에 VS Code, 다른 앱, 내장 브라우저 등이 같이 도는 환경이라 시간에 의존하는 시험이 전체 회귀에서만 가끔 실패했다. 이번 날 고친 시험: `CanvasTextStyleTest.testKerning`(JRE 6 글꼴 엔진 결함 회피), `BrowserJarsTest`(PermGen), `TextTrackIntegrationTest`(재생 위치 수동 모드), `AudioWorklet` 비용 시험, `FrameLifecycleTest`, `XhrTest`. 앞으로도 전체 회귀에서만 간헐 실패하는 시험은 단독 재실행 3~6회로 확인하고 시간 의존 구조면 고친다.
- **확인하지 못한 것**: 실제 소리 장치 출력과 청취(P25-07, P22-10), `crossorigin` 교차 오리진 미디어의 CORS, JRE 6 외의 JRE. 극단적 부하에서 내장 노드만의 오프라인 렌더링도 4.8~16초 걸렸다(한가할 때 28~50 ms; D1 작업자 관찰, 원인 미규명).

### 2026-11-22 · P25 C2b 장치 출력·ScriptProcessorNode·`<audio>` 연결·수명 (WEBAUDIO-C2b 작업자, 커밋 `20261122-330`~`335`)
- **구현**: (1) `ContextApi.createRealtime` 가 `OutputRenderDriver` 를 쓰고 `latencyHint`/`sampleRate`/`sinkId` 옵션, `setSinkId`(기본 장치/`{type:'none'}`, 실행 중이면 `OutputRenderDriver.restart()` 로 곧바로 적용하고 `sinkchange` 는 적용 뒤), `getOutputTimestamp`, `outputLatency` 연결. 출력을 열 수 없으면 소리 없이 실제 속도로 돌고 스크립트 예외 없음. (2) 새 protected 메서드 **`SwingWebPanel.createWebAudioOutputFactory()`**(기본 Java Sound, null 이면 무음; `<audio>` 용 `createAudioOutputFactory()` 와 독립 — 출력의 성격이 다름: float·블록 쓰기 대 16비트·비블록 쓰기; `docs/API_CONTRACT.md` 5.21). (3) `createScriptProcessor`/`onaudioprocess`/`AudioProcessingEvent`(정확히 `2*bufferSize` 지연). (4) `createMediaElementSource`/`MediaElementAudioSourceNode` 생성자: `media.webaudio.MediaElementTap` 이 P18 재생기의 출력 자리에 그래프가 비우는 링 파이프를 꽂고(`MediaPlayer.reopenOutput()` 추가, 기존 16비트 재생 경로 불변) 요소의 시계가 그래프가 됨, 표본율 변환은 `Resampler`, 음량·음소거는 재생기가 곱함(Chromium `web_audio_source_provider_impl.cc` 와 같음), 교차 오리진은 무음, 같은 요소 두 번째 연결 `InvalidStateError`, `<video>` `NotSupportedError`, 컨텍스트를 닫으면 요소는 영구히 노드에 묶인 채 소리 없이 계속. (5) 수명: 이동/`clean()`/`dispose()`/스크립트 끄기 때 컨텍스트·렌더링 스레드·출력·재생기·탭 정리, 한도(6개)에 닿으면 suspended 이고 컨텍스트와 노드의 스크립트 객체가 모두 수거된 컨텍스트를 풀어 줌(running 은 규격처럼 닫을 때까지 붙잡음). 상세 `docs/progress/webaudio-c2b.md`.
- **검증(JDK 6u45)**: 작업자: 새 시험 39건(`MediaElementTapTest` 10, `OutputRenderDriverSwitchTest` 3, `WebAudioOutputScriptTest` 11, `MediaElementSourceScriptTest` 10, `WebAudioOutputComponentTest` 5), `js.host.webaudio` 90, `media.webaudio` 341, `js.host.` 548, 감사·수명 시험 통과, 손 변이 시험 8건(첫 구현의 버그를 시험이 잡음: `performReopen` 이 초를 프레임으로 착각해 0 으로 되감음). 기존 시험 3곳은 의도한 동작 변경(`outputLatency` 가 출력 큐 시간, `getOutputTimestamp.contextTime <= currentTime`, 두 노드가 이제 존재)에 맞춰 기대값을 바꿈. 조정자 전체 회귀 **4270 통과/0 실패/14 건너뜀**.
- **한계**: `crossorigin` 으로 가져온 교차 오리진 미디어는 CORS 요청 미구현이라 그래프에서 무음(P18 영역 파일 6개 안팎 수정 필요), 일시정지/`setSinkId` 로 실행 중 컨텍스트를 바꾸면 한 청크(3~46 ms)를 잃음, 표본율 변환 시 요소 위치가 약 1.5 ms 앞섬, 이미 재생 중인 요소를 연결할 때 `destination` 연결 전의 quantum 은 사라짐(브라우저도 같음), 닫지 않은 실행 중 컨텍스트는 한도를 쥠(브라우저와 같음).
- **확인하지 못한 것**: 실제 소리 장치 출력과 청취(가짜 장치로만), 실제 Swing 창, JRE 6 외의 JRE. `media-play.md` 미확인 표에 항목 추가. AGENTS: **P25-04 체크**, P25-07 은 청취 확인(사람) 뒤에 체크.

### 2026-11-22 · P25 C2a 실시간 출력 구동기와 ScriptProcessorNode 엔진 (WEBAUDIO-C2a 작업자, 커밋 `20261122-300`~`303`)
- **구현(`media.webaudio`)**: `output/{AudioOutput, OutputFactory, SystemOutputFactory, JavaSoundOutput, NullOutput}`, `OutputRenderDriver implements RealtimeAudioContext.Driver`, `ScriptProcessorNode`(+ `BaseAudioContext.createScriptProcessor`). 구동기는 렌더링 스레드 `swingwebpanel-audio-render-N` 이 컨텍스트가 도는 구간마다 출력을 열고 일시정지·닫기에서 해제(일시정지 중에는 장치를 붙잡지 않음), 장치를 못 열면 그 구간만 `NullOutput`(벽시계 속도, 다음 구간에 장치 재시도), `latencyHint` 별 청크/버퍼(44.1k: interactive 128/2304프레임 52ms, balanced 384/3840 87ms, playback 2048/18432 418ms), 끊김 횟수, `getOutputTimestamp()`. `JavaSoundOutput` 은 16비트 반올림·클립, 요청한 표본율/채널을 장치가 지원하지 않으면 대체 후 `Resampler` 변환(약 64프레임 지연). 상세 `docs/progress/webaudio-c2a.md`.
- **브리프와 달라진 점**: `ScriptProcessorNode` 지연이 `bufferSize` 가 아니라 `2*bufferSize`(Chromium 이중 버퍼링, 한 블록이면 다른 스레드의 리스너가 다음 quantum 전에 응답할 수 없음). 장치 없음 대체는 `ClockRenderDriver` 가 아니라 드라이버 안의 `NullOutput`. `channelCount` 변경 오류는 `InvalidStateError`(규격 본문은 `NotSupportedError`).
- **검증(JDK 6u45)**: 작업자: 새 시험 45건(`OutputRenderDriverTest` 15, `ScriptProcessorNodeTest` 14, `NullOutputTest` 6, `JavaSoundOutputTest` 10), 5회 반복과 4프로세스 동시 실행 통과, 실시간 float 이 같은 그래프의 오프라인 렌더링과 한 비트도 다르지 않음, 100개 컨텍스트 생성/닫기 뒤 스레드·열린 출력 0, 손 변이 시험 6건. 조정자 전체 회귀(C1 위로 rebase) **4231 통과/0 실패/14 건너뜀**. 렌더링 비용: 톱니파→저역 통과→패너 목소리 20개 7.6배속, 80개 1.9배속, 160개 1.0배속.
- **확인하지 못한 것**: 이 PC 는 이 세션에서 JDK 6/8/25 모두 Java Sound 믹서가 0개라(건너뛴 시험 2건의 이유와 같음) `JavaSoundOutput` 은 가짜 `SourceDataLine` 으로만 검증했고 **스피커로 소리가 나는지는 확인하지 못했다**(`media-play.md` "미확인" 표에 항목 추가, P22-10 은 사람 몫). 작업자가 `pkgtest.sh` 로 `media/webaudio` 만 돌렸을 때 디코딩 시험 6건이 실패하는 것은 선택 디코더(리플렉션 참조)가 컴파일되지 않는 도구 한계(소스 패키지에 `media` 전체를 주면 통과)이며 전체 회귀에서는 통과한다.
- AGENTS 에서 **P25-02 체크**(별도 오디오 스레드 충족). P25-04 는 `<audio>` 어댑터(C2b), P25-07 은 C2b + 청취 확인 뒤.

### 2026-11-22 · P25 C1 JavaScript 바인딩·OfflineAudioContext·decodeAudioData 병합 (WEBAUDIO-C1 작업자, 커밋 `20261122-170`~`175`)
- **구현**: `js.host.webaudio`(`WebAudioApi`, `Members`, `Idl`, `ContextApi`, `NodeApi`, `ValueApi`, `BufferApi`, `OfflineRender`, 값 래퍼, `OfflineAudioCompletionEvent`, `AudioProcessingEvent` 등): 전역 인터페이스 27개와 생성자·`createX` 팩터리·옵션 사전·`connect`/`disconnect` 전 형식·WebIDL 변환·오류 이름·`webkitAudioContext` 별칭. `OfflineAudioContext`(전용 스레드 `swingwebpanel-audio-offline-N`, `suspend(time)`/`resume`, `complete` 이벤트 순서). `decodeAudioData`(Promise/콜백, ArrayBuffer 분리, 문서 큐 전달, 취소, 잘림·손상 경고를 콘솔 `warn` 으로). 실시간 `AudioContext` 의 JS 쪽(상태, `statechange`, `resume`/`suspend`/`close`, `getOutputTimestamp`, `sinkId`)은 `media.webaudio.RealtimeAudioContext` + 교체 가능한 `Driver`(기본 `ClockRenderDriver`: 벽시계 속도로 렌더링하고 출력은 버림). 정리: `WindowGlobals.cancelRequests()` → `WebAudioApi.dispose()`. 기존 파일 변경은 `WindowGlobals.java` 3곳과 `AudioBufferSourceNode.acquireBuffer` 1개. 상세 `docs/progress/webaudio-c.md`.
- **중심 설계(`getChannelData`)**: 채널마다 기준 저장소 하나(건드리기 전 `float[]`, 건드린 뒤 `byte[]` 가 안정된 `Float32Array` 를 뒷받침), 노드는 `acquire()` 스냅샷으로 가져감(건드리지 않은 채널은 복사 없이 공유). 규격 1.4.3 과 달리 acquire 때 이전 배열을 분리하지 않음(Chromium 방식).
- **한도**: 실시간 컨텍스트 6개, 오프라인 16개와 합계 2^25 표본(134 MB).
- **검증(JDK 6u45)**: 작업자: JS 시험 64건(기존 55 + 후속 9), `media.webaudio` 286건, 감사 시험 3종, 소스 점검 0 위반, 손 변이 시험 5건. 조정자 전체 회귀(시험 안정화 `20261122-010` 뒤) **4186 통과/0 실패/14 건너뜀**. 후속 175(경고 전달, 6채널/24비트/float/32채널 JS 시험): 6채널·8채널은 채널 수대로, 24비트는 `정수/2^23` 과 비트 단위로 같고, 33채널과 프레임 0개는 `EncodingError`.
- **알려진 한계**: 경고 없이 더 짧게 resolve 되는 잘림(WAV, Ogg Vorbis/Opus, MP3, AAC; 디코더가 잘림을 표시하지 않음, B2 영역), 33채널 이상, 버린 컨텍스트도 렌더링 종료/페이지 종료까지 한도 몫 유지. 실제 Swing 창·소리 청취·다른 브라우저와의 비교는 하지 않음.
- **회귀 불안정의 원인 해소(같은 날)**: 전체 회귀에서만 실패하던 두 시험을 조사했다. `BrowserJarsTest`: 제품 JAR 을 별도 클래스 로더로 다시 읽을 때 JRE 6 의 PermGen 한도를 넘음(`OutOfMemoryError: PermGen space`) → 시험 JVM 에 `-XX:MaxPermSize=256m`(`test.sh`/`test.bat`/`scripts/pkgtest.sh`). `TextTrackIntegrationTest`: 가짜 출력이 재생을 즉시 끝내서 큐 처리가 스레드 경쟁에 달려 있던 시험 설계 문제(통과할 때도 30~67 ms, 앞서 "부하 때문"이라 적은 것은 부정확했다) → 가짜 출력을 수동 모드로 두고 시험이 재생 위치를 0.05초씩 정하도록 고침. 둘 다 고친 뒤 회귀가 통과했다.

### 2026-11-22 · P25 B2 넓은 디코딩 경로와 관대 손상 정책 병합 (WEBAUDIO-B 작업자, 커밋 `20261122-148`~`155`)
- **구현**: `media.audio` 에 `FloatPcmSource`, `WideAudioDecoder`(`openWide`), `BlockFloatSource`, `PcmFloatAdapter`, 형식별 `*FloatSource`, `pcm/{RawFloatSource,AdpcmFloatSource,PcmSources}`. P18 디코더 아홉 개(WAV, AIFF, AU, FLAC, MP3, AAC, Vorbis, Opus, WebM)가 **파일의 모든 채널(최대 32)을 표준 순서(FL FR FC LFE BL BR BC SL SR)로, float 정밀도로, 클리핑 없이** 낸다. 재생용 16비트 `PcmSource` 경로는 그대로이고 두 경로는 같은 디코딩 코어를 공유한다. `AudioBufferDecoder.decodeResult` → `DecodeResult`(`getBuffer`, `isTruncated`, `getWarning`, `getCause`), `DecodeWarningCallback`(`onSuccess` 직전 `onWarning`). 상세 `docs/progress/webaudio-b.md` 10절, 요약은 `docs/progress/media-matrix.md` 12절.
- **관대 손상 정책(조정자 결정, 규격 이탈)**: 첫 프레임 뒤의 손상/잘림은 디코딩한 만큼 성공으로 돌려준다(Web Audio 1.0 REC 는 `EncodingError` 만 말하고, 1.1 WD 의 비규범 주석과 실제 브라우저에 맞춤). 프레임이 없거나 헤더 손상·미지원·한도 초과·채널 32 초과는 `EncodingError`. 디코더가 만든 NaN/Infinity 는 0 으로 바꾸고 경고(작업자 결정, 규격에 없음). 표시 없이 짧게 디코딩되는 잘림(MP3, ADTS AAC, Ogg Vorbis/Opus, Ogg FLAC)이 있고 `truncated` 표시를 시험한 것은 FLAC 네이티브뿐.
- **검증(JDK 6u45)**: 작업자 `media` 전체 681 통과/0 실패/14 건너뜀(207초), `media.webaudio` 187, `media.audio.wide` 13, 감사 시험 3종, 소스 점검 0 위반. 16비트 일치(2채널 이하 시험 자료 전부, 손실 코덱 포함, 비트 단위), 다채널 자료 14개 vs ffmpeg 채널별 참조(정확한 형식 최대 차이 0, 손실 최대 0~1 LSB), 정수 정밀도(FLAC 4~32비트 포함 비트 단위), 손실 코덱 float 정밀도 rms 개선(MP3 20~42배, AAC 260~420배, Vorbis 137배, **Opus 1.03~1.08배**: 이 구현의 Opus 가 libopus 와 약 0.3 LSB 다르며 원인 미규명), 변이 시험 7건. 메모리: 230초 24비트 스테레오 WAV(입력 58 MB, 출력 77 MB)를 `-Xmx170m` 에서 디코딩, 140/150 MB 는 출력 버퍼 할당에서 OOM(한 번의 측정). 조정자 전체 회귀 결과는 아래 로그 갱신 줄.
- **조정자 회귀와 불안정한 시험 두 건**: rebase 한 스냅샷의 전체 회귀가 두 번 모두 100% 통과하지는 않았다: 1차 4113 통과/2 실패, 2차 4114 통과/1 실패. 실패는 `core.TextTrackIntegrationTest.testDefaultTrackIsFetchedAndItsCuesFire`(두 번 모두)와 `testing.selftest.BrowserJarsTest.testPageScriptsRunFromTheJars`(1차만). **B2 와 무관하다고 판단해 병합했다**: 두 시험 모두 단독 실행은 통과(각 3회, 부하 6개 프로세스를 걸고 8회씩 A2/B2 스냅샷 모두 0 실패), `core.` 전체를 한가한 상태에서 돌리면 A2/B2 모두 422/0, 부하를 걸고 돌릴 때만 B2 스냅샷에서도 TextTrack 시험이 실패. TextTrack 시험은 8 kHz 6000 프레임(0.75초) 클립을 재생하며 cue 1(0.1~0.25초)의 enter/exit 를 기다리는데, 재생 위치 갱신이 0.25초 이상 밀리면 규격의 time marches on("뒤처지지 않았다면 놓친 cue 를 발생")에 따라 놓친 cue 를 건너뛰므로 부하에 민감한 시험이다(제품의 규격 준수 동작, 결함 아님으로 판단). `BrowserJarsTest` 는 `dispose()` 가 던진 예외의 원인이 출력되지 않아 이번에 시험이 원인을 풀어서 던지도록 고쳤다(다음에 실패하면 원인이 보인다). 이 두 시험과 앞서 기록한 `ConsoleExample --smoke`(1초 창), 캔버스 커닝(JRE 6 JVM 종료, 완화함)이 **병렬 작업자가 PC 를 쓰는 동안 회귀가 불안정해지는 시험들**이다. 회귀 판정은 한가한 상태에서 단독 재실행으로 확인한다.
- **확인하지 못한 것**: 시험 자료 없는 채널 배치(Vorbis/Opus 4ch·5.0·6.1, AAC 구성 11/12, 2채널 초과 ADPCM, Opus 매핑 군 2/3/255), 트랙 여럿인 MP4/WebM 의 첫 트랙, 64 MB 한도 근처 입력, Chromium 의 동작(부분 결과·채널 순서·길이 `ceil`), JRE 6u45 이외의 JRE.

### 2026-11-22 · P25 A2 나머지 노드와 HRTF 병합 (WEBAUDIO 작업자, 커밋 `20261122-110`~`117`)
- **구현(`media.webaudio`, `.dsp`)**: `WaveShaperNode`(곡선 보간, 2x/4x 과표본화: Kaiser 반대역 필터, 지연 63/74.5 프레임), `ConvolverNode`(지연 없는 분할 FFT 합성곱, 임펄스 응답 1/2/4채널과 "true stereo", 규격 `normalize` 식), `DynamicsCompressorNode`(Chromium 설계를 옮김, BSD 고지 유지), `AnalyserNode`(Blackman 창, 시간 평활, dB/바이트 변환), `PannerNode`+`AudioListener`(equalpower, HRTF, 거리 모델 3종, 원뿔; 기하는 `Spatial`), `MediaElementAudioSourceNode`+`MediaElementPcmSource`(순수 Java 쪽, 교차 오리진 무음, `<video>` 거부; `<audio>` 어댑터는 C2). 새 팩터리와 `getListener()`/`isHrtfAvailable()`. 상세 `docs/progress/webaudio.md` 6절.
- **HRTF**: MIT KEMAR compact 자료(368 방향, `tools/webfetch` 로 `https://sound.media.mit.edu/resources/KEMAR/compact.zip` 231,461 바이트를 2026-11-22 에 받음)를 새 도구 `tools/hrtfgen`(Java 6)이 귀마다 최소 위상 커널 + 지연(150~1200 Hz 최소 제곱 적합)으로 변환해 자원 `media/webaudio/dsp/kemar-compact.hrtf`(381,183 바이트, **제품 JAR 의 첫 비자바 리소스**)를 만든다. 런타임은 쌍선형 보간 + 8점 라그랑주 분수 지연, 44.1 kHz 외 표본율은 윈도 sinc 변환, 이동 시 한 quantum 교차 페이드, 자료를 못 읽으면 equalpower. 이용 조건(저자 표기)은 README 에 반영. 원본 `compact.zip` 은 시험의 독립 기준으로 `tests/resources/kemar/` 에 둠. 원본 대비: 크기 최대 0.098 dB(200 Hz~10 kHz), 좌우 시간차 최대 0.93 표본(평균 0.30).
- **검증(JDK 6u45)**: 작업자 `media/webaudio` 213건(A1 121 + 새 92) 통과(`src` 를 클래스 경로에 더해서; `scripts/pkgtest.sh` 는 비자바 리소스를 복사하지 않아 HRTF 시험 15건이 실패했으므로 **조정자가 `pkgtest.sh` 가 `src/**`·`engine/src/**` 의 비자바 파일을 복사하도록 고침**), 노드별 손 변이 시험 7건 모두 잡힘, 속도(오프라인 44.1 kHz 스테레오, 공유 PC): 이동하는 HRTF 패너 20개 1.6배속, 컴프레서 20개 3.0배속, 4x 웨이브셰이퍼 20개 3.8배속, 컨볼버 13~30배속. 조정자 전체 회귀 **4097 통과/0 실패/14 건너뜀**.
- **규격/참조와의 차이**: 원뿔 이득은 소스→리스너 벡터 기준(Chromium 과 같음), 애널라이저는 모노 다운믹스 전에 노드 자신의 채널 설정 적용, 컴프레서 출력 채널 수는 입력과 같고 첫 신호에서 약 50 ms 이득이 내려감(참조와 같음), 스테레오 입력은 HRTF 에서 모노 평균으로 공간화(Blink 는 채널마다 자기 귀 커널).
- **확인하지 못한 것**: 실제 소리 출력과 HRTF/컴프레서/컨볼버 청취, 다른 엔진의 출력과 비교, 실제 `<audio>` 원천, JRE 6u45 이외의 JRE.

### 2026-11-22 · P25 B AudioBuffer·decodeAudioData 순수 Java 쪽 병합 (WEBAUDIO-B 작업자, 커밋 `20261122-140`~`147`)
- **구현**: `AudioBuffer` 복사 규칙을 규격 1.4.3(`max(0, min(N_b-k, N_f))`, `bufferOffset` 이 길이 이상이어도 오류 아님)으로 바로잡음(A1 의 `EngineStateTest` 어서션 1개 수정), `AudioBuffer.wrap`. `media.webaudio.decode`: `Resampler`(Kaiser 창 sinc 다상, 설계 정지 대역 100 dB·130 탭, 정확한 위상 표/1024행 보간 표, 길이 `ceil(N·out/in)`, 입력 분할과 무관하게 비트 단위 같은 결과), `AudioBufferDecoder`(P18 `AudioDecoders.open` 시그니처 판별 → float → 채널별 리샘플 → `AudioBuffer`, 모든 실패는 원인이 붙은 `EncodingError`), `AudioDecodeService`(데몬 스레드 풀, `Executor` 콜백, 취소·닫기·한도 64요청/256 MB·콜백 예외 격리). 상세 `docs/progress/webaudio-b.md`.
- **품질(시험이 출력한 실측)**: 통과 대역 이득 오차 최대 9.3e-5 dB, 95% 나이퀴스트에서 -6.02 dB, 정지 대역 가장 약한 것 -100.8 dB, 올릴 때 잔차 -104.7 dB, 사인 재현 오차 5.1e-6(진폭 0.5), 보간 표 대 정확한 위상 표 8.3e-7. ffmpeg(libsoxr VHQ)와 길이·시간 정렬이 같고 정확도가 같은 수준(참고 비교, 합격 기준은 해석식). 모노 60초 분량을 0.5~1.3초에 변환.
- **디코딩 검증**: P18 시험 자료 121개가 아홉 계열 모두 같은 경로로 디코딩, 무손실은 ffmpeg 참조 PCM 과 비트 단위 일치, 손상 사본 1089개는 703 디코딩/386 `EncodingError`/그 밖의 예외 0.
- **검증(JDK 6u45)**: 작업자 `media/webaudio` 182건(A1 121 + 새 61) 통과, 조정자 전체 회귀(rebase 한 스냅샷) **4005 통과/0 실패/14 건너뜀**.
- **한계와 결정**: (1) P18 디코더가 3채널 이상을 스테레오로 내리고 24비트 이상·float 를 16비트로 반올림 → **B2 승인**(원래 채널·float 선택 경로를 `media/audio/**` 에 추가, 기존 16비트 경로 출력은 비트 단위 불변). (2) 잘린 파일은 처음에 엄격(`EncodingError`)이었으나 **관대 정책으로 변경 결정**(디코딩한 프레임이 하나라도 있으면 그만큼 성공, 실제 브라우저·1.1 WD 비규범 주석에 맞춤). (3) 실제 64 MB 입력/2^25 표본 출력, 트랙이 여럿인 MP4/WebM, Chromium 의 길이 식(`ceil` 인지)은 확인하지 못함. (4) P25-05 는 `decodeAudioData` 의 Promise/콜백/ArrayBuffer 분리/문서 큐 전달(C 단계)이 남아 미완료.

### 2026-11-22 · P25 A1 Web Audio 그래프 엔진 병합 (WEBAUDIO 작업자, 커밋 `20261122-100`~`109`)
- **구현**: `media.webaudio`(+`.dsp`) 순수 Java. render quantum 128, 제어 메시지 모델, `connect/disconnect` 전 형태, 규격 4.4/4.5 채널 믹스(12쌍 행렬), 순환 규칙(Tarjan: DelayNode 든 순환만 허용, 아니면 무음), 꼬리 시간/수명, `OfflineAudioContext`, AudioParam 자동화 전부, 노드 11종(Destination, BufferSource, Oscillator+PeriodicWave, ConstantSource, Gain, Delay, Biquad, IIR, StereoPanner, ChannelSplitter/Merger)과 기본 `AudioBuffer`. 판본·결정·한계는 `docs/progress/webaudio.md`(기능 표 8.4절 WAU-01~09, 예외 EXC-14 로 옮김).
- **검증(JDK 6u45)**: 작업자: `media/webaudio` 시험 121건 통과(기대값은 닫힌 식/독립 계산, 변이 시험 3건), 속도 약 6배속 이상(공유 PC, 참고값). 조정자: 새 구조로 rebase 한 상태의 스냅샷에서 전체 회귀 **3943 통과/1 실패/14 건너뜀**(엔진 648 + 브라우저 3295). 1건은 `CanvasTextStyleTest.testKerning`(아래). 새 시험은 120건이라 전체 3823 → 3943.
- **`CanvasTextStyleTest.testKerning` 불안정의 원인(새로 확인)**: A1 과 무관. 단독 실행을 반복하면 가끔 **JRE 6u45 의 `fontmanager.dll` 접근 위반으로 JVM 이 죽는다**(`hs_err`: `sun.font.SunLayoutEngine.nativeLayout` ← `Font.layoutGlyphVector` ← `js.host.canvas.CanvasText.layout` ← `Context2D.measureText`, 5회 중 2회). 전체 회귀에서는 같은 시험이 단언 실패(`with a font that has kerning pairs normal kerning ...`)로 나타나기도 했다(P11-02 때 기록한 "간헐 실패"와 같은 시험). 코드는 이미 히브리어를 `layoutGlyphVector` 에 주지 않는 방어를 두었는데(`CanvasText` 22행), 커닝 경로(`TextAttribute.KERNING_ON` + `layoutGlyphVector`)에도 같은 종류의 JRE 6 결함이 있어 보인다. **제품 영향 가능성**: `ctx.fontKerning = 'normal'` + `measureText/fillText` 가 JRE 6 에서 호스트 JVM 을 죽일 수 있다. **조사와 조치(같은 날)**: 순수 Java 프로그램(제품 코드 없음)으로 재현했다. `new Font("SansSerif"|"Dialog",...)` 로 `layoutGlyphVector` 한 **뒤에** `new Font("Tahoma",...)` 로 `layoutGlyphVector` 하면 50~60회 중 약 2~5회 JVM 이 죽는다(커닝 속성이 없어도 재현, Tahoma 를 먼저 하거나 Arial 이면 0/60). 커닝을 켠 Tahoma 의 너비도 가끔 엉뚱했다(핵심 시험이 보인 "좁아짐" 대신 약 30% 넓어짐). 그래서 **JRE 6 에서는 `fontKerning = "normal"` 요청을 무시**하도록 했다(`CanvasText.KERNING_SUPPORTED`, 시험은 JRE 6 에서 "요청해도 너비가 같음"을 확인하고 더 새 Java 에서는 기존 엄격 검사). 변경 후 `CanvasTextStyleTest` 단독 25회 모두 통과, JVM 종료 0. **남은 위험**: 복합 문자(`isComplex`, 아랍·태국·인도 등)의 `layoutGlyphVector` 와 SVG 텍스트의 `TextLayout` 도 같은 배치 엔진을 쓰므로 같은 조건(논리 글꼴 배치 뒤의 Tahoma)에서는 JRE 6 에서 같은 위험이 있다(실제 페이지에서 드물 것으로 보이나 확인하지 않음). 재현 프로그램은 저장소에 넣지 않았다(스크래치).

### 2026-11-22 · P26 JavaScript 엔진 분리와 Java Scripting API 지원 (완료, 엔진 작업자, 브랜치 `worktree-agent-a8e4159237316313b`)
- **분리(P26-01)**: 엔진 핵심(`js` 루트, `ast parser interp builtins date num regexp text`, 새 `embed script`)을 `engine/` 으로 옮겼다(파일 275개, git 이 rename 으로 인식). 패키지 이름은 유지. 경계는 네 겹으로 강제한다: 엔진은 빈 클래스패스/소스패스로 컴파일, 브라우저는 컴파일된 엔진 클래스만 참조, `tools/sourcecheck` 새 규칙 `engine-boundary`, 클래스 상수 풀 시험과 headless 엔진 단계 시험. 작업자가 임시로 `java.awt` 를 쓰는 클래스를 넣어 각 장치가 실제로 실패함을 확인했다.
- **독립 API(P26-02/03)**: `js.embed.JsEngine`(eval/compile/모듈/전역/호출/제한·취소/콘솔 훅/모듈 로더), 살아 있는 핸들, `JsHostFunction`(스크립트가 Java 를 부르는 유일한 통로), `JsScriptError`(위치). Java 객체는 스크립트로 새지 않는다. 독립 모드 전역은 ES2015 내장 + `console`/`print`, 타이머는 켜지 않기로 결정. 엔진 쪽 보강: `JsRealm.parseScript`/`ParsedScript`(한 번 파싱해 여러 번 실행), 던진 위치 기록, 처리되지 않은 promise 거부 보고(속도 영향은 잡음 안).
- **`javax.script`(P26-04/05)**: 고유 이름(`swingwebpanel-js`)만 등록, 일반 이름은 `-Dswingwebpanel.js.genericNames=true`. ENGINE 범위별 realm, `Compilable`/`Invocable`, 컨텍스트 Writer 콘솔. `tools/sourcecheck` 의 `javax.script` 금지는 제공자·예제 패키지만 예외로 바꿨다. ARCHITECTURE 1.1 에 반영.
- **JAR(P26-06)**: `swingwebpanel.jar`(합친 단일, 기존 사용 그대로), `swingwebpanel-js.jar`(엔진), `swingwebpanel-browser.jar`(브라우저; 엔진 JAR 필요). 합친 JAR 의 최종 이름은 P23 에서 정한다.
- **검증(P26-07)**: 작업자 3820/0/14 보고 → 조정자 재실행 **3823 통과/0 실패/14 건너뜀**(엔진 648, 브라우저 3175; 작업자 보고 뒤 시험 3건이 늘었다). JRE 8(Nashorn)에서 `js.script` 20건 통과, 일반 이름이 이 엔진을 돌려주지 않음.
- **한계/미확인**: JRE 8 로 엔진 시험 전체를 돌리면 `DateTest.testRoundTrips` 1건 실패(1900년 이전 Asia/Seoul 시각의 JRE 6/8 시간대 데이터 차이로 보이며 JRE 6 에서는 통과). `ConsoleExample --smoke` 는 CPU 가 바쁠 때 1초 창 안에 이벤트가 오지 않아 `consoleEvents=0` 이 간헐적으로 나왔다(부하 의존으로 추정, 분리 전과 비교하지 않음). 최상위 let/const/class 는 `JsEngine.get` 으로 읽을 수 없음. 엔진 단독 모드를 JRE 7 이상(8 제외)에서는 돌리지 않음.
- **P23 때 할 일**: `engine/` → Maven 모듈 대응표는 `docs/progress/engine.md` D 절(`engine/src`→`src/main/java` 등, 시험 실행기를 test-jar 로 내보냄, 합친 JAR 은 shade/assembly).

### 2026-11-22 · P24 콘솔 출력 이벤트 (완료)
- **설계/계약**: `docs/API_CONTRACT.md` 5.20(통지 범위 표, 스레드·수명 규칙, 한계), 기능 표 API-27. 공개 타입 `ConsoleListener`/`ConsoleEvent`(루트 패키지)와 `SwingWebPanel.addConsoleListener/removeConsoleListener/getConsoleListeners`. 호출은 항상 EDT, 쓴 순서대로, 리스너 예외는 격리, 리스너가 없으면 이벤트를 만들지 않고 **표준 출력에도 쓰지 않는다**(이전에는 페이지 콘솔이 System.out/err 에 썼다: 동작 변경이며 계약과 README 에 적었다).
- **엔진 쪽 경계(P26 을 위해 브라우저 타입 없음)**: `js.ConsoleRecord`(불변: 메서드, 수준, 서식 적용 문자열, 인수 문자열, 스크립트 이름, 줄/열, 그룹 깊이, 종류), `js.ConsoleRecordHook extends ConsoleHook`. 기존 `ConsoleHook.message(level,text)` 는 그대로이며 기록을 모르는 연결은 이전과 같은 값을 받는다. 호출 위치는 `JsRealm.setCallSite`(인터프리터 `Expressions.callNode` 가 기본 함수 호출 직전에 기록, `Ctx.sourceName` 추가)로 안다.
- **브라우저 쪽**: `core.ConsoleDispatcher`(대기 1000개 상한, 100개씩 EDT 전달, 초과분은 세어 `MESSAGES_DROPPED` 알림 하나), `core.PageConsole`(페이지별 연결, 문서 URL 고정, 페이지를 떠나면 닫힘), `js.host.HostConsole`(worker 기록 전달), `PageRuntime` 이 realm 의 콘솔을 `PageConsole` 로 바꿈, `dispose()` 가 `ConsoleDispatcher.close()`. 프레임은 `FRAME`, Worker/SharedWorker 는 `WORKER`/`SHARED_WORKER`(`WorkerParent.console(ConsoleRecord)` 로 시그니처 변경).
- **P24-02 결정**: 모든 console 메서드 통지(`assert` 는 실패할 때만, 수준은 Console Standard), 잡히지 않은 예외(`UNCAUGHT_EXCEPTION`)와 처리되지 않은 promise 거부(`UNHANDLED_REJECTION`, 마이크로태스크 검사점 뒤 보고)는 ERROR 로 알리되 `kind` 로 `console.error` 와 구별, `alert/confirm/prompt` 는 `DIALOG`/INFO. 시험이 드러낸 결함: 파서가 실행한 스크립트 뒤의 검사점이 거부 보고를 빠뜨려 타이머 예외보다 늦게 보고됨 → `PageScripts.execute` 에 `reportUnhandledRejections()` 추가.
- **변경 파일**: `src/.../ConsoleEvent.java`, `ConsoleListener.java`, `SwingWebPanel.java`, `core/{ConsoleDispatcher,PageConsole,BrowserSession,PageRuntime}.java`, `js/{ConsoleRecord,ConsoleRecordHook,JsRealm}.java`, `js/interp/{Ctx,Interpreter,Expressions,ModuleRecord}.java`, `js/builtins/{ConsoleBuiltins,GlobalBuiltins}.java`, `js/host/{HostConsole,PageScripts,WindowGlobals}.java`, `js/worker/{WorkerParent,WorkerHandle,WorkerScope,SharedEntry,SharedHandle}.java`, 시험 `ConsoleEventIntegrationTest`(11), `js/interp/ConsoleRecordTest`(6), 예제 `examples/.../ConsoleExample.java`, 문서(API_CONTRACT, FEATURE_MATRIX, ARCHITECTURE, README, examples/README, AGENTS P24 체크).
- **검증(JDK 6u45)**: `ConsoleEventIntegrationTest` 11/11, `ConsoleRecordTest` 6/6, `ConsoleApiTest` 8/8; **전체 회귀(`BUILD_DIR=build-full ./test.sh`) 3771 통과/0 실패/14 건너뜀**(건너뜀은 선택적 Opus 원본 벡터 12건 + Java Sound 믹서가 필요한 시험 2건, 변경 전과 같음); `tools/sourcecheck` 변경 경로 0 위반; `examples/run.sh ConsoleExample --smoke` → `smoke OK consoleEvents=2 listeners=1`.
- **미확인/한계**: `unhandledrejection`/`rejectionhandled` 이벤트는 구현하지 않음(콘솔 보고만). 줄/열은 기본 함수의 직접 호출 지점(호출식 첫 토큰). 실제 Swing 창의 `ConsoleExample` 을 사람 눈으로 본 확인은 하지 않았다(smoke 는 창을 띄워 이벤트 수만 확인).
- **병렬 작업 번호 대역**(commit 메시지 `20261122-NNN`): 조정자 001~099, WebAudio 작업자 100~199, 엔진 작업자 200~299.

### 2026-11-20 · 계획 추가: P23~P26 (문서만)
- 사용자 요청으로 AGENTS.md "개발 계획" 끝에 추가 목표 네 단계를 넣었다. P23 Maven 전환(JDK 6 대상 빌드·시험, 표준 디렉터리, 부모 POM + 모듈 기본안), P24 콘솔 출력 이벤트(`ConsoleListener`/`ConsoleEvent` 기본안, 엔진 쪽 경계는 기존 `js.ConsoleHook`), P25 Web Audio API(그래프·자동화·노드·디코딩·AudioWorklet·Java Sound 출력), P26 엔진 분리와 `javax.script` 제공자(엔진 핵심 패키지가 브라우저 패키지를 import 하지 않음을 확인해 경계 기본안으로 기록, Rhino/Nashorn 이름 충돌과 `tools/sourcecheck` 의 `javax.script` 금지 예외 처리 포함).
- 변경 파일: `AGENTS.md`(개발 계획 절: P22-16 메모, 공통 사항, P23~P26, 중간 실행 목표 표), `docs/PROGRESS.md`.
- 검증: 문서만 바꿨으므로 빌드/시험은 실행하지 않았다. 상단 세 단락이 바뀌지 않았는지 `git diff` 로 확인했다.
- 다음 작업 번호: P23-01.

### 2026-11-19 · 재개 세션: CSS-L·MEDIA-D 마무리와 병합, P10-08-g, WOFF2 독립 인코더 자료

- 커밋 `20261119-001`~: CSS-L Lucida 파생 자료 제거와 이력 정리·병합(전체 3644 통과/0 실패/14 건너뜀), MEDIA-D 마무리·병합(회귀 3658 íµê³¼/1 ì¤í¨(FontDisplayIntegrationTest.testOptionalFontThatArrivesAtOnceIsUsed ìê° ì´ê³¼, ë¨ë ì¬ì¤í 4/4 íµê³¼)/14 ê±´ëë), P10-08-g, fontTools WOFF2, 문서(AGENTS P10-08-d~h, ARCHITECTURE, FEATURE_MATRIX 13절, cssg 32.10~33, media-matrix 11절).
- 최종 전체 회귀: 3668 íµê³¼/0 ì¤í¨/14 ê±´ëë(JDK 6u45). 자세한 것은 위 "2026-11-19 재개 세션" 절.

### 2026-11-17 · P07-07-b-4: 과거 UA 정적 표시·center 텍스트 정렬·nobr/wbr

- 구현 전에 b-4를 분할했다. HTML5 REC 2014-10-28 §10.3.1/3/4를 기존 `tools/webfetch` 조회 자료로 확인했다(조회일 2026-11-17). center의 정렬을 UA의 동작하지 않던 `-webkit-center`에서 작성자 표현 힌트 `center`로 옮겼다. 속성이 없는 요소에도 적용하고 일반 사용자/작성자 CSS 및 중요 사용자 CSS의 우선순위를 검증했다.
- blink 및 nobr wbr의 UA 규칙을 추가했다. wbr는 자기 계산 스타일을 가진 폭 없는 `InlineItem.Kind.OPPORTUNITY`로 전달하며 필요할 때만 줄을 나눈다. 빈 인라인 가장자리는 기회를 소모하지 않고, wbr 뒤 nowrap 덩어리는 `overflow-wrap:break-word`여도 내부를 나누지 않는다. 내재 너비 및 첫 줄 스타일과도 연결했다.
- `LegacyUaStylesTest` 13건: big/small/tt의 상대 크기·실제 글꼴·em 기하, strike/s/u 장식 화소, 정적 blink, HTML5 basefont 숨김, center의 힌트 출처·상자/픽셀, nobr/wbr의 자체 CSS·빈 줄·원자 상자·내재 너비·첫 줄 스타일·긴 nowrap 덩어리. 실제 Swing 경로 시험 1건을 더했다(JavaScript 비활성·가운데 빈 가장자리·원자 상자의 다음 줄·수신 원문 보존).
- 최초 8건은 수정 전 1통과/7실패로 문제를 재현했고, 추가 빈 가장자리 및 긴 nowrap 사례도 각각 실패 후 수정했다. 최종 집중 시험은 **15/0/0**(새 UA 13건 + 기존·신규 Swing Legacy 2건), **전체 `test.bat`: 2520 통과/0 실패/12 건너뜀**(296510 ms). JDK 6u45로 제품·시험 전체 컴파일 및 제품 JAR 생성/내용 검사, 실패 스위트 종료 코드 1 확인까지 통과했다. 건너뜀은 선택적 Opus 원본 벡터 두 판본의 파일 부재 12건으로 이유를 기록했다. 경계 수정 전에 중단한 첫 전체 실행은 합산하지 않았다.
- 전체 sourcecheck: **1849개 파일/0 위반**, `git diff --check` 통과. 상세 명령·변경 파일·남은 범위는 `docs/progress/legacy.md`, 구조 변경은 ARCHITECTURE §16, 기능 근거는 FEATURE_MATRIX LEG-01에 기록했다. **P07-07-b-4만 체크**하고 다음 P07-07-b-5의 입력·기대 결과·구현 위치·완료 조건을 추가했다. 상위 P07-07-b 및 P07은 미완료다.

### 2026-11-17 · P07-07-b-3: 과거 font의 색·크기·글꼴 힌트 수정

- 첫 미완료 P07-07-b를 읽고 구현 전에 b-3을 분할했다. 프로젝트의 `tools/webfetch`로 HTML5 REC 2014 §2.4.6/§10.3.4를 조회했다(조회용 JRE 25, 제품 시험은 JDK 6u45).
- `HtmlPresentationalHints`의 짧은 색 성분에서 발생하던 예외를 고쳤다. ASCII 공백·빈 원문과 공백만 있는 값·CSS3 색 이름·128자 제한을 구분한다. font 크기는 긴 선행 0·포화 숫자와 부호 바로 뒤 숫자를 해석하고, face는 단일 CSS 값으로 파싱·직렬화해 닫히지 않은 주석이 size를 삼키지 않게 한다.
- 수정 전 HEAD 전체 스냅샷(`resume1117`): **2496 통과/0 실패/13 건너뜀**(440833 ms). 13건의 이유는 선택적 Opus 원본 벡터 12건과 JAR 미빌드 1건이다. 새 `LegacyFontHintsTest` 8건은 수정 전 8건 실패를 확인했다. 수정 후 **8건 통과**, 관련 CSS/레이아웃/렌더링 전체 **558건 통과**(새 시험 포함), 실제 `SwingWebPanel.paint`의 JavaScript 비활성·48×24 상자·색·원문 보존 **1건 통과**. 수정 후 전체 회귀를 재실행한 것으로 기록하지 않는다.
- 소스 규칙 점검: **1848개 파일 / 0 위반**, `git diff --check` 통과. 변경 파일·재현 가능한 명령·남은 범위는 `docs/progress/legacy.md`에 기록하고 FEATURE_MATRIX LEG-01을 부분 구현으로 갱신했다. **P07-07-b-3만 체크**하며 P07-07-b/전체 P07은 미완료다.
- 기존 FRAMES/WORKER/CSS-G 브랜치와 worktree를 확인·보존했다. 미커밋 코드를 병합하거나 새 작업자를 시작하지 않았다. 다음은 P07-07-b의 나머지 LEG-01 UA 표시 규칙이다.

### 2026-11-17 · 두 번째 세션(조정자): OPUS 병합, API 표면 점검과 구현, 작업자 3명 시작

- **회귀와 병합**: master 전체 회귀 2412/0/1. OPUS rebase 후 2470/0/13 → fast-forward(`cc7ace4`). `docs/progress/media-opus.md` 에 커밋 502~504 의 내용(Ogg Opus, WebM `A_OPUS`, RFC 8251 수정, 견고성)을 조정자가 정리해 적었다. FEATURE_MATRIX AUD-08/09 와 README 오디오 문구 갱신, P18-07·P15-08-c·P15-08-c-2 체크(커밋 062).
- **API 표면 점검(P20-10, P20-12)**: `docs/progress/api-surface.md`. 구현 목록은 위 "현재 상태" 참조. 시험: `ElementStatesTest`(areas/dialog/track/object/rowSpan/insertAdjacent/replaceChildren/relList), `MediaQueriesTest`(matchMedia, resize/scroll 순서), `ScrollApiTest`, `WebSocketTest`, `NodeApiTest`, `PageRuntimeIntegrationTest`(elementFromPoint, 실제 JScrollPane 스크롤과 resize). 구현 중 발견·수정: `document.replaceChildren` 이 단일 노드를 지우던 오류, `matchMedia` 이벤트의 분류기 등록(`MediaQueryListEvent` 는 `dom` 패키지에 둬야 `DomInterfaces` 분류에 걸림).
- **발견(별도 처리 필요)**: `window.resize`/`scroll` 이벤트가 그동안 발생하지 않았고(이번에 구현), `scrollX/scrollY` 는 항상 0, `scrollTo` 는 아무 일도 하지 않았다(이번에 구현). 아직 발생하지 않는 이벤트: `pageshow`/`pagehide`/`beforeunload`/`unload`, window `focus`/`blur`/`online`/`offline`, `visibilitychange`, 포인터 이벤트.
- **한도 도달 직전 추가(커밋 065)**: `requestIdleCallback/cancelIdleCallback`, `window.origin/isSecureContext/status/defaultStatus/reportError`, `screen.avail*/orientation`, `document.createAttributeNS`, `PageTransitionEvent` 와 `pageshow`(load 뒤, persisted 항상 false)를 구현했다. 시험: `WindowBasicsTest` 5건과 `ElementStatesTest` 포함 `js.host` 224/`js.dom` 35 통과(JDK 6u45). `pageshow` 변경은 전체 스냅샷이 아니라 변경 클래스만 따로 컴파일해 `WindowBasicsTest` 로 확인했다 → **다음 세션 첫 일: 전체 회귀**(마지막 전체 회귀 2485/0/13 은 커밋 063 직전 상태).
- **작업자 3명(FRAMES, WORKER, CSS-G)은 한도 도달 시점에 백그라운드에서 돌고 있었다**: 각자 worktree 에 작은 단위로 commit 하고 있다(FRAMES 601~604, WORKER 701~706, CSS-G 801~803 확인). 새 세션은 `git worktree list` 와 각 worktree 의 `git log master..` 를 먼저 본다. 병합 전 `git rebase master` + 전체 회귀가 필요하다.
- **남은 조정자 후보**: IMG-09(AVIF 인터 프레임)와 P18-03, EventSource, IntersectionObserver/ResizeObserver, 페이지 수명 이벤트(pagehide/unload/beforeunload/focus/blur), CSSOM·LEGACY·TEXTSEL 작업자(브리프 `docs/progress/briefs/`), P22-14/15/16 마무리 문서.
- **도구 사용 메모**: 전체 컴파일된 스냅샷에서 시험만 다시 돌리려면 `sh build/rt.sh <스냅샷이름> <필터 접두사>`(`build/` 는 git 무시이므로 필요하면 다시 만든다: `java -cp build/snap-N/build/pkg-N/classes;…/test-classes org.duckdns.hjow.swingwebpanel.testing.TestRunner --scan …/test-classes --filter X`). CPU 가 4코어라 작업자가 돌고 있으면 전체 회귀가 5분에서 17분까지 걸린다.

### 2026-11-17 · 사용자 요청으로 중단, 인수인계 작성

- 사용자가 작업을 잠시 멈추라고 요청했다. 실행 중이던 작업자 OPUS/FRAMES/WORKER 를 중단했고(각자의 worktree 와 브랜치는 보존, FRAMES 와 WORKER 는 미커밋 작업이 남음), 이 문서의 "다음 세션 인수인계" 절에 상태·열린 항목·재개 절차를 적었다. 중단 직전의 조정자 작업: `a`/`area` 의 URL 유틸리티(커밋 060, `HtmlInterfacesTest` 포함 `js.dom` 35건 통과). 요소 상태 멤버(`areas`, 대화상자, track, object)의 초안 코드는 시험 전이라 저장소에 넣지 않았다.

### 2026-11-17 · LAYOUT-F 병합과 P10 체크, 표 객체 모델·document 멤버(P20-01 일부)

- **LAYOUT-F**(`26d9a42`~`7efc849`, 401~405) fast-forward 병합. 병합 후 전체 회귀(스냅샷 `lfmerge`, 작업 트리 포함): **2405 통과 / 실패 0 / 건너뜀 1**(제품 JAR 시험은 스냅샷에서 건너뜀, 실제 JAR 시험은 별도 통과). 구현: `::first-line`(P10-04-f), 2D `transform`·개별 `translate/rotate/scale`(P10-06, 3D 는 EXC-03), `transition`/`animation`/`@keyframes`/완화(P10-07, `AnimationEngine`), `@font-face`(TrueType/WOFF1/`local()`/`unicode-range`, P10-05), `clip-path` 기본 도형. **P10-04-f, P10-04, P10-05, P10-06, P10-07 체크.** P10-08 은 미구현 속성(`filter`, `mix-blend-mode`, `mask`, `shape-outside`, 논리 속성, `break-*`, `@layer`/`@container`, `::selection`/`::placeholder` 등, 목록은 `docs/progress/layout-f.md`)이 남아 체크하지 않았다. FEATURE_MATRIX CSS-13/24/25/26/27/28/35/42 와 ARCHITECTURE(웹 글꼴·애니메이션 소유)를 갱신했다. 작업자의 요청 처리: `StaticStateAuditTest` 의 `FontResolver#WEB` 항목을 확인했다. `PageResourcesTest.testEntryLimitAndClose` 의 드문 경쟁(close 가 finished 를 설정하고 중단된 작업자의 finished++ 가 단정문 앞에 실행됨)은 시험 쪽 문제로 남아 있다(원인 분석 완료, 수정 전). `TransitionEvent`/`AnimationEvent` 의 JS 속성 노출은 후속(js 소유).
- **P20-01 일부(조정자)**: `dom.html.TableOps` + `js.dom.TableBindings`: `HTMLTableElement` 의 `caption/tHead/tFoot`(설정자 포함)/`tBodies/rows`, `createCaption/deleteCaption/createTHead/deleteTHead/createTFoot/deleteTFoot/createTBody/insertRow/deleteRow`, 구역의 `rows/insertRow/deleteRow`, 행의 `rowIndex/sectionRowIndex/cells/insertCell/deleteCell`, 셀의 `cellIndex` 를 규격의 인덱스 규칙과 `IndexSizeError`/`HierarchyRequestError` 로 구현(`TableApiTest` 6건). document 의 `anchors`, `plugins`, `getElementsByName`(라이브), `lastModified`, `designMode`(끔 고정), `dir`, `execCommand`/`queryCommand*`(지원 없음)을 더했고 `document.links` 를 규격대로 href 가 있는 `a`+`area` 로 바로잡았다(`HtmlInterfacesTest.testDocumentMembers`). `js.dom` 시험 34건 통과. P20-01 은 `elementFromPoint`, `HTMLMapElement.areas`, `dialog.show/close`, `HTMLTrackElement`, `HTMLObjectElement` 의 상태, URL 유틸리티, `rowSpan` 기본값과 항목 단위 점검표가 남아 열려 있다.

### 2026-11-17 · P20-01 일부: 반영 속성만 있는 HTML 요소 인터페이스 28개(조정자)

- `js/dom/HtmlMoreInterfaces`(신규, `DomInterfaces` 에 두 줄 연결): `HTMLDListElement` `HTMLDataElement` `HTMLTimeElement` `HTMLModElement`(ins/del) `HTMLDetailsElement` `HTMLDialogElement` `HTMLMapElement` `HTMLAreaElement` `HTMLParamElement` `HTMLEmbedElement` `HTMLObjectElement` `HTMLTrackElement` `HTMLMenuElement` `HTMLMenuItemElement` `HTMLKeygenElement` `HTMLPictureElement` `HTMLTableCaptionElement` `HTMLTableColElement` `HTMLTableSectionElement` 과 과거 요소 `HTMLFontElement` `HTMLBaseFontElement` `HTMLDirectoryElement` `HTMLAppletElement` `HTMLMarqueeElement`. 이전에는 이 태그들이 `HTMLUnknownElement` 였다(감사 `docs/progress/htmlifaces-audit.md`). 반영 속성(문자열, URL, 불리언, 정수, 부호 없는 정수)과 새 반영 형식 `uint1`(0 보다 큰 수, 대체값 1: `col.span`, `td.colSpan` 의 기본값이 규격대로 1)을 `MemberInstaller` 에 더했다. `HtmlInterfacesTest` 3건, `js` 전체 810건 통과(JRE 6), sourcecheck 0 위반.
- **P20-01 은 열려 있다**: 메서드와 상태가 필요한 부분(`HTMLTableElement` 의 `caption/tHead/tFoot/tBodies/rows/createCaption/createTHead/insertRow/deleteRow`, 표 구역·행의 `rows/cells/insertRow/deleteRow`, `HTMLMapElement.areas`, `HTMLDialogElement.show/showModal/close/returnValue`, `HTMLTrackElement.readyState`/`track`, `HTMLObjectElement` 의 `contentDocument/form/validity`, `HTMLAreaElement`/`HTMLAnchorElement` 의 URL 유틸리티), `frame`/`frameset`(P20-02), document 의 `anchors` `plugins` `lastModified` `designMode` `dir` `getElementsByName` `elementFromPoint` `execCommand` `queryCommandSupported` 가 남았다.

### 2026-11-17 · P07-09, P09-09 근거 대조(조정자)

- **P07-09**: 고정 기대 DOM 트리 자료 `tests/resources/html/tree/*.dat` 7개 파일에 **256개 사례**(basics 40, body 39, document 44, foreign 29, fragments 32, special 37, tables 35)가 있고 `TreeConstructionTest` 가 읽는다. 속성 값 속 `>`(`<p title="a>b" data-x='1>2'>`), script 안의 비교식(`if (a<b && c>d)`), 잘못된 테이블, 문자 참조(`&amp;&lt;&notit;&#65;&#x42;`, `&copy &hearts;`), 조각 파싱, DOCTYPE/문서 모드, 외부 콘텐츠(SVG/MathML)가 포함되고 토큰화 시험(`HtmlTokenizerTest`)과 파서 시험(`HtmlParserTest`)이 따로 있다. 요소 동작 구현 상태는 FEATURE_MATRIX 의 HTML/HEI 표에서 따로 추적한다. **P07-09 체크**(P07 상위 항목은 P07-07-b/c 때문에 열려 있다).
- **P09-09**: 배치 좌표/크기 시험 256건(`layout/*Test`: 블록, 인라인 글자 배치, 부유, 위치 지정, 표, flex, grid, 다단, 세로쓰기, 생성 콘텐츠)과 그리기 시험 121건(`render/*Test`: 그림 순서, 클리핑, 쌓임 맥락, 배경/경계선/그림자, 이미지·컨트롤), 컴포넌트 수준 화소 시험(`IntegratedPageIntegrationTest` 외)이 상자·글자 위치·클리핑 기대값을 확인한다. 전체 화면 픽셀 비교만으로 합격을 정하지 않았다. **P09-09 체크**(P09 상위 항목은 P09-08-b-2 의 실제 창 확인 때문에 열려 있다).

### 2026-11-17 · P21-07, P21-08 점검(조정자)

- **P21-07**: `ResourceCountsIntegrationTest`(JRE 6, 실제 서버): 하위 리소스·아직 실행 중인 느린 요청·폴링이 있는 페이지로 컴포넌트를 15번 만들고 읽고(3번에 1번 clean) 폐기한 뒤 서버의 **열린 연결 0**(`TestHttpServer.getOpenConnections()` 추가), 제품 스레드(`swingwebpanel-`)가 기준 +2 이내로 돌아오고, 폐기 뒤 요청이 더 오지 않는다. 메모리 참조는 `ComponentLeakIntegrationTest`(약한 참조로 폐기/clean 한 컴포넌트 수거, finalizer 없음), 오디오 라인은 `AudioIntegrationTest`(이동·clean·dispose 가 출력을 닫음)가 근거이며 GC 시점은 보장하지 않는다.
- **P21-08**: 정리 뒤 상태를 `docs/API_CONTRACT.md` 5.13/5.14 와 대조했다: clean 은 빈 페이지·이력 1개·원문 빈 문자열·캐시와 sessionStorage 와 공용 localStorage 비움(`CacheIntegrationTest`, `StorageComponentIntegrationTest`, `LifecycleTest`)이고 User-Agent·추가 헤더·쿠키·JavaScript 설정·리스너를 유지(`PublicApiContractIntegrationTest`, `LifecycleTest.testCleanResetsPageAndKeepsSettings`)하며, dispose 는 반복 안전·변경 메서드 ISE·조회는 빈 상태(`SwingWebPanelTest.testDisposedComponentBehavior`, `LifecycleAuditIntegrationTest`)이다. **P21-07, P21-08 체크.** P21-03(프레임 정리)과 P21 상위 항목은 P20-02(FRAMES) 뒤에 확인한다.

### 2026-11-17 · P22-06 주소·타입·오류·다운로드 통합 시험(조정자)

- `ProtocolMatrixIntegrationTest` 7건(JRE 6, 보호 메서드 `configureSsl`/`createDownloadPopup`/`getDownloadDirectory` 를 재정의한 하위 클래스, 실제 HTTP/HTTPS/FTP 시험 서버, 두 번 연속 통과): http 의 네 콘텐츠 타입(원문 그대로, 제목으로 해석 확인, 대소문자·매개변수가 있는 타입), 서버의 404/500(서버 본문이 원문, 상태 `Error 404`/`Error 500`)과 거부된 연결과 `mailto:` 차단의 오류 화면, `about:blank`/`about:text`, 클래스패스 페이지와 없는 리소스의 404, 익명 ftp 목록(디렉터리 링크, 하위의 `../`, 실패는 404), https(재정의가 호출되고 시험 인증서를 신뢰)와 http 만 쓰는 포트로의 https(한 번의 http 재시도로 실제 http 주소 표시), WebGL/WebGL2/실험적 WebGL/WebGPU 컨텍스트 `null` 과 `navigator.gpu`·`WebGLRenderingContext` 미노출과 2D 동작, 한글 파일 이름 첨부와 `application/zip` 과 `<a download>`(페이지와 이력은 그대로, 팝업이 만들어지고 `COMPLETED` 통지, 파일이 안전한 이름으로 저장됨). 이미지/오디오 실패와 alt, 비디오 안내는 `MediaFallbackIntegrationTest`. **P22-06 체크.** 실제 Swing 팝업 조작은 사람의 확인이 필요하다(P11-10, P22-10).

### 2026-11-17 · P18-06, P18-09 컴포넌트 수준 확인(조정자)

- `MediaFallbackIntegrationTest`(JRE 6, 실제 컴포넌트·서버): 404 로 실패하는 `img`, 소스 없이 `alt` 만 있는 `img`, 404 인 `audio`(controls, alt), `video` 를 한 페이지에 두고 화면 밖 그리기로 확인했다 — 네 자리가 모두 비어 있지 않고(실패한 이미지/오디오는 미지원 URL 과 alt, 소스 없는 이미지는 alt, 비디오는 "지원하지 않는 비디오입니다 (Video is not supported)" 안내), `error` 이벤트(이미지 1, 오디오 코드 4)가 페이지에 닿고, `video.canPlayType()` 은 모든 형식에 빈 문자열, `video.play()` 는 명시적인 답(거부 또는 오류)이며 재생되지 않는다. 표시 목록 단계의 근거는 `ImagePaintTest`(실패 자리, 비디오 안내, 오디오 막대). 안내와 alt 는 텍스트로만 그려 HTML 로 실행하지 않는다. **P18-06, P18-09 체크.**
- 관찰: 이미지 오류가 아주 빨리 끝나면 페이지 뒤쪽의 스크립트가 핸들러를 붙이기 전에 `error` 가 먼저 보고될 수 있다(요소의 `onerror` 속성이 안전하다. 브라우저에서도 같은 경쟁이 있다). P18-08(컨트롤 막대 조작/재생 상태)과 P18-10, P18-11 은 남아 있다.

### 2026-11-17 · P22-09 한도 초과 점검(조정자, 체크하지 않음)

- `RobustnessIntegrationTest` 5건(JRE 6, 실제 컴포넌트와 서버, 사례마다 EDT 가 5초 안에 답하는지 계속 확인): 2만 단계 중첩 DOM(스택 오버플로 없이 로드·배치·그리기, 원문 유지), 문단 5만 개와 CSS 규칙 1만 개(전체 배치 높이 10만 px 초과, 화면 응답), 리디렉션 순환(4회 안에 끊고 오류 화면이 순환을 밝힘)과 끝없는 연쇄(한도에서 종료), 끝나지 않는 스크립트(`Script step limit exceeded`/`Script time limit exceeded`로 중단, 다음 이동 정상)와 메모리를 채우는 스크립트(중단), 20 MiB 응답(메모리 한도로 거부되어 오류 화면, OOM 없음), 20초 지연 응답 중 새 이동(새 이동이 이기고 늦은 페이지가 되돌아오지 않음). 모두 통과.
- 다른 근거: 모듈 순환(`ModuleTest`, `ModuleScriptHttpTest`), DOM 순환 삽입 거부(P06), 손상 이미지/오디오(디코더별 손상 입력 시험), 연속 이동과 지연 응답(`BrowserSessionTest`, `PendingNavigationIntegrationTest`). **프레임 순환/깊이 제한은 P20-02(FRAMES 작업자) 뒤에 확인해야 하므로 P22-09 는 체크하지 않았다.**

### 2026-11-17 · P22-07 JRE 6 실제 실행 기록(조정자, 체크하지 않음)

- 제품 JAR(`build/swingwebpanel.jar`)로 실제 네트워크를 조회했다(헤드리스, 스크래치 프로그램은 저장하지 않음).
  - **JRE 6u45**: `https://example.com/` → TLS 실패(JRE 6 은 TLS 1.0 만, SNI 없음) 뒤 규정대로 **http 재시도**로 `http://example.com/` 를 표시(`Done`, 제목 `Example Domain`, 원문 577자). `http://example.com/` 도 같은 결과. `https://www.wikipedia.org/` → https 실패, http 재시도가 사이트의 https 강제 리디렉션을 만나 다시 실패하여 **`Redirect loop` 오류 화면**(`Error 0`, 진행률 100)으로 끝났다. 요즘 HTTPS 강제 사이트는 JRE 6 에서 열 수 없다.
  - **JRE 8u202**(같은 JAR): `https://example.com/` 는 https 그대로 표시, `https://www.wikipedia.org/` 도 https 로 표시(원문 120,328자, 제목 `Wikipedia`). 즉 최소 대상 JRE 6 과 더 새 JRE 의 차이는 TLS 지원 범위(1.2/SNI)뿐이며 제품 코드는 같다.
  - 오디오: JRE 6 의 Java Sound 가 이 PC 에서 **믹서 0개**를 돌려주므로 `<audio>` 재생은 `playing` 뒤 `error`(코드 3)로 끝난다. 장치 없음 → `error` 이벤트라는 계약대로이며 예외나 정지는 없다. 실제 오디오 장치로 청취한 확인은 하지 못했다.
- 전체 시험은 JRE 6 에서 실행했다(최근 전체 회귀 2330 통과). 그러나 실제 오디오 장치 재생 확인이 없으므로 **P22-07 은 체크하지 않았다**(필요 환경: 오디오 장치가 있는 Windows 와 청취).

### 2026-11-17 · P22-08, P22-11~P22-13 점검(조정자)

- **P22-08**: `sh tools/sourcecheck/run.sh`(기본 경로 전체: src, tests, examples, tools, 문서) **0 위반 / 1727 파일**, `--selftest` OK. 검사 항목은 인코딩, `com.sun`/`sun`/Rhino/`javax.script`/외부 프로세스/JNI/Swing HTML 렌더러, 바이너리·네이티브 파일, Java 6 이후 구문, 영어·한국어 Javadoc, 반복문의 한국어 주석, 기본 인코딩 의존이다. API 수준의 Java 6 호환은 JDK 6u45 컴파일(`-source 1.6 -target 1.6`, 실제 JDK 6 의 rt.jar 기준)과 JRE 6 시험 실행으로 확인했다. 도구 네 개(entitygen, sourcecheck, vogen, webfetch)에 `AGENTS.md`/`README.md` 가 있다.
- **P22-13**: `./build.sh` 로 `build/swingwebpanel.jar`(3.6 MB, javac 1.6.0_45)를 만들어 `JarContentTest`(제품 파일만 포함)가 통과(이전에는 JAR 이 없어 건너뜀)하고, 예제를 JAR 클래스패스로만 실행했다: `java -cp build/swingwebpanel.jar;build/examples.jar org.duckdns.hjow.swingwebpanel.examples.StaticPageExample --smoke` → `smoke OK page=classpath://org/duckdns/hjow/swingwebpanel/examples/pages/index.html renderedHeight=942`(JAR 안의 HTML 과 상대 리소스), `BlankPageExample --smoke` → OK. 외부 라이브러리 없음.
- **P22-11/12**: README 에 CORS/소켓 연결/프록시 한계를 더했고(최소 Java 버전, 빌드/실행, JPanel/JScrollPane, 메서드, 비동기 이동, 상태, SSL 재정의, 다운로드 팝업과 대체 방법, 저장소와 clean, dispose, 비디오/3D/WebGL/WebGPU 미지원은 이미 있었다), 예제 세 개는 `dispose()` 를 보여 주고 소스 점검이 Javadoc 을 확인한다. 영어 README 는 없다.

### 2026-11-17 · P15-12, P22-05 통합 페이지 시험(조정자)

- `IntegratedPageIntegrationTest`(JRE 6, 실제 컴포넌트와 `TestHttpServer`): 외부 CSS/스크립트(`const`, 화살표 함수, Promise, 타이머), 이미지, 오디오 요소, 취소되는 링크와 이동하는 링크, GET 폼, 쿠키를 가진 한 페이지. 확인한 것: 하위 리소스 요청과 User-Agent·쿠키·Referer, `getContent()` 가 수신 원문 그대로, 스크립트 순서(`sync,micro,timer`), 실제 AWT 클릭 세 번이 바꾸는 글자·class·저장소와 그려진 화소(흰색→파랑→초록→파랑), 이미지 화소, 선호 높이(스크롤 범위), preventDefault 링크는 이동·요청 없음, 링크 이동·뒤로(원문 복원)·앞으로·`refresh(true)` 재요청·이력 불변, 폼 GET 이동, JavaScript 끄면 스크립트 정지하고 링크/폼/이미지는 동작, 폐기 뒤 요청 없음. **P15-12, P22-05 체크**(스크롤은 선호 높이와 Scrollable 정책으로 확인했고 사용자 휠 입력은 아니다. P15 상위 항목은 P15-04-b-2 때문에 열려 있다).

### 2026-11-17 · P22-01~P22-04 공개 API 점검(조정자)

- `PublicApiContractIntegrationTest` 8건(공개 메서드만, 실제 컴포넌트와 `TestHttpServer`, JRE 6): 초기값과 잘못된 인수, User-Agent 가 다음 요청부터 서버에 닿음, `setPage` 의 비동기 반환, 스크립트가 문서를 바꿔도 `getContent()` 는 수신 원문, JavaScript 끔/켬(다음 읽기부터), `setContent` 네 MIME(원문 그대로, `about:text`, 이력 복원), `back(n)/forward(n)` 경계(0·음수·부족 시 무동작)와 분기 이력과 복사본, 리디렉션의 이력 항목 하나, `refresh()` 의 캐시 사용과 `refresh(true)` 의 재요청과 이력 불변, 상태/진행률, 하이퍼링크 리스너 등록·제거 반복, clean 이 User-Agent/헤더를 유지, dispose 반복과 폐기 뒤 동작, `addHeaders` 덮어쓰기·UA 제외·CR/LF 거부·복사본, 쿠키 문자열, 저장소 복사본과 컴포넌트 간 공유/분리와 clean. 반복 실행 3회 모두 통과. **P22-01~P22-04 체크**(하이퍼링크 이벤트 통지 자체는 `SwingWebPanelTest`/`PageInputTest`, localStorage 손상 복구는 P16 시험이 근거).
- 관찰한 한계: 리디렉션을 거쳐 받은 페이지는 최종 URL 로 캐시에 저장되지 않아(요청 URL 키) 최종 URL 의 `refresh()` 가 서버에 다시 묻는다. 계약 위반은 아니지만 비효율이다. 후보: `ResourceFetcher` 가 최종 URL 로도 저장.

### 2026-11-17 · P21-05, P21-06 점검(조정자)

- `StaticStateAuditTest`(정적 상태를 가질 수 있는 필드 전부를 검토 목록과 대조, 새 항목이나 낡은 항목은 실패)와 `ThreadCreationAuditTest`(스레드를 만드는 소스 전부가 `setDaemon(true)` 와 `swingwebpanel-` 이름을 가짐)를 추가했고 JRE 6 에서 통과했다. 여기에 `ComponentLeakIntegrationTest`(폐기·clean 한 컴포넌트가 외부 루트 없이 수거됨, 스레드 비누적), `LifecycleAuditIntegrationTest`, P21-01 소유 표를 근거로 **P21-05, P21-06 체크**. `finalize()` 재정의는 제품 코드에 없다. 수거 시점은 보장하지 않는다(P21-07 의 근거 기록 방침 그대로). P21-07(소켓/오디오 라인 수 추적)과 P21-08(계약 대조)은 남았다.

### 2026-11-17 · 사용 한도 도달 직전: P21 점검(P21-02, P21-04 체크), 작업자 3명 중단

- `LifecycleAuditIntegrationTest` 4건(clean 중 늦은 응답/타이머/요청이 화면·원문·저장소를 되살리지 못함, 폴링이 clean·교체·dispose 뒤 멈춤, 3스레드 폭풍 뒤 일관 상태) JRE 6 통과 → **P21-02, P21-04 체크**. `StaticStateAuditTest`(정적 상태 보유 필드 검토 목록, 신규·낡은 항목은 실패)로 P21-05 의 정적 필드 점검을 수행했으나 스레드/타이머 점검과 localStorage 참조 검사를 마치지 못해 **P21-05 는 체크하지 않았다**. 점검 중 `FormBindingsCollections.FILES` 의 약한 키 맵 값이 키/realm 을 붙잡아 페이지가 새는 문제를 약한 값으로 고쳤다.
- 사용 한도 때문에 작업자 OPUS(`worktree-agent-a94b1fd99420a979a`), FRAMES(`worktree-agent-a43282243e908721a`), LAYOUT-F(`worktree-agent-a279d9b13b9f1a150`)를 중단했다. 각 worktree 브랜치에 커밋된 작업만 남아 있으며 미커밋 변경은 해당 worktree 에 그대로 있다(`.claude/worktrees/`). 다음 세션에서 각 브랜치의 `docs/progress/*.md` 와 `git log master..<브랜치>` 로 상태를 확인하고 이어서 맡기거나 병합한다. 마지막 병합 상태 전체 회귀 2330 통과(커밋 `51da8ed` 시점).

### 2026-11-17 · CANVAS-A·DOMAPI-B 병합, P20-08-c 소켓 HTTP 연결과 CORS 사전 요청(P20-08 체크)

- **CANVAS-A**(`5344452`~`96443bf`, 201~208) 병합: Canvas 2D(P20-05). 병합한 HEAD 전체 회귀 **2223 통과 / 실패 0 / 건너뜀 2**(스냅샷 `canvasmerge`). P20-05 를 `P20-05-a`(본문의 요구 전부, 체크)와 `P20-05-b`(OffscreenCanvas·ImageBitmap·filter·텍스트 확장 속성·`crossorigin` 이미지의 `Origin`, 미완료)로 나누어 a 만 체크했다. 실제 Swing 창 확인은 P22-10.
- **DOMAPI-B**(`3599d2e`~`be01ecd`, 301~306) 병합(fast-forward): 구조화 복제, history 상태(P20-07), Range/Selection/NodeIterator/TreeWalker(P20-03), DOMParser/XMLSerializer(P20-04), 메시징(`P20-09-a`). **P20-04, P20-07 체크.** P20-03 은 화면 좌표가 요소 단위 근사이고 화면 선택은 P11-08 이라 체크하지 않았다. P20-09 는 `P20-09-a`(체크)와 `P20-09-b`(Worker 등)로 나누었다. 작업자의 보고가 반복 전달되어 `TaskStop` 으로 끝냈다(작업은 모두 병합됨).
- **P20-08-c(조정자, 체크)**: JRE 의 `HttpURLConnection` 은 `Origin`/`Access-Control-Request-*` 같은 제한 요청 헤더를 조용히 버리고 `PATCH` 를 거부한다(1.6.0_45 에서 확인). 그래서 `net` 에 소켓 기반 HTTP/1.1 클라이언트를 만들었다.
  - `SocketHttpClient`: `Socket`/`SSLSocket` 위의 요청 하나(Connection: close). 모든 헤더·메서드 토큰 허용, CR/LF 주입 거부, 응답 머리 크기 제한, content-length/chunked/연결 종료 경계, HEAD/204/304 는 본문 없음, 짧은 본문은 `EOFException`, 어느 스레드에서나 `disconnect()`. TLS 는 일반 소켓 위에 `createSocket(plain, host, port, true)` 로 씌운다(SNI 는 JRE 가 지원할 때 보냄).
  - `SocketHttpURLConnection`/`SocketHttpsURLConnection`: 위를 `HttpURLConnection`/`HttpsURLConnection` API 로 감싼다. `HttpFetcher` 의 쿠키·리디렉션·압축·제한·취소와 **SSL 확장 지점(`configureSsl(HttpsURLConnection)`)** 이 그대로 동작한다(훅이 `setSSLSocketFactory`/`setHostnameVerifier` 를 호출하면 연결 시점에 적용). 인증서 사슬은 JRE 가 기본 신뢰 저장소로 확인하고 호스트 이름은 `HostnameMatcher`(RFC 2818: subjectAltName 우선, CN 대체, 와일드카드는 가장 왼쪽 한 레이블)가 확인한다. 연결의 검증기가 받아들이면 통과하지만 JVM 의 기본 검증기는 무시하여 JVM 전역 상태를 쓰지 않는다. 이름 불일치는 `SSLPeerUnverifiedException`(TLS 실패이므로 http 재시도 대상).
  - `HttpFetcher`: `Origin` 을 싣는 요청(CORS 목적의 교차 오리진 요청, 시작한 오리진이 있는 POST/PUT/DELETE)은 JVM 프록시(`ProxySelector`)가 적용되지 않는 한 소켓 연결로 보낸다. 안전 목록에 없는 메서드나 **페이지가 쓴 헤더**(`ResourceRequest.setCorsAuthorHeaders`; 컴포넌트의 추가 헤더는 사전 요청을 일으키지 않는다)가 있는 교차 오리진 요청은 먼저 `OPTIONS` 사전 요청(쿠키 없음, `Origin`, `Access-Control-Request-Method`, 정렬한 소문자 `Access-Control-Request-Headers`, Referer)을 보내고 `OriginPolicy.checkPreflight`(2xx, `Access-Control-Allow-Origin/Credentials` 가 본 요청과 같은 규칙, 메서드/헤더 허용 목록, `*` 는 자격 증명이 없을 때만 모든 것을, 단 `Authorization` 은 이름을 적어야 함)로 허락을 확인한다. 허락은 `Access-Control-Max-Age`(기본 5초, 최대 600초, 최대 256개)만큼 오리진·URL·자격 증명별로 다시 쓰고, 리디렉션 구간마다 다시 확인한다. 거부는 `FailureKind.CORS` 이며 본 요청은 보내지 않는다. 사전 요청의 연결 실패는 해당 종류(예: CONNECT)이고 https 실패는 http 재시도 대상이다.
  - `core.PageWebRequests`: "사전 요청 미지원" 오류를 없애고 페이지의 작성자 헤더를 요청에 실어 보낸다.
  - 검증(JDK 6u45, 실제 소켓): `SocketHttpClientTest` 19건(제한 헤더, 임의 메서드, POST 본문 길이, 응답 헤더, chunked/닫힐 때까지/길이 본문, HEAD, 오류 본문, 잘림, 헤더 주입 거부, 취소, 연결 실패/읽기 시간 초과, https 신뢰/불신/이름 불일치/연결 검증기, 와일드카드 규칙, 시험 인증서, `HttpFetcher` 의 POST Origin·SSL 훅·TLS 실패 시 http 재시도), `CorsPreflightTest` 9건(허용 PUT, 페이지 헤더 공지와 거부, 거부 4종, 자격 증명, 와일드카드와 Authorization, max-age 재사용, 사전 요청이 필요 없는 요청, 리디렉션 구간, 취소와 서버 다운), `WebRequestApiTest` 15건(페이지의 fetch/XHR 가 JSON POST·사용자 지정 헤더·PUT·DELETE 를 사전 요청 뒤 보내고 거부 서버는 `TypeError`), `HttpFetcherTest.testRefererOriginAndCacheHeaders` 의 건너뜀 해제. `net` 전체 137건 통과(`SocketHttpClientTest` 20건: gzip·chunked 응답과 POST 리디렉션 시험 추가). 병합한 코드 전체(CANVAS-A + DOMAPI-B + P20-08-c) 회귀(스냅샷 `p2008c`): **2330 통과 / 실패 0 / 건너뜀 1**(제품 JAR 미빌드). `tools/sourcecheck` 0 위반.
  - 한계: JVM 프록시가 적용되면 JRE 연결을 써서 `Origin` 이 사라진다(소켓 클라이언트는 프록시를 쓰지 못함). 이미지·스타일시트 요청은 `Origin` 을 싣지 않으므로 `Origin` 이 있어야 `Access-Control-Allow-Origin` 을 주는 서버의 `crossorigin` 이미지는 캔버스를 오염시킨다(P20-05-b). 불투명 오리진(`about:blank`/`setContent`)의 요청은 `Origin: null` 을 싣지만 응답이 `null` 이나 `*` 를 허용해도 기존 규칙(`corsAllows`)이 거부한다.

### 2026-11-17 · FORMS-B·LAYOUT-E 병합, 폼 제출 연결(P11-05/06/07, P15-10 체크), P10-03 체크

- **FORMS-B**(커밋 `09d1cfd`~`599dd83`, master 직접): 폼 컨트롤의 고유 크기·기준선·UA 스타일·그리기(체크박스/라디오/버튼/select 드롭다운·리스트박스/파일/진행/미터/슬라이더/색/fieldset+legend), 텍스트 필드·textarea 의 Swing 편집기(포커스 때 컨트롤 위에 나타나 텍스트/선택/`input`/`change`/조합 이벤트를 양방향 동기화),
  Enter 제출, 검증 말풍선, 파일 선택(`JFileChooser` 훅). 새 protected 확장점 `SwingWebPanel.submitForm`, `chooseUploadFiles`. 보고의 시험(50건)은 HEAD 전체에서 통과했다. 한계 13개는 `docs/progress/forms-b.md`와 FEATURE_MATRIX HTML-10(편집기는 항상 맨 위, keydown `preventDefault` 로 삽입을 막지 못함, 날짜/숫자 UI 없음 등). **실제 키보드·한글 IME·파일/색 대화상자·Tab 이동·클립보드는 확인하지 않았다.**
- **조정자 연결**(`9c632f8`, 035): `BrowserSession implements FormSubmitSink`(`submit` → `submitForm`). 시험 `core/FormSubmitWiringTest` 3건: 스크립트의 `requestSubmit()` 이 폼 호스트→세션을 거쳐 POST, **JavaScript 를 끈 채 제출 단추를 AWT 로 클릭하면 폼이 GET 으로 이동**, 인라인 핸들러는 JS 를 끄면 실행되지 않고 다시 켜도 멈춘 페이지는 되살아나지 않으며 다음 새로고침부터 실행된다.
  이로써 **P11-05, P11-06, P11-07, P15-10 체크**(자동 검증 기준. P11-02(IME), P11-08, P11-10 은 실제 입력 확인이 필요해 열려 있다).
- 시험 도구 결함 수정(`e7f67ea`, 036): `PageFixture.ManualScheduler` 의 `PriorityQueue` 가 플레이어/가져오기 스레드의 `post` 와 시험 스레드의 `advance` 로 경쟁해 `MediaElementsTest.testPagesWithoutServices` 가 드물게 NPE(FORMS-B 의 clean-HEAD 실행에서 1회). 잠금을 넣었고 `js.host` 113건을 두 번 연속 통과했다.
- **LAYOUT-E 병합**(worktree 브랜치 → master fast-forward, 커밋 `f763c54`(101) `be78a04`(102) `8a094b9`(103)): 보고를 master(FORMS-B 포함) 위로 rebase(충돌은 `render/DisplayListBuilder.border` 한 곳: 둥근 border 와 fieldset legend 갈래를 합침; 둥근 모서리와 legend 가 함께일 때는 둥근 고리를 우선)한 뒤 **전체 2165건 통과/실패 0/건너뜀 2**로 재검증했다.
  P10-03-e(`text-orientation: mixed/upright/sideways`, `text-combine-upright`, 표 생성 도구 `tools/vogen`, 한글 음절 줄바꿈 기회 추가로 가로 한국어 줄바꿈도 바뀜), P10-04-a~e(둥근 모서리, 그림자, 다중 배경, 그라디언트, 카운터/`::before/::after/::first-letter/::marker`) 구현·검증. **P10-03-e, P10-03 체크.** P10-04 는 하위 `P10-04-f`(`::first-line`, 이미지 늦게 도착 시 컴포넌트 수준 확인)가 남아 상위를 체크하지 않았다.
  FEATURE_MATRIX CSS-11/12/16/23/42 를 갱신했다. 워크트리 운영 메모: 별도 worktree 브랜치는 끝날 때 작업자가 master 위로 rebase 하고, 조정자는 공유 트리가 깨끗할 때(`git diff` 가 비고 CRLF 만 달라 보이는 파일은 `git checkout -- <경로>`)만 병합한다. `.claude/` 를 `.gitignore` 에 추가했다.
- 진행 중: CANVAS-A(Canvas 2D, 브랜치 커밋 번호 201~), DOMAPI-B(structured clone, `history.pushState`, Range/Selection, DOMParser, 브랜치 301~).

### 2026-11-17 · P15-08-c-2(`<a download>`), MEDIA-PLAY 보고 반영, P18-05 체크

- 커밋 `f42f9fb`(026). `PageInput.followLink` 가 `download` 속성이 있는 **같은 오리진** 링크를 `BrowserSession.downloadFromPage(url, name)` 으로 보낸다(다른 오리진은 속성을 무시하고 일반 이동). `NavigationRequest.getDownloadName()`, `DownloadRequiredException.Reason.LINK_DOWNLOAD`,
  `NetworkPageLoader` 가 상태 400 미만의 응답을 형식과 관계없이 다운로드로 판정(오류 응답은 오류 페이지), 속성 값은 서버가 파일 이름을 주지 않았을 때만 제안 이름(`attachment; filename=` 로 합성). 시험 `core/LinkDownloadIntegrationTest` 3건(실제 컴포넌트·HTTP·AWT 클릭).
  P15-08-c-2 는 폼 GET/POST(`FormNavigationIntegrationTest`)와 함께 근거가 갖춰졌으나, 컴포넌트의 실제 `FormHost` 설치(FORMS-B)가 남아 상위 P15-08-c 와 P15-08 은 체크하지 않았다.
- MEDIA-PLAY(오디오 재생) 보고를 **HEAD 스냅샷 전체(JDK 6u45, 2054건 통과/실패 0/건너뜀 2)**로 재검증했다(미디어 시험 43건 포함: `MediaPlayerTest` 17, `MediaElementsTest` 20, `AudioIntegrationTest` 6). 구현: `media/playback/**`(블록 디코딩 `MediaPlayer`, `AudioOutput`/Java Sound), `js/host/MediaElements`·`MediaBindings`,
  `SwingWebPanel.createAudioOutputFactory()`(protected), 미디어 요청 서비스. FEATURE_MATRIX AUD-10/HEI-08/WEB-09/VID-01/VID-02 갱신. **P18-05 체크**(img/picture/source/srcset/sizes 선택, 이벤트·크기, 오디오 `source` 목록 선택; 뷰포트 변화에 따른 srcset 재선택은 없음).
  **P18-08/09 는 체크하지 않았다**: 실제 장치로 소리를 듣지 못했고(가짜 출력으로만 검증), `controls` 막대의 입력/동적 그리기와 비디오의 "미지원" 화면 문구가 레이아웃/그리기 쪽에 남았다. 그 요청(막대 인터페이스, `controls` 없는 audio 의 공간)은 `docs/progress/media-play.md` 의 "조정자 요청"에 있고 `layout/render` 가 비는 시점에 처리한다.
  `docs/progress/media-play.md` 의 알려진 한계: `playbackRate` 는 1.0 만, JavaScript 를 끈 페이지의 미디어 동작 없음, 리소스를 통째로 받음(16 MiB), 요소당 데몬 스레드 하나, 트랙 미지원.

### 2026-11-17 · P11-06/P19-07 폼 제출의 이동 연결, P19 완료, 작업자 보고 반영(그리드·폼)

- 커밋 `6fe8192`(023). 새 클래스 `core.PostData`(콘텐츠 타입·본문 4 MiB 까지·참조 주소), `core.ResubmitConfirmer`; `PageSnapshot.getPost()/withPost`, `NavigationRequest.getPost()/isDownload()`, `BrowserSession.submitForm(FormSubmission)`(GET 은 쿼리가 붙은 일반 이동, POST 는 http/https 만, 링크와 같은 이동 정책),
  `NetworkPageLoader`(POST 전송·Referer, 이력 이동은 저장 원문으로 복원·리디렉션을 거치면 일반 페이지), `refresh` 는 폼이 만든 페이지에서 `SwingWebPanel.confirmResubmit`(protected, 기본 확인 대화상자·헤드리스는 아니오)에 물은 뒤 같은 본문으로 다시 보내며 항목을 교체, `DownloadRequest/DownloadTask` 는 POST 응답 저장 때(확인 뒤) 본문을 다시 보낸다.
  정책 전문은 `docs/API_CONTRACT.md` 5.8. 시험 `core/FormNavigationIntegrationTest` 5건(실제 컴포넌트·HTTP: GET 쿼리 인코딩(한글·`&`·`+`), POST 본문/Content-Type/Referer, 이력 이동이 폼을 다시 보내지 않음, 새로고침 확인(아니오/예, 항목 불변), multipart, POST→303 은 일반 페이지, 클래스패스 대상 차단, 첨부 응답 저장 확인).
  JDK 6u45 스냅샷(`build/snap-formnav`) 전체 1736건 통과/실패 0/건너뜀 2(Origin 헤더, 제품 JAR). 폼 호스트는 아직 시험용이다: 컴포넌트의 `FormHost` 설치(`FormSubmitSink` → `BrowserSession.submitForm`)는 FORMS-B 보고 뒤에 연결한다.
- **P19-01/02/07/09/10 체크 → P19 전 항목 완료.** 근거: 이력 항목이 URL/원문/MIME/기준 주소/POST 정보를 보관(`PageSnapshot`), 뒤/앞/새 이동/리디렉션/프래그먼트/폼 전송/오류 페이지의 이력 위치(`HistoryContentIntegrationTest`, `ScriptNavigationTest`, `FormNavigationIntegrationTest`, `NetworkIntegrationTest`),
  POST 정책 명시·구현, 지연/끊긴 응답과 연속 이동(`PendingNavigationIntegrationTest`), 모든 콘텐츠 종류의 뒤/앞/새로고침과 진행률(`HistoryContentIntegrationTest`, `LoadProgressIntegrationTest`). 한계: 폼 제출에는 `Origin` 헤더가 없다(JRE 6 제약, P20-08-c), `target` 은 무시, POST 응답을 저장하려면 폼을 한 번 더 보내야 한다(확인 필요).
- 작업자 보고 반영(모두 모델 출력이므로 HEAD 스냅샷 전체로 재검증): LAYOUT-D(그리드): 전체 1728건 중 실패 2건이 폼 쪽 기대값(아래)뿐이었고 그리드 시험은 모두 통과. P10-03-a~d 하위 항목을 AGENTS.md 에 추가하고 d 까지 체크, **P10-03-e(text-orientation upright/mixed)를 새로 두었으며 상위 P10-03 은 체크하지 않았다.**
  FORMS-A: 조정자 요청 4건 반영(`SelectorTest` `:valid` 기대값, `DomBindingTest` `input.type`, `SelectorMatcher` `:in-range/:out-of-range` 연결(시험 추가), `ElementExtras` 의 option `text` 덮어쓰기 제거) 후 css/js/dom 시험 통과(`141264f`). FEATURE_MATRIX HTML-10/EVT-07/HEI-04 는 "부분 구현"(DOM·검증·직렬화·JS 검증, 컨트롤 그리기·편집·파일 선택기·검증 말풍선은 FORMS-B).
- 병렬 작업자(진행 중): MEDIA-PLAY(오디오 재생·미디어 요소 DOM, 공유 트리), FORMS-B(폼 컨트롤 그리기·편집 오버레이·파일 선택기, 공유 트리, `layout/render` 소유), LAYOUT-E(P10-03-e, P10-04; **별도 worktree 브랜치**, 커밋 번호 101~ 사용, 끝나면 master 위로 rebase 후 조정자가 병합).

### 2026-11-17 · P19-05 캐시 계층 문서·시험, P21 수명 시험(누수·스레드)

- 커밋 `96385fa`(017), `ae4925f`(014). `docs/ARCHITECTURE.md` 마지막 절에 캐시 계층 표(수신 응답/디코딩 리소스/배치/글꼴: 범위·용량·제거 정책)와 확정 뒤 진행률 구조를 기록했다. 시험: `PageResourcesTest` +2건(활동 카운터는 실패도 끝난 것으로 세고 같은 주소는 한 번만 시작, 256 항목 한도 초과는 곧바로 실패하고 세지 않으며 `close()` 가 로딩 중이던 것을 끝난 것으로 셈),
  `PageReleaseIntegrationTest`(컴포넌트를 살려 둔 채 페이지만 교체해도 이전 페이지의 표현 상태와 DOM 이 약한 참조에서 지워짐 — 이력에는 이전 항목이 남아 있음). **P19-05 체크.**
- P21 근거 시험 `ComponentLeakIntegrationTest`(실제 컴포넌트 9개를 스크립트(interval/timeout/Promise/리스너/XHR)·`@import` CSS·이미지·두 저장소와 함께 쓰고 `clean()`+`dispose()` → 모두 수거됨, 놀고 있는 스레드가 끝난 뒤 라이브러리 스레드 6개 이하; `clean()` 만 한 컴포넌트도 수거됨). 결함은 발견되지 않았다.
  P21-01(소유 목록 표)·P21-03/04(Mouse/Key/Focus 리스너 제거, 반복 호출)·P21-07(소켓, 오디오 라인)은 남아 있어 P21 항목은 체크하지 않았다.
- 검토 메모(폼 작업자 보고 뒤 확인): `js/dom/FormBindingsCollections.FILES` 가 `WeakHashMap<FileEntry, JsObject>` 인데 값 `JsObject` 가 키를 강하게 가리키면 키가 수거되지 않는다(파일 선택이 있는 페이지만 해당).

### 2026-11-17 · P16-10 저장소 최종 검증(P16 완료)

- 새 시험 `StorageComponentIntegrationTest` 2건(실제 컴포넌트 3개·HTTP 서버 2개·스크립트): sessionStorage 는 컴포넌트에 남고 두 번째 이동에도 유지, localStorage 는 같은 오리진에서 공유되고 다른 오리진(포트)과 분리, 변경한 문서에는 `storage` 이벤트가 오지 않고 같은 오리진의 다른 문서가 정확히 한 번 받으며 다른 오리진의 변경은 이벤트가 없음,
  `getLocalStorage()` 가 모든 오리진을 나열, `clean()` 이 공유 localStorage 를 모든 컴포넌트에서 비우고 다른 컴포넌트의 sessionStorage 는 유지, 스크립트의 쿼터 초과는 `QuotaExceededError` 로 들어가지 않는 항목에서 던져지고 앞서 저장한 항목은 유지(JDK 6u45 통과).
  P16-10 의 나머지(파일 외부 삭제·손상·동시 쓰기·용량·다른 프로세스 파일 분리·수거 가능성)는 기존 `LocalStorageManagerTest`/`StorageIntegrationTest`/`SessionStorageTest` 가 이미 확인한다. 이로써 P16-01~10 이 모두 체크되어 P16 완료. 실제 컴포넌트의 GC 수거 확인은 P21-07 에서 한다.
- 참고: 시험 서버의 URL 호스트는 `localhost` 이다(오리진 비교 시 `127.0.0.1` 이 아님).

### 2026-11-17 · P19-08(확정 뒤 진행률 통합), P19-09/10 검증 시험, 이전 페이지의 늦은 보고 결함 수정

- 커밋 `355c98d`, `585a6c0`(009, 010), 시험만 `c8cb8db`(P19-10), `293f110`(P19-09). 번호 `005`/`008` 은 작업자 커밋과 겹쳤다(내 `005` 는 `006` 으로 고쳤다. 작업자 쪽 중복은 역사를 고치지 않았다).
- 구조: `PageResources` 가 시작/끝난 가져오기 수를 센다(`activity()`, 실패도 끝난 것으로 셈). `PageView.State` 가 배치할 때마다 `BrowserSession.pageLoadProgress(snapshot, finished, started, scriptsDone)` 로 보고하고,
  세션은 확정 때(`commit`) 스타일시트/이미지/스크립트가 남을 수 있는 문서(뷰가 붙은 `HtmlPageDocument`)라면 "Done" 대신 `Loading resources (0/0)` 50 에서 시작해 `Loading resources (n/m)` 50~94 로 가고,
  리소스와 스크립트가 모두 끝나면 `Done` 100 이 된다(오류 페이지는 확정 때 `Error N` 100). 스크립트 쪽은 `HostEnvironment.hasPendingResources()/pageLoaded()` 를 통해 window `load` 가 시작한 스타일시트·이미지(성공이든 실패든 끝날 때까지)를 기다리게 했고
  (`PageScripts.maybeFinishLoad`), 리소스가 끝나면 `PageScripts.resourcesChanged()` 가 문서 큐에 확인 작업을 올린다. JavaScript 를 끄거나 페이지가 닫히면 스크립트를 기다리지 않는다(`PageRuntime.isLoadComplete`).
- **발견·수정한 결함**: 이전 페이지의 늦은 로딩 보고(스타일시트/이미지 완료)가 이미 시작된 새 이동의 `Loading <url>`/0 을 `Done`/100 으로 덮어써 `NetworkIntegrationTest` 2건이 실패했다(전체 회귀에서 발견). 새 이동이 진행 중(`nav.currentId() != confirmedRequestId`)이면 보고를 무시하도록 고쳤고, 시험(`testResourcesOfTheOldPageDoNotTouchAPendingNavigation`)을 추가했다.
- 시험: `core/LoadProgressIntegrationTest` 6건(느린 스타일시트가 load 와 진행률을 붙잡음·진행률 단조 증가, 느린/실패 이미지, 스크립트 없는 페이지의 배치가 시작한 이미지, 오류·교체 페이지, 이전 페이지 리소스가 진행 중인 이동을 건드리지 않음, 본문 진행률 길이 선언 1~50/미선언 -1),
  `HistoryContentIntegrationTest` 2건(P19-10: setContent 4종·HTTP no-store/404/500·classpath 성공/404·FTP 목록/파일·연결 실패의 뒤로/앞으로/새로고침, 새로고침이 항목을 더하지 않음, 저장 원문 페이지의 새로고침은 네트워크를 쓰지 않음),
  `PendingNavigationIntegrationTest` 5건(P19-09: 늦은 응답/끊긴 응답/새로고침/연속 이동/clean 이 최신 페이지의 URL·원문·이력·상태·진행률을 바꾸지 않음). JDK 6u45 스냅샷(`build/snap-prog3`)에서 js/core/render/root/content/download 전체 1052건 통과/실패 0/건너뜀 1(제품 JAR 미빌드).
- 한계: 첫 배치 뒤에 발견되는 리소스(스크립트가 나중에 만드는 이미지 등)는 이미 `Done` 이 된 페이지의 진행률을 되돌리지 않는다. 프레임(P20-02), 오디오(P18-08)는 아직 진행률/`load` 대기에 포함되지 않는다(P15-04-b-2 의 나머지). CSS 배경 이미지 등 배치가 찾는 리소스는 JavaScript 가 켜진 페이지의 window `load` 를 늦추지 못한다(`load` 가 첫 배치보다 먼저 발생할 수 있음).
  Windows 에서 연결 거부 응답이 회당 약 2.4초 걸려 `HistoryContentIntegrationTest` 가 느리다(환경 지연). P19-08 을 체크했다. P19-01/02/05/07/10 은 폼 전송(POST)·디코딩/레이아웃 캐시가 남아 체크하지 않았다.
- 협업 메모: 작업자가 공유 파일(`HostEnvironment.java`)을 같은 시간에 고쳐 스냅샷이 깨졌다. 내 부분만 시험·커밋하려고 `git show HEAD:경로` 에 내 변경만 적용한 사본을 `snaptest.sh` 의 `<스냅샷경로>=<원본>` 형식으로 넣고, 커밋은 `git update-index --add --cacheinfo` 로 내 사본만 인덱스에 올린 뒤 경로 없이 `git commit` 했다.

### 2026-11-17 · P18-05-b(img 로딩) 검증·커밋, P18-04 체크, FEATURE_MATRIX 미디어 행 갱신

- 커밋 `9930426`(20261117-002). 인수인계 (A)의 미검증 코드를 컴파일·시험했다. 첫 실행에서 `ImageLoadsTest.testNewImageAndDecode` 1건이 실패했다: `PageScripts.fireImageEvent` 가 락·작업 한도·마이크로태스크 체크포인트 없이 `dispatchEvent` 만 불러서
  `load` 핸들러/`decode()` 가 만든 Promise 작업이 실행되지 않았다. 같은 클래스의 `fire(target, event)`(페이지 락, `beginTask/endTask`, `runJobs`, MutationObserver 전달)를 쓰도록 고쳤다.
- 새 통합 시험 `core/ImageLoadIntegrationTest`(실제 컴포넌트·HTTP, 2건): 느린 이미지에서 `DOMContentLoaded`/페이지 확정은 기다리지 않고 window `load` 는 이미지 `load` 이벤트 뒤에 오며, 레이아웃과 이벤트용 로드가 요청 1회를 공유(`server.count == 1`); 없는 파일(404)/이미지가 아닌 바이트는 `error` 를 내고 `load` 를 영원히 붙잡지 않는다.
- 검증(JDK 6u45, 스냅샷 `build/snap-img3`, 소유 파일 + git HEAD): `js.host` 90건 통과/실패 0, 통합 2건, js/core/render/root/content/download 전체 1040건 통과/실패 0/건너뜀 1(제품 JAR 미빌드, 기존 사유). sourcecheck 0 위반.
- 한계: 뷰포트 변경 시 srcset 재선택 없음. 이미지의 `loading=lazy`, `crossorigin`, `referrerpolicy`, `fetchpriority` 미반영. P18-05 상위 항목은 오디오 `source` 선택(P18-05-c)이 남아 체크하지 않았고 P15-04-b-2 는 CSS/프레임 대기가 남아 체크하지 않았다.
- 문서: FEATURE_MATRIX IMG-07(SVG 검증 완료+한계), IMG-09(AVIF 부분 구현: 인트라만), AUD-04/05(MP3, AAC 검증 완료: 시험용 인코더 기준), AUD-09(Vorbis 트랙만), HEI-03(HTMLImageElement 부분)을 작업자 보고대로 갱신했고 AGENTS.md 의 P18-04 를 체크했다
  (근거: `docs/progress/media-svg-avif.md` 의 Chrome 156 비교 사례 151개와 63건 시험). 결정이 필요한 것: AVIF 시험 자료 생성 스크립트가 Python(`tests/resources/media/avif/generation/*.py`)이다 — `tools/` 의 "Java 6 도구" 규칙의 대상은 아니라고 보고 두었으며, 원치 않으면 Java 로 바꾸거나 삭제한다.

### 2026-11-16 · P20-08-a/b · 비동기 웹 요청 API(WEBAPI 작업자 보고 처리)

- 커밋 `903700f`, `bcb4a22`(WEBAPI 작업자). 상세와 규격 조회 기록은 `docs/progress/webapi.md`. XHR/fetch/AbortController/FormData/Blob/File/FileReader/URL/URLSearchParams/TextEncoder/TextDecoder와 서비스 계층 구현, JDK 6u45 `js.host.web` 36건·`WebRequestApiTest` 15건 통과.
- 조정자 처리: `PageScriptsTest.testNavigatorAndGlobals` 의 `XMLHttpRequest` 기대값을 `function` 으로 고쳤고(P11 커밋에 포함), FEATURE_MATRIX DOM-12/WEB-06/WEB-07/WEB-12 와 ARCHITECTURE 를 갱신했다. 전체 스냅샷 1754 통과/실패 1(위 기대값, 수정 후 `PageScriptsTest` 18건 통과)/건너뜀 2(JRE 6 Origin 제한, 제품 JAR 미빌드).
- 미완료: P20-08-c(교차 오리진 사전 요청과 `Origin` 헤더 — 소켓 기반 HTTP 클라이언트 필요)가 남아 P20-08 상위 항목은 체크하지 않았다. `net.OriginPolicy` Javadoc 의 "preflight 는 P20-08 에서" 문구는 "JRE 6 제약으로 P20-08-c" 로 고쳐야 한다(net 소유 파일). `FormData(form)` 이 컨트롤 상태를 읽는 연결은 P11-05 이후.

### 2026-11-16 · P11-01~04(일부) · DOM UI 이벤트, 마우스/키보드/포커스 입력과 :hover/:active/:focus 상태

- 변경 파일: `AGENTS.md`, `dom/{UiEvent,MouseEvent,WheelEvent,KeyboardEvent,FocusEvent,InputEvent,CompositionEvent,FocusManager}.java`(신규), `dom/Document.java`, `js/dom/{DomInterfaces,DomBridge,MemberInstaller,DocumentExtras}.java`, `js/host/ElementExtras.java`, `core/{PageInput,PageKeyboard,KeyNames,PagePresentation,HtmlPageDocument}.java`, `SwingWebPanel.java`, 시험 4종(`UiEventBindingTest`, `DomMouseEventTest`, `KeyboardFocusTest`, `PageScriptsTest.testFocusApi`), 문서.
- DOM: UIEvent/MouseEvent/WheelEvent/KeyboardEvent/FocusEvent/InputEvent/CompositionEvent가 생성자(옵션 사전 포함)·멤버·`document.createEvent`·인터페이스 사슬로 스크립트에 노출된다. 인터페이스 상수(`Event.NONE`, `KeyboardEvent.DOM_KEY_LOCATION_LEFT` 등)가 생성자를 교체한 인터페이스에서 사라지던 기존 결함도 고쳤다(`DomBridge.setConstructor`가 상수를 새 생성자에 복사). `element.click()`은 MouseEvent를 보낸다.
- 마우스: `PageInput`이 AWT 포인터를 신뢰 DOM 이벤트로 바꾼다 — mousedown/mouseup/click/dblclick/auxclick/contextmenu/mousemove, 요소가 바뀔 때 mouseout→mouseleave(안쪽부터)→mouseover→mouseenter(바깥쪽부터), wheel(휠은 호스트 스크롤 창에도 그대로 전달). 좌표는 client(스크롤 반영)/page/offset(맞은 상자의 border 안쪽 기준)/screen, `buttons`는 눌린 버튼 비트마스크. 클릭의 기본 동작(링크)은 `followLink`로 분리해 키보드 Enter도 같은 경로를 쓴다.
- 포커스/키보드: `dom.FocusManager`가 포커스 가능 요소 판정(tabindex, href 링크, 사용 가능한 폼 컨트롤, hidden/disabled/fieldset 제외), Tab 순서(양수 tabindex 먼저), 이벤트 순서(blur→focusout→focus→focusin, relatedTarget)를 담당한다. `PageKeyboard`가 keydown/keypress/keyup(key/code/keyCode/location/repeat/보조 키), Tab/Shift+Tab 이동(마지막 요소 뒤에서는 컴포넌트를 떠나 호스트의 다음 컴포넌트로), 링크/단추의 Enter, 단추의 Space(keyup), 컴포넌트의 포커스 획득/상실을 처리한다. 클릭은 가장 가까운 포커스 가능 요소에 포커스를 주고 일반 영역에서는 거둔다(mousedown 취소 시 이동 없음). `focus()/blur()/document.activeElement/hasFocus()`가 동작한다.
- 스타일 상태: `PagePresentation`이 `SimpleElementState`를 스타일 리졸버에 연결하여 `:hover`, `:active`, `:focus`, `:target`(프래그먼트 이동)이 레이아웃에 반영된다.
- 검증(JDK 6u45, 스냅샷 `build/snap-kbd`): `DomMouseEventTest` 3건·`KeyboardFocusTest` 5건(실제 AWT MouseEvent/KeyEvent/FocusEvent 리스너 호출: 이벤트 순서와 값, Tab 순서·Shift+Tab, 취소, Enter, 클릭 포커스, 컴포넌트 포커스, 레이아웃 상자 크기로 확인한 :hover/:active/:focus)·`UiEventBindingTest` 5건·`PageScriptsTest.testFocusApi` 통과. 이 시험들 외 전체 묶음은 아래 확인 절차로 다시 실행한다.
- 미완료: EVT-04의 입력기 조합 중 키와 배열별 code, EVT-05의 input/change/composition 이벤트 발생(P11-05/P11-08 편집 컨트롤 이후), 창의 focus/blur 이벤트, 키 입력으로 `:focus-visible`/`:focus-within` 구분(`:focus-visible`은 항상 true), 단추 Space의 keydown 활성화 표시. P11-01/P11-02 체크박스는 편집 컨트롤·IME 연결 뒤에 체크한다. P11-03/P11-04는 완료로 체크했다.

### 2026-11-16 · P10-01/P10-02(LAYOUT-C 작업자 결과 반영)와 P11-09 다운로드 팝업의 컴포넌트 연결

- 변경 파일: `AGENTS.md`, `SwingWebPanel.java`, `core/BrowserSession.java`(setStatusMessage), `core/PageInput.java`(scroll 보정 히트 테스트), `DownloadIntegrationTest.java`(신규), `NetworkIntegrationTest.java`, 문서. 레이아웃 구현(`layout/**`, `render/**`)은 LAYOUT-C 작업자가 commit 118·124·131·132에서 했다(`docs/progress/layout-c.md`).
- 레이아웃(작업자 보고, 아래 확인 포함): float/clear/relative/absolute/fixed/쌓임 문맥/자르기/히트 테스트(P10-01)와 표(P10-02)를 구현했고 layout·render 시험 153건을 JRE 6에서 통과했다. 내가 snaptest로 core까지 합친 전체 묶음(js/core/content/dom/html/css/net/storage/download/layout/render/root)을 다시 돌려 1406 통과/실패 0/건너뜀 2를 확인했다. 표의 `visibility:collapse`·퍼센트 height는 미구현으로 기능 표에 남겼다.
- 작업자 요청 반영: `PageInput`이 `page.hitTestDocument(x,y)` 대신 뷰포트 스크롤을 반영한 `hitTest`를 호출하므로 스크롤된 페이지에서도 `position:fixed` 상자가 그려진 곳에서 맞는다.
- 다운로드: `SwingWebPanel`이 `SwingDownloadHandler`를 세션에 설치한다(컴포넌트의 요청 계층·쿠키를 공유). protected 확장 지점 `createDownloadPopup(DownloadRequest, DownloadControl)`(기본: 부모가 컴포넌트의 창인 비모달 `SwingDownloadDialog`)와 `getDownloadDirectory()`(기본 null=사용자의 Downloads)를 추가했다. `clean()`은 진행 중인 다운로드를 취소하고 팝업을 닫으며 `dispose()`는 관리자를 폐기한다. 상태 문구는 진행률을 바꾸지 않는 `BrowserSession.setStatusMessage`로 나간다.
- 검증(JDK 6u45): `DownloadIntegrationTest` 2건(실제 컴포넌트·HTTP: 첨부 파일과 보여 줄 수 없는 형식이 각각 팝업을 열고 호스트가 고른 디렉터리에 올바른 내용(5000바이트 비교)으로 저장되며 페이지/주소/이력/원문/진행률/부분 파일이 그대로, `clean()`이 진행 중인 전송의 팝업을 닫고 아무것도 저장하지 않음)과 기존 `NetworkIntegrationTest`의 핸들러 없는 다운로드 시험(세션 수준으로 옮김) 통과.
- 주의(발견·수정): 컴포넌트에 핸들러가 생기면서 핸들러를 따로 지정하지 않은 시험이 실제 `~/Downloads`에 `zip` 파일을 만든 것을 발견하여 지우고, 해당 시험을 핸들러 없는 세션 수준으로 바꿨다. 이후 다운로드를 일으키는 컴포넌트 시험은 `getDownloadDirectory()`를 재정의해야 한다. 실제 대화상자 조작(저장 위치 선택, 덮어쓰기 확인, 취소)은 수동 확인 대상으로 P11-10에 남긴다. `<a download>` 속성은 P15-08-c-2.

### 2026-11-16 · P15-08-b(완료) · 스크립트 문서 인코딩 상속과 오류/무한 반복/스위치의 컴포넌트 시험

- 변경 파일: `AGENTS.md`, `core/PageSnapshot.java`(encoding), `NetworkPageLoader.java`, `ParsingPageLoader.java`, `PageRuntime.java`, `ContentIntegrationTest.java`, `ScriptRobustnessTest.java`(신규), 문서.
- 외부 일반 스크립트의 디코딩 순서를 BOM → 응답 charset → 포함한 문서의 인코딩 → UTF-8로 맞췄다(HTML 표준의 `charset` 속성 없는 스크립트 규칙). 로더가 수신 바이트를 디코딩한 인코딩 이름을 `PageSnapshot.getEncoding()`에 담고 `ParsingPageLoader`가 파싱 전에 `Document.setCharacterSet`으로 지정하므로, 파싱 중 실행되는 스크립트도 EUC-KR 같은 문서 인코딩을 물려받는다(`document.characterSet`도 정확해짐). 스크립트 요소의 `charset` 속성은 아직 반영하지 않는다.
- 검증(JDK 6u45, 스냅샷 `build/snap-enc`): `ContentIntegrationTest.testExternalScriptsInheritTheDocumentEncoding`(EUC-KR 문서의 charset 없는 스크립트, 응답 charset이 이기는 경우), `ScriptRobustnessTest` 3건(예외는 `window.onerror`로 가고 뒤 스크립트 실행·원문 유지, 무한 반복은 한도로 중단되며 EDT 응답 지연 2초 미만, JavaScript 스위치: 끄면 타이머 정지·HTML 유지, 켜도 재시작 안 함, 다음 로드부터 실행, 꺼진 상태의 로드는 실행 안 함) 통과. 전체 묶음 1228 통과/실패 0/건너뜀 2(+ 로버스트니스 3건 추가 실행 통과).
- P15-08-b의 모든 하위 항목(b-1~3)과 완료 조건이 충족되어 체크했다. P15-04(b-2), P15-08(c-2), P15-10(기본 폼 기능은 P11-06), P15-12는 P15 단계 전체 완료 규칙에 따라 아직 체크하지 않는다.

### 2026-11-16 · P17-01/02/04~08 · 콘텐츠 계층(CONTENT-P17)의 core 연결

- 변경 파일: `AGENTS.md`, `core/NetworkPageLoader.java`, `DefaultPageLoader.java`, `ParsingPageLoader.java`, `BrowserSession.java`, `core/ErrorPages.java`(삭제), `ContentIntegrationTest.java`(신규), 문서. 콘텐츠 계층 자체(`content/**`)는 CONTENT-P17 작업자가 commit 120~125에서 구현했다(`docs/progress/content-p17.md`).
- 응답 분류: `NetworkPageLoader`가 `ContentClassifier`로 처리기를 고른다. 머리만 보고 첨부/다운로드 형식이면 요청을 중단해 다운로드로 넘기고, 타입이 없으면 본문 첫 4096바이트로 판별한다(HTML/텍스트/미디어/바이너리→다운로드). 스냅샷의 MIME은 `getDisplayMime()`(예: `text/css`→`text/plain`). `setContent`의 MIME 검사도 `ContentClassifier.requireSetContentMime`을 쓴다. 이전에 모든 `text/*`를 보이던 것과 달리 Chromium 목록의 일부 `text/*`(csv 등)는 다운로드이다.
- 일반 텍스트는 `PlainTextDocumentBuilder`, `application/xhtml+xml`은 `XhtmlParser`(XML 규칙, 외부 접근 차단)를 쓴다. 파서가 중단되지 않아도 스크립트는 SAX 콜백 안에서 가져오기를 기다리므로 같은 `PageScripts` 경로가 그대로 작동한다. well-formed가 아닌 XHTML은 HTML로 복구하지 않고 오류 위치를 보여 주는 페이지(스크립트 미실행)로 보이며 `getContent()`는 수신 원문을 유지한다. 오류 페이지는 모두 `ErrorPageBuilder`가 만든다(제목/설명은 이전과 같은 문구).
- 검증(JDK 6u45, 스냅샷 `build/snap-p17`): `ContentIntegrationTest` 7건(실제 컴포넌트·HTTP: 텍스트/CSS가 마크업으로 실행되지 않음, XHTML 스크립트가 XML 문서를 봄·원문/제목 유지·`setContent`, 잘못된 XHTML의 오류 페이지·원문 유지·뒤로 가기 복원, 처리기 선택(Markdown/XML→XHTML/타입 없는 HTML·텍스트)과 csv·octet-stream·타입 없는 바이너리의 다운로드 판정, 네 형식과 `setContent`의 이력 복원, 오류 페이지가 이전 페이지 타이머를 멈춤, 오류 페이지 다시 시도 링크의 클릭·리스너 통지·재요청) 포함 js/core/content/dom/html/css/net/storage/root 전체 묶음 1227 통과/실패 0/건너뜀 2(Origin 헤더 제한 1, 제품 JAR 없음 1). sourcecheck 0 위반.
- 알려진 한계: XHTML 본문에 잘못된 바이트가 있으면 로더가 대체 문자로 디코딩해 파서에 넘긴다(XML 파서가 보고하는 만큼만 오류가 된다). `nosniff`/text-or-binary 판별은 없다. `xml-stylesheet`·`xml:base`는 해석하지 않는다. XHTML의 `innerHTML`은 아직 HTML 구문이다(P20-04). 다운로드 팝업의 컴포넌트 연결은 P11-09.

### 2026-11-16 · P15-08-c-1 / P19-02(프래그먼트 부분) · 페이지 시작 이동과 같은 문서 안의 이동

- 변경 파일: `AGENTS.md`, `core/NavigationPolicy.java`(신규), `NavigationType.java`(REPLACE), `NavigationController.java`, `PageSnapshot.java`, `BrowserSession.java`, `PageRuntime.java`, `PageInput.java`, `HtmlPageDocument.java`, `PagePresentation.java`, `SessionListener.java`, `SwingWebPanel.java`, `js/host/PageScripts.java`(fireHashChange), `ScriptNavigationTest.java`(신규), `TestSupport.java`, 문서.
- 스크립트의 `location.assign/replace/href/hash`, `reload`, `history.go/back/forward`가 이전에는 호스트 기본 구현(아무 일도 하지 않음)에 연결되어 있었다. `PageRuntime`이 `NavigationPolicy`(허용 스킴, 네트워크 문서→classpath 차단)를 적용한 뒤 `BrowserSession.navigateFromPage/reloadFromPage/historyGoFromPage`로 전달한다. replace는 `NavigationType.REPLACE`로 이력 항목을 바꾼다. 링크 클릭의 기본 이동도 같은 `navigateFromPage`를 쓴다.
- 같은 문서 안의 이동: 대상이 현재 페이지와 프래그먼트만 다르면 재요청 없이 현재 스냅샷의 URL만 바꾸고(`PageSnapshot.changeFragment`) 이력에 항목을 더한다(replace/동일 URL이면 바꾼다). 이력 항목은 `documentId`로 같은 문서임을 알아 뒤/앞 이동도 재요청 없이 처리한다. 문서 URL(`Document.setUrl`)과 `location.href`는 스크립트 안에서 즉시 바뀌며, window에 `hashchange`(oldURL/newURL)가 가고, 컴포넌트가 JViewport 안이면 앵커(`id`, 없으면 `a[name]`)가 맨 위에 오도록 스크롤한다(빈 프래그먼트/`#top`은 맨 위). 이 이동은 페이지의 스크립트 수명(요청 토큰)을 끊지 않는다(`claimRequestLocked`). 파싱 중(확정 전)의 프래그먼트 이동은 확정 뒤에 적용한다.
- 검증(JDK 6u45, 스냅샷 `build/snap-nav`): `ScriptNavigationTest` 5건(실제 컴포넌트·HTTP: assign/href/location 대입은 항목 추가·replace는 교체·1회 요청, reload와 history.back, 차단 스킴 7종 무시·추가 요청 0, hashchange 시퀀스(`>two;two>;>two;`)와 back/forward 무재요청·`location.href` 즉시 반영, 앵커 링크 클릭이 뷰포트를 앵커로 스크롤하고 뒤로 가기도 무재요청) 통과. js/core/dom/html/css/net/storage/root 전체 묶음 1140 통과/실패 0/건너뜀 2(Origin 헤더 제한 1, 제품 JAR 없음 1).
- 미완료: `:target` 선택자 상태(P11-02), `popstate`/`pushState`(P20-07), 폼 제출·`<a download>`(P15-08-c-2, P11), 프래그먼트 이동 때 포커스 이동, setPage 로 같은 URL#frag 를 호출하면 여전히 전체 재요청(공개 API 계약 유지).

### 2026-11-16 · P15-04-c · 모듈 스크립트의 브라우저 호스트 규칙

- 변경 파일: `AGENTS.md`, `js/ModuleGraph.java`(신규), `js/JsRealm.java`, `js/interp/Interpreter.java`, `js/host/ModuleScriptSource.java`·`ScriptText.java`(신규), `ScriptLoads.java`, `PageScripts.java`, `net/RequestPurpose.java`, `OriginPolicy.java`, `HttpFetcher.java`, `core/PageRuntime.java`, `ModuleScriptTest.java`·`core/ModuleScriptHttpTest.java`(신규), 구조/기능/진행 문서.
- 규격: HTML 모듈 호스트 규칙은 HTML5 2014에 없으므로 WHATWG HTML scripting(조회 2026-11-16, Last-Modified 2026-11-16 10:39:02 GMT, `https://html.spec.whatwg.org/multipage/scripting.html`)을 별도 기준으로 하며 FEATURE_MATRIX ES-HOST-MOD에 기록했다.
- `RequestPurpose.MODULE`: 교차 오리진은 CORS 모드(`OriginPolicy.requiresCors`)이고 `PageRuntime.fetchModule`이 응답의 CORS 허용(`mayUse`), JavaScript MIME 타입(`PageScripts.isJavaScriptMimeType`), 최종 URL을 검사한다. 쿠키는 페이지와 같은 오리진에만 보내고 `crossorigin=use-credentials`일 때 모든 오리진에 보내며, 그때는 서버가 정확한 Origin과 `Access-Control-Allow-Credentials: true`를 줘야 한다(와일드카드 거부). 컴포넌트가 붙이는 추가 헤더 때문에 사전 요청(preflight)이 필요한 것으로 판정하지 않도록 MODULE은 사전 요청 실패 판정에서 제외했다.
- 모듈 그래프: `JsRealm.loadModule`이 그래프를 가져와 파싱만 하고 `ModuleGraph.evaluate`가 링크·평가한다. 가져오기/구문 오류는 script 요소의 `error`, 평가 중 오류는 보고만 하고 `load`를 보낸다. 인라인 모듈은 각각 고유 키를 갖고(이전에는 두 번째 인라인 모듈이 실행되지 않던 결함 수정) import 기준은 문서 기준 URL이다. 상대 import는 리디렉션 뒤 최종 URL 기준이다. 같은 모듈을 여러 script 요소·import가 요청해도 한 번만 가져오고(`ScriptLoads`의 module map과 텍스트 캐시) 한 번만 평가한다. nomodule 일반 스크립트는 건너뛴다.
- 검증(JDK 6u45, 스냅샷 `build/snap-p1504c`): `ModuleScriptTest` 5건(인라인 모듈 둘·nomodule·공유 의존, 중복·순환, 최종 URL 기준 해석, 그래프 실패 error/평가 오류 load, 동적 모듈)과 `core.ModuleScriptHttpTest` 4건(실제 컴포넌트·HTTP: MIME 강제, 교차 오리진 CORS, 쿠키와 자격 증명 모드, 리디렉션 import·1회 요청/평가) 통과. js/core/dom/html/css/net/storage 전체 묶음 1096 통과/실패 0/건너뜀 2(Origin 헤더 제한 1건, 제품 JAR 없음 1건). 변경 파일 sourcecheck 28파일 0위반.
- 미완료: 모듈 그래프의 병렬 가져오기(의존 모듈은 평가 시 순차로 가져옴), 교차 오리진 모듈의 사전 요청(preflight) 지원, 모듈의 `integrity`/CSP. ES2015 `import()`는 ES2020이라 범위 밖이다.

### 2026-11-16 · P15-04-a / P15-04-b-1 · 스크립트 병렬 요청, 준비 시 실행, 문서 큐 인계, 동적 스크립트

- 변경 파일: `AGENTS.md`, `js/host/ScriptLoads.java`(신규), `PageScripts.java`, `ElementExtras.java`, `html/ParserNodeData.java`, `html/TreeBuilderBase.java`, `ScriptLoadingTest.java`(신규), `core/ParallelScriptLoadingTest.java`(신규), `PageScriptsTest.java`, `PageFixture.java`, 구조/기능/진행 문서.
- `ScriptLoads`가 외부 스크립트 가져오기를 발굴 즉시 데몬 스레드에서 병렬로 시작한다(배경 가져오기 동시 6개 제한, 파서를 막는 스크립트는 제한 제외). 완료는 소유 스레드(파서 → 확정 뒤 문서 큐)에만 전달되고 가져오기 스레드에서는 스크립트를 실행하지 않는다. 닫으면 모든 늦은 응답이 보이지 않는다.
- 파서는 스크립트 경계와 파서 차단 스크립트 대기 중에 이미 가져온 async를 실행한다. defer/module은 파싱 뒤 문서 순서로 실행하며 가져오기는 이미 병렬 진행이다. 작업 큐(Scheduler)가 있으면 DOMContentLoaded 뒤 loader가 남은 async를 기다리지 않고 반환한다. 페이지는 먼저 확정되고, 남은 async는 가져오는 대로 문서 큐에서 실행하며 마지막 것이 끝나면 `readyState=complete`/load를 보낸다. 큐가 없는 호스트(시험)는 로더 스레드에서 기다린다.
- 동적 스크립트: 문서에 삽입된 파서 생성이 아닌 script를 삽입 시점에 준비한다. 인라인은 즉시, 외부는 즉시 가져오기를 시작하여 async(기본, force-async)이면 도착 순서로, `script.async=false`이면 삽입 순서로 실행한다. `async` IDL 프로퍼티는 force-async 기본값을 반영한다. 중첩 실행은 마이크로태스크 검사점을 가장 바깥 스크립트가 끝날 때로 미루고, 바깥 스크립트의 document.write 텍스트를 버리지 않는다.
- 검증(JDK 6u45, 스냅샷 `build/snap-p1504`): `ScriptLoadingTest` 13건(래치 장벽: 발굴 즉시 시작, 파서 대기 중 async 실행, defer 문서 순서, DCL이 async를 기다리지 않고 load는 기다림, 실패 async의 error+load, 동시 6개 제한, 닫을 때 대기 종료와 늦은 응답 억제, 큐 모드 확정·큐 스레드 실행, 동적/순서 있는 스크립트, 중첩 마이크로태스크, 중첩 document.write)과 `ParallelScriptLoadingTest` 5건(실제 컴포넌트·HTTP 집합 지점으로 세 요청 동시 진행, 느린 차단 스크립트 중 async 실행, 확정 후 느린 async와 load, 동적 외부 스크립트, 이동으로 교체된 페이지의 늦은 응답 무시) 통과. js/core/dom/html/css 전체 묶음(`--scan`) 951 통과/실패 0/건너뜀 1(제품 JAR 없음). 다른 작업자와 CPU를 공유하던 190초짜리 첫 실행에서는 `PageRuntimeIntegrationTest.testConfirmedQueriesBeforeEdtAndImmediateMutation`(5초 대기 초과)이 두 번 실패했으나, 같은 클래스 단독·core 패키지 단독·묶음 재실행(26초)에서는 통과했다. 부하에 민감한 시간 의존 시험으로 보지만 원인을 완전히 확정하지는 못했다.
- 미완료: P15-04-b-2(load가 CSS/이미지/프레임을 기다림 — P18-05/P19-08/P20-02 의존), P15-04-c(module 호스트 규칙: JavaScript MIME·CORS·credentials·리디렉션 기준 URL).

### 2026-11-16 · P15-08-b-3-b-2-b · 파서 CSS/import의 일반·defer 스크립트 차단과 취소

- 변경 파일: `AGENTS.md`, `core/PagePresentation.java`, `PageResources.java`, `PageRuntime.java`, `ParsingPageLoader.java`, `HtmlPageDocument.java`, `css/CssEngine.java`, `cssom/ContextualStyleSheetLoader.java`, `DocumentStyleSheets.java`, `StyleSheetBuilder.java`, `js/host/HostEnvironment.java`, `PageScripts.java`, `ParserStyleBlockingTest.java`, 구조/기능/진행 문서.
- styleReady/stylesheetFound에서 파서 시트를 비동기로 발굴하고 생성 당시 CSS type·활성·미디어·대체 시트 조건을 보관한다. ContextualStyleSheetLoader가 소유 요소와 중첩 import의 조건을 상속하므로 비활성/미일치 부모 시트의 import도 차단하지 않는다. 동적으로 생성한 링크는 파서 차단 집합에 넣지 않는다.
- 일반 파서/외부 defer 스크립트 실행 직전에 prepareParserScript가 적용 가능한 앞선 CSS/import를 기다린다. 대기는 스크립트 실행 한도/EDT/확정 뒤 렌더링 밖에서 한다. async는 이 차단 훅을 쓰지 않는다. CSS 오류 응답은 최종 실패 상태로 정리하여 스크립트 실행을 계속한다.
- JS 비활성화는 대기만 풀고 HTML/CSS를 유지한다. 새 이동/폐기는 CSS 네트워크와 대기 모두 취소한다. 단일 PagePresentation은 준비된 스타일을 파싱 중 조회/좌표와 확정 뒤 그림에 공유한다.
- 검증(JDK 6u45): 제어된 HTTP CSS 장벽으로 일반 외부·인라인/중첩 import·defer, async/미일치 media/비활성/동적·생성 후 type 변경 시트의 비차단, 404/500, 이동·비활성화·폐기를 검증했다. 전용 9건 통과(`build/parser-css-blocking-final-validation.log`), 관련 런타임/뷰/리소스/실제 렌더링/CssEngine 묶음 34건 통과(`build/parser-css-blocking-validation.log`, 마지막 type 조건 추가 전). 최신 전체 `test.bat` 회귀 1411 통과/실패 0/건너뜀 1, 실패 실행기 종료 코드 1 확인(`build/latest-validation.log`). 건너뜀은 기존 JRE 6 HttpURLConnection의 제한 Origin 헤더 사례이다. 최신 전체 sourcecheck 980파일 0위반(`build/latest-sourcecheck.log`). 제품 JAR도 최신 소스로 다시 생성했다.
- HTML5 2014-10-28의 scripting/document-metadata 조회 근거는 직전 로그와 같다. 적용 가능한 media와 생성 당시 type/활성 상태를 차단 범위로 삼고, import에서 부모 범위를 보존했다. module 스크립트의 CSS/그래프 실행은 다음 모듈 호스트 항목에서 검증한다.
- 정확성 재검토: P15-04의 체크를 되돌렸다. PageScripts.completeParsing은 async를 EOF/DCL 뒤 문서 순서의 목록으로 처리하고 외부 defer/async 요청도 발굴 시 시작하지 않는다. 기존 fake 소스 순서 시험은 특정 한 순서만 확인하므로 일반 async 순서 완료 근거가 아니다. ScriptSource도 classic/module을 구분하지 않아 module MIME/CORS 정책이 없다. ES2015 모듈 언어 실행 시험의 완료는 유지하되 브라우저 연결 완료로 표시하지 않는다. P15-04-a/b/c로 후속 작업을 나눴다.
- 모듈 호스트 규칙 조회: `https://html.spec.whatwg.org/multipage/scripting.html`, 조회 2026-11-16, Last-Modified 2026-11-16 10:39:02 GMT, JRE 25 webfetch, HTTP 200(`build/html-ls-scripting-20261116.txt|meta`). HTML5 2014와 별도 규칙으로 async의 준비 시 실행·module 교차 오리진 CORS·JavaScript MIME 요구를 확인했다. 아직 이 규칙의 구현 완료를 주장하지 않는다.
- 최신 제품 JAR 단독 클래스패스(`SWP_CLASSES=build\swingwebpanel.jar`)로 `examples\run.bat StaticPageExample --smoke` 통과: page=classpath://org/duckdns/hjow/swingwebpanel/examples/pages/index.html, renderedHeight=1020, sourceLength=757(`build/latest-example-smoke.log`). 실제 창 캡처 검증은 기존 환경 제약으로 여전히 미완료다.

### 2026-11-16 · P15-08-b-3-b-2-a · 파서/뷰의 단일 표현 상태와 내부 스타일 조회

- 변경 파일: `AGENTS.md`, `core/PagePresentation.java`, `PageCleanup.java`, `PageView.java`, `PageResources.java`, `PageRuntime.java`, `HtmlPageDocument.java`, `ParsingPageLoader.java`, `SwingWebPanel.java`, `PageRuntimeIntegrationTest.java`, 구조/기능/진행 문서.
- PagePresentation이 DOM 관찰/CssEngine/PageResources/불변 배치를 소유한다. 파싱 전 만들고 파서 소유 중 getComputedStyle/getBoundingClientRect가 같은 엔진을 사용하며, 확정 뒤 뷰도 그 상태를 이어받는다. 파싱 후 추가한 style과 DOM 변경은 같은 엔진을 무효화한다. 변경이 없으면 배치 결과를 재사용한다.
- JavaScript만 끈 경우 페이지 표현·대기 CSS는 유지한다. 이동 취소/문서 폐기는 리소스를 즉시 닫고, 공용 PageCleanup이 파서 반환 및 표현 잠금 뒤 관찰자를 해제한다. clean/dispose는 스크립트 중단을 먼저 요청한 뒤 뷰를 해제하여 실행 중 DOM/CSS 접근과의 경합을 피한다.
- 검증(JDK 6u45): 파싱 중 내부 스타일/좌표/width 변경·이후 마크업 및 style·확정 후 타이머/픽셀, JavaScript 비활성화 후 지연 CSS 표시를 추가했다. 런타임/뷰/리소스/실제 렌더링 22건 통과(`build/parser-presentation-validation.log`), 취소 훅 최종 수정 뒤 수명/입력/JS host까지 64건 통과/실패 0(`build/parser-presentation-final-validation.log`). 변경 범위 sourcecheck 10파일 0위반. 아직 최신 전체 회귀 숫자로 표시하지 않는다.
- 규격 조회(기존 Java 6 webfetch 도구를 JRE 25에서 실행, 2026-11-16): HTML5 2014-10-28 `https://www.w3.org/TR/2014/REC-html5-20141028/scripting-1.html`, `https://www.w3.org/TR/2014/REC-html5-20141028/document-metadata.html`, 둘 다 HTTP 200. 결과와 메타데이터는 `build/html5-scripting-20141028.txt|meta`, `build/html5-semantics-20141028.txt|meta`. 파서가 만든 준비되지 않은 활성 스타일시트의 스크립트 차단 규칙을 대조했다.
- 미완료: 외부 CSS/import 대기 및 media/비활성/동적 스타일별 차단 범위(b-2-b). 이번 항목의 내부 스타일 조회만으로 외부 스타일의 파싱 순서를 완료 처리하지 않는다. async/module·이동/폼/download와 기존 단계도 남는다.

### 2026-11-16 · P15-08-b-3-b-1 · 확정 뒤 실제 계산 스타일·사각형·뷰포트 조회

- 변경 파일: `AGENTS.md`, `core/PageRuntime.java`, `PageView.java`, `ParsingPageLoader.java`, `SwingWebPanel.java`, `PageRuntimeIntegrationTest.java`, 구조/기능/진행 문서.
- 파싱 뒤 확정한 DOM의 조회가 화면에 사용하는 동일 PageView/CssEngine/Layout 결과를 사용한다. style/사각형 조회 시 같은 문서 큐에서 연결 변경을 먼저 반영하므로 스크립트가 width/display를 바꾼 직후에도 새 값을 읽는다.
- 문서 큐의 확정 인계에서 PageView를 먼저 준비한 뒤 타이머를 활성화한다. EDT의 pageConfirmed 통지가 늦어도 지연 0 타이머가 계산 스타일/좌표를 읽을 수 있으며, 늦은 EDT 통지는 같은 표현 상태를 재생성하지 않는다.
- getBoundingClientRect는 비어 있지 않은 border box의 합집합에서 EDT가 복사한 JViewport 위치를 뺀다. innerWidth/innerHeight도 실제 뷰포트 extent를 사용한다. 스크립트/문서 큐에서 Swing 위젯을 직접 읽지 않는다. 부모 뷰포트 변경 시 리스너를 옮기며 dispose 후 EDT에서 연결을 제거한다.
- 검증(JDK 6u45): EDT 통지를 보류한 상태의 확정 후 타이머 조회, 같은 작업 안의 width/display 변경·border/padding 크기·숨김 사각형, 실제 JScrollPane 양축 스크롤/extent와 리스너 해제를 추가했다. 런타임/뷰/실제 렌더링 18건 통과(`build/presentation-validation.log`), 입력/JS host 35건 통과(`build/presentation-host-validation.log`), 변경 범위 sourcecheck 6파일 0위반. 실행 중인 전체 회귀와 분리한 `build/presentation-classes`, `presentation-test-classes`에서 검증했다.
- 최신 제품 전체를 `build.bat`로 다시 빌드하여 JAR 생성 성공(`build/presentation-build.log`). 새 `build/classes`로 위 관련 시험을 함께 다시 실행해 53건 통과/실패 0(`build/presentation-final-validation.log`). 최신 전체 sourcecheck도 976파일 0위반이다.
- 이전 113까지 전체 `test.bat` 검증도 완료: 1398 통과/실패 0/건너뜀 1, 실패 실행기 종료 코드 1 확인(`build/latest-validation.log`). 건너뜀은 기존 JRE 6 HttpURLConnection의 제한 Origin 헤더 사례이다. 전체 sourcecheck는 976파일 0위반(`build/latest-sourcecheck.log`). 이 전체 숫자는 114 조회 변경의 전체 회귀 결과로 표시하지 않는다.
- 미완료: 파서 소유 중 스타일·좌표 조회와 외부 CSS 스크립트 차단(b-3-b-2). offsetLeft/Top의 offsetParent 상대 계산, 변환/확장 배치와 분할 client rect 세부는 해당 입력/배치 단계에서도 계속 검증해야 한다. async/module·스크립트 이동/폼/download도 남는다.

### 2026-11-16 · P15-08-b-3-a · 실제 click의 신뢰 표시·작업 체크포인트·JS 중단 유지

- 변경 파일: `AGENTS.md`, `core/HtmlPageDocument.java`, `PageInput.java`, `js/host/PageScripts.java`, `js/dom/DomBridge.java`, `HandlerListener.java`, `JsListener.java`, `PageRuntimeIntegrationTest.java`, `PageDisposalTest.java`, 구조/진행 문서.
- 실제 AWT 주 버튼 click을 문서 큐에서 PageScripts 작업으로 전달한다. isTrusted를 유지하고 작업 끝에 Promise→MutationObserver 체크포인트를 수행한 뒤 타이머를 실행한다. 기본 링크는 DOM 취소 뒤 실행 여부를 판정한다.
- requestDisposal에서 DomBridge의 volatile 영구 콜백 차단을 세운다. 최종 dispose 전 직접 DOM 전달이 들어와도 인라인·함수·handleEvent 객체가 JS에 재진입하지 않는다. Java DOM 리스너와 기본 링크는 계속 작동하며 JS를 다시 켜도 중단된 페이지 핸들러는 재개하지 않는다.
- 검증(JDK 6u45): 실제 컴포넌트 const/화살표 클릭 카운터의 텍스트/class/style/픽셀 변경, 신뢰 표시, preventDefault, Promise/observer/timer 순서, 원문 보존, 비활성화 뒤 Java DOM/기본 HTTP 링크를 추가했다. 즉시 중단 직후 최종 해제 전 직접 이벤트 전달도 검증했다. 런타임·입력·JS host 42건 통과/실패 0(`build/page-runtime-input-validation.log`), 변경 범위 sourcecheck 9파일 0위반.
- 미완료: b-3-b 계산 스타일/좌표, 외부 CSS 차단·async/module, c 이동·폼·download. P15-10/12는 남은 폼/통합 항목 때문에 아직 상위 완료 체크하지 않는다.

### 2026-11-16 · P15-08-b-2 · 파싱 전 페이지 스크립트와 요청·저장소·취소 연결

- 변경 파일: `AGENTS.md`, `core/PageRuntime.java`, `ParsingPageLoader.java`, `HtmlPageDocument.java`, `BrowserSession.java`, `SwingWebPanel.java`, `js/host/PageScripts.java`, `tests/src/org/duckdns/hjow/swingwebpanel/core/PageRuntimeIntegrationTest.java`, 구조/기능 표/진행 문서.
- 표준 컴포넌트가 생성 시 ParsingPageLoader에 서비스를 연결한다. 새 DOM에 PageScripts를 설치한 뒤 파서를 실행하고, script 삽입 지점과 document.write를 전달한다. 수신 원문은 그대로 보관한다.
- 문서 확정 뒤 DocumentScheduler 활성화, 교체/clean/dispose/JS 비활성화는 즉시 requestDisposal·타이머/네트워크 취소. 현재뿐 아니라 파싱 중 런타임도 세션에 등록하여 무한 반복을 중단한다. 다시 켜도 이전 페이지는 재개하지 않는다.
- 최종 dispose는 파서 소유권 반환 뒤 별도 데몬에서 수행한다. 종료한 문서 실행기에서 해제 작업이 유실되지 않으며, 파서의 대기 script 목록과 동시 해제를 피한다. 취소된 외부 요청은 error/load 후속 이벤트도 보내지 않는다.
- 외부 스크립트는 같은 ResourceFetcher/UA/추가 헤더/쿠키/SSL/오리진/force 캐시 정책을 사용한다. BOM→HTTP charset→UTF-8로 해독하며 HTML meta 태그는 해석하지 않는다. 고전 스크립트의 문서 인코딩 상속과 module MIME/CORS/async 정확한 실행 순서는 아직 상위 b에 남는다.
- 검증(JDK 6u45): 실제 컴포넌트 파서/Promise/타이머/원문/HTTP 요청·캐시·저장소/파싱 중 비활성화/실행 중 타이머 교체·폐기/지연 외부 요청 취소 5건 통과. 기존 렌더링·네트워크·파서와의 묶음 32건(지연 요청 사례 추가 전), JS host와 최신 묶음 34건 통과/실패 0. `build/page-runtime-validation.log`, `build/page-runtime-host-validation.log`. 변경 범위 sourcecheck 8파일 0위반.
- 미완료: b-3 CSS/좌표/입력 연결, CSS 차단·async/module, c location/history/폼/download 공통 이동. 이 하위 연결만으로 P15 전체 지원을 표시하지 않는다. about:text는 base 요소가 있어도 opaque origin이라 Storage 접근이 SecurityError이며 취소 시험은 실제 HTTP 오리진으로 검증했다.

### 2026-11-16 · P15-08-b-1 · 잠금 없이 스크립트 폐기 요청

- 변경 파일: `js/host/PageScripts.java`, `tests/.../js/host/PageDisposalTest.java`, AGENTS/PROGRESS/ARCHITECTURE/progress/jsdom.
- `PageScripts.requestDisposal()`는 잠금 없이 disposed와 실행 제한 취소를 설정한다. 후속 작업/평가/타이머/이벤트 실행은 즉시 억제된다. 기존 dispose는 이 요청 후 페이지 잠금을 얻어 자원을 완전히 해제한다. **호스트는 EDT에서 requestDisposal을 호출한 뒤 정리 작업자에서 dispose해야 한다.** 요청만으로 전체 해제를 완료 처리하지 않는다.
- 검증(JDK 6u45): js.host 전체 `TestRunner --scan build/test-classes --filter js.host` → **29 passed / 0 failed / 0 skipped**(`build/script-disposal-tests.log`), 변경 Java 2 파일 sourcecheck 0 위반. 새 2건은 잠금을 의도적으로 소유한 작업이 끝나기 전 요청 완료, 요청 후 타이머/rAF/이벤트/평가 억제와 후속 반복 dispose를 확인한다.
- 현재 SwingWebPanel의 실제 스크립트 런타임 설치는 여전히 미구현이다(P15-08-b 상위 미체크). 다음 연결 순서와 기존 인계 문서의 ThreadScheduler/동기 dispose 안내를 `docs/progress/jsdom.md`에서 갱신했다.
- 배포 경계 확인: `SWP_CLASSES=build/swingwebpanel.jar`로 `examples/run.sh StaticPageExample --smoke` 실행 → `smoke OK ... renderedHeight=1020 sourceLength=757`. JDK 6에서 제품 JAR만 참조하여 예제를 컴파일/실행하고 예제 클래스패스의 상대 HTML/CSS도 불러왔다. 외부 엔진·테스트·도구 클래스 없이 성공했다.
- 최종 재검증: `test.bat`(JDK 6u45) → **1390 passed / 0 failed / 1 skipped**(`build/latest-validation.log`), 실행기 의도적 실패 종료 코드 1 확인. 건너뜀은 기존 JRE 6 Origin 헤더 제한 한 건이다. 전체 sourcecheck → **974 파일 0 위반**(`build/latest-sourcecheck.log`). 제품 JAR도 이 소스로 다시 생성했다. 전체 개발 완료를 뜻하지 않으며 남은 체크 항목은 AGENTS의 정본을 유지한다.

### 2026-11-16 · P15-08-a · 파싱 소유권 인계와 문서 큐 타이머 기반

- 변경 파일: `core/DocumentScheduler.java`, `tests/.../core/DocumentSchedulerTest.java`, AGENTS/PROGRESS/ARCHITECTURE. P15-08을 스케줄러 기반(a)/파싱 전 런타임·리소스 연결(b)/공통 이동 정책(c)으로 나눴다. 상위 P15-08은 미완료다.
- 파싱 중 타이머는 확정까지 보류하고 활성화 후 같은 BrowserSession 문서 큐에서 전달한다. 기한순/동일 기한 등록순을 지킨다. 한 페이지 대기 작업 상한 100000(기존 JS 타이머 한도와 동일). 취소/close/페이지 교체/폐기 후 콜백을 억제한다.
- 프로세스 공용 데몬 시계와 문서 큐의 전달 항목은 Pending을 약하게만 참조한다. 소유 페이지가 수거되면 ReferenceQueue 정리기가 먼 기한의 시계 항목도 제거한다(1초 주기). JRE 6에서 future 취소 시 큐를 명시적으로 제거한다. 공용 시계는 컴포넌트 폐기 후에도 프로세스 서비스로 남지만 페이지/세션 참조를 보관하지 않는다.
- 검증(JDK 6u45, headless): `TestRunner org.duckdns.hjow.swingwebpanel.core.DocumentSchedulerTest org.duckdns.hjow.swingwebpanel.core.LifecycleTest` → **12 passed / 0 failed / 0 skipped**(`build/scheduler-tests.log`); 변경 Java 2 파일 sourcecheck 0 위반. 새 5건은 확정 전 보류·문서 스레드, 기한/동일 기한 순서, 실제 문서 큐 전달 뒤 취소, 교체/close, dispose 없이 콜백→세션 순환 참조의 GC/ReferenceQueue 관측을 확인한다. 공용 시계의 후속 타이머를 다른 세션에서 관측해 큐 전달 시점을 확인했다.
- **아직 ParsingPageLoader에는 설치하지 않았다.** 런타임이 파싱 전 생성, 확정 시 activate, 교체 시 close를 호출하는 연결은 P15-08-b다. 다음 작업자가 기존 ThreadScheduler를 바로 붙여 파서/렌더러와 DOM을 동시에 수정하지 않도록 이 스케줄러를 사용한다.

### 2026-11-16 · P07-07-b-2 · body 여백 우선순위와 전체 회귀 확인

- 변경 파일: `css/cascade/HtmlPresentationalHints.java`, `tests/.../css/cascade/LegacyBodyMarginsTest.java`, AGENTS/PROGRESS/FEATURE_MATRIX/ARCHITECTURE.
- marginwidth/height가 존재하면 유효하지 않아도 개별 left/right/top/bottommargin으로 내려가지 않는다. 파싱 실패 시 UA 8px 또는 CSS 재정의를 따른다. HTML 비음수 정수의 ASCII 공백/부호/숫자 접두사/음의 0을 처리하고 고정 아홉 자리 잘림을 없앴다. 프레임 컨테이너의 여백은 P20-02에 남긴다.
- 규격: HTML5 2014 렌더링 §10.2/10.3.2와 infrastructure §2.4.4.1/2.4.4.2. `https://www.w3.org/TR/2014/REC-html5-20141028/infrastructure.html`을 tools/webfetch/JRE 25로 2026-11-16 조회(200, Last-Modified 2014-10-24; `build/specs/html/microsyntaxes-2014.txt[.meta]`). CSS 수치가 유한 double 범위를 벗어나면 힌트를 생략한다.
- 새 시험 **4/0/0**: 속성 우선순위/숫자 접두사와 큰 값/DOM 변경·CSS 우선/실제 상자·픽셀. 변경 Java 2 파일 sourcecheck 0 위반.
- 이후 현재 작업 트리 전체 `test.bat`(JDK 6u45) → **1383 passed / 0 failed / 1 skipped**, 의도적 실패 실행기 종료 코드 1 확인(`build/integration-after-rendering.log`). 건너뜀은 기존 JRE 6 Origin 요청 헤더 제한 1건이다. 전체 sourcecheck → **971 파일 0 위반**(`build/sourcecheck-after-rendering.log`). 제품 JAR도 이 빌드로 갱신했다.
- 다음: P15 컴포넌트 연결의 독립 기반(문서 큐 타이머와 페이지 수명)을 작은 하위 작업으로 나눈다. P07의 나머지 legacy/프레임·P09 실제 UI·P10 이후는 계속 미완료다.

### 2026-11-16 · P07-07-b-1 · body 링크 색과 상태 선택자 수정

- 변경 파일: `css/cascade/{HtmlPresentationalHints,StatefulPresentationalHints,StyleResolver}.java`, `css/selector/SelectorMatcher.java`, `tests/.../css/cascade/LegacyLinkHintsTest.java`, AGENTS/PROGRESS/FEATURE_MATRIX/ARCHITECTURE.
- 규격 조회: tools/webfetch로 `https://www.w3.org/TR/2014/REC-html5-20141028/rendering.html`(HTML5 REC 2014-10-28 §10.3.2)을 2026-11-16 조회, 상태 200, Last-Modified 2014-10-24, 실행 JRE 25. 원문·메타데이터는 `build/specs/html/rendering-2014.txt[.meta]`에 보관하며 제품 판정 기준은 고정 2014 판본이다.
- body link/vlink/alink를 해당 상태의 링크에 구체성 0 작성자 힌트로 적용한다. MatchContext를 공유하여 동적 의존성을 기록하고 상태 변경 시 후손까지 무효화한다. 본문 속성/본문 교체는 본문 밖 링크도 갱신한다. 작성자 CSS/inline은 힌트를 덮어쓴다. :link가 방문 링크에도 맞던 오류와 :visited가 비링크에도 맞을 수 있던 오류를 고쳤다.
- 검증(JDK 6u45, headless): LegacyLinkHintsTest **5/0/0**, CSS 전체 `TestRunner --scan build/test-classes --filter css` → **129 passed / 0 failed / 0 skipped**(기반 실행기 자체 시험 제외), 변경 Java 5 파일 sourcecheck 0 위반. 계산 색·상속·속성 삭제/본문 교체·선택자 배타성과 currentColor 배경의 실제 픽셀을 확인했다.
- 남은 일: 실제 방문 기록/마우스 active 상태 공급은 P11, 기타 LEG-04 속성과 프레임 여백은 후속. P07-07-b/07 전체는 미완료 유지. 조회 중 발견한 body 여백의 잘못된 상위 속성 처리/기본값은 P07-07-b-2에서 수정한다.

### 2026-11-16 · P09-08-b-1 · 정적 예제와 HTTP/classpath 링크·이력 자동 검증

- 변경 파일: `examples/src/.../StaticPageExample.java`, `examples/resources/**`, `examples/run.sh|bat`, `examples/README.md`, `tests/.../SwingRenderingTest.java`, `tests/resources/.../static/**`, AGENTS와 인계 문서.
- 예제는 클래스패스 HTML/상대 CSS/상대 링크와 제목·문단·목록·표 내용·실패 이미지 대체 표시·스크롤을 제공한다. 기존 BlankPageExample의 주소/이력/상태/폐기 UI를 재사용한다. `--smoke`는 실제 paint 픽셀·원문·내용 높이를 검사하며 headless에서도 실행한다. 예제 자원은 제품 JAR에 포함하지 않는다.
- 검증(JDK 6u45): `java "-Djava.awt.headless=true" -cp "build/classes;build/test-classes" org.duckdns.hjow.swingwebpanel.testing.TestRunner org.duckdns.hjow.swingwebpanel.SwingRenderingTest` → **6 passed / 0 failed / 0 skipped**(`build/static-integration.log`). HTTP/classpath 양쪽에서 상대 CSS/클릭/뒤·앞 이동/force/원문·제목·이력을 확인했다. 공개 removeHyperlinkEvents 후에도 이동한다.
  `SWP_CLASSES=build/classes` 지정 후 `examples\\run.bat StaticPageExample --smoke` → `smoke OK ... renderedHeight=1020 sourceLength=757`. examples와 변경 시험 sourcecheck 10 파일 0 위반. sh 자원 복사는 추가했으나 이번 실행은 bat를 사용했다.
- 실제 UI: JRE 6 StaticPageExample을 실행하여 `SwingWebPanel` 창 생성 및 반환된 java.exe 창을 확인했다. Computer Use 캡처는 `FrameArrived timed out: timed out waiting on channel`, 재선택·활성화 후 `window capture timed out: timed out waiting on channel`로 실패했다. UI 조작/시각 확인은 수행하지 않았으며 시험용 JVM은 정리했다. **P09-08-b-2 미완료**. P09-08/09 및 P09 단계 전체를 체크하지 않는다.
- 초기 headless 실행에서 PowerShell이 따옴표 없는 `-Djava.awt.headless=true`를 분리해 main class 오류가 났으며, 인수를 따옴표로 감싸 재실행한 위 결과가 실제 검증이다. 제품 소스 실패는 아니다.
- 다음: 환경에 의존하지 않는 P07-07-b legacy 표현 속성/화면 동작을 계속 구현한다.

### 2026-11-16 · P09-08-a · 포인터 링크 입력과 DOM/Swing/기본 이동 순서

- 변경 파일: `core/PageInput.java`(신규), `core/BrowserSession.java`, `SwingWebPanel.java`, `tests/.../core/PageInputTest.java`, AGENTS와 진행/계약/구조 문서.
- 실제 컴포넌트 포인터를 문서 큐 hit test/DOM click → EDT Swing ACTIVATED → 기본 이동에 연결했다. DOM 취소·리스너의 직접 이동/clean/dispose를 확인하며 전달 중 바뀐 href도 반영한다. 사용자 통지 제거와 내부 기본 이동은 독립적이다. hover는 EXITED→ENTERED 순서, 특수 주소는 null URL/전체 설명이며 상태바는 로딩 상태를 보존하여 복원한다. 차단 스키마와 원격→classpath 기본 이동은 거부한다.
- 검증(JDK 6u45): 제품/시험을 JDK 6 javac로 컴파일하고 `TestRunner PageInputTest BrowserSessionTest SwingWebPanelTest SwingRenderingTest`(각 완전한 패키지 이름) → **35 passed / 0 failed / 0 skipped**(`build/input-regression.log`). 변경 Java 4 파일 sourcecheck 0 위반.
- 새 5건은 Component.dispatchEvent의 MouseEvent, DOM 이벤트 신뢰/취소·문서 큐, Swing EDT와 순서, DOM/Swing 직접 이동 우선, href 변경, 통지 전체 제거 후 한 번 이동, 금지 스키마, 호버 상태 복원을 검증한다.
- 한계: 이벤트별 MouseEvent/KeyboardEvent 데이터·hover/focus CSS·키보드·IME/폼/확대/변환 입력은 P11/P10 후속이다. JS 핸들러는 P15 core 연결 전이며 현재 Java DOM 리스너 수준 검증이다. P11-03/04 전체 체크는 후속 통합 후 판단한다. 다음 P09-08-b.

### 2026-11-16 · P09-07-b · 외부 CSS/이미지 비동기 연결과 force 정책

- 변경 파일: `core/{PageResources,PageRequestContext}.java`(신규), `core/{PageView,HtmlPageDocument,ParsingPageLoader}.java`, `SwingWebPanel.java`, `net/HttpCache.java`, `tests/.../{SwingRenderingTest,core/PageResourcesTest,net/HttpCacheTest}.java`, AGENTS와 진행/구조/기능 표.
- 페이지별 리소스 상태를 공통 ResourceFetcher/쿠키/SSL/HTTP 캐시에 연결했다. link/@import는 대기 시 문서 큐를 막지 않고 완료 후 다시 수집한다. 이미지 자연 크기와 픽셀은 자체 디코더 결과로 갱신한다. 이동 시 UA/헤더/force만 복사하여 이전 NavigationRequest/이력을 붙잡지 않는다. force는 CSS/import/이미지 전체에 전달된다.
- 제한: 컴포넌트당 데몬 작업자 4개(5초 유휴 종료), 큐 256개, 페이지별 URL 256개/디코딩 보관 64 MiB, 이미지 입력 8 MiB/한 프레임 8 Mi 픽셀/전체 16 Mi 픽셀/256프레임. 교체·clean·dispose는 요청/디코딩을 취소하고 오래된 완료를 게시하지 않는다. 취소된 응답의 HTTP 캐시 저장도 잠금 안에서 거부한다. 사용자 PageLoader에서도 clean이 뷰용 HTTP 캐시를 비운다.
- 검증(JDK 6u45): `test.bat --filter SwingRendering` 4/0/0; 이후 변경 포함 JDK 6 javac로 제품/관련 시험을 다시 컴파일하고 `TestRunner`에 PageViewTest, PageResourcesTest, SwingRenderingTest, HttpCacheTest, CacheIntegrationTest, SwingWebPanelTest를 지정 → **43 passed / 0 failed / 0 skipped**(`build/resource-regression.log`). 변경 영역 sourcecheck 33 파일 0 위반.
- 시험: CSS/import/이미지 픽셀, 공통 UA·추가 헤더·쿠키, 일반 캐시와 force 요청 수, 느린 CSS 도중 새 이동, 실패 URL/손상/차단 스키마·원격→classpath 차단, 취소 콜백 억제, 취소 후 캐시 재유입 방지.
- 남은 일: load/error DOM 이벤트·picture/srcset·애니메이션 시계·SVG/AVIF·오디오 재생은 P18, 하위 작업을 포함한 진행률 100 시점은 P19-08이다(현재 주 문서 확정 시 100). P09-08 링크 연결이 다음이다.

### 2026-11-16 · P09-07-a · Swing에 자체 레이아웃/렌더러 연결

- 변경 파일: `core/PageView.java`(신규), `core/BrowserSession.java`, `SwingWebPanel.java`, `tests/.../core/PageViewTest.java`, `tests/.../SwingRenderingTest.java`, `AGENTS.md`, 문서 4종(PROGRESS/ARCHITECTURE/FEATURE_MATRIX/progress/integ).
- PageView가 문서 큐에서 CSS·레이아웃·DisplayList를 만들고 EDT에서 크기 게시와 그리기를 수행한다. DOM 변경은 연결된 트리에만 재배치를 예약하고 같은 뷰포트 범위는 재배치하지 않는다. 가로 넘침 시에도 컴포넌트가 아닌 JViewport 범위를 기준으로 줄바꿈한다. 페이지 동일성을 작업 전/후·EDT 게시·그리기에서 확인하여 clean과 교체 뒤 낡은 결과가 그려지지 않게 한다.
- 검증(JDK 6u45): `scripts/pkgtest.sh view1 "core net storage dom html css layout render content media download @root" "core @root"` → **90 passed / 0 failed / 0 skipped**. 새 5건은 실제 JPanel.paint 픽셀·스크롤 크기, 넘치는 페이지의 창 폭 변경, DOM/CSS 갱신과 원문 보존, 분리된 노드 무시, 같은 폭 반복/EDT 통지/문서 큐·오래된 콜백/clean을 확인한다. 변경 Java 5 파일 sourcecheck 0 위반.
- 한계: 외부 CSS/이미지는 다음 P09-07-b, 클릭은 P09-08, JS 실행은 P15 core 연결 전이다. 실제 창 조작 검증은 아직 없으며 자동 오프스크린 결과와 구분한다. 로그의 `expected failure of a test listener` 스택은 기존 HyperlinkDispatcher 예외 격리 시험의 의도된 출력이다.
- P07-07은 세 하위 항목으로 분할했다. 파싱/문서 모드(a)는 확인했으며 과거 화면 규칙(b)·프레임/맵/폼(c)은 P09/P10/P11/P17/P20 후 검증한다. P07/P09 전체 완료는 표시하지 않는다.

### 2026-11-16 · P07-06-a · template 내용 소유권과 복제/가져오기/이동 수정

- 변경 파일: `dom/Element.java`, `dom/Node.java`, `html/ParserNodeData.java`, `tests/src/org/duckdns/hjow/swingwebpanel/html/TemplateOwnershipTest.java`, `AGENTS.md`, `docs/PROGRESS.md`, `docs/ARCHITECTURE.md`.
- template 내용을 전역 WeakHashMap 대신 해당 Element 필드에 보관한다. 이전 값은 Document를 통해 map 키에 다시 도달할 수 있어 약한 키만으로는 수거를 보장하지 못했다. deep clone/import는 중첩 내용까지 독립 복사하고 adopt는 조각·자손·속성의 소유 문서도 바꾼다. shallow clone은 빈 내용이다.
- 검증: JDK 6u45 `scripts/pkgtest.sh tmpl "html dom net" "html dom"` → **103 passed / 0 failed / 0 skipped**(새 회귀 5건). 해당 소스 sourcecheck 56 파일 0 위반. ReferenceQueue로 문서 수거를 관측했으며 GC의 특정 시점을 보장하지 않는다.
- 미해결: P07-07의 과거 요소 표시, P07-09 단계 최종 확인은 후속. 다음: P07-07을 파서/표현 속성/화면 동작으로 나누고 화면 통합을 진행한다.

### 2026-11-16 · P02-08/09 · 저장소 전체 Java 6 빌드와 규칙 검사

- 변경 파일: `AGENTS.md`, `docs/PROGRESS.md`, `docs/ARCHITECTURE.md`(entitygen 도구 목록 누락 수정), `SwingWebPanel.java`(쿠키 Javadoc의 오래된 미연결 설명 수정).
- 검증: `tools\\sourcecheck\\build.bat`, `tools\\sourcecheck\\run.bat --max 150` → 951 파일 0 위반; `run.bat --selftest` → 불량 샘플 종료 1/양호 샘플 종료 0 확인.
  `test.bat`(JDK 6u45) → **1352 passed / 0 failed / 1 skipped**, 의도적 실패 스위트 종료 코드 1 확인. 건너뜀은 `HttpFetcherTest.testRefererOriginAndCacheHeaders`(JRE 6의 제한된 Origin 헤더)이며 기존 사유를 유지한다.
- 검사는 Javadoc 존재/두 언어/반복문 주석을 기계적으로 확인한다. 익명 클래스 본문과 설명의 의미·중요 분기의 판정은 자동 검사 범위 밖이며 이후 소스 변경에도 규칙을 계속 적용한다. 제품 JAR/테스트/도구 분리와 금지 API 검사를 포함한다.
- 다음 작업: P07-06-a. 중첩 template 복제/가져오기/이동 및 전역 보관으로 인한 수거 방해를 수정한다. P07-07/09와 이후 단계는 미완료 유지.

### 2026-11-16 · P18-03(WebP) · 중단되어 있던 WebP 디코더(MEDIA-IMG-B) 완성

- 이어받은 상태: 커밋되지 않은 `media/image/webp/Vp8*.java` 7개(VP8 키 프레임 디코더 약 2700줄)만 있었고 컨테이너, VP8L, 알파, 애니메이션, 시험이 없었다. 소스 `TestHttpServer.java` 의 주석 3줄 변경도 커밋되지 않은 채였다(별도 commit).
- 추가: `WebpDecoder`(RIFF/VP8X/ALPH/ANIM/ANMF, libwebp `WebPAnimDecoder` 와 같은 합성), `Vp8lDecoder/Vp8lBits/Vp8lHuffman`(무손실), `WebpAlpha`, `WebpRaster`. 이어받은 VP8 코드는 시험 결과 수정 없이 맞았다(반복문 주석만 보강).
- 검증 (JDK 6u45, `scripts/pkgtest.sh webp "media/image" "media/image/webp"`): 24 passed / 0 failed(기반 7 + WebP 17). `scripts/pkgtest.sh mimg "media/image" "media/image"` 92 passed / 0 failed. sourcecheck 0 위반.
  기준은 **libwebp 의 실제 디코딩 결과**다: Chrome(WebGL 로 알파를 곱하지 않고 읽음) 11개 + libwebp 1.6.0(Pillow, ffmpeg 프리셋) 92개 파일의 모든 프레임이 바이트 단위로 같다. 자체 인코더로 만든 입력이 아니다.
  방법과 범위, 계측한 경로, 한계는 `docs/progress/media-img-b.md`. 무작위 손상 2.7만 회(범위 밖 임시 실행)와 시험 내 1600회에서 `MediaException` 이외의 실패와 멈춤은 없었다.
- 한계: 건너뜀 플래그, 단순 루프 필터, 루프 필터 변화량, 토큰 파티션 2개 이상은 libwebp 인코더가 만들지 않아 비교하지 못했다. ICC/EXIF 방향은 적용하지 않는다. P18-03 은 SVG/AVIF 후에 체크한다.
- 환경 메모: 이 개발 환경의 Bash 도구는 긴 here-document(`<<'EOF'`)를 실패시킨다(`unexpected EOF`). 긴 내용은 Write 로 파일을 만든 뒤 실행한다. Windows JDK 에 넘기는 클래스패스는 `cygpath -m` 을 쓰고 `MSYS2_ARG_CONV_EXCL="*"` 를 지정한다.

### 2026-11-16 · P09-04~06, P15(코어 연결 제외), P16-01/08 · 렌더러와 JS-DOM 연결 검증

- 렌더러 (`scripts/pkgtest.sh render "render layout css html dom core net storage content media @root" "render"`): 37 passed / 0 failed, sourcecheck 21 파일 0 위반. `DisplayListBuilder`(CSS 2.1 부록 E 정상 흐름 순서, 클립/불투명도 그룹), `PagePainter`(상태 복구, 클립 건너뛰기), `BorderPainter`(8 스타일), 텍스트·장식선·목록 표식·이미지 프레임·배경 이미지, 대체 그림(미지원 URL/alt/비디오 안내/오디오 막대), `HitTester`(요소/링크 URL/텍스트 오프셋/클라이언트 사각형). 복합 문자: JRE 6u45 에서 `TextLayout` 이 히브리어에 JVM 을 종료시키고 `drawString` 은 아무것도 그리지 못함 → 글리프 벡터 경로만 사용(재현 표 docs/progress/render.md).
  체크: P09-04~06. P09-07/08(SwingWebPanel 통합)과 P09-09 는 통합 후.
- JS-DOM (`scripts/pkgtest.sh jsd "js css html dom core net storage content media @root" "js dom html css core"`): 883 passed / 0 failed(js/dom/html/css/core 전체 포함). sourcecheck js/dom 312 파일 0 위반. `DomBridge/DomInterfaces`(명세 문자열 표 기반 바인딩, 동일 노드=동일 JS 객체), `PageScripts`(스크립트 모델 classic/defer/async/module, 이벤트 핸들러 속성, document.write, 이벤트 루프/타이머/rAF/queueMicrotask/MutationObserver, 쿠키, 저장소/storage 이벤트), `HostEnvironment/ScriptSource/Scheduler`.
  체크: P15-01~07, 09, 11, P16-01, P16-08. 미체크: P15-08(이동 정책 연동)/P15-10(JS 비활성)은 core 연결 후, P15-12 는 통합 페이지 시험 후.
- 후속: core 연결(ParsingPageLoader 에 PageScripts, 렌더러/스크롤/링크 클릭), `Element.cloneNode` 의 template 내용 복제(dom), XHR/fetch/Worker/DOMParser/Canvas2D 는 P20.

### 2026-11-16 · P09-01~03 · 레이아웃 엔진(블록/인라인/텍스트)

- 검증 (JDK 6u45, `scripts/pkgtest.sh lay "layout css html dom core net storage content media @root" "layout"`): 44 passed / 0 failed. sourcecheck 23 파일 0 위반. 시험은 실제 HtmlParser+CssEngine(UA 시트)로 문서를 만들고 기대 폭은 글꼴 advance 로 계산한다.
- API(상세 docs/progress/layout.md): `LayoutEngine.layout(doc, new CssStyleSource(cssEngine), replacedResolver, viewportW, viewportH)` → 변경되지 않는 `LayoutResult`(문서 좌표, border box, `LayoutBox.Type` BLOCK/ANONYMOUS_BLOCK/INLINE_BLOCK/REPLACED/LINE/INLINE/TEXT/MARKER, `getBoxes(node)`, `boxAt(x,y)`, 내용 크기). 전체 재배치, 문서 스레드에서 호출(내부 64 MiB 스택 보조 스레드).
- 주의: JDK 6u45 의 `Font.getStringBounds`/`TextLayout` 이 히브리어/아랍어 등 복합 문자에서 `fontmanager.dll` 접근 위반으로 JVM 을 종료시킴 → 레이아웃은 글자별 advance 합으로 우회. 렌더러가 같은 텍스트를 그릴 때 같은 충돌 가능성이 있어 확인 필요.
- 한계: float/절대·고정 배치/표/flex/grid 는 P10, 인라인 `position:relative` 미적용, 양방향 줄의 인라인 가로 margin/padding 미적용. 체크: P09-01~03(P09-09 는 그리기 검증 후).

### 2026-11-16 · P18-02/07(일부) · 오디오 디코더 WAV/AIFF/AU/FLAC/Ogg/Vorbis

- 검증 (JDK 6u45, `scripts/pkgtest.sh aud "media" "media/audio"`): 76 passed / 0 failed(기반 7 + 오디오 69). AUD-A 파일 sourcecheck 0 위반(mp3/webp 작업 중 파일 제외).
- `AudioDecoders` 등록부(시그니처 우선, MIME 힌트), `BlockPcmSource`, `ChannelMixer`, PCM 계열(WAV PCM/float/A-law/μ-law/IMA·MS ADPCM/EXTENSIBLE, AIFF/AIFC, AU), Ogg 컨테이너, FLAC(네이티브+Ogg), Vorbis I. 시험용 인코더로 입력 생성(외부 파일 없음).
- 한계: Vorbis 는 자체 인코더 스트림으로만 확인. P18-07 은 MP3/AAC/Opus/WebM(AUD-B) 후 체크.

### 2026-11-16 · P08-01~09 · CSS 엔진 검증

- 검증 (JDK 6u45, `scripts/pkgtest.sh css "css dom net" "css"`): 131 passed / 0 failed. sourcecheck 106 파일 0 위반. 92 소스 파일 약 22k 줄.
- 내용: 토크나이저/파서(오류 복구), 스타일시트 모델·@import(순환/깊이 8/개수 64 제한)·@media/@supports/@layer(파싱만)/@font-face/@keyframes, UA 기본 스타일시트(Java 문자열 상수), 선택자 3/4(:has, An+B)와 querySelector 엔진(P08-09),
  값 자료형(calc/min/max/clamp, 색), 176개 longhand + 29개 shorthand, 캐스케이드(origin/importance/specificity/order, 표현 속성, style 속성, var() 순환 검출), 미디어 질의, `StyleResolver` 증분 무효화, 퍼징(무작위 4000, 변형 600, 5000단 중첩, 20k 규칙).
- 한계(docs/progress/css.md): 34개 속성은 파싱·저장만(grid, border-image-*, filter, will-change, contain 등), 논리 속성·3D 변환·clip-path·mask·@container·@property·@page 미지원(진단 후 버림), `@layer` 순서 미적용, `ex/ch` 는 글꼴 크기 절반 근사.
- 호스트 후속: `StyleSheetLoader` 구현(P04 요청 계층), `CssEngine.loadStyleSheets()` 호출, `ElementState` 와 `stateChanged()` 연결(P11). 체크: P08-01~09(P08-07 은 기능 표에서 화면 확인 전까지 부분 구현으로 유지).

### 2026-11-16 · P07 통합 · HTML 파서를 페이지 파이프라인에 연결

- 변경 파일: `core/{HtmlPageDocument,ParsingPageLoader}`(신규), `core/NetworkPageLoader`(HTML 은 `EncodingSniffer` 로 디코딩), `SwingWebPanel`(`ParsingPageLoader` 로 감쌈), `tests/.../core/ParsingPageLoaderTest`(5건), ARCHITECTURE §14, FEATURE_MATRIX CNT-01~03.
- 검증 (JDK 6u45): `pkgtest integ "core net storage dom html css content download @root" "core net @root"` 187 passed / 1 skipped(기존), `ParsingPageLoaderTest` 5 passed. 수신 원문(CRLF, 한글)은 변하지 않는다.
- 후속(dom 쪽 요청, HTML 작업자): `Element` 에 이름 검증 없는 속성 추가 API(`@click` 등 XML Name 이 아닌 속성이 버려짐), `cloneNode` 의 template 내용 복제.

### 2026-11-16 · P07-01~06,08 / P17-03 / P11-09(변환기·관리자) · HTML 파서, Markdown 변환기, 다운로드 팝업 검증

- HTML (`scripts/pkgtest.sh html "html dom net" "html"`, JDK 6u45): 63 passed / 0 failed. 토큰화 70상태, 삽입 모드 23개, adoption agency, foster parenting, template, SVG/MathML, 조각 파싱, 인코딩 판정(BOM/HTTP/meta/UTF-8 추측), 문자 참조 2231항목(tools/entitygen, 출처·조회일 기록), 문서 모드, 직렬화, `ParserListener`(script/style/img/base/meta refresh 통지, document.write 삽입, 일시 정지/재개). 자체 사례 256건. 외부 적합성 자료는 사용하지 않았다.
  체크: P07-01~06, 08. 미체크: P07-07(옛 요소/속성의 표시 규칙은 UA 스타일시트(P08-02)/레이아웃(P09) 필요), P07-09(P07 마지막 항목이므로 P07-07 후).
  조정자 후속: `core.TextDecoder` 를 `EncodingSniffer/DecodedText` 로 교체하고 응답 파싱을 `HtmlParser`/`ParserListener` 로 연결(docs/progress/html.md 통합 순서), `dom.Element` 에 이름 검증 없는 속성 추가 API(`@click` 같은 속성), `cloneNode` 의 template 내용 복제.
- Markdown (`pkgtest cdl "content download html core net storage dom @root" "content download"`): 52 passed / 0 failed(Markdown + 다운로드). CommonMark 0.31.2 예제 652건 + GFM 22건 전수 통과, 안전 모드(원시 HTML 이스케이프, 위험 스킴 무력화), 입력 8 Mi 문자/중첩 100단계 제한. 체크: P17-03. P17-04 는 컴포넌트 연결 후.
- 다운로드(P11-09): `SwingDownloadHandler/DownloadTask/SwingDownloadDialog/SafeFiles`, 파일명 정리, `.part-<난수>` 임시 파일, 안전 교체, 취소/실패 정리, 동시 8건, 헤드리스 거부. 자동 검증 27건 통과. SwingWebPanel 설치(`protected createDownloadPopup(DownloadRequest, DownloadControl)`, clean 시 cancelAll, dispose)와 실제 팝업 수동 확인 후 P11-09 체크.

### 2026-11-16 · P18-01~03(일부) · 이미지 디코더 PNG/APNG/GIF/JPEG/BMP/ICO

- 변경 파일: `src/org/duckdns/hjow/swingwebpanel/media/image/**`(PngDecoder 등, `ImageDecoders` 등록부), `media/MediaException`(CANCELLED 추가), `tests/src/org/duckdns/hjow/swingwebpanel/media/image/**`, `docs/progress/media-img-a.md`.
- 검증 (JDK 6u45, `scripts/pkgtest.sh mimg "media/image" "media/image"`): 75 passed / 0 failed(기반 7 + 이미지 68). 소스 검사는 IMG-A 파일 0 위반(WebP/오디오 작업 중 파일 제외).
- 결정/한계: 색 관리 없음(sRGB 로 간주), JPEG 산술 부호화/12비트/무손실은 UNSUPPORTED_FORMAT, 프레임 지연 10 ms 이하는 100 ms. 등록부는 webp/avif/svg 디코더를 리플렉션으로 찾는다.
- P18-01~03 은 WebP/AVIF/SVG/오디오가 끝날 때까지 미체크. `<img>` 연결, alt/URL 대체 표시는 P18-05/06.

### 2026-11-16 · P13-02~13, P14-11 체크 · JS 실행기 완료 검증

- 검증 (JDK 6u45, `scripts/pkgtest.sh jsall "js" "js"`): 580 passed / 0 failed / 0 skipped. ES2015 사례 목록 77/77(허용 목록 비어 있음), 적합성 표 510/510. `tools/sourcecheck` js/tests 0 위반.
- JS-CORE 완료 내용: eval/Function/strict 규칙(P13-11), 실행 제한·취소·RegExp 취소 훅 연결(P13-12), ES2015 체크리스트 시험(P13-13), 엄격 모드 꼬리 호출(14.6), `Function.prototype.caller/arguments` 제한 접근자, `NumberText`→`js.num`.
- 미체크: **P13-01** — 인터프리터/Environment/Binding/Ctx 는 분리되어 있으나 ES6 `Reference` 자료형이 별도 클래스가 아니다(식별자=환경+이름, 멤버=base+key 를 대입/갱신/delete/호출 코드 안에서 처리). 계획 문구와 문자 그대로 어긋나므로 `Reference` 클래스 도입을 후속 작업으로 남긴다.
- 알려진 차이(상세 docs/progress/js-core.md §9): 대입에서 프로퍼티 키 변환을 우변 평가 뒤에 수행(Chromium), `for (var x = 1 in o)` 는 SyntaxError, 반복자 `next` 를 단계마다 읽음. stringarray 의 `Support.poll()/checkStringLength` 는 `realm.getLimits()` 와 연결하는 것을 권장(BUILTIN-B 영역).

### 2026-11-16 · P12, P14-01~10 체크 · JS 값 모델/파서와 표준 내장 객체 통합 검증

- 통합 검증 (JDK 6u45, 작업 트리 전체 `scripts/pkgtest.sh jsall "js" "js"`): 577 passed / 0 failed / 0 skipped. 적합성 표 510개 항목 중 510 통과(`ConformanceTable`), ES2015 사례 목록 77건 중 76 통과 + 1건 허용 목록(꼬리 호출 14.6, 이유와 소유자 명시).
  `tools/sourcecheck --only forbidden` js/tests 0 위반(Rhino/javax.script/com.sun 없음 확인, P12-09).
- 체크: P12-01~09(JS-CORE 파서/값 모델), P14-01~10(BUILTIN-A~E 구현·검증). P14-11 은 꼬리 호출(14.6) 미구현 때문에 미체크(JS-CORE 에게 P13-12 와 함께 구현 요청 예정).
- 알려진 차이(상세는 docs/progress/es2015-conformance.md, js-builtins-*.md): ES2015 본문 403 으로 알고리즘은 지식 기반, 형식화 배열 길이 인수는 ToIndex(ES2017) 방식, WeakMap 값은 강한 참조(키만 약함), 정규식은 lookbehind/`\p{}`/이름 있는 그룹 미지원(ES2018),
  for-in 은 Proxy `enumerate` trap 을 호출하지 않음(ES2016 이후와 브라우저 동작).
- 남은 일: P13-11~13 (JS-CORE 재개 중), P13 체크박스는 JS-CORE 최종 보고 후 반영.

### 2026-11-16 · P19-03/04/06 · HTTP 캐시(조건부 요청과 304 처리)

- 변경 파일: `src/org/duckdns/hjow/swingwebpanel/net/{HttpCache,CacheControl,HttpDates}.java`(신규), `net/ResourceFetcher`(setCache/getCache, 캐시 경유 GET, 안전하지 않은 메서드 무효화), `net/ResourceRequest`(`CacheMode.PREFER_CACHE`, `copy()`),
  `net/ResourceResponse`(`isFromCache/isRevalidated`), `core/CacheOwner`(신규), `core/NetworkPageLoader`(이력 이동=PREFER_CACHE, clearCache), `core/BrowserSession`(clean 시 캐시 삭제), `SwingWebPanel`(컴포넌트별 캐시 설치),
  `tests/src/org/duckdns/hjow/swingwebpanel/net/HttpCacheTest.java`(16건), `tests/src/org/duckdns/hjow/swingwebpanel/CacheIntegrationTest.java`(6건), `TestServersTest`(스레드 종료 대기 추가: CPU 부하에서 시간 의존 실패), 문서
- 검증 (JDK 6u45, `scripts/pkgtest.sh cache3 "net core storage dom @root" "core net @root"`): 187 passed / 0 failed / 1 skipped(JRE 6 의 Origin 헤더 제한, 기존). sourcecheck 0 위반.
  시험은 서버의 요청 수와 헤더로 일반 이동/새로고침/강제 새로고침/조건부 요청/이력 이동을 구분한다(P19-06).
- 설계: ARCHITECTURE §13. 리디렉션을 거친 응답, Vary: Cookie, 스트리밍 응답은 저장하지 않는다.
- 남은 일: P19-01/02/05/07/08/09/10(이력 복원 정보, 프래그먼트 이동, 디코딩·레이아웃 캐시, POST 정책, 진행률 통합, 연속 이동 검증).

### 2026-11-16 · P16-02~07, P16-09 · Web Storage Java 저장소와 임시 파일

- 변경 파일: `src/org/duckdns/hjow/swingwebpanel/storage/*`(StorageLimits, StorageQuotaException, WebStorage, StorageListener(s), StorageEvent, StorageArea, SessionStorage, StorageFile, LocalStorageManager; StorageEntry 는 이전 커밋),
  `core/BrowserSession`(sessionStorage 필드, 공용 localStorage 관리자, clean/dispose 연결, 생성자 `(loader, listener, cookies, LocalStorageManager)`), `SwingWebPanel`(`getLocalStorage/getSessionStorage`),
  `tests/src/org/duckdns/hjow/swingwebpanel/storage/*`(StorageAreaTest, SessionStorageTest, LocalStorageManagerTest), `tests/src/org/duckdns/hjow/swingwebpanel/core/StorageIntegrationTest.java`, 문서(ARCHITECTURE §12, FEATURE_MATRIX, AGENTS 체크)
- 검증 (JDK 6u45, `scripts/pkgtest.sh storage "storage core net dom @root" "storage core @root"`): 100 passed / 0 failed / 0 skipped 수준(기반 시설 포함), sourcecheck 0 위반(storage/core/tests).
  시험 범위: 삽입 순서/key(i)/null·빈 문자열, 쿼터 정확성과 실패 시 불변, 컴포넌트별 sessionStorage 분리와 오리진 분리(스키마/포트 정규화), Java 조회 복사본, 통지(변경 주체 제외·값 동일 시 무통지·clear·리스너 제거),
  불투명 오리진 SecurityError, classpath 오리진 공유, 파일 형식(식별자/버전/UTF-8/CRC/잘림/제한), 영속성과 한글·서로게이트, 외부 삭제(빈 저장소로 처리·복구 안 함), 손상 파일 5종 초기화, 외부 교체 재로딩,
  동시 쓰기 6스레드×40항목 무손실, 임시/백업 파일 미잔존(JRE 6/Windows 의 rename 실패 경로 실행), 전체 쿼터, 다른 파일의 독립, clean 이 모든 컴포넌트의 공용 저장소를 비움, dispose 뒤 빈 조회, 약한 리스너/컴포넌트 수거 가능성.
- 설계 결정: 파일이 원본이며 매 연산 전에 (존재, 수정 시각, 길이)를 비교해 다시 읽는다(외부 삭제/교체/손상 대응). 쓰기 실패 시 메모리가 기준. 불투명 오리진은 SecurityError. 상세는 ARCHITECTURE §12.
- 남은 일(P15 연결 후): P16-01(JS `Storage` 객체와 named property 접근, `QuotaExceededError` 변환), P16-08(같은 오리진의 다른 문서로 DOM `storage` 이벤트 전달), P16-10(통합 최종 검증, 실제 별도 프로세스 분리는 파일 이름 고유성과 서로 다른 파일 독립 시험으로 대체 — 프로세스를 띄우지 않음).

### 2026-11-16 · P06-01~09 · DOM 자료 구조와 이벤트 모델

- 변경 파일: `src/org/duckdns/hjow/swingwebpanel/dom/*`(36개 클래스: Node/Document/Element/Attr/CharacterData 계열, ElementCollection(s), ClassList, NamedAttributeMap, Event/CustomEvent/EventTarget/EventListener, MutationRecord/DomMutationListener, SelectorEngine/MarkupSupport/ElementFactory 훅, DomException/Namespaces),
  `tests/src/org/duckdns/hjow/swingwebpanel/dom/*`(TreeMutationTest, NodeApiTest, EventTest, DomTestSupport), 문서
- 검증 (JDK 6u45, `scripts/pkgtest.sh dom "dom" "dom"`): 42 passed / 0 failed (기반 시설 7건 포함, DOM 35건). 트리 연결, 삽입/교체/제거/이동, 순환·문서 규칙·조각, adopt/import/clone, 위치 비교, textContent(마크업 해석 없음), 문자 데이터(UTF-16),
  이름/네임스페이스 규칙(HTML 소문자·대문자 tagName, XML 대소문자 보존, NamespaceError), 속성/Attr/classList, 라이브 컬렉션(삽입·제거·속성 변경 뒤 갱신, 호환 모드), id 색인, 변경 기록(connected/detached),
  이벤트(캡처·대상·버블 순서와 단계, 취소/passive, stopPropagation, 중복/once/제거, 전달 중 추가·제거, 예외 격리, 재진입, 문서→window, 경로 고정) 포함. sourcecheck 0 위반.
- 설계: 선택자/마크업/HTML 요소 클래스는 `Document` 에 설치하는 서비스(없으면 NotSupportedError). 문서 변경 버전으로 라이브 컬렉션과 id 색인을 지연 갱신. 변경 리스너는 `connected` 플래그를 받아 분리된 하위 트리 변경에 레이아웃 작업을 하지 않게 한다.
- 알려진 한계: `Attr` 는 노드가 아님(DOM 표준 최신과 일치). Range/Selection/TreeWalker(P20-03), MutationObserver API(P15-11), `innerText`, 섀도 DOM 은 없음.

### 2026-11-16 · P04/P05 통합 · 네트워크 계층을 컴포넌트에 연결

- 변경 파일: `src/org/duckdns/hjow/swingwebpanel/core/{NetworkPageLoader,ErrorPages,TextDecoder,DownloadRequiredException,DownloadHandler}.java`, `BrowserSession`(쿠키 저장소, 다운로드 핸들러, 다운로드 판정 처리),
  `SwingWebPanel`(표준 로더, `getCookies()`, 기본 `configureSsl` = `DefaultSslConfigurer`), `tests/src/org/duckdns/hjow/swingwebpanel/NetworkIntegrationTest.java`, `tests/resources/org/duckdns/hjow/swingwebpanel/testdata/hello.html`, 문서
- NET 작업자 결과 검증: `scripts/pkgtest.sh net "net" "net"` → 99 passed / 0 failed / 1 skipped(JRE 6u45 가 `Origin` 요청 헤더를 못 보냄, 시험이 이유를 출력), sourcecheck 0 위반.
- 통합 검증 (JDK 6u45, `scripts/pkgtest.sh core "core net storage @root" "core @root"`): 69 passed / 0 failed. 새 통합 사례 16건: HTTP 원문 보존(CRLF·한글), UA/추가 헤더 덮어쓰기와 전송, 404 서버 본문 유지/500 생성 페이지,
  리디렉션 최종 URL 한 건, 쿠키 저장·전송·clean 유지·dispose 삭제·컴포넌트 분리, `refresh(true)` 의 `Cache-Control: no-cache`, 금지 스킴이 네트워크에 닿지 않음, 연결 실패 오류 페이지,
  재정의한 `configureSsl` 호출과 HTTPS 성공, HTTPS 실패 시 평문 HTTP 재시도(최종 URL 이 http), FTP 목록/파일/404, classpath 페이지/404, 다운로드 판정(첨부/표시 불가 MIME → 페이지·URL·이력 불변, 핸들러 전달),
  이미지 주소의 생성 문서, Content-Type 없는 응답의 판별과 meta 문자셋(EUC-KR).
- JRE 6 확인된 제한(NET 작업자 실측): 지원 프로토콜 `[SSLv2Hello, SSLv3, TLSv1]`, 기본 선택 TLSv1, TLS 1.2/SNI 없음 → 요즘 HTTPS 사이트는 실패하고 http 재시도로 이어질 수 있다(P22-07 기록 필요).
- 설계 메모: `TextDecoder` 는 임시 해독기(P07-01 에서 정식 인코딩 판정으로 교체). `ErrorPages` 는 임시 생성기(P17-06 에서 content 계층으로 교체). 다운로드 팝업과 저장은 P11-09, 캐시는 P19.
- 미해결: 연결 수립 중 취소는 연결 제한 시간(15초)까지 걸릴 수 있음. 공개 접미사 목록이 없어 쿠키 Domain `co.kr` 거부 불가. FTP 디렉터리 링크 클릭 이동은 렌더러 후 재검증.

### 2026-11-16 · P03-01~07 · 컴포넌트 골격과 페이지 상태 관리

- 변경 파일: `src/org/duckdns/hjow/swingwebpanel/SwingWebPanel.java`, `src/org/duckdns/hjow/swingwebpanel/core/*`(BrowserSession, NavigationController, History, PageSnapshot 등 15개), `src/org/duckdns/hjow/swingwebpanel/storage/StorageEntry.java`,
  `tests/src/org/duckdns/hjow/swingwebpanel/core/*`(FakeLoader, TestSupport, BrowserSessionTest, HistoryNavigationTest, LifecycleTest, HyperlinkDispatcherTest), `tests/src/org/duckdns/hjow/swingwebpanel/SwingWebPanelTest.java`,
  `tests/src/org/duckdns/hjow/swingwebpanel/testing/selftest/JarContentTest.java`, `examples/src/.../BlankPageExample.java`, `examples/run.sh`, `scripts/pkgtest.sh`(-sourcepath 로 필요한 클래스만 컴파일, `@root`), `test.sh/bat`(-Dswp.jar), 문서
- 설계: 읽기는 이동마다 독립 데몬 스레드(취소를 무시하는 로더가 새 이동을 막지 않음), 확정은 컴포넌트당 단일 문서 스레드에서 요청 번호 확인 후 수행, 통지는 EDT. `PageLoader` 전략 인터페이스로 이후 단계(P04 네트워크, P07~P09 파싱·렌더링)를 연결한다.
  기본 로더는 거짓 성공 없이 네트워크 주소에 501 "미구현" 오류 페이지를 준다. `getCookies()`/`getLocalStorage()`/`getSessionStorage()` 는 연결 전까지 빈 값이며 기능 표에는 미구현으로 둔다.
- 검증 (JDK 6u45, `scripts/pkgtest.sh core "core storage @root" "core @root"`): 53건 통과/0 실패/0 건너뜀 (기반 시설 7건 포함). 오래된 응답 폐기와 자원 해제, 이력 경계/분기/리디렉션/복원, 새로고침, clean/dispose 반복,
  8 스레드 동시 호출 일관성, 100개 컴포넌트 반복 생성·폐기 후 스레드 정리, EDT 호출, 속성 통지 순서/EDT, Scrollable 정책, 리스너 제거를 포함한다.
  `examples/run.sh BlankPageExample --smoke` 를 JDK 6 에서 실행: `smoke OK page=about:text status=Done progress=100 histories=[about:blank, about:text]` (실제 Swing 창 1초 표시).
- 실행 중 발견·수정한 결함: clean/dispose 시 현재 페이지 문서가 두 번 해제됨, 단일 읽기 스레드가 취소 무시 로더에 막힘(→ 이동별 스레드로 변경), 시험의 전역 카운터 경합.
- 주의: 머신 CPU 가 다른 작업자들 때문에 100% 가 될 때가 있어 시험 시간이 크게 흔들린다. 시간 가정이 있는 시험(스레드 정리 대기 등)은 넉넉한 제한을 둔다.
- 미완료: P02-06(NET 작업자 확인 후 체크), P02-08/09(저장소 전체 sourcecheck 0 위반일 때 체크).

### 2026-11-16 · P02-07/08/09 · 소스 규칙 검사 도구 sourcecheck

- 변경 파일: `tools/sourcecheck/**`(Java 6 소스 7개, build/run sh·bat, AGENTS.md, README.md), `tests/src/org/duckdns/hjow/swingwebpanel/testing/TestRunner.java`·`tools/webfetch/src/webfetch/WebFetch.java`(반복문 한국어 주석 추가), `docs/ARCHITECTURE.md`(도구 목록)
- 검증 결과 (JDK 6u45): `tools/sourcecheck/build.sh` 성공, `run.sh --selftest` → 불량 샘플(Javadoc 누락/영어만, 반복문 주석 누락, javax.script, Runtime.exec, native, 람다, 다이아몬드, FileReader, BOM, 깨진 UTF-8, sh CRLF, bat UTF-8, bat LF, .dll)이 모두 보고되고 종료 코드 1, 양호 샘플 종료 코드 0.
  내 소유 파일(tools, scripts, docs, AGENTS.md, 루트 스크립트, `tests/src/org/duckdns/hjow/swingwebpanel/testing`의 내 클래스, `src/org/duckdns/hjow/swingwebpanel/core`)에 대한 전체 검사: 0 위반.
- 발견한 환경 문제: 이 개발 환경의 Write/Edit/Bash 입력은 `\uXXXX`(서로게이트 제외)를 **실제 문자로 바꾸어 저장**한다(예: `﻿`, ` `, `\u000A`). Java 문자열에 이스케이프 텍스트를
  넣으려면 `"\\u0041"` 로 쓰고, 특수 문자는 `(char) 0x2028` 로 쓴다. `invisible-char`/`replacement-char` 규칙으로 감지한다. 작업자 3명에게 통보했다.
- 아직 확인하지 못한 것: 작업자가 작성 중인 소스(`js`, `net`, 시험 서버)는 검사기 기준을 맞추도록 안내했으나 최종 검사는 각 작업 완료 시 수행한다.

### 2026-11-16 · P02-01/04/05 · 패키지 구조, 빌드/테스트 스크립트, 자체 검증 실행기

- 변경 파일: `src/org/duckdns/hjow/swingwebpanel/**/package-info.java`(13개), `src/org/duckdns/hjow/swingwebpanel/core/Version.java`, `scripts/jdk6.sh|bat`,
  `build.sh|bat`, `test.sh|bat`, `tests/src/org/duckdns/hjow/swingwebpanel/testing/*`(Check, TestRunner 등), `tests/src/.../selftest/*`, `examples/`, `tests/resources/`
- 검증 결과 (JDK 6u45 `javac 1.6.0_45`, 2026-11-16):
  - `./test.sh` → 빌드 OK, 6 passed / 0 failed, 의도적 실패 스위트 종료 코드 1 확인, 스크립트 종료 코드 0.
  - `test.bat` (cmd) → 동일하게 통과. `Version.class` major version 50 (Java 6).
  - `build/swingwebpanel.jar` 에는 `org/duckdns/hjow/swingwebpanel/**` 제품 클래스만 있고 테스트/도구 클래스 없음.
  - `JAVA6_HOME` 이 JDK 8 이거나 없는 경로이면 sh/bat 모두 종료 코드 1 (조용한 대체 없음). `SWP_ALLOW_NON_JDK6=1` 일 때만 경고와 함께 사용.
- 참고: JDK 8 로 `-source 1.6` 컴파일 시 `bootstrap class path not set` 경고가 난다. 다른 JDK 로 Java 6 API 호환을 검사하려면
  `-bootclasspath <JDK6>/jre/lib/rt.jar` 가 필요하다(target 옵션만으로 JRE 6 API 호환이 증명되지 않는다). JDK 25 는 `-source 6` 자체를 지원하지 않는다.
- 미완료: P02-06(시험 서버), P02-07/08/09(인코딩/금지 API/Javadoc 검사 도구). 

### 2026-11-16 · P00 시작 · 웹 조회 도구와 규격 판본 확인

- 변경 파일: `.gitignore`, `.gitattributes`, `tools/webfetch/**`, `docs/*.md`
- 실행한 검증:
  - `tools\webfetch\build.bat` (JDK 6u45) → 종료 코드 0, `WebFetch.class` major version 50 확인.
  - JRE 1.6.0_45 로 `https://www.w3.org/TR/2014/REC-html5-20141028/` 조회 →
    `SSLHandshakeException: Received fatal alert: handshake_failure`, 종료 코드 2. 평문 HTTP(`http://example.com/`)는 성공.
  - JRE Zulu25.28+85-CA 로 같은 URL 조회 → 상태 200 (HTTPS 조회는 새 JRE 로 실행).
  - 조회한 규격(조회일 2026-11-16, 새 JRE 사용):
    - W3C HTML5 Recommendation 2014-10-28 (`https://www.w3.org/TR/2014/REC-html5-20141028/`) 200.
    - CSS Snapshot 2026, W3C Group Note 2026-06-22 (`https://www.w3.org/TR/2026/NOTE-css-2026-20260622/`) 200.
    - DOM Standard, Living Standard — Last Updated 15 November 2026 (`https://dom.spec.whatwg.org/`;
      `https://www.w3.org/TR/dom/` 은 이곳으로 리디렉션됨) 200.
    - ECMA-262 6th edition: HTTP 403 (위 미해결 사항 참조).
- 확인하지 못한 것: ECMA-262 6.0 본문, Chromium 소스 열람 도구 동작(필요 시점에 확인).
