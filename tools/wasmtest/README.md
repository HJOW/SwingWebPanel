# wasmtest

WebAssembly 공식 적합성 시험(`.wast`)을 SwingWebPanel 의 WebAssembly 구현으로 실행하는 도구입니다.
제품 기능이 아니라 개발·검증용 도구이며, 제품 JAR에는 포함되지 않습니다.

## 준비

1. JDK 6 이 필요합니다. 기본 경로는 `C:\Program Files\Java\jdk1.6.0_45` 이며
   `JAVA6_HOME` 환경 변수로 바꿀 수 있습니다.
2. 공식 시험 파일을 작업 디렉터리에 받아 둡니다. 리비전과 목록은
   `docs/progress/webassembly.md` 를 참고하세요.
   예: `build/wasm-spec/test/core`
3. 도구를 빌드합니다.

```
tools\wasmtest\build.bat
```

## 실행

```
tools\wasmtest\run.bat build\wasm-spec\test\core
```

두 번째 인수로 매니페스트 경로를 지정할 수 있습니다. 기본값은
`tools/wasmtest/data/core-manifest.txt` 입니다.

## 결과 해석

- 모든 고정 파일의 SHA-256 이 맞으면 `Verified N pinned files` 를 출력합니다.
- 파일이 없거나 해시가 다르면 종료 코드 2 로 끝납니다.
- 시험 실행 결과와 실패 목록은 실행하는 단계가 갖춰지면 함께 출력됩니다.
