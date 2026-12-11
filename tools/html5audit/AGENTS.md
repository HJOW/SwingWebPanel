# html5audit (AI용 문서)

HTML5 권고안에 가까운 html5lib-tests의 문서 및 조각 트리를 브라우저 JAR의 자체 파서와 대조한다(P22-16-h1). `browser/src/test/`의 TreeDump를 재사용한다. 제품과 제품 시험은 이 도구에 의존하지 않으며 외부 시험 자료는 저장소에 추가하지 않는다.

- 빌드: 브라우저 JAR을 만든 뒤 `tools/html5audit/build.sh` 또는 `tools\html5audit\build.bat`를 실행한다. 기본 JDK 6은 `JAVA6_HOME`으로 지정할 수 있다.
- 실행: `tools/html5audit/run.sh <tree-construction>` 또는 `tools\html5audit\run.bat <tree-construction>`. 조사할 `.dat` 파일 하나를 직접 줄 수도 있다. 고정 배포 JAR에는 `SWP_AUDIT_BROWSER_JAR` 및 `SWP_AUDIT_ENGINE_JAR` 경로를 쓴다.
- 입력: UTF-8 및 LF 구분자를 쓰는 html5lib-tests의 `#data`, `#errors`, `#document-fragment`, `#script-on`·`#script-off`, `#document` 형식이다. 원문과 예상 트리의 문자 참조에서 나온 실제 CR을 유지한다.
- 출력: UTF-8. 불일치마다 파일·줄·스크립트 플래그와 첫 차이를 출력한다. 마지막에 파일별 결과와 원본 사례·실행·통과·실패 수를 출력한다. 플래그가 없는 사례는 두 상태로 실행한다.
- 종료 코드: 0 전체 일치, 1 트리 불일치, 2 사용법·입력·빌드 경로 오류.
- 제약: 파일로 받은 트리만 확인한다. 파서 오류 메시지, 스크립트 실행, 토큰 전용 사례는 비교하지 않는다. 디렉터리 실행은 `pending-*.dat` 및 `scripted/`를 제외한다.
- 확인한 판본: html5lib-tests `80fc271eef6166e20232e53500717c666842e0e3` (2014-10-02). 2026-12-11에 Java 6 호환 webfetch를 Zulu 25에서 실행해 내려받았다. 도구는 JDK 6u45와 JRE 6u45에서 검증했다.

[고정 자료와 라이선스](https://github.com/html5lib/html5lib-tests/tree/80fc271eef6166e20232e53500717c666842e0e3)
