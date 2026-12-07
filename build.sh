#!/bin/bash
# 编译短信转发。aapt2 / javac / d8 / zipalign / apksigner 就够，没有 gradle。
#   SMSBOX_TC    放 android-13.jar、d8.jar、keystore.jks 的目录
#   SMSBOX_BT    build-tools 目录
#   SMSBOX_KS    keystore 路径（默认 $SMSBOX_TC/keystore.jks）
#   SMSBOX_KS_PASS / SMSBOX_KEY_PASS  口令；没给就读 $SMSBOX_TC/keystore.pass 这一行
#                ——口令不进仓库，也别写回这个脚本
set -e
cd "$(dirname "$0")"

TC=${SMSBOX_TC:-/workspace/源码/toolchain}
AJAR=$TC/android-13.jar
BT=${SMSBOX_BT:-/usr/lib/android-sdk/build-tools/debian}
D8=$TC/d8.jar
KS=${SMSBOX_KS:-$TC/keystore.jks}
SRC=app/src/main
PKG=com.qwen.smsbox
OUT=${SMSBOX_OUT:-/workspace/成品/短信转发.apk}

if [ -z "${SMSBOX_KS_PASS:-}" ] && [ -f "$TC/keystore.pass" ]; then
  SMSBOX_KS_PASS=$(head -1 "$TC/keystore.pass")
fi
: "${SMSBOX_KS_PASS:?keystore 口令：export SMSBOX_KS_PASS=...，或写到 $TC/keystore.pass}"
export SMSBOX_KS_PASS
: "${SMSBOX_KEY_PASS:=$SMSBOX_KS_PASS}"
export SMSBOX_KEY_PASS

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "[1/5] aapt2 compile"
$BT/aapt2 compile --dir $SRC/res -o build/compiled.zip

echo "[2/5] aapt2 link"
sed "s|<manifest |<manifest package=\"$PKG\" |" $SRC/AndroidManifest.xml > build/AndroidManifest.xml
$BT/aapt2 link -o build/base.apk -I $AJAR \
  --manifest build/AndroidManifest.xml --java build/gen \
  --min-sdk-version 24 --target-sdk-version 34 --version-code 11 --version-name 2.0 \
  --auto-add-overlay build/compiled.zip

echo "[3/5] javac"
find $SRC/java build/gen -name '*.java' > build/sources.txt
javac -nowarn -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath $AJAR -classpath $TC/core-lambda-stubs.jar \
  -d build/classes @build/sources.txt 2>&1 | grep -v "^warning\|bootstrap\|来源值\|警告" || true
ls build/classes/com/qwen/smsbox/MainActivity.class >/dev/null

echo "[4/5] d8"
find build/classes -name '*.class' > build/classes.txt
java -cp $D8 com.android.tools.r8.D8 --release --lib $AJAR --min-api 24 \
  --output build/dex @build/classes.txt

echo "[5/5] 打包 + 对齐 + 签名"
cp build/base.apk build/app.apk
cp build/dex/classes.dex build/classes.dex
(cd build && zip -q app.apk classes.dex)
$BT/zipalign -f 4 build/app.apk build/aligned.apk
rm -f $OUT
$BT/apksigner sign --ks $KS --ks-pass env:SMSBOX_KS_PASS --key-pass env:SMSBOX_KEY_PASS \
  --ks-key-alias ${SMSBOX_KEY_ALIAS:-whale} --v1-signing-enabled true --v2-signing-enabled true \
  --v3-signing-enabled true --min-sdk-version 24 --out $OUT build/aligned.apk
$BT/apksigner verify --print-certs $OUT | head -3
ls -l $OUT
