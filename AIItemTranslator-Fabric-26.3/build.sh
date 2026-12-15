#!/usr/bin/env sh
set -eu
command -v gradle >/dev/null 2>&1 || { echo 'Instale Gradle 9.6.'; exit 1; }
command -v javac >/dev/null 2>&1 || { echo 'Instale JDK 25.'; exit 1; }
javac -version
gradle build
printf '\nJAR gerado em build/libs/ai-item-translator-1.0.0.jar\n'
