# JavaScript 엔진 실행 성능 조사와 향상 계획 (P66)

2026-12-20 사용자 요청으로 작성했다. 요청은 "기능을 제거하지 않고 유지한 채로 자체 JavaScript 엔진의 처리 성능을 높일 방안을 확인하고, 추가 작업으로 가능하면 다음 작업으로 문서에 반영"하는 것이다.
이 문서는 조사 기록이다. 제품 코드는 바꾸지 않았다. 계획은 `AGENTS.md`의 P66이다.

결론은 다음과 같다.

- 성능 향상은 가능하다. 실제 게임 페이지에서 문서 스레드가 쓰는 CPU의 약 76%가 인터프리터이고, 그 안에 구조적으로 줄일 수 있는 비용이 크게 세 가지 있다.
  - 변수 이름을 실행할 때마다 해시 맵 사슬에서 찾는 비용(약 22%).
  - 형식화 배열 원소와 `length`를 문자열 키와 프로토타입 사슬로 읽는 비용(약 12.5%).
  - 함수 호출, 객체, 클로저를 만들 때마다 해시 맵과 보조 객체를 새로 만드는 비용.
- 어느 방안도 기능을 줄이지 않는다. 모두 스크립트가 관찰할 수 없는 내부 표현을 바꾸는 것이다.
- 방안은 위험이 낮은 순서로 P66-02(빠른 경로) → P66-03(변수 슬롯) → P66-04(객체 shape와 인라인 캐시) → P66-05(실행 트리 특수화)로 나눴다. P66-06과 P66-07은 측정한 뒤 채택 여부를 정한다.

## 1. 측정 환경과 방법

| 항목 | 내용 |
| --- | --- |
| PC | Windows 10 Pro, 논리 코어 12개 |
| JVM | JDK 6u45 64비트 Server VM(`C:\Program Files\Java\jdk1.6.0_45`), 기본 힙 |
| 제품 | 커밋 `a46512cf`의 Maven 산출물(2026-12-19 빌드). `engine/target/swingwebpanel-js.jar`, `browser/target/swingwebpanel.jar` |
| 벤치마크 | `js.embed.JsEngine`으로 스크립트를 한 번 평가하고 `run()`을 5회 예열한 뒤 7회 재서 중앙값을 썼다. 스크립트는 7절에 있다 |
| 실제 페이지 | `tools/netstormrun`으로 외부 샘플 `H:\Workspace\git\NetstormReborn\webpj\www`(리비전 `64822ead9`, 번들 6,165,823바이트)의 `index`를 120초 동안 열었다. 작업 시간 한도는 60초다 |
| 프로파일 | JDK 6의 `-agentlib:hprof=cpu=samples,interval=5`(깊이 1과 7). GC는 `-verbose:gc -Xloggc` |

벤치마크 실행기와 집계 스크립트는 저장소 밖 세션 임시 디렉터리에 두었고 저장소에 넣지 않았다. 재현 가능한 도구는 P66-01-a에서 만든다.
샘플 리비전이 2026-11-26 측정(`8fbc5c3d0`, `docs/progress/netstorm.md` 14절) 때와 달라 그때의 수치와 직접 비교할 수 없다.
hprof 표본은 5 ms 간격이고 호출 깊이를 제한했으므로 비율은 대략의 크기로만 읽는다.

## 2. 병목과 관련된 현재 구조

| 부분 | 현재 구현 | 비용이 생기는 곳 |
| --- | --- | --- |
| 실행 방식 | 범용 `ast.Node` 트리를 `interp.Expressions.evalNode`와 `Statements.execNode`의 `switch`로 직접 걷는다 | 노드마다 종류 분기와 제너레이터 상태 확인 |
| 변수 | `interp.Environment`마다 `HashMap<String, Binding>`. 식별자는 실행할 때마다 `Environment.lookup`이 바깥 환경으로 올라가며 `containsKey`로 찾고, 찾은 뒤 `get`으로 다시 조회한다 | 읽기·쓰기마다 해시 조회 2회 이상. 전역 이름은 모든 바깥 환경을 거친 뒤 전역 객체의 `hasProperty`와 `get`을 차례로 호출한다 |
| 대입·갱신·호출 대상 | `interp.Reference` 객체를 매번 만든다. 호출은 this 값을 받을 `JsValue[1]`도 만든다 | 임시 객체 할당 |
| 함수 호출 | `Interpreter.prepareCall`이 `Environment`와 `Ctx`를 만들고, 매개변수와 var 이름마다 `own`으로 찾은 뒤 `declare`로 `Binding`을 만들어 맵에 넣는다. `RealmExecution.enterScriptRecord`가 호출마다 `ThreadLocal` 세 개를 읽는다 | 인수 하나당 해시 삽입 1회와 조회 2회 |
| 블록과 `let` 반복문 | 렉시컬 선언이 있는 블록마다 `Environment`를 만든다. `for (let ...)`은 반복마다 `Statements.copyEnvironment`로 맵을 새로 만든다 | 반복마다 맵과 `Binding` 할당 |
| 객체 | `JsObject`마다 `LinkedHashMap<Object, Property>`. `[[Set]]`은 `getOwnProperty`(기술자 생성) → `PropertyDescriptor.valueOnly`(기술자 생성) → `validateAndApply`를 거친다 | 프로퍼티 쓰기 한 번에 해시 조회 3회와 기술자 2개 할당. 작은 객체도 맵, 표 배열, 항목마다 엔트리와 `Property`를 가진다 |
| 함수 객체 | `ScriptFunction` 생성 때 `getIntrinsic(문자열)` 조회, `ThreadLocal` 읽기, `length`와 `name` 프로퍼티 정의 | 클로저 하나에 맵 1개와 `Property` 2개, 기술자 2개 |
| 인덱스 접근 | `Expressions.getElement`와 `putElement`의 빠른 경로는 `JsArray`와 문자열뿐이다. 형식화 배열은 숫자 키를 십진 문자열로 바꾼 뒤 `TypedArrayObject`가 다시 숫자로 해석한다 | 원소 접근마다 문자열과 `Double` 할당 |
| 숫자 연산 | `applyBinary`가 연산마다 `Ops.toNumeric` 두 번과 BigInt 혼합 검사를 거친다. 결과가 -128~1023의 정수가 아니면 `JsNumber`를 새로 만든다 | 호출과 할당 |
| 문장 | `Statements.exec`가 문장마다 `ExecutionLimits.tick()`을 부르고, 값이 있는 식 문장은 `Completion`을 새로 만든다 | 함수 본문에서는 쓰이지 않는 완료 값 객체 |

이미 있는 최적화: 작은 정수 `JsNumber` 캐시, `JsArray`의 밀집 배열 빠른 경로, 안전 정수의 십진 변환 경로(P28-07-b1), yield가 없는 노드는 제너레이터 상태 없이 실행.

