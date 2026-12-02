#!/bin/sh
# Run one NPU inference and report it, then stay up so the result can be read
# from the container log and the container entered to run rknn-probe by hand.
#
# librknnrt is the BSP's rknpu driver volume, which pantavisor mounts because
# run.json lists the "rknpu" driver; this is what any NPU container does to use it.

RKNPU=/usr/local/rknpu
export LD_LIBRARY_PATH="$RKNPU/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"

# mdev populates /dev after the container starts.
tries=30
while [ "$tries" -gt 0 ] && ! ls /dev/dri/renderD* >/dev/null 2>&1; do
	sleep 1
	tries=$((tries - 1))
done

# The console is attached a few seconds after the entrypoint starts, and what
# is written before that never reaches console.log.
sleep 10

if [ ! -e "$RKNPU/lib/librknnrt.so" ]; then
	echo "pv-rknn-probe: no driver volume at $RKNPU; the BSP or pantavisor predates driver_volumes" >&2
elif rknn-probe; then
	echo "pv-rknn-probe: NPU ready"
else
	echo "pv-rknn-probe: NPU check failed" >&2
fi

while :; do
	sleep 3600
done
