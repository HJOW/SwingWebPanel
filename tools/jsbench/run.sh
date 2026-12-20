#!/bin/sh
# jsbench 도구를 실행한다. 기본은 JDK 6 이고 JSBENCH_JAVA_HOME 으로 다른 JRE 를 지정한다.
# JSBENCH_JVM_ARGS 로 JVM 옵션을 더한다. 인수가 없으면 scripts/suite 와 scripts/micro 를 실행한다.
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
if [ -n "$JSBENCH_JAVA_HOME" ]; then
  JAVA="$JSBENCH_JAVA_HOME/bin/java"
fi
if [ ! -d "$DIR/build/classes" ]; then
  echo "[ERROR] Build first: tools/jsbench/build.sh" >&2
  exit 2
fi
ENGINE="$DIR/../../engine/target/swingwebpanel-js.jar"
if [ ! -f "$ENGINE" ]; then
  echo "[ERROR] Build the engine first: ./build.sh -pl engine" >&2
  exit 2
fi
if [ $# -eq 0 ]; then
  # 앞 묶음의 JIT 상태가 뒤 묶음의 수치를 바꾸므로 묶음마다 새 JVM 에서 실행한다.
  "$JAVA" $JSBENCH_JVM_ARGS -cp "$DIR/build/classes:$ENGINE" jsbench.JsBench "$DIR/scripts/suite"
  FIRST=$?
  "$JAVA" $JSBENCH_JVM_ARGS -cp "$DIR/build/classes:$ENGINE" jsbench.JsBench "$DIR/scripts/micro"
  SECOND=$?
  if [ $FIRST -ne 0 ]; then exit $FIRST; fi
  exit $SECOND
fi
exec "$JAVA" $JSBENCH_JVM_ARGS -cp "$DIR/build/classes:$ENGINE" jsbench.JsBench "$@"
