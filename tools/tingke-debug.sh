#!/usr/bin/env bash
# 听刻 · 调试控制台
#
# 一个入口把所有可观测项拉齐：设备状态、媒体会话、运行日志、崩溃、落盘数据、截图。
# 真机与模拟器同一套命令，通过 SERIAL 环境变量或自动选择切换。
#
#   ./tools/tingke-debug.sh status          设备/应用/授权/前台 一览
#   ./tools/tingke-debug.sh media           目标 App 发布的 MediaSession 全字段
#   ./tools/tingke-debug.sh watch           每 2 秒采样一次，看 position 是否在走
#   ./tools/tingke-debug.sh log             链路日志（tag=Tingke），log -f 跟流
#   ./tools/tingke-debug.sh log all         本进程全量日志
#   ./tools/tingke-debug.sh log system      系统侧崩溃/权限拒绝/媒体事件
#   ./tools/tingke-debug.sh crash           崩溃 / ANR / tombstone
#   ./tools/tingke-debug.sh data            私有目录里的记录与导出产物
#   ./tools/tingke-debug.sh shot [名字]     截图到 verify/shots/
#   ./tools/tingke-debug.sh install [apk]   装 debug 包（默认最新构建产物）
#   ./tools/tingke-debug.sh uninstall       卸载（换签名后覆盖安装失败时用）
#   ./tools/tingke-debug.sh grant           授予通知使用权并回读
#   ./tools/tingke-debug.sh all             status + media + data
#
# 环境变量：
#   SERIAL      指定设备（如 192.168.1.5:5555 或 emulator-5554）；缺省自动挑选
#   ADB         adb 可执行文件路径；缺省用 PATH 里的 adb
set -uo pipefail

# Git Bash 会把 /data/local/tmp 当成 Windows 路径改写，必须关掉
export MSYS_NO_PATHCONV=1

ADB="${ADB:-adb}"
PKG=com.tingke.demo
ACTIVITY="$PKG/.MainActivity"
LISTENER="$PKG/$PKG.media.MediaNotificationListener"
SHOTS="${SHOTS_DIR:-verify/shots}"
APK_DEFAULT="app/build/outputs/apk/debug/app-debug.apk"

# ---- 设备选择 ---------------------------------------------------------------
# 优先级：显式 SERIAL > 唯一一台真机 > emulator-5554
pick_serial() {
  if [[ -n "${SERIAL:-}" ]]; then echo "$SERIAL"; return; fi
  local real
  real=$($ADB devices | awk 'NR>1 && $2=="device" && $1 !~ /^emulator-/ {print $1; exit}')
  if [[ -n "$real" ]]; then echo "$real"; return; fi
  local emu
  emu=$($ADB devices | awk 'NR>1 && $2=="device" && $1 ~ /^emulator-/ {print $1; exit}')
  if [[ -n "$emu" ]]; then echo "$emu"; return; fi
  echo ""
}

SERIAL_RESOLVED=$(pick_serial)
if [[ -z "$SERIAL_RESOLVED" ]]; then
  echo "!! 没有可用设备。先确认："
  echo "   1) 数据线支持数据传输，手机 USB 模式选「传输文件」"
  echo "   2) 开发者选项里 USB 调试 已开"
  echo "   3) Windows 设备管理器里没有带感叹号的 USB Composite Device"
  echo "   4) adb devices 至少能看到 unauthorized（那时手机上点允许）"
  exit 1
fi

D() { $ADB -s "$SERIAL_RESOLVED" "$@"; }
P() { printf '\n\033[1m%s\033[0m\n' "$1"; }

# 平台名归一，只为了输出好读
kind_of() {
  case "$1" in
    tv.danmaku.bili*) echo "B站" ;;
    com.netease.cloudmusic*) echo "网易云" ;;
    com.tencent.qqmusic*) echo "QQ音乐" ;;
    com.kugou.android*) echo "酷狗" ;;
    com.tingke.demo) echo "听刻自身" ;;
    *) echo "$1" ;;
  esac
}

