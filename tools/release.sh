#!/usr/bin/env bash
# 一条命令发一个版本：构建 → 签名 → 打标签 → 发 GitHub Release（APK 作为附件）
#
#   ./tools/release.sh                  用 app/build.gradle.kts 里的版本号
#   ./tools/release.sh --notes 说明.md  自定义 Release 说明
#   ./tools/release.sh --dry-run        只构建+签名，不发版
#
# 版本号规则（写在 app/build.gradle.kts）：
#   versionCode 每次 +1
#   versionName 形如 0.4.0-xxx，脚本取连字符前的部分作为 tag：v0.4.0
#
# 依赖：keystore/keystore.properties（已被 .gitignore 忽略）
set -uo pipefail
export MSYS_NO_PATHCONV=1
cd "$(dirname "$0")/.."

DRY_RUN=0
NOTES=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --dry-run) DRY_RUN=1; shift ;;
    --notes) NOTES="$2"; shift 2 ;;
    *) echo "未知参数：$1"; exit 1 ;;
  esac
done

# ---------------------------------------------------------------- 环境
export JAVA_HOME="${JAVA_HOME:-C:/Program Files/Java/jdk-21.0.10}"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-D:/Android/gradle-home}"
ANDROID_HOME="${ANDROID_HOME:-D:/Android/AndroidSDK}"
BT="$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1)"
GH="$(command -v gh || echo '/c/Program Files/GitHub CLI/gh.exe')"

[[ -x "$JAVA_HOME/bin/java.exe" || -x "$JAVA_HOME/bin/java" ]] || { echo "!! JAVA_HOME 无效：$JAVA_HOME"; exit 1; }
[[ -d "$BT" ]] || { echo "!! 找不到 build-tools：$ANDROID_HOME"; exit 1; }
[[ -f keystore/keystore.properties ]] || { echo "!! 缺少 keystore/keystore.properties"; exit 1; }

props() { sed -n "s/^$1=//p" keystore/keystore.properties | head -1; }
STORE="$(props storeFile)"; STORE_PASS="$(props storePassword)"
ALIAS="$(props keyAlias)"; KEY_PASS="$(props keyPassword)"

# ---------------------------------------------------------------- 版本
VER="$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts | head -1)"
CODE="$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)"
[[ -n "$VER" ]] || { echo "!! 读不到 versionName"; exit 1; }
TAG="v${VER%%-*}"
APK="dist/tingke-${VER}.apk"

echo "版本    : $VER (versionCode $CODE)"
echo "标签    : $TAG"
echo "产物    : $APK"

if [[ -n "$(git status --porcelain | grep -v '^?? dist/' || true)" ]]; then
  echo "!! 工作区有未提交改动，先提交再发版："
  git status --short | head -10
  exit 1
fi

if [[ "$DRY_RUN" == "0" ]] && git rev-parse "$TAG" >/dev/null 2>&1; then
  echo "!! 标签 $TAG 已存在。请先在 app/build.gradle.kts 提升版本号。"
  exit 1
fi

# ---------------------------------------------------------------- 构建
echo ""
echo "=== 1/4 构建 ==="
cmd //c "gradlew.bat assembleDebug --console=plain" 2>&1 | grep -E "^e: |BUILD" | tail -3
[[ -f app/build/outputs/apk/debug/app-debug.apk ]] || { echo "!! 构建产物不存在"; exit 1; }

echo "=== 2/4 对齐 + 签名 ==="
mkdir -p dist
"$BT/zipalign.exe" -p -f 4 app/build/outputs/apk/debug/app-debug.apk dist/.tmp.apk || exit 1
"$BT/apksigner.bat" sign --ks "$STORE" --ks-key-alias "$ALIAS" \
  --ks-pass "pass:$STORE_PASS" --key-pass "pass:$KEY_PASS" \
  --v1-signing-enabled false --v4-signing-enabled false \
  --out "$APK" dist/.tmp.apk || exit 1
rm -f dist/.tmp.apk

"$BT/apksigner.bat" verify --print-certs "$APK" 2>&1 | grep -E "SHA-256 digest" | head -1
SHA="$(sha256sum "$APK" | cut -d' ' -f1)"
SIZE="$(du -h "$APK" | cut -f1)"
echo "产物    : $APK ($SIZE)"
echo "SHA-256 : $SHA"

if [[ "$DRY_RUN" == "1" ]]; then
  echo ""
  echo "dry-run：已出包，未打标签、未发版。"
  exit 0
fi

# ---------------------------------------------------------------- 标签
echo ""
echo "=== 3/4 打标签 ==="
git tag "$TAG"
PUSHED=0
for i in 1 2 3 4 5; do
  echo "[tag] 第 $i 次推送 $TAG"
  if git push origin "$TAG"; then PUSHED=1; break; fi
  sleep $((i * 2))
done
if [[ "$PUSHED" == "0" ]]; then
  echo "[tag] git 推送失败，改用 API 建引用"
  SHA_COMMIT="$(git rev-parse HEAD)"
  "$GH" api --method POST "repos/{owner}/{repo}/git/refs" \
    -f ref="refs/tags/$TAG" -f sha="$SHA_COMMIT" >/dev/null && PUSHED=1
fi
[[ "$PUSHED" == "1" ]] || { echo "!! 标签创建失败"; exit 1; }

# ---------------------------------------------------------------- Release
echo ""
echo "=== 4/4 发 Release ==="
if [[ -z "$NOTES" ]]; then
  NOTES="verify/release-notes-$TAG.md"
  mkdir -p verify
  {
    echo "**听刻 $VER**"
    echo ""
    echo "本次包含以下提交："
    echo ""
    git log --pretty='- %s' -10 | sed 's/^- /- /'
    echo ""
    echo "安装包 SHA-256：\`$SHA\`"
  } > "$NOTES"
fi

if "$GH" release view "$TAG" >/dev/null 2>&1; then
  echo "Release 已存在，改为上传附件"
  "$GH" release upload "$TAG" "$APK" --clobber
else
  "$GH" release create "$TAG" "$APK" \
    --title "听刻 $VER" --notes-file "$NOTES" || exit 1
fi

echo ""
echo "完成：$("$GH" release view "$TAG" --json url --jq .url)"
