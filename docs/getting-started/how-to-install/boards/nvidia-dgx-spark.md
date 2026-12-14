# Flashing: NVIDIA DGX Spark

**Flash method:** write the disk image to the internal NVMe from a live USB Linux

**Image artifact:** `pantavisor-starter-dgx-spark.rootfs.wic` (+ `.wic.bmap`), about 1.1 GB

**Build:** `./kas-container build kas/build-configs/release/nvidia-dgx-spark-scarthgap.yaml` — see the
[build config table](../../../overview/build-system.md#build-configs).

:::warning Bring-up status
Not yet tested in QEMU or booted on hardware. Needs a Pantavisor with the
`uefi-ab` bootloader type.
Secure Boot must be disabled.
:::

## Hardware overview

The DGX Spark is built around the **NVIDIA GB10** (10x Cortex-X925 +
10x Cortex-A725, Blackwell iGPU, 128 GB unified LPDDR5X). Unlike other
Pantavisor boards it has no U-Boot and no device tree: AMI UEFI firmware
starts the OS from an NVMe ESP and describes the hardware with ACPI.

| Device | Driver | Notes |
|---|---|---|
| NVMe M.2 2242 | `nvme` (built in) | Holds both ESPs and `/storage` |
| RJ-45 10 GbE (RTL8127) | `r8127` (built in) | Only in NVIDIA's kernel; up without any container asking |
| ConnectX-7, 2x QSFP | `mlx5_core` (module) | Powered off at boot with no cable |
| Wi-Fi 7 (MT7925) | `mt7925e` (module, alias `wifi`) | Firmware in `firmware.squashfs` |
| Blackwell iGPU | `nvidia*` open modules 580.178.04 (alias `nvidia`) | GSP firmware in `firmware.squashfs` |
| HDMI | `simpledrm` from the UEFI framebuffer | Console on `tty0` |

The kernel is NVIDIA's `linux-nvidia` (the DGX OS kernel, recipe
`linux-nvidia-dgx`); mainline does not bring up USB or the Ethernet ports on
GB10 yet.

## Boot chain

```
UEFI firmware ─► Boot#### "Pantavisor A|B" ─► EFI/pantavisor/pv.efi (UKI) on esp_a|esp_b ─► pantavisor
```

There is no boot manager: the firmware starts the UKI itself. The UKI bundles
the kernel, the Pantavisor initramfs and the kernel command line. The BSP ships
it as `bsp/pantavisor.efi` (`"uki"` in `bsp/run.json`), so a revision updates the
kernel and Pantavisor together. The image's GPT has three partitions:

| # | Name | Contents |
|---|---|---|
| 1 | `esp_a` (vfat, 512 MB) | `EFI/BOOT/BOOTAA64.EFI` (rescue), `EFI/pantavisor/pv.efi`, `pv_rev` (`0` as flashed) |
| 2 | `esp_b` (vfat, 512 MB) | `EFI/BOOT/BOOTAA64.EFI` (rescue); `EFI/pantavisor/pv.efi` and `pv_rev` after the first update |
| 3 | `root` (ext4) | `/trails/0` and the rest of `/storage`; grown to fill the disk on first boot |

Pantavisor runs with `PV_BOOTLOADER_TYPE=uefi-ab`, set in
`conf/machine/dgx-spark.conf` together with
`PV_BOOTLOADER_A_PART_NAME=esp_a` and `PV_BOOTLOADER_B_PART_NAME=esp_b`:
- On boot it creates two `Boot####` entries per ESP if they are missing:
  `Pantavisor A`/`Pantavisor B` for `EFI/pantavisor/pv.efi`, and
  `Pantavisor rescue A`/`Pantavisor rescue B` for `EFI/BOOT/BOOTAA64.EFI`.
- An update copies the revision's UKI to the inactive ESP, writes the revision to
  its `pv_rev` and boots it once through `BootNext`.
- When the revision commits, its ESP moves to the front of `BootOrder`, and the
  revision is written to `/storage/boot/efiab.txt`.
