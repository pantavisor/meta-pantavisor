
# you dont need to use this distro, but remember to set these
DISTRO_FEATURES += "pantavisor-appengine"
PANTAVISOR_FEATURES:append = " appengine"
PANTAVISOR_FEATURES:append = " pv-manifest-audit"
PANTAVISOR_FEATURES:remove = "autogrow"

require conf/distro/include/pv-mbedtls.inc

PANTAVISOR_MACHINE_FIRMWARE ?= ""
PANTAVISOR_MACHINE_KERNEL_MODULES ?= ""


