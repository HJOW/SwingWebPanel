# unicodegen (AI용)

## 목적

Unicode 18.0.0 UCD의 일반 범주·Script·Script_Extensions·이진 속성, 대소문자와 정규화 매핑을 ECMAScript 식별자, 문자열 변환 및 정규식 엔진이 공유하는 표로 만든다.
계획 항목은 P29-02-g와 P29-10-d1이다.

## 입력과 출력

입력 디렉터리에는 `ReadMe.txt`, `UnicodeData.txt`, `Scripts.txt`, `ScriptExtensions.txt`, `PropList.txt`,
`DerivedCoreProperties.txt`, `DerivedNormalizationProps.txt`, `DerivedBinaryProperties.txt`, `PropertyAliases.txt`,
`PropertyValueAliases.txt`, `SpecialCasing.txt`, `CaseFolding.txt`를 둔다. 배포본의 `extracted/DerivedBinaryProperties.txt`를 같은 디렉터리에 놓는다.
출력 `UnicodePropertyData.java`는 엔진의 `org.duckdns.hjow.swingwebpanel.js.text` 패키지에 둔다.
Unicode 18.0.0 배포본을 2026-11-26에 조회했다. 원본은 [Unicode Character Database](https://www.unicode.org/Public/18.0.0/ucd/)에 있다.
ECMA-262 제17판 표에서 허용하는 속성과 정확한 별칭만 생성한다. 이모지 전용 속성에는 EXC-15가 적용된다.
대소문자 자료에는 로케일 독립 전체 매핑과 단순 접기(C, S 상태)를 넣는다. 어말 시그마의 문맥 판정은 엔진에서 처리한다.
정규화 자료에는 `UnicodeData.txt`의 0이 아닌 결합 클래스, 정준·호환 분해 및 재조합 쌍을 넣는다. 재조합에서는 `DerivedNormalizationProps.txt`의 `Full_Composition_Exclusion`을 적용한다.

## 빌드와 실행

- Java 6 소스: `tools/unicodegen/src/unicodegen/UnicodeGen.java`
- 빌드: `tools/unicodegen/build.sh` 또는 `tools\unicodegen\build.bat`
- 실행: `tools/unicodegen/run.sh <ucd-directory> <output-java>`
- 종료 코드 0 성공, 1 사용법 오류, 2 입력/출력 오류.
- 실제 실행 JRE: JDK 6u45 (`java version "1.6.0_45"`).

제품과 시험은 이 도구 클래스를 사용하지 않는다. 생성 소스만 제품 JAR에 들어간다.

## 텍스트 경계 표

`tools/unicodegen/run.bat --segment <ucd-directory> <boundaries.tsv>` 또는 같은 인수의 `run.sh`는 Unicode 18.0.0의 `auxiliary/GraphemeBreakProperty.txt`, `WordBreakProperty.txt`, `SentenceBreakProperty.txt`, `DerivedCoreProperties.txt`, `emoji/emoji-data.txt`를 입력 디렉터리 바로 아래에서 읽는다. 출력은 속성 표, 16진수 시작, 끝, 속성 값의 탭 구분 UTF-8 자료다. 엔진의 `org/duckdns/hjow/swingwebpanel/js/text/boundaries.tsv`에 둔다. JDK 6u45에서 생성했다. [Unicode 18.0.0 UCD](https://www.unicode.org/Public/18.0.0/ucd/)

적합성 검사에는 같은 판본의 `auxiliary/GraphemeBreakTest.txt`, `WordBreakTest.txt`, `SentenceBreakTest.txt`를 입력 디렉터리에 둔다. 엔진을 빌드한 뒤 JRE 6u45에서 `org.duckdns.hjow.swingwebpanel.js.text.TextBoundariesTest <ucd-directory>`를 실행한다. 클래스 경로는 `engine/target/classes`와 `engine/target/test-classes`다. 도구와 검사 자료는 2026-12-16에 조회했다.

## TURN 자격 증명용 유니코드 자료

`tools/unicodegen/run.bat --turn <ucd-directory> <output-java>`는 같은 Unicode 18.0.0 판본의 `DerivedJoiningType.txt`와 `HangulSyllableType.txt`를 읽는다. 첫 파일은 공식 UCD의 `extracted/` 아래에 있다. 두 파일을 2026-12-13에 `tools/webfetch`로 내려받았고, Java 6u45에서 `browser/src/main/java/org/duckdns/hjow/swingwebpanel/net/rtc/turn/TurnUnicodeData.java`를 생성했다. 종료 코드는 기본 모드와 같다.

## PDF 암호의 SASLprep 표

`tools/unicodegen/run.bat --saslprep <rfc3454-text> <output-java>` 또는 같은 인수의 `run.sh`는 [RFC 3454](https://www.rfc-editor.org/rfc/rfc3454.txt) 텍스트 부록에서 Unicode 3.2의 A.1, B.1, C.1.2, C.2.1–C.9, D.1·D.2 범위를 읽는다. `pdf/src/main/java/org/duckdns/hjow/swingwebpanel/pdf/PdfStringprepData.java`의 닫힌 정수 범위 쌍으로 생성한다. Unicode 18 입력은 이 모드에 적용되지 않는다.

원본은 2026-12-13 Java 25의 `tools/webfetch`로 조회했다. SHA-256은 `EB722FA698FB7E8823B835D9FD263E4CDB8F1C7B0D234EDF7F0E3BD2CCBB2C79`이다. 실행 JRE는 6u45이며 종료 코드는 기본 모드와 같다. 선택한 표가 모두 완결되어야 출력한다.

## 정규화 적합성 시험

정본 데이터와 같은 판본의 [NormalizationTest.txt](https://www.unicode.org/Public/18.0.0/ucd/NormalizationTest.txt)를 `tools/webfetch`로 내려받는다. JDK 6으로 엔진의 `mvn -pl engine test` 빌드가 완료되면 다음 명령으로 원본 행과 Part 1에 없는 단일 문자를 대조한다.

```sh
java -cp 'engine/target/classes:engine/target/test-classes' \
  org.duckdns.hjow.swingwebpanel.js.text.UnicodeNormalizationTest build/ucd-18.0.0/NormalizationTest.txt
```

Windows는 클래스패스 구분자로 세미콜론을 쓰고, 실행한 `java`가 JRE 6u45인지 확인한다.

## ECMA-402 로케일 자료

`tools/unicodegen/run.bat --cldr <core.zip> <locale.tsv> [zone.tab]` 또는 같은 인수의 `run.sh`는 CLDR 48.0의 보충·BCP 47·로케일·정렬·문자 체계 자료에서 별칭, likelySubtags, 로케일 선호도, 목록 템플릿, 복수형 규칙, 축약 자릿수, 상대 시간 템플릿과 숫자 패턴을 탭 구분 UTF-8 텍스트로 만든다. 선택 `zone.tab`은 IANA tzdb의 공개 지역별 시간대 자료다. 제품 표는 이 인수를 포함해 생성한다. 첫 행은 출처 주석이고 이후 행은 표 이름, 소문자 조회 키, 값 순서다. ZIP 항목을 직접 읽고 XML 외부 리소스를 요청하지 않는다. 심볼 이름과 출력을 검증하고 표와 키로 정렬한다. 종료 코드는 기본 모드와 같다. 제품과 테스트 코드는 변환기 클래스에 의존하지 않는다.

2026-12-16에 `tools/webfetch`와 JRE 25로 받은 [CLDR 48.0 core.zip](https://unicode.org/Public/cldr/48/core.zip)의 SHA-256은 `06C7C698D6FD8D67CEFAC15A0206B0109B00E0EF1636F86F84449FA959561F74`이다. 변환기 실행은 JRE 6u45를 사용했다. NumberFormat의 표기에는 숫자 체계별 기호, 십진·백분율·축약 수, 통화·회계·단위와 범위 패턴을 사용한다. 단위 패턴은 ECMA-402 제13판 표 2의 식별자에 해당하는 자료를 선별한다. DisplayNames의 이름과 조합 표 및 DateTimeFormat의 패턴·달력 기호·시간대 별칭은 출력한 `locale.tsv` 옆 `display-names.tsv` 및 `date-formats.tsv`에 같은 UTF-8 탭 형식으로 생성한다. 각 파일을 엔진 자료 경로에 함께 둔다.

같은 날 내려받은 [IANA tzdb 2026c](https://data.iana.org/time-zones/releases/tzdata2026c.tar.gz)의 SHA-256은 `E4A178A4477F3D0EA77CC31828FF72AA38FEFF8D61AA13E7E99E142E9D902BE4`이고, 추출한 `zone.tab`은 `7CC78EA166261B3DEDF951CDD721051460851E6FCD96C12B8E3194CF25677F21`이다. 배포본의 `LICENSE`에서 이 자료의 퍼블릭 도메인 정책을 확인했다.

`tools/unicodegen/run.bat --tzif <tzdata.whl> <tzif-2026c.zip>` 또는 같은 인수의 `run.sh`는 공식 tzdata 2026.3 배포 ZIP의 `tzdata/zones` 목록을 검증하고, 이름이 있는 IANA 2026c TZif 바이트만 제품 자료로 복사한다. Python 실행 환경은 사용하지 않는다. 2026-12-16에 `tools/webfetch`와 JRE 25로 받은 휠의 SHA-256은 `dc096730c87af6cab1b171c9d532be840741ff5d459015e7f6947bd7d7e54931`이다. JRE 6u45에서 생성한 출력 ZIP은 `810f2c74c7ac1406d6f7401d55411ea9b18a110912ec19141f5a5ce062f0dcc8`이다. `engine/src/main/resources/META-INF/LICENSE-tzdata.txt`에 두 고지를 둔다. 종료 코드는 기본 모드와 같다. [PyPI tzdata 2026.3](https://pypi.org/project/tzdata/2026.3/)

