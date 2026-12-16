# unicodegen

ECMAScript 식별자·정규식의 Unicode 범위, 문자열 대소문자 변환과 정규화에 필요한 Unicode 18.0.0 매핑을 Java 소스로 생성합니다.

## 빌드

```bat
tools\unicodegen\build.bat
```

JDK 6 경로는 `JAVA6_HOME`으로 바꿀 수 있으며 기본값은 `C:\Program Files\Java\jdk1.6.0_45`입니다.

## 실행

```bat
tools\unicodegen\run.bat C:\path\to\ucd18 engine\src\main\java\org\duckdns\hjow\swingwebpanel\js\text\UnicodePropertyData.java
```

입력 디렉터리에 [AGENTS.md](AGENTS.md)에 열거한 Unicode 18.0.0 파일을 모읍니다. 결과를 위 경로에 두고 엔진을 빌드합니다.

정규화의 원본 적합성 자료를 모두 검사하려면 같은 판본의 `NormalizationTest.txt`와 JDK 6으로 컴파일한 시험 클래스가 필요합니다. 전체 실행 명령은 [AGENTS.md](AGENTS.md#정규화-적합성-시험)에 있습니다.
정규식 이모지 전용 속성에는 프로젝트의 예외 EXC-15가 적용됩니다.

`Intl.Segmenter`의 텍스트 경계 표를 다시 만들려면 Unicode 18.0.0의 글자·단어·문장 속성 파일과 `DerivedCoreProperties.txt`, `emoji-data.txt`를 같은 입력 디렉터리에 둡니다. 원본 적합성 시험 실행법은 [AGENTS.md의 텍스트 경계 표](AGENTS.md#텍스트-경계-표)에 있습니다.

```bat
tools\unicodegen\run.bat --segment C:\path\to\ucd18 engine\src\main\resources\org\duckdns\hjow\swingwebpanel\js\text\boundaries.tsv
```

TURN 자격 증명용 자료를 다시 만들려면 Unicode 18.0.0의 `HangulSyllableType.txt`와 `extracted/DerivedJoiningType.txt`를 같은 입력 디렉터리에 둡니다.

```bat
tools\unicodegen\run.bat --turn C:\path\to\ucd18 browser\src\main\java\org\duckdns\hjow\swingwebpanel\net\rtc\turn\TurnUnicodeData.java
```

PDF 암호의 SASLprep 자료를 다시 만들려면 [RFC 3454 텍스트](https://www.rfc-editor.org/rfc/rfc3454.txt)를 `tools/webfetch`로 받은 뒤 다음 명령을 저장소 루트에서 실행합니다.

```bat
tools\unicodegen\run.bat --saslprep build\rfc3454.txt pdf\src\main\java\org\duckdns\hjow\swingwebpanel\pdf\PdfStringprepData.java
```

ECMA-402의 로케일 별칭, likelySubtags, 지역별 선호도, 목록 서식 템플릿, 복수형 규칙, 축약 자릿수, 상대 시간 템플릿 및 숫자 패턴은 CLDR 48.0을 받아 저장소 루트에서 생성합니다. 시간대 조회 자료도 생성하려면 IANA tzdb 2026c 압축에서 `zone.tab`을 꺼냅니다. 재배포 시 CLDR 압축의 `LICENSE`를 `engine/src/main/resources/META-INF/LICENSE-cldr.txt`에 둡니다. [CLDR 48.0 core.zip](https://unicode.org/Public/cldr/48/core.zip), [IANA tzdb 2026c](https://data.iana.org/time-zones/releases/tzdata2026c.tar.gz)

```bat
tools\unicodegen\run.bat --cldr build\core.zip engine\src\main\resources\org\duckdns\hjow\swingwebpanel\js\builtins\intl\locale.tsv build\zone.tab
```

생성 표에는 NumberFormat이 사용하는 숫자 체계별 기호와 십진·백분율·통화·단위·축약·범위의 서식 자료도 포함됩니다. DisplayNames의 언어·지역 등 이름은 같은 디렉터리의 `display-names.tsv`에, DateTimeFormat의 날짜·시간 패턴, 달력 기호와 시간대 별칭은 `date-formats.tsv`에 생성됩니다.

이름 시간대의 전환과 오프셋은 `tzif-2026c.zip`에서 읽습니다. IANA 2026c 자료가 포함된 `tzdata` 2026.3 휠을 받아 Java 6 도구로 다시 묶습니다. 두 배포 고지는 `engine/src/main/resources/META-INF/LICENSE-tzdata.txt`에 둡니다. [PyPI tzdata 2026.3](https://pypi.org/project/tzdata/2026.3/)

```bat
tools\unicodegen\run.bat --tzif build\tzdata-2026.3-py2.py3-none-any.whl engine\src\main\resources\org\duckdns\hjow\swingwebpanel\js\builtins\intl\tzif-2026c.zip
```

