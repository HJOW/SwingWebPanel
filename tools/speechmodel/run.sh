#!/bin/sh
set -eu
DIR=$(CDPATH= cd -- "$(dirname "$0")" && pwd)
JAVA6_HOME=${JAVA6_HOME:-}
. "$DIR/../../scripts/jdk6.sh"
BROWSER="$DIR/../../browser/target/swingwebpanel.jar"
"$JAVA" -cp "$DIR/build/classes$PATHSEP$BROWSER" speechmodel.SpeechModel "$@"
