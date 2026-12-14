SUMMARY = "Pantavisor unified kernel image (UKI)"
DESCRIPTION = "Bundles the kernel, the pantavisor initramfs and the kernel \
command line into one EFI binary that the firmware boots directly \
(pantavisor's uefi-ab bootloader type), builds the rescue UKI for the \
removable-media path, and deploys the factory pv_rev file for the first ESP."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

require conf/image-uefi.conf
inherit deploy python3native

SRC_URI = "file://pv-rev-0"
S = "${WORKDIR}"

INHIBIT_DEFAULT_DEPS = "1"
DEPENDS = " \
	systemd-boot-native \
	python3-pefile-native \
"
PACKAGE_ARCH = "${MACHINE_ARCH}"

INITRAMFS_IMAGE ?= "pantavisor-initramfs"
INITRAMFS_IMAGE_NAME ?= "${INITRAMFS_IMAGE}-${MACHINE}"
INITRAMFS_MULTICONFIG ?= ""
INITRAMFS_DEPLOY_DIR_IMAGE = '${@oe.utils.conditional("INITRAMFS_MULTICONFIG", "", "${DEPLOY_DIR_IMAGE}", "${TOPDIR}/tmp-${DISTRO_CODENAME}-${INITRAMFS_MULTICONFIG}/deploy/images/${MACHINE}", d)}'

# The same image serves every revision: the uefi-ab backend reads the booted
# revision from the pv_rev file on the ESP it booted from, so the cmdline
# carries no pv_rev (pantavisor's fallback is revision 0).
PV_UKI_CMDLINE ?= " \
	panic=2 \
	root=/dev/ram \
	rootfstype=ramfs \
	rdinit=/usr/bin/pantavisor \
	pv_quickboot \
"
PV_UKI_CMDLINE_MACHINE ??= ""
PV_BOOT_OEMARGS ??= ""
# The rescue UKI is the same image with this added to the cmdline. It goes to
# EFI/BOOT/BOOT<arch>.EFI on both ESPs and is never rewritten by pantavisor.
PV_UKI_RESCUE_CMDLINE ?= "pv_efiab_rescue"

# systemd-boot only for its deployed linux${EFI_ARCH}.efi.stub (systemd-stub);
# the boot manager itself is not installed.
do_compile[depends] += " \
	virtual/kernel:do_deploy \
	systemd-boot:do_deploy \
	${@oe.utils.conditional('INITRAMFS_MULTICONFIG', '', '${INITRAMFS_IMAGE}:do_image_complete', '', d)} \
"
do_compile[mcdepends] += "${@oe.utils.conditional('INITRAMFS_MULTICONFIG', '', '', 'mc::${INITRAMFS_MULTICONFIG}:${INITRAMFS_IMAGE}:do_image_complete', d)}"
do_compile[vardeps] += " \
	PV_UKI_CMDLINE \
	PV_UKI_CMDLINE_MACHINE \
	PV_BOOT_OEMARGS \
	PV_UKI_RESCUE_CMDLINE \
	DISTRO_VERSION \
"

do_compile() {
	# Without --os-release ukify embeds the build host's /etc/os-release.
	cat > ${B}/os-release <<EOF
NAME="Pantavisor"
ID=pantavisor
VERSION_ID="${DISTRO_VERSION}"
PRETTY_NAME="Pantavisor ${DISTRO_VERSION}"
EOF
	cmdline="${@' '.join(d.expand('${PV_UKI_CMDLINE} ${PV_UKI_CMDLINE_MACHINE} ${PV_BOOT_OEMARGS}').split())}"
	for uki in pv-linux pv-linux-rescue; do
		extra=""
		[ "$uki" = pv-linux-rescue ] && extra=" ${PV_UKI_RESCUE_CMDLINE}"
		nativepython3 ${STAGING_BINDIR_NATIVE}/ukify build \
			--linux=${DEPLOY_DIR_IMAGE}/${KERNEL_IMAGETYPE} \
			--initrd=${INITRAMFS_DEPLOY_DIR_IMAGE}/${INITRAMFS_IMAGE_NAME}.cpio.gz \
			--stub=${DEPLOY_DIR_IMAGE}/linux${EFI_ARCH}.efi.stub \
			--os-release=@${B}/os-release \
			--cmdline="$cmdline$extra" \
			--output=${B}/$uki.efi
	done
}

do_install[noexec] = "1"

do_deploy() {
	install -m 0644 ${B}/pv-linux.efi ${DEPLOYDIR}/pv-linux.efi
	install -m 0644 ${B}/pv-linux-rescue.efi ${DEPLOYDIR}/pv-linux-rescue.efi
	install -m 0644 ${WORKDIR}/pv-rev-0 ${DEPLOYDIR}/pv-rev-0
}
addtask deploy after do_compile before do_build
