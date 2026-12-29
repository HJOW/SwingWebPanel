# SwingWebPanel 공개 API 계약

작성: 2026-11-16 (P01-01 ~ P01-19). 구현은 이 계약을 따르며, 계약을 바꿀 때는 이 문서와 `FEATURE_MATRIX.md` 를 함께 갱신한다.
검증 사례 ID(`C-xxx`)는 `browser/src/test/java`의 사례 이름과 1:1로 연결한다.

## 1. 클래스와 스레드 계약 (P01-01, P01-03, P01-04)

```java
package org.duckdns.hjow.swingwebpanel;
public class SwingWebPanel extends javax.swing.JPanel implements javax.swing.Scrollable { ... }
```

- 호출자는 `new JScrollPane(panel)` 로 감싼다. 컴포넌트 내부에 별도의 스크롤 창을 만들지 않는다.
- 렌더링 부품과 페이지 상태는 `core`/`render` 의 별도 클래스가 담당하며 `SwingWebPanel` 은 얇은 위임 계층이다.
- **모든 공개 메서드는 EDT 와 일반 스레드에서 호출할 수 있다.** 입력 검증은 호출 스레드에서 즉시 수행한다(오류는 호출자에게 예외로 전달).
  화면 상태 변경은 EDT 에 요청한다. 네트워크와 긴 파싱/스크립트 실행은 EDT 를 막지 않는다.
- 조회 메서드는 마지막 **확정** 상태의 복사본 또는 불변 값을 반환한다. 반환된 컬렉션을 수정해도 내부 상태에 영향이 없다.
- 반환형: 이동/콘텐츠 설정 메서드는 `void`, URL/원문/상태/쿠키/User-Agent 조회는 `String`, 진행률은 `int`,
  이력은 `java.util.Vector<String>`, 헤더는 `java.util.Map<String,String>`, 저장소는 `java.util.Collection<org.duckdns.hjow.swingwebpanel.storage.StorageEntry>`.
- `StorageEntry`: `getOrigin()`, `getKey()`, `getValue()` 를 가진 읽기 전용 불변 객체.

## 2. 메서드 요약표

| 메서드 | 입력 | 반환 | 예외 | 요약 |
| --- | --- | --- | --- | --- |
| `setUserAgent(String)` | User-Agent 추가 문자열 | void | IAE(null/CR·LF), ISE(폐기) | 이후 탐색부터 적용 |
| `getUserAgent()` | - | String | - | 추가 문자열. 기본값은 빈 문자열 |
| `setPage(String)` | 절대 URL | void | IAE, ISE | 비동기 이동 |
| `getPage()` | - | String | - | 확정된 현재 URL |
| `setJavascriptEnabled(boolean)` | - | void | ISE | 다음 콘텐츠 설정/이동/새로고침부터 효과 |
| `back()`/`back(int)` | n ≥ 1 | void | ISE | 이력 뒤로 |
| `forward()`/`forward(int)` | n ≥ 1 | void | ISE | 이력 앞으로 |
| `getHistories()` | - | `Vector<String>` | - | 이력 URL 복사본 |
| `refresh()`/`refresh(boolean)` | force | void | ISE | 새로고침 |
| `getContent()` | - | String | - | 수신 원문 |
| `setContent(String,String)` | 원문, MIME | void | IAE, ISE | `about:text` |
| `getStatusText()` | - | String | - | 상태바 메시지 |
| `getProgress()` | - | int | - | 0~100, 불확정 -1 |
| `addHyperlinkListener`/`removeHyperlinkListener` | 리스너 | void | IAE(null) | Swing 규칙 |
| `removeHyperlinkEvents()` | - | void | - | 모든 하이퍼링크 리스너 제거 |
| `addConsoleListener`/`removeConsoleListener`/`getConsoleListeners()` | 리스너 | void / 배열 | IAE(null), ISE(폐기, 등록만) | 콘솔 출력 통지(확장, 5.20) |
| `postMessage(Object[,String])`, `addWebMessageListener`/`removeWebMessageListener`/`getWebMessageListeners()` | 메시지와 대상 오리진, 리스너 | void / 배열 | IAE, ISE | Java 호스트와 페이지 스크립트 간 `message` 통신(5.22, C-MESSAGE-1~8) |
| `setRootWindowClosingEnabled(boolean)`/`isRootWindowClosingEnabled()` | 허용 여부 | void / boolean | ISE(폐기, 변경만) | 본 창의 `window.close()` 허용(확장, 5.23). 허용하면 기본 동작은 `System.exit(0)` |
| `isFullscreen()`, `exitFullscreen()`, `protected fullscreenChanged(boolean)` | - / 전체 화면 여부 | boolean / void | ISE(폐기, `exitFullscreen`) | 페이지의 전체 화면 조회·끝내기·통지(확장, 5.46) |
| `isPointerLocked()` | - | boolean | - | 현재 페이지의 컴포넌트 영역 포인터 잠금 여부(5.47) |
| `setNotificationsEnabled(boolean)`, `isNotificationsEnabled()`, `protected showNotification(NotificationRequest)` | 허용 여부 / 알림 요청 | void / boolean / void | ISE(폐기, 변경만) | Notifications API의 호스트 권한과 Swing 표시 확장점(5.48) |
| `new SwingWebPanel(CookieJar)`, `getCookieJar()`, `clearCookies()`, `CookieJar` | 공유 쿠키 저장소 | - / `CookieJar` / void | IAE(null 저장소), ISE(폐기, `clearCookies`) | 컴포넌트 사이의 쿠키 공유와 쿠키 삭제(확장, 5.24) |
| `copy()`, `cut()`, `paste()`, `selectAll()` | - | void | ISE(폐기) | 호스트의 편집 명령(확장, 5.26) |
| `setDefaultFontFamily(String,String)`/`getDefaultFontFamily(String)`, `setDefaultFontSize(int)`/`getDefaultFontSize()`, `setDefaultMonospaceFontSize(int)`/`getDefaultMonospaceFontSize()` | 종류와 패밀리, 크기 | void / String / int | IAE, ISE(폐기, 변경만) | 컴포넌트별 기본 글꼴(확장, 5.27) |
| `createPrintout(PageFormat, boolean, PrintoutListener)`, `PagePrintout`, `PrintoutListener`, 보호 메서드 `printRequested()` | 용지, 배경 인쇄 여부, 리스너 | void | IAE(null), ISE(폐기) | 인쇄용 쪽 만들기와 `window.print()` 확장 지점(확장, 5.30) |
| `find(String, boolean, boolean)`, `clearFind()`, `getFindResult()`, `FindResult` | 검색어, 대소문자 구분, 방향 | void / `FindResult` | IAE(null 글), ISE(폐기, `find`·`clearFind`) | 페이지 안 찾기(확장, 5.29) |
| `setPopupBlockingEnabled(boolean)`/`isPopupBlockingEnabled()`, `disposeKeepingStorage()`, `WindowRequest`, `PopupSeed`, 보호 메서드 `createPopupPanel`·`canOpenPopupWindows`·`openPopupWindow`·`openNewWindow`·`popupBlocked`·`closeOpenedWindow` | 차단 여부, 창 요청 | void / boolean | ISE(폐기, 변경만) | 페이지가 여는 창(팝업)과 팝업 차단(확장, 5.28) |
| `isTls13ModuleAvailable()`, `setTls13ModuleEnabled(boolean)`, `isTls13ModuleEnabled()` | 사용 여부(설정 시) | boolean / void / boolean | ISE(모듈 초기화 실패, 폐기 후 변경) | 선택 TLS 1.3·1.2 모듈(확장, 5.31) |
| `clean()` | - | void | ISE | 빈 페이지 + 캐시/저장소 삭제 |
| `dispose()` | - | void | - | 반복 호출 안전 |
| `addHeaders(Map<String,String>)` | 헤더 | void | IAE | 덮어쓰기 |
| `getHeaders()` | - | `Map<String,String>` | - | 복사본(UA 제외) |
| `getCookies()` | - | String | - | `name=value; ...` |
| `getLocalStorage()`/`getSessionStorage()` | - | `Collection<StorageEntry>` | - | 복사본 |

IAE = `IllegalArgumentException`, ISE = `IllegalStateException`.
부가 메서드(요구 목록 밖, 편의 확장): `getTitle()`, `getHistoryIndex()`, `getMimeType()`, `isJavascriptEnabled()`, `stop()`.
`stop()` 은 진행 중 로딩을 취소한다. `getTitle()` 은 살아 있는 문서의 제목을 따른다(5.25). 이 확장은 필수 메서드의 동작을 바꾸지 않는다.

## 3. 생성 직후 초기 상태 (P01-02)

| 항목 | 값 |
| --- | --- |
| `getPage()` | `about:blank` |
| `getContent()` | `""` (빈 문자열) |
| `getHistories()` | `["about:blank"]` (원소 1개), `getHistoryIndex()` = 0 |
| `getUserAgent()` | 빈 문자열 |
| `getHeaders()` | 빈 맵 |
| `getCookies()` | `""` |
| JavaScript | **활성**(`true`). 사용자 문서에도 기록한다 |
| `isRootWindowClosingEnabled()` | `false`(본 창의 `window.close()` 는 무시한다, 5.23) |
| 기본 글꼴(5.27) | 패밀리 네 종류 모두 `""`(내장 글꼴), `getDefaultFontSize()` = 16, `getDefaultMonospaceFontSize()` = 0 |
| `isFullscreen()` | `false`(전체 화면이 아니다, 5.46) |
| `isNotificationsEnabled()` | `false`(호스트가 명시적으로 허용하기 전에는 알림 거부, 5.48) |
| `isPopupBlockingEnabled()` | `true`(사용자의 조작 없이 부른 `window.open` 은 차단한다, 5.28) |
| `getFindResult()` | `FindResult.NONE`(찾는 글 없음, 5.29) |
| `isTls13ModuleEnabled()` | `false`(기본 JRE TLS, 5.31) |
| `getProgress()` | 100 |
| `getStatusText()` | `""` |
| `getLocalStorage()`/`getSessionStorage()` | 빈 컬렉션(저장된 것이 없을 때) |

## 4. 속성 변경 통지 (P03-06)

`PropertyChangeListener` 로 `"page"`(String), `"statusText"`(String), `"progress"`(Integer), `"title"`(String), `"rootWindowClosingEnabled"`(Boolean, 5.23), `"defaultFonts"`(String, 5.27), `"popupBlockingEnabled"`(Boolean, 5.28), `"findResult"`(`FindResult`, 5.29), `"fullscreen"`(Boolean, 5.46), `"notificationsEnabled"`(Boolean, 5.48)을 EDT 에서 통지한다.
값이 실제로 달라졌을 때만 통지한다. `"title"` 은 새 페이지가 확정될 때와, 스크립트가 문서의 제목을 바꿀 때 통지한다(5.25).
`"tls13ModuleEnabled"`(Boolean, `PROPERTY_TLS13_MODULE_ENABLED`)도 값이 바뀔 때 EDT에 게시한다(5.31).

## 5. 메서드별 상세

### 5.1 setUserAgent / getUserAgent (C-UA-*)

- 전체 헤더는 `swingwebpanel/<메이저>.<마이너> (<운영체제 정보>)`로 시작한다. Maven 버전이 `0.5.0`인 Windows x64에서는 `swingwebpanel/0.5 (Windows NT 10.0; Win64; x64)`다. 버전 정보가 없으면 `0.0`을 쓴다.
- `setUserAgent`에는 앞부분 뒤에 붙일 추가값만 전달한다. 앞뒤 공백을 잘라내고, 값이 남으면 공백 하나와 함께 붙인다. 빈 문자열과 공백만 있는 값은 추가값을 지운다. `null`·CR·LF는 `IllegalArgumentException`으로 거부한다. `getUserAgent()`는 추가값만 반환한다.
- 문서와 하위 리소스 요청은 탐색을 시작할 때 확보한 전체 헤더를 공유한다. 워커와 팝업에도 전체 값을 전달하고 `navigator.userAgent`는 이 값을, `navigator.appVersion`은 첫 슬래시 다음부터, `navigator.platform`은 `Win32`·`Linux x86_64`·`MacIntel` 등 플랫폼 값을 반환한다.
- Windows에서는 순수 Java로 시스템 라이브러리의 PE 버전 리소스에서 NT 버전을 읽는다. 읽을 수 없으면 JVM의 `os.version`을 사용한다. 플랫폼 이름과 아키텍처에는 JVM 값을 사용한다.
- `addHeaders` 로는 변경할 수 없다(5.15).

### 5.2 setPage(String url) (C-PAGE-*) (P01-05, P01-12, P01-13)

- **비동기**이다. 호출은 즉시 반환하고 이동 요청 번호를 올린다. 이전 진행 중 요청은 취소하고 늦게 도착한 완료는 폐기한다.
- 허용 입력:
  - `http://`, `https://`, `ftp://` (대소문자 무관한 스킴). FTP 는 익명 접속만 한다.
  - `classpath://경로` : 클래스패스 루트 기준 리소스. 스킴 뒤 전체가 경로이며 선행 `/` 는 무시한다(`classpath://a/b.html` = `a/b.html`).
  - `file:` 주소는 OS의 로컬 파일을 연다. Java에서는 `new File(path).toURI().toASCIIString()`으로 주소를 만들 수 있다.
  - `blob:` 주소는 이 컴포넌트에서 생성한 객체 URL을 연다. 해제했거나 등록되지 않은 객체의 이동은 오류 페이지를 표시한다.
    공백과 퍼센트 인코딩(`%20`)을 정규화하고, `..`/`.` 세그먼트는 정규화하되 루트 위로 나갈 수 없다. 클래스 로더의 스트림으로만 읽는다(파일 경로 변환 없음).
  - `about:blank` : 빈 페이지.
- `setPage("about:text")` 는 거부한다(`IllegalArgumentException`). `about:text` 는 `setContent` 로 만들어진 상태를 가리키는 내부 값이다.
- 거부 대상(`IllegalArgumentException`): `null`, 빈 문자열, 공백뿐인 문자열, 제어 문자 포함, 스킴이 없는 상대 URL, 파싱할 수 없는 URL.
- **구문은 올바르지만 허용되지 않는 스킴**(`jar`, `mailto`, `javascript`, `data`, `ws` 등)은 서버에 연결하지 않고 "지원하지 않는 주소" **오류 페이지로 확정**한다(이력에 기록, 상태 코드 표시 400).
- 네트워크 실패(DNS, 연결, 제한 시간, TLS)와 HTTP 4xx/5xx, FTP 실패, 클래스패스 누락은 오류 페이지로 확정한다(예외 아님).
- 로딩 중 `getPage()`/`getContent()`/`getHistories()` 는 **이전 확정 페이지**를 반환한다. 새 페이지가 확정되면 URL/원문/문서/이력 위치를 한 번에 교체한다.
- 프래그먼트만 다른 같은 문서 이동(`setPage(현재 주소 + "#조각")` 포함)은 문서를 다시 받지 않고 스크롤만 이동하며, 이력에 항목을 추가하고 `hashchange` 를 발생시킨다. 이때 이전 페이지의 언로드 이벤트는 없다. 현재 주소와 완전히 같은 주소는 별도 항목으로 다시 읽는다(WEBAPI-B 가 구현을 이 계약에 맞췄다: `PageLifecycleIntegrationTest`).
- 상대 URL 해석: `<base>` 가 있으면 그 기준, 없으면 문서 URL 기준. `about:text`/`about:blank` 문서에서 `<base>` 없는 상대 주소는 해석 실패로 처리한다.

### 5.3 getPage() (C-PAGE-GET-*)

확정된 현재 URL. 리디렉션되었으면 최종 URL, `setContent` 로 채웠으면 `about:text`, 빈 페이지는 `about:blank`.
프래그먼트가 있으면 포함한다.

### 5.4 setJavascriptEnabled(boolean) (C-JS-*) (P15-10)

- 기본값 `true`. `false` 로 바꾸면 현재 페이지의 script/인라인 핸들러/타이머/후속 script 실행을 중지한다.
  HTML/CSS/링크/기본 폼 기능과 CSS 자체 애니메이션은 계속 동작한다.
- `true` 로 되돌려도 이미 중단된 페이지의 script 는 자동 재실행하지 않는다. **다음 `setContent`/`setPage`/새로고침부터** 정상 실행한다.
- 호스트가 관리하는 페이지에서 초기화에 10초 이상 필요한 경우 `protected long getScriptTaskTimeLimitMillis(String url)`을 재정의할 수 있다. 로더 스레드에서 최상위 문서의 최종 URL로 한 번 호출한다. 0 이하이면 기본 10초를 사용한다. 이 문서의 Worker와 AudioWorklet은 문서의 시간 한도를 사용하고, 하위 프레임은 기본값을 사용한다. 단계 제한과 이동·폐기 취소도 적용한다.

### 5.5 back / forward (C-HIST-*) (P01-07, P01-08)

- `back()` = `back(1)`, `forward()` = `forward(1)`.
- `n <= 0` 이거나 **정확히 n 칸을 이동할 수 없으면 아무 동작도 하지 않는다**. 가능한 범위로 n 을 보정하지 않는다.
- 이동은 새 이력 항목을 추가하지 않으며 현재 위치만 옮긴다. 이동 후의 로딩은 비동기이고 `setPage` 와 같은 확정 규칙을 따른다.
- 이력 항목은 URL, 원문, MIME, 기준 주소를 함께 보관해 복원한다(`about:text` 도 원문으로 복원). 일반 URL 은 캐시 정책을 따르며 캐시가 없으면 다시 요청한다.

### 5.6 이력 규칙 (P01-07)

- 기록 대상: 확정된 **주 문서** 이동(`setPage`, 링크, 폼, 스크립트 이동, `setContent`). 리디렉션은 **최종 URL 한 건**, 하위 리소스 요청은 이력에서 제외한다.
- 뒤로 간 뒤 새 이동을 하면 앞쪽(forward) 이력을 삭제한다.
- 연속된 동일 URL 이동도 별도 항목으로 보관한다(프래그먼트 이동 포함).
- 새로고침(`refresh`)과 `back`/`forward` 는 항목을 추가하지 않는다.
- 오류 페이지로 확정된 이동도 이력에 기록한다. 오류 페이지에서 새로고침하면 같은 URL 을 다시 요청한다.
- `history.pushState` 는 요청 없이 새 항목(URL 과 직렬화한 상태)을 추가하고 앞쪽 항목을 지우며, `replaceState` 는 현재 항목을 바꾼다(P20-07). 이 항목들도 `getHistories()` 에 URL 로 보이고 뒤/앞 이동이 `popstate` 와 `hashchange` 를 보낸다. 폼 POST 는 pushState 항목에서 잊는다(HTML5 2014 5.5.2).

### 5.7 getHistories() (C-HIST-GET-*)

전체 이력 URL 의 복사본 `Vector<String>`. 마지막 원소가 최신. `setContent` 항목은 `about:text`.
반환 컬렉션 수정은 내부 상태에 영향이 없다. `getHistoryIndex()`(확장)는 현재 위치(0 기반).

### 5.8 refresh / refresh(boolean force) (C-REFRESH-*) (P01-09)

- `refresh()` = `refresh(false)`: 현재 원문/리소스의 캐시 정책을 따른다(조건부 요청 포함).
- `refresh(true)`: 주 문서와 그 이동에서 요청하는 **하위 리소스의 캐시를 우회**한다. 이 컴포넌트의 이동 요청에만 적용하며 다른 컴포넌트의 캐시를 삭제하지 않는다.
- `about:text` 는 저장한 원문/MIME 으로 다시 구성한다. `about:blank` 는 빈 상태를 유지한다.
- 새로고침은 이력 항목을 추가하지 않는다.
- **폼 제출(POST)이 만든 페이지의 정책(P19-07)**: 응답한 페이지는 제출(`core.PostData`: 콘텐츠 타입, 본문 4 MiB 까지, 폼이 있던 페이지의 주소)을 이력 항목과 함께 기억한다.
  - P38-01부터 4 MiB는 이력에 보관하는 본문의 한도로만 적용한다. 큰 폼의 첫 요청도 원래 메서드와 전체 본문을 보내며, 응답이 이력에 들어가면 콘텐츠 타입과 참조 주소를 보관한다.
  - P38-02부터 일반 HTML 폼의 multipart 전송은 파일 스냅샷을 연결로 순차 복사한다. 307/308은 같은 본문을 다시 보낼 수 있다. Java에서 `FormSubmission.getBody()`로 바이트 배열을 요청하면 전체 본문을 읽는다.
  - 이력 이동(`back`/`forward`)은 **폼을 다시 보내지 않고** 항목에 저장한 수신 원문으로 페이지를 다시 만든다(`getContent()` 도 그 원문). 하위 리소스는 일반 규칙으로 가져온다.
  - `refresh()`/`refresh(true)` 는 자동으로 다시 보내지 않고 `protected boolean SwingWebPanel.confirmResubmit(String url)`(기본: EDT 의 확인 대화상자, 헤드리스는 아니오)에 묻는다. 예이면 같은 본문으로 다시 보내고 응답이 **현재 이력 항목을 교체**한다(항목 추가 없음). 아니오이거나 확인기가 없으면 아무것도 보내지 않고 상태 메시지만 바뀐다. 본문이 4 MiB 를 넘어 보관하지 않았으면 다시 보낼 수 없다.
  - 리디렉션(301/302/303)을 거친 응답은 GET 으로 바뀌므로 일반 페이지이며 새로고침에 묻지 않는다.
  - POST 의 응답이 파일 저장 대상(첨부, 보여 줄 수 없는 형식)이면 첫 응답은 버리고 같은 확인을 거친 뒤 같은 본문으로 다시 요청해 저장한다(`DownloadRequest` 가 본문을 가진다). 확인기가 없거나 아니오이면 저장하지 않는다.
- **폼 제출의 이동(P11-06)**: `GET` 폼은 쿼리가 붙은 주소로의 일반 이동(이력 항목 추가), `POST` 폼은 http/https 주소에만 가능하다(그 밖의 스킴은 무시하고 상태 메시지). 링크와 같은 이동 정책이 적용된다(허용 스킴만, 네트워크 페이지에서 클래스패스로는 가지 않음). `target` 은 쓰지 않는다(브라우징 문맥이 하나). JRE 6 의 `HttpURLConnection` 이 `Origin` 헤더를 보낼 수 없으므로 POST 에 `Origin` 헤더가 없다(P20-08-c).


### 5.9 getContent() (C-CONTENT-*) (P01-06)

- 문자셋으로 디코딩한 **수신 원문**을 그대로 반환한다. DOM 변경(스크립트), Markdown 의 HTML 변환, 오류 페이지의 표시용 DOM 으로 값을 바꾸지 않는다.
- `setContent` 로 채운 경우 입력 문자열을 그대로 반환한다.
- HTTP 오류 응답(404/500 등) 본문이 있으면 그 원문을 유지한다. 본문이 없거나 내부에서 생성한 오류 페이지, FTP 디렉터리 목록은 **내부 생성 문서의 원문**을 반환한다.
- `about:blank` 은 `""`.
- 로딩 중에는 이전 확정 페이지의 원문.

### 5.10 setContent(String content, String contentType) (C-SETCONTENT-*) (P01-17)

- `content == null` → `IllegalArgumentException`. 빈 문자열은 허용(빈 문서).
- `contentType == null` → `IllegalArgumentException`. MIME 은 매개변수(`; charset=...`)를 분리하고 **타입 부분을 대소문자 무관**하게 비교한다.
- 지원 MIME: `text/html`, `text/plain`, `text/markdown`, `application/xhtml+xml`. 그 외는 `IllegalArgumentException`(다운로드 대상이 아니다).
- 확정되면 `getPage()` = `about:text`, `getContent()` = 입력 원문, 이력에 항목을 추가한다(원문과 MIME 보관).
- `setContent` 도 비동기 확정 규칙을 따른다(요청 번호 증가, 이전 진행 중 작업 취소). 입력은 호출 시점의 문자열 값을 사용한다.

### 5.11 getStatusText / getProgress (C-STATUS-*) (P01-19)

| 상황 | 상태 메시지(예) | 진행률 |
| --- | --- | --- |
| 초기/완료 | `""` 또는 완료 메시지 | 100 |
| 이동 시작 | `Loading <URL>` | 0 |
| 본문 수신 중, 전체 크기를 모름 | `Loading <URL>` | -1 |
| 본문 수신 중, 크기를 앎 | 상동 | 0~50 (수신 비율) |
| 파싱/하위 리소스 | `Loading resources (n/m)` | 50~95 |
| 문서와 필수 하위 작업의 성공/실패 정리 완료 | `Done` | 100 |
| 오류 페이지 확정 | `Error: ...` 요약 | 100 |

- '연결 성공'만으로 100 을 반환하지 않는다. 하위 리소스 하나의 실패가 로딩 완료를 영원히 막지 않는다(실패를 완료로 센다).
- 진행률은 요청 번호에 속한다. 취소된 요청의 진행률은 반영하지 않는다.
- 상태 메시지에는 링크 위에 마우스를 올렸을 때의 URL 도 표시한다(링크 진입 시 `href`, 이탈 시 복원).

### 5.12 하이퍼링크 리스너 (C-LINK-*) (P01-17, P11-03, P11-04)

- `addHyperlinkListener(null)`/`removeHyperlinkListener(null)` → `IllegalArgumentException`.
- 등록은 Swing 의 일반 동작과 같다: 같은 리스너를 두 번 등록하면 두 번 통지하고, 제거는 한 번에 하나씩 제거한다. 등록하지 않은 리스너 제거는 무시한다.
- 통지: `HyperlinkEvent.EventType.ENTERED/EXITED/ACTIVATED`. EDT 에서 호출한다.
- 기본 포인터 링크 활성화는 문서 큐의 DOM click, EDT의 Swing ACTIVATED 통지, 취소되지 않은 기본 이동 순서다. DOM이 기본 동작을 취소해도 호스트는 ACTIVATED를 관찰할 수 있다.
  DOM 또는 Swing 리스너가 직접 이동/clean/dispose를 요청했으면 이전 링크의 기본 이동은 추가하지 않는다. href는 DOM 전달 후의 값을 사용한다.
  classpath 등 Java URL 처리기가 없는 특수 주소는 null URL과 전체 주소 설명을 전달한다. 금지 스키마도 호스트에 통지하지만 기본 이동은 하지 않는다.
  네트워크 문서의 링크로 애플리케이션 classpath에 진입하는 것도 차단한다. 호스트의 직접 setPage(classpath 주소)는 허용된다.
- `removeHyperlinkEvents()` : 이 객체에 `addHyperlinkListener` 로 등록된 모든 리스너를 제거한다. **브라우저 자체의 링크 이동은 계속 작동한다**(사용자 통지와 내부 이동 처리를 분리).

### 5.13 clean() (C-CLEAN-*) (P01-15)

- 진행 중 작업(요청, 스크립트, 타이머, 미디어, 다운로드 팝업과 다운로드)을 취소하고 `about:blank` 로 전환, **이력을 `about:blank` 하나로 초기화**한다.
- 이 컴포넌트의 모든 **캐시**와 **sessionStorage**, 그리고 **프로세스 공용 localStorage 전체**를 비운다.
- **유지**: User-Agent, 추가 헤더, **쿠키**, JavaScript 설정, 본 창 닫기 허용 설정(5.23), 기본 글꼴(5.27), 팝업 차단 설정(5.28), 선택 TLS 설정(5.31), 사용자 리스너(하이퍼링크·콘솔·웹 메시지 포함). 대기 중인 웹 메시지는 비운다. 예약된 창 닫기(5.23)는 취소한다.
- 공유 localStorage 삭제는 같은 JVM 의 **다른 컴포넌트에도 영향**을 준다(그 컴포넌트의 이후 조회가 빈 값을 반환하고, 같은 오리진의 문서에는 storage 이벤트가 전달된다). 이 영향은 사용자 문서에 명시한다.
- 완료된 다운로드 파일은 지우지 않는다. 이미 폐기된 컴포넌트에서의 호출은 `IllegalStateException`.

### 5.14 dispose() (C-DISPOSE-*) (P01-16)

- 한 번만 자원을 해제한다. **반복 호출은 안전**하게 끝난다(예외 없음).
- `clean()` 과 같은 정리 후, 이 객체에 등록된 모든 사용자 리스너와 자체 생성 이벤트 연결, 타이머, 작업, 미디어, 하위 프레임을 제거한다.
- 폐기 후 **변경 메서드**(`setPage`, `setContent`, `back`, `forward`, `refresh`, `setUserAgent`, `addHeaders`, `setJavascriptEnabled`, `setRootWindowClosingEnabled`, 기본 글꼴 설정(5.27), `setPopupBlockingEnabled`(5.28), `setTls13ModuleEnabled`(5.31), `clean`, `postMessage`, 리스너 등록)는 `IllegalStateException`.
  **조회 메서드**는 마지막 빈 상태를 반환한다: `getPage()`=`about:blank`, `getContent()`=`""`, `getHistories()`=`[about:blank]`, `getStatusText()`=`""`, `getProgress()`=100,
  `getHeaders()`=빈 맵, `getCookies()`=`""`, 저장소 조회=빈 컬렉션, `getUserAgent()`=마지막으로 설정한 값, `isRootWindowClosingEnabled()`=마지막으로 설정한 값.
