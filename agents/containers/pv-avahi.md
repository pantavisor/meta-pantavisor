# pv-avahi

### What it does
Runs `avahi-daemon` (mDNS/DNS-SD) and owns `org.freedesktop.Avahi` on the hosted D-Bus
system bus. Other containers reach it through xconnect with the role `operator` or
`monitor`; `pv-avahi-browse` is an example consumer.

### Advertise a service
Static service files live in `/etc/avahi/services/` (the image ships `ssh.service`,
which advertises `_ssh._tcp` on port 8222). In devmode:
1. `apply_changes` on `pv-avahi`: `put` `etc/avahi/services/<name>.service` (avahi's
   service-group XML, the same shape as `ssh.service`), with `restart: false`.
2. `exec` in `pv-avahi`: `avahi-daemon --reload`.

### Configuration
`/etc/avahi/avahi-daemon.conf` comes from the revision's `_config/pv-avahi` and is
signed with the container. Change it in devmode the same way and reload; keep a change
by editing `pv-avahi-config/etc/avahi/avahi-daemon.conf` in the recipe.
