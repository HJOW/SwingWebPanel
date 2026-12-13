#!/bin/sh
# Maven에서 만든 제품 JAR를 사용해 Java 6 검증 도구를 컴파일한다.
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
ROOT=$(cd "$DIR/../.." && pwd)
# Git Bash에서 만든 클래스패스도 Windows의 JDK가 읽는 경로로 맞춘다.
if [ "$PATHSEP" = ";" ]; then ROOT=$(cygpath -am "$ROOT") || exit 2; fi
CP=${PDFCHECK_CP:-"$ROOT/pdf/target/swingwebpanel-pdf.jar${PATHSEP}$ROOT/browser/target/swingwebpanel-browser.jar${PATHSEP}$ROOT/engine/target/swingwebpanel-js.jar"}
mkdir -p "$DIR/build/classes" || exit 2
"$JAVAC" -encoding UTF-8 -source 1.6 -target 1.6 -cp "$CP" -d "$DIR/build/classes" "$DIR/src/PdfCheck.java" || exit 2
