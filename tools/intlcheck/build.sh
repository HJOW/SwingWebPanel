#!/bin/sh
# JDK 6으로 ECMA-402 시험 실행기를 빌드한다.
set -eu
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
ENGINE="$DIR/../../engine/target/swingwebpanel-js.jar"
if [ ! -f "$ENGINE" ]; then
  echo "[ERROR] Build the engine first." >&2
  exit 2
fi
mkdir -p "$DIR/build/classes"
exec "$JAVAC" -encoding UTF-8 -source 1.6 -target 1.6 -cp "$ENGINE" -d "$DIR/build/classes" "$DIR/src/intlcheck/IntlCheck.java"
