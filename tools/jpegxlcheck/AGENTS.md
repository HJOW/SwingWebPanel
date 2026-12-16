# jpegxlcheck (AI용)

P63-05-a2-b3의 ISO/IEC 18181-3:2025 참조 화소 비교를 보조한다. 복호 자료의 화면용 양자화 이전 정수 표본을 공식 NPY와 비교한다. `build.bat` 또는 `build.sh`로 Java 6 클래스를 생성한 뒤 `run.bat <decoded.raw> <reference_image.npy> <depth> <rms> <peak>` 또는 `run.sh`를 실행한다.

입력 복호 자료는 프레임·행·열·채널 순서의 헤더 없는 little-endian 부호 있는 32비트 정수다. 모든 채널에서 같은 원래 정수 깊이(1~16비트)를 써야 한다. 음수와 공칭 최대를 넘는 표본을 자르지 않고 그대로 비교한다. NPY는 버전 1.0~3.0의 C 순서, little-endian float32, 차원 네 개다. 두 파일의 색 공간·채널·프레임 순서가 같아야 한다. 출력은 프레임·채널별 표본 수·RMS·최대 오차와 `PASS`·`FAIL`이다. 종료 코드 0은 범위 내, 1은 범위 위반, 2는 입력 오류다.

도구는 색 공간 변환, 부동 소수점 깊이의 원본 복호, 별도 메타데이터나 JPEG 비트스트림 비교를 수행하지 않는다. 한 명령은 주어진 두 오차 한도를 모든 프레임과 채널에 적용하므로, 사례별 한도는 반드시 manifest와 맞춘다. 제품과 제품 시험은 이 도구에 의존하지 않는다. [공식 전자 첨부](https://standards.iso.org/iso-iec/18181/-3/ed-2/en/) [공개 적합성 모음](https://github.com/libjxl/conformance)

JDK·JRE 6u45에서 원본 9비트 `alpha_triangles`와 오차 한도를 낮춘 대조 실행을 확인했다. 입력은 `tools/webfetch`·JRE 25로 받은 ISO/IEC 18181-3 2판 자료와 공개 manifest로 확인한 로컬 파일이다. 조회일은 2026-12-16이다.
