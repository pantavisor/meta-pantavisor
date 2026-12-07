SUMMARY = "RKNN NPU check: one MobileNet v1 inference through librknnrt"
DESCRIPTION = "rknn-probe dlopen()s librknnrt from the BSP's rknpu driver \
volume, prints the runtime and driver versions and classifies a test image \
on the NPU. Ships the RK3588 model and image from rknn-toolkit2's examples."
HOMEPAGE = "https://github.com/airockchip/rknn-toolkit2"

# rknn-probe.c is MIT; the model, test image and rknn_api.h are Rockchip's.
LICENSE = "MIT & RKNN-SDK"
NO_GENERIC_LICENSE[RKNN-SDK] = "rknn-toolkit2-${PV}-LICENSE"
LIC_FILES_CHKSUM = " \
	file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302 \
	file://rknn-toolkit2-${PV}-LICENSE;md5=de9639f691adad4a331d323b41a41dba \
"
LICENSE_FLAGS = "rknn-sdk"

# Same release as rknpu-runtime: the model must not be newer than the runtime.
RKNN_TAG_REV = "2c723177a94fac65cbc036d722907ddbc91980cf"
RKNN_RAW = "https://raw.githubusercontent.com/airockchip/rknn-toolkit2/${RKNN_TAG_REV}"
RKNN_TEST = "${RKNN_RAW}/rknpu2/examples/rknn_common_test/model"
# The class names of the TFLite model the RK3588 one was converted from.
RKNN_LABELS = "${RKNN_RAW}/rknn-toolkit2/examples/tflite/mobilenet_v1/labels.txt"

SRC_URI = " \
	file://rknn-probe.c \
	${RKNN_RAW}/rknpu2/runtime/Linux/librknn_api/include/rknn_api.h;name=api;downloadfilename=rknn-toolkit2-${PV}-rknn_api.h \
	${RKNN_TEST}/RK3588/mobilenet_v1.rknn;name=model;downloadfilename=rknn-toolkit2-${PV}-rk3588-mobilenet_v1.rknn \
	${RKNN_TEST}/dog_224x224.jpg;name=image;downloadfilename=rknn-toolkit2-${PV}-dog_224x224.jpg \
	${RKNN_LABELS};name=labels;downloadfilename=rknn-toolkit2-${PV}-mobilenet_v1-labels.txt \
	${RKNN_RAW}/LICENSE;name=license;downloadfilename=rknn-toolkit2-${PV}-LICENSE \
"
SRC_URI[api.sha256sum] = "2d4160cd868efd7b83a72587e411c16d6972da5876e067bd73665cea778ce666"
SRC_URI[model.sha256sum] = "381dae3b7038a98b10f6ec9dcdbb094a49247341856fb294e692ef518218fcfb"
SRC_URI[image.sha256sum] = "c350299c6283d5f62fecf1f845b6b3be9aafec8dff528ca09a129990f0a584b0"
SRC_URI[labels.sha256sum] = "1e3ce2539ea02a81eac8ddc06bb7bfbbc7dfbd1e4e092672284410e8fd73ae57"
SRC_URI[license.sha256sum] = "d005b4a9a787ac1023fc7d353d9f263047e892b4edb9207303915e4a29b93c8e"

S = "${WORKDIR}"

COMPATIBLE_HOST = "aarch64.*-linux"

# librknnrt is a glibc binary; on musl rknn-probe could not load it.
python () {
    if d.getVar('TCLIBC') != 'glibc':
        raise bb.parse.SkipRecipe("librknnrt needs glibc: build mc:pv-glibc:%s" % d.getVar('PN'))
}

inherit python3native

# Pillow decodes the JPEG at build time, so the probe only reads raw RGB.
DEPENDS += "python3-pillow-native"

do_compile() {
	install -d ${B}/include
	cp -f ${S}/rknn-toolkit2-${PV}-rknn_api.h ${B}/include/rknn_api.h
	${CC} ${CFLAGS} ${LDFLAGS} -I${B}/include -o ${B}/rknn-probe ${S}/rknn-probe.c -ldl -lm
	nativepython3 -c "import sys; from PIL import Image; \
open(sys.argv[2], 'wb').write(Image.open(sys.argv[1]).convert('RGB').tobytes())" \
		${S}/rknn-toolkit2-${PV}-dog_224x224.jpg ${B}/dog_224x224.rgb
}

# librknnrt is dlopen()ed from the BSP's rknpu volume, so its own shared library
# needs are invisible to shlibdeps: libc, libm, libdl and libpthread come with
# glibc, but these two must be listed.
RDEPENDS:${PN} += " \
	libgcc \
	libstdc++ \
"

do_install() {
	install -d ${D}${bindir} ${D}${datadir}/rknn-probe
	install -m 0755 ${B}/rknn-probe ${D}${bindir}/rknn-probe
	install -m 0644 ${S}/rknn-toolkit2-${PV}-rk3588-mobilenet_v1.rknn \
		${D}${datadir}/rknn-probe/mobilenet_v1.rknn
	install -m 0644 ${B}/dog_224x224.rgb ${D}${datadir}/rknn-probe/dog_224x224.rgb
	install -m 0644 ${S}/rknn-toolkit2-${PV}-mobilenet_v1-labels.txt \
		${D}${datadir}/rknn-probe/labels.txt
}
