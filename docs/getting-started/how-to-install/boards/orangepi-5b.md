# Flashing: Orange Pi 5B

**Flash method:** rkdeveloptool via pv-flash-bundle (eMMC) — see [rockchip.md](../rockchip.md)

**Image artifact:** `pv-flash-bundle-orangepi-5b.tar.gz` (eMMC) or
`pantavisor-starter-orangepi-5b*.wic.gz` (SD card)

**Build:** `kas build kas/build-configs/release/rockchip-orangepi-5b-scarthgap.yaml` — see the
[build config table](/meta-pantavisor/overview/build-system#build-configs).

## Hardware overview

The Orange Pi 5B is a Rockchip **RK3588S** SBC (4×Cortex-A76 + 4×Cortex-A55)
with on-board eMMC and Wi-Fi/Bluetooth. The BSP comes from
JeffyCN/meta-rockchip (`kas/platforms/rockchip.yaml`).

Two USB-visible connectors matter for flashing:

| Connector | Use |
|---|---|
| USB-C | Power **and** the USB OTG port `rkdeveloptool` talks to |
| Maskrom button | Small button next to the USB-C / headphone jack; hold it to force USB Maskrom mode |

## SD card boot

`pantavisor-starter-orangepi-5b*.wic.gz` boots straight from a microSD card
with no eMMC changes. Write it per [SD Card](../sdcard.md) and insert it; the
RK3588S boot ROM tries SD before eMMC. Good for evaluation without touching
eMMC.

## rkdeveloptool (USB flash to eMMC)

### 1. Enter Maskrom mode

1. Power the board off; remove any bootable microSD card.
2. Hold the **Maskrom** button.
3. Plug the USB-C cable into your host.
4. Release the button after ~2 s.

### 2. Flash

Using the self-contained bundle (recommended — no `rkdeveloptool` install needed):

```bash
tar xzf pv-flash-bundle-orangepi-5b.tar.gz
cd pv-flash-bundle-orangepi-5b
./flash.sh
```

`flash.sh` waits for the Maskrom device, sends `loader.bin` to SRAM, writes the
whole `.wic` from sector 0 (GPT + idbloader + U-Boot + rootfs), and reboots.
See [Flashing Rockchip devices](../rockchip.md) for prerequisites
(`libusb-1.0`, udev rule) and troubleshooting.

### 3. Boot

The board reboots from eMMC automatically after `rkdeveloptool rd`. Remove the
USB-C cable and re-attach power if it was only USB-powered.

## NPU (RKNN)

The RKNN runtime (`librknnrt`) has to match the kernel's `rknpu` driver, so the
BSP ships it as the `rknpu`
[driver volume](../../../../pantavisor/reference/pantavisor-state-format-v2.md#driver-volumes)
(`bsp/driver-rknpu.squashfs`, from `rknpu-runtime` in `recipes-bsp/rknpu/`).
Pantavisor bind-mounts it read-only at `/usr/local/rknpu` in every container
that lists the `rknpu` driver:

```
/usr/local/rknpu/
├── lib/librknnrt.so
├── include/                       rknn_api.h, rknn_custom_op.h, rknn_matmul_api.h
└── share/rknpu/runtime-version    2.5.0
```

The runtime is under Rockchip's RKNN SDK license, so the Orange Pi 5B
configurations set `LICENSE_FLAGS_ACCEPTED += "rknn-sdk"`. A build without it
fails on `rknpu-runtime`.

A container that uses the NPU needs:

1. `"PV_DRIVERS_REQUIRED": ["rknpu"]` in its args, which mounts the volume.
   `rknpu` is built into the kernel, so there is no module to load.
2. A glibc userspace: `librknnrt` does not run on musl.
3. `/usr/local/rknpu/lib` on `LD_LIBRARY_PATH`, or in an `ld.so.conf.d` entry.
4. Access to the NPU's DRM render node, normally `/dev/dri/renderD129`
   (`/dev/dri/card0` and `renderD128` are the display).
5. RKNN models converted with an rknn-toolkit2 release no newer than the
   runtime in the volume.

From inside a running container, check that it got the volume:

```bash
grep /usr/local/rknpu /proc/mounts
cat /usr/local/rknpu/share/rknpu/runtime-version
```

### The `pv-rknn-probe` container

`pv-rknn-probe` is an NPU check built as such an application container
(`recipes-containers/rknpu/`). At start it runs `rknn-probe`, which loads
`librknnrt` from the volume, prints the runtime and driver versions, and
classifies a test image with the RK3588 MobileNet v1 model from rknn-toolkit2's
examples. It then stays up, so the container can be entered to run it again.

The machine builds with musl, so the container is built in the `pv-glibc`
multiconfig, which `kas/with-glibc-containers.yaml` enables:

```bash
./kas-container build \
    kas/build-configs/release/rockchip-orangepi-5b-scarthgap.yaml:kas/with-glibc-containers.yaml \
    --target mc:pv-glibc:pv-rknn-probe
```

The export is
`build/tmp-scarthgap-pv-glibc/deploy/images/orangepi-5b/pv-rknn-probe.pvrexport.tgz`;
install it on the device with `pvr`. Read the result in the container's log,
from the `pvr-sdk` container:

```bash
cat /storage/logs/current/pv-rknn-probe/lxc/console.log
```

A working NPU classifies the test image, a dog, as a Shih-Tzu. Class names
come from the model's `labels.txt`, where class 0 is background:

```
runtime 2.5.0 (74ea630ce8@2026-09-30T09:41:17), driver 0.9.6
input 0: input [1,224,224,3] NHWC INT8
output 0: MobilenetV1/Predictions/Reshape_1 [1,1001] UNDEFINED FP16
top 5:
   156 0.8848 Shih-Tzu
   155 0.0540 Pekinese, Pekingese, Peke
   205 0.0037 Lhasa, Lhasa apso
   284 0.0030 Persian cat
   285 0.0002 Siamese cat, Siamese
pv-rknn-probe: NPU ready
```

If it prints
`no driver volume at /usr/local/rknpu`, the BSP was built without
`PV_BSP_DRIVER_VOLUMES` or its Pantavisor predates driver volumes.

## Notes

- Keep no bootable microSD card inserted while flashing — `rkdeveloptool wl 0`
  writes to the first storage the loader enumerates, which should be eMMC but
  can be the SD card if one is present.
- The build produces `.wic.gz` + `.wic.bmap`; only the `.wic.gz` is used by
  `flash.sh`.
- Boards flashed before try-boot rollback worked on this machine must be
  reflashed with the whole image to get it. Do not write only a newer
  `uboot.img`: its ext4 writer would then write to a rootfs formatted with
  `metadata_csum`, and leave bad checksums on `/storage`.
