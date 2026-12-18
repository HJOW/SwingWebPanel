package org.duckdns.hjow.swingwebpanel.wasm.wpt;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Small loopback HTTP server that serves a WPT checkout the way {@code wptserve}
 * does for the WebAssembly tests: {@code .any.js}/{@code .window.js} wrapper
 * pages, {@code .headers} files, {@code .sub.} substitutions, the webapi
 * {@code status.py} handler, the testharness resources and a result collector.
 * <p>
 * WebAssembly 시험에 필요한 만큼 {@code wptserve} 처럼 WPT 체크아웃을 제공하는 작은
 * 루프백 HTTP 서버다. {@code .any.js}/{@code .window.js} 래퍼 페이지, {@code .headers}
 * 파일, {@code .sub.} 치환, webapi 의 {@code status.py}, testharness 자원과 결과 수집을
 * 지원한다.
 */
final class WptServer {
    /** Root of the WPT checkout. / WPT 체크아웃 루트. */
    private final File root;
    /** Listening socket. / 수신 소켓. */
    private final ServerSocket server;
    /** Second port, a different origin of the same site. / 같은 사이트의 다른 오리진인 두 번째 포트. */
    private final ServerSocket second;
    /** Reports by test key. / 시험 키별 보고. */
    private final Map<String, String> reports = new HashMap<String, String>();

    /**
     * Starts serving a checkout on an ephemeral loopback port.
     * 임의의 루프백 포트에서 체크아웃 제공을 시작한다.
     *
     * @param root checkout root / 체크아웃 루트
     * @throws IOException when the port cannot be opened / 포트를 열 수 없으면
     */
    WptServer(File root) throws IOException {
        this.root = root;
        this.server = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
        this.second = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
        listen(server);
        listen(second);
    }

    /** Starts accepting on one socket. / 소켓 하나에서 연결 받기를 시작한다.
     * @param socket listening socket / 수신 소켓 */
    private void listen(final ServerSocket socket) {
        Thread acceptor = new Thread("wpt-server") {
            /** Accepts connections until closed. / 닫힐 때까지 연결을 받는다. */
            @Override
            public void run() {
                accept(socket);
            }
        };
        acceptor.setDaemon(true);
        acceptor.start();
    }

    /** Returns the origin of the server. / 서버의 오리진을 반환한다.
     * @return origin URL without a trailing slash / 끝 슬래시 없는 오리진 URL */
    String origin() {
        return "http://127.0.0.1:" + server.getLocalPort();
    }

    /** Stops the server. / 서버를 멈춘다.
     * @throws IOException when closing fails / 닫기에 실패하면 */
    void close() throws IOException {
        server.close();
        second.close();
    }

    /**
     * Waits for the report of one test page.
     * 시험 페이지 하나의 보고를 기다린다.
     *
     * @param key path and query of the page / 페이지의 경로와 질의
     * @param millis longest wait / 최대 대기 시간
     * @return report body, or null on timeout / 보고 본문. 시간 초과면 null
     * @throws InterruptedException when interrupted / 인터럽트되면
     */
    String awaitReport(String key, long millis) throws InterruptedException {
        long end = System.currentTimeMillis() + millis;
        synchronized (reports) {
            // 보고가 도착하거나 제한 시간이 지날 때까지 기다린다.
            while (!reports.containsKey(key)) {
                long left = end - System.currentTimeMillis();
                if (left <= 0) {
                    return null;
                }
                reports.wait(left);
            }
            return reports.remove(key);
        }
    }

    /** Accepts and handles connections. / 연결을 받아 처리한다.
     * @param listener listening socket / 수신 소켓 */
    private void accept(ServerSocket listener) {
        // 서버가 닫힐 때까지 요청마다 스레드를 만든다.
        while (!listener.isClosed()) {
            try {
                final Socket socket = listener.accept();
                Thread worker = new Thread("wpt-request") {
                    /** Serves one connection. / 연결 하나를 처리한다. */
                    @Override
                    public void run() {
                        serve(socket);
                    }
                };
                worker.setDaemon(true);
                worker.start();
            } catch (IOException closed) {
                return;
            }
        }
    }

