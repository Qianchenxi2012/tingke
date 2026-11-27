#!/usr/bin/env bash
# 推送包装：本机到 GitHub 的代理会间歇性返回 CONNECT 502，这里做有限次重试。
#
#   ./tools/push.sh            推送当前分支
#   ./tools/push.sh master     推送指定分支
#   ./tools/push.sh --tags     推送全部标签
set -uo pipefail
export MSYS_NO_PATHCONV=1
cd "$(dirname "$0")/.."

TARGET="${1:-$(git rev-parse --abbrev-ref HEAD)}"
MAX=8

if [[ "$TARGET" == "--tags" ]]; then
  CMD=(git push origin --tags)
  LABEL="全部标签"
else
  CMD=(git push origin "$TARGET")
  LABEL="origin/$TARGET"
fi

for i in $(seq 1 "$MAX"); do
  echo "[push] 第 $i/$MAX 次 → $LABEL"
  if "${CMD[@]}"; then
    echo "[push] 成功"
    exit 0
  fi
  sleep $((i * 2))
done

echo ""
echo "[push] 连续 $MAX 次失败。先自检："
echo "       git ls-remote origin | head -3      # 能读到 ref 说明链路是通的"
echo "       echo \$https_proxy                  # 代理地址，形如 http://127.0.0.1:PORT"
echo "  仍不通时可以：换手机热点；或只推标签改用 API："
echo "       gh api --method POST repos/<owner>/<repo>/git/refs -f ref=refs/tags/<tag> -f sha=\$(git rev-parse HEAD)"
exit 1
