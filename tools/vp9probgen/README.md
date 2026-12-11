# VP9 기본 확률 표 생성

VP9 v0.7의 확률, 변환 주사, 8·10·12비트 양자화 및 부분 화소 보간 표를 복호기가 읽는 데이터 파일로 만듭니다. 규격 PDF에서 줄 순서를 유지한 UTF-8 본문을 준비합니다.

```bat
tools\vp9probgen\build.bat
tools\vp9probgen\run.bat build\vp9-spec.txt build\probabilities.dat build\scans.dat build\quantizers.dat build\filters.dat
```

POSIX 셸에서는 `sh tools/vp9probgen/build.sh`와 `sh tools/vp9probgen/run.sh build/vp9-spec.txt build/probabilities.dat build/scans.dat build/quantizers.dat build/filters.dat`를 실행합니다. JDK 6이 기본 위치에 없다면 `JAVA6_HOME`을 지정합니다. 파레토 표를 포함한 확률 표는 3,957바이트입니다. 변환 주사 표는 4,064바이트, 양자화 표는 3,072바이트이고 보간 표는 512바이트입니다. 양자화 표는 깊이마다 DC와 AC가 순서대로 들어 있으며, 첫 1,024바이트는 8비트용입니다.
