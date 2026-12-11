#!/bin/sh
# HTML5 트리 대조 도구와 시험용 트리 덤퍼를 JDK 6로 컴파일한다.
DIR=$(cd "$(dirname "$0")" && pwd)
ROOT="$DIR/../.."
. "$ROOT/scripts/jdk6.sh"
BROWSER=${SWP_AUDIT_BROWSER_JAR:-"$ROOT/browser/target/swingwebpanel.jar"}
if [ ! -f "$BROWSER" ]; then
  echo "Build the browser JAR or set SWP_AUDIT_BROWSER_JAR." >&2
  exit 2
fi
mkdir -p "$DIR/build/classes"
"$JAVAC" -encoding UTF-8 -source 1.6 -target 1.6 -cp "$BROWSER" -d "$DIR/build/classes" \
  "$ROOT/browser/src/test/java/org/duckdns/hjow/swingwebpanel/html/TreeDump.java" \
  "$DIR/src/html5audit/Html5Audit.java"
