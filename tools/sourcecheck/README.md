# sourcecheck - 소스 규칙 검사 도구

프로젝트 규칙을 자동으로 검사하는 도구입니다. 제품에 포함되지 않습니다.

검사 내용:

- 파일 인코딩: java/md/sh 는 UTF-8(BOM 없음), bat 는 MS949(UTF-8 한국어 혼입 금지, CRLF)
- 금지 API: `com.sun`/`sun` 패키지, JavaScript 엔진 연결(Rhino, Nashorn, `javax.script` 등), 외부 프로세스 실행, 네이티브 코드(JNI), Swing 내장 HTML 렌더러
- 네이티브/바이너리 파일(`.dll`, `.so`, `.c`, `.jar` 등)이 저장소에 들어갔는지
- Java 6 이후 구문/API(람다, 다이아몬드, try-with-resources 등) 사용 여부 (빠른 점검, 최종 증명은 JDK 6 컴파일)
- 모든 클래스/메서드/필드/상수의 영어+한국어 Javadoc
- 모든 반복문의 한국어 설명 주석
- 플랫폼 기본 인코딩에 기대는 파일 입출력

P68-02 예외는 저장소 루트의 `nativebridge/src/main/` 아래에 적용됩니다. `native/{common,windows,linux}/` 바로 아래의 C/C++ 소스와 헤더(c, cpp, h, hpp), `resources/native/windows-{x64,arm64}/swpbridge.dll`과 `resources/native/linux-{x64,arm64}/libswpbridge.so`를 허용합니다. `java/org/duckdns/hjow/swingwebpanel/nativebridge/NativeBridgeLoader.java`에서만 JNI 메서드와 `System.load`를 허용합니다. 다른 API 검사와 Java 6 검사는 그대로 적용합니다. 이 경로 검사는 바이너리 내용이나 기계 형식을 검증하지 않습니다.

P69-02-a1의 Windows 시스템 인코더 시험은 `nativebridge/src/test/native/windows/media_fixture.cpp` 한 파일만 허용합니다. 다른 네이티브 시험 파일은 거부합니다.

## 사용법

JDK 6 이 필요합니다(`C:\Program Files\Java\jdk1.6.0_45`, 다르면 `JAVA6_HOME` 지정).

```
tools\sourcecheck\build.bat
tools\sourcecheck\run.bat                   (기본 경로 전체 검사)
tools\sourcecheck\run.bat --only javadoc browser/src/main/java/org/duckdns/hjow/swingwebpanel/net
tools\sourcecheck\run.bat --selftest        (검사기 자체 시험)
```

위반은 `경로:줄: [규칙] 메시지` 로 출력되며 위반이 있으면 종료 코드 1 입니다.
정당한 예외 줄에는 `sourcecheck:allow` 를 주석으로 적습니다.

이미지·오디오·비디오와 PDF 모듈도 기본 검사 경로에 들어갑니다. 각 모듈의 시험 자료에는 네이티브 산출물 검사만 적용합니다. 브라우저 코드가 PDF 모듈을 실행 시 선택할 수 있도록 PDF 클래스의 컴파일 참조를 검사합니다.

## 주의

이 개발 환경의 입력 도구는 `\uXXXX` 를 실제 문자로 바꿔 저장합니다. 보이지 않는 문자나 줄바꿈이 소스에 섞이지 않도록
특수 문자는 `(char) 0x2028` 형태로 쓰고, 문자열에 `\u0041` 텍스트 자체를 담아야 하면 `"\\u0041"` 로 씁니다.
