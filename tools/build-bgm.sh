#!/usr/bin/env bash
# 由 Dramamine（Modest Mouse）的 30 秒官方预览拼出成片音轨 promo/bgm.wav（整 56 秒）。
#
# 两段预览以 4 秒交叉淡化接成 56 秒；响度归一到 -16 LUFS 之后，再首 2.2s 淡入、末 4s 淡出。
# 预览文件不随仓库分发，需要自己放进 promo/audio/dramamine-preview.m4a。
#
# 用法：./tools/build-bgm.sh
set -euo pipefail
cd "$(dirname "$0")/.."

SRC="promo/audio/dramamine-preview.m4a"
DUR=56
[[ -f "$SRC" ]] || { echo "!! 缺少 $SRC" >&2; exit 1; }

FFMPEG=$(find "$LOCALAPPDATA/Microsoft/WinGet/Packages" -iname "ffmpeg.exe" 2>/dev/null | head -1)
[[ -n "$FFMPEG" ]] || FFMPEG=$(command -v ffmpeg || true)
[[ -n "$FFMPEG" ]] || { echo "!! 找不到 ffmpeg" >&2; exit 1; }

MIX="promo/audio/_mix.wav"      # promo/audio/ 已被 gitignore，留着下次覆盖即可
# 1) 拼接 + 响度归一。注意 loudnorm 只放在这一步：
#    单遍 loudnorm 是动态归一，信号变小时会自动抬增益，会和淡入淡出对着干。
#    所以淡化必须放在它之后。
"$FFMPEG" -y -hide_banner -loglevel error -i "$SRC" -i "$SRC" \
  -filter_complex "\
[0:a]atrim=0:30,asetpts=PTS-STARTPTS[a0];\
[1:a]atrim=0:30,asetpts=PTS-STARTPTS[a1];\
[a0][a1]acrossfade=d=4:c1=tri:c2=tri[j];\
[j]atrim=0:${DUR},loudnorm=I=-16:TP=-1.5:LRA=11,aresample=48000[m]" \
  -map "[m]" -ar 48000 -ac 2 -c:a pcm_s16le "$MIX"
# 2) 归一之后再做淡入淡出，并补齐到整 DUR 秒
"$FFMPEG" -y -hide_banner -loglevel error -i "$MIX" \
  -af "afade=t=in:st=0:d=2.2,afade=t=out:st=$((DUR-4)):d=4,apad=whole_dur=${DUR}" \
  -t "$DUR" -ar 48000 -ac 2 -c:a pcm_s16le promo/bgm.wav

"$FFMPEG" -y -hide_banner -loglevel error -i promo/bgm.wav -c:a aac -b:a 160k promo/audio/bgm.m4a
echo "[bgm] promo/bgm.wav  promo/audio/bgm.m4a  （${DUR}s）"
