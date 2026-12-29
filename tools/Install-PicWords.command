#!/bin/zsh
# Local USB install for this workspace. Never uninstall or clear a device.
set -eu
adb=/opt/homebrew/bin/adb
apk="${0:A:h:h}/build/sync-check/PicWords-Android-1.3.0.apk"
package=com.picwords.app
fail() { print -u2 -- "$1"; exit 1; }
[[ -x "$adb" && -f "$apk" ]] || fail "未找到本机 ADB 或安装包，请从项目 tools 目录打开。"
expected=5d7a34e1c1cfad23e4500eb8ebe42f69a3572334f82aa4fed31efbfa89f0ae58
actual=$(/usr/bin/shasum -a 256 "$apk")
[[ ${actual%% *} == "$expected" ]] || fail "安装包校验失败，已停止。"
print '正在检查 USB 连接。请保持 Redmi K60 解锁。如有提示，请在手机上确认。'
device=$("$adb" -d get-serialno) || fail "请检查手机上的 USB 调试授权，保持仅连接一台手机，再重试。"
[[ "$device" == f99cafb6 ]] || fail "连接的设备与之前的 Redmi K60 不符，已停止。"
phone() { "$adb" -s "$device" "$@"; }
[[ "$(phone get-state)" == device ]] || fail "请先解锁手机并确认 USB 调试授权。"
version() { phone shell dumpsys package "$package" | /usr/bin/awk -F= '/^[[:space:]]*versionName=/ {gsub(/\r/,"",$2); print $2; exit}'; }
before=$(version)
print "当前版本 ${before:-未安装}，将更新至 1.3.0。若手机弹出安装确认，请点「安装」。"
phone install -r "$apk" || fail "安装未成功。请保留原应用，不要卸载或清除数据。"
after=$(version)
[[ "$after" == 1.3.0 ]] || fail "手机返回版本 ${after:-未知}，未能确认更新。"
print '安装成功，已在 Redmi K60 上核实图记单词版本为 1.3.0。'