# ---- 子命令 -----------------------------------------------------------------
cmd_status() {
  P "设备"
  echo "  serial : $SERIAL_RESOLVED"
  echo "  型号   : $(D shell getprop ro.product.model | tr -d '\r')"
  echo "  系统   : Android $(D shell getprop ro.build.version.release | tr -d '\r') / SDK $(D shell getprop ro.build.version.sdk | tr -d '\r')"
  echo "  ABI    : $(D shell getprop ro.product.cpu.abilist | tr -d '\r')"
  echo "  分辨率 : $(D shell wm size | tr -d '\r' | sed 's/Physical size: //') @ $(D shell wm density | tr -d '\r' | sed 's/Physical density: //')dpi"

  P "听刻"
  if D shell pm list packages 2>/dev/null | tr -d '\r' | grep -qx "package:$PKG"; then
    echo "  已安装 : $(D shell dumpsys package $PKG | tr -d '\r' | grep -m1 versionName | sed 's/.*versionName=//')"
  else
    echo "  未安装（先跑 install）"
  fi
  echo "  前台   : $(D shell dumpsys window 2>/dev/null | tr -d '\r' | grep -m1 mCurrentFocus | sed 's/.*mCurrentFocus=//')"

  local enabled
  enabled=$(D shell settings get secure enabled_notification_listeners 2>/dev/null | tr -d '\r')
  if echo "$enabled" | grep -q "$PKG"; then
    echo "  通知使用权 : 已授予"
  else
    echo "  通知使用权 : 未授予 —— 跑 ./tools/tingke-debug.sh grant"
  fi

  P "媒体会话"
  local pkgs
  pkgs=$(D shell dumpsys media_session 2>/dev/null | tr -d '\r' \
    | grep -oE 'package=[A-Za-z0-9_.]+' | sed 's/package=//' \
    | grep -viE '^(android|com\.android)' | sort -u | tr '\n' ' ')
  if [[ -z "${pkgs// /}" ]]; then
    echo "  第三方会话 : 0 —— 没有任何 App 在播，或它们都没发 MediaSession"
  else
    echo "  第三方会话 : $(echo $pkgs | wc -w) 个 → $pkgs"
    media_dump | head -14
  fi
}

# 缩进无关地解析 dumpsys media_session：只在第三方 package 段内提字段
media_dump() {
  D shell dumpsys media_session 2>/dev/null | tr -d '\r' | awk '
    {
      if (match($0, /package=[A-Za-z0-9_.]+/)) {
        pkg = substr($0, RSTART + 8, RLENGTH - 8); printed = 0; next
      }
      if ($0 ~ /^( *)(title|artist|album|duration|state=PlaybackState)/) {
        if (pkg == "" || pkg ~ /^(android|com\.android)/) next
        if (!printed) { printf "\n  [%s]\n", pkg; printed = 1 }
        line = $0; sub(/^[ \t]+/, "", line); sub(/, actions=.*/, "", line)
        print "    " line
      }
    }'
}

cmd_media() {
  P "MediaSession 明细（只列第三方会话）"
  echo "  说明：title/artist 来自目标 App 自己上报；position 是上次更新时刻的快照，"
  echo "        真正\"现在播到哪\"要用 watch 看它是否在递增。"
  local out
  out=$(media_dump)
  if [[ -z "${out// /}" ]]; then
    echo ""
    echo "  没有任何第三方 MediaSession。排查顺序："
    echo "    1) 目标 App 此刻确实在播（不是暂停后被杀）"
    echo "    2) 目标 App 的通知权限没被关（关了就常不上报）"
    echo "    3) 用 watch 观察 20 秒，看是否偶尔冒出来"
  else
    echo "$out" | head -60
  fi

  P "听刻自己是否读到"
  echo "  打开 App → 设置 → 连点版本号 7 次 → 开发者选项，可看到「活跃会话」计数"
}

