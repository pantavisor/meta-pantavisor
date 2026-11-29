# Raspberry Pi: boot files (cmdline.txt, config.txt)

The boot files live in the BSP's boot image `bsp/pantavisor-rpi.img.gz`, a gzipped FAT image
(label `PVBOOT`) with `cmdline.txt` (one line, the kernel command line), `config.txt`, the
kernels and the device trees. The Pi boots it from an A/B partition; a new one is tried once
(rpiab try boot), so a broken change falls back to the committed revision by itself.

To try a boot change, store a changed state as the devmode revision of the committed
revision and boot it. The committed revision `locals/<name>` has the devmode revision
`devmode/l/<name>`; it must not be running while you store it, so do the work from devmode on
another base.

### Steps
1. `get_devmode_context`: note the committed revision `locals/<name>`. Take the lease.
2. `list_device_revisions`: pick another revision that `can_be_base` (the newest other
   `locals/...`) and `dev_begin` with it as `base`. `wait_for_device` until `devmode_running`.
3. In `pvr-sdk`, clone the whole committed revision with pvr, in the background (it takes
   about a minute and needs about the revision's size in space, ~2 GB on a Raspberry Pi 5).
   Poll `clone.log` for `Successfully cloned`:
   ```
   mkdir -p /work && cd /work
   PVR_DISABLE_SELF_UPGRADE=true nohup pvr clone http://127.0.0.1:12368/cgi-bin/pvr/locals/<name> repo > clone.log 2>&1 &
   ```
   (`/cgi-bin/pvr/<revision>` serves that revision; plain `/cgi-bin/pvr` is the running one.)
4. `get_file` `work/repo/bsp/pantavisor-rpi.img.gz` with `as_link`, download it, and in your
   sandbox:
   ```
   zcat boot.img.gz > boot.img
   mtype -i boot.img ::cmdline.txt > cmdline.txt; mtype -i boot.img ::config.txt > config.txt
   # edit; cmdline.txt stays one line
   mcopy -o -i boot.img cmdline.txt ::cmdline.txt; mcopy -o -i boot.img config.txt ::config.txt
   gzip -n -9 -c boot.img > boot.new.img.gz; sha256sum boot.new.img.gz
   ```
   (`mtools` from your package manager, or a Python FAT library.) Upload it with
   `get_object_upload_link` and put it into `pvr-sdk` as `incoming/boot.new.img.gz` with
   `apply_changes` (`source` = its sha256 and size, `restart: false`). An uploaded object is
   used once: upload it again if an apply has to be repeated.
5. In `pvr-sdk`, let pvr write and sign the state, then store and boot it. Run it in the
   background: hashing the checkout takes a few minutes.
   ```
   cd /work/repo && cp /incoming/boot.new.img.gz bsp/pantavisor-rpi.img.gz
   export PVR_DISABLE_SELF_UPGRADE=true
   pvr add . && pvr commit -m "boot change"
   pvr sig download && pvr sig up
   pvr status                            # must list only _sigs/bsp.json
   pvr add . && pvr commit -m "sign bsp"
   pvcontrol steps rm devmode/l/<name>   # an old one keeps its old boot image; ignore "not found"
   pvr post -m "boot change" --rev devmode/l/<name> http://127.0.0.1:12368/cgi-bin/pvr
   ```
   `pvr sig up` re-signs every part with Pantavisor's developer key (the Hub's built-in
   identity `pv-oem-developer-001`). Parts already signed with that key do not change, so
   `pvr status` after it lists only `_sigs/bsp.json`. If it lists other parts, they were
   signed with another key: stop there.
   `pvr post` to the device stores the revision and boots it. The device reboots, so a
   running `exec` may time out; that is expected. No `pvcontrol steps put` or
   `pvcontrol cmd run` is needed.
6. `wait_for_device` until `devmode_running`, then check with `exec` in any container:
   `cat /proc/cmdline` (your `cmdline.txt` change); a `config.txt` change shows in its effect,
   e.g. `dtparam=act_led_trigger=heartbeat` gives `[heartbeat]` in
   `/sys/class/leds/ACT/trigger`.
7. `dev_end` with `discard` boots the committed revision again; a power loss does too.

To keep a boot change, change `config.txt` / `cmdline.txt` in the BSP's build (meta-pantavisor)
and build a new image.
