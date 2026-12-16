DEPENDS:append = " pvr-native \
	squashfs-tools-native \
	jq-native \
	${@bb.utils.contains('PANTAVISOR_FEATURES', 'squash-lz4', 'lz4-native', '', d)} \
	${@oe.utils.conditional('PVR_DM_VERITY', '1', 'cryptsetup-native', '', d)} \
"

# Remove the mfgtool image class since it is not compatible with pvrexportit and is not needed for the pvrexportit image type
IMAGE_CLASSES:remove = "image_populate_mfgtool"
IMAGE_TYPES += " pvrexportit "
IMAGE_FSTYPES:append = " pvrexportit "

inherit pvr-ca dockerarch pv-trust pv-build-info pv-agents

do_image_pvrexportit[prefuncs] += "pv_container_gen_build_json"
do_image_pvrexportit[file-checksums] += "${@pv_agents_checksums(d, 'PV_CONTAINER_AGENTS')}"

do_image_pvrexportit[prefuncs] += "pv_trust_check"
do_image_pvrexportit[vardeps] += "PV_TRUST_DIR PV_OEM_NAME PV_SIGN_PLATFORM_KEY PV_SIGN_PLATFORM_X5C PV_SIGN_OEM_KEY PV_SIGN_OEM_X5C"
do_image_pvrexportit[file-checksums] += "${@' '.join('%s:True' % f for f in (d.getVar(v) for v in 'PV_SIGN_OEM_KEY PV_SIGN_OEM_X5C PV_SIGN_PLATFORM_KEY PV_SIGN_PLATFORM_X5C'.split()) if f)}"

python __anonymous() {
    pn = d.getVar("PN")
    d.delVarFlag("do_unpack", "noexec")
    d.delVarFlag("do_fetch", "noexec")

    if not bb.data.inherits_class('image', d):
        return

    # Add image-specific logic
    d.appendVar("IMAGE_INSTALL", " pvcontrol")
    d.setVarFlag("do_image_pvrexportit", "dirs", " ${TOPDIR} ${PVSTATE} ${PVR_CONFIG_DIR} ")
    d.setVarFlag("do_image_pvrexportit", "cleandirs", " ${PVSTATE} ")

    # A pvrexport container's sole deliverable is the pvrexport, so give it the
    # no-op do_deploy that pvroot-image depends on. This class is applied to every
    # image via IMAGE_CLASSES, so schedule the task only when it is safe: the one
    # hazard is a wic-building system image, whose do_image_wic[recrdeps]=do_build
    # would turn do_deploy into a dependency loop. Gate on "builds pvrexportit and
    # not wic" rather than an exact IMAGE_FSTYPES set — machine confs legitimately
    # append extra rootfs types to every image (e.g. meta-96boards' orangepi-i96
    # adds ext4.gz for fastboot), and that must not disqualify a container from the
    # do_deploy pvroot-image depends on. A no-op do_deploy on a non-wic system
    # image is harmless (pvroot-image depends on the containers' do_deploy).
    fstypes = set((d.getVar("IMAGE_FSTYPES") or "").split())
    if "pvrexportit" in fstypes and not any(t == "wic" or t.startswith("wic.") for t in fstypes):
        bb.build.addtask("do_deploy", "do_build", "do_image_complete", d)
}

# pvroot-image consumes each container as ${PN}.pvrexport.tgz from
# DEPLOY_DIR_IMAGE and depends on its do_deploy as the "artifact ready" signal.
# For image containers the tgz is already deployed by do_image_complete's
# sstate, so this is a no-op ordering task (scheduled by __anonymous above). We
# do NOT `inherit deploy`: a real deploy task would re-deploy the tgz and clash.
fakeroot do_deploy() {
    :
}

PVR_FORMAT_OPTS ?= "${@bb.utils.contains('PANTAVISOR_FEATURES', 'squash-lz4', '-comp lz4 -Xhc', '-comp xz', d)}"

PVSTATE = "${WORKDIR}/pvstate"

PVR_CONFIG_DIR = "${WORKDIR}/pvrconfig"

