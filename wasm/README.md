# 선택형 WebAssembly 모듈

`wasm`은 SwingWebPanel에 WebAssembly를 더하는 선택 Maven 모듈입니다. 산출물 `swingwebpanel-wasm.jar`를 클래스패스에 두면 문서와 Worker에 `WebAssembly` 전역이 생기고, 빼면 `typeof WebAssembly`가 `undefined`이며 나머지 DOM·JavaScript 동작은 그대로입니다. 엔진과 브라우저 JAR는 이 모듈에 의존하지 않습니다.

## 지원 범위

- [WebAssembly Core 2.0](https://www.w3.org/TR/2024/CR-wasm-core-2-20241217/)(SIMD, 다중 값, 참조 타입, bulk memory 포함). 스레드·GC·예외 처리·memory64·다중 메모리·Relaxed SIMD는 이 판본 밖입니다.
- [JavaScript Interface 2.0](https://www.w3.org/TR/2024/CR-wasm-js-api-2-20241217/): `validate`, `compile`, `instantiate`, `Module`, `Instance`, `Memory`, `Table`, `Global`, `CompileError`·`LinkError`·`RuntimeError`.
- [Web API 2.0](https://www.w3.org/TR/2024/CR-wasm-web-api-2-20241217/): `compileStreaming`, `instantiateStreaming`, 모듈의 구조화 복제.
- 문서의 CSP `script-src`(`wasm-unsafe-eval`, `unsafe-eval`)를 컴파일에 적용합니다.

순수 Java 해석기이므로 컴파일된 네이티브 코드를 쓰는 브라우저보다 느립니다. 한도(바이트 크기, 섹션 개수, 메모리·테이블 크기, 호출 깊이, 실행 시간)는 [API 계약](../docs/API_CONTRACT.md)을 보세요.

## 빌드와 시험

저장소 루트에서 JDK 6의 경로를 `JAVA6_HOME`으로 설정한 후 실행합니다. Maven은 프로젝트의 일반 Maven 실행용 JDK로 시작합니다.

```sh
mvn -pl wasm -am -Dmaven.test.skip=true package
mvn -pl wasm -am '-Dtest.filter=Module' verify
```

두 번째 명령은 독립 엔진·브라우저 제품 JAR와 함께 시험하고, `build/wpt`에 고정 WPT 사본(`wasm` 디렉터리)이 있으면 WPT `jsapi`·`webapi`·`serialization`도 실행합니다. 결과는 `wasm/target/wpt-results.txt`에 남습니다. [모듈 설계와 검증](../docs/progress/webassembly.md)