- `disposeKeepingStorage()`(5.28)는 프로세스 공용 localStorage 를 남기는 것만 다르다. 이 컴포넌트가 연 팝업 창은 폐기하지 않는다(기본 팝업 대화 상자는 소유자 창과 함께 닫힌다).
- 제거 대상 표:

| 대상 | dispose 시 | 구분 방법 |
| --- | --- | --- |
| `addHyperlinkListener` 로 등록한 리스너 | 제거 | 내부 목록 |
| `addConsoleListener` 로 등록한 리스너와 전달을 기다리던 콘솔 메시지 | 제거(이후 메시지는 무시) | 내부 목록(`ConsoleDispatcher`) |
| `addWebMessageListener`로 등록한 리스너와 대기 메시지 | 제거 | 내부 목록(`WebMessageDispatcher`) |
| `addPropertyChangeListener` 로 등록한 리스너 | 제거 | `getPropertyChangeListeners()` 중 내부 것 제외 |
| `addMouseListener`/`MouseMotion`/`MouseWheel`/`Key`/`Focus`/`Component`/`Hierarchy`/`InputMethod` 등 사용자가 등록한 AWT 리스너 | 제거 | `getXListeners()` 중 **내부 위임 리스너 집합에 없는 것** |
| 컴포넌트 자신이 등록한 내부 리스너(크기 변경 감시 등) | 제거(자체 정리) | 내부 집합(`internalListeners`) |
| Swing/AWT 클래스가 가진 리스너(UI 위임 계층의 필수 연결) | **유지**(Swing 소유, 사용자 객체를 붙잡지 않음) | 리스너 클래스 이름이 `javax.swing.`, `java.awt.`, `sun.`, `com.sun.` 으로 시작 |
| 타이머/작업/네트워크/오디오 라인/하위 프레임/다운로드 팝업 | 해제 | 수명 토큰 |

### 5.15 addHeaders / getHeaders (C-HEADERS-*) (P01-10)

- `addHeaders(null)` → `IllegalArgumentException`. 맵의 **키/값이 `null` 이거나 `String` 이 아닌 경우**, 키/값에 `CR`/`LF`, 빈 키 → `IllegalArgumentException`(부분 적용 없이 전체 거부).
- 헤더 이름은 **대소문자를 구분하지 않고** 기존 값을 덮어쓴다. 덮어쓸 때 이름은 마지막 입력의 표기를 유지한다. 이미 추가된 다른 헤더는 삭제하지 않는다.
- 어떤 대소문자의 `User-Agent` 도 받지 않고 **조용히 무시**한다. `getHeaders()` 결과에서도 제외한다.
- 요청에는 주 문서/이미지/오디오/CSS/스크립트/다운로드에 동일하게 적용한다. 브라우저가 반드시 관리하는 헤더(`Host`, `Content-Length`, `Cookie` 등)는 요청 계층이 최종 결정한다.
- `getHeaders()` 는 복사본 `Map<String,String>`(삽입 순서 유지).

### 5.16 getCookies() (C-COOKIE-*) (P01-11)

- 쿠키 저장소는 기본적으로 **컴포넌트별**이다(호스트가 `CookieJar` 를 넘겨 여러 컴포넌트가 공유하게 할 수 있다, 5.24). `name=value; name=value` 형식으로 이 저장소의 **만료되지 않은 쿠키 전부**(도메인과 무관)를 반환한다.
- 정렬: 도메인 → 경로 → 이름 순. 같은 이름의 쿠키도 도메인/경로가 다르면 모두 포함한다.
- 비어 있으면 `""`. JavaScript `document.cookie` 는 현재 URL 에 적용되는 쿠키만 반환하고 `HttpOnly` 쿠키는 숨긴다.

### 5.17 getLocalStorage / getSessionStorage (C-STORAGE-*) (P01-14)

- sessionStorage: 컴포넌트별, 오리진별. localStorage: **같은 JVM 프로세스의 컴포넌트가 공유**하되 오리진별로 분리.
- Java 조회 메서드는 각 저장소의 **모든 오리진 항목**을 복사하여 `Collection<StorageEntry>` 로 반환한다(오리진, 키 순). 웹 스크립트에는 현재 오리진 영역만 노출한다.
- 내부 주소의 오리진: `classpath://` 문서는 오리진 `classpath://`(같은 JVM 의 모든 classpath 문서가 공유), `about:text`/`about:blank` 는 불투명 오리진으로 저장소를 사용할 수 없다(`SecurityError`, `localStorage` 접근 시 예외).

### 5.18 확장 메서드: 페이지 확대와 복사 훅 (P11-08, 확장이며 AGENTS.md 의 공개 메서드 목록은 그대로)

- `public double getZoom()`: 페이지 확대 배율(기본 1.0, 범위 0.25~5.0). 어느 스레드에서나 호출할 수 있고 마지막으로 요청한 값을 반환한다. 폐기 뒤에도 마지막 값을 반환한다.
- `public void setZoom(double)`: 범위 밖은 끝값으로 자른다. NaN/무한/0 이하이면 `IllegalArgumentException`, 폐기 뒤에는 `IllegalStateException`. EDT 에서 적용하고(다른 스레드의 호출은 큐에 들어감) 속성 변경 `PROPERTY_ZOOM`("zoom", Double)을 EDT 에서 알린다. 레이아웃은 `폭/배율`, `높이/배율` 의 CSS 뷰포트로 다시 하며(미디어 질의와 `innerWidth` 가 이 값을 본다) 그리기·히트 테스트·스크롤 크기·선택 강조·폼 컨트롤 편집기가 같은 배율을 쓴다. 배율은 페이지 이동과 `clean()` 뒤에도 유지된다. Ctrl+휠과 Ctrl+`+`/`-`/`0` 으로도 바뀐다.
- `protected void copyToClipboard(String plainText, String htmlFragment) throws Exception`: 사용자가 선택을 복사(Ctrl+C/Ctrl+Insert)하고 `copy` 이벤트를 취소하지 않았을 때 EDT 에서 호출된다. 기본은 시스템 클립보드에 `text/plain`(과 있으면 `text/html` 문자열)을 쓴다. 예외는 상태 메시지로만 알린다(헤드리스 포함). 호스트와 시험이 재정의할 수 있다.
- 선택·복사에는 새 공개 메서드가 없다(`window.getSelection()` 이 사용자의 선택). 내부 `PageSelection`/`PageInput` 리스너는 `dispose()` 에서 제거되고 선택 강조와 드래그 상태는 페이지가 닫힐 때 버려진다. 검증 사례: `TextZoomTest`, `TextSelectionIntegrationTest`.

### 5.19 확장 메서드: 붙여넣기 훅과 입력기 질의 (P20-06, 확장이며 AGENTS.md 의 공개 메서드 목록은 그대로)

- `protected Transferable readClipboard() throws Exception`: 사용자가 편집 가능한 곳이나 폼 컨트롤에 붙여넣을 때(Ctrl+V, Shift+Insert, 편집기의 붙여넣기 동작) EDT 에서 호출된다. 기본은 시스템 클립보드를 읽는다. 호스트와 시험이 재정의한다(`copyToClipboard` 와 한 쌍). 예외나 null 은 "붙여넣을 것 없음"이며 예외는 상태 메시지로만 알린다.
- `public InputMethodRequests getInputMethodRequests()`: 한글 등 입력기가 캐럿 위치(후보 창 자리)를 물을 때 답한다. 컴포넌트는 편집 호스트가 키보드 포커스를 가진 동안만 입력기를 켜고 아니면 끈다. 폼 컨트롤은 자기 Swing 편집기가 입력기를 다룬다.
- `dispose()` 의 제거 대상 표 추가: 내부 `InputMethodListener`(`PageComposition`)는 dispose 때 제거되고, 끌기 타이머가 멈추며 진행 중인 끌기는 이벤트 없이 끝난다. 사용자가 등록한 입력기 리스너는 기존 표대로 제거된다. 검증 사례: `EditingInputTest`, `EditingClipboardTest`, `DragDropIntegrationTest`.

### 5.20 확장 메서드: 콘솔 리스너 (P24, 확장이며 AGENTS.md 의 공개 메서드 목록은 그대로)

페이지 스크립트의 `console.log`/`console.error` 등 콘솔 출력을 호스트가 받는다. 공개 타입은 `org.duckdns.hjow.swingwebpanel.ConsoleListener`, `ConsoleEvent` 이고 `SwingWebPanel` 에 세 메서드를 더했다.

| 메서드 | 입력 | 반환 | 예외 | 요약 |
| --- | --- | --- | --- | --- |
| `addConsoleListener(ConsoleListener)` | 리스너 | void | IAE(null), ISE(폐기) | Swing 규칙(같은 리스너를 두 번 등록하면 두 번 통지) |
| `removeConsoleListener(ConsoleListener)` | 리스너 | void | IAE(null) | 등록 하나 제거, 없는 리스너는 무시 |
| `getConsoleListeners()` | - | `ConsoleListener[]` | - | 등록 순서의 복사본, 폐기 뒤에는 빈 배열 |

- **`ConsoleListener`**: `java.util.EventListener` 를 상속하며 메서드는 `consoleMessage(ConsoleEvent)` 하나. **항상 이벤트 디스패치 스레드(EDT)** 에서, 메시지가 쓰인 순서대로 호출한다. 리스너가 던진 예외는 스레드의 처리되지 않은 예외 처리기로 가고 다른 리스너와 페이지에는 영향이 없다.
- **`ConsoleEvent`**(`java.util.EventObject` 상속, `getSource()` = `SwingWebPanel`): 불변이며 문자열/숫자만 가진다(스크립트 객체 참조 없음).

| 접근자 | 값 |
| --- | --- |
| `getSequence()` | 컴포넌트 안의 일련번호(1부터, 번호가 건너뛰면 메시지가 버려진 것) |
| `getTimestamp()` | 메시지를 쓴 시각(epoch 밀리초) |
| `getLevel()` | `LOG`, `INFO`, `WARN`, `ERROR`, `DEBUG` |
| `getKind()` | `CONSOLE_CALL`, `DIALOG`, `UNCAUGHT_EXCEPTION`, `UNHANDLED_REJECTION`, `SCRIPT_ABORTED`, `HOST_ERROR`, `MESSAGES_DROPPED` |
| `getMethod()` | 쓴 메서드 이름(`log`, `table`, `alert` ...), 브라우저의 보고이면 `""` |
| `getMessage()` | 서식 문자열(`%s %d %i %f %o %O %c %%`)을 적용하고 열린 `console.group` 만큼 들여 쓴 문자열. 객체는 스크립트 코드를 실행하지 않고 읽기 쉬운 형태로 나타낸다 |
| `getArguments()` | 서식 적용 전 각 인수의 문자열(읽기 전용 `List<String>`) |
| `getOrigin()` | `DOCUMENT`(주 문서), `FRAME`, `WORKER`, `SHARED_WORKER` |
| `getDocumentUrl()` | 메시지를 쓴 문서(worker 이면 그것을 가진 문서)의 URL. **쓴 시점에 고정**되므로 이동 뒤에도 이전 페이지의 메시지는 이전 페이지를 가리킨다 |
| `getScriptUrl()`, `getLineNumber()`, `getColumnNumber()` | 호출한 스크립트의 URL(인라인은 문서 URL, `eval` 코드는 `eval`)과 스크립트 텍스트 안의 1부터 시작하는 줄/열. 알 수 없으면 `""`/0 |
| `getDroppedCount()` | `MESSAGES_DROPPED` 일 때 버려진 개수, 아니면 0 |

**통지 범위(P24-02)**

| 출처 | `kind` | `level` |
| --- | --- | --- |
| `console.log/info/warn/error/debug`, `dir`, `dirxml`, `table`, `trace`, `group`/`groupCollapsed`(라벨이 있을 때), `count`, `countReset`(없는 카운터는 WARN), `time*`(없거나 중복된 타이머는 WARN) | `CONSOLE_CALL` | 각 메서드의 Console Standard 수준(`log` 계열은 `LOG`) |
| `console.assert` | `CONSOLE_CALL`(**조건이 거짓일 때만**) | `ERROR` |
| 시험용 `print()` | `CONSOLE_CALL`(`method`=`print`) | `LOG` |
| `alert`/`confirm`/`prompt` | `DIALOG` | `INFO`(대화 상자는 뜨지 않으며 `confirm`은 false, `prompt`는 null 로 답한다, WEB-01) |
| 잡히지 않은 스크립트 예외(타이머·이벤트 핸들러·모듈 포함) | `UNCAUGHT_EXCEPTION` | `ERROR`(`console.error` 호출과 `kind` 로 구별) |
| 마이크로태스크가 끝날 때까지 처리기가 없던 거부된 promise | `UNHANDLED_REJECTION` | `ERROR`(제때 `catch` 가 붙은 것은 통지하지 않음) |
| 한도/시간/취소로 중단된 스크립트 | `SCRIPT_ABORTED` | `ERROR` |
| 가져오지 못한 스크립트, 예약하지 못한 작업 | `HOST_ERROR` | `ERROR` |
| 리스너가 느려 버린 메시지의 알림 | `MESSAGES_DROPPED` | `WARN` |

**스레드와 수명(P24-04)**

- 스크립트를 실행하는 스레드는 EDT 를 기다리지 않는다. 메시지는 큐에 넣고 EDT 에서 `ConsoleDispatcher.BATCH_SIZE`(100)개씩 전달한다. 큐에 `MAX_PENDING_EVENTS`(1000)개가 이미 있으면 그 뒤 메시지는 **버리고 개수를 세며**, 큐가 비면 `MESSAGES_DROPPED` 알림 하나가 버린 개수를 알린다.
- **리스너가 하나도 없으면** 이벤트를 만들지 않고 메시지는 버려진다. 이전에는 페이지의 콘솔이 표준 출력/오류에 썼으나 이제는 쓰지 않는다(표준 출력이 필요하면 리스너에서 `System.out.println`).
- 페이지를 떠나면(이동, `clean()`, `dispose()`) 그 페이지의 콘솔은 닫힌다: 아직 도는 타이머/Worker 의 늦은 메시지는 새 페이지의 것으로 나타나지 않고 **버려진다**.
- `setJavascriptEnabled(false)` 이면 스크립트가 실행되지 않으므로 이벤트도 없다(브라우저의 `HOST_ERROR` 도 스크립트가 있어야 나온다).
- `clean()` 은 콘솔 리스너를 **유지**한다. `dispose()` 는 콘솔 리스너와 기다리던 메시지를 **제거**하고 이후 등록은 `IllegalStateException`. `removeHyperlinkEvents()` 는 콘솔 리스너에 영향이 없다.
- 한계: `unhandledrejection`/`rejectionhandled` 이벤트는 아직 없다(콘솔 보고만). `console.trace` 는 호출 스택이 없다(엔진이 스택을 두지 않는다). 줄/열은 호출식의 첫 토큰 위치이며, 기본 함수를 직접 호출한 곳만 안다.
- 검증 사례: `ConsoleEventIntegrationTest`, `js.interp.ConsoleRecordTest`.

### 5.21 확장 메서드: Web Audio 출력 팩터리 (P25-07, 확장이며 AGENTS.md 의 공개 메서드 목록에는 없다)

`protected org.duckdns.hjow.swingwebpanel.media.webaudio.output.OutputFactory createWebAudioOutputFactory()` (`SwingWebPanel`)

- 실시간 `AudioContext` 의 출력을 여는 팩터리를 만든다. 기본은 `new SystemOutputFactory()`(Java Sound 기본 믹서)이다. 장치가 없거나 열 수 없으면 컨텍스트는 **소리 없이 실제 속도로** 돌고 스크립트에는 예외가 없다. `null` 을 반환하면 모든 컨텍스트가 소리 없이 돈다.
- 첫 실시간 컨텍스트가 돌기 시작할 때 **한 번** 호출한다(그 컨텍스트의 렌더링 스레드에서). 팩터리의 `open(sampleRate, channels, bufferFrames)` 는 컨텍스트의 **구간**(`resume()` 에서 다음 `suspend()` 까지)마다 그 컨텍스트의 렌더링 스레드에서 불리며 `IOException`/`RuntimeException` 은 "장치 없음"으로 처리된다. 반환한 `AudioOutput.write` 는 장치에 자리가 생길 때까지 막혀도 되지만 `stop()` 이 불리면 곧바로 돌아와야 한다.
- `AudioContext.close()`는 새 제어 호출을 즉시 거부한다. 출력과 렌더링 스레드가 해제되면 하드웨어 컨텍스트 슬롯을 반환하고 Promise를 이행한다. 이 과정에서 문서 작업은 계속 처리한다. Promise 후속 작업에는 `closed` 상태가 보이고 `statechange`는 별도 작업에서 전달한다.
- `<audio>` 요소의 `createAudioOutputFactory()` 와는 **독립**이다(두 출력의 성격이 다르다: float·블록 쓰기 대 16비트·비블록 쓰기). 모든 소리를 다른 곳으로 돌리려면 둘 다 재정의한다.
- 공개 면의 변화: `js.host.HostEnvironment.getWebAudioOutputFactory()`(공개 추상 클래스의 새 메서드, 기본 null), `js.host.PageScripts.connectMediaElement(Element, float)`, `media.playback.MediaPlayer.reopenOutput()`, `media.webaudio.MediaElementTap`, `media.webaudio.OutputRenderDriver.restart()`.
- 검증 사례: `WebAudioOutputScriptTest`, `WebAudioOutputComponentTest`(실제 컴포넌트), `OutputRenderDriverTest`, `OutputRenderDriverSwitchTest`, `MediaElementTapTest`, `MediaElementSourceScriptTest`.

### 5.22 Java 호스트와 페이지 스크립트 간 메시지 (P27)

