#!/bin/sh
# Build both Linux libraries. Set JNI_HOME explicitly to use another JDK's Linux headers.
set -eu
cd "$(dirname "$0")"
if [ -z "${JNI_HOME:-}" ]; then
    JNI_HOME=${JAVA6_HOME:-/usr/lib/jvm/java-6-openjdk}
    "$JNI_HOME/bin/javac" -version 2>&1 | grep -q '^javac 1\.6\.' || { echo 'JDK 6 required' >&2; exit 1; }
fi
test -f "$JNI_HOME/include/linux/jni_md.h" || { echo 'Linux JNI headers required' >&2; exit 1; }

compile_bridge() {
    out=src/main/resources/native/linux-$1
    case $1 in
        x64) headers=${GST_CFLAGS_X64:-${GST_CFLAGS:-}} ;;
        arm64) headers=${GST_CFLAGS_ARM64:-${GST_CFLAGS:-}} ;;
    esac
    if [ -z "$headers" ]; then headers=$(pkg-config --cflags gstreamer-app-1.0); fi
    mkdir -p "$out" "build/$1"
    "$2" ${CFLAGS:-} -std=c99 -fPIC -O2 -Wall -Wextra -Werror -shared -Wl,-z,defs,-z,relro,-z,now \
        -I"$JNI_HOME/include" -I"$JNI_HOME/include/linux" src/main/native/common/bridge.c \
        $headers \
        src/main/native/common/surface.c src/main/native/linux/graphics.c \
        src/main/native/linux/media.c -ldl -pthread -o "build/$1/libswpbridge.so"
    cp "build/$1/libswpbridge.so" "$out/libswpbridge.so"
}
compile_bridge x64 "${CC_X64:-x86_64-linux-gnu-gcc}"
compile_bridge arm64 "${CC_ARM64:-aarch64-linux-gnu-gcc}"
