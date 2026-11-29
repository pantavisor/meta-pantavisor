# Instructions for coding tools, written into bsp/build.json as `instructions`.
#
# The device reports them as device-meta `pantavisor.sdk.instructions` and the
# Hub hands them to the coding tool that works on the device. Use them for what
# a tool cannot know from the device: how this board builds and loads a kernel
# module, which folders matter, what must never be stopped.
#
# PV_AGENTS is a space separated list of fragments, as absolute paths to
# Markdown files. The text is the fragments in list order. Each one becomes a
# section: its first line, when it is a heading ("# Kernel modules"), is the
# section's title and is taken out of the text; a fragment without one is
# titled with its file name without the extension. Write the rest of a
# fragment with "###" headings, so it nests under its section. An empty list
# gives no `instructions`.
#
# This layer adds its own fragment, agents/pantavisor.md, first. Leave it out
# with
#   PV_AGENTS_DEFAULT = "0"
#
# In a fragment, @NAME@ is replaced by the value of NAME when NAME is in
# PV_AGENTS_VARS (MACHINE, DISTRO_VERSION, ...). A name that is not listed is
# left as written.
#
# How a BSP layer adds its own fragment, in the layer's conf/layer.conf (use
# the layer's own short name in place of mybsp):
#
#   PV_AGENTS_DIR_mybsp := "${LAYERDIR}/agents"
#   PV_AGENTS:append:myboard = " ${PV_AGENTS_DIR_mybsp}/myboard.md"
#
# `:=` is needed because LAYERDIR is only known while layer.conf is read.
# Without `:myboard` the fragment is added for every machine. local.conf can
# append the same way with an absolute path:
#
#   PV_AGENTS:append = " /home/me/notes/AGENTS.md"
#
# The BSP is rebuilt when a fragment changes.
#
# A container recipe names its own fragments in PV_CONTAINER_AGENTS, with the
# same rules, except that there is no general fragment and no section title:
# the first-line heading is dropped and the fragment bodies follow one another
# with a blank line between. They are written into the container's build.json
# as `instructions`, and the device adds the heading "## Container <name>", so
# write them with "###" headings:
#
#   PV_CONTAINER_AGENTS = "${THISDIR}/files/AGENTS.md"

PV_AGENTS ?= ""
PV_AGENTS_DEFAULT ?= "1"
PV_AGENTS_VARS ?= "MACHINE DISTRO_VERSION"
PV_CONTAINER_AGENTS ?= ""

def pv_agents_list(d, var="PV_AGENTS"):
    files = []
    if var == "PV_AGENTS" and d.getVar("PV_AGENTS_DEFAULT") != "0":
        files.append(d.getVar("META_PANTAVISOR_BASE") + "/agents/pantavisor.md")
    for f in (d.getVar(var) or "").split():
        if f not in files:
            files.append(f)
    return files

def pv_agents_checksums(d, var="PV_AGENTS"):
    return " ".join("%s:True" % f for f in pv_agents_list(d, var))

def pv_agents_text(d, var="PV_AGENTS"):
    import os, re
    files = pv_agents_list(d, var)
    names = (d.getVar("PV_AGENTS_VARS") or "").split()
    def value(m):
        name = m.group(1)
        v = d.getVar(name) if name in names else None
        return m.group(0) if v is None else v
    sections = []
    for f in files:
        if not os.path.isabs(f) or not os.path.isfile(f):
            bb.fatal("%s: %s is not an absolute path to a file" % (var, f))
        with open(f, encoding="utf-8") as fh:
            lines = fh.read().splitlines()
        title = os.path.splitext(os.path.basename(f))[0]
        if lines and re.match(r"#+\s+\S", lines[0]):
            title = re.sub(r"^#+\s+", "", lines[0]).strip()
            lines = lines[1:]
        body = re.sub(r"@([A-Za-z0-9_]+)@", value, "\n".join(lines)).strip("\n")
        if var == "PV_AGENTS":
            body = "## %s\n\n%s" % (title, body)
        sections.append(body + "\n")
    return "\n".join(sections)
