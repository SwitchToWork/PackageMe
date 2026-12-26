#!/usr/bin/env bash
# Build PackageMe.apk without Gradle: aapt2 + javac + d8 + zipalign + apksigner
# Usage:  ANDROID_HOME=/path/to/sdk ./build.sh
set -e
MODULE_ARG="$1"
P="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -z "$SDK" ] && { echo "Set ANDROID_HOME to your Android SDK (needs build-tools;34.0.0 and platforms;android-34)"; exit 1; }
BT="$SDK/build-tools/34.0.0"; AJ="$SDK/platforms/android-34/android.jar"
B="$P/build"; rm -rf "$B"; mkdir -p "$B/gen" "$B/classes" "$B/dex" "$B/aar"

# Optional libraries dropped into libs/ (e.g. Shizuku api + provider). .aar files are unpacked automatically.
EXTRA=""
for a in "$P"/libs/*.aar; do [ -f "$a" ] || continue; n=$(basename "$a" .aar); mkdir -p "$B/aar/$n"; unzip -q -o "$a" classes.jar -d "$B/aar/$n" && EXTRA="$EXTRA:$B/aar/$n/classes.jar"; done
for j in "$P"/libs/*.jar; do [ -f "$j" ] && EXTRA="$EXTRA:$j"; done
CP="$AJ$EXTRA"

# The Shizuku content provider is only declared when its library is present, otherwise the app would crash on start.
MAN="$B/AndroidManifest.xml"
if ls "$P"/libs/*provider* >/dev/null 2>&1; then
  PROV='<provider android:name="rikka.shizuku.ShizukuProvider" android:authorities="com.packageme.installer.shizuku" android:multiprocess="false" android:enabled="true" android:exported="true" android:permission="android.permission.INTERACT_ACROSS_USERS_FULL" />'
else PROV=''; fi
sed "s#<!--SHIZUKU_PROVIDER-->#$PROV#" "$P/AndroidManifest.xml" > "$MAN"

echo "[1/6] aapt2 compile";  "$BT/aapt2" compile --dir "$P/res" -o "$B/res.zip"
echo "[2/6] aapt2 link";     "$BT/aapt2" link -o "$B/app.unsigned.apk" -I "$AJ" --manifest "$MAN" -R "$B/res.zip" -A "$P/assets" --java "$B/gen" --auto-add-overlay
echo "[3/6] javac"
# The Xposed API is only needed to compile the hook: LSPosed supplies the real classes at runtime, so the
# stubs are compiled into their own folder and never dexed into the APK.
mkdir -p "$B/stub"
javac -source 1.8 -target 1.8 -nowarn -bootclasspath "$AJ" -d "$B/stub" $(find "$P/xposed-stub" -name '*.java')
javac -source 1.8 -target 1.8 -nowarn -bootclasspath "$AJ" -classpath "$CP:$B/stub" -d "$B/classes" "$B/gen/com/packageme/installer/R.java" $(find "$P/src" -name '*.java')
echo "[4/6] d8"
LIBJARS=$(echo "$EXTRA" | tr ':' ' ')
"$BT/d8" -JXmx384m -JXX:CompressedClassSpaceSize=64m --release --lib "$AJ" --min-api 26 --output "$B/dex" $(find "$B/classes" -name '*.class') $LIBJARS
echo "[5/6] zipalign";       (cd "$B/dex" && zip -q "$B/app.unsigned.apk" classes.dex); "$BT/zipalign" -f 4 "$B/app.unsigned.apk" "$B/app.aligned.apk"
echo "[6/6] sign"
[ -f "$P/debug.keystore" ] || keytool -genkeypair -keystore "$P/debug.keystore" -storepass android -alias key -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=PackageMe" >/dev/null 2>&1
"$BT/apksigner" -JXmx384m -JXX:CompressedClassSpaceSize=64m sign --ks "$P/debug.keystore" --ks-pass pass:android --out "$P/PackageMe.apk" "$B/app.aligned.apk"
echo "BUILD OK -> $P/PackageMe.apk"

# ./build.sh module  -> also produce PackageMe-module.zip (Magisk / KernelSU) that installs the app as a privileged system app
if [ "$MODULE_ARG" = "module" ]; then
  M="$B/module"; rm -rf "$M"; cp -r "$P/module" "$M"
  # the module replaces every stock installer on the device with this app, keeping their lib/ and oat/ folders
  for N in GooglePackageInstaller MiuiPackageInstaller PackageInstaller; do
    APKDIR="$M/system/priv-app/$N"
    mkdir -p "$APKDIR"
    cp "$P/PackageMe.apk" "$APKDIR/$N.apk"
  done
  VER=$(grep -o 'android:versionName="[^"]*"' "$P/AndroidManifest.xml" | head -1 | cut -d'"' -f2)
  CODE=$(grep -o 'android:versionCode="[^"]*"' "$P/AndroidManifest.xml" | head -1 | cut -d'"' -f2)
  sed -i "s/^version=.*/version=$VER/; s/^versionCode=.*/versionCode=$CODE/" "$M/module.prop" 2>/dev/null || true
  (cd "$M" && rm -f "$P/PackageMe-module.zip" && zip -qr "$P/PackageMe-module.zip" .)
  echo "MODULE OK -> $P/PackageMe-module.zip"
fi
