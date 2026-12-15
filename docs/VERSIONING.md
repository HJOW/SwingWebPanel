# 버전 변경 절차

배포 버전의 기준은 저장소 루트 `pom.xml`의 `org.duckdns.hjow:swingwebpanel-parent` 프로젝트 버전이다. 아래에서 `X.Y.Z`는 새 배포 버전을 뜻한다.

## 변경할 파일

| 위치 | 변경할 값 |
| --- | --- |
| [루트 POM](../pom.xml) | 프로젝트의 `<version>`을 `X.Y.Z`로 바꾼다. |
| [browser](../browser/pom.xml), [desktopapp](../desktopapp/pom.xml), [engine](../engine/pom.xml), [examples](../examples/pom.xml), [pdf](../pdf/pom.xml), [tls13](../tls13/pom.xml), [video](../video/pom.xml) | 각 POM의 `<parent><version>`을 루트와 맞춘다. 모듈에 대한 의존성의 `${project.version}`은 새 버전을 자동으로 반영한다. |
| [영문 README](../README.md), [한국어 README](../README.ko.md), [공개 API 계약](API_CONTRACT.md#5-메서드별-상세) | 현재 체크아웃의 좌표와 기본 User-Agent 예시를 갱신한다. README의 Maven XML 예제가 이미 배포된 버전을 가리키면 공개 저장소에서 새 아티팩트가 확인될 때까지 그 XML을 유지한다. |
| [진행 기록](PROGRESS.md) | 새 버전, 변경 파일, 검증 명령과 결과를 기록한다. 과거 릴리스 기록의 버전은 당시 값을 남긴다. |

Maven 플러그인과 외부 도구의 버전은 각각 별도의 의존성 변경으로 관리한다. `git grep -n -F <이전 버전>`과 이전 기본 User-Agent 문자열 검색으로 현재 문서와 설정에 남은 참조를 확인한다.

## Maven이 생성하는 값

- [브라우저 버전 리소스](../browser/src/main/version/org/duckdns/hjow/swingwebpanel/core/version.properties)에 `${project.version}`이 들어간다. [Version](../browser/src/main/java/org/duckdns/hjow/swingwebpanel/core/Version.java)이 리소스를 읽어 전체 버전과 기본 User-Agent `swingwebpanel/X.Y (운영체제 정보)`를 만든다. `navigator.userAgent`와 기본 HTTP 요청에서 전체 값을 확인한다. `getUserAgent()`는 기본 빈 문자열인 추가값을 반환한다.
- [엔진 버전 리소스](../engine/src/main/version/org/duckdns/hjow/swingwebpanel/js/script/version.properties)도 전체 버전을 받는다. 독립 엔진과 합본 모두 JSR 223의 `ScriptEngineFactory.getEngineVersion()` 및 `ScriptEngine.ENGINE_VERSION`에 이 값을 사용한다.
- 각 JAR의 `META-INF/MANIFEST.MF`에서 `Implementation-Version`을 확인한다. 브라우저 합본과 데스크톱 실행 JAR의 assembly 설정도 전체 버전을 사용한다. 데스크톱 앱의 **도움말 → 정보**는 실행 JAR의 매니페스트에서 앱과 컴포넌트 버전을 읽는다.
- `target`의 라이브러리 및 데스크톱 실행 JAR은 고정 이름을 쓴다. Maven 로컬 저장소와 배포 아티팩트는 좌표에 따라 버전이 붙는다. `examples/target`의 예제 JAR도 Maven 기본 파일명 규칙을 따른다.
- 빌드 메타데이터가 없는 개발용 클래스 경로에서는 브라우저가 `0.0`, 엔진이 기존 호환 기본값 `0.1.0`을 사용한다. 버전 검사는 패키징된 JAR로 실행한다.

| 패키지 | 빌드 결과 |
| --- | --- |
| JavaScript 엔진 | `engine/target/swingwebpanel-js.jar` |
| 브라우저 모듈과 클래스패스용 합본 | `browser/target/swingwebpanel-browser.jar`, `browser/target/swingwebpanel.jar` |
| 데스크톱 실행 JAR | `desktopapp/target/swingwebpanel-desktopapp.jar` |
| 선택 모듈 | `tls13/target/swingwebpanel-tls13.jar`, `video/target/swingwebpanel-video.jar`, `pdf/target/swingwebpanel-pdf.jar` |
| 예제 | `examples/target/swingwebpanel-examples-X.Y.Z.jar` |

## 검증과 배포

1. 저장소 루트에서 `mvn clean verify`를 실행한다. Maven은 JDK 8 이상에서 실행하고 제품 컴파일 및 회귀는 실제 JDK 6으로 실행한다. 기본 경로 외에 설치했으면 `JAVA6_HOME`을 설정한다.
2. 다음 표의 JAR 매니페스트를 확인한다. `JarContentTest`와 `EngineJarTest`에서 런타임 값이 매니페스트와 같은지 확인하고, 브라우저의 기본 User-Agent는 API·스크립트·HTTP 경로에서 확인한다. Java 6에서 데스크톱 실행 JAR의 `--smoke`를 실행하고 정보의 판 표기가 전체 버전인지 확인한다.
3. 필요하면 `mvn install`로 로컬 저장소에 설치해 새 버전의 Maven 좌표로 프로젝트를 빌드한다. `git diff --check`를 실행하고, 공개 버전을 유지하는 README XML 블록이 변경 내역에 들어가지 않았는지 확인한다. 결과를 진행 기록에 추가하고 저장소 규칙에 맞춰 커밋한다.
4. 공개 배포 시 `mvn -Prelease "-Dcentral.skipUpload=true" clean deploy`로 로컬 서명 번들을 검사할 수 있다. 공개 배포와 push는 사용자가 수행한다. 공개 저장소에 새 아티팩트가 보이면 README의 Maven XML 예제도 갱신한다. [Maven 배포 설정](progress/maven.md#maven-central-배포)