## 3. 측정 결과

### 3.1 실제 페이지 (Netstorm 번들, JRE 6u45)

| 항목 | 값 |
| --- | --- |
| `title` 상태 도달 | 11.8초 |
| `clickToStart` 도달 | 23.9초 |
| `mainMenu` 도달 | 30.7초. 프레임이 안정된 것은 34.7초부터 |
| 긴 구간 | 자산 적재 중 계측 표본 간격 8.0초, rAF 콜백 3.7초 한 번(`clickToStart` 직전)과 3.0초 두 번(메뉴 구성) |
| 메뉴 안정 구간 | 초당 rAF 29~31회, 콜백 합계 초당 434~448 ms(프레임당 약 14.6 ms), 콜백 최대 22~23 ms |
| 힙 | GC 직후 유지량 약 317 MB. 메뉴에서 약 1.25초마다 1 GB가량을 새로 할당한다 |
| GC | 35초 동안 young 51회 0.46초, full 2회 0.18초, 최대 정지 0.14초 |
| 콘솔 오류 | 없음. 종료 코드 0 |

GC 정지 시간은 전체의 2% 미만이라 지금 병목이 아니다. 다만 할당량이 초당 약 0.8 GB이고 유지량이 317 MB라서, 힙이 작은 JRE 6 환경에서는 메모리가 먼저 문제가 될 수 있다.

### 3.2 실제 페이지의 CPU 표본

전체 6,049개 표본 중 AWT 이벤트 루프 대기, 오디오 장치, sleep을 뺀 2,890개를 기준으로 한 비율이다.

| 구분 | 비율 | 설명 |
| --- | --- | --- |
| 스택에 `js.interp`가 있는 표본 | 75.8% | 인터프리터와 그것이 부른 코드 |
| 스택에 `Environment`의 조회·대입이 있는 표본 | 22.0% | 변수 이름 해석. `Environment.lookup` 자체가 18.9%이고 호출자의 87%가 식별자 읽기다 |
| 스택에 `TypedArrayObject`가 있는 표본 | 12.5% | 이 중 `JsObject.getPrototypeOf` 6.6%는 `TypedArrayObject.get`에서 프로토타입 사슬로 넘어간 이름 있는 프로퍼티 읽기(`length` 등)이고, `Long.getChars` 4.3%는 인덱스를 십진 문자열로 바꾸는 비용이다 |
| `Expressions.applyBinary` 자체 | 5.9% | 이항 연산 |
| `LinkedHashMap.get`(`JsObject.getOwnPropertySlot`) | 약 3.6% | 프로퍼티 표 조회 |
| `Statements.copyEnvironment` | 2.6% | `let` 반복문의 반복별 환경 복사 |
| `Interpreter.declareLexicals` | 1.8% | 블록 진입 때 렉시컬 선언 |
| `ClassRuntime.get` 계열 | 약 1.5% | private 이름 읽기 |
| 파서 | 0.9% | |
| 캔버스 바인딩 | 0.7% | |
| 레이아웃·렌더링·CSS | 0.3% | |

따라서 이 페이지의 시작 시간과 프레임 시간은 DOM이나 그리기가 아니라 엔진의 실행 속도가 정한다.

같은 표본에서 예약 실행기 스레드(`ScheduledThreadPoolExecutor`의 `DelayQueue.take`)에 속한 `System.nanoTime`, `Thread.currentThread`, CAS가 합쳐 약 8%를 차지했다. 문서 스레드가 아니고 엔진 밖이므로 P66의 대상이 아니다. 어느 실행기인지, 실제 CPU 사용인지 표본 채집의 영향인지는 확인하지 않았다.

### 3.3 종합 벤치마크 (중앙값, ms)

| 벤치마크 | 내용 | 자체 엔진 | 참고: JRE 6 내장 Rhino 1.6R2 |
| --- | --- | ---: | ---: |
| b01_fib | 재귀 호출 `fib(25)` | 40.2 | 222.9 |
| b02_loop_var | 지역 변수 정수 연산 100만 회 | 165.1 | 128.8 |
| b03_global | 전역 변수 읽기·쓰기 50만 회 | 84.7 | 384.1 |
| b04_prop | 객체 프로퍼티 읽기·쓰기 50만 회 | 98.1 | 100.1 |
| b05_array | 배열 채우기와 합산 | 90.4 | 76.9 |
| b06_method | 프로토타입 메서드와 `new` 20만 회 | 158.0 | 494.8 |
| b07_closure | 클로저 생성과 호출 20만 회 | 109.6 | 404.0 |
| b08_string | `charCodeAt` 20만 회 | 55.0 | 316.3 |
| b09_objalloc | 객체 리터럴 30만 개 | 112.4 | 134.0 |
| b10_calls | 인수 3개 함수 호출 50만 회 | 175.0 | 118.5 |
| e01_let_loop | `let` 반복문 100만 회 | 200.0 | - |
| e02_class_private | private 필드 메서드 30만 회 | 162.8 | - |
| e03_arrow_map | `map`/`filter`/`reduce` 화살표 함수 | 164.4 | - |
| e04_typed | `Uint8Array`와 `DataView` 20만 원소 | 115.7 | - |
| e05_optional_spread | 객체 spread, `?.`, `??` 20만 회 | 175.3 | - |
| e06_forof_destructure | `for-of`와 배열 구조 분해 10만 회 | 113.4 | - |
| e07_generator | 제너레이터 10만 회 재개 | 120.7 | - |
| e08_class_fields | 클래스 필드, `super` 10만 회 | 115.0 | - |

참고 열은 같은 JRE의 내장 엔진으로 ES5 문법 스크립트만 돌린 값이다. 저장소 밖에서 한 번 잰 것이며 제품, 시험, 도구는 다른 엔진을 호출하지 않는다(ARCHITECTURE 1.1).
자체 엔진은 10개 중 7개에서 같거나 빠르다. 느린 것은 지역 변수 반복(b02), 배열(b05), 인수 있는 호출(b10)이고 모두 변수와 호출 경로의 비용이다.

### 3.4 연산별 단위 비용

100만 회 반복의 중앙값(ms)이며 반복 한 번의 ns와 같다.