- `EFI/BOOT/BOOTAA64.EFI` is a rescue UKI: the same kernel and initramfs with
  `pv_efiab_rescue` on the command line, built by `pv-uki` as
  `pv-linux-rescue.efi` and never rewritten by Pantavisor. The firmware boots it
  when it has no usable `Pantavisor` entry: on a freshly flashed disk, after
  the EFI variables are reset, or when both slots fail to load. Rescue starts
  no containers; it picks the committed revision (or the most recent one that
  booted) from `/storage`, copies its UKI back to an ESP and boots it as a try.
  The attempts it makes are kept in `/storage/boot/efiab-rescue.txt`; with no
  revision left it stops with an error on the console. See
  [uefi-ab](../../../../pantavisor/overview/bsp.md#uefi-ab).

A revision that fails therefore falls back to the ESP at the front of
`BootOrder`, which still holds the last good one. To see the entries and the
order, run this in the `pvr-sdk` container:

```bash
V=/sys/firmware/efi/efivars G=8be4df61-93ca-11d2-aa0d-00e098032b8c
for v in BootOrder BootNext; do      # Boot#### numbers, hex
    printf '%s: ' $v; tail -c +5 $V/$v-$G 2>/dev/null | od -An -tx2; echo
done
tail -c +5 $V/LoaderDevicePartUUID-4a67b082-0a4c-41cf-b6c7-440b29bb8c4f | tr -d '\0'; echo
```

`LoaderDevicePartUUID` is the PARTUUID of the ESP that booted, set by the UKI's
stub.

Besides the usual Pantavisor arguments, the command line carries what DGX OS
sets on GB10. Extend it per build with `PV_BOOT_OEMARGS`:

```
console=tty0 pci=pcie_bus_safe initcall_blacklist=tegra234_cbb_init,power_wrap_init kho=off
```

## GPU

The BSP carries NVIDIA's open GPU kernel modules and the GSP firmware they
boot the GPU with, both from driver release 580.178.04
(`recipes-kernel/nvidia-open/`). They load only when a container asks for the
`nvidia` alias in its `args.json`:

```json
"PV_DRIVERS_REQUIRED": ["nvidia"]
```

The CUDA userspace (`libcuda`, `libnvidia-ml`, `nvidia-smi`) is not in the
BSP. It is glibc-only, so it belongs in the GPU container, for example an
Ubuntu 24.04 arm64 image with NVIDIA's `580.178.04` packages pinned. It must be
the exact release of the kernel modules, so update the BSP and the GPU container
in the same revision. NGC CUDA images leave `libcuda` out, expecting
nvidia-container-toolkit to inject it; there is no such injection here.

`nvidia-peermem` is built but is an empty stub without MLNX OFED, so there is no
alias for it; GPUDirect RDMA with the ConnectX-7 uses DMA-BUF instead.

## Flash

Flashing erases DGX OS. Keep the
[DGX Spark recovery media](https://docs.nvidia.com/dgx/dgx-spark/system-recovery.html)
at hand to go back.

### 1. Disable Secure Boot

1. Connect an HDMI display and a USB keyboard directly to the Spark (no hub).
2. Power on and hold **Esc** or **Del** until the UEFI setup menu appears.
3. **Security → Secure Boot → Secure Boot: Disabled**, then **Save & Exit**.

### 2. Write the image

Boot any aarch64 live Linux from a USB stick (**Boot Override** on the
**Save & Exit** tab), copy the image to it and write it to the NVMe:

```bash
lsblk                       # find the internal NVMe, usually /dev/nvme0n1
sudo bmaptool copy pantavisor-starter-dgx-spark.rootfs.wic /dev/nvme0n1
```

Without `bmaptool`, `sudo dd if=pantavisor-starter-dgx-spark.rootfs.wic of=/dev/nvme0n1 bs=4M conv=fsync`
does the same, more slowly.

### 3. Boot

Remove the USB stick and reboot. On a freshly flashed disk there are no
`Pantavisor` boot entries yet, so the firmware boots the rescue UKI,
`EFI/BOOT/BOOTAA64.EFI`, from `esp_a`. Rescue creates the entries and reboots
into revision 0 on `esp_a`; the console shows
`efiab: rescue: booting revision 0 from slot A` before that reboot.
If the firmware boots something else, pick the NVMe under **Boot Override**.

## Notes

- There is no documented serial console; the console is the HDMI output.
  `console=tty0` is set explicitly: GB10 firmware can publish an ACPI SPCR
  table, and without a `console=` the kernel follows it to a UART instead of
  the screen.
- The kernel config is generated from NVIDIA's Ubuntu annotations with
  `scripts/annotations2config.py`; Pantavisor's changes on top of it are in
  `recipes-kernel/linux/linux-nvidia-dgx/dgx-spark.cfg`.
