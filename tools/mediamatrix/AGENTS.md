# mediamatrix (AI용)

P64의 이미지·오디오·비디오 JAR와 P65의 WebAssembly JAR 조합을 배포용 JAR로 직접 검사한다. 제품 및 회귀 시험 클래스에 포함되지 않는다. Windows JDK/JRE 6u45에서 컴파일·실행한다.

Maven으로 검사할 배포용 JAR를 만든 뒤 `tools/mediamatrix/build.sh` 또는 `tools\mediamatrix\build.bat`로 검사 도구를 컴파일한다. `run.sh <이미지 0|1> <오디오 0|1> <비디오 0|1> [wasm 0|1]` 또는 `run.bat`에 실제 클래스 경로에 넣을 JAR 플래그를 순서대로 전달한다. 각 조합을 새 JVM에서 실행한다.

성공하면 조합과 Java 버전을 한 줄로 출력하고 종료 코드 0을 반환한다. 제품 검사 실패는 예외와 코드 1, 스크립트 인수 오류는 코드 2다.