| 사례 | 값 | 빈 반복문 또는 기준 사례와의 차이 |
| --- | ---: | --- |
| 빈 `for (var i...)` | 52 | 기준. 비교 1회와 `i++` 1회 |
| 지역 변수 읽어 대입 `s = a` | 88 | +36 |
| 3단계, 6단계 바깥 함수의 변수 읽기 | 87, 90 | 중간 환경에 선언이 없으면 차이가 거의 없다 |
| 전역 변수, 내장 전역(`Math`) 읽기 | 96, 95 | 지역보다 +8 |
| 배열 원소 읽기 `a[i & 511]` | 152 | |
| `Uint8Array` 원소 읽기, 쓰기 | 176, 173 | 배열보다 +25 |
| `length` 읽기: 배열, `Uint8Array` | 102, 120 | |
| 프로퍼티 읽기, 쓰기 | 102, 132 | 쓰기가 +30 |
| 3단계 상속 메서드 읽기 | 120 | |
| 빈 함수 호출 | 122 | +70 |
| 인수 3개 호출 | 271 | 지역 대입 사례보다 +183. 인수 하나에 약 38 |
| 메서드 호출(인수 1개) | 232 | |
| 클로저 생성(함수식, 화살표) | 205, 205 | +153 |
| 블록 안 `let` 하나 | 149 | 지역 대입 사례보다 +61 |
| 빈 `for (let i...)` | 82 | +30. 반복별 환경 복사 |
| 실수 덧셈 `s = s + 1.5` | 100 | |
| `Math.floor(i / 3)` | 192 | |
| 객체 리터럴 `{a: i, b: 2}` | 242 | +190 |
| `new P(i)`(필드 1개) | 412 | +360 |
| `charCodeAt` | 205 | |
| private 필드 읽기 | 128 | |

기본 연산 프로파일(깊이 1)에서도 같은 결과가 나왔다. 지역 변수 반복(b02)은 `identifierValue` 27%, `evalReference` 13%, `Reference.putValue` 11%였고, 호출(b10)은 `identifierValue` 28%, `prepareCall` 14%, 프로퍼티(b04)는 `identifierValue` 40%였다.

### 3.5 확인했지만 병목이 아닌 것

- JIT가 컴파일하지 않는 거대 메서드는 없다. 핵심 클래스 13개의 메서드 323개 중 바이트코드가 가장 긴 것은 `Expressions.applyBinary` 1,057바이트이고 HotSpot의 한도 8,000바이트보다 훨씬 작다.
- `ExecutionLimits.tick()`과 `RealmExecution`은 실제 페이지 표본에 거의 나타나지 않았다(0%, 0.2%).
- 스코프 깊이 자체는 중간 환경에 선언이 없으면 비용이 작다. 비용은 선언이 많은 환경(번들의 모듈 스코프)을 지나는 조회와 조회 횟수에서 생긴다.

## 4. 향상 방안

모든 방안은 스크립트가 관찰하는 동작(값, 평가 순서, 오류 종류와 위치, 프로퍼티 순서와 속성, 실행 제한)을 바꾸지 않는다.

### 4.1 구조 변경 없는 빠른 경로 (P66-02)

| 방안 | 근거 | 지켜야 할 것 |
| --- | --- | --- |
| 정수 인덱스 접근을 문자열 키 없이 처리한다. `JsObject`에 인덱스 읽기·쓰기 진입점을 두고 기본 구현은 지금처럼 문자열 키로 넘긴다. `TypedArrayObject`, `ArgumentsObject`, `JsStringObject`가 재정의한다 | 형식화 배열 경로 12.5%, `Long.getChars` 4.3% | 프록시와 일반 객체는 지금과 같은 문자열 키를 받는다. 분리되거나 범위를 벗어난 버퍼, 가변 길이 버퍼의 결과가 같아야 한다 |
| 두 피연산자가 Number인 산술·비교·비트 연산을 먼저 처리한다 | `applyBinary` 5.9% | NaN, -0, 정수 변환, BigInt 혼합 오류 |
| 식별자와 멤버의 단순 대입·갱신·호출에서 `Reference`와 this 배열을 만들지 않는다 | b02에서 `evalReference`와 `Reference` 합계 약 30% | 제너레이터 재개 경로(`NodeState`)는 지금 방식을 유지한다. 대입에서 키 변환 순서(js-core 기록의 Chromium 방식)를 유지한다 |
| 함수 본문의 식 문장은 완료 값 객체를 만들지 않는다 | 문장마다 `Completion` 할당 | 스크립트, 모듈, eval의 완료 값은 그대로 계산한다 |
| 일반 객체의 자체 쓰기 가능 데이터 프로퍼티는 값만 바꾼다 | 쓰기가 읽기보다 +30 ns, 기술자 2개 할당 | 내부 메서드를 재정의한 이국적 객체(배열, 형식화 배열, 프록시, arguments, 모듈 네임스페이스, 호스트 객체)는 지금 경로를 쓴다 |
| 호출 진입 비용을 줄인다: `eval` 이름 비교를 파서가 미리 표시하고, 함수 프로토타입 내장 객체를 필드로 보관하며, 같은 realm과 같은 스크립트 레코드가 이미 활성이면 `ThreadLocal` 갱신을 건너뛴다 | 빈 호출 70 ns | 브라우저가 읽는 활성 스크립트와 incumbent 설정(P29-09-d3)이 같아야 한다 |

### 4.2 정적 스코프 해석과 슬롯 환경 (P66-03)

파싱 직후 한 번, 식별자마다 "몇 번째 바깥 스코프의 몇 번째 칸"인지 정한다. 환경은 이름 맵 대신 값 배열을 가진다.

- 근거: 실제 페이지에서 이름 해석 22%, 단순 반복문(b02)에서 변수 접근 경로 55~60%. 인수 하나당 38 ns, 블록 `let` 61 ns, 반복별 환경 30 ns도 같은 구조에서 나온다.
- 정적으로 정할 수 없는 경우는 지금의 이름 기반 경로를 그대로 쓴다: `with` 문 안, 느슨한 모드의 직접 `eval`이 있는 함수와 그 안쪽, 전역 객체의 프로퍼티인 전역 이름, 스크립트 사이에 공유되는 전역 렉시컬 선언.
- 지켜야 할 것: TDZ, `const` 대입 오류, 매개변수 식이 있을 때의 별도 var 환경, 매핑된 `arguments`, 블록 함수(부속서 B), 이름 있는 함수식의 자기 이름, catch 매개변수, 클래스 스코프와 private 환경, 모듈의 live binding, 제너레이터와 async의 재개.
- `let` 반복문은 반복 변수를 잡는 클로저나 직접 eval이 본문에 없으면 환경을 복사하지 않는다. 복사 여부는 클로저로만 관찰되므로 결과가 같다.
- AST는 여러 realm과 스레드가 공유할 수 있다(`ParsedScript`, `JsCompiledScript`). 그래서 해석 결과는 파싱 때 한 번 정해 그 뒤로 바꾸지 않고, 실행 중 바뀌는 캐시(전역 이름 캐시)는 realm 쪽 표에 둔다.

### 4.3 객체 shape와 인라인 캐시 (P66-04)