    /** Serves one request and closes the connection. / 요청 하나를 처리하고 연결을 닫는다.
     * @param socket accepted connection / 받은 연결 */
    private void serve(Socket socket) {
        try {
            try {
                socket.setSoTimeout(30000);
                InputStream input = new BufferedInputStream(socket.getInputStream());
                String requestLine = readLine(input);
                if (requestLine == null) {
                    return;
                }
                int length = 0;
                // 헤더를 읽어 본문 길이를 찾는다.
                for (String header = readLine(input); header != null && header.length() > 0; header = readLine(input)) {
                    int colon = header.indexOf(':');
                    if (colon > 0 && header.substring(0, colon).equalsIgnoreCase("Content-Length")) {
                        length = Integer.parseInt(header.substring(colon + 1).trim());
                    }
                }
                byte[] body = new byte[length];
                // 본문을 끝까지 읽는다.
                for (int read = 0; read < length;) {
                    int count = input.read(body, read, length - read);
                    if (count < 0) {
                        break;
                    }
                    read += count;
                }
                String[] parts = requestLine.split(" ");
                if (parts.length < 2) {
                    return;
                }
                respond(socket.getOutputStream(), parts[0], parts[1], body);
            } finally {
                socket.close();
            }
        } catch (IOException ignored) {
            // 브라우저가 요청을 중단하면 연결이 먼저 닫힐 수 있다.
        }
    }

    /**
     * Routes one request.
     * 요청 하나를 경로에 따라 처리한다.
     *
     * @param output response stream / 응답 스트림
     * @param method request method / 요청 메서드
     * @param target path and query / 경로와 질의
     * @param body request body / 요청 본문
     * @throws IOException when writing fails / 쓰기에 실패하면
     */
    private void respond(OutputStream output, String method, String target, byte[] body) throws IOException {
        int question = target.indexOf('?');
        String path = question < 0 ? target : target.substring(0, question);
        String query = question < 0 ? "" : target.substring(question + 1);
        String decoded = URLDecoder.decode(path, "UTF-8");
        if (decoded.equals("/__report")) {
            String key = URLDecoder.decode(query.substring("key=".length()), "UTF-8");
            synchronized (reports) {
                reports.put(key, new String(body, "UTF-8"));
                reports.notifyAll();
            }
            send(output, 200, "text/plain", new ArrayList<String>(), "ok".getBytes("UTF-8"));
            return;
        }
        if (decoded.equals("/resources/testharnessreport.js")) {
            send(output, 200, "text/javascript; charset=utf-8", new ArrayList<String>(), reporter());
            return;
        }
        if (decoded.endsWith("/status.py")) {
            int status = Integer.parseInt(query.substring("status=".length()));
            send(output, status, "application/wasm", new ArrayList<String>(), new byte[] { 0, 'a', 's', 'm', 1, 0, 0, 0 });
            return;
        }
        if (decoded.endsWith(".any.html") || decoded.endsWith(".window.html")) {
            String source = decoded.substring(0, decoded.length() - ".html".length()) + ".js";
            send(output, 200, "text/html; charset=utf-8", new ArrayList<String>(), windowPage(source).getBytes("UTF-8"));
            return;
        }
        if (decoded.endsWith(".any.worker.html")) {
            String script = decoded.substring(0, decoded.length() - ".html".length()) + ".js";
            send(output, 200, "text/html; charset=utf-8", new ArrayList<String>(), workerPage(script).getBytes("UTF-8"));
            return;
        }
        if (decoded.endsWith(".any.worker.js")) {
            String source = decoded.substring(0, decoded.length() - ".worker.js".length()) + ".js";
            send(output, 200, "text/javascript; charset=utf-8", new ArrayList<String>(),
                    workerScript(source).getBytes("UTF-8"));
            return;
        }
        File file = resolve(decoded);
        if (file == null || !file.isFile()) {
            send(output, 404, "text/plain", new ArrayList<String>(), "not found".getBytes("UTF-8"));
            return;
        }
        byte[] content = read(file);
        if (file.getName().indexOf(".sub.") >= 0) {
            content = substitute(new String(content, "UTF-8")).getBytes("UTF-8");
        }
        List<String> headers = new ArrayList<String>();
        String type = contentType(file.getName());
        String pipe = parameter(query, "pipe");
        File extra = new File(file.getPath() + ".headers");
        if (extra.isFile()) {
            String[] lines = substitute(new String(read(extra), "UTF-8")).split("\n");
            // .headers 파일의 각 줄을 응답 헤더로 넣고 Content-Type 은 대체한다.
            for (int index = 0; index < lines.length; index++) {
                String line = lines[index].trim();
                int colon = line.indexOf(':');
                if (colon <= 0) {
                    continue;
                }
                if (line.substring(0, colon).equalsIgnoreCase("Content-Type")) {
                    type = line.substring(colon + 1).trim();
                } else {
                    headers.add(line);
                }
            }
        }
        // wptserve 의 pipe=header(이름,값) 만 지원한다.
        if (pipe != null && pipe.startsWith("header(") && pipe.endsWith(")")) {
            String argument = pipe.substring("header(".length(), pipe.length() - 1);
            int comma = argument.indexOf(',');
            String name = argument.substring(0, comma);
            String value = argument.substring(comma + 1);
            if (name.equalsIgnoreCase("Content-Type")) {
                type = value;
            } else {
                headers.add(name + ": " + value);
            }
        }
        send(output, 200, type, headers, content);
    }

