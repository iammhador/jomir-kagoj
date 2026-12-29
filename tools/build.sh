#!/bin/sh
# Builds with short, readable errors. Usage: tools/build.sh [gradle tasks]
cd "$(dirname "$0")/.." && python3 tools/make_strings.py && ./gradlew --offline "${@:-assembleDebug}" -q > /tmp/jk-build.log 2>&1; r=$?
grep -E "^(e|w):|error:|FAILED|What went wrong|AssertionError|Exception:" /tmp/jk-build.log | sed 's|file:.*/jomirkagoj/||' | cut -c1-230 | head -${LINES_MAX:-45}; echo "exit $r"