객체마다 가진 해시 맵을, 같은 모양의 객체가 공유하는 shape(키 → 칸 번호와 속성의 전이 트리)와 값 배열로 바꾼다. 프로퍼티가 많거나 삭제가 잦은 객체는 지금과 같은 사전 방식으로 전환한다.

- 근거: 객체 리터럴 190 ns, `new` 360 ns, 클로저 153 ns, 프로퍼티 쓰기 132 ns, 초당 약 0.8 GB 할당과 유지량 317 MB.
- 멤버 접근 자리마다 (shape → 칸) 캐시를 둔다. 프로토타입 사슬의 메서드와 내장 접근자(`TypedArray.prototype.length` 등)는 사슬이 바뀌면 무효가 되는 유효성 표시와 함께 캐시한다.
- 영향 범위: `JsObject`를 상속한 클래스는 엔진 40개, 브라우저 42개, wasm 5개다. `getOwnPropertySlot`을 재정의한 파일은 17개이고, `properties` 필드를 직접 만지는 파일은 `JsObject` 밖에 2개(`devtools.ConsoleValue`, `js.host.CrossOriginWindow`)다. 나머지는 내부 메서드만 쓰므로 공개 메서드의 계약을 유지하면 바꾸지 않아도 된다.
- 지켜야 할 것: 자체 키 순서(인덱스 오름차순, 문자열 생성 순서, 심볼 생성 순서), 속성(writable, enumerable, configurable), 접근자, `preventExtensions`와 freeze, `getOwnPropertySlot`이 돌려주는 `Property`의 계약, 구조화 복제와 개발자 도구의 조회.

### 4.4 실행 트리 특수화 (P66-05)

범용 `Node`의 `switch` 대신, 파싱 뒤 노드마다 종류와 정적 정보(슬롯, 연산자, 인수 개수)에 맞는 실행 객체를 만들어 가상 호출로 실행한다. JVM 바이트코드는 만들지 않는다.

- 근거: P66-03과 P66-04 뒤에 남는 비용은 노드 분기, 제너레이터 상태 확인, 인수 배열과 `Ctx` 할당일 것으로 본다. 다만 이것은 추정이다. 착수 전에 P66-04 뒤의 프로파일로 다시 판단한다.
- 제너레이터와 async 본문은 지금의 재방문 방식을 유지하고, yield와 await이 없는 함수부터 적용하는 것을 기본안으로 한다.

### 4.5 측정 뒤 결정할 후보 (P66-06, P66-07)

- 지연 파싱과 `Node` 축소: 2026-11-26 측정에서 그때의 번들(3,283,377자) 파싱이 1.2~1.7초, 파싱 전후 사용 힙 차이가 84~107 MB였다. 호출되지 않는 함수의 비율을 먼저 잰다. 조기 오류는 지금처럼 전체 소스에서 파싱 때 보고해야 한다.
- 문자열: 반복 `+=`의 복사 비용(rope), 한 글자 문자열 캐시. 실제 페이지에서 비중을 먼저 잰다.
- 숫자: 정수 캐시 범위, 지역 변수의 double 직접 보관.

## 5. 채택하지 않은 방안

| 방안 | 이유 |
| --- | --- |
| JavaScript를 JVM 바이트코드로 컴파일 | 클래스 파일 생성기와 검증, JRE 6·7의 PermGen 한도, 메서드 64 KB 한도, 클래스 로더 권한이 없는 환경의 대체 경로가 모두 필요하다. 인터프리터 개선의 효과를 확인한 뒤 사용자 결정으로 따로 검토한다 |
| 다른 엔진 사용 | 상단 요구사항과 ARCHITECTURE 1.1이 금지한다 |
| 실행 제한 확인(`tick`) 제거 또는 간격 확대 | 무한 반복 보호(P13-12)가 약해지고 표본에서 비용이 보이지 않았다 |
| 여러 스레드로 스크립트 실행 | 문서 스레드 하나가 DOM과 realm을 소유하는 구조(ARCHITECTURE 4절)와 맞지 않는다 |
| 기능을 끄는 설정(예: 제너레이터나 private 이름의 단순화) | 요청의 전제(기능 유지)에 어긋난다 |

## 6. 목표와 검증 규칙 (기본안)

P66-01에서 8절의 기준선을 만든 뒤 아래 목표를 확정했다(2026-12-20). 벤치마크의 판정 값은 JDK 6u45에서 `scripts/suite` 기하 평균의 3회 중앙값이고, 실제 페이지의 판정 값은 JRE 6u45 `index` 진입점의 가장 긴 콜백과 메뉴 안정 구간의 프레임당 스크립트 시간(3회 중앙값)이다. 상태 도달 시간에는 게임의 고정 대기와 자산 읽기가 들어 있어 참고 값으로만 기록한다.

| 시점 | 벤치마크(7절) 기하 평균 | 실제 페이지 |
| --- | --- | --- |
| P66-02와 P66-03 뒤 | 58.0 ms 이하(기준선 115.9 ms의 1/2) | 가장 긴 콜백 2,550 ms 이하, 프레임당 9.8 ms 이하(기준선 3,643 ms와 14.01 ms의 70%) |
| P66-04와 P66-05 뒤 | 38.6 ms 이하(1/3) | 가장 긴 콜백 1,822 ms 이하, 프레임당 7.0 ms 이하(50%). 수거 뒤 힙이 기준선 261 MB보다 늘지 않을 것 |

검증 규칙은 다음과 같다.

- 하위 항목마다 JDK 6u45에서 엔진과 브라우저 전체 회귀, wasm의 Core·WPT 시험, `tools/intlcheck`, `tools/netstormparse`, `tools/sourcecheck`가 항목 전과 같은 결과여야 한다.
- 최적화마다 realm 단위로 끌 수 있는 스위치를 두고, 엔진 시험을 켠 상태와 끈 상태로 모두 실행해 결과를 비교한다. 정적 전역 상태는 쓰지 않는다.
- 최적화 전후의 벤치마크와 실제 페이지 수치를 이 문서에 기록한다. 효과가 측정 오차 안이면 채택하지 않고 그 사실을 적는다.
- JRE 7u80과 8u202에서도 벤치마크를 실행해 더 느려지지 않는지 확인한다. 판정 기준은 JRE 6이다.

## 7. 벤치마크 스크립트

각 파일은 `run()`을 정의한다. 종합 벤치마크는 다음과 같다.

