# jsbench

SwingWebPanel 자체 JavaScript 엔진의 실행 속도를 재는 개발 도구입니다. 엔진을 고치기 전과 후에 같은 스크립트를 실행해 수치를 비교하는 데 씁니다.
다른 JavaScript 엔진은 사용하지 않습니다.

## 준비

JDK 6이 필요하며 `JAVA6_HOME`으로 경로를 바꿀 수 있습니다. 먼저 엔진 JAR을 만든 뒤 도구를 빌드합니다.

```bat
build.bat
tools\jsbench\build.bat
```

## 실행

```bat
tools\jsbench\run.bat
```

인수 없이 실행하면 종합 벤치마크 18개(`scripts\suite`)와 단위 비용 사례 28개(`scripts\micro`)를 차례로 실행합니다. 약 1분이 걸립니다.

```text
case|b01_fib.js|min_ms=39.1|median_ms=41.2|result=75025.0|ok
geomean|suite|scripts=18|median_ms=115.9
```

`median_ms`는 `run()` 한 번의 중앙값이고 `geomean`은 묶음 전체의 기하 평균입니다. 결과 값이 스크립트 첫 줄의 `// expect:`와 다르면 `MISMATCH`를 출력하고 종료 코드 1로 끝납니다.

일부만 실행하거나 횟수를 바꾸려면 옵션과 디렉터리를 줍니다.

```bat
tools\jsbench\run.bat --runs 15 --filter typed tools\jsbench\scripts\suite
```

큰 스크립트의 파싱 시간과 구문 트리가 쓰는 힙은 `--parse`로 잽니다.

```bat
tools\jsbench\run.bat --parse "H:\Workspace\git\NetstormReborn\webpj\www\dist\netstorm.bundle.js"
```

다른 JRE로 실행하려면 `JSBENCH_JAVA_HOME`을, JVM 옵션을 더하려면 `JSBENCH_JVM_ARGS`를 지정합니다.

```bat
set JSBENCH_JAVA_HOME=C:\Program Files\Java\jdk1.7.0_80
set JSBENCH_JVM_ARGS=-Dswingwebpanel.js.optimizations=none
tools\jsbench\run.bat
```

## 주의

- 수치는 같은 PC에서 같은 명령으로 실행한 것끼리만 비교합니다. 다른 프로그램이 CPU를 많이 쓰는 동안에는 재지 않습니다.
- 스크립트를 새로 넣으려면 `run()` 함수를 정의하고 첫 줄에 `// expect: 반환값`을 적습니다.
- 기준선 수치는 [성능 조사 기록](../../docs/progress/js-perf.md)에 있습니다.
