#!/bin/sh
# Runs Gradle with the project-local JDK 25 and Gradle home. Usage: ./dev.sh build
cd "$(dirname "$0")" || exit 1
[ -d .tools/jdk/Contents/Home ] && export JAVA_HOME="$PWD/.tools/jdk/Contents/Home"
export GRADLE_USER_HOME="$PWD/.gradle-home"
exec ./gradlew "$@"
