# SwingWebPanel

한국어 · [English](README.md)

## 소개

Java 의 Swing 용 웹 브라우저 컴포넌트입니다.    
일부 에셋을 제외하면 순수 자바로 구현되어 있습니다.
```java
import java.awt.BorderLayout;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
public class JavaBrowser extends JFrame {
    private SwingWebPanel web;
    public JavaBrowser() {
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(600, 400);
        setLayout(new BorderLayout());
        
        web = new SwingWebPanel();
        add(new JScrollPane(web));
        
        web.setPage("https://www.w3.org/");
    }
    public static void main(String[] args) {
        new JavaBrowser().setVisible(true);
    }
}
```
Java 6 이상 버전을 모두 지원합니다.
    
Maven 을 통한 의존성 주입이 가능합니다.    
SwingWebPanel 컴포넌트 사용 시 다음 사항을 dependencies 에 넣습니다.
```xml
<dependency>
    <groupId>org.duckdns.hjow</groupId>
    <artifactId>swingwebpanel</artifactId>
    <version>0.5.0</version>
</dependency>
```
만약 Swing 컴포넌트가 아닌 스크립트 엔진으로만 사용한다면 다음과 같이 사용하면 됩니다.
```xml
<dependency>
    <groupId>org.duckdns.hjow</groupId>
    <artifactId>swingwebpanel-js</artifactId>
    <version>0.5.0</version>
</dependency>
```
    
오픈소스 라이센스에 따라, 이 컴포넌트를 사용함에 따른 결과는 사용자 책임입니다.    
프로젝트 특성상 보안 취약점 이슈가 자주 발생할 수 있으므로,    
되도록이면 자체 개발한 홈페이지 혹은 프로젝트 내장 웹페이지 출력 용도로만 사용하는 것을 권장합니다.
    
우리 프로젝트에서는 AI를 적극 사용하여 개발하고 있습니다.
    
## 소개 (AI 작성)

Java Swing 에서 쓰는 웹 브라우저 컴포넌트입니다. HTML 파서, CSS 처리기, 레이아웃/렌더링 엔진, JavaScript 엔진(ECMA-262 제17판, ECMAScript 2026 기준), DOM, 이미지/오디오 디코더, HTTP/HTTPS/FTP 요청 계층을
**순수 Java로 직접 구현**했습니다. 기본 빌드는 Java만으로 실행할 수 있습니다. 선택 모듈 `nativebridge`는 GPU 가속과 시스템 비디오에 JNI를 사용합니다.

HTML·CSS·JavaScript의 지원 범위와 브라우저 호환성 차이는 [기능 표](docs/FEATURE_MATRIX.md)에 있습니다.
JavaScript는 이전 판본과 ES2026 기능을 함께 검증합니다. 프로젝트의 검증 결과와 작업 계획은 [진행 기록](docs/PROGRESS.md)과 [개발 계획](AGENTS.md)에 있습니다.

## 요구 사항

- Java 6 이상. 제품 코드는 Java 6 문법/API 만 쓰며 JRE 6 에서 검증합니다(`C:\Program Files\Java\jdk1.6.0_45`, 다른 경로는 환경 변수 `JAVA6_HOME`).
- JRE 6u45의 JSSE는 TLS 1.0까지 지원하며 클라이언트 SNI가 없습니다. 선택 모듈로 Java 6·7에서 TLS 1.3과 1.2를 사용할 수 있습니다.
  (더 새로운 JRE 에서는 그 JRE 가 지원하는 프로토콜을 씁니다).

## 빌드와 시험

저장소 루트에서 Maven 3.8.8 이상을 JDK 8 이상으로 실행합니다(`JAVA_HOME`). 컴파일과 회귀 시험에는 별도로 설치한 JDK 6을 사용합니다.
기본 경로는 Windows의 `C:\Program Files\Java\jdk1.6.0_45`와 Linux의 `/usr/lib/jvm/java-6-openjdk`입니다.
설치 경로가 다르면 `JAVA6_HOME`을 지정합니다. 빌드는 JDK 6의 `javac`와 `java`를 확인하고 잘못된 경로 또는 버전에서 실패합니다.

| 하는 일 | 명령 |
| --- | --- |
| 전체 시험과 패키징 | `mvn verify` |
| JAR만 만들기 | `mvn -Dmaven.test.skip=true package` |
| 엔진 시험만 | `mvn -pl engine test` |
| 이름에 `BrowserJarsTest`가 들어간 시험 실행 | `mvn "-Dtest.filter=BrowserJarsTest" test` |
| 오프라인 검증 | 플러그인을 한 번 받은 뒤 `mvn -o verify` |
| 로컬 Maven 저장소에 설치 | `mvn install` |

`run-regression`에서 빌드가 실패하면 해당 모듈의 `target/regression.log`에서 `FAIL` 또는 `TIMEOUT` 줄과 이어지는 스택 추적을 확인합니다. 브라우저 모듈의 파일은 `browser/target/regression.log`입니다.

`build.sh`/`build.bat`, `test.sh`/`test.bat`, `engine/build.*`와 `engine/test.*`도 Maven을 호출합니다. 시험 스크립트는 기존 `--filter 문자열`을 받습니다.
예제 실행은 `examples/run.sh BlankPageExample` 또는 `examples\run.bat BlankPageExample`을 사용합니다. [예제 목록](examples/README.md)

엔진은 스크립트 동작을 바꾸지 않는 내부 최적화(빠른 경로, 변수 칸, 공유 객체 배치, 내부에 함수가 없는 함수의 늦은 파싱)를 씁니다. 진단할 때는 시스템 속성 `swingwebpanel.js.optimizations`(`all`, `none`, `fast-paths,slots,shapes,lazy-functions` 목록)로 새 realm의 묶음을 끄거나 `JsRealm.getOptimizations()`로 realm 하나의 설정을 바꿀 수 있습니다. [성능 조사 기록](docs/progress/js-perf.md)

Eclipse에서는 저장소 루트를 **Existing Maven Projects**로 가져오면 부모 POM과 모듈을 선택할 수 있습니다.

### Javadoc 생성

Windows 명령 프롬프트에서 `javadoc.bat`, POSIX 셸에서 `sh javadoc.sh`를 실행합니다. JDK 6이 기본 경로에 없으면 `JAVA6_HOME`을 지정합니다. Maven 빌드는 필요하지 않습니다.

생성이 끝나면 `docs/javadoc/engine/index.html`, `docs/javadoc/tls13/index.html`, `docs/javadoc/browser/index.html`, `docs/javadoc/examples/index.html`, `docs/javadoc/desktopapp/index.html`을 열 수 있습니다.

### JAR 구성

이 체크아웃의 Maven 버전은 `0.5.0`입니다. `mvn install` 후 브라우저와 엔진을 함께 쓰려면 `org.duckdns.hjow:swingwebpanel:0.5.0`을,
엔진만 쓰려면 `org.duckdns.hjow:swingwebpanel-js:0.5.0`을 의존성에 추가합니다.

Maven 없이 실행하는 애플리케이션은 **`browser/target/swingwebpanel.jar` 하나를 클래스패스에** 두면 됩니다.

