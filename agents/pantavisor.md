# Working on a Pantavisor device

This device runs Pantavisor: the system is a revision made of a BSP (kernel, boot files,
firmware, modules) and containers. Devmode gives every container a writable layer for one
session; a reboot into the committed revision, or `dev_end` with `discard`, drops it.

### How to approach a change
1. Change a container that is installed: in devmode with `apply_changes` and `exec`. This is
   the normal case.
2. If none fits, add a container that already exists: the `pv-vibe-space` container, if the
   device has it (an empty container meant to be filled in devmode; see its own section); a
   container from another revision or device (`plan_revision` with a copy operation); or one
   of the account's apps (`list_apps`).
3. Only build a new container (`create_container` / `start_build`) when nothing existing will
   do: it takes much longer.

### What devmode changes and what it does not
- Container files: `apply_changes`, `ls`, `get_file`, `get_tree`, `exec` in the container.
- The BSP (kernel, `cmdline.txt`, `config.txt`, device trees, modules) is not a container.
  Devmode does not change it. To try a BSP change, stage a devmode revision with a changed
  BSP (see the board section below if there is one). Never edit files under `/storage`.
- A system container (restart policy `system`) only restarts by a reboot; pass
  `allow_reboot` when you mean it.

### Never stop these
- `pv-mqtt-sdk`: it holds the link to the Hub. Stopping it loses the device until someone
  restarts it by hand.
- `pvr-sdk`: it has the `mgmt` role and the tools (`pvcontrol`, `pvr`, `jq`, `gzip`,
  `sha256sum`, `curl`) you use to work on revisions.

### pvcontrol (in pvr-sdk)
- `pvcontrol steps get current` - the running state json; `pvcontrol steps ls` - all revisions
- `pvcontrol objects get <sha>` / `pvcontrol objects put <file> <sha>` - objects by sha256
- `pvcontrol steps put <file> <name>` - store a state as revision `<name>`
- `pvcontrol steps rm devmode/l/<name>` - remove a devmode revision that is not running
- `pvcontrol cmd run <name>` - boot a stored revision once (a try boot)

`exec` runs at most 45 s: run longer jobs in the background (`nohup sh -c '...' &`) and poll.

### Rules
- Put files you upload with `apply_changes` into a folder of their own (e.g. `incoming/`).
  If the container itself created or replaced a folder (e.g. `rm -rf /work && mkdir /work`),
  its own files hide what `apply_changes` put into that folder.
- Never write `/storage/trails` or `/storage/objects` by hand; never change partitions.
- To keep a change, put it into the image's build (its recipe or configuration) and build a
  new image. Devmode changes do not survive.
