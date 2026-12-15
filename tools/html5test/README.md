# html5test

HTML5test 사이트(https://html5test.co/)를 실제 SwingWebPanel 컴포넌트나 데스크톱 앱에서 열고, 사이트가 보여 준 점수와 항목별 결과를 파일로 저장하는 도구입니다. 사이트가 "지원 안 함"으로 표시한 항목이 정말 지원되지 않는지 확인하는 데 씁니다.

## 준비

1. 선택 모듈(비디오, PDF)을 포함한 데스크톱 실행 JAR을 만듭니다.

   ```sh
   mvn -B -o -Pdesktop-video,desktop-pdf package
   ```

2. 도구를 JDK 6으로 컴파일합니다.

   ```sh
   tools/html5test/build.sh        # Windows: tools\html5test\build.bat
   ```

## 사용법

저장소 루트에서 실행합니다. 인터넷 연결과 화면이 필요합니다.

```sh
# 브라우저 컴포넌트(기본 설정)로 확인
tools/html5test/run.sh --out build/html5test/component

# Java 호스트에서 FileSystem API를 활성화한 컴포넌트로 확인
tools/html5test/run.sh --file-system --out build/html5test/filesystem

# 데스크톱 앱으로 확인(설정은 지정한 임시 홈에 저장)
tools/html5test/run.sh --mode desktop --home build/html5test/home --out build/html5test/desktop

# 결과를 읽은 뒤 확인 식을 같은 페이지에서 실행
tools/html5test/run.sh --out build/html5test/probe --probe probes.txt
```

옵션

- `--out DIR`: 결과를 저장할 폴더(필수)
- `--mode component|desktop`: 컴포넌트 또는 데스크톱 앱(기본 component)
- `--url URL`: 시험 주소(기본 https://html5test.co/)
- `--video`: 컴포넌트에서 선택 비디오 모듈을 켭니다.
- `--file-system`: 컴포넌트에서 레거시 FileSystem API를 활성화합니다. 기본 컴포넌트와 데스크톱 설정에서는 꺼져 있습니다.
- `--ua AGENT`: 컴포넌트의 기본 User-Agent 뒤에 텍스트를 붙입니다. 사이트의 브라우저 판정이 결과에 주는 영향을 확인할 때 씁니다.
- `--timeout 초`: 점수를 기다릴 시간(기본 900초)
- `--probe FILE`: 한 줄에 하나씩 적은 JavaScript 식을 점수 표시 뒤에 실행합니다. `#`으로 시작하는 줄은 주석이고, `@wait 3000`처럼 쓴 줄은 이미지 적재 같은 비동기 작업을 기다립니다(밀리초).
- `--home DIR`: 데스크톱 앱이 쓸 사용자 홈. 실제 설정을 바꾸지 않으려면 지정하세요.

## 결과 파일

- `summary.txt`: 점수와 사이트가 지원하지 않는다고 표시한 행 목록
- `report.tsv`: 모든 결과 행(키, 행 class, 결과, 항목 이름)
- `console.txt`: 페이지의 콘솔 메시지
- `probes.txt`: 확인 식과 그 결과

종료 코드는 0(성공), 1(시간 초과·실패), 2(인수 오류), 3(화면 없음)입니다.

사이트의 결과는 감지 스크립트의 판정일 뿐이므로, 실제 지원 여부는 확인 식과 제품 시험으로 다시 확인해야 합니다.
