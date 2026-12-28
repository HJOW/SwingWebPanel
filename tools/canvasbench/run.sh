#!/bin/sh
# canvasbench 도구를 실행한다. 기본은 JDK 6 이고 CANVASBENCH_JAVA_HOME 으로 다른 JRE 를 지정한다.
# CANVASBENCH_JAR 로 비교할 다른 제품 JAR 을, CANVASBENCH_JVM_ARGS 로 JVM 옵션을 지정한다.
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
if [ -n "$CANVASBENCH_JAVA_HOME" ]; then
  JAVA="$CANVASBENCH_JAVA_HOME/bin/java"
fi
cd "$DIR/../.." || exit 2
PRODUCT="${CANVASBENCH_JAR:-browser/target/swingwebpanel.jar}"
if [ ! -d tools/canvasbench/build/classes ] || [ ! -f "$PRODUCT" ]; then
  echo "[ERROR] Build the product and tools/canvasbench/build.sh first" >&2
  exit 2
fi
# Windows 의 java 는 클래스패스를 세미콜론으로 나눈다.
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) SEP=';' ;;
  *) SEP=':' ;;
esac
bench() {
  MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL="*" "$JAVA" $CANVASBENCH_JVM_ARGS -Djava.awt.headless=true -cp "tools/canvasbench/build/classes$SEP$PRODUCT" \
    canvasbench.CanvasBench tools/canvasbench/pages "$@"
}
if [ $# -gt 0 ]; then
  bench "$@"
  exit $?
fi
# 앞 측정의 JIT 상태가 뒤 수치를 바꾸므로 묶음마다 새 JVM 에서 실행한다.
CODE=0
bench --calls || CODE=$?
bench --list || CODE=$?
for PAGE in game document light; do
  bench --page $PAGE || CODE=$?
done
exit $CODE