PVR_APP_ADD_EXTRA_ARGS ??= "  --volume ovl:/var:permanent"
PVR_APP_ADD_GROUP ??= "root"
PVR_APP_ADD_ROLES ??= ""

# Containers are protected with dm-verity by default when the dm-verity feature
# is on: pvr writes a hash file next to each volume in PVR_DM_VERITY_VOLUMES and
# points run.json at it as "dm:<volume>", so pantavisor checks the volume when
# it mounts it. A recipe opts out with PVR_DM_VERITY = "0".
PVR_DM_VERITY ??= "${@bb.utils.contains('PANTAVISOR_FEATURES', 'dm-verity', '1', '0', d)}"
PVR_DM_VERITY_VOLUMES ??= "root.squashfs"

PVRIMAGE_AUTO_MDEV ??= "1"

# Name of the app inside the pvrexport, if it must differ from the recipe's.
PVR_APP_NAME ??= "${PN}"

PVR_SIG_ADD_ARGS ??= "--noconfig --part ${PVR_APP_NAME}"

# Image recipes can add metadata before the first commit and signature.
pvr_app_postprocess() {
    :
}

# Image recipes can add signatures for other parts carried by the export.
pvr_extra_signatures() {
    :
}

# Define a config overlay directory that the image recipe will make available
# in ${WORKDIR} before the IMAGE_CMD task for ${PN} container.
# This directory will be added to the pvrexport as _config/${PVR_APP_NAME}
PV_CONFIG_OVERLAY_DIR ??= ""

PSEUDO_IGNORE_PATHS .= ",${PVSTATE},${PVR_CONFIG_DIR}"

# lxc needs these mountpoint dirs at container setup time
create_container_mountpoints() {
	mkdir -p ${IMAGE_ROOTFS}/proc ${IMAGE_ROOTFS}/sys ${IMAGE_ROOTFS}/dev ${IMAGE_ROOTFS}/run
	mkdir -p ${IMAGE_ROOTFS}/tmp
	chmod 1777 ${IMAGE_ROOTFS}/tmp
}
ROOTFS_POSTPROCESS_COMMAND += "create_container_mountpoints; "

