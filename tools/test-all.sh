#!/usr/bin/env bash
# Runs the in-game smoke test for every loader on every Minecraft version (and, with --gametest,
# the full Fabric client game test per version). Linux: needs xvfb-run.
set -u
cd "$(dirname "$0")/.."
unset WAYLAND_DISPLAY
versions=$(ls versions | sed 's/\.properties$//' | sort -V)
summary=build/smoke/summary.txt
mkdir -p build/smoke
: > "$summary"
for mc in $versions; do
	loaders="fabric neoforge"
	grep -q '^forge_version=' "versions/$mc.properties" && loaders="$loaders forge"
	for l in $loaders; do
		if xvfb-run -a -s "-screen 0 1280x720x24" tools/smoke-test.sh "$l" "$mc" > "build/smoke/$l-$mc.out" 2>&1; then
			echo "PASS smoke $l $mc" | tee -a "$summary"
		else
			echo "FAIL smoke $l $mc ($(grep -E 'NOT|TIMEOUT|crashed|could not' "build/smoke/$l-$mc.out" | head -2 | tr '\n' ' '))" | tee -a "$summary"
		fi
	done
	if [ "${1:-}" = "--gametest" ]; then
		if xvfb-run -a -s "-screen 0 1280x720x24" bash -c './gradlew :fabric:runClientGameTest -Pmc="$0" -PgameDisplay="$DISPLAY" --console=plain' "$mc" > "build/smoke/gametest-$mc.out" 2>&1 \
			&& grep -q 'ALL CHECKS PASSED' "build/smoke/gametest-$mc.out"; then
			echo "PASS gametest fabric $mc ($(grep -c 'ChatLinkTest\] PASS' "build/smoke/gametest-$mc.out") checks logged)" | tee -a "$summary"
		else
			echo "FAIL gametest fabric $mc ($(grep -E 'FAILED:|Timed out' "build/smoke/gametest-$mc.out" | head -1))" | tee -a "$summary"
		fi
	fi
done
echo
cat "$summary"
! grep -q '^FAIL' "$summary"
