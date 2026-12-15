# 별도 보관 코덱

기존 순수 Java AAC-LC 복호 구현과 AC-3·E-AC-3 공용 프레임 헤더 파서를 이 디렉터리에 보관합니다. 기본 SwingWebPanel과 데스크톱 배포판은 이 형식을 지원하지 않습니다. 루트 Maven 빌드는 이 서브프로젝트를 컴파일하거나 배포 파일에 넣지 않습니다.

개발 검증용 JAR가 필요하면 루트에서 `mvn -B -pl browser -am -DskipTests package`를 실행해 브라우저 JAR를 만든 뒤, Windows에서는 `commercialCodecs\build.bat`, Linux에서는 `sh commercialCodecs/build.sh`를 실행합니다. JDK 6 위치는 `JAVA6_HOME`으로 줄 수 있습니다. 출력 파일은 `commercialCodecs/build/swingwebpanel-commercial-codecs.jar`입니다.

전용 시험에는 브라우저와 엔진의 Maven 시험 클래스 및 리소스가 필요합니다. Windows PowerShell에서 루트 기준으로 실행하는 예입니다.

```powershell
$javac = Join-Path $env:JAVA6_HOME 'bin\javac.exe'
$java = Join-Path $env:JAVA6_HOME 'bin\java.exe'
$cp = 'commercialCodecs/build/swingwebpanel-commercial-codecs.jar;browser/target/swingwebpanel.jar;browser/target/test-classes;engine/target/test-classes'
New-Item -ItemType Directory -Force commercialCodecs/build/test-classes | Out-Null
$sources = Get-ChildItem commercialCodecs/src/test/java -Recurse -Filter '*.java'
& $javac -source 1.6 -target 1.6 -encoding UTF-8 -cp $cp -d commercialCodecs/build/test-classes $sources.FullName
& $java -cp "commercialCodecs/build/test-classes;$cp" org.duckdns.hjow.swingwebpanel.testing.TestRunner `
  org.duckdns.hjow.swingwebpanel.media.audio.aac.AacDecoderTest `
  org.duckdns.hjow.swingwebpanel.media.audio.reference.AacReferenceDecodeTest `
  org.duckdns.hjow.swingwebpanel.media.audio.ac3.DolbyDigitalHeaderTest
```

Linux에서도 동일한 JDK 6 명령을 사용하며 클래스패스의 구분자는 `:`입니다. AAC 참조 시험은 자신의 JVM에서만 디코더를 명시적으로 등록합니다. [AAC 배포 조건 조사](../docs/progress/html5test.md#aac-라이선스-조사-p63-09-a-2026-12-15)