cmd_watch() {
  P "每 2 秒采样，共 40 次（Ctrl-C 提前结束）"
  echo "  看点：position 递增 = 会话活着；一直不变 = 播放器暂停或被冻结；整行消失 = 会话被回收"
  printf '  %-8s %-26s %-9s %s\n' "时刻" "包名" "状态" "position(ms)"
  local i=0
  while (( i < 40 )); do
    i=$((i+1))
    local line
    line=$(D shell dumpsys media_session 2>/dev/null | tr -d '\r' | awk -v t="$(date +%H:%M:%S)" '
      {
        if (match($0, /package=[A-Za-z0-9_.]+/)) {
          pkg = substr($0, RSTART + 8, RLENGTH - 8); next
        }
        if ($0 ~ /state=PlaybackState/) {
          if (pkg == "" || pkg ~ /^(android|com\.android)/) next
          st = $0; sub(/.*state=/, "", st); sub(/\(.*/, "", st)
          pos = $0; sub(/.*position=/, "", pos); sub(/,.*/, "", pos)
          printf "  %-8s %-26s %-9s %s\n", t, pkg, st, pos
        }
      }')
    if [[ -z "${line// /}" ]]; then
      printf '  %-8s %s\n' "$(date +%H:%M:%S)" "（无第三方会话）"
    else
      echo "$line"
    fi
    sleep 2
  done
}

cmd_log() {
  local mode="${1:-tag}"
  case "$mode" in
    system)
      P "系统范围：崩溃 / 权限拒绝 / 媒体相关（从最近 400 行里挑）"
      D logcat -d -t 400 | grep -iE "AndroidRuntime|SecurityException|NotificationListener|MediaSession|not allowed" | tail -30
      ;;
    all)
      local pid
      pid=$(D shell pidof "$PKG" 2>/dev/null | tr -d '\r' | awk '{print $1}')
      [[ -z "$pid" ]] && { echo "!! 听刻进程不在跑，先打开 App"; exit 1; }
      P "本应用全量日志 pid=$pid"
      D logcat -d --pid="$pid" -t 300 | tail -40
      ;;
    *)
      P "链路日志（tag=Tingke：会话数量、字段归一、保存、授权状态）"
      local out
      out=$(D logcat -d -s Tingke:V -t 200 2>/dev/null | tr -d '\r')
      if [[ -z "${out// /}" ]]; then
        echo "  暂无。可能原因：应用刚启动未轮询、或这条链路一次都没走通。"
        echo "  先跑：./tools/tingke-debug.sh status"
      else
        echo "$out" | tail -30
      fi
      echo ""
      echo "  跟流：./tools/tingke-debug.sh log -f"
      ;;
  esac
}

cmd_log_follow() {
  P "链路日志跟流中（tag=Tingke），Ctrl-C 结束"
  echo "  关注：getActiveSessions 的包名列表 → pkg= 那行的字段归一 → 保存记录的 pos/segment"
  D logcat -s Tingke:V
}

cmd_crash() {
  P "崩溃缓冲（Java/Kotlin 异常栈）"
  D logcat -b crash -d -t 80 2>/dev/null | grep -A30 -iE "FATAL EXCEPTION|Process: .*$PKG" | tail -40 || echo "  无"

  P "ANR"
  D shell "ls -t /data/anr/ 2>/dev/null | head -3" | tr -d '\r' | sed 's/^/  /'

  P "Native 崩溃（tombstone）"
  D shell "ls -t /data/tombstones/ 2>/dev/null | head -3" | tr -d '\r' | sed 's/^/  /' || echo "  无"

  P "系统层权限拒绝（通知监听被系统拦下时会出现在这里）"
  D logcat -d -t 300 2>/dev/null | grep -iE "not allowed|SecurityException|NotificationListener" | tail -8
}

