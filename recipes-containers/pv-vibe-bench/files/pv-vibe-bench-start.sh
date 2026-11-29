#!/bin/sh

# Run /vibe/start when a coding tool has put one there, otherwise stay up so
# the container can be filled in and entered with exec.
if [ -x /vibe/start ]; then
	exec /vibe/start
fi

echo "pv-vibe-bench: nothing in /vibe/start yet"
while true; do
	sleep 3600
done
