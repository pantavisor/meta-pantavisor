#
# This file was derived from the 'Hello World!' example recipe in the
# Yocto Project Development Manual.
#

DESCRIPTION = "Pantavisor Next Gen System Runtime"
SECTION = "base"
DEPENDS = "cmake libevent libthttp picohttpparser mbedtls zlib pkgconfig-native \
	${PV_LXC_RECIPE} \
	${@bb.utils.contains('PANTAVISOR_FEATURES', 'dm-crypt', 'libkcapi', '', d)} \
	"
RDEPENDS:${PN} += "${PV_LXC_RECIPE} \
	e2fsprogs-e2fsck \
	e2fsprogs-mke2fs \
	cryptsetup \
	libthttp-certs \
	netcat-openbsd \
	${@bb.utils.contains('PANTAVISOR_FEATURES', 'runc', 'runc-opencontainers', '', d)} \
	${@bb.utils.contains('PANTAVISOR_FEATURES', 'autogrow', 'gptfdisk e2fsprogs-resize2fs e2fsprogs-dumpe2fs', '', d)} \
	${@bb.utils.contains('PANTAVISOR_FEATURES', 'appengine', 'bash', '', d)} \
	"
RDEPENDS:${PN}:qemumips += "${PV_LXC_RECIPE} libthttp-certs "
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

FILESEXTRAPATHS:prepend := "${THISDIR}/${PN}_${PV}:"

S = "${WORKDIR}/git"

require recipes-pv/pantavisor/pantavisor.inc

SRC_URI = "${PANTAVISOR_URI};branch=${PANTAVISOR_BRANCH} \
           file://rev0json \
           "

SRCREV = "${PANTAVISOR_SRCREV}"

PE = "1"
PKGV = "${PV}+${GITPKGV}"

PACKAGES =+ "${PN}-hooks-mdev ${PN}-pvtx ${PN}-pvtx-static ${PN}-config ${PN}-pvtest ${PN}-pvcontrol ${PN}-pvcurl ${PN}-debug-hooks"

FILES:${PN} += " /usr/bin/pv-appengine"
FILES:${PN} += " /usr/lib"
FILES:${PN} += " /usr/share/pantavisor/skel/etc/pantavisor/defaults/groups.json"
FILES:${PN} += " /writable /volumes /exports /pv /etc/pantavisor /lib/ "
FILES:${PN} += " /init"

# pvtx packages
FILES:${PN}-pvtx += " ${bindir}/pvtx"
FILES:${PN}-pvtx += " ${libdir}/libpvtx.so.*"
RPROVIDES:${PN}-pvtx += "libpvtx.so"
RPROVIDES:${PN}-pvtx += "pvcontrol-pvtx"
RREPLACES:${PN}-pvtx += "pvcontrol-pvtx"
RCONFLICTS:${PN}-pvtx += "pvcontrol-pvtx"
FILES:${PN}-pvtx-static += " ${bindir}/pvtx-static"

FILES:${PN}-config += "/etc/pantavisor-appengine.config"
FILES:${PN}-config += "/etc/pantavisor.config"
FILES:${PN}-config += "/etc/pantavisor/"
FILES:${PN}-config += "/etc/resolv.conf"

# Per-key overrides of the shipped /etc/pantavisor.config, e.g.:
#   PANTAVISOR_CONFIG[PV_CONTROL_REMOTE] = "0"
PANTAVISOR_CONFIG ?= ""
# Mount dm: volumes through the dm-verity handler whenever the feature is on.
PANTAVISOR_CONFIG[PV_SECUREBOOT_HANDLERS] ?= "${@bb.utils.contains('PANTAVISOR_FEATURES', 'dm-verity', '1', '0', d)}"