```js
// b01_fib
function fib(n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
function run() { return fib(25); }
// b02_loop_var
function run() { var s = 0; for (var i = 0; i < 1000000; i++) { s = (s + i * 2) | 0; } return s; }
// b03_global
var G = 0; var K = 3;
function run() { G = 0; for (var i = 0; i < 500000; i++) { G = G + K; } return G; }
// b04_prop
function run() { var o = { x: 1, y: 2, z: 3 }; for (var i = 0; i < 500000; i++) { o.x = o.y + o.z + i; } return o.x; }
// b05_array
function run() { var a = []; var n = 100000; for (var i = 0; i < n; i++) { a[i] = i; } var s = 0; for (var k = 0; k < 5; k++) { for (var j = 0; j < n; j++) { s += a[j]; } } return s; }
// b06_method
function Vec(x, y) { this.x = x; this.y = y; }
Vec.prototype.add = function (o) { return new Vec(this.x + o.x, this.y + o.y); };
function run() { var v = new Vec(0, 0); var d = new Vec(1, 2); for (var i = 0; i < 200000; i++) { v = v.add(d); } return v.x + v.y; }
// b07_closure
function make(k) { return function (x) { return x + k; }; }
function run() { var s = 0; for (var i = 0; i < 200000; i++) { var f = make(i); s += f(1); } return s; }
// b08_string
function run() { var parts = []; for (var i = 0; i < 2000; i++) { parts.push(String.fromCharCode(65 + (i % 26))); } var s = parts.join(''); var h = 0; for (var k = 0; k < 100; k++) { for (var j = 0; j < s.length; j++) { h = (h * 31 + s.charCodeAt(j)) | 0; } } return h; }
// b09_objalloc
function run() { var s = 0; for (var i = 0; i < 300000; i++) { var o = { a: i, b: i + 1, c: null }; s += o.a + o.b; } return s; }
// b10_calls
function add3(a, b, c) { return a + b + c; }
function run() { var s = 0; for (var i = 0; i < 500000; i++) { s = add3(s, i, 1) | 0; } return s; }
// e01_let_loop
function run() { let s = 0; for (let i = 0; i < 1000000; i++) { s = (s + i * 2) | 0; } return s; }
// e02_class_private
class P { #x = 0; #y = 1; step(d) { this.#x = this.#x + this.#y + d; return this.#x; } get x() { return this.#x; } }
function run() { const p = new P(); let s = 0; for (let i = 0; i < 300000; i++) { s = (s + p.step(i)) | 0; } return s + p.x; }
// e03_arrow_map
function run() { const a = []; for (let i = 0; i < 100000; i++) a.push(i); let s = 0; for (let k = 0; k < 3; k++) { s += a.map(x => x * 2).filter(x => x % 3 === 0).reduce((p, c) => p + c, 0); } return s; }
// e04_typed
function run() { const n = 200000; const u = new Uint8Array(n); for (let i = 0; i < n; i++) u[i] = i & 255; const dv = new DataView(u.buffer); let s = 0; for (let i = 0; i + 4 <= n; i += 4) { s = (s + dv.getUint32(i, true)) | 0; } for (let i = 0; i < n; i++) s = (s + u[i]) | 0; return s; }
// e05_optional_spread
function run() { let s = 0; const base = { a: 1, b: { c: 2 } }; for (let i = 0; i < 200000; i++) { const o = { ...base, i }; s += (o?.b?.c ?? 0) + (o.missing?.x ?? 1) + o.i; } return s; }
// e06_forof_destructure
function run() { const pairs = []; for (let i = 0; i < 100000; i++) pairs.push([i, i + 1]); let s = 0; for (const [a, b] of pairs) { s += a + b; } return s; }
// e07_generator
function* gen(n) { for (let i = 0; i < n; i++) { yield i; } }
function run() { let s = 0; for (const v of gen(100000)) { s += v; } return s; }
// e08_class_fields
class A { x = 1; y = 2; constructor(k) { this.k = k; } sum() { return this.x + this.y + this.k; } }
class B extends A { z = 3; constructor(k) { super(k); } sum() { return super.sum() + this.z; } }
function run() { let s = 0; for (let i = 0; i < 100000; i++) { s += new B(i).sum(); } return s; }
```

단위 비용 사례(3.4절)는 모두 `for (var i = 0; i < 1000000; i++) { 본문 }` 형태이고 본문만 다르다.
본문은 표의 순서대로 다음과 같다: 빈 본문, `s = a`, 3·6겹 즉시 실행 함수 안의 `s = a`, `s = GA`(전역 var), `s = Math`, `s = a[i & 1023 & 511]`, `s = u[i & 511]`, `u[i & 511] = i`, `s = a.length`(배열과 `Uint8Array`), `s = o.y`, `o.y = i`, `s = o.m`(3단계 상속), `f()`, `s = f(i, 2, 3)`, `s = o.m(i)`, `f = function () { return i; }`, `f = () => i`, `let t = i; s = t`, 빈 `for (let ...)`, `s = s + 1.5`, `s = Math.floor(i / 3)`, `o = { a: i, b: 2 }`, `o = new P(i)`, `s = t.charCodeAt(i % 26)`, `s = this.#v`.

## 8. P66-01 기준선 (2026-12-20)

제품은 P66-01-c의 스위치를 넣은 작업 트리의 Maven 산출물이다. 이 시점의 스위치는 어떤 동작도 바꾸지 않는다. 다른 측정이나 빌드와 겹치지 않게 차례로 실행했다.

### 8.1 벤치마크 (`tools/jsbench`)

`tools/jsbench/run.sh`를 JRE마다 3회 실행했다. 묶음마다 새 JVM이고 예열 5회, 측정 7회다. 표의 값은 3회 실행의 중앙값(ms)이고 기하 평균의 괄호는 3회의 최소~최대다. 46개 모두 결과가 기대값과 같았다.

| 묶음 기하 평균 | JDK 6u45 | JDK 7u80 | JDK 8u202 |
| --- | ---: | ---: | ---: |
| `suite`(18개) | 115.9 (115.1~116.8) | 116.5 (115.0~117.4) | 105.8 (105.1~108.2) |
| `micro`(28개) | 136.5 (136.4~136.7) | 141.5 (139.7~142.6) | 134.2 (130.1~134.8) |

| 종합 | 6u45 | 7u80 | 8u202 | 종합 | 6u45 | 7u80 | 8u202 |
| --- | ---: | ---: | ---: | --- | ---: | ---: | ---: |
| b01_fib | 42.0 | 48.0 | 41.3 | b10_calls | 172.4 | 194.8 | 183.9 |
| b02_loop_var | 159.4 | 189.9 | 167.5 | e01_let_loop | 192.4 | 241.1 | 223.3 |
| b03_global | 79.9 | 79.1 | 65.7 | e02_class_private | 161.6 | 173.6 | 170.3 |
| b04_prop | 98.1 | 97.4 | 82.5 | e03_arrow_map | 158.7 | 174.3 | 149.3 |
| b05_array | 92.3 | 83.3 | 77.3 | e04_typed | 117.1 | 129.3 | 128.1 |
| b06_method | 153.0 | 139.3 | 120.8 | e05_optional_spread | 178.3 | 173.0 | 147.7 |
| b07_closure | 106.6 | 100.3 | 91.0 | e06_forof_destructure | 118.5 | 103.4 | 98.6 |
| b08_string | 55.0 | 59.2 | 59.0 | e07_generator | 125.0 | 107.0 | 107.4 |
| b09_objalloc | 111.5 | 90.3 | 84.7 | e08_class_fields | 114.1 | 93.9 | 86.9 |

