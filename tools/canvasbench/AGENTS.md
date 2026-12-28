# canvasbench (AI용 문서)

## 목적

2D 캔버스 호출의 비용과 캔버스가 있는 페이지의 프레임 처리 비용을 재는 개발 도구이다(계획 P67-01).
제품 JAR(`browser/target/swingwebpanel.jar`)만 사용한다. 제품과 시험은 이 도구에 의존하지 않는다.

## 빌드와 실행

- JDK 6(`JAVA6_HOME`)과 먼저 빌드한 제품 JAR이 필요하다.
- 빌드: `tools/canvasbench/build.sh` 또는 `tools\canvasbench\build.bat`
- 실행: `tools/canvasbench/run.sh [옵션]` 또는 `tools\canvasbench\run.bat [옵션]`. 화면 없이(`java.awt.headless=true`) 실행한다.
- 인수가 없으면 `--calls`, `--list`, 페이지 세 개를 각각 새 JVM에서 실행한다. JRE 하나에 약 1분 반이 걸린다.

| 환경 변수 | 뜻 |
| --- | --- |
| `CANVASBENCH_JAVA_HOME` | 실행할 JRE. 클래스 파일은 JDK 6으로 컴파일한 것을 그대로 쓴다 |
| `CANVASBENCH_JAR` | 비교할 다른 제품 JAR의 절대 경로. 이전 빌드와 비교할 때 쓴다 |
| `CANVASBENCH_JVM_ARGS` | 더할 JVM 옵션 |

| 옵션 | 뜻 |
| --- | --- |
| `--calls` | `Context2D` 호출 하나의 비용을 사례별로 잰다 |
| `--list` | 문단 3,000개와 캔버스가 있는 배치에서 디스플레이 리스트 전체를 만드는 시간을 잰다 |
| `--page 이름` | `pages/이름.html`을 실제 `SwingWebPanel`에서 실행한다. 여러 번 줄 수 있다 |
| `--filter 글` | 이름에 글이 있는 호출 사례만 실행한다 |
| `--runs N`, `--run-ms N` | 사례마다 하는 측정 수(기본 7)와 측정 한 번의 길이(기본 150 ms) |
| `--frames N` | 페이지에서 재는 프레임 수(기본 300) |

## 출력과 종료 코드

- `call|이름|median_us|min_us|max_us|crc`: 호출 하나의 µs와, 같은 호출을 37번 한 뒤 화소의 CRC. **두 빌드의 CRC는 같은 JRE에서 같아야 한다.** JRE가 다르면 안티앨리어싱 구현이 달라 CRC도 다르다.
- `list|paragraphs|commands|median_ms|min_ms|max_ms`
- `page|이름|frames|script_ms|script_and_render_ms|interval_ms|fps|longest_interval_ms`
  - `script_ms`: 한 작업 안에서 `frame()`을 연달아 부른 시간을 횟수로 나눈 값.
  - `script_and_render_ms`: `frame()`마다 배치 조회로 렌더링을 강제한 값. 디스플레이 리스트 생성과 캔버스 스냅샷이 포함되며 화면에 그리는 시간은 포함되지 않는다.
  - `interval_ms`, `fps`, `longest_interval_ms`: `requestAnimationFrame` 콜백이 시작된 간격.
- 종료 코드: 0 측정함 / 1 끝나지 않은 페이지가 있음 / 2 사용법 오류.

## 페이지

`pages/harness.js`가 `/*HARNESS*/` 자리에 들어가며 `%FRAMES%`를 프레임 수로 바꾼다. 페이지는 `frame(번호)` 함수를 정의하고 `requestAnimationFrame(benchTick)`으로 시작한다.

- `game`: 1280×720에서 지우기, 배경, 스프라이트 400개(캔버스 200, `<img>` 200), 작은 사각형 100개, 글자 20줄.
- `document`: 문단 3,000개가 있는 문서의 작은 캔버스.
- `light`: 콜백이 몇 ms 걸리는 페이지. 프레임 간격을 본다.

## 제약

- JRE 6의 시스템 시각은 Windows에서 약 15.6 ms 단위로 움직인다. 프레임마다 `performance.now()`로 콜백 시간을 재면 크게 작아진다. 그래서 스크립트 시간은 묶음으로 잰다.
- 같은 명령도 실행마다 10% 가까이 흔들린다. 3회 이상 실행한 중앙값과 범위를 비교하고, 다른 프로그램이 CPU를 쓰는 동안 재지 않는다.
- 사례나 페이지를 바꾸면 `docs/progress/canvas-perf.md`의 기준선을 다시 잰다.
- Java 6 문법과 API만 쓴다. 실제로 실행한 JRE: Oracle 6u45, 8u202, Zulu 25(P67-01).
