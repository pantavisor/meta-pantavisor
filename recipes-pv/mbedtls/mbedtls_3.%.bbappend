FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

SRC_URI += "file://pv-mbedtls-config.h"

# Install our own complete config over the stock one (target only).
# Only for 3.6; other 3.x versions (kirkstone has 3.5.2) keep the stock config.
# Done after do_patch so nothing is written at configure time.
do_patch:append:class-target() {
    import shutil
    if d.getVar('PV').startswith('3.6.'):
        shutil.copy(d.expand('${WORKDIR}/pv-mbedtls-config.h'),
                    d.expand('${S}/include/mbedtls/mbedtls_config.h'))
}
