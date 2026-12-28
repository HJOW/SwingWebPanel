#!/bin/sh
# canvasbench 도구를 JDK 6 으로 컴파일한다. JAVA6_HOME 으로 경로를 바꿀 수 있다.
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
PRODUCT="$DIR/../../browser/target/swingwebpanel.jar"
if [ ! -f "$PRODUCT" ]; then
  echo "[ERROR] Build the product first: ./build.sh" >&2
  exit 2
fi
rm -rf "$DIR/build/classes"
mkdir -p "$DIR/build/classes"
"$JAVAC" -encoding UTF-8 -source 1.6 -target 1.6 -cp "$PRODUCT" \
  -d "$DIR/build/classes" "$DIR"/src/canvasbench/*.java
exit $?
