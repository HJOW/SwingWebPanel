#!/bin/sh
# 64 MiB 힙에서 PDF 렌더링·PNG 비교·시간 측정을 실행한다.
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
ROOT=$(cd "$DIR/../.." && pwd)
CLASSES="$DIR/build/classes"
# Windows JRE에는 세미콜론으로 연결할 각 경로를 먼저 변환한다.
if [ "$PATHSEP" = ";" ]; then
  ROOT=$(cygpath -am "$ROOT") || exit 2
  CLASSES=$(cygpath -am "$CLASSES") || exit 2
fi
CP=${PDFCHECK_CP:-"$ROOT/pdf/target/swingwebpanel-pdf.jar${PATHSEP}$ROOT/browser/target/swingwebpanel-browser.jar${PATHSEP}$ROOT/engine/target/swingwebpanel-js.jar"}
if [ ! -f "$DIR/build/classes/org/duckdns/hjow/swingwebpanel/pdf/PdfCheck.class" ]; then
  echo "Build first: tools/pdfcheck/build.sh" >&2
  exit 2
fi
exec "$JAVA" -Xmx64m -Djava.awt.headless=true -cp "$CLASSES${PATHSEP}$CP" org.duckdns.hjow.swingwebpanel.pdf.PdfCheck "$@"
