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
MAX=10

if [[ "$TARGET" == "--tags" ]]; then
  ARGS=(origin --tags)
  LABEL="全部标签"
else
  ARGS=(origin "$TARGET")
  LABEL="origin/$TARGET"
fi

# 两条链路实测成功率各约 2/3：直连（绕过环境代理）与代理各试一轮，交替重试
push_direct() { env -u https_proxy -u http_proxy -u HTTPS_PROXY -u HTTP_PROXY -u ALL_PROXY git push "${ARGS[@]}"; }
push_proxy()  { git push "${ARGS[@]}"; }

for i in $(seq 1 "$MAX"); do
  if (( i % 2 == 1 )); then
    MODE="直连"; RUN=push_direct
  else
    MODE="代理"; RUN=push_proxy
  fi
  echo "[push] 第 $i/$MAX 次（$MODE）→ $LABEL"
  if "$RUN"; then
    echo "[push] 成功（$MODE）"
    exit 0
  fi
  sleep $((i * 2))
done

echo ""
echo "[push] 连续 $MAX 次失败。先自检："
echo "       env -u https_proxy git ls-remote origin | head -3   # 直连自检"
echo "       git ls-remote origin | head -3                      # 代理自检"
echo "       echo \$https_proxy                  # 代理地址，形如 http://127.0.0.1:PORT"
echo "  仍不通时可以：换手机热点；或只推标签改用 API："
echo "       gh api --method POST repos/<owner>/<repo>/git/refs -f ref=refs/tags/<tag> -f sha=\$(git rev-parse HEAD)"
exit 1
