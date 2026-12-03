SUMMARY = "Rockchip RKNN runtime, shipped as the BSP's drivers-rknpu volume"
DESCRIPTION = "librknnrt from rknn-toolkit2 with an rknpu.json CDI spec. \
Pantavisor gives containers that list the rknpu driver the library at \
/usr/lib/librknnrt.so and the NPU's render node, so the runtime is updated \
with the kernel's rknpu driver instead of being carried by each container."
HOMEPAGE = "https://github.com/airockchip/rknn-toolkit2"

# Proprietary; accept with LICENSE_FLAGS_ACCEPTED += "rknn-sdk".
LICENSE = "RKNN-SDK"
NO_GENERIC_LICENSE[RKNN-SDK] = "rknn-toolkit2-${PV}-LICENSE"
LIC_FILES_CHKSUM = "file://rknn-toolkit2-${PV}-LICENSE;md5=de9639f691adad4a331d323b41a41dba"
LICENSE_FLAGS = "rknn-sdk"

# Raw files rather than a git fetch: the repository is several GB of toolkit
# wheels and examples this recipe doesn't use.
RKNN_TAG_REV = "2c723177a94fac65cbc036d722907ddbc91980cf"
RKNN_RAW = "https://raw.githubusercontent.com/airockchip/rknn-toolkit2/${RKNN_TAG_REV}"
RKNN_API = "${RKNN_RAW}/rknpu2/runtime/Linux/librknn_api"

SRC_URI = " \
	${RKNN_API}/aarch64/librknnrt.so;name=lib;downloadfilename=rknn-toolkit2-${PV}-librknnrt.so \
	file://rknpu.json \
	${RKNN_RAW}/LICENSE;name=license;downloadfilename=rknn-toolkit2-${PV}-LICENSE \
"
SRC_URI[lib.sha256sum] = "4b6cc575bedf8952b13db4b1190fa3b3d2ac213f00be774ff6ccd19d651970c0"
SRC_URI[license.sha256sum] = "d005b4a9a787ac1023fc7d353d9f263047e892b4edb9207303915e4a29b93c8e"

S = "${WORKDIR}"

COMPATIBLE_HOST = "aarch64.*-linux"

# librknnrt is a glibc binary, loaded only inside containers through the
# BSP volume: packaging it would fail shlib resolution on musl machines.
inherit deploy nopackages

do_configure[noexec] = "1"
do_compile[noexec] = "1"

do_deploy() {
	vol=${WORKDIR}/bsp-volume
	rm -rf $vol
	install -d $vol/usr/lib
	install -m 0755 ${S}/rknn-toolkit2-${PV}-librknnrt.so $vol/usr/lib/librknnrt.so
	install -m 0644 ${WORKDIR}/rknpu.json $vol/rknpu.json
	tar -C $vol --owner=0 --group=0 --numeric-owner \
		-cf ${DEPLOYDIR}/pv-bsp-volume-drivers-rknpu.tar .
}
addtask deploy after do_install before do_build
