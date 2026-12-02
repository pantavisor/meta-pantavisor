SUMMARY = "Example REST Service Consumer Container"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

inherit core-image container-pvrexport

IMAGE_BASENAME = "pv-example-rest-client"

# Place xconnect example client/server in the app group so they are
# lifecycle-controllable (container restart policy, stop/start via API).
PVR_APP_ADD_GROUP = "app"
PVRIMAGE_AUTO_MDEV = "0"

RDEPENDS:${PN} += "curl"

IMAGE_INSTALL += "curl busybox"

do_fetch[noexec] = "0"
do_unpack[noexec] = "0"

SRC_URI += "file://pv-rest-client.sh \
            file://${PN}.args.json"

install_scripts() {
    install -d ${IMAGE_ROOTFS}${bindir}
    install -m 0755 ${WORKDIR}/pv-rest-client.sh ${IMAGE_ROOTFS}${bindir}/pv-rest-client

    # Raw bytes the xconnect rest test sends with curl: pventer splits its
    # arguments on spaces, so they are read from files instead.
    install -d ${IMAGE_ROOTFS}${datadir}/pv-rest-client
    printf 'GET /info HTTP/1.1\r\nHost: localhost\r\nX-PV-Client: forged\r\n\r\n' > ${IMAGE_ROOTFS}${datadir}/pv-rest-client/forged-request
    printf 'Transfer-Encoding : chunked\r\n' > ${IMAGE_ROOTFS}${datadir}/pv-rest-client/blank-before-colon
}

ROOTFS_POSTPROCESS_COMMAND += "install_scripts; "

PVR_APP_ADD_EXTRA_ARGS += "--config=Entrypoint=/usr/bin/pv-rest-client"
