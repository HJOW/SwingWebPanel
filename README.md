# SwingWebPanel

English · [한국어](README.ko.md)

## Introduction

SwingWebPanel embeds a web browser component in Java Swing. The browser and JavaScript engine are implemented in Java and run on Java 6 or later.

```java
import java.awt.BorderLayout;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;

public class JavaBrowser extends JFrame {
    private final SwingWebPanel web;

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

For the Swing component, add the Maven dependency below. For a local build of this checkout, use the version declared in `pom.xml`.

```xml
<dependency>
    <groupId>org.duckdns.hjow</groupId>
    <artifactId>swingwebpanel</artifactId>
    <version>0.5.0</version>
</dependency>
```

For the standalone JavaScript engine, use the following dependency.

```xml
<dependency>
    <groupId>org.duckdns.hjow</groupId>
    <artifactId>swingwebpanel-js</artifactId>
    <version>0.5.0</version>
</dependency>
```

Use of the component is subject to its open-source license. The project recommends using it with pages you develop yourself or bundle with an application. The project uses AI extensively in development.

## Implementation and compatibility

The project implements HTML parsing, CSS, layout and rendering, the DOM, the JavaScript engine, media decoding and network requests. The default build needs only Java at runtime. The optional `nativebridge` module uses JNI for GPU rendering and system video.

The JavaScript target is ECMA-262, 17th edition (ECMAScript 2026), with earlier editions covered by compatibility tests. The feature matrix lists tested behavior and remaining differences in HTML, CSS, JavaScript and browser APIs. [Feature matrix](docs/FEATURE_MATRIX.md) · [Development plan](AGENTS.md)

## Requirements

- Run applications on Java 6 or later. The library uses Java 6 language features and APIs and is tested on JRE 6u45.
- JRE 6u45 JSSE supports TLS 1.0 and lacks client SNI. An optional module adds TLS 1.3 and 1.2 to Java 6 and 7.

## Build and test

Run Maven 3.8.8 or later from the repository root with JDK 8 or later in `JAVA_HOME`. The build invokes a separate JDK 6 for compilation and regression tests. The default JDK 6 paths are `C:\Program Files\Java\jdk1.6.0_45` on Windows and `/usr/lib/jvm/java-6-openjdk` on Linux. Set `JAVA6_HOME` if your installation is elsewhere.

| Task | Command |
| --- | --- |
| Run the regression suite and package the project | `mvn verify` |
| Build the JARs | `mvn -Dmaven.test.skip=true package` |
| Run engine tests | `mvn -pl engine test` |
| Run matching test suites | `mvn "-Dtest.filter=BrowserJarsTest" test` |
| Verify offline after caching the plugins | `mvn -o verify` |
| Install the checkout in the local Maven repository | `mvn install` |

If `run-regression` fails, check the module's `target/regression.log` for `FAIL` or `TIMEOUT` lines and their stack traces. The browser module writes to `browser/target/regression.log`.

The root and engine `build` and `test` scripts invoke Maven. The test scripts also accept `--filter TEXT`. Run `examples/run.sh BlankPageExample` or `examples\run.bat BlankPageExample` for a minimal example. In Eclipse, import the repository root as **Existing Maven Projects**. [Example list](examples/README.md)

### Generate Javadoc

Run `javadoc.bat` in Windows Command Prompt or `sh javadoc.sh` in a POSIX shell. Use `JAVA6_HOME` if JDK 6 is installed outside the default locations. Maven does not need to run first.

Open `index.html` in `docs/javadoc/engine/`, `docs/javadoc/tls13/`, `docs/javadoc/browser/`, `docs/javadoc/examples/`, or `docs/javadoc/desktopapp/`.

### JARs

| File | Contents |
| --- | --- |
| `browser/target/swingwebpanel.jar` | Browser and engine in one standalone JAR |
| `browser/target/swingwebpanel-browser.jar` | Browser module. Add the engine JAR to the runtime classpath |
| `engine/target/swingwebpanel-js.jar` | Standalone JavaScript engine and JSR 223 provider |
| `image/target/swingwebpanel-image.jar` | Optional APNG animation, external SVG, ICO/CUR, WebP, AVIF, JPEG XL and JPEG XR |
| `audio/target/swingwebpanel-audio.jar` | Optional MP3, FLAC, Vorbis, Opus, and extended WAV, AIFF-C and AU formats |
| `video/target/swingwebpanel-video.jar` | Optional WebM VP8, VP9 and AV1 playback |
| `nativebridge/target/swingwebpanel-nativebridge.jar` | [Separately built GPU and system video support](#optional-gpu-and-system-video-support) |
| `pdf/target/swingwebpanel-pdf.jar` | Optional PDF viewer and browser provider. [PDF status and design](docs/progress/pdf.md) |
| `wasm/target/swingwebpanel-wasm.jar` | Optional WebAssembly Core 2.0, JavaScript Interface 2.0 and Web API 2.0 in pure Java. [WebAssembly status](docs/progress/webassembly.md) |

When you use Maven, the browser artifact brings in the engine. For manual setup, `browser/target/swingwebpanel.jar` contains both. Examples are built separately under `examples/target/`. A web browser application built on SwingWebPanel (tabs, bookmarks, settings, find, printing and more) is built as `desktopapp/target/swingwebpanel-desktopapp.jar` and started with `java -jar`; see [desktopapp/README.md](desktopapp/README.md).

Run `desktopapp/dist.sh` or `desktopapp\dist.bat` to build the Windows ZIP and Linux tar.gz in `desktopapp/target/dist/`. Extract the archive and start it with the included launcher. The launcher searches PATH first and then `JAVA_HOME`. [Desktop app distribution](desktopapp/README.md#zip-및-targz-배포판)

Add `org.duckdns.hjow:swingwebpanel-image` and `org.duckdns.hjow:swingwebpanel-audio` as needed in Maven, or add the matching JARs to the browser runtime classpath. The browser supplies PNG, GIF, JPEG, BMP, WBMP, inline SVG and basic WAV, AIFF and AU on its own. The desktop archives keep optional media JARs in `lib/`. [Media formats and module coverage](docs/FEATURE_MATRIX.md#85-선택형-미디어-소유권과-대표-입력-p64)

`SwingWebPanel.showSource()` opens a read-only snapshot of the active page with search and UTF-8 export. For HTML, XHTML and text documents, the default context menu opens the source of the document under the pointer or keyboard focus, including frames. [Source view contract](docs/API_CONTRACT.md#539-기본-컨텍스트-메뉴와-소스-보기-p57)

### PDF viewing

Add the optional PDF JAR and its browser and engine dependencies to the runtime classpath. A standalone `SwingWebPanel` starts with PDF viewing disabled; call `setPdfModuleEnabled(true)` before navigating after `isPdfModuleAvailable()` confirms the provider is present. With it enabled, PDF navigation displays a toolbar in the main document, frames and popups. Attachments still download. The optional module also provides `org.duckdns.hjow.swingwebpanel.pdf.PdfViewer` for use as a separate Swing component; call `setSource(File)`, `setSource(URL)` or `setSource(byte[])` and dispose it when finished. The desktop distribution includes the module and enables PDF viewing by default.

When a PDF lacks an embedded font and the system cannot display a character, supply single-face TrueType outline files in fallback order. Call `viewer.setFallbackFontFiles(new File("first.ttf"), new File("second.ttf"))` before opening a document. For browser PDF viewing, enable the module and call `panel.setPdfFallbackFontFiles(...)` before navigating. Reopen or refresh an existing document to apply the new list. Call the same method with no arguments to clear the registration for future documents.

PDF printing requests each page's original paper size. The tested JRE 6 Microsoft Print to PDF driver used A4 for custom sizes. For custom page sizes, the browser and standalone viewer accept a caller-configured `PrinterJob`. The JRE 6 PostScript stream service and Ghostscript's PDF writer preserved both custom sizes in the test document. Ghostscript is an external verification and conversion tool. [PDF API and limitations](docs/API_CONTRACT.md#543-독립-pdf-뷰어-및-브라우저-표시-p62)

### WebAssembly

Add `wasm/target/swingwebpanel-wasm.jar` to the runtime classpath together with the engine classes, or add the Maven dependency `org.duckdns.hjow:swingwebpanel-wasm`. Documents, workers and standalone engine realms then get the `WebAssembly` global. Without the JAR, `typeof WebAssembly` is `undefined` and the rest of the page works as before. The module follows WebAssembly Core 2.0, JavaScript Interface 2.0 and Web API 2.0 (2024-12-17 Candidate Recommendation Snapshots). It runs in pure Java 6, so it is slower than native engines. Threads, GC, exception handling, memory64, multiple memories and Relaxed SIMD are not supported. The limits are in [API contract section 8.8](docs/API_CONTRACT.md), and the module notes are in [wasm/README.md](wasm/README.md). Execution was verified on JRE 6u45 only.

### Publishing to Maven Central

The `release` profile builds source and Javadoc JARs, signs the artifacts with GPG and deploys them to Central.

```sh
mvn -Prelease clean deploy
```

Use `mvn -Prelease "-Dcentral.skipUpload=true" clean deploy` to create a signed bundle locally. [Release configuration](docs/progress/maven.md)

## Using the Swing component

`SwingWebPanel` extends `JPanel` and implements `Scrollable`. Wrap it in a `JScrollPane` to add scrollbars. The package name is `org.duckdns.hjow.swingwebpanel`.

```java
SwingWebPanel panel = new SwingWebPanel();
panel.addPropertyChangeListener(new PropertyChangeListener() {
    public void propertyChange(PropertyChangeEvent event) {
        System.out.println(event.getPropertyName() + " = " + event.getNewValue());
    }
});
frame.add(new JScrollPane(panel));
panel.setPage("http://example.com/");
```

Call `panel.dispose()` when closing the window. Property notifications, including `page`, `statusText`, `progress` and `title`, run on the event dispatch thread (EDT). You can call public methods from the EDT or application threads. Reads return immutable values or copies of the last committed state.

### Public methods

| Method | Behavior |
| --- | --- |
| `setPage(String)`, `getPage()` | Navigate asynchronously and read the committed URL. Supported addresses include HTTP, HTTPS, anonymous FTP, `classpath://`, local `file:`, registered `blob:` and `about:blank`. |
| `setContent(String, String)`, `getContent()` | Display HTML, plain text, Markdown or XHTML. `getContent()` returns the source after DOM edits or Markdown conversion. The URL for supplied content is `about:text`. |
| `back()`, `back(int)`, `forward()`, `forward(int)`, `getHistories()` | Move by the exact number of history entries when possible. The history getter returns a `Vector<String>` copy of the URLs. |
| `refresh()`, `refresh(boolean)` | Reload the page. Pass `true` to bypass the main document and subresource caches for that load. |
| `setUserAgent(String)`, `getUserAgent()` | Set or read the optional text appended to the fixed User-Agent prefix, for example `swingwebpanel/0.5 (Windows NT 10.0; Win64; x64)`. An empty string clears the appended text. |
| `addHeaders(Map<String,String>)`, `getHeaders()` | Merge headers by case-insensitive name. Set User-Agent through its own method. |
| `getCookies()` | Return unexpired cookies from the component's cookie jar as one string of name-value pairs. |
| `new SwingWebPanel(CookieJar)`, `getCookieJar()`, `clearCookies()` | Let several components share cookies: create one `CookieJar` and pass it to each constructor, so that a login in one component holds in the others (the tabs of a browser). A shared jar survives the disposal of a component. `clearCookies()` and `CookieJar.clear()` remove the cookies (`clean()` keeps them). |
| `copy()`, `cut()`, `paste()`, `selectAll()` | Edit commands that the host runs, for example from a menu item. They do what the matching keys (Ctrl+C/X/V/A) do; the page gets the clipboard events but no key events. The component consumes these keys and the zoom keys when it handles them itself, so a menu accelerator of the host does not run a second time for the same key. |
| `find(String, boolean, boolean)`, `clearFind()`, `getFindResult()` | Search the displayed text of the page: every match is highlighted, the view scrolls to the current one, and a call with the same text goes to the next or previous match. The result (`FindResult`: count and current number) is announced as the `findResult` property. |
| `createPrintout(PageFormat, boolean, PrintoutListener)` | Lay the shown page out for printing and receive a `PagePrintout` (`java.awt.print.Pageable`). `@media print`, the size and margins of `@page` and page breaks are honored. Choosing the printer and running the `PrinterJob` is up to the host. `window.print()` of a page arrives at the overridable `printRequested()`, which does nothing by default. |
| `setDefaultFontFamily(String, String)`, `setDefaultFontSize(int)`, `setDefaultMonospaceFontSize(int)` | Default fonts and sizes of this component for text whose page names no font. |
| `setPopupBlockingEnabled(boolean)` / `isPopupBlockingEnabled()` | Popup blocker (on by default): `window.open` without an action of the user is blocked. An allowed window opens in a default popup window (`JDialog`); override `openPopupWindow`, `openNewWindow` and `popupBlocked` to show it in a tab or a window of your own. Close one of several components with `disposeKeepingStorage()`. |
| `setJavascriptEnabled(boolean)`, `isJavascriptEnabled()` | JavaScript starts enabled. Disabling it stops scripts, inline handlers and timers. HTML, CSS, links and forms keep working. Re-enabling takes effect on the next load. |
| `getStatusText()`, `getProgress()` | Read status text and navigation progress. |
| `addHyperlinkListener`, `removeHyperlinkListener`, `removeHyperlinkEvents()` | Manage Swing listeners for link enter, exit and activation. Link navigation works without listeners. |
| `addConsoleListener`, `removeConsoleListener`, `getConsoleListeners()` | Manage listeners for page console output and script errors. |
| `postMessage(Object[, String])`, `addWebMessageListener`, `removeWebMessageListener`, `getWebMessageListeners()` | Send cloned data to the top-level document and receive messages on the EDT. |
| `setRootWindowClosingEnabled(boolean)` / `isRootWindowClosingEnabled()` | Allow the page of the main window (not a popup) to close it with `window.close()`. Off by default (the call is ignored); when on, the default action ends the program with `System.exit(0)`. See "Letting the page close the window". |
| `getLocalStorage()`, `getSessionStorage()` | Return read-only copies of the origin, key and value of each storage entry. |
| `clean()` | Cancel current work, return to `about:blank` and clear cache, session storage and all process-wide local storage. Preserve cookies, headers, User-Agent, scripting settings and listeners. |
| `dispose()` | Clean up the component and release user listeners, timers, media, downloads and other resources. Repeated calls are safe. |
| Additional methods | `getTitle()` (follows `document.title` when a script changes it and is announced as the `title` property), `getMimeType()`, `getHistoryIndex()`, `stop()`, `isDisposed()` |

