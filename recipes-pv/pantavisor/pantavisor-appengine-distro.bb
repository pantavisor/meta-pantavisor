ARCHIVE_DEPLOY_NAME = "Custom tarball from deploy artifacts and SRC_URI files"
DESCRIPTION = "Creates a tarball containing files from DEPLOY_IMAGE_DIR and SRC_URI"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

inherit nopackages

ALLOW_EMPTY:${PN} = "1"

PV_APPENGINE_CONTAINERS ?= "pantavisor-appengine pantavisor-appengine-netsim pantavisor-appengine-tester"

PVTEST_TARGET_TYPE ?= "appengine"

PV_PVTEST_CONTAINERS ?= "pv-example-app pv-example-norole pv-example-ready pv-example-ready-timeout pv-example-mgmt pv-example-cgroup-dual pv-example-cgroup-v2 pv-example-cgroup-v1 pv-example-verity"
PV_PVTEST_CONTAINERS_XCONNECT ?= "pv-example-system-dbus-server pv-example-system-dbus-server-collision pv-example-system-dbus-client pv-example-system-dbus-client-denied pv-avahi pv-avahi-browse pv-example-rest-server pv-example-rest-client pv-example-rest-server-class pv-example-tcp-server pv-example-tcp-client"
PV_PVTEST_CONTAINERS_ALL = "${PV_PVTEST_CONTAINERS} ${@bb.utils.contains('PANTAVISOR_FEATURES', 'xconnect-dbus-systembus', d.getVar('PV_PVTEST_CONTAINERS_XCONNECT'), '', d)}"

do_create_tarball[depends] = "${@' '.join(['%s:do_image_complete' % x for x in d.getVar('PV_APPENGINE_CONTAINERS').split()])}"
do_create_tarball[depends] += "${@' '.join(['%s:do_image_complete' % x for x in d.getVar('PV_PVTEST_CONTAINERS_ALL').split()])}"
do_create_tarball[depends] += "pantavisor:do_deploy pvr:do_deploy pantavisor-bsp:do_appengine_release"

DEPLOY_FILES ?= "${@' '.join(['%s-docker.tar' % x for x in d.getVar('PV_APPENGINE_CONTAINERS').split()])}"

# The host half of pvtest, staged by pantavisor:do_deploy out of the pantavisor
# source tree. WORKDIR_FILES land flat at the tarball root; PVTEST_HOST_FILES
# land under another name or path (see below).
PVTEST_HOST_DIR = "${DEPLOY_DIR_IMAGE}/pvtest/host"

WORKDIR_FILES ?= "test.docker.sh test.native.sh run.docker.sh pv-appengine-boot device.txt"

PVTEST_HOST_FILES ?= "docker-README.md workspace-README.md native-README.md host-common host-docker templates/run.docker.json"

BUILD_SUFFIX ?= "${@'-' + d.getVar('DISTRO_VERSION') if d.getVar('DISTRO_VERSION') else ''}"

TARBALL_NAME ?= "${PN}-${MACHINE}${BUILD_SUFFIX}-${DATETIME}.tar.gz"
TARBALL_NAME[vardepsexclude] = "DATETIME"
TARBALL_LINK_NAME ?= "${PN}-${MACHINE}${BUILD_SUFFIX}.tar.gz"

# Slim companion holding only the scripts and suites, for a host that runs the
# tester natively against a real device instead of in a container.
SCRIPTS_TARBALL_NAME ?= "pantavisor-pvtest-scripts-${MACHINE}${BUILD_SUFFIX}-${DATETIME}.tar.gz"
SCRIPTS_TARBALL_NAME[vardepsexclude] = "DATETIME"
SCRIPTS_TARBALL_LINK_NAME ?= "pantavisor-pvtest-scripts-${MACHINE}${BUILD_SUFFIX}.tar.gz"

