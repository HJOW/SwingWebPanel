#!/bin/sh
# html5test 도구를 JDK 6 으로 컴파일한다. 기본 클래스패스는 선택 모듈을 모두 넣은 데스크톱 실행 JAR이며 SWP_CLASSES로 재지정할 수 있다.
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
cd "$DIR/../.." || exit 1
SWP_CLASSES="${SWP_CLASSES:-desktopapp/target/swingwebpanel-desktopapp-video.jar}"
if [ ! -e "$SWP_CLASSES" ]; then
  echo "[ERROR] Build the desktop application first: mvn -Pdesktop-video,desktop-pdf package" >&2
  exit 2
fi
rm -rf tools/html5test/build/classes
mkdir -p tools/html5test/build/classes
find tools/html5test/src -name "*.java" | sort > tools/html5test/build/sources.txt
"$JAVAC" -encoding UTF-8 -source 1.6 -target 1.6 -cp "$SWP_CLASSES" -d tools/html5test/build/classes @tools/html5test/build/sources.txt
exit $?
