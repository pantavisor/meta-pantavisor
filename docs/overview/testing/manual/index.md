---
title: "Manual Testing"
sidebar_position: 2
---
# Manual Testing

Driving an appengine container by hand, with no test harness involved — the quick loop while
coding on pantavisor or on a container recipe. For the structured pvtest suite see
[Automated Testing](../../../../pantavisor/testing/index.md).

This page covers the layer's half: building the image and getting it onto your docker host.
Instances are booted and driven with `run.docker.sh` from the unpacked appengine distro; its
commands and setup json are documented in the pantavisor repo at
`docs/testing/standalone.md`, since that is where it lives.

## Build

```bash
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml
```

To test local pantavisor changes, build with the `:kas/with-workspace.yaml` overlay.
`externalsrc` does not change task signatures, so force a fresh compile or sstate may serve a
stale binary:

```bash
./kas-container shell <cfg>:kas/with-workspace.yaml -c \
    "bitbake -c cleansstate pantavisor && bitbake pantavisor-appengine-distro"
```

Build the example containers a given test plan needs with `--target pv-example-<name>`; each
plan under [testplans/](testplans/index.md) lists its own.

BitBake may not detect file-level changes inside a recipe's `files/` directory, so force a
clean rebuild when touching container payloads or test data — see
[the build page](../automated/index.md#build) for the full `cleansstate` incantation.

## Load and boot

```bash
cd build/tmp-scarthgap/deploy/images/docker-x86_64/pantavisor-appengine-distro-docker-x86_64-<version>/
./run.docker.sh install-docker
```

The test plans boot an instance named `pva-test` from a `pva-test.json` listing the container
pvrexports to add on top of the factory revision, relative to the json: the deploy directory
is one level up.

```bash
cat > pva-test.json <<'EOF'
{"#spec": "pv-appengine@1", "setup": {"containers": {"tarballs": [
	"../pv-example-app.pvrexport.tgz"
]}}}
EOF
./run.docker.sh up -d pva-test.json      # returns once the revision is DONE
./run.docker.sh exec pva-test lxc-ls -f
./run.docker.sh down pva-test            # remove the instance and its storage
```

## Build-side troubleshooting

| Symptom | Cause | Fix |
|---------|-------|-----|
| xconnect/pvcontrol/rngdaemon missing from the image | `+=` used in a distro include | Use `:append` for `PANTAVISOR_FEATURES` — `+=` clobbers the `??=` defaults from `pvbase.bbclass` |
| `path mismatch [1 link]` | Pseudo database corruption | `bitbake -c cleansstate <recipe>` |
| Setup changes not applied | Instance reused from a previous run | `./run.docker.sh down pva-test`, then `up` again |
| Stale binary after a source change | `externalsrc` doesn't change task signatures | `bitbake -c cleansstate pantavisor` before rebuilding |

## Test plans

Per-feature plans, each a manual sequence of setup → execute → verify:

| Plan | Coverage |
|------|----------|
| [testplan-auto-recovery.md](testplans/testplan-auto-recovery.md) | Container restart policies, exponential backoff, group inheritance |
| [testplan-container-control.md](testplans/testplan-container-control.md) | Container lifecycle API (stop/start/restart, user_stopped, batch jobs) |
| [testplan-pvctrl.md](testplans/testplan-pvctrl.md) | Full pv-ctrl REST API coverage |
| [testplan-xconnect.md](testplans/testplan-xconnect.md) | xconnect service mesh (unix, D-Bus, REST, DRM, Wayland) |
| [testplan-ipam.md](testplans/testplan-ipam.md) | IPAM pool-based container networking, NAT backend selection |
| [testplan-pvtx.md](testplans/testplan-pvtx.md) | pvtx transaction tool unit tests (no Pantavisor needed) |
| [testplan-cgroup.md](testplans/testplan-cgroup.md) | cgroup HYBRID-mode destroy and no-suffix accumulation (lenient + force stop) |
| [testplan-remote-cancel.md](testplans/testplan-remote-cancel.md) | Owner cancel from the Hub honored while queued or downloading |
| [testplan-object-download-resume.md](testplans/testplan-object-download-resume.md) | Object download resumed with an HTTP Range request after an interruption |
| [testplan-download-progress.md](testplans/testplan-download-progress.md) | Download progress reported continuously while an object is in flight, on the device and on the Hub |
