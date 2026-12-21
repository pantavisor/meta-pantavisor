PVS_VENDOR_NAME ??= "generic"
# Fetched through the GitLab API rather than the web UI's /-/archive/ path: the
# latter sits behind a Cloudflare JS challenge that answers a bare wget with
# 403, which no fetcher can pass. The API archive is byte-stable for a pinned
# sha (same approach as pvr_055.bb's DOCS_SRC_URI).
PVS_CA_SHA ??= "cd88bbaa4927d1447d55075b2eca11fb3a45e382"
PVS_URI ??= "https://gitlab.com/api/v4/projects/pantacor%2Fpv-developer-ca/repository/archive.tar.gz?sha=${PVS_CA_SHA};downloadfilename=pv-developer-ca-${PVS_CA_SHA}.tar.gz;striplevel=1"
PVS_URI_SHA256 ??= "ee145cc314156103ba6098e4ece92f16c7da4adb8a23739178ead1cbcf3d63fa"

SRC_URI += "${PVS_URI};name=pv-developer-ca;subdir=pv-developer-ca_${PVS_VENDOR_NAME}"
SRC_URI[pv-developer-ca.sha256sum] = "${PVS_URI_SHA256}"
