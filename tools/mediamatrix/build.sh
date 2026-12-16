#!/bin/sh
# 배포용 기본 브라우저 JAR에 대해 검사 도구를 JDK 6으로 컴파일한다.
set -e
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
mkdir -p "$DIR/build"
cd "$DIR"
"$JAVAC" -encoding UTF-8 -source 1.6 -target 1.6 -cp ../../browser/target/swingwebpanel.jar -d build src/mediamatrix/MediaMatrix.java
