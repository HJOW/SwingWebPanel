# JPEG XL 기준 표본 비교

JPEG XL 디코더에서 꺼낸 원래 깊이의 정수 표본을 적합성 자료의 부동 소수점 기준값과 비교합니다. 같은 색 공간과 채널 순서의 입력 두 개가 필요합니다. 복호 파일에는 화면용 8비트 변환 이전의 표본을 부호 있는 little-endian 32비트 정수로 담습니다. [JPEG XL 참조 자료](https://github.com/libjxl/conformance)

다음 예는 원래 깊이가 9비트인 `alpha_triangles`의 RMS와 최대 오차를 비교합니다.

```bat
tools\jpegxlcheck\build.bat
tools\jpegxlcheck\run.bat build\p63-jxl-alpha-triangles-s32le.raw build\p63-jxl-iso-alpha-triangles.npy 9 0.001953125 0.001953125
```

Linux에서는 `build.sh`와 `run.sh`를 사용합니다. 결과는 프레임·채널별로 표시합니다. 0은 오차 한도 준수, 1은 한도 위반, 2는 입력 오류입니다.