fakeroot IMAGE_CMD:pvrexportit(){

    which pvr
    pvr --version
    export PVR_CONFIG_DIR="${PVR_CONFIG_DIR}"
    export PVR_DISABLE_SELF_UPGRADE=1
    if [ -d ${WORKDIR}/pv-developer-ca_${PVS_VENDOR_NAME} ]; then
        tar -C ${PVR_CONFIG_DIR}/ -xf ${WORKDIR}/pv-developer-ca_${PVS_VENDOR_NAME}/pvs/pvs.defaultkeys.tar.gz --no-same-owner
    fi
    cd ${PVSTATE}
    pvr init
    if [ -n "${PVR_APP_ADD_ROLES}" ]; then
        roles_array=$(echo "${PVR_APP_ADD_ROLES}" | tr ' ' '\n' | jq -R . | jq -s .)
        roles_src="${WORKDIR}/${PN}.args.json"
        # A recipe's plain args.json is used when it has no ${PN}.args.json:
        # add the roles there rather than shadow it with a roles-only file.
        if [ ! -f "$roles_src" ] && [ -f "${WORKDIR}/args.json" ]; then
            roles_src="${WORKDIR}/args.json"
        fi
        if [ -f "$roles_src" ]; then
            jq --argjson r "$roles_array" '. + {"PV_ROLES": $r}' "$roles_src" > "${roles_src}.tmp" && mv "${roles_src}.tmp" "$roles_src"
        else
            jq -n --argjson r "$roles_array" '{"PV_ROLES": $r}' > "$roles_src"
        fi
    fi
    if [ -f ${WORKDIR}/${PN}.args.json ]; then
        args="--arg-json ${WORKDIR}/${PN}.args.json "
    elif [ -f ${WORKDIR}/args.json ]; then
        args="--arg-json ${WORKDIR}/args.json "
    fi
    if [ -f ${WORKDIR}/${PN}.config.json ]; then
        args="$args --config-json ${WORKDIR}/${PN}.config.json "
    elif [ -f ${WORKDIR}/config.json ]; then
        args="$args --config-json ${WORKDIR}/config.json "
    fi
    pvr app add \
        --force \
        --type rootfs \
        --from "${IMAGE_ROOTFS}" \
        --group ${PVR_APP_ADD_GROUP} \
        $args ${PVR_APP_ADD_EXTRA_ARGS} \
        --format-options="${PVR_FORMAT_OPTS} -e lib/modules -e lib/firmware " \
        ${PVR_APP_NAME}
    pvr_app_postprocess
    cp ${WORKDIR}/container-build.json ${PVR_APP_NAME}/build.json
    pvr add
    pvr commit
    if [ -f ${WORKDIR}/${PN}.mdev.json ]; then
        cp -f ${WORKDIR}/${PN}.mdev.json ./${PVR_APP_NAME}/mdev.json
    elif [ "${PVRIMAGE_AUTO_MDEV}" = "1" ]; then
       cat > ${PVR_APP_NAME}/mdev.json << EOF1
{
    "rules": [
        ".* 0:0 666"
    ]
 }
EOF1
    fi
    if [ -f ${WORKDIR}/${PN}.services.json ]; then
        cp -f ${WORKDIR}/${PN}.services.json ./${PVR_APP_NAME}/services.json
    elif [ -f ${WORKDIR}/services.json ]; then
        cp -f ${WORKDIR}/services.json ./${PVR_APP_NAME}/services.json
    fi
    if [ -f ${WORKDIR}/${PN}.network.json ]; then
        cat ${PVR_APP_NAME}/run.json | jq --slurpfile network ${WORKDIR}/${PN}.network.json \
            '. + { "network": $network[0] }' > ${PVR_APP_NAME}/run.json.tmp && mv ${PVR_APP_NAME}/run.json.tmp ${PVR_APP_NAME}/run.json
    elif [ -f ${WORKDIR}/network.json ]; then
        cat ${PVR_APP_NAME}/run.json | jq --slurpfile network ${WORKDIR}/network.json \
            '. + { "network": $network[0] }' > ${PVR_APP_NAME}/run.json.tmp && mv ${PVR_APP_NAME}/run.json.tmp ${PVR_APP_NAME}/run.json
    fi
    if [ -n "${PV_CONFIG_OVERLAY_DIR}" ]; then
        mkdir -p _config
        cp -rf ${WORKDIR}/${PV_CONFIG_OVERLAY_DIR} _config/${PVR_APP_NAME}
    fi
    if [ "${PVR_DM_VERITY}" = "1" ]; then
        for volume in ${PVR_DM_VERITY_VOLUMES}; do
            if [ ! -f ${PVR_APP_NAME}/_dm/$volume.json ]; then
                pvr dm-convert ${PVR_APP_NAME} $volume
            fi
        done
        pvr dm-apply ${PVR_APP_NAME}/
    fi
    # Flag local Yocto-built container so hub.pantacor.com can distinguish from
    # upstream docker-pulled builds (which set docker_source: "remote,local").
    # After dm-convert: it rewrites src.json from pvr's own struct, which has no
    # field for this key.
    if [ -f ${PVR_APP_NAME}/src.json ]; then
        jq '. + { pv_build_origin: "yocto" }' \
            ${PVR_APP_NAME}/src.json > ${PVR_APP_NAME}/src.json.tmp && mv ${PVR_APP_NAME}/src.json.tmp ${PVR_APP_NAME}/src.json
    fi
    pvr add
    pvr commit
    # pv-trust: the OEM key (or the platform key), else the developer key
    ${@pv_trust_sign_env(d, 'oem')}
    pvr sig add ${PVR_SIG_ADD_ARGS}
    pvr_extra_signatures
    pvr add
    pvr commit
    mkdir -p ${IMGDEPLOYDIR}/
    pvr export ${IMGDEPLOYDIR}/${PN}.pvrexport.tgz
}

addtask rootfs after do_fetch do_unpack
