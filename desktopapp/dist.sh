#!/bin/sh
# 데스크톱 실행 JAR를 검증하고 Windows와 Linux 배포판을 생성한다.
cd "$(dirname "$0")/.." || exit 1
exec mvn -B -Pdesktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf,desktop-wasm -pl desktopapp -am verify "$@"
