#!/usr/bin/env bash
# Builds ChatLink for every Minecraft version in versions/ and every loader that has a build for
# it, and puts all the jars in dist/.
#
#   tools/build-all.sh            # every version
#   tools/build-all.sh 26.2 26.3  # just these
set -u
cd "$(dirname "$0")/.."
rm -rf dist
mkdir -p dist
if [ $# -gt 0 ]; then versions=("$@"); else
	mapfile -t versions < <(ls versions | sed 's/\.properties$//' | sort -V)
fi
failed=()
for mc in "${versions[@]}"; do
	echo "=== Minecraft $mc"
	if ! ./gradlew collectJars -Pmc="$mc" --console=plain -q ${REBUILD:+--rerun-tasks}; then
		failed+=("$mc")
	fi
done
echo
ls -1 dist
if [ ${#failed[@]} -gt 0 ]; then
	echo "FAILED: ${failed[*]}"
	exit 1
fi
echo "Built $(ls dist | wc -l) jars for ${#versions[@]} Minecraft versions."
