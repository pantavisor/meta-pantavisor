# Raspberry Pi: boot files (cmdline.txt, config.txt)

The boot files live in the BSP's boot image `bsp/pantavisor-rpi.img.gz`, a gzipped FAT image
(label `PVBOOT`) with `cmdline.txt` (one line, the kernel command line), `config.txt`, the
kernels and the device trees. The Pi boots it from an A/B partition; a new one is tried once
(rpiab try boot), so a broken change falls back to the committed revision by itself.

To try a boot change, make a new revision with a changed BSP. The Pi tries a new boot image
once and falls back to the committed revision by itself if it does not come up. You do the
pvr work in your sandbox: the device only installs the result.

### Steps
1. `get_devmode_context`: note the committed revision, the Hub number `<rev>` of the revision
   in `device_revisions` with `committed: true` (the device's own word; a Hub revision can
   still show an old status). `get_revision_parts` for `<rev>`: note the files
   `_sigs/bsp.json` protects (on this image `bsp/**`, `device.json` and `#spec`).
2. In your sandbox, get pvr (the latest release, not `main-snapshot`:
   `pvr.<version>.linux.amd64.tar.gz` from https://github.com/pantavisor/pvr/releases) and
   mtools. Download only what the BSP signature protects: `get_export_link` with
   `revision: <rev>` and `parts: ["bsp", "_sigs/bsp.json", "device.json"]` (every part the
   signature covers; leaving one out drops it from the new revision). The link expires after
   ten minutes. pvr keeps keys and objects in `~/.pvr`, so give it the sandbox as home:
   ```
   mkdir -p home && export HOME=$PWD/home PVR_DISABLE_SELF_UPGRADE=true
   curl -sSf -o bsp.tgz '<url>'
   pvr clone bsp.tgz revision && cd revision
   zcat bsp/pantavisor-rpi.img.gz > ../boot.img
   mtype -i ../boot.img ::cmdline.txt > ../cmdline.txt; mtype -i ../boot.img ::config.txt > ../config.txt
   # edit ../cmdline.txt (stays one line) and ../config.txt
   mcopy -o -i ../boot.img ../cmdline.txt ::cmdline.txt; mcopy -o -i ../boot.img ../config.txt ::config.txt
   gzip -n -9 -c ../boot.img > bsp/pantavisor-rpi.img.gz
   ```
3. Sign it with Pantavisor's developer key (the Hub's built-in identity
   `pv-oem-developer-001`) and pack it as a pvr export:
   ```
   pvr add . && pvr commit -m "boot change"
   pvr sig download && pvr sig up
   pvr status                      # must list only _sigs/bsp.json; anything else: stop
   pvr sig ls                      # bsp.json must protect the files from step 1
   pvr add . && pvr commit -m "sign bsp"
   pvr export ../bsp.new.tgz
   ```
4. `get_export_upload_link`, `curl -T ../bsp.new.tgz '<put_url>'`, then `plan_revision` with
   `import_export` (its `upload_id`). The plan must change `bsp/pantavisor-rpi.img.gz` and
   `_sigs/bsp.json` and nothing else: nothing added, nothing removed. Then `commit_revision`.
5. `wait_for_device` until the revision is done, then `get_device_status`: DONE means the new
   boot image runs; ERROR or WONTGO means it did not come up and the Pi went back to the
   committed revision. To look at the device, take the `lease`, `dev_begin` with the new
   revision as `base`, `wait_for_device` until `devmode_running`, and `exec`: a `cmdline.txt`
   change shows in `cat /proc/cmdline`;
   a `config.txt` change shows in its effect, e.g. `dtparam=act_led_trigger=heartbeat` gives
   `[heartbeat]` in `/sys/class/leds/ACT/trigger`. Then `dev_end` with `discard` and `release`.
6. To undo it, `plan_revision` with `rollback` to `<rev>` and `commit_revision`.

To keep a boot change, change `config.txt` / `cmdline.txt` in the BSP's build (meta-pantavisor)
and build a new image.
