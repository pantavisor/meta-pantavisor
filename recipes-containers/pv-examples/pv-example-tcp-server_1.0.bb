SUMMARY = "Example provider on loopback TCP for xconnect"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

inherit core-image container-pvrexport

IMAGE_BASENAME = "pv-example-tcp-server"

PVR_APP_ADD_GROUP = "app"
PVRIMAGE_AUTO_MDEV = "0"

IMAGE_INSTALL += "python3-core python3-netserver python3-json python3-crypt busybox"

do_fetch[noexec] = "0"
do_unpack[noexec] = "0"

# The args.json leaves the container without a network but its loopback
SRC_URI += "file://pv-tcp-server.py \
            file://${PN}.args.json \
            file://${PN}.services.json"

install_scripts() {
    install -d ${IMAGE_ROOTFS}${bindir}
    install -m 0755 ${WORKDIR}/pv-tcp-server.py ${IMAGE_ROOTFS}${bindir}/pv-tcp-server
}

ROOTFS_POSTPROCESS_COMMAND += "install_scripts; "

PVR_APP_ADD_EXTRA_ARGS += "--config=Entrypoint=/usr/bin/pv-tcp-server"
