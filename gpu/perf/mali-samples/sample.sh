#!/bin/bash
# The GPU's clock and load, from the vendor's own node: KGSL's on Adreno, MTK's GED on
# Mali. Which one the phone has is not known here, so both are tried: the first that
# exists is read, and a phone with neither says so rather than printing nothing, which
# reads much like a GPU that never woke up.
GPU_CLOCK=
for n in /sys/class/kgsl/kgsl-3d0/gpuclk /sys/kernel/ged/hal/current_freqency; do
  if adb shell "su -c 'test -e $n'" > /dev/null 2>&1; then GPU_CLOCK=$n; break; fi
done
if [ -z "$GPU_CLOCK" ]; then
  echo "no GPU clock node (KGSL or MTK's GED) on this phone" >&2
else
  case "$GPU_CLOCK" in
    # MTK's GED: the clock as an index and a frequency in kHz (KGSL's is in Hz), the load
    # as a busy percentage and an idle one.
    */ged/*)
      adb shell "su -c 'i=0; while [ \$i -lt 30 ]; do echo \$(cat /sys/kernel/ged/hal/current_freqency) \$(cat /sys/kernel/ged/hal/gpu_utilization); sleep 0.2; i=\$((i+1)); done'" \
        | awk 'NF>=5{printf "%d/%d%% ", $2/1000, $3} END{print ""}'
      ;;
    # KGSL: the clock in kHz, the load as busy and total.
    *)
      adb shell 'su -c "i=0; while [ \$i -lt 30 ]; do echo \$(cat /sys/class/kgsl/kgsl-3d0/gpuclk) \$(cat /sys/class/kgsl/kgsl-3d0/gpubusy); sleep 0.2; i=\$((i+1)); done"' \
        | awk 'NF==3{printf "%d/%d%% ", $1/1000000, ($3>0? 100*$2/$3 : 0)} END{print ""}'
      ;;
  esac
fi
