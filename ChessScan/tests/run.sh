#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"/..
mkdir -p build/test
python3 tests/check-overlay.py
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -d build/test app/src/main/java/app/boardlight/{Position,Lens,Stockfish,Chances,BoardFinder,Outline,Midgame,HintPlan,PanelFit,HintSearch,LocalSearch,MoveInsight,AutoScan,Playback,Rules,Guide,Pgn}.java tests/{CoreTest,ReviewTest,VisionTest,RulesDiff,MidgameTest,HintTest,PlaybackTest,ScanTest,LayoutTest}.java
java -Xmx512m -cp build/test app.boardlight.HintTest
java -Xmx512m -cp build/test app.boardlight.PlaybackTest
if [ -n "${QEMU:-}" ]; then
  java -cp build/test app.boardlight.CoreTest app/src/main/assets "$QEMU" "$PWD/app/src/main/jniLibs/arm64-v8a/libstockfish.so"
  java -cp build/test app.boardlight.ReviewTest app/src/main/assets "$QEMU" "$PWD/app/src/main/jniLibs/arm64-v8a/libstockfish.so"
elif [ -n "${STOCKFISH_BIN:-}" ]; then
  java -cp build/test app.boardlight.CoreTest app/src/main/assets "$STOCKFISH_BIN"
  java -cp build/test app.boardlight.ReviewTest app/src/main/assets "$STOCKFISH_BIN"
else
  java -cp build/test app.boardlight.CoreTest
  java -cp build/test app.boardlight.ReviewTest
fi
python3 tests/reference-positions.py | java -Xmx512m -cp build/test app.boardlight.RulesDiff
python3 tests/generate-boards.py
java -Xmx512m -cp build/test app.boardlight.VisionTest build/fixtures
java -Xmx550m -cp build/test app.boardlight.MidgameTest build/fixtures app/src/main/assets/shapes.bin
java -Xmx550m -cp build/test app.boardlight.ScanTest build/fixtures app/src/main/assets/shapes.bin
java -Xmx550m -cp build/test app.boardlight.LayoutTest build/fixtures app/src/main/assets/shapes.bin ${SCREEN_CASES:+"$SCREEN_CASES"}
