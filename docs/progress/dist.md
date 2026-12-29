# P56. 데스크톱 앱 배포판

## 구성과 빌드

[독립 빌드](../../nativebridge/README.md)로 같은 버전의 JAR를 로컬 Maven 저장소에 설치한다. 배포 스크립트는 모듈을 빌드하지 않는다. `SWP_NATIVEBRIDGE=1`을 지정할 때만 `desktop-nativebridge` 의존성 프로필을 추가한다. 예를 들어 Windows에서 `set SWP_NATIVEBRIDGE=1`을 실행한 뒤 `desktopapp\dist.bat`을 실행하거나, 셸에서 `SWP_NATIVEBRIDGE=1 sh desktopapp/dist.sh`를 실행한다. 두 스크립트 모두 기존 선택 미디어·PDF·WebAssembly 구성을 유지한다. 배포용 기본 실행 JAR는 `lib/swingwebpanel-nativebridge.jar`를 매니페스트로 참조하며, 연결 모듈은 독립 파일로 제공한다. 단일 앱 JAR에는 네이티브 파일을 풀어 넣지 않는다.

- `desktopapp/dist.bat`와 `desktopapp/dist.sh`는 저장소 루트에서 Maven의 `desktop-dist`, `desktop-image`, `desktop-audio`, `desktop-video`, `desktop-pdf`, `desktop-wasm` 프로필로 `verify`를 실행한다. JDK 6 경로 검사, 컴파일, 회귀 시험과 실행 JAR smoke 시험을 거친다. Maven 자체는 JDK 8 이상에서 실행한다.
- 조립 서술자는 `project.version`으로 `desktopapp/target/dist/`의 `swingwebpanel-desktopapp-<버전>-windows.zip` 및 `swingwebpanel-desktopapp-<버전>-linux.tar.gz`를 만든다. 두 압축에는 `swingwebpanel-desktopapp-<버전>/` 아래에 `swingwebpanel-desktopapp.jar`, 두 런처, 한국어 안내, `LICENSE`, 제3자 고지를 넣는다. sh는 LF와 0755, bat는 MSWIN949와 CRLF다.
- 기본 실행 JAR에는 브라우저와 TLS 등이 들어간다. 선택 이미지·오디오·비디오·PDF·WebAssembly 모듈은 `lib/`에 넣고 실행 JAR의 매니페스트에서 연결한다. 배포 프로필을 고르거나 압축을 푼 폴더의 JAR를 빼서 조합을 변경할 수 있다. 비디오와 PDF는 공급자가 있으면 기본 켜짐이며 앱 설정으로 제어한다. 저장한 비디오 설정은 업그레이드 후에도 유지한다(P63-02). Adobe CMap·Unicode·글리프 라이선스를 `licenses/`에 둔다.
- 런처는 자기 위치에서 JAR를 찾고 현재 디렉터리를 유지한다. PATH의 Java를 우선 사용하고 없으면 `JAVA_HOME`을 확인한다. 둘 다 없으면 표준 오류에 한국어와 영어 안내를 쓰고 1을 반환한다. Windows는 콘솔에서 오류와 종료 코드를 볼 수 있도록 `java.exe`를 사용한다.

## P75-03 검증 (2026-12-29)

- Windows에서 `desktopapp\dist.bat -o -Dtest.filter=Bridge`, Git Bash에서 `SWP_NATIVEBRIDGE=1 sh desktopapp/dist.sh -o -Dtest.filter=Bridge`를 실행했다. 두 구성의 Windows zip과 Linux tar.gz 조립 및 집중 시험을 통과했다.
- 압축을 풀고 두 기본 앱 JAR의 매니페스트 참조와 네이티브 파일 부재, 고지 파일을 확인했다. 선택 구성의 lib에만 브리지 JAR가 있고 SHA-256은 모듈 빌드 출력과 같았다. `NativeLibraryImage`로 네 대상과 해시를 다시 확인했다. 현재 브리지에 포함한 네이티브 코드는 ABI 조회뿐이며 코덱은 포함하지 않는다.
- 기본판, 선택판, 선택판에서 브리지만 제외한 구성으로 각각 런처에 `--smoke`를 전달했다. Windows x64 JRE 6u45에서 bat 세 건, WSL Ubuntu 26.04 x64 OpenJDK 17 헤드리스에서 sh 세 건 모두 종료 0이다. 실제 미디어와 GPU는 P75-04에서 다시 검증한다.

## 검증 기준

