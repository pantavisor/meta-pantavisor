FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

S = "${WORKDIR}/git"

require busybox.inc

DEPENDS:append = "\
	       libcap \
"

REPENDS:append = "\
	       libcap \
"

SRC_URI = " \
	git://github.com/pantavisor/busybox-pv;protocol=https;branch=pv/1_38_stable \
	file://defconfig \
	file://trim.cfg \
	file://pantavisor.cfg \
	file://new-applets-off.cfg \
	file://debug.patch \
"
# the appengine rootfs and test containers need the applets poky's busybox has
SRC_URI:append:panta-appengine = " file://appengine.cfg"

SRC_URI += " ${@bb.utils.contains('PANTAVISOR_FEATURES', 'bootchartd', 'file://0001-bootchartd_on_smm.patch', '', d)}"
SRC_URI += " ${@bb.utils.contains('PANTAVISOR_FEATURES', 'bootchartd', 'file://enable_bootchartd.cfg', '', d)}"

SRCREV = "985ffcda23e2e754e9ef1419dd82e16a7e9fcd86"

