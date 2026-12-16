# P65 선택형 WebAssembly 모듈

다음 구현 항목은 [P65 세부 작업표](webassembly-plan.md)의 P65-01-b01이다. 단계별 선행 작업과 검증은 작업표에서 관리한다.

## 적용 기준

Core 2.0과 함께 발표된 2024-12-17 W3C Candidate Recommendation Snapshot 세 문서를 구현 기준으로 고정한다. 2026-12-16에 `tools/webfetch`와 Zulu JRE 25로 원문 세 건을 확인했다. 조회 기록은 `build/p65-spec/`에 있다.

| 범위 | 기준 |
| --- | --- |
| 바이너리, 검증, 실행 | [WebAssembly Core Specification 2.0](https://www.w3.org/TR/2024/CR-wasm-core-2-20241217/) |
| JavaScript 객체와 값 변환 | [WebAssembly JavaScript Interface 2.0](https://www.w3.org/TR/2024/CR-wasm-js-api-2-20241217/) |
| 스트리밍 및 웹 통합 | [WebAssembly Web API 2.0](https://www.w3.org/TR/2024/CR-wasm-web-api-2-20241217/) |

공식 시험 자료는 WebAssembly 명세 저장소의 `test/core`와 Web Platform Tests의 `wasm/jsapi`, `wasm/webapi`, `wasm/serialization`을 사용한다. 구현 기준 이후에 들어간 기능을 구별할 수 있도록 시험 리비전과 적용 사례를 P65-01-b01에서 고정한다. [Core 시험 원본](https://github.com/WebAssembly/spec/tree/main/test/core) · [웹 시험 원본](https://github.com/web-platform-tests/wpt/tree/master/wasm)

## 모듈 구조와 구현 가능성

- `wasm`의 바이너리 판독·검증·해석기는 JRE 6에만 의존한다. `wasm.binary.WasmModuleHeader`는 Core §5.5.16의 식별 바이트와 버전 필드만 확인한다. 모듈 섹션과 명령어, 가져오기·내보내기, 메모리·테이블·전역은 P65-02에서 구현한다.
- 정수·부동소수점·참조 값은 Java 값과 객체로 표현하고 Wasm 제어 흐름은 해석기의 명시적 프레임으로 실행할 수 있다. 메모리 주소와 범위 계산은 넓은 정수로 수행하고 JVM 배열의 크기 한도를 고려해 선형 메모리 저장 구조와 증가 한도를 정한다. 읽기 범위, 검증, 실행 제한, 트랩은 Wasm 코어가 관리한다.
- P65-03에서 선택 JAR의 JavaScript 바인딩이 `JsRealm`의 값·내장 함수·Promise·버퍼를 사용한다. JAR가 준비되면 엔진이 선택 공급자를 찾아 realm별로 등록한다. `WindowGlobals`와 `WorkerGlobals`는 해당 문맥의 Fetch 응답·MIME·컴파일 정책을 스트리밍 바인딩에 제공한다. 엔진과 브라우저의 기본 제품 JAR는 선택 JAR에 컴파일 의존성을 추가하지 않는다.
- 데스크톱은 P65-04에서 공급자가 있는 제품 JAR를 별도 파일로 배치한다. 현재 빌드 구조에는 호스트에 등록할 바인딩이 없으므로 선택 JAR를 올려도 `WebAssembly` 전역은 생기지 않는다.

## 기본 구조 검증

`mvn -pl wasm -am -Dmaven.test.skip=true package`는 코어를 독립적으로 패키징한다. `mvn -pl wasm -am '-Dtest.filter=Module' verify`는 실제 JAR를 새 JVM에 넣어 다음을 검사한다.

| 클래스패스 | 검사 |
| --- | --- |
| WebAssembly JAR | 정상 헤더, 모든 잘림 길이, 식별 및 버전 바이트 변경, 후속 데이터와 헤더 판별의 독립성 |
| 독립 JavaScript 엔진 JAR | 연산 평가와 전역 `WebAssembly` 부재 |
| 브라우저 합본 JAR, 선택 JAR 유무 각각 | DOM 읽기, Worker의 연산 및 메시지 왕복, 모듈 클래스의 유무와 두 문맥의 전역 `WebAssembly` 부재 |

2026-12-16 JDK·JRE 6u45 검증에서 부모와 코어 모듈만으로 패키징했다. 독립 JAR의 클래스 버전은 50이며 제품 클래스에 브라우저·엔진·시험 코드가 포함되지 않았다. 엔진·브라우저 집중 회귀 79건 및 위의 새 JVM 검사 네 건이 모두 통과했다. 기본 데스크톱도 `mvn -pl desktopapp -am '-Dtest.filter=BrowserApp' verify`에서 회귀 2건과 실행 JAR 시작 검사를 통과했다. 로그는 `build/p65-wasm-core-package.log`, `build/p65-wasm-bootstrap.log`, `build/p65-wasm-desktop-baseline.log`에 있다.

해석기 공식 시험과 JavaScript·Web API 적합성 결과는 구현 단계에서 기록한다.