| 단위 비용 | 6u45 | 7u80 | 8u202 | 단위 비용 | 6u45 | 7u80 | 8u202 |
| --- | ---: | ---: | ---: | --- | ---: | ---: | ---: |
| m01_empty_loop | 52.3 | 55.4 | 49.3 | m15_call_empty | 123.6 | 134.3 | 111.1 |
| m02_local_read | 88.8 | 89.9 | 84.8 | m16_call_3args | 272.1 | 298.1 | 258.7 |
| m03_depth3_read | 88.3 | 88.6 | 88.6 | m17_method_call | 232.4 | 248.5 | 233.8 |
| m04_depth6_read | 91.4 | 91.6 | 92.3 | m18_closure_create | 212.4 | 178.2 | 161.1 |
| m05_global_read | 96.1 | 96.5 | 94.0 | m19_arrow_create | 212.7 | 171.1 | 161.6 |
| m06_builtin_global | 96.2 | 97.2 | 95.2 | m20_let_block | 146.3 | 169.8 | 155.7 |
| m07_array_read | 149.5 | 219.7 | 220.5 | m21_let_loop_empty | 82.7 | 101.4 | 89.7 |
| m08_typed_read | 174.1 | 207.7 | 199.1 | m22_add_numbers | 100.4 | 101.6 | 100.5 |
| m09_typed_write | 163.5 | 220.4 | 228.7 | m23_this_field | 103.8 | 98.0 | 92.4 |
| m10_typed_length | 124.0 | 128.8 | 122.7 | m24_math_call | 191.0 | 196.0 | 202.0 |
| m11_array_length | 107.6 | 104.0 | 100.6 | m25_obj_literal | 234.6 | 183.7 | 160.9 |
| m12_prop_read | 104.5 | 105.1 | 103.9 | m26_new_object | 395.4 | 335.7 | 309.8 |
| m13_prop_write | 128.6 | 133.9 | 127.3 | m27_string_index | 190.2 | 196.9 | 198.4 |
| m14_proto_method_read | 117.0 | 115.5 | 115.5 | m28_private_read | 119.8 | 125.1 | 111.8 |

같은 JVM에서 `suite` 뒤에 `micro`를 이어 실행하면 `micro`의 기하 평균이 136.5에서 158.3으로 커졌다. 앞 스크립트가 남긴 JIT 상태 때문이며, 그래서 도구는 묶음마다 새 JVM을 쓴다. 실제 페이지에서는 여러 코드가 같은 실행 경로를 함께 쓰므로 단위 비용이 이 표보다 클 수 있다.

### 8.2 파싱 (`--parse`, 번들 5,979,205자)

| JDK | 첫 파싱 | 이어진 파싱 중앙값(5회) | 구문 트리가 붙잡은 힙 |
| --- | ---: | ---: | ---: |
| 6u45 | 569.6 ms | 156.7 ms | 96.4 MB |
| 7u80 | 830.1 ms | 173.5 ms | 110.5 MB |
| 8u202 | 381.0 ms | 180.6 ms | 110.5 MB |

### 8.3 실제 페이지 (`tools/netstormrun`, 샘플 리비전 `64822ead9`)

조합마다 3회, `-Dnetstormrun.menu.seconds=15`, 작업 한도 60초, 기본 힙으로 실행했다. 12회 모두 종료 코드 0이고 콘솔 오류가 없었다. 값은 3회의 중앙값이고 괄호는 최소~최대다.

| 조합 | `title` 도달 | `clickToStart` 도달 | `mainMenu` 도달 | 가장 긴 콜백 | 프레임당 스크립트 | 수거 뒤 힙 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| JRE 6u45 `index` | 10.8초 (10.8~12.3) | 22.6초 | 29.3초 (29.1~31.0) | 3,643 ms (3,564~3,703) | 14.01 ms (13.56~14.23) | 261 MB (260~282) |
| JRE 6u45 `debug` | 11.1초 | 23.0초 | 29.7초 (29.3~30.0) | 3,636 ms (3,560~3,763) | 13.86 ms (12.77~14.02) | 300 MB (285~307) |
| JRE 7u80 `index` | 12.0초 | 24.0초 | 31.3초 (31.1~31.4) | 3,773 ms (3,745~3,839) | 14.97 ms (14.48~15.41) | 277 MB (277~279) |
| JRE 7u80 `debug` | 12.9초 | 24.9초 | 32.5초 (30.2~32.5) | 3,920 ms (3,853~4,130) | 15.52 ms (15.38~15.74) | 293 MB (293~299) |

프레임당 스크립트 시간은 메뉴 안정 표본(메인 메뉴이고 1초 구간의 rAF가 20회 이상)의 콜백 시간 합계를 프레임 수로 나눈 값이다. 조합마다 11~12개 표본, 315~386 프레임이 들어갔다.
`title`에서 `clickToStart`까지는 모든 실행에서 약 12초로 거의 같았다. 게임의 고정 대기가 들어 있는 것으로 보이지만 확인하지 않았다.

### 8.4 차등 검증 스위치 (P66-01-c)

- `js.JsOptimizations`가 realm마다 묶음 네 개(`fast-paths`, `slots`, `shapes`, `exec-tree`)의 켬·끔을 가진다. 새 realm은 시스템 속성 `swingwebpanel.js.optimizations`(`all` 기본, `none`, 이름 목록)을 읽는다. 모르는 이름은 `IllegalArgumentException`이다.
- 회귀 시험은 Maven 속성으로 끈 설정에서 실행한다: `mvn -B -o -ntp -pl engine verify -Djs.optimizations=none`.
- JDK 6u45에서 엔진 시험 955건(기존 951건과 `JsOptimizationsTest` 4건)이 `all`과 `none`에서 모두 통과했고 시험별 결과 목록이 같았다. `-Djs.optimizations=bogus`로는 realm 생성이 실패해 속성이 시험 JVM에 전달됨을 확인했다. 브라우저의 `StaticStateAuditTest`도 통과했다.
- 아직 어떤 묶음도 동작을 바꾸지 않으므로 지금의 일치는 장치가 동작한다는 뜻일 뿐이다. P66-02부터 각 최적화가 이 스위치를 읽어야 한다.

## 9. P66-02-a 정수 인덱스 접근 (2026-12-20)

### 9.1 바꾼 것

