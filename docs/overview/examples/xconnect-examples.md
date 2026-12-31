---
sidebar_position: 1
---
# xconnect Example Containers

The `pv-examples` containers in `recipes-containers/pv-examples/` demonstrate pv-xconnect service mesh patterns. For the underlying xconnect concepts and manifest format, see the [pantavisor xconnect overview](../../../pantavisor/overview/xconnect.md) and [reference](../../../pantavisor/reference/pantavisor-xconnect.md).

## Overview

| Pattern | Provider | Consumer(s) | Description |
|---------|----------|-------------|-------------|
| Unix Socket | `pv-example-unix-server` | `pv-example-unix-client` | Raw Unix domain socket proxy |
| REST | `pv-example-rest-server` | `pv-example-rest-client` | HTTP-over-UDS with identity injection |
| REST by class | `pv-example-rest-server-class` | `pv-example-rest-client` | Provider of one service in class `app-ui`, which the client accepts without naming it |
| TCP addresses | `pv-example-tcp-server` | `pv-example-tcp-client` | Both without a network but loopback, linked over TCP and Unix socket ends |
| D-Bus | `pv-example-dbus-server` | `pv-example-dbus-client` | Policy-aware D-Bus proxy |
| D-Bus (hosted) | `pv-example-system-dbus-server` | `pv-example-system-dbus-client` | Pantavisor-hosted system bus, single-pid apps |
| DRM | `pv-example-drm-provider` | `pv-example-drm-master`, `pv-example-drm-render` | Device node injection |
| Wayland | `pv-example-wayland-server` | `pv-example-wayland-client` | Wayland compositor access |

Auto-recovery containers:

| Container | Group | Description |
|-----------|-------|-------------|
| `pv-example-recovery` | root | Crashes after 10s, `on-failure` with `backoff_policy="10min"` |
| `pv-example-stabilize` | root | Fails 3× then stabilizes, `backoff_policy="reboot"` |
| `pv-example-random` | root | Random exit timing, `always` policy |
| `pv-example-app-crash` | app | Inherits app group's auto_recovery |

## Building Example Containers

```bash
# Build specific containers
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-unix-server --target pv-example-unix-client

# Build with workspace (when iterating on pantavisor source)
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml:kas/with-workspace.yaml \
    --target pv-example-unix-server --target pv-example-unix-client
```

Output: `build/tmp-scarthgap/deploy/images/docker-x86_64/<name>.pvrexport.tgz`

## Quick Test Setup

Boot the examples with `run.docker.sh` from the unpacked appengine distro, listing their
pvrexports in `pva-test.json`; the deploy directory is one level up. For the unix example:

```bash
cd build/tmp-scarthgap/deploy/images/docker-x86_64/pantavisor-appengine-distro-docker-x86_64-<version>/
./run.docker.sh install-docker

cat > pva-test.json <<'EOF'
{"#spec": "pv-appengine@1", "setup": {"containers": {"tarballs": [
	"../pv-example-unix-server.pvrexport.tgz",
	"../pv-example-unix-client.pvrexport.tgz"
]}}}
EOF
./run.docker.sh down pva-test > /dev/null 2>&1
./run.docker.sh up -d pva-test.json
./run.docker.sh exec pva-test lxc-ls -f
./run.docker.sh exec pva-test pvcontrol graph ls
```

---

## Unix Socket Example

Demonstrates raw Unix domain socket proxying between containers.

**Provider** `pv-example-unix-server` — creates `/run/example/raw.sock`
**Consumer** `pv-example-unix-client` — expects socket at `/run/pv/services/raw.sock`

### Configuration

**Provider `services.json`:**
```json
[
  {"name": "raw", "type": "unix", "socket": "/run/example/raw.sock"}
]
```

**Consumer `args.json`:**
```json
{
  "PV_SERVICES_REQUIRED": [
    {"name": "raw", "target": "/run/pv/services/raw.sock"}
  ]
}
```

### Build and Verify

```bash
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-unix-server --target pv-example-unix-client
```

