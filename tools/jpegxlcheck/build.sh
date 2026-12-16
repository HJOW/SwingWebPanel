#!/bin/sh
# Java 6으로 JPEG XL 기준 표본 비교 도구를 컴파일한다.
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
mkdir -p "$DIR/build/classes" || exit 2
"$JAVAC" -encoding UTF-8 -source 1.6 -target 1.6 -d "$DIR/build/classes" "$DIR/src/jpegxlcheck/JpegXlCheck.java"
