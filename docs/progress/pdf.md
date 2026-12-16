# 선택형 PDF 엔진과 뷰어

## P64-05 다국어 대체 글꼴 파일 (2026-12-16)

- `PdfViewer.setFallbackFontFiles(File...)`와 `SwingWebPanel.setPdfFallbackFontFiles(File...)`를 추가했다. 단일 TrueType 윤곽 파일을 동기로 읽고, 전체 목록을 성공적으로 읽으면 컴포넌트의 구성을 교체한다. 열기 요청에서 구성을 확정하므로 이미 열린 PDF와 승인한 인쇄의 외곽선이 유지된다. [등록 계약](../API_CONTRACT.md#543-독립-pdf-뷰어-및-브라우저-표시-p62)
- Windows JRE 6u45에서 합성 TrueType 두 파일의 사마리아·만다야 문자, 라틴 시스템 글리프 우선, `ToUnicode`가 있는 단순 글꼴의 `TJ`, 세로 CID 글꼴의 원점과 전진값을 실제 래스터 화소로 확인했다. 매핑이 없는 CID와 파일 글꼴에 글리프가 없는 경우는 기존 렌더와 일치했다. 한글은 `UniKS-UTF16-H` 및 Adobe Korea1과 명시 `ToUnicode`의 화소를 대조했다. 이 PC의 JRE 6에서 해당 한글은 시스템 글꼴이 제공하므로 파일에 같은 문자 사각형을 넣어도 기존 한글 화소를 유지한다. 시스템 한글 글리프가 없는 분기는 이 PC에서 확인하지 못했다.
- 독립 뷰어의 실제 Swing 페인트와 가상 인쇄, 잘못된·미지원·누락 파일의 원자적 거부, 등록 원본 파일 삭제 후 출력, 인스턴스 격리와 다시 열기 후 해제를 확인했다. 브라우저 주 문서·iframe·팝업에서 파일 글리프를 확인했고 팝업에서 해제 후 새로고침, 모듈을 껐다 켠 후 기본 글리프로 복원되는 것도 검증했다. PDF JAR가 없는 브라우저는 빈 등록을 허용하고 파일 등록은 거부하며 계속 동작했다. 집중 실행 로그는 `build/p64-05-font-tests-2.log`, `build/p64-05-viewer-focus.log`, `build/p64-05-popup-focus.log`다.
- 내장 TrueType 글리프의 `ToUnicode` 문자를 등록 파일도 제공하는 입력에서, 등록 전후 쪽의 모든 화소가 같다. Windows JRE 6u45의 `PdfTrueTypeOutlineTest` 4건 통과, 실패·건너뜀 0건(`build/p64-05-embedded-focus.log`).

## P62-05 실제 창과 PDF 프린터 중간 검증 (2026-12-13)

PDF·비디오 포함 배포 JAR과 JRE 6u45를 사용해 `tools/uicheck`가 만든 두 쪽 PDF를 실제 데스크톱 창에서 열었다. 빨간 첫 쪽과 실제 마우스로 다음 단추를 누른 파란 둘째 쪽, 콘텐츠 설정의 PDF 표시 켜짐과 끄고 다시 연 설정을 확인했다. 캡처는 `build/p62-ui/pdf-window.png`, `pdf-second.png`, `content-settings.png`, `content-disabled.png`다.

`SwingWebPanel.printPdf(PrinterJob, ..., false)`로 Microsoft Print to PDF에 인쇄한 결과는 빨강·파랑의 두 쪽과 원래 크기의 내용을 포함했지만, 원본 용지는 각각 240×180pt와 360×240pt인데 출력 PDF의 두 용지는 모두 A4(595.32×841.92pt)였다. Poppler `pdfinfo`와 72 DPI PNG로 확인했다. Zulu JRE 25에서도 동일했다. 기존 가짜 인쇄 작업은 `Pageable`이 원본 쪽 크기를 반환함을 확인하지만 실제 드라이버가 이를 수용한다는 증거는 아니다. 프린터·JRE 경로의 매체 선택을 조사하고 수정하기 전에는 P62-05-c를 완료하지 않는다. 시험 원본 SHA-256은 `6872026CD372135ED62407E7296A3637BF9CC5BA22C0BC7CBD1428097FB4D5C6`이며 출력과 캡처는 `build/p62-ui/`에 있다.

같은 JRE 6과 프린터의 Letter(612×792pt)·A4(595×842pt) 혼합 입력은 각각 Letter(612×792pt), A4(595.32×841.92pt)로 출력됐고 빨강·파랑 쪽의 내용도 확인했다. 인쇄 서비스는 `PAGEABLE`에서 이름 있는 용지 10개를 보고하며 두 비표준 크기에 해당하는 용지는 없다. `PrinterJob.validatePage`는 네 입력 크기를 바꾸지 않고 반환했다. 따라서 표준 용지의 쪽별 전환은 동작하지만, 비표준 크기는 검증 결과만으로 실제 드라이버의 보존을 보장하지 못한다. 공개 Java 6 API와 다른 PDF 인쇄 서비스에서 비표준 용지를 보존할 수 있는지 추가 조사가 필요하다.

Java 6의 공개 `MediaSizeName` 확장과 `MediaSize`로 180×240pt 사용자 정의 매체를 등록해 인쇄 작업 속성으로 요청했다. Microsoft Print to PDF는 `PAGEABLE`에서 해당 속성의 지원을 `false`로 보고했고 실제 출력 두 쪽 모두 A4였다(`build/p62-ui/custom-printer-retry.log`, `custom-printed.pdf`). 이 서비스는 PostScript 입력을 지원하지 않았다.

P62-05-c2b2에서 브라우저의 `printPdf`와 독립 뷰어의 `print(PrinterJob, false)`에 JRE 6u45의 공개 `StreamPrintServiceFactory`로 얻은 PostScript 인쇄 작업을 전달했다. 각 스트림을 Ghostscript 10.08.1의 `pdfwrite`로 출력하고 Poppler에서 두 쪽의 MediaBox를 240×180pt와 360×240pt로 대조했다. 중앙 화소는 빨강·파랑으로 원본과 일치했다. 두 경로의 72 DPI 출력은 129,600화소에서 모두 같았다. `build/p62-ui`에 PostScript와 두 PDF를 보관했다. 외부 변환기는 Artifex 공식 배포를 설치 없이 풀어 검증에 사용했다. SHA-256은 `E661BFBBBBBD3935A5B6F26DD5E5856E3B1434288178A1132BE1CDD5FC28ADB8`이다. 기존 PDF 리소스의 배포 고지를 대조했으며 Ghostscript는 제품의 클래스패스·배포에 포함하지 않는다. [Artifex Ghostscript 10.08.1](https://github.com/ArtifexSoftware/ghostpdl-downloads/releases/tag/gs10081)

## P61-01 규격과 범위

기본 판본은 **ISO 32000-1:2008**, PDF 1.7 초판(2008-07-01)이다. `tools/webfetch`를 Java 25에서 실행해 2026-12-13 HTTP 200, 22,491,828바이트를 받았다. SHA-256은 `9DE0CA9E8570D6209E8BD48A355BE8EB6EC376ACFC3FC3AE97CD8730351417FF`이며 표지를 확인했다. [Adobe 공개 사본](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf)

PDF 2.0 보충 기준은 **ISO 32000-2:2020 제2판**과 **Errata Collection 3(2026-06)**이다. 같은 도구에서 후원 배포 안내와 공개 정오표는 HTTP 200을 받았다. 정오표 응답의 ETag는 `6afce634-ab2c`이다. 규격 전체는 후원 배포 절차를 거쳐야 하므로, 2.0 전반의 준수 판정은 보류하고 R6와 구현하는 2.0 항목에 공개 정오표의 해당 조항을 적용한다. [후원 배포 안내](https://www.pdfa-inc.org/product/iso-32000-2-pdf-2-0-bundle-sponsored-access/) · [공개 정오표](https://pdf-issues.pdfa.org/32000-2-2020/)

| 영역 | 기준과 목표 |
| --- | --- |
| 파일 구조 | PDF 1.7 §7.2–7.5, §7.7, §7.9. 직접·간접 객체, 다중 개정·혼합 xref, 객체 스트림, 문서·쪽 트리, 상속 속성과 이름·번호 트리를 읽는다. xref가 손상되면 한도가 있는 복구를 시도한다. |
| 스트림 | §7.4. Flate·LZW와 TIFF/PNG 예측기, ASCIIHex, ASCII85, RunLength를 필터 배열 순서대로 푼다. 이미지 스트림의 DCT, JPX, CCITT Fax, JBIG2를 처리한다. 종류를 모르는 필터의 오류에는 해당 필터 이름을 담는다. |
| 그래픽과 색 | §8, §10–11. 경로·클립·폼 XObject·선택적 콘텐츠, DeviceGray/RGB/CMYK, CalGray/CalRGB/Lab, Indexed, ICCBased와 Alternate, Separation/DeviceN과 함수 유형 0·2·3·4, 타일·음영 패턴과 음영 1–7을 다룬다. 투명 그룹·혼합 모드·이미지 마스크·소프트 마스크를 그린다. |
| 글꼴과 텍스트 | §7.9.2, §9. 표준 14 글꼴의 폭과 대체 글꼴, Type 1/Type 1C, TrueType, Type 3, CIDFontType0/2, OpenType, Differences와 글리프 이름, Standard/WinAnsi/MacRoman/PDFDoc, CMap과 ToUnicode를 다룬다. 내장 글꼴의 글리프와 텍스트 클립을 처리하고 추출 텍스트를 제공한다. |
| 주석과 양식 | §12.3, §12.5, §12.7. 페이지 레이블, 개요, 문서 내부 목적지, URI 링크와 주석 외형을 처리한다. AcroForm은 현재 값과 저장된 외형을 표시하고 편집하거나 제출하는 동작은 제외한다. 브라우저의 URI 정책은 P62에서 그대로 적용한다. |
| 암호화 | §7.6과 PDF 2.0의 해당 조항. Standard 보안 처리기의 RC4 40·128비트, AES-128, AES-256(R5·R6), 빈 사용자 암호, 문서 암호 입력을 지원한다. 파일의 소유자 검증, 스트림·문자열·메타데이터의 암호화 범위와 Crypt Filter를 각 개정의 시험 벡터로 확인한다. |

공개 키 보안 처리기, XFA, PDF 안의 JavaScript, 멀티미디어·3D, 외부 프로그램 실행은 범위에서 제외한다. 주석 외형을 그릴 때도 동작 사전을 실행하지 않는다. 추가 브라우저 표시 계약은 P62에서 확정한다.

## 모듈 경계

`pdf/`는 `swingwebpanel-pdf` JAR와 `org.duckdns.hjow.swingwebpanel.pdf` 패키지를 제공한다. 브라우저는 PDF 모듈에 컴파일 의존하지 않는다. P62에서 브라우저가 가진 인터페이스에 PDF 공급자를 비디오 공급자와 같은 방식으로 선택 로딩한다. PDF 쪽에서 브라우저의 리소스 요청·저장 경로와 DCT 샘플 디코더를 재사용할 수 있도록 `swingwebpanel-pdf`에서 브라우저로 Maven 의존을 둔다. 파일 구조·필터·보안과 그래픽 해석은 브라우저 창, DOM 및 세션과 독립적으로 시험한다.

DCT는 브라우저의 Java 6 ImageIO JPEG 샘플 추출 경로를 기반으로 한다. PDF 이미지에는 PDF의 `ColorTransform`, 색 공간 및 `Decode`를 적용한다. 브라우저 이미지 표시에 쓰는 EXIF 방향은 제외한다. Java2D, ImageIO와 공개 Java 6 표준 API를 사용하고 JPX, JBIG2, CCITT Fax 및 PDF 전용 텍스트·색 합성은 순수 Java로 구현한다. 암호 엔진은 선택 TLS 모듈 없이 동작하게 하고 AES 복호와 256비트 키 확장을 PDF에서 구현한다. TLS의 공개 모듈에 있는 암호화 전용 API를 통해 연결하지 않는다. 암호 개정에 맞는 해시는 Java 6의 `MessageDigest`를 사용한다.

객체 참조와 파일 구간은 지연해서 해석한다. 파일과 임시 파일은 랜덤 액세스를 사용한다. 해석한 쪽과 렌더링용 캐시에는 명시적 소유자와 해제 경로를 둔다. URL 수신, 파일 열기, 암호 처리와 쪽 렌더링은 EDT 밖에서 수행하고 Swing 표시 상태만 EDT에서 바꾼다.

독립 `PdfViewer`는 URL의 PDF를 임시 파일로 보관하며 같은 응답으로 암호를 재시도한다. File과 호출자가 제공한 바이트의 방어 사본도 지원한다. 헤더와 쪽 트리를 백그라운드에서 열고 상태를 Swing EDT에서 확정한다. 원본을 교체하면 앞 작업을 중단하고 뒤늦은 결과는 해제한다. [뷰어 공개 계약](../API_CONTRACT.md#543-독립-pdf-뷰어-및-브라우저-표시-p62)

연속 쪽 캔버스는 표시 범위를 빠르게 찾고 가시 페이지를 하나씩 그린다. 위치·배율 변경 시 이전 그리기를 취소하며 최대 16 MiB와 힙 비율을 함께 적용해 캐시를 제한한다. 큰 쪽은 보기의 확대율을 유지하면서 래스터 표본 배율을 낮춘다. 쪽 번호와 레이블로 이동할 수 있고 폭·쪽 맞춤을 선택할 수 있다.

저장은 원본 바이트를 같은 디렉터리의 부분 파일에 먼저 쓰고 공용 안전 교체를 사용한다. 인쇄는 페이지마다 MediaBox와 UserUnit·Rotate로 물리 용지를 정하고 CropBox와 인쇄용 주석을 원래 위치에 놓는다. 사용자 요청으로 시작한 출력은 원본을 보유하므로 뷰어를 폐기해도 마칠 수 있다.

독립 뷰어의 링크는 가시 쪽 좌표를 회전과 크롭 전의 기본 사용자 공간으로 바꿔 찾는다. 외부 URI는 Swing 이벤트로 전달하고 문서 내 목적지는 쪽과 위치·배율을 적용한다. 콘텐츠 경계를 요청하는 맞춤의 기준으로 CropBox를 사용한다. 찾기와 복사는 래스터를 만들지 않고 쪽 텍스트를 추출하며 새 원본으로 바뀐 뒤 이전 결과를 폐기한다.

브라우저 쪽 `PdfProvider` 계약은 암호 필요 오류와 쪽·링크·인쇄를 제공한다. 브라우저는 공급자 클래스를 이름으로 불러오며 PDF JAR가 없어도 실행한다. 공급자는 받는 응답의 데이터를 읽고 문서 핸들만 닫으며, 브라우저가 인계한 스풀을 소유하거나 삭제하지 않는다.

## 글꼴 데이터와 고지

아래 항목은 2026-12-13 Java 25의 `tools/webfetch`로 확인했다. 글꼴 파일 자체를 이 출처에서 배포하지 않고 폭, 글리프 이름, CMap 데이터만 사용한다.

| 자료 | 확인한 판본과 크기 | 포함할 때의 조건 |
| --- | --- | --- |
| [Core 14 AFM](https://github.com/apache/pdfbox/tree/3.0.5/pdfbox/src/main/resources/org/apache/pdfbox/resources/afm) | Adobe AFM 공개 데이터를 담은 PDFBox `3.0.5`의 AFM 14개, 합계 642,394바이트. 동봉 안내 937바이트. | 저작권 고지와 [Adobe 동봉 안내](https://raw.githubusercontent.com/apache/pdfbox/3.0.5/pdfbox/src/main/resources/org/apache/pdfbox/resources/afm/MustRead.html)를 보존한다. 변경 파일에 변경 사실을 눈에 띄게 표시하고 안내의 이용 조건 문단을 그대로 유지한다. PDFBox 코드는 사용 범위에 없다. |
| [Adobe Glyph List](https://github.com/adobe-type-tools/agl-aglfn/blob/master/glyphlist.txt) | `glyphlist.txt` 2002-09-20 판, 78,060바이트. SHA-256 `A3B2F61CED9F3644CC0D4ECDE5C59DF34CA286C689D9484A43A710A81C466789`. | BSD 3-Clause 저작권·조건·면책을 소스와 바이너리 배포에 포함한다. [라이선스](https://github.com/adobe-type-tools/agl-aglfn/blob/master/LICENSE.md) |
| [Adobe CMap Resources](https://github.com/adobe-type-tools/cmap-resources/tree/f5cf3bca7fdfeaceb77aa82847e974f2306c20b4) | Git 커밋 `f5cf3bca7fdfeaceb77aa82847e974f2306c20b4`. Adobe-CNS1-7·GB1-6·Japan1-7·Korea1-2의 CMap 167개, 6,069,793바이트. [판본 표](https://github.com/adobe-type-tools/cmap-resources/blob/f5cf3bca7fdfeaceb77aa82847e974f2306c20b4/VERSIONS.txt) | 각 파일의 헤더와 동봉 판본 표를 보존한다. BSD 3-Clause 고지를 소스와 JAR 배포에 포함한다. [라이선스](https://github.com/adobe-type-tools/cmap-resources/blob/f5cf3bca7fdfeaceb77aa82847e974f2306c20b4/LICENSE.md) |

P61-06-a1에서 2026-12-13 Java 25의 `tools/webfetch`로 내려받은 PDFBox 3.0.5의 Adobe AFM 14종을 원본 그대로 포함했다. 글꼴 메트릭과 같은 자원 경로에 MustRead 안내, AGL 및 Zapf Dingbats 이름 표와 BSD 고지를 둔다. 표준 14의 폭은 AFM을 사용하고 외곽선은 각 계열의 Java 논리 글꼴에서 얻도록 구성한다. Standard, WinAnsi, PDF MacRoman과 PDFDoc의 코드 및 Differences를 처리한다. MacExpertEncoding은 P61-06-c1에서 추가했다. [ISO 32000-1 §9.6.2·§9.6.6·부속서 D](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=676) · [Adobe 글리프 이름 규칙](https://github.com/adobe-type-tools/agl-specification)

P61-06-a2는 단순 글꼴의 폭·텍스트 행렬과 행 시작 행렬을 연결했다. 글리프 표시, 수치 조정, 문자·단어 간격, 가로 배율과 상승을 검증했다. 논리 글꼴의 외곽선에 따른 처음 잉크 위치 차이를 제거하기 위해 288 DPI에서 같은 Courier 글리프 두 개의 왼쪽 잉크 기준 간격을 측정했다. Poppler 26.11.0 대비 다섯 행의 오차는 0~1화소였다. 텍스트 객체의 짝, 원본 글리프 수 한도와 출력하지 않는 글리프의 전진도 확인했다. [ISO 32000-1 §9.3–§9.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=267)

Type1 FontFile 구간은 ISO 32000-1 표 126과 Adobe Type 1 Font Format v1.1(1993) 6·7·10장을 따른다. 2026-12-13 `tools/webfetch`의 Java 25 실행에서 Adobe 원문(1,812,144바이트, SHA-256 `1CA29A1F6D49AE129463C03AA6A51BC247EF94B36C7EE9A3C04D8694C67DAE32`)을 확인했다. 이진·16진 eexec와 암호화한 charstring 및 lenIV −1 자료를 시험하고 선언 길이 또는 본문이 잘린 스트림은 거부한다. [ISO 32000-1 §9.9](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=310) · [Adobe Type 1 Font Format](https://adobe-type-tools.github.io/font-tech-notes/pdfs/T1_SPEC.pdf)

내장 Type1은 charstring을 직접 실행하고 명시 PDF 폭을 사용한다. 2026-12-13 Java 25의 `tools/webfetch`로 받은 NimbusRoman-Regular(태그 20200910, SHA-256 `CD63681B669F41D2B1CC828A6E26EEEEE668AE3F9144F6AE2C1BAD971FC146F2`)의 855개 글리프를 JRE 6u45에서 읽었으며 해당 글꼴은 배포하지 않는다. 자체 사각형의 두 글리프를 담은 PDF를 432 DPI로 그려 Poppler 26.11.0과 31,680화소 전부를 대조했다. Flex 곡선과 seac 좌표, 재귀 한도도 검증했다. 현재 힌트의 장치 격자 맞춤과 임의 PostScript OtherSubrs·Multiple Master 보간은 지원하지 않는다. [Adobe Type 1 Font Format §6–8](https://adobe-type-tools.github.io/font-tech-notes/pdfs/T1_SPEC.pdf#page=58) · [NimbusRoman-Regular 시험 원본](https://github.com/ArtifexSoftware/urw-base35-fonts/blob/20200910/fonts/NimbusRoman-Regular.t1)

TrueType는 sfnt 위치와 길이를 제한하고 짧은·긴 loca에서 glyf 구간을 가져오며 hmtx의 공용 끝 폭을 사용한다. PDF의 단순 부호는 Unicode BMP 및 보충, Macintosh Roman, Windows Symbol 매핑에서 조회한다. cmap 형식 0·4·6·10·12·13을 해석하며 JRE 6u45의 Lucida 글꼴 8종에서 A 글리프의 이름 매핑과 위치·폭을 읽었다. [ISO 32000-1 §9.6.6.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=290) · [OpenType 1.9.1 sfnt 구조](https://learn.microsoft.com/en-us/typography/opentype/spec/otff) · [cmap](https://learn.microsoft.com/en-us/typography/opentype/spec/cmap)

FontFile2의 단순 외곽선은 연속 제어점의 중점과 이전 좌표의 증분을 해석한다. 복합 외곽선은 2×2 변환·배율·이동 또는 윤곽 점 연결을 적용하며 순환과 확장량을 제한한다. post 1.0·2.0·2.5를 이름 대체에 사용한다. JRE 6u45에서 Lucida 8종의 글리프 9,922개 중 비어 있지 않은 9,829개를 그렸으며 3,879개는 복합이었다. Lucida Sans의 A·é·À를 포함한 768×276 래스터를 432 DPI에서 Poppler 26.11.0과 비교했다. 검정 임계값 128에서 세 글리프의 경계 상자가 일치했고 전체 211,968화소 중 211,934화소의 검정·흰색 분류가 일치했다. 글꼴은 배포하지 않는다. 장치 힌팅과 가상 메트릭 점 연결, 가변 글꼴의 위치 보간은 지원하지 않는다. 2026-12-13 Java 25의 webfetch로 glyf·post 규격과 Apple의 표준 이름 순서를 조회했다. [OpenType 1.9.1 glyf](https://learn.microsoft.com/en-us/typography/opentype/spec/glyf) · [post](https://learn.microsoft.com/en-us/typography/opentype/spec/post) · [Apple TrueType 참조 매뉴얼의 표준 이름](https://developer.apple.com/fonts/TrueType-Reference-Manual/RM06/Chap6post.html)

Type3는 CharProcs를 글꼴의 Resources 또는 쪽 리소스로 실행한다. FontMatrix를 글리프 좌표에 연결하고 폭 벡터의 가로 성분으로 텍스트를 전진시킨다. d0은 색을 지정할 수 있고 d1은 색 관련 설정을 무시하고 상속 색으로 칠하며 이미지 마스크를 허용한다. 호출자의 상태를 복원하고 활성 스트림 순환과 작업량을 제한한다. 432 DPI의 평행이동 0 표본에서 Poppler와 27,360화소의 색 분류가 모두 일치했다. 서로 다른 148화소는 안티앨리어싱 경계였다. 별도의 FontMatrix 평행이동 0.1 표본에서 Poppler의 글리프가 6화소 왼쪽이었으며, 제품은 규격의 행렬 연결을 적용해 10 pt에서 오른쪽으로 1 pt 이동시켰다. [ISO 32000-1 §9.3.6·§9.6.5](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=283)

내장 인코딩 CMap은 1~4바이트의 각 위치를 코드 공간 상하한에 대조한다. 다차원 CID 범위는 연속 구간으로 나눠 등록하며 나중 선언이 겹치는 구간을 덮어쓴다. notdef 범위는 같은 CID를 사용한다. UseCMap에서 코드 공간과 미지정 매핑을 상속하며 WMode를 따로 지정할 수 있다. 잘못된 접두부는 가장 길게 부분 일치한 범위의 전체 너비를 소비하되 문자열 끝을 넘지 않는다. 스트림 체인은 16개, 단일 프로그램은 디코딩 4 MiB, 지역 색인마다 구간 삽입 65,536회와 공용 쪽 글꼴 작업 예산으로 제한한다. [ISO 32000-1 §9.7.5.3–§9.7.6.3](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=303) · [Adobe 기술 자료 5014 v1.0 §5·§7](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5014.CIDFont_Spec.pdf#page=48)

사전 정의 CMap은 JAR의 cmap/adobe 경로에서 초회 요청 시 읽는다. Identity-H/V는 2바이트를 같은 CID로 연결하고 세로 모드만 달리한다. 2026-12-13 Java 25 webfetch로 조회한 위 Adobe 커밋의 CMap 167개, LICENSE.md와 VERSIONS.txt의 크기·Git blob을 원본과 대조했다. JRE 6u45에서 JAR 안의 167개를 모두 해석했고 간체·번체·일본어·한국어의 레거시 및 Unicode 코드와 일본어 세로 글리프 덮어쓰기를 검사했다. 이름당 최대 4 MiB를 읽고 디코딩 캐시에는 최근 사용한 12개를 둔다. [ISO 32000-1 §9.7.5.2, 표 118–119](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=299)

Type0의 Type2 하위 글꼴에는 CMap, CIDToGIDMap과 FontFile2를 적용한다. 글리프가 없는 CID는 CMap의 notdef를 확인하고 필요하면 CID 0을 쓴다. DW/W·DW2/W2의 양쪽 구문을 읽고 가로·세로 원점과 해당 축의 TJ 및 간격을 적용한다. Tw는 유효한 1바이트 0x20에서만 적용한다. 내장 Lucida의 가로·세로 각 768×600 화소를 432 DPI에서 Poppler와 대조했다. 검정 임계 128에서 가로 460,293화소, 세로 459,938화소의 분류가 일치했고 각 글리프 경계의 최대 차이는 1화소였다. 내장 외곽선이 없을 때의 언어별 대체는 P61-06-c에서 다룬다. [ISO 32000-1 §9.4.4·§9.7.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=294)

CFF1은 Adobe 기술 자료 5176 v1.0(2003-12-04)의 헤더, INDEX·DICT와 CID 확장을 따른다. 2026-12-13 Java 25 webfetch로 5176 PDF 1,062,494바이트(SHA-256 60E0696C4FAC326DE597722AF37BCDBBD688E0337A548709A287405FF3B3996A)와 5177 PDF 199,112바이트(SHA-256 74E77442E63E38F03F2BE5A41D2DAFB3076260D2B6CD9B9D14F3990D6E17102B)를 조회했다. 이름으로 글꼴을 선택하고 FDSelect 0·3의 CID 하위 글꼴, FontMatrix와 사전 상대 Subrs를 읽는다. 같은 날 받은 NimbusRoman-Regular.otf(20200910, SHA-256 FD41669443616A7AE890C42E53A58F47FA24A940FD1E367ACAFF665CF5B6E9D8)의 글리프 855개와 전역 271개·지역 270개 서브루틴을 JRE 6u45에서 열었다. 글꼴은 배포하지 않는다. CFF2, SyntheticBase와 CFF 내부 Type1 charstring은 지원하지 않는다. [CFF 5176](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5176.CFF.pdf) · [Type 2 5177](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5177.Type2.pdf) · [NimbusRoman-Regular.otf](https://github.com/ArtifexSoftware/urw-base35-fonts/blob/20200910/fonts/NimbusRoman-Regular.otf)

CFF1 Appendix A의 표준 SID 391개와 Appendix B·C의 Standard/ExpertEncoding, ISOAdobe/Expert/ExpertSubset을 사용한다. 사용자 charset은 0·1·2 형식을 읽고 인코딩은 0·1 형식 및 보충 SID를 읽는다. CID charset은 CID를 역색인하고 CID 글꼴의 바이트 인코딩은 문서 CMap에서 받는다. Nimbus Roman의 A는 OpenType cmap과 CFF 이름 조회가 GID 34로 일치했다. 2026-12-13 Java 25 webfetch로 조회한 Source Han Sans KR Regular 2.005R(4,632,304바이트, SHA-256 D8299926A5284F7461B46FA0617CC05D4F1FCE8F034FFFF78084225CE8B38071)은 24,973개 GID를 모두 CID로 역조회했고 cmap의 U+AC00은 GID 10,325 및 CID 47,619였다. 글꼴은 배포하지 않는다. [Adobe CFF 5176 §12·§13 및 부록 A–C](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5176.CFF.pdf#page=18) · [Source Han Sans KR Regular 2.005R](https://github.com/adobe-fonts/source-han-sans/blob/2.005R/SubsetOTF/KR/SourceHanSansKR-Regular.otf)

Type2는 명시 폭을 nominalWidthX에 더하고 폭 생략 시 defaultWidthX를 쓴다. 상대 직선·베지어와 교대 축 곡선, 끝점의 선택 증분을 해석하며 마스크 길이는 가로·세로 힌트 수에서 계산한다. 장치 격자 힌팅은 생략한다. 지역·전역 서브루틴은 피연산자 스택을 공유하고 인덱스 바이어스, 깊이 10, 글리프 32,768단계와 쪽 공유 작업 한도를 적용한다. Nimbus Roman 855개와 Source Han Sans KR 24,973개를 실행했으며 1.1 설계 단위보다 큰 hmtx 전진 폭 차이는 검출되지 않았다. [Adobe Type 2 5177 §3·§4·§6](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5177.Type2.pdf#page=11)

Type2 확장 연산은 산술·조건·스택 회전 및 32칸 글리프 지역 임시 저장을 처리한다. Flex 네 형태는 두 베지어 곡선으로 그리며 장치 배율에 따른 직선 대체는 생략한다. 구형 endchar 합성은 StandardEncoding의 이름으로 바탕과 악센트를 고르고 글리프 공간에서 이동한다. 중첩 합성을 거부하고 바탕·악센트까지 같은 글리프 예산에서 차감한다. Nimbus Roman 및 Source Han Sans KR의 외곽선 25,828개를 재검사했으며 hmtx의 정규 폭과 1E-10 안에서 모두 일치했다. [Adobe Type 2 5177 §4·부록 B·C](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5177.Type2.pdf#page=15)

FontFile3은 Type1C·CIDFontType0C와 OpenType의 CFF1·glyf를 연결한다. 이름 기반 단순 CFF와 CID 키·비 CID 키 복합 CFF 모두 PDF 선언 폭을 우선하고 다른 하위 유형의 스트림이나 CFF2를 명시적으로 거부한다. 432 DPI Nimbus Roman 원시 CFF와 OpenType 표본은 각각 211,968화소 중 211,911화소의 검정 임계 분류가 Poppler 26.11.0과 일치했다. Source Han Sans KR 원시 CFF는 211,807화소가 일치했다. 각 글리프 경계의 차이는 최대 1화소였다. 한국어 CID OpenType 표본에서 제품의 출력은 자체 원시 CFF 표본과 같았으며 Poppler 및 PDFium 참조는 빈 쪽을 냈다. ISO 표 126과 §9.7.4.2는 CID OpenType의 CFF1 키를 원시 CFF와 같은 방식으로 사용하도록 정의한다. [ISO 32000-1 표 126·§9.7.4.2](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=315)

MacExpertEncoding은 ISO 32000-1 부록 D.4의 165개 할당을 사용한다. Adieresissmall·hyphensuperior는 Adobe 표준 SID 표의 이름으로 적었다. ToUnicode는 원래 바이트 너비를 키에 포함하며 bfchar, 연속 UTF-16BE 바이트를 증가시키는 bfrange, 명시 배열 및 UseCMap을 처리한다. 홀수 길이·짝이 없는 서로게이트·코드 범위·순환과 프로그램 크기를 검증한다. Java 25 webfetch로 2026-12-13 받은 Adobe Unicode 리소스의 커밋은 2dd5e53fb74a01718b9dfd448a0d1cce6fff2aa5다. CNS1 15.000·GB1 9.000·Japan1 10.002·Korea1 5.005·KR 2.000 매핑과 BSD 3-Clause 고지의 원본 Git blob을 확인해 JAR에 포함했다. [ISO 32000-1 §9.10·부록 D.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=318) · [Adobe Mapping Resources for PDF](https://github.com/adobe-type-tools/mapping-resources-pdf/tree/2dd5e53fb74a01718b9dfd448a0d1cce6fff2aa5/pdf2unicode)

쪽 텍스트 추출은 래스터 없이 쪽 및 폼의 텍스트 상태와 원래 코드 폭을 해석한다. 명시 ToUnicode가 없으면 단순 글꼴 이름 또는 Adobe CID 문자 모음과 유니코드 부호를 참조한다. 손상한 ToUnicode에 같은 보조 경로를 적용한다. Tr 3 OCR도 추출하고 숨긴 선택 콘텐츠는 건너뛴다. 표시 연산 순서를 유지하며 텍스트 행렬의 기준선 이동으로 공백과 줄바꿈을 추정한다. 구조 트리나 다단 편집에 따른 순서 재배치는 적용하지 않는다. [ISO 32000-1 §9.10.2](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=318)

표시 콘텐츠의 ActualText는 위치가 있는 첫 글리프에서 한 번 출력한다. 글리프 없는 콘텐츠의 대체 텍스트는 범위 끝에서 출력하고 연속 대체 사이에 자동 단어 경계를 넣지 않는다. 중첩하면 바깥 대체를 우선하며 텍스트 문자열에는 PDFDocEncoding과 UTF-16BE·UTF-8 BOM을 적용한다. 구조 트리 요소에만 지정한 대체는 현재 적용하지 않는다. [ISO 32000-1 §14.9.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=640)

내장 외곽선을 찾지 못한 글리프는 설치된 PDF 글꼴 이름과 JRE 논리 글꼴에서 선택한다. 단순 글꼴의 미지 글리프 이름은 ToUnicode를 참조하고 CID의 대체 외곽선은 ToUnicode 또는 문자 모음에 따르는 유니코드를 사용한다. 가로 W 및 세로 W2 원점과 전진량은 PDF 메트릭을 유지한다. 단순 글리프, 두 바이트 CID, 세로 위치, 미리 정의된 한국어 매핑의 전체 쪽 화소를 대조했다. [ISO 32000-1 §9.6.2.2·§9.7.4.3](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=279)

Tr 0–7은 채우기와 획에 같은 경로 합성기를 사용한다. 획 굵기와 점선은 현재 사용자 공간에 따르며, 자르기에는 글리프 외곽선 자체를 비영 규칙으로 누적한다. ET에서 이전 클립과 교차한다. 빈 외곽선과 Type 3은 텍스트 클립에 모양을 추가하지 않는다. 내장 사각형의 채우기 색, 획 안팎, 두 글리프 사이와 q/Q 복원을 대조했다. [ISO 32000-1 §9.3.6](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=254)

TK 기본값 true는 비고립 녹아웃을, false는 글리프별 합성을 선택한다. 텍스트 객체가 완성되면 Normal, 알파 1과 마스크 없음으로 한 번 적용한다. 글리프마다 캡처한 알파·혼합·AIS를 보존한다. 불투명 단색은 동등한 직접 그리기를 사용한다. 투명도 계층은 외곽선과 획의 장치 경계에 맞추고, FontBBox를 주지 않은 Type 3은 가시 클립을 한도로 사용한다. 432 DPI 합성 표본의 두 겹침은 독립 수식과 제품에서 각각 RGB 127·127·255와 127·63·191이었다. Poppler 26.11.0과 PDFium은 두 값에 누적 결과를 냈다. [ISO 32000-1 §9.3.8](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=255)

## 문서 이동과 주석

PageLabels는 숫자 트리의 각 시작 쪽에 대해 접두어와 번호 양식을 한 번 해석한다. D, R/r, A/a 및 접두어만 쓰는 범위를 지원한다. A/a는 Z 다음 AA, AB 대신 BB를 쓰는 같은 글자 반복 방식이다. 레이블이 없는 문서의 표시는 1부터 시작한다. 유니코드 접두어, 시작값, 4,096자 한도와 틀린 범위를 합성 다중 쪽 문서로 확인했다. [ISO 32000-1 §12.4.2·표 159](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=383)

이동 대상은 쪽 트리의 객체 번호와 세대를 대조하고, 기본 사용자 공간 위치와 보기 유형을 보관한다. XYZ의 null과 확대율 0은 현재 값 유지로 해석한다. 이름 객체와 바이트 문자열은 각각 Dests 사전과 이름 트리에서 원래 표기로 찾는다. URI 대상은 선언한 Base를 적용하며 쿼리만 바뀌는 경우 기준 경로를 보존한다. 클릭에 쓰는 IsMap을 보관한다. 현재 문서 GoTo와 URI 대상만 지원하며 로딩은 호출자 정책에 맡긴다. [ISO 32000-1 §12.3.2·§12.6.4.2·§12.6.4.7](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=374)

개요는 First에서 Next를 따라 표시 순서를 구성하고 Last, Prev와 Parent 링크를 객체 번호와 세대까지 확인한다. Count의 부호로 초기 펼침을 정하며 PDF 텍스트 문자열, 제목 색과 굵기·기울임을 보관한다. 형식에 맞지 않는 연결은 진단하고 이동 대상만 잘못된 항목의 제목은 유지한다. 깊이 64, 항목 16,384개와 제목 바이트 한도를 적용한다. [ISO 32000-1 §12.3.3·표 152–154](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=376)

링크는 쪽 Annots의 마지막 표시부터 확인한다. Rect 안의 볼록 사변형은 반시계 순서와 실제 문서의 두 행 순서를 처리한다. 무효하거나 Rect 밖에 있는 사변형은 Rect로 대체한다. 보기와 인쇄의 플래그, 선택 콘텐츠, NoZoom·NoRotate의 왼쪽 위 고정점과 읽기 전용의 클릭 제한을 검증했다. 최근 쪽 8개, 쪽당 주석 2,048개 및 보관량 1 MiB, 링크당 사변형 512개로 제한한다. [ISO 32000-1 §12.5.2–3·§12.5.6.5](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=393)

주석 보통 외형은 N 스트림 또는 N 사전의 AS 상태를 선택한다. Matrix를 적용한 BBox를 Rect에 맞추며 페이지의 콘텐츠를 모두 합성한 뒤 원래 주석 순서로 렌더링한다. 명시 그룹을 따르며 그룹이 없으면 비고립·비녹아웃을 적용한다. 보통 외형의 432 DPI 평탄색 6곳은 Poppler 26.11.0 대비 성분별 최대 1 차이였다. 복원 상태가 없는 Q를 만나면 해당 외형을 폐기하며 Poppler는 시험 표본에서 앞서 채운 빨강을 유지했다. [ISO 32000-1 §12.5.5·표 168](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=396)

AcroForm 위젯은 필드 Parent를 따라 가장 가까운 FT·V·Ff·DA·Q·Opt를 찾고 양식의 기본 DA와 Q를 적용한다. 선택 값이 전송 문자열이면 Opt의 표시 문자열로 바꾼다. 저장 외형은 명시한 AS를 우선하며 AS가 없는 버튼은 상속한 V와 Off를 확인한다. 순환한 필드는 건너뛰되 주석의 직접 외형은 유지한다. [ISO 32000-1 §12.7.2–4](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=438)

저장 외형이 없는 텍스트·선택 위젯은 현재 값에 DA의 지원 글꼴 크기·장치 색, Q의 정렬 및 줄바꿈을 적용한다. 외형을 생성할 때 논리 글꼴을 사용하고 암호 필드는 점으로 표시한다. 읽기 전용 버튼에 확인·라디오 표식이나 제목을 그린다. 링크는 C와 BS 또는 Border의 실선·점선·둥근 모서리·밑줄을 사용한다. 입체 테두리 양식은 실선으로 대체하고 상호작용용 R·D는 생성하지 않는다. 저장된 N 외형이 있으면 우선한다. [ISO 32000-1 §12.5.2·§12.5.4–5·§12.7.3.3](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=394)

## 한도와 검증 계획

- 파일은 최대 1 GiB, 객체 번호는 1,000,000 이하로 시작한다. 직접 객체 중첩은 100, 증분 갱신은 128단계까지 허용한다. 페이지·이름·참조·폼 트리에서 현재 경로를 추적해 순환에서 빠져나오며 노드 수 한도를 함께 적용한다. byte offset은 `long`으로 읽고 덧셈과 메모리 할당 전에 범위를 확인한다.
- 압축·해제 스트림의 개별 상한은 32 MiB로 두고 메모리에 유지하는 바이트는 더 낮은 작업 예산으로 관리한다. 파서 토큰, 배열·사전 크기, 필터 연쇄, 이미지의 가로×세로×성분, 그리기 명령, 타일과 임시 버퍼도 각각 상한을 둔다. 임시 파일 경로는 문서 폐기·취소·오류에서 정리한다.
- Java 6u45 64 MiB 힙에서 20쪽 혼합 문서의 첫 쪽과 연속 스크롤, 4 MP까지의 단일 화면 렌더링과 취소를 확인한다. 기본 Letter/A4 1배율의 첫 표시 2초 이내와 후속 쪽 표시 1초 이내를 이 Windows 검증 머신의 목표로 둔다. 고배율에서 필요한 타일에 작업을 한정하고 인쇄는 별도 예산으로 시험한다. P61-08에 실측 시간·최대 힙·실패 동작을 기록한다.
- 바이트 오프셋을 결정적으로 만드는 Java 6 시험 생성기로 xref, 암호, 콘텐츠, 글꼴, 링크, 잘림, 순환·과대 선언을 만든다. 각 필터와 색 합성에는 독립 입력·기대값을 둔다. 외부 시험 자료는 재배포 조건과 판본을 확인한 뒤 사용한다.
- 독립 기준은 Windows의 Poppler `pdftoppm` **26.11.0**이다. 내려받은 1.7 규격 표지를 PNG로 렌더링해 실행을 확인했다. `tools/pdfcheck`는 Java 6에서 고정 DPI로 출력하고 같은 회전·CropBox의 참조 PNG와 비교한다. 경로 내부의 평탄색은 화소값을 대조하고, 경계의 안티앨리어싱·색상 반올림이나 시스템 대체 글꼴은 고정 오차 또는 글리프 위치·폭으로 검사한다. Poppler는 참조 이미지 생성에 사용한다. [pdfcheck 사용법](../../tools/pdfcheck/README.md)

### P61-08 혼합 자료 측정

JRE 6u45 `-Xmx64m`에서 72 DPI로 혼합 20쪽을 순서대로 그렸다. 글꼴, 이미지, 투명 폼과 주석을 공유하고 여럿의 회전과 CropBox를 적용했다. 첫 표시에는 파일 열기를 포함해 761.14ms, 후속 최대 6.81ms가 걸렸다. 최대 래스터는 484,704화소였다. 런타임 힙 상한 64,356,352바이트에서 풀별 최대값의 합은 24,843,168바이트였다. 별도 2000×2000 표본은 121.71ms, 풀별 최대값 합은 18,729,728바이트였다. 활성 콘텐츠에서 첫 그래픽 연산 뒤 취소하고 같은 문서를 다시 그렸다. 76 DPI의 과대 래스터와 32바이트로 잘린 문서는 정상 거부했다.

혼합 PDF의 SHA-256은 `4CFC204D75BA98326EFE54CEA93092785D82C545037FF4C05CAD4A07389E2EFD`다. 144 DPI Poppler 26.11.0 참조에서 첫 쪽 1,938,816화소와 회전·크롭한 둘째 쪽 1,752,240화소를 비교했다. 둘 다 성분별 차이 2를 넘는 화소가 281개이고, 오차는 이미지 아래와 투명 폼 세로 경계의 1화소 띠에 모였다. 최대 오차는 각각 230과 255이므로 경계 화소에 한해 320개를 허용했다. 모든 화소의 성분별 최대 오차 평균은 0.04280과 0.05268이다.

고정 소스 `305ab6f4`의 `mvn -B -o verify`는 JRE 6u45에서 2026-12-13 16:42:29 KST에 8개 모듈 모두 성공했다. 6,109건 통과, 실패 0건, 건너뜀 39건이다. PDF JAR에서 렌더러·주석·글꼴 매핑 고지를 확인했다. 이후 추가한 혼합 자료를 포함하여 최신 PDF 단독 회귀는 64 MiB 힙에서 414건을 통과했다. 전체 기록은 `build/p61-pdf/p61-final-full-reactor.log`에 있다.

## 파일 구조 호환 동작

혼합 xref의 `/XRefStm`은 같은 개정 표의 항목을 덮어쓸 수 있다. 이전 개정으로 갈 때는 그 표의 `/Prev`를 사용한다. PDF 1.7 §7.5.8.4를 바탕으로 보충 스트림의 `/Prev`에 대한 QPDF의 동작도 비교했다. 2026-12-13 `tools/webfetch`로 QPDF `v12.2.0`의 문서를 조회했다. [QPDF 교차 참조 스트림 설명](https://github.com/qpdf/qpdf/blob/v12.2.0/manual/object-streams.rst)

교차 참조가 손상되면 64 MiB 이하 파일에서 완전한 객체와 트레일러를 찾는다. 정상으로 확인한 원래 표가 있으면 해당 표를 사용해 삭제 기록을 보존한다. 표를 다시 만들 때는 물리적으로 찾은 마지막 완전한 객체와 해제할 수 있는 객체 스트림을 사용한다. 어느 객체가 삭제됐는지 알 수 있는 표가 모두 사라진 파일에서는 삭제를 복원할 수 없다. 불분명한 스트림 끝을 최대 32 MiB까지 찾고, 순환하거나 한도를 초과한 인덱스는 오류로 처리한다.

해제 예산은 32 MiB와 최대 힙의 1/8 중 작은 값이다. 사전 및 트리 데이터의 보관에는 별도 예산을 적용한다. 64 MiB 힙의 JRE 6u45에서 34개 파일 구조 시험이 통과했다. 시험에는 64 MiB를 넘는 복구 입력, 8 MiB를 넘는 어휘 공백, 과도한 스트림 해제, 순환, 읽기와 해제의 인터럽트·정상 재시도가 포함된다. 22.5 MB의 Adobe 공개본에서 756쪽을 같은 힙으로 열거했다.

## 표준 보안 처리기 검증

R2·R3 복호화는 ISO 32000-1 §7.6의 알고리즘 1–7과 부록 D.3을 사용한다. `tools/webfetch`로 2026-12-13 조회한 RFC 6229(2011-05) 2절의 40·128비트 키 스트림을 대조했다. 문서 시험의 O·U 및 객체 암호문은 Java 6 공개 JCE `ARCFOUR`로 독립 생성했다. [RFC 6229 §2](https://www.rfc-editor.org/rfc/rfc6229.html#section-2)

Adobe 공개본은 RC4의 `/V 1 /R 3`과 빈 사용자 암호를 사용한다. JRE 6u45의 64 MiB 힙에서 756쪽, 1,689개 목적지 이름과 첫 쪽의 Flate 콘텐츠 스트림 1,293바이트를 복호화해 해석했다.

AES-128·256 블록 연산은 FIPS 197의 키 확장과 정·역 라운드를 적용한다. CBC는 SP 800-38A F.2의 네 블록 예제로 암·복호를 대조한다. 2026-12-13 `tools/webfetch`로 AES 2023-05 개정판과 SP 800-38A 원문을 확인했다. Java 6 JCE의 AES-128을 시험에서만 사용해 PDF의 IV가 앞에 붙은 패딩·잘림·손상 사례를 독립 비교했다. [FIPS 197](https://nvlpubs.nist.gov/nistpubs/FIPS/NIST.FIPS.197-upd1.pdf) · [SP 800-38A](https://nvlpubs.nist.gov/nistpubs/Legacy/SP/nistspecialpublication800-38a.pdf)

R4에서는 ISO 32000-1 §7.4.10·§7.6.5에 따라 명시 Crypt를 첫 필터로 적용하고 기본 필터의 객체 번호 파생과 구분한다. `/EncryptMetadata false`인 문서 메타데이터 스트림과 서명 사전의 `Contents`는 평문을 유지한다. `/Type /EmbeddedFile`이나 명시 Crypt가 첨부 스트림의 필터를 결정한다. 문서 열기에서 암호 확인을 먼저 수행한다. JCE로 만든 혼합 필터 시험 PDF를 Poppler 26.11.0에서도 AES 문서로 열었다.

R5·R6 암호는 RFC 4013과 RFC 3454의 Unicode 3.2 표를 적용한다. 조회에 쓰는 3.2 미할당 문자는 후속 Unicode 판본의 정규화 대상에서 제외한다. Java 6 NFKC로 정규화할 때 Unicode Corrigendum 4의 다섯 분해 값을 3.2 값으로 보정한다. UTF-8로 인코딩한 결과는 127바이트에서 자른다. `tools/unicodegen --saslprep`의 원본 해시와 실행 명령은 [도구 문서](../../tools/unicodegen/AGENTS.md)에 있다. [RFC 4013](https://www.rfc-editor.org/rfc/rfc4013.html) · [Unicode 정규화 보정 표](https://www.unicode.org/Public/UCD/latest/ucd/NormalizationCorrections.txt)

AESV3에는 Adobe ExtensionLevel 3 §3.5.2의 R5 해시와 ISO 32000-2 §7.6.4.3.3–4의 R6 알고리즘을 적용한다. R6의 2.B와 Perms ECB 정정은 2020판 공개 정오표를 대조했다. OpenJDK 25의 JCE로 독립 생성한 R5·R6 암호문과 QPDF 12.2.0의 실제 시험 문서를 읽었다. Acrobat XI가 O와 U에 추가한 바이트는 확인 해시와 두 솔트가 있는 앞 48바이트만 사용한다. [Adobe 확장 보관소](https://pdfa.org/resource/pdf-specification-archive/) · [PDF 2.0 공개 정오표 §7](https://pdf-issues.pdfa.org/32000-2-2020/clause07.html) · [QPDF 12.2.0 암호 검증 자료](https://github.com/qpdf/qpdf/blob/v12.2.0/qpdf/qtest/encryption.test)

Java 6u45 `-Xmx64m`에서 파일 및 암호 회귀 51건을 통과했다. R2·R3 독립 생성 문서, QPDF 12.2.0 `V4-aes.pdf`·`V4-aes-clearmeta.pdf`, `c-r5-in.pdf`·`c-r6-in.pdf`, Acrobat XI R6 문서에서 페이지 및 콘텐츠 스트림을 확인했다. 잘못된 암호·중단 후 다시 열 수 있고 파일을 삭제할 수 있음을 시험했다. P62에서 암호 입력 창과 표시 동작을 연결한다. [QPDF 12.2.0 시험 문서](https://github.com/qpdf/qpdf/tree/v12.2.0/qpdf/qtest/qpdf)

## 벡터 경로와 색

ISO 32000-1 §8.4–§8.6의 그래픽 상태, 경로, 기본 색을 적용한다. W·W*의 자르기는 현재 경로의 칠하기가 끝난 뒤부터 적용한다. DeviceCMYK의 RGB 변환은 §10.3.5의 성분 합과 제한을 적용한 장치 독립 대체식이다. 참조 색 프로필이 개입하는 출력과의 색 일치에는 이 단계를 사용하지 않았다. 점선은 경로의 제어 다각형 길이로 확장 작업량을 제한하고, 누적 자르기는 교차 전후의 세그먼트를 제한한다.

`PdfGraphicsTest.geometryFixture()`의 두 쪽을 JRE 6u45와 Poppler 26.11.0의 `pdftoppm -r 72 -png`로 비교했다. 크기는 100×90, 90×100이었으며 색 평탄부, 채우기 구멍, 획·점선과 자르기 경계의 선택 화소 32개 중 31개가 일치했다. 회전하지 않은 쪽의 자른 사각형 바로 바깥 (40, 79)에서 Java2D는 흰색, Poppler는 1/8 안티앨리어싱에 해당하는 RGB (223, 255, 223)을 기록했다. 이 한 경계의 허용치는 채널별 32, 나머지 선택 위치는 채널별 1을 적용했다.

Form XObject는 ISO 32000-1 §7.8.3과 §8.10의 콘텐츠와 리소스 규칙을 적용한다. 선언한 Matrix를 호출한 CTM에 결합하고, 초기 쪽 공간에서 폼 BBox와 이전 클립을 교차한다. 폼에 Resources가 빠진 구형 파일은 쪽 사전을 상속한다. 폼마다 자체 해석기와 저장 상태를 만들고 중첩 32단계 및 같은 쪽 디코딩·연산 한도를 공유한다. [ISO 32000-1 §8.10](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=226) · [PDF 2.0 공개 정오표 §8](https://pdf-issues.pdfa.org/32000-2-2020/clause08.html)

선택적 콘텐츠는 ISO 32000-1 §8.11의 기본 설정과 Intent를 적용한다. 적용할 그룹이 없는 멤버십은 기본 가시성을 유지한다. VE를 OCGs·P보다 먼저 평가하고, 깊이와 총 연산 수를 제한하며 간접 배열의 순환을 거부한다. 숨긴 표시 구역 안의 연산자도 CTM·색과 자르기를 갱신한다. 숨긴 폼은 읽지 않고 건너뛴다. [ISO 32000-1 §8.11](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=231) · [PDF 2.0 공개 정오표 §8.11](https://pdf-issues.pdfa.org/32000-2-2020/clause08.html#d8_11)

용도 사전은 View 이벤트의 배율과 JVM 로케일을 사용한다. 정확한 언어 일치가 없을 때만 Preferred가 켜진 부분 일치를 적용한다. 동일 이벤트의 여러 용도 사전에서 한 조건이라도 OFF면 그룹을 숨긴다. Print·Export는 뷰 상태 위에 한 번의 그리기에 해당하는 권장 상태를 적용한다. 기본 뷰어는 사용자 이름·직함·소속을 받지 않아 User 조건에서 확인할 식별자가 없다. 문자열은 PDFDocEncoding과 UTF-16BE·UTF-8 BOM을 구분한다. [ISO 32000-1 §8.11.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=241) · [PDF 2.0 텍스트 문자열](https://pdfa.org/understanding-utf-8-in-pdf-2-0/)

## 색과 음영의 함수

유형 2·3 함수는 ISO 32000-1 §7.10의 공통 Domain·Range를 적용한다. 지수의 정의역 조건은 PDF 2.0 공개 정오표와도 대조했다. 연결 함수는 경계에서 오른쪽 구간을 선택하고 마지막 경계가 정의역 끝과 같을 때 그 한 점에 마지막 함수를 적용한다. 공유 하위 함수는 한 번 읽고 현재 경로의 순환과 그래프 크기·깊이를 제한한다. [ISO 32000-1 §7.10](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=102) · [PDF 2.0 공개 정오표 §7.10](https://pdf-issues.pdfa.org/32000-2-2020/clause07.html#d7_10)

유형 0은 첫 입력 차원이 가장 빠르게 변하는 연속 상위 비트 스트림을 사용한다. Order 3은 Keys의 매개변수 −0.5 커널을 적용하고 표 바깥에서 가장 가까운 끝 샘플을 반복한다. 크기가 4 미만인 축은 §7.10.2에 따라 선형으로 보간한다. 기준 수식은 2026-12-13 Java 25 `tools/webfetch`로 조회한 Keys 1981 논문(IEEE 29권 6호)과 대조했다. 저장 바이트는 함수 그래프 전체에 한도를 적용하며 한 번의 평가에서 65,536개 성분까지 읽는다. [ISO 32000-1 §7.10.2](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=103) · [Keys 1981](https://ncorr.com/download/publications/keysbicubic.pdf)

유형 4는 ISO 32000-1 §7.10.5의 연산자, PDF 어휘와 조건 블록을 사용한다. 정수·실수·불리언 스택을 구분하고 PDF의 일부인 계산식에 허용된 연산자만 컴파일한다. 산술·비트·스택 동작은 2026-12-13 Java 25 `tools/webfetch`로 조회한 Adobe PostScript Language Reference 제3판(1999)에 맞췄다. 스택은 128개, 블록 중첩은 32개, 디코딩한 코드 128 KiB, 컴파일 작업 8,192개, 실행 작업 65,536개로 제한했다. Table 42 전체와 DoubleDot 예제를 JRE 6u45에서 시험했다. [ISO 32000-1 §7.10.5](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=105) · [PostScript Language Reference 제3판](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf)

CalGray·CalRGB·Lab의 ISO 32000-1 §8.6.5 변환으로 얻은 XYZ에는 유효한 성분별 검정점 보상과 브라우저의 Bradford D65 적응, sRGB 인코딩을 적용한다. 검정점 보상은 지정한 검정을 0에 대응시키고 상대 백색을 보존한다. 브라우저 보정·ICC 회귀와 PDF의 회색·원색·Lab 기준을 Java 6u45에서 확인했다. [ISO 32000-1 §8.6.5](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=153) · [sRGB 변환](https://www.w3.org/Graphics/Color/srgb)

ICCBased는 1 MiB 한도에서 기존 브라우저 디코더가 처리하는 Gray TRC·RGB 행렬/TRC 프로파일을 적용한다. 색 관리 변환은 8비트 표본을 받으므로 내장 ICC 변환의 Gray·RGB 입력을 이 정밀도로 양자화한다. LUT·CMYK·Lab 프로파일, 또는 읽을 수 없는 프로파일은 Alternate로 연결하고 Alternate가 빠지면 N으로 정한 장치 공간을 사용한다. 장치 기본 대체는 명시 및 암시 선택에 적용하며 현재 리소스 범위를 따른다. CMYK의 초기값은 K=1을 유지한다. [ISO 32000-1 §8.6.5.5–6](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=159)

Indexed는 문자열 또는 필터 스트림의 팔레트 길이를 hival과 기본 공간의 성분 수로 검증한다. 색인을 가장 가까운 정수와 유효 범위에 맞추고 각 바이트를 기본 색 공간의 성분 범위에 선형 대응한다. 첫 사용 때 변환한 팔레트 결과를 재사용한다. [ISO 32000-1 §8.6.6.3](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=164)

Separation·DeviceN은 초기 농도 1을 쓰며, 일반 색소와 NChannel을 합성 sRGB 화면에 표시할 때 대체 공간과 농도 함수를 사용한다. DeviceN의 대체 함수에는 None에 해당하는 성분도 전달한다. Separation의 None과 모든 색소가 None인 DeviceN은 표시나 알파를 추가하지 않으며 경로 자르기는 적용한다. All은 합성 화면에서 백색부터 검정까지 같은 농도로 표시한다. [ISO 32000-1 §8.6.6.4–5](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=166) · [PDF 2.0 공개 정오표 §8.6.6.5](https://pdf-issues.pdfa.org/32000-2-2020/clause08.html#d8_6_6_5)

색 있는 타일은 현재 콘텐츠 스트림의 초기 상태와 패턴 행렬을 결합하고 Java2D로 BBox와 그리기 도형을 자른다. TilingType 2는 선언한 간격을 쓰고 TilingType 1·3은 셀 형태를 보존하면서 간격을 기기 화소의 정수 배수에 맞춘다. 반복 전에 그리기 영역과 교차하는 셀 수를 제한하며 폼과 쪽 콘텐츠의 참조·연산량 한도를 공유한다. [ISO 32000-1 §8.7.2–3](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=182)

무색 타일에서 선택한 기본 공간 성분은 한 번 변환한 뒤 셀의 채우기와 획 및 참조 폼에 같은 스텐실 색을 적용한다. 색 연산과 색 관련 ExtGState는 오류로 반환하고 불투명도 설정은 적용한다. 양의 너비에서 현재 사용자 공간의 획을 쪽 공간으로 투영하고 세선은 출력 화소 하나를 사용한다. 비등방 변환에 걸친 패턴 세선의 점선 간격은 변환의 기하 평균 배율을 쓴다. [ISO 32000-1 §8.7.3.3](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=185)

128셀을 넘는 밀집 격자는 셀과 간격이 겹치지 않고 장치 축·정수 화소에 맞을 때 128×128 이하 ARGB 타일을 사용한다. 장치 회전과 반전을 셀 이미지에 반영하고 쪽 자르기와 불투명도는 반복한 결과에 적용한다. 다른 격자는 4,096셀과 공유 스트림 예산 안에서 직접 그린다. 72 DPI의 Poppler 26.11.0에서 같은 정수 간격을 쓴 세 쪽 280,768화소 가운데 280,609화소가 일치했다. 400×400 쪽의 나머지 159화소는 채널 차이가 최대 32였다. 희소·밀집·회전 및 스텐실의 Java2D 직접·반복 경로는 공통 비교 영역에서 화소가 일치했다.

함수 기반과 축 음영은 ISO 32000-1 §8.7.4에 따라 지정한 색 공간의 성분으로 함수를 계산한다. 유형 1의 행렬과 sh의 현재 CTM을 분리하고 유형 2는 축 투영과 Extend를 적용한다. 96×96 ARGB 타일의 부분을 재사용하고 AntiAlias를 요청하면 화소당 4점으로 색과 피복률을 계산한다. 쪽 전체의 후보 화소와 함수 평가 추정 비용을 가중 작업량 64 Mi 단위로 제한한다. [ISO 32000-1 §8.7.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=192)

원 음영은 두 원의 중심과 반경을 선형으로 잇고 화소 위치를 지나는 원의 해 중 허용하는 가장 큰 보간 위치를 사용한다. Extend가 적용되어도 음의 반경은 그리지 않는다. Java2D 72 DPI의 중심 샘플과 Poppler 26.11.0의 144 DPI에서 같은 물리 좌표를 대조해 21곳 중 20곳이 일치했다. 모든 보간 원이 만나는 접점에서는 ISO의 마지막 원 규칙으로 파랑을 사용했고 Poppler는 배경을 유지했다. [ISO 32000-1 §8.7.4.5.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=195)

음영 패턴은 패턴 행렬을 호출한 콘텐츠의 초기 상태와 결합해 채우기와 획에 적용한다. ISO 32000-1 Table 78과 §11.6.7에 따라 패턴의 그리기 영역 전체에 Background를 깐 뒤 내부 불투명도로 음영을 합성하고, 합성한 패턴에 현재 그리기 불투명도를 적용한다. Poppler 26.11.0의 144 DPI와 같은 13곳 중 7곳은 화소가 같았고 3곳은 채널 차이가 1 이하였다. 나머지 중 BBox 바깥 두 곳은 제품이 연두색, Poppler가 흰색을 냈고 배경과 음영이 반투명하게 겹친 한 곳은 각각 `afbf8f`와 `9f7f5f`였다. ExtGState의 소프트 마스크와 혼합 모드는 P61-05-f에서 다룬다. [ISO 32000-1 Table 78](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=190) · [ISO 32000-1 §11.6.7](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=360)

자유형·격자 Gouraud 메시의 유형 4·5는 각 정점의 상위 비트 우선 필드를 Decode 구간으로 대응시키고 정점 끝에서 바이트를 맞춘다. 지정한 이전 변 또는 격자 대각선으로 면을 구성해 무게중심 좌표로 성분을 보간한다. 함수가 있으면 입력을 보간한 값으로 함수를 한 번 평가한다. Indexed 샘플은 보간 전에 기본 공간으로 펼친다. 정점과 면은 각각 32,768개, 공간 색인의 셀 참조는 262,144개까지 사용하며 디코딩·색인·도색 작업량은 같은 쪽의 예산을 쓴다. [ISO 32000-1 §8.7.4.4–5](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=192)

동일한 자유형 메시를 두 압축 폭으로 작성해 제품에서 같은 13개 샘플을 얻었다. 8비트에 맞춘 문서를 Poppler 26.11.0의 144 DPI에서 그리면 5곳이 화소 단위로 일치했고 채널 차이의 최대값은 12였다. 4비트 플래그의 상위 비트와 정점 끝 패딩을 켜고 1비트 RGB 성분으로 압축한 문서는 Poppler와 채널 차이가 최대 223이었다. 이 문서의 제품 회귀는 ISO의 플래그, 정점 정렬과 보간 수식에서 독립 계산한 화소로 검사한다.

Coons 패치는 양쪽 경계의 보간 합에서 모서리 보간의 중복분을 빼 내부 제어점을 구한다. 유형 7은 스트림의 내부 제어점을 사용한다. 장치 공간의 이차 차분에서 목표 오차 0.25화소에 맞는 분할 수를 구하고 축마다 최대 32번으로 제한한다. 연결된 패치는 같은 분할 수를 쓰며 공유 변의 정점 위치를 복사한다. 삼각형에서는 패치 매개변수 좌표를 복원하고, 색 또는 함수 입력은 네 모서리에서 쌍선형으로 평가한다. 144 DPI Poppler 26.11.0과 각 13곳을 대조해 곡선 단색 패치의 13곳이 일치했다. 평평한 Coons, 연결 Coons, 함수와 이동 내부점을 쓴 텐서 패치의 채널 차이 최대값은 각각 3, 4, 10이었다. [ISO 32000-1 §8.7.4.5.7–8](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=202) · [PDF 2.0 공개 정오표 §8.7.4.5.8](https://pdf-issues.pdfa.org/32000-2-2020/clause08.html#d8_7_4)

## 이미지

Image XObject는 행마다 비트 정렬을 초기화해 1·2·4·8·16비트 샘플을 읽고 Decode를 적용한다. Indexed의 Decode 기본값은 샘플 번호를 그대로 전달한다. 색 변환 결과를 단위 사각형에 위에서 아래 순서로 배치하고 현재 CTM과 클립·채우기 불투명도를 적용한다. 기본값은 최근접 샘플링이며 Interpolate 설정은 Java2D 쌍선형 보간을 사용한다. 원본 화소는 8 Mi개와 최대 힙의 1/16 중 작은 값, 디코딩 전후의 바이트는 공용 스트림 한도, 쪽의 가중 처리량은 96 Mi 단위 이내로 제한한다. Poppler 26.11.0의 144 DPI에서 이미지 위치·반전·클립·반투명 영역의 13개 화소가 모두 일치했다. [ISO 32000-1 §8.9.3–5](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=212)

비압축 인라인 이미지는 BI 사전의 표준 키와 약어를 해석하고 ID 뒤에서 계산한 샘플 길이만큼 소비한다. 이 범위의 공백과 EI는 샘플 그대로 읽는다. 단일 CR 구분 뒤의 길이로 EI 확인에 실패하면 CRLF 구분을 시도한다. 인라인 사전의 알 수 없는 항목은 읽고 버리며 `Length`로 샘플 경계를 바꾸지 않는다. [ISO 32000-1 §8.9.7](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=222)

압축 인라인 이미지는 첫 Flate·LZW·RunLength·ASCIIHex·ASCII85 필터가 소비한 바이트 위치에 이어지는 EI를 확인한다. 이후 필터는 앞 단계의 결과 안에서만 작동한다. 예측기 설정과 해제된 샘플 크기를 검증하며 압축 데이터 안의 EI를 종료로 취급하지 않는다. ASCII85 인라인 이미지와 뒤 도형의 9개 표본은 Poppler 26.11.0의 144 DPI에서 모두 일치했다. DCT와 CCITTFax 종료 위치 보고는 해당 코덱 작업에서 연결한다. [ISO 32000-1 §7.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=31) · [ISO 32000-1 §8.9.7](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=222)

스텐실 이미지는 1비트 샘플에서 Decode의 극성을 반영해 현재 채우기 색과 불투명도로 표시한다. 패턴 채우기는 행마다 이어지는 마크를 합쳐 자르기 경로를 만들고 원래 패턴 원점을 사용한다. 패턴 자르기 경로를 13,107개의 연속 구간으로 제한하며 이 경로는 이진 마크를 사용한다. 단색 스텐실은 다른 이미지와 같은 선택 보간을 지원한다. 독립 비교에서 XObject 스텐실과 인라인 역극성의 11개 표본이 Poppler 26.11.0의 144 DPI 출력과 일치했다. [ISO 32000-1 §8.9.6.2](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=221)

명시 이미지 마스크는 스텐실과 원본 각각의 표본 격자·보간을 같은 단위 사각형에 적용한다. 96×96 장치 타일에서 마스크 알파를 원본에 곱한 뒤 현재 자르기와 불투명도로 내보낸다. 스텐실 이미지 데이터는 1비트 팔레트에 직접 연결한다. 색 키는 Decode를 적용하기 전 원본 성분이 모두 포함 범위에 들어갈 때 투명하게 처리한다. Poppler 26.11.0의 144 DPI와 명시 마스크의 10개 표본을 대조해 모두 일치했다. [ISO 32000-1 §8.9.6.3–4](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=222)

소프트 이미지 마스크는 DeviceGray의 Decode 결과를 0~1로 제한하고 장치 합성의 8비트 알파로 전달한다. 색 공간 보정 없이 값을 보존하며 기존 `Mask`보다 우선한다. Matte가 있으면 같은 격자의 원래 알파 정밀도에서 `m + (c′ − m) / α`로 Decode 이후의 색을 복원하고 원본 색 공간에서 변환한다. Poppler 26.11.0의 144 DPI에서 Matte 시험 문서의 9개 표본이 모두 일치했다. 그래픽 상태의 일반 소프트 마스크는 P61-05-f에서 다룬다. [ISO 32000-1 §11.6.5.3](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=355)

DCT는 브라우저의 JPEG 헤더 해석과 Java 6 표준 ImageIO 성분 래스터를 사용한다. PDF 사전과 프레임의 너비·높이·성분 개수가 일치해야 한다. PDF가 색 공간과 이미지 방향을 정하고 RGB 표시 색으로 바꾸기 전에 Decode를 적용한다. JPEG 스캔의 스터핑과 세그먼트 길이를 반영해 실제 EOI에서 인라인 데이터가 끝난 위치를 확인한다. 기준은 ISO 32000-1 §7.4.8과 2026-12-13 Java 25 `tools/webfetch`로 조회한 Adobe 기술 노트 #5116 1992-11-24판이다. [ISO 32000-1 §7.4.8](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=42) · [Adobe 기술 노트 #5116](https://pdfa.org/norm-refs/5116.DCT_Filter.pdf)

APP14가 있으면 DCT 색 변환은 해당 코드를 우선한다. 표식이 없을 때의 기본값은 3성분에서 YCC, 4성분에서 성분 그대로다. YCCK는 처음 세 성분에서 YCC 역변환 결과의 보수를 취하고 K를 그대로 전달한다. PDF Decode가 출력 색 공간에서의 극성을 결정하며 2성분은 변환 없이 DeviceN 등에 전달한다. Poppler 26.11.0과 RGB 문서의 9개 표본이 모두 일치했다. YCCK의 내부 표본 5곳에서는 제품이 `787878`, Poppler가 `8b7d7a`였고 두 렌더러에 비압축 CMYK `[100 100 100 35]`를 주었을 때도 각각 같은 색이 나왔다. [Adobe 기술 노트 #5116 §13](https://pdfa.org/norm-refs/5116.DCT_Filter.pdf#page=18)

CCITTFax의 1차원 코딩은 흑백 런 앞보기를 사용하고 보충 부호가 이어진 뒤 종단 부호에서 한 런을 완성한다. `BlackIs1`, `EndOfLine`, `EndOfBlock`, `EncodedByteAlign`을 행과 출력 비트에 적용한다. ITU-T T.4(2003-07) 표 2·3의 195개 부호를 2026-12-13 Java 25 `tools/webfetch`로 조회한 규격과 대조했다. Poppler 26.11.0의 144 DPI에서 Group 3 표본 9곳이 모두 일치했다. [ITU-T T.4 표 2·3](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.4-200307-I%21%21PDF-E&lang=e&type=items#page=13) · [ISO 32000-1 §7.4.6](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=39)

K가 양수이면 각 G3 혼합 행의 태그를 읽고 K가 음수이면 G4로 디코딩한다. 직전 행의 색 전환 위치를 이동하며 통과·수평 및 −3~3의 수직 변위를 해석한다. RTC와 EOFB를 구분한다. Pillow 12.3.0의 TIFF 기록기로 만든 G3 혼합·G4 단일 스트립을 PDF에 넣어 각각 73×31화소 전체가 원본과 일치했다. Poppler 26.11.0은 두 스트립을 서로 같은 값으로 표시했고 144 DPI의 중심에서 805화소가 제품과 같았다. 나머지 위치에는 Poppler의 이미지 경계 보간에 따른 중간 회색 단계가 나타났다. 기준 T.4(2003-07)와 T.6(1988-11)은 2026-12-13 Java 25 `tools/webfetch`로 조회했다. [ITU-T T.4 §4.2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.4-200307-I%21%21PDF-E&lang=e&type=items#page=16) · [ITU-T T.6 §2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.6-198811-I%21%21PDF-E&lang=e&type=items#page=5)

손상 행 허용은 `EndOfLine`이 참이고 K가 음수가 아닐 때만 적용한다. 손상 행 뒤의 EOL을 찾아 다음 해석 위치를 복원한다. 직전 정상 행을 복사하고 연속 손상이거나 첫 행이면 흰색을 사용한다. 복구 횟수는 `DamagedRowsBeforeError`와 이미지 높이로 제한한다. [ISO 32000-1 §7.4.6 Table 11](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=39)

비압축 확장은 선행 0 개수로 흰색·검정 원본 화소 또는 압축 복귀 태그를 읽는다. T.6에서 비압축 부호 하나가 행 끝을 넘으면 남은 화소를 다음 행에 이어 쓴다. CCITT 인라인 이미지는 필터가 소비한 바이트 위치 뒤의 EI를 확인한다. 종료 위치 누락, 행 범위 초과 및 화소를 내보내지 않는 과다한 전환을 검증했다. [ITU-T T.4 표 5](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.4-200307-I%21%21PDF-E&lang=e&type=items#page=21) · [ITU-T T.6 표 4](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.6-198811-I%21%21PDF-E&lang=e&type=items#page=11)

### JPEG 2000

JPX의 기반 규격은 ITU-T T.800과 T.801의 2002-08 공통 규격이다. 두 문서는 2026-12-13 Java 25 `tools/webfetch`로 조회해 각각 1,979,107바이트와 2,531,360바이트를 확인했다. 상자는 일반·확장·컨테이너 끝까지의 길이를 그 부모 구간 안에서 해석한다. 원시 SOC 스트림과 JP2·JPX 호환 브랜드의 연속 코드스트림 한 개를 추출하고 JP2 머리부의 치수 및 개별 성분 깊이를 검증한다. OpenJPEG 2.5.4의 RGB와 16비트 회색 컨테이너에서 선언을 읽었다. 여러 코드스트림의 합성은 이 단계에서 아직 처리하지 않는다. [ITU-T T.800 Annex I](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=144) · [ITU-T T.801 Annex M](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=156)

SIZ는 기준 원점과 이미지 경계를 읽고 타일과 그림 영역의 교차 및 성분별 샘플 격자를 계산한다. 각 격자는 시작과 끝 모두 성분의 간격으로 나눈 뒤 올림하며 성분의 부호와 깊이는 따로 저장한다. 컨테이너가 있으면 이미지 치수와 성분 깊이를 대조한다. 코드스트림의 좌표는 2²⁹, 타일은 16,384개까지 허용하고 성분 샘플은 8 Mi개와 최대 힙의 1/12 중 작은 한도를 사용한다. OpenJPEG 2.5.4의 31×23 RGB, 17×19 16비트 회색, 원점 (3, 5)의 3×2 타일을 포함한 코드스트림으로 확인했다. [ITU-T T.800 §A.5.1](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=38)

COD·COC는 패킷 순서와 최대 256개 품질 계층, 코드 블록과 프리싱트 설정을 읽는다. QCD·QCC는 가역 지수와 스칼라 단계의 지수·가수를 읽는다. 부호화와 양자화 각각에 타일 성분, 타일 공통, 주 머리부 성분, 주 머리부 공통 순서를 적용한다. 중요 필드 손상과 부족한 양자화 단계는 오류로 반환한다. OpenJPEG 2.5.4가 만든 CPRL 3계층 비가역 스트림에서 두 분해 단계와 직접 양자화 일곱 단계를 확인했다. [ITU-T T.800 §A.6](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=40)

SOT와 SOD를 통해 타일 부분의 번호, 길이와 패킷 시작을 확인한다. 다른 타일의 부분이 사이에 들어와도 타일별 순서와 전체 스트림 순번을 모두 보존한다. 길이를 선언하지 않은 마지막 부분에서 EOC의 위치를 확인하고 SOP 순번 내부에 나타나는 마커 모양의 바이트를 건너뛴다. 패킷 머리부와 보조 마커는 바이트를 복사하지 않고 별도 구간으로 남긴다. OpenJPEG 2.5.4의 타일 여섯 개에서 읽은 패킷 길이는 108·111·38·115·117·39바이트다. [ITU-T T.800 §A.3–A.4](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=33)

MQ 산술 디코더는 47개 확률 상태의 전이와 문맥별 우세 기호를 보관한다. 입력 구간 끝이나 종료 마커에는 가상 1 비트를 공급한다. T.88은 2026-12-13 Java 25 `tools/webfetch`로 1,219,588바이트를 조회했다. 부속서 H.2의 결정 256개가 모두 일치하며, 표본을 종료 마커 앞까지만 전달해도 같은 값을 얻는다. [ITU-T T.800 Annex C](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=79) · [ITU-T T.88 §H.2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=156)

패킷 머리부는 0xFF 뒤의 채움 0을 제외하면서 상위 비트부터 읽고, 머리부가 0xFF에서 끝나면 정렬할 때 채움 바이트를 읽는다. 패스 수의 다섯 접두부 그룹과 Lblock의 단항 증가를 검증한다. 프리싱트의 태그 트리는 루트부터 각 노드의 하한 또는 확정값을 이용해 품질 계층과 인접 코드 블록 사이에서 정보를 공유한다. 규격 표 B.5의 두 품질 계층에서 처음 포함되는 코드 블록, 0 평면 개수와 바이트 길이를 확인했다. [ITU-T T.800 §B.10](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=66)

타일 성분을 축소해 해상도별 영역을 구한 뒤 고주파 축마다 위상 차이를 적용해 서브밴드를 나눈다. 각 프리싱트의 서브밴드 교차를 코드 블록 격자로 자르고 가장자리의 빈 서브밴드를 처리한다. 프리싱트와 코드 블록 합계는 힙의 1/256 및 262,144개 중 작은 값으로 제한한다. OpenJPEG 2.5.4의 다섯 진행 순서별 3×2 타일·3계층 표본에서 PLT의 타일별 패킷 수와 계산한 108·162·36·108·162·36개가 일치했다. [ITU-T T.800 §B.5–B.9](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=64)

COD는 계층·해상도·성분의 래스터 순서와 기준 격자 위치를 포함한 다섯 패킷 진행 순서를 선언한다. 공간 순서에서는 성분 샘플 주기와 축소 비율을 적용해 프리싱트 좌표를 기준 격자로 옮긴다. RPCL·PCRL·CPRL의 OpenJPEG 2.5.4 표본은 기준 격자를 직접 순회하는 별도 계산과 각각 612개 패킷 순서가 일치했다. [ITU-T T.800 §B.12.1](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=75)

POC는 해상도·성분·계층의 진행 볼륨을 순서대로 적용하며 같은 프리싱트 계층을 두 번 배치하지 않는다. 첫 타일 부분에 POC가 있으면 타일 선언을 사용한다. 타일 부분별로 선언이 알려진 패킷 범위를 기록한다. OpenJPEG 2.5.4의 원본 패킷을 PLT로 분리해 주 머리부 및 두 타일 부분의 POC에 맞춰 배치한 표본에서 각각 72개 순서가 일치했다. OpenJPEG로 두 변형을 열어 원본 143개 화소를 그대로 복원하는 것도 확인했다. [ITU-T T.800 §A.6.6·§B.12.2–3](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=47)

PPM의 조각을 번호 순으로 연결하고 Nppm의 크기 목록을 전체 코드스트림의 타일 부분 순서에 대응시킨다. PPT는 타일마다 각 부분에서 선언한 조각의 끝을 기록한다. 두 경우 모두 개별 머리부가 마커의 경계를 넘는지 확인할 수 있게 연결 전 위치를 보존한다. 1화소의 OpenJPEG 스트림에서 머리부를 옮긴 24개 표본의 바이트를 대조했다. OpenJPEG는 22개를 복원했으며, 본문 바이트가 없는 두 변형에서는 오류를 반환했다. [ITU-T T.800 §A.7.4–5](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=52)

패킷 머리부의 포함 및 0 평면 태그 트리로 처음 나타난 코드 블록을 찾는다. 코드 블록마다 Lblock을 누적하고 패스 수에 따른 비트 길이로 각 기여분을 읽는다. 한 부호어의 바이트를 원래 패킷 구간으로 보존해 계층을 넘어 연결한다. OpenJPEG 2.5.4의 다섯 진행 순서는 각각 612개 패킷에서 계산한 길이와 PLT가 일치했다. [ITU-T T.800 §B.10.3–7](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=69)

타일 부분에서 인라인 머리부를 패킷 본문과 함께 읽거나 PPM·PPT 외부 머리부와 대응시킨다. 선택 SOP는 실제 패킷 본문 앞에서 순번을 검증하고 EPH는 머리부 끝에서 확인한다. PPT가 먼저 선언되면 타일 부분의 경계까지 이미 읽은 패킷 머리부를 보관해 다음 부분의 본문과 연결한다. PPM·PPT 머리부 이동 표본 24개에서 인라인 원본의 부호어 바이트와 일치했다. [ITU-T T.800 §A.7.4–5·§A.8.1–2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=52)

개별 패스 종료 시 패스마다 부호어가 있고, 선택적 산술 우회에서는 처음 열 패스를 MQ로 묶은 뒤 원시 패스 두 개와 MQ 정리 패스 한 개가 교대한다. 선택을 함께 쓰면 원시 패스도 각각 종료한다. OpenJPEG 2.5.4의 공식 인코더를 작업공간 밖에서 실행해 코드 블록 모드 1·4·5·63, 품질 계층 셋, 총 타일 부분 48개를 만들고 패킷 경계 288건을 대조했다. [ITU-T T.800 §B.10.7·§D.6](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=106) · [OpenJPEG 2.5.4](https://github.com/uclouvain/openjpeg/releases/tag/v2.5.4)

PLT는 타일 부분마다 번호가 매겨진 조각에서 가변 길이 정수를 읽는다. 인라인 패킷의 머리부와 SOP를 포함하고 외부 머리부의 바이트는 제외한 실제 소비 길이를 비교한다. PPT에서 빈 본문도 PLT에 한 건으로 선언되면 해당 타일 부분에 연결한다. PLT·SOP·EPH를 함께 넣어 OpenJPEG 2.5.4가 생성한 개별 종료·산술 우회 표본에서 타일 부분 경계를 확인했다. [ITU-T T.800 §A.7.3](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=51)

계수의 현재 이웃 상태로 유의성, 부호와 크기 보정의 문맥을 구한다. 수직 인과 모드에서는 네 행씩 나눈 줄무늬의 마지막 행에서 다음 줄무늬를 문맥에 넣지 않는다. 네 서브밴드별로 가로·세로·대각선 개수 조합을 전부 대조하고 부호 상쇄와 MQ 초기 상태를 확인했다. [ITU-T T.800 Annex D](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=101)

첫 비트 평면은 정리 패스부터 읽고 다음 평면부터 유의성·크기 보정·정리를 순서대로 적용한다. 정리 패스에서 고립한 네 후보를 모아 읽고 부호 있는 계수 구간의 중점은 소수부 한 비트를 유지한다. OpenJPEG 2.5.4에서 웨이블릿 분해 없이 부호화한 모드 0·4·8·12마다 원래 DC 이동 계수 609개와 비교했다. [ITU-T T.800 §D.1–4](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=100)

선택 우회는 0xFF 뒤의 채움 0을 제거하고 유의성 전파의 부호를 원시 비트 그대로 읽는다. MQ 재설정이 지정되면 패스마다 초기 확률로 되돌린다. 세그먼트 기호가 있으면 정리 뒤 균등 확률 결정 네 개가 1010인지 검사한다. OpenJPEG 2.5.4 모드 1·2·5·32·47에서 각각 계수 609개가 일치했다. [ITU-T T.800 §D.4–6](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=106)

예측 가능하게 종료한 MQ 구간은 실제 소비량과 가상 종료 바이트의 범위를 확인한다. 원시 패스는 남은 비트를 0부터 교대로 채웠는지 확인하고 마지막 바이트가 FF이면 이어 붙인 채움 바이트를 확인한다. 종료가 선언되지 않은 계층의 부호어는 끝을 보간해 읽을 수 있다. OpenJPEG 2.5.4 모드 16·63의 무분해 표본에서 각각 계수 609개를 확인했다. [ITU-T T.800 §D.4.1·§D.6](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=106)

성분별 RGN은 타일의 첫 머리부 선언이 주 머리부 선언을 덮어쓴다. 코드 블록에서 아직 읽지 않은 하위 평면을 별도 이동량으로 유지하고 최상위 유의 비트 위치를 이용해 ROI와 배경의 계수를 복구한다. 원래 무분해 회색 표본은 609개 계수로, 이동량 3·9·37·100·255를 선언한 OpenJPEG 2.5.4 입력 각각이 이에 일치했다. OpenJPEG의 디코더가 큰 세 이동량 표본을 여는 데 실패했으므로 이 경우 입력의 회색 샘플이 대조 기준이다. [ITU-T T.800 §A.6.3·Annex H](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=139)

역양자화는 지수와 보호 비트에서 크기 평면 수를 구한다. 가역의 단계는 1이며 부호 있는 중점을 정수로 자른다. 스칼라 직접은 각 서브밴드의 지수와 가수, 유도는 LL에서 분해 단계에 따라 줄인 지수를 사용한다. 비가역에서는 서브밴드의 이득과 계수 중점을 사용해 실수 계수를 복원한다. 감쇠 정도가 다른 무분해 회색 표본 두 개에서 OpenJPEG의 픽셀과 각각 609개가 일치했다. [ITU-T T.800 Annex E](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=111)

웨이블릿 한 축은 절대 짝홀에 맞춰 저주파와 고주파를 교차 배치한 샘플을 복원한다. 5/3은 음수까지 내림값을 적용하고 9/7은 정규화와 리프팅 네 단계를 사용한다. 끝 이웃은 대칭으로 확장하며 한 샘플의 홀수 원점은 절반으로 복원한다. T.800 표 J.2의 두 필터 임펄스를 짝수·홀수 원점에서 확인했다. [ITU-T T.800 §F.3.6–8·표 J.2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=121)

타일 성분은 LL부터 시작해 새 서브밴드를 절대 좌표의 짝홀 위치에 배치하고 가로·세로 순서로 합성한다. 한 단계의 결과와 다음 단계 버퍼만 유지한다. 원점 (3, 5)과 여러 타일의 OpenJPEG 2.5.4 표본에서 가역 8비트 1,036개, 16비트 323개 샘플이 정확히 일치했다. 비가역 8비트 표본 두 개의 차이는 각각 5개와 4개 샘플에서만 발생했고 최대 1이었다. [ITU-T T.800 §F.3.1–5](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=115)

성분 역변환은 같은 정밀도·샘플 주기의 첫 세 성분에만 적용한다. 이후 부호 없는 샘플의 DC를 되돌리고 정밀도 한계로 자른다. 원래 격자의 별도 평면에 저장해 38비트 정수도 유지한다. OpenJPEG 2.5.4 다중 타일 표본에서 가역 RGB 5,145개와 16비트 회색 323개가 일치했고 비가역 RGB 5,145개 중 차이 1인 샘플은 4개였다. [ITU-T T.800 Annex G](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=136)

JP2 머리부의 색 공간 후보는 부호 있는 우선순위 내림차순과 근사 등급 오름차순으로 보관한다. 팔레트는 열마다 1~38비트와 부호를 해석한다. 성분 매핑과 채널 정의는 팔레트 열 및 채널 색인을 검증한다. OpenJPEG 2.5.4 인코더의 RGBA JP2와 팔레트에서 복원한 RGBA 참조에서 sRGB 및 전체 색에 적용되는 불투명도 선언을 확인했다. [ITU-T T.800 §I.5.3.3–6](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=152) · [ITU-T T.801 §M.11.7.2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=197)

색 연관 번호에 맞게 채널을 정렬한 뒤 직접 성분이나 팔레트 열의 샘플을 반환한다. 참조 격자의 위치는 성분 샘플 주기에 맞춰 조회하고 원본 정밀도와 부호를 보존한다. PDF에서 사용할 공통 불투명도는 동일한 부호 없는 채널이 전체 색과 연결돼야 한다. OpenJPEG 2.5.4의 직접 RGBA JP2와 팔레트 JP2 참조에서 각각 32개 채널 샘플을 대조했다. [ITU-T T.800 §B.2·§I.5.3.4–6](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=156)

JPX의 첫 합성 계층과 첫 코드스트림 머리부를 각 상자 유형의 파일 순서로 선택한다. 이미지·팔레트와 색 공간·채널의 개별 선언이 있으면 같은 종류의 공통 선언을 교체한다. 첫 계층에 등록을 지정한 경우 0번 코드스트림 하나만 포함할 수 있다. 후속 계층과 코드스트림은 상자 경계를 검사해 건너뛴다. [ITU-T T.801 §M.9.2.2·§M.11.5–7](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=194)

파일 내 분할 코드스트림은 `ftbl`의 `flst`가 가리키는 `mdat` 본문을 절대 위치 순으로 모은다. `cref`는 첫 스트림을 담은 상자보다 앞의 조각을 조립한 뒤 참조 상자 유형으로 해석한다. 가역 RGB 참조 코드스트림의 SOC·SIZ·데이터·EOC 경계에 걸쳐 다섯 조각을 구성하고 OpenJPEG 2.5.4에서 인코딩한 참조의 5,145개 샘플과 대조했다. [ITU-T T.801 §M.9.2.5–6·§M.11.3–4](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=190)

계층 `opct`가 있으면 공통 채널 정의 대신 적용하며 계층 자체에 채널 정의와 함께 나오면 거부한다. 형식 0·1은 마지막 채널을 각각 직선 및 사전 곱셈 불투명도로 사용한다. 형식 2는 모든 원래 색 샘플이 부호 확장까지 검증한 키 값과 일치하는 화소를 투명하게 표시할 수 있게 한다. CRG의 성분별 등록 이동량은 채널 샘플 조회에만 적용한다. [ITU-T T.801 §M.11.7.6](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=198) · [ITU-T T.800 §A.9.1](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=55)

CBD는 복원 성분의 수와 부호·정밀도를 선언한다. MCT·MCC에서 조각이 이어지면 일련번호 순으로 본문을 복구한 뒤 비가역 배열과 성분 색인을 해석한다. MCO에 적용할 변환이 하나 있으면 타일 선언을 주 머리부보다 우선하며, 단계 0은 해당 타일에서 변환을 해제한다. 2026-12-13에 Java 25로 T.801 정오표 4 원문을 조회했고 PDF 회귀는 Java 6u45에서 확인했다. [ITU-T T.801 §A.3.6–9](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=31) · [ITU-T T.801 정오표 4 §9–12](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200605-S%21Cor4%21PDF-E&lang=e&type=items#page=10)

배열 역변환은 웨이블릿 공간 복원 샘플에 행렬을 곱하고 오프셋을 더한다. CBD가 지정한 성분 수와 깊이로 평면을 구성하며 JPX 머리부의 성분 선언은 복원 쪽과 비교한다. OpenJPEG 2.5.4 CLI는 COD 배열 변환 값 2를 거부하므로, 별도로 디코딩한 웨이블릿 RGB에서 채널을 바꾼 참조를 사용했다. 5,145개 샘플 중 3개에서만 차이가 있었고 최대 1이었다. [ITU-T T.801 §J.2–3.1.1.1](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=128) · [OpenJPEG 2.5.4 COD 처리](https://github.com/uclouvain/openjpeg/blob/v2.5.4/src/lib/openjp2/j2k.c#L2743-L2751)

NLT는 성분 역변환이나 기본 레벨 이동을 거친 샘플에 감마의 두 구간 또는 조각 선형 조회표를 적용한다. 타일과 개별 성분 우선순위로 선언을 선택하고 유형 0의 해제를 반영한다. 가역 RGB의 감마·조회표 독립 계산에 5,145개 샘플이 일치했고, 비가역 배열 변환과 조회표를 함께 쓴 별도 표본은 3개 샘플에서만 차이 1이었다. [ITU-T T.801 §A.3.10·Annex K](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=144) · [ITU-T T.801 정오표 4 §11–12](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200605-S%21Cor4%21PDF-E&lang=e&type=items#page=10)

sYCC는 원래 채널 깊이로 색차 중심을 복원한 뒤 IEC 역행렬을 적용한다. e-sYCC는 PIMA Annex B에서 지정한 두 배의 색차 계수를 사용한다. e-sRGB는 10·12·16비트 신호의 디지털 검정 오프셋과 신호 배율을 보정한 뒤 표시 색역에 맞춘다. 2026-12-13에 Java 25 웹 조회 도구로 IEC 2003 수정판과 PIMA 2001 사본을 받아 수식과 중립 패치를 대조했다. [IEC 61966-2-1:1999/Amd.1:2003 Annex F](https://cdn.standards.iteh.ai/samples/35883/64e30e67f5b64b08abf25f36106376b2/IEC-61966-2-1-Amd-1-2003.pdf#page=3) · [PIMA 7667:2001 §4.5·Annex B](https://www.13thmonkey.org/documentation/fonts/pima7667-2001.pdf#page=12)

CIELab는 각 채널의 기본 또는 명시 코드 범위와 오프셋으로 L*, a*, b*를 복원하고 지정한 백색점에서 XYZ를 계산한다. CT 조명체는 CIE 1931 관측자의 해석 근사로 플랑크 스펙트럼을 적분한다. 7500 K 표본을 CIE 2019 공식 관측자 표로 계산한 참조와 대조해 채널당 1 이내였다. ROMM RGB는 선형 구간·감마 1.8과 D50 원색 행렬을 적용하고, CMYK는 PDF의 장치 색 변환을 공유한다. 2026-12-13에 Java 25 조회 도구로 ROMM RGB와 CIE 표 원문을 확인했다. [ITU-T T.801 §M.11.7.4.1](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=195) · [ROMM RGB 변환 행렬](https://www.imaging.org/common/uploaded%20files/pdfs/Papers/2000/PICS-0-81/1637.pdf#page=6) · [CIE 1931 관측자 표](https://www.cie.co.at/datatable/cie-1931-colour-matching-functions-2-degree-observer) · [Wyman 외, CIE XYZ 관측자 근사](https://jcgt.org/published/0002/02/01/)

CIEJab 코드값은 CIECAM97s 명도 J, 채도와 색상으로 이루어진 두 직교 좌표로 푼다. PDF 출력에는 D65 백색점, 적응 휘도 16 cd/m², 상대 배경 20%, 평균 주변을 사용한다. CIECAM97s 역연산에서 파랑 반응과 휘도의 관계는 Newton 반복으로 푼다. 2026-12-13에 CIE 131의 최종 초안을 Java 25 조회 도구로 가져와 수치 예의 XYZ 두 개를 대조했고 별도 정변환으로 만든 RGB 표본을 확인했다. [ITU-T T.801 §M.11.7.4.2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.801-200208-S%21%21PDF-E&lang=e&type=items#page=197) · [CIECAM97s 최종 초안 §3.1·§4와 표 4.1](http://markfairchild.org/PDFs/CIECAM97s_TC_Draft.pdf#page=16)

ICC 입력은 지원하는 원본 색 시그니처와 PCS, 태그 표의 길이·정렬을 검사하고 JRE 공개 색 API로 D50 상대 XYZ를 구해 표시 색으로 변환한다. 프로파일을 적용할 수 없으면 우선순위가 다음인 색 선언을 시도한다. 2026-12-13에 Java 25 조회 도구로 GRACoL2006 프로파일을 받아 Java 6과 Little CMS에서 같은 상대 색도 표본을 비교했다. CMYK 5화소의 15개 출력 성분 중 14개는 일치했고 나머지 하나는 차이 1이었다. [ISO 32000-1 §7.4.9·§8.6.5.5](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=45) · [Java SE 6 ICC_ColorSpace](https://docs.oracle.com/javase/6/docs/api/java/awt/color/ICC_ColorSpace.html) · [ICC GRACoL2006 프로파일](https://registry.color.org/profile-registry/GRACoL2006_Coated1v2)

이미지 스트림의 `JPXDecode`는 마지막 필터로 처리한다. 일반 스트림 필터·암호 처리의 기존 경로에서 JPX까지의 본문을 전달하며 인라인 필터의 원시 샘플 경로에서는 거부한다. 항등 Crypt와 Flate를 거친 JP2, 별도의 개정 4 AES로 암호화한 JP2의 원래 시그니처와 치수를 확인했다. [ISO 32000-1 §7.4.9–10](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=45)

JPEG 2000 기준 격자의 치수를 PDF 사전과 대조한 뒤 원본 성분 정밀도로 색을 계산한다. PDF 색 공간은 내장 색 공간보다 우선하며 일반 색 이미지의 `BitsPerComponent`와 `Decode`는 색 계산에 쓰지 않는다. 팔레트, PDF Indexed 원시 색인과 단색·패턴 스텐실을 쪽 화소로 대조했다. 스텐실은 1비트 채널과 기존 `Decode` 극성을 사용한다. [ISO 32000-1 §7.4.9·§8.9.6.2](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=207)

활성 내장 소프트 마스크는 PDF 사전의 `SMask` 및 `Mask`에 우선한다. JPX 사전 곱셈 색은 부호 이동 전에 원래 수치에서 복원하고, PDF Indexed는 팔레트 성분을 복원한다. JPX 크로마 키와 PDF 배열 키는 색 변환 전 샘플을 비교하며 38비트 차이 1과 음수 키를 시험했다. 외부 명시 마스크와 `Matte`가 있는 소프트 마스크는 JPX와 압축 이미지를 서로 섞어 쪽에서 확인했다. [ISO 32000-1 §7.4.9·§11.6.4.3](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=353) · [ISO 32000-2 표 87 정오표](https://pdf-issues.pdfa.org/32000-2-2020/clause08.html#Table87) · [ITU-T T.800 §I.5.3.6](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.800-200208-S%21%21PDF-E&lang=e&type=items#page=159)

JRE 6u45의 64 MiB 힙에서 JPEG 2000 이미지를 6배로 배치하고, 72 DPI 렌더의 원래 화소 셀 내부를 비교했다. OpenJPEG 2.5.4의 원래 출력과 31×23 RGB JP2·JPX, 17×19 16비트 회색, 파일 내 다섯 조각의 49×35 JPX, 직접·팔레트·사전 곱셈 4×2 RGBA 표본을 대조했다. 8×4 4:2:0 sYCC에서만 96개 성분 중 32개에 차이 1이 있었다. JPEG 2000의 역행렬·8비트 반올림 정밀도 내 차이다. [OpenJPEG 2.5.4](https://github.com/uclouvain/openjpeg/releases/tag/v2.5.4)

Poppler 26.11.0 직접 렌더는 연속 RGB JP2·JPX와 회색에서 5,247개 성분이 일치했다. 4:2:0 성분 치수와 분할 JPX에는 경고가 있었고 내장 알파의 페이지 값도 OpenJPEG 대조와 달랐다. 디코딩한 RGB와 독립 외부 `SMask` 또는 `Matte`를 포함한 일반 PDF 대조판을 Poppler로 렌더한 결과, 여덟 표본의 10,560개 성분에서 최대 차이 1이었다. 직접 렌더와 대조판의 차이는 각각 구분해 기록했다. JPX 출력은 첫 계층에서 단일 코드스트림을 사용하며 여러 코드스트림을 합성하거나 외부 조각을 불러오는 경로는 지원 범위 밖이다. [ISO 32000-1 §7.4.9](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=45)

## JBIG2 이미지

기준은 ITU-T T.88(2000-02)·ISO/IEC 14492:2001과 PDF 1.7 §7.4.7의 내장 방식이다. 파일 머리부와 독립 파일의 끝 세그먼트를 제거하고, 쪽 0 세그먼트는 `JBIG2Globals`로 전달한다. 개별 XObject는 양수 쪽 번호 하나의 이미지를 담는다. 부속서 H의 세 쪽 입력은 2026-12-13 Java 25의 조회 도구로 Artifex 0.20에서 확인했으며, 860바이트와 SHA-256 `72F995D9CA340913D0558CE49EA61226C6C6E423B28A63111D537455E944FDCB`다. 규격 그림과 두 개의 독립 디코딩 경로를 검증 자료로 사용한다. [ITU-T T.88 부속서 H](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=135) · [Artifex 0.20 시험 파일](https://github.com/ArtifexSoftware/jbig2dec/blob/0.20/annex-h.jbig2) · [ISO 32000-1 §7.4.7](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=41)

`PdfJbig2Segment`는 머리부와 본문을 각각의 PDF 스트림 경계 안에서 읽은 뒤 부호 없는 번호 순서로 참조를 연결한다. 참조 번호는 현재 번호 256·65,536 경계에 맞춰 1·2·4바이트를 읽고, 짧거나 확장된 참조 수와 쪽 소속·종류를 대조한다. 세그먼트 8,192개와 참조 65,536개를 한 이미지의 상한으로 둔다. 길이를 생략한 유형 38은 부호 방식에 맞는 종료 표식과 실제 행 수를 기록한다. 규격 PDF 예제와 부속서 H의 64×56 두 쪽 및 37×8 한 쪽에서 전역·쪽 세그먼트 참조를 확인했다. [ITU-T T.88 §7.2–3·§7.4.6.4](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=58)

쪽 비트맵은 검정 1의 상위 비트 우선 바이트를 저장하고, 원본 비트의 정렬과 양쪽 클립을 적용해 OR·AND·XOR·XNOR·REPLACE를 계산한다. PDF 이미지 샘플을 내보낼 때 검정은 0으로 바꾼다. 높이를 모르는 줄무늬 쪽은 PDF 이미지의 사전 치수로 할당하며 마지막 줄무늬 행과 대조한다. 기준 비트별 계산에서 다섯 연산과 27개 배치의 7,020개 비트가 일치했다. [ITU-T T.88 §7.4.1·§7.4.8–10·§8.2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=64)

JBIG2 MMR은 기존 `PdfFax` T.6 행 디코더의 기준 전환을 사용한다. 행에 T.6 확장은 허용하지 않는다. 입력 범위가 정해졌으면 가능한 EOFB를 포함한 범위 전체를 소비하고, 다음 MMR 본문과 이어질 때는 EOFB 두 부호를 확인해 다음 바이트로 진행한다. T.88 부속서 H 첫 쪽의 일반 영역을 별도 PDF에 넣어 Poppler 26.11.0 432 DPI로 참조 비트맵을 만들었다. 원본 셀 내부의 2,376개 비트가 모두 일치했고, 두 번째 쪽 산술 부호 영역의 독립 출력도 같은 비트맵이었다. [ITU-T T.88 §6.2.6·§H.1](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=32)

산술 일반 영역은 그림 3~6의 읽기 순서로 문맥 비트를 모은다. 적응 위치를 옮기거나 겹쳐도 할당 비트와 그림 8~11의 전형 예측 문맥은 그대로 사용한다. 행을 예측한 경우 이전 비트를 복사하고, 명시 행에서 건너뛰는 비트의 결정은 읽지 않는다. Poppler 26.11.0과 이동 적응 좌표를 쓴 17×9 표본 네 개의 612비트, 부속서 H 두 번째 쪽의 2,376비트를 각각 대조했다. [ITU-T T.88 §6.2.5.3–7](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=28)

일반 영역의 길이 미지정 MMR은 T.6 EOFB 뒤에 오는 두 0 바이트를 별도로 확인한다. 산술 본문은 FLUSH 종료 표식을 검증한다. 길이 미지정 입력은 별도 4바이트의 실제 행 수만큼 그린다. 부속서 H의 MMR·산술 일반 영역을 각각 64×56 쪽에 배치해 Poppler 26.11.0의 셀 내부 샘플 3,584개와 대조했다. [ITU-T T.88 §7.4.6.4·§8.2·§E.2.9](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=83)

사용자 허프만 표는 부호 있는 32비트 경계, 비트 단위의 접두어·범위 길이, 선택 OOB를 해석한다. 같은 길이의 접두어는 필드 순서를 유지하며, 길이 0인 행은 트리에 넣지 않는다. 범위 바깥의 값은 32비트 접미를 더하거나 빼므로 Java `long`을 사용한다. §B.4의 표 B.1 전송 예와 255비트 접두어, 범위를 넘는 부호, 정렬 뒤의 독립 본문을 확인했다. [ITU-T T.88 부속서 B.2–4](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=100)

표준 허프만 B.1~15는 규격 행 순서로 한 번 컴파일한다. 독립 이진 접두어로 184개 행을 대조하고 범위 끝과 OOB를 포함한 319개 결과를 확인했다. B.9의 779 및 1291 범위와 B.10의 102 범위는 같은 판본의 프랑스어판과 §B.3에서 산출한 접두어를 적용했다. 프랑스어판은 2026-12-13 Java 25 웹 조회 도구로 가져왔다. [ITU-T T.88 영어판 부속서 B.5](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=103) · [ITU-T T.88 프랑스어판 표 B.9–10](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-F&lang=e&type=items#page=113)

산술 정수는 필드마다 512개 확률 상태를 유지한다. 부호와 크기 접두어 뒤 2·4·6·8·12·32비트 접미를 읽으며 음의 0은 OOB로 처리한다. IAID는 식별자의 앞선 비트 전부를 문맥에 넣고 길이 0은 부호를 소비하지 않는다. Annex E.2의 구간·레지스터 연산으로 별도 생성한 스트림에서 정수 33개와 10비트 심벌 ID 17개가 일치했다. [ITU-T T.88 부속서 A](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=96) · [ITU-T T.88 부속서 E.2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=117)

개선 영역은 기존 출력 4비트와 참조 9비트 또는 6비트를 각각 읽기 순서로 수집한다. 전형 행에서는 위치를 맞춘 3×3 참조의 모든 비트가 같을 때만 그 값을 재사용한다. 부호 있는 가로·세로 변위, 이동한 적응 위치와 참조 경계의 0을 포함한 두 13×9 산술 표본을 독립 MQ 부호로 검증했다. 각 표본에는 예측·비예측 행과 명시·암시 샘플이 들어 있다. [ITU-T T.88 §6.3.5](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=34)

쪽을 직접 참조하는 개선 영역은 지정 사각형의 현재 값을 복사한 뒤 REPLACE로 합성한다. 다른 영역을 참조할 때는 위치·치수·합성 연산을 확인하고 대상 보조 비트맵을 한 번 소비한다. 전형 예측이 없는 바이트 정렬 쪽 참조와 중간 연쇄를 Poppler 26.11.0 432 DPI로 표시해 364개 비트를 대조했다. Poppler의 전형 예측 표본과 비정렬 REPLACE 표본 일부는 달랐다. 2026-12-13에 확인한 Poppler Gitiles `104cc386`의 전형 예측 코드에서는 화소 반복문에서 SLTP를 읽는다. 구현은 T.88에 따라 행마다 읽고, 두 차이는 독립 MQ 부호와 비트별 배치 기대값으로 검증했다. [ITU-T T.88 §6.3.5.6·§7.4.7·§8.2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=86) · [Poppler JBIG2Stream.cc](https://skia.googlesource.com/third_party/poppler/+/104cc3864bc75dedef3860a44164967afbbcd48b/poppler/JBIG2Stream.cc#3764)

패턴 사전은 같은 크기의 패턴을 좌우로 맞댄 비트맵을 디코딩한다. 산술 방식은 이전 패턴의 같은 위치를 적응 문맥에 포함한다. 합성할 때 사전에서 해당 패턴만 선택하며 바이트 단위 원본과 대상의 경계를 자른다. 부속서 H의 세그먼트 5·12에서 읽은 16개 패턴을 각각 그림 H.7의 256개 셀 중심과 대조했다. [ITU-T T.88 §6.7·§7.4.4·그림 H.7](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=144)

회색조 평면은 최상위부터 읽으며 직전 복원 비트와 XOR해 현재 색인에 붙인다. MMR 평면마다 EOFB를 읽고 산술 평면은 단일 MQ 구간과 확률 상태를 공유한다. 부속서 H의 두 8×9 색인 배열, 별도 MQ로 작성한 3단계 생략 격자와 패턴 수를 넘는 색인의 거부를 확인했다. [ITU-T T.88 부속서 C.5·H.1](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=112)

하프톤은 격자 원점의 부호를 유지하고 두 축의 고정소수 위치를 화소 경계로 내림한다. 영역에 닿지 않는 칸은 생략 마스크에 넣고, 나머지는 행 우선 순서로 겹침을 합성한다. 부속서 H의 두 하프톤을 각각 64×56 단독 PDF에 넣어 Poppler 26.11.0 432 DPI 출력의 7,168개 셀 내부 비트를 대조했다. 별도 산술 표본에서 음의 원점, 기울기, 부분 클립, 기본 검정과 XOR를 확인했다. [ITU-T T.88 §6.6.5·§7.4.5](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=54)

문자 영역은 35개 정준 반복 부호로 심벌 ID의 길이를 읽는다. 길이 0을 생략해도 나머지 ID의 원래 사전 색인을 유지한다. 영어판 §7.4.3.1.7 예제 1의 전송 예에는 0 바이트가 하나 빠져 있어 아래 단계의 35개 선언에 맞춰 복원했다. 별도로 계산한 28개 사용 ID와 최대 길이 138의 0 반복을 검증했다. [ITU-T T.88 §7.4.3.1.7](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=74)

직접 부호 심벌 사전은 높이 등급과 OOB로 끝나는 너비 증분을 읽는다. 허프만 사전의 공동 비트맵은 선언한 바이트 구간에서 원시 행 또는 MMR로 복원한다. 산술 사전은 개별 심벌 비트맵의 확률을 공유하며 보관된 문맥은 각 참조 작업에 복사한다. 부속서 H의 MMR·원시·산술 사전과 표준·사용자 높이 표를 검증했고, 독립 산술 사전에서 내보내기 생략 및 문맥 재사용을 확인했다. [ITU-T T.88 §6.5.5–10·§7.4.2·부속서 E.3.8](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=46)

문자 영역은 띠의 T 증분, 각 띠 처음의 S 증분과 이어지는 간격을 읽는다. 주 진행 방향은 심벌 크기로 이동하며 교차 방향은 참조 모서리의 크기 보정을 적용한다. 부속서 H 두 쪽에서 분리한 문자 영역은 Poppler 26.11.0의 432 DPI 출력 7,168비트와 일치했다. 별도 산술 부호에서 네 모서리와 두 진행 방향을 기본 검정·XOR·클립과 함께 검증했다. [ITU-T T.88 §6.4.5–10·§7.4.3](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=40)

문자 인스턴스는 개선 표시를 읽고 원래 너비·높이에 부호 있는 차를 더한다. 참조 변위에는 각 차의 절반을 내림한 값을 더한다. 산술 본문은 정수와 비트맵이 같은 MQ 부호 구간을 사용하며 허프만 본문은 선언한 길이만큼 정렬한 하위 멤버로 읽는다. 별도 생성한 두 작은 표본에서 개선 심벌 두 개와 원래 심벌 하나의 배치 결과 312비트가 Poppler 26.11.0 432 DPI 출력과 일치했다. [ITU-T T.88 §6.4.11·§7.4.3.1.2](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=43)

심벌 사전의 집계는 먼저 정의한 심벌만 고정 너비 ID로 참조한다. 단일 인스턴스는 명시 참조 이동을 적용하며 여러 인스턴스는 문자 띠에 왼쪽 위 기준으로 배치해 OR 합성한다. 문맥 상속은 부호·집계 방식, 두 템플릿과 적응 좌표가 모두 같은 마지막 참조 사전에서 수행한다. 독립 허프만 및 산술 집계와 부속서 H 세 쪽의 7,464개 비트를 확인했다. 부속서 H 판정은 Poppler 26.11.0 432 DPI 출력의 셀 내부를 사용했다. [ITU-T T.88 §6.5.8.2·§7.4.2.2·부속서 E.3.8](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=49)

PDF 이미지 XObject는 선행 바이트 필터를 처리한 뒤 단일 1비트 성분의 JBIG2 데이터를 해석한다. `JBIG2Globals`는 별도 간접 스트림으로 열어 그 스트림의 자체 필터와 복호화를 적용한다. 일반 Gray 이미지와 반전 스텐실에서 같은 전역 사전과 샘플 극성을 확인했다. ISO 32000-1 예제의 3,432개 화소를 Poppler 26.11.0 432 DPI 출력과 대조해 SHA-256 `9d8dc6f2e3cd167335079f50a3dff18298ab35a6bcad2770d82e79b1a2209796`을 확인했다. 별도 개정 4 AES 문서는 이미지에 명시 Crypt·Flate를, 전역 스트림에는 자체 키의 기본 AES와 Flate를 적용했다. [ISO 32000-1 §7.4.7·§7.4.10](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=41)

프로필 세그먼트는 첫 전역 목록과 추가 쪽 목록의 배치 및 포함 관계를 확인한다. 비필수 확장과 주석은 쪽 화소에 영향을 주지 않으며 알려지지 않은 필수 확장은 미지원 오류를 낸다. 여기서 검증한 범위는 T.88 2000-02의 내장 흑백 부호화다. 세 쪽짜리 부속서 H PDF를 만들고 하나의 Flate 전역 스트림을 공유하며 순서를 바꿔 페이지를 렌더링했다. 각 페이지의 셀 내부 7,464개 비트가 Poppler 26.11.0 432 DPI 출력과 일치했다. 인라인 사용, 순환·누락 전역 참조, 치수, 필터 순서, 이미지·쪽 작업 한도의 거부도 확인했다. [ITU-T T.88 §7.4.12–15·부속서 H](https://www.itu.int/rec/dologin_pub.asp?id=T-REC-T.88-200002-S%21%21PDF-E&lang=e&type=items#page=90) · [ISO 32000-1 §7.4.7](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=41)

## 투명도 합성

표 136의 분리 모드 12개 및 Compatible 별칭, 표 137의 비분리 모드 네 개를 정규화한 성분에 적용한다. 감산 성분은 보수를 써서 계산하며 CMYK의 비분리 혼합에서 K는 Luminosity일 때 원본, 나머지는 배경에서 가져온다. 알파를 적용할 때 배경·원본·혼합 결과를 각각 가중한 뒤 합성 알파로 정규화한다. 독립 계산으로 RGB 16개 모드, 두 색역 경계, Gray와 CMYK 및 부분 알파를 대조했다. [ISO 32000-1 §11.3.3–7, 표 136–137](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=332)

ExtGState의 BM 배열은 처음 인식한 이름을 고르고 인식할 이름이 없으면 Normal로 처리한다. q와 Q의 그래픽 상태 복사에 BM을 포함한다. 경로·이미지·일반 음영은 Java2D가 보내는 원본·대상 색 모델에서 비사전 곱 sRGB를 얻어 합성하며 실제 래스터 영역의 작업량을 쪽 한도에 포함한다. Poppler 26.11.0 432 DPI 출력의 평탄색 7곳에서 성분별 차이는 최대 1이었다. 사전 곱 바이트·정수 모델, 각자 이동한 래스터 원점, 투명 원본과 작업 한도 오류를 따로 검증했다. [ISO 32000-1 §11.6.3](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=348)

쪽은 먼저 투명 배경에 합성하고 최종 RGB 값을 흰색 매체 위에 표시한다. 고립 폼은 호출자의 클립과 폼 Matrix·BBox 교차로 한정한 투명 계층에서 그린다. 내부 혼합·불투명도를 Normal 및 1로 초기화하고 외부 혼합·불투명도는 결과에 한 번 적용한다. Poppler 26.11.0 432 DPI 출력과 쪽의 최초 Screen 및 중첩 고립 폼의 7개 화소를 비교해 성분 차이 최대 1을 확인했다. [ISO 32000-1 §11.4.5·§11.4.7·§11.6.6](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=346)

비고립 폼은 상위 쪽이나 그룹의 현재 장치 화소로 초기 배경을 채운다. 표시를 하나씩 합성하면서 그룹 자체의 알파를 추적하고, 외부 합성 전에는 사전 곱 결과에서 아직 남은 초기 배경의 기여를 빼고 그룹 알파로 나눈다. 불투명 배경과 반투명 배경에서 중첩 내부 Multiply·Screen을 독립 사전 곱 수식으로 비교했다. 평탄색 9곳의 차이는 실수식을 바이트로 반올림한 값에서 최대 1이었다. Poppler 26.11.0은 그중 7곳에서 최대 1, 중첩 Screen 두 곳에서 최대 8과 4의 차이가 있었다. [ISO 32000-1 §11.4.4·§11.4.8](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=345)

녹아웃 그룹은 새 표시를 최초 배경과 합성하고, 새 표시의 모양이 덮는 비율만큼 이전 그룹 색과 알파를 교체한다. 비고립 하위 그룹도 부모 녹아웃의 최초 배경을 받는다. 50% 모양의 경계와 25% 불투명도, 알파 0에서 AIS의 두 값 및 중첩 표본을 독립 수식으로 확인했다. Poppler 26.11.0에서는 해당 표본의 겹침이 일반 합성과 같았다. 한 표본의 출력은 독립 수식과 구현이 RGB 191·191·255, Poppler가 191·95·159였다. [ISO 32000-1 §11.4.8·§11.6.4.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=347)

명시 장치 색 공간과 상속된 공간에서 성분별 순서대로 합성하고, 출력 매체 단계에서만 sRGB로 표시한다. CMYK 쪽에서 비고립 폼의 Screen 결과는 C 0.5625, K 0.0625로 독립 계산했다. 해당 채우기와 획이 RGB 96·239·239로 표시됨을 확인했다. 별도 Gray 폼의 Multiply와 CMYK에서 Gray로 넘어가는 단색 변환도 대조했다. 보정·ICC 및 이미지·음영 성분 보존은 P61-05-f3d2에서 이어서 작업한다. RGB에서 CMYK로 변환할 때 사용하는 기본 검정량은 세 밑색 중 최소이며 같은 양을 각 밑색에서 뺀다. [ISO 32000-1 §10.3·§11.3.4·§11.6.6](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=350)

CalGray와 CalRGB는 공유 XYZ 변환의 역행렬과 감마 역함수를 사용한다. 장치 기본 색도 그룹 혼합 공간으로 적용한다. ICC는 GRAY·RGB·CMYK의 태그 경계와 양방향 LUT 또는 행렬·TRC를 확인한 뒤 JRE 공개 색 관리 API로 양방향 변환한다. JDK 6u45 내장 선형 RGB 프로파일에서 혼합된 RGB 131·78·210 및 역변환을 거친 RGB 90·68·116을 Little CMS 2.19와 대조했다. RSWOP의 4채널 LUT 양방향 변환을 별도로 열어 보았다. Lab, 특이 CalRGB, 일방향 ICC는 그룹 공간으로 거부한다. 현재 서로 다른 보정·ICC 공간은 sRGB로 매개하여 화면 색역 밖의 중간 성분이 제한될 수 있다. [ISO 32000-1 §11.3.4·§11.6.6](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=324)

이미지와 직접 음영은 혼합 전 8비트 프로세스 래스터를 사용한다. 원래 CMYK의 K는 별도 평면에 두고 같은 장치 기하, 샘플 보간, 마스크를 거쳐 나머지 채널과 함께 합성한다. CMYK 페이지의 ASCIIHex 이미지와 축 음영에서 양 끝과 중간값, 절반 알파의 소프트 마스크를 독립 Screen 계산으로 대조했다. [ISO 32000-1 §11.3.4·§11.6.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=349)

타일 패턴은 현재 모양과 클립을 전체 셀에 적용한 한 개의 비고립 그룹으로 합성한다. 셀 리소스에서 배경 독립을 확인하면 고립 계층을 사용하고 정수 장치 격자의 단일 텍스처를 재사용할 수 있다. 배경이 서로 다른 두 행에서 겹친 Multiply 셀의 α를 각각 0.5와 0.75로 구해 외부 Screen과 0.5 불투명도를 한 번 적용한 다섯 화소를 대조했다. [ISO 32000-1 §11.6.7](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=353)

음영 패턴은 비고립 녹아웃 그룹에서 Background를 그린 뒤 내부 그래픽 상태를 적용한 음영을 그린다. 음영이 자신의 BBox와 정의역 안에서 배경을 모양으로 지우고 최초 배경에 혼합한다. 회색 쪽 배경과 내부 Multiply, 외부 Screen에서 RGB 143·128·128을, Background만 칠한 구간에서 RGB 128·191·128을 대조했다. 이전 투명 배경 표본도 녹아웃 식에 맞춰 RGB 239·191·207로 갱신했다. [ISO 32000-1 §11.4.8·§11.6.7](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=353)

그래픽 상태 Alpha 마스크는 gs의 CTM과 G 폼 Matrix를 결합하고 현재 표시가 덮는 부분의 알파만 계산한다. 마스크 폼의 BBox 밖에는 입력 0으로 전달 함수를 평가한 값을 사용한다. 경로, 고립 폼, 타일 패턴과 함께 적용해 조정한 알파 0.25·0.75·1을 확인했다. 녹아웃에서 0 마스크는 AIS 값에 따라 불투명도 또는 모양을 제한한다. [ISO 32000-1 §11.5.2·§11.6.4.3·§11.6.5.2](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=347)

Luminosity 마스크는 고립 여부에 따라 BC를 마지막 합성 또는 초기 배경에 사용한다. BBox 외부에도 BC의 명도와 같은 전달 함수를 적용한다. 반투명 Multiply 표본에서 고립·비고립 결과의 마스크 입력 0.331·0.211을 독립 계산했다. CalGray 감마와 CMYK의 기본 검정, ICC 선형 RGB의 원색 XYZ 태그에서 구한 Y도 비교했다. 잘못된 BC와 혼합 공간은 진단한다. [ISO 32000-1 §11.5.3·표 144](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=344)

이미지에 명시 또는 색상 키 마스크가 있거나 SMask·JPX 소프트 알파를 사용하는 경우 해당 이미지 마스크를 먼저 선택한다. 소프트 이미지를 불투명도로 해석하는 녹아웃에서 색·알파 래스터와 구분한 이미지 모양을 유지한다. 한 시험 쪽에서 이미지 불투명도 0은 AIS가 false일 때 앞 표시를 지웠고, true일 때 앞 표시를 보존했다. [ISO 32000-1 §11.6.4.2–3](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=346)

결합 채우기·획은 투명도가 있는 경우 비고립 녹아웃 그룹을 만든다. 채우기와 획에 각각의 BM과 마스크를 적용한 다음 획의 모양으로 겹친 채우기를 덮는다. 회색 배경, Multiply, 50% 마스크에서 채우기 한 곳과 획의 안팎을 대조했다. 불투명도 0인 획과 주위 채우기도 검증했다. [ISO 32000-1 §11.6.2·§11.7.4.4](https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=365)

통합 표본은 회색 배경 위 고립 폼 안에 Flate 벡터·타일·RGB 이미지를 그린다. 이미지에는 ASCIIHex SMask, 폼에는 Gray Luminosity 마스크와 Multiply를 적용한다. JRE 6u45에서 PDF 회귀 339건을 통과했다. 432 DPI에서 Poppler 26.11.0과 비교한 평탄 화소 8곳 중 6곳은 같았고, 이미지가 경로 또는 타일과 반투명하게 겹친 두 곳에서 한 성분이 각각 1만큼 달랐다. 마스크 폼 순환, 중첩 계층 메모리 한도와 누적 작업 한도도 확인했다. [ISO 32000-1 §11.3–11.6](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf#page=319)

## 브라우저 PDF 탐색

선택 공급자가 활성인 응답에 PDF MIME 또는 서명이 있으면 브라우저가 원본 바이트를 보관하고 생성 HTML을 파서에 전달한다. 큰 응답은 기존 미디어 스풀을 사용하며 최대 1 GiB까지 보관한다. 응답을 버리면 스풀 파일을 삭제한다. 첨부 응답과 공급자가 비활성인 응답은 기존 다운로드 정책을 따른다. JRE 6u45의 루프백 시험에서 원본 바이트, 캐시 재사용, 스풀 수명 및 첨부 우선순위를 확인했다.

확정한 생성 문서는 PDF 작업 스레드에서 원본을 열고 쪽 이미지를 문서 큐에 보낸다. 이전 렌더 요청이 늦게 끝나도 현재 배율을 덮지 않는다. 원본 응답을 쓰는 PDF 핸들을 먼저 닫은 뒤 스풀을 해제한다. 쪽 레이블·암호 입력은 공통 HTML 편집기를 사용한다. 내부 링크의 쪽·명시 배율을 적용하고 외부 URI를 같은 브라우징 문맥의 링크 경로에 전달한다. JRE 6u45에서 실제 Swing 입력과 패널 화소 및 암호화 PDF를 확인했다.

PDF의 도구 모음과 우클릭 메뉴는 원 응답을 공통 다운로드 작업에 넘긴다. 엔진을 닫은 뒤에도 진행 중인 저장이 있으면 응답을 유지한다. 인쇄는 PDF 매체와 크롭을 사용하고 접수한 작업이 끝날 때 엔진을 해제한다. JRE 6u45에서 URL의 파일을 바꾼 뒤 표시한 응답을 바이트 단위로 저장했고, 가짜 프린터가 브라우저 폐기 뒤 회전한 400×200포인트 용지에 인쇄 전용 주석을 그렸다.