| 파일 | 내용 |
| --- | --- |
| `browser/target/swingwebpanel.jar` | 브라우저와 JavaScript 엔진의 합본 |
| `browser/target/swingwebpanel-browser.jar` | 브라우저. 실행 시 엔진 JAR 필요 |
| `engine/target/swingwebpanel-js.jar` | 독립 JavaScript 엔진과 `javax.script` 제공자 |
| `pdf/target/swingwebpanel-pdf.jar` | 선택형 PDF 뷰어와 브라우저 공급자. [PDF 진행 상태와 설계](docs/progress/pdf.md) |
| `wasm/target/swingwebpanel-wasm.jar` | 선택형 WebAssembly Core 2.0·JavaScript Interface 2.0·Web API 2.0 순수 Java 구현. [WebAssembly 진행 기록](docs/progress/webassembly.md) |
| `image/target/swingwebpanel-image.jar` | 선택형 APNG 애니메이션, 외부 SVG, ICO/CUR, WebP, AVIF, JPEG XL, JPEG XR |
| `audio/target/swingwebpanel-audio.jar` | 선택형 MP3, FLAC, Vorbis, Opus와 WAV·AIFF-C·AU 확장 형식 |
| `video/target/swingwebpanel-video.jar` | 선택형 WebM VP8, VP9, AV1 재생 |
| `nativebridge/target/swingwebpanel-nativebridge.jar` | [별도 빌드하는 GPU 가속과 시스템 비디오](#선택형-gpu-가속과-시스템-비디오) |

예제는 `examples/target/`에 별도로 빌드됩니다. SwingWebPanel 로 만든 웹 브라우저 앱(탭, 북마크, 설정, 찾기, 인쇄 등)은 `desktopapp/target/swingwebpanel-desktopapp.jar`로 빌드되며 `java -jar`로 실행합니다([desktopapp/README.md](desktopapp/README.md)). Maven 플러그인은 빌드에만 쓰이며 제품에 외부 런타임 라이브러리가 추가되지 않습니다.

`desktopapp/dist.sh` 또는 `desktopapp\dist.bat`로 Windows ZIP과 Linux tar.gz를 `desktopapp/target/dist/`에 생성합니다. 압축을 풀고 내장 런처를 실행하면 PATH, `JAVA_HOME` 순서로 Java를 찾습니다. [데스크톱 배포판](desktopapp/README.md#zip-및-targz-배포판)

Maven에서 필요에 따라 `org.duckdns.hjow:swingwebpanel-image`와 `org.duckdns.hjow:swingwebpanel-audio`를 추가하거나 해당 JAR를 브라우저의 실행 클래스패스에 넣습니다. 기본 브라우저는 PNG·GIF·JPEG·BMP·WBMP, 인라인 SVG, 그리고 기본 WAV·AIFF·AU를 지원합니다. 데스크톱 압축에는 선택 미디어 JAR가 `lib/`에 들어 있습니다. [미디어 형식과 모듈 범위](docs/FEATURE_MATRIX.md#85-선택형-미디어-소유권과-대표-입력-p64)

`SwingWebPanel.showSource()`는 현재 페이지의 원문을 읽기 전용 창으로 엽니다. HTML·XHTML·텍스트의 기본 컨텍스트 메뉴에서는 포인터 또는 포커스가 있는 프레임의 원문을 열 수 있습니다. 원문 창은 찾기와 UTF-8 저장을 지원합니다. [소스 보기 계약](docs/API_CONTRACT.md#539-기본-컨텍스트-메뉴와-소스-보기-p57)

### PDF 보기

선택 PDF JAR과 브라우저·엔진 의존성을 실행 클래스패스에 넣습니다. 독립 `SwingWebPanel`은 PDF 표시가 기본적으로 꺼져 있으므로 `isPdfModuleAvailable()`로 공급자를 확인한 뒤 이동 전에 `setPdfModuleEnabled(true)`를 호출합니다. 활성화하면 주 문서·프레임·팝업의 PDF를 도구 모음과 함께 표시합니다. 첨부 응답은 다운로드합니다. 별도 Swing 컴포넌트 `org.duckdns.hjow.swingwebpanel.pdf.PdfViewer`도 제공하며 `setSource(File)`, `setSource(URL)`, `setSource(byte[])`로 문서를 열고 사용 후 폐기합니다. 데스크톱 배포판은 모듈을 포함하고 PDF 표시를 기본 활성화합니다.

PDF에 글꼴이 내장되어 있지 않고 시스템에서 해당 문자를 표시할 수 없으면 단일 TrueType 윤곽 글꼴 파일을 등록할 수 있습니다. 파일을 등록 순서대로 검사해 문자를 표시할 수 있는 글꼴을 선택합니다. 아래처럼 문서를 열기 전에 등록합니다. 이미 표시한 문서에 적용하려면 다시 열거나 새로고침합니다. 같은 메서드를 인수 없이 호출하면 이후 문서의 파일 등록을 해제합니다.

```java
viewer.setFallbackFontFiles(new File("first.ttf"), new File("second.ttf"));
panel.setPdfModuleEnabled(true);
panel.setPdfFallbackFontFiles(new File("first.ttf"), new File("second.ttf"));
```

PDF 인쇄는 쪽마다 원본 용지 크기를 요청하지만 실제 용지는 JRE와 프린터가 결정합니다. JRE 6의 Microsoft Print to PDF에서는 Letter와 A4가 유지됐고 비표준 크기는 A4로 바뀌었습니다. PDF 2.0 전체와 임의 용지 크기의 지원은 아직 완성되지 않았습니다. [PDF API와 제약](docs/API_CONTRACT.md#543-독립-pdf-뷰어-및-브라우저-표시-p62)

### WebAssembly

`wasm/target/swingwebpanel-wasm.jar`를 엔진 클래스와 함께 실행 클래스패스에 넣거나 Maven 의존성 `org.duckdns.hjow:swingwebpanel-wasm`을 추가합니다. 그러면 문서, Worker, 독립 엔진 실행 환경에 `WebAssembly` 전역이 생깁니다. JAR가 없으면 `typeof WebAssembly`는 `undefined`이고 나머지 페이지 동작은 그대로입니다. 모듈은 WebAssembly Core 2.0, JavaScript Interface 2.0, Web API 2.0(2024-12-17 Candidate Recommendation Snapshot)을 따르며 순수 Java 6으로 실행하므로 네이티브 엔진보다 느립니다. 스레드, GC, 예외 처리, memory64, 다중 메모리, Relaxed SIMD는 지원하지 않습니다. 한도는 [API 계약 8.8절](docs/API_CONTRACT.md)에, 모듈 안내와 미확인 환경은 [wasm/README.md](wasm/README.md)에 있습니다. 실행 검증은 JRE 6u45에서만 했습니다.

### Maven Central 배포

저장소 루트에서 다음 명령을 실행하면 `release` 프로필로 소스·Javadoc JAR를 만들고 GPG 서명 후 Central에 게시합니다.

```sh
mvn -Prelease clean deploy
```

업로드 없이 서명된 배포 번들만 만들려면 `mvn -Prelease "-Dcentral.skipUpload=true" clean deploy`를 실행합니다.
Central Portal 토큰과 서명 키 설정은 [배포 상세](docs/progress/maven.md#maven-central-배포)를 확인하세요.

## 사용법

`SwingWebPanel` 은 `JPanel` 이며 `Scrollable` 을 구현합니다. 스크롤은 호출자가 `JScrollPane` 으로 감싸서 얻습니다(내부에 다른 스크롤 창을 만들지 않습니다).
주 패키지는 `org.duckdns.hjow.swingwebpanel` 입니다(이전 이름 `swingwebpanel` 에서 변경되었으므로 기존 코드는 `import` 를 바꿔야 합니다).

```java
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;

SwingWebPanel panel = new SwingWebPanel();
panel.addPropertyChangeListener(new PropertyChangeListener() {
    public void propertyChange(PropertyChangeEvent e) {
        // "page", "statusText", "progress", "title" 속성의 변경이 EDT 에서 통지된다.
        System.out.println(e.getPropertyName() + " = " + e.getNewValue());
    }
});
frame.add(new JScrollPane(panel));
panel.setPage("http://example.com/");     // 비동기: 곧바로 돌아오고 읽기는 백그라운드에서 진행된다.
...
panel.dispose();                          // 창을 닫을 때 반드시 호출한다.
```

모든 공개 메서드는 EDT 와 일반 스레드에서 호출할 수 있습니다. 입력은 호출 시점에 검증하고(잘못된 인수는 `IllegalArgumentException`), 화면 변경은 EDT 에서 일어나며,
네트워크와 긴 파싱/스크립트 실행은 EDT 를 막지 않습니다. 조회 메서드는 마지막으로 확정된 상태의 복사본이나 불변 값을 돌려줍니다.

### 공개 메서드

| 메서드 | 설명 |
| --- | --- |
| `setPage(String url)` / `getPage()` | 주소로 비동기 이동하고 확정된 주소를 조회합니다. HTTP, HTTPS, 익명 FTP, `classpath://`, 로컬 `file:`, 등록된 `blob:` 및 `about:blank`를 지원합니다. `setContent`로 표시한 문서의 주소는 `about:text`입니다. |
| `setContent(String content, String contentType)` / `getContent()` | `text/html`, `text/plain`, `text/markdown`, `application/xhtml+xml` 를 지원한다. `getContent()`는 DOM 변경이나 Markdown 변환과 관계없이 **받은 원문**을 돌려줍니다. |
| `back()`, `back(int n)`, `forward()`, `forward(int n)`, `getHistories()` | 이력 이동(정확히 n 칸 갈 수 없으면 아무 일도 하지 않음)과 이력 URL 의 `Vector<String>` 복사본. |
| `refresh()`, `refresh(boolean force)` | 새로고침. `force` 는 이 컴포넌트가 읽는 주 문서와 하위 리소스의 캐시를 우회한다. |
| `setUserAgent(String)` / `getUserAgent()` | User-Agent의 고정 앞부분 뒤에 붙는 추가값을 지정하거나 읽는다. Windows x64의 예는 `swingwebpanel/0.5 (Windows NT 10.0; Win64; x64)`이다. 빈 문자열을 지정하면 추가값을 지운다. |
| `addHeaders(Map<String,String>)` / `getHeaders()` | 모든 요청에 붙는 추가 헤더(이름은 대소문자 무시, 기존 값을 덮어씀, `User-Agent` 는 받지 않고 조회에서도 제외). |
| `getCookies()` | 이 컴포넌트의 만료되지 않은 쿠키 전부(`name=value; name=value`). 쿠키 저장소는 기본적으로 컴포넌트별이다. |
| `new SwingWebPanel(CookieJar)`, `getCookieJar()`, `clearCookies()` | 여러 컴포넌트가 쿠키를 공유하게 합니다. `CookieJar` 하나를 만들어 각 컴포넌트의 생성자에 넘기면 한 컴포넌트의 로그인이 나머지에서도 유효합니다(브라우저의 탭). 공유 저장소는 컴포넌트를 폐기해도 남습니다. `clearCookies()` 와 `CookieJar.clear()` 는 쿠키를 지웁니다(`clean()` 은 쿠키를 유지합니다). |
| `copy()`, `cut()`, `paste()`, `selectAll()` | 메뉴 항목처럼 호스트가 실행하는 편집 명령입니다. 해당 단축키(Ctrl+C/X/V/A)와 같은 일을 하며 페이지에 클립보드 이벤트는 가고 키 이벤트는 가지 않습니다. 컴포넌트가 스스로 처리하는 이 키들과 확대 키는 소비하므로 호스트의 메뉴 가속 키가 같은 키로 다시 실행되지 않습니다. |
| `find(String, boolean, boolean)`, `clearFind()`, `getFindResult()` | 페이지 안 찾기입니다. 표시되는 글에서 모든 일치를 강조하고 현재 일치로 스크롤하며, 같은 글로 다시 부르면 다음·이전 일치로 갑니다. 결과(`FindResult`: 개수와 현재 번호)는 `findResult` 속성으로 알립니다. |
| `createPrintout(PageFormat, boolean, PrintoutListener)` | 보이는 페이지를 인쇄용으로 배치해 `PagePrintout`(`java.awt.print.Pageable`)을 만들어 줍니다. `@media print`, `@page` 의 크기·여백, 쪽 나눔을 따릅니다. 프린터 선택과 인쇄 작업(`PrinterJob`)은 호스트가 합니다. 페이지의 `window.print()` 는 재정의할 수 있는 `printRequested()` 로 옵니다(기본은 아무것도 하지 않음). |
| `setDefaultFontFamily(String, String)`, `setDefaultFontSize(int)`, `setDefaultMonospaceFontSize(int)` | 페이지가 글꼴을 정하지 않은 글에 쓰는 컴포넌트별 기본 글꼴과 크기입니다. |
| `setPopupBlockingEnabled(boolean)` / `isPopupBlockingEnabled()` | 팝업 차단(기본 켬): 사용자의 조작 없이 부른 `window.open` 을 막습니다. 허용된 창은 기본 팝업 창(`JDialog`)에 열리고, `openPopupWindow`·`openNewWindow`·`popupBlocked` 를 재정의해 탭이나 자기 창에 보일 수 있습니다. 여러 컴포넌트 중 하나만 닫을 때는 `disposeKeepingStorage()` 를 씁니다. |
| `setJavascriptEnabled(boolean)` / `isJavascriptEnabled()` | 기본 켜짐. 끄면 스크립트, 인라인 핸들러, 타이머가 멈추고 HTML/CSS/링크/폼은 계속 동작한다. 다시 켜도 이미 중단한 페이지의 스크립트를 되살리지 않으며 다음 이동부터 실행한다. |
| `getStatusText()`, `getProgress()` | 상태바 메시지와 진행률(아래 표). |
| `addHyperlinkListener`, `removeHyperlinkListener`, `removeHyperlinkEvents()` | `javax.swing.event.HyperlinkListener` 로 링크 진입/이탈/활성화를 받는다. 통지를 모두 제거해도 링크 이동 자체는 계속 동작한다. |
| `addConsoleListener`, `removeConsoleListener`, `getConsoleListeners()` | 페이지 스크립트의 `console.log`/`console.error` 등 콘솔 출력을 `ConsoleListener` 로 받는다(아래 "콘솔 출력 받기"). `clean()` 은 유지하고 `dispose()` 는 제거한다. |
| `postMessage(Object[,String])`, `addWebMessageListener`, `removeWebMessageListener`, `getWebMessageListeners()` | 현재 최상위 문서에 복사한 값을 보내고, 페이지의 호스트 메시지를 EDT에서 받는다. |
| `setRootWindowClosingEnabled(boolean)` / `isRootWindowClosingEnabled()` | 팝업이 아닌 본 창의 페이지가 `window.close()`로 창을 닫는 것을 허용합니다. 기본은 꺼짐(무시)이고, 켜면 기본 동작은 `System.exit(0)`으로 프로그램을 끝내는 것입니다(아래 "페이지가 창을 닫게 하기"). |
| `getLocalStorage()`, `getSessionStorage()` | Web Storage 항목의 읽기 전용 복사본(`StorageEntry`: origin, key, value). |
| `clean()` | 진행 중인 작업을 취소하고 `about:blank` 로 돌아가며 캐시, sessionStorage, **프로세스 공용 localStorage 전체**를 비운다(다른 컴포넌트도 영향을 받는다). User-Agent, 추가 헤더, 쿠키, JavaScript 설정, 사용자 리스너는 유지한다. |
| `dispose()` | `clean()` 후 이 컴포넌트에 등록된 모든 사용자 리스너와 내부 자원(타이머, 하위 작업, 미디어, 다운로드)을 해제한다. 반복 호출은 안전하다. 이후 변경 메서드는 `IllegalStateException`, 조회는 빈 상태를 돌려준다. |
| 그 밖 | `getTitle()`(스크립트가 `document.title` 을 바꾸면 따라 바뀌고 `title` 속성으로 알립니다), `getMimeType()`, `getHistoryIndex()`, `stop()`, `isDisposed()` |

생성 직후 상태: 주소 `about:blank`, 원문 빈 문자열, 이력 `about:blank` 하나, 추가 헤더/쿠키 없음, JavaScript 켜짐, 진행률 100.

### 상태와 진행률

| 상황 | `getStatusText()` | `getProgress()` |
| --- | --- | --- |
| 초기, `clean()` 뒤 | `""` | 100 |
| 이동 시작 | `Loading <URL>` | 0 |
| 본문 수신 중 | `Loading <URL>` | 길이를 알면 1~50, 모르면 **-1**(불확정) |
| 페이지 확정 뒤 리소스/스크립트를 기다리는 동안 | `Loading resources (n/m)` | 50~94 |
| 완료(모든 필수 하위 작업이 성공하거나 실패해 끝남) | `Done` | 100 |
| 오류 페이지(404, 500, 연결 실패 등) | `Error 404` 등 | 100 |

링크 위에 마우스를 올리면 그 주소가 상태 메시지에 보입니다.

### 이동, 이력, 폼

- 이동은 비동기입니다. 로딩 중에는 `getPage()`/`getContent()` 가 이전에 확정된 페이지를 돌려주고, 새 페이지가 확정되면 URL, 원문, 문서, 이력 위치가 한꺼번에 바뀝니다.
  새 이동이 시작되면 이전 요청은 취소되고 늦게 도착한 응답은 무시됩니다. 네트워크 실패는 예외가 아니라 오류 페이지가 됩니다.
- 리디렉션은 최종 주소 한 건만 이력에 남고, 새로고침과 이력 이동은 항목을 추가하지 않습니다. 뒤로 간 뒤 새 이동을 하면 앞쪽 이력이 지워집니다.
- 폼의 `GET` 은 쿼리가 붙은 주소로의 일반 이동입니다. `POST` 에 응답한 페이지는 이력에서 **폼을 다시 보내지 않고 저장한 원문으로** 보여 주며, 새로고침(과 그 응답을 파일로 저장해야 할 때)은
  `protected boolean confirmResubmit(String url)` 로 사용자에게 묻습니다(기본은 확인 대화상자, 헤드리스에서는 아니오). 자세한 정책은 [docs/API_CONTRACT.md](docs/API_CONTRACT.md) 5.8.

- 파일 입력란에 운영체제 파일을 놓아 선택한 뒤 제출할 수 있습니다. `multiple`이 있는 입력란은 여러 파일을 받습니다. 웹페이지의 드롭 영역은 `dragover`를 취소해 파일을 수락하고 `drop` 중 `event.dataTransfer.files`에서 읽습니다. 기본 읽기 한도는 파일당 64 MiB, 드롭 한 번에 합계 64 MiB입니다. `panel.setFileReadLimits(new FileReadLimits(maxFileBytes, maxDropBytes))`로 두 한도를 바이트 단위로 정할 수 있습니다. HTML multipart 폼은 임시 스냅샷에서 파일을 스트리밍합니다. [파일 읽기 한도 계약](docs/API_CONTRACT.md#538-파일-읽기-한도-설정-p38-03)

### 로컬 파일과 객체 URL

Java에서 로컬 파일을 열 때는 `panel.setPage(new File(path).toURI().toASCIIString())`을 사용합니다. 로컬 문서는 상대 경로와 `fetch`/XHR로 다른 로컬 파일을 읽을 수 있습니다. HTTP 리디렉션, 원격 문서와 불투명 오리진의 문서, UNC 주소는 로컬 파일에 접근할 수 없습니다.

페이지와 워커가 `URL.createObjectURL`로 등록한 `blob:` 주소는 같은 컴포넌트에서 열 수 있습니다. 하위 리소스, 프레임, Fetch/XHR 및 링크 다운로드는 생성자의 오리진을 따릅니다. `URL.revokeObjectURL` 호출이나 생성한 문맥의 종료로 등록이 해제됩니다. 이미 시작된 다운로드는 확보한 바이트를 사용합니다. [주소 정책](docs/API_CONTRACT.md#6-허용-스킴-정책-p01-12)

### HTTPS와 SSL 재정의

HTTPS는 기본으로 JRE의 신뢰 저장소와 호스트 이름 검증을 씁니다. `configureSsl`을 재정의하면 해당 연결의 신뢰 저장소나 호스트 이름 검증을 정할 수 있습니다.

```java
SwingWebPanel panel = new SwingWebPanel() {
    protected void configureSsl(HttpsURLConnection connection) throws IOException {
        super.configureSsl(connection);           // 기본: 이 JRE 가 지원하는 프로토콜 선택
        connection.setSSLSocketFactory(myFactory); // 이 컴포넌트의 이 연결에만 적용
    }
};
```

Java 6·7에서 선택 모듈을 쓰려면 클래스패스에 `tls13/target/swingwebpanel-tls13.jar`를 넣고 페이지를 열기 전에 켭니다. 데스크톱 앱은 모듈을 포함하며 Java 6·7에서 자동으로 켭니다.

```java
SwingWebPanel panel = new SwingWebPanel();
if (SwingWebPanel.isTls13ModuleAvailable()) {
    panel.setTls13ModuleEnabled(true);
}
panel.setPage("https://example.com/");
```

모듈이 협상 실패를 보고하면 같은 HTTPS 주소를 JRE JSSE로 한 번 더 시도합니다. 최종 연결/TLS 실패 뒤에는 기존 조건에 따라 HTTP로 한 번 접근합니다. 이때 Secure 쿠키는 보내지 않습니다. HTTP 404/500으로 응답이 끝났으면 TLS 재시도가 없습니다.

선택 TLS 모듈은 외부 보안 감사를 받지 않았습니다. P-256·P-384 키 교환은 연산 시간이 일정하지 않으며 인증서 폐기를 확인하지 않습니다. 내장 Mozilla 루트는 2026-11-28에 고정한 CCADB 자료입니다. 보안이 중요한 환경에서는 유지보수되는 JRE를 사용하세요. [모듈 사용법과 한계](tls13/README.md)

페이지의 `XMLHttpRequest`/`fetch` 는 컴포넌트와 같은 요청 계층(User-Agent, 추가 헤더, 쿠키, SSL 재정의, 스킴 제한)을 지나며 교차 오리진 요청은 CORS 를 따릅니다: 단순하지 않은 요청은 `OPTIONS` 사전 요청으로 서버의 허락을 먼저 받습니다. JRE 의 `HttpURLConnection` 은 `Origin` 같은 제한 헤더를 버리므로 그 헤더를 실어야 하는 요청(교차 오리진 요청, 사전 요청, 오리진이 있는 POST/PUT/PATCH/DELETE)은 소켓 기반 연결로 보내며 위의 `configureSsl` 재정의가 그 연결에도 똑같이 적용됩니다. 단 JVM 프록시(`http.proxyHost` 등)가 적용되는 환경에서는 소켓 연결이 프록시를 쓰지 못하므로 JRE 연결을 쓰고 그 헤더는 사라집니다.

### 웹 API와 스크립트 작업 제한

`AbortSignal`로 이벤트 리스너를 등록해 취소할 수 있습니다. Fetch 응답은 `body.getReader()`와 비동기 반복을 지원합니다. 클래스패스에서 읽는 Fetch 스트림 한 건은 32 MiB까지 제공하고, `arrayBuffer()` 등 일괄 소비에는 기존 16 MiB 한도가 적용됩니다.

`navigator.clipboard.readText()`와 `writeText()`는 HTTPS, 루프백 또는 호스트가 제공한 클래스패스 문서에서 일반 텍스트를 다룹니다. 텍스트를 쓰려면 신뢰 사용자 입력이 필요합니다. 읽기는 Ctrl+V 또는 Shift+Insert에서 허용합니다. [기능 표](docs/FEATURE_MATRIX.md)

스크립트 작업의 기본 실행 시간 한도는 10초입니다. 호스트가 제공하는 특정 앱에 더 긴 초기화 시간이 필요하면 `protected long getScriptTaskTimeLimitMillis(String url)`을 재정의할 수 있습니다. 로더가 최상위 문서의 최종 URL로 한 번 호출하며, 하위 프레임에는 기본값이 적용됩니다. [스크립트 계약](docs/API_CONTRACT.md#54-setjavascriptenabledboolean-c-js--p15-10)

`requestAnimationFrame`은 약 16 ms 간격으로 실행됩니다. 콜백이 더 오래 걸리면 끝난 뒤 바로 다음 프레임을 실행합니다. 2D 캔버스 애니메이션은 불투명한 단색 사각형과 크기를 바꾸지 않는 `drawImage`를 정수 좌표에 그릴 때 가장 빠릅니다. [캔버스 측정 결과](docs/progress/canvas-perf.md)

### CSP와 JavaScript 실행 제어

`setContentSecurityPolicy("script-src 'self'; object-src 'none'")`로 다음 탐색부터 적용할 정책을 추가할 수 있습니다. 서버와 문서가 선언한 CSP도 함께 적용됩니다. 현재 설정은 `getContentSecurityPolicy()`로 조회하고 `resetContentSecurityPolicy()`로 기본값을 복원합니다.

`setScriptExecutionPolicy(new ScriptExecutionPolicy(ScriptExecutionPolicy.Mode.ALLOW_LIST, Arrays.asList("example.org", "192.0.2.10")))`은 목록에 있는 호스트에서만 JavaScript를 허용합니다. `BLOCK_ALL`은 모든 실행을 차단하며 `ScriptExecutionPolicy.DEFAULT`로 기존 동작을 복원합니다. 제한을 추가하면 해당 페이지의 작업과 워커도 중단됩니다.

### 파일 다운로드

링크가 `Content-Disposition: attachment` 응답이나 보여 줄 수 없는 형식(zip 등)을 가리키거나 같은 오리진의 `<a download>` 이면 페이지를 바꾸지 않고 **Swing 다운로드 팝업**(`JDialog` 와 `JFileChooser`)이
열립니다. 파일 이름/출처/저장 위치/진행률(크기를 모르면 불확정)/취소/결과를 보여 주며, 전송은 백그라운드 스레드에서 하고 컴포넌트와 같은 요청 계층(User-Agent, 헤더, 쿠키, SSL 확장 지점)을 씁니다.
같은 오리진의 `blob:` 링크는 DOM에 붙이지 않은 앵커의 `click()`으로도 저장할 수 있습니다. 헤드리스 환경에서는 다운로드를 취소하고 상태 메시지로 알립니다. 호스트가 직접 UI 를 만들려면 `protected DownloadHandle createDownloadPopup(DownloadRequest, DownloadControl)` 을,
저장 위치를 정하려면 `protected File getDownloadDirectory()` 를 재정의합니다(예: [DownloadPopupExample](examples/src/main/java/org/duckdns/hjow/swingwebpanel/examples/DownloadPopupExample.java)).

### 선택형 GPU 가속과 시스템 비디오

루트 Maven 빌드에는 `nativebridge`가 포함되지 않습니다. 루트에서 브라우저와 시험용 JAR를 먼저 설치한 후 모듈을 별도로 빌드합니다.

```sh
mvn -B -pl browser -am -DskipTests install
cd nativebridge
mvn -B clean install
```

`nativebridge/target/swingwebpanel-nativebridge.jar`를 실행 클래스패스에 추가합니다. Windows와 Linux의 x64·ARM64용 JNI 라이브러리 네 개가 들어 있습니다. 패널은 기본적으로 브리지 사용을 허용합니다. 사용하지 않으려면 페이지를 열기 전에 `panel.setNativeBridgeEnabled(false)`를 호출합니다. 새 패널에서 재생 공급자가 있을 때만 비디오를 켜려면 다음과 같이 설정합니다.

```java
if (SwingWebPanel.isVideoModuleAvailable(panel.isNativeBridgeEnabled())) {
    panel.setVideoModuleEnabled(true);
}
```

- **캔버스**에서 `getContext("webgl2")` 또는 `getContext("webgl")`의 반환값을 확인합니다. 두 버전 모두 부분 구현이며 하드웨어 가속이 확인된 GPU가 필요합니다. 사용할 수 없는 모드는 `null`을 반환합니다. 2D 캔버스는 독립적으로 동작합니다.
- **비디오**는 Windows의 Media Foundation, Linux의 GStreamer를 사용합니다. H.264와 HEVC 재생 여부는 설치된 시스템 디코더와 스트림에 따라 달라집니다. JAR에 코덱은 포함하지 않습니다. 두 공급자가 있으면 시스템이 지원하는 영상을 먼저 담당하고, 시스템이 지원하지 않는 WebM은 Java 비디오 모듈로 재생을 시도합니다.
- **데스크톱 배포** 시 브리지 JAR를 별도로 설치한 뒤 `SWP_NATIVEBRIDGE=1`을 설정하고 [배포 스크립트](docs/progress/dist.md)를 실행하면 `lib/`에 포함됩니다. 기본 배포에서는 제외됩니다.
- **실기 검증**은 Windows x64와 WSLg의 Linux x64에서 WebGL 화소 및 VP8·VP9 재생을, Windows x64에서 H.264 무음·AAC 포함 영상과 AV1 재생을 확인했습니다. HEVC 재생, Linux H.264 재생 및 ARM64 실기는 미확인입니다. [모듈 빌드](nativebridge/README.md) · [장치별 결과와 제약](docs/progress/nativebridge.md)

### 오디오와 비디오

오디오나 비디오 주소를 직접 열면 페이지, 프레임 또는 팝업에 표시됩니다. 지원 형식의 조작부에는 재생·일시정지, 탐색 막대와 다운로드 단추가 있습니다. 미지원 비디오 표시를 포함해 미디어 영역의 우클릭 메뉴에서도 내려받을 수 있습니다. 미지원 오디오 형식은 다운로드 대화 상자가 열립니다. 평문·CSV·JSON·XML·로그의 소스 보기에서는 수신한 텍스트를 확인할 수 있습니다.

JPEG XL(`image/jxl`)은 HTML 이미지, CSS 배경, 직접 연 이미지 문서에 표시됩니다. Canvas 2D와 `createImageBitmap`도 같은 Java 디코더를 사용합니다. [이미지 형식별 지원 범위](docs/FEATURE_MATRIX.md#81-이미지)

`<audio>` 는 PCM/WAV/AIFF/AU/MP3/FLAC/Ogg Vorbis/Opus(WebM 안의 Vorbis·Opus 포함)를 순수 Java 디코더로 재생하며 Java Sound 로 출력합니다(`protected AudioOutputFactory createAudioOutputFactory()` 를 재정의해
출력을 바꿀 수 있고, 장치가 없으면 `error` 이벤트가 됩니다).
기본 브라우저는 AAC를 지원하지 않습니다. 기존 AAC-LC 소스는 Maven 빌드와 분리된 [commercialCodecs](commercialCodecs/README.md)에 보관합니다.

CPU로 WebM을 재생하려면 `video/target/swingwebpanel-video.jar`를 브라우저 클래스패스에 추가하고 페이지를 열기 전에 `panel.setVideoModuleEnabled(true)`를 호출합니다. Java 6에서 지원 범위의 VP8, AV1 Main과 VP9 Profile 0·2 SDR을 CPU로 복호하며 인터 프레임 재생과 탐색을 지원합니다. 기능을 끄거나 지원하지 않는 소스이면 영상 자리에 미지원 문구가 나옵니다. [모듈 사용법과 제약](video/README.md)
이미지/오디오 주소에 접근하지 못하면 그 자리에 미지원 URL 과 `alt` 가 표시됩니다.

Tab으로 `<audio controls>`에 포커스를 옮깁니다. Space나 Enter로 재생과 일시정지를 전환하고, 왼쪽과 오른쪽 화살표로 5초씩 탐색합니다. 위와 아래 화살표로 음량을 10%씩 조절하고 M으로 음소거를 전환합니다.

브라우저 문서 없이 재생하려면 Swing 컨테이너에 `org.duckdns.hjow.swingwebpanel.player.AudioPlayer` 또는 `VideoPlayer`를 추가합니다. `setSource(File)` 또는 `setSource(String)`으로 원본을 지정한 뒤 내장 조작부나 재생 메서드를 사용합니다. 소유 창을 닫을 때 `dispose()`를 호출합니다. 비디오 모듈 JAR가 클래스패스에 있으면 영상을 열기 전에 `video.setVideoModuleEnabled(true)`로 사용을 시작합니다. [독립 재생기 예제](examples/src/main/java/org/duckdns/hjow/swingwebpanel/examples/MediaPlayerExample.java)

**Web Audio API(P25, 청취 확인 전)**: `AudioContext`/`OfflineAudioContext` 와 오디오 노드 그래프(원천, 게인, 지연, 필터, 웨이브셰이퍼, 컨볼버, 컴프레서, 애널라이저, 패너와 HRTF, `ScriptProcessorNode`(폐기 예정 API 의 호환 구현, 지연 2 블록)와 `<audio>` 요소의 `createMediaElementSource`(같은 오리진만, 비디오는 지원하지 않음) 등)를 순수 Java 로 구현합니다. `AudioContext` 는 Java Sound 기본 믹서로 소리를 내고 장치가 없으면 소리 없이 시간만 흐릅니다(예외 없음). 호스트는 `protected createWebAudioOutputFactory()` 를 재정의해 소리를 다른 곳으로 보내거나(`<audio>` 요소는 `createAudioOutputFactory()` 가 따로 있습니다) `null` 을 반환해 끌 수 있습니다. **소리가 실제 장치에서 나는지는 자동 시험으로 확인하지 못했습니다**(가짜 장치로 PCM 과 상태를 검증). `decodeAudioData` 는 위 디코더를 재사용하며 컨텍스트의 표본율로 변환합니다. `audioWorklet.addModule()` 로 `AudioWorkletProcessor` 모듈을 불러와 `AudioWorkletNode` 로 쓸 수 있습니다(프로세서는 렌더링 스레드에서 도는 인터프리터 코드라서 단순한 프로세서 일곱 개 안팎이 48 kHz 실시간의 한계이고, 스크립트가 바쁘면 그 구간은 무음이며 콘솔에 경고합니다). 구현 상태는 [docs/FEATURE_MATRIX.md](docs/FEATURE_MATRIX.md) 의 Web Audio 절에 있습니다. `MediaStream` 계열(마이크 등 장치 입력)은 지원하지 않습니다.

### 콘솔 출력 받기

페이지 스크립트가 `console.log`, `console.error` 등으로 쓰는 메시지를 호스트가 받으려면 `ConsoleListener` 를 등록합니다. 리스너는 **이벤트 디스패치 스레드**에서, 메시지가 쓰인 순서대로 호출되므로 Swing 컴포넌트를 바로 갱신해도 됩니다.

`panel.openDevTools()`를 호출하면 별도 Swing 창에서 페이지를 조사할 수 있습니다. `closeDevTools()`로 창을 닫고 `isDevToolsOpen()`으로 상태를 확인합니다. 데스크톱 앱에서는 F12 또는 **보기 → 개발자 도구**를 사용합니다. Console에서 로그를 필터링하고 프레임을 골라 식을 실행할 수 있습니다. Sources는 수신 원문 검색과 줄 이동을 제공하며 Network는 요청·헤더·본문 미리보기·소요 시간을 보여 줍니다. 현재 페이지의 요청과 하위 리소스를 기록하려면 창을 연 뒤 페이지를 새로고침합니다. [개발자 도구 계약](docs/API_CONTRACT.md#542-개발자-도구-p60)

```java
panel.addConsoleListener(new ConsoleListener() {
    public void consoleMessage(ConsoleEvent e) {
        // 수준(LOG/INFO/WARN/ERROR/DEBUG), 서식을 적용한 메시지, 쓴 주체(문서/프레임/Worker), 위치
        System.out.println("[" + e.getLevel() + "] " + e.getMessage()
                + " (" + e.getScriptUrl() + ":" + e.getLineNumber() + ")");
    }
});
```

- `ConsoleEvent` 는 수준, 메시지(`%s %d %o` 같은 서식 문자열을 적용한 것), 서식 적용 전 인수 문자열, 메서드 이름, 종류(`CONSOLE_CALL`, `DIALOG`, `UNCAUGHT_EXCEPTION`, `UNHANDLED_REJECTION`, `SCRIPT_ABORTED`, `HOST_ERROR`, `MESSAGES_DROPPED`), 쓴 주체, 메시지를 쓴 문서 URL, 스크립트 URL과 줄/열을 가집니다. 문서 URL 은 쓴 시점에 고정되므로 이동 뒤에 도착한 메시지도 어느 페이지의 것인지 알 수 있고, 떠난 페이지의 늦은 메시지는 전달되지 않습니다.
- 잡히지 않은 예외와 처리되지 않은 promise 거부도 `ERROR` 수준으로 알립니다(`console.error` 호출과는 `getKind()` 로 구분). `alert/confirm/prompt` 는 대화 상자를 띄우지 않고 `DIALOG` 종류로 알립니다.
- 리스너가 느려 1000개 넘게 쌓이면 그 뒤 메시지는 버리고, 큐가 비면 `MESSAGES_DROPPED` 이벤트 하나가 버린 개수를 알립니다. 스크립트 실행은 리스너를 기다리지 않습니다.
- **리스너가 하나도 없으면 콘솔 출력은 버려집니다**(표준 출력에 쓰지 않습니다). 예제: `examples/run.sh ConsoleExample`. 자세한 규칙은 `docs/API_CONTRACT.md` 5.20 절.

### Java와 페이지 사이에 메시지 보내기

Java의 `postMessage(message, targetOrigin)`는 대상 오리진과 일치하는 최상위 문서에 `MessageEvent`를 보냅니다. 문서가 리스너를 등록한 뒤 먼저 준비 메시지를 보내면 Java에서 응답을 시작할 수 있습니다. 페이지는 `window.opener.postMessage(data, "swingwebpanel://host")`로 전송하고, 받은 메시지는 `event.source.postMessage(reply, event.origin)`로 답할 수 있습니다.

```java
panel.addWebMessageListener(new WebMessageListener() {
    public void messageReceived(WebMessageEvent event) {
        if (!"https://app.example".equals(event.getOrigin())
                || event.getSourceKind() != WebMessageEvent.SourceKind.DOCUMENT) {
            return;
        }
        if ("ready".equals(event.getData())) {
            event.reply("hello");
        }
    }
});
```

네트워크 페이지나 그 하위 프레임에서 메시지가 올 수 있으므로 오리진과 데이터 형식을 먼저 확인하세요. Java가 특정 사이트에 값을 보낼 때는 해당 절대 오리진을 지정합니다. `reply`는 이벤트가 기록한 원래 문서에만 응답합니다. [값 변환과 수명 계약](docs/API_CONTRACT.md#522-java-호스트와-페이지-스크립트-간-메시지-p27)

Windows에서는 `examples\run.bat MessageExample`로 클래스패스 왕복 예제를 열 수 있습니다. `--smoke`를 붙이면 화면 없이 메시지를 주고받습니다. [예제 목록](examples/README.md)

### 페이지가 창을 닫게 하기

기본적으로 본 창의 페이지가 부른 `window.close()`는 무시되고 페이지의 콘솔에 경고만 남습니다. `setRootWindowClosingEnabled(true)`로 허용하면, 최상위 문서가 `window.close()`를 부를 때 호출한 스크립트 작업이 끝난 직후 EDT에서 `closeRootWindow()`가 한 번 호출됩니다. 기본 구현은 `System.exit(0)`으로 프로그램을 끝냅니다.

```java
SwingWebPanel panel = new SwingWebPanel() {
    protected void closeRootWindow() {
        frame.dispose();   // 프로그램을 끝내지 않고 이 창만 닫는다
        dispose();
    }
};
panel.setRootWindowClosingEnabled(true);
```

**주의:** 이 설정을 켜면 보여 주는 페이지가 프로그램을 종료할 수 있습니다. 내용을 직접 통제하는 페이지에서만 켜세요. 다른 오리진의 프레임과 `allow-top-navigation` 없는 샌드박스 프레임이 부른 `top.close()`는 설정을 켜도 무시됩니다. 닫기가 수행되기 전에 Java에서 `setPage`, `clean()` 등으로 컴포넌트를 조작하면 닫기가 취소됩니다. [닫기 조건과 취소 계약](docs/API_CONTRACT.md#523-확장-메서드-본-창-닫기-허용-p30-확장이며-agentsmd-의-공개-메서드-목록에는-없다)

### Swing 없이 HTTPS 요청하기

선택 TLS 모듈은 Swing이나 브라우저 없이도 사용할 수 있습니다. `tls13/target/swingwebpanel-tls13.jar`를 클래스패스에 넣고 JRE의 `HttpsURLConnection`에 모듈의 소켓 팩터리를 지정합니다. Java 6과 7에서 사용할 수 있습니다.

```java
import java.io.InputStream;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13SocketFactory;

HttpsURLConnection connection = (HttpsURLConnection)
        new URL("https://example.com/").openConnection();
connection.setSSLSocketFactory(Tls13SocketFactory.getInstance());
connection.setConnectTimeout(15000);
connection.setReadTimeout(15000);
try {
    int status = connection.getResponseCode();
    System.out.println("HTTP status: " + status);
    InputStream input = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
    if (input != null) {
        try {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                System.out.write(buffer, 0, count);
            }
        } finally {
            input.close();
        }
    }
} finally {
    connection.disconnect();
}
```

기본 팩터리는 TLS 1.3과 1.2를 제안하며 인증서 체인과 호스트 이름을 검증합니다. 하이브리드 그룹 `X25519MLKEM768`을 우선 제안하며, 호환을 위해 고전 그룹도 유지합니다. TLS 1.3과 하이브리드 키 교환을 모두 필수로 하려면 `Tls13Config`를 가져오고 다음 팩터리를 사용합니다.

```java
connection.setSSLSocketFactory(new Tls13SocketFactory(Tls13Config.defaults()
        .withProtocols("TLSv1.3").withGroups("X25519MLKEM768")));
```

이 직접 연결에서는 컴포넌트의 HTTP 재시도가 적용되지 않습니다. TLS 1.3에서는 기존 RSA·ECDSA와 함께 순수 ML-DSA-44·65·87 서버 인증도 지원합니다. 위 설정은 키 교환 방식을 제한하며, 서버 인증 방식은 인증서와 핸드셰이크 서명으로 정해집니다. 적용한 규격과 신뢰 저장소 설정은 [모듈 README](tls13/README.md)에서 확인할 수 있습니다.

### 독립 JavaScript 엔진과 `javax.script`

`swingwebpanel-js.jar` 하나를 클래스패스에 두고 Java 6 이상에서 실행할 수 있습니다. 지원 기능에는 JSON 모듈과 import attributes, 가변·공유 버퍼, `Atomics.waitAsync`, `Float16Array`와 `Uint8Array`의 Base64·16진 변환, 이터레이터 헬퍼, 정규식 `/v`, Unicode 18 정규화가 포함됩니다. `Intl`은 로케일 조회, 숫자·날짜·기간·목록·상대 시간 서식, 표시 이름·복수형·정렬·문자 분할을 제공합니다. 날짜 서식에 CLDR 48 패턴과 IANA 2026c 시간대 규칙을 사용합니다. 정규식 이모지 전용 속성의 제한과 국제화 검증 범위는 기능 표에 있습니다. [기능 표 7절](docs/FEATURE_MATRIX.md#7-ecmascript-es2026-목표-및-이전-버전-호환-p00-04-p28-p29)

```java
import org.duckdns.hjow.swingwebpanel.js.embed.*;

JsEngine engine = new JsEngine();
engine.getLimits().setMaxTimeMillis(2000);           // 믿을 수 없는 코드는 시간 제한을 둔다
engine.put("name", "world");
Object r = engine.eval("`hello ${name}`.toUpperCase()");    // "HELLO WORLD"
engine.eval("function twice(x) { return x * 2; }");
Object d = engine.call("twice", Integer.valueOf(21));       // Double 42.0
engine.putFunction("add", new JsHostFunction() {            // 스크립트가 Java 코드에 닿는 유일한 길
    public Object call(Object thisValue, Object[] args) {
        return Double.valueOf(((Number) args[0]).doubleValue() + ((Number) args[1]).doubleValue());
    }
});
```

- **값 변환**: Java→스크립트는 `null`, `JsEngine.UNDEFINED`, `Boolean`, 모든 `Number`(기본적으로 Number, `BigInteger`는 정밀도를 유지하는 BigInt), 문자열류/`Character`/`Enum`, `Map`(복사), `Collection`/배열(복사), `JsHostFunction`, 핸들만 받고 **그 밖의 Java 객체는 `IllegalArgumentException`** 으로 거부합니다(스크립트에 Java 객체, 클래스, 메서드가 노출되지 않습니다). 스크립트→Java 는 Number가 **항상 `Double`**, BigInt가 `java.math.BigInteger`, undefined 는 `JsEngine.UNDEFINED`, 배열은 살아 있는 `List`, 객체는 살아 있는 `Map`, 함수는 `JsCallable` 입니다. 복사본은 `toPlain` 으로 얻습니다.
- 형식화 배열과 버퍼는 `JsObjectHandle`로 반환됩니다. 현재 바이트의 독립 복사본을 얻으려면 `TypedArrays.copyBytes(handle.getJsObject())`를 호출합니다. 분리된 버퍼나 범위를 벗어난 뷰의 복사 결과는 빈 배열입니다.
- 독립 모드에는 기능 표에 있는 ECMAScript 내장 객체와 `console`, `print`가 있습니다. 브라우저 객체와 타이머는 제공하지 않습니다. Promise 작업은 최상위 호출 끝에서 실행되며, 다른 스레드에서 들어온 작업은 `runJobs()`로 처리할 수 있습니다.
- **오류**: 구문/런타임 오류와 `throw` 는 이름, 메시지, 스크립트 이름, 줄, 열을 가진 `JsScriptError` 로 던져지고, 제한/취소로 멈춘 스크립트는 `ScriptAbortedException` 입니다.
- **스레드**: 엔진과 핸들은 어느 스레드에서나 쓸 수 있고 연산은 한 번에 하나씩 실행되며, `cancel()` 만 잠금 없이 아무 스레드에서나 호출할 수 있습니다.
- 예제는 `examples/run.sh EngineExample`로 실행합니다. 실행 클래스패스에는 예제 클래스와 엔진 JAR를 둡니다.

엔진 JAR는 Java Scripting API(JSR 223)의 `META-INF/services/javax.script.ScriptEngineFactory`에 등록됩니다. `getLanguageVersion()` 및 `ScriptEngine.LANGUAGE_VERSION`은 대상 ECMA-262 판본인 `"17"`을 반환합니다.

```java
ScriptEngine engine = new ScriptEngineManager().getEngineByName("swingwebpanel-js");   // 고유한 이름
engine.put("x", 20);
Object r = engine.eval("x + 22");                    // Double 42.0
Invocable inv = (Invocable) engine;                  // Compilable 도 구현
```

- **이름 충돌에 주의하세요.** JRE 6~7 은 Rhino, JRE 8~14 는 Nashorn 을 `javascript`/`js`/`ECMAScript` 이름과 확장자 `js`, MIME `application/javascript` 로 이미 등록하고 있습니다. 이 엔진이 그 이름을 가로채면 기존 프로그램이 조용히 다른 엔진을 받게 되므로 **고유한 식별자만 등록합니다**: 이름 `swingwebpanel-js`(와 `swingwebpanel-javascript`), 확장자 `swjs`, MIME `application/x-swingwebpanel-javascript`. 일반 이름이 꼭 필요하면(예: 자체 엔진이 없는 Java 15 이상) JVM 옵션 `-Dswingwebpanel.js.genericNames=true` 로 일반 이름도 등록할 수 있습니다(`ScriptEngineManager` 를 만들기 전에 지정. 그때 `getEngineByName("javascript")` 가 어느 엔진을 돌려주는지는 JRE 의 검색 순서에 따릅니다).
- `ENGINE_SCOPE` 바인딩은 전역 객체의 살아 있는 보기입니다(`put`/`get`/`var`). `eval(script, bindings)` 로 다른 바인딩을 주면 그 바인딩마다 독립된 전역 스코프를 가집니다. `GLOBAL_SCOPE` 는 읽기 전용 대체 조회입니다. `print` 와 `console` 은 컨텍스트의 `getWriter()`/`getErrorWriter()` 로 갑니다. `ScriptException` 에는 파일 이름(`ScriptEngine.FILENAME`), 줄, 열이 있습니다. `THREADING` 은 `MULTITHREADED` 입니다.
- 스크립트가 Java 코드를 부르게 하려면 바인딩에 `JsHostFunction` 을 넣습니다(다른 Java 객체는 거부됩니다). 실행 제한과 취소는 `((JsScriptEngine) engine).getJsEngine()` 으로 얻은 `JsEngine` 에서 지정합니다.
- JSON 모듈을 쓰려면 `JsEngine.setModuleLoader`에 `ModuleLoader.WithAttributes` 구현을 등록합니다. `import('./data.json', { with: { type: 'json' } })`의 경로와 타입은 이 로더로 전달됩니다.
- 예제는 `examples/run.sh script.ScriptEngineExample`로 실행합니다.

### 저장소, 쿠키, 수명

- `sessionStorage` 는 컴포넌트 하나마다 메모리에 있고(오리진별), 컴포넌트가 수거되면 함께 사라집니다.
- `localStorage` 는 같은 JVM 프로세스의 컴포넌트가 공유하되 오리진별로 분리하며 임시 폴더의 프로세스별 파일에 저장합니다(자동 삭제는 OS 의 임시 파일 정리에 맡김). 파일이 사라지면 그냥 비어 있는 것으로 보고,
  파싱에 실패하면 초기화한 뒤 씁니다. `clean()` 은 이 공용 `localStorage` 를 비웁니다.

### 지원하지 않는 것(명시적 예외)

- **WebGPU**는 지원하지 않습니다. WebGL은 [선택형 GPU 가속](#선택형-gpu-가속과-시스템-비디오)에서 일부 지원합니다.
- `mailto:`, `javascript:`, `data:`, `jar:` 등 허용 목록에 없는 스킴, 외부 플러그인이 필요한 Flash·Java 애플릿 등의 기능, CSS 3D 변환, 이모지 렌더링 및 이모지 전용 정규식 속성은 지원하지 않습니다.

## 문서

| 문서 | 내용 |
| --- | --- |
| [AGENTS.md](AGENTS.md) | 요구사항, 주의사항, 단계별 개발 계획과 완료 체크 |
| [docs/API_CONTRACT.md](docs/API_CONTRACT.md) | 공개 메서드별 입력/반환/예외/상태 변화와 정책 |
| [버전 변경 절차](docs/VERSIONING.md) | 버전과 함께 갱신할 파일 및 배포 전 검증 |
| [docs/FEATURE_MATRIX.md](docs/FEATURE_MATRIX.md) | 기능별 규격 판본, 구현 클래스, 검증 사례, 지원 상태와 제약 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 패키지 구성, 데이터 흐름, 캐시/수명/진행률 구조 |
| [docs/PROGRESS.md](docs/PROGRESS.md) | 진행 기록, 검증 결과, 미해결 사항, 다음 작업 |
| [docs/progress/netstorm.md](docs/progress/netstorm.md) | NetStorm 샘플 구동과 JDK별 계측 결과 |

## 제3자 자료와 고지

- **HRTF 자료(Web Audio `PannerNode` 의 HRTF 모드)**: MIT KEMAR 더미 헤드 측정 자료(compact 세트), Bill Gardner 와 Keith Martin, MIT Media Lab Machine Listening Group, 1994, <https://sound.media.mit.edu/resources/KEMAR.html>. Copyright 1994 by the MIT Media Laboratory. 자료를 쓸 때 저자를 표기하면 사용 제한 없이 무료로 쓸 수 있다는 조건으로 제공된 자료이며, 이 프로젝트는 그것을 `tools/hrtfgen` 으로 변환한 자원 `media/webaudio/dsp/kemar-compact.hrtf` 를 제품 JAR 에 넣습니다(원본 compact.zip 은 시험의 독립 기준으로 `browser/src/test/resources/kemar/` 에만 있습니다).
- **DynamicsCompressorNode**: Chromium(Blink)의 압축기 설계를 Java 로 옮겼으므로 해당 클래스(`DynamicsCompressorKernel.java`)에 Chromium 의 BSD 3-clause 고지를 그대로 유지합니다.

- **Public Suffix List**와 **Unicode 데이터**의 라이선스는 각 자료와 함께 배포합니다. [Public Suffix List 고지](browser/src/main/resources/org/duckdns/hjow/swingwebpanel/net/public_suffix_list.dat), [Unicode 라이선스](engine/src/main/resources/META-INF/LICENSE-unicode.txt)

## License

TLS 모듈과 데스크톱 앱은 CCADB에서 받은 Mozilla 루트 인증서 자료를 CDLA-Permissive-2.0으로 함께 배포합니다. [CCADB 출처 고지와 라이선스](tls13/src/main/resources/META-INF/LICENSE-ccadb.txt)

The bundled Public Suffix List is distributed under the Mozilla Public License 2.0. Its original notice and revision are preserved in the data file. [Public Suffix List](https://publicsuffix.org/list/)

Copyright 2026 HJOW

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
