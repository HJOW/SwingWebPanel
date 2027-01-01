# 프로젝트 목표

java Swing 에서 사용할 수 있는 웹브라우저 컴포넌트 개발.

# 목표 - 지원 기능

* HTML5 지원 (이전 버전 모두 지원)
* CSS3, ES2026 지원 (DOM 객체 및 DOM 이벤트 모두 지원해야 함, 이전 버전의 ES 호환 필요), 하이퍼링크 지원
  자바스크립트 엔진 및 DOM 및 렌더링 엔진의 자체 개발이 필요
  ES 2026 규격은 docs/es2026 내 문서 참고
* HTML 웹 표준에서 지원하는 이미지, 오디오 모두 지원 
  (Java 6 기본 지원 이미지 및 오디오를 제외한, 이미지 담당 모듈 및 오디오 담당 모듈 분리, 해당 모듈 없어도 해당 이미지와 오디오는 미지원 컨텐츠로 표시된 채 나머지 기능은 동작하도록 구현. AAC코덱 및 상용라이선스 필요한 포맷 제외.)
  비디오는  AV1, VP9, VP8 코덱에 한해 CPU연산 방식으로 지원하도록 함 (마찬가지로 비디오 담당 모듈 분리, 해당 모듈 없어도 해당 컨텐츠는 미지원 컨텐츠로 표시된 채 나머지 기능은 동작하도록 구현. nativebridge 모듈은 이 제약에서 예외.)
* 이미지, 오디오 URL 접근 실패 시 해당 위치에 미지원 URL 표시 및 alt 태그 존재 시 alt 내용 출력
* 웹 어셈블리 기능 별도 모듈로 분리하여 구현
  해당 모듈이 없어도 웹 어셈블리 기능 미지원할 뿐 나머지 기능은 동작하도록 구현
* 메소드 지원
- setUserAgent(String agent)
  User-Agent 값 지정
  User-Agent 값은 기본적으로 `swingwebpanel/<메이저>.<마이너> (<OS 정보>) <추가사항>` 을 사용하며, "<추가사항>" 자리에 들어갈 값을 변경하는 데 사용.
  앞의 내용은 변경할 수 없음.
- getUserAgent()
  User-Agent 값 반환
  User-Agent 값은 기본적으로 `swingwebpanel/<메이저>.<마이너> (<OS 정보>) <추가사항>` 을 사용하며, "<추가사항>" 자리에 들어가는 값만 반환.
- setPage(String url)
  해당 URL 페이지 호출, URL스키마 "classpath://" 사용 시 클래스패스 경로 내 html 파일 호출
  "about:blank" 입력 시 빈 페이지 호출
- getPage()
  현재의 URL 반환. setContent 메소드로 컨텐츠를 임의로 입력한 경우 "about:text" 반환
- setJavascriptEnabled(boolean enabled)
  자바스크립트 활성화 여부 지정
- back()
  히스토리 1칸 뒤로가기 호출 (더 이상 뒤로 갈 페이지가 없는 경우 아무 동작 안 함)
- back(int n)
  히스토리 n칸 뒤로가기 호출 (더 이상 뒤로 갈 페이지가 없는 경우 아무 동작 안 함)
- forward()
  히스토리 1칸 앞으로 가기 호출 (더 이상 앞으로 갈 페이지가 없는 경우 아무 동작 안 함)
- forward(int n)
  히스토리 n칸 앞으로 가기 호출 (더 이상 앞으로 갈 페이지가 없는 경우 아무 동작 안 함)
- getHistories()
  페이지 이동 히스토리를 Vector 에 담아 반환 (원소는 String)
- refresh()
  페이지 새로 고침
- refresh(boolean force)
  페이지 새로 고침, force 를 true 입력 시 캐싱된 컨텐츠도 강제로 새로 고침
- getContent()
  웹브라우저 컴포넌트에 현재 출력된 컨텐츠 텍스트 반환 (String)
  화면에 표시되는 내용이 아닌 브라우저가 받는 컨텐츠 내용을 반환해야 함. (웹페이지 출력 중인 경우 수신받은 HTML문을 반환)
- setContent(String content, String contentType)
  웹브라우저 컴포넌트에 컨텐츠 출력 (contentType 에는 Mime Type 입력)
  text/html, text/plain, text/markdown, application/xhtml+xml 지원
- getStatusText()
  상태바 메시지를 문자열로 반환
- getProgress()
  상태바의 진행상태바 값을 정수로 반환, 단 indeterminates 인 경우 -1 반환
- addHyperlinkListener(HyperlinkListener listener)
  하이퍼링크 이벤트 리스너 등록, javax.swing.event.HyperlinkListener 타입 이용
- removeHyperlinkListener(HyperlinkListener listener)
  하이퍼링크 이벤트 리스너 제거
- removeHyperlinkEvents()
  이 객체에 연결된 하이퍼링크 이벤트 모두 제거
- clean()
  "about:blank" 호출 (페이지 비우기) 및 캐시 전부 삭제
  Storage API 로 저장된 컨텐츠도 모두 삭제
- dispose()
  위 clean 메소드 호출 후 연결된 하이퍼링크 이벤트를 비롯해 이 객체에 연결된 모든 이벤트 제거
- addHeaders(Map headers)
  추가 헤더값 지정 (서버에 요청 시 헤더 포함)
  Map 은 java.util.Map 타입이며 키와 값 모두 String 타입으로 지정
  이 메소드 사용 시, 이미 추가된 헤더값을 삭제하지 않고 덮어쓰기로 적용해야 함
  User Agent 값은 이 메소드로 변경할 수 없음
- getHeaders()
  추가된 헤더값 정보를 Map 타입으로 반환 (키와 값 모두 String)
  User Agent 값은 이 메소드로 조회할 수 없음
- getCookies()
  현재 쿠키값 전부 하나의 문자열로 반환
- getLocalStorage()
  Storage API 의 localStorage 로 저장된 컨텐츠를 Collection 으로 반환
- getSessionStorage()
  Storage API 의 sessionStorage 로 저장된 컨텐츠를 Collection 으로 반환
* JScrollPane 을 통한 스크롤 지원
* Storage API 지원
- sessionStorage 는 이 웹브라우저 컴포넌트 하나 당 개별로 메모리 상에 저장
  이 컴포넌트 사용 중지 (GC될 때) 시 같이 사라져야 함
- localStorage 는 프로세스 당 개별로 저장 (임시 파일 경로상에 저장)
  따로 삭제할 필요는 없음 (OS의 임시 파일 삭제 기능으로 삭제되도록)
  외부에서 삭제되더라도 별다른 조치 하지 않음 
  단, 이 객체 사용으로 localStorage 를 불러와야 할 때 파싱 실패 시에는 초기화 후 사용해야 함
* 404, 500 등 오류 코드 발생을 대비하여 오류 페이지 구현
* ftp:// 프로토콜 호출 시 해당 주소로 ftp 접근 (anonymous 사용), 접근 실패 시에는 404 처리, 성공 시에는 파일 목록 출력, 디렉토리는 하이퍼링크로 출력하여 클릭 시 해당 디렉토리로 접근할 수 있어야 함. 디렉토리 접근 시 최상위에 "../" 하이퍼링크 출력하여 상위 디렉토리로 이동도 지원해야 함
* http://, https:// 및 ftp://, classpath://, file:, blob:, data:, javascript: 스키마만 지원, mailto 및 기타 스키마는 미지원
* SSL은 현재의 JRE 에서 지원하는 버전을 사용하며, 단 SSL 처리 메소드를 별도로 분리 및 protected 로 지정하여 오버라이드할 수 있도록 구현. https 접근 실패 시 http 접근 시도.
* 3D 가속 기능 미지원, webgl 및 webgpu 미지원, 2D 캔버스는 지원.
  nativebridge 모듈의 경우 예외.
* 링크 클릭 시 파일 다운로드가 필요한 경우를 위해 Swing 기반 다운로드 팝업이 구현되어야 한다.
* 데스크톱 앱 서브프로젝트의 윈도우, 리눅스 배포판 (윈도우용은 zip, 리눅스용은 tar.gz 로 생성, 실행용 bat, sh 파일 내장) 을 생성하는 bat, sh 스크립트 개발.
  베포판에 내장된 bat, sh 실행 시, PATH 환경변수에 자바가 없는 경우 JAVA_HOME 환경 변수를 통해 실행을 시도하고, 모두 실패 시 Java 설치를 안내 (콘솔로)하고 끝낸다.
* html, htm, xhtml 이 아닌 대상을 가리키는 URL 로 접속하거나, 해당 URL로 iframe 또는 대화상자가 뜨는 경우, 
  재생 가능한 컨텐츠 (오디오, 비디오 (비디오 모듈 사용 가능하면서 지원 코덱인 경우), 텍스트 (txt, csv, xml, json, log), PDF 문서) 인 경우
  다운로드되는 대신 대상 화면 (URL로 접속한 경우 웹 컨텐츠가 출력되는 곳에, iframe 에 URL 이 뜨는 경우 iframe 내부에, 대화상자도 마찬가지)
  에 컨텐츠가 출력되어야 한다. 
  이 때 일부 컨텐츠의 경우 컨텐츠 전용 컨트롤러도 같이 떠야 한다. 
  (오디오나 비디오의 경우, 클릭 가능한 진행막대바와 재생, 일시정지, 다운로드 버튼, PDF의 경우 페이지 번호 입력칸, 이전 페이지, 다음 페이지, 확대, 축소, 다운로드, 인쇄 버튼)
  해당 컨텐츠 출력 영역을 마우스 우클릭하여 컨텍스트 메뉴에서 다운로드할 수 있어야 한다.
  html, htm, xhtml 및 텍스트 컨텐츠 출력 시 컨텐츠 영역 마우스 우클릭 시 (단 마우스 우클릭 이벤트 따로 지정 안된 곳만 해당) 소스 보기 선택이 가능하여야 한다.
  (소스 보기 창 따로 구현 필요)
  PDF 뷰어 기능은 코드 양이 상당할 것으로 추정되므로, 별도 모듈로 분리하고 선택적으로 사용할 수 있도록 개발한다.
* Swing 용 웹 브라우저 컴포넌트 외에, 비디오 플레이어 컴포넌트, 오디오 플레이어 컴포넌트, PDF뷰어 컴포넌트 클래스 또한 제공.
* 개발자 도구 지원
  Swing 웹 브라우저 컨트롤 클래스에 메소드를 추가하여, 개발자 도구 창을 띄우거나 닫는 기능을 제공.
  데스크톱 앱 서브프로젝트에서는 F12 키를 눌러 개발자 도구 창을 띄우도록 한다.
  개발자 도구는 크로미움 브라우저의 개발자 도구의 기능을 일부 벤치마킹하여, 소스 보기 (검색 기능), 콘솔, 네트워크 탭을 구현한다.
  자바스크립트 브레이크 포인트 기능은 아직 지원하지 않도록 한다.
* Web SQL 은 지원하지 않는다. FileSystem API 는 구현은 해놓되 기본 비활성화된 상태로 필요 시 메소드를 통해 활성화해 사용하도록 구현한다.
* nativebridge (네이티브 브릿지) 모듈 개발. nativebridge 에는 Windows x64, ARM64, Linux x64, ARM64 용 dll/so 를 내장하여 시스템 네이티브 기능을 지원하도록 한다. 이를 통해 webgl, webgl2 를 추가 지원하며, 다양한 코덱의 비디오 재생을 지원 (단 nativebridge 모듈 안에 코덱 디코딩을 구현하지 않고 시스템에 설치된 컨트롤을 사용한다.) 한다. 비디오 담당 모듈이 같이 사용 가능한 경우 (기능중복 시) nativebridge 쪽을 이용해 비디오 재생이 되도록 구현한다. nativebridge 또한 모듈로, nativebridge 없이도 다른 기능이 정상 동작하여야 하며, 데스크톱 앱 예제에서는 설정 화면 내에서 nativebridge 기능을 비활성화할 수 있어야 한다.
  nativebridge 모듈은 전체 프로젝트 빌드 시 빌드 대상에서 제외하고, 빌드가 필요한 경우 nativebridge 서브프로젝트 디렉토리에서 빌드 명령을 따로 내리도록 프로젝트를 구성한다.

# 주의사항

* Java 6 이상 버전 지원해야 하며, JRE 6 에서 동작해야 함.
* com.sun 관련 패키지는 사용하지 말 것
* 클래스, 메소드, 필드, 상수에 javadoc 주석이 영어와 한국어로 달려야 함. 
  이 때, 해당 객체의 설명과 사용 방법이 주 내용이 되어야 함.
* 반복문 및 중요 분기문에 한국어 주석으로 설명이 달려야 함. (이 때는 영어 주석은 달 필요 없음)
* java 소스, md 문서, sh 파일은 UTF-8 캐릭터셋 사용, bat 파일은 MSWIN949 사용
* 네이티브 코드 (C/C++ 등) 는 사용하지 않는다. (nativebridge 모듈의 경우 예외)
* 작업 단위마다 git 에 commit 을 수행한다. (push 는 사용자에게 맡긴다.)
  commit 메시지는 한 줄로, 앞에 YYYYMMDD 형식 날짜를 붙이고 3자리 번호를 붙인 후 그 뒤 한 줄로 요약 내용을 적는다.
* 웹 브라우징 등 특수 기능이 필요한 경우, tools 디렉토리 하위에 도구를 만들고 활용한다.
  이 때 도구는 Java 6 언어로 작성한다.
  도구 작성 시 해당 디렉토리에 AGENTS.md 및 README.md 문서를 작성해 도구 사용법을 설명해야 한다.
  AGENTS.md 는 다른 AI를 위해, README.md 는 사용자를 위해 작성한다. (README.md 는 한국어로 작성한다.)
* 외부 라이브러리 의존성 없이 개발. (nativebridge 모듈은 에외)
* 이 문서에서 "프로젝트 목표", "목표 - 지원 기능", "주의사항" 단락은 수정하지 않는다.
* AI 프롬프트 응답은 한국어로 한다.

# 참고 자료

* Chromium Project - https://github.com/chromium/chromium.git
  (소스 코드 전체 Clone 시 중간에 접속이 끊긴다. 웹 브라우저로 접속하여 내용을 봐야 할 것 같다.)

* JDK 1.6 (Java 6 지원) 설치 경로는 보편적으로 "C:\Program Files\Java\jdk1.6.0_45" 에 설치된 경우가 많다.

# 개발 계획

2026-12-29 추가한 P68~P75는 선택형 `nativebridge`의 개발 계획이다. 아래 순수 Java 원칙과 이전 단계의 3D·비디오 제한은 기본 구성에 계속 적용한다. 예외 범위는 공통 작업 규칙과 P68에 정한다.

이 계획은 외부 라이브러리, Rhino 등 기존 엔진, 네이티브 코드(C/C++, JNI 등) 없이 JavaScript, DOM, HTML 파서, CSS 처리기와 렌더링 엔진을 순수 Java로 직접 개발하는 것을 전제로 한다. Java 6은 이 엔진을 실행하는 Java 코드의 호환성 기준이며, JavaScript의 지원 목표는 **ES2026(ECMA-262 제17판, June 2026) 및 이전 버전의 ECMAScript(ES1~ES5.1, ES2015~ES2025) 하위 호환**이다(2026-11-25 상단 목표를 ES6에서 ES2026으로 상향). 개발은 1차 기반 단계(P12~P14: ES2015/ES6)와 2차 확장 단계(P28-01~05: ES2016~ES2022) 위에 3차 완성 단계(P29: ES2023~ES2026 전체 규격·잔여 항목·이전 판본 하위 호환)를 쌓는 순서로 진행한다. 단계별 부분 구현은 허용하지만, 부분 구현을 HTML5/CSS3/ES2026 전체 지원으로 표시해서는 안 된다.

## 계획 사용 방법과 완료 표시

작업 번호 `P00-01` 등의 번호를 유지한다. `[ ]`는 미완료이며, 구현과 해당 검증이 모두 끝났을 때만 `[x]`로 바꾼다. 계획을 읽거나 클래스의 빈 틀만 작성한 상태는 완료가 아니다. 단계의 마지막 완료 항목은 그 단계의 모든 작업과 검증이 끝나야 체크한다.

후속 AI는 매 작업 시작 시 이 문서와 `docs/PROGRESS.md`를 읽고, 선행 단계가 완료된 첫 번째 미완료 항목을 선택한다. 해당 항목에서 사용하는 규격과 관련 클래스, 기존 검증 자료를 읽은 뒤 작은 단위로 구현한다. 작업 후 변경한 파일, 검증 명령과 결과, 아직 실패하는 사례, 다음 작업 번호를 `docs/PROGRESS.md`에 기록하고, 그 작업 단위를 아래 공통 작업 규칙에 따라 git에 commit한다. 검증 환경이 없으면 그 항목은 미완료로 남기고 필요한 환경을 기록한다.

한 항목이 여러 클래스나 많은 규격 기능으로 나뉘면 구현 전에 `P13-09-a` 같은 하위 번호로 체크리스트를 추가한다. 각 하위 항목에도 입력 사례, 기대 결과, 구현 파일과 완료 조건을 적는다. 상위 항목은 모든 하위 항목을 검증한 뒤 체크한다. 클래스 이름과 패키지는 이 계획의 기본안이며, 변경할 때는 구조 문서와 기능 표의 경로를 함께 갱신한다.

검증 환경이 없거나 요구사항 충돌로 진행할 수 없는 항목은 필요한 조건을 기록하고 미완료로 유지한다. 같은 실패를 반복하지 말고, 그 항목에 의존하지 않으며 선행 조건이 충족된 다음 작업을 진행한다. 일부 항목을 먼저 구현해도 단계/전체 완료 조건은 생략하지 않는다.

상단 요구사항은 유지한다. 이 계획에서 정한 기본 동작은 문서에 정의되지 않은 부분에 대한 구현 계약이다. 요구사항과 실제 구현이 충돌하면 해당 기능을 완료 처리하거나 요구사항을 임의로 축소하지 말고, 충돌 원인과 수정 방안을 인계 문서에 기록한다.

### 공통 작업 규칙

상단 "주의사항"과 "참고 자료"를 작업 절차에 적용하는 방법이다. 모든 단계의 모든 항목에 적용한다.

**상용 코덱과 검증 범위 (2026-12-16 사용자 결정)**

- H.265(HEVC), AAC 등 상용 라이선스가 필요한 코덱의 구현은 개발 범위에서 제외한다. 기존 전용 구현이 있으면 기본 Maven 및 배포에서 분리된 `commercialCodecs`로 옮긴다. 범용 컨테이너 파서에서 형식 표지를 식별하거나 미지원 응답을 처리하는 코드는 계속 사용한다.
- 현재 환경에서 확인할 수 없는 사항은 검증을 생략하고 확인하지 못한 항목을 기록한다. 이 경우 미확인 결과를 통과로 기록하지 않는다.

**git commit**

- 작업 번호(또는 하위 번호) 하나를 끝냈을 때, 검증 가능한 중간 상태에 도달했을 때, 문서만 고쳤을 때를 각각 하나의 작업 단위로 보고 `docs/PROGRESS.md`를 갱신한 뒤 commit한다. push는 하지 않고 사용자에게 맡긴다.
- commit 메시지는 본문이나 추가 줄 없이 한 줄로 쓴다. `YYYYMMDD` 날짜, 3자리 번호, 요약 순서로 적는다. 번호는 같은 날짜 안에서 `001`부터 1씩 늘리며, 그날의 마지막 번호는 `git log --oneline`으로 확인한다. 예: `20261116-001 P00-01 작업 추적 문서 작성`.
- 요약에는 가능하면 작업 번호를 넣는다. 검증이 실패한 상태를 commit할 때는 PROGRESS의 미해결 사항에 기록하고 해당 항목을 완료로 체크하지 않는다.

**네이티브 코드 금지와 선택형 nativebridge 예외**

- `nativebridge` 모듈 바깥의 제품, 테스트, 도구에는 C/C++ 등의 네이티브 소스, JNI(`native` 메서드, `System.loadLibrary`/`System.load`), JNA 같은 네이티브 연결 라이브러리, `.dll`/`.so`/`.dylib` 파일을 넣지 않는다. 배포판은 선택한 경우에만 이 모듈의 JAR를 포함할 수 있다.
- `nativebridge` 안에서만 WebGL·WebGL2 하드웨어 가속과 시스템 비디오 재생에 필요한 네이티브 코드, JNI, DLL·SO와 외부 라이브러리를 허용한다. 사용한 라이브러리의 버전·용도·배포 조건을 기록한다. H.264·H.265 등은 시스템에 설치된 재생 기능을 호출한다. 이 모듈에서 코덱을 구현하거나 디코더를 동봉하지 않는다. 상용 코덱 구현 제외 규칙은 유지한다.
- 위 예외를 제외하고 미디어 디코더, 글꼴 처리, 네트워크, 렌더링 중 JRE 표준 공개 API가 제공하지 않는 부분은 순수 Java로 직접 구현한다. Java2D, ImageIO, Java Sound, JSSE 등 JRE 표준 공개 API의 호출은 허용하며, 그 API를 구현하는 JRE 내부는 이 금지의 대상이 아니다.
- 제품 코드는 `Runtime.exec`/`ProcessBuilder`로 OS 프로그램, 외부 브라우저, 코덱 실행 파일을 호출하여 기능을 대신하지 않는다.

**도구(`tools/`)**

- 웹 페이지와 규격 문서 조회, Chromium 소스 열람, 규격 자료로부터 표 생성(예: P07-04 문자 참조 표), 인코딩/금지 API/Javadoc 검사(예: P02-07, P02-09, P22-08) 등 제품 기능이 아닌 특수 기능이 필요하면 `tools/<도구 이름>/` 아래에 도구를 만들어 사용한다. 규격 URL과 판본을 확인해야 하는 P00-02~P00-07에 웹 조회가 필요한데 도구가 없으면 먼저 웹 조회 도구를 작성하고, 그 작업을 PROGRESS에 기록한다.
- 도구는 Java 6 언어로 작성하여 JDK 6의 `javac -source 1.6 -target 1.6`으로 컴파일되게 한다. 외부 라이브러리, `com.sun.*`/`sun.*`, 네이티브 코드를 사용하지 않으며, Javadoc, 한국어 주석, 파일 인코딩 규칙도 제품 코드와 같게 적용한다.
- 각 도구 디렉터리에 `AGENTS.md`와 `README.md`를 둔다. `AGENTS.md`는 다른 AI를 위해 목적, 빌드/실행 명령, 입력/출력 형식, 종료 코드, 제약, 실제로 실행해 본 JRE를 적는다. `README.md`는 사용자를 위해 한국어로 목적, 사용법, 실행 예시를 적는다. 도구 동작을 바꾸면 두 문서를 함께 갱신한다.
- 새 도구를 만들기 전에 `tools/` 아래 기존 도구의 `AGENTS.md`를 읽고, 가능하면 기존 도구를 재사용하거나 확장한다. 도구 목록과 용도는 `docs/ARCHITECTURE.md`에 기록한다.
- 도구 소스는 `tools/<도구 이름>/src`에, 빌드/실행 스크립트는 같은 디렉터리에 sh(UTF-8)와 bat(MSWIN949)로 둔다. 도구 클래스는 제품 소스(`src`)와 제품 JAR에 포함하지 않으며, 제품과 테스트 코드는 도구 클래스에 의존하지 않는다.
- 도구로 얻은 규격 발췌와 참고 자료에는 원본 URL, 판본 또는 리비전, 조회 날짜를 함께 기록한다. 도구 출력은 보조 자료이며 제품 기능의 검증을 대신하지 않는다.
- 공개 업데이트의 마지막 판인 JDK 6u45의 JSSE는 TLS 1.2와 클라이언트 SNI를 지원하지 않는 것으로 알려져 있어 현대 HTTPS 사이트 조회가 실패할 수 있다. 첫 웹 조회 도구 작성 시 이를 실제로 확인한다. 실패하면 도구 소스는 Java 6 문법/API로 유지한 채 더 새 JRE에서 실행할 수 있으며, 실행한 JRE 버전을 도구 문서와 PROGRESS에 기록한다.

**참고 자료 활용**

- 기능 판정의 기준은 P00에서 고정한 규격 판본이다. Chromium은 실제 브라우저의 구조, 오류 복구, 경계 사례를 확인하는 참고 구현으로 사용한다. Chromium 동작이 기준 판본과 다르면 그 차이와 선택한 동작을 기능 표에 기록한다.
- Chromium 저장소는 전체를 clone하지 않는다. 필요한 파일만 `tools/`의 웹 조회 도구로 읽는다. 예: GitHub 미러 원문 `https://raw.githubusercontent.com/chromium/chromium/main/<경로>`, 또는 Gitiles `https://chromium.googlesource.com/chromium/src/+/refs/heads/main/<경로>?format=TEXT`(Base64 본문).
- 참고 위치 예: HTML 파서 `third_party/blink/renderer/core/html/parser`, DOM `third_party/blink/renderer/core/dom`, CSS `third_party/blink/renderer/core/css`, 레이아웃 `third_party/blink/renderer/core/layout`. 경로는 리비전에 따라 바뀔 수 있으므로 조회 시 확인한다. JavaScript 엔진 V8은 별도 저장소이므로 ECMAScript(ES2026 및 이전 판본 호환) 구현은 ECMA-262 본문을 우선 기준으로 한다. 오프라인 규격 자료는 저장소의 `docs/es2026/`(ECMA-262 제17판, June 2026 HTML 사본)을 주 정본으로 삼고, 판본 간 변천과 이전 판본 대조에는 `docs/ECMA-262_16th_edition_june_2025.pdf`(제16판, ES2025)와 `docs/es2022/`(제13판, ES2022)를 함께 참고한다.
- 참고한 Chromium 파일 경로와 리비전(커밋 해시 또는 조회 날짜)을 해당 기능의 기능 표나 설계 문서에 남긴다. Chromium 코드의 구조를 Java로 옮겨 적을 정도로 차용하면 Chromium 라이선스(BSD 계열) 고지를 보존하고 해당 Java 파일을 기록한다. Chromium의 C++ 코드를 빌드하거나 연결하지 않는다.
- JDK 6은 기본적으로 `C:\Program Files\Java\jdk1.6.0_45`에서 찾는다. 빌드/검증 스크립트는 환경 변수(예: `JAVA6_HOME`)로 경로를 바꿀 수 있게 하고, JDK 6을 찾지 못하면 다른 JDK로 조용히 대체하지 말고 오류로 종료한다. 다른 JDK는 명시적으로 지정했을 때만 사용하며, 그 실행 결과를 JRE 6 검증으로 기록하지 않는다.

### P00. 작업 추적과 표준 범위 정리

선행 작업: 없음. 산출물: `docs/PROGRESS.md`, `docs/FEATURE_MATRIX.md`, `docs/ARCHITECTURE.md`, `docs/API_CONTRACT.md`.

- [x] P00-01. 위 네 문서를 UTF-8로 만들고, 작업을 시작한 날짜와 현재 소스 상태를 기록한다. 진행 문서에는 `현재 작업 번호`, `완료한 내용`, `변경 파일`, `검증 결과`, `미해결 사항`, `다음 작업 번호` 항목을 둔다.
- [x] P00-02. 기능 표의 각 행에 `기능 ID`, `요구사항`, `규격 URL 및 판본`, `구현 클래스`, `검증 사례`, `지원 상태`, `제약`을 기록한다. 지원 상태는 미구현/부분 구현/검증 완료로 구분한다. 상단의 모든 공개 메서드와 프로토콜, 미디어, Storage 요구사항을 빠짐없이 행으로 옮긴다.
- [x] P00-03. HTML5의 출발 기준을 [W3C HTML5 2014 권고안](https://www.w3.org/TR/2014/REC-html5-20141028/)으로 기록한다. HTML 이전 판본의 요소, 속성, 문자 참조, 프레임, 문서 모드와 폐기된 기능을 별도 목록으로 작성한다. 이전 버전 지원을 오래된 태그 몇 개의 표시만으로 완료 처리하지 않는다.
- [x] P00-04. ES6 기준을 [ECMA-262 제6판, ECMAScript 2015](https://262.ecma-international.org/6.0/)로 기록한다. 언어 문법, 실행 의미, 표준 내장 객체, 모듈을 별도 영역으로 나눈다. ES2015 이후 기능은 별도 확장 목록에 기록하며, ES6의 미구현 기능을 확장 기능으로 분류하지 않는다. (2026-11-25 목표 상향 갱신: 최종 JavaScript 기준을 **ECMA-262 제17판, ECMAScript 2026(June 2026)** 과 이전 ES 판본 하위 호환으로 상향했다. 본문 정본은 저장소의 `docs/es2026/` 사본이며 `docs/ECMA-262_16th_edition_june_2025.pdf`·`docs/es2022/`를 대조 자료로 함께 사용한다. P12~P14의 ES2015 기반과 P28의 ES2016~ES2022 구현 위에 P29에서 ES2026 전체 범위와 이전 판본 호환을 추적·완성하며, ES2026 이하의 미구현 기능을 범위 밖 확장으로 분류하지 않는다.)
- [x] P00-05. CSS3는 여러 모듈로 구성되므로 [W3C CSS 규격 목록](https://www.w3.org/TR/CSS/)을 확인하여 모듈 이름과 정확한 판본을 기능 표에 고정한다. CSS 2.1 기본 레이아웃과 선택자, 색상, 배경, 경계선, 글꼴, 텍스트, 변환, 애니메이션, 미디어 질의 등의 모듈을 각각 추적한다. 작업 중 목록이 바뀌면 이유와 영향도 함께 기록한다. 변환은 2D 변환만 다루는 CSS Transforms Level 1을 기본 대상 판본으로 하고, 3D 변환(Level 2의 perspective, transform-style, backface-visibility, 3D 변환 함수)은 상단의 3D 미지원 요구에 따라 명시적 예외로 기록하는 것을 기본으로 한다.
- [x] P00-06. DOM 노드/조회/변경, DOM 이벤트, HTML 요소별 인터페이스, 브라우저 API를 분리한다. HTML 규격에서 다른 규격을 참조하는 기능은 참조 규격과 판본도 기록한다. 단순히 태그가 화면에 보인다는 이유로 관련 DOM API를 지원 완료로 표시하지 않는다.
- [x] P00-07. 이미지와 오디오의 컨테이너, 코덱, MIME 타입을 각각 조사하여 지원 대상 표를 작성한다. JRE가 기본 제공하는 형식과 자체 디코더가 필요한 형식을 구분한다. HTML 표준이 모든 코덱의 지원을 강제하는 것으로 가정하지 말고, 프로젝트의 '모두 지원' 목표를 판정할 대상 목록을 명시한다.
- [x] P00-08. 비디오는 표시 영역에 미지원 문구를 출력하는 명시적 예외로 기록한다. 3D 가속 기능, WebGL, WebGPU도 명시적 미지원 예외로 기록하고, 이를 요청하는 페이지에 대한 동작(컨텍스트 요청의 null 반환, 관련 전역 객체 미노출)을 정한다. 2D 캔버스(Canvas 2D)는 예외가 아니라 지원 대상으로 기능 표에 넣는다. 외부 플러그인이 필요한 과거 HTML 기능, 허용되지 않은 URL 스키마 등은 상단 제약과 연결하여 처리 정책과 남은 호환성 차이를 기록한다.
- [x] P00-09. Rhino, Nashorn, GraalJS, JRE의 기존 JavaScript 제공자, JavaFX WebView, JCEF, OS 브라우저 실행을 엔진 대체 수단으로 사용하지 않는다고 설계 문서에 명시한다. `javax.script.ScriptEngineManager`를 통한 내장 Rhino의 우회 사용도 금지한다. C/C++ 등 네이티브 코드, JNI/JNA, 네이티브 라이브러리를 사용하지 않는다는 원칙과 JRE 표준 공개 API의 허용 범위도 함께 명시한다.
- [x] P00-10. 전체 목표를 축소하지 않고 중간 실행 가능한 단계를 구분했는지 검토한다. P00 산출물과 요구사항 대응표가 완성되면 이 단계를 완료 처리한다.

### P01. 공개 API와 기본 동작 계약 확정

선행 작업: P00. 산출물: `docs/API_CONTRACT.md`의 메서드별 입력, 반환값, 예외, 상태 변화, 검증 사례.

- [x] P01-01. (2026-11-19 사용자 요청으로 주 패키지를 `swingwebpanel` 에서 `org.duckdns.hjow.swingwebpanel` 로 변경했다. 소스 경로는 `src/org/duckdns/hjow/swingwebpanel`, 클래스패스 자료 경로는 `org/duckdns/hjow/swingwebpanel/` 이다. User-Agent 기본값 `swingwebpanel/1.0`, JAR 이름 `swingwebpanel.jar`, 스레드 이름 접두사 `swingwebpanel-` 는 패키지명이 아니므로 그대로 둔다.) 공개 진입점을 `org.duckdns.hjow.swingwebpanel.SwingWebPanel`로 정하고 `JPanel`을 상속하며 `Scrollable`을 구현하도록 설계한다. 호출자가 `new JScrollPane(panel)`로 감쌀 수 있게 하고, 내부에 또 다른 스크롤 창을 강제하지 않는다. 렌더링 부품과 페이지 상태는 별도 클래스에 둔다.
- [x] P01-02. 생성 직후 URL은 `about:blank`, 원문은 빈 문자열, 이력은 `about:blank` 하나, User-Agent는 `swingwebpanel/<메이저>.<마이너>` (Maven 프로젝트 버전에서 가져옴), 추가 헤더와 쿠키는 빈 상태, JavaScript는 활성 상태, 진행률은 100으로 정한다. JavaScript 기본값과 초기 상태를 사용자 문서에도 기록한다.
- [x] P01-03. 이동/콘텐츠 설정 메서드는 반환형 `void`, URL/원문/상태/쿠키/User-Agent 조회는 `String`, 진행률은 `int`로 정한다. 이력은 `Vector<String>`, 헤더는 `Map<String,String>`, 저장소 조회는 `Collection<StorageEntry>`로 정한다. `StorageEntry`에는 origin, key, value를 포함하고 읽기 전용 복사본을 반환한다.
- [x] P01-04. 모든 공개 메서드를 EDT와 일반 스레드에서 호출할 수 있도록 계약을 정한다. 입력 검증은 호출 시 수행하고, 화면 상태 변경은 EDT에 요청한다. 네트워크와 긴 파싱/실행은 EDT를 막지 않는다. 조회 메서드는 마지막 확정 상태의 복사본이나 불변 값을 반환한다.
- [x] P01-05. `setPage`는 비동기 이동으로 정한다. 로딩 중 `getPage()`와 `getContent()`는 이전 확정 페이지를 반환하고, 새 페이지가 확정되면 URL/원문/문서/이력 위치를 함께 교체한다. 네트워크 실패는 오류 페이지로 확정하며, 잘못된 메서드 인수는 `IllegalArgumentException`으로 처리한다.
- [x] P01-06. `getContent()`는 문자셋으로 디코딩한 수신 원문을 보관하여 반환한다. DOM 변경이나 Markdown의 HTML 변환으로 값을 바꾸지 않는다. `setContent`는 입력 문자열을 그대로 보관한다. HTTP 오류 응답 본문이 있으면 그 원문을 유지하고, FTP 목록/본문 없는 로컬 오류 페이지는 내부 생성 문서 원문을 반환하도록 기록한다.
- [x] P01-07. 이력에는 확정된 주 문서 이동을 기록한다. 리디렉션은 최종 URL 한 건, 하위 리소스 요청은 이력 제외로 정한다. `setContent`도 이력에 넣고 원문과 MIME 타입을 함께 보관하여 복원한다. 뒤로 이동한 뒤 새 이동을 하면 앞쪽 이력을 삭제하고, 연속된 동일 URL 이동은 별도 항목으로 보관한다.
- [x] P01-08. `back()`과 `forward()`는 각각 한 칸 이동한다. `n <= 0`이거나 정확히 n칸 이동할 수 없으면 아무 동작도 하지 않는다. 가능한 범위로 n을 자동 보정하지 않는다. 이동과 새로고침은 이력 항목을 추가하지 않으며, `getHistories()`는 전체 이력 URL의 복사본을 반환한다.
- [x] P01-09. `refresh(false)`는 현재 원문/리소스의 캐시 정책을 따르고, `refresh(true)`는 주 문서와 그 이동에서 요청하는 하위 리소스의 캐시를 우회한다. `about:text`는 저장한 입력 원문으로 다시 구성하고 `about:blank`는 빈 상태를 유지한다. force가 다른 컴포넌트의 캐시까지 삭제하는 것으로 구현하지 않는다.
- [x] P01-10. 헤더 이름은 대소문자를 구분하지 않고 기존 값을 덮어쓴다. 어떠한 대소문자의 `User-Agent`도 `addHeaders`에서 받지 않고 무시하며 조회 결과에서도 제외한다. null, String 이외의 키/값, 헤더의 CR/LF 입력은 거부한다. `getHeaders()`는 복사본을 반환한다.
- [x] P01-11. 쿠키 저장소는 컴포넌트별로 분리한다. `getCookies()`는 해당 저장소의 만료되지 않은 쿠키 전부를 `name=value; name=value` 형식으로 반환한다. 도메인/경로/이름 순으로 정렬하고 동명 쿠키도 보존한다. JavaScript의 `document.cookie`는 현재 URL에 적용되는 쿠키만 반환하고 HttpOnly를 숨긴다.
- [x] P01-12. 페이지 이동은 HTTP/HTTPS/FTP, `classpath://`, `file:`, `blob:`을 지원 대상으로 정하고, `about:blank`와 내부 `about:text`는 특수 주소로 처리한다. `setPage("about:text")`로 임의 원문을 만들지는 않는다. `jar`, `mailto` 등 지원 목록 밖 주소는 차단한다. 2026-11-26 사용자 결정에 따라 유효한 `blob:` 주소를 `setPage`, 링크·프레임 이동, 하위 리소스, 웹 요청 및 다운로드에서 지원하고, File API의 생성·해제와 오리진 규칙을 적용한다. 같은 날 사용자가 상단에 추가한 `file:` 정책도 로컬 문서와 리소스의 접근 주체를 구분해 P28-06에서 구현·검증한다. 2026-12-14 결정으로 추가된 `data:`와 `javascript:`의 탐색 정책은 P63-13-b·c에 기록한다.
- [x] P01-13. `classpath://` 경로는 클래스패스 루트 기준으로 해석하고 클래스 로더의 스트림으로 읽는다. 공백과 퍼센트 인코딩, 상대 리소스, 루트 경로를 정규화한다. `about:text`의 상대 주소에는 외부 기준 URL이 없으므로 `<base>`가 없으면 해석 실패로 처리한다.
- [x] P01-14. sessionStorage는 컴포넌트별/오리진별로, localStorage는 같은 JVM 프로세스의 컴포넌트들이 공유하되 오리진별로 분리한다. Java 조회 메서드는 각 저장소의 모든 오리진 항목을 복사하여 반환한다. 웹 스크립트에는 현재 오리진 영역만 노출한다.
- [x] P01-15. `clean()`은 진행 중 작업을 취소하고 빈 페이지로 전환하며 이력을 `about:blank` 하나로 초기화한다. 이 컴포넌트의 모든 캐시와 sessionStorage 및 프로세스 공용 localStorage 전체를 비운다. User-Agent, 추가 헤더, 쿠키, JavaScript 설정, 사용자 리스너는 유지하도록 정한다. 공유 localStorage 삭제의 다른 컴포넌트 영향도 문서화한다.
- [x] P01-16. `dispose()`는 한 번만 자원을 해제하며 반복 호출은 안전하게 끝낸다. clean 처리 후 이 객체에 등록된 모든 사용자 리스너와 자체 생성 이벤트 연결, 타이머, 작업, 미디어, 하위 프레임을 제거한다. Swing UI 위임 계층의 필수 연결과 사용자 등록 연결을 구분하여 제거 대상 표를 만든다. 폐기 후 변경 메서드는 `IllegalStateException`, 조회는 마지막 빈 상태를 반환하도록 정한다.
- [x] P01-17. null/빈 URL, null 콘텐츠, null MIME, 미지원 MIME, null 리스너, 빈 User-Agent의 동작을 메서드별로 적는다. null 콘텐츠는 거부하고 빈 콘텐츠는 허용한다. MIME은 매개변수를 분리하고 타입 부분을 대소문자 무관하게 처리한다. 리스너 중복 등록/제거는 Swing의 일반적인 등록 단위 동작과 일치시킨다.
- [x] P01-18. 파일 다운로드 계약을 정한다. 주 문서 이동의 응답이 `Content-Disposition: attachment`이거나 동일 오리진의 `<a download>` 링크이거나, P17에서 정하는 표시 가능 형식이 아닌 MIME이면 페이지를 교체하지 않고 Swing 다운로드 팝업을 띄운다. 링크 클릭을 기준으로 하되 폼 전송, 스크립트 이동, `setPage`도 같은 판정을 사용하는 것을 기본으로 한다. 다운로드는 `getPage()`/`getContent()`/이력/페이지 진행률을 바꾸지 않는다. 팝업은 파일명/출처 URL/크기, 저장 위치 선택, 진행률(크기를 모르면 indeterminate), 취소, 완료/실패 결과를 제공한다. 팝업 생성은 호스트와 시험 코드가 대체할 수 있도록 protected 메서드로 분리한다. 헤드리스 환경에서는 다운로드를 취소하고 상태 메시지로 알린다. clean/dispose는 진행 중 다운로드를 취소하고 팝업을 닫으며, 완료된 파일은 지우지 않는다.
- [x] P01-19. 상태 메시지와 진행률 0~100/-1의 상태표를 작성한다. 전체 크기를 모를 때는 -1, 로딩 시작은 0, 문서와 필수 하위 작업의 성공/실패 정리가 끝나면 100으로 정한다. '연결 성공'만으로 100을 반환하지 않는다. P01 계약과 상단 요구사항의 대응을 검토한 뒤 이 단계를 완료 처리한다.

### P02. Java 6 빌드와 프로젝트 구조

선행 작업: P01. 산출물: Java 6 빌드/검증 스크립트, 소스 패키지, 자체 검증 실행기.

- [x] P02-01. `src/org/duckdns/hjow/swingwebpanel` 아래에 `core`, `net`, `html`, `dom`, `css`, `layout`, `render`, `js`, `storage`, `media`, `content`, `download` 패키지를 만든다. 테스트는 `tests/src`, 입력 자료는 `tests/resources`, 예제는 `examples`, 개발 보조 도구는 `tools/<도구 이름>`, 생성물은 `build`로 분리한다. 생성물과 IDE 출력(`build`, `bin`)은 `.gitignore`로 commit 대상에서 제외한다. 클래스 하나에 여러 엔진을 몰아넣지 않는다.
- [x] P02-02. 네트워크 결과 `ResourceResponse`, 원문과 문서 상태 `PageSnapshot`, DOM의 `Document`, 계산 스타일 `ComputedStyle`, 레이아웃 결과 `LayoutBox`, 그림 명령 `DisplayList`, JavaScript 실행 환경 `JsRealm`의 책임과 데이터 흐름을 정한다. 이름은 구현 중 조정할 수 있지만 책임 분리는 유지한다.
- [x] P02-03. Java 코드에 람다, 다이아몬드 문법, try-with-resources, NIO.2, `StandardCharsets`, Java 8 이후 API를 사용하지 않는다. JavaScript 엔진의 ES6~ES2026 처리를 Java 소스의 Java 8 이후 문법으로 대신 구현하지 않는다.
- [x] P02-04. JDK 6에서 `javac -encoding UTF-8 -source 1.6 -target 1.6`으로 빌드하는 스크립트를 sh(UTF-8)와 bat(MSWIN949)로 만든다. JDK 경로는 공통 작업 규칙에 따라 기본값 `C:\Program Files\Java\jdk1.6.0_45`와 환경 변수 재지정을 지원하고, 찾지 못하면 오류로 종료한다. 더 새 JDK를 사용할 경우 해당 JDK의 Java 6 대상 컴파일 가능 여부와 JRE 6 API 검사 방법을 별도로 기록한다. target 옵션만으로 JRE 6 API 호환성이 증명된다고 적지 않는다.
- [x] P02-05. 검증 실행기를 표준 Java만으로 만든다. `main`에서 사례를 실행하고 실패 시 0이 아닌 종료 코드를 반환한다. JVM 옵션에 따라 비활성화되는 `assert`에만 의존하지 말고 명시적인 실패 판정을 사용한다. 제품 JAR에 테스트 클래스, 입력 자료와 `tools/`의 도구를 포함하지 않는다.
- [x] P02-06. 로컬 HTTP 시험 서버는 `java.net.ServerSocket`, HTTPS 시험 서버는 `SSLServerSocket` 등 공개 API로 작성한다. 시험용 키/인증서/신뢰 저장소는 시험 범위에만 적용하고, JVM 전역 신뢰 설정을 바꾸지 않는다. 금지된 `com.sun.net.httpserver`를 테스트에서도 사용하지 않는다. 서버 종료 시 소켓과 스레드를 정리하도록 한다.
- [x] P02-07. java/md/sh는 UTF-8, bat는 MSWIN949로 저장하는 규칙을 스크립트와 편집기 설정에 반영한다. 읽기/쓰기 시 플랫폼 기본 인코딩에 기대지 않는다. bat에 UTF-8 한국어가 섞이지 않는지 별도로 확인한다. 인코딩 검사는 `tools/` 아래 Java 6 도구로 만들어 `src`, `tests`, `examples`, `tools`, 문서 전체에 반복 실행할 수 있게 한다.
- [x] P02-08. 모든 클래스/메서드/필드/상수에 영어와 한국어 Javadoc을 작성한다. 중요한 분기와 반복문은 한국어 주석을 넣는다. 설명에는 책임, 입력 조건, 반환값, 예외, 스레드 조건, 간단한 사용 방법을 포함한다.
- [x] P02-09. 공개 문서화된 `java.*`, `javax.*` API만 사용한다. `com.sun.*`, `sun.*`, JRE 내부 Rhino 클래스, 외부 JAR, 네이티브 코드(C/C++ 소스, `native` 메서드, `System.loadLibrary`/`System.load`, JNA, `.dll`/`.so`/`.dylib`), 제품 코드의 `Runtime.exec`/`ProcessBuilder` 사용이 없는지 검사하는 도구를 `tools/`에 만든다. 검사 대상에는 `src`, `tests`, `examples`, `tools`를 모두 포함한다. 빈 실행기 빌드와 실패 사례의 종료 코드까지 확인하고 P02를 완료 처리한다.

### P03. 컴포넌트 골격과 페이지 상태 관리

선행 작업: P02. 산출물: `SwingWebPanel`, `BrowserSession`, 페이지 이동 제어기와 빈 페이지 예제.

- [x] P03-01. 공개 클래스와 상단의 모든 공개 메서드를 P01 계약대로 선언한다. 미구현 기능의 메서드가 거짓 성공을 반환하지 않게 상태를 명시하고, 기능 표에는 미구현으로 기록한다.
- [x] P03-02. 페이지의 URL, 원문, MIME, DOM, 상태 메시지, 진행률, 이력 위치를 별도 모델로 관리한다. 원문을 DOM 직렬화 결과로 덮어쓰지 않는다. 조회 값의 일관성을 위해 페이지 확정 스냅샷을 한 번에 교체한다.
- [x] P03-03. 이동 요청마다 증가하는 요청 번호를 부여한다. 새로운 이동이 시작되면 이전 요청을 취소하고, 번호가 오래된 완료 콜백은 화면/이력/원문에 반영하지 않는다.
- [x] P03-04. 백그라운드 작업과 EDT 반영을 분리한다. 문서와 JavaScript 상태의 변경은 한 소유 스레드에서 직렬 처리하고, 렌더러에는 변경되지 않는 스냅샷을 전달한다. 서로 다른 스레드가 DOM을 동시에 수정하지 않도록 한다.
- [x] P03-05. `Scrollable`의 뷰포트 크기, 스크롤 단위, 블록 단위, 폭 추적 정책을 구현한다. 뷰포트 폭 변경 시 재배치하고, 내용이 넓어야 하는 문서에서는 가로 스크롤을 허용할 기준을 문서화한다.
- [x] P03-06. `about:blank`, 빈 콘텐츠, 상태 메시지와 진행률 조회, User-Agent/헤더 설정을 먼저 연결한다. 상태 변경을 호스트 애플리케이션이 관찰할 수 있도록 `page`, `statusText`, `progress` 등의 속성 변경 알림을 EDT에서 발생시킨다.
- [x] P03-07. 반복 생성/폐기, EDT와 일반 스레드의 호출, 오래된 응답 취소, 이력 복사본 변경이 내부 상태에 영향을 주지 않는 사례를 확인한다. 빈 페이지를 `JScrollPane`으로 감싼 예제가 실행되면 P03을 완료 처리한다.

### P04. URL, HTTP, HTTPS와 리소스 요청

선행 작업: P03. 산출물: URL 처리기, HTTP 요청기, SSL 확장 지점, 리소스 응답 모델.

- [x] P04-01. `URI` 기반의 URL 해석/상대 주소 결합/경로 정규화/프래그먼트 분리를 구현한다. 퍼센트 인코딩된 경로를 중복 디코딩하지 않고, URL 경로의 `+`를 폼의 공백처럼 처리하지 않는다. 상대 주소와 `<base>`를 공통 경로에서 처리한다.
- [x] P04-02. 허용 스키마 검사를 최초 주소, 리디렉션 주소, 하위 리소스 주소에 적용한다. 차단된 주소는 서버에 연결하지 않는다. 클래스패스 주소가 로컬 파일 URL이나 다른 허용되지 않은 스키마로 변환되어 우회되지 않게 한다.
- [x] P04-03. `HttpURLConnection`으로 GET/HEAD와 폼 전송에 필요한 POST를 구현한다. 연결/읽기 제한 시간, 리디렉션 횟수, 최대 응답 크기는 이름 있는 상수로 두고 기본값과 초과 시 동작을 문서화한다. 다운로드 응답은 메모리에 모으지 않고 파일로 스트리밍 저장하므로, 메모리 응답 크기 제한과 다운로드 크기 정책을 따로 둔다. 취소와 예외 경로에서도 스트림과 연결을 닫는다.
- [x] P04-04. User-Agent와 추가 헤더를 주 문서/이미지/오디오/CSS/스크립트 요청에 동일한 요청 계층에서 적용한다. 리디렉션으로 오리진이 바뀔 때 인증 관련 헤더를 전달할 범위를 정하고 검증한다. 쿠키 헤더는 별도 쿠키 정책으로 계산한다.
- [x] P04-05. 리디렉션 응답을 직접 처리하고 상대 Location, 순환, 제한 초과, POST의 메서드 전환, HTTPS/HTTP 이동을 구분한다. 최종 유효 URL을 문서 기준 주소와 `getPage()`에 사용한다.
- [x] P04-06. 응답 코드, 헤더, MIME, 문자셋, 압축 해제한 본문, 최종 URL을 응답 모델에 저장한다. 오류 본문은 `getErrorStream()`으로 읽는다. gzip/deflate 등의 응답을 지원할 때는 실제 해제 가능 형식만 요청 헤더에 알린다.
- [x] P04-07. SSL 설정을 `protected void configureSsl(HttpsURLConnection connection) throws IOException` 같은 별도 메서드로 분리하고 모든 HTTPS 요청에서 호출한다. JRE 기본 신뢰 저장소와 호스트 이름 검증을 사용하며, 전역 SSL 설정을 변경하거나 인증서 검증을 무조건 통과시키지 않는다.
- [x] P04-08. HTTPS의 연결/TLS 처리 실패 시에만 같은 주소의 HTTP 접근을 한 번 시도한다. HTTP 404/500 응답은 HTTPS 접근 자체의 실패로 간주하지 않는다. 기본 443 포트는 HTTP의 기본 포트로 바꾸고 명시한 다른 포트는 유지한다. 재시도 성공 시 실제 HTTP URL과 상태를 표시하며 순환 재시도를 막는다.
- [x] P04-09. HTTPS에서 HTTP로 바뀌면 Secure 쿠키를 보내지 않는다. 평문 전환이 발생했다는 사실과 추가 헤더 전달 정책을 문서에 적는다. 보호 메서드를 재정의한 시험 하위 클래스에서 호출 여부와 적용 범위를 확인한다.
- [x] P04-10. 쿠키의 Domain/Path/Expires/Max-Age/Secure/HttpOnly와 삭제를 처리하고, 응답별로 갱신한다. `CookieManager`를 활용해도 컴포넌트별로 호출하며 `CookieHandler.setDefault`나 `Authenticator.setDefault` 등 JVM 전역 상태를 바꾸지 않는다.
- [x] P04-11. 오리진을 스키마/호스트/유효 포트로 계산한다. 동일 오리진 정책과 교차 오리진 허용 조건을 요청 목적별로 구분한다. 이미지 표시가 가능하다는 이유로 교차 오리진 응답 본문을 스크립트에 노출하지 않는다.
- [x] P04-12. 로컬 시험 서버로 200/404/500, 리디렉션, 지연/취소, 잘린 응답, 압축, 쿠키, 헤더, SSL 실패 후 HTTP 재시도를 확인한다. 네트워크 없는 문자열 검사만으로 요청 계층을 완료 표시하지 않는다. P04 사례가 통과하면 이 단계를 완료 처리한다.

### P05. FTP와 클래스패스 접근

선행 작업: P04. 산출물: 익명 FTP 목록 처리기, 클래스패스 로더, 링크가 있는 목록 문서.

- [x] P05-01. FTP의 제어 연결과 데이터 연결을 표준 소켓 API로 구현한다. 익명 사용자, 응답 코드, 여러 줄 응답, 로그인, 종료, 제한 시간과 취소를 처리한다. 주소에 인증 정보가 있어도 임의 사용자 로그인으로 바꾸지 않고 익명 정책을 지킨다. 디코딩된 경로에 CR/LF가 있으면 FTP 명령에 삽입하지 않고 거부한다. JRE 내부 FTP 클래스를 가져오지 않는다.
- [x] P05-02. EPSV/PASV 순서와 실패 대체 규칙을 정한다. 데이터 연결 주소와 포트의 유효성을 검사하고, 디렉터리 목록 수신 전후의 응답을 모두 처리한다. 데이터 소켓만 열고 완료 응답을 무시하지 않는다.
- [x] P05-03. MLSD 지원을 확인하고 우선 사용하며, 지원하지 않으면 LIST로 전환한다. UNIX/DOS 등의 LIST 형식, 공백/비ASCII 파일명, 디렉터리, 심볼릭 링크를 판별한다. 판별할 수 없는 행을 디렉터리로 잘못 표시하지 않도록 원문과 진단을 보관한다.
- [x] P05-04. 목록의 디렉터리는 URL 인코딩한 링크로, 파일은 파일 항목으로 표시한다. 상위 이동 `../` 링크를 목록 맨 위에 만들고 FTP 루트에서는 루트보다 위로 이동하지 않게 한다. 파일명이 HTML 태그처럼 해석되지 않도록 이스케이프한다.
- [x] P05-05. FTP 주소가 파일을 가리킬 때의 수신/표시 MIME 정책과 디렉터리 여부 판정 규칙을 기록한다. 주 문서로 표시할 수 없는 FTP 파일은 P01의 다운로드 계약에 따라 다운로드 팝업으로 연결한다. 접근/인증/목록 해석 실패는 프로젝트 요구에 따라 404 화면으로 처리하고 연결을 모두 닫는다.
- [x] P05-06. 클래스 로더 스트림으로 HTML과 상대 리소스를 읽고, 없는 리소스는 오류 페이지/대체 표시로 연결한다. JAR 안의 클래스패스 리소스도 파일 경로로 변환하지 않고 읽는다.
- [x] P05-07. 자체 로컬 FTP 시험 서버로 하위/상위 디렉터리, 루트, MLSD 미지원, 여러 줄 응답, 한글/공백 이름, 실패와 취소를 검증한다. 디렉터리 링크가 실제 이동을 일으키는 것은 렌더러 연결 후 다시 검증한다. 현재 검증 범위를 기록하고 P05를 완료 처리한다.

### P06. DOM 자료 구조와 이벤트 모델

선행 작업: P02, P03. P07부터 이 DOM을 사용한다. 산출물: DOM 트리와 JavaScript에 독립적인 이벤트 처리기.

- [x] P06-01. Document/Element/Text/Comment/DocumentType/DocumentFragment와 부모/자식/형제/소유 문서 관계를 구현한다. HTML과 XML의 이름 대소문자, 네임스페이스와 속성 정책을 구분한다.
- [x] P06-02. appendChild/insertBefore/removeChild/replaceChild/cloneNode와 문서 간 이동을 구현한다. 조상 아래에 자신을 삽입하는 순환, 잘못된 부모, 없는 자식 등의 오류를 검출한다. 모든 변경을 공통 변경 경로에 모은다.
- [x] P06-03. getAttribute/setAttribute/removeAttribute, id/className/classList, textContent를 구현한다. 텍스트 노드와 속성의 이스케이프를 별도 처리하며 textContent 입력을 HTML로 실행하지 않는다.
- [x] P06-04. getElementById/getElementsByTagName/getElementsByClassName을 구현한다. live 컬렉션과 고정 스냅샷의 차이를 정하고 DOM 변경 후 반환 결과가 규격에 맞게 바뀌는지 확인한다.
- [x] P06-05. querySelector/querySelectorAll/matches가 사용할 선택자 조회 인터페이스와 노드 순회 규칙을 설계한다. 선택자 해석기와 실제 조회 구현/검증은 P08-09에서 수행하며, 그때까지 해당 기능은 기능 표에서 미구현으로 유지한다. DOM 기반 단계가 후속 CSS 단계의 완료를 기다리지 않도록 한다.
- [x] P06-06. EventTarget/Event에 addEventListener/removeEventListener/dispatchEvent를 구현한다. 캡처/대상/버블 순서, target/currentTarget, cancelable, preventDefault, stopPropagation, stopImmediatePropagation을 처리한다.
- [x] P06-07. 이벤트 처리 중 리스너 추가/제거, 같은 리스너의 중복, capture 인수 차이, 한 리스너의 예외가 다른 리스너에 미치는 영향을 규격에 따라 처리한다. 기본 동작은 이벤트 처리 후 취소 여부를 보고 수행한다.
- [x] P06-08. DOM 변경을 스타일/레이아웃/그리기 무효화와 연결할 수 있게 변경 종류를 구분한다. 분리된 노드의 변경 때문에 전체 화면을 항상 다시 구성하지 않도록 한다.
- [x] P06-09. DOM 순환 방지, 노드 이동, 문자열과 속성 변경, live 컬렉션, 이벤트 전파/취소의 기대 결과를 자동 검증한다. JavaScript 없이 DOM과 이벤트가 독립적으로 검증되면 P06을 완료 처리한다.

### P07. HTML5 파서와 이전 HTML 호환 처리

선행 작업: P04, P06. 산출물: HTML 토큰화기, 트리 생성기, 문서 모드와 오류 복구 처리.

- [x] P07-01. 네트워크 본문 인코딩 판정과 HTML 파싱용 입력 정규화를 분리한다. BOM/응답 charset/meta charset/기본값의 우선순위를 문서화한다. meta 판정으로 재디코딩해야 하는 경우를 위해 필요한 원본 바이트를 보관한다. `getContent()`용 원문은 줄바꿈/공백을 보존하고, 파서에 필요한 정규화는 별도 입력에서 한다.
- [x] P07-02. 토큰 종류를 시작 태그/종료 태그/문자/주석/DOCTYPE/EOF로 정의하고 위치 정보를 보관한다. 속성 이름/값, 따옴표 유무, 자기 닫기 표기, 중복 속성과 문자 참조를 처리한다.
- [x] P07-03. data, tag, attribute, comment, RCDATA, RAWTEXT, script data 등의 상태를 명시적인 상태 기계로 구현한다. HTML을 하나의 정규식이나 XML 파서 호출로 처리하지 않는다.
- [x] P07-04. HTML5의 이름 있는 문자 참조와 숫자 참조, 세미콜론 누락, 잘못된 코드 포인트와 속성 안의 참조를 처리한다. 직접 작성한 표와 처리기의 출처/생성 방법을 문서화한다. 표를 규격 자료에서 생성한다면 생성 도구를 `tools/`에 두고 원본 판본을 기록한다.
- [x] P07-05. 트리 생성의 삽입 모드와 열린 요소 스택을 구현한다. 생략된 html/head/body, p/li 종료, 잘못 중첩된 서식 요소, 테이블 안의 잘못된 내용 등 대표 복구 사례를 먼저 추가하고 규격 전체로 확장한다.
- [x] P07-06. template, SVG/MathML 외부 콘텐츠, 네임스페이스 전환, 문서 조각 파싱을 구현한다. innerHTML용 조각 파서는 요소 문맥에 따라 다른 결과가 나오는 사례를 처리한다.
  - [x] P07-06-a. template 내용의 전역 보관을 요소 소유로 바꾸고 복제/가져오기/이동을 처리한다. 입력: 중첩 template의 shallow/deep clone, 다른 Document의 importNode/adoptNode와 문서 해제. 기대: shallow 내용은 비고 deep 내용은 독립 복제되며 소유 문서가 일관되고 전역 참조가 문서 수거를 막지 않는다. 구현 파일: `dom/Element.java`, `dom/Node.java`, `html/ParserNodeData.java`; 완료 조건: 위 사례와 HTML/DOM 회귀 검증 통과.
- [x] P07-07. DOCTYPE에 따른 표준/제한 호환/호환 모드를 구분한다. 과거 HTML 요소/속성의 표시 규칙을 기능 표대로 처리하고, 오래된 문서를 HTML5 태그 목록만으로 누락하지 않는다.
  - [x] P07-07-a. DOCTYPE 및 과거 요소의 파싱을 검증한다. 입력: HTML 2/3.2/4.01/XHTML DOCTYPE, 폐기 요소와 속성; 기대: 세 문서 모드와 고정 DOM; 구현: `html/DocumentModes.java`, `tests/.../html/{DocumentModesTest,LegacyHtmlTest,TreeConstructionTest}`; 완료 조건: HTML/DOM 회귀 103건 통과(2026-11-16).
  - [x] P07-07-b. LEG-01/03~06/08/11의 UA 스타일·표현 속성·목록·문서 모드별 화면 규칙을 구현한다. 입력: 해당 LEG 표의 요소/속성을 섞은 페이지; 기대: 계산 스타일 및 상자·표식·픽셀; 구현: `css/cascade`, `layout`, `render`; 완료 조건: 각 LEG 행의 스타일/화면 검증 근거 연결. P09/P10 통합 후 확인한다.
    - [x] P07-07-b-1. body link/vlink/alink 표현 힌트를 상태 선택자와 연결한다. 입력: 미방문/방문/활성 링크, 속성 변경/본문 교체, 작성자 CSS 우선순위; 기대: HTML5 2014 §10.3.2 색·캐시 무효화와 :link/:visited 구분; 구현: `css/cascade/HtmlPresentationalHints.java`, `StyleResolver.java`, `css/selector/SelectorMatcher.java`; 완료 조건: 계산 스타일/선택자 및 기존 CSS 회귀 통과. 실제 방문/활성 입력 상태 연결은 P11에 별도 유지한다.
    - [x] P07-07-b-2. body 여백의 첫 존재 속성 우선순위와 실패 기본값을 구현한다. 입력: marginwidth/height와 left/right/top/bottommargin 동시 지정, 잘못된 상위 값, 부호·공백·선행 0·긴 숫자, DOM 속성 변경; 기대: HTML5 2014 §10.3.2와 §2.4.4의 해석·기본 8px, 작성자 CSS 우선, 상자/픽셀; 구현: `css/cascade/HtmlPresentationalHints.java`; 완료 조건: 계산 스타일/화면 및 CSS 회귀 통과. 컨테이너 frame/iframe 속성 상속은 P20-02 후속이다.
    - [x] P07-07-b-3. font의 color/face/size 표현 힌트를 규격에 맞게 처리한다. 입력: 한 자리·빈 공백·긴 색, CSS3 색 이름, 절대/상대 크기와 긴 선행 0·부호 뒤 공백, 글꼴 목록·주석·선언 구분자, 속성 변경과 작성자 CSS; 기대: HTML5 2014 §2.4.6 및 §10.3.4의 계산 값, 예외 없는 색 해석, 독립된 속성 파싱과 상자/픽셀; 구현: `css/cascade/HtmlPresentationalHints.java`, `tests/src/org/duckdns/hjow/swingwebpanel/css/cascade/LegacyFontHintsTest.java`, `tests/src/org/duckdns/hjow/swingwebpanel/SwingRenderingTest.java`; 완료 조건: 해당 8건·Swing 오프스크린 1건 및 CSS/레이아웃/렌더링 회귀 558건 JRE 6 통과(2026-11-17). basefont 및 다른 LEG-01 요소는 후속으로 유지한다.
    - [x] P07-07-b-4. LEG-01의 정적 UA 표시와 center 텍스트 정렬을 검증·보완한다. 입력: big/small/tt/strike/s/u/blink/basefont/center/nobr, nobr 안팎의 wbr, 작성자·사용자 CSS 및 변경; 기대: HTML5 2014 §10.3.1/3/4의 계산 값·크기·장식 화소, center 힌트의 캐스케이드, nowrap 안의 명시적 줄바꿈 기회와 실제 Swing 표시; 구현: `css/cssom/UaStyleSheet.java`, `css/cascade/HtmlPresentationalHints.java`, `layout/{BoxBuilder,InlineItem,InlineLayouter}.java`, 해당 CSS/렌더링 및 Swing 시험; 완료 조건: JRE 6u45 집중 15건(새 UA 13건·Swing 2건) 및 전체 2520 통과/0 실패/선택적 Opus 원본 벡터 12건 건너뜀, 제품 JAR·실행기 종료 코드·소스 규칙 검증 통과(2026-11-17). marquee 정적 상자, basefont의 과거 판본 효과, center의 자손 블록 정렬은 별도 후속으로 유지한다.
    - [x] P07-07-b-5. center 및 div align의 자손 블록 정렬을 구현한다. 입력: 고정 폭 자손, 중첩 center/div align, auto 여백·넘치는 폭·자손 자신의 유효한 align, 작성자 text-align 재정의; 기대: HTML5 2014 §10.2 align-descendants의 적용 조건·가장 가까운 정렬 조상·사용 여백 보정이며 텍스트 정렬과 독립적으로 동작; 구현: `layout/BlockLayouter.java` 및 필요한 정렬 도우미와 CSS/레이아웃/렌더링 시험; 완료 조건: 조건별 상자·픽셀·실제 Swing 오프스크린 검증의 JRE 6 통과. 완료(2026-11-17): `layout/AlignDescendants.java`(정렬 요소 판정과 가장 가까운 조상), `BlockLayouter.resolveMargins`(margin 상자 중앙/오른쪽 보정, 안쪽 float 문맥 x 보정), 시험 `AlignDescendantsLayoutTest` 16건·`SwingRenderingTest.testAlignDescendantsPaintsAlignedBlocks` 1건, 전체 2537 통과/0 실패/선택적 Opus 원본 벡터 12건 건너뜀. marquee·basefont의 남은 판본별 동작은 별도 후속으로 유지한다.
    - [x] P07-07-b-6. LEG-03의 목록 속성을 규격대로 처리한다. 입력: `ol/ul/li type`의 대소문자·알 수 없는 값·부모와 다른 종류의 li, `ol start`/`li value`의 앞 공백·부호·뒤따르는 글자·큰 수·빈 값, `reversed`, `dir/menu`, 작성자 CSS 우선순위; 기대: HTML5 2014 §4.5.5~4.5.8 및 §10.3.8의 표식 문자열과 순서 값; 구현: `css/cascade/HtmlPresentationalHints.java`, `layout/BoxBuilder.java`; 완료 조건: `LegacyListsTest` 및 레이아웃/CSS 회귀의 JRE 6 통과. 완료(2026-11-17): `LegacyListsTest` 6건(수정 전 소스에서는 4건 실패), 전체 2543 통과/0 실패/선택적 Opus 원본 벡터 12건 건너뜀. `li value` 는 `ol` 이외의 부모에서도 적용한다(현행 WHATWG 동작; HTML5 2014 와의 차이는 docs/progress/legacy.md).
    - [x] P07-07-b-7. LEG-06의 표 표현 속성을 점검·구현한다. 입력: `table border/frame/rules/cellpadding/cellspacing/hspace/vspace/width/height/bgcolor/background/align`, `colgroup/col span/width`, `tr height`, 셀 `align=absmiddle/valign/nowrap/width/height`, 표 안 `form`, quirks 모드 표의 글꼴 초기화; 기대: HTML5 2014 §10.3.9의 UA 규칙과 표현 힌트별 계산 스타일·경계선·상자·화소; 구현: `css/cascade/HtmlPresentationalHints.java`, `css/cssom/UaStyleSheet.java`, `layout/TableLayouter.java`; 완료 조건: 규칙별 시험과 표 회귀의 JRE 6 통과. 완료(2026-11-17): `css/cascade/{LegacyAttributes,TableHints}`, 시험 `LegacyTablesTest` 21건·`SwingRenderingTest.testLegacyTableAttributesPaint`(수정 전 소스에서는 15건 실패 확인), 병합 뒤 전체 2803 통과. 숨겨진 표 부품은 규격의 `visibility:collapse` 가 아닌 `display:none`(한계는 docs/progress/legacy.md).
    - [x] P07-07-b-8. LEG-05의 나머지 정렬·크기 속성을 점검·구현한다. 입력: `hr color/noshade/size/width/align`, `img/object/embed/iframe align hspace vspace border width height`, `br clear`, `p/h1~h6 align`, `legend align`, `fieldset`; 기대: HTML5 2014 §10.3.12, §10.3.13, §10.4의 UA 규칙과 힌트; 구현: `css/cascade/HtmlPresentationalHints.java`, `css/cssom/UaStyleSheet.java`, `layout`; 완료 조건: 규칙별 계산 스타일/상자/화소 시험의 JRE 6 통과. 완료(2026-11-17): hr·삽입/치환 요소·`br clear`·fieldset/legend·문단/제목 align, 시험 `LegacyEmbeddedTest` 17건(수정 전 11건 실패 확인), 병합 뒤 전체 2803 통과.
    - [x] P07-07-b-9. LEG-08의 `plaintext/listing/xmp/isindex`와 LEG-01의 `marquee/basefont` 남은 동작을 처리한다. 입력: 각 요소의 파싱·표시·작성자 CSS; 기대: HTML5 2014의 파서 상태와 §10.3의 UA 스타일 및 프로젝트의 정적 marquee 정책; 구현: `html/**`, `css/cssom/UaStyleSheet.java`, `layout`; 완료 조건: 파싱 트리와 표시 시험의 JRE 6 통과. 완료(2026-11-17): isindex 확장(HTML5 2014 §8.2.5.4.7), marquee 정적 상자(애니메이션 제외), `pre[wrap]`, 숨김 요소(`source`/`track`/`embed[hidden]`), plaintext/listing/xmp/basefont 시험, `LegacyElementsTest` 12건(수정 전 7건 실패 확인), 병합 뒤 전체 2803 통과. marquee 애니메이션은 프로젝트의 정적 정책으로 미구현.
    - [x] P07-07-b-10. LEG-11의 문서 모드(quirks/limited-quirks/no-quirks)별 화면 차이를 구현한다. 입력: quirks 모드의 `form margin-bottom`, 표 글꼴 초기화, 단위 없는 길이, 해시 없는 색, body 높이, 이미지 아래 간격 등 규격에 있는 차이와 모드 판정; 기대: WHATWG Quirks Mode Standard 및 HTML5 2014 §10의 차이를 판본과 함께 고정한 결과; 구현: `html/DocumentModes.java`, `css/**`, `layout/**`; 완료 조건: 모드별 계산 스타일·상자 시험의 JRE 6 통과. 완료(2026-11-17, 일부): DOCTYPE 모드 판정, form margin-bottom, 표 글꼴 초기화·body 색 상속, 여백 병합 quirk, 단위 없는 길이·# 없는 16진수 색, `:hover/:active` quirk, html/body 뷰포트 채우기(가로쓰기), 줄 높이 quirk(이미지 아래 간격), collapsing table, `LegacyQuirksTest` 13건(수정 전 10건 실패 확인). 남은 호환 모드 규칙은 b-11.
    - [x] P07-07-b-11. 호환 모드의 남은 화면 규칙을 구현한다. 입력: Quirks Mode Standard 3.5(백분율 높이), 3.8(셀 안 이미지 줄바꿈), 3.9(nowrap 셀의 최소 너비), 3.13(셀 높이 box-sizing), HTML5 2014 §10.4.2(호환 모드 이미지 대체 상자), `clip: rect()` quirk, `element.style` 스크립트 설정의 quirk, html/body 채우기의 세로쓰기와 자손 재배치; 기대: 각 규격 절의 계산 값과 상자; 구현: `css/cascade/QuirkHints`, `css/props/QuirkyValues`, `layout/**`; 완료 조건: 모드별 계산 스타일·상자 시험의 JRE 6 통과. 완료(2026-11-17): Quirks 3.5/3.8/3.9/3.13(`LegacyQuirksBoxesTest` 4), §10.4.2 이미지 대체 텍스트(`BrokenImageFallbackTest` 4), `clip: rect()`·`element.style`/`rule.style`/`insertRule`/`@supports` quirk(`QuirksStyleScriptTest` 4, `LegacyQuirksTest` 16), html/body 채우기의 세로쓰기·자손 재배치. 병합 뒤 전체 3092 통과. 한계는 docs/progress/legacy.md.
  - [x] P07-07-c. LEG-02/07/09/12~15의 프레임·이미지 맵·플러그인 대체·XHTML·폼·이동 동작을 검증한다. 입력: 기능 표 각 LEG 행의 페이지; 기대: 별도 문맥/기본 동작과 금지 스키마 차단; 구현: `core`, `content`, `dom`, `render`; 완료 조건: P11/P17/P20 구현 및 각 LEG 검증 근거 연결. 완료(2026-11-17): LEG-02 는 P20-02, LEG-09 는 P20-11, LEG-07/12/13/14/15 는 `ImageMapTest`·`ImageMapIntegrationTest`, `LegacyXhtmlPageTest`·`XmlStylesheetInstructionTest`, `LegacyScriptCompatTest`, `LegacyFormCompatTest`·`ImageButtonIntegrationTest`, `MetaRefreshTest`·`MetaRefreshIntegrationTest`·`LegacyLink*Test`(새 시험 62건)로 검증했다. 한계는 docs/progress/legacy.md 와 기능 표 LEG 행.
- [x] P07-08. script/style의 원문과 외부 주소, async/defer/기본 실행 순서를 문서 로딩 모델에 등록한다. 파싱 중 스크립트 실행과 document.write는 P15에서 연결하고, JavaScript 비활성 시에도 HTML 파싱은 정상 진행한다.
- [x] P07-09. 정상/깨진 HTML 입력별 기대 DOM 트리를 고정 자료로 만든다. 속성 속 `>` 문자, script 안의 비교식, 잘못된 테이블, 문자 참조, 조각 파싱 등을 검증한다. 태그 이름을 인식하는 것과 요소 동작 구현 상태는 별도로 기록하고 P07을 완료 처리한다.

### P08. CSS 파서, 선택자와 계산 스타일

선행 작업: P06, P07. 산출물: CSS 구문 트리, 선택자 일치기, 스타일 계산기.

- [x] P08-01. CSS 토큰화에서 주석, 문자열, 이스케이프, 식별자, 숫자/단위, 함수, URL을 처리한다. 잘못된 선언 하나 때문에 전체 스타일시트를 폐기하지 않도록 규격의 오류 복구 경계를 구현한다.
- [x] P08-02. 외부 stylesheet, style 요소, style 속성, 사용자 에이전트 기본 스타일을 읽는다. @import의 주소 기준, 순환, 가져오기 순서와 로딩 완료를 처리한다. 외부 CSS도 공통 요청기/캐시/헤더를 사용한다.
- [x] P08-03. 타입/id/class/속성 선택자와 자식/자손/인접/일반 형제 조합자를 구현한다. 의사 클래스와 의사 요소는 기능 표에 따라 추가하고, HTML 대소문자/네임스페이스 처리도 검증한다.
- [x] P08-04. 중요도, 출처, 구체성, 소스 순서로 우선순위를 계산한다. 단축 속성의 개별 속성 확장, !important, 상속, initial/inherit/unset의 적용 범위를 처리한다.
- [x] P08-05. 길이/백분율/색/글꼴/문자열/URL 등의 값 자료형을 둔다. 지정 값/계산 값/실제 레이아웃 값을 구분하고, 백분율을 너무 일찍 픽셀로 확정하지 않는다.
- [x] P08-06. 미디어 질의와 뷰포트/상태 의존 선택자를 연결한다. 창 크기, hover/focus/active, class/속성/DOM 변경 시 해당 스타일을 다시 계산한다.
- [x] P08-07. display, position, margin/padding/border, font, color, background, text, overflow 등 기본 속성부터 구현하고 기능 표의 모듈별 속성으로 확장한다. 미지원 선언은 브라우저식 무시 처리와 진단을 제공하되 지원 완료로 표시하지 않는다.
- [x] P08-08. 상속/구체성/중요도/단축 속성, 잘못된 CSS 복구, 상대 URL, 미디어 질의, DOM 변경 후 계산 값의 기대 결과를 검증한다.
- [x] P08-09. P06-05의 인터페이스에 선택자 엔진을 연결하여 querySelector/querySelectorAll/matches를 구현한다. 잘못된 선택자 오류, 첫 일치/전체 일치, 문서 순서와 querySelectorAll의 고정 결과를 검증한다. 계산 스타일과 DOM 선택자 조회 검증이 통과하면 P08을 완료 처리한다.

### P09. 기본 레이아웃과 자체 렌더링

선행 작업: P03, P07, P08. 산출물: 레이아웃 트리, 그림 명령, Java2D 렌더러, 정적 HTML 실행 예제.

- [x] P09-01. DOM 트리와 레이아웃 트리를 분리한다. display:none, 익명 상자, 인라인 텍스트, 치환 요소를 처리하고 DOM 노드와 표시 영역 사이의 연결 정보를 보관한다.
- [x] P09-02. 블록/인라인 레이아웃, 가로/세로 크기, margin/padding/border, box-sizing, 백분율, 최소/최대 크기를 구현한다. margin collapsing과 정상 흐름의 상자 배치를 검증한다.
- [x] P09-03. 글꼴 선택/대체, 문자 측정, 줄바꿈, 공백 축약, white-space, 줄 높이, 정렬, 목록 표식과 텍스트 장식을 구현한다. 한글, 영문, 결합 문자, 서로게이트 쌍과 양방향 문자를 검증 자료에 넣는다.
- [x] P09-04. Java2D의 Graphics2D/TextLayout 등 공개 API로 계산된 내용만 그린다. JEditorPane/HTMLEditorKit나 외부 브라우저에 실제 HTML/CSS 렌더링을 위임하지 않는다. GPU/OpenGL/Direct3D 등 3D 가속에 의존하지 않으며, JVM 전역 Java2D 파이프라인 속성을 설정하지 않는다.
- [x] P09-05. 배경/경계선/텍스트/이미지/대체 문구의 그림 순서를 구현한다. Graphics2D 상태를 저장/복구하고 클리핑, 투명도, 화면 축척과 스크롤 위치를 반영한다.
- [x] P09-06. 레이아웃 상자에 대한 좌표 조회를 구현하여 링크/요소 hit testing에 사용한다. 그림과 입력이 같은 변환/스크롤 좌표계를 사용하도록 한다.
- [x] P09-07. 내용 높이에 따라 preferredSize를 갱신하고 revalidate/repaint를 EDT에서 호출한다. 창 폭 변경과 CSS 변경에 따른 재배치가 반복 갱신 루프를 만들지 않게 한다.
  - [x] P09-07-a. 문서 스레드에서 레이아웃/그림 명령을 만들고 EDT에서 게시·그린다. 입력: 긴 문단, inline CSS, 폭/높이 변경, DOM 변경, 연속 이동과 clean/dispose; 기대: 실제 픽셀·스크롤 크기 갱신과 오래된 결과 폐기, 같은 폭에서 반복 재배치 없음; 구현: `core/PageView.java`, `SwingWebPanel.java`; 완료 조건: Swing 오프스크린 통합 시험과 기존 core 회귀 통과.
  - [x] P09-07-b. 외부 스타일시트/이미지 완료를 재배치에 연결한다. 입력: 느린 CSS/@import/이미지, 오류 URL, 새로고침 force와 이동 중 완료; 기대: EDT/문서 큐를 막지 않는 로딩, 완료 후 최신 페이지에만 게시, 공통 헤더/캐시 사용; 구현: `core/PageResources.java`, `core/PageView.java`; 완료 조건: 시험 서버 요청/픽셀/취소 검증 통과.
- [x] P09-08. HTTP/클래스패스의 제목, 문단, 목록, 링크, 표, 이미지 대체 문구가 있는 정적 페이지를 표시한다. hit testing과 공통 이동 제어기로 기본 href 이동을 연결하고 뒤/앞 이동, 새로고침과 원문 조회를 확인한다. DOM 클릭 취소와 Swing 링크 통지의 전체 처리/검증은 P11에서 연결한다.
  - [x] P09-08-a. 기본 링크 입력을 연결한다. 입력: 링크 진입/이탈/클릭, DOM 취소, Swing 리스너 직접 이동/전체 제거, 금지 스키마; 기대: EDT 링크 통지와 취소되지 않은 단일 이동, 통지 제거 후 기본 이동 유지; 구현: `core/PageInput.java`, `BrowserSession.java`, `SwingWebPanel.java`; 완료 조건: 실제 컴포넌트 MouseEvent 및 문서 큐 회귀 검증 통과.
  - [x] P09-08-b. 정적 페이지 예제와 HTTP/classpath 이력·새로고침을 검증한다. 입력: 제목/문단/목록/링크/표/이미지 대체 문구와 상대 리소스를 포함한 페이지; 기대: 표시·뒤/앞 이동·원문 보존; 구현: `examples/src`, `examples/resources`, `tests/src/org/duckdns/hjow/swingwebpanel`; 완료 조건: JRE 6 오프스크린 검증 및 Swing 예제 실행 결과 기록. 표의 완전한 배치는 P10-02에 남긴다.
    - [x] P09-08-b-1. 자동 검증과 실행 예제. 입력: 동일 HTML/CSS의 HTTP/classpath 페이지, 상대 링크, 이력/force; 기대: 제목·픽셀·원문·이력 복원과 예제 smoke 성공; 구현: `SwingRenderingTest`, `StaticPageExample`, `examples/run.sh|bat`; 완료 조건: JRE 6 headless 통합 6건 및 smoke 통과(2026-11-16).
    - [x] P09-08-b-2. 실제 Swing 창 확인. 입력: StaticPageExample의 링크 클릭/스크롤/뒤·앞 이동/닫기; 기대: 눈으로 확인한 페이지 전환·스크롤·대체 문구와 정상 dispose; 구현: 동일 예제/입력 계층; 완료 조건: Windows 창 캡처·입력이 가능한 환경에서 결과 기록. 이전에는 Computer Use의 FrameArrived/window capture timeout으로 시각 검증을 완료하지 못했다(2026-11-16). 완료(2026-11-18): `tools/uicheck`(Java 6, `java.awt.Robot` 화면 캡처)로 이 PC(Windows 10, JDK 6u45)에서 **실제 StaticPageExample 창**을 확인했다 — 한글/English 문단·목록·표·단추·스크롤 막대·미지원 URL과 대체 문구 표시, 실제 OS 마우스 클릭(Robot)으로 링크 이동, 도구 모음의 `<` `>` `R` 이동, 스크롤, `dispose()` 후 예외 없이 종료. 스크린샷과 한계(첫 클릭 경쟁 관찰, 실제 키보드/IME/휠 미확인; 긴 URL 문구가 상자에서 잘리던 결함은 발견해 고침)는 `docs/progress/uicheck.md`.
- [x] P09-09. 레이아웃 좌표/크기와 그리기 결과를 검증한다. 글꼴/OS 차이가 있는 전체 화면 픽셀 비교만으로 합격을 판정하지 말고 글자 배치/상자/클리핑 기대값을 함께 확인한다. 기본 정적 페이지의 통합 검증이 끝나면 P09를 완료 처리한다.

### P10. CSS 레이아웃과 시각 효과 확대

선행 작업: P09. 산출물: CSS 기능 표의 나머지 레이아웃/시각 모듈과 회귀 입력.

- [x] P10-01. float/clear, 상대/절대/고정 배치, 포함 블록과 stacking context, z-index, overflow/clip을 구현한다. 화면 밖 요소의 표시와 클릭 좌표도 함께 검증한다.
- [x] P10-02. table의 열 폭/행 높이/셀 병합/경계선 모델과 caption을 구현한다. 단순 고정 폭 격자로 처리한 상태를 HTML 테이블 전체 지원으로 표시하지 않는다.
- [x] P10-03. 기능 표의 flexbox, 다단, writing-mode 등 레이아웃 모듈을 모듈별로 구현한다. grid 등 추가 대상으로 정한 모듈은 독립 항목으로 추적한다. 각 모듈의 크기 결정과 배치 사례를 먼저 검증한 뒤 함께 사용한 문서를 검증한다.
  - [x] P10-03-a. Flexible Box Layout Level 1. 입력: 방향/줄바꿈/grow·shrink/정렬/order/gap/기준선/중첩 컨테이너; 기대: 규격 9장 좌표와 화소; 구현: `layout/FlexLayouter.java`, `BoxBuilder`, `PaintWalker`; 완료 조건: `FlexLayoutTest`/`FlexEdgeLayoutTest`/`FlexPaintTest` JRE 6 통과(2026-11-16). 한계는 FEATURE_MATRIX CSS-19.
  - [x] P10-03-b. Multi-column Layout Level 1. 입력: column-count/width/gap/rule/fill/span, 줄·블록 사이 끊기; 기대: 열 배치와 상자 조각; 구현: `layout/MulticolLayouter.java`; 완료 조건: `MulticolLayoutTest`/`MulticolPaintTest` JRE 6 통과(2026-11-16). 한계는 CSS-20.
  - [x] P10-03-c. Writing Modes Level 3 세로쓰기(눕힌 글자). 입력: vertical-rl/lr, sideways-lr, 가로/세로 혼합, 직교 흐름; 기대: 물리 좌표 변환과 글리프 회전; 구현: `layout/OrthogonalLayouter.java`, `render/DisplayCommands.RotatedText`; 완료 조건: `WritingModeLayoutTest`/`VerticalTextPaintTest` JRE 6 통과(2026-11-16). 똑바로 선 CJK 글자는 P10-03-e.
  - [x] P10-03-d. Grid Layout Level 1. 입력: 트랙 정의/자동 배치/이름 있는 선·영역/정렬/절대 배치 자식/단축 속성; 기대: 규격 11장 트랙 크기와 배치; 구현: `layout/GridLayouter.java`, `css/props/Shorthands.java`; 완료 조건: `GridLayoutTest`/`GridSizingTest`/`GridPaintTest`/`GridShorthandTest` JRE 6 통과(2026-11-17, 조정자가 HEAD 스냅샷 전체로 재확인). subgrid·baseline 정렬 등 한계는 CSS-21.
  - [x] P10-03-e. `text-orientation: mixed/upright` 로 CJK 글자를 똑바로 세우고 `text-combine-upright`, 세로쓰기 줄 안의 글자 방향 판정(글리프 세로 advance)을 구현한다. 입력: 한글/한자/가나와 라틴/숫자가 섞인 vertical-rl/lr 문단, `upright` 지정; 기대: 규격 Writing Modes 3 의 mixed(기본) 방향 규칙대로 CJK 는 똑바로(advance = 1em), 라틴은 눕힘, 줄 길이와 줄바꿈과 히트가 일치; 구현: `layout/InlineLayouter`(글자 단위 방향), `render/*`; 완료 조건: 위 입력의 좌표/화소 시험 JRE 6 통과. 이 하위 항목이 끝나야 P10-03 상위 항목을 체크한다(그리드 `baseline` 정렬은 별도 한계로 기능 표에 둔다).
- [x] P10-04. 배경 이미지/다중 배경/그라디언트, border-radius, box-shadow, opacity와 의사 요소를 구현한다. 이미지 로딩 완료 후 필요한 영역을 다시 배치하거나 그린다.
  - [x] P10-04-a. 둥근 모서리(`border-radius`: 타원, 겹침 축소, 둥근 border 고리, `overflow` 둥근 클립). 입력: 네 모서리 반지름/타원/겹침, 둥근 border 와 배경, overflow 클립; 기대: 규격 backgrounds-3 5장 모양과 화소; 구현: `render/RoundedBox.java`, `BoxCommands.java`; 완료 조건: `BoxDecorationPaintTest` JRE 6 통과(2026-11-17).
  - [x] P10-04-b. `box-shadow`(바깥, inset, 블러, 퍼짐, 여러 개, opacity 그룹 안). 구현: `render/BoxShadows.java`; 완료 조건: 같은 시험 통과. 한계는 CSS-11.
  - [x] P10-04-c. 다중 배경 레이어와 `background-*` 6 속성(origin/clip/size/position 1~4 값/repeat `space`·`round`). 구현: `render/BackgroundLayers.java`, `css/props`; 완료 조건: 같은 시험 통과.
  - [x] P10-04-d. 그라디언트(linear/radial/conic/repeating, 색 힌트, 프리멀티플라이드 보간). 구현: `render/GradientSpec.java`; 완료 조건: 같은 시험 통과.
  - [x] P10-04-e. 생성 콘텐츠(CSS 카운터, `::before/::after`, `::first-letter`, `::marker`). 구현: `layout/GeneratedContent.java`; 완료 조건: `PseudoElementLayoutTest` 8 JRE 6 통과(2026-11-17).
  - [x] P10-04-f. `::first-line`(첫 줄에만 적용되는 스타일), 그리고 `opacity`/이미지 로딩 후 재배치를 컴포넌트 수준으로 확인한다. 입력: `::first-line` 의 글꼴/색/배경이 첫 줄에만 적용되는 문단과 줄바꿈이 바뀌는 폭 변경, 배경 이미지가 늦게 도착하는 실제 컴포넌트 페이지; 기대: 규격 pseudo-4 의 첫 줄 규칙, 이미지 도착 후 레이어가 나타남; 구현: `layout/InlineLayouter`, `render/BackgroundLayers`; 완료 조건: 좌표/화소 시험과 `TestHttpServer` 통합 시험 JRE 6 통과. 이 하위 항목이 끝나야 P10-04 상위 항목을 체크한다.
- [x] P10-05. @font-face의 대상 글꼴 형식과 글꼴 로딩/대체 정책을 정의한다. JRE가 읽을 수 없는 웹 글꼴 형식은 필요한 자체 처리를 추적하고, 글꼴 URL도 허용 스키마와 공통 요청 정책을 적용한다.
- [x] P10-06. transform과 transform-origin을 구현하고 입력 좌표에는 역변환을 적용한다. 3D 변환은 P00-05에서 정한 예외 정책을 따른다. 시각적으로 이동한 요소가 원래 위치에서만 클릭되는 오류를 막는다.
- [x] P10-07. transition과 animation의 시간 진행, 반복/지연/종료, 스타일 갱신과 관련 이벤트를 구현한다. 페이지 이동/폐기 시 관련 작업을 정리한다. JavaScript 비활성 설정은 JavaScript 이벤트 핸들러에 적용하고 CSS 자체 애니메이션은 계속 동작하게 한다.
- [x] P10-08. 기능 표의 CSS3 모듈별 미구현 속성/선택자/규칙을 다시 확인하고 각각 구현/검증한다. 기본 속성 검증만 통과한 상태를 CSS3 전체 완료로 표시하지 않는다. 모듈별 근거가 모두 기록되면 P10을 완료 처리한다. 완료(2026-11-19): 하위 항목 a~h 를 모두 구현·검증하고 모듈별 근거를 `docs/progress/cssg.md`(19~34절)와 `webanim.md` 에 기록했다(구조적으로 불가능한 것은 명시적 예외 EXC-09~13 으로 확정). 이로써 P10 단계를 완료 처리한다. 이는 CSS3 전체 완료 표시가 아니다: 기능 표의 CSS 행 다수가 남은 한계 때문에 `부분 구현` 이며 전체 판정은 P22-16 의 대조에서 한다.
  - [x] P10-08-a. CSS-I 의 모듈: `@page`, `backdrop-filter`, 글꼴 기능(`font-variant`), `text-emphasis`, 어두운 색 구성표의 폼 컨트롤, 스크롤 속성(계산 값), 등록된 사용자 정의 속성의 전환·애니메이션, Motion Path, `hanging-punctuation`, `mask-border`, `initial-letter`. 완료(2026-11-17): `docs/progress/cssg.md` 19~29절.
  - [x] P10-08-b. CSS-J 의 모듈: `border-image`, `font-synthesis-*`, `text-justify`, `contain: style`, `image-set()`, CSS `cursor`, Anchor Positioning 기본 형태, 명시적 예외 EXC-09~13. 완료(2026-11-17): `docs/progress/cssg.md` 30절.
  - [x] P10-08-c. CSS-K 의 모듈: `position: sticky`, `background-attachment: fixed/local`, `background-clip: text`, `line-break` loose/normal/strict·`text-wrap: pretty`, `text-decoration-skip-ink`·`text-underline-offset`, `position-area`, `transition-behavior: allow-discrete`와 의사 요소 전환, 교차 오리진 웹 글꼴(CORS), `box-decoration-break: clone`(인라인 조각). 완료(2026-11-18): `docs/progress/cssg.md` 31절.
  - [x] P10-08-d. 남은 후속 중 세로쓰기 텍스트의 `text-emphasis`, `resize` 핸들, `shape-outside` 이미지 모양과 `shape-image-threshold`, `filter`/`clip-path`/`mask` 의 SVG 요소 참조(`url(#id)`), `anchor()` 의 `calc()` 안 사용·암묵 앵커, 다단 조각의 `box-decoration-break: clone`, `font-display` 의 기간 모델(늦게 온 글꼴의 사용 판정). 구현: `layout/**`, `render/**`, `css/**`, `core/PageResize`; 완료 조건: 화소/좌표 시험 JRE 6 통과. 완료(2026-11-19, CSS-L): `docs/progress/cssg.md` 32절, 시험 `ResizingLayoutTest`·`ResizeIntegrationTest`, `ShapeImageLayoutTest`·`ShapeImageIntegrationTest`, `SvgReferencePaintTest`, `VerticalEmphasisPaintTest`, `MulticolCloneLayoutTest`, `AnchorCalcImplicitLayoutTest`, `FontDisplayLateTest`·`FontDisplayIntegrationTest`, 병합 뒤 통합 전체 3644 íµê³¼/0 ì¤í¨/14 ê±´ëë(JDK 6u45). 한계는 cssg 32.4.
  - [x] P10-08-e. WOFF2(`@font-face` 의 `format('woff2')`): Brotli 디코더(RFC 7932, 정적 사전과 변환 표는 `tools/brotlidict` 가 RFC 부록에서 CRC-32 를 대조하며 생성)와 WOFF2 컨테이너·변환된 `glyf`/`loca`/`hmtx` 복원. 입력: 참조 Brotli 인코더(Node.js)의 스트림, 합성 글꼴과 실제 JRE 글꼴(시험 때 변환)의 WOFF2, 독립 인코더 fontTools 가 만든 WOFF2, 규격이 거부하라는 위반·잘림·무작위 변조; 기대: 바이트 단위 복원, 원본과 테이블별·글리프별·Java2D 윤곽선이 같음, 손상은 `IOException` 으로만 끝남; 구현: `media/font/{Brotli,BrotliData,Woff2}`, `layout/WebFontSet`; 완료(2026-11-19): `BrotliTest`, `Woff2Test`(fontTools 파일 포함), `WebFontTest.testWoff2SourceIsDecoded`, `WebFontIntegrationTest.testWoff2FontIsUsedByThePage` JRE 6 통과. 한계: 브라우저가 만든 WOFF2 로는 확인하지 못함, JRE 의 Lucida 글꼴로 만든 파일은 라이선스 때문에 저장소에 두지 않음(cssg 32.5, 32.10, 32.12).
  - [x] P10-08-f. Anchor Positioning 의 위치 대안: `@position-try`(CSSOM 포함), `position-try-fallbacks`/`-order`, 단축 속성 `position-try`, `position-visibility`, `anchor-scope`, `anchor-center`. 완료(2026-11-19, CSS-L): `PositionTryLayoutTest`, `PositionTryPropertiesTest`, `CssomModernRulesTest.testPositionTryRule` JRE 6 통과. 한계(마지막으로 성공한 대안을 기억하지 않음, 대안 최대 16개 등)는 cssg 32.4, 32.6.
  - [x] P10-08-g. `font-display` 의 block 기간에 보이지 않는 텍스트: 웹 글꼴이 오는 동안 block 기간(`auto`/`block` 3초, `fallback`/`optional` 100ms, `swap` 없음)에는 대체 글꼴의 크기로 자리를 잡되 글자를 그리지 않고, 기간이 끝나면 다시 그려 대체 글꼴을 보인다. 입력: 지연 응답 글꼴의 각 `font-display` 값, 기간 중·뒤의 화소, 앞의 쓸 수 있는 패밀리, 기간 중 폐기; 기대: CSS Fonts 4 4.8 절의 기간별 표시, 타이머가 페이지 수명을 넘지 않음; 구현: `layout/{WebFontSet,WebFontSource,FontResolver,InlineLayouter,LayoutBox}`, `render/DisplayListBuilder`, `core/PagePresentation`; 완료(2026-11-19): `FontBlockPaintTest` 5, `FontBlockIntegrationTest` 3(다시 그리기 예약을 뺀 변형으로 실패함을 확인), 병합 뒤 통합 전체 3668 íµê³¼/0 ì¤í¨/14 ê±´ëë(JDK 6u45). 한계(목록 표식·줄임표·폼 컨트롤 글자는 막지 않음, 실제 창 미확인)는 cssg 33.3.
  - [x] P10-08-h. 32.7 이 건드리지 않았다고 기록한 나머지: `cross-fade()`/`element()`, `::file-selector-button`/`::backdrop`/`::highlight()`, `@font-feature-values`, `contain-intrinsic-*`, Motion Path 의 남은 부분, `element.animate()`(Web Animations). 각 항목을 기능 표의 판본에 대조해 구현·검증하거나 근거 있는 명시적 예외(기능 표 3절)로 확정한다. 구현: `css/**`, `layout/**`, `render/**`, `js/**`; 완료 조건: 항목별 계산 값·화소/좌표 시험 JRE 6 통과 또는 예외 근거 기록. 이 하위 항목이 끝나야 P10-08 상위 항목을 체크한다(모듈별 근거가 모두 기록되면 P10 을 닫는다). 완료(2026-11-19): CSS-M 이 `cross-fade()`/`image()`/`element()`(`ImageFunctionsPaintTest` 9), `::file-selector-button`/`::backdrop`(모달 dialog 최상위 계층)/`::highlight()` 와 Custom Highlight API(`HighlightPaintTest` 5, `HighlightApiTest` 4, `PseudoElementsMorePaintTest` 3, `ModalDialogTest` 1), `@font-feature-values` 와 웹 글꼴의 GSUB 대체 글리프(`FontFeatureValuesLayoutTest` 2, `FontFeatureValuesCssomTest` 3), `contain-intrinsic-*` 의 `auto`·논리 속성·기억한 크기(`ContainIntrinsicSizeTest` 3), Motion Path 의 `coord-box`·둥근 상자 경로·`url(#id)`·보간(`MotionPathMoreLayoutTest` 4)을 구현했고(`docs/progress/cssg.md` 34절), WEBANIM 이 Web Animations Level 1(`element.animate()`, `getAnimations`, `Animation`, `KeyframeEffect`, `document.timeline`; 시험 38건, `docs/progress/webanim.md`, 기능 표 CSS-47)을 구현했다. 병합 상태 전체 회귀 3752 통과/0 실패/12 건너뜀(JDK 6u45). 새 명시적 예외는 없고 남은 한계(`content: <image>`, 안쪽 표식 이미지, `CSS.elementSources`, `CSSAnimation`/`CSSTransition` 객체 노출, 하이라이트의 세로쓰기 등)는 기능 표 해당 행의 제약으로 둔다.

### P11. 마우스, 키보드, 링크와 폼

선행 작업: P06, P09. 시각 효과에 관련된 검증은 P10도 필요하다. 산출물: 입력을 DOM 이벤트와 기본 동작으로 연결하는 처리기.

- [x] P11-01. Mouse/Keyboard/Focus/Input/Composition 등의 이벤트 종류, 좌표, 키 값, 보조 키, 버튼, relatedTarget과 전파 여부를 기능 표로 작성한다. AWT 이벤트를 DOM 이벤트로 바꿀 때 스크롤/변환 좌표를 반영한다. 완료(2026-11-18): 기능 표 EVT-03(마우스·휠: 좌표 screen/client/page/offset, button/buttons, 보조 키, detail, relatedTarget, 전파), EVT-04(키보드: key/code/location/repeat/keyCode, 보조 키, `isComposing`), EVT-05(포커스·입력·조합), EVT-11(포인터 이벤트)로 작성했고 실제 AWT 이벤트로 `DomMouseEventTest`, `PageInputTest`, `PointerEventIntegrationTest`, `KeyboardFocusTest`, `KeyboardCodeTest` 를 확인했으며 스크롤/배율/변환 좌표는 `HitTestTest.testScrollAndScaleConversions` 와 변환 hit 시험(P10-06)이 확인한다. 실제 한글 IME 확인은 P11-02/P11-10 에 남는다.
- [x] P11-02. hover/active/focus와 탭 이동을 구현하고 상태 변경을 CSS에 전달한다. IME의 조합 중 입력을 확정된 문자 입력으로 중복 처리하지 않는다. 한글 입력/삭제/조합/포커스 이동을 실제 Swing 환경에서 확인한다. 완료(2026-11-19): hover/active/focus/Tab 은 기존 구현(`KeyboardFocusTest` 등)에 더해 **실제 Swing 창**에서 실제 OS 포인터·키로 `:hover`·`:active`·`:focus`·Tab/Shift+Tab 이동을 확인했다. **실제 Windows 한국어 입력기**(Robot 의 실제 키를 OS 입력기가 조합; 한글 모드 전환만 `InputContext` 공개 API)로 폼 입력란·텍스트 영역·contenteditable 에서 입력/조합 중 삭제/확정/포커스 이동을 확인했고 확정 글이 중복되지 않았다. 이때 찾은 결함(폼 컨트롤의 `compositionend` data 빔·`isComposing` false·`beforeinput` 없음, Space 확정의 두 이벤트)을 고쳤다(`FormImeEventsTest` 5, `EditingInputTest.testSpaceCommitInTwoEventsEndsTheCompositionOnce`). 병합 상태 전체 회귀 3716 통과/1 실패(간헐 `CanvasTextStyleTest.testKerning`, 단독 4/4 통과)/12 건너뜀(JDK 6u45). 기록 `docs/progress/uicheck.md` 2026-11-19, 도구 `tools/uicheck`. 남은 차이: 입력기가 소비한 키의 `keydown`(`Process`/229) 없음, 한/영 키 자체와 한자 후보 창은 미확인(FEATURE_MATRIX EVT-05).
- [x] P11-03. 링크 진입/이탈/활성화를 `HyperlinkEvent.EventType.ENTERED/EXITED/ACTIVATED`로 알린다. HTTP/HTTPS/FTP는 URL과 설명을 제공하고 특수 주소는 URL 객체를 만들 수 없으면 null URL과 유효한 주소 설명을 제공한다.
- [x] P11-04. DOM click 이벤트와 Swing 리스너 통지 후 취소되지 않은 기본 동작으로 링크를 이동한다. 리스너가 직접 새 페이지 이동을 시작했으면 오래된 기본 이동을 추가 실행하지 않는다. `removeHyperlinkEvents()` 후에도 브라우저 자체의 링크 이동은 작동하도록 사용자 통지와 내부 이동 처리를 분리한다.
- [x] P11-05. input/textarea/select/button 등의 상태, 속성과 현재 값, 선택/체크/비활성/읽기 전용, 라디오 그룹, label 연결, tabIndex를 구현한다. 렌더링 엔진이 HTML 요소 상태를 소유하고 편집용 Swing 부품을 사용하더라도 상태와 좌표를 동기화한다.
- [x] P11-06. form의 action/method/enctype/기준 URL, 이름 있는 필드, 체크된 항목과 submit 버튼을 규격대로 직렬화한다. GET/POST, URL 인코딩과 multipart, 문자셋, 파일 선택과 취소를 처리한다.
- [x] P11-07. 폼 검증, submit/reset 이벤트와 기본 동작 취소를 DOM 모델에 연결한다. 프로그램에서 DOM 값이 바뀌면 폼 표시/전송도 갱신되게 하고, JavaScript 객체 연결은 P15에서 수행한다. 파일 읽기는 사용자가 선택한 파일에 한정하고 페이지 스크립트가 임의의 로컬 경로를 열지 못하게 한다.
- [x] P11-08. 텍스트 선택, 캐럿, 복사/붙여넣기와 페이지 확대의 범위를 정하고 구현한다. 클립보드와 파일 선택 같은 OS 기능은 실제 UI 확인 결과를 별도 기록한다. 완료(2026-11-17): 범위와 규칙은 `docs/progress/textsel.md` 1~2절. 마우스·키보드 선택(드래그, 더블/트리플 클릭, Shift, Ctrl+A, 자동 스크롤, `user-select`), 선택 강조, 복사(`copy` 이벤트, 시스템 클립보드 `text/plain`+`text/html`), 페이지 확대(`setZoom/getZoom`, Ctrl+휠/키)를 구현했고 일반 페이지의 캐럿 브라우징은 하지 않기로 정했다(폼 컨트롤 캐럿은 기존 편집기, `contenteditable` 은 P20-06). 시험 `SelectionListenerTest` 6, `TextSelectionTest` 11, `TextSelectionIntegrationTest` 8, `TextZoomTest` 6, 병합 뒤 전체 2740 통과/0 실패. **실제 UI 확인(실제 마우스, 서식 있는 붙여넣기, 한글 IME, 한글 자판의 Ctrl+`+`)은 하지 못했고** textsel.md 4.2 절에 미확인으로 기록했다(P11-02/P11-10 의 IME 확인과 P22-10 에서 사람이 확인).
- [x] P11-09. 링크 활성화로 시작한 이동이 P01의 다운로드 판정에 해당하면 Swing 다운로드 팝업을 띄운다. 팝업은 패널이 속한 창을 부모로 하는 `JDialog`와 `JFileChooser`로 구현하고, 전송은 백그라운드 스레드에서, 화면 갱신은 EDT에서 수행한다. 전송에는 공통 요청 계층(User-Agent, 추가 헤더, 쿠키, SSL 확장 지점, 스키마 제한)을 사용한다. 파일명은 Content-Disposition의 `filename`/`filename*` 또는 URL 경로에서 정하되, 경로 구분자와 OS 예약 이름을 제거하여 선택한 디렉터리 밖에 쓰지 않게 한다. 부분 파일은 임시 이름으로 저장한 뒤 완료 시 대상 파일로 옮기고, 같은 이름의 파일은 덮어쓰기 확인을 거친다. 취소/실패 시 부분 파일을 지우며, 여러 다운로드를 동시에 처리할 수 있게 한다.
- [x] P11-10. 링크 이벤트 순서/취소/등록·제거, 키보드 이동, 한글 편집, 폼 요청 본문을 검증한다. 다운로드 판정, 팝업 표시, 저장, 취소, 실패, 한글 파일명, 크기 불명 응답도 검증한다. 팝업은 대체한 protected 메서드로 자동 검증하고 실제 Swing 팝업 조작은 별도로 확인한다. DOM 검증과 실제 AWT 입력 확인을 각각 기록하고 P11을 완료 처리한다. 완료(2026-11-19): DOM·자동 검증(링크 `PageInputTest`·`HyperlinkDispatcherTest`·`PublicApiContractIntegrationTest`(등록·제거·`removeHyperlinkEvents`), 폼 `FormSubmissionTest`/`FormNavigationIntegrationTest`, 다운로드 `DownloadManagerTest`/`DownloadFileNamesTest`/`DownloadIntegrationTest`/`LinkDownloadIntegrationTest`, 팝업은 대체한 protected 메서드)과 **실제 AWT/OS 입력 확인**을 따로 기록했다(`docs/progress/uicheck.md` 2026-11-18/19): 실제 포인터의 링크 `ENTERED/EXITED/ACTIVATED`(EDT)와 DOM 이벤트 순서, 취소된 링크(이동 없음), 차단 스킴, Tab/Enter 링크 활성화, 실제 IME 한글 입력 뒤 Enter 의 암묵적 제출과 서버가 받은 요청 본문(UTF-8 퍼센트 인코딩, 기본 단추 제출자), 실제 `JFileChooser` 로 고른 파일의 multipart 본문, 다운로드 팝업의 한글 파일 이름·크기 불명·끊긴 응답·덮어쓰기 확인·`Save as`·취소. 찾은 결함(Save as 선택 무시 경쟁, 크기 불명 0%, 실패 때 낡은 진행, 폼 붙여넣기의 `text/html` 누락)을 고쳤다(`DownloadManagerTest.testChoiceWhileTheTransferFinishes`, `SwingDownloadDialogTest.testUnknownSizeBarHasNoPercentage`, `FormClipboardTest.testPasteShowsTheHtmlOfTheClipboard`). 이로써 P11 단계를 완료 처리한다.

### P12. JavaScript 값, 객체, 토큰과 구문 트리

선행 작업: P02. DOM과 분리하여 먼저 개발한다. 산출물: 자체 JavaScript 값 모델, 토큰화기, 구문 분석기.

- [x] P12-01. `JsValue` 계층으로 Undefined/Null/Boolean/Number/String/Symbol/Object를 구분한다. Number는 double 의미를 사용하고 NaN, Infinity, 음의 0을 보존한다. Java의 null 하나로 JavaScript의 null과 undefined를 함께 표현하지 않는다.
- [x] P12-02. JavaScript String은 UTF-16 코드 단위 의미를 유지한다. 코드 포인트 단위 API와 문자열 인덱스/length의 차이를 구분한다. Symbol은 설명이 같은 문자열이어도 서로 다른 값이며 문자열 프로퍼티 키와 분리한다.
- [x] P12-03. 객체의 자체 프로퍼티, 프로토타입, 데이터/접근자 프로퍼티와 writable/enumerable/configurable를 구현한다. 프로퍼티 조회/설정/삭제/열거의 공통 연산을 만들고 모든 내장 객체와 DOM 연결이 이를 사용하게 한다.
- [x] P12-04. 규격의 형 변환, ToPrimitive, 동등 비교/엄격 비교/SameValue 계열과 정수 비트 연산을 공통 함수로 구현한다. Java의 equals, int 변환, 문자열 연결만으로 JavaScript 의미를 대신하지 않는다.
- [x] P12-05. 토큰화에서 Unicode 식별자, 숫자 표기, 문자열/이스케이프, 주석, 줄 끝, 연산자, 템플릿과 정규식 리터럴을 처리한다. 위치/줄/열 정보를 SyntaxError에 제공한다.
- [x] P12-06. 나눗셈과 정규식 리터럴을 구문 문맥으로 구분하고 자동 세미콜론 삽입 규칙을 구현한다. return 뒤 줄바꿈, postfix 연산, 문자열 속 구분 문자 등을 검증한다.
- [x] P12-07. 표현식/문장의 명시적 AST 노드와 연산자 우선순위/결합법칙을 구현한다. 잘못된 토큰과 아직 미구현인 문법은 위치가 있는 오류로 보고하며 빈 문장으로 무시하지 않는다.
- [x] P12-08. Script와 Module 파싱 목표를 구분하고 strict mode, 선언 중복과 기타 early error를 검사한다. 실행 가능한 문법의 범위를 기능 표에 표시한다.
- [x] P12-09. 값 변환/객체 속성/연산자 우선순위/문자열/Unicode/세미콜론/오류 위치를 DOM 없이 검증한다. Rhino 또는 다른 엔진 실행을 제품의 평가 경로에 호출하지 않았는지 확인하고 P12를 완료 처리한다.

### P13. 자체 JavaScript 실행기와 ES6 언어 의미

선행 작업: P12. 산출물: 인터프리터, 실행 환경, 함수/선언/제어 흐름과 ES6 문법 구현.

- [x] P13-01. 우선 AST 인터프리터 방식으로 실행기를 구현한다. LexicalEnvironment/EnvironmentRecord, 실행 문맥, 변수 참조와 Reference 자료형을 분리한다. 최적화나 Java 바이트코드 생성은 정확한 의미 검증 후 별도 작업으로 둔다.
- [x] P13-02. var/함수 선언의 생성과 hoisting, let/const의 블록 스코프와 초기화 전 접근 오류, 재선언과 재대입 제한을 구현한다. Java Map에 이름을 넣기만 하는 방식으로 모든 스코프를 처리하지 않는다.
- [x] P13-03. 산술/비교/논리/비트/조건/할당, short-circuit, 프로퍼티 참조, delete/typeof/in/instanceof와 호출을 구현한다. 평가 순서와 getter/setter의 호출 횟수를 확인한다.
- [x] P13-04. if/switch/for/while/do/for-in, break/continue/label, return/throw/try/catch/finally를 구현한다. 정상 종료/return/throw/break/continue를 명시적인 Completion 자료형으로 표현하여 finally와 중첩 반복문에서 보존한다.
- [x] P13-05. 함수, 클로저, this, arguments, call/apply/bind, new와 프로토타입 연결을 구현한다. strict/non-strict의 this와 arguments 차이를 테스트한다. 함수가 종료되어도 참조되는 상위 스코프는 유지한다.
- [x] P13-06. 객체/배열 리터럴, 축약 프로퍼티/메서드, 계산된 키, 기본 매개변수, rest/spread, 배열/객체 분해 할당, 템플릿 문자열과 태그 템플릿을 구현한다.
- [x] P13-07. 화살표 함수의 this/arguments 캡처와 생성자 호출 제한을 구현한다. 일반 함수를 화살표 표기로 바꾸는 단순 문자열 치환으로 처리하지 않는다.
- [x] P13-08. class/extends/constructor/super, 정적/인스턴스 메서드, getter/setter, 상속과 new.target을 구현한다. 클래스 실행 의미와 초기 오류 조건을 객체 리터럴과 구분한다.
- [x] P13-09. iterator/for-of와 generator/yield/yield*를 구현한다. 중단된 실행 위치와 환경을 명시적으로 보관하고 next/return/throw 및 반복 중 조기 종료의 iterator 정리를 검증한다. generator마다 Java 스레드를 만드는 방식은 사용하지 않는다.
- [x] P13-10. ES6 import/export, 모듈 환경, live binding, namespace, 재수출, 순환 의존성, 인스턴스화와 평가를 구현한다. 모듈 주소 해석과 실제 리소스 요청은 브라우저 연결 계층으로 분리한다.
- [x] P13-11. eval/Function 생성자와 strict mode의 스코프 규칙을 구현한다. 동적 코드도 동일 파서/실행기와 실행 제한을 사용한다. Java 코드나 셸 명령 실행으로 우회하지 않는다.
- [x] P13-12. 실행 단계 수/시간/호출 깊이/배열·문자열 크기 등의 제한과 취소 지점을 구현한다. 무한 반복과 재귀가 EDT를 멈추지 않게 하고, 페이지 이동/폐기 시 실행을 종료할 수 있게 한다. 제한 값과 제한 초과 오류는 문서화한다.
- [x] P13-13. 클로저/TDZ/this/finally/클래스/분해 할당/이터레이터/generator/순환 모듈/동적 코드/취소의 기대 결과를 검증한다. ES2015 문법 목록과 실행 의미 목록을 모두 대조한 뒤 P13을 완료 처리한다.

### P14. ES6 표준 내장 객체와 실행 검증

선행 작업: P13. 산출물: ES2015의 내장 객체/함수와 언어 적합성 결과.

- [x] P14-01. Object/Function/Boolean/Number/String/Array/Error 계열, Math, 전역 상수와 함수의 프로퍼티/생성자/프로토타입 메서드를 규격 목록으로 추적한다. 배열의 빈 슬롯, length 조정과 프로퍼티 순서를 처리한다.
- [x] P14-02. Date의 시간값, 날짜 변환, 파싱, 타임존 경계와 JSON 직렬화를 구현한다. Java Date/Calendar를 사용해도 JavaScript의 범위/변환 규칙을 별도로 검증한다.
- [x] P14-03. RegExp의 구문, 상태, 플래그, lastIndex, 그룹과 관련 String API를 구현한다. Java Pattern과 다른 문법/Unicode/치환 의미를 명시적으로 처리한다. Java Pattern에 입력을 그대로 넘긴 상태를 ES6 정규식 지원 완료로 표시하지 않는다.
- [x] P14-04. JSON parse/stringify의 숫자/이스케이프/순환/undefined/replacer/reviver 규칙을 구현한다. JSON을 eval로 읽거나 Java 객체 직렬화 형식을 웹에 노출하지 않는다.
- [x] P14-05. Map/Set/WeakMap/WeakSet, Symbol과 well-known symbol을 구현한다. 키 비교/삽입 순서/반복 동작을 규격대로 처리하고 WeakMap/WeakSet 때문에 키가 강하게 유지되지 않게 한다.
- [x] P14-06. ArrayBuffer/DataView/TypedArray의 바이트 표현/경계/정렬/엔디언/숫자 변환과 관련 생성자를 구현한다. 타입 배열을 일반 JavaScript Array와 구분한다.
- [x] P14-07. Proxy/Reflect의 동작과 프로퍼티 불변 조건을 구현한다. 원래 객체가 허용하지 않는 결과를 trap이 반환하는 사례의 오류를 검증한다.
- [x] P14-08. Promise의 상태/then 연결/thenable 처리/예외/resolve/reject/all/race와 독립적인 microtask 큐를 구현한다. Promise 콜백을 동기 호출하지 않고, DOM 없는 시험 실행기에서 큐를 소비하여 순서를 검증한다. P15에서는 이 큐를 브라우저 event loop에 연결한다.
- [x] P14-09. ES2015의 Annex B 등 웹 호환 동작을 기능 표에 따로 추적하고 Script/Module 및 strict mode에 따른 차이를 검증한다. 구현한 내장 메서드마다 이름/인수 개수/프로퍼티 속성도 확인한다.
- [x] P14-10. 자체 사례 외에 ES2015 적합성 사례 목록을 작성한다. 외부 검증 자료를 사용할 경우 `tools/` 도구로 내려받고 판본과 이용 조건을 기록하며 허용된 자료만 검증 입력으로 사용한다. 외부 엔진을 실행 의존성으로 넣지 않는다.
- [x] P14-11. 성공/실패/건너뜀/아직 지원하지 않는 사례 수와 이유를 기능별로 기록한다. 전체 ES6 완료는 P13/P14의 대상 목록에 미구현과 설명 없는 건너뜀이 없을 때만 체크한다. 이 조건을 만족하면 P14를 완료 처리한다. (2026-11-25 갱신: 이 단계는 ES2015(ES6) 1차 기반 완료 판정이며, 상향된 프로젝트 최종 목표인 ES2026 및 이전 판본 호환의 전체 완료는 P28(ES2016~ES2022)과 P29(ES2023~ES2026·잔여 항목·이전 ES 호환)의 대상 목록에 미구현과 설명 없는 건너뜀이 없을 때 판정한다.)

### P15. JavaScript와 DOM, 브라우저 작업 흐름 연결

선행 작업: P06~P09, P11, P13, P14. 산출물: 웹 스크립트가 자체 DOM과 렌더러를 제어하는 페이지.

- [x] P15-01. 페이지마다 분리된 JsRealm/Window/Document와 허용된 브라우저 객체를 만든다. DOM을 wrapping하는 객체의 동일성을 유지하여 같은 노드를 두 번 조회해도 JavaScript의 동일 객체 비교가 맞게 한다.
- [x] P15-02. DOM 노드/속성/메서드/컬렉션/Event/EventTarget을 JavaScript 객체 모델에 연결한다. Java 클래스/리플렉션/파일/프로세스/임의 Java 메서드 호출 기능을 자동으로 노출하지 않는다.
- [x] P15-03. innerHTML/outerHTML, createElement/createTextNode, querySelector, classList, style, 요소별 HTML 인터페이스를 연결한다. DOM/스타일 변경 후 필요한 재배치와 repaint가 일어나도록 한다. `getContent()`는 수신 원문을 유지한다.
- [x] P15-04. 인라인 script, 외부 script, 이벤트 핸들러 속성, on... 프로퍼티, addEventListener를 연결한다. 기본/async/defer 스크립트와 DOMContentLoaded/load의 실행 순서를 처리한다. ES6 모듈을 페이지에서 불러오는 방식의 규격과 일반 script와의 차이도 기능 표에 기록한다.
  - [x] P15-04-a. script 발굴 시 취소 가능한 외부 소스 요청을 시작하고 완료 결과를 DOM 소유자에게 전달한다. 입력: 지연된 일반/async/defer 요청과 페이지 교체·비활성화; 기대: 병렬 가져오기와 소유권을 벗어난 DOM 실행 금지, 늦은 콜백 억제; 구현: js.host의 소스 요청 계약, core 스크립트 요청 상태와 파서 제어; 완료 조건: JRE 6 요청 시작/완료 순서·스레드·취소 통합 시험 통과.
  - [x] P15-04-b. async를 준비된 시점에 실행하고 파서 대기/EOF 이후에도 이벤트 루프를 진행한다. 입력: 서로 다른 응답 순서의 async, 지연 일반 script/CSS, defer와 DOMContentLoaded/load; 기대: async를 문서 순서나 EOF 뒤로 고정하지 않음, DOMContentLoaded는 async 완료를 기다리지 않음, load는 필요한 작업을 기다림; 구현: PageScripts/파서 소유자 루프/페이지 로딩 단계; 완료 조건: JRE 6 제어된 HTTP 장벽으로 가능한 순서와 금지 순서를 검증. 현재 completeParsing의 async 목록 순차 실행은 완료 근거가 아니다.
    - [x] P15-04-b-1. 스크립트 범위의 준비 시 실행·문서 큐 인계·동적 스크립트. 입력: 응답 순서를 바꾼 async/defer/차단 스크립트(HTTP 장벽), 느린 async 중 DOMContentLoaded/확정/load, 스크립트가 삽입한 인라인·외부·`async=false` 스크립트, 이동·비활성화; 기대: async는 가져오는 대로(파서 대기 중이거나 확정 뒤 문서 큐에서) 실행, DOMContentLoaded는 기다리지 않고 페이지는 확정되며 load는 스크립트 완료 뒤, 동적 스크립트 순서·중첩 마이크로태스크 지연, 늦은 응답 억제; 구현: `js/host/PageScripts.java`, `ScriptLoads.java`, `ElementExtras.java`, `html/ParserNodeData.java`; 완료 조건: `ScriptLoadingTest` 및 `ParallelScriptLoadingTest`(실제 컴포넌트·HTTP 장벽) JRE 6 통과(2026-11-16).
    - [x] P15-04-b-2. load가 CSS/이미지/프레임 같은 하위 리소스 로딩도 기다린다. 입력: 지연 이미지·스타일시트·iframe 이 있는 페이지의 load/`onload`; 기대: 모든 필수 리소스가 끝나거나 실패한 뒤 load; 구현: 리소스 대기 훅(`PageScripts` 로드 차단자 + `PageResources`/미디어/프레임 완료); 완료 조건: P18-05(이미지 load/error 이벤트), P19-08(진행률 통합), P20-02(프레임) 연결 뒤 JRE 6 HTTP 장벽 시험. 완료(2026-11-17): 지연 이미지 `ImageLoadIntegrationTest.testWindowLoadWaitsForSlowImage`, 지연 스타일시트 `LoadProgressIntegrationTest.testSlowStylesheetKeepsTheLoadOpen`, 지연 iframe `FrameRenderingTest.testParentLoadAndProgressWaitForASlowFrame`(모두 실제 컴포넌트와 HTTP 장벽, 이미지·프레임 실패 시 load 가 영구히 막히지 않음은 `testBrokenImagesFireErrorAndDoNotBlockLoad`, `testFailedFrameShowsErrorInsideTheFrameOnly`), FRAMES 병합 뒤 전체 회귀(2643 통과)에서 통과.
  - [x] P15-04-c. ES2015 모듈 언어와 브라우저 로딩 규칙을 분리하여 module graph/async/defer 및 MIME/CORS/credentials를 연결한다. 입력: 상대/리디렉션 의존성·순환·중복 모듈, 잘못된 MIME·다른 오리진·쿠키; 기대: 그래프별 올바른 1회 평가/순서와 모듈 전용 요청 정책; 구현: ModuleLoader/ScriptSource, 페이지 요청·오리진 정책과 script 준비; 완료 조건: 조회 판본을 기능 표에 고정하고 JRE 6 실제 HTTP 모듈 통합 시험 통과. HTML5 2014에 없는 브라우저 module 호스트 규칙은 WHATWG HTML 조회 판본을 별도로 기록한다.
- [x] P15-05. 파싱 중 script가 DOM을 변경하거나 document.write로 입력을 추가할 때 HTML 파서가 이어서 처리하게 한다. 단순히 문서 파싱 후 모든 script를 한꺼번에 실행하는 방식으로 기본 script를 완료 처리하지 않는다.
- [x] P15-06. task/microtask 큐와 event loop를 구현하고 한 문서의 DOM/JavaScript 변경을 직렬화한다. 타이머/입력/네트워크 완료/Promise 처리 순서와 microtask 실행 지점을 검증한다. EDT 대기와 엔진 대기가 서로 순환하지 않게 한다.
- [x] P15-07. setTimeout/clearTimeout/setInterval/clearInterval과 대상 목록의 animation frame API를 연결한다. 페이지가 교체되면 이전 페이지의 작업을 취소하고 오래된 콜백이 새 페이지 DOM을 바꾸지 못하게 한다.
- [x] P15-08. location/document.URL/document.baseURI, 브라우저 history와 링크/폼 기본 동작을 공통 이동 제어기에 연결한다. `<a download>`와 스크립트 이동의 다운로드 판정도 같은 제어기에서 처리한다. 임의 스키마/다른 오리진/프레임 접근이 이동 정책을 우회하지 않게 한다. 완료(2026-11-17): 하위 a·b·c(스크립트 이동, 링크·폼·`<a download>`) 외에 프레임의 이동도 같은 정책(`NavigationPolicy`/`FrameNavigator`)을 거친다(`FrameNavigationTest` 11건: 차단 스킴 `testBlockedSchemesStayBlockedInFrames`, target `_top`·이름·`window.open`, 프레임 지역 이력, 폼 target, 프래그먼트; `FrameSandboxTest` 7건: allow-forms/popups/top-navigation 없는 샌드박스의 이동 제한), FRAMES 병합 뒤 전체 회귀에서 통과.
  - [x] P15-08-a. 페이지 확정 전 타이머를 보류하고 확정 뒤 문서 큐에서 실행하는 스케줄러를 만든다. 이 하위 기반의 선행 범위는 P03의 문서 큐와 P15-06/07의 Scheduler 계약이다. 입력: 확정 전/후 타이머, 취소·교체·폐기·참조 해제; 기대: 직렬 실행과 늦은 콜백 억제, 공용 시계가 페이지를 강하게 붙잡지 않음; 구현: `core/DocumentScheduler.java`; 완료 조건: JRE 6 큐/수명/ReferenceQueue 시험 통과. P15 단계 전체의 선행·완료 조건은 유지한다.
  - [x] P15-08-b. 파싱 전 PageScripts/HostEnvironment를 만들고 수명·리소스·Storage·CSS를 연결한다. 입력: 파싱 중 script/document.write, 외부/defer/async/module, 타이머/Promise/DOM 변경; 기대: 동일 문서 소유권과 원문 보존, 공통 요청 정책 및 이동 중 취소; 구현: `core/ParsingPageLoader.java`, `HtmlPageDocument.java`, 페이지 런타임; 완료 조건: 실제 SwingWebPanel 통합 페이지 시험 통과.
    - [x] P15-08-b-1. 실행 중 잠금을 기다리지 않는 스크립트 폐기 요청을 분리한다. 입력: 페이지 작업이 잠금을 소유한 동안 중단 요청, 대기 타이머/이벤트와 후속 해제; 기대: 즉시 disposed/실행 취소 표시, 새 실행 억제, 별도 스레드에서 완전 해제 가능; 구현: `js/host/PageScripts.java`; 완료 조건: JRE 6 동시성·콜백/해제 및 기존 JS host 회귀 통과. 런타임 설치는 상위 b의 남은 작업이다.
    - [x] P15-08-b-2. 표준 로더가 HTML 파싱 전에 페이지 실행 환경을 설치하고 컴포넌트의 쿠키·Storage·스크립트 요청·수명과 연결한다. 입력: 파싱 중 DOM 관측/document.write, 외부 script, Promise/타이머, 교체·비활성화·폐기 중 실행; 기대: 원문 보존, 확정 전 타이머 보류, 취소 후 실행 억제와 세션별 저장소; 구현: `core/PageRuntime.java`, `ParsingPageLoader.java`, `HtmlPageDocument.java`, `BrowserSession.java`, `SwingWebPanel.java`; 완료 조건: JRE 6 실제 컴포넌트 통합과 수명 시험 통과.
    - [x] P15-08-b-3. 페이지 CSS/레이아웃 조회와 실제 입력 이벤트를 실행 환경에 연결한다. 입력: getComputedStyle/getBoundingClientRect와 스크롤, 신뢰 click/Promise/취소; 기대: 같은 문서 큐에서 정확한 스타일·뷰포트 좌표와 작업 종료 체크포인트; 구현: `core/PageRuntime.java`, `PageView.java`, `PageInput.java`, `js/host/PageScripts.java`; 완료 조건: 실제 컴포넌트 스타일·좌표·클릭 통합 시험 통과. 외부 CSS 차단과 async/module 실행 순서도 상위 b 완료 전에 검증한다.
      - [x] P15-08-b-3-a. 실제 포인터 click을 신뢰 이벤트와 페이지 작업 종료 체크포인트로 전달하고 중단 직후 JS 리스너를 차단한다. 입력: const/화살표 클릭 카운터, Promise/MutationObserver/타이머, preventDefault, 비활성화 직후 Java DOM/기본 링크; 기대: JS 작업 순서와 신뢰성 유지, 중단된 JS는 재개하지 않고 기본 이동 유지; 구현: PageScripts/DomBridge/JS 리스너, HtmlPageDocument/PageInput; 완료 조건: JRE 6 실제 AWT 전달·그리기·기본 링크 통합 시험 통과.
      - [x] P15-08-b-3-b. 파싱 중 및 확정 뒤 CSS·배치·뷰포트 좌표 조회를 연결한다. 입력: 외부/내부 스타일과 DOM 변경 직후 조회, JScrollPane 이동; 기대: 같은 문서의 최신 계산 스타일과 실제 뷰포트 좌표; 구현: PageRuntime/PageView 및 연결 서비스; 완료 조건: JRE 6 파싱·그리기·스크롤 좌표 통합 시험 통과.
        - [x] P15-08-b-3-b-1. 확정 뒤 동일 페이지 CSS/레이아웃 엔진 조회를 연결하고 DOM 변경 직후 레이아웃을 동기 반영한다. 입력: 타이머/클릭 중 계산 스타일·사각형, 표시/숨김, JViewport 이동·크기; 기대: 문서 큐의 최신 스타일과 뷰포트 기준 border-box 합집합, EDT 선행 통지 여부에 독립적인 확정 후 조회; 구현: PageRuntime/PageView/ParsingPageLoader/SwingWebPanel; 완료 조건: JRE 6 실제 컴포넌트 조회·재배치·스크롤 시험 통과. 파싱 중 조회·외부 CSS 차단은 다음 하위 항목이다.
        - [x] P15-08-b-3-b-2. 파서 소유 중에도 CSS/배치 조회를 제공하고 앞선 차단 스타일시트를 반영한다. 입력: 파싱 중 내부/외부/import 스타일과 조회, 지연 CSS와 이동 취소; 기대: 올바른 파서 순서·문서 소유권·스크립트 차단, 다음 이동을 막지 않는 취소; 구현: 페이지 표현 상태와 로더/뷰 인계; 완료 조건: JRE 6 파싱 시 스타일·좌표·네트워크/취소 통합 시험 통과.
          - [x] P15-08-b-3-b-2-a. 파서와 확정 후 뷰가 동일 페이지 표현 상태를 소유권 인계하도록 분리한다. 입력: 파싱 중 내부 스타일·좌표 조회와 이후 변경/타이머/뷰포트, 파싱 실패·비활성화·폐기; 기대: 단일 CSS/리소스/배치 상태, 원문 보존, EDT 대기 없는 해제와 중단 후 HTML/CSS 유지; 구현: PagePresentation/PageCleanup, PageView/PageRuntime/HtmlPageDocument/ParsingPageLoader; 완료 조건: JRE 6 파싱 중 조회·인계·기존 컴포넌트 회귀 통과. 외부 CSS 대기는 다음 항목에서 검증한다.
          - [x] P15-08-b-3-b-2-b. 앞선 적용 가능한 파서 스타일시트/import 완료를 일반·defer 스크립트 실행 전에 기다린다. 입력: 지연 CSS/import와 내부·외부 script, 미일치 media/비활성/동적 스타일, 교체·JS 비활성화 중 대기; 기대: 실행 시 올바른 스타일/좌표, 불필요한 차단 없음, 즉시 취소 및 다음 이동 보장; 구현: PageResources/페이지 표현과 contextual CSS loader/HostEnvironment/PageScripts; 완료 조건: JRE 6 요청·차단·비차단·취소 통합 시험 통과, 조회한 HTML5 2014 규칙 기록.
  - [x] P15-08-c. location/history/링크/폼과 다운로드를 공통 이동 정책으로 연결한다. 입력: 스크립트 assign/replace/reload/go, 링크 download와 금지 주소/오리진; 기대: 올바른 이력 및 단일 다운로드 판정, 정책 우회 없음; 구현: `core/BrowserSession.java`, 페이지 호스트, `core/PageInput.java`; 완료 조건: 요청·이력·다운로드 통합 시험 통과.
    - [x] P15-08-c-1. 스크립트·링크의 페이지 시작 이동을 공통 이동 정책으로 연결한다(같은 문서 안의 프래그먼트 이동 포함). 입력: `location.assign/replace/href/hash`, `reload`, `history.go/back/forward`, 차단 스킴·네트워크 문서의 classpath 주소, 같은 문서의 앵커 링크 클릭과 뒤/앞 이동; 기대: 허용된 주소만 이동하고 replace는 이력 항목을 더하지 않으며 프래그먼트만 바뀌면 재요청 없이 URL/이력/hashchange/스크롤이 처리됨, 스크립트가 바로 읽는 `location.href`가 새 주소; 구현: `core/NavigationPolicy.java`, `BrowserSession.java`, `PageRuntime.java`, `PageInput.java`, `PageSnapshot.java`, `HtmlPageDocument.java`, `SwingWebPanel.java`; 완료 조건: `ScriptNavigationTest`(실제 컴포넌트·HTTP) JRE 6 통과(2026-11-16). `:target` 선택자 상태는 P11-02 연동으로 남김.
    - [x] P15-08-c-2. `<a download>` 링크와 폼 제출을 같은 정책·다운로드 판정으로 연결한다. 입력: 동일 오리진/교차 오리진 download 링크, 폼 GET/POST 이동과 금지 주소; 기대: 단일 다운로드 판정, 폼 본문 직렬화는 P11-06 에서; 구현: `PageInput`, `BrowserSession`, `NavigationRequest`, `NetworkPageLoader`; 완료 조건: P11-06/P11-09 와 함께 요청·이력·다운로드 통합 시험 통과.
- [x] P15-09. document.cookie를 P04 쿠키 정책에 연결한다. 사용자 에이전트 객체, DOMException, console 및 대상 브라우저 API의 오류를 JavaScript 측에서 올바른 객체로 전달한다.
- [x] P15-10. `setJavascriptEnabled(false)`에서 script, 인라인 핸들러, 타이머와 후속 script 실행을 중지한다. HTML/CSS/링크/기본 폼 기능은 계속 동작한다. true로 되돌려도 이미 중단한 페이지 script를 자동 재실행하지 않고, 다음 콘텐츠 설정/이동/새로고침부터 정상 실행하도록 정한다.
- [x] P15-11. MutationObserver 등 대상 DOM API의 변경 통지를 이벤트 작업 흐름과 연결한다. 원래 콜백을 호출한 뒤 발생한 변경도 규격 순서에 맞게 처리한다.
- [x] P15-12. const/화살표 함수로 클릭 횟수를 바꾸고 요소 텍스트/class/style을 수정하는 페이지를 실행한다. 이벤트 취소, Promise/타이머 순서, JavaScript 비활성, 실행 오류/무한 반복, 이동 중 취소와 원문 보존을 확인하고 P15를 완료 처리한다.

### P16. Storage API와 임시 파일 저장소

선행 작업: P03, P15. 산출물: StorageEntry, 오리진별 Storage와 프로세스 전용 임시 파일.

- [x] P16-01. length/key/getItem/setItem/removeItem/clear와 문자열 변환/존재하지 않는 키 반환을 구현한다. DOM Storage 객체를 일반 Java Map처럼 그대로 공개하지 않는다. 객체 프로퍼티 방식 접근도 규격대로 연결한다.
- [x] P16-02. sessionStorage는 BrowserSession의 인스턴스 필드에 두고 같은 컴포넌트의 오리진별 영역으로 나눈다. JVM 전역 Map에 컴포넌트나 sessionStorage를 강한 참조로 등록하지 않는다.
- [x] P16-03. localStorage는 프로세스별 하나의 관리 객체로 공유하되 저장 데이터만 보관한다. 프로세스마다 구별되는 임시 경로를 만들고 다른 프로세스의 저장 파일을 읽거나 지우지 않는다. 오리진에는 명시/기본 포트 정규화를 적용한다.
- [x] P16-04. 저장 파일에 형식 식별자, 버전, 오리진/키/값과 길이 정보를 명시한다. 문자열은 UTF-8로 읽고 쓰며 길이/항목 수 제한을 검사한다. Java 객체 역직렬화로 파일을 읽지 않는다.
- [x] P16-05. 읽기 시 파일 부재는 빈 저장소로 처리한다. 외부 삭제를 감시하거나 즉시 복구하지 않고, 다음 실제 읽기에서 부재를 처리한다. 파싱 실패/잘린 데이터/알 수 없는 버전은 해당 프로세스 저장소를 초기화한 뒤 사용한다.
- [x] P16-06. 같은 프로세스의 읽기/쓰기/clean을 동기화한다. 임시 파일에 먼저 기록한 뒤 교체하고, Java 6의 rename 동작이 실패할 때 원본과 새 파일을 잃지 않는 복구 절차를 구현한다. 임시 경로 밖으로 쓰기/삭제하지 않는다.
- [x] P16-07. 저장 용량 제한과 초과 오류를 문서화한다. 현재 오리진을 계산할 수 없는 내부 주소의 저장소 정책을 정하고, 다른 웹 오리진에 접근 권한을 주지 않는다. classpath 문서끼리 공유할 범위도 명시한다.
- [x] P16-08. localStorage 변경을 같은 오리진의 다른 활성 문서에 storage 이벤트로 알린다. 변경을 수행한 문서에 같은 이벤트를 중복 전달하지 않는다. 컴포넌트별 sessionStorage의 통지 범위는 별도로 구현한다.
- [x] P16-09. `getLocalStorage`/`getSessionStorage`의 복사본과 `clean()`을 연결한다. 한 컴포넌트의 clean이 프로세스 공용 localStorage를 비우는 동작과 다른 컴포넌트의 조회/통지를 확인한다. 자동 종료 파일 삭제를 요구하지 않는다.
- [x] P16-10. 컴포넌트 두 개의 session 분리/local 공유, 오리진 분리, 다른 프로세스 분리, 파일 외부 삭제, 파일 손상, 동시 쓰기, 용량 초과와 clean을 검증한다. GC 시점 자체를 보장한다고 주장하지 말고 강한 외부 참조 때문에 수거가 막히지 않는지 확인한다. P16을 완료 처리한다.

### P17. MIME별 콘텐츠와 오류 화면

선행 작업: P07~P09, P15. 산출물: HTML/텍스트/Markdown/XHTML 처리기와 오류 페이지 생성기.

- [x] P17-01. Content-Type의 타입/매개변수/charset을 분리하고 대소문자/공백을 처리한다. 네트워크 응답과 `setContent`가 같은 콘텐츠 처리 경로를 사용하게 한다. MIME이 없거나 미지원일 때의 표시 정책도 기록한다. 네트워크 응답 중 주 문서로 표시할 수 없는 것은 P01의 다운로드 계약으로 넘기고, `setContent`의 미지원 MIME은 다운로드 대상이 아니라 P01-17의 입력 오류 정책을 따른다.
- [x] P17-02. text/plain은 태그/스크립트로 해석하지 않고 줄바꿈과 원문을 보존하여 표시한다. HTML처럼 보이는 문자열을 전달해도 스크립트가 실행되지 않는지 확인한다.
- [x] P17-03. text/markdown의 기준 문법과 판본을 정한다. 자체 블록/인라인 파서로 제목, 문단, 목록, 인용, 코드, 강조, 링크, 이미지와 이스케이프를 구현한다. 코드 속 HTML을 실행하지 않으며, 원문 HTML을 허용하는 문법의 처리 정책은 명시한다.
- [x] P17-04. Markdown에서 생성한 HTML은 동일 DOM/렌더링 경로를 사용하고 `getContent()`는 원래 Markdown을 반환한다. 변환된 HTML로 원문과 이력 내용을 덮어쓰지 않는다.
- [x] P17-05. application/xhtml+xml은 XML의 대소문자/네임스페이스/문법 오류를 처리한다. Java 표준 XML 파서를 사용한다면 외부 엔티티와 외부 DTD 접근을 막고 결과를 자체 DOM으로 변환한다. XML 오류를 관대한 HTML 복구로 숨기지 않는다.
- [x] P17-06. 4xx/5xx, DNS/연결/제한 시간, 차단 스키마, 클래스패스 누락, FTP 실패에 대한 오류 화면을 만든다. 응답 코드/주소/재시도 링크를 표시하고, 오류 주소/메시지를 HTML에 넣을 때 이스케이프한다.
- [x] P17-07. 서버 오류 본문과 표시용 오류 DOM을 분리하고 P01의 원문 반환 계약을 지킨다. 오류 페이지 내부 링크도 일반 이동/이벤트 정책을 사용하게 한다.
- [x] P17-08. 네 MIME의 표시/원문/이력 복원/스크립트 동작, 잘못된 XHTML, Markdown 코드, MIME 매개변수, 오류 페이지를 검증한다. 오류 화면이 이전 정상 페이지의 JavaScript나 타이머를 계속 실행하지 않는지 확인하고 P17을 완료 처리한다.

### P18. 이미지, 오디오와 비디오 대체 표시

선행 작업: P04, P09, P11, P15. 산출물: 대상 형식별 디코더, 미디어 상태와 DOM 이벤트, 대체 표시.

- [x] P18-01. 이미지/오디오의 가져오기, 형식 판별, 디코딩, 크기/시간 정보, 표시/재생 상태를 분리한다. 확장자만 믿지 않고 MIME과 파일 시그니처를 함께 검사한다. 실패 종류를 접근 실패/형식 미지원/손상으로 구분한다. 완료(2026-11-17): 이미지·오디오 모두 시그니처 판별과 실패 종류 구분 `MediaFailureKindsTest` 5건(대응표 `docs/progress/media-matrix.md` 4절), 접근 실패는 네트워크 계층·소리 출력에서 `AudioRobustnessIntegrationTest` 로 확인.
- [x] P18-02. ImageIO/Java Sound의 공개 API로 읽을 수 있는 형식을 먼저 연결한다. 실제 JRE 6의 지원을 확인하고, JRE가 제공하지 않는 형식은 자체 디코더 작업으로 기능 표에 남긴다. 자체 디코더는 순수 Java로 작성하고 OS 코덱, 네이티브 디코더, 외부 실행 파일을 호출하지 않는다. 최신 개발 JRE에서 읽힌다는 이유로 JRE 6 지원으로 표시하지 않는다. 완료(2026-11-17): JDK 6u45 의 `ImageIO.getReaderFormatNames()`/`AudioSystem.getAudioFileTypes()`/믹서를 실제 실행해 기록했고(`media-matrix.md` 1절) JRE 가 못 읽는 형식은 모두 자체 디코더로 구현했다.
- [x] P18-03. 이미지 대상 표의 PNG/APNG/GIF/JPEG/SVG/WebP/AVIF 등 조사된 형식과 변형을 각각 구현한다. 이 예시 목록만으로 '모두'를 판정하지 말고 P00의 전체 목록과 대조한다. 애니메이션/투명도/진행형 JPEG/방향 정보/색 처리도 독립 검증한다. 완료(2026-11-18): 방향 정보(JPEG EXIF, PNG `eXIf`, WebP `EXIF`, AVIF `irot`/`imir`/`clap`, CSS `image-orientation`), 색 관리(ICC 행렬/TRC·회색조 프로필, PNG gAMA/cHRM/cICP/iCCP, JPEG/WebP/BMP/AVIF 프로필, CICP), AV1 필름 그레인·인트라 블록 복사·초해상도·인터 프레임 전체(단일/복합 참조, OBMC, 워프, 마스크 복합)·애니메이션 AVIF(`avis`)·계층 이미지(`a1op`/`lsel`)·중첩 오버레이를 libdav1d(이 PC 의 ffmpeg)와 프레임별 비트 단위로 비교해 구현·검증했다(정지 77개 스트림, 시퀀스 39개 321프레임, 애니메이션 파일 11개, 계층 11개; `Av1StreamTest`, `Av1SequenceTest`, `AvifSequenceTest`, `AvifLayerTest`). 병합 뒤 통합 전체 3542 passed, 0 failed, 12 skipped (StaticStateAuditTest was the only failure and was fixed and rerun alone). **남은 한계(기능 표 IMG-* 행에 기록, 대상 판정은 조정자 결정)**: 이중 필터·실제 공간 계층 간 예측·다른 도구가 만든 애니메이션 AVIF 는 비트 단위로 확인하지 못함, ICC 룩업 테이블/CMYK 프로필과 PQ/HLG 톤 매핑 곡선은 적용하지 않음, JPEG 산술/무손실/12비트, BMP BI_JPEG/BI_PNG/RLE24, SVG 의 CSS/SMIL 애니메이션은 브라우저(Chromium)도 일부 지원하지 않거나 별도 기능이라 명시적 한계로 둠(`docs/progress/media-matrix.md` 10.5절).
- [x] P18-04. SVG의 자체 DOM/좌표/도형/경로/문자/변환/스타일 처리와 외부 리소스 제한을 구현한다. SVG 파일을 빈 이미지로 읽은 상태를 지원 완료로 표시하지 않는다.
- [x] P18-05. img/picture/source의 크기, 자연 크기, src/srcset/sizes, 오디오 source 목록의 형식 선택을 처리한다. 로딩 완료/실패 이벤트를 DOM에 알리고 배치에 필요한 크기가 바뀌면 재배치한다.
- [x] P18-06. 이미지/오디오 URL 실패 시 해당 위치에 미지원 URL과 alt가 있으면 그 내용을 표시한다. audio의 alt는 프로젝트 확장 속성으로 처리하고 HTML 자체의 대체 자식 콘텐츠도 고려한다. 깨진 파일명/alt를 HTML로 실행하지 않는다.
- [x] P18-07. 오디오 대상 표의 PCM/WAV/AIFF/AU/MP3/AAC/Ogg 계열/FLAC 등 조사된 코덱·컨테이너를 각각 구현한다. 자체 디코딩 결과를 Java Sound에 전달할 PCM으로 바꾸며, 확장자가 같아도 실제 코덱이 다른 사례를 처리한다.
- [x] P18-08. audio의 재생/일시정지/종료/탐색/반복/음량/음소거, preload/autoplay/controls와 Media 관련 DOM 상태/이벤트를 대상 규격대로 구현한다. 버퍼와 오디오 라인을 닫고, 긴 오디오 전체를 항상 메모리에 적재하지 않도록 한다. 완료(2026-12-11): Java 6 자동 회귀에서 네트워크·준비 상태, 수신 중 PCM·탐색·재개 및 수명 정리를 검증했다. 코덱별 수신 중 경로와 제약은 기능 표 AUD-10에 있고, 실제 청취는 개발자의 샘플 웹게임 확인으로 이월했다.
  - [x] P18-08-a. 입력: `controls`가 있는 오디오와 없는 오디오가 섞인 페이지에서 Tab, 재생·탐색·음량·음소거 키 및 취소된 키 이벤트. 기대: 컨트롤이 Tab 순서와 포커스 표시를 가지며 마우스와 같은 미디어 기본 동작이 키에서도 동작한다. 구현: `dom.FocusManager`, `core.PageKeyboard`, `core.HtmlPageDocument`, `AudioControlsIntegrationTest`. 완료(2026-11-26): JRE 6에서 AWT 키 입력·DOM 취소·재생 상태와 마우스·포커스·편집 회귀 총 28건 통과. 실제 소리 청취는 P18-08·P22-10에 남는다.
  - [x] P18-08-b. JavaScript를 허용하지 않은 문서에서도 HTML 오디오를 재생한다(HTML5 REC §4.7.10.13). 완료(2026-11-26): 새 문서·하위 프레임·열린 문서 설정 변경을 지원하고 컨트롤 생략 시 사용자 에이전트 UI를 표시한다.
    - [x] P18-08-b1. 입력: 사용자 컨트롤과 스크립트의 `play()` 호출, 실패·미로딩·재시작 사례. 기대: 두 경로가 같은 재생 상태 전이를 거치고 사용자 조작은 JavaScript 프라미스 없이 시작할 수 있으며 스크립트 호출의 프라미스 동작은 유지한다. 구현: `js.host.MediaElements`. 완료(2026-11-26): JRE 6 미디어 상태·프라미스 및 컨트롤 회귀 58건 통과.
    - [x] P18-08-b2. 입력: JavaScript를 끈 상태에서 새 최상위 HTML 문서의 `audio controls`, `preload=none`, `autoplay`, 오류 응답과 페이지 폐기. 기대: 기존 미디어 상태 기계가 문서 작업 큐에서 JavaScript 실행 환경 없이 리소스·출력·컨트롤과 수명을 처리한다. 구현: `MediaElements`, `UnscriptedMedia`, `PageAudio`, `ParsingPageLoader`, `HtmlPageDocument`, `AudioControlsIntegrationTest`. 완료(2026-11-26): JRE 6에서 가짜 출력의 PCM·수명·진행률, 스크립트 미요청, 기존 스크립트 미디어를 포함해 91건 통과.
    - [x] P18-08-b3. 입력: 현재 페이지에서 JavaScript를 끄는 경우, 스크립트를 차단한 프레임 및 `controls`가 생략된 오디오. 기대: 문서와의 수명·샌드박스 설정을 지키며 스크립트 없이 오디오가 조작 가능하다. 구현: `BrowserSession`, 프레임 문맥, 문서 미디어 호스트 및 컨트롤 배치. 완료(2026-11-26): 하위 사례의 전환·프레임 수명·권한과 입력을 JRE 6에서 검증했다.
      - [x] P18-08-b3a. 입력: `allow-scripts`가 없는 샌드박스 프레임의 `preload=none autoplay controls` 오디오와 사용자의 재생 및 프레임 폐기. 기대: 스크립트와 자동 재생은 차단되며 사용자의 조작으로는 재생되고 교체 시 출력이 닫힌다. 구현: `ParsingPageLoader`, `PageAudio`, `HostEnvironment`, `MediaElements`, `AudioControlsIntegrationTest`. 완료(2026-11-26): JRE 6에서 프레임 로드·샌드박스·출력 수명 및 미디어 회귀 57건 통과.
      - [x] P18-08-b3b. 입력: 실행 중인 페이지에서 호스트가 JavaScript를 끄고 오디오 컨트롤을 조작하는 경우. 기대: 기존 스크립트 작업과 Web Audio가 종료되고 HTML 오디오는 다시 조작할 수 있다. 구현: `BrowserSession`, `PageRuntime`, `HtmlPageDocument`, `PageAudio`. 완료(2026-11-26): JRE 6에서 확정된 문서와 파싱 중 문서의 제어 재연결, Web Audio·worker 등의 정리 및 전환 경합을 검증했다. 열린 문서에서는 사용자 재생 요청으로 오디오를 처음부터 다시 시작한다.
      - [x] P18-08-b3c. 입력: 스크립트가 없는 문서에 `controls` 속성을 생략한 오디오. 기대: 사용자 에이전트 컨트롤을 배치·표시하여 조작할 수 있고 원문과 HTML 속성의 값은 보존한다. 구현: `dom.Document`, `dom.Element`, `UaStyleSheet`, `PagePresentation`, 미디어 렌더링과 입력. 완료(2026-11-26): JRE 6 키보드·마우스·원문·레이아웃 및 관련 회귀 92건 통과.
  - [x] P18-08-c. 긴 오디오의 원문을 임시 파일에 보관하고 재생기는 필요한 바이트만 읽는다. 완료(2026-11-26): 기본 코덱의 파일 경로, 다운로드·재생·탐색·취소와 파일 수명을 JRE 6에서 검증했다.
    - [x] P18-08-c1. 입력: 배열 및 파일 원천의 WAV·AIFF·AU와 PCM·압신·ADPCM 표본. 기대: 블록 단위로 읽고 배열과 같은 PCM 및 탐색 결과를 생성한다. 구현: `media.audio.pcm`의 소스와 디코더. 완료(2026-11-26): 원천별 출력·닫힘 검증, 72 MiB WAV의 32 MiB 힙 검증, 기존 디코더 회귀 통과.
      - [x] P18-08-c1a. 입력: 정수·부동 소수점 PCM과 짧은 마지막 ADPCM 블록을 감싼 배열/파일 `ByteSource`. 기대: 샘플 변환과 탐색은 같고 원천을 닫으며 중단·읽기 실패를 명확히 반환한다. 구현: `PcmSources`, `RawPcmSource`, `RawFloatSource`, `AdpcmSource`. 완료(2026-11-26): JRE 6 배열/파일 원천 비교와 PCM·ADPCM·참조 디코딩 회귀 53건 통과.
      - [x] P18-08-c1b. 입력: 헤더·오프셋·자료 오류가 있는 WAV/AIFF/AU, 작은 힙보다 큰 WAV. 기대: 헤더를 필요한 만큼 읽고 파일의 처음과 끝을 탐색·디코딩하며 오류 종류가 유지된다. 구현: `WavDecoder`, `AiffDecoder`, `AuDecoder` 및 파일 디코딩 시험. 완료(2026-11-26): JRE 6의 32 MiB 힙 파일 시험 4건과 PCM·ADPCM·참조 회귀 55건 통과.
    - [x] P18-08-c2. 입력: MP3·AAC·FLAC·Ogg·WebM의 압축 음원과 손상 사본. 기대: 프레임·패킷 단위 원천을 사용하고 기존 결과가 유지된다. 구현: 코덱별 컨테이너·소스. 완료(2026-11-26): 기본 압축 코덱의 파일 디코딩과 참조 검증을 마쳤다. 레지스트리의 재생 경로 연결은 P18-08-c3a에서 검증한다.
      - [x] P18-08-c2a. 입력: 배열·파일의 MPEG-1/2/2.5 Layer III 음원, ID3·Xing/LAME 태그, 짧은 마지막 프레임. 기대: 프레임 단위로 읽고 메타데이터·PCM·역방향 탐색과 오류 종류를 유지한다. 구현: `Mp3Header`, `Mp3Source`, `Mp3Decoder`. 완료(2026-11-26): JRE 6에서 참조 음원 16개와 잘린 사본의 배열/파일 PCM 및 역탐색을 비교하고 원천 정리를 확인했다. 관련 회귀 총 32건 통과.
      - [x] P18-08-c2b. 입력: AAC의 ADTS와 MP4/M4A, 편집 목록, 조각화된 트랙 및 손상 사본. 기대: 디스크의 샘플 테이블과 원시 블록을 부분적으로 읽으며 배열 PCM 및 탐색 동작을 유지한다. 구현: `Mp4File`, `AacDecoder`, `AacSource`, `AacFloatSource`. 완료(2026-11-26): 파일·배열·참조 AAC 회귀와 파일 수명 확인.
        - [x] P18-08-c2b1. 입력: MP4의 일반·조각화 샘플 표와 큰 `mdat`, 손상된 크기 또는 범위. 기대: 본문을 복사하지 않고 박스 크기와 트랙 정보를 읽고 잘못된 범위를 거부한다. 구현: `Mp4File`, `Mp4FileTest`. 완료(2026-11-26): JRE 6의 32 MiB 힙에서 72 MiB `mdat`와 일반·조각 파일을 확인하고 잘못된 확장 길이를 거부했다. 관련 회귀 37건 통과.
        - [x] P18-08-c2b2. 입력: 파일의 ADTS·M4A 표본, MP4의 초기 지연·정확한 길이와 CRC 헤더가 있는 ADTS. 기대: PCM 16비트 및 float을 블록만 읽어 출력하고, 파일 오류 및 소유권을 보존한다. 구현: `AacDecoder`, `AacBlockInput`, `AacSource`, `AacFloatSource`. 완료(2026-11-26): 참조 AAC 25개와 CRC 필드를 추가한 ADTS를 파일·배열에서 비교했다. 탐색 및 소스 닫힘을 포함한 JRE 6 회귀 38건 통과.
      - [x] P18-08-c2c. 입력: 배열·파일의 Ogg Vorbis·Opus·FLAC 및 손상·연쇄 자료. 기대: 색인에 위치와 그라뉼을 남기고 페이지 단위 체크섬 검증과 패킷 추출을 수행한다. 구현: `media.audio.ogg`와 형식별 디코더. 완료(2026-11-26): 패킷·PCM·탐색과 파일 소유권, 손상·연쇄 입력 회귀 통과.
        - [x] P18-08-c2c1. 입력: 분할 패킷, 잘못된 CRC, 캡처 간 잡음 및 작은 파일 창의 Ogg. 기대: 기존과 같은 논리 스트림·패킷·그라뉼을 반환하며 활성 페이지 한 개만 읽고 원천은 호출자가 소유한다. 구현: `OggPage`, `OggReader`, `OggStream`, `OggPacketStream`. 완료(2026-11-26): 파일 창·손상·분할·원천 정리와 Ogg·코덱 회귀 70건 통과.
        - [x] P18-08-c2c2. 입력: 파일의 Vorbis·Opus·Ogg FLAC와 잘리거나 손상된 자료. 기대: 기존 복구·탐색과 16비트 및 다채널 float 결과를 유지하고 닫을 때 파일을 닫는다. 구현: 형식별 디코더와 PCM 소스. 완료(2026-11-26): 파일·배열 PCM·탐색·수명 및 참조 자료 회귀 통과.
          - [x] P18-08-c2c2a. 입력: 파일의 Ogg Vorbis 및 Opus, 다채널과 연쇄 스트림. 기대: Ogg 코덱이 파일 패킷을 직접 읽으며 기존 PCM·탐색·연쇄 정책을 유지한다. 구현: `VorbisDecoder`, `VorbisSource`, `OpusDecoder`, `OpusSource`. 완료(2026-11-26): Vorbis 9개, Opus 12개 및 채널 배치가 바뀌는 연쇄의 파일·배열 PCM·탐색·닫힘을 비교했다. JRE 6 회귀 64건 통과.
          - [x] P18-08-c2c2b. 입력: 파일의 네이티브 및 Ogg FLAC, 다른 비트 깊이·채널, CRC 오류. 기대: 헤더와 디코딩에 필요한 범위만 읽고 기존 PCM·탐색·손상 정책을 유지한다. 구현: `FlacDecoder`, `NativeFlacSource`, `OggFlacSource`. 완료(2026-11-26): 참조 15개와 64 KiB를 초과하는 프레임을 비교했다. JRE 6 32 MiB 힙의 파일 시험과 FLAC·Ogg·참조 회귀 44건 통과.
      - [x] P18-08-c2d. 입력: 파일의 WebM/Matroska Vorbis·Opus, lacing 및 손상 사본. 기대: EBML 샘플을 디스크에서 읽고 파생 Ogg도 크기 한도 안에서 파일에 둘 수 있다. 구현: `WebmFile`, `WebmDecoder`, `VorbisInOgg`, `OpusInOgg`. 완료(2026-11-26): 파일/배열 PCM·탐색과 파생 자료 정리를 검증했다.
        - [x] P18-08-c2d1. 입력: 파일의 일반·lacing 블록과 잘린 EBML. 기대: 트랙과 패킷 위치를 원천에서 읽고 인코딩 패킷 본문을 복사하지 않는다. 구현: `WebmFile`과 컨테이너 시험. 완료(2026-11-26): 네 가지 블록 방식의 완전/잘린 배열·파일 위치 비교와 WebM·Opus 회귀 12건 통과.
        - [x] P18-08-c2d2. 입력: Vorbis·Opus WebM, 메모리 문턱을 넘는 파생 Ogg와 중단. 기대: 패킷을 읽어 파생 Ogg를 스풀에 쓰고 닫힘·실패 때 정리한다. 구현: `WebmDecoder`, `VorbisInOgg`, `OpusInOgg`, `OggPageWriter`. 완료(2026-11-26): 실제 WebM 참조 자료와 디스크로 넘어가는 파생 Ogg의 첫·끝 PCM 및 정리를 포함한 JRE 6의 32 MiB 힙 회귀 47건 통과.
    - [x] P18-08-c3. 입력: 긴 오디오를 실제 페이지에서 다운로드·재생·탐색·취소. 기대: 공통 요청 정책으로 임시 파일에 보관하고 내용을 작은 블록으로 디코딩하며 문서 교체·실패·정리 때 파일을 지운다. 구현: `PageResources`, `MediaRequestSource`, `MediaElements`, `MediaPlayer`. 완료(2026-11-26): JRE 6의 작은 힙에서 72 MiB HTTP WAV와 파일 수명, 기존 미디어 회귀 검증 통과.
      - [x] P18-08-c3a. 입력: 배열·파일 재생 자료, 선언 MIME와 시그니처가 다르거나 손상된 소스, 재생기 닫힘. 기대: 레지스트리 호출로 파일에서 디코딩하고 실패·종료 때 파일을 지우며 기존 배열 디코더를 유지한다. 구현: `AudioDecoders`, `MediaData`, `MediaPlayer`. 완료(2026-11-26): JRE 6의 32 MiB 힙에서 72 MiB WAV의 끝을 탐색·출력했다. 실패·종료·배열 전용 재열기를 포함한 재생기 회귀 22건 통과.
      - [x] P18-08-c3b. 입력: 작은·큰·크기 미상 HTTP 오디오 및 classpath/file/blob, 취소·문서 교체. 기대: 공통 요청 계층에서 긴 응답을 스풀로 받고 성공 결과의 소유권을 전달하며 취소나 오래된 콜백의 파일을 지운다. 구현: `PageResources`, `MediaRequestSource`, `MediaElements`. 완료(2026-11-26): JRE 6의 32 MiB 힙 통합 시험 10건, 관련 HTTP·파일·blob·텍스트 트랙 회귀 127건 및 늦은·폐기 콜백 포함 미디어 요소 회귀 24건 통과.
  - [x] P18-08-d. 미디어 요소의 네트워크·준비 상태와 이벤트를 기준 판본과 대조한다. 전송 중 진행 보고와 전체 응답이 도착하기 전 미디어 데이터의 가용성, 실제 장치 관련 동작을 별도로 추적한다. 완료(2026-12-11): 하위 작업의 JRE 6 검증을 마쳤다. 실제 청취는 사용자 요청대로 개발자의 샘플 웹게임 확인에 맡긴다.
    - [x] P18-08-d1. 입력: 여러 진행 통지가 연속하여 도착하는 전송, 오랫동안 데이터가 없는 전송, 로드 중단과 새 로드. 기대: 기준 판본의 진행·정체 보고 간격과 순서를 따르고 세대를 섞지 않는다. 구현: `MediaElements`와 미디어 요소 시험. 완료(2026-11-26): JRE 6에서 350 ms·3초 경계, 중복·이전 전송의 통지, 실제 조각 전송의 완료 전 보고와 취소를 포함해 47건 검증.
    - [x] P18-08-d2. 입력: 기본·빈·잘못된 preload 값, 대소문자와 앞뒤 공백, 스크립트 속성 대입. 기대: HTML5 열거 속성 규칙에 따라 IDL과 로더가 같은 상태를 읽고 원래 콘텐츠 값은 보존한다. 구현: `html.MediaPreload`, `MediaElements` 및 DOM 반영. 완료(2026-12-11): JRE 6 집중 회귀 33건에서 IDL과 지연 요청을 확인했다.
    - [x] P18-08-d3. 입력: 아직 작성 중인 인코딩 응답과 정상 종료·취소·오류. 기대: 전송 중 완성된 바이트를 읽을 수 있고 읽던 작업은 취소나 오류로 풀리며 임시 파일에 소유자가 남지 않는다. 구현: `PageResources`, `MediaRequestSource.StreamingAudioCallback`, `MediaSpool`. 완료(2026-12-11): JRE 6에서 느린 조각 전송의 완료 전 읽기, 응답 잘림, 페이지 취소, 스풀 이동과 정리를 포함한 집중 회귀 22건 통과.
    - [x] P18-08-d4. 입력: 응답 시작부에서 헤더를 읽을 수 있는 오디오 및 뒤쪽 메타데이터·색인이 필요한 오디오. 기대: 가용한 메타데이터와 재생 구간부터 제공하고, 아직 수신하지 않은 데이터를 끝이나 손상된 입력으로 판단하지 않는다. 구현: 코덱의 메타데이터·프레임 탐색과 재생 소스. 완료(2026-12-11): 선언 길이가 있는 WAV·AIFF·AU의 수신 중 디코딩 및 그 밖의 완료 경로를 시험했다. 코덱별 가용 범위와 제약은 기능 표 AUD-10에 기록했다.
      - [x] P18-08-d4-a. 입력: 첫 오디오 청크 다음에 미수신 청크가 있는 WAV·AIFF와 일반 파일. 기대: 필수 청크를 찾으면 후속 청크에 접근하지 않고 메타데이터와 PCM을 읽는다. 구현: `WavDecoder`, `AiffDecoder` 및 `PcmByteSourceTest`. 완료(2026-12-11): 변경 전 실패를 재현하고 JRE 6의 PCM·참조 음원 회귀 47건 통과.
      - [x] P18-08-d4-b. 입력: 선언 길이가 있는 WAV·AIFF·AU 응답, 아직 받지 않은 프레임 위치, 본문 실패. 기대: 최종 길이와 수신 범위를 구분하고 이미 받은 오디오 구간을 디코딩하며 미수신 프레임을 EOF로 처리하지 않는다. 구현: 미디어 스풀의 임의 접근과 `AudioDecoders.openProgressive`. 완료(2026-12-11): JRE 6에서 세 컨테이너의 완료 전·후 PCM, 조각 응답의 첫 PCM, 취소와 잘림을 포함해 50건 통과.
      - [x] P18-08-d4-c. 입력: 길이를 알 수 없거나 전체 색인·끝 정보가 필요한 코덱과 컨테이너. 기대: 검증된 준비 범위까지만 사용하고 전체 자료가 필요한 경우 기존 완료 경로로 연결한다. 구현: 코덱별 입력 경로. 완료(2026-12-11): JRE 6에서 참조 음원 11개가 본문 완료 후 기존 PCM을 유지함을 확인했다. 길이 미상 응답의 경로는 d4-b 시험으로 확인했다.
    - [x] P18-08-d5. 입력: 완료 전 시작하는 재생, 일시 정체·재개, 미수신 위치 탐색, 전송 취소·실패, preload와 autoplay 조합. 기대: 실제 버퍼를 반영한 `readyState`·`buffered`, 규격 순서의 이벤트 및 페이지 이동 시 정리. 구현: `MediaElements`, 미디어 재생기/네트워크 연결과 통합 시험. 완료(2026-12-11): 서버 전송이 끝나기 전 메타데이터·첫 PCM·버퍼 고갈·재개·탐색과 취소를 JRE 6에서 검증했다.
      - [x] P18-08-d5-a. 입력: 헤더만 보낸 느린 응답, 완료·잘림·페이지 취소. 기대: 재생기는 수신 중 메타데이터를 열고, 요소는 `HAVE_METADATA`와 `NETWORK_LOADING`을 보고한다. 뒤이은 네트워크 오류는 코드 2이며 스풀을 정리한다. 구현: `MediaPlayer`, `MediaElements`, `AudioIntegrationTest`. 완료(2026-12-11): JRE 6에서 실제 HTTP 헤더와 중단 사례 등 65건 통과.
      - [x] P18-08-d5-b. 입력: 재생을 요청한 요소와 현재 시간에 필요한 PCM 일부가 수신된 응답. 기대: 실제 수신 범위로 `buffered`를 비롯한 준비 상태를 올리고, 완료 전 데이터를 출력하며, 완료 이벤트를 중복하지 않는다. 구현: 스풀·PCM 소스·재생기와 미디어 요소의 진행 처리. 완료(2026-12-11): JRE 6의 지연 HTTP 첫 PCM, 범위, 이벤트 및 관련 회귀 94건 통과.
      - [x] P18-08-d5-c. 입력: 디코딩 중의 정체·재개, 아직 받지 않은 위치의 탐색, 활성 재생의 취소·실패, preload와 autoplay. 기대: 재생 위치와 준비 상태 차이에 맞춰 `waiting`·`playing`·`seeked`를 보고하며 이전 로드나 멈춘 요청의 이벤트를 게시하지 않는다. 구현: 미디어 재생·탐색 및 버퍼 대기 상태. 완료(2026-12-11): 세 하위 작업의 JRE 6 조각 전송·폴백·수명 시험을 마쳤다.
        - [x] P18-08-d5-c1. 입력: PCM과 출력 장치의 큐를 소진한 재생, 그 뒤 도착하는 새 조각. 기대: 전송은 계속되는 동안 `waiting`과 준비 상태 하락을 보고하고, 다음 블록을 받으면 PCM과 `playing`을 재개한다. 구현: `MediaPlayer`, `PlaybackListener`, `MediaElements`, `AudioIntegrationTest`. 완료(2026-12-11): JRE 6의 조각 응답으로 `playing`→`waiting`→`playing` 순서와 PCM을 확인하고 집중 회귀 72건 통과.
        - [x] P18-08-d5-c2. 입력: 버퍼 범위 밖으로 탐색한 뒤 새 탐색 또는 해당 프레임 수신. 기대: 수신 전에는 `seeked`를 보류하고 새 위치 요청을 처리하며 마지막 위치만 적용한다. 구현: `MediaPlayer`, `MediaElements`와 느린 응답 통합 시험. 완료(2026-12-11): JRE 6에서 수신 전 탐색 대기·요청 교체·최종 위치의 PCM을 포함해 73건 통과. 활성 전송 취소는 c3에서 확인한다.
        - [x] P18-08-d5-c3. 입력: 재생 중 응답 잘림, 페이지 이동, `none`·`metadata`와 autoplay. 기대: 네트워크 오류와 장치 오류를 구분하며 현재 로드만 상태를 보고하고 제한을 따른다. 구현: 미디어 요소와 수명 통합 시험. 완료(2026-12-11): JRE 6에서 PCM 이후 잘림·이동·두 힌트의 자동 재생을 포함해 87건 통과.
- [x] P18-09. video 요소는 원래 위치/크기를 확보하여 미지원 비디오 문구를 표시한다. 비디오 디코더나 외부 재생기를 실행하지 않고, 비디오 관련 DOM 호출에는 명시적인 미지원 결과를 제공한다.
- [x] P18-10. 오디오 출력 장치 부재, 디코더 실패, 손상/과대 파일, 접근 실패, 페이지 이동/clean/dispose 도중 재생, 여러 컴포넌트 재생을 검증한다. 디코딩/상태 검증과 실제 장치 청취를 분리하여 결과를 기록한다. 완료(2026-11-17, 자동 검증): 장치 없음 `MediaPlayerTest`/`JavaSoundDeviceTest`/`AudioIntegrationTest`, 디코더 실패 `MediaFailureKindsTest`, 손상/과대/잘린/거짓 헤더 파일·접근 실패·이동/clean/dispose 도중 재생·여러 컴포넌트 동시 재생 `AudioRobustnessIntegrationTest`/`AudioIntegrationTest`. **소리를 귀로 확인하지 못했고** `docs/progress/media-play.md` "미확인" 표에 분리해 기록했다(P22-10 에서 사람이 확인).
- [x] P18-11. 형식별 입력 자료/기대 픽셀 또는 PCM/상태 변화와 실패 사례를 기록한다. '하나의 이미지와 WAV가 재생됨'으로 전체 미디어 목표를 완료 처리하지 않는다. 비디오 예외를 제외한 대상 표에 미구현이 없으면 P18을 완료 처리한다. 완료(2026-12-11): `docs/progress/media-matrix.md` 13절에 자료·기대 결과·실패 시험을 대조했다. JRE 6u45에서 이미지·표시 236건, 오디오 참조 21건과 32 MiB 힙의 72 MiB HTTP WAV를 재검증했다. 실제 스피커 청취는 사용자의 2026-11-26 결정에 따라 개발자의 샘플 웹게임 확인으로 이월했다.

### P19. 이력 복원, 캐시, 새로고침과 진행률 통합

선행 작업: P04, P05, P15~P18. 산출물: 모든 콘텐츠에 동일하게 적용되는 페이지 수명과 캐시 처리.

- [x] P19-01. 이력 항목에 URL/원문/MIME/기준 주소와 필요한 복원 정보를 보관한다. `about:text` 원문을 URL 문자열만으로 복원하지 않는다. 일반 URL의 이력 이동은 캐시 정책을 따르며 캐시가 없으면 다시 요청하도록 한다.
- [x] P19-02. 뒤/앞 이동, 새 이동, 리디렉션, 프래그먼트, 폼 전송, 오류 페이지에서 이력 위치를 검증한다. 프래그먼트 이동은 원문/문서를 불필요하게 다시 내려받지 않도록 별도 처리한다.
- [x] P19-03. 요청 메서드/URL/오리진/응답의 Vary와 관련 헤더를 고려한 캐시 키를 만든다. 다른 사용자/컴포넌트의 응답이나 다른 요청 본문을 같은 URL 캐시로 공유하지 않는다.
- [x] P19-04. Cache-Control/Expires/ETag/Last-Modified와 no-store/no-cache, 조건부 요청/304 처리를 구현한다. 304를 빈 페이지로 표시하지 않고 기존 본문과 새 메타데이터를 결합한다.
- [x] P19-05. 원문, 이미지/CSS/스크립트/오디오, 디코딩 데이터와 레이아웃 캐시의 범위/용량/제거 정책을 분리한다. 캐시에서 제거했어도 화면이 참조 중인 데이터는 안전하게 유지하고, 화면 교체 후 해제한다.
- [x] P19-06. force 새로고침의 이동 번호에 강제 재요청 정책을 붙여 주 문서와 하위 요청에 전달한다. 일반 새로고침, 캐시 사용, 조건부 요청, force 요청을 시험 서버의 요청 횟수와 헤더로 구분해 확인한다.
- [x] P19-07. POST 등 자동 반복에 영향을 주는 요청의 이력/새로고침 정책을 명시한다. 재전송이 필요한 경우 사용자 결정이 필요한 동작과 GET 재요청을 구분하여 구현한다.
- [x] P19-08. 상태/진행률을 주 문서 가져오기/파싱/리소스/스크립트/배치/완료에 연결한다. Content-Length가 없거나 총량이 불명확하면 -1을 반환한다. 이미지를 하나 실패했다는 이유로 로딩 완료 처리를 영원히 막지 않는다.
- [x] P19-09. 로딩 중 취소/오류/새로고침/연속 이동 시 원문/URL/이력/상태가 같은 요청에 속하는지 확인한다. 지연 응답 뒤에 이전 페이지가 다시 나타나는 사례를 검증한다.
- [x] P19-10. 모든 MIME와 FTP/클래스패스/오류 페이지에 대한 뒤/앞 이동과 새로고침을 검증한다. 이력·캐시·진행률이 실제 요청과 연결되어 일관되게 동작하면 P19를 완료 처리한다.

### P20. HTML5와 DOM의 나머지 API 및 문서 호환성

선행 작업: P10~P19. 산출물: P00의 전체 대상 목록에서 아직 구현되지 않은 웹 기능의 구현과 근거.

- [x] P20-01. HTML 요소별 인터페이스/속성 반영 규칙/메서드/기본 동작을 기능 표에 대조한다. document의 제목/준비 상태, 링크/이미지/폼 컬렉션, HTML 문서 생성·변경 등 공통 API를 빠짐없이 추적한다. 완료(2026-11-17): HTML5 2014 REC 의 모든 요소가 전용 인터페이스를 가지고(`HTMLUnknownElement` 로 남는 것은 REC 가 인터페이스를 정하지 않은 과거·비표준 태그뿐) 반영 속성·상태가 구현됐다. 이번에 `console` 전체, `window.event`, `elementsFromPoint`, `clientTop/offsetParent`, `Node.lookupNamespaceURI`, 폐기된 IDL 반영 속성, `details/summary`, 이미지 맵, `meta refresh`, 인라인 SVG, `object` 대체 내용을 구현·시험했다. 남은 것(`HTMLObjectElement.validity`, `HTMLImageElement.x/y`, SVG DOM 등)과 근거는 `docs/progress/htmlifaces-audit.md`.
- [x] P20-02. iframe, srcdoc와 과거 frame/frameset을 별도 브라우징 문맥으로 구현한다. 부모/자식 Window 관계, target 이동, 기준 주소, 오리진, sandbox, 재귀 프레임 제한과 자원 해제를 처리한다. 하위 프레임 이동을 주 문서 이력과 연결할 규칙을 정한다. 완료(2026-11-17): `docs/progress/frames.md`(설계, 단계 b~g). 시험 `core.frames` 패키지 59건(iframe 렌더링·입력·로딩·진행률, 창 관계와 교차 오리진 `SecurityError`, target 이동·`window.open`·프레임 지역 이력, sandbox 토큰, frameset/frame/noframes 배치, 한도(깊이 8, 프레임 64, 자기 자신 포함 취소), 수명·누수). 병합 뒤 TEXTSEL 포함 전체 회귀 2740 통과/0 실패에서 프레임 수명 시험까지 모두 통과(부하가 큰 실행에서는 `FrameLifecycleTest` 가 간헐적으로 시간 초과).
- [x] P20-03. Range/Selection/TreeWalker/NodeIterator와 DOM의 남은 인터페이스를 구현한다. live 상태와 노드 삭제/이동 시의 보정, 선택 영역의 화면 좌표와 텍스트 추출을 검증한다. 완료(2026-11-17): `render/TextSelections.rects/caretRectAt` 로 `Range.getBoundingClientRect/getClientRects`·`Element.getClientRects` 가 실제 글자·상자 기하를 돌려주고(CSSOM View), `DOMRect/DOMRectReadOnly/DOMRectList/DOMPoint*` 가 `instanceof` 가능하며, `Node.normalize()` 의 live range 보정과 `Range.insertNode` 사전 검사, NodeIterator 제거 보정(`replaceChildren` 시험 보강), `Selection.toString()` 의 렌더링 텍스트를 구현했다. 시험 `RangeRectsTest`, `RangeNormalizeTest`, `RangeGeometryIntegrationTest` 외, 통합 후 전체 2921 통과/0 실패(제품 JAR 검사 1건은 이름 변경으로 수정). 상세·한계는 `docs/progress/edit.md`.
- [x] P20-04. DOMParser/XMLSerializer, HTML 조각과 직렬화 기능을 구현한다. 이는 JavaScript에서 사용하는 기능이며 `getContent()`가 변경된 DOM을 반환하는 동작으로 연결하지 않는다.
- [x] P20-05. Canvas 2D의 상태/변환/경로/색/선/그리기/문자/이미지/픽셀 API를 자체 객체와 Java2D로 구현한다. 이미지의 교차 오리진 상태와 픽셀 조회 제한, 크기 변경 시 상태 초기화, TypedArray와의 연결을 검증한다. 상단 요구사항(2D 캔버스 지원, WebGL/WebGPU 미지원)에 따라 `getContext`는 `2d`를 지원하고, `webgl`/`webgl2`/`experimental-webgl`/`webgpu` 요청에는 null을 반환한다. `navigator.gpu`와 WebGL 인터페이스 객체는 노출하지 않는다.
  - [x] P20-05-a. 본문의 요구 전부: 상태/변환/경로/색/선/그리기/문자/이미지/픽셀 API, 교차 오리진 이미지의 오염과 픽셀 조회 제한, 크기 변경 시 초기화, TypedArray 연결, `getContext('2d')` 지원과 webgl/webgl2/experimental-webgl/webgpu 요청의 null, `navigator.gpu`/WebGL 인터페이스 미노출. 구현: `js/host/canvas/**`, `render/CanvasSource`, `core/PagePresentation`; 완료 조건: `CanvasBasicsTest`/`CanvasPathsTest`/`CanvasPaintTest`/`CanvasPixelsTest`/`CanvasPath2DTest` 45건과 `CanvasIntegrationTest`/`CanvasRepaintTest` JRE 6 통과(2026-11-17). 화면 밖 그리기만 확인했으므로 실제 Swing 창 확인은 P22-10 에 남긴다. 한계는 `docs/progress/canvas.md`.
  - [x] P20-05-b. `OffscreenCanvas`, `ImageBitmap`/`createImageBitmap`, `createConicGradient`, `filter`, 텍스트 확장 속성(`letterSpacing` `wordSpacing` `fontKerning` `fontStretch` `fontVariantCaps` `textRendering`), `DOMMatrix`, 히트 영역, `crossorigin` 이미지 요청의 `Origin` 헤더(P20-08-c 의 소켓 연결로 가능). 입력: 각 API 를 쓰는 페이지; 기대: 규격 결과와 화소; 구현: `js/host/canvas/**`, `core/PageResources`; 완료 조건: 화소/상태 시험 JRE 6 통과. 완료(2026-11-17): `OffscreenCanvas`/`ImageBitmap`/`createImageBitmap`/`transferControlToOffscreen`(`CanvasOffscreenTest`), `createConicGradient`(`CanvasExtrasTest`), `DOMMatrix`/`DOMMatrixReadOnly` 와 캔버스 연결(`DomMatrixTest` 9, `CanvasMatrixTest` 4), 텍스트 확장 속성(`CanvasTextStyleTest`: `letterSpacing`/`wordSpacing`/`fontKerning` 은 효과가 있고 `fontStretch`/`fontVariantCaps`/`textRendering`/`lang` 은 상태만 보관), `ctx.filter`(`CanvasFilterTest` 5), `crossorigin` 이미지의 `Origin`·CORS 검사와 캔버스 오염(`CrossOriginImageIntegrationTest`), `drawFocusIfNeeded`/`isContextLost`/컨텍스트 이벤트 핸들러 속성, 히트 영역은 현행 WHATWG 규격에서 삭제되어 구현하지 않고 근거를 기록(EXC-08). 병합 뒤 전체 회귀로 확인. 한계는 `docs/progress/canvas.md` 와 기능 표 WEB-05f~h(실제 Swing 창 확인은 P22-10).
- [x] P20-06. 드래그/드롭, 요소 편집, 데이터 전달, 포커스/입력과 관련된 남은 HTML API와 DOM 이벤트를 구현한다. 사용자 입력을 필요로 하는 기능은 프로그램 호출만으로 실제 입력 검증을 대체하지 않는다. 완료(2026-11-17, 자동 검증): 편집 엔진을 화면 입력에 연결(캐럿·키·마우스·서식 단축키·되돌리기, 한글 조합 `PageComposition`), `cut`/`paste`(편집 호스트와 폼 컨트롤), HTML 끌어다 놓기(`PageDragDrop`, `DataTransfer` 전체). 시험은 실제 AWT 이벤트를 컴포넌트에 보내는 방식으로 `EditingInputTest` 14, `EditingClipboardTest` 7, `FormClipboardTest` 3, `DragDropIntegrationTest` 12, `DataTransferApiTest` 6, 병합 뒤 전체 3030 통과. **실제 입력 확인(한글 IME, 실제 키보드·마우스 드래그, 시스템 클립보드 서식)은 하지 못했다**: `docs/progress/edit.md` 6절에 미확인으로 기록했고 P11-02/P11-10/P22-10 에서 사람이 확인한다. 사람이 해 볼 수 있는 예제 `examples/run.sh EditingExample`.
- [x] P20-07. history.pushState/replaceState, popstate/hashchange와 상태 직렬화의 규칙을 구현한다. 이동 API의 이력과 두 종류의 상태 변경을 연결하고, 오리진을 변경하는 잘못된 주소를 거부한다.
- [x] P20-08. 대상 표의 비동기 웹 요청 API를 공통 요청 계층에 연결한다. 요청 상태/헤더/응답 형식/취소/오류/교차 오리진 정책을 구현한다. 외부 요청 API가 User-Agent, 쿠키, SSL 확장 지점과 스키마 제한을 우회하지 않게 한다.
  - [x] P20-08-a. XMLHttpRequest/fetch/Request/Response/Headers/AbortController/FormData/Blob/File/FileReader/URL/URLSearchParams/TextEncoder/TextDecoder와 공통 요청 서비스 계층(`core/PageWebRequests`). 입력: 같은 오리진/교차 오리진 GET/POST, 쿠키 자격 증명 모드, 금지 헤더/스킴, 취소와 폐기; 기대: User-Agent·추가 헤더·쿠키·SSL 확장 지점·스키마 제한 적용, 늦은 응답은 스크립트를 실행하지 않음; 구현: `js/host/web/**`, `core/PageWebRequests.java`; 완료 조건: JRE 6 `js.host.web` 36건과 `WebRequestApiTest` 15건 통과(2026-11-16). 조회 판본과 제약은 `docs/progress/webapi.md`.
  - [x] P20-08-c. 교차 오리진 사전 요청(preflight)과 `Origin` 헤더. 입력: 안전하지 않은 메서드/헤더(`Content-Type: application/json` 등)의 교차 오리진 fetch/XHR, `Origin` 이 있어야 `Access-Control-Allow-Origin` 을 내는 서버; 기대: OPTIONS 사전 요청과 `Access-Control-Request-*`/`Origin` 전송, 허용 시 본 요청 실행·거부 시 네트워크 오류; 구현: JRE 6 `HttpURLConnection` 이 제한 헤더를 보낼 수 없으므로 `net` 에 `Socket`/`SSLSocket` 기반 HTTP/1.1 클라이언트가 필요(`configureSsl` 확장 지점과의 관계 포함); 완료 조건: 로컬 HTTP/HTTPS 두 오리진 서버로 허용/거부/자격 증명 사전 요청 검증, 이후 P20-08 상위 항목 체크. 완료(2026-11-17): `net/SocketHttpClient`·`SocketHttpURLConnection`·`SocketHttpsURLConnection`·`HostnameMatcher`, `HttpFetcher` 의 사전 요청과 `OriginPolicy.checkPreflight`; 시험 `SocketHttpClientTest` 19건·`CorsPreflightTest` 9건·`WebRequestApiTest` 15건 JRE 6 통과. 한계: JVM 프록시가 적용되면 JRE 연결을 써서 `Origin` 이 사라지고, 이미지/스타일시트 요청은 `Origin` 을 싣지 않는다(docs/progress/net.md). `PATCH` 도 소켓 연결로 보낸다(`SocketHttpClientTest.testFetcherSendsPatch`).
- [x] P20-09. 대상 규격의 Worker/message 관련 기능은 별도 실행 문맥과 제한된 객체 집합으로 구현한다. 메시지의 구조화 복사/전달, 큐, 오류, 종료를 처리하고 Worker에서 DOM을 직접 변경하지 못하게 한다.
  - [x] P20-09-a. 구조화 복제와 창/채널 메시징: `structuredClone`, `window.postMessage`, `MessageChannel`, `MessagePort`, `MessageEvent`, `ArrayBuffer` 전달, 비동기 전달·큐·`start()`/`onmessage`. 구현: `js/host/structured/**`, `js/host/MessagingApi`; 완료 조건: 구조화 복제 16건·메시징 7건 JRE 6 통과(2026-11-17, `docs/progress/domapi-b.md`).
  - [x] P20-09-b. `Worker`/`SharedWorker` 별도 실행 문맥(DOM 없는 제한된 전역), `BroadcastChannel`, `MessagePort` 의 전달(transfer), `targetOrigin` 필터. 입력: 워커 스크립트와 메시지 왕복·오류·종료; 기대: 별도 realm 의 직렬 실행, DOM 접근 불가, 종료 뒤 콜백 없음; 구현: `js/worker/**`; 완료 조건: 시험 JRE 6 통과 후 P20-09 상위 항목 체크. 완료(2026-11-17): `js/worker/**`, 시험 `js.worker` 45건(Broadcast 3, Error 6, GlobalScope 4, Lifecycle 12, Messaging 6, Port 5, Request 3, Shared 6), master 병합 뒤 전체 2588 통과/0 실패/선택적 Opus 원본 벡터 12건 건너뜀. 한계는 `docs/progress/worker.md`.
- [x] P20-10. HTML 규격과 참조 규격에 포함된 나머지 기능을 표에서 확인한다. WebSocket 등의 기능이 추가 스키마를 요구하면 현재 스키마 제한과의 관계를 명시하고 차단/지원 결과를 기록한다. 규격 대상과 제약의 충돌이 남으면 전체 호환 완료 항목은 미완료로 둔다. 완료(2026-11-17): FEATURE_MATRIX 11절이 HTML5 2014 REC 의 참조 규격을 모두 열거해 구현함/스킴 정책으로 차단·실패(WebSocket: EXC-06 연결 실패)/범위 밖(근거)/미구현으로 분류했고 마이크로데이터를 구현했다. 미구현으로 남은 것은 새 항목 P20-13 에 모았다.
- [x] P20-11. SVG/MathML, 각종 문서 모드, 오래된 HTML 속성, 프레임, 폼/표, 현대 문서를 섞어 검증한다. 미지원 플러그인 콘텐츠는 대체 내용을 표시하고 실제 플러그인 실행을 지원했다고 기록하지 않는다. 완료(2026-11-17): `MixedDocumentsIntegrationTest` 6건(SVG+MathML+표+폼+iframe+object+video 혼합 HTML5 페이지, 호환 모드 구식 페이지, XHTML+SVG, DOCTYPE 8종 `compatMode`, frameset, 플러그인 대체 내용)과 `DetailsMapRefreshIntegrationTest` 3건. 시험이 드러낸 결함(닫힌 `details`, 이미지 맵 클릭, `meta refresh`, 인라인 SVG, `object` 대체 내용)은 고쳤다.
- [x] P20-12. JavaScript 언어/DOM/DOM 이벤트/HTML 표시/CSS 표시/미디어의 각 축별로 미구현·부분 구현·검증 완료를 대조한다. 명시적 예외(비디오, 3D 가속/WebGL/WebGPU)는 미구현과 구분하여 예외 근거와 함께 적는다. 이 단계의 대상 규격에서 남은 항목을 모두 처리한 뒤 P20을 완료 처리한다. 대조 완료(2026-11-17): FEATURE_MATRIX 13절에 축별 개수표(검증 완료/부분/미구현/예외: ES 33/3/0/0, DOM 23/16/1/0, DOM 이벤트 5/7/1/0, HTML 표시 23/18/0/1, CSS 표시 14/29/2/0, 미디어 18/3/0/1, API·프로토콜 47/2/0/1)와 남은 행 ID 목록, 명시적 예외 EXC-01..07 을 근거와 함께 적었다. 이 항목은 대조 자체이며 P20 단계 전체는 미구현·부분 구현이 남아 있어 완료로 표시하지 않는다(P20-05-b, P20-13 등 개별 항목에서 처리).
- [x] P20-13. 기능 표 11~13절이 미구현으로 남긴 웹 플랫폼 기능을 구현한다. 입력: `EventSource`(서버 전송 이벤트: 스트리밍 응답 읽기, 재연결, `Last-Event-ID`), `PointerEvent`(마우스형 포인터의 `pointerdown/move/up/enter/leave/over/out/cancel`, `setPointerCapture`), 페이지 수명 이벤트(`pageshow/pagehide/beforeunload/unload/visibilitychange`, 창 `focus/blur/online/offline`), `IntersectionObserver`/`ResizeObserver`, XPath(`document.evaluate`), 텍스트 트랙/WebVTT(`track`, `TextTrack`, `TextTrackCue`), `performance.mark/measure/timing`, 인터페이스 객체 이름(`Navigator/Location/History/Screen/Performance`, `DOMStringMap`, `MutationRecord`), 키보드 `code`/`isComposing`; 기대: 각 규격의 상태·이벤트 순서와 스킴 정책(요청 계층)·수명 정리; 구현: `js/host/**`, `core/**`, `dom/**`; 완료 조건: 기능별 JRE 6 시험 통과와 기능 표 갱신. Custom Elements/Shadow DOM 은 HTML5 2014 REC 이후 규격이므로 이 항목의 대상이 아니다(확장 목록 EXT 로 기록). 완료(2026-11-18): `EventSource`(`EventSourceTest` 14, `EventSourceIntegrationTest` 7), `PointerEvent`(`PointerApiTest` 5, `PointerEventIntegrationTest` 5; 끌기 시작 때 대기 중인 포인터 캡처 결함을 고침), 페이지 수명 이벤트(`PageLifecycleTest` 9, `PageLifecycleIntegrationTest` 9; 수명 결함 3건 수정), `IntersectionObserver`/`ResizeObserver`(`RenderObserversTest` 18, `RenderObserversIntegrationTest` 3), `performance`(`PagePerformanceTest` 6, `PerformanceIntegrationTest` 1), 인터페이스 객체 이름(`InterfaceNamesTest` 3), 키보드 `code`/`isComposing`(`KeyboardCodeTest` 2), XPath(`XPathApiTest` 13), 텍스트 트랙/WebVTT(`VttParserTest` 7, `VttCueTextTest` 6, `TextTrackTest` 16, `TextTrackIntegrationTest` 2) 를 구현·검증했다. 병합 뒤 통합 전체 3439 통과/0 실패/12 건너뜀. 한계(자막을 그리지 않음, 비디오 트랙은 구조만, 실제 한글 IME 미확인 등)는 기능 표 VID-02/HEI-08/EVT-04 와 `docs/progress/webapi2.md`.

### P21. clean, dispose, GC와 자원 정리

선행 작업: P16, P18, P19. P20에서 구현한 기능의 자원도 함께 검토한다. 산출물: 페이지 교체/정리/폐기 시 누수가 없는 수명 관리. P20 기능이 이후 추가되면 해당 자원의 정리 검증을 다시 수행한다.

- [x] P21-01. 페이지가 소유하는 요청/스트림/DOM/JsRealm/리스너/작업 큐/타이머/미디어/프레임/캐시 참조와 컴포넌트가 소유하는 다운로드 작업/팝업의 목록을 작성한다. 페이지 교체, clean, dispose, 취소에서 각 항목을 정리하는 담당 클래스를 표로 정한다.
- [x] P21-02. clean은 모든 진행 중 작업의 요청 번호를 무효화한 뒤 빈 페이지/이력을 확정하고 대상 캐시/Storage를 지운다. cleanup 도중 완료된 비동기 작업이 이전 화면/원문/저장소를 복원하지 못하게 한다.
- [x] P21-03. dispose는 clean 처리를 수행하고 모든 사용자 이벤트 등록, 자체 DOM 이벤트, 타이머/작업/오디오/하위 프레임, 진행 중 다운로드와 다운로드 팝업을 해제한다. Hyperlink뿐 아니라 Mouse/Key/Focus/PropertyChange 등 이 객체의 사용자 등록 리스너도 P01의 대상 표에 따라 제거한다. 완료(2026-11-17): 사용자 AWT/PropertyChange/Hyperlink 리스너 제거 `SwingWebPanelTest.testDisposeRemovesAttachedListeners`, 타이머 `PageRuntimeIntegrationTest.testNavigationAndDisposeCancelRunningTimer`, 오디오 `AudioIntegrationTest.testNavigationCleanAndDisposeCloseTheOutput`, 진행 중 다운로드와 팝업 `DownloadIntegrationTest.testDisposeCancelsARunningDownload`(새로 추가), 하위 프레임 `FrameLifecycleTest`(dispose 도중 로딩, 프레임 스크립트 정지, 수거), worker `WorkerLifecycleTest.testDisposeTerminatesAllWorkers`, 반복 호출 `LifecycleTest.testDisposeIsIdempotentAndLeavesEmptyState`.
- [x] P21-04. clean/dispose를 반복하거나 로딩/이벤트 처리/스크립트 실행/오디오 재생 도중 호출해도 예외 누수/교착/이중 해제가 발생하지 않게 한다. 폐기 완료 뒤 도착한 콜백은 상태를 바꾸지 못하게 한다.
- [x] P21-05. static 저장소, executor, AWT/Swing 타이머, 백그라운드 스레드가 컴포넌트를 영구히 붙잡지 않는지 검사한다. 필요한 비동기 연결은 WeakReference와 수명 토큰으로 끊고, 프로세스 공용 localStorage가 BrowserSession을 참조하지 않게 한다.
- [x] P21-06. finalizer의 호출 시점이나 명시적 dispose만으로 sessionStorage의 GC 요구를 처리하지 않는다. 컴포넌트와 그 세션이 외부 루트 없이 수거 가능한 구조를 만들고, 남은 작업도 유한하게 종료되도록 한다.
- [x] P21-07. 반복 생성/이동/clean/dispose에서 열린 소켓/스레드/오디오 라인 수와 메모리 참조를 확인한다. WeakReference/ReferenceQueue 확인은 GC의 비결정성을 감안하여 근거를 기록하고, 정확한 특정 시간에 GC가 실행된다고 보장하지 않는다.
- [x] P21-08. 정리 후 캐시/Storage/원문/이력/이벤트와 유지 대상 설정의 상태를 P01 계약에 대조한다. 자원 정리 검증과 모든 호출 경로의 처리가 끝나면 P21을 완료 처리한다.

### P22. 최종 통합 검증, 사용 문서와 배포 준비

선행 작업: P00~P21. 산출물: 기능별 검증 근거, 사용 예제, 빌드 가능한 독립 JAR, 완료/미완료 인계.

- [x] P22-01. 공개 API 대응표에서 `setUserAgent/getUserAgent`, `setPage/getPage`, `setJavascriptEnabled`, `getContent/setContent`의 초기값/정상/오류/호출 시점/JavaScript 변경 영향 사례를 확인한다.
- [x] P22-02. `back/back(int)/forward/forward(int)/getHistories`, `refresh/refresh(boolean)`의 경계/복원/분기 이력/리디렉션/force와 캐시 사례를 확인한다.
- [x] P22-03. `getStatusText/getProgress`, `addHyperlinkListener/removeHyperlinkListener/removeHyperlinkEvents`, `clean/dispose`의 상태 전환/통지/취소/반복 호출 사례를 확인한다.
- [x] P22-04. `addHeaders/getHeaders/getCookies`, `getLocalStorage/getSessionStorage`의 복사본/대소문자/헤더 덮어쓰기/User-Agent 제외/쿠키 범위/저장소 공유·분리/손상 복구 사례를 확인한다. 상단 메서드에 검증 근거가 누락된 것이 없는지 대조한다.
- [x] P22-05. 로컬 시험 페이지 하나에 외부 CSS/스크립트/이미지/오디오, const/화살표 함수/Promise, DOM 이벤트/변경, Storage, 링크와 폼을 넣는다. 실제 요청/쿠키/원문 반환/화면 갱신/스크롤/뒤·앞 이동/새로고침/폐기를 끝까지 확인한다.
- [x] P22-06. HTTP/HTTPS/FTP/클래스패스/특수 주소와 네 MIME, 404/500, 리소스 실패/alt, 비디오 미지원 화면, WebGL/WebGPU를 요청하는 페이지, 다운로드 팝업(첨부 응답, 표시할 수 없는 MIME, `<a download>`)의 통합 사례를 실행한다. SSL 메서드의 하위 클래스 재정의도 함께 확인한다.
- [x] P22-07. JRE 6(기본 `C:\Program Files\Java\jdk1.6.0_45` 또는 지정한 JDK 6)에서 실제 실행하여 연결/파싱/렌더링/JavaScript/오디오/저장소를 확인한다. JRE 6의 TLS 지원 범위 때문에 실제 HTTPS 사이트가 실패할 수 있으므로 그 결과와 HTTP 재시도 동작을 따로 기록한다. 더 새 JRE와 최소 대상 JRE의 차이를 기록한다. class 파일 버전 50 확인과 컴파일 통과만으로 JRE 6 실행 검증을 대체하지 않는다. 완료(2026-11-26): `docs/progress/p22.md` 1·3·9절에 JRE 6 실측, 새 JRE와 비교, Maven 산출물 검증과 오디오 장치 제약을 기록했다. 실제 스피커 청취는 사용자 후속 검증으로 이월했다.
- [x] P22-08. `com.sun`/`sun`/Rhino/외부 엔진·JAR, 네이티브 코드(C/C++ 소스, JNI/JNA, 네이티브 라이브러리)와 외부 프로그램 실행 의존성, Java 6 이후 API/문법, 빠진 영어·한국어 Javadoc, 중요한 분기/반복문의 한국어 주석과 파일 인코딩을 검사한다. `tools/`의 각 도구도 같은 기준으로 검사하고, `AGENTS.md`/`README.md`가 있으며 현재 동작과 맞는지 확인한다.
- [x] P22-09. 크거나 깨진 HTML/CSS/JavaScript/미디어, 순환 DOM/리디렉션/모듈/프레임, 무한 스크립트, 지연 응답과 연속 이동을 확인한다. 각 제한 초과가 명시적인 오류/취소로 끝나고 UI가 반응하는지 검증한다. 완료(2026-11-17), 근거는 모두 JDK 6u45 통합 시험이다: 매우 깊은 중첩·엄청난 요소/규칙 수·리디렉션 순환과 끝없는 사슬·끝없는/욕심 많은 스크립트·메모리 한도를 넘는 응답·느린 응답 뒤의 다음 이동 `RobustnessIntegrationTest`(위 5건; 각 사례마다 EDT 왕복 감시), 깨지거나 빈 파일·종류가 틀린 파일·10만 x 10만 화소를 약속하는 PNG 머리·잘린 PNG·잡음 오디오 `RobustnessIntegrationTest.testBrokenAndOversizedMedia`(새로 추가: 이미지 5개와 오디오 1개가 error 이벤트로 끝나고 올바른 이미지는 load), 디코더 손상 입력(`WebpRobustnessTest`, AVIF 손상 24,000건, `OpusRobustnessTest` 등), 순환 모듈 `ModuleScriptTest.testDuplicateModulesAndCycles`·`ModuleTest.testCyclicDependencies`, 순환 DOM 삽입 거부 `TreeMutationTest.testHierarchyAndNotFoundErrors`, 순환/깊은/많은 프레임 `FrameRenderingTest.testPageThatEmbedsItselfStopsAtTheFirstFrame/testNestingStopsAtTheDepthLimit/testPageHasAtMostSixtyFourFrames`, 지연 응답과 연속 이동 `PendingNavigationIntegrationTest.testRefreshAndQuickNavigationsWinOverALoad/testLateResponseNeverBringsTheOldPageBack`, worker 무한 반복 `WorkerLifecycleTest.testEndlessLoopIsAbortedByTheTaskLimitAndTheWorkerLivesOn`.
- [x] P22-10. 렌더링/입력/오디오의 자동 검증 결과와 실제 Swing/OS/오디오 장치에서 확인한 결과를 구분하여 기록한다. 한 계층의 성공을 다른 계층의 실제 동작 근거로 사용하지 않는다. 완료(2026-11-26): `docs/progress/p22.md` 1·3·9절에 시험 출력, 실제 Swing/OS 확인, 이전 오디오 피크 미터 실측, 현 세션의 장치 시험 건너뜀 및 사용자가 이월한 스피커 청취를 구분해 기록했다.
- [x] P22-11. README와 사용 예제에 최소 Java 버전, 빌드/실행 명령, JPanel/JScrollPane 사용, 공개 메서드, 비동기 이동, 상태 관찰, SSL 재정의, 다운로드 팝업과 그 대체 방법, 저장소/clean 영향, dispose와 원문 반환 동작, 비디오/3D 가속/WebGL/WebGPU 미지원을 작성한다. 영어 문서를 추가하면 한국어 문서의 동작 설명과 함께 갱신한다.
- [x] P22-12. 사용자 예제의 모든 메서드/이벤트/타이머도 영어·한국어 Javadoc과 필요한 한국어 설명을 작성한다. 예제가 폐기 동작까지 보여주도록 하고, 예제 실행 때문에 외부 엔진을 필요로 하지 않게 한다.
- [x] P22-13. 제품 JAR에 실행에 필요한 자체 클래스/리소스만 포함하고 테스트와 `tools/`의 도구는 넣지 않는다. 별도 외부 라이브러리가 없어도 최소 예제가 빌드되고 실행되는지 확인한다. JAR의 클래스패스 HTML과 상대 리소스도 확인한다.
- [x] P22-14. FEATURE_MATRIX에 실제 검증된 판본/환경/사례와 남은 호환성 차이를 적는다. 미구현이나 설명 없는 건너뜀, 상단 제약과 충돌하는 기능이 남으면 전체 목표는 완료로 표시하지 않는다. 기록 완료(2026-11-17): 기능 표의 계획용 번호(`T-...`/`C-...`)를 실제 시험 클래스 이름으로 바꾸고 인용한 시험 430개가 존재하고 통과하는지, 인용한 제품 클래스가 `src` 에 있는지 대조했으며 낡은 `미구현` 행 74개를 현실에 맞췄다. 14절에 환경·시험 수·남은 호환성 차이를 적었다. 기능 표는 구현이 진행될 때마다 계속 갱신한다.
- [x] P22-15. PROGRESS에 최종 변경 파일/검증 명령/결과/미해결 작업 번호/필요 환경을 인계한다. 변경 내용을 검토한 뒤 공통 작업 규칙의 형식으로 commit하고 push는 사용자에게 맡긴다. 완료(2026-11-26): 사용자 요청에 따른 일시 중지 시점의 빌드·시험·남은 범위와 환경을 `docs/PROGRESS.md`, `docs/progress/p22.md` 5절에 기록했다.
- [x] P22-16. 현재 배포 범위의 요구사항을 구현 파일과 성공한 검증 사례에 연결하고, 비디오 대체 표시, 3D 가속/WebGL/WebGPU 예외와 런타임 제약을 대조한다. 모든 선행 단계와 P23~P33 목표 및 이 검증을 충족하면 P22를 완료 처리한다. 가장 마지막 단계에 배정한 선택형 AV1·VP9 재생은 P34에서 구현·검증하며, 그 단계까지 마쳐야 전체 개발 완료를 표시한다. 현재 배포 검증 완료(2026-12-11): 고정 커밋 `ef18a48`에서 JRE 6u45 회귀 5,073건, 예제 5종과 데스크톱 실행 JAR 기동을 확인했다. 실제 오디오 라인 2건의 건너뜀과 HTML/CSS/DOM·미디어의 호환성 차이는 `docs/progress/p22.md` 99절과 기능 표 14절에 기록했다. 전체 개발과 표준 전체 적합성은 미완료다.
  - [x] P22-16-a. 입력: 상단 요구사항, 기능 표와 Maven 산출물의 시험. 기대: 코드·시험에서 확인된 동작과 실제 호환성 공백을 문서에 반영. 파일: `docs/FEATURE_MATRIX.md`, `docs/progress/p22.md`. 완료(2026-11-26): 문서 이탈 이벤트·meta refresh 등 낡은 판정을 정정했고 `p22.md` 4절에 P22 완료를 가로막는 항목을 기록했다.
  - [x] P22-16-b. DOM-05의 `innerText`를 검증한다. WHATWG HTML §3.2.7을 기준으로 다음 두 동작을 작업 단위로 확인한다. 완료(2026-11-26): `innerText`의 표준 줄바꿈 저장과 주요 렌더링 텍스트 조회를 검증했다. 남은 특수 서식은 기능 표 DOM-05에 기록했다.
    - [x] P22-16-b1. 입력: `null`, 문자열 안의 CRLF/CR/LF 및 마크업 모양의 문자열. 기대: 레거시 DOMString 변환, HTML 네임스페이스의 `br`과 안전한 텍스트로 기존 자식을 한 번에 교체. 구현: `js.host.ElementExtras`. 완료(2026-11-26): 새 노드·순서·문자열·단일 MutationObserver 기록 및 인접 회귀 34건이 JRE 6에서 통과했다.
    - [x] P22-16-b2. 입력: 표시·비표시 자손, 분리한 요소, 단락·블록·`br`·표 및 CSS 텍스트 처리. 기대: 레이아웃을 반영하고 렌더링하지 않는 요소 자체를 조회할 때는 `textContent` 사용. 구현: `js.host.ElementExtras`, `core.PagePresentation`, `render.RenderedText`. 완료(2026-11-26): 새 SwingWebPanel 사례와 선택·편집·기하 회귀 64건이 JRE 6에서 통과했다. 시스템 클립보드 사례 1건은 헤드리스 실행에서 건너뛰었다.
    - [x] P22-16-b3. 입력: 표시되는 select 옵션의 `white-space`와 `text-transform`. 기대: 옵션 가상 상자의 공백·줄바꿈·문자 변환을 `innerText`가 반영하고 `option.text`의 기존 공백 접힘을 유지한다. 구현: `RenderedText`, `HtmlOptionElement`, 인라인 배치의 공통 문자 변환. 완료(2026-12-11): 기존 JAR에서 회귀 실패를 확인하고 수정 뒤 JRE 6의 배치·DOM 통합 37건 통과.
    - [x] P22-16-b4. 입력: `text-overflow:ellipsis`가 그리는 줄에서 중간에 잘린 텍스트와 통째로 가려진 인라인 요소. 기대: `innerText`는 줄임표 없이 가려진 부분과 그 CSS 문자 변환까지 읽으며 기존 화면 그리기를 유지한다. 구현: `layout.TextOverflow`, `LayoutResult`, `render.RenderedText`. 완료(2026-12-11): 기존 JAR의 잘림을 재현했고 JRE 6의 DOM·인라인·줄임표·그리기 회귀 64건 통과.
  - [x] P22-16-c. 입력: 문서가 로드된 뒤 예약한 0초 meta refresh와 동시에 완료되는 async/defer/차단 스크립트 요청. 기대: JRE 6의 Swing 타이머가 이동을 누락하지 않고 스크립트 검증은 `load`가 전달된 상태를 읽는다. 구현: `core.HtmlPageDocument`, `MetaRefreshIntegrationTest`, `ParallelScriptLoadingTest`. 완료 조건: 집중 통합 회귀와 전체 Maven 재검증. 완료(2026-11-26): 집중 회귀 18건과 고정 커밋 `4b87469`의 Maven 전체 검증이 통과했다. 장치 시험 2건의 건너뜀은 `docs/progress/p22.md` 9절에 기록했다.
    - [x] P22-16-c1. 입력: 무작위 크기와 취소 시점의 디코딩 요청 150건 및 별도의 대기 한도 초과 요청. 기대: 의도한 취소만 콜백을 막으며, 용량을 시험하는 사례에서만 요청이 거부된다. 구현: `AudioDecodeServiceTest`. 완료 조건: 실제 JRE 6에서 반복 취소 회귀와 한도 시험 통과, 시험 실패 시에도 작업자 종료.
    - [x] P22-16-c2. 입력: 하위 프레임 타이머의 첫 HTTP 요청과 부모의 프레임 제거. 기대: 시험이 첫 요청의 완료를 확인한 뒤 제거하고, 이후 프레임 요청만 멈춘다. 구현: `FrameLifecycleTest`. 완료(2026-11-26): JRE 6에서 제거 시험 5회와 프레임 수명 스위트 6건이 통과했다.
    - [x] P22-16-c3. 입력: JRE 6 첫 브라우저 이동을 실제 Maven 패키지로 실행하고 호스트 바이트코드 경계 검사를 수행한다. 기대: 제품 JAR의 클래스로 동작하며 첫 이동과 캐시 정리 검증이 끝나고, 호스트의 금지 참조 검사도 같은 JAR을 검사한다. 구현: Maven 실행 클래스패스와 `HostIndependenceTest`. 완료(2026-11-26): JRE 6 새 프로세스 4회, Maven 캐시 회귀 6건, 제품 JAR의 호스트 경계 검사 통과.
    - [x] P22-16-c4. 입력: 배포 JAR의 즉시 응답 `font-display:optional` 웹 글꼴, 기본 출력 장치 사용 및 무음 대체 경로에서의 Web Audio 첫 재생·페이지 이동. 기대: JRE 6에서 글꼴이 기준 판본의 표시 규칙에 따라 선택되고, 오디오 재생 시각이 진행하며 이전 페이지의 컨텍스트가 이동 시 정리된다. 구현·검증 위치: `FontDisplayIntegrationTest`, `WebAudioComponentTest`, `WebAudioOutputComponentTest`, `OutputRenderDriverTest`와 해당 글꼴·오디오 경로. 완료(2026-12-11): 같은 JRE 6u45 배포 JAR의 단독 4건과 Maven 전체 검증에서 모두 통과했다. 이번 실행에서 이전 실패는 재현되지 않았다. 환경과 장치 시험 건너뜀은 `docs/progress/p22.md` 15절에 있다.
    - [x] P22-16-c5. 입력: 잘린 문서 응답과 세 조각으로 받는 오디오. 기대: 오류 URL·상태·진행률이 차례로 확정되고, 가짜 장치에 도착한 PCM을 재생한 뒤 대기와 재개를 관찰한다. 구현: `PendingNavigationIntegrationTest`, `AudioIntegrationTest`. 완료: 같은 JRE 6u45 배포 JAR에서 두 사례를 8회씩 실행하고 두 스위트 19건을 확인했다.
    - [x] P22-16-c6. 입력: Swing 페이지 확정 직전에 스크립트가 저장소에 쓴 혼합 문서 시험 신호. 기대: 실제 페이지의 픽셀을 기다린 후 원문을 검증한다. 구현: `MixedDocumentsIntegrationTest`. 완료: JRE 6u45 집중 회귀 151건과 XHTML·SVG 사례 8회가 통과했다.
    - [x] P22-16-c7. 입력: JRE 6u45의 SVG 텍스트 배치와 반복 디코딩. 기대: 글꼴 관리자의 위험한 배치 호출을 우회하고 기본 글자·양방향 순서·그림 스타일을 유지한다. 구현: `SvgText`. 완료: JRE 6u45와 8u202에서 각각 SVG 관련 50건, JRE 6u45 글자 시험 12회씩 통과했다. JRE 6의 문맥 조판 제약은 기능 표에 기록했다.
    - [x] P22-16-c8. 입력: 다른 오디오 디코딩 서비스의 유휴 스레드가 종료되는 중에 새 서비스를 시험하는 경우. 기대: 시험 대상 서비스의 시작·종료를 독립적으로 검증한다. 구현: `AudioDecodeService` 및 `AudioDecodeServiceTest`. 완료: JRE 6u45에서 디코딩 서비스 시험 19건이 최초 실행과 별도 프로세스 8회에서 통과했다.
    - [x] P22-16-c9. 입력: 첫 화면 게시보다 늦게 HTTP 서버에 도착하는 웹 글꼴 요청. 기대: 서버가 글꼴 요청을 받은 신호와 페이지 표시를 모두 확인한 뒤 글꼴 차단 시간을 검증한다. 구현: `FontBlockIntegrationTest`. 완료: JRE 6u45에서 차단·교체·폐기 시험 3건이 별도 프로세스 5회에서 통과했다.
    - [x] P22-16-c10. 입력: 다수 Web Audio 페이지의 폐기 및 렌더링 작업 게시를 검증하는 시험. 기대: 시험이 생성한 그룹에서만 잔여 스레드를 세고 결과 게시 신호를 확인한 뒤 프라미스를 검증한다. 구현: `WebAudioLifecycleTest`. 완료: JRE 6u45에서 수명 시험 8건이 독립 프로세스 5회에서 통과했다.
    - [x] P22-16-c11. 입력: 5만 형제 요소에 MathML UA의 제한된 `:nth-child()`가 후보로 적용되는 페이지. 기대: 일치할 수 있는 최대 위치까지만 형제를 세고 선택 결과를 유지한다. 구현: `SelectorMatcher`. 완료: JRE 6u45에서 대형 페이지의 기존 60초 제한과 선택자·견고성 시험 25건을 통과했다.
  - [x] P22-16-d. 입력: 페이지 확정 직후 다른 스레드가 `clean` 또는 `dispose`로 교체하는 경우. 기대: 이미 교체된 스냅샷의 타이머와 하위 문서를 시작하지 않고 문서 스레드가 예외 없이 진행. 구현: `core.DocumentScheduler`, `PageRuntime`, `HtmlPageDocument`. 완료(2026-11-26): 확정 스냅샷 교체 회귀와 페이지 수명·프레임·메시지 54건이 JRE 6에서 통과했다.
  - [x] P22-16-e. CSS-20·CSS-39 다단 분할을 기준 판본과 대조한다. 첫 하위 작업에서 열을 강제하는 값과 쪽 전용 값을 구분하고, 남은 분할 제약은 기능 표에서 추적한다. 완료(2026-12-11): 두 기준 판본의 분할 규칙을 다시 확인하고 새 배포 JAR의 JRE 6 회귀 35건을 확인했다. 지원 범위와 남은 제약은 CSS-20·CSS-39 및 `docs/progress/p22.md` 13절에 있다.
    - [x] P22-16-e1. 입력: 화면의 고정 높이 다단 상자, `break-before/after`의 쪽·영역·열 키워드, `page-break-*`·`-webkit-column-break-*`의 `always` 및 `var()` 선언. 기대: 화면에서 열 분할을 요구하는 값만 새 열을 만들며 별칭 값을 해당 분할 종류로 해석한다. 구현: `css.props.PropertyRegistry`, `css.cssom.CssStyleDeclaration`, `layout.MulticolLayouter`, `FragmentationBreakTest`. 완료(2026-11-26): JRE 6의 기존 다단 배치·조각·CSS 값 및 CSSOM 직렬화 회귀 포함 68건 통과. 구현 범위와 남은 제약은 CSS-20·CSS-39에 기록했다.
    - [x] P22-16-e2. 입력: 첫째·마지막 정상 흐름 블록에 지정한 `break-before/after`, 부모의 회피·쪽 값, 여러 겹의 보통 블록 및 별도 다단 컨테이너. 기대: 같은 흐름의 값들이 합쳐지고 열 강제 값이 회피보다 우선하며 별도 다단 컨테이너의 안쪽 열 나눔은 바깥으로 전파되지 않는다. 구현: `layout.MulticolLayouter`, `FragmentationBreakTest`. 완료(2026-11-26): JRE 6에서 앞·뒤 전파와 독립 분할 문맥 및 기존 다단 조각·렌더링 회귀 포함 70건 통과.

  - [x] P22-16-f. HTML-06의 루비 주석 배치를 HTML5 2014의 텍스트 수준 의미·렌더링과 CSS Ruby Layout Level 1에 대조한다. 완료: 기본 스타일, 기반 글자와 주석의 대응, 줄 배치와 그리기를 JRE 6u45에서 검증했다. 세부 CSS·호환성 차이는 HTML-06에 남겼다.
    - [x] P22-16-f1. 입력: `ruby`, `rb`, `rt`, `rbc`, `rtc`, `rp`, 작성자 스타일. 기대: HTML5의 계산된 기본 역할, 주석 크기와 강조점, `rp` 숨김 및 작성자 재정의. 구현: `UaStyleSheet`, `LegacyUaStylesTest`. 완료(2026-12-11): JRE 6에서 이전 코드의 역할 차이를 재현하고 UA·인라인·그리기 38건 통과.
    - [x] P22-16-f2. 입력: 암시적 기반 텍스트 다음의 `rt`, 명시적 `rb`, 반복 주석, `rtc`, `rp`, 빈 기반이나 주석. 기대: 기반과 주석을 올바른 세그먼트·수준에 대응시키며 원래 DOM과 텍스트를 보존한다. 구현: CSS 역할과 인라인 상자 생성. 완료(2026-12-11): HTML5의 mono·group·명시적 대응, 다중 수준, 걸친 주석, 빈 기반·주석을 실제 JRE 6u45 배치에서 검증했다.
    - [x] P22-16-f3. 입력: 줄 너비 경계와 서로 다른 글꼴의 가로·세로 루비. 기대: 주석을 정해진 쪽에 배치하고 줄 분리와 주변 텍스트의 기준선을 유지한다. 구현: 인라인 배치·그리기와 루비 관련 CSS. 완료: JRE 6u45의 기하·픽셀·가로 및 세로 줄바꿈 검증을 기능 표에 연결했다.
      - [x] P22-16-f3-a. 입력: 가로·세로 쓰기와 `ruby-position: over`, `under`, `alternate`, 다중 `rtc`. 기대: 기반 기준선에 맞추고 주석 수준별로 지정된 쪽을 선택한다. 구현: 속성 표, `BoxBuilder`, `RubyLayout`, `PaintWalker`. 완료(2026-12-11): 지정 위치, 기본·조합 `alternate`, 가로 기준선과 세로 두 모드의 방향, 배경 및 글리프를 JRE 6에서 검증했다.
      - [x] P22-16-f3-b. 입력: 여러 기반·주석 열, 열과 세그먼트 사이의 공백, 폭이 좁은 줄, `white-space`·`word-break`. 기대: 허용된 경계에서만 줄을 나누고 내부 공백을 CSS Ruby §2.2·§2.3·§2.5·§3.4에 맞게 표시한다. 구현: `RubyPairing`, `InlineLayouter`, `RubyLayout`. 완료: JRE 6u45에서 공백, 열 분리, 걸친 주석의 경계, 주석의 강제 줄바꿈 억제를 검증했다.
        - [x] P22-16-f3-b1. 입력: 기반과 주석의 `br`, `pre`·`pre-wrap` 주석 안의 줄 끝 및 자손. 기대: 주석 안의 강제 줄바꿈은 접히고 기반의 `br`과 원문 위치는 유지한다. 구현: `BoxBuilder`, `InlineLayouter`. 완료(2026-12-11): 원문 개행·연속 개행·`br`와 중첩 상자를 JRE 6에서 검증했다.
        - [x] P22-16-f3-b2. 입력: 한자·한글·라틴어의 여러 기반 열과 `word-break`, 열과 세그먼트 사이의 공백, 걸친 주석, 작은 줄 너비. 기대: 기반 텍스트의 기회에서만 줄바꿈하며 공백은 대응과 줄 끝에서 규격대로 처리한다. 구현: `RubyPairing`, `InlineLayouter`, `RubyLayout`. 완료: JRE 6u45에서 공백 유무, 한·중·일 글자 경계, `keep-all`, 걸친 주석과 가로·세로 줄바꿈을 검증했다.
          - [x] P22-16-f3-b2-a. 입력: 공백 없이 이어지는 한·중·일 및 라틴어 기반, `keep-all`, `break-all`, `nowrap`, 걸친 주석. 기대: 일반 인라인 텍스트와 같은 기회에서 기반과 주석을 함께 옮긴다. 구현: `InlineLayouter`, `RubyLayout`. 완료(2026-12-11): 가로·세로에서 열의 줄과 대응을 JRE 6으로 검증했다.
          - [x] P22-16-f3-b2-b. 입력: 기반·주석 열 사이의 공백, 수준 사이 들여쓰기, 세그먼트 사이 공백, 좁은 줄. 기대: 공백 때문에 대응 순서가 밀리지 않고 줄 경계의 접히는 공백을 제거한다. 구현: `RubyPairing`, `BoxBuilder`, `RubyLayout`, `InlineLayouter`. 완료(2026-12-11): JRE 6에서 명시적 열, 암시적 기반의 앞 공백, 세그먼트 줄 끝, 가로·세로의 공백 폭과 줄바꿈을 검증했다.
          - [x] P22-16-f3-b2-c. 입력: 기반 수준의 `word-break`·`white-space` 재정의, 기반 텍스트 뒤의 공백, 같은 공백 열에서 서로 다른 보존 정책. 기대: 기반 수준에서 허용한 경계를 따르고 각 수준의 공백을 줄 경계에서 각각 접거나 보존한다. 구현: `RubyPairing`, `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 c1~c3의 계산 스타일, 줄과 공간, 원본 범위를 검증했다.
            - [x] P22-16-f3-b2-c1. 입력: `rbc`와 `ruby`의 상반된 `word-break`·`white-space`. 기대: 두 기반 문자의 공통 기반 컨테이너의 규칙으로 줄을 나눈다. 구현: `BoxBuilder`, `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45의 가로·세로 검증에서 줄 위치와 기반·주석 대응을 확인했다.
            - [x] P22-16-f3-b2-c2. 입력: 대응 공백 열에 `normal`과 `pre-wrap`을 다르게 적용한 기반과 주석. 기대: 줄 경계에서 접히는 공백만 제거한다. 구현: `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 보존한 공백의 가로·세로 폭과 원본 위치를 확인했다.
            - [x] P22-16-f3-b2-c3. 입력: 명시적 기반 텍스트 끝에 있는 접히는 공백. 기대: 같은 줄의 뒤 기반을 구분하고 줄이 끝나면 접히며 원본 범위를 유지한다. 구현: `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 가로·세로의 넓은 줄과 줄바꿈 시의 배치 및 원본 범위를 검증했다.
        - [x] P22-16-f3-b3. 입력: 여러 단어를 포함한 기반·주석, 서로 다른 `white-space`, 작은 줄 너비. 기대: 모든 수준에 내부 기회가 있는 경우에만 기반과 주석을 함께 나눈다. 구현: `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 여러 줄에 걸치는 기반·주석, 줄바꿈 금지, 글자·원문 범위의 보존을 검증했다.
          - [x] P22-16-f3-b3-a. 입력: 가로·세로의 단일 텍스트 기반과 그에 대응한 여러 텍스트 주석 수준. 기대: 너무 넓은 짝을 각 수준의 일반 소프트 줄바꿈에서 함께 나누고 한 수준이라도 나눌 수 없으면 전체를 유지한다. 구현: `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 넓은 줄의 기존 위치, 좁은 줄의 대응·범위, `nowrap`과 나눌 지점이 없는 입력을 검증했다.
          - [x] P22-16-f3-b3-b. 입력: 기반과 주석 안의 인라인 서식과 원자적 내용, 줄 앞의 주변 내용과 이어지는 열. 기대: 원래 인라인 줄바꿈과 서식을 재사용하며 주석 대응과 원본 DOM 범위를 보존한다. 구현: `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 분리된 조각의 기하, 인라인 서식, 원본 범위와 주변 내용을 검증했다.
            - [x] P22-16-f3-b3-b1. 입력: 여러 인라인 요소에 걸친 기반 텍스트와 주석 안의 `inline-block`. 기대: 줄 경계에서 서식 상자를 나누고 원자적 요소와 원문 범위를 보존한다. 구현: `RubyLayout`, `InlineLayouter`, `InlineItem`. 완료: JRE 6u45에서 프래그먼트와 원본 DOM의 대응을 검증했다.
            - [x] P22-16-f3-b3-b2. 입력: 한 줄의 일반 인라인 텍스트와 연속해서 붙인 여러 루비 열. 기대: 주변 내용 및 열 사이의 줄바꿈 제한을 지키며 허용된 내부 지점에서 열을 분리한다. 구현: `InlineLayouter`, `RubyLayout`. 완료: JRE 6u45에서 앞뒤 줄과 여러 열을 검증했다.
      - [x] P22-16-f3-c. 입력: 양방향 루비, 숨겨지는 주석, `ruby-align`, `ruby-merge`, `inter-character`, 내부 루비 상자의 CSS 재정의. 기대: 해당 CSS 배치 규칙과 원본 DOM 대응. 구현: 속성 표, `RubyPairing`, `RubyLayout`, 인라인 배치. 완료: 하위 항목별 JRE 6u45 검증을 마치고 남은 차이를 기능 표에 기록했다.
        - [x] P22-16-f3-c1. 입력: 기반과 같은 원본 텍스트, `visibility:collapse`·`hidden`, 여러 기반에 걸친 주석. 기대: 숨김 후에도 대응 순서를 유지하고 줄의 크기와 주석 간 공백에 숨김을 반영한다. 구현: `RubyPairing`, `BoxBuilder`, `RubyLayout`. 완료: JRE 6u45에서 대응, 크기, 가로·세로 표시를 검증했다.
          - [x] P22-16-f3-c1-a. 입력: 동일 원문을 가진 기반·주석, 시각적으로만 같은 텍스트, 숨긴 단일 및 걸친 주석. 기대: 원문이 일치하거나 `collapse`인 주석의 기하를 생략하고 다른 주석의 대응을 유지한다. 구현: `RubyPairing`, `BoxBuilder`. 완료: JRE 6u45에서 DOM 원문과 줄 치수, 다음 주석 대응을 검증했다.
          - [x] P22-16-f3-c1-b. 입력: 보존·접힘 공백과 숨긴 주석 앞뒤의 인접 주석. 기대: 숨긴 위치를 주석 수준의 공백 경계로 처리한다. 구현: `RubyPairing`. 완료: JRE 6u45에서 가로·세로의 폭과 원문 범위를 검증했다.
        - [x] P22-16-f3-c2. 입력: 폭이 서로 다른 기반·주석과 `ruby-align` 네 값. 기대: 시작·중앙·간격을 지정한 방법으로 배치한다. 구현: CSS 속성 표, `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 계산값 상속과 가로·세로 정렬, 정렬 기회가 없는 텍스트를 검증했다. 양방향 배치와 수준 컨테이너 정렬은 P22-16-f3-c3·c5에서 확인한다.
          - [x] P22-16-f3-c2-a. 입력: `ruby-align:start`·`center` 및 기반·주석의 폭 차이. 기대: 속성이 상속되고 열의 크기를 유지한 채 각 내용의 정렬이 달라진다. 구현: CSS 속성 표, `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 계산 스타일과 가로·세로 시작 및 중앙 위치를 검증했다.
          - [x] P22-16-f3-c2-b. 입력: `space-between`·`space-around`, 단어 및 문자 간 정렬 기회, 정렬 불가 텍스트. 기대: 간격을 지정한 규칙대로 나누고 기회가 없으면 중앙에 둔다. 구현: `InlineLayouter`. 완료: JRE 6u45에서 가로·세로의 간격 및 원문 위치를 검증했다.
        - [x] P22-16-f3-c3. 입력: `ruby-merge`의 세 값과 줄이 바뀌는 긴 루비. 기대: 같은 줄에서 주석 공간을 공유하고 줄이 나뉠 때 원래 기반과 주석 대응을 유지한다. 구현: CSS 속성 표, `RubyPairing`, `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 넓고 좁은 줄과 주석 자동 숨김 적용 차이를 검증했다. 병합과 양방향 순서의 조합은 P22-16-f3-c5에서 다룬다.
          - [x] P22-16-f3-c3-a. 입력: `ruby-merge`의 기본값과 `merge`·`separate`·`auto`가 지정된 주석 수준. 기대: 계산값을 상속하고 `merge` 수준에서 대응 후의 주석 숨김을 해제한다. 구현: CSS 속성 표, `RubyPairing`. 완료: JRE 6u45에서 재정의와 주석 노드·기하를 검증했다.
          - [x] P22-16-f3-c3-b. 입력: 한 줄에서 폭이 다른 여러 기반과 주석, 별도의 주석 수준. 기대: 병합한 수준에서 공간을 공유하고 지정한 정렬을 적용한다. 구현: `BoxBuilder`, `RubyLayout`. 완료: JRE 6u45에서 한 줄의 전체 폭, 독립 수준과 대응 노드를 검증했다.
          - [x] P22-16-f3-c3-c. 입력: 병합하면 한 줄에 들어가는 루비와 줄이 나뉘는 루비. 기대: 실제 병합 폭으로 줄을 나누고 각 줄의 병합에 대응한 주석만 사용한다. 구현: `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 폭 경계, 줄바꿈 금지, 공백 및 각 줄의 원문·대응을 검증했다.
        - [x] P22-16-f3-c4. 입력: `ruby-position:inter-character`와 가로·세로쓰기. 기대: 가로에서 주석을 기반 수준의 규격 위치에 놓고 세로에서는 규격의 대체 방향을 적용한다. 구현: CSS 속성 표, `RubyLayout`. 완료: JRE 6u45에서 기하, 방향, 그리기와 줄바꿈을 검증했다. 양방향 순서와 옆 주석의 조합은 P22-16-f3-c5에서 다룬다.
          - [x] P22-16-f3-c4-a. 입력: 세로쓰기의 여러 주석 수준에 지정한 `inter-character`. 기대: 계산값을 보존하되 배치는 `over`로 한다. 구현: CSS 속성 표와 기존 `BoxBuilder` 배치. 완료: JRE 6u45에서 두 세로쓰기 모드의 계산값과 위치를 확인했다.
          - [x] P22-16-f3-c4-b. 입력: 가로 기반과 그 오른쪽의 단일 주음 부호 주석, 서로 다른 내용 높이. 기대: 주석을 세로쓰기로 배치하고 기반 내용 높이 및 `ruby-align`에 맞춘다. 구현: `BoxBuilder`, `RubyLayout`, 직교 배치. 완료: JRE 6u45에서 원문 범위, 기하와 그리기를 검증했다.
          - [x] P22-16-f3-c4-c. 입력: 여러 inter-character 수준과 걸친 주석, 기반 사이 공백, 주변 `alternate`. 기대: 주석을 순서대로 붙이고 공유·줄바꿈 및 계산 writing-mode에 규격의 규칙을 적용한다. 구현: `RubyPairing`, `BoxBuilder`, `StyleResolver`. 완료: JRE 6u45에서 섞인 수준과 여러 열의 배치·범위를 검증했다.
        - [x] P22-16-f3-c5. 입력: RTL·LTR 혼합 루비, 기반·주석 수준의 `direction`, 걸친 주석. 기대: 루비 세그먼트와 열의 순서를 바꾸고 연결된 기반·주석을 같이 이동한다. 구현: `RubyPairing`, `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 순서와 DOM 범위, 상자 내부 양방향 처리를 검증했다.
          - [x] P22-16-f3-c5-a. 입력: 루비·기반·주석의 `unicode-bidi:normal`·`embed`·`bidi-override`. 기대: 내부 루비 상자와 루비 컨테이너의 양방향 격리 규칙을 계산값에 적용한다. 구현: `StyleComputer`. 완료: JRE 6u45에서 작성자 지정과 일반 자손의 계산값을 확인했다.
          - [x] P22-16-f3-c5-b. 입력: 부모와 다른 방향의 루비 컨테이너, 서로 다른 방향의 여러 기반 수준. 기대: 컨테이너 방향으로 세그먼트를 놓고 기반 수준 방향으로 각 열을 연결된 주석과 함께 놓는다. 구현: `BoxBuilder`, `RubyLayout`, `InlineLayouter`. 완료: JRE 6u45에서 LTR·RTL 문단 안의 좌표와 주석 대응을 확인했다.
          - [x] P22-16-f3-c5-c. 입력: 한 묶음의 걸친 주석, 병합 수준·기반 수준의 독립 방향, 오른쪽 옆 주석. 기대: 붙어 있어야 하는 기반의 순서와 주석의 방향 규칙을 함께 적용한다. 구현: `RubyLayout`. 완료: JRE 6u45에서 행·열의 좌표 및 대응을 확인했다.
          - [x] P22-16-f3-c5-d. 입력: 기반·주석 상자에 섞인 LTR·RTL 글자, 재정의와 `ruby-align` 간격. 기대: 상자 내부에서 시각 순서와 간격을 계산하며 원문 범위를 유지한다. 구현: `InlineLayouter`. 완료: JRE 6u45에서 글리프 방향과 배치 및 원문 범위를 검증했다.
            - [x] P22-16-f3-c5-d1. 입력: RTL 라틴 문자 및 LTR 히브리 문자에 `bidi-override`를 지정한 기반과 주석. 기대: 문자 방향 재정의가 상자 안에만 적용되고 원본 위치는 유지된다. 구현: `InlineLayouter`. 완료: JRE 6u45에서 두 방향의 조각 순서, 수준과 원문 범위를 검증했다.
            - [x] P22-16-f3-c5-d2. 입력: RTL 주석의 `ruby-align:space-around`·`space-between`과 문자·단어 간 정렬. 기대: 시각 순서에서 간격을 배분하고 DOM 범위를 유지한다. 구현: `InlineLayouter`. 완료: JRE 6u45에서 가로·세로와 혼합 문자 입력의 기하 및 원본 위치를 검증했다.
        - [x] P22-16-f3-c6. 입력: 작성자가 재정의한 내부 루비 `display`, 테두리·배경·배치. 기대: 익명 구조와 내부 상자에 적용하는 CSS를 규격대로 정규화하고 표시한다. 구현: 스타일 계산·상자 생성·루비 대응 경로. 완료: 하위 항목마다 JRE 6u45에서 계산값, 배치와 픽셀을 확인했다.
          - [x] P22-16-f3-c6-a. 입력: 루비에 포함된 블록·플렉스 자식, 위치 지정 또는 떠 있는 내부 루비 역할. 기대: 흐름에 참여하는 자식을 인라인 수준으로 바꾸고 흐름 밖의 내부 루비 역할은 블록화한다. 구현: `StyleComputer`. 완료: JRE 6u45에서 CSS 계산과 기존 배치 회귀를 검증했다.
          - [x] P22-16-f3-c6-b. 입력: 일반 인라인 안의 연속한 `ruby-base`·`ruby-text`와 작성자가 부여한 루비 역할. 기대: 익명 루비 상자에서 대응하고 주변 요소·원본 노드를 유지한다. 구현: `BoxBuilder`, `RubyPairing`. 완료: JRE 6u45에서 가로·세로 배치와 노드 대응을 검증했다.
          - [x] P22-16-f3-c6-c. 입력: 기반·주석·수준의 테두리, 배경, `line-height`·`vertical-align`. 기대: 각 역할에 적용되는 서식을 구분하며 주석의 위치와 기준선 및 그리기를 유지한다. 구현: `BoxBuilder`. 완료: JRE 6u45에서 치수와 색상 픽셀을 검증했다.
          - [x] P22-16-f3-c6-d. 입력: 비인라인 루비와 흐름 밖 루비 컨테이너. 기대: 주 상자의 블록 서식과 루비 대응을 함께 유지한다. 구현: 속성 표, `StyleComputer`, `StyleResolver`, `BoxBuilder`, `RubyPairing`. 완료: JRE 6u45에서 CSS 계산값과 블록·float·절대 위치·그리드 루비의 배치를 검증했다.
          - [x] P22-16-f3-c6-e. 입력: `display:contents`를 통과해 루비나 플렉스·그리드 안에 놓이는 루비 자식. 기대: DOM에서 스타일을 상속하고 실제 상자 부모에 맞춰 인라인화 또는 블록화한다. 구현: `StyleResolver`, `StyleComputer`. 완료: JRE 6u45에서 중첩 래퍼의 계산값과 루비 대응을 검증했다.
        - [x] P22-16-f3-c7. 입력: 병합 루비의 여러 기반 중 줄보다 긴 기반과 동시에 나눌 수 있는 주석. 기대: 합법적인 열 안에서 나누며 외부 열 경계와 원본 범위를 유지한다. 구현: `RubyLayout`. 완료: JRE 6u45에서 가로·세로의 병합·자동과 대응 수준에 줄바꿈 기회가 없는 경우를 확인했다.
        - [x] P22-16-f3-c8. 입력: 기반·주석의 텍스트 장식, `ruby-overhang`과 줄 가장자리. 기대: 장식을 해당 수준과 범위에 그리고 주변 글자와 겹치지 않게 한다. 구현: 속성 표, `BoxBuilder`, `RubyLayout`, 그리기 경로. 완료: JRE 6u45에서 장식과 가로·세로 배치를 검증했으며 남은 제약을 기능 표에 기록했다.
          - [x] P22-16-f3-c8-a. 입력: `ruby-overhang: auto`·`none`, 줄 끝의 긴 주석. 기대: 속성이 계산·상속되고 주석은 주변 글자와 겹치지 않는다. 구현: 속성 표와 기존 열 크기 계산. 완료: JRE 6u45에서 두 값의 CSS 계산 및 가로·세로 배치를 검증했다.
          - [x] P22-16-f3-c8-b. 입력: 기반·줄 위와 아래 주석 수준의 텍스트 장식. 기대: 장식이 같은 수준의 단위 사이에도 이어지며 다른 수준에 그려지지 않는다. 구현: `BoxBuilder`, `RubyLayout`, 그리기 경로. 완료: JRE 6u45의 가로·세로 픽셀에서 두 수준의 색과 장식 범위를 검증했다.
          - [x] P22-16-f3-c8-c. 입력: 루비나 조상의 장식을 받는 좁은 기반과 긴 주석, 기반에 직접 지정한 장식. 기대: 조상의 장식은 기반 수준의 할당 폭에, 기반 자체의 장식은 콘텐츠에 그린다. 구현: `BoxBuilder`, `RubyLayout`. 완료: JRE 6u45에서 두 장식의 폭과 주석과의 분리를 검증했다.
          - [x] P22-16-f3-c8-d. 입력: 가로 루비의 `inter-character` 주석 수준의 텍스트 장식. 기대: 세로 주석 옆에 지정된 선을 배치한다. 구현: `RubyLayout`과 직교 배치 경로. 완료: JRE 6u45에서 두 옆 주석의 장식 색과 좌표를 검증했다.
        - [x] P22-16-f3-c9. 입력: 기반과 주석 단위의 기준선 상대 `vertical-align` 및 서로 다른 `line-height`. 기대: `top`·`bottom`은 무시하고 길이 등 기준선 상대 값은 적용한다. 구현: `RubyLayout`, `InlineLayouter`, `BoxBuilder`. 완료: JRE 6u45에서 기반·주석의 상대 좌표, 수준 사이 간격과 바깥 루비의 단일 이동을 검증했다.
  - [x] P22-16-g. HTML-08의 MathML 수식 배치를 HTML5 2014의 외부 콘텐츠 규칙과 MathML Core CR 2025-06-24에 대조했다. 수식 전용 상자를 인라인·블록·그리기 경로에 연결하고 하위 항목을 JRE 6u45로 검증했다. 남은 표준 범위는 HTML-08에 기록했다.
    - [x] P22-16-g1. 입력: 인라인·블록 `math`, `mrow`와 토큰, `semantics`의 주석 노드, 일반 HTML의 `display: math`. 기대: 실제 네임스페이스에 따라 CSS를 계산하고 수식 행의 텍스트와 원본 노드를 유지한다. 완료: 3개 하위 항목의 배치·텍스트·표현 속성을 JRE 6u45에서 검증했다.
      - [x] P22-16-g1-a. 입력: 일반 HTML과 MathML의 `inline math`·`block math`, `mrow`, `semantics`·`maction`. 기대: 수식 행은 줄의 기준선에 맞고 블록 수식은 가운데에 놓이며 대체 주석은 DOM에만 남는다. 구현: 속성 표, UA 스타일, 스타일·상자 생성 경로. 완료: JRE 6u45에서 모드별 계산·기하·원문과 좁은 수식의 줄 유지 동작을 확인했다.
      - [x] P22-16-g1-b. 입력: 한 글자 및 여러 글자 `mi`, `mathvariant="normal"`, `mn`·`mtext`의 공백. 기대: 수학 식별자 변환이 한 글자에서만 적용되고 원문 범위를 보존한다. 구현: UA 스타일, 텍스트 변환 경로. 완료: JRE 6u45에서 라틴·그리스 식별자, 덮어쓰기 규칙과 공백·원문을 확인했다.
      - [x] P22-16-g1-c. 입력: `mspace`의 크기와 `dir`·`mathcolor`·`mathbackground`·`mathsize` 속성. 기대: 범위가 지정된 수식 단위의 치수와 표시 스타일을 적용한다. 구현: MathML 표현 힌트와 상자 크기 계산. 완료: JRE 6u45에서 크기·기준선·방향·색상·작성자 CSS 우선 및 오류 값을 확인했다.
    - [x] P22-16-g2. 입력: `mfrac`, 위첨자와 아래첨자. 기대: HTML 텍스트와 기준선을 공유하고 분자·분모와 첨자를 명확히 나눈다. 구현: 수식 배치와 기존 텍스트·선 그리기 경로. 완료: JRE 6u45에서 하위 3개 항목의 기하·픽셀·원본 범위를 검증했다.
      - [x] P22-16-g2-a. 입력: 유효한 두 항의 분수, 잘못된 자식 수, 길이·백분율·0 굵기의 분수선. 기대: 분자·분모를 같은 가운데 축에 놓고 분수선과 외부 기준선을 표시한다. 구현: 수식 배치, `BlockLayouter`, 그리기 경로. 완료: JRE 6u45에서 기하·픽셀·원문 범위 및 잘못된 자식 수의 대체 행을 확인했다.
      - [x] P22-16-g2-b. 입력: `math-style`, `math-depth`, `displaystyle`·`scriptlevel`과 중첩 분수. 기대: 계산·상속된 수식 글꼴 크기 및 간격을 적용한다. 구현: 속성 표, 스타일 계산, 분수 배치. 완료: JRE 6u45에서 중첩 계산과 분수 상자 크기를 확인했다. OpenType MATH 글꼴 치수는 P22-16-g3에서 추적한다.
      - [x] P22-16-g2-c. 입력: `msub`·`msup`·`msubsup`와 중첩 첨자. 기대: 기준 지점을 유지하고 위첨자·아래첨자의 겹침을 막는다. 구현: 수식 배치. 완료: JRE 6u45에서 단독·쌍·중첩 첨자, RTL, `math-shift`와 기하·픽셀·원본 범위를 확인했다.
    - [x] P22-16-g3. 연산자·늘어나는 괄호, 제곱근·일반 근호, 위·아래 장식, 수식 표를 배치하고 글꼴과 DOM 인터페이스를 연결했다. JRE 6u45의 대표 사례와 남은 표준 범위는 기능 표의 HTML-08에 기록했다.
      - [x] P22-16-g3-a. 입력: `msqrt`의 여러 항, `mroot`와 지수, 분수 안팎의 근호. 기대: 기반의 기준선과 원문을 유지하고 글리프와 덮개선을 같은 높이에 붙인다. 구현: 수식 상자와 벡터 그리기. 완료: JRE 6u45에서 기하·가시성·RTL·픽셀을 검증했다. OpenType MATH 글리프 조립은 g3-e에서 추적한다.
      - [x] P22-16-g3-b. 입력: `mo`의 전·중·후 형태, 명시적 간격 속성, 늘어나는 구분자. 기대: 연산자의 문맥과 사전 속성에 따라 간격과 크기를 계산한다. 구현: 연산자 사전과 수식 행. 완료: JRE 6u45에서 일반·중첩 행의 너비와 괄호 픽셀을 확인했다. 인라인 장식과 글리프 조립은 g3-c 및 g3-e에서 추적한다.
        - [x] P22-16-g3-b1. 입력: MathML Core 부록 B의 범주·두 글자 ASCII 연산자·늘이기 축 표. 기대: 판본이 고정된 자료를 재현 가능한 Java 6 상수로 만들고 모든 키를 범주와 연결한다. 구현: `tools/mathopgen`과 런타임 사전. 완료: JRE 6u45에서 sh·bat의 재생성 일치와 대체 검색 사례를 검증했다.
        - [x] P22-16-g3-b2. 입력: HTML 문서의 일반·포장된 연산자와 `form`·`lspace`·`rspace` 속성. 기대: 정상 흐름의 의미와 표시를 통해 형태를 선택하고 공간을 한 번만 적용한다. 구현: 수식 행과 표현 속성. 완료: JRE 6u45에서 RTL·분수·첨자로 둘러싼 연산자와 길이·백분율 간격을 확인했다.
        - [x] P22-16-g3-b3. 입력: 높이가 큰 항을 둘러싼 괄호, `stretchy`·`symmetric`와 크기 경계. 기대: 늘이기 축과 대상 크기에 맞춰 구분자를 배치한다. 구현: 수식 행과 글리프 그리기. 완료: JRE 6u45에서 기하·픽셀·서식 전환을 확인했다.
      - [x] P22-16-g3-c. 입력: `munder`·`mover`·`munderover`의 한계와 장식, `mmultiscripts` 앞·뒤첨자. 기대: 위치와 수식 깊이를 적용하고 중첩 상자가 겹치지 않는다. 구현: 수식 배치. 완료: JRE 6u45에서 연산자·장식의 모드별 위치와 원문을 확인했다.
        - [x] P22-16-g3-c1. 입력: 위·아래첨자와 `movablelimits`, `accent`·`accentunder` 속성. 기대: 보통은 위아래에 가운데 정렬하고 이동 가능한 한계는 compact에서 옆에 둔다. 구현: 수식 배치와 UA 스타일. 완료: JRE 6u45에서 위치·글꼴 크기·대체 행을 검증했다.
        - [x] P22-16-g3-c2. 입력: 가로로 늘어나는 장식 연산자와 보통 크기·큰 연산자. 기대: 인라인 제약과 표시 모드에 따라 윤곽 크기를 선택한다. 구현: 수식 연산자 그리기. 완료: JRE 6u45에서 인라인 크기와 실제 OpenType 글리프 변형·가시성·원문을 확인했다.
          - [x] P22-16-g3-c2-a. 입력: 여러 항 위의 가로 화살표나 장식과 인라인 늘이기 비활성화. 기대: 기반 너비에 맞춰 장식을 늘이고 중심·원문 범위를 유지한다. 구현: 한계 및 연산자 배치. 완료: JRE 6u45에서 직접 장식·포장 장식의 너비와 픽셀을 검증했다.
          - [x] P22-16-g3-c2-b. 입력: OpenType MATH 크기 변형을 가진 큰 연산자, `largeop`의 명시값과 compact/normal. 기대: 표시 모드와 글꼴의 변형에 따라 크기를 선택한다. 구현: g3-e의 글꼴 테이블 경로를 재사용한다. 완료: JRE 6u45에서 실제 변형과 기본 글리프 경로를 확인했다.
        - [x] P22-16-g3-c3. 입력: `mmultiscripts`의 `mprescripts`와 `none`, 앞뒤의 여러 첨자 쌍. 기대: 양쪽에 적절한 첨자 열과 자리 표시를 배치한다. 구현: 수식 배치. 완료: JRE 6u45에서 방향·기준선·겹침과 유효하지 않은 마크업을 확인했다.
      - [x] P22-16-g3-d. 입력: `mtable`·`mtr`·`mtd`의 복수 행과 열, 조판 중 스타일 변경, `MathMLElement`의 DOM 접근. 기대: 정렬과 기본 인터페이스가 실제 요소에 반영된다. 구현: 수식 표, 스타일 및 DOM 호스트. 완료: JRE 6u45에서 행·열과 인터페이스 대표 사례를 확인했다.
        - [x] P22-16-g3-d1. 입력: 복수 행렬, `columnspan`·`rowspan`과 수식 셀. 기대: CSS 표 격자와 수학 축을 맞추고 셀의 인라인 수식 간격과 구분자 크기를 적용한다. 구현: 표 및 수식 행 배치. 완료: JRE 6u45에서 격자·기준선·수식 기하를 확인했다.
        - [x] P22-16-g3-d2. 입력: MathML 네임스페이스와 `MathMLElement`, 스타일·dataset·이벤트와 동적 속성 변경. 기대: 기본 인터페이스와 수식의 새 기하·픽셀이 일치한다. 구현: DOM 호스트와 페이지 시험. 완료: JRE 6u45에서 인터페이스 식별과 실제 변경을 확인했다.
      - [x] P22-16-g3-e. OpenType MATH 데이터의 수식 치수와 글리프 변형·조립을 연결했다. JRE 6u45에서 배율·간격·조립, 잘린 테이블과 MATH 데이터가 없는 글꼴의 대체값을 검증했다.
        - [x] P22-16-g3-e1. 입력: sfnt의 `head`·`MATH`와 잘린 데이터. 기대: 디자인 단위를 픽셀로 환산하고 범위를 벗어나는 자료는 대체값으로 넘긴다. 구현: MATH 상수 읽기. 완료: JRE 6u45에서 상수 순서, 부호, 배율 및 경계를 확인했다.
        - [x] P22-16-g3-e2. 입력: 다운로드한 수식 글꼴과 대체 글꼴. 기대: 선택된 웹 글꼴의 수학 축과 분수·근호·첨자 간격을 적용한다. 구현: 웹 글꼴 선택과 MathML 배치. 완료: JRE 6u45에서 실제 글꼴이 선택된 경우의 치수를 대조했다.
        - [x] P22-16-g3-e3. `MathVariants`·`GlyphAssembly`와 글리프별 위치를 사용하고 유효하지 않은 자료는 무시한다. JRE 6u45에서 변형·조립·기울임 보정 및 크기 경계를 확인했다.
          - [x] P22-16-g3-e3-a. 입력: 제조사가 지정한 대체 수식 글리프와 표시형 `largeop`. 기대: 글리프 커버리지와 크기 변형을 읽어 요구 높이를 충족하는 큰 연산자를 선택한다. 구현: MATH 변형 읽기 및 연산자 배치. 완료: JRE 6u45에서 실제 변형 선택과 대체 경로를 확인했다.
          - [x] P22-16-g3-e3-b. 입력: 인라인·블록 조립 글리프와 연결부·반복 부품. 지정한 크기에 맞춰 변형 또는 부품을 조합해 그린다. 구현: GlyphAssembly 읽기 및 윤곽 조합. JRE 6u45에서 합성 너비·높이, 반복부의 윤곽과 잘못된 자료의 대체 경로를 확인했다.
          - [x] P22-16-g3-e3-c. MathGlyphInfo의 치수를 다중 첨자와 장식 정렬에 적용한다. JRE 6u45에서 보정된 위치와 대체값을 확인했다.
            - [x] P22-16-g3-e3-c1. MathFontData가 MathGlyphInfo의 부호 있는 치수를 픽셀로 환산하고 없는 값과 명시적 0을 구분한다. JRE 6u45에서 두 커버리지 형식과 잘못된 범위를 확인했다.
            - [x] P22-16-g3-e3-c2. MathScripts에 일반 글리프와 표시형 큰 연산자의 보정을 적용한다. JRE 6u45에서 둘 이상의 뒤첨자 위치와 전체 너비를 보정 없는 글꼴과 비교했다.
            - [x] P22-16-g3-e3-c3. MathLimits가 여백을 포함한 위쪽 장식 위치와 보정된 한계의 너비를 계산한다. JRE 6u45에서 표시 위치와 가운데 정렬 대체값을 비교했다.
        - [x] P22-16-g3-e4. `font-size:math`가 상속한 첫 사용 가능 글꼴의 두 첨자 배율을 사용하고 글꼴을 교체하면 다시 계산한다. JRE 6u45에서 깊이 변화, 글꼴 도착·제거 전후의 계산 스타일과 픽셀 크기를 확인했다.

  - [x] P22-16-h. HTML-02의 외부 트리 생성 사례를 HTML5 2014에 대조했다. 이름 공간과 루비 파싱을 수정했고, HTML 5.1의 판본 차이와 토큰 진단·스크립트 실행의 검증 범위를 기록했다.
    - [x] P22-16-h1. HTML5 권고안에 가까운 html5lib-tests 리비전의 문서·조각 트리 자료를 기존 TreeDump와 대조했다. JRE 6u45에서 1,545개 사례의 3,074회 파싱을 실행했고, 3,058회 일치 및 16회 불일치를 기록했다.
    - [x] P22-16-h2. HTML5 2014의 외부 이름 공간 조각과 `rp` 처리를 고쳤다. JRE 6u45에서 3,074회 중 3,072회 일치했다. 나머지 두 실행의 HTML 5.1 `menuitem` 판본 차이와 출처를 기능 표에 기록했다.
  - [x] P22-16-i. HEI-09의 SVG 루트·도형 인터페이스, 정적 속성 반영과 객체 경계 조회를 DOM과 렌더러에 연결했다. JRE 6u45에서 하위 항목을 확인하고 남은 SVG DOM 범위를 기능 표에 기록했다.
    - [x] P22-16-i1. DomInterfaces에 SVG 루트 인터페이스와 소유 SVG, 하위 트리 ID 검색을 연결했다. JRE 6u45에서 래퍼 동일성, 중첩과 탐색 범위, 이동 후 결과를 확인했다.
    - [x] P22-16-i2. SVG 루트의 viewBox와 x·y·width·height를 쓰기 가능한 baseVal 및 읽기 전용 animVal에 연결했다. JRE 6u45에서 양방향 속성 반영과 Swing에서 다시 그린 결과를 확인했다.
      - [x] P22-16-i2-a. SVG 루트의 `viewBox`를 읽기 전용 `SVGAnimatedRect.animVal`과 쓰기 가능한 `baseVal` 사각형으로 나타낸다. JRE 6u45에서 객체 동일성, 변경·삭제와 Swing에서 다시 그린 화소를 확인했다.
      - [x] P22-16-i2-b. SVG 루트의 x·y·width·height를 `SVGAnimatedLength`에 연결했다. JRE 6u45에서 단위, 객체 동일성, 양방향 반영과 폭 변경 시의 화소를 확인했다.
    - [x] P22-16-i3. SVG 도형과 그룹의 getBBox에 렌더러의 사용자 좌표 경계를 노출했다. JRE 6u45에서 직접 도형, 그룹, 자식 변환, 로컬 참조, 빈 경계와 DOM 이동을 검증했다.
  - [x] P22-16-j. CSS-21·CSS-22에서 행의 첫·마지막 기준선을 공유하고 고유 행 크기에 보정량을 포함했다. JRE 6u45에서 글꼴·여백·행 스팬·auto margin과 순환 크기의 대체 정렬을 검증했다.
  - [x] P22-16-k. CSS-19·CSS-22의 플렉스 행에서 첫·마지막 기준선 그룹을 별도로 배치하고 줄 크기에 반영했다. JRE 6u45에서 여러 줄 텍스트, 두 기준선 그룹, wrap-reverse를 검증했다.
  - [x] P22-16-l. SVGElement의 실시간 className과 공유 요소 API를 연결했다. JRE 6u45에서 classList·선택자, tabindex 포커스, dataset·style·이벤트와 화면 갱신을 확인했다.

### P23~P32 목표의 공통 사항과 진행 순서

P23~P26은 2026-11-20, P27은 2026-11-22, P28은 2026-11-24 사용자 요청으로 추가했고, **P29는 2026-11-25 상단 JavaScript 규격 목표가 `ES6`에서 `ES2026`(및 이전 버전 ES 호환)으로 상향됨에 따라 신설한 필수 규격 완성 단계**이다. **P30(최상위 창 닫기 허용 설정)과 P31(데스크톱 웹 브라우저 서브 프로젝트 `desktopapp`)은 2026-11-26 사용자 요청으로 추가했다.** **P32(Java 6·7용 TLS 1.3·1.2 자체 구현 모듈)는 2026-11-27 사용자 요청으로 추가했다.**

지금까지 완료한 단계 순서는 `P24`(콘솔 출력 이벤트) → `P25`(Web Audio API) → `P26`(독립 JavaScript 엔진 분리·`javax.script`) → `P23`(Maven 표준 구조 전환, 2026-11-24 완료) → `P28-01~05`(ES2016~ES2022 파서·실행 의미·BigInt·내장 객체, 2026-11-25 완료) → `P29` → `P27` → `P28-06~09`(2026-11-26 완료)이다.

**2026-11-26 사용자 지정 작업 순서**는 P29, P27, P28 잔여 작업, P22 및 실환경 마무리였고 이 중 1~3은 같은 날 완료했다. 같은 날 사용자가 P30과 P31을 다음 작업으로 추가했으므로 **남은 순서는 4(P30) → 5(P31) → 6(P22 및 실환경 마무리)**이다. (2026-11-27 갱신: 4와 5를 완료했다. 같은 날 사용자가 P32를 다음 작업으로 추가했으므로 **남은 순서는 6(P32) → 7(P22 및 실환경 마무리)**이다.) (2026-11-28 갱신: P32를 완료하여 7(P22 및 실환경 마무리)이 다음 작업이다.)

1. **`P29`(`P29-01` ~ `P29-10`, ES2026 규격 완성 및 이전 ES 호환 검증) — 완료(2026-11-26)**:
   - 상단 핵심 요구사항인 ES2026 및 이전 판본 호환을 먼저 충족한다.
   - 직전 `P28-01~05`에서 ES2022까지 확장한 엔진(`js.parser`, `js.ast`, `js.interp`, `js.builtins`, `js.regexp`)의 흐름을 끊지 않고 ES2016~ES2022 잔여 항목과 ES2023~ES2026 문법·실행 의미·이진 데이터·컬렉션·정규식·JSON 모듈·이전 판본 호환을 한 번에 완성한다.
   - P13-01 원칙("최적화는 정확한 의미 검증 후 별도 작업으로 둔다")에 따라 가변 길이 `ArrayBuffer` witness record, `Iterator` 헬퍼, JSON 모듈, 정규식 `/v`·인라인 수정자 등 ES2026 언어 의미를 모두 확정한 뒤에 `P28-07`의 인터프리터 캐시·성능 최적화를 수행한다.
2. **`P27`(`P27-01` ~ `P27-06`, Java 호스트와 페이지 스크립트 간 `postMessage` 통신) — 완료(2026-11-26)**:
   - `P28-04`(`BigInt`)와 `P29`(`Float16Array`, 가변 `ArrayBuffer`, `SharedArrayBuffer` 정책 등)로 확정된 ES2026 값 모델과 구조화 복제 규칙 위에서 호스트↔페이지 양방향 값 변환과 메시지 전달을 한 번에 구현·검증한다.
3. **`P28` 잔여 항목(`P28-06` ~ `P28-09`, 부족한 웹 API·대규모 스크립트 성능 최적화·게임 구동 검증) — 완료(2026-11-26)**:
   - `P29`로 완성된 ES2026 엔진 위에서 부족한 웹 API(`P28-06`: `AbortSignal` 리스너 옵션, `ReadableStream` — ES2026 `Array.fromAsync`/`for await` 연동 포함, `navigator.clipboard`, `URL.createObjectURL` 정책)를 보강하고, 대규모 스크립트 성능 측정·최적화(`P28-07`) 및 Netstorm 번들·ES 모듈 구동 검증(`P28-08`), 문서 정리(`P28-09`)를 수행한다. 현재 PC의 사용자 제공 샘플 웹 경로는 `H:\Workspace\git\NetstormReborn\webpj\www`이다.
4. **`P30`(`P30-01` ~ `P30-03`, 최상위 창 닫기 허용 설정 `setRootWindowClosingEnabled`) — 완료(2026-11-26)**:
   - P31의 데스크톱 앱이 이 설정과 닫기 확장 지점을 사용하므로 먼저 진행한다.
5. **`P31`(`P31-01` ~ `P31-11`, 데스크톱 웹 브라우저 서브 프로젝트 `desktopapp`) — 완료(2026-11-27)**:
   - SwingWebPanel만으로 동작하는 Swing 웹 브라우저 애플리케이션을 Maven 하위 모듈로 개발하고, 개발 중 필요해진 SwingWebPanel 기능을 함께 추가·검증한다. 탭 브라우징과 인쇄도 범위에 포함한다. 팝업은 웹 브라우저와 같이 `window.open`의 반환값으로 제어할 수 있게 하고, 사용자 조작 없이 연 팝업은 기본 차단(메서드로 변경 가능), 열 위치는 팝업 창이 기본(설정으로 변경 가능)이다(P31-08).
6. **`P32`(`P32-01` ~ `P32-09`, Java 6·7용 TLS 1.3·1.2 자체 구현 모듈) — 완료(2026-11-28)**:
   - 엔진과 브라우저 컴포넌트에 내장하지 않는 별도 Maven 하위 모듈로 TLS 1.3과 TLS 1.2 클라이언트를 순수 Java로 구현한다. SwingWebPanel에는 이 모듈을 선택적으로 불러오는 메서드를, desktopapp에는 실행 중인 Java가 6·7일 때만 모듈을 쓰는 탐지를 추가한다. 2026-11-27 사용자 결정에 따라 루트 인증서는 작업 시점의 최신 Mozilla CA 목록(CCADB 공개본, CDLA-Permissive-2.0)을 넣고 자동 갱신은 하지 않으며, 모듈은 프로젝트와 같은 Apache 2.0을 유지한다.
7. **`P33` TLS 1.3 양자내성암호 — 완료(2026-12-11)**. P32의 선택 모듈에 RFC 10024 키 교환과 FIPS 204·RFC 9881 기반 ML-DSA 서버 인증을 추가하고 Java 6u45·7u80에서 검증했다.
8. **`P22` 및 실환경/사람 확인 마무리(`P18-08`/`P18-11`, `P25-07`, `P22-07`/`P22-10`/`P22-14` 재집계/`P22-15`/`P22-16`)**:
   - Maven 빌드 산출물을 기준으로 JRE 6 실환경과 기능 표 전수 대조를 마친 뒤 전체 개발 완료를 판정한다. 2026-11-26 사용자 결정에 따라 실제 스피커 청취는 개발자가 샘플 웹게임에서 후속 확인한다. P31·P32에서 SwingWebPanel을 수정하면 P22의 전체 회귀와 기능 표 대조에 그 변경을 포함한다.
9. **(다음 작업, 2026-12-13 사용자 요청) `P56`~`P62`**:
   - "목표 - 지원 기능"에 추가된 요구(데스크톱 배포판, HTML이 아닌 콘텐츠의 화면 내 표시와 소스 보기, 오디오·비디오·PDF 컴포넌트, 개발자 도구)를 다음 순서로 진행한다: P56(배포판) → P57(기본 컨텍스트 메뉴·소스 보기 창) → P58(텍스트·오디오·비디오 표시) → P59(오디오·비디오 플레이어 컴포넌트) → P60(개발자 도구) → P61(PDF 해석·그리기 모듈) → P62(PDF 뷰어 컴포넌트와 PDF 표시).
   - P57은 P58·P60이 쓰는 기본 메뉴와 원문 보기를 만들므로 먼저 한다. P61~P62의 PDF 작업은 이 묶음의 끝에서 진행한다.
   - P55의 남은 항목(P55-03-b4-c3, P55-03-d2-c3, P55-03-d3-c2, P55-03-d4-b, P55-05)은 P62 뒤에 재개한다.
10. **(다음 작업, 2026-12-14 사용자 요청) `P63` HTML5test 미지원 항목 해소**:
   - P56~P62를 마쳤고 P55의 남은 실제 마이크 검증(P55-05-b2)은 사용자 요청으로 보류 중이므로 P63을 다음 작업으로 진행한다.
   - 순서: P63-02(데스크톱 비디오 기본값) → P63-13-a(User-Agent 정책) → P63-03(실제 결함) → P63-13-b·c(`data:`·`javascript:` 스킴) → P63-05~P63-11 → P63-13의 나머지 → P63-14(P63 최종 재검사). P63-04의 사용자 결정은 2026-12-14에 받았다.
11. **`P64` 선택형 이미지·오디오 모듈 분리**:
   - P63 뒤에 Java 6 기본 지원 범위를 확정하고, 그 밖의 지원 대상 이미지·오디오 디코더를 각각 선택 JAR로 분리한다. 기존 선택 비디오 모듈과의 조합을 검증한다.
12. **`P65` 선택형 WebAssembly 모듈 — 전체 계획의 마지막 작업**:
   - P64와 그 밖의 선행 작업을 마친 뒤 구현을 시작한다. 기존 P63-12의 구현과 검증은 이 단계에서 수행한다.
13. **(2026-12-20 사용자 요청, 같은 날 완료) `P66` JavaScript 엔진 실행 성능 향상**:
   - P65를 마친 뒤 추가했다. 위 12번의 "마지막 작업"은 그때의 계획을 가리킨다. 기능을 유지한 채 자체 엔진의 실행 속도를 높이고 메모리 사용을 줄인다.
   - 순서: P66-01(측정 기준선과 차등 검증 장치) → P66-02(빠른 경로) → P66-03(변수 슬롯) → P66-04(객체 shape와 인라인 캐시) → P66-05(실행 트리 특수화) → P66-08(최종 검증). P66-06과 P66-07은 측정 결과로 채택 여부를 정한다.
   - LNX-01(Linux 실기 검증)과 독립이며 이 PC에서 진행할 수 있다.
14. **(2026-12-28 사용자 요청, 같은 날 완료) `P67` private 저장소 결함 수정과 2D 캔버스·프레임 처리 성능 향상**:
   - 2026-12-28 성능 검토의 권장 순서 1~3번을 반영했다. 요구 Java 버전은 6을 유지한다.
   - 순서: P67-01(측정 도구와 기준선) → P67-02(private 저장소 결함) → P67-03(캔버스) → P67-04(디스플레이 리스트 재사용) → P67-05(프레임 간격) → P67-06(최종 검증). P67-02는 결함 수정이므로 P67-01이 막히면 먼저 진행한다. (2026-12-28 완료)

상단 "프로젝트 목표", "목표 - 지원 기능", "주의사항" 단락은 수정하지 않으므로, 공개 API와 세부 규격 항목은 이 계획과 `docs/API_CONTRACT.md`, `docs/FEATURE_MATRIX.md`에 행을 추가하여 추적한다. P30의 `setRootWindowClosingEnabled`와 P31·P32에서 추가하는 SwingWebPanel 메서드도 같은 방식(계약 문서의 확장 메서드 절과 기능 표의 행)으로 추적한다. 상단 제약(Java 6/JRE 6 동작, 외부 라이브러리·네이티브 코드·`com.sun`/`sun` 금지, 영어·한국어 Javadoc과 한국어 주석, 파일 인코딩, commit 규칙)과 공통 작업 규칙은 P23~P32의 모든 항목(데스크톱 앱과 TLS 모듈 코드 포함)에도 그대로 적용한다. P22의 사람 확인 항목(`P22-07`/`10`)과 최종 마감(`P22-15`/`16`)은 P30~P32 진행을 막지 않는다.

### P23. Maven 프로젝트 전환

선행 작업: P02, P22-13. 산출물: `pom.xml`(부모/모듈), Maven 표준 디렉터리 구조, JDK 6 대상 빌드·시험·패키징, 갱신된 스크립트·도구·문서.

2026-11-24 사용자 요청으로 P23 Maven 전환을 먼저 진행했다. P02와 기존 작업 항목의 옛 경로는 [Maven 전환 기록](docs/progress/maven.md#모듈과-이전-경로)의 대응표에서 확인한다. 도구는 각자 기존 디렉터리와 독립 빌드를 사용한다.

- [x] P23-01. Maven 도입 방식을 조사하여 결정하고 기록한다. JDK 6에서 실행 가능한 마지막 Maven(3.2.5)은 JDK 6u45의 JSSE가 TLS 1.2를 지원하지 않아 HTTPS 전용인 Maven Central 접근이 실패할 수 있으므로 이를 실제로 확인한다. 기본안은 Maven 자체는 더 새 JDK에서 실행하고, 컴파일은 `maven-toolchains-plugin`(toolchains.xml) 또는 `maven-compiler-plugin`의 `fork`/`executable`로 JDK 6의 `javac`를 사용하며(`-encoding UTF-8 -source 1.6 -target 1.6 -g`), 시험 실행도 JDK 6의 `java`로 하는 것이다. 사용할 Maven/플러그인 판본과 각 판본이 요구하는 실행 JDK를 기록한다. 대상 JDK 6을 찾지 못하면 다른 JDK로 조용히 대체하지 않고 빌드가 오류로 끝나게 한다. Maven 플러그인은 빌드 도구일 뿐 제품 런타임 의존성이 아니며, 제품 POM의 `dependencies`는 비워 외부 라이브러리 의존성 없음 원칙을 지킨다. 완료(2026-11-22, 조사·결정만; 빌드 검증은 P23-02 이후): `tools/webfetch` 로 Maven Central 에 JDK 6u45(`SSLHandshakeException handshake_failure`), JDK 7u80(`PKIX path building failed`)로는 접속하지 못하고 JDK 8u202 로는 접속됨을 실제로 확인했다. 결정: Maven 3.10.1(3.9 이상, JDK 8 이상으로 실행)을 JDK 8 로 실행하고 컴파일은 toolchains 의 JDK 6 `javac`(`-source 1.6 -target 1.6`), 시험은 `exec-maven-plugin`(3.7.0)으로 JDK 6 의 `java` 에서 자체 실행기를 실행, 합친 JAR 은 `maven-shade-plugin`(3.6.2), 플러그인 판본(compiler 3.16.0, toolchains 3.3.0, jar 3.5.1, resources 3.5.0)과 요구 JDK(모두 Maven 3.6.3+ / JDK 1.8)를 기록했다. JDK 6 을 찾지 못하면 빌드는 오류로 끝난다. 모듈 구성은 부모 POM + `swingwebpanel-js`(`engine/`) + `swingwebpanel` + 예제. **이 PC 에는 Maven 이 설치되어 있지 않아 P23-02 이후는 진행하지 못한다**(사용자가 설치하기로 함). 기록 `docs/progress/maven.md`.
- [x] P23-02. 디렉터리를 Maven 표준 구조로 옮긴다. 제품 소스는 `src/main/java`, Java가 아닌 제품 리소스(UA 스타일시트, 템플릿, 생성 표 등)는 `src/main/resources`, 시험은 `src/test/java`, 시험 자료는 `src/test/resources`로 옮긴다. 예제(`examples`)는 제품 JAR에 넣지 않는 별도 모듈로 둔다. `tools/`는 각 도구의 sh/bat 빌드를 유지하고 제품 reactor와 산출물에서 분리하는 것을 기본으로 한다. P26의 엔진 분리 때 전체 소스를 두 번 옮기지 않도록 처음부터 부모 POM(집계, `packaging=pom`)과 하위 모듈 구조로 시작하는 것을 기본안으로 한다(예: 제품 모듈 `swingwebpanel`, 예제 모듈 `swingwebpanel-examples`; P26에서 엔진 모듈 추가). 이동은 `git mv`로 이력을 보존한다. 미병합 작업 브랜치가 있으면 전환 전에 병합할지 전환 후 새 경로로 옮길지 정한다.
- [x] P23-03. POM을 설정한다. 기본 좌표는 groupId `org.duckdns.hjow`, artifactId `swingwebpanel`, 판은 현재 MANIFEST의 `Implementation-Version`(0.1.0)과 맞춘다. `project.build.sourceEncoding`/`project.reporting.outputEncoding`을 UTF-8로 하고, 제품 JAR 이름(`swingwebpanel.jar`)과 MANIFEST 항목은 현재 `build.sh` 결과와 같게 한다. Java가 아닌 리소스가 빠짐없이 JAR에 들어가고 시험 클래스·시험 자료·도구가 들어가지 않게 한다.
- [x] P23-04. 시험 실행을 연결한다. 자체 실행기 `org.duckdns.hjow.swingwebpanel.testing.TestRunner`(외부 시험 라이브러리 없음, P02-05)를 유지하고 `mvn test`/`verify` 단계에서 JDK 6의 `java`로 실행한다(예: `exec-maven-plugin`에 JDK 6 실행 파일 지정. surefire 등 다른 방식은 JDK 6 지원 여부를 확인한 뒤 결정). `--filter` 같은 실행기 인수를 Maven 속성으로 넘길 수 있게 하고, 시험 실패와 실행기 자체 점검(실패 묶음이 종료 코드 1) 실패가 빌드 실패가 되게 한다. 시험이 쓰는 시스템 속성(`swp.jar` 등)과 시험 자료 경로를 새 구조에 맞춘다.
- [x] P23-05. 기존 스크립트를 정리한다. `build.sh/bat`, `test.sh/bat`, `examples/run.sh/bat`, `scripts/jdk6.*`, `scripts/pkgtest.sh`, `scripts/snaptest.sh`를 Maven 호출 래퍼로 바꾸거나 제거한다. Maven을 실행할 수 없는(JDK 6만 있는) 환경을 위해 javac 직접 호출 경로를 남길지 결정하여 문서화한다. sh는 UTF-8, bat는 MSWIN949로 저장하고, `JAVA6_HOME` 재지정과 "JDK 6을 찾지 못하면 오류" 규칙을 Maven 경로에도 적용한다.
- [x] P23-06. 경로를 참조하는 도구와 문서를 갱신한다. `tools/sourcecheck`의 기본 검사 경로, 제품 클래스 경로를 쓰는 도구(`tools/uicheck` 등), `.gitignore`(`target/`), `docs/ARCHITECTURE.md`의 디렉터리/패키지 표와 도구 목록, `docs/FEATURE_MATRIX.md`와 `docs/progress/*`의 구현 경로, README의 빌드·사용 방법(Maven 좌표와 `mvn` 명령, Maven 없이 JAR을 쓰는 방법)을 고친다. 이 계획의 옛 경로 표기(P02-01 등)는 항목의 의미를 바꾸지 않고 새 경로를 알리는 메모를 덧붙인다.
- [x] P23-07. 전환 결과를 검증한다. JDK 6 대상 Maven 빌드로 만든 제품 JAR의 class 파일 major 버전이 50이고 JAR 항목이 전환 전 `build.sh` 결과와 같은지(리소스 포함, 시험·도구 미포함) 비교한다. 전체 회귀가 Maven 경로에서 전환 전과 같은 통과/실패/건너뜀 수로 끝나는지, 예제 smoke, `tools/sourcecheck` 0 위반, 플러그인을 받은 뒤의 오프라인(`-o`) 빌드를 확인한다. JRE 6 실행 검증은 JDK 6의 `java`로 실행한 결과만 인정한다. 결과를 PROGRESS에 기록하고 P23을 완료 처리한다.

### P24. 콘솔 출력 이벤트

선행 작업: P15, P20-02, P20-09, P21, P23. 산출물: 콘솔 이벤트/리스너 공개 API, 주 문서·프레임·Worker의 콘솔 출력 전달, 계약 문서와 시험.

- [x] P24-01. 공개 API 계약을 `docs/API_CONTRACT.md`에 정한다. 기본안은 리스너 인터페이스 `org.duckdns.hjow.swingwebpanel.ConsoleListener`(`java.util.EventListener` 상속, 메서드 `consoleMessage(ConsoleEvent e)`), 이벤트 클래스 `ConsoleEvent`(`java.util.EventObject` 상속, 원천은 `SwingWebPanel`), `SwingWebPanel`의 `addConsoleListener`/`removeConsoleListener`/`getConsoleListeners`이다. 이벤트에는 수준(적어도 `log`, `error`), 서식 문자열 처리 후의 메시지, 원래 인수들의 문자열 표현(JavaScript 객체 참조를 Java에 노출하지 않음), 발생 문서 URL, 가능한 경우 스크립트 URL과 줄 번호, 발생 위치 종류(주 문서/하위 프레임/Worker), 발생 시각을 담는다. null 리스너와 중복 등록·제거는 P01-17과 같이 Swing의 일반 등록 단위 동작을 따른다. 이름은 구현 중 조정할 수 있으나 계약 문서와 기능 표를 함께 갱신한다.
- [x] P24-02. 통지 범위를 정한다. `console.log`와 `console.error` 호출은 반드시 이벤트를 발생시킨다. 나머지 console 메서드(`info`/`warn`/`debug`/`trace`/`table`/`dir`/`group`/`count`/`time*`, 실패한 `assert` 등)의 통지 여부와 수준 값을 계약에 정한다(기본안: 출력을 만드는 모든 메서드가 Console Standard의 수준대로 통지하고 `assert`는 실패할 때만 error로 통지). 잡히지 않은 스크립트 예외와 처리되지 않은 Promise 거부를 error 수준으로 알릴지 정하고, 알린다면 `console.error` 호출과 구분할 수 있는 필드를 둔다. `alert/confirm/prompt`가 현재 콘솔에만 쓰는 동작(FEATURE_MATRIX WEB-01)과의 관계도 정한다.
- [x] P24-03. 엔진 쪽 경계를 유지하며 구현한다. 엔진의 realm별 출력 연결점 `js.ConsoleHook`을 경계로 사용하고, 브라우저 쪽 어댑터가 이를 `ConsoleEvent`로 바꾼다. P26에서 엔진만 사용할 때도 같은 훅으로 콘솔 출력을 받을 수 있도록 엔진 쪽에 Swing/브라우저 타입을 넣지 않는다. 수준·인수·위치 정보를 넘기려고 `ConsoleHook`을 확장할 때는 기존 시험의 출력 형식을 유지한다. 주 문서, iframe/frame, Worker/SharedWorker의 출력을 해당 컴포넌트의 리스너로 모은다.
- [x] P24-04. 스레드와 수명 규칙을 구현한다. 리스너는 HyperlinkListener와 같이 EDT에서 호출하는 것을 기본안으로 한다. 스크립트 실행 스레드는 EDT를 기다리지 않고 문서 큐와 EDT 사이에 순환 대기를 만들지 않으며, 한 컴포넌트 안의 발생 순서를 보존한다. 리스너가 던진 예외는 다른 리스너와 스크립트 실행에 전파하지 않는다. 반복문 안의 대량 출력이 EDT 큐와 메모리를 고갈시키지 않도록 대기 이벤트 수의 상한과 초과 시 정책(버림/합침과 버린 개수 알림)을 정하고 문서화한다. 이동 뒤 늦게 도착한 이전 페이지의 메시지가 새 페이지의 것으로 보이지 않도록 이벤트에 발생 페이지 정보를 고정한다. `setJavascriptEnabled(false)`에서는 스크립트가 실행되지 않으므로 이벤트도 없다. `clean()`은 콘솔 리스너를 유지하고(P01-15), `dispose()`는 콘솔 리스너도 제거하며(P01-16의 제거 대상 표에 추가), `removeHyperlinkEvents()`는 콘솔 리스너를 제거하지 않는다.
- [x] P24-05. 실제 `SwingWebPanel` 페이지로 검증한다. 인라인/외부 스크립트, 이벤트 핸들러, 타이머, Promise, 모듈, iframe, Worker의 `console.log`/`console.error`가 정확한 수준, 메시지(서식 문자열 `%s %d %o` 포함), 순서, 스레드(EDT)로 도착하는지 확인한다. 등록 전/제거 뒤 호출의 미통지, 리스너 예외 격리, 대량 출력 상한, 이동/clean/dispose 전후, JavaScript 비활성 사례를 JRE 6에서 검증한다. 기능 표에 행을 추가하고 README와 예제에 사용법을 적은 뒤 P24를 완료 처리한다. 완료(2026-11-22): `ConsoleListener`/`ConsoleEvent`/`ConsoleDispatcher`(EDT, 대기 1000개 상한)/`PageConsole`, 엔진 쪽 `js.ConsoleRecord`/`ConsoleRecordHook`(호출 위치 추적 포함), 처리되지 않은 promise 거부 보고, 시험 `ConsoleEventIntegrationTest` 11 · `ConsoleRecordTest` 6, 예제 `ConsoleExample`, 병합 전 전체 회귀 3771 통과/0 실패/14 건너뜀(JDK 6u45). 계약 `docs/API_CONTRACT.md` 5.20. 한계: `unhandledrejection` 이벤트 없음.

### P25. Web Audio API

선행 작업: P15, P18, P20-09, P21, P24. 산출물: `AudioContext`/`OfflineAudioContext`와 오디오 노드 그래프, 오디오 렌더링 스레드와 Java Sound 출력, 기능 표와 시험.

- [x] P25-01. 기준 판본과 대상 목록을 정한다. W3C Web Audio API 1.0 권고안을 출발 기준으로 하되 `tools/webfetch`로 현재 판본(이후 판 포함)을 조회하여 판본·URL·조회 날짜를 기능 표에 고정한다. BaseAudioContext, AudioContext, OfflineAudioContext, AudioNode/AudioParam, AudioBuffer, 각 노드, AudioWorklet, AudioListener, PeriodicWave 등 인터페이스별로 행을 나누고, Chromium의 `third_party/blink/renderer/modules/webaudio`를 참고 구현으로 기록한다. Web Audio는 HTML5 2014 REC 이후의 규격이므로 기능 표의 기존 분류(확장 목록 등)를 이 추가 목표에 맞게 갱신한다. PannerNode의 공간화는 CPU 계산이므로 3D 가속 예외에 해당하지 않는다. `MediaElementAudioSourceNode`의 `<video>` 원천은 비디오 예외에 따른 처리를 정하고, 장치 입력이 필요한 `MediaStream` 계열(`getUserMedia`, `MediaStreamAudioSourceNode`/`MediaStreamAudioDestinationNode`)의 대상 여부를 근거와 함께 결정한다. 완료(2026-11-22, A1 작업자): 기준 판본(1.0 REC 2021-06-17 이 기능 기준, 현재 TR 주소는 1.1 WD 2026-09-22), 인터페이스별 대상 표, Chromium 참고 구현(리비전 `8d101571406d3ef5bda7446b34568192ad99b3b5`), 결정: MediaStream 계열은 명시적 예외(EXC-14), `<video>` 원천 거부, `ScriptProcessorNode` 는 C 단계에서 구현, HRTF 는 MIT KEMAR 자료(저자 표기 조건), `sinkId` 는 기본 장치만·자동 재생 정책 없음. 기록 `docs/progress/webaudio.md` 1~3절, 기능 표 8.4절.
- [x] P25-02. 오디오 그래프와 렌더링 엔진을 구현한다. 128 프레임 render quantum, 모든 형태의 `connect`/`disconnect`(AudioParam 입력 연결 포함), `channelCount`/`channelCountMode`/`channelInterpretation`에 따른 업·다운 믹스, DelayNode가 포함된 순환만 허용하는 순환 규칙, 연결이 끊긴 노드의 꼬리 시간과 수명, `currentTime`/`sampleRate`/`baseLatency`/`outputLatency`를 처리한다. 렌더링은 별도 오디오 스레드에서 하고, JavaScript 스레드와는 규격의 제어 메시지 모델로 상태를 주고받으며, 렌더링 중 버퍼를 재사용하여 GC 부담을 줄인다. 완료(2026-11-22, A1/C1/C2a 작업자): 128 프레임 render quantum, `connect`/`disconnect` 전 형식, 규격 4.4/4.5절 채널 믹스, DelayNode 순환 규칙(Tarjan), 꼬리 시간과 수명, 제어 메시지 모델, 오프라인 렌더링, 렌더링 중 버퍼 재사용, **별도 오디오 렌더링 스레드**(`OutputRenderDriver`, 스레드 `swingwebpanel-audio-render-N`; 장치로 쓰고 장치 없으면 `NullOutput` 으로 벽시계 속도)와 `currentTime`/`sampleRate`/`baseLatency`/`outputLatency`. 시험 `GraphTest`, `ChannelMixingTest`, `EngineStateTest`, `RealtimeAudioContextTest`, `OutputRenderDriverTest`. 실제 소리 장치 출력과 청취는 확인하지 못했다(P22-10, P25-07). 기록 `docs/progress/webaudio.md`, `webaudio-c2a.md`.
- [x] P25-03. AudioParam 자동화를 구현한다. `value`, `setValueAtTime`, `linearRampToValueAtTime`, `exponentialRampToValueAtTime`, `setTargetAtTime`, `setValueCurveAtTime`, `cancelScheduledValues`, `cancelAndHoldAtTime`, a-rate/k-rate와 `automationRate`, 명목 범위 제한, 자동화 이벤트 겹침 등의 오류 규칙을 처리한다. 완료(2026-11-22, A1 작업자): `AudioParamTimeline`/`AudioParam` 에 모든 자동화 메서드(`cancelAndHold` 포함), a-rate/k-rate, 명목 범위, 오류 규칙, 오래된 이벤트 접기. 시험 `AudioParamTest` 22건(식으로 만든 기대값)과 `GraphTest`.
- [x] P25-04. 원천/처리 노드를 구현한다. `AudioBufferSourceNode`(loop, playbackRate, detune, start/stop 오프셋), `OscillatorNode`와 `PeriodicWave`(대역 제한 파형), `ConstantSourceNode`, `GainNode`, `DelayNode`, `BiquadFilterNode`(`getFrequencyResponse` 포함), `IIRFilterNode`, `WaveShaperNode`(oversample), `ConvolverNode`(normalize, 긴 임펄스 응답의 분할 FFT 합성곱), `DynamicsCompressorNode`, `StereoPannerNode`, `PannerNode`/`AudioListener`(equalpower와 HRTF), `ChannelSplitterNode`/`ChannelMergerNode`, `AnalyserNode`(FFT, 창 함수, 평활, 주파수/시간 영역 데이터), `MediaElementAudioSourceNode`(P18의 `<audio>` 출력을 그래프로 연결, 교차 오리진 원천은 무음)를 대상으로 한다. HRTF는 순수 Java로 쓸 수 있는 임펄스 응답 데이터의 출처와 이용 조건을 확인하고, 사용할 수 없으면 근거를 기록한다. 규격에서 폐기 예정인 `ScriptProcessorNode`의 처리도 결정한다. 완료(2026-11-22, A1/A2/C2a/C2b 작업자): 노드 전부를 엔진 수준과 JavaScript 경로에서 닫힌 식·독립 계산으로 검증했다: `AudioBufferSourceNode`, `OscillatorNode`+`PeriodicWave`, `ConstantSourceNode`, `GainNode`, `DelayNode`, `BiquadFilterNode`(`getFrequencyResponse`), `IIRFilterNode`, `WaveShaperNode`(2x/4x 과표본화), `ConvolverNode`(분할 FFT, normalize), `DynamicsCompressorNode`(Chromium 설계를 옮김, BSD 고지), `StereoPannerNode`, `PannerNode`/`AudioListener`(equalpower, MIT KEMAR 자료의 HRTF, 자료를 못 읽으면 equalpower), `ChannelSplitterNode`/`ChannelMergerNode`, `AnalyserNode`, `MediaElementAudioSourceNode`(`<audio>` 의 소리를 그래프로, 교차 오리진은 무음; 비디오는 `NotSupportedError`), `ScriptProcessorNode`(폐기 예정 API 의 호환 구현). `ScriptProcessorNode` 결정은 구현(결정 c). 한계: `crossorigin` CORS 로 가져온 교차 오리진 미디어는 아직 무음. 실제 소리 청취는 확인하지 못했다(P22-10). 기록 `docs/progress/webaudio.md`, `webaudio-c2a.md`, `webaudio-c2b.md`.
- [x] P25-05. AudioBuffer와 디코딩을 구현한다. `createBuffer`/`AudioBuffer` 생성자, `getChannelData`/`copyFromChannel`/`copyToChannel`, `decodeAudioData`(Promise와 콜백 형식, 전달된 ArrayBuffer의 분리, 실패 시 `EncodingError`)를 처리한다. 디코딩은 P18의 자체 디코더를 재사용하고 컨텍스트의 sampleRate로 리샘플링하며, 리샘플러의 방식과 품질 근거를 기록한다. 디코딩은 백그라운드에서 하고 결과는 문서 큐에서 전달한다. 완료(2026-11-22, B/B2/C1 작업자): `AudioBuffer`(규격 1.4.3 복사 규칙, `getChannelData` 의 같은 `Float32Array` 와 acquire 스냅샷, 생성자 한계), `decodeAudioData`(Promise·콜백, ArrayBuffer 분리와 `DataCloneError`, 실패 `EncodingError`, 문서 큐 전달, 취소), 기존 디코더 아홉 개를 파일의 모든 채널(최대 32, 표준 순서)·float 정밀도로 읽는 넓은 경로(`openWide`), Kaiser 창 sinc 다상 리샘플러(정지 대역 약 -100 dB), 백그라운드 디코딩 서비스. 규격과 다른 점: 첫 프레임 뒤의 잘림/손상은 디코딩한 만큼 성공으로 돌려주고 경고를 콘솔로 보낸다(규격 1.0 은 `EncodingError`; 1.1 WD 비규범 주석과 실제 브라우저에 맞춤), acquire 때 이전 배열을 분리하지 않음(Chromium 방식). 시험 `AudioBufferTest`, `ResamplerTest`, `AudioBufferDecoderTest`, `AudioDecodeServiceTest`, `TruncatedDataTest`, `media.audio.wide.*`, `js.host.webaudio.{AudioBufferScriptTest,DecodeAudioDataTest,DecodeDamagedDataTest}`. 기록 `docs/progress/webaudio-b.md`, `webaudio-c.md`.
- [x] P25-06. AudioWorklet을 구현한다. `audioWorklet.addModule`(공통 요청 계층과 모듈 로더 사용), `AudioWorkletGlobalScope`(`registerProcessor`, `currentFrame`/`currentTime`/`sampleRate`), `AudioWorkletNode`/`AudioWorkletProcessor`(`process` 호출, `parameterDescriptors`, `port` 메시지)를 DOM이 없는 별도 realm에서 실행한다(P20-09의 Worker 구조 재사용). 렌더링 스레드에서 JavaScript를 실행하므로 실행 제한/중단과 처리 지연 시 무음 처리 규칙을 정한다. 완료(2026-11-22, D1 작업자): `audioWorklet.addModule`(공통 요청 계층과 모듈 로더 사용, 같은 URL 은 한 번만 평가, 실패 의미는 HTML Standard 와 Chromium 156 에 맞춤: 구문 오류는 그 오류로 reject, 평가 중 예외는 resolve 하고 콘솔 보고, 네트워크·스킴·오리진·MIME 실패만 `AbortError`), DOM 없는 별도 realm 의 `AudioWorkletGlobalScope`(`registerProcessor`, `currentFrame`/`currentTime`/`sampleRate`), `AudioWorkletNode`(옵션 규칙, `AudioParamMap`, `port`, `onprocessorerror`)와 `AudioWorkletProcessor`(`process`, `parameterDescriptors`). realm 은 컨텍스트마다 공정 잠금으로 직렬화하고 `process()` 는 렌더링 스레드가 부른다(실시간은 `tryLock` 2 ms 로 못 쥐면 그 quantum 무음, 한 호출 200만 단계 한도). 시험 `AudioWorkletNodeTest` 와 `js.host.webaudio.worklet.*`. 한계: 인터프리터 비용 때문에 단순한 프로세서 일곱 개 안팎이 48 kHz 실시간의 한계, 실제 장치 청취는 확인하지 못했다(P22-10). 기록 `docs/progress/webaudio-d1.md`.
- [x] P25-07. 출력과 수명을 처리한다. 실시간 `AudioContext`는 Java Sound(`SourceDataLine`)로 출력한다. 출력 장치가 없거나 열 수 없을 때의 상태와 시간 진행 규칙, `state`(`suspended`/`running`/`closed`)와 `statechange`, `resume`/`suspend`/`close`, 사용자 활성화 전 시작을 막는 자동 재생 정책 여부, `latencyHint`, 출력 장치 선택(`sinkId`)의 대상 여부를 정하여 기록한다. `OfflineAudioContext`는 실시간과 무관하게 렌더링하고 `startRendering`/`complete` 이벤트/`suspend(time)`/`resume`을 처리한다. 여러 컨텍스트·여러 컴포넌트의 동시 출력, 페이지 이동/clean/dispose/JavaScript 비활성화 시 컨텍스트 종료와 오디오 라인·렌더링 스레드 정리(P21 대상 표에 추가), 버퍼 크기와 노드 수의 상한을 처리한다. 완료(2026-11-26): 구현과 JRE 6 자동 시험은 `webaudio-c2a.md`, `webaudio-c2b.md`, `p22.md` 9절에 기록했다. 실제 스피커 청취는 사용자가 샘플 웹게임에서 후속 확인한다.
- [x] P25-08. 검증한다. 노드별 기대 PCM(합성 신호의 해석적 기대값 또는 독립 계산과 허용 오차 근거), 자동화 곡선의 표본값, 오프라인 렌더링 결과를 자동 검증한다. 다른 브라우저로 만든 참조 출력을 비교에 쓰는 경우 `tools/` 도구와 판본·조건을 기록하고 외부 엔진을 실행 의존성에 넣지 않는다. 실시간 출력의 스레드/수명/누수와 장치 없음 경로를 JRE 6에서 검증하고, 실제 스피커 청취 확인은 자동 검증과 분리하여 기록한다(P22-10). 기능 표와 README를 갱신하고 P25를 완료 처리한다. 완료(2026-11-22, 조정자 정리): 노드별 기대 PCM(닫힌 식·독립 계산), 자동화 곡선 표본값, 오프라인 렌더링 결과를 자동 검증했고, **실제 Chromium 156 이 같은 스크립트로 렌더링한 67개 시나리오와 표본 단위로 비교**했다(`ChromeReferenceTest`, 참조 자료와 만드는 방법은 `tests/resources/webaudio/chrome/`; 약 60개가 float 정밀도로 일치하고 믹스·IIR·계단 자동화 등은 비트 단위로 같으며, 설명되는 차이 6가지(웨이브셰이퍼 과표본화 지연, 나이퀴스트 가까이 발진기, 순환 안의 지연, 소수 프레임의 offset/시작 시각, 컨볼버 정규화 상수)를 시험이 단언한다). 실시간 출력의 스레드/수명/누수와 장치 없음 경로를 JRE 6u45 에서 가짜 장치로 검증했다. **실제 스피커 청취는 확인하지 못했고 자동 검증과 분리해 기록했다**(P22-10, P25-07; `docs/progress/media-play.md` 미확인 표). 기능 표 8.4절과 README 갱신. 정리 문서 `docs/progress/webaudio-verify.md`.

### P26. JavaScript 엔진 분리와 Java Scripting API 지원

선행 작업: P23, P24, P25. 산출물: 브라우저 없이 쓸 수 있는 독립 JavaScript 엔진 모듈(JAR)과 공개 API, `javax.script`(JSR 223) 제공자, 엔진 모듈에 의존하는 브라우저 컴포넌트.

- [x] P26-01. 엔진과 브라우저의 경계를 확정한다. 현재 엔진 핵심(`js` 루트, `js.ast`, `js.parser`, `js.interp`, `js.builtins`, `js.date`, `js.num`, `js.regexp`, `js.text`)은 브라우저 패키지, `js.host`/`js.dom`/`js.worker`, AWT/Swing을 import하지 않는다(2026-11-20 확인). 이 범위를 엔진 모듈로, `js.host`/`js.dom`/`js.worker`와 나머지 패키지를 브라우저 모듈로 나누는 것을 기본안으로 한다(예: 엔진 `swingwebpanel-js`, 브라우저 `swingwebpanel`). 엔진 모듈은 AWT/Swing/네트워크/파일/DOM에 의존하지 않고 JRE 6 표준 API만 쓰며, 의존 방향(브라우저 → 엔진, 역방향 금지)을 빌드로 강제한다. 엔진 패키지 이름의 유지/변경과 그 영향, Worker의 DOM 없는 범용 부분과 모듈 로더(`ModuleLoader`)를 둘 위치를 결정한다. 완료(2026-11-22): 엔진을 `engine/`(`engine/src`, `engine/tests`, `engine/resources`)으로 분리했고 패키지 이름은 유지했다(근거: 브라우저 코드 수백 개와 시험 전체 영향). 엔진은 빈 클래스패스로 컴파일되고 브라우저는 컴파일된 엔진 클래스만 참조하며, `tools/sourcecheck` 의 `engine-boundary` 규칙, 클래스 상수 풀 시험, AWT 없는(headless) 엔진 단계 시험으로 경계를 강제한다. Worker 의 범용 부분은 DOM 의존이라 브라우저에, `ModuleLoader` 는 엔진 루트에 있다. 기록 `docs/progress/engine.md` 1절.
- [x] P26-02. 엔진 독립 공개 API를 설계·구현한다. 브라우저 없이 엔진을 생성·설정·실행하는 진입점, Script/Module 평가, 전역 변수 읽기/쓰기, JavaScript 함수 호출, Java 값과 JavaScript 값의 변환 규칙(문자열/숫자/불리언/null·undefined/배열/객체/함수, `JsValue`의 노출 범위), 예외 변환(`JsException`, SyntaxError의 위치), 실행 제한(`ExecutionLimits`)과 중단, 작업/마이크로태스크 큐(`JobQueue`) 소비 방법, 콘솔 출력 훅(P24의 `ConsoleHook`), 모듈 해석 훅, 스레드 모델(realm 하나는 한 번에 한 스레드에서 사용, 동시 호출 시 동작)을 정한다. P15-02의 원칙대로 Java 클래스/리플렉션/파일/프로세스를 자동 노출하지 않고 호스트가 명시적으로 등록한 함수와 객체만 노출한다. 완료(2026-11-22): `js.embed`(`JsEngine`, 살아 있는 핸들 `JsObjectHandle/JsArrayHandle/JsFunctionHandle`, `JsHostFunction`, 위치가 있는 `JsScriptError`)와 값 변환·스레드·제한·큐·모듈·콘솔 규칙(engine.md 2절). Java 객체는 스크립트로 새지 않고 호스트가 등록한 함수만 부를 수 있다. 시험 `JsEngineBasicsTest` 13 · `JsEngineValuesTest` 12.
- [x] P26-03. 독립 모드의 전역 객체 범위를 정한다. ECMAScript 표준 내장 객체는 모두 제공하고 `window`, `document`, DOM, `fetch`, Storage 등 브라우저 전용 객체는 제공하지 않는다. `console`은 제공하여 훅으로 보낸다. 타이머(`setTimeout` 등), `TextEncoder`, `URL`, `structuredClone` 같은 호스트 API를 독립 모드에서 선택적으로 켤 수 있게 할지, 켠다면 이벤트 루프를 누가 돌리는지 결정하여 문서화한다. 완료(2026-11-22): 독립 모드 전역은 ES2015 내장 객체 전부와 `console`/`print` 이며 window/DOM/fetch/Storage 와 타이머는 없다. 타이머 등을 켜는 선택지는 만들지 않기로 결정했다(독립 엔진에는 이벤트 루프가 없고 호스트가 자기 함수를 등록해 자기 루프에서 `call`/`runJobs` 를 부른다; engine.md 2.4, 예제 `EngineExample`).
- [x] P26-04. `javax.script` 제공자를 구현한다. `ScriptEngineFactory`와 `ScriptEngine`(`AbstractScriptEngine` 상속 가능)을 만들고 엔진 JAR의 `META-INF/services/javax.script.ScriptEngineFactory`로 등록한다. `Compilable`(`CompiledScript`), `Invocable`(`invokeFunction`/`invokeMethod`/`getInterface`; `getInterface`는 `java.lang.reflect.Proxy`로 연결하되 P26-02의 노출 원칙을 지킴), `ScriptContext`의 ENGINE/GLOBAL 범위 `Bindings`와 JavaScript 전역의 연결 규칙, `Reader` 입력, `getWriter`/`getErrorWriter`와 `console.log`/`console.error` 출력의 연결, 파일 이름·줄·열이 있는 `ScriptException`, `ScriptEngine.FILENAME` 등 표준 키, 팩토리의 `getParameter`(`THREADING` 포함)와 `getMethodCallSyntax`/`getOutputStatement`/`getProgram`을 구현한다. 완료(2026-11-22): `js.script`(`JsScriptEngineFactory`, `JsScriptEngine`(Compilable, Invocable, Proxy 기반 `getInterface`), `JsCompiledScript`, `JsGlobalBindings`, 컨텍스트 Writer 연결 콘솔)와 엔진 JAR 의 서비스 파일 등록. ENGINE/GLOBAL 범위 규칙과 위치가 있는 `ScriptException`(engine.md 3절). 시험 `js.script` 20건.
- [x] P26-05. 엔진 이름 충돌과 기존 금지 규칙을 정리한다. JRE 6~7의 내장 Rhino와 JRE 8~14의 Nashorn이 `js`/`javascript`/`JavaScript`/`ECMAScript` 등의 이름과 MIME으로 등록되어 있어 `getEngineByName("javascript")`가 어느 엔진을 돌려줄지 보장되지 않는다. 이 엔진의 고유 이름(예: `swingwebpanel-js`)을 반드시 등록하고, 일반 이름/MIME/확장자의 등록 여부와 그 한계를 문서화한다. 시험은 반환된 엔진 클래스가 이 프로젝트의 것임을 확인하며 Rhino/Nashorn으로 평가된 결과를 합격으로 인정하지 않는다. P00-09와 `docs/ARCHITECTURE.md` 1.1절의 금지(다른 엔진과 `ScriptEngineManager`를 통한 내장 Rhino 우회 사용 금지)는 유지하되, 자체 엔진을 `javax.script` 제공자로 공개하는 것은 허용됨을 명시한다. `tools/sourcecheck`의 `javax.script` 금지 규칙은 제공자 구현 패키지와 해당 시험에만 예외를 두도록 고치고, 제품 코드의 `ScriptEngineManager` 사용 금지는 유지한다. 완료(2026-11-22): 팩터리는 고유 이름 `swingwebpanel-js`(와 `swingwebpanel-javascript`, 확장자 `swjs`, MIME `application/x-swingwebpanel-javascript`)만 등록하고 일반 이름은 JVM 옵션 `-Dswingwebpanel.js.genericNames=true` 로만 켠다(Rhino/Nashorn 사용자가 조용히 이 엔진을 받지 않게). `tools/sourcecheck` 는 `javax.script` 를 제공자 패키지와 `examples/**/script` 에서만 허용한다. 자체 엔진을 `javax.script` 제공자로 공개하는 것은 허용되며 다른 엔진 호출 금지는 유지한다(ARCHITECTURE 1.1). `ScriptEngineDiscoveryTest` 가 JRE 6 과 JRE 8(Nashorn)에서 일반 이름이 이 엔진이 아님을 확인한다.
- [x] P26-06. 브라우저 컴포넌트가 엔진 모듈의 공개 API만 사용하도록 정리한다. `SwingWebPanel` 사용자는 지금처럼 브라우저 모듈 하나에 의존하면 엔진이 함께 동작해야 하며, JavaScript 동작·성능·공개 API가 바뀌지 않아야 한다. Maven을 쓰지 않는 사용자를 위한 JAR 배포 형태(엔진 JAR과 브라우저 JAR, 둘을 합친 단일 JAR 제공 여부)를 정하고, 제품 JAR 이름을 검사하는 시험과 문서(P22-13)를 갱신한다. 완료(2026-11-22): 브라우저는 컴파일된 엔진 클래스의 공개 API 만 사용한다(컴파일러가 강제). JAR 세 개: `swingwebpanel.jar`(합친 단일 JAR, 기존 사용 방식 유지), `swingwebpanel-js.jar`(엔진만, 서비스 파일 포함), `swingwebpanel-browser.jar`(브라우저만, 엔진 JAR 필요). 시험 `EngineJarTest`, `BrowserJarsTest`, `JarContentTest`. 합친 JAR 이름은 P23 에서 다시 정한다.
- [x] P26-07. 검증한다. (1) 엔진 모듈만 클래스패스에 두고(AWT/Swing 미사용, `java.awt.headless=true`) ES6 회귀 시험 전체와 독립 API 시험을 JRE 6에서 통과한다. (2) `ScriptEngineManager`로 고유 이름을 조회하여 `eval`, `Bindings`, `Compilable`, `Invocable`, `getInterface`, `ScriptException` 위치, Writer 연결, 엔진 인스턴스 간 분리, 스레드 정책을 JRE 6과 Nashorn이 있는 JRE 8에서 확인하고 다른 엔진이 선택되지 않음을 검증한다. (3) 브라우저 모듈의 전체 회귀가 분리 전과 같은 통과/실패/건너뜀 수로 끝난다. (4) 엔진 모듈이 브라우저/AWT/Swing을 참조하지 않는지 도구나 빌드 단계로 자동 검사한다. README에 독립 엔진 사용법과 `javax.script` 예제를 추가하고 예제 코드를 작성한 뒤 P26을 완료 처리한다. 완료(2026-11-22): 엔진 단계(엔진 클래스만, headless) 648 통과, 엔진 JAR 하나만으로 645 통과/3 건너뜀(상수 풀 검사), 전체 회귀 3823 통과/0 실패/14 건너뜀(JDK 6u45, 조정자가 직접 재실행), JRE 8(Nashorn)에서 `js.script` 20건과 `javax.script` 예제 통과, 경계 자동 검사 3종(sourcecheck, 상수 풀 시험, 빈 클래스패스 컴파일), README 와 예제 `EngineExample`/`script.ScriptEngineExample`. 한계: JRE 8 에서 `DateTest.testRoundTrips`(1900 이전 시간대 데이터) 1건 실패, 엔진 단독을 JRE 7 이상에서 전체 실행하지 않음, 독립 모드에는 타이머 없음(engine.md 7절).

### P27. Java 호스트와 페이지 스크립트 간 메시지 통신(postMessage)

선행 작업: P15, P20-02, P20-09, P21, P23, P24, P26, P28-04, P29. 진행 순서는 P29 완료 직후이다. 산출물: Java → 페이지 `message` 이벤트 전달 API, 페이지 → Java 메시지 리스너 API, 페이지 안의 호스트 창 객체, 양방향 값 변환 규칙, 계약 문서·기능 표·예제와 시험.

2026-11-22 사용자 요청으로 추가했으며, 2026-11-26 사용자 지정 순서에 따라 ES2026 값 모델과 구조화 복제 규칙을 확정한 P29 다음으로 진행한다. `window.postMessage`(참고: MDN 한국어 문서 https://developer.mozilla.org/ko/docs/Web/API/Window/postMessage, 2026-04-15 수정본, 2026-11-22 조회. 규격은 HTML Standard "Web messaging" 절과 W3C Web Messaging)는 본래 팝업 창과 프레임 같은 창 사이의 통신을 위한 것이지만, 이 단계에서는 이 컴포넌트를 사용하는 Java 코드(호스트)를 페이지를 연 다른 창처럼 다루어 Java 코드와 페이지 스크립트가 같은 `message` 이벤트 관용구로 통신하게 한다. 페이지 안에 이미 있는 `postMessage`/`MessageChannel`/구조화 복제(P20-09, FEATURE_MATRIX WEB-08)를 재사용하고, 페이지·프레임·Worker 사이의 기존 동작은 바꾸지 않는다.

- [x] P27-01. 공개 API 계약을 `docs/API_CONTRACT.md` 5.22절에 확정한다. 기본안은 다음과 같다. (1) Java → 페이지: `SwingWebPanel.postMessage(Object message, String targetOrigin)`과 `postMessage(Object message)`(대상 오리진 `"*"`와 같음). (2) 페이지 → Java: 리스너 인터페이스 `org.duckdns.hjow.swingwebpanel.WebMessageListener`(`java.util.EventListener` 상속, 메서드 `messageReceived(WebMessageEvent e)`), 이벤트 클래스 `WebMessageEvent`(`java.util.EventObject` 상속, 원천은 `SwingWebPanel`), `SwingWebPanel`의 `addWebMessageListener`/`removeWebMessageListener`/`getWebMessageListeners`. (3) 페이지 안에서는 Java 호스트를 "호스트 창" 객체 하나로 나타낸다. 최상위 문서의 `window.opener`와 호스트가 보낸 `message` 이벤트의 `event.source`가 이 객체이므로(같은 페이지 안에서 `window.opener === event.source`), 팝업이 자신을 연 창과 통신하는 관용구(`window.opener.postMessage(data, targetOrigin)`, 받은 메시지에 `event.source.postMessage(reply, event.origin)`으로 답하기)를 그대로 쓸 수 있다. 호스트 창의 오리진은 상수 `SwingWebPanel.HOST_ORIGIN`(기본안 값 `"swingwebpanel://host"`, 웹 오리진과 겹치지 않는 값)으로 고정한다. 이름과 상수 값은 구현 중 조정할 수 있으나 계약 문서와 기능 표를 함께 갱신한다. 검토했으나 기본안에서 제외한 방식과 그 이유도 계약에 적는다: 페이지가 자기 `window`로 보낸 메시지를 Java가 엿듣는 방식(페이지 자신의 `message` 리스너에도 전달되고, 라이브러리가 작업 예약용으로 자신에게 보내는 메시지가 섞인다), `window.swingwebpanel` 같은 비표준 전역 객체(표준 관용구를 쓸 수 없고 페이지에 새 전역 이름이 생긴다). null 리스너와 중복 등록·제거는 P01-17과 같이 Swing의 일반 등록 단위 동작을 따른다. `postMessage`의 null 대상 오리진과 `"*"`·절대 URL 이외의 값(`"/"` 포함; 호스트에는 같은 오리진의 문서가 없다)은 `IllegalArgumentException`, 폐기 뒤 호출은 `IllegalStateException`으로 한다. 참조 규격의 판본(HTML Standard "Web messaging" 절)을 `tools/webfetch`로 다시 조회하여 기능 표에 고정한다. 완료(2026-11-26): 5.22 계약과 API-30 규격 판본을 확정했다.
- [x] P27-02. 양방향 값 변환 규칙을 정한다. Java → 페이지는 호출한 스레드에서 즉시 깊은 복사하여(호출 뒤 Java 객체를 바꿔도 전달할 값은 바뀌지 않는다) 구조화 복제 결과와 같은 중간 형태로 만들고, 받는 문서의 realm에서 새 값으로 만든다. 기본안: `null`→null, `Boolean`, `java.math.BigInteger`→BigInt(P28-04), 그 밖의 `Number`→number(double; `long`이 2^53을 넘으면 정밀도 손실), `String`/`CharSequence`/`Character`→string, 문자열 키의 `Map`→일반 객체(삽입 순서), `List`/`Collection`/`Object[]`와 `byte[]`를 뺀 기본형 배열→배열, `byte[]`→`ArrayBuffer`, `java.util.Date`→`Date`. 그 밖의 Java 객체, 문자열이 아닌 키, P26의 살아 있는 핸들과 호스트 함수(`JsHandle`, `JsHostFunction`, `JsValue`)는 `IllegalArgumentException`으로 거부하여 P15-02 원칙대로 Java 객체를 스크립트에 노출하지 않는다. 페이지 → Java는 보내는 쪽 realm에서 구조화 복제 알고리즘(P20-09, P28-04, P29)을 먼저 적용하고(함수, DOM 노드, Symbol 등은 보내는 스크립트에 `DataCloneError`) 문서 스레드에서 스크립트 객체 참조가 없는 Java 복사본으로 바꾼다. 기본안: undefined→P26의 `JsEngine.UNDEFINED`, null→`null`, boolean→`Boolean`, number→항상 `Double`(NaN/무한대/-0 유지), bigint→`java.math.BigInteger`, string→`String`, 배열→수정할 수 없는 `List<Object>`(빈 슬롯은 undefined), 일반 객체→삽입 순서를 지키는 수정할 수 없는 `Map<String,Object>`, `Date`→`java.util.Date`, `ArrayBuffer`(가변 길이 포함 현재 유효 바이트)와 모든 `TypedArray`(`BigInt64Array`/`BigUint64Array`/`Float16Array` 포함)/`DataView`→그 바이트의 `byte[]` 복사본(`SharedArrayBuffer`의 호스트 경계 허용/거부 정책은 P29-05와 일치시킴), `Map`/`Set`→순서를 지키는 수정할 수 없는 Java `Map`/`Set`, 원시값 래퍼 객체→그 원시값의 Java 값. 같은 객체를 여러 번 가리키면 같은 Java 객체로 유지한다. 순환 참조는 Java 컬렉션의 `equals`/`hashCode`/`toString`이 끝나지 않으므로 기본안에서 거부한다(Java → 페이지는 `IllegalArgumentException`, 페이지 → Java는 `DataCloneError`). 메시지 하나의 크기 상한(문자 수와 원소 수의 합)을 이름 있는 상수로 두고 초과 시 같은 오류로 거부한다. P26 `js.embed`의 변환 규칙(`docs/progress/engine.md` 2.2)과 같은 부분은 같게 하고, 다른 부분(살아 있는 핸들 대신 복사본, `byte[]`/`ArrayBuffer`, `Date`)은 계약에 표로 적는다.
  - [x] P27-02-a. Java 송신값을 렐름 없는 구조화 복제 데이터로 만든다. 입력 Map/Collection과 배열의 중첩, 별칭, byte[]·Date·BigInteger·수치 경계, 변경 뒤의 복사본 독립성과 허용하지 않는 형식·순환·크기 초과 오류를 Java 6에서 검증한다. 구현은 js.host.structured에 둔다.
  - [x] P27-02-b. 스크립트의 구조화 복제 데이터를 Java 수신값으로 바꾼다. 희소 배열, 객체·순서 있는 Map/Set, Date·래퍼, 모든 유효 뷰의 바이트 범위와 별칭을 검사한다. 함수·DOM·Symbol·순환·호스트에 허용되지 않는 공유 버퍼나 포트는 DataCloneError이고, 검증 실패에서는 전송한 ArrayBuffer를 분리하지 않는지 확인한다.
- [x] P27-03. Java → 페이지 전달을 구현한다. 메시지는 호출 시점에 스크립트를 실행하는 최상위 문서(새 이동의 실행 환경이 설치되었으면 확정 전이라도 그 문서, 아니면 확정된 문서)에 묶는다. `targetOrigin`이 `"*"`가 아니면 그 문서 오리진의 스킴/호스트/포트가 모두 같을 때만 전달하고 다르면 조용히 버린다(페이지가 이동한 뒤 데이터가 다른 사이트로 새는 것을 막는 웹 규칙과 같다). 전달은 그 문서의 작업 큐에 넣는 작업이며 호출 중에 동기 실행하지 않는다. 확정 전 문서의 작업은 P15-08-a의 보류 규칙을 따르고, Java가 보낸 순서를 지킨다. 이벤트는 `window`에서 발생하는 `MessageEvent`로 `data`(P27-02 변환 결과), `origin` = `HOST_ORIGIN`, `source` = 호스트 창, `ports` = 빈 배열, `lastEventId` = 빈 문자열, `isTrusted` = true이고 버블링·취소되지 않으며, `addEventListener('message', ...)`와 `onmessage` 모두로 받는다. 묶인 문서가 전달 전에 교체/폐기되면 메시지를 버리고 다음 페이지로 넘기지 않는다. 스크립트를 실행하지 않는 문서(JavaScript 비활성, `text/plain` 등)로 가는 메시지도 버린다. 하위 프레임과 Worker에는 직접 보내지 않는다(페이지가 중계하거나 P27-04의 `reply`를 쓴다). 메서드는 `void`이며 버린 메시지를 알리지 않으므로, 페이지가 준비되면 먼저 호스트에 알리는 관용구(예: `window.opener.postMessage({type: 'ready'}, '*')`를 받은 뒤 Java가 보냄)를 README와 Javadoc에 안내한다.
  - [x] P27-03-a. SwingWebPanel과 BrowserSession에서 호출 시점의 최상위 실행 환경을 잡고, 주소 검사 및 호출 스레드의 복사를 적용한다. 정확한 대상 오리진과 파싱 중·취소된 이동을 검증한다.
  - [x] P27-03-b. PageRuntime과 창 메시지 API가 문서 큐에서 신뢰 MessageEvent를 보낸다. onmessage와 리스너, source 정체성, 읽기 전용 호스트 창, 교체·비활성화 및 이전 큐의 폐기를 검증한다.
- [x] P27-04. 페이지 → Java 전달을 구현한다. 호스트 창 객체는 다른 오리진 창(P20-02의 `CrossOriginWindow`)과 같은 제한된 면만 가진다: `postMessage(message, targetOrigin [, transfer])`와 옵션 객체 형식 `postMessage(message, {targetOrigin, transfer})`, `closed`(페이지를 떠났거나 컴포넌트가 폐기되면 true), 아무 동작도 하지 않는 `close()`/`focus()`/`blur()`이며 그 밖의 속성 접근은 `SecurityError`이다. 호스트 창은 페이지마다 하나이며, 페이지가 `window.opener = null`로 끊어도 이후 호스트 메시지의 `event.source`로는 계속 받는다. 하위 프레임의 `opener`는 지금처럼 null이고, 프레임은 최상위 창을 거쳐(`top.opener.postMessage(...)`; `opener`는 다른 오리진에서도 읽을 수 있는 창 속성이다) 보낼 수 있으며 이벤트에는 보낸 프레임의 오리진과 출처 종류가 담긴다. Worker 전역에는 호스트 창이 없다. 대상 오리진이 `"*"` 또는 `HOST_ORIGIN`이면 전달하고, `"/"`(보낸 쪽과 같은 오리진이라는 뜻이므로 호스트와 맞지 않는다)와 그 밖의 유효한 URL은 조용히 버리며, URL로 해석할 수 없으면 `SyntaxError`(DOMException)이다. 전달 목록의 `ArrayBuffer`는 보내는 쪽에서 분리되고 `byte[]`로 전달되며, `MessagePort` 전달은 기본안에서 `DataCloneError`로 거부한다. `WebMessageEvent`에는 변환한 `getData()`, 보낸 문서의 직렬화된 오리진 `getOrigin()`(불투명이면 `"null"`), 보낸 시점에 고정한 `getDocumentUrl()`, 출처 종류 `getSourceKind()`(`DOCUMENT`/`FRAME`), 일련번호 `getSequence()`, 시각 `getTimestamp()`, 보낸 창에 답하는 `reply(Object message)`(대상 오리진은 이벤트의 오리진이며, 보낸 문서가 이미 떠났으면 버린다)를 둔다. 리스너가 없으면 메시지를 버리고 나중에 등록한 리스너를 위해 쌓아 두지 않는다.
  - [x] P27-04-a. WebMessageEvent와 WebMessageListener를 연결해 페이지 송신 데이터, 오리진·URL·시각·일련번호를 EDT에 전달한다. 실제 컴포넌트에서 준비 알림, 위치 및 옵션 인수, 전송과 오류를 검증한다.
  - [x] P27-04-b. reply를 원래 문서에 묶고, 같은 오리진·교차 오리진 프레임과 최상위 왕복 및 프레임 이동 뒤 폐기를 검증한다.
- [x] P27-05. 스레드·수명·보안 규칙을 구현한다. `postMessage`와 `reply`는 어느 스레드에서나 호출할 수 있고 검증·변환은 호출 스레드에서 하며, EDT나 문서 스레드를 기다리지 않으므로 `WebMessageListener` 안(EDT)에서 다시 보내도 교착하지 않는다. 리스너는 P24 콘솔 리스너와 같이 EDT에서 보낸 순서대로 호출하고, 리스너가 던진 예외는 다른 리스너와 스크립트 실행에 전파하지 않는다. 반복문 안의 대량 전송이 EDT 큐와 메모리를 고갈시키지 않도록 대기 이벤트 수의 상한(기본안: 콘솔과 같은 1000개)과 초과 시 정책(버리고 그 개수를 다음 이벤트나 콘솔 `HOST_ERROR`로 알림)을 정하며, 리스너가 느려도 스크립트 스레드는 막히지 않는다. 이동하면 이전 페이지의 호스트 창은 `closed`가 되고, 늦게 도착한 이전 페이지의 메시지와 이전 문서로 보낸 `reply`는 새 페이지로 가지 않는다. `setJavascriptEnabled(false)`이면 양방향 모두 메시지가 없다. `clean()`은 메시지 리스너를 유지하고(P01-15) 대기 중인 메시지는 버린다. `dispose()`는 메시지 리스너와 대기 메시지를 제거하며(P01-16의 제거 대상 표에 추가) 이후 `postMessage`와 리스너 등록은 `IllegalStateException`이다. `removeHyperlinkEvents()`는 메시지 리스너에 영향이 없다. `WebMessageEvent`와 호스트 창은 페이지와 컴포넌트를 약한 참조나 수명 토큰으로만 가리켜 GC를 막지 않는다(P21). 보안: 네트워크에서 불러온 어떤 페이지(와 그 안의 다른 오리진 프레임)도 호스트에 메시지를 보낼 수 있으므로 Java 쪽은 먼저 `getOrigin()`을 검사하고 받은 데이터의 형식을 검증해야 하며, Java가 보낼 때는 `"*"` 대신 정확한 대상 오리진을 쓰도록 README와 Javadoc에 적는다(MDN의 보안 권고와 같다).
  - [x] P27-05-a. 문서 작업과 마이크로태스크 이후 EDT에 통지한다. 리스너 예외·임계 수·총 대기 데이터의 상한과 HOST_ERROR 알림을 실제 부하 시험으로 확인한다.
  - [x] P27-05-b. 이동·JavaScript 비활성화·clean·dispose 및 폐기된 문서의 응답 수명을 검증한다. 보관한 이벤트나 호스트 창이 실행 환경과 컴포넌트 수거를 막지 않는지 확인한다.
- [x] P27-06. 실제 `SwingWebPanel` 페이지로 검증하고 문서화한다. 서로 다른 오리진의 로컬 HTTP 시험 서버와 classpath 페이지로 다음을 JRE 6에서 검증한다: 왕복(Java → 페이지 → `event.source.postMessage(reply, event.origin)` → Java), 페이지가 먼저 보내는 준비 알림과 파싱 중 전송, `window.opener === event.source`, 양방향의 대상 오리진(`"*"`, 일치, 불일치, `"/"`, 잘못된 값), 값 변환 표 전체와 거부 사례(함수, DOM 노드, 순환, 크기 초과, 지원하지 않는 Java 형식), `ArrayBuffer` 전달과 분리, 클릭 처리기 안에서 보낸 메시지가 그 처리기와 마이크로태스크 뒤에 도착하는 순서, 하위 프레임(같은/다른 오리진)의 전송과 `reply`, Worker에 호스트 창이 없음, 이동 경쟁(이전 페이지의 늦은 메시지와 `reply`를 버림, `closed`), JavaScript 비활성, clean/dispose 전후, 리스너가 EDT에서 호출됨, 리스너 예외 격리, 대량 전송 상한, 폐기 뒤 수거(누수 시험). 기존 페이지 사이 메시징 시험(`MessagingApiTest`, `js.worker.*`, 프레임 시험)이 그대로 통과하는지도 확인한다. `docs/API_CONTRACT.md`(2절 표, 5.13/5.14 표, 5.22절, 10절 사례), `docs/FEATURE_MATRIX.md`(API-30 행, WEB-08/EVT-06 제약), `docs/ARCHITECTURE.md`, README, 예제(`MessageExample`)를 갱신한 뒤 P27을 완료 처리한다. 완료(2026-11-26): JDK 6u45 전체 회귀에서 엔진 891건, 브라우저 3,757건 통과, 실패 0건, 선택 환경 시험 14건 건너뜀. 최신 배포 JAR에서 `MessageExample --smoke` 통과.

### P28. ES2016~ES2022 언어 확장과 게임 페이지 구동

선행 작업: P13, P14, P15, P20-08, P23, P24, P26. `P28-06~09`는 사용자가 지정한 순서에 따라 P29와 P27 완료 뒤 진행한다. 산출물: ES2016~ES2022 언어 문법과 실행 의미, BigInt, 추가 내장 객체, 게임이 쓰는 부족한 웹 API, 큰 스크립트의 실행 성능 측정과 개선, Netstorm 게임 페이지 구동 기록.

2026-11-24 사용자 요청으로 추가했다. 사용자가 이 프로젝트로 웹 게임(NetStorm 웹 클론의 webpack 번들)을 띄우려고 만든 별도 프로젝트 `H:\Workspace\eclipse photon\NetstormJava`(Java 7 대상, `setPage("classpath://www/index.html")`)에서 번들 첫 부분의 스크립트 오류 `classpath://www/dist/netstorm.bundle.js:1:782 Uncaught Invalid or unexpected token`이 났다. 원인은 번들이 ES2022 문법(클래스 비공개 메서드 `#e`)을 변환 없이 그대로 쓰는데 당시 엔진이 ES2015(와 일부 확장)만 읽었기 때문이다. 번들은 이 밖에도 `?.`, `??`, 클래스 필드, `async`/`await`, BigInt 등을 많이 쓴다. 점검 내용과 판정 근거는 `docs/progress/netstorm.md`에 있다. (2026-11-25 목표 상향 갱신) 상단 "목표 - 지원 기능"의 JavaScript 목표가 ES6에서 **ES2026(및 이전 버전 ES 호환)**으로 상향됨에 따라, `P28-01~05`에서 구현한 ES2016~ES2022 기능은 더 이상 부가 확장이 아니라 프로젝트 필수 규격 범위의 2차 달성 단계가 되었다. ES2016~ES2022의 미완 잔여 항목과 ES2023~ES2026 규격 및 이전 ES 하위 호환은 아래 **`P29`에서 먼저 완성**하며, 그 뒤 `P28-06`(부족한 웹 API) → `P28-07`(완성된 ES2026 실행기 기준 성능 측정·최적화) → `P28-08`(게임 구동 검증) → `P28-09`(문서 정리) 순서로 마무리한다. 게임 자산(원작 자료, 글꼴, 음악)은 이 저장소의 시험 자료로 복사하지 않는다. 게임 구동 확인은 외부 프로젝트 경로를 지정하여 실행한다. 제품은 계속 JRE 6에서 동작해야 하므로 JDK 6u45와 샘플의 실행 조건인 JDK 7u80(`C:\Program Files\Java\jdk1.7.0_80`) 모두에서 검증한다.

- [x] P28-01. 기준 판본과 대상 목록을 확정한다. ECMA-262 제13판(ECMAScript 2022)을 이 단계의 기준 판본으로 하고, `tools/webfetch`로 URL·판본·조회 날짜를 기능 표에 고정한다. ES2016~ES2022의 문법·실행 의미·내장 객체를 기능 표 7.5절에 `ESX-*` 행으로 나누어 적고, 각 행에 NetstormJava 번들의 사용 여부를 표시한다. ES2023 이후 기능은 대상 밖 확장 목록에 기록한다. 2026-11-24 점검에서 실제와 다르게 나온 두 곳을 바로잡는다. 기능 표 ES-EXPR 행의 `**`는 엔진에서 구문 오류이다(7.5절로 옮김). 정규식 이름 있는 그룹은 파서만 받고 `exec()` 결과에 `groups`가 없으며 `$<name>` 치환도 없다. 완료(2026-11-25): 저장소의 `docs/es2022` 사본과 TC39 보조 스냅샷을 대조하여 `docs/FEATURE_MATRIX.md` 0절과 7.5절, `docs/progress/netstorm.md` 8절에 공식 판본 URL(접근 제한 포함), 판본별 대상 행, 게임 사용 횟수, ES2023 이후 제외 목록을 기록했다.
- [x] P28-02. 렉서와 파서에 ES2016~ES2022 문법을 추가한다. 대상은 `**`/`**=`, async 함수·화살표·메서드·제너레이터와 `await`(문맥 예약어, 모듈 최상위 `await` 포함), `for await`, 객체 spread/rest, optional catch binding, BigInt 리터럴(모든 진법), 숫자 구분자 `_`이다. `?.`(프로퍼티·계산된 키·호출과 단락 범위), `??`(괄호 없이 `||`/`&&`와 섞으면 SyntaxError), `||=`/`&&=`/`??=`도 포함한다. 클래스 public/private/static 필드, private 메서드·접근자, static 블록, `#x in obj`, `import.meta`, 동적 `import()`도 추가한다. 중복되거나 선언되지 않은 private 이름, `delete this.#x`, 필드 초기화 식 안의 `arguments`, async 함수 안의 `await` 식별자 같은 조기 오류도 처리한다. 구현: `js.parser.*`, `js.ast.*`. 완료 조건: 문법별 성공 사례와 조기 오류 사례의 파서 시험이 통과한다. NetstormJava의 번들(약 327만 자)과 `debug.html`이 불러오는 모듈 소스도 구문 오류 없이 파싱되어야 한다. 완료(2026-11-25): 하위 a~f 모두 구현했다. JRE 6 parser 40 passed/0 failed이며 `tools/netstormparse`가 현재 번들 3,283,377 UTF-16 문자, inline module 1개, 원본 모듈 1,059개, static import 2,486건을 구문 오류 0·missing 0으로 확인했다. 실행 의미는 P28-03~05의 후속 대상이다.
  - [x] P28-02-a. 토큰·숫자·연산자 문법을 추가한다. 입력: `2 ** 3 ** 2`, `2 ** -2`, `-2 ** 2`(오류), `**=`, `1_000`, `0xCA_FE`, `123n`/`0xffn`; 기대: 오른쪽 결합·단항 피연산자 제한, 숫자 구분자의 조기 오류, 모든 BigInt 진법 토큰; 구현: `parser/Lexer.java`, `parser/Token.java`, `ast/Op.java`; 완료 조건: Lexer/표현식 파서 시험 JRE 6 통과. 완료(2026-11-25): BigInt는 실행기의 `JsValue` 변환 전인 파서 AST에서 `BigInteger`로 보존하고, JRE 6 focused parser 39 passed/0 failed.
  - [x] P28-02-b. 논리·선택 문법을 추가한다. 입력: `a ?? b`, `a?.b.c?.[x]?.()`, `??=`/`&&=`/`||=`, `a ?? b || c`(오류), `a?.3:0`; 기대: optional chain 범위 보존, nullish와 `&&`/`||` 혼합 오류, 숫자 프로퍼티 오인식 방지; 구현: `ExpressionParser.java`, `ast/Node.java`, `ast/NodeType.java`; 완료 조건: 성공 AST와 실패 위치 시험 통과. 완료(2026-11-25): `OPTIONAL_CHAIN` 범위와 선택적 호출/접근 AST, nullish/논리 대입, 혼합 조기 오류를 구현했고 parser 39 passed/0 failed.
  - [x] P28-02-c. async 문법을 추가한다. 입력: async 함수·화살표·메서드·제너레이터, `await`, 모듈 최상위 `await`, `for await`, 줄바꿈 제한과 async 매개변수의 `await`; 기대: 문맥별 await, 줄바꿈 뒤 일반 식별자, 조기 오류; 구현: `FunctionInfo.java`, `Parser.java`, `ExpressionParser.java`; 완료 조건: Script/Module/early-error 시험 통과. 완료(2026-11-25): `FunctionInfo.async`, `AWAIT`, `for-await`, async 함수/메서드/화살표/제너레이터와 module top-level await를 파서 AST에 보존하고 parser 39 passed/0 failed.
  - [x] P28-02-d. 객체·catch·import 문법을 추가한다. 입력: `{...x}`, `({...x} = y)`, `const {...rest} = x`, `catch {}`, `import.meta`, `import(x, y)`(오류); 기대: object rest가 마지막, duplicate proto와 별개, 빈 catch, 동적 import 인수 검증; 구현: `ExpressionParser.java`, `Parser.java`, `ast/NodeType.java`; 완료 조건: 관련 파서·모듈 시험 통과. 완료(2026-11-25): object spread/rest, binding 없는 catch, `IMPORT_CALL`/`IMPORT_META`, `export * as ns`와 정적/동적 import 라우팅을 구현했고 parser 39 passed/0 failed.
  - [x] P28-02-e. 클래스 요소 문법을 추가한다. 입력: public/private/static field, computed field, private method/get/set, static block, `#x in obj`, 초기화 식의 `arguments` 오류; 기대: 중복/미선언 private name과 `delete this.#x` 조기 오류, static block AST; 구현: `ExpressionParser.java`, `ast/NodeType.java`, `ast/Op.java`; 완료 조건: 클래스·조기 오류 시험 통과. 완료(2026-11-25): private 토큰/환경, public-private-static-computed field, private 메서드·getter/setter, static block, `#x in`, forward/nested 참조, 중복·미선언·delete·arguments 조기 오류를 구현했고 parser 40 passed/0 failed.
  - [x] P28-02-f. Netstorm 파싱과 문서화를 검증한다. 입력: `H:\Workspace\git\NetstormReborn\webpj\www\dist\netstorm.bundle.js` 와 `debug.html`이 불러오는 `webpj\www` 모듈 전체; 기대: 구문 오류 0(실행 의미 실패는 P28-03 이후 대상); 구현: 파서 시험/도구 경로, `docs/progress/netstorm.md`; 완료 조건: JRE 6 파서 시험과 외부 모듈 1,057개 파싱 기록. 이 하위 항목과 a~e가 모두 끝나면 P28-02 상위 항목을 체크한다. 완료(2026-11-25): `tools/netstormparse`를 JDK 6u45로 실행했다. 현재 외부 트리는 2026-11-24 계획 당시보다 두 파일이 늘어 1,059개 모듈이며 번들 3,283,377 문자, inline module 1, static import 2,486건이다. syntax-errors 0, missing-modules 0. P28-02 실행 중 발견한 단항 위치의 await와 async function IIFE, `/d` 플래그 어휘 검사를 고쳤다.
- [x] P28-03. 실행 의미를 구현한다. async 함수와 `await`는 P13-09의 제너레이터처럼 Java 스레드 없이 중단 지점을 보관하는 방식으로 구현하고, 재개는 Promise 작업 큐로 한다. `await`의 마이크로태스크 순서는 기준 판본(ES2022의 await 최적화 포함)을 따른다. 다음 의미도 구현한다.
  - async 제너레이터와 요청 큐, `for await`와 AsyncFromSyncIterator.
  - 객체 spread/rest(CopyDataProperties).
  - optional chaining, nullish, 논리 대입의 단락 평가. 논리 대입은 단락되면 대입하지 않는다.
  - 클래스 필드의 정의 순서. 기반 클래스는 생성 직후, 파생 클래스는 `super()` 반환 직후에 정의한다.
  - PrivateEnvironment와 brand 검사(위반하면 TypeError), static 블록.
  - 동적 `import()`를 브라우저 모듈 로더(P15-04-c)에 연결한다.

  페이지 이동·폐기·JavaScript 비활성화 뒤에는 대기 중인 async 재개가 실행되지 않게 한다(P15-07, P21). 구현: `js.interp.*`, `js.host.*`. 완료 조건: 평가 순서, 예외, 마이크로태스크 순서를 확인하는 실행 시험이 통과한다. 완료(2026-11-25): a~f 구현·집중 시험이 통과했고 전체 엔진 675/0, 브라우저 3,688/0(선택 12), sourcecheck 0 위반이다. 실제 Netstorm 게임 실행과 BigInt 값 의미는 P28-04/08에 남는다.
  - [x] P28-03-a. P28-02의 일반 실행 의미를 연결한다. 입력: 우결합 `**`/`**=`, 배열·호출 spread, 객체 spread/rest(CopyDataProperties), optional member/call chain, `??`, `&&=`/`||=`/`??=`; 기대: 평가 횟수·getter·단락·짧은 멈춤, 문자열/symbol 키 열거와 setter 순서, 대입 대상은 한 번만 평가; 구현: `interp/Expressions.java`, `interp/Patterns.java`, `interp/Interpreter.java`; 완료 조건: 값·부작용·오류 사례의 JRE 6 시험 통과. 완료(2026-11-25): optional chain 내부 신호, Number 지수, CopyDataProperties/rest의 symbol·getter 순서, `??`, 논리 대입의 단락/단일 참조를 구현했고 `ModernExpressionTest` 6 passed.
  - [x] P28-03-b. 클래스 필드와 private 의미를 연결한다. 입력: instance/static/public/private/computed field, private method/get/set, getter/setter pair, `#x in obj`, `delete this.#x`, class static block, base/derived 초기화 순서; 기대: field 정의 순서와 `super()` 뒤 초기화, private brand 검사, static block return/await 제한, 객체별 격리; 구현: `interp/Classes.java`, `interp/ScriptFunction.java`, `Interpreter.java`; 완료 조건: 클래스 값·초기화·brand 오류의 JRE 6 시험 통과. 완료(2026-11-25): WeakHashMap private 슬롯과 class brand, field 초기화, static block, private method/accessor/reference/in 연산을 구현했고 `ModernClassTest` 4 passed.
  - [x] P28-03-c. async 함수와 `await` 실행을 구현한다. 입력: async 함수/화살표/메서드, fulfilled/rejected promise, thenable, throw/return, 중첩 await; 기대: Promise 반환, ES2022 PromiseResolve 순서, 동기 실행 후 첫 작업 큐 재개, Java 스레드 추가 없음. 모듈 최상위 await는 e에서 연결한다; 구현: `interp/AsyncFunction.java`, `Expressions.java`, `ScriptFunction.java`, `builtins/meta/Promise*.java`; 완료 조건: microtask 순서·resolve/reject·스택·정지 시험 통과. 완료(2026-11-25): GenState 재진입 기반 AsyncFunction, AwaitSignal, PromiseInterop, rejection/thenable/constructor 제한을 구현했고 ModernAsyncTest 5 passed.
  - [x] P28-03-d. async generator와 비동기 반복을 구현한다. 입력: `async function*`, `yield`/`yield*`/`await`, `next`/`return`/`throw` 직렬 요청, sync/async iterable의 `for await`, 조기 break의 iterator close; 기대: 요청 큐 순서, AsyncFromSyncIterator, rejection 전파와 close; 구현: `interp/AsyncGeneratorObject.java`, `Statements.java`, `AsyncIteratorHelper.java`; 완료 조건: 비동기 반복의 값·오류·정리 시험 통과. 완료(2026-11-25): AsyncGenerator request queue, Promise yield/await 재개, async generator prototype, Symbol.asyncIterator, AsyncFromSyncIterator, async/sync yield*와 throw/close 전달, for-await 단계/close를 구현했고 ModernAsyncIteratorTest 6 passed.
  - [x] P28-03-e. 동적 import와 비동기 모듈 평가를 연결한다. 입력: `import(specifier)`의 Promise, string coercion과 SyntaxError, 순환/중복 모듈, 성공/실패, module-only `import.meta`, 모듈 최상위 `await`; 기대: Script/Module 모두에서 Promise 로 반환하고 기존 `ModuleRecord` 그래프를 공유, 늦은 완료와 수명 토큰을 지킴; 구현: `interp/ModuleRecord.java`, `Expressions.java`, browser `js.host.PageScripts` 연결; 완료 조건: engine 독립 모듈과 실제 browser 요청/취소 시험 통과. 완료(2026-11-25): ModuleAsyncEvaluation/ModuleGraph.evaluateAsync, Promise dynamic import, import.meta.url, TLA 의존성 순서·중복·cycle을 구현했고 engine 4, browser ModuleScript 6 passed.
  - [x] P28-03-f. P28-03 수명과 통합을 검증한다. 입력: await·import가 대기 중인 페이지 이동/clean/dispose/JavaScript 비활성화, 실행 제한 초과, Promise rejection 관찰, 이벤트 루프 작업 순서; 기대: 오래된 문서 작업은 새 DOM·새 realm을 바꾸지 않고 강한 참조를 남기지 않음; 구현: `js.host.*`, `JsRealm`, 관련 수명 시험; 완료 조건: a~e 시험·엔진/브라우저 회귀·Netstorm 실행 전 smoke까지 통과하고 P28-03 상위 항목 체크. 완료(2026-11-25): `PageDisposalTest`가 requestDisposal 전에 queued await continuation이 DOM/global을 바꾸지 않음을 확인했고, ModernAsync limit가 await 뒤 단계 제한을 다시 적용함을 확인했다. 전체 엔진 675/0, 브라우저 3,688/0/12 skipped, sourcecheck 0, netstormparse syntax 0. 실제 게임 실행은 BigInt(P28-04)와 P28-08로 넘긴다.
- [x] P28-04. BigInt를 구현한다. 다음을 포함한다.
  - 원시 자료형(`typeof`가 `"bigint"`, `JsType`에 새 종류)과 래퍼 객체.
  - 산술·비트·시프트·비교·동등 연산, Number와 섞으면 TypeError, ToBigInt/ToNumeric.
  - `BigInt()`(생성자로 부르면 TypeError), `BigInt.asIntN/asUintN`, `toString(radix)`.
  - `BigInt64Array`/`BigUint64Array`, `DataView`의 `get/setBigInt64`·`get/setBigUint64`.
  - `JSON.stringify`의 TypeError, 구조화 복제(P20-09).
  - `js.embed`/`javax.script`의 Java 값 변환(`java.math.BigInteger`).

  번들이 BigInt 리터럴 129곳, `asIntN`/`asUintN` 127곳, `get/setBigUint64` 28곳을 쓰므로 게임 구동에 필수이다. 게임 쪽에서 하위 판본으로 트랜스파일해도 BigInt는 없앨 수 없다. 구현: `js.*`, `js.builtins.*`, `js.embed`. 완료 조건: 연산, 변환, 타입 배열, DataView 시험이 통과한다. 완료(2026-11-25): P28-04-a~d에서 원시값/연산/래퍼, BigInt64Array/BigUint64Array/DataView, JSON/구조화 복제/Java 경계와 문서를 구현했다. JRE 6u45 엔진 684/0, 브라우저 3,687/1/12(시간 의존 기존 시험 한 건이 전체에서 실패했고 `MetaRefresh`와 Web Audio 시험 각각 단독 재실행 통과), sourcecheck 0/1,964, Netstorm syntax/missing 0이다.
  - [x] P28-04-a. BigInt 원시값·연산·래퍼와 `BigInt` 내장 객체를 구현한다. 입력: 진법 변환, 산술/비트/시프트/비교/갱신 연산, Number 혼합, `asIntN/asUintN`, `new BigInt`, radix 문자열; 기대: ES2022 TypeError/RangeError/SyntaxError와 2의 보수 결과; 구현: `JsBigInt`, `Ops`, `Expressions`, `BigIntLib`; 완료 조건: BigInt 의미 시험과 전체 엔진 회귀 JRE 6 통과. 완료(2026-11-25): 원시 형식과 typeof, ToNumeric/ToBigInt, 산술·비트·정확한 Number 비교, 래퍼·toString/valueOf·asIntN/asUintN, 생성자 금지를 구현했고 `BigIntCoreTest` 4건과 핵심 속성 표 4건이 통과한다.
  - [x] P28-04-b. `BigInt64Array`/`BigUint64Array`와 DataView BigInt 접근자를 구현한다. 입력: 생성/복사/인덱스 읽기·쓰기, 엔디언, ToBigInt 변환, 다른 형식화 배열과 혼합, 정렬; 기대: 64비트 2의 보수와 Number/BigInt 변환 오류; 구현: `builtins.typed.*`; 완료 조건: typed-array/DataView 시험과 기존 9종 회귀 JRE 6 통과. 완료(2026-11-25): ElementType 두 종류와 JsValue 기반 원소 접근, 형식별 ToNumber/ToBigInt, copy/sort/fill/set/iterator, DataView get/setBigInt64/get/setBigUint64 를 구현했다. BigIntTypedArrayTest 4건과 형식화 배열 전체 86건이 통과한다.
  - [x] P28-04-c. JSON, 구조화 복제와 Java 경계의 BigInt를 연결한다. 입력: BigInt JSON 오류, wrapper toJSON, structured clone, Java `BigInteger` 왕복과 Java Script API; 기대: 복사된 정확한 값, JSON TypeError, 임의 Java 객체 비노출; 구현: `JsonBuiltins`, `StructuredClone`, `embed.JavaValues`, `js.script`; 완료 조건: 관련 엔진/브라우저 시험 JRE 6 통과. 완료(2026-11-25): JSON 원시/래퍼/배열의 TypeError와 replacer/toJSON 변환을 연결했고, 구조화 복제는 원시 BigInt·래퍼·BigInt 형식화 배열과 공유 버퍼를 정확히 복사한다. `java.math.BigInteger`는 Java→script BigInt, script→Java BigInteger, `javax.script` eval/binding 양방향으로 변환되며 관련 시험 5+11+14+16건이 통과한다.
  - [x] P28-04-d. P28-04 전체를 대조·검증·문서화한다. 입력: a~c의 시험과 Netstorm 번들의 BigInt 사용; 기대: 기능 표의 `ESX-BIGINT` 검증 완료와 실행 제한/지원 차이 기록; 구현: `docs/*`; 완료 조건: 전체 엔진/브라우저 회귀, sourcecheck, 외부 번들 구문 검사와 P28-04 기록 통과. 완료(2026-11-25): 기능 표·README·Netstorm 인계 문서를 갱신했고 BigInt 연산/typed array/DataView/JSON/clone/Java Scripting API 집중 시험이 통과했다. 두 전체 브라우저 실행에서는 서로 다른 기존 시간 의존 시험(MetaRefresh, Web Audio 스레드 종료)이 한 건씩 실패했으며 둘 다 즉시 단독 통과했다. Netstorm 번들 실행은 P28-08에서 계속한다.
- [x] P28-05. ES2016~ES2022 내장 객체를 추가한다. 대상은 다음과 같다.
  - [x] P28-05-a. Object/Array/String/Symbol/Promise/Error/TypedArray의 ES2017~ES2022 내장 메서드와 Error cause/AggregateError를 구현한다. 완료(2026-11-25): `Object.entries/values/fromEntries/getOwnPropertyDescriptors/hasOwn`, `Array.flat/flatMap/at`, String `at/replaceAll/matchAll` 표면, `%TypedArray%.at`, `Promise.allSettled/any/finally`, `Symbol.description`/`Symbol.matchAll`, Error `cause`, `AggregateError` 를 설치했다. `Es2022BuiltinsTest` 6건이 JDK 6u45 에서 통과한다. `String.matchAll` 과 RegExp 프로토콜 자체는 P28-05-b에서 연결한다.
  - [x] P28-05-b. 정규식 확장을 완성한다. 완료(2026-11-25): `groups`, `$<name>`, positive/negative lookbehind, `/d`/`hasIndices`/`indices`, `RegExp.prototype[Symbol.matchAll]`, Unicode 13.0 `General_Category`/`Script`/`Script_Extensions`와 이진 속성 escape 를 구현했다. `tools/unicodegen` 이 공식 Unicode 13.0 UCD 파일에서 `UnicodePropertyData.java` 를 만든다. 사용자 결정으로 Emoji 13 속성은 JAR 용량 때문에 생성하지 않고 `EXC-15`로 기록한다.
  - [x] P28-05-c. WeakRef/FinalizationRegistry와 ES2019 안정 정렬을 구현한다. 완료(2026-11-25): Java `WeakReference`/`ReferenceQueue`, realm 작업 큐의 cleanup 콜백, 현재 작업의 `deref` KeepDuringJob, unregister/token 의미와 GC 회수 시험을 추가했다. Array sort 는 기존 안정 병합 정렬을 ES2019 의미로 확인했다.
  - `Object.entries/values/getOwnPropertyDescriptors/fromEntries/hasOwn`.
  - `Array.prototype.flat/flatMap/at`, `%TypedArray%.prototype.at`.
  - `String.prototype.at/replaceAll/matchAll`과 `RegExp.prototype[@@matchAll]`.
  - `Promise.prototype.finally`, `Promise.allSettled/any`, `AggregateError`.
  - `Symbol.prototype.description`, `Symbol.asyncIterator`.
  - `WeakRef`와 `FinalizationRegistry`(Java `WeakReference`/`ReferenceQueue` 사용). `deref` 결과는 현재 작업이 끝날 때까지 유지하고, 정리 콜백은 작업으로 예약하며 페이지 수명을 넘지 않게 한다.
  - Error의 `cause` 옵션.
  - 정규식: 이름 있는 그룹의 결과(`groups`, `$<name>`), 후방 탐색 `(?<=`/`(?<!`, 유니코드 속성 이스케이프 `\p{}`, `d` 플래그(`hasIndices`, `indices`). `\p{}`의 속성 표는 `tools/` 도구로 UCD에서 생성하고 판본을 기록한다.
  - ES2019의 안정 정렬을 확인한다.

  구현: `js.builtins.*`, `js.regexp.*`. 완료 조건: P14-09와 같이 메서드별 이름·인수 개수·프로퍼티 속성과 동작 시험이 통과한다. 완료(2026-11-25): P28 집중 `Es2022BuiltinsTest`/`Es2022RegExpTest` 15건, 기존 RegExp 회귀 35건, WeakRef GC 시험 3회 연속, 엔진 전체 699/0, 브라우저와 엔진 전체 회귀는 `docs/PROGRESS.md` 에 기록한 결과로 검증했다.
- [x] P28-06. 게임이 쓰는데 빠진 웹 API를 구현한다.
  1. `addEventListener`의 `signal` 옵션(DOM Standard). 이미 중단된 신호이면 등록하지 않고, 중단되면 리스너를 지운다. 게임은 모든 입력·크기 리스너를 이 방식으로 등록하고 정리한다.
  2. `fetch` 응답의 `body`(`ReadableStream`과 기본 리더의 `getReader/read/cancel/releaseLock`, Streams Standard 판본 기록). 게임은 `getReader`가 없으면 `arrayBuffer()`로 대신 읽으므로 구동이 막히지는 않는다. 다만 적재 진행률이 덜 세밀해진다.
  3. `navigator.clipboard.readText/writeText`(Clipboard API). 보안 문맥과 사용자 활성화 조건을 정하고, P11-08의 시스템 클립보드 연결을 재사용한다.
  4. `URL.createObjectURL/revokeObjectURL`과 `blob:` 주소 처리. 2026-11-26 사용자 결정에 따른 P01-12의 지원 범위를 적용한다. 최상위 문서·프레임 이동, 리소스, Fetch/XHR 및 다운로드에서 조회를 연결한다. 같은 오리진에서 읽은 바이트, File API가 정하는 접근 범위, 해제된 URL의 실패 및 Netstorm 화면 저장 다운로드를 검증한다.

  - [x] P28-06-a. 입력: DOM·Window에서 중단 전후의 `signal`, 중복 등록, `once`와 수동 제거. 기대: 이미 중단됐으면 건너뛰며 중단 알고리즘이 `abort` 이벤트 전에 해당 등록만 제거. 구현: `EventTarget`, `DomInterfaces`, `AbortSignal`. 완료 조건: 실제 페이지와 기존 DOM·Worker·Fetch 시험 통과. 완료(2026-11-26): JDK 6u45 실제 페이지 2건을 포함한 66건 통과.
  - [x] P28-06-b1. 입력: 청크, 읽기 대기, 닫기·오류·취소·잠금 해제, `for await`와 `Array.fromAsync`. 기대: 같은 청크를 순서대로 전달하고 async iterator 종료 시 리더를 해제. 구현: `js.host.web`의 스트림과 기본 리더. 완료 조건: Streams Standard 판본 및 정상·오류·취소 사례 검증. 완료(2026-11-26): JDK 6u45 스트림 시험 4건 및 인접 회귀 31건 통과.
  - [x] P28-06-b2. 입력: Fetch 응답, `clone`, `bodyUsed`, null body, 취소 및 HTTP의 지연 청크. 기대: 공통 바디 상태와 조각별 읽기, 기존 `arrayBuffer()`·텍스트·JSON 소비 동작 유지. 구현: `FetchApi`, `PageWebRequests`, 공통 요청 계층. 완료 조건: 클래스패스와 로컬 HTTP 페이지에서 스트림·일괄 소비를 검증. 완료(2026-11-26): b2-a·b2-b 검증을 완료했다.
    - [x] P28-06-b2-a. 입력: 생성자·클래스패스·일괄 수신 응답의 본문, null body, 잠금과 읽기·복제. 기대: 일관된 ReadableStream과 `bodyUsed`, 바이트의 복제 격리. 구현: `FetchApi`, `BodyApi`, `ReadableStreams`. 완료 조건: Fetch 집중 시험 및 클래스패스 페이지 통과. 완료(2026-11-26): JDK 6u45 Fetch·스트림·실제 페이지 시험 31건 통과.
    - [x] P28-06-b2-b. 입력: 헤더와 청크 사이에 대기하는 HTTP 서버, 응답 취소·오류·복제와 캐시. 기대: 전체 본문 전에 응답 헤더와 첫 청크 도착, 보안·캐시 규칙 적용, 읽기 순서와 취소 보존. 구현: `PageWebRequests`, `FetchApi`, `HttpFetcher`와 캐시. 완료 조건: 로컬 HTTP 시간차 시험과 웹 요청·EventSource 회귀 통과. 완료(2026-11-26): Java 6u45 HTTP·Fetch·캐시 및 EventSource 인접 회귀 79건 통과.
  - [x] P28-06-c. 입력: 신뢰 입력의 읽기·쓰기, 활성화 없는 호출, 비보안 문맥, 클립보드가 비어 있거나 사용할 수 없는 환경. 기대: `navigator.clipboard`의 보안 문맥 처리 및 Promise 결과. 구현: `WindowGlobals`, 페이지 입력 및 P11-08 클립보드 연결. 완료 조건: 실제 페이지 입력과 제어 가능한 클립보드 시험 통과. 완료(2026-11-26): 실제 classpath·HTTP Window 4건과 인접 회귀 29건을 JDK 6u45에서 확인했다.
  - [x] P28-06-d1. 입력: Blob의 객체 URL 생성·해제, 캐시와 문서 수명, 쿼리·프래그먼트, 같은·다른 오리진. 기대: 등록된 동일 객체의 바이트와 생성자 오리진을 File API에 따라 처리. 구현: `UrlApi`, `ResourceFetcher`, 문서와 세션 수명. 완료 조건: 브라우저 내부 조회, 취소, 접근이 끝난 뒤의 정리 시험 통과. 완료(2026-11-26): URL 바인딩·저장소·리소스 계층 및 인접 회귀 58건 통과.
  - [x] P28-06-d2. 입력: Java `setPage`, 링크·프레임·리소스·Fetch/XHR 및 화면 저장 다운로드에서 `blob:` 사용. 기대: 유효한 URL과 해제한 URL을 각 요청의 계약대로 처리하며, 시작된 다운로드는 캡처한 내용을 저장. 구현: 페이지·프레임 이동, 공통 리소스·웹 요청 및 다운로드 계층. 완료 조건: 실제 페이지의 요청 종류별 통합 시험 통과.
    - [x] P28-06-d2-a. 입력: Fetch/XHR, 스크립트·스타일·이미지·오디오·워커의 객체 URL. 기대: 호출 환경의 오리진으로 유효한 로컬 바이트를 읽고 해제된 주소·다른 오리진은 실패. 구현: `PageWebRequests`, `PageRuntime`, `PageResources` 및 워커 요청. 완료 조건: 실제 컴포넌트 페이지에서 요청별 바이트와 오리진 검증. 완료(2026-11-26): JDK 6u45 실제 객체 URL 페이지 3건과 인접 회귀 35건 통과.
    - [x] P28-06-d2-b. 입력: Java `setPage`, 페이지 링크, 프레임의 객체 URL 문서. 기대: 이동 시작 시 유효한 대상을 확보해 생성자 수명과 경합해도 표시하고 문서의 오리진을 보존. 구현: `BrowserSession`, `NavigationRequest`, `NetworkPageLoader`, `FrameContext`. 완료 조건: 실제 컴포넌트 이동과 해제·다른 오리진의 프레임 오류 검증. 완료(2026-11-26): JDK 6u45 문서·이미지 이동, 오리진 상속·샌드박스·프레임 거부와 인접 회귀 총 43건 통과.
    - [x] P28-06-d2-c. 입력: 캔버스 이미지 바이트와 다운로드 링크, 팝업이 뜬 뒤 URL 해제. 기대: 캡처 당시 바이트를 기존 Swing 다운로드로 저장. 구현: 이동·다운로드 요청과 파일 저장 계층. 완료 조건: Netstorm과 같은 흐름의 실제 페이지와 저장한 파일의 바이트 검증. 완료(2026-11-26): JDK 6u45에서 분리된 앵커로 PNG를 저장했고 전송 전 URL 해제, 파일 픽셀·크기 및 페이지 실행 유지를 확인했다. Java의 바이너리 객체 다운로드와 취소된 클릭도 검증했다.
  - [x] P28-06-e. 입력: 로컬 HTML과 상대 경로, 같은 로컬 문맥의 리소스 요청, 원격 문서의 `file:` 접근. 기대: Java 호스트의 로컬 파일 열기와 로컬 문서의 상대 리소스 사용을 지원하고 원격 페이지에 로컬 파일 접근 권한을 부여하지 않음. 구현: `SchemePolicy`, `ResourceFetcher`, 이동·하위 리소스·웹 요청 계층. 완료 조건: 임시 파일을 사용한 실제 페이지 시험과 보안 경계 시험 통과.
    - [x] P28-06-e1. 입력: `File.toURI()`, `file:///C:/…`, 공백·한글·상대 주소, GET·HEAD와 스트리밍 저장, 누락한 파일과 UNC 주소. 기대: 로컬의 일반 파일과 MIME·길이·취소를 공통 리소스 계층에서 제공하고 비로컬 주소를 거부. 구현: `UrlUtil`, `SchemePolicy`, `FileResourceLoader`, `ResourceFetcher`. 완료 조건: JDK 6 네트워크·리소스 계층의 임시 파일 및 제한 검증.
    - [x] P28-06-e2. 입력: Java `setPage`, 로컬 HTML의 상대 리소스·프레임·Fetch/XHR, 원격 HTML의 같은 요청과 HTTP 리디렉션. 기대: 실제 로컬 문맥에서만 파일에 접근하며 원격이나 불투명 문서에서는 로컬 경로를 기준 주소로 두어도 거부. 구현: 이동·파싱·웹 요청의 오리진과 제품 계약. 완료 조건: 실제 Swing 페이지에서 허용·거부 시나리오 통과.

  완료 조건: 실제 컴포넌트 페이지 시험이 통과하고 기능 표 5.4절을 갱신한다.
- [x] P28-07. 큰 스크립트의 실행 성능과 실행 제한을 측정하고 개선한다. 번들 하나가 약 327만 자이고, private 이름 3만여 곳과 클래스 필드 6천여 곳을 쓰며, `requestAnimationFrame` 프레임 루프로 돈다. JDK 6u45와 7u80에서 다음을 측정해 기록한다.
  - 파싱 시간과 메모리(JRE 6/7 기본 힙 포함).
  - 프레임당 스크립트 시간.
  - 자산 적재(바이트 배열 처리) 시간.

  `ExecutionLimits`의 단계·시간 한도가 정상적인 게임 작업을 중단시키지 않는지 확인하고, 필요하면 페이지별 한도 정책을 조정한다(P13-12의 무한 반복 보호는 유지). 병목은 P29에서 ES2026 실행 의미가 모두 확정된 뒤 P13-01이 별도 작업으로 남긴 최적화(식별자 해석 캐시, 프로퍼티 조회 캐시 등)로 개선하고, ES2015~ES2026 의미 시험 전체를 다시 통과시킨다. 완료 조건: 측정 결과와 목표(예: 타이틀 화면까지의 시간, 메인 메뉴의 프레임 유지)를 문서에 기록하고 그 목표를 만족한다.
  - [x] P28-07-a. 입력: 외부 NetStorm의 번들·모듈 진입점, JRE 6u45/7u80 기본 힙. 기대: 번들 파싱 시간·힙, 적재 시간·크기, 프레임 콜백 시간·상태·콘솔을 재현 가능하게 얻는다. 구현: `tools/netstormparse`, `tools/netstormrun`. 완료 조건: 두 JRE에서 계측 실행과 외부 파일 미변경 확인. 완료(2026-11-26): 양쪽에서 번들의 파싱·적재·프레임 계측을 실행하고 10초 시간 중단을 재현했다. JRE 7에서 모듈 진입점도 실행했다.
  - [x] P28-07-b. 입력: 기본 설정에서 위 계측으로 드러난 정지·한도·병목과 정상적인 메뉴 사용. 기대: 격리·실행 제한을 유지하면서 필요한 단계가 완료되고 반복 프레임과 입력이 진행된다. 구현: 계측에서 원인이 확인된 엔진 계층. 완료(2026-11-26): 집중 회귀와 JRE 6u45 엔진 전체 892건이 통과했다. JRE 6·7 두 진입점에서 기본 힙과 선택 페이지 한도 60초를 사용해 시작 대기 30초·메인 메뉴 50초·안정 구간 초당 rAF 25회 목표를 모두 충족했다(`docs/progress/netstorm.md` 13~14절).
    - [x] P28-07-b1. 입력: 안전 정수 인덱스와 경계 숫자의 십진 변환. 기대: 문자열·프로퍼티 키 의미 유지와 다중 정밀도 작업 회피. 구현: `NumberConversion`. 완료 조건: 숫자 및 인접 과거 회귀 통과. 완료(2026-11-26): JDK 6u45에서 23건 통과.
    - [x] P28-07-b2. 입력: 오래 걸리는 호스트 선택 페이지, 다른 문서와 프레임, 취소 요청. 기대: 호스트가 고른 최상위 주소에 유한한 시간 한도를 지정하고 다른 주소에는 기본값을 적용하며 단계·취소를 유지한다. 구현: `SwingWebPanel`, `PageView`, `PageRuntime`과 계측 도구. 완료 조건: 실제 페이지별 제한과 NetStorm에서 재실행 검증. 완료(2026-11-26): 실제 리디렉션·기본값·프레임·한도 및 취소 회귀 30건 통과. NetStorm에서 10초를 넘겨 새 오류를 확인했다.
- [x] P28-08. NetstormJava 게임 페이지의 구동을 확인한다. 사용자 제공 `H:\Workspace\git\NetstormReborn\webpj\www`의 부모 `webpj`를 클래스패스에 두고, JDK 7u80과 JDK 6u45에서 다음 두 페이지를 연다.
  - `classpath://www/index.html`(번들)
  - `classpath://www/debug.html`(ES 모듈 직접 적재)

  콘솔 리스너(P24)로 잡히지 않은 오류가 없는지 확인한다. 로딩 안내 → 자산 적재 → "클릭하여 시작" → 메인 메뉴(원본 그림, 한국어 글꼴, 버튼 입력, 효과음, 메뉴 음악)까지 진행되는지도 확인한다. 문법 오류를 넘은 뒤 드러나는 실패는 원인 계층(파서/실행기/내장 객체/DOM·웹 API/렌더링/오디오/성능)을 나누어 하위 항목(`P28-08-a` …)으로 추가하고, 해당 계층의 시험과 함께 고친다. 게임 자산을 이 저장소에 복사하지 않으므로 자동 회귀에는 같은 기능을 쓰는 자체 시험 페이지를 둔다. 실제 화면과 소리는 사람이 확인하는 항목으로 따로 기록한다(P22-10). 완료(2026-11-26): 두 JRE의 번들·모듈이 콘솔 오류 없이 메뉴에 도달했다. 실제 Swing 창에서 원본 그림·한국어 글꼴·시작 및 환영 버튼 입력을 확인했다. 게임이 효과음과 메뉴 음악 재생을 시작했으며, 스피커 청취는 P22 실환경 확인에 남겼다(`docs/progress/netstorm.md` 14절).
  - [x] P28-08-a. 입력: `Number(1n)`, `new Number(1n)`, 객체의 BigInt 기본값과 암시 변환. 기대: Number 함수·생성자의 명시 변환은 허용하고 암시 ToNumber의 TypeError를 유지한다. 구현: `NumberLib`. 완료 조건: ECMA-262 제17판 변환 의미와 게임의 자산 초기화 통과. 완료(2026-11-26): 숫자 회귀 24건과 JRE 6의 번들 메인 메뉴 도달을 확인했다. 음악 적재의 오류는 P28-08-b에서 처리한다.
  - [x] P28-08-b. 입력: 기본 버퍼 한도보다 큰 로컬 클래스패스 메뉴 음악과 Fetch 리더. 기대: 클래스패스 리소스의 스트리밍 읽기·취소, 일반 메모리 한도 유지. 구현: `ClasspathLoader`, `PageWebRequests`, Fetch 본문 소비. 완료 조건: 로컬 생성 자료로 단일 버퍼 한도 이상의 요청과 사용자 리더를 검증하고 NetStorm 음악 요청을 확인한다. 완료(2026-11-26): 집중 회귀 31건 및 JRE 6 번들·JRE 7 모듈의 실제 음악 상태 playing 확인.
- [x] P28-09. 다음 문서를 갱신한 뒤 P28을 완료 처리한다. 완료(2026-11-26): 아래 문서에 지원 범위, NetStorm 성능 및 검증 결과를 반영했다. 실제 장치 청취는 P22 실환경 확인에 남겼다.
  - 기능 표 7.5절(`ESX-*`)과 5.4절(웹 API 행)
  - README(지원하는 ECMAScript 범위)
  - `docs/progress/netstorm.md`
  - PROGRESS

### P29. ECMAScript 2026 규격 완성 및 이전 버전 ES 호환성 검증

선행 작업: P12, P13, P14, P15, P20-09, P23, P26, P28-01~05. 진행 순서상 **`P28-05` 직후(`P28-06~09` 및 `P27`보다 먼저)** 수행한다. 산출물: ES2016~ES2022 잔여 규격 보완, ES2023~ES2026 언어 문법·실행 의미·내장 객체·이진 데이터·컬렉션·정규식·JSON 모듈 구현, 이전 버전 ES(ES1~ES5.1, ES2015~ES2025) 및 웹 호환(Annex B) 검증, 호스트·독립 엔진 경계 갱신과 ES2026 적합성 표.

2026-11-25 상단 "목표 - 지원 기능"의 JavaScript 지원 기준이 `ES6`에서 **`ES2026`(및 이전 버전의 ES 호환)**으로 상향됨에 따라 신설했다. 본문 정본은 저장소의 오프라인 규격서 `docs/es2026/`(ECMA-262 제17판, June 2026 HTML 사본)이고, 판본별 변천 대조에는 `docs/ECMA-262_16th_edition_june_2025.pdf`(제16판, ES2025)와 `docs/es2022/`(제13판, ES2022)를 함께 참고한다. 각 항목이 여러 클래스나 많은 규격 절로 나뉘면 구현 전에 `P29-04-a` 같은 하위 번호로 세분화하여 작은 단위로 검증·commit한다.

- [x] P29-01. 기준 판본과 전체 격차·호환 대상 목록을 확정한다. `docs/es2026/`(ECMA-262 17th edition, June 2026)의 장·절 구성과 규격 요구사항(2절 Conformance 포함)을 대조하여 `docs/FEATURE_MATRIX.md` 0절과 7절(7.1~7.7)에 고정한다. ES2016~ES2022 중 `P28-05` 시점에 미구현·부분 구현·판정 필요로 남은 항목(`ESX-SHARED`, `ESX-SYNTAX-2018`, `ESX-SEMANTICS-2019`, `ESX-GLOBALTHIS`)과 ES2023(제14판)~ES2026(제17판)의 모든 신규 문법·추상 연산·내장 객체를 빠짐없이 기능 표 행(`ES26-*`)으로 정리한다. ECMA-262 2절이 조건부로 규정하는 국제화 API(ECMA-402 `Intl`: 제공하는 경우에만 해당 판본 준수 요구, 미제공 시 ECMA-262 본문의 `toLocaleString`/`localeCompare` 기본 의미 적용)의 지원 범위/예외 정책도 근거와 함께 명확히 기록한다. 완료 조건: 기능 표 7절에 ES2026 이하의 누락 조항이 없고 항목별 구현 패키지·검증 계획이 연결된다. 완료(2026-11-25): 오프라인 정본 `docs/es2026/`(53,284줄, 1~29장·부속서 A~F)과 `tools/webfetch` 온라인 스냅샷(`tc39.es/ecma262/2026/` HTTP 200·7,530,216B, `raw.githubusercontent.com/tc39/ecma262/es2026/spec.html` HTTP 200·2,979,557B)을 고정하고, JDK 6u45 현행 엔진 44건 실측 감사로 `CharClass` Unicode 4.0 격차·`Reflect.enumerate` 잔존·`ESX-*` 잔여분·`ES26-*` 23행·`ES-COMPAT-*` 3행(`B.3.5`/`B.3.9` 포함)·`DomExceptionObjects` 오류 브랜드 연동 대상을 확정했다. `Intl`은 §2 조건부 적합성과 JRE 6/JAR 용량 근거로 명시적 예외 `EXC-16`으로 확정하고 비-ECMA-402 기본 메서드 준수 범위를 연결했다(`docs/FEATURE_MATRIX.md` 0·3·7·13절, `docs/progress/es2026.md`).
- [x] P29-02. ES2016~ES2022 잔여 문법·실행 의미와 최신 Unicode 정합성을 보완한다. 다음을 구현·검증하여 7.5절의 부분 구현·판정 필요 항목을 해소한다.
  - 태그 있는 템플릿 리터럴에서 잘못된 이스케이프 시퀀스의 cooked 값을 `undefined`로 전달하고 raw 문자열은 보존하며, 태그 없는 템플릿 리터럴에서만 조기 `SyntaxError`를 내는 규칙(ES2018 Template Literal Revision)과 템플릿 객체의 Parse Node(소스 위치)별 캐싱(ES2018 Annex F).
  - 문자열 리터럴 안의 U+2028/U+2029 직접 허용(ES2019 JSON superset), `JSON.stringify`의 고립 서로게이트 `\uXXXX` 이스케이프(well-formed UTF-16 반환, ES2019), `Function.prototype.toString`의 원본 소스 텍스트 보존 또는 표준 네이티브 자리표시자 반환(ES2019), `for-in` 열거 순서 표준화(ES2020), `Array.prototype.sort`의 정밀 정렬 순서와 예외/변경 경계(ES2021), `globalThis` 속성 기술자(`writable: true, enumerable: false, configurable: true`)와 브라우저 `WindowProxy`·Worker·독립 엔진 일관성(ES2020).
  - ES2026 2절이 요구하는 최신 Unicode 기준에 맞춰 식별자(`ID_Start`/`ID_Continue`), 공백(`U+180E` 비공백 처리 등), 정규식 `\p{}` 표 생성기(`tools/unicodegen`)의 UCD 판본을 점검·갱신한다(JAR 크기 제약에 따른 Emoji 속성 `EXC-15` 유지 여부는 용량 측정 결과와 함께 기록).
  구현: `js.parser.*`, `js.interp.*`, `js.builtins.*`, `js.regexp.*`, `tools/unicodegen`. 완료 조건: 각 항목의 경계 사례 시험이 JDK 6에서 통과하고 7.5절 해당 행이 `검증 완료`로 갱신된다.
  - [x] P29-02-a. 태그 템플릿의 잘못된 8진·16진·유니코드 이스케이프를 `Lexer`와 `Expressions`에서 확인한다. 조각별 cooked/raw와 태그 없는 경우의 조기 오류, 같은 위치·다른 위치·다른 realm의 템플릿 객체 동일성을 JDK 6에서 검증한다.
  - [x] P29-02-b. `Lexer`에서 인용 문자열의 U+2028/U+2029 허용과 CR/LF 거부를 확인한다. `JsonBuiltins`에서 값과 키의 고립 서로게이트를 이스케이프하고 유효한 쌍을 보존하며, 둘 다 JDK 6에서 검증한다.
  - [x] P29-02-c. `FunctionLib`, 파서와 인터프리터에서 함수·메서드·클래스·동적 생성자의 원문과 바운드·내장·프록시의 네이티브 구문을 JDK 6에서 검증한다.
  - [x] P29-02-d. `EnumerateSupport`와 `Statements`에서 정수 키 정렬, 프로토타입 가림, 순회 중 삭제, 프록시의 자체 키 순서와 심볼 제외를 JDK 6에서 검증한다.
  - [x] P29-02-e. `ArrayMethods`에서 희소·상속 배열의 수집·정렬·쓰기·삭제 순서, 비교 함수와 프록시 예외 경계를 JDK 6에서 검증한다.
  - [x] P29-02-f. `JsRealm`, 현재 문서의 브라우저 창·Worker·AudioWorklet의 `globalThis` 동일성과 프로퍼티 기술자를 각 실행 환경의 JDK 6 시험으로 검증한다.
  - [x] P29-02-g. `CharClass`, 정규식 속성 표와 `tools/unicodegen`에서 최신 UCD 판본을 사용한다. 새 식별자, U+180E, 비이모지 속성 및 이모지 속성 거부를 JDK 6에서 검증하고 JAR 크기를 측정한다.
    - [x] P29-02-g1. `tools/unicodegen`의 Unicode 18.0.0 입력과 공유 표를 엔진에 연결한다. 새 식별자와 공백 분류, 정확한 속성 별칭, Script_Extensions 기본값과 대체 범위, 생성 파일 재현 및 JAR 크기를 JDK 6에서 검증한다.
    - [x] P29-02-g2. Unicode 판본 영향을 받는 정규식 식별자와 대소문자 데이터의 소비 지점을 대조한다. 엔진이 JRE 6의 문자 데이터에 기대는 경계를 확인하고 새 코드 포인트와 Annex B 차이를 검증한다.
  - [x] P29-02-h. `FrameApi`, 브라우징 문맥과 `JsRealm`에서 이동 전후 WindowProxy와 `globalThis`의 동일성을 검증한다. 이전부터 창을 가리키던 부모의 참조가 같은 오리진의 새 문서를 보고, 오리진이 바뀌면 같은 참조에 접근 제한이 적용되는지 JDK 6의 실제 프레임 이동으로 확인한다.
    - [x] P29-02-h1. `JsRealm`과 인터프리터에서 호스트가 지정한 별도 전역 this 값으로 `globalThis`와 스크립트의 최상위 this를 연결한다. 전역 변수와 식별자 해석은 전역 객체에 남으며 비엄격 호출, eval, 모듈, 독립 엔진의 차이를 JDK 6에서 검증한다.
    - [x] P29-02-h2. 프레임 브라우징 문맥별 WindowProxy를 브라우저에서 사용한다. 같은 오리진 사이의 동작, 이동 후 기존 참조의 현재 문서 연결, 교차 오리진 재판정과 폐기, 메시지 출처와 window 별칭을 실제 HTTP 프레임의 JDK 6 시험으로 확인한다.
      - [x] P29-02-h2a. 현재 실행 realm을 추적한다. 다른 realm의 함수·생성자·제너레이터·모듈로 들어갔다가 예외로 끝나도 호출자의 realm이 복원되어야 한다. JDK 6 엔진 시험에서 속성 접근으로 관찰한다.
      - [x] P29-02-h2b. `PageScripts`, `WindowGlobals`, `FrameApi`의 창 진입점을 문맥별 WindowProxy에 연결한다. 보관한 참조의 오리진 재검사와 창 별칭, 프레임 메시징을 JDK 6 통합 시험으로 검증한다.
- [x] P29-03. ES2023~ES2025 어휘·구문·모듈 확장(Hashbang, Import Attributes, JSON 모듈)을 구현한다.
  - Hashbang 주석(`12.5 Hashbang Comments`): Script와 Module 시작 오프셋 0의 `#!...` 한 줄 주석을 허용하고(`InputElementHashbangOrRegExp`), 공백·BOM 뒤나 함수 본문 등 허용되지 않는 위치의 조기 오류 및 `eval`/`Function` 처리 규칙을 규격대로 검증한다.
  - Import Attributes(`16.2.2`, `13.3.10`): 정적 `import ... with { key: "value" }`, `export ... from ... with { ... }`, 동적 `import(specifier, options)` 두 번째 인수(`options.with`), `ModuleRequest Record`와 속성 동등성(`ModuleRequestsEqual`), 중복 키 조기 오류와 호스트 미지원 속성 거부(`AllImportAttributesSupported`/`HostGetSupportedImportAttributes`)를 구현한다.
  - JSON 모듈(`16.2.1.8 Synthetic Module Records`, `ParseJSONModule`): `with { type: "json" }`으로 요청한 JSON 리소스를 파싱하여 `default` 내보내기 하나만 가진 합성 모듈로 평가한다. 독립 엔진 `ModuleLoader`와 브라우저 `<script type="module">`·동적 `import()`·Worker·AudioWorklet 요청 계층에 연결하며, 브라우저에서는 JSON MIME 검사·CORS·모듈 캐시 키(지정자+속성) 분리를 적용한다(`type: "json"` 없이 JSON MIME이 오거나 반대의 경우 실패).
  구현: `js.parser.*`, `js.ast.*`, `js.interp.*`, `js.ModuleLoader`, `js.host.*`, `js.worker.*`. 완료 조건: 엔진 단독 모듈 시험과 브라우저 HTTP 통합 시험(정적/동적 JSON import, MIME 거부, CORS, 캐시 분리)이 JDK 6에서 통과한다.
  - [x] P29-03-a. `Lexer`에서 첫 문자부터 시작한 해시뱅을 한 줄 주석으로 읽는다. Script, Module, eval 허용과 공백·BOM·함수 인수 뒤 거부, 탐색 위치와 기존 private 식별자를 JDK 6에서 검증한다.
  - [x] P29-03-b. `Parser`, `ProgramInfo`와 모듈 레코드에 정적 가져오기·재내보내기의 속성을 포함한다. 문자열·식별자 키, 중복과 오류, 키 순서에 독립적인 요청 동일성을 JDK 6에서 검증한다.
  - [x] P29-03-c. 표현식 파서와 인터프리터에서 동적 `import()` 옵션을 읽고 `ModuleLoader`로 넘기기 전에 호스트 속성을 검사한다. 옵션 평가 순서와 실패의 Promise 전달을 JDK 6에서 검증한다.
  - [x] P29-03-d. 엔진 모듈 레코드에서 JSON 합성 모듈의 `default`와 속성별 캐시를 구현한다. 정적·동적 가져오기, 재내보내기, 값과 오류 수명을 JDK 6에서 검증한다.
  - [x] P29-03-e. 브라우저 페이지·Worker·AudioWorklet 로더에 JSON 모듈 요청을 전달한다. HTTP 서버로 MIME 및 CORS 검사와 캐시 분리를 JDK 6에서 검증한다.
    - [x] P29-03-e1. `PageRuntime`, `PageScripts`의 문서 모듈 요청에 타입을 전달한다. 정적·동적 JSON 가져오기에서 UTF-8, MIME과 CORS, 같은 URL의 타입별 캐시 분리를 `ModuleScriptHttpTest`에서 검증한다.
    - [x] P29-03-e2. `WorkerScope`와 Worker 설정에 모듈 로더를 연결한다. Worker 메시지로 받은 JSON 값, 기존 스크립트와 오리진 검사를 실제 HTTP 시험에서 대조한다.
    - [x] P29-03-e3. `ModuleGraphFetcher`와 `WorkletScope`의 선취득 키에 타입을 포함한다. JSON 의존성에서 등록된 프로세서의 값, MIME 오류, 기존 AudioWorklet 시험을 검증한다.
- [x] P29-04. ES2023~ES2026 배열·형식화 배열·이진 데이터(`Float16Array`, `Uint8Array` Base64/Hex, 가변 `ArrayBuffer`)를 구현한다.
  - 복사 기반 배열 변경과 역방향 탐색(ES2023): `Array.prototype`의 `findLast`, `findLastIndex`, `toReversed`, `toSorted`, `toSpliced`, `with`(희소 배열 빈 슬롯을 `undefined`로 채우고 `@@unscopables`는 §23.1.3.41의 이름을 따름) 및 `%TypedArray%.prototype`의 `findLast`, `findLastIndex`, `toReversed`, `toSorted`, `with`(species를 보지 않는 `TypedArrayCreateSameType` 적용).
  - 비동기 배열 생성(ES2026, `23.1.2.2`): `Array.fromAsync(items [, mapper [, thisArg]])` — async iterable·sync iterable·array-like 입력의 순차 소비, 입력 종류에 따른 값의 `await`와 매퍼 결과 대기, 매핑·쓰기 오류 시 열린 이터레이터 닫기(`IfAbruptCloseAsyncIterator`), 생성자 `this` 처리.
  - 반정밀도 부동소수점(ES2025): 순수 Java IEEE 754 binary16 변환기(짝수 방향 반올림 ties-to-even, 비정규수, 부호 있는 0, 무한대, NaN 비트 보존)로 `Math.f16round(x)`, `Float16Array`, `DataView.prototype.getFloat16(byteOffset [, littleEndian])`·`setFloat16(byteOffset, value [, littleEndian])`을 구현한다.
  - `Uint8Array` Base64·Hex 메서드(ES2026, `23.3`): `Uint8Array.fromBase64(string [, options])`, `Uint8Array.fromHex(string)`, `Uint8Array.prototype.toBase64([options])`, `toHex()`, `setFromBase64(string [, options])`, `setFromHex(string)`을 구현한다(`alphabet`: `"base64"`/`"base64url"`, `lastChunkHandling`: `"loose"`/`"strict"`/`"stop-before-partial"`, `omitPadding`, ASCII 공백 건너뛰기, `{ read, written }` 결과, 분리·가변 버퍼 경계 검사).
  - 가변 길이·전송 가능 `ArrayBuffer`(ES2024, `25.1`·`10.4.5`): `new ArrayBuffer(length, { maxByteLength })`, `ArrayBuffer.prototype.maxByteLength`·`resizable`·`resize(newLength)`·`detached`·`transfer([newLength])`·`transferToFixedLength([newLength])`를 구현하고, 가변 버퍼를 바라보는 `TypedArray`/`DataView`의 자동 길이 추적과 경계 이탈 동작(`TypedArray/DataView With Buffer Witness Records`, `IsTypedArrayOutOfBounds`, `IsViewOutOfBounds`)을 전 메서드에 반영한다.
  구현: `js.num.*`, `js.builtins.stringarray.*`, `js.builtins.typed.*`, `js.builtins.corelib.MathLib`. 완료 조건: 각 메서드의 이름·`length`·속성 기술자·경계값(희소 배열, IEEE 754 half 경계, Base64 패딩/오류, 버퍼 축소 중 콜백 부작용, 분리 후 접근) 시험이 JDK 6에서 통과한다.
  - [x] P29-04-a. `ArrayMethods`에 역방향 탐색과 복사 메서드를 추가한다. 희소 배열의 밀집 복사, 인덱스 읽기 순서, 변경 대상 슬롯의 getter 회피와 범위 오류를 JDK 6에서 검증한다.
  - [x] P29-04-b. `TypedArrayMethods`에 역방향 탐색과 복사 메서드를 추가한다. 일반·BigInt 배열의 결과, 수치 정렬, 동일 타입 생성과 species 접근 회피를 JDK 6에서 검증한다.
  - [x] P29-04-c. `ArrayBuiltins`와 비동기 반복 경로에 `Array.fromAsync`를 추가한다. 반복자 종류, await 순서, 매퍼 예외와 반복자 닫기를 JDK 6에서 검증한다.
    - [x] P29-04-c1. `PromiseInterop`와 `AsyncIteratorHelper`에서 내장 Promise 대기, 동기 반복자의 next·done 조회 순서와 거부 시 닫기를 검증한다.
    - [x] P29-04-c2. `ArrayBuiltins`와 `ArrayFromAsync`에서 반복자 또는 유사 배열의 순차 변환과 생성자 호출을 구현한다. 부작용 순서, 오류별 닫기 및 결과 Promise를 검증한다.
  - [x] P29-04-d. 반정밀도 변환과 `Math.f16round`, `Float16Array`, DataView 접근을 추가한다. 짝수 반올림, 부호 있는 0 및 경계 비트열을 JDK 6에서 검증한다.
  - [x] P29-04-e. `ArrayBufferLib`와 View 연산에 가변 길이, 전송, 자동 길이와 경계 검사 지원을 추가한다. 버퍼 축소 후 접근과 콜백 부작용을 JDK 6에서 검증한다.
    - [x] P29-04-e1. `ArrayBufferObject`와 `ArrayBufferLib`에 최대 길이와 재할당을 추가한다. 옵션 변환, 길이 접근자, 축소·확대와 바이트 보존을 JDK 6에서 검증한다.
    - [x] P29-04-e2. `TypedArrayObject`, 생성자와 메서드에 자동 길이와 경계 이탈을 반영한다. 축소·확대, 경계 복구, 콜백과 형식화 배열의 복사·쓰기 순서를 검증한다.
    - [x] P29-04-e3. `DataViewObject`, 생성자 및 접근자에서 버퍼의 현재 경계를 사용한다. 자동·고정 길이, 엔디언, 값 변환 중 축소·분리와 결과 오류를 검증한다.
    - [x] P29-04-e4. `ArrayBuffer.prototype`의 resize와 transfer 2종을 연결한다. 범위 실패, 재할당의 0 채움, 전송 성공 뒤 분리와 기존 뷰의 동작을 스크립트에서 검증한다.
  - [x] P29-04-f. `Uint8Array`의 Base64·Hex 변환을 추가한다. 알파벳, 패딩, 접두부 처리, 버퍼 길이·분리 경계 및 read/written을 JDK 6에서 검증한다.
    - [x] P29-04-f1. `Uint8ArrayConversions`를 등록하고 Hex 3종을 구현한다. 입력·출력 형식, 제한 길이, 불완전 입력, 오류 전 접두부 저장, 분리·가변 버퍼를 시험한다.
    - [x] P29-04-f2. Base64 3종을 구현한다. 알파벳, ASCII 공백, 패딩, 마지막 조각 처리, 출력 범위와 관찰 가능한 옵션 접근을 시험한다.
- [x] P29-05. `SharedArrayBuffer`와 `Atomics`(ES2017·ES2024, `25.2`·`25.4`·`29`)를 구현한다.
  - `SharedArrayBuffer` 생성자(`{ maxByteLength }` 성장 옵션 포함), `byteLength`, `maxByteLength`, `growable`, `grow(newLength)`(축소 금지·원자적 확장), `slice`, `@@species`/`@@toStringTag`를 구현한다.
  - Java 6 표준 공개 API(`java.util.concurrent.atomic`, 모니터/잠금 등 — `sun.misc.Unsafe` 및 네이티브 코드 금지)만으로 공유 바이트 블록과 8/16/32/64비트 정수 `TypedArray`(`Int8`~`Uint32`, `BigInt64`/`BigUint64`)에 대한 원자적 읽기·쓰기·산술·비트·교환 연산(`Atomics.load`, `store`, `add`, `sub`, `and`, `or`, `xor`, `exchange`, `compareExchange`, `isLockFree`)을 구현한다.
  - 대기·통지(`Atomics.wait`, `Atomics.notify`, ES2024 `Atomics.waitAsync`): 에이전트 차단 허용 규칙(`AgentCanSuspend`: 브라우저 주 문서/EDT 연결 스레드에서는 `Atomics.wait`가 즉시 `TypeError`, Worker 스레드에서는 대기 허용하되 Worker 종료·페이지 폐기·실행 제한 취소 시 즉시 깨어나 정리)과 `waitAsync`의 `{ async, value }` 반환 및 타임아웃/해결 작업 큐 연동을 구현한다.
  - 브라우저 `postMessage`/Worker 사이의 `SharedArrayBuffer` 공유 복제 정책(동일 에이전트 클러스터 공유, 교차 오리진/호스트 경계 거부 규칙)을 확정하고 문서화한다.
  구현: `js.builtins.typed.*`, `js.host.structured.*`, `js.worker.*`. 완료 조건: 다중 스레드/Worker 원자성·경합·`wait`/`notify`/`waitAsync`·성장 버퍼·폐기 시 대기 해제 시험이 JDK 6에서 통과한다.
  - [x] P29-05-a. 공유 바이트 저장소를 Java 6 원자 배열로 구현한다. 같은 워드의 서로 다른 크기 접근과 확장 중 기존 바이트 보존을 다중 스레드 시험으로 검증한다.
  - [x] P29-05-b. `SharedArrayBuffer`의 생성·조회·grow·slice와 TypedArray/DataView 연결을 구현한다. 고정/성장 길이, 공유 범위 복사, 엔디언과 뷰 경계를 검증한다.
    - [x] P29-05-b1. `ElementType`, `ArrayBufferObject`와 공유 버퍼에서 공통 요소·바이트 접근을 구현한다. 일반 버퍼와 공유 뷰의 엔디언, 복사, 겹침을 검증한다.
    - [x] P29-05-b2. `SharedArrayBufferLib`를 설치하고 크기와 병행 성장, slice·species 및 일반 ArrayBuffer 메서드의 거부를 스크립트에서 검증한다.
  - [x] P29-05-c. `Atomics`의 읽기·쓰기·읽기-수정-쓰기와 isLockFree를 구현한다. 정수·BigInt, 범위와 인수 변환, 스레드 경합을 검증한다.
  - [x] P29-05-d. `wait`, `notify`, `waitAsync`와 호스트의 차단 허용·취소 처리를 구현한다. 대기열 순서, 무한·유한 대기, 타임아웃과 폐기를 검증한다.
    - [x] P29-05-d1. `AtomicsWait`, `SharedWaiters`, `ExecutionLimits`에서 대기 위치별 FIFO, 동기 대기와 비동기 Promise, 기한·취소를 구현한다. 독립 realm으로 즉시 결과, 서로 다른 위치, 통지 개수·순서, 시간 초과와 대기 해제를 검사한다.
    - [x] P29-05-d2. `PageScripts`, `WorkerScope`, `WorkletScope`에 차단 허용 설정과 비동기 결과를 호스트 작업에 올리는 경로를 연결한다. 페이지와 AudioWorklet은 차단을 거부하고 Worker는 차단할 수 있으며, 새 스크립트 실행 없이도 타임아웃 결과가 전달되는지 검증한다.
  - [x] P29-05-e. 브라우저의 동일 에이전트 클러스터 구조화 복제를 연결한다. Worker와 원본 뷰가 공유 바이트를 관찰하는 사례, 다른 오리진/클러스터의 거부와 전송 목록 검사, 종료 시 대기 해제를 통합 검증한다.
    - [x] P29-05-e1. `StructuredClone`, `ClonedValue`, `SharedBufferReference`를 연결한다. 같은 클러스터·오리진의 래퍼와 길이 추적 뷰만 복원하고, 다른 오리진·클러스터 및 일반 저장용 직렬화와 transfer 항목은 거부하는 것을 검증한다.
    - [x] P29-05-e2. Window, Worker, MessagePort, BroadcastChannel, AudioWorklet의 메시징에 클러스터 키와 역직렬화 실패 처리를 연결한다. 로컬 HTTP로 공유 바이트 왕복, Worker 대기 해제·폐기, 다른 오리진에서의 `messageerror`를 검증한다.
    - [x] P29-05-e3. 공유 뷰를 받는 Web IDL 바이트 경계를 확인한다. `[AllowShared]` 대상인 텍스트 변환과 공유를 거부하는 Blob·요청 바디 처리를 검증한다.
      - [x] P29-05-e3-a. `TypedArrays`, `EncodingApi`, `BlobApi`, `BodyApi`, `XhrApi` 및 `LegacyWebApi`에서 공유 여부와 크기 변경 가능 여부를 각 IDL 타입에 맞게 판정한다. 텍스트 변환의 공유 바이트 읽기·쓰기, Blob·요청 바디의 공유 뷰 거부와 합집합 문자열 변환, Crypto 입력 경계를 검증한다.
      - [x] P29-05-e3-b. `js.host.webaudio`와 `js.host.canvas`의 실시간 바이트 접근에서 IDL 경계를 적용한다. 입력 검증이 공유 버퍼의 사본에 쓰거나 공유 버퍼를 분리하기 전에 실행되는지 관련 회귀 시험으로 검증한다.
- [x] P29-06. ES2023~ES2026 컬렉션·약한 참조·이터레이터 헬퍼(`Iterator`, `Set`, `Map`/`WeakMap`, Weak Symbol 키)를 구현한다.
  - 약한 참조의 Symbol 키 허용(ES2023, `9.13 CanBeHeldWeakly`): `Symbol.for`로 등록되지 않은 모든 Symbol(`KeyForSymbol(sym) === undefined`, well-known symbol 포함)을 `WeakMap`, `WeakSet`, `WeakRef`, `FinalizationRegistry`(대상 및 unregisterToken)에서 허용하고 등록 심볼은 `TypeError`로 거부한다.
  - 데이터 그룹화(ES2024): `Object.groupBy(items, callback)`(null 프로토타입 객체, 프로퍼티 키 강제 변환)과 `Map.groupBy(items, callback)`(`CanonicalizeKeyedCollectionKey` 적용)을 구현한다.
  - `Set` 집합 연산 7종(ES2025, `24.2`): `intersection`, `union`, `difference`, `symmetricDifference`, `isSubsetOf`, `isSupersetOf`, `isDisjointFrom`을 `GetSetRecord` 프로토콜(`size`, `has`, `keys` 검증과 집합 크기 기반 순회 선택, 순회 중 변경 안전성)대로 구현한다.
  - `Map`/`WeakMap` Upsert(ES2026, `24.1.3`·`24.3.3`): `Map.prototype.getOrInsert(key, value)`, `getOrInsertComputed(key, callback)`, `WeakMap.prototype.getOrInsert(key, value)`, `getOrInsertComputed(key, callback)`을 구현한다(`-0`→`+0` 정규화, 콜백 호출 시점 재조회·삽입, 약한 키 유효성 선행 검사).
  - 전역 `Iterator`와 이터레이터 헬퍼(ES2025·ES2026, `27.1.2`~`27.1.3`): 전역 `Iterator` 생성자(직접 `new Iterator()`는 `TypeError`, 서브클래스 `super()` 허용, 기존 `%IteratorPrototype%`와 동일 객체로 통합), `Iterator.from(O)`(`%WrapForValidIteratorPrototype%`), **ES2026 `Iterator.concat(...items)`**, `%IteratorHelperPrototype%` 지연 헬퍼(`map`, `filter`, `take`, `drop`, `flatMap`)와 즉시 소비 헬퍼(`reduce`, `toArray`, `forEach`, `some`, `every`, `find`), 조기 종료·예외 시 내부 이터레이터 닫기(`IteratorClose`/`IteratorCloseAll`), `Iterator.prototype.constructor`·`@@toStringTag` 접근자(`SetterThatIgnoresPrototypeProperties`)를 구현한다.
  구현: `js.builtins.corelib.*`, `js.builtins.datajson.*`, `js.builtins.meta.*`, `js.interp.*`. 완료 조건: 컬렉션·약한 심볼 GC·이터레이터 지연 평가/정리/서브클래싱 시험이 JDK 6에서 통과한다.
  - [x] P29-06-a. `Ops.canBeHeldWeakly`, `CollectionBuiltins`, `WeakReferenceBuiltins`, `JsRealm`에 약한 키·대상·토큰 규칙을 적용한다. 비등록·등록·well-known Symbol의 각 메서드 결과, WeakRef의 현재 작업 보관, Java 6 수거 뒤 정리와 해제를 검증한다.
  - [x] P29-06-b. `Object.groupBy`, `Map.groupBy`의 공통 그룹 순회를 구현한다. 순서, 프로퍼티 키, 음의 0과 NaN, 콜백·키 변환 예외 후 이터레이터 닫기를 검증한다.
  - [x] P29-06-c. `CollectionBuiltins`와 `OrderedTable`을 사용해 Set 프로토콜과 7개 집합 연산을 구현한다. 크기 분기, 이터레이터 닫기, 실행 중 원본 변경과 순서를 검증한다.
    - [x] P29-06-c1. `SetOperations`의 GetSetRecord와 결과 Set을 생성하는 4개 연산을 구현한다. 상대 크기, getter·keys의 관찰 순서, 중복 키, 순회 중 삽입·삭제, 내장 Set 결과를 검증한다.
    - [x] P29-06-c2. `SetOperations`의 집합 조건 검사 3개 연산과 `IteratorRecord`의 정상 닫기를 구현한다. 조기 반환이 상대 이터레이터의 return을 호출하는지, 원본 변경에 따른 멤버 판정과 크기 기반 분기를 검증한다.
  - [x] P29-06-d. Map/WeakMap upsert를 구현한다. 원래 값이 undefined인 키, 콜백 중 콜렉션 변경, 제로 정규화와 약한 키 검사를 검증한다.
  - [x] P29-06-e. `IteratorBuiltins`와 `IteratorHelper`의 전역 Iterator, 래핑, 지연·즉시 소비 및 concat을 구현한다. 서브클래싱, 작업 순서, 닫기·오류 전파, 기술자를 검증한다.
    - [x] P29-06-e1. `IteratorConstructor`와 `IteratorRecord`를 사용해 전역 Iterator와 from, 래퍼 next·return, 프로토타입 접근자를 설치한다. 직접 생성 거부, 서브클래싱, 기존 이터레이터 동일성과 기술자를 검증한다.
    - [x] P29-06-e2. `IteratorEagerMethods`에서 reduce, toArray, forEach, some, every, find를 설치한다. 단락, 빈 이터레이터, 다음 메서드 캡처와 오류 시 닫기를 검증한다.
    - [x] P29-06-e3. `IteratorLazyMethods`와 공통 helper 프로토타입에서 map, filter, take, drop을 설치한다. 평가 지연, 0·무한·음수 한계, 시작 전 return, 재진입과 중단을 검증한다.
    - [x] P29-06-e4. flatMap과 Iterator.concat에서 현재 안쪽 이터레이터와 바깥 이터레이터의 수명과 순서를 관리한다. 접근자 평가·실제 열기 시점, 내부·외부 닫기 순서, 오류 우선순위를 검증한다.
- [x] P29-07. ES2024~ES2026 문자열·정규식(`isWellFormed`/`toWellFormed`, `v` 플래그, 중복 이름 그룹, 인라인 수정자, `RegExp.escape`)을 구현한다.
  - 유니코드 정합 문자열(ES2024): `String.prototype.isWellFormed()`와 `toWellFormed()`(고립 상위/하위 서로게이트 판정 및 `U+FFFD` 치환)를 구현한다.
  - 정규식 `v`(`unicodeSets`) 플래그(ES2024, `22.2`): `RegExp.prototype.unicodeSets` 접근자, `u`·`v` 동시 지정 조기 `SyntaxError`, 중첩 문자 클래스(`[...]`), 집합 교집합(`&&`)·차집합(`--`), 문자열 리터럴 대안(`\q{abc|d}`), 다중 문자 집합 매칭 우선순위, `v` 모드의 예약 구두점 이스케이프 규칙·단순 대소문자 폴딩(`MaybeSimpleCaseFolding`)·문자 보완 집합(`CharacterComplement`)을 구현한다(Emoji 문자열 속성은 `EXC-15` 정책과의 관계를 문서화하고 일관되게 처리).
  - 정규식 중복 이름 캡처 그룹(ES2025): 서로 다른 대안 분기(`(?<x>a)|(?<x>b)`)에서 같은 그룹 이름을 허용하고 같은 분기 내 중복은 조기 `SyntaxError`로 유지하며(`MightBothParticipate`), `exec().groups`, `indices.groups`, 역참조 `\k<x>`, `$<x>` 치환이 일치한 분기의 캡처 값을 사용하게 한다.
  - 정규식 인라인 패턴 수정자(ES2025): `(?ims:...)`, `(?-ims:...)`, `(?ims-ims:...)` 그룹 내부에서만 `i`/`m`/`s` 플래그를 변경·해제하는 구문과 조기 오류(중복 플래그, 빈 수정자 `(?-:...)`, 허용되지 않는 플래그 `g`/`u`/`v`/`y`/`d`), 런타임 매칭(`UpdateModifiers`)을 구현한다.
  - 정규식 이스케이프(ES2025): `RegExp.escape(S)`(문자열 비강제 `TypeError`, 선두 영숫자 `\x..` 이스케이프, 구문 문자·공백·제어 문자·서로게이트 이스케이프)를 구현한다.
  구현: `js.builtins.stringarray.StringBuiltins`, `js.builtins.datajson.RegExpBuiltins`, `js.regexp.*`. 완료 조건: 구문 조기 오류·집합 연산·다중 문자 매칭·인라인 플래그·중복 그룹·이스케이프 왕복 시험이 JDK 6에서 통과한다.
  - [x] P29-07-a. `CodePoints`와 `StringBuiltins`에서 짝 없는 서로게이트 판정과 치환을 구현한다. 유효 쌍, 위치별 짝 없는 코드 유닛, 수신 객체의 문자열 변환과 기술자를 검증한다.
  - [x] P29-07-b. `RegExpFlags`, 정규식 파서·컴파일러·매처와 스크립트 내장 객체에 Unicode Sets를 구현한다.
    - [x] P29-07-b1. v, unicodeSets, u·v 충돌 및 전체 Unicode 실행 경로를 연결한다. 리터럴·생성자, 플래그 조회 순서, 전역·sticky·matchAll의 서로게이트 이동을 검증한다.
    - [x] P29-07-b2. v 클래스의 코드 포인트 집합, 중첩·교집합·차집합, 예약 문자의 문법을 구현한다. 대소문자 폴딩과 보완 집합 차이를 검증한다.
    - [x] P29-07-b3. `\q{...}`와 문자·문자열 집합의 결합 및 매칭을 구현한다. 긴 대안 우선과 백트래킹, 빈 대안·보완 제한과 EXC-15의 속성 거부를 검증한다.
  - [x] P29-07-c. 서로 배타적인 대안의 중복 캡처 이름을 허용한다. 동일 분기 조기 오류, 이름 역참조와 치환, 결과의 groups와 indices를 검증한다.
  - [x] P29-07-d. i·m·s 인라인 패턴 수정자를 구현한다. 플래그 조기 오류, 중첩 변경·복원, 범위와 백트래킹을 검증한다.
  - [x] P29-07-e. RegExp.escape를 구현한다. 타입, 첫 문자, 구문 및 예약 구두점, 제어·공백·서로게이트와 리터럴 왕복을 검증한다.
- [x] P29-08. ES2024~ES2026 Promise·Error·Math·JSON·Date 확장을 구현한다.
  - Promise 확장: `Promise.withResolvers()`(ES2024, 서브클래스 `NewPromiseCapability(this)` 지원), `Promise.try(callback, ...args)`(ES2025, 동기 반환·동기 throw·thenable 반환 모두 Promise로 귀결, 서브클래스 지원).
  - Error 확장(ES2026, `20.5.2.1`): `Error.isError(arg)` — 프로토타입 체인이 아닌 내부 오류 브랜드(`[[ErrorData]]`) 존재 여부를 판정하여 교차 realm `Error`는 `true`, `Object.create(Error.prototype)` 및 일반 객체·원시값·Proxy는 `false`를 반환한다(브라우저 `DOMException`에 대한 명세 요구도 함께 검증).
  - Math 확장(ES2026, `21.3.2.34`): `Math.sumPrecise(items)` — 이터러블에서 숫자를 읽어(비숫자는 즉시 `TypeError` + 이터레이터 닫기) 중간 반올림 손실 없이 무한 정밀도 합을 구한 뒤 IEEE 754 배정밀도로 한 번만 반올림한다(빈 입력 `-0`, 모두 `-0`이면 `-0`, `+Infinity`와 `-Infinity` 공존 시 `NaN`, `NaN` 포함 시 `NaN`, 실행 제한 단계 수 반영).
  - JSON 원문 접근(ES2026, `25.5`): `JSON.rawJSON(text)`(공백을 제외한 단일 원시 JSON 토큰만 허용하고 객체·배열·빈 문자열·잘못된 숫자/서로게이트는 `SyntaxError`, 동결된 null 프로토타입 원시 JSON 객체 반환), `JSON.isRawJSON(O)`, `JSON.stringify`의 rawJSON 원문 삽입, `JSON.parse` reviver 콜백의 3번째 인수 `context`(원시 토큰 노드에 `{ source }` 전달, 배열·객체이거나 상위 reviver가 교체한 값에는 빈 `{}` 전달)를 구현한다.
  - Date·시간대 오프셋 문자열 규격(ES2026, `21.4`·부속서 A.7): 시간대 오프셋 문자열 형식(`±HH:MM`, 초/소수점 등 규격 A.7)과 `Date.parse`/시간대 처리 규칙을 ES2026 본문과 대조·보완한다.
  구현: `js.builtins.meta.PromiseBuiltins`, `js.builtins.corelib.{ErrorLib,MathLib}`, `js.builtins.datajson.{JsonBuiltins,DateBuiltins}`, `js.date.*`, `js.text.*`. 완료 조건: 각 기능의 정밀도·경계·오류·이터레이터 정리 시험이 JDK 6에서 통과한다.
  - [x] P29-08-a. `PromiseBuiltins`에서 NewPromiseCapability를 사용해 withResolvers 및 try를 제공한다. 일반·하위·사용자 생성자, 반환·throw·thenable, 함수 호출 순서와 기술자를 검증한다.
  - [x] P29-08-b. `ErrorLib`, 기본 `ErrorBuiltins`, 브라우저 `DomExceptionObjects`에서 오류 내부 브랜드를 연결한다. 다른 realm, 원시값, 프로토타입 변조, 모방 객체, 프록시 및 Web IDL DOMException을 검증한다.
  - [x] P29-08-c. `MathLib`와 수치 연산 계층에 sumPrecise를 추가한다. 반올림·상쇄·오버플로우, 부호 있는 0, 비유한 값, 오류 시 이터레이터 닫기와 실행 제한을 검증한다.
  - [x] P29-08-d. `JsonBuiltins`와 JSON 텍스트 파서에서 원문 JSON 및 reviver 문맥을 구현한다.
    - [x] P29-08-d1. rawJSON, isRawJSON, stringify에 내부 브랜드와 토큰 원문 출력을 연결한다. 단일 원시 토큰과 구문 오류, 프로토타입·동결 상태, replacer·toJSON 호출 순서를 검증한다.
    - [x] P29-08-d2. JSON.parse에서 원문 위치가 있는 reviver context를 전달한다. 복합 값, 중복 키, 정밀 수치, 형제 속성의 교체·삭제, 빈 context와 기술자를 검증한다.
  - [x] P29-08-e. `js.date`에서 제17판의 시간대 오프셋과 Date 파싱을 대조한다.
    - [x] P29-08-e1. `TimeZoneOffsets`에서 A.7 문자열 판정과 나노초 오프셋을 구현한다. 콜론, 초·소수, 부호 및 초과 범위를 검증한다.
    - [x] P29-08-e2. `DateParser`와 `DateBuiltins`에 Date Time String Format과 호스트 시간대 적용을 연결한다. 날짜 전용, 현지 시간, 명시 오프셋, 경계와 기존 표준·비표준 형식을 검증한다.
- [x] P29-09. 이전 버전 ECMAScript(ES1~ES5.1, ES2015~ES2025) 하위 호환성 및 웹 호환(Annex B)을 전수 검증한다.
  - 상단 요구사항 `이전 버전의 ES 호환 필요`를 충족하기 위해 ES3/ES5 비엄격(sloppy) 코드(`var`/함수 선언 호이스팅, 매핑된 `arguments`와 `arguments.callee`, `with` 문과 `@@unscopables`, 생성자 프로토타입 체인, `eval`의 호출 환경 바인딩, ES3/ES5 표준 내장 메서드 전체)와 ES2015~ES2025 기능들이 ES2026 엔진 위에서 회귀 없이 함께 동작하는지 검증한다.
  - ECMA-262 제17판 2.2절 `Legacy` 조항 및 웹 브라우저 호환 부속서 B(`B.1` HTML 주석·느슨한 정규식 패턴, `B.2` `escape`/`unescape`·`String#substr`/HTML 메서드·`Date#getYear/setYear/toGMTString`·`RegExp#compile`·`__proto__`·`__defineGetter__` 계열, `B.3.1`~`B.3.5` 라벨/블록/if 함수 선언·catch `var`·`for-in` 초기화식, `B.3.6` `[[IsHTMLDDA]]` 정책, `B.3.7`~`B.3.9` 호스트 콜백·함수 호출 좌변 런타임 `ReferenceError`)를 본문과 대조하고 미비점을 보완한다.
  - 부속서 E·F에 명시된 구판 대비 표준 변경 사항(예: `ToNumber("0b10")`, `U+180E` 비공백, 함수 `length` configurable, `Object.keys` 등의 원시값 `ToObject` 강제 변환)은 최신 정본인 ES2026 의미를 따름을 시험과 문서로 고정한다.
  구현: `js.parser.*`, `js.interp.*`, `js.builtins.meta.LegacyBuiltins*`, 호환성 회귀 시험. 완료 조건: 구판(ES3/ES5)·부속서 B·판본 전이 적합성 시험 묶음이 JDK 6에서 통과한다.
  - [x] P29-09-a. `js.parser`와 `js.interp`의 Annex B 문법과 평가를 보완한다.
    - [x] P29-09-a1. B.3.5의 비엄격 for-in var 초기화식을 허용한다. 초기화·우변 평가 순서, 단일 평가, null/undefined, 중단과 재개, 엄격 코드와 잘못된 선언의 조기 오류를 검증한다.
    - [x] P29-09-a2. B.3.9의 함수 호출 대입 대상에 대한 구문과 런타임 ReferenceError를 연결한다. 대입·복합 대입·증감과 반복문 대상, 호출 부작용, 예외 순서와 엄격 코드의 조기 오류를 검증한다.
  - [x] P29-09-b. `ReflectBuiltins`에서 최신 판본에 없는 Reflect.enumerate를 제거하고 `EditionTransitionTest`에서 Annex E·F의 숫자 변환, 공백, 공개 프로퍼티, Date·RegExp 프로토타입 동작을 검증한다.
  - [x] P29-09-c. `js.regexp`에서 B.1.2의 느슨한 문법과 이후 판본의 정규식 동작을 검증한다.
    - [x] P29-09-c1. 초기 확장 문법, 리터럴과 생성자의 조기 오류, 다양한 플래그의 검색 시작·실패 시 인덱스 갱신을 확인한다.
    - [x] P29-09-c2. 뒤쪽 탐색을 역방향 평가와 대조한다. 반복·분기 우선순위, 역참조, 기존 캡처 및 단언과 섞인 경우를 검증한다.
  - [x] P29-09-d. B.3.6~8의 호스트 동작과 HTML 레거시 상태를 대조한다. 독립 엔진과 브라우저의 전역 객체·콜백 정책 및 오류 전파를 확인한다.
    - [x] P29-09-d1. B.3.6과 HTML의 `document.all`을 연결한다. 독립 엔진과 프록시에는 브랜드가 없고, 브라우저 컬렉션은 불리언·느슨한 비교·typeof, 호출, 이름과 인덱스 및 DOM 변경을 확인한다.
    - [x] P29-09-d2. B.3.8의 호스트 private 요소 추가 제한을 연결한다. 일반 객체에는 추가할 수 있고 브라우저 `WindowProxy`와 `Location`에는 예외가 발생하는지 검증한다.
    - [x] P29-09-d3. B.3.7의 Promise 작업 콜백이 등록 시 활성 스크립트와 호스트 설정을 유지하는지 확인한다. 독립 엔진의 기본 동작과 브라우저 모듈 해석, 오류 전파를 검증한다.
      - [x] P29-09-d3a. 실행 범위에 활성 스크립트·모듈 키를 연결한다. eval과 함수·모듈 재개에서 상대 import가 정의 위치를 사용하고 종료 시 범위가 복원되는지 확인한다.
      - [x] P29-09-d3b. 브라우저의 Promise 반응·thenable 콜백 기록에 등록 시 실행 범위와 incumbent settings를 보존한다. 지연 실행, 예외, 문서 기준 URL 대체를 검증한다.
  - [x] P29-09-e. `EsLegacyCompatTest`와 `AnnexB17ConformanceTest`에서 구판 문법·내장·부속서 B.1/B.2/B.3과 최신 기능의 혼합 실행을 검증하고, 발견한 차이와 보완 결과를 기능 표에 반영한다.
- [x] P29-10. 호스트·독립 엔진 경계 갱신과 ES2026 전체 적합성 대조를 완료한다.
  - 브라우저 `StructuredClone`(P20-09), Worker/AudioWorklet, 독립 엔진 `js.embed.JsEngine` 및 `javax.script`(P26)에서 ES2026의 모든 자료형(`Float16Array`, 가변/분리 `ArrayBuffer`, `SharedArrayBuffer`, `Error` cause/AggregateError, JSON 모듈 등)이 일관되게 동작하고 엔진 모듈의 무의존 경계(`engine-boundary`)가 유지되는지 검증한다.
  - `ConformanceTable`(전역·생성자·프로토타입·정적 메서드·접근자·심볼 프로퍼티의 존재, `name`, `length`, 속성 기술자, 프로토타입 사슬)을 ECMA-262 제17판(19~28장 및 부속서 B.2) 전체 목록으로 확장하고 허용 목록(`PENDING`)에 설명 없는 누락이 없게 한다.
  - JDK 6u45에서 엔진 단독 시험 전체, 브라우저 전체 회귀 시험, 예제 smoke, `tools/sourcecheck` 0 위반을 확인한다. `docs/FEATURE_MATRIX.md`(7절 및 13절 재집계), `docs/ARCHITECTURE.md`, `README.md`, `docs/PROGRESS.md`를 갱신한 뒤 P29를 완료 처리한다.
  - [x] P29-10-a. 내장 객체 표와 자체 검사기를 제17판 기준으로 갱신하고 발견한 구현 차이를 보완한다.
    - [x] P29-10-a1. 19~22장 및 B.2의 전역, 기본 객체, 숫자·날짜, 텍스트를 대조한다. 함수 이름·길이, 접근자 및 속성 기술자, 별칭 정체성과 프로토타입을 검사한다.
    - [x] P29-10-a2. 23~25장의 인덱스·키 컬렉션과 이진 데이터, Atomics, JSON을 대조한다. 신규·기존 생성자와 각 프로토타입의 전체 속성 표를 검증한다.
    - [x] P29-10-a3. 26~28장의 약한 참조, 이터레이터·제너레이터·Promise·Reflect·Proxy를 대조한다. 내부 프로토타입, 심볼과 제약 목록을 검증한다.
      - [x] P29-10-a3a. WeakRef·FinalizationRegistry·Promise·Reflect·Proxy의 프로퍼티와 생성자 계층을 대조한다. 선택 또는 확장 프로퍼티는 표에서 근거와 함께 관리한다.
      - [x] P29-10-a3b. Iterator와 헬퍼, Array·TypedArray·String·RegExp·Map·Set 이터레이터의 내부 프로토타입을 대조한다. 같은 프로토타입과 메서드가 공유되어야 하는 수신자를 검사한다.
      - [x] P29-10-a3c. 제너레이터·async 함수·async 제너레이터의 생성자와 프로토타입을 대조한다. Function 계열의 동적 생성, newTarget 및 중단·재개의 실행 결과를 검증한다.
      - [x] P29-10-a3d. Async-from-Sync 어댑터를 공용 내장 프로토타입에 연결한다. for await와 yield*가 next를 한 번 읽고 return·throw를 호출 시점에 조회하는지 확인한다.
  - [x] P29-10-b. 구조화 복제와 독립 엔진 경계를 보완한다. 가변 버퍼·뷰, Float16Array, 공유 버퍼 정책, Error cause·AggregateError, JSON 모듈을 호스트별 정상 진입점과 JSR 223에서 확인한다.
    - [x] P29-10-b1. 구조화 복제·전송에서 가변 버퍼의 최대 길이와 형식화 배열·DataView의 길이 추적을 보존한다. 분리·범위 이탈, 전송 전 재진입, 창·Worker·AudioWorklet 메시지를 검증한다.
    - [x] P29-10-b2. Error의 cause, AggregateError의 errors, 수신 렐름 프로토타입 및 공유·순환 참조를 구조화 복제에서 검증한다. 잘못된 호스트 객체는 DataCloneError를 확인한다.
    - [x] P29-10-b3. 독립 엔진 및 JSR 223의 최신 값과 JSON 모듈 로더 경계를 검증한다. Java 값 변환, 바이트·생명 주기 및 패키지 분리를 점검한다.
  - [x] P29-10-c. 브라우저 렐름 경계를 대조한다. 전역 `WindowProxy`의 정체성과 반사 연산, 타 렐름 eval이 사용하는 활성 모듈 레코드의 소유 렐름, 이벤트 속성의 중첩 실행, COOP/COEP와 공유 메모리 조건을 확인한다.
    - [x] P29-10-c1. `RealmExecution`과 `Interpreter`에서 활성 레코드의 소유 렐름을 모듈 로더와 연결한다. 타 렐름 eval과 Promise 콜백은 원문 소유 렐름에서 모듈을 불러오고, `PageScripts`의 이벤트 속성은 컴파일 문맥을 복제하지 않는지 확인한다.
    - [x] P29-10-c2. `WindowProxy`와 브라우징 문맥을 실제 주 문서 이동 및 프레임 시험으로 대조한다. 정체성, 동일·교차 오리진에서 프로토타입과 키·기술자, 이전 참조의 동작을 확인한다.
      - [x] P29-10-c2a. `WindowProxy`, `CrossOriginWindow`, `FrameApi`에서 숫자 프레임 인덱스와 교차 오리진 속성의 키·기술자를 확인한다. 실제 하위 프레임에서 허용·거부 및 프로토타입 변경 결과를 시험한다.
      - [x] P29-10-c2b. `TopContext`의 최상위 창 정체성을 `BrowserSession` 범위로 유지한다. 이동 전후 같은 프록시가 현재 전역 객체에 연결되는지, 파싱 중 새 문서 자체 접근과 취소된 이동을 검증한다.
    - [x] P29-10-c3. 문서와 Worker의 COOP/COEP 설정, `crossOriginIsolated`, 공유 메모리 노출과 전송을 헤더에 따라 시험한다. 응답 메타데이터, 페이지 및 Worker 설정과 `SharedMemoryScope`에 정책을 적용한다.
      - [x] P29-10-c3a. 최종 응답의 COOP·COEP 토큰과 신뢰 가능한 오리진을 검사해 페이지 및 스크립트 로더에 전달한다. 리디렉션·잘못된 토큰·헤더 중복·루프백 및 안전하지 않은 오리진을 검증한다.
      - [x] P29-10-c3b. 문서 요청에 COEP·CORP 제한을 적용한다. 교차 오리진의 no-cors 하위 리소스와 프레임, CORS 접근, credentialless의 쿠키와 캐시·리디렉션을 검증한다.
      - [x] P29-10-c3c. 창·Worker·AudioWorklet의 격리 권한과 공유 버퍼 유효 범위를 연결한다. 두 헤더를 가진 신뢰 가능한 문서와 Worker의 왕복, 헤더 누락·격리 불가 창의 생성자와 복제 오류, 독립 엔진 동작을 검증한다.
  - [x] P29-10-d. Java 6에서 정본의 Unicode 정규화와 ECMA-402 없는 기본 지역화 동작을 확인한다. Unicode 18 입력, 정규화 형식과 문자열·수치·날짜의 경계를 검증한다.
    - [x] P29-10-d1. `tools/unicodegen`과 엔진의 문자열 변환에 Unicode 18.0.0 정규화 자료를 연결한다. 정준·호환 분해와 재조합, 결합 문자 순서, 한글 및 UTF-16 경계와 네 정규화 형식을 UCD 전체 사례로 검증한다.
    - [x] P29-10-d2. Unicode 18의 정준 동치를 `localeCompare`에 반영하고, `Intl` 없는 문자열·숫자·BigInt·날짜·배열·형식화 배열의 기본 지역화 및 오류 순서를 검증한다.
  - [x] P29-10-e. JDK 6u45 엔진·브라우저 전체 회귀, 예제 smoke, 엔진 분리, sourcecheck를 실행하고 7절과 13절 및 사용자·구조·진행 문서를 갱신한다.
    - [x] P29-10-e1. `Statements`의 비엄격 for-in/of/await 호출 좌변을 제17판 §14.7.5.7에 맞춘다. 값을 하나 읽고 호출을 평가하며 호출 결과가 갑작스러워도 ReferenceError로 끝나고 이터레이터의 return을 부르지 않는지 검증한다. 중단과 재개 및 일반 좌변의 기존 닫기 규칙도 확인한다.
    - [x] P29-10-e2. RegExp의 일반 범주 축약형과 명시형의 /iv 접기 차이를 제17판 §22.2.2.9에 맞춘다. 캐노니컬 대표가 대문자인 문자와 소문자인 문자, 여집합 및 집합 연산을 검증한다.
    - [x] P29-10-e3. JRE 6 엔진·브라우저 전체 회귀와 패키징 시험을 실행하고, 확인한 실패를 진단해 해당 시험을 다시 통과시킨다. JSR 223 언어 판본 표기, 예제 smoke와 적합성 표·구조·사용자·인계 문서를 갱신한다.

P29 완료(2026-11-26). JDK 6u45에서 엔진 891건과 브라우저 3,737건이 통과했으며 실패는 0건이다. 선택 Opus 원본 12건과 오디오 믹서 2건은 해당 자료와 장치가 없어 건너뛰었다. 예제 7개, 전체 sourcecheck, 엔진 경계 및 패키징 시험을 확인했다. 적용 범위와 예외는 기능 표 7절과 13절, 실행 기록은 `docs/PROGRESS.md`에 있다.

### P30. 최상위 창 닫기 허용 설정(setRootWindowClosingEnabled)

선행 작업: P15, P20-02, P20-13, P21, P24, P27. 산출물: `SwingWebPanel.setRootWindowClosingEnabled(boolean)`/`isRootWindowClosingEnabled()`, 최상위 문서의 `window.close()`/`window.closed` 처리, 재정의할 수 있는 닫기 확장 지점, 계약 문서·기능 표·시험.

2026-11-26 사용자 요청으로 추가했다. `true`를 지정하면 SwingWebPanel에 띄운 웹페이지가 팝업이 아닌 본 창(컴포넌트의 최상위 문서)에서 `window.close()`를 호출해 창을 닫을 수 있고, 이때 `System.exit(0)`으로 프로그램을 바로 종료한다.

현재(2026-11-26 확인) 상태와 표준 동작은 다음과 같다.
- `window.close()`는 `js.host.WindowGlobals`에서 아무 동작도 하지 않는 함수이고, 최상위 창에는 `closed` 속성이 없다.
- 이 컴포넌트에는 팝업 창이 없다. `js.host.FrameApi`의 `window.open`은 새 창이 필요하면 null을 반환하고, `core.FrameNavigator`는 링크·폼의 `_blank`를 현재 문맥에서 연다.
- HTML Standard(Living Standard, 2026-11-26 갱신본 조회)의 `window.close()`는 스크립트가 닫을 수 있는(script-closable) 창만 닫고 그 밖의 호출은 무시한다.
  - 닫을 수 있는 창: 최상위 창이면서, 웹 콘텐츠가 만들었거나(`is created by web content`) 세션 이력 항목이 하나인 창이다.
  - 웹 콘텐츠가 만든 창: `window.open`의 새 창과 `_blank` 링크·폼으로 연 창 모두 해당한다. `noopener` 여부와 상관없다.
  - `closed`는 창이 없거나 "닫는 중(is closing)"이면 true이다.
  - 무시할 때 경고하라는 규정은 없다. Chromium은 "Scripts may close only the windows that were opened by them." 경고를 콘솔에 낸다.

따라서 기본값 `false`는 호스트가 만든 창을 스크립트가 닫지 못하게 하는 동작이고, `true`는 사용자가 연 본 창도 스크립트가 닫게 하는 프로젝트 확장이다.

P31과의 관계 검토(2026-11-26): P31에서는 팝업·`_blank` 탭 같은 "웹 콘텐츠가 만든 창"도 각각 SwingWebPanel이 된다. 처음 설계대로 "컴포넌트의 최상위 문서는 모두 본 창"으로 구현하면 다음 문제가 생긴다.
- 팝업의 `window.close()`가 `closeRootWindow()`를 거쳐 `System.exit(0)`으로 프로그램 전체를 끝낼 수 있다.
- 같은 오리진 팝업의 `opener.close()`가 프로그램을 끝낼 수 있다.
- `w = window.open(url); w.close()`처럼 로딩 중에 닫으면, "이동하면 예약 취소" 규칙 때문에 팝업이 닫히지 않는다.
- Swing 부품이 붙기 전의 팝업(P31-08-b)에는 닫기를 전달할 SwingWebPanel이 없다.
- 닫기 뒤의 `dispose()`가 언로드 이벤트를 두 번 보낼 수 있다.

아래 P30-01~03은 이 문제를 막도록 고친 구현 방안이다. P30에서 판정 구조와 두 갈래의 닫기 경로를 먼저 만들고, P31-08은 "웹 콘텐츠가 만든 창" 표시만 붙인다.

- [x] P30-01. 공개 API 계약을 `docs/API_CONTRACT.md` 5.23절(확장 메서드)과 2절 요약표·3절 초기 상태·5.13/5.14절의 유지·제거 표에 확정한다. `tools/webfetch`로 HTML Standard의 `window.close()`·`closed`·script-closable 정의를 조회하여 URL·조회 날짜를 기능 표에 고정한다. 기본안은 다음과 같다. 완료(2026-11-26): 계약 5.23절과 2·3·4절, 5.13/5.14절, 10절(C-ROOTCLOSE-1~8)에 확정했고, `tools/webfetch`로 조회한 판본(Last Updated 26 November 2026)을 기능 표 API-31에 고정했다. 아래 기본안을 그대로 채택했으며, 추가로 정한 것은 두 가지이다. 무시할 때의 콘솔 경고는 `warn` 수준으로 호출한 문서에 보낸다. 아무 일도 하지 않는 `back`/`forward`는 닫기를 취소하지 않는다.
  - 메서드와 상태: `public void setRootWindowClosingEnabled(boolean enabled)`, `public boolean isRootWindowClosingEnabled()`.
    - 생성 직후 값은 false이다. 어느 스레드에서나 호출할 수 있고, 바뀐 값은 다음 닫기 판정부터 적용한다.
    - 값이 바뀌면 속성 변경 알림(`PROPERTY_ROOT_WINDOW_CLOSING_ENABLED` = `"rootWindowClosingEnabled"`)을 EDT에서 발생시킨다.
    - `clean()`은 값을 유지한다(P01-15의 유지 대상에 추가). `dispose()` 뒤 변경은 `IllegalStateException`이고 조회는 마지막 값을 반환한다.
  - 창을 만든 주체: 표준의 "웹 콘텐츠가 만든 창" 표시를 창(최상위 문맥, `BrowserSession`)마다 기록하고, 이에 따라 닫을 수 있는지 판정한다.
    - 호스트가 만든 창: 공개 생성자로 만든 SwingWebPanel이다. desktopapp의 본 창과 사용자가 직접 연 탭·창이 여기에 해당한다. 이 설정이 말하는 "본 창"이 이것이며, `setRootWindowClosingEnabled(true)`일 때만 닫을 수 있다. 컴포넌트의 이력은 처음 `about:blank` 항목을 남기므로(P01-02) 표준의 "이력 항목 하나" 규칙은 적용하지 않는다.
    - 웹 콘텐츠가 만든 창: P31의 `window.open` 팝업과, `_blank` 링크·폼으로 연 탭·창이다. 이 설정과 상관없이 표준대로 닫을 수 있다.
    - P30에서는 이 구분과 판정 구조만 만든다. 이때 모든 창은 "호스트가 만든 창"이고, 웹 콘텐츠가 만든 창을 실제로 만드는 경로는 P31-08이 붙인다.
  - 호출한 쪽의 조건:
    - 공통(표준): 최상위 창의 `close()`만 처리하고, 하위 프레임 자기 자신의 `window.close()`는 무시한다. 이미 닫는 중이면 무시한다. 호출한 문서가 대상 창과 "familiar" 관계여야 하고, 샌드박스가 대상 창의 이동을 허용해야 한다.
    - 호스트가 만든 창에는 프로젝트 제한을 더한다. 닫으면 프로그램이 끝나기 때문이다.
      - 그 컴포넌트 안의 문서가 부른 경우만 받는다. 즉 최상위 문서 자신, 그리고 같은 오리진이며 샌드박스가 최상위 이동을 허용하는 하위 프레임의 `top.close()`이다.
      - 교차 오리진 하위 프레임의 `top.close()`는 무시한다. 다른 창의 스크립트도 무시한다(P31 팝업이 부르는 `opener.close()`, 이벤트 루프를 함께 쓰는 다른 창).
      - 표준은 교차 오리진 하위 프레임과 같은 오리진 팝업의 호출도 허용한다. 이 제한은 다른 문서가 프로그램 전체를 끝내지 못하게 하려는 정책이므로 계약에 근거를 적는다.
    - 웹 콘텐츠가 만든 창에는 표준 조건만 적용한다.
    - Worker와 AudioWorklet에는 해당하지 않는다.
  - 닫을 수 없는 경우: 아무 동작도 하지 않고 `closed`는 false로 남는다. 콘솔 리스너(P24)에 무시한 이유를 경고 수준으로 알린다. 표준에는 경고 규정이 없으며 Chromium과 같은 구현 선택이다.
  - 닫을 수 있는 경우(표준의 닫기 절차):
    - "닫는 중" 상태는 페이지가 아니라 창(`BrowserSession`/`TopContext`)에 둔다. `closed`는 표준대로 창이 없거나 닫는 중이면 true이다. 최상위 창의 `closed`와, 다른 창이나 프레임에서 보는 `WindowProxy`/`CrossOriginWindow`의 `closed`가 모두 같은 값(`BrowsingContext.isClosed()`)을 읽게 한다.
    - `close()`를 호출하면 즉시 닫는 중이 되고, 반복 호출은 무시한다.
    - 실제 닫기는 호출한 스크립트 작업과 마이크로태스크 검사점이 끝난 뒤, 그 창의 문서 큐 작업으로 수행한다. 사용자 요구의 "바로 종료"는 "호출한 스크립트 작업이 끝난 직후 종료"로 계약에 적는다.
    - 닫기 전에 언로드 절차(P20-13의 `beforeunload`/`pagehide`/`unload`)를 확인 대화 상자 없이 한 번 거친다. 그 뒤의 `dispose()`가 언로드 이벤트를 다시 보내지 않게 한다. `BrowserSession.unloadCurrentPage()`가 `clean()`/`dispose()`에서 이미 언로드 이벤트를 보내므로 중복을 막아야 한다.
    - 페이지 스크립트의 이동이나 진행 중인 로딩은 닫기를 취소하지 않는다. 표준과 같으며, `w = window.open(url); w.close()`나 `window.close(); location.href = ...` 같은 경우이다.
    - 닫기를 취소하는 것은 호스트의 조작뿐이다. Java의 `setPage`/`back`/`forward`/`refresh`/`setContent`, `clean()`, `dispose()`, JavaScript 비활성화, 그리고 호스트가 만든 창에서의 설정 해제(false)이다. 취소하면 닫는 중 상태를 풀고 `closed`는 다시 false가 된다.
    - 닫기 요청은 `SwingWebPanel` 인스턴스가 아니라 세션 수준의 닫기 처리기를 거쳐 EDT로 전달한다. P31-08-b의 팝업은 Swing 부품이 붙기 전에도 닫힐 수 있기 때문이다.
  - 닫는 동작(창을 만든 주체에 따라 다르다):
    - 호스트가 만든 창: EDT에서 `protected void closeRootWindow()`를 한 번 호출한다. 기본 구현은 `System.exit(0)`이다. `configureSsl`처럼 호스트와 시험이 재정의할 수 있다(예: desktopapp은 그 탭만 닫는다, P31-08). 재정의한 메서드가 반환하면 컴포넌트와 페이지는 그대로 남고 `closed`는 true를 유지하며, 이후 처리(`dispose()` 등)는 호스트가 정한다.
    - 웹 콘텐츠가 만든 창: `closeRootWindow()`와 `System.exit(0)`을 부르지 않는다. 그 창을 담은 쪽(P31-08-g의 기본 팝업 `JDialog`, desktopapp의 탭·창)에 알려 그 창만 닫고 `dispose()`한다. 부품이 붙기 전이면 붙이기를 취소한다.
  - 다른 설정과의 관계:
    - 이 설정은 웹 콘텐츠가 만든 창에 영향이 없으므로 팝업에 물려주지 않는다.
    - 이벤트 루프를 함께 쓰는 그룹(P31-08-a)에서도 동작하도록, 닫기 작업은 그 창의 수명 토큰에 묶는다. "문서 스레드 = 이 컴포넌트"를 가정하지 않는다(`isDocumentThread()`로 자기 세션을 판정하지 않는다).
- [x] P30-02. 구현한다. 완료(2026-11-26): 아래 항목을 구현했다. 구현 중 확인한 사실: 파싱 중의 인라인 스크립트는 문서 스레드가 아니라 로더 스레드에서 페이지 잠금을 쥐고 실행된다. 그래서 문서 큐의 순서만으로는 "호출한 작업 뒤"가 보장되지 않아, 닫기 작업이 호출한 작업의 페이지 잠금이 풀릴 때까지 기다리게 했다(`PageScripts.taskEndBarrier()`).
  - 스크립트 쪽:
    - `WindowGlobals`의 빈 `close`를 실제 구현으로 바꾸고 최상위 창에 `closed` 접근자를 추가한다.
    - `CrossOriginWindow`·`FrameApi`·`WindowProxy`의 `close`/`closed` 경로를 같은 판정에 연결한다.
  - 창 상태: "닫는 중" 상태와 "창을 만든 주체" 표시는 `BrowserSession`/`TopContext`에 둔다. `TopContext.isClosed()`는 지금 `session.isDisposed()`만 보므로, 닫는 중 상태도 반영하게 바꾼다.
  - 실행과 전달:
    - 판정과 예약은 문서 스레드에서 한다. 닫기 작업은 그 창의 수명 토큰에 묶어 문서 큐에 넣는다.
    - 결과는 세션 수준의 닫기 처리기를 거쳐 EDT로 전달한다. 호스트가 만든 창이면 `SwingWebPanel.closeRootWindow()`를 부르고, 웹 콘텐츠가 만든 창이면 그 창을 담은 쪽에 알린다(P31-08에서 연결).
    - EDT와 문서 스레드 사이에 순환 대기를 만들지 않는다.
  - 언로드 중복 방지: 언로드 이벤트를 한 번만 보내도록 닫기 경로와 `clean()`/`dispose()`의 언로드(`BrowserSession.unloadCurrentPage()`)를 정리한다.
  - 수명: 예약 상태가 페이지와 컴포넌트의 수거를 막지 않게 한다(P21).
- [x] P30-03. 검증하고 문서화한 뒤 P30을 완료 처리한다. 완료(2026-11-26): `RootWindowClosingTest` 6건, `core.WebContentWindowClosingTest` 1건이 JRE 6u45에서 통과했고, Maven `run-root-close-exit`가 별도 JVM의 종료 코드(허용 0, 미허용 대조 3)를 확인했다. `window.closed`가 읽기 전용 접근자가 되면서 전역 변수 이름으로 `closed`를 쓰던 기존 시험 스크립트 5곳의 변수 이름을 바꿨다(실제 브라우저에서도 그 대입은 무시된다). 실행 결과는 `docs/PROGRESS.md`에 있다.
  - 자동 검증(JRE 6): `closeRootWindow()`를 재정의한 시험 하위 클래스와 실제 `SwingWebPanel` 페이지(로컬 HTTP 서버 두 오리진, classpath)로 다음을 확인한다.
    - 기본값 false에서 호출을 무시하고 경고를 알리는지.
    - true에서 EDT에서 정확히 한 번 호출되고, 호출한 작업과 마이크로태스크가 끝난 뒤에 실행되는지. `closed` 값과 반복 호출, 인라인 핸들러·타이머·Promise 안의 호출.
    - 같은 오리진·다른 오리진 하위 프레임과 샌드박스 프레임의 `top.close()`, 프레임 자기 자신의 `close()`. 프레임에서 본 `top.closed`가 최상위 창의 `closed`와 같은지.
    - 페이지 스크립트의 이동과 진행 중인 로딩은 닫기를 취소하지 않는지(`window.close(); location.href = ...`). 호스트 조작(`setPage`·`clean()`·`dispose()`·JavaScript 비활성화·설정 해제)은 취소하고 `closed`가 false로 돌아오는지.
    - 닫기 뒤 `dispose()`를 불러도 `beforeunload`/`pagehide`/`unload`가 한 번만 오는지.
    - "웹 콘텐츠가 만든 창" 경로(P31 전 단계): 시험용으로 그 표시를 켠 세션에서 설정과 무관하게 닫히는지, `closeRootWindow()`가 불리지 않고 닫기 처리기만 불리는지.
    - JavaScript를 실행하지 않는 페이지, 폐기 뒤 수거.
  - 실제 종료 확인: 기본 구현의 종료는 시험이 JDK 6 `java`로 별도 JVM 프로세스를 띄워 종료 코드 0과 프로세스 종료를 확인한다. 외부 프로세스 실행은 시험 코드에만 둔다.
  - 문서: `docs/API_CONTRACT.md`, `docs/FEATURE_MATRIX.md`(API-31 행과 관련 행의 제약), README(신뢰할 수 없는 페이지에서 켜면 페이지가 프로그램을 종료할 수 있다는 경고), 예제를 갱신한다.

### P31. 데스크톱 웹 브라우저 서브 프로젝트(desktopapp)

선행 작업: P11, P19, P23, P24, P27, P30. 산출물: Maven 하위 모듈 `desktopapp`(Swing 기반 웹 브라우저 애플리케이션), JRE 6에서 `java -jar`로 실행되는 JAR와 실행 스크립트, 사용자 문서, 개발 중 필요해진 SwingWebPanel 추가 기능과 그 계약·시험.

2026-11-26 사용자 요청으로 추가했다. `desktopapp`은 SwingWebPanel을 이용해 만드는 Swing 기반 웹 브라우저이다. Maven 프로젝트로 만들고, Java 6 이상에서 동작해야 하며, 기본적인 웹 브라우저 기능을 모두 제공해야 한다.

사용자가 명시한 필수 기능은 다음과 같다.
- 제목 표시줄, 주소 표시줄
- 뒤로 가기, 앞으로 가기, 홈, 멈춤(로딩 중지), 새로고침 버튼
- 북마크, 메뉴
- 설정 화면(홈 화면, 기본 글꼴 등 변경)
- 상태 표시줄
- 탭 브라우징, 인쇄(2026-11-26 사용자 결정으로 필수 범위에 추가)

팝업 창 관련 사용자 결정(2026-11-26)은 다음과 같다. 구현 방안은 P31-08에 적었다.
- 스크립트가 연 창과 여는 창의 관계는 웹 브라우저와 같이 구현한다(`window.open`이 돌려준 창 객체로 팝업을 제어).
- 사용자 조작 없이 연 팝업은 기본적으로 차단한다. 이 설정은 SwingWebPanel의 메서드로 바꿀 수 있어야 한다.
- 팝업은 기본적으로 팝업 창에 연다. 데스크톱 앱의 설정에서 바꿀 수 있어야 한다.

개발 규칙은 다음과 같다.
- 개발 중 SwingWebPanel에 기능이 필요하면 SwingWebPanel도 함께 수정한다.
  - 새 공개 메서드는 `docs/API_CONTRACT.md`의 확장 메서드 절과 기능 표에 행을 추가한다.
  - 기존 계약과 기본 동작은 바꾸지 않는다. 새 기능은 호스트가 켜거나 재정의할 때만 동작하게 한다. 예외는 사용자가 기본 동작을 정한 경우뿐이다. 현재 예외는 팝업 하나로, 사용자 조작으로 연 `window.open`은 기본 팝업 창에 열고 조작 없이 연 것은 차단한다(P31-08-f·g). 예외는 계약 문서에 바뀐 기본 동작으로 적는다.
  - SwingWebPanel 쪽 시험과 함께 검증한다.
- 데스크톱 앱 코드에도 상단 "주의사항"과 공통 작업 규칙을 그대로 적용한다(Java 6/JRE 6 동작, 외부 라이브러리·네이티브 코드·`com.sun`/`sun` 금지, 영어·한국어 Javadoc, 한국어 주석, 파일 인코딩, commit 규칙).
- 앱은 SwingWebPanel의 공개 API와 보호 확장 지점만 사용하고 내부 패키지(`core`, `js`, `layout` 등)를 직접 참조하지 않는다.

이미 있어 바로 사용할 수 있는 SwingWebPanel 기능(2026-11-26 확인)은 다음과 같다.
- 이동과 이력: `setPage`/`getPage`, `back(int)`/`forward(int)`, `getHistories()`/`getHistoryIndex()`, `refresh(boolean)`, `stop()`
- 상태: `getTitle()`·`PROPERTY_TITLE`, `getStatusText()`/`getProgress()`와 속성 알림, `HyperlinkListener`
- 표시와 원문: `setZoom`/`getZoom`, `getContent()`/`getMimeType()`
- 설정과 수명: `setJavascriptEnabled`, `setUserAgent`, `clean()`/`dispose()`
- 확장 지점: `ConsoleListener`, `getDownloadDirectory()`·`createDownloadPopup()` 재정의

- [x] P31-01. 범위, 구조, SwingWebPanel 보완 목록을 확정하고 `docs/progress/desktopapp.md`에 기록한다. 완료(2026-11-26): 아래 기본안을 채택해 `docs/progress/desktopapp.md` 1~5절에 기록했다. 보완 후보의 결정은 다음과 같다. (a)(b)(d)(e)(f)(g)(h)는 추가한다. (c) 로딩 중 여부는 추가하지 않고 `getProgress() != 100`으로 판정한다. (f)·(g)는 쿠키 저장소를 나타내는 공개 타입 하나로 함께 만든다. UI 글은 영어와 한국어를 함께 두고 JVM 로캘로 고른다. "문서·도구 연결"은 모듈이 생기는 P31-02에서 함께 처리한다.
  - 범위: 필수 기능(탭 브라우징과 인쇄 포함) 외에 기본 웹 브라우저 기능으로 다음을 함께 제공하는 것을 기본안으로 한다. 새 창, 팝업 창, 다운로드(기존 다운로드 팝업과 저장 폴더 설정), 확대·축소, 페이지 원본 보기, 페이지 내 찾기, 세션 방문 기록 목록, 키보드 단축키, 개인 정보 삭제, 콘솔 보기.
  - 모듈:
    - 저장소 루트의 `desktopapp/` 디렉터리를 부모 POM의 `<modules>`에 추가한다. artifactId는 `swingwebpanel-desktopapp`, 패키지는 `org.duckdns.hjow.swingwebpanel.desktopapp`을 기본안으로 한다.
    - 제품 모듈 `swingwebpanel`에만 의존하고(외부 라이브러리 없음), 부모 POM의 JDK 6 `javac` 설정을 재사용한다. 제품 JAR(`swingwebpanel.jar` 등)에는 포함하지 않는다.
    - 실행 JAR는 SwingWebPanel 클래스를 합친 단일 JAR(예: `swingwebpanel-desktopapp.jar`, `Main-Class` 지정)로 만들어 JRE 6에서 `java -jar`로 실행되게 한다.
    - 실행 스크립트 `desktopapp/run.sh`(UTF-8)·`run.bat`(MSWIN949), 사용자용 `desktopapp/README.md`(한국어), AI용 `desktopapp/AGENTS.md`를 둔다.
  - 구조: 창·탭·도구 모음·메뉴 같은 화면 부품과, 주소 해석·설정·북마크·창과 탭 관리 같은 모델/제어 계층을 분리하여 모델/제어 계층을 headless 시험으로 검증할 수 있게 한다. 탭 하나가 SwingWebPanel 하나를 가지며, 창의 도구 모음·주소 표시줄·상태 표시줄·제목은 활성 탭에 연결한다. 모든 Swing 조작은 EDT에서 하고 SwingWebPanel 호출 규칙(P01-04)을 따른다.
  - 사용자 데이터: 설정·북마크·창 위치를 `${user.home}/.swingwebpanel/desktopapp/` 아래 UTF-8 파일로 저장하는 것을 기본안으로 한다. Java 객체 직렬화는 쓰지 않는다. 임시 파일에 쓴 뒤 교체하고, 읽기에 실패하면 손상된 파일을 보존한 채 기본값으로 시작한다. 브라우저 캐시와 localStorage의 위치(P16)는 바꾸지 않는다.
  - SwingWebPanel 보완 후보(2026-11-26 확인): 실제 필요 여부는 구현 중 확인하고 추가·제외 근거를 기록한다.
    - (a) 기본 글꼴 설정: `layout.FontResolver`가 `serif`/`sans-serif`/`monospace`를 Java 논리 글꼴에 정적으로 대응시키고, 기본 글꼴 크기가 고정이다.
    - (b) 새 창 요청을 호스트에 넘기는 확장 지점과 여는 창·팝업의 관계: 현재 `window.open`은 새 창이 필요하면 null을 반환하고, 링크·폼의 `_blank`는 현재 문맥에서 이동한다. 문서 스레드는 컴포넌트마다 하나이다(`core.NavigationController`의 `swingwebpanel-document-N`). 팝업 차단 설정 메서드와 기본 팝업 창도 여기에 포함한다. 구현 방안은 P31-08.
    - (c) 로딩 중 여부 조회와 속성 변경 알림.
    - (d) 페이지 내 찾기.
    - (e) 호스트가 실행하는 편집 명령(복사·붙여넣기·모두 선택)의 공개 여부.
    - (f) 쿠키 삭제: `clean()`은 계약상 쿠키를 유지한다.
    - (g) 탭·창 사이의 쿠키 공유: 쿠키 저장소가 컴포넌트마다 따로 있어서(P01-11, `core.BrowserSession`은 저장소를 받는 생성자가 있지만 `SwingWebPanel`에서 지정할 수 없다) 한 탭의 로그인이 다른 탭에 보이지 않는다. 호스트가 여러 컴포넌트에 같은 쿠키 저장소를 지정하는 선택적 API를 추가하고, 기본값(컴포넌트별 저장소)과 `getCookies()`·`clean()`의 기존 계약은 유지한다. HTTP 캐시 공유 여부도 함께 정한다.
    - (h) 인쇄: 현재 실제 인쇄와 쪽 나눔 배치가 없고, `window.print()`는 빈 함수이며 `beforeprint`/`afterprint`는 이벤트 처리기 속성만 있다. `@page`는 CSSOM으로만 해석한다(P10-08-a). P31-10에서 인쇄 API를 추가한다.
  - 문서·도구 연결: `tools/sourcecheck`의 검사 경로, `docs/ARCHITECTURE.md`의 모듈 표, 루트 README의 모듈 안내에 `desktopapp`을 추가한다.
- [x] P31-02. 모듈 골격을 만든다. 완료(2026-11-26): `desktopapp/`(POM, `Main`, `BrowserApp`, `ui.BrowserWindow`, 조립 설명 `src/assembly/app.xml`, `run.sh`/`run.bat`, `README.md`/`AGENTS.md`)를 만들고 부모 POM에 등록했다. 시험은 엔진 시험 JAR의 자체 실행기로 JDK 6에서 실행한다. `mvn -B -o -pl desktopapp -am "-Dtest.filter=desktopapp" verify`에서 앱 시험 3건 통과, `run-app-smoke`가 JDK 6u45의 `java -jar swingwebpanel-desktopapp.jar --smoke`를 통과했다. 실행 JAR에 `Main-Class`가 있고 제품 JAR에는 앱 클래스가 없다. `tools/sourcecheck` 기본 경로에 `desktopapp`을 넣었고 위반 0건이다. P31-01의 "문서·도구 연결"도 여기서 처리했다.
  - POM, 진입 클래스(`main`), 빈 브라우저 창(`about:blank`의 `SwingWebPanel`을 `JScrollPane`에 담은 창)을 만든다.
  - 시험 실행을 연결한다. 기존 자체 시험 실행기를 재사용하거나 같은 규칙의 실행기를 두고 JDK 6 `java`로 실행한다.
  - 실행 JAR 패키징과 실행 스크립트를 만든다.
  - 완료 조건: JDK 6 대상 Maven 빌드(`mvn -o verify` 포함), JRE 6의 `java -jar` 실행, 제품 JAR에 desktopapp 클래스가 없음, sourcecheck 0 위반.
- [x] P31-03. 주 창과 탐색 도구 모음을 구현한다. 완료(2026-11-26): `ui.NavigationBar`(아이콘 버튼, 주소 표시줄, 이력 메뉴), `ui.StatusBar`, `ui.BrowserTab`, `ui.BrowserWindow`, `model.AddressInput`, `model.Settings`, `Texts`(영어·한국어 UI 글)를 만들었다. `BrowserWindowTest` 4건과 `AddressInputTest` 4건이 JRE 6u45에서 통과했다(로컬 파일 페이지와 루프백 HTTP 서버 사용, 버튼은 `doClick()`). 실제 창을 띄워 화면 캡처로 배치를 확인했다. 아래 기본안과 다른 점: 읽는 중인 주소는 페이지가 도착하기 전에도 주소 표시줄에 보이고(멈추면 이전 페이지 주소로 돌아간다), 열 수 없는 글은 주소 표시줄에 남겨 고칠 수 있게 했으며, 파일 경로는 파일 시스템을 조회하지 않고 주소로 바꾼다(UNC 경로에서 화면이 멈추지 않게). 확대 비율은 상태 표시줄 오른쪽에 보인다. 실제 마우스·키보드 입력 확인은 P31-11에 남는다.
  - 제목 표시줄: 문서 제목(`getTitle()`, `PROPERTY_TITLE`)을 보이고, 제목이 없으면 주소를 보인다. 뒤에 앱 이름을 붙인다.
  - 주소 표시줄:
    - 현재 주소(`PROPERTY_PAGE`)와 동기화하되, 사용자가 편집 중인 입력은 덮어쓰지 않는다. Enter로 이동하고 Esc로 원래 주소로 되돌린다.
    - 입력 정규화: 스킴이 있으면 그대로 쓴다. 스킴 없는 호스트·주소에는 `https://`를 붙인다(실패하면 SwingWebPanel의 HTTP 재시도, P04-08). 로컬 파일 경로는 `file:` URI로 바꾼다. 검색어로 보이는 입력은 설정의 검색 주소 서식으로 바꾼다(기본값 없음, 비어 있으면 안내).
    - 차단된 스킴은 SwingWebPanel의 오류 화면을 그대로 보여 준다.
  - 뒤로·앞으로 버튼: `getHistories()`/`getHistoryIndex()`로 활성화 상태를 갱신한다. 버튼의 목록(드롭다운)에서 고른 항목으로 `back(n)`/`forward(n)` 이동한다.
  - 홈 버튼은 설정의 홈 페이지로 이동한다. 멈춤 버튼은 `stop()`을 호출하며 로딩 중에만 활성화한다. 새로고침 버튼은 `refresh()`를 호출하고, Shift 클릭은 `refresh(true)`를 호출한다.
  - 상태 표시줄: 상태 문구(`getStatusText()`, `PROPERTY_STATUS_TEXT`), 진행 막대(`getProgress()` 0~100, -1이면 indeterminate), 확대 비율을 보인다. 링크 위에 마우스가 있으면 `HyperlinkListener`의 ENTERED/EXITED로 링크 주소를 보인다.
  - 완료 조건: 실제 페이지 이동·로딩·오류 페이지에서 각 부품이 올바르게 갱신되는지 JRE 6 통합 시험으로 확인한다.
- [x] P31-04. 탭 브라우징을 구현한다. 완료(2026-11-27): 하위 a·b.
  - 탭 부품: `JTabbedPane`과 Java 6의 탭 부품(`setTabComponentAt`)으로 탭마다 제목(없으면 주소), 로딩 표시, 닫기 단추를 보인다. 긴 제목은 줄이고 전체 제목은 도구 설명으로 보인다.
  - 탭 동작: 새 탭(설정의 새 탭 페이지: 빈 페이지 또는 홈), 탭 닫기, 닫은 탭 다시 열기(창마다 최근 닫은 탭의 주소 목록), 탭 전환(클릭, 단축키), 링크를 새 탭에서 열기(가운데 클릭, Ctrl+클릭, 링크 문맥 메뉴)를 제공한다.
  - 활성 탭 연결: 탭을 바꾸면 제목 표시줄·주소 표시줄·뒤로/앞으로/멈춤 상태·상태 표시줄·확대 비율을 그 탭의 SwingWebPanel 상태로 바꾼다. 비활성 탭의 속성 변경 알림은 그 탭의 제목과 로딩 표시에만 반영한다.
  - 탭 수명: 탭을 닫으면 그 SwingWebPanel을 `dispose()`한다. 창의 마지막 탭을 닫으면 창을 닫는다. 창을 닫을 때 탭이 여러 개이면 확인하는 설정을 둔다.
  - 비활성 탭: 페이지는 계속 실행된다. 화면에 보이지 않는 탭의 `document.visibilityState`/`visibilitychange`가 SwingWebPanel의 화면 표시 상태 연결(`isShowing()`, P20-13)대로 바뀌는지 확인한다.
  - 탭 사이 공유: 같은 프로세스의 탭과 창은 쿠키를 공유한다(P31-01의 보완 후보 (g)). sessionStorage는 탭(컴포넌트)마다 따로 두고, localStorage는 프로세스 공용(P16)이다.
  - [x] P31-04-a. 탭 부품, 탭 동작(새 탭, 닫기, 닫은 탭 다시 열기, 전환), 활성 탭 연결, 탭 수명, 비활성 탭, 탭 사이 공유. 입력: 파일·루프백 HTTP 페이지를 연 여러 탭. 기대: 위 항목의 동작. 구현: `ui.BrowserWindow`, `ui.BrowserTab`, `ui.TabHeader`, SwingWebPanel의 `CookieJar`(계약 5.24)와 살아 있는 문서 제목(계약 5.25). 완료(2026-11-27): desktopapp `BrowserTabsTest` 4건과 브라우저 `CookieJarTest` 4건·`LiveTitleTest` 3건이 JRE 6u45에서 통과했다. 탭 전환은 메서드와 탭 클릭으로 하며 단축키는 P31-05에서 메뉴와 함께 건다. 구현 중 `getTitle()`이 확정 시점의 제목에서 멈추는 것을 발견해 살아 있는 문서의 제목을 따르게 고쳤다.
  - [x] P31-04-b. 링크를 새 탭에서 열기. 입력: 링크의 가운데 클릭, Ctrl+클릭, 링크 문맥 메뉴의 "새 탭에서 열기". 기대: 설정에 따라 배경 또는 활성 새 탭에 그 주소가 열리고 현재 탭은 그대로이다. 구현: P31-08의 새 브라우징 문맥 확장 지점("먼저 구현하는 부분")에 연결한다. 완료 조건: 실제 AWT 마우스 이벤트를 쓰는 창 시험 통과. 이 하위 항목이 끝나야 P31-04 상위 항목을 체크한다. 완료(2026-11-27): `SwingWebPanel.openNewWindow(WindowRequest)`(USER 요청)를 `ui.TabPanel`·`BrowserWindow.windowRequested` 가 받아 새 탭(설정 `tabs.selectNew` 에 따라 배경·활성)이나 새 창(Shift+클릭)을 열고, 링크의 문맥 메뉴(`BrowserWindow.contextMenu`)가 새 탭·새 창에서 열기와 주소 복사를 제안한다. `ui.PopupsTest.testLinksOpenInNewTabsAndWindows` 가 화면 밖에 보인 창에 실제 AWT 마우스 이벤트를 보내 확인한다(JRE 6u45). 문맥 메뉴는 페이지가 `contextmenu` 를 취소해도 보인다(한계).
- [x] P31-05. 메뉴와 단축키를 구현한다. 기본안은 다음과 같다. 완료(2026-11-27): 하위 a·b. 북마크·설정·찾기·인쇄·원본·콘솔·방문 기록·개인 정보 삭제 항목은 메뉴에 자리가 있고, 그 명령은 각 기능의 계획 항목(P31-06~10)에서 구현한다.
  - 파일: 새 탭(Ctrl+T), 새 창(Ctrl+N), 위치 열기(Ctrl+L), 파일 열기(Ctrl+O), 페이지 저장(Ctrl+S, `getContent()` 원문을 UTF-8로 저장), 페이지 설정, 인쇄 미리 보기, 인쇄(Ctrl+P), 탭 닫기(Ctrl+W), 창 닫기(Ctrl+Shift+W), 끝내기
  - 편집: 복사, 붙여넣기, 모두 선택, 찾기(Ctrl+F)
  - 보기: 도구 모음·상태 표시줄 표시, 확대(Ctrl+=)·축소(Ctrl+-)·원래 크기(Ctrl+0), 페이지 원본(Ctrl+U), 콘솔
  - 이동: 뒤로(Alt+←), 앞으로(Alt+→), 홈(Alt+Home), 새로고침(F5), 캐시 무시 새로고침(Ctrl+F5), 멈춤(Esc), 방문 기록
  - 탭: 다음 탭(Ctrl+Tab, Ctrl+PageDown), 이전 탭(Ctrl+Shift+Tab, Ctrl+PageUp), 번호로 탭 선택(Ctrl+1~8, Ctrl+9는 마지막 탭), 닫은 탭 다시 열기(Ctrl+Shift+T)
  - 북마크, 도구(설정, 개인 정보 삭제), 도움말(정보: 앱·SwingWebPanel·Java 판)
  - 메뉴 단축키와 페이지의 키 입력(입력란 편집, 한글 IME 조합, 페이지의 `keydown` 처리, 페이지 안의 Tab 포커스 이동)이 충돌하지 않는 규칙을 정하고 검증한다.
  - [x] P31-05-a. SwingWebPanel의 호스트 편집 명령 `copy()`/`cut()`/`paste()`/`selectAll()`(보완 후보 (e))과, 컴포넌트가 스스로 명령으로 처리하는 키(복사·모두 선택·붙여넣기·확대, 편집 가능한 곳의 편집 단축키)의 `KeyEvent` 소비. 계약 5.26, 기능 표 API-34. 진행(2026-11-27): 구현했고 `core.EditCommandsTest` 5건이 JRE 6u45에서 통과했다. 완료(2026-11-27): 키 소비를 바꾼 뒤의 전체 회귀(`mvn -B -o verify`, JDK 6u45)에서 엔진 892건 통과, 브라우저 3,845건 통과·1건 실패·12건 건너뜀. 실패 1건은 P22-16-c4에 기록된 기존 실패(`WebAudioOutputComponentTest.testDefaultOutputLetsAContextRunWithoutAScriptError`)이다.
  - [x] P31-05-b. 메뉴 막대와 명령(`ui.Commands`, `ui.BrowserMenu`, `BrowserWindow.perform`), 가속 키와 추가 키 바인딩, 페이지 저장(`model.PageFiles`), 확대 단계(`model.ZoomSteps`), 키 충돌 규칙의 검증. 초안은 `docs/progress/desktopapp.md` 7.4절에 적은 설계를 따른다. 북마크·설정·찾기·인쇄·원본·콘솔 항목은 각 기능의 계획 항목(P31-06~10)이 메뉴에 더한다. 완료(2026-11-27): `BrowserMenuTest` 3건(메뉴 항목, 페이지 저장·파일 열기·편집 명령, 키와 그 충돌)과 `PageFilesTest` 3건이 JRE 6u45에서 통과했다. 7.4절의 시험 방법은 실제와 달라 고쳤다(Swing은 포커스를 받을 수 없는 창에 창 전체 키 바인딩을 등록하지 않는다).
- [x] P31-06. 북마크를 구현한다. 완료(2026-11-27): `model.BookmarkNode`/`BookmarkModel`/`BookmarkStore`/`BookmarkHtml`/`TextFiles`, `ui.BookmarkDialog`, 북마크 메뉴. `BookmarkModelTest` 3건과 `BookmarksTest` 3건이 JRE 6u45에서 통과했다. 아래 기본안과 다른 점: 가져온 북마크는 파일 이름을 딴 새 폴더에 넣는다. 폴더로 옮기기는 목록에서 폴더를 고르는 방식이다(끌어다 놓기는 없다). 북마크 메뉴에서는 그냥 누르면 현재 탭, Ctrl 을 누르고 누르면 새 탭, Shift 를 누르고 누르면 새 창에서 연다.
  - 현재 페이지 추가(Ctrl+D, 제목·주소, 중복 확인), 열린 모든 탭을 한 폴더에 추가, 북마크 메뉴에서 현재 탭·새 탭·새 창으로 열기.
  - 관리 창: 이름·주소 편집, 삭제, 순서 변경, 폴더.
  - 같은 프로세스의 모든 창이 하나의 북마크 모델을 공유하여 변경을 즉시 반영한다.
  - UTF-8 파일로 저장한다. 임시 파일에 쓴 뒤 교체하고, 손상되면 파일을 보존한 채 빈 목록으로 시작한다.
  - Netscape 북마크 HTML 형식 가져오기/내보내기를 기본안으로 포함한다. 가져올 때 HTML을 실행하지 않고, 내보낼 때 이스케이프를 지킨다.
- [x] P31-07. 설정 화면을 구현한다. 완료(2026-11-27): `model.Settings`(항목과 형식 있는 조회), `SettingsStore`(`settings.properties`), `SessionStore`(`session.txt`), `ui.SettingsDialog`, 탭별 적용(`BrowserTab.applySettings`), 시작 페이지와 세션 복원(`BrowserApp.start`), 창 위치 기억. SwingWebPanel에 컴포넌트별 기본 글꼴 API를 추가했다(계약 5.27, 기능 표 API-35). 브라우저 `DefaultFontsTest` 5건, 앱 `SettingsStoreTest` 4건·`SettingsTest` 4건이 JRE 6u45에서 통과했다. 팝업 차단·열 위치와 인쇄 항목은 설정값과 대화 상자의 컨트롤까지이며, 동작은 P31-08·P31-10에서 연결한다.
  - 항목(기본안):
    - 홈 페이지(현재 페이지 사용, 빈 페이지 사용), 시작 시 열 페이지(홈/빈 페이지/지난번 창과 탭 복원), 새 탭 페이지(빈 페이지/홈)
    - 탭: 링크를 새 탭에서 열 때 그 탭으로 바로 전환할지, 탭이 여럿인 창을 닫을 때 확인할지
    - 인쇄: 배경색·배경 이미지 인쇄 여부, 머리글·바닥글(제목, 주소, 쪽 번호, 날짜) 표시 여부
    - 기본 글꼴: 표준·serif·sans-serif·monospace 글꼴 이름과 기본·고정폭 크기. 설치된 글꼴 목록에서 고르고 미리보기를 보인다.
    - JavaScript 사용
    - 스크립트의 본 창 닫기 허용: P30의 `setRootWindowClosingEnabled`에 연결하고, 신뢰할 수 없는 페이지에 대한 경고 문구를 보인다.
    - User-Agent(비우면 기본값), 다운로드 폴더(`getDownloadDirectory()` 재정의), 기본 확대 비율, 검색 주소 서식
    - 팝업 차단: 기본 켬. 열린 모든 탭과 창의 `setPopupBlockingEnabled`(P31-08-f)에 적용한다.
    - 스크립트가 연 창(팝업)을 열 위치: 팝업 창(기본), 새 창, 새 탭 중 선택(P31-08-g).
    - 링크·폼의 새 창 요청(`target="_blank"` 등)과 링크 가운데 클릭을 열 위치: 새 탭(기본), 새 창 중 선택. 문맥 메뉴의 "새 탭에서 열기"·"새 창에서 열기"는 항상 그 위치에 연다.
  - 적용: 확인을 누르면 열린 모든 창과 탭에 즉시 적용하고 저장한다. 취소하면 아무것도 바꾸지 않는다.
  - 기본 글꼴은 SwingWebPanel에 컴포넌트별 글꼴 설정 API를 추가하여 적용한다.
    - 작성자 CSS가 글꼴을 지정하지 않은 내용(`font-family` 초기값과 일반 글꼴 이름, `font-size: medium`)에 쓰인다.
    - 값을 바꾸면 스타일을 다시 계산하고 다시 배치·그린다.
    - 웹 글꼴(`@font-face`)과 작성자가 지정한 글꼴에는 영향이 없다. `clean()` 뒤에도 유지되며, 다른 컴포넌트에 영향을 주지 않는다(정적 공유 상태 금지).
    - 오류 화면, `text/plain`·Markdown 표시, 일반 글꼴 이름을 쓰는 캔버스 글꼴에 적용할 범위도 정한다.
- [x] P31-08. 새 탭·새 창·팝업과 창·탭 닫기를 구현한다. 완료(2026-11-27): 하위 a~g. 계약 5.28, 기능 표 API-36, 설계와 기본안에서 바꾼 점은 `docs/progress/desktopapp.md` 7.7절. 기본안과 다른 점: (1) 팝업의 컴포넌트는 세션을 먼저 만들지 않고 `createPopupPanel(PopupSeed)` 로 스크립트의 스레드에서 곧바로 만든다. (2) 샌드박스 문서는 `allow-popups-to-escape-sandbox` 가 있을 때만 새 창을 연다(샌드박스 상속은 구현하지 않았다). (3) 파싱 중의 `window.open` 은 관계없는 창을 열고 null 을 준다. (4) 창이나 탭 하나를 닫을 때 localStorage 를 남기는 `disposeKeepingStorage()` 를 추가했다.
  - 확장 지점: SwingWebPanel에 새 브라우징 문맥 요청을 호스트에 넘기는 확장 지점(보호 메서드 또는 리스너)을 추가한다.
    - 대상: 링크·폼의 `target="_blank"`나 없는 이름, 사용자의 "새 탭에서 열기"·"새 창에서 열기"(Ctrl/Shift/가운데 클릭, 링크 문맥 메뉴), `window.open`의 새 창.
    - 페이지가 요청한 창(`window.open`, 링크·폼의 `_blank`와 없는 이름)은 SwingWebPanel의 요청 객체로 만들어, P30의 "웹 콘텐츠가 만든 창" 표시를 붙인다. `noopener`여도 같다. 그래야 그 창의 `window.close()`가 표준대로 그 창만 닫는다. 사용자가 고른 "새 탭에서 열기"·가운데 클릭으로 연 창은 "호스트가 만든 창"이다.
    - 호스트가 재정의하지 않으면 스크립트가 연 창은 SwingWebPanel이 기본으로 제공하는 팝업 창에 연다(P31-08-g). 링크·폼의 `_blank`는 지금처럼 현재 문맥에서 이동하고, 호스트가 새 창 요청을 처리할 때만 새 탭·새 창으로 연다.
  - 먼저 구현하는 부분: 여는 창과의 관계가 필요 없는 경로(링크·폼의 `_blank`, 사용자의 새 탭·새 창 열기)를 새 탭 또는 새 창으로 연결한다. 표준대로 `_blank` 링크는 `noopener` 의미로 연다.
  - **사용자 결정(2026-11-26)**: `window.open`은 웹 브라우저와 같이 새 창의 `WindowProxy`를 돌려주고, 여는 창은 그 객체로 팝업을 제어할 수 있어야 한다(`w.document` 접근·변경, `w.document.write`, `w.location` 이동, `w.close()`/`w.closed`, `w.postMessage`, 팝업 쪽의 `window.opener`, 이름 있는 창의 재사용). `noopener`와 같은 의미로 줄여 구현하는 안은 채택하지 않는다.
  - 검토 결과(2026-11-26):
    - 걸림돌: 같은 오리진의 창 사이 접근은 동기적이다(`w.document.body.innerHTML = ...`). 그런데 문서 스레드는 컴포넌트마다 하나이고, DOM과 실행 환경은 그 스레드만 바꿀 수 있다(P03-04). 그래서 서로 다른 스레드의 문서에 직접 접근하는 방식은 쓸 수 없다. 다른 스레드에 동기 호출을 보내고 기다리는 방식은 서로 기다리다 멈출(교착) 위험이 있고, 객체 정체성도 지킬 수 없어서 채택하지 않는다.
    - 프레임이 이미 쓰는 방식: 프레임은 같은 컴포넌트의 문서 스레드에서 실행된다. 창마다 정체성이 유지되는 `WindowProxy`를 두고(`js.host.WindowProxy`), 교차 오리진이면 제한된 창(`CrossOriginWindow`)을 쓰며, 실행 중인 realm을 추적한다(P29-02-h2). 이 방식으로 다른 realm의 문서에 동기적으로 접근한다.
    - 채택안: 표준의 구조와 같이, opener 관계로 이어진 창들(브라우징 문맥 그룹)이 **문서 스레드(이벤트 루프)를 하나 공유**하게 한다. 그러면 팝업은 별도 SwingWebPanel(자기 이력·상태·화면·공개 API)이면서도 여는 창과 같은 스레드에서 실행되므로, 프레임과 같은 경로로 동기 접근과 오리진 검사를 할 수 있다. 관계가 없는 창(`noopener`, `_blank` 링크, COOP으로 끊긴 창, 사용자가 연 새 탭·새 창)은 지금처럼 자기 스레드를 쓴다.
    - 대가: 같은 그룹 안에서 한 창의 긴 스크립트가 다른 창을 함께 멈추게 한다. 같은 프로세스를 쓰는 실제 브라우저(Chromium의 같은 사이트 팝업)와 같다. 표준은 사이트가 다른 창을 다른 에이전트(이벤트 루프)에 두지만, 1차는 그룹당 스레드 하나로 단순화한다. 이 차이는 실행 시점 말고는 스크립트가 관찰할 수 없으며, 기능 표에 기록한다.
  - 하위 작업(기본안):
    - [x] P31-08-a. (완료 2026-11-27: `core.DocumentLoop`, `NavigationController(DocumentLoop)`. `core.DocumentLoopTest` 2건, `PopupWindowsTest` C-POPUP-7, 전체 회귀는 PROGRESS 참고.) 문서 스레드를 공유할 수 있게 분리한다. `core.NavigationController`가 직접 만드는 문서 실행기를, 참조 수를 세는 별도 이벤트 루프 객체로 옮긴다. 기본값은 지금처럼 컴포넌트마다 하나이다. 공유할 때 지켜야 할 점은 다음과 같다.
      - 컴포넌트 하나를 폐기할 때 실행기 전체를 멈추면(`shutdownNow`) 안 된다. 그 컴포넌트의 대기 작업만 무효화하고, 마지막 구성원이 폐기될 때 스레드를 끝낸다.
      - 미완료 작업 수(`awaitIdle`)는 컴포넌트별로 센다. `isDocumentThread()`의 다섯 사용처와 스레드에 묶인 상태(`PageScripts`의 실행 중 문서 등)를 점검한다.
      - 완료 조건: 기존 전체 회귀가 바뀌지 않고, 공유 스레드에서 두 컴포넌트를 독립적으로 이동·폐기하는 시험을 통과한다.
    - [x] P31-08-b. (완료 2026-11-27: `BrowserSession.openWindowFromScript`·`startAsOpenedWindow`·`installInitialDocument`, `SwingWebPanel.createPopupPanel(PopupSeed)`. 세션만 먼저 만드는 대신 컴포넌트를 스크립트의 스레드에서 만들고 보이는 일만 EDT 로 넘긴다. C-POPUP-2, C-POPUP-7.) 보조 브라우징 문맥을 동기적으로 만든다. `window.open`은 스크립트 실행 중(문서 스레드)에 반환해야 하는데, 문서 스레드는 EDT를 기다리면 안 된다. 그래서 다음 순서로 만든다.
      - 먼저 Swing 부품 없이 새 세션(`BrowserSession`)과 최상위 문맥을 문서 스레드에서 만든다. 표준대로 처음 문서는 스크립트를 실행할 수 있는 `about:blank`이고, 오리진은 여는 문서에서 물려받는다. 프레임의 처음 빈 문서 처리(`core.FrameContext`)를 재사용한다. 이렇게 하면 `w = window.open('')` 직후의 `w.document.write(...)`가 동작한다.
      - 주소가 있으면 그 주소로 비동기 이동을 시작하고, 처음 빈 문서는 표준대로 이력에서 교체한다.
      - 그 뒤 EDT에서 호스트에게 새 창 부품을 요청한다(`invokeLater`). 호스트는 이미 만들어진 세션을 받는 SwingWebPanel(새 생성자 또는 생성 메서드)을 새 창이나 탭에 붙인다. 호스트가 거절하거나 실패하면 그 문맥을 닫힌 상태로 만든다(`w.closed`가 true).
      - 팝업을 허용할지는 `window.open` 호출 안에서 동기적으로 판정한다(P31-08-f의 차단 판정, 화면이 없는 환경 여부).
      - 부품이 붙기 전의 뷰포트 크기(`innerWidth` 등)는 창 기능 문자열의 `width`/`height`나 기본 크기를 쓴다.
    - [x] P31-08-c. (완료 2026-11-27: opener, `WindowGroup` 의 이름 있는 창, 창 기능 문자열, sessionStorage 복사, COOP 로 그룹 떠나기(`applyOpenerPolicy`). 샌드박스는 상속 대신 `allow-popups-to-escape-sandbox` 가 있을 때만 새 창을 연다. `noopener` 창과 COOP 로 끊긴 창의 opener 는 호스트 창이다. C-POPUP-2, 4, 8, 9.) 창 관계와 대상 선택을 연결한다.
      - `BrowsingContext`에 opener를 추가하고, 팝업의 `window.opener`는 여는 창의 `WindowProxy`로 한다. 교차 오리진이면 제한된 창을 준다.
      - P27에서 본 창의 `window.opener`를 Java 호스트 창으로 정했으므로 이 계약과의 관계를 정한다. 기본안: 팝업은 실제로 연 창을 opener로 갖고, 호스트가 보낸 메시지의 `event.source`로는 계속 호스트에 응답할 수 있다. `noopener` 창은 지금처럼 호스트 창을 opener로 둔다.
      - 이름 있는 대상(`window.open(url, 'name')`, 링크·폼의 `target`)은 같은 그룹의 최상위 문맥에서도 찾는다(`core.FrameNavigator`).
      - 창 기능 문자열을 해석한다(`noopener`, `noreferrer`, `popup`, `width`, `height`, `left`, `top`).
      - 샌드박스의 `allow-popups`/`allow-popups-to-escape-sandbox`에 따라 샌드박스를 물려준다. COOP(P29-10-c3)이면 관계를 끊는다.
      - sessionStorage는 표준대로 여는 창의 것을 복사한다.
    - [x] P31-08-d. (완료 2026-11-27: `closeOpenedWindow()`, 여는 창의 familiar 규칙, `disposeKeepingStorage()`. C-POPUP-3, 7, 10.) 수명과 닫기를 처리한다.
      - 팝업과 `_blank`로 연 탭·창의 `window.close()`는 P30의 "웹 콘텐츠가 만든 창" 경로로 그 창(또는 탭)만 닫는다. P30 설정과는 무관하고, `closeRootWindow()`와 `System.exit(0)`은 불리지 않는다. 여는 창이 `w.close()`를 불러도 같다(표준의 familiar·샌드박스 조건). 여는 창에서 `w.closed`가 true가 된다.
      - 로딩 중(`w = window.open(url); w.close()`)이나 Swing 부품이 붙기 전에 닫아도 닫힌다(P30의 취소 규칙).
      - 여는 페이지(탭이나 SwingWebPanel)가 닫혀도 팝업은 남고, 팝업의 `opener` 창은 닫힌 상태가 된다. 그룹의 이벤트 루프는 마지막 창이 닫힐 때 끝난다. 다만 팝업을 담은 `JDialog`의 소유자 Swing 창이 닫히면 팝업도 함께 닫힌다(P31-08-g).
      - 닫힌 창의 `WindowProxy`가 DOM과 세션을 계속 붙잡지 않게 한다(P21).
    - [x] P31-08-e. (완료 2026-11-27: `PopupWindowsTest` 10건, `core.DocumentLoopTest` 2건, desktopapp `ui.PopupsTest` 4건, 기존 프레임·메시지·P27·P30 스위트 통과. 모달 대화 상자 안의 컴포넌트가 연 팝업의 조작은 실제 창 확인(P31-11)에 남긴다.) 검증한다(JRE 6, 실제 SwingWebPanel 두 개 이상, 시험용 호스트 처리기).
      - 동작: `window.open`의 반환값으로 `document.write`·DOM 변경·`location` 이동·`close()`·`closed`·`postMessage`, 팝업 쪽의 `opener` 접근, 이름 있는 창의 재사용.
      - 제한: 교차 오리진 제한, `noopener`/`noreferrer`, 샌드박스·COOP.
      - 닫기(P30 연계): 팝업의 `window.close()`와 여는 창의 `w.close()`가 그 팝업만 닫고 `closeRootWindow()`를 부르지 않는지. 로딩 중이거나 부품이 붙기 전의 닫기. 설정이 true인 본 창을 팝업의 `opener.close()`가 끝내지 못하는지.
      - 수명: 여는 창이나 팝업을 먼저 폐기하는 경우, 같은 그룹에서 무한 반복이 일어나는 경우(실행 제한으로 끝나는지), EDT와 문서 스레드 사이 교착이 없는지, 수거.
      - 차단과 위치(P31-08-f·g): 실제 AWT 클릭 안의 `window.open`은 열리고 타이머·로드 이벤트 안의 것은 막히는지, 한 번의 클릭으로 하나만 열리는지(활성화 소비), 설정을 끈 경우, 샌드박스, `popupBlocked` 알림. 기본 팝업 창(`JDialog`)의 소유자·크기·제목·닫기, 모달 대화 상자 안의 SwingWebPanel에서 연 팝업을 조작할 수 있는지, 소유자 창을 닫을 때 팝업 SwingWebPanel의 `dispose()`, headless에서 null 반환, 재정의한 위치(시험용 호스트).
      - 기존 프레임·메시지·P27 시험이 그대로 통과하는지 확인한다.
    - [x] P31-08-f. (완료 2026-11-27: `setPopupBlockingEnabled`/`isPopupBlockingEnabled`, `popupBlocked(WindowRequest)`, 앱의 상태 표시줄 알림과 "이 팝업 열기" 단추. 스크립트가 제출한 `_blank` 폼은 호스트가 새 창을 열 때 차단한다. C-POPUP-1, 5, `ui.PopupsTest.testBlockedPopupNoticeAndButton`.) 팝업 차단을 구현한다. 사용자 결정(2026-11-26): 사용자 조작 없이 연 팝업은 기본적으로 차단하고, SwingWebPanel의 메서드로 바꿀 수 있어야 한다.
      - 공개 API: `public void setPopupBlockingEnabled(boolean enabled)`, `public boolean isPopupBlockingEnabled()`(기본안 이름).
        - 생성 직후 true이다. 어느 스레드에서나 호출할 수 있고 다음 판정부터 적용한다.
        - 속성 변경 알림(`PROPERTY_POPUP_BLOCKING_ENABLED`)을 EDT에서 발생시킨다.
        - `clean()`은 값을 유지하고, `dispose()` 뒤 변경은 `IllegalStateException`이다.
        - 팝업으로 만든 SwingWebPanel은 여는 창의 값을 물려받는다.
        - 계약은 `docs/API_CONTRACT.md`의 확장 메서드 절에, 기능 표에는 행을 추가한다.
      - 차단 판정(켜져 있을 때):
        - 표준의 일시적 사용자 활성화(transient activation)가 없는 `window.open`을 막는다. 활성화가 있으면 `window.open`이 그것을 소비하므로 한 번의 클릭으로는 팝업 하나만 연다. 활성화 추적은 P28-06-c의 구현을 재사용한다.
        - 스크립트가 일으킨 `_blank` 링크 클릭(`a.click()`)과 폼 전송도 활성화가 없으면 같은 규칙으로 막는다. 사용자가 직접 누른 링크는 막지 않는다.
        - 막힌 `window.open`은 null을 반환한다(새 세션을 만들지 않는다).
        - 끄면 활성화와 상관없이 연다.
        - 샌드박스의 `allow-popups`가 없는 문서는 이 설정과 상관없이 막는다(P20-02).
      - 알림: 막을 때마다 `protected void popupBlocked(...)`(기본안 이름)를 EDT에서 호출한다. 인수는 요청한 주소, 대상 이름, 창 기능 문자열, 요청한 문서의 주소이다. 기본 구현은 상태 문구와 콘솔 경고(P24)로 알린다.
      - 데스크톱 앱: 상태 표시줄(또는 알림 막대)에 차단 사실과 "이 팝업 열기" 단추를 보인다. 이 단추로 연 창은 원래 스크립트의 실행이 이미 끝났으므로 여는 창과 관계가 없는 창(`noopener`와 같음)으로 연다. 이 차이를 기능 표에 기록한다.
    - [x] P31-08-g. (완료 2026-11-27: `openPopupWindow(WindowRequest)` 와 기본 `PopupDialog`(비모달 `JDialog`), 앱의 `ui.PopupWindow`·새 창·새 탭(설정 `popups.place`, `links.place`). C-POPUP-10, `ui.PopupsTest.testScriptWindowsFollowThePlaceSetting`.) 팝업을 열 위치를 구현한다. 사용자 결정(2026-11-26): 기본은 팝업 창이고, 데스크톱 앱의 설정에서 바꿀 수 있어야 한다.
      - SwingWebPanel 기본 동작: 다운로드 팝업(P11-09)과 같이 재정의할 수 있는 보호 메서드(기본안: `protected void openPopupWindow(PopupRequest request)`)로 연다.
        - 기본 구현은 새 SwingWebPanel을 `JScrollPane`에 담은 비모달 `JDialog`(`Dialog.ModalityType.MODELESS`)이다. 소유자는 여는 SwingWebPanel이 속한 창(`SwingUtilities.getWindowAncestor`)이다. 소유자가 없으면 null 소유자로 연다. 다운로드 팝업(`download.SwingDownloadDialog`)과 같은 방식이다.
        - `JFrame` 대신 `JDialog`를 쓰는 이유: 호스트가 SwingWebPanel을 모달 대화 상자 안에 넣어 쓰는 경우가 있다. 이때 `JFrame` 팝업은 그 모달 대화 상자에 막혀 조작할 수 없다. 반면 그 대화 상자가 소유한 `JDialog`는 조작할 수 있다. 또 팝업이 여는 창 위에 머물고 작업 표시줄에 따로 생기지 않아서, 부품으로 끼워 쓰는 프로그램에 어울린다.
        - `JDialog`의 차이(계약에 적는다): Windows에서는 최소화·최대화 단추가 없다(크기 조절은 할 수 있다). 소유자 창을 닫으면 그 창이 소유한 팝업도 함께 닫힌다. 독립된 일반 창이 필요한 호스트는 보호 메서드를 재정의하여 `JFrame`을 쓸 수 있다.
        - 창 기능 문자열의 `width`/`height`/`left`/`top`을 화면 안으로 줄여 적용하고, 제목은 팝업 문서의 제목을 따른다.
        - 창이 닫히면(사용자의 닫기, 팝업의 `window.close()`, 소유자 창과 함께 닫힘) 그 SwingWebPanel을 `dispose()`한다.
        - 화면이 없는 환경(headless)에서는 팝업을 열지 않고 `window.open`이 null을 반환한다.
        - 호스트는 `PopupRequest`에서 팝업 세션에 붙은 SwingWebPanel을 받아 원하는 곳에 둘 수 있다.
      - 데스크톱 앱: 메서드를 재정의하여 설정값(팝업 창 기본 / 새 창 / 새 탭, P31-07)에 따라 연다.
        - 팝업 창: 요청한 크기의 작은 브라우저 창이다. 제목 표시줄, 읽기 전용 주소 표시줄, 상태 표시줄만 두고 탭·도구 모음·북마크는 없다. 여는 브라우저 창을 소유자로 하는 비모달 `JDialog`로 만든다. 따라서 그 브라우저 창을 닫으면 팝업도 닫힌다. 이는 브라우저 창과 따로 남는 실제 브라우저의 팝업과 다르므로 기능 표에 기록한다.
        - 새 창: 일반 브라우저 창(`JFrame`)이다. 최소화·최대화와 작업 표시줄 항목이 있다.
        - 새 탭: 여는 창의 새 탭이다.
        - 어느 위치에 열든 opener 관계와 `window.close()` 동작은 같다(P31-08-c·d).
  - 창과 탭 닫기:
    - 창의 닫기 단추는 창의 모든 탭의 SwingWebPanel을 `dispose()`한다. 마지막 창을 닫으면 프로그램을 끝낸다.
    - 본 창의 스크립트 닫기(P30)는 설정을 따르며, 호스트가 만든 탭·창에만 해당한다. 데스크톱 앱은 `closeRootWindow()`를 재정의하여, 프로세스에 다른 탭이 남아 있으면 그 탭만 닫고(창의 마지막 탭이면 창도 닫는다), 프로세스의 마지막 탭이면 기본 동작(`System.exit(0)`)을 쓰는 것을 기본안으로 한다.
    - 웹 콘텐츠가 만든 탭·창은 `closeRootWindow()`를 거치지 않고(P31-08-d), 사용자가 그 탭을 닫을 때와 똑같이 처리한다. 창의 마지막 탭이면 창을 닫고, 그 창이 마지막 창이면 사용자가 마지막 창을 닫을 때와 같이 프로그램이 끝난다.
    - 표준과의 차이(기능 표에 기록): 사용자가 직접 연 탭은 "호스트가 만든 창"이므로, 설정이 false이면 이력이 하나뿐이어도 스크립트가 닫지 못한다. 실제 브라우저(Chromium)는 이력 항목이 하나인 탭을 스크립트가 닫게 한다.
- [x] P31-09. 페이지 보조 기능을 구현한다. 완료(2026-11-27): SwingWebPanel에 페이지 안 찾기 API(`find`·`clearFind`·`getFindResult`, `FindResult`, 속성 `findResult`; 계약 5.29, 기능 표 API-37)를 추가했다. 앱에는 찾기 막대(`ui.FindBar`), 원본 창(`ui.SourceWindow`), 콘솔 창(`ui.ConsoleWindow`, `model.ConsoleLog`), 방문 기록 창(`ui.HistoryDialog`), 개인 정보 삭제(`BrowserApp.clearPrivateData`)를 만들었다. 확대·축소와 다운로드 폴더는 P31-05·P31-07에서 이미 연결했다. 브라우저 `FindInPageTest` 5건, 앱 `PageToolsTest` 5건·`ConsoleLogTest` 2건이 JRE 6u45에서 통과했다. 아래 기본안과 다른 점: 찾기는 창마다 막대 하나로 활성 탭에서만 하고(탭을 바꾸면 이전 탭의 찾기는 끝난다), 콘솔 창과 방문 기록 창은 창마다 하나로 활성 탭을 따라가며, 개인 정보를 지우면 지난 세션의 탭 목록(`session.txt`)도 비운다.
  - 확대·축소: `setZoom`/`getZoom`, `PROPERTY_ZOOM`.
  - 페이지 원본 보기: `getContent()`와 `getMimeType()`의 원문을 읽기 전용 창에 고정폭 글꼴로 표시하며 HTML로 해석하지 않는다.
  - 페이지 내 찾기: SwingWebPanel에 찾기 API를 추가한다. 대소문자 구분 선택, 일치 개수, 다음/이전 이동, 모든 일치 강조와 현재 일치로 스크롤, 찾기 막대를 닫으면 강조 제거를 제공한다. 기존 텍스트 선택·하이라이트 그리기(P11-08, P10-08-h)를 재사용한다.
  - 방문 기록 창(현재 창의 세션 이력), 다운로드(저장 폴더 설정 연결, 기존 Swing 다운로드 팝업 사용), 콘솔 창(`ConsoleListener`, 수준별 표시와 지우기).
  - 개인 정보 삭제: 열린 모든 탭에 `clean()`을 적용하고, 공유 쿠키 저장소의 쿠키 삭제(P31-01의 보완 후보 (f)·(g))를 사용한다. 다른 창과 공유되는 localStorage도 지워진다는 점(P01-15)을 확인 대화 상자에 적는다.
- [x] P31-10. 인쇄를 구현한다. 완료(2026-11-27): SwingWebPanel에 인쇄 API(`createPrintout`, `PagePrintout`, `PrintoutListener`, 확장 지점 `printRequested()`; 계약 5.30, 기능 표 API-38)를 추가했다. 인쇄용 배치는 같은 스타일 시트를 `print` 매체의 두 번째 리졸버로 계산한 별도 결과(`core.PrintLayout`)이고, `layout.PageBreaks`가 쪽을 나눈다. 앱에는 페이지 설정(`model.PaperFormat`, 설정 `print.paper`), 머리글·바닥글(`model.PrintDocument`), 인쇄 미리 보기(`ui.PrintPreview`), 인쇄 시스템 경계(`BrowserApp.Printing`)를 만들었다. 브라우저 `PrintoutTest` 6건, 앱 `PrintModelTest` 2건·`PrintingTest` 3건이 JRE 6u45에서 통과했다(모든 시험은 쪽을 이미지에만 그리고 가짜 인쇄 시스템을 쓴다). 아래 기본안과 다른 점: 쪽을 나눌 때 내용을 옮기지 않고 배치의 띠를 쪽으로 보인다(상자 장식은 쪽 경계에서 잘린다). 내용이 쪽 영역보다 넓으면 폭에 맞게 줄인다. `window.print()`는 대화 상자를 기다리지 않고 곧바로 돌아온다. 프레임 안에서는 쪽을 나누지 않는다. 한계는 계약 5.30과 기능 표 API-38에 적었다.
  - SwingWebPanel 인쇄 API(보완 후보 (h)):
    - 현재 페이지를 인쇄용으로 다시 배치한다. 용지의 인쇄 가능 폭을 뷰포트 폭으로 쓰고, 매체 질의는 `print`로 판정하며(`@media print` 적용, `@media screen` 제외), `@page`의 크기·여백(P10-08-a의 CSSOM 해석)을 적용한다.
    - 쪽으로 나눈다. `break-before`/`break-after`/`break-inside`의 쪽 값과 `page-break-*` 별칭(P22-16-e에서 열 값과 구분한 쪽 전용 값)을 따르고, 줄과 치환 요소를 쪽 경계에서 가르지 않으며, `orphans`/`widows`의 적용 범위를 정한다.
    - 인쇄용 배치는 화면의 배치·스크롤·DOM 상태를 바꾸지 않는 별도 결과로 만든다. 문서 스레드에서 만들고 그리기만 인쇄 스레드나 EDT에서 한다.
    - `java.awt.print.Printable`/`Pageable`(JRE 6 표준 API)로 쪽 수와 각 쪽 그리기를 제공한다. 배경색·배경 이미지 인쇄 여부를 선택할 수 있게 한다.
    - 인쇄 전후에 `beforeprint`/`afterprint` 이벤트를 보내고, 그 사이 스크립트의 DOM 변경을 인쇄 배치에 반영한다.
    - `window.print()`(현재 빈 함수)를 호스트에 넘기는 확장 지점을 추가한다. 기본 동작(호스트가 처리하지 않을 때)은 지금처럼 아무것도 하지 않는 것으로 계약에 적는다.
    - 프레임(iframe)의 내용, 캔버스, 이미지, SVG, 폼 컨트롤의 인쇄 결과와, 비디오 미지원 표시의 인쇄 범위를 정한다.
  - 데스크톱 앱:
    - 페이지 설정(`PrinterJob.pageDialog`: 용지, 방향, 여백), 인쇄 대화 상자(`PrinterJob.printDialog`), 인쇄 진행과 취소를 제공한다.
    - 인쇄 미리 보기 창: 쪽 이미지를 보이고 쪽 이동, 확대, 바로 인쇄를 제공한다.
    - 머리글·바닥글(제목, 주소, 쪽 번호/전체 쪽 수, 날짜)을 설정에 따라 쪽 여백에 그린다.
    - 페이지의 `window.print()`는 인쇄 대화 상자를 연다.
- [x] P31-11. 검증하고 문서화한 뒤 P31을 완료 처리한다. 완료(2026-11-27): 전체 회귀(`mvn -B -o verify`, JDK 6u45)에서 엔진 892건, 브라우저 3,874건(선택 자료 12건 건너뜀), 앱 52건이 통과했고 실패는 0건이다. 그 뒤 실제 키로 찾은 결함(주소 표시줄·찾기 막대에 포커스가 있으면 Ctrl+H가 방문 기록을 열지 않고 글자를 지움)을 고쳐 앱 시험은 53건이다. 탭·창을 반복해 열고 닫은 뒤의 스레드와 수거는 `ui.WindowLifecycleTest`가 확인한다. JRE 6u45와 8u202에서 `java -jar ... --smoke`가 통과했고 sourcecheck 위반은 0건이다. 실제 창 확인(`tools/uicheck`: 실제 키·마우스와 화면 캡처)과 인쇄 출력 확인은 자동 검증과 구분해 `docs/progress/uicheck.md`의 2026-11-27 절에 기록했다. 인쇄는 사용자 요청에 따라 PDF 인쇄 서비스("Microsoft Print to PDF")로만 출력해 확인했고 종이 프린터로는 보내지 않았다. 아래 기본안과 다른 점: 운영 체제의 페이지 설정·인쇄 대화 상자는 실제 창에서 열지 않았다. 한글 입력기로 찾기 막대에 입력하기, 설정의 글꼴 목록 조작, 북마크 관리 창의 마우스 조작, 탭의 가운데 단추 클릭은 실제 창에서 확인하지 않았다(자동 시험만). `tools/uicheck`에는 실제 키가 다른 프로그램의 창으로 가지 않게 하는 활성 창 보호 장치를 넣었다. 이로써 P31을 완료 처리한다.
  - 자동 시험(JRE 6):
    - 주소 입력 정규화, 설정·북마크의 저장과 손상·부재 복구, 북마크 가져오기/내보내기.
    - 로컬 HTTP 시험 서버 페이지에서 메뉴·버튼 동작이 SwingWebPanel 호출과 상태로 연결되는지, 제목·주소·상태·진행률의 갱신.
    - 탭: 열기·닫기·전환과 활성 탭에 따른 도구 모음·주소·상태·제목 전환, 탭별 이력과 sessionStorage 분리, 탭 사이 쿠키 공유, 비활성 탭의 `visibilityState`, 닫은 탭 다시 열기.
    - 새 탭·새 창, `window.close()`(본 창과 탭), 창·탭 닫기와 `dispose()`, 탭과 창을 반복해 열고 닫은 뒤의 스레드·메모리 누수(P21). 팝업의 opener 관계·차단·열 위치는 P31-08-e에서 검증하고, 여기서는 데스크톱 앱 설정(팝업 창/새 창/새 탭, 차단 켬·끔)에 따라 실제로 그 위치에 열리는지와 "이 팝업 열기" 단추를 확인한다.
    - 인쇄: `Printable`/`Pageable`을 `BufferedImage`에 그려 쪽 수, 쪽 나눔 위치, 여백, `@media print`/`@page` 적용, 배경 인쇄 선택, 머리글·바닥글을 확인한다. `beforeprint`/`afterprint` 순서와 그 사이 DOM 변경의 반영, 인쇄 뒤 화면 배치가 바뀌지 않음을 확인한다.
    - 실제 창(`JFrame`)이 필요한 시험은 화면이 있는 환경에서 실행한다. 건너뛴 경우 이유를 기록한다.
  - 실제 창 확인: `tools/uicheck`로 실제 마우스·키보드·한글 입력기와 화면 캡처를 사용해 각 필수 기능(제목, 주소 입력, 뒤로·앞으로·홈·멈춤·새로고침, 탭, 북마크, 메뉴, 설정의 홈 화면·기본 글꼴 반영, 상태 표시줄, 인쇄 미리 보기)을 확인한다. 실제 인쇄는 OS의 인쇄 대상(예: Windows의 PDF로 인쇄)으로 출력하여 결과를 확인한다. 결과는 자동 검증과 구분하여 `docs/progress/uicheck.md`에 기록한다(P22-10 원칙).
  - 실행 환경: JRE 6u45와 더 새 JRE(예: JDK 8u202)에서 `java -jar`로 실행한다. sourcecheck 0 위반을 확인하고, SwingWebPanel을 수정한 뒤에도 브라우저·엔진 전체 회귀가 통과하는지 확인한다.
  - 문서: `desktopapp/README.md`·`desktopapp/AGENTS.md`, 루트 README, `docs/ARCHITECTURE.md`, `docs/API_CONTRACT.md`(추가한 SwingWebPanel 확장 메서드), `docs/FEATURE_MATRIX.md`(데스크톱 앱 `DESK-*` 행과 추가 API 행), `docs/PROGRESS.md`를 갱신한다.
- [x] P31-12. 설정 화면의 "콘텐츠" 구역에 룩앤필 선택을 추가한다(2026-11-27 사용자 요청). 완료(2026-11-27): JDK 6u45에서 앱 시험 58건(`ui.LookAndFeelTest` 5건 포함)과 `java -jar ... --smoke`가 통과했고 sourcecheck 위반은 0건이다. 설계는 `docs/progress/desktopapp.md` 7.11절.
  - 입력: 설치된 Swing 룩앤필 목록에서 고른 뒤 확인·취소, 저장된 값으로 다시 시작, 없거나 지원하지 않거나 적용 도중 실패하는 클래스, 설치된 모든 룩앤필의 차례대로 적용.
  - 기대: 기본값(빈 값)은 Java가 시작할 때 쓰는 룩앤필이다. 확인하면 열린 모든 창(숨겨 둔 보조 창 포함)에 바로 적용하고 저장하며, 취소는 아무것도 바꾸지 않는다. 시작할 때에는 첫 창을 만들기 전에 적용한다. 쓸 수 없는 값이면 쓰던 룩앤필을 두고 설정을 보존하며 한 번 알린다. 앱의 컨트롤만 바뀐다.
  - 구현: `model.Settings`(`view.lookAndFeel`), `ui.LookAndFeels`, `ui.SettingsDialog`, `BrowserApp`. 실행 중 변경 때 어긋나는 `ui.TabHeader`(제목 글꼴, 닫기 단추 테두리), `ui.FindBar`(필드 바탕색), `ui.BrowserTab`(스크롤 창 테두리)도 고친다.
  - Nimbus에서 창을 처음 표시할 때 덮어써지던 탐색 도구 모음 스타일은 `ui.NavigationBar`에서 복원한다. 실제 창에서 키보드와 마우스로 Nimbus를 선택하고, 재시작한 창과 탐색 버튼·탭 줄의 그림이 일치함을 확인했다.
- [x] P31-13. 룩앤필 설정의 기본값을 Nimbus로 지정한다(2026-11-27 사용자 요청). 완료(2026-11-27): JDK 6u45에서 앱 시험 59건과 `java -jar ... --smoke`가 통과했다.
  - 입력: 설정 파일이 없는 첫 실행, 이전 판이 적은 빈 값, 직접 고른 룩앤필, 시작할 때 쓸 수 없는 값, 설정 화면의 "(기본값)".
  - 기대: 빈 값(기본값)은 Nimbus이고, 직접 고른 값은 그대로 따른다. Nimbus가 없는 런타임에서는 Java가 처음에 쓰는 룩앤필이다. 시작할 때 저장된 값을 쓸 수 없으면 설정을 보존한 채 기본값을 쓰고 알린다. P31-12의 기본값 설명을 이 항목이 대신한다.
  - 구현: `ui.LookAndFeels.defaultClassName()`(Java 판마다 클래스 이름이 다르므로 설치 목록에서 이름으로 찾음), `BrowserApp`, 시험 `ui.LookAndFeelTest`.

### P32. Java 6·7용 TLS 1.3·1.2 자체 구현 모듈(선택 사용)

선행 작업: P04, P20-08-c, P23, P31. 산출물: Maven 하위 모듈 `tls13`(순수 Java TLS 1.3·1.2 클라이언트와 필요한 암호·인증서 검증 구현, Mozilla CA 목록에서 만든 루트 인증서 리소스, 별도 JAR), 이 모듈을 선택적으로 불러오는 SwingWebPanel 메서드, Java 6·7에서만 모듈을 쓰는 desktopapp, 계약 문서·기능 표·시험·사용자 문서.

2026-11-27 사용자 요청으로 추가했다. 사용자 결정은 다음과 같다.
- Java 6·7을 위해 TLS 1.3을 자체 구현한다. 같은 날 추가 결정으로 TLS 1.2도 함께 구현한다.
- 기본 엔진(`engine`)과 브라우저 컴포넌트(`browser`)에 내장하지 않는다. 별도 서브프로젝트(Maven 하위 모듈)로 만들어 모듈 형태로 제공한다.
- 브라우저 컴포넌트에는 메서드를 추가하여 이 모듈을 선택적으로 불러와 쓸 수 있게 한다.
- desktopapp은 실행 중인 Java가 6 또는 7인지 탐지하여 해당하는 경우에만 이 모듈을 쓴다.
- 루트 인증서는 작업 시점의 최신 Mozilla CA 목록을 모듈에 넣는다. 자동 갱신은 하지 않는다.
- 루트 목록의 원본은 Mozilla가 CCADB로 공개하는 포함 루트 목록(CDLA-Permissive-2.0)으로 한다. TLS 모듈은 프로젝트와 같은 Apache 2.0을 유지한다. MPL 2.0인 NSS `certdata.txt`는 쓰지 않는다.
- 모듈과 메서드 이름은 사용자가 부른 "TLS 1.3 모듈"을 따른 기본안이며, 이 모듈은 TLS 1.2도 처리한다.

배경(2026-11-27 조사, 이 PC의 실측):
- JRE 6u45의 JSSE는 `SSLv2Hello`/`SSLv3`/`TLSv1`만 지원하고 클라이언트 SNI가 없다. 조사한 HTTPS 사이트 8곳 중 1곳만 연결됐다. 나머지는 HTTP 재시도로 평문 표시되거나(`example.com`) 리디렉션 순환 오류(`www.wikipedia.org`)로 끝났다. JRE 7u80은 TLS 1.2까지 지원한다.
- TLS 1.3을 지원하지 않고 TLS 1.2만 받는 서버도 있다. JRE 6은 TLS 1.0까지만 되므로 이런 서버에 연결하려면 모듈이 TLS 1.2도 처리해야 한다.
- TLS 1.3에 필요한 알고리즘 중 AES-GCM, ChaCha20-Poly1305, X25519, RSASSA-PSS는 JRE 6u45와 7u80 모두에 없다. EC(ECDHE, ECDSA)는 6u45에 없고 7u80에는 있다. SHA-256/384와 HmacSHA256은 둘 다 있다. 두 JRE의 기본 JCE 정책은 AES 키를 128비트로 제한한다.
- 외부 라이브러리(Bouncy Castle 1.87 `jdk15to18`의 BCJSSE)를 `configureSsl` 재정의로 끼우면 JRE 6u45에서 TLS 1.3 연결이 됨을 저장소 밖 실험으로 확인했다. 상단의 외부 라이브러리 금지 때문에 이 방법은 쓰지 않으며, 실험에서 얻은 아래 사실만 설계에 사용한다.
  - JRE 6u45의 `HttpsURLConnection`은 설치된 팩터리의 연결되지 않은 `createSocket()`이 `SocketException`(원인 `UnsupportedOperationException`)을 던지면, 일반 소켓을 먼저 연결한 뒤 `createSocket(socket, host, port, true)`로 호스트 이름을 넘긴다. 이 경로로 SNI를 보낼 수 있다(7u80은 미확인).
  - 6u45의 `cacerts`로는 요즘 사이트 대부분의 인증서 사슬을 검증하지 못했다. 새 JRE의 루트 목록으로 바꾸면 성공했다.

상단 요구사항과의 관계:
- "SSL은 현재의 JRE에서 지원하는 버전을 사용": 기본 동작은 바꾸지 않는다. 모듈은 호스트가 메서드로 켤 때만 쓰이고, protected `configureSsl` 확장 지점과 그 재정의도 그대로 유지한다. 모듈 사용은 사용자가 정한 선택적 확장으로 계약 문서에 적는다(상단 문구는 수정하지 않는다).
- 외부 라이브러리 의존성 없음: 모듈은 이 프로젝트의 순수 Java 코드이며 JRE 표준 공개 API만 쓴다.
- "https 접근 실패 시 http 접근 시도"는 그대로 적용한다(P32-07의 재시도 순서).
- 상단 "주의사항"과 공통 작업 규칙(Java 6 문법·API, 네이티브 코드·`com.sun`/`sun` 금지, 영어·한국어 Javadoc, 한국어 주석, 파일 인코딩, commit 규칙)을 모듈 코드에도 그대로 적용한다.

보안 원칙:
- 인증서 검증과 호스트 이름 검증을 끄는 선택지를 두지 않는다. 신뢰 저장소의 교체(시험용 포함)만 허용한다.
- JVM 전역 상태를 바꾸지 않는다. `Security.addProvider`, `SSLContext.setDefault`, `HttpsURLConnection.setDefault...`를 쓰지 않는다(P04-07·P04-10과 같다).
- 비밀 값을 다루는 연산(X25519·EC 스칼라 곱, AES, GHASH, Poly1305, 태그·Finished 비교)은 비밀에 따른 분기와 배열 인덱스를 피한다. Java에서는 상수 시간 실행을 보장할 수 없으므로 이 한계를 문서에 적는다. 다 쓴 키 자료 배열은 지운다.
- 표준 시험 벡터와 독립 구현과의 상호 운용으로 검증한다. 검증된 암호 라이브러리가 아니라는 점과 남은 한계(부채널, 폐기 확인 없음, 자동 갱신하지 않는 루트 목록)를 README와 계약에 경고로 적는다.
- 이미 안전하지 않다고 정리된 방식은 구현하지 않는다. TLS 1.0·1.1(RFC 8996), CBC·RC4·3DES 스위트, 정적 RSA 키 교환, 재협상이 여기에 해당한다(RFC 9325 권고).

- [x] P32-01. 범위, 구조, 남은 세부 사항을 확정하고 `docs/progress/tls13.md`에 기록한다. 아래는 기본안이다. TLS 버전과 루트 인증서는 2026-11-27 사용자가 정했다. 완료(2026-11-27): 아래 기본안을 채택해 `docs/progress/tls13.md` 1~2절에 기록했다. 추가로 정한 것: Ed25519는 구현하지 않는다. P-521은 인증서 서명 검증만 지원한다. OCSP 스테이플링을 요청하지 않는다. SHA-1 서명과 2048비트 미만 RSA 키를 거부한다. AES·GHASH·ChaCha20-Poly1305·X25519는 비밀에 따른 분기와 표 조회가 없게 만들고, P-256/P-384 ECDH는 `BigInteger`를 써서 상수 시간이 아님을 한계로 적는다(키는 연결마다 한 번만 쓰고 `x25519`를 먼저 제안). 시험 실행기는 엔진의 시험 지원 JAR을 시험 범위에서만 쓴다. NIST CAVP 자료 대신 같은 알고리즘의 RFC·원 논문 벡터와 더 새 JRE의 JCA로 만든 대조 자료를 쓴다.
  - 모듈:
    - 저장소 루트의 `tls13/`을 부모 POM의 `<modules>`에 추가한다. artifactId는 `swingwebpanel-tls13`, 패키지는 `org.duckdns.hjow.swingwebpanel.tls13`을 기본안으로 한다.
    - JRE 표준 API에만 의존하고 `engine`·`browser`에 의존하지 않는다. 다른 Java 6 프로그램도 쓸 수 있게 하기 위해서이다. 반대로 `engine`·`browser`도 컴파일 시 이 모듈에 의존하지 않는다.
    - 별도 JAR `swingwebpanel-tls13.jar`로 배포한다. 제품 JAR(`swingwebpanel.jar`, `swingwebpanel-js.jar`, `swingwebpanel-browser.jar`)에는 넣지 않는다. desktopapp만 이 모듈에 의존하여 실행 JAR에 합친다.
  - 공개 진입점:
    - JSSE 공개 추상 타입을 구현한다. `javax.net.ssl.SSLSocketFactory` 하위 클래스(예: `Tls13SocketFactory`)와 그 `SSLSocket`·`SSLSession` 구현이다. 그러면 `HttpsURLConnection.setSSLSocketFactory`와 브라우저의 자체 소켓 클라이언트(`net.SocketHttpClient`)에 그대로 연결된다.
    - 신뢰 저장소, 그룹, 암호 스위트를 정하는 설정 객체(예: `Tls13Config`)를 둔다.
    - JSSE 공급자(`SSLContextSpi`)로 등록하지 않는다.
  - **TLS 버전(2026-11-27 사용자 결정)**: TLS 1.3과 TLS 1.2를 구현한다. 클라이언트 전용이다.
    - ClientHello는 `supported_versions`로 1.3과 1.2를 제안한다.
    - 서버가 1.2를 고르면 ServerHello random의 다운그레이드 표식(RFC 8446 4.1.3)을 검사하고, 표식이 있으면 연결을 끊는다. 서버가 TLS 1.1 이하를 고르면 연결하지 않는다.
    - 모듈로 연결할 수 없는 서버(TLS 1.1 이하만 받거나, 모듈이 제안하지 않는 스위트만 받는 서버)는 브라우저가 같은 주소를 JRE 기본 JSSE로 한 번 다시 시도한다(P32-07).
  - TLS 1.3 범위(RFC 8446):
    - 암호 스위트: `TLS_AES_128_GCM_SHA256`(필수), `TLS_AES_256_GCM_SHA384`, `TLS_CHACHA20_POLY1305_SHA256`.
    - 키 교환 그룹: `x25519`, `secp256r1`, `secp384r1`. 당시 P32 범위에서는 하이브리드 양자 내성 그룹을 제외했다. 2026-12-11 사용자 요청으로 후속 필수 작업 P33에 추가했다.
    - 서명: CertificateVerify는 `rsa_pss_rsae_sha256/384/512`, `ecdsa_secp256r1_sha256`, `ecdsa_secp384r1_sha384`이다. 인증서 서명은 여기에 `rsa_pkcs1_sha256/384/512`를 더한다. `ed25519`는 선택이다.
    - 확장: `server_name`, `supported_versions`, `supported_groups`, `key_share`, `signature_algorithms`, `signature_algorithms_cert`, ALPN(`http/1.1`만 제안).
    - 처리하는 것: HelloRetryRequest, 미들박스 호환 모드, KeyUpdate 응답, NewSessionTicket(받아서 버림), 서버의 클라이언트 인증서 요청(빈 Certificate로 응답), 경보와 `close_notify`.
    - 하지 않는 것: 세션 재개(PSK)와 0-RTT, 클라이언트 인증서, 서버 역할.
  - TLS 1.2 범위(RFC 5246, RFC 9325의 권고를 따름):
    - 암호 스위트: ECDHE 키 교환과 AEAD 암호만 제안한다. `TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256`, `TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256`, `TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384`, `TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384`(RFC 5289), `TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256`, `TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256`(RFC 7905).
    - 키 교환: ECDHE의 `x25519`, `secp256r1`, `secp384r1`(RFC 8422)과 `ec_point_formats`(비압축만).
    - 서명: ServerKeyExchange는 `rsa_pkcs1_sha256/384/512`, `rsa_pss_rsae_sha256/384/512`, `ecdsa_secp256r1_sha256`, `ecdsa_secp384r1_sha384`를 받는다.
    - 확장: `server_name`, `supported_groups`, `ec_point_formats`, `signature_algorithms`, ALPN, `extended_master_secret`(RFC 7627, 항상 제안), `renegotiation_info`(RFC 5746, 빈 값 제안).
      - 서버가 `extended_master_secret`을 쓰지 않아도 연결한다. 세션 재개와 재협상을 하지 않으므로 이 확장이 막는 공격(3중 핸드셰이크)의 경로가 이미 닫혀 있기 때문이다.
    - 처리하는 것: TLS 1.2 PRF(P_SHA256, P_SHA384), Finished, GCM의 명시적 nonce(RFC 5288), ChaCha20-Poly1305의 nonce 구성(RFC 7905), 서버의 클라이언트 인증서 요청(빈 Certificate로 응답), 경보와 `close_notify`.
    - 하지 않는 것: 세션 재개(세션 ID·세션 티켓), 재협상(서버의 HelloRequest는 거절 경보로 응답), 클라이언트 인증서, CBC·RC4·3DES 스위트, 정적 RSA 키 교환과 DHE, 서버 역할.
  - **루트 인증서(2026-11-27 사용자 결정)**: JRE 6·7의 `cacerts`는 낡았으므로 모듈에 루트 인증서 목록을 넣는다.
    - 출처: 작업 시점(P32-04-c)의 최신 Mozilla CA 목록을 쓴다. 원본은 Mozilla가 CCADB에 공개하는 "Mozilla Included CA Certificate Report"(`https://ccadb.my.salesforce-sites.com/mozilla/IncludedCACertificateReportPEMCSV`)이다. 이 보고서에는 PEM, 신뢰 비트(`Trust Bits`), TLS 불신 날짜(`Distrust for TLS After Date`), Mozilla 적용 제약(`Mozilla Applied Constraints`)이 들어 있다(2026-11-27 확인).
    - 라이선스(2026-11-27 확인과 사용자 결정):
      - CCADB 자료는 CDLA-Permissive-2.0이다(`https://www.ccadb.org/rootstores/usage#ccadb-data-usage-terms`, Mozilla CA FAQ의 "Data Usage Terms"가 가리키는 곳). 공유할 때 라이선스 문구를 함께 내고 CCADB 출처를 표시해야 한다.
      - 같은 목록의 NSS `certdata.txt`는 MPL 2.0이라 쓰지 않는다. 그래서 TLS 모듈은 프로젝트와 같은 Apache 2.0을 유지한다.
      - 모듈 JAR과 desktopapp 실행 JAR에 CDLA-Permissive-2.0 문구와 CCADB 출처 고지를 넣는다. 엔진의 `META-INF/LICENSE-unicode.txt`와 같은 방식이다.
    - 생성: `tools/` 아래 Java 6 도구로 원본에서 신뢰 비트에 `Websites`가 있는 루트만 골라 모듈 리소스를 만든다. TLS 불신 날짜와 Mozilla 적용 제약(이름 제약 등)도 리소스에 옮겨 검증에 쓴다. 원본 URL, 조회 날짜, 원본의 SHA-256, 이용 조건(CDLA-Permissive-2.0, CCADB 출처)을 리소스와 문서에 기록한다.
    - Mozilla가 루트 목록 밖에서 따로 적용하는 신뢰 변경(Mozilla wiki "CA/Additional_Trust_Changes": EV, OneCRL, Distrust After 등)은 불신 날짜와 적용 제약만 반영한다. OneCRL(중간 인증서 폐기 목록)은 반영하지 않는 한계로 기록한다.
    - 자동 갱신 없음: 모듈은 실행 중에 목록을 내려받지 않는다. 빌드도 목록을 가져오지 않는다(생성한 리소스를 저장소에 커밋한다). 목록을 바꾸려면 개발자가 도구를 다시 실행해 새 판을 낸다.
    - 한계 기록: 시간이 지나면 새 루트가 빠지고 불신·만료 반영이 늦어진다는 점을 README와 계약에 적는다.
    - 호스트는 설정으로 자기 `KeyStore`나 JRE `cacerts`를 대신 지정할 수 있다.
  - 인증서 검증:
    - X.509 v3 DER 해석, 경로 구성과 검증을 모듈에서 한다. 서명, 유효 기간, basicConstraints, keyUsage, extendedKeyUsage(serverAuth), nameConstraints, 경로 길이를 검사한다. JRE 6에는 EC 서명 검증이 없어 JRE `CertPathValidator`로는 ECDSA 인증서를 검증할 수 없기 때문이다.
    - 호스트 이름 검증(RFC 6125: SAN의 dNSName·iPAddress, 맨 왼쪽 한 단계 와일드카드)도 모듈이 한다. `HttpsURLConnection`의 JRE 검사는 그대로 남는다.
    - 폐기 확인(OCSP/CRL)은 하지 않는 것을 기본안으로 하고 한계로 기록한다. OCSP 스테이플링 응답의 사용 여부는 여기서 정한다.
  - 암호 구현:
    - TLS 1.3 기본 요소를 모듈에서 순수 Java로 구현한다. HKDF(RFC 5869)와 TLS 1.3 키 스케줄, AES(128/256)와 GCM, ChaCha20-Poly1305(RFC 8439), X25519(RFC 7748), NIST P-256/P-384의 ECDH와 ECDSA 검증, RSASSA-PSS와 PKCS#1 v1.5 서명 검증(`BigInteger`), Ed25519 검증(선택)이다.
    - SHA-256/384/512와 HMAC는 JRE의 `MessageDigest`/`Mac`을 쓸 수 있다.
    - AES는 JRE 6·7의 기본 JCE 정책이 128비트로 제한하므로 순수 Java로 구현하는 것을 기본안으로 한다. 난수는 `SecureRandom`을 쓴다.
    - JRE 7에 있는 EC 구현(SunEC)은 쓰지 않고, 6과 7에서 같은 코드가 동작하게 한다.
  - 성능 목표: 핸드셰이크 시간과 처리량의 목표를 정한다. 예: JRE 6u45에서 첫 핸드셰이크 1초 이내, 대용량 응답이 JRE 기본 경로보다 크게 느리지 않을 것.
- [x] P32-02. 모듈 골격을 만든다. 완료(2026-11-27): `tls13/`(POM, `crypto.Bytes`, 시험 `ModuleBoundaryTest`, `README.md`/`AGENTS.md`)를 만들고 부모 POM에 `engine` 뒤로 등록했다. `mvn -B -o -pl tls13 -am "-Dtest.filter=tls13" verify`에서 모듈 시험 2건이 JDK 6u45로 통과했고 `tls13/target/swingwebpanel-tls13.jar`가 만들어졌다. 브라우저·엔진 POM은 이 모듈에 의존하지 않는다. `tools/sourcecheck` 기본 경로, `docs/ARCHITECTURE.md`, 루트 README, `javadoc.sh`/`javadoc.bat`에 모듈을 추가했고 sourcecheck 위반은 0건이다.
  - `tls13/` POM: 부모 POM의 JDK 6 `javac` 설정과 라이선스(Apache 2.0)를 이어받고 `dependencies`를 비운다.
  - 시험 실행: 기존 자체 시험 실행기를 JDK 6 `java`로 실행한다. 산출 JAR을 패키징한다.
  - 문서: `tls13/README.md`(한국어), `tls13/AGENTS.md`를 만든다. `tools/sourcecheck` 기본 경로, `docs/ARCHITECTURE.md` 모듈 표, 루트 README 모듈 안내에도 추가한다.
  - 경계 강제: 모듈이 `engine`·`browser`·AWT/Swing을 참조하지 않음을 빌드로 확인한다(JRE만으로 컴파일, 상수 풀 검사; P26의 `engine-boundary`와 같은 방식).
  - 완료 조건: `mvn -o verify` 통과, JDK 6 컴파일, 제품 JAR에 모듈 클래스 없음, sourcecheck 0 위반.
- [x] P32-03. 암호 기본 요소를 구현한다. 각 하위 항목은 JDK 6u45에서 시험 벡터 전체가 통과해야 끝난다. 완료(2026-11-28): 하위 a~f. 공통 항목으로 `tools/tlsvectors`(Java 6 소스, Java 11 이상으로 실행)가 Zulu 25의 표준 공급자로 대조 벡터 168건(`tls13/src/test/resources/jca-vectors.txt`)을 만들었고, 시험 `crypto.JcaCrossCheckTest` 7건이 JDK 6u45에서 통과했다(AES-128/256-GCM과 ChaCha20-Poly1305의 0~1000바이트 평문, X25519, P-256/384/521의 ECDH와 ECDSA, 2048·2049·3072·4096비트 RSA의 PKCS #1 v1.5와 PSS(salt 길이는 해시 길이·0·20)). Wycheproof 자료는 쓰지 않았다. 모듈 시험은 모두 40건이다.
  - [x] P32-03-a. 입력: RFC 5869 HKDF 벡터, RFC 8448의 키 스케줄 중간값, TLS 1.2 PRF(P_SHA256, P_SHA384) 대조 자료. 기대: HKDF-Extract/Expand, HKDF-Expand-Label, Derive-Secret, TLS 1.2 PRF의 바이트 일치. 구현: 해시·HMAC 래퍼, TLS 1.3 키 스케줄, TLS 1.2 PRF. TLS 1.2 PRF에는 RFC 시험 벡터가 없으므로 공개 대조 자료를 쓰면 출처를 기록하고, P32-06의 상호 운용으로도 확인한다. 완료(2026-11-28): `crypto.HashAlg`(SHA-256/384/512와 직접 계산하는 HMAC), `Hkdf`, `KeySchedule13`, `Prf12`. 시험 `crypto.KdfTest` 6건이 JDK 6u45에서 통과했다(RFC 4231 HMAC, RFC 5869 사례 1~3, RFC 8448 3절의 early·handshake·traffic 비밀과 키·IV·서버 Finished, 공개 TLS 1.2 PRF 벡터). RFC 8448 원문을 시험 자료(`tls13/src/test/resources/rfc8448.txt`)로 두고 `Rfc8448` 도우미가 벡터를 원문에서 읽는다.
  - [x] P32-03-b. 입력: FIPS 197 부록의 AES 벡터, NIST CAVP의 GCM 벡터(96비트 IV, 128비트 태그), 변조한 암호문·태그·AAD. 기대: 암복호 일치, 변조는 평문을 내놓기 전에 거부. 구현: AES와 GCM(GHASH). 완료(2026-11-28): `crypto.Aes`(비트슬라이스, Boyar-Peralta S-box 회로, 네 블록 병렬), `Ghash`(표 없는 캐리리스 곱), `AesGcm`, 인터페이스 `Aead`. 시험 `crypto.AesGcmTest` 6건이 JDK 6u45에서 통과했다(S-box 256가지 입력을 정의와 비교, FIPS 197 부록 B·C.1~C.3, GCM 규격 시험 사례 1~4·13~16, GHASH 곱셈을 SP 800-38D 비트 단위 알고리즘과 204쌍 비교, 암호문·태그·연관 데이터의 모든 한 비트 변조 거부와 평문 미출력). 계획의 "NIST CAVP 벡터"는 P32-01의 결정대로 GCM 규격의 시험 사례로 대신했다. 처리량은 약 15 MB/s(16 KiB 레코드, 이 PC).
  - [x] P32-03-c. 입력: RFC 8439의 ChaCha20, Poly1305, AEAD 벡터와 변조 사례. 기대: 일치와 거부. 구현: ChaCha20-Poly1305. 완료(2026-11-28): `crypto.ChaCha20Poly1305`(Aead 구현)와 `Poly1305`(26비트 림 다섯 개). 시험 `crypto.ChaChaPolyTest` 5건이 JDK 6u45에서 통과했다(RFC 8439 2.3.2 블록 함수, 2.5.2와 부록 A.3 경계 사례 5~11의 Poly1305를 조각 크기를 바꿔 가며, 2.8.2 AEAD, 부록 A.5 복호화 예, 모든 한 비트 변조 거부와 평문 미출력).
  - [x] P32-03-d. 입력: RFC 7748의 X25519 벡터(1회와 1,000회 반복), 작은 차수의 점. 기대: 일치, 결과가 모두 0인 공유 비밀은 거부. 구현: X25519(몽고메리 사다리, 조건부 교환). 완료(2026-11-28): `crypto.X25519`(16비트 림 열여섯 개, 몽고메리 사다리, 마스크 조건부 교환, 모두 0인 공유 비밀 거부). 시험 `crypto.X25519Test` 4건이 JDK 6u45에서 통과했다(RFC 7748 5.2의 단일 벡터 둘과 1회·1,000회 반복, 6.1의 디피-헬먼 예, RFC 8448 추적의 키 쌍과 공유 비밀, 작은 차수의 점 일곱 개와 길이가 틀린 키의 거부). 스칼라 곱 한 번은 약 2 ms이다.
  - [x] P32-03-e. 입력: NIST CAVP의 P-256/P-384 ECDH와 ECDSA 검증 벡터, 곡선 밖의 점과 무한원점, 범위 밖의 r·s. 기대: 일치와 거부. 구현: 소수체·타원 곡선 산술, ECDH, ECDSA 검증. 완료(2026-11-28): `crypto.EcCurve`(P-256·P-384·P-521, 야코비 좌표, 사다리 곱과 샤미르 곱, 점 부호화·검증), `Ecdh`(임시 키 쌍, x 좌표 공유 비밀), `Ecdsa`(검증). 시험 `crypto.EcTest` 6건이 JDK 6u45에서 통과했다(매개변수 일관성: G가 곡선 위, n·G = 무한원점; RFC 6979 A.2.5~A.2.7의 키 쌍과 "sample" 서명을 세 곡선 × SHA-256/384/512로 검증하고 변조·범위 밖 r·s·곡선 밖 키 거부; RFC 5903 8절의 ECDH 예; 곡선 밖·압축·길이 오류·무한원점 부호화 거부). 곡선 상수는 RFC 5903 3절 원문과 대조했다. 계획의 "NIST CAVP 벡터"는 P32-01의 결정대로 RFC 벡터로 대신했다. `BigInteger`를 쓰므로 상수 시간이 아니다(문서화한 한계).
  - [x] P32-03-f. 입력: NIST CAVP의 RSA PKCS#1 v1.5와 RSASSA-PSS 검증 벡터, DigestInfo 변형과 짧은 키. 기대: 일치, 변형은 거부(DigestInfo는 엄격 비교). 구현: RSA 서명 검증, MGF1. Ed25519를 넣으면 RFC 8032 벡터를 더한다. 완료(2026-11-28): `crypto.RsaVerify`(PKCS #1 v1.5는 유효한 부호화를 만들어 통째로 비교, PSS는 MGF1·salt 길이 인수). 시험 `crypto.RsaVerifyTest` 4건이 JDK 6u45에서 통과했다(실행 중인 JRE의 SHA256/384/512withRSA 서명 검증; 개인 키로 만든 위조 부호화 거부: NULL 없는 DigestInfo, 다이제스트 뒤 여분 데이터, 블록 형식 2, 패딩 안의 0, 다른 해시의 DigestInfo; 길이·범위 밖 서명, 지수 1·짝수 지수·짝수 법, 512비트 키; PSS의 트레일러·패딩·구분자·최상위 비트·salt 길이). Ed25519는 P32-01의 결정대로 구현하지 않았다. "NIST CAVP 벡터"는 JRE가 만든 서명과 아래 공통 대조 자료로 대신했다.
  - 공통: 추가 검증 자료(예: Wycheproof 시험 벡터, Apache 2.0)를 쓰면 `tools/`의 도구로 받고 판본과 이용 조건을 기록한다. 더 새 JRE의 JCA로 만든 대조 자료도 `tools/`의 도구로 생성하고 생성한 JRE 판을 기록한다.
- [x] P32-04. X.509 해석, 경로 검증, 신뢰 저장소를 구현한다. 완료(2026-11-28): 하위 a~c. `mvn -B -o -pl tls13 -am "-Dtest.filter=tls13" verify`에서 모듈 시험 62건이 JDK 6u45로 통과했다.
  - [x] P32-04-a. 입력: 실제 사이트의 RSA·ECDSA 인증서, 잘린 DER, 잘못된 길이, 지나치게 깊은 중첩, 알 수 없는 critical 확장. 기대: TBS·확장·공개 키(RSA/EC/Ed25519)를 정확히 해석하고, 손상된 입력은 예외 누수 없이 검증 실패로 끝난다. 구현: DER 해석기, 인증서 모델. 완료(2026-11-28): `x509.Der`·`X509Cert`·`SubjectKey`·`SignatureAlgorithm`. 시험 `x509.X509ParseTest` 6건이 JDK 6u45에서 통과했다(RSA·EC 세 곡선·PSS 인증서의 필드와 확장, 약하거나 모르는 서명 알고리즘, 모든 길이에서 자른 인증서와 바이트를 하나씩 바꾼 인증서가 MALFORMED로만 끝남, 구조 결함 14종, 엄격한 DER, 5,000겹 중첩). 실제 사이트 인증서는 14개 호스트의 사슬(`real-chains.txt`)을 `x509.TrustStoreTest.testRealServerChains`가 해석·검증한다.
  - [x] P32-04-b. 입력: 시험용으로 만든 인증서 사슬(정상, 만료, 아직 유효하지 않음, 이름 불일치, 자체 서명, 미신뢰 루트, 중간 인증서 누락과 순서 뒤바뀜, CA가 아닌 중간 인증서, EKU 불일치, 이름 제약 위반, 약한 RSA 키, SHA-1 서명, 와일드카드 경계). 기대: 정상만 통과하고 나머지는 이유가 구분된 오류로 끝난다. 구현: 경로 구성·검증, 호스트 이름 검증. 완료(2026-11-28): `x509.PathValidator`(깊이 우선 경로 탐색, 서명 검사 횟수 상한), `HostNames`, `NameConstraints`, `TrustRoot`, `TrustStore`. 시험 `x509.PathValidatorTest` 8건과 `x509.HostNamesTest` 4건이 JDK 6u45에서 통과했다. 시험용 인증서는 시험 코드의 `CertBuilder`·`TestKey`·`DerWriter`가 JRE 6에서 만든다(RSA PKCS #1 v1.5·PSS, ECDSA 서명 포함). 거부 이유는 `X509Exception.Reason`으로 구분한다: 만료, 아직 유효하지 않음, 이름 불일치, 자체 서명·미신뢰 루트·중간 인증서 누락(UNTRUSTED), CA가 아닌 발급자, 키 용도, 확장 키 용도, 경로 길이, 이름 제약(DNS·IP·디렉터리 이름, 루트와 루트 프로그램의 제약), 1024비트 RSA 키, SHA-1 서명, 틀린 서명, 모르는 critical 확장, 불신 날짜. 순서가 뒤바뀐 사슬과 만료·유효 중간 인증서가 섞인 사슬은 통과한다. 한계: 이름은 바이트 단위로 비교하고, 정책 확장은 강제하지 않으며, 폐기 확인을 하지 않는다.
  - [x] P32-04-c. 입력: 작업 시점의 최신 Mozilla CA 목록 원본(CCADB의 "Mozilla Included CA Certificate Report")과 생성 도구, 호스트가 지정한 `KeyStore`. 기대: 서버 인증을 신뢰하는 루트만 담은 모듈 리소스를 같은 원본에서 같은 결과로 생성하고, TLS 불신 날짜와 Mozilla 적용 제약을 반영하며, 원본 조회 날짜·SHA-256과 CDLA-Permissive-2.0 문구·CCADB 출처를 함께 배포한다. 실행 중이나 빌드 중에 목록을 내려받는 경로가 없다. 지정한 저장소는 기본 목록을 대신한다. 구현: `tools/<도구 이름>`(AGENTS.md·README.md 포함)과 모듈 리소스·설정. 완료(2026-11-28): `tools/cabundle`(Java 6, AGENTS.md·README.md 포함)가 2026-11-28에 받은 CCADB 보고서(SHA-256 `f069fdc3…91b9`)에서 웹 사이트 신뢰 루트 112개를 모듈 자료 `mozilla-roots.txt`로 만들었다(불신 날짜 3개, 적용 제약 1개 `*.tr`; 같은 입력으로 같은 출력 확인). CDLA-Permissive-2.0 문구와 CCADB 출처 고지는 `META-INF/LICENSE-ccadb.txt`와 자료 머리 줄에 있고 모듈 JAR에 들어감을 확인했다. 실행 중·빌드 중에 목록을 내려받는 코드는 없다. `TrustStore.of(KeyStore)`가 기본 목록을 대신한다. 시험 `x509.TrustStoreTest` 4건 통과. 기록은 `docs/progress/tls13.md` 4절.
- [x] P32-05. TLS 1.3·1.2 핸드셰이크와 레코드 계층, JSSE 소켓을 구현한다. 하위 a~e와 두 버전의 독립 JSSE 상호 운용 시험을 검증했다.
  - [x] P32-05-a. 입력: RFC 8448의 1-RTT 예시 추적과 HelloRetryRequest 추적. 기대: 결정적 난수로 ClientHello부터 Finished까지 바이트 단위로 재현한다. 구현: TLS 1.3 핸드셰이크 메시지 부호화·해석, 전사 해시, 키 스케줄 연결. 완료(2026-11-28): `proto.ClientHello`·`ServerHello`·`ClientHandshake`·`HandshakeIo`. 시험 `proto.Rfc8448TraceTest` 4건이 JDK 6u45에서 통과했다: RFC 8448의 3절(1-RTT), 5절(HelloRetryRequest), 7절(호환 모드)에서 추적의 개인 키와 ClientHello를 주고 서버의 레코드를 먹이면 클라이언트가 쓰는 모든 레코드(Finished, 응용 데이터, 경보)가 추적과 바이트 단위로 같다. 6절(인증서 요청)은 빈 Certificate로 답하므로 클라이언트의 비행을 추적의 키로 복호화해 확인한다. ClientHello 자체는 추적의 것을 보낸다(추적 클라이언트의 확장 구성이 모듈과 다르다). 모듈이 만드는 ClientHello는 `proto.HandshakeTest`의 시험 서버가 해석해 확인한다.
  - [x] P32-05-b. 입력: 조각나거나 합쳐진 레코드, 최대 크기를 넘는 레코드, TLS 1.3의 내용 패딩, TLS 1.2 GCM의 명시적 nonce와 순서 번호, 핸드셰이크 뒤의 KeyUpdate·NewSessionTicket, 변경 암호 사양(CCS) 레코드, 경보, `close_notify`, 잘린 연결. 기대: RFC 8446 5장과 RFC 5246 6장의 처리와 오류 경보. 구현: 두 버전의 레코드 계층. 완료(2026-11-28): `proto.RecordLayer`·`Connection`. 시험 `proto.RecordProtocolTest` 5건이 JDK 6u45에서 통과했다(1바이트·3바이트 레코드로 조각난 핸드셰이크와 합쳐진 비행, TLS 1.3 패딩과 빈 레코드, 바깥 길이·내부 평문·내용 길이 초과, 손상된 레코드, 보호되지 않은 레코드, 핸드셰이크 뒤의 `change_cipher_spec`, 양방향 KeyUpdate와 잘못된 KeyUpdate, NewSessionTicket, TLS 1.2의 임의 명시적 nonce와 HelloRequest, 치명적·경고 경보, `close_notify`, 레코드 사이·도중에 끊긴 연결).
  - [x] P32-05-c. 입력: TLS 1.2의 ECDHE_RSA·ECDHE_ECDSA × AES-GCM·ChaCha20-Poly1305 핸드셰이크, EMS 사용·미사용, 서버의 HelloRequest 및 세션 재개 시도. JRE 6·7에서 고정 난수 ClientHello와 독립 JSSE 서버로 여섯 스위트를 확인했다. 재협상과 세션 재개 거부는 `RecordProtocolTest`와 `HandshakeFailureTest`로 확인했다.
  - [x] P32-05-d. 입력: 잘못된 Finished, 위조한 CertificateVerify·ServerKeyExchange 서명, 예상 밖의 메시지 순서, 지원하지 않는 그룹·스위트·서명, TLS 1.1 이하를 고른 ServerHello, TLS 1.2를 고르면서 다운그레이드 표식이 있는 ServerHello. 기대: 연결을 끊고 원인이 구분된 `SSLException` 계열 예외를 던진다. 협상 실패(공통 버전·스위트 없음)와 그 밖의 실패(서명·Finished·인증서)를 구분해 알 수 있다(P32-07의 재시도 판정에 쓴다). 구현: 두 버전의 핸드셰이크 상태 기계. 완료(2026-11-28): `Tls13Exception`(종류 `NEGOTIATION`·`CERTIFICATE`·`PROTOCOL`·`PEER_ALERT`)과 `Tls13Failures.isNegotiationFailure`. 시험 `proto.HandshakeFailureTest` 6건이 JDK 6u45에서 통과했다(사례마다 예외의 종류, 클라이언트가 보낸 경보, 협상 실패 여부를 확인). 협상 실패는 ClientHello를 거절하는 경보 셋과 TLS 1.1 이하의 ServerHello뿐이며, 판정표는 `docs/progress/tls13.md` 5.2절.
  - [x] P32-05-e. 입력: `startHandshake`, 입출력 스트림, `setSoTimeout`, 다른 스레드의 `close`(취소 훅), 읽기·쓰기의 동시 사용, `getSession()`의 인증서·스위트·프로토콜, `HandshakeCompletedListener`, `createSocket(Socket, host, port, autoClose)`, 연결되지 않은 `createSocket()`의 JRE 6·7 동작. 기대: `HttpsURLConnection`과 `net.SocketHttpClient`가 그대로 쓰고 SNI가 전송된다(JRE 6u45와 7u80 모두에서 확인). 구현: `SSLSocketFactory`·`SSLSocket`·`SSLSession` 구현. 완료(2026-11-28): `Tls13SocketFactory`, `Tls13Config`, 패키지 전용 `TlsSocket`·`TlsSession`. 시험 `proto.SocketFactoryTest` 9건이 JDK 6u45에서 통과했고, `proto` 시험 30건 전체가 JDK 7u80·8u202·Zulu 25에서도 통과했다. `HttpsURLConnection`에 팩터리를 설치하면 서버가 받은 서버 이름이 요청한 호스트와 같다(JRE 6u45와 7u80 모두에서 SNI 전송 확인). 한계: 핸드셰이크 도중의 읽기 제한 시간은 연결을 끝낸다. 옛 `getPeerCertificateChain()`은 JRE 15 이상에서 쓸 수 없다.
- [x] P32-06. 상호 운용과 실제 사이트로 검증한다. 자동 시험, 실환경 확인과 수치를 `docs/progress/tls13.md` 6절에 기록했다.
  - [x] P32-06-a. Zulu 25 루프백 JSSE 서버와 Java 6·7·8 클라이언트에서 TLS 1.3 스위트 3개, TLS 1.2 스위트 6개, 각 버전의 그룹 3개, 인증서와 협상 실패 사례를 확인했다.
  - [x] P32-06-b. Java 6u45·7u80에서 조사 대상 14개 호스트와 TLS 1.2 전용 주소의 HTTPS 응답, badssl 인증서 4개의 거부를 확인했다.
  - [x] P32-06-c. X25519·RSA 2048·AES-128-GCM과 4 MiB 응답으로 Java 6u45·7u80에서 첫 연결·예열 후 연결·수신 처리량 목표를 확인했다.
  - 로컬 TLS 1.3 서버:
    - JRE 6에는 TLS 1.3 서버가 없다. 그래서 시험이 더 새 JDK(11 이상, 예: 이 PC의 Zulu 25)의 JSSE로 만든 시험 전용 서버를 별도 JVM 프로세스로 띄운다. 외부 프로세스 실행은 시험 코드에만 둔다.
    - 서버 JDK 경로는 환경 변수로 지정하고, 찾지 못하면 이유를 기록하고 건너뛴다. 서버 소스는 Java 6 문법으로 쓰고, 그룹·스위트 제한은 시스템 속성으로 준다.
    - TLS 1.3 확인 사례: 스위트 세 가지와 그룹 세 가지 각각, HelloRetryRequest 유도, 클라이언트 인증서 요청, KeyUpdate, 큰 응답, 서버의 비정상 종료, 시험용 루트로 만든 정상·만료·이름 불일치 인증서.
    - TLS 1.2 확인 사례: 서버를 TLS 1.2로 제한하고 스위트 여섯 가지와 그룹 세 가지 각각, RSA·ECDSA 서버 인증서, `extended_master_secret`을 끈 서버, 큰 응답.
    - 모듈이 연결하지 않는 서버: TLS 1.1 이하만 받는 서버와 CBC 스위트만 받는 서버에서 모듈이 협상 실패로 끝나는지 확인한다(브라우저의 JRE 재시도는 P32-07에서 확인).
  - 실제 사이트(사람 확인, 기록):
    - 2026-11-27 조사와 같은 사이트 목록과 TLS 1.2만 받는 사이트가 열리는지, badssl.com 계열의 잘못된 인증서가 거부되는지 JRE 6u45와 7u80에서 확인한다.
    - 결과는 날짜와 함께 `docs/progress/tls13.md`에 자동 검증과 구분해 기록한다.
  - 성능: P32-01의 목표 대비 핸드셰이크 시간과 처리량을 JRE 6u45·7u80에서 측정해 기록한다.
- [x] P32-07. 브라우저 컴포넌트에 모듈을 선택적으로 불러오는 메서드를 추가한다. 구현과 검증은 `docs/progress/tls13.md` 7절에 기록했다.
  - [x] P32-07-a. 모듈 가용 여부, EDT 알림, clean/dispose, 폐기 후 수거와 살아 있는 팝업의 SSL 상속을 시험했다.
  - [x] P32-07-b. 독립 JSSE 서버로 HTTPS, CORS 사전 요청과 본 요청, 호스트 훅, 협상 실패와 인증서 실패의 재시도 순서를 확인했다.
  - 공개 API: 아래 이름은 기본안이며, 구현 중 조정하면 계약 문서와 기능 표를 함께 갱신한다. `docs/API_CONTRACT.md` 확장 메서드 절과 기능 표의 API 행에 추가한다.
    - `public static boolean isTls13ModuleAvailable()`: 모듈 클래스를 불러올 수 있으면 true이다. 컨텍스트 클래스 로더, 그다음 이 라이브러리의 클래스 로더에서 찾는다.
    - `public void setTls13ModuleEnabled(boolean enabled)` / `public boolean isTls13ModuleEnabled()`: 생성 직후 값은 false이다.
      - 모듈이 없는데 true를 지정하면 `IllegalStateException`이다(거짓 성공 금지, P03-01).
      - 어느 스레드에서나 호출할 수 있고 다음 연결부터 적용한다.
      - 값이 바뀌면 속성 변경 알림(`PROPERTY_TLS13_MODULE_ENABLED`)을 EDT에서 발생시킨다.
      - `clean()`은 값을 유지한다. `dispose()` 뒤 변경은 `IllegalStateException`이다.
      - 페이지가 연 창(P31-08)은 여는 창의 SSL 설정(`creator.configureSsl`)을 따르므로 함께 적용된다.
  - 불러오기:
    - 브라우저는 컴파일 시 모듈에 의존하지 않는다. 알려진 공개 클래스 이름이나 `java.util.ServiceLoader`(Java 6 표준)로 모듈의 `SSLSocketFactory`를 얻는다.
    - 모듈이 없거나 초기화에 실패해도 브라우저는 기존 동작을 유지한다.
  - 적용:
    - 켜져 있으면 기본 `configureSsl`이 기존 `DefaultSslConfigurer` 대신 모듈 팩터리를 연결에 설치한다.
    - 호스트가 `configureSsl`을 재정의하고 `super`를 부르지 않으면 모듈은 쓰이지 않는다(계약에 명시).
    - 주 문서, 하위 리소스, Fetch/XHR, EventSource, 다운로드, 자체 소켓 클라이언트(CORS 사전 요청), 프레임, 팝업이 모두 이 경로를 쓰는지 확인한다.
  - 재시도 순서(기본안):
    - 모듈이 협상 실패(공통 버전·스위트 없음, 서버가 TLS 1.1 이하를 고름)로 끝나면 같은 주소를 JRE 기본 JSSE로 한 번 다시 시도한다. 그것도 실패하면 기존 http 재시도(P04-08)를 따른다.
    - 인증서·호스트 이름 검증 실패, 서명·Finished 검증 실패, 다운그레이드 표식은 JRE로 다시 시도하지 않고 기존 규칙으로 넘어간다. 모듈이 거부한 인증서를 JRE의 낡은 목록이 받아들이지 않게 하고, 공격자가 일부러 실패를 일으켜 약한 경로로 내리는 것을 막기 위해서이다.
    - 브라우저는 컴파일 시 모듈에 의존하지 않으므로, 협상 실패 여부는 모듈이 공개한 판정 수단(예: 공개 정적 메서드를 리플렉션으로 호출)으로 알아낸다.
    - DNS·연결 거부·시간 초과 같은 연결 실패는 JSSE 재시도 없이 기존 규칙을 따른다. 순환과 중복 재시도를 막는다.
  - 시험(JRE 6): P32-06의 로컬 TLS 1.3 서버로 다음을 확인한다. 켬과 끔, 모듈이 없는 클래스 로더, 재정의한 `configureSsl`, 재시도 순서, 팝업 상속, `clean()`·`dispose()`, 폐기 뒤 수거.
- [x] P32-08. desktopapp이 Java 6·7에서만 모듈을 쓰게 한다.
  - [x] P32-08-a. 탭·창·팝업에 같은 정책을 적용하고 도움말에 TLS 설정을 표시한다. 실행 JAR의 smoke에서 Java 6u45·7u80은 모듈, 8u202·Zulu 25는 JRE를 선택했다.
  - [x] P32-08-b. JRE 6u45·7u80의 실제 앱 창에서 TLS 1.3·1.2 HTTPS 페이지를 각각 확인했다. `docs/progress/uicheck.md`에 화면 검증을 기록했다.
  - 탐지: `java.specification.version`이 `1.6` 또는 `1.7`이면 해당한다. 그 밖의 값과 읽을 수 없는 경우는 해당하지 않는다.
  - 사용: 해당하고 모듈을 불러올 수 있으면 모든 탭·창·팝업의 SwingWebPanel에 `setTls13ModuleEnabled(true)`를 적용한다. Java 8 이상에서는 켜지 않는다(사용자 결정). TLS 1.3이 없는 8u261 이전 JDK 8도 켜지 않는다는 점을 기록한다.
  - 패키징: desktopapp이 모듈에 의존하여 실행 JAR(`swingwebpanel-desktopapp.jar`)에 합친다.
  - 실패 처리: 모듈을 불러오지 못하면 JRE 기본 경로로 동작하고 한 번 알린다(상태 표시줄 또는 콘솔).
  - 표시: 도움말의 정보 창에 사용 중인 TLS 경로(자체 TLS 모듈 또는 JRE)를 보이는 것을 기본안으로 한다. 설정 화면에는 노출하지 않는다.
  - 시험:
    - 탐지 함수의 값별 단위 시험.
    - JRE 6u45에서는 켜지고 JRE 8u202와 25에서는 꺼지는지 `java -jar ... --smoke`로 확인한다.
    - JRE 6u45와 7u80의 실제 창에서 HTTPS 사이트를 여는지 `tools/uicheck`로 확인하여 `docs/progress/uicheck.md`에 기록한다.
- [x] P32-09. 검증하고 문서화한 뒤 P32를 완료 처리한다. P32 시험과 검증을 모두 마쳤다. 전체 브라우저 회귀의 기존 Web Audio 실패 3건은 변경 전 비교로 재현했으며 P22-16-c4에 남아 있다. 결과와 배포 점검은 `docs/progress/tls13.md` 9절에 있다.
  - 회귀: 전체 회귀(엔진·브라우저·앱·모듈), JRE 6u45·7u80·8u202의 실행, sourcecheck 0 위반을 확인한다.
  - 문서: `docs/API_CONTRACT.md`, `docs/FEATURE_MATRIX.md`(NET 행, 새 API 행, 모듈 행), `docs/ARCHITECTURE.md`, 루트 README 두 개(모듈 사용법, 보안 경고, License 절의 CCADB 자료 고지), `tls13/README.md`·`tls13/AGENTS.md`, `desktopapp/README.md`, `docs/progress/tls13.md`, `docs/PROGRESS.md`를 갱신한다.
  - 라이선스 확인: 모듈 JAR과 desktopapp 실행 JAR에 CDLA-Permissive-2.0 문구와 CCADB 출처 고지가 들어 있고, MPL 자료(`certdata.txt`)에서 만든 파일이 없는지 확인한다.
  - 기록: 자체 구현의 보안 한계(부채널, 폐기 확인 없음, 자동 갱신하지 않는 루트 목록과 그 원본 리비전, 세션 재개 없음)와 모듈이 연결하지 않는 서버(TLS 1.1 이하, CBC 스위트만 받는 서버)의 처리를 기록한다.

### P33. TLS 1.3 양자내성암호 지원

선행 작업: P32. 2026-12-11 사용자 요청에 따라 추가했다. Java 6·7에서도 선택 TLS 모듈을 통해 TLS 1.3 양자내성 키 교환과 ML-DSA 서버 인증을 지원한다. 구현과 검증은 [P33 기록](docs/progress/tls-pq.md)에 있다.

- [x] P33-01. 작업 시점의 표준과 상호 운용 현황, 대상 그룹, 협상 우선순위, 호환성 및 실패 정책을 확정한다. 완료(2026-12-11): RFC 10024의 세 하이브리드 그룹과 FIPS 203을 기준으로 삼았다. `X25519MLKEM768`을 기본으로 우선 제안하고 고전 그룹도 지원한다. 설계와 실패 정책은 [규격과 적용 범위](docs/progress/tls-pq.md)에 기록했다. 양자내성 인증서·서명은 P33-04에 따로 추적한다.
- [x] P33-02. 선정된 양자내성 및 하이브리드 키 교환을 외부 의존성 없이 구현하고 TLS 1.3 핸드셰이크와 연결한다. 완료(2026-12-11): 하위 항목 세 가지 구현과 검증을 마쳤다.
  - [x] P33-02-a. FIPS 202 SHA3-256/512 및 SHAKE128/256을 Java 6으로 구현한다. 완료(2026-12-11): `KeccakTest`의 빈 입력, 블록 경계와 여러 블록의 입출력이 독립 구현과 일치했다. JRE 6u45·7u80에서 이 시험이 각각 통과했고 Java 6 전체 TLS 회귀 99건이 통과했다.
  - [x] P33-02-b. FIPS 203 ML-KEM-768·1024 클라이언트 키 생성과 역캡슐화를 구현한다. 완료(2026-12-11): `MlKem`과 `MlKemPolynomial`에 키 생성, 역캡슐화, 암묵적 거부, 개인 키 소유·정리를 구현했다. JRE 6·7에서 ACVP 벡터 16개와 입력 오류·키 폐기 시험을 확인했다. 소스 수준 부채널 검토는 [설계 기록](docs/progress/tls-pq.md)에 있다. 연결 수명에 묶는 작업은 P33-02-c에서 검증한다.
  - [x] P33-02-c. 세 그룹을 ClientHello, HelloRetryRequest, ServerHello와 키 스케줄에 연결한다. 완료(2026-12-11): OpenSSL 4.1.1과 세 그룹의 정상 응답, HelloRetryRequest, 고전 연결, 양자내성 필수 설정의 협상 실패를 검증했다. 잘못된 길이와 ECDHE 값은 직접 시험에서 `illegal_parameter`를 반환했다. JRE 6u45·7u80에서 기존 검증을 포함한 TLS 회귀가 각각 104건 통과했다.
- [x] P33-03. 독립 구현과 Java 6·7에서 상호 운용을 검증한다. 완료(2026-12-11): OpenSSL 4.1.1 루프백 서버에서 하이브리드 그룹 세 가지, HelloRetryRequest, 고전 연결 및 하이브리드 필수 설정의 실패를 확인했다. 두 JVM의 SwingWebPanel과 독립 HTTPS 예제 경로에서 응답을 받았다. [검증 기록](docs/progress/tls-pq.md), 기능 표, 계약 및 README를 갱신했다.
- [x] P33-04. TLS 1.3 양자내성 서버 인증을 구현한다. 완료(2026-12-11): RFC 9881 X.509 공개 키와 사슬 서명, TLS 초안 06의 ML-DSA CertificateVerify를 검증한다. 아래 네 하위 항목을 구현하고 Java 6·7에서 확인했다.
  - [x] P33-04-a. FIPS 204와 정오표, RFC 9881, IANA 코드 포인트, OpenSSL 시험 환경을 대조한다. 완료(2026-12-11): ML-DSA-44·65·87의 검증 전용 클라이언트 범위, 판본, 입력 크기, 오류 및 상호 운용 기준을 [인증 설계](docs/progress/tls-pq.md#p33-04-a-양자내성-인증-설계)에 기록했다.
  - [x] P33-04-b. FIPS 204 pure ML-DSA 검증을 세 매개변수 집합에 구현한다. 완료(2026-12-11): `MlDsa`와 `MlDsaPolynomial`을 구현했다. NIST ACVP 서명 12개, 잘못된 길이·힌트·응답 계수 및 변경한 메시지·컨텍스트를 JRE 6u45·7u80에서 확인했다.
  - [x] P33-04-c. RFC 9881의 공개 키·서명을 인증서 사슬 검증에 연결한다. 완료(2026-12-11): OpenSSL이 만든 세 집합 혼합 경로, 다른 발급자, 손상된 서명, 잘못된 OID·길이·알고리즘 매개변수·키 용도와 호스트 이름 불일치를 JRE 6u45·7u80에서 검증했다. 각 런타임에서 관련 시험 14건을 통과했다.
  - [x] P33-04-d. TLS 1.3 서버 CertificateVerify 협상을 연결한다. 완료(2026-12-11): Java 6u45·7u80에서 OpenSSL이 ML-DSA-44·65·87만 허용할 때 독립 HTTPS 요청이 각각 성공했다. 두 JVM의 Swing 경로에서도 HTTPS 원문을 받았다. 유효하지 않은 서명·집합 불일치와 TLS 1.2 제안 거부를 확인했다. TLS 회귀 각각 109건, 기존 브라우저 연동 5건 통과.

### P34. 선택형 CPU 비디오 재생 (AV1·VP9)

선행 작업: P22의 현재 배포 검증 및 P23~P33 전체. 2026-12-11 사용자 요청에 따라 최후순위로 추가했다. 비디오 코덱은 AV1과 VP9으로 한정한다. 외부 라이브러리와 네이티브 코드 없이 Java 6에서 실행되는 CPU 디코더를 별도 선택 모듈로 제공한다. 모듈을 사용하지 않는 환경과 지원하지 않는 비디오에는 EXC-01의 미지원 표시를 적용한다.

- [x] P34-01. 착수 시점의 AV1·VP9 비트스트림 규격, 대상 프로파일·색상·비트 깊이, 컨테이너와 MIME 매핑을 확정한다. 기존 AVIF의 AV1 구현과 WebM 컨테이너를 재사용할 수 있는 범위를 평가하고, 독립 참조 출력 및 오류 검증 자료를 선정한다. [설계와 참조 출력](docs/progress/video.md).
- [x] P34-02. 선정한 AV1·VP9 영상 프레임을 CPU로 디코딩하고 프레임 간 참조, 타임스탬프, 탐색 시 상태 재구성 및 손상 입력의 실패를 각각 검증한다. 지원 범위와 메모리·시간 한도를 기능 표에 기록한다.
  - [x] P34-02-a. WebM 트랙과 블록의 영상 인덱스. 멀티트랙 WebM과 손상된 타임스탬프를 입력해 `WebmFile`의 트랙 정보와 패킷 바이트 범위·시각·임의 접근 플래그를 검증했다. 기존 Opus·Vorbis를 포함한 JRE 6u45의 WebM 회귀 17건이 통과했다.
  - [x] P34-02-b. 기존 `Av1Decoder`를 이용한 AV1 WebM 영상 출력. 키 프레임, 인터 프레임, 숨은 참조 프레임과 탐색 결과를 독립 출력과 대조했다. 잘린 WebM과 손상 OBU는 오류로 처리했다. [JRE 6 검증](docs/progress/video.md).
  - [x] P34-02-c. VP9 프레임 구성·상태와 CPU 디코더. libvpx의 키·인터 프레임, 슈퍼프레임 및 손상 입력을 사용해 VP9 출력 평면과 탐색 후 상태를 대조한다.
    - [x] P34-02-c1. VP9 Profile 0 패킷 경계와 비압축 헤더. `Vp9Packet`과 `Vp9FrameHeader`에서 libvpx WebM의 키·인터 패킷 30개와 화면 크기, 참조 슬롯, 타일 경계, 슈퍼프레임 및 손상 입력을 JRE 6u45로 확인했다.
    - [x] P34-02-c2. VP9 압축 헤더와 타일에서 확률, 분할, 모드, 계수와 움직임 벡터를 해독한다. libvpx의 키·인터 프레임에서 읽은 구문과 색인 순서를 대조한다.
      - [x] P34-02-c2-a. Boolean 엔트로피 해독과 압축 헤더 확률 갱신. `Vp9BoolDecoder`와 `Vp9CompressedHeader`에서 libvpx의 압축 헤더 30개, 확률 역매핑과 손상·절단 파티션을 JRE 6u45로 확인했다.
      - [x] P34-02-c2-b. VP9 기본 확률 문맥, 타일 분할·블록 모드, 좌·상 경계 문맥과 프레임 간 확률 문맥을 구현한다. 규격 표와 키·인터 타일에 대해 독립 참조의 모드 및 분할을 대조한다.
        - [x] P34-02-c2-b1. VP9 규격 §10.4–10.5 기본 확률 표를 `tools/vp9probgen`으로 추출했다. `Vp9DefaultProbabilities`의 2,933바이트 표와 확률 문맥 사본을 JRE 6u45에서 확인하고 압축 헤더 30개에 적용했다.
        - [x] P34-02-c2-b2. `Vp9TileSyntax`에서 분할과 인트라 휘도·색차 예측 분기를 읽는다. 고정 산술 부호로 중앙·가장자리 분할, 키·인터의 확률 선택, DC와 TrueMotion 모드를 JRE 6u45에서 대조했다.
        - [x] P34-02-c2-b3. 타일 전체를 순회하고 상·좌 블록 상태, 분할·스킵·세그먼트·변환·모드의 문맥, 프레임 간 확률 적응을 연결한다. 실제 키·인터 타일의 블록 경계와 최종 엔트로피 위치를 비교한다.
          - [x] P34-02-c2-b3-a. `Vp9TilePartitions`로 슈퍼블록 순회·재귀 분할과 상·좌 분할 마스크를 구현했다. JRE 6u45에서 72×72 타일의 네 경계 블록 위치와 잎의 처리 순서를 확인했다.
          - [x] P34-02-c2-b3-b. 세그먼트가 없는 인트라 블록에서 `Vp9IntraBlockMode`의 스킵, 고정·선택 변환 크기와 8×8 미만의 이웃 모드 배치를 JRE 6u45로 확인했다.
          - [x] P34-02-c2-b3-c. 공통 `Vp9BlockMode`의 인터 플래그 및 `Vp9InterReferences`의 단일·복합 참조 선택 문맥을 구현했다. JRE 6u45에서 고정 산술 입력과 이웃 조합의 참조, 모드·보간 분기를 확인했다.
          - [x] P34-02-c2-b3-d. `Vp9VideoTile`이 VP9 타일 행·열의 산술 구간, 열별 왼쪽 경계 및 공유 위쪽 문맥을 처리한다. JRE 6u45에서 타일 열 두 개를 포함한 libvpx 키·인터 네 프레임의 817,344표본 및 잘못된 타일 크기를 확인했다.
            - [x] P34-02-c2-b3-d1. 타일 행 두 개가 있는 독립 시험 데이터의 12,288표본을 libvpx와 JRE 6u45 제품에서 대조했다.
          - [x] P34-02-c2-b3-e. `Vp9Segments`의 세그먼트 맵·특성, 이전 맵 유지와 시점 예측을 타일과 양자화·필터에 연결했다. libvpx의 세그먼트 클립 두 개를 JRE 6u45로 대조했다.
          - [x] P34-02-c2-b3-f. `Vp9ProbabilityCounts`가 비병렬 프레임의 계수·모드·벡터 분기 관측치에서 확률을 적응시킨다. JRE 6u45에서 libvpx 비병렬 시퀀스의 18프레임과 186,624표본을 비교했다.
      - [x] P34-02-c2-c. VP9 변환 계수 및 움직임 벡터를 해독한다. 손실·무손실 변환, 스킵, 서브블록 및 각 참조 프레임의 벡터와 계수를 확인한다.
        - [x] P34-02-c2-c1. `Vp9CoefficientToken`과 규격의 파레토 확률을 이용해 종료·0·음수·분류별 추가 비트와 계수 문맥의 에너지 분류를 JRE 6u45에서 확인했다.
        - [x] P34-02-c2-c2. 변환 크기와 주사 순서에 따라 계수 문맥을 갱신하고 타일의 잔차를 읽는다. 실제 키·인터 타일과 손실·무손실 계수의 끝 위치를 대조한다.
          - [x] P34-02-c2-c2-a. `Vp9TransformCoefficients`에서 규격의 변환 주사를 사용해 양자화 계수를 공간 위치에 저장한다. JRE 6u45에서 행·열·기본 주사의 해당 위치, 0 뒤의 계속 읽기 및 블록 종료를 확인했다.
          - [x] P34-02-c2-c2-b. `Vp9IntraTile`에서 단일 타일 인트라의 세 색면 변환을 연결했다. libvpx의 손실 키 프레임 두 개를 끝까지 읽고 잘린 타일은 거부했다. JRE 6u45로 확인했다.
        - [x] P34-02-c2-c3-a. `Vp9MotionVector`에서 NEWMV의 부호 있는 행·열 차이와 정밀도 비트를 해독한다. 기본 확률의 고정 산술 입력과 libvpx 패킷의 참조·문맥·보간 헤더를 JRE 6u45로 대조했다.
        - [x] P34-02-c2-c3-b. 이웃 및 이전 프레임 후보에 움직임 벡터 복호를 연결한다. libvpx 인터 타일의 단일·복합 참조와 서브블록 벡터를 대조한다.
          - [x] P34-02-c2-c3-b1. `Vp9MotionCandidates`와 `Vp9VideoTile`에서 이웃·이전 프레임·서브블록의 벡터와 구문을 결합했다. libvpx의 단일 참조 시퀀스 30프레임을 JRE 6u45에서 표본으로 대조했다.
          - [x] P34-02-c2-c3-b2. libvpx의 두 패스 스트림에서 단일·복합 참조와 서로 다른 서브블록 벡터가 실제로 선택되는지 확인하고 모든 표시 평면을 JRE 6u45에서 대조했다.
    - [x] P34-02-c3. VP9 프레임 복원과 참조 갱신, 루프 필터를 연결한다. libvpx의 평면과 탐색 전후 표본을 비교한다.
      - [x] P34-02-c3-a. `Vp9LosslessFrame`의 무손실 인트라 복원을 구현했다. 세그먼트·루프 필터가 없는 단일 타일 4:2:0 프레임 두 개를 libvpx의 4,608개 표본과 JRE 6u45에서 정확히 대조했다.
      - [x] P34-02-c3-b. `Vp9IntraFrame`과 `Vp9InverseTransform`에서 손실 인트라의 역양자화와 고정소수점 역변환을 연결했다. 루프 필터를 끈 두 libvpx 키 프레임의 9,216표본을 JRE 6u45에서 정확히 대조했다.
      - [x] P34-02-c3-c. `Vp9IntraLoopFilter`의 인트라 루프 필터를 적용했다. 단일 슈퍼블록 및 홀수 크기 격자를 가로지르는 libvpx 키 프레임 네 개의 26,436표본을 JRE 6u45에서 대조했다.
      - [x] P34-02-c3-d. 인터 복원과 참조 슬롯 갱신을 연결한다. 여러 참조가 있는 시퀀스의 순차 재생과 탐색에서 libvpx 표본을 비교한다.
        - [x] P34-02-c3-d1. `Vp9InterPredictor`에서 참조 배율·부분 화소 보간·화면 경계 반복·두 예측의 평균을 구현하고 JRE 6u45의 독립 계산 결과와 비교했다.
        - [x] P34-02-c3-d2. 타일의 참조 슬롯과 움직임 벡터로 보간을 실행하고 잔차와 합친다. libvpx 인터 프레임의 복원 표본 및 참조 갱신을 대조한다.
          - [x] P34-02-c3-d2-a. `Vp9Picture`와 `Vp9LoopFilter`에서 앞선 화면의 예측, 잔차와 인터 경계 필터를 적용했다. JRE 6u45에서 키 두 개를 포함한 순차 재생의 138,240표본이 libvpx와 일치했다.
          - [x] P34-02-c3-d2-b. 숨은 참조와 복합 예측이 있는 스트림의 42화면을 libvpx와 대조했다. 기존 참조 표시 후의 다음 화면 및 손상 인터 패킷을 건너뛴 새 키 구간의 두 화면을 JRE 6u45에서 검증했다.
- [x] P34-03. 선택 모듈을 기존 요청·미디어·Swing 렌더링 경로와 연결한다. 요소의 지원 판단, 재생·일시정지·탐색, 음성 트랙이 있는 경우의 동기화와 이동·폐기 시 자원 해제를 확인한다.
  - [x] P34-03-a. AV1 WebM 브라우저 연동. 선택 JAR를 사용해 JRE 6u45에서 음성·무음 영상의 표시, 재생·일시정지, 탐색, Opus PCM, 자원 해제와 스크립트 없는 직접 URL을 검증했다. 모듈 비활성화·미설치와 미지원 후보의 처리도 확인했다. [검증 근거](docs/progress/video.md).
  - [x] P34-03-b. VP9 WebM을 같은 공급자와 연결한다. VP9 형식 판단, 실제 영상 렌더링과 시각, 부적합 프로파일을 확인한다.
    - [x] P34-03-b1. 무손실 독립 키 프레임 VP9 WebM의 재생 경로를 연결했다. JRE 6u45에서 영상 픽셀, Swing 표시와 탐색, 미지원 손실 후보 다음의 AV1 선택 및 미지원 프로파일을 검증했다.
    - [x] P34-03-b2. 손실 독립 키 프레임 VP9 WebM의 루프 필터와 재생을 연결했다. JRE 6u45에서 82×70 페이지 렌더링과 탐색, 인터 프레임이 있는 후보 다음의 AV1 선택을 확인했다.
    - [x] P34-03-b3. `Vp9VideoFrames`와 `WebmVp9Video`에서 단일 타일 병렬 확률 문맥의 인터·슈퍼프레임·기존 참조 표시 및 키 구간 탐색을 연결했다. 숨은 화면 다섯 개를 포함한 WebM의 libvpx 표본과 Swing의 양방향 탐색을 JRE 6u45에서 검증했다.
    - [x] P34-03-b4. VP9·Opus WebM을 Swing에서 재생해 PCM 출력, 공유 시간축 종료와 페이지 이동·폐기 시 출력의 닫힘을 JRE 6u45에서 검증했다.
- [x] P34-04. JRE 6에서 모듈 유무와 활성화 여부에 따른 배포, 두 코덱의 디코딩·재생 및 지원 밖 입력의 미지원 표시를 검증한다. 실제로 검증한 형식과 제한을 기능 표와 사용자 문서에 반영한 뒤 P34를 완료 처리한다.
  - [x] P34-04-a. AV1 선택 JAR 배포를 JRE 6u45에서 검증했다. 기본 배포의 미지원 표시와 분리된 공급자를 확인했고 `mvn -B -o verify`의 5,096건이 통과했다.
  - [x] P34-04-b. AV1·VP9 선택 JAR 배포를 JRE 6u45에서 확인했다. `mvn -B -o verify` 5,114건과 데스크톱 기동이 통과했고 선택 공급자는 비디오 JAR에 있다. 타일 행 두 개의 집중 검증도 별도로 통과했다.

### P35. 기능 표의 잔여 HTML·DOM·CSS 동작

선행 작업: P22의 기존 배포 검증. 기능 표의 부분 구현 행에 명시된 동작을 기존 브라우저 경로에서 구현하고, 해당 행과 회귀 근거를 함께 갱신한다.

- [x] P35-01. LEG-14 이미지 제출 버튼의 리소스 읽기와 그리기. `ImageSelection`, `ImageReplacedResolver`, `ImageLoads`, 레이아웃·그리기 경로를 연결했다. JRE 6u45에서 자연 크기와 실제 픽셀, 속성 변경과 실패의 대체 표시, 로드·오류 순서 및 기존 제출 좌표를 확인했다.
- [x] P35-02. LEG-14 이미지 제출 버튼의 실제·고유 크기 IDL과 제출 좌표를 연결했다. JRE 6u45에서 CSS 크기, 숨긴 이미지의 고유 크기, 이미지 콘텐츠 원점, 실패·프로그램·키보드의 (0,0) 및 정상 클릭을 확인했다.
- [x] P35-03. LEG-15 HTTP `Refresh` 응답 헤더를 `NetworkPageLoader`, `ParsingPageLoader`, `HtmlPageDocument`의 예약 이동에 연결했다. 상대 주소는 최종 응답 URL을 기준으로 해석하며, 올바른 헤더가 있으면 마크업의 예약 이동보다 먼저 적용한다. JRE 6u45에서 이력 교체, 잘못된 주소와 헤더, 스크립트를 끈 문서, 프레임, 로드 대기와 취소를 검증했다.
- [x] P35-04. VID-02 영상 텍스트 트랙의 활성 가로 자막을 기존 영상 그리기에 연결했다. WebVTT 표시 범위를 기능 표에 기록하고 지원하는 배치·스타일과 재생·탐색을 JRE 6u45에서 검증했다.
  - [x] P35-04-a. 현재 자막의 불변 데이터를 화면에 전달한다. 외부 WebVTT와 작성자가 추가한 가로 자막, 표시·숨김 모드, 위치·줄·너비·정렬, 활성 자막 편집과 탐색을 `TextTracks` 및 영상 그림 명령에서 검증했다.
  - [x] P35-04-b. 스크립트를 끈 문서의 기본 자막을 같은 텍스트 트랙 수명 주기에 연결했다. JRE 6u45에서 기본 트랙 로드와 영상 표시, 페이지 이동 이후 요청·그림 정리를 확인했다.
- [x] P35-05. HTML-11 `details`와 `summary`의 기본 요약 상자와 사용자 활성화를 구현하고 검증했다.
  - [x] P35-05-a. `FocusManager`, `FormActivation`, `PageKeyboard`에서 첫 작성자 summary의 Tab·Enter·Space와 취소, 자식 링크·컨트롤의 자체 활성화, 이후 summary의 일반 표시를 JRE 6u45에서 검증했다.
  - [x] P35-05-b. `BoxBuilder`와 포인터 경로에서 작성자 summary가 없을 때 사용자 에이전트의 기본 요약 상자를 그린다. 스크립트가 꺼져 있어도 클릭과 키보드가 열림을 전환하고, 실제 콘텐츠와 DOM의 자식 목록이 서로 독립적인지 JRE 6u45에서 검증했다.
- [x] P35-06. HTML-11 `details`의 배타적 이름 그룹 및 `toggle` 이벤트 처리.
  - [x] P35-06-a. 같은 트리의 같은 비어 있지 않은 이름은 항목을 하나만 연다. 기존 항목 열기는 다른 항목을 닫고, 열린 항목 이동·삽입 또는 이름 변경은 이미 열린 항목을 유지한다. 파서, DOM 속성·삽입 및 스크립트 없는 포인터 입력을 검증했다.
  - [x] P35-06-b. `toggle`을 `ToggleEvent`로 전달한다. 태스크 전달 전 연속된 변경을 합치고 첫 상태와 마지막 상태를 보존하는지 검증했다.
- [x] P35-07. HTML-11 대화상자의 닫기 요청과 모달 입력 제한.
  - [x] P35-07-a. `HTMLDialogElement.requestClose`와 `closedBy`를 추가했다. 취소 가능한 `cancel`, 반환값, 기존 `close` 태스크, 모달·비모달 기본값을 검증했다.
  - [x] P35-07-b. Escape 및 바깥 포인터 조작의 닫기 요청을 열림 순서, `closedby` 정책과 이벤트 취소에 맞춰 처리한다.
    - [x] P35-07-b1. 문서의 열린 대화상자 순서와 Escape의 닫기 요청을 연결했다. 직접 입력, `cancel`과 키 취소, 비모달 정책 및 스크립트 없는 문서를 검증했다.
    - [x] P35-07-b2. 같은 바깥 영역의 포인터 누름·뗌이 `closedby=any` 대화상자에 닫기 요청을 만든다. 내부 입력, 끌기, 취소 및 모달 배경막을 검증했다.
  - [x] P35-07-c. 모달이 열린 문서의 바깥 요소를 입력·포커스 순서에서 제외하고 닫히면 적절한 포커스를 복원한다. 대화상자의 전환 이벤트를 검증했다.
    - [x] P35-07-c1. 모달 이외 영역의 포인터와 사용자 포커스를 제한했다. 일반 배경막과 pointer-events를 끈 배경막에서 외부 컨트롤이 활성화되지 않는지 확인했다.
    - [x] P35-07-c2. 대화상자를 열면 autofocus 또는 내부 요소에 포커스를 주고, 닫히면 기존 포커스를 복원한다. 둘 이상의 모달 및 빈 모달의 Tab 동작을 검증했다.
    - [x] P35-07-c3. show·showModal·close의 beforetoggle과 비동기 ToggleEvent를 구현하고 취소와 합치기를 검증했다.
- [x] P35-08. LEG-15 CSS 스타일시트 세트와 기본 스타일 프라그마를 CSSOM 및 HTML 문서 로드와 연결했다.
  - [x] P35-08-a. `DocumentStyleSheets`에서 제목 없는 지속 시트, 첫 기본 제목, 일치하는 대체 시트 및 별도 제목의 비활성화를 적용한다. CSSOM의 시트 목록과 수동 비활성 변경을 유지하고, 이름의 대소문자와 비동기 링크 로드를 JRE 6u45에서 검증했다.
  - [x] P35-08-b. `Document`와 탐색 경로에서 파서 및 DOM 삽입의 `http-equiv=default-style`과 최종 응답의 `Default-Style` 헤더를 처리한다. 비어 있는 메타, 메타 제거, 여러 헤더와 메타의 적용 순서, 스크립트가 없는 문서와 새로 고친 문서를 JRE 6u45에서 검증했다.
- [x] P35-09. AudioWorklet 실시간 수명 주기 회귀에서 고정된 시간 대신 첫 렌더링으로 재생 시작을 확인한다. 기존 페이지 교체·정리·스크립트 설정·폐기 조건을 JRE 6u45에서 반복 검증했다.
- [x] P35-10. HTML-11 `::details-content`의 내용 슬롯, 하위 의사 요소, 기본 선택자 상태와 배치를 구현하고 검증했다.
  - [x] P35-10-a. `PseudoClasses`, `UaStyleSheet`, `StyleResolver`, `ElementExtras`에서 선택자와 CSSOM, 열림에 따른 `content-visibility`, 요약을 제외한 자식의 상속을 처리한다. 일반 요소, SVG 및 DOM 선택자와 구분하고 JRE 6u45에서 계산 스타일을 검증했다.
  - [x] P35-10-b. `BoxBuilder`에서 요약과 내용 슬롯을 배치한다. 닫힌 상태의 내용 상자 경계와 숨은 자식, 열림·CSS 재정의, 플렉스·그리드, 인라인·표·contents 및 포인터 동작을 JRE 6u45에서 검증했다.
  - [x] P35-10-c. 내용 슬롯의 생성 자식 선택자와 콘텐츠 표시의 이산 전환을 기존 의사 요소·애니메이션 경로로 검증했다.
    - [x] P35-10-c1. `content-visibility` 이산 전환과 불투명도를 시험 시계로 진행하고, 열릴 때 내용이 나타나며 닫힐 때 완료까지 남아 있는지 배치 결과로 확인했다.
    - [x] P35-10-c2. `::details-content::before`와 `::details-content::after`를 파싱하고 내용 슬롯에서 생성한다. 별개의 호스트 의사 요소, 결과 상속, 우선순위, CSSOM 및 닫힌 슬롯의 숨김을 검증했다.
  - [x] P35-10-d. CSS Pseudo-Elements 4의 요소 기반 선택자 중 내용 슬롯의 `::first-line`, `::first-letter`, `::marker`와 기본 정적·동적 의사 클래스를 규격과 대조하고 선택·배치·CSSOM을 검증했다.
    - [x] P35-10-d1. 내용 슬롯의 첫 줄·첫 글자 및 목록 표식을 기존 배치 경로에 연결했다. 호스트·요약과의 구분, CSSOM 계산값 및 실제 텍스트 조각을 검증했다.
    - [x] P35-10-d2. 내용 슬롯에서 실제 가능한 정적 조건과 구조 의사 클래스의 불일치, 포인터·내부 포커스 상태를 검증했다.
      - [x] P35-10-d2a. 슬롯을 대상으로 하는 언어·방향·정의 상태와 단순 논리 선택자를 구분한다. 구조 의사 클래스의 불일치, 연쇄 생성 자식, 구체성과 직렬화를 검증했다.
      - [x] P35-10-d2b. 슬롯과 요약에 대한 포인터·포커스 상태를 구분하고, 열린 슬롯과 닫힌 슬롯에서 동적 스타일의 갱신을 검증했다.
  - [x] P35-10-e. 내용 슬롯을 표로 표시했을 때 `::before`·`::after`와 일반 자식을 표의 익명 행·셀에 원문 순서대로 배치한다. 열린 표의 생성 콘텐츠와 닫힌 표의 숨김을 검증했다.
- [x] P35-11. API-33의 최초 확정 제목을 파서가 소유한 실제 문서에서 가져온다. 파서 스크립트가 생성·변경·삭제한 제목이 추가 이벤트 없이 처음 확정될 때 보이는지 검증했다.
- [x] P35-12. HTML-11의 옛 작성자 컨텍스트 메뉴를 HTML 5.1과 이전 초안의 팝업 범위에 맞춰 구현하고 검증했다.
  - [x] P35-12-a. `contextmenu`의 같은 트리 ID 탐색과 조상 상속, 명령·라디오·체크박스·구분선·하위 메뉴의 불변 표시 스냅샷을 구현했다. 중복 ID, 잘못된 참조, 숨김·비활성, 중첩 그룹과 구분선 정규화를 검증했다.
  - [x] P35-12-b. HTML 파싱, IDL 반영과 숨겨진 작성자 메뉴 마크업을 연결했다. 기준 HTML5 2014와 HTML 5.1의 파싱 차이를 기록하고 `menuitem` 회귀 자료를 다시 확인했다.
  - [x] P35-12-c. 포인터·키보드의 `contextmenu`와 취소 가능한 `show`, Swing 팝업 및 명령 실행을 연결했다. 닫힌 페이지나 오래된 명령, 체크·라디오 변경 및 취소를 검증했다.
    - [x] P35-12-c1. 실제 선택 시 유효한 명령의 click과 relatedTarget을 전달하고, 취소 여부·체크박스·라디오 그룹을 검증했다.
    - [x] P35-12-c2. 사용자 `contextmenu` 이후 작성자 `show`와 Swing의 고정된 팝업을 연결했다. 포인터 위치, 취소, 페이지 교체와 화면 밖 호스트의 동작을 검증했다.
    - [x] P35-12-c3. 메뉴 키와 Shift+F10으로 포커스된 요소의 메뉴를 요청한다. 키 이벤트 취소와 위치 설정을 검증했다.
  - [x] P35-12-d. 데스크톱의 기본 명령과 작성자 메뉴를 한 번의 요청에 조정하고, 아이콘과 옛 `command`의 팝업 호환 동작을 검증했다.
    - [x] P35-12-d1. 작성자 메뉴와 데스크톱 기본 명령을 팝업 하나에 결합했다. 포인터와 키보드로 링크를 식별하고 작성자 취소 시에도 호스트 기본 명령을 확인했다.
    - [x] P35-12-d2. 메뉴 아이콘 주소에 페이지의 이미지 리소스 정책과 비동기 디코딩을 적용했다. 불러올 수 없는 이미지, 픽셀 크기와 선택 동작을 검증했다.
    - [x] P35-12-d3. HTML5 이전 초안의 빈 `command` 요소와 명령 상태를 옛 팝업에 연결하고 `menuitem`과 함께 파싱·활성화를 검증했다. 기준 자료의 차이를 기능 표에 기록했다.
- [x] P35-13. HTML-13의 `accesskey`를 HTML 요소와 이전 초안의 독립 `command` 요소의 접근 키에 연결했다. 지원 키 범위를 기록했다.
  - [x] P35-13-a. 문서 트리의 ASCII 문자·숫자 토큰을 중복 없이 할당한다. 연결·비활성·inert 여부와 할당 유지, `accessKeyLabel`을 검증했다.
  - [x] P35-13-b. 포커스된 프레임에 단축키를 전달한다. 취소된 키와 반복, 평소 입력과 충돌, 요소 포커스·활성화, 스크립트가 없는 문서를 검증했다.
- [x] P35-14. HTML5 이전 초안의 작성자 메뉴·도구 모음에서 링크·폼·하위 메뉴 명령의 구성과 도구 모음 표시를 보강하고 검증했다.
  - [x] P35-14-a. 링크·단추·목록, `li`·`label` 래퍼, `select`·`optgroup`을 2011년 메뉴의 명령과 하위 항목으로 변환한다. 항목 순서, 상태와 선택 시 기존 요소의 기본 동작을 확인했다.
    - [x] P35-14-a1. 링크와 단추를 옛 메뉴에서 직접 또는 `li`·`label` 안의 명령으로 노출한다. 이름·설명·아이콘·비활성과 실제 링크 이동·단추 활성화를 검증했다.
    - [x] P35-14-a2. 입력과 선택 목록의 명령을 추가했다. 선택 구분선, 그룹, 체크·라디오 선택 및 입력·변경 이벤트를 검증했다.
  - [x] P35-14-b. `menu type=toolbar`의 명령 상자와 하위 메뉴를 키·포인터 입력과 연결했다. 문서 변경 뒤 갱신, 비활성 명령 및 일반 메뉴 표시를 검증했다.
    - [x] P35-14-b1. 작성자 도구 모음과 직접·래퍼 안 명령을 화면에 표시하고 키보드 포커스·활성화와 마우스 클릭을 검증했다.
    - [x] P35-14-b2. 레이블 있는 하위 메뉴를 도구 모음에서 열고 실제 명령을 선택한다. 위치와 비활성, 이전 팝업 무효화를 검증했다.
    - [x] P35-14-b3. 명칭 없는 하위 메뉴 및 선택 목록을 도구 모음의 구분선·토글 항목으로 합쳤다. DOM 변경, 스타일과 상태를 검증했다.
- [x] P35-15. HTML5 이전 초안의 문서 명령 컬렉션과 명령 인터페이스를 보강하고 검증했다.
  - [x] P35-15-a. `document.commands`를 문서 순서의 살아 있는 컬렉션으로 구현했다. 요소 ID와 명령 조건 변화, 이동과 제거를 검증했다.
  - [x] P35-15-b. `HTMLElement`의 이전 명령 속성과 요소별 반영을 연결했다. 타입, 이름, 아이콘 주소 및 활성 상태를 검증했다.
  - [x] P35-15-c. 옛 독립 명령의 프로그램 클릭과 `label`·`legend` 접근 키 대상 동작을 검증했다.
- [x] P35-16. HTML-03의 아이콘과 링크 선행 리소스를 기존 문서·요청 수명에 연결했다.
  - [x] P35-16-a. `link rel=icon`의 주소·타입·크기·미디어 후보를 선택하고 이미지 캐시로 읽는다. 실패 후보, 동적 변경, 이동과 스크립트 없는 문서를 검증한다.
  - [x] P35-16-b. 선택된 문서 아이콘을 Java 호스트와 데스크톱 탭에 전달한다. 탭 전환·페이지 교체·정리 시 아이콘 표시를 검증한다.
  - [x] P35-16-c. `preload`와 `prefetch`를 리소스 분류, 요청 정책과 캐시 공유에 연결했다. 지원 타입, 실제 요청 횟수, 실패, 정리를 검증했다.
    - [x] P35-16-c1. HTTP(S) `prefetch`를 문서의 백그라운드 요청과 HTTP 캐시에 연결한다. HTML5의 링크·앵커·영역, 중복 선언, 이후 이동의 요청 수, 실패 통지, 정리와 CORS를 검증한다.
    - [x] P35-16-c2. `preload`의 공통 판정과 이미지·스타일·글꼴을 파서 및 문서 변경에 연결한다. 실제 소비 때 앞 요청을 재사용하고 미디어·MIME·자격 증명·실패·페이지 load 지연 여부를 검증한다.
      - [x] P35-16-c2a. 문서 수명의 선행 응답 캐시와 이미지 소비를 연결한다. 이미지 후보·미디어·타입·CORS를 구분하고 지연 응답과 no-store 응답의 실제 요청 수를 검증한다.
      - [x] P35-16-c2b. 스타일시트와 글꼴의 선행 응답을 실제 로딩과 연결한다. 표시 적용 전후, 실패, 폰트 자격 증명 및 파서 대기를 검증한다.
    - [x] P35-16-c3. 선행 스크립트·Fetch·텍스트 트랙의 소비와 나머지 링크 상태·응답 헤더 처리를 보강했다. 목적·요청 모드·키 일치, 선행 요청의 실행 여부, 정리 전후 요청 수를 검증했다.
      - [x] P35-16-c3a. 고전·모듈 스크립트가 일치하는 선행 요청을 소비한다. 스크립트 MIME과 CORS 모드, 파서 대기, 선행 요청 자체의 미실행 및 실제 실행 횟수를 검증한다.
      - [x] P35-16-c3b. Fetch 및 텍스트 트랙의 실제 목적·모드로 선행 캐시의 소비를 연결한다. 요청 본문·자격 증명·스크립트 없는 트랙의 경로와 상태를 검증한다.
      - [x] P35-16-c3c. 최종 HTTP Link 응답 헤더의 선행 링크와 HTMLLinkElement에 노출할 속성을 연결한다. 여러 링크, 인용된 파라미터, MIME·스크립트 없는 경우를 검증한다.
        - [x] P35-16-c3c1. 최종 HTTP Link 필드의 preload를 파싱해 문서의 목적별 캐시에 넣는다. 여러 필드와 인용 매개변수, 대상 경로·미디어·참조 정책 및 실제 소비를 검증한다.
        - [x] P35-16-c3c2. HTMLLinkElement의 관계 지원 조회와 선행 요청 관련 반영 속성을 연결한다. 속성으로 만든 동적 선행 링크와 DOMTokenList 오류·지원 상태를 검증한다.
      - [x] P35-16-c3d. 무결성 및 선행 캐시의 키 일치 보강을 완료했다. 성공·거부·다른 무결성의 검사와 정리 후 소비를 검증했다.
        - [x] P35-16-c3d1. 선행 링크와 Fetch의 SRI 및 메타데이터 비교를 연결한다. 일치한 응답·실패 유지·불일치 재요청과 정리 수명을 검증한다.
        - [x] P35-16-c3d2. 고전 스크립트와 모듈 진입점의 SRI를 연결하고 선행 응답의 검증된 코드 실행 및 손상 응답의 거부를 검증한다.
        - [x] P35-16-c3d3. 스타일시트의 SRI를 연결하고 CORS, 바뀐 링크 속성, 검증 실패 후 표시를 확인했다.
      - [x] P35-16-c3e. HTTP 103 Early Hints의 선행 링크와 최종 응답 사이의 수명·주소·취소를 연결했다. 여러 정보 응답, 리디렉션과 최종 문서 소비를 검증했다.
        - [x] P35-16-c3e1. `HttpFetcher`의 직접 HTTP(S) 전송에서 1xx와 최종 머리를 분리했다. 로컬 서버가 최종 응답을 보류한 상태에서 103과 중복 Link 필드를 관찰하고 100과 중간 쿠키 무시, 이후 최종 본문과 취소를 검증했다.
        - [x] P35-16-c3e2. 탐색 중 받은 103의 선행 응답을 최종 문서에 인계했다. 첫 103, 동일 및 교차 오리진 리디렉션, 실패·다운로드·새 탐색에서의 폐기, 문서 소비의 실제 요청 수를 검증했다.
          - [x] P35-16-c3e2a. 최상위 탐색의 103 리소스를 최종 머리 전에 요청하고 일치하는 실제 소비 요청에 인계했다. 일반 이동과 오리진을 바꾸는 리디렉션, 취소·실패·다운로드를 루프백 시험으로 확인했다.
          - [x] P35-16-c3e2b. 캐시 재검증 및 프레임 탐색도 같은 정보 응답 수명을 사용한다. 304의 저장 원문과 프레임 교체의 리소스 전달·취소를 검증했다.
        - [x] P35-16-c3e3. 103과 최종 문서의 콘텐츠 보안 정책에서 선행 대상의 가져오기 규칙을 적용했다. 일치·차단 정책과 리디렉션·최종 소비를 검증했다.
          - [x] P35-16-c3e3a. CSP의 목적별 소스 목록을 해석하고 103 선행 리소스의 최초 주소와 리디렉션에 적용했다. 복수 정책, 기본 지시어, 자체·호스트·스킴·경로 조건을 루프백 및 단위 시험으로 검증했다.
          - [x] P35-16-c3e3b. 최종 응답의 정책을 선행 캐시 소비와 일반 요청에 적용했다. 미리 받은 응답은 소비자가 현재 정책에서 허용할 때만 쓰고 다른 정상 응답은 재가져오지 않는지 확인했다.
            - [x] P35-16-c3e3b1. 최종 HTTP CSP를 문서에 유지하고 스타일·이미지·글꼴·Fetch·트랙 같은 일반 리소스 및 선행 응답에 연결했다. 같은 정책과 바뀐 정책에서 실제 요청 횟수와 표시·결과를 검증했다.
            - [x] P35-16-c3e3b2. 고전·모듈 스크립트 소비의 nonce·무결성·파서 삽입 정보를 연결하고 선행 링크 이벤트에도 최종 정책 판단을 적용했다. 실행·차단·이벤트·정리 상태를 검증했다.
- [x] P35-17. Web Audio의 `AudioContext.close()` 완료와 출력·렌더링 스레드 해제 시점을 연결했다. 출력 장치를 보류한 자동 시험으로 종료 완료 전 Promise 보류, 문서 작업 큐의 응답성, 종료 상태 이벤트 및 해제 이후 완료를 검증했다.
- [x] P35-18. HTML5 2014 §11.3.2·§10.5.10의 `marquee` 인터페이스와 애니메이션을 구현했다.
  - [x] P35-18-a. `HTMLMarqueeElement`의 속성·숫자 기본값, `start`·`stop` 상태, 레거시 이벤트 핸들러를 연결했다. 음수와 범위 초과, 동작 재호출, 분리·복제·HTML 네임스페이스 조건을 DOM 시험으로 검증했다.
  - [x] P35-18-b. 콘텐츠 이동의 영역·방향·한 프레임 거리·반복 횟수를 레이아웃 및 표시 타이머와 연결했다. `scroll`, `slide`, `alternate`, 가로·세로, 저속 보정 및 일시정지를 고정 시각과 실제 Swing 화소로 검증했다.
    - [x] P35-18-b1. `MarqueeMotion`의 세 이동 모드·네 방향·속도·반복과 일시정지 모델을 고정 시각으로 검증했다. 입력은 콘텐츠 외곽과 표시 범위, 시작 상태와 프레임 시각이다. 출력은 이동량과 재시작·반전·완료 결과다.
    - [x] P35-18-b2. 레이아웃으로 자연 콘텐츠 경계를 측정하고 장식과 클리핑 경계를 고정한 채 자손만 옮긴다. 중첩된 두 축의 화소와 클리핑, 포인터 판정, 스크롤 영역 크기 보존을 JRE 6u45에서 검증했다.
    - [x] P35-18-b3. 활성 문서와 프레임의 표시 타이머에 연결했다. 고정 시각의 속성 변경·숨김·재개, 스크립트 없는 실제 Swing 표시, 단추로 재생 재개 및 완료 뒤 타이머 해제를 검증했다.
  - [x] P35-18-c. 생성·재시작·반전·완료를 신뢰된 이벤트 작업으로 전달한다. 파서·분리·복제 요소와 하위 프레임, 이벤트 사이의 마이크로태스크, 그리기 순서, 실제 이동 링크의 입력, 문서 교체의 타이머 해제를 검증했다.
- [x] P35-19. 선택형 WebM 영상의 AV1 Main 10비트 SDR 경로를 확장했다. 10비트 단일 계층의 키·인터 프레임, 비트 깊이 선언, MIME 코덱 표기를 처리한다. 참조 출력과 순방향·역방향 탐색, 실제 Swing 재생, JRE 6u45의 선택 JAR 배포를 검증했다.
  - [x] P35-19-a. `WebmAv1Video`·`Av1VideoFrames`·`Av1Decoder`가 WebM Main 10비트의 설정 레코드와 실제 시퀀스 선언을 대조한다. 두 SDR 색 범위의 키·인터 및 탐색 결과를 libdav1d 자료와 비교했고, 선언 불일치·다른 프로파일·HDR을 자동 거부하는지 확인했다.
  - [x] P35-19-b. `WebmVideoProvider`가 10비트 SDR 코덱 표기를 알려 준다. HDR 후보를 지나 10비트 SDR 소스를 선택하고, 재생에서 일시정지·탐색한 뒤의 실제 Swing 화소와 선택 JAR를 JRE 6u45로 검증했다.
- [x] P35-20. VP9 Profile 2의 10·12비트 4:2:0 SDR WebM을 선택 비디오 모듈에 추가했다. JRE 6u45에서 libvpx로 참조한 키·인터·숨은 화면, 두 방향 탐색, Profile 0 회귀 및 실제 Swing 표시를 검증했다.
  - [x] P35-20-a. `Vp9FrameHeader`에서 Profile 2의 비트 깊이·색 범위와 참조 수명을 읽고 검증했다. 키·인트라 전용·인터·기존 참조 표시, 잘린 헤더 및 깊이가 다른 참조를 JRE 6u45로 시험했다.
  - [x] P35-20-b. `Vp9Picture`, `Vp9IntraPredictor`, 양자화 표와 역변환에서 10·12비트 표본을 보존한다. 무손실 키 및 경계 필터를 끈 손실 키 화면의 평면을 libvpx와 비교했다.
    - [x] P35-20-b1. `vp9probgen`과 `Vp9Quantizers`에서 규격의 8·10·12비트 DC·AC 표를 생성하고 읽는다. 여섯 표의 길이·경계·중간 값과 기존 8비트 바이트를 JDK/JRE 6u45에서 확인했다.
    - [x] P35-20-b2. `Vp9Picture`, `Vp9IntraPredictor`, `Vp9InverseTransform`에서 넓은 정밀도를 유지한다. 홀수 크기의 무손실 키와 경계 필터를 끈 손실 키의 모든 평면, 최대 표본 값과 범위 제한을 검증했다.
      - [x] P35-20-b2a. 공용 표본 평면을 16비트 저장 공간으로 확장했다. 기존 Profile 0의 인트라·인터·필터·Swing 결과를 YUV 기준 자료와 자동 회귀로 확인했다.
      - [x] P35-20-b2b. 높은 비트 깊이의 예측 경계, 계수 토큰 및 무손실·손실 역변환을 복원한다. 필터를 끈 10·12비트 키 화면과 최대 표본 값·부분 블록을 확인했다.
  - [x] P35-20-c. `Vp9InterPredictor`, 참조 화면과 `Vp9LoopFilter`를 높은 비트 깊이에 연결했다. 분수 벡터, 필터, 숨은 참조 및 슈퍼프레임을 두 깊이의 기준 자료와 비교했다.
    - [x] P35-20-c1. 비트 깊이에 따라 `Vp9LoopFilter`의 임계값, 평탄 경계, 부호 있는 값과 결과 범위를 보정했다. 두 깊이에서 필터가 켜진 키 화면과 부분 슈퍼블록을 libvpx 기준과 비교했다.
    - [x] P35-20-c2. 모션 보간과 앞뒤 참조의 범위를 깊이에 연결했다. 키·인터가 섞인 스트림, 분수 벡터, 숨은 참조, 슈퍼프레임의 실제 평면을 libvpx와 비교했다.
  - [x] P35-20-d. `WebmVideoProvider`의 코덱 표기, `WebmVp9Video`의 두 방향 탐색, Swing 기준 화소와 선택 JAR 배포를 검증하고 문서를 갱신했다.
- [x] P35-21. HTML5 2014 §4.7.4 `object` 요소에서 지원 비트맵 및 HTML·XHTML 문서를 표시한다. 이미지·문서의 주소와 MIME, 실패·대체 콘텐츠, 링크와 스크립트 DOM 인터페이스를 각각 검증했다. SVG 문서는 P35-23에서 연결했고 일반 XML의 표시 정책은 기능 표에 남겼다.
  - [x] P35-21-a. `object[data]`의 이미지 리소스 요청과 치수·표시를 기존 이미지 로딩 및 레이아웃에 연결한다. 확인할 입력은 MIME을 명시한 이미지, 네트워크에서 유형을 얻는 이미지, 대체 콘텐츠, 실패와 속성 변경이다. 이미지와 대체 콘텐츠의 화소 및 리소스 수명을 JRE 6u45로 검증한다.
    - [x] P35-21-a1. 목적별 `object-src` 정책, MIME 및 `typemustmatch`에 따라 이미지 응답을 가져온다. 실제 요청·리디렉션·실패·캐시를 `PageResources` 시험에서 비교한다.
    - [x] P35-21-a2. 이미지 상태에 따라 치환 상자와 원문 대체 콘텐츠를 선택한다. 고유 크기와 작성자 CSS, 문서·속성 변경, 스크립트 없는 Swing의 실제 화소와 리소스 수명을 검증한다.
  - [x] P35-21-b. HTML 응답의 `object`에서 중첩 문서의 탐색과 원래 대체 콘텐츠 전환을 구현했다. 주소 해석, 하위 페이지 UI, 문맥 이름을 통한 같은 오리진 접근 및 정리를 검증했다.
    - [x] P35-21-b1. `PageResources`가 동일한 object 응답에서 HTML·XHTML 원문을 선택한다. 응답 유형·문자셋·최종 주소·정책·실패를 루프백 시험으로 검증했다.
    - [x] P35-21-b2. `FrameSet`·`FrameContext`와 배치 및 입력이 선택된 원문을 하위 문서로 사용한다. Swing 표시, 링크, 같은 오리진의 이름 있는 문맥, 속성 변경과 제거를 검증했다.
  - [x] P35-21-c. `HTMLObjectElement`의 연결 문서·창, 로드·오류 이벤트와 `usemap`을 실제 표시 및 입력 경로로 검증했다.
    - [x] P35-21-c1. `FrameApi`와 object 완료 통지를 연결했다. 동일·교차 오리진의 문서·창 조회, 부모 load 전 성공·오류 이벤트, 속성 변경에 따른 문맥 폐기 및 중복 통지 방지를 검증했다.
    - [x] P35-21-c2. `ImageMaps`가 object 비트맵에만 `usemap`을 적용한다. 화면에서 영역 클릭과 탐색, 패딩, 대체 콘텐츠 및 하위 문서 클릭을 검증했다.
- [x] P35-22. 응답의 CSP `frame-ancestors`와 `X-Frame-Options`를 프레임과 object의 문서 설치 전에 검사하고 검증했다(WEB-12, `docs/progress/frames.md`).
  - [x] P35-22-a. `ContentSecurityPolicy`와 `FrameEmbeddingPolicy`가 모든 조상 오리진을 검사한다. 정책 우선순위, 누락·복수 헤더, 잘못된 값 및 불투명 오리진을 JRE 6u45 단위 시험으로 확인했다.
  - [x] P35-22-b. `NetworkPageLoader`의 프레임 응답에 정책을 적용한다. 루프백으로 같은·다른 오리진, 다단 중첩, 리디렉션, 캐시, 거부한 원문의 미실행 및 최상위 탐색을 확인했다.
  - [x] P35-22-c. `PageResources`와 `FrameSet`의 object 문서 소비에 같은 정책을 적용했다. 비트맵, 허용 문서, 거부 시 대체 콘텐츠와 오류 이벤트를 검증했다.
- [x] P35-23. `object`에 SVG XML 중첩 문서와 SVG 표시를 연결했다(HTML-08). SVG의 MIME과 XML 네임스페이스, 응답 정책, 동일 오리진 DOM과 실제 Swing 표시를 검증했다.
  - [x] P35-23-a. SVG 응답을 XML로 디코딩하여 중첩 문서의 원문으로 전달한다. `image/svg+xml`의 문자 인코딩, 접두사 있는 XML 루트, 손상 자료 및 잘못된 루트의 오류 문서를 확인했다.
  - [x] P35-23-b. 기존 SVG 그리기와 중첩 문맥을 연결했다. 같은·다른 오리진의 DOM, 표시 크기·픽셀, DOM 변경과 응답 정책을 확인했다.
- [x] P35-24. 문서의 CSP를 인라인 스크립트, 이벤트 핸들러, 스타일시트와 style 속성에 적용하고 검증했다(HTML-03, HTML-14, WEB-12).
  - [x] P35-24-a. `ContentSecurityPolicy`가 요소와 속성의 유효 지시어 및 인라인 허용 조건을 평가한다. nonce·해시·`unsafe-inline`·`unsafe-hashes`·`strict-dynamic` 및 복수 정책을 JRE 6u45에서 검증했다.
  - [x] P35-24-b. HTML·XHTML·SVG의 인라인 스크립트와 이벤트 속성의 실행 전 판정을 연결했다. 파서·동적 삽입·콘텐츠 속성 변경과 외부 스크립트 회귀를 검증했다.
    - [x] P35-24-b1. `PageScripts`가 파서·동적 삽입의 인라인 고전·모듈 스크립트 원문을 검사한다. HTML·XHTML·SVG의 허용·차단, 중복 속성의 nonce 적격성 및 외부 스크립트 회귀를 확인했다.
    - [x] P35-24-b2. 이벤트 콘텐츠 속성의 컴파일 전에 원문과 해당 지시어를 확인한다. 처음 읽은 속성, 변경·제거, 해시 매칭 및 JavaScript로 등록한 이벤트 리스너를 확인했다.
  - [x] P35-24-c. style 요소와 속성의 적용 전 판정을 연결했다. 파서·동적 선언, nonce·해시, 적용한 스타일과 기존 CSSOM 사용 경로를 검증했다.
    - [x] P35-24-c1. HTML·XHTML style 요소를 문서의 시트 목록에 넣기 전에 검사한다. nonce·해시, 동적 변경, 차단된 @import 및 스크립트 없는 Swing 표시를 확인했다.
    - [x] P35-24-c2. style 콘텐츠 속성의 원문 판정과 CSSOM 선언 편집을 연결했다. 해시, Attr 경로의 변경, 계산 스타일과 CSSOM 편집을 확인했다.
    - [x] P35-24-c3. SVG를 그리기 위한 직렬화에서도 style 요소와 속성의 실제 적용 여부를 지킨다. 독립 SVG 문서와 인라인 SVG에서 차단·허용 표시를 확인했다.
- [x] P35-25. CSP의 로컬 문서 상속과 문자열 실행·CSSOM 제한 및 강제·보고 전용 위반의 DOM 이벤트와 네트워크 보고를 구현하고 검증했다(HTML-03, WEB-12).
  - [x] P35-25-a. 프레임과 팝업의 about:blank 및 srcdoc에 정책을 상속하고 blob: 문서의 정책 출처를 검증했다. 같은 오리진 정책과 샌드박스, 문서 재작성 및 실제 표시를 확인했다.
    - [x] P35-25-a1. 프레임과 object의 로컬 about:blank 및 iframe srcdoc에 활성 컨테이너 또는 시작 문서의 정책을 전달한다. 인라인 스크립트·스타일과 document.write에서 상속을 검증했다.
    - [x] P35-25-a2. 스크립트가 연 팝업의 최초 about:blank 문서에 생성 문서의 정책을 전달한다. 클릭으로 연 팝업의 초기 문서와 HTTP 교체, opener 제어의 회귀를 확인했다.
    - [x] P35-25-a3. blob: 문서 탐색에서 시작 문서 정책을 복사한다. URL 생성자의 오리진과 탐색 시작자의 정책, URL 해제 및 프레임·object를 검증했다.
  - [x] P35-25-b. 정책이 적용되는 JavaScript 문자열 실행과 CSSOM 문자열 파싱을 문서·엔진 경계에 연결했다. 일반 코드 및 개별 CSS 프로퍼티 편집과 허용·차단 정책의 결과를 검증했다.
    - [x] P35-25-b1. 페이지 realm의 직접·간접 eval, Function 계열 생성자와 문자열 타이머에 강제 CSP를 적용하고 일반 파싱 코드, 함수 타이머 및 독립 엔진의 회귀를 확인했다.
    - [x] P35-25-b2. style-src의 CSSOM 문자열 파싱 정책과 실행 경로를 연결했다. CSS 규칙·선언·선택자 갱신 및 개별 프로퍼티 편집을 검증했다.
  - [x] P35-25-c. 강제·보고 전용 정책의 위반을 DOM 이벤트와 보고 경로에 연결했다. 정책별 차단 여부와 교차 오리진 관련 데이터 공개 범위를 검증했다.
    - [x] P35-25-c1. CSP3의 `SecurityPolicyViolationEvent`를 DOM 웹 인터페이스에 등록했다. 생성자 옵션과 기본값, 읽기 전용 필드, 이벤트 상속과 합성 이벤트를 검증했다.
    - [x] P35-25-c2. 최종 문서 응답의 강제·보고 전용 정책을 보관하고 인라인과 JavaScript/CSSOM 문자열 위반을 생성한다. 신뢰 이벤트의 전달 순서와 대상, 정책별 처분, `report-sample`을 검증했다.
      - [x] P35-25-c2-a. 응답에서 강제·보고 전용 정책의 원문과 처분을 보관한다. 각 위반을 독립적으로 판정하며 보고 전용 정책이 강제 정책에 영향을 주지 않는 것을 검증했다.
      - [x] P35-25-c2-b. 인라인 스크립트, 이벤트 속성 및 JavaScript 문자열 위반을 문서 작업 큐에 연결하고 대상의 연결 여부, 전달 순서, 샘플 선택 및 로컬 문서 상속을 검증했다.
      - [x] P35-25-c2-c. 스타일 요소·속성과 CSSOM 문자열 위반을 같은 큐에 연결했다. 반복 CSS 검사와 SVG 렌더링에서의 중복 방지를 검증했다.
    - [x] P35-25-c3. 하위 리소스·프레임 탐색의 사전 및 최종 응답 위반을 판정했다. 요청 위반의 DOM 이벤트, 리디렉션·캐시, 정제한 주소 및 이전 문서 종료를 검증했다.
      - [x] P35-25-c3-a. `ResourceFetcher`, `HttpFetcher`, `HttpCache`에서 요청별 CSP 위반을 전달한다. 최초 주소, 리디렉션과 캐시 사용, 새 요청과 재검사의 중복 방지 및 보고 전용 정책의 관찰을 검증했다.
      - [x] P35-25-c3-b. 페이지 하위 리소스와 `frame-src` 판정의 위반을 문서 큐에 연결했다. 같은 오리진과 교차 오리진 URL의 공개 범위, 대상 요소, 오래된 문서 콜백 취소를 Java 6에서 확인했다.
      - [x] P35-25-c3-c. 최종 응답의 `frame-ancestors` 위반을 응답 보고 리스너에 제공한다. 보고 전용 응답을 허용하고 이전·상위 문서에 응답 정책을 전달하지 않는 것을 검증했다.
    - [x] P35-25-c4. CSP `report-uri`와 Reporting API의 `report-to` 전송을 연결했다. 로컬 HTTP 시험 서버에서 전송 내용과 네트워크 정책, 종료와 중복 방지를 검증했다.
      - [x] P35-25-c4-a. 원본 정책의 `report-uri`와 `report-to`, 최종 응답의 `Reporting-Endpoints`를 해석한다. 지시어 우선순위, 구조화 사전·상대 주소 및 목적지 신뢰 조건을 검증했다.
      - [x] P35-25-c4-b. 보고용 JSON과 비동기 네트워크 전송을 작성했다. 로컬 시험 서버에서 요청 본문과 전송 방식, 리디렉션·자격 증명·CORS·종료 처리를 검증했다.
      - [x] P35-25-c4-c. 문서 및 프레임·object 응답의 위반을 전송 경로에 연결했다. 중복, 페이지 이동·정리와 상위 문서 정보 분리를 Java 6에서 확인했다.
        - [x] P35-25-c4-c1. 문서의 인라인·문자열·하위 리소스 위반을 전송하고 스크립트 비활성 문서의 스타일·리소스도 연결했다. 페이지 이동과 clean·dispose의 전송 수명 처리를 검증했다.
        - [x] P35-25-c4-c2. 중첩 프레임 및 object의 최종 응답이 만든 `frame-ancestors` 위반을 응답 소유 보고 목적지에 전송한다. 상위 문서 정보 분리와 중복 방지를 검증했다.
- [x] P35-26. `<meta http-equiv=content-security-policy>`를 문서 정책 컨테이너에 연결했다(HTML-03, WHATWG HTML pragma 및 CSP Level 3 §3.3). 파싱 순서와 프로그램 삽입, 기존 응답 정책 및 로컬 탐색 상속을 검증했다.
  - [x] P35-26-a. `ContentSecurityPolicy`에서 meta 정책을 해석하고 문서의 기존 정책에 추가한다. 독립 강제 정책, 금지 meta 지시어, 원본 정책의 불변성 및 문서 오리진을 JRE 6u45로 검증했다.
  - [x] P35-26-b. HTML head에 삽입할 때 meta 정책을 문서에 전달한다. 파싱 중·동적 삽입, 삽입 후 변경, head 밖과 template에서의 무시, 스크립트 비활성 문서 및 XHTML을 확인했다.
  - [x] P35-26-c. 인라인·문자열 및 하위 리소스가 현재 문서 정책을 읽고 로컬 탐색이 이를 상속한다. 적용 전·후 리소스, 로컬 프레임과 히스토리, 스타일과 조기 요청의 회귀를 확인했다.
    - [x] P35-26-c1. 인라인 스크립트·이벤트 속성과 JavaScript/CSSOM 문자열 판단에서 현재 정책을 읽는다. 파서와 동적 삽입 전후, 정책 위반 이벤트 및 스크립트 회귀를 검증했다.
    - [x] P35-26-c2. 하위 리소스와 조기 요청이 시작 시점의 정책을 확보한다. meta 앞·뒤의 스크립트·스타일·링크·이미지 및 캐시에서 재사용할 때의 정책을 검증했다.
      - [x] P35-26-c2-a. 문서 Fetch/XHR과 트랙 요청의 시작 정책을 캡처한다. 전후 요청, 소스별 위반 및 사전 요청·캐시 동작을 Java 6에서 검증했다.
      - [x] P35-26-c2-b. 외부 스크립트와 모듈 요청의 정책을 제출 시점에 보관한다. 파서·동적·비동기 스크립트와 선행 응답 소비의 차단·허용을 검증했다.
      - [x] P35-26-c2-c. 스타일·이미지·폰트 및 선행 링크의 제출 정책을 사용한다. 순서대로 로드한 CSS·이미지, 동적 변경 및 보관 응답·HTTP 103의 회귀를 검증했다.
        - [x] P35-26-c2-c1. 시트 파일과 `@import`, 이미지·글꼴 등 목적별 선행 링크가 제출 당시 정책을 사용한다. 먼저 연결한 링크·시트 재사용과 현재 정책으로 시작한 링크 요청을 구분해 검증했다.
        - [x] P35-26-c2-c2. 이미지와 object의 요청 정책을 요소의 리소스 선택에 연결하고 렌더링·상태 API에서 유지한다. 후속 같은 URL 소비, 주소 변경, 이미지 보고와 캔버스의 픽셀 읽기를 검증했다.
        - [x] P35-26-c2-c3. CSS 원문과 기타 표시 리소스의 이전 적용 상태를 보존하고 새 작업을 활성 정책으로 검사한다. CSSOM, 글꼴·미디어 및 조기 요청을 검증했다.
          - [x] P35-26-c2-c3-a. CSS 원문을 처음 적용할 때의 인라인 판정을 보존하고 변경은 새 정책으로 검사한다. DOM과 계산 스타일, 동적 삽입 및 SVG 표시를 검증했다.
          - [x] P35-26-c2-c3-b. 미디어·글꼴 및 선행 작업이 시작 시점의 정책을 사용하게 하고 기존 사용 결과와 새 선택을 검증했다.
    - [x] P35-26-c3. 실제 문서가 활성 정책을 로컬 프레임·팝업·blob 탐색에 넘긴다. 탐색 시점, 히스토리의 원문 재파싱 및 응답 정책의 독립성을 검증했다.
  - [x] P35-26-d. 위 변경을 포함한 고정 커밋에서 JDK/JRE 6u45 전체 Maven 검증과 두 공식 Opus 벡터가 통과했다(5,365건, 건너뜀 0건).
- [x] P35-27. 모듈의 정적·동적 의존 요청에서 스크립트 가져오기 메타데이터를 이어받는다(ES-HOST-MOD, HTML Living Standard의 script fetch options). 진입 및 의존성의 정책·타입·자격 증명·리디렉션과 순환 모듈을 검증했다.
  - [x] P35-27-a. 브라우저 호스트의 모듈 가져오기에서 nonce·parser metadata·자격 증명·정책을 전달할 진입 설정을 작성했다. 외부·인라인 모듈의 제출 시점과 기존 진입 SRI·스크립트 회귀를 검증했다.
  - [x] P35-27-b. 엔진과 호스트가 정적 가져오기를 요청한 모듈의 설정을 의존 요청에 연결한다. 리디렉션 기준 주소와 응답 Referrer-Policy, JSON 모듈, 순환·공유, 진입 SRI와 의존 설정의 적용을 검증했다.
    - [x] P35-27-b1. 정적 의존 요청에 그래프의 준비 설정을 전달한다. nonce와 parser metadata, meta 추가 전후의 모듈, JSON 및 공유와 순환을 검증했다.
    - [x] P35-27-b2. 모듈 응답의 Referrer-Policy를 다음 의존 요청과 함께 적용한다. 리디렉션 최종 주소, 기본 정책 및 응답에 따른 변경을 확인했다.
      - [x] P35-27-b2-a. 요청별 참조 정책을 HTTP 각 구간에 적용한다. 선행 요청에서 같은 오리진과 교차 오리진 리디렉션, 응답 정책과 캐시 구분을 검증했다.
      - [x] P35-27-b2-b. 모듈 참조 키와 최종 응답 정책을 후속 의존 요청에 전달한다. 시작 모듈과 각 의존 모듈의 참조 주소 및 설정을 검증했다.
  - [x] P35-27-c. 함수·타이머·모듈 본문 등에서 발생하는 동적 import의 참조 스크립트와 활성 정책을 연결했다. 콜백의 정책 출처, 문서가 변경된 뒤의 시작 조건, 워커 모듈의 독립 정책과 일반 ES2026 엔진을 검증했다.
    - [x] P35-27-c1. `import()` 호출의 문서 정책을 프라미스 작업 예약 전에 확보하고 모듈의 자격 증명과 참조 정책을 전달한다. 모듈 본문과 모듈이 등록한 콜백 및 정책 추가 전후를 검증했다.
    - [x] P35-27-c2. 일반 스크립트와 스크립트가 등록한 함수에도 준비 메타데이터를 전달한다. 인라인 및 외부 스크립트, 이벤트, 타이머와 간접 호출을 검증했다.
    - [x] P35-27-c3. 워커의 모듈 요청에 독립 정책을 연결하고 워커·워크릿 및 독립 ES2026 엔진의 회귀를 검증했다.
  - [x] P35-27-d. 고정 커밋 `2006f296`에서 JDK/JRE 6u45 전체 Maven 검증과 두 공식 Opus 벡터 세트가 통과했다(5,373건, 건너뜀 0건).
- [x] P35-28. 워커 스스로 가져오거나 실행하는 코드와 요청에 응답 CSP를 적용하고 해당 정책의 위반을 워커 문맥으로 전달한다(WEB-12).
  - [x] P35-28-a. 일반 워커의 진입 요청에 생성자의 `worker-src`를 적용했다. `importScripts()`에는 HTTP 워커의 응답 정책 또는 blob 워커가 상속한 정책의 `script-src`를 적용했다. 두 주소 유형과 생성자 정책 변경 시점을 Java 6에서 검증했다.
  - [x] P35-28-b. 워커의 eval·Function·문자열 타이머와 Fetch·XHR·EventSource에 해당 워커 정책을 적용했다. 보고 전용 정책의 독립성과 로드·취소 회귀를 검증했다.
    - [x] P35-28-b1. WorkerScope와 WorkerTimers에서 문자열 컴파일을 판정한다. 일반·모듈·blob 워커의 강제·보고 전용 정책 및 문자열·함수 타이머를 검증했다.
    - [x] P35-28-b2. WorkerWebHost와 PageWebRequests에서 워커 연결에 독립 정책을 사용한다. Fetch·XHR·EventSource의 허용과 거부, 로드·취소 회귀를 검증했다.
  - [x] P35-28-c. 워커 문맥의 CSP 위반 이벤트와 보고를 연결했다. 동일 및 교차 오리진의 주소 범위, 생성 문서와 워커 정책의 독립성과 종료를 확인했다.
    - [x] P35-28-c1. 워커 전역에 eval·타이머·연결 위반의 이벤트와 보고를 연결했다. 처분, 원문 위치, 주소 범위 및 워커 종료를 검증했다.
    - [x] P35-28-c2. 일반·모듈 워커의 의존 스크립트 불러오기도 실제로 요청한 문맥에 보고한다. 시작 실패, 동적 호출 및 생성자 정책 분리를 검증했다.
  - [x] P35-28-d. 고정 커밋 `a24bcbab`에서 JDK/JRE 6u45 전체 Maven 검증과 공식 Opus 벡터 두 세트가 통과했다(5,379건, 실패·건너뜀 0건).

### P36. 공개 CSP 설정과 데스크톱 보안 탭

선행 작업: P35-28. 사용자가 2026-12-12에 요청한 후속 작업이다. 브라우저를 포함하는 Java 앱과 데스크톱 앱에서 CSP를 조절하고 기본값으로 복원할 수 있어야 한다. XSS 대응 설정에는 스크립트 실행을 전부 끄는 모드와 여러 IP·도메인을 허용하는 모드를 둔다.

- [x] P36-01. 공개 CSP 설정·조회·기본값 복원 메서드를 구현했다. 호스트 정책은 서버 응답 및 meta 정책과 함께 적용한다.
  - [x] P36-01-a. SwingWebPanel과 세션에 설정·조회·복원을 추가하고 탐색 시작 시 정책을 확보한다. 유효·잘못된 입력, 지연 응답 중 변경, HTTP 응답과 호스트 정책의 교집합, 새로고침 및 초기화를 Java 6에서 확인했다.
  - [x] P36-01-b. 프레임·object·팝업, 103 선행 요청 및 워커의 각 경로에서 호스트 정책을 적용한다. 로컬 문서 상속, 조상 검사와 워커 응답 정책의 교집합을 Java 6에서 확인했다.
- [x] P36-02. XSS 대응용 스크립트 실행 모드와 다중 IP·도메인 허용 목록을 공개 설정에 추가했다. 기본 동작 유지, 전면 차단, 허용 목록에 따라 실행을 제한하는 모드를 검증하고 주소 및 우선순위 규칙을 계약에 명시했다.
  - [x] P36-02-a. 공개 실행 설정과 호스트 정규화를 구현했다. 복수 도메인·IP, 유효하지 않은 주소, 중복, 정확한 호스트 비교 및 설정 복사를 확인했다.
  - [x] P36-02-b. 최종 문서에 모드를 적용하고 프레임·팝업·워커 및 수동 JavaScript 끄기를 검증했다. 리디렉션, 로컬 오리진의 상속, 기존 작업 수명과 결합했다.
- [x] P36-03. 데스크톱 앱 설정의 별도 보안 탭에서 CSP·실행 모드·여러 허용 호스트를 관리한다. 저장·취소·기본값 복원·재시작과 기존·신규 탭·팝업 적용을 확인했다.
  - [x] P36-03-a. 설정 파일의 CSP·실행 모드·허용 목록을 검증 및 저장하고 열려 있거나 새로 생기는 탭·팝업에 적용했다. 모델 파일 왕복과 손상된 값, 컴포넌트별 적용을 확인했다.
  - [x] P36-03-b. 보안 탭의 편집·유효성 검사·기본값 복원·취소를 연결했다. 입력과 창 수명, 재시작을 데스크톱 시험 및 실제 창에서 확인했다.
- [x] P36-04. 공개 Javadoc, API 계약, 기능 표와 데스크톱 사용법을 갱신했다. JDK/JRE 6u45의 브라우저·데스크톱 집중 시험과 실제 보안 탭 조작을 마쳤다. 고정 커밋 `236060d7`의 전체 Maven 검증은 5,390건 통과, 실패·건너뜀 0건이다.

### P37. 운영체제 파일 드래그 앤 드롭

선행 작업: P11의 입력·폼 처리, P20의 DOM 드래그 이벤트와 파일 선택·업로드 경로. 사용자가 2026-12-12에 요청한 후속 작업이다. Swing 컴포넌트와 이를 포함하는 데스크톱 앱에서 운영체제가 넘긴 파일을 받을 수 있게 한다. 기준은 [WHATWG HTML Living Standard §6.11](https://html.spec.whatwg.org/multipage/dnd.html)과 Java 6 공개 AWT DnD API다.

- [x] P37-01. `PageFileDrop`, `PageInput`, `PageFormHost`, `HtmlInputElement`에서 실제 파일을 파일 입력란에 연결했다. Java 6에서 AWT 복사 요청으로 단일·다중 파일 선택과 신뢰된 `input`·`change`, 비활성 입력란 무시, 명시적인 제출을 통한 multipart 바이트 전달과 헤드리스 생성을 검증했다.
- [x] P37-02. `PageFileDrop`, `ClipboardData`, `DataTransferItem`에서 웹페이지 드롭 영역의 파일 접근을 연결했다. Java 6에서 보호 모드와 수락된 `drop`의 파일, 기본 동작 취소, 로컬 경로 비노출, 이벤트 뒤 저장소 분리, 프레임과 탐색으로 떠나는 문서의 드롭 차단을 검증했다.
- [x] P37-03. 실제 Swing 창과 데스크톱 앱의 탭에서 파일 입력란과 웹페이지 드롭 영역을 확인했다. JRE 6u45에서 AWT 보조 창의 실제 드래그, 파일 제출과 루프백 multipart 전송을 확인하고 파일·내부 텍스트 드래그 회귀를 통과했다. 기능 표와 사용 문서에 동작과 한계를 기록했다.

### P38. 대용량 파일 업로드와 파일 읽기 한도 설정

선행 작업: P37. 2026-12-12 사용자 요청으로 등록했다. 일반 HTML 폼의 첫 POST에서 대용량 본문을 보내고, 파일 크기가 커져도 본문 전체의 배열 복제가 누적되지 않게 한다. Swing 호스트와 데스크톱 앱에서 파일 읽기 한도를 조절할 수 있게 한다.

- [x] P38-01. 최초 POST 전송과 이력에 보관하는 본문을 분리했다. `PostData`는 처음에는 본문을 전부 운반하며, `PageSnapshot`은 4 MiB 이하의 본문만 보관한다. `NetworkPageLoader`는 이력 보관 여부와 무관하게 첫 POST를 전송한다. Java 6에서 multipart 본문이 4 MiB 경계의 아래·정확히 경계·위인 제출과 5 MiB 파일의 메서드·Content-Type·바이트, 프레임·새 창의 대용량 제출, 이력 이동·새로고침을 확인했다.
- [x] P38-02. 일반 HTML 폼의 multipart 본문을 스트리밍한다.
  - [x] P38-02-a. 선택기나 드롭으로 받은 파일을 고정 크기 버퍼로 임시 파일에 확보한다. `input.files`, `DataTransfer` 및 File API의 조각은 내용이 필요할 때 스냅샷을 읽는다. 32 MiB 힙에서 48 MiB 파일의 선택, 원본 변경·삭제, 독립적인 선택, 읽기 취소, 탐색 경계와 JVM 종료의 임시 파일 정리를 확인했다.
  - [x] P38-02-b. `FormEncoders`, `FormSubmission` 및 네트워크 요청 경로에서 파일 부분과 multipart 경계·헤더를 순차 전송한다. Java 6의 32 MiB 힙에서 48 MiB와 2 MiB를 합친 HTTP 업로드, HTTPS 업로드, 307의 재전송 바이트를 서버에서 검증했다. 취소·연결 실패와 기존 폼·이력 처리도 확인했다.
- [x] P38-03. `SwingWebPanel`에 `FileReadLimits` 설정·조회·복원을 추가했다. 기본 파일당 한도와 드롭 합계 한도는 각각 64 MiB다. Java 6에서 경계·다중 파일, 잘못된 입력, 진행 중 선택에서 설정 확보, 컴포넌트별 독립 및 팝업의 초기 상속을 검증했다.
- [x] P38-04. 데스크톱 설정의 업로드 탭에 두 한도의 MiB 입력, 범위 안내와 기본값 복원을 추가했다. 이전 설정 파일과 잘못된 값의 기본값 처리, 저장·취소·재시작·탭과 팝업 적용을 Java 6에서 확인했다. 실제 창에서 1 MiB 경계 입력, 70 MiB 설정 및 취소·복원에 따른 파일 드롭 결과를 확인했다.
- [x] P38-05. Java 6 실제 Swing 창에서 파일당 한도를 4 MiB에서 5 MiB로 바꿔 동일 파일의 거부·수락 및 HTTP 전송을 확인했다. 데스크톱에서 65 MiB 파일을 놓아 설정·재시작·취소·기본값 복원에 따른 거부·수락과 전송을 확인했다. JRE 6u45에서 전체 Maven 검증 5,407건이 통과했다. 공개 API 계약, 기능 표와 사용 문서에 동작과 검증 결과를 기록했다.

### P39. HTML 폼의 datalist 제안

선행 작업: P11·P20의 입력 컨트롤과 폼 DOM. 기능 표 HTML-10과 HEI-04에서 남은 HTML5 2014 입력 제안 동작을 보완한다. [HTML5 2014 §4.10.5.3.9, §4.10.10](https://www.w3.org/TR/2014/REC-html5-20141028/forms.html#the-datalist-element)을 기준으로 한다.

- [x] P39-01. `HtmlDataListElement.options`를 트리 순서의 HTML `option`을 포함하는 라이브 `HTMLCollection`으로 제공한다. `HtmlInputElement.list`는 해당하는 입력 타입에서 같은 트리의 첫 ID 일치 요소가 datalist이면 그것을 반환한다. Java 6에서 DOM 삽입·제거, 중첩 option, 동일 객체, 중복 ID, password에서의 null을 확인했다.
- [x] P39-02. 텍스트형 입력과 숫자·날짜·시간·색 및 범위 컨트롤의 제안을 구현했다. 비활성 option, 빈 값, 값과 라벨, 키보드·마우스, 취소·포커스, `multiple` 이메일의 값 추가·교체, `input`·`change`를 확인했다. 기존 `select`와 입력 편집을 포함한 전체 회귀와 실제 창을 검증했다.
  - [x] P39-02-a. `PageFormHost`와 `ControlPicker`에서 텍스트형 입력의 제안을 연다. `ArrowDown`으로 열기, Enter 또는 마우스로 고르기, Esc 취소, 포커스 이동 및 비활성·빈 후보 제외를 검증한다. 주소 여러 개를 받는 입력은 앞 주소를 보존하고 새 제안의 `beforeinput`·`input`·`change`를 확인한다.
  - [x] P39-02-b. 숫자·날짜·시간·색·범위의 입력 방식에 맞춰 제안을 표시하고 값의 타입과 범위를 확인했다. `Alt+ArrowDown`과 마우스로 제안을 열어 사용하고, 기존 범위 조절과 색 선택기를 함께 검증했다.
  - [x] P39-02-c. Swing 컴포넌트와 데스크톱 앱의 실제 창에서 제안 열기·선택·취소와 폼 제출을 확인했다. JRE 6u45 전체 Maven 회귀 5,413건과 기능 표 및 사용 문서를 갱신했다.

### P40. HTML 폼의 수치 조절과 날짜·시간 선택

선행 작업: P11·P20의 폼과 P39의 입력 제안. 기능 표 HTML-10에 기록된 수치 조절과 날짜·시간 선택을 보완한다. [HTML5 2014 §4.10.5.1.7~9와 §4.10.5.4](https://www.w3.org/TR/2014/REC-html5-20141028/forms.html#date-state-(type=date))를 기본으로 한다.

- [x] P40-01. `HtmlInputElement`, `ControlPainter`, `PageFormHost`에 number 증가·감소 화살표와 키보드 조절을 연결했다. `min`·`max`·`step`·`step=any`·빈 값·비활성/읽기 전용·반올림·`input`·`change`와 클릭 취소를 확인했다. 수치 제안과 문자 편집 회귀를 통과했다.
- [x] P40-02. 날짜와 시간 입력의 Swing 선택기를 연결했다. 선택·취소·읽기 전용·작은 창에서의 배치·날짜 경계와 윤년·밀리초 정밀도·표준 폼 전송 값·마우스와 키보드를 확인했다.
- [x] P40-03. month·week·datetime-local에 맞는 선택 필드를 연결했다. ISO 53주 경계, 네 자리 연도, 지역 날짜·시간의 밀리초와 시간대 없는 문자열 제출을 검증했다.
- [x] P40-04. Swing과 데스크톱 앱의 실제 창에서 숫자와 날짜·시간 조절 및 전송을 확인했다. JRE 6u45 전체 Maven 회귀 5,420건을 통과했고 기능 표와 사용 문서를 갱신했다.

### P41. 폼의 라이브 컬렉션과 이름 접근

선행 작업: P20의 DOM 바인딩과 P39-01의 컬렉션 검증. 기능 표 HEI-04에 남은 폼 컬렉션을 [HTML5 2014의 폼 인터페이스](https://www.w3.org/TR/2014/REC-html5-20141028/forms.html#forms)와 대조한다.

- [x] P41-01. labelable 요소의 `labels`를 라이브 `NodeList`로 노출했다. 명시 및 암묵 라벨, 분리된 라벨, 같은 객체의 라이브 변경, 숨김 입력, 인덱스·프로토타입을 확인했다.
- [x] P41-02. `selectedOptions`를 라이브 `HTMLCollection`으로 노출했다. 옵션 소속·선택 상태 변경, 폼 초기화, 이름 접근과 프로토타입을 확인했다.
- [x] P41-03. `fieldset.elements`의 HTML5 2014 `HTMLFormControlsCollection`에서 동명 컨트롤을 `RadioNodeList`로 반환한다. 내부 후손과 폼 소유권의 차이, 동명 목록의 라이브 상태를 확인했다.
- [x] P41-04. 폼 바인딩과 JRE 6u45 전체 회귀 5,423건을 통과했고 기능 표를 갱신했다.

### P42. Swing 입력 편집의 키 이벤트 취소

선행 작업: P11·P20의 폼 입력 이벤트. 기능 표 HTML-10에서 Swing 텍스트 편집기의 기본 동작에 `keydown`과 `keypress` 취소가 적용되지 않는 문제를 보완한다.

- [x] P42-01. 실제 Swing 편집기에서 `keydown`을 취소한 x와 `keypress`를 취소한 y가 값에 남는 것을 재현했다. `beforeinput`을 취소한 z는 걸러졌다. DOM 값, 이벤트 순서 및 편집기 스크린샷을 기록했다.
- [x] P42-02. 취소 가능한 키 이벤트 뒤에 Swing 텍스트 편집을 적용했다. 선택 영역 교체, 연속 입력, 입력 제한, 삭제, 줄바꿈, 포커스와 `beforeinput` 및 IME의 자동 시험을 통과했다.
  - [x] P42-02-a. 두 키 이벤트와 beforeinput이 허용한 일반 문자만 적용한다. 연속 입력, 선택 영역 교체, maxlength, 읽기 전용, 수치 입력의 미완성 문자열과 기존 조합 동작을 검증했다.
  - [x] P42-02-b. Backspace·Delete와 텍스트 영역의 Enter에 취소와 이벤트 순서를 적용했다. UTF-16 서로게이트 쌍 삭제, 포커스 이동·탐색 및 클립보드 명령의 회귀를 확인했다.
- [x] P42-03. Swing 및 데스크톱 실제 키보드와 Windows 한글 IME를 확인했다. 폼·편집 및 Java 6 전체 회귀 5,428건이 통과했다.

### P43. HTML5 폼 컬렉션의 상속과 레거시 접근

선행 작업: P41. [HTML5 2014 §2.7.2.2~3](https://www.w3.org/TR/2014/REC-html5-20141028/infrastructure.html#htmlformcontrolscollection-0)의 폼 컬렉션에서 남은 동작을 보완한다.

- [x] P43-01. `HTMLOptionsCollection`의 상속을 `HTMLCollection`에 맞췄다. 숫자·이름·프로토타입 접근, 옵션 이름과 ID가 겹칠 때의 트리 순서, 길이 및 옵션 삽입·삭제의 기존 동작을 확인했다.
- [x] P43-02. `select.options[index]` 대입과 폼·옵션 컬렉션의 레거시 이름 조회를 구현했다. 옵션 교체·추가·null 삭제, 잘못된 값 및 인덱스, 프로퍼티 기술자와 라이브 상태를 확인했다.
- [x] P43-03. 폼 바인딩과 Java 6 전체 회귀 5,428건이 통과했으며 기능 표를 갱신했다.

### P44. RadioNodeList의 노드 인터페이스

선행 작업: P41의 폼 컬렉션. [HTML5 2014 §2.7.2.2](https://www.w3.org/TR/2014/REC-html5-20141028/infrastructure.html#htmlformcontrolscollection-0)의 `RadioNodeList`가 상속하는 `NodeList`와 `value`를 검증한다.

- [x] P44-01. RadioNodeList를 NodeList에 직접 연결했다. 상속한 `length`·`item`의 수신자 검사, 인덱스, 문서 입양 뒤의 라이브 갱신과 목록 값의 읽기·쓰기를 확인했다.
- [x] P44-02. `value` 속성이 없는 라디오 버튼과 명시적인 `value="on"`을 HTML5 2014의 `RadioNodeList.value` 규칙대로 구분했다. 개별 input.value와 폼 전송에 `on` 기본값을 사용하는 것을 확인했다.
- [x] P44-03. 폼 바인딩, DOM 및 Java 6 전체 회귀 5,435건이 통과했으며 기능 표를 갱신했다.

### P45. DOM 변경 기록과 분리된 하위 트리 관찰

선행 작업: P15의 MutationObserver와 P20의 MutationRecord 인터페이스. [DOM Standard §4.3](https://dom.spec.whatwg.org/#mutation-observers)와 기능 표 DOM-10에 남은 차이를 맞춘다.

- [x] P45-01. `MutationRecord.addedNodes`와 `removedNodes`를 동일성이 유지되는 정적 `NodeList`로 제공한다. DOM 변경 뒤의 스냅샷, 노드 순서, `takeRecords`·콜백, 빈 목록과 읽기 전용 인터페이스를 확인했다.
- [x] P45-02. `subtree` 관찰자가 분리된 노드의 변경도 다음 알림 시점까지 받게 했다. 분리·이동·연속 분리, 옵션 필터와 oldValue, takeRecords, 재등록·disconnect 및 콜백 시점의 임시 등록 해제를 확인했다.
- [x] P45-03. DOM·페이지 실행 및 Java 6 전체 회귀 5,435건이 통과했으며 기능 표를 갱신했다.

### P46. DOM 값 이터러블의 메서드

선행 작업: P15의 DOM 컬렉션. [DOM Standard](https://dom.spec.whatwg.org/#old-style-collections)와 [Web IDL §3.7.9](https://webidl.spec.whatwg.org/#es-iterable)에 정의된 `NodeList`와 `DOMTokenList`의 값 이터러블을 검증한다.

- [x] P46-01. `js.dom.DomInterfaces`에서 `entries()`, `keys()`, `values()`, `forEach()` 및 기본 이터레이터를 값 이터러블 규칙대로 연결했다. 라이브 `childNodes`·`classList`와 정적 `querySelectorAll`에서 순서, 인덱스, 변경 처리, 프로퍼티 속성 및 배열 내장 함수의 동일성을 확인했다.
- [x] P46-02. DOM 컬렉션과 Java 6 전체 회귀 5,443건이 통과했으며 기능 표를 갱신했다.

### P47. MutationObserver 옵션 변환

선행 작업: P45의 변경 관찰. [DOM Standard §4.3.1](https://dom.spec.whatwg.org/#interface-mutationobserver)과 [Web IDL의 사전 및 시퀀스 변환](https://webidl.spec.whatwg.org/#es-dictionary)에 맞춰 `MutationObserverInit`를 처리한다.

- [x] P47-01. `js.host.MutationObservers`에서 사전 멤버 읽기 순서와 `attributeFilter`의 이터러블 변환을 구현했다. `Set`, 사용자 이터레이터, 허용하지 않는 값, 멤버의 `undefined`와 생략, 실패 시 기존 등록 유지 및 네임스페이스 속성의 필터 적용을 확인했다.
- [x] P47-02. DOM 관찰과 Java 6 전체 회귀 5,443건이 통과했으며 기능 표를 갱신했다.

### P48. HTML 표의 행 목록과 인덱스

선행 작업: P20의 HTML 표 인터페이스. [HTML5 2014 §4.9.1·4.9.8](https://www.w3.org/TR/2014/REC-html5-20141028/tabular-data.html#dom-table-rows)의 순서와 인덱스를 적용한다.

- [x] P48-01. `dom.ElementCollection`, `dom.ElementCollections`, `dom.html.TableOps`에서 thead 행, tbody·직접 자식 행, tfoot 행을 규격 순서로 조회한다. 각 그룹 내부 트리 순서, 캡처한 라이브 컬렉션의 갱신, 중첩 표 제외, 행 추가·삭제와 분리된 구역의 `sectionRowIndex`를 확인했다.
  - [x] P48-01-a. `TableOps.insertRow`는 행과 tbody를 모두 만들어야 하면 먼저 둘을 결합한다. 빈 표의 관찰 기록에는 tbody 추가만, 기존 빈 tbody가 있으면 그 그룹의 행 추가가 나타남을 확인했다.
- [x] P48-02. 표 DOM 및 Java 6 전체 회귀 5,443건이 통과했으며 기능 표를 갱신했다.

### P49. HTMLCollection의 이름 조회와 이름 프로퍼티

선행 작업: P15와 P43의 DOM 컬렉션. [DOM Standard §4.2.10.2](https://dom.spec.whatwg.org/#interface-htmlcollection)와 [Web IDL 레거시 플랫폼 객체](https://webidl.spec.whatwg.org/#legacy-platform-object)의 일반 HTMLCollection 규칙을 적용한다.

- [x] P49-01. `dom.ElementCollection`의 `namedItem()`은 컬렉션 순서에서 ID 또는 HTML name이 일치하는 첫 요소를 반환한다. ID·이름 충돌, 빈 이름, 이종 네임스페이스와 라이브 변경을 확인했다.
- [x] P49-02. 일반 HTMLCollection의 지원 이름을 프로퍼티로 반영했다. 중복, 수치 키, 프로토타입과 이름 충돌, `Reflect.ownKeys`·`Object.keys`의 결과 및 DOM 변경을 확인했다.
- [x] P49-03. DOM 컬렉션 및 Java 6 전체 회귀 5,455건이 통과했으며 기능 표를 갱신했다.

### P50. DOM 변경 관찰의 콜백과 마이크로태스크 순서

선행 작업: P45와 P47의 변경 관찰. [DOM Standard §4.3](https://dom.spec.whatwg.org/#mutation-observers)의 통지 순서를 검사한다.

- [x] P50-01. `js.host.MutationObservers`에서 같은 페이지의 통지를 관찰자 생성 순서대로 전달한다. 생성·등록·변경 순서가 다른 경우, 재등록 및 콜백 중 생긴 후속 기록을 확인했다.
- [x] P50-02. 변경 관찰 통지를 `PageScripts`의 Promise·`queueMicrotask`와 같은 마이크로태스크 큐에 예약했다. 통지 앞뒤 작업, 후속 변경, 페이지·파서·이벤트 진입점, 같은 오리진 프레임과 반복 콜백의 실행 한도를 확인했다.
- [x] P50-03. DOM 관찰 및 Java 6 전체 회귀 5,455건이 통과했으며 기능 표를 갱신했다.

### P51. 그림 소스의 DOM·뷰포트 변경 반영

선행 작업: P18의 이미지 요청·표시와 P50의 페이지 마이크로태스크. [HTML Standard §4.8.4.3](https://html.spec.whatwg.org/multipage/images.html#processing-model)의 그림 소스 변경 처리를 맞춘다.

- [x] P51-01. `js.host.ImageLoads`에서 `picture`의 `source` 삽입·제거·재배치로 영향받은 `img`의 후보를 다시 고른다. 같은 작업의 중간 후보 요청 방지, 형제 순서, 이전 요청의 늦은 성공·실패 및 분리한 `picture`의 소스 변경을 확인했다.
- [x] P51-02. `ImageLoads` 및 페이지 뷰포트 경로에서 `srcset`·`picture`의 환경 변경을 반영한다. 다른 후보의 성공·실패·취소, 같은 파일의 밀도에 따른 자연 크기 및 실제 Swing 컴포넌트의 뷰포트 변경·그리기를 확인했다.
  - [x] P51-02-a. `ImageLoads`에서 디코딩한 원본 치수를 기준으로 선택한 픽셀 밀도를 자연 치수에 적용한다. `sizes`가 바뀌어도 URL이 동일한 경우, 요청 도중 변경 및 오류 상태를 확인했다.
  - [x] P51-02-b. 페이지 뷰포트가 바뀌면 연결된 `srcset`·`picture`를 다시 평가한다. 요청이 완료될 때까지 기존 그림을 유지하고, 성공한 후보를 화면 및 DOM 상태에 게시한다. 실패·연속 크기 변경·이미지 속성 변경 및 페이지 폐기를 확인했다.
- [x] P51-03. 반응형 이미지의 DOM 상태와 Swing 그리기를 포함한 Java 6 전체 회귀 5,458건이 통과했으며 기능 표를 갱신했다.

### P52. 하위 프레임의 뷰포트 변경 전달

선행 작업: P20의 프레임과 P51의 반응형 이미지. 콘텐츠 상자 크기를 `FrameContext`에서 자식의 `PageRuntime`에 전달한다.

- [x] P52-01. `iframe`·`frame`의 실제 뷰포트 변경을 문서 큐로 보낸다. 자식의 `resize`, `innerWidth`, `matchMedia`와 반응형 이미지가 자식 크기를 쓰는지, 로딩 중 크기 변경과 인쇄가 화면의 `resize`를 예약하지 않는지 확인했다.
- [x] P52-02. 자식 프레임의 화면 뷰포트와 인쇄 격리를 포함한 Java 6 전체 회귀 5,458건이 통과했으며 기능 표를 갱신했다.

### P53. Fetch·XMLHttpRequest의 파일 및 FormData 스트리밍

선행 작업: P38의 파일 스냅샷과 HTTP 본문. [Fetch §5.2](https://fetch.spec.whatwg.org/#concept-bodyinit-extract)와 [XMLHttpRequest의 send()](https://xhr.spec.whatwg.org/#the-send()-method)에서 파일·Blob·FormData가 포함된 본문을 큰 바이트 배열 없이 전송할 수 있게 한다.

- [x] P53-01. 선택한 파일의 지정 범위를 일정 크기 버퍼로 출력한다. 전체 파일 전송이 같은 읽기 경로를 사용하며, 빈 범위·디스크 스냅샷의 조각·잘못된 위치·출력 실패 뒤 재시도를 확인했다.
- [x] P53-02. `FormDataApi`와 Blob 본문에 반복 전송 가능한 표현을 연결했다. 항목 순서, 텍스트 인코딩·파일명·MIME·닫는 경계, FormData 수정 후 본문 고정, 파일 슬라이스와 길이를 검증했다.
- [x] P53-03. `WebRequest`, `PageWebRequests`와 `XMLHttpRequest.send`가 본문을 스트리밍한다. 기존 바이트 배열 요청, HTTP(S), 자동 헤더·전송 바이트 진척률, CORS·취소 회귀 및 307/308 재전송을 확인했다.
- [x] P53-04. Fetch의 `Request`와 `fetch`에서 반복 스트리밍 본문을 사용한다. 복제·리디렉션·AbortSignal, 명시적인 본문 읽기와 16 MiB 한도, 기존 문자열·버퍼·응답 스트림의 동작을 확인했다.
- [x] P53-05. Java 6의 32 MiB 힙에서 Fetch·XHR 각각 48 MiB 파일과 2 MiB 파일을 보내 두 리디렉션 구간의 수신 바이트를 확인했다. 전체 회귀 5,464건이 통과했고 파일 업로드 계약과 기능 표를 갱신했다.

### P54. 선택형 비디오 모듈의 VP8 WebM 재생 확장

선행 작업은 P34의 선택형 CPU 영상이다. 상단 제품 목표에 추가된 VP8을 선택 모듈에서 구현한다. WebP의 정지 영상용 VP8 코드에서 재사용할 부분은 키 프레임 복호, 참조 자료와 접근 제약을 검토해 정한다. [현재 지원 조사와 규격](docs/progress/webrtc.md)

- [x] P54-01. 구현 전 소스와 Java 6의 Swing·데스크톱 JAR에서 VP8 지원 상태를 확인했다. 당시 선택 모듈을 켠 Swing에서 `canPlayType('video/webm; codecs=vp8')`은 빈 문자열이었고 WebM 색인은 `V_AV1`과 `V_VP9`를 지원했다.
- [x] P54-02. [RFC 6386](https://www.rfc-editor.org/rfc/rfc6386)의 키·인터 프레임, Y′CbCr 4:2:0 SDR, 해상도·입력 한도와 WebM `V_VP8`의 기준 벡터를 정의했다. [복호 설계와 참조 출력](docs/progress/vp8.md)
- [x] P54-03. 키·인터 프레임과 골든·대체 참조, 분할·루프 필터를 CPU로 복호한다. 독립 참조 출력의 평면, 잘린 입력, 참조 누락, 해상도 변경을 Java 6에서 검증했다.
  - [x] P54-03-a. `video.vp8.Vp8FrameHeader`의 비압축 헤더. 실제 WebM 패킷의 키·표시·버전·크기와 파티션 끝을 검사하고 잘린·초과 입력을 거부했다.
  - [x] P54-03-b. 압축 헤더와 토큰 파티션. 세그먼트와 양자화·필터, 참조 갱신과 확률 문맥을 읽고 파티션 길이를 검증했다.
    - [x] P54-03-b1. `media.codec.vp8.Vp8BoolDecoder`에서 WebP·영상용 산술 읽기와 토큰 파티션을 공유한다. 1·2·4·8개 파티션의 경계, 길이 초과와 WebP 회귀를 검증했다.
    - [x] P54-03-b2. 영상의 압축 헤더에서 세그먼트와 양자화·필터, 참조와 계수·모션 확률 문맥 갱신을 읽는다. 키 리셋, 인터 전승과 손상 입력의 상태 보존을 확인했다.
      - [x] P54-03-b2-a. 기존 DCT 계수 확률과 역양자화 표를 이미지·영상에서 공유하고 프레임별 확률 복사본을 제공한다. WebP 참조 표본과 확률 사본 격리를 검증했다.
      - [x] P54-03-b2-b. 실제 두 키 구간의 영상 압축 헤더에서 참조·계수 파티션을 읽고, 합성 태그로 필터·세그먼트 상태와 확률 문맥의 전승을 검증했다.
  - [x] P54-03-c. 이미지·영상의 키 화면 복원과 필터를 공유했다. 실제 VP8 WebM의 두 키 프레임과 경계 블록의 20,160개 Y′CbCr 표본이 독립 참조와 일치했다.
  - [x] P54-03-d. 인터 모드와 움직임 벡터, 라스트·골든·대체 참조를 연결했다. 분할 움직임, 숨은 화면, 손상 입력 뒤의 상태 보존과 해상도 변경을 대조했다.
    - [x] P54-03-d1. 참조 화면을 정수·분수·음수 변위로 읽고 6탭·선형 보간과 테두리 복제를 확인했다. 색차 벡터의 반올림과 버전 3의 정수 화소 처리를 검증했다.
    - [x] P54-03-d2. 매크로블록 모드, 이웃 움직임과 분할 세부 모드를 복호한다. 각 예측 모드와 부호·참조 편향 규칙을 확인했다.
      - [x] P54-03-d2-a. 움직임 벡터의 짧은·긴 성분과 부호를 읽는다. RFC §17.1의 비트 순서와 영·경계 변위를 대조했다.
      - [x] P54-03-d2-b. 이웃 참조 및 움직임 후보와 인트라·인터 매크로블록 모드를 읽는다. 참조 편향과 모드 확률을 검증했다.
        - [x] P54-03-d2-b1. 위·왼쪽·왼쪽 위의 이웃을 부호 편향과 가중치에 따라 가까운 벡터·차순위·기준 후보로 모았다.
        - [x] P54-03-d2-b2. 참조 선택과 매크로블록 모드 트리를 읽고 각 모드의 벡터와 인트라 예측값을 계산한다. 모드 분기와 벡터 한도를 검증했다.
      - [x] P54-03-d2-c. 분할 모드의 이웃·영·새 벡터 구문을 연결했다. 실제 인터 프레임의 전체 모드 파티션과 위·아래 분할 시험을 검증했다.
    - [x] P54-03-d3. 인터 화면에 예측·계수·경계 필터를 적용하고 세 참조 슬롯을 갱신했다. 키·인터 혼합 콘텐츠의 평면을 독립 출력과 대조했다.
      - [x] P54-03-d3-a. 계수와 루프 필터를 공유해 인터 예측에 잔차를 더한다. 공통 VP8 키 경로와 WebP를 보존했다.
      - [x] P54-03-d3-b. 참조 슬롯과 모드·보간·잔차를 영상 프레임 복호로 연결했다. 키·인터 12화면, 120,960개 표본이 독립 참조와 일치했다.
    - [x] P54-03-d4. 숨은 참조 두 장, 크기가 바뀌는 키 구간과 손상 프레임 뒤 복구를 Java 6에서 검증했다.
- [x] P54-04. VP8 복호를 선택 모듈의 WebM 트랙·MIME 판정에 연결했다. A/V 동기, 탐색 및 종료, 모듈 부재 시 미지원 표시, AV1·VP9·WebP 회귀를 검증했다.
  - [x] P54-04-a. WebM `V_VP8` 색인, `vp8`·`vp8.0`, BT.601·BT.709 SDR 색상과 표시 크기를 선택 모듈에 연결했다.
  - [x] P54-04-b. Java 6 Swing에서 지원 판정, VP8 인터 화면의 양방향 탐색, Opus의 공유 시계·출력 종료와 모듈 비활성 동작을 검증했다.
  - [x] P54-04-c. 영상·WebP 회귀를 포함한 전체 Java 6 시험 5,495건이 통과했고 배포 도움말·지원 표를 갱신했다.

### P55. WebRTC 지원과 선택형 비디오 모듈 연계

2026-12-12 사용자 목표에 P55가 포함되어 WebRTC와 필요한 미디어 트랙의 범위를 확대한다. 피어 연결과 데이터 채널은 비디오 모듈과 독립적으로 검증할 수 있다. VP8 수신 재생에는 P54의 복호와 실시간 RTP 경로가 필요하다. [현재 지원 조사와 규격](docs/progress/webrtc.md)

- [x] P55-01. Swing에 비디오 모듈을 추가해도 `RTCPeerConnection`, `RTCDataChannel`, `RTCIceCandidate`, `MediaStream`과 `navigator.mediaDevices`가 노출되지 않음을 확인했다. 데스크톱 단독 JAR의 범위도 확인했다.
- [x] P55-02. [WebRTC 권고안](https://www.w3.org/TR/2025/REC-webrtc-20250313/)을 기준으로 Java 6의 소켓·암호/API 제약, 보안 컨텍스트와 권한, 피어 연결·전송 수명주기, 기본 배포와 선택 모듈의 책임을 설계했다.
  - [x] P55-02-a. Java 6u45의 공개 네트워크·암호 API를 실제 확인했다. UDP 루프백, AES-CTR/CBC, HMAC과 SHA-256은 동작한다. JSSE DTLS 및 JCA의 EC 제공자에 의존할 수 없는 환경임을 기록했다.
  - [x] P55-02-b. 연결 수명주기, 신호·ICE·보안 전송·데이터 채널의 규격과 검증을 고정하고 영상·캡처 연결의 API 경계를 정했다.
- [x] P55-03. SDP 제안/응답, ICE, DTLS와 데이터 채널을 단계적으로 연결했다. 영상 모듈 없이 두 피어의 문자열·이진 데이터 전달과 오류·종료 후 상태·이벤트를 검증했다.
  - [x] P55-03-a. JSEP SDP를 구문·의미 단위로 읽고 브라우저의 기존 문서 스레드에서 피어의 제안·응답·롤백과 이벤트 순서를 모델링했다. 영상 없이 데이터 채널용 협상, 유효하지 않은 설명과 동시 작업을 검증했다.
    - [x] P55-03-a1. `net.rtc.SdpDescription`이 SDP의 세션과 미디어 섹션, 포트·형식, 반복 속성 및 오류 줄 번호를 해석한다. 데이터 채널·미디어 제안과 비정상 입력을 검증했다.
    - [x] P55-03-a2. 세션 설명을 피어의 현재·대기 설명과 시그널링 상태로 반영한다. 제안·응답·롤백과 닫힘을 문서 작업 순서에서 확인한다.
      - [x] P55-03-a2-a. `net.rtc.RtcSignalingSession`에서 JSEP 설명 계층을 적용한다. 양쪽 제안·잠정 응답과 최종 응답, 섹션이 맞지 않는 응답, 롤백과 닫힘을 Java 6 집중 시험으로 확인한다.
      - [x] P55-03-a2-b. 문서 작업에서 암시적 롤백과 설명 변경 이벤트의 순서를 적용한다. 붙어 있는 문서에서 연속 호출의 완료·거부·종료를 검증한다.
    - [x] P55-03-a3. 데이터 채널 제안·응답에서 ICE 인증 정보, DTLS 지문·역할, SCTP 포트와 메시지 한도를 생성·해석한다. 선택 항목, 세션·미디어 속성 우선순위, 부적합한 형식과 거부한 미디어 섹션을 검증했다.
      - [x] P55-03-a3-a. `net.rtc.RtcDataSdp`가 SDP의 UDP 데이터 섹션과 전송 매개변수를 읽는다. 미디어 범위의 우선순위, 유효 범위와 중복 오류, 거부 섹션, SCTP 메시지 한도의 기본값과 0을 검증했다.
      - [x] P55-03-a3-b. `net.rtc.RtcDataSdpWriter`가 로컬 매개변수로 SDP 제안·응답을 생성한다. 단일 데이터 채널 제안·응답과 거부한 미디어 섹션 간 대응을 검증했다.
    - [x] P55-03-a4. 로컬 설명 생성 결과와 원문 대조, `RTCError`와 피어의 문서 인터페이스를 연결했다. API에서 제안·응답·롤백의 이벤트·프라미스 순서를 검증했다.
      - [x] P55-03-a4-a. 문서의 `RTCSessionDescription` 객체, 설명 사전 변환, 읽기 전용 속성과 `toJSON`을 검증했다.
      - [x] P55-03-a4-b. `RTCError` 생성자와 DOMException 상속, 정보 필드, 설명 프라미스의 오류 브랜드를 검증했다.
      - [x] P55-03-a4-c. 로컬 설명 생성 결과의 원문 대조와 피어 문서 API를 연결했다. 실제 API의 연속 제안·응답·롤백과 종료의 작업 순서를 검증했다.
        - [x] P55-03-a4-c1. 같은 문서 작업 체인에서 로컬 제안·응답을 생성하고 적용한다. 원문 변조 거부와 생략한 로컬 설명의 생성·적용 순서를 검증했다.
        - [x] P55-03-a4-c2. 상태·설명·이벤트와 생성·설정 작업을 피어 객체에 연결했다. 전송 소유권과 문서 종료 동작을 함께 검증했다.
          - [x] P55-03-a4-c2-a. 확정한 SDP의 후보와 로컬 소켓 소유권을 피어 전송 객체에서 관리한다. 상대 설명의 실제 후보로 연결을 시작하고 닫힘에서 소켓을 해제했다.
          - [x] P55-03-a4-c2-b. 전송을 소유한 피어 작업을 문서의 설명·이벤트에 연결했다. 문서 폐기와 피어 종료 뒤 네트워크 자원이 해제되고 결과 전달이 중단되는지 검증했다.
          - [x] P55-03-a4-c2-c. DTLS와 데이터 채널을 제공하는 피어에 창의 `RTCPeerConnection`과 해당 프라미스·이벤트·설명 객체를 연결하고 JavaScript에서 다시 검증했다.
  - [x] P55-03-b. 후보·체크리스트·선택 연결을 관리하고 STUN·TURN을 연계했다. Java 6의 두 로컬 피어에서 후보 선택·재시작·타임아웃·종료를 확인했다.
    - [x] P55-03-b1. STUN의 메시지와 속성 경계를 구현했다. RFC 5769 제공 요청의 트랜잭션·속성·패딩과 잘린 데이터그램을 검증했다.
    - [x] P55-03-b2. STUN 메시지 무결성·지문과 XOR 주소를 구현했다. RFC 5769의 HMAC·CRC·IPv4·IPv6 패킷을 재검증했다.
      - [x] P55-03-b2-a. ICE가 사용하는 HMAC-SHA1과 STUN CRC 지문을 생성·검증한다. RFC 5769 참조 패킷, 잘못된 인증 키, 무결성 뒤의 속성과 손상된 지문을 검증했다.
      - [x] P55-03-b2-b. STUN XOR 주소의 IPv4·IPv6와 포트를 읽고 생성한다. RFC 5769의 주소와 정확한 값 경계를 검증했다.
    - [x] P55-03-b3. 로컬 UDP 후보와 검사 요청·응답을 두 ICE 에이전트에서 연결했다. 조건이 맞는 쌍에 대해서만 지명·연결을 확정한다.
      - [x] P55-03-b3-a. ICE 인증 정보와 인증된 Binding 검사 페이로드를 구현했다. 자격 증명 순서, 역할, 우선순위·지명 및 트랜잭션을 검증했다.
      - [x] P55-03-b3-b. 한 컴포넌트의 두 UDP 호스트 후보가 양방향 검사를 마친 뒤 지명되고 선택되는지 Java 6의 IPv4·IPv6 루프백에서 확인했다.
      - [x] P55-03-b3-c. 검사 재시도와 타임아웃, 오류와 닫힘에서의 상태 및 소켓 수명 검증을 추가했다.
    - [x] P55-03-b4. 후보 수집·외부 매핑과 TURN 릴레이를 적용했다. ICE 속성·Trickle, 인증, 역할 충돌, 재시작·동의·종료를 검증했다.
      - [x] P55-03-b4-a. ICE 후보의 SDP를 수집·생성·해석한다. UDP 주소·포트·우선순위, 해석이 필요한 호스트 이름, 관련 주소와 Trickle 표현을 검증했다.
      - [x] P55-03-b4-b. 호스트 후보 쌍의 역할 충돌·재시작 및 동의를 처리했다. 복수 후보와 새 세대에서 선택과 해제를 확인했다.
        - [x] P55-03-b4-b1. 이름으로 가려진 원격 호스트 후보가 먼저 보낸 인증 Binding 요청에서 피어 반사 주소를 학습해 지명했다. 검증되지 않은 요청을 무시하고 실제 UDP 경로를 선택하는지 확인했다.
        - [x] P55-03-b4-b2. 복수 후보, 역할 충돌·재시작 및 동의를 처리하고 검증했다.
          - [x] P55-03-b4-b2-a. RFC 7675의 선택 쌍 동의 요청·응답, 만료·403 철회를 처리했다. 자격 증명·트랜잭션과 4~6초 주기, 만료 이후의 전송 중단을 검증했다.
          - [x] P55-03-b4-b2-b. 복수 후보의 우선순위·역할 충돌·재시작과 세대별 경로 정리를 연결하고 검증했다.
            - [x] P55-03-b4-b2-b1. 인증 487과 양쪽 동일 역할의 타이 브레이커를 처리해 단일 후보의 연결을 완성했다.
            - [x] P55-03-b4-b2-b2. 우선순위·복수 후보와 재시작 세대의 선택, 이전 경로 정리 및 미디어 복구를 검증했다.
              - [x] P55-03-b4-b2-b2-a. `IceHostChecklist`에서 같은 주소의 후보를 정리하고 시그널링 목록을 ICE 쌍 우선순위로 정렬했다. IPv4·IPv6 및 비공개 이름 표현을 검증했다.
              - [x] P55-03-b4-b2-b2-b. 주기적으로 호스트 후보 여러 개를 검사했다. 높은 후보가 응답하지 않으면 인증된 다음 후보를 선택해 DTLS의 데이터 전달·종료를 검사했다.
              - [x] P55-03-b4-b2-b2-c. 재협상에서 새 ICE 인증 정보와 세대를 교체했다. 이전 세대 작업을 해제하고 재시작 뒤 미디어와 데이터 경로를 검증했다.
                - [x] P55-03-b4-b2-b2-c1. 원격 설명의 ICE 자격 증명 변경을 인식하고 새 호스트 전송 세대를 만들 수 있는 기반을 확인했다.
                - [x] P55-03-b4-b2-b2-c2. 문서 시그널링의 로컬·원격 재시작과 취소·롤백에서 전송 세대 소유권을 연결했다.
                - [x] P55-03-b4-b2-b2-c3. 공개 피어의 `restartIce()`와 `createOffer({iceRestart:true})`에서 자격 증명 변경·경로 종료와 재시작 뒤 재생을 검증했다.
      - [x] P55-03-b4-c. STUN 외부 매핑과 TURN 릴레이를 서로 다른 전송 경로로 연계했다. 관련 인증, 유효 기간 및 실패 대체를 검증했다.
        - [x] P55-03-b4-c1. RFC 8489 Binding으로 호스트 후보 소켓의 외부 주소를 수집하고 SDP의 서버 반사 후보로 사용했다.
          - [x] P55-03-b4-c1-a. `StunBinding`에서 인증 없는 Binding 요청을 작성하고 서버 끝점·트랜잭션과 일치하는 응답을 해석했다. IPv4·IPv6 주소, 손상된 지문, 일치하지 않는 응답, 오류를 검증했다.
          - [x] P55-03-b4-c1-b. `IceHostConnection`의 후보 UDP 소켓에서 Binding을 재전송했다. 다른 출처 거부, 기한 뒤 호스트 후보 검사, 종료 시 수신·포트 해제를 검증했다.
          - [x] P55-03-b4-c1-c. 설정된 STUN 서버에서 수집한 서버 반사 후보를 비동기 시그널링에 추가했다. 중복 제거, 호스트 후보 대체, 주소 변환 뒤 선택된 외부 후보의 응용 데이터 전달을 검증했다.
            - [x] P55-03-b4-c1-c1. 서버 반사 후보를 SDP에서 생성·수락하고, 인증 검사로 알아낸 피어 반사 매핑을 사용했다. UDP 주소 변환을 재현해 DTLS 응용 데이터가 통과하는지 확인했다.
            - [x] P55-03-b4-c1-c2. 문서의 STUN 서버 목록을 처리하고 후보 소켓 수집을 작업 체인에 연결했다. 여러 서버·시간 초과·재시작에서 후보가 유효한 세대에 포함되는지 검증했다.
              - [x] P55-03-b4-c1-c2-a. `StunServer`에서 RFC 7064 STUN URI를 네트워크 조회 없이 읽는다. 기본 포트, 숫자 IPv6, 중복 서버와 지원하지 않는 URI를 검증했다.
              - [x] P55-03-b4-c1-c2-b. 후보 세대별 작업과 문서의 `iceServers`를 연결하고, 후보 포함·중복 제거·실패 대체 및 종료·재시작을 검증했다.
        - [x] P55-03-b4-c2. RFC 8656 TURN의 할당·장기 인증, 권한·전송과 갱신·해제를 구현했다. 로컬 TURN 서버 경유 양방향 DTLS, 자격 증명 거부 및 릴레이 만료를 검증했다.
          - [x] P55-03-b4-c2-a. `TurnWire`에서 UDP Allocate·Refresh·CreatePermission과 Send·Data 속성의 전송 형식을 구현했다. 정확한 바이트, IPv4·IPv6, 잘린 속성 및 유효 기간을 검증했다.
          - [x] P55-03-b4-c2-b. TURN 서버의 401·438, realm·nonce와 장기 인증을 처리했다. 공식 STUN HMAC 벡터와 로컬 서버의 인증·오류 및 재전송을 검증했다.
            - [x] P55-03-b4-c2-b1. STUN SHA-256 무결성을 작성하고 검사한다. RFC 8489 정오표 6268의 정정 벡터와 무결성 뒤 필드·손상을 검증했다.
            - [x] P55-03-b4-c2-b2. 장기 인증의 realm, nonce, 사용자 이름·해시와 비밀번호 알고리즘을 처리하고 초기 도전·nonce 갱신·알고리즘 내림 방어를 검증했다.
              - [x] P55-03-b4-c2-b2-a. `TurnAuthentication`에서 ASCII 자격 증명과 서버 도전을 연결했다. 기존 MD5/HMAC-SHA1과 SHA-256, USERHASH·도전 반복 제한을 검증했다.
              - [x] P55-03-b4-c2-b2-b. 장기 인증 문자열의 RFC 8265 전처리 및 UTF-8 계약을 구현하고 다국어 벡터·위반 입력을 검증했다.
            - [x] P55-03-b4-c2-b3. 인증 요청을 로컬 TURN UDP 서버와 교환했다. 같은 트랜잭션의 재전송, nonce 변경에 따른 새 트랜잭션, 거부 후 상태를 검증했다.
          - [x] P55-03-b4-c2-c. 할당 수명과 권한 갱신, 릴레이 패킷 송수신 및 종료를 연결했다. 만료 뒤 데이터 거부와 종료 갱신 요청을 확인했다.
            - [x] P55-03-b4-c2-c1. `TurnAllocation`에 인증 Allocate와 수명 갱신·만료·삭제를 연결했다. 서명 범위, 서버의 실제 수명, 0초 삭제와 갱신에 실패한 할당을 검증했다.
            - [x] P55-03-b4-c2-c2. 피어 IP별 권한과 Send·Data 소켓 연계를 추가했다. 권한 전후 데이터 전달, 잘못된 출처 거부, 갱신·만료와 종료를 검증했다.
              - [x] P55-03-b4-c2-c2-a. 한 할당에서 주소별 권한을 생성하고 갱신한다. 인증된 성공 응답을 받기 전이나 기한이 끝난 뒤에는 Send·Data를 받지 않는지 검증했다.
              - [x] P55-03-b4-c2-c2-b. 로컬 UDP의 TURN 클라이언트·서버·피어에서 초기 할당·권한·양방향 데이터·삭제를 검증했다. 서버의 제어와 릴레이 소켓을 구분한다.
          - [x] P55-03-b4-c2-d. 릴레이 후보를 ICE 후보 쌍과 연결하고, 직접 경로 실패의 대체와 릴레이에서의 실제 DTLS 양방향 전송을 검증했다.
        - [x] P55-03-b4-c3. 공개 피어 설정·Trickle을 외부 경로까지 연결했다. 서버 목록, 릴레이 전용 정책, 후보·수집 완료 이벤트와 세대 구분을 검증했다.
          - [x] P55-03-b4-c3a. RFC 7065의 UDP TURN URI를 DNS 조회 없이 해석한다. 기본·명시 포트, `?transport=udp`, 호스트·숫자 IPv6, 잘못된 URI와 TCP/TLS 미지원 구분을 `TurnServer`와 `TurnServerTest`로 검증했다.
          - [x] P55-03-b4-c3b. 공개 ICE 서버 사전의 TURN URI·자격 증명과 릴레이 전용 정책을 후보 수집·재시작에 연결했다. 여러 서버 실패 대체, 인증 거부, 직접 후보 비노출·직접 전송 차단 및 소켓 수명을 로컬 TURN 서버로 검증했다.
            - [x] P55-03-b4-c3b1. `RtcHostTransport`와 수집 작업에서 설정한 UDP TURN 서버를 순서대로 시도한다. 거부한 서버의 다음 끝점에서 인증 할당을 수집하고 새 ICE 세대와 종료에서 소켓을 분리하는지 Java 6의 로컬 TURN 서버로 검증했다.
            - [x] P55-03-b4-c3b2. `IceHostConnection`과 SDP가 릴레이 전용 정책에서 직접 후보와 패킷을 배제한다. 직접·릴레이의 별도 UDP 경로 및 할당 실패 상태를 검증했다.
            - [x] P55-03-b4-c3b3. `RtcPeerConnectionApi`에서 TURN URI·사용자 이름·비밀번호와 정책을 검증해 전송에 적용했다. 문서의 공개 구성, 수집·재시작과 닫힘을 로컬 피어로 검증했다.
          - [x] P55-03-b4-c3c. 공개 후보 추가와 후보·수집 완료 이벤트를 문서 작업 및 ICE 세대에 연결했다. 순서·중복·닫힘·재시작의 늦은 결과를 Java 피어와 독립 브라우저에서 검증했다.
            - [x] P55-03-b4-c3c1. `RtcIceCandidateApi`에서 후보 초기화·파생 속성과 `toJSON`을 연결했다. 원문, 구문 오류·빈 값, 필수 미디어 식별자 및 읽기 전용 속성을 Java 6 문서 시험으로 검증했다.
            - [x] P55-03-b4-c3c2. `RTCPeerConnectionIceEvent`와 공개 피어에서 후보·수집 완료를 문서 작업으로 전달한다. 로컬 묶음·세대마다 한 번만 전달하며 재시작·롤백·닫힘 경우를 검증했다.
              - [x] P55-03-b4-c3c2a. `RtcIceCandidateEventApi`가 읽기 전용 후보·URL과 Event 초기화 플래그를 지원하는 공개 이벤트 생성자를 제공한다. 브랜드와 null, 사용자 디스패치, 잘못된 사전을 검증했다.
              - [x] P55-03-b4-c3c2b. 적용한 로컬 SDP의 후보·수집 완료 이벤트를 문서 작업과 연결했다. 후보 순서와 세대 구분, 중복과 폐기를 검증했다.
            - [x] P55-03-b4-c3c3. `addIceCandidate`를 시그널링 작업과 동작 중인 ICE 체크리스트에 연결했다. 미디어·자격 증명, 중복과 완료, 뒤늦은 세대 통지와 독립 브라우저 상호 운용을 검증했다.
              - [x] P55-03-b4-c3c3a. 원격 SDP에 미디어·사용자 이름 조각에 맞는 후보와 완료 표시를 반영한다. 잘못된 식별자, 중복, 새 세대 후 지연 후보 및 롤백을 Java 6 시그널링 시험으로 검증했다.
              - [x] P55-03-b4-c3c3b. 공개 `addIceCandidate`의 사전·프라미스와 동작 중인 UDP 체크리스트 업데이트를 연결했다. 후보 없는 SDP 이후의 연결, 복수 후보의 뒤늦은 도착과 양방향 교환을 검증했다.
                - [x] P55-03-b4-c3c3b1. 후보가 비어 있는 Trickle 설명에서 ICE 검사를 열고 실행 중인 세대에 늦은 후보를 추가한다. Java 6 UDP·DTLS 시험으로 초기 후보 없음, 완료, 중복과 양방향 데이터 경로를 확인했다.
                - [x] P55-03-b4-c3c3b2. 문서의 공개 `addIceCandidate`를 작업 체인과 UDP 검사에 연결했다. JavaScript에서 후보와 완료를 보내고 프라미스 오류와 데이터 채널을 검증했다.
              - [x] P55-03-b4-c3c3c. 독립 브라우저와 Trickle 완료·세대 변경·릴레이 상호 운용을 확인했다. 릴레이 검증은 동일 호스트의 숫자 원격 후보를 사용했다.
                - [x] P55-03-b4-c3c3c1. uicheck의 루프백 페이지에서 후보 없는 SDP와 별도 후보·완료 메시지를 교환하고 Java 6 Swing과 Chromium 데이터 채널을 검증했다.
                - [x] P55-03-b4-c3c3c2. 독립 브라우저의 ICE 재시작 뒤 새 후보와 늦은 세대 거부를 검증했다.
                - [x] P55-03-b4-c3c3c3. 독립 브라우저·로컬 TURN 서버의 릴레이 전용 검사에서 숫자 원격 후보를 사용해 양방향 데이터를 검증했다. mDNS 이름만 제시하는 상대의 릴레이 전용 연결 제약은 기능 표에 기록했다.
  - [x] P55-03-c. 선택 UDP 경로에 DTLS 핸드셰이크 및 SDP 지문 확인을 연결했다. 상호 인증, 데이터그램 재전송, 상태 전환, 인증 실패와 종료를 검증했다.
    - [x] P55-03-c1. 선택 TLS 모듈에 DTLS 레코드와 핸드셰이크 조각을 구현했다. 레코드 순서·경계와 조각의 재정렬, 중복·누락을 검증했다.
      - [x] P55-03-c1-a. DTLS 레코드의 메시지 유형, 버전, 에포크, 48비트 순번, 데이터그램 내 레코드 경계를 Java 6에서 검증했다.
      - [x] P55-03-c1-b. 핸드셰이크 메시지별 분할·재조립에서 순번과 서로 겹치는 조각을 검증했다.
    - [x] P55-03-c2. DTLS 로컬 인증서·지문과 키 교환, 암호화 레코드·재전송·재생 방어를 연결했다.
      - [x] P55-03-c2-a. DTLS AES-128-GCM 보호 레코드와 64개 순번 재생 창을 적용했다. 독립 암호 출력·역순, 중복, 변조와 키 정리를 확인했다.
      - [x] P55-03-c2-b. 임시 DTLS 인증서와 SHA-256 SDP 지문, 서명과 공개 키를 연결했다. 다른 인증서·지문의 거부와 인증서 기한을 검증했다.
      - [x] P55-03-c2-c. DTLS 양쪽 핸드셰이크에서 키를 교환하고 Finished를 검증했다. 수신 조각과 재전송, 타이머·쿠키 및 오류·종료를 확인했다.
        - [x] P55-03-c2-c1. DTLS 핸드셰이크 해시와 확장 마스터 비밀, 역할별 키·IV·Finished 파생을 구현했다. 독립 PRF 출력과 서로 다른 방향의 데이터를 대조했다.
        - [x] P55-03-c2-c2. DTLS ClientHello·ServerHello, 인증서와 ECDHE 서명을 교환하고 양쪽 Finished·경보를 검증했다.
          - [x] P55-03-c2-c2-a. DTLS 1.2 WebRTC 프로파일의 Hello 확장·인증서·P-256 키 교환·서명 구조를 쓰고 검증했다.
          - [x] P55-03-c2-c2-b. 두 피어의 핸드셰이크 상태를 연결하고 서로의 서명과 Finished를 검증했다.
        - [x] P55-03-c2-c3. 핸드셰이크 비행의 쿠키와 재전송·타임아웃·조각 손실, 독립 WebRTC 피어 상호 운용을 검증했다.
          - [x] P55-03-c2-c3-a. HelloVerifyRequest 쿠키를 교환한다. 초기 기록을 해시에서 제외하고 재시도 뒤 지문·키 인증이 성공하는지 검증했다.
          - [x] P55-03-c2-c3-b. 핸드셰이크 비행 재전송에서 메시지 순번은 유지하고 새 레코드 순번을 사용한다. 유실과 중복·정규 종료를 검증했다.
          - [x] P55-03-c2-c3-c. 타이머를 실제 선택 UDP 경로에 연결하고 독립 OpenSSL·Chromium 피어와의 상호 운용을 검증했다.
            - [x] P55-03-c2-c3-c1. DTLS 데이터그램 API와 증가 재전송 타이머를 구현했다. 실제 루프백 소켓 및 독립 OpenSSL DTLS 1.2에서 상호 인증과 응용 데이터 왕복을 확인했다.
            - [x] P55-03-c2-c3-c2. 브라우저 피어의 ICE가 선택한 소켓에 DTLS 데이터그램 처리를 연결했다. 인증 실패, 보호 종료와 소켓 해제를 검증했다. 문서 폐기와 프로토콜 타임아웃은 기존 문서·DTLS 시험 경로에서 확인했다.
    - [x] P55-03-c3. 검증한 후보 경로에 보안 전송과 SDP 원격 인증서 지문을 연계했다. SRTP 협상 및 키 파생을 DTLS 계층에서 검증했다.
      - [x] P55-03-c3-a. 선택 ICE 경로의 DTLS에서 SDP 지문을 검증하고 양방향 보호 데이터그램을 교환했다.
      - [x] P55-03-c3-b. DTLS의 `use_srtp`를 협상하고 인증 완료 뒤 SRTP 방향별 키·salt를 내보낸다.
  - [x] P55-03-d. SCTP의 데이터 전송과 DCEP 채널 설정을 연결했다. 문자열·바이너리, 버퍼와 메시지 경계, 제한·종료, 독립 브라우저와 호환성을 확인했다.
    - [x] P55-03-d1. `net.rtc.sctp`에 RFC 9260 프레이밍과 기본 청크를 구현했다.
      - [x] P55-03-d1-a. `SctpPacket`의 공통 헤더, CRC32C와 청크 프레이밍을 구현했다. 독립 바이트 벡터, 여러 청크와 패딩, 길이 오류와 잘린 입력을 검증했다.
      - [x] P55-03-d1-b. INIT/INIT ACK의 필수 값과 TLV, COOKIE ECHO/ACK, DATA, SACK의 의미를 읽고 쓴다. 선택 항목과 유효 범위, 경계 순번과 불완전한 입력을 검증했다.
        - [x] P55-03-d1-b1. `SctpInit`에서 고정 필드, 매개변수 패딩과 상태 쿠키를 처리했다. 동일 쿠키 바이트를 담은 COOKIE ECHO와 빈 COOKIE ACK를 확인했다.
        - [x] P55-03-d1-b2. `SctpData`와 `SctpSack`에서 TSN·스트림·조각과 수신 창·간격을 처리한다. 32비트 순번 경계, 잘린 값과 잘못된 간격을 검사했다.
    - [x] P55-03-d2. 단일 DTLS 경로의 SCTP 연결 상태를 구현한다. 양쪽 초기화·쿠키 교환, 재전송, 종료, 잘못된 태그와 동시 시작을 제어 시계에서 검증한다.
      - [x] P55-03-d2-a. 연결 초기화, 태그·쿠키와 종료 수명주기를 구현하고 검증했다.
        - [x] P55-03-d2-a1. `SctpStateCookie`가 양쪽 포트·태그·초기 순번·수신 윈도·스트림 수를 인증한다. 발급 시간, 변조, 다른 연결과 키를 검증했다.
        - [x] P55-03-d2-a2. SCTP 연결 시작과 양쪽 상태, INIT·COOKIE ECHO 유실과 중복, 잘못된 태그·타임아웃과 동시 시작을 검증했다.
        - [x] P55-03-d2-a3. SHUTDOWN·SHUTDOWN ACK·SHUTDOWN COMPLETE, 상대 ABORT 및 상위 전송 종료를 확인했다.
      - [x] P55-03-d2-b. DATA 조각 재조립, SACK·재전송과 수신 창을 구현하고 검증했다.
        - [x] P55-03-d2-b1. `SctpReceiver`가 수신 TSN과 창을 유지해 유실·중복·재정렬을 SACK에 반영한다. 조각을 완성된 메시지로 복구하며 순번 랩과 버퍼·메시지 한도를 검사했다.
        - [x] P55-03-d2-b2. `SctpSender`가 DATA를 경로 크기에 맞춰 나누고 누적·간격 확인 응답과 손실 타임아웃을 처리한다. 재전송과 수신 윈도를 시험했다.
        - [x] P55-03-d2-b3. 양쪽 상태를 연관에 연결해 유실·중복·조각과 종료 전 미확인 데이터 처리를 검증했다.
      - [x] P55-03-d2-c. 스트림 순서와 부분 신뢰 전송·스트림 재설정, 송신 흐름·혼잡과 메시지 크기 제한을 검증한다.
        - [x] P55-03-d2-c1. RFC 6525의 RE-CONFIG와 OUTGOING SSN RESET REQUEST·RE-CONFIGURATION RESPONSE를 읽고 쓴다. 물리 길이, 32비트 순번과 TLV 패딩, 요청·응답 번들을 검사했다.
        - [x] P55-03-d2-c2. 협상한 RE-CONFIG를 송수신 상태에 적용했다. 양방향 재설정과 중복·재전송, 조각 수신 뒤의 닫힘 및 ID 재사용을 검증했다.
          - [x] P55-03-d2-c2-a. `SctpStreamResets`가 시계·순번으로 요청·응답을 추적한다. 마지막 TSN을 수신하기 전에는 재설정을 보류하고 타임아웃과 중복을 검증했다.
          - [x] P55-03-d2-c2-b. INIT과 쿠키에 확장 협상을 적용하고 선택 DTLS 경로의 양방향 재설정과 채널 닫힘·ID 재할당을 검증했다.
        - [x] P55-03-d2-c3. 스트림별 전달, 부분 신뢰·FORWARD TSN과 동적 송신 혼잡·MTU 조절을 적용하고 대응 옵션을 검증한다.
          - [x] P55-03-d2-c3a. RFC 3758의 FORWARD TSN 청크를 Java 6에서 읽고 쓴다. 전체 바이트와 unsigned TSN·스트림·SSN 및 잘못된 길이를 `SctpForwardTsn`과 집중 시험으로 검증했다.
          - [x] P55-03-d2-c3b. 수신기가 TSN 간격과 스트림 순서를 분리하고 FORWARD TSN으로 생략 구간을 처리한다. 조각 유실, 다른 스트림·비순차 메시지, SSN 랩과 윈도·중복을 검증했다.
            - [x] P55-03-d2-c3b1. 완성 메시지를 스트림의 순차 또는 비순차 규칙대로 전달하고 RE-CONFIG 수신 재설정과 윈도 회계를 검증했다. 교차 SSN, 비순차 메시지, 기존 스트림 ID 재개설을 확인했다.
            - [x] P55-03-d2-c3b2. TSN 간격에서 받은 별도 메시지를 다른 스트림으로 먼저 전달하고 SACK·중복 회계를 유지했다. 누락 TSN 양쪽 조각 및 제한 윈도를 검증했다.
            - [x] P55-03-d2-c3b3. 수신 FORWARD TSN으로 단절한 조각과 필요한 스트림 순번만 건너뛴다. 수신 구간·SSN 랩·중복과 영향 없는 스트림의 전달을 검증했다.
          - [x] P55-03-d2-c3c. 송신기가 메시지별 만료·재전송 한도와 누적 확인 순서를 적용한다. 포기한 모든 조각, 신뢰 메시지의 보호, FORWARD TSN 응답 유실과 스트림 재설정을 제어 시계에서 검증했다.
            - [x] P55-03-d2-c3c1. 송신기의 메시지별 정책·포기·전달 청크 재전송을 제어 시계에서 검증했다. 유실된 조각, 미전송 조각, 앞선 신뢰 DATA, TSN 랩과 미확인 전달 청크를 확인했다.
            - [x] P55-03-d2-c3c2. P55-03-d2-c3d의 연관 시험에서 FORWARD TSN 이후의 스트림 재설정과 종료를 검증했다.
          - [x] P55-03-d2-c3d. INIT·쿠키에서 FORWARD TSN 지원을 일치시키고 DTLS 위의 양쪽 연관에 연결했다. 기능 없는 피어와 부분 신뢰 매개변수의 수락·거부를 검증했다.
          - [x] P55-03-d2-c3e. 송신 혼잡 윈도·재전송 타이머와 보호 경로 MTU를 갱신한다. 혼잡·손실과 경로 크기 변화에서 보낸 바이트·프래그먼트를 검증한다.
            - [x] P55-03-d2-c3e1. SCTP 혼잡 윈도·회피·RTT 재전송 상태를 제어 시계에서 검증했다. 채운 윈도의 확인, 유실, 지연 샘플과 재전송을 확인했다.
            - [x] P55-03-d2-c3e2. 송신기와 연관이 혼잡 상태 및 서로 다른 SACK의 누락 보고를 사용한다. 제한된 최초 송신, 빠른 재전송, 재전송 한도와 무관한 신뢰 데이터 및 회복을 검증했다.
            - [x] P55-03-d2-c3e3. DTLS 경로에 SCTP 크기 탐색과 새 DATA 조각 크기 갱신을 연결한다. 탐색 손실·크기 상향과 하향, 보호 데이터그램과 기존 메시지의 전달을 검증한다.
              - [x] P55-03-d2-c3e3a. RFC 8899의 HEARTBEAT·PAD로 정확한 SCTP 데이터그램 크기를 검사한다. 일치한 응답, 가짜·지연 응답과 탐색 유실, 크기 상향·하향을 제어 시계에서 검증했다.
              - [x] P55-03-d2-c3e3b. 선택 DTLS 연관에 탐색을 연결하고 새 DATA 조각 크기를 적용한다. 보호 경로의 탐색·메시지 왕복과 시험 경로 크기 변화에 따른 조각 길이를 검증한다.
    - [x] P55-03-d3. 선택 ICE·DTLS 경로에 SCTP와 DCEP를 연결한 뒤 `RTCDataChannel`과 피어의 문서 이벤트를 적용한다. 채널 ID·옵션, 문자열과 바이너리, 버퍼 증가·감소와 문서 종료를 검증한다.
      - [x] P55-03-d3-a. `DcepMessage`가 OPEN·ACK, 지원 채널 유형과 텍스트·바이너리 PPID를 읽고 쓴다. UTF-8 바이트 길이·빈 메시지·잘못된 데이터와 부분 신뢰 매개변수를 검증했다.
      - [x] P55-03-d3-b. DTLS 역할에 따른 SCTP 스트림 ID, DCEP 개설과 확인을 전송에 연결했다. 메시지 경계·버퍼·종료 및 영상 미포함 구성을 두 Java 6 피어로 검증했다.
        - [x] P55-03-d3-b1. `RtcDataTransport`가 협상한 포트·최대 크기·DTLS 역할을 적용해 인증된 두 로컬 경로에서 SCTP 사용자 데이터를 교환했다.
        - [x] P55-03-d3-b2. 스트림에 DCEP 개설·확인과 채널 상태를 연동했다. 역할별 ID, 로컬·원격 개설, 문자열·바이너리, 버퍼와 채널 종료를 검사했다.
          - [x] P55-03-d3-b2-a. 실제 SCTP 전송의 양쪽 DCEP 개설·확인과 역할별 스트림 번호를 연결했다. 문자열·바이너리 및 경로 종료를 검증했다.
          - [x] P55-03-d3-b2-b. 대기 바이트 집계와 유한 채널 큐, 스트림 리셋으로 개별 채널을 종료하는 상태를 연결하고 검증했다.
      - [x] P55-03-d3-c. 공개 `createDataChannel`, `RTCDataChannel`과 신뢰 이벤트, 송신 버퍼·문자열·이진·닫힘을 기존 문서 작업에 연결한다.
        - [x] P55-03-d3-c1. 신뢰 전송 `RTCDataChannel`의 공개 메서드, 상태·옵션, datachannel·메시지·버퍼·닫힘과 양방향 문자열·Blob·BufferSource를 Java 6 문서에서 검증했다.
        - [x] P55-03-d3-c2. SCTP 부분 신뢰 구현을 연결해 `maxPacketLifeTime`·`maxRetransmits`의 검증, 조회와 송수신을 확인했다.
    - [x] P55-03-d4. Java 6 피어와 독립 브라우저에서 협상·송수신·닫힘을 검증했다. 비디오 모듈 없이 유실·재정렬·재전송 및 서로 다른 최대 메시지 크기를 확인했다.
      - [x] P55-03-d4-a. 독립 Chromium과 공개 채널의 제안·응답, DCEP 개설과 문자열·이진 메시지 및 닫힘을 선택 비디오 없이 검증했다.
      - [x] P55-03-d4-b. 독립 피어의 부분 신뢰·수신 한도 및 유실·재정렬 조건을 검증했다.
        - [x] P55-03-d4-b1. uicheck의 독립 Chromium 피어와 재전송 횟수 및 수명 한도를 DCEP로 교환하고 양방향 송수신·닫힘을 확인했다. 서로 다른 SDP 수신 한도를 넘는 송신을 양쪽 스크립트에서 거부했다.
        - [x] P55-03-d4-b2. uicheck의 두 로컬 끝점 사이에서 정해진 DTLS 데이터그램을 유실·재정렬했다. 재전송 제한 메시지의 포기, 후속 전달과 재정렬한 순차 데이터의 전달 순서를 확인했다.
- [x] P55-04. RTP/RTCP, SRTP와 [RFC 7741](https://www.rfc-editor.org/rfc/rfc7741)의 VP8 프레임 조립을 P54에 연결했다. 선택 모듈 활성 시 수신 트랙을 Swing의 `video.srcObject`로 표시하고 재정렬·손실·재연결과 데스크톱 모듈 연계를 검증했다.
  - [x] P55-04-a. RTP 헤더와 VP8 페이로드 서술자를 읽고 패킷 순서·타임스탬프에 따라 VP8 프레임을 조립한다. 시작과 마커, 재정렬·중복·유실과 순번 넘김을 검증했다.
    - [x] P55-04-a1. RTP 헤더·확장·패딩과 VP8 페이로드의 PictureID·계층·키 인덱스·파티션 표시를 검증했다.
    - [x] P55-04-a2. VP8 압축 프레임을 RTP 순번·타임스탬프로 재조립한다. 참조 영상 패킷의 바이트 동일성, 유실·중복·재정렬을 검증했다.
  - [x] P55-04-b. DTLS-SRTP에서 받은 키로 RTP/RTCP 인증·보호와 재생 창을 연결하고 RTCP 키 프레임 요청과 수신 수명주기를 검증했다.
    - [x] P55-04-b1. AES-CM/HMAC-SHA1-80 SRTP의 키 파생, RTP 순번·ROC와 인증 후 재생 창을 구현했다. RFC 3711의 벡터와 패킷 왕복·중복·변조를 확인했다.
    - [x] P55-04-b2. SRTCP 패킷 보호와 RTCP PLI 생성·해석을 구현했다. 손실 이후 인증된 키 프레임 요청을 확인했다.
    - [x] P55-04-b3. 선택 UDP 소켓에 SRTP·SRTCP를 연결하고 VP8 조각과 RTCP의 수신·정리 수명주기를 검증했다.
      - [x] P55-04-b3-a. 브라우저의 선택 DTLS 경로에서 미디어 프로파일과 키 내보내기를 연결했다. 실제 ICE 소켓의 클라이언트·서버 송수신 키의 대응과 데이터 전용 연결의 미디어 키 미제공을 검증했다.
      - [x] P55-04-b3-b. 선택 미디어의 보호 RTP·RTCP를 ICE 소켓에서 분리했다. VP8 화면 손실에 따른 인증 PLI와 복구, 수신 버퍼 한도 및 소켓과 키 종료를 검증했다.
      - [x] P55-04-b3-c. SDP의 VP8 페이로드 유형·방향·RTCP 다중화와 피드백을 검증하고 독립 영상 섹션의 ICE/DTLS 설정을 적용했다. 활성 영상·거절한 영상·데이터 전용 설명의 분리 동작을 확인했다.
        - [x] P55-04-b3-c1. SDP가 허용하는 VP8 매핑과 방향, RTCP 피드백과 선택적 SSRC를 읽는다. 활성·거절·미지원·잘못된 섹션과 제안·응답 방향 호환성을 확인했다.
        - [x] P55-04-b3-c2. 영상 제안·응답을 생성하고 공통 ICE/DTLS 설정을 적용했다. 실제 SDP와 선택 UDP 소켓으로 보호 VP8을 전달했다.
          - [x] P55-04-b3-c2-a. ICE·DTLS 전송 속성 읽기·쓰기를 미디어 형식과 분리하고 기존 데이터 SDP를 회귀 검증했다.
          - [x] P55-04-b3-c2-b. 로컬 영상 제안·응답, 방향과 피드백 선택 및 실제 UDP 전송을 검증했다.
  - [x] P55-04-c. 선택 비디오 공급자의 VP8 압축 프레임 입력, MediaStream 트랙과 `video.srcObject` 및 데스크톱 모듈 선택을 연결하고 검증했다.
    - [x] P55-04-c1. 선택 비디오 공급자가 컨테이너 없이 완전한 VP8 프레임을 복호한다. 실제 키·인터 프레임, 단절과 키 프레임 복구, 닫힘 및 파일 재생 회귀를 확인했다.
    - [x] P55-04-c2. 보호 RTP 수신의 디코딩 작업과 화면 수명주기를 연결했다. 손실 이후 복구, 복호 작업 종료와 화면 해제를 검사했다.
    - [x] P55-04-c3. MediaStream 트랙을 `video.srcObject`에 연결해 Swing에서 표시하고 모듈 토글 및 데스크톱 배포를 검증했다.
      - [x] P55-04-c3-a. 수신 영상의 MediaStreamTrack·MediaStream 상태와 JS 이벤트를 연결했다. 종료, 여러 트랙 조작과 뷰 수명주기를 확인했다.
        - [x] P55-04-c3-a1. Window의 MediaStream 구성원·복제와 MediaStreamTrack 상태를 구현했다. 독립 배열, 중복 방지, 활성·정지와 반복자 오류를 검증했다.
        - [x] P55-04-c3-a2. 실제 피어 수신 트랙의 스냅샷을 문서 작업으로 전달하고 신뢰 unmute·ended의 수명주기를 검증했다.
      - [x] P55-04-c3-b. `video.srcObject`의 읽기·설정, 재생·일시정지, URL 소스 전환을 연결하고 Swing의 실시간 이미지 표시를 검증했다.
      - [x] P55-04-c3-c. 데스크톱 앱에 선택 배포와 사용자 제어를 제공하고 모듈 유무 및 독립 브라우저와의 영상 상호 운용을 검증했다.
        - [x] P55-04-c3-c1. 비디오 모듈의 데스크톱 선택 배포, 설정 저장과 탭·팝업 적용을 검증했다.
        - [x] P55-04-c3-c2. 공개 피어로 영상 제안·응답을 교환하고 수신 화면, 종료와 모듈 비활성 동작을 검증했다.
          - [x] P55-04-c3-c2-a. 문서 시그널링에서 영상 SDP와 협상 방향을 상태 확정 전에 검증하고 수신 전용 로컬 제안·응답 및 트랙 전달을 연결했다.
          - [x] P55-04-c3-c2-b. 공개 `RTCPeerConnection`의 VP8 수신 제안·응답, 설명 조회·종료, 수신 트랙 이벤트와 모듈 비활성 동작을 검증했다.
          - [x] P55-04-c3-c2-c. 독립 Chromium과 영상 제안·응답 및 보호 VP8을 교환하고 Java 6 Swing 컴포넌트에 그려진 색상 패턴을 확인했다.
- [ ] P55-05. 로컬 영상·오디오 입력 권한, 지원하는 캡처 방식, 코덱 인코딩·전송을 검증한다. 수신 재생과 양방향 전송의 상태를 기록하고, [RFC 7742 §5](https://www.rfc-editor.org/rfc/rfc7742#section-5)의 필수 코덱과 브라우저 간 호환을 확인한다.
  - [x] P55-05-a. 활성 문서와 보안 컨텍스트, 임베딩 정책 및 호스트 권한의 캡처 경계를 구현했다. 장치 요청이 명시적으로 허용된 뒤에만 사용자 소스를 열고, 권한 거부·장치 없음·탐색 취소를 검증했다.
    - [x] P55-05-a1. Swing 호스트가 문서 오리진·미디어 종류에 따라 소스 접근 권한을 결정할 수 있게 하고, 기본 거부·오리진 분리 및 폐기 후 재사용 차단을 검증했다.
    - [x] P55-05-a2. 문서의 `navigator.mediaDevices.getUserMedia`를 권한과 MediaStream 수명주기에 연결했다. 장치 없음과 요청 취소를 포함해 공개 Promise 결과를 검증했다.
      - [x] P55-05-a2a. 캡처 권한 정책을 최종 응답의 헤더와 iframe의 선언으로 상속했다. 카메라·마이크 독립 제어, 기본 동일 오리진, 불투명 프레임 및 허용된 원격 프레임을 확인했다.
      - [x] P55-05-a2b. 보안 컨텍스트에서 getUserMedia를 설치하고 권한 거부·요청 형식·활성 문서·장치 없음의 Promise 결과를 검증했다.
      - [x] P55-05-a2c. 승인한 미디어 입력을 비동기로 열어 MediaStream에 적용했다. 도중 실패·탐색·복제·정지의 자원 해제를 검증했다.
  - [ ] P55-05-b. Java Sound 마이크와 Swing 호스트가 제공하는 영상 소스의 열기·샘플 수신·닫힘을 검증한다. 시험에는 합성 입력과 사용 가능한 장치를 사용한다.
    - [x] P55-05-b1. Java Sound 마이크 및 독립 입력 공급자 계약을 구현하고 합성 PCM·프레임의 동작과 해제를 JRE 6에 검증했다.
    - [ ] P55-05-b2. JRE 6에서 실제로 제공되는 캡처 장치를 확인하고 사용할 수 있는 마이크의 샘플·닫힘을 검증한다. 호스트 영상 입력은 합성 공급자로 검증했다. 2026-12-16 사용자 지시에 따라 현재 환경에서는 실제 마이크 읽기·닫힘 검증을 생략한다. [장치 제약과 검증](docs/progress/webrtc.md#p55-05-b2-실제-입력-장치)
  - [x] P55-05-c. G.711 및 선택 VP8 인코더를 RTP·SRTP 송수신과 연결했다. 협상과 송수신·재생·수명, 독립 브라우저 왕복을 검증하고 RFC 7742와 구현 범위를 대조했다.
    - [x] P55-05-c1. G.711 PCMU·PCMA 및 RTP의 압축 샘플을 RFC 7874·3551과 대조했다. 보호 연결과 수신 재생을 검증했고 Chromium과 두 코덱으로 각각 왕복했다.
      - [x] P55-05-c1a. 8000Hz 모노 G.711 및 기본 RTP 데이터그램을 검증했다. 독립 인코더 바이트, 음수·양수·포화 및 부호 없는 RTP 필드 경계를 확인했다.
      - [x] P55-05-c1b. G.711 오디오 SDP와 DTLS-SRTP 송수신·타임스탬프를 연결했다.
        - [x] P55-05-c1b1. 고정·동적 G.711 매핑과 오디오 우선순위·방향·SSRC를 SDP에 연결했다. 유효·거부 응답과 타 형식 회귀를 확인했다.
        - [x] P55-05-c1b2. 선택한 UDP 경로의 DTLS-SRTP에 G.711을 연결했다. 보호 왕복, 타임스탬프 경계, 위조·재생 방어와 정리를 확인했다.
      - [x] P55-05-c1c. 승인한 PCM 입력을 공개 오디오 트랙으로 보냈고 수신 오디오를 재생했다. 독립 피어의 왕복과 정지를 검증했다.
        - [x] P55-05-c1c1. Java Sound PCM을 8000Hz 모노 RTP 오디오 블록으로 변환했다. 입력 채널·엔디언과 분할 읽기의 리샘플링 연속성을 확인했다.
        - [x] P55-05-c1c2. 실제 문서에서 오디오 트랙을 피어에 추가하고 오디오 SDP를 협상해 승인한 PCM을 보호 경로로 보냈다.
        - [x] P55-05-c1c3. 수신 트랙·오디오 요소 재생 및 피어·탐색의 정리를 연결하고 Chromium과 440·740 Hz 왕복 및 정지를 확인했다.
    - [x] P55-05-c2. 선택 모듈에서 RGB 프레임을 VP8으로 부호화하고 RTP 분할·보호를 거쳐 Chromium이 받는 것을 확인했다.
      - [x] P55-05-c2a. `Vp8BoolEncoder`에 RFC 6386 산술 파티션을 쓰고 가중 비트와 리터럴을 기존 복호기로 왕복했다.
      - [x] P55-05-c2b. 선택 모듈이 RGB 패턴과 홀수 치수를 독립 VP8 키 프레임으로 부호화했다. 자체 및 FFmpeg 복호기에서 치수와 휘도·색차를 확인했다.
      - [x] P55-05-c2c. 프레임을 RFC 7741 RTP 조각으로 나누어 SRTP로 송신했다. 수신기에서 바이트 일치, 순번 경계와 손실 후 새 키 프레임 복호를 확인했다.
      - [x] P55-05-c2d. 승인한 공개 카메라 트랙을 송신하고 Chromium의 지정 색상·비활성 검정 화면과, 양쪽 수신 재생 및 닫힘을 확인했다.
    - [x] P55-05-c3. 공개 트랙 추가·협상 및 수신 트랙 재생을 두 방향으로 조합하고 필수 코덱 및 복수 섹션의 호환 범위를 기록했다.
      - [x] P55-05-c3a. 한 오디오·한 비디오 섹션이 공통 BUNDLE 전송을 협상하도록 SDP·ICE·SRTP를 연결했다. 서로 다른 페이로드와 같은 전송 인증 정보를 쓰는 두 섹션을 수신했고 충돌·비번들 처리를 검증했다.
        - [x] P55-05-c3a1. `RtcBundleSdp`와 SDP 작성기에서 태그·BUNDLE 전용 섹션·공통 전송을 검증했다. 미지원 페이로드 또는 SSRC 충돌과 그룹 없는 응답은 함께 적용하지 않는다.
        - [x] P55-05-c3a2. 한 ICE·DTLS 연관의 G.711·VP8 양방향 패킷과 종료를 UDP로 확인했다.
      - [x] P55-05-c3b. 공개 피어에 두 종류의 트랙을 넣어 동시 송수신하고 같은 스트림으로 요소에 재생했다. Java 6 및 Chromium 사이에서 오디오·영상 출력과 닫힘을 확인했다.
      - [x] P55-05-c3c. 필수 비디오·오디오 코덱을 대조하고 다중 섹션·브라우저·선택 모듈의 검증 결과와 제한을 기능 표·계약·WebRTC 진행 문서에 기록했다.

### P56. 데스크톱 앱 배포판과 실행 스크립트

선행 작업: P31, P32-08, P34. 2026-12-13 사용자가 "목표 - 지원 기능"에 추가한 요구사항이다. 데스크톱 앱 서브프로젝트의 Windows용 zip과 Linux용 tar.gz 배포판을 만드는 bat·sh 스크립트를 개발한다. 배포판에는 실행용 bat·sh가 들어 있다. 이 실행 스크립트는 PATH에서 `java`를 찾지 못하면 `JAVA_HOME`의 Java로 실행을 시도하고, 모두 실패하면 콘솔에 Java 설치를 안내한 뒤 끝낸다.

- [x] P56-01. 배포판의 구성과 생성 방식을 `docs/progress/dist.md`에 확정했다.
  - 생성 스크립트: `desktopapp/dist.sh`(UTF-8, LF)와 `desktopapp/dist.bat`(MSWIN949, CRLF)를 둔다. 둘 다 기존 Maven 빌드 규칙(JDK 6 컴파일·시험, JDK 6을 찾지 못하면 오류)으로 실행 JAR를 만든 뒤 두 배포판을 모두 만든다. 산출물은 `desktopapp/target/dist/swingwebpanel-desktopapp-<버전>-windows.zip`과 `...-linux.tar.gz`이다.
  - 묶는 방법: 기존 `maven-assembly-plugin` 서술자에 zip·tar.gz 형식을 추가한다. sh는 파일 모드 0755와 LF로, bat는 CRLF로 넣는다. 이 방식으로 파일 모드나 인코딩을 보장할 수 없으면 `tools/`에 Java 6 묶음 도구를 만든다.
  - 내용: 최상위 디렉터리 `swingwebpanel-desktopapp-<버전>/` 아래에 실행 JAR, 실행 스크립트 `swingwebpanel.bat`·`swingwebpanel.sh`, 한국어 사용 안내, `LICENSE`, 실행 JAR에 포함된 제3자 고지(CCADB CDLA-Permissive-2.0, Unicode, HRTF 자료 등)를 둔다. 선택 비디오 모듈을 실행 JAR에 넣을지(현재 `desktop-video` 프로필)와 P62 이후 PDF 모듈을 넣는 방법도 정한다.
  - 버전 문자열은 `pom.xml`에서 읽는다.
- [x] P56-02. 배포판에 넣을 실행 스크립트를 작성하고 셸 구문, 인코딩, Java 미설치 분기를 확인했다. 압축을 푼 배포판의 검증은 P56-03에서 수행한다.
  - `swingwebpanel.bat`(MSWIN949, CRLF): 스크립트 위치(`%~dp0`)를 기준으로 JAR를 찾는다. PATH의 `java`, `%JAVA_HOME%\bin\java.exe` 순서로 시도하고, 모두 없으면 한국어·영어 안내(설치 방법, `JAVA_HOME` 설정)를 출력하고 종료 코드 1로 끝낸다. 인수(`%*`)를 전달하고 Java의 종료 코드를 돌려준다. `java`와 `javaw` 중 무엇으로 실행할지(콘솔 창 유지 여부)를 정해 기록한다.
  - `swingwebpanel.sh`(UTF-8, LF, POSIX sh): `command -v java`, 실행 가능한 `$JAVA_HOME/bin/java` 순서로 찾고, 없으면 안내를 표준 오류에 출력하고 `exit 1`한다. `$0` 기준 경로, 공백이 있는 경로, `exec`, `"$@"` 전달을 처리한다.
  - 콘솔의 코드 페이지가 다르면 한국어 안내가 깨질 수 있으므로 영어를 함께 쓴다.
- [x] P56-03. 두 압축 파일과 런처를 검증하고 사용 문서를 갱신했다. WSL을 시작할 수 없어 Git for Windows의 POSIX 셸에서 sh를 검증했으며 환경 차이를 기록했다.
  - 배포판: 항목 목록, tar 헤더의 파일 모드, 줄 끝, bat의 MSWIN949·sh의 UTF-8 인코딩(`tools/sourcecheck`), 압축을 푼 실행 JAR의 `--smoke`를 확인한다.
  - 실행 시나리오: PATH에 Java가 있는 경우, PATH에 없고 `JAVA_HOME`만 있는 경우, 둘 다 없는 경우(안내와 종료 코드), 공백·한글이 들어간 설치 경로, 인수 전달을 확인한다. bat는 Windows `cmd`에서, sh는 실제 Linux(또는 WSL)에서 확인한다. Linux 환경이 없으면 대체 환경과 그 한계를 기록한다. 외부 프로세스 실행은 시험 코드에만 둔다.
  - JRE 6u45와 더 새 JRE로 실행한다.
  - 문서: `desktopapp/README.md`·`desktopapp/AGENTS.md`, 루트 README 두 개, `docs/ARCHITECTURE.md`, 기능 표의 DESK 행, PROGRESS를 갱신한다.

### P57. 기본 컨텍스트 메뉴와 소스 보기 창

선행 작업: P31-09, P35-12. 사용자 요구: html, htm, xhtml과 텍스트 콘텐츠를 표시한 영역을 마우스 오른쪽 단추로 누르면 "소스 보기"를 고를 수 있어야 하고, 소스 보기 창은 따로 구현한다. 마우스 오른쪽 단추 이벤트를 따로 지정하지 않은 곳에만 적용한다. 이 단계의 기본 메뉴에는 P58·P62가 "다운로드" 항목을 더하며, P60의 Sources 탭은 이 단계의 원문 보기를 재사용한다.

- [x] P57-01. 계약을 `docs/API_CONTRACT.md` 5.39절에 확정했다.
  - 표시 조건(사용자 확정): 페이지의 `contextmenu` 이벤트가 취소되지 않았을 때만 기본 항목을 보인다. 사용자 요구의 "우클릭 이벤트를 따로 지정하지 않은 곳"을 이벤트 취소 여부로 판정한다. 따라서 리스너가 등록되어 있어도 이벤트를 취소하지 않으면 기본 항목을 보인다. 작성자 메뉴(P35-12)가 있으면 기본 항목과 함께 보인다.
  - 기본 항목: HTML·XHTML·텍스트 문서에서 "소스 보기"를 보이며, 포인터 아래 프레임의 문서를 대상으로 한다. 미디어·PDF 영역의 "다운로드"는 P58·P62에서 추가한다.
  - 기존 계약 변경: 현재 `createContextMenu`의 기본 구현은 작성자 메뉴만 돌려준다. 기본 항목을 넣는 것은 사용자 요구에 따른 기본 동작 변경으로 계약에 적는다. 호스트가 기본 항목을 끄거나 바꾸는 방법(재정의, 설정 메서드)도 정한다.
  - 소스 보기: 문서가 받은 원문(`getContent()`와 같은 규칙, 프레임은 그 문서의 원문)을 보이며 HTML로 해석하지 않는다. 공개 메서드(예: `showSource()`)와 재정의할 수 있는 창 생성 지점을 정한다. 컴포넌트를 `dispose()`하면 열린 소스 창을 닫는다.
- [x] P57-02. 브라우저 모듈에 고정폭 평문·줄 번호·줄바꿈·찾기·복사·모두 선택·저장을 갖춘 소스 보기 창을 구현했다. 수 MB 원문은 표시 구간을 나누며 구문 강조는 적용하지 않는다.
  - [x] P57-02-a. 브라우저의 `SourceText`에서 수 MB 원문의 표시 구간과 줄 번호를 계산한다. 구간 경계를 넘는 리터럴 검색·검색 시작점 순환, UTF-16 대리자 쌍 및 CRLF 보존을 검증했다.
  - [x] P57-02-b. 브라우저의 `SourceView`와 소스 대화상자에 표시·찾기·복사·저장을 연결했다. Java 6의 EDT에서 검색이 일치 구간으로 이동하는지, 원문의 UTF-8 저장 바이트를 확인했다. 실제 창과 클립보드는 P57-04에서 확인한다.
  - [x] P57-02-c. `SwingWebPanel.showSource()`와 보호 창 생성 메서드에 원문 스냅샷, EDT와 창 수명을 연결했다. 실제 창의 재호출과 컴포넌트 폐기, EDT 대기 중 폐기를 검증했다.
- [x] P57-03. 포인터와 메뉴 키·Shift+F10, 프레임 원문, `contextmenu` 취소, 작성자 및 데스크톱 링크 메뉴와의 결합, 만료된 메뉴 선택을 연결했다. Ctrl+U가 공용 소스 창을 열며 데스크톱의 기존 전용 창을 제거했다.
- [x] P57-04. JRE 6 AWT와 실제 데스크톱 창에서 이벤트 조건, 대상 원문, 찾기·저장·창 수명을 검증하고 계약, 기능 표, README를 갱신했다.

### P58. HTML이 아닌 콘텐츠의 화면 내 표시

선행 작업: P17, P18, P20-02, P31-08, P34, P54, P57. 사용자 요구: html, htm, xhtml이 아닌 대상을 가리키는 URL로 이동하거나 그 URL을 iframe·대화상자에 열 때, 재생할 수 있는 콘텐츠는 내려받지 않고 그 자리에 표시한다. 대상은 오디오, 비디오(비디오 모듈을 사용할 수 있고 지원하는 코덱일 때), 텍스트(txt, csv, xml, json, log), PDF이다. 오디오·비디오에는 클릭할 수 있는 진행 막대와 재생, 일시정지, 다운로드 단추를 표시한다. 콘텐츠 영역의 컨텍스트 메뉴에서 다운로드할 수 있어야 한다. 2026-12-13 사용자 결정에 따라, 재생할 수 없는 비디오는 다운로드하지 않고 그 자리에 "미지원 비디오"를 표시한다. PDF는 P61·P62에서 연결한다.

- [x] P58-01. 표시 범위, 텍스트·미디어 판정과 다운로드 정책을 `docs/progress/content-view.md`에 확정했다. 구현 상태는 P58-02부터 별도 추적한다.
  - 표시 위치(사용자 확정): 최상위 이동, iframe·frame, 대화상자에 표시한다. "대화상자"는 `window.open`으로 연 팝업 창(기본 `JDialog`, 데스크톱 팝업 창)이다.
  - 판정: MIME과 매개변수(`codecs`), 본문 시그니처를 함께 본다. `file:`·`classpath:`·`ftp:`처럼 MIME이 없는 주소는 확장자(.txt, .csv, .xml, .json, .log, 오디오·비디오·PDF 확장자)로 정한다.
  - 텍스트(사용자 확정): 지금은 Chromium과 같이 CSV를 다운로드로 보내지만, 이를 텍스트 표시로 바꾼다. Chromium과의 차이는 기능 표에 기록한다. 루트가 XHTML인 XML은 지금처럼 XHTML로 처리한다.
  - 오디오: 지원 코덱(P18 대상 표)이면 표시하고 아니면 다운로드한다. 코덱 판정에 쓸 본문 앞부분의 크기 한도를 정한다.
  - 비디오(사용자 확정): 모듈이 활성화되어 있고 코덱을 지원하면(WebM의 AV1·VP9·VP8 범위) 재생 컨트롤러와 함께 표시한다. 모듈이 꺼져 있거나 코덱을 지원하지 않으면 다운로드하지 않고, 지금처럼 그 자리에 "미지원 비디오"를 표시한다(EXC-01).
  - PDF: P62가 끝나기 전에는 지금처럼 다운로드한다.
  - 다운로드를 명시한 응답(사용자 확정): `Content-Disposition: attachment`와 `<a download>`는 서버와 작성자가 명시적으로 요청한 것이므로 계속 다운로드한다.
  - P01-18 다운로드 계약과 `ContentClassifier`의 정책이 바뀌므로 `docs/API_CONTRACT.md` 7절과 기능 표를 함께 갱신한다.
- [x] P58-02. 텍스트 문서의 분류·디코딩·응답 한도와 `getContent()` 원문, 이력·새로고침, 프레임·팝업 및 소스 보기 항목을 검증했다.
  - [x] P58-02-a. `ContentClassifier`와 `MimeTypes`에 CSV·로그를 추가했다. `NetworkPageLoader`에서 MIME 없는 로그의 평문 표시, CSV 첨부·바이너리 다운로드, XHTML 루트 판정을 검증했다.
  - [x] P58-02-b. 공통 디코더로 텍스트의 실제 인코딩과 수신 원문을 보존한다. 네트워크·file·classpath·FTP, 이력·새로고침, 큰 응답 한도와 BOM·charset 충돌, 프레임·팝업을 확인했다.
- [x] P58-03. 미디어 문서의 기존 UA 컨트롤에 다운로드 단추를 추가했다. 재생과 일시정지는 한 단추에서 상태에 맞춰 전환하며, 일반 HTML의 미디어에는 기존 컨트롤을 제공한다. 탐색·키 조작·좁은 배치와 공통 다운로드 팝업을 검증했다.
  - [x] P58-03-a. 오디오 문서의 재생, 탐색, 다운로드 단추를 구현하고 검증했다.
    - [x] P58-03-a1. `NetworkPageLoader`와 `AudioDecoders`로 메모리 오디오 응답의 MIME·codecs·컨테이너를 확인하고 WAV·Ogg 표시, 손상 헤더·미지원 코덱 다운로드를 검증했다.
    - [x] P58-03-a2. 오디오 탐색과 재생에 공통 메모리·파일 스풀을 적용했다. 16 MiB를 넘는 캐시 금지 WAV에서 재요청 없이 원 응답의 재생 메타데이터가 도착함을 검증했다.
    - [x] P58-03-a3. 미디어 문서 전용 다운로드 단추를 공유 컨트롤러에 연결했다. AWT 포인터와 D, 저장 이름·바이트, 좁은 영역의 버튼 분리와 탐색, 기존 재생·일시정지 회귀를 검증했다.
  - [x] P58-03-b. 비디오 모듈이 지원하는 응답을 WebM 재생기로 넘긴다. 프레임에서 캐시 금지 응답을 한 번만 읽어 열고 영상·오디오 재생 시간축 회귀를 검증했다.
  - [x] P58-03-c. 미지원·손상 오디오는 다운로드로 보낸다. 모듈 비활성·미지원·손상 비디오는 표시 영역의 "미지원 비디오" 대체 화면을 유지하는지 확인했다.
- [x] P58-04. 독립 미디어 문서와 미지원 비디오의 기본 컨텍스트 메뉴에 다운로드를 제공한다. 일반 페이지에 삽입한 미디어의 메뉴는 기존 동작을 사용한다. 대상 주소·이름·다운로드 바이트·원래 페이지 보존을 검증했다.
- [x] P58-05. iframe의 미디어 컨트롤·다운로드 주소, 실제 미디어 팝업이 소유한 Swing 다운로드 창, 데스크톱의 팝업 창·새 창·새 탭에서 CSV 표시를 검증했다.
- [x] P58-06. 검증하고 문서화한 뒤 P58을 완료 처리한다. JRE 6에서 로컬 HTTP 서버와 classpath·file·ftp 주소로 각 형식, `attachment`, 미지원 코덱(오디오는 다운로드, 비디오는 미지원 표시), 비디오 모듈 켬·끔을 검증한다. 실제 AWT 이벤트로 컨트롤러의 클릭·탐색, 내려받은 파일의 바이트, 컨텍스트 메뉴, 프레임·팝업, 이력·새로고침을 확인하고 실제 창에서도 확인한다. 기능 표, 계약, README를 갱신한다.

### P59. 오디오·비디오 플레이어 컴포넌트

선행 작업: P18, P34, P54, P58-03. 사용자 요구: Swing 웹 브라우저 컴포넌트 외에 비디오 플레이어 컴포넌트와 오디오 플레이어 컴포넌트 클래스를 제공한다. PDF 뷰어 컴포넌트는 P62에서 제공한다.

- [x] P59-01. 공개 API와 요청·스레드·출력 계약을 `docs/API_CONTRACT.md` 5.40절에 확정했다.
  - 클래스: 브라우저 모듈의 `org.duckdns.hjow.swingwebpanel.player` 패키지에 `AudioPlayer`, `VideoPlayer`를 둔다(`JPanel` 상속). `VideoPlayer`는 SwingWebPanel과 같은 방식으로 비디오 모듈을 선택적으로 불러오며, 모듈이 없거나 코덱을 지원하지 않으면 미지원 문구를 표시한다.
  - 메서드: 원본 지정(URL, `File`), 재생, 일시정지, 정지, 탐색, 현재 시각·길이, 음량·음소거, 반복, 컨트롤러·다운로드 단추 표시 여부, 상태 리스너와 이벤트 클래스, `dispose()`.
  - 요청 정책: User-Agent, 추가 헤더, SSL 확장 지점(선택 TLS 모듈 포함), 스킴 제한은 SwingWebPanel의 공통 요청 계층을 따른다. 쿠키 저장소(`CookieJar`)를 공유하는 방법을 정한다.
  - 컨트롤러: 클릭 가능한 진행 막대, 재생·일시정지, 다운로드, 음량, 시간 표시를 둔다. Swing 부품으로 만들지 P58-03의 UA 컨트롤 그리기를 재사용할지 정한다.
  - 스레드 규칙은 P01-04와 같게 하고, `dispose()` 뒤의 동작을 정한다.
- [x] P59-02. `AudioPlayer`를 구현한다. 기존 디코더 레지스트리, 수신 중 재생과 임시 파일, Java Sound 출력과 장치가 없는 경로를 사용한다.
  - [x] P59-02-a. `MediaPlayerPanel`과 `player.AudioPlayer`의 요청 설정, Swing 컨트롤러, 파일 수신·정지·탐색·폐기를 연결한다. 로컬 WAV와 루프백 응답, 가짜 오디오 출력 및 다운로드를 검증한다.
  - [x] P59-02-b. `MediaResponseBody` 스풀과 재생 수명에 수신 중 디코딩을 연결한다. 서버가 본문을 나눠 쓰는 동안 재생·취소·원본 교체, 장치 없음과 회복을 검증한다.
- [x] P59-03. `VideoPlayer`를 구현한다. 영상·음성의 공유 시계, 비율을 유지한 크기 맞춤, 탐색, 모듈 없음과 미지원 코덱의 표시를 처리한다.
- [x] P59-04. JRE 6에서 가짜 출력 장치와 화소 비교로 재생·탐색·다운로드·수명·누수를 검증하고, 예제와 실제 창을 확인한다. 계약, 기능 표, README를 갱신한 뒤 P59를 완료 처리한다.

### P60. 개발자 도구

선행 작업: P24, P31-05, P57, P58. 사용자 요구: Swing 웹 브라우저 컴포넌트에 개발자 도구 창을 열고 닫는 메서드를 추가하고, 데스크톱 앱에서는 F12 키로 연다. 크로미움 개발자 도구의 기능 일부를 벤치마킹하여 소스 보기(검색 기능), 콘솔, 네트워크 탭을 구현한다. 자바스크립트 중단점은 아직 지원하지 않는다.

- [x] P60-01. 범위와 계약을 확정해 `docs/progress/devtools.md`와 `docs/API_CONTRACT.md`에 기록했다. 기본안은 다음과 같다.
  - 참고 자료: Chromium DevTools의 Sources·Console·Network 패널에서 가져올 기능 목록을 정하고, `tools/webfetch`로 조회한 문서의 판본과 함께 기록한다.
  - 공개 메서드: `openDevTools()`, `closeDevTools()`, `isDevToolsOpen()`, 속성 변경 알림, 창을 바꿀 수 있는 보호 메서드를 둔다. 창은 컴포넌트마다 하나인 별도 창이며 도킹은 하지 않는다. `clean()` 뒤에도 유지하고 `dispose()`하면 닫는다.
  - 범위 밖: 중단점과 단계 실행, DOM 요소 검사, 성능·메모리·애플리케이션 탭.
  - 기록 정책: 네트워크 요청을 창이 열려 있을 때만 기록할지 일정량을 늘 보관할지 정한다. 기록 수와 본문 크기의 한도, 쿠키·인증 헤더를 표시하는 범위도 정한다. 창을 닫은 상태에서는 기존 성능에 영향을 주지 않아야 한다.
- [x] P60-02. 네트워크 관찰 계층을 공통 요청 계층에 추가한다.
  - [x] P60-02-a. 기록 모델, 주 문서와 하위 리소스: 요청 ID, 문서·프레임, URL, 메서드, 종류, 시작자, 상태, MIME, 요청·응답 헤더, 전송·디코딩 크기, 시각, 캐시 사용·304, 리디렉션 사슬, 실패·취소·CSP 차단 이유.
    - [x] P60-02-a1. `net.ResourceFetcher`의 선택 관찰자와 제한된 `devtools.NetworkLog` 모델을 연결한다. 로컬 HTTP의 성공·리디렉션·캐시·재검증·실패와 헤더 마스킹을 시험하고, 관찰자를 떼도 같은 응답을 받는지 확인한다.
    - [x] P60-02-a2. 실제 네트워크 시도별 헤더·크기와 문서·프레임 시작 정보를 연결한다. 같은 주소를 다른 프레임이 요청한 경우, 서버 전송과 디코딩 크기가 다른 응답, CSP 차단과 취소를 구분한다.
      - [x] P60-02-a2a. HTTP 연결의 구간별 헤더·상태와 압축 전후 본문 바이트를 기록한다. 리디렉션, 304, gzip, 차단·취소에서 전송 결과를 기록과 비교한다.
      - [x] P60-02-a2b. 문서 주소와 탐색·프레임 식별자를 요청에 전달한다. 서로 다른 프레임에 들어 있는 같은 URL 리소스를 기록에서 구분한다.
  - [x] P60-02-b. Fetch·XHR·EventSource·워커·프레임·다운로드·103 정보 응답.
    - [x] P60-02-b1. Fetch·XHR·EventSource의 호출 유형과 문서, 워커의 진입과 하위 스크립트, 다운로드 요청을 기록한다. 실제 문서가 시작한 각 요청을 루프백 서버에서 확인한다.
    - [x] P60-02-b2. 기존 103 관찰과 CORS 사전 요청의 헤더·상태를 전송 기록에 연결한다. 기존 preload 및 CORS 결과와 기록을 대조한다.
  - [x] P60-02-c. 응답 본문 미리보기와 그 한도. 공개 리스너로도 제공할지 정한다.
    - [x] P60-02-c1. 메모리 응답과 HTTP 스트림에서 텍스트 미리보기를 제한적으로 보관한다. HTTP 압축·한글·바이너리·스트리밍·기록 한도를 확인한다.
    - [x] P60-02-c2. 페이지·프레임·스크립트·스타일시트의 원문을 Sources에서 읽을 보관함으로 전달한다. 인코딩과 크기 한도, 지우기와 새 탐색 처리를 확인한다.
- [x] P60-03. 개발자 도구 창과 Console 탭을 구현한다. 기존 콘솔 이벤트(P24)를 수준별 필터·검색·지우기·로그 보존과 함께 보이고, 원문 위치를 누르면 Sources 탭으로 이동한다. 입력란의 식을 선택한 문서(최상위 또는 프레임)에서 평가하고, 결과를 미리보기와 정해진 깊이까지의 객체 펼치기로 보인다. 실행 제한과 JavaScript 비활성 상태의 동작을 정한다.
  - [x] P60-03-a. 컴포넌트당 비모달 창과 공개 메서드, 종료·clean·폐기·헤드리스 수명을 구현한다. Console의 이벤트 목록·필터·찾기·보존을 실제 창에서 확인한다.
  - [x] P60-03-b. 현재 최상위 문서와 프레임의 평가 대상을 고르고, 실행 제한을 적용한 결과를 검사 트리로 표시한다. 이동·폐기·스크립트 비활성·접근자를 검증한다.
- [x] P60-04. Sources 탭을 구현한다. 문서·프레임·스크립트·스타일시트를 오리진·경로 트리로 보이고, P57의 원문 보기와 파일 안 찾기, 모든 원문 찾기, 줄 이동을 제공한다. 원문은 받은 바이트를 디코딩한 것이며 DOM 직렬화가 아니다.
- [x] P60-05. Network 탭을 구현한다. 요청 표(이름, 상태, 종류, 시작자, 크기, 시간, 간단한 시간 막대), 종류 필터와 검색, 지우기·로그 보존, 상세(헤더, 미리보기·응답, 시간)를 제공한다. 캐시 사용 안 함 선택과 HAR 내보내기는 이번 단계의 범위에서 제외한다.
- [x] P60-06. 데스크톱 앱에 연결한다. F12와 메뉴 항목으로 활성 탭의 개발자 도구를 열고 닫으며, 페이지가 F12 키 이벤트를 취소한 경우의 우선순위를 정한다. 기존 `ui.ConsoleWindow`·`ui.SourceWindow`와의 관계, 탭 전환·닫기·팝업에서의 수명을 처리한다.
- [x] P60-07. JRE 6에서 로컬 HTTP 서버 페이지로 요청 기록의 정확성(리디렉션, 캐시, 실패, CSP 차단, 프레임, 워커), 콘솔 평가와 출력, 원문 찾기, 창 수명과 누수, 창을 닫았을 때 기록하지 않는지를 검증한다. 실제 창에서 F12와 각 탭을 확인한다. 계약, 기능 표, README를 갱신한 뒤 P60을 완료 처리한다.

### P61. PDF 해석·그리기 모듈

선행 작업: P23, P58. 사용자 요구: PDF 문서를 그 자리에 표시하며, PDF 뷰어 기능은 코드 양이 많을 것으로 보이므로 별도 모듈로 분리하고 선택적으로 사용할 수 있게 한다. 이 단계에서는 PDF 파일을 해석하고 쪽을 그리는 엔진을 만들며, 뷰어 컴포넌트와 브라우저 연결은 P62에서 한다.

- [x] P61-01. 기준 규격, 범위, 구조를 확정해 `docs/progress/pdf.md`에 기록한다. 기본안은 다음과 같다.
  - 규격: ISO 32000-1:2008(Adobe 공개본 PDF 1.7)과 ISO 32000-2(PDF 2.0) 중 조회할 수 있는 판본을 `tools/webfetch`로 확인해 고정한다.
  - 모듈: 저장소 루트의 `pdf/`(artifactId `swingwebpanel-pdf`, 패키지 `org.duckdns.hjow.swingwebpanel.pdf`)에 둔다. 브라우저는 컴파일할 때 이 모듈에 의존하지 않고 비디오 모듈처럼 선택적으로 불러온다. 브라우저 모듈의 공용 디코더(JPEG 등)를 재사용할지와 그에 따른 의존 방향을 정한다.
  - 지원 범위와 제외 목록: 필터, 이미지 코덱(DCT, JPX, CCITT, JBIG2), 글꼴 형식, 색 공간, 투명도, 주석, 암호화, 양식(표시만 하고 편집은 제외)의 범위를 정한다. XFA, 멀티미디어, 3D, PDF 안의 JavaScript는 제외한다.
  - 자료의 이용 조건: 표준 14 글꼴의 폭 자료, Adobe Glyph List, 사전 정의 CJK CMap 등의 크기와 라이선스를 확인하고 출처를 기록한다.
  - 검증 자료: 시험 PDF는 직접 만드는 도구나 이용 조건이 허용하는 자료만 쓴다. 독립 렌더러(예: pdf.js, MuPDF, Poppler)의 참조 화소를 `tools/` 도구로 만들고 판본을 기록한다. 외부 렌더러를 실행 의존성에 넣지 않는다.
  - 한도와 목표: 압축 폭탄, 깊은 중첩, 순환 참조의 한도와 쪽 그리기 시간·메모리 목표(JRE 6 기본 힙)를 정한다.
- [x] P61-02. 모듈 골격을 만든다. POM, 시험 실행, 경계 검사, `tools/sourcecheck` 경로, `docs/ARCHITECTURE.md`·README의 모듈 안내를 갖춘다.
- [x] P61-03. 파일 구조를 해석한다.
  - [x] P61-03-a. 어휘와 객체, xref 표·xref 스트림·객체 스트림, 증분 갱신, 페이지 트리와 상속 속성, 이름·숫자 트리.
    - [x] P61-03-a1. `PdfInput`, `PdfLexer`, `PdfObject`에서 메모리와 파일 입력의 구간·탐색, 주석·이름·문자열·숫자·키워드, 배열·사전·간접 참조를 읽는다. JRE 6에서 PDF 바이트열과 동일한 파일이 같은 객체를 만들고, 잘림과 크기·중첩 초과가 분류된 오류가 되는지 확인한다.
    - [x] P61-03-a2. `PdfFile`, `PdfXref`에서 `startxref`, xref 표, 트레일러와 `Prev`를 읽고 간접 객체와 `Length`로 지정된 스트림 구간을 찾는다. 생성 PDF의 오프셋, 간접 길이, 두 개정의 교체·삭제·순환을 검증한다.
    - [x] P61-03-a3. `PdfXref`, `PdfObjectStream`에서 xref 스트림과 혼합 xref, 압축 객체와 `N`·`First`를 처리한다. Flate 경로(P61-03-b1)를 포함해 생성한 세 형식의 객체와 잘못된 인덱스·길이를 대조한다.
    - [x] P61-03-a4. `PdfCatalog`, `PdfTree`에서 카탈로그·페이지·이름·숫자 트리, 상속 리소스·쪽 영역·회전을 해석한다. 여러 단계의 정상·순환 트리에서 페이지 순서와 목적지를 JRE 6에서 검증한다.
  - [x] P61-03-b. 스트림 필터: Flate·LZW(예측기 포함), ASCIIHex, ASCII85, RunLength.
    - [x] P61-03-b1. `PdfFilters`에서 Flate·ASCIIHex·ASCII85·RunLength와 필터 배열을 처리한다. 정상 복합 필터, 잘린 입력, 해제 한도 초과를 각각 확인한다.
    - [x] P61-03-b2. `PdfFilters`, `PdfPredictor`에서 LZW의 `EarlyChange`와 TIFF·PNG 예측기를 구현한다. 여러 비트 깊이와 행 필터, 잘못된 행 길이를 확인한다.
  - [x] P61-03-c. 손상 파일 복구(xref 재구성), 한도와 손상 입력의 실패 처리.
    - [x] P61-03-c1. `PdfRecovery`와 `PdfXref`에서 startxref 오프셋이 어긋나거나 표가 손상된 PDF의 객체 위치와 트레일러를 제한적으로 재구성한다. 잘못된 표, 스트림 안의 객체 모양 바이트와 정상 파일 우선 경로를 검증한다.
    - [x] P61-03-c2. 파일·해제·순환·복구 검색 한도와 중단 경로를 확인한다. `PdfInput`, `PdfLexer`, `PdfFilters`의 오류를 Java 6의 제한 힙에서 검증하고, 같은 입력의 실패 종류가 안정적인지 확인한다.
- [x] P61-04. 표준 보안 처리기의 암호화를 지원한다. RC4 40·128비트, AES-128, AES-256(R5·R6), 빈 사용자 암호와 암호 입력을 처리한다. JRE 6의 JCE 정책은 AES 키를 128비트로 제한하므로 자체 AES를 사용한다(재사용 범위는 P61-01에서 정한다). 공개 키 보안 처리기는 범위 밖이다.
  - [x] P61-04-a. `PdfSecurity`, `PdfFile`에서 표준 보안 처리기 R2·R3의 RC4 키·사용자/소유자 암호와 객체·스트림 복호화 경로를 구현한다. 독립 벡터와 실제 RC4 문서에서 빈 암호, 잘못된 암호, 목적지 문자열과 스트림을 확인한다.
  - [x] P61-04-b. `PdfAes`에서 AES-128·256 키 확장과 암·복호, CBC 및 PDF 패딩을 구현한다. JRE 6에서 표준 블록·CBC 벡터와 손상 패딩을 검증한다.
  - [x] P61-04-c. R4의 V2·AESV2·Identity 암호 필터와 메타데이터·첨부 파일·객체 스트림 적용 범위를 구현한다. 필터를 지정한 문서의 평문·암호 데이터가 각각 정확한지 확인한다.
  - [x] P61-04-d. R5·R6의 AESV3, 소유자·사용자 키, PDF 2.0 암호 전처리 및 Perms 검사를 구현한다. 256비트 독립 벡터와 한글·호환 문자·틀린 암호·손상 권한 데이터를 확인한다.
    - [x] P61-04-d1. `PdfPassword` 및 Unicode 3.2 표에서 SASLprep과 UTF-8 127바이트 처리, 금지 문자와 양방향 규칙을 구현한다. RFC 예제, 한글·호환 문자·긴 암호·잘못된 UTF-16을 Java 6에서 확인한다.
    - [x] P61-04-d2. `PdfAesSecurity`에서 R5·R6의 검증 및 파일 키, Perms, AESV3를 구현한다. Adobe 확장과 PDF 2.0의 독립 문서로 사용자·소유자 암호와 권한 블록 변조를 확인한다.
  - [x] P61-04-e. Java 6에서 R2~R6 실제 문서와 64 MiB 힙의 제한·취소·오류 처리를 검증한다. 기준 규격 조항, 문서 검증 조건과 아직 실패하는 항목을 기록한다.
- [x] P61-05. 콘텐츠 스트림을 그린다.
  - [x] P61-05-a. 해석기, 그래픽 상태, 경로·클립, 기본 색 공간, 폼 XObject, 선택적 콘텐츠.
    - [x] P61-05-a1. `PdfPageRenderer`와 `PdfContent`에서 여러 콘텐츠 스트림의 연산자·피연산자를 순서대로 읽고, CropBox·Rotate·UserUnit에 맞춰 제한된 Java2D 출력 영역을 구성한다. 잘린 콘텐츠, 회전 크기와 출력 예산을 JRE 6에서 검증한다.
    - [x] P61-05-a2. `PdfGraphics`에서 CTM·저장/복원·경로·채우기·획·클립과 DeviceGray/RGB/CMYK·그래픽 상태 리소스의 기본값을 구현한다. 회전과 경로 규칙이 다른 쪽의 내부·경계 화소를 대조한다.
    - [x] P61-05-a3. `PdfGraphics`에서 Form XObject의 Matrix·BBox·Resources·그리기 상태와 참조 순환을 처리한다. 중첩 폼의 좌표·클립과 폼 종료 뒤의 상태를 검증한다.
    - [x] P61-05-a4. `PdfOptionalContent`에서 문서 설정과 OCG·OCMD·가시성 식을 해석하고 표시 콘텐츠 및 Form XObject 그리기에 적용한다. 숨긴 경로, 중첩 표시와 잘못된 순환을 검증한다.
      - [x] P61-05-a4a. `PdfOptionalContent`의 기본 설정, Intent, OCG, OCMD 정책 및 VE를 `PdfGraphics`의 표시 구역과 폼에 연결한다. 하위 구역의 숨김, 보이지 않는 경로의 상태 효과, 오류·순환 및 폼 생략을 JRE 6에서 검증한다.
      - [x] P61-05-a4b. `PdfOptionalContent`에서 AS 용도 조건을 화면 배율과 로케일에 적용하고 출력 이벤트별 상태를 계산한다. 배율 양 끝, 언어 일치 우선순위, 복합 조건과 출력 상태를 검증한다.
  - [x] P61-05-b. 색 공간 확장(Cal 계열, Lab, ICCBased의 대체, Indexed, Separation·DeviceN과 함수 유형 0·2·3·4), 패턴과 음영 1~7.
    - [x] P61-05-b1. `PdfFunction`에서 공통 Domain·Range, 유형 2 지수 보간과 유형 3 연결 함수를 구현한다. 구간 경계와 역방향 Encode, 다성분 출력, 참조 순환과 조건 오류를 검증한다.
    - [x] P61-05-b2. `PdfSampledFunction`에서 유형 0 비트 표와 선형·3차 보간을 구현한다. 다차원 축 순서·범위 변환, 잘림과 해제 한도를 검증한다.
    - [x] P61-05-b3. `PdfCalculatorFunction`에서 유형 4의 산술·논리·스택과 조건식을 제한된 자체 실행기로 처리한다. 공식 연산자, 수치 형식·오류, 스택·실행 한도를 검증한다.
    - [x] P61-05-b4. `PdfColorSpace`에서 CalGray·CalRGB·Lab과 ICCBased 대체 및 Default 계열을 처리한다. 기준 백색·검정, 범위 및 대체 색 공간 선택을 검증한다.
      - [x] P61-05-b4a. CalGray·CalRGB·Lab을 색 리소스와 연결하고 브라우저의 Bradford·sRGB 변환을 재사용한다. 백색점·검정점, Lab·감마·행렬 및 자원 참조를 화소와 수치로 대조한다.
      - [x] P61-05-b4b. ICCBased 프로파일과 대체 색 공간, DefaultGray·DefaultRGB·DefaultCMYK 치환을 구현한다. 알려진 ICC와 대체 경로, 범위, 치환 순환 및 리소스 범위를 검증한다.
    - [x] P61-05-b5. `PdfColorSpace`에서 Indexed, Separation과 DeviceN의 표와 농도 함수를 적용한다. 선택 색인과 다성분 농도, None·All 색소를 검증한다.
      - [x] P61-05-b5a. Indexed의 문자열·스트림 팔레트를 읽고 원본 공간의 성분 범위와 색인 반올림·클립을 적용한다. 장치·CIE 표, 기본 색인, 경계와 손상 표를 확인한다.
      - [x] P61-05-b5b. Separation·DeviceN의 농도 함수를 연결하며 None·All 및 DeviceN의 대체 규칙을 구현한다. 초기 농도, 다성분 순서, 투명한 경로와 함수·색소 오류를 검증한다.
    - [x] P61-05-b6. `PdfPattern`에서 반복 패턴과 색·무색 셀을 연결한다. 셀 행렬, 반복 간격, 클립과 반복 한도를 검증한다.
      - [x] P61-05-b6a. 색 있는 타일의 리소스와 Matrix·BBox·XStep·YStep을 읽고 쪽·폼의 초기 좌표계로 채운다. 기하·가시성·참조 순환과 반복 한도를 검증한다.
      - [x] P61-05-b6b. 무색 타일에 기본 색과 투명도를 부여하고 획과 스텐실을 연결한다. 폼을 포함한 금지 색 연산과 복원 동작을 검증한다.
      - [x] P61-05-b6c. 촘촘한 단순 패턴의 반복 비용을 제한한 이미지 타일로 줄인다. 벡터 경로와 화소를 대조하고 왜곡 방침 및 미지원 조합을 기록한다.
    - [x] P61-05-b7. `PdfShading`에서 음영 유형 1~3과 음영 패턴을 연결한다. 함수 좌표, 축·원 보간, 끝 확장과 BBox를 검증한다.
      - [x] P61-05-b7a. `PdfShading`에서 공통 리소스·색·함수 목록과 제한 영역 렌더링을 구현하고 sh의 유형 1·2를 연결한다. 함수 행렬, 축 투영, 시작·끝 확장, BBox 및 계산 한도를 검증한다.
      - [x] P61-05-b7b. 유형 3 원 음영의 크기·위치 보간과 연장 구역을 구현한다. 동심원·이동 원·겹친 해·끝 확장과 퇴화 형상을 검증한다.
      - [x] P61-05-b7c. 유형 2 패턴의 음영·Matrix·ExtGState를 채우기와 획에 연결한다. 초기 원점, 패턴 Background·BBox, 불투명도와 복원 동작을 검증한다.
    - [x] P61-05-b8. `PdfShading`에서 음영 유형 4~7의 비트 스트림, 삼각형과 패치를 처리한다. 정점 재사용, 색 보간, 잘린 데이터와 렌더링 예산을 검증한다.
      - [x] P61-05-b8a. `PdfMeshStream`과 `PdfTriangleMesh`에서 유형 4·5의 정점과 삼각형을 읽고 색 또는 함수 매개변수를 보간한다. 공유 정점, 행 격자, Indexed 기본 성분, 정렬 패딩, 잘린 입력과 예산을 검증한다.
      - [x] P61-05-b8b. 유형 6·7의 Coons·tensor-product 패치와 이전 패치에 연결되는 변을 읽는다. 곡선 경계, 내부 제어점, 모서리 색 보간, 공유 변 및 잘린 입력을 검증한다.
  - [x] P61-05-c. 이미지와 인라인 이미지, 이미지 마스크·SMask, DCT(CMYK·YCCK·Decode 배열 포함), CCITTFax.
    - [x] P61-05-c1. `PdfImage`와 `PdfGraphics`에서 Image XObject의 행 단위 샘플과 색 공간·Decode를 해석한다. 행 패딩, 필터, Indexed와 16비트 성분, CTM·자르기·보간, 크기 한도를 쪽 단위로 검증한다.
    - [x] P61-05-c2. `PdfContent`에서 BI·ID·EI와 인라인 사전 약어를 읽고 `PdfImage`로 연결한다. 본문 안 EI 바이트, 필터 데이터와 다음 연산자의 경계, 잘린 입력을 검증한다.
      - [x] P61-05-c2a. `PdfInlineImage`에서 사전 약어와 비압축 BI·ID·EI 구간을 처리한다. 본문과 닮은 연산자·공백을 그대로 색 샘플로 읽고 다음 연산을 계속하는지 검증한다.
      - [x] P61-05-c2b. 바이너리·ASCII 필터가 실제로 소비한 바이트 위치를 인라인 이미지 경계에 적용한다. 연속 필터와 종료·데이터가 잘린 스트림을 검증한다.
    - [x] P61-05-c3. 스텐실, 명시 마스크, 색 범위 키, 이미지 SMask와 Matte를 구현한다. Decode 극성, 현재 채우기, 크기 조정·알파 합성과 순환 참조를 검증한다.
      - [x] P61-05-c3a. XObject와 인라인 이미지의 1비트 스텐실을 현재 색 또는 패턴으로 그린다. 양쪽 Decode 극성, 패턴 변환, 알파와 잘못된 스텐실 정의를 검증한다.
      - [x] P61-05-c3b. 이미지의 명시 스텐실 마스크와 색 범위 키를 처리한다. 샘플 크기 차이, Decode 이전 값의 비교, 중첩·순환 참조를 검증한다.
      - [x] P61-05-c3c. 이미지 SMask와 Matte 사전의 색 복원을 구현한다. 알파 크기 조정, SMask 우선, 원본 색 복원과 잘못된 자식 형식을 검증한다.
    - [x] P61-05-c4. DCT를 기존 JPEG 성분 해석과 연결한다. ColorTransform, 연속 필터, RGB·CMYK·YCCK와 Decode 배열을 검증한다.
      - [x] P61-05-c4a. `JpegDecoder`의 성분 읽기를 PDF DCT 필터에 연결하고 프레임 치수와 인라인 JPEG의 종료 위치를 검증한다. 8비트 회색·RGB, 진행형 JPEG, 연속 필터와 잘린 데이터를 시험한다.
      - [x] P61-05-c4b. Adobe APP14와 ColorTransform 및 Decode를 함께 적용한다. CMYK·YCCK, 마커 우선, 두 성분 및 참조 출력과의 차이를 검증한다.
    - [x] P61-05-c5. `PdfFax`에서 CCITTFax의 1차원·2차원 부호를 해석한다. 행·EOL·EOB·정렬·극성 매개변수와 잘린 입력을 검증한다.
      - [x] P61-05-c5a. ITU-T T.4의 흑백 종단·보충 부호로 1차원 행을 읽고 EOL·RTC, 행 정렬, 극성을 검증한다.
      - [x] P61-05-c5b. T.6과 T.4의 2차원 행에서 수직·수평·통과 부호와 기준 행을 처리하고 G3 혼합 및 G4 종료를 검증한다.
      - [x] P61-05-c5c. 손상 행 복구와 비압축 확장, 인라인 경계, 독립 참조 자료와 처리 한도를 검증한다.
        - [x] P61-05-c5c1. `DamagedRowsBeforeError`의 EOL 재동기화, 직전 정상 행의 복원과 연속 손상 시 흰 행 대체를 검증한다.
        - [x] P61-05-c5c2. T.4·T.6 비압축 확장, 행 경계를 가로지르는 T.6 샘플, 인라인 종료와 부호 처리 한도를 검증한다.
  - [x] P61-05-d. JPX(JPEG 2000) 자체 디코더.
    - [x] P61-05-d1. `PdfJpxContainer`와 코드스트림 해석기에서 JP2·JPX 상자 경계, 프레임·타일 구조와 성분 매개변수를 검증한다.
      - [x] P61-05-d1a. JP2·JPX의 시그니처·호환성과 머리부·코드스트림 상자를 읽는다. 확장 길이, 이미지 크기·비트 깊이와 잘린 상자를 검증한다.
      - [x] P61-05-d1b. 코드스트림 SIZ·COD·COC·QCD·QCC와 타일 부분 경계를 읽는다. 성분·타일의 유효 범위, 옵션 우선과 누락 마커를 검증한다.
        - [x] P61-05-d1b1. `PdfJpxGeometry`에서 SIZ의 프레임·타일과 성분 샘플 격자를 읽는다. 원점·교차·해상도 차이, 컨테이너 대조와 할당 전 한도를 검증한다.
        - [x] P61-05-d1b2. COD·COC와 QCD·QCC의 기본값·덮어쓰기 및 SOT·SOD의 타일 부분 경계를 읽는다. 잘못된 설정과 다중 타일 입력을 검증한다.
          - [x] P61-05-d1b2a. `PdfJpxOptions`에서 부호화·양자화 설정과 주 머리부·타일·성분의 우선 순서를 읽는다. 비트 필드, 프리싱트와 양자화 항목 수를 검증한다.
          - [x] P61-05-d1b2b. 코드스트림에서 주 머리부와 SOT·SOD·EOC, 타일 부분 번호와 길이를 묶는다. 복수 타일, 끝까지의 타일 부분, 누락·중복을 검증한다.
    - [x] P61-05-d2. `PdfMqDecoder`에서 이진 산술 상태와 종료 바이트를 구현한다. 규격 벡터와 세그먼트 경계 검증을 수행한다.
    - [x] P61-05-d3. 패킷 진행 순서, 태그 트리, 코드 블록과 패스 길이를 해석한다. 여러 해상도·성분·품질 계층, 타일과 잘린 패킷을 검증한다.
      - [x] P61-05-d3a. `PdfJpxPacketBits`와 `PdfJpxTagTree`에서 패킷 비트 채움·정렬·패스 수와 태그 트리의 계층 간 상태를 검증한다.
      - [x] P61-05-d3b. `PdfJpxPacketGrid`에서 타일 성분을 해상도·서브밴드·프리싱트·코드 블록으로 나눈다. 비영 원점, 성분 간격과 빈 서브밴드 및 작은 작업 한도를 검증한다.
      - [x] P61-05-d3c. `PdfJpxProgression`에서 다섯 패킷 진행 순서와 POC를 적용한다. 여러 성분·품질 계층 및 교차하는 진행 변경에서 패킷 중복이 없는지 검증한다.
        - [x] P61-05-d3c1. COD의 다섯 기본 진행 순서를 해상도·성분·계층·기준 위치에서 생성한다. 작은 배열의 전체 순서와 비영 원점의 공간 진행을 검증한다.
        - [x] P61-05-d3c2. 겹치는 POC 볼륨과 여러 타일 부분에서 선언되는 진행 변경을 적용한다. 주·타일 마커 우선순위, 선언 시점, 패킷 중복 및 잘못된 범위를 검증한다.
      - [x] P61-05-d3d. `PdfJpxPackets`에서 포함 플래그, 선행 0 평면, Lblock과 세그먼트 바이트를 읽는다. 패킷 내·외부 머리부, SOP·EPH, 구간과 잘린 패킷을 검증한다.
        - [x] P61-05-d3d1. `PdfJpxPacketHeaders`에서 PPM·PPT 번호 순서, 크기 필드와 타일 부분 연결을 읽는다. 분할·중복·누락 머리부를 검증한다.
        - [x] P61-05-d3d2. 패킷 포함과 선행 0 평면을 코드 블록 상태로 보존하고 Lblock 및 MQ 세그먼트 데이터, SOP·EPH와 인라인·외부 머리부를 연결한다.
          - [x] P61-05-d3d2a. 포함·0 평면 태그 트리와 코드 블록 패스·길이를 품질 계층에 걸쳐 유지한다. 기본 단일 MQ 세그먼트 부호어 구간과 잘린 본문을 검증한다.
          - [x] P61-05-d3d2b. 타일 부분의 인라인·PPM·PPT 머리부와 본문을 순서대로 연결하고 SOP·EPH와 남은 바이트를 검증한다.
        - [x] P61-05-d3d3. 개별 패스 종료와 선택적 산술 우회의 세그먼트 목록을 읽는다. 분할 계층과 타일 부분 간 일관성, 참고 PLT 길이 및 손상 스트림을 검증한다.
          - [x] P61-05-d3d3a. 개별 패스 종료, 산술 우회와 두 플래그를 함께 사용하는 코드 블록에서 부호어 시작·종료와 패스 수를 검증한다.
          - [x] P61-05-d3d3b. PLT와 코드스트림에서 실제 소비한 패킷 길이를 대조하고 앞서 선언한 PPT의 빈 본문 및 잘린 길이 필드를 검증한다.
    - [x] P61-05-d4. 코드 블록의 비트 평면·부호, 유의성 전파·크기 보정·정리 패스를 해석한다. 산술 우회·재설정 및 세그먼트 검사를 다룬다.
      - [x] P61-05-d4a. `PdfJpxBlockContexts`에서 LL·HL·LH·HH 유의성, 부호 예측 및 크기 보정의 문맥을 계산한다. 규격 표와 수직 인과 문맥 경계를 검증한다.
      - [x] P61-05-d4b. `PdfJpxBlockDecoder`에서 비트 평면 정리·유의성 전파·크기 보정의 산술 결정을 순서대로 적용한다. 무분해 OpenJPEG 표본의 부호 및 계수와 대조한다.
      - [x] P61-05-d4c. 선택 원시 패스, 문맥 재설정, 종료·세그먼트 표시, ROI 비트 평면 경계를 적용하고 OpenJPEG 코드 블록 모드의 결과와 비교한다.
        - [x] P61-05-d4c1. 산술 우회 패스의 원시 비트와 부호, MQ 문맥 재설정 및 정리 끝 세그먼트 기호를 적용한다. 개별·혼합 코드 블록 모드를 비교한다.
        - [x] P61-05-d4c2. 예측 가능 종료와 ROI Maxshift 관련 머리부·비트 평면을 해석하고 실제·가상 종료, 잘못된 플래그 및 정밀도 경계를 검증한다.
          - [x] P61-05-d4c2a. 예측 가능 종료의 산술 바이트 경계와 원시 패스의 교대 채움을 검사한다. 직접 종료와 중간 계층의 미종료 구간을 구분한다.
          - [x] P61-05-d4c2b. RGN의 성분별 Maxshift와 주·타일 우선순위를 적용한다. 이동한 비트 평면의 정밀도와 ROI·배경 계수를 대조한다.
    - [x] P61-05-d5. 역양자화, 가역 5/3·비가역 9/7 웨이블릿과 성분 역변환을 적용한다. 경계, 짝홀 오프셋과 손실·무손실 참조를 검증한다.
      - [x] P61-05-d5a. `PdfJpxDequantization`에서 가역·유도·직접 양자화의 평면 수, 단계와 중점 복원을 구현한다. 분해 수준·대역별 지수 및 경계를 확인한다.
      - [x] P61-05-d5b. 코드 블록을 서브밴드에 배치하고 5/3·9/7 합성으로 타일 성분을 복원한다. 원점의 짝홀과 한 샘플 경계를 검증한다.
        - [x] P61-05-d5b1. `PdfJpxInverseWavelet`의 1차원 가역 5/3과 비가역 9/7 합성을 구현한다. 경계 확장, 짝홀 원점 및 한 샘플의 참조 벡터를 검증한다.
        - [x] P61-05-d5b2. `PdfJpxTileSamples`에서 코드 블록 계수를 배치하고 수평·수직으로 여러 해상도를 합성한다. 무분해·다중 타일·비영 원점의 타일 성분을 비교한다.
      - [x] P61-05-d5c. 타일 성분의 역색 변환·DC 이동과 정밀도 한계를 적용한다. OpenJPEG 손실·무손실 표본의 샘플을 대조한다.
    - [x] P61-05-d6. JPX 색 공간·팔레트·채널 및 알파 정보를 PDF 이미지 경로에 연결한다. 선언과 내장 색, 지원 범위 내 컨테이너와 부호 규칙, 샘플 및 작업량을 독립 출력과 대조한다.
      - [x] P61-05-d6a. JP2 머리부의 `colr`·`pclr`·`cmap`·`cdef`를 읽고 색상·불투명도 원본 채널과 정밀도를 구한다. 여러 색 선언의 우선순위와 잘못된 매핑을 검증한다.
        - [x] P61-05-d6a1. `PdfJpxMetadata`에서 색 선언·팔레트·성분 매핑·채널 정의의 구간과 필드를 읽는다. 가변 정밀도, 음수 팔레트 값 및 우선순위를 검증한다.
        - [x] P61-05-d6a2. 채널 순서·팔레트 표본·원래 성분 샘플과 불투명도 연관을 연결한다. 부호·정밀도·샘플링이 다른 표본을 검증한다.
      - [x] P61-05-d6b. JPX의 코드스트림·합성 계층 머리부와 관련 색·채널·등록·불투명도 정보를 적용한다. 기본 프로파일에서 사용하는 상자와 파일 배치를 검증한다.
        - [x] P61-05-d6b1. JPX 첫 합성 계층과 코드스트림을 선택한다. 기본 머리부와 `jpch`·`jplh`·`cgrp`의 재정의, 단일 코드스트림 등록을 검증한다.
        - [x] P61-05-d6b2. `ftbl`·`flst`·`cref`의 자체 포함 조각을 해석한다. 파일 위치, 순서, 참조 상자와 크기를 검증한다.
        - [x] P61-05-d6b3. 합성 계층 `opct`의 마지막 불투명도 채널과 색 키, 코드스트림 성분 등록을 적용한다.
        - [x] P61-05-d6b4. JPX 기본 프로파일 첫 코드스트림에 허용된 비가역 다성분 변환과 비선형성 확장 및 해당 마커를 적용·검증한다.
          - [x] P61-05-d6b4a. `PdfJpxCodestream`·`PdfJpxMct`에서 CBD 출력 정밀도와 MCT 배열, MCC 성분 순서, MCO 단계 순서를 읽는다. 주·타일 머리부의 덮어쓰기, 2종 정수와 2종 실수, 구간이 다른 배열과 잘못된 참조를 검증한다.
          - [x] P61-05-d6b4b. `PdfJpxImage`에서 단일 비가역 배열 역변환의 선형 조합과 DC를 계산하고 CBD 출력 격자를 조립한다. 입력과 출력 성분 수가 다른 경우 및 독립 참조 이미지와 일치하는지 검증한다.
          - [x] P61-05-d6b4c. `PdfJpxNlt`·`PdfJpxImage`에서 성분별 감마·조각 선형표와 정밀도 변화를 적용한다. 기본값 덮어쓰기 및 명시 취소·부호·정규화·양 끝과 센터 샘플을 검증한다.
      - [x] P61-05-d6c. PDF에서 요구하는 JPX 내장 열거 색 공간과 ICC를 처리한다. 색 샘플, 성분 범위와 서브샘플링을 독립 출력 및 색 표본과 대조한다.
        - [x] P61-05-d6c1. `PdfJpxColor`에서 sRGB·회색, sYCC·e-sYCC와 e-sRGB를 변환한다. 중립 샘플, 부호 있는 색차, 10·12·16비트 확장 RGB 및 서브샘플 색을 규격 값과 대조한다.
        - [x] P61-05-d6c2. JPX CIELab의 범위·오프셋·조명체, ROMM-RGB 전달 함수와 CMYK를 sRGB 출력에 연결한다. 독립 색 표본과 기본·명시 파라미터를 검증한다.
        - [x] P61-05-d6c3. CIEJab의 기본·명시 코드 범위와 CIECAM97s 색 외관 역변환을 적용한다. 중립색과 색도 있는 표본을 검증한다.
        - [x] P61-05-d6c4. JPX 제한·일반 ICC와 다음 색 명세 선택, 채널 수에 따른 장치 색 대체를 `PdfJpxColor`에서 연결한다. 유효·손상·미지원 프로파일과 색 우선순위를 검증한다.
      - [x] P61-05-d6d. PDF XObject의 `JPXDecode` 최종 필터, 치수, 색 공간 선택과 `Decode` 규칙을 연결한다. 스텐실, 색 키, 외부 마스크와 `SMaskInData`의 알파 결과를 검증한다.
        - [x] P61-05-d6d1. `PdfFilters`·`PdfFile`에서 이미지 XObject의 마지막 JPX 필터를 선택하고 선행 필터와 Crypt를 적용해 원래 JP2 또는 JPX를 읽는다. 잘못된 필터 위치와 인라인 이미지 사용을 검증한다.
        - [x] P61-05-d6d2. `PdfImage`와 그래픽 그리기에 JPX 색 래스터와 스텐실을 연결한다. 원본 정밀도·치수, PDF 색 재정의, `BitsPerComponent`·`Decode`, 내장 팔레트와 패턴 스텐실을 검증한다.
        - [x] P61-05-d6d3. JPX의 내장 알파·색 키, PDF 색 키와 외부 명시·소프트 마스크를 적용한다. `SMaskInData` 0·1·2, 사전 합성 색 복원, 외부 마스크를 가진 JPX 및 JPX 마스크의 교차 배치를 검증한다.
      - [x] P61-05-d6e. OpenJPEG·Poppler의 대표 JP2/JPX PDF 그림, 색·알파·서브샘플 결과와 JRE 6 회귀를 대조한다.
  - [x] P61-05-e. JBIG2 자체 디코더.
    - [x] P61-05-e1. `PdfJbig2Segment`에서 T.88 §7.2–3의 내장 헤더, 전역·쪽 번호와 참조 그래프를 구성한다. 네 가지 경계 번호, 짧고 긴 참조 수와 형식 오류, 누락·중복·잘린 구간을 검증한다.
    - [x] P61-05-e2. `PdfJbig2Bitmap`과 쪽 합성에서 흑백 비트, 영역의 위치·다섯 연산·클립과 줄무늬를 적용한다. 기본 흑·백과 경계를 넘는 영역을 원래 비트에서 대조한다.
    - [x] P61-05-e3. `PdfJbig2Generic`에서 T.6 MMR, 네 산술 템플릿과 이동 표본·TPGDON을 적용한다. 길이 미지정 영역의 산술·MMR 종료와 행 수, 중간 및 즉시 영역과 손상 입력을 검증한다.
      - [x] P61-05-e3a. `PdfFax`의 T.6을 JBIG2 MMR 본문에서 사용한다. 바이트 길이가 알려진 또는 이어지는 비트맵, 필수·선택 EOFB와 검정 극성을 부속서 H와 합성 비트로 확인한다.
      - [x] P61-05-e3b. `PdfMqDecoder`에 네 종류의 일반 영역 템플릿, 적응 좌표, 전 행 반복 및 건너뛰기 마스크를 연결한다. 규격 도식과 부속서 H의 산술 비트맵과 대조한다.
      - [x] P61-05-e3c. `PdfJbig2Generic`에서 고정·미지정 길이 헤더와 알려진 실제 행 수를 사용하고 중간 및 즉시 일반 영역을 쪽에 연결한다. 오류와 이어지는 세그먼트, 팩스·산술 PDF 참조를 검증한다.
    - [x] P61-05-e4. JBIG2 허프만과 산술 정수를 해석한다. 표준·사용자 정의 표, OOB, 부호·길이의 경계, IAID와 개별 문맥을 규격 벡터로 대조한다.
      - [x] P61-05-e4a. `PdfJbig2Huffman`에 정준 접두어, 정렬, 부호 있는 범위와 OOB를 적용한다. 유형 53 사용자 표와 세그먼트 경계를 짧은 규격 예 및 손상 입력으로 검증한다.
      - [x] P61-05-e4b. T.88 부속서 B.1~15의 표와 선택 경계를 추가한다. 표의 접두어·범위·표본 정수 및 OOB를 대조한다.
      - [x] P61-05-e4c. MQ 기반 산술 정수와 IAID 문맥을 별도로 보관한다. 짧고 긴 양·음수, 음의 0 OOB 및 여러 정수 계열을 독립 부호 벡터와 대조한다.
    - [x] P61-05-e5. 단일 참조와 쪽 참조를 사용하는 개선 영역, TPGRON 및 적응 표본을 구현한다. 두 템플릿의 오프셋, 이전 영역 재사용과 치수 경계를 확인한다.
      - [x] P61-05-e5a. `PdfJbig2Refinement`에 현재·참조 화소의 두 템플릿과 적응 좌표, TPGRON을 적용한다. 같은 표본과 음수 위치, 예측·명시 혼합 결과를 독립 참조와 대조한다.
      - [x] P61-05-e5b. 중간·즉시 개선 영역을 기존 중간 비트맵이나 쪽 영역에 연결한다. 참조의 교체, 쪽의 REPLACE 및 순서·한도를 두 참조 종류에서 확인한다.
    - [x] P61-05-e6. 패턴 사전과 하프톤의 비트 평면·격자·건너뛰기를 적용한다. 산술 및 MMR로 부호화한 패턴과 배치 결과를 독립 비트맵에서 대조한다.
      - [x] P61-05-e6a. 패턴 사전의 크기·패턴 수를 확인한 뒤 산술 및 MMR 공동 비트맵을 개별 패턴으로 분리한다. 부속서 H의 두 사전과 바이트 경계를 대조한다.
      - [x] P61-05-e6b. 부속서 C의 MMR·산술 회색조 비트 평면과 Gray 코드 누적 XOR을 적용한다. 두 부호 방식과 생략 마스크, 패턴 색인 한도를 확인한다.
      - [x] P61-05-e6c. 하프톤 격자의 부호 있는 위치, 8.8 고정소수 변환, 건너뛰기와 합성 연산을 쪽에 연결한다. 부속서 H의 하프톤 두 영역, 잘린 영역 및 이상한 좌표를 대조한다.
    - [x] P61-05-e7. 심벌 사전, 문자 영역과 개선 집계를 해석한다. 부호 종류, 가져오기·내보내기와 문맥 상속, 띠·참조 모서리·배치 방향을 프로그램이 만든 시험과 T.88 부속서 H에서 확인한다.
      - [x] P61-05-e7a. 문자 영역의 심벌 ID 허프만 길이 반복 부호를 읽는다. §7.4.3.1.7의 32심벌 표, 긴 0 반복과 바이트 정렬을 확인한다.
      - [x] P61-05-e7b. 직접 부호화한 심벌 사전의 높이 등급, MMR·원시 공동 비트맵 또는 산술 비트맵, 가져오기·내보내기와 문맥 상속을 적용한다. 부속서 H와 별도 복제·누락 표본을 비교한다.
      - [x] P61-05-e7c. 산술 및 허프만 문자 영역의 띠, 참조 모서리, 축 전환, 개선 치수·위치와 중간·즉시 배치를 적용한다. 부속서 H의 문자 영역과 방향 및 배치 경계 표본을 비교한다.
        - [x] P61-05-e7c1. 산술·허프만 띠와 심벌 배치, 참조 모서리, 축 전환을 구현한다. 부속서 H의 문자 두 영역과 여덟 모서리·방향 조합을 대조한다.
        - [x] P61-05-e7c2. 산술·허프만 문자 인스턴스의 개선을 적용한다. 부호 있는 원래 크기 차·중심 위치·한정 MQ 본문에 대한 독립 표본을 대조한다.
      - [x] P61-05-e7d. 심벌 사전에서 단일 개선과 여러 심벌의 집계를 적용한다. 먼저 복원한 심벌 참조, 개선 문맥 상속, 여러 집계 배치와 부속서 H 셋째 쪽을 비교한다.
    - [x] P61-05-e8. `PdfFilters`·`PdfFile`에 `JBIG2Decode`와 복호화·필터링한 `JBIG2Globals`를 연결한다. 외부 필터·스텐실·색 극성·공유 사전·다중 쪽과 작업 한도를 JRE 6, ISO 32000-1 예제 및 Poppler 참조로 검증한다.
      - [x] P61-05-e8a. 이미지 XObject 필터와 전역 스트림의 간접 참조·선행 필터·복호화를 연결한다. ISO 32000-1 예제, 스텐실, 암호화 PDF와 공유 전역 스트림을 검증한다.
      - [x] P61-05-e8b. 프로필과 비필수 확장 메타데이터 및 필수 확장의 진단을 처리한다. 틀린 배치·필터·참조와 작업 한도를 확인하고 세 쪽의 PDF 페이지 렌더링 결과를 Poppler와 대조한다.
  - [x] P61-05-f. 투명도 그룹, 혼합 모드, 소프트 마스크.
    - [x] P61-05-f1. PDF 표준 혼합 모드 및 색·알파 합성식을 구현한다. 분리·비분리 모드, 감산 성분, 경계값과 부분 투명도 수치 결과를 대조한다.
    - [x] P61-05-f2. ExtGState의 `BM` 이름·대체 목록과 합성기를 경로·이미지·패턴·음영에 연결한다. 저장·복원, 클립과 평탄색을 참조 렌더에서 대조한다.
      - [x] P61-05-f2a. `BM` 그래픽 상태와 유효 래스터 경계의 작업 한도를 경로·이미지·일반 음영에 적용한다. 참조 화소, 두 색 모델 및 클립을 확인한다.
      - [x] P61-05-f2b. 타일 패턴과 음영 패턴을 자동 투명도 그룹으로 합성한다. P61-05-f3의 비고립 배경과 녹아웃을 사용하며 패턴의 내부·외부 혼합 상태를 확인한다.
        - [x] P61-05-f2b1. 모든 타일을 단일 투명도 그룹으로 합성하고 Normal 전용 셀의 밀집 반복을 유지한다. 내부 혼합과 외부 불투명도, 중첩 셀을 대조한다.
        - [x] P61-05-f2b2. 음영 패턴에 비고립 녹아웃 그룹을 적용하고 Background 및 내부 BM·알파를 활성화한다. 음영과 배경의 중첩을 독립적으로 확인한다.
    - [x] P61-05-f3. 쪽과 폼의 투명도 그룹, 고립·비고립 배경, 녹아웃과 그룹 색 공간을 연결한다. 중첩 그룹과 경계·알파를 쪽 및 독립 표본에서 검증한다.
      - [x] P61-05-f3a. 쪽은 투명 배경에 구성한 뒤 흰색과 합성한다. 고립 폼의 경계·중첩, 초기 그래픽 상태 및 최종 불투명도를 쪽 렌더에서 대조한다.
      - [x] P61-05-f3b. 비고립 폼의 배경을 복사하되 그룹의 누적 알파와 색 결과에서 배경 기여를 제거한다. Normal과 내부 혼합 모드의 중첩을 검증한다.
      - [x] P61-05-f3c. 녹아웃의 모양과 불투명도를 독립 추적하고 중첩 그룹에서 바른 초기 배경을 적용한다. 평탄·부분 모양과 알파가 0인 객체를 확인한다.
      - [x] P61-05-f3d. 쪽·그룹의 상속·명시 혼합 색 공간을 적용한다. 장치 및 보정·ICC 프로세스 성분, 유효하지 않은 색 공간과 배경 변환을 검증한다.
        - [x] P61-05-f3d1. DeviceGray·DeviceRGB·DeviceCMYK 혼합 값과 상속·비고립 배경을 장치 성분으로 합성한다. 같은 CMYK 획과 채우기의 K 보존, 다른 그룹으로 나가는 색 변환을 독립 화소로 확인한다.
        - [x] P61-05-f3d2. 보정 및 양방향 ICC 프로세스 색 공간과 장치 기본 대체를 연결한다. 잘못된 공간과 행렬, 그라데이션과 래스터 원본 성분을 검증한다.
          - [x] P61-05-f3d2a. CalGray·CalRGB와 양방향 프로세스 ICC의 명시·기본 대체 공간으로 단색을 합성하고 역변환한다. Lab·특이 행렬·일방향 ICC의 그룹 지정을 거부한다.
          - [x] P61-05-f3d2b. 음영·이미지의 원래 프로세스 성분을 그룹 계산까지 전달한다. 보간·알파와 결합한 화소를 확인한다.
    - [x] P61-05-f4. 그래픽 상태 소프트 마스크를 마스크 폼, Alpha·Luminosity, 배경색·전달 함수, `None` 및 알파 원본 처리에 연결한다. 변환한 마스크와 적용 구간을 대조한다.
      - [x] P61-05-f4a. Alpha 마스크 폼과 설정 당시 CTM, BBox, 전달 함수 및 None을 적용한다. 경로·그룹·패턴의 외부 마스크와 q/Q, AIS의 알파·모양을 검증한다.
      - [x] P61-05-f4b. Luminosity 그룹의 색 공간과 BC를 이용해 색을 명도로 변환한다. 고립·비고립, 초기 배경, BBox 바깥과 잘못된 프로파일·성분을 검증한다.
      - [x] P61-05-f4c. 이미지의 명시 마스크·색상 키·SMask·JPX 알파와 그래픽 상태 마스크의 우선순위를 연결한다. 녹아웃의 AIS true·false에서 모양과 불투명도를 확인한다.
    - [x] P61-05-f5. 필터·이미지 소프트 마스크·패턴·벡터와 그룹 혼합, 손상 입력·공유 작업 한도를 JRE 6과 독립 렌더에서 검증한다.
      - [x] P61-05-f5a. 채우기와 획을 함께 내는 연산은 내부 교차에서 획이 우선하는 단일 표식으로 합성한다. 부분 알파의 교차점에서 외부 BM과 마스크를 한 번 적용하는지 확인한다.
      - [x] P61-05-f5b. 필터·이미지·타일·벡터와 투명도 그룹을 한 쪽에서 참조 렌더와 대조한다. 순환 소프트 마스크와 공유 계층·작업 한도를 검증한다.
- [x] P61-06. 글꼴과 텍스트를 처리한다.
  - [x] P61-06-a. 단순 글꼴과 인코딩: 표준 14 글꼴의 대체 글꼴과 폭, Type1(eexec·charstring), TrueType(glyf), Type3, Standard·WinAnsi·MacRoman·PDFDoc 인코딩과 Differences, 글리프 이름.
    - [x] P61-06-a1. 표준 14 폭과 내장 부호, 기본 인코딩·Differences와 Adobe Glyph List를 해석한다. AFM 원본 고지, 명명 규칙과 차이 배열 오류를 확인한다.
    - [x] P61-06-a2. 단순 글꼴의 폭·글리프 선택을 BT/ET, 행렬, 간격과 텍스트 표시 연산에 연결한다. 표준 글꼴 대체와 명시 폭의 위치를 검증한다.
    - [x] P61-06-a3. Type1 eexec·CharStrings의 내장 글리프 프로그램과 인코딩을 처리한다. 암호화 구간, 서브루틴·곡선·잘림을 확인한다.
      - [x] P61-06-a3a. Type1 FontFile의 선언 구간과 eexec·lenIV, 내장 Encoding, CharStrings·Subrs 자료를 읽는다. 이진·16진 암호 자료와 잘린 목록을 검증한다.
      - [x] P61-06-a3b. charstring의 상대 경로·폭·서브루틴·합성 글리프를 실행해 내장 외곽선을 쪽에 그린다. 곡선·Flex·재귀 한도와 PDF 글리프 위치를 검증한다.
    - [x] P61-06-a4. TrueType 단순·복합 glyf를 읽어 내장 글리프를 그린다. 문자 매핑, 반복 플래그·복합 변환·경계를 검증한다.
      - [x] P61-06-a4a. sfnt 디렉터리, head·maxp·loca·hmtx 및 Unicode·Mac·Symbol cmap을 검증한다. 짧은·긴 위치와 경계 밖 테이블을 대조한다.
      - [x] P61-06-a4b. glyf의 단순·복합 외곽선을 내장 FontFile2로 그린다. 반복 플래그·점 연결·복합 성분 변환·순환 거부와 PDF 폭을 검증한다.
    - [x] P61-06-a5. Type3 CharProcs·FontMatrix·폭과 색 제약을 콘텐츠 범위에 연결한다. 글리프의 자원·경계·재귀 거부를 확인한다.
  - [x] P61-06-b. 복합 글꼴: CFF·Type1C·CIDFontType0, CIDFontType2, OpenType, 내장·사전 정의 CMap.
    - [x] P61-06-b1. PdfCMap에서 가변 길이 코드 공간과 CID 단일·범위·notdef 매핑, UseCMap의 상속·순환을 검증한다. 1~4바이트와 잘못된 범위·길이, 상위 매핑 덮어쓰기를 확인한다.
    - [x] P61-06-b2. 버전과 라이선스를 확인한 사전 정의 CMap 자료와 Identity-H/V를 연결한다. 일본어·중국어 간체/번체·한국어의 실제 코드→CID와 세로 모드를 검증한다.
    - [x] P61-06-b3. Type0·CIDFontType2, CIDToGIDMap과 DW/W 및 DW2/W2를 글리프 선택·가로/세로 배치에 연결한다. 명시 폭·원점·다중 바이트와 끊긴 매핑을 대조한다.
    - [x] P61-06-b4. CFF1 INDEX·DICT·Charset·Encoding·FDSelect·Private DICT를 읽고 구역과 잘림을 검증한다. 단순 Type1C와 CIDFontType0C에 필요한 Name·CID 키를 확인한다.
      - [x] P61-06-b4a. CFF1 헤더·INDEX·DICT와 지역/전역 서브루틴·FDSelect를 해석한다. 바이트 범위, 실수 피연산자와 글리프별 글꼴 행렬을 확인한다.
      - [x] P61-06-b4b. CFF1 표준 SID와 Charset·Encoding을 GID·이름·CID에 연결한다. 사전 정의·직접·범위·보충 자료와 잘못된 길이·색인을 확인한다.
    - [x] P61-06-b5. Type2 charstring의 폭·선·곡선·힌트 마스크·서브루틴·합성 글리프를 해석한다. 합성 자료와 공개 CFF 글꼴의 외곽선, 재귀와 명령 한도를 검증한다.
      - [x] P61-06-b5a. Type2 폭·직선·베지어·힌트 마스크 및 지역·전역 서브루틴을 해석한다. 제어점·호출 범위·잘림과 작업 한도를 확인한다.
      - [x] P61-06-b5b. Type2 스택·산술·Flex·endchar 합성을 연결한다. Nimbus Roman과 Source Han Sans KR에서 외곽선과 작업 한도를 검증한다.
    - [x] P61-06-b6. CFF1 단순·복합 글꼴 및 sfnt OpenType을 FontFile3에 연결한다. CFF1·glyf 내장 PDF를 참조 화소와 비교하고 선택할 수 없는 외곽선의 처리를 확인한다.
  - [x] P61-06-c. ToUnicode와 텍스트 추출(복사·찾기의 기반), 텍스트 렌더링 모드(클립 포함), 누락 글꼴의 대체.
    - [x] P61-06-c1. 단순 글꼴의 MacExpertEncoding과 ToUnicode의 bfchar·bfrange 및 UTF-16BE 문자열·UseCMap을 해석한다. 직접·범위·배열·보충 문자와 손상 자료를 검증한다.
    - [x] P61-06-c2. 쪽 텍스트 추출을 텍스트 연산에 연결한다. ToUnicode 우선순위와 이름·CID 유니코드 대체, 표시 순서와 줄바꿈을 검증한다.
      - [x] P61-06-c2a. 쪽과 폼의 텍스트 연산을 래스터 없이 읽는다. ToUnicode 우선, 이름·CID 보조 매핑, OCR과 줄 경계를 검증한다.
      - [x] P61-06-c2b. 표시 콘텐츠 ActualText와 PDFDocEncoding·UTF-16 텍스트 문자열을 해석한다. 중첩 범위와 텍스트 없는 대체 콘텐츠를 검증한다.
    - [x] P61-06-c3. 누락 글꼴의 유니코드 기반 대체를 적용한다. 가로·세로 위치와 원래 PDF 폭을 유지하면서 대응 문자를 선택하는지 확인한다.
    - [x] P61-06-c4. 획·채우기·보이지 않음·ET 텍스트 클립과 광역 투명도에서 글리프 결합을 확인한다. 모든 렌더링 모드, 빈 외곽선과 q/Q 복원을 검증한다.
      - [x] P61-06-c4a. PdfText와 PdfGraphics에서 Tr 0–7 및 자르기 적용 순서를 구현한다. 내장 사각형 글리프로 색·획·자르기와 그래픽 상태 복원을 대조한다.
      - [x] P61-06-c4b. ExtGState TK와 암시적 텍스트 그룹을 연결한다. 겹친 글리프에서 TK의 두 값과 내부·외부 그래픽 상태를 확인한다.
- [x] P61-07. 주석과 문서 구조를 처리한다. 주석 외형 스트림, 링크 주석(문서 안 이동, 외부 URL), 개요, 페이지 레이블을 다룬다.
  - [x] P61-07-a. PdfPageLabels와 카탈로그에서 숫자 트리의 범위, 접두어, 시작값 및 다섯 번호 양식을 연결한다. 범위 전환·유니코드·잘못된 값과 길이 한도를 검증한다.
  - [x] P61-07-b. PdfNavigation에서 명시 목적지와 이름 트리·구형 이름 사전, 문서 내부 GoTo 및 URI 동작을 읽는다. 여덟 보기 양식과 참조 세대·상대 URI를 확인한다.
  - [x] P61-07-c. PdfOutline에서 개요 트리의 제목·순서·중첩·펼침 상태와 이동을 읽는다. 비어 있는 목적지, 잘못된 연결, 순환 및 작업 한도를 검증한다.
  - [x] P61-07-d. PdfAnnotations에서 링크의 사각형·사변형과 표시 조건을 읽고 주석 AP 외형을 쪽 콘텐츠 뒤에 그린다. BBox·Matrix의 변환, AS 상태 선택, 숨김·인쇄, 읽기 전용 양식 값과 캐시 범위를 검증한다.
    - [x] P61-07-d1. 쪽의 주석 배열과 링크 활성 영역, 표시·인쇄·읽기 전용 조건을 해석한다. 겹친 링크·사변형·기하·표시 정책과 읽기 한도를 검증한다.
    - [x] P61-07-d2. 저장한 AP의 보통 외형과 AS 상태를 선택해 PdfPageRenderer에서 그린다. 외형 Matrix와 BBox, 고정 배율·회전, 선택 콘텐츠, 양식 값과 AP 없는 경우를 검증한다.
      - [x] P61-07-d2a. N 외형·AS 상태·BBox와 Matrix를 전용 폼으로 그린다. 쪽 콘텐츠 위 합성, 선택 콘텐츠, 보기·인쇄와 고정 배율·회전을 확인한다.
      - [x] P61-07-d2b. 위젯의 상속 값과 외형 대체를 연결하고 AP 없는 링크의 기본 테두리를 표시한다. 필드 순환, 텍스트·선택·버튼 값, 색·획과 외형 우선순위를 확인한다.
        - [x] P61-07-d2b1. PdfFormField에서 위젯과 상위 필드의 값·양식 플래그·표시 특성을 찾는다. 상속, 선택 값의 표시 이름 및 AS의 우선순위를 확인한다.
        - [x] P61-07-d2b2. PdfAnnotationFallback에서 외형이 저장되지 않은 필드의 값과 링크 테두리를 그린다. 양식 정렬·클립, 기본 외형, AP 우선과 테두리 색·폭·점선을 검증한다.
- [x] P61-08. JRE 6에서 참조 화소와 비교하고(허용 오차의 근거 기록) 손상·악성 입력의 한도와 성능을 검증한 뒤 P61을 완료 처리한다.
  - [x] P61-08-a. tools/pdfcheck에서 Java 6 렌더·참조 PNG 비교·연속 쪽 측정 명령을 제공한다. 고정 DPI·쪽 번호·화소 허용치, 실패 코드·크기 한도 및 사용 문서를 검증한다.
  - [x] P61-08-b. 20쪽 혼합 PDF와 독립 참조로 첫 표시·연속 쪽·최대 래스터·취소·손상 입력을 실측한다. JRE 6 Maven 전체 회귀와 선택 모듈의 결과를 기록한다.
    - [x] P61-08-b1. 20쪽 합성 문서의 화면·참조 화소·시간과 400만 화소·취소·잘린 입력을 검증한다.
    - [x] P61-08-b2. Maven 전체 회귀와 선택 모듈 JAR를 검증하고 P61을 마친다.

### P62. PDF 뷰어 컴포넌트와 PDF 콘텐츠 표시

선행 작업: P57, P58, P59, P61. 사용자 요구: PDF 뷰어 컴포넌트 클래스를 제공하고, PDF 주소로 이동하거나 iframe·대화상자에 PDF를 열면 다운로드하지 않고 그 자리에 표시한다. PDF에는 쪽 번호 입력칸, 이전 쪽, 다음 쪽, 확대, 축소, 다운로드, 인쇄 단추를 보이며, 컨텍스트 메뉴에서 다운로드할 수 있어야 한다.

- [x] P62-01. 공개 API와 브라우저 연결 방식을 `docs/API_CONTRACT.md`에 확정한다. 기본안은 다음과 같다.
  - `PdfViewer`: PDF 모듈의 공개 컴포넌트(`JPanel` 상속)이다. 원본 지정(URL, `File`, 바이트), 쪽 이동, 확대 비율(폭 맞춤·쪽 맞춤 포함), 인쇄, 저장, 리스너, `dispose()`를 제공한다.
  - SwingWebPanel: PDF 모듈을 선택적으로 쓰는 메서드(예: `isPdfModuleAvailable()`, `setPdfModuleEnabled(boolean)`)와 기본값을 정한다.
  - 표시 방식: 최상위·iframe·팝업의 PDF는 생성 문서 안의 PDF 대체 요소와 UA 도구 모음으로 그린다(Chromium의 PDF 문서와 같은 구조). `embed`·`object`의 `application/pdf`도 같은 경로로 표시할지 정한다. 쪽 번호 입력칸의 편집은 기존 폼 컨트롤 편집 경로를 사용한다.
  - 모듈이 없거나 비활성이면 지금처럼 다운로드한다.
- [x] P62-02. `PdfViewer`를 구현한다. 연속 스크롤 보기, 백그라운드 그리기와 쪽 이미지 캐시, 쪽 번호 입력칸·이전·다음·확대·축소·다운로드·인쇄 단추, 키보드, 우클릭 다운로드, 암호 입력, 인쇄(`java.awt.print`, 원본 쪽 크기)를 제공한다. 텍스트 선택·복사와 찾기를 넣을지 정한다.
  - [x] P62-02-a. PdfViewer의 원본 수명, 비동기 열기·암호 재시도와 공개 상태를 구현한다. URL·File·바이트 원본, 연속 지정·취소 및 폐기를 시험한다.
  - [x] P62-02-b. 연속 쪽 표시, 가시 쪽 캐시와 확대·맞춤, 쪽 번호·레이블과 키보드 이동을 연결한다. 스크롤·렌더 취소·페이지 화소를 확인한다.
  - [x] P62-02-c. 원본 저장·PDF 페이지 인쇄, 문서 안 링크와 외부 링크 전달, 현재 쪽 텍스트 복사·찾기를 구현한다. 원본 동일성·인쇄 크기와 상호작용을 검증한다.
    - [x] P62-02-c1. 원본 저장과 PDF Pageable 인쇄를 연결한다. 열린 원본과 무관한 작업 수명, 교체 저장 파일, 원본 용지·크롭·인쇄 주석을 검증한다.
    - [x] P62-02-c2. 문서 내부·외부 링크와 우클릭, 추출 텍스트 복사·찾기를 연결한다. 페이지 표시 좌표 변환과 이동·전달 및 오래된 결과의 폐기를 검증한다.
- [x] P62-03. 브라우저에 연결한다. P58의 판정에 PDF를 더하고 최상위·iframe·팝업 표시, 도구 모음, 링크 주석의 이동 정책, 컨텍스트 메뉴의 다운로드·인쇄, 이력·새로고침, 수명을 처리한다.
  - [x] P62-03-a. 브라우저의 선택 공급자, PDF 판정·응답 보관과 생성 문서를 연결했다. MIME·첨부·모듈 유무·캐시를 검증했다.
    - [x] P62-03-a1. 브라우저 소유 PdfProvider 계약과 선택 모듈 메서드를 구현한다. PDF 모듈의 원본 열기·암호·쪽·링크·인쇄 공급 경계와 미설치 동작을 검증한다.
    - [x] P62-03-a2. 콘텐츠 판정과 탐색의 PDF 응답 보관 및 생성 문서를 구현했다. 첨부·꺼진 모듈의 다운로드, 본문 보존·파서 연결을 검증했다.
  - [x] P62-03-b. 생성 문서의 PDF 대체 영역·도구 모음·링크·메뉴를 표시하고 입력과 인쇄를 연결했다. 페이지 이동·확대와 원본 저장을 검증했다.
    - [x] P62-03-b1. 생성 문서 런타임에서 PDF를 열고 쪽·확대·암호 입력과 링크를 처리했다. 다른 화소의 두 쪽과 탐색에 따른 교체를 검증했다.
    - [x] P62-03-b2. 도구 모음·컨텍스트 메뉴와 브라우저 인쇄 진입점에서 원본 저장과 PDF 인쇄를 연결했다. 원본 바이트와 인쇄 쪽을 검증했다.
  - [x] P62-03-c. iframe·팝업의 독립 PDF 뷰와 수명을 검증한다. 응답 정책·이력·새로고침과 프레임 내 입력을 확인한다.
    - [x] P62-03-c1. 서로 다른 PDF를 iframe 두 개에 표시한 뒤 부모를 교체한다. HTTP PDF 응답의 색상 화소와 부모의 URL·원문·이력 보존을 `PdfBrowserIntegrationTest`에서 확인한다.
    - [x] P62-03-c2. 프레임 PDF의 교체·제거 후 수명, 입력·다운로드 정책과 새로고침, 팝업의 공급자 상속·독립 탐색·수명을 통합 시험으로 확인한다.
      - [x] P62-03-c2a. 팝업에서 HTTP PDF를 열어 공급자 설정 상속, 페이지 이동과 팝업 폐기 후 부모 상태를 `PdfBrowserIntegrationTest`의 실제 Swing 조작으로 확인한다.
      - [x] P62-03-c2b. 프레임 PDF의 교체·제거 후 수명, 입력·다운로드 정책과 새로고침을 확인한다.
        - [x] P62-03-c2b1. iframe 내 PDF의 다음 쪽 단추와 강제 새로고침을 실제 Swing 입력·화소 및 부모 이력으로 확인한다. 구현·시험 파일은 `PdfBrowserIntegrationTest`다.
        - [x] P62-03-c2b2. 프레임 교체·제거 후 원본 해제, 편집 입력과 다운로드·응답 정책을 확인한다.
          - [x] P62-03-c2b2a. 프레임 안 PDF의 쪽 레이블을 실제 편집기로 입력해 해당 쪽 화소를 확인한다. 중첩 프레임 위치·클리핑·스크롤과 제거 시 편집기 폐기도 시험한다. 시험 파일은 `PdfBrowserIntegrationTest`다.
          - [x] P62-03-c2b2b. 프레임 교체·제거 후 원본 해제와 다운로드·응답 정책을 검증한다.
            - [x] P62-03-c2b2b1. 1 MiB를 넘는 PDF를 iframe에서 교체하고 파일 스풀과 PDF 핸들의 해제를 확인한다. `PdfBrowserIntegrationTest`에서 실제 화소와 원본 수명을 검증한다.
            - [x] P62-03-c2b2b2. iframe의 첨부 응답과 다운로드 버튼에 샌드박스 정책을 적용하고 원본 바이트 및 부모 상태를 검증한다.
              - [x] P62-03-c2b2b2a. PDF 도구 모음 다운로드를 샌드박스 허용·거부에서 누르고 응답 원본과 부모 상태를 확인한다. 시험 파일은 `PdfBrowserIntegrationTest`다.
              - [x] P62-03-c2b2b2b. iframe의 첨부 PDF 응답을 샌드박스 허용·거부에서 요청하고 다운로드 및 이전 프레임 문서 유지 여부를 검증한다.
              - [x] P62-03-c2b2b2c. iframe PDF의 우클릭 다운로드·인쇄 메뉴와 프레임 교체 후 오래된 다운로드 명령을 검증한다. `PdfBrowserIntegrationTest`에서 실제 Swing 입력을 쓴다.
              - [x] P62-03-c2b2b2d. iframe PDF의 내부 목적지와 외부 링크를 눌러 프레임만 이동하고 부모 URL·이력이 유지되는지 확인한다. 시험 파일은 `PdfBrowserIntegrationTest`다.
- [x] P62-04. 데스크톱 앱과 배포판(P56)에 PDF 모듈을 넣고 설정에서 켜고 끌 수 있게 한다.
  - [x] P62-04-a. `desktop-pdf` 선택 프로필과 실행 JAR 조립에 PDF 모듈을 연결한다. 모듈 유무에 따른 JAR 내용과 JRE 6 기동, PDF 리소스·라이선스 포함을 확인한다. 파일은 `desktopapp/pom.xml`, `desktopapp/src/assembly/app.xml`이다.
  - [x] P62-04-b. PDF 표시 설정을 기본 활성화하고 모듈이 없을 때는 사용하지 않는다. 설정 저장·취소·재시작과 기존 탭·새 탭·팝업 적용을 JRE 6에서 검증한다. 파일은 `Settings`, `SettingsDialog`, `BrowserTab`과 데스크톱 시험이다.
  - [x] P62-04-c. 배포 스크립트가 PDF와 비디오를 모두 포함하고 PDF 자료의 고지를 배포하도록 한다. Windows ZIP·Linux tar.gz 구성과 런처·실행 JAR을 검증하고 사용 문서를 갱신한다.
- [x] P62-05. JRE 6에서 자동 시험(실제 AWT 이벤트, 화소, 가짜 인쇄 시스템), 실제 창 확인, PDF 프린터로의 실제 인쇄를 검증했다. 계약, 기능 표, README와 라이선스 고지를 대조했다.
  - [x] P62-05-a. PDF·비디오 포함 Maven 전체 모듈 회귀를 JRE 6에서 실행하고 모듈별 통과·건너뜀과 TLS 서버 환경을 기록했다.
    - [x] P62-05-a1. 닫힌 창이 탭 컴포넌트를 붙잡지 않도록 연결을 끊고 창을 보관한 상태의 페이지 수거와 데스크톱 전체 회귀를 확인했다.
  - [x] P62-05-b. JRE 6 데스크톱의 실제 창에서 PDF 문서와 도구 모음·설정 변경을 확인한다. 화면 상태와 사용한 입력을 기록한다.
  - [x] P62-05-c. 비표준 원본 크기의 문서를 PDF 작성 장치로 실제 출력하고 결과 쪽·내용을 확인했다.
    - [x] P62-05-c1. `tools/uicheck`에 두 쪽 크기·색의 PDF 생성과 PDF 문서 인쇄 단계를 추가하고 JRE 6 실제 프린터 출력과 쪽 내용을 확인한다.
    - [x] P62-05-c2. 서로 다른 원본 용지 크기를 보존하는 인쇄 경로를 확인하고 출력 PDF의 쪽 치수를 검증했다. Microsoft Print to PDF의 제약과 브라우저·독립 뷰어의 PostScript 경로를 기록했다.
      - [x] P62-05-c2a. 동일 프린터에서 Letter·A4 혼합 문서와 비표준 크기 문서를 비교하고 공개 용지 목록 및 `validatePage` 결과를 `tools/uicheck`으로 확인한다.
      - [x] P62-05-c2b. 공개 Java 6 스트림 인쇄와 PDF 작성 장치에서 비표준 용지의 실제 출력을 검증했다.
        - [x] P62-05-c2b1. `tools/uicheck`의 공개 사용자 정의 용지 속성과 실제 PDF 출력을 비교했다. 현재 Microsoft PDF 프린터는 해당 속성을 지원하지 않으며 A4로 출력한다.
        - [x] P62-05-c2b2. 브라우저와 독립 뷰어의 원본 용지 크기를 Java 6 PostScript 스트림과 Ghostscript PDF 작성 장치로 보존했다. 두 쪽의 치수 및 색을 검증했다.
  - [x] P62-05-d. PDF 공개 계약·기능 표·사용자 문서와 제3자 고지를 구현 및 검증 결과에 맞춰 대조했다.
    - [x] P62-05-d1. PDF 뷰어·브라우저·데스크톱 사용법, 검증 범위와 비표준 용지 제약을 문서화하고 배포 라이선스 고지를 대조했다.
    - [x] P62-05-d2. 스트림 인쇄를 검증한 뒤 공개 계약과 P62 전체 완료 조건을 대조했다.

### P63. HTML5test 미지원 항목 해소

선행 작업: P22, P34, P54, P56~P62. 2026-12-14 사용자 요구: 브라우저 컴포넌트와 데스크톱 앱으로 [HTML5test](https://html5test.co/)에 접속했을 때, 사용자가 명시적으로 지원하지 않는다고 적은 기능과 Java의 한계로 구현할 수 없는 기능을 제외한 모든 항목이 지원으로 표시되어야 한다. 같은 날 사용자 결정: JPEG XL, HEIC, JPEG XR을 구현 대상에 넣는다(P00-07의 판정 대상 원칙 변경). 데스크톱 앱은 비디오 모듈을 사용할 수 있으면 비디오 재생 설정을 기본으로 켠다. 사이트가 지원하지 않는다고 표시한 행의 진위와 판정 근거는 [P63 기록](docs/progress/html5test.md)에 있다. 같은 날 사용자가 P63-04에서 User-Agent 정책과 URL 스킴 정책을 바꾸었다. 사용자가 상단 "목표 - 지원 기능"의 지원 스킴 목록에 `data:`, `javascript:`를 추가하고 `setUserAgent`·`getUserAgent` 설명을 새 정책으로 고쳤다. 이 계획과 `docs/API_CONTRACT.md`, `docs/FEATURE_MATRIX.md`는 상단의 새 문구를 따른다.

사이트는 대부분 API의 존재만으로 감지한다. 각 작업은 해당 규격의 동작을 시험으로 검증해야 하며, 호출해도 아무 일도 하지 않는 객체를 노출해 사이트만 통과시키지 않는다. 사용자 명시 미지원 항목(3D 가속·WebGL·WebGPU, AV1·VP9·VP8 외 비디오 코덱, 허용 목록 밖 URL 스킴)과 Java 한계로 제외한 장치·외부 서비스 API(EXC-17)는 계속 No로 남는다.

- [x] P63-01. HTML5test 검사 도구와 진위 확인. 입력: JRE 6u45의 컴포넌트 기본 구성, 비디오 모듈 활성 구성, 플랫폼 표기 UA 구성과 데스크톱 앱 기본 설정으로 연 실제 사이트. 기대: 사이트가 표시한 점수와 결과 행을 그대로 기록하고 실패 행마다 실제 동작을 확인 식으로 대조. 구현: `tools/html5test`(Java 6, AGENTS.md·README.md 포함). 완료(2026-12-14): 컴포넌트와 데스크톱 모두 401/588점, 126행이 missing이다. 비디오 모듈을 켜면 WebM VP8·AV1이 통과한다. 플랫폼 표기 UA에서는 413점으로 드래그 앤 드롭·편집 25행이 통과한다. 판정은 미구현 49행(묶음 1행 포함), 사이트 오판 25행, 결정 필요 20행, 사용자 명시 미지원 16행, Java 한계 후보 4행, `canPlayType` 확신도 차이 3행, 설정 기본값 2행, `data:` 스킴 의존 5행(그중 `img.width` 결함 1행, 디코더 없음 2행), 사이트 비규격 검사·규격 삭제 각 1행이다.
- [x] P63-02. 데스크톱 앱의 비디오 재생 기본값(사용자 결정 2026-12-14: 모듈을 사용할 수 있으면 켜짐). 입력: 비디오 모듈을 넣은 실행 JAR과 넣지 않은 JAR, 설정 파일 없음, 이전 판이 저장한 `media.videoPlayback` 값, 사용자가 직접 끈 값. 기대: 모듈을 사용할 수 있으면 기본 켜짐이고 사용자가 명시적으로 고른 값은 유지한다. 모듈이 없으면 설정 컨트롤을 비활성화하고 꺼짐으로 동작한다. 이전 판이 기본값으로 저장한 `false`와 사용자가 끈 `false`를 구분하는 방법을 정해 기록한다. 구현: `desktopapp` `model.Settings`, `ui.SettingsDialog`, `ui.BrowserTab`, `desktopapp/README.md`, `docs/progress/desktopapp.md`·`dist.md`. 완료 조건: JRE 6 데스크톱 시험과 `tools/html5test --mode desktop`에서 WebM VP8·AV1 행 통과.
- [x] P63-03. 확인된 실제 결함과 차이를 고친다.
  - [x] P63-03-a. `HTMLImageElement.width`·`height` IDL. 현재 `DomInterfaces`가 콘텐츠 속성의 단순 반영(`r:width::uint`)으로 정의해 속성이 없으면 0이다. 입력: 속성 없는 문서 밖·안 이미지, CSS로 크기를 바꾼 이미지, `srcset` 밀도, 깨진 이미지, `display:none`, 대입. 기대: HTML5 2014 §4.7.1대로 렌더링 중이면 렌더링 크기, 아니면 밀도 보정 고유 크기, 둘 다 없으면 0이며 대입은 속성에 반영. 구현: `js.dom.DomInterfaces`, `js.host.ElementExtras`·`ImageLoads`, 레이아웃 조회. 완료 조건: 실제 Swing 페이지 시험과 기존 이미지 회귀 통과.
  - [x] P63-03-b. FLAC의 `canPlayType`과 MP4 안의 FLAC. 입력: `audio/flac`, `audio/x-flac`, `audio/mp4; codecs="flac"`, `fLaC` 표본 항목과 `dfLa` 상자를 가진 MP4. 기대: FLAC 형식은 `"probably"`, MP4 FLAC 재생과 탐색. 구현: 미디어 형식 판정, `media.audio.mp4`, `media.audio.flac`. 완료 조건: 독립 인코더가 만든 MP4 FLAC의 PCM 비교와 `canPlayType` 시험.
  - [x] P63-03-c. 비디오 모듈 활성 시 `video/webm; codecs="vp9"`이 `"maybe"`다. VP Codec ISO Media File Format Binding과 Chromium의 짧은 코덱 문자열 처리를 확인하고, 지원하지 않는 Profile 1·3(4:4:4, 4:2:2, 4:4:0)을 구현할지 짧은 문자열을 Profile 0으로 해석할지 정한다. 구현: `video` 모듈의 형식 판정과 필요 시 VP9 디코더. 완료 조건: 정한 판정의 시험과 html5test `video.codecs.webm.vp9` 통과.
- [x] P63-04. 사용자 결정이 필요한 항목을 확인한다. 완료(2026-12-14): 결정은 아래 하위 항목에 기록하고 구현할 작업을 P63-13에 추가했다.
  - [x] P63-04-a. User-Agent 정책(사용자 결정 2026-12-14). 기본 UA `swingwebpanel/0.4`에는 운영체제 정보가 없어 사이트의 WhichBrowser가 데스크톱으로 판정하지 못하고, 구현된 드래그 앤 드롭·편집 25행(12점)을 UNCONFIRMED로 처리했다. 결정: User-Agent는 항상 `swingwebpanel/<메이저>.<마이너> (<운영체제 정보>)`로 시작한다(예: `swingwebpanel/0.4 (Windows NT 10.0; Win64; x64)`, 버전과 운영체제 정보는 실행 환경에서 구함). `setUserAgent`로 지정한 값은 이 앞부분 뒤에 공백 하나를 두고 붙는 `<추가사항>`이며 기본값은 빈 문자열이다. 앞부분은 바꿀 수 없고 `getUserAgent()`는 `<추가사항>`만 반환한다(상단 "목표 - 지원 기능"의 사용자 수정 문구). 구현은 P63-13-a.
  - [x] P63-04-b. URL 스킴 정책(사용자 결정 2026-12-14). 사이트는 `svg.image`, `canvas.webpLoad`·`avif`·`jxl`·`heic`를 `data:` URL로 감지한다. 결정: URL 지원 정책을 바꿔 `data:`와 `javascript:`를 지원 스킴에 추가한다. 구현은 P63-13-b·c.
  - [x] P63-04-c. 장치·외부 서비스 API(사용자 결정 2026-12-14: 제외). Geolocation, DeviceOrientation·DeviceMotion, Generic Sensor, Gamepad, Web Bluetooth·USB·NFC, WebAuthn 인증 장치, Payment Request, Push는 Java 한계로 제외하고 기능 표 EXC-17에 기록했다.
  - [x] P63-04-d. 기존 예외의 재판정(사용자 결정 2026-12-14: Java 한계가 아닌 것은 작업 대상). 음성 합성·인식(EXC-09)과 국제화 API `Intl`(EXC-16)은 순수 Java로 구현할 수 있으므로 P63-13-e·f·g로 추가했다.
  - [x] P63-04-e. 폐기·비규격 감지 항목을 분류한다. 캔버스 히트 영역(EXC-08)과 OffscreenCanvas 2D의 `instanceof CanvasRenderingContext2D` 호환은 P63-13-h·i에서 다룬다. 2026-12-15 상단 요구에 따라 Web SQL은 명시적 미지원(P63-13-j, EXC-18), FileSystem API는 Java 호스트 메서드로 켤 수 있는 기본 비활성 구현(P63-13-k, STO-05)으로 정한다.
- [ ] P63-05. 이미지 형식과 캔버스 출력(JPEG XL·HEIC·JPEG XR은 2026-12-14 사용자 결정). 각 형식은 `<img>`, CSS 이미지, 캔버스 `drawImage`, `createImageBitmap`에 연결하고 기능 표 8.1절에 행을 추가한다.
  - [ ] P63-05-a. JPEG XL 디코더(`image/jxl`). 입력: 모듈러·VarDCT, 무손실, 애니메이션, 알파, 16비트, 손상 입력. 기대: 독립 디코더 출력과 화소 일치. 먼저 ISO/IEC 18181의 입수 가능한 판본과 이용 조건을 확인해 기록한다.
    - [x] P63-05-a1. 위원회의 18181 각 판본과 공개 개요·참조 소프트웨어의 이용 조건을 조회한다. 판본, 조회 결과, 공개·제한 자료를 docs/progress/html5test.md에 기록했다.
    - [ ] P63-05-a2. 규범 본문·적합성 자료를 확보하고 ISO BMFF의 jxlc·jxlp 및 독립 코어 스트림을 해석한다. 섹션 순서·길이·손상 및 분할 스트림 재조립을 독립 자료로 검증한다.
      - [x] P63-05-a2-a. `media.image.jpegxl.JpegXlContainer`에서 독립 코어의 서명과 ISO/IEC 18181-2 컨테이너의 `jxlc`·`jxlp`를 읽는다. 독립 인코더의 입력과 동일한 코어를 추출하고 상자 확장 길이·EOF 길이, 메타데이터, 버전 0·1의 색인 순서, 중복·누락·잘림을 JRE 6에서 검증했다. 공개 적합성 자료 3개에서 추출 전후 참조 복호 화소가 동일했다.
      - [ ] P63-05-a2-b. Part 1 본문과 Part 3 적합성 자료를 확보하고 코어 헤더의 비트 읽기, 크기, 방향과 레벨 제약을 검증한다. 서로 다른 차원·방향·잘림 입력을 독립 이미지 메타데이터와 대조한다.
        - [x] P63-05-a2-b1. `JpegXlBits`와 `JpegXlImageHeader`에서 Part 1 B.2·D.1~D.3의 비트 순서와 크기·방향을 읽는다. 참조 영상 4개의 저장·표시 크기, 종횡비 및 크기 구간, 헤더 잘림과 화소 한도를 JRE 6에서 검증했다.
        - [x] P63-05-a2-b2. Part 1 레벨과 Part 2 `jxll`의 관계를 검증하고, 코어 메타데이터를 계속 읽을 수 있도록 기본·추가 필드 경계를 연결한다. 레벨 기본값·유효 참조·손상 입력을 대조했다.
          - [x] P63-05-a2-b2-a. `JpegXlContainer`에서 `jxll` 위치·길이·중복과 기본 레벨을 확인하고 `JpegXlLevel`의 치수·화소 한도를 코어 헤더에 적용한다. 공개 레벨 10 `cmyk_layers`와 합성 레벨 5·10 경계를 JRE 6u45에서 검증했다.
          - [x] P63-05-a2-b2-b. 기본·추가 메타데이터 플래그, 내재 치수·미리보기 크기·애니메이션 시계 읽기를 연결한다. 독립 영상과 합성 헤더로 다음 필드 위치를 확인했다.
        - [ ] P63-05-a2-b3. Part 1 2판의 확보한 발췌 밖 조항과 Part 3 2판 본문을 확인하고 공개 적합성 모음의 파일·기준값·오차 계약과 매핑한다. 공개 자료 범위 내의 하위 구현은 이 확인과 별도로 검증한다.
          - 2026-12-15 확인. IEC의 Part 1·3 전체 본문은 유료 판매 목록에 있고, Part 3 2판 미리보기의 4~6절과 ISO 공식 전자 첨부 주소를 확인했다. 공개 libjxl 모음은 레벨별 목록과 사례별 `test.json`의 오차 한도를 제공한다. `alpha_triangles`의 기준 NPY 파일은 공개 객체와 manifest의 SHA-256이 일치했다. [자료와 검증 절차](docs/progress/html5test.md#jpeg-xl-적합성-자료)
          - 2026-12-16 확인. 공식 전자 첨부에서 온전히 읽을 수 있는 12개 manifest와 고정 공개 모음의 프레임 수·오차 한도·기준 NPY 및 ICC 해시가 일치했다. `alpha_triangles`의 9비트 표본 4,194,304개를 공식 NPY와 대조해 네 채널의 오차 한도를 충족했다. 두 전체 본문은 여전히 확보가 필요하다.
          - 2026-12-16 사용자 결정. JPEG XL 전체 본문과 남은 공식 적합성 검증을 이번 작업에서 생략하고 P64를 진행한다. 수행한 공개 자료 검증 결과를 유지하며 이 항목은 미확인 상태로 기록한다.
    - [x] P63-05-a3. 색·알파·16비트 메타데이터, 엔트로피와 모듈러·VarDCT·프레임 합성을 순수 Java로 연결했다. 독립 참조 화소와 HTML·CSS·캔버스의 네 경로를 검증했다.
      - [x] P63-05-a3-a. `media.image.jpegxl`에서 이미지 메타데이터의 표본 깊이, 추가 채널, 색 부호화, 톤 매핑과 확장 필드를 읽는다. 독립 8·9·16비트 및 부동 소수점, 알파·별색·CMYK, ICC 유무와 잘림 사례에서 메타데이터 및 이어지는 프레임 위치를 확인했다.
        - [x] P63-05-a3-a1. 주 영상의 정수·부동 소수점 깊이와 추가 채널 이름·깊이·알파·별색·CMYK를 읽는다. 독립 적합성 표본 `alpha_triangles`·`cmyk_layers`와 합성 필드의 다음 비트 위치를 JRE 6u45에서 대조했다.
        - [x] P63-05-a3-a2. XYB, 색 부호화, 톤 매핑과 확장 필드를 읽고 ImageMetadata 묶음의 끝을 검증한다.
        - [x] P63-05-a3-a3. 후속 CustomTransformData와 내장 ICC의 길이 및 미리보기를 포함한 프레임 시작 경계를 검증했다.
          - [x] P63-05-a3-a3-a. 사용자 지정 옵신 및 업샘플링의 유한 계수, ICC 예측 기호 수와 ICC가 없는 스트림의 바이트 경계를 검증했다.
          - [x] P63-05-a3-a3-b. ICC 엔트로피를 복원하고 ICC·미리보기가 있을 때 실제 프레임 경계를 대조했다.
            - [x] P63-05-a3-a3-b1. `JpegXlIccProfile`에서 예측 잔차, 태그·재배열·차분 명령을 복원했다. 적합성 manifest의 ICC 해시와 ICC 뒤의 0 정렬을 확인했다.
            - [x] P63-05-a3-a3-b2. 독립 인코더가 만든 Modular 프레임을 사용해 ICC 포함 및 미포함 미리보기 파일을 조합했다. JRE 6u45의 프레임 경계와 libjxl 참조 화면을 대조했다.
        - [x] P63-05-a3-a4. 독립 RGB16·RGBA16·RGB32 부동 소수점의 표본 깊이 및 첫 프레임 경계를 대조했다. 공개 `spot`의 별색 두 채널과 알파를 manifest와 대조했다.
      - [x] P63-05-a3-b. `media.image.jpegxl`의 엔트로피·프레임 머리·그룹 목록을 구현했다. 허프만·ANS·혼합 정수·LZ77 기호, 프레임 시계와 그룹의 위치를 참조 및 합성 자료로 대조했다.
        - [x] P63-05-a3-b1. `JpegXlHuffman`의 단순·정준·반복 길이 표에서 기호와 소비 비트를 대조했다. 중복·범위 밖 기호와 잘린 입력의 손상 처리를 검증했다.
        - [x] P63-05-a3-b2. ANS 히스토그램과 별칭 표, 혼합 정수, 문맥 지도·LZ77을 구현하고 적합성 이미지의 ICC 엔트로피 종료 상태와 비트 경계를 확인했다.
          - [x] P63-05-a3-b2-a. `JpegXlAns`에서 히스토그램의 세 종류와 고정 정밀도 별칭 표를 읽고 기호와 최종 상태, 잘림을 대조했다.
          - [x] P63-05-a3-b2-b. 혼합 정수와 문맥 지도를 연결하고 고정·엔트로피·MTF 문맥을 대조했다.
          - [x] P63-05-a3-b2-c. LZ77 문맥, 겹치는 복사, 이전 표본의 거리와 창을 연결하고 독립 ICC 예측 스트림으로 엔트로피를 대조했다.
        - [x] P63-05-a3-b3. 프레임 머리, 시계 및 그룹 목록과 치환을 대조했다.
          - [x] P63-05-a3-b3-a. `JpegXlFrameHeader`에서 프레임 문맥, 변환·확대, 합성, 지속 시간 및 루프 필터 값을 구하고 다음 비트 위치를 대조했다.
          - [x] P63-05-a3-b3-b. `JpegXlFrameGroups`에서 그룹 목록과 치환·범위를 읽고 독립 정지 및 애니메이션 자료의 프레임 경계를 대조했다.
      - [x] P63-05-a3-c. `media.image.jpegxl`에서 모듈러의 예측, 메타 적응 트리, 색·팔레트·스퀴즈 변환을 복원했다. 독립 무손실 회색·RGB·알파와 8·16비트 표본을 비교했다.
        - [x] P63-05-a3-c1. `JpegXlModularTree`에서 메타 적응 트리의 분기·잎, 예측 방식 선택과 잔차의 부호·배율을 구현했다. 트리 속성·문맥과 다음 비트 위치를 독립 및 합성 자료로 검증했다.
        - [x] P63-05-a3-c2. 그룹의 전역 트리·로컬 트리 사용, 행·채널 속성과 일반·가중 예측을 복원했다. 독립 단일 그룹의 평면을 비교했다.
          - [x] P63-05-a3-c2-a. `JpegXlModularPrediction`과 가중 예측에서 가장자리 처리, 문맥 속성, 일반 예측 및 잔차 오차 갱신을 검증했다.
          - [x] P63-05-a3-c2-b. 단일 그룹에서 전역·지역 표와 채널을 연결하고 합성 및 독립 파일의 평면을 대조했다.
        - [x] P63-05-a3-c3. 역 RCT·팔레트·스퀴즈와 다중 그룹/패스를 적용했다. 독립 8·16비트, 회색·RGB·알파 표본을 모두 비교했다.
          - [x] P63-05-a3-c3-a. 단일 Modular 그룹의 역 RCT·팔레트 색과 알파 값을 독립 8·16비트 및 알파 표본과 비교했다.
          - [x] P63-05-a3-c3-b. 스퀴즈와 채널 크기 변화, DC/AC 다중 그룹 및 패스를 연결해 원 해상도 평면을 비교했다.
            - [x] P63-05-a3-c3-b1. 명시·기본 수평·수직 스퀴즈와 경향 보정을 적용해 홀수 길이와 다중 평면 배치를 복원했다.
            - [x] P63-05-a3-c3-b2. DC/AC 다중 그룹·패스를 연결해 독립 파일의 모든 Modular 표본을 대조했다.
      - [x] P63-05-a3-d. `media.image.jpegxl`에서 VarDCT, XYB와 ICC, 프레임 합성·애니메이션을 구현했다. 독립 자료의 색·알파 오차와 프레임 수·지속 시간을 대조했다.
        - [x] P63-05-a3-d1. Modular 표시 프레임의 자르기·합성 방식, 참조 슬롯, 알파 및 애니메이션 시간과 방향을 연결했다. 독립 애니메이션의 표시 프레임과 시간을 대조했다.
        - [x] P63-05-a3-d2. 원색·전달 함수, ICC 회색·RGB·CMYK, XYB와 확대·필터를 검증해 화면 색을 복원했다.
          - [x] P63-05-a3-d2-a. 열거·사용자 색도 및 감마와 내장 회색·RGB·CMYK ICC, 별색 표시를 화면 변환에 연결했다. 참조 비교의 8비트 편차는 자료 문서에 기록했다.
          - [x] P63-05-a3-d2-b. 옵신 행렬과 DC 배율을 적용해 Modular XYB를 복원했다. 중심화한 전체 해상도 YCbCr은 JFIF 기준값과 대조했다.
          - [x] P63-05-a3-d2-c. 확대 커널, 루프 필터와 톤 매핑을 화면에 연결해 참조 오차 범위와 대조했다.
            - [x] P63-05-a3-d2-c1. 축별 색차 확대, Gaborish와 EPF 1·2·3을 복원하고 독립 VarDCT 화소를 대조했다.
            - [x] P63-05-a3-d2-c2. 2·4·8배 확대 커널과 밝기·톤 매핑을 적용해 Modular 및 VarDCT의 화면 출력을 확인했다.
              - [x] P63-05-a3-d2-c2-a. Modular·VarDCT의 2·4·8배 기본 커널, 사용자 커널, 다른 배율의 보조 알파를 내부 프레임 처리에 연결하고 독립 화소를 대조했다.
              - [x] P63-05-a3-d2-c2-b. 밝기 메타데이터와 HDR의 SDR 표시 톤 매핑을 참조 출력과 대조했다.
        - [x] P63-05-a3-d3. VarDCT DC·AC 메타데이터, 계수·양자화·역변환, 점진 패스 및 특수 효과를 독립 참조와 비교했다.
          - [x] P63-05-a3-d3-a. 전역 양자화·블록 문맥 지도·색차 상관 필드를 읽고 VarDCT 독립 표본의 전역 Modular 데이터 시작 위치를 대조했다.
          - [x] P63-05-a3-d3-b. DC와 블록 메타데이터의 그룹을 복원하고 양자화 단계와 블록 컨텍스트를 대조했다.
          - [x] P63-05-a3-d3-c. AC 주사 순서·계수·양자화와 DCT 변형을 연결해 독립 VarDCT 화소 및 점진 패스를 대조했다.
            - [x] P63-05-a3-d3-c1. AC 양자화 표의 부호와 계수 순서, 패스별 히스토그램을 읽고 독립 VarDCT 그룹의 계수 경계를 확인했다.
              - [x] P63-05-a3-d3-c1-a. 기본 양자화 선택의 직사각형 주사와 Lehmer 치환, 히스토그램 및 밀도 문맥을 읽어 독립 VarDCT AC 그룹의 계수와 종료 상태를 확인했다.
              - [x] P63-05-a3-d3-c1-b. 사용자 양자화 표의 기본값 참조, 대역·승수·원시 표를 읽고 독립 스트림의 다음 비트 경계를 대조했다.
            - [x] P63-05-a3-d3-c2. 블록별 역양자화 및 가변 DCT와 변형 역변환을 복원하고 실제 화소를 독립 자료와 대조했다.
              - [x] P63-05-a3-d3-c2-a. 표와 휘도 상관을 적용해 일반 정방형·직사각형 DCT를 복원하고 독립 8×8 XYB 및 다중 그룹 YCbCr 화소를 대조했다.
              - [x] P63-05-a3-d3-c2-b. ID·DCT2·하위 DCT4·AFV 역변환을 연결했다. 각 변환의 독립 출력과 점진 VarDCT 패스의 참조 화소를 대조했다.
          - [x] P63-05-a3-d3-d. 스플라인·패치·노이즈 및 참조 DC 프레임의 결과를 비교했다.
            - [x] P63-05-a3-d3-d1. 일반 DC 프레임의 적응 평활화와 생략 플래그를 적용해 독립 VarDCT 화소를 대조했다.
            - [x] P63-05-a3-d3-d2. DC 레벨별 참조 프레임과 VarDCT의 보조 채널에 쓰는 Modular 절을 읽고 점진 자료와 알파 화소를 검증했다.
              - [x] P63-05-a3-d3-d2-a. 순서대로 읽은 레벨별 DC 프레임을 색 변환 전에 보관하고 독립 1·2단 DC 참조 자료를 대조했다.
              - [x] P63-05-a3-d3-d2-b. VarDCT의 Modular 보조 평면을 전역·DC·AC 그룹에서 읽고 독립 알파 자료를 대조했다.
            - [x] P63-05-a3-d3-d3. 패치·스플라인·노이즈 구문을 읽고 규격 순서대로 적용해 독립 화소를 대조했다.
              - [x] P63-05-a3-d3-d3-a. 프레임·타일별 결정적 입자를 만들고 VarDCT·Modular의 노이즈 화소를 독립 참조와 대조했다.
              - [x] P63-05-a3-d3-d3-b. 색 변환 이전 참조 평면에서 패치 배치와 합성을 검증했다.
              - [x] P63-05-a3-d3-d3-c. 공개 적합성 애니메이션의 스플라인 60프레임을 비교했다. 8비트 RGBA 최대 오차는 1·1·1·0이었고 지속 시간은 모두 20ms였다.
      - [x] P63-05-a3-e. `media.image.ImageDecoders`에 등록하고 JRE 6u45에서 HTML 이미지, CSS 이미지, 캔버스 `drawImage`, `createImageBitmap`의 화소를 검증했다. 실제 HTML5test 기본 구성에서 `canvas.jxl`이 Yes였다.
    - [x] P63-05-a4. (2026-12-15 사용자 요청) 화소 복호 전에는 `JPEG XL 미지원`과 URL·대체 텍스트를 표시했다. JRE 6u45의 HTTP 이미지 탐색, 치수가 있는 대체 그림 및 응답 분류로 임시 동작을 검증했다. 2026-12-16 P63-05-a3-e에서 디코더 등록 후 정상 이미지 표시와 형식 광고를 적용했다.
  - [x] P63-05-b. HEVC(ITU-T H.265) 기반 HEIC·HEIF 디코더는 2026-12-16 사용자 결정으로 지원 대상에서 제외했다. 기존 HEVC 복호 소스는 없다. 기존 AVIF의 범용 HEIF 컨테이너 지원을 유지한다. [조사 기록](docs/progress/html5test.md#9-hevc-배포-권리-확인2026-12-15)
  - [x] P63-05-c. JPEG XR(ITU-T T.832, `image/vnd.ms-photo`, `image/jxr`) 디코더와 캔버스 `toDataURL`·`toBlob` 인코더. 기대: 독립 구현과 왕복·화소 비교, html5test `canvas.jpegxr` 통과.
    - [x] P63-05-c1. T.832(06/2019) Annex A 파일 구조를 읽는다. 독립 인코더 출력에서 파일 디렉터리, 크기, 픽셀 형식 식별자, 방향, 기본·별도 알파 스트림 범위를 확인한다. 완료(2026-12-15): JRE 6u45에서 WIC 무손실 시험 자료와 잘린 범위·태그 순서·크기 한도·본문 길이 0 검증 3건 통과.
    - [x] P63-05-c2. T.832의 이미지 헤더·평면·타일과 계수 구문을 순수 Java로 해석하고, 예측·역양자화·역변환·색 변환으로 화소를 복원한다. 독립 적합성 사례와 화소가 일치하면 이미지와 캔버스 네 경로에 연결한다.
      - [x] P63-05-c2-a. 코드 스트림의 이미지 헤더를 해석한다. 독립 스트림에서 크기·색·알파 플래그를 확인하고, 합성 헤더로 긴 치수·타일 경계·여백·잘린 비트 입력을 검증한다. 완료(2026-12-15): JRE 6u45에서 이미지 헤더와 컨테이너 시험 6건 통과.
      - [x] P63-05-c2-b. 평면 헤더의 성분·색도 위치·밴드·양자화와 타일 인덱스 및 타일별 헤더를 검증한다. 완료(2026-12-15): JRE 6u45에서 JPEG XR 컨테이너·이미지·평면·타일 시험 15건 통과.
        - [x] P63-05-c2-b1. 이미지 평면 헤더와 평면 공용 양자화 지수를 검증한다. 완료(2026-12-15): JRE 6u45에서 WIC RGB·회색 평면과 합성 서브샘플링·성분별 지수·예약 모드·정렬 사례 3건 통과.
        - [x] P63-05-c2-b2. 주파수·공간 타일 인덱스, 이스케이프와 프로파일 블록, 밴드별 타일 헤더를 검증한다. 완료(2026-12-15): 독립 및 합성 패킷의 인덱스와 양자화 구문을 두 하위 작업에서 검증했다.
          - [x] P63-05-c2-b2-a. 인덱스와 프로파일 영역을 해석하고 인접 패킷으로 읽기 범위를 구분한다. 완료(2026-12-15): JRE 6u45에서 WIC 주파수 스트림의 실제 오프셋과 손상된 인덱스·과대 값·프로파일 잘림 시험 2건 통과.
          - [x] P63-05-c2-b2-b. 공간·주파수 모드에서 밴드별 타일 머리와 공용·개별 양자화 값, 양자화 집합 재사용을 검증한다. 완료(2026-12-15): JRE 6u45 독립 주파수 패킷과 합성 공간·주파수 패킷 등 전용 시험 4건 통과.
      - [x] P63-05-c2-c. 계수 복호·예측·역변환·색 변환 이후 독립 화소를 비교하고 이미지와 캔버스 경로에 연결한다.
        - [x] P63-05-c2-c1. DC 계수의 적응 VLC·정규화와 타일별 예측을 검증한다. 완료(2026-12-15): WIC DC 전용 매크로블록 4개와 합성 부호·이스케이프·모델 전환 사례를 포함한 JRE 6u45 시험 3건 통과.
        - [x] P63-05-c2-c2. LP·HP·플렉스비트 해석 및 예측으로 모든 대역의 계수를 검증한다.
          - [x] P63-05-c2-c2-a. `JpegXrVlc`와 `JpegXrRunLevel`에서 밴드별 적응 문맥, 런 길이, 부호와 계수 크기를 복원한다. 완료(2026-12-15): 합성 비트열의 경계 기호·표 양방향 전환·손상 분류 시험 3건과 기존 JPEG XR 시험 24건 통과.
          - [x] P63-05-c2-c2-b. `JpegXrLowpassReader`에서 회색 LP의 계수 유무·스캔·보정과 예측·양자화를 해석한다. 완료(2026-12-15): WIC 36×35 저역 전용 영상의 1,260개 화소를 공간·주파수 패킷 각각에서 모두 대조했다.
          - [x] P63-05-c2-c2-c. 고역 블록의 존재 구문, 스캔 방향, 플렉스비트 및 예측을 연결한다. 완료(2026-12-15): WIC 전체 밴드 회색 영상과 보정 생략 영상의 화소를 JRE 6u45에서 검증했다.
            - [x] P63-05-c2-c2-c1. `JpegXrHighpassPattern`으로 회색 고역 블록 패턴과 이웃 예측을 해석한다. 완료(2026-12-15): WIC 첫 매크로블록 패턴과 합성 경계·정방향 적응·직접·반전 모드를 검증했다.
            - [x] P63-05-c2-c2-c2. 회색 고역의 스캔, 모델 및 플렉스비트를 구현한다. 완료(2026-12-15): 합성 주파수·공간 패킷에서 탐색 방향, 보정 너비 적응과 절삭, 잘린 보정 값 거부를 검증했다. 독립 화소 비교는 c3에서 수행한다.
            - [x] P63-05-c2-c2-c3. 고역의 역양자화·예측을 두 번째 역변환에 연결한다. 완료(2026-12-15): 공간·주파수 무손실과 손실·보정 생략 사례의 WIC 화소 5,932개가 일치한다.
          - [x] P63-05-c2-c2-d. 색차 및 알파 성분에서 각 밴드의 구문과 예측을 검증한다. 서브샘플별 독립 파일의 화소를 대조한다.
            - [x] P63-05-c2-c2-d1. YUV444의 DC 계수 해석과 예측을 성분별 역변환에 연결한다. 완료(2026-12-15): 별도 YONLY 알파의 8비트 BGRA WIC 영상에서 화소 1,054개의 색과 알파가 일치한다.
            - [x] P63-05-c2-c2-d2. YUV444 저역·고역 성분과 알파의 주파수·공간 패킷 구문을 연결한다. 완료(2026-12-15): 독립 전체 대역 BGRA·BGR과 별도·교차·사전 곱셈 알파 영상을 검증했다.
              - [x] P63-05-c2-c2-d2-a. YUV444 저역 존재 구문과 색차 보정·예측을 확장한다. 완료(2026-12-15): 독립 WIC의 공간·주파수 파일에서 각각 BGRA 화소 1,155개와 일치했다.
              - [x] P63-05-c2-c2-d2-b. YUV444 고역 블록 패턴·적응 상태·보정과 예측을 확장했다. 완료(2026-12-15): WIC 공간·주파수 BGRA 파일과 손실 BGR 파일의 전체 대역 화소 4,123개를 대조했다.
              - [x] P63-05-c2-c2-d2-c. 교차 저장 알파와 사전 곱셈 알파를 검증한다. 완료(2026-12-15): WIC의 공간·주파수 BGRA와 PBGRA 교차 저장 영상 4개에서 3,200개 화소를 비교했다.
            - [x] P63-05-c2-c2-d3. YUV422·YUV420 성분의 압축 구문과 역변환·색차 확대를 연결한다. 서브샘플별 독립 화소를 비교한다.
              - [x] P63-05-c2-c2-d3-a. YUV422·YUV420 DC 전용 자료에서 축별 평면 치수, 성분 역변환과 표본 위치에 따른 확대를 구현했다. 완료(2026-12-15): 균일 색 화소 612개가 WIC와 일치하며, 비균일 색의 채널 차이는 모드 1에서 각각 최대 3·5였다. T.832 표 181의 위치별 계산을 합성 표본으로 확인했다.
              - [x] P63-05-c2-c2-d3-b. 축별 저역·고역의 색차 엔트로피·예측 및 보정과 하위 블록 배치를 연결했다. 완료(2026-12-15): 전체 밴드 YUV422·YUV420 파일을 JPEG XR 참조 복호기와 대조했다.
                - [x] P63-05-c2-c2-d3-b1. 서브샘플링 저역의 U·V 런과 스캔, 보정, 이웃 예측을 연결했다. 완료(2026-12-15): 49×37 WIC 저역 파일을 4:2:2와 4:2:0 각각에서 비교했고 채널 최대 차이 8·14를 기록했다.
                - [x] P63-05-c2-c2-d3-b2. 서브샘플링 고역 블록 패턴, 방향별 예측과 해상도별 역양자화·플렉스비트를 연결했다. 완료(2026-12-15): 색차 위치를 맞춘 YUV422·YUV420 전체 대역 두 파일의 화소 3,626개가 JxrDecApp과 일치했다.
              - [x] P63-05-c2-c2-d3-c. 색차의 첫 단계 전용 겹침 필터를 구현하고 모드 2와 타일 경계를 검증한다.
                - [x] P63-05-c2-c2-d3-c1. 일반 크기의 하드·소프트 타일에서 첫 단계 색차 필터를 연결한다. 완료(2026-12-15): JxrDecApp으로 2×2 하드 YUV420 및 소프트 YUV422 타일의 화소 7,686개를 대조했다.
                - [x] P63-05-c2-c2-d3-c2. T.832 §8.3.25로 YUV420·YUV422, 겹침 모드 2 및 하드 타일의 최소 폭을 확인했다. 부호화 폭과 마지막 타일의 계산 폭이 한 매크로블록인 두 스트림을 손상으로 거부하고 적합한 넓이의 화소 비교를 JRE 6u45에서 검증했다.
        - [x] P63-05-c2-c3. 역양자화·역변환·겹침 필터·색 변환을 구현하고 독립 디코더와 화소를 비교한 뒤 상위 이미지 진입점을 연결한다.
          - [x] P63-05-c2-c3-a. 필터 없는 8비트 회색 DC 전용 스트림에서 역양자화·두 단계 역변환·표본 바이어스를 검증한다. 완료(2026-12-15): WIC의 화소 1,024개와 일치하며 실제 Swing의 이미지·CSS·Canvas 2D·createImageBitmap을 포함해 Maven 전용 시험 21건 통과.
          - [x] P63-05-c2-c3-b. 저역·고역 계수와 겹침 필터를 연결하고 색·알파·깊이 변형의 화소 및 손상 입력을 검증한다.
            - [x] P63-05-c2-c3-b1. `JpegXrOverlap`과 회색 디코더에서 필터 모드 1의 내부·가장자리·모서리를 처리한다. 완료(2026-12-15): 여백이 없는 32×32 영상과 여백이 있는 47×29 영상의 WIC 화소 2,387개와 일치하며 합성 타일 경계도 검증했다.
            - [x] P63-05-c2-c3-b2. 1단계 필터와 추가 대역을 기존 두 단계 역변환에 연결한다. 완료(2026-12-15): 독립 회색 영상의 모드 2 및 저역·고역 화소를 두 하위 작업에서 검증했다.
              - [x] P63-05-c2-c3-b2-a. `JpegXrOverlap`을 첫 번째 역변환 뒤에도 적용한다. 완료(2026-12-15): 여백이 있는 DC 전용 모드 2 영상의 화소 1,363개가 WIC 출력과 일치했다.
              - [x] P63-05-c2-c3-b2-b. LP·HP 복호를 각 역변환과 연결한다. 완료(2026-12-15): WIC 회색 LP 전용과 전체 대역 영상에서 공간·주파수 모드의 화소와 실제 Swing의 이미지·CSS·캔버스 통합을 검증했다.
            - [x] P63-05-c2-c3-b3. 색·알파·깊이 변형을 연결한다. 독립 색상·투명 화소와 지원 범위 밖 또는 손상된 입력의 상태를 확인한다.
              - [x] P63-05-c2-c3-b3-a. 흑백 1비트, 부호 없는 16비트 회색·RGB·알파, 5·6·10비트 포장 RGB를 표시용 ARGB로 변환한다. 완료(2026-12-15): WIC의 원래 비트 깊이 표본에서 변환한 8개 영상의 표시 화소 2,584개와 일치했다.
              - [x] P63-05-c2-c3-b3-b. 고정 소수점·부동소수점, 나머지 출력 색 형식과 알파의 Java 표시 정책을 확인하고 지원 범위별 적합성 자료와 대조한다.
                - [x] P63-05-c2-c3-b3-b1. BD16S·BD32S·BD16F·BD32F를 선형 표본으로 복원하고 색을 sRGB로 변환한다. 독립 회색·RGB와 부동소수점 알파를 비교한다.
                - [x] P63-05-c2-c3-b3-b2. RGBE, CMYK 및 나머지 파일 색 형식의 표준 변환과 표시 계약을 확인한다. 적합성 화소 및 외부 색 프로파일이 필요한 형식의 처리 결과를 검증한다.
                  - [x] P63-05-c2-c3-b3-b2-a. RGBE의 공유 지수와 8비트 가수를 복원해 표시한다. 독립 RGBE 표본과 비교한다.
                  - [x] P63-05-c2-c3-b3-b2-b. YUVK와 CMYK·CMYKDIRECT 출력에서 검정판과 알파를 복원한다. 독립 CMYK 표본과 비교한다.
                    - [x] P63-05-c2-c3-b3-b2-b1. YUVK의 DC·저역·고역과 두 CMYK 형식의 장치 표본을 T.832에 따라 복원한다. 기준 복호기의 잉크 채널과 비교한다.
                    - [x] P63-05-c2-c3-b3-b2-b2. 장치 표본과 알파를 브라우저에 표시한다. 부속서 C의 기본 ICC 프로파일과 파일에 들어 있는 프로파일 적용을 검증한다.
                      - [x] P63-05-c2-c3-b3-b2-b2-a. 기본 SWOP 프로파일과 내장 ICC의 `lut16Type` 변환, 별도 알파가 있는 표시 결과를 검증한다.
                      - [x] P63-05-c2-c3-b3-b2-b2-b. ICC `lut8Type`·`lutAToBType`의 CMYK 지각 변환과 대체 동작을 검증한다.
                  - [x] P63-05-c2-c3-b3-b2-c. YUV 원시 출력과 다성분 색의 표준 색 해석 및 파일 형식을 확인한다.
                    - [x] P63-05-c2-c3-b3-b2-c1. 3~8성분 파일의 기본 RGB·CMYK 색 해석과 알파를 독립 WIC 표본과 대조한다.
                    - [x] P63-05-c2-c3-b3-b2-c2. 픽셀 형식 YCC420·422·444, 색 행렬 메타데이터와 알파의 표시를 검증한다.
                      - [x] P63-05-c2-c3-b3-b2-c2-a. YCC 샘플 깊이·알파, 비상수 휘도·YCgCo, 전체·제한 신호 범위를 표시하고 참조 화소와 대조한다.
                      - [x] P63-05-c2-c3-b3-b2-c2-b. BT.2020 상수 휘도와 ICtCp의 전달 함수 및 원색 변환을 검증한다.
                    - [x] P63-05-c2-c3-b3-b2-c3. RGB·회색의 내장 프로파일과 별색 다성분 ICC 프로파일의 표시를 검증한다.
                      - [x] P63-05-c2-c3-b3-b2-c3-a. RGB·회색 ICC 행렬·곡선을 원래 정밀도의 표본에 적용하고 YCC 변환 및 알파와 함께 검증한다.
                      - [x] P63-05-c2-c3-b3-b2-c3-b. 3채널 ICC 조회 변환과 4~8색 별색 프로파일을 기본 프로파일 대체와 함께 검증한다.
    - [x] P63-05-c3. JPEG XR 인코더를 캔버스 출력에 연결한다. 독립 디코더로 출력 화소를 확인하고 HTML5test `canvas.jpegxr`를 통과한다.
      - [x] P63-05-c3-a. 16×16 매크로블록별 균일 RGB·알파를 DC 무손실 스트림으로 인코딩하고 독립 복호기로 검증한다. 캔버스 MIME 협상에서 이 범위의 원본을 JPEG XR로 저장한다.
      - [x] P63-05-c3-b. 순방향 블록 변환과 저역·고역의 가변 길이 부호를 연결한다. 일반 RGB·알파, 경계 여백 및 품질 인수가 포함된 입출력을 검증한다.
        - [x] P63-05-c3-b1. 4×4 정수 순방향 변환과 두 단계 계수의 역변환 일치 여부를 검증한다.
        - [x] P63-05-c3-b2. 계수 적응 탐색, 런·수준 부호 및 보정 쓰기를 읽기와 대조한다.
        - [x] P63-05-c3-b3. 저역·고역 예측과 패턴 쓰기를 완성하여 일반 RGB·알파 영상을 무손실 인코딩하고 독립 복호기로 검증한다.
        - [x] P63-05-c3-b4. JPEG XR 품질 인수의 양자화 적용과 캔버스 경계 사례를 검증한다.
      - [x] P63-05-c3-c. HTMLCanvas·OffscreenCanvas의 내보내기와 실제 HTML5test `canvas.jpegxr`를 검증한다. JRE 6u45에서 JPEG XR 전용 시험 74건을 통과했고 컴포넌트와 데스크톱 기본 실행에서 `canvas.jpegxr`가 모두 Yes였다(2026-12-15).
  - [x] P63-05-d. WebP 인코더(`toDataURL`·`toBlob`·`OffscreenCanvas.convertToBlob`의 `image/webp`, 품질 인수). 현재는 PNG로 대체한다. 기대: 자체·독립 디코더로 왕복, html5test `canvas.webp` 통과.
  - [x] P63-05-e. `ImageBitmapRenderingContext`(`getContext('bitmaprenderer')`, `transferFromImageBitmap`)를 캔버스와 OffscreenCanvas에 구현하고, 2D 컨텍스트인데 3D 예외로 분류한 EXC-02를 정정한다. 기대: 화소·소유권 이전 시험, html5test `offscreen.context` 통과.
- [x] P63-06. Web Components. Custom Elements(자율·내장 확장 요소, 생명 주기 콜백, 업그레이드, `customElements.define/get/whenDefined/upgrade`)와 Shadow DOM(`attachShadow` open·closed, 슬롯 배정, 이벤트 대상 재지정, `:host`·`::slotted`·`::part`, 선언적 섀도 DOM)을 DOM·CSS·레이아웃·입력에 연결했다. JRE 6u45의 실제 Swing 시험과 HTML5test `components.custom`·`components.shadowdom`·`components.template` 모두 통과(컴포넌트와 데스크톱 440/588, 2026-12-15). 적용 범위는 계약 5.53을 참조한다.
  - [x] P63-06-a. `js.host.CustomElements`에 문서별 레지스트리와 자율 요소 생성·업그레이드를 연결했다. 등록 전후 생성 및 생성자 검증, 잘못된 이름·중복, 프라미스, 연결·제거·관찰 속성을 JRE 6u45 Swing 페이지에서 확인했다. 인접 회귀 포함 51건 통과(2026-12-15). 내장 확장과 연산별 반응 시점은 P63-06-b에 남는다.
  - [x] P63-06-b. 내장 확장, 문서 간 이동·입양, 파서와 DOM 연산의 반응 순서를 검증했다. 파서·`createElement`의 `is`에 동일한 정의를 사용하고, 파서가 속성을 설정하기 전에 생성자를 실행한다. 부모·자식 연결, 재진입 콜백 순서와 실패한 자율 요소의 대체 노드를 포함해 JRE 6u45에서 68건이 통과했다(2026-12-15).
  - [x] P63-06-c. `dom.ShadowRoot`와 스크립트의 open·closed 진입점, 슬롯·선언적 루트를 구현했다. 문서 조회 격리·슬롯의 대체 콘텐츠·`slotchange`·루트 속성을 JRE 6u45에서 검증했다.
    - [x] P63-06-c1. `dom.ShadowRoot`와 `attachShadow`를 추가해 open·closed 노출, `innerHTML`, 조회 격리, 합성 루트 조회·연결 상태와 복제·입양을 확인했다. JRE 6u45 집중 회귀 84건 통과(2026-12-15).
    - [x] P63-06-c2. 전체 HTML 파서에서 선언적 루트와 같은 모드로 인수하는 `attachShadow` 동작을 검증했다. 선언 중첩, 중복과 금지된 호스트, `innerHTML` 조각의 일반 템플릿을 확인했다. JRE 6u45 집중 회귀 85건 통과(2026-12-15).
    - [x] P63-06-c3. 이름과 수동 슬롯 배정, 대체 콘텐츠, `assignedSlot`·`assignedNodes`·`assignedElements`와 `slotchange`를 구현했다. 같은 이름의 첫 슬롯, 이름 변경과 수동 재배정, 닫힌 루트, 관찰자 뒤의 신뢰 이벤트를 포함해 JRE 6u45 집중 회귀 88건이 통과했다(2026-12-15).
  - [x] P63-06-d. 섀도 루트의 이벤트, 스타일 격리, `:host`·`::slotted`·`::part`와 합성 트리의 레이아웃·입력을 연결했다. 이벤트 경로·화소와 실제 HTML5test 구성 요소 항목을 대조했다.
    - [x] P63-06-d1. 합성 플래그, 슬롯을 거치는 전달, 닫힌 루트 경로 숨김과 `target`·`relatedTarget` 재지정을 문서와 호스트의 이벤트 리스너에서 대조했다. JRE 6u45에서 기존 UI 이벤트·편집·포인터를 포함한 152건 통과(2026-12-15).
    - [x] P63-06-d2. 호스트·슬롯을 포함하는 합성 트리를 일반·플렉스·그리드·표 상자 모델 및 입력에 연결했다. 대체·수동 할당의 Swing 화소, 닫힌 루트의 포인터 대상과 문서 히트 조회, 포커스 위임을 포함해 JRE 6u45 집중 회귀 160건 통과(2026-12-15).
    - [x] P63-06-d3. 섀도 스타일 격리, `:host`·`::slotted`·`::part`의 적용 순서와 실제 렌더링 화소 및 HTML5test `components.*`를 확인했다.
      - [x] P63-06-d3-a. 문서와 섀도 루트의 작성자 시트를 분리하고 개별 시트·`styleSheets`를 해당 트리에 연결했다. 변경된 CSS, CSP, CSSOM과 JavaScript DOM 경계 검증 52건 통과(2026-12-15).
      - [x] P63-06-d3-b. `:host`, `:host()`, `:host-context()`와 호스트를 잇는 결합자, 문맥별 일반·중요 선언의 순서를 검증했다. JRE 6u45 CSSOM·CSP·DOM·섀도 집중 회귀 53건 통과(2026-12-15).
      - [x] P63-06-d3-c. `::slotted`와 `::part`, `exportparts` 별칭, 파트 상태와 생성 자식의 노출을 확인했다. JRE 6u45에서 CSS·DOM·Swing 집중 회귀 95건, 최종 화소를 포함한 SwingRenderingTest 13건 통과. 실제 HTML5test의 구성 요소 항목이 모두 Yes다(2026-12-15).
- [x] P63-07. 웹 플랫폼 API의 하위 항목을 구현하고 규격의 조회 판본, 실제 페이지 시험과 기능 표를 기록했다(2026-12-15).
  - [x] P63-07-a. Fullscreen API(`requestFullscreen`, `exitFullscreen`, `fullscreenElement`, 이벤트, `:fullscreen`, `::backdrop`). 기본은 컴포넌트 영역 안 전체 화면이며 창 전체 화면은 재정의할 수 있는 확장 지점으로 둔다. 완료(2026-12-15): `js.host.FullscreenApi`, `dom.Document` 전체 화면 플래그와 최상위 계층, `:fullscreen`·`:modal`, UA 스타일, `fullscreen` 권한 정책(헤더·`allowfullscreen`·`allow`), 프레임 부모 전파, Esc 닫기 요청, 호스트 `isFullscreen()`·`exitFullscreen()`·`fullscreenChanged(boolean)`(계약 5.46, 기능 표 WEB-18·API-42). `FullscreenIntegrationTest` 6건이 JRE 6u45에서 통과했고 실제 HTML5test `output.requestFullScreen`이 컴포넌트·데스크톱 모두 Yes(420/588)다. 한계: 키보드 잠금·`display-mode: fullscreen`·비디오 컨트롤의 전체 화면 단추·팝오버 없음, 데스크톱 앱은 창 전체 화면을 재정의하지 않는다.
  - [x] P63-07-b. Pointer Lock(`requestPointerLock`, `movementX/Y`, Esc 해제). 잠금 대상에 이동·클릭을 전달하며 `java.awt.Robot`으로 보이는 뷰포트 중앙에 복귀시키고 투명 커서를 쓴다. JRE 6u45의 실제 Swing 창과 집중 시험 4건으로 이동량·뷰포트 가장자리·Esc를 확인했다. HTML5test의 `input.pointerLock`은 컴포넌트·데스크톱 모두 Yes다(2026-12-15). OS 전체 커서 고정과 원시 입력의 Java 한계는 계약 5.47에 기록했다.
  - [x] P63-07-c. Notifications API. 기본 거부 호스트 권한, 구조화 복제 `data`, 문서 큐의 신뢰 이벤트, 기본 비모달 대화상자와 표시 확장점을 구현했다. JRE 6u45 집중 시험 3건이 통과했다. 실제 Swing 알림 창을 열고 Open으로 스크립트 닫기를 실행했으며 HTML5test의 `output.notifications`는 컴포넌트·데스크톱 모두 Yes다(2026-12-15).
  - [x] P63-07-d. `navigator.sendBeacon`(공통 요청 계층, 페이지 이탈 후 전송, CSP·CORS 적용). Window에서 HTTP(S) POST를 접수하며 Fetch keepalive와 64 KiB 한도를 공유한다. 콘텐츠 유형에 따라 교차 오리진 사전 요청을 적용한다. JRE 6u45의 루프백 통합 시험 4건 및 실제 HTML5test `communication.beacon` 두 구성 Yes를 확인했다(2026-12-15).
  - [x] P63-07-e. `WritableStream`, `TransformStream`, `pipeTo`·`pipeThrough`, `TextEncoderStream`·`TextDecoderStream`과 Fetch 업로드 스트림. JRE 6u45 Streams 7건·Fetch 15건 및 실제 HTML5test `streams.writeable` 두 구성 Yes를 확인했다(2026-12-15). 업로드 `ReadableStream`은 `duplex: "half"`에서 16 MiB까지 소비한 뒤 전송한다. `keepalive`·`no-cors`와의 조합 및 HTTP/1.1 chunked upload는 지원하지 않는다.
  - [x] P63-07-f. `link rel=dns-prefetch`·`preconnect`, 최종·103 Link 헤더와 `relList.supports`를 구현했다. Java DNS 조회와 재사용 가능한 HTTP(S) TCP 연결, CSP, 페이지 종료 취소를 검증했다. JRE 6u45 집중 회귀 56건 및 HTML5test `resource.dns-prefetch`·`resource.preconnect` 컴포넌트·데스크톱 Yes(442/588, 2026-12-15). HTTPS의 TLS 협상은 실제 요청 때 수행한다.
  - [x] P63-07-g. `PerformanceObserver`와 리소스·탐색·mark·measure 항목, `supportedEntryTypes`. 컴포넌트와 데스크톱 HTML5test의 `resource.performance-observer`가 Yes다(2026-12-15).
    - [x] P63-07-g1. `PerformanceObserver`의 항목 목록, 버퍼 관찰, 콜백 작업, record 꺼내기·구독 해제와 `supportedEntryTypes`에 mark·measure·navigation을 연결했다. 수동 시계 및 실제 탐색을 포함한 JRE 6u45 집중 회귀 42건 통과(2026-12-15).
    - [x] P63-07-g2. 리소스 시간 항목을 실제 요청에 연결하고 동일·교차 오리진 노출과 제한 버퍼를 검증했다. JRE 6u45 집중 회귀 89건과 컴포넌트·데스크톱 HTML5test 443/588을 확인했다.
  - [x] P63-07-h. Web Cryptography(`crypto.subtle`: 다이제스트, HMAC, AES-GCM·CBC·CTR·KW, ECDSA·ECDH P-256/384/521, RSA-OAEP·PSS·PKCS1, HKDF, PBKDF2, 키 가져오기·내보내기). 브라우저와 선택 TLS가 공용 Java 6 암호 모듈을 사용한다. 두 실제 HTML5test 구성에서 Web Cryptography가 Yes이고 알고리즘 시험 17개가 각각 성공했다(2026-12-15).
    - [x] P63-07-h1. 브라우저의 창·워커에 보안 문맥 정책과 Web Crypto 인터페이스를 설치했다. SHA-1·256·384·512는 브라우저 코드에서 JRE 공개 MessageDigest를 사용한다. 알려진 다이제스트, 변경 전 BufferSource 값, 오류의 프라미스 거절과 내장 난수 API를 포함한 JRE 6u45 집중 회귀 64건이 통과했다(2026-12-15).
    - [x] P63-07-h2. 비밀 CryptoKey, HMAC 서명·검증, HKDF·PBKDF2로부터 키와 바이트 파생, raw·JWK 가져오기·내보내기를 구현했다. 공개 시험 벡터, 키 사용 제한과 비추출 키를 검증했다.
      - [x] P63-07-h2-a. HMAC 키 생성과 raw·JWK 가져오기 및 내보내기, 서명·검증, 비추출 키와 용도 제약을 구현했다. RFC 4231 벡터와 JRE 6u45 집중 회귀 65건이 통과했다(2026-12-15).
      - [x] P63-07-h2-b. HKDF·PBKDF2 원시 키 가져오기와 `deriveBits`·HMAC `deriveKey`를 구현했다. 표준 HKDF 벡터, PBKDF2의 이진 암호와 복수 블록, 권한 및 창·워커 간 비추출 키 복제를 포함한 JRE 6u45 집중 회귀 106건이 통과했다(2026-12-15).
    - [x] P63-07-h3. AES-GCM·CBC·CTR·KW와 키 생성·가져오기·내보내기 및 래핑을 구현했다. 세 AES 키 길이, 알려진 벡터, 잘못된 태그·카운터·길이를 검증했다.
      - [x] P63-07-h3-a. 기존 AES·GHASH를 공용 Java 6 모듈로 옮기고 AES 복호 라운드를 추가했다. 세 키 길이의 FIPS 197 벡터와 제자리 다중 블록 복호, 선택 TLS 회귀 134건 통과 및 독립 JAR의 의존 경계를 확인했다(2026-12-15).
      - [x] P63-07-h3-b. AES-CBC·CTR·GCM·KW 및 raw·JWK 키와 래핑을 구현했다. 독립 비교 벡터, 권한·패딩·태그·카운터 오류와 실제 페이지 암호 연산을 포함한 JRE 6u45 집중 회귀 57건이 통과했다(2026-12-15).
    - [x] P63-07-h4. RSA-OAEP·PSS·PKCS1과 세 NIST 곡선의 ECDSA·ECDH 및 SPKI·PKCS#8·JWK를 구현했다. 공개 벡터, 키 형식 검증, 잘못된 서명·암호문 및 두 실제 HTML5test 실행으로 확인했다.
      - [x] P63-07-h4-a. RSA-OAEP·PSS·PKCS1, RSA 키 생성·입출력·래핑을 구현했다. RFC 9474 PSS 서명, JRE 6u45의 DER·JWK 왕복과 SHA-512 OAEP 및 오류를 검증했다(2026-12-15).
      - [x] P63-07-h4-b. 공용 NIST 곡선으로 P-256·384·521 ECDSA·ECDH를 구현했다. 원시 점·SPKI·PKCS#8·JWK, 키 용도 및 RFC 6979 서명과 RFC 5903 공유 비밀을 포함한 JRE 6u45 집중 회귀 19건이 통과했다(2026-12-15).
      - [x] P63-07-h4-c. JRE 6u45 실제 컴포넌트·데스크톱 HTML5test에서 `security.crypto`가 Yes이고 448/588을 기록했다. 두 구성의 사이트 문서에서 알고리즘 시험 17개가 각각 성공했다(2026-12-15).
  - [x] P63-07-i. `getDisplayMedia`(권한 확인 뒤 `java.awt.Robot` 화면 캡처, 트랙 수명). JRE 6u45 실제 Swing에서 모니터 선택 취소, 제한 영역의 화면, 복제 트랙과 이동 시 해제를 검증했다. 실제 두 HTML5test에서 화면 공유가 Yes였다(2026-12-15).
    - [x] P63-07-i1. 보안 Window의 `getDisplayMedia`, 순간 사용자 활성화·창 포커스·`display-capture` 권한 정책과 요청 수명을 구현했다. 미허용·비활성·잘못된 제약과 문서 이동 중 취소를 포함한 JRE 6u45 집중 회귀 16건이 통과했다(2026-12-15).
    - [x] P63-07-i2. 요청별 모니터 선택, Java 6 Robot 입력, 공유 중지와 트랙 설정을 구현했다. JRE 6u45에서 실제 색상 프레임과 이동 시 입력 해제를 검증하고 두 HTML5test 구성의 453/588을 확인했다(2026-12-15).
  - [x] P63-07-j. `enumerateDevices`(Java Sound 장치와 호스트 영상 공급자, 권한 전 레이블 숨김, `devicechange`). JRE 6u45 집중 회귀와 두 실제 HTML5test 구성에서 확인했다(2026-12-15).
    - [x] P63-07-j1. `MediaCaptureProvider`의 선택적 장치 목록과 Java Sound 입력 탐색을 추가했다. 기본 믹서를 우선하고 JRE 6u45 시험에서 장치를 열지 않는 탐색과 장치 키를 검증했다(2026-12-15).
    - [x] P63-07-j2. 보안 문서의 `enumerateDevices`와 `devicechange`를 연결했다. 카메라·마이크 정책, 캡처 전 정보 제한, 숨김·이동 및 변경 스냅샷을 검증했다. 실제 두 HTML5test에서 장치 열거가 Yes이며 총점은 456/588이다(2026-12-15).
  - [x] P63-07-k. WebRTC 1.0 전송 인터페이스 `RTCIceTransport`·`RTCDtlsTransport`·`RTCSctpTransport`, `RTCCertificate`(`generateCertificate`), `pc.sctp`·`addTransceiver`·송수신기 전송을 구현했다. 실제 두 HTML5test 구성에서 해당 행이 Yes였으며 적용 범위는 API 계약 5.59에 기록했다(2026-12-15).
    - [x] P63-07-k1. 기존 ICE·DTLS·SCTP 구현의 후보, 지명 경로와 ICE·SCTP 파라미터, 인증된 원격 DER 체인을 조회할 수 있게 했다. JRE 6u45에서 TLS 집중 시험 29건과 선택 TLS를 포함한 ICE·DTLS·SCTP 통합 26건이 통과했다(2026-12-15).
    - [x] P63-07-k2. `RTCIceTransport`·`RTCDtlsTransport`·`RTCSctpTransport`의 브랜드, 상태 이벤트, `pc.sctp` 및 송수신기 전송 속성을 실제 연결에 노출했다. JRE 6u45의 선택 TLS·비디오 포함 집중 시험 17건에서 연결·재시작·종료와 전송 객체 정체성을 검증했다(2026-12-15).
    - [x] P63-07-k3. ECDSA·RSA `RTCCertificate` 생성·지문·만료 및 오리진별 사용을 구현했다. 실제 DTLS에서 인증서를 사용하고, 선택 TLS 미포함 구성과 프로세스 내 구조화 복제를 검증했다. 영속 저장은 P63-11-a에서 다룬다(2026-12-15).
      - [x] P63-07-k3-a. ECDSA P-256 `generateCertificate`와 만료·지문·`RTCConfiguration.certificates`를 연결했다. JRE 6u45의 선택 TLS 실연결, ICE 재시작과 인증서 재사용 및 선택 모듈 미포함 구성을 검증했다(2026-12-15).
      - [x] P63-07-k3-b. RSA 2048·SHA-256 인증서와 대응 DTLS 서명·암호군 협상을 연결했다. RSA 피어와 ECDSA 피어 사이의 양쪽 DTLS 역할에서 실제 상호 인증을 검증했다(2026-12-15).
      - [x] P63-07-k3-c. 프로세스 내 구조화 복제에서 인증서의 발급 오리진과 키 핸들을 보존했다. 같은 오리진만 복제한 인증서를 서명에 사용할 수 있음을 확인했다. 영속 저장소 왕복은 P63-11-a에서 검증한다.
    - [x] P63-07-k4. `addTransceiver`와 트랜시버의 송수신자·방향·중지 및 SDP 연결을 구현했다. 빈 미디어와 로컬 트랙, 협상·거절 및 실제 두 HTML5test 구성을 검증했다(2026-12-15).
      - [x] P63-07-k4-a. `addTransceiver`의 종류·로컬 트랙 인수, 고정 송수신 객체와 방향 변경·중지를 제안 SDP에 연결했다. 빈 오디오, 선택 비디오, 로컬 트랙 및 미지원 입력을 포함한 JRE 6u45 집중 회귀 18건을 통과했다(2026-12-15).
      - [x] P63-07-k4-b. 원격 미디어를 같은 수신 트랙에 연결하고 협상 방향과 수명을 검증했다. JRE 6u45 실제 피어 집중 27건과 실제 컴포넌트·데스크톱 HTML5test의 전송 행을 확인했다(2026-12-15).
  - [x] P63-07-l. Credential Management의 암호·연합 자격 증명과 호스트 저장소·사용자 동의를 구현했다. 실제 두 HTML5test에서 Credential Management가 Yes였다. WebAuthn 인증 장치(`PublicKeyCredential`)는 EXC-17 범위다(2026-12-15).
    - [x] P63-07-l1. 보안 Window의 자격 증명 인터페이스와 `create`를 연결했다. 사전·HTML 폼의 암호와 연합 공급자, 오리진 및 타입 검증을 포함한 JRE 6u45 집중 시험 11건을 통과했다(2026-12-15).
    - [x] P63-07-l2. 호스트 저장소와 저장·선택 동의, `get`·`store`·`preventSilentAccess` 및 문서 수명을 연결했다. 교차 오리진 프레임과 사용자 거절·중단을 포함해 JRE 6u45 Maven 집중 시험 18건을 통과했다(2026-12-15).
- [x] P63-08. 미디어 요소와 스트리밍.
  - [x] P63-08-a. `AudioTrackList`·`VideoTrackList`에 실시간 및 파일 트랙을 열거하고 활성·선택과 이벤트를 적용했다. 실제 두 HTML5test의 관련 두 행이 Yes였다(2026-12-15).
    - [x] P63-08-a1. `HTMLMediaElement`의 살아 있는 목록과 트랙 메타데이터, 인덱스·ID 조회, `TrackEvent`를 구현했다. 실시간 스트림의 구성원 및 선택·활성 상태를 재생에 연결하고 소스 교체, 기존 자막·WebRTC를 포함한 JRE 6u45 집중 검사 59건을 통과했다(2026-12-15).
    - [x] P63-08-a2. 오디오와 선택 비디오 컨테이너의 지원 트랙을 ID로 재생 경로에 연결했다. 독립 PCM·영상 화소, 변경 시 재생 위치, 실패 소스와 실제 두 HTML5test를 검증했다(2026-12-15).
      - [x] P63-08-a2-a. 단일 PCM과 WebM Opus·Vorbis, MP4 FLAC, Ogg의 지원 트랙을 기존 PCM 출력과 한 시간축에 연결했다. MP4의 독립 PCM 대조와 WebM·Ogg의 두 트랙 선택을 포함해 JRE 6u45에서 91건을 통과했다(2026-12-15).
      - [x] P63-08-a2-b. 선택 비디오 모듈의 WebM VP8·VP9·AV1 트랙과 함께 표시되는 오디오를 목록에 연결했다. 정지 위치에서 VP8 영상 화소가 바뀌는 것을 포함한 JRE 6u45 집중 시험 44건과 실제 두 HTML5test를 확인했다(2026-12-15).
  - [x] P63-08-b. Media Source Extensions(`MediaSource`, `SourceBuffer`, `isTypeSupported`)를 WebM Opus·Vorbis와 조각화 ISO BMFF FLAC, 모듈 활성 시 WebM VP8·VP9·AV1에 연결했다. AAC 바이트 스트림은 P63-09-a 정책대로 거부한다. MPEG-2 TS는 현재 지원 복호기 범위에 해당하는 형식이 없으며 P63-09-b에서 평가한다(2026-12-15).
    - [x] P63-08-b1. WebM 및 조각화 ISO BMFF의 초기화·미디어 단위를 분리 수신하고 조각의 시간값과 표본 범위를 확인한다. 나뉜 헤더·본문, 길이 미정 WebM, 잘림·리셋 및 주변 복호를 포함한 JRE 6u45 시험 24건을 통과했다(2026-12-15).
    - [x] P63-08-b2. `MediaSource`·`SourceBuffer`·객체 URL, 지원 형식 판단, 연결·해제·종료와 비동기 갱신을 구현했다. 복사, 오리진·CSP, 잘못된 추가, 중단·재추가, 구간 제거를 JRE 6u45 집중 검사로 확인했다(2026-12-15).
    - [x] P63-08-b3. 추가·삭제된 범위와 탐색을 오디오·선택 영상 재생기에 연결했다. EOF 전 PCM·VP8, 추가 후 재개, VP9·AV1 화면, 시간 오프셋·창과 세 실제 HTML5test 구성을 JRE 6u45에서 검증했다(2026-12-15).
  - [x] P63-08-c. Encrypted Media Extensions의 Clear Key(`org.w3.clearkey`)로 ISO BMFF FLAC의 CENC `cenc`·`cbcs` 복호를 지원하고 다른 키 시스템에는 미지원 응답을 반환한다. EXC-07을 정정하고 실제 두 HTML5test 구성에서 EME와 CBCS 재생을 확인했다(2026-12-15).
    - [x] P63-08-c1. 보안 창의 키 시스템 질의, 임시 세션, keyids·cenc 초기화, Clear Key JWK와 키 상태·종료를 구현했다. 잘못된 초기화·라이선스, 미지원 키 시스템과 영속 세션, 같은 키 ID 대조 및 이벤트 순서를 포함한 JRE 6u45 집중 시험 18건이 통과했다(2026-12-15).
    - [x] P63-08-c2. ISO BMFF의 tenc·pssh·senc·보조 정보와 샘플별 AES-CTR `cenc`·AES-CBC 패턴 `cbcs`의 복호를 기존 MP4 FLAC 샘플 판독에 연결했다. 암호화 표본, 서브샘플·키 상태·손상 입력 및 독립 PCM을 대조했다(2026-12-15).
      - [x] P63-08-c2-a. 8·16바이트 IV의 AES-CTR 및 상수·표본 IV와 crypt/skip 패턴의 AES-CBC를 연결했다. 여러 암호·평문 서브샘플, 하위 64비트 카운터 순환, 부분 블록, 키 누락을 NIST 벡터와 JRE AES 참조로 포함한 JRE 6u45 집중 시험 23건이 통과했다(2026-12-15).
      - [x] P63-08-c2-b. MP4의 암호 샘플 엔트리와 트랙 기본값·보조 정보·표본 그룹을 기존 ISO BMFF 표본 색인에 연결했다. FFmpeg CENC 일반 파일과 CBCS 조각의 PCM을 독립 해시로 확인하고 JRE 6u45 집중 시험 48건을 통과했다(2026-12-15).
    - [x] P63-08-c3. `HTMLMediaElement.setMediaKeys`, `mediaKeys`, `MediaEncryptedEvent` 및 키 대기·재개를 연결했다. 직접 MP4와 SourceBuffer의 실제 PCM, 문서·키 수명, 리디렉션 데이터 가림을 검증했고 두 HTML5test 구성에서 `streaming.eme` Yes 및 비인가 키 시스템 거부를 확인했다(2026-12-15).
  - [x] P63-08-d. HLS(m3u8)·DASH(MPD)를 지원하는 컨테이너·코덱으로 재생하고 `canPlayType`에 연결했다. 범위는 계약 5.64에 기록했다(2026-12-16).
    - [x] P63-08-d1. HLS 마스터·미디어 플레이리스트와 DASH MPD의 네임스페이스, 표현, 상속 주소, 초기화, 바이트 범위, 시간축을 구분했다. HLS 키 선언과 실시간 순번, DASH 반복·실시간 창, 잘못된 데이터를 포함해 JRE 6u45 집중 시험 85건을 통과했다(2026-12-15).
    - [x] P63-08-d2. HLS 변형과 DASH 표현의 지원 코덱을 선택해 바이트 범위·분할·라이브 갱신·AES-128을 기존 증분 재생 경로에 연결했다. HLS 조각 범위·키와 목록 갱신, DASH 번호 조각, 패킹 MP3 PCM 및 취소를 포함해 JRE 6u45 집중 시험 90건을 통과했다(2026-12-16).
    - [x] P63-08-d3. 일반 미디어 요소와 독립 미디어 문서에 매니페스트 요청·취소 및 `canPlayType`을 적용했다. 실제 HTTP 범위·CSP, 독립 문서, 선택 영상의 Swing 화소와 두 HTML5test 구성의 스트림 재생을 검증했다(2026-12-16).
  - [x] P63-08-e. `MediaRecorder`(오디오 인코더 선택, 모듈 활성 시 VP8 영상, WebM 출력, 데이터 이벤트와 수명).
    - [x] P63-08-e1. Java 6 PCM16 모노·스테레오 Vorbis 인코더와 종료 전 겹침을 구현했다. 내부 복호기의 무음·신호·채널·길이와 독립 FFmpeg PCM을 검증했다(2026-12-16).
    - [x] P63-08-e2. 녹음용 무손실 FLAC·Vorbis의 Ogg, 다중 Vorbis·선택 VP8 패킷의 WebM 출력기를 만들었다. 잘라 전달한 조각을 재결합한 PCM, 다중 트랙 및 마지막 패딩을 JRE 6과 FFmpeg로 검증했다(2026-12-16).
    - [x] P63-08-e3. MediaStream 구독, MediaRecorder와 BlobEvent, 시작·일시정지·재개·데이터 요구·종료 및 페이지 수명을 연결한다. 합성 캡처의 FLAC PCM과 선택 모듈 VP8·Vorbis 녹화본 재생, 이벤트 및 HTML5test 양쪽의 `rtc.recorder` Yes를 검증했다.
- [x] P63-09. 오디오 코덱. 상용 라이선스가 필요한 오디오 형식의 지원 제외를 기능 표 8.2절에 기록하고 기존 전용 코드를 별도 서브프로젝트로 분리했다. 기본 배포에서 제외 형식이 광고되지 않는 것을 JRE 6u45에서 확인했다.
  - [x] P63-09-a. AAC-LC·HE-AAC를 기본 브라우저의 지원 제외로 처리했다(2026-12-15 사용자 결정). 기존 AAC-LC 소스를 Maven 빌드 외부의 `commercialCodecs`로 옮겼다. JRE 6u45에서 기본 JAR의 AAC 미포함, AAC MIME·MP4 코덱 미광고와 복호 거부, MP4 FLAC 광고 유지, 별도 AAC 전용 15건을 확인했다. [AAC 조사 기록](docs/progress/html5test.md#aac-라이선스-조사-p63-09-a-2026-12-15)
  - [x] P63-09-b. E-AC-3와 결합된 Dolby Digital 경로를 기본 구현에서 분리했다. 독립 AC-3 지원의 권리 범위는 현재 확인한 자료에서 확정할 수 없어 검증을 생략했다.
    - [x] P63-09-b1. AC-3·E-AC-3 동기 프레임의 길이, 표본율, 블록 수, 채널·서브스트림을 읽고 FFmpeg 독립 인코딩 및 합성 헤더와 JRE 6u45에서 대조했다. 2026-12-16에 공유 파서와 전용 시험을 `commercialCodecs`로 옮겼다.
    - P63-09-b2. AC-3·E-AC-3 결합 복호 구현은 2026-12-16 사용자 정책에 따라 제외한다.
    - P63-09-b3. 해당 코덱을 사용한 MP4·TS 재생 통합은 2026-12-16 사용자 정책에 따라 제외한다.
  - [x] P63-09-c. AC-4(ETSI TS 103 190)와 MPEG-H 3D Audio(ISO/IEC 23008-3)는 상용 라이선스 프로그램이 있어 2026-12-16 사용자 정책에 따라 구현 대상에서 제외했다. 기존 전용 복호 소스는 없다.
    - [x] P63-09-c1. AC-4의 ETSI 공개 규격과 MPEG-H 3D Audio 4판의 공식 목록·공개 DIS 및 적합성 자료 위치를 확인했다. 규격 범위와 재사용 조건이 확인된 자료의 범위를 [조사 기록](docs/progress/html5test.md#오디오-코덱-규격-조사-p63-09-bc)에 기록했다.
    - P63-09-c2. AC-4 복호와 MP4 재생 통합은 2026-12-16 사용자 정책에 따라 제외한다.
    - P63-09-c3. MPEG-H 복호와 MP4 재생 통합은 2026-12-16 사용자 정책에 따라 제외한다.
- [x] P63-10. SVG DOM 인터페이스. `SVGForeignObjectElement`와 HTML 내용 표시, `SVGFilterElement`와 `SVGFE*Element`(상수와 애니메이션 속성), SVG 1.1/2 IDL 목록의 나머지 요소 인터페이스. 완료 조건: 인터페이스 대조와 그리기 시험, html5test `svg.foreignobject`·`svg.filters` 통과.
  - [x] P63-10-a. `SVGForeignObjectElement`의 `x`·`y`·`width`·`height` 및 `getBBox`를 SVG DOM과 연결하고 SVG 좌표에 XHTML·CSS 내용을 그린다. 인라인 HTML·독립 SVG 이미지에서 크기 변경, 이동·클리핑 및 네임스페이스를 검증했다. 이미지에는 스크립트 호스트·외부 리소스 로더를 연결하지 않으며 실제 외부 연결이 없음을 확인했다.
  - [x] P63-10-b. Filter Effects Level 1의 필터와 프리미티브, 보조 조명·채널 요소의 상수, 타입별 애니메이션 반영 및 설정 메서드를 연결한다. JRE 6에서 타입과 목록·스칼라 반영, feOffset 변경 후 화소 이동 및 HTML5test `svg.filters`를 확인했다.
  - [x] P63-10-c. SVG 1.1·2 IDL의 나머지 요소 계층과 멤버를 대조하고 인라인, XML 및 분리 노드에서 동작을 검증한다.
    - [x] P63-10-c1. SVG 1.1·2 요소 목록을 프로토타입에 연결하고 기본 도형·링크·이미지·정의 요소의 길이·문자열·열거·뷰박스 속성을 JRE 6에서 검증했다.
    - [x] P63-10-c2. 그래픽 좌표계와 변환 목록·기하 및 SVG 기본값 생성 메서드를 렌더러 데이터에 연결했다.
      - [x] P63-10-c2-a. 렌더러의 실제 도형과 선을 사용해 경로 길이·위치·채움/선 영역과 `pathLength`를 연결했다. 떨어진 하위 경로와 CSS 채움 규칙, 빈 경로를 JRE 6에서 검증했다.
      - [x] P63-10-c2-b. SVG 변환 객체·목록, 뷰포트 좌표 행렬과 기본 생성 메서드를 연결했다. 중첩 SVG·HTML 위치와 변환 변경 뒤의 화소를 확인했다.
        - [x] P63-10-c2-b1. `getCTM`·`getScreenCTM` 및 SVG 1.1 상대 행렬을 SVG 렌더러의 변환과 HTML 뷰포트 위치에 연결했다. JRE 6에서 중첩 viewBox와 화면 행렬 위치의 실제 화소를 확인했다.
        - [x] P63-10-c2-b2. SVGTransform 값·목록과 루트의 SVG 길이·점·사각형·행렬·변환 생성 메서드를 연결했다. 반영한 변환으로 그림이 움직이는지 확인했다. 각도 생성은 마커와 함께 P63-10-c3에서 추적한다.
    - [x] P63-10-c3. 텍스트·마커·SVG 1.1 레거시 멤버의 남은 목록을 검증하고 지원 및 미해결 범위를 기록한다.
      - [x] P63-10-c3-a. SVGAngle의 단위와 마커 방향 반영·메서드를 연결했다. JRE 6에서 방향 변경 뒤 화소를 검증했다.
      - [x] P63-10-c3-b. SVG 텍스트 위치·측정과 나머지 레거시 멤버를 SVG 1.1·2 IDL에 맞춰 연결한다.
        - [x] P63-10-c3-b1. 글리프 배치의 문자 수·길이·시작·끝·범위·회전 및 위치에 따른 문자 인덱스를 JRE 6에서 검증했다.
        - [x] P63-10-c3-b2. SVG 텍스트 위치의 길이 목록과 다각형 점 목록을 연결하고 DOM 변경에 따른 화면 갱신을 JRE 6에서 검증했다.
        - [x] P63-10-c3-b3. 텍스트 길이 보정과 선택, SVG 1.1 뷰포트·애니메이션 등 레거시 연산을 대조하고 남은 동작을 검증한다.
          - [x] P63-10-c3-b3-a. 연속 가로 SVG 텍스트의 길이·간격·글리프 보정을 `SvgText`와 `SvgTextQueries`에 적용했다. 중첩 tspan, 동적 속성, 문자 위치와 실제 픽셀을 JRE 6에서 검증했다.
          - [x] P63-10-c3-b3-b. 텍스트 선택과 Selection API를 연결한다. SVG 1.1 뷰포트·애니메이션 연산과 양방향 텍스트·분리 덩어리의 길이 보정을 계속 대조한다.
            - [x] P63-10-c3-b3-b5. 절대 x·y가 분리된 덩어리의 길이 보정을 배치보다 먼저 적용한다. DOM 문자 위치와 렌더링 폭이 각각 절대 위치와 요청한 글리프 배율을 유지하는지 대조했다.
            - [x] P63-10-c3-b3-b6. 같은 수평 축의 양방향 SVG 텍스트를 군집 단위로 재배열하고 길이 및 간격과 논리 DOM 인덱스를 확인했다.
            - [x] P63-10-c3-b3-b7. 양방향 텍스트의 상대 이동·경로·중첩 길이 보정 및 SVG 1.1 레거시 연산의 나머지를 대조한다.
              - [x] P63-10-c3-b3-b7-a. Unicode 18 글자 군집 정보를 SVG 길이 보정·양방향 처리에 공유하고 ZWJ 이모지의 내부 간격을 검증했다.
              - [x] P63-10-c3-b3-b7-b. `SvgText`에서 `textPath`의 `dx`·`dy`·회전, `pathLength` 거리 환산, 끊어진 하위 경로 및 상대 이동 없는 양방향 spacing을 JRE 6으로 검증했다.
              - [x] P63-10-c3-b3-b7-c. 양방향 순서와 상대 이동·중첩 길이 보정을 함께 적용한 가로 SVG의 문자 좌표 및 픽셀을 JRE 6으로 검증했다. 중첩한 위치 목록에서 0을 포함한 자손 값을 우선한다.
              - [x] P63-10-c3-b3-b7-d. SVG 1.1 레거시 뷰포트·애니메이션 항목을 대조하고 실제 화면과 시간 조회·제어를 검증한다.
                - [x] P63-10-c3-b3-b7-d1. SVG 루트의 `currentScale`과 실시간 `currentTranslate`를 뷰포트 행렬과 Swing 다시 그리기에 연결했다. JRE 6에서 중첩 SVG 제한, 좌표와 화면 화소를 검증했다.
                - [x] P63-10-c3-b3-b7-d2. SVG 1.1 뷰 선택과 교차·포함 조회를 검증하고 기능 표에 적용 범위를 기록했다.
                  - [x] P63-10-c3-b3-b7-d2-a. 기본 도형·문자의 교차·포함 질의에서 채움·선, 변환, pointer-events와 정적 NodeList를 JRE 6에서 검증했다.
                  - [x] P63-10-c3-b3-b7-d2-b. 클립 경로와 use 참조 인스턴스의 기하를 교차·포함 조회에 연결하고 JRE 6에서 검증했다.
                  - [x] P63-10-c3-b3-b7-d2-c. SVG 1.1 뷰 선택을 렌더링과 레거시 뷰 조회에 연결하고 검증했다.
                    - [x] P63-10-c3-b3-b7-d2-c1. 인라인 SVG의 이름 있는 `view` 탐색과 해제를 `currentView`·`useCurrentView`, 좌표 조회 및 Swing 화소로 JRE 6에서 검증했다.
                    - [x] P63-10-c3-b3-b7-d2-c2. SVG 뷰 명세 프래그먼트 `svgView(...)`와 외부 SVG 이미지의 이름 있는 뷰 선택을 검증했다.
                      - [x] P63-10-c3-b3-b7-d2-c2-a. HTTP SVG 이미지 주소의 이름 있는 뷰를 디코더에 전달한다. 같은 응답의 기본 뷰와 이름 있는 뷰의 다른 화소를 JRE 6에서 검증했다.
                      - [x] P63-10-c3-b3-b7-d2-c2-b. `svgView(...)`의 문법과 뷰 변환 및 읽기 전용 DOM 조회를 JRE 6에서 검증했다.
                - [x] P63-10-c3-b3-b7-d3. SVG 애니메이션 시간축과 관련 DOM 인터페이스를 렌더링에 연결하고 시간 제어·동적 그림을 검증한다.
                  - [x] P63-10-c3-b3-b7-d3-a. SVG 프래그먼트 시간축과 시계 문자열을 구현했다. 시작 전 탐색, 정지·재개, 유한·잘못된 시간과 공개 조회를 JRE 6에서 검증했다.
                  - [x] P63-10-c3-b3-b7-d3-b. 정적 수치 시작·끝·반복 구간과 animate·set·animateTransform의 값 표본을 DOM 조회와 화면에 반영했다. 기본값, 프레임 진행, 정지·탐색을 JRE 6에서 검증했다.
                    - [x] P63-10-c3-b3-b7-d3-b1. 수치 begin·dur·end·repeat 구간의 표본을 렌더러에 반영했다. 정지 상태의 탐색에서 SVG화소, 좌표와 원본 속성 보존을 JRE 6으로 검증했다.
                    - [x] P63-10-c3-b3-b7-d3-b2. SVG 프레임 예약과 길이·스칼라·변환 animVal 조회를 연결하고, 지연 시작과 일시 정지·탐색 후 그림을 JRE 6에서 검증했다. 프레임 예약은 문서 표현 상태에서 정리한다.
                  - [x] P63-10-c3-b3-b7-d3-c. 시간 이벤트, 연결형 시간·이벤트 시작과 motion 등 나머지 SVG 애니메이션 인터페이스를 대조하고 검증한다.
                    - [x] P63-10-c3-b3-b7-d3-c1. `beginElement`·`endElement`와 오프셋 메서드 및 restart 정책을 시간 구간에 반영했다. 시작·종료 예약과 되감기 후 화소를 JRE 6에서 검증했다.
                    - [x] P63-10-c3-b3-b7-d3-c2. 연결형 시간과 이벤트 시작, begin·repeat·end 전달 및 리스너 정리 경로를 검증했다.
                      - [x] P63-10-c3-b3-b7-d3-c2-a. SVG TimeEvent와 begin·repeat·end의 실제 시간축 전달을 JRE 6에서 검증했다. 문서 폐기 시 대기 이벤트를 차단한다.
                      - [x] P63-10-c3-b3-b7-d3-c2-b. 이벤트 기반 및 다른 애니메이션과 연결된 오프셋을 시간 목록에 연결하고 시작 구간의 실제 화소를 JRE 6에서 검증했다.
                    - [x] P63-10-c3-b3-b7-d3-c3. animateMotion과 키 시각·보간 변형을 JRE 6 좌표 및 화소에서 대조했다.
                      - [x] P63-10-c3-b3-b7-d3-c3-a. 경로와 mpath를 따라 움직이는 모션, 접선 회전과 keyTimes·paced·spline의 대표 길이 표본을 JRE 6의 좌표와 화소에서 검증했다.
                      - [x] P63-10-c3-b3-b7-d3-c3-b. 반복 누적·합성, 절대·상대 길이·경로·점 목록 보간을 JRE 6에서 대조했다.
                        - [x] P63-10-c3-b3-b7-d3-c3-b1. `SvgSmil`·`SvgMotion`에 반복 끝값, 시작 순서, by 및 합성 값을 연결했다. JRE 6에서 반복 경계·고정 값, 합성 행렬과 실제 화소를 확인했다.
                        - [x] P63-10-c3-b3-b7-d3-c3-b2. 절대 길이·같은 경로 명령·같은 수의 점 및 경로·좌표 모션의 암묵 키를 보간했다. JRE 6에서 길이와 좌표를 SVG DOM 및 Swing 화면과 대조했다.
                        - [x] P63-10-c3-b3-b7-d3-c3-b3. 문맥에 따라 단위가 바뀌는 길이와 목록, 하위 경로 경계 및 첫 화면 이전 DOM 조회를 `SvgSmil`·`SvgRoute`·`SvgImage`에 연결했다. JRE 6에서 속성·위치와 화소를 검증했다.
                    - [x] P63-10-c3-b3-b7-d3-c4. SVG 애니메이션의 `onbegin`·`onrepeat`·`onend` 이벤트 핸들러와 SVG 1.1의 `min`·`max` 및 연결형 시간 목록의 남은 사례를 JRE 6에서 검증한다.
            - [x] P63-10-c3-b3-b1. `selectSubString`과 DOM Selection 경계점을 연결했다. 중첩 tspan, 압축한 공백, 보충 문자 및 범위 오류를 JRE 6에서 검증했다.
            - [x] P63-10-c3-b3-b2. 같은 SVG text 배치의 선택 강조와 클립보드 복사를 연결했다. HTML 조상의 CSS 변환과 Swing Ctrl+C를 JRE 6에서 확인했다.
            - [x] P63-10-c3-b3-b3. SVG 루트 CSS 변환 중복을 수정하고 SVG·HTML에 걸친 선택과 복사를 확인했다.
              - [x] P63-10-c3-b3-b3-a. `InlineSvg`, `SvgRenderer`, `SvgCoordinateQueries`의 루트 CSS transform을 한 번만 적용하고 픽셀·행렬·선택 표시를 JRE 6에서 검증했다.
              - [x] P63-10-c3-b3-b3-b. 인라인 SVG text 배치 여러 개와 HTML을 가로지르는 Selection 강조와 복사를 Swing에서 검증했다.
            - [x] P63-10-c3-b3-b4. `SvgViewportBindings`의 뷰포트 조회, `deselectAll`과 SVG 2 다시 그리기 호환 메서드를 JRE 6 실제 페이지와 DOM에서 검증했다.
- [x] P63-11. 저장소와 오프라인. IndexedDB, Cache 및 Service Worker의 계획 사례를 JRE 6과 실제 HTML5test로 검증했다.
  - [x] P63-11-a. IndexedDB의 트랜잭션, 객체 저장소, 인덱스, 커서, 키 범위, Blob·ArrayBuffer, 오리진별 저장 파일과 `clean()` 연동을 검증했다. 같은 오리진에서 RTCCertificate를 복원해 서명기 핸들과 만료가 유지되는지 선택 TLS 환경에서 확인했다.
    - [x] P63-11-a1. IndexedDB 3.0의 키 변환, 정렬, 키 범위와 키 경로를 구현했다. 숫자·날짜·문자열·바이너리·배열, 잘못된 키와 생성 키 삽입을 검증했다.
      - [x] P63-11-a1-a. 값과 저장 키의 변환, 비교, 열린·닫힌 키 범위를 구현하고 JRE 6에서 검증했다.
      - [x] P63-11-a1-b. 단일·복합 키 경로, multiEntry와 생성 키 주입을 구현하고 JRE 6에서 검증했다.
    - [x] P63-11-a2. 오리진별 카탈로그, 객체 저장소·인덱스·버전과 트랜잭션 및 커서의 저장 로직을 JRE 6에서 검증했다.
      - [x] P63-11-a2-a. 메모리 카탈로그와 버전 변경, 스토어 범위별 트랜잭션 예약, 확정·중단 및 정리를 JRE 6에서 검증했다.
      - [x] P63-11-a2-b. 인덱스, 레코드 사용량과 생성 키의 저장소 변경 규칙을 구현하고 JRE 6에서 검증했다.
      - [x] P63-11-a2-c. 스토어와 인덱스 커서의 범위·순서·반복 및 갱신을 JRE 6에서 검증했다.
    - [x] P63-11-a3. Window·Worker의 IndexedDB 요청, 이벤트, 업그레이드, 트랜잭션·범위·커서 인터페이스를 연결하고 구현한 동작을 JRE 6u45에서 검증했다.
      - [x] P63-11-a3-a. 팩토리, 연결 대기, 버전 변경, 요청 큐와 객체 저장소·인덱스·커서의 기본 동작을 연결한다. 실제 페이지와 Worker에서 비동기 순서, 생성 키, 값 복제, 오류 기본 동작 취소, 버전 변경 통지를 JRE 6u45에서 검증했다.
      - [x] P63-11-a3-b. 스키마 이름 변경, 순서가 교차하는 스키마·레코드 연산과 예외에 따른 자동 중단을 IndexedDB 작업 초안 및 실제 페이지 사례와 대조했다. 고유 인덱스 생성 중 중복을 만나면 앞선 요청 이벤트 전달 이후 변경을 롤백한다.
    - [x] P63-11-a4. 프로세스 임시 파일에 구조화 복제 그래프를 기록한다. Blob·ArrayBuffer·RTCCertificate 저장·복원, 손상 복구와 clean을 JRE 6u45에서 검증했다.
      - [x] P63-11-a4-a. 참조 번호를 사용하는 구조화 복제 이진 형식에서 순환·바이너리·File 및 불투명 키 핸들의 왕복과 손상 입력을 JRE 6u45에서 검증했다. 선택 TLS 환경의 같은 오리진에서 복원한 RTCCertificate의 만료와 서명기 사용을 확인했다.
      - [x] P63-11-a4-b. 스토어 스키마·생성 키·레코드·인덱스의 확정 파일과 오리진 격리, 손상 초기화 및 clean 연동을 검증했다. 쓰기 실패가 기존 확정 상태에 영향을 주지 않고 새 연결에서 파일을 다시 읽는다.
    - [x] P63-11-a5. JRE 6u45의 실제 페이지·Worker와 HTML5test에서 IndexedDB 기본·Blob·ArrayBuffer 항목을 검증했다. 기본 컴포넌트에서 세 행이 Yes이고 점수는 501/588이다.
  - [x] P63-11-b. Service Worker와 Cache API의 등록·범위·수명 주기, fetch 가로채기, 보안 컨텍스트 및 정리를 검증했다.
    - [x] P63-11-b1. 보안 Window·Worker의 CacheStorage·Cache, 요청·응답 스냅샷, Vary 조회와 addAll 원자성 및 clean 연동을 구현했다. JRE 6u45에서 로컬 HTTP 응답의 저장·조회, 오리진 격리와 같은 오리진 Worker 공유, 실패 배치 롤백을 검증했다.
    - [x] P63-11-b2. 보안 문맥과 같은 오리진·스코프를 검사하는 Service Worker 등록, 갱신·설치·활성화·해제, Worker 전역과 이벤트를 구현하고 검증했다.
      - [x] P63-11-b2-a. 등록 URL, 기본 스코프, Service-Worker-Allowed 상한, 같은 오리진과 신뢰 문맥을 검증하고 진입 파일 네트워크 요청을 준비했다. 로컬 HTTP 서버에서 진입 리디렉션 차단을 확인했다.
      - [x] P63-11-b2-b. 등록·갱신·해제 작업을 연결하고 워커에서 스크립트 평가, 설치·활성화 이벤트와 비동기 수명 연장을 실행한다.
        - [x] P63-11-b2-b1. 보안 Window에서 등록·조회, 같은 일반 스크립트 갱신, 등록 해제, install·activate 및 waitUntil을 실제 페이지에서 검증했다.
        - [x] P63-11-b2-b2. 복수 Window 클라이언트의 대기 워커 교체와 clients·메시지 이벤트, 정적 모듈 그래프 업데이트 및 등록 수명을 대조했다.
          - [x] P63-11-b2-b2-a. 같은 컴포넌트의 제어 문서를 추적하고 마지막 기존 제어 문서가 닫힌 뒤 설치한 갱신을 활성화한다. 별도 프레임 두 개로 대기 조건을 검증한다.
          - [x] P63-11-b2-b2-b. Clients 조회·제어 양도·메시지와 등록 해제 수명을 여러 Window에서 검증했다.
            - [x] P63-11-b2-b2-b1. 같은 오리진 Window 클라이언트의 조회 및 claim, 양방향 구조화 메시지를 검증했다. 제어 범위, 신뢰 이벤트, 송신 Window와 ArrayBuffer 양방향 전달을 실제 Swing 페이지로 대조했다.
            - [x] P63-11-b2-b2-b2. 기존 제어 문서가 남아 있을 때 등록 해제 및 네트워크 접근 수명을 검증했다.
          - [x] P63-11-b2-b2-c. 모듈 의존 파일이 바뀔 때의 업데이트 및 재시작의 일관성을 검증했다.
    - [x] P63-11-b3. 탐색·하위 리소스·Fetch 요청 가로채기, respondWith·waitUntil, 오프라인 Cache 응답 및 등록 정리를 실제 페이지와 HTML5test로 검증했다.
      - [x] P63-11-b3-a. 같은 오리진 GET 탐색·제어 문서 Fetch에서 FetchEvent와 respondWith를 연결하고, 실제 오프라인 Cache 응답 및 워커 자신이 보낸 원격 네트워크 요청의 재가로채기 방지를 검증했다. HTML5test `offline.serviceWorkers`가 Yes다.
      - [x] P63-11-b3-b. 교차 오리진 응답 필터, 요청 본문, 프레임·스트리밍 경로와 네트워크 중단 및 재시작을 검증했다.
        - [x] P63-11-b3-b1. 버퍼에 담긴 요청 본문과 Fetch 옵션을 워커 렐름으로 전달하고, 보안 문맥의 스코프에 해당하는 iframe 탐색을 검증한다. 이진 POST의 복제, 불변 헤더, iframe 탐색 대상과 응답 문서를 Swing에서 대조한다.
        - [x] P63-11-b3-b2. 교차 오리진 요청과 응답 필터, 스트리밍 본문 및 네트워크 중단·재시작을 검증했다.
          - [x] P63-11-b3-b2-a. 서로 다른 두 HTTP 오리진에서 제어 문서 Fetch의 합성 응답과 CORS 통과·실패, no-cors 응답의 비공개 본문, same-origin 응답 필터를 검증했다.
          - [x] P63-11-b3-b2-b. 반복해서 읽을 수 있는 Blob 요청 본문을 워커의 독립적인 ReadableStream으로 제공하고 복제 및 가로채기 없는 실제 업로드를 검증했다.
          - [x] P63-11-b3-b2-c. 읽기 스트림 응답을 청크별로 전달하고 읽기 취소, 원격 응답 잘림 및 새 요청의 성공을 검증했다.
          - [x] P63-11-b3-b2-d. 불투명 HTTP 응답의 복제와 Cache 보관 및 제어 문서의 Fetch 전달에서 공개 상태·헤더·본문을 가리고 cors 요청에서는 거부하는지 확인했다.
          - [x] P63-11-b3-b2-e. 이미지 요청의 대상과 no-cors 모드, 원격 응답의 표시·캔버스 화소 보호 및 가상 교차 오리진 이미지 응답을 검증했다.
  - 메모: Push API와 Web SQL의 미지원 동작은 EXC-17·18에 기록한다. 기본 비활성 FileSystem API는 P63-13-k에서 구현한다.
- P63-12. WebAssembly 구현·검증은 최종 단계 P65로 이관한다(2026-12-16 사용자 결정). 이 번호는 이전 기록의 참조용이며 P63의 완료 판정은 P63-14를 따른다.
- [x] P63-13. P63-04 결정에 따른 구현. 각 하위 항목은 규격의 조회 판본, `docs/API_CONTRACT.md`와 기능 표의 갱신, JRE 6 시험을 갖춘다.
  - [x] P63-13-a. User-Agent 정책 변경. 입력: 기본 상태, `setUserAgent("Foo/1.0")`, 빈 문자열과 공백, `null`, CR·LF, 32·64비트 JVM, Windows·Linux·macOS의 `os.name`·`os.version`·`os.arch`, Java 6·7·8 이상. 기대: User-Agent 헤더, `navigator.userAgent`·`appVersion`·`platform`, Worker와 팝업이 모두 `swingwebpanel/<메이저>.<마이너> (<운영체제 정보>) <추가사항>` 형식을 쓴다. 버전은 기존과 같이 `pom.xml` 버전의 메이저·마이너다. `setUserAgent`의 인수는 `<추가사항>` 자리의 값이며 앞부분은 바꿀 수 없다. `getUserAgent()`는 `<추가사항>`만 반환하고 기본값은 빈 문자열이다. `<추가사항>`이 비어 있으면 앞부분만 보내고 뒤에 공백을 붙이지 않는다. 인수의 앞뒤 공백은 제거하고 `null`·CR·LF는 거부한다. 폐기 뒤 조회와 `clean()` 뒤 유지 규칙은 기존 계약을 따른다. 운영체제 정보는 Chromium 형식(`Windows NT 10.0; Win64; x64`, `X11; Linux x86_64`, `Macintosh; Intel Mac OS X 10_15_7` 등)으로 만든다. JRE 6·7은 Windows 10·11에서 각각 `Windows 8`·`6.2`, `Windows 8.1`·`6.3`을 보고하므로(2026-12-14 이 PC에서 확인), 네이티브 코드와 외부 프로그램 없이 실제 버전을 구하는 방법(예: 시스템 DLL의 버전 자원을 순수 Java로 읽음)을 정한다. 구현: `SwingWebPanel`, `core.BrowserSession`, 요청 계층, `js.host` 탐색기 객체, 데스크톱 앱 설정의 User-Agent 항목(추가 값으로 의미 변경). 완료 조건: 계약 5.1절 갱신, 단위·실제 HTTP 시험, `tools/html5test`에서 드래그 앤 드롭·편집 행 통과.
  - [x] P63-13-b. `data:` 스킴 지원. 기준: RFC 2397과 WHATWG Fetch의 `data:` URL 처리기, HTML의 탐색 규칙. 입력: base64·퍼센트 인코딩, MIME·charset 매개변수, 잘못된 형식, 큰 URL, 이미지·CSS·스크립트·글꼴·미디어·Fetch·XHR·Worker 하위 리소스, iframe, 페이지가 시작한 최상위 탐색, 호스트의 `setPage`, CSP의 `data:` 소스. 기대: 하위 리소스와 iframe 문서(불투명 오리진)를 지원한다. 페이지가 시작한 최상위 `data:` 탐색을 차단하는 현행 브라우저 정책을 계약에 반영했다. 구현: `net.SchemePolicy`, `ResourceFetcher`, 탐색과 다운로드 계층, EXC-05 갱신. 완료(2026-12-15): JRE 6u45 전용 시험 7건과 실제 `tools/html5test`의 `svg.image`·`canvas.webpLoad`·`canvas.avif` 통과.
  - [x] P63-13-c. `javascript:` 스킴 지원. 기준: HTML의 "javascript: URL로 탐색" 알고리즘과 CSP의 인라인 검사. 입력: 링크 클릭, `location.href` 대입, iframe `src`, 폼 `action`, `window.open`, 호스트 `setPage`, 결과가 문자열·비문자열·예외인 식, 다른 오리진 대상, JavaScript 비활성과 P36 실행 정책, `script-src`의 `'unsafe-inline'` 유무. 같은 오리진 대상 문서에서 실행하고 문자열 결과는 새 HTML 문서로 대체하며 이력 규칙을 따른다. 정책이 막으면 실행하지 않는다. 호스트 `setPage`는 기존 미지원 오류 페이지를 표시한다. 구현: `net.SchemePolicy`, 탐색 계층, `js.host.PageScripts`. 완료(2026-12-15): 세 하위 작업의 JRE 6u45 검증 및 기능 표·계약 갱신.
    - [x] P63-13-c1. 평가와 정책. 퍼센트 인코딩 원문을 현재 문서의 스크립트 환경에서 해석하고, 원시 문자열만 새 문서의 원문으로 돌려준다. 예외, JavaScript 비활성, CSP의 인라인 검사와 스크립트 실행 한도를 기존 `PageScripts` 경로로 처리한다. 완료(2026-12-15): 탐색 평가를 포함한 JRE 6u45 스크립트·CSP 회귀 47건 통과.
    - [x] P63-13-c2. 최상위 탐색과 이력. 링크·Location·폼에서 시작 문서와 대상의 오리진을 확인하고, 문자열 결과면 같은 주소의 새 문서로 이력의 현재 항목을 교체한다. 호스트 `setPage`, 다운로드 및 하위 리소스는 실행하지 않는다. 완료(2026-12-15): JRE 6u45 탐색·클릭·새로고침·URL·스크립트 정책의 인접 회귀 49건 통과.
    - [x] P63-13-c3. 하위 문맥과 새 창. iframe의 초기·기존 문서, 샌드박스, `window.open`의 기존 대상과 새 창에서 오리진·CSP·이력 규칙을 확인한다. 완료(2026-12-15): 교차 오리진·샌드박스를 포함한 Maven 전용 검증 5건 통과.
  - [x] P63-13-d. 장치·외부 서비스 API 제외를 기능 표 EXC-17에 기록했다(2026-12-14). HTML5test의 `location.*`, `sensors.*`, `hardware.*`, `input.getGamepads`, `payments.payments`, `offline.pushMessages`는 No로 남는다.
  - [x] P63-13-e. Web Speech API 음성 합성(`speechSynthesis`, `SpeechSynthesisUtterance`, 음성 목록과 `voiceschanged`, 이벤트·일시정지·취소). JRE 6u45에서 순수 Java 미국 영어 포먼트 합성, Swing 큐와 장치 부재를 검증했다. CSS Speech는 별도 문서 음성 렌더러가 필요한 상태로 재판정했다.
    - [x] P63-13-e1. Web Speech 판본과 미국 영어 발음 사전의 출처·크기 및 재배포 조건을 검증한다.
    - [x] P63-13-e2. 미국 영어 발음과 합성 포먼트로 음성 PCM을 만드는 순수 Java 구현을 검증한다.
    - [x] P63-13-e3. Swing의 Web Speech 합성 객체와 Java Sound 출력 경로, 큐·이벤트·장치 오류를 검증하고 CSS Speech의 예외를 다시 판정했다. 실제 HTML5test에서 `audio.speechsynthesis`가 Yes다.
  - [x] P63-13-f. Web Speech API의 로컬 명령어 음성 인식(`SpeechRecognition`, 권한, 결과·오류 이벤트)을 구현했다. 입력 장치는 Java Sound 캡처(P55-05와 같은 권한 경계)를 사용한다. 미국 영어 명령어 여덟 단어와 기록용 출처를 검증했다.
    - [x] P63-13-f1. 음향 학습 자료의 이용 조건, 원본 크기 및 발음 범위를 확인한다.
    - [x] P63-13-f2. 화자가 겹치지 않는 학습·검증 자료로 순수 Java 인식기를 검증했다. 로컬 모델은 영어 명령어 여덟 단어를 지원하며 실제 검증 수치는 자료 기록에서 확인할 수 있다.
    - [x] P63-13-f3. 입력 장치의 권한과 수명 주기, 인식 API의 결과·오류 이벤트를 브라우저에 연결했다. JRE 6u45의 Swing 페이지와 실제 HTML5test `audio.speechrecognition` Yes를 확인했다.
  - [x] P63-13-g. 국제화 API `Intl`(ECMA-402 제13판 이상: `Collator`, `NumberFormat`, `DateTimeFormat`, `PluralRules`, `RelativeTimeFormat`, `ListFormat`, `Segmenter`, `DisplayNames`, `Locale`, `supportedValuesOf`)와 `toLocaleString` 계열의 연결. JRE 6 `java.text`·`java.util` 지역 자료로 가능한 범위와 번들해야 할 CLDR 자료의 크기·이용 조건을 정한다. 엔진 모듈의 무의존 경계를 지킨다. EXC-16을 해제한다.
    - [x] P63-13-g1. ECMA-402 제13판과 UTS #35의 로케일 태그 문법을 엔진에서 검증한다. `js.builtins.intl`에서 잘못된 구분자·변형·확장과 비공개 사용 및 반복 키의 허용 범위를 대조한다.
    - [x] P63-13-g2. CLDR 별칭과 likelySubtags를 사용해 로케일을 정규화하고 `Intl.getCanonicalLocales` 및 `Intl.Locale`의 옵션과 변환을 연결했다.
      - [x] P63-13-g2-a. 고정 CLDR의 별칭·likelySubtags 및 확장 키·값을 Java 6 변환기로 생성하고 엔진 JAR의 자료와 이용 조건을 확인한다.
      - [x] P63-13-g2-b. 언어·지역·문자 체계·변형의 별칭과 확장 키 정규화, likelySubtags 최대화·최소화를 검증한다.
      - [x] P63-13-g2-c. `Intl.getCanonicalLocales`와 `Intl.Locale`을 노출하고 인수, 옵션, 로케일 변환·정보를 검증했다.
        - [x] P63-13-g2-c1. 로케일 목록 처리, `Intl.Locale` 생성자·부분 태그와 키워드 옵션, 내부 슬롯, 변환 및 하위 클래스를 검증한다.
        - [x] P63-13-g2-c2. CLDR 48과 IANA tzdb 2026c로 달력·정렬·시각·숫자 체계·시간대·문자 방향·주간 정보 조회를 구현하고 JRE 6에서 검증했다.
    - [x] P63-13-g3. 지역별 수치·날짜·비교·언어 자료를 명세 알고리즘에 연결하고 나머지 `Intl` 객체와 기존 프로토타입 지역화 연산을 검증한다.
      - [x] P63-13-g3-a. `Intl.ListFormat`의 CLDR 목록 자료, 생성·로케일 조회, `format`과 `formatToParts`를 연결하고 JRE 6에서 검증했다.
      - [x] P63-13-g3-b. `Intl.PluralRules`의 CLDR 복수형 선택과 숫자 옵션을 연결하고 JRE 6에서 검증했다.
        - [x] P63-13-g3-b1. 기수·서수·구간 자료를 생성하고 UTS #35 십진 피연산자로 모든 고정 CLDR 규칙을 읽어 평가했다.
        - [x] P63-13-g3-b2. 요청 로케일과 숫자 옵션을 적용해 PluralRules 생성·범주·구간 선택을 검증했다.
      - [x] P63-13-g3-c. `Intl.RelativeTimeFormat`의 상대 표현, 숫자 체계와 서식 부분을 CLDR로 검증했다.
      - [x] P63-13-g3-d. `Intl.Collator`의 로케일별 비교 및 `String.prototype.localeCompare` 연결을 검증했다.
      - [x] P63-13-g3-e. Unicode 18 UAX #29 기본 글자·단어·문장 경계와 `Intl.Segmenter`의 Segments 순회·위치 조회를 검증했다.
      - [x] P63-13-g3-f. `Intl.NumberFormat`과 Number·BigInt의 지역화 문자열을 연결했다. JRE 6에서 반올림·값 범위·옵션·로케일·서식 부분을 대조했다.
        - [x] P63-13-g3-f1. `CldrGen`·`LocalizedDecimal`·`NumberFormatBuiltins`에 십진·백분율·과학·공학 표기, 부호·그룹·자리 옵션과 Number·BigInt 메서드를 연결했다. JRE 6에서 문자열·부분 배열, 큰 정수, 부호 0, 여러 숫자 체계를 검증했다.
        - [x] P63-13-g3-f2. CLDR의 통화·단위·축약 서식과 선택 옵션을 연결했다. JRE 6에서 통화 기호와 회계 형식, 단위·복수형, 축약 자리 올림과 부분 배열을 검증했다.
        - [x] P63-13-g3-f3. CLDR 범위 패턴을 사용해 `formatRange`·`formatRangeToParts`와 레거시 생성 동작을 연결했다. JRE 6에서 동일 표본, 부호, 공유 부분 및 예외 순서를 검증했다.
      - [x] P63-13-g3-g. `Intl.DateTimeFormat`과 Date의 지역화 문자열을 연결한다. JRE 6에서 달력·시간대·날짜 구성 요소와 범위 서식을 대조한다.
        - [x] P63-13-g3-g1. CLDR의 날짜·시간 패턴, 달력 기호와 날짜 구성 요소를 고정하고 기본 시간대·시간 주기에 연결했다. JRE 6에서 UTC·고정 오프셋·이름 있는 시간대, 월·요일과 서식 부분을 검증했다.
        - [x] P63-13-g3-g2. 달력별 날짜 변환, 시간대 이름, 날짜 스타일과 패턴 조합을 대조한다. JRE 6에서 선호 달력·명시 옵션 및 전환일을 검증한다.
          - [x] P63-13-g3-g2-a. 구현 달력의 연·월·일과 시대, 달력 이름 및 지원 값의 일관성을 확인했다. JRE 6에서 그레고리·ISO 8601·불기·중화민국·일본력의 윤일·시대 전환 사례를 검증했다.
          - [x] P63-13-g3-g2-b. 시간대 이름·오프셋 규칙 및 CLDR의 시간 주기·스타일 패턴 조합을 확인한다. JRE 6에서 미국·유럽의 DST 경계와 해당 JRE 출시 이후 변경된 시간대 규칙을 대조하고 확인 범위를 기록한다.
        - [x] P63-13-g3-g3. Date 프로토타입, 바인딩 서식과 날짜 범위의 공유 부분을 실제 호출에 연결했다. JRE 6에서 오류와 지역 설정을 검증했다.
      - [x] P63-13-g3-h. `Intl.DisplayNames`와 `Intl.supportedValuesOf`를 로케일 자료에 연결했다. JRE 6에서 코드 정규화, 대체 동작, 정렬된 지원 값과 오류를 검증했다.
        - [x] P63-13-g3-h1. `CldrGen`과 `DisplayNamesBuiltins`에 언어·문자·지역·통화·달력·날짜 필드 표시 이름 및 조합 패턴을 연결했다. JRE 6에서 여섯 유형, 하위 클래스·대체 동작과 오류를 검증했다.
        - [x] P63-13-g3-h2. 실제 구현에서 사용하는 달력·정렬·통화·숫자 체계·시간대·단위를 `Intl.supportedValuesOf`의 정렬된 값으로 노출하고 JRE 6에서 목록과 해당 서비스의 사용 가능성을 대조했다.
      - [x] P63-13-g3-i. 기존 내장 객체에서 호출되는 지역화 연산과 전체 ECMA-402 시험 범위를 대조한다. 선택 옵션을 기본과 비교하고 누락된 시험을 기록한다.
        - [x] P63-13-g3-i1. Array·TypedArray에 로케일 인수 전달을 연결하고 Unicode 18의 언어별 String 대소문자 변환을 JRE 6에서 검증했다.
        - [x] P63-13-g3-i2. 고정 Test262의 일반·staging ECMA-402 파일을 Java 6 도구로 실행했다. JRE 6의 strict·일반·예외 결과와 제외 사례 및 실패 목록을 기록했다.
        - [x] P63-13-g3-i3. Test262 실패를 P00 적용 판본의 요구사항과 맞춰 재현한다. 지원 로케일 옵션, 수·단위 서식, 날짜·정렬의 실패를 수정하고 판본 밖 및 구현 정의 사례의 근거와 재실행 결과를 기록한다.
      - [x] P63-13-g3-j. `Intl.DurationFormat`의 기간 단위·디지털 서식 및 부분 배열을 지역 자료와 연결했다. JRE 6에서 부호, 단위별 옵션, 소수 초와 입력 오류를 대조했다.
        - [x] P63-13-g3-j1. `DurationFormatBuiltins`에서 정수 기간 레코드, 표시 값과 단위별 옵션을 검증하고 숫자·목록 서식으로 지역별 기간과 부분 배열을 만들었다.
        - [x] P63-13-g3-j2. 숫자 시·분·초와 소수 단위를 LDML 구분자로 이어 붙였다. JRE 6에서 디지털 기본값, 음수 부호, 소수 자릿수 및 자리 표시 오류를 검증했다.
  - [x] P63-13-h. 캔버스 히트 영역(W3C HTML Canvas 2D Context REC 2015의 `addHitRegion`, `removeHitRegion`, `clearHitRegions`, `MouseEvent.region`)과 포인터 입력 연결. EXC-08을 해제했다. JRE 6 Swing 클릭 및 HTML5test `canvas.hittest`를 검증했다.
  - [x] P63-13-i. OffscreenCanvas 2D 컨텍스트의 `instanceof CanvasRenderingContext2D` 호환. 현행 규격의 두 인터페이스는 상속 관계가 없으므로 방식(프로토타입 체인 또는 그 밖의 방법)과 규격 차이를 기능 표에 기록하고, 두 컨텍스트의 메서드·브랜드 검사 회귀를 확인한다.
  - [x] P63-13-j. Web SQL Database는 명시적 미지원으로 기록한다(2026-12-15 사용자 결정, EXC-18). `openDatabase`·`openDatabaseSync`와 Web SQL 인터페이스를 정의하지 않는다. JRE 6u45 데스크톱 페이지에서 두 함수가 없고 `storage.sqlDatabase`가 No임을 확인했다.
  - [x] P63-13-k. 별도 Java 활성화 메서드를 제공하는 FileSystem API를 구현했다. [W3C File API: Directories and System 2012-04-17 작업 초안](https://www.w3.org/TR/2012/WD-file-system-api-20120417/)과 HTML5test 엔진 9를 기준으로 오리진별 가상 저장소, 기본 비노출 및 호스트 활성화 시 실제 파일 읽기·쓰기를 검증했다.
    - [x] P63-13-k1. `SwingWebPanel.setFileSystemApiEnabled(boolean)`·`isFileSystemApiEnabled()`으로 설정한 컴포넌트 정책을 페이지·프레임·Worker에 전달한다. 기본값 false, 새 환경에서 노출 갱신, 기존 함수와 객체의 권한 재검사, 두 컴포넌트 격리, 이동·새로고침·clean·dispose를 JRE 6에서 검증했다.
      - [x] P63-13-k1-a. Java 공개 설정과 컴포넌트별 스크립트 권한 기준을 구현하고 기본값·격리·정리·폐기를 JRE 6에서 확인했다.
      - [x] P63-13-k1-b. 실제 API를 연결하고 탐색·새로고침·하위 프레임·Worker의 노출 및 기존 동기·비동기 핸들의 작업 제한을 검증했다.
    - [x] P63-13-k2. `storage`에 오리진별·임시 및 영속 저장 유형별 가상 파일 트리와 한도를 구현했다. 독립 오리진, 불투명 오리진, 경로, 중간 실패·용량 초과 및 명시적 정리 뒤 기존 참조를 검증했다.
      - [x] P63-13-k2-a. `FileSystemStore`의 컴포넌트 내 오리진·저장 유형 분리, 파일 트리, 쓰기 한도, 복사·이동·삭제 및 권한 해제를 JRE 6에서 검증했다.
      - [x] P63-13-k2-b. 컴포넌트 수명 중 PERSISTENT 볼륨을 유지하고 공개 clean·dispose에서 정리하는 정책을 JRE 6에서 검증했다.
    - [x] P63-13-k3. `js.host`에 `requestFileSystem`·`webkitRequestFileSystem`, `navigator.getFileSystem` 호환 진입점과 URL 해석, `FileSystemEntry` 계열, 디렉터리 순회, 파일 읽기·쓰기와 Worker용 동기 API를 연결했다. 콜백·Promise·오류 및 파일 동작을 JRE 6 Swing 페이지와 Worker에서 검증했다.
      - [x] P63-13-k3-a. 페이지와 Worker의 비동기 볼륨 요청, Promise 기반 navigator 호환 진입점, URL, DirectoryEntry·FileEntry·DirectoryReader 및 읽기를 연결하고 JRE 6에서 검증했다.
      - [x] P63-13-k3-b. 비동기 FileWriter의 상태, 이벤트, 쓰기·탐색·절단 및 중단을 연결하고 JRE 6에서 검증했다.
      - [x] P63-13-k3-c. Worker의 동기 요청, EntrySync 계열, FileWriterSync와 FileReaderSync를 연결하고 권한 해제 후 오류를 JRE 6에서 검증했다.
    - [x] P63-13-k4. 실제 JRE 6 HTML5test의 컴포넌트 기본·데스크톱 기본에서 `files.fileSystem`·`files.getFileSystem`은 No, `--file-system` 활성 구성에서 두 행이 Yes이고 실제 파일 생성·읽기·삭제를 확인했다.
- [x] P63-14. P63 최종 재검사. JRE 6에서 `tools/html5test`로 컴포넌트 기본 구성, 비디오 모듈 활성 구성, FileSystem API 호스트 활성 구성, 데스크톱 앱 기본 설정을 다시 실행한다. Web SQL의 No와 FileSystem API 기본 구성의 No를 사용자 정책으로 기록하고 활성 구성의 FileSystem 두 행과 실제 읽기·쓰기를 확인한다. `native.webassembly`의 No는 P65 이관으로 기록한다. 나머지 No는 사용자 명시 미지원이나 기록된 Java 한계·사용자 결정 예외인지 대조한다. 기능 표, 계약, README와 Maven 전체 회귀를 갱신·확인했다. P63 전체 완료는 P63-05-a2-b3의 남은 규범 확인 이후에 판정한다.
  - [x] P63-14-a. 네 구성을 JRE 6u45 실제 HTML5test로 실행해 항목별 No와 구성 차이를 대조했다. FileSystem 활성 구성에서만 두 행의 Yes 및 실제 파일 쓰기·읽기·삭제를 확인했다.
  - [x] P63-14-a2. 2026-12-16 중간 리비전에서 비디오·PDF 프로필 Maven 전체 회귀를 실행했다. JRE 6u45 시험 6,532건을 통과하고 56건의 건너뜀을 기록했다.
  - [x] P63-14-b. 범위 내 잔여 구현을 반영한 재실행과 전체 Maven 회귀 결과를 기록했다.
    - [x] P63-14-b1. JRE 6u45에서 네 구성의 실제 HTML5test 행, 이전 결과와의 차이 및 활성 FileSystem의 생성·쓰기·읽기·삭제를 기록했다.
    - [x] P63-14-b2. JRE 6u45 전체 Maven 회귀 6,644건 통과, 실패 0건, 건너뜀 65건. Windows ZIP과 Linux tar.gz의 고지와 런처로 JRE 6 실행을 확인했다. Linux용 스크립트 실행은 Windows Git Bash에서 확인했다.

### P64. 선택형 이미지·오디오 모듈 분리

선행 작업: P18, P23, P34, P54, P56, P58~P59, P63. 2026-12-16 사용자 결정에 따라 P63-05-a2-b3의 JPEG XL 잔여 검증을 생략하고 이 단계에 착수한다. 산출물: Java 6 기본 형식을 지원하는 `browser`, 각각 독립적으로 추가할 수 있는 이미지·오디오 Maven 모듈 및 JAR, 선택 조합을 지원하는 데스크톱 배포판. 공통 작업 규칙에 따라 AAC·H.265(HEVC) 등 상용 라이선스가 필요한 오디오·비디오 기술은 분리 이후에도 구현 대상에서 제외한다. 범용 컨테이너 파서의 형식 표지 식별과 미지원 처리는 유지한다. `commercialCodecs`는 선택 모듈 및 제품 배포에서 제외한다.

- [x] P64-01. 형식·변형의 경계와 공용 코드의 소유권을 확정했다. P18-02의 JRE 6u45 실측과 현재 등록부를 대조하고 기능 표와 구조 문서에 시험 입력과 의존 방향을 기록했다. 비디오 영상과 공용 컨테이너·샘플 경로는 이미지·오디오 선택 모듈에 의존하지 않으며, 선택 음성은 해당 디코더가 있으면 복호한다. 모듈 조합의 실행 검증은 P64-04에 기록한다.
- [x] P64-02. 이미지 모듈을 분리한다. 입력: 기본 이미지와 선택 이미지(예: WebP, AVIF, JPEG XL, SVG 이미지), 잘린 파일과 URL 접근 실패, `<img>`·`<picture>`, CSS, Canvas `drawImage`·`createImageBitmap`, 직접 이미지 탐색. 기대: Java 6 기본 형식은 항상 동작하고 선택 형식은 이미지 JAR가 있으면 디코딩된다. JAR를 빼면 선택 형식은 기존 미지원 표시·오류 경로를 사용하며 해당 형식을 지원한다고 광고하지 않는다. URL 접근 실패의 URL·alt 표시와 인라인 SVG의 DOM 동작을 보존한다. 구현: 이미지 선택 모듈, `ImageDecoders`, `PageResources`, 이미지 선택·표시 경로. 완료 조건: JRE 6에서 이미지 JAR 유무에 따른 표시·오류·형식 광고와 화소 회귀를 확인한다.
  - [x] P64-02-a. 공용 AV1 복호와 화면 변환, 인라인 SVG, PNG 기본 이미지의 소유권을 유지하며 선택 이미지 디코더와 출력기를 이미지 JAR로 옮긴다. 대표 입력은 AVIF·WebM AV1 동영상·APNG·SVG·WebP다.
  - [x] P64-02-b. JRE 6에서 선택형 JAR 유무에 따른 직접 탐색·HTML과 CSS 표시·캔버스 입력과 출력·MIME 광고·실패 위치를 대조한다.
- [x] P64-03. 오디오 모듈을 분리한다. 입력: 기본 PCM 형식과 선택 오디오(예: MP3, FLAC, Vorbis, Opus), `<audio>`·`<source>`, 직접 오디오 탐색, `AudioPlayer`, Web Audio `decodeAudioData`, 파일·점진 전송 및 탐색. 기대: Java 6 기본 형식은 항상 재생되고 선택 형식은 오디오 JAR가 있으면 재생된다. JAR를 빼면 미지원 표시와 오류를 사용하고 `canPlayType`은 미지원 형식에 빈 문자열을 반환한다. URL 접근 실패의 URL·alt 표시를 보존하고 디코딩 외 Web Audio 동작을 유지한다. 구현: 오디오 선택 모듈, `AudioDecoders`, 오디오 플레이어·미디어 요소·Web Audio 디코딩 및 비디오 오디오 트랙 연결. 완료 조건: JRE 6에서 오디오 JAR 유무에 따른 PCM·탐색·오류·자원 정리, 비디오 모듈의 영상과 트랙 음성, 상용 코덱의 미지원 응답을 확인한다.
  - [x] P64-03-a. 공용 컨테이너·재생·Web Audio 경계를 연결하고 자체 코덱과 JRE 기본 범위를 넘는 변형을 분리한다. WAV의 기본 정수·부동 소수점·G.711과 WAV ADPCM·확장 WAV, AIFF·AU와 추가 음성 파일을 대조한다.
  - [x] P64-03-b. JRE 6에서 모듈 유무에 따른 HTML 선택, 플레이어·Web Audio, 비디오 음성 트랙, 점진 입력과 탐색을 대조한다.
- [x] P64-04. Maven·데스크톱 배포와 선택형 미디어 회귀를 검증한다. 입력: 이미지·오디오·비디오 선택 JAR의 유무를 조합한 브라우저 실행과 Windows zip·Linux tar.gz 배포. 기대: 선택 JAR가 하나도 없는 기본 구성에서도 HTML·DOM·JavaScript와 기본 미디어가 동작한다. 각 JAR만 넣은 구성과 전체 구성에서 제공 형식만 활성화하고, 누락된 모듈의 콘텐츠는 제 위치에 미지원으로 표시한다. 구현: 부모·하위 `pom.xml`, 배포 조립과 실행 스크립트, 기능 표·구조·API 계약·README. 완료 조건: 실제 JRE 6에서 구성별 시작·화면 표시·형식 감지, AV1·VP9·VP8 재생과 AAC·H.265의 미지원 응답, Maven 전체 회귀와 배포 내용을 확인한다. 구성을 실제 실행할 수 없는 환경은 검증 기록에 명시한다.

  - JRE 6u45 전체 회귀 6,646건 통과, 실패 0건, 건너뜀 65건. 제품 JAR 8개 조합과 배포 압축 2종을 검증했다. 실제 Linux 실행은 LNX-01로 별도 추적한다.

- [x] P64-05. PDF 다국어 대체 글꼴 파일 입력. 2026-12-16 사용자 요청이며 **P65보다 먼저** 수행한다. 입력: 여러 언어의 PDF 글꼴이 내장되지 않고 지정 글꼴과 해당 문자를 지원하는 시스템 대체 글꼴도 없는 환경, 필요한 글리프가 있는 글꼴 파일과 없는 파일, 잘못되거나 읽을 수 없는 파일. 기대: 사용자가 제공한 글꼴로 해당 PDF의 누락 문자가 표시되며 기존 내장 글꼴과 이용 가능한 시스템 글꼴의 동작은 보존한다. 특정 언어에 한정하지 않으며 문자와 유니코드의 대응이 없는 PDF 등 해결할 수 없는 경우는 명시한다. 구현 위치: 선택 PDF 모듈의 공개 API, 글꼴 대체 경로와 필요 시 브라우저 PDF 연결. 완료 조건: 독립 PDF 뷰어와 브라우저 PDF 표시 경로, 글꼴 우선순위·격리·오류·해제 및 Java 6 호환성을 검증하고 API 계약·기능 표·사용자 문서를 갱신한다.
  - [x] P64-05-a. API의 글꼴 형식·복수 글꼴의 등록과 선택 순서·설정 범위·적용 시점·해제와 오류 동작을 설계한다. 입력: 서로 다른 언어를 지원하는 정상 글꼴과 손상·미지원 파일, PDF 모듈 부재. 기대: 문자별로 사용 가능한 글꼴을 선택하고 파일 처리 실패 시 기존 설정을 보존하며 선택 모듈 없이 나머지 기능이 동작한다. 구현 및 완료 조건: `docs/API_CONTRACT.md`, `docs/ARCHITECTURE.md`와 기능 표에 계약과 검증 사례를 기록한다.
  - [x] P64-05-b. 계약에 따라 파일을 읽는 메소드와 누락 다국어 글리프 대체를 구현한다. 입력: 내장 글꼴, 설치 글꼴, 사용자 글꼴 유무와 여러 문자에 대한 유니코드 매핑이 있는 PDF. 기대: 내장 및 시스템 글꼴이 해당 글리프를 제공하지 않을 때 파일의 적절한 글리프로 표시하며 PDF의 글자 폭과 위치를 유지한다. 구현: `pdf` 모듈의 뷰어·렌더러·글꼴 대체 경로와 필요한 브라우저 연결. 완료 조건: 인스턴스 간 영향과 캐시·출력 수명을 계약대로 처리한다.
  - [x] P64-05-c. 자동 및 실제 Java 6 렌더링을 검증한다. 입력: 한글과 다른 언어의 글꼴이 비내장된 PDF의 `ToUnicode` 및 적절한 문자 모음 매핑, 여러 정상 글꼴·글리프 누락·손상 글꼴, 기존 내장 글꼴과 선택 모듈 유무. 기대: 등록 전후 글리프 화소와 PDF 폭, 서로 다른 글꼴 선택과 미지원 문자를 대조하고 실패·기존 동작·독립 뷰어와 브라우저 표시를 검증한다. 구현: PDF와 브라우저 회귀 사례 및 문서. 완료 조건: 물리 하드웨어 없이 실행 가능한 검증을 기록하고 미확인 사례는 미완료로 유지한다. [Windows JRE 6u45 검증과 한글 환경 조건](docs/progress/pdf.md#p64-05-다국어-대체-글꼴-파일-2026-12-16)

### LNX-01. Linux 실기 검증

- [x] LNX-01. Linux 시스템에서 배포 조립·런처, 선택 미디어 모듈 8개 조합, 실제 Linux의 User-Agent와 데스크톱 동작을 한 번에 확인한다. 지원 입력 장치가 있는 세션에서는 P55-05-b2의 마이크 검증도 이어서 수행한다. P56·P64의 Windows 호스트 검증과 구분해 환경, 명령, 결과와 미확인 항목을 기록한다. [Linux 실행 순서와 완료 기준](docs/progress/linux-verification.md) 완료(2026-12-23, 사용자 결정): WSL Ubuntu 26.04의 Azul Zulu OpenJDK 6u119와 이전 Debian 환경에서 배포 조립·런처, 미디어 8개 조합, User-Agent, 데스크톱 화면을 검증했고 OpenJDK 6 그리기 결함을 피했다. 남은 화소 차이 5건, GTK 룩앤필, PDF 쪽 번호 숫자 잘림, `Robot` 충돌, 간헐 실패 2건은 OpenJDK 6 환경의 한계로 기록하고 완료 처리했다. 실제 마이크·스피커·프린터는 사용자 지시에 따라 확인하지 않았다.

### P65. 선택형 WebAssembly 모듈 (최종 작업, 기존 P63-12)

선행 작업: P26·P29의 엔진 경계, P64(다국어 PDF 대체 글꼴 P64-05 포함), 그 밖의 모든 계획상 선행 구현 및 필수 검증. 명시적으로 제외된 범위는 각 항목의 정책을 따른다. 산출물: 순수 Java 6 WebAssembly 해석기와 JS·웹 연동을 제공하는 별도 Maven 모듈 및 선택 JAR. P65를 전체 계획의 마지막 작업으로 수행한다.

하위 작업과 진행 표시는 [P65 세부 작업표](docs/progress/webassembly-plan.md)에서 관리한다. 각 행의 선행 번호, 고정 판본의 규격 절, 구현 위치, 시험 입력과 기대 결과를 기준으로 한 작업 단위씩 진행한다. 하위 작업표의 적용 항목을 모두 검증한 뒤 아래 상위 번호를 완료 처리한다.

- [x] P65-01. WebAssembly 2.0 Core와 JavaScript·Web API의 적용 판본을 고정하고 선택 모듈 경계를 확정한다. 입력: 각 기준 문서와 공식 시험 자료, 선택 JAR가 없는 엔진·브라우저 클래스패스. 기대: 모듈 없이 엔진·브라우저·데스크톱 앱이 로드되고 일반 JavaScript와 DOM 동작을 유지하며 `WebAssembly` 전역은 노출하지 않는다. 구현: 선택 모듈의 Maven 설정 및 엔진·브라우저의 연결 지점. 완료 조건: 판본과 시험 자료의 출처를 기록하고 JRE 6에서 모듈 없는 시작·스크립트 회귀를 확인한다.
  - [x] P65-01-a. 기본 구조를 만든다. 입력은 정상·잘린·잘못된 8바이트 헤더와 모듈 유무에 따른 실행 클래스패스다. `wasm/pom.xml`과 `wasm/src/`에서 Java 6 독립 JAR을 빌드하고, 헤더 판별과 독립 엔진·브라우저 페이지·Worker 실행을 실제 제품 JAR로 확인한다. [모듈 설계와 기준 판본](docs/progress/webassembly.md)
  - [x] P65-01-b. 공식 Core 및 웹 시험의 리비전과 실행기를 확정하고, 실제 바인딩의 선택 로딩 접점을 엔진·브라우저에 연결한다. 선택 JAR 없이 독립 엔진과 브라우저·데스크톱이 시작하며 일반 스크립트와 DOM이 동작하고 전역 `WebAssembly`는 없음을 검증한다. [P65-01-b01~b05](docs/progress/webassembly-plan.md#p65-01-b-공식-시험-기준과-선택-로딩-접점)
- [x] P65-02. WebAssembly 2.0 Core 해석기를 구현한다. 입력: 유효·잘린·잘못된 바이너리, 외부 가져오기, 수치·제어 흐름·메모리·테이블·전역·트랩 사례. 기대: 디코딩·검증·실행 결과와 실패가 기준 판본에 맞는다. 구현: 선택 WebAssembly 모듈의 순수 Java 해석기. 완료 조건: 공식 Core 시험을 JRE 6에서 실행하고 사례별 결과와 미충족 항목을 기록한다.
- [x] P65-03. JavaScript·웹 API를 연결한다. 입력: `validate`, `compile`, `instantiate`, `Module`, `Instance`, `Memory`, `Table`, `Global`, `compileStreaming`·`instantiateStreaming`, 정상·오류 응답의 실제 페이지와 Worker. 기대: 모듈이 있으면 JS 값 변환, 가져오기·내보내기, Promise, Fetch·MIME과 오류가 기준 판본의 동작을 따른다. 구현: 선택 모듈의 JS 바인딩 및 브라우저의 페이지·Worker·Fetch 연결. 완료 조건: 판본을 기록한 공식 JS·웹 API 시험과 JRE 6 실제 페이지·Worker 시험을 통과한다.
- [x] P65-04. 모듈 유무와 최종 통합 회귀를 검증한다. 입력: WebAssembly JAR만 바꾼 컴포넌트·데스크톱 배포와 P64의 미디어 조합. 기대: JAR가 있는 구성에서 실제 페이지의 WebAssembly가 실행되고 HTML5test `native.webassembly`가 Yes다. JAR가 빠진 구성은 `native.webassembly`가 No이며 기존 브라우저·미디어 동작을 유지한다. 완료 조건: JRE 6에서 각 구성의 실제 페이지 시험과 전체 Maven 회귀를 확인하고 기능 표·API 계약·구조·README와 배포 안내를 갱신한다.

| 상위 단계 | 세부 작업 묶음 |
| --- | --- |
| P65-02 | [Core 해석기](docs/progress/webassembly-plan.md#p65-02-core-해석기) · 판독기, 섹션, 명령 디코딩, 검증, 실행 프레임, 스칼라, 메모리·테이블, SIMD, 인스턴스화, 공식 Core 시험 |
| P65-03 | [JavaScript와 Web API](docs/progress/webassembly-plan.md#p65-03-javascript와-web-api) · realm·값 변환, Module·Instance, 자원 및 호출 바인딩, 스트리밍·직렬화, 웹 표준 시험 |
| P65-04 | [선택 배포와 최종 회귀](docs/progress/webassembly-plan.md#p65-04-선택-배포와-최종-회귀) · Maven·데스크톱, 선택 JAR 16개 조합, HTML5test와 전체 회귀 |

### P66. JavaScript 엔진 실행 성능 향상

선행 작업: P13, P26, P28-07, P29, P65. 2026-12-20 사용자 요청으로 추가했다. 기능을 제거하지 않고 자체 JavaScript 엔진의 실행 속도를 높이고 메모리 사용을 줄인다. P65를 마친 뒤에 추가한 단계이며 P65의 "마지막 작업" 표기는 그때의 계획을 가리킨다. 산출물: 재현 가능한 벤치마크 도구와 기준선, 엔진의 빠른 경로·변수 슬롯·객체 shape와 인라인 캐시·실행 트리 특수화, 전후 측정 기록.

조사 결과와 방안별 근거는 [성능 조사 기록](docs/progress/js-perf.md)에 있다. 2026-12-20 JDK 6u45 측정의 요점은 다음과 같다.

- 실제 게임 페이지(NetStorm 번들)에서 대기를 뺀 CPU 표본의 약 76%가 인터프리터였다. 레이아웃·렌더링·CSS는 0.3%, 파서는 0.9%였다.
- 변수 이름 해석이 약 22%였다. 식별자를 실행할 때마다 환경 사슬의 해시 맵에서 찾기 때문이다.
- 형식화 배열 접근이 약 12.5%였다. 인덱스를 십진 문자열로 바꾸고 `length`를 프로토타입 사슬의 접근자로 읽기 때문이다.
- 빈 함수 호출 약 70 ns, 인수 하나당 약 38 ns, 클로저 생성 약 153 ns, 프로퍼티 2개 객체 리터럴 약 190 ns였다. 호출과 객체마다 해시 맵과 보조 객체를 만들기 때문이다.

모든 하위 항목에 다음 규칙을 적용한다.

- **기능 유지**: 기능 표 7절의 지원 상태를 낮추지 않는다. 스크립트가 관찰할 수 있는 동작을 바꾸지 않는다. 값, 평가 순서, getter·setter 호출 횟수, 프로퍼티 순서와 속성, 오류의 종류·메시지·위치, 콘솔 호출 위치가 여기에 해당한다.
- **실행 제한 유지**: `ExecutionLimits`의 단계 수·시간·호출 깊이·문자열 길이 한도와 취소가 지금과 같은 조건에서 동작한다(P13-12).
- **공유와 스레드**: AST는 여러 realm과 스레드가 공유할 수 있다(`ParsedScript`, `JsCompiledScript`). 정적 해석 결과는 파싱 때 정하고 그 뒤로 바꾸지 않는다. 실행 중 바뀌는 캐시는 realm이 소유한다. 정적 가변 상태를 만들지 않는다.
- **공개 API**: 브라우저, wasm, `js.embed`, `js.script`가 쓰는 엔진 공개 클래스의 계약을 유지한다. 바꿔야 하면 같은 commit에서 사용처와 `docs/progress/js-core.md`의 Core API 변경 이력을 함께 고친다.
- **차등 검증**: 최적화마다 realm 단위로 끌 수 있는 스위치를 둔다. 엔진 시험을 켠 설정과 끈 설정으로 모두 실행해 결과가 같아야 한다.
- **측정**: 하위 항목마다 전후의 벤치마크와 실제 페이지 수치를 조사 기록에 적는다. 효과가 측정 오차 안이면 채택하지 않고 그 사실을 적는다. 판정 기준은 JRE 6u45이고 JRE 7u80과 8u202에서 느려지지 않는지 함께 확인한다.
- **회귀**: 하위 항목마다 JDK 6u45에서 엔진과 브라우저 전체 회귀, wasm의 Core·WPT 시험, `tools/intlcheck`, `tools/netstormparse`, `tools/sourcecheck` 결과가 항목 전과 같아야 한다.
- JVM 바이트코드 생성, 다른 엔진 사용, 실행 제한 확인의 제거는 이 단계에서 하지 않는다(조사 기록 5절).

목표는 벤치마크 `suite`의 기하 평균이 P66-03 뒤 기준선의 1/2 이하, P66-05 뒤 1/3 이하이고, 실제 페이지의 가장 긴 콜백과 프레임당 스크립트 시간이 각각 기준선의 70% 이하, 50% 이하이다. P66-01에서 기준선과 함께 확정했다(조사 기록 6절).

- [x] P66-01. 측정 기준선과 차등 검증 장치를 만든다. 완료 조건: 아래 하위 항목이 끝나고 목표 수치를 조사 기록 6절에 확정한다. 완료(2026-12-20): 도구, 기준선, 스위치와 확정한 목표는 [조사 기록 6절과 8절](docs/progress/js-perf.md#8-p66-01-기준선-2026-12-20)에 있다. 상태 도달 시간은 게임의 대기가 섞여 참고 값으로만 두고, 실제 페이지는 가장 긴 콜백과 프레임당 스크립트 시간으로 판정한다.
  - [x] P66-01-a. 벤치마크 도구 `tools/jsbench`. 입력: 조사 기록 7절의 종합 벤치마크와 3.4절의 단위 비용 사례, 임의의 큰 스크립트 파일. 기대: 엔진 JAR만으로 사례별 최솟값·중앙값과 결과 확인 값을 출력하고, 큰 스크립트의 파싱 시간과 파싱 전후 힙을 잰다. 예열과 반복 횟수를 인수로 받는다. 다른 엔진을 호출하지 않는다. 구현: `tools/jsbench/`(Java 6, `AGENTS.md`·`README.md`, sh·bat). 완료 조건: JDK 6u45·7u80·8u202의 기준선을 조사 기록에 적고 `docs/ARCHITECTURE.md` 도구 표를 갱신하며 sourcecheck 위반이 없다.
  - [x] P66-01-b. 실제 페이지 기준선. 입력: `tools/netstormrun`의 `index`와 `debug` 진입점, JRE 6u45와 7u80, 샘플 리비전 고정. 기대: 상태별 도달 시간, 가장 긴 콜백, 메뉴 안정 구간의 프레임당 스크립트 시간, GC 직후 힙을 조합마다 3회 이상 재서 편차와 함께 기록한다. 필요한 통계 출력은 도구에 추가한다. 완료 조건: 기준선과 샘플 리비전을 조사 기록에 적는다.
  - [x] P66-01-c. 차등 검증 스위치. 입력: 최적화를 켠 realm과 끈 realm, 독립 엔진과 브라우저 페이지. 기대: 호스트가 realm마다 최적화 묶음을 켜고 끌 수 있고, 엔진 시험 전체를 두 설정으로 실행하는 Maven 속성이나 실행기 인수가 있다. 정적 전역 상태를 쓰지 않는다. 구현: `js.JsRealm`(또는 전용 옵션 객체), 엔진 시험 실행 설정. 완료 조건: 스위치가 아직 아무 동작도 바꾸지 않는 상태에서 두 설정의 엔진 시험 결과가 같고 `StaticStateAuditTest`가 통과한다.
- [x] P66-02. 구조를 바꾸지 않는 빠른 경로를 추가한다. 완료 조건: 하위 항목과 P66-02-g의 판정이 끝난다.
  - [x] P66-02-a. 정수 인덱스 접근. 입력: 모든 형식화 배열 종류의 원소 읽기·쓰기, 범위 밖·음수·소수·-0·NaN 인덱스, 분리된 버퍼와 줄어든 가변 버퍼, 매핑·비매핑 `arguments`, 문자열과 String 객체, 인덱스 프로퍼티와 접근자를 가진 일반 객체, 프록시, 프로토타입에 인덱스 프로퍼티가 있는 배열의 빈 칸. 기대: 정수 인덱스 접근이 십진 문자열을 만들지 않고 결과가 같다. 프록시 트랩은 지금과 같은 문자열 키를 받는다. 구현: `js.JsObject`(인덱스 진입점, 기본 구현은 문자열 키로 위임), `builtins.typed.TypedArrayObject`, `interp.ArgumentsObject`, `js.JsStringObject`, `interp.Expressions.getElement/putElement`, `interp.Reference`. 완료 조건: 위 사례의 엔진 시험과 형식화 배열 회귀가 통과한다. 완료(2026-12-20): 형식화 배열만 재정의했고 `arguments`·String 객체는 기본 구현(문자열 키)을 쓴다(저장 방식은 P66-04에서 바뀐다). 형식화 배열 읽기 -19%, 쓰기 -14%, 실제 페이지의 가장 긴 콜백 -21%. [조사 기록 9절](docs/progress/js-perf.md#9-p66-02-a-정수-인덱스-접근-2026-12-20)
  - [x] P66-02-b. Number 연산. 입력: 산술·비교·비트·시프트 연산의 Number 쌍(NaN, ±0, ±Infinity, 2^31과 2^53 경계), Number와 문자열·객체·BigInt의 혼합. 기대: 두 피연산자가 Number이면 형 변환 호출 없이 계산하고 그 밖은 지금 경로를 쓴다. 구현: `Expressions.applyBinary/evalUnary/evalUpdate`. 완료 조건: 연산자와 BigInt 회귀가 통과한다. 완료(2026-12-20): 지역 변수 정수 반복 -20%, 종합 기하 평균 110.3 ms, 실제 페이지의 가장 긴 콜백 2,772 ms. `b05_array`의 중앙값 변동은 P66-02-g에서 다시 잰다. [조사 기록 10절](docs/progress/js-perf.md#10-p66-02-b-number-연산-2026-12-20)
  - [x] P66-02-c. 대입·갱신·호출의 임시 객체. 입력: 식별자와 멤버의 대입, 복합 대입, 논리 대입, `++`/`--`, 식별자·멤버·`super`·private 호출, 선택적 호출, 꼬리 호출, 제너레이터 안의 같은 식. 기대: yield가 없는 노드에서는 `Reference`와 this 배열을 만들지 않는다. getter·setter 호출 횟수, 키 변환 순서, 해석할 수 없는 참조의 오류가 같다. 제너레이터 재개 경로는 지금 구현을 쓴다. 구현: `Expressions.evalAssign/evalUpdate/callNode/evalCallee`. 완료 조건: `ReferenceTest`, `TailCallTest`, 제너레이터 회귀가 통과한다. 완료(2026-12-20): 중단될 수 없는 식별자·일반 멤버의 대입·복합 대입·논리 대입·갱신·`typeof`와 식별자·멤버·private 호출이 `Reference`와 this 배열 없이 실행된다. `super`, 선택적 연결의 대입 대상, 제너레이터의 yield 노드는 이전 경로다. `suite` 기하 평균 101.6 ms. [조사 기록 11절](docs/progress/js-perf.md#11-p66-02-c-대입갱신호출의-임시-객체-2026-12-20)
  - [x] P66-02-d. 완료 값. 입력: 함수 본문, 스크립트와 모듈의 최상위, 직접·간접 eval, 반복문·`switch`·`try`의 완료 값. 기대: 함수 본문의 식 문장은 `Completion`을 만들지 않고, 스크립트·모듈·eval의 완료 값은 같다. 구현: `interp.Statements`, `ast.FunctionInfo`. 완료 조건: 완료 값과 동적 코드 회귀가 통과한다. 완료(2026-12-20): 함수 본문의 식 문장과 `if` 문이 완료 객체를 만들지 않는다(`Ctx.discardValues`). 식 문장 위주의 단위 비용이 2~4% 줄었다. [조사 기록 12절](docs/progress/js-perf.md#12-p66-02-def-완료-값-프로퍼티-쓰기-호출-진입-2026-12-20)
  - [x] P66-02-e. 일반 객체의 `[[Set]]`. 입력: 쓰기 가능·불가 데이터 프로퍼티, 접근자, 프로토타입의 setter와 쓰기 불가 프로퍼티, 확장 불가·frozen 객체, receiver가 다른 `Reflect.set`, 배열 `length`, 형식화 배열, 프록시, 매핑된 `arguments`, 모듈 네임스페이스, 브라우저 호스트 객체. 기대: 내부 메서드를 재정의하지 않은 객체의 자체 쓰기 가능 데이터 프로퍼티는 기술자를 만들지 않고 값만 바꾼다. 그 밖은 지금 경로를 쓰며 결과와 예외가 같다. 구현: `js.JsObject.set`. 완료 조건: 객체 모델·프록시·Reflect 회귀와 브라우저 DOM 바인딩 회귀가 통과한다. 완료(2026-12-20): 내부 메서드를 재정의하지 않은 객체(`JsObject` 클래스 그대로)의 자체 쓰기 가능 데이터 프로퍼티는 인터프리터가 값만 바꾼다. 스위치를 따르도록 `JsObject.set`이 아니라 `Expressions.putV`에 두었다. `this` 필드 쓰기 단위 비용 117 → 86 ms. [조사 기록 12절](docs/progress/js-perf.md#12-p66-02-def-완료-값-프로퍼티-쓰기-호출-진입-2026-12-20)
  - [x] P66-02-f. 호출 진입. 입력: 같은 realm의 연속 호출, 다른 realm 함수의 호출과 예외 복귀, Promise 작업 콜백, 직접 eval과 이름이 `eval`인 지역 변수, 네 가지 함수 종류의 클로저 생성. 기대: 호출마다 하던 `eval` 문자열 비교와 내장 객체 이름 조회를 하지 않고, 같은 realm과 스크립트 레코드가 이미 활성이면 `ThreadLocal`을 갱신하지 않는다. `RealmExecution`이 돌려주는 현재 realm, 활성 스크립트, incumbent 값은 같다. 구현: `Interpreter.enter/leave/createClosure`, `js.RealmExecution`, 파서의 호출 노드 표시. 완료 조건: realm 경계 시험(P29-02-h2a, P29-09-d3, P29-10-c1)과 브라우저의 모듈·프레임 회귀가 통과한다. 완료(2026-12-20): `RealmExecution`의 스레드 로컬 네 개를 스레드별 상태 객체 하나로 합쳤다(빈 호출 약 4% 감소). 같은 realm·레코드의 갱신 생략은 이전부터 있었고 `eval` 비교는 이름이 `eval`일 때만 내장 객체를 조회하므로 바꾸지 않았다. 함수 프로토타입 캐시는 효과가 측정되지 않아 되돌렸다. [조사 기록 12절](docs/progress/js-perf.md#12-p66-02-def-완료-값-프로퍼티-쓰기-호출-진입-2026-12-20)
  - [x] P66-02-g. 측정과 판정. a~f를 각각 켠 수치와 끈 수치를 조사 기록에 적고 효과가 없는 것은 되돌린다. 엔진과 브라우저 전체 회귀를 확인한다. 완료(2026-12-20): 항목별 효과를 커밋 순서대로 측정하고 켠 설정과 끈 설정을 비교했다. 효과가 없던 함수 프로토타입 캐시만 되돌렸다. 끈 설정은 기준선과 같은 수준이고 켠 설정은 `suite` 101.8 ms, 실제 페이지의 가장 긴 콜백 2,616 ms다. [조사 기록 13절](docs/progress/js-perf.md#13-p66-02-g-판정-2026-12-20)
- [x] P66-03. 변수를 정적으로 해석해 슬롯 환경에서 읽고 쓴다. 완료 조건: 하위 항목과 P66-03-f의 판정이 끝난다. 완료(2026-12-20): a~f를 마쳤다. 판정은 [조사 기록 14.4절](docs/progress/js-perf.md#14-p66-03-변수-슬롯-2026-12-20)에 있다. 실제 페이지의 콜백 목표는 충족했고 `suite` 58.0 ms(결과 72.6 ms)와 프레임당 9.8 ms(결과 10.01 ms) 목표는 P66-04 뒤에 다시 판정한다.
  - [x] P66-03-a. 스코프 해석. 입력: 함수·화살표·메서드·클래스·블록·catch·`for`·`switch`·모듈·eval 코드, `with`, 직접 eval, 매개변수 식, 블록 함수(부속서 B), 같은 이름의 가림, NetStorm 번들. 기대: 파싱이 끝날 때 식별자마다 (바깥 단계 수, 칸 번호) 또는 "동적"이 정해지고 스코프마다 칸 이름 목록이 생긴다. `with` 안, 느슨한 모드의 직접 eval이 있는 함수와 그 안쪽, 전역 스코프의 이름은 동적이다. 파싱 뒤 AST는 바뀌지 않는다. 구현: `js.parser`(스코프를 추적하는 `ParserBase`), `ast.ScopeInfo`, `ast.Node`. 완료 조건: 해석 결과를 기대와 비교하는 시험이 통과하고, 번들의 파싱 시간과 힙 증가를 기록하며, `tools/netstormparse`의 구문 오류가 0이다. 완료(2026-12-20): `parser.ScopeResolver`. 파싱 시간 +40 ms, 구문 트리 +12 MB(조사 기록 14.2절).
  - [x] P66-03-b. 슬롯 환경. 입력: let·const·class의 TDZ와 재대입 오류, 클로저가 잡은 변수, 이름 있는 함수식, catch 매개변수, 클래스 스코프와 private 환경, 모듈의 live binding과 순환 모듈, 매핑된 `arguments`, 제너레이터와 async의 중단·재개. 기대: 정적으로 해석한 이름은 값 배열의 칸으로 읽고 쓰며 해시 맵을 만들지 않는다. 동적 스코프는 지금의 이름 기반 경로를 쓴다. 오류의 종류·메시지·위치가 같다. 구현: `interp.Environment`, `Binding`, `Expressions.identifierValue/evalReference`, `Reference`, `Patterns`, `ArgumentsObject`, `ModuleRecord`, `GenState`. 완료 조건: 스코프·모듈·제너레이터·동적 코드 시험과 엔진 전체가 두 설정에서 같은 결과다. 완료(2026-12-20): `interp.Environment`의 값 배열. 실제 페이지의 가장 긴 콜백 2,617 → 1,874 ms(조사 기록 14.3절).
  - [x] P66-03-c. 호출 인스턴스화. 입력: 단순 매개변수와 기본값·구조 분해·나머지 매개변수, 중복 매개변수 이름, 인수 개수의 부족과 초과, var와 매개변수의 이름 충돌, 본문의 함수 선언, `arguments` 사용. 기대: `prepareCall`이 해시 맵과 `Binding`을 만들지 않고 인수를 칸에 넣는다. 구현: `Interpreter.prepareCall/functionDeclarationInstantiation`, `ast.FunctionInfo`. 완료 조건: 함수 시험이 통과하고 빈 호출과 인수 3개 호출의 전후 수치를 기록한다. 완료(2026-12-20): 인수 3개 호출 196 → 150 ms, 빈 호출은 흔들림 범위(조사 기록 14.3절).
  - [x] P66-03-d. 반복별 환경. 입력: `for (let ...)`의 본문·조건·증감에서 반복 변수를 잡는 클로저가 있는 경우와 없는 경우, 본문의 직접 eval, `for-in`·`for-of`의 let·const, 중첩 반복문. 기대: 잡는 클로저와 직접 eval이 없으면 환경을 복사하지 않고, 있으면 클로저가 반복마다 다른 변수를 본다. 구현: 스코프 해석의 잡힘 표시, `Statements.execFor/execForInOf/copyEnvironment`. 완료 조건: 기존 반복별 바인딩 시험과 새 경계 사례가 통과한다. 완료(2026-12-20): 클로저·클래스·직접 eval이 없는 `for (let)`은 환경을 복사하지 않는다. 빈 `let` 반복문 48 → 30 ms.
  - [x] P66-03-e. 전역 이름 캐시. 입력: 전역 var·함수, 전역 let·const, 내장 전역, 나중 스크립트가 추가한 전역, 삭제한 전역, 전역 객체의 접근자, 브라우저의 `WindowProxy`와 이름 있는 요소 접근, 같은 `ParsedScript`를 두 realm에서 실행하는 경우. 기대: 전역 이름 조회가 realm별 캐시로 끝나고, 전역 객체나 전역 렉시컬 선언이 바뀌면 다음 조회가 새 값을 본다. 캐시는 realm에 둔다. 구현: `js.JsRealm`(캐시 표와 무효화), 전역 객체, `interp.Expressions`. 완료 조건: 전역 변경 사례, 브라우저의 창·프레임 회귀, 여러 realm과 스레드의 공유 시험이 통과한다. 완료(2026-12-20): 전역 이름을 해시 조회 한 번으로 읽고 쓴다. 조회가 매번 현재 선언과 프로퍼티를 읽으므로 realm별 캐시 표와 무효화는 두지 않았다. 전역 쓰기 61 → 40 ms.
  - [x] P66-03-f. 측정과 판정. 벤치마크와 실제 페이지의 전후 수치를 기록하고 첫 목표(기하 평균 1/2, 실제 페이지 70%)와 비교한다. 완료(2026-12-20): 위 P66-03의 판정.
- [x] P66-04. 객체를 shape와 값 배열로 저장하고 인라인 캐시를 둔다. 완료 조건: 하위 항목과 P66-04-e의 판정이 끝난다. 완료(2026-12-20): a·b·d를 채택하고 c는 채택하지 않았다(조사 기록 16절). `suite` 58.0 ms 목표는 결과 65.4 ms, 프레임당 9.8 ms 목표는 결과 9.97 ms로 못 미쳤다.
  - [x] P66-04-a. shape 저장소. 입력: 프로퍼티의 추가·재정의·삭제, 데이터와 접근자의 전환, 속성 변경, `preventExtensions`·seal·freeze, 인덱스 키와 심볼 키가 섞인 객체의 `ownKeys` 순서, 프로퍼티가 수천 개인 객체, `Object.create(null)`, 프로토타입 교체. 기대: 같은 순서로 같은 프로퍼티를 가진 객체가 shape를 공유하고 값은 배열에 둔다. 프로퍼티가 많거나 삭제하면 사전 방식으로 바뀐다(기준은 측정으로 정한다). `getOwnPropertySlot`을 비롯한 공개 메서드의 결과가 같다. 구현: `js.JsObject`, `js.Property`, 새 shape 클래스, `properties` 필드를 직접 쓰는 `devtools.ConsoleValue`와 `js.host.CrossOriginWindow`. 완료 조건: 객체 모델·`ConformanceTable`·프록시·Reflect 회귀와 브라우저·wasm 전체 회귀가 통과하고 객체당 메모리의 전후 수치를 기록한다. 완료(2026-12-20): `js.Shape`와 값 배열. `{x,y}` 객체 365 → 69바이트, 실제 페이지의 수거 뒤 힙 263 → 245 MiB, `suite` 72.6 → 68.3 ms(조사 기록 15절).
  - [x] P66-04-b. 생성 비용. 입력: 계산된 키·spread·접근자·`__proto__`가 있는 객체 리터럴, 클래스 인스턴스와 필드, 함수·화살표·메서드·제너레이터·클래스 생성자의 `length`·`name`·`prototype`, 바운드 함수. 기대: 리터럴 자리와 함수 종류마다 미리 만든 shape를 써서 해시 맵과 기술자를 만들지 않는다. 자체 프로퍼티의 순서와 속성이 같다. 구현: `Expressions.evalObject`, `Interpreter.createClosure`, `interp.ScriptFunction`, `js.JsFunction`, `interp.ClassRuntime`. 완료 조건: 함수 프로퍼티 표 시험이 통과하고 객체 리터럴·`new`·클로저의 전후 수치를 기록한다. 완료(2026-12-20): 객체는 04-a의 shape 저장을 쓰고 함수의 `length`·`name`은 기술자 없이 저장한다. 클로저 생성 147~157 → 83 ms.
  - [x] P66-04-c. 프로퍼티 인라인 캐시. 입력: 한 자리에서 한 가지 shape와 여러 shape를 보는 멤버 읽기·쓰기, 프로토타입 메서드, 프로토타입에 프로퍼티를 나중에 추가·삭제하는 경우, 프로토타입 교체, 접근자, 프록시와 이국적 객체. 기대: 같은 shape가 오면 해시 조회 없이 칸을 읽고, shape나 프로토타입이 바뀌면 캐시를 쓰지 않는다. 캐시는 realm에 둔다. 구현: `Expressions.evalMember/getV/putV/callNode`, shape의 유효성 표시. 완료 조건: 무효화 사례 시험이 통과하고 두 설정의 결과가 같다. 완료(2026-12-20, 채택하지 않음): 무효화 검사를 뺀 실험 코드로 잰 상한이 `suite` 약 1%여서 구현하지 않았다(조사 기록 16.2절).
  - [x] P66-04-d. 내장 접근자와 메서드. 입력: 형식화 배열·배열·문자열의 `length`, `byteLength`, `Map`·`Set`의 `size`, 내장 메서드 호출, 내장 접근자를 재정의하거나 인스턴스에 같은 이름을 정의한 경우. 기대: 재정의가 없으면 접근자 함수를 호출하지 않고 값을 읽으며, 재정의하면 그 결과를 따른다. 구현: P66-04-c의 캐시, `js.NativeFunction`. 완료 조건: 재정의 사례 시험이 통과하고 형식화 배열 `length`의 전후 수치를 기록한다. 완료(2026-12-20): 형식화 배열 `length`는 읽을 때마다 내장 getter에 닿는지 확인하고 호출을 생략한다. 섞은 실행에서 121~138 → 59~65 ms. 배열·문자열 `length`는 이미 자체 값이며 다른 접근자는 비중이 작아 두었다.
  - [x] P66-04-e. 측정과 판정. 시간과 GC 직후 힙의 전후 수치를 기록한다. 완료(2026-12-20): 조사 기록 16.4절. `shapes`를 켜면 `suite` -9%, 수거 뒤 힙 263 → 245 MiB.
- [x] P66-05. 실행 트리를 특수화한다. 완료 조건: P66-05-a에서 진행하지 않기로 하면 근거를 기록하고 체크한다. 진행하면 하위 항목과 P66-05-d의 판정이 끝나야 한다. 완료(2026-12-20): 05-a에서 착수하지 않기로 했다(조사 기록 17절). `suite` 38.6 ms와 프레임당 7.0 ms 목표는 못 미쳤고, 콜백 1,822 ms와 힙 261 MiB 목표는 충족했다.
  - [x] P66-05-a. 착수 판단. 입력: P66-04 뒤의 벤치마크와 실제 페이지 프로파일. 기대: 남은 비용 가운데 노드 종류 분기, 문맥 객체, 인수 배열이 차지하는 비율을 재서 진행 여부를 정한다. 진행 기준의 기본안은 벤치마크 기하 평균을 20% 이상 줄일 수 있다는 근거다. 완료 조건: 판단과 근거를 조사 기록에 적는다. 완료(2026-12-20): 식 평가를 특수화한 실험의 `suite` 이득이 2%여서 기준 20%에 못 미친다.
  - [x] P66-05-b. yield와 await이 없는 함수의 실행 객체. 입력: 모든 식과 문장 종류, 예외 위치 기록, 단계 수·시간·호출 깊이 한도와 취소, 꼬리 호출. 기대: 함수를 처음 호출할 때 노드마다 종류와 정적 정보에 맞는 실행 객체를 만들고, 결과·오류 위치·한도 동작이 같다. 구현: 새 패키지 `js.interp.exec`(기본안). 완료 조건: 엔진 전체가 두 설정에서 같은 결과이고 `LimitsTest`가 통과한다. 해당 없음(2026-12-20): 05-a에서 착수하지 않기로 했다.
  - [x] P66-05-c. 제너레이터와 async 본문. 기본안은 지금의 재방문 방식을 유지하는 것이다. 실제 페이지에서 재개 비용이 크면 상태 기계 변환을 하위 항목으로 추가한다. 완료 조건: 측정과 결정을 기록한다. 해당 없음(2026-12-20): 05-a에서 착수하지 않기로 했다.
  - [x] P66-05-d. 측정과 판정. 최종 목표(기하 평균 1/3, 실제 페이지 50%)와 비교한다. 해당 없음(2026-12-20): 05-a에서 착수하지 않기로 했다. 목표 대비는 조사 기록 17.2절.
- [x] P66-06. 파싱 시간과 AST 메모리를 측정하고 채택 여부를 정한다. 입력: 번들과 모듈 진입점의 파싱 시간과 파싱 전후 힙, 메인 메뉴까지 한 번도 호출되지 않은 함수의 수와 소스 크기. 기대: 지연 파싱과 `Node` 필드 축소의 예상 절감이 기준(기본안: 파싱 힙 30% 또는 시작 시간 1초)을 넘으면 하위 항목을 추가해 구현한다. 조기 오류는 지금처럼 파싱할 때 전체 소스에서 보고한다. 완료 조건: 측정과 결정을 기록하고, 채택하면 그 하위 항목까지 끝낸다. 완료(2026-12-20): 절감이 힙 기준을 넘어 하위 항목 a를 구현했다. `Node` 필드 축소는 추정 절감이 20~25%여서 하지 않았다(조사 기록 18절).
  - [x] P66-06-a. 지연 파싱. 입력: 안에 함수가 없는 함수·화살표·메서드·접근자·생성자·제너레이터·async, private 이름, super, new.target, 직접 eval, 오류 위치, `toString`, 조기 오류. 기대: 전체를 파싱·검사한 뒤 트리를 버리고 첫 호출 전에 다시 파싱하며 결과가 같다. 구현: `parser.DeferredFunction`, `ast.DeferredBody`, `JsOptimizations.LAZY_FUNCTIONS`. 완료(2026-12-20): 게임 번들의 파싱 트리 110.7 → 57.3 MB, 실제 페이지의 수거 뒤 힙 245 → 217 MiB, 시작 시간과 프레임 시간은 같다.
- [x] P66-07. 문자열과 숫자 표현을 측정하고 채택 여부를 정한다. 입력: 반복 `+=` 문자열 만들기, 글자 단위 순회, 실수 연산 반복문, 실제 페이지의 `JsString`·`JsNumber` 할당량. 기대: rope, 한 글자 문자열 캐시, 정수 캐시 범위 확대, 지역 변수의 double 직접 보관 가운데 효과가 측정된 것만 채택한다. `JsString.getValue()` 등 공개 메서드의 결과는 같다. 완료 조건: 측정과 결정을 기록하고, 채택하면 그 하위 항목까지 끝낸다. 완료(2026-12-20): 긴 문자열 연결(rope)만 채택했다. 정수 캐시 확대, 한 글자 문자열 캐시, 지역 변수 double 보관은 채택하지 않았다(조사 기록 19절).
  - [x] P66-07-a. 긴 문자열 연결을 읽을 때까지 미룬다. 입력: 반복 `+=`, 앞에 붙이기, 깊은 트리, 길이 제한, 비교·키 사용, 여러 스레드. 기대: 결과는 바로 만든 문자열과 같고 반복 덧붙이기가 선형이다. 구현: `js.JsString`, `js.Ops.add`. 완료(2026-12-20): 여덟 글자 `+=` 10만 번 7,650 → 8 ms.
- [x] P66-08. 최종 검증과 문서화. JDK 6u45에서 엔진·브라우저·wasm·데스크톱 전체 Maven 회귀, `tools/intlcheck`, `tools/netstormparse`, 두 진입점과 JRE 6·7의 `tools/netstormrun`, 예제 smoke, sourcecheck를 확인한다. 두 설정의 비교 결과, 최종 수치와 목표 대비, 채택하지 않은 방안을 조사 기록에 정리한다. 스위치를 진단용으로 남길지 정해 기록한다. `docs/ARCHITECTURE.md`(스코프 해석, 슬롯 환경, shape, 캐시), `docs/progress/js-core.md`의 변경 이력, README, `docs/PROGRESS.md`를 갱신한 뒤 P66을 완료 처리한다. 완료(2026-12-20): 전체 Maven 6,715건 통과(실패 0, 건너뜀 63), 끈 설정의 시험 결과 일치, JRE 6·7 두 진입점 정상. `suite` 115.9 → 66.2 ms, 가장 긴 콜백 3,643 → 1,812 ms, 프레임당 14.01 → 10.22 ms, 힙 261 → 202 MiB. `suite` 1/3(38.6 ms)과 프레임당 7.0 ms 목표는 못 미쳤다(조사 기록 20.5절). 스위치는 진단용으로 남긴다.

### P67. private 저장소 결함 수정과 2D 캔버스·프레임 처리 성능 향상

선행 작업: P20-05, P28-03, P66. 2026-12-28 사용자 요청으로 추가했다. 산출물: 경합과 누수가 없는 private 요소 저장소, 재현 가능한 캔버스 벤치마크 도구와 기준선, 캔버스 빠른 경로, 디스플레이 리스트 재사용, 일정한 애니메이션 프레임 간격, 전후 측정 기록.

조사 결과와 후보별 근거는 [캔버스 성능 조사 기록](docs/progress/canvas-perf.md)에 있다. 요점은 다음과 같다.

- private 필드 저장소 `ClassRuntime.INSTANCES`는 모든 문서 스레드가 동기화 없이 함께 쓰는 정적 `WeakHashMap`이다. 여러 스레드에서 무한 루프와 잘못된 `TypeError`가 재현됐고, 자기를 참조하는 인스턴스는 페이지를 버려도 수거되지 않았다.
- 정수 좌표의 `fillRect`와 `clearRect`는 같은 화소를 25배 이상 빠르게 쓸 수 있었다(Zulu 6). 후보를 모두 적용한 게임형 페이지의 프레임당 스크립트 시간은 17.4~21.2 ms에서 6.2 ms가 됐다.
- 캔버스만 바뀌어도 매 프레임 페이지 전체의 디스플레이 리스트를 다시 만든다. 애니메이션 프레임 간격에는 콜백 시간이 더해진다.

조사 수치는 Linux의 Zulu 6u119에서 잰 것이며 Oracle JRE 6u45의 결과가 아니다.

모든 하위 항목에 다음 규칙을 적용한다.

- **기능 유지**: 캔버스 화소, `getImageData` 결과, 예외, origin-clean 표시, 히트 영역, 변경 알림이 지금과 같다. P67-05의 콜백 시점만 예외이며 그 차이를 기능 표에 기록한다.
- **화소 대조**: 캔버스 빠른 경로는 기존 경로와 같은 입력을 그려 화소를 비교하는 시험을 갖춘다. 조건을 하나라도 벗어나면 기존 경로를 쓴다. 허용 오차를 두지 않는다.
- **스레드와 상태**: 정적 가변 상태를 새로 만들지 않는다. 캐시는 컨텍스트나 페이지가 소유하고 크기를 제한하며 `dispose()`에서 해제한다.
- **측정**: 하위 항목마다 전후 수치를 조사 기록에 적는다. 효과가 측정 오차 안이면 채택하지 않고 그 사실을 적는다. 판정 기준은 JRE 6u45이고, JRE 6u45가 없는 PC에서는 사용한 JRE를 구분해 적고 기준 판정을 미완료로 둔다. JRE 8 이상에서 느려지지 않는지도 확인한다.
- **회귀**: 하위 항목마다 JDK 6에서 엔진과 브라우저 전체 회귀, `tools/sourcecheck` 결과가 항목 전과 같아야 한다. P67-02는 wasm 시험도 확인한다.
- 바이트코드 컴파일, 요구 Java 버전 상향, 배포판 런처의 JVM 옵션은 이 단계에서 다루지 않는다(조사 기록 5·6절).

- [x] P67-01. 측정 도구와 기준선을 만든다. 입력: 조사 기록 3절의 캔버스 호출별 사례와 3.1절의 페이지, 문단 3,000개와 캔버스가 있는 페이지. 기대: 호출별 비용, 프레임당 스크립트 시간, 초당 프레임 수, 디스플레이 리스트 생성 시간을 반복 실행의 중앙값과 범위로 출력한다. 구현: `tools/canvasbench/`(Java 6, `AGENTS.md`·`README.md`, sh·bat), 도구 표(`docs/ARCHITECTURE.md`). 완료 조건: JRE 6과 8 이상의 기준선과 P67-03~05의 목표 수치를 조사 기록에 적고 sourcecheck 위반이 없다. 완료(2026-12-28): Oracle 6u45·8u202와 Zulu 25의 기준선과 목표는 [조사 기록 7절](docs/progress/canvas-perf.md#7-p67-01-기준선-2026-12-28)에 있다.
- [x] P67-02. private 요소 저장소의 경합과 누수를 없앤다. 완료 조건: 하위 항목이 모두 끝난다. 완료(2026-12-28).
  - [x] P67-02-a. 저장소를 객체 소유로 옮긴다. 입력: 인스턴스·static private 필드, 메서드, 접근자, `#x in obj`, 중복 추가, 반환값을 바꾸는 부모 생성자로 다른 객체에 추가하는 경우, 프록시, 여러 클래스와 중첩 클래스의 같은 이름, `WindowProxy`·`Location`의 추가 거부(P29-09-d2), 확장 불가 객체. 기대: 정적 맵 없이 같은 결과와 같은 오류 메시지를 낸다. private 요소가 없는 객체의 메모리 증가를 측정해 기록한다. 구현: `interp.ClassRuntime`, `js.JsObject`(접근은 엔진 안으로 제한). 완료 조건: 클래스·private 회귀와 `ConformanceTable`이 최적화를 켠 설정과 끈 설정에서 통과한다. 완료(2026-12-28): 요소를 객체에 붙였다. 일반 객체의 크기는 그대로이고 private 필드 2개인 인스턴스는 596바이트에서 101바이트가 됐다([조사 기록 8절](docs/progress/canvas-perf.md#8-p67-02-private-요소-저장소-2026-12-28)).
  - [x] P67-02-b. 경합과 수거를 시험으로 고정한다. 입력: 여러 스레드의 독립 realm이 private 필드를 동시에 만들고 읽는 스크립트, `#h = () => this`, 전역 단일 인스턴스, 폐기한 페이지. 기대: 모든 실행이 제한 시간 안에 같은 값으로 끝나고, 엔진과 페이지를 버리면 realm이 수거된다. 수정 전 코드에서 실패하는 것을 먼저 확인한다. 구현: 엔진 시험, 브라우저 수명 시험. 완료 조건: JRE 6에서 반복 실행해 통과한다. 완료(2026-12-28): `PrivateElementStoreTest`, `PageReleaseIntegrationTest.testPrivateElementsDoNotKeepThePage`. 수정 전 코드에서 실패하고 수정 뒤 통과한다.
  - [x] P67-02-c. 정적 상태 검사를 보완한다. 입력: 엔진과 브라우저의 정적 컬렉션 필드. 기대: `StaticStateAuditTest`가 이름 규칙에 기대지 않고 가변 정적 컬렉션을 찾아, 검토한 목록에 없는 것이 있으면 실패한다. 완료 조건: 수정 전의 `INSTANCES`를 검출하고, 남은 정적 컬렉션마다 동기화와 참조 방향을 확인한 근거가 있다. 완료(2026-12-28): 정적 맵과 컬렉션 89개를 모두 목록과 비교하며 수정 전의 `INSTANCES`를 검출한다.
- [x] P67-03. 캔버스 호출을 빠르게 한다. 구현 위치는 `js.host.canvas`이다. 완료 조건: 하위 항목과 P67-03-e의 판정이 끝난다. 완료(2026-12-28).
  - [x] P67-03-a. 사각형. 입력: 정수·소수·음수 크기, 이동·배율·뒤집기·회전 변환, 캔버스 밖, 사각형 클립과 마스크 클립, 불투명·반투명 색, 전역 알파, 그림자, 필터, 합성 모드, `alpha: false` 캔버스, 히트 영역이 있는 `clearRect`. 기대: 장치 좌표가 정수인 불투명 단색 `fillRect`와 `clearRect`는 화소 배열에 바로 쓰고, 그 밖은 기존 경로를 쓴다. 구현: `Context2D`. 완료 조건: 경로별 화소 대조 시험 통과. 완료(2026-12-28): 시험 `CanvasFastPathTest.testFillRect`·`testClearRect`.
  - [x] P67-03-b. 이미지. 입력: 크기 변화가 없는 `drawImage`, 원본 일부, 소수 위치, 확대·축소, 자기 자신을 그리는 캔버스, 그린 뒤 바뀐 원본 캔버스, `ImageBitmap`, 다른 오리진 이미지. 기대: `BufferedImage`를 재사용하고, 정수 위치의 1:1 복사는 도형 클립과 보간 없이 그린다. 원본이 바뀌면 새 화소를 쓴다. 구현: `Context2D`, `CanvasImage`, `CanvasSurface`. 완료 조건: 화소 대조와 origin-clean 시험 통과. 완료(2026-12-28): 시험 `CanvasFastPathTest.testDrawImage`·`testDrawImageStatesAndSelf`·`testChangingSource`.
  - [x] P67-03-c. 글자. 입력: 같은 글과 다른 글의 반복, 글꼴·정렬·기준선·방향·자간·단어 간격·커닝·`maxWidth` 변경, 웹 글꼴 도착, 이모지와 복합 문자. 기대: 배치에 영향을 주는 상태를 모두 포함한 키로 글리프 윤곽과 측정값을 재사용하고, 글꼴 구성이 바뀌면 버린다. `save()`에서 기본 글꼴을 다시 해석하지 않는다. 구현: `CanvasText`, `DrawState`. 완료 조건: 화소와 `measureText` 대조 시험 통과, 항목 수 한도 확인. 완료(2026-12-28): `TextCache`, `GlyphShapes`. 캔버스는 설치된 글꼴만 쓰므로 웹 글꼴이 도착해도 캐시를 버릴 일이 없다.
  - [x] P67-03-d. 합성, 그림자, 화소 데이터. 입력: 모든 합성·블렌드 모드의 화소 쌍, 그림자 번짐 크기, 캔버스 경계를 넘는 `getImageData`·`putImageData`. 기대: 화소마다 배열을 만들지 않고 행 단위로 처리하며 결과가 비트 단위로 같다. 중간 레이어 단계는 유지한다. 구현: `Composites`, `ShadowBlur`, `Context2D`. 완료 조건: 이전 계산식과의 대조 시험 통과. 완료(2026-12-28): 시험 `CanvasFastPathTest.testComposites`·`testShadowBlur`·`testPixelData`.
  - [x] P67-03-e. 측정과 판정. 항목별 전후 수치를 기록하고 효과가 없는 것은 되돌린다. 실제 게임 페이지(`tools/netstormrun`)를 실행할 수 있는 PC에서는 프레임당 스크립트 시간도 비교한다. 완료(2026-12-28): 6u45 목표를 모두 충족했고 게임 메뉴의 프레임당 스크립트는 11.24 → 8.60 ms다([조사 기록 9절](docs/progress/canvas-perf.md#9-p67-03-캔버스-호출-2026-12-28)).
- [x] P67-04. 캔버스만 바뀐 프레임에서 디스플레이 리스트를 재사용한다. 입력: 캔버스와 많은 DOM이 있는 페이지, 여러 캔버스, 겹친 요소, 불투명도·변환·필터·`element()` 안의 캔버스, 프레임 안의 캔버스, SVG 애니메이션·marquee·영상과 같은 프레임의 변경, 생성 PDF 화면. 기대: 배치와 다른 표시 내용이 그대로이면 캔버스 그림 명령만 새 스냅샷으로 바꾼다. 다른 원인의 다시 그리기와 재사용할 수 없는 구성은 지금처럼 전체를 만든다. 이미 게시한 `RenderedPage`는 바뀌지 않는다. 구현: `core.PagePresentation`(변경 원인 구분), `render.PageRenderer`·`DisplayListBuilder`·`DisplayCommands`. 완료 조건: 전체를 다시 만든 결과와 화소가 같은 시험, 기존 `CanvasRepaintTest`·프레임·인쇄 회귀, 문단 3,000개 페이지의 전후 수치. 완료(2026-12-28): 문단 3,000개 페이지의 프레임당 스크립트와 렌더링이 6u45에서 11.4 → 0.15 ms다([조사 기록 10절](docs/progress/canvas-perf.md#10-p67-04-디스플레이-리스트-재사용-2026-12-28)).
- [x] P67-05. 애니메이션 프레임 간격을 일정하게 한다. 입력: 짧은 콜백과 16 ms를 넘는 콜백, 콜백 밖에서 처음 요청한 프레임, 오래 쉰 뒤의 요청, `cancelAnimationFrame`, Web Animations, 숨은 페이지, 확정 전 문서, 교체·폐기. 기대: 다음 프레임은 앞 프레임의 예정 시각에서 한 간격 뒤로 정하고, 늦었으면 밀린 프레임을 몰아서 실행하지 않는다. 한 프레임 안의 콜백은 같은 시각을 받고 시각은 줄어들지 않는다. 입력·타이머 작업과 화면 게시가 굶지 않는다. 구현: `js.host.Timers`와 문서 작업 예약기. 완료 조건: 시험용 시계의 순서·간격 시험과 실제 컴포넌트의 초당 프레임 수, 기능 표의 동작 차이 기록. 완료(2026-12-28): `light` 페이지의 프레임 간격이 6u45에서 25.6 → 16.9 ms다([조사 기록 11절](docs/progress/canvas-perf.md#11-p67-05-애니메이션-프레임-간격-2026-12-28)).
- [x] P67-06. 최종 검증과 문서화. JDK 6에서 전체 Maven 회귀, `tools/netstormrun`(실행할 수 있는 PC), 예제 smoke, sourcecheck를 확인한다. 실제 Swing 창에서 캔버스 애니메이션과 입력 반응을 확인해 자동 시험과 구분해 기록한다. 목표 대비 결과와 채택하지 않은 후보를 조사 기록에 정리하고 `docs/ARCHITECTURE.md`, 기능 표(WEB-05 계열, `ESX-CLASS`), README, `docs/PROGRESS.md`를 갱신한 뒤 P67을 완료 처리한다. 완료(2026-12-28): 전체 Maven 회귀 6,747건 통과(실패 0, 건너뜀 65)와 WebAssembly 시험, 6u45 목표 전부 충족, 게임 메뉴의 프레임당 스크립트 11.24 → 5.90 ms와 초당 프레임 29 → 59, 실제 창 확인을 마쳤다([조사 기록 12절](docs/progress/canvas-perf.md#12-p67-06-최종-결과-2026-12-28)).

### P68. 선택형 nativebridge 모듈과 로딩

선행 작업은 P23, P34, P54, P64, P67이다. 첫 작업은 P68-01이다. `browser`가 Java 인터페이스를 제공하고 `nativebridge`가 이를 구현한다. 기본 빌드와 실행에는 네이티브 도구나 JAR가 필요 없어야 한다. WebGPU는 이번 추가 범위에 포함하지 않는다.

P68 이후 P69(Windows), P70(Linux), P72(GPU)는 독립적으로 진행할 수 있다. P71의 공급자 선택 시험은 P68 이후 시작하고 두 OS와의 통합은 P69·P70 이후 검증한다. P72 → P73 → P74 순으로 그래픽 기능을 확장한다. P75의 설정은 P68 이후 개발하고 전체 배포 검증은 마지막에 한다.

공통 인터페이스와 해당 대상의 로더 검증이 끝나면 다른 대상의 빌드·실기를 기다리지 않고 그 대상의 후속 작업을 진행할 수 있다. 플랫폼별 결과를 분리하고, 각 단계의 마지막 항목은 해당 단계의 앞선 항목과 필수 검증을 모두 마친 뒤 체크한다. 여러 규격 기능을 묶은 항목은 구현 전에 하위 번호로 나눈다.

| 실행 조건 | 캔버스 | 비디오 재생을 켠 경우 |
| --- | --- | --- |
| JAR 없음, 설정에서 끔, 미지원 OS·JVM, 로딩 실패 | 기존 2D·bitmaprenderer 유지, 3D 요청은 null | 기존 `video`가 있으면 사용 |
| GPU만 사용 가능 | 실제 지원하는 WebGL 버전만 활성화 | 기존 `video`가 있으면 사용 |
| 시스템 재생만 가능 | 3D 요청은 null | 시스템에서 지원하는 형식을 우선 재생 |
| 양쪽 모두 가능 | 실제 지원하는 WebGL 버전만 활성화 | 시스템에서 지원하는 형식을 우선 재생 |

두 공급자 모두 재생할 수 없으면 기존 미지원 표시를 유지한다. 비디오 재생을 끄면 두 공급자 모두 사용하지 않으며 그래픽 설정은 유지한다. 선택한 공급자와 실패 원인을 진단할 수 있어야 한다.

- [x] P68-01. 계약과 검증 기준을 정한다. 위 표에 JAR 조합, 컴포넌트별 설정과 기본값, 변경 적용 시점, 기존 비디오 API의 의미, 플랫폼별 JVM·드라이버 조건을 대입한다. `docs/API_CONTRACT.md`, `docs/ARCHITECTURE.md`, `docs/FEATURE_MATRIX.md`와 `docs/progress/nativebridge.md`에 공개 API, 규격 판본, 구현 경로와 사례별 기대값을 연결하면 완료한다. 완료(2026-12-29). [판정 자료와 NB-01~09](docs/progress/nativebridge.md).
- [x] P68-02. `tools/sourcecheck`와 자체 시험, 도구 문서 두 개를 갱신한다. 모듈 내부의 지정된 소스·JNI 로더·네 가지 바이너리 경로만 허용한다. 같은 파일을 다른 모듈이나 도구로 옮긴 사례, 잘못된 확장자와 모듈 안의 금지 API를 계속 검출하고 기존 자체 시험을 통과해야 한다.
  - [x] P68-02-a. `SourceCheck`, `ForbiddenChecks`에서 위치와 파일 종류를 함께 판정한다. 네 경로와 전용 JNI 로더만 허용하고 일반 모듈 위반은 유지해야 한다.
  - [x] P68-02-b. `SelfTest`에서 허용·거부 경로와 여전히 금지하는 API를 확인하고 도구의 두 문서를 갱신한다. JDK 6 자체 시험과 전체 검사를 통과해야 한다.
- [x] P68-03. 루트와 `nativebridge/pom.xml`, `browser`의 공급자 인터페이스와 선택 로더를 만든다. 기본 Maven 빌드와 선택 빌드를 비교한다. Java 6에서 기본 JAR만으로 페이지를 열 수 있고, 선택 JAR를 추가해도 `video`와 상호 필수 의존성이 없어야 한다.
  - [x] P68-03-a. 루트 `pom.xml`의 모든 빌드에서 nativebridge를 제외한다. `nativebridge` 디렉터리에서 독립적으로 Maven 빌드하고 `desktopapp` 선택 배포 시 이미 설치한 JAR만 포함하는지 검증한다.
  - [x] P68-03-b. `NativeBridgeProvider`, `NativeBridges`, `SystemBridge`와 로딩 시험에 공급자 부재·금지·오류·정상 입력을 준다. JRE 6 기본 페이지와 video 없는 선택 구성의 로딩을 검증한다.
- [x] P68-04. `nativebridge/src/main/native`와 모듈의 bat·sh에 공통 JNI 진입점 및 대상별 빌드를 둔다. Windows x64·ARM64의 DLL과 Linux x64·ARM64의 SO를 `swingwebpanel-nativebridge.jar` 안의 서로 다른 경로에 넣는다. 네 대상의 도구 체인과 재현 명령을 기록하고, 누락·중복·잘못된 기계 형식을 배포 빌드에서 거부한다.
  - [x] P68-04-a. `nativebridge/build.bat`, `build.sh`, `src/main/native/common/bridge.c`에서 JNI 버전과 대상 조회를 구현한다. MSVC와 GCC로 네 대상을 빌드하고 기계 형식을 확인한다.
  - [x] P68-04-b. `nativebridge/pom.xml`, `NativeLibraryImage`와 시험에서 배포 JAR의 네 라이브러리, 해시, 기계 형식을 대조한다. 누락·중복·잘못된 대상은 빌드를 실패시키고 재현 방법을 문서화한다.
- [x] P68-05. 모듈의 `NativeBridgeLoader`에서 OS와 **실행 JVM**의 아키텍처로 내장 자원을 선택한다. 전용 디렉터리에 안전하게 추출하고 무결성과 JNI 인터페이스 버전을 확인해 절대 경로로 로드한다. 동시 최초 사용, 손상, 권한 거부, 의존 라이브러리 누락, 32비트 JVM과 미지원 OS에서 오로딩·중복 초기화 없이 실패를 격리하고 임시 파일 정리 정책을 검증한다.
  - [x] P68-05-a. `NativeBridgeLoader`와 `SystemBridge`에서 프로세스별 자원을 검증하고 개인 디렉터리에 추출한다. 동시 첫 사용 시 한 번만 로드하고 JNI 버전과 대상이 맞아야 한다.
  - [x] P68-05-b. `NativeBridgeLoaderTest`에서 손상·쓰기 거부·의존 누락·버전 불일치·정리를 검증한다. Windows와 Linux x64의 실제 로딩 결과와 ARM64 실기 여부를 구분한다.
- [x] P68-06. `SwingWebPanel`과 모듈의 수명 관리를 검증한다. 그래픽과 미디어 초기화를 분리하고, 비활성 상태에서는 JNI 로딩을 시도하지 않는다. 두 패널의 동시 사용, 이동·취소·`clean()`·`dispose()` 반복 시 다른 패널을 유지하고 지연 콜백, 스레드, JNI 참조와 핸들이 남지 않아야 한다. 위 표의 선택 분기는 시험용 공급자로, 로딩·초기화·해제는 실제 JNI 진입점으로 확인한다.
  - [x] P68-06-a. `SwingWebPanel`, `PageView`, `NativeBridges`에서 패널별 사용 설정과 비디오 재선택을 분리한다. 두 패널에서 설정 변경·clean·dispose 뒤 허용 여부와 공급자 참조를 검증한다.
  - [x] P68-06-b. `NativeBridgeProvider`의 미디어·그래픽 서비스와 시험용 공급자에서 하나의 실패가 다른 경로에 전파되지 않음을 검증한다. 실제 JNI 경로에서 자원 소유권과 해제·취소 경합도 확인한다.

### P69. Windows 시스템 비디오 재생

선행 작업은 P68이다. `nativebridge/src/main/native/windows`에서 Media Foundation을 사용하고 공통 Java 어댑터를 `VideoProvider`·`VideoSource`에 연결한다.

- [ ] P69-01. H.264·H.265 MP4와 VP8·VP9·AV1 WebM의 컨테이너·프로파일·오디오 조합을 조회한다. 시스템 재생 기능이나 HEVC 확장이 빠진 경우를 포함해 `canPlayType`과 실제 열기 결과를 비교한다. 확장자만으로 지원을 확정하지 않고 설치 상태별 결과를 기록한다.
  - [x] P69-01-a. `nativebridge/src/main/native/windows/media.cpp`와 `NativeBridgeLoader`에서 설치된 Media Foundation 디코더를 조회한다. 시스템 라이브러리와 디코더 누락이 JNI와 그래픽 로딩에 영향을 주지 않아야 한다.
  - [ ] P69-01-b. 시스템 비디오 공급자의 컨테이너·코덱·프로파일·오디오별 `canPlayType`과 실제 열기 결과를 H.264·HEVC MP4, VP8·VP9·AV1 WebM으로 대조한다. 설치 상태와 확인할 수 없는 사례를 남긴다.
    - [x] P69-01-b1. WindowsVideoTest에서 등록 상태와 표본의 선언별 canPlayType, MP4의 AAC 유무와 WebM 세 코덱의 첫 프레임을 대조한다. HEVC 등록이 없을 때 두 프로파일의 응답을 확인한다.
- [x] P69-02. 브라우저가 받은 `MediaData`를 시스템 입력 스트림으로 연결한다. 영상 프레임과 PCM, 무음 시간축을 기존 플레이어에 공급한다. 색상·시각을 아는 영상, 음성 포함·무음·미지원 오디오 트랙, 잘린 파일로 화소, 동기화, 탐색, 종료 및 오류 처리를 확인한다.
  - [x] P69-02-a. Windows용 `media.cpp`의 Source Reader에서 메모리와 파일 데이터를 열어 RGB32 프레임을 얻는다. 시스템 인코더로 만든 색상 표본의 화소와 탐색·닫힘을 확인한다.
    - [x] P69-02-a1. `nativebridge/src/test/native/windows/media_fixture.cpp`에서 Media Foundation 인코더로 색이 바뀌는 H.264 표본을 만든다. 이 시험 소스만 sourcecheck에서 추가 허용하고 제품 JAR에는 포함하지 않는다. 생성 성공과 파일 크기를 기록한다.
    - [x] P69-02-a2. `media.cpp`와 `NativeBridgeLoader`에서 Source Reader를 연결하고 표본의 메모리·파일 열기, 위치별 색상, 역방향 탐색과 종료를 검증한다.
  - [x] P69-02-b. `WindowsVideoSource`에서 오디오 PCM과 무음 시계를 제공한다. 음성·무음·미지원 트랙과 손상 표본을 열어 읽기·탐색·동기화·오류를 검증한다.
    - [x] P69-02-b1. `media.cpp`에서 별도의 오디오 판독기로 PCM을 시간축에 맞춘다. `WindowsVideoTest`로 채널·샘플 위치·역방향 탐색·무음 입력을 확인한다.
    - [x] P69-02-b2. `WindowsVideoSource`가 한 작업 스레드에 판독기를 소유하고 JRE 6의 VideoSource 계약을 지키도록 한다. 읽기·탐색과 취소·해제 충돌 시험을 통과해야 한다.
  - [x] P69-02-c. `SystemBridge`의 비디오 공급자와 연결해 JRE 6에서 두 입력 방식, 브라우저와 독립 플레이어를 통한 실제 재생과 취소를 확인한다.
- [ ] P69-03. Windows x64와 ARM64에서 재생·일시정지·반복 탐색·중도 취소를 실측한다. COM과 미디어 자원을 해제하고 EDT가 멈추지 않아야 한다. 각 대상에서 H.264·H.265 재생 성공과 디코더 부재 시 대체 동작을 구분해 기록한다.

### P70. Linux 시스템 비디오 재생

선행 작업은 P68이다. `nativebridge/src/main/native/linux`에서 시스템에 설치된 GStreamer와 플러그인을 이용한다. 공통 Java 어댑터의 입출력 계약은 P69와 같다.

- [x] P70-01. GStreamer 미설치, 플러그인 일부 누락, 정상 설치 환경에서 런타임과 컨테이너·트랙별 디코더를 탐지한다. 미디어 라이브러리가 없어도 그래픽을 사용할 수 있고, 누락된 코덱을 자동 설치하거나 동봉하지 않아야 한다. WSL x64 코어와 별도 GStreamer 1.28.2 환경에서 확인한 조합은 [실측 기록](docs/progress/nativebridge.md)에 한정한다.
  - [x] P70-01-a. `nativebridge/src/main/native/linux/media.c`에서 GStreamer 핵심 라이브러리와 필요한 요소를 동적으로 확인한다. 라이브러리 부재·부분 설치와 반복 조회 시 JNI 동작을 x64에서 확인하고 ARM64 교차 빌드한다.
  - [x] P70-01-b. 트랙·컨테이너별 디코더 조회를 정상 설치한 Linux에서 실제 열기와 대조한다. 시스템 코덱 재배포·자동 설치 없이 결과를 기록한다.
- [x] P70-02. 시스템 파이프라인의 입력과 영상·PCM 출력을 기존 미디어 작업 스레드에 연결한다. P69-02와 같은 자료를 사용해 타임스탬프, 탐색 후 오래된 프레임 제거, 스트림 끝, 취소 및 오류 전파를 검증한다.
  - [x] P70-02-a. `linux/media.c`, `NativeBridgeLoader`에서 로컬 메모리·스풀만 읽는 GStreamer 영상 경로를 만든다. x64에서 VP8과 VP9의 앞뒤 탐색과 색상, 잘못된 입력, 반복 종료를 검증한다.
  - [x] P70-02-b. 같은 경로에 별도 오디오 판독기를 연결한다. Opus 또는 Vorbis의 PCM 위치·끝과 음성 없는 영상, 취소·자원 해제를 검증한다.
  - [x] P70-02-c. `SystemVideoProvider`와 공통 재생 작업자에 연결하고 실제 HTML 및 독립 플레이어 요청, 지원하지 않는 형식의 대체 동작을 확인한다.
- [ ] P70-03. Linux x64와 ARM64에서 H.264·H.265 재생, 미지원 조합, 재생 중 페이지 교체와 반복 종료를 확인한다. 별도 재생 창이 뜨지 않고 파이프라인과 버퍼가 해제되어야 한다. 배포판·시스템 라이브러리·플러그인 버전별 결과를 기록한다.
  - [x] P70-03-a. Linux media.c에서 VP9 BT.709 영상과 정적 색상의 회색 기준값 차이를 재현한다. 시스템 변환기의 정밀도와 기존 VP8·VP9 프레임 및 반복 종료를 비교하고 원본 texture-srgb-upload 결과를 기록한다.


### P71. 비디오 공급자 선택과 기존 기능 통합

선행 작업은 P68, P58~P59와 P55의 기존 영상 송수신 구현이다. 실제 양쪽 시스템 재생 검증에는 P69·P70이 필요하다.

- [x] P71-01. `SwingWebPanel.loadVideoProvider`와 `MediaPlayerPanel`에서 공통 선택 정책을 적용한다. 두 모듈이 모두 지원하면 `nativebridge`, 시스템에서 지원하지 않는 형식은 가능한 경우 `video`를 선택한다. 형식 조회, 실제 열기에서 확인한 미지원, 손상·취소·접근 거부를 구분한다. 모든 JAR 조합에서 재요청·중복 재생 없이 선택 결과를 확인한다.
  - [x] P71-01-a. `VideoProviders`, `SwingWebPanel` 및 공통 로더를 사용하는 `MediaPlayerPanel`에서 시스템 우선과 미지원 형식 대체를 구현한다. 모의 공급자로 동일 입력 재사용, 손상·취소·접근 실패 시 재시도 금지와 트랙·VP8 기능 유지를 검증한다.
  - [x] P71-01-b. P69와 P70의 실제 공급자로 NB-01~06의 네 JAR 조합과 재요청 여부를 확인한다.
- [x] P71-02. `NetworkPageLoader`, HTML 미디어 요소, `VideoPlayer`와 재생 컨트롤을 연결한다. 같은 MP4·WebM을 `<video>`·`<source>`, 직접 탐색, iframe, 팝업, 독립 플레이어에서 연다. 브라우저가 허용해 받은 데이터만 사용하고 URL을 OS에서 다시 열지 않는다. 재생 이벤트, 트랙 선택, 탐색, 다운로드, 오류 표시와 캔버스의 교차 오리진 제한을 검증한다.
  - [x] P71-02-a. `SystemVideoProvider`와 `SystemVideoSource`에서 지원 프로파일과 WebM 트랙 메타데이터를 확인한다. `WebmSwingTest`로 SDR·HDR 판정, 영상 트랙 전환과 녹화 재생을 비교한다.
  - [x] P71-02-b. `NetworkPageLoader` 및 공개 패널을 실제 MP4·WebM 서버에 연결해 직접 탐색·프레임·팝업에서 HTTP 재요청 없이 화면이 나오는지 확인한다.
  - [x] P71-02-c. 미디어 컨트롤의 저장과 오류 처리, 다른 오리진의 비디오를 그린 캔버스의 읽기 거부를 실제 공급자로 시험한다.
    - [x] P71-02-c1. `MediaElements`, `CanvasBindings`, `CanvasHostImpl`에 실제 비디오 화소를 연결한다. 같은 출처, 타 출처, 리디렉션 및 미준비 입력으로 화소와 SecurityError를 확인한다.
    - [x] P71-02-c2. `SystemDocumentsTest`에서 독립 영상 문서의 다운로드 버튼으로 저장한 내용과 원본을 대조하고 손상 또는 미지원 영상의 오류 표시를 확인한다.
- [x] P71-03. `AdaptiveStream`·`AdaptiveFormat`의 WebM 전용 판정과 WebRTC의 `LiveVideoProvider`·`LiveVideoEncoder` 사용처를 대조한다. 실제 처리 가능한 스트림만 광고하고 기존 `video`가 제공하는 VP8 송수신과 트랙 기능을 보존한다. 양 모듈 동시·단독·부재 구성의 기존 회귀와 P69·P70 실기 통합을 통과해야 한다.
  - [x] P71-03-a. `AdaptiveStream`, `MediaPlayer`의 조립 중 WebM을 선별한다. 두 모듈을 함께 두고 DASH 및 MSE의 트랙 정보와 화면을 검증한다.
  - [x] P71-03-b. `LiveVideoProvider`와 `LiveVideoEncoder`가 실제 구현된 경우에만 WebRTC와 MediaRecorder가 VP8을 사용하게 한다. 네 모듈 조합으로 송수신·재생을 대조한다.

### P72. GPU 하드웨어 가속과 Swing 화면 합성

선행 작업은 P68과 P67이다. Windows의 Direct3D 11 또는 OpenGL, Linux의 EGL·OpenGL 계열을 후보로 삼는다. 셰이더 호환성, 드라이버 지원, 배포 조건과 실제 가속 여부를 비교해 모듈의 그래픽 구현을 결정한다.

- [x] P72-01. `nativebridge`의 Windows·Linux 그래픽 코드에서 장치와 오프스크린 렌더링 대상을 만든다. GPU 장치, 소프트웨어 렌더러, 드라이버 누락, 헤드리스 환경을 대조한다. 실제 하드웨어 가속을 확인한 경우에만 해당 버전을 허용하고 장치명·드라이버·판정 근거와 시험 화소를 남긴다.
  - [x] P72-01-a. `nativebridge/src/main/native/windows/graphics.cpp`에서 전용 WGL 컨텍스트와 오프스크린 프레임버퍼를 만들고 하드웨어 가속 플래그, ES 프로파일, RGBA 시험 화소와 반복 해제를 Windows x64에서 확인한다.
  - [x] P72-01-b. `linux/graphics.c`에서 EGL과 OpenGL ES의 오프스크린 대상, 가속 드라이버와 소프트웨어·라이브러리 누락 거부를 WSL x64에서 비교하고 ARM64로 교차 빌드한다.
  - [x] P72-01-c. `NativeBridgeLoader`, `SystemBridge`에서 두 그래픽 경로의 초기화·화소 검사를 통합하고 독립된 미디어 사용과 헤드리스·드라이버 장애 결과를 기록한다.
- [x] P72-02. `CanvasSurface`와 기존 그리기 경로에 GPU 프레임을 합성한다. 투명 배경, 상하 방향, 겹치는 DOM, 잘림·스크롤·확대, 크기 변경 및 연속 애니메이션에서 참조 화소와 실제 Swing 창을 비교한다. EDT와 렌더링 스레드 간 프레임 전달 시간과 복사 비용을 P67 기준선과 함께 기록한다.
  - [x] P72-02-a. `CanvasSurface`에 가속 프레임을 게시한다. 상·하단이 다른 반투명 화소와 크기 변경 전후의 스냅샷을 확인한다.
  - [x] P72-02-b. Swing 실제 문서에서 다른 요소와의 겹침·스크롤·배율·애니메이션을 확인하고 P67 측정값과 비교한다.
- [x] P72-03. 그래픽 컨텍스트별 소유 스레드와 자원 해제를 구현한다. 여러 탭·Worker, 장치 손실, 메모리 부족, 크기 변경 도중 이동과 폐기를 반복한다. 다른 캔버스의 화소가 노출되지 않고, 멈춤·해제 후 접근·자원 누수 없이 2D와 비디오가 계속 동작해야 한다.
  - [x] P72-03-a. `SystemGraphics`에서 컨텍스트마다 전용 스레드 하나와 화소 한도를 두고 생성·읽기·크기 변경·폐기를 직렬화한다. 서로 다른 색의 두 컨텍스트, 중복 종료, 한도 초과와 종료 경합을 시험한다.
  - [x] P72-03-b. 캔버스·Worker와 연결해 문서 해제·전송 및 그래픽 손실을 시험한다. 사용 중인 다른 탭의 2D·비디오와 GPU 자원을 확인한다.

### P73. WebGL 1.0

선행 작업은 P72이다. P68-01에서 고정한 Khronos WebGL 1.0·GLSL ES 규격과 적합성 시험의 리비전을 사용한다. JavaScript와 DOM 연결은 `browser`에, 그래픽 API 호출과 필요한 셰이더 변환은 `nativebridge`에 둔다.

- [x] P73-01. `CanvasBindings`, `OffscreenBindings`와 `CanvasSurface`에 `webgl`·`experimental-webgl`을 연결한다. 같은 캔버스의 재요청, 2D·bitmaprenderer와의 모드 충돌, 속성, 전역 인터페이스, Worker 전송을 확인한다. 지원하지 않는 환경에서는 기존 null 반환과 인터페이스 미노출을 유지한다.
  - [x] P73-01-a. P72-02-b의 실제 문서 입력을 위해 `CanvasBindings`, `OffscreenBindings`, `CanvasGraphics`에 선택형 WebGL 1의 컨텍스트·속성·지우기와 가위 영역을 먼저 연결한다. 두 ID의 동일성, 2D와 bitmaprenderer 독점, 초기 화소 및 설정을 끈 경우를 검증한다.
  - [x] P73-01-b. `Worker`의 OffscreenCanvas 생성·이전과 이미 컨텍스트가 있는 객체의 전송 거부, 종료 후 소유권을 검사한다.
    - [x] P73-01-b1. `WorkerScope`, `WorkerGlobals`와 CanvasHost 구현에 소유 문서의 그래픽 설정과 공통 캔버스 인터페이스를 전달한다. 전용 Worker에서 새 캔버스의 2D·WebGL 모드와 종료 후 해제를 대조한다.
    - [x] P73-01-b2. `Messages`의 전송 목록에서 OffscreenCanvas를 처리한다. 전송 전 검증과 분리를 구분하고 이미 컨텍스트가 있는 입력·중복·실패 시 기존 객체를 보존한다. 전달받은 Worker의 프레임이 원본 요소에 보이는지 확인한다.
  - [x] P73-01-c. `DomBridge`에서 가속 가능 여부와 전역 객체 노출, 속성 변환 오류, 설정 변경 뒤의 기존·새 컨텍스트를 대조한다.
- [x] P73-02. WebGL 객체와 메서드를 기능 표에 나누고 버퍼, 정점 속성, 셰이더 컴파일·링크, 프로그램과 uniform을 구현한다. 정상·오류 셰이더와 인덱스 삼각형으로 상태 조회·로그·오류 코드와 출력 화소를 대조한다.
  - [x] P73-02-a. `WebGLContext`와 그래픽 서비스에 셰이더·프로그램 객체, 소스와 컴파일·링크·삭제 및 로그를 연결한다. 올바른 GLSL ES와 틀린 소스·다른 소유자의 객체·삭제된 핸들을 대조한다.
  - [x] P73-02-b. `WebGLContext`와 공통 GPU 코드에서 버퍼 데이터·부분 갱신·속성 배열과 drawArrays·drawElements의 유효 범위를 검사한다. 두 방식의 삼각형 화소와 잘못된 인덱스 및 끝 경계를 비교한다.
  - [x] P73-02-c. uniform 위치와 활성 변수, 수·벡터·행렬 설정과 상태 조회를 연결한다. 재링크 전 위치 거부와 실제 변환·색상 출력을 확인한다.
- [x] P73-03. 텍스처, 렌더버퍼, 프레임버퍼, 깊이·스텐실·블렌딩, 그리기, `readPixels`와 이미지 내보내기를 연결한다. TypedArray·이미지·비디오·캔버스 입력, 정렬·반전·알파 처리, 초기화 전 화소와 교차 오리진 입력을 시험해 규격상 화소 또는 거부 결과를 확인한다.
  - [x] P73-03-a. `WebGLPixels`, `CanvasGraphics`에서 RGBA8 readPixels와 pixelStorei의 정렬 상태를 구현한다. 영역 밖 0, 패딩, 부분 뷰, 길이 부족, 색상·알파와 PNG 출력을 대조한다.
  - [x] P73-03-b. `WebGLTextures`와 GPU 코드에서 2D·큐브 텍스처 생성·바인딩, 기본 영상과 부분 갱신, 상태·밉맵을 처리한다. 초기화 전 검정, 업로드와 샘플링, TypedArray 및 이미지·캔버스·비디오의 출처·반전·알파 변환을 검사한다.
    - [x] P73-03-b1. `WebGLTextures`와 `surface.c`에 텍스처 단위, 2D·큐브 객체와 바이트 업로드를 연결한다. 정렬과 화면 표본, null 초기화, 부분 갱신과 비정상 바이트 수를 대조한다.
    - [x] P73-03-b2. 기존 `CanvasBindings.bitmapSource`에서 가져온 DOM 화소의 반전과 알파를 검증한다. 같은 출처와 교차 출처 비디오·이미지, 캔버스·ImageData로 비교한다.
  - [x] P73-03-c. 프레임버퍼와 렌더버퍼 생성·연결·상태·삭제를 구현한다. 미완성 대상 거부, 텍스처 연결, 기본 대상 복구, 깊이·스텐실 초기화와 읽기 범위를 검증한다.
    - [x] P73-03-c1. `surface.c`, `WebGLContext`에서 기본 대상의 깊이·스텐실 요청과 초기화, 크기 변경을 처리한다. `WebGLPageTest`에서 설정에 따른 비트 수, 지우기와 크기 변경 후 상태를 확인한다.
    - [x] P73-03-c2. `WebGLFramebuffers`, `WebGLPixels`, `surface.c`에서 사용자 대상과 렌더버퍼를 구현한다. 누락·크기 불일치·삭제, 별도 색상 표면의 초기화와 화면 복구, 기본 화면보다 큰 영역 읽기를 확인한다.
  - [x] P73-03-d. 깊이·스텐실·블렌딩과 색상 마스크·면 선택 등 나머지 그리기 상태와 조회를 구현한다. 겹친 도형의 앞뒤 화소, 설정 변경, 리사이즈 뒤 버퍼 및 상태를 검증한다.
    - [x] P73-03-d1. `WebGLState`, `surface.c`에서 깊이·스텐실·면 방향과 쓰기 마스크의 설정 및 조회를 구현한다. `WebGLPageTest`로 앞뒤 삼각형, 스텐실 통과·거부, 크기 변경 시 쓰기 제한 보존과 초기화를 확인한다.
    - [x] P73-03-d2. 같은 경로에서 블렌딩, 선 너비, 다각형 오프셋, 샘플과 힌트 상태를 연결한다. 색상 혼합 식과 잘못된 인수, 상태 조회와 저장을 확인한다.
- [x] P73-04. Java와 JNI 경계에서 길이·오프셋·산술 범위, 삭제된 객체와 다른 컨텍스트의 핸들을 검증한다. 범위를 벗어난 입력, 과도한 할당, 컨텍스트 손실·복원에서 지정된 오류와 이벤트를 확인한다. 확장은 검증된 항목만 노출한다.
  - [x] P73-04-a. `WebGLContext`, `CanvasGraphics`, `CanvasHost`, `WebGLContextEvent`에서 컨텍스트 손실·복원과 WEBGL_lose_context를 구현한다. 창과 전용 Worker에서 이벤트 순서, 취소 여부, 객체 무효화, 복원 후 기본 설정과 화소를 대조한다.
    - [x] P73-04-a1. 창의 실제 캔버스에서 확장 이름과 이벤트 생성, 손실 오류·복원 요청, 이전 핸들, 새 화소를 확인한다.
    - [x] P73-04-a2. `WorkerCanvasHost`에서 OffscreenCanvas의 손실·복원, 강제 크기 오류, 이벤트를 취소하지 않은 경우와 종료를 시험한다.
  - [x] P73-04-b. `WebGLPageTest`, `GraphicsTest`, `surface.c`에서 범위와 객체 소유 검사를 보강한다. 다른 컨텍스트의 객체, 삭제된 핸들, 초과 할당, 끝 경계와 직접 전달한 잘못된 명령은 상태 손상 없이 거부되어야 한다.
  - [x] P73-04-c. `WebGLPrograms`, `WebGLTextures`와 그리기 경로에서 셰이더 입력 및 샘플러 검증을 보강한다. 허용하지 않은 소스와 범위 밖 접근, 텍스처 피드백, 미완성 텍스처 사용을 점검한다.
    - [x] P73-04-c1. `WebGLPrograms`에서 제한된 GLSL ES 입력의 괄호 짝·인덱스·소스 길이와 전처리 구문을 점검한다. 동적·초과 인덱스 및 잘못된 소스의 컴파일 실패와 유효한 고정 배열을 대조한다.
    - [x] P73-04-c2. `WebGLUniforms`, `WebGLTextures`, `WebGLFramebuffers`에서 활성 샘플러와 장치 바인딩을 대조한다. 미완성·비거듭제곱 텍스처의 검정 표본, 재완성 후 원색, 피드백 거부, 잘못된 단위를 시험한다.
- [ ] P73-05. WebGL 1.0 적합성 시험과 실제 애니메이션 페이지를 실행한다. 필수 항목별 결과와 미실행·실패 사유를 기능 표에 연결하고 2D·OffscreenCanvas·모듈 부재 회귀를 통과한다. 삼각형 출력이나 API 탐지만으로 전체 지원을 표시하지 않는다.
  - [x] P73-05-a. `nativebridge/src/test`의 `WebGLConformanceTest`에서 고정 Khronos ZIP의 sdk/tests 목록과 상속한 버전 필터를 읽어 로컬 HTTP에 시험 페이지를 연다. 공식 콜백의 성공·실패·건너뜀·종료 신호를 구분하고, 신호 누락을 성공으로 집계하지 않는지 검사한다.
  - [ ] P73-05-b. WebGL 1.0.3과 고정 리비전의 추가 항목에 대해 시험별 실행 결과를 `docs/progress`에 남긴다. 문맥·상태·그리기 등 영역별 실패를 재현하고 원인별로 수정 및 재검증한다.
    - [x] P73-05-b1. `WebGLContext`, `WebGLBuffers`, `surface.c`에 버전·한도·정밀도·기본 정점 값 조회 및 변경을 추가한다. constants-and-properties, gl-getstring, gl-get-calls와 실제 정점 속성 출력으로 검증한다.
    - [x] P73-05-b2. `WebGLTextures`, `WebGLPixels`에 copyTexImage2D·copyTexSubImage2D와 미지원 압축 입력 처리를 연결한다. methods 및 경계 밖 복사·피드백·압축 오류를 확인한다.
    - [x] P73-05-b3. `WebGLConformanceTest`에서 전체 실행을 기록한다. 1.0.3과 추가 목록의 성공·실패·건너뜀·미완료 및 공통 원인을 `docs/progress`에 남긴다.
    - [x] P73-05-b4. `Xhr`와 문서 요청 처리에서 같은 출처의 동기 자료 읽기 경로를 검토하고 gl-enum-tests, gl-object-get-calls에서 시험 스크립트의 실제 실행과 문서 취소·출처 제한을 확인한다.
    - [x] P73-05-b4a. `Xhr`와 `XhrTest`에서 동일 출처 HTTP(S) GET의 동기 읽기를 기존 요청 계층으로 한정한다. 주어진 응답 본문, 상태·이벤트 순서, 잘못된 옵션 및 외부 출처 차단을 대조한다.
    - [x] P73-05-b4b. 실제 Swing 페이지에서 지연 응답 중 탐색·종료와 외부 출처 리디렉션을 확인한다. Khronos gl-enum-tests 및 gl-object-get-calls의 원본 스크립트를 재실행하고 남은 WebGL 오류를 구분한다.
    - [ ] P73-05-b5. 전체 실행에서 확인한 나머지 실패를 기능별로 분류해 하위 항목으로 세분하고 수정·재검증한다. 필수 항목을 전부 대조하기 전에는 상위 항목을 완료하지 않는다.
      - [x] P73-05-b5a. `WebGLPrograms`의 셰이더 소스에서 GL_ES 및 GL_FRAGMENT_PRECISION_HIGH 조건부 구문을 처리한다. ogles/GL/all·any·dot 원본과 잘못된 중첩 및 금지된 매크로를 대조한다.
      - [x] P73-05-b5b. 같은 클래스에서 활성 정점 속성과 행렬의 열 위치가 겹치면 링크를 거부한다. gl-bindAttribLocation-aliasing과 gl-bindAttribLocation-matrix를 다시 실행한다.
      - [x] P73-05-b5c. `WebGLBuffers`의 정점 입력 및 버퍼 오류 판정을 공식 attribs·buffers 시험과 대조한다. 비활성 속성과 삭제 이후의 포인터 및 크기 제한을 구분한다.
      - [x] P73-05-b5d. 최초 실행 표의 나머지 영역과 미완료를 항목별로 재검증한다.
        - [x] P73-05-b5d1. `WebGLPrograms`와 `WebGLShaderLoops`에서 GLSL ES 부록 A 형식 중 정수 상수 for를 검사한다. 본문 내 제어 변수 변경·불명확한 종료와 과도한 반복은 거부하고 원본 atan·acos 및 재시도 페이지에서 정상 컴파일을 확인한다.
        - [x] P73-05-b5d2. `WebGLPageTest`와 캔버스 화면 게시 경로에서 preserveDrawingBuffer가 꺼진 경우 다음 프레임의 비우기 동작을 복구한다. 화면 스냅샷과 읽기 대상의 수명을 구분해 buffer-preserve·buffer-offscreen 원본으로 검사한다.
        - [x] P73-05-b5d3. 전체 실행표에서 최초 실패·건너뜀·시간 초과를 영역별로 분리해 나머지 보완 작업을 추가한다.
        - [x] P73-05-b5d4. 동기 자료 읽기 후 드러난 객체 삭제 대기·예약 속성명·인덱스 범위 판정을 `WebGLPrograms`, `WebGLBuffers`와 원본 object-deletion-behaviour, webgl-specific, draw-elements-out-of-bounds에서 검증한다.
        - [x] P73-05-b5d5. `WebGLFramebuffers`에서 불완전한 색·스텐실·깊이 부착의 상태 코드를 판정한다. webgl-specific-stencil-settings, framebuffer 및 renderbuffers 원본을 다시 실행한다.
        - [x] P73-05-b5d6. `WebGLContext`, `CanvasSurface`와 화면 게시 경로에서 canvas·context·limits·offscreencanvas 영역의 크기 변경, 생성 한도 및 수명을 수정하고 창과 워커에서 대조한다.
          - [x] P73-05-b5d6a. `WebGLContext`에서 같은 문서가 연속으로 컨텍스트를 만들 때 기존 장치 한도 내에서 오래된 컨텍스트를 손실 처리한다. 다른 패널과 워커에 영향이 없는지, 생성·해제 후 장치 수를 확인한다.
          - [x] P73-05-b5d6b. `CanvasGraphics`와 `WebGLContext`의 크기 변경·보존·손실·복원 및 한도 관련 원본 실패를 입력별로 대조하고 보완한다.
            - [x] P73-05-b5d6b1. `WebGLPrograms`·`WebGLShaderLoops`에 정수 상수 정의와 제한된 배열 반복의 정적 전개를 추가한다. gl-min-uniforms·gl-min-textures, 과도한 크기와 재정의 입력을 검증한다.
            - [x] P73-05-b5d6b2. `WebGLContext`에서 손실 중 생성한 객체를 장치에 바인딩할 수 없도록 격리한다. context-lost와 복원 전후의 객체 검사를 대조한다.
            - [x] P73-05-b5d6b3. `CanvasSurface`, `WebGLContext`의 크기 변경 및 한도 도달 시 동작, OffscreenCanvas와 워커의 손실·전송을 대조한다. 미완료 페이지를 다시 분류한다.
              - [x] P73-05-b5d6b3a. `CanvasBindings`에서 동일 크기 재지정의 WebGL 동작과 2D 초기화를 분리해 render-after-resize-test와 2D 회귀를 검사한다.
              - [x] P73-05-b5d6b3b. `CanvasSurface`와 WebGL의 장치 할당 크기를 구분해 drawingbuffer-static-canvas-test, drawingbuffer-test의 대형 입력과 0 크기를 검증한다.
              - [x] P73-05-b5d6b3c. `WebGLBuffers`의 정점 배열 확장과 손실·복원을 창 및 OffscreenCanvas에서 점검한다. 워커 전송과 페이지 해제 관련 시험을 다시 실행하고 미해결 원인을 분리한다.
                - [x] P73-05-b5d6b3c1. `WebGLBuffers`·`WebGLContext`에서 OES_vertex_array_object의 확장 활성화, 속성 전환·인덱스 바인딩·삭제·복원 격리를 구현한다. oes-vertex-array-object, bufferData와 창·워커 원본에서 검증한다.
                - [x] P73-05-b5d6b3c2. OffscreenCanvas에서 ImageBitmap 전달과 손실 복원, 재로드·워커 해제 페이지를 다시 대조하고 남은 차이를 추적한다.
                  - [x] P73-05-b5d6b3c2a. 복원 검사에서 요구한 OES_texture_float의 장치 탐지와 입력 검증을 `surface.c`, `WebGLTextures`, `WebGLFramebuffers` 및 `WebGLContext`에 연결한다. Float32Array·DOM 입력, 선형 필터 제한, 확장 재요청과 장치 미지원 경로를 확인한다. 확장 활성 전 거부 및 장치별 탐지를 검증했다. 실물 미지원 장치 대조는 P75-04에 남긴다.
                  - [x] P73-05-b5d6b3c2b. `OffscreenBindings` 및 워커 메시지 처리에서 ImageBitmap 전송·분리와 페이지 해제 시험을 보완하고 원본 미완료 결과를 재실행한다.
                    - [x] P73-05-b5d6b3c2b1. `Messages`, `PortTransfer`, `CanvasBindings`에서 ImageBitmap의 원자적 전달과 거부를 `WorkerCanvasTest`로 검사한다.
                    - [x] P73-05-b5d6b3c2b2. `FrameSet`, `FrameContext`에서 iframe의 같은 src 재지정 시 이전 문서를 정리하고 다시 로드한다. context-release의 워커 유무 원본과 프레임 회귀를 확인한다.
                    - [x] P73-05-b5d6b3c2b3. OffscreenCanvas 원본의 연속 생성과 중첩 워커에서 전달·종료 시 장치와 스레드 소유권을 확인한다. 기존 자원 한도를 유지하며 전송 이후 미완료를 추적한다.
                      - [x] P73-05-b5d6b3c2b3d. `WebGLContext`의 손실 중 일반 명령과 WEBGL_lose_context 중복 요청의 오류를 구분한다. canvas·context·limits·offscreencanvas 원본과 창·워커의 복원 시험을 재실행한다.
                      - [x] P73-05-b5d6b3c2b3a. `CanvasBindings`, `WorkerApi`, `WebGLContext`에서 문서와 전용 워커가 한도에 도달하면 같은 소유 범위에서 오래된 장치만 회수한다. 양방향 생성, 독립 문서 보호, 종료 후 해제를 WebGLPageTest와 원본으로 확인한다.
                      - [x] P73-05-b5d6b3c2b3b. `WorkerScope`, `WorkerApi`에서 연속 생성 시 종료 가능한 워커와 메시지를 수신할 워커의 수명을 구분한다. 17번째 활성 워커는 계속 거부하고, 완료된 단발 작업의 연속 실행과 해제를 검사한다.
                      - [x] P73-05-b5d6b3c2b3c. 전용 워커의 중첩 생성과 메시지 전송, 부모 종료 시 자손 정리를 `WorkerScope`, `WorkerHandle`과 원본 페이지로 검증한다. CSP·오리진·문서별 한도는 중첩에도 적용한다.
        - [x] P73-05-b5d7. `WebGLPrograms`, `WebGLUniforms`, `WebGLShaderLoops`에서 glsl·ogles·programs·uniforms·deqp 영역을 재실행하고 실패하는 소스와 오류 판정별로 보완한다.
          - [x] P73-05-b5d7a. `WebGLContext`, `WebGLPrograms`, `WebGLUniforms`에서 자바 쪽 배열 한도와 드라이버 벡터 한도의 교집합을 공시한다. 최대 uniform 배열의 시작·끝, 범위 밖 위치, 구조체와 인접 배열의 독립성을 확인한다.
            - [x] P73-05-b5d7a1. 자바와 장치의 공통 벡터 한도, 활성 선언 길이와 구조체 배열 위치, 정점 단계 변수 첨자의 제한된 선택식을 구현하고 최대·초과·음수·인접 원소를 읽어 검증했다.
            - [x] P73-05-b5d7a2. `WebGLConformanceTest`의 진행 수로 out-of-bounds-uniform-array-access 원본의 미완료 원인을 확인한다. 원본을 수정하지 않고 재실행하며 완료 시 결과를 기록한다.
          - [x] P73-05-b5d7b. `WebGLPrograms`의 전처리에서 비활성 분기와 주석을 먼저 거르고 버전·내장 매크로·정수와 선택 조건을 처리한다. 미승인 확장과 잘못된 지시문, 원본 문자 집합·전처리 시험을 대조한다.
          - [x] P73-05-b5d7c. `WebGLShaderLoops`에서 상한이 확인되는 중첩 반복과 제어문, 정적 배열 인덱스 식을 검증한다. 생성된 본문의 작업량과 크기 제한, 수정된 제어 변수 거부를 확인한다.
          - [x] P73-05-b5d7d. `WebGLPrograms`와 링크 단계에서 활성 uniform의 단계별 용량과 한정자, 선언 및 셰이더 생성·컴파일 결과 차이를 확인한다. 나머지 glsl·ogles·deqp 입력을 분류하고 재실행한다.
            - [x] P73-05-b5d7d1. `WebGLPreprocessor`와 `WebGLPrograms`의 숫자 매크로와 단일 출력 제한을 보완한다. OGLES mat·sin·struct·build, dEQP fragdata를 다시 실행한다.
            - [x] P73-05-b5d7d2. 남은 컴파일·링크 차이를 선언 범위와 불변성, 함수·구조체, 초기화, 예약어 및 표현식별로 나누고 `WebGLPrograms`와 셰이더 검사에서 보완한다.
              - [x] P73-05-b5d7d2a. `WebGLPrograms`와 셰이더 선언 처리에서 초기화하지 않은 전역·지역 변수의 기본값과 전역 비상수 초기화를 다룬다. 선언과 참조 순서 및 실제 출력 화소를 검증한다.
              - [x] P73-05-b5d7d2b. 셰이더 단계 사이의 invariant와 정밀도, 함수 범위와 구조체 중첩·연산자를 `WebGLPrograms`의 컴파일·링크 경로에서 검사하고 원본을 대조한다.
              - [x] P73-05-b5d7d2c. `WebGLPreprocessor`와 이름·표현식 처리에서 GLSL 1.00 식별자, 함수 매크로, 인수 별칭과 상수식을 보완한다. 이름 질의와 출력·링크 결과를 대조한다.
                - [x] P73-05-b5d7d2c1. WebGLPrograms·WebGLUniforms에서 GLSL ES 1.00 사용자 식별자를 드라이버 예약어와 분리한다. 속성 바인딩·활성 이름·uniform 위치와 예약어 원본 페이지를 검증한다.
                - [x] P73-05-b5d7d2c2. WebGLPreprocessor의 함수형 매크로에서 매개변수 치환·중첩 호출·잘못된 인수와 전개 한도를 검사한다. 원본 함수와 생성자 페이지에서 실제 화소를 대조한다.
                - [x] P73-05-b5d7d2c3. WebGLShaderLoops·WebGLPrograms에서 상수 배열 크기와 비상수 첨자를 구별하고 인수 별칭과 표현식의 실행 결과를 원본과 대조한다.
                - [x] P73-05-b5d7d2c4. WebGLConformanceTest에서 프로그램 회수·깊이 수정 후 1.0.4 전체를 다시 대조한다. 이중 밑줄 이름과 단계별 한정자 판정을 Windows와 WSLg의 별도 실행으로 비교한다.
            - [x] P73-05-b5d7d3. `WebGLConformanceTest`에서 장시간 dEQP와 OGLES를 분리해 실행한다. 수신한 실패 원인과 중단 위치를 대조하고 미완료 조합을 재검증한다.
              - [x] P73-05-b5d7d3a. WebGLConformanceTest의 진행 중 보고에 최근 검사와 누적 오류를 포함해 예약어·dEQP의 중단 위치와 재현 조건을 기록한다.
              - [x] P73-05-b5d7d3b. 원본 dEQP의 functions·preprocessor·conversions_vector_combine 등의 중단과 실패를 보완하고 OGLES 및 dEQP 전체를 재검증한다.
                - [x] P73-05-b5d7d3b1. Interpreter.enter·leave에서 다른 realm의 함수·생성자 호출이 이미 끝난 작업의 시간과 단계 수를 이어 쓰는 오류를 수정한다. LimitsTest와 원본 프레임 콜백으로 독립 실행, 중첩·예외와 제한을 확인한다.
                - [x] P73-05-b5d7d3b2. 시간 한도 수정 뒤 원본 functions의 남은 함수 선언·인수 오류를 구분해 WebGLDeclarations와 링크 결과를 확인한다.
                - [x] P73-05-b5d7d3b3. dEQP의 매크로 재정의·여러 줄 주석·조건식·지시문을 WebGLPreprocessor에서 확인하고 올바른 컴파일 성공·실패를 대조한다.
                  - [x] P73-05-b5d7d3b3a. WebGLPrograms·WebGLPreprocessor에서 주석의 줄 경계와 매크로 재정의, 객체 치환의 순서와 자기 참조를 검사한다. dEQP의 유효·무효 재정의를 대조한다.
                  - [x] P73-05-b5d7d3b3b. WebGLPreprocessor의 #if·#elif에 제한된 정수식 계산을 적용한다. dEQP 단항·이항 우선순위, 단락 평가, 정의되지 않은 이름과 잘못된 지시문을 검사한다.
                  - [x] P73-05-b5d7d3b3c. 남은 지시문과 원본 전처리기 전체를 재실행하고 실패한 입력과 잔여 제약을 기록한다.
                - [x] P73-05-b5d7d3b4. 원본 OGLES와 dEQP 전 범위에서 종료 통지와 실패·건너뜀·시간 초과를 재집계해 기록한다.
        - [x] P73-05-b5d8. `WebGLTextures`, `WebGLPixels`에서 textures·reading 영역의 DOM 입력, 자료형과 복사·되읽기를 검증한다. 소스별 원본 화소와 대조한다.
          - [x] P73-05-b5d8a. OffscreenBindings·CanvasImage·WebGLTextures에서 ImageBitmap 생성 시 방향과 알파 처리 옵션을 보존한다. Worker 전송과 다섯 소스별 텍스처 시험에서 픽셀 저장 상태가 중복 적용되지 않아야 한다.
          - [x] P73-05-b5d8b. WebGLTextures·WebGLPixels의 배열과 DOM 업로드 형식, 감마·패킹·크기·큐브맵·프레임버퍼 상태를 원본과 대조한다.
            - [x] P73-05-b5d8b1. WebGLTextures에서 Uint8ClampedArray와 RGBA 4444·5551을 포함한 배열 형식별 선곱과 행 정렬을 대조한다. 원본 자료 보존과 업로드 결과를 검증한다.
            - [x] P73-05-b5d8b2. WebGLTextures·WebGLFramebuffers의 큐브맵 면별 부분 업로드와 프레임버퍼 완성 조건을 대조한다. 불완전 텍스처와 실제 피드백 루프를 구분한다.
            - [x] P73-05-b5d8b3. gl-teximage 원본으로 DOM 색상과 감마 변환을 확인하고 남은 업로드 차이를 대조한다.
          - [x] P73-05-b5d8c. 실제 SVG·비디오·두 종류의 캔버스 이미지 업로드를 원본 자료로 검증한다. 동영상 설정 및 모듈별 지원 여부와 로드 오류를 구분한다.
            - [x] P73-05-b5d8c1. WebGLConformanceTest에 선택 image 모듈을 연결한 구성으로 SVG 파일과 크기 미지정 data SVG를 확인한다. 속성 크기 변경과 WebGLTextures의 업로드 크기를 대조한다.
            - [x] P73-05-b5d8c2. WebGLConformanceTest에서 동영상 활성화 구성을 명시해 video와 ImageBitmap 비디오 원본을 확인하고 재생 여부와 건너뜀을 구분한다.
              - [x] P73-05-b5d8c2a. WebGLConformanceTest에 video 실행 설정을 추가하고 Windows 원본 21건에서 실제 재생과 입력 유형별 결과를 기록한다.
              - [x] P73-05-b5d8c2b. WebGLTextures와 동영상 프레임 수명 경로에서 직접 입력 8건의 최초 유효 프레임과 포맷별 화소를 확인한다.
              - [x] P73-05-b5d8c2c. Windows 미디어 경로의 MP4 회전과 WebM 투명도 표지를 확인하고 원본의 방향과 알파를 대조한다.
                - [x] P73-05-b5d8c2c1. Mp4File·Mp4Track에서 tkhd 직교 회전 행렬을 읽고 SystemVideoSource에서 MP4 표시 화소와 너비·높이를 확인한다. 회전 0·90·180·270도 원본을 대조한다.
                - [x] P73-05-b5d8c2c2. WebmFile에서 알파 표지와 추가 블록을 확인하고 투명 VP8의 좌우 화소 및 색 변환과 프레임 동기화를 검증한다.
                  - [x] P73-05-b5d8c2c2a. WebmFile에서 AlphaMode와 추가 블록 ID 1의 바이트 범위를 개별 표본에 연결한다. 짧은 요소와 잘못된 ID가 다른 표본에 영향을 주지 않는지 검사한다.
                  - [x] P73-05-b5d8c2c2b. 알파를 버리는 시스템 출력에서는 투명 VP8을 미지원으로 구분하고 P71 선택 정책으로 video 모듈에 전달한다. WebmVp8Video에서 독립 알파 디코더를 같은 시각으로 이동하여 원본 투명 화소와 일반 WebM 회귀를 확인한다.
            - [x] P73-05-b5d8c3. Canvas와 WebGL Canvas의 대형 업로드 원본에서 최종 완료 통지를 재검증한다.
          - [x] P73-05-b5d8d. readPixels의 범위 밖과 정렬, 형식·자료형별 결과를 원본과 대조하고 textures·reading 전 범위를 재실행한다.
            - [x] P73-05-b5d8d4. WebGLTextures·WebGLFramebuffers와 surface.c에 ES 3 기반 EXT_sRGB 형식과 연결점 조회를 추가하고 1.0의 texture-srgb-upload에서 배열·비디오 표본을 대조한다.
            - [x] P73-05-b5d8d1. WebGLPixels.read의 교차 영역만 복사하고 대상 배열의 나머지 성분과 패딩을 보존한다. 스크립트에서 음수 좌표·완전 이탈·큰 정수와 0 크기를 검사한다.
            - [x] P73-05-b5d8d2. CanvasGraphics·WebGLContext의 연속 draw에서 화면 게시를 합치고 동기 복사·보존·초기화·폐기 시점과 실제 Swing 출력을 확인한다. 원본 read-pixels-test와 many-draw-calls를 다시 실행한다.
            - [x] P73-05-b5d8d3. 전체 textures·reading 결과와 남은 차이를 기록한다.
        - [x] P73-05-b5d9. `WebGLState`, `WebGLContext`와 실행기에서 extensions·rendering·misc·more 등 나머지 페이지의 실패와 미완료를 대조한다. 전체 재실행 표를 보존하고 검증 범위를 갱신한다.
          - [x] P73-05-b5d9d. WebGLTextures의 WebGL 1 sRGB 밉맵 자동 생성 금지를 확인하고 ext-sRGB 원본과 장치별 오류를 대조한다.
          - [x] P73-05-b5d9a. WebGLBuffers의 오프셋 변환을 큰 정수·무한대·NaN과 음수로 검사하고 bufferSubDataBadArgs 원본을 재실행한다.
          - [x] P73-05-b5d9b. multisample-corruption의 대형 배열 검사와 완료 통지를 확인하고 실행 제한과 화소 불일치를 구분한다.
          - [x] P73-05-b5d9c. WebGLConformanceTest로 전체 1.0.4와 1.0.3 포함 범위를 다시 대조하고 docs/progress의 원본별 상태와 기능 표를 갱신한다.
  - [x] P73-05-c. `WebGLPageTest`에서 실제 requestAnimationFrame으로 움직이는 삼각형의 시간별 화소와 종료 시 장치 해제를 검사한다. 2D·OffscreenCanvas·워커와 브리지 부재 회귀 시험을 대조한다.

### P74. WebGL 2.0

선행 작업은 P73이다. WebGL 2.0 및 GLSL ES 3.00의 추가 기능과 1.0에서 달라진 동작을 별도 추적한다.

- [x] P74-01. 캔버스 바인딩과 모듈의 기능 조회에 `webgl2`와 `WebGL2RenderingContext`를 연결한다. 1.0만 가능한 장치에서 2.0 요청은 null이고 뒤이은 1.0 요청이 성공해야 한다. 두 버전의 객체·상수·셰이더 문법과 컨텍스트 독점 규칙을 검증한다.
  - [x] P74-01-a. WebGLContext와 CanvasBindings·OffscreenBindings에서 ES 3 장치 탐지와 분리한 인터페이스를 연결한다. 창과 Worker에서 WebGL 1/2의 독점, 메서드 수신자, 크기·버전·초기화·복원과 각각의 화소를 확인한다.
    - [x] P74-01-a1. ES 3 생성과 복원, 인터페이스별 식별과 기본 색 버퍼를 WebGLPageTest의 창과 OffscreenCanvas에서 대조한다.
    - [x] P74-01-a2. Worker 전송과 장치 부재·ES 2 전용 상황에서 실패한 2.0 요청이 캔버스를 점유하지 않는지 확인한다.
  - [x] P74-01-b. WebGLPrograms·WebGLPreprocessor의 GLSL ES 3.00 선언과 입출력, 버전 혼합, 금지 구문, 새 정수·행렬 uniform과 한도 조회를 두 버전의 링크 결과·화소로 대조한다.
    - [x] P74-01-b1a. WebGLDeclarations에서 ES 1.00 변수명으로 쓰이는 uint·mat2x3 등의 토큰과 ES 3.00 형식 초기화를 구분한다. SDK non-reserved-words 8개와 두 버전의 화소를 재검증한다.
    - [x] P74-01-b1. WebGLPreprocessor·WebGLPrograms·WebGLNames·WebGLDeclarations에 ES 3.00 버전, 예약어, 입출력과 uint 등을 분리한다. 1.00과 3.00 컴파일·혼합 링크 오류와 실제 그리기 결과를 검사한다.
    - [x] P74-01-b2. WebGLUniforms·surface.c의 부호 없는 정수와 직사각 행렬 설정·조회·범위 검사를 추가한다. 전치와 배열 오프셋, 비호환 위치, 잘못된 크기의 오류와 화소를 비교한다.
      - [x] P74-01-b2a. WebGLUniforms에서 WebGL 2의 배열 입력 범위를 검사하고 0 길이·오버플로·배열 뷰·이전 버전의 여분 인수 무시를 WebGLPageTest로 대조한다.
      - [x] P74-01-b2b. WebGLContext·WebGLUniforms·surface.c에 uniform[1-4]ui[v]와 부호 없는 값 조회를 연결한다. 최댓값·벡터·타 문맥과 화면 출력을 검증한다.
      - [x] P74-01-b2c. 같은 경로에서 직사각 행렬 여섯 가지와 전치를 처리한다. 원소 수·열 순서·형식 오류와 실제 화소를 비교한다.
    - [x] P74-01-b3. 장치의 ES 3 한도와 WebGL 2 셰이더 내장 상수 및 활성 입출력 이름·위치를 조회하고 원본 결과와 대조한다.
      - [x] P74-01-b3c. WebGLPreprocessor·WebGLPrograms·WebGLUniforms와 surface.c에서 WebGL 2의 1024자 이름과 1025자 초과 경계를 WebGL 1의 256자 경계와 구분한다. 두 버전의 attrib-location 및 uniform-location-length-limits 원본을 확인한다.
      - [x] P74-01-b3a. WebGLPrograms·WebGLContext·surface.c에서 getFragDataLocation과 활성 정점 입력을 확인한다. 명시적 위치, 미사용 출력과 링크 전 오류를 WebGLPageTest와 대조한다.
      - [x] P74-01-b3b. WebGLPreprocessor·WebGLContext와 surface.c에서 출력·입력 성분, uniform과 텍셀 오프셋 한도를 확인한다. 셰이더 결과와 getParameter 및 원본 셰이더 시험을 대조한다.
  - [x] P74-01-c. WebGL 2 전용 상수와 각 객체의 식별·삭제·손실 후 재생성, 기존 확장의 코어 승격을 시험하고 원본 context·glsl 및 1.0의 texture-srgb-upload를 대조한다.
    - [x] P74-01-c1. WebGLContext에 2.0 IDL의 상수와 32비트 무부호·음수 특수값을 등록한다. 버전별 constants-and-properties에서 생성자와 프로토타입을 검사한다.
    - [x] P74-01-c2. WebGLContext 및 surface.c의 ES 3 전용 스칼라 한도, 힌트와 래스터 상태를 설정·조회하고 gl-get-calls와 WebGLPageTest로 대조한다.
    - [x] P74-01-c3. WebGL 2로 승격된 확장, 컨텍스트·전역 객체의 이름과 프로토타입, 삭제 및 복원 뒤 무효화를 각 기능과 함께 시험한다. context, glsl과 texture-srgb-upload 원본을 대조한다.
      - [x] P74-01-c3a. WebGLContext·WebGLTextures에서 압축 텍스처 2D·3D 호출의 뷰와 픽셀 버퍼 인수를 구분한다. 확장 비활성 시 오류와 WebGL 1의 전용 메서드 미노출을 확인하고 methods-2 및 compressed-texture 원본을 대조한다.
      - [x] P74-01-c3b. WebGLPageTest에서 WebGL 2 객체의 이름·프로토타입·삭제·손실·복원과 코어 승격된 확장 미노출을 대조한다. WebGLConformanceTest에서 context, glsl, texture-srgb-upload의 두 버전 결과와 미해결 사례를 기록한다.
- [x] P74-02. 정점 배열, 인스턴스 그리기, uniform 블록, 정수 속성, 버퍼 복사와 변환 피드백을 구현한다. 복수 인스턴스의 화소와 되읽은 버퍼, 정렬 오류, 잘못된 상태 전이를 비교한다.
  - [x] P74-02-a. WebGLBuffers와 WebGLContext에서 WebGLVertexArrayObject를 코어로 제공한다. 정점·인덱스 바인딩의 전환, 삭제, 타 문맥과 복원 전 객체 거부를 OES와 대조한다.
  - [x] P74-02-b. WebGLBuffers와 surface.c에서 정수 정점 속성, 부호·정규화와 셰이더 입력 형식을 검증한다. 상수·버퍼의 화소와 형식 오류를 대조한다.
    - [x] P74-02-b3. WebGLPrograms·WebGLStage에서 명시한 정점 위치와 ES 3의 비활성 입력 충돌을 확인한다. 같은 위치의 두 입력을 링크하는 원본과 ES 1 회귀를 대조한다.
    - [x] P74-02-b4. WebGLUniforms·WebGLPrograms에서 내장 정점 ID를 일반 정점 배열과 분리한다. no-attribute-vertex-shader와 active-built-in-attribs 원본을 대조한다.
    - [x] P74-02-b1. WebGLBuffers·WebGLUniforms·WebGLPrograms와 surface.c에서 정수 상수와 정수 포인터를 제공한다. 정수 부호·활성 입력 불일치, 배열 전환 및 읽은 화소와 typed array 형식을 대조한다.
    - [x] P74-02-b2. WebGLBuffers와 surface.c에서 half float 및 압축 2/10/10/10 정점과 정규화, 크기·정렬 오류를 원본 및 자체 시험과 대조한다.
  - [x] P74-02-c. WebGLBuffers와 surface.c에 정점 제수와 인스턴스 그리기 및 범위 그리기를 추가한다. 인덱스·재시작·복수 인스턴스와 초과 접근을 시험한다.
    - [x] P74-02-c1. WebGLBuffers·WebGLContext·CanvasGraphics와 surface.c에서 인스턴스 명령·제수를 연결한다. 정점 배열별 전환, 인스턴스별 화소, 제수를 적용한 용량 검사와 0개 호출을 확인한다.
    - [x] P74-02-c2. WebGLBuffers와 surface.c에서 32비트 인덱스와 고정 재시작, drawRangeElements를 검증한다. 상한·역순·잘린 범위와 실제 출력 및 WebGL 1 회귀를 대조한다.
  - [x] P74-02-d. WebGLBuffers에서 추가 대상과 배열 구간, 버퍼 복사·조회·바인딩 제한을 처리한다. 복사 전후 바이트, 겹침, 정렬 및 삭제를 대조한다.
    - [x] P74-02-d1. WebGLBuffers의 일반 바인딩과 copyBufferSubData에서 대상별 제약, 같은 저장소의 겹침, 크기·용도·삭제와 복사 후 화면 출력을 확인한다.
    - [x] P74-02-d2. WebGLBuffers에 배열 뷰 구간과 getBufferSubData를 연결한다. 바이트 및 원소 오프셋, DataView, 길이 0, 잘린 입력의 원본 검사와 내용 보존을 대조한다.
    - [x] P74-02-d3. WebGLBuffers의 bindBufferBase·bindBufferRange와 getIndexedParameter에 균일 블록과 변환 피드백 대상의 구간·정렬·삭제 제한을 연결한다. 원본 binding 및 delete-buffer 시험을 재실행한다.
  - [x] P74-02-e. WebGLPrograms·WebGLUniforms와 장치에 uniform 블록, 색인 바인딩과 조회를 연결하고 범위 정렬·부족한 버퍼·출력을 검사한다.
    - [x] P74-02-e1. WebGLPrograms·WebGLUniforms·surface.c에서 uniform 이름·색인과 블록 멤버 메타데이터를 질의한다. 비활성 이름, 활성 변수 수, 배열 오프셋, 블록 크기와 단계 참조를 SDK와 대조한다.
    - [x] P74-02-e2. WebGLBuffers와 장치에서 블록 위치 지정과 안전한 구간 업로드를 구현한다. 할당 전·크기 부족 그리기 거부, 범위 변경, 다시 링크한 뒤 위치와 실제 화소를 확인한다.
  - [x] P74-02-f. WebGLPrograms·WebGLBuffers와 장치에서 변환 피드백 객체와 출력 변수를 연결한다. 시작·일시정지·재개·종료, 충돌과 기록된 값을 검증한다.
    - [x] P74-02-f1. WebGLPrograms·WebGLUniforms·surface.c에 출력 변수 목록과 모드 지정, 링크 뒤 크기·형식·이름 조회를 연결한다. 없는 변수와 재링크, 분리·교차 출력의 질의를 대조한다.
    - [x] P74-02-f2. WebGLBuffers·WebGLContext에서 변환 피드백 객체별 색인 구간과 상태, 기본 객체, 사용 중 프로그램·버퍼의 수명 및 충돌을 검사한다. 시작·일시정지·전환·재개·종료 순서의 상태와 오류를 대조한다.
    - [x] P74-02-f3. WebGLBuffers·surface.c에서 GPU가 기록한 구간을 회수하고 그리기별 출력량·모드·오버플로를 검사한다. 기본 객체와 복수 객체, 버퍼 부족·중첩과 되읽기를 원본 사례와 대조한다.
    - [x] P74-02-f4. P74-03-a2·d 구현 후 WebGLConformanceTest에서 simultaneous_binding, transform_feedback, get-buffer-sub-data-validity를 다시 실행해 픽셀 버퍼·질의·동기화와 함께 쓰는 경우를 대조한다.
- [x] P74-03. 3D·배열 텍스처, 저장 형식과 샘플러, 다중 출력, 멀티샘플, 프레임버퍼 복사, 질의와 동기화 객체를 구현한다. 층별 화소, 복사 범위, 완료 상태 조회와 폐기 도중 대기 해제를 확인한다.
  - [x] P74-03-a. WebGLTextures·WebGLPixels와 surface.c의 픽셀 저장·읽기·저장 형식·샘플링을 두 버전별로 확인한다.
    - [x] P74-03-a1. ES 3의 RGB8·RGBA8을 RGB·RGBA 바이트 입력과 구별한다. 삭제된 픽셀 버퍼 다음의 texImage2D, 부적합 형식 거부와 색상을 확인한다.
    - [x] P74-03-a2. PACK·UNPACK의 행 길이와 건너뜀, 오프셋과 픽셀 버퍼의 유효 범위를 전송 양쪽에서 대조한다.
      - [x] P74-03-a2a. WebGLPixels·WebGLBuffers에서 행 길이와 건너뜀 상태, readPixels 뷰·PIXEL_PACK_BUFFER 위치 및 부족한 구간을 검사한다. 정렬과 보호 바이트를 확인한다.
      - [x] P74-03-a2b. WebGLTextures에서 형식 배열 및 PIXEL_UNPACK_BUFFER의 원소·바이트 오프셋, 행 선택, 중복 바인딩과 DOM 입력 규칙을 대조한다.
    - [x] P74-03-a3. 나머지 정수·실수·깊이·sRGB 저장 형식, 비거듭제곱 크기와 밉맵을 원본 화소와 비교한다.
      - [x] P74-03-a3a. WebGLTextures·WebGLFramebuffers·surface.c에서 ES 3 비거듭제곱 크기와 밉맵, RGB8·RGBA8 렌더버퍼와 sRGB를 1.0과 구분한다. 읽기와 표본 색상을 대조한다.
        - [x] P74-03-a3a1. Khronos npot-video-sizing의 원본 MP4로 WebGLConformanceTest와 SystemVideoSource·Media Foundation 경로를 확인한다. 지원 가능한 경우 실제 영상 크기와 업로드한 텍스처 높이를 원본 SDK에서 대조한다.
      - [x] P74-03-a3b. WebGLTextures·WebGLPixels와 장치 코드에서 RED·RG·RGB·RGBA의 정규화·부호 정규화·압축 성분·실수 저장 및 입력 조합을 검증한다. 1.0 전용 확장과 ES 3 형식을 구분하고 표본을 확인한다.
        - [x] P74-03-a3b1. WebGLFormats·WebGLTextures·surface.c에서 ES 3 정규화 8비트, 16·32비트 실수와 SNORM의 입력 크기, 배열·DOM 변환과 표본을 확인한다. OES_texture_float의 1.0 전용 노출을 확인한다.
        - [x] P74-03-a3b2. WebGLFormats·WebGLTextures와 장치에서 565·4444·5551·10:10:10:2 및 압축 실수의 전송과 조합 거부를 검증한다. 원본 FBO 시험에서 정규화 저장 형식과 픽셀 값을 대조한다.
          - [x] P74-03-a3b2i. WebGLFormats·WebGLTextures·surface.c에서 압축 성분 입력과 표본 추출 및 렌더버퍼 형식을 확인한다.
          - [x] P74-03-a3b2ii. WebGLPixels·surface.c에서 RGB10_A2의 32비트 읽기와 크기 초과 오프셋을 확인한다. P74-03-a3c와 함께 read-pixels-from-fbo-test를 재검사한다.
      - [x] P74-03-a3c. 정수 입력과 출력의 부호·크기, 샘플러의 형식 및 readPixels 포맷과 버퍼 전송을 WebGLUniforms·WebGLTextures·WebGLPixels·WebGLFramebuffers와 장치에서 검증한다.
        - [x] P74-03-a3c1. WebGLFormats·WebGLTextures·WebGLFramebuffers·WebGLPixels와 surface.c에서 정수 저장·전송과 부호별 지우기 및 읽기를 구현한다. 원본 FBO의 정수 색상과 배열·픽셀 버퍼 구간을 확인한다.
        - [x] P74-03-a3c2. WebGLUniforms·WebGLTextures에서 정수 샘플러 유형과 필터, 텍스처 단위 충돌을 검사하고 샘플링 결과와 부호 변경 오류를 대조한다.
      - [x] P74-03-a3d. 깊이·스텐실 텍스처의 형식·정렬·비교 모드와 연결 제한을 WebGLTextures·WebGLFramebuffers·surface.c에서 검증한다.
        - [x] P74-03-a3d1. WebGLFormats·WebGLTextures·surface.c에 깊이·스텐실 저장과 형식 배열·빈 저장소, 비교 함수와 그림자 샘플러를 연결한다. 실제 표본과 미지원 조합을 대조한다.
        - [x] P74-03-a3d2. WebGLFramebuffers·surface.c에서 깊이·스텐실 연결, 삭제·수명과 렌더버퍼 형식을 대조한다. 깊이 검사 및 그리기 중 피드백을 확인한다.
  - [x] P74-03-b. 3D·배열 및 불변 텍스처와 샘플러의 생성·전송·복사·질의를 검증한다.
    - [x] P74-03-b1. WebGLTextures·WebGLPixels·surface.c에 3D와 2D 배열 대상, texImage3D·texSubImage3D, 행·이미지 건너뜀과 층 선택을 구현한다. tex-unpack-params 원본 3개와 층별 표본을 대조한다.
      - [x] P74-03-b1i. WebGLTextures·WebGLPixels·WebGLContext와 surface.c에서 TEXTURE_3D 및 TEXTURE_2D_ARRAY의 형식 배열·픽셀 버퍼 업로드와 층별 밉맵 검사를 연결한다. 층별 표본 및 건너뛰기, 초과 위치를 확인한다.
      - [x] P74-03-b1ii. WebGLTextures의 DOM 이미지 층별 잘라내기와 WebGLFramebuffers의 framebufferTextureLayer를 연결한다. 각 층의 실제 화소와 원본 tex-unpack-params 세 페이지를 비교한다.
    - [x] P74-03-b2. WebGLTextures와 장치에 texStorage2D·3D와 불변 단계 질의, 부분 갱신·복사 제한을 구현한다. 재할당 실패와 밉맵·층별 결과를 확인한다.
      - [x] P74-03-b2a. WebGLTextures·WebGLContext·surface.c의 texStorage2D/3D에 크기·단계 제한과 초기화, 불변 질의를 적용한다. WebGLPageTest에서 재할당과 부분 갱신·개별 층의 초기값, tex-storage-2d 및 tex-storage-and-subimage-3d 원본을 대조한다.
      - [x] P74-03-b2b. WebGLTextures·WebGLFramebuffers와 surface.c의 copyTexSubImage3D, 저장 형식이 지정된 2D 복사와 같은 저장소의 읽기·쓰기 제한을 검증한다. WebGLPageTest의 층별 복사와 immutable-tex-render-feedback 원본을 대조한다.
    - [x] P74-03-b3. WebGLContext·WebGLTextures와 장치에 샘플러의 생성·바인딩·설정·삭제를 구현하고 단위별 표본, 필터 제한, 문맥 복원 후 무효화를 확인한다.
      - [x] P74-03-b3a. WebGLSamplers·WebGLTextures·surface.c에서 샘플러 생성·삭제·소유권과 설정·필터 우선순위·복원을 대조한다.
      - [x] P74-03-b3b. 3D·배열과 깊이·비교 모드, 정수 형식과 샘플러의 조합을 원본 incompatible-texture-type-for-sampler 및 samplers 페이지에서 재검증한다.
  - [x] P74-03-c. 읽기와 그리기 바인딩 분리, 다중 색상·깊이·스텐실과 멀티샘플·복사를 확인한다.
    - [x] P74-03-c1. WebGLFramebuffers·WebGLContext·surface.c에서 READ_FRAMEBUFFER와 DRAW_FRAMEBUFFER를 분리하고 readBuffer·drawBuffers와 기본 버퍼 상태를 연결한다. 상태 질의, 삭제 후 복원과 복수 출력의 읽기를 대조한다.
      - [x] P74-03-c1a. WebGLFramebuffers·WebGLPixels와 surface.c에 읽기·쓰기 바인딩을 분리한다. 다른 두 프레임버퍼의 색상, 연결 변경·삭제 및 캔버스 합성 뒤 복원을 WebGLPageTest에서 비교한다.
      - [x] P74-03-c1b. WebGLFramebuffers·WebGLState·WebGLContext와 장치에서 색상 연결과 readBuffer·drawBuffers를 지원한다. 다중 출력 화소와 기본 버퍼의 BACK·NONE 복원 및 원본 gl-get-calls를 확인한다.
        - [x] P74-03-c1b3. WebGLPrograms·WebGLFramebuffers와 WebGLState에서 활성 출력의 빠진 셰이더 위치·중복 연결과 쓰기 금지 상태를 확인한다. draw-buffers, framebuffer-unsupported 및 framebuffer-to-texture의 원본 결과를 기록한다.
        - [x] P74-03-c1b1. WebGLFramebuffers·WebGLContext와 surface.c에서 복수 색상 연결과 drawBuffers·readBuffer를 구현한다. 두 출력의 개별 읽기, 기본 BACK·NONE, 희소 위치와 원본 gl-get-calls를 확인한다.
        - [x] P74-03-c1b2. WebGLFramebuffers에서 기본·사용자 연결의 성분, 인코딩, 유형·이름과 오류를 구분한다. framebuffer-object-attachment 및 framebuffer-test 원본을 대조한다.
    - [x] P74-03-c2. 장치와 WebGLFramebuffers에서 렌더버퍼 멀티샘플, blitFramebuffer와 무효화를 연결한다. 색·깊이·스텐실 복사와 크기·형식 제한을 검사한다.
      - [x] P74-03-c2a. WebGLFramebuffers·WebGLContext와 surface.c에 getInternalformatParameter·renderbufferStorageMultisample을 구현한다. 표본 수와 형식, 불일치·메모리 한도와 직접 읽기 금지를 검증한다.
      - [x] P74-03-c2b. WebGLFramebuffers·CanvasGraphics와 장치에 blitFramebuffer를 연결한다. 색상·깊이·스텐실·멀티샘플 복사와 겹침·크기·범위 및 framebuffer-to-texture를 원본과 비교한다.
        - [x] P74-03-c2b1. WebGLFramebuffers·CanvasGraphics와 surface.c에서 사용자 버퍼의 색상·깊이·스텐실과 기본 단일 표본 대상 복사를 확인한다. 경계 반전·형식 불일치 및 framebuffer-to-texture를 검증한다.
        - [x] P74-03-c2b2. P74-03-c3의 기본 멀티샘플 화면 구현 뒤 blitframebuffer-resolve-to-back-buffer를 포함해 원본 21개를 다시 검증한다.
      - [x] P74-03-c2c. WebGLFramebuffers와 WebGLContext에 invalidateFramebuffer·invalidateSubFramebuffer의 대상·배열·범위 검사를 구현한다. 버리기 힌트 뒤 초기화 보장과 원본 invalidate-framebuffer를 확인한다.
    - [x] P74-03-c3. CanvasGraphics·WebGLContext와 장치의 기본 버퍼에서 antialias 요청과 실제 표본 수를 확인한다. context-attributes-alpha-depth-stencil-antialias와 합성·크기 변경을 대조한다.
      - [x] P74-03-c3a. surface.c와 WebGLContext·WebGLFramebuffers에서 ES 3 기본 화면의 실제 표본 수와 별도 읽기 이미지를 연결한다. 크기 변경, 읽기·복사·합성 및 blit 대상 제한을 WebGLPageTest에서 검증한다.
      - [x] P74-03-c3b. Khronos의 context-attributes-alpha-depth-stencil-antialias와 WebGL 1·2 원본, WebGLPageTest와 GraphicsWindowTest를 다시 확인한다. WebGL 1 및 장치별 대체 동작을 기록한다.
  - [x] P74-03-d. 질의와 동기화 명령의 초기 상태, 결과, 대기 한도 및 문맥 수명과 폐기 시점을 확인한다.
    - [x] P74-03-d1. WebGLContext·WebGLQueries·surface.c에 WebGLQuery 객체, 가시성 및 변환 피드백 기본 요소 수 질의를 연결한다. 시작·종료·중복·삭제·복원과 결과의 이벤트 루프 경계를 원본 query·offscreencanvas-query에서 확인한다.
      - [x] P74-03-d1a. WebGLQueries와 surface.c에서 질의의 유형·재사용·작업 시점과 삭제·복원을 구현하고 일반 캔버스의 query 원본과 대조한다.
      - [x] P74-03-d1b. WorkerGlobals에서 전용 워커의 requestAnimationFrame·cancelAnimationFrame과 같은 프레임의 시간·취소·재예약을 확인하고 offscreencanvas-query 원본을 다시 실행한다.
    - [x] P74-03-d2. WebGLQueries·surface.c에 WebGLSync와 fenceSync·clientWaitSync·waitSync를 구현한다. 대기 한도, 작업 큐 전환 뒤 완료와 삭제·문맥 손실·폐기 및 원본 sync-webgl-specific·offscreencanvas-sync를 확인한다.
    - [x] P74-03-d3. WebGLPageTest와 WebGLConformanceTest에서 질의와 동기화·피드백·버퍼 복사를 함께 확인하고 P74-02-f4 결과를 대조한다.
- [ ] P74-04. WebGL 2.0 적합성 시험, WebGL 1.0 회귀, 창과 Worker의 실제 페이지를 실행한다. 버전별 필수 항목과 확장별 결과, 장치별 차이, 미해결 실패를 기록하고 필수 동작 검증을 마쳐야 완료한다.
  - [x] P74-04-c. WebGLConformanceTest에서 첫 진행 보고가 없었던 dEQP 44개와 중간 보고 후 대기가 만료된 입력을 다시 검사한다. 실행 한도에 따른 중단과 장시간 처리를 분리하고 원본 경로별 결과를 기록한다.
    - [x] P74-04-c1. WebGLConformanceTest로 중간 보고가 없던 44개와 진행 후 대기가 끝난 494개를 구간별로 다시 실행하고 이전 표의 인덱스와 대조한다.
    - [x] P74-04-c2. 시간 제한에 걸린 표본은 같은 시험 클래스의 로컬 진단 모드에서 실행해 스크립트 중단과 실제 비교 실패를 분리한다. 원본의 통과 수와 합산하지 않는다.
  - [x] P74-04-a. WebGLConformanceTest에서 고정 SDK 2.0.0의 공유 페이지도 webglVersion=2로 실행한다. 목록과 원본 gl-uniformmatrix4fv·gl-uniform-arrays-sub-source의 버전별 검사 결과를 대조한다.
  - [x] P74-04-b. WebGLConformanceTest로 2.0.0과 1.0.4의 전체 목록을 실행하고 창과 워커, 장치별 미완료 사례를 docs/progress에 기록한다.
    - [x] P74-04-b3. WebGLTextures와 WebGLPageTest에서 명시적으로 삭제하지 않고 참조를 잃은 텍스처의 이름·예약량 반환과 바인딩 및 프레임버퍼 보유분 보호를 검증한다. canvas_sub_rectangle의 2D·3D 부동소수점 원본에서 64 MiB 한도와 화소를 대조한다.
    - [x] P74-04-b1. WebGLConformanceTest에서 2.0.0 초기 실행의 연속 문맥 생성 실패를 같은 페이지의 새 프로세스 결과와 대조한다. SystemGraphics와 Windows 창·장치 수명, 누적 자원과 반복 해제를 점검한다.
    - [x] P74-04-b2. WebGLConformanceTest에서 동기화와 멀티샘플 적용 후 2.0.0과 1.0.4 목록을 구간별로 재실행한다. 누락·중복·실패와 환경별 결과를 docs/progress에 기록하고 차이를 분류한다.
      - [x] P74-04-b2a. WebGLPrograms·WebGLPreprocessor의 GLSL ES 3.00 줄 연결과 확장 지시문 순서를 검사하고 두 버전의 원본 전처리 시험 및 실제 셰이더 동작을 대조한다.
      - [x] P74-04-b2b. WebGLPrograms와 선언 처리에서 ES 3.00 배열 생성·암시적 크기·상수식·한정자 순서와 유효 범위를 검사하고 dEQP data의 arrays·constant_expressions·qualification_order 등 차이를 분류해 검증한다.
        - [x] P74-04-b2b1. WebGLPrograms·WebGLShaderLoops와 배열 크기 처리에서 암시적 생성자 길이, 초기화된 배열, 정수 상수식, 배열 길이와 직접 생성한 배열의 첨자를 처리한다. arrays·constant_expressions 원본 및 한도 초과를 검사한다.
        - [x] P74-04-b2b2. WebGLStage·WebGLPrograms에서 invariant를 비롯한 ES 3.00 한정자 순서와 입출력 호환을 대조하고 qualification_order 원본과 컴파일·링크 거부를 확인한다.
      - [x] P74-04-b2c. WebGLShaderLoops와 WebGLPrograms에서 ES 3.00의 for·while·do 및 조건식 범위를 안전한 실행 한도 안에서 지원하고 원본 반복문·함수·범위 시험을 대조한다.
        - [x] P74-04-b2c1. WebGLShaderLoops·WebGLPrograms에서 ES 3.00 반복문의 조건·부작용과 단일·복합 본문, break·continue·return에 공통 반복 한도를 적용한다. functions·scoping, 단락 평가와 부작용 원본을 검사한다.
        - [x] P74-04-b2c2. WebGLConformanceTest로 shaderloop_for·while·do_while 실행을 대조하고 동적 반복과 정적 전개 차이 및 잔여 실패를 검증한다.
      - [x] P74-04-b2d. WebGLTextures와 WebGLConformanceTest에서 texturestatequery 등 상태 질의와 창·워커의 입력 사례를 대조하고 오류를 수정한다.
        - [x] P74-04-b2d1. WebGLTextures에서 texParameterf 단계 반올림과 RGB8 불변 저장소의 논리 예약량을 검증하고 texturestatequery의 초기·변경 상태를 대조한다.
        - [x] P74-04-b2d2. WebGLTextures·WebGLFormats에서 크기·원본·형식 오류의 우선순위를 확인한다. tex-3d-size-limit·tex-image-with-bad-args·tex-input-validation 및 원본 차이 시험을 대조한다.
          - [x] P74-04-b2d2a. WebGLFormats·WebGLTextures의 외부 형식, 형식 조합, 버퍼 길이와 알파 복사 오류를 검증하고 원본 tex-input-validation 등과 대조한다.
          - [x] P74-04-b2d2b. WebGLConformanceTest에서 같은 출처의 실패한 unit.js 시험 본문을 진단하고 두 버전의 texImage2DHTML 회귀와 원본 이미지·캔버스 업로드를 대조한다.
        - [x] P74-04-b2d3. WebGLFramebuffers·WebGLState에서 정수 색상 버퍼 지우기와 연결 대상별 조회 오류를 검증하고 clear-func-buffer-type-match와 gl-object-get-calls를 대조한다.
        - [x] P74-04-b2d4. WebGLTextures·surface.c에서 비영 기준 단계와 부분 밉맵의 축소 필터 결과를 점검한다. tex-mipmap-levels를 장치별로 대조한다.
          - [x] P74-04-b2d4a. surface.c에서 Windows AMD ES 3의 가변 RGBA8 부분 밉 체인을 읽기 전용 임시 프레임버퍼로 0단계부터 복사하고 장치 객체와 연결을 복구한다. 네 대상 빌드를 확인한다.
          - [x] P74-04-b2d4b. WebGLTextures와 WebGLPageTest에서 유효한 비영 기준 단계에만 보정을 선택하고 복사 후 필터·원본·읽기 연결을 검증한다. 두 x64와 SDK 원본을 대조한다.
        - [x] P74-04-b2d5. WebGLPrograms·WebGLDeclarations에서 ES 3의 삼항·순차 연산자 제약과 벡터·행렬 첨자를 검사한다. forbidden-operators·sequence-operator-returns-non-constant·vector-dynamic-indexing을 대조한다.
          - [x] P74-04-b2d5a. WebGLPrograms에서 ES 3.00 삼항 및 순차 연산 결과의 배열·구조체·void 제약과 상수식 문맥을 확인한다. forbidden-operators·sequence-operator-returns-non-constant와 허용 입력을 대조한다.
          - [x] P74-04-b2d5b. WebGLPrograms·WebGLArraySizes에서 벡터·행렬의 동적 첨자를 검사하고 경계를 제한한다. vector-dynamic-indexing의 읽기·쓰기·중첩 사례 및 배열 범위 회귀를 대조한다.
      - [x] P74-04-b2e. WebGLConformanceTest에서 변경 후 전체 실행 결과를 구간별로 합산하고 dEQP 기능별 실패와 시간 초과를 분리한다. docs/progress에 장치와 재실행 별도 결과를 기록한다.
        - [x] P74-04-b2e1. WebGLConformanceTest와 PageRuntime에서 프레임의 작업 한도와 전체 페이지 대기를 구분하고 uninitialized-test-2 및 긴 공통 시험을 측정한다. 제품 기본 한도를 유지한다.
        - [x] P74-04-b2e2. WebGLConformanceTest·WebGLPrograms에서 deqp/data의 15개 원본을 전체 재실행하고 각 셰이더 판정과 기본 glsl3 입력을 대조한다.
        - [x] P74-04-b2e3. WebGLConformanceTest에서 기능별 dEQP의 상태 조회·버퍼·그리기·셰이더·텍스처 등 장시간 대표 입력을 다시 실행한다. 기본·진단·실제 오류를 나눠 기록한다.
          - [x] P74-04-b2e3a. WebGLState·WebGLFramebuffers·WebGLContext에서 블렌드 인자와 내부 형식별 샘플 수를 대조한다. integerstatequery와 internalformatquery 원본을 검증한다.
          - [x] P74-04-b2e3b. WebGLFramebuffers·WebGLQueries에서 drawBuffers·무효화·연결 조회 및 동기화 대기 인수를 검증한다. negativebufferapi·negativefragmentapi·negativestateapi와 공통 회귀를 실행한다.
          - [x] P74-04-b2e3c. WebGLTextures·WebGLBuffers에서 크기·형식 오류와 미완성 프레임버퍼의 인덱스 그리기 검사를 대조한다. negativetextureapi와 negativevertexarrayapi를 재실행한다.
          - [x] P74-04-b2e3d. WebGLConformanceTest로 장시간 대표 사례와 상태 조회 잔여 실패를 분류하고 실제 렌더링 오류와 시간·단계 초과를 구분한다.
            - [x] P74-04-b2e3d1. WebGLBuffers와 WebGLPageTest에서 반복 그리기 버퍼의 생존과 해제, 64MiB 예약을 대조한다. SDK sync의 이전 단계 GL 오류 및 해제 후 재할당을 확인한다.
            - [x] P74-04-b2e3d2. WebGLArraySizes·WebGLPrograms와 원본 shaderindexing에서 varying·uniform·지역 배열과 행렬의 동적 읽기와 쓰기를 구분하여 실행하고 경계 회귀를 검사한다.
              - [x] P74-04-b2e3d2a. WebGLArraySizes·WebGLVectorIndices에서 선언 길이가 명확한 일반 배열의 정수 변수 첨자만 보정한다. 샘플러 거부·버퍼 경계와 배열·함수 원본 회귀를 확인한다.
              - [x] P74-04-b2e3d2b. WebGLConformanceTest에서 shaderindexing의 varying·uniform·tmp·vec4·mat 원본 장시간 실행을 대조하고 컴파일 오류와 시간 초과를 구별한다.
            - [x] P74-04-b2e3d3. WebGLConformanceTest의 장시간 draw·텍스처·버퍼·transformfeedback 대표 입력에서 실패를 재실행해 완료·제한·남은 오류를 기록한다.
              - [x] P74-04-b2e3d3a. WebGLPrograms와 WebGLPageTest에서 프로그램·셰이더 2,048개 할당과 해제를 시험한다. 수거된 객체의 드라이버 이름을 정리하고 공유 셰이더의 마지막 연결과 사용 중인 프로그램을 보존한다.
              - [x] P74-04-b2e3d3b. WebGLConformanceTest의 uniformapi/value_assigned.html에서 중첩 구조체 배열의 화소와 객체 생성 실패를 분리하고 WebGLUniforms와 WebGLPrograms의 실제 오류를 회귀 검증한다.
              - [x] P74-04-b2e3d3c. WebGLConformanceTest에서 draw·텍스처·버퍼 복사·행렬 곱셈·transformfeedback의 장시간 실행을 정리하고 제한과 실패를 구별한다.
              - [x] P74-04-b2e3d3d. WebGLTextures와 WebGLPageTest에서 실수 깊이 자료의 범위 밖 값과 원본 배열 보존을 확인한다. textureshadow 2D 최근접 밉맵의 less와 less_or_equal을 재시험한다.
                - [x] P74-04-b2e3d3d1. WebGLTextures에서 음수와 1보다 큰 실수 깊이 자료를 제한한다. WebGLPageTest에서 전체·부분·픽셀 버퍼 전송 뒤 값과 원본을 확인한다.
                - [x] P74-04-b2e3d3d2. WebGLConformanceTest의 최근접 밉맵 깊이 비교에서 그림자 참조값, 오차와 한도 중단을 분리하고 x64에서 재현 가능한 입력을 검증한다.
              - [x] P74-04-b2e3d3e. WebGLConformanceTest에서 conformance2 전체 재실행 중 renderbuffers/framebuffer-test와 canvas_sub_rectangle의 오류를 분리한다. 잘못된 조회 인수와 실수 텍스처의 메모리 한도를 검증한다.
        - [x] P74-04-b2e4. docs/progress에서 WebGL 1.0.4 전수와 2.0.0 구간별 목록의 누락·중복 및 재시험 상태를 추적하고 실기 결과와 남은 오류를 구분한다.
          - [x] P74-04-b2e4a. WebGL 1.0.4의 971개 원본을 기존 목록과 대조해 전체·재시험 상태와 간헐 실패를 docs/progress에 남긴다.
          - [x] P74-04-b2e4b. WebGL 2.0.0 초기 전수와 구간별 재실행, 선택 시험을 2,669개 원본 경로와 대조해 docs/progress에 남긴다.
            - [x] P74-04-b2e4b1. WebGL 2의 첫 전수 로그에서 SDK 인덱스별 경로·상태·완료 보고를 확인하고 문맥 자원 문제를 포함한 초기 통계를 docs/progress에 분리한다.
            - [x] P74-04-b2e4b2. 초기 2,669개 경로와 구간별 후속 로그, 장시간 재실행·선택 회귀를 대조해 docs/progress 표와 기능 표에 반영한다.
            - [x] P74-04-b2e4b3. WebGLConformanceTest에서 WSLg의 2.0.0 문맥·셰이더·균일 변수·깊이 및 Windows 미해결 사례를 대조한다. 두 장치의 원본 결과와 제한을 구분해 기록한다.
              - [x] P74-04-b2e4b3a. WebGLPrograms에서 textureOffset 계열의 상수 오프셋을 장치 범위와 대조한다. WebGLPageTest에서 상·하한과 한 칸 밖 입력의 컴파일 결과를 비교한다.
              - [x] P74-04-b2e4b3b. WebGLShaderLoops와 WebGLPageTest에서 단락 연산을 포함한 반복문의 부수 효과와 실제 화소를 확인한다. loops-with-side-effects의 Windows와 Linux 차이를 재시험한다.
              - [x] P74-04-b2e4b3c. WebGLTextures와 WebGLPageTest의 정규화 깊이 비교에서 범위 밖 참조값과 스텐실을 확인한다. WSLg의 depth24_stencil8 원본 차이를 분리한다.
                - [x] P74-04-b2e4b3c1. surface.c의 D3D12 경로에서 스텐실 값이 깊이에 섞이는 업로드를 보완하고 WebGLPageTest로 깊이와 스텐실, 부분 갱신 및 상태 복원을 대조한다.
                - [x] P74-04-b2e4b3c2. WebGLConformanceTest에서 두 x64 장치의 원본 2D 그림자 비교 결과와 시간 제한을 기록한다.
            - [x] P74-04-b2e4b4. WebGLArraySizes와 WebGLPageTest로 구조체 배열 및 중첩 필드의 동적 첨자를 각 배열의 실제 길이에 맞춰 검사한다. 읽기·쓰기와 원본 shaderstruct, shaderbuiltinvar 결과를 대조한다.

### P75. 데스크톱 설정, 선택 배포와 통합 검증

설정 개발의 선행 작업은 P31, P63-02, P68이다. 배포는 P56·P64의 기존 선택 구성을 유지한다. 최종 완료에는 P68~P74가 필요하다.

- [x] P75-01. `Settings`, `SettingsStore`, `SettingsDialog`와 `BrowserTab`에 독립적인 nativebridge 사용 설정을 추가한다. 기본은 사용 가능할 때 켜짐으로 계획한다. 최초 실행, 끈 뒤 재시작, JAR 제거·재설치, 기존 설정 파일을 시험한다. 끈 상태에서는 가용성 조회도 DLL·SO를 로드하지 않고 기존 `media.videoPlayback` 값은 보존한다.
  - [x] P75-01-a. `Settings`, `SettingsStoreTest`에서 구버전 파일, 비디오 설정 두 값과 독립 브리지 설정을 저장·재시작해 대조한다.
  - [x] P75-01-b. `SettingsDialog`, `BrowserTab`과 설정 창 시험에서 설정 취소·저장과 탭의 독립 설정을 확인한다. 모듈 유무와 브리지 비활성 시 로딩 여부를 확인한다.
- [x] P75-02. 사용 중 설정 변경을 기존 탭, 새 탭, iframe과 팝업에 적용한다. 이미 재생 중인 영상과 WebGL 컨텍스트는 P68-01의 수명 계약에 따라 전환한다. 두 설정의 네 조합에서 기존 `video` 사용 여부, 3D 요청 결과, 설정 보존과 재활성화를 실제 설정 창에서 확인한다.
  - [x] P75-02-a. SettingsTest에서 실제 설정 대화 상자로 두 값을 바꾸고 기존 탭·새 탭·iframe·열린 팝업의 새 WebGL 및 H.264·VP8 기능 판정과 설정 저장을 네 조합으로 확인한다.
  - [x] P75-02-b. 같은 탭에서 브리지와 비디오를 끈 뒤 기존 WebGL 화소와 재생 중인 MP4의 시간·탐색을 검사하고, 다시 켠 뒤 새 컨텍스트와 재생이 가능한지 확인한다.
- [x] P75-03. `desktopapp/pom.xml`, `src/assembly/dist.xml`, `dist.bat`·`dist.sh`에 선택 배포를 연결한다. 기본 및 모듈 포함 Windows zip·Linux tar.gz를 풀어 JAR 내용, 라이브러리 고지, 디코더 미동봉, 런처와 모듈 제거 후 실행을 확인한다.
  - [x] P75-03-a. `desktopapp/pom.xml`, `dist.xml`, `dist.bat`·`dist.sh`에서 기본 및 선택 빌드를 생성한다. 선택한 경우에만 lib에 독립 JAR 한 개가 있어야 한다.
  - [x] P75-03-b. 두 압축 형식을 풀어 네 내장 파일, 고지, 실행 스크립트와 JAR 제거 후 smoke를 대조하고 `docs/progress/dist.md`에 실제 환경을 기록한다.
- [ ] P75-04. Windows x64·ARM64, Linux x64·ARM64 각각에서 JVM, GPU·드라이버, 시스템 코덱과 모듈 조합을 기록한다. 실제 가속 화소, WebGL 두 버전, H.264·H.265 영상·음성, 기존 WebM, 설정 끄기, 로딩 실패와 종료를 대조한다. 교차 컴파일과 실기 결과를 구분한다. Java 코드는 JDK 6으로 빌드하고 JRE 6 회귀를 유지한다. ARM64 등에서 다른 JVM을 사용한 결과는 별도로 적고 JRE 6 미검증을 통과로 처리하지 않는다.
- [ ] P75-05. 기본·선택 구성의 Maven 전체 회귀, `tools/sourcecheck`, 예제 smoke와 실제 Swing 창 검증을 마친다. README 두 언어, 구조·계약·기능 표, 배포 안내와 진행 기록에 지원 조합, 제한, 설정 방법과 재현 명령을 남긴다. 네 대상의 필수 실기 결과와 P68~P75 미완료 항목을 대조한 뒤 전체 완료 여부를 판정한다.
  - [x] P75-05-a. 기본 구성의 JRE 6 회귀에서 중단된 `CombiningMarks.advance`와 `isLost`의 결합 문자 너비 판정을 보완한다. Windows 6u45에서 결합 문자열을 배치 엔진에 전달하지 않고 너비와 화소를 유지하는지 `CombiningMarksTest`로 확인한다.
  - [x] P75-05-b. 기본 및 선택 모듈 전체 회귀·예제와 검사 결과를 대조하고 실제 지원 범위와 설정을 양쪽 안내서에 반영한다.
    - [x] P75-05-b1. README.md·README.ko.md와 desktopapp 안내에 독립 빌드·설정·선택 배포와 네 대상의 확인 범위를 명시하고 실제 API·스크립트와 대조한다.
    - [x] P75-05-b2. 기본 Maven 전체 회귀와 별도 nativebridge 빌드, 예제 실행·선택 설치와 미설치 동작, sourcecheck 및 Swing 창 결과를 변경 뒤 재검증해 기록한다.
      - [x] P75-05-b2a. 루트 mvn install 전 모듈과 독립 nativebridge clean install을 대조한다. JRE 6 회귀와 생성 JAR의 검사 결과를 기록한다.
      - [x] P75-05-b2b. 나머지 제품 변경 뒤 전체 회귀와 패키징, 창과 예제 smoke, 선택 조합과 sourcecheck를 재검증한다.
        - [x] P75-05-b2b1. 루트 Maven 전체 설치와 nativebridge 단독 clean install의 최종 회귀 수와 제외 항목을 대조한다. JAR에 들어 있는 네 장치 라이브러리의 경로·검증값을 확인한다.
        - [x] P75-05-b2b2. SwingWebPanel·WebGLPageTest와 데스크톱 설정·창에서 두 x64 환경의 GPU 사용·거부·실기 화소, 영상 및 네 모듈 조합을 재검증한다.
        - [x] P75-05-b2b3. desktopapp 배포 스크립트의 기본·선택 결과 및 예제와 브리지 제거 후 실행을 확인하고, tools/sourcecheck와 git diff 검사 후 docs/progress에 기록한다.

### P76. 라이브러리 클래스의 상속 범위 검토

선행 조건: 각 대상의 기존 구현. P69~P75의 실기 검증과 독립적으로 진행한다. `desktopapp` 전체를 제외하고 Java 클래스 선언의 `final`만 검토한다. 생성자 접근 범위와 메서드·필드·상수·지역 변수·매개변수의 수식어는 유지한다.

- [x] P76-01. 공개 생성자가 있고 하위 클래스에서 기본 구현의 일부를 재사용할 수 있는 23개 클래스의 상속을 허용한다. 호출자가 하위 클래스의 인스턴스를 직접 만들거나 기존 인터페이스로 전달한다. 입력은 기존 `public final class` 선언, 기대 결과는 같은 이름과 접근 범위의 `public class`이다. 표의 각 클래스명에 해당하는 모듈의 `src/main/java` 파일에서 선언만 바꾸고 JDK 6 컴파일과 선언 비교로 확인한다.

| 기능 | 모듈과 클래스 | 재정의할 수 있는 동작 |
| --- | --- | --- |
| 페이지 로딩 | browser의 `DefaultPageLoader`, `ParsingPageLoader` | `PageLoader`로 전달해 원문을 처리하거나 파싱 전후의 동작을 추가한다. 기본 문서 처리와 취소 정리는 `super.load`에 맡긴다. |
| DOM과 CSS | browser의 `HtmlMarkupSupport`, `CssSelectorEngine`, `SimpleElementState`, `HtmlPresentationalHints` | 문서의 마크업 처리, 선택자 조회, 요소 상태 판정과 HTML 속성 스타일을 각각 바꾼다. |
| 배치와 그리기 | browser의 `CssStyleSource`, `ImageReplacedResolver` | 스타일 조회와 대체 콘텐츠 결정을 바꿔 렌더러에 전달한다. |
| 스크립트와 소리 | engine의 `JsScriptEngineFactory`, browser의 `JavaSoundOutputFactory`, `SystemOutputFactory` | 스크립트 엔진 팩토리의 메타데이터와 미디어·Web Audio의 출력 생성을 재정의한다. |
| 이미지 | browser의 `BmpDecoder`, `GifDecoder`, `JpegDecoder`, `PngDecoder`와 image의 `IcoDecoder`, `AvifDecoder`, `JpegXlDecoder`, `JpegXrDecoder`, `SvgDecoder`, `WebpDecoder` | 형식 판별과 디코딩을 선택적으로 재사용한다. `ImageDecoders.register`는 기존 등록 순서를 따르므로 같은 형식의 기본 구현이 먼저 선택될 수 있다. |
| 비디오와 PDF | video의 `WebmVideoProvider`, pdf의 `SwingPdfProvider` | 지원 형식 판정, 트랙 열기 또는 문서 열기를 제공자별로 재정의한다. PDF 글꼴 파일을 지정하면 기본 구현은 새 기본 제공자를 반환한다. |

- [x] P76-02. 나머지 클래스는 이번 변경에서 `final`을 유지한다. 입력은 값 객체·수명 관리·내부 구현과 교체 경로가 없는 클래스다. 아래 근거를 확인하고 P76-01 목록 밖의 선언 변경이 0건이면 완료한다.
  - `StorageEntry`의 동등성·해시, `PageSnapshot`의 생성 경로, `FetchLimits`의 일관된 제한값처럼 호출자가 의존하는 값과 상태를 보호한다. 세션, 취소, 스레드, 캐시, 자원 소유권, DOM 트리와 JS 실행 상태, 보안 정책, 암호·TLS, 네이티브 자원은 기존 인터페이스와 보호 메서드로 확장한다.
  - `NetworkPageLoader`는 `ParsingPageLoader.loadSource`에서 패키지 전용 4인자 경로를 사용하므로 공개 `load(request)` 재정의로는 기본 경로를 바꿀 수 없다. 최상위 문서에는 `ParsingPageLoader.load`를 재정의하거나 `PageLoader`를 구현한다. 프레임 원문 로딩은 별도 경로다.
  - 비공개 생성자·정적 전용 클래스, 패키지 내부 구현, 중첩·지역 클래스, 예제·도구·시험 전용 클래스는 외부 상속 용도가 없어 유지한다. 새 후보는 호출자가 하위 객체를 전달하는 위치와 실제로 호출되는 메서드를 확인한 뒤 추가한다.
- [x] P76-03. `ParsingPageLoaderTest`에서 하위 로더를 세션에 전달하고 일반 텍스트를 HTML 제목으로 감싸서 원문 단계와 파싱 단계의 재정의, 기본 DOM 제목과 세션 제목의 차이를 함께 확인한다. JRE 6에서 관련 모듈 회귀 시험과 `git diff --cached --check`를 통과하면 완료한다.
- [x] P76-04. P76-01~03의 선언 목록, 검증 결과와 미확인 범위를 `docs/PROGRESS.md`에 기록하고 완료한다.
- [x] P76-05. 23개 클래스의 선언 변경과 로더 시험을 포함해 JDK 6으로 루트 전체 `mvn -B -o install`과 별도 `nativebridge`의 `mvn -B -o verify`를 실행한다. 두 빌드가 성공하고 회귀 시험 실패와 WebAssembly WPT 예상 밖 실패가 0건이면 건너뛴 항목과 추가 검증 결과를 `docs/PROGRESS.md`에 기록하고 커밋한다.

## 중간 실행 목표와 다음 작업 선택

| 실행 목표 | 필요한 단계 | 확인해야 하는 동작 | 완료 판정의 범위 |
| --- | --- | --- | --- |
| 빈 Swing 컴포넌트 | P00~P03 | 생성, JScrollPane, 빈 페이지, 기본 설정과 상태 조회 | 컴포넌트 골격 |
| 정적 HTML 페이지 | P04~P09 및 P11의 링크 처리 | HTTP/클래스패스, 자체 파싱·표시, 링크, 원문과 이력 | 실제 구현한 HTML/CSS 기능 |
| 자체 JavaScript 1차 기반(ES2015) | P11~P15 및 필요한 선행 단계 | ES2015 실행, DOM 변경, 입력/이벤트, 원문 보존 | 실제 검증한 ES2015·DOM 기능 |
| 저장소·미디어 통합 | P16~P19 | 저장소 공유·분리, MIME, 이미지/오디오, 캐시와 새로고침 | 대상 표에서 검증한 기능 |
| Maven 빌드 | P23 | JDK 6 대상 Maven 빌드·시험·패키징, 기존 회귀 결과 유지 | 빌드 구조 |
| 콘솔 이벤트·Web Audio | P24~P25 | 콘솔 리스너 통지, 오디오 그래프 렌더링과 출력 | 실제 검증한 추가 기능 |
| 독립 JavaScript 엔진 | P26 | 엔진 단독 실행, `javax.script` 사용, 브라우저 동작 유지 | 엔진 분리와 JSR 223 |
| ES2016~ES2022 핵심 확장 | P28-01~P28-05 | ES2016~ES2022 문법·실행 의미·BigInt·내장 객체 | 실제 검증한 ES2022 핵심 기능 |
| **ES2026 완성 및 이전 ES 호환** | **P29** | **ES2023~ES2026 전체 문법·내장 객체·이진 데이터·JSON 모듈, ES2016~ES2022 잔여 항목, ES1~ES5.1 및 Annex B 하위 호환** | **실제 검증한 ES2026 및 이전 판본 호환** |
| 웹 API 보강·성능·게임 구동 | P28-06~P28-09 | 부족한 웹 API, ES2026 엔진 기준 대규모 스크립트 성능 목표, NetstormJava 메인 메뉴 구동 | 실제 검증한 웹 API·성능·게임 구동 |
| Java↔스크립트 메시지 | P27 | Java가 보낸 `message` 이벤트 수신, `window.opener`/`event.source`로 Java에 전송·응답, ES2026 값 변환과 오리진 검사 | 실제 검증한 호스트 메시지 기능 |
| 최상위 창 닫기 허용 | P30 | `setRootWindowClosingEnabled`의 기본값·설정 시 `window.close()` 처리, 프레임·오리진 제한, 취소와 `System.exit(0)` 종료 | 실제 검증한 창 닫기 설정 |
| 데스크톱 웹 브라우저 | P31 | `desktopapp`의 제목·주소 표시줄, 탐색 버튼, 탭, 북마크, 메뉴, 설정(홈·기본 글꼴), 상태 표시줄, 인쇄, 새 탭·새 창·팝업(opener 제어, 기본 차단, 열 위치 설정), JRE 6 `java -jar` 실행 | 실제 검증한 데스크톱 앱과 추가한 SwingWebPanel 기능 |
| Java 6·7 TLS 1.3·1.2 | P32 | 자체 구현 TLS 1.3·1.2 모듈의 시험 벡터·상호 운용·인증서 검증(Mozilla CA 목록), SwingWebPanel의 선택적 로딩 메서드, desktopapp의 Java 6·7 탐지와 실제 HTTPS 사이트 연결 | 실제 검증한 TLS 1.3·1.2 모듈과 연결 경로 |
| TLS 1.3 양자내성암호 | P33 | JRE 6·7의 하이브리드 키 교환과 ML-DSA 서버 인증, 독립 TLS 구현과 상호 운용 | P33에서 구현·검증한 TLS 클라이언트 기능 |
| 선택형 CPU 비디오 재생 | P34 | Java 6에서 모듈을 선택 사용해 AV1·VP9 재생과 미지원 표시를 확인 | 실제 검증한 코덱·컨테이너·재생 경로 |
| 공개 CSP 설정과 데스크톱 보안 탭 | P36 | CSP 설정·조회·복원, 스크립트 실행 차단과 다중 허용 목록, 데스크톱 설정 저장 | Java 및 데스크톱 앱 사용 경로 |
| 운영체제 파일 드래그 앤 드롭 | P37 | 파일 입력란에서 선택·제출, 웹페이지의 파일 드롭 영역 | Swing 컴포넌트와 데스크톱 앱의 파일 받기 |
| 대용량 파일 업로드와 읽기 한도 설정 | P38 | 4 MiB 초과 최초 POST, multipart 스트리밍, 공개 한도 설정, 데스크톱 설정 저장 | Java 6에서 검증한 업로드와 파일 읽기 정책 |
| 데스크톱 배포판 | P56 | Windows zip·Linux tar.gz 생성, 실행 스크립트의 PATH·`JAVA_HOME` 탐색과 Java 설치 안내 | 두 배포판과 실행 스크립트 |
| HTML이 아닌 콘텐츠의 화면 내 표시 | P57~P58 | 텍스트·오디오·비디오를 최상위·프레임·팝업에 표시, 컨트롤러, 다운로드·소스 보기 컨텍스트 메뉴 | 실제 검증한 형식과 표시 위치 |
| 플레이어 컴포넌트 | P59, P62 | 오디오·비디오·PDF 컴포넌트를 브라우저 없이 사용 | 공개 컴포넌트 클래스 |
| 개발자 도구 | P60 | 메서드와 F12로 열고 닫기, Sources 찾기, Console, Network | 중단점을 제외한 세 탭 |
| PDF 뷰어 | P61~P62 | 선택 모듈의 PDF 해석·그리기, 도구 모음, 다운로드·인쇄 | 선택 PDF 모듈과 표시 경로 |
| HTML5test 대조 | P63 | 컴포넌트·데스크톱 앱의 HTML5test에서 P63 범위의 항목을 검증하고 WebAssembly는 P65에서 확인 | 사이트 감지와 각 규격의 실제 동작 |
| 선택형 이미지·오디오 모듈 | P64 | 기본 형식 지원, 선택 형식의 활성화·대체 표시, 비디오 모듈과의 독립 조합, 데스크톱 배포 | 모듈 분리와 실제 검증한 형식·실행 경로 |
| 선택형 WebAssembly 모듈 (마지막 작업) | P65 | 공식 Core·JS·웹 API 시험, 실제 페이지 실행, 모듈 유무에 따른 API 노출과 기존 브라우저 기능 | 검증한 WebAssembly 판본과 선택 배포 |
| JavaScript 엔진 실행 성능 향상 | P66 | 벤치마크와 실제 페이지의 전후 수치, 최적화를 켠 설정과 끈 설정의 시험 결과 일치, 기존 회귀 결과 유지 | 기능 변경 없이 측정으로 확인한 속도와 메모리 |
| private 저장소 결함 수정과 캔버스 성능 향상 | P67 | 여러 페이지의 동시 private 필드 사용과 수거, 캔버스 화소 일치와 전후 수치, 캔버스만 바뀐 프레임의 재사용, 일정한 프레임 간격 | 결함 수정과 측정으로 확인한 캔버스·프레임 처리 |
| 선택형 시스템 비디오 | P68~P71 | OS별 H.264·H.265, 중복 형식 우선순위, CPU 비디오와 WebRTC 유지 | 실제 지원하는 시스템·코덱·트랙 조합 |
| GPU 가속 캔버스 | P68, P72~P74 | WebGL 1.0·2.0 적합성, Swing 합성, GPU 부재와 컨텍스트 손실 | 실측한 장치·버전·확장 |
| nativebridge 선택 배포 | P68~P75 | 네 대상의 DLL·SO 내장, 설정 끄기, JAR 유무와 장애 시 기존 동작 | 플랫폼별 실기와 배포판 검증 |
| 요구사항 전체 완료 | P00~P75의 적용 범위 | 표준 기능 표(HTML5/CSS3/ES2026/이전 호환), JRE 6 실제 실행과 모든 공개 API, 선택 미디어·PDF·WebAssembly·nativebridge 모듈 | 상단 목표 전체, 후속 목표와 명시적 예외 |

다음 AI가 작업을 시작할 때는 실행 목표만 보고 앞 단계를 생략하지 않는다. 예를 들어 `P15-12`가 미완료이고 P15의 이전 항목이 끝났다면, 새 기능을 더하기 전에 통합 페이지의 오류 원인을 확인한다. 파서 문제인지 실행기 문제인지 DOM 연결 문제인지 입력/그리기 문제인지 분리된 검증으로 확인하고, 수정 후 해당 계층과 통합 사례를 다시 검증한다.

`docs/PROGRESS.md`에는 다음 형태로 기록한다. 아래 예시 값은 개발 완료 근거가 아니다.

```text
현재 작업 번호: P00-01
완료한 내용: 아직 구현 작업을 시작하지 않음
변경 파일: 실제 변경한 파일을 기록
검증 결과: 실제 실행한 명령, 환경, 성공/실패와 확인하지 못한 내용을 기록
미해결 사항: 실패 입력, 기대 결과, 실제 결과, 원인과 필요한 작업을 기록
다음 작업 번호: 선행 조건이 충족된 첫 미완료 번호를 기록
```