cmd_data() {
  P "记录文件"
  local size
  size=$(D shell run-as "$PKG" wc -c files/captures.json 2>/dev/null | tr -d '\r' | awk '{print $1}')
  if [[ -n "${size:-}" ]]; then
    echo "  files/captures.json : ${size} 字节"
    D shell run-as "$PKG" cat files/captures.json 2>/dev/null | tr -d '\r' | head -c 600
    echo ""
  else
    echo "  尚无记录"
  fi

  P "封面缓存"
  D shell run-as "$PKG" "ls -l files/covers 2>/dev/null | tail -5" | tr -d '\r' | sed 's/^/  /' || echo "  无"

  P "导出产物"
  D shell run-as "$PKG" "ls -l cache/exports 2>/dev/null | tail -5" | tr -d '\r' | sed 's/^/  /' || echo "  无"
}

cmd_shot() {
  local name="${1:-shot-$(date +%H%M%S)}"
  mkdir -p "$SHOTS"
  # 必须先落到设备再 pull：exec-out 直连在 Git Bash 里会被 CRLF 破坏 PNG
  D shell screencap -p /sdcard/_tingke_shot.png
  D pull /sdcard/_tingke_shot.png "$SHOTS/$name.png" >/dev/null 2>&1
  D shell rm -f /sdcard/_tingke_shot.png
  local p="$(pwd -W 2>/dev/null || pwd)/$SHOTS/$name.png"
  if [[ -f "$SHOTS/$name.png" ]]; then
    echo "已保存 $p"
  else
    echo "!! 截图失败"
    exit 1
  fi
}

cmd_install() {
  local apk="${1:-$APK_DEFAULT}"
  [[ -f "$apk" ]] || { echo "!! 找不到 $apk，先 gradlew assembleDebug"; exit 1; }
  P "安装 $apk"
  local dir out
  dir=$(cd "$(dirname "$apk")" && pwd -W 2>/dev/null || dirname "$apk")
  out=$(D install -r -t -d "$dir/$(basename "$apk")" 2>&1)
  echo "$out" | tail -3

  if echo "$out" | grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE"; then
    echo ""
    echo "!! 手机上已装了用另一把签名签过的同包名应用。"
    echo "   两条路："
    echo "   a) $0 uninstall   再重装（会丢手机上的记录，重要的话先导出）"
    echo "   b) 装 dist/ 下用发布密钥签过的那份，可原地覆盖升级"
  fi
}

cmd_uninstall() {
  P "卸载 $PKG（手机上该应用的记录会一并删除）"
  D uninstall "$PKG" 2>&1 | tail -2
}

cmd_grant() {
  P "授予通知使用权"
  D shell cmd notification allow_listener "$LISTENER" 2>&1 | tr -d '\r'
  local back
  back=$(D shell settings get secure enabled_notification_listeners 2>/dev/null | tr -d '\r')
  if echo "$back" | grep -q "$PKG"; then
    echo "  回读确认：已启用"
  else
    echo "  !! 命令未生效。手动路径：设置 → 应用和服务 → 应用管理 → 特殊访问权限 → 通知使用权 → 听刻"
    echo "     当前值：$back"
  fi
}

case "${1:-all}" in
  status)  cmd_status ;;
  media)   cmd_media ;;
  watch)   cmd_watch ;;
  log)     if [[ "${2:-}" == "-f" ]]; then cmd_log_follow; else cmd_log "${2:-}"; fi ;;
  crash)   cmd_crash ;;
  data)    cmd_data ;;
  shot)    cmd_shot "${2:-}" ;;
  install) cmd_install "${2:-}" ;;
  uninstall) cmd_uninstall ;;
  grant)   cmd_grant ;;
  all)     cmd_status; cmd_media; cmd_data ;;
  *)       sed -n '2,26p' "$0" | sed 's/^# \{0,1\}//' ;;
esac
