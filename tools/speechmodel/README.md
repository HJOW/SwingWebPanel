# 음성 명령어 모델 만들기

이 도구는 입력받은 [Google Speech Commands 발췌 자료](https://storage.googleapis.com/download.tensorflow.org/data/mini_speech_commands.zip)로 미국 영어의 짧은 명령어 모델을 학습합니다. 여덟 단어의 음성 특징을 여러 원형으로 요약하고 학습에 쓰지 않은 화자의 발음으로 평가합니다. 원본 음성은 생성 모델에 포함되지 않습니다.

JDK 6이 필요합니다. 저장소 루트에서 다음 명령을 실행하세요.

```bat
mvn -B -o -pl browser -am -DskipTests package
tools\speechmodel\build.bat
tools\speechmodel\run.bat build\mini_speech_commands.zip build\keyword-model.bin.gz
```

Unix 계열 환경에서는 `tools/speechmodel/build.sh`와 `tools/speechmodel/run.sh`에 같은 인수를 사용합니다. 출력표에서 `top1`은 가장 가까운 후보가 정답인 수, `accepted`는 거부 기준을 통과한 수, `accepted_correct`는 그중 정답인 수입니다. [데이터 출처와 이용 조건](../../docs/progress/webapi.md#web-speech-구현-자료-p63-13-e1f1)
