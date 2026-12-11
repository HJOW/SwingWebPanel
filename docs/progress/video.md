# P34 선택형 CPU 비디오 재생

## P34-02-a WebM 영상 패킷 색인 (2026-12-11)

`WebmFile.parseVideoSource`는 기존 EBML 판독기로 영상 트랙의 블록과 타임스탬프를 색인한다. 패킷의 오프셋과 크기를 보관하고 SimpleBlock 키 플래그와 BlockGroup의 ReferenceBlock을 구분한다. 블록에 길이가 없으면 트랙의 DefaultDuration을 반환한다. 오디오 전용 입구는 기존 레이싱과 잘린 꼬리 처리 정책을 사용한다. 영상 입구는 완전한 WebM 리소스를 기준으로 잘린 요소와 시각 오버플로를 거부하고 트랙 수와 패킷 수를 제한한다. 영상 레이싱은 미지원으로 보고한다.

`mvn -B -o -pl browser -am test -Dtest.filter=Webm`에서 JRE 6u45 WebM 시험 17건이 통과했다. `WebmVideoIndexTest`에서 혼합 트랙, 음수 상대 시각, 다른 TimecodeScale, 두 키 플래그 방식, 알려지지 않은 요소 길이, 패킷 제한과 손상 입력을 확인했다. 두 Java 파일의 sourcecheck 결과는 위반 0건이다. 다음은 P34-02-b AV1 복호 모듈이다.

## P34-01 규격과 검증 범위 (2026-12-11)

| 영역 | 판본과 원본 | 적용 |
| --- | --- | --- |
| AV1 | [AOMedia AV1 v1.0.0 Errata 1](https://aomediacodec.github.io/av1-spec/av1-spec.pdf) | §5 구문, §6 의미, §7 복호 |
| VP9 | [WebM Project VP9 v0.7, 2017-02-22](https://storage.googleapis.com/downloads.webmproject.org/docs/vp9/vp9-bitstream-specification-v0.7-20170222-draft.pdf) | §5–§8 프레임 구문과 복호, 슈퍼프레임 |
| 컨테이너 | [WebM Container Guidelines](https://www.webmproject.org/docs/container/), [Matroska Codec Mapping 초안 21](https://www.ietf.org/archive/id/draft-ietf-cellar-codec-21.txt) §3.3.1·§3.3.29 | `V_AV1`, `V_VP9`, 각 블록의 표시 시각과 키 프레임 표시, AV1 초기화 레코드 |

위 자료는 2026-12-11에 `tools/webfetch`와 Zulu JRE 25로 조회했다. 각각 HTTP 200을 확인했고, AV1 PDF의 SHA-256은 `ec44e9fc42c4e5851faa879a1818dcb9014d834bbdd9420ccca7dcea05a3abe9`, VP9 PDF는 `92a5bc772d11572c2f119680998ee202e249d075469515fe43bbb7feb51b963`이다. WebM 문서의 서버 수정 시각은 2026-05-08 17:48:00 UTC다. 초안과 실제 컨테이너의 AV1 CodecPrivate 형식 비교에는 [WebM의 AV1 매핑](https://raw.githubusercontent.com/ietf-wg-cellar/matroska-specification/master/codec/av1.md)도 조회했다(ETag `ef55cc9d92b6f83255b385153841f2fe9e24fd1a66e5041887f28314be2adf1a`).

첫 대상은 `video/webm`과 코덱 문자열 `av01`·`vp9`·`vp09`다. AV1 Main 8비트와 VP9 Profile 0의 Y′CbCr 4:2:0 SDR을 기준으로 잡고, BT.601과 BT.709 영상의 제한·전체 범위 색 변환을 검증한다. 함께 제공되는 오디오는 기존 WebM의 Opus·Vorbis 경로를 이용한다. 10·12비트·HDR·알파 및 MP4 영상의 재생 지원은 별도 검증이 필요하다.

`Av1Decoder`는 시간 단위별 프레임 복호, 보이지 않는 프레임, 8개 참조 슬롯과 표시 프레임 재사용을 이미 처리한다. [AVIF 검증](media-matrix.md#103-검증-libdav1d-와의-비트-단위-비교)의 독립 기준은 39개 시퀀스 321프레임이다. 이를 비디오 어댑터에서 재사용하고 WebM 시간 단위의 압축 버퍼와 타임스탬프는 컨테이너에서 공급한다. `WebmFile`은 EBML, 트랙, 클러스터와 레이싱을 읽지만 오디오 트랙만 인덱싱한다. 같은 판독기에서 비디오 메타데이터, 타임스탬프, 임의 접근 플래그를 읽는다. VP9의 엔트로피 해독과 예측·복원은 AV1 구문과 달라 별도 구현한다.

직접 생성한 짧은 WebM에 움직이는 픽셀, 여러 키 프레임과 키에 의존하는 프레임, 영상·오디오 동시 트랙을 넣는다. 참조 프레임은 libdav1d(AV1)와 libvpx(VP9)로 평면을 디코딩해 프레임별 체크섬을 구하고, ffprobe로 블록 시각을 별도 확인한다. 조사 환경의 FFmpeg `N-125875-g5d4d3bdc61-20260731`에서 참조 인코더·디코더가 있음을 확인했다. 참조 프로그램은 개발 환경의 기준 자료 생성에만 쓰며, 제품과 JRE 6 회귀는 Java와 고정 시험 데이터로 실행한다. 손상 검증은 잘린 블록·OBU·슈퍼프레임, 잘못된 시각과 참조 슬롯, 압축·해상도 한도 초과를 포함한다.
