# P65 선택형 WebAssembly 모듈

P65 세부 작업표의 모든 항목을 마쳤다(2026-12-19, P65-04-c02). 단계별 선행 작업과 검증은 [세부 작업표](webassembly-plan.md)에 있다.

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

## SIMD opcode 대응 (P65-02-h13, 2026-12-17)

고정 판본 Core §A.8의 0xFD 하위 번호를 구현 위치와 시험에 대응한다. 모두 `runtime/SimdOps`가 처리하며, 예약 번호는 `binary/InstructionReader.isDefinedSimdOpcode`가 해석 단계에서 거부한다.

| 하위 번호 | 기능 | 구현 | 시험 |
| --- | --- | --- | --- |
| 0–11 | v128 load/store | `memoryOp` | `WasmSimdTest.checkSimdMemory` |
| 12–14 | const, shuffle, swizzle | `execute`, `shuffle`, `swizzle` | `checkShuffleSwizzle` |
| 15–20 | splat | `splat` | `checkSplatExtractReplace` |
| 21–34 | extract/replace lane | `extractReplace` | `checkSplatExtractReplace` |
| 35–76 | 정수·부동소수 비교 | `intCompare`, `floatCompare` | `checkIntegerCompareAndMinMax`, `checkFloatOps` |
| 77–83 | not/and/andnot/or/xor/bitselect/any_true | `execute` | `checkBitwise` |
| 84–93 | lane load/store, 32/64 zero load | `memoryOp` | `checkSimdMemory` |
| 94–95, 247–254 | 벡터 숫자 변환 | `vectorConversion` | `checkFloatOps` |
| 96–98, 128–129, 160–161, 192–193 | abs/neg/popcnt | `intLanes` | `checkIntegerArithmetic` |
| 99–100, 131–132, 163–164, 195–196 | all_true/bitmask | `allTrue`, `bitmask` | `checkBitwise` |
| 101–102, 133–134 | narrow | `narrow` | `checkExtendNarrow` |
| 103–106, 116–117, 122, 148, 223–246 | 부동소수 연산·반올림·min/max/pmin/pmax | `floatOp` | `checkFloatOps` |
| 107–109, 139–141, 171–173, 203–205 | 시프트 | `intShifts` | `checkIntegerArithmetic` |
| 110–115, 142–147, 174, 177, 181, 206, 209, 212 | add/sub/mul | `intLanes` | `checkIntegerArithmetic` |
| 118–121, 150–153, 182–185 | min/max | `minMax` | `checkIntegerCompareAndMinMax` |
| 123, 155 | avgr_u | `average` | `checkSaturating` |
| 124–127 | extadd_pairwise | `extAddPairwise` | `checkExtendNarrow` |
| 130 | q15mulr_sat_s | `q15Multiply` | `checkSaturating` |
| 135–138, 167–170, 199–202 | extend | `extend` | `checkExtendNarrow` |
| 156–159, 188–191, 219–222 | extmul | `extMul` | `checkExtendNarrow` |
| 186 | dot_i16x8_s | `dot` | `checkExtendNarrow` |
| 213–218 | i64x2 비교 | `intCompare` | `checkIntegerCompareAndMinMax` |
| 예약 {154,162,165,166,175,176,178,179,180,187,194,197,198,207,208,210,211,225,237} | 없음 | 해석 단계 거부 | `WasmSelfTest.checkSimdImmediates` |
| 255 이상 | Relaxed SIMD(판본 밖) | 해석 단계 거부 | 같은 시험 |


## WPT wasm/jsapi 실행 기록 (P65-03-f02, 2026-12-17)

WPT 리비전 `2a998d5b8492f33e7e01e0a0f673f48b888c2e3a` 의 `wasm/jsapi` 를 `build/wpt` 에 체크아웃하고 wasm 모듈의 시험 `WptJsapiRunner` 로 실행했다. 하네스는 `wasm/src/test/resources/wpt/testharness-subset.js` 의 최소 testharness 부분집합(test, promise_test, setup, 주요 assert_*)이며 META script 를 인라인한다.

