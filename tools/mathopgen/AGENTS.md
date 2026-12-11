# mathopgen (AI용 문서)

MathML Core CR 2025-06-24 부록 B.1의 그림 24·25·28에서 P22-16-g3-b1의 연산자 사전을 생성한다. 제품과 시험은 생성 파일만 사용한다.

- 입력 첫째 인수는 UTF-8 텍스트다. 고정 주소는 `https://www.w3.org/TR/2025/CR-mathml-core-20250624/`이며 `tools/webfetch --text`의 출력 형식을 사용한다.
- 둘째 인수는 같은 조회의 webfetch stderr 메타데이터다. 도구의 `# source-url`과 `# retrieved` 값을 읽는다.
- 셋째 인수는 존재하는 출력 디렉터리다. 도구는 `MathOperatorData.java`에 13개 범주의 구간 725항목, ASCII 쌍 18개, 인라인 늘이기 축 246개를 UTF-8로 쓴다.
- 빌드는 `tools/mathopgen/build.sh` 또는 `toolsmathopgenuild.bat`이다. 실행은 같은 디렉터리의 `run.sh` 또는 `run.bat`에 세 인수를 넘긴다. JDK/JRE 경로는 `JAVA6_HOME`으로 바꿀 수 있다.
- 종료 코드 0은 성공, 1은 사용법 또는 실행 오류다. 입력 판본과 데이터 개수를 확인하고 나서 출력 파일을 쓴다.
- 2026-12-11에 Zulu 25의 webfetch가 고정 주소에서 200 응답을 받았다. `Last-Modified: Mon, 23 Jun 2025 21:29:10 GMT`이다. JDK 6u45로 컴파일하고 그 JRE에서 실행했다.

판본이 바뀌면 본문과 메타데이터를 함께 받아 범주·형식·개수를 대조한다. 생성한 Java 파일의 수정을 도구에 반영해야 다음 생성에서 유지된다.
