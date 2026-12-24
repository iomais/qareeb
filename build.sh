set -e
export JAVA_HOME=/workspace/tc/jdk-17.0.21.1+2
J=$JAVA_HOME/bin
BT=/workspace/tc/android-15
PLAT=/workspace/tc/android-35/android.jar
R=/workspace/qareeb-src
B=/tmp/qb
VER=${VER:-0.5}
VC=${VC:-5}
rm -rf $B; mkdir -p $B/gen $B/classes $B/dex
mkdir -p $R/assets
# assets are hand-managed files, not generated: refuse to build a package that is
# missing any of them (a missing font crashed 0.5 on first launch).
for f in NotoSansArabic-Regular.ttf NotoSansArabic-Bold.ttf \
         ic_ear.png ic_speaker.png ic_mute.png ic_mic_ptt.png ic_mic_open.png; do
  if [ ! -s "$R/assets/$f" ]; then echo "BUILD ABORTED: missing asset $R/assets/$f"; exit 1; fi
done
$BT/aapt2 compile --dir $R/res -o $B/res.zip
$BT/aapt2 link -o $B/app.unsigned.apk -I $PLAT --manifest $R/AndroidManifest.xml --java $B/gen -A $R/assets \
  --min-sdk-version 24 --target-sdk-version 34 --version-code $VC --version-name $VER $B/res.zip
$J/javac --release 8 -encoding UTF-8 -nowarn -cp $PLAT -d $B/classes $(find $B/gen -name '*.java') $(find $R/src -name '*.java')
$BT/d8 --lib $PLAT --min-api 24 --output $B/dex $(find $B/classes -name '*.class')
cd $B/dex && zip -q -u $B/app.unsigned.apk classes.dex
cd $B && $BT/zipalign -f 4 app.unsigned.apk app.aligned.apk
if [ ! -f $R/keystore.jks ]; then
  $J/keytool -genkeypair -keystore $R/keystore.jks -alias qareeb -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass qareeb123 -keypass qareeb123 -dname "CN=Qareeb,O=Islam,C=EG" >/dev/null 2>&1
fi
$BT/apksigner sign --ks $R/keystore.jks --ks-pass pass:qareeb123 --key-pass pass:qareeb123 --out $R/qareeb-$VER.apk $B/app.aligned.apk
echo "--- verify:"; $BT/apksigner verify --print-certs $R/qareeb-$VER.apk | head -3
echo "--- packaged assets:"; $BT/aapt list $R/qareeb-$VER.apk | grep -c "^assets/"
echo "--- badging:"; $BT/aapt dump badging $R/qareeb-$VER.apk | head -4
ls -la $R/qareeb-$VER.apk
