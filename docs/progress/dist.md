# P56. 데스크톱 앱 배포판

## 구성과 빌드

- `desktopapp/dist.bat`와 `desktopapp/dist.sh`는 저장소 루트에서 Maven의 `desktop-dist` 및 `desktop-video` 프로필로 `verify`를 실행한다. 기존 JDK 6 경로 검사, 컴파일, 회귀 시험과 실행 JAR smoke 시험을 거친다. Maven 자체는 JDK 8 이상에서 실행한다.
- 실행 JAR의 기존 조립 서술자는 그대로 사용한다. 별도 조립 서술자에서 Maven의 `project.version`으로 디렉터리와 압축 파일 이름을 결정한다. 두 압축 파일은 `desktopapp/target/dist/` 아래의 `swingwebpanel-desktopapp-<버전>-windows.zip` 및 `swingwebpanel-desktopapp-<버전>-linux.tar.gz`이다.
- 두 압축 파일의 최상위는 `swingwebpanel-desktopapp-<버전>/`이다. 그 아래에 `swingwebpanel-desktopapp.jar`, 두 런처, 한국어 사용 안내, `LICENSE`, 제3자 고지 파일을 넣는다. sh는 LF와 0755, bat는 MSWIN949와 CRLF를 사용한다.
- 이 경로로 만든 배포판에는 TLS와 선택 비디오 모듈을 넣는다. 비디오 재생은 현재 앱 설정에 따라 기본 꺼짐이다. 단일 실행 JAR를 쓰므로 P62에서 PDF 모듈을 선택 프로필의 실행 JAR에 넣고 앱 설정으로 제어한다.
- 런처는 자기 위치에서 JAR를 찾고 현재 디렉터리를 유지한다. PATH의 Java를 우선 사용하고 없으면 `JAVA_HOME`을 확인한다. 둘 다 없으면 표준 오류에 한국어와 영어 안내를 쓰고 1을 반환한다. Windows는 콘솔에서 오류와 종료 코드를 볼 수 있도록 `java.exe`를 사용한다.

## 검증 기준

두 형식의 경로, 고지, 실행 JAR의 바이트, 런처의 인코딩과 줄 끝, tar의 실행 모드를 확인한다. Windows cmd와 POSIX 셸에서 PATH·JAVA_HOME·Java 미설치, 공백과 한글이 섞인 경로, 인수 및 종료 코드 전달을 검증하고 압축을 푼 JAR의 `--smoke`를 Java 6과 이후 JRE에서 실행한다.
