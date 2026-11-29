SUMMARY = "Pantavisor vibe bench: a nearly empty container to fill in devmode"
DESCRIPTION = "Busybox and a start script. A coding tool puts files under /vibe \
in devmode; the container runs /vibe/start, so an app can be tried on the \
device without building a container."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

inherit image container-pvrexport

IMAGE_BASENAME = "pv-vibe-bench"

PVRIMAGE_AUTO_MDEV = "0"

IMAGE_FSTYPES = "pvrexportit"

# Same as pv-pvr-sdk: a container needs neither depmod nor the kernel.
KERNELDEPMODDEPEND = ""
KERNEL_DEPLOY_DEPEND = ""

# Busybox gives sh and httpd (with CGI); the layer trims nc and wget. No init system:
# /usr/bin/pv-vibe-bench-start is the entrypoint.
IMAGE_INSTALL = "busybox base-files base-passwd"
IMAGE_LINGUAS = ""

do_fetch[noexec] = "0"
do_unpack[noexec] = "0"

SRC_URI += "file://args.json \
            file://pv-vibe-bench-start.sh \
            file://README \
"

PVR_APP_ADD_GROUP = "app"

install_vibe() {
    install -d ${IMAGE_ROOTFS}${bindir}
    install -m 0755 ${WORKDIR}/pv-vibe-bench-start.sh ${IMAGE_ROOTFS}${bindir}/pv-vibe-bench-start
    install -d ${IMAGE_ROOTFS}/vibe
    install -m 0644 ${WORKDIR}/README ${IMAGE_ROOTFS}/vibe/README
}

ROOTFS_POSTPROCESS_COMMAND += "install_vibe; "

PVR_APP_ADD_EXTRA_ARGS += "--config=Entrypoint=/usr/bin/pv-vibe-bench-start"

PV_CONTAINER_AGENTS = "${PV_AGENTS_DIR_pantavisor}/containers/pv-vibe-bench.md"
