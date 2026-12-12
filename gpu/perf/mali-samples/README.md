# gpu/perf/drag.sh on Mali — GPU clock and load samples

The samples behind the "Verification" section of this pull request, and the script that
took them, so the numbers can be checked rather than taken on trust.

## The device

```
OPPO PKC110
  SoC:     MediaTek Dimensity 9400 (MT6991)
  GPU:     ARM Mali-G925-Immortalis MC12
           GLES v1.r49p1-03bet0.4505ac1771886c7c25f13653ad4cdff7.I01f756d8ff7169f40aa15707fe13e0d6c
  Panel:   1080x2376, modeId 4, renderFrameRate 120.00001
           frameRateOverride {uid=10608 frameRateHz=120.00001}
  Android: 15 (SDK 35)
  Kernel:  /sys/kernel/ged/hal/  (MTK's GED, the GPU driver that owns the clock)
```

## The nodes

```
/sys/kernel/ged/hal/current_freqency    # "<index> <frequency in kHz>"
/sys/kernel/ged/hal/gpu_utilization     # "<busy %> 0 <idle %>"
```

`current_freqency`'s index is a position in the driver's frequency table; the frequency
in kHz follows it. The table's top entry on this phone is 1430000 kHz, and the phone's
own maximum (from `/sys/class/devfreq/48000000.mali/max_freq`) is 1508000000 (Hz).

## gpufreq-idle.txt — 25 samples, nothing touching the screen

Every sample at index 53, i.e. 169000 kHz, with the load between 35 % and 51 % (the
panel's own refresh).

## gpufreq-heavy.txt — 30 samples, while the negative-one screen is being scrolled

The iOS widget page (calendar, weather, map, battery over a blurred wallpaper), vertical
swipes. Thirteen distinct clock settings over the six seconds:

```
index  freq(kHz)   index  freq(kHz)
  7    1430000        33    754000
 15    1222000        35    702000
 24     988000        37    650000
 25     962000        39    598000
 28     884000        51    338000
 29     858000
 30     832000
 32     780000
```

The clock climbs to the table's top entry (1430 MHz) while the work is on screen and
falls back down as the swipes stop — which is what the KGSL path shows on an Adreno
phone and what this path showed nothing at all before the change.

## screen-during-capture.png

The screen as it was while the samples in `gpufreq-heavy.txt` were being taken: the iOS
widget page, so the numbers are the iOS scene's and not some other app's.

## The script that took them

`sample.sh` — the block this pull request adds to `drag.sh`, standalone so it can be run
on its own:

```bash
#!/bin/bash
# The GPU's clock and load, from the vendor's own node.
GPU_CLOCK=
for n in /sys/class/kgsl/kgsl-3d0/gpuclk /sys/kernel/ged/hal/current_freqency; do
  if adb shell "su -c 'test -e $n'" > /dev/null 2>&1; then GPU_CLOCK=$n; break; fi
done
if [ -z "$GPU_CLOCK" ]; then
  echo "no GPU clock node (KGSL or MTK's GED) on this phone" >&2
else
  case "$GPU_CLOCK" in
    */ged/*)
      adb shell "su -c 'i=0; while [ \$i -lt 30 ]; do echo \$(cat /sys/kernel/ged/hal/current_freqency) \$(cat /sys/kernel/ged/hal/gpu_utilization); sleep 0.2; i=\$((i+1)); done'" \
        | awk 'NF>=5{printf "%d/%d%% ", $2/1000, $3} END{print ""}'
      ;;
    *)
      adb shell 'su -c "i=0; while [ \$i -lt 30 ]; do echo \$(cat /sys/class/kgsl/kgsl-3d0/gpuclk) \$(cat /sys/class/kgsl/kgsl-3d0/gpubusy); sleep 0.2; i=\$((i+1)); done"' \
        | awk 'NF==3{printf "%d/%d%% ", $1/1000000, ($3>0? 100*$2/$3 : 0)} END{print ""}'
      ;;
  esac
fi
```

`gpufreq-*.txt` are the raw reads of the two nodes, one per line, before the `awk`.

## A note on the other devfreq node

`/sys/class/devfreq/48000000.mali/cur_freq` exists on this phone and reads a constant
26 MHz. It is not the GPU clock — it is a dummy. Reading it leads to the conclusion that
the GPU never leaves idle, which is the opposite of what the samples above show.
