#!/usr/bin/env bash
# Builds every jar, then runs each one in a real production game (Fabric, Quilt, NeoForge, Forge)
# on every Minecraft version its range covers (tools/test-prod.py, a few games at a time).
# With --gametest it also runs the full Fabric client game test on the 26.x versions.
# Linux: needs xvfb-run. Test games are muted and run on a hidden display.
#
#   tools/test-all.sh                                        # build + every loader on every version
#   tools/test-all.sh --gametest                             # ... plus the full Fabric game test (26.x)
#   tools/test-all.sh 1.21.9 1.21.10 --loaders fabric quilt  # other arguments go to test-prod.py
set -u
cd "$(dirname "$0")/.."
unset WAYLAND_DISPLAY
gametest=0
args=()
for a in "$@"; do if [ "$a" = "--gametest" ]; then gametest=1; else args+=("$a"); fi; done
tools/build-all.sh || exit 1
python3 tools/test-prod.py "${args[@]}"
result=$?
if [ $gametest -eq 1 ]; then
	mkdir -p build/smoke
	for mc in $(ls versions | sed 's/\.properties$//' | grep '^2' | sort -V); do
		grep -q '^fabric_jar_from=' "versions/$mc.properties" && continue
		if ALSOFT_DRIVERS=null xvfb-run -a -s "-screen 0 1280x720x24" bash -c './gradlew :fabric:runClientGameTest -Pmc="$0" -PgameDisplay="$DISPLAY" --console=plain' "$mc" > "build/smoke/gametest-$mc.out" 2>&1 \
			&& grep -q 'ALL CHECKS PASSED' "build/smoke/gametest-$mc.out"; then
			echo "PASS gametest fabric $mc"
		else
			echo "FAIL gametest fabric $mc (build/smoke/gametest-$mc.out)"
			result=1
		fi
	done
fi
exit $result