Boot them as in [Quick Test Setup](#quick-test-setup).

After containers start:
```bash
./run.docker.sh exec pva-test pvcontrol graph ls   # shows unix link
CLIENT_PID=$(./run.docker.sh exec pva-test lxc-info -n pv-example-unix-client -p | awk '{print $2}')
./run.docker.sh exec pva-test ls -la /proc/$CLIENT_PID/root/run/pv/services/   # injected socket
```

---

## REST Example

Demonstrates HTTP-over-UDS with identity header injection (`X-PV-Client`, `X-PV-Role`).

**Provider** `pv-example-rest-server` — serves `GET /info` on `/run/nm/api.sock`
**Consumer** `pv-example-rest-client` — requests it every 5 s at `/run/pv/services/network-manager.sock`

pv-xconnect adds `X-PV-Client` (the consumer's container name) and `X-PV-Role` (the role it requires) to every request, replacing any copy the consumer sent. The server answers both back, and answers `403` when `X-PV-Client` is missing. It keeps connections open (HTTP/1.1) and numbers the requests on each one in `request`.

### Configuration

**Provider `services.json`:**
```json
{
  "#spec": "service-manifest-xconnect@1",
  "services": [
    {"name": "network-manager", "type": "rest", "socket": "/run/nm/api.sock"}
  ]
}
```

**Consumer `args.json`:**
```json
{
    "PV_SERVICES_REQUIRED": [
        {
            "name": "network-manager",
            "role": "nm-client",
            "target": "/run/pv/services/network-manager.sock"
        }
    ],
    "PV_SERVICES_OPTIONAL": [
        {
            "class": "app-ui",
            "type": "rest",
            "target": "/run/pv/services/"
        }
    ]
}
```

### Build and Verify

```bash
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-rest-server --target pv-example-rest-client
```

Boot them as in [Quick Test Setup](#quick-test-setup), listing their two pvrexports.

After containers start, the client's log shows each answer:
```json
{"service": "network-manager-mock", "status": "online", "role": "nm-client", "client": "pv-example-rest-client", "request": 1}
```

### Adding a provider by class

`pv-example-rest-server-class` runs the same server and puts its service in a class. The
`PV_SERVICES_OPTIONAL` entry above accepts that class, so the client gets the socket at
`/run/pv/services/example-ui.sock` without being restarted when the provider is added. See
[linking services by class](../../../pantavisor/reference/pantavisor-xconnect.md#linking-services-by-class).

**Provider `services.json`:**
```json
{
  "#spec": "service-manifest-xconnect@1",
  "services": [
    {
      "name": "example-ui",
      "type": "rest",
      "socket": "/run/nm/api.sock",
      "class": "app-ui"
    }
  ]
}
```

Build it, add it to the list of pvrexports and look for the link:

```bash
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-rest-server-class
./run.docker.sh exec pva-test pvcontrol graph ls   # the example-ui link has "class": "app-ui"
```

---

## TCP Address Example

`pv-example-tcp-server` and `pv-example-tcp-client` both set `PV_LXC_NETWORK_TYPE` to
`empty`, so they have no network but their loopback. A `target` or `socket` that starts
with `tcp:` is a TCP address. See
[TCP addresses](../../../pantavisor/reference/pantavisor-xconnect.md#tcp-addresses).

**Provider `services.json`:**
```json
{
  "#spec": "service-manifest-xconnect@1",
  "services": [
    {"name": "tcp-api", "type": "rest", "socket": "tcp:127.0.0.1:8080"},
    {"name": "tcp-raw", "type": "raw", "socket": "tcp:127.0.0.1:8081"},
    {"name": "uds-api", "type": "rest", "socket": "/run/tcp-server/api.sock"},
    {"name": "egress-proxy", "type": "rest", "socket": "/run/tcp-server/proxy.sock"},
    {"name": "tcp-stream", "type": "raw", "socket": "tcp:127.0.0.1:8080"},
    {"name": "tcp-digest", "type": "raw", "socket": "tcp:127.0.0.1:8082"},
    {"name": "tcp-stuck", "type": "raw", "socket": "tcp:127.0.0.1:8084"},
    {"name": "tcp6-api", "type": "rest", "socket": "tcp:[::1]:8083"}
  ]
}
```

**Consumer `args.json`** (the file also has entries that give no link or wait for a
free port, which the pvtests use):
```json
{
  "PV_LXC_NETWORK_TYPE": "empty",
  "PV_SERVICES_OPTIONAL": [
    {"name": "tcp-api", "role": "tcp-client", "target": "tcp:127.0.0.1:4000"},
    {"name": "tcp-raw", "target": "tcp:127.0.0.1:4001"},
    {"name": "uds-api", "target": "tcp:127.0.0.1:4002"},
    {"name": "tcp-api", "target": "/run/pv/services/tcp-api.sock"},
    {"name": "egress-proxy", "target": "tcp:127.0.0.1:4003"},
    {"name": "tcp-stream", "target": "tcp:127.0.0.1:4004"},
    {"name": "tcp-digest", "target": "tcp:127.0.0.1:4005"},
    {"name": "tcp-digest", "target": "/run/pv/services/tcp-digest.sock"},
    {"name": "tcp6-api", "target": "tcp:[::1]:4006"},
    {"name": "tcp-stuck", "target": "tcp:127.0.0.1:4007"}
  ]
}
```

Build both, add them to the list of pvrexports and try the links:

```bash
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-tcp-server
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-tcp-client

./run.docker.sh exec pva-test pventer -c pv-example-tcp-client curl -s http://127.0.0.1:4000/
# {"via": "tcp", "role": "tcp-client", "client": "pv-example-tcp-client", "request": 1, ...}
./run.docker.sh exec pva-test pventer -c pv-example-tcp-client pv-tcp-client echo 4001 8
# 8 MiB sent, 8388608 bytes back, same sha256: yes
./run.docker.sh exec pva-test pventer -c pv-example-tcp-client curl -s -p -x http://127.0.0.1:4003 http://api.example:8080/
# an HTTP request through the CONNECT proxy
./run.docker.sh exec pva-test pventer -c pv-example-tcp-client curl -s -g http://[::1]:4006/
```

---

## D-Bus Example

Demonstrates policy-aware D-Bus proxying with role-to-UID mapping.

**Provider** runs a local `dbus-daemon` and Python service, publishing `org.pantavisor.Example`.

**Provider D-Bus policy (`org.pantavisor.Example.conf`):**
```xml
<busconfig>
  <policy user="root">
    <allow own="org.pantavisor.Example"/>
    <allow send_destination="org.pantavisor.Example"/>
  </policy>
  <policy context="default">
    <allow send_destination="org.pantavisor.Example"/>
  </policy>
</busconfig>
```

**Provider `services.json`:**
```json
[{"name": "system-bus", "type": "dbus", "socket": "/run/dbus/system_bus_socket"}]
```

**Consumer `args.json`:**
```json
{
  "PV_SERVICES_REQUIRED": [
    {
      "name": "system-bus",
      "type": "dbus",
      "interface": "org.pantavisor.Example",
      "target": "/run/dbus/system_bus_socket"
    }
  ]
}
```

### Build and Verify

```bash
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-dbus-server --target pv-example-dbus-client
```

Check client logs for successful D-Bus call:
```bash
./run.docker.sh exec pva-test tail -f /var/pantavisor/storage/logs/current/pv-example-dbus-client/lxc/console.log
# Expected: method return with org.pantavisor.Example response
```

---

## Hosted System Bus Example

Demonstrates the **pantavisor-hosted** D-Bus system bus: both provider and
consumer are single-pid containers — no `dbus-daemon`, policy XML or
`/etc/passwd` to ship. Pantavisor runs one shared bus (gated by the
`xconnect-dbus-systembus` build feature and the `xconnect.dbus.systembus.enabled`
config key, default on) and generates the bus policy from the manifests.

**Provider** (`pv-example-system-dbus-server`) declares the name it owns and the
caller roles allowed to reach it, in `services.json`:
```json
{
  "#spec": "service-manifest-xconnect@1",
  "services": [
    { "type": "dbus", "bus": "system-bus", "owns": "org.pantavisor.Example",
      "role": "example-service", "allow": ["operator", "monitor"] }
  ]
}
```

Provider and consumers attach to the bus with a `system-bus` requirement under
their role (provider as `example-service`, consumer as `operator`):
```json
{ "name": "system-bus", "type": "dbus", "role": "operator",
  "target": "/run/dbus/system_bus_socket" }
```

Two consumer containers demonstrate the allow list from both sides:
- `pv-example-system-dbus-client` attaches under the `operator` role, which is
  in the provider's `allow` list, so its calls are **permitted**.
- `pv-example-system-dbus-client-denied` attaches under the `stranger` role,
  which is **not** in the `allow` list, so the generated default-deny policy
  **refuses** its otherwise-identical calls.

### Build and Verify

```bash
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-system-dbus-server --target pv-example-system-dbus-client \
    --target pv-example-system-dbus-client-denied
```

Pantavisor allocates a stable UID per role, generates a default-deny policy
under `/run/pv/dbus/policy.d`, and the proxy masquerades each connection to its
role UID. Check the consumer logs for a successful call:
```bash
./run.docker.sh exec pva-test tail -f /var/pantavisor/storage/logs/current/pv-example-system-dbus-client/lxc/console.log
# Expected: method return with org.pantavisor.Example response
```

A container requesting a role not in the `allow` list is denied by the generated
policy (`AccessDenied`), and a state that exports the reserved `system-bus` name
or double-owns a well-known name is rejected at validation.

---

## DRM Example

Demonstrates DRM device node injection for graphics access.

**Provider** `pv-example-drm-provider` — exports DRM devices
**Consumer** `pv-example-drm-master` — requests `/dev/dri/card0` (KMS)
**Consumer** `pv-example-drm-render` — requests `/dev/dri/renderD128` (GPU rendering)

**Provider `services.json`:**
```json
[
  {"name": "drm-master", "type": "drm", "socket": "/dev/dri/card0"},
  {"name": "drm-render", "type": "drm", "socket": "/dev/dri/renderD128"}
]
```

**Consumer `args.json` (drm-master):**
```json
{
  "PV_SERVICES_REQUIRED": [{"name": "drm-master", "target": "/dev/dri/card0"}]
}
```

### Testing with VKMS

```bash
sudo modprobe vkms
ls -la /dev/dri/   # card0 (VKMS does not create renderD* nodes)
```

| Device | VKMS | Use case |
|--------|------|----------|
| `/dev/dri/card0` | Yes | KMS/display |
| `/dev/dri/renderD128` | No | GPU compute |

### Build and Run

```bash
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-drm-provider --target pv-example-drm-master
```

Boot them in the distro directory, handing the DRM node to the instance with a CDI spec:

```bash
cat > dri.json <<'EOF'
{"cdiVersion": "0.6.0", "kind": "pantacor.com/dri", "devices": [{"name": "all",
	"containerEdits": {"deviceNodes": [{"path": "/dev/dri/card0"}]}}]}
EOF
cat > pva-test.json <<'EOF'
{"#spec": "pv-appengine@1", "setup": {"containers": {"tarballs": [
	"../pv-example-drm-provider.pvrexport.tgz",
	"../pv-example-drm-master.pvrexport.tgz"
]}}}
EOF
./run.docker.sh down pva-test > /dev/null 2>&1
./run.docker.sh up -d --cdi dri.json pva-test.json
```

Verify injection:
```bash
MASTER_PID=$(./run.docker.sh exec pva-test lxc-info -n pv-example-drm-master -p | awk '{print $2}')
./run.docker.sh exec pva-test ls -la /proc/$MASTER_PID/root/dev/dri/   # expect card0 226:0
```

---

## Wayland Example

Demonstrates Wayland compositor access. Requires DRM.

**Provider** `pv-example-wayland-server` — Weston compositor (requires DRM from drm-provider)
**Consumer** `pv-example-wayland-client` — Wayland client

**Provider `services.json`:**
```json
[{"name": "wayland-0", "type": "wayland", "socket": "/run/wayland/wayland-0"}]
```

**Provider `args.json` (requires DRM):**
```json
{
  "PV_SERVICES_REQUIRED": [{"name": "drm-master", "target": "/dev/dri/card0"}]
}
```

**Consumer `args.json`:**
```json
{
  "PV_SERVICES_REQUIRED": [{"name": "wayland-0", "target": "/run/wayland/wayland-0"}]
}
```

```bash
./kas-container build kas/build-configs/release/docker-x86_64-scarthgap.yaml \
    --target pv-example-drm-provider \
    --target pv-example-wayland-server \
    --target pv-example-wayland-client
```

> VKMS provides `card0` but won't produce actual display output. Full Wayland testing requires real GPU hardware.

---

## Debugging Tips

```bash
# Container status
./run.docker.sh exec pva-test lxc-ls -f

# Enter a container
./run.docker.sh exec pva-test pventer -c <container_name>

# Container namespace inspection
./run.docker.sh exec pva-test lxc-info -n <container_name> -p
./run.docker.sh exec pva-test ls -la /proc/<PID>/root/run/

# Common issues
```

| Symptom | Cause | Fix |
|---------|-------|-----|
| Container exits immediately | Missing DRM device | Boot with `--cdi dri.json` (see [DRM Example](#drm-example)) |
| Socket not injected | pv-xconnect not running | `./run.docker.sh exec pva-test pvcontrol daemons ls` |
| "Connection refused" | Provider not ready | Wait for provider container RUNNING status |
| Device not found | Wrong major:minor | `stat /dev/dri/card0` on host |

```bash
# Cleanup between tests
./run.docker.sh down pva-test
```
