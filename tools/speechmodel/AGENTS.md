# speechmodel 작업 안내

P63-13-f2의 16 kHz 모노 영어 명령어 로컬 모델을 학습하고 화자 분리 결과를 확인한다. [Speech Commands 발췌본](https://storage.googleapis.com/download.tensorflow.org/data/mini_speech_commands.zip)의 SHA-256은 `49650F2341B26D886B46B3F4FB8FED59E30300B17550F1EE4A768B3106CF93A0`이다. 조회 및 이용 조건은 [Web Speech 구현 자료](../../docs/progress/webapi.md#web-speech-구현-자료-p63-13-e1f1)를 따른다.

- 소스는 `src/speechmodel/SpeechModel.java`다. Maven으로 브라우저 JAR을 만든 뒤 `build.bat` 또는 `build.sh`로 컴파일한다. 분석기와 모델 판독기는 JAR의 공개 클래스를 재사용한다.
- `run.bat <mini_speech_commands.zip> <output-model.bin.gz>` 또는 같은 인수의 `run.sh`를 실행한다. ZIP은 파일 시스템에 풀지 않는다. 도구가 출력 파일을 만들고, 표준 출력에 단어마다 학습·검증 수와 최상위·수용·정수용 수를 탭으로 구분해 기록한다. 출력 모델은 `KeywordRecognizer`가 읽는 버전 지정 gzip 바이너리다.
- 화자 표지의 Java String 해시 하위 3비트가 0이면 해당 화자의 모든 녹음을 검증에 사용한다. 나머지 화자의 벡터는 학습에 사용한다. 동일 소스와 Java에서 ZIP 순서와 무관하게 출력과 보고서가 재현되어야 한다.
- 사용법 오류 1, 입력 또는 생성 오류 2, 성공 0. 실제 실행 검증은 JRE 6u45를 사용한다. 훈련기나 원본 음성 파일은 제품 JAR에 넣지 않는다.
