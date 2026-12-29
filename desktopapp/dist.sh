#!/bin/sh
# 데스크톱 실행 JAR를 검증하고 Windows와 Linux 배포판을 생성한다.
cd "$(dirname "$0")/.." || exit 1
profiles=desktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf,desktop-wasm
if [ "${SWP_NATIVEBRIDGE:-0}" = 1 ]; then
    profiles="$profiles,desktop-nativebridge"
fi
exec mvn -B -P"$profiles" -pl desktopapp -am verify "$@"
