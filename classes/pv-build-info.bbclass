# Build facts shared by bsp/build.json and each container's build.json.

def pv_layer_revisions(d):
    try:
        import oe.buildcfg
        return oe.buildcfg.get_layer_revisions(d)
    except ImportError:
        pass
    # kirkstone has no oe.buildcfg; same tuples from metadata_scm.bbclass.
    import subprocess
    revisions = []
    for path in (d.getVar('BBLAYERS') or '').split():
        try:
            subprocess.check_output(
                'cd %s; export PSEUDO_UNLOAD=1; set -e; '
                'git diff --quiet --no-ext-diff; '
                'git diff --quiet --no-ext-diff --cached' % path,
                shell=True, stderr=subprocess.STDOUT)
            modified = ''
        except subprocess.CalledProcessError:
            modified = ' -- modified'
        revisions.append((path, os.path.basename(path),
                          base_get_metadata_git_branch(path, d).strip(),
                          base_get_metadata_git_revision(path, d), modified))
    return revisions

def pv_build_layers(d):
    # kas lists this layer as "${TOPDIR}/..", which oe.buildcfg names "..".
    self_path = os.path.realpath(d.getVar('META_PANTAVISOR_BASE'))
    layers = {}
    for path, name, branch, revision, modified in pv_layer_revisions(d):
        if os.path.realpath(path) == self_path:
            name = 'meta-pantavisor'
        layers[name] = {
            'branch': branch,
            'revision': revision,
            'modified': bool(modified),
        }
    return layers

# The release SDKs are built per architecture, from the docker-<arch> machines
# listed in sdk_machines in .github/machines.json, with the board distro (musl).
# The Hub's get_sdk_link finds one by release and platform.
def pv_sdk_arch(d):
    if d.getVar('TCLIBC') != 'musl':
        return None
    target = d.getVar('TARGET_ARCH')
    if target == 'x86_64':
        return 'x86_64', 'linux/amd64'
    if target == 'aarch64':
        return 'armv8', 'linux/arm64'
    # No armv7 release SDK is built, so armv7 machines get none.
    # The tune sets the armv6 override for any ARMv6 core, arm1176 included.
    if target == 'arm' and 'armv6' in (d.getVar('MACHINEOVERRIDES') or '').split(':'):
        return 'armv6', 'linux/arm/v6'
    return None

# A release is the numbered tag the build descends from: 031 or 031-rc13.
def pv_sdk_identity(d):
    import re
    arch = pv_sdk_arch(d)
    describe = d.getVar('DISTRO_VERSION')
    match = re.match(r'(0[0-9]+(?:-rc[0-9]+)?)(?:-[0-9]+-g[0-9a-f]+)?(?:-dirty)?$', describe or '')
    if not arch or not match:
        return None
    release = match.group(1)
    return {
        'kind': 'pantavisor',
        'release': release,
        'describe': describe,
        'platform': arch[1],
        'installer': 'pv-sdk-%s-%s.sh' % (release, arch[0]),
    }

def pv_build_common(d):
    build = {
        'gitdescribe': d.getVar('DISTRO_VERSION'),
        'platform': d.getVar('MACHINE'),
        'target': d.getVar('TARGET_SYS'),
        'pv_build_origin': 'yocto',
        'layers': pv_build_layers(d),
    }
    sdk = pv_sdk_identity(d)
    if sdk:
        build['sdk'] = sdk
    return build

# No compiler version: a container's image recipe does not build the compiler.
python pv_container_gen_build_json() {
    import json

    build = pv_build_common(d)
    build['container'] = {
        'name': d.getVar('PVR_APP_NAME'),
        'machine': d.getVar('MACHINE'),
        'architecture': d.getVar('TARGET_ARCH'),
        'version': d.getVar('DISTRO_VERSION'),
        'distro': d.getVar('DISTRO'),
        'yocto_release': d.getVar('DISTRO_CODENAME'),
    }
    build['toolchain'] = {
        'libc': d.getVar('TCLIBC'),
        'target': d.getVar('TARGET_SYS'),
    }
    instructions = pv_agents_text(d, 'PV_CONTAINER_AGENTS')
    if instructions:
        build['instructions'] = instructions
    with open(d.expand('${WORKDIR}/container-build.json'), 'w') as f:
        json.dump(build, f, indent=4, sort_keys=True)
}
