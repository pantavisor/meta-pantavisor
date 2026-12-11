# Mbed TLS version: 3.6 LTS on scarthgap (and anything newer), 2.28 on kirkstone.
# Keyed on the core layer release because DISTRO_CODENAME is unset in non-panta distros.
# Weak default (??=): a PV_MBEDTLS_VERSION set in local.conf, which is parsed before the
# distro config, wins.
PV_MBEDTLS_VERSION ??= "${@'2.28.%' if 'kirkstone' in (d.getVar('LAYERSERIES_CORENAMES') or '').split() else '3.6.%'}"
PREFERRED_VERSION_mbedtls = "${PV_MBEDTLS_VERSION}"