- `JsObject.getIndex(int, receiver)`와 `setIndex(int, value, receiver)`를 추가했다. 기본 구현은 인덱스의 십진 문자열 키로 `get`과 `set`을 부르므로 프록시, 일반 객체, `arguments`, String 객체, 배열의 빈 칸은 예전과 같은 키와 경로를 쓴다.
- `TypedArrayObject`가 두 메서드를 재정의해 문자열 없이 버퍼를 읽고 쓴다. 쓰기는 값을 먼저 변환하고 그 뒤에 현재 길이를 확인한다(변환 중 스크립트가 버퍼를 분리하거나 줄일 수 있다).
- `Expressions.getElement`와 `putElement`가 키가 0 이상의 정수인 Number이고 기준 값이 객체이면 이 진입점을 쓴다. `Reference`의 원소 참조도 이 두 메서드를 거치므로 대입, 복합 대입, `++`가 함께 빨라진다. `fast-paths` 묶음을 끄면 예전 경로를 쓴다.
- `PropertyKeys.fromIndex`가 0~1023의 키 문자열을 미리 만들어 공유한다. 스위치와 무관하게 항상 적용된다.

계획의 구현 목록에 있던 `ArgumentsObject`, `JsStringObject`, `Reference`는 고치지 않았다. 앞의 둘은 요소를 문자열 키의 프로퍼티 표에 두고 있어 재정의해도 문자열이 필요하고, 저장 방식은 P66-04에서 바뀐다. `Reference`는 이미 `Expressions`의 두 메서드를 부른다.

### 9.2 측정 (JDK 6u45, 3회 중앙값, ms)

| 사례 | 기준선 | P66-02-a 뒤 | 변화 |
| --- | ---: | ---: | ---: |
| m08_typed_read | 174.1 | 141.6 | -19% |
| m09_typed_write | 163.5 | 140.5 | -14% |
| e04_typed | 117.1 | 98.3 | -16% |
| `suite` 기하 평균 | 115.9 | 114.1 | -2% |
| `micro` 기하 평균 | 136.5 | 136.5 | 0% |

그 밖에 4% 넘게 변한 사례는 b04_prop -4%, e03_arrow_map +4%, m13_prop_write +4%, m15_call_empty +7%, m24_math_call +4%다. 이 사례들은 바꾼 경로를 지나지 않으므로 JIT 배치에 따른 변동으로 보지만 원인을 확인하지는 않았다. P66-02-g에서 다시 본다.

| 실제 페이지(JRE 6u45 `index`, 3회 중앙값) | 기준선 | P66-02-a 뒤 | 변화 |
| --- | ---: | ---: | ---: |
| 가장 긴 콜백 | 3,643 ms | 2,871 ms (2,796~2,893) | -21% |
| 프레임당 스크립트 | 14.01 ms | 13.44 ms (13.18~13.83) | -4% |
| `title` 도달 | 10.8초 | 9.6초 (9.2~10.5) | -1.2초 |
| `mainMenu` 도달 | 29.3초 | 26.0초 (25.4~26.9) | -3.3초 |
| 수거 뒤 힙 | 261 MB | 262 MB (259~281) | 같음 |

3회 모두 종료 코드 0이고 콘솔 오류가 없었다. 한 실행에서 메뉴 안정 구간의 가장 긴 콜백이 221 ms였다(나머지는 23, 33 ms).

### 9.3 검증

- 새 시험 `IndexedAccessTest` 6건: 형식화 배열 11종, 범위 밖·음수·소수·-0·NaN 인덱스, 값 변환의 부수 효과 순서, 분리·축소·길이 추적 버퍼, 공유 버퍼, `arguments`(매핑·엄격), 문자열과 String 객체, 접근자·frozen·확장 불가 객체, 프로토타입 사슬(형식화 배열이 프로토타입인 경우 포함), 프록시가 받는 키의 형식, 배열의 빈 칸과 길이. 사례마다 켠 설정과 끈 설정의 결과를 같은 기대값과 비교한다.
- `getIndex`의 경계 비교를 일부러 틀리게 한 변형에서 이 시험 3건이 실패했다.
- 엔진 시험 961건이 `all`과 `none`에서 통과했고 시험별 결과 목록이 같았다.
- 브라우저 `mvn -B -o -ntp -pl browser -am verify`: 4,960건 통과, 실패 0, 건너뜀 54(선택 TLS 모듈, 실제 포인터 등 환경 조건). 2026-12-19 전체 회귀와 통과 수가 같다.
- wasm `-pl wasm -am verify -Dtest.filter=Module`: WPT 2,291 통과, 예상 실패 16, 예상 밖 실패 0. Core 시험 150파일 통과, 단정 51,716. `tools/intlcheck`: 2,418 통과, 30 실패, 2,117 건너뜀. `tools/netstormparse`: 구문 오류 0, 없는 모듈 0. 모두 이전 기록과 같다.
- TLS·비디오·PDF·데스크톱 모듈의 시험은 실행하지 않았다.

## 10. P66-02-b Number 연산 (2026-12-20)

### 10.1 바꾼 것

- `Expressions.applyBinary`가 두 피연산자가 모두 Number이면 형 변환 호출 없이 계산한다. 대상은 산술(`+ - * / % **`), 시프트, 비트, 관계, 동등 연산자다. `in`과 `instanceof`, Number가 아닌 피연산자는 예전 경로를 쓴다. 복합 대입도 같은 메서드를 거친다.
- 이미 32비트 정수인 값의 ToInt32는 정수 변환 한 번으로 끝낸다(빠른 경로 안에서만).
- 단항 `-`와 `~`, `++`/`--`는 피연산자가 Number이면 ToNumeric을 건너뛴다.
- 모두 `fast-paths` 묶음이 켜져 있을 때만 동작한다.

### 10.2 측정 (JDK 6u45, 3회 중앙값, ms)

| 사례 | 기준선 | P66-02-a 뒤 | P66-02-b 뒤 | 직전 대비 |
| --- | ---: | ---: | ---: | ---: |
| b02_loop_var | 159.4 | 160.3 | 127.6 | -20% |
| e01_let_loop | 192.4 | 190.4 | 165.3 | -13% |
| e03_arrow_map | 158.7 | 165.6 | 137.9 | -17% |
| m07_array_read | 149.5 | 149.6 | 127.8 | -15% |
| m08_typed_read | 174.1 | 141.6 | 124.7 | -12% |
| e04_typed | 117.1 | 98.3 | 89.6 | -9% |
| b10_calls | 172.4 | 175.1 | 162.2 | -7% |
| b05_array | 92.3 | 89.4 | 98.2 | +10% |
| `suite` 기하 평균 | 115.9 | 114.1 | 110.3 (109.4~111.8) | -3% |
| `micro` 기하 평균 | 136.5 | 136.5 | 130.5 (130.5~141.2) | -4% |

