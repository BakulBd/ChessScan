#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"/..
mkdir -p build/test
python3 tests/atlas.py
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -d build/test app/src/main/java/app/boardlight/{Lens,Position}.java tests/{VisionTest,BuildAtlas}.java
java -cp build/test app.boardlight.BuildAtlas build/fixtures app/src/main/assets/shapes.bin