- 실행: `mvn -B -pl wasm -am "-Dtest.filter=Module" verify` 의 WasmJsapiRunner 실행(로그 `build/wpt-run.log`)
- 최초 결과: **84개 .any.js 파일, 통과 0, 실패 84, 미지원 0, 사례 6 통과, 1,190 실패**
- 하네스의 test() 인수 순서를 WPT 규약(test(fn, name))으로 고친 뒤: **84개 파일, 통과 11, 실패 73, 사례 457 통과, 739 실패**
- exports 객체의 null 프로토타입과 import 객체 타입 검사를 고친 뒤, 2.0 판본 밖 제안 디렉터리(esm-integration, custom-descriptors, js-string, jspi, exception, gc, tag)를 SKIP 으로 분리한 결과: **84개 파일, 통과 11, 실패 36, 판본 밖 37, 사례 458 통과, 486 실패**
- wasm/webapi: 18개 파일, 통과 0, 실패 18, 사례 0 통과, 234 실패(fetch 와 promise_rejects_exactly 등 실제 Window 하네스 필요)
- wasm/serialization: 4개 파일, 통과 0, 실패 4, 사례 0 통과, 5 실패
- 하네스가 지원하지 않는 사례는 통과로 세지 않고 실패 또는 미지원으로 기록한다. 예: `format_value` 누락은 하네스 보완 전까지 ERROR 로 남았다.
- 실패는 대부분 아직 구현하지 않은 인터페이스 세부(브랜드 검사, getter, 오류 형식, Module 메타데이터, Memory/Table/Global 메서드)에서 나온다. 이는 P65-03-c/d/f05 행의 남은 작업이다.
## P65-01-b01 공식 시험 고정 (2026-12-17)

공식 시험과 대조 기준 문서의 리비전을 다음으로 고정한다. 조회는 2026-12-17에 GitHub API와 `webfetch` 도구로 수행했다.

| 자료 | 고정 리비전 | 원본 주소 | 라이선스 |
| --- | --- | --- | --- |
| WebAssembly 명세 저장소의 `test/core`, `document/core` | `c92c47aa986f7e88a1bf355a17aaeeaa401f23ca` (2026-12-11 커밋) | https://github.com/WebAssembly/spec/tree/c92c47aa986f7e88a1bf355a17aaeeaa401f23ca | `test/` Apache License 2.0, `document/` W3C Software and Document Notice and License |
| Web Platform Tests의 `wasm/jsapi`·`wasm/webapi`·`wasm/serialization` | `2a998d5b8492f33e7e01e0a0f673f48b888c2e3a` (2026-12-17 커밋) | https://github.com/web-platform-tests/wpt/tree/2a998d5b8492f33e7e01e0a0f673f48b888c2e3a/wasm | 3-Clause BSD License |

파일 원문 주소는 다음 규칙으로 만든다.

- Core: `https://raw.githubusercontent.com/WebAssembly/spec/c92c47aa986f7e88a1bf355a17aaeeaa401f23ca/test/core/<경로>`
- WPT: `https://raw.githubusercontent.com/web-platform-tests/wpt/2a998d5b8492f33e7e01e0a0f673f48b888c2e3a/wasm/<경로>`
- 목록 재확인: `https://api.github.com/repos/WebAssembly/spec/contents/test/core?ref=c92c47aa...` 및 `https://api.github.com/repos/web-platform-tests/wpt/contents/wasm?ref=2a998d5b...` (디렉터리 SHA로 `git/trees/<sha>?recursive=1` 조회)

