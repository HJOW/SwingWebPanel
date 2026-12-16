# intlcheck (AI용)

P63-13-g3-i2의 ECMA-402 스크립트 적합성을 확인한다. 독립 엔진 JAR를 빌드한 다음 JDK 6의 `build.bat` 또는 `build.sh`로 실행기를 빌드한다. `run.bat <test262.zip> [경로-부분문자열]` 또는 같은 인수의 `run.sh`를 실행한다.

공식 Test262 리비전 `6eec1ac9ee144dafd8f344d73a21f36bfc9f6755`의 ZIP을 입력으로 사용한다. 리비전은 2026-06-30 기준으로 선택했으며, 2026-12-16에 tools/webfetch와 JRE 25로 조회했다. [Test262 저장소](https://github.com/tc39/test262/tree/6eec1ac9ee144dafd8f344d73a21f36bfc9f6755)

별도 렐름에서 시험별 하네스와 선언한 includes를 읽고 일반 모드와 엄격 모드를 실행한다. 예외 기대 시험은 파싱·실행 단계와 오류 이름을 비교한다. 동기 스크립트 모드 대상이며 모듈, 비동기, 테스트 호스트 바인딩을 사용하는 파일과 적용 판본 이후의 `Temporal`, `Intl.Era-monthcode` 파일은 이유와 함께 SKIP을 출력한다. [TC39 국제화 제안 판본 기록](https://github.com/tc39/ecma402/wiki/Proposal-and-PR-Progress-Tracking)

출력은 실패·건너뜀별 파일 한 줄과 파일·이형별 최종 집계다. 종료 코드 0은 실행한 이형 통과, 1은 이형 실패, 2는 사용법 또는 입력 오류다. 원본 ZIP은 풀거나 수정하지 않는다. 제품은 이 도구 및 시험 자료에 의존하지 않는다. 실제 실행 JRE는 6u45다.
