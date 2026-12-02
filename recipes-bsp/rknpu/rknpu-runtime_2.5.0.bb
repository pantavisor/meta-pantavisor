SUMMARY = "Rockchip RKNN runtime, shipped as the BSP's rknpu driver volume"
DESCRIPTION = "librknnrt and its headers from rknn-toolkit2, laid out for \
/usr/local/rknpu. Pantavisor bind-mounts the tree into containers that list \
the rknpu driver, so the runtime is updated with the kernel's rknpu driver \
instead of being carried by each container."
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
	${RKNN_API}/include/rknn_api.h;name=api;downloadfilename=rknn-toolkit2-${PV}-rknn_api.h \
	${RKNN_API}/include/rknn_custom_op.h;name=customop;downloadfilename=rknn-toolkit2-${PV}-rknn_custom_op.h \
	${RKNN_API}/include/rknn_matmul_api.h;name=matmul;downloadfilename=rknn-toolkit2-${PV}-rknn_matmul_api.h \
	${RKNN_RAW}/LICENSE;name=license;downloadfilename=rknn-toolkit2-${PV}-LICENSE \
"
SRC_URI[lib.sha256sum] = "4b6cc575bedf8952b13db4b1190fa3b3d2ac213f00be774ff6ccd19d651970c0"
SRC_URI[api.sha256sum] = "2d4160cd868efd7b83a72587e411c16d6972da5876e067bd73665cea778ce666"
SRC_URI[customop.sha256sum] = "af5983da0ca244ca31dc3162aa683322b0285531196c7a770f29cd2e3b8ccaa6"
SRC_URI[matmul.sha256sum] = "aaadd9a7118de30a06b222996b6731db77095d00f5931a7a98c83a67f14a4d42"
SRC_URI[license.sha256sum] = "d005b4a9a787ac1023fc7d353d9f263047e892b4edb9207303915e4a29b93c8e"

S = "${WORKDIR}"

COMPATIBLE_HOST = "aarch64.*-linux"

# librknnrt is a glibc binary, loaded only inside containers through the
# driver volume: packaging it would fail shlib resolution on musl machines.
inherit deploy nopackages

do_configure[noexec] = "1"
do_compile[noexec] = "1"

do_deploy() {
	vol=${WORKDIR}/driver-volume
	rm -rf $vol
	install -d $vol/lib $vol/include $vol/share/rknpu
	install -m 0755 ${S}/rknn-toolkit2-${PV}-librknnrt.so $vol/lib/librknnrt.so
	for h in rknn_api rknn_custom_op rknn_matmul_api; do
		install -m 0644 ${S}/rknn-toolkit2-${PV}-$h.h $vol/include/$h.h
	done
	echo ${PV} > $vol/share/rknpu/runtime-version
	tar -C $vol --owner=0 --group=0 --numeric-owner \
		-cf ${DEPLOYDIR}/pv-driver-volume-rknpu.tar .
}
addtask deploy after do_install before do_build
