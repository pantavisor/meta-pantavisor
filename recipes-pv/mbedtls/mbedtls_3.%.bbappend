FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

SRC_URI += "file://pv-mbedtls-config.h"

# Install our own complete config over the stock one (target only).
# Only for 3.6; other 3.x versions (kirkstone has 3.5.2) keep the stock config.
do_configure:prepend:class-target() {
	case "${PV}" in
	3.6.*)
		install -m 0644 ${WORKDIR}/pv-mbedtls-config.h ${S}/include/mbedtls/mbedtls_config.h
		;;
	esac
}
