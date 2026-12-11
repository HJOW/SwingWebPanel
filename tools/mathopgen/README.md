# MathML 연산자 표 생성 도구

MathML Core의 연산자 범주와 늘이기 방향을 읽어 브라우저가 쓰는 `MathOperatorData.java`를 만듭니다. 규격의 부록 B.1을 평문 UTF-8로 받은 파일과 조회 기록이 필요합니다. 디렉터리는 먼저 만듭니다.

Windows 예시입니다.

```bat
set WEBFETCH_JAVA_HOME=C:\Program Files\Java\zuu25
mkdir build\mathml
tools\webfetch\run.bat --text --out build\mathml\core.txt https://www.w3.org/TR/2025/CR-mathml-core-20250624/ 2> build\mathml\core.txt.meta
tools\mathopgen\build.bat
tools\mathopgen\run.bat build\mathml\core.txt build\mathml\core.txt.meta build\mathml
```

셸에서는 같은 순서로 `tools/webfetch/run.sh`, `tools/mathopgen/build.sh`, `tools/mathopgen/run.sh`를 사용합니다. 컴파일과 생성에는 JDK 6이 필요합니다. 기본 설치 경로가 다르면 `JAVA6_HOME`을 지정합니다.
