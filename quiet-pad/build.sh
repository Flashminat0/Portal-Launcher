#!/bin/zsh
# Builds out/padquiet.apk. Give an adb serial to install it too. KEYSTORE and KEYSTORE_PASS sign it with your own key, else the debug key is used.
set -e
cd "${0:A:h}"; rm -rf out; mkdir out
S=${ANDROID_HOME:-~/Library/Android/sdk}; B=$S/build-tools/${BUILD_TOOLS:-36.0.0}; P=$S/platforms/android-35/android.jar
[[ -n $JAVA_HOME ]] || export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH=$JAVA_HOME/bin:$PATH
$B/aapt2 compile --dir res -o out/res.zip
$B/aapt2 link -I $P --manifest AndroidManifest.xml -o out/u.apk out/res.zip
javac --release 11 -cp $P -d out/c src/Quiet.java
$B/d8 --lib $P --min-api 28 --output out out/c/com/kyozx/padquiet/Quiet.class
(cd out && zip -q u.apk classes.dex)
$B/zipalign -f 4 out/u.apk out/a.apk
$B/apksigner sign --ks ${KEYSTORE:-~/.android/debug.keystore} --ks-pass pass:${KEYSTORE_PASS:-android} --out out/padquiet.apk out/a.apk
[[ -z $1 ]] || $S/platform-tools/adb -s $1 install -r out/padquiet.apk
