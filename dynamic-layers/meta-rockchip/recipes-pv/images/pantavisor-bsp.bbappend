# rknpu is built into the vendor kernel, so the alias loads no modules: it only
# names the driver that containers list to get the RKNN runtime volume.
PV_BSP_DRIVERS:orangepi-5b = '{"all": {"rknpu": []}}'
PV_BSP_DRIVER_VOLUMES:orangepi-5b = "rknpu:rknpu-runtime:/usr/local/rknpu"
