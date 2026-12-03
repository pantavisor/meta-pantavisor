#!/bin/sh
# Run one NPU inference and report it, then stay up so the result can be read
# from the container log and the container entered to run rknn-probe by hand.
#
# run.json lists the rknpu driver, so pantavisor applies the BSP's rknpu.json
# CDI spec: librknnrt at /usr/lib/librknnrt.so and the NPU's render node. This
# is all any NPU container needs to do to use it.

# mdev populates /dev after the container starts.
tries=30
while [ "$tries" -gt 0 ] && ! ls /dev/dri/renderD* >/dev/null 2>&1; do
	sleep 1
	tries=$((tries - 1))
done

# The console is attached a few seconds after the entrypoint starts, and what
# is written before that never reaches console.log.
sleep 10

if [ ! -e /usr/lib/librknnrt.so ]; then
	echo "pv-rknn-probe: no /usr/lib/librknnrt.so; the BSP has no rknpu.json CDI spec or pantavisor predates CDI drivers" >&2
elif rknn-probe; then
	echo "pv-rknn-probe: NPU ready"
else
	echo "pv-rknn-probe: NPU check failed" >&2
fi

while :; do
	sleep 3600
done
