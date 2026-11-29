#!/usr/bin/env bash
# usage: build.sh <appdir> <out.apk>   (needs C:/tvsdk build-tools 34 + platform 30, JDK 17, private/release.jks)
set -e
APP=$1; OUT=$2; SDK=/c/tvsdk; BT=$SDK/build-tools/34.0.0; JAR=$SDK/platforms/android-30/android.jar
JAVA_HOME=${JAVA_HOME:-"C:/Program Files/Eclipse Adoptium/jdk-17.0.16.8-hotspot"}; export JAVA_HOME; J="$JAVA_HOME/bin"
B=$(mktemp -d /c/tvsdk/b.XXXX); trap 'rm -rf $B' EXIT
KS=${KS:-private/release.jks}
if [ ! -f "$KS" ]; then "$J/keytool" -genkeypair -keystore "$KS" -alias tvhome -keyalg RSA -keysize 2048 -validity 9125 -storepass tvhome-local -keypass tvhome-local -dname "CN=my-tv-home" >/dev/null; fi
mkdir -p $B/res $B/cls; [ -d "$APP/assets" ] && AS="$APP/assets"
[ -d "$APP/res" ] && "$BT/aapt2.exe" compile --dir "$APP/res" -o $B/res.zip && RES="$B/res.zip"
"$BT/aapt2.exe" link -o $B/base.apk -I "$JAR" --manifest "$APP/AndroidManifest.xml" ${RES:+$RES} ${AS:+-A "$AS"} --auto-add-overlay
"$J/javac" -source 8 -target 8 -classpath "$JAR" -d $B/cls $(find "$APP/src" -name '*.java') 2>&1 | grep -v warning || true
"$BT/d8.bat" --release --lib "$JAR" --output $B $(find $B/cls -name '*.class')
(cd $B && cp base.apk app.apk && python -I -c "import zipfile;z=zipfile.ZipFile('app.apk','a');z.write('classes.dex');z.close()")
"$BT/zipalign.exe" -f 4 $B/app.apk $B/al.apk
"$BT/apksigner.bat" sign --ks "$KS" --ks-pass pass:tvhome-local --key-pass pass:tvhome-local --out "$OUT" $B/al.apk
ls -l "$OUT"
