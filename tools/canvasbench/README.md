# canvasbench

SwingWebPanel의 2D 캔버스와 애니메이션 프레임 처리 속도를 재는 개발 도구입니다. 캔버스 코드를 고치기 전과 후에 실행해 수치와 화소가 어떻게 달라졌는지 비교합니다.

## 준비

JDK 6이 필요하며 `JAVA6_HOME`으로 경로를 바꿀 수 있습니다. 먼저 제품을 빌드한 뒤 도구를 빌드합니다.

```bat
build.bat
tools\canvasbench\build.bat
```

## 실행

```bat
tools\canvasbench\run.bat
```

인수 없이 실행하면 호출별 비용, 디스플레이 리스트 생성 시간, 시험 페이지 세 개를 차례로 잽니다.

```text
call|fillRect-40x30|median_us=3.52|min_us=3.47|max_us=3.74|crc=51a9bc29
page|game|frames=300|script_ms=8.05|script_and_render_ms=8.85|interval_ms=25.98|fps=38.5|longest_interval_ms=47
```

`median_us`는 호출 한 번의 중앙값(마이크로초), `crc`는 그린 화소의 검사 값입니다. 같은 JRE에서 두 빌드의 `crc`가 다르면 그림이 달라진 것입니다.
`script_ms`는 프레임 하나의 스크립트 시간, `script_and_render_ms`는 화면에 그릴 목록까지 만든 시간, `fps`는 초당 프레임 수입니다.

일부만 실행할 수도 있습니다.

```bat
tools\canvasbench\run.bat --calls --filter fillText
tools\canvasbench\run.bat --page game --frames 600
```

보관해 둔 이전 빌드나 다른 JRE와 비교하려면 환경 변수를 지정합니다.

```bat
set CANVASBENCH_JAR=C:\backup\swingwebpanel.jar
set CANVASBENCH_JAVA_HOME=C:\Program Files\Java\jdk1.8.0_202
tools\canvasbench\run.bat
```

## 주의

- 수치는 같은 PC에서 같은 명령으로 실행한 것끼리만 비교합니다. 다른 프로그램이 CPU를 많이 쓰는 동안에는 재지 않습니다.
- 창 없이 실행하므로 화면에 실제로 그리는 시간은 들어 있지 않습니다.
- 기준선 수치는 [캔버스 성능 조사 기록](../../docs/progress/canvas-perf.md)에 있습니다.