2026-11-26에 확정한 SwingWebPanel 확장 API 계약이다. 구현과 시험은 P27-02~06에서 추적한다.
이 절은 메시지 이벤트·작업·오리진 검사에 WHATWG HTML Living Standard 9.1과 9.3.2~3을, 창 접근에 7.2.1과 7.2.2의 `opener`를 사용한다. `tools/webfetch`로 2026-11-26에 조회한 두 문서의 Last-Modified는 2026-11-25 11:33:24 GMT이다. [Web messaging](https://html.spec.whatwg.org/multipage/web-messaging.html#web-messaging), [창 및 탐색 API](https://html.spec.whatwg.org/multipage/nav-history-apis.html#cross-origin-objects)

**모델**: Java 호스트를 페이지를 연 다른 창처럼 다룬다. 페이지 안에서는 "호스트 창" 객체 하나가 Java 를 나타내며, 최상위 문서의 `window.opener` 와 호스트가 보낸 `message` 이벤트의 `event.source` 가 그 객체다. 그래서 팝업 통신 관용구를 그대로 쓴다.

```javascript
// 페이지 스크립트: Java 에서 받고 답하기
window.addEventListener('message', function (e) {
  if (e.origin !== 'swingwebpanel://host') return;      // SwingWebPanel.HOST_ORIGIN
  e.source.postMessage({ echo: e.data }, e.origin);     // e.source === window.opener
});
// 페이지가 먼저 Java 에 알리기
window.opener.postMessage({ type: 'ready' }, '*');
```

```java
// Java 호스트
panel.addWebMessageListener(new WebMessageListener() {
    public void messageReceived(WebMessageEvent e) {          // EDT
        if (!"https://app.example".equals(e.getOrigin())) return;
        e.reply(Collections.singletonMap("ok", Boolean.TRUE)); // 보낸 창으로 답하기
    }
});
panel.postMessage("hello", "https://app.example");             // 대상 오리진을 정확히 지정
```

| 메서드/타입 | 계약 |
| --- | --- |
| `void postMessage(Object message, String targetOrigin)` | 호출 시점에 설치된 최상위 실행 문서의 작업 큐에 메시지를 보낸다. 아직 새 실행 환경이 설치되지 않았으면 확정 문서를 택한다. `targetOrigin`은 `"*"` 또는 절대 URL이다. `null`·`"/"`·잘못된 주소는 `IllegalArgumentException`, 폐기 후 호출은 `IllegalStateException`이다. |
| `postMessage(Object message)` | 대상 오리진 `"*"` |
| `addWebMessageListener(WebMessageListener)` / `removeWebMessageListener(WebMessageListener)` / `WebMessageListener[] getWebMessageListeners()` | 등록·제거의 null 입력, 중복 등록, 복사 배열 조회는 5.20의 Swing 등록 규칙을 따른다. EDT에서 보낸 순서대로 통지한다. 폐기 상태에서 등록·제거는 `IllegalStateException`, 조회는 빈 배열이다. |
| `WebMessageListener.messageReceived(WebMessageEvent)` | 페이지가 호스트 창에 보낸 메시지 |
| `WebMessageEvent extends EventObject` | 살아 있는 원천은 `SwingWebPanel`이다. `getData()`는 Java 복사본을, `getOrigin()`은 직렬화 오리진(불투명 오리진은 `"null"`), `getDocumentUrl()`은 송신 시점 URL을 반환한다. `getSourceKind()`은 `WebMessageEvent.SourceKind.DOCUMENT` 또는 `FRAME`이다. `getSequence()`와 `getTimestamp()`는 각각 컴포넌트의 일련번호와 UTC 에포크 밀리초를 `long`으로 반환한다. `void reply(Object)`는 정확히 그 송신 문서에 보낸다. 문서가 떠났거나 폐기된 뒤에는 버린다. |
| `SwingWebPanel.HOST_ORIGIN` | 공개 문자열 상수 `"swingwebpanel://host"`. 호스트에서 받은 메시지의 `event.origin`이다. |

- 페이지의 `window`에 `MessageEvent`를 보낸다. `data`는 수신 렐름의 복제값이고, `origin`은 `HOST_ORIGIN`, `source`는 호스트 창, `ports`는 빈 배열, `lastEventId`는 빈 문자열이다. 신뢰 이벤트이며 버블링·취소가 없다. `onmessage`와 `addEventListener`로 받을 수 있다. 작업으로만 실행하며 문서 교체, JavaScript 비활성, 오리진 불일치에서 버린다. 절대 URL은 스킴·호스트·유효 포트의 오리진을 비교한다. `reply`는 저장한 문서의 정체성까지 검사한다.
- 호스트 창에는 `postMessage(message, targetOrigin[, transfer])`, `postMessage(message, {targetOrigin, transfer})`, `closed`, 동작이 없는 `close()/focus()/blur()`가 있다. 그 밖의 속성 접근에서 `SecurityError`가 발생한다. 대상 오리진이 `"*"` 또는 `HOST_ORIGIN`일 때 전달한다. `"/"`와 다른 절대 URL은 버리며 잘못된 주소에는 `SyntaxError`가 발생한다. 최상위 문서의 `opener`를 null로 끊어도 이후 이벤트 `source`는 같은 호스트 창 객체다. 하위 프레임의 `opener`는 null이며, 같은 오리진과 다른 오리진 프레임 모두 `top.opener`에 보낼 수 있다. Worker에는 호스트 창이 없다.
- 값 변환(P27-02): Java → 페이지는 호출 스레드에서 복사한 뒤 수신 렐름의 프로토타입으로 복원한다. 페이지 → Java는 구조화 복제를 거쳐 Java 데이터로 복원한다. 같은 객체를 여러 번 가리킨 참조는 보존한다. 순환·지원 범위 외 값·한도 초과 시 Java 송신은 `IllegalArgumentException`, 페이지 송신은 `DataCloneError`이다.
- 수명(P27-05): EDT 통지 대기는 1,000건 또는 예상 데이터 16 MiB까지다. 한도를 넘은 메시지는 버리고, 큐를 비운 뒤 콘솔 `HOST_ERROR`로 개수를 알린다. 리스너가 없으면 메시지를 저장하지 않는다. 이동·`clean()`은 관련 대기 메시지를 버리며 리스너를 유지한다. `dispose()`는 리스너와 대기를 제거한다. `removeHyperlinkEvents()`는 메시지 리스너에 영향을 주지 않는다. JavaScript 비활성 상태에서는 메시지를 주고받을 수 없다.
- 보안: 어떤 페이지와 그 안의 다른 오리진 프레임도 호스트에 보낼 수 있으므로 Java 쪽은 `getOrigin()` 과 데이터 형식을 먼저 검사한다. Java 가 보낼 때는 `"*"` 대신 정확한 대상 오리진을 쓴다.
- 기본안에서 제외한 방식: 자기 `window` 로 보낸 메시지를 Java 가 엿듣기(페이지 자신의 리스너와 라이브러리의 자기 메시지가 섞임), `window.swingwebpanel` 같은 비표준 전역 객체(표준 관용구를 쓸 수 없음).

| Java 송신값 | 페이지의 수신값 |
| --- | --- |
| `null`, `Boolean`, `BigInteger` | null, boolean, bigint |
| 다른 `Number` | number(double). 큰 정수는 반올림될 수 있고 NaN, 무한대, 음의 0을 유지한다. |
| `String`, `CharSequence`, `Character` | string. 호출 중 문자열을 확보한다. |
| 문자열 키 `Map` | 일반 객체의 자체 데이터 프로퍼티. Map의 반복 순서로 만들며 정수 인덱스 키는 ECMAScript의 열거 순서를 따른다. |
| `Collection`, `Object[]`, `byte[]` 외 기본형 배열 | 반복 또는 인덱스 순서의 Array |
| `byte[]`, `java.util.Date` | 복사한 바이트의 ArrayBuffer, 유효 시간 범위의 Date |
| 그 밖의 객체·살아 있는 핸들·호스트 함수·스크립트 값 | `IllegalArgumentException` |

값·키·문자 단위와 바이트에 적용하는 메시지 한도는 `HostMessageValues.MAX_MESSAGE_UNITS`(262,144)이다. 중첩은 128단계까지 허용한다. Java → 페이지에서 사용한 Java 컬렉션·배열·날짜는 복사 후 바꿔도 수신값에 영향이 없다.

| 페이지 송신값 | Java 수신값 |
| --- | --- |
| undefined, null, boolean, number, bigint, string | `JsEngine.UNDEFINED`, null, `Boolean`, `Double`, `BigInteger`, `String`. 원시값 래퍼도 각각의 Java 값으로 복원한다. |
| Array, 일반 객체 | 읽기 전용 `List<Object>`와 `Map<String,Object>`. 배열의 빈 슬롯은 undefined이며 인덱스 외 속성은 리스트에 포함하지 않는다. |
| Map, Set | 삽입 순서의 읽기 전용 `Map<Object,Object>` 및 `Set<Object>`. 스크립트의 원시 키는 값으로, 객체에서 변환한 키는 Java 참조 정체성으로 조회한다. |
| 유효한 Date | `java.util.Date` 복사본 |
| ArrayBuffer, TypedArray, DataView | 현재 유효 바이트 구간의 `byte[]` 복사본 |
| 함수, DOM, 심볼, Invalid Date, RegExp, 오류 객체, Blob·File 등 별도 타입 | `DataCloneError` |
| SharedArrayBuffer·공유 뷰, MessagePort 전송 | `DataCloneError`. Java 호스트는 브라우저 에이전트 클러스터의 공유 메모리에 참여하지 않는다. |

전송 목록의 일반 ArrayBuffer는 메시지 전체가 Java 변환과 한도 검사를 통과하면 원본에서 분리된다. 날짜와 바이트 배열은 수신 측이 수정할 수 있는 복사본이다.

| 독립 엔진 API(P26)와 비교 | 호스트 메시지의 규칙 |
| --- | --- |
| 공통 원시값 | `Double`, `BigInteger`, 문자열·불리언·null 및 Java 수신의 undefined 표식은 독립 엔진과 같다. |
| 객체·배열 및 함수 | 메시지는 문서 수명과 독립된 복사본을 보낸다. 살아 있는 엔진 핸들, 임의 Java 객체와 호스트 함수는 거부된다. |
| 날짜와 바이트 | 메시지는 날짜와 바이트를 복사값으로 바꾼다. Java의 `byte[]`는 JS ArrayBuffer다. |

### 5.23 확장 메서드: 본 창 닫기 허용 (P30, 확장이며 AGENTS.md 의 공개 메서드 목록에는 없다)

`public void setRootWindowClosingEnabled(boolean enabled)`, `public boolean isRootWindowClosingEnabled()`,
`protected void closeRootWindow()`, 속성 이름 상수 `PROPERTY_ROOT_WINDOW_CLOSING_ENABLED`(`"rootWindowClosingEnabled"`).

기준 규격: WHATWG HTML Living Standard [7.2.2.1 Opening and closing windows](https://html.spec.whatwg.org/multipage/nav-history-apis.html#dom-window-close)
(`close()`, `closed`, script-closable; Last Updated 26 November 2026, `tools/webfetch` 로 2026-11-26 조회, 응답 `last-modified: Thu, 26 Nov 2026 00:20:43 GMT`).

**무엇을 하는가.** `true` 로 지정하면 이 컴포넌트에 띄운 페이지가 팝업이 아닌 본 창에서 `window.close()` 를 불러 창을 닫을 수 있다.
이때 기본 동작은 `System.exit(0)` 으로 프로그램을 끝내는 것이다. 기본값은 `false` 이며 이때 본 창의 `window.close()` 는 무시된다.

**설정.**

- 생성 직후 `false`. 어느 스레드에서나 호출할 수 있고, 바뀐 값은 다음 `window.close()` 판정부터 적용한다.
- 값이 실제로 바뀌면 `"rootWindowClosingEnabled"` 속성 변경을 EDT 에서 통지한다(`Boolean`).
- `clean()` 은 값을 유지한다. `dispose()` 뒤의 변경은 `IllegalStateException` 이고 조회는 마지막 값을 반환한다.
- **보안**: 신뢰할 수 없는 페이지를 띄우는 컴포넌트에서 켜면 그 페이지가 프로그램을 종료할 수 있다. 호스트가 내용을 통제하는 페이지에서만 켠다.

**창을 만든 주체.** 표준에서 스크립트가 닫을 수 있는(script-closable) 창은 "웹 콘텐츠가 만든 창"이거나 세션 이력 항목이 하나인 최상위 창이다.
이 컴포넌트는 창(컴포넌트의 최상위 브라우징 문맥)마다 만든 주체를 기록한다.

| 창 | 닫을 수 있는 조건 | 닫는 동작 |
| --- | --- | --- |
| 호스트가 만든 창(공개 생성자로 만든 `SwingWebPanel`. 이 절이 말하는 "본 창") | `setRootWindowClosingEnabled(true)` 일 때만 | EDT 에서 `closeRootWindow()` 한 번. 기본 구현은 `System.exit(0)` |
| 웹 콘텐츠가 만든 창(P31 의 `window.open` 팝업, `_blank` 링크·폼으로 연 창) | 이 설정과 무관하게 표준대로 | 그 창을 담은 쪽만 닫는다. `closeRootWindow()` 와 `System.exit(0)` 은 부르지 않는다 |

- 본 창에는 표준의 "세션 이력 항목이 하나" 규칙을 적용하지 않는다. 이 컴포넌트의 이력은 처음 `about:blank` 항목을 남기고(3절), 본 창은 호스트가 연 창이기 때문이다.
  이 때문에 이력이 하나뿐인 창을 스크립트가 닫게 하는 브라우저(Chromium)와 다르다.
- P30 시점에는 모든 컴포넌트가 "호스트가 만든 창"이다. 웹 콘텐츠가 만든 창을 실제로 만드는 경로는 P31-08 이 추가한다.

**호출한 쪽의 조건.**

- 공통(표준): 최상위 창의 `close()` 만 처리한다. 하위 프레임 자기 자신의 `window.close()` 는 무시한다. 이미 닫는 중이면 무시한다.
- 본 창(호스트가 만든 창)은 닫으면 프로그램이 끝나므로 표준보다 좁게 받는다.
  - 받는 호출: 그 컴포넌트의 최상위 문서 자신, 그리고 최상위 문서와 같은 오리진이며 샌드박스가 최상위 이동을 막지 않는 하위 프레임의 `top.close()`/`parent.close()`.
  - 무시하는 호출: 교차 오리진 하위 프레임의 `top.close()`, `allow-top-navigation` 없는 샌드박스 프레임의 `top.close()`, 다른 창의 스크립트가 부른 `close()`.
  - 표준은 교차 오리진 하위 프레임(자기 최상위와 "familiar")과 같은 오리진의 다른 창이 부르는 것도 허용한다. 다른 문서가 프로그램 전체를 끝내지 못하게 하려는 프로젝트 정책이다.
- 웹 콘텐츠가 만든 창에는 표준 조건(호출한 문서가 대상과 familiar 이고 샌드박스가 대상의 이동을 허용)만 적용한다.
- Worker 와 AudioWorklet 에는 `close()` 로 창을 닫는 길이 없다.

**무시할 때.** 아무 동작도 하지 않고 `closed` 는 `false` 로 남는다. 호출한 문서의 콘솔에 `warn` 수준으로 이유를 알린다(5.20 의 콘솔 리스너로 받을 수 있다).
표준에는 경고 규정이 없으며 Chromium 과 같은 구현 선택이다. 프레임 자기 자신의 `close()` 와 이미 닫는 중인 창의 반복 호출은 경고 없이 무시한다.

**닫을 때(표준의 닫기 절차).**

1. `close()` 를 부른 즉시 창이 "닫는 중"이 된다. `closed` 는 표준대로 "창이 없거나(폐기) 닫는 중"이면 `true` 이다.
   최상위 창의 `closed`, 프레임에서 본 `top.closed`, 교차 오리진에서 본 `closed` 가 모두 같은 값을 읽는다.
2. 실제 닫기는 호출한 스크립트 작업과 그 마이크로태스크 검사점이 끝난 뒤, 문서 큐의 작업으로 수행한다.
   즉 "바로 종료"는 "호출한 스크립트 작업이 끝난 직후 종료"이다. `window.close()` 뒤에 같은 작업에서 실행되는 문장은 끝까지 실행된다.
   파싱 중에 실행되는 인라인 스크립트는 문서 스레드가 아닌 로더 스레드에서 실행되므로, 닫기 작업은 호출한 작업의 페이지 잠금이 풀릴 때까지 기다린 뒤 진행한다(`PageScripts.taskEndBarrier()`).
3. 닫기 작업은 지금 보이는 페이지의 언로드 이벤트(`beforeunload`, `pagehide`, `visibilitychange`, `unload`)를 확인 대화 상자 없이 한 번 실행한다.
   그 뒤의 `dispose()`/`clean()` 은 이 이벤트를 다시 보내지 않는다. 이동할 때와 같이 한 번 보인(`pageshow`) 페이지만 이 이벤트를 듣는다.
   그래서 `load` 이벤트 처리기나 파싱 중의 스크립트처럼 `pageshow` 전에 닫은 페이지는 언로드 이벤트 없이 닫힌다.
4. 그 뒤 EDT 에서 닫는 동작을 한 번 수행한다(위 표).

**취소.** 페이지 스크립트의 이동(`location`, 링크, 폼)과 진행 중인 로딩은 닫기를 취소하지 않는다(표준과 같다).
다만 이 컴포넌트는 이동이 시작되면 떠나는 페이지의 스크립트를 그 자리에서 중단하므로, 같은 스크립트에서 `location` 대입 뒤에 오는 `window.close()` 는 실행되지 않는다.
닫기를 취소하는 것은 닫는 동작이 시작되기 전의 호스트 조작뿐이다: Java 의 `setPage`, `setContent`, `back`, `forward`, `refresh`, `clean()`, `dispose()`,
`setJavascriptEnabled(false)`, 그리고 본 창에서의 `setRootWindowClosingEnabled(false)`. 취소하면 닫는 중 상태가 풀리고 `closed` 는 다시 `false` 가 된다.
아무 일도 하지 않는 `back`/`forward`(이동할 칸이 없음)는 취소하지 않는다.

**확장 지점.** `closeRootWindow()` 는 `configureSsl` 처럼 호스트와 시험이 재정의할 수 있다(예: 프로그램을 끝내지 않고 그 창이나 탭만 닫기).
재정의한 메서드가 반환하면 컴포넌트와 페이지는 그대로 남고 `closed` 는 `true` 를 유지한다(이미 언로드 이벤트를 들은 페이지이다).
그 뒤 컴포넌트를 폐기할지 다른 페이지로 이동시킬지는 호스트가 정한다. 호스트가 이동시키면 위 취소 규칙대로 닫는 중 상태가 풀린다.
JavaScript 를 실행하지 않는 페이지(`setJavascriptEnabled(false)`, `text/plain` 등)에는 `window.close()` 를 부를 스크립트가 없으므로 해당하지 않는다.

### 5.24 확장: 쿠키 저장소 공유와 쿠키 삭제 (P31-04, 확장이며 AGENTS.md 의 공개 메서드 목록에는 없다)

`public final class CookieJar`(`new CookieJar()`, `getCookies()`, `clear()`), `public SwingWebPanel(CookieJar jar)`,
`public CookieJar getCookieJar()`, `public void clearCookies()`.

**무엇을 하는가.** 기본적으로 쿠키 저장소는 컴포넌트마다 따로이다(5.16). 그래서 한 컴포넌트에서 로그인해도 다른 컴포넌트에는 보이지 않는다.
한 사용자의 여러 페이지를 보여 주는 호스트(브라우저의 탭과 창)는 `CookieJar` 하나를 만들어 모든 컴포넌트의 생성자에 넘긴다.

| 항목 | 동작 |
| --- | --- |
| `new SwingWebPanel(jar)` | 같은 `jar` 로 만든 컴포넌트들이 쿠키를 공유한다. 한 컴포넌트의 응답이나 스크립트(`document.cookie`)가 설정한 쿠키를 나머지의 요청과 스크립트가 본다. `jar` 가 null 이면 `IllegalArgumentException` |
| `new SwingWebPanel()` | 지금처럼 자기 저장소를 가진다. `getCookieJar()` 는 null |
| 공유 범위 | 쿠키만 공유한다. 이력, HTTP 캐시, sessionStorage, 추가 헤더, User-Agent 는 컴포넌트마다 따로이다(localStorage 는 원래 프로세스 공용이다, 5.17) |
| `getCookies()` | 공유 저장소의 쿠키 전부를 5.16 의 형식으로 반환한다. `CookieJar.getCookies()` 와 같은 값이다 |
| `dispose()` | 공유 저장소를 비우지 않는다. 폐기된 컴포넌트의 `getCookies()` 는 `""` 이다(5.14 의 빈 상태). 자기 저장소를 가진 컴포넌트는 지금처럼 폐기할 때 쿠키를 잃는다 |
| `clean()` | 지금처럼 쿠키를 유지한다(5.13) |
| `clearCookies()` | 이 컴포넌트의 쿠키를 모두 지운다. 공유 저장소이면 공유하는 모든 컴포넌트에서 지워진다. 보이는 페이지는 계속 실행되고 이후 요청은 지운 쿠키 없이 나간다. 폐기된 컴포넌트에서는 `IllegalStateException` |
| `CookieJar.clear()` | 저장소의 쿠키를 모두 지운다(컴포넌트 없이도 부를 수 있다) |
| 수명 | 저장소는 참조되는 동안 살아 있다. 모든 컴포넌트를 폐기한 뒤 같은 저장소로 새 컴포넌트를 만들면 쿠키가 그대로 있다 |
| 스레드 | `CookieJar` 의 메서드와 `clearCookies()` 는 어느 스레드에서나 부를 수 있다 |

### 5.25 `getTitle()` 과 `title` 속성은 살아 있는 문서의 제목을 따른다 (P31-04)

- `getTitle()` 은 확정된 최상위 문서의 현재 제목(`document.title` 과 같은 값: 첫 `title` 요소의 글, 공백 정리)을 반환한다.
  처음 확정할 때는 파서가 문서 소유권을 넘기기 직전에 읽은 제목을 사용한다. 파서 스크립트로 생성·변경·삭제한 제목도 첫 확정에 반영된다.
  페이지를 읽은 뒤 스크립트가 `document.title` 을 바꾸거나 `title` 요소의 글을 고치거나 요소를 추가·제거하면 값이 바뀌고, `"title"` 속성 변경을 EDT 에서 통지한다(4절).
- 파싱 중에 스크립트가 바꾼 제목은 페이지가 확정된 뒤 반영된다. 확정 전에는 이전 페이지의 제목을 반환한다(5.3 의 확정 규칙과 같다).
- 하위 프레임 문서의 제목은 컴포넌트의 제목에 영향이 없다. 프레임의 스크립트가 부모 문서의 제목을 바꾸면 반영된다.
- JavaScript 를 실행하지 않는 페이지의 제목은 받은 원문의 제목 그대로이다. `getContent()` 는 제목이 바뀌어도 받은 원문을 반환한다(5.9).
- 이전에는 확정 시점의 제목에서 값이 고정되었다. 브라우저의 제목 표시줄과 탭 제목에 필요해서 P31-04 에서 바꿨다.

### 5.26 확장: 호스트의 편집 명령과 명령 키의 소비 (P31-05-a, 확장이며 AGENTS.md 의 공개 메서드 목록에는 없다)

`public void copy()`, `public void cut()`, `public void paste()`, `public void selectAll()`.

- 메뉴 항목이나 도구 모음 단추처럼 호스트가 실행하는 편집 명령이다. 각각 Ctrl+C, Ctrl+X, Ctrl+V, Ctrl+A 의 기본 동작과 같은 일을 한다.
  페이지에 `copy`/`cut`/`paste` 이벤트와 편집의 `beforeinput`/`input` 이벤트는 가지만 키 이벤트(`keydown` 등)는 가지 않는다.
- 대상: 폼의 텍스트 컨트롤에 포커스가 있으면 그 컨트롤의 편집기, 편집 호스트(`contenteditable`, 디자인 모드)에 있으면 그 호스트, 그 밖에는 페이지이다.
  편집할 수 없는 곳에서 `cut()` 은 아무 일도 하지 않고 `paste()` 는 `paste` 이벤트만 보낸다. `selectAll()` 은 페이지 전체를 선택한다.
- 클립보드는 지금처럼 `copyToClipboard`/`readClipboard` 보호 메서드를 거친다.
- 어느 스레드에서나 부를 수 있다. 명령은 EDT 에서 시작하고 페이지 쪽 일은 문서 큐에서 실행되므로 결과는 호출이 돌아온 조금 뒤에 나타난다.
  폐기된 컴포넌트에서는 `IllegalStateException` 이다.
- **명령 키의 소비(동작 변경)**: 컴포넌트가 스스로 명령으로 처리하는 키는 그 `KeyEvent` 를 소비한다. 그래서 호스트 창의 키 바인딩(메뉴 가속 키)이 같은 키로 한 번 더 실행되지 않는다.
  어디서나 복사(Ctrl+C, Ctrl+Insert), 모두 선택(Ctrl+A), 붙여넣기(Ctrl+V, Shift+Insert), 확대 키(Ctrl 과 +, =, -, 0)가 해당하고,
  편집 가능한 곳에 포커스가 있으면 잘라내기(Ctrl+X, Shift+Delete), 서식(Ctrl+B/I/U), 되돌리기와 다시 하기(Ctrl+Z/Y)도 해당한다.
  폼의 텍스트 컨트롤 편집기에서 온 키는 확대 키만 소비한다(나머지는 편집기 자신의 키 바인딩이 처리한다). 그 밖의 키(Ctrl+T, F5, Alt+화살표 등)는 소비하지 않아 호스트가 쓸 수 있다.
  이전에는 편집 호스트의 캐럿 키만 소비했다.

### 5.27 확장: 컴포넌트별 기본 글꼴 (P31-07, 확장이며 AGENTS.md 의 공개 메서드 목록에는 없다)

`public void setDefaultFontFamily(String kind, String family)`, `public String getDefaultFontFamily(String kind)`,
`public void setDefaultFontSize(int px)`, `public int getDefaultFontSize()`,
`public void setDefaultMonospaceFontSize(int px)`, `public int getDefaultMonospaceFontSize()`.
종류 상수: `FONT_STANDARD`(`"standard"`), `FONT_SERIF`(`"serif"`), `FONT_SANS_SERIF`(`"sans-serif"`), `FONT_MONOSPACE`(`"monospace"`). 속성 이름 `PROPERTY_DEFAULT_FONTS`(`"defaultFonts"`).

| 항목 | 계약 |
| --- | --- |
| 표준 글꼴(`standard`) | 작성자가 글꼴을 지정하지 않은 내용의 글꼴이다. 루트 요소의 `font-family` 를 정하는 **사용자 출처** 규칙(`:root { font-family: "패밀리", serif }`)으로 적용하므로 작성자 규칙이 이긴다. `getComputedStyle` 의 `fontFamily` 는 그 패밀리 이름으로 시작한다. `font-family: initial` 은 지금처럼 `serif` 이다(한계) |
| 일반 이름(`serif`, `sans-serif`, `monospace`) | 스타일의 글꼴 목록에 그 일반 이름이 나오는 모든 곳(작성자 목록의 마지막 이름 포함, 초기값 `serif` 포함)에서 그 패밀리를 쓴다. `cursive`, `fantasy`, `system-ui` 등 다른 일반 이름은 바뀌지 않는다 |
| 설치되지 않은 패밀리 | 값으로는 보관하지만 배치할 때 무시한다(그 종류의 내장 글꼴을 쓴다). 표준 글꼴이 설치되어 있지 않으면 규칙의 다음 이름인 `serif` 로 넘어간다 |
| 기본 크기 | `font-size: medium` 의 크기(CSS 픽셀)이다. 내장 값 16, 범위 6~72. 다른 절대 크기 키워드(`small`, `x-large` 등)는 16 기준 표에 비례한다. 루트 요소가 이 크기에서 시작하므로 루트의 백분율·`em` 과 그에 따른 `rem` 이 따라간다. 픽셀 등 절대 길이는 바뀌지 않는다 |
| 고정폭 크기 | `code`, `kbd`, `samp`, `tt`, `pre`, `listing`, `xmp`, `plaintext` 요소의 글꼴 크기이다. 기본 크기의 글을 기준으로 준 값을 **비율**(`고정폭 크기 ÷ 기본 크기` em)의 사용자 출처 규칙으로 적용하므로 제목 안에서는 함께 커지고, 이 요소들이 중첩되어도 한 번만 적용된다. 0(내장 값)이면 주변 글의 크기이다. 범위 0 또는 6~72. 작성자 규칙이 이긴다. `textarea` 등 폼 컨트롤에는 적용하지 않는다 |
| 적용 범위 | 그 컴포넌트가 보이는 모든 문서: 최상위 문서, 프레임, 오류 화면, `text/plain`·Markdown 표시(같은 HTML 경로로 그린다). 보이는 페이지는 스타일과 배치를 다시 계산한다. 웹 글꼴(`@font-face`)과 작성자가 지정한 패밀리에는 영향이 없다. **캔버스 2D 의 `font`** 는 자체 대응을 쓰므로 바뀌지 않는다(한계). 미디어 질의의 `em` 은 16px 기준 그대로이다(한계) |
| 컴포넌트별 | 값은 컴포넌트마다 따로이며 정적 공유 상태가 없다. 다른 컴포넌트에 영향이 없다 |
| 인수 | 모르는 종류, 제어 문자가 든 패밀리 이름, 범위 밖의 크기는 `IllegalArgumentException`. 패밀리 이름은 앞뒤 공백을 떼고 보관한다. `null` 과 빈 문자열은 내장 글꼴로 되돌린다 |
| 스레드와 통지 | 어느 스레드에서나 부를 수 있다. 값이 실제로 달라지면 `"defaultFonts"` 속성 변경을 EDT 에서 통지한다(값은 한 줄 설명 문자열) |
| 수명 | `clean()` 과 페이지 이동 뒤에도 유지한다. 폐기된 컴포넌트에서 변경은 `IllegalStateException`, 조회는 마지막 값을 반환한다 |

같이 고친 것: 다른 문서(프레임 등)의 요소를 `window.getComputedStyle` 에 넘기면 Java 예외가 스크립트 작업 밖으로 새던 것을 고쳐, 초기값의 선언 객체를 돌려준다. 그 요소의 계산 스타일은 그 문서의 창에서 얻는다.

### 5.28 확장: 페이지가 여는 창(팝업)과 팝업 차단 (P31-08, 확장이며 AGENTS.md 의 공개 메서드 목록에는 없다)

기준: WHATWG HTML Living Standard [7.2.2.1 Opening and closing windows](https://html.spec.whatwg.org/multipage/nav-history-apis.html#dom-open)
(`tools/webfetch` 로 2026-11-27 조회, 2026-11-26 00:20:43 GMT 판본).

**바뀐 기본 동작(2026-11-26 사용자 결정).** 이전에는 새 창이 필요한 `window.open` 이 언제나 `null` 을 돌려주었다. 이제 사용자의 조작이 있은 직후의
`window.open` 은 컴포넌트가 제공하는 팝업 창(비모달 `JDialog`)에 새 창을 열고 그 창의 객체를 돌려주며, 조작 없이 부른 호출은 차단한다(`null`, `popupBlocked`).
링크와 폼의 `target="_blank"`(와 없는 이름)는 호스트가 `openNewWindow` 를 재정의하지 않으면 전과 같이 자기 문맥에서 열린다.

공개 메서드: `public void setPopupBlockingEnabled(boolean)`, `public boolean isPopupBlockingEnabled()`, `public void disposeKeepingStorage()`.
속성 이름 `PROPERTY_POPUP_BLOCKING_ENABLED`(`"popupBlockingEnabled"`). 공개 타입: `WindowRequest`, `SwingWebPanel.PopupSeed`.
보호 확장 지점: `protected SwingWebPanel(PopupSeed)`, `createPopupPanel(PopupSeed)`, `canOpenPopupWindows()`, `openPopupWindow(WindowRequest)`,
`openNewWindow(WindowRequest)`, `popupBlocked(WindowRequest)`, `closeOpenedWindow()`.

| 항목 | 계약 |
| --- | --- |
| 팝업 차단 설정 | 생성 직후 `true`. 어느 스레드에서나 바꿀 수 있고 다음 판정부터 적용한다. 값이 달라지면 `"popupBlockingEnabled"`(Boolean)을 EDT 에서 통지한다. `clean()` 뒤에도 유지하고, 폐기 뒤 변경은 `IllegalStateException`, 조회는 마지막 값이다. 페이지가 연 창의 컴포넌트는 여는 창의 값을 이어받는다 |
| 사용자의 조작 | 신뢰할 수 있는 입력 이벤트(주 단추의 `mousedown`/`pointerdown`/`click`, 보조 키와 Esc 를 뺀 반복 아닌 `keydown`)가 전달되면 그 창은 5초 동안 "조작이 있은" 상태이다. `window.open` 한 번이 그 상태를 소비하므로 조작 한 번은 창 하나만 연다. 스크립트가 만든 이벤트(`dispatchEvent`, `element.click()`)는 해당하지 않는다 |
| 차단 판정 | 설정이 켜져 있고 조작이 없으면 `window.open` 은 `null` 을 돌려주고 `popupBlocked` 가 불린다. 설정을 끄면 조작과 무관하게 연다(이때도 조작 상태는 소비한다). 스크립트가 조작 없이 새 창으로 제출한 폼도 호스트가 그 창의 컴포넌트를 요청하는 시점(`WindowRequest.getPanel()`)에 같은 규칙으로 차단하며, 차단하면 폼은 제자리에서도 제출되지 않는다. 사용자가 직접 누른 링크와 제출 단추는 차단하지 않는다 |
| 창을 보일 수 없는 컴포넌트 | `canOpenPopupWindows()` 가 `false` 이면(기본 구현: 화면이 없는 환경) `window.open` 은 차단 알림 없이 `null` 을 돌려준다 |
| `window.open` 의 결과 | 새 창의 `WindowProxy` 를 호출 안에서 곧바로 돌려준다. 새 창은 스크립트를 실행할 수 있는 빈 `about:blank` 문서를 이미 가지며(오리진과 기준 주소는 여는 문서의 것), 주소가 있으면 그 주소를 비동기로 읽어 그 빈 문서의 이력 항목을 대신한다. 여는 창은 그 객체로 문서 읽기·쓰기(`document.write` 포함), `location` 이동, `close()`/`closed`, `postMessage` 를 하고, 새 창의 `window.opener` 는 여는 창이다. 다른 오리진의 문서가 되면 교차 오리진에 허용된 멤버만 쓸 수 있다. sessionStorage 는 여는 창의 것을 복사해서 시작한다 |
| 이름 있는 창 | `window.open(url, 'name')`, 링크·폼의 `target="name"` 은 먼저 프레임을, 다음에 같은 그룹(서로 연 창들)의 창을 이름(`window.name` 또는 열 때의 이름)으로 찾아 그 창을 쓴다 |
| 창 기능 문자열 | `noopener`/`noreferrer` 는 관계없는 창을 연다(호출은 `null`). `width`/`innerWidth`, `height`/`innerHeight`, `left`/`screenX`, `top`/`screenY` 는 `WindowRequest` 로 호스트에 전달한다. 그 밖의 토큰은 무시한다 |
| 관계없는 창 | `noopener` 창, 링크·폼이 연 창, 사용자가 고른 새 탭·새 창은 여는 페이지와 관계가 없다: 그 페이지의 `window.opener` 는 다른 컴포넌트와 같이 Java 호스트 창(5.22)이고 자기 문서 스레드를 쓴다 |
| 파싱 중의 호출 | 문서를 아직 읽는 중에 실행되는 스크립트(인라인 스크립트 등)의 `window.open` 은 창을 열지만 관계를 맺지 못하므로 `noopener` 처럼 `null` 을 돌려준다(한계) |
| 문서 스레드 | 관계있는 창들은 문서 스레드 하나를 함께 쓴다(표준의 이벤트 루프 공유). 그래서 한 창의 긴 스크립트가 같은 그룹의 다른 창을 함께 멈추게 한다. 컴포넌트 하나를 폐기해도 나머지는 계속 동작하고, 마지막 창이 폐기되면 스레드가 끝난다 |
| 새 창의 컴포넌트 | `createPopupPanel(PopupSeed)` 가 만든다(기본 구현 `new SwingWebPanel(seed)`). **`window.open` 의 경우 스크립트의 스레드에서 불리므로** Swing 부품을 붙이거나 보이는 일은 하지 말고 `super(seed)` 를 부르는 생성자로 컴포넌트만 만든다. 씨앗 하나는 컴포넌트 하나에만 쓸 수 있다. 새 컴포넌트는 여는 컴포넌트의 쿠키 저장소(5.24), JavaScript 설정, User-Agent, 추가 헤더, 팝업 차단 설정, 기본 글꼴(5.27)을 이어받고, 재정의하지 않은 정책 메서드(`configureSsl`, `getDownloadDirectory`, 스크립트 시간 한도, 오디오 출력 팩터리, 이 절의 확장 지점)는 여는 컴포넌트에 묻는다 |
| 창을 보이기 | 스크립트가 연 창은 EDT 에서 `openPopupWindow(WindowRequest)` 로 넘긴다. 기본 구현은 여는 컴포넌트가 속한 창을 소유자로 하는 비모달 `JDialog` 에 `JScrollPane` 과 함께 보인다: 내용 크기는 요청한 크기(없으면 640x480)를 화면에 맞춘 것, 위치는 요청한 곳 또는 소유자 위, 제목은 페이지의 제목(없으면 주소)이다. 대화 상자가 닫히면(사용자, `window.close()`, 소유자와 함께) 컴포넌트를 `disposeKeepingStorage()` 로 폐기한다. 재정의한 호스트는 `request.getPanel()` 을 원하는 곳에 두거나 `request.reject()` 로 거절한다(거절한 창은 스크립트에게 닫힌 창이다) |
| 링크·폼·사용자의 요청 | 대상이 새 창을 필요로 하는 링크와 폼(`LINK`), 그리고 사용자가 고른 것(`USER`: Ctrl+클릭과 가운데 단추는 `PLACE_TAB`, Shift+클릭은 `PLACE_WINDOW`)은 EDT 에서 `openNewWindow(WindowRequest)` 로 제안한다. 기본 구현은 `false` 를 돌려주며 그러면 전과 같다: 링크·폼은 자기 문맥에서 열리고, 보조 키를 누른 클릭은 보통의 클릭이며, 가운데 클릭은 아무 일도 하지 않는다. `true` 를 돌려주는 호스트는 `request.getPanel()` 로 새 창의 컴포넌트를 얻거나(주소를 읽거나 폼을 받는다. `LINK` 창은 웹 콘텐츠가 만든 창이다) `request.getUrl()` 을 자기 컴포넌트에서 연다. DOM 에서 취소된 클릭(`click`, 가운데 단추는 `auxclick`)은 제안하지 않는다 |
| 차단 알림 | `popupBlocked(WindowRequest)` 를 EDT 에서 부른다. 기본 구현은 상태 문구와 콘솔 경고(`HOST_ERROR`, 5.20)로 알린다. 요청에는 주소, 대상 이름, 창 기능 문자열, 요청한 문서의 주소가 있다 |
| 닫기 | 페이지가 연 창(스크립트·링크·폼)은 웹 콘텐츠가 만든 창이다(5.23): 그 창의 `window.close()` 와 여는 창의 `w.close()` 가 본 창 닫기 설정과 무관하게 그 창만 닫는다. 읽는 중이어도, 아직 보이지 않았어도 닫힌다. `closeRootWindow()` 는 불리지 않고 EDT 에서 `closeOpenedWindow()` 가 불린다(기본 구현: 창을 보인 쪽이 등록한 닫기 동작을 실행하거나 컴포넌트를 폐기한다). 여는 창은 다른 오리진이 된 자기 팝업도 닫을 수 있다. 팝업은 `opener.close()` 로 호스트가 만든 여는 창을 닫을 수 없다 |
| 수명 | 여는 컴포넌트가 폐기되어도 팝업은 남고 `opener.closed` 가 `true` 가 된다. **`dispose()` 는 계약대로 프로세스 공용 localStorage 를 비우므로**, 다른 창이 남아 있을 때 창이나 탭 하나를 닫는 호스트는 `disposeKeepingStorage()` 를 쓴다: `dispose()` 와 같지만 localStorage 를 남긴다 |
| Cross-Origin-Opener-Policy | 최상위 이동의 응답이 가진 COOP 와 보이는 문서의 COOP 가 표준의 규칙(HTML 7.1.3, 처음 빈 문서의 `same-origin-allow-popups` 예외 포함)으로 그룹 전환을 요구하면 그 창은 그룹을 떠난다: `window.opener` 가 없어지고(호스트 창이 된다), 이전에 관계있던 창의 스크립트는 그 창을 닫힌 창으로 보며 메시지·이동·닫기를 할 수 없고, 이름으로도 찾지 못한다 |
| 샌드박스 | `allow-popups` 가 없는 샌드박스 문서는 전과 같이 새 창을 열 수 없다. 샌드박스 문서가 연 창은 그 샌드박스를 이어받아야 하는데 컴포넌트의 최상위 창은 샌드박스를 지닐 수 없으므로, **`allow-popups-to-escape-sandbox` 가 함께 있을 때만** 새 창을 연다(그 창은 샌드박스가 아니다). 없으면 전과 같다: `window.open` 은 `null`, 링크·폼은 자기 프레임에서 열린다(한계: 샌드박스의 상속은 구현하지 않았다) |
| 메시지 | 읽는 중인 창으로 보낸 `postMessage` 는, 새 페이지의 스크립트가 이미 실행되고 있으면 확정 전이라도 그 페이지가 받는다(파싱 중에 여는 창에 자신을 알린 페이지가 답을 받는다). 그 밖의 접근(`w.document` 등)은 확정될 때까지 이전 문서를 본다 |

`WindowRequest`: `getKind()`(`SCRIPT`/`LINK`/`USER`), `getSource()`, `getUrl()`, `getTargetName()`, `getFeatures()`, `getDocumentUrl()`, `getWidth()`/`getHeight()`/`getLeft()`/`getTop()`(없으면 -1),
`getPlace()`(`PLACE_TAB`/`PLACE_WINDOW`), `getPanel()`, `hasPanel()`, `reject()`, `isRejected()`, `isBlocked()`. EDT 에서 쓴다.

알려진 한계: (1) 처음 빈 문서의 Window 를 첫 같은 오리진 문서가 다시 쓰지 않으므로 `w = window.open(url)` 직후에 건 `w.onload` 는 새 문서에서 실행되지 않는다. (2) 처음 빈 문서의 `document.domain` 은 여는 문서의 것과 같지 않다. (3) `blob:` 주소는 만든 컴포넌트의 것이어서 팝업이 여는 창의 객체 URL 을 열 수 없다. (4) `popup` 등 나머지 창 기능과 `BarProp` 은 반영하지 않는다.

### 5.29 확장: 페이지 안 찾기 (P31-09, 확장이며 AGENTS.md 의 공개 메서드 목록에는 없다)

데스크톱 브라우저(`desktopapp`)의 찾기 막대를 위해 추가했다. 기존 메서드와 기본 동작은 바뀌지 않는다(찾기를 부르지 않으면 아무것도 달라지지 않는다).

공개 메서드: `public void find(String text, boolean matchCase, boolean forward)`, `public void clearFind()`, `public FindResult getFindResult()`.
공개 타입: `org.duckdns.hjow.swingwebpanel.FindResult`(불변: `getText()`, `isMatchCase()`, `getCount()`, `getIndex()`, `isActive()`, 상수 `NONE`).
속성: `PROPERTY_FIND_RESULT` = `"findResult"`(값은 `FindResult`).

| 항목 | 계약 |
| --- | --- |
| 스레드 | 세 메서드 모두 어느 스레드에서나 부를 수 있다. `find`/`clearFind` 는 곧바로 돌아오고, 찾기는 문서 큐에서 실행되며, 결과는 EDT 에서 `findResult` 속성 변경으로 알린다. `getFindResult()` 는 마지막으로 알린 결과이다 |
| 새 찾기 | 활성 찾기와 글이나 대소문자 구분이 다른 호출. 모든 일치를 강조하고, 보이는 영역보다 위에 있지 않은 첫 일치(`forward` 가 false 이면 보이는 영역보다 아래에 있지 않은 마지막 일치)를 현재 일치로 삼는다. 같은 렌더링에서 글만 바뀐 경우(이어 입력, 대소문자 구분 전환)에는 지금의 현재 일치가 시작한 곳부터 찾아 자리를 유지한다 |
| 이어 찾기 | 활성 찾기와 같은 글·같은 대소문자 구분의 호출. `forward` 이면 다음, 아니면 이전 일치로 가고 끝에서는 반대쪽 끝으로 돈다 |
| 현재 일치 | 다른 색으로 강조하고, 보이는 영역 밖이면 컴포넌트가 `scrollRectToVisible` 로 그곳까지 스크롤한다(`JScrollPane` 안에 있을 때). 보이는 일치는 스크롤하지 않는다 |
| 찾는 글 | 화면에 표시되는 그대로의 글이다: 접힌 공백은 한 칸, 모든 종류의 공백(줄 바꿈 없는 공백 포함)은 공백으로 친다. 인라인 요소와 자동으로 바뀐 줄에 걸친 구절을 찾는다. 다른 블록(문단, 표 셀)에 걸쳐서는 찾지 않는다. `visibility: hidden`·`display: none` 인 글과 스크립트·스타일의 글은 찾지 않는다. `text-transform` 이 바꾼 글은 바뀐 모양으로 찾는다 |
| 검색어 | 이어진 공백은 한 칸으로 줄인다. 대소문자를 구분하지 않을 때는 문자 하나씩 접어 비교한다(`ß` 와 `ss` 같은 여러 문자 대응은 같게 보지 않는다). 일치는 겹치지 않으며 최대 10,000개이다 |
| 결과 | `FindResult`: 검색어(손질한 글), 대소문자 구분, 일치 개수, 현재 일치의 번호(1 부터, 없으면 0). 같은 결과는 다시 알리지 않는다 |
| 페이지 변경 | 찾기가 활성인 동안 새 레이아웃마다 다시 찾아 강조와 개수를 갱신하고, 현재 일치의 번호를 유지한다(개수가 줄면 마지막 일치). 다른 페이지가 보이면(이동, `setContent`, `clean()`) 찾기는 끝나고 `FindResult.NONE` 을 알린다 |
| 끝내기 | `clearFind()`, 빈 글이나 공백뿐인 글의 `find`. 강조를 지우고 `FindResult.NONE` 을 알린다. 활성 찾기가 없으면 아무 일도 없다 |
| 인수와 폐기 | `find(null, ...)` 은 `IllegalArgumentException`. 폐기 뒤 `find`/`clearFind` 는 `IllegalStateException`, `getFindResult()` 는 `FindResult.NONE` |
| `clean()`/`dispose()` | `clean()` 은 페이지와 함께 찾기를 끝낸다. `dispose()` 는 찾기를 끝내고 속성 리스너를 제거한다 |
| 한계 | 폼 컨트롤 안의 글, 프레임 안의 글, 캔버스와 이미지의 글은 찾지 않는다. 낱말 단위 찾기와 정규식은 없다. 현재 일치를 문서의 선택으로 만들지 않는다 |

검증: `FindInPageTest`(C-FIND-1~5).

### 5.30 확장: 인쇄 (P31-10, 확장이며 AGENTS.md 의 공개 메서드 목록에는 없다)

데스크톱 브라우저(`desktopapp`)의 인쇄를 위해 추가했다. 컴포넌트는 프린터와 통신하지 않고 대화 상자도 보이지 않는다: 인쇄용 쪽을 만들어 주기만 하고,
프린터 선택과 인쇄 작업(`java.awt.print.PrinterJob`)은 호스트가 한다. 기존 메서드와 기본 동작은 바뀌지 않는다.

공개 메서드: `public void createPrintout(PageFormat paper, boolean printBackgrounds, PrintoutListener listener)`.
보호 메서드(확장 지점): `protected void printRequested()`.
공개 타입: `PagePrintout`(`java.awt.print.Pageable`·`Printable` 구현, 불변: `getNumberOfPages()`, `getPageFormat(int)`, `getPrintable(int)`, `print(Graphics, PageFormat, int)`,
`getTitle()`, `getUrl()`, `isBackgroundPrinted()`, `getShrinkFactor()`, `getPageBreaks()`), `PrintoutListener`(`printoutReady(PagePrintout)`).

| 항목 | 계약 |
| --- | --- |
| 스레드 | `createPrintout` 은 어느 스레드에서나 부를 수 있고 곧바로 돌아온다. 배치는 문서 큐에서 만들고 리스너는 EDT 에서 한 번 불린다. `PagePrintout` 은 불변이며 어느 스레드에서나 여러 번 그릴 수 있다 |
| 결과 | 보이는 페이지의 스냅샷이다. 만든 뒤 페이지가 바뀌거나 컴포넌트가 폐기되어도 인쇄물은 그대로이다. 배치하는 동안 페이지가 교체되었거나 컴포넌트가 폐기되었거나 배치가 실패하면 리스너는 `null` 을 받는다. 문서가 없는 페이지(`about:blank`)는 빈 쪽 하나이다 |
| 매체 | 인쇄용 스타일은 같은 스타일 시트를 `print` 매체로 다시 계산한다(`@media print` 적용, `@media screen` 제외, 미디어 질의의 뷰포트는 쪽 영역). 화면의 스타일, 레이아웃, 전환·애니메이션, 스크롤 위치, 확대 비율은 바뀌지 않고, 확대 비율은 인쇄물에 영향을 주지 않는다 |
| 용지와 쪽 영역 | 호스트가 넘긴 `PageFormat` 의 용지 크기·방향과 인쇄 가능 영역(기본 여백)을 쓴다. 문서의 `@page` 규칙이 이를 바꾼다: `size`(길이, 용지 이름, `landscape`/`portrait`)는 쪽의 크기를, `margin` 은 그 변의 여백을 정한다(`:first`, `:left`, `:right` 선택자와 구체성 적용. 첫 쪽은 오른쪽 쪽이다). 여백은 쪽의 90% 를 넘지 않게 줄인다. 쪽마다 자기 `PageFormat` 을 가진다(`getPageFormat(i)`): 용지 크기와, 인쇄 가능 영역으로서의 쪽 영역. 가로가 더 긴 쪽은 `LANDSCAPE` 형식이다 |
| 배치 | 문서를 첫 쪽의 쪽 영역 폭으로 한 번 배치한다(1 CSS 픽셀 = 0.75 포인트). 내용이 쪽 영역보다 넓으면 폭에 맞게 줄인다(`getShrinkFactor()`, 0.4 까지) |
| 쪽 나눔 | 강제 나눔: `break-before`/`break-after` 의 `page`, `always`, `all`, `left`, `right`, `recto`, `verso`(별칭 `page-break-*: always` 포함)는 그 상자의 가장자리에서 쪽을 끝낸다. 그 밖에는 쪽 높이에서 끝내되 줄 상자, 치환 요소(이미지, 캔버스, 폼 컨트롤), 표의 행, 변환이 있는 상자 안에서는 끝내지 않는다. 쪽 높이가 허락하면 `break-inside: avoid`(`avoid-page`) 상자, 블록의 처음 `orphans` 줄과 마지막 `widows` 줄, `break-after`/`break-before: avoid` 로 묶인 이웃을 가르지 않는다. 쪽보다 큰 것은 쪽 높이에서 자른다. 마지막 쪽은 내용과 함께 끝난다(내용 없는 뒤쪽 여백만으로 쪽을 만들지 않는다) |
| 내용의 이동 | 쪽을 나눠도 내용을 옮기지 않는다: 쪽은 배치의 한 띠를 보이고, 일찍 끝난 쪽의 나머지는 비운다. 상자의 테두리와 배경은 쪽 경계에서 잘린다(`box-decoration-break: slice`). 쪽 경계의 여백은 줄이지 않는다 |
| 고정 배치 | `position: fixed` 상자는 쪽마다 그 쪽 영역의 위쪽을 기준으로 다시 그려진다 |
| 배경 | `printBackgrounds` 가 false 이면 배경색, 배경 이미지, 상자 그림자를 그리지 않는다(글자, border, 이미지, 캔버스는 그린다). `print-color-adjust: exact` 인 상자는 그린다. true 이면 모두 그리고, 캔버스(루트나 body)의 배경색은 쪽마다 쪽 영역 전체를 채운다 |
| 그리기 | `print(Graphics, PageFormat, int)` 은 그래픽스의 원점을 용지의 왼쪽 위, 단위를 포인트로 보고 그 쪽의 쪽 영역 안에만 그린다. 형식 인수는 쓰지 않는다. 없는 쪽은 `NO_SUCH_PAGE`. 글자는 글꼴 윤곽으로 그려진다(프린터나 PDF 에서 벡터) |
| 이벤트 | 배치 전에 최상위 문서의 window 가 `beforeprint` 를, 배치 직후에 `afterprint` 를 받는다(문서 큐, 신뢰 이벤트, 버블링·취소 없음). `beforeprint` 리스너가 바꾼 문서가 인쇄된다. 스크립트가 꺼진 문서에는 이벤트가 없다 |
| `window.print()` | 호출은 곧바로 `undefined` 를 돌려주고, 컴포넌트는 조금 뒤 EDT 에서 `printRequested()` 를 부른다. 기본 구현은 아무것도 하지 않는다(인쇄를 지원하기 전의 동작과 같다). 프레임의 `print()` 도 최상위 컴포넌트의 `printRequested()` 로 온다 |
| 인수와 폐기 | 용지나 리스너가 null 이면 `IllegalArgumentException`. 폐기 뒤 `createPrintout` 은 `IllegalStateException` |
| 한계 | 쪽 여백 상자(`@top-center` 등)의 내용, `page` 속성의 이름 있는 쪽, `marks`/`bleed`, 쪽 번호 카운터는 그리지 않는다. 표의 머리글 행을 쪽마다 되풀이하지 않는다. 프레임의 내용은 화면에 그려진 그대로 그 상자에 인쇄되며 프레임 안에서는 쪽을 나누지 않고, 프레임의 문서에는 인쇄 이벤트가 가지 않는다. 다단·flex·grid 안의 내용도 한 띠로 잘린다. `contain-intrinsic-size: auto` 가 기억하는 크기는 인쇄용 배치가 덮어쓸 수 있다. 쪽 수는 10,000 까지 |

검증: `PrintoutTest`(C-PRINT-1~6). 모든 시험은 쪽을 이미지에만 그린다.

### 5.31 확장. 선택 TLS 1.3·1.2 모듈 (P32)

| 메서드 | 계약 |
| --- | --- |
| `public static boolean isTls13ModuleAvailable()` | 컨텍스트 클래스 로더, 라이브러리 클래스 로더 순서로 선택 모듈의 진입점을 확인한다. |
| `public void setTls13ModuleEnabled(boolean enabled)` | 어느 스레드에서나 호출할 수 있다. 새 HTTPS 연결부터 적용하고 값이 바뀌면 EDT에서 속성 알림을 보낸다. 모듈을 불러오거나 초기화할 수 없는 상태에서 켜거나, 폐기 뒤 변경하려 하면 `IllegalStateException`을 던진다. 모듈 초기화에 실패하면 이전 설정을 유지한다. |
| `public boolean isTls13ModuleEnabled()` | 이 컴포넌트의 설정을 반환한다. `clean()`은 값을 유지한다. `dispose()`와 `disposeKeepingStorage()` 뒤에는 `false`다. |

라이브러리 기본값은 JRE 경로다. 선택 모듈은 별도 `swingwebpanel-tls13.jar`를 클래스패스에 넣고 켠다.
스크립트가 연 창은 연결할 때 여는 쪽의 `configureSsl` 정책을 따른다. 여는 쪽을 폐기해도 열린 채 남은 창에는 마지막 SSL 정책이 적용된다.
모듈의 기본 신뢰는 2026-11-28에 고정한 Mozilla CCADB 루트 목록이다. 목록은 자동 갱신하지 않으며 OCSP, CRL, OneCRL을 조회하지 않는다.
P-256/P-384 ECDH는 상수 시간 구현이 아니며 세션 재개를 지원하지 않는다. 신뢰 저장소를 교체하려면 호스트가 모듈 팩터리를 직접 구성한다.

P33부터 기본 TLS 1.3 연결은 RFC 10024의 `X25519MLKEM768`을 우선 제안하고 고전 그룹을 함께 제공한다. `Tls13Config.withGroups`는 `SecP256r1MLKEM768`과 `SecP384r1MLKEM1024`도 받는다.
독립 HTTPS 요청에서 하이브리드 키 교환을 필수화하려면 TLS 1.3만 허용하고 하이브리드 그룹만 지정한다. SwingWebPanel의 선택 모듈은 기본 호환 설정을 쓰며 8절의 재시도 정책을 따른다.
모듈은 TLS 1.3 서버 인증에 순수 ML-DSA-44·65·87을 추가로 제안한다. 인증서는 RFC 9881, 서버 CertificateVerify는 `draft-ietf-tls-mldsa-06`을 따른다. TLS 1.2의 핸드셰이크 서명은 기존 RSA·ECDSA 범위를 유지한다. 그룹 설정은 키 교환에 적용되며 인증서 검증에는 같은 팩터리의 신뢰 저장소를 쓴다.

### 5.32 확장. 선택 CPU 비디오 모듈 (P34)

- `SwingWebPanel.isVideoModuleAvailable()`은 컴포넌트의 클래스패스에 비디오 공급자가 있는지 반환한다.
- `setVideoModuleEnabled(boolean)`은 새 미디어 리소스 선택에 적용된다. 기본값은 꺼짐이다. 켤 때 공급자를 찾을 수 없거나 컴포넌트가 폐기되었으면 `IllegalStateException`이다. 이미 진행 중인 선택은 해당 선택에 사용한 공급자로 실행된다. 활성화 뒤 기존 문서의 리소스를 새로 선택하려면 `refresh()`를 쓰거나 요소의 `load()`를 호출한다.
- `isVideoModuleEnabled()`은 현재 설정을 반환한다. `clean()` 뒤 유지된다. `dispose()` 뒤에는 false다.
- 선택 JAR를 브라우저 합본 또는 브라우저와 스크립트 엔진 JAR가 있는 실행 클래스패스에 추가한다. 지원 범위의 VP8, AV1 Main 및 VP9 Profile 0·2 SDR WebM에서 키·인터 프레임 재생 및 탐색을 지원한다. 유효한 영상의 오디오가 있으면 첫 Opus·Vorbis 트랙을 기존 Java Sound 출력 경로에 연결한다. [형식과 한도](../video/README.md)

### 5.33 확장. 작성자 컨텍스트 메뉴 (P35-12)

- 플랫폼의 포인터 메뉴 조작은 대상 요소에 `contextmenu`를 보낸다. 취소하지 않았고 `contextmenu` 속성으로 연결된 메뉴가 있으면 메뉴에 취소 가능한 `RelatedEvent`인 `show`를 보낸다. `show.relatedTarget`은 요청한 요소다. `show`의 리스너가 바꾼 항목까지 Swing 팝업에 반영한다.
- 메뉴 키와 Shift+F10은 취소되지 않은 첫 `keydown`에서 포커스된 요소에 같은 요청을 보낸다. 이벤트의 `pointerId`는 -1, `pointerType`은 빈 문자열이다. 표시 위치는 포커스 상자의 왼쪽 아래를 프레임과 확대 배율에 맞춰 변환하며 뷰포트 안으로 제한한다.
- 선택은 문서 큐에서 명령에 신뢰된 `click`을 보낸다. 취소하지 않은 체크박스와 라디오의 기본 동작을 적용한다. 메뉴가 다시 요청되거나 주 문서를 교체하면 이전 메뉴의 선택은 무효가 된다. 페이지 교체, `clean()`, `dispose()` 때 열린 팝업을 닫는다.
- `protected JPopupMenu createContextMenu(JPopupMenu authorMenu, int x, int y)`를 EDT에서 부른다. `x`, `y`는 컴포넌트 기준 Swing 픽셀이다. 작성자 메뉴가 없거나 취소된 경우 `authorMenu`는 null이다. 기본 구현이 반환하는 작성자 팝업은 컴포넌트가 화면에 표시될 때 연다. 호스트는 자체 항목을 더하거나 자체 팝업을 반환할 수 있다.
- `protected JPopupMenu createContextMenu(JPopupMenu authorMenu, String link, int x, int y)`는 포인터가 가리킨 링크 또는 포커스된 요소를 포함한 링크를 전달한다. 기본 구현은 세 인수 메서드에 위임한다. 데스크톱 앱은 작성자 항목을 앞에 두고 링크와 편집 명령을 같은 팝업에 덧붙인다. 요청 취소와 원문 보기 항목은 5.39절의 동작을 따른다.
- 작성자 항목의 `icon`은 문서의 기준 URL과 이미지 리소스 정책을 따른다. 팝업을 먼저 열고, 이미지가 준비되면 첫 프레임을 원래 비율로 최대 16픽셀 범위에 그린다. 실패한 아이콘은 생략하고 항목 이름과 선택 동작을 제공한다.
- HTML5 Last Call의 `command`와 HTML 5.1의 `menuitem`을 같은 메뉴에서 사용할 수 있다. 두 요소의 체크·라디오 상태는 각각 해당 판본의 순서로 갱신한다. `command`는 클릭 전에 갱신하고 같은 요소 유형의 형제끼리 라디오 그룹을 이룬다.
- 명시적으로 지정한 `context`·`popup` 메뉴에는 옛 규칙의 링크와 단추 명령도 들어갈 수 있다. `li`와 `label`은 자식 명령의 순서를 보존한다. 링크와 단추를 선택하면 일반 페이지의 화면 입력과 같은 이동·폼 동작을 실행한다.
- 옛 메뉴의 체크·라디오 입력과 선택 목록은 실제 폼 상태를 표시한다. 단일 선택지의 명령은 기존 선택을 바꾸고 다중 선택지의 명령은 해당 항목을 전환한다. 상태가 바뀌면 `input`, `change`를 순서대로 전달한다.
- `menu type=toolbar`의 명령 상자는 Tab으로 포커스하고 포인터·Enter·Space로 활성화한다. 이름 있는 하위 메뉴는 상자 아래에 작성자 드롭다운을 연다. `click`이나 `show`를 취소하면 드롭다운이 열리지 않는다.
- 도구 모음은 이름 없는 그룹과 선택 목록을 펼치고 구분선을 정리한다. 선택지를 도구 모음에서 활성화해도 원래 HTML 입력 또는 옵션 상태가 바뀐다. 이름 있는 옵션 그룹은 자체 드롭다운으로 표시한다.

### 5.34 HTML 접근 키 (P35-13)

- `accesskey`의 후보 중 사용 가능한 ASCII 문자·숫자를 골라 Alt+Shift 단축키를 문서별로 할당한다. `accessKey`는 원래 속성을 반영하며 `accessKeyLabel`은 실제 할당한 조합을 반환한다. 먼저 할당된 조합은 다른 요소의 추가나 속성 변경 때 유지된다.
- 포커스된 문서가 취소되지 않은 첫 키 누름을 처리한다. 일반 입력과 AltGr는 기존 경로로 처리한다. 텍스트 입력 등은 포커스를 받고 링크·단추·체크박스·독립된 옛 `command`는 활성화된다. 숨겨진 일반 요소와 비활성 요소에는 접근 키를 실행하지 않는다.
- 이전 초안의 `label`·`legend` 명령은 지정된 원래 컨트롤에 접근 키를 전달한다. `document.commands`는 ID가 있는 명령 요소의 실시간 컬렉션이다. 독립된 `command`의 `click()`은 상태를 먼저 변경하고 합성 `click`을 보낸다.

### 5.35 확장. 문서 아이콘 (P35-16)

- `getPageIcon()`은 현재 확정된 최상위 문서가 선언한 `link rel=icon`에서 선택한 불변 `javax.swing.Icon`을 반환한다. 어느 스레드에서나 조회할 수 있다. 아이콘은 첫 프레임을 16×16 픽셀 안에 종횡비와 투명도를 유지해 표시한다.
- 새 문서를 요청한 동안에는 확정된 문서의 아이콘을 반환한다. 문서 교체 뒤에는 새 문서의 아이콘이 읽힐 때까지 null을 반환한다. 적용할 아이콘이 없거나 `clean()`·`dispose()`가 실행된 경우도 null이다. 하위 프레임은 최상위 문서의 아이콘을 바꾸지 않는다.
- 값이 바뀌면 `PROPERTY_PAGE_ICON` (`"pageIcon"`)을 EDT에서 전달한다. 리스너의 이전 값과 새 값은 `Icon` 또는 null이다. 데스크톱 브라우저는 이 값을 각 탭 제목 옆에 표시한다.

### 5.36 선행 리소스 요청 (P35-16-c)

- `rel=prefetch`의 HTTP(S) 주소는 문서 표시를 준비한 뒤 문서별로 한 번에 하나씩 요청한다. HTML5 2014의 `link`·`a`·`area`를 지원한다. HTTP 변형과 재사용 여부에는 일반 캐시 정책을 적용한다. 요청은 `Sec-Purpose: prefetch`를 사용한다.
- `link`에는 HTTP 응답이 오면 `load`, 전송 또는 CORS에 실패하면 `error`를 신뢰 이벤트로 전달한다. `crossorigin`을 읽고 교차 오리진 자격 증명은 명시적인 `use-credentials`에서만 허용한다.
- 선행 요청은 문서 load와 진행률의 완료 조건에 넣지 않는다. 문서가 폐기되면 남은 요청과 이벤트를 취소하고, `clean()`은 채워 둔 HTTP 캐시도 비운다.
- `link rel=preload as=image`는 MIME·미디어를 확인하고 `imagesrcset`과 `imagesizes`로 현재 화면의 후보를 고른다. URL·요청 목적·CORS·자격 증명이 일치한 첫 이미지 요청은 진행 중인 가져오기 또는 완료된 응답을 공유한다. HTTP `no-store`여도 같은 문서에서만 선행 응답을 소비할 수 있다.
- `as=style`과 `as=font`도 일치하는 CSS 스타일시트 및 글꼴 요청이 소비한다. 스타일시트 링크가 CORS를 지정하면 응답의 허가를 검사한다. CSS 글꼴은 익명 CORS 모드를 사용하므로 선행 링크의 `crossorigin`이 같은 모드여야 선행 응답을 재사용한다.
- `as=script`는 스크립트 파일을 미리 읽어 둔다. 고전 스크립트와 모듈은 목적과 모드가 일치하면 그 응답을 소비하며 각자의 파서 대기, CORS 및 모듈 MIME 검사로 실행 여부를 결정한다.
- `as=fetch`와 `as=track`의 일치 응답을 Fetch의 일반 GET과 텍스트 트랙 요청에서 소비한다. Fetch의 자격 증명 모드와 텍스트 트랙을 소유한 미디어의 `crossorigin` 모드가 선행 요청과 일치해야 한다. 명시적 요청 헤더, 별도 캐시·참조·리디렉션 정책 및 다른 메서드의 Fetch는 원래 전송 경로를 쓴다. 소비자가 중단되어도 문서 소유 선행 요청의 결과는 링크에서 관찰할 수 있다.
- 최종 HTTP 응답의 `Link` 헤더도 `rel=preload`를 선언할 수 있다. 상대 대상은 응답의 최종 주소로 해석하며 앞선 파싱 단계에서 등록한다. 여러 링크, 인용 매개변수, 미디어·MIME·반응형 후보와 참조 정책을 처리한다. 헤더에서 받은 선언은 DOM 요소를 만들지 않는다.
- `HTMLLinkElement`의 `as`, `crossOrigin`, `referrerPolicy`, `fetchPriority`는 열거 속성의 상태를 반영한다. `relList.supports()`는 실제 처리하는 관계를 답한다. `blocking`은 라이브 토큰 목록으로 노출한다.
- 선행 링크의 `integrity`는 SHA-256·SHA-384·SHA-512 중 선언한 가장 강한 계열로 응답을 검증한다. Fetch 소비자가 지정한 무결성 집합은 선행 요청의 집합과 같아야 하며, 소비자가 무결성을 생략한 경우 일치한 선행 응답의 성공 또는 실패를 그대로 받는다. 다른 무결성 집합을 요구하면 그 요청의 네트워크 결과를 따로 검증한다.
- 외부 고전 스크립트 및 모듈 진입 `script`의 `integrity`도 같은 방식으로 선행 응답을 비교하고 코드 실행 전에 받은 바이트를 검증한다. 서로 다른 무결성 집합을 가진 모듈 진입 요청은 같은 가져오기 상태를 공유하지 않는다.
- 외부 스타일시트의 `integrity`는 스타일을 디코딩하기 전에 검사한다. `integrity`나 `crossorigin`이 바뀌면 링크를 새 조건으로 평가한다. 검증에 실패한 시트는 적용되지 않으며, `@import`에는 이를 불러온 링크의 해시를 전달하지 않는다.
- 직접 HTTP(S) 탐색에서는 같은 오리진이 이어지는 구간마다 첫 HTTP 103의 `Link` 선행 대상에 최종 응답 전에 요청을 보낸다. 주소를 정보 응답에 상대적으로 해석하고 `as`, `type`, `crossorigin`, `integrity`를 적용한다. 같은 오리진의 최종 문서가 조건에 맞는 응답을 소비한다. 조건부 응답의 저장 원문과 오리진이 있는 프레임에서도 같은 인계를 적용한다. 오리진 변경, 실패, 다운로드, 탐색 취소는 보관 응답과 남은 요청을 폐기한다. 최종 문서의 삽입 정책이 다르면 그 정책으로 일반 요청을 평가한다. 불투명 오리진 프레임과 명시적으로 지정한 다운로드는 정보 응답을 읽되 선행 요청을 시작하지 않는다.
- 정보 응답의 `Content-Security-Policy` 헤더는 선행 리소스의 목적별 소스 목록을 적용한다. 스킴, 호스트, 포트, 최초 경로 및 같은 오리진을 확인하며 리디렉션 구간은 다음 요청을 보내기 전에 평가한다. 복수 적용 정책은 각각 통과해야 한다. 103이 막은 최초 요청은 선행 캐시에 넣지 않는다.
- 최종 HTTP 문서의 CSP는 하위 리소스 요청과 일치 선행 응답의 최초 및 최종 주소에 적용한다. 정책에 맞는 응답은 그대로 소비한다. 금지된 일반 요청은 네트워크에 보내지 않으며, 보관한 응답은 원문·스타일·스크립트에 넘기지 않는다. 프레임 주소는 요청한 부모 문서의 정책으로 확인한다.
- 외부 고전 및 모듈 진입 스크립트는 요소의 nonce·무결성·파서 삽입 조건으로 현재 정책을 평가한다. 외부 스타일시트는 링크 nonce가 바뀌면 다시 평가한다. 선행 링크의 `load`와 `error`는 본문을 복사하지 않고도 최종 문서의 주소 정책과 실제 가져오기 결과를 반영한다.

### 5.33 호스트 콘텐츠 보안 정책 (P36-01)

- `setContentSecurityPolicy(String)`는 각 컴포넌트에 추가 강제 정책을 설정한다. `getContentSecurityPolicy()`는 현재 설정 문자열을 반환한다. `resetContentSecurityPolicy()`와 빈 문자열 설정은 기본값인 빈 문자열을 선택한다. `SwingWebPanel.validateContentSecurityPolicy(String)`는 컴포넌트 없이도 같은 형식을 검사하고 양 끝 공백을 제거한다.
- 입력은 지원하는 소스 목록 지시어의 조합이다. `default-src`, `child-src`, `connect-src`, `font-src`, `frame-src`, `frame-ancestors`, `img-src`, `media-src`, `object-src`, `script-src`·`script-src-elem`·`script-src-attr`, `style-src`·`style-src-elem`·`style-src-attr`, `worker-src`를 받는다. 세미콜론은 지시어, 쉼표는 독립 정책을 구분한다. 잘못된 문법, 지원하지 않는 지시어, 반복 지시어 및 null은 `IllegalArgumentException`이다. 잘못된 입력은 기존 값을 보존한다.
- 호스트 정책은 서버 및 meta의 강제 정책들과 모두 충족해야 한다. 서버의 보고 전용 정책은 자신의 보고 처분을 유지한다. 각 최상위 탐색이 시작될 때 설정을 복사해 문서·하위 프레임·object·워커 및 103 선행 요청에 적용한다. 새로고침, 이력 이동, 직접 콘텐츠 설정도 설정을 새로 복사한다. 새 팝업은 생성 컴포넌트의 설정을 복사한다.
- 호출은 EDT와 일반 스레드에서 가능하다. 이미 시작한 탐색은 복사한 값으로 진행한다. `clean()`은 컴포넌트 설정을 유지한다. 폐기 뒤 변경은 `IllegalStateException`이며 조회는 마지막 설정을 반환한다.

### 5.34 스크립트 실행 모드와 호스트 허용 목록 (P36-02)

- `new ScriptExecutionPolicy(Mode, Collection<String>)`는 설정의 불변 복사본을 만든다. `setScriptExecutionPolicy(ScriptExecutionPolicy)`·`getScriptExecutionPolicy()`로 컴포넌트마다 설정한다. `ScriptExecutionPolicy.DEFAULT`로 기본값을 복원할 수 있다.
- `DEFAULT`는 기존 JavaScript 스위치를 따른다. `BLOCK_ALL`은 모든 문서의 스크립트 실행을 제한한다. `ALLOW_LIST`는 목록에 있는 실제 문서 호스트만 허용한다. 빈 목록은 모든 문서를 차단한다. 기존 `setJavascriptEnabled(false)`와 프레임 샌드박스도 각각 충족해야 한다.
- 도메인은 대소문자, IDN의 ASCII 표현과 끝점 하나를 정규화한다. IPv4는 네 십진 옥텟, IPv6은 대괄호 유무와 축약 표기를 정규화한다. 포트와 DNS 조회 결과에 독립적으로 호스트 이름 자체를 비교한다. URL, 포트, 와일드카드 및 IPv6 영역 식별자는 입력 오류다. 하위 도메인은 각각 등록한다.
- 리디렉션 후 문서 및 팝업의 최종 주소와 각 프레임의 주소를 확인한다. 빈 문서·srcdoc·blob은 얻은 오리진을 기준으로 확인한다. 오리진 상속을 받지 못한 로컬 문서에는 허용할 호스트가 없다. 워커는 허용된 문서가 시작하며, 해당 문서의 실행을 취소할 때 함께 종료된다. 불허 문서에서도 HTML과 스타일은 표시한다.
- 제한을 강화하면 현재 및 파싱 중인 불허 문서의 작업을 취소한다. 설정으로 다시 허용한 문서는 다음 탐색이나 새로고침에서 실행을 시작한다. 팝업은 여는 컴포넌트의 설정을 복사한다. 변경은 EDT와 일반 스레드에서 가능하고 `clean()`은 설정을 유지한다.

### 5.37 운영체제 파일 드래그 앤 드롭 (P37)

- 운영체제가 AWT 파일 목록을 제공하는 경우, 파일 입력란(<code>input type="file"</code>)에 놓아 선택할 수 있다. `multiple`이 없는 입력란은 읽을 수 있는 첫 파일을 쓴다. 폼 선택이 바뀌면 신뢰된 `input`과 `change`를 보낸다. 제출은 페이지나 사용자가 기존 방식으로 실행한다.
- 페이지에서 드롭 영역을 만들려면 `dragover`를 취소해 복사를 수락하고 `drop`에서 `event.dataTransfer.files` 또는 `items[i].getAsFile()`을 읽는다. 파일 입력란의 기본 선택도 `drop` 취소로 막을 수 있다. 호버에서는 시스템이 제공한 파일 목록 형식만 표시하며 파일 목록은 비어 있다. `drop`이 끝나면 데이터 전달 객체와 실시간 목록을 비우며, 처리기에서 얻은 개별 `File`은 계속 사용할 수 있다.
- 파일은 복사 동작으로 받는다. 로더 스레드가 한 번의 드롭에서 일반 파일을 설정 한도(기본 합계 64 MiB)까지 임시 스냅샷으로 확보하며 읽을 수 없거나 한도를 넘는 항목을 건너뛴다. 페이지에는 이름, 내용, MIME 타입과 수정 시각이 전달된다. 경로는 노출하지 않는다. `accept`는 파일 선택기에서 사용하는 형식 힌트이며, 드롭된 파일 형식 검증은 페이지와 서버에서 한다.
- 실제 AWT 드롭 대상은 화면이 있는 환경의 `SwingWebPanel`에 설치한다. 컨트롤을 담은 문서나 프레임이 교체되면 예약한 드롭을 적용하지 않는다. 데스크톱 앱의 탭과 팝업은 같은 컴포넌트를 사용한다.

### 5.38 파일 읽기 한도 설정 (P38-03)

- `new FileReadLimits(maxFileBytes, maxDropBytes)`의 두 값은 각각 1부터 `Long.MAX_VALUE`까지의 바이트 수다. 값 하나라도 1 미만이면 `IllegalArgumentException`이다. `FileReadLimits.DEFAULT`는 각 값 64 MiB다. `getMaxFileBytes()`와 `getMaxDropBytes()`로 값을 읽는다.
- `SwingWebPanel.setFileReadLimits(FileReadLimits)`는 컴포넌트별 설정을 변경한다. `getFileReadLimits()`는 현재의 불변 설정을 반환하고 `resetFileReadLimits()`는 기본값을 적용한다. null 입력은 `IllegalArgumentException`, 폐기 뒤 변경은 `IllegalStateException`이다. 호출은 EDT와 일반 스레드에서 가능하다. `clean()`은 설정을 유지하고 새 팝업은 생성자의 설정으로 시작한다.
- 파일당 한도는 선택기와 드롭에 모두 적용하고 합계 한도는 드롭 한 번에 적용한다. 선택기를 열기 전 또는 네이티브 드롭의 파일 목록을 받았을 때 값을 확보한다. 이미 시작한 읽기는 그 값을 사용한다. 선택하거나 놓은 순서에서 한도를 넘거나 읽을 수 없는 파일을 건너뛴다. 읽을 수 있는 파일이 없으면 기존 선택을 보존한다.
- HTML multipart 폼과 Fetch·XHR의 Blob 및 FormData 전송은 선택·드롭에서 확보한 비공개 임시 파일을 연결로 순차 복사한다. 각 파일은 일정한 크기의 버퍼로 읽고, 307·308로 이동하면 확보한 바이트를 다시 보낸다. 한도를 늘리면 임시 디스크 사용량과 파일 선택·전송 시간이 늘 수 있다. 서버와 프록시의 업로드 한도도 적용된다.
- Fetch에서 Blob·FormData로 만든 `Request`와 복제본은 같은 변경 불가 본문에 독립적으로 접근한다. `request.body.getReader()`는 최대 64 KiB씩 읽는다. `bytes()`, `text()`, `formData()` 등 본문 전체를 변환하는 메서드는 이 요청 본문이 16 MiB를 넘으면 `RangeError`로 거부한다. 이 한도는 업로드 전송 크기에 적용되지 않는다.

### 5.39 기본 컨텍스트 메뉴와 소스 보기 (P57)

- 기본 항목은 포인터의 팝업 트리거와 메뉴 키·Shift+F10으로 요청한다. 페이지가 `contextmenu`를 취소하면 메뉴를 열지 않는다. 이벤트 리스너가 등록되어 있고 취소하지 않은 경우에도 기본 항목을 제공한다. 작성자 메뉴의 `show` 취소는 작성자 항목에만 적용한다.
- 독립 오디오·비디오 문서에는 **다운로드**를 제공한다. 미지원 비디오의 대체 표시에서도 같은 주소를 저장할 수 있다. 재생 막대의 다운로드 버튼과 포커스 D 키도 공통 Swing 팝업을 열며 페이지 상태를 유지한다.
- HTML·XHTML과 텍스트 문서의 기본 항목은 **소스 보기**다. 프레임 안에서는 해당 프레임에 확정된 원문을 연다. 작성자 항목과 같은 팝업에 있으며, 링크 항목은 데스크톱 앱이 같은 팝업에 덧붙인다. 다른 메뉴 요청이나 주 문서·프레임 이동으로 선택 대상이 바뀌면 이전 메뉴의 명령은 무효다.
- 기존 두 `createContextMenu` 보호 메서드의 입력은 확정된 작성자 팝업이다. 브라우저 기본 항목의 사용 여부는 `protected boolean isDefaultContextMenuEnabled()`를 EDT에서 재정의한다. 기본값은 true다. `contextmenu`가 취소되면 기존 훅의 반환값과 관계없이 팝업을 표시하지 않는다.
- `public void showSource()`는 호출할 때 확정된 최상위 문서의 주소, MIME 및 `getContent()` 원문을 캡처해 EDT에서 창을 연다. 네이티브 화면이 없는 환경에서는 아무 동작도 하지 않으며, 폐기된 컴포넌트에서 호출하면 `IllegalStateException`을 던진다. 데스크톱의 소스 메뉴와 Ctrl+U도 이 메서드를 호출한다.
- `protected JDialog createSourceWindow(Window owner, String url, String mimeType, String source)`는 EDT에서 호출된다. 창을 생성해 반환하거나 null로 표시를 생략할 수 있다. 패널이 새 소스 창을 열 때 기존 창을 닫으며, `dispose()` 시에도 열린 창을 닫는다. 열린 창의 내용은 해당 시점의 스냅샷을 유지한다.
- 원문은 평문, 고정폭 글꼴과 줄 번호로 표시한다. 줄바꿈 전환, 대소문자 지정 찾기·다음·이전·일치 수와 선택한 결과 강조, 복사·모두 선택, UTF-8 저장을 지원한다. 긴 원문은 표시 구간을 나눠 Swing 배치 비용을 제한한다. 전체 원문을 검색하고 저장할 수 있으며, 구문 강조는 적용하지 않는다.

### 5.40 독립 오디오와 비디오 플레이어 (P59)

- `org.duckdns.hjow.swingwebpanel.player.AudioPlayer`와 `VideoPlayer`는 공통 `MediaPlayerPanel`을 상속하는 Swing 컴포넌트다. 기본 생성자는 개별 쿠키 저장소를 만들고 `(CookieJar)` 생성자는 SwingWebPanel과 쿠키를 공유한다. 공유 저장소의 수명은 플레이어와 독립적이다.
- `setSource(String)` 또는 `setSource(File)`로 원본을 지정한다. `getSource()`는 설정한 주소를 반환한다. HTTP·HTTPS·FTP·file·classpath를 지원한다. 문서 오리진에 속하는 객체 URL은 독립 컴포넌트에서 열 수 없다. null, 잘못된 주소와 미지원 스킴은 호출 시 `IllegalArgumentException`이다.
- `play()`, `pause()`, `stop()`, `seek(double seconds)`를 제공한다. 새 원본은 정지 상태로 준비한다. 읽는 동안의 재생과 탐색은 원본이 준비되면 적용하며 정지는 처음 위치를 선택한다. 음수나 유한하지 않은 탐색 값은 거부한다. 길이를 모르면 `getDuration()`은 NaN을 반환하고 위치는 `getPosition()`에서 초 단위로 조회한다.
- `setVolume`/`getVolume`의 범위는 0~1이고 음소거는 `setMuted`/`isMuted`, 반복은 `setLoop`/`isLoop`다. `setControlsVisible`/`isControlsVisible`, `setDownloadButtonVisible`/`isDownloadButtonVisible`을 제공한다. 기본 컨트롤은 Swing 단추·진행 슬라이더·음량·시간 표시이며 키보드 탐색을 지원한다. `download()`는 현재 주소에 대해 공통 Swing 다운로드를 시작한다.
- `getState()`는 `IDLE`, `LOADING`, `READY`, `PLAYING`, `PAUSED`, `ENDED`, `ERROR`, `DISPOSED` 중 하나를 반환한다. `getErrorMessage()`는 현재 오류 설명 또는 빈 문자열이다. `addPlayerListener`와 `removePlayerListener`는 `PlayerEvent` 상태 전환을 EDT에서 통지한다.
- `setUserAgent`/`getUserAgent`, `addHeaders`/`getHeaders`, 보호 메서드 `configureSsl(HttpsURLConnection)`와 선택 TLS 설정은 브라우저와 같은 계약을 따른다. `VideoPlayer`는 `isVideoModuleAvailable()`, `setVideoModuleEnabled(boolean)`, `isVideoModuleEnabled()`을 제공한다. 기본값은 꺼짐이다. 모듈 또는 형식이 미지원이면 재생 영역에 대체 상태를 표시한다.
- 공개 메서드를 EDT와 일반 스레드에서 호출할 수 있고 네트워크·복호는 별도 스레드에서 실행한다. Swing의 크기·그리기 같은 부모 클래스 동작은 Swing 스레드 규칙을 따른다. `dispose()`는 반복 가능하며 원본·재생기·다운로드와 리스너를 해제한다. 폐기 뒤 변경 메서드는 `IllegalStateException`이고 조회는 폐기 상태를 반환한다.
- 길이가 알려져 있고 스풀로 받는 PCM WAV·AIFF·AU는 수신 중에 재생할 수 있다. 다른 입력은 본문 수신이 끝난 뒤 연다. 출력 장치 오류 뒤 장치를 사용할 수 있게 되면 `play()`를 다시 호출할 수 있다. 비디오 활성화 설정은 다음 원본부터 적용하며 모듈을 불러올 수 없는 상태에서 활성화하면 `IllegalStateException`을 반환한다.

### 5.41 직접 연 텍스트와 미디어 주소 (P58)

- `text/plain`, CSV, JSON, XML과 로그는 수신 문자열을 텍스트 문서에 표시한다. XHTML 루트가 있는 XML은 XHTML을 사용한다. 텍스트는 BOM, HTTP 문자셋, XML의 선언을 해당 형식에 맞춰 해석한다. 원문 조회와 소스 보기는 디코딩한 수신 문자열을 보존한다.
- 표시할 수 있는 오디오·비디오는 최상위 문서, iframe 또는 팝업에 조작부와 함께 표시한다. 조작부에 재생·일시정지, 탐색과 다운로드가 있다. 재생기에 처음 전달하는 데이터는 탐색 응답의 본문이다. 미지원 오디오와 첨부 응답은 다운로드 판정을 따르고, 비디오 모듈이 꺼져 있거나 형식에 문제가 있으면 표시 영역에 대체 문구가 나온다.
- 미디어 영역의 기본 컨텍스트 메뉴는 해당 미디어의 주소를 저장에 사용한다. 콘텐츠에 등록된 웹 이벤트가 기본 메뉴를 취소할 수 있다. 저장으로 표시 문서의 주소·이력은 바뀌지 않는다. 선택 PDF 모듈은 P61~P62에서 다룬다.

### 5.42 개발자 도구 (P60)

- `openDevTools()`와 `closeDevTools()`는 컴포넌트에 귀속된 창 하나를 EDT에서 열고 닫는다. `isDevToolsOpen()`는 창의 확정 상태를 반환한다. 상태가 바뀌면 `PROPERTY_DEV_TOOLS_OPEN`(`devToolsOpen`)으로 EDT에서 속성 변경을 보낸다. 보호 메서드 `createDevToolsWindow(Component content)`를 재정의해 창을 바꿀 수 있다. 헤드리스에서는 창이 열리지 않는다.
- `clean()` 시 열린 창은 유지하면서 기존 대상과 기록을 지운다. `dispose()`는 창과 그 리스너를 해제한다. 폐기 뒤 open은 다른 변경 진입점처럼 `IllegalStateException`이다. 데스크톱의 F12와 메뉴는 활성 탭에 적용한다.
- Sources는 원문을 찾고, Console은 기존 로그와 선택 문서의 실행 결과를 보이며, Network는 열린 동안 요청과 그 결과를 기록한다. 기록 수, 미리보기 크기와 보안 헤더의 마스킹 정책은 [개발자 도구 진행 문서](progress/devtools.md)에 적는다.
- 열린 창의 Sources는 현재 주 문서의 수신 원문을 바로 보여 준다. 하위 리소스는 창을 연 이후 수신한 응답을 보관한다. Console에서 로그 위치를 선택하면 Sources의 파일과 줄을 연다. Network의 지우기는 기록과 미리보기를 지우며, 보존을 선택하면 탐색 사이에 이전 요청 기록도 같은 한도 안에서 표시한다.

### 5.43 독립 PDF 뷰어 및 브라우저 표시 (P62)

`org.duckdns.hjow.swingwebpanel.pdf.PdfViewer`는 선택 PDF JAR의 Swing `JPanel`이다. 자체 스크롤 영역과 페이지 도구 모음을 갖는다. 뷰어의 공개 명령은 EDT와 일반 스레드에서 호출할 수 있다. 파일·네트워크 읽기, 암호화 해석, 페이지 그리기, 저장과 인쇄 본 작업은 작업 스레드에서 실행하고 결과와 속성 변경은 EDT에서 확정한다.

| API | 동작 |
| --- | --- |
| `setSource(URL)`, `setSource(File)`, `setSource(byte[])` | 새 PDF를 열고 첫 쪽을 표시한다. null과 빈 바이트 배열은 거부하고 입력 배열은 복사한다. 앞의 열기와 페이지 그리기는 취소한다. URL 응답은 한도를 두고 임시 파일에 보관해 페이지·저장·인쇄가 같은 자료를 쓴다. |
| `getStatus()`, `getStatusText()` | `EMPTY`, `LOADING`, `READY`, `PASSWORD_REQUIRED`, `ERROR`, `DISPOSED` 및 사용자 메시지를 조회한다. Swing `status` 속성 이벤트로 상태 변경을 알린다. |
| `setPassword(char[])` | 암호가 필요한 원본을 다시 연다. 호출자의 배열은 복사하며 작업에서 쓴 사본은 지운다. 일반 화면에서는 암호 입력을 제공한다. 암호 대화상자를 사용할 수 없는 환경에서는 상태와 이 메서드로 재시도한다. |
| `getPageCount()`, `getPageNumber()`, `getPageLabel()` | 현재 문서의 물리 쪽 수·1부터 시작하는 현재 번호·레이블을 반환한다. 열었거나 확정한 쪽이 없으면 0과 빈 레이블을 반환한다. |
| `setPageNumber(int)`, `previousPage()`, `nextPage()` | 문서 내에서 이동한다. 범위 밖의 값을 직접 주면 거부하고, 이전·다음은 끝에서 멈춘다. 입력칸은 번호 또는 실제 레이블을 받으며 레이블 중복은 처음 나오는 쪽을 선택한다. |
| `setZoom(double)`, `getZoom()`, `fitWidth()`, `fitPage()` | 1을 100%로 하며 수치 입력은 0.1–8 범위다. 맞춤 모드는 스크롤 뷰포트 변동에 따라 유효 배율을 다시 구한다. 확대에서는 래스터 메모리 한도와 표시 영역을 함께 고려한다. |
| `save(File)`, `print()`, `print(PrinterJob, boolean)` | PDF 원본을 지정 파일로 저장하거나 인쇄한다. 인수 없는 호출은 인쇄 대화상자를 연다. 설정한 작업을 주면 뷰어가 Pageable을 지정하며, 두 번째 인수가 true이면 대화상자를 연다. 인쇄는 문서의 매체 크기와 회전, 주석의 인쇄 가시성을 적용한다. |
| `addHyperlinkListener(HyperlinkListener)`, `removeHyperlinkListener(HyperlinkListener)` | 독립 뷰어에서 외부 링크의 활성화를 Swing 이벤트로 알린다. 문서 내부 링크는 뷰어에서 이동한다. |
| `findText(String)`, `copyPageText()` | 첫 검색은 현재 쪽부터, 같은 검색어의 재검색은 다음 쪽부터 순회한다. 복사는 명령을 호출한 쪽의 추출 텍스트를 클립보드에 전달한다. |
| `PdfViewer.setFallbackFontFiles(File...)`, `SwingWebPanel.setPdfFallbackFontFiles(File...)` | 이 컴포넌트의 이후 PDF에 사용할 대체 글꼴 파일 목록을 입력 순서대로 교체한다. 인수 없이 호출하면 목록을 비운다. |
| `dispose()` | 원본과 임시 파일, 렌더 작업, 캐시 및 자체 연결을 해제한다. 반복 호출할 수 있으며 폐기 뒤 변경 명령은 `IllegalStateException`으로 거부한다. |

화면에는 쪽 번호, 이전·다음, 확대·축소, 폭·쪽 맞춤, 다운로드와 인쇄를 표시한다. 화면과 메뉴에서 현재 페이지의 추출 텍스트를 복사하고 문서 순서로 찾을 수 있다. 영역을 드래그하여 텍스트를 선택하는 기능은 이 단계의 범위에서 제외한다.

확정한 저장과 인쇄 작업은 작업을 시작한 원본을 보유한다. 뷰어에서 다른 원본을 열거나 폐기한 뒤에도 작업을 마친다. 호스트는 보호 메서드 `createPrinterJob()`을 오버라이드해 인쇄 시스템을 지정할 수 있다.

PDF 인쇄 어댑터는 쪽마다 원본 매체 크기를 `Pageable`로 요청한다. 실제 용지 선택은 JRE와 프린터의 지원에 좌우된다. JRE 6의 Microsoft Print to PDF는 비표준 크기를 A4로 출력한다. 브라우저와 독립 뷰어에 Java 6 PostScript 스트림 서비스의 `PrinterJob`을 전달해 인쇄하고, Ghostscript `pdfwrite`에서 두 비표준 쪽의 크기와 색을 보존하는 것을 확인했다. Ghostscript 실행은 외부에서 수행한다. [인쇄 검증](progress/pdf.md#p62-05-실제-창과-pdf-프린터-중간-검증-2026-12-13)

`SwingWebPanel.isPdfModuleAvailable()`, `setPdfModuleEnabled(boolean)`, `isPdfModuleEnabled()`는 선택 비디오 모듈과 같은 로딩 경계를 사용한다. 독립적으로 생성한 라이브러리 컴포넌트에서 PDF 모듈은 꺼져 있으며 팝업은 여는 쪽의 설정을 이어받는다. 공급자가 설치되지 않은 상태에서 true 설정은 `IllegalStateException`으로 거부한다. 데스크톱 앱의 `content.pdfViewing` 설정은 기본 true이며 모듈이 설치된 경우 기존 탭·새 탭·팝업에 적용한다. 모듈이 없으면 설정은 보존하되 PDF 표시를 활성화하지 않는다. 설정 변경은 이후의 탐색에 반영한다.

P64-05 대체 글꼴은 JRE가 읽을 수 있는 단일 TrueType 글리프 윤곽의 sfnt 파일을 받는다. `.ttf`와 TrueType 윤곽을 담은 `.otf`를 파일 서명으로 판정한다. 글꼴 컬렉션과 CFF 방식 OpenType, Type 1 및 웹 글꼴은 지원 범위 밖이다. 최대 16개, 파일당 32 MiB, 목록당 64 MiB까지 동기로 읽으므로 일반 스레드 호출을 권장한다. 모든 파일을 읽은 뒤 원본 파일 핸들을 닫고, 설정이나 렌더링 중 원본 파일을 다시 열지 않는다. null 목록·요소 및 파일 개수 초과는 `IllegalArgumentException`, 손상·미지원 형식·크기 초과·읽기 실패는 `IOException`이다. 실패하면 기존 목록을 보존한다. 브라우저에서 파일을 등록하려면 PDF 모듈을 먼저 켠다. 모듈이 꺼진 상태에서는 빈 목록 설정만 허용한다. 폐기 후의 등록과 해제는 `IllegalStateException`이다.

내장 프로그램을 사용하지 않는 단순 글꼴과 CID 글꼴에서, 기존 시스템 글꼴 경로가 대응 문자를 표시하지 못하면 PDF의 `ToUnicode`, 문자 모음, 인코딩 및 이름 매핑에서 얻은 유니코드로 대체를 시도한다. 시스템에 사용할 수 있는 해당 글리프가 있으면 우선 적용하고, 파일 목록에서 문자를 지원하는 첫 글꼴을 사용한다. 유니코드 대응이나 글리프가 없는 문자는 기존 대체 표시를 유지한다. 파일 글꼴은 외곽선에만 영향을 준다. 기존 PDF 전진 폭, 세로 원점, `TJ` 조정 및 추출 텍스트를 보존한다. 여러 코드 포인트가 한 글리프로 매핑되는 경우의 언어별 조형은 제한된다.

등록은 Swing 컴포넌트 단위다. 독립 뷰어는 `setSource` 호출에서, 브라우저는 주 문서·iframe의 PDF 요청이 공급자를 얻을 때 목록을 확정한다. 이미 열린 PDF, 진행 중인 암호 재시도 및 승인된 인쇄는 원래 목록을 사용한다. 새로 열거나 브라우저에서 새로고침하면 새 목록을 적용한다. 팝업은 생성 시 여는 쪽의 목록을 이어받고 이후 설정을 독립적으로 교체할 수 있다. 브라우저에서 PDF 모듈을 끄거나 컴포넌트를 폐기하면 해당 컴포넌트의 등록을 해제한다.

표시 가능한 PDF 응답은 최상위 문서, iframe, 팝업 각각의 생성 문서에 PDF 대체 요소와 도구 모음을 가진다. 생성 문서의 입력칸은 기존 HTML 폼 컨트롤 편집 경로를 사용한다. `getContent()`는 생성 문서 원문을 제공하며 다운로드·저장에는 PDF 바이너리 원본을 보존한다. 이력이 기록하는 주소는 최종 PDF URL이다. PDF 쪽 이동과 배율은 생성 문서 안의 보기 동작이며 별도 이력 항목을 만들지 않는다. 새로고침과 이력 복원은 기존 탐색·캐시 정책에 따른다. `embed` 및 `object`의 PDF용 인라인 대체 경로는 이 단계의 범위에서 제외한다.

첨부 응답과 명시 다운로드는 PDF 지원 여부와 관계없이 다운로드 경로를 쓴다. 모듈을 끄거나 공급자가 없을 때 PDF 탐색은 기존 다운로드 경로로 돌아간다. 다운로드와 인쇄는 PDF 생성 문서의 현재 내용을 대상으로 한다. 외부 URI 주석은 브라우저의 허용 스킴, 프레임 권한과 기존 링크 이동 정책을 적용한다. PDF 문서에 들어 있는 JavaScript와 외부 프로그램 동작은 실행하지 않는다.

생성 문서의 다운로드 명령은 확보한 원 응답을 공통 다운로드 작업에 넘긴다. 로드 이후 URL의 내용이 바뀌더라도 화면에 표시한 응답 바이트를 저장한다. 작업이 원본을 읽는 동안 임시 파일을 보관하며 샌드박스 프레임의 다운로드 허용 여부를 확인한다. PDF 뷰의 도구 모음과 컨텍스트 메뉴에서 PDF 인쇄를 요청할 수 있다.

`SwingWebPanel.printPdf()`는 현재 열린 최상위 PDF에 시스템 인쇄 대화 상자를 표시한다. `printPdf(PrinterJob, PrintRequestAttributeSet, boolean)`은 호스트가 전용으로 제공한 작업과 선택 인쇄 속성으로 인쇄하며, 마지막 인수로 대화 상자 표시를 지정한다. 속성은 접수 시 복사한다. 두 메서드는 인쇄 가능한 PDF가 작업을 접수하면 true를 반환한다. 대화 상자는 EDT에서 표시하며 인쇄는 별도 작업에서 한다. 접수한 작업은 페이지를 떠나거나 컴포넌트를 폐기해도 원본과 쪽별 인쇄 기하를 유지한다.

### 5.44 캔버스 2D 인스턴스 호환 (P63-13-i)

같은 영역의 실제 오프스크린 2D 컨텍스트는 `instanceof CanvasRenderingContext2D`를 통과한다. 두 프로토타입과 멤버·수신자 검사는 각 HTML 인터페이스를 따른다.

### 5.46 전체 화면 (P63-07-a)

웹 페이지의 Fullscreen API는 [WHATWG Fullscreen Standard(Living Standard, 2026-11-13 조회)](https://fullscreen.spec.whatwg.org/)와 HTML Standard의 닫기 요청 규칙(2026-12-15 조회)을 따른다. `element.requestFullscreen(options)`, `document.exitFullscreen()`, `document.fullscreenEnabled`, `document.fullscreen`, `document.fullscreenElement`, `fullscreenchange`·`fullscreenerror` 이벤트, `Element`·`Document`의 `onfullscreenchange`·`onfullscreenerror`(콘텐츠 속성 처리기는 없다), `:fullscreen`과 `:modal`(전체 화면 요소도 일치), UA 스타일(`*|*:not(:root):fullscreen`, `iframe:fullscreen`, `::backdrop`)을 제공한다.

- **기본 범위**: 전체 화면 요소는 이 컴포넌트의 뷰포트를 채운다(창 전체 화면이 아니다). 요소는 문서의 최상위 계층으로 옮겨 그려지고 대화상자 위에 놓인다. 루트 요소는 이미 뷰포트를 채우므로 흐름에 그대로 둔다.
- **요청 조건**: HTML 요소(`dialog` 제외)와 SVG `svg`, MathML `math`만 가능하다. 요소가 문서에 연결되어 있고, 문서가 권한을 가지며, 사용자의 일시적 활성화(마우스 단추나 키를 누른 뒤 약 5초)가 있어야 한다. 활성화는 성공한 요청이 소비한다. 조건을 만족하지 못하면 프라미스를 `TypeError`로 거절하고 요소에 `fullscreenerror`를 발생시킨다. `FullscreenOptions`의 `navigationUI`와 `keyboardLock`은 값만 검사하고 효과는 없다(키보드 잠금 미지원).
- **권한**: `fullscreen` 권한 정책 기능(기본 `self`). 응답의 `Permissions-Policy: fullscreen=(...)`와 프레임의 `allowfullscreen`(`allow="fullscreen *"`과 같음)·`allow="fullscreen ..."`가 적용된다. 교차 오리진 프레임은 위임이 있어야 한다. 위임은 프레임을 이동할 때 정해진다.
- **프레임**: 프레임 안의 요소가 전체 화면이 되면 부모 문서의 컨테이너 요소도 차례로 전체 화면이 된다. 이벤트는 위쪽 문서부터 발생한다. 자식의 `exitFullscreen()`·Esc·프레임 이동·프레임 제거는 컨테이너 사슬을 함께 끝낸다.
- **끝내기**: `exitFullscreen()`, Esc 키(페이지에 `keydown`을 보내지 않고 모든 전체 화면을 끝낸다. 대화상자의 닫기 요청보다 앞선다), 전체 화면 요소의 제거, 페이지 이동, `clean()`, JavaScript 끄기, 호스트의 `exitFullscreen()`.
- **호스트 메서드**: `public boolean isFullscreen()`은 최상위 문서가 전체 화면인지 알려 준다. `public void exitFullscreen()`은 Esc처럼 모든 전체 화면을 끝낸다(어느 스레드에서나 호출 가능, 전체 화면이 아니면 무시, 폐기 뒤는 `IllegalStateException`). `protected void fullscreenChanged(boolean)`은 상태가 바뀔 때마다 한 번 EDT에서 불린다(`PROPERTY_FULLSCREEN`="fullscreen" 알림 뒤, 페이지 이동·`clean()`·폐기로 끝날 때도 호출). 기본 구현은 아무것도 하지 않으며, 창도 전체 화면으로 하려는 호스트가 재정의한다. 팝업으로 열린 컴포넌트는 자기 상태를 따로 가진다.
- **차이**: 일시적 활성화는 규격처럼 창 계층(부모·같은 오리진 자식에만 전파)이 아니라 컴포넌트 전체가 하나를 쓴다. 비디오 컨트롤의 전체 화면 단추와 `display-mode: fullscreen` 미디어 질의, 팝오버, 화면 방향 잠금은 없다.

### 5.47 Pointer Lock (P63-07-b)

페이지에서 `Element.requestPointerLock()`, `document.exitPointerLock()`, `document.pointerLockElement`, `pointerlockchange`·`pointerlockerror`, `MouseEvent.movementX`·`movementY`를 쓸 수 있다. 성공한 요청에는 연결된 요소와 일시적 사용자 활성화가 필요하며 프라미스로 완료한다. 요청이 이미 잠근 요소와 같으면 이벤트 없이 성공한다. 요소 제거·페이지 이동·JavaScript 끄기·`clean()`·`dispose()`는 잠금을 끝낸다. Esc는 페이지에 키 이벤트를 보내지 않고 잠금을 풀며, 전체 화면과 동시에 켜져 있으면 먼저 전체 화면을 끝낸다.

`PointerLockOptions.unadjustedMovement: true`는 `NotSupportedError`로 거부한다. JRE 6 공개 API는 운영체제의 원시 이동량과 마우스 입력 독점을 제공하지 않는다. 보이는 컴포넌트에서는 `java.awt.Robot`으로 커서를 뷰포트 중앙에 되돌리고 투명 커서를 사용한다. Robot을 만들 수 없거나 컴포넌트가 보이지 않으면 AWT 이벤트의 화면 좌표에서 상대 이동을 계산한다. OS에서 컴포넌트 밖 입력을 전달하지 않는 경우 이동은 중단되며 절대적인 OS 커서 고정과 화면 가장자리의 무제한 이동은 보장하지 않는다. 샌드박스 프레임에서 잠그려면 유효한 `allow-pointer-lock`이 필요하다.

### 5.48 Notifications (P63-07-c)

`Notification`의 생성자와 정적 `permission`·`requestPermission()`·`maxActions`, 인스턴스 `title`·`dir`·`lang`·`body`·`tag`·`icon`·`badge`·`data`·`close()`, `show`·`click`·`close`·`error` 이벤트와 `onshow`·`onclick`·`onclose`·`onerror`를 제공한다. `data`는 저장용으로 구조화 복제하며 복제할 수 없으면 `DataCloneError`를 던진다. 권한이 없을 때 생성자는 예외를 던지지 않고 `error` 이벤트를 보낸다. 동작 단추는 제공하지 않아 `maxActions`는 0이다. 타임스탬프·image·vibrate·silent·renotify·requireInteraction·action은 해석하거나 표시하지 않는다.

호스트 권한은 생성 직후 거부(`Notification.permission === "denied"`)이다. `setNotificationsEnabled(true)`는 이 컴포넌트의 모든 오리진과 이 컴포넌트에 속한 새 문서에 알림을 허용한다. `Notification.requestPermission()`은 페이지가 권한을 새로 올리는 대신 현재 Java 호스트 설정을 반환하므로, 기본 상태에서는 `"denied"`, 설정을 켠 뒤에는 `"granted"`다. 설정은 `clean()`에서 유지하고, `dispose()` 뒤 변경은 `IllegalStateException`을 던진다. 속성 변경 이름은 `PROPERTY_NOTIFICATIONS_ENABLED`=`"notificationsEnabled"`다.

허용된 생성은 EDT의 `protected void showNotification(NotificationRequest request)` 확장점에 전달된다. 기본 구현은 컴포넌트가 속한 창의 비모달 `JDialog`로 제목·본문을 평문으로 표시하고 Open 단추를 둔다. Open은 `click` 이벤트를 보낸다. 윈도우 X와 스크립트 `close()`는 한 번만 `close` 이벤트를 낸다. 호스트는 `SystemTray`·외부 알림 서비스·시험용 기록기로 메서드를 재정의할 수 있다. `NotificationRequest`는 읽기 전용 문자열과 오리진, `isClosed()`, `shown()`·`clicked()`·`closed()`·`error()` 콜백 및 `setCloseAction(Runnable)`을 제공한다. 이벤트와 권한 요청 콜백은 문서 작업 큐로 전달된다. 페이지 이동·`clean()`·`dispose()`는 열린 기본 대화상자를 닫고 오래된 페이지의 이벤트를 보내지 않는다.

### 5.49 Beacon (P63-07-d)

`navigator.sendBeacon(url, data?)`는 POST·`credentials: include`·`cache: no-store`·keepalive 요청을 공통 `WebRequest` 계층에 넣고 반환한다. 본문 유형이 CORS 안전 목록 밖에 있으면 `cors`, 그 외에는 `no-cors`를 사용한다. URL은 문서 기준 주소로 해석하며 HTTP/HTTPS만 받는다. `data`는 문자열·Blob·ArrayBuffer·형식화 배열·DataView·FormData·URLSearchParams를 지원한다. 진행 중인 keepalive 본문은 문서별로 합계 64 KiB까지 허용하며 Fetch와 공유한다. 접수 한도를 초과하면 `false`를 반환한다. 사용할 수 없는 URL·스킴과 `ReadableStream` 본문은 `TypeError`로 거부한다.

요청은 User-Agent·추가 헤더·쿠키·SSL 확장 지점·CORS 사전 요청/안전 모드·CSP `connect-src`·리디렉션·스킴 제한을 같은 계층에서 적용한다. 응답 머리·본문·진행률은 페이지에 노출하지 않는다. 대기열에 넣은 요청은 페이지 이동이나 현재 문서의 폐기로 취소하지 않아 서버가 완료 본문을 받을 수 있다. 명시적인 `AbortSignal`은 없고, 컴포넌트의 프로세스 종료는 보장하지 않는다.

### 5.50 Streams와 Fetch 업로드 (P63-07-e)

`WritableStream`과 `TransformStream`, `ReadableStream.pipeTo()`·`pipeThrough()`, `TextEncoderStream`과 `TextDecoderStream`을 제공한다. Fetch의 `ReadableStream` 업로드에는 `duplex: "half"`가 필요하며 요청 모드는 `cors` 또는 `same-origin`이어야 한다. Java 요청 계층이 읽기 스트림의 바이트를 최대 16 MiB까지 모은 뒤 HTTP 전송을 시작한다. `keepalive`와 읽기 스트림을 함께 쓰면 `TypeError`가 발생한다. HTTP/1.1 청크 업로드, BYOB 리더 및 다른 렐름으로의 스트림 전송은 지원하지 않는다.

### 5.51 JPEG XL 이미지 (P63-05-a3-e)

독립 JPEG XL 코드스트림과 JPEG XL 컨테이너를 바이트 서명으로 인식한다. `img`, 인라인 이미지 문서, CSS 이미지, Canvas 2D `drawImage` 및 `createImageBitmap`이 같은 디코더를 사용한다. `picture`의 `type="image/jxl"`을 선택할 수 있고 이미지 요청의 Accept에 `image/jxl`을 포함한다. 손상된 입력은 일반 이미지 실패로 알리고 작성자가 지정한 대체 텍스트와 URL을 표시한다. 명시적인 다운로드 첨부는 기존 계약을 따른다.

### 5.52 AAC 재생 제외 (P63-09-a)

기본 브라우저와 데스크톱은 AAC-LC·HE-AAC를 재생하지 않는다. `canPlayType`은 AAC MIME 및 `mp4a.40.*` 코덱에 빈 문자열을 반환한다. 인라인 오디오의 AAC 데이터는 기존 미지원 형식 경로를 따르며 Web Audio 디코딩은 `EncodingError`로 실패한다. 다른 코덱이 든 MP4의 재생 가능 여부는 해당 코덱에 따른다. 기존 AAC-LC 코드는 별도 `commercialCodecs` 서브프로젝트에 보관되며 기본 Maven 빌드와 배포 파일에 포함되지 않는다.

기본 배포의 상용 코덱 제외 정책은 HEVC 기반 HEIC, AC-3·E-AC-3, AC-4 및 MPEG-H 3D Audio에도 적용한다. 브라우저는 해당 코덱을 광고하지 않고 미지원 미디어 응답을 사용한다. 기존의 AC-3·E-AC-3 공용 동기 프레임 헤더 파서는 `commercialCodecs`에 보관한다.

### 5.53 Web Components (P63-06)

문서의 `customElements`는 자율 요소와 기존 HTML 요소의 확장을 등록한다. `createElement`, 파서와 명시적 `upgrade`에서 정의를 적용하며 관찰 속성·연결·제거·입양 콜백을 전달한다. `attachShadow`와 전체 HTML 문서의 `<template shadowrootmode>`는 open·closed 루트를 만들며, 문서와 루트의 조회는 각 트리 범위 안에서 이루어진다. 슬롯의 이름·수동 할당과 대체 콘텐츠는 레이아웃에 반영된다. `slotchange`는 변경 관찰자 콜백 뒤에 전달된다. 합성 이벤트의 대상은 경계를 넘을 때 다시 지정되며 닫힌 루트의 내부 경로는 외부 리스너에서 감춰진다.

작성자 시트는 소유 요소의 트리에 속한다. `:host`와 `:host()`·`:host-context()`는 호스트를 선택하고 `::slotted`와 `::part`는 할당된 요소와 노출된 파트에 적용한다. 중첩 호스트는 `exportparts`로 파트의 별칭을 공개할 수 있다. 트리 간 일반 선언은 외부 문맥이, 중요 선언은 내부 문맥이 우선한다. 루트별 사용자 정의 요소 등록부, `ElementInternals`, 섀도 루트의 생성 시트 채택이나 섀도 범위의 글꼴·애니메이션 이름은 이 단계의 구현 범위 밖에 남아 있다.

### 5.54 DNS 조회 및 사전 연결 (P63-07-f)

`link rel=dns-prefetch`와 `preconnect`는 `relList.supports`에서 지원으로 표시한다. 마크업·동적 링크·최종 HTTP 및 103 Link 헤더가 제안할 수 있다. 문서 로드 이벤트를 대기시키지 않는다. DNS 힌트는 Java의 이름 조회를 앞당긴다. 사전 연결은 HTTP 요청을 보내기 전 TCP까지만 연결하며, 컴포넌트 안에서 시작·대상 오리진과 자격 증명 모드가 같은 GET·HEAD에 한 번 사용된다. HTTPS의 TLS 설정과 협상은 실제 요청에 적용된다. 프록시가 있는 요청과 CSP가 금지한 목적지는 사전 연결하지 않는다. 유휴 소켓은 만료 또는 페이지 종료 시 닫으며 마지막 예약이 해제되면 만료 타이머도 종료한다.

### 5.55 성능 관찰과 리소스 시간 (P63-07-g)

문서의 `PerformanceObserver`는 mark·measure·navigation·resource 항목을 시작 시각 순으로 전달한다. 단일 종류의 `buffered` 관찰은 이미 기록된 항목을 가져오고, `takeRecords()`와 `disconnect()`는 대기 목록에 반영된다. `load` 처리가 끝난 탐색과 완료된 문서 리소스 요청은 별도 문서 작업에서 전달한다.

리소스 항목은 요청 시작·응답 헤더·본문 완료 시각과 실제 측정한 본문 크기를 제공한다. 교차 오리진의 세부 시각 및 크기는 `Timing-Allow-Origin`이 허용할 때 공개하며, 교차 오리진 리디렉션을 거친 경우 세부 항목을 숨긴다. CORS로 접근 가능한 응답은 시간 공개 권한과 별도로 상태를 제공하며 불투명 응답의 상태는 0이다. 보존 버퍼는 기본 250건이며 `setResourceTimingBufferSize`, `clearResourceTimings`, `resourcetimingbufferfull`을 제공한다. 측정할 수 없는 DNS·연결·TLS 시각은 0이다. Worker의 타임라인과 문서 생성 전 선행 로드는 이 경로에서 수집하지 않는다.

### 5.56 Web Crypto (P63-07-h)

창과 워커에서 `crypto.getRandomValues`는 정수 형식 배열을 받아 한 번에 최대 65,536바이트를 채운다. 보안 문맥에서 `crypto.randomUUID`와 `crypto.subtle`을 노출한다. 문서와 조상 문서는 기존 `isSecureContext`의 신뢰 가능한 오리진 정책을 따른다. 워커는 스크립트 URL과 생성자 문서의 계층을 확인한다.

`crypto.subtle.digest`는 SHA-1·256·384·512 이름을 ASCII 대소문자와 무관하게 받는다. 호출 시점의 `BufferSource` 바이트를 복사하고 결과를 호출 렐름의 `ArrayBuffer`로 돌려주는 프라미스를 반환한다.

HMAC은 같은 SHA 함수로 서명과 검증을 수행하며 키 생성 및 `raw`·`jwk` 형식을 지원한다. 비추출 키의 내보내기와 지정되지 않은 용도를 거부한다. 스크립트가 쓰는 `algorithm`·`usages`는 키 내부의 권한과 해시를 바꾸지 않는다. JWK `use`는 Web Crypto의 `sign`과 RFC 7517·Chromium의 `sig`를 서명 용도로 허용한다. [W3C Web Crypto §29](https://www.w3.org/TR/webcrypto-1/#hmac) [RFC 7517 §4.2](https://www.rfc-editor.org/rfc/rfc7517#section-4.2) [Chromium JWK 처리, 2026-12-15 조회](https://github.com/chromium/chromium/blob/main/components/webcrypto/jwk.cc)

HKDF·PBKDF2는 바이트 단위 `deriveBits`와 HMAC·AES `deriveKey`를 제공한다. 입력 키는 `raw`로 가져오며 내보낼 수 없다. PBKDF2는 바이너리 암호와 salt를 바이트 그대로 처리한다. 생성 또는 파생할 키 자료의 상한은 16 MiB이며 HKDF는 규격의 255 해시 블록 제한도 적용한다. PBKDF2는 기본 작업 시간 안에서 실행되며 페이지 이동이나 워커 종료를 확인한다. `CryptoKey`는 보안 문맥 사이에서 구조화 복제할 수 있으며 수신 객체가 원래 키의 비추출 여부와 권한을 보존한다. [RFC 5869](https://www.rfc-editor.org/rfc/rfc5869) [RFC 8018 §5.2](https://www.rfc-editor.org/rfc/rfc8018#section-5.2)

AES-128·192·256 키를 생성하거나 `raw`·`jwk`에서 가져온다. AES-CBC는 PKCS#7 패딩을 적용한다. AES-CTR은 지정한 카운터 비트만 증가시키며 한 입력에서 카운터가 재사용될 수 있는 길이는 거부한다. AES-GCM은 추가 인증 데이터와 길이가 32·64·96·104·112·120·128비트인 태그를 지원하며 태그를 확인한 뒤 복호화한다. `wrapKey`·`unwrapKey`는 AES-KW와 세 암복호 모드에서 대칭 키를 처리한다. AES-KW의 JWK 직렬화에는 필요한 경우 JSON 끝 공백을 붙인다. [NIST SP 800-38A](https://nvlpubs.nist.gov/nistpubs/Legacy/SP/nistspecialpublication800-38a.pdf) [NIST SP 800-38D](https://nvlpubs.nist.gov/nistpubs/Legacy/SP/nistspecialpublication800-38d.pdf) [RFC 3394](https://www.rfc-editor.org/rfc/rfc3394)

RSA 키는 `spki` 공개 키, `pkcs8` 개인 키와 두 종류의 `jwk`를 지원한다. 두 소인수의 RSA 키를 생성하거나 가져오며 생성 길이는 512~16,384비트다. RSASSA-PKCS1-v1_5와 RSA-PSS는 개인 키로 서명하고 공개 키로 검증한다. RSA-OAEP는 공개 키로 암호화하거나 키를 래핑하며 같은 쌍의 개인 키로 복호 또는 래핑을 해제한다. OAEP는 키에 지정된 해시를 라벨과 MGF1에 쓰며, 복호화에서 라벨과 패딩을 확인한다. [RFC 8017](https://www.rfc-editor.org/rfc/rfc8017) [RFC 7518 §6.3](https://www.rfc-editor.org/rfc/rfc7518#section-6.3) [RFC 9474 A.3 공개 검증 벡터](https://www.rfc-editor.org/rfc/rfc9474.html#appendix-A.3)

ECDSA와 ECDH는 P-256·384·521을 지원한다. ECDSA 서명의 두 정수는 곡선 좌표와 같은 폭의 빅 엔디언 값으로 이어 붙인다. ECDH는 공개·개인 키의 곡선이 같을 때 공유 점의 x 좌표로부터 비트 또는 대칭 키를 파생한다. EC 키는 SPKI·PKCS#8·JWK와 공개 키의 원시 점을 가져올 수 있다. 원시 점 내보내기는 비압축 좌표를 사용하며 가져오기는 압축 좌표도 받는다. 개인 스칼라와 제공된 공개 점이 일치하는지 검사한다. 비밀 스칼라 연산에는 블라인딩을 적용하며 JRE `BigInteger` 산술 시간은 값에 따라 달라질 수 있다. [RFC 5480](https://www.rfc-editor.org/rfc/rfc5480) [RFC 5915](https://www.rfc-editor.org/rfc/rfc5915) [RFC 5903 §8](https://www.rfc-editor.org/rfc/rfc5903#section-8) [RFC 6979 A.2](https://www.rfc-editor.org/rfc/rfc6979#appendix-A.2)

### 5.57 화면 공유 (P63-07-i)

보안 Window의 `navigator.mediaDevices.getDisplayMedia()`는 활성 문서, 소유 Swing 창의 포커스, 최근 입력의 일시적 사용자 활성화와 `display-capture` 권한을 요구한다. 기본 권한은 같은 오리진으로 제한한다. 응답의 Permissions-Policy와 iframe의 `allow`가 권한을 추가로 제한하며, 교차 오리진에는 명시적 위임이 필요하다. `video: false`, `advanced`, `min`·`exact` 제약을 거부한다.

기본 선택 창에서 사이트 오리진을 표시하며 호출할 때마다 사용자가 모니터를 골라 공유를 눌러야 한다. 선택을 닫거나 취소하면 프라미스를 `NotAllowedError`로 거절한다. 화면을 열 수 없으면 `NotFoundError` 또는 `NotReadableError`를 반환한다. 호스트는 EDT에서 `protected chooseDisplayCapture(DisplayCaptureRequest)`를 재정의해 다른 선택 환경을 제공할 수 있다. 화면 권한은 카메라·마이크 허용 설정과 독립적이다.

공유가 시작되면 선택 모니터의 영상 트랙 하나를 제공한다. 기본 출력은 초당 15프레임이며 요청 범위에서 최대 30프레임으로 조정하고, 너비·높이 값에 따라 종횡비를 유지하며 축소할 수 있다. `getSettings()`에 `displaySurface`, 너비·높이·종횡비와 목표 프레임 빈도를 제공한다. 시스템 오디오를 요청해도 기본 선택 창의 결과는 화면 영상 트랙만 포함한다. 앱 창과 브라우저 탭 단위 선택은 기본 선택 창에서 제공하지 않는다.

공유 표시의 중지 버튼, 마지막 트랙 정지, 모니터 분리 또는 화면 배치 변경, 문서 이동 및 컴포넌트 폐기가 입력을 닫는다. 공유 중지 버튼은 복제 트랙도 함께 종료한다. [W3C Screen Capture WD 2026-08-27](https://www.w3.org/TR/2026/WD-screen-capture-20260827/)

### 5.58 캡처 장치 열거 (P63-07-j)

보안 Window의 `navigator.mediaDevices.enumerateDevices()`는 `InputDeviceInfo` 배열을 비동기로 반환한다. 재생·녹음 장치를 열지 않는다. 기본 공급자는 Java Sound의 캡처 가능한 마이크를 보고하고, 호스트가 `MediaCaptureProvider.Catalog`를 구현하면 해당 목록에서 마이크와 카메라를 가져온다. 종류마다 기본 입력을 먼저 나열한다. 공급자가 장치 목록을 제공하지 않으면 빈 목록을 사용한다. 출력 장치 선택 API는 이 구현 범위에 포함되지 않는다.

Permissions-Policy에서 금지한 종류는 제외한다. 문서의 첫 카메라·마이크 캡처 전에는 종류마다 항목 하나까지 공개하며 `deviceId`·`label`·`groupId`는 빈 문자열이다. 캡처 이후에도 허가가 있는 종류만 레이블과 식별자를 공개한다. 장치 ID는 컴포넌트와 오리진에 묶고 물리 장치 그룹 ID는 문서에서만 공유한다. 화면 공유만으로 카메라와 마이크의 정보가 공개되지는 않는다.

미승인 문서가 숨겨져 있으면 열거 요청은 문서가 보일 때까지 대기한다. 리스너 등록 중에는 공개 목록을 주기적으로 비교하고 변경되면 `DeviceChangeEvent`에 불변 목록을 제공한다. Java Sound와 호스트의 목록 조회로는 물리적인 삽입 동작을 판별할 수 없어 `userInsertedDevices`는 빈 배열이다. 문서가 교체·폐기되면 진행 중인 장치 탐색을 중단한다. [W3C Media Capture and Streams CRD 2026-12-10 §9](https://www.w3.org/TR/2026/CRD-mediacapture-streams-20261210/#enumerating-devices)

### 5.59 WebRTC 전송 인터페이스 (P63-07-k)

선택 TLS 모듈을 클래스패스에 넣으면 WebRTC 피어의 ICE·DTLS·SCTP 계층과 실제 상태를 사용할 수 있다. 데이터 연관을 협상하면 `pc.sctp`에서 DTLS 및 ICE 전송을 조회할 수 있다. RTP 송수신기의 `transport`는 해당 미디어가 협상한 DTLS 전송이다. 같은 전송 세대의 객체는 정체성을 유지하고 새 연결이 이전 연결을 대체하면 이전 객체에 종료를 반영한다. ICE 후보·인증 매개변수, 지명 쌍, DTLS 인증 이후 원격 DER, SCTP 메시지·채널 한도를 조회할 수 있다.

`RTCPeerConnection.generateCertificate`는 ECDSA P-256과 SHA-256 RSA-2048(공개 지수 65537)의 인증서를 생성한다. 기본 유효 기간은 30일이며 최대 365일이다. 발급 오리진에 한해 인증서를 사용할 수 있으며, 다른 오리진에 구조화 복제한 인증서는 지문을 조회할 수 있다. 명시적으로 지정한 인증서의 지문은 ICE 재시작에서도 유지된다. 브라우저 기본 JAR의 인터페이스와 선택 TLS의 실제 인증·연결은 클래스패스에서 결합한다.

`addTransceiver`는 미디어 종류 또는 지원하는 로컬 캡처 트랙을 받고, 오디오·비디오 각각의 송수신 방향을 SDP에 적용한다. 선택 비디오 모듈은 VP8 영상에 필요하다. 같은 종류의 미디어 섹션은 한 피어에 하나씩 지원하며 사용자 정의 전송 인코딩은 거부한다. 트랜시버가 협상 전 노출한 수신 트랙은 협상 뒤 원격 입력 및 복제 트랙과 수명을 공유한다. 연결 이후 방향 변경은 기존 경로를 연결 상태로 유지하면서 새 ICE 세대에서 협상한다. [W3C WebRTC REC 2025-03-13](https://www.w3.org/TR/2025/REC-webrtc-20250313/)

### 5.60 자격 증명 관리 (P63-07-l)

보안 Window는 `navigator.credentials`, `Credential`, `PasswordCredential`, `FederatedCredential`을 제공한다. 암호 자격 증명은 사전이나 HTML 폼에서 생성한다. 폼에서는 제출 가능한 입력의 `autocomplete` 의미를 읽으며 `new-password`를 우선한다. 연합 자격 증명은 HTTPS 공급자 오리진을 보관한다. 자격 증명의 오리진을 생략하면 현재 문서에 연결한다.

호스트가 `SwingWebPanel.setCredentialStore(CredentialStore)`로 등록한 저장소는 호출 문서의 오리진에 따라 계정을 돌려주며 EDT와 스크립트 바깥에서 실행된다. 기본 Swing 동의 창은 사이트 주소와 계정 레이블을 표시하고 기본 버튼은 취소다. 임베더는 `chooseCredential(CredentialRequest)`을 재정의할 수 있다. 저장과 일반 계정 공유는 사용자 동의를 거친다. 저장소가 없거나 사용자가 공유를 거절하면 `get()`은 `null`을 반환한다. 무인 조회는 `CredentialStore.SilentAccess`가 명시적으로 허용한 단일 계정에 적용하며 `preventSilentAccess()`가 이 동작을 차단한다.

저장·조회는 활성 상태이면서 조상 프레임과 같은 오리진인 문서에서 허용한다. 문서 이동과 `get()`의 중단 신호는 대기 중인 동의를 취소한다. 조건부 UI와 외부 연합 로그인 프로토콜은 구현 범위에서 제외하며 WebAuthn 인증 장치는 기능 표 EXC-17을 따른다. [W3C Credential Management WD 2026-11-22](https://www.w3.org/TR/2026/WD-credential-management-1-20261122/)

### 5.61 미디어 트랙 (P63-08-a)

`HTMLMediaElement.audioTracks`와 `videoTracks`는 요소마다 고정된 살아 있는 목록이다. 인덱스와 `getTrackById()`로 트랙을 조회하며 영상 목록의 `selectedIndex`는 선택이 없으면 −1이다. 트랙에 따라 `enabled` 또는 `selected`를 바꿀 수 있고 영상 선택은 배타적이다. 목록의 `addtrack`·`removetrack`은 `TrackEvent.track`으로 해당 객체를 제공한다. 변경은 미디어 요소 작업으로 전달한다. 새 리소스를 선택할 때는 기존 트랙을 목록에서 조용히 지운다.

할당한 `MediaStream`은 각 구성원 트랙의 ID와 레이블을 제공한다. HTML 트랙의 선택·활성 설정은 해당 요소의 재생에 적용된다. 목록은 스트림에서 추가·제거된 구성원을 반영한다.

지원 미디어 트랙의 순서와 ID는 컨테이너에서 읽는다. 단일 스트림 형식에서 ID를 확인할 수 없으면 빈 문자열로 공개한다. 다중 트랙 WebM의 Opus·Vorbis, MP4의 FLAC, Ogg의 첫 링크에 동시에 담긴 Opus·Vorbis·FLAC을 열거한다. 선택한 오디오 트랙은 하나의 시간축에 맞춰 재생하며 두 개 이상이면 PCM을 합산한다. 선택 비디오 모듈에서 WebM의 VP8·VP9·AV1을 열거하고 현재 재생 위치에서 선택한 트랙의 화면을 표시한다. 선택 해제 시 영상은 비워지고 오디오 시간축은 계속 처리된다. [WHATWG HTML §4.8.11.10](https://html.spec.whatwg.org/multipage/media.html#media-resources-with-multiple-media-tracks)

### 5.62 Media Source Extensions (P63-08-b)

`MediaSource`는 Window에 제공한다. `URL.createObjectURL(source)`로 만든 주소는 동일 오리진과 컴포넌트에서 미디어 요소에 연결하며 `media-src`를 적용한다. 이 주소는 일반 Fetch로 읽을 수 없다. 연결·해제·정상 종료에는 각각 `sourceopen`·`sourceclose`·`sourceended`를 보낸다.

`SourceBuffer.appendBuffer`는 입력 바이트를 복사한 뒤 백그라운드에서 초기화와 미디어 조각을 구분한다. 추가·제거 성공, 중단, 구분 오류는 각각 `update`, `abort`, `error` 및 마지막 `updateend`를 통지한다. 재생은 수신한 구간에서 시작하며 필요한 구간이 추가되면 같은 위치에서 이어진다. `timestampOffset`, `appendWindowStart`·`appendWindowEnd`, `remove`는 표시 구간에 적용한다. 인코딩된 참조 데이터는 버퍼마다 32 MiB까지 보관한다.

WebM 오디오는 Opus·Vorbis, 조각화 MP4 오디오는 FLAC을 지원한다. WebM의 VP8·VP9·AV1은 선택 비디오 모듈에서 사용한다. AAC와 지원 복호기가 없는 MPEG-2 TS의 `isTypeSupported()`는 false를 반환한다. [W3C Media Source Extensions REC 2016-11-17](https://www.w3.org/TR/2016/REC-media-source-20161117/)

### 5.63 Encrypted Media Extensions Clear Key (P63-08-c)

보안 Window에서 `navigator.requestMediaKeySystemAccess()`는 `org.w3.clearkey`의 임시 세션과 `keyids`·`cenc` 초기화 데이터를 지원한다. `HTMLMediaElement.setMediaKeys()`는 같은 문서의 키 객체를 요소 하나에 연결한다. `setMediaKeys(null)`로 연결을 해제하며, 문서가 폐기되면 그 문서가 만든 임시 키를 지운다.

직접 MP4 및 SourceBuffer의 FLAC 트랙은 `cenc` AES-CTR과 `cbcs` AES-CBC 표본을 복호한다. 보호 초기화 정보에서 `encrypted` 이벤트를 보내며 교차 오리진의 불투명 미디어 응답에서는 `initDataType`을 빈 문자열로, `initData`를 null로 반환한다. 필요한 키가 없으면 `waitingforkey`를 보내고 같은 위치에서 기다린다. 사용할 키가 들어오면 입력이나 재생 장치를 다시 열지 않고 재개한다. 상용 키 시스템 및 영속 세션 요청에는 `NotSupportedError`를 반환한다. [W3C EME 권고안](https://www.w3.org/TR/2017/REC-encrypted-media-20170918/) · [ISO Common Encryption MP4](https://www.w3.org/TR/2024/NOTE-eme-stream-mp4-20240718/)

### 5.64 HLS와 MPEG-DASH (P63-08-d)

`audio`·`video` 요소 및 독립 미디어 문서가 HLS·DASH 매니페스트를 재생한다. HLS는 조각화 MP4 FLAC과 패킹한 MP3, `EXT-X-MAP`, HTTP 바이트 범위, 라이브 목록 갱신 및 identity AES-128을 처리한다. DASH는 MP4 FLAC 및 WebM Opus·Vorbis 오디오와 선택 모듈의 WebM VP8·VP9·AV1 영상을 지원한다. DASH에서 단일 파일 표현에는 해당 독립 오디오·영상 복호기의 지원 범위를 적용한다.

매니페스트 이후의 요청도 미디어 요소의 정책과 취소 범위를 따른다. HTTP 범위가 반환되면 요청 위치·길이와 맞는지 확인한다. 지원하는 표현 중 기본 전송률을 선택하며, 소진된 인코딩 구간을 비운 뒤에는 버퍼에 남은 범위로 탐색할 수 있다. AAC·H.264·지원 복호기가 없는 TS, 상용 HLS 암호화는 미지원이다. 코덱 목록을 생략한 지원 매니페스트 유형에는 `canPlayType()`이 `maybe`를 반환한다. [RFC 8216](https://datatracker.ietf.org/doc/html/rfc8216) · [DASH-IF Timing Model](https://dashif.org/Guidelines-TimingModel/)

### 5.65 MediaRecorder와 BlobEvent (P63-08-e)

`new MediaRecorder(stream[, options])`는 현재 문서에서 접근 가능한 MediaStream을 녹음한다. 오디오 기본 출력은 WebM Vorbis이며 Ogg Vorbis와 Ogg FLAC을 선택할 수 있다. 영상은 선택 비디오 모듈을 켠 구성에서 WebM VP8 및 Vorbis 조합을 사용한다. `isTypeSupported()`는 구성에 따른 출력 가능 유형을 반환한다. 녹음은 이미 승인된 로컬 캡처나 수신 MediaStream 트랙을 구독한다.

`start([timeslice])`, `pause()`, `resume()`, `requestData()`, `stop()`을 지원한다. 각 `dataavailable`은 `BlobEvent`의 데이터와 시작 기준 밀리초 타임코드를 제공한다. 같은 세션의 Blob을 순서대로 합치면 재생 가능한 파일이 된다. 비활성 트랙은 무음이나 검은 화면으로 기록한다. 트랙 집합이 바뀌면 오류와 마지막 데이터 및 정지 이벤트를 보내며, 모든 트랙이 종료되면 자동으로 끝난다. 문서를 닫으면 녹음기 구독과 대기 이벤트를 정리한다.

세션별 트랙은 최대 16개, Ogg는 오디오 트랙 1개이며, 한 이벤트에 보관할 바이트는 최대 32 MiB다. Ogg 마지막 페이지의 종료 표기를 위해 패킷 하나를 보류할 수 있다. 압축 비트율 옵션은 힌트이며 코덱의 품질 및 인코딩 특성에 따라 실제 비트율이 달라진다. [W3C MediaStream Recording WD 2026-03-16](https://www.w3.org/TR/2026/WD-mediastream-recording-20260316/)

### 5.66 캔버스 히트 영역 (P63-13-h)

`CanvasRenderingContext2D.addHitRegion({id, control})`는 현재 경로와 클립에서 히트 영역을 추가한다. 같은 ID나 컨트롤을 지정하면 기존 영역을 교체한다. `removeHitRegion(id)`와 `clearHitRegions()`는 영역을 제거한다. `clearRect()`로 실제 지운 부분도 영역에서 제거하며 캔버스 크기 변경과 `reset()`은 목록을 초기화한다.

컴포넌트의 포인터가 캔버스의 콘텐츠 영역에 닿으면 CSS 크기와 변환을 적용한 비트맵 위치에서 ID를 조회한다. `MouseEvent.region`의 기본값은 null이며 생성자에서 명시할 수 있다. 포인터 입력은 캔버스에 전달된다. 컨트롤을 지정해도 OS 접근성 API에 가상 영역을 노출하지는 않는다. [W3C HTML Canvas 2D Context REC 2015 §13](https://www.w3.org/TR/2015/REC-2dcontext-20151119/#hit-regions)

### 5.67 SVG foreignObject의 HTML 내용 (P63-10-a)

`SVGForeignObjectElement`는 `SVGGraphicsElement`를 상속하고 `x`, `y`, `width`, `height`의 실시간 `SVGAnimatedLength`를 제공한다. 사각형 값의 변경은 `getBBox()`와 인라인 SVG의 뒤이은 그리기에 반영된다.

인라인 SVG와 SVG 이미지에서 XHTML 네임스페이스 콘텐츠를 기존 HTML/CSS 배치기로 그린다. SVG의 위치와 변환, 배치 사각형의 클리핑을 적용한다. 렌더러는 삽입 HTML 하위 트리의 스타일과 SVG에서 물려받은 글꼴·글자색을 사용한다. 그림을 만드는 동안에는 외부 콘텐츠를 요청하거나 스크립트를 실행하지 않는다. 인라인 SVG의 포인터 대상은 바깥 SVG로 유지된다. [SVG 2 §12.4·12.5.2](https://www.w3.org/TR/SVG2/embedded.html#ForeignObjectElement)

### 5.68 SVG 필터 DOM (P63-10-b)

`SVGFilterElement`와 Filter Effects Level 1의 프리미티브·보조 광원·색 성분 요소는 각각의 프로토타입과 열거 상수를 제공한다. `baseVal`의 변경은 XML 속성과 렌더링에 연결된다. `animVal`은 현재 기본값을 읽기 전용으로 제공한다. `SVGNumberList`는 실시간 항목 접근과 목록 변경을 제공한다. `setStdDeviation(x, y)`는 두 값을 한 속성에 반영한다. [Filter Effects Level 1 §16](https://www.w3.org/TR/filter-effects-1/#dom-interfaces) · [SVG 2 기본 데이터 유형과 인터페이스](https://www.w3.org/TR/SVG2/types.html)

SVG 시간 애니메이션 및 조명 필터의 화소 연산은 제공하지 않는다. 필터의 기존 그리기 범위는 IMG-07에 기록했다.

### 5.69 선택 이미지·오디오·비디오 모듈 (P64)

이미지와 오디오 공급자는 컴포넌트와 같은 실행 클래스패스에서 자동으로 로드된다. `ImageDecoders`의 MIME 조회와 요청 `Accept`, 이미지 소스 선택, `AudioDecoders`와 미디어 요소의 `canPlayType()`은 현재 공급자에 맞춰 동작한다. `isVideoModuleAvailable()`로 비디오 공급자를 확인하고 `setVideoModuleEnabled(true)`로 새 비디오 로드에 적용한다. 지원되는 WebM 영상은 오디오 공급자가 빠지면 무음 시계로 재생된다.

기본 PNG·GIF·JPEG·BMP·WBMP, 인라인 SVG와 일반 WAV·AIFF·AU 재생, Web Audio 노드와 PCM 신호 처리는 기본 브라우저에서 동작한다. 이미지 공급자가 없으면 외부 선택 이미지 요청은 기존 실패 경로를 사용하고 APNG는 기본 PNG 프레임을 표시한다. Canvas에 선택형 출력 포맷을 요청하면 PNG로 대체한다. 오디오 공급자가 없으면 선택 오디오의 `canPlayType()`은 빈 문자열이고, `decodeAudioData()`는 `EncodingError`로 거부한다. 알려진 선택 오디오의 직접 탐색은 해당 주소를 포함한 미지원 오디오 문서를 보여 준다. `MediaRecorder`의 FLAC·Vorbis 인코딩에는 오디오 모듈이 필요하다. [형식별 소유권과 검증](FEATURE_MATRIX.md#85-선택형-미디어-소유권과-대표-입력-p64)

### 5.70 선택형 nativebridge (P68)

아래는 [NB-01~09](progress/nativebridge.md)의 구현 계약이다. 구현 상태는 기능 표에서 확인한다.

- `SwingWebPanel.setNativeBridgeEnabled(boolean)`과 `isNativeBridgeEnabled()`는 패널별 사용 허용 설정이다. 초기값은 true이며 미설치 상태에서도 설정할 수 있다. 변경은 새 로드와 새 컨텍스트에 적용한다. 기존 재생은 소스 교체까지, 기존 컨텍스트는 문서 폐기까지 유지한다. `clean()`은 설정을 보존하고 `dispose()` 뒤 설정 변경은 IllegalStateException이다.
- 정적 `isVideoModuleAvailable()`은 기본 허용 상태의 재생 가능 공급자를 조회한다. `isVideoModuleAvailable(boolean allowNative)`에 false를 주면 순수 Java 공급자만 조사한다. 브리지 비활성 상태의 설정 화면·패널은 브리지 클래스를 초기화하지 않는다. `setVideoModuleEnabled(true)`는 현재 허용된 공급자가 없으면 기존처럼 IllegalStateException이다. 패널의 비디오 기본값은 꺼짐이다. 브리지를 끌 때 대체 공급자도 없으면 비디오를 끈다.
- 데스크톱은 두 설정 모두 기본 true다. 설정 변경 시 브리지 허용을 먼저 반영한 뒤 저장된 비디오 선호와 실제 가용성을 적용한다. 기존 탭과 새 탭, 하위 프레임, 팝업에 같은 정책을 전달한다. 독립 플레이어도 시스템 우선순위를 따른다.
- 시스템이 지원하지 않는 형식만 CPU 공급자로 넘긴다. 취소·접근 거부·손상은 재시도하지 않는다. GPU와 미디어 초기화 성공 여부는 독립이다. 가속이 확인되지 않은 3D 모드는 null을 반환하며 WebGPU는 계속 미지원이다.

### 5.45 확장. FileSystem API 활성화 (P63-13-k, 구현 중)

`SwingWebPanel.setFileSystemApiEnabled(boolean)`은 한 컴포넌트에서 FileSystem API 사용을 허용한다. `isFileSystemApiEnabled()`로 설정을 조회한다. 기본값은 false다. 활성화한 뒤 생성된 스크립트 환경은 FileSystem 진입점을 노출한다. 비활성화하면 기존 함수·객체를 통한 추가 저장소 작업도 거부한다. 구성 변경은 EDT와 일반 스레드에서 요청할 수 있으며, 폐기한 컴포넌트의 설정 변경은 `IllegalStateException`을 발생시킨다.

Java 호스트 설정, 페이지·프레임·Worker의 비동기 진입점 노출 및 기존 함수·항목의 권한 재검사를 검증했다(P63-13-k1·k3). `requestFileSystem`과 `webkitRequestFileSystem`으로 볼륨을 요청한다. `navigator.getFileSystem()`의 Promise는 임시 볼륨의 루트 DirectoryEntry로 해결한다. `resolveLocalFileSystemURL`은 현재 오리진의 가상 URL만 해석한다. 가상 URL을 탐색할 수 있는 네트워크 스킴으로 추가하지 않는다. `FileEntry.createWriter`로 받은 FileWriter는 Blob 쓰기, 바이트 커서 이동, 절단, 쓰기 전 중단 및 진행 이벤트를 제공한다. 활성화된 Worker는 `requestFileSystemSync`와 `resolveLocalFileSystemSyncURL`, EntrySync 계열, FileWriterSync 및 FileReaderSync를 사용할 수 있다.

활성 상태의 문서와 Worker는 자신의 오리진에 배정된 가상 파일 트리를 사용한다. 불투명 오리진의 저장 요청은 거부한다. `clean()`은 파일 데이터를 지우고 활성화 설정을 유지한다. Web SQL의 `openDatabase`·`openDatabaseSync`는 항상 제공하지 않는다(P63-13-j).

컴포넌트 메모리에서 오리진별 TEMPORARY·PERSISTENT 볼륨을 유지한다(P63-13-k2). PERSISTENT 데이터는 같은 컴포넌트의 페이지 이동과 새로고침 뒤에도 남는다. 공개 `clean()`과 `dispose()`로 두 유형의 볼륨을 정리한다. 현재 한도는 볼륨당 파일 내용 16 MiB, 컴포넌트 전체 64 MiB와 항목 16,384개다. 루트 밖 경로와 파일 종류 불일치를 거부하고, 할당이나 변환이 실패하면 기존 파일과 디렉터리 상태를 보존한다.

## 6. 허용 스킴 정책 (P01-12)

| 스킴 | 정책 |
| --- | --- |
| `http`, `https` | 허용 |
| `ftp` | 허용(익명) |
| `classpath` | 특수 주소로 허용 |
| `blob` | 생성자 문서·워커와 같은 컴포넌트에서 사용. 프레임·하위 리소스·Fetch/XHR·명시적 다운로드는 생성자의 오리진을 적용하고, 최상위 이동은 File API의 파티션 예외를 적용 |
| `data` | Java 호스트의 `setPage`, iframe, 하위 리소스, Fetch/XHR, 전용 워커 및 명시적 다운로드에서 허용. 페이지가 시작한 최상위 이동, 팝업, 폼 제출, 서버 리디렉션은 차단. |
| `about:blank` | 특수 주소로 허용 |
| `about:text` | 내부 전용, `setPage` 로 지정 불가 |
| `file` | Java 호스트와 같은 파일 오리진 문서에서 로컬 일반 파일에 접근한다. 상대 경로, GET·HEAD를 지원한다. 원격 호스트, UNC 주소, 디렉터리 목록, 쓰기 메서드는 거부한다. |
| `javascript` | 페이지가 시작한 같은 오리진의 탐색에서 스크립트 실행 정책과 CSP를 통과하면 대상의 스크립트 환경에서 평가. Java 호스트의 `setPage`는 미지원 주소 오류 페이지로 처리. 가져오기·다운로드·리디렉션·메타 새로고침은 실행하지 않음. |
| `jar`, `mailto`, `ws(s)`, 그 밖 | **차단**. 서버/파일에 접근하지 않고 오류 페이지로 확정 |

차단 정책은 최초 주소, 리디렉션 주소, 하위 리소스(이미지/CSS/스크립트/오디오/글꼴) 모두에 적용한다. 클래스패스 주소가 `file:`/`jar:` URL 로 우회 변환되지 않는다.

로컬 파일 문서는 `file://` 오리진을 공유하며 네트워크 요청에는 로컬 출처를 `null`로 직렬화한다. HTTP 리디렉션, 원격·불투명 문서나 그러한 문서가 지정한 `<base>`는 로컬 파일에 접근할 수 없다. 파일 응답을 HTTP 캐시에 넣지 않는다.

`data:` 주소는 쉼표로 구분한 미디어 타입과 본문을 사용한다. GET은 퍼센트 바이트와 선택된 base64를 디코딩하고, 타입 누락이나 형식 오류에는 `text/plain;charset=US-ASCII`를 사용한다. 문서와 전용 워커의 오리진은 새 불투명 오리진이다. 문서의 저장소, 파일과 클래스패스 접근에는 그 오리진 제한을 적용한다. 하위 리소스는 CSP의 요청 목적별 소스 목록을 따르고, 콘텐츠는 일반 메모리 요청 크기 제한을 적용한다. 페이지가 시작한 최상위 이동을 차단하는 정책은 현행 브라우저 동작에 맞췄다. [RFC 2397](https://www.rfc-editor.org/rfc/rfc2397), [Fetch의 data URL 처리기](https://fetch.spec.whatwg.org/#data-url-processor), [MDN의 최상위 이동 설명](https://developer.mozilla.org/en-US/docs/Web/URI/Reference/Schemes/data#security_issues)

`javascript:` 탐색은 대상 문서의 URL·오리진과 CSP를 유지한다. 원시 문자열로 완료하면 문자열을 새 HTML로 해석하고 현재 이력 항목을 바꾼다. 이후 뒤로·앞으로 이동하면 생성한 HTML을 다시 읽는다. 예외나 다른 완료 값에서는 활성 문서가 그대로 표시된다. CSP의 인라인 탐색은 `script-src-elem`, `script-src`, `default-src` 순서의 대체 규칙으로 판단한다. [WHATWG HTML 탐색 절](https://html.spec.whatwg.org/multipage/browsing-the-web.html#the-javascript:-url-special-case), [CSP 인라인 검사](https://w3c.github.io/webappsec-csp/#effective-directive-for-inline-check)

새 iframe의 초기 실행 주소는 생성자의 오리진을 상속한 빈 문서를 대상으로 한다. 기존 프레임과 이름으로 연 창은 현재 문서를 대상으로 하며 프레임의 샌드박스와 기존 팝업 정책을 적용한다. `window.open`이 만든 창은 opener와 연결되어 초기 문서가 오리진을 공유하는 경우 실행 주소를 평가할 수 있다.

## 7. 파일 다운로드 계약 (P01-18)

- 다음에 해당하면 **페이지를 교체하지 않고** Swing 다운로드 팝업을 띄운다.
  1) 응답이 `Content-Disposition: attachment` 이다.
  2) 동일 오리진의 `<a download>` 링크이다.
  3) MIME이 표시 가능 형식(HTML, XHTML, 평문, Markdown, 이미지 및 미디어 표시 대상 등)이 아니다. CSV, JSON, XML과 로그는 텍스트로 표시한다. XML의 XHTML 루트는 XHTML 처리기를 사용한다.
- 판정은 링크 클릭을 기준으로 하되 폼 전송, 스크립트 이동, `setPage` 도 같은 판정을 쓴다.
- 같은 오리진의 `blob:` 링크는 DOM에 붙이지 않은 앵커의 `click()`으로도 저장할 수 있다. 샌드박스에서는 `allow-downloads`가 필요하다. 요청을 받아들인 뒤 주소를 해제해도 이미 확보한 바이트로 전송하며, 현재 페이지의 스크립트와 타이머는 계속 실행된다.
- `data:` 링크의 `download` 속성은 본문을 저장할 수 있게 한다. 프레임의 샌드박스 다운로드 제한과 일반 메모리 요청 크기 제한을 적용한다.
- 다운로드는 `getPage()`/`getContent()`/이력/주 문서 진행률을 **바꾸지 않는다**.
- 팝업은 파일명/출처 URL/크기, 저장 위치 선택(`JFileChooser`), 진행률(크기를 모르면 불확정), 취소, 완료/실패 결과를 제공한다.
- 팝업 생성은 호스트와 시험 코드가 대체할 수 있도록 **protected 메서드**(`protected DownloadHandle createDownloadPopup(DownloadRequest)`)로 분리한다.
- 헤드리스 환경(`GraphicsEnvironment.isHeadless()`)에서는 다운로드를 취소하고 상태 메시지로 알린다.
- `clean`/`dispose` 는 진행 중 다운로드를 취소하고 팝업을 닫는다. 완료된 파일은 지우지 않는다.

## 8. SSL 확장 지점 (P04-07, P32-07)

`protected void configureSsl(javax.net.ssl.HttpsURLConnection connection) throws java.io.IOException`을 최초 HTTPS 연결마다 호출한다.
기본 구현은 전역 설정을 변경하지 않고 JRE의 신뢰 저장소와 호스트 이름 검증을 사용한다. 5.31의 모듈을 켜면 그 연결에 모듈 팩터리를 설치한다.
호스트가 이 메서드를 재정의하면서 `super.configureSsl(connection)`을 호출하지 않으면 모듈은 자동 설치되지 않는다.

별도 팩터리의 협상 실패로 판정된 경우에만 동일한 HTTPS 주소를 JRE 기본 JSSE로 한 번 다시 시도한다. 이 재시도에는 보호 훅을 다시 호출하지 않는다.
인증서·호스트 이름·서명·Finished·다운그레이드 표식 검증 실패와 DNS·연결 거부·제한 시간에는 JRE 재시도가 없다.
최종 연결/TLS 실패에는 P04-08의 HTTP 재시도 조건을 적용한다. 기본 443 포트는 80으로, 명시한 다른 포트는 그대로 쓴다. HTTP 404/500은 연결/TLS 실패에 해당하지 않는다.

`Origin`/`Access-Control-Request-*` 헤더를 실어야 하는 요청(CORS 요청, 사전 요청, 시작한 오리진이 있는 POST/PUT/DELETE)은 JRE 가 그 헤더를 버리므로 소켓 기반 연결(`net.SocketHttpsURLConnection`)로 보낸다. 이 연결도 같은 `configureSsl` 을 부르며 `setSSLSocketFactory`/`setHostnameVerifier` 를 따른다. 인증서 사슬은 JRE 의 기본 신뢰 저장소(또는 재정의가 정한 소켓 팩터리)로, 호스트 이름은 RFC 2818 규칙으로 확인하며 JVM 전역 호스트 이름 검증기는 쓰지 않는다. JVM 프록시가 적용되면 JRE 연결을 쓰고 그 헤더는 사라진다.

## 8.1 문서 WebRTC (P55)

- 선택 TLS 모듈이 있을 때 문서에서 `RTCPeerConnection`을 열고 상대의 SDP를 교환할 수 있다. 검증한 UDP ICE·DTLS 경로에서 `RTCDataChannel`을 연다. 신뢰 채널의 문자열·바이너리 왕복을 두 Java 피어와 독립 Chromium에서 검증했다. 부분 신뢰 채널에는 `maxPacketLifeTime` 또는 `maxRetransmits` 중 하나를 지정하며, 둘 다 생략하면 신뢰 채널이 된다. 지정한 부분 신뢰 속성과 왕복을 두 Java 피어에서 확인했다.
- `createDataChannel(label, options)`는 `connecting` 상태를 반환한다. `open`이나 피어의 `datachannel` 이벤트에서 열린 채널을 확인한 뒤 `send()`에 문자열·Blob·BufferSource를 전달한다. 이진 수신 형식의 기본값은 `blob`이며 `arraybuffer`로 설정할 수 있다. `bufferedAmount`는 최초 송신을 기다리는 응용 바이트다. 채널을 닫으면 해당 스트림만 재설정한다.
- `RTCPeerConnection.addTrack(track, ...streams)`은 첫 협상 전에 로컬 마이크 및 카메라 트랙을 종류별 하나씩 등록하고 `RTCRtpSender`를 반환한다. PCMU·PCMA는 8000 Hz 모노다. 비디오를 활성화한 컴포넌트는 선택 모듈로 VP8을 송신·수신한다. 비활성 트랙은 오디오 무음 또는 검정 키 화면을 제공한다. 피어 닫힘은 송신 구독과 원격 트랙을 종료하며 로컬 장치는 `track.stop()` 또는 문서 폐기 때 해제한다.
- 수신 `track` 이벤트의 `MediaStream`은 `audio.srcObject` 또는 `video.srcObject`에 연결할 수 있다. 동일한 MSID 스트림에 속한 음성·영상은 `video` 요소 하나에서 동시에 재생된다. 한 ICE·DTLS 경로에 G.711 오디오 하나와 VP8 영상 하나를 BUNDLE로 연결할 수 있다. 데이터 채널은 별도 피어 연결이 필요하다. 비번들 복수 ICE 경로, 종류별 복수 RTP 트랙과 중복 페이로드의 RTP MID 다중화는 미지원이다. [WebRTC 검증 범위](progress/webrtc.md)
- `restartIce()`와 `createOffer({iceRestart:true})`는 새 ICE 인증과 DTLS 경로를 협상한다. 전환 후에는 새 `track` 이벤트의 스트림 또는 새 데이터 채널을 사용한다. 독립 브라우저의 ICE 재시작은 데이터 채널 시험에서 확인했다.

- `setMediaCapturePermission(address, camera, microphone)`은 해당 컴포넌트의 신뢰 가능한 오리진에 이후의 카메라·마이크 요청을 각각 허용한다. 경로가 포함된 URL은 오리진으로 정규화하며, 두 값을 모두 `false`로 지정하면 권한을 지운다. 기본값은 거부다. 보안 문서의 `navigator.mediaDevices.getUserMedia`에는 상위 문서와 iframe의 권한 정책도 적용한다.
- `setMediaCaptureProvider(provider)`로 호스트 장치 공급자를 지정하고 `null`로 Java Sound 마이크 기본값을 복원한다. 카메라 프레임은 호스트가 제공한다. 입력을 별도 스레드에서 열고 문서 폐기나 마지막 트랙 정지 때 닫는다. 합성 마이크 및 카메라를 검증했다. 실제 마이크의 PCM·닫힘 검증은 JRE 6에서 사용할 수 있는 입력 끝점이 필요하다.
- `RTCPeerConnection`의 `iceServers`에는 UDP STUN 및 UDP TURN URL을 최대 8개 지정할 수 있다. 각 `urls`는 문자열이나 배열을 받으며, TURN에는 `username`과 비밀번호 `credential`이 필요하다. 제안·응답은 같은 UDP 소켓에서 서버 반사 주소와 첫 성공 TURN 할당을 수집해 SDP에 포함한다. `iceTransportPolicy: "relay"`는 TURN만 사용하고 관련 주소·포트를 SDP에서 생략한다. 할당에 실패한 릴레이 전용 피어는 직접 연결을 시도하지 않는다. ICE 재시작은 새 소켓에서 다시 수집한다. 현재 JavaScript 피어는 로컬 IPv4 주소 한 개를 사용한다. TURN TCP·TLS는 미지원이다. [WebRTC 검증 범위](progress/webrtc.md)
- 로컬 설명을 적용하면 `icecandidate` 이벤트로 SDP 후보와 미디어별 빈 후보, 전체 완료를 나타내는 null 후보를 전달한다. 이벤트의 후보는 `RTCIceCandidate`이며 발견한 서버 URL을 읽을 수 있다. 현재는 SDP를 만들기 전에 후보 수집을 마치며, 로컬 이벤트는 적용 이후에 전달한다. `addIceCandidate`는 원격 후보와 완료를 시그널링 작업 순서에 따라 같은 ICE 세대에 반영한다. `canTrickleIceCandidates`는 원격 설명의 지원 여부를 반환하며, 원격 설명을 받기 전의 값은 null이다. 후보 없는 SDP 뒤에 후보를 전달해 Java 피어에서 실제 데이터 채널을 열었다.
- Chromium과 Trickle 후보·완료, ICE 재시작 및 숫자 원격 후보의 TURN 데이터 왕복을 검증했다. 호스트는 숨겨진 mDNS 이름을 인증된 직접 ICE 검사에서 학습할 수 있다. 릴레이 전용인 경우 원격 후보가 mDNS 이름만 제공하면 TURN 권한에 필요한 숫자 IP를 얻을 수 없다.

## 8.2 스크립트 IndexedDB (P63-11-a)

- Window와 Worker의 `indexedDB`는 같은 JVM 저장소의 같은 오리진에 연결된다. 불투명 오리진의 열기·삭제 요청은 `SecurityError`로 거부된다.
- 버전 변경·삭제 요청은 기존 연결에 `versionchange`를 보내고, 연결이 아직 열려 있으면 요청에 `blocked`를 보낸다. 연결 닫기는 진행 중인 트랜잭션이 끝날 때까지 기다린다.
- 한 렐름에서 요청은 작업 큐로 전달된다. 성공·오류 이벤트 처리기와 해당 마이크로태스크 안에서 추가 요청을 등록할 수 있다. 취소하지 않은 요청 오류는 트랜잭션을 중단한다.
- `clean()` 및 공개 `dispose()`는 프로세스 공용 카탈로그를 비운다. 호스트가 공유 저장소를 보존하는 방식으로 자식 창을 닫으면 카탈로그를 유지한다.
- 오리진과 DB별로 프로세스 임시 경로에 버전·스키마·레코드·인덱스를 보관한다. 새 연결에서 손상된 파일을 만나면 DB를 초기화한다. 파일 쓰기 실패 시 트랜잭션이 중단된다. RTCCertificate와 CryptoKey의 비공개 구현 데이터는 프로세스 내에 있고, 파일에는 해당 리비전의 핸들 번호를 기록한다. 검증한 범위는 STO-08·09에 기록한다.

## 8.3 Cache API (P63-11-b1)

- 보안 문맥의 Window와 Worker는 `caches`를 사용할 수 있다. 이름 있는 캐시는 프로세스 내에서 오리진별로 나뉜다. 본문과 헤더는 복사하며, `match`에 반환된 응답의 본문은 새로 한 번 읽을 수 있다.
- `put`에는 HTTP(S) GET 요청과 읽을 수 있는 응답을 넣는다. 상태 206과 `Vary: *`는 거부한다. `add`·`addAll`은 Fetch 성공 응답만 저장하고 배치 실패 시 변경을 적용하지 않는다. `match`, `matchAll`, `keys`, `delete`의 요청 대조는 선택한 URL 질의 문자열·메서드·Vary 규칙을 따른다.
- 사용자 `clean()` 및 공개 `dispose()`에서 프로세스 공용 캐시를 초기화한다. 캐시 최대 256개, 총 4,096 항목, 본문과 메타데이터 합계 64 MiB를 적용한다. Service Worker의 등록과 요청 가로채기는 P63-11-b2·b3에서 추적한다.

## 8.4 Service Worker (P63-11-b2·b3)

- 보안 HTTP(S) Window에서 같은 오리진 스크립트와 스코프를 등록한다. 진입 파일은 JavaScript MIME이 필요하고 리디렉션을 거부한다. 스크립트 디렉터리가 기본 스코프 상한이며, 같은 오리진의 `Service-Worker-Allowed` 응답 헤더가 범위를 지정할 수 있다.
- 등록부는 컴포넌트별이다. `clean()`과 공개 `dispose()`에서 이를 비우고 워커를 종료한다. 같은 컴포넌트에서 탐색하면 설치된 진입 스크립트를 재사용한다. 설치·활성화의 `waitUntil`에는 30초 실행 제한을 적용한다.
- 모듈 등록의 갱신은 진입점과 정적 의존 파일을 평가 전에 비교한다. 바이트가 같은 그래프는 기존 버전을 유지한다. 중단된 활성 워커를 다시 실행할 때는 설치한 모듈 응답을 재사용한다. 동적 가져오기는 Service Worker에서 거부한다.
- 가로채기 검증 범위는 같은 오리진의 최상위·프레임 탐색과 제어 문서의 HTTP(S) Fetch다. 버퍼에 담긴 요청 본문은 워커가 복사본을 읽으며 Fetch 모드, 자격 증명과 리디렉션 옵션을 유지한다. `respondWith`는 Cache 응답과 교차 오리진의 합성·CORS 응답을 처리한다. 교차 오리진 합성 응답에는 요청 모드의 헤더·본문 필터를 적용하며, 워커가 네트워크에서 받은 CORS 응답은 원래 공개 범위를 유지한다. Worker 자신의 Fetch가 같은 요청을 다시 가로채지 않는다.
- Blob 등 반복 가능한 전송 본문은 워커가 독립적인 ReadableStream으로 읽는다. 워커가 응답을 제공하지 않으면 HTTP 계층은 동일한 원본을 처음부터 전송한다.
- `respondWith`가 일회성 ReadableStream 응답을 받으면 헤더를 먼저 전달하고 소비자가 요청하는 청크를 워커 렐름에서 읽는다. 취소·읽기 제한 시간·스트림 오류는 전송을 끝내고, 메모리에 모으는 소비자는 HTTP 본문 한도를 따른다.
- 갱신한 워커는 이전 워커가 제어하는 문서가 모두 닫힌 때나 `skipWaiting()`으로 활성화된다. 한 창에서 새로 연 프레임은 기존 창이 실행 중인 제어 워커를 다시 시작하지 않는다.
- 활성 워커는 같은 오리진 Window를 `clients.get()` 또는 `clients.matchAll()`로 찾고, 자신의 등록을 사용하는 문서에 대해 `clients.claim()`을 호출할 수 있다. 창과 워커의 구조화 메시지는 송신자를 제공하며 전달 목록을 사용할 수 있다.
- 등록 해제 뒤 기존 제어 문서는 마지막 클라이언트가 닫힐 때까지 해당 워커를 사용한다. 새 탐색에는 해제한 등록을 사용하지 않는다. 직접 네트워크 요청의 수명은 워커를 만들었던 문서와 분리되어 있다.
- 원격 no-cors 응답의 내부 원문은 스크립트의 Response 본문 및 헤더와 분리한다. 클론이나 Cache에서 복원한 불투명 응답은 스크립트의 no-cors 요청에 전달할 수 있다. 캐시는 숨겨진 응답에 본문의 실제 길이와 무관한 일정한 사용량을 적용한다.
- 제어 문서의 no-cors 이미지 요청은 `destination="image"`로 워커에 전달한다. 워커를 거쳐 표시한 원격 이미지도 원격 오리진을 보존하며 캔버스에서 화소 읽기를 막는다. 수동 리디렉션 Fetch와 교차 오리진 CORS 전용 리소스는 현재 가로채기 지원 범위에 포함되지 않는다.

## 8.5 스크립트 Intl 로케일 (P63-13-g)

- `Intl.getCanonicalLocales`는 문자열, `Intl.Locale` 또는 유사 배열에서 언어 태그를 읽는다. ECMA-402 제13판의 문법을 확인하고 CLDR 48로 정규화한 결과를 첫 등장 순서로 반환한다.
- `Intl.Locale`은 언어·문자 체계·지역·변형과 유니코드 키워드 옵션을 처리한다. `maximize()`와 `minimize()`는 CLDR 48의 likelySubtags로 기본 부분 태그를 계산하고 확장을 유지한다.
- `Intl.Locale.prototype.getCalendars()`, `getCollations()`, `getHourCycles()`, `getNumberingSystems()`, `getTimeZones()`, `getTextInfo()`, `getWeekInfo()`는 번들의 CLDR 48 및 IANA tzdb 2026c 자료를 사용한다. 시간대 조회는 태그의 명시 지역을 기준으로 정렬된 ID를 반환한다. 주간 정보는 ISO 요일 번호로 시작일과 주말을 제공한다. 이 조회는 날짜·숫자 서식이나 정렬 서비스와 독립적이다. [ECMA-402 제13판 §15](https://tc39.es/ecma402/2026/#locale-objects)
- `Intl.ListFormat`은 CLDR 48에서 상속한 지역별 연결·선택·단위 템플릿을 사용한다. 긴 목록·짧은 목록·좁은 목록 각각에 대해 문자열 또는 유형을 표시한 조각을 돌려준다. 입력은 문자열 원소를 내는 이터러블이다. [ECMA-402 제13판 §14](https://tc39.es/ecma402/2026/#listformat-objects)
- `Intl.PluralRules`는 CLDR 48의 기수·서수·구간 규칙을 사용한다. 숫자뿐 아니라 BigInt와 수를 나타내는 문자열의 정밀도를 유지하고, 유효 자리·소수 자리·반올림 방향·단위·끝 0과 축약 표기의 자릿수로 복수형 범주를 결정한다. [ECMA-402 제13판 §17](https://tc39.es/ecma402/2026/#pluralrules-objects), [UTS #35 Part 3의 복수형 피연산자](https://www.unicode.org/reports/tr35/tr35-numbers.html#Operands)
- `Intl.RelativeTimeFormat`은 CLDR 48의 긴·짧은·좁은 상대 시간 표현을 사용한다. `numeric: "auto"`는 로케일에 있는 `어제`와 같은 표현을 쓴다. `formatToParts`는 분할한 숫자 부분에 시간 단위를 붙인다. `numberingSystem`이나 `nu`로 지정할 수 있는 자료는 열 개의 십진 숫자 매핑을 제공하는 체계다. [ECMA-402 제13판 §18](https://tc39.es/ecma402/2026/#relativetimeformat-objects)
- `Intl.Collator`와 `String.prototype.localeCompare`는 같은 로케일 조회와 비교 옵션을 사용한다. Unicode 18 NFC 정규화 후 JRE의 지역별 정렬 자료를 적용하며 숫자 열, 민감도, 대소문자 우선 및 구두점 무시를 처리한다. 명시적 정렬 맞춤화는 독일어 전화번호부 `phonebk`를 제공한다. 다른 맞춤화의 기본 선택은 JRE의 해당 로케일에 따른다. [ECMA-402 제13판 §10](https://tc39.es/ecma402/2026/#collator-objects)
- `Intl.Segmenter`는 Unicode 18 UAX #29의 기본 글자·단어·문장 경계를 사용한다. Segments의 `containing()`과 반복자가 원래 UTF-16 위치를 제공하며, 단어 단위에는 `isWordLike`가 붙는다. 언어별 사전 분할과 약어 맞춤화는 제공 범위에 포함되지 않는다. [ECMA-402 제13판 §19](https://tc39.es/ecma402/2026/#segmenter-objects), [UAX #29 개정 49](https://www.unicode.org/reports/tr29/tr29-49.html)
- `Intl.NumberFormat`, `Number.prototype.toLocaleString`, `BigInt.prototype.toLocaleString`은 CLDR 십진·백분율·과학·공학·통화·단위·축약 서식을 적용한다. 범위 출력은 반올림된 끝값에 따라 공유 부호·통화와 양쪽 수를 표시한다. [ECMA-402 제13판 §16](https://tc39.es/ecma402/2026/#numberformat-objects)
- `Intl.DateTimeFormat`과 Date의 세 지역화 메서드는 CLDR 48 날짜·시간 패턴과 IANA 2026c 전환을 사용한다. ISO 8601·그레고리·불기·중화민국·일본력, 명시 IANA 이름 또는 숫자 오프셋, 시간대에 따른 하루 시간대 및 날짜 범위의 공유 부분을 제공한다. 시간대 이름은 가능한 경우 JRE 번역을 쓰고 약어·오프셋으로 대체한다. [ECMA-402 제13판 §11](https://tc39.es/ecma402/2026/#datetimeformat-objects)
- `Intl.DisplayNames`는 언어·지역·문자·통화·달력·날짜 필드의 표시 이름을 사용하며 `Intl.supportedValuesOf`는 각 키의 정준 지원 값으로 새 배열을 만든다. `Intl.DurationFormat`은 단위 이름 또는 디지털 시·분·초와 소수를 표시하고 조각마다 단위를 제공한다. [ECMA-402 제13판 DisplayNames](https://tc39.es/ecma402/2026/#displaynames-objects) [ECMA-402 제13판 DurationFormat](https://tc39.es/ecma402/2026/#durationformat-objects)
- 로케일별 자료 조회와 숫자·날짜·정렬 등의 서비스는 P63-13-g에서 구현을 추적한다. 현재 `toLocaleString`과 `localeCompare`에는 기존 ECMA-262 기본 동작이 적용된다.

## 8.6 스크립트 음성 합성 (P63-13-e)

- Window는 `speechSynthesis`와 `SpeechSynthesisUtterance`를 제공한다. 설치한 로컬 음성은 미국 영어 `en-US`이며 음성 목록 확인이 끝나면 `voiceschanged`를 전달한다. 잘 구성된 SSML은 텍스트를 추출해 읽는다.
- 발화 큐는 창마다 분리한다. 일시정지 상태는 새 요청과 취소 후에도 유지한다. `start`, `boundary`, `pause`, `resume`, `end` 또는 `error`를 페이지 작업 큐로 전달한다. 페이지 종료 시 큐와 진행 중인 발화를 중단한다.
- 오디오 출력은 기존 오디오 출력 팩터리를 사용하며 기본 구현은 Java Sound다. 출력 장치를 열 수 없으면 `audio-hardware`, 대기 요청의 취소는 `canceled`, 재생을 시작한 요청의 중단은 `interrupted` 오류로 알린다. 입력의 최대 길이는 UTF-16 32,767 단위, 창의 대기열은 256건이다.

## 8.7 스크립트 음성 인식 (P63-13-f)

- 보안 Window의 `SpeechRecognition`과 별칭 `webkitSpeechRecognition`은 호스트에서 문서에 마이크 캡처 권한을 허용한 경우에만 입력을 연다. 캡처 장치와 공급자는 `getUserMedia`와 같은 호스트 설정을 사용한다. 동의가 없거나 요청한 언어의 로컬 모델을 사용할 수 없으면 장치를 열기 전에 오류를 전달한다.
- 로컬 모델은 미국 영어 `en-US`에서 `down`, `go`, `left`, `no`, `right`, `stop`, `up`, `yes`의 고립 발화를 분석한다. 캡처 정보는 인식 작업 안에서 사용하고 네트워크로 보내거나 보관하지 않는다. 일반 받아쓰기와 문장 부호 결과는 지원하지 않는다.
- `start()`, `stop()`, `abort()`와 캡처 수명 이벤트, 결과·불일치·오류 이벤트를 제공한다. 모호한 입력은 `nomatch`, 권한 오류는 `not-allowed`, 장치 오류는 `audio-capture`로 알린다. 기본 API에는 원격 인식 서비스나 다운로드하는 언어 팩이 없다.

## 8.8 선택 WebAssembly 모듈 (P65)

`swingwebpanel-wasm.jar`가 클래스패스에 있으면 문서·Worker·독립 엔진 realm에 `WebAssembly`(Core 2.0, JS API 2.0, Web API 2.0 CR)를 설치한다. 없으면 `typeof WebAssembly`는 `undefined`이고 다른 동작은 같다. 데스크톱 앱은 `desktop-wasm` 프로필이나 배포판의 `lib/`로 포함한다.

- 컴파일 한도(JS API §7): 모듈 1 GiB, 타입·함수·전역 1,000,000, import·export·데이터 세그먼트·테이블 100,000, 함수 매개변수·결과 1,000, 함수 본문 7,654,321바이트, 지역 변수 50,000. 넘으면 `CompileError`(`validate`는 `false`).
- 테이블 크기 10,000,000, 메모리 65,536페이지. `grow` 실패는 `RangeError`다. 메모리는 Java 배열이므로 실제 상한은 힙과 2 GiB 배열 한도다.
- 호출 깊이 20,000을 넘으면 `RangeError`다. 실행 시간 제한과 취소는 문서의 스크립트 제한을 따른다.
- 컴파일에는 CSP `script-src`(`wasm-unsafe-eval`·`unsafe-eval`)를 적용한다.
- 공유 메모리·스레드는 2.0 판본 밖이라 지원하지 않는다. 키를 가진 메모리 버퍼는 `transfer`·`postMessage` 전송으로 분리할 수 없다.
- 판본: Core 2.0, JavaScript Interface 2.0, Web API 2.0은 2024-12-17 W3C Candidate Recommendation Snapshot을 따른다([적용 기준](progress/webassembly.md#적용-기준)). 스레드, GC, 예외 처리, memory64, 다중 메모리, Relaxed SIMD는 판본 밖이라 해석 단계에서 거부하며, JavaScript 호출에서는 `CompileError`로 보고된다.
- 설치: 클래스패스에 `swingwebpanel-wasm.jar`를 엔진 클래스(`swingwebpanel-js.jar` 또는 합본 `swingwebpanel.jar`)와 함께 둔다. Maven 좌표는 `org.duckdns.hjow:swingwebpanel-wasm:0.5.0`이고, 로컬 빌드는 `mvn -pl wasm -am -Dmaven.test.skip=true package`다.
- 미확인 환경: 실행 검증은 JRE 6u45에서만 했다. JRE 7·8·Zulu 25와 Linux는 실행하지 않았다(Linux는 [LNX-01](progress/linux-verification.md)). WPT 예상 실패 16건과 건너뛴 WPT 파일 2건(`wasm_stream_*`)의 사유는 [진행 기록](progress/webassembly.md#p65-04-c02-계약과-배포-대조-2026-12-19)에 있다.

## 9. 타임아웃/제한 기본값 (P04-03 에서 상수로 확정)

| 상수 | 기본값 | 초과 시 |
| --- | --- | --- |
| 연결 제한 시간 | 15 초 | 오류 페이지(연결 시간 초과) |
| 읽기 제한 시간 | 30 초 | 오류 페이지(응답 시간 초과) |
| 최대 리디렉션 | 20 회 | 오류 페이지(리디렉션 초과) |
| 최대 메모리 응답 크기 | 16 MiB | 오류 페이지(응답 과대) |
| 다운로드 크기 | 제한 없음(파일로 스트리밍) | - |

## 10. 검증 사례 목록 (연결 대상)

| ID | 대상 | 확인 내용 |
| --- | --- | --- |
| C-INIT-1 | 초기 상태 | 3절 표 전체 |
| C-UA-1~4 | User-Agent | 고정 앞부분, 추가값 설정·조회·초기화, null·CR·LF 거부, 요청·워커·팝업 반영 |
| C-PAGE-1~8 | setPage | 비동기, 로딩 중 이전 페이지 반환, 확정 시 일괄 교체, IAE 입력, 차단 스킴 오류 페이지, 오래된 응답 폐기 |
| C-JS-1~3 | JS 설정 | 기본 true, false 시 script 중지, true 복귀 후 다음 로드부터 실행 |
| C-HIST-1~8 | 이력 | 경계, 정확한 n칸, 분기 이력 삭제, 동일 URL, 리디렉션 한 건, `setContent` 복원, 복사본 |
| C-REFRESH-1~5 | 새로고침 | 캐시/조건부/force, `about:text`/`about:blank`, 이력 불변 |
| C-CONTENT-1~6 | 원문 | 수신 원문 보존, DOM 변경 무영향, 오류 본문, 내부 생성 문서 |
| C-SETCONTENT-1~6 | setContent | null/빈/MIME 정규화/미지원 MIME, `about:text`, 이력 |
| C-STATUS-1~5 | 상태/진행률 | 3절/5.11 표, -1, 취소된 요청 무시 |
| C-LINK-1~6 | 링크 | 등록/중복/제거, ENTERED/EXITED/ACTIVATED, 취소/기본 이동, `removeHyperlinkEvents` 후 내부 이동 |
| C-CLEAN-1~5 | clean | 유지/삭제 항목 표, 공유 localStorage 영향, 진행 중 취소 |
| C-DISPOSE-1~5 | dispose | 반복 호출, 폐기 후 변경 ISE/조회 빈 상태, 리스너 제거 표 |
| C-HEADERS-1~6 | 헤더 | 덮어쓰기, 대소문자, UA 제외, 검증 거부, 복사본 |
| C-COOKIE-1~5 | 쿠키 | 형식, 정렬, 동명 쿠키, 만료, 컴포넌트 분리 |
| C-STORAGE-1~6 | 저장소 | 복사본, 오리진 분리, session 분리/local 공유 |
| C-DOWNLOAD-1~8 | 다운로드 | 7절 전체 |
| C-SSL-1~3 | SSL | protected 재정의 호출, HTTPS 실패 후 HTTP 재시도, 404 비재시도 |
| C-TLS-1~3 | 선택 TLS (5.31, P32) | `OptionalTlsModuleAbsentTest`와 `OptionalTlsBrowserTest`. 클래스 로더·토글·EDT·수명, HTTPS·CORS·팝업, 협상과 인증서 거부의 재시도 순서 |
| C-CONSOLE-1~8 | 콘솔 리스너(5.20) | log/error 수준·문자열·인수·위치·EDT, 모든 콘솔 메서드의 수준, Swing 등록 규칙, 리스너 예외 격리, 브라우저 보고의 종류, 모든 스크립트 실행 위치, 프레임/Worker 표시, 대량 출력 상한, 이동·clean·dispose·JavaScript 설정 |
| C-MESSAGE-1~8 | 호스트 메시지(5.22, P27) | `HostOutboundMessageTest`: 1 대상 오리진·신뢰 이벤트, 2 파싱 중 발신·이동 취소. `HostInboundMessageTest`: 3 준비 알림·EDT 응답, 4 값과 전달 오류, 5 프레임·Worker·교체 응답. `HostMessageQueueTest`: 6 마이크로태스크와 리스너 예외, 7 대기 건수·바이트. `HostMessageLifecycleTest`: 8 비활성·정리·폐기와 약한 수명. 클래스패스 왕복은 `MessageExample --smoke`. |
| C-ROOTCLOSE-1~8 | 본 창 닫기 허용(5.23, P30) | `RootWindowClosingTest`: 1 기본값·속성 통지·`clean()` 유지·폐기 뒤 ISE, 2 기본값에서 무시와 콘솔 경고, 3 허용 시 EDT 한 번·작업과 마이크로태스크 뒤(파싱 중 스크립트 포함)·`closed`·반복 호출·타이머/프라미스/인라인 핸들러, 4 프레임(같은/다른 오리진, 샌드박스, 프레임 자신), 5 페이지 이동은 취소하지 않고 호스트 조작은 취소, 6 언로드 이벤트 한 번. `core.WebContentWindowClosingTest`: 7 웹 콘텐츠가 만든 창 경로. `RootWindowClosingExitMain`(Maven `run-root-close-exit`): 8 기본 구현의 `System.exit(0)`을 별도 JVM 에서 확인(허용 시 종료 코드 0, 대조로 미허용 시 3) |
| C-COOKIEJAR-1~4 | 쿠키 저장소 공유와 삭제(5.24, P31-04) | `CookieJarTest`: 1 같은 저장소의 컴포넌트가 요청과 `document.cookie` 에서 쿠키를 공유하고 다른 저장소·자기 저장소에는 보이지 않음, 2 폐기해도 공유 저장소는 남고 폐기된 컴포넌트는 빈 상태, 3 `clean()` 은 유지·`clearCookies()` 와 `CookieJar.clear()` 는 삭제, 4 null 저장소와 폐기 뒤 호출의 예외 |
| C-TITLE-1~3 | 살아 있는 문서의 제목(5.25, P31-04, P35-11) | `LiveTitleTest`: 1 읽은 뒤 `document.title`·텍스트 노드·요소 제거와 재생성이 `getTitle()` 과 EDT 의 `title` 속성에 순서대로 반영, 2 파싱 중에 생성·변경·제거한 제목을 첫 확정에 반영, 3 프레임 문서의 제목은 영향 없고 프레임이 바꾼 부모 제목은 반영 |
| C-EDITCMD-1~5 | 호스트의 편집 명령과 명령 키 소비(5.26, P31-05-a) | `core.EditCommandsTest`: 1 편집 호스트에서 모두 선택·복사·잘라내기·붙여넣기와 이벤트 순서, 키 이벤트 없음, 2 폼 텍스트 컨트롤, 3 편집할 수 없는 페이지와 다른 스레드의 호출, 4 폐기 뒤 예외, 5 소비하는 키와 소비하지 않는 키 |

| C-FONT-1~5 | 컴포넌트별 기본 글꼴(5.27, P31-07) | `DefaultFontsTest`: 1 기본 크기와 크기 키워드·루트 백분율·rem, 살아 있는 페이지의 재계산, 2 표준 글꼴과 작성자 규칙, 3 일반 이름의 패밀리와 설치되지 않은 패밀리, 4 고정폭 크기(제목 안, 중첩, 작성자 규칙), 5 인수·통지·`clean()`·프레임·다른 컴포넌트·폐기 |
| C-PRINT-1~6 | 인쇄(5.30, P31-10) | `PrintoutTest`: 1 쪽 나눔(줄 사이, 강제 나눔과 별칭, `break-inside: avoid`, 잘리는 보통 상자, 치환 요소, `orphans`/`widows`), 2 인쇄 매체와 `@page`(크기, 여백, `:first`, `landscape`, 화면은 그대로), 3 배경 없는 인쇄·`print-color-adjust: exact`·배경 있는 인쇄와 캔버스 채우기, 4 `beforeprint`/`afterprint` 순서와 반영, `window.print()` 의 `printRequested()`, 5 폭에 맞게 줄이기·고정 배치 상자의 되풀이·확대 비율과 화면 상태 유지, 6 인수·빈 페이지·없는 쪽·평문 페이지·기본 `printRequested()`·폐기 |
| C-FIND-1~5 | 페이지 안 찾기(5.29, P31-09) | `FindInPageTest`: 1 개수와 다음·이전·끝에서 돌기·대소문자 구분·없는 글·지우기, 2 표시되는 글(인라인 요소, 접힌 공백, 자동 줄 바꿈, 블록 경계, 숨겨진 글, 스크립트 글, 한글), 3 강조의 화소 색과 현재 일치로 스크롤·지운 뒤의 화소, 4 페이지 변경 따라가기·다른 페이지에서 끝남·EDT 통지, 5 인수·빈 페이지·평문 페이지·폐기 |
| C-POPUP-1~10 | 페이지가 여는 창과 팝업 차단(5.28, P31-08) | `PopupWindowsTest`: 1 차단과 사용자 조작(한 번에 창 하나, 설정 끔, 속성 통지, 창 기능), 2 여는 창의 제어(동기 `about:blank`, `document.write`, DOM, `location`, `opener`, sessionStorage 복사, 이름 재사용), 3 닫기(여는 창·자신·읽는 중, 언로드 한 번, 본 창 정책 미사용), 4 `noopener` 와 다른 오리진(메시지 왕복, 접근 거부, 여는 창의 닫기), 5 새 창이 필요한 링크·폼(제안, 기존 동작, POST 본문, 스크립트 제출 차단), 6 사용자의 선택(Ctrl·Shift·가운데 단추, 취소된 클릭), 7 수명(거절, 여는 창 폐기, localStorage 유지, 폐기 뒤 예외, 스레드 종료), 8 한계(창을 보일 수 없음, 파싱 중 호출, 샌드박스), 9 COOP 로 관계 끊기, 10 기본 팝업 대화 상자(실제 창). `core.DocumentLoopTest`: 공유 문서 루프 |

사례 ID는 구현 시 `browser/src/test/java`의 메서드 이름에 포함하고 `FEATURE_MATRIX.md`의 검증 사례 열과 일치시킨다.
