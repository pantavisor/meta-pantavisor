SUMMARY = "RKNN NPU check container for the Orange Pi 5B"
DESCRIPTION = "Runs one inference on the NPU with rknn-probe, using the RKNN \
runtime the BSP's rknpu CDI spec mounts at /usr/lib/librknnrt.so, the way an \
NPU application container does."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

inherit core-image container-pvrexport

COMPATIBLE_MACHINE = "orangepi-5b"

python () {
    if d.getVar('TCLIBC') != 'glibc':
        raise bb.parse.SkipRecipe("librknnrt needs glibc: build mc:pv-glibc:%s" % d.getVar('PN'))
}

IMAGE_BASENAME = "pv-rknn-probe"
IMAGE_FSTYPES = "pvrexportit"
IMAGE_LINGUAS = ""

IMAGE_INSTALL += " \
	busybox \
	base-files \
	base-passwd \
	rknn-probe \
"

do_fetch[noexec] = "0"
do_unpack[noexec] = "0"

SRC_URI += " \
	file://pv-rknn-probe.sh \
	file://pv-rknn-probe.args.json \
"

install_entrypoint() {
	install -d ${IMAGE_ROOTFS}${bindir}
	install -m 0755 ${WORKDIR}/pv-rknn-probe.sh ${IMAGE_ROOTFS}${bindir}/pv-rknn-probe
}
ROOTFS_POSTPROCESS_COMMAND += "install_entrypoint; "

PVR_APP_ADD_EXTRA_ARGS += "--config=Entrypoint=/usr/bin/pv-rknn-probe"