A new panel starts at `about:blank` with an empty source, one history entry, empty cookies and headers, JavaScript enabled and progress `100`. [Method arguments, return values and lifecycle](docs/API_CONTRACT.md)

### Status and progress

| State | Status | Progress |
| --- | --- | --- |
| Initial state or after `clean()` | Empty string | 100 |
| Navigation begins | `Loading <URL>` | 0 |
| Receiving the main response | `Loading <URL>` | 1–50 with a known length, −1 if indeterminate |
| Waiting for document resources or scripts | `Loading resources (n/m)` | 50–94 |
| Required tasks have settled | `Done` | 100 |
| Error page | For example, `Error 404` | 100 |

Hovering over a link shows its address. During navigation, callers see the last committed URL and source. A commit updates the URL, source, document and history index together. A later navigation cancels pending work from the earlier one. A failed request displays an error page.

### Navigation, forms and URL schemes

Redirects produce one history entry for the final address. Refresh and history traversal reuse existing entries. Navigating to a new page after going back clears the forward history. A form `GET` uses the query string. History restores a `POST` response from its stored source. Refreshing or downloading that response may require submitting the form again. Override `protected boolean confirmResubmit(String url)` to replace the default confirmation dialog. [Navigation contract](docs/API_CONTRACT.md)

Drop operating-system files onto a file input to select them for submission. Inputs with `multiple` accept several files. Page-defined drop zones can accept files in `dragover` and read them from `event.dataTransfer.files` during `drop`. Native file selections and drops default to 64 MiB per file and 64 MiB total per drop. Set byte limits with `panel.setFileReadLimits(new FileReadLimits(maxFileBytes, maxDropBytes))`. HTML multipart forms stream the selected files from temporary snapshots. [File limits contract](docs/API_CONTRACT.md#538-파일-읽기-한도-설정-p38-03)

An input with a `datalist` offers its suggestions through the arrow in the field. Use Down in a text field or Alt+Down in any supported field. Enter or a click accepts a suggestion, and Esc dismisses the list.

Use the arrows in a number field or the Up and Down keys to adjust its value. Date, time, month, week, and local date-time fields have a chooser button and can also be opened with F4.

To open a local file from Java, use `panel.setPage(new File(path).toURI().toASCIIString())`. Local documents can use relative links and read files through Fetch and XHR. Network documents, opaque origins, HTTP redirects and UNC addresses cannot access local files.

Pages and workers register objects with `URL.createObjectURL`. Their `blob:` URLs work within the component. Frames, resources, Fetch/XHR and explicit download links follow the creator's origin. Calling `URL.revokeObjectURL` or closing the creator's context removes the registration. Downloads that already captured the bytes can finish.

`data:` URLs support host navigation, iframes, subresources, Fetch/XHR, dedicated workers and explicit download links. Data documents have opaque origins. The component blocks page-initiated top-level data navigation. `javascript:` URLs run through same-origin page navigation under the active script and content security policies. Unsupported schemes include `mailto:` and `jar:`. [Scheme policy](docs/API_CONTRACT.md)

### HTTPS and SSL

By default HTTPS uses the JRE trust store and hostname verification. Override `configureSsl` to customize the individual connection.

```java
SwingWebPanel panel = new SwingWebPanel() {
    protected void configureSsl(HttpsURLConnection connection) throws IOException {
        super.configureSsl(connection);
        connection.setSSLSocketFactory(myFactory);
    }
};
```

For Java 6 or 7, add `tls13/target/swingwebpanel-tls13.jar` to the class path and opt in before opening the page. The desktop app bundles this module and enables it automatically on Java 6 and 7.

```java
SwingWebPanel panel = new SwingWebPanel();
if (SwingWebPanel.isTls13ModuleAvailable()) {
    panel.setTls13ModuleEnabled(true);
}
panel.setPage("https://example.com/");
```

The component retries the same HTTPS address with the JRE JSSE only if the module reports a negotiation failure. The existing HTTP fallback applies to the final connection or TLS failure. Secure cookies are withheld during HTTP fallback. An HTTP response such as 404 or 500 ends the request without a TLS retry.

The optional TLS implementation has no external security audit. P-256 and P-384 key exchange uses variable-time arithmetic, and the module performs no revocation checks. The built-in Mozilla roots are a static CCADB snapshot from 2026-11-28. Use a maintained JRE for security-sensitive deployments. [Module limits and usage](tls13/README.md)

Fetch and XHR share the component's request layer and honor CORS and preflight. The component uses its socket client for requests that must send restricted headers such as `Origin`. If the JVM proxy applies, the JRE connection handles the request and may omit those headers. [Network and CORS coverage](docs/FEATURE_MATRIX.md)

### Web APIs and script time limits

An `AbortSignal` can remove registered DOM event listeners. Fetch responses expose a readable body with `getReader()` and async iteration. A classpath Fetch stream can carry up to 32 MiB. Whole-body methods such as `arrayBuffer()` have a 16 MiB limit.

`navigator.clipboard.readText()` and `writeText()` handle plain text in HTTPS, loopback and host-provided classpath documents. Writing requires a trusted user input action. Reading is allowed from Ctrl+V or Shift+Insert. [Web API coverage](docs/FEATURE_MATRIX.md)

The default browser script task time limit is 10 seconds. A host can override `protected long getScriptTaskTimeLimitMillis(String url)` for an app it supplies. The loader calls it with the top-level document's final URL before scripts run. An override returning zero or a negative number uses the default. Frames use the default. The step limit and cancellation still apply. [Script contract](docs/API_CONTRACT.md)

### CSP and script execution

Use `setContentSecurityPolicy("script-src 'self'; object-src 'none'")` to add a policy from the next navigation onward. The browser also applies policies supplied by the server and document. Read the setting with `getContentSecurityPolicy()` and restore the default with `resetContentSecurityPolicy()`.

Use `setScriptExecutionPolicy(new ScriptExecutionPolicy(ScriptExecutionPolicy.Mode.ALLOW_LIST, Arrays.asList("example.org", "192.0.2.10")))` to allow JavaScript only on the listed hosts. `BLOCK_ALL` disables all script execution. `ScriptExecutionPolicy.DEFAULT` restores the normal behavior. A restriction also stops ongoing scripts and workers in newly blocked documents.

### Downloads

An attachment, an undisplayable MIME type or a same-origin `<a download>` opens a Swing download dialog and leaves the page and history in place. A same-origin object URL can also be saved from a detached anchor's `click()`. The dialog shows the filename, source, destination, progress and result, and allows cancellation. Headless mode cancels the download and reports it in the status text.

Override `protected DownloadHandle createDownloadPopup(DownloadRequest, DownloadControl)` to supply a UI, or `protected File getDownloadDirectory()` to choose the default destination. [Download popup example](examples/src/main/java/org/duckdns/hjow/swingwebpanel/examples/DownloadPopupExample.java)

### Optional GPU and system video support

The root Maven build excludes `nativebridge`. From the repository root, install the browser and its test dependencies, then build the bridge separately.

```sh
mvn -B -pl browser -am -DskipTests install
cd nativebridge
mvn -B clean install
```

Add `nativebridge/target/swingwebpanel-nativebridge.jar` to the runtime classpath. It contains JNI libraries for Windows and Linux, each targeting x64 and ARM64. The panel allows the bridge by default. To disable it, call `panel.setNativeBridgeEnabled(false)` before opening a page. To enable video on a new panel when a provider is available, use the following code.

```java
if (SwingWebPanel.isVideoModuleAvailable(panel.isNativeBridgeEnabled())) {
    panel.setVideoModuleEnabled(true);
}
```

- **Canvas.** Check the result of `getContext("webgl2")` or `getContext("webgl")`. Both are partial implementations and require a verified hardware GPU. Unsupported requests return `null`. The 2D canvas works independently.
- **Video.** Windows uses Media Foundation and Linux uses GStreamer. H.264 and HEVC availability depends on the installed system decoders and the stream. The JAR includes no codecs. When both providers are available, the system handles supported video first. The Java video module can handle unsupported WebM streams.
- **Desktop distribution.** After installing the bridge JAR separately, set `SWP_NATIVEBRIDGE=1` before running a [distribution script](docs/progress/dist.md) to include the JAR in `lib/`. The default distribution omits it.
- **Test coverage.** WebGL rendering and VP8 and VP9 playback were verified on Windows x64 and Linux x64 under WSLg. Windows x64 also played H.264 with and without AAC audio and AV1 video. HEVC playback, H.264 on Linux and ARM64 hardware remain unverified. [Native build instructions](nativebridge/README.md) · [Device results and limitations](docs/progress/nativebridge.md)

### Audio, video and Canvas

Direct audio and video addresses display in the page, frame or popup. For supported media, the controls offer play, pause, seeking and download. The right-click menu also offers Download, including for the unsupported-video display. An unsupported audio format opens the download dialog. For plain text, CSV, JSON, XML and log files, View Source shows the received text.

JPEG XL (`image/jxl`) images display in HTML, CSS backgrounds, and image documents. Canvas 2D and `createImageBitmap` use the same Java decoder. [Image coverage](docs/FEATURE_MATRIX.md#81-이미지)

The `<audio>` element decodes PCM/WAV, AIFF, AU, MP3, FLAC and Ogg Vorbis/Opus, including Vorbis or Opus in WebM. It outputs through Java Sound and reports an error if no usable device is available. An inaccessible image or audio address is shown in its place with alternative text when available. AAC is unsupported in the distributed browser. The separate [commercialCodecs](commercialCodecs/README.md) source project sits outside the Maven build.

For CPU-based WebM playback, add `video/target/swingwebpanel-video.jar` to the browser classpath and call `panel.setVideoModuleEnabled(true)` before loading the page. The Java 6 module decodes supported VP8, AV1 Main and VP9 Profile 0/2 SDR streams on the CPU, including inter frames and seeking. Disabled or unsupported video displays a placeholder. [Module setup and limits](video/README.md)

Tab to focus `<audio controls>`. Use Space or Enter to play or pause, Left and Right to seek by five seconds, Up and Down to adjust volume in 10% steps, and M to mute or unmute.

To embed a player without a browser document, add an `org.duckdns.hjow.swingwebpanel.player.AudioPlayer` or `VideoPlayer` to a Swing container. Call `setSource(File)` or `setSource(String)`, use the built-in controls or the playback methods, and call `dispose()` when the owner window closes. With the optional video JAR on the classpath, call `video.setVideoModuleEnabled(true)` before selecting a video. [Independent player example](examples/src/main/java/org/duckdns/hjow/swingwebpanel/examples/MediaPlayerExample.java)

Web Audio includes `AudioContext`, `OfflineAudioContext`, media element sources for same-origin audio, node graphs, decoding and `AudioWorkletNode`. A real-time context advances silently if Java Sound cannot open an output. Override `createAudioOutputFactory()` for media elements or `createWebAudioOutputFactory()` for Web Audio. Automated tests verify PCM and playback state with a test output. Physical-device playback depends on the environment. [Media and Web Audio coverage](docs/FEATURE_MATRIX.md)

2D Canvas includes drawing, image data and exports through `toDataURL()` and `toBlob()`. Animation frames run about 16 ms apart. Drawing is fastest for opaque solid rectangles and unscaled `drawImage` calls at whole-pixel positions. CSS 3D transforms, WebGPU, emoji rendering and emoji-specific regular expression properties are unsupported. `getContext()` returns `null` for unsupported graphics contexts. External plugins such as Flash and Java applets display fallback content. [Feature coverage and exceptions](docs/FEATURE_MATRIX.md)

### Receiving console output

Listeners run on the EDT in message order. `ConsoleEvent` includes the level, kind, formatted message, source document, script location and original arguments.

Call `panel.openDevTools()` to inspect the page in a separate Swing window. Use `closeDevTools()` to close it and `isDevToolsOpen()` to check its visibility. The desktop app toggles the active tab’s tools with F12 or **View → Developer Tools**. Console filters messages and evaluates expressions in a selected frame. Sources searches received text and jumps to a line. Network shows requests, headers, text previews and timing. Open the tools before reloading a page to record its requests and related resources. [Developer tools contract](docs/API_CONTRACT.md#542-개발자-도구-p60)

```java
panel.addConsoleListener(new ConsoleListener() {
    public void consoleMessage(ConsoleEvent event) {
        System.out.println("[" + event.getLevel() + "] " + event.getMessage()
                + " (" + event.getScriptUrl() + ":" + event.getLineNumber() + ")");
    }
});
```

Uncaught exceptions and unhandled promise rejections have `ERROR` level and can be distinguished using `getKind()`. Calls to `alert`, `confirm` and `prompt` produce `DIALOG` records. If the listener queue overflows, `MESSAGES_DROPPED` reports the number of discarded records. The component discards console messages when it has no listeners. `clean()` retains listeners and `dispose()` removes them. [Console example](examples/README.md)

### Messaging between Java and the page

Java `postMessage(message, targetOrigin)` dispatches a `MessageEvent` to the current top-level document when the origin matches. The page sends data with `window.opener.postMessage(data, "swingwebpanel://host")` and can reply to Java using `event.source.postMessage(reply, event.origin)`.

```java
panel.addWebMessageListener(new WebMessageListener() {
    public void messageReceived(WebMessageEvent event) {
        if ("https://app.example".equals(event.getOrigin())
                && event.getSourceKind() == WebMessageEvent.SourceKind.DOCUMENT
                && "ready".equals(event.getData())) {
            event.reply("hello");
        }
    }
});
```

Check the origin and data shape when a document or frame sends a message. `reply()` is associated with the original document. Use `examples\run.bat MessageExample` or `examples/run.sh MessageExample` and append `--smoke` for a headless round trip. [Messaging contract](docs/API_CONTRACT.md)

### Letting the page close the window

By default `window.close()` from the page of the main window is ignored and only leaves a warning in the console of the page. After `setRootWindowClosingEnabled(true)`, a call from the top-level document makes the component call `closeRootWindow()` once on the EDT, right after the calling script task has ended. The default implementation ends the program with `System.exit(0)`.

```java
SwingWebPanel panel = new SwingWebPanel() {
    protected void closeRootWindow() {
        frame.dispose();   // close only this window instead of ending the program
        dispose();
    }
};
panel.setRootWindowClosingEnabled(true);
```

**Warning:** with this setting on, the page that is shown can end the program. Turn it on only for pages whose content you control. `top.close()` from a frame of another origin, or from a sandboxed frame without `allow-top-navigation`, is ignored even when the setting is on. A host action before the closing is performed (`setPage`, `clean()` and so on) cancels it. [Closing contract](docs/API_CONTRACT.md)

### Standalone HTTPS requests

The optional TLS module can also be used without Swing or the browser. Put `tls13/target/swingwebpanel-tls13.jar` on the classpath and use its socket factory with the JRE's `HttpsURLConnection`. This works on Java 6 and 7:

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

The default factory offers TLS 1.3 and 1.2 and validates the certificate chain and host name. It offers the hybrid `X25519MLKEM768` group first, with classical groups available for compatibility. To require both TLS 1.3 and hybrid key exchange, import `Tls13Config` and use this factory:

```java
connection.setSSLSocketFactory(new Tls13SocketFactory(Tls13Config.defaults()
        .withProtocols("TLSv1.3").withGroups("X25519MLKEM768")));
```

This direct connection has no component HTTP fallback. With TLS 1.3, the module can authenticate servers that use pure ML-DSA-44, ML-DSA-65 or ML-DSA-87, alongside RSA and ECDSA. The factory above restricts key exchange. The server's certificate and handshake signature determine the authentication algorithm. See the [module README](tls13/README.md) for the protocol revision and trust-store configuration.

### Standalone JavaScript and JSR 223

Put `swingwebpanel-js.jar` on the classpath to embed the engine without Swing. Tested features include JSON modules and import attributes, resizable and shared buffers, `Atomics.waitAsync`, `Float16Array`, `Uint8Array` Base64 and hex methods, iterator helpers, regex `/v` and Unicode 18 normalization. Intl offers locale lookup, number, date, duration, list and relative time formatting, display names, plural rules, collation and segmentation. Date formatting uses CLDR 48 patterns and IANA 2026c time zone rules. [ECMAScript feature coverage](docs/FEATURE_MATRIX.md)

```java
import org.duckdns.hjow.swingwebpanel.js.embed.*;

JsEngine engine = new JsEngine();
engine.getLimits().setMaxTimeMillis(2000);
engine.put("name", "world");
Object text = engine.eval("('hello ' + name).toUpperCase()");
engine.eval("function twice(x) { return x * 2; }");
Object answer = engine.call("twice", Integer.valueOf(21)); // Double 42.0
```

Java can supply scalar values, `BigInteger`, maps, collections, arrays, engine handles or `JsHostFunction`. Unrecognized Java objects raise `IllegalArgumentException`. JS Number and BigInt values return as `Double` and `BigInteger`. Arrays and ordinary objects have live `List` and `Map` views, and functions implement `JsCallable`. Use `toPlain` for copies and `TypedArrays.copyBytes(handle.getJsObject())` to copy bytes from a typed array or buffer handle.

`JsScriptError` carries the script name, line and column for syntax and runtime errors. `ScriptAbortedException` reports execution limits and cancellation. The engine serializes operations and permits `cancel()` from another thread. Promise jobs run at the end of a top-level call and can also be processed by `runJobs()`. The standalone engine provides `console` and `print`. Browser objects and timers are available in the Swing component.

The JSR 223 provider registers the name `swingwebpanel-js` and reports language version `17`.

```java
ScriptEngine engine = new ScriptEngineManager().getEngineByName("swingwebpanel-js");
engine.put("x", 20);
Object result = engine.eval("x + 22"); // Double 42.0
Invocable invocable = (Invocable) engine;
```

The provider also registers `swingwebpanel-javascript`, the `swjs` extension and the `application/x-swingwebpanel-javascript` MIME type. Start the JVM with `-Dswingwebpanel.js.genericNames=true` to register generic names. Resolution then depends on the order of installed engines.

`ENGINE_SCOPE` bindings provide a live view of the global object. Other bindings give the evaluation a separate global scope. `print` and console messages use the context writers. The provider implements `Invocable` and `Compilable` and reports `MULTITHREADED`. `JsScriptEngine.getJsEngine()` exposes engine limits and cancellation. Register a `ModuleLoader.WithAttributes` using `JsEngine.setModuleLoader` to load JSON modules. [Standalone engine examples](examples/README.md)

The engine uses internal optimizations (fast paths, variable slots, shared object shapes and deferred parsing of functions without inner functions) that do not change script behavior. For diagnosis, turn groups off for new realms with the system property `swingwebpanel.js.optimizations` (`all`, `none`, or a list of `fast-paths,slots,shapes,lazy-functions`) or for one realm with `JsRealm.getOptimizations()`. [Performance notes](docs/progress/js-perf.md)

### Storage and lifetime

`sessionStorage` is in memory per component and origin. `localStorage` is shared within the JVM, separated by origin and stored in a process-specific temporary file. A missing storage file starts empty and an invalid file is reset. `clean()` clears shared local storage across components in that process.

Call `setFileSystemApiEnabled(true)` before loading a page to enable the legacy FileSystem API. It is disabled by default. A component keeps its origin-private virtual files in memory until `clean()` or `dispose()`. [FileSystem API contract](docs/API_CONTRACT.md)

The December 16, 2026 HTML5test runs confirmed that the FileSystem entries appear with the host option enabled and that the same page can write, read and remove a file. Web SQL is disabled by project policy. [HTML5test results by configuration](docs/progress/html5test.md#p63-14-네-구성의-html5test-2026-12-16)

## Documentation

| Document | Contents |
| --- | --- |
| [AGENTS.md](AGENTS.md) | Requirements, development rules and checklist |
| [API contract](docs/API_CONTRACT.md) | Public API, status changes, errors and policies |
| [Versioning](docs/VERSIONING.md) | Files to update and checks to run for a version change |
| [Feature matrix](docs/FEATURE_MATRIX.md) | Standards, implementation, tests and compatibility limits |
| [Architecture](docs/ARCHITECTURE.md) | Packages, data flow, caching, lifetime and progress |
| [Progress](docs/PROGRESS.md) | Verification results and remaining work |
| [NetStorm](docs/progress/netstorm.md) | Sample compatibility and JDK measurements |

## Third-party notices

- The `PannerNode` HRTF resource uses the MIT KEMAR compact measurements by Bill Gardner and Keith Martin, MIT Media Lab Machine Listening Group, 1994. Copyright 1994 MIT Media Laboratory. The project converts the data with `tools/hrtfgen` and packages the converted HRTF resource. [MIT KEMAR measurements](https://sound.media.mit.edu/resources/KEMAR.html)
- `DynamicsCompressorKernel.java` retains Chromium's 3-clause BSD notice for the compressor design.
- The packaged Public Suffix List and Unicode data ship with their respective licenses. [Public Suffix List notice](browser/src/main/resources/org/duckdns/hjow/swingwebpanel/net/public_suffix_list.dat) · [Unicode license](engine/src/main/resources/META-INF/LICENSE-unicode.txt)

## License

The TLS module and desktop app include Mozilla root certificate data obtained from CCADB under CDLA-Permissive-2.0. [CCADB notice and license](tls13/src/main/resources/META-INF/LICENSE-ccadb.txt)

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
