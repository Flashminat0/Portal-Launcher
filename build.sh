#!/bin/zsh
# Builds out/portal-home.apk. Give an adb serial to install it too. KEYSTORE and KEYSTORE_PASS sign it with your own key, else one is made here, debug.keystore.
# APP_ID and APP_NAME make a build that installs beside others; APP_VERSION and APP_CODE number it.
set -e
APP_ID=${APP_ID:-com.portalgames.home}
cd "${0:A:h}"; rm -rf out; mkdir out
S=${ANDROID_HOME:-~/Library/Android/sdk}; B=$S/build-tools/${BUILD_TOOLS:-36.0.0}; P=$S/platforms/android-35/android.jar
[[ -n $JAVA_HOME ]] || export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH=$JAVA_HOME/bin:$PATH
cp -R res out/res; cp AndroidManifest.xml out/
[[ -z $APP_NAME ]] || sed -i '' "s|<string name=\"app\">[^<]*<|<string name=\"app\">$APP_NAME<|" out/res/values*/strings.xml
[[ -z $APP_ID ]] || sed -i '' "s|com.kyozx.portalhome.games|$APP_ID.games|" out/AndroidManifest.xml
own=(${APP_ID:+--rename-manifest-package} $APP_ID ${APP_VERSION:+--replace-version} ${APP_VERSION:+--version-name} $APP_VERSION ${APP_CODE:+--version-code} $APP_CODE)
$B/aapt2 compile --dir out/res -o out/res.zip
$B/aapt2 link --java out/gen -I $P --manifest out/AndroidManifest.xml $own -o out/u.apk out/res.zip
javac -nowarn --release 11 -cp $P -d out/c src/*.java out/gen/com/kyozx/portalhome/R.java
$B/d8 --lib $P --min-api 30 --output out out/c/com/kyozx/portalhome/*.class
(cd out && zip -q u.apk classes.dex)
$B/zipalign -f 4 out/u.apk out/a.apk
K=${KEYSTORE:-debug.keystore}
[[ -n $KEYSTORE || -f $K ]] || keytool -genkeypair -keystore $K -storepass android -keypass android -alias debug -dname "CN=Debug" -keyalg RSA -keysize 2048 -validity 10000
$B/apksigner sign --ks $K --ks-pass pass:${KEYSTORE_PASS:-android} --out out/portal-home.apk out/a.apk
ls -la out/portal-home.apk
[[ -z $1 ]] || $S/platform-tools/adb -s $1 install -r out/portal-home.apk
