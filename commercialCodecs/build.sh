#!/bin/sh
# 개발용으로만 별도 코덱 JAR를 만든다. 기본 배포 빌드에서 이 파일을 호출하지 않는다.
set -e
codec_dir=$(cd "$(dirname "$0")" && pwd)
. "$codec_dir/../scripts/jdk6.sh"
cd "$codec_dir"
browser_jar="../browser/target/swingwebpanel.jar"
if [ ! -f "$browser_jar" ]; then
  echo "[ERROR] Build browser/target/swingwebpanel.jar first." >&2
  exit 2
fi
mkdir -p build/classes
find src/main/java -name '*.java' | sort > build/sources.txt
"$JAVAC" -source 1.6 -target 1.6 -encoding UTF-8 -cp "$browser_jar" -d build/classes @build/sources.txt
"$JAR" cf build/swingwebpanel-commercial-codecs.jar -C build/classes .
