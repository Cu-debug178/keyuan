#!/usr/bin/env bash
# P2 第四批截图采集脚本（debug 预览页）。用单引号整条传 adb 命令，避免 Windows 转义吞掉 --es。
set -u
cd "$(dirname "$0")/.."
ADB="adb -s emulator-5554"

snap() {
  local mode="$1" out="$2" wait="${3:-6}"
  MSYS_NO_PATHCONV=1 $ADB shell am force-stop cn.edu.haust.campusassistant
  sleep 2
  MSYS_NO_PATHCONV=1 $ADB shell "am start -W -n cn.edu.haust.campusassistant/.debug.PreviewActivity --es mode $mode" >/dev/null 2>&1
  sleep "$wait"
  MSYS_NO_PATHCONV=1 $ADB shell screencap -p "/sdcard/$out.png"
  MSYS_NO_PATHCONV=1 $ADB pull "/sdcard/$out.png" "docs/screenshots/$out.png" >/dev/null 2>&1
  echo "saved docs/screenshots/$out.png"
}

snap notices p2-notices-group
snap notices-detail p2-notices-detail
snap notices-detail-auth p2-notices-auth-fail
snap notices-picker p2-notices-picker
snap card p2-card-page
snap home-notice-read p2-home-notice-allread
snap home-empty-capsule p2-home-dock-capsules
snap home-bath p2-home-bath-expanded
snap home-bath-selected p2-home-bath-selected
snap home-class-focus p2-home-class-focus
snap home-application-web p2-notices-inapp 10
