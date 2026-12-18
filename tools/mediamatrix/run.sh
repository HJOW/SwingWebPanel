#!/bin/sh
# 지정한 실제 배포 JAR 조합 하나를 새 JVM에서 연다.
set -e
DIR=$(cd "$(dirname "$0")" && pwd)
. "$DIR/../../scripts/jdk6.sh"
[ "$#" = 3 ] || [ "$#" = 4 ] || { echo "Usage: $0 <image 0|1> <audio 0|1> <video 0|1> [wasm 0|1]" >&2; exit 2; }
cd "$DIR/../.."
CP="tools/mediamatrix/build${PATHSEP}browser/target/swingwebpanel.jar"
case "$1" in 1) CP="${CP}${PATHSEP}image/target/swingwebpanel-image.jar";; 0) ;; *) exit 2;; esac
case "$2" in 1) CP="${CP}${PATHSEP}audio/target/swingwebpanel-audio.jar";; 0) ;; *) exit 2;; esac
case "$3" in 1) CP="${CP}${PATHSEP}video/target/swingwebpanel-video.jar";; 0) ;; *) exit 2;; esac
case "${4:-0}" in 1) CP="${CP}${PATHSEP}wasm/target/swingwebpanel-wasm.jar";; 0) ;; *) exit 2;; esac
exec "$JAVA" -Djava.awt.headless=true -cp "$CP" mediamatrix.MediaMatrix "$@"
