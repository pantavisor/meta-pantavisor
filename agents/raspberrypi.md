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
   `locals/...`) and `dev_begin` with it as `base`. Wait until devmode runs.
3. In `pvr-sdk` with `exec`:
   ```
   mkdir -p /work && cd /work
   pvcontrol steps get locals/<name> > state.json
   sha=$(jq -r '."bsp/pantavisor-rpi.img.gz"' state.json)
   pvcontrol objects get $sha > boot.img.gz && echo "$sha  boot.img.gz" | sha256sum -c
   ```
4. `get_file` `work/boot.img.gz` with `as_link`, download it, and in your sandbox:
   ```
   zcat boot.img.gz > boot.img
   mtype -i boot.img ::cmdline.txt > cmdline.txt; mtype -i boot.img ::config.txt > config.txt
   # edit; cmdline.txt stays one line
   mcopy -o -i boot.img cmdline.txt ::cmdline.txt; mcopy -o -i boot.img config.txt ::config.txt
   gzip -n -9 -c boot.img > boot.new.img.gz; sha256sum boot.new.img.gz
   ```
   (`mtools` from your package manager, or a Python FAT library.) Upload it with
   `get_object_upload_link` and put it into `pvr-sdk` as `work/boot.new.img.gz` with
   `apply_changes` (`source` = its sha256 and size, `restart: false`).
5. In `pvr-sdk`, write the new state and sign it with Pantavisor's developer key (the Hub's
   built-in identity `pv-oem-developer-001`). `pvr sig` reads checked-out files, so check out
   the JSON documents and the `bsp/` files only:
   ```
   cd /work && new=$(sha256sum boot.new.img.gz | cut -d' ' -f1)
   rm -rf repo && mkdir -p repo/.pvr && cd repo
   jq --arg s $new '."bsp/pantavisor-rpi.img.gz"=$s' ../state.json > .pvr/json
   jq -r 'to_entries[]|select(.value|type=="object")|.key' .pvr/json | while read k; do
     mkdir -p "$(dirname "$k")"; jq ".[\"$k\"]" .pvr/json > "$k"; done
   jq -r 'to_entries[]|select(.key|startswith("bsp/"))|select(.value|type=="string")|"\(.key) \(.value)"' .pvr/json |
     while read k s; do mkdir -p "$(dirname "$k")"; [ "$s" = "$new" ] && cp ../boot.new.img.gz "$k" || pvcontrol objects get $s > "$k"; done
   pvr sig download && pvr sig up; pvr sig ls bsp >/dev/null && echo SIGNED
   jq -c --slurpfile s _sigs/bsp.json '."_sigs/bsp.json"=$s[0]' .pvr/json > ../state.new.json
   ```
   Write the state compact (`jq -c`): a pretty-printed state fails the signature check when it is stored.
   `pvr sig up` complains about the other parts' missing files; only `_sigs/bsp.json` matters.
   Run it in the background: the `bsp/` objects are about 160 MB.
6. In `pvr-sdk`, store and boot it:
   ```
   cd /work
   pvcontrol steps rm devmode/l/<name>        # an old one keeps its old boot image; ignore "not found"
   pvcontrol objects put boot.new.img.gz $new
   pvcontrol steps put state.new.json devmode/l/<name>
   pvcontrol cmd run devmode/l/<name>         # the device reboots: the call does not return
   ```
7. `wait_for_device` until `devmode_running`, then check with `exec` in any container:
   `cat /proc/cmdline` (your `cmdline.txt` change); a `config.txt` change shows in its effect,
   e.g. `dtparam=act_led_trigger=heartbeat` gives `[heartbeat]` in
   `/sys/class/leds/ACT/trigger`.
8. `dev_end` with `discard` boots the committed revision again; a power loss does too.

To keep a boot change, change `config.txt` / `cmdline.txt` in the BSP's build (meta-pantavisor)
and build a new image.
