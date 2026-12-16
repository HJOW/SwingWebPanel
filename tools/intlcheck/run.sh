#!/bin/sh
# JRE 6으로 ECMA-402 시험을 실행한다.
set -eu
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
ENGINE="$DIR/../../engine/target/swingwebpanel-js.jar"
exec "$JAVA" -Xmx512m -cp "$DIR/build/classes:$ENGINE" intlcheck.IntlCheck "$@"
