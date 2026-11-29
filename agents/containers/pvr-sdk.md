# pvr-sdk

### What it does
The device's management container (role `mgmt`). It has `pvcontrol`, `pvr`, `jq`,
`gzip`, `sha256sum` and `curl`; use it with `exec` for anything that goes through
pv-ctrl (revisions, objects, device-meta).

### Its web server
A small web server on port 12368 (`/etc/pvr-sdk/config.json`, from
`_config/pvr-sdk`: `listen` 0.0.0.0, `port` 12368) serves CGIs for machines on the
device's network:
- `/cgi-bin/pvr`: the device's own pvr endpoint, e.g.
  `pvr post --rev <name> http://<device>:12368/cgi-bin/pvr`
- `/cgi-bin/pvctrl/<path>`: passes a call on to pv-ctrl
- `/cgi-bin/logs`: the device's logs

It listens on every address and has no login: anyone on the device's network can use
it. Set `listen` to `127.0.0.1` in `_config/pvr-sdk` to keep it on the device.

### Never stop it
It is how you work on revisions from inside the device.