do_create_tarball() {
    echo "Creating tarball: ${WORKDIR}/${TARBALL_NAME}"
    echo "Deploy dir: ${DEPLOY_DIR_IMAGE}"
    echo "Work dir: ${WORKDIR}"
    
    # Create temporary staging directory
    STAGING_DIR="${WORKDIR}/tarball_staging"
    rm -rvf "${STAGING_DIR}"
    mkdir -p "${STAGING_DIR}/"
    
    # Add files from DEPLOY_DIR_IMAGE
    if [ -n "${DEPLOY_FILES}" ]; then
        mkdir -p "${STAGING_DIR}/images"
        for pattern in ${DEPLOY_FILES}; do
            found_files=""
            for file in ${DEPLOY_DIR_IMAGE}/${pattern}; do
                if [ -e "$file" ]; then
                    found_files="yes"
                    basename_file=$(basename "$file")
                    echo "Adding deploy file: $file as images/$basename_file"
                    cp -v "$file" "${STAGING_DIR}/images/"
                fi
            done
            if [ -z "$found_files" ]; then
                bbwarn "No deploy files found matching pattern: $pattern"
            fi
        done
    fi

    # Add the host scripts staged by pantavisor:do_deploy. A missing one means a
    # broken deploy, not a stale SRC_URI, so it is fatal rather than a warning.
    for filename in ${WORKDIR_FILES} ${PVTEST_HOST_FILES}; do
        if [ ! -e "${PVTEST_HOST_DIR}/$filename" ]; then
            bbfatal "pvtest host file not deployed: $filename (expected ${PVTEST_HOST_DIR}/$filename from pantavisor:do_deploy)"
        fi
    done

    for filename in ${WORKDIR_FILES}; do
        echo "Adding pvtest host file: $filename"
        cp -v "${PVTEST_HOST_DIR}/$filename" "${STAGING_DIR}/"
        cp -v "${PVTEST_HOST_DIR}/$filename" "${DEPLOY_DIR_IMAGE}/"
    done
    chmod 0755 "${STAGING_DIR}/test.docker.sh" "${STAGING_DIR}/test.native.sh" "${STAGING_DIR}/run.docker.sh" "${STAGING_DIR}/pv-appengine-boot"

    install -m 0644 "${PVTEST_HOST_DIR}/docker-README.md"    "${STAGING_DIR}/README.md"
    install -m 0644 "${PVTEST_HOST_DIR}/workspace-README.md" "${STAGING_DIR}/workspace-README.md"
    install -D -m 0644 "${PVTEST_HOST_DIR}/host-common"      "${STAGING_DIR}/pvtest/host-common"
    install -D -m 0644 "${PVTEST_HOST_DIR}/host-docker"      "${STAGING_DIR}/pvtest/host-docker"
    install -D -m 0644 "${PVTEST_HOST_DIR}/templates/run.docker.json" "${STAGING_DIR}/templates/run.docker.json"

    # The tester half, for a run with no container runtime. Same three files the
    # tester image installs from the pantavisor-pvtest package.
    for f in pvtest-run utils common; do
        if [ -e "${DEPLOY_DIR_IMAGE}/pvtest/$f" ]; then
            install -m 0644 "${DEPLOY_DIR_IMAGE}/pvtest/$f" "${STAGING_DIR}/pvtest/$f"
        else
            bbfatal "pvtest runner script not deployed: $f (expected ${DEPLOY_DIR_IMAGE}/pvtest/$f from pantavisor:do_deploy)"
        fi
    done
    [ -e "${STAGING_DIR}/pvtest/pvtest-run" ] && chmod 0755 "${STAGING_DIR}/pvtest/pvtest-run"

    # Copy pvtests tree from deploy dir into staging: the local/ and remote/ suites
    if [ -e "${DEPLOY_DIR_IMAGE}/pvtests" ]; then
        cp -r "${DEPLOY_DIR_IMAGE}/pvtests/." "${STAGING_DIR}/"
    fi

    tgt_local="${STAGING_DIR}/targets/${PVTEST_TARGET_TYPE}/local"
    tgt_remote="${STAGING_DIR}/targets/${PVTEST_TARGET_TYPE}/remote"
    mkdir -p "$tgt_local" "$tgt_remote"

    for f in "${STAGING_DIR}/local/common/tarballs/"*.pvrexport.tgz; do
        [ -e "$f" ] && cp -v "$f" "$tgt_local/"
    done

    for name in ${PV_PVTEST_CONTAINERS_ALL}; do
        f="${DEPLOY_DIR_IMAGE}/${name}.pvrexport.tgz"
        if [ -e "$f" ]; then
            cp -v "$f" "$tgt_local/"
        else
            bbwarn "pvtest container export not found: $f"
        fi
    done

    # the release BSP, carrying the App Engine rootfs, for the BSP update tests
    bsp="${DEPLOY_DIR_IMAGE}/pantavisor-bsp-${MACHINE}.pvrexport.tgz"
    if [ -e "$bsp" ]; then
        cp -vL "$bsp" "$tgt_local/pantavisor-bsp.pvrexport.tgz"
    else
        bbfatal "release BSP not found: $bsp"
    fi

    # remote/ only ever references pv-example-app
    cp -v "$tgt_local/pv-example-app.pvrexport.tgz" "$tgt_remote/"

    # Create the tarball
    cd "${STAGING_DIR}"
    tar -czvf "${WORKDIR}/${TARBALL_NAME}" .

    # Copy tarball to deploy directory for easy access
    cp -v "${WORKDIR}/${TARBALL_NAME}" "${DEPLOY_DIR_IMAGE}/"
    echo "Tarball available at: ${DEPLOY_DIR_IMAGE}/${TARBALL_NAME}"

    # Create stable symlink
    cd "${DEPLOY_DIR_IMAGE}"
    rm -f "${TARBALL_LINK_NAME}"
    ln -s "${TARBALL_NAME}" "${TARBALL_LINK_NAME}"
    echo "Stable symlink created: ${DEPLOY_DIR_IMAGE}/${TARBALL_LINK_NAME} -> ${TARBALL_NAME}"

    # Deploy unpacked directory so test.docker.sh can be run without extracting the tarball
    tarball_link="${TARBALL_LINK_NAME}"
    unpacked_name="${tarball_link%.tar.gz}"
    if [ -z "$unpacked_name" ]; then
        bbfatal "unpacked_name is empty; refusing to touch ${DEPLOY_DIR_IMAGE}"
    fi
    rm -rf "${DEPLOY_DIR_IMAGE}/${unpacked_name}"
    cp -r "${STAGING_DIR}/." "${DEPLOY_DIR_IMAGE}/${unpacked_name}/"
    echo "Unpacked directory available at: ${DEPLOY_DIR_IMAGE}/${unpacked_name}"

    # Slim companion tarball: the scripts and the suites, no container images.
    # targets/ is deliberately empty — a real device needs tarballs built for its
    # own MACHINE, installed with `./test.native.sh install-tarballs <target> ...`.
    SCRIPTS_STAGING="${WORKDIR}/scripts_staging"
    rm -rf "$SCRIPTS_STAGING"
    mkdir -p "$SCRIPTS_STAGING/targets"
    for item in pvtest local remote test.native.sh device.txt workspace-README.md; do
        if [ -e "${STAGING_DIR}/$item" ]; then
            cp -r "${STAGING_DIR}/$item" "$SCRIPTS_STAGING/"
        else
            bbfatal "scripts tarball: missing $item (expected in the staging tree)"
        fi
    done
    install -m 0644 "${PVTEST_HOST_DIR}/native-README.md" "$SCRIPTS_STAGING/README.md"

    # pvr is the one host dependency no distro packages. Ship the static build:
    # no ELF interpreter, so it runs on glibc and musl hosts of this MACHINE's
    # architecture alike. test.native.sh prefers a pvr on PATH and only falls
    # back to this one if it actually executes here.
    pvr_static="${DEPLOY_DIR_TOOLS}/pvr-static-${PACKAGE_ARCH}"
    if [ -e "$pvr_static" ]; then
        install -D -m 0755 "$pvr_static" "$SCRIPTS_STAGING/pvtest/bin/pvr"
    else
        bbfatal "no static pvr at $pvr_static (expected from pvr:do_deploy)"
    fi

    cd "$SCRIPTS_STAGING"
    tar -czf "${WORKDIR}/${SCRIPTS_TARBALL_NAME}" .
    cp -v "${WORKDIR}/${SCRIPTS_TARBALL_NAME}" "${DEPLOY_DIR_IMAGE}/"

    cd "${DEPLOY_DIR_IMAGE}"
    rm -f "${SCRIPTS_TARBALL_LINK_NAME}"
    ln -s "${SCRIPTS_TARBALL_NAME}" "${SCRIPTS_TARBALL_LINK_NAME}"
    echo "Scripts tarball available at: ${DEPLOY_DIR_IMAGE}/${SCRIPTS_TARBALL_NAME}"

    # Strip the suffix off a *shell* variable: "${SCRIPTS_TARBALL_LINK_NAME%.tar.gz}"
    # is not a bitbake key, so bitbake expands it to nothing and the rm below
    # would take out the whole deploy dir.
    scripts_link="${SCRIPTS_TARBALL_LINK_NAME}"
    scripts_unpacked="${scripts_link%.tar.gz}"
    if [ -z "$scripts_unpacked" ]; then
        bbfatal "scripts_unpacked is empty; refusing to touch ${DEPLOY_DIR_IMAGE}"
    fi
    rm -rf "${DEPLOY_DIR_IMAGE}/$scripts_unpacked"
    cp -r "$SCRIPTS_STAGING/." "${DEPLOY_DIR_IMAGE}/$scripts_unpacked/"
    echo "Unpacked scripts directory available at: ${DEPLOY_DIR_IMAGE}/$scripts_unpacked"

    # Clean up staging directories
    rm -rvf "${STAGING_DIR}"
    rm -rf "$SCRIPTS_STAGING"
}

addtask create_tarball after do_unpack before do_build
do_create_tarball[dirs] += "${WORKDIR}"
