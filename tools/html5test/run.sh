#!/bin/sh
# html5test 도구를 실행한다. 인수는 그대로 전달한다. 예: tools/html5test/run.sh --out build/html5test/component
# HTML5TEST_JVM_OPTS 로 JVM 옵션을 더할 수 있다. 화면이 없으면 종료 코드 3으로 끝난다.
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
if [ ! -d "$DIR/build/classes" ]; then
  echo "[ERROR] Build first: tools/html5test/build.sh" >&2
  exit 2
fi
cd "$DIR/../.." || exit 2
SWP_CLASSES="${SWP_CLASSES:-desktopapp/target/swingwebpanel-desktopapp-video.jar}"
exec "$JAVA" $HTML5TEST_JVM_OPTS -cp "tools/html5test/build/classes${PATHSEP}${SWP_CLASSES}" html5test.Html5TestCheck "$@"