    /** Returns a decoded query parameter. / 해석한 질의 매개변수를 반환한다.
     * @param query query string / 질의 문자열
     * @param name parameter name / 매개변수 이름
     * @return value or null / 값 또는 null
     * @throws IOException never for UTF-8 / UTF-8 에서는 발생하지 않는다 */
    private static String parameter(String query, String name) throws IOException {
        String[] parts = query.split("&");
        // 이름이 같은 첫 항목을 쓴다.
        for (int index = 0; index < parts.length; index++) {
            if (parts[index].startsWith(name + "=")) {
                return URLDecoder.decode(parts[index].substring(name.length() + 1), "UTF-8");
            }
        }
        return null;
    }

    /** Maps a URL path to a checkout file. / URL 경로를 체크아웃 파일로 바꾼다.
     * @param path URL path / URL 경로
     * @return file, or null when the path leaves the root / 파일. 루트를 벗어나면 null
     * @throws IOException when resolving fails / 경로 해석에 실패하면 */
    private File resolve(String path) throws IOException {
        if (path.equals("/resources/testharness.js")) {
            return new File(root, "wasm/core/js/harness/testharness.js");
        }
        File file = new File(root, path.substring(1));
        String base = root.getCanonicalPath() + File.separator;
        return file.getCanonicalPath().startsWith(base) ? file : null;
    }