고정 판본은 [적용 기준](#적용-기준)의 Core 2.0·JS 2.0·Web 2.0 세 CR 스냅샷이다. 시험 저장소는 고정 판본보다 최신 제안을 함께 담고 있으므로, 적용 여부를 다음처럼 나눈다.

- **적용**: 고정 판본의 문법·명령 색인(Core §A.8)에 있는 기능.
- **판본 대조**: 파일은 있으나 함수 참조·꼬리 호출·annotations 같은 3.0 계열 제안에 기대므로 명령 색인 대조 뒤 적용 여부를 확정한다. 확정 전에는 실행하지 않은 사례로 기록한다.
- **판본 밖**: 고정 판본에 없는 제안 전용 디렉터리. 실행하지 않고 판본 밖으로 기록하며, 시험 통과로 세지 않는다.

### Core 시험 목록 (100개 루트 파일, 하위 디렉터리 포함)

| 묶음 | 파일 수 | 적용 여부 | 근거 |
| --- | --- | --- | --- |
| `test/core/*.wast` 루트 | 아래 목록에서 판본 대조 12개를 뺀 나머지 | 적용 | Core §1–7, 각 파일명이 가리키는 기능 |
| `test/core/simd/` | 59 | 적용 (`simd_memory-multi.wast`는 다중 메모리라 판본 밖) | Core §5.4.8, §4.4.3 |
| `test/core/bulk-memory/` | 8 | 적용 | Core §4.4.7, §4.4.6 |
| `test/core/multi-memory/` | 41 | 판본 밖 (다중 메모리) | 이 스냅샷은 모듈 전체 메모리 하나 |
| `test/core/memory64/` | 26 | 판본 밖 (memory64) | Core §2.5.1의 i32 메모리 |
| `test/core/gc/` | 17 | 판본 밖 (GC) | 고정 판본의 타입 문법에 GC 형 없음 |
| `test/core/exceptions/` | 5 | 판본 밖 (예외 처리) | 고정 판본의 명령 색인에 try_table 없음 |
| `test/core/relaxed-simd/` | 7 | 판본 밖 (Relaxed SIMD) | 고정 판본은 SIMD만 포함 |

판본 대조 대상 루트 파일: `annotations.wast`, `br_on_non_null.wast`, `br_on_null.wast`, `call_ref.wast`, `local_init.wast`, `ref_as_non_null.wast`, `return_call.wast`, `return_call_indirect.wast`, `return_call_ref.wast`, `type-canon.wast`, `type-equivalence.wast`, `type-rec.wast`. 나머지 88개 중 `.gitignore`, `README.md`, `run.py`를 뺀 85개 `.wast`는 적용 대상이다.

적용 대상 루트 파일 전체: `address.wast align.wast binary-leb128.wast binary.wast block.wast br.wast br_if.wast br_table.wast call.wast call_indirect.wast comments.wast const.wast conversions.wast custom.wast data.wast elem.wast endianness.wast exports.wast f32.wast f32_bitwise.wast f32_cmp.wast f64.wast f64_bitwise.wast f64_cmp.wast fac.wast float_exprs.wast float_literals.wast float_memory.wast float_misc.wast forward.wast func.wast func_ptrs.wast global.wast i32.wast i64.wast id.wast if.wast imports.wast inline-module.wast instance.wast int_exprs.wast int_literals.wast labels.wast left-to-right.wast linking.wast load.wast local_get.wast local_set.wast local_tee.wast loop.wast memory.wast memory_grow.wast memory_redundancy.wast memory_size.wast memory_trap.wast names.wast nop.wast obsolete-keywords.wast ref.wast ref_func.wast ref_is_null.wast ref_null.wast return.wast select.wast skip-stack-guard-page.wast stack.wast start.wast store.wast switch.wast table.wast table_get.wast table_grow.wast table_set.wast table_size.wast token.wast traps.wast unreachable.wast unreached-invalid.wast unreached-valid.wast unwind.wast utf8-custom-section-id.wast utf8-import-field.wast utf8-import-module.wast utf8-invalid-encoding.wast`

`simd/` 적용 58개: `simd_address.wast simd_align.wast simd_bit_shift.wast simd_bitwise.wast simd_boolean.wast simd_const.wast simd_conversions.wast simd_f32x4.wast simd_f32x4_arith.wast simd_f32x4_cmp.wast simd_f32x4_pmin_pmax.wast simd_f32x4_rounding.wast simd_f64x2.wast simd_f64x2_arith.wast simd_f64x2_cmp.wast simd_f64x2_pmin_pmax.wast simd_f64x2_rounding.wast simd_i16x8_arith.wast simd_i16x8_arith2.wast simd_i16x8_cmp.wast simd_i16x8_extadd_pairwise_i8x16.wast simd_i16x8_extmul_i8x16.wast simd_i16x8_q15mulr_sat_s.wast simd_i16x8_sat_arith.wast simd_i32x4_arith.wast simd_i32x4_arith2.wast simd_i32x4_cmp.wast simd_i32x4_dot_i16x8.wast simd_i32x4_extadd_pairwise_i16x8.wast simd_i32x4_extmul_i16x8.wast simd_i32x4_trunc_sat_f32x4.wast simd_i32x4_trunc_sat_f64x2.wast simd_i64x2_arith.wast simd_i64x2_arith2.wast simd_i64x2_cmp.wast simd_i64x2_extmul_i32x4.wast simd_i8x16_arith.wast simd_i8x16_arith2.wast simd_i8x16_cmp.wast simd_i8x16_sat_arith.wast simd_int_to_int_extend.wast simd_lane.wast simd_linking.wast simd_load.wast simd_load16_lane.wast simd_load32_lane.wast simd_load64_lane.wast simd_load8_lane.wast simd_load_extend.wast simd_load_splat.wast simd_load_zero.wast simd_select.wast simd_splat.wast simd_store.wast simd_store16_lane.wast simd_store32_lane.wast simd_store64_lane.wast simd_store8_lane.wast`

`bulk-memory/` 적용 8개: `bulk.wast memory_copy.wast memory_fill.wast memory_init.wast table-sub.wast table_copy.wast table_fill.wast table_init.wast`

### WPT 시험 목록

`wasm/jsapi`는 155개 파일이다: `META.yml`, `WEB_FEATURES.yml`, `assertions.js`, `bad-imports.js`, `error-interfaces-no-symbol-tostringtag.js`, `idlharness.any.js`, `instanceTestFactory.js`, `interface.any.js`, `proto-from-ctor-realm.html`, `prototypes.any.js`, `wasm-module-builder.js`와 디렉터리 `constructor/`(7), `custom-descriptors/`(2), `exception/`(7), `function/`(4), `functions/`(16), `gc/`(3), `global/`(6), `instance/`(6), `js-string/`(5), `jspi/`(5), `memory/`(13), `module/`(7), `table/`(9), `tag/`(5), `esm-integration/`(49).

`wasm/webapi`는 94개 파일이다: `META.yml`, `WEB_FEATURES.yml`, `abort.any.js`, `body.any.js`, `contenttype.any.js`, `empty-body.any.js`, `historical.any.js`, `idlharness.any.js`, `instantiateStreaming-bad-imports.any.js`, `instantiateStreaming-omitted-imports.any.js`, `instantiateStreaming.any.js`, `invalid-args.any.js`, `invalid-code.any.js`, `modified-contenttype.any.js`, `origin.sub.any.js`, `rejected-arg.any.js`, `status.any.js`, `status.py`, `wasm_stream_compile_test.any.js`, `wasm_stream_instantiate_test.any.js`, `resources/`(5), `esm-integration/`(69).

`wasm/serialization`은 66개 파일이다: `arraybuffer/`(1), `memory/`(25), `module/`(40).

WPT 적용 판정: `wasm/jsapi`의 `constructor/`, `function/`, `functions/`, `global/`, `instance/`, `memory/`, `module/`, `table/`, 루트의 공용 스크립트와 IDL 시험, `wasm/webapi`의 루트 시험·`resources/`, `wasm/serialization`은 적용 대상이다. `custom-descriptors/`, `exception/`, `gc/`, `js-string/`, `jspi/`, `tag/`, `esm-integration/`은 고정 판본 밖 제안(각각 custom descriptors, 예외 처리, GC, JS string builtins, JS Promise Integration, 예외 태그, ESM integration)이므로 판본 밖으로 기록하고 통과로 세지 않는다. `wasm/serialization/memory/`와 `arraybuffer/`는 Module 직렬화(Web §3)와 별개로 이 엔진의 구조적 복제 지원 범위에 따라 결과를 기록한다.

같은 리비전에서 파일 수는 Core 루트 100(적용 `.wast` 85 + 판본 대조 12 + 문서 3), `simd` 59, `bulk-memory` 8, `multi-memory` 41, `memory64` 26, `gc` 17, `exceptions` 5, `relaxed-simd` 7이며, WPT는 jsapi 155, webapi 94, serialization 66이다. 리비전을 바꾸면 이 수와 위 목록을 함께 갱신한다.

## P65-03~04 결과 (2026-12-19)

- 바인딩을 Web IDL·JS API 2.0 절차에 맞춰 다시 구성하고 JS API §7 한도(`WasmLimits`)를 더했다.
- WPT 실행기를 `WptRunner`로 바꿨다. 루프백 서버와 실제 `SwingWebPanel`의 Window·Worker에서 `jsapi`·`webapi`·`serialization`을 실행한다. 결과: 113변형, 2,291 통과, 16 실패(모두 `expected-failures.txt`에 사유 기록), 예상 밖 실패 0, 파일 90개 건너뜀. 앞 절의 `WptJsapiRunner` 수치는 이전 실행이다.
- 16건: 파싱 중 iframe 문맥 미생성(8), 공유 메모리(2, 판본 밖), 중첩 Worker(1), Worker의 `Notification` 미노출(2), `document.domain` 설정(2), 팝업 초기 Window 재사용(1).
- `wasm_stream_compile_test`·`wasm_stream_instantiate_test`는 고정 사본에 `/common/get-host-info.sub.js`가 없어 건너뛰었다. 파일을 내려받으면 실행할 수 있다.
- Core: 150파일 통과, 실패 0, 건너뜀 1, 단정 51,716 통과.
- 선택 모듈 16조합(`tools/mediamatrix`), 압축을 푼 Windows 배포의 데스크톱 탭·Worker(Wasm JAR 있음/없음), HTML5test(있음 519/588 `native.webassembly` Yes, 없음 518/588 No)를 JRE 6u45에서 확인했다. Linux 실행은 LNX-01에 남는다.
- 남은 작업: P65-04-c01 전체 Maven 회귀, c02 최종 문서 대조와 P65-03·P65-04 상위 완료 처리.

## P65-04-c01 전체 Maven 회귀 (2026-12-19)

- 명령: `JAVA6_HOME=C:/Program Files/Java/jdk1.6.0_45 mvn -B -o -ntp clean verify`. Maven 3.8.9를 Azul Zulu 25로 실행하고, 제품과 시험은 JDK 6u45의 `javac`·`java`로 컴파일·실행했다. 결과 `BUILD SUCCESS`, 종료 코드 0, 전체 10분 49초다. 로그는 실행 임시 폴더에만 두었다.
- 같은 날 `JAVA6_HOME=C:/Program Files/Java/jdk1.6.0_45 mvn -B -o -ntp clean install`도 실행해 `BUILD SUCCESS`(종료 코드 0, 10분 51초)를 얻었다. 시험 집계는 `clean verify`와 같고, 0.5.0 좌표 모듈을 로컬 저장소 `H:\Libraries\Maven`에 설치했다. 설치 중 데스크톱 `java -jar` 기동 검사도 통과했다. 기본·선택 배포 아카이브(zip·tar.gz)는 이 명령이 만들지 않으므로 아래 절에서 따로 확인했다.
- 모듈별 결과(TestRunner 집계)
  - 엔진(`swingwebpanel-js`): 951 통과, 실패 0, 건너뜀 0.
  - TLS(`swingwebpanel-tls13`): 134 통과, 실패 0, 건너뜀 5. `JsseInteropTest`는 `SWP_TLS_SERVER_JAVA_HOME`(TLS 1.3과 X25519·ChaCha20을 지원하는 JDK 11 이상)이 필요하다.
  - 브라우저(`swingwebpanel`): 4,960 통과, 실패 0, 건너뜀 54. 건너뜀은 선택 TLS 모듈(12), 선택 Opus 벡터(12), 실제 포인터(3), 선택 DTLS·ICE 조건 등 환경 조건이다. 제품 JAR의 창 닫기 검사는 허용 시 종료 코드 0, 미허용 시 3으로 확인했다.
  - 비디오(`swingwebpanel-video`): 93 통과, 실패 0, 건너뜀 2. 실제 VP8 화면 시험은 `swingwebpanel-tls13.jar`가 필요하다.
  - PDF(`swingwebpanel-pdf`): 448 통과, 실패 0, 건너뜀 0.
  - WebAssembly(`swingwebpanel-wasm`): 부트스트랩 검사 전부 OK. WPT는 113변형 중 2,291 통과, 16 실패(모두 `expected-failures.txt`에 있음), 예상 밖 실패 0, 파일 90개 건너뜀. 독립 엔진, 브라우저·Worker(모듈 없음·있음)도 OK.
  - 데스크톱(`swingwebpanel-desktopapp`): 76 통과, 실패 0, 건너뜀 2(`SWP_TLS_SERVER_JAVA_HOME` 필요). 실행 JAR의 `java -jar` 기동 검사 통과.
- 합계: 시험 6,662 통과, 실패 0, 건너뜀 63. 여기에 WPT 파일 건너뜀 90과 예상 실패 16이 별도로 있다.
- 로그의 `Java Result: 1`과 `Java Result: 3`은 실패 종료 코드를 확인하는 자체 점검이다. 각각 `self-check passed` 또는 `Root window closing exit check passed`가 뒤따랐으므로 실패로 보지 않는다.
- 이번 실행에서 제품 소스는 바꾸지 않았다. 실패가 없으므로 수정도 없다.
- P65-04-c01 완료. 기본·선택 배포 아카이브를 다음과 같이 만들어 확인했다.
  - 기본 구성은 `-Pdesktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf`이고, 선택 구성은 `dist.bat`과 같은 전체 프로필이다. 두 구성 모두 `mvn -B -o -ntp -DskipTests verify`를 실행해 `BUILD SUCCESS`(종료 코드 0)를 얻었다. zip과 tar.gz 크기는 기본 21,309,268·21,299,056바이트, 선택 21,486,981·21,476,714바이트다.
  - 항목: 기본은 `lib/`에 이미지·오디오·비디오·PDF JAR 네 개만 있다. 선택은 여기에 `swingwebpanel-wasm.jar`(196,233바이트)가 더해진다. LICENSE, `licenses/`(CCADB·CLDR·Unicode 고지 포함), `THIRD-PARTY-NOTICES.txt`, README와 두 런처는 두 구성 모두에 있다. tar.gz의 `swingwebpanel.sh`는 0755다.
  - 내용: 압축을 푼 `lib/` JAR 다섯 개는 설치 산출물과 항목 단위 내용이 같다. 데스크톱 앱 JAR는 기본·선택 아카이브끼리 같다. 빌드 산출물과는 `META-INF/MANIFEST.MF` 한 항목만 다른데, 배포본에 `Class-Path`(lib 목록)가 추가되기 때문이다.
  - 주의: 기본 구성의 앱 JAR 매니페스트 `Class-Path`에도 `lib/swingwebpanel-wasm.jar`가 있다. 기본 아카이브에는 그 파일이 없지만, 기동 검사가 종료 0으로 끝나므로 JVM이 없는 항목을 무시한다. 기본 배포 조립에서 이 항목을 뺄지는 c02에서 판단한다.
  - 실행(JDK 6u45): 압축을 푼 기본·선택 zip에서 `java -jar swingwebpanel-desktopapp.jar --smoke`가 모두 종료 0이고 `TLS=module`, `smoke ok`다. Windows 런처 `swingwebpanel.bat`은 PATH 맨 앞에 JDK 6을 둔 경우와 `JAVA_HOME`만 JDK 6인 경우 종료 0이다. Java가 없으면 안내를 출력하고 종료 1이다. tar.gz의 `swingwebpanel.sh`도 JDK 6에서 종료 0, Java가 없으면 종료 1이다.
  - 환경 메모: 이 PC는 `NoDefaultCurrentDirectoryInExePath=1`이 설정되어 있어 cmd에서 `swingwebpanel.bat`을 이름만으로 실행하면 찾지 못했다. `.\swingwebpanel.bat`으로 실행하면 된다.
  - 다시 실행하지 않은 것: 배포본의 Wasm 페이지 동작은 P65-04-b02의 결과를 그대로 쓰고 이번에는 다시 실행하지 않았다. Linux 실행은 LNX-01에 남는다.
- 다음 작업: c02 최종 문서 대조와 P65-03·P65-04 상위 완료 처리.

## P65-04-c02 계약과 배포 대조 (2026-12-19)

- 대조한 문서: 기능 표 WASM-01, API 계약 8.8, ARCHITECTURE 2.1과 WebAssembly 절, README.md·README.ko.md의 JAR 표와 WebAssembly 절, `wasm/README.md`, `docs/progress/dist.md`. 판본, 설치 방법, 한도, 미확인 환경을 구현과 맞췄다.
- 판본: Core 2.0, JavaScript Interface 2.0, Web API 2.0은 2024-12-17 Candidate Recommendation Snapshot이다. 위 적용 기준 절의 조회 기록과 일치한다.
- 한도: `WasmLimits`의 모듈 1 GiB, 타입·함수·전역 1,000,000, import·export·데이터 세그먼트·테이블 100,000, 매개변수·결과 1,000, 함수 본문 7,654,321바이트, 지역 변수 50,000, 테이블 10,000,000, 메모리 65,536페이지, 호출 깊이 20,000이 API 계약 8.8과 같다.
- 의존: 엔진 POM과 브라우저 POM은 `swingwebpanel-wasm`을 참조하지 않는다. wasm 모듈은 브라우저를 `test` 범위로만 쓴다.
- Core 재실행: JDK 6으로 `tools\wasmtest\build.bat`을 실행하고, `tools\wasmtest\run.bat build\wasm-spec\test\core`로 고정 Core 2.0 시험을 다시 돌렸다. 결과는 150파일 통과, 실패 0, 파일 단위 건너뜀 1, 단정 51,716 통과다. 건너뜀 파일은 `imports.wast`이며, 첫 모듈이 Core 3.0 예외 처리 태그를 요구한다. 파일 안에서는 GC·참조 명령 등 판본 밖 명령이 명령 단위로 SKIP된다.
- 도구 메모: `tools/wasmtest/run.sh`는 클래스패스 구분자로 `:`를 쓴다. Windows JDK 6에서는 `wasmtest.Main`을 찾지 못하므로 Windows에서는 `run.bat`을 쓴다. 이 차이는 고치지 않았다.
- 완료 판정: 세부 작업표 P65-01~04의 모든 행이 완료되어 AGENTS.md의 P65-03과 P65-04를 체크했다. 근거는 WPT 113변형 중 2,291 통과와 16 예상 실패다. 16건은 `expected-failures.txt`에 사유가 적힌 플랫폼 제약이다. 파싱 중 iframe 문맥(8), 중첩 Worker(1), Worker의 Notification 직렬화(2), document.domain(2), 팝업 초기 창 재사용(1), 판본 밖 공유 메모리(2)다. 그래서 기능 표 WASM-01은 부분 구현으로 둔다.
- 미확인 환경: JRE 6u45에서만 실행했다. JRE 7·8·Zulu 25에서는 모듈을 실행하지 않았다. Linux 실행은 LNX-01에 남는다. WPT `wasm_stream_compile_test`와 `wasm_stream_instantiate_test`는 고정 사본에 `get-host-info.sub.js`가 없어 건너뛴다.
- 배포 메모: 기본 구성 앱 JAR의 매니페스트 `Class-Path`에 남은 `lib/swingwebpanel-wasm.jar` 항목은 빌드 설정을 바꾸지 않았다. 파일이 없어도 기동한다. 항목을 빼려면 빌드 조립을 바꿔야 하므로 사용자 판단으로 남긴다.
- 변경 파일: `AGENTS.md`, `docs/progress/webassembly-plan.md`, `docs/progress/webassembly.md`, `docs/FEATURE_MATRIX.md`, `docs/API_CONTRACT.md`, `docs/ARCHITECTURE.md`, `README.md`, `README.ko.md`, `wasm/README.md`, `docs/progress/dist.md`, `docs/PROGRESS.md`.

### 전용 워커 중첩 생성 후 WPT 재검증 (2026-12-29)

P73-05에서 전용 워커의 중첩 생성을 지원해 `wasm/serialization/module/nested-worker-success.any.js`의 worker 변형이 통과했다. 해당 예상 실패 한 건을 삭제하고 Windows x64 JRE 6u45에서 고정 사본의 WptRunner를 다시 실행했다. 113변형 중 2,292건 통과, 예상 실패 15건, 예상 밖 결과 0건, 건너뛴 파일 90개다.