`b05_array`는 세 실행의 중앙값이 98.2, 108.7, 95.1로 흔들렸고 최솟값은 88.4~93.7로 이전(88.0~90.8)과 비슷하다. 회귀인지 변동인지 가리지 못했다. `micro`는 한 실행의 기하 평균이 141.2였다. P66-02-g에서 다시 잰다.

| 실제 페이지(JRE 6u45 `index`, 3회 중앙값) | 기준선 | P66-02-a 뒤 | P66-02-b 뒤 |
| --- | ---: | ---: | ---: |
| 가장 긴 콜백 | 3,643 ms | 2,871 ms | 2,772 ms (2,760~2,821) |
| 프레임당 스크립트 | 14.01 ms | 13.44 ms | 13.13 ms (12.78~13.65) |
| `mainMenu` 도달 | 29.3초 | 26.0초 | 25.2초 (25.1~25.5) |
| 수거 뒤 힙 | 261 MB | 262 MB | 262 MB |

기준선 대비 가장 긴 콜백 -24%, 프레임당 스크립트 -6%다. 3회 모두 종료 코드 0이고 콘솔 오류가 없었다.

### 10.3 검증

- 새 시험 `NumberFastPathTest` 3건: 경계 값 29개(±0, NaN, ±Infinity, 2^31·2^32·2^53 경계, 최대·최소 double 등)의 모든 쌍에 연산자 20개와 복합 대입 12개를 적용해 켠 설정과 끈 설정의 결과 문자열(-0 구분)을 비교한다. 경계의 알려진 결과, 문자열·불리언·null·객체·BigInt·Symbol 피연산자의 변환 순서와 오류도 두 설정에서 확인한다. 알려진 결과의 기대값은 다른 JavaScript 실행 환경(Node.js)에서 계산해 대조했다. 제품과 시험은 그 환경을 쓰지 않는다.
- `<=`를 `!(x > y)`로 바꾼 변형(NaN에서 틀림)에서 이 시험 1건이 실패했다.
- 엔진 시험 964건이 `all`과 `none`에서 통과했고 시험별 결과 목록이 같았다.
- 브라우저 `-pl browser -am verify`: 4,960 통과, 실패 0, 건너뜀 54. wasm WPT 2,291 통과·예상 실패 16·예상 밖 0, Core 150파일·51,716 단정, `tools/intlcheck` 2,418·30·2,117, `tools/netstormparse` 오류 0. 모두 이전 기록과 같다.
- TLS·비디오·PDF·데스크톱 모듈의 시험은 실행하지 않았다.

## 11. P66-02-c 대입·갱신·호출의 임시 객체 (2026-12-20)

### 11.1 바꾼 것

- `yield`를 포함하지 않는 노드에서, 식별자와 일반 멤버(`super`, private, 선택적 연결이 아닌 것)의 대입, 복합 대입, 논리 대입, `++`/`--`는 `Reference` 객체를 만들지 않고 환경이나 객체를 직접 읽고 쓴다. 식별자의 `typeof`도 같다.
- 식별자 호출과 `super`가 아닌 멤버 호출(private 메서드 포함)은 `Reference`와 `this`를 받는 배열을 만들지 않는다.
- 평가 순서(식별자 해석 → 오른쪽 → 쓰기, 기준 → 키 → 읽기 → 오른쪽 → 쓰기), 해석할 수 없는 참조의 오류, 일시적 사각지대, 상수 대입 오류, 키 변환 시점은 이전 경로와 같다. 모두 `fast-paths` 묶음이 켜져 있을 때만 동작한다.

### 11.2 측정 (JDK 6u45, 3회 중앙값, ms)

| 사례 | 기준선 | P66-02-b 뒤 | P66-02-c 뒤 |
| --- | ---: | ---: | ---: |
| m01_empty_loop | 52.3 | 52 | 43.9 |
| b02_loop_var | 159.4 | 127.6 | 116.1 |
| b03_global | 79.9 | - | 68.3 |
| b08_string | 55.0 | - | 44.6 |
| e01_let_loop | 192.4 | 165.3 | 150.6 |
| m07_array_read | 149.5 | 127.8 | 115.8 |
| m24_math_call | 191.0 | - | 158.9 |
| `suite` 기하 평균 | 115.9 | 110.3 | 101.6 (101.3~108.6) |
| `micro` 기하 평균 | 136.5 | 130.5 | 118.6 (117.7~119.3) |

`b05_array`는 최솟값 77.9 ms, 중앙값 91.5 ms로 여전히 중앙값과 최솟값의 차이가 크다. P66-02-g에서 다시 잰다.

| 실제 페이지(JRE 6u45 `index`, 3회 중앙값) | 기준선 | P66-02-b 뒤 | P66-02-c 뒤 |
| --- | ---: | ---: | ---: |
| 가장 긴 콜백 | 3,643 ms | 2,772 ms | 2,656 ms (2,623~2,730) |
| 프레임당 스크립트 | 14.01 ms | 13.13 ms | 13.61 ms (13.07~13.75) |
| `mainMenu` 도달 | 29.3초 | 25.2초 | 24.7초 (24.3~25.1) |
| 수거 뒤 힙 | 261 MB | 262 MB | 262 MB (260~280) |

프레임당 스크립트 시간은 직전보다 늘었지만 3회의 범위 안에서 흔들리는 크기다. 콘솔 오류는 없었다.

### 11.3 검증

- 새 시험 `AssignmentFastPathTest` 5건: 식별자 대상의 해석 순서와 오류, 복합·논리·갱신 연산, 멤버 대상의 평가·접근자 호출 순서, 호출의 this 값과 평가 순서, 제너레이터의 재개 경로를 켠 설정과 끈 설정에서 같은 기대값과 비교한다. 식별자 호출에서 `with` 객체의 this를 버리는 변형에서 시험 1건이 실패했다.
- 엔진 969건이 `all`과 `none`에서 통과했고 시험별 결과 목록이 같았다.
- 커밋 `c8d6e608`(작업 트리 사본)에서 브라우저 4,960 통과·실패 0·건너뜀 54, wasm WPT 2,291 통과·예상 실패 16·예상 밖 0, Core 150파일·51,716 단정, `tools/intlcheck` 2,418·30·2,117, `tools/netstormparse` 오류 0, `tools/sourcecheck` 위반 0. 모두 이전 기록과 같다.

### 11.4 발견한 기존 동작 (이번 변경의 대상이 아님)

- 논리 대입(`g ||= function () {}`)이 익명 함수에 이름을 붙이지 않는다(ES2021 NamedEvaluation 누락).
- 복합 대입과 갱신에서 객체 키(`o[k] += 1`)의 `toString`이 두 번 불린다. 명세는 한 번이다.

두 가지는 ES2026 적합성의 결함이므로 P66과 분리한 커밋으로 고친다.
