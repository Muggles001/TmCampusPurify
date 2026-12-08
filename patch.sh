#!/bin/bash
# 用自己下载的原版天猫校园生成免 root 版：./patch.sh 天猫校园_5.9.0.apk
set -euo pipefail
ORIGINAL="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
VERSION=$(sed -n 's/.*versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
MODULE="TmCampusPurify-$VERSION.apk"
LSPATCH=.lspatch/lspatch-v1.2-487-release.jar
LSPATCH_SHA256=d238fdc414d121b7fa454d8b4ccf420df3a8c97d563761861ff92bd9c5da2165

# 模块的类名和接口按 5.9.0 写的，别的版本打出来的包可能用不了
BADGING=$("$SDK/build-tools/35.0.0/aapt2" dump badging "$ORIGINAL" | sed -n 1p)
case "$BADGING" in
    *"name='com.tmall.campus.and'"*"versionName='5.9.0'"*) ;;
    *) echo "不是天猫校园 5.9.0：$BADGING" >&2; exit 1 ;;
esac

[ -f "$MODULE" ] || ./build.sh

if [ ! -f "$LSPATCH" ]; then
    mkdir -p .lspatch
    curl -fL -o "$LSPATCH.part" \
        https://github.com/JingMatrix/LSPatch/releases/download/v1.2/lspatch-v1.2-487-release.jar
    mv "$LSPATCH.part" "$LSPATCH"
fi
echo "$LSPATCH_SHA256  $LSPATCH" | shasum -a 256 -c - >/dev/null || {
    echo "LSPatch 校验失败，已删除，请重试" >&2; rm -f "$LSPATCH"; exit 1; }

# 和模块用同一个签名，之后的新版才能直接覆盖安装
rm -rf out && mkdir out
java -jar "$LSPATCH" "$ORIGINAL" -m "$MODULE" -l 2 -k sign.keystore android purify android -o out
mv out/*-lspatched.apk "out/天猫校园_5.9.0_精简免root_$VERSION.apk"
echo "built out/天猫校园_5.9.0_精简免root_$VERSION.apk"
