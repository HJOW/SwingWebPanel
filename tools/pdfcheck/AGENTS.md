# pdfcheck

PDF 엔진과 독립 렌더러의 고정 DPI 출력을 비교하고 페이지 처리 시간과 힙 풀 통계를 수집한다(P61-08). 제품 JAR와 시험 코드는 도구에 의존하지 않는다. 도구만 PDF 패키지에서 패키지 지역 엔진 진입점을 호출한다.

## 빌드 및 실행

- 제품 모듈을 Maven으로 패키징한 뒤 저장소의 JDK 6 설정을 사용하는 build.sh 또는 build.bat를 실행한다.
- 기본 클래스패스는 pdf/target/swingwebpanel-pdf.jar, browser/target/swingwebpanel-browser.jar, engine/target/swingwebpanel-js.jar다. PDFCHECK_CP로 세 JAR가 있는 다른 경로를 지정할 수 있다.
- run.sh와 run.bat는 Java 6에서 머리 없는 모드와 64 MiB 힙으로 실행한다. 실제 실행 JRE는 Windows Java 6u45다.

| 명령 | 입력 | 출력 |
| --- | --- | --- |
| render | PDF, 1부터 시작하는 쪽 번호, DPI, 대상 PNG | PNG 파일과 쪽·DPI·치수 |
| compare | 실제 PNG, 참조 PNG, 성분 허용 오차, 초과 허용 화소 수 | 비교한 화소·최대 및 평균 오차·초과 수·처음 초과한 화소 좌표 |
| measure | PDF, DPI, 1부터 시작하는 첫 쪽 번호, 연속 쪽 수 | 열린 시간, 열기 포함 첫 그리기, 후속 최대 시간, 최대 래스터, 힙 상한과 힙 풀별 최대값 합계 |
| print-ps | PDF, 새 PostScript 파일 | 독립 PdfViewer를 JRE의 공개 PostScript Pageable 서비스에 대화 상자 없이 인쇄한 파일과 바이트 수 |

JRE 6u45에서 `print-ps`를 실행했다. 외부 PDF 작성 장치에 전달하는 단계는 이 도구 밖에서 실행하며 제품과 도구의 실행 클래스패스는 외부 변환기에 의존하지 않는다.

종료 코드는 0 성공, 1 비교 실패 또는 JDK 초기화 실패, 2 인수·입출력 또는 컴파일 오류다. DPI는 1–2400, 연속 쪽 수는 1–512다. PNG는 4,194,304화소 이하여야 한다. 치수가 다르면 비교가 실패한다. 허용치는 화소마다 ARGB 중 가장 큰 성분 차이에 적용한다. 평균에는 그 화소별 값을 사용한다.

참조 PNG는 동일한 DPI·크롭·회전에서 별도로 만든다. 색과 폰트가 다른 표본의 허용치와 근거, 독립 렌더러 판본은 진행 문서에 기록한다. 힙 풀 최대값의 합계에서 각 풀의 최대값 발생 시점은 서로 다를 수 있다. 도구 출력은 P61-08의 시험 결과와 함께 사용한다.
