
# you dont need to use this distro, but remember to set these
DISTRO_FEATURES += "pantavisor-appengine"
PANTAVISOR_FEATURES:append = " appengine"
PANTAVISOR_FEATURES:append = " pv-manifest-audit"
PANTAVISOR_FEATURES:remove = "autogrow"

PREFERRED_VERSION_mbedtls = "2.28.%"

PANTAVISOR_MACHINE_FIRMWARE ?= ""
PANTAVISOR_MACHINE_KERNEL_MODULES ?= ""



# util-linux only recommends these two; use busybox nsenter (it has --caps,
# which pventer needs to enter a container with its capabilities) and unshare
BAD_RECOMMENDATIONS += "util-linux-nsenter util-linux-unshare"