    /** Lists the META script directives of a test source. / 시험 원본의 META script 지시자를 나열한다.
     * @param source test source path / 시험 원본 경로
     * @return script URLs / 스크립트 URL
     * @throws IOException when reading fails / 읽기에 실패하면 */
    private List<String> metaScripts(String source) throws IOException {
        List<String> scripts = new ArrayList<String>();
        File file = resolve(source);
        if (file == null || !file.isFile()) {
            return scripts;
        }
        String[] lines = new String(read(file), "UTF-8").split("\n");
        // 지시자는 파일 앞부분에 있다.
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index].trim();
            if (line.startsWith("// META: script=")) {
                scripts.add(line.substring("// META: script=".length()).trim());
            }
        }
        return scripts;
    }

    /** Builds the window wrapper of a script test. / 스크립트 시험의 창 래퍼를 만든다.
     * @param source test source path / 시험 원본 경로
     * @return HTML
     * @throws IOException when reading fails / 읽기에 실패하면 */
    private String windowPage(String source) throws IOException {
        StringBuilder page = new StringBuilder("<!doctype html><meta charset=utf-8>\n"
                + "<script src=\"/resources/testharness.js\"></script>\n"
                + "<script src=\"/resources/testharnessreport.js\"></script>\n<div id=log></div>\n");
        List<String> scripts = metaScripts(source);
        // META 지시자의 순서대로 보조 스크립트를 넣는다.
        for (int index = 0; index < scripts.size(); index++) {
            page.append("<script src=\"").append(scripts.get(index)).append("\"></script>\n");
        }
        page.append("<script src=\"").append(source).append("\"></script>\n");
        return page.toString();
    }

    /** Builds the page that runs a worker variant. / 작업자 변형을 실행하는 페이지를 만든다.
     * @param script worker wrapper path / 작업자 래퍼 경로
     * @return HTML */
    private String workerPage(String script) {
        return "<!doctype html><meta charset=utf-8>\n"
                + "<script src=\"/resources/testharness.js\"></script>\n"
                + "<script src=\"/resources/testharnessreport.js\"></script>\n<div id=log></div>\n"
                + "<script>fetch_tests_from_worker(new Worker('" + script + "'));</script>\n";
    }

    /** Builds the worker wrapper of a script test. / 스크립트 시험의 작업자 래퍼를 만든다.
     * @param source test source path / 시험 원본 경로
     * @return JavaScript
     * @throws IOException when reading fails / 읽기에 실패하면 */
    private String workerScript(String source) throws IOException {
        StringBuilder script = new StringBuilder("importScripts('/resources/testharness.js');\n");
        List<String> scripts = metaScripts(source);
        // META 지시자의 순서대로 보조 스크립트를 가져온다.
        for (int index = 0; index < scripts.size(); index++) {
            String path = scripts.get(index);
            if (!path.startsWith("/")) {
                path = source.substring(0, source.lastIndexOf('/') + 1) + path;
            }
            script.append("importScripts('").append(path).append("');\n");
        }
        script.append("importScripts('").append(source).append("');\ndone();\n");
        return script.toString();
    }

    /** Applies the wptserve substitutions used by these tests. / 이 시험들이 쓰는 wptserve 치환을 적용한다.
     * @param text template / 틀
     * @return substituted text / 치환한 글 */
    private String substitute(String text) {
        String port = Integer.toString(server.getLocalPort());
        return text.replace("{{host}}", "127.0.0.1").replace("{{hosts[][]}}", "127.0.0.1")
                .replace("{{hosts[][www]}}", "localhost").replace("{{hosts[alt][]}}", "localhost")
                .replace("{{domains[]}}", "127.0.0.1").replace("{{domains[www]}}", "localhost").replace("{{domains[www1]}}", "localhost")
                .replace("{{ports[http][0]}}", port)
                .replace("{{ports[http][1]}}", Integer.toString(second.getLocalPort()))
                .replace("{{location[port]}}", port).replace("{{location[host]}}", "127.0.0.1:" + port);
    }

    /** Chooses the MIME type from the file name. / 파일 이름으로 MIME 형식을 고른다.
     * @param name file name / 파일 이름
     * @return MIME type / MIME 형식 */
    private static String contentType(String name) {
        if (name.endsWith(".js")) {
            return "text/javascript; charset=utf-8";
        }
        if (name.endsWith(".html") || name.endsWith(".htm")) {
            return "text/html; charset=utf-8";
        }
        if (name.endsWith(".wasm")) {
            return "application/wasm";
        }
        if (name.endsWith(".json")) {
            return "application/json";
        }
        return "text/plain; charset=utf-8";
    }

    /** Writes one response. / 응답 하나를 쓴다.
     * @param output stream / 스트림
     * @param status status code / 상태 코드
     * @param type content type / 콘텐츠 형식
     * @param headers extra header lines / 추가 헤더 줄
     * @param body body bytes / 본문
     * @throws IOException when writing fails / 쓰기에 실패하면 */
    private static void send(OutputStream output, int status, String type, List<String> headers, byte[] body)
            throws IOException {
        StringBuilder head = new StringBuilder("HTTP/1.1 ").append(status).append(" Status\r\n");
        head.append("Content-Type: ").append(type).append("\r\n");
        head.append("Content-Length: ").append(body.length).append("\r\n");
        head.append("Connection: close\r\n");
        boolean cacheControl = false;
        // 추가 헤더를 붙인다.
        for (int index = 0; index < headers.size(); index++) {
            head.append(headers.get(index)).append("\r\n");
            cacheControl = cacheControl || headers.get(index).toLowerCase(java.util.Locale.ROOT).startsWith("cache-control");
        }
        if (!cacheControl) {
            head.append("Cache-Control: no-store\r\n");
        }
        head.append("\r\n");
        output.write(head.toString().getBytes("ISO-8859-1"));
        output.write(body);
        output.flush();
    }

    /** Reads one CRLF-terminated header line. / CRLF 로 끝나는 헤더 한 줄을 읽는다.
     * @param input request stream / 요청 스트림
     * @return line, or null at end of stream / 줄. 스트림 끝이면 null
     * @throws IOException when reading fails / 읽기에 실패하면 */
    private static String readLine(InputStream input) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        // 줄바꿈이 나올 때까지 읽는다.
        for (int value = input.read(); value != '\n'; value = input.read()) {
            if (value < 0) {
                return line.size() == 0 ? null : line.toString("ISO-8859-1");
            }
            if (value != '\r') {
                line.write(value);
            }
        }
        return line.toString("ISO-8859-1");
    }

    /** Reads this runner's result reporter from the classpath. / 클래스패스에서 이 실행기의 결과 보고기를 읽는다.
     * @return script bytes / 스크립트 바이트
     * @throws IOException when the resource is missing / 자원이 없으면 */
    private static byte[] reporter() throws IOException {
        InputStream input = WptServer.class.getResourceAsStream("/wpt/testharnessreport.js");
        if (input == null) {
            throw new IOException("Missing /wpt/testharnessreport.js");
        }
        return drain(input);
    }

    /** Reads a whole file. / 파일 전체를 읽는다.
     * @param file input / 입력
     * @return bytes / 바이트
     * @throws IOException when reading fails / 읽기에 실패하면 */
    static byte[] read(File file) throws IOException {
        return drain(new FileInputStream(file));
    }

    /** Reads and closes a stream. / 스트림을 읽고 닫는다.
     * @param input stream / 스트림
     * @return bytes / 바이트
     * @throws IOException when reading fails / 읽기에 실패하면 */
    private static byte[] drain(InputStream input) throws IOException {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            // 끝까지 복사한다.
            for (int count = input.read(buffer); count >= 0; count = input.read(buffer)) {
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }
}
