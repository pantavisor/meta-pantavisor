### What it does
A ready-made empty container (busybox only) for when no installed container fits a new
idea, so nothing needs building. It runs `/vibe/start`; until that exists it only waits.
For changes to an app that is already installed, work in that container instead.

### Fill it in devmode
`apply_changes` on `pv-vibe-bench`: `put` each file under `vibe/`, and `put` `vibe/start`
with mode `0755`. The container restarts and runs `/vibe/start`. A web page, for example:
- `vibe/start` (mode `0755`): `#!/bin/sh` then `exec httpd -f -p 8080 -h /vibe/www`
- `vibe/www/index.html`: the page

The busybox here has `sh` and `httpd` (with CGI), not `nc` or `wget`. Use `exec` to look around.

### Binaries
Build them with the SDK named in this container's `build.json` (`sdk`; the Hub's
`get_sdk_link` gives the download). It is built like this container (musl, hard float,
`ld-musl-armhf.so.1`), so a program that only needs the C library runs as built. `put` it
under `vibe/` with mode `0755`; `put` any other library it needs from the SDK's sysroot
into `usr/lib/`, or link it statically (`-static`).

### Output
What `/vibe/start` prints goes to the container's console log, `pv-vibe-bench/lxc/console.log`.

### Not kept
Devmode changes are dropped when devmode ends. To keep an app, build it into a container.
