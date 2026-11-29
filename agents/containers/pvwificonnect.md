# pvwificonnect

### What it does
Manages Wi-Fi: it joins a known network, and otherwise opens its own access point so
the device can be set up.

### Configuration
`/var/pvwificonnect/config.json`, from the revision's `_config/pvwificonnect`:
- `ap`: `ssid` and `password` of the access point it opens
- `network`: optional `ssid` and `password` of a network it joins on every boot before
  falling back to the access point
- `auto_mode`, `wait_time_in_sec`, `watcher`, `watcher_interval`: when it switches
  between joining and the access point

Change it in devmode with `apply_changes` (`put` `var/pvwificonnect/config.json`). It
is a system container: it only restarts by a reboot, so pass `restart: true` and
`allow_reboot: true` when you want the change to take effect.

### Rules
Never write real Wi-Fi passwords into the layer's recipe or a revision you share; the
recipe takes a station network only from an uncommitted local configuration.
