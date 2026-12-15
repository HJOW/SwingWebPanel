#!/bin/sh
set -eu
DIR=$(CDPATH= cd -- "$(dirname "$0")" && pwd)
JAVA6_HOME=${JAVA6_HOME:-}
. "$DIR/../../scripts/jdk6.sh"
BROWSER="$DIR/../../browser/target/swingwebpanel.jar"
test -f "$BROWSER"
mkdir -p "$DIR/build/classes"
"$JAVAC" -encoding UTF-8 -source 1.6 -target 1.6 -cp "$BROWSER" -d "$DIR/build/classes" "$DIR/src/speechmodel/SpeechModel.java"
