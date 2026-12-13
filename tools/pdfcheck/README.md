# PDF 렌더링 검증

SwingWebPanel의 PDF 엔진으로 한 쪽을 PNG로 그리거나 여러 쪽의 표시 시간을 측정할 수 있습니다. 비교 모드에서는 제품 PNG와 별도로 만든 PNG의 화소 오차를 확인합니다.

먼저 Maven으로 제품을 빌드한 뒤 아래 명령을 실행합니다. JDK 6이 기본 위치에 없다면 JAVA6_HOME에 설치 경로를 지정합니다.

~~~sh
tools/pdfcheck/build.sh
tools/pdfcheck/run.sh render sample.pdf 1 144 actual.png
pdftoppm -f 1 -l 1 -cropbox -r 144 -png -singlefile sample.pdf expected
tools/pdfcheck/run.sh compare actual.png expected.png 2 40
tools/pdfcheck/run.sh measure sample.pdf 72 1 20
~~~

~~~bat
tools\pdfcheck\build.bat
tools\pdfcheck\run.bat render sample.pdf 1 144 actual.png
tools\pdfcheck\run.bat compare actual.png expected.png 2 40
tools\pdfcheck\run.bat measure sample.pdf 72 1 20
~~~

쪽 번호는 1부터 시작합니다. 마지막 예시는 20쪽 이상인 문서가 필요합니다. Poppler는 참조 PNG를 만드는 예시이며, 비교와 측정에는 Java 6과 제품 JAR를 사용합니다.

비교 명령의 마지막 숫자 두 개는 성분별 허용 차이와 그 한도를 초과해도 되는 화소 수입니다. 예제의 2와 40은 절차를 보여 주는 값이므로 검사할 표본에 맞게 설정합니다. 비교가 통과하면 종료 코드 0, 치수나 허용치가 맞지 않으면 1, 파일을 읽을 수 없거나 인수가 잘못되면 2를 반환합니다.

측정의 첫 표시 시간은 파일 열기를 포함합니다. 풀마다 기록한 최대 힙 사용량을 더하므로 한 순간에 사용한 정확한 힙 크기와는 차이가 날 수 있습니다.

독립 뷰어의 인쇄는 `tools/pdfcheck/run.sh print-ps sample.pdf sample.ps` 또는 `tools\pdfcheck\run.bat print-ps sample.pdf sample.ps`로 확인합니다. 기존 출력 파일이 있으면 다른 이름을 지정합니다. JRE PostScript 스트림 서비스가 쪽마다 요청한 원본 용지 크기를 내보냅니다. 외부에서 Ghostscript를 사용하는 경우 `gs -dBATCH -dNOPAUSE -dAutoRotatePages=/None -sDEVICE=pdfwrite -sOutputFile=sample-output.pdf sample.ps`로 PDF를 만들 수 있습니다. Windows에서 Ghostscript의 콘솔 실행 파일 이름은 `gswin64c.exe`입니다.