python () {
    # pv-trust: the image's OEM name and signature mode, unless the
    # recipe's PANTAVISOR_CONFIG already sets them.
    for key in ('PV_OEM_NAME', 'PV_SECUREBOOT_MODE'):
        if d.getVar(key) and not d.getVarFlag('PANTAVISOR_CONFIG', key):
            d.setVarFlag('PANTAVISOR_CONFIG', key, d.getVar(key))
    # an explicit PANTAVISOR_CONFIG[PV_SYSTEM_CGROUP_VERSION] wins over the default
    flags = dict(d.getVarFlags('PANTAVISOR_CONFIG') or {})
    flags.setdefault('PV_SYSTEM_CGROUP_VERSION', d.getVar('PANTAVISOR_CGROUP_VERSION'))
    # devmode feature: allow devmode in /etc/pantavisor.config; an explicit
    # PANTAVISOR_CONFIG[PV_DEVMODE_ALLOWED] wins
    if bb.utils.contains('PANTAVISOR_FEATURES', 'devmode', True, False, d):
        flags.setdefault('PV_DEVMODE_ALLOWED', '1')
    overrides = []
    for key, val in sorted(flags.items()):
        overrides.append("%s=%s" % (key, d.expand(val)))
    d.setVar('PANTAVISOR_CONFIG_OVERRIDES', ' '.join(overrides))
}

FILES:${PN}-pvtest += "/usr/bin/pvtest-run"
FILES:${PN}-pvtest += "/usr/share/pantavisor/pvtest/utils"
FILES:${PN}-pvtest += "/usr/share/pantavisor/pvtest/common"
FILES:${PN}-pvtest += "/usr/share/pantavisor/pvtest/pvtx"

# pvcontrol and pvcurl packages (replace standalone recipes)
FILES:${PN}-pvcontrol += "${bindir}/pvcontrol"
RDEPENDS:${PN}-pvcontrol += "${PN}-pvcurl json-sh"
RPROVIDES:${PN}-pvcontrol += "pvcontrol"
RREPLACES:${PN}-pvcontrol += "pvcontrol"
RCONFLICTS:${PN}-pvcontrol += "pvcontrol"

# mdev LXC mount hook — split out so BSPs that don't use per-container
# mdev rules can drop it (PANTAVISOR_FEATURES:remove = "container-mdev") to
# avoid the fork-exec cost of running the hook on every container start.
FILES:${PN}-hooks-mdev = "${libdir}/pantavisor/pv/hooks_lxc-mount.d/mdev.sh"

FILES:${PN}-pvcurl += "${bindir}/pvcurl"
RDEPENDS:${PN}-pvcurl += "netcat-openbsd"
RPROVIDES:${PN}-pvcurl += "pvcurl"
RREPLACES:${PN}-pvcurl += "pvcurl"
RCONFLICTS:${PN}-pvcurl += "pvcurl"

FILES:${PN}-debug-hooks = "${libdir}/pantavisor/pv/hooks/system.d/00-hook-debug \
                           ${libdir}/pantavisor/pv/hooks/system.d/99-hook-debug \
                           ${libdir}/pantavisor/pv/hooks-debug-conf/"
RDEPENDS:${PN} += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'debug-hooks', '${PN}-debug-hooks', '', d)}"

inherit cmake gitpkgv pantacor-component-docs deploy pv-trust

# pv-trust: with PV_TRUST_DIR, the image's trust bundles are pantavisor's own
# with the files PV_TRUST_DIR has in their place.
PV_TRUST_BUILD_DIR = "${WORKDIR}/pvs-trust"
EXTRA_OECMAKE += "${@'-DPANTAVISOR_PVS_DIR=${PV_TRUST_BUILD_DIR}' if d.getVar('PV_TRUST_DIR') else ''}"
do_configure[prefuncs] += "pv_trust_check"
do_configure[vardeps] += "PV_TRUST_DIR PV_OEM_NAME PV_SECUREBOOT_MODE"
do_configure[file-checksums] += "${@' '.join('%s:True' % p for p in (pv_trust_bundle(d, n) for n in d.getVar('PV_TRUST_BUNDLES').split()) if p)}"

