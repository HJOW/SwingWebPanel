#!/bin/sh
# 현재 디렉터리를 유지하고 런처 옆의 실행 JAR를 사용한다.
case $0 in
    */*) app_dir=${0%/*}/ ;;
    *)   app_dir=. ;;
esac
app_dir=$(CDPATH= cd -P -- "$app_dir" && pwd -P) || exit 1

# PATH에서 실행할 수 있는 Java가 없으면 JAVA_HOME을 확인한다.
if command -v java >/dev/null 2>&1; then
    exec java -jar "$app_dir/swingwebpanel-desktopapp.jar" "$@"
fi
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ] && [ -f "$JAVA_HOME/bin/java" ]; then
    exec "$JAVA_HOME/bin/java" -jar "$app_dir/swingwebpanel-desktopapp.jar" "$@"
fi
printf '%s\n' 'Java 6 이상을 설치한 뒤 Java의 bin을 PATH에 추가하거나 JAVA_HOME을 설정하세요.' \
    'Install Java 6 or newer, then add its bin directory to PATH or set JAVA_HOME.' >&2
exit 1
