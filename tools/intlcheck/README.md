# intlcheck

공식 Test262의 국제화 시험을 SwingWebPanel의 독립 JavaScript 엔진과 JRE 6에서 실행합니다. 시험 자료는 로컬에 내려받아 사용합니다. [Test262 지정 리비전](https://github.com/tc39/test262/tree/6eec1ac9ee144dafd8f344d73a21f36bfc9f6755)

먼저 `engine/target/swingwebpanel-js.jar`를 빌드합니다. Windows에서는 다음 명령으로 전체 국제화 시험 또는 이름이 포함된 시험을 실행합니다.

```bat
tools\intlcheck\build.bat
tools\intlcheck\run.bat build\p63-test262.zip
tools\intlcheck\run.bat build\p63-test262.zip NumberFormat
```

Linux에서는 같은 디렉터리의 `build.sh`와 `run.sh`를 사용합니다. 실행기는 실패하거나 건너뛴 파일의 이름과 이유를 표시한 뒤 집계를 인쇄합니다. 0은 실행한 시험의 통과, 1은 시험 실패, 2는 입력 오류입니다.

시험 기준은 ECMA-402 제13판입니다. 다음 판본의 `Temporal`과 `Intl.Era-monthcode` 표지가 붙은 파일은 건너뜁니다. [TC39 국제화 제안 판본 기록](https://github.com/tc39/ecma402/wiki/Proposal-and-PR-Progress-Tracking)
