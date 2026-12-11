# vp9probgen

VP9 v0.7 §10.3–10.5에서 파레토 표와 기본 확률 자료를 생성한다. 입력은 [2017-02-22 규격 PDF](https://storage.googleapis.com/downloads.webmproject.org/docs/vp9/vp9-bitstream-specification-v0.7-20170222-draft.pdf)를 읽기 순서로 변환한 UTF-8 텍스트다. 2026-12-11에 `tools/webfetch`로 조회한 PDF의 SHA-256은 `92a5bc772d11572c2f119680998ee202e249d075469515fe43bbb7feb51b963`이다. 표가 있는 행을 UTF-8로 옮기는 데 pypdf 7.3.1의 텍스트 추출을 사용했다. Java 도구와 제품은 PDF 라이브러리에 의존하지 않는다.

`tools/vp9probgen/build.bat` 또는 `sh tools/vp9probgen/build.sh`로 빌드한다. `tools/vp9probgen/run.bat <spec.txt> <probabilities.dat> [scans.dat [quantizers.dat [filters.dat]]]` 또는 `sh tools/vp9probgen/run.sh <spec.txt> <probabilities.dat> [scans.dat [quantizers.dat [filters.dat]]]`로 생성한다. `JAVA6_HOME`으로 JDK 6 위치를 지정할 수 있다. 사용법 오류 또는 JDK 누락은 종료 코드 1이며 표 파싱과 입출력 실패는 예외와 0이 아닌 종료 코드로 전달한다.

출력은 항목당 한 바이트다. 오프셋 0부터 압축 헤더 확률 1,805개, 키 프레임 분할 48개, 키 프레임 휘도 900개, 키 프레임 색차 90개, 일반 색차 90개와 파레토 확률 1,024개를 배치한다. 출력의 SHA-256은 `986235698207a9d91d1d785986c81e8b0a4e5e239fbbbdf4d2d518dfbae2ba6a`이다. 제품 리소스는 `video/src/main/resources/org/duckdns/hjow/swingwebpanel/video/vp9/probabilities.dat`다.

JDK/JRE 6u45로 빌드와 생성 명령을 실행했다. Java 6 공개 API만 사용하며 제품 JAR과 단위 시험은 생성 도구 클래스에 의존하지 않는다.

세 번째 인수로 출력 파일을 지정하면 §10.1의 변환 주사 순열을 16비트 빅 엔디언으로 쓴다. 기본 4·8·16·32, 행 4·8·16, 열 4·8·16 순서다. 길이는 4,064바이트이며 SHA-256은 `1b97aa212e80b7eafd9bee4ec9ba3986f9b44f94ca7fe69f35fbde41c001e5d7`이다.

네 번째 인수를 지정하면 §8.6.1의 8·10·12비트 DC와 AC 양자화 표를 각각 256개 항목의 16비트 빅 엔디언으로 쓴다. 비트 깊이 순서로 DC와 AC가 이어진다. 길이는 3,072바이트이며 SHA-256은 `e5198787f02f7f5744d7ee3a585beb5975f42cb459c8af867d621dd36b2596aa`이다. 첫 1,024바이트의 8비트 데이터는 이전 출력(`c5f41fd31b1adf06252984d916b10d8478ea127cf0198c78bc5693490a4285c4`)과 일치한다. 2026-12-12에 JDK/JRE 6u45로 다시 생성해 비교했다.

다섯 번째 인수를 지정하면 §8.5.2.4의 일반·부드러움·선명함·쌍선형 보간 순서로 위상 16개의 8탭 계수를 쓴다. 각 항목에 64를 더해 부호 없는 바이트에 담는다. 길이는 512바이트이며 SHA-256은 `3c2f6fb5efc738582209c8947682c3beeb321a56767682ec58f1d76d063ee257`이다.
