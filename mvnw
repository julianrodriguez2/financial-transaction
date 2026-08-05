#!/bin/sh
set -eu

BASE_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
JAVA_EXECUTABLE="${JAVA_HOME:+$JAVA_HOME/bin/}java"

exec "$JAVA_EXECUTABLE" \
  -classpath "$BASE_DIR/.mvn/wrapper/maven-wrapper.jar" \
  "-Dmaven.multiModuleProjectDirectory=$BASE_DIR" \
  org.apache.maven.wrapper.MavenWrapperMain "$@"
