# wasmtest (AI용 문서)

## 목적

WebAssembly 공식 적합성 시험(`.wast`)을 실행하는 개발 보조 도구이다. 제품 기능이 아니며
제품 코드(`src`)와 제품 JAR은 이 도구의 클래스에 의존하지 않는다.

- 고정 자료: WebAssembly 명세 저장소 `test/core` 리비전
  `c92c47aa986f7e88a1bf355a17aaeeaa401f23ca`, WPT `wasm/jsapi`·`wasm/webapi`·
  `wasm/serialization` 리비전 `2a998d5b8492f33e7e01e0a0f673f48b888c2e3a`.
  목록과 적용 구분은 `docs/progress/webassembly.md`의 P65-01-b01 절에 있다.
- 시험 파일 자체는 저장소에 넣지 않는다. `build/wasm-spec/test/core` 같은 작업 디렉터리에
  두고 매니페스트(`data/core-manifest.txt`)의 SHA-256으로 확인한다.

## 빌드와 실행

- 소스: `src/wasmtest/*.java` (Java 6 문법, 외부 라이브러리 없음)
- 빌드: `tools/wasmtest/build.sh` 또는 `tools\wasmtest\build.bat`
  (JDK 6 필요. `JAVA6_HOME` 으로 경로 변경, 기본 `C:\Program Files\Java\jdk1.6.0_45`. 못 찾으면 종료 코드 1.
  제품 JAR `wasm/target/swingwebpanel-wasm.jar` 가 먼저 빌드되어 있어야 한다:
  `mvn -pl wasm -am -Dmaven.test.skip=true package`)
- 실행: `tools/wasmtest/run.sh <core-test-dir> [manifest]` 또는
  `tools\wasmtest\run.bat <core-test-dir> [manifest]`
  기본 매니페스트는 `tools/wasmtest/data/core-manifest.txt` 이다.

## 입력과 출력

- 입력: Core 시험 디렉터리와 매니페스트 파일.
- 출력: 표준 출력에 검증한 파일 수와, 뒤 단계의 파일별 실행 결과. 표준 오류에 오류 메시지.
- 매니페스트 형식: `<SHA-256>  <test/core 기준 상대 경로>` 한 줄에 하나.

## 종료 코드

| 코드 | 의미 |
| --- | --- |
| 0 | 모든 고정 파일의 해시가 맞고 실행한 시험이 모두 기대대로 끝남 |
| 1 | 사용법 오류 또는 입력 없음 |
| 2 | 파일 없음 또는 해시 불일치 |
| 3 | `.wast` 해석·실행 실패 또는 시험 실패 |

## 제약

- Java 6 문법/API 만 사용한다. `com.sun.*`/`sun.*`, 네이티브 코드, 외부 라이브러리를 쓰지 않는다.
- 도구는 제품 코드를 직접 복제하지 않고, 제품 JAR(`wasm/target/swingwebpanel-wasm.jar`)을
  클래스패스로 받아 실행기를 사용한다.
- 시험 결과를 통과로 세지 않을 때는 이유를 `docs/progress/webassembly.md`에 기록한다.

## 실행해 본 JRE

- JDK/JRE 6u45: 빌드와 실행(개발 중).