두 형식의 경로, 고지, 실행 JAR의 바이트, 런처의 인코딩과 줄 끝, tar의 실행 모드를 확인한다. Windows cmd와 POSIX 셸에서 PATH·JAVA_HOME·Java 미설치, 공백과 한글이 섞인 경로, 인수 및 종료 코드 전달을 검증하고 압축을 푼 JAR의 `--smoke`를 Java 6과 이후 JRE에서 실행한다.

실제 Linux의 빌드와 배포 런처, 미디어 조합 확인은 LNX-01에서 함께 실행한다. [Linux 실기 검증 순서](linux-verification.md)

## P65-04-c02 배포 아카이브 기록 (2026-12-19)

- 기본 구성(`desktop-dist`와 이미지·오디오·비디오·PDF, wasm 없음)과 선택 구성(`dist.bat`과 같은 전체 프로필)의 zip·tar.gz를 각각 만들어 확인했다. 결과와 실행 기록은 [WebAssembly 기록](webassembly.md#p65-04-c01-전체-maven-회귀-2026-12-19)에 있다.
- 선택 구성에만 `lib/swingwebpanel-wasm.jar`가 있다. 기본 구성의 앱 JAR 매니페스트 `Class-Path`에는 이 항목이 남는다. 파일이 없어도 `--smoke`는 JDK 6에서 통과한다. 이 항목을 빼는 빌드 조립 변경은 하지 않았다.
- 이 PC에는 `NoDefaultCurrentDirectoryInExePath=1`이 설정되어 있어 cmd에서 `swingwebpanel.bat`을 이름만으로 실행하지 못한다. `.\swingwebpanel.bat`으로 실행한다.

## P64-05 이후 Windows 배포 재검증 (2026-12-16)

Windows의 JDK/JRE 6u45로 선택 미디어·PDF 모듈을 포함한 `clean verify`와 데스크톱 JAR 시작 검사를 통과했다. P65 제외를 위해 `-pl "!wasm"`을 사용했다. 기본 Maven 회귀 6,675건 통과, 0건 실패, 46건 건너뜀이다. 선택 클래스패스, 헤드리스 및 Windows Robot 추가 실행으로 건너뛴 44건이 통과했다. Java Sound 믹서가 없어 출력 시험 2건을 확인하지 못했다.

Windows ZIP을 공백과 한글이 있는 폴더에 풀고 `lib/`의 네 선택 JAR SHA-256을 각 Maven 산출물과 대조했다. JRE 6의 PATH 우선 및 JAVA_HOME 대체 실행이 각각 `desktopapp smoke ok`를 반환했다. 두 경로에 Java가 없으면 설치 안내와 종료 코드 1을 확인했다. 독립 JAR의 이미지·오디오·비디오 8개 조합의 실행도 성공했다. Linux용 tar.gz는 생성했고 Linux 실행 검증은 LNX-01에 기록한다. 로그는 `build/p64-05-windows-verify.log`, `build/p64-05-windows-zip.log`, `build/p64-05-windows-matrix.log`다.

## P64-04 선택형 미디어 배포 검증 (2026-12-16)

JRE 6u45 Maven 전체 회귀 6,646건 통과, 실패 0건, 건너뜀 65건. 최종 ZIP과 tar.gz의 19개 파일 SHA-256 및 네 선택 JAR의 제품 원본 일치를 확인했다. Windows 명령 프롬프트와 Git Bash에서 압축을 푼 런처로 실행했고 tar의 sh는 0755였다. 독립 제품 JAR 8개 조합과 두 압축의 전체 미디어 조합이 통과했다. 로그는 `build/p64-full-maven.log`, `build/p64-final-dist-audit.log`다. Linux 실기는 [LNX-01](linux-verification.md)에서 수행한다.

## P62-04-c PDF 모듈 배포 (2026-12-13)

Windows 배포 스크립트를 `-o -Dtest.filter=desktopapp`으로 실행해 JRE 6 데스크톱 시험 73건과 실행 JAR smoke를 통과했다(독립 TLS 서버 설정이 없는 2건 건너뜀). 두 압축 파일의 JAR이 조립 JAR과 SHA-256으로 같고 PDF·비디오 공급자가 있으며 Adobe 라이선스 3개가 원본과 같은지 확인했다. 압축을 푼 Windows 배치와 Git for Windows bash의 sh 런처는 JRE 6에서 각각 smoke를 통과했고 tar의 sh 실행 모드는 0755였다.

Git for Windows bash에서 `desktopapp/dist.sh -o -DskipTests`도 성공했으며, 생성한 두 압축의 JAR과 최신 고지를 다시 비교했다. 이 실행은 시험과 smoke를 생략했다. Linux 커널과 Linux JRE에서의 재검증은 이전 P56과 같이 수행하지 못했다. 로그는 `build/p62-dist-windows.log`, `build/p62-dist-posix.log`다.

WebP 애니메이션 합성 고지에 포함한 라이선스 원문은 2026-12-13에 `tools/webfetch`를 JRE 25에서 실행해 받았다. [libwebp v1.6.0 COPYING](https://raw.githubusercontent.com/webmproject/libwebp/v1.6.0/COPYING)

## 2026-12-13 검증 결과

- Windows 명령 프롬프트에서 `desktopapp\dist.bat -o "-Dtest.filter=desktopapp"`로 ZIP과 tar.gz를 생성했다. POSIX 쪽은 Git for Windows에서 `desktopapp/dist.sh -o`로 전체 빌드했다. JRE 6u45 회귀 5,648건 통과, 실패 0건, 건너뜀 40건이다. 건너뛴 사례는 독립 서버·선택 모듈·외부 시험 벡터의 설정 조건에 해당한다. 로그는 `build/p56-dist-windows.log`, `build/p56-dist-posix.log`에 있다.
- 두 압축 파일의 항목 10개와 압축을 푼 파일의 SHA-256 일치, 실제 비디오 JAR와의 일치, tar의 0755와 사용자·그룹 ID 0을 확인했다. `tools/sourcecheck`는 압축 해제한 양쪽의 bat·sh·한국어 안내 3파일씩에서 인코딩 위반 0건을 보고했다.
- 공백·한글이 든 위치에서 두 런처의 PATH(Zulu 25)과 `JAVA_HOME`(JRE 6u45)으로 `--smoke`가 통과했다. Java가 없을 때 두 런처의 안내와 종료 1, 공백·앰퍼샌드를 포함한 두 인수와 Java 종료 코드 37 전달을 각각 확인했다.
- 호스트 WSL은 `HCS/ERROR_NO_SYSTEM_RESOURCES`로 시작하지 못했다. sh 검증은 Git for Windows의 bash와 dash에서 수행했다. Linux 커널과 Linux JRE 실행은 확인하지 못했다.

## 2026-12-29 선택형 nativebridge 재검증

루트와 nativebridge를 차례대로 Maven 로컬 저장소에 설치한 뒤 0.5.0 배포판을 만들었다. 앞선 전체 회귀와 분리해 배포 스크립트에는 `-o "-Dtest.filter=Bridge"`를 전달했다.

| 구성 | 명령 및 환경 | Windows ZIP 바이트 | Linux tar.gz 바이트 |
| --- | --- | ---: | ---: |
| 기본 | `SWP_NATIVEBRIDGE=0`, `desktopapp\dist.bat` | 21,752,985 | 21,742,975 |
| 브리지 포함 | `SWP_NATIVEBRIDGE=1`, Git for Windows의 bash로 `desktopapp/dist.sh` | 22,053,882 | 22,043,133 |

- 네 압축에서 실행 JAR의 매니페스트와 라이선스 안내를 확인했다. 실행 JAR에 브리지 클래스나 네이티브 파일이 들어 있지 않다. 기본 배포는 브리지 JAR가 없으며, 선택 배포의 `lib/swingwebpanel-nativebridge.jar`는 단독 빌드 결과와 SHA-256이 같다. JRE 6으로 내부 네 라이브러리도 재검사했다.
- 각 OS의 기본 배포, 선택 배포, 선택 배포에서 브리지 JAR만 제외하고 압축을 푼 경우를 별도 경로에서 실행했다. Windows x64 JRE 6u45의 `swingwebpanel.bat --smoke`와 Ubuntu 26.04 WSLg x64 JRE 17의 `swingwebpanel.sh --smoke`가 각각 3/3 통과했다. Linux 선택 실행에서 DRI3 경고가 있었다. 실제 가속 화소와 장치 식별은 [별도 GPU 시험](nativebridge.md)에서 확인했다.
- 같은 브라우저로 JRE 6u45에서 BlankPageExample 및 ConsoleExample은 창을 표시해 자동 종료까지 확인했다. DownloadPopupExample, EditingExample, EngineExample, MessageExample, script.ScriptEngineExample, StaticPageExample은 headless로 실행했다. 여덟 예제의 `--smoke`가 모두 성공했다.
