# jsbench (AI용 문서)

## 목적

SwingWebPanel 자체 JavaScript 엔진의 실행 시간과 파싱 비용을 재는 개발 도구이다(계획 P66-01-a).
엔진 JAR만 사용하며 다른 JavaScript 엔진을 호출하지 않는다. 제품 JAR와 시험은 이 도구에 의존하지 않는다.

## 빌드와 실행

- JDK 6(`JAVA6_HOME`)과 먼저 빌드한 `engine/target/swingwebpanel-js.jar`가 필요하다.
- 빌드: `tools/jsbench/build.sh` 또는 `tools\jsbench\build.bat`
- 실행: `tools/jsbench/run.sh [옵션] [디렉터리...]` 또는 `tools\jsbench\run.bat ...`
- 인수가 없으면 `scripts/suite`와 `scripts/micro`를 각각 새 JVM에서 실행한다.
- `JSBENCH_JAVA_HOME`으로 실행 JRE를 바꾼다. 클래스 파일은 JDK 6으로 컴파일한 것을 그대로 쓴다.
- `JSBENCH_JVM_ARGS`로 JVM 옵션을 더한다. 예: `-Dswingwebpanel.js.optimizations=none`

| 옵션 | 뜻 |
| --- | --- |
| `--warm N` | 스크립트마다 예열 호출 수. 기본 5 |
| `--runs N` | 스크립트마다 측정 호출 수. 기본 7 |
| `--filter TEXT` | 파일 이름에 TEXT가 있는 스크립트만 실행 |
| `--parse FILE` | FILE을 Script로 파싱해 시간과 힙을 잰다. `--module`을 함께 주면 Module로 파싱한다 |

## 스크립트 형식

각 `.js` 파일은 전역 함수 `run()`을 정의한다. 첫 줄이 `// expect: 수`이면 `run()`의 반환값이 그 수와 같아야 한다.
도구는 파일마다 새 `JsEngine`에서 스크립트를 한 번 평가하고 `run()`을 예열 횟수만큼 부른 뒤 측정 횟수만큼 다시 부른다.

- `scripts/suite`: 종합 벤치마크 18개. `b*`는 ES5 문법, `e*`는 ES2015 이후 문법이다.
- `scripts/micro`: 연산 하나의 단위 비용 사례 28개. 모두 100만 회 반복이므로 ms 값이 반복 한 번의 ns와 같다.

## 출력과 종료 코드

- `runtime|...`: JRE 판, VM 이름, 최대 힙, 예열·측정 횟수, 시스템 속성 `swingwebpanel.js.optimizations` 값.
- `case|파일|min_ms=..|median_ms=..|result=..|ok`: 스크립트 하나. 결과가 다르면 끝이 `MISMATCH expected ..`이고, 기대값이 없으면 `unchecked`이다. 실행 오류는 `case|파일|error=..`이다.
- `geomean|디렉터리|scripts=N|median_ms=..`: 그 디렉터리 중앙값들의 기하 평균.
- `parse|파일|chars=..|first_ms=..|median_ms=..|heap_before_bytes=..|heap_after_bytes=..|tree_bytes=..`: 첫 파싱 시간, 이어진 파싱의 중앙값, 수거 요청 뒤의 사용 힙과 구문 트리 하나가 붙잡은 크기.
- 종료 코드: 0 모든 결과 일치 / 1 결과 불일치 또는 스크립트 오류 / 2 사용법·입력 오류.

## 제약

- 같은 JVM에서 먼저 실행한 스크립트가 JIT 상태를 바꿔 뒤 스크립트의 수치에 영향을 준다. 실제로 두 묶음을 한 JVM에서 이어 실행하면 `micro`의 기하 평균이 약 16% 커졌다. 수치는 같은 묶음, 같은 순서, 같은 옵션으로 실행한 것끼리만 비교한다.
- `tree_bytes`는 `System.gc()` 요청 뒤의 사용 힙 차이이므로 근삿값이다.
- 실행 제한은 엔진 기본값(작업당 2억 단계)을 그대로 쓴다.
- 다른 프로그램이 CPU를 쓰는 동안 잰 수치는 기준선으로 쓰지 않는다.
- 스크립트를 추가하거나 바꾸면 이전 기준선과 비교할 수 없으므로 `docs/progress/js-perf.md`의 기준선을 다시 잰다.
- Java 6 문법과 API만 쓴다. 실제로 실행한 JRE: 6u45, 7u80, 8u202(P66-01-a).