do_configure:prepend() {
	if [ -n "${PV_TRUST_DIR}" ]; then
		rm -rf "${PV_TRUST_BUILD_DIR}"
		mkdir -p "${PV_TRUST_BUILD_DIR}"
		cp "${S}"/pvs/trust/*.crt "${PV_TRUST_BUILD_DIR}/"
		for bundle in ${PV_TRUST_BUNDLES}; do
			if [ -f "${PV_TRUST_DIR}/$bundle" ]; then
				install -m 0644 "${PV_TRUST_DIR}/$bundle" "${PV_TRUST_BUILD_DIR}/$bundle"
			fi
		done
	fi
}

EXTRA_OECMAKE += "${@bb.utils.contains('DISTRO_FEATURES', 'usrmerge', '-DPANTAVISOR_USRMERGE=ON', '', d)}"
EXTRA_OECMAKE += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'debug', '-DPANTAVISOR_DEBUG=ON', '', d)}"
EXTRA_OECMAKE += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'dm-crypt', '-DPANTAVISOR_DM_CRYPT=ON -DPANTAVISOR_DCP_BLOB_CREATE=ON', '', d)}"
EXTRA_OECMAKE += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'dm-verity', '-DPANTAVISOR_DM_VERITY=ON', '', d)}"
EXTRA_OECMAKE += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'autogrow', '-DPANTAVISOR_E2FSGROW_ENABLE=ON', '-DPANTAVISOR_E2FSGROW_ENABLE=OFF', d)}"
EXTRA_OECMAKE += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'runc', '-DPANTAVISOR_RUNC_ENABLE=ON', '-DPANTAVISOR_RUNC_ENABLE=OFF', d)}"
EXTRA_OECMAKE += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'xconnect', '-DPANTAVISOR_XCONNECT=ON', '-DPANTAVISOR_XCONNECT=OFF', d)}"
EXTRA_OECMAKE += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'xconnect-dbus-systembus', '-DPANTAVISOR_XCONNECT_DBUS_SYSTEMBUS=ON', '-DPANTAVISOR_XCONNECT_DBUS_SYSTEMBUS=OFF', d)}"
EXTRA_OECMAKE += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'appengine', '-DPANTAVISOR_APPENGINE=ON', '-DPANTAVISOR_APPENGINE=OFF', d)}"
EXTRA_OECMAKE += '-DPANTAVISOR_DISTRO_NAME="${DISTRO_NAME}"'
EXTRA_OECMAKE += '-DPANTAVISOR_DISTRO_VERSION="${DISTRO_VERSION}"'
EXTRA_OECMAKE += '-DPANTAVISOR_PVTEST=ON'
EXTRA_OECMAKE += "-DPANTAVISOR_PVTX_STATIC=ON -DPANTAVISOR_PVTX=ON -DPANTAVISOR_RUNTIME=ON"
EXTRA_OECMAKE += "${@bb.utils.contains('PANTAVISOR_FEATURES', 'debug-hooks', '-DPANTAVISOR_DEBUG_HOOKS=ON', '-DPANTAVISOR_DEBUG_HOOKS=OFF', d)}"

OECMAKE_C_FLAGS += "-Wno-unused-result -ldl -Wno-error=implicit-function-declaration"

CMAKE_BINARY_DIR = "${S}"
do_install() {
	cmake_do_install
	# [ -f ../../lib/pv ] && ln -sf ../../lib/pv ${D}/usr/lib/pv
	echo "Yes"
}

# The whole pvtest framework lives in the pantavisor source tree under pvtest/.
# Everything pantavisor-appengine-distro needs to assemble the distro is staged
# here, so a devtool-modified pantavisor supplies its own suites and scripts.
#
# The source tree splits by where a file runs: pvtest/tester, pvtest/host,
# pvtest/shared and pvtest/suites. The tester half comes from ${D} rather than
# ${S} -- pvtest-run/utils/common are generated by CMake (PANTAVISOR_PVTEST=ON)
# from tester/ and shared/, and are the same three files the tester container
# gets from the pantavisor-pvtest package. The host half and the suites are
# plain files and come straight from ${S}.
PVTEST_HOST_SCRIPTS = "test.docker.sh test.native.sh run.docker.sh"
PVTEST_HOST_DATA = "host-common host-docker device.txt templates/run.docker.json docker-README.md workspace-README.md native-README.md"

do_deploy() {
	install -d ${DEPLOYDIR}/pvtest
	install -m 0755 ${D}${bindir}/pvtest-run ${DEPLOYDIR}/pvtest/
	install -m 0644 ${D}${datadir}/pantavisor/pvtest/utils ${DEPLOYDIR}/pvtest/
	install -m 0644 ${D}${datadir}/pantavisor/pvtest/common ${DEPLOYDIR}/pvtest/

	install -d ${DEPLOYDIR}/pvtest/host
	for f in ${PVTEST_HOST_SCRIPTS}; do
		install -m 0755 ${S}/pvtest/host/$f ${DEPLOYDIR}/pvtest/host/
	done
	# the App Engine bootloader, which the host scripts run
	install -m 0755 ${S}/appengine/pv-appengine-boot ${DEPLOYDIR}/pvtest/host/
	for f in ${PVTEST_HOST_DATA}; do
		install -D -m 0644 ${S}/pvtest/host/$f ${DEPLOYDIR}/pvtest/host/$f
	done

	# Suites, at the same DEPLOYDIR path the retired pantavisor-pvtests-{local,
	# remote} recipes used, so the distro recipe's copy is unchanged.
	install -d ${DEPLOYDIR}/pvtests
	cp -r ${S}/pvtest/suites/local ${S}/pvtest/suites/remote ${DEPLOYDIR}/pvtests/
}
addtask deploy after do_install before do_build

do_install:append() {
	if [ -d "${S}/test/pvtx" ]; then
		install -d "${D}${datadir}/pantavisor/pvtest/pvtx/resources"
		install -d "${D}${datadir}/pantavisor/pvtest/pvtx/expected"
		install -m 0755 "${S}/test/pvtx/pvtx.sh" \
			"${D}${datadir}/pantavisor/pvtest/pvtx/"
		for f in "${S}/test/pvtx/resources/"*.json; do
			[ -f "$f" ] && install -m 0644 "$f" \
				"${D}${datadir}/pantavisor/pvtest/pvtx/resources/" || true
		done
		for f in "${S}/test/pvtx/resources/"*.tar \
		          "${S}/test/pvtx/resources/"*.tgz; do
			[ -f "$f" ] && install -m 0644 "$f" \
				"${D}${datadir}/pantavisor/pvtest/pvtx/resources/" || true
		done
		for f in "${S}/test/pvtx/expected/"*.json; do
			[ -f "$f" ] && install -m 0644 "$f" \
				"${D}${datadir}/pantavisor/pvtest/pvtx/expected/" || true
		done
	fi
}

do_install:append() {
	cfg="${D}${sysconfdir}/pantavisor.config"
	if [ -f "$cfg" ]; then
		for kv in ${PANTAVISOR_CONFIG_OVERRIDES}; do
			key="${kv%%=*}"
			val="${kv#*=}"
			rkey="$(printf '%s' "$key" | sed 's/[.[\\*^$/]/\\&/g')"
			rval="$(printf '%s' "$val" | sed 's/[\\&|]/\\&/g')"
			if grep -q "^${rkey}=" "$cfg"; then
				sed -i "s|^${rkey}=.*|${key}=${rval}|" "$cfg"
			else
				echo "${key}=${val}" >> "$cfg"
			fi
		done
	fi
}
