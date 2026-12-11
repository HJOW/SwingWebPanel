# HTML5 파서 트리 대조 도구

SwingWebPanel의 HTML 파서가 만든 문서와 조각을 html5lib-tests의 예상 트리와 비교합니다. 저장소의 [webfetch](../webfetch/README.md)로 [고정 리비전 압축본](https://codeload.github.com/html5lib/html5lib-tests/tar.gz/80fc271eef6166e20232e53500717c666842e0e3)을 받아 풀어 둡니다.

JDK 6과 브라우저·JavaScript 엔진 JAR이 필요합니다. 기본 경로는 각각 `browser/target/swingwebpanel.jar`, `engine/target/swingwebpanel-js.jar`입니다. 다른 위치의 JAR은 `SWP_AUDIT_BROWSER_JAR` 및 `SWP_AUDIT_ENGINE_JAR`로 지정합니다.

```cmd
tools\html5audit\build.bat
tools\html5audit\run.bat "build\html5lib-tests-80fc271eef6166e20232e53500717c666842e0e3\tree-construction"
```

```sh
sh tools/html5audit/build.sh
sh tools/html5audit/run.sh build/html5lib-tests-80fc271eef6166e20232e53500717c666842e0e3/tree-construction
```

특정 사례군은 `.dat` 파일 경로로 실행합니다. 불일치가 있으면 결과에 원본 파일명과 줄 번호, 스크립트 플래그, 첫 차이가 나옵니다. 마지막 합계는 자료에 있는 사례 수와 두 스크립트 상태를 포함한 실행 수를 구분합니다. 디렉터리 실행은 스크립트를 실제 실행하는 자료와 확정되지 않은 규격 변경 자료를 생략합니다.

종료 코드 0은 모두 일치한 경우, 1은 불일치가 있는 경우, 2는 입력 또는 설정을 읽지 못한 경우입니다.
