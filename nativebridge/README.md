# SwingWebPanel nativebridge

저장소 루트에서 `mvn -B -o -Pnativebridge -pl nativebridge -am verify`를 실행하면 선택 JAR가 `nativebridge/target/swingwebpanel-nativebridge.jar`에 생성됩니다. 처음 빌드하는 PC에서는 필요한 Maven 플러그인을 받도록 `-o`를 빼십시오. Java 클래스는 JDK 6으로 빌드합니다. 기본 Maven 구성에서는 이 모듈을 만들지 않습니다.

## 네이티브 파일 다시 만들기

- Windows에서 Visual Studio의 x64·ARM64 C++ 빌드 도구와 Windows SDK를 설치한 뒤 `nativebridge\build.bat`를 실행합니다. Visual Studio 루트는 `VSROOT`, JDK 6은 `JAVA6_HOME`으로 지정할 수 있습니다. MSVC 14.52와 JDK 6u45의 JNI 헤더로 두 DLL을 빌드했습니다.
- Linux에서 x86_64와 aarch64용 GCC, 해당 libc 개발 파일과 JNI 헤더를 준비하고 `sh nativebridge/build.sh`를 실행합니다. `CC_X64`, `CC_ARM64`로 컴파일러를 지정합니다. 기본 JDK는 `JAVA6_HOME` 또는 `/usr/lib/jvm/java-6-openjdk`입니다. 다른 JDK의 Linux 헤더를 사용하려면 `JNI_HOME`을 직접 지정합니다. WSL Ubuntu 26.04에서 GCC 15와 OpenJDK 17 헤더로 두 SO를 빌드했습니다.

```sh
JNI_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
CC_X64=x86_64-linux-gnu-gcc-15 CC_ARM64=aarch64-linux-gnu-gcc-15 \
sh nativebridge/build.sh
```

두 스크립트는 `src/main/resources/native/`의 해당 OS 파일만 갱신합니다. 소스 변경 뒤에는 영향을 받는 모든 대상을 다시 빌드하십시오. Maven은 네 파일의 SHA-256 목록을 생성하고 JAR 안에서 경로·중복·헤더·해시를 검사합니다. 이 검사는 패키징 오류를 감지하며 배포자 인증은 별도로 필요합니다. 코덱은 포함하지 않습니다. [실기 조건과 검증 기록](../docs/progress/nativebridge.md)을 참고하십시오.
