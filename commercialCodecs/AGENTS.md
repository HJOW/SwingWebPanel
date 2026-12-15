# commercialCodecs 작업 안내

별도 검토용 순수 Java AAC-LC 복호 소스, AC-3·E-AC-3 공용 프레임 헤더 파서 및 전용 시험을 보관한다. 루트 `AGENTS.md`의 Java 6, 인코딩, Javadoc 및 커밋 규칙을 적용한다. 이 디렉터리는 루트 Maven 모듈 목록, 브라우저 자동 디코더 등록, 데스크톱 조립 및 배포 프로필에 넣지 않는다. 기존 소스 보관과 상용 기술 제외 정책은 [오디오 코덱 기록](../docs/progress/html5test.md#상용-코덱-범위-2026-12-16)에 남긴다.

- `src/main/java`는 브라우저 모듈의 공개 Java 형식과 MP4 역다중화기를 사용한다. 브라우저의 소스가 이 디렉터리의 타입을 참조해서는 안 된다.
- 루트에서 Maven으로 브라우저 JAR를 만든 뒤 `commercialCodecs/build.sh` 또는 `commercialCodecs\build.bat`를 명시적으로 실행한다. `JAVA6_HOME`은 루트의 JDK 확인 스크립트가 해석한다. 결과는 `commercialCodecs/build/swingwebpanel-commercial-codecs.jar`이다. 종료 코드 0은 성공, 그 외는 JDK·기본 JAR 또는 컴파일 오류다.
- `src/test/java`는 AAC 생성 자료 시험과 참조 PCM 비교, 두 Dolby Digital 헤더 형식의 시험을 포함한다. 재사용하는 시험 도우미와 시험 입력은 `browser/target/test-classes`에 있다. 실행 방법은 README를 따른다.
