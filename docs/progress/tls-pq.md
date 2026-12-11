# TLS 1.3 양자내성 키 교환 (P33)

## P33-01 규격과 적용 범위

2026-12-11에 아래 판본을 확인했다. 규격 원문과 ACVP 자료는 저장소의 `tools/webfetch`를 Java 25에서 실행해 조회했다.

| 자료 | 적용 |
| --- | --- |
| [RFC 10024](https://www.rfc-editor.org/rfc/rfc10024.html) (2026-08) | TLS 1.3용 ML-KEM + ECDHE 그룹의 번호, 키 공유 형식과 오류 처리 |
| [RFC 9954](https://www.rfc-editor.org/rfc/rfc9954.html), [RFC 9846](https://www.rfc-editor.org/rfc/rfc9846.html) (2026-07) | 하이브리드 키 교환 구조와 TLS 1.3 협상. RFC 9846은 RFC 8446을 대체한다. |
| [FIPS 203 최종판](https://csrc.nist.gov/pubs/fips/203/final) (2024-08), [FIPS 202](https://doi.org/10.6028/NIST.FIPS.202) (2015-08) | ML-KEM 및 SHA-3/SHAKE. FIPS 203은 NIST가 게시한 정오표도 구현 시 대조한다. |
| [NIST ACVP 시험 자료](https://github.com/usnistgov/ACVP-Server/tree/master/gen-val/json-files) | FIPS203의 키 생성과 역캡슐화 기대값. `prompt.json`과 `expectedResults.json`을 같은 리비전에서 추출하여 시험 입력으로 쓴다. |
| [OpenSSL 그룹 지원 문서](https://docs.openssl.org/master/man3/SSL_CTX_set1_groups_list/) | OpenSSL 3.5가 세 하이브리드 그룹을 모두 지원한다. 한 그룹만 허용한 독립 시험 서버로 쓸 수 있다. 설치된 Git for Windows의 OpenSSL 3.2.3은 기준 버전보다 낮다. |

| 그룹 | 번호 | 클라이언트 공유 | 서버 공유 | 키 스케줄 입력 |
| --- | --- | --- | --- | --- |
| `X25519MLKEM768` | `0x11ec` | ML-KEM 공개 키 + X25519, 1216바이트 | ML-KEM 암호문 + X25519, 1120바이트 | ML-KEM + X25519, 64바이트 |
| `SecP256r1MLKEM768` | `0x11eb` | P-256 + ML-KEM 공개 키, 1249바이트 | P-256 + ML-KEM 암호문, 1153바이트 | P-256 + ML-KEM, 64바이트 |
| `SecP384r1MLKEM1024` | `0x11ed` | P-384 + ML-KEM 공개 키, 1665바이트 | P-384 + ML-KEM 암호문, 1665바이트 | P-384 + ML-KEM, 80바이트 |

기본 설정은 IANA 권장 그룹인 `X25519MLKEM768`을 가장 먼저 제안한다. 첫 ClientHello에 해당 공유와 고전 `x25519` 공유를 함께 넣어 기존 서버도 한 번에 협상할 수 있게 한다.
`secp256r1`과 `secp384r1`도 기존처럼 제안하며, 지원을 알렸지만 첫 메시지에 공유를 넣지 않은 그룹은 HelloRetryRequest에서 처리한다. NIST 곡선을 사용하는 하이브리드 두 그룹은 `Tls13Config.withGroups`로 선택할 수 있게 한다.
TLS 1.2 전용 연결에는 고전 그룹만 제안한다. TLS 1.2 응답에서 하이브리드 그룹이 선택되면 연결을 종료한다. RFC 10024가 폐기한 초기 Kyber 코드 포인트는 지원 범위에서 제외한다.

클라이언트는 TLS 1.3에서 선택한 그룹의 키 공유 길이와 ECDHE 값을 검사한다. 공유 길이 또는 ECDHE 값이 잘못되면 `illegal_parameter`, 내부 역캡슐화 오류는 `internal_error`로 처리한다.
올바른 길이의 잘못된 ML-KEM 암호문에는 FIPS 203의 암묵적 거부를 적용하므로 별도 경보를 드러내지 않는다. 잘못된 공유로 협상이 완료될 수 없음을 시험한다.
호환 설정에서는 서버가 제안된 고전 그룹을 고를 수 있다. 양자내성 키 교환을 필수로 하는 독립 요청은 TLS 1.3과 하이브리드 그룹만 허용한다.
SwingWebPanel은 P32의 HTTPS/HTTP 재시도 계약을 따른다. 따라서 패널의 모듈 활성화는 양자내성 키 교환 강제 설정으로 간주하지 않는다.

## 양자내성 인증과 서명 (별도 추적)

[FIPS 204](https://csrc.nist.gov/pubs/fips/204/final)는 ML-DSA를 정의하고 [RFC 9881](https://www.rfc-editor.org/rfc/rfc9881.html)은 X.509에서의 사용 방식을 정의한다.
TLS 1.3 CertificateVerify의 ML-DSA 적용은 [draft-ietf-tls-mldsa-06](https://datatracker.ietf.org/doc/draft-ietf-tls-mldsa/)에서 다루며, 조회일 기준 RFC 편집 대기 상태다.
P33의 키 교환 완료 판정은 ML-DSA 인증까지 지원한다는 뜻이 아니다. 인증서 사슬과 핸드셰이크의 서명 검증은 별도 작업 P33-04 및 기능 표 NET-17에서 추적한다.

## P33-02-a SHA-3와 SHAKE 검증

`tls13.crypto.Keccak`은 FIPS 202의 Keccak-p[1600, 24]로 SHA3-256/512 및 SHAKE128/256을 계산한다. 순열의 분기와 배열 위치는 공개 블록 길이와 인덱스에만 의존한다. 사용을 마치면 상태와 작업 배열을 지운다.
`KeccakTest`는 Python `hashlib`(OpenSSL 3.0.15)의 빈 입력, 블록 경계와 여러 블록의 출력에 대조했다. 짧은 출력은 전체 바이트를 비교하고 긴 출력은 SHA-256 다이제스트 전체를 비교했다. JRE 6u45·7u80에서 두 시험이 각각 통과했다.

## P33-02-b ML-KEM 기본 연산 검증

`MlKem`과 `MlKemPolynomial`은 ML-KEM-768·1024의 키 생성과 역캡슐화를 구현한다. 2026-12-11에 확인한 [FIPS 203 잠재 수정 사항](https://csrc.nist.gov/files/pubs/fips/203/final/docs/fips-203-potential-updates.xlsx)에서 제타 표의 0번 값과 복호화 설명의 다항식 이름을 대조했다.
시험 자료 `mlkem-acvp.txt`의 출처는 NIST ACVP-Server `c719d09ba78c58c8a2083f0967c23fafb2e088bc`의 FIPS203 JSON이다. 네 원본 파일은 고정 커밋에서 재조회하고 SHA-256 일치를 확인했다.
키 생성 사례 여덟 개의 공개·개인 키 전체를 SHA-256으로 대조했고, 역캡슐화 사례 여덟 개의 비밀 전체를 비교했다. 네 사례는 암묵적 거부 경로를 다룬다. 길이 오류, 손상된 내장 키 해시, 폐기한 키 사용 거부도 확인했다. JDK 6u45로 컴파일한 `MlKemTest`는 JRE 6u45·7u80에서 각각 세 시험을 통과했다.

소스 수준에서 비밀 다항식을 처리하는 루프의 길이와 주소는 공개 매개변수·인덱스로 결정된다. 체 연산의 모듈러 보정과 암묵적 거부의 결과 선택은 마스크로 수행한다. 가변 길이 거부 표본 추출은 공개 행렬 씨앗만 사용한다. 비밀 배열은 호출 수명에 맞춰 덮어쓰며, JVM의 JIT 또는 GC에서 상수 시간이나 사본 지우기는 보장하지 않는다.

## P33-02-c와 P33-03 협상 및 상호 운용 검증

2026-12-11에 [MSYS2 OpenSSL](https://packages.msys2.org/packages/mingw-w64-ucrt-x86_64-openssl) 4.1.1 패키지(리비전 2, SHA-256 `13573870b96706a91d1670f641aaf9828d471105a272f14ef01eba9c9d66dfaf`)를 확인했다. 시험은 저장소 밖에서 실행한 OpenSSL과 루프백 주소만 사용했다. 시험 CA를 만들어 Java 검증 프로그램의 `KeyStore`에 넣었다.

서버는 다음 명령으로 시작했다. 각 시험은 서버 그룹과 TLS 버전을 하나로 제한했다.

```sh
openssl s_server -accept 127.0.0.1:8443 -www -naccept 1 -tls1_3 \
  -groups X25519MLKEM768 -cert leaf.pem -key leaf.key -state
```

| 서버 제한 | Java 6u45 및 7u80 검증 결과 |
| --- | --- |
| `X25519MLKEM768` | 기본 팩터리의 독립 `HttpsURLConnection`이 HTTP 200과 본문 수신. 두 JVM의 SwingWebPanel에서도 선택 모듈 활성화를 확인했고, 시험 신뢰 저장소를 설치한 상태로 HTTPS URL과 원문 4,411자를 확인. |
| `SecP256r1MLKEM768` | 처음에 `x25519` 공유만 보낸 독립 요청이 HelloRetryRequest 후 HTTP 200과 본문 수신. 서버 로그로 두 번째 ClientHello 확인. |
| `SecP384r1MLKEM1024` | TLS 1.3과 해당 그룹을 지정한 독립 요청이 HTTP 200과 본문 수신. |
| 고전 `X25519` 및 TLS 1.2 전용 P-256 | TLS 1.3 기본 설정 및 TLS 1.2 전용 설정에서 각각 HTTP 200과 본문 수신. |
| 고전 `X25519`, 클라이언트는 `X25519MLKEM768` 필수 | `handshake_failure` 경보를 받은 협상 실패. |

`Tls13Config`가 그룹의 설정을, `ClientHello`와 `HybridKeyShare`가 암호 자료의 수명을 맡는다. HelloRetryRequest에서 사용하지 않는 첫 임시 하이브리드 키를 지우고, 성공과 실패 양쪽에서 핸드셰이크가 끝나면 키를 정리한다.
잘못된 공유 길이 또는 ECDHE 값의 `illegal_parameter`, 기본 그룹 순서 및 TLS 1.2 전용 그룹 목록은 자동 시험에서 검증했다. 독립 Java 25 JSSE 서버를 포함한 TLS 회귀는 JRE 6u45·7u80에서 각각 104건을 통과했다.
브라우저 Maven 검증은 중간 산출물의 클래스 파일을 열지 못해 시험 컴파일에서 중단됐다. 이미 생성한 브라우저·엔진·TLS JAR에 대해 JDK 6u45로 `OptionalTlsBrowserTest`를 따로 컴파일하고 실행했으며, 팝업과 재시도를 포함한 5건을 통과했다.

## P33-04-a 양자내성 인증 설계

2026-12-11에 `tools/webfetch`를 Java 25로 실행해 [FIPS 204 최종판](https://nvlpubs.nist.gov/nistpubs/fips/NIST.FIPS.204.pdf), [FIPS 204 잠재 수정 사항](https://csrc.nist.gov/files/pubs/fips/204/final/docs/fips-204-potential-updates.xlsx), [RFC 9881](https://www.rfc-editor.org/rfc/rfc9881.html), [검증된 정오표 8699](https://errata.rfc-editor.org/eid8699/), [TLS 초안 06](https://www.ietf.org/archive/id/draft-ietf-tls-mldsa-06.txt), [IANA TLS 등록부](https://www.iana.org/assignments/tls-parameters/tls-parameters.xml)를 대조했다.
TLS 초안의 번호는 IANA 등록부와 일치한다. 상호 운용 기준은 초안 06이며, 이후 판본이 발행되면 메시지와 매개변수 차이를 검토한다.

| FIPS 204 집합 | X.509 OID | TLS 서명 번호 | 공개 키 길이 | 서명 길이 |
| --- | --- | --- | --- | --- |
| ML-DSA-44 | `2.16.840.1.101.3.4.3.17` | `mldsa44` / `0x0904` | 1312 | 2420 |
| ML-DSA-65 | `2.16.840.1.101.3.4.3.18` | `mldsa65` / `0x0905` | 1952 | 3309 |
| ML-DSA-87 | `2.16.840.1.101.3.4.3.19` | `mldsa87` / `0x0906` | 2592 | 4627 |

서버 인증에는 세 집합의 pure ML-DSA 검증을 적용한다. X.509 공개 키와 인증서 서명은 RFC 9881의 BIT STRING으로 읽고, AlgorithmIdentifier에는 OID만 허용한다. 서명은 발급자의 키, TLS CertificateVerify는 말단 인증서의 키와 매개변수 집합이 일치해야 한다.
CertificateVerify의 입력은 기존 TLS 1.3 전사 데이터 형식을 사용한다. 그 메시지를 ML-DSA에 전달할 때 FIPS 204 컨텍스트는 빈 배열이다. X.509도 순수 ML-DSA와 빈 컨텍스트를 사용한다. TLS 1.2는 기존 RSA·ECDSA 처리 범위를 유지한다.

기존 `Keccak` 구현을 재사용한다. NTT와 다항식 표현은 FIPS 204의 소수와 변환 차수가 ML-KEM과 달라 별도 구현한다. NIST 수정 사항의 NTT 설명, 메시지 대표값 입력 (M'), `mu || w1` 결합 순서와 UseHint 상한을 검증 알고리즘 및 벡터와 대조한다.
`gen-val/json-files/ML-DSA-sigVer-FIPS204` 원본 두 파일을 NIST ACVP-Server 고정 커밋 `c719d09ba78c58c8a2083f0967c23fafb2e088bc`에서 조회했다. 순수 서명에 해당하는 외부 인터페이스의 세 집합을 검증에 사용한다. OpenSSL 4.1.1의 TLS 서명 목록에 세 코드 포인트에 해당하는 이름이 있는 것도 확인했다.

## P33-04-b ML-DSA 기본 서명 검증

`MlDsa`는 FIPS 204 알고리즘 3과 8에 맞춰 공개 키, 메시지, 서명과 컨텍스트를 검증한다. `MlDsaPolynomial`은 FIPS 204 NTT와 공개 행렬·도전 다항식 표본 추출을 담당한다. 서명 길이, 응답 계수 범위와 힌트 정규 부호화를 검사한다.
NIST ACVP 시험 자료 12개는 세 집합마다 유효 서명 2개와 유효하지 않은 서명 2개를 포함한다. 255바이트 컨텍스트, 변경된 메시지·컨텍스트, 잘못된 길이와 힌트 및 응답 계수 오류도 검증했다. `MlDsaTest`와 공유 SHAKE 경로를 사용하는 `MlKemTest`는 JDK 6u45로 컴파일했으며 JRE 6u45·7u80에서 각각 5건을 통과했다.

## P33-04-c RFC 9881 인증서 사슬 검증

OpenSSL 4.1.1이 만든 공개 인증서 자료 `mldsa-pkix.txt`에는 ML-DSA-44·65·87의 루트와 서로 다른 집합으로 서명한 말단 인증서가 있다. OpenSSL과 JRE 6u45·7u80의 모듈에서 세 서명을 검증했다. 검증 시각은 인증서에 기록한 발급 시각을 기준으로 정했다.
인증서 검증은 서명 OID와 발급자 키의 집합을 맞춰 확인한다. RFC 9881의 규칙대로 알고리즘 매개변수가 있는 부호화, 잘못된 ML-DSA-87 공개 키 길이, 서명 이외의 키 용도를 거부한다. 잘못된 이름, 다른 발급자 및 손상된 서명도 거부했고 기존 인증서 경로·저장소 시험을 포함해 각 런타임에서 14건을 통과했다.

## P33-04-d TLS 1.3 CertificateVerify 상호 운용

2026-12-11에 Java 6u45·7u80에서 OpenSSL 4.1.1로 HTTPS 상호 운용을 검증했다. 위의 루프백 서버 설정에 `-sigalgs mldsa44`, `-sigalgs mldsa65`, `-sigalgs mldsa87` 중 하나와 해당 말단 인증서를 적용했다. 키 교환은 `X25519MLKEM768`로 제한했고, 시험 발급 루트를 연결에 지정했다.

| 경로 | Java 6u45 및 7u80 결과 |
| --- | --- |
| 독립 `HttpsURLConnection` | ML-DSA-44·65·87 각각 HTTP 200과 본문 4,328바이트를 받았다. 각 사슬의 OpenSSL 발급자는 다른 ML-DSA 집합을 사용했다. |
| `SwingWebPanel` 선택 TLS 모듈 | ML-DSA-44만 허용한 해당 서버의 주소가 HTTPS로 유지됐고 페이지 원문 4,328자를 읽었다. |

`HandshakeFailureTest`는 인증서와 다른 매개변수 집합의 CertificateVerify를 `illegal_parameter`, 집합은 맞지만 유효하지 않은 서명을 `decrypt_error`로 거부하는지 확인한다. TLS 1.2의 ServerKeyExchange에서 ML-DSA를 고른 경우도 거부한다.
Java 6u45로 컴파일한 TLS 모듈 전체 회귀는 JRE 6u45·7u80에서 각각 109건이 통과했다. 독립 Zulu 25 JSSE 서버와 기존 RSA/ECDSA 경로를 포함한다. Java 6u45에서 선택 브라우저 모듈 연동 회귀 5건도 통과했다.
