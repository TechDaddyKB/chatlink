#!/usr/bin/env bash
# End-to-end smoke test of one loader on one Minecraft version, in a real client:
# starts the mock bot, launches the dev client straight into a new world (quick play),
# runs tools/smoke.script, then closes the game. Exit code 0 = every check passed.
#
#   tools/smoke-test.sh fabric 26.3
#   tools/smoke-test.sh neoforge 26.1.2
#
# On Linux, run it under xvfb-run to keep the window hidden.
set -u
# The game prefers Wayland when it can see it; that would put the window on the real desktop.
unset WAYLAND_DISPLAY
export XDG_SESSION_TYPE=x11
# No sound from test games: OpenAL Soft's silent output.
export ALSOFT_DRIVERS=null
loader=${1:?loader: fabric, neoforge or forge}
mc=${2:-$(grep '^mc=' gradle.properties | cut -d= -f2)}
cd "$(dirname "$0")/.."
root=$PWD
port=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])')
run=$root/$loader/runs/client
world=chatlink-smoke
logdir=$root/build/smoke
mkdir -p "$logdir"
log=$logdir/$loader-$mc
cd "$root"

# Quick play only opens existing worlds: make one with the Fabric dev client of this version once.
template=$root/build/smoke-world/$mc/$world
if [ ! -d "$template" ]; then
	echo "Making a $mc world for quick play..."
	rm -rf "$root/fabric/build/run/clientGameTest/saves/$world"
	./gradlew :fabric:runClientGameTest -Pmc="$mc" -PmakeWorld -PgameDisplay="${DISPLAY:-}" --console=plain > "$log.makeworld.log" 2>&1 || { echo "could not make a world (see $log.makeworld.log)"; exit 2; }
	mkdir -p "$(dirname "$template")"
	cp -r "$root/fabric/build/run/clientGameTest/saves/$world" "$template"
fi

# A fresh game folder shows the accessibility (narrator) onboarding screen and the tutorial
# first; either would stop quick play. Turn them off before launching.
mkdir -p "$run"
touch "$run/options.txt"
for kv in onboardAccessibility:false tutorialStep:none narrator:0 pauseOnLostFocus:false soundCategory_master:0.0; do
	key=${kv%%:*}
	if grep -q "^$key:" "$run/options.txt"; then sed -i "s/^$key:.*/$kv/" "$run/options.txt"; else echo "$kv" >> "$run/options.txt"; fi
done

# Fresh state: a copy of the world, new ChatLink files, config aimed at the mock.
rm -rf "$run/saves/$world" "$run/config/chatlink"
mkdir -p "$run/saves"
cp -r "$template" "$run/saves/$world"
mkdir -p "$run/config/chatlink"
cat > "$run/config/chatlink/chatlink.json" <<JSON
{"serverUrl": "ws://127.0.0.1:$port/", "reconnectSeconds": 5, "graceJoinSeconds": 0, "harmfulGapSeconds": 0,
 "paidSpacingSeconds": 1, "waitWhileInMenus": false, "refundWaitSeconds": 30}
JSON

python3 -I tools/mock_cuebot.py --port "$port" --script tools/smoke.script --timeout 600 > "$log.mock.log" 2>&1 &
mock=$!

setsid ./gradlew ":$loader:runClient" -Pmc="$mc" -PquickPlay="$world" -PgameDisplay="${DISPLAY:-}" --console=plain > "$log.game.log" 2>&1 &
game=$!

# Wait for the script, but stop early if the game crashed or exited.
result=1
while kill -0 $mock 2>/dev/null; do
	if ! kill -0 $game 2>/dev/null || grep -Eqi 'crash report saved|crash report has been saved|Crashed!' "$log.game.log" 2>/dev/null; then
		echo "the game crashed or exited early (see $log.game.log)"
		kill $mock 2>/dev/null
		break
	fi
	sleep 2
done
if ! kill -0 $mock 2>/dev/null; then wait $mock; result=$?; fi
# The checks can finish before the first frame is drawn; give the status line a moment.
for _ in $(seq 1 15); do grep -q "ChatLink status line drawn" "$log.game.log" 2>/dev/null && break; sleep 2; done
kill -TERM -- -"$game" 2>/dev/null; sleep 5; kill -KILL -- -"$game" 2>/dev/null
wait $game 2>/dev/null

grep -E '\*\* (got|TIMEOUT|expect|script)' "$log.mock.log"
if grep -q "ChatLink status line drawn" "$log.game.log"; then echo "** status line drawn"; else echo "** status line NOT drawn"; result=1; fi
# Both mixins must have been applied (logged by ChatLinkMixinPlugin).
for m in PlayerAdvancementsMixin ServerGamePacketListenerImplMixin; do
	if grep -q "ChatLink mixin applied: $m" "$log.game.log"; then echo "** mixin $m applied"; else echo "** mixin $m NOT applied"; result=1; fi
done
if [ $result -eq 0 ]; then echo "SMOKE PASS: $loader $mc"; else echo "SMOKE FAIL: $loader $mc (logs: $log.*)"; fi
exit $result
