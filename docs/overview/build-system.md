---
sidebar_position: 3
---
# Build System

[meta-pantavisor](https://github.com/pantavisor/meta-pantavisor) is the
Yocto/OpenEmbedded layer that builds Pantavisor-based BSP images for embedded
Linux products. It provides recipes, BitBake classes, and KAS configurations
for producing initramfs images and container pvrexport bundles. For the build
workflow itself, see [Get started](get-started.md).

## Key Directories

```
meta-pantavisor/
├── classes/                    # BitBake classes
├── conf/                       # Layer and distro configuration
│   └── multiconfig/            # Per-multiconfig TMPDIR settings
├── dynamic-layers/             # Conditional recipes for other layers
├── kas/                        # KAS configuration fragments
│   ├── build-configs/          # One-file release build configs
│   ├── machines/               # Per-machine configurations
│   └── platforms/              # Platform-specific layer includes
├── recipes-containers/
│   └── pv-examples/            # Example containers for xconnect testing
├── recipes-pv/                 # Core pantavisor recipes
│   ├── images/                 # Appengine and BSP image recipes
│   ├── pantavisor/             # Pantavisor runtime
│   └── pvr/                    # PVR tool
├── recipes-devtools/           # Development tools (json-sh, fdisk)
└── wic/                        # WIC disk image layout files
```

## Key Recipes

| Recipe | Description |
|--------|-------------|
| `recipes-pv/pantavisor/pantavisor_git.bb` | Core Pantavisor runtime (C, cmake-based); `SRCREV` forwarded from `pantavisor.inc` |
| `recipes-pv/images/pantavisor-initramfs.bb` | Initramfs image |
| `recipes-pv/images/pantavisor-bsp.bb` | BSP image (generates pvrexport bundles) |
| `recipes-pv/images/pantavisor-starter.bb` | Flashable starter disk image (`.wic`) |
| `recipes-pv/pvr/pvr_*.bb` | PVR CLI tool (Go-based) |
| `recipes-pv/lxc6-pv/lxc6-pv_git.bb` | Pantavisor-specific LXC 6 fork (default, `lxc-stable`) |
| `recipes-pv/lxc7-pv/lxc7-pv_git.bb` | Pantavisor-specific LXC 7 fork (`lxc-next`) |
| `recipes-pv/lxc-pv/lxc-pv_git.bb` | Pantavisor-specific LXC 3 fork (`lxc-deprecated`) |

## BitBake Classes

| Class | Description |
|-------|-------------|
| `classes/pvbase.bbclass` | Defines `PANTAVISOR_FEATURES` variable and defaults |
| `classes/pvrexport.bbclass` | PVR export functionality for images |
| `classes/container-pvrexport.bbclass` | Container pvrexport packaging |
| `classes/pvr-ca.bbclass` | Certificate authority handling |
| `classes/pvroot-image.bbclass` | Root container image support |

## KAS Configuration Hierarchy

KAS is the primary build system. Configuration is composed by layering YAML fragments:

| File | Description |
|------|-------------|
| `kas/bsp-base.yaml` | Base configuration for BSP builds; defines repos and core settings |
| `kas/bsp-multi.yaml` | Multiconfig builds (separate configs for initramfs and containers) |
| `kas/scarthgap.yaml` / `kas/kirkstone.yaml` | Yocto release-specific patches and branches |
| `kas/machines/*.yaml` | Per-machine configurations |
| `kas/platforms/*.yaml` | Platform-specific layer includes (sunxi, raspberrypi, etc.) |
| `kas/with-workspace.yaml` | Overlay for local pantavisor source development |

### Build configs

`kas/build-configs/` holds the build configs you pass to `kas build` directly.
The `release/` ones pin a machine and are self-contained. The `build-base-*`
ones are minimal bases (image target + a couple of features) that expect a
machine fragment prepended, as in `.github/machines.json`. `kas menu` does not
use these files — it writes its own `.config.yaml` from `Kconfig`, including the
`pantavisor-starter` + `pv-flash-bundle` (± recovery multiconfig) target set for
factory-flash machines via the "Also build pv-flash-bundle" prompt.

| Config | Machine | Target |
|--------|---------|--------|
| `build-base-starter.yaml` | (from `kas menu`) | `pantavisor-starter` |
| `build-base-remix.yaml` | (from `kas menu`) | `pantavisor-remix` |
| `build-appengine-distro.yaml` | (from `kas menu`) | `pantavisor-appengine-distro` |
| `release/96boards-orangepi-i96-scarthgap.yaml` | `orangepi-i96` | `pantavisor-starter` |
| `release/colibri-imx6ull-scarthgap.yaml` | `colibri-imx6ull` | `pantavisor-starter` |
| `release/docker-armv8-scarthgap.yaml` | `docker-armv8` | `pantavisor-appengine-distro` |
| `release/docker-x86_64-scarthgap.yaml` | `docker-x86_64` | `pantavisor-appengine-distro` |
| `release/imx8mm-var-dart-scarthgap.yaml` | `imx8mm-var-dart` | `pantavisor-starter` |
| `release/imx8mn-var-som-scarthgap.yaml` | `imx8mn-var-som` | `pantavisor-starter` |
| `release/imx8qxp-b0-mek-scarthgap.yaml` | `imx8qxp-b0-mek` | `pantavisor-starter` |
| `release/radxa-rock5a-scarthgap.yaml` | `rock-5a` | `pantavisor-starter` |
| `release/raspberrypi-armv8-scarthgap.yaml` | `raspberrypi-armv8` | `pantavisor-starter` |
| `release/rockchip-orangepi-5b-scarthgap.yaml` | `orangepi-5b` | `pantavisor-starter` |
| `release/rpi-scarthgap.yaml` | `raspberrypi` | `pantavisor-starter` |
| `release/sunxi-bananapi-m2-berry-scarthgap.yaml` | `bananapi-m2-berry` | `pantavisor-starter` |
| `release/sunxi-orange-pi-3lts-scarthgap.yaml` | `orange-pi-3lts` | `pantavisor-starter` |
| `release/sunxi-orange-pi-r1-scarthgap.yaml` | `orange-pi-r1` | `pantavisor-starter` |
| `release/verdin-imx8mm-scarthgap.yaml` | `verdin-imx8mm` | `pantavisor-starter` |

The `release/*.yaml` `Target` column shows `pantavisor-starter`, but the
factory-flash machines also build `pv-flash-bundle` (and, for Toradex, the
`mc:tezi-recovery:u-boot-toradex` multiconfig). Those extras are declared per
machine as `extra_targets` in `.github/machines.json` and appended to the
`target:` list by `.github/scripts/makemachines` — there is no dedicated
`build-base-*-starter.yaml` for them.

## Multiconfig Architecture

When using `bsp-multi.yaml`, builds use three separate multiconfigs to avoid TMPDIR conflicts:

| Multiconfig | Purpose | Config file |
|-------------|---------|-------------|
| `default` | Main image build | — |
| `pv-initramfs-panta` | Initramfs with musl libc | `conf/multiconfig/pv-initramfs-panta.conf` |
| `pv-panta` | Container builds | `conf/multiconfig/pv-panta.conf` |

Each multiconfig uses a separate TMPDIR, set in its conf file:
```
# conf/multiconfig/pv-initramfs-panta.conf
TMPDIR = "${TOPDIR}/tmp-${DISTRO_CODENAME}-pv-initramfs-panta"

# conf/multiconfig/pv-panta.conf
TMPDIR = "${TOPDIR}/tmp-${DISTRO_CODENAME}-pv-panta"
```

(Only the Raspberry Pi kernel-variant multiconfigs append `${MACHINE}` — see below.)

## PANTAVISOR_FEATURES

Controls which optional Pantavisor components are compiled in and installed. Defined in `classes/pvbase.bbclass`. The table below lists the commonly used features, not an exhaustive set:

| Feature | Description |
|---------|-------------|
| `dm-crypt` | Storage encryption |
| `dm-verity` | Container rootfs integrity verification |
| `autogrow` | Automatic partition growing |
| `runc` | OCI runtime support |
| `tailscale` | Tailscale VPN integration |
| `debug` | Debug features |
| `pvcontrol` | pv-ctrl socket and CLI tools (pvcurl, pvcontrol) |
| `xconnect` | Service mesh for container-to-container communication |
| `xconnect-dbus-systembus` | D-Bus system bus support for xconnect |
| `container-mdev` | Per-container mdev device-node hook (runs an mdev LXC mount hook on each container start) |
| `rngdaemon` | Random number generator daemon |
| `devmode` | Allows [devmode](../../pantavisor/overview/devmode.md) by writing `PV_DEVMODE_ALLOWED=1` to `/etc/pantavisor.config`. Off by default; the kas files turn it on for the machines in [Devmode support per machine](#devmode-support-per-machine) |
| `squash-lz4` | LZ4 squashfs compression |
| `squash-zstd` | Zstd squashfs compression |
| `rpi-tryboot` | Raspberry Pi A/B boot partition support |
| `bootchartd` | Boot timing analysis (writes to `/`; use `rdinit=/sbin/bootchartd`) |
| `lxc-stable` | LXC 6.x (`lxc6-pv`), the default LXC runtime; on by default |
| `lxc-next` | LXC 7.x (`lxc7-pv`) instead of LXC 6.x; needs Linux 5.12+ and a cgroup v2 host; also available as the `kas/with-lxc-next.yaml` fragment |
| `lxc-deprecated` | The old LXC 3.x (`lxc-pv`) instead of LXC 6.x; wins over `lxc-next` if both are set; also available as the `kas/with-lxc-deprecated.yaml` fragment |
| `wakelocks` | PM wakelocks + autosleep — adds the `wakelock.cfg` kernel fragment (see [pantavisor wakelocks](/pantavisor/overview/wakelocks)) |
| `console-logging` | Boot console logging on Raspberry Pi images |
| `automod` | Automatic kernel module loading (`kmod` in the initramfs) |
| `caam-nxp` | NXP CAAM secure key support (`caam-nxp.cfg` kernel fragment, `keyctl-caam`) |
| `dcp` | NXP DCP hardware-bound trusted keys (i.MX6ULL kernel patches, `keyutils`) |
| `debug-hooks` | Debug hook scripts (`-DPANTAVISOR_DEBUG_HOOKS=ON`) |
| `appengine` | Container-hosted appengine build (`-DPANTAVISOR_APPENGINE=ON`); appended by the `panta-appengine` distro |
| `pv-manifest-audit` / `pv-manifest-strict` | [Manifest audit](manifest-audit.md) of the built image; `strict` fails the build on a mismatch |

**Default**: `dm-crypt dm-verity autogrow runc tailscale debug rngdaemon pvcontrol xconnect xconnect-dbus-systembus container-mdev lxc-stable`

> **Caution**: `rngdaemon` appears in the default string, but nothing in the layer gates on that token — `pantavisor-initramfs.bb` checks for a feature named `rngd` instead. Append `rngd` explicitly if you need the RNG daemon.

### Devmode support per machine

Devmode needs a requested reboot to come back into the devmode revision, so the
bootloader has to let Pantavisor re-arm the try-boot. The `devmode` feature is
therefore on only where that works:

| Machines | Bootloader | try-boot state in `pv.env` | `devmode` | Why |
|----------|-----------|----------------------------|-----------|-----|
| `rpi` (`kas/machines/rpi.yaml`) | `rpiab` (tryboot) | n/a | on | Pantavisor re-arms the rpiab try-boot |
| `docker-*` (appengine) | `uboot.txt` | n/a | off | the re-arm is supported, but the appengine reads `/etc/pantavisor-appengine.config`, which the feature does not write yet; pvtests turn devmode on per test |
| `colibri-imx6ull` | U-Boot on UBI | no (UBI never saves `pv.env`) | off | no try-boot state is kept |
| `jetson-nano-devkit` | U-Boot, `boot.cmd.jetson-nano` | no (raw sectors) | off | different state store |
| `rockchip-nanopi-m4`, `rockchip-orangepi-5b`, `rockchip-rk3328-evb`, `rockchip-rk3399pro-evb` | U-Boot, `boot.cmd.pvgeneric`, mmc | yes | off | supported by the bootloader (`pv.rockchip.cfg` enables the ext4 write for `pv.env`), not yet tested on a board; turn it on with `PANTAVISOR_FEATURES:append = " devmode"` once tested |
| all other machines | U-Boot, `boot.cmd.pvgeneric` | saved, but U-Boot write support not confirmed in the layer | off | turn on once checked |

Turn it on for another board once its bootloader supports the re-arm, in the
machine's kas file or your own `local_conf_header`:

```bitbake
PANTAVISOR_FEATURES:append = " devmode"
```

On U-Boot boards, check that the boot script passes where `pv.env` is:
`tr ' ' '\n' < /proc/cmdline | grep PV_BOOTLOADER_TRYING_ENV` (see [boot flow](boot-flow.md)).
On a built image, check the feature with `grep PV_DEVMODE_ALLOWED /etc/pantavisor.config`.
Turn it off again with `PANTAVISOR_FEATURES:remove = " devmode"`. An explicit
`PANTAVISOR_CONFIG[PV_DEVMODE_ALLOWED] = "0"` or `"1"` always wins over the
feature.

### Selecting the LXC runtime

`lxc-stable` (LXC 6) is the default. To build with LXC 7 or the old LXC 3,
add the matching fragment to the kas config chain:

```bash
# LXC 7 (lxc7-pv)
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml:kas/with-lxc-next.yaml

# LXC 3 (lxc-pv)
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml:kas/with-lxc-deprecated.yaml
```

or append the feature in a config: `PANTAVISOR_FEATURES:append = " lxc-next"`.
`classes/pvbase.bbclass` turns the feature into `PV_LXC_RECIPE`, which
`pantavisor` and `pv-sdk` depend on. `kas menu` offers the same choice under
"Optional overlays".

### Selecting the cgroup version

Device images tell Pantavisor which cgroup layout to use through
`PV_SYSTEM_CGROUP_VERSION` in `/etc/pantavisor.config`. The default follows
the LXC runtime and comes from `PANTAVISOR_CGROUP_VERSION`
(`classes/pvbase.bbclass`):

| LXC runtime | Default | Why |
|-------------|---------|-----|
| `lxc-stable` (LXC 6) | `auto` | Pantavisor picks cgroup2 at boot if the kernel can do it, otherwise cgroup v1 with a deprecation warning |
| `lxc-next` (LXC 7) | `2` | LXC 7 has no cgroup v1 support |
| `lxc-deprecated` (LXC 3) | `1` | LXC 3 only supports the hybrid layout (deprecated) |

The layer adds no kernel options for this; the kernel config stays the
machine/BSP decision. cgroup2 device control needs a cgroup BPF program, so
a kernel used with `2` must have `CONFIG_BPF_SYSCALL=y` and
`CONFIG_CGROUP_BPF=y`. When the value resolves to `2`, the kernel build
checks this after `do_configure` and stops if either is missing:

```
ERROR: linux-raspberrypi-6.6.x-r0 do_pv_check_cgroup_bpf: PV_SYSTEM_CGROUP_VERSION=2 needs cgroup BPF for container device control, but the kernel config lacks: CONFIG_BPF_SYSCALL=y, CONFIG_CGROUP_BPF=y.
Either enable them in the BSP kernel config, or set PANTAVISOR_CGROUP_VERSION = "1" (or "auto").
```

Fix it by enabling the options in the BSP kernel config (for example a
`.cfg` fragment in your kernel bbappend), or by choosing another version.
Kernels that are not built (`linux-dummy`, used by the docker machines) are
not checked. Change the version for one machine in a distro or machine
config:

```bitbake
PANTAVISOR_CGROUP_VERSION:my-machine = "1"
```

or for every image, through the per-key override (it wins over the default):

```bitbake
PANTAVISOR_CONFIG[PV_SYSTEM_CGROUP_VERSION] = "1"
```

Check the result in the built rootfs:

```bash
grep PV_SYSTEM_CGROUP_VERSION /etc/pantavisor.config
```

See [Pantavisor cgroups](../../pantavisor/overview/cgroups.md) for what each
value does at boot. The appengine does not use this default.

### The `+=` vs `:append` Pitfall

`pvbase.bbclass` sets defaults via `??=` (weak default operator):

```bitbake
PANTAVISOR_FEATURES ??= " dm-crypt dm-verity autogrow runc tailscale debug rngdaemon pvcontrol xconnect xconnect-dbus-systembus container-mdev lxc-stable "
```

In distro includes, you **must** use `:append` or `:remove` — never `+=`:

```bitbake
# WRONG — clobbers ??= defaults, silently drops xconnect, pvcontrol, rngdaemon
PANTAVISOR_FEATURES += "appengine"

# CORRECT — preserves ??= defaults and appends
PANTAVISOR_FEATURES:append = " appengine"
```

## TLS Trust Store

Pantavisor checks the TLS certificates of the HTTPS servers it connects to,
such as Pantahub, against the root certificates in `/etc/thttp/certs`
(config key `PV_LIBTHTTP_CERTSDIR`). The `libthttp-certs` package fills that
directory from the Mozilla bundle in `ca-certificates`, keeping only the roots
of six large public CAs: Let's Encrypt (ISRG), DigiCert, Sectigo, GlobalSign,
Google Trust Services and Amazon.

The list is the `PV_TLS_CA_CERTS` variable in
`recipes-pv/libthttp/libthttp_git.bb`. Each entry is a file name from
`/usr/share/ca-certificates/mozilla/`, without `.crt`. To add a root, append
it from a kas `local_conf_header` or a bbappend:

```bitbake
PV_TLS_CA_CERTS:append = " Microsoft_RSA_Root_Certificate_Authority_2017"
```

A name that is not in the bundle is skipped with a build warning, so a
`ca-certificates` update that retires an old root does not break the build.
Every file in the directory must parse with the mbedtls build Pantavisor uses
(RSA, or ECDSA on P-256/P-384; no RSA-PSS): one bad file makes Pantavisor
refuse the whole directory.

To check what a device trusts:

```sh
ls /etc/thttp/certs
grep truststore /pv/logs/<revision>/pantavisor/pantavisor.log
```

## Mbed TLS

Pantavisor builds use Mbed TLS 3.6 on scarthgap and 2.28 on kirkstone. The
version is chosen in `conf/distro/include/pv-mbedtls.inc` (variable
`PV_MBEDTLS_VERSION`, from the core layer release) and applied through
`PREFERRED_VERSION_mbedtls`. To use another version, set it in `local.conf`
(which is read before the distro config, so it wins):

```bitbake
PV_MBEDTLS_VERSION = "2.28.%"
```

On 3.6 the layer installs its own complete config,
`recipes-pv/mbedtls/files/pv-mbedtls-config.h`, over the library's
`include/mbedtls/mbedtls_config.h` (see `recipes-pv/mbedtls/mbedtls_3.%.bbappend`).
The library and everything built against it (pantavisor, libthttp, libevent)
therefore see the same options: TLS 1.2 only, no PSA crypto core, no TLS 1.3.
Certificate validity dates are deliberately not checked, because devices may
have no clock (`MBEDTLS_HAVE_TIME_DATE` is not defined). The `-native` and
`nativesdk` builds keep the stock config. Kirkstone keeps 2.28 and its own
bbappend, `mbedtls_2.28%.bbappend`.

The config applies to every target build of mbedtls 3.6 with this layer. Today
only libevent, libthttp and Pantavisor use mbedtls in Pantavisor images, so a
recipe that needs TLS 1.3, PSA crypto or certificate date checks needs its own
mbedtls.

To check the version a build uses and which options, compare the installed
header in the sysroot with the layer's copy. The sysroot directory is named
after the package architecture (`core2-64` for `docker-x86_64`; list
`build/tmp-scarthgap/sysroots-components/` for others):

```sh
./kas-container shell kas/build-configs/release/docker-x86_64-scarthgap.yaml \
  -c "bitbake -e mbedtls | grep '^PV='"
diff recipes-pv/mbedtls/files/pv-mbedtls-config.h \
  build/tmp-scarthgap/sysroots-components/core2-64/mbedtls/usr/include/mbedtls/mbedtls_config.h
```

The first command prints the library version (for example `PV="3.6.6"`); no
output from `diff` means the sysroot has the layer's config.

On a device, the libraries are part of Pantavisor's initramfs, not of a
container. Open the Pantavisor console (see
[local network access](../getting-started/operate/device-access/local-network.md#security))
and list them:

```sh
ssh -p 8222 /@<device-ip>
ls /usr/lib/libmbedtls.so*
```

`libmbedtls.so.21` is 3.6; 2.28 has a different soname. On the appengine
Docker image, Pantavisor runs in the container itself:

```sh
docker exec pva-test sh -c 'ls /usr/lib/libmbedtls.so*'
```

## Raspberry Pi Tryboot (rpi-tryboot)

The `rpi-tryboot` feature enables A/B boot partition support for Raspberry Pi, building a unified boot image supporting all RPi variants from a single build.

**Configuration:** `kas/machines/rpi.yaml`

### Kernel Variant Multiconfigs

| Multiconfig | Machine | Target |
|-------------|---------|--------|
| `rpi-kernel.conf` | raspberrypi | Pi 0/1 |
| `rpi-kernel7.conf` | raspberrypi2 | Pi 2/3 32-bit |
| `rpi-kernel7l.conf` | raspberrypi-armv7 | Pi 4 32-bit |
| `rpi-kernel8.conf` | raspberrypi-armv8 | Pi 3/4 64-bit |
| `rpi-kernel_2712.conf` | raspberrypi5 | Pi 5 |

Each uses a separate TMPDIR: `tmp-${DISTRO_CODENAME}-rpi-kernel-${MACHINE}`.

### Key Recipes

- `dynamic-layers/meta-raspberrypi/recipes-pv/images/rpi-boot-image.bb` — FAT32 boot partition with all kernel variants
- `dynamic-layers/meta-raspberrypi/recipes-pv/images/rpi-bootsel.bb` — Boot selector partition with `autoboot.txt`
- WKS file: `wic/rpi-tryboot-ab.wks`

### Partition Layout

```
Partition 1 (bootsel):  FAT16 — autoboot.txt, bootcode.bin (A/B selector)
Partition 2 (boot_a):   FAT32 — kernels, DTBs, config.txt, initramfs
Partition 3 (boot_b):   FAT32 — same as boot_a (for A/B switching)
Partition 4 (root):     ext4  — rootfs with /trails/0 pvr state
```

### Output Artifacts

These are packed into the `bsp/` directory of the BSP pvrexport state (by
`pantavisor-bsp.bb`), not shipped as standalone deploy files:

- `pantavisor-rpi.img.gz` — Gzipped boot partition
- `modules_<version>.squashfs` — Per-kernel-version modules (e.g. `modules_6.6.63-v8+.squashfs`)
- `firmware.squashfs` — Shared firmware

## Output Artifacts

Build outputs are in `build/tmp-{codename}/deploy/images/{machine}/`:

| Artifact | Description |
|----------|-------------|
| `*.pvrexport.tgz` | Pantavisor export bundles (main deployment artifact) |
| `*.wic` / `*.wic.bz2` | Complete disk images |
| `pantavisor-initramfs-*.cpio.gz` | Initramfs image |
| `pantavisor-appengine-docker.tar` | Docker image for manual appengine testing |
| `pantavisor-appengine-distro-docker-x86_64-*.tar.gz` | Self-contained test bundle: Docker images + `test.docker.sh` runner |

### BSP update source and build metadata (`bsp/src.json`, `bsp/build.json`)

`pantavisor-bsp.bb` writes two informational files into the BSP state.
Pantavisor skips both when it parses a revision.

**`bsp/src.json`** says where to get a newer BSP. It is excluded from the BSP
signature, and it holds `#spec` (`bsp-manifest-src@1`) plus, when
`PV_BSP_SRC_PVR` is set, a `pvr` key pointing at a pvr repo that always holds
the latest BSP for the machine, such as a Pantahub trail:

```bitbake
PV_BSP_SRC_PVR = "https://pvr.pantahub.com/<owner>/<trail>"
```

```json
{
    "#spec": "bsp-manifest-src@1",
    "pvr": "https://pvr.pantahub.com/<owner>/<trail>#bsp,_sigs/bsp.json,device.json"
}
```

The parts after `#` come from `PV_BSP_SRC_PVR_PARTS`. They include the BSP
signature, so an update brings the signature that covers the new files. In a
pvr checkout of a device, fetch the latest BSP from that source with:

```sh
pvr app update bsp
```

`PV_BSP_SRC_PVR` is empty by default, so `src.json` has no `pvr` key and there
is nothing to update from until a release channel is published.

**`bsp/build.json`** records what the BSP was built from. It is covered by the
BSP signature. `pvr app update bsp` keeps only the keys it knows in `src.json`,
which is why this lives in a separate file.

| Key | Content |
|-----|---------|
| `gitdescribe`, `platform`, `target`, `pvrversion` | The keys the pv-manifest CI wrote: `DISTRO_VERSION`, `MACHINE`, `TARGET_SYS` and `pvr version <N>`. The Pantahub device page reads them, and fails to render a BSP without them |
| `pv_build_origin` | `yocto` |
| `bsp` | `name` (`<PN>-<MACHINE>-<TCLIBC>`, e.g. `pantavisor-bsp-colibri-imx6ull-musl`), `machine`, `architecture`, `version` (`DISTRO_VERSION`), `distro`, `yocto_release`, `pantavisor_features` |
| `kernel` | `provider` and `versions`: one entry per shipped kernel, so several on `rpi-tryboot` and none on `linux-dummy` |
| `toolchain` | `compiler_version` (first line of `${CC} --version`), `libc` (`TCLIBC`) and `target` triplet |
| `layers` | `branch`, `revision` and `modified` for each layer in `BBLAYERS` |
| `sdk` | The release SDK that matches this build, see [Release SDK in build.json](#release-sdk-in-buildjson). Left out when none fits |
| `instructions` | Markdown for coding tools, see [Instructions for coding tools](#instructions-for-coding-tools). Left out when empty |
| `packages` | Name and version of every package in the initramfs |
| `updates` | `releases`, `source` and `docs` URLs |

Read it from a build's export, or from a running device:

```sh
# on the build host
tar xzOf build/tmp-scarthgap/deploy/images/<machine>/pantavisor-bsp-<machine>.pvrexport.tgz json \
  | jq '."bsp/build.json".kernel'

# on the device, inside the state.json of the running revision
pvcontrol steps get current
```

```json
{
  "provider": "linux-toradex-upstream",
  "versions": [
    "6.6.157-0"
  ]
}
```

A downstream BSP points `updates` at its own release channel by setting
`PV_BSP_UPDATES_RELEASES`, `PV_BSP_UPDATES_SOURCE` and `PV_BSP_UPDATES_DOCS`.

#### Container `build.json`

Every container built with `container-pvrexport.bbclass` carries a
`<name>/build.json` with the same facts, covered by the container's signature.
Recipes that write their own `pvpkg.json` still get it. It has `gitdescribe`,
`platform`, `target`, `pv_build_origin`, `layers` and `sdk` as above, plus
`container` (`name`, `machine`, `architecture`, `version`, `distro`,
`yocto_release`) and `toolchain` (`libc` and `target`; no `compiler_version`,
because a container's image recipe does not build the compiler).

```sh
tar xzOf build/tmp-scarthgap/deploy/images/<machine>/pv-avahi.pvrexport.tgz json \
  | jq '."pv-avahi/build.json".sdk'
```

#### Release SDK in build.json

The `sdk` block names the [Pantavisor SDK](pantavisor-sdk.md) release that
matches the build. The device only reports the name; the Hub's `get_sdk_link`
resolves it to a download.

```json
{"kind": "pantavisor", "release": "031", "describe": "031-20-g2e0cbb65", "platform": "linux/arm/v6", "installer": "pv-sdk-031-armv6.sh"}
```

- `release` is the numbered tag the build descends from (`031`, or `031-rc13`
  on a release candidate); `describe` is the full `DISTRO_VERSION`. A build
  with no such tag in reach (a bare commit hash) has no `sdk` block.
- `platform` follows `TARGET_ARCH`: `x86_64` is `linux/amd64`, `aarch64` is
  `linux/arm64` and an `arm` build with the `armv6` tune is `linux/arm/v6`.
  Release SDKs are built only for those three, from the `docker-<arch>`
  machines in `sdk_machines` of `.github/machines.json`, so armv7 machines
  (cortexa7 and the like) and glibc builds have no `sdk` block.
- `installer` is the file name under `<release>/sdk/` in `releases.json`.

Read it from a running device with `pvcontrol steps get current` (the
`bsp/build.json` and `<name>/build.json` entries of the state), or from a
build's export as shown above.

### Instructions for coding tools

`bsp/build.json` carries `instructions`: Markdown for the coding tool that works
on the device. The device reports it as device-meta
`pantavisor.sdk.instructions`, and the Hub returns it as `instructions` in
`get_devmode_context`. It is part of the signed revision.

Each fragment in `PV_AGENTS` becomes a `## <title>` section: the title is the
fragment's first-line heading, or the file name when it has none. This layer's
own `agents/pantavisor.md` comes first and `agents/raspberrypi.md` is added on
Raspberry Pi machines. `@MACHINE@` and the other names in `PV_AGENTS_VARS`
(default `MACHINE DISTRO_VERSION`) are replaced in the text. The BSP is rebuilt
when a fragment changes.

A BSP layer adds its own fragment in its `conf/layer.conf`:

```bitbake
PV_AGENTS_DIR_mybsp := "${LAYERDIR}/agents"
PV_AGENTS:append:myboard = " ${PV_AGENTS_DIR_mybsp}/myboard.md"
```

Drop this layer's general fragment with `PV_AGENTS_DEFAULT = "0"`. Read the
result from a running device:

```bash
pvcontrol steps get current | jq -r '."bsp/build.json".instructions'
```

A container carries its own instructions the same way. Name the fragments in
`PV_CONTAINER_AGENTS` on the container recipe (absolute paths, empty by
default):

```bitbake
PV_CONTAINER_AGENTS = "${THISDIR}/files/AGENTS.md"
```

The rules are the same as for `PV_AGENTS`, except that this layer's general
fragment is not added (that one belongs to the BSP) and a fragment's first-line
heading is dropped instead of becoming a `##` section: the fragment bodies
follow one another, separated by a blank line. The text goes into the
container's `<name>/build.json` as `instructions`, and the key is left out when
the list is empty. The container is rebuilt when a fragment changes. The device
lists each container's text after the BSP's and adds the heading
`## Container <name>`, so write container fragments with `###` headings.
Read it from a running device:

```bash
pvcontrol steps get current | jq -r '."<name>/build.json".instructions'
```

## Supported Yocto Releases

| Release | Status |
|---------|--------|
| scarthgap | Primary (CI-tested) |
| kirkstone | Supported (LTS) |

Both scarthgap and kirkstone are Yocto LTS releases.

Layer compatibility is declared in `conf/layer.conf`:
```
LAYERSERIES_COMPAT_meta-pantavisor = "kirkstone scarthgap"
```

## Key Build Paths

| Path | Description |
|------|-------------|
| `build/workspace/sources/pantavisor/` | Pantavisor source (workspace builds) |
| `build/tmp-scarthgap/deploy/images/` | Build outputs |
| `recipes-containers/pv-examples/` | Example container recipes |
| `kas/build-configs/release/` | KAS release machine configurations |
