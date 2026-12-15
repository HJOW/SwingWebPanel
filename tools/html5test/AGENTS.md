# html5test (AI용 문서)

HTML5test 사이트(기본 `https://html5test.co/`, niutech/html5test 판 9)를 실제 `SwingWebPanel` 또는 데스크톱 앱에서 열고, 사이트가 화면에 표시한 점수와 결과 표를 파일로 기록한다. 실패 항목이 사실인지 확인하는 식(probe)을 같은 페이지에서 평가할 수 있다. 제품과 제품 시험은 이 도구에 의존하지 않는다. 사이트의 스크립트와 자료는 저장소에 복사하지 않는다.

- 빌드: 선택 모듈을 모두 넣은 데스크톱 실행 JAR(`mvn -B -o -Pdesktop-video,desktop-pdf package` 의 `desktopapp/target/swingwebpanel-desktopapp-video.jar`)을 만든 뒤 `tools/html5test/build.sh` 또는 `tools\html5test\build.bat`를 실행한다. 다른 JAR은 `SWP_CLASSES`로 지정한다. JDK 6은 `JAVA6_HOME`으로 지정할 수 있다.
- 실행: 저장소 루트에서 `tools/html5test/run.sh --out DIR [--mode component|desktop] [--url URL] [--video] [--file-system] [--ua AGENT] [--timeout 초] [--probe FILE] [--home DIR]`. `HTML5TEST_JVM_OPTS`로 JVM 옵션을 더한다.
  - `component`(기본): 새 `SwingWebPanel`을 1100×800 창의 `JScrollPane`에 넣는다. Java 6·7이면 데스크톱 앱과 같이 선택 TLS 모듈을 켠다. `--video`는 선택 비디오 모듈을 켜고, `--file-system`은 페이지 이동 전에 FileSystem API를 활성화한다. `--ua`는 User-Agent의 추가값을 지정한다. 그 밖의 설정은 컴포넌트 기본값이다.
  - `desktop`: 같은 JVM에서 데스크톱 앱 `Main`을 주소 인수로 시작하고 창 안의 첫 `SwingWebPanel`을 찾는다. `--home`은 `user.home`을 바꿔 실제 사용자 설정을 건드리지 않게 한다(지정을 권장).
- 동작: 2초마다 `#score`를 확인하고 "scores"가 나타나면 결과를 모은다. 평가는 개발자 도구와 같은 `core.DevToolsEvaluation`을 쓰며 `SwingWebPanel`의 비공개 `session` 필드를 리플렉션으로 읽는다. 값은 URI 인코딩해 900자 조각으로 가져온다(콘솔 레이블 한도 1024자).
- 출력(UTF-8, `--out` 안):
  - `report.tsv`: `SCORE`, `UA`, `BROWSER`(WhichBrowser 판정), `HEAD\t<분류 id>\t<표시>`, `ROW\t<키>\t<행 class>\t<결과 셀>\t<항목 이름>`. 행 class에 `missing`이 있으면 사이트가 지원 안 함·부분·버그로 표시한 행이다. 하위 항목이 있는 묶음 행도 포함된다.
  - `summary.txt`: 환경, FileSystem 활성 여부, 점수, `missing` 행 목록. 시간 초과 때는 마지막 상태만 쓴다.
  - `console.txt`: 페이지 콘솔 메시지(수준, 메시지, 스크립트 위치).
  - `probes.txt`: `--probe` 파일의 각 줄(빈 줄·`#` 줄 제외)을 최상위 문서에서 평가한 결과. `@wait N` 줄은 비동기 확인을 위해 N 밀리초 기다린다. 문자열은 따옴표로 감싼 레이블이며 1024자에서 잘린다.
- 종료 코드: 0 점수를 읽음, 1 창을 찾지 못함·시간 초과·수집 실패, 2 인수 오류, 3 화면 없음.
- 제약: 외부 사이트와 `api.whichbrowser.net`에 접속해야 한다. 사이트 판이 바뀌면 키와 점수가 달라질 수 있으므로 기록에 조회 날짜를 남긴다. 결과 표는 사이트의 감지 결과일 뿐 기능 검증을 대신하지 않는다.
- 확인한 환경: 2026-12-16, JDK 6u45로 빌드하고 JRE 6u45로 기본 컴포넌트·`--file-system` 컴포넌트·기본 데스크톱을 실행했다(Windows, 사이트 판 9).
