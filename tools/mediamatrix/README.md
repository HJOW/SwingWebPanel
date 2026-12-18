# 선택형 모듈 JAR 검사

Maven으로 제품 JAR를 만든 후 `tools/mediamatrix/build.sh` 또는 `tools\mediamatrix\build.bat`를 실행한다. 이어서 `tools/mediamatrix/run.sh 1 0 0` 또는 `tools\mediamatrix\run.bat 1 0 0`을 실행하면 기본 브라우저에 이미지 JAR만 추가한 구성을 검사한다.

숫자는 순서대로 이미지, 오디오, 비디오 JAR의 유무이며, 네 번째 숫자(생략하면 0)는 WebAssembly JAR의 유무다. WebAssembly는 문서와 Worker에서 작은 모듈을 실행해 확인한다. 검사는 JDK 6의 Java를 사용하며 결과에 설치 조합과 Java 버전을 표시한다. 기본 및 선택 파일을 읽고 Swing 페이지, Canvas, Web Audio와 WebM 프레임을 검사한다. 실제 사운드 장치를 열지 않는다.
