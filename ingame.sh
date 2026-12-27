#!/bin/sh
# Runs in-game scenarios side by side (two at a time) and prints what matters. Usage: ./ingame.sh room chain ...
cd "$(dirname "$0")" || exit 1
mkdir -p build/logs
./dev.sh gametestClasses --console=plain -q || exit 1
printf '%s\n' "$@" | xargs -P 2 -I{} sh -c './dev.sh runClientGameTest -Pscenario={} --console=plain > build/logs/{}.log 2>&1; echo "{}: exit $?"'
for s in "$@"; do
	echo "--- $s"
	grep -E '\[isotherm\]|What went wrong|AssertionError|^Caused by|/ERROR\]|Mixin.*(fail|error)' "build/logs/$s.log" | grep -v 'Realms' | sed 's/.*\[isotherm\] //' | head -${LINES_MAX:-45}
done
