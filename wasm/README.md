# 선택형 WebAssembly 모듈

`wasm`은 SwingWebPanel의 WebAssembly 개발용 Maven 모듈입니다. 현재 제공하는 API는 바이너리의 버전 1 헤더 판별입니다. WebAssembly Core 2.0도 이 헤더 형식을 사용합니다. [Core §5.5.16](https://www.w3.org/TR/2024/CR-wasm-core-2-20241217/#binary-module)

저장소 루트에서 JDK 6의 경로를 `JAVA6_HOME`으로 설정한 후 실행합니다. Maven은 프로젝트의 일반 Maven 실행용 JDK로 시작합니다.

```sh
mvn -pl wasm -am -Dmaven.test.skip=true package
mvn -pl wasm -am '-Dtest.filter=Module' verify
```

산출물은 `wasm/target/swingwebpanel-wasm.jar`입니다. 첫 명령은 코어 JAR를 빌드하고, 두 번째 명령은 독립 엔진과 기본 브라우저 제품 JAR를 함께 시험합니다. 브라우저 시험에 선택 JAR를 추가해도 `WebAssembly` 전역은 아직 노출되지 않습니다. 해석기와 JavaScript 바인딩, 데스크톱 선택 배포는 P65의 후속 작업입니다. [모듈 설계와 검증](../docs/progress/webassembly.md)
