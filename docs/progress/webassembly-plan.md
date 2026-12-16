# P65 WebAssembly 세부 작업표

[설계와 현재 구현](webassembly.md) · [상위 계획](../../AGENTS.md#p65-선택형-webassembly-모듈-최종-작업-기존-p63-12)

## 작업 항목을 사용하는 방법

1. `AGENTS.md`와 `docs/PROGRESS.md`를 읽는다. 아래에서 선행 항목을 마친 첫 미완료 행을 선택한다. 선행 열의 항목을 모두 만족해야 한다.
2. 표의 규격 절과 기존 구현 위치를 읽는다. 설명에 있는 입력으로 먼저 재현하고, 같은 규칙의 정상 입력과 경계·실패 입력을 포함한다. 구현 위치는 새 클래스의 배치 후보이므로 같은 기능을 수행하는 기존 클래스가 있으면 재사용한다.
3. JDK·JRE 6에서 추가 사례와 영향을 받는 기존 사례를 실행한다. 정상 실행, 바이너리 해석 실패, 검증 실패, 연결 실패, 실행 트랩을 구별해 기대 단계를 기록한다. Java 예외가 제품의 Wasm 오류 대신 새어 나오면 실패다.
4. **선택한 행 하나**의 입력·기대값이 확인되면 그 체크를 갱신한다. `docs/PROGRESS.md`에 작업 번호, 변경 파일, 검증 명령·결과, 실패 사례 및 다음 번호를 남기고 커밋한다. 선행 작업이나 필요한 환경이 없으면 의존 항목은 보류하고 실행 가능한 다른 행을 선택한다.

Core, JS, Web 번호는 각각 2024-12-17 W3C Candidate Recommendation Snapshot의 절 번호다. Core §A.8은 명령별 구문·검증·실행·인코딩을 찾는 공통 색인이다. 표의 규칙과 기준 판본이 충돌하면 그 사례를 기록하고 규격 본문을 따른다. [Core](https://www.w3.org/TR/2024/CR-wasm-core-2-20241217/) · [JS Interface](https://www.w3.org/TR/2024/CR-wasm-js-api-2-20241217/) · [Web API](https://www.w3.org/TR/2024/CR-wasm-web-api-2-20241217/)

Core 제품 코드는 `wasm/src/main/java/org/duckdns/hjow/swingwebpanel/wasm/` 아래에 둔다. 표의 `binary`, `model`, `validate`, `runtime`, `js`는 그 아래 패키지를 가리키고 시험 코드는 `wasm/src/test/java/`에 둔다. `engine`·`browser`·`desktopapp`은 저장소의 Maven 모듈 이름이다. 새 코드는 저장소의 Java 6 및 소스 규칙을 따른다.

Core와 호스트 사이에서는 디코딩한 모듈, 검증한 모듈, 실행 인스턴스를 구별한다. 처음에는 `wasm`의 소형 바이트 입력과 기존 실제 JAR 경계 시험으로 재현한다. 공식 `.wast` 실행기는 아래 항목에서 확장한다. 빌드는 Maven용 JDK로 시작하고 `JAVA6_HOME`을 실제 JDK 6으로 지정한다.

```sh
mvn -B -pl wasm -am -Dmaven.test.skip=true package
mvn -B -pl wasm -am '-Dtest.filter=Module' verify
```

두 번째 명령의 필터는 기존 엔진·브라우저 회귀에 적용된다. 현재 `wasm` 자체는 별도 JVM 기본 구조 검사 네 건을 실행한다. 후속 시험을 추가할 때는 직접 실행 명령과 JDK 6 결과도 남긴다.

### 판본 차이부터 확인할 항목

- 이 Core 스냅샷에서는 모듈의 전체 메모리 수가 하나이며 테이블은 여러 개일 수 있다. 메모리64·다중 메모리·스레드 명령·GC·예외 처리·꼬리 호출·Relaxed SIMD처럼 최신 시험에 섞일 수 있는 항목은 고정 판본의 명령 색인과 대조한다. 현재 입력으로 사용할 수 없는 시험에는 해당 차이를 기록한다. [Core §2.5 및 §A.6–A.8](https://www.w3.org/TR/2024/CR-wasm-core-2-20241217/#syntax-module)
- 이 JS 스냅샷의 `Memory`에는 `toFixedLengthBuffer()`와 `toResizableBuffer()`가 있다. 이 메서드와 Web의 모듈 직렬화는 아래의 독립 작업으로 검증한다. [JS §5.3](https://www.w3.org/TR/2024/CR-wasm-js-api-2-20241217/#memories) · [Web §3](https://www.w3.org/TR/2024/CR-wasm-web-api-2-20241217/#serialization)

## P65-01-b. 공식 시험 기준과 선택 로딩 접점

`P65-01-a`는 [독립 JAR 및 바이너리 헤더 검증](webassembly.md#기본-구조-검증)으로 완료되었다. 다음 항목은 `P65-01-b01`이다.

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-01-b01 공식 시험 고정 | P65-01-a | `docs/progress/webassembly.md`. Core §A.6·A.8, JS §9, Web §7 | Core `test/core`와 WPT `wasm/jsapi`·`wasm/webapi`·`wasm/serialization`의 커밋 SHA와 조회 URL·날짜·라이선스를 기록한다. 파일별로 기능, 적용 여부, 근거 절을 적는다. 같은 리비전에서 같은 개수가 나오며, 규격에 적용되는 미실행 사례와 판본 밖 사례가 서로 다른 상태로 남는지 검토한다. |
| [ ] P65-01-b02 바이너리 시험 입력 | P65-01-b01 | `wasm/src/test/`. Core §5.1·5.5.16 | 빈 모듈, `i32.const 42`를 내보내는 모듈, 헤더가 잘린 모듈의 바이트와 기대 단계를 관리한다. 작은 바이트 입력 제작 도우미를 추가하되 모듈 작성기와 파서를 제품 코드에서 공유하지 않는다. 결과는 각각 해석 성공·해석 성공·해석 실패다. |
| [ ] P65-01-b03 공급자 진입점 | P65-01-a | `engine/…/js/JsRealm`, `StandardBuiltins`, `wasm`. JS §4·5 | 엔진이 선택 JAR의 공급자를 찾는 최소 접점을 정의한다. 공개 전역을 등록할 수 있는 공급자를 설치했을 때에만 사용한다. 시험 공급자, JAR 부재, 공급자 클래스 로딩 실패에서 기본 realm 시작을 각각 확인한다. |
| [ ] P65-01-b04 호스트 문맥 전달 | P65-01-b03 | `browser/…/js/host/WindowGlobals`, `js/worker/WorkerGlobals`. JS §4, Web §2 | Window와 Worker가 같은 코어 공급자 계약을 통해 현재 realm·실행 큐·응답 어댑터를 전달하도록 한다. 실제 API 등록 이전에 호출되는 범위를 시험 공급자로 검증한다. 페이지 이동 뒤 폐기 realm을 다시 호출하지 않는다. |
| [ ] P65-01-b05 모듈 부재 회귀 | P65-01-b04 | `wasm/src/test/`, `desktopapp` smoke | 독립 엔진, 브라우저 DOM·Worker, 데스크톱을 JRE 6에서 실행한다. 기본 JAR와 헤더 전용 JAR 추가 구성 모두 일반 JS가 동작하고 `typeof WebAssembly`는 `undefined`다. 제품 JAR에 시험 공급자 클래스가 없는 것도 확인한다. |

## P65-02. Core 해석기

### 판독기와 모듈 섹션

모듈 디코딩의 결과는 아직 실행할 수 없는 모듈 모델이다. 입력 바이트에 부여한 범위를 섹션과 함수 몸체마다 독립적으로 확인한다.

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-02-a01 범위 판독기 | P65-01-b02 | `binary/BinaryReader`. Core §5.1.2·5.2.1 | 헤더 뒤부터 바이트를 읽고 절대 위치·남은 길이·하위 범위를 추적한다. 빈 범위, 정확히 끝나는 읽기, 끝을 넘는 길이에서 다음 섹션을 잘못 소비하지 않는다. |
| [ ] P65-02-a02 unsigned LEB128 | P65-02-a01 | `binary/BinaryReader`. Core §5.2.2 | `u32`를 넓은 정수로 읽는다. 0·127·128·`0xffffffff`, 허용되는 길이의 0 패딩, 여섯째 바이트, 잘린 계속 비트와 마지막 바이트의 범위 위반을 비교한다. |
| [ ] P65-02-a03 signed LEB128 | P65-02-a02 | `binary/BinaryReader`. Core §5.2.2·5.4.1 | `s32`·`s64`·블록 타입에 쓰는 `s33`을 읽는다. −1, 각 부호 경계, 허용되는 부호 패딩, 최장 길이의 남는 비트와 잘림을 검사한다. `s33`의 양수 타입 인덱스가 Java `int`로 잘리지 않는다. |
| [ ] P65-02-a04 float 비트 읽기 | P65-02-a01 | `binary/BinaryReader`. Core §2.2.3·5.2.3 | 4/8바이트 리틀 엔디언 원시 비트를 읽는다. 1.0·−0·무한대·NaN 페이로드와 각각 한 바이트가 모자란 입력을 대조한다. |
| [ ] P65-02-a05 벡터와 UTF-8 이름 | P65-02-a02 | `binary/BinaryReader`. Core §5.1.3·5.2.4 | 벡터 개수와 바이트 길이를 구별하고 이름을 엄격한 UTF-8로 읽는다. 빈 이름·한글·보조 평면, 과잉 인코딩·서로게이트·잘린 UTF-8, 입력보다 큰 길이를 검사한다. |
| [ ] P65-02-b01 섹션 경계와 순서 | P65-02-a02·P65-02-a05 | `binary/ModuleReader`. Core §5.5.2–3·5.5.16 | 헤더 뒤 섹션 ID와 payload를 잘라낸다. 알려진 섹션 중복·역순·잘림·남는 바이트는 해석 실패, 임의 위치의 중복 이름 custom 섹션은 유지한다. data-count의 문법 위치가 Code 앞인지 확인한다. |
| [ ] P65-02-b02 타입 섹션 | P65-02-b01 | `binary/ModuleReader`, `model/FunctionType`. Core §5.3.1–6·5.5.4 | 숫자·벡터·참조 값 타입과 함수 인수·결과 벡터를 디코딩한다. 빈 결과, 다중 결과, `v128`·`externref`, 알 수 없는 타입과 잘린 시그니처를 검사한다. |
| [ ] P65-02-b03 가져오기 섹션 | P65-02-b02 | `binary/ModuleReader`, `model/Import`. Core §5.3.7–10·5.5.5 | 모듈명과 필드명, 함수·테이블·메모리·전역 기술자를 읽는다. 네 종류가 섞인 입력 순서를 유지하며 잘못된 태그·mutability 바이트·limits 태그는 거부한다. |
| [ ] P65-02-b04 함수 선언과 몸체 외곽 | P65-02-b02 | `binary/ModuleReader`, `model/FunctionBody`. Core §5.5.6·5.5.13·5.5.16 | 함수 타입 인덱스와 제한된 Code 몸체 범위의 개수를 연결한다. 개수 불일치, 선언한 몸체가 섹션을 넘는 입력, locals 그룹 수·개수 합계의 오버플로를 확인한다. |
| [ ] P65-02-b05 메모리·테이블 선언 | P65-02-b03 | `binary/ModuleReader`, `model/MemoryType`, `model/TableType`. Core §5.3.7–9·5.5.7–8 | 가져오기에서 사용한 기술자 판독을 재사용한다. 없는 최대값과 명시된 0, 두 테이블 기술자, 비참조 테이블 타입과 잘못된 limits 형식을 확인한다. 최소·최대 관계는 검증 단계에 넘긴다. |
| [ ] P65-02-b06 내보내기와 시작 선언 | P65-02-b01 | `binary/ModuleReader`, `model/Export`. Core §5.5.10–11 | 이름·네 종류의 인덱스와 선택적 시작 함수 인덱스를 보존한다. UTF-8 이름과 같은 인덱스의 서로 다른 이름은 읽고, 알 수 없는 종류와 시작 섹션의 여분 바이트는 거부한다. |

### 명령어 디코딩과 모듈 결합

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-02-c01 블록과 식 경계 | P65-02-a03·P65-02-b04 | `binary/InstructionReader`, `model/Instruction`. Core §5.4.1·5.4.9 | `block`·`loop`·`if`의 타입 즉시값과 `else`·`end`를 몸체 범위 안에서 연결한다. 중첩 블록·빈 `else`, 잘못 배치된 `else`·빠진 `end`·외부 범위 침범을 확인한다. |
| [ ] P65-02-c02 스칼라와 참조 opcode | P65-02-c01·P65-02-a04 | `binary/InstructionReader`. Core §5.4.2–4·5.4.7 | 스칼라 상수의 원시 비트와 부호 값, 산술·비교·변환, `select`의 타입 벡터, 참조 명령과 local/global 인덱스를 읽는다. 미지원 opcode와 불완전 즉시값은 위치와 함께 거부한다. |
| [ ] P65-02-c03 분기와 호출 즉시값 | P65-02-c01 | `binary/InstructionReader`. Core §5.4.1 | `br`·`br_if`·`br_table`·`call`·`call_indirect`의 즉시값을 보존한다. `br_table`의 빈 목록과 기본 레이블, 0이 아닌 간접 호출 테이블 인덱스, 잘린 인덱스를 검사한다. |
| [ ] P65-02-c04 메모리·테이블 opcode | P65-02-c01 | `binary/InstructionReader`. Core §5.4.5–6·5.4.7 | 정렬·오프셋, 테이블·세그먼트 인덱스, `0xfc` 보조 opcode와 예약 바이트를 읽는다. `memory.size`·`memory.grow`의 0 예약 바이트와 오류, `table.copy`의 두 인덱스 순서를 검사한다. |
| [ ] P65-02-c05 SIMD 즉시값 | P65-02-c01 | `binary/InstructionReader`. Core §5.4.8·§A.8 | `0xfd` 보조 opcode, 16바이트 상수·shuffle 마스크, 메모리 및 lane 즉시값을 읽는다. 상위 opcode의 LEB128, 상수·마스크 잘림, lane 값 보존 및 명령어 다음 경계를 검사한다. lane의 유효 범위는 규격에 지정된 단계에서 검사한다. |
| [ ] P65-02-c06 전역 초기화 식 | P65-02-c02 | `binary/ModuleReader`, `model/Global`. Core §5.5.9·5.4.9 | 전역 타입과 초기화 식을 읽고 식의 끝을 연결한다. i32·참조 초기화와 잘린 식을 읽는 사례를 나눈다. 상수 식에 허용되는 명령 제한은 검증에 맡긴다. |
| [ ] P65-02-c07 요소 세그먼트 | P65-02-c02·P65-02-b05 | `binary/ModuleReader`, `model/ElementSegment`. Core §5.5.12 | flags 0–3의 함수 인덱스 표현과 flags 4–7의 식 표현을 같은 모델에 저장한다. active·passive·declarative, 암시·명시 테이블, 레거시 인덱스와 `ref.func`, 잘못된 flags·elemkind를 각각 확인한다. |
| [ ] P65-02-c08 데이터 세그먼트·Data Count | P65-02-c02·P65-02-c04 | `binary/ModuleReader`, `model/DataSegment`. Core §5.5.14–16 | 모드 0·1·2를 읽는다. 빈 데이터, 명시 인덱스의 active 데이터, data-count 불일치, 데이터 인덱스 명령이 있는데 data-count가 없는 경우를 대조한다. |
| [ ] P65-02-c09 완전한 바이너리 모델 | P65-02-b01~b06·P65-02-c01~c08 | `binary/ModuleReader`, `model/WasmModule`. Core §5.5.16 | 빈 모듈과 다중 섹션 모듈을 완전히 해석해 불변 모델로 넘긴다. 한 섹션 잘림, 함수 몸체 뒤 남는 바이트, data-count가 Code 앞에 있는 입력과 반대 순서를 각각 확인한다. |

### 검증기

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-02-d01 인덱스 문맥 | P65-02-c09 | `validate/ValidationContext`. Core §3.1.1·3.4 | 가져오기가 정의보다 앞서는 네 자원 인덱스 공간과 타입·local·elem·data 공간을 만든다. 함수 가져오기 후 로컬 정의의 인덱스와 인덱스 범위 오류를 확인한다. |
| [ ] P65-02-d02 타입·한도 규칙 | P65-02-d01 | `validate/ModuleValidator`. Core §3.2.1–7·3.4.2–4·3.4.10 | 타입 인덱스와 시그니처, limits 최소·최대 및 메모리 65,536페이지 상한을 검사한다. 0개·1개 메모리와 전체 2개 메모리, 2개 테이블, 최소가 최대보다 큰 경우를 확인한다. |
| [ ] P65-02-d03 피연산자·제어 스택 | P65-02-d01 | `validate/FunctionValidator`. Core §3.3.8–9·§A.3.2 | 프레임 진입 높이, 입력·출구 타입 및 도달 불가능 상태를 기록한다. 빈 스택 underflow와 `unreachable` 뒤의 다형적 스택, 바깥 프레임 높이 침범을 구분한다. |
| [ ] P65-02-d04 숫자와 parametric 타입 | P65-02-d03 | `validate/FunctionValidator`. Core §3.3.1·3.3.4 | 상수·연산·변환의 입력/결과 스택 타입과 `drop`·`select`를 검사한다. `i64.add`의 i32 혼입, 타입 지정 참조 `select`의 정상·잘못된 타입 벡터를 대조한다. |
| [ ] P65-02-d05 변수와 참조 타입 | P65-02-d03 | `validate/FunctionValidator`. Core §3.3.2·3.3.5·3.4.4 | 인수와 locals 접근, 가변 글로벌만 쓰기, `ref.func`의 선언 집합, 참조 타입과 null 검사 타입을 확인한다. 불변 글로벌 쓰기·잘못된 참조 타입·선언되지 않은 함수 참조를 거부한다. |
| [ ] P65-02-d06 블록·분기 타입 | P65-02-d03 | `validate/FunctionValidator`. Core §3.2.2·3.3.8 | `block`·`loop`·`if`의 다중 입력·출력, 레이블 타입, `return`과 `br_table`를 검사한다. 루프 분기 인수와 블록 분기 결과의 차이, 잘못된 깊이·타입 불일치, if 양쪽 결과를 확인한다. |
| [ ] P65-02-d07 직접·간접 호출 타입 | P65-02-d03·P65-02-d02 | `validate/FunctionValidator`. Core §3.3.8 | 함수 시그니처와 간접 호출의 타입·테이블 인덱스, 테이블의 참조 타입을 검사한다. 정상 다중 결과, 잘못된 인수, externref 테이블 간접 호출, 유효한 두 번째 funcref 테이블을 대조한다. |
| [ ] P65-02-d08 메모리·데이터 명령 타입 | P65-02-d03·P65-02-d02 | `validate/FunctionValidator`. Core §3.3.7·3.4.6 | 메모리 존재, 정렬 상한, load/store/grow의 스택, bulk memory의 데이터 인덱스를 검사한다. 자연 정렬과 초과 정렬, 없는 메모리, 데이터 개수 밖 인덱스를 구분한다. |
| [ ] P65-02-d09 테이블·요소 명령 타입 | P65-02-d03·P65-02-d02 | `validate/FunctionValidator`. Core §3.3.6·3.4.5 | get/set/grow/fill/init/copy 및 drop의 스택과 인덱스·참조 타입을 검사한다. 두 테이블 사이 같은 타입 복사 성공, funcref↔externref 복사 실패, 존재하지 않는 요소 인덱스를 확인한다. |
| [ ] P65-02-d10a 상수 식 타입 | P65-02-d02·P65-02-d05 | `validate/ConstantExpressionValidator`. Core §3.3.9·3.4.4–6 | 전역 초기값·요소·데이터의 상수 식과 오프셋 결과 타입을 검사한다. 허용된 불변 가져오기 글로벌 참조와 로컬 글로벌·가변 글로벌 참조, 틀린 오프셋 타입을 대조한다. |
| [ ] P65-02-d10b 시작과 내보내기 검증 | P65-02-d01·P65-02-d02 | `validate/ModuleValidator`. Core §3.4.7–10 | 시작 함수가 인수·결과가 없는 함수인지, export 이름 중복과 자원별 인덱스를 확인한다. 서로 다른 이름으로 한 자원을 내보내기, 중복 이름, 잘못된 종류별 인덱스를 대조한다. |
| [ ] P65-02-d11 SIMD 명령 타입 | P65-02-d03·P65-02-d08 | `validate/FunctionValidator`. Core §3.3.3·§A.8 | 벡터 opcode의 입력·출력 타입, lane 즉시값과 SIMD 메모리 정렬을 검사한다. lane의 마지막 유효 인덱스, 한 칸 초과, 잘못된 스칼라 입력, SIMD load 과잉 정렬을 확인한다. |
| [ ] P65-02-d12 검증된 모듈 인계 | P65-02-d01~d09·P65-02-d10a·P65-02-d10b·P65-02-d11 | `validate/ModuleValidator`, `model/ValidatedModule`. Core §3.4.10 | 모든 검증을 통과한 모듈만 인스턴스화 진입점으로 넘긴다. 같은 바이트의 반복 검증 결과가 같고, 디코딩 성공 뒤 타입 오류가 난 모듈로 저장소나 자원을 변경할 수 없음을 확인한다. |

### 값, 실행 프레임과 제어 흐름

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-02-e01 실행 값·저장소 | P65-02-d02 | `runtime/WasmValue`, `runtime/Store`. Core §4.2.1–5 | 정수·float 비트·128비트 벡터·참조와 저장소의 자원 주소를 표현한다. 두 Store에서 같은 번호의 주소가 다른 자원을 가리키며 null과 실제 참조를 구분한다. |
| [ ] P65-02-e02 함수 프레임과 변수 | P65-02-e01·P65-02-d05 | `runtime/ExecutionFrame`. Core §4.2.6·4.2.14·4.4.4–5 | 인수와 0 또는 null 초기 locals, `local.get/set/tee`, `global.get/set`, `drop`과 `select`를 구현한다. 중첩 프레임의 locals 격리, tee의 결과 유지와 글로벌을 공유하는 두 프레임을 확인한다. |
| [ ] P65-02-e03 루프와 블록 | P65-02-e02·P65-02-d06 | `runtime/Interpreter`, `runtime/ControlFrame`. Core §4.4.8–9 | `block/loop/if/else/end`, `br`, `br_if`의 진입·탈출 위치를 구현한다. 루프로 되돌아가는 분기 값과 블록을 빠져나오는 결과를 다중 값으로 확인한다. |
| [ ] P65-02-e04 분기 테이블과 트랩 | P65-02-e03 | `runtime/Interpreter`. Core §4.4.8–9 | `br_table`의 표와 기본 레이블, `nop`·`unreachable`을 실행한다. 0·마지막 유효 항목·−1 비트열의 목적지와 예상 트랩을 검사한다. |
| [ ] P65-02-e05 직접 호출과 반환 | P65-02-e03·P65-02-d07 | `runtime/Interpreter`. Core §4.4.8·4.4.10·4.5.5 | 직접 호출과 반환에 명시적 호출 스택을 쓴다. 인수 순서, 여러 결과, 조기 반환, 서로 재귀 호출하는 함수에서 호출자 프레임이 복원된다. |
| [ ] P65-02-e06 호스트 함수 | P65-02-e05 | `runtime/HostFunction`, `runtime/Interpreter`. Core §4.2.6·4.4.10·4.5.5 | 호스트 콜백에 타입이 지정된 인수를 넘기고 결과를 검증한다. 모의 함수의 2인수·2결과, 콜백 오류 전달, 같은 Store에 재진입한 뒤 호출자 복원을 확인한다. |
| [ ] P65-02-e07 실행 한도와 취소 | P65-02-e05 | `runtime/ExecutionLimits`, `runtime/Interpreter`. Core §4.2.14·4.5.5, JS §6.1·7 | 재귀 깊이와 실행 예산을 통제하고 호출자 취소를 관찰한다. 무한 루프와 재귀가 정해진 경로로 종료되고, 종료된 인스턴스의 호출 스택이 다음 호출에 남지 않는지 확인한다. |

### 스칼라 연산

각 행은 `i32`·`i64` 또는 `f32`·`f64` 모두에 해당하는 연산을 확인한다. 해당하지 않는 연산은 Core의 명령 색인에서 제외 근거를 확인한다.

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-02-f01 상수와 정수 기본 연산 | P65-02-e02·P65-02-d04 | `runtime/ScalarOps`. Core §4.3.1–2·4.4.1 | 네 숫자 상수와 add/sub/mul을 실행한다. i32·i64 최대 부호값에 1을 더하면 범위가 순환하고 float 상수의 −0 비트가 보존된다. |
| [ ] P65-02-f02 정수 나눗셈·나머지 | P65-02-f01 | `runtime/ScalarOps`. Core §4.3.2·4.4.1 | signed/unsigned div·rem을 구현한다. 0으로 나누기, signed 최솟값 ÷ −1, 같은 입력의 나머지 0, 모든 비트가 1인 값의 unsigned 나눗셈을 확인한다. |
| [ ] P65-02-f03 정수 비트·시프트·회전 | P65-02-f01 | `runtime/ScalarOps`. Core §4.3.2·4.4.1 | and/or/xor, clz/ctz/popcnt, shl/shr/rotl/rotr을 구현한다. 0 비트 카운트, 비트 폭과 같은 이동량, 부호 비트가 1인 값의 산술·논리 이동을 확인한다. |
| [ ] P65-02-f04 정수 비교·폭 변환 | P65-02-f01 | `runtime/ScalarOps`. Core §4.3.2·4.3.4·4.4.1 | eqz·관계 비교, wrap·extend·sign-extension을 구현한다. 같은 비트열의 signed·unsigned 비교 결과, i64→i32 하위 비트, 8/16/32비트 부호 확장을 확인한다. |
| [ ] P65-02-f05 float 산술·부호 | P65-02-f01 | `runtime/ScalarOps`. Core §4.3.1·4.3.3·4.4.1 | add/sub/mul/div·sqrt·abs/neg/copysign을 구현한다. f32 최종 반올림, 무한대·NaN, −0에 부호를 복사한 원시 비트를 확인한다. |
| [ ] P65-02-f06 float 반올림·최솟값·비교 | P65-02-f05 | `runtime/ScalarOps`. Core §4.3.3·4.4.1 | ceil/floor/trunc/nearest, min/max와 비교를 구현한다. ties-to-even, −0/+0의 min/max, NaN 비교·결과를 규격의 비트 또는 NaN 분류로 확인한다. |
| [ ] P65-02-f07 float→정수 변환 | P65-02-f05 | `runtime/ScalarConversions`. Core §4.3.4·4.4.1 | signed/unsigned trunc와 trunc_sat을 구현한다. unsigned에서 −0.5는 0, −1은 trunc에서 트랩이고 trunc_sat에서 0이다. NaN·무한대와 정수 최댓값 경계의 결과도 대조한다. |
| [ ] P65-02-f08 정수→float와 재해석 | P65-02-f05·P65-02-f04 | `runtime/ScalarConversions`. Core §4.3.4·4.4.1 | signed/unsigned 정수→float, demote/promote, reinterpret를 구현한다. i64 고비트, f64→f32의 반올림 경계와 재해석한 NaN·−0 비트가 보존되는지 확인한다. |

### 메모리, 테이블, 참조

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-02-g01 메모리 할당과 증가 | P65-02-e01·P65-02-d02 | `runtime/LinearMemory`. Core §4.2.8·4.4.7·4.5.3 | 64KiB 페이지와 주소 계산, 0 초기화·size·grow를 구현한다. 증가 성공의 이전 페이지 수, 한도 초과의 −1과 원본 유지, 큰 양수로 해석되는 i32 인수를 확인한다. |
| [ ] P65-02-g02 메모리 load/store | P65-02-g01·P65-02-d08 | `runtime/LinearMemory`, `runtime/MemoryOps`. Core §4.4.7 | 정수·float의 폭별 리틀 엔디언 load/store와 signed/unsigned 확장을 구현한다. 정렬되지 않은 합법적 주소, 마지막 유효 바이트, 오프셋이 더해져 범위를 넘는 접근을 검증한다. |
| [ ] P65-02-g03 메모리 fill/copy | P65-02-g02 | `runtime/MemoryOps`. Core §4.4.7 | `memory.fill`의 하위 바이트와 겹치는 `memory.copy`의 이동을 구현한다. 앞뒤 방향의 중첩, 길이 0의 끝 주소, 범위 밖 트랩 뒤 메모리 불변을 확인한다. |
| [ ] P65-02-g04 데이터 init/drop | P65-02-g02·P65-02-c08 | `runtime/DataInstance`, `runtime/MemoryOps`. Core §4.2.11·4.4.7 | 수동 세그먼트의 복사 및 drop 이후의 데이터 길이 0 처리를 구현한다. 반복 drop, 끝 위치의 0바이트 읽기, 양수 길이의 drop 후 init 트랩, 범위를 벗어난 부분 쓰기 방지를 확인한다. |
| [ ] P65-02-g05 참조·테이블 저장소 | P65-02-e01·P65-02-d02 | `runtime/TableInstance`, `runtime/ReferenceOps`. Core §4.2.7·4.4.2·4.4.6 | 두 종류의 타입 있는 null과 함수·외부 참조를 보존하고 테이블 get/set/size/grow를 구현한다. null 초기값, 같은 참조의 보존, 범위 오류와 grow 실패 후 크기 유지, 모듈의 두 테이블 격리를 확인한다. |
| [ ] P65-02-g06 테이블 fill/copy | P65-02-g05·P65-02-d09 | `runtime/TableOps`. Core §4.4.6 | fill 및 동일·다른 테이블 사이의 copy를 구현한다. 참조 동일성, 겹치는 범위의 복사 순서, 타입 불일치의 검증 실패와 범위 트랩의 부분 쓰기 부재를 확인한다. |
| [ ] P65-02-g07 요소 init/drop | P65-02-g05·P65-02-c07 | `runtime/ElementInstance`, `runtime/TableOps`. Core §4.2.10·4.4.6 | 수동 요소의 초기화와 drop 규칙을 구현한다. 대상 테이블 인덱스, null 요소, drop 후 길이 0 및 양수 길이의 경계 동작을 확인한다. |
| [ ] P65-02-g08 간접 호출 | P65-02-g05·P65-02-e05·P65-02-d07 | `runtime/Interpreter`. Core §4.4.8·4.4.10 | 인덱스로 선택한 함수 참조의 실제 타입을 확인한 뒤 공용 호출 경로를 사용한다. 두 번째 테이블의 정상 호출, 범위 밖·null·시그니처 불일치에서 각각 트랩을 확인한다. |

### SIMD

SIMD는 첫 스칼라 기능 완료의 선행 조건이 아니다. 각 계열은 Core의 opcode 목록을 해당 행의 입력 목록으로 옮겨 실제 처리·검증·디코딩을 함께 대조한 뒤 체크한다. 표의 예제는 대표 입력이다.

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-02-h01 벡터 값과 lane 배치 | P65-02-e01·P65-02-d11 | `runtime/Vector128`. Core §2.2.4·4.3.1·4.4.3 | 상수와 lane별 읽기·쓰기 공용 표현을 만든다. 고유 바이트 0~15를 모든 lane 폭에서 읽고 첫·마지막 lane의 순서와 범위를 확인한다. |
| [ ] P65-02-h02 splat·extract·replace | P65-02-h01 | `runtime/SimdLaneOps`. Core §4.4.3 | 정수·float splat/extract/replace를 구현한다. `i8x16.extract_lane_s/u`의 −1/255 차이, float −0와 하나의 lane만 바뀌는지를 확인한다. |
| [ ] P65-02-h03 shuffle·swizzle | P65-02-h01 | `runtime/SimdLaneOps`. Core §3.3.3·4.4.3 | shuffle의 두 벡터 인덱스와 swizzle의 범위 밖 0을 처리한다. 양쪽 벡터의 첫·마지막 lane, swizzle의 15·16·255, 잘못된 shuffle 마스크를 확인한다. |
| [ ] P65-02-h04 비트와 논리 판정 | P65-02-h01 | `runtime/SimdBitOps`. Core §4.4.3 | v128 논리 연산, bitselect·any_true와 정수 lane의 all_true·bitmask를 구현한다. 한 비트와 한 lane만 설정한 입력에서 마스크 방향·스칼라 결과를 확인한다. |
| [ ] P65-02-h05 벡터 메모리 전체·부분 | P65-02-h01·P65-02-g02 | `runtime/SimdMemoryOps`. Core §4.4.3 | 전체 load/store, lane load/store, splat·zero·확장 load를 구현한다. 16바이트 끝 경계, lane 메모리 접근 폭, 확장된 부호와 나머지 lane 보존을 확인한다. |
| [ ] P65-02-h06 정수 덧셈·곱셈·이동 | P65-02-h01·P65-02-f03 | `runtime/SimdIntegerOps`. Core §4.4.3 | 명령 색인에 있는 기본 add/sub/mul·abs/neg·shift를 구현한다. 작은 lane에서 순환하는 연산, 각 폭의 이동량 나머지와 최솟값 abs를 확인한다. |
| [ ] P65-02-h07 정수 비교·min/max·popcount | P65-02-h01·P65-02-f04 | `runtime/SimdIntegerOps`. Core §4.4.3 | signed/unsigned 비교와 min/max 및 바이트 popcount를 구현한다. 부호가 다른 lane의 결과와 비교 참이 해당 lane의 모든 비트 1인지 확인한다. |
| [ ] P65-02-h08 포화·평균·Q15 | P65-02-h06 | `runtime/SimdIntegerOps`. Core §4.4.3 | 포화 add/sub, unsigned 반올림 평균, Q15 반올림 곱 명령을 구현한다. signed/unsigned 한도, 홀수 합 평균, 두 Q15 최솟값의 곱을 확인한다. |
| [ ] P65-02-h09 확장·축소·확장 곱 | P65-02-h06 | `runtime/SimdIntegerOps`. Core §4.4.3 | saturating narrow, low/high extend·extmul을 구현한다. 벡터의 절반 선택, 두 입력의 연결 순서, 부호 확장과 포화 결과를 확인한다. |
| [ ] P65-02-h10 쌍 합계와 dot | P65-02-h06 | `runtime/SimdIntegerOps`. Core §4.4.3 | extadd_pairwise 및 dot을 구현한다. lane 쌍의 경계와 서로 다른 값의 signed 곱·합 순서를 확인한다. |
| [ ] P65-02-h11 float 산술·비교·반올림 | P65-02-h01·P65-02-f06 | `runtime/SimdFloatOps`. Core §4.4.3 | f32x4·f64x2 산술, 비교, 반올림, min/max와 pseudo min/max를 구현한다. 부호가 다른 0, NaN 위치와 입력 순서, pseudo 연산의 결과 차이를 확인한다. |
| [ ] P65-02-h12 벡터 숫자 변환 | P65-02-h11·P65-02-f07·P65-02-f08 | `runtime/SimdFloatOps`. Core §4.4.3 | signed/unsigned 변환, saturating trunc, demote/promote와 zero 결과 lane을 확인한다. NaN·무한대·높은 unsigned 값 및 사용하지 않는 lane의 0을 검사한다. |
| [ ] P65-02-h13 SIMD opcode 대조 | P65-02-h01~h12 | `wasm/src/test/`, Core §A.8 | 고정 표의 각 SIMD opcode를 구현 위치와 실행 시험에 매핑한다. 누락된 opcode 및 고정 판본 밖 opcode의 구분을 기록한다. 잘못된 opcode가 다른 동작을 실행하는 사례가 없어야 한다. |

### 인스턴스화와 시작·내보내기

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-02-i01 가져오기 확인 | P65-02-d12·P65-02-e06·P65-02-g01·P65-02-g05 | `runtime/ModuleLinker`. Core §3.2.8·4.5.1·4.5.4 | 이름으로 네 종류의 외부 자원을 찾고 타입을 대조한다. 누락·함수 시그니처 불일치·가변성 불일치를 연결 실패로 구별한다. limits의 최소·최대 매칭을 가져오기 선언과 제공 자원 양방향으로 대조한다. |
| [ ] P65-02-i02 정의 할당과 전역 초기화 | P65-02-i01 | `runtime/Instantiation`. Core §4.5.3–4 | 정의 자원의 저장소 주소를 만들고 제한된 상수 식으로 글로벌을 초기화한다. 같은 모듈의 두 인스턴스가 자체 메모리·글로벌을 공유하지 않고 가져온 자원은 원래 주소를 보존한다. |
| [ ] P65-02-i03 활성 데이터·요소 적용 | P65-02-i02·P65-02-g04·P65-02-g07 | `runtime/Instantiation`. Core §4.5.4 | 활성 세그먼트의 초기화, 수동·선언 세그먼트의 처리 및 적용 순서를 구현한다. 가져온 자원에 정상 초기화, 범위가 맞지 않는 활성 세그먼트의 트랩, 적용이 끝나기 전에 만들어진 관찰 가능한 효과의 규격상 범위를 확인한다. |
| [ ] P65-02-i04 시작 실행과 내보내기 | P65-02-i03·P65-02-e05 | `runtime/Instantiation`, `runtime/ModuleInstance`. Core §4.5.4–5 | 초기화 뒤 시작 함수를 실행하고 성공 시 네 종류의 내보내기를 반환한다. 시작 함수가 초기화된 값을 읽는 정상 입력, 시작 트랩, 같은 자원의 두 내보내기 이름과 두 인스턴스 수명을 확인한다. |
| [ ] P65-02-i05 최소 Core 왕복 | P65-02-i04·P65-02-f01·P65-02-g08 | `wasm/src/test/`. Core §§3–5 | 작은 실제 바이트 모듈을 읽고 검증·인스턴스화·호출해 42를 반환한다. 동일 흐름에서 해석 실패·검증 실패·연결 실패·실행 트랩의 입력을 하나씩 검증한다. |

### 공식 Core 시험 실행기

공식 `.wast`의 시험 가능한 항목을 실행한다. 웹 제품은 바이너리 모듈을 입력으로 받으므로 텍스트 시험 입력의 변환은 `tools/wasmtest`에 둔다. 도구와 시험도 Java 6 및 저장소 도구 규칙을 따른다.

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-02-j01 자료 선택과 도구 뼈대 | P65-01-b01·P65-01-b02 | `tools/wasmtest/`, 도구용 AGENTS·README·sh·bat | 고정해 둔 파일 경로·SHA와 적용 범위를 도구 입력으로 사용한다. 표준 Java 6으로 컴파일하고 입력 없음·해시 불일치·정상 목록의 종료 코드를 검증한다. |
| [ ] P65-02-j02 텍스트 토큰화·인용 바이트 | P65-02-j01 | `tools/wasmtest/src/`. Core §6.2–3 | 괄호·키워드·숫자·이름, 중첩 주석과 문자열 이스케이프를 읽는다. `module binary`의 인용 바이트를 그대로 추출하고 잘린 주석·잘못된 이스케이프에 위치를 보고한다. |
| [ ] P65-02-j03 숫자·타입·인덱스 텍스트 | P65-02-j02·P65-02-b02 | `tools/wasmtest/src/`. Core §6.3–4·6.6.1 | NaN 페이로드·16진 float·정수, 함수 타입과 이름/숫자 인덱스를 시험 모델로 바꾼다. 음수 0·다중 결과·정의 전 이름 참조와 미정의 이름을 확인한다. |
| [ ] P65-02-j04a 함수·가져오기·내보내기 필드 | P65-02-j03·P65-02-c09 | `tools/wasmtest/src/`. Core §6.6 | 함수 타입 사용과 인수·locals, import/export와 start 필드를 변환한다. 같은 함수의 인라인 import/export와 일반 선언, 모듈에서 가져오기가 이름과 숫자 인덱스에 미치는 영향을 확인한다. |
| [ ] P65-02-j04b 메모리·테이블·세그먼트 필드 | P65-02-j03·P65-02-c09 | `tools/wasmtest/src/`. Core §6.6 | memory/table/global과 elem/data를 변환한다. 암시적·명시적 인덱스의 활성 세그먼트, 수동 세그먼트, 인라인 초기화 축약형/완전형의 결과를 대조한다. |
| [ ] P65-02-j04c 인용 모듈과 binary 입력 | P65-02-j02·P65-02-j04a·P65-02-j04b | `tools/wasmtest/src/`, 고정 Core `.wast` 스크립트 문법 | `module quote`의 문자열 조합과 재파싱, `module binary`의 원본 바이트 인계를 각각 확인한다. 잘린 인용 모듈과 잘못된 binary가 예상한 오류 단계에 도달하게 한다. |
| [ ] P65-02-j05a 평면 명령과 즉시값 | P65-02-j03·P65-02-c05 | `tools/wasmtest/src/`. Core §6.5 | 숫자·참조·메모리·SIMD 명령의 평면 표기와 각 즉시값을 읽는다. 오프셋·정렬 기본값, 16바이트 마스크, 잘못된 lane 토큰과 모르는 opcode를 대조한다. |
| [ ] P65-02-j05b 접힌 식과 레이블 | P65-02-j05a | `tools/wasmtest/src/`. Core §6.5 | 함수 몸체의 folded 명령, `if`의 `then/else`, 이름 있는 레이블과 깊이 계산을 표준 순서로 확장한다. 같은 중첩 스칼라·SIMD 식의 평면/접힌 입력에서 값·명령 순서를 비교한다. |
| [ ] P65-02-j06 스크립트 모듈과 액션 | P65-02-j04c·P65-02-j05b·P65-02-i05 | `tools/wasmtest/src/`, 고정 Core `test/core` | `module`·`register`·`invoke`·`get`과 모듈별 상태를 관리한다. 등록 이름으로 가져오기를 연결하고 같은 파일 안의 여러 모듈을 구분한다. |
| [ ] P65-02-j07a 정상 결과 대조 | P65-02-j06 | `tools/wasmtest/src/`, 고정 Core `test/core` | `assert_return`에서 결과 개수·값 타입·정수/참조 동일성·float 비트와 정규/산술 NaN을 검사한다. 다중 결과 하나가 어긋나거나 벡터의 한 lane이 다르면 실패다. |
| [ ] P65-02-j07b 오류 단계 대조 | P65-02-j06·P65-02-e07 | `tools/wasmtest/src/`, 고정 Core `test/core` | `assert_malformed`·`assert_invalid`·`assert_unlinkable`·`assert_trap`·`assert_exhaustion` 등 적용 명령을 판정한다. 잘못된 단계에서 오류를 발생시킨 입력과 누락 명령은 실패로 센다. |
| [ ] P65-02-j08 고정 Core 회귀 | P65-02-e04·P65-02-e07·P65-02-f01~f08·P65-02-g01~g08·P65-02-h13·P65-02-i05·P65-02-j07a·P65-02-j07b | `tools/wasmtest/`, `docs/progress/webassembly.md` | JRE 6에서 공식 Core 파일을 실행해 파일·사례별 통과·실패·판본 외 범위를 남긴다. 모듈 코드의 미구현과 실행기의 미지원도 구별한다. 적용 사례가 모두 확인되어야 P65-02를 완료한다. |

## P65-03. JavaScript와 Web API

JS 바인딩은 `wasm/…/js`에, realm·바이트 버퍼의 공용 확장점은 `engine`에, Fetch·정책·메시지 연동은 `browser`에 둔다. P65-03-f05 전에는 시험용 호스트에서 해당 realm에 실제 시험 대상 바인딩을 설치한다. 제품 전역을 활성화한 뒤 같은 검사를 다시 실행한다.

### realm, 값, 바이트 입력

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-03-a01 per-realm 기본 객체 | P65-01-b03·P65-02-e01 | `wasm/js/WasmNamespace`, `engine/…/js/JsRealm`. JS §4–5 | namespace 및 내장 생성자·메서드의 프로토타입, 이름·길이·프로퍼티 기술자를 시험 경로에 설치한다. 같은 realm의 반복 조회와 별도 realm의 생성자·프로토타입 분리를 확인한다. |
| [ ] P65-03-a02 Store와 객체 캐시 | P65-03-a01 | `wasm/js/WasmAgent`, `JsRealm`. JS §4.1–2 | agent의 Store와 함수·메모리·테이블·글로벌 래퍼 캐시 경계를 정한다. 같은 자원의 반복 내보내기는 같은 래퍼를 반환하며 별개의 agent가 Store 주소나 래퍼를 공유하지 않는지 확인한다. |
| [ ] P65-03-a03 Number·BigInt 변환 | P65-03-a01·P65-02-f08 | `wasm/js/WasmValueConversions`, 엔진 Number·BigInt 연산. JS §5.6 | i32의 JS 숫자 강제 변환, i64의 BigInt 계약, f32 반올림과 f64·NaN·−0 변환을 구현한다. i64에 Number를 넘기는 실패, 64비트 경계를 넘는 BigInt, −0의 관찰 결과를 확인한다. |
| [ ] P65-03-a04 참조 변환 | P65-03-a02·P65-02-g05 | `wasm/js/WasmValueConversions`. JS §5.6 | externref의 null·undefined·객체 동일성과 funcref로 허용되는 래퍼를 구현한다. 내보낸 함수 및 null과 일반 JS 함수·원시값이 입력됐을 때 각 대상 타입의 결과를 대조한다. |
| [ ] P65-03-a05 BufferSource 사본 | P65-03-a01 | `wasm/js/WasmBufferSource`, `engine/…/js/builtins/typed`. JS §5 | ArrayBuffer, TypedArray, DataView에서 실제 시작 위치와 길이만 복사한다. 큰 배열의 내부 뷰, 길이 0, 분리된 버퍼, 잘못된 객체, 사본을 만든 뒤의 원본 변경을 확인한다. |
| [ ] P65-03-a06 오류 매핑 | P65-03-a01·P65-02-i05 | `wasm/js/WasmErrors`, `engine/…/js/builtins/ErrorBuiltins`. JS §5.7·6 | CompileError, LinkError, RuntimeError, Web IDL TypeError·RangeError를 발생 단계에 연결한다. 네이티브 오류 프로토타입, 현재 realm의 `instanceof`, 호스트에서 던진 원래 값을 그대로 전파하는지를 확인한다. |

### Module과 Instance

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-03-b01 validate | P65-03-a05·P65-03-a06·P65-02-d12 | `wasm/js/WasmNamespace`. JS §5 | 입력 사본의 해석·검증 결과를 Boolean으로 반환한다. 정상 true, 바이트가 잘렸거나 타입이 잘못된 입력 false, BufferSource 계약 오류는 TypeError로 구분하며 시작 함수를 실행하지 않는다. |
| [ ] P65-03-b02 동기 Module 생성 | P65-03-b01 | `wasm/js/WasmModuleObject`. JS §5.1 | `new WebAssembly.Module`, 내부 바이트 사본과 검증 결과를 구성한다. 잘못된 바이트는 CompileError, `new` 없이 호출하면 TypeError, 이후 원본 바이트를 바꿔도 만들어진 모듈이 변하지 않는지 확인한다. |
| [ ] P65-03-b03 Module 메타데이터 | P65-03-b02 | `wasm/js/WasmModuleObject`. JS §5.1 | `imports`·`exports`의 순서와 종류, `customSections`의 같은 이름 여러 개와 각 payload 사본을 반환한다. 빈 결과, 중복 custom 이름, 반환 버퍼를 바꾼 뒤 다시 조회하는 사례를 확인한다. |
| [ ] P65-03-b04 import 속성 먼저 읽기 | P65-03-a02~a04·P65-03-a06·P65-03-b02·P65-02-i01 | `wasm/js/WasmImports`. JS §5의 `read the imports` | 이름별 JS 속성을 규격 순서로 읽고 네 자원 타입의 래퍼를 Core에 넘긴다. getter 기록을 통해 접근 순서와 예외 전파를 확인한다. import 객체가 없을 때와 타입·한도가 맞지 않을 때의 오류 종류를 대조한다. |
| [ ] P65-03-b05 동기 Instance·exports | P65-03-b04·P65-02-i04 | `wasm/js/WasmInstanceObject`. JS §5.2 | Module을 링크·인스턴스화하고 exports 객체를 한 번 만든다. 프로토타입·프로퍼티 판정, 저장소 주소가 같은 내보내기의 동일성, 시작 함수 트랩 시 실패와 정상 호출의 결과를 확인한다. |
| [ ] P65-03-b06 compile Promise | P65-03-b02 | `wasm/js/WasmNamespace`, `engine/…/js/builtins/meta/PromiseJobs`. JS §5 | `WebAssembly.compile`의 입력 사본 생성과 비동기 결과 전달을 연결한다. 합법 모듈 resolve, 잘못된 바이트 CompileError reject, 타입 오류 및 호출 직후 원본 변경과 Promise 콜백 순서를 확인한다. |
| [ ] P65-03-b07 instantiate 오버로드 | P65-03-b05·P65-03-b06 | `wasm/js/WasmNamespace`. JS §5 | Module 입력은 Instance, 바이트 입력은 module과 instance를 가진 결과를 resolve한다. import 연결 실패·시작 트랩·잘못된 입력의 reject와 속성 접근 순서를 확인한다. |

### JavaScript 자원과 호출

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-03-c01 Memory 생성·고정 버퍼 공유 | P65-03-a02·P65-02-g02 | `wasm/js/WasmMemoryObject`, `engine/…/js/builtins/typed/ArrayBufferObject`. JS §5.3 | initial·maximum과 `buffer`의 현재 자원 뷰를 연결한다. JS TypedArray 쓰기를 Core가 읽고 Core 쓰기를 JS가 읽으며 같은 버퍼를 반복 조회한다. 잘못된 크기와 JS의 임의 분리 시도를 확인한다. |
| [ ] P65-03-c02 Memory.grow·고정 버퍼 교체 | P65-03-c01·P65-02-g01 | `wasm/js/WasmMemoryObject`. JS §5.3 | 성공한 JS `grow`와 Wasm의 `memory.grow`가 같은 래퍼의 buffer를 갱신한다. 0페이지 증가와 양수 증가 후 고정 뷰 분리, 이전 페이지 수, 한도 초과 시 JS RangeError·Core −1 및 이전 버퍼 유지 결과를 확인한다. |
| [ ] P65-03-c03 고정↔가변 버퍼 전환 | P65-03-c02 | `wasm/js/WasmMemoryObject`, `ArrayBufferObject`. JS §5.3 | `toFixedLengthBuffer`·`toResizableBuffer` 변환과 버퍼 캐시를 구현한다. 같은 모드 반복 호출은 동일성을 유지하고 모드를 바꾸면 이전 버퍼를 분리하며 저장 데이터가 보존되는지 확인한다. |
| [ ] P65-03-c04 가변 버퍼 resize | P65-03-c03 | `ArrayBufferLib`, `WasmMemoryObject`. JS §5.3 | Wasm용 detach key가 달린 가변 버퍼의 resize를 실제 페이지 증가에 연결한다. 64KiB 배수의 증가, 축소·배수 위반·최대 바이트 초과, 길이 추적 뷰와 고정 길이 뷰의 동작을 확인한다. |
| [ ] P65-03-c05 Table 생성·접근 | P65-03-a04·P65-02-g05 | `wasm/js/WasmTableObject`. JS §5.4 | 요소 타입·initial·maximum, `length/get/set`과 기본 참조 값을 연결한다. funcref/externref의 허용 값, 범위 밖 인덱스, 같은 Store를 보는 두 인스턴스를 확인한다. |
| [ ] P65-03-c06 Table.grow | P65-03-c05 | `wasm/js/WasmTableObject`. JS §5.4 | 전환한 참조로 새 항목을 채우며 이전 길이를 반환한다. grow(0), 정상 증가, 최대와 잘못된 참조 입력에서 오류 종류 및 기존 항목·길이 보존을 확인한다. |
| [ ] P65-03-c07 Global | P65-03-a03·P65-03-a04·P65-02-e02 | `wasm/js/WasmGlobalObject`. JS §5.5 | 타입·mutable·초기값, `value`/setter와 `valueOf`를 연결한다. 가변 글로벌의 JS↔Wasm 쓰기, 불변 쓰기의 TypeError, i64의 BigInt·참조 동일성을 확인한다. |
| [ ] P65-03-c08 JS에서 Wasm 호출 | P65-03-a03·P65-03-a04·P65-03-b05·P65-02-e05 | `wasm/js/WasmExportedFunction`. JS §5.6 | 내보낸 함수의 JS 호출과 인수·결과 변환을 연결한다. 빠진 인수, 늘어난 인수, 결과 없음·하나·여러 개, 잘못된 인수의 TypeError, Core 트랩의 RuntimeError를 검사한다. |
| [ ] P65-03-c09 Wasm에서 JS 호출 | P65-03-a03·P65-03-a04·P65-03-b04·P65-02-e06 | `wasm/js/WasmImportedFunction`. JS §5·5.6 | JS 가져오기 함수 호출과 반환값을 Wasm 스택으로 돌린다. 단일 결과와 다중 결과 iterable, 잘못된 개수, throw 값의 동일성, JS 콜백의 Wasm 재진입과 복귀를 확인한다. |

### Web 통합

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-03-d01 Wasm 컴파일 정책 | P65-01-b04·P65-03-b06 | `browser/…/net/ContentSecurityPolicy`, Window·Worker 어댑터. [CSP Level 3 §4.5.1](https://www.w3.org/TR/2026/WD-CSP3-20260306/#can-compile-wasm-bytes) | 바이트 컴파일 진입점의 정책을 realm에 연결한다. `script-src`와 `default-src` 대체, `wasm-unsafe-eval`·`unsafe-eval`의 허용 범위, `wasm-eval` 위반 보고, 차단의 CompileError와 보고 전용의 계속 실행을 검사한다. |
| [ ] P65-03-d02 스트리밍 응답 선검사 | P65-03-b06·P65-01-b04 | `browser/…/js/host/web/FetchApi`, Wasm 스트리밍 어댑터. Web §2 | Response 또는 Promise<Response>를 받고 MIME·응답 가시성과 HTTP 상태를 검사한다. 대소문자 차이와 주위 공백은 허용하고, 누락·다른 MIME·세미콜론만 붙인 MIME·파라미터·opaque·404는 TypeError로 거부한다. |
| [ ] P65-03-d03 본문 소비와 compileStreaming | P65-03-d01·P65-03-d02 | `FetchApi`, `wasm/js/WasmNamespace`. Web §2 | 본문을 한 번 소비해 사본을 컴파일 경로로 넘긴다. 정상 응답, 읽은 본문의 재사용, 중단 및 잘린 바이너리를 대조한다. 본문 오류가 컴파일 오류로 바뀌지 않고, 정상적으로 받은 잘못된 Wasm 바이트는 CompileError가 된다. |
| [ ] P65-03-d04 instantiateStreaming 및 폐기 | P65-03-b07·P65-03-d03 | Window·Worker 스트리밍 어댑터, `PageRuntime`, `WorkerScope`. Web §2 | 스트림에서 Module과 Instance를 반환한다. Window·Worker의 실제 HTTP 입력과 import 속성 접근 시점을 확인한다. 본문 지연 중 페이지 이동 또는 Worker 종료 뒤 폐기된 realm에 완료 작업이 실행되지 않는지 확인한다. |
| [ ] P65-03-d05 Module 직렬화 | P65-03-b02·P65-03-a02 | `browser/…/js/host/structured/StructuredClone`, Wasm 모듈 어댑터. Web §3 | Module의 보관 바이트와 agent cluster를 직렬화하고 대상 realm에서 모듈을 구성한다. 같은 cluster의 Window↔Worker 메시지와 `structuredClone`에서 모듈의 내보내기가 실행되는지 확인한다. |
| [ ] P65-03-d06 직렬화 금지 경계 | P65-03-d05 | `StructuredClone`, IndexedDB의 `CloneStorageFormat`. Web §3 | 저장소용 Module 복제, 서로 다른 agent cluster의 수신, Module을 transfer 목록에 넣는 경우를 검사한다. 각각 DataCloneError이며 Instance·함수가 Module처럼 복제되지 않는지 확인한다. |

### JS·웹 적합성과 제품 노출

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-03-f01 IDL과 오류 행 대조 | P65-03-a01~a06·P65-03-b01~b07·P65-03-c01~c09 | `wasm/src/test/`. JS §5–7·IDL Index | namespace와 Module·Instance·Memory·Table·Global·오류 객체의 정적/인스턴스 메서드, 브랜드 검사, 기술자와 오류 종류를 IDL에 대조한다. 스택·할당 한도 오류, 잘못된 수신자와 같은/다른 realm을 검증한다. |
| [ ] P65-03-f02 고정 JS API 시험 실행 | P65-01-b01·P65-03-f01·P65-02-j08 | 기존 엔진 JS 시험 실행기, 고정 WPT `wasm/jsapi` | 필요한 단언과 Promise 완료 조건을 제공하고, JRE 6에서 파일·사례별 통과·실패·판본 외 상태를 기록한다. 하니스 미지원이 시험 통과로 집계되지 않음을 확인한다. |
| [ ] P65-03-f03 고정 Web API 시험 실행 | P65-01-b01·P65-03-d01~d06 | 루프백 서버, 브라우저 통합 시험, 고정 WPT `wasm/webapi`·`wasm/serialization` | 실제 Window 및 Worker에서 MIME·CORS·상태·본문 소비와 모듈 복제를 실행한다. 테스트 서버 종료와 지연 요청 정리를 검사하고 파일·사례별 결과를 남긴다. |
| [ ] P65-03-f04a JS 컴파일 한도 | P65-03-b01·P65-03-b02·P65-03-b06·P65-02-d12 | `wasm/js/WasmNamespace`, 바이너리·검증기 한도. JS §7 | §7의 바이트·함수 몸체·섹션 개수·서명·locals 한도를 표와 테스트에 대응한다. 한도 초과의 CompileError 또는 `validate` 실패를 확인한다. 벡터 길이처럼 작은 입력으로 표현할 수 있는 오류를 사용하고, 실제 대용량 JVM이 필요한 경계는 따로 기록한다. |
| [ ] P65-03-f04b 실행 한도와 계약 | P65-02-e07·P65-03-c02·P65-03-c06·P65-03-f04a | 실행 자원 한도, `docs/API_CONTRACT.md`·`docs/FEATURE_MATRIX.md`. JS §6–7·Web §6 | 모듈 컴파일 상한·실행 자원 한도·Core의 grow 실패와 JS 래퍼 오류를 구분한다. §7에 해당하는 실행 RuntimeError와 §5의 메서드 RangeError 적용 사례를 대조한다. 제품의 자원 제한과 실제 JRE 6에서 가능한 범위를 문서에 기록한다. |
| [ ] P65-03-f05 실제 공급자 등록 | P65-01-b05·P65-03-f02·P65-03-f03·P65-03-f04b | `wasm`의 선택 공급자, `engine`·`browser`의 기존 접점. JS §5·Web §2 | 준비된 공급자가 있을 때만 완전한 namespace를 설치한다. 실제 문서·Worker에서 모듈을 받아 실행하고, JAR를 빼면 `typeof WebAssembly`가 `undefined`이며 같은 페이지의 DOM·일반 JS가 정상 동작하는지 확인한다. |

## P65-04. 선택 배포와 최종 회귀

| 작업 | 선행 | 위치와 기준 | 구현 범위와 완료 시험 |
| --- | --- | --- | --- |
| [ ] P65-04-a01 Maven 선택 의존성 | P65-03-f05 | 부모 POM, `wasm/pom.xml`, 엔진·브라우저 조립 | 독립 엔진과 브라우저 합본 JAR에 선택 클래스를 합치지 않는다. 호스트에 선택 JAR를 추가한 구성의 실행과, 의존성을 빼고 실행하는 실제 제품 JAR의 시작을 둘 다 확인한다. |
| [ ] P65-04-a02 데스크톱 프로필 | P65-04-a01 | `desktopapp/pom.xml`, `app.xml`, `app-base.xml`, `dist.xml` | 선택 프로필에서만 `swingwebpanel-wasm.jar`를 배포에 포함한다. 기본 앱 JAR와 선택 JAR를 따로 확인하고, ZIP·tar.gz의 위치·고지·매니페스트와 선택 JAR 유무의 시작을 점검한다. |
| [ ] P65-04-b01 미디어와 조합 실행 | P65-04-a01 | `tools/mediamatrix` 또는 전용 Java 6 검사, P64의 제품 JAR | 이미지·오디오·비디오의 8개 조합과 Wasm JAR 유무를 교차해 16개를 각각 새 JVM에서 실행한다. Wasm 결과·전역 존재와 P64의 기본·선택 미디어 동작을 각 조합에서 확인한다. |
| [ ] P65-04-b02 데스크톱의 Wasm 페이지 | P65-04-a02 | 압축 해제 앱과 별도 프로필, 루프백 시험 페이지 | 실제 데스크톱 탭과 Worker에서 작은 Wasm 함수 결과를 확인한다. 같은 위치에서 선택 JAR만 뺀 뒤 전역이 사라지고 기존 페이지·미디어가 동작한다. 실행하지 못한 OS는 대체 확인과 구분해 기록한다. |
| [ ] P65-04-b03 HTML5test | P65-04-b01·P65-04-b02 | `tools/html5test`, `docs/progress/html5test.md` | 기준 스냅샷의 `native.webassembly`가 공급자 없는 구성에서 No, 활성 구성에서 Yes인지 확인한다. Yes가 나와도 독립 Wasm 실행 결과와 공식 적합성 시험 결과를 함께 기록한다. |
| [ ] P65-04-c01 전체 Maven 회귀 | P65-04-b01~b03 | 부모 reactor, P64 배포 및 Wasm 선택 프로필 | JDK·JRE 6에서 `clean install`을 실행하고 엔진·브라우저·선택 모듈·데스크톱 시험 개수와 실패·건너뜀 사유를 기록한다. 의도한 프로필의 기본/선택 아카이브도 다시 확인한다. |
| [ ] P65-04-c02 계약·배포와 완료 | P65-04-c01 | `AGENTS.md`, 기능 표·API 계약·README·배포 안내·진행 문서 | 검증한 판본, 설치 방법, API·형식 제한과 미확인 환경을 일치시킨다. P65-01~04의 적용 시험과 결과 경로를 확인한 뒤 상위 항목을 완료 처리한다. |
