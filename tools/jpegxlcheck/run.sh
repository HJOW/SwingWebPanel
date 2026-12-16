#!/bin/sh
# 원래 깊이의 표본을 부동 소수점 기준값과 비교한다.
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
CLASSES="$DIR/build/classes"
if [ ! -f "$CLASSES/jpegxlcheck/JpegXlCheck.class" ]; then
  exit 2
fi
if [ "$PATHSEP" = ";" ]; then
  CLASSES=$(cygpath -am "$CLASSES")
fi
exec "$JAVA" -cp "$CLASSES" jpegxlcheck.JpegXlCheck "$@"
