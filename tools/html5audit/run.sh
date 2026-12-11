#!/bin/sh
# 빌드한 도구로 이미 받은 외부 시험 자료를 대조한다.
DIR=$(cd "$(dirname "$0")" && pwd)
ROOT="$DIR/../.."
. "$ROOT/scripts/jdk6.sh"
BROWSER=${SWP_AUDIT_BROWSER_JAR:-"$ROOT/browser/target/swingwebpanel.jar"}
ENGINE=${SWP_AUDIT_ENGINE_JAR:-"$ROOT/engine/target/swingwebpanel-js.jar"}
if [ ! -f "$DIR/build/classes/html5audit/Html5Audit.class" ] || [ ! -f "$BROWSER" ] || [ ! -f "$ENGINE" ]; then
  echo "Build the product JARs and the audit tool first." >&2
  exit 2
fi
CLASSES="$DIR/build/classes"
# Windows JVM에는 클래스패스의 각 경로를 Windows 형식으로 넘긴다.
if [ "$PATHSEP" = ";" ]; then
  CLASSES=$(cygpath -am "$CLASSES")
  BROWSER=$(cygpath -am "$BROWSER")
  ENGINE=$(cygpath -am "$ENGINE")
fi
exec "$JAVA" -cp "$CLASSES$PATHSEP$BROWSER$PATHSEP$ENGINE" html5audit.Html5Audit "$@"
