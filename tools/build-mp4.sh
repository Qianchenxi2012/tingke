#!/usr/bin/env bash
# 把逐帧 PNG 合成 MP4（画面 + BGM）。
#
# 用法：./tools/build-mp4.sh [帧目录] [输出文件]
set -euo pipefail

cd "$(dirname "$0")/.."

FRAMES="${1:-promo/frames}"
OUT="${2:-promo/tingke-promo.mp4}"
BGM="promo/bgm.wav"
FPS=30

FFMPEG=$(find "$LOCALAPPDATA/Microsoft/WinGet/Packages" -iname "ffmpeg.exe" 2>/dev/null | head -1)
if [[ -z "$FFMPEG" ]]; then
  FFMPEG=$(command -v ffmpeg || true)
fi
if [[ -z "$FFMPEG" ]]; then
  echo "!! 找不到 ffmpeg。先跑：winget install --id Gyan.FFmpeg --exact" >&2
  exit 1
fi

COUNT=$(ls "$FRAMES"/f*.png 2>/dev/null | wc -l)
if [[ "$COUNT" -lt 2 ]]; then
  echo "!! $FRAMES 里没有帧。先跑 tools/render-frames.mjs" >&2
  exit 1
fi
# 时长 = 帧数 / 帧率，用 shell 整数运算，避免依赖 bc
SECONDS_TOTAL=$(( COUNT / FPS ))
REMAINDER=$(( COUNT % FPS ))
if [[ "$REMAINDER" -gt 0 ]]; then
  SECONDS_TOTAL="$SECONDS_TOTAL.$(printf '%02d' $(( REMAINDER * 100 / FPS )))"
fi
echo "[mp4] 帧数 $COUNT，帧率 $FPS，时长 ${SECONDS_TOTAL}s"

# H.264 + yuv420p（通用兼容），CRF 17 保持文字锐利。
# 时长以画面为准：音频用 apad 补到与画面等长，不用 -shortest（它会削掉末尾的帧）。
"$FFMPEG" -y -hide_banner -loglevel warning \
  -framerate "$FPS" -i "$FRAMES/f%05d.png" \
  -i "$BGM" \
  -c:v libx264 -preset slow -crf 17 -pix_fmt yuv420p \
  -movflags +faststart \
  -c:a aac -b:a 192k -af apad \
  -t "$SECONDS_TOTAL" \
  "$OUT"

SIZE=$(ls -lh "$OUT" | awk '{print $5}')
DUR=$("$FFMPEG" -i "$OUT" 2>&1 | grep -oE 'Duration: [0-9:.]+' | head -1)
echo "[mp4] 已生成 $OUT  ($SIZE)  $DUR"
